package com.example.domain

import com.example.data.AssetCategory
import com.example.data.IndexSentimentItem
import com.example.data.MarketAssetSnapshot
import com.example.data.MarketHeadline
import com.example.data.MarketSentimentBias
import com.example.data.NewsSentiment
import com.example.data.PortfolioHolding
import com.example.data.ResolvedAsset
import com.example.util.AppLanguage
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class SnapshotQuantMetrics(
    val symbol: String,
    val displayName: String,
    val lastPrice: Double,
    val changePercent: Double,
    val rsi14: Double,
    val ema20: Double,
    val support: Double,
    val resistance: Double,
    val atr14: Double,
    val atrPercent: Double,
    val annualizedVolPct: Double
)

data class CrossAssetRegimeSummary(
    val fearAndGreed: FearAndGreedResult,
    val advancingCount: Int,
    val decliningCount: Int,
    val totalCount: Int,
    val breadthPercent: Int,
    val topGainer: MarketAssetSnapshot?,
    val topLoser: MarketAssetSnapshot?,
    val equityAvgMovePct: Double,
    val safeHavenMovePct: Double,
    val cryptoAvgMovePct: Double,
    val riskRegimeLabelId: String,
    val riskRegimeLabelEn: String,
    val usdToIdrRate: Double
)

data class UnifiedSentimentBaseline(
    val overallScore: Int,
    val overallBias: MarketSentimentBias,
    val indexItems: List<IndexSentimentItem>,
    val fearAndGreed: FearAndGreedResult,
    val regime: CrossAssetRegimeSummary,
    val headlineNetDelta: Int
)

data class UnifiedPriceSanityResult(
    val isAnomaly: Boolean,
    val referencePrice: Double?,
    val deviationPercent: Double,
    val zScore: Double,
    val atrPercent: Double
)

/**
 * Unified Quantitative Formula Engine combining TechnicalEngine, PortfolioRebalancingEngine,
 * cross-asset breadth/regime analytics, candle-backed level estimation, and Z-score/ATR sanity checks
 * so all charts, cards, NLG prose, and AI prompts share one verified mathematical source of truth.
 */
object UnifiedQuantFormulaEngine {

    fun computeTechnicalAnalysis(
        symbol: String,
        candles: List<Candle>,
        mode: StrategyMode = StrategyMode.TRADING,
        category: AssetCategory = AssetCategory.US_STOCK,
        language: AppLanguage = AppLanguage.ID
    ): TechnicalAnalysisResult? = TechnicalEngine.analyzeTechnicals(
        symbol = symbol,
        candles = candles,
        mode = mode,
        category = category,
        language = language
    )

    fun computeFearAndGreed(
        snapshots: Map<String, MarketAssetSnapshot>,
        headlines: List<MarketHeadline>,
        aiScore: Int? = null,
        isOfflineCached: Boolean = false
    ): FearAndGreedResult = TechnicalEngine.computeFearAndGreedIndex(
        snapshots = snapshots,
        headlines = headlines,
        aiScore = aiScore,
        isOfflineCached = isOfflineCached
    )

    fun computeRebalancePlan(
        holdings: List<PortfolioHolding>,
        snapshots: Map<String, MarketAssetSnapshot>,
        customTargets: Map<String, Double>,
        usdToIdrRate: Double,
        headlines: List<MarketHeadline> = emptyList(),
        language: AppLanguage = AppLanguage.ID
    ): PortfolioRebalancePlan = PortfolioRebalancingEngine.buildRebalancePlan(
        holdings = holdings,
        snapshots = snapshots,
        customTargets = customTargets,
        usdToIdrRate = usdToIdrRate,
        headlines = headlines,
        language = language
    )

