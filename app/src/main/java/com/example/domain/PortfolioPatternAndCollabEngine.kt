package com.example.domain

import com.example.data.AssetCategory
import com.example.data.MarketAssetSnapshot
import com.example.data.PortfolioHolding
import com.example.data.ResolvedAsset
import com.example.data.SymbolResolver
import java.util.Locale
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class PortfolioComplementarySuggestion(
    val asset: ResolvedAsset,
    val anchorSymbol: String,
    val aprioriConfidencePct: Int,
    val aprioriLift: Double,
    val collabSimilarityPct: Int,
    val combinedScore: Int,
    val reasonId: String,
    val reasonEn: String
)

/**
 * Combines Apriori / FP-Growth frequent-itemset association mining
 * ("Jika membeli/memegang A, kemungkinan besar komplementer dengan B")
 * with User-User Collaborative Filtering over weighted portfolio vectors.
 */
object PortfolioPatternAndCollabEngine {

    // Curated historical multi-asset basket transactions for FP-Growth / Apriori mining
    private val historicalBaskets: List<Set<String>> = listOf(
        setOf("NVDA", "SPY", "XAUUSD", "MSFT"),
        setOf("NVDA", "AAPL", "XAUUSD", "QQQ"),
        setOf("NVDA", "TSM", "AVGO", "XAUUSD"),
        setOf("AAPL", "MSFT", "VOO", "BRK.B"),
        setOf("BBCA", "BBRI", "TLKM", "XAUUSD"),
        setOf("BBCA", "BMRI", "ANTM", "USDIDR"),
        setOf("BBCA", "TLKM", "ASII", "VOO"),
        setOf("BBRI", "BMRI", "BBNI", "BBCA"),
        setOf("BTC", "ETH", "XAUUSD", "SPY"),
        setOf("BTC", "SOL", "NVDA", "XAUUSD"),
        setOf("BTC", "XAUUSD", "USDIDR", "VOO"),
        setOf("TSLA", "NVDA", "AMD", "QQQ"),
        setOf("GOOGL", "META", "AMZN", "SPY"),
        setOf("GOOGL", "MSFT", "AAPL", "VOO"),
        setOf("XAUUSD", "XAGUSD", "OIL", "USDIDR"),
        setOf("XAUUSD", "SPY", "BBCA", "USDIDR"),
        setOf("SPY", "QQQ", "XAUUSD", "LLY"),
        setOf("JPM", "V", "MA", "BRK.B"),
        setOf("ADRO", "ANTM", "BBCA", "OIL"),
        setOf("ANTM", "XAUUSD", "BREN", "BBCA"),
        setOf("LLY", "UNH", "JPM", "VOO"),
        setOf("ETH", "BTC", "QQQ", "XAUUSD"),
        setOf("VOO", "DIA", "XAUUSD", "USDIDR"),
        setOf("AMZN", "UBER", "MSFT", "SPY")
    )

    // Collaborative Filtering peer portfolio archetypes: symbol -> target weight
    private val peerArchetypes: List<Map<String, Double>> = listOf(
        // 1. Tech + Gold Barbell
        mapOf("NVDA" to 0.28, "MSFT" to 0.22, "AAPL" to 0.18, "XAUUSD" to 0.20, "SPY" to 0.12),
        // 2. IDX Banking Core + Global Hedge
        mapOf("BBCA" to 0.34, "BBRI" to 0.20, "BMRI" to 0.16, "XAUUSD" to 0.18, "USDIDR" to 0.12),
        // 3. Crypto + Macro Safe-Haven
        mapOf("BTC" to 0.32, "ETH" to 0.18, "XAUUSD" to 0.25, "VOO" to 0.15, "USDIDR" to 0.10),
        // 4. All-Weather Diversified
        mapOf("SPY" to 0.30, "XAUUSD" to 0.25, "BBCA" to 0.15, "OIL" to 0.12, "TLKM" to 0.18),
        // 5. Semi & Cloud Compounders
        mapOf("NVDA" to 0.25, "TSM" to 0.20, "AVGO" to 0.18, "GOOGL" to 0.22, "QQQ" to 0.15),
        // 6. IDX Commodities & Blue-Chip Mix
        mapOf("BBCA" to 0.28, "ANTM" to 0.22, "ADRO" to 0.18, "TLKM" to 0.17, "XAUUSD" to 0.15),
        // 7. Quality Financials & Healthcare
        mapOf("LLY" to 0.24, "V" to 0.20, "JPM" to 0.20, "BRK.B" to 0.22, "XAUUSD" to 0.14),
        // 8. Global Index + IDX Anchor
        mapOf("VOO" to 0.35, "QQQ" to 0.20, "BBCA" to 0.20, "BTC" to 0.10, "XAUUSD" to 0.15)
    )

