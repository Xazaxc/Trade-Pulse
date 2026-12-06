package com.example.domain

import com.example.data.AssetCategory
import com.example.data.MarketAssetSnapshot
import com.example.data.MarketHeadline
import com.example.data.NewsSentiment
import com.example.domain.candlestick.AdwinDriftReport
import com.example.domain.candlestick.BanditStrategyArmReport
import com.example.domain.candlestick.CandlestickProjectionPipeline
import com.example.domain.candlestick.DataGuardReport
import com.example.domain.candlestick.FeatureAttributionItem
import com.example.domain.candlestick.HistoricalTrapAlert
import com.example.domain.candlestick.HmmRegimeReport
import com.example.domain.candlestick.KellyVolatilitySizing
import com.example.domain.candlestick.OhlcvDataGuard
import com.example.domain.candlestick.ProjectedGhostCandle
import com.example.domain.candlestick.SanitizedOhlcvSeries
import com.example.domain.candlestick.WalkForwardValidationStats
import com.example.util.AppLanguage
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sqrt

data class Candle(
    val timestampMillis: Long = 0L,
    val label: String = "",
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Long
)

enum class StrategyMode {
    TRADING,
    INVESTING
}

enum class TradeDecision {
    STRONG_BUY,
    WAIT_AND_SEE,
    AVOID
}

enum class MarketRegime {
    TRENDING,
    SIDEWAYS
}

enum class MarketCyclePhase {
    ACCUMULATION,
    MARKUP,
    DISTRIBUTION,
    MARKDOWN
}

enum class PatternCategory {
    CANDLESTICK,
    REVERSAL,
    CONTINUATION,
    NEUTRAL
}

enum class PatternBias {
    BULLISH,
    BEARISH,
    NEUTRAL
}

data class PatternDetection(
    val name: String,
    val category: PatternCategory,
    val bias: PatternBias,
    val description: String
)

data class PillarScores(
    val trend: Int,
    val momentum: Int,
    val priceAction: Int,
    val volume: Int,
    val riskReward: Int
)

data class TradingPlan(
    val entryLow: Double,
    val entryHigh: Double,
    val stopLoss: Double,
    val tp1: Double,
    val tp2: Double,
    val rrr: Double,
    val riskPercent: Double,
    val rewardPercent: Double,
    val dcaZoneLow: Double,
    val dcaZoneHigh: Double,
    val fibonacciUsageNote: String = ""
)

data class FundamentalChecklist(
    val benchmarkAsset: String,
    val keyFocus: List<String>,
    val sentimentGuard: String
)

data class AssetFearAndGreedComponents(
    val momentum: Int,
    val priceStrength: Int,
    val rsiMomentum: Int,
    val volatilityStability: Int,
    val volumeDemand: Int
)

data class AssetFearAndGreedResult(
    val score: Int,
    val zone: FearAndGreedZone,
    val displayLabel: String,
    val components: AssetFearAndGreedComponents,
    val guidance: String
)

data class UnifiedBackgroundReport(
    val headline: String,
    val cleanSummary: String,
    val actionGuidance: String,
    val fibonacciStrategy: String
)

data class TechnicalIndicators(
    val ema20: Double,
    val ema50: Double,
    val sma200: Double,
    val rsi14: Double,
    val macdLine: Double,
    val macdSignal: Double,
    val macdHistogram: Double,
    val bbUpper: Double,
    val bbMiddle: Double,
    val bbLower: Double,
    val bbSqueeze: Boolean,
    val stochK: Double,
    val stochD: Double,
    val adx14: Double,
    val atr14: Double,
    val vma20: Long,
    val lastVolume: Long,
    val obvRising: Boolean,
    val validBreakout: Boolean,
    val marketRegime: MarketRegime,
    val marketCyclePhase: MarketCyclePhase,
    val goldenCross: Boolean,
    val deathCross: Boolean,
    val bullishDivergence: Boolean,
    val candlestickPattern: String,
    val chartPattern: String,
    val patternCategory: PatternCategory,
    val patternBias: PatternBias,
    val ema9: Double = ema20,
    val ema12: Double = ema20,
    val ema26: Double = ema50,
    val sma125: Double = sma200,
    val cci20: Double = 0.0,
    val williamsR14: Double = -50.0,
    val mfi14: Double = 50.0,
    val vwap: Double = ema20,
    val bbPercentB: Double = 0.5,
    val plusDI: Double = 20.0,
    val minusDI: Double = 20.0,
    val bearishDivergence: Boolean = false,
    val candlestickPatternDetail: PatternDetection = PatternDetection(
        name = candlestickPattern,
        category = PatternCategory.CANDLESTICK,
        bias = patternBias,
        description = ""
    ),
    val chartPatternDetail: PatternDetection = PatternDetection(
        name = chartPattern,
        category = patternCategory,
        bias = patternBias,
        description = ""
    )
)

data class KeyPriceLevels(
    val support: Double,
    val resistance: Double,
    val fib236: Double,
    val fib382: Double,
    val fib500: Double,
    val fib618: Double,
    val fib786: Double,
    val fibExt1618: Double,
    val pivotP: Double = (support + resistance) / 2.0,
    val pivotR1: Double = resistance,
    val pivotR2: Double = resistance,
    val pivotS1: Double = support,
    val pivotS2: Double = support,
    val fibPivotR1: Double = resistance,
    val fibPivotS1: Double = support,
    val fibExt1272: Double = fibExt1618,
    val isFibUptrend: Boolean = true,
    val swingLow: Double = support,
    val swingHigh: Double = resistance
)

enum class CandlestickForecastDirection {
    BULLISH,
    BEARISH,
    CONSOLIDATION
}

data class CandlestickForwardForecast(
    val direction: CandlestickForecastDirection,
    val bullishProbabilityPct: Int,
    val bearishProbabilityPct: Int,
    val expectedPatternTitle: String,
    val scenarioHeadline: String,
    val reasoning: String,
    val confirmTriggerPrice: Double,
    val invalidationPrice: Double,
    val projectedLow: Double,
    val projectedHigh: Double,
    val closeLocationValue: Double,
    val isLiveBarNote: String,
    // Stage 1-6 closed-loop quantitative extensions (defaulted for full backward compatibility)
    val ghostCandles: List<ProjectedGhostCandle> = emptyList(),
    val dataGuard: DataGuardReport? = null,
    val hmmRegime: HmmRegimeReport? = null,
    val banditArm: BanditStrategyArmReport? = null,
    val riskSizing: KellyVolatilitySizing? = null,
    val featureAttributions: List<FeatureAttributionItem> = emptyList(),
    val driftReport: AdwinDriftReport? = null,
    val trapAlert: HistoricalTrapAlert? = null,
    val walkForwardStats: WalkForwardValidationStats? = null,
    val auditSummaryJson: String = "",
    val timeSeriesEnsemble: com.example.domain.candlestick.TimeSeriesEnsembleSummary? = null
)

data class TechnicalAnalysisResult(
    val symbol: String,
    val category: AssetCategory,
    val mode: StrategyMode,
    val lastPrice: Double,
    val priceChangePercent: Double,
    val decision: TradeDecision,
    val decisionLabel: String,
    val totalScore: Int,
    val pillars: PillarScores,
    val indicators: TechnicalIndicators,
    val levels: KeyPriceLevels,
    val tradingPlan: TradingPlan,
    val fundamentalContext: FundamentalChecklist,
    val signals: List<String>,
    val warnings: List<String>,
    val assetFearAndGreed: AssetFearAndGreedResult = AssetFearAndGreedResult(
        score = 50,
        zone = FearAndGreedZone.NEUTRAL,
        displayLabel = "Netral (Seimbang)",
        components = AssetFearAndGreedComponents(50, 50, 50, 50, 50),
        guidance = "Keseimbangan antara pembeli dan penjual; gunakan batas Stop Loss terukur."
    ),
    val report: UnifiedBackgroundReport = UnifiedBackgroundReport(
        headline = decisionLabel,
        cleanSummary = "",
        actionGuidance = "",
        fibonacciStrategy = tradingPlan.fibonacciUsageNote
    ),
    val candlestickForecast: CandlestickForwardForecast? = null
)

enum class FearAndGreedZone(val labelId: String, val labelEn: String) {
    EXTREME_FEAR("Ketakutan Ekstrem", "Extreme Fear"),
    FEAR("Takut (Fear)", "Fear"),
    NEUTRAL("Netral", "Neutral"),
    GREED("Serakah (Greed)", "Greed"),
    EXTREME_GREED("Euforia Ekstrem", "Extreme Greed")
}

data class FearAndGreedResult(
    val score: Int,
    val zone: FearAndGreedZone,
    val momentumScore: Int,
    val breadthScore: Int,
    val riskAppetiteScore: Int,
    val newsSentimentScore: Int,
    val advancingCount: Int,
    val decliningCount: Int,
    val isAiBlended: Boolean,
    val isOfflineCached: Boolean
)

object TechnicalEngine {