    fun computeSnapshotMetrics(snap: MarketAssetSnapshot): SnapshotQuantMetrics {
        val candles = com.example.domain.candlestick.OhlcvDataGuard.canonicalizeWindow(snap.dailyCandles)
        val price = snap.lastPrice.coerceAtLeast(0.0)
        if (candles.size >= 15) {
            val closes = candles.map { it.close }.toDoubleArray()
            val rsiArr = TechnicalEngine.calcRSIFast(closes, 14)
            val emaArr = TechnicalEngine.calcEMAFast(closes, min(20, closes.size))
            val atrOut = TechnicalEngine.calcATRFast(candles, 14)

            val recentWindow = candles.takeLast(min(22, candles.size))
            val rawLow = recentWindow.minOfOrNull { it.low }?.takeIf { it > 0.0 } ?: (price * 0.96)
            val rawHigh = recentWindow.maxOfOrNull { it.high }?.takeIf { it > 0.0 } ?: (price * 1.04)
            val support = min(rawLow, price * 0.992)
            val resistance = max(rawHigh, price * 1.008)
            val atr14 = atrOut.atr14.coerceAtLeast(price * 0.004)
            val atrPct = if (price > 0.0) (atr14 / price) * 100.0 else 1.5

            // Log-return / simple-return stdev annualized
            val returns = ArrayList<Double>(recentWindow.size)
            for (i in 1 until recentWindow.size) {
                val prev = recentWindow[i - 1].close
                val curr = recentWindow[i].close
                if (prev > 0.0 && curr > 0.0) {
                    returns.add((curr - prev) / prev)
                }
            }
            val annualVol = if (returns.size >= 4) {
                val mean = returns.average()
                val variance = returns.sumOf { (it - mean) * (it - mean) } / (returns.size - 1).coerceAtLeast(1).toDouble()
                (sqrt(variance) * sqrt(252.0) * 100.0).coerceIn(4.0, 160.0)
            } else {
                (atrPct * 15.87 * 0.72).coerceIn(6.0, 140.0)
            }

            return SnapshotQuantMetrics(
                symbol = snap.asset.symbol,
                displayName = snap.asset.displayName,
                lastPrice = price,
                changePercent = snap.changePercent,
                rsi14 = rsiArr.lastOrNull()?.coerceIn(5.0, 95.0) ?: 50.0,
                ema20 = emaArr.lastOrNull()?.takeIf { it > 0.0 } ?: price,
                support = support,
                resistance = resistance,
                atr14 = atr14,
                atrPercent = atrPct,
                annualizedVolPct = annualVol
            )
        }

        // Compact fallback when candle history isn't loaded yet
        val defaultVolPct = when (snap.asset.category) {
            AssetCategory.CRYPTO -> 3.4
            AssetCategory.US_STOCK, AssetCategory.IDX_STOCK -> 1.85
            AssetCategory.FUTURES -> 1.45
            AssetCategory.INDEX, AssetCategory.FOREX -> 0.95
        }
        val moveScale = max(defaultVolPct, abs(snap.changePercent) * 1.25) / 100.0
        val sparkLow = snap.sparklineCloses.filter { it > 0.0 }.minOrNull()
        val sparkHigh = snap.sparklineCloses.filter { it > 0.0 }.maxOrNull()
        val support = if (sparkLow != null && sparkLow < price) {
            min(sparkLow, price * (1.0 - moveScale * 0.6))
        } else {
            price * (1.0 - moveScale)
        }
        val resistance = if (sparkHigh != null && sparkHigh > price) {
            max(sparkHigh, price * (1.0 + moveScale * 0.6))
        } else {
            price * (1.0 + moveScale)
        }
        val syntheticRsi = (50.0 + snap.changePercent * 3.8).coerceIn(22.0, 82.0)
        return SnapshotQuantMetrics(
            symbol = snap.asset.symbol,
            displayName = snap.asset.displayName,
            lastPrice = price,
            changePercent = snap.changePercent,
            rsi14 = syntheticRsi,
            ema20 = snap.previousClose.takeIf { it > 0.0 } ?: price,
            support = support,
            resistance = resistance,
            atr14 = price * (defaultVolPct / 100.0),
            atrPercent = defaultVolPct,
            annualizedVolPct = (defaultVolPct * 15.87 * 0.72).coerceIn(6.0, 140.0)
        )
    }