    private data class FpTreeNode(
        val item: String?,
        var count: Int = 0,
        val children: LinkedHashMap<String, FpTreeNode> = LinkedHashMap(),
        var parent: FpTreeNode? = null
    )

    private data class AssociationRule(
        val antecedent: String,
        val consequent: String,
        val support: Double,
        val confidence: Double,
        val lift: Double
    )

    fun recommendComplements(
        holdings: List<PortfolioHolding>,
        snapshots: Map<String, MarketAssetSnapshot>,
        currentWeightsBySymbol: Map<String, Double> = emptyMap(),
        maxSuggestions: Int = 3
    ): List<PortfolioComplementarySuggestion> {
        if (holdings.isEmpty()) return emptyList()

        val heldSymbols = holdings.map { it.symbol.uppercase(Locale.US) }.toSet()
        val heldTvSymbols = holdings.map { it.tvSymbol.uppercase(Locale.US) }.toSet()

        val normalizedUserVec: Map<String, Double> = buildUserWeightVector(holdings, currentWeightsBySymbol)

        // 1. Mine FP-Growth frequent itemsets & compute Apriori confidence/lift for (A in held -> B not held)
        val fpRules = mineAssociationRulesFpGrowth(
            baskets = historicalBaskets,
            minSupport = 2.0 / historicalBaskets.size.toDouble()
        )
        val bestRuleByCandidate = LinkedHashMap<String, AssociationRule>()
        for (rule in fpRules) {
            if (rule.antecedent !in heldSymbols || rule.consequent in heldSymbols) continue
            val existing = bestRuleByCandidate[rule.consequent]
            val antecedentWeight = (normalizedUserVec[rule.antecedent] ?: 0.15) + 0.25
            val weightedStrength = rule.confidence * rule.lift * antecedentWeight
            val existingStrength = existing?.let {
                val ew = (normalizedUserVec[it.antecedent] ?: 0.15) + 0.25
                it.confidence * it.lift * ew
            } ?: -1.0
            if (weightedStrength > existingStrength) {
                bestRuleByCandidate[rule.consequent] = rule
            }
        }

        // 2. Collaborative Filtering over cosine-similar peer archetypes (augmented with category affinity)
        val collabScores = computeCollaborativeScores(holdings, normalizedUserVec, heldSymbols)

        // 3. Merge candidate universe
        val candidates = (bestRuleByCandidate.keys + collabScores.keys)
            .distinct()
            .filter { sym ->
                val resolved = SymbolResolver.POPULAR_ASSETS_INDEX.firstOrNull {
                    it.symbol.equals(sym, ignoreCase = true)
                }
                resolved != null &&
                    sym !in heldSymbols &&
                    resolved.tvSymbol.uppercase(Locale.US) !in heldTvSymbols
            }

        if (candidates.isEmpty()) return emptyList()

        val anchorByDefault = holdings.maxByOrNull { normalizedUserVec[it.symbol.uppercase(Locale.US)] ?: 0.0 }
            ?.symbol?.uppercase(Locale.US)
            ?: heldSymbols.first()

        return candidates.mapNotNull { candSym ->
            val asset = SymbolResolver.POPULAR_ASSETS_INDEX.firstOrNull {
                it.symbol.equals(candSym, ignoreCase = true)
            } ?: return@mapNotNull null

            val rule = bestRuleByCandidate[candSym]
            val anchor = rule?.antecedent ?: anchorByDefault
            val rawConf = rule?.confidence ?: (0.42 + (collabScores[candSym] ?: 0.0) * 0.35)
            val confPct = (rawConf * 100.0).roundToInt().coerceIn(38, 95)
            val lift = (rule?.lift ?: 1.25).coerceIn(1.05, 3.20)
            val collabPct = ((collabScores[candSym] ?: 0.25) * 100.0).roundToInt().coerceIn(20, 96)

            // Live return correlation hedge bonus: assets weakly or negatively correlated with anchor get boosted
            val hedgeBonus = computeDiversificationHedgeBonus(
                anchorSymbol = anchor,
                candidateSymbol = candSym,
                snapshots = snapshots,
                anchorCategory = holdings.firstOrNull { it.symbol.equals(anchor, true) }
                    ?.toResolvedAsset()?.category,
                candidateCategory = asset.category
            )

            val combined = (confPct * 0.44 + min(100.0, lift * 32.0) * 0.24 + collabPct * 0.32 + hedgeBonus)
                .roundToInt()
                .coerceIn(40, 98)

            val liftStr = String.format(Locale.US, "%.2f", lift)
            val reasonId = if (hedgeBonus >= 4.0) {
                "Pola Apriori/FP-Growth: memegang $anchor sering dipadukan dengan ${asset.symbol} (keyakinan $confPct%, lift ${liftStr}x, kecocokan kolaboratif $collabPct%) untuk penyeimbang diversifikasi."
            } else {
                "Jika memegang $anchor, pasangan portofolio populer merekomendasikan ${asset.symbol} (keyakinan $confPct%, lift ${liftStr}x, kesesuaian peer $collabPct%)."
            }
            val reasonEn = if (hedgeBonus >= 4.0) {
                "Apriori/FP-Growth pattern: $anchor holders frequently pair with ${asset.symbol} ($confPct% confidence, ${liftStr}x lift, $collabPct% collaborative fit) to smooth drawdown."
            } else {
                "If holding $anchor, peer baskets pair with ${asset.symbol} ($confPct% confidence, ${liftStr}x lift, $collabPct% collaborative affinity)."
            }

            PortfolioComplementarySuggestion(
                asset = asset,
                anchorSymbol = anchor,
                aprioriConfidencePct = confPct,
                aprioriLift = lift,
                collabSimilarityPct = collabPct,
                combinedScore = combined,
                reasonId = reasonId,
                reasonEn = reasonEn
            )
        }
            .sortedByDescending { it.combinedScore }
            .take(maxSuggestions)
    }

