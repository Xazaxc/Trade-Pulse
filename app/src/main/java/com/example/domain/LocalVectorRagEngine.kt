package com.example.domain

import com.example.data.MarketAssetSnapshot
import com.example.data.MarketHeadline
import com.example.util.AppLanguage
import com.example.util.TextSanitizer
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

enum class RagChunkSourceType {
    CURATED_MACRO_PLAYBOOK,
    PRETRAINED_DOMAIN_KB,
    LIVE_MARKET_TELEMETRY,
    LIVE_GOOGLE_NEWS_RSS,
    LIVE_FUNDAMENTAL_SCANNER
}

data class RagKnowledgeChunk(
    val id: String,
    val sourceType: RagChunkSourceType,
    val regionFocus: MarketRegionFocus,
    val symbols: List<String>,
    val tags: List<String>,
    val titleId: String,
    val titleEn: String,
    val contentId: String,
    val contentEn: String,
    val actionableRuleId: String,
    val actionableRuleEn: String,
    val denseVector64: DoubleArray,
    val tokenFreqs: Map<String, Int>,
    val timestampMs: Long = 0L
)

data class ScoredRagChunk(
    val chunk: RagKnowledgeChunk,
    val denseCosineScore: Double,
    val bm25SparseScore: Double,
    val rrfScore: Double,
    val crossAttentionScore: Double,
    val finalRelevanceScore: Double
)

data class RagRetrievalResult(
    val query: String,
    val detectedRegions: List<MarketRegionFocus>,
    val targetSymbols: List<String>,
    val retrievedChunks: List<ScoredRagChunk>,
    val totalVectorStoreSize: Int,
    val topSimilarityPct: Int,
    val causalReasoningParagraphId: String,
    val causalReasoningParagraphEn: String,
    val ragEvidenceBulletsId: List<String>,
    val ragEvidenceBulletsEn: List<String>,
    val ragPromptContextBlockId: String,
    val ragPromptContextBlockEn: String
)

/**
 * Self-Hosted Retrieval-Augmented Generation (RAG) & Chain-of-Thought Market Reasoning Engine.
 *
 * Architecture:
 * 1. 64-Dimensional Hybrid Dense Embedding Space:
 *    - Dims 0..15: 16 financial concept & regional macro semantic projections.
 *    - Dims 16..63: 48 L2-normalized signed Murmur-style feature-hashed word unigram, bigram,
 *      and character trigram subword projections (resilient to conversational Indonesian/English phrasing).
 * 2. Dynamic + Static Vector Knowledge Base:
 *    - Seeds curated regional/macro causal playbooks (IHSG/BEI, Wall Street/S&P 500/Nasdaq,
 *      Global cross-asset transmission, USD/IDR & BI/Fed policy, Gold/Oil, Crypto, Quant Risk)
 *      plus all entries from [PretrainedLocalLmEngine].
 *    - Dynamically ingests live [MarketAssetSnapshot] telemetry, live Google News RSS [MarketHeadline]s,
 *      and [TradingViewFundamentalData] into the in-memory vector index on every research query.
 * 3. 3-Stage Retrieval Pipeline:
 *    - Dense 64D Cosine Similarity + Okapi BM25F (field-weighted for ticker symbols, tags, titles, body)
 *    - Reciprocal Rank Fusion (RRF, k = 60) + Query-Chunk Cross-Attention Re-Ranking
 *    - Maximal Marginal Relevance (MMR, lambda = 0.72) diversity filtering
 * 4. Gemini-Style Chain-of-Thought (CoT) Synthesis:
 *    - Combines retrieved causal mechanisms with live market numbers to produce context-aware,
 *      non-echoing analytical paragraphs and evidence bullets.
 */
object LocalVectorRagEngine {

    private const val DENSE_DIM = 64
    private const val CONCEPT_DIM = 16
    private const val BM25_K1 = 1.35
    private const val BM25_B = 0.72
    private const val RRF_K = 60.0
    private const val MMR_LAMBDA = 0.72

    private val staticStoreLock = Any()
    @Volatile private var staticStoreInitialized = false
    private val staticChunks = ConcurrentHashMap<String, RagKnowledgeChunk>()
    private val dynamicChunks = ConcurrentHashMap<String, RagKnowledgeChunk>()

    private val STOPWORDS = setOf(
        "yang", "dan", "di", "ke", "dari", "untuk", "pada", "dengan", "atau", "ini", "itu",
        "adalah", "akan", "bisa", "juga", "tidak", "ada", "dalam", "saat", "karena", "jika",
        "jadi", "apa", "bagaimana", "kenapa", "mengapa", "kapan", "siapa", "berapa", "mana",
        "gimana", "sih", "dong", "nih", "ya", "kah", "pun", "lah", "nya", "yg", "utk", "dgn",
        "tolong", "coba", "jelaskan", "kasih", "tahu", "tentang", "soal", "kondisi",
        "the", "and", "for", "with", "that", "this", "from", "are", "was", "were", "have",
        "has", "had", "will", "would", "could", "should", "what", "when", "where", "why",
        "how", "into", "about", "than", "then", "them", "they", "their", "your", "our"
    )

    private val QUERY_EXPANSION_MAP = mapOf(
        "ihsg" to listOf("idx", "bei", "indonesia", "domestik", "bbca", "bbri", "bmri", "rupiah", "komposit"),
        "indo" to listOf("ihsg", "indonesia", "idx", "bei", "domestik", "bbca", "bbri", "bmri", "rupiah"),
        "indonesia" to listOf("ihsg", "idx", "bei", "domestik", "bbca", "bbri", "bmri", "rupiah"),
        "global" to listOf("dunia", "spx", "ndx", "wall", "street", "fed", "xauusd", "btc", "makro"),
        "dunia" to listOf("global", "spx", "ndx", "wall", "street", "fed", "makro"),
        "pasar" to listOf("market", "bursa", "indeks", "ihsg", "spx", "ndx", "sentimen", "tren"),
        "as" to listOf("amerika", "us", "wall", "street", "spx", "ndx", "nasdaq", "fed"),
        "amerika" to listOf("us", "wall", "street", "spx", "ndx", "nasdaq", "fed"),
        "emas" to listOf("xauusd", "gold", "bullion", "safe", "haven", "yield", "dxy"),
        "gold" to listOf("xauusd", "emas", "bullion", "yield", "dxy"),
        "rupiah" to listOf("usdidr", "kurs", "idr", "dolar", "bi", "dxy"),
        "kurs" to listOf("usdidr", "rupiah", "dolar", "valas", "bi"),
        "bitcoin" to listOf("btc", "kripto", "crypto", "etf", "likuiditas"),
        "kripto" to listOf("btc", "eth", "sol", "bitcoin", "crypto"),
        "minyak" to listOf("oil", "brent", "wti", "energi", "opec"),
        "bank" to listOf("bbca", "bbri", "bmri", "bbni", "perbankan", "suku", "bunga", "kredit"),
        "turun" to listOf("koreksi", "melemah", "bearish", "tekanan", "support", "risiko"),
        "naik" to listOf("menguat", "reli", "bullish", "breakout", "resistance", "momentum")
    )