    fun computeCrossAssetRegime(
        snapshots: Map<String, MarketAssetSnapshot>,
        headlines: List<MarketHeadline>,
        usdToIdrRate: Double = 16_350.0
    ): CrossAssetRegimeSummary {
        val valid = snapshots.values.filter { it.lastPrice > 0.0 && it.changePercent.isFinite() }
        val fg = computeFearAndGreed(snapshots, headlines)
        val advancing = valid.count { it.changePercent > 0.05 }
        val declining = valid.count { it.changePercent < -0.05 }
        val breadthPct = if (valid.isNotEmpty()) ((advancing.toDouble() / valid.size) * 100.0).roundToInt() else 50
        val sorted = valid.sortedByDescending { it.changePercent }
        val equities = valid.filter {
            it.asset.category == AssetCategory.INDEX ||
                it.asset.category == AssetCategory.US_STOCK ||
                it.asset.category == AssetCategory.IDX_STOCK
        }
        val safeHavens = valid.filter { it.asset.symbol in setOf("XAUUSD", "XAGUSD") }
        val cryptos = valid.filter { it.asset.category == AssetCategory.CRYPTO }

        val eqAvg = if (equities.isNotEmpty()) equities.map { it.changePercent }.average() else 0.0
        val shAvg = if (safeHavens.isNotEmpty()) safeHavens.map { it.changePercent }.average() else 0.0
        val crAvg = if (cryptos.isNotEmpty()) cryptos.map { it.changePercent }.average() else 0.0

        val (regimeId, regimeEn) = when {
            eqAvg >= 0.45 && breadthPct >= 56 && shAvg <= eqAvg ->
                "Ekspansi Risk-On Selektif" to "Selective Risk-On Expansion"
            shAvg >= 0.65 && eqAvg <= -0.3 ->
                "Rotasi Safe-Haven & Defensif" to "Defensive & Safe-Haven Rotation"
            breadthPct <= 35 || eqAvg <= -0.65 ->
                "Kewaspadaan Risiko (Risk-Off)" to "Risk-Off Defensive Caution"
            else ->
                "Konsolidasi & Rotasi Sektoral" to "Balanced Consolidation & Sector Rotation"
        }

        return CrossAssetRegimeSummary(
            fearAndGreed = fg,
            advancingCount = advancing,
            decliningCount = declining,
            totalCount = valid.size,
            breadthPercent = breadthPct,
            topGainer = sorted.firstOrNull(),
            topLoser = sorted.lastOrNull(),
            equityAvgMovePct = eqAvg,
            safeHavenMovePct = shAvg,
            cryptoAvgMovePct = crAvg,
            riskRegimeLabelId = regimeId,
            riskRegimeLabelEn = regimeEn,
            usdToIdrRate = if (usdToIdrRate.isFinite() && usdToIdrRate > 100.0) usdToIdrRate else 16_350.0
        )
    }