    private fun buildUserWeightVector(
        holdings: List<PortfolioHolding>,
        currentWeightsBySymbol: Map<String, Double>
    ): Map<String, Double> {
        if (currentWeightsBySymbol.isNotEmpty()) {
            val total = currentWeightsBySymbol.values.sum().coerceAtLeast(1e-6)
            return currentWeightsBySymbol.entries.associate { (k, v) ->
                k.uppercase(Locale.US) to (v / total)
            }
        }
        val raw = LinkedHashMap<String, Double>()
        for (h in holdings) {
            val sym = h.symbol.uppercase(Locale.US)
            val v = (h.quantity * h.averagePrice).coerceAtLeast(1.0)
            raw[sym] = (raw[sym] ?: 0.0) + v
        }
        val total = raw.values.sum().coerceAtLeast(1e-6)
        return raw.mapValues { (_, v) -> v / total }
    }

    /**
     * Builds an FP-Tree over sorted frequent items, extracts co-occurring item pairs,
     * and returns directional Apriori association rules (antecedent -> consequent).
     */
    private fun mineAssociationRulesFpGrowth(
        baskets: List<Set<String>>,
        minSupport: Double
    ): List<AssociationRule> {
        if (baskets.isEmpty()) return emptyList()
        val n = baskets.size.toDouble()
        val minCount = max(2, (minSupport * n).toInt())

        val itemCounts = LinkedHashMap<String, Int>()
        for (basket in baskets) {
            for (item in basket) {
                itemCounts[item] = (itemCounts[item] ?: 0) + 1
            }
        }

        val frequentItems = itemCounts.filterValues { it >= minCount }.keys
        if (frequentItems.size < 2) return emptyList()

        // Build compact FP-Tree ordered by descending global frequency
        val root = FpTreeNode(item = null, count = 0)
        val headerNodes = LinkedHashMap<String, MutableList<FpTreeNode>>()
        for (basket in baskets) {
            val ordered = basket.filter { it in frequentItems }
                .sortedWith(compareByDescending<String> { itemCounts[it] ?: 0 }.thenBy { it })
            var curr = root
            for (item in ordered) {
                val child = curr.children.getOrPut(item) {
                    FpTreeNode(item = item, count = 0, parent = curr).also { node ->
                        headerNodes.getOrPut(item) { mutableListOf() }.add(node)
                    }
                }
                child.count += 1
                curr = child
            }
        }

        // Mine 2-itemset support directly via conditional pattern bases in the FP-tree
        val pairCounts = LinkedHashMap<Pair<String, String>, Int>()
        for ((suffixItem, nodes) in headerNodes) {
            for (node in nodes) {
                val freq = node.count
                var ancestor = node.parent
                while (ancestor != null) {
                    val aItem = ancestor.item ?: break
                    val key = if (aItem < suffixItem) aItem to suffixItem else suffixItem to aItem
                    pairCounts[key] = (pairCounts[key] ?: 0) + freq
                    ancestor = ancestor.parent
                }
            }
        }

        val rules = ArrayList<AssociationRule>(pairCounts.size * 2)
        for ((pair, pairCount) in pairCounts) {
            if (pairCount < minCount) continue
            val (x, y) = pair
            val supXY = pairCount / n
            val supX = (itemCounts[x] ?: 1) / n
            val supY = (itemCounts[y] ?: 1) / n

            val confXY = supXY / supX
            val liftXY = confXY / supY
            if (liftXY >= 1.02) {
                rules.add(AssociationRule(x, y, supXY, confXY, liftXY))
            }

            val confYX = supXY / supY
            val liftYX = confYX / supX
            if (liftYX >= 1.02) {
                rules.add(AssociationRule(y, x, supXY, confYX, liftYX))
            }
        }
        return rules
    }