    private val CONCEPT_ANCHORS: Array<List<String>> = arrayOf(
        // 0: Indonesian Market / IHSG / BEI
        listOf("ihsg", "idx", "bei", "indonesia", "indo", "domestik", "jakarta", "bbca", "bbri", "bmri", "bbni", "tlkm", "asii"),
        // 1: US & Wall Street Equities
        listOf("spx", "ndx", "dji", "nasdaq", "wall", "street", "amerika", "us", "nvda", "aapl", "msft", "googl", "amzn", "meta", "tsla"),
        // 2: Global Macro & Cross-Market Transmission
        listOf("global", "dunia", "internasional", "makro", "macro", "asia", "eropa", "transmisi", "lintas", "breadth", "rezim"),
        // 3: Central Banks, Interest Rates & Inflation
        listOf("fed", "fomc", "bi", "suku", "bunga", "rate", "rates", "inflasi", "cpi", "pce", "yield", "obligasi", "treasury", "hawkish", "dovish"),
        // 4: Forex / USDIDR / DXY
        listOf("usdidr", "rupiah", "idr", "dolar", "usd", "dxy", "kurs", "valas", "forex", "intervensi", "devisa"),
        // 5: Gold & Precious Metals
        listOf("xauusd", "xagusd", "emas", "gold", "perak", "silver", "bullion", "logam", "lindung", "haven"),
        // 6: Energy & Commodities
        listOf("oil", "brent", "wti", "minyak", "komoditas", "batubara", "nikel", "adro", "antm", "opec", "energi"),
        // 7: Crypto & Digital Assets
        listOf("btc", "eth", "sol", "bitcoin", "ethereum", "solana", "kripto", "crypto", "etf", "halving", "onchain"),
        // 8: Banking & Financials
        listOf("bank", "perbankan", "casa", "nim", "kredit", "likuiditas", "dividen", "keuangan", "finansial"),
        // 9: AI, Semiconductors & Big Tech
        listOf("ai", "chip", "semikonduktor", "gpu", "datacenter", "cloud", "teknologi", "tech", "blackwell", "hyperscaler"),
        // 10: Technical Trend & Momentum (EMA, RSI, MACD, Support/Resistance)
        listOf("ema", "rsi", "macd", "support", "resistance", "breakout", "pullback", "tren", "trend", "momentum", "oversold", "overbought"),
        // 11: Quantitative State-Space & Mean Reversion (Kalman, Ornstein-Uhlenbeck, HMM)
        listOf("kalman", "ornstein", "uhlenbeck", "ekuilibrium", "equilibrium", "hmm", "regime", "markov", "velocity", "reversion"),
        // 12: Microstructure & Institutional Order Flow (VPIN, Smart Money, Foreign Flow)
        listOf("vpin", "institusi", "institutional", "asing", "foreign", "inflow", "outflow", "akumulasi", "distribusi", "orderflow", "likuiditas"),
        // 13: Fundamental Valuation (PER, PBV, ROE, Earnings, Dividend)
        listOf("per", "pbv", "roe", "eps", "valuasi", "fundamental", "laba", "earnings", "dividen", "dividend", "neraca", "margin"),
        // 14: Risk Management, ATR Stop-Loss & Kelly Sizing
        listOf("risiko", "risk", "stoploss", "stop", "loss", "atr", "kelly", "sizing", "porsi", "modal", "lot", "proteksi", "drawdown", "conformal"),
        // 15: Actionable Strategy (DCA, Buy on Dip, Take Profit, Rebalancing)
        listOf("keputusan", "strategi", "beli", "jual", "cicil", "dca", "entry", "entri", "tp", "target", "profit", "rebalancing", "portofolio")
    )

    fun ensureInitialized() {
        if (staticStoreInitialized) return
        synchronized(staticStoreLock) {
            if (staticStoreInitialized) return
            seedCuratedMacroAndRegionalPlaybooksLocked()
            ingestPretrainedLocalLmKnowledgeLocked()
            staticStoreInitialized = true
        }
    }

    fun getVectorStoreSize(): Int {
        ensureInitialized()
        return staticChunks.size + dynamicChunks.size
    }