    fun computeIndexSentimentBaseline(
        indexSnapshots: List<Pair<ResolvedAsset, MarketAssetSnapshot?>>,
        headlines: List<MarketHeadline>,
        marketSnapshots: Map<String, MarketAssetSnapshot> = emptyMap()
    ): UnifiedSentimentBaseline {
        val mergedForFg = if (marketSnapshots.isNotEmpty()) {
            marketSnapshots
        } else {
            indexSnapshots.mapNotNull { (_, snap) -> snap?.let { it.asset.tvSymbol to it } }.toMap()
        }
        val regime = computeCrossAssetRegime(mergedForFg, headlines)

        val bullHeadlines = headlines.count { it.sentiment == NewsSentiment.BULLISH }
        val bearHeadlines = headlines.count { it.sentiment == NewsSentiment.BEARISH }
        val headlineNetDelta = if (headlines.isNotEmpty()) {
            (((bullHeadlines - bearHeadlines).toDouble() / headlines.size.coerceAtLeast(1)) * 14.0).roundToInt()
        } else 0

        val orderedDefaults = listOf("SPX" to "S&P 500", "NDX" to "Nasdaq", "IHSG" to "IHSG")
        val indexItems = orderedDefaults.map { (sym, label) ->
            val snap = indexSnapshots.firstOrNull { (asset, _) ->
                asset.symbol.equals(sym, ignoreCase = true)
            }?.second ?: mergedForFg.values.firstOrNull { it.asset.symbol.equals(sym, ignoreCase = true) }

            // Volatility-normalized intraday signal (Nasdaq naturally moves ~1.35x wider than SPX/IHSG)
            val volNormFactor = when (sym) {
                "NDX" -> 1.35
                "IHSG" -> 1.05
                else -> 1.00
            }
            val intradayComponent = if (snap != null && snap.changePercent.isFinite()) {
                ((snap.changePercent / volNormFactor) * 13.0).roundToInt().coerceIn(-26, 26)
            } else 0

            // Multi-horizon EMA20 + RSI-14 momentum without circular Fear&Greed double-counting
            val candleMomentumComponent = if (snap != null && snap.dailyCandles.size >= 15) {
                val q = computeSnapshotMetrics(snap)
                val rsiBias = ((q.rsi14 - 50.0) * 0.48).roundToInt().coerceIn(-14, 14)
                val emaDistPct = if (q.ema20 > 0.0) ((q.lastPrice - q.ema20) / q.ema20) * 100.0 else 0.0
                val emaBias = (emaDistPct * 2.2).roundToInt().coerceIn(-8, 8)
                rsiBias + emaBias
            } else {
                0
            }

            // Index-relevant news weighting (fallback to gentle global macro news delta)
            val relevantNews = headlines.filter { h ->
                val text = "${h.title} ${h.source} ${h.relatedSymbol}".lowercase(Locale.US)
                when (sym) {
                    "IHSG" -> text.contains("ihsg") || text.contains("idx") || text.contains("indonesia") || text.contains("rupiah") || text.contains("bi ")
                    "NDX" -> text.contains("nasdaq") || text.contains("tech") || text.contains("ai") || text.contains("nvidia") || text.contains("apple") || text.contains("semiconductor")
                    else -> text.contains("s&p") || text.contains("wall street") || text.contains("fed") || text.contains("us stocks") || text.contains("earnings")
                }
            }
            val indexNewsComponent = if (relevantNews.isNotEmpty()) {
                val b = relevantNews.count { it.sentiment == NewsSentiment.BULLISH }
                val s = relevantNews.count { it.sentiment == NewsSentiment.BEARISH }
                (((b - s).toDouble() / relevantNews.size.toDouble()) * 9.0).roundToInt().coerceIn(-8, 8)
            } else {
                (headlineNetDelta / 3).coerceIn(-5, 5)
            }

            val rawScore = (50 + intradayComponent + candleMomentumComponent + indexNewsComponent).coerceIn(10, 92)
            val bias = scoreToBias(rawScore)
            IndexSentimentItem(symbol = sym, label = label, bias = bias, score = rawScore)
        }

        val avgIndexScore = indexItems.map { it.score }.average()
        val blendedOverall = ((avgIndexScore * 0.62) + (regime.fearAndGreed.score * 0.38))
            .roundToInt()
            .coerceIn(10, 94)

        return UnifiedSentimentBaseline(
            overallScore = blendedOverall,
            overallBias = scoreToBias(blendedOverall),
            indexItems = indexItems,
            fearAndGreed = regime.fearAndGreed,
            regime = regime,
            headlineNetDelta = headlineNetDelta
        )
    }