    private const val MAX_ENGINE_CACHE_SIZE = 80
    private val cacheLock = Any()
    private val engineResultCache = object : LinkedHashMap<String, TechnicalAnalysisResult>(MAX_ENGINE_CACHE_SIZE + 1, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, TechnicalAnalysisResult>?): Boolean {
            return size > MAX_ENGINE_CACHE_SIZE
        }
    }

    /**
     * Deterministic, mathematically grounded Global Market Fear & Greed Index (0 - 100)
     * calculated directly from live or Room-cached market snapshots & headlines.
     */
    fun computeFearAndGreedIndex(
        snapshots: Map<String, MarketAssetSnapshot>,
        headlines: List<MarketHeadline>,
        aiScore: Int? = null,
        isOfflineCached: Boolean = false
    ): FearAndGreedResult {
        val values = snapshots.values
            .filter { it.lastPrice > 0.0 && it.changePercent.isFinite() }
            .distinctBy { it.asset.tvSymbol.uppercase(Locale.US) }
            .sortedBy { it.asset.tvSymbol.uppercase(Locale.US) }

        val indexSnaps = values.filter { it.asset.category == AssetCategory.INDEX }

        // 1. Multi-Horizon Index Momentum (38%): Volatility-normalized intraday + EMA10/EMA20 slope + RSI-14 regime
        val momentumScore = if (indexSnaps.isNotEmpty()) {
            val idxScores = indexSnaps.map { snap ->
                val dailyNorm = (snap.changePercent.coerceIn(-4.0, 4.0) / 1.35) * 14.0
                val closes = snap.dailyCandles.map { it.close }.filter { it > 0.0 }
                val trendBonus = if (closes.size >= 20) {
                    val arr = closes.toDoubleArray()
                    val ema10 = calcEMAFast(arr, 10).last()
                    val ema20 = calcEMAFast(arr, 20).last()
                    val rsi14 = calcRSIFast(arr, 14).lastOrNull()?.coerceIn(15.0, 85.0) ?: 50.0
                    val emaDistPct = (((closes.last() - ema20) / max(ema20, 1e-6)) * 100.0).coerceIn(-5.0, 5.0)
                    val slopePct = (((ema10 - ema20) / max(ema20, 1e-6)) * 100.0).coerceIn(-3.0, 3.0)
                    val rsiTilt = ((rsi14 - 50.0) / 30.0) * 10.0
                    emaDistPct * 2.4 + slopePct * 2.8 + rsiTilt
                } else if (closes.size >= 10) {
                    val ema10 = calcEMAFast(closes.toDoubleArray(), 10).last()
                    (((closes.last() - ema10) / max(ema10, 1e-6)) * 100.0).coerceIn(-4.0, 4.0) * 3.2
                } else {
                    0.0
                }
                (50.0 + dailyNorm + trendBonus).coerceIn(8.0, 92.0)
            }
            idxScores.average().roundToInt().coerceIn(8, 92)
        } else if (values.isNotEmpty()) {
            val avgPct = values.map { it.changePercent.coerceIn(-4.5, 4.5) }.average()
            (50.0 + avgPct * 10.5).roundToInt().coerceIn(8, 92)
        } else {
            50
        }

        // 2. Laplace-Smoothed Equity & Cross-Asset Breadth (22%): prevents tiny sample distortion
        val advancing = values.count { it.changePercent > 0.08 }
        val declining = values.count { it.changePercent < -0.08 }
        val activeBreadthTotal = advancing + declining
        val breadthScore = if (activeBreadthTotal > 0) {
            val smoothedRatio = (advancing + 1.5) / (activeBreadthTotal + 3.0)
            (smoothedRatio * 100.0).roundToInt().coerceIn(10, 90)
        } else {
            50
        }

        // 3. Volatility-Normalized Risk-On vs Safe-Haven Spread (22%):
        // Separates US/IDX equities (primary risk signal) from high-vol crypto (capped weight),
        // subtracting Gold safe-haven bid & USD/IDR currency stress penalty.
        val equityAssets = values.filter {
            it.asset.category == AssetCategory.US_STOCK || it.asset.category == AssetCategory.IDX_STOCK
        }
        val cryptoAssets = values.filter { it.asset.category == AssetCategory.CRYPTO }
        val goldSnap = values.firstOrNull { it.asset.symbol == "XAUUSD" || it.asset.symbol == "GOLD" }
        val usdIdrSnap = values.firstOrNull { it.asset.symbol == "USDIDR" }

        val riskAppetiteScore = if (equityAssets.isNotEmpty() || cryptoAssets.isNotEmpty()) {
            val equityAvg = if (equityAssets.isNotEmpty()) {
                equityAssets.map { it.changePercent.coerceIn(-4.5, 4.5) }.average()
            } else 0.0
            // Scale crypto down by 0.45x so 5% BTC noise doesn't overwhelm equity breadth
            val cryptoScaled = if (cryptoAssets.isNotEmpty()) {
                cryptoAssets.map { it.changePercent.coerceIn(-7.0, 7.0) }.average() * 0.45
            } else equityAvg
            val blendedRiskOn = if (equityAssets.isNotEmpty() && cryptoAssets.isNotEmpty()) {
                0.72 * equityAvg + 0.28 * cryptoScaled
            } else if (equityAssets.isNotEmpty()) {
                equityAvg
            } else {
                cryptoScaled
            }
            val goldSafeHavenDrag = (goldSnap?.changePercent?.coerceIn(-3.0, 3.0) ?: 0.0) * 0.40
            // Rising USD/IDR (> +0.35%) signals rupiah pressure / defensive FX rotation
            val fxStressDrag = (usdIdrSnap?.changePercent?.coerceIn(-2.0, 2.0) ?: 0.0).let {
                if (it > 0.25) it * 0.65 else it * 0.25
            }
            (50.0 + (blendedRiskOn - goldSafeHavenDrag - fxStressDrag) * 11.5).roundToInt().coerceIn(8, 92)
        } else {
            momentumScore
        }

        // 4. Recency-Weighted News Sentiment (18%): neutral 50 fallback (zero momentum double-counting!)
        val nowSec = System.currentTimeMillis() / 1_000L
        var weightedNet = 0.0
        var totalWeight = 0.0
        headlines.take(24).forEachIndexed { idx, h ->
            val ageHours = if (h.publishedEpochSec > 0L) {
                ((nowSec - h.publishedEpochSec).coerceAtLeast(0L) / 3600.0).coerceAtMost(72.0)
            } else {
                (idx * 2.5).coerceAtMost(48.0)
            }
            val recencyWeight = kotlin.math.exp(-ageHours / 24.0).coerceIn(0.25, 1.0)
            val polarity = when (h.sentiment) {
                NewsSentiment.BULLISH -> 1.0
                NewsSentiment.BEARISH -> -1.0
                NewsSentiment.NEUTRAL -> 0.0
            }
            weightedNet += polarity * recencyWeight
            totalWeight += recencyWeight
        }
        val newsSentimentScore = if (totalWeight > 0.1) {
            val ratio = (weightedNet / totalWeight).coerceIn(-1.0, 1.0)
            (50.0 + ratio * 36.0).roundToInt().coerceIn(14, 86)
        } else {
            50
        }

        val quantScore = (
            momentumScore * 0.38 +
                breadthScore * 0.22 +
                riskAppetiteScore * 0.22 +
                newsSentimentScore * 0.18
            ).roundToInt().coerceIn(5, 95)

        val finalScore = if (aiScore != null) {
            (quantScore * 0.70 + aiScore.coerceIn(5, 95) * 0.30).roundToInt().coerceIn(5, 95)
        } else {
            quantScore
        }

        val zone = when {
            finalScore <= 24 -> FearAndGreedZone.EXTREME_FEAR
            finalScore <= 44 -> FearAndGreedZone.FEAR
            finalScore <= 55 -> FearAndGreedZone.NEUTRAL
            finalScore <= 74 -> FearAndGreedZone.GREED
            else -> FearAndGreedZone.EXTREME_GREED
        }

        return FearAndGreedResult(
            score = finalScore,
            zone = zone,
            momentumScore = momentumScore,
            breadthScore = breadthScore,
            riskAppetiteScore = riskAppetiteScore,
            newsSentimentScore = newsSentimentScore,
            advancingCount = advancing,
            decliningCount = declining,
            isAiBlended = aiScore != null,
            isOfflineCached = isOfflineCached
        )
    }

    private fun safeRound(value: Double, decimals: Int = 2): Double {
        if (!value.isFinite()) return 0.0
        val factor = 10.0.pow(decimals)
        return (value * factor).roundToLong() / factor
    }

    // 1. O(N) Sliding Window SMA using DoubleArray
    fun calcSMAFast(values: DoubleArray, period: Int): DoubleArray {
        val n = values.size
        val out = DoubleArray(n)
        if (n == 0) return out
        val p = max(1, period)
        val clean = DoubleArray(n)
        var lastFinite = 0.0
        for (i in 0 until n) {
            val v = values[i]
            if (v.isFinite()) lastFinite = v
            clean[i] = lastFinite
        }
        var sum = 0.0
        for (i in 0 until n) {
            sum += clean[i]
            if (i >= p) {
                sum -= clean[i - p]
                out[i] = sum / p
            } else {
                out[i] = sum / (i + 1)
            }
        }
        return out
    }

    fun calcSMA(values: List<Double>, period: Int): List<Double> {
        if (values.isEmpty()) return emptyList()
        return calcSMAFast(values.toDoubleArray(), period).toList()
    }

    // 2. O(N) Exponential Moving Average seeded with causal SMA(N) (prefix-invariant, zero look-ahead)
    fun calcEMAFast(values: DoubleArray, period: Int): DoubleArray {
        val n = values.size
        val out = DoubleArray(n)
        if (n == 0) return out
        val p = max(1, period)
        val k = 2.0 / (p + 1.0)
        val warmup = min(p, n)
        var lastFinite = 0.0
        val clean = DoubleArray(n) { i ->
            val v = values[i]
            if (v.isFinite()) lastFinite = v
            lastFinite
        }

        var runningSum = 0.0
        for (i in 0 until warmup) {
            runningSum += clean[i]
            out[i] = runningSum / (i + 1)
        }
        var prevEma = out[warmup - 1]

        for (i in p until n) {
            prevEma = clean[i] * k + prevEma * (1.0 - k)
            out[i] = prevEma
        }
        return out
    }

    fun calcEMA(values: List<Double>, period: Int): List<Double> {
        if (values.isEmpty()) return emptyList()
        return calcEMAFast(values.toDoubleArray(), period).toList()
    }

    // 3. O(N) Wilder's RSI (14)
    fun calcRSIFast(closes: DoubleArray, period: Int = 14): DoubleArray {
        val n = closes.size
        val out = DoubleArray(n) { 50.0 }
        if (n <= period) return out

        var gainSum = 0.0
        var lossSum = 0.0
        for (i in 1..period) {
            val diff = closes[i] - closes[i - 1]
            if (diff >= 0.0) gainSum += diff else lossSum -= diff
        }

        var avgGain = gainSum / period
        var avgLoss = lossSum / period
        out[period] = when {
            avgGain < 1e-12 && avgLoss < 1e-12 -> 50.0
            avgLoss < 1e-12 -> 100.0
            else -> 100.0 - 100.0 / (1.0 + avgGain / avgLoss)
        }

        for (i in (period + 1) until n) {
            val diff = closes[i] - closes[i - 1]
            val g = if (diff > 0.0) diff else 0.0
            val l = if (diff < 0.0) -diff else 0.0
            avgGain = (avgGain * (period - 1) + g) / period
            avgLoss = (avgLoss * (period - 1) + l) / period
            out[i] = when {
                avgGain < 1e-12 && avgLoss < 1e-12 -> 50.0
                avgLoss < 1e-12 -> 100.0
                else -> 100.0 - 100.0 / (1.0 + avgGain / avgLoss)
            }
        }
        return out
    }

    fun calcRSI(closes: List<Double>, period: Int = 14): List<Double> {
        if (closes.isEmpty()) return emptyList()
        return calcRSIFast(closes.toDoubleArray(), period).toList()
    }

    data class FastMacdOutput(
        val ema12: Double,
        val ema26: Double,
        val macdLine: Double,
        val signalLine: Double,
        val histogram: Double,
        val prevHistogram: Double,
        val histogramArray: DoubleArray = DoubleArray(0)
    )

    // 4. O(N) MACD (12, 26, 9)
    fun calcMACDFast(closes: DoubleArray, fast: Int = 12, slow: Int = 26, signal: Int = 9): FastMacdOutput {
        val n = closes.size
        if (n == 0) return FastMacdOutput(0.0, 0.0, 0.0, 0.0, 0.0, 0.0)
        val emaFast = calcEMAFast(closes, fast)
        val emaSlow = calcEMAFast(closes, slow)
        val macdLine = DoubleArray(n) { i -> emaFast[i] - emaSlow[i] }
        val signalLine = calcEMAFast(macdLine, signal)
        val histArr = DoubleArray(n) { i -> macdLine[i] - signalLine[i] }
        val lastIdx = n - 1
        val histNow = histArr[lastIdx]
        val histPrev = if (lastIdx >= 1) histArr[lastIdx - 1] else histNow
        return FastMacdOutput(
            ema12 = emaFast[lastIdx],
            ema26 = emaSlow[lastIdx],
            macdLine = macdLine[lastIdx],
            signalLine = signalLine[lastIdx],
            histogram = histNow,
            prevHistogram = histPrev,
            histogramArray = histArr
        )
    }

    data class MacdOutput(
        val macdLine: List<Double>,
        val signalLine: List<Double>,
        val histogram: List<Double>
    )

    fun calcMACD(closes: List<Double>, fast: Int = 12, slow: Int = 26, signal: Int = 9): MacdOutput {
        val arr = closes.toDoubleArray()
        val emaFast = calcEMAFast(arr, fast)
        val emaSlow = calcEMAFast(arr, slow)
        val macdArr = DoubleArray(arr.size) { i -> emaFast[i] - emaSlow[i] }
        val signalArr = calcEMAFast(macdArr, signal)
        val histArr = DoubleArray(arr.size) { i -> macdArr[i] - signalArr[i] }
        return MacdOutput(macdArr.toList(), signalArr.toList(), histArr.toList())
    }

    data class FastBollingerOutput(
        val upper: Double,
        val middle: Double,
        val lower: Double,
        val percentB: Double,
        val isSqueeze: Boolean
    )

    // 5. O(N) Single-Pass Bollinger Bands (20, 2) + %B + Squeeze
    fun calcBollingerBandsFast(closes: DoubleArray, period: Int = 20, mult: Double = 2.0): FastBollingerOutput {
        val n = closes.size
        if (n == 0) return FastBollingerOutput(0.0, 0.0, 0.0, 0.5, false)

        val bandwidths = DoubleArray(n)
        var sum = 0.0
        var upper = 0.0
        var middle = 0.0
        var lower = 0.0
        val lastIdx = n - 1
        val startBW = max(0, lastIdx - 19)

        for (i in 0 until n) {
            val c = closes[i]
            sum += c
            var count = i + 1
            if (i >= period) {
                sum -= closes[i - period]
                count = period
            }
            // Only compute variance/bandwidth over the trailing squeeze window [startBW..lastIdx]
            if (i >= startBW) {
                val mean = sum / count
                val winStart = i - count + 1
                var sqDiffSum = 0.0
                for (j in winStart..i) {
                    val diff = closes[j] - mean
                    sqDiffSum += diff * diff
                }
                val variance = max(0.0, sqDiffSum / count)
                val stdDev = sqrt(variance)
                upper = mean + mult * stdDev
                lower = mean - mult * stdDev
                middle = mean
                bandwidths[i] = if (mean != 0.0) (upper - lower) / mean else 0.0
            }
        }

        var minBW = Double.POSITIVE_INFINITY
        for (i in startBW..lastIdx) {
            if (bandwidths[i] < minBW) minBW = bandwidths[i]
        }
        val isSqueeze = lastIdx >= 10 && bandwidths[lastIdx] <= minBW * 1.08
        val bandRange = upper - lower
        val percentB = if (bandRange > 0.0) (closes[lastIdx] - lower) / bandRange else 0.5

        return FastBollingerOutput(
            upper = upper,
            middle = middle,
            lower = lower,
            percentB = percentB,
            isSqueeze = isSqueeze
        )
    }

    data class BollingerOutput(
        val upper: Double,
        val middle: Double,
        val lower: Double,
        val isSqueeze: Boolean
    )

    fun calcBollingerBands(closes: List<Double>, period: Int = 20, mult: Double = 2.0): BollingerOutput {
        val out = calcBollingerBandsFast(closes.toDoubleArray(), period, mult)
        return BollingerOutput(out.upper, out.middle, out.lower, out.isSqueeze)
    }

    data class FastOscillatorsOutput(
        val stochK: Double,
        val stochD: Double,
        val williamsR14: Double,
        val cci20: Double,
        val mfi14: Double
    )

    // 6. Ragam Osilator: Slow Stochastic (14, 3, 3), CCI (20), Williams %R (14), MFI (14)
    fun calcOscillatorsFast(candles: List<Candle>): FastOscillatorsOutput {
        val n = candles.size
        if (n == 0) return FastOscillatorsOutput(50.0, 50.0, -50.0, 0.0, 50.0)

        val rawK = DoubleArray(n)
        val tp = DoubleArray(n)

        for (i in 0 until n) {
            val c = candles[i]
            tp[i] = (c.high + c.low + c.close) / 3.0
            val start = max(0, i - 13)
            var hh = Double.NEGATIVE_INFINITY
            var ll = Double.POSITIVE_INFINITY
            for (j in start..i) {
                val h = candles[j].high
                val l = candles[j].low
                if (h > hh) hh = h
                if (l < ll) ll = l
            }
            val range = hh - ll
            rawK[i] = if (range == 0.0) 50.0 else ((c.close - ll) / range) * 100.0
        }

        val slowK = calcSMAFast(rawK, 3)
        val slowD = calcSMAFast(slowK, 3)

        // Williams %R (14)
        val start14 = max(0, n - 14)
        var hh14 = Double.NEGATIVE_INFINITY
        var ll14 = Double.POSITIVE_INFINITY
        for (i in start14 until n) {
            if (candles[i].high > hh14) hh14 = candles[i].high
            if (candles[i].low < ll14) ll14 = candles[i].low
        }
        val range14 = hh14 - ll14
        val williamsR14 = if (range14 == 0.0) -50.0 else ((hh14 - candles[n - 1].close) / range14) * -100.0

        // CCI (20)
        val cciPeriod = min(20, n)
        var tpSum = 0.0
        for (i in (n - cciPeriod) until n) tpSum += tp[i]
        val tpMean = tpSum / cciPeriod
        var meanDevSum = 0.0
        for (i in (n - cciPeriod) until n) meanDevSum += abs(tp[i] - tpMean)
        val meanDev = meanDevSum / cciPeriod
        val cci20 = if (meanDev == 0.0) 0.0 else (tp[n - 1] - tpMean) / (0.015 * meanDev)

        // Money Flow Index (MFI 14)
        var mfi14 = 50.0
        if (n > 14) {
            var posFlow = 0.0
            var negFlow = 0.0
            for (i in (n - 14) until n) {
                val vol = if (candles[i].volume > 0L) candles[i].volume.toDouble() else 1.0
                val rmf = tp[i] * vol
                if (tp[i] > tp[i - 1]) posFlow += rmf
                else if (tp[i] < tp[i - 1]) negFlow += rmf
            }
            mfi14 = when {
                posFlow == 0.0 && negFlow == 0.0 -> 50.0
                negFlow == 0.0 -> 100.0
                else -> 100.0 - 100.0 / (1.0 + posFlow / negFlow)
            }
        }

        return FastOscillatorsOutput(
            stochK = slowK[n - 1],
            stochD = slowD[n - 1],
            williamsR14 = williamsR14,
            cci20 = cci20,
            mfi14 = mfi14
        )
    }

    fun calcStochastic(candles: List<Candle>, kPeriod: Int = 14, dPeriod: Int = 3): Pair<Double, Double> {
        if (candles.isEmpty()) return 50.0 to 50.0
        val osc = calcOscillatorsFast(candles)
        return osc.stochK to osc.stochD
    }

    data class FastAtrOutput(
        val atr14: Double,
        val atrRatioVs50: Double
    )

    // 7. Wilder's ATR (14) + 50-bar ATR baseline for Fear & Greed volatility stability
    fun calcATRFast(candles: List<Candle>, period: Int = 14): FastAtrOutput {
        val n = candles.size
        if (n == 0) return FastAtrOutput(0.0, 1.0)
        if (n < 2) {
            return FastAtrOutput(candles[0].high - candles[0].low, 1.0)
        }

        val m = n - 1
        val tr = DoubleArray(m)
        for (i in 1 until n) {
            val prevClose = candles[i - 1].close
            val curr = candles[i]
            tr[i - 1] = max(
                curr.high - curr.low,
                max(abs(curr.high - prevClose), abs(curr.low - prevClose))
            )
        }

        if (m < period) {
            var sum = 0.0
            for (i in 0 until m) sum += tr[i]
            return FastAtrOutput(sum / m, 1.0)
        }

        var atr = 0.0
        for (i in 0 until period) atr += tr[i]
        atr /= period

        var atrSum50 = 0.0
        var atrCount50 = 0
        val start50 = max(period, m - 50)

        for (i in period until m) {
            atr = (atr * (period - 1) + tr[i]) / period
            if (i >= start50) {
                atrSum50 += atr
                atrCount50++
            }
        }

        val avgAtr50 = if (atrCount50 > 0) atrSum50 / atrCount50 else atr
        val atrRatioVs50 = if (avgAtr50 > 0.0) atr / avgAtr50 else 1.0
        return FastAtrOutput(atr14 = atr, atrRatioVs50 = atrRatioVs50)
    }

    fun calcATR(candles: List<Candle>, period: Int = 14): Double = calcATRFast(candles, period).atr14

    data class FastAdxOutput(
        val adx: Double,
        val plusDI: Double,
        val minusDI: Double
    )

    // 8. Wilder's ADX (14) +DI / -DI
    fun calcADXFast(candles: List<Candle>, period: Int = 14): FastAdxOutput {
        val n = candles.size
        if (n <= period * 2) return FastAdxOutput(22.0, 20.0, 20.0)

        val m = n - 1
        val tr = DoubleArray(m)
        val plusDM = DoubleArray(m)
        val minusDM = DoubleArray(m)

        for (i in 1 until n) {
            val up = candles[i].high - candles[i - 1].high
            val down = candles[i - 1].low - candles[i].low
            plusDM[i - 1] = if (up > down && up > 0.0) up else 0.0
            minusDM[i - 1] = if (down > up && down > 0.0) down else 0.0
            tr[i - 1] = max(
                candles[i].high - candles[i].low,
                max(abs(candles[i].high - candles[i - 1].close), abs(candles[i].low - candles[i - 1].close))
            )
        }

        var sTR = 0.0
        var sPlus = 0.0
        var sMinus = 0.0
        for (i in 0 until period) {
            sTR += tr[i]
            sPlus += plusDM[i]
            sMinus += minusDM[i]
        }

        val dxLen = m - period + 1
        val dx = DoubleArray(dxLen)
        var lastPlusDI = 20.0
        var lastMinusDI = 20.0

        if (sTR > 0.0) {
            lastPlusDI = (sPlus / sTR) * 100.0
            lastMinusDI = (sMinus / sTR) * 100.0
            val sumDI0 = lastPlusDI + lastMinusDI
            dx[0] = if (sumDI0 == 0.0) 0.0 else (abs(lastPlusDI - lastMinusDI) / sumDI0) * 100.0
        }

        for (i in period until m) {
            sTR = sTR - sTR / period + tr[i]
            sPlus = sPlus - sPlus / period + plusDM[i]
            sMinus = sMinus - sMinus / period + minusDM[i]
            if (sTR > 0.0) {
                lastPlusDI = (sPlus / sTR) * 100.0
                lastMinusDI = (sMinus / sTR) * 100.0
                val sumDI = lastPlusDI + lastMinusDI
                dx[i - period + 1] = if (sumDI == 0.0) 0.0 else (abs(lastPlusDI - lastMinusDI) / sumDI) * 100.0
            }
        }

        if (dxLen < period) {
            var sum = 0.0
            for (i in 0 until dxLen) sum += dx[i]
            return FastAdxOutput(sum / max(1, dxLen), lastPlusDI, lastMinusDI)
        }

        var adx = 0.0
        for (i in 0 until period) adx += dx[i]
        adx /= period
        for (i in period until dxLen) {
            adx = (adx * (period - 1) + dx[i]) / period
        }

        return FastAdxOutput(adx, lastPlusDI, lastMinusDI)
    }

    fun calcADX(candles: List<Candle>, period: Int = 14): Double = calcADXFast(candles, period).adx

    fun calcObvRising(candles: List<Candle>): Boolean {
        val n = candles.size
        if (n < 2) return false
        var obvNow = 0L
        var obvPrev5 = 0L
        val prev5Idx = max(1, n - 6)
        for (i in 1 until n) {
            val currClose = candles[i].close
            val prevClose = candles[i - 1].close
            if (currClose > prevClose) obvNow += candles[i].volume
            else if (currClose < prevClose) obvNow -= candles[i].volume
            if (i == prev5Idx) obvPrev5 = obvNow
        }
        return obvNow > obvPrev5
    }

    // 9. Per-Asset 5-Factor Quantitative Fear & Greed Index (0 - 100)
    fun calcQuantitativeFearAndGreed(
        lastPrice: Double,
        sma125: Double,
        swingLow60: Double,
        swingHigh60: Double,
        rsi14: Double,
        atrRatioVs50: Double,
        mfi14: Double,
        obvRising: Boolean,
        language: AppLanguage = AppLanguage.ID
    ): AssetFearAndGreedResult {
        val isId = language == AppLanguage.ID
        // Faktor 1: Momentum Harga vs SMA 125 (-12% s.d +12% -> 0 s.d 100) — bobot 25%
        val pctVsSma125 = if (sma125 > 0.0) ((lastPrice - sma125) / sma125) * 100.0 else 0.0
        val momentum = (((pctVsSma125 + 12.0) / 24.0) * 100.0).coerceIn(0.0, 100.0)

        // Faktor 2: Posisi Kekuatan Harga dalam Rentang 60-Bar — bobot 20%
        val range60 = swingHigh60 - swingLow60
        val priceStrength = if (range60 > 0.0) {
            (((lastPrice - swingLow60) / range60) * 100.0).coerceIn(0.0, 100.0)
        } else 50.0

        // Faktor 3: RSI 14 — bobot 20%
        val rsiMomentum = rsi14.coerceIn(0.0, 100.0)

        // Faktor 4: Volatilitas (Lonjakan ATR = Fear, Volatilitas Tenang = Greed) — bobot 15%
        val volatilityStability = (50.0 - (atrRatioVs50 - 1.0) * 85.0).coerceIn(0.0, 100.0)

        // Faktor 5: Permintaan Volume (MFI 14 65% + OBV 35%) — bobot 20%
        val obvComponent = if (obvRising) 72.0 else 28.0
        val volumeDemand = (mfi14 * 0.65 + obvComponent * 0.35).coerceIn(0.0, 100.0)

        val rawScore =
            momentum * 0.25 +
                priceStrength * 0.20 +
                rsiMomentum * 0.20 +
                volatilityStability * 0.15 +
                volumeDemand * 0.20

        val score = rawScore.roundToInt().coerceIn(0, 100)

        val (zone, displayLabel, guidance) = when {
            score <= 24 -> Triple(
                FearAndGreedZone.EXTREME_FEAR,
                if (isId) "Extreme Fear (Ketakutan Ekstrem)" else "Extreme Fear (Oversold)",
                if (isId) {
                    "Pasar panik atau oversold; peluang akumulasi kontrarian jika muncul pantulan di area Support."
                } else {
                    "Market panic or oversold conditions; contrarian accumulation opportunity if price bounces at Support."
                }
            )
            score <= 44 -> Triple(
                FearAndGreedZone.FEAR,
                if (isId) "Fear (Defensif)" else "Fear (Defensive)",
                if (isId) {
                    "Pelaku pasar cenderung berhati-hati; tunggu konfirmasi volume beli sebelum masuk agresif."
                } else {
                    "Market participants remain cautious; wait for buying volume confirmation before entering aggressively."
                }
            )
            score <= 55 -> Triple(
                FearAndGreedZone.NEUTRAL,
                if (isId) "Netral (Seimbang)" else "Neutral (Balanced)",
                if (isId) {
                    "Keseimbangan antara pembeli dan penjual; gunakan batas Stop Loss terukur."
                } else {
                    "Balanced sentiment between buyers and sellers; maintain a disciplined Stop Loss."
                }
            )
            score <= 74 -> Triple(
                FearAndGreedZone.GREED,
                if (isId) "Greed (Optimis)" else "Greed (Optimistic)",
                if (isId) {
                    "Momentum kenaikan kuat dan optimis; manfaatkan pullback ke EMA 20 atau Fibonacci 38.2%."
                } else {
                    "Strong upward momentum and optimism; look for pullbacks toward EMA 20 or 38.2% Fibonacci."
                }
            )
            else -> Triple(
                FearAndGreedZone.EXTREME_GREED,
                if (isId) "Extreme Greed (Euforia Tinggi)" else "Extreme Greed (High Euphoria)",
                if (isId) {
                    "Waspada FOMO di pucuk; hindari mengejar harga dan tunggu koreksi ke Golden Zone Fibonacci."
                } else {
                    "Beware of FOMO near the highs; avoid chasing price and wait for a pullback to the Fibonacci Golden Zone."
                }
            )
        }

        return AssetFearAndGreedResult(
            score = score,
            zone = zone,
            displayLabel = displayLabel,
            components = AssetFearAndGreedComponents(
                momentum = momentum.roundToInt(),
                priceStrength = priceStrength.roundToInt(),
                rsiMomentum = rsiMomentum.roundToInt(),
                volatilityStability = volatilityStability.roundToInt(),
                volumeDemand = volumeDemand.roundToInt()
            ),
            guidance = guidance
        )
    }

    // 10. Detektor 14 Pola Candlestick Kontekstual
    fun detectCandlestickPatternDetailed(candles: List<Candle>): PatternDetection {
        val n = candles.size
        if (n < 6) {
            return PatternDetection(
                name = "Normal Price Action",
                category = PatternCategory.NEUTRAL,
                bias = PatternBias.NEUTRAL,
                description = "Pergerakan candlestick normal."
            )
        }

        val c1 = candles[n - 3]
        val c2 = candles[n - 2]
        val c3 = candles[n - 1]

        val priorStart = if (n >= 7) candles[n - 7].close else candles[0].close
        val priorEnd = c1.close
        val isUptrend = priorEnd > priorStart * 1.012
        val isDowntrend = priorEnd < priorStart * 0.988

        val body1 = abs(c1.close - c1.open)
        val body2 = abs(c2.close - c2.open)
        val body3 = abs(c3.close - c3.open)
        val range3 = max(c3.high - c3.low, 1e-6)
        val upperWick3 = c3.high - max(c3.open, c3.close)
        val lowerWick3 = min(c3.open, c3.close) - c3.low

        val bull1 = c1.close > c1.open
        val bear1 = c1.close < c1.open
        val bull2 = c2.close > c2.open
        val bear2 = c2.close < c2.open
        val bull3 = c3.close > c3.open
        val bear3 = c3.close < c3.open

        if (bull1 && bull2 && bull3 && c2.close > c1.close && c3.close > c2.close && body1 > 0.0 && body2 > 0.0 && body3 > 0.0) {
            return PatternDetection("Three White Soldiers", PatternCategory.CANDLESTICK, PatternBias.BULLISH, "Tiga candle bullish berturut-turut dengan penutupan makin tinggi.")
        }
        if (bear1 && bear2 && bear3 && c2.close < c1.close && c3.close < c2.close && body1 > 0.0 && body2 > 0.0 && body3 > 0.0) {
            return PatternDetection("Three Black Crows", PatternCategory.CANDLESTICK, PatternBias.BEARISH, "Tiga candle bearish berturut-turut dengan tekanan jual dominan.")
        }

        val mid1 = (c1.open + c1.close) / 2.0
        if (bear1 && body2 <= body1 * 0.45 && bull3 && c3.close >= mid1 && isDowntrend) {
            return PatternDetection("Morning Star", PatternCategory.CANDLESTICK, PatternBias.BULLISH, "Formasi 3 candle pembalikan naik di dasar tren turun.")
        }
        if (bull1 && body2 <= body1 * 0.45 && bear3 && c3.close <= mid1 && isUptrend) {
            return PatternDetection("Evening Star", PatternCategory.CANDLESTICK, PatternBias.BEARISH, "Formasi 3 candle pembalikan turun di puncak tren naik.")
        }

        if (bull3 && bear2 && c3.open <= c2.close && c3.close >= c2.open && body3 > body2) {
            return PatternDetection("Bullish Engulfing", PatternCategory.CANDLESTICK, PatternBias.BULLISH, "Candle hijau menelan penuh badan candle merah sebelumnya.")
        }
        if (bear3 && bull2 && c3.open >= c2.close && c3.close <= c2.open && body3 > body2) {
            return PatternDetection("Bearish Engulfing", PatternCategory.CANDLESTICK, PatternBias.BEARISH, "Candle merah menelan penuh badan candle hijau sebelumnya.")
        }

        if (bear2 && bull3 && c3.open > c2.close && c3.close < c2.open && body3 < body2 * 0.6) {
            return PatternDetection("Bullish Harami", PatternCategory.CANDLESTICK, PatternBias.BULLISH, "Candle hijau kecil berada di dalam badan candle merah besar sebelumnya.")
        }
        if (bull2 && bear3 && c3.open < c2.close && c3.close > c2.open && body3 < body2 * 0.6) {
            return PatternDetection("Bearish Harami", PatternCategory.CANDLESTICK, PatternBias.BEARISH, "Candle merah kecil berada di dalam badan candle hijau besar sebelumnya.")
        }

        if (body3 >= range3 * 0.85) {
            return if (bull3) {
                PatternDetection("Bullish Marubozu", PatternCategory.CANDLESTICK, PatternBias.BULLISH, "Candle hijau penuh tanpa sumbu berarti, dominasi pembeli penuh.")
            } else {
                PatternDetection("Bearish Marubozu", PatternCategory.CANDLESTICK, PatternBias.BEARISH, "Candle merah penuh tanpa sumbu berarti, tekanan jual penuh.")
            }
        }

        if (lowerWick3 >= body3 * 2.0 && upperWick3 <= body3 * 0.4 && body3 > 0.0) {
            return if (isUptrend) {
                PatternDetection("Hanging Man", PatternCategory.CANDLESTICK, PatternBias.BEARISH, "Ekor bawah panjang di puncak tren naik, sinyal peringatan koreksi.")
            } else {
                PatternDetection("Hammer Reversal", PatternCategory.CANDLESTICK, PatternBias.BULLISH, "Ekor bawah panjang menolak penurunan di area bawah.")
            }
        }

        if (upperWick3 >= body3 * 2.0 && lowerWick3 <= body3 * 0.4 && body3 > 0.0) {
            return if (isDowntrend) {
                PatternDetection("Inverted Hammer", PatternCategory.CANDLESTICK, PatternBias.BULLISH, "Ekor atas panjang di dasar tren turun menguji pantulan beli.")
            } else {
                PatternDetection("Shooting Star", PatternCategory.CANDLESTICK, PatternBias.BEARISH, "Ekor atas panjang di puncak tren menandakan penolakan kuat.")
            }
        }

        if (body3 <= range3 * 0.1) {
            if (lowerWick3 >= range3 * 0.65) {
                return PatternDetection("Dragonfly Doji", PatternCategory.CANDLESTICK, PatternBias.BULLISH, "Penolakan kuat terhadap harga rendah dengan ekor bawah panjang.")
            }
            if (upperWick3 >= range3 * 0.65) {
                return PatternDetection("Gravestone Doji", PatternCategory.CANDLESTICK, PatternBias.BEARISH, "Penolakan kuat terhadap harga tinggi dengan ekor atas panjang.")
            }
            return PatternDetection("Doji Indecision", PatternCategory.CANDLESTICK, PatternBias.NEUTRAL, "Keseimbangan antara pembeli dan penjual.")
        }

        return PatternDetection(
            name = if (bull3) "Bullish Candle" else "Bearish Candle",
            category = PatternCategory.NEUTRAL,
            bias = PatternBias.NEUTRAL,
            description = if (bull3) "Penutupan di atas pembukaan." else "Penutupan di bawah pembukaan."
        )
    }

    fun detectCandlestickPattern(candles: List<Candle>): Pair<String, PatternBias> {
        val det = detectCandlestickPatternDetailed(candles)
        return det.name to det.bias
    }

    data class MacroPatternResult(
        val chartPattern: String,
        val category: PatternCategory,
        val bias: PatternBias
    )

    // 11. Detektor 8 Pola Grafik Makro (24-Bar Window)
    fun detectMacroChartPatternDetailed(candles: List<Candle>): PatternDetection {
        if (candles.size < 24) {
            return PatternDetection(
                name = "Consolidation Range",
                category = PatternCategory.NEUTRAL,
                bias = PatternBias.NEUTRAL,
                description = "Harga sedang membentuk struktur tren."
            )
        }

        val slice = candles.subList(candles.size - 24, candles.size)
        var p1 = Double.NEGATIVE_INFINITY
        var p2 = Double.NEGATIVE_INFINITY
        var p3 = Double.NEGATIVE_INFINITY
        var t1 = Double.POSITIVE_INFINITY
        var t2 = Double.POSITIVE_INFINITY
        var t3 = Double.POSITIVE_INFINITY

        for (i in 0 until 8) {
            if (slice[i].high > p1) p1 = slice[i].high
            if (slice[i].low < t1) t1 = slice[i].low
        }
        for (i in 8 until 16) {
            if (slice[i].high > p2) p2 = slice[i].high
            if (slice[i].low < t2) t2 = slice[i].low
        }
        for (i in 16 until 24) {
            if (slice[i].high > p3) p3 = slice[i].high
            if (slice[i].low < t3) t3 = slice[i].low
        }

        val lastClose = slice[23].close

        if (p1 > 0.0 && p2 > p1 * 1.02 && p2 > p3 * 1.02 && abs(p1 - p3) / p1 <= 0.025 && lastClose < min(t1, t2)) {
            return PatternDetection("Head and Shoulders", PatternCategory.REVERSAL, PatternBias.BEARISH, "Pola pembalikan turun setelah menembus neckline.")
        }
        if (t1 > 0.0 && t2 < t1 * 0.98 && t2 < t3 * 0.98 && abs(t1 - t3) / t1 <= 0.025 && lastClose > max(p1, p2)) {
            return PatternDetection("Inverse Head and Shoulders", PatternCategory.REVERSAL, PatternBias.BULLISH, "Pola pembalikan naik setelah menembus neckline ke atas.")
        }

        var high1 = Double.NEGATIVE_INFINITY
        var high2 = Double.NEGATIVE_INFINITY
        var low1 = Double.POSITIVE_INFINITY
        var low2 = Double.POSITIVE_INFINITY
        for (i in 0 until 12) {
            if (slice[i].high > high1) high1 = slice[i].high
            if (slice[i].low < low1) low1 = slice[i].low
        }
        for (i in 12 until 24) {
            if (slice[i].high > high2) high2 = slice[i].high
            if (slice[i].low < low2) low2 = slice[i].low
        }

        if (low1 > 0.0 && abs(low1 - low2) / low1 <= 0.018 && lastClose > (high1 + low2) / 2.0) {
            return PatternDetection("Double Bottom (W)", PatternCategory.REVERSAL, PatternBias.BULLISH, "Dua lembah sejajar di area Support mengonfirmasi pantulan naik.")
        }
        if (high1 > 0.0 && abs(high1 - high2) / high1 <= 0.018 && lastClose < (high2 + low1) / 2.0) {
            return PatternDetection("Double Top (M)", PatternCategory.REVERSAL, PatternBias.BEARISH, "Dua puncak sejajar gagal menembus Resistance.")
        }
        if (t2 < p1 * 0.95 && p3 >= p1 * 0.97 && t3 > (p1 + t2) / 2.0 && lastClose >= p3 * 0.985) {
            return PatternDetection("Cup and Handle", PatternCategory.CONTINUATION, PatternBias.BULLISH, "Formasi cangkir membulat siap melanjutkan tren naik.")
        }
        if (high1 > 0.0 && abs(high1 - high2) / high1 <= 0.015 && low2 > low1 * 1.015) {
            return PatternDetection("Ascending Triangle", PatternCategory.CONTINUATION, PatternBias.BULLISH, "Resistance datar dengan lembah meninggi.")
        }
        if (low1 > 0.0 && abs(low1 - low2) / low1 <= 0.015 && high2 < high1 * 0.985) {
            return PatternDetection("Descending Triangle", PatternCategory.CONTINUATION, PatternBias.BEARISH, "Support datar dengan puncak menurun.")
        }
        if (high2 < high1 * 0.985 && low2 < low1 * 0.99 && lastClose > slice[12].open) {
            return PatternDetection("Falling Wedge", PatternCategory.REVERSAL, PatternBias.BULLISH, "Penyempitan penurunan berpotensi breakout naik.")
        }
        if (high2 > high1 * 1.01 && low2 > low1 * 1.02 && slice[23].volume < slice[0].volume) {
            return PatternDetection("Rising Wedge", PatternCategory.REVERSAL, PatternBias.BEARISH, "Penyempitan kenaikan dengan volume melemah.")
        }

        return PatternDetection("Trend Channel Structure", PatternCategory.NEUTRAL, PatternBias.NEUTRAL, "Pergerakan harga teratur dalam kanal tren.")
    }

    fun detectMacroChartPattern(candles: List<Candle>): MacroPatternResult {
        val det = detectMacroChartPatternDetailed(candles)
        return MacroPatternResult(det.name, det.category, det.bias)
    }

    private fun buildFundamentalContext(
        category: AssetCategory,
        rsi14: Double,
        language: AppLanguage = AppLanguage.ID
    ): FundamentalChecklist {
        val isId = language == AppLanguage.ID
        val sentimentGuard = when {
            rsi14 > 70.0 -> if (isId) {
                "Waspada Greed/FOMO: Harga sudah jenuh beli (RSI > 70), tunggu koreksi sehat."
            } else {
                "Greed/FOMO Caution: Asset is overbought (RSI > 70); wait for a healthy pullback."
            }
            rsi14 < 30.0 -> if (isId) {
                "Zona Fear/Oversold: Pantau konfirmasi pantulan volume di area Support."
            } else {
                "Fear/Oversold Zone: Watch for volume-backed bounce confirmation near Support."
            }
            else -> if (isId) {
                "Sentimen Terukur: Momentum seimbang tanpa indikasi FOMO ekstrem."
            } else {
                "Measured Sentiment: Balanced momentum with no extreme FOMO signal."
            }
        }
        return when (category) {
            AssetCategory.CRYPTO -> FundamentalChecklist(
                benchmarkAsset = "Bitcoin (BTC) & Global Liquidity",
                keyFocus = if (isId) {
                    listOf(
                        "Keamanan konsensus blockchain & desentralisasi jaringan",
                        "Likuiditas bursa global & volume perdagangan 24/7",
                        "Utilitas nyata, kredibilitas developer & kelangkaan suplai"
                    )
                } else {
                    listOf(
                        "Blockchain consensus security & network decentralization",
                        "Global exchange liquidity & 24/7 trading volume",
                        "Real-world utility, developer credibility & supply scarcity"
                    )
                },
                sentimentGuard = sentimentGuard
            )
            AssetCategory.IDX_STOCK -> FundamentalChecklist(
                benchmarkAsset = "IHSG (IDX Composite)",
                keyFocus = if (isId) {
                    listOf(
                        "Kinerja laba bersih, valuasi fundamental & arus kas perusahaan",
                        "Arah suku bunga BI, inflasi & aliran dana asing (foreign flow)",
                        "Korelasi kekuatan harga relatif terhadap pergerakan IHSG"
                    )
                } else {
                    listOf(
                        "Net earnings growth, fundamental valuation & free cash flow",
                        "Bank Indonesia rate path, inflation & foreign fund flows",
                        "Relative price strength compared with the IHSG benchmark"
                    )
                },
                sentimentGuard = sentimentGuard
            )
            else -> FundamentalChecklist(
                benchmarkAsset = "S&P 500 Index (Market-Cap Weighted Benchmark)",
                keyFocus = if (isId) {
                    listOf(
                        "Pertumbuhan pendapatan (EPS), margin & panduan kinerja kuartalan",
                        "Kebijakan suku bunga bank sentral (The Fed) & data inflasi makro",
                        "Perbandingan return relatif terhadap tolok ukur indeks S&P 500"
                    )
                } else {
                    listOf(
                        "Earnings growth (EPS), margins & quarterly forward guidance",
                        "Federal Reserve rate policy & macro inflation prints",
                        "Relative return performance versus the S&P 500 benchmark"
                    )
                },
                sentimentGuard = sentimentGuard
            )
        }
    }

    // 12. Mesin Analisis Utama (Cached & O(N) Super Fast)
    fun analyzeTechnicals(
        symbol: String,
        candles: List<Candle>,
        mode: StrategyMode = StrategyMode.TRADING,
        category: AssetCategory = AssetCategory.US_STOCK,
        language: AppLanguage = AppLanguage.ID,
        newsSentimentScore: Double? = null
    ): TechnicalAnalysisResult? {
        val rawLast = candles.lastOrNull { it.close.isFinite() && it.close > 0.0 } ?: return null
        val rawPrev = candles.dropLast(1).lastOrNull { it.close.isFinite() && it.close > 0.0 } ?: rawLast
        val newsBucket = newsSentimentScore?.takeIf { it.isFinite() }?.let { (it.coerceIn(-1.0, 1.0) * 20.0).roundToInt() }

        val rawFirstClose = candles.firstOrNull { it.close.isFinite() && it.close > 0.0 }?.close ?: rawLast.close
        val rawMidClose = candles.getOrNull(candles.size / 2)?.close?.takeIf { it.isFinite() && it > 0.0 } ?: rawLast.close
        val cacheKey = "${symbol}_${mode.name}_${language.code}_${candles.size}_" +
            "${rawFirstClose}_${rawMidClose}_${rawLast.open}_${rawLast.high}_${rawLast.low}_${rawLast.close}_${rawLast.volume}_${rawPrev.close}_n${newsBucket ?: "x"}"
        synchronized(cacheLock) {
            engineResultCache[cacheKey]?.let { return it }
        }

        // STAGE 1 Data Guard: enforce strict OHLCV invariants & causal bad-tick filtering
        // BEFORE computing core indicators (EMA, RSI, MACD, ATR, ADX, Support/Resistance, Trading Plan)
        val guardedSeries = OhlcvDataGuard.sanitizeAndValidate(candles)
        val validCandles = guardedSeries.candles.ifEmpty {
            candles.filter { it.close.isFinite() && it.close > 0.0 }
        }
        val n = validCandles.size
        if (n == 0) return null

        val isId = language == AppLanguage.ID
        val lastCandle = validCandles[n - 1]
        val prevCandle = if (n >= 2) validCandles[n - 2] else lastCandle

        val closes = DoubleArray(n)
        val volumes = DoubleArray(n)
        for (i in 0 until n) {
            closes[i] = validCandles[i].close
            volumes[i] = validCandles[i].volume.toDouble()
        }

        val lastPrice = lastCandle.close
        val priceChangePercent = if (prevCandle.close != 0.0) {
            ((lastPrice - prevCandle.close) / prevCandle.close) * 100.0
        } else 0.0

        val ema9Arr = calcEMAFast(closes, 9)
        val ema20Arr = calcEMAFast(closes, 20)
        val ema50Arr = calcEMAFast(closes, 50)
        val sma125Arr = calcSMAFast(closes, min(125, max(20, n)))
        val sma200Arr = calcSMAFast(closes, min(200, max(20, n)))

        val ema9 = ema9Arr[n - 1]
        val ema20 = ema20Arr[n - 1]
        val ema50 = ema50Arr[n - 1]
        val sma125 = sma125Arr[n - 1]
        val sma200 = sma200Arr[n - 1]

        val goldenCross = ema50 > sma200
        val deathCross = ema50 < sma200

        val rsiArr = calcRSIFast(closes, 14)
        val rsi14 = rsiArr[n - 1]
        val macd = calcMACDFast(closes, 12, 26, 9)
        val bb = calcBollingerBandsFast(closes, 20, 2.0)
        val osc = calcOscillatorsFast(validCandles)
        val atrData = calcATRFast(validCandles, 14)
        val adxData = calcADXFast(validCandles, 14)

        val vma20Arr = calcSMAFast(volumes, 20)
        val vma20 = vma20Arr[n - 1]
        val lastVolume = lastCandle.volume

        // VWAP (20-bar)
        val vwapStart = max(0, n - 20)
        var cumVP = 0.0
        var cumVol = 0.0
        for (i in vwapStart until n) {
            val c = validCandles[i]
            val tp = (c.high + c.low + c.close) / 3.0
            val v = if (c.volume > 0L) c.volume.toDouble() else 1.0
            cumVP += tp * v
            cumVol += v
        }
        val vwap = if (cumVol > 0.0) cumVP / cumVol else lastPrice
        val obvRising = calcObvRising(validCandles)

        // Bullish & Bearish Divergence 14-bar
        val start14 = max(0, n - 14)
        val mid14 = start14 + max(1, (n - start14) / 2)
        var low1 = Double.POSITIVE_INFINITY
        var low2 = Double.POSITIVE_INFINITY
        var high1 = Double.NEGATIVE_INFINITY
        var high2 = Double.NEGATIVE_INFINITY
        var rLow1 = Double.POSITIVE_INFINITY
        var rLow2 = Double.POSITIVE_INFINITY
        var rHigh1 = Double.NEGATIVE_INFINITY
        var rHigh2 = Double.NEGATIVE_INFINITY
        for (i in start14 until mid14) {
            if (validCandles[i].low < low1) low1 = validCandles[i].low
            if (validCandles[i].high > high1) high1 = validCandles[i].high
            if (rsiArr[i] < rLow1) rLow1 = rsiArr[i]
            if (rsiArr[i] > rHigh1) rHigh1 = rsiArr[i]
        }
        for (i in mid14 until n) {
            if (validCandles[i].low < low2) low2 = validCandles[i].low
            if (validCandles[i].high > high2) high2 = validCandles[i].high
            if (rsiArr[i] < rLow2) rLow2 = rsiArr[i]
            if (rsiArr[i] > rHigh2) rHigh2 = rsiArr[i]
        }
        val bullishDivergence = low2 < low1 && rLow2 > rLow1 && rsi14 < 45.0
        val bearishDivergence = high2 > high1 && rHigh2 < rHigh1 && rsi14 > 65.0

        // Classic & Fibonacci Pivot Points
        val pivotP = (prevCandle.high + prevCandle.low + prevCandle.close) / 3.0
        val prevRange = prevCandle.high - prevCandle.low
        val pivotR1 = 2.0 * pivotP - prevCandle.low
        val pivotS1 = 2.0 * pivotP - prevCandle.high
        val pivotR2 = pivotP + prevRange
        val pivotS2 = pivotP - prevRange
        val fibPivotR1 = pivotP + 0.382 * prevRange
        val fibPivotS1 = pivotP - 0.382 * prevRange

        // Swing High/Low 60-Bar for Directional Auto-Fibonacci & Fear/Greed
        val start60 = max(0, n - 60)
        var swingHigh = Double.NEGATIVE_INFINITY
        var swingLow = Double.POSITIVE_INFINITY
        var swingHighIdx = start60
        var swingLowIdx = start60
        for (i in start60 until n) {
            if (validCandles[i].high > swingHigh) {
                swingHigh = validCandles[i].high
                swingHighIdx = i
            }
            if (validCandles[i].low < swingLow) {
                swingLow = validCandles[i].low
                swingLowIdx = i
            }
        }
        val swingRange = max(swingHigh - swingLow, lastPrice * 0.02)
        // Standard TradingView Auto-Fib direction:
        // - Uptrend (Swing Low precedes Swing High): 0% = High, retracements pull back downward from High.
        // - Downtrend (Swing High precedes Swing Low): 0% = Low, retracements bounce upward from Low.
        val isFibUptrend = swingLowIdx <= swingHighIdx

        val fib236: Double
        val fib382: Double
        val fib500: Double
        val fib618: Double
        val fib786: Double
        if (isFibUptrend) {
            fib236 = swingHigh - 0.236 * swingRange
            fib382 = swingHigh - 0.382 * swingRange
            fib500 = swingHigh - 0.500 * swingRange
            fib618 = swingHigh - 0.618 * swingRange
            fib786 = swingHigh - 0.786 * swingRange
        } else {
            fib236 = swingLow + 0.236 * swingRange
            fib382 = swingLow + 0.382 * swingRange
            fib500 = swingLow + 0.500 * swingRange
            fib618 = swingLow + 0.618 * swingRange
            fib786 = swingLow + 0.786 * swingRange
        }
        val fibExt1272 = swingHigh + 0.272 * swingRange
        val fibExt1618 = swingHigh + 0.618 * swingRange

        // Support & Resistance 20-bar
        val start20 = max(0, n - 20)
        var support = Double.POSITIVE_INFINITY
        var resistance = Double.NEGATIVE_INFINITY
        var prev19Resistance = Double.NEGATIVE_INFINITY
        for (i in start20 until n) {
            if (validCandles[i].low < support) support = validCandles[i].low
            if (validCandles[i].high > resistance) resistance = validCandles[i].high
            if (i < n - 1 && validCandles[i].high > prev19Resistance) {
                prev19Resistance = validCandles[i].high
            }
        }
        if (prev19Resistance == Double.NEGATIVE_INFINITY) prev19Resistance = resistance
        val validBreakout = (lastPrice > prev19Resistance || lastPrice > resistance * 0.998) &&
            vma20 > 0.0 && lastVolume > vma20 * 1.5

        val candlePat = detectCandlestickPatternDetailed(validCandles)
        val macroPat = detectMacroChartPatternDetailed(validCandles)
        val combinedBias = when {
            candlePat.bias == PatternBias.BULLISH || macroPat.bias == PatternBias.BULLISH -> PatternBias.BULLISH
            candlePat.bias == PatternBias.BEARISH || macroPat.bias == PatternBias.BEARISH -> PatternBias.BEARISH
            else -> PatternBias.NEUTRAL
        }

        val marketCyclePhase = when {
            lastPrice <= support * 1.03 && obvRising -> MarketCyclePhase.ACCUMULATION
            lastPrice > ema20 && ema20 > ema50 -> MarketCyclePhase.MARKUP
            lastPrice >= resistance * 0.97 && !obvRising -> MarketCyclePhase.DISTRIBUTION
            lastPrice < ema20 && ema20 < ema50 -> MarketCyclePhase.MARKDOWN
            lastPrice >= ema50 -> MarketCyclePhase.MARKUP
            else -> MarketCyclePhase.ACCUMULATION
        }

        val forecastDecimals = inferPriceDecimals(validCandles, lastPrice)
        val candlestickForecast = computeCandlestickForwardForecast(
            candles = validCandles,
            candlePattern = candlePat,
            ema20Arr = ema20Arr,
            ema50Arr = ema50Arr,
            rsi14 = rsi14,
            macdHistogram = macd.histogram,
            prevMacdHistogram = macd.prevHistogram,
            atr14 = atrData.atr14,
            vma20 = vma20,
            obvRising = obvRising,
            support = support,
            resistance = resistance,
            decimals = forecastDecimals,
            language = language,
            newsSentimentScore = newsSentimentScore,
            precomputedGuard = guardedSeries,
            precomputedPartial = com.example.domain.candlestick.DecisionRiskAndErrorEngine.PrecomputedPartialIndicators(
                ema20 = ema20Arr,
                ema50 = ema50Arr,
                macdHist = macd.histogramArray,
                vma20 = vma20Arr
            )
        )

        // Per-Asset 5-Factor Quantitative Fear & Greed Index
        val assetFearAndGreed = calcQuantitativeFearAndGreed(
            lastPrice = lastPrice,
            sma125 = sma125,
            swingLow60 = swingLow,
            swingHigh60 = swingHigh,
            rsi14 = rsi14,
            atrRatioVs50 = atrData.atrRatioVs50,
            mfi14 = osc.mfi14,
            obvRising = obvRising,
            language = language
        )

        val isInvesting = mode == StrategyMode.INVESTING
        val isOverbought = rsi14 > 70.0 || assetFearAndGreed.score >= 78
        val rawEntryLow: Double
        val rawEntryHigh: Double
        val rawStopLossCandidate: Double
        val rawTp1Candidate: Double
        val rawTp2Candidate: Double

        val fibGoldenLow = min(fib500, fib618)
        val fibGoldenHigh = max(fib500, fib618)
        val fibPullbackLow = min(fib382, fib618)
        val fibPullbackHigh = max(fib382, fib618)
        if (isInvesting) {
            val isDiscountZone = lastPrice <= fibPullbackLow * 1.01
            rawEntryLow = if (isOverbought) fibGoldenLow else if (isDiscountZone) min(lastPrice * 0.975, fibGoldenLow) else min(fib382, fib500)
            rawEntryHigh = if (isOverbought) fibGoldenHigh else if (isDiscountZone) lastPrice * 1.005 else max(fib382, fib500)
            val provisionalMid = (min(rawEntryLow, rawEntryHigh) + max(rawEntryLow, rawEntryHigh)) / 2.0
            val rawStopLoss = min(swingLow * 0.97, provisionalMid - 2.2 * atrData.atr14)
            rawStopLossCandidate = max(rawStopLoss, provisionalMid * 0.72)
            val provisionalRisk = max(provisionalMid - rawStopLossCandidate, provisionalMid * 0.015)
            rawTp1Candidate = max(swingHigh, provisionalMid + provisionalRisk * 2.5)
            rawTp2Candidate = max(fibExt1618, max(rawTp1Candidate * 1.10, provisionalMid + provisionalRisk * 4.0))
        } else {
            rawEntryLow = if (isOverbought) min(fib382, fib500) else lastPrice * 0.992
            rawEntryHigh = if (isOverbought) max(fib382, fib500) else lastPrice * 1.003
            val provisionalMid = (min(rawEntryLow, rawEntryHigh) + max(rawEntryLow, rawEntryHigh)) / 2.0
            val rawStopLoss = min(support * 0.988, provisionalMid - 1.5 * atrData.atr14)
            rawStopLossCandidate = max(rawStopLoss, provisionalMid * 0.82)
            val provisionalRisk = max(provisionalMid - rawStopLossCandidate, provisionalMid * 0.005)
            rawTp1Candidate = if (resistance > provisionalMid * 1.015) resistance else provisionalMid + provisionalRisk * 2.1
            rawTp2Candidate = if (fibExt1618 > rawTp1Candidate * 1.01) fibExt1618 else max(rawTp1Candidate * 1.04, provisionalMid + provisionalRisk * 3.2)
        }

        // Strict geometric invariants: 0 < stopLoss < entryLow <= entryHigh < tp1 < tp2
        val entryLow = min(rawEntryLow, rawEntryHigh).coerceAtLeast(1e-6)
        val entryHigh = max(rawEntryLow, rawEntryHigh).coerceAtLeast(entryLow)
        val entryMid = (entryLow + entryHigh) / 2.0
        val stopLoss = rawStopLossCandidate
            .coerceAtMost(entryLow * 0.992)
            .coerceAtLeast(entryLow * 0.50)
        val riskPerShare = max(entryMid - stopLoss, entryMid * 0.005)
        val tp1 = max(rawTp1Candidate, max(entryHigh * 1.01, entryMid + riskPerShare * 1.5))
        val tp2 = max(rawTp2Candidate, max(tp1 * 1.04, entryMid + riskPerShare * 2.5))
        val rewardPerShare = max(tp1 - entryMid, 0.0)
        val rrr = rewardPerShare / riskPerShare
        val riskPercent = ((entryMid - stopLoss) / entryMid) * 100.0
        val rewardPercent = ((tp1 - entryMid) / entryMid) * 100.0

        // 5-Pillar Quantitative Scoring (0 - 100) — distinct weighting between Trading & Investing
        var trendScore = 0
        if (isInvesting) {
            if (lastPrice > sma200) trendScore += 10
            if (goldenCross) trendScore += 8 else if (!deathCross) trendScore += 3
            if (ema20 > ema50) trendScore += 4
            if (lastPrice > ema50) trendScore += 3
        } else {
            if (lastPrice > ema20) trendScore += 8
            if (ema20 > ema50) trendScore += 8
            if (lastPrice > sma200) trendScore += 4
            if (adxData.adx >= 22.0 && lastPrice > ema20) trendScore += 5 else if (goldenCross) trendScore += 3
        }
        trendScore = trendScore.coerceIn(0, 25)

        var momentumScore = 0
        if (isInvesting) {
            momentumScore += when {
                rsi14 in 28.0..48.0 -> 13
                rsi14 in 48.0..60.0 -> 10
                rsi14 < 28.0 -> 9
                rsi14 in 60.0..70.0 -> 5
                else -> 0
            }
            if (macd.macdLine > macd.signalLine || bullishDivergence) momentumScore += 7
            if (macd.histogram >= macd.prevHistogram) momentumScore += 5
        } else {
            if (macd.macdLine > macd.signalLine) momentumScore += 9
            if (macd.histogram > 0.0 && macd.histogram >= macd.prevHistogram) momentumScore += 3
            momentumScore += when {
                rsi14 > 75.0 -> 1
                rsi14 in 48.0..68.0 -> 10
                rsi14 < 35.0 && lastPrice >= prevCandle.close -> 8
                rsi14 in 35.0..48.0 -> 5
                rsi14 in 68.0..75.0 -> 5
                else -> 2
            }
            if (osc.stochK > osc.stochD && osc.stochK < 80.0) momentumScore += 3
        }
        momentumScore = momentumScore.coerceIn(0, 25)

        var priceActionScore = 0
        val nearFibZone = lastPrice <= fibPullbackHigh * 1.015 && lastPrice >= fibPullbackLow * 0.985
        val nearDcaDiscount = if (isFibUptrend) {
            lastPrice <= fib500 * 1.015
        } else {
            lastPrice <= fib382 * 1.015
        }
        val nearSupport = lastPrice <= support * 1.025
        if (isInvesting) {
            if (nearDcaDiscount || marketCyclePhase == MarketCyclePhase.ACCUMULATION) priceActionScore += 10
            else if (nearFibZone || nearSupport) priceActionScore += 7
            if (combinedBias == PatternBias.BULLISH || bullishDivergence) priceActionScore += 6
            else if (combinedBias == PatternBias.NEUTRAL) priceActionScore += 3
            if (lastPrice <= bb.middle * 1.01) priceActionScore += 4
        } else {
            if (nearFibZone || nearSupport || validBreakout) priceActionScore += 8
            priceActionScore += when {
                combinedBias == PatternBias.BULLISH || bullishDivergence -> 8
                combinedBias == PatternBias.NEUTRAL -> 4
                else -> 0
            }
            val healthyBb = (lastPrice >= bb.middle && lastPrice <= bb.upper * 0.995) || (bb.isSqueeze && lastPrice >= ema20)
            if (healthyBb) priceActionScore += 4
        }
        priceActionScore = priceActionScore.coerceIn(0, 20)

        var volumeScore = 0
        if (vma20 > 0.0) {
            if (isInvesting) {
                if (obvRising) volumeScore += 9
                if (lastVolume >= vma20 * 0.9 || osc.mfi14 > 55.0) volumeScore += 6 else volumeScore += 3
            } else {
                if ((lastVolume >= vma20 * 1.15 && lastPrice >= prevCandle.close) || osc.mfi14 > 60.0) {
                    volumeScore += 9
                } else if ((lastVolume >= vma20 * 0.85 && lastPrice >= prevCandle.close) || osc.mfi14 > 52.0) {
                    volumeScore += 5
                } else if (lastVolume >= vma20 && lastPrice >= ema20) {
                    volumeScore += 3
                }
                if (obvRising) volumeScore += 6
            }
        } else {
            // Assets lacking reported volume bars (e.g. Forex / Spot Gold / Indices) stay in a
            // conservative neutral band (4..9 out of 15) so missing volume never inflates scores.
            val recent5 = validCandles.takeLast(5)
            val bullBars = recent5.count { it.close >= it.open }
            val candleRange = max(lastCandle.high - lastCandle.low, lastPrice * 0.0005)
            val closeStrength = ((lastCandle.close - lastCandle.low) / candleRange).coerceIn(0.0, 1.0)
            val rawProxy = ((bullBars / 5.0) * 3.0).roundToInt() + (closeStrength * 2.0).roundToInt()
            volumeScore = (4 + rawProxy).coerceIn(4, 9)
        }
        volumeScore = volumeScore.coerceIn(0, 15)

        val riskRewardScore = when {
            rrr >= 2.2 -> 15
            rrr >= 1.8 -> 12
            rrr >= 1.4 -> 8
            rrr >= 1.0 -> 4
            else -> 0
        }

        val rawTotalScore = (trendScore + momentumScore + priceActionScore + volumeScore + riskRewardScore).coerceIn(0, 100)
        // Strictly cross-device deterministic core technical score:
        // Always equals the exact sum of the 5 technical pillars so any two devices running the same APK
        // on the same OHLCV data always produce identical scores, decisions, and price plans.
        val totalScore = rawTotalScore

        val (decision, decisionLabel) = if (isInvesting) {
            when {
                totalScore >= 72 -> TradeDecision.STRONG_BUY to if (isId) {
                    "AKUMULASI BERTAHAP (DCA BUY)"
                } else {
                    "GRADUAL ACCUMULATION (DCA BUY)"
                }
                totalScore < 48 -> TradeDecision.AVOID to if (isId) {
                    "TUNDA AKUMULASI (RISIKO TINGGI)"
                } else {
                    "HOLD OFF ACCUMULATION (HIGH RISK)"
                }
                else -> TradeDecision.WAIT_AND_SEE to if (isId) {
                    "CICIL SABAR / TUNGGU KOREKSI"
                } else {
                    "SCALE IN PATIENTLY / WAIT FOR DIP"
                }
            }
        } else {
            when {
                totalScore >= 74 -> TradeDecision.STRONG_BUY to if (isId) {
                    "LAYAK BELI (STRONG BUY)"
                } else {
                    "STRONG BUY SETUP"
                }
                totalScore < 50 -> TradeDecision.AVOID to if (isId) {
                    "HINDARI / RISIKO TINGGI"
                } else {
                    "AVOID / HIGH RISK"
                }
                else -> TradeDecision.WAIT_AND_SEE to if (isId) {
                    "PANTAU / TUNGGU KONFIRMASI"
                } else {
                    "WATCH / WAIT FOR CONFIRMATION"
                }
            }
        }

        val signals = mutableListOf<String>()
        val warnings = mutableListOf<String>()

        if (lastPrice > ema20 && ema20 > ema50) {
            signals.add(
                if (isId) "Struktur uptrend terkonfirmasi di atas EMA 20 dan EMA 50"
                else "Confirmed uptrend structure above EMA 20 and EMA 50"
            )
        }
        if (goldenCross) {
            signals.add(
                if (isId) "Golden Cross aktif (EMA 50 berada di atas SMA 200)"
                else "Active Golden Cross (EMA 50 trading above SMA 200)"
            )
        }
        if (validBreakout) {
            signals.add(
                if (isId) "Breakout terkonfirmasi dengan lonjakan volume di atas 1.5x VMA20"
                else "Confirmed breakout with volume surge above 1.5x VMA20"
            )
        }
        if (macd.macdLine > macd.signalLine) {
            signals.add(
                if (isId) "MACD berada di atas Signal Line (momentum positif)"
                else "MACD trading above Signal Line (positive momentum)"
            )
        }
        if (marketCyclePhase == MarketCyclePhase.ACCUMULATION) {
            signals.add(
                if (isId) "Fase Akumulasi terdeteksi di dekat area Support"
                else "Accumulation phase detected near key Support"
            )
        }
        if (bullishDivergence) {
            signals.add(
                if (isId) "Terdeteksi Bullish Divergence pada RSI 14"
                else "Bullish divergence detected on RSI 14"
            )
        }
        if (bb.isSqueeze) {
            signals.add(
                if (isId) "Bollinger Band Squeeze aktif — potensi ekspansi volatilitas besar"
                else "Bollinger Band Squeeze active — potential volatility expansion ahead"
            )
        }
        if (candlePat.bias == PatternBias.BULLISH) {
            signals.add(
                if (isId) "Pola candlestick ${candlePat.name} terkonfirmasi"
                else "Bullish ${candlePat.name} candlestick pattern confirmed"
            )
        }
        if (macroPat.bias == PatternBias.BULLISH) {
            signals.add(
                if (isId) "Pola grafik ${macroPat.name} mendukung kenaikan"
                else "${macroPat.name} chart pattern supports upside continuation"
            )
        }
        if (vma20 > 0.0 && lastVolume > vma20 * 1.2) {
            signals.add(
                if (isId) "Volume transaksi di atas rata-rata 20 hari"
                else "Trading volume above the 20-day moving average"
            )
        }

        if (rsi14 > 70.0) {
            warnings.add(
                if (isId) "RSI 14 berada di level ${safeRound(rsi14, 1)} (Overbought, gunakan koreksi Fibonacci)"
                else "RSI 14 is at ${safeRound(rsi14, 1)} (Overbought, wait for Fibonacci pullback)"
            )
        }
        if (bearishDivergence) {
            warnings.add(
                if (isId) "Bearish Divergence terdeteksi pada RSI 14"
                else "Bearish divergence detected on RSI 14"
            )
        }
        if (candlePat.bias == PatternBias.BEARISH) {
            warnings.add(
                if (isId) "Waspada pola candlestick ${candlePat.name}"
                else "Caution: bearish ${candlePat.name} candlestick pattern"
            )
        }
        if (marketCyclePhase == MarketCyclePhase.DISTRIBUTION) {
            warnings.add(
                if (isId) "Waspada fase Distribusi di dekat Resistance dengan volume melemah"
                else "Caution: distribution phase near Resistance with softening volume"
            )
        }
        if (deathCross) {
            warnings.add(
                if (isId) "Death Cross aktif (EMA 50 di bawah SMA 200)"
                else "Active Death Cross (EMA 50 below SMA 200)"
            )
        }
        if (rrr < 1.5) {
            warnings.add(
                if (isId) "Risk-to-Reward Ratio masih rendah (1 : ${safeRound(rrr, 2)})"
                else "Risk-to-Reward Ratio remains tight (1 : ${safeRound(rrr, 2)})"
            )
        }
        if (vma20 > 0.0 && lastVolume < vma20 * 0.7 && lastVolume > 0L) {
            warnings.add(
                if (isId) "Volume transaksi masih sepi di bawah rata-rata"
                else "Trading volume remains light below average"
            )
        }

        val decimals = forecastDecimals
        val rFib382 = safeRound(fib382, decimals)
        val rFib500 = safeRound(fib500, decimals)
        val rFib618 = safeRound(fib618, decimals)
        val rFibExt1618 = safeRound(fibExt1618, decimals)
        val rSupport = safeRound(support, decimals)
        val rResistance = safeRound(resistance, decimals)
        val rEntryLow = safeRound(entryLow, decimals)
        val rEntryHigh = safeRound(entryHigh, decimals)
        val rStopLoss = safeRound(stopLoss, decimals)
        val rTp1 = safeRound(tp1, decimals)
        val rTp2 = safeRound(tp2, decimals)

        val fibonacciUsageNote = if (!isFibUptrend) {
            if (isId) {
                "Struktur swing turun (High ke Low): area pantulan Fibonacci 38.2% ($rFib382) hingga Golden Pocket 61.8% ($rFib618) bertindak sebagai zona resistance dinamis."
            } else {
                "Downtrend swing structure (High to Low): the 38.2% ($rFib382) to 61.8% Golden Pocket ($rFib618) bounce levels act as dynamic resistance."
            }
        } else if (isOverbought) {
            if (isId) {
                "Harga jenuh beli di tren naik; gunakan retracement Fibonacci 38.2% ($rFib382) hingga Golden Zone 61.8% ($rFib618) sebagai area tunggu beli ideal."
            } else {
                "Price is overbought in an uptrend; use the 38.2% ($rFib382) to 61.8% Golden Zone ($rFib618) Fibonacci retracement as the ideal pullback buy zone."
            }
        } else {
            if (isId) {
                "Struktur swing naik (Low ke High): pertahankan Golden Zone Fibonacci 61.8% ($rFib618) sebagai support dinamis dengan target ekstensi 161.8% di $rFibExt1618."
            } else {
                "Uptrend swing structure (Low to High): watch the 61.8% Fibonacci Golden Zone ($rFib618) as dynamic support, with a 161.8% extension upside target at $rFibExt1618."
            }
        }

        val trendPhrase = when {
            lastPrice > ema20 && ema20 > ema50 -> if (isId) {
                "bergerak dalam tren naik solid di atas EMA 20 dan EMA 50"
            } else {
                "is trading in a solid uptrend above EMA 20 and EMA 50"
            }
            lastPrice < ema20 && ema20 < ema50 -> if (isId) {
                "berada dalam tekanan tren turun di bawah EMA 20 dan EMA 50"
            } else {
                "remains under downtrend pressure below EMA 20 and EMA 50"
            }
            else -> if (isId) {
                "bergerak konsolidasi di sekitar garis rata-rata jangka pendek"
            } else {
                "is consolidating around short-term moving averages"
            }
        }

        val cycleLabel = when (marketCyclePhase) {
            MarketCyclePhase.ACCUMULATION -> if (isId) "akumulasi" else "accumulation"
            MarketCyclePhase.MARKUP -> if (isId) "markup" else "markup"
            MarketCyclePhase.DISTRIBUTION -> if (isId) "distribusi" else "distribution"
            MarketCyclePhase.MARKDOWN -> if (isId) "markdown" else "markdown"
        }

        val cleanSummary = if (isId) {
            "$symbol saat ini $trendPhrase pada fase $cycleLabel dengan skor peluang $totalScore/100 serta indeks Fear & Greed di level ${assetFearAndGreed.score}/100 (${assetFearAndGreed.displayLabel}). Pola ${candlePat.name} dan struktur ${macroPat.name} terdeteksi dengan Support di $rSupport dan Resistance di $rResistance."
        } else {
            "$symbol $trendPhrase in the $cycleLabel phase with an opportunity score of $totalScore/100 and a Fear & Greed reading of ${assetFearAndGreed.score}/100 (${assetFearAndGreed.displayLabel}). ${candlePat.name} and ${macroPat.name} structure are active with Support at $rSupport and Resistance at $rResistance."
        }

        val actionGuidance = when (decision) {
            TradeDecision.STRONG_BUY -> if (isId) {
                "Area beli optimal di $rEntryLow sampai $rEntryHigh, Stop Loss disiplin di $rStopLoss, dan target bertahap di $rTp1 hingga $rTp2."
            } else {
                "Optimal entry zone at $rEntryLow to $rEntryHigh, disciplined Stop Loss at $rStopLoss, and staged targets from $rTp1 to $rTp2."
            }
            TradeDecision.WAIT_AND_SEE -> if (isId) {
                "Tunggu konfirmasi pantulan di area Support $rSupport atau zona retracement Fibonacci $rFib500 sampai $rFib382 sebelum masuk."
            } else {
                "Wait for bounce confirmation near Support at $rSupport or the Fibonacci retracement zone between $rFib500 and $rFib382 before entering."
            }
            TradeDecision.AVOID -> if (isId) {
                "Hindari entri agresif karena struktur tren dan rasio imbal hasil terhadap risiko belum mendukung."
            } else {
                "Avoid aggressive entries as the current trend structure and risk-to-reward profile are not yet favorable."
            }
        }

        val result = TechnicalAnalysisResult(
            symbol = symbol,
            category = category,
            mode = mode,
            lastPrice = safeRound(lastPrice, decimals),
            priceChangePercent = safeRound(priceChangePercent, 2),
            decision = decision,
            decisionLabel = decisionLabel,
            totalScore = totalScore,
            pillars = PillarScores(
                trend = trendScore,
                momentum = momentumScore,
                priceAction = priceActionScore,
                volume = volumeScore,
                riskReward = riskRewardScore
            ),
            indicators = TechnicalIndicators(
                ema20 = safeRound(ema20, decimals),
                ema50 = safeRound(ema50, decimals),
                sma200 = safeRound(sma200, decimals),
                rsi14 = safeRound(rsi14, 2),
                macdLine = safeRound(macd.macdLine, 3),
                macdSignal = safeRound(macd.signalLine, 3),
                macdHistogram = safeRound(macd.histogram, 3),
                bbUpper = safeRound(bb.upper, decimals),
                bbMiddle = safeRound(bb.middle, decimals),
                bbLower = safeRound(bb.lower, decimals),
                bbSqueeze = bb.isSqueeze,
                stochK = safeRound(osc.stochK, 1),
                stochD = safeRound(osc.stochD, 1),
                adx14 = safeRound(adxData.adx, 1),
                atr14 = safeRound(atrData.atr14, decimals),
                vma20 = if (vma20.isFinite()) vma20.roundToLong() else 0L,
                lastVolume = lastVolume,
                obvRising = obvRising,
                validBreakout = validBreakout,
                marketRegime = if (adxData.adx >= 25.0) MarketRegime.TRENDING else MarketRegime.SIDEWAYS,
                marketCyclePhase = marketCyclePhase,
                goldenCross = goldenCross,
                deathCross = deathCross,
                bullishDivergence = bullishDivergence,
                candlestickPattern = candlePat.name,
                chartPattern = macroPat.name,
                patternCategory = macroPat.category,
                patternBias = combinedBias,
                ema9 = safeRound(ema9, decimals),
                ema12 = safeRound(macd.ema12, decimals),
                ema26 = safeRound(macd.ema26, decimals),
                sma125 = safeRound(sma125, decimals),
                cci20 = safeRound(osc.cci20, 1),
                williamsR14 = safeRound(osc.williamsR14, 1),
                mfi14 = safeRound(osc.mfi14, 1),
                vwap = safeRound(vwap, decimals),
                bbPercentB = safeRound(bb.percentB, 2),
                plusDI = safeRound(adxData.plusDI, 1),
                minusDI = safeRound(adxData.minusDI, 1),
                bearishDivergence = bearishDivergence,
                candlestickPatternDetail = candlePat,
                chartPatternDetail = macroPat
            ),
            levels = KeyPriceLevels(
                support = rSupport,
                resistance = rResistance,
                fib236 = safeRound(fib236, decimals),
                fib382 = rFib382,
                fib500 = rFib500,
                fib618 = rFib618,
                fib786 = safeRound(fib786, decimals),
                fibExt1618 = rFibExt1618,
                pivotP = safeRound(pivotP, decimals),
                pivotR1 = safeRound(pivotR1, decimals),
                pivotR2 = safeRound(pivotR2, decimals),
                pivotS1 = safeRound(pivotS1, decimals),
                pivotS2 = safeRound(pivotS2, decimals),
                fibPivotR1 = safeRound(fibPivotR1, decimals),
                fibPivotS1 = safeRound(fibPivotS1, decimals),
                fibExt1272 = safeRound(fibExt1272, decimals),
                isFibUptrend = isFibUptrend,
                swingLow = safeRound(swingLow, decimals),
                swingHigh = safeRound(swingHigh, decimals)
            ),
            tradingPlan = TradingPlan(
                entryLow = rEntryLow,
                entryHigh = rEntryHigh,
                stopLoss = rStopLoss,
                tp1 = rTp1,
                tp2 = rTp2,
                rrr = safeRound(rrr, 2),
                riskPercent = safeRound(riskPercent, 2),
                rewardPercent = safeRound(rewardPercent, 2),
                dcaZoneLow = min(rFib618, rFib500),
                dcaZoneHigh = max(rFib618, rFib500),
                fibonacciUsageNote = fibonacciUsageNote
            ),
            fundamentalContext = buildFundamentalContext(category, rsi14, language),
            signals = signals.ifEmpty {
                listOf(
                    if (isId) "Pergerakan harga masih dalam fase konsolidasi"
                    else "Price action remains in a consolidation phase"
                )
            },
            warnings = warnings.ifEmpty {
                listOf(
                    if (isId) "Tetap disiplin batasi risiko sesuai Stop Loss"
                    else "Stay disciplined and manage risk using the Stop Loss level"
                )
            },
            assetFearAndGreed = assetFearAndGreed,
            report = UnifiedBackgroundReport(
                headline = decisionLabel,
                cleanSummary = cleanSummary,
                actionGuidance = actionGuidance,
                fibonacciStrategy = fibonacciUsageNote
            ),
            candlestickForecast = candlestickForecast
        )

        synchronized(cacheLock) {
            engineResultCache[cacheKey] = result
        }
        return result
    }

    /**
     * Quantitative forward-looking candlestick pattern projection ("Analisis Masa Depan Candlestick").
     * Combines live forming bar Close Location Value (CLV = (2C - H - L)/(H - L)), wick rejection
     * asymmetry, confirmed closed-bar bias, EMA-20/50 slope, MACD histogram acceleration, RSI-14
     * regime, volume expansion, and Support/Resistance proximity to project the highest-probability
     * next 1-3 candlestick direction, expected pattern formation, confirmation trigger, invalidation,
     * and ATR-14 target band.
     */
    private fun inferPriceDecimals(candles: List<Candle>, lastPrice: Double): Int {
        var maxObserved = if (lastPrice < 2.0) 5 else if (lastPrice < 50.0) 4 else 2
        val sample = candles.takeLast(12)
        for (c in sample) {
            if (!c.close.isFinite()) continue
            val formatted = java.math.BigDecimal.valueOf(c.close).stripTrailingZeros()
            val scale = formatted.scale().coerceAtLeast(0)
            if (scale in 3..5 && scale > maxObserved) {
                maxObserved = scale
            }
        }
        return maxObserved.coerceIn(2, 5)
    }

    /**
     * Delegates to the 6-Stage Closed-Loop Quantitative Candlestick Projection Pipeline:
     *   Stage 1: OhlcvDataGuard (strict OHLCV invariants + causal MAD/Isolation bad-tick filter)
     *   Stage 2: Classical 14-pattern extractor + 1..5 Ghost Candle & 80% probability cone projector
     *   Stage 3: Strictly causal 4-state Gaussian HMM regime classifier
     *   Stage 4: Zero-leakage Walk-Forward calibration, UCB1 Multi-Armed Bandit, Fractional Quarter-Kelly & Vol Targeting
     *   Stage 5: SHAP-style additive feature attributions, River ADWIN concept drift, Historical Trap cosine memory
     *   Stage 6: Locked-number deterministic narrative & structured JSON audit contract
     */
    fun computeCandlestickForwardForecast(
        candles: List<Candle>,
        candlePattern: PatternDetection,
        ema20Arr: DoubleArray,
        ema50Arr: DoubleArray,
        rsi14: Double,
        macdHistogram: Double,
        prevMacdHistogram: Double,
        atr14: Double,
        vma20: Double,
        obvRising: Boolean,
        support: Double,
        resistance: Double,
        decimals: Int,
        language: AppLanguage,
        newsSentimentScore: Double? = null,
        precomputedGuard: SanitizedOhlcvSeries? = null,
        precomputedPartial: com.example.domain.candlestick.DecisionRiskAndErrorEngine.PrecomputedPartialIndicators? = null
    ): CandlestickForwardForecast {
        return CandlestickProjectionPipeline.run(
            rawCandles = candles,
            support = support,
            resistance = resistance,
            decimals = decimals,
            language = language,
            newsSentimentScore = newsSentimentScore,
            ghostHorizon = 5,
            precomputedGuard = precomputedGuard,
            precomputedPartial = precomputedPartial
        )
    }

    fun buildGeminiPromptPayload(analysis: TechnicalAnalysisResult): String {
        val root = JSONObject().apply {
            put("aset", analysis.symbol)
            put("kategoriAset", analysis.category.name)
            put("modeStrategi", analysis.mode.name)
            put("hargaTerakhir", analysis.lastPrice)
            put("perubahanHarianPersen", analysis.priceChangePercent)
            put("keputusanMesin", analysis.decision.name)
            put("skorTotal", analysis.totalScore)
            put("fearAndGreed", JSONObject().apply {
                put("score", analysis.assetFearAndGreed.score)
                put("label", analysis.assetFearAndGreed.displayLabel)
                put("guidance", analysis.assetFearAndGreed.guidance)
            })
            put("rincianSkor", JSONObject().apply {
                put("trend", analysis.pillars.trend)
                put("momentum", analysis.pillars.momentum)
                put("priceAction", analysis.pillars.priceAction)
                put("volume", analysis.pillars.volume)
                put("riskReward", analysis.pillars.riskReward)
            })
            put("indikator", JSONObject().apply {
                put("ema9", analysis.indicators.ema9)
                put("ema20", analysis.indicators.ema20)
                put("ema50", analysis.indicators.ema50)
                put("sma125", analysis.indicators.sma125)
                put("sma200", analysis.indicators.sma200)
                put("rsi14", analysis.indicators.rsi14)
                put("macdLine", analysis.indicators.macdLine)
                put("macdSignal", analysis.indicators.macdSignal)
                put("bbSqueeze", analysis.indicators.bbSqueeze)
                put("bbPercentB", analysis.indicators.bbPercentB)
                put("stochK", analysis.indicators.stochK)
                put("stochD", analysis.indicators.stochD)
                put("cci20", analysis.indicators.cci20)
                put("williamsR14", analysis.indicators.williamsR14)
                put("mfi14", analysis.indicators.mfi14)
                put("vwap", analysis.indicators.vwap)
                put("adx14", analysis.indicators.adx14)
                put("plusDI", analysis.indicators.plusDI)
                put("minusDI", analysis.indicators.minusDI)
                put("atr14", analysis.indicators.atr14)
                put("obvRising", analysis.indicators.obvRising)
                put("validBreakout", analysis.indicators.validBreakout)
                put("marketRegime", analysis.indicators.marketRegime.name)
                put("marketCyclePhase", analysis.indicators.marketCyclePhase.name)
                put("goldenCross", analysis.indicators.goldenCross)
                put("candlestickPattern", analysis.indicators.candlestickPattern)
                put("chartPattern", analysis.indicators.chartPattern)
            })
            put("levelPenting", JSONObject().apply {
                put("support", analysis.levels.support)
                put("resistance", analysis.levels.resistance)
                put("pivotP", analysis.levels.pivotP)
                put("pivotR1", analysis.levels.pivotR1)
                put("pivotS1", analysis.levels.pivotS1)
                put("fib382", analysis.levels.fib382)
                put("fib500", analysis.levels.fib500)
                put("fib618", analysis.levels.fib618)
                put("fibExt1272", analysis.levels.fibExt1272)
                put("fibExt1618", analysis.levels.fibExt1618)
            })
            put("tradingPlan", JSONObject().apply {
                put("entryLow", analysis.tradingPlan.entryLow)
                put("entryHigh", analysis.tradingPlan.entryHigh)
                put("stopLoss", analysis.tradingPlan.stopLoss)
                put("tp1", analysis.tradingPlan.tp1)
                put("tp2", analysis.tradingPlan.tp2)
                put("rrr", analysis.tradingPlan.rrr)
                put("fibonacciUsageNote", analysis.tradingPlan.fibonacciUsageNote)
            })
            analysis.candlestickForecast?.let { fc ->
                put("proyeksiCandlestickMasaDepan", JSONObject().apply {
                    put("arah", fc.direction.name)
                    put("peluangNaikPersen", fc.bullishProbabilityPct)
                    put("peluangTurunPersen", fc.bearishProbabilityPct)
                    put("polaDiharapkan", fc.expectedPatternTitle)
                    put("levelKonfirmasi", fc.confirmTriggerPrice)
                    put("levelInvalidasi", fc.invalidationPrice)
                    put("rentangTargetRendah", fc.projectedLow)
                    put("rentangTargetTinggi", fc.projectedHigh)
                    fc.hmmRegime?.let { put("rezimHmm", it.regime.name) }
                    fc.walkForwardStats?.let {
                        put("akurasiWalkForwardPersen", it.directionalAccuracyPct)
                        put("brierScore", safeRound(it.brierScore, 4))
                    }
                    fc.riskSizing?.let {
                        put("alokasiQuarterKellyVolTargetPersen", it.recommendedPositionPct)
                        put("rasioPayoffB", it.payoffRatioB)
                        put("stopLossAtr", it.atrStopLossPrice)
                    }
                    fc.driftReport?.let { put("adwinConceptDrift", it.isDriftDetected) }
                    fc.trapAlert?.let {
                        put("waspadaJebakanHistoris", it.isTrapWarning)
                        put("kemiripanJebakanPersen", it.maxSimilarityPct)
                    }
                })
            }
            put("sinyalTerdeteksi", JSONArray(analysis.signals))
            put("peringatanRisiko", JSONArray(analysis.warnings))
        }
        return root.toString()
    }
}