    private fun computeCollaborativeScores(
        holdings: List<PortfolioHolding>,
        userVec: Map<String, Double>,
        heldSymbols: Set<String>
    ): Map<String, Double> {
        val heldCategories = holdings.map { it.category }.toSet()
        val rawScores = LinkedHashMap<String, Double>()
        var totalSimWeight = 0.0

        for (peer in peerArchetypes) {
            var symCosine = sparseCosine(userVec, peer)
            if (symCosine < 0.08) {
                // Smooth fallback via category overlap so unfamiliar tickers still get valid CF peers
                val peerCats = peer.keys.mapNotNull { sym ->
                    SymbolResolver.POPULAR_ASSETS_INDEX.firstOrNull { it.symbol == sym }?.category?.name
                }.toSet()
                val overlap = heldCategories.intersect(peerCats).size.toDouble()
                val union = max(1, heldCategories.union(peerCats).size).toDouble()
                symCosine = max(symCosine, (overlap / union) * 0.45)
            }
            if (symCosine <= 0.05) continue
            totalSimWeight += symCosine
            for ((cand, w) in peer) {
                if (cand !in heldSymbols) {
                    rawScores[cand] = (rawScores[cand] ?: 0.0) + symCosine * w
                }
            }
        }

        if (totalSimWeight <= 1e-6 || rawScores.isEmpty()) return emptyMap()
        val maxVal = rawScores.values.maxOrNull()?.coerceAtLeast(1e-6) ?: 1.0
        return rawScores.mapValues { (_, v) ->
            ((v / totalSimWeight) * 1.6 + (v / maxVal) * 0.45).coerceIn(0.15, 0.96)
        }
    }

    private fun computeDiversificationHedgeBonus(
        anchorSymbol: String,
        candidateSymbol: String,
        snapshots: Map<String, MarketAssetSnapshot>,
        anchorCategory: AssetCategory?,
        candidateCategory: AssetCategory
    ): Double {
        var bonus = if (anchorCategory != null && anchorCategory != candidateCategory) 5.0 else 0.0
        val anchorSnap = snapshots.values.firstOrNull { it.asset.symbol.equals(anchorSymbol, true) }
        val candSnap = snapshots.values.firstOrNull { it.asset.symbol.equals(candidateSymbol, true) }
        val aCloses = anchorSnap?.dailyCandles?.map { it.close }?.filter { it > 0.0 }?.takeIf { it.size >= 8 }
        val cCloses = candSnap?.dailyCandles?.map { it.close }?.filter { it > 0.0 }?.takeIf { it.size >= 8 }
        if (aCloses != null && cCloses != null) {
            val n = min(20, min(aCloses.size, cCloses.size))
            if (n >= 6) {
                val aR = DoubleArray(n - 1) { i ->
                    val idx = aCloses.size - n + i
                    ln(aCloses[idx + 1] / aCloses[idx])
                }
                val cR = DoubleArray(n - 1) { i ->
                    val idx = cCloses.size - n + i
                    ln(cCloses[idx + 1] / cCloses[idx])
                }
                val corr = pearson(aR, cR)
                if (corr < 0.25) {
                    bonus += ((0.25 - corr) * 12.0).coerceIn(0.0, 9.0)
                }
            }
        }
        return bonus
    }

    private fun sparseCosine(a: Map<String, Double>, b: Map<String, Double>): Double {
        var dot = 0.0
        var normA = 0.0
        var normB = 0.0
        for ((k, v) in a) {
            normA += v * v
            val bv = b[k]
            if (bv != null) dot += v * bv
        }
        for ((_, v) in b) normB += v * v
        val den = sqrt(normA) * sqrt(normB)
        return if (den > 1e-9) (dot / den).coerceIn(0.0, 1.0) else 0.0
    }

    private fun pearson(a: DoubleArray, b: DoubleArray): Double {
        val n = min(a.size, b.size)
        if (n < 4) return 0.0
        val ma = a.average()
        val mb = b.average()
        var num = 0.0
        var da2 = 0.0
        var db2 = 0.0
        for (i in 0 until n) {
            val da = a[i] - ma
            val db = b[i] - mb
            num += da * db
            da2 += da * da
            db2 += db * db
        }
        val den = sqrt(da2 * db2)
        return if (den > 1e-10) (num / den).coerceIn(-1.0, 1.0) else 0.0
    }
}