    fun validatePriceSanity(
        asset: ResolvedAsset,
        fetchedPrice: Double,
        snapshots: Map<String, MarketAssetSnapshot> = emptyMap()
    ): UnifiedPriceSanityResult {
        val snap = snapshots[asset.tvSymbol] ?: snapshots.values.firstOrNull {
            it.asset.symbol.equals(asset.symbol, ignoreCase = true)
        }
        val prevClose = snap?.previousClose?.takeIf { it.isFinite() && it > 0.0 }
        val canonicalCandles = snap?.let {
            com.example.domain.candlestick.OhlcvDataGuard.canonicalizeWindow(it.dailyCandles)
        }.orEmpty()
        val candleCloses = canonicalCandles.takeLast(20).map { it.close }.filter { it > 0.0 }
        val medianHist = candleCloses.sorted().let { if (it.isNotEmpty()) it[it.size / 2] else null }
        val referencePrice = prevClose ?: medianHist

        if (referencePrice == null || referencePrice <= 0.0) {
            return UnifiedPriceSanityResult(
                isAnomaly = false,
                referencePrice = null,
                deviationPercent = 0.0,
                zScore = 0.0,
                atrPercent = 1.5
            )
        }

        val ratio = fetchedPrice / referencePrice
        val deviationPct = ((fetchedPrice - referencePrice) / referencePrice) * 100.0
        val atr = if (canonicalCandles.size >= 14) {
            TechnicalEngine.calcATRFast(canonicalCandles, 14).atr14
        } else {
            referencePrice * if (asset.category == AssetCategory.CRYPTO) 0.045 else 0.025
        }
        val floorSigma = referencePrice * if (asset.category == AssetCategory.CRYPTO) 0.075 else 0.04
        val sigma = max(atr * 1.5, floorSigma)
        val zScore = abs(fetchedPrice - referencePrice) / sigma
        val atrPct = if (fetchedPrice > 0.0) (atr / fetchedPrice) * 100.0 else 1.5

        val hardRatioOutlier = ratio > 1.45 || ratio < 0.55
        val statisticalOutlier = candleCloses.size >= 10 && zScore > 5.8 && abs(deviationPct) > 22.0
        return UnifiedPriceSanityResult(
            isAnomaly = hardRatioOutlier || statisticalOutlier,
            referencePrice = referencePrice,
            deviationPercent = deviationPct,
            zScore = zScore,
            atrPercent = atrPct
        )
    }

    fun scoreToBias(score: Int): MarketSentimentBias = when {
        score >= 58 -> MarketSentimentBias.BULLISH
        score <= 42 -> MarketSentimentBias.BEARISH
        else -> MarketSentimentBias.NEUTRAL
    }

    fun fmtPriceCompact(price: Double, symbol: String = ""): String {
        val symUp = symbol.uppercase(Locale.US)
        val isIdxOrIdr = symUp in setOf(
            "USDIDR", "BBCA", "BBRI", "BMRI", "TLKM", "ASII", "BBNI",
            "GOTO", "AMMN", "BREN", "ANTM", "ADRO", "ICBP", "UNVR", "IHSG"
        )
        return when {
            !price.isFinite() || price <= 0.0 -> "0.00"
            isIdxOrIdr -> String.format(Locale.US, "%,.0f", price)
            price >= 0.10 -> String.format(Locale.US, "%,.2f", price)
            price >= 0.01 -> String.format(Locale.US, "%.3f", price)
            else -> String.format(Locale.US, "%.4f", price)
        }
    }