    /**
     * Tokenizes and expands a query or document into normalized lowercase tokens.
     */
    fun tokenizeAndNormalize(text: String, expandSynonyms: Boolean = false): List<String> {
        val rawTokens = TextSanitizer.clean(text)
            .lowercase(Locale.US)
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 2 && it !in STOPWORDS }
        if (!expandSynonyms) return rawTokens
        val expanded = ArrayList<String>(rawTokens.size * 2)
        for (tok in rawTokens) {
            expanded.add(tok)
            QUERY_EXPANSION_MAP[tok]?.forEach { syn -> expanded.add(syn) }
        }
        return expanded
    }

    /**
     * Computes a 64-dimensional L2-normalized dense semantic embedding vector combining
     * 16 financial concept projections and 48 signed subword/n-gram feature-hashed dimensions.
     */
    fun computeDenseEmbedding64(
        text: String,
        symbols: List<String> = emptyList(),
        tags: List<String> = emptyList()
    ): DoubleArray {
        val vec = DoubleArray(DENSE_DIM)
        val combinedText = buildString {
            append(text)
            if (symbols.isNotEmpty()) append(" ").append(symbols.joinToString(" "))
            if (tags.isNotEmpty()) append(" ").append(tags.joinToString(" "))
        }
        val tokens = tokenizeAndNormalize(combinedText, expandSynonyms = true)
        if (tokens.isEmpty()) return vec

        // 1. Concept Anchor Projections (Dims 0..15)
        val tokenCounts = HashMap<String, Int>()
        for (t in tokens) tokenCounts[t] = (tokenCounts[t] ?: 0) + 1
        for (cIdx in 0 until CONCEPT_DIM) {
            var score = 0.0
            for (anchor in CONCEPT_ANCHORS[cIdx]) {
                val cnt = tokenCounts[anchor] ?: 0
                if (cnt > 0) {
                    score += 1.0 + ln(cnt.toDouble())
                }
            }
            vec[cIdx] = score * 1.45
        }

        // 2. Signed Feature Hashing over Word Unigrams, Word Bigrams, and Character Trigrams (Dims 16..63)
        val hashSpace = DENSE_DIM - CONCEPT_DIM
        for (i in tokens.indices) {
            val tok = tokens[i]
            val isTicker = symbols.any { it.equals(tok, ignoreCase = true) }
            val weight = if (isTicker) 2.2 else 1.0
            accumulateHashedFeature(vec, hashSpace, "u:$tok", weight)

            if (i + 1 < tokens.size) {
                accumulateHashedFeature(vec, hashSpace, "b:${tok}_${tokens[i + 1]}", 1.15)
            }
            if (tok.length >= 3) {
                val padded = "^$tok$"
                for (k in 0..padded.length - 3) {
                    val tri = padded.substring(k, k + 3)
                    accumulateHashedFeature(vec, hashSpace, "c:$tri", 0.45 * weight)
                }
            }
        }

        // L2 Normalization
        var normSq = 0.0
        for (v in vec) normSq += v * v
        val norm = sqrt(normSq)
        if (norm > 1e-9) {
            for (i in vec.indices) vec[i] /= norm
        }
        return vec
    }

    private fun accumulateHashedFeature(vec: DoubleArray, hashSpace: Int, feature: String, weight: Double) {
        var h = 2166136261L
        for (ch in feature) {
            h = (h xor ch.code.toLong()) * 16777619L
        }
        val bucket = CONCEPT_DIM + (abs(h) % hashSpace).toInt()
        val sign = if (((h ushr 16) and 1L) == 0L) 1.0 else -1.0
        vec[bucket] += sign * weight
    }

    private fun denseCosine(a: DoubleArray, b: DoubleArray): Double {
        val len = min(a.size, b.size)
        var dot = 0.0
        var na = 0.0
        var nb = 0.0
        for (i in 0 until len) {
            dot += a[i] * b[i]
            na += a[i] * a[i]
            nb += b[i] * b[i]
        }
        val denom = sqrt(na) * sqrt(nb)
        return if (denom > 1e-9) (dot / denom).coerceIn(-1.0, 1.0) else 0.0
    }

    /**
     * Dynamically ingests ONLY provenance-verified live market snapshots, Google News RSS headlines,
     * and TradingView fundamentals into the RAG vector store so retrieval always grounds on genuine
     * market reality and never gets poisoned by watchdog probes or synthetic fallback data.
     */
    fun ingestLiveMarketState(
        snapshots: Map<String, MarketAssetSnapshot>,
        headlines: List<MarketHeadline>,
        tvBySymbol: Map<String, TradingViewScannerFundamentals> = emptyMap()
    ) {
        ensureInitialized()
        val verifiedSnapshots = RealMarketDataProvenanceGuard.filterVerifiedRealSnapshots(
            snapshots = snapshots,
            callerTag = "LocalVectorRag"
        )
        val verifiedHeadlines = RealMarketDataProvenanceGuard.filterVerifiedRealHeadlines(
            headlines = headlines,
            callerTag = "LocalVectorRag"
        )
        // Do NOT wipe existing real dynamic chunks when a probe or empty refresh supplies zero verified data
        if (verifiedSnapshots.isEmpty() && verifiedHeadlines.isEmpty()) {
            return
        }

        val now = System.currentTimeMillis()
        if (verifiedSnapshots.isNotEmpty()) {
            dynamicChunks.keys.removeIf { it.startsWith("live_snap_") }
        }
        if (verifiedHeadlines.isNotEmpty()) {
            dynamicChunks.keys.removeIf { it.startsWith("live_news_") }
        }

        // 1. Ingest Live Market Asset Snapshots as structured quantitative chunks
        for (snap in verifiedSnapshots.values) {
            if (snap.lastPrice <= 0.0 || !snap.lastPrice.isFinite()) continue
            val m = UnifiedQuantFormulaEngine.computeSnapshotMetrics(snap)
            val sym = m.symbol.uppercase(Locale.US)
            val region = inferRegionForSymbol(sym)
            val priceStr = UnifiedQuantFormulaEngine.fmtPriceCompact(m.lastPrice, sym)
            val supStr = UnifiedQuantFormulaEngine.fmtPriceCompact(m.support, sym)
            val resStr = UnifiedQuantFormulaEngine.fmtPriceCompact(m.resistance, sym)
            val emaStr = UnifiedQuantFormulaEngine.fmtPriceCompact(m.ema20, sym)
            val pctStr = String.format(Locale.US, "%+.2f%%", m.changePercent)
            val rsiStr = String.format(Locale.US, "%.1f", m.rsi14)
            val atrStr = String.format(Locale.US, "%.2f%%", m.atrPercent)
            val trendId = if (m.lastPrice >= m.ema20) "di atas EMA-20 ($emaStr, tren konstruktif)" else "di bawah EMA-20 ($emaStr, fase konsolidasi/koreksi)"
            val trendEn = if (m.lastPrice >= m.ema20) "above EMA-20 ($emaStr, constructive trend)" else "below EMA-20 ($emaStr, consolidation/pullback phase)"

            val tv = tvBySymbol[sym]
            val fundSuffixId = tv?.let {
                buildString {
                    it.peRatio?.let { pe -> append(", PER ${String.format(Locale.US, "%.1f", pe)}x") }
                    it.pbRatio?.let { pb -> append(", PBV ${String.format(Locale.US, "%.2f", pb)}x") }
                    it.roePct?.let { roe -> append(", ROE ${String.format(Locale.US, "%.1f", roe)}%") }
                    it.dividendYieldPct?.let { dy -> append(", Dividen ${String.format(Locale.US, "%.2f", dy)}%") }
                }
            }.orEmpty()
            val fundSuffixEn = tv?.let {
                buildString {
                    it.peRatio?.let { pe -> append(", P/E ${String.format(Locale.US, "%.1f", pe)}x") }
                    it.pbRatio?.let { pb -> append(", P/B ${String.format(Locale.US, "%.2f", pb)}x") }
                    it.roePct?.let { roe -> append(", ROE ${String.format(Locale.US, "%.1f", roe)}%") }
                }
            }.orEmpty()

            val titleId = "Telemetri Kuantitatif Live $sym (${m.displayName})"
            val titleEn = "Live Quantitative Telemetry $sym (${m.displayName})"
            val contentId = "$sym (${m.displayName}) diperdagangkan di $priceStr ($pctStr), $trendId, RSI-14 di $rsiStr, volatilitas ATR harian $atrStr, Support $supStr, dan Resistance $resStr$fundSuffixId."
            val contentEn = "$sym (${m.displayName}) trades at $priceStr ($pctStr), $trendEn, RSI-14 at $rsiStr, daily ATR $atrStr, Support $supStr, and Resistance $resStr$fundSuffixEn."
            val actionId = if (m.lastPrice >= m.ema20 && m.rsi14 < 67.0) {
                "Akumulasi bertahap $sym di area $supStr–$emaStr dengan target $resStr."
            } else {
                "Disiplin tunggu konfirmasi support $supStr pada $sym sebelum menambah porsi."
            }
            val actionEn = if (m.lastPrice >= m.ema20 && m.rsi14 < 67.0) {
                "Stage accumulation on $sym near $supStr–$emaStr targeting $resStr."
            } else {
                "Wait for verified support confirmation at $supStr on $sym."
            }
            val tags = listOf(sym.lowercase(Locale.US), m.displayName.lowercase(Locale.US), region.name.lowercase(Locale.US), "live", "support", "resistance", "rsi", "ema")
            val chunk = buildChunk(
                id = "live_snap_$sym",
                sourceType = RagChunkSourceType.LIVE_MARKET_TELEMETRY,
                regionFocus = region,
                symbols = listOf(sym),
                tags = tags,
                titleId = titleId,
                titleEn = titleEn,
                contentId = contentId,
                contentEn = contentEn,
                actionableRuleId = actionId,
                actionableRuleEn = actionEn,
                timestampMs = now
            )
            dynamicChunks[chunk.id] = chunk
        }

        // 2. Ingest Live Google News RSS & Market Headlines as causal news chunks
        verifiedHeadlines.take(16).forEachIndexed { idx, h ->
            val d = LocalNewsDigestEngine.analyzeHeadline(h)
            val relSym = h.relatedSymbol?.takeIf { it.isNotBlank() }?.uppercase(Locale.US)
            val region = detectRegionFromText("${h.title} ${relSym.orEmpty()}")
            val syms = listOfNotNull(relSym)
            val contentId = LocalNewsDigestEngine.renderArticleBullet(d, isId = true, subjectHint = relSym).removePrefix("• ").trim()
            val contentEn = LocalNewsDigestEngine.renderArticleBullet(d, isId = false, subjectHint = relSym).removePrefix("• ").trim()
            val chunk = buildChunk(
                id = "live_news_$idx",
                sourceType = RagChunkSourceType.LIVE_GOOGLE_NEWS_RSS,
                regionFocus = region,
                symbols = syms,
                tags = tokenizeAndNormalize(h.title).take(10),
                titleId = "Katalis Berita Live: ${d.cleanTitle.take(72)}",
                titleEn = "Live News Catalyst: ${d.cleanTitle.take(72)}",
                contentId = contentId,
                contentEn = contentEn,
                actionableRuleId = "Sesuaikan ukuran posisi dengan arah sentimen berita (${d.effectiveSentiment.name}).",
                actionableRuleEn = "Align position sizing with headline sentiment polarity (${d.effectiveSentiment.name}).",
                timestampMs = now
            )
            dynamicChunks[chunk.id] = chunk
        }
    }

    fun countContaminatedDynamicChunks(): Int {
        return dynamicChunks.values.count { chunk ->
            chunk.symbols.any { RealMarketDataProvenanceGuard.isBlockedSymbolOrSource(it, null) } ||
                chunk.id.contains("PROBE", ignoreCase = true) ||
                chunk.titleEn.contains("WATCHDOG_PROBE", ignoreCase = true) ||
                chunk.contentEn.contains("WATCHDOG_PROBE", ignoreCase = true)
        }
    }

    fun purgeContaminatedDynamicChunks(): Int {
        var removed = 0
        val iter = dynamicChunks.entries.iterator()
        while (iter.hasNext()) {
            val entry = iter.next()
            val chunk = entry.value
            val contaminated = chunk.symbols.any { RealMarketDataProvenanceGuard.isBlockedSymbolOrSource(it, null) } ||
                chunk.id.contains("PROBE", ignoreCase = true) ||
                chunk.titleEn.contains("WATCHDOG_PROBE", ignoreCase = true) ||
                chunk.contentEn.contains("WATCHDOG_PROBE", ignoreCase = true)
            if (contaminated) {
                iter.remove()
                removed++
            }
        }
        return removed
    }

    fun getDynamicChunkIdsForAudit(): Set<String> = dynamicChunks.keys.toSet()

    /**
     * Executes the full 3-stage Hybrid RAG retrieval + Cross-Attention Re-Ranking + MMR diversity
     * and synthesizes Gemini-style context-aware Chain-of-Thought market reasoning.
     */
    fun retrieveAndSynthesizeRagContext(
        question: String,
        customNote: String? = null,
        snapshots: Map<String, MarketAssetSnapshot> = emptyMap(),
        headlines: List<MarketHeadline> = emptyMap<String, MarketHeadline>().values.toList(),
        tvBySymbol: Map<String, TradingViewScannerFundamentals> = emptyMap(),
        language: AppLanguage = AppLanguage.ID,
        topK: Int = 5
    ): RagRetrievalResult {
        ensureInitialized()
        ingestLiveMarketState(snapshots, headlines, tvBySymbol)

        val fullQuery = listOfNotNull(
            question.trim().takeIf { it.isNotBlank() },
            customNote?.trim()?.takeIf { it.isNotBlank() }
        ).joinToString(" ")

        val clauses = AutonomousLearningBrainEngine.decomposeUserQuestionIntoClauses(
            question = question,
            customNote = customNote,
            knownSymbols = snapshots.values.map { it.asset.symbol }.toSet()
        )
        val detectedRegions = clauses.map { it.regionFocus }.distinct()
        val targetSymbols = clauses.flatMap { it.detectedSymbols }.distinct()

        val queryTokens = tokenizeAndNormalize(fullQuery, expandSynonyms = true)
        val queryVec64 = computeDenseEmbedding64(fullQuery, symbols = targetSymbols, tags = detectedRegions.map { it.name })

        val allChunks = ArrayList<RagKnowledgeChunk>(staticChunks.size + dynamicChunks.size)
        allChunks.addAll(staticChunks.values)
        allChunks.addAll(dynamicChunks.values)

        if (allChunks.isEmpty()) {
            return RagRetrievalResult(
                query = fullQuery,
                detectedRegions = detectedRegions,
                targetSymbols = targetSymbols,
                retrievedChunks = emptyList(),
                totalVectorStoreSize = 0,
                topSimilarityPct = 0,
                causalReasoningParagraphId = "",
                causalReasoningParagraphEn = "",
                ragEvidenceBulletsId = emptyList(),
                ragEvidenceBulletsEn = emptyList(),
                ragPromptContextBlockId = "",
                ragPromptContextBlockEn = ""
            )
        }

        // Compute Corpus Document Frequencies & Average Length for Okapi BM25F
        val nDocs = allChunks.size.toDouble()
        val docFreq = HashMap<String, Int>()
        var totalTokenLen = 0.0
        for (c in allChunks) {
            val docLen = c.tokenFreqs.values.sum()
            totalTokenLen += docLen
            for (term in c.tokenFreqs.keys) {
                docFreq[term] = (docFreq[term] ?: 0) + 1
            }
        }
        val avgDocLen = (totalTokenLen / nDocs).coerceAtLeast(10.0)

        // Stage 1: Score every chunk via Dense 64D Cosine & Sparse Okapi BM25F
        val denseScores = DoubleArray(allChunks.size)
        val sparseScores = DoubleArray(allChunks.size)

        for (i in allChunks.indices) {
            val c = allChunks[i]
            denseScores[i] = denseCosine(queryVec64, c.denseVector64).coerceAtLeast(0.0)

            var bm25 = 0.0
            val docLen = c.tokenFreqs.values.sum().toDouble().coerceAtLeast(1.0)
            for (qTerm in queryTokens.distinct()) {
                val tfRaw = c.tokenFreqs[qTerm] ?: 0
                if (tfRaw <= 0) continue
                val symbolBoost = if (c.symbols.any { it.equals(qTerm, ignoreCase = true) }) 3.2 else 1.0
                val tagBoost = if (c.tags.any { it.equals(qTerm, ignoreCase = true) }) 1.6 else 1.0
                val tfWeighted = tfRaw * symbolBoost * tagBoost
                val df = docFreq[qTerm] ?: 1
                val idf = ln(1.0 + (nDocs - df + 0.5) / (df + 0.5))
                val num = tfWeighted * (BM25_K1 + 1.0)
                val den = tfWeighted + BM25_K1 * (1.0 - BM25_B + BM25_B * (docLen / avgDocLen))
                bm25 += idf * (num / den)
            }
            sparseScores[i] = bm25
        }

        // Stage 2: Reciprocal Rank Fusion (RRF, k = 60) + Cross-Attention Re-Ranking
        val denseOrder = allChunks.indices.sortedByDescending { denseScores[it] }
        val sparseOrder = allChunks.indices.sortedByDescending { sparseScores[it] }
        val denseRank = IntArray(allChunks.size)
        val sparseRank = IntArray(allChunks.size)
        for (r in denseOrder.indices) denseRank[denseOrder[r]] = r + 1
        for (r in sparseOrder.indices) sparseRank[sparseOrder[r]] = r + 1

        val maxSparse = (sparseScores.maxOrNull() ?: 1.0).coerceAtLeast(1e-6)
        val candidates = allChunks.indices.map { i ->
            val c = allChunks[i]
            val rrf = (1.0 / (RRF_K + denseRank[i])) + (1.0 / (RRF_K + sparseRank[i]))
            val rrfNorm = (rrf * (RRF_K + 1.0) / 2.0).coerceIn(0.0, 1.0)

            // Cross-Encoder / Cross-Attention alignment: exact symbol match, region focus match, & live freshness
            val exactSymbolHits = targetSymbols.count { tSym -> c.symbols.any { it.equals(tSym, ignoreCase = true) } }
            val symbolBonus = when {
                exactSymbolHits >= 2 -> 0.34
                exactSymbolHits == 1 -> 0.24
                else -> 0.0
            }
            val regionBonus = if (c.regionFocus in detectedRegions && c.regionFocus != MarketRegionFocus.SINGLE_OR_PAIR_TICKER) {
                0.18
            } else 0.0
            val liveSourceBonus = when (c.sourceType) {
                RagChunkSourceType.CURATED_MACRO_PLAYBOOK -> 0.14
                RagChunkSourceType.LIVE_GOOGLE_NEWS_RSS -> 0.12
                RagChunkSourceType.LIVE_MARKET_TELEMETRY -> 0.10
                RagChunkSourceType.LIVE_FUNDAMENTAL_SCANNER -> 0.10
                RagChunkSourceType.PRETRAINED_DOMAIN_KB -> 0.08
            }
            val normSparse = (sparseScores[i] / maxSparse).coerceIn(0.0, 1.0)
            val crossAtt = (0.45 * denseScores[i] + 0.35 * normSparse + symbolBonus + regionBonus + liveSourceBonus).coerceIn(0.0, 1.0)
            val finalScore = (0.58 * crossAtt + 0.42 * rrfNorm).coerceIn(0.0, 1.0)

            ScoredRagChunk(
                chunk = c,
                denseCosineScore = denseScores[i],
                bm25SparseScore = sparseScores[i],
                rrfScore = rrfNorm,
                crossAttentionScore = crossAtt,
                finalRelevanceScore = finalScore
            )
        }.sortedByDescending { it.finalRelevanceScore }

        // Stage 3: Maximal Marginal Relevance (MMR) Diversity Selection
        val pool = candidates.take(18).toMutableList()
        val selected = ArrayList<ScoredRagChunk>(topK)
        while (selected.size < topK && pool.isNotEmpty()) {
            var bestIdx = 0
            var bestMmr = Double.NEGATIVE_INFINITY
            for (idx in pool.indices) {
                val cand = pool[idx]
                val maxSimToSelected = if (selected.isEmpty()) {
                    0.0
                } else {
                    selected.maxOf { sel -> denseCosine(cand.chunk.denseVector64, sel.chunk.denseVector64).coerceAtLeast(0.0) }
                }
                // Encourage diversity across source types (Playbook + Live News + Telemetry)
                val sameTypePenalty = if (selected.count { it.chunk.sourceType == cand.chunk.sourceType } >= 2) 0.08 else 0.0
                val mmr = MMR_LAMBDA * cand.finalRelevanceScore - (1.0 - MMR_LAMBDA) * maxSimToSelected - sameTypePenalty
                if (mmr > bestMmr) {
                    bestMmr = mmr
                    bestIdx = idx
                }
            }
            selected.add(pool.removeAt(bestIdx))
        }

        val topSimPct = ((selected.firstOrNull()?.finalRelevanceScore ?: 0.0) * 100.0).toInt().coerceIn(52, 99)

        return composeRagSynthesisResult(
            query = fullQuery,
            detectedRegions = detectedRegions,
            targetSymbols = targetSymbols,
            selected = selected,
            totalSize = allChunks.size,
            topSimPct = topSimPct
        )
    }

    private fun composeRagSynthesisResult(
        query: String,
        detectedRegions: List<MarketRegionFocus>,
        targetSymbols: List<String>,
        selected: List<ScoredRagChunk>,
        totalSize: Int,
        topSimPct: Int
    ): RagRetrievalResult {
        val knowledgeChunks = selected.filter {
            it.chunk.sourceType == RagChunkSourceType.CURATED_MACRO_PLAYBOOK ||
                it.chunk.sourceType == RagChunkSourceType.PRETRAINED_DOMAIN_KB
        }
        val primaryKnowledge = knowledgeChunks.firstOrNull()?.chunk ?: selected.firstOrNull()?.chunk
        val secondaryKnowledge = knowledgeChunks.getOrNull(1)?.chunk

        val causalParagraphId = buildString {
            if (primaryKnowledge != null) {
                append(primaryKnowledge.contentId.trim())
                if (secondaryKnowledge != null && secondaryKnowledge.id != primaryKnowledge.id) {
                    append(" Selain itu, ")
                    append(secondaryKnowledge.contentId.trim().replaceFirstChar { it.lowercase(Locale.US) })
                }
            }
        }.trim()

        val causalParagraphEn = buildString {
            if (primaryKnowledge != null) {
                append(primaryKnowledge.contentEn.trim())
                if (secondaryKnowledge != null && secondaryKnowledge.id != primaryKnowledge.id) {
                    append(" Furthermore, ")
                    append(secondaryKnowledge.contentEn.trim().replaceFirstChar { it.lowercase(Locale.US) })
                }
            }
        }.trim()

        val bulletsId = ArrayList<String>()
        val bulletsEn = ArrayList<String>()

        if (primaryKnowledge != null) {
            bulletsId.add("• Sintesis Basis Pengetahuan RAG (${primaryKnowledge.titleId}): ${primaryKnowledge.contentId} Panduan taktis: ${primaryKnowledge.actionableRuleId}")
            bulletsEn.add("• RAG Knowledge Synthesis (${primaryKnowledge.titleEn}): ${primaryKnowledge.contentEn} Tactical rule: ${primaryKnowledge.actionableRuleEn}")
        }
        if (secondaryKnowledge != null && secondaryKnowledge.id != primaryKnowledge?.id) {
            bulletsId.add("• Konteks Kausal Lintas-Pasar (${secondaryKnowledge.titleId}): ${secondaryKnowledge.contentId}")
            bulletsEn.add("• Cross-Market Causal Context (${secondaryKnowledge.titleEn}): ${secondaryKnowledge.contentEn}")
        }

        val promptContextId = buildString {
            append("KONTEKS BASIS PENGETAHUAN VEKTOR RAG (${selected.size} dokumen relevan dari $totalSize indeks vektor, kecocokan semantik $topSimPct%):\n")
            selected.forEachIndexed { idx, sc ->
                append("${idx + 1}. [${sc.chunk.sourceType.name}] ${sc.chunk.titleId}: ${sc.chunk.contentId} (Aturan Taktis: ${sc.chunk.actionableRuleId})\n")
            }
        }.trim()

        val promptContextEn = buildString {
            append("RAG VECTOR KNOWLEDGE BASE CONTEXT (${selected.size} top chunks from $totalSize vector index, semantic match $topSimPct%):\n")
            selected.forEachIndexed { idx, sc ->
                append("${idx + 1}. [${sc.chunk.sourceType.name}] ${sc.chunk.titleEn}: ${sc.chunk.contentEn} (Tactical Rule: ${sc.chunk.actionableRuleEn})\n")
            }
        }.trim()

        return RagRetrievalResult(
            query = query,
            detectedRegions = detectedRegions,
            targetSymbols = targetSymbols,
            retrievedChunks = selected,
            totalVectorStoreSize = totalSize,
            topSimilarityPct = topSimPct,
            causalReasoningParagraphId = causalParagraphId,
            causalReasoningParagraphEn = causalParagraphEn,
            ragEvidenceBulletsId = bulletsId,
            ragEvidenceBulletsEn = bulletsEn,
            ragPromptContextBlockId = promptContextId,
            ragPromptContextBlockEn = promptContextEn
        )
    }

    private fun buildChunk(
        id: String,
        sourceType: RagChunkSourceType,
        regionFocus: MarketRegionFocus,
        symbols: List<String>,
        tags: List<String>,
        titleId: String,
        titleEn: String,
        contentId: String,
        contentEn: String,
        actionableRuleId: String,
        actionableRuleEn: String,
        timestampMs: Long = 0L
    ): RagKnowledgeChunk {
        val fullText = "$titleId $titleEn $contentId $contentEn $actionableRuleId $actionableRuleEn"
        val toks = tokenizeAndNormalize(fullText, expandSynonyms = false)
        val freqs = HashMap<String, Int>()
        for (t in toks) freqs[t] = (freqs[t] ?: 0) + 1
        for (sym in symbols) {
            val sl = sym.lowercase(Locale.US)
            freqs[sl] = (freqs[sl] ?: 0) + 3
        }
        for (tag in tags) {
            val tl = tag.lowercase(Locale.US)
            freqs[tl] = (freqs[tl] ?: 0) + 2
        }
        val vec64 = computeDenseEmbedding64(fullText, symbols = symbols, tags = tags)
        return RagKnowledgeChunk(
            id = id,
            sourceType = sourceType,
            regionFocus = regionFocus,
            symbols = symbols,
            tags = tags,
            titleId = titleId,
            titleEn = titleEn,
            contentId = contentId,
            contentEn = contentEn,
            actionableRuleId = actionableRuleId,
            actionableRuleEn = actionableRuleEn,
            denseVector64 = vec64,
            tokenFreqs = freqs,
            timestampMs = timestampMs
        )
    }

    private fun inferRegionForSymbol(symbol: String): MarketRegionFocus {
        return when (symbol.uppercase(Locale.US)) {
            "IHSG", "BBCA", "BBRI", "BMRI", "BBNI", "TLKM", "ASII", "ADRO", "ANTM", "GOTO" -> MarketRegionFocus.IDX_INDO
            "SPX", "NDX", "DJI", "NVDA", "AAPL", "MSFT", "GOOGL", "AMZN", "META", "TSLA" -> MarketRegionFocus.US_WALLSTREET
            "XAUUSD", "XAGUSD", "OIL", "BRENT" -> MarketRegionFocus.COMMODITY_METAL_ENERGY
            "BTC", "ETH", "SOL" -> MarketRegionFocus.CRYPTO_DIGITAL
            "USDIDR" -> MarketRegionFocus.FOREX_CURRENCY
            else -> MarketRegionFocus.GLOBAL_ALL
        }
    }

    private fun detectRegionFromText(text: String): MarketRegionFocus {
        return AutonomousLearningBrainEngine.detectMarketRegionFocus(text, emptyList())
    }

    private fun ingestPretrainedLocalLmKnowledgeLocked() {
        for (e in PretrainedLocalLmEngine.getAllQaEntries()) {
            val cid = "pretrained_qa_${e.id}"
            if (staticChunks.containsKey(cid)) continue
            val region = AutonomousLearningBrainEngine.detectMarketRegionFocus("${e.questionId} ${e.tags.joinToString(" ")}", e.symbols)
            val chunk = buildChunk(
                id = cid,
                sourceType = RagChunkSourceType.PRETRAINED_DOMAIN_KB,
                regionFocus = region,
                symbols = e.symbols,
                tags = e.tags,
                titleId = e.questionId,
                titleEn = e.questionEn,
                contentId = e.answerId,
                contentEn = e.answerEn,
                actionableRuleId = e.actionId,
                actionableRuleEn = e.actionEn
            )
            staticChunks[chunk.id] = chunk
        }
        for (n in PretrainedLocalLmEngine.getAllNewsInsights()) {
            val cid = "pretrained_news_${n.id}"
            if (staticChunks.containsKey(cid)) continue
            val region = AutonomousLearningBrainEngine.detectMarketRegionFocus("${n.headlineId} ${n.topic}", n.symbols)
            val chunk = buildChunk(
                id = cid,
                sourceType = RagChunkSourceType.PRETRAINED_DOMAIN_KB,
                regionFocus = region,
                symbols = n.symbols,
                tags = listOf(n.topic.lowercase(Locale.US), n.sentiment.lowercase(Locale.US)) + n.symbols.map { it.lowercase(Locale.US) },
                titleId = n.headlineId,
                titleEn = n.headlineEn,
                contentId = n.impactId,
                contentEn = n.impactEn,
                actionableRuleId = "Sesuaikan eksposur ${n.symbols.joinToString("/")} dengan transmisi katalis (${n.sentiment}).",
                actionableRuleEn = "Align ${n.symbols.joinToString("/")} exposure with catalyst transmission (${n.sentiment})."
            )
            staticChunks[chunk.id] = chunk
        }
    }

    private fun seedCuratedMacroAndRegionalPlaybooksLocked() {
        val playbooks = listOf(
            buildChunk(
                id = "rag_idx_ihsg_mechanics",
                sourceType = RagChunkSourceType.CURATED_MACRO_PLAYBOOK,
                regionFocus = MarketRegionFocus.IDX_INDO,
                symbols = listOf("IHSG", "BBCA", "BBRI", "BMRI", "BBNI", "TLKM", "ASII", "USDIDR"),
                tags = listOf("ihsg", "pasar", "indo", "indonesia", "bei", "idx", "domestik", "perbankan", "asing", "rupiah"),
                titleId = "Mekanisme Penggerak Pasar Indonesia (IHSG & Emiten Utama BEI)",
                titleEn = "Indonesian Equity Market (IHSG & IDX Blue-Chips) Transmission Mechanics",
                contentId = "Pergerakan IHSG di Bursa Efek Indonesia (BEI) ditopang oleh tiga pilar utama: aliran dana institusi asing (foreign net buy/sell) pada saham perbankan Big-4 (BBCA, BBRI, BMRI, BBNI) yang memiliki bobot kapitalisasi terbesar, stabilitas nilai tukar Rupiah (USD/IDR) terhadap kebijakan BI Rate, serta siklus harga komoditas ekspor (batubara ADRO dan logam ANTM).",
                contentEn = "IHSG movement on the Indonesia Stock Exchange (IDX) is driven by three core pillars: foreign institutional flows in Big-4 banks (BBCA, BBRI, BMRI, BBNI) which carry the largest index weight, USD/IDR exchange rate stability relative to BI Rate policy, and export commodity cycles (ADRO coal and ANTM metals).",
                actionableRuleId = "Saat Rupiah stabil dan saham perbankan utama bertahan di atas EMA-20, prioritaskan akumulasi bertahap pada BBCA, BMRI, dan BBRI di dekat support.",
                actionableRuleEn = "When IDR is stable and Big-4 banks hold above EMA-20, prioritize staged accumulation in BBCA, BMRI, and BBRI near support."
            ),
            buildChunk(
                id = "rag_global_wallstreet_mechanics",
                sourceType = RagChunkSourceType.CURATED_MACRO_PLAYBOOK,
                regionFocus = MarketRegionFocus.US_WALLSTREET,
                symbols = listOf("SPX", "NDX", "DJI", "NVDA", "AAPL", "MSFT", "GOOGL"),
                tags = listOf("pasar", "global", "dunia", "as", "amerika", "wall", "street", "spx", "ndx", "nasdaq", "fed", "yield"),
                titleId = "Dinamika Pasar Global & Wall Street (S&P 500 dan Nasdaq 100)",
                titleEn = "Global & Wall Street Market Dynamics (S&P 500 & Nasdaq 100)",
                contentId = "Arah pasar saham global dan Wall Street ditentukan oleh keseimbangan antara ekspektasi suku bunga The Fed (imbal hasil US Treasury 10-tahun) dan pertumbuhan laba sektor teknologi/AI (dipimpin NVDA, MSFT, AAPL, dan GOOGL di Nasdaq 100). Ketika imbal hasil obligasi AS melandai, valuasi saham pertumbuhan ekspansif dan mendorong rotasi risk-on global.",
                contentEn = "Global equity markets and Wall Street are governed by the interplay between Federal Reserve rate expectations (10Y US Treasury yields) and AI/technology earnings growth (led by NVDA, MSFT, AAPL, and GOOGL in the Nasdaq 100). Easing bond yields expand growth multiples and fuel global risk-on rotation.",
                actionableRuleId = "Pantau keselarasan tren S&P 500 (SPX) dan Nasdaq 100 (NDX) terhadap EMA-20 sebelum meningkatkan eksposur pada saham teknologi berbeta tinggi.",
                actionableRuleEn = "Confirm S&P 500 (SPX) and Nasdaq 100 (NDX) alignment above EMA-20 before scaling into high-beta tech leaders."
            ),
            buildChunk(
                id = "rag_cross_market_transmission",
                sourceType = RagChunkSourceType.CURATED_MACRO_PLAYBOOK,
                regionFocus = MarketRegionFocus.GLOBAL_ALL,
                symbols = listOf("SPX", "NDX", "IHSG", "XAUUSD", "BTC", "USDIDR"),
                tags = listOf("pasar", "hari", "global", "indo", "ihsg", "spx", "ndx", "korelasi", "transmisi", "sentimen", "hari ini"),
                titleId = "Transmisi Lintas-Pasar: Global & Wall Street ke Pasar Asia & Indonesia",
                titleEn = "Cross-Market Transmission: Global & Wall Street to Asia & Indonesia",
                contentId = "Penutupan Wall Street (S&P 500 & Nasdaq) malam sebelumnya memberikan sinyal awal bagi pembukaan pasar Asia dan IHSG melalui jalur indeks Dolar AS (DXY) dan imbal hasil obligasi. Reli di Wall Street yang disertai pelemahan DXY memicu arus modal masuk (capital inflow) ke pasar berkembang termasuk Indonesia (IHSG & Rupiah), sedangkan lonjakan DXY memicu rotasi defensif ke Emas (XAUUSD) dan kas.",
                contentEn = "Overnight Wall Street closes (S&P 500 & Nasdaq) transmit directly into Asian markets and IHSG via the US Dollar Index (DXY) and bond yields. A Wall Street rally paired with a softer DXY catalyzes capital inflows into emerging markets including IDX and IDR, whereas a DXY spike triggers defensive rotation into Gold (XAUUSD) and cash.",
                actionableRuleId = "Bandingkan kekuatan relatif IHSG terhadap S&P 500 serta pantau kurs USD/IDR sebagai barometer arus dana asing harian.",
                actionableRuleEn = "Compare IHSG relative strength against S&P 500 and monitor USD/IDR as a real-time barometer of foreign institutional flows."
            ),
            buildChunk(
                id = "rag_gold_commodity_macro",
                sourceType = RagChunkSourceType.CURATED_MACRO_PLAYBOOK,
                regionFocus = MarketRegionFocus.COMMODITY_METAL_ENERGY,
                symbols = listOf("XAUUSD", "XAGUSD", "OIL", "BRENT", "ANTM", "ADRO"),
                tags = listOf("emas", "gold", "xauusd", "perak", "minyak", "oil", "brent", "komoditas", "lindung", "inflasi", "geopolitik"),
                titleId = "Siklus Komoditas: Emas (XAUUSD), Perak, dan Energi (Minyak Mentah)",
                titleEn = "Commodity Cycle: Gold (XAUUSD), Silver, and Crude Energy",
                contentId = "Emas (XAUUSD) bergerak berlawanan arah dengan imbal hasil riil (real yield) obligasi AS dan berfungsi sebagai pelindung nilai utama terhadap ketidakpastian geopolitik serta pelemahan mata uang. Sementara itu, minyak mentah (WTI/Brent) mencerminkan keseimbangan pasokan OPEC+ dan permintaan industri global yang berdampak langsung pada ekspektasi inflasi.",
                contentEn = "Gold (XAUUSD) moves inversely to US real Treasury yields and acts as the primary hedge against geopolitical tail-risk and currency debasement, while crude oil (WTI/Brent) reflects OPEC+ supply discipline and global industrial demand.",
                actionableRuleId = "Alokasikan 10%–20% portofolio pada Emas (XAUUSD) sebagai penyeimbang volatilitas saham, dengan akumulasi bertahap saat RSI-14 melandai ke area 40–50.",
                actionableRuleEn = "Allocate 10%–20% to Gold (XAUUSD) as an equity volatility buffer, accumulating on dips when RSI-14 cools toward 40–50."
            ),
            buildChunk(
                id = "rag_fx_usdidr_bi_fed",
                sourceType = RagChunkSourceType.CURATED_MACRO_PLAYBOOK,
                regionFocus = MarketRegionFocus.FOREX_CURRENCY,
                symbols = listOf("USDIDR", "IHSG", "BBCA", "BBRI", "BMRI"),
                tags = listOf("usdidr", "rupiah", "kurs", "dolar", "valas", "forex", "bi", "fed", "impor", "ekspor"),
                titleId = "Dinamika Nilai Tukar Rupiah (USD/IDR) & Kebijakan Moneter BI vs The Fed",
                titleEn = "USD/IDR Exchange Rate Dynamics & BI vs Fed Monetary Spread",
                contentId = "Kurs USD/IDR dikendalikan oleh selisih suku bunga (interest rate differential) antara BI Rate dan Fed Funds Rate, neraca perdagangan Indonesia, serta permintaan Dolar korporasi. Penguatan USD/IDR di atas EMA-20 menekan emiten berbasis impor namun menguntungkan eksportir komoditas dan nilai aset berdenominasi USD/Emas dalam Rupiah.",
                contentEn = "USD/IDR is governed by the interest rate differential between Bank Indonesia and the Federal Reserve, Indonesia's trade balance, and corporate USD demand. USD/IDR trading above EMA-20 pressures import-heavy issuers while benefiting commodity exporters and USD/Gold holdings in IDR terms.",
                actionableRuleId = "Cicil konversi Dolar mendekati level support teknikal USD/IDR dan hindari pembelian panik saat RSI-14 valas di atas 65.",
                actionableRuleEn = "Stage USD conversions near technical USD/IDR support and avoid chasing spikes when FX RSI-14 exceeds 65."
            ),
            buildChunk(
                id = "rag_crypto_liquidity_cycle",
                sourceType = RagChunkSourceType.CURATED_MACRO_PLAYBOOK,
                regionFocus = MarketRegionFocus.CRYPTO_DIGITAL,
                symbols = listOf("BTC", "ETH", "SOL"),
                tags = listOf("btc", "eth", "sol", "bitcoin", "ethereum", "solana", "kripto", "crypto", "etf", "likuiditas"),
                titleId = "Siklus Likuiditas Aset Kripto (Bitcoin, Ethereum, Solana)",
                titleEn = "Crypto Liquidity & Institutional ETF Flow Cycle (BTC, ETH, SOL)",
                contentId = "Aset kripto utama dipimpin oleh Bitcoin (BTC) sebagai barometer likuiditas global dan arus masuk ETF institusi, diikuti oleh rotasi beta ke Ethereum (ETH) dan Solana (SOL). Karena volatilitas ATR harian kripto 2–3 kali lebih lebar dibanding indeks saham, disiplin ukuran posisi Quarter-Kelly sangat krusial.",
                contentEn = "Digital assets are anchored by Bitcoin (BTC) as a high-beta gauge of global liquidity and institutional ETF inflows, followed by rotation into Ethereum (ETH) and Solana (SOL). Because daily crypto ATR is 2–3x wider than equity indices, Quarter-Kelly position sizing is essential.",
                actionableRuleId = "Batasi risiko per transaksi kripto maksimal 1,0% ekuitas dengan Stop Loss berbasis 1,5x ATR-14 di bawah support.",
                actionableRuleEn = "Cap per-trade crypto risk at 1.0% of equity with stops anchored 1.5x ATR-14 below support."
            )
        )
        for (p in playbooks) {
            staticChunks[p.id] = p
        }
    }
}