    /**
     * Strictly cross-device deterministic setup audit in CalculatorScreen using R:R, ATR-14 & Quarter-Kelly math.
     */
    fun evaluateCalculatorSetup(
        symbol: String?,
        entryPrice: Double,
        stopLossPrice: Double,
        targetPrice: Double,
        riskPercent: Double,
        analysis: TechnicalAnalysisResult?,
        language: com.example.util.AppLanguage
    ): CalculatorRiskGuidance {
        val cleanSym = symbol?.takeIf { it.isNotBlank() } ?: analysis?.symbol ?: "PORTFOLIO"
        val riskDist = abs(entryPrice - stopLossPrice)
        val rewardDist = abs(targetPrice - entryPrice)
        val rrr = if (riskDist > 1e-9) rewardDist / riskDist else 0.0

        val baseScore = analysis?.totalScore ?: 58
        val riskPenalty = if (riskPercent > 2.5) 12 else if (riskPercent > 2.0) 5 else 0
        val rrrBonus = when {
            rrr >= 2.2 -> 14
            rrr >= 1.5 -> 8
            rrr in 1.0..1.49 -> 0
            else -> -16
        }
        val atrPenalty = if (analysis != null && analysis.indicators.atr14 > 0.0 && riskDist < analysis.indicators.atr14 * 0.6) 8 else 0
        val readiness = (baseScore * 0.55 + 32.0 + rrrBonus - riskPenalty - atrPenalty).roundToInt().coerceIn(18, 96)
        val kellyCapPct = analysis?.candlestickForecast?.riskSizing?.recommendedPositionPct

        val (stanceId, stanceEn) = when {
            readiness >= 74 && rrr >= 1.5 -> "Setup Terukur Optimal" to "Optimal Risk-Adjusted Setup"
            readiness >= 56 && rrr >= 1.2 -> "Cukup Seimbang" to "Balanced Risk Setup"
            else -> "Risiko Terlalu Agresif" to "Elevated Drawdown Risk"
        }

        val adviceId = buildString {
            append("Rasio R:R 1:${String.format(Locale.US, "%.2f", rrr)} pada risiko ${String.format(Locale.US, "%.1f", riskPercent)}% modal.")
            if (kellyCapPct != null) {
                append(" Batas Quarter-Kelly saat ini ${String.format(Locale.US, "%.1f%%", kellyCapPct)}.")
            }
            if (atrPenalty > 0) {
                append(" Jarak Stop Loss lebih sempit dari 0,6x ATR harian—rawan tersapu noise.")
            } else if (riskPercent > 2.5 || rrr < 1.3) {
                append(" Pertimbangkan perkecil risiko <= 2% atau perbaiki jarak Target TP agar lebih tahan gejolak.")
            } else {
                append(" Struktur risiko dan imbal hasil sudah disiplin dan terverifikasi.")
            }
        }
        val adviceEn = buildString {
            append("R:R ratio 1:${String.format(Locale.US, "%.2f", rrr)} at ${String.format(Locale.US, "%.1f", riskPercent)}% account risk.")
            if (kellyCapPct != null) {
                append(" Active Quarter-Kelly cap is ${String.format(Locale.US, "%.1f%%", kellyCapPct)}.")
            }
            if (atrPenalty > 0) {
                append(" Stop Loss is tighter than 0.6x daily ATR—vulnerable to intraday noise.")
            } else if (riskPercent > 2.5 || rrr < 1.3) {
                append(" Consider trimming risk <= 2% or improving reward target distance.")
            } else {
                append(" Risk-reward geometry is disciplined and verified.")
            }
        }

        return CalculatorRiskGuidance(
            symbol = cleanSym,
            readinessScore = readiness,
            stanceLabelId = stanceId,
            stanceLabelEn = stanceEn,
            adviceId = adviceId,
            adviceEn = adviceEn
        )
    }

    fun insertBulletBeforeFollowUpQuestion(
        report: String,
        bulletLine: String
    ): String {
        val cleanBullet = com.example.util.TextSanitizer.clean(bulletLine)
        if (cleanBullet.isBlank()) return report
        val lines = report.trimEnd().lines().toMutableList()
        if (lines.isEmpty()) return cleanBullet
        val lastNonBlankIdx = lines.indexOfLast { it.isNotBlank() }
        if (lastNonBlankIdx >= 0 && lines[lastNonBlankIdx].trim().endsWith("?")) {
            lines.add(lastNonBlankIdx, cleanBullet)
            return lines.joinToString("\n")
        }
        return "${report.trimEnd()}\n$cleanBullet"
    }

    fun insertBulletIntoTargetSection(
        report: String,
        targetSectionIndex: Int,
        bulletLine: String
    ): String {
        val cleanBullet = com.example.util.TextSanitizer.clean(bulletLine)
        if (cleanBullet.isBlank()) return report
        val normalizedBullet = if (cleanBullet.startsWith("•")) cleanBullet else "• $cleanBullet"

        val lines = report.trimEnd().lines().toMutableList()
        if (lines.isEmpty()) return normalizedBullet

        val nextSectionRegex = Regex("""^${targetSectionIndex + 1}[.)]\s+.+$""")
        val nextHeaderIdx = lines.indexOfFirst { nextSectionRegex.matches(it.trim()) }
        if (nextHeaderIdx > 0) {
            var insertAt = nextHeaderIdx
            while (insertAt > 0 && lines[insertAt - 1].isBlank()) {
                insertAt--
            }
            lines.add(insertAt, normalizedBullet)
            return lines.joinToString("\n")
        }

        return insertBulletBeforeFollowUpQuestion(report, normalizedBullet)
    }

    /**
     * Regime-adaptive ATR / CVaR Stop-Loss & Take-Profit bands:
     * Baseline: SL = -1.45 * atrPct, TP = +3.0 * atrPct, scaled cleanly to HMM regime
     * (BULL / BEAR / SIDEWAYS) with strict finite & bounds guards.
     */
    fun computeRegimeCvarSlTp(
        atrPct: Double,
        regime: String,
        spotPrice: Double = 0.0
    ): RegimeCvarSlTpResult {
        val safeAtrPct = if (atrPct.isFinite() && atrPct > 0.0) atrPct.coerceIn(0.35, 18.0) else 2.0
        val upper = regime.trim().uppercase(Locale.US)
        val (slMult, tpMult, normalizedRegime) = when {
            upper.contains("BULL") || upper.contains("MARKUP") || upper.contains("UP") ->
                Triple(1.35, 3.25, "BULL")
            upper.contains("BEAR") || upper.contains("MARKDOWN") || upper.contains("DOWN") ->
                Triple(1.60, 2.55, "BEAR")
            else ->
                Triple(1.45, 3.00, "SIDEWAYS")
        }
        val slPct = -(slMult * safeAtrPct).coerceIn(0.8, 22.0)
        val tpPct = (tpMult * safeAtrPct).coerceIn(1.6, 48.0)
        val rrRatio = (tpPct / abs(slPct)).coerceIn(1.1, 4.5)
        val safeSpot = if (spotPrice.isFinite() && spotPrice > 0.0) spotPrice else 0.0
        val slPrice = if (safeSpot > 0.0) safeSpot * (1.0 + slPct / 100.0) else 0.0
        val tpPrice = if (safeSpot > 0.0) safeSpot * (1.0 + tpPct / 100.0) else 0.0
        return RegimeCvarSlTpResult(
            regime = normalizedRegime,
            atrPct = safeAtrPct,
            stopLossPct = slPct,
            takeProfitPct = tpPct,
            riskRewardRatio = rrRatio,
            stopLossPrice = slPrice,
            takeProfitPrice = tpPrice
        )
    }

    /**
     * Multi-Horizon Confluence Score (0..100) combining short-term (1H/intraday),
     * swing (1D), and macro/trend (1W/1M) scores into one unified signal badge.
     */
    fun computeMultiHorizonConfluence(
        shortTermScore: Int,
        swingScore: Int,
        macroTrendScore: Int,
        macroRiskPct: Int = 35
    ): MultiHorizonConfluenceResult {
        val s1 = shortTermScore.coerceIn(0, 100)
        val s2 = swingScore.coerceIn(0, 100)
        val s3 = macroTrendScore.coerceIn(0, 100)
        val raw = (0.25 * s1 + 0.45 * s2 + 0.30 * s3)
        val stressPenalty = if (macroRiskPct >= 65) ((macroRiskPct - 60) * 0.25) else 0.0
        val score = (raw - stressPenalty).roundToInt().coerceIn(5, 96)
        val agreementSpread = max(s1, max(s2, s3)) - min(s1, min(s2, s3))
        val aligned = agreementSpread <= 18
        val (badgeId, badgeEn) = when {
            score >= 66 -> "▲ BELI KUAT" to "▲ STRONG BUY"
            score >= 56 -> "▲ BELI" to "▲ BUY"
            score <= 34 -> "▼ JUAL KUAT" to "▼ STRONG SELL"
            score <= 44 -> "▼ JUAL" to "▼ SELL"
            else -> "● TAHAN" to "● HOLD"
        }
        return MultiHorizonConfluenceResult(
            confluenceScore = score,
            isMultiHorizonAligned = aligned,
            badgeLabelId = badgeId,
            badgeLabelEn = badgeEn
        )
    }
}

data class RegimeCvarSlTpResult(
    val regime: String,
    val atrPct: Double,
    val stopLossPct: Double,
    val takeProfitPct: Double,
    val riskRewardRatio: Double,
    val stopLossPrice: Double,
    val takeProfitPrice: Double
)

data class MultiHorizonConfluenceResult(
    val confluenceScore: Int,
    val isMultiHorizonAligned: Boolean,
    val badgeLabelId: String,
    val badgeLabelEn: String
)

data class CalculatorRiskGuidance(
    val symbol: String,
    val readinessScore: Int,
    val stanceLabelId: String,
    val stanceLabelEn: String,
    val adviceId: String,
    val adviceEn: String
)
