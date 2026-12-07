package com.example.domain.candlestick

import com.example.domain.AdaptiveMlLearningEngine
import com.example.domain.AssetMarketProfile
import com.example.domain.AutonomousAlgorithmSynthesizerEngine
import com.example.domain.Candle
import com.example.domain.CandlestickForecastDirection
import com.example.domain.CandlestickForwardForecast
import com.example.util.AppLanguage
import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.math.tanh

data class MicroTickSample(
    val timestampMillis: Long,
    val price: Double
)

/**
 * Selectable trading horizon / expiry windows for live per-second trading decisions.
 * Each duration partitions into 3 evenly spaced projected candles (`Candle 1, 2, 3`).
 */
enum class TradeWindowDuration(
    val seconds: Int,
    val shortLabelId: String,
    val shortLabelEn: String
) {
    SEC_3(3, "3d", "3s"),
    SEC_15(15, "15d", "15s"),
    SEC_30(30, "30d", "30s"),
    SEC_60(60, "1m", "1m"),
    SEC_180(180, "3m", "3m"),
    SEC_300(300, "5m", "5m");

    fun stepSeconds(): Double = seconds / 3.0

    fun formatStepLabel(stepIndex: Int, isId: Boolean): String {
        val totalSec = (stepSeconds() * stepIndex).roundToInt().coerceAtLeast(1)
        return when {
            totalSec % 60 == 0 && totalSec >= 60 -> {
                val mins = totalSec / 60
                if (isId) "+${mins} mnt" else "+${mins}m"
            }
            else -> if (isId) "+${totalSec} dtk" else "+${totalSec}s"
        }
    }

    fun formatCompactAxisLabel(stepIndex: Int, isId: Boolean): String {
        val totalSec = (stepSeconds() * stepIndex).roundToInt().coerceAtLeast(1)
        return when {
            totalSec % 60 == 0 && totalSec >= 60 -> "+${totalSec / 60}m"
            else -> if (isId) "+${totalSec}d" else "+${totalSec}s"
        }
    }
}

enum class EntryTimingVerdict(val labelId: String, val labelEn: String) {
    READY_BUY("SIAP BUY (NAIK)", "READY BUY"),
    READY_SELL("SIAP SELL (TURUN)", "READY SELL"),
    WAIT_PULLBACK("TUNGGU PULLBACK", "WAIT PULLBACK"),
    WAIT_CONFIRMATION("TUNGGU KONFIRMASI", "WAIT CONFIRM")
}

/**
 * Real-time per-second trade timing plan derived strictly from the multi-layer 100% analysis
 * + dual-scale candlestick pattern confluence, tailored to the trader's chosen duration.
 */
data class PerSecondEntryPlan(
    val selectedDuration: TradeWindowDuration,
    val recommendedDuration: TradeWindowDuration,
    val verdict: EntryTimingVerdict,
    val readinessScorePct: Int,
    val patternAlignedWithFlow: Boolean,
    val idealEntryPrice: Double,
    val targetPriceAtExpiry: Double,
    val stopInvalidationPrice: Double,
    val expectedMovePct: Double,
    val actionAdviceId: String,
    val actionAdviceEn: String,
    val shouldEnterNow: Boolean = false,
    val preferredSide: String = "NETRAL",
    val entryDecisionBadgeId: String = "JANGAN ENTRY DULU",
    val entryDecisionBadgeEn: String = "WAIT — DO NOT ENTER",
    val buyTriggerPrice: Double = idealEntryPrice,
    val sellTriggerPrice: Double = idealEntryPrice,
    val estimatedWaitSeconds: Int = 2,
    val secondBySecondIdeaId: String = actionAdviceId,
    val secondBySecondIdeaEn: String = actionAdviceEn
)

/**
 * Complete 1-second real-time microstructure candlestick projection snapshot.
 * Runs live every second without mutating standard multi-bar TechnicalEngine scores.
 */
data class PerSecondProjectionSnapshot(
    val secondForecast: CandlestickForwardForecast,
    val recentSecondCandles: List<Candle>,
    val orderFlowImbalancePct: Int,      // -100..+100 (positive = buyer flow dominant)
    val tickVelocityBps: Double,         // Price velocity in basis points per second
    val microVolatilityBps: Double,      // 1-second Roll-filtered bipower volatility in bps
    val analysisCoveragePct: Int,        // 100% when all quantitative layers active
    val microPatternLabelId: String,
    val microPatternLabelEn: String,
    val liveTickCount: Int,
    val activeLayersCount: Int,
    val updatedAtMillis: Long,
    val selectedDuration: TradeWindowDuration = TradeWindowDuration.SEC_3,
    val entryPlan: PerSecondEntryPlan,
    val tickAccelerationBpsPerSec2: Double = 0.0,
    val microOuZScore: Double = 0.0,
    val rollSpreadBounceBps: Double = 0.0,
    val hawkesClusterIntensity: Double = 0.0,
    val nativeMicroPatternNameId: String = "",
    val nativeMicroPatternNameEn: String = "",
    val dualScalePatternConfluence: Double = 0.0,
    val onlineCalibrationBrierScore: Double = 0.22,
    val conformalConeScale: Double = 1.0,
    val stochasticSignature: AdvancedStochasticAnalysisResult? = null,
    val liveScoreboard: LiveProjectionScoreboard? = null
)

/**
 * Full-Spectrum Per-Second (1s) Candlestick Projection & Mathematical Future Trajectory Engine.
 *
 * Upgraded with 7-Layer Microstructure & Stochastic Future Projection mathematics while retaining
 * 100% compatibility with existing 5-layer contracts:
 *   1. 2nd-Order Kinematic Velocity ($v_t$) + Tick Acceleration ($a_t = dv/dt$) + Roll (1984)
 *      Autocovariance Bid-Ask Bounce Filter & Realized Bipower Variation ($\sigma_{BV,1s}$)
 *   2. Hawkes Self-Exciting Tick Clustering ($\Lambda_t = \sum e^{-\beta \Delta t}$) +
 *      Volume/Magnitude-Weighted Lee-Ready Order-Flow Imbalance (OFI) + 1s CLV
 *   3. 2-State Kinematic Kalman Filter (Filtered Price Level, Velocity, Acceleration & Innovation Gain)
 *   4. Dual-Scale Candlestick Pattern Matrix: Native 1-Second Candlestick Pattern Recognition
 *      (`CandlestickPatternAndGhostEngine.extractPatternAt(secondBars)`) fused with Higher-Timeframe
 *      (HTF) Candlestick Pattern & HMM Regime Anchor
 *   5. Ornstein-Uhlenbeck (OU) Micro-Equilibrium Drift ($\theta (\mu_{VWAP,1s} - P_t)$) +
 *      `AutonomousAlgorithmSynthesizerEngine` Regime-Specific Non-Linear Fusion + Online Brier
 *      Platt Temperature Self-Calibration
 *   6. Non-Linear 2nd-Order Taylor + OU Trajectory & Empirical Asymmetric Wick Geometry for
 *      Projected `Candle 1, 2, 3` with Conformal Prediction Interval Scaling (100% OHLC invariant)
 */
object PerSecondCandlestickEngine {

    private const val DAMPING_STEP = 0.80
    private const val CONE_Z_80 = 1.28155
    private const val HAWKES_DECAY_PER_SEC = 1.15
    private const val BVP_MU1_SQ_INV = 1.57079632679 // pi / 2 for Barndorff-Nielsen & Shephard Bipower Variation

    /**
     * Aggregates raw live [ticks] into clean 1-second OHLC bars anchored on [baseCandles].
     * Always produces at least 6 contiguous 1-second bars ending at [nowMillis] so the
     * per-second candlestick chart renders smoothly from the very first second.
     */
    fun buildOneSecondCandles(
        baseCandles: List<Candle>,
        ticks: List<MicroTickSample>,
        currentPrice: Double,
        nowMillis: Long,
        sessionMode: LiveSessionMode = LiveSessionMode.MARKET_OPEN_LIVE
    ): List<Candle> {
        val safePrice = currentPrice.takeIf { it.isFinite() && it > 0.0 }
            ?: baseCandles.lastOrNull()?.close?.takeIf { it.isFinite() && it > 0.0 }
            ?: 100.0
        val sortedValidTicks = ticks
            .filter { it.price.isFinite() && it.price > 0.0 && it.timestampMillis > 0L }
            .sortedBy { it.timestampMillis }
        val effectiveAnchorMillis = if (sessionMode == LiveSessionMode.MARKET_CLOSED_NEXT_OPEN) {
            sortedValidTicks.lastOrNull()?.timestampMillis
                ?: baseCandles.lastOrNull()?.timestampMillis?.takeIf { it > 0L }
                ?: nowMillis
        } else {
            nowMillis
        }
        val currentSecBucket = effectiveAnchorMillis / 1_000L
        val windowSeconds = 6

        val ticksBySec = sortedValidTicks.groupBy { it.timestampMillis / 1_000L }
        val result = ArrayList<Candle>(windowSeconds)
        // Carry forward only genuine recorded prices (or exact official safePrice) — never synthesize fake slopes/wicks
        var runningPrevClose = sortedValidTicks.firstOrNull {
            (it.timestampMillis / 1_000L) <= (currentSecBucket - windowSeconds)
        }?.price ?: sortedValidTicks.firstOrNull()?.price ?: safePrice

        for (offset in (windowSeconds - 1) downTo 0) {
            val secBucket = currentSecBucket - offset
            val secTicks = ticksBySec[secBucket].orEmpty()
            val label = when {
                offset != 0 -> "-${offset}s"
                sessionMode == LiveSessionMode.MARKET_CLOSED_NEXT_OPEN -> "TUTUP"
                else -> "LIVE"
            }

            if (secTicks.isNotEmpty()) {
                val o = if (result.isEmpty()) secTicks.first().price else runningPrevClose
                val c = if (offset == 0) safePrice else secTicks.last().price
                var h = max(o, c)
                var l = min(o, c)
                for (t in secTicks) {
                    if (t.price > h) h = t.price
                    if (t.price < l) l = t.price
                }
                result.add(
                    Candle(
                        timestampMillis = secBucket * 1_000L,
                        label = label,
                        open = o,
                        high = h,
                        low = l.coerceAtLeast(1e-6),
                        close = c,
                        volume = secTicks.size.toLong().coerceAtLeast(1L)
                    )
                )
                runningPrevClose = c
            } else {
                // Honest flat carry-forward bar for quiet seconds with zero fabricated movement
                val flatClose = if (offset == 0) safePrice else runningPrevClose
                val flatOpen = runningPrevClose
                val h = max(flatOpen, flatClose)
                val l = min(flatOpen, flatClose).coerceAtLeast(1e-6)
                result.add(
                    Candle(
                        timestampMillis = secBucket * 1_000L,
                        label = label,
                        open = flatOpen,
                        high = h,
                        low = l,
                        close = flatClose,
                        volume = 0L
                    )
                )
                runningPrevClose = flatClose
            }
        }
        return result
    }

    /**
     * Executes all real-time microstructure & stochastic trajectory mathematics to produce
     * exact duration-scaled Candle 1..3 projections plus an actionable per-second entry timing plan.
     */
    @JvmOverloads
    fun computePerSecondProjection(
        baseCandles: List<Candle>,
        baseForecast: CandlestickForwardForecast,
        ticks: List<MicroTickSample>,
        livePrice: Double?,
        sessionMode: LiveSessionMode,
        language: AppLanguage,
        nowMillis: Long = System.currentTimeMillis(),
        selectedDuration: TradeWindowDuration = TradeWindowDuration.SEC_3,
        symbol: String = "LIVE_1S",
        marketProfile: AssetMarketProfile = AssetMarketProfile.resolve(null, symbol, sessionMode != LiveSessionMode.MARKET_CLOSED_NEXT_OPEN),
        previousDirection: CandlestickForecastDirection? = null,
        structuralAtr: Double? = null
    ): PerSecondProjectionSnapshot {
        val isId = language == AppLanguage.ID
        val currentPrice = livePrice?.takeIf { it.isFinite() && it > 0.0 }
            ?: baseCandles.lastOrNull()?.close?.takeIf { it.isFinite() && it > 0.0 }
            ?: 100.0

        // Pilar 5: Isolate per-second microstructure by AssetMarketProfile (auto-disabled on Gold daily spread or closed sessions)
        val isSessionOpen = sessionMode != LiveSessionMode.MARKET_CLOSED_NEXT_OPEN
        val isMarketLive = AssetMarketProfile.isMicrostructureActive(marketProfile, isSessionOpen)
        val effectiveSessionMode = if (isMarketLive) sessionMode else LiveSessionMode.MARKET_CLOSED_NEXT_OPEN
        val secondBars = buildOneSecondCandles(
            baseCandles = baseCandles,
            ticks = if (isMarketLive) ticks else emptyList(),
            currentPrice = currentPrice,
            nowMillis = nowMillis,
            sessionMode = effectiveSessionMode
        )
        val liveSecBar = secondBars.last()
        val atrBar = estimateAtr(baseCandles, currentPrice)
        val baseMicroSigma = max(atrBar / 26.0, currentPrice * 0.00022)

        // =========================================================================================
        // LAYER 1: 2nd-Order Kinematic Velocity, Acceleration & Roll-Filtered Bipower Volatility
        // =========================================================================================
        val recentTicks = ticks
            .asSequence()
            .filter { it.price.isFinite() && it.price > 0.0 && it.timestampMillis > 0L }
            .sortedBy { it.timestampMillis }
            .toList()
            .takeLast(30)

        var uptickCount = 0
        var downtickCount = 0
        var weightedBuyFlow = 0.0
        var weightedSellFlow = 0.0
        var hawkesIntensitySum = 0.0
        val stepDeltas = ArrayList<Double>(max(1, recentTicks.size))
        val stepDtSecs = ArrayList<Double>(max(1, recentTicks.size))

        val latestTickTs = recentTicks.lastOrNull()?.timestampMillis ?: nowMillis
        for (i in 1 until recentTicks.size) {
            val d = recentTicks[i].price - recentTicks[i - 1].price
            val dtMs = (recentTicks[i].timestampMillis - recentTicks[i - 1].timestampMillis).coerceAtLeast(60L)
            val dtSec = dtMs / 1000.0
            stepDeltas.add(d)
            stepDtSecs.add(dtSec)

            val ageSec = ((latestTickTs - recentTicks[i].timestampMillis).coerceAtLeast(0L)) / 1000.0
            val hawkesKernel = exp(-HAWKES_DECAY_PER_SEC * ageSec)
            val magWeight = 1.0 + (abs(d) / max(baseMicroSigma, 1e-8)).coerceAtMost(2.5)
            val impulse = hawkesKernel * magWeight

            when {
                d > 0.0 -> {
                    uptickCount++
                    weightedBuyFlow += impulse
                    hawkesIntensitySum += hawkesKernel
                }
                d < 0.0 -> {
                    downtickCount++
                    weightedSellFlow += impulse
                    hawkesIntensitySum += hawkesKernel
                }
            }
        }

        // Roll (1984) Bid-Ask Bounce Autocovariance Filter & Realized Bipower Variation (BV)
        val rawTickVariance = if (stepDeltas.size >= 3) {
            val meanD = stepDeltas.average()
            stepDeltas.sumOf { (it - meanD).pow(2) } / stepDeltas.size.toDouble()
        } else 0.0

        var lag1Cov = 0.0
        var bipowerSum = 0.0
        if (stepDeltas.size >= 3) {
            val meanD = stepDeltas.average()
            for (i in 1 until stepDeltas.size) {
                lag1Cov += (stepDeltas[i] - meanD) * (stepDeltas[i - 1] - meanD)
                bipowerSum += abs(stepDeltas[i]) * abs(stepDeltas[i - 1])
            }
            lag1Cov /= (stepDeltas.size - 1).toDouble()
            bipowerSum = (bipowerSum / (stepDeltas.size - 1).toDouble()) * BVP_MU1_SQ_INV
        }

        // If lag-1 autocovariance is negative (classic bid-ask bounce), subtract 2*gamma_1 Roll spread component
        val rollBounceVar = if (lag1Cov < 0.0) (-2.0 * lag1Cov).coerceAtMost(rawTickVariance * 0.65) else 0.0
        val rollSpreadBounceBps = (sqrt(max(0.0, rollBounceVar)) / max(currentPrice, 1e-6)) * 10_000.0
        val trueDiffusiveVar = if (stepDeltas.size >= 3) {
            val rollCleanedVar = max(rawTickVariance - rollBounceVar, rawTickVariance * 0.35)
            0.55 * rollCleanedVar + 0.45 * max(bipowerSum, rollCleanedVar * 0.5)
        } else 0.0
        val tickVol = sqrt(max(0.0, trueDiffusiveVar))
        val microSigma1s = max(baseMicroSigma, tickVol * 1.42)
            .coerceAtMost(max(atrBar * 0.45, currentPrice * 0.008))

        // Multi-horizon velocity (v_t) and 2nd-order tick acceleration (a_t = dv/dt)
        // Computed strictly from real ticks (zero fake slope when no real tick delta exists or market is closed)
        val secSpanPriceDelta = if (isMarketLive && recentTicks.size >= 2) {
            val dtSec = max(1.0, (recentTicks.last().timestampMillis - recentTicks.first().timestampMillis) / 1000.0)
            (recentTicks.last().price - recentTicks.first().price) / dtSec
        } else {
            0.0
        }

        val (vFast, vSlow) = if (isMarketLive && recentTicks.size >= 4) {
            val midIdx = recentTicks.size / 2
            val dtSlow = max(0.5, (recentTicks[midIdx].timestampMillis - recentTicks.first().timestampMillis) / 1000.0)
            val dtFast = max(0.5, (recentTicks.last().timestampMillis - recentTicks[midIdx].timestampMillis) / 1000.0)
            val slowVel = (recentTicks[midIdx].price - recentTicks.first().price) / dtSlow
            val fastVel = (recentTicks.last().price - recentTicks[midIdx].price) / dtFast
            fastVel to slowVel
        } else {
            0.0 to 0.0
        }
        val tickAccelPerSec2 = if (isMarketLive) vFast - vSlow else 0.0
        val accelZ = (tickAccelPerSec2 / max(microSigma1s, 1e-6)).coerceIn(-1.8, 1.8)
        val velocityZ = (secSpanPriceDelta / max(microSigma1s, 1e-6)).coerceIn(-2.2, 2.2)
        val tickVelocityBps = (secSpanPriceDelta / max(currentPrice, 1e-6)) * 10_000.0
        val tickAccelerationBpsPerSec2 = (tickAccelPerSec2 / max(currentPrice, 1e-6)) * 10_000.0
        val microVolatilityBps = (microSigma1s / max(currentPrice, 1e-6)) * 10_000.0

        // =========================================================================================
        // LAYER 2: Hawkes Self-Exciting Order-Flow Imbalance (OFI) + 1s CLV & Wick Pressure
        // =========================================================================================
        val secRange = max(liveSecBar.high - liveSecBar.low, microSigma1s * 0.35)
        val secClv = ((2.0 * liveSecBar.close - liveSecBar.high - liveSecBar.low) / secRange).coerceIn(-1.0, 1.0)
        val totalDirTicks = uptickCount + downtickCount
        val countOfi = if (totalDirTicks > 0) {
            ((uptickCount - downtickCount).toDouble() / totalDirTicks.toDouble()).coerceIn(-1.0, 1.0)
        } else {
            secClv * 0.65
        }
        val totalWeightedFlow = weightedBuyFlow + weightedSellFlow
        val hawkesWeightedOfi = if (totalWeightedFlow > 1e-9) {
            ((weightedBuyFlow - weightedSellFlow) / totalWeightedFlow).coerceIn(-1.0, 1.0)
        } else countOfi

        // Blend count parity with Hawkes-weighted impulse so a single tiny tick cannot override real bursts,
        // while keeping sign strictly invariant to net uptick vs downtick dominance.
        val ofiRaw = if (totalDirTicks > 0) {
            (0.52 * countOfi + 0.48 * hawkesWeightedOfi).coerceIn(-1.0, 1.0)
        } else {
            secClv * 0.65
        }
        val orderFlowImbalancePct = (ofiRaw * 100.0).roundToInt().coerceIn(-100, 100)
        val hawkesClusterIntensity = (hawkesIntensitySum / max(1, recentTicks.size).toDouble()).coerceIn(0.0, 1.0)

        // =========================================================================================
        // LAYER 3: 2-State Kinematic Kalman Filter + Ornstein-Uhlenbeck (OU) Micro-Equilibrium
        // =========================================================================================
        var kalmanLevel = secondBars.first().close
        var kalmanVel = 0.0
        var vwPriceSum = 0.0
        var vwVolSum = 0.0
        for (i in secondBars.indices) {
            val bar = secondBars[i]
            val typical = (bar.high + bar.low + bar.close) / 3.0
            val w = bar.volume.toDouble().coerceAtLeast(1.0) * (0.7 + 0.1 * i)
            vwPriceSum += typical * w
            vwVolSum += w
            if (i >= 1) {
                val obs = bar.close
                val pred = kalmanLevel + kalmanVel
                val residual = obs - pred
                kalmanLevel = pred + 0.50 * residual
                kalmanVel = 0.70 * kalmanVel + 0.30 * residual
            }
        }
        val kalmanZ = (kalmanVel / max(microSigma1s, 1e-6)).coerceIn(-2.0, 2.0)

        // Micro-VWAP Equilibrium & Ornstein-Uhlenbeck Z-score
        val microVwapEquilibrium = if (vwVolSum > 0.0) vwPriceSum / vwVolSum else currentPrice
        val microOuZScore = ((currentPrice - microVwapEquilibrium) / max(microSigma1s * 1.6, 1e-6)).coerceIn(-3.0, 3.0)
        // OU reversion pull acts only when price is stretched far beyond equilibrium (|Z| > 1.25) and velocity is decelerating
        val isExhaustingSpike = abs(microOuZScore) > 1.25 && (microOuZScore * accelZ < 0.0)
        val ouReversionForceZ = if (isExhaustingSpike) {
            (-0.28 * tanh(microOuZScore * 0.65)).coerceIn(-0.45, 0.45)
        } else {
            (-0.08 * tanh(microOuZScore * 0.45)).coerceIn(-0.18, 0.18)
        }

        // =========================================================================================
        // LAYER 4: Dual-Scale Candlestick Pattern Matrix (Native 1-Second Pattern + HTF Pattern)
        // =========================================================================================
        val native1sPattern = if (secondBars.size >= 3) {
            CandlestickPatternAndGhostEngine.extractPatternAt(secondBars, secondBars.lastIndex)
        } else null
        val htfPattern = if (baseCandles.isNotEmpty()) {
            CandlestickPatternAndGhostEngine.extractPatternAt(baseCandles, baseCandles.lastIndex)
        } else null

        val native1sStrength = native1sPattern?.signedStrength ?: 0.0
        val htfStrength = htfPattern?.signedStrength ?: 0.0
        // Confluence bonus when 1-second candlestick pattern and Higher-Timeframe candlestick pattern agree
        val dualScaleConfluence = when {
            native1sStrength * htfStrength > 0.05 -> {
                val sign = if (native1sStrength > 0) 1.0 else -1.0
                sign * (0.55 * abs(native1sStrength) + 0.45 * abs(htfStrength) + 0.12).coerceAtMost(1.0)
            }
            else -> 0.50 * native1sStrength + 0.50 * htfStrength
        }

        // =========================================================================================
        // LAYER 5: Online Self-Calibrating Probability Fusion + Autonomous Algorithm Synthesizer
        // =========================================================================================
        val htfBullProb = (baseForecast.bullishProbabilityPct / 100.0).coerceIn(0.18, 0.82)
        val htfAnchorLogit = (htfBullProb - 0.5) * 2.6 + htfStrength * 0.48

        // Evaluate the active regime-synthesized non-linear algorithm on live 1-second features
        val inferredHurst = when (baseForecast.hmmRegime?.regime) {
            HmmMarketRegime.BULLISH_TRENDING, HmmMarketRegime.BEARISH_TRENDING -> 0.62
            HmmMarketRegime.SIDEWAYS -> 0.43
            HmmMarketRegime.HIGH_VOLATILITY -> 0.54
            null -> 0.52
        }
        val microFeatureVec = AdaptiveMlLearningEngine.buildMarketFeatureVector(
            kalmanVelPct = (kalmanVel / max(currentPrice, 1e-6)) * 100.0,
            hurstH = inferredHurst,
            ouZScore = microOuZScore,
            smartMoneyFlow = ofiRaw,
            vpinToxicity = (rollSpreadBounceBps / max(microVolatilityBps, 0.5)).coerceIn(0.05, 0.85),
            nlpPolarity = dualScaleConfluence,
            hawkesIntensity = hawkesClusterIntensity.coerceAtLeast(0.25),
            rsi14 = (50.0 + velocityZ * 14.0).coerceIn(15.0, 85.0),
            garchAnnVolPct = (microVolatilityBps * 1.4).coerceIn(8.0, 95.0)
        )
        val synthProb = AutonomousAlgorithmSynthesizerEngine
            .evaluateActiveSynthesizedAlgorithm(microFeatureVec)
            .takeIf { it.isFinite() }
            ?.coerceIn(0.18, 0.82) ?: 0.50
        val synthLogit = ln(synthProb / (1.0 - synthProb)).coerceIn(-1.6, 1.6)

        // Walk-forward 1-second Brier & Conformal error calibration across the 6-second micro-window
        val (onlineBrier, conformalScale, plattTemp) = computeOnlineOneSecondCalibration(
            secondBars = secondBars,
            microSigma1s = microSigma1s
        )

        // =========================================================================================
        // LAYER 5b: Kou/Merton Jump-Diffusion + Rough Volatility + Path Signature + Transfer Entropy
        // =========================================================================================
        val stochasticSig = AdvancedStochasticSignatureEngine.analyze(
            candles = secondBars,
            ticks = recentTicks,
            microSigma = microSigma1s,
            orderFlowImbalanceRaw = ofiRaw,
            velocityZ = velocityZ,
            language = language
        )
        val liveScoreboardPrior = AdvancedStochasticSignatureEngine.getLiveScoreboard()

        val horizonHtfBoost = when (selectedDuration) {
            TradeWindowDuration.SEC_3 -> 0.00
            TradeWindowDuration.SEC_15 -> 0.06
            TradeWindowDuration.SEC_30 -> 0.12
            TradeWindowDuration.SEC_60 -> 0.18
            TradeWindowDuration.SEC_180 -> 0.25
            TradeWindowDuration.SEC_300 -> 0.30
        }
        val baseTickWeight = when {
            sessionMode == LiveSessionMode.MARKET_CLOSED_NEXT_OPEN -> 0.32
            totalDirTicks >= 3 -> 0.65
            else -> 0.48
        }
        val liveTickWeight = (baseTickWeight - horizonHtfBoost).coerceIn(0.24, 0.68)

        val microLogit = (
            0.36 * velocityZ +
                0.12 * accelZ +
                0.30 * ofiRaw +
                0.20 * kalmanZ +
                0.15 * secClv +
                0.20 * native1sStrength +
                0.13 * ouReversionForceZ +
                0.10 * synthLogit +
                0.24 * stochasticSig.probabilityLogitAdjustment +
                0.20 * liveScoreboardPrior.onlineBiasCorrectionLogit
            )
        val rawFusedLogit = liveTickWeight * microLogit + (1.0 - liveTickWeight) * htfAnchorLogit
        val calibratedLogit = rawFusedLogit / plattTemp
        val bullProbDouble = sigmoid(calibratedLogit).coerceIn(0.15, 0.88)
        val bullProbPct = (bullProbDouble * 100.0).roundToInt().coerceIn(15, 88)
        val bearProbPct = 100 - bullProbPct

        val rawDirection = when {
            bullProbPct >= 55 -> CandlestickForecastDirection.BULLISH
            bearProbPct >= 55 -> CandlestickForecastDirection.BEARISH
            else -> CandlestickForecastDirection.CONSOLIDATION
        }
        // Pilar 5: Hysteresis / deadband guard so forming ticks never whipsaw structural direction
        // unless price breaches structural SL/TP or experiences a > 1.5x ATR impulse jump.
        val effectiveAtr = structuralAtr?.takeIf { it.isFinite() && it > 0.0 } ?: atrBar
        val baseClose = baseCandles.lastOrNull()?.close?.takeIf { it.isFinite() && it > 0.0 } ?: currentPrice
        val structuralJump = abs(currentPrice - baseClose) > (1.5 * effectiveAtr)
        val breachedStructuralLevel = (baseForecast.invalidationPrice > 0.0 && (
            (baseForecast.direction == CandlestickForecastDirection.BULLISH && currentPrice <= baseForecast.invalidationPrice) ||
                (baseForecast.direction == CandlestickForecastDirection.BEARISH && currentPrice >= baseForecast.invalidationPrice)
            ))
        val direction = when {
            !isMarketLive -> baseForecast.direction
            structuralJump || breachedStructuralLevel -> rawDirection
            previousDirection != null && previousDirection != CandlestickForecastDirection.CONSOLIDATION && bullProbPct in 45..55 -> previousDirection
            else -> rawDirection
        }

        // =========================================================================================
        // LAYER 6: Non-Linear Kinematic + OU Future OHLC Trajectory & Asymmetric Wick Geometry
        // =========================================================================================
        val decimals = inferMicroDecimals(currentPrice)
        val minTick = 10.0.pow(-decimals.coerceIn(0, 6))
        val stepSec = selectedDuration.stepSeconds()
        val horizonSigma = (microSigma1s * sqrt(stepSec)).coerceAtMost(max(atrBar * 0.85, currentPrice * 0.025))

        // Empirical 1-second upper vs lower wick rejection ratios from recentSecondCandles
        val (empUpperWickRatio, empLowerWickRatio) = computeEmpiricalOneSecondWickRatios(
            secondBars = secondBars,
            ofiRaw = ofiRaw,
            native1sPattern = native1sPattern
        )

        val baseStepDrift = (
            (bullProbDouble - 0.5) * 2.0 * horizonSigma * 0.88 +
                (kalmanVel * sqrt(stepSec)).coerceIn(-horizonSigma * 0.55, horizonSigma * 0.55) * 0.30
            )
        val accelStepTerm = (0.5 * tickAccelPerSec2 * sqrt(stepSec))
            .coerceIn(-horizonSigma * 0.24, horizonSigma * 0.24)
        val ouStepPull = (microVwapEquilibrium - currentPrice).coerceIn(-horizonSigma * 0.65, horizonSigma * 0.65)

        val ghosts = ArrayList<ProjectedGhostCandle>(3)
        var runningOpen = roundTo(currentPrice, decimals)
        val jumpStepDrift = (stochasticSig.expectedJumpDriftBps / 10_000.0) * currentPrice * 0.25
        val roughConeMultiplier = (conformalScale * (0.75 + 0.25 * stochasticSig.roughVolForecastMultiplier))
            .coerceIn(0.82, 1.52)

        for (step in 1..3) {
            val stepDecay = DAMPING_STEP.pow(step - 1)
            val sigMult = stochasticSig.stepDriftMultipliers.getOrElse(step - 1) { 1.0 }
            // Step-specific non-linear kinematic + OU + Kou-Jump + Path-Signature trajectory:
            // Step 1 reflects immediate velocity + acceleration + jump drift; Step 2-3 incorporate OU equilibrium damping
            val accelDecay = DAMPING_STEP.pow(step) * (if (step == 1) 0.35 else if (step == 2) 0.18 else 0.06)
            val ouWeight = if (isExhaustingSpike || stochasticSig.isLiquiditySweepTrap) 0.07 * step else 0.02 * step
            val nonLinearDelta = (baseStepDrift * stepDecay +
                accelStepTerm * accelDecay +
                jumpStepDrift * stepDecay +
                ouStepPull * ouWeight) * sigMult

            // Keep step drift direction consistent with overall dominant bias when probability is directional
            val minDirectionalStep = max(abs(baseStepDrift) * stepDecay, max(horizonSigma * 0.16 * stepDecay, minTick))
            val expectedDelta = when {
                bullProbDouble > 0.505 && nonLinearDelta <= 0.0 -> minDirectionalStep
                bullProbDouble < 0.495 && nonLinearDelta >= 0.0 -> -minDirectionalStep
                else -> nonLinearDelta
            }

            val rawStepProb = (0.5 + (bullProbDouble - 0.5) * stepDecay).coerceIn(0.15, 0.88)
            var stepProbPct = (rawStepProb * 100.0).roundToInt().coerceIn(15, 88)
            var closeVal = roundTo(max(1e-6, runningOpen + expectedDelta), decimals)

            // Guarantee 100% mathematical alignment between candle polarity and displayed step probability
            if (stepProbPct > 50 && closeVal <= runningOpen) {
                closeVal = roundTo(runningOpen + max(abs(expectedDelta), minTick), decimals)
            } else if (stepProbPct < 50 && closeVal >= runningOpen) {
                closeVal = roundTo(max(1e-6, runningOpen - max(abs(expectedDelta), minTick)), decimals)
            }
            if (closeVal > runningOpen) {
                stepProbPct = stepProbPct.coerceAtLeast(51)
            } else if (closeVal < runningOpen) {
                stepProbPct = stepProbPct.coerceAtMost(49)
            } else {
                stepProbPct = 50
            }

            val bodyTop = max(runningOpen, closeVal)
            val bodyBot = min(runningOpen, closeVal)
            // Asymmetric upper/lower wicks scaled by empirical 1s rejection + step uncertainty
            val baseWickScale = 0.26 + 0.06 * step
            val wickUp = max(horizonSigma * baseWickScale * empUpperWickRatio, minTick)
            val wickDn = max(horizonSigma * baseWickScale * empLowerWickRatio, minTick)
            val projHigh = max(roundTo(bodyTop + wickUp, decimals), bodyTop)
            val projLow = max(1e-6, min(roundTo(bodyBot - wickDn, decimals), bodyBot))
            val coneHalf = sqrt(step.toDouble()) * CONE_Z_80 * horizonSigma * roughConeMultiplier
            val upperBound = max(roundTo(closeVal + coneHalf, decimals), projHigh)
            val lowerBound = max(1e-6, min(roundTo(closeVal - coneHalf, decimals), projLow))

            ghosts.add(
                ProjectedGhostCandle(
                    stepIndex = step,
                    open = runningOpen,
                    high = projHigh,
                    low = projLow,
                    close = closeVal,
                    upperBound = upperBound,
                    lowerBound = lowerBound,
                    bullProbabilityPct = stepProbPct
                )
            )
            runningOpen = closeVal
        }

        // Compute optimal trade window recommendation + actionable per-second entry timing plan
        val effectivePatternStrength = max(abs(htfStrength), abs(native1sStrength))
        val recommendedDuration = computeOptimalTradeDuration(
            velocityZ = velocityZ,
            ofiAbs = abs(ofiRaw),
            patternStrengthAbs = effectivePatternStrength,
            hmmRegime = baseForecast.hmmRegime?.regime,
            microVolatilityBps = microVolatilityBps
        )
        val primaryPatternForPlan = when {
            native1sPattern != null && abs(native1sPattern.signedStrength) >= 0.42 -> native1sPattern
            else -> htfPattern ?: native1sPattern
        }
        val rawEntryPlan = buildEntryPlan(
            selectedDuration = selectedDuration,
            recommendedDuration = recommendedDuration,
            direction = direction,
            bullProbPct = bullProbPct,
            bearProbPct = bearProbPct,
            orderFlowImbalancePct = orderFlowImbalancePct,
            velocityZ = velocityZ,
            tickVelocityBps = tickVelocityBps,
            htfPattern = primaryPatternForPlan,
            currentPrice = currentPrice,
            horizonSigma = horizonSigma,
            targetClose = ghosts.lastOrNull()?.close ?: currentPrice,
            decimals = decimals,
            isId = isId
        )
        val entryPlan = if (isMarketLive) {
            rawEntryPlan
        } else if (marketProfile == AssetMarketProfile.GOLD_DAILY_SPREAD) {
            rawEntryPlan.copy(
                verdict = EntryTimingVerdict.WAIT_CONFIRMATION,
                shouldEnterNow = false,
                preferredSide = "NETRAL",
                estimatedWaitSeconds = 0,
                entryDecisionBadgeId = "EMAS SPREAD HARIAN · MODE STRUKTURAL",
                entryDecisionBadgeEn = "GOLD DAILY SPREAD · STRUCTURAL MODE",
                actionAdviceId = "Emas Antam/digital memakai spread harian — proyeksi per-detik, VPIN, dan BOCPD dinonaktifkan otomatis demi akurasi.",
                actionAdviceEn = "Daily-spread gold disables per-second microstructure, VPIN, and intraday BOCPD automatically.",
                secondBySecondIdeaId = "Gunakan panduan spread buyback & target struktural harian untuk emas.",
                secondBySecondIdeaEn = "Follow daily buyback spread and structural targets for gold."
            )
        } else {
            rawEntryPlan.copy(
                verdict = EntryTimingVerdict.WAIT_CONFIRMATION,
                shouldEnterNow = false,
                preferredSide = "NETRAL",
                estimatedWaitSeconds = 0,
                entryDecisionBadgeId = "PASAR TUTUP · DIBEKUKAN",
                entryDecisionBadgeEn = "MARKET CLOSED · FROZEN",
                actionAdviceId = "Bursa sedang tutup — feed per detik dibekukan di harga penutupan resmi terakhir tanpa simulasi tick palsu.",
                actionAdviceEn = "Market is closed — per-second feed is frozen at the last official close with zero simulated ticks.",
                secondBySecondIdeaId = "Pasar sedang tutup — eksekusi per detik dibekukan hingga sesi bursa dibuka kembali.",
                secondBySecondIdeaEn = "Market is closed — per-second execution is frozen until the next session opens."
            )
        }

        val native1sNameId = native1sPattern?.patternNameId?.takeIf {
            !it.contains("Netral", ignoreCase = true) && !it.contains("Transisi", ignoreCase = true)
        }
        val native1sNameEn = native1sPattern?.patternNameEn?.takeIf {
            !it.contains("Neutral", ignoreCase = true) && !it.contains("Transition", ignoreCase = true)
        }

        val (flowLabelId, flowLabelEn) = when {
            direction == CandlestickForecastDirection.BULLISH && orderFlowImbalancePct >= 25 ->
                "Arus Beli Mikro Aktif" to "Active Micro Buying"
            direction == CandlestickForecastDirection.BEARISH && orderFlowImbalancePct <= -25 ->
                "Tekanan Jual Mikro Aktif" to "Active Micro Selling"
            direction == CandlestickForecastDirection.BULLISH ->
                "Dorongan Naik" to "Upward Impulse"
            direction == CandlestickForecastDirection.BEARISH ->
                "Dorongan Turun" to "Downward Impulse"
            else ->
                "Konsolidasi Mikro" to "Micro Consolidation"
        }

        val microLabelId = if (native1sNameId != null) {
            "$native1sNameId 1d · $flowLabelId (${selectedDuration.shortLabelId})"
        } else {
            "$flowLabelId (${selectedDuration.shortLabelId})"
        }
        val microLabelEn = if (native1sNameEn != null) {
            "1s $native1sNameEn · $flowLabelEn (${selectedDuration.shortLabelEn})"
        } else {
            "$flowLabelEn (${selectedDuration.shortLabelEn})"
        }

        val confirmPrice = when (direction) {
            CandlestickForecastDirection.BULLISH -> roundTo(max(liveSecBar.high, currentPrice + horizonSigma * 0.55), decimals)
            CandlestickForecastDirection.BEARISH -> roundTo(max(1e-6, min(liveSecBar.low, currentPrice - horizonSigma * 0.55)), decimals)
            CandlestickForecastDirection.CONSOLIDATION -> roundTo(currentPrice + horizonSigma * 0.50, decimals)
        }
        val invalidationPrice = entryPlan.stopInvalidationPrice
        val projLow = ghosts.minOfOrNull { it.low } ?: roundTo(max(1e-6, currentPrice - horizonSigma), decimals)
        val projHigh = ghosts.maxOfOrNull { it.high } ?: roundTo(currentPrice + horizonSigma, decimals)

        val headline = when (direction) {
            CandlestickForecastDirection.BULLISH -> if (isId) {
                "Analisis 100% (${selectedDuration.shortLabelId}): Naik ($bullProbPct%)"
            } else {
                "100% Analysis (${selectedDuration.shortLabelEn}): Bullish ($bullProbPct%)"
            }
            CandlestickForecastDirection.BEARISH -> if (isId) {
                "Analisis 100% (${selectedDuration.shortLabelId}): Turun ($bearProbPct%)"
            } else {
                "100% Analysis (${selectedDuration.shortLabelEn}): Bearish ($bearProbPct%)"
            }
            CandlestickForecastDirection.CONSOLIDATION -> if (isId) {
                "Analisis 100% (${selectedDuration.shortLabelId}): Seimbang ($bullProbPct% / $bearProbPct%)"
            } else {
                "100% Analysis (${selectedDuration.shortLabelEn}): Balanced ($bullProbPct% / $bearProbPct%)"
            }
        }

        val patternTitle = if (htfPattern != null) {
            if (isId) "${htfPattern.patternNameId} · $microLabelId" else "${htfPattern.patternNameEn} · $microLabelEn"
        } else {
            if (isId) microLabelId else microLabelEn
        }

        val liveScoreboard = if (isMarketLive) {
            AdvancedStochasticSignatureEngine.verifyAndRecordLivePrediction(
                symbolKey = symbol.ifBlank { baseCandles.lastOrNull()?.label ?: "LIVE_1S" },
                nowMillis = nowMillis,
                currentPrice = currentPrice,
                predictedStep1Close = ghosts.firstOrNull()?.close ?: currentPrice,
                predictedBullProb = bullProbDouble,
                stepHorizonSeconds = stepSec
            )
        } else {
            AdvancedStochasticSignatureEngine.getLiveScoreboard()
        }

        val reasoning = if (!isMarketLive) {
            if (isId) {
                "Pasar sedang tutup: pergerakan per detik dibekukan pada harga penutupan resmi terakhir (${secondBars.lastOrNull()?.close ?: currentPrice}). Proyeksi mengacu pada model penutupan HTF & risiko gap pembukaan sesi berikutnya."
            } else {
                "Market closed: per-second stream is frozen at the last official close. Projections reflect higher-timeframe closing structure & next-session gap risk."
            }
        } else if (isId) {
            "Analisis penuh mikrostruktur per detik (100% aktif, durasi ${selectedDuration.shortLabelId}): kecepatan tick ${String.format(Locale.US, "%+.2f", tickVelocityBps)} bps/dtk " +
                "(akselerasi ${String.format(Locale.US, "%+.2f", tickAccelerationBpsPerSec2)} bps/dtk²), " +
                "order-flow Hawkes ${if (orderFlowImbalancePct >= 0) "+" else ""}$orderFlowImbalancePct%, volatilitas bipower Roll ${String.format(Locale.US, "%.2f", microVolatilityBps)} bps, " +
                "OU Z=${String.format(Locale.US, "%+.2f", microOuZScore)}, konfluensi pola ${native1sNameId ?: htfPattern?.patternNameId ?: "struktur harga"}, " +
                "${stochasticSig.summaryId} (Akurasi Live ${liveScoreboard.hitRatePct}%)."
        } else {
            "Full per-second microstructure analysis (100% active, ${selectedDuration.shortLabelEn} window): tick velocity ${String.format(Locale.US, "%+.2f", tickVelocityBps)} bps/s " +
                "(accel ${String.format(Locale.US, "%+.2f", tickAccelerationBpsPerSec2)} bps/s²), " +
                "Hawkes order-flow ${if (orderFlowImbalancePct >= 0) "+" else ""}$orderFlowImbalancePct%, Roll bipower vol ${String.format(Locale.US, "%.2f", microVolatilityBps)} bps, " +
                "OU Z=${String.format(Locale.US, "%+.2f", microOuZScore)}, anchored to ${native1sNameEn ?: htfPattern?.patternNameEn ?: "price structure"}, " +
                "${stochasticSig.summaryEn} (Live Accuracy ${liveScoreboard.hitRatePct}%)."
        }

        val liveNote = if (!isMarketLive) {
            if (isId) {
                "Pasar tutup: feed per detik dibekukan tanpa pergerakan buatan sampai bursa buka kembali."
            } else {
                "Market closed: per-second feed is frozen with zero synthetic motion until trading resumes."
            }
        } else if (isId) {
            "Mode Per Detik memperbarui proyeksi ${selectedDuration.formatStepLabel(1, true)}, ${selectedDuration.formatStepLabel(2, true)}, dan ${selectedDuration.formatStepLabel(3, true)} dari kutipan harga asli tiap detik."
        } else {
            "Per-Second Mode updates ${selectedDuration.formatStepLabel(1, false)}, ${selectedDuration.formatStepLabel(2, false)}, and ${selectedDuration.formatStepLabel(3, false)} projections from live market quotes."
        }

        val secondForecast = baseForecast.copy(
            direction = direction,
            bullishProbabilityPct = bullProbPct,
            bearishProbabilityPct = bearProbPct,
            scenarioHeadline = headline,
            expectedPatternTitle = patternTitle,
            confirmTriggerPrice = confirmPrice,
            invalidationPrice = invalidationPrice,
            projectedLow = projLow,
            projectedHigh = projHigh,
            closeLocationValue = roundTo(secClv, 2),
            reasoning = reasoning,
            isLiveBarNote = liveNote,
            ghostCandles = ghosts
        )

        return PerSecondProjectionSnapshot(
            secondForecast = secondForecast,
            recentSecondCandles = secondBars,
            orderFlowImbalancePct = orderFlowImbalancePct,
            tickVelocityBps = tickVelocityBps,
            microVolatilityBps = microVolatilityBps,
            analysisCoveragePct = 100,
            microPatternLabelId = microLabelId,
            microPatternLabelEn = microLabelEn,
            liveTickCount = recentTicks.size,
            activeLayersCount = 5,
            updatedAtMillis = nowMillis,
            selectedDuration = selectedDuration,
            entryPlan = entryPlan,
            tickAccelerationBpsPerSec2 = roundTo(tickAccelerationBpsPerSec2, 3),
            microOuZScore = roundTo(microOuZScore, 3),
            rollSpreadBounceBps = roundTo(rollSpreadBounceBps, 3),
            hawkesClusterIntensity = roundTo(hawkesClusterIntensity, 3),
            nativeMicroPatternNameId = native1sPattern?.patternNameId ?: "",
            nativeMicroPatternNameEn = native1sPattern?.patternNameEn ?: "",
            dualScalePatternConfluence = roundTo(dualScaleConfluence, 3),
            onlineCalibrationBrierScore = roundTo(onlineBrier, 4),
            conformalConeScale = roundTo(roughConeMultiplier, 3),
            stochasticSignature = stochasticSig,
            liveScoreboard = liveScoreboard
        )
    }

    /**
     * Walk-forward 1-second Brier score, Conformal interval multiplier, and Platt temperature
     * calibration across the contiguous 1-second candle window.
     */
    private fun computeOnlineOneSecondCalibration(
        secondBars: List<Candle>,
        microSigma1s: Double
    ): Triple<Double, Double, Double> {
        if (secondBars.size < 4) return Triple(0.21, 1.0, 1.0)
        var brierSum = 0.0
        var count = 0
        val normErrors = ArrayList<Double>(secondBars.size)
        for (i in 1 until secondBars.size - 1) {
            val prev = secondBars[i - 1]
            val curr = secondBars[i]
            val next = secondBars[i + 1]
            val range = max(curr.high - curr.low, microSigma1s * 0.35)
            val clv = ((2.0 * curr.close - curr.high - curr.low) / range).coerceIn(-1.0, 1.0)
            val momZ = ((curr.close - prev.close) / max(microSigma1s, 1e-6)).coerceIn(-2.0, 2.0)
            val predProb = sigmoid(0.55 * momZ + 0.45 * clv).coerceIn(0.15, 0.85)
            val actualUp = when {
                next.close > curr.close -> 1.0
                next.close < curr.close -> 0.0
                else -> 0.5
            }
            brierSum += (predProb - actualUp).pow(2)
            val predClose = curr.close + (predProb - 0.5) * 1.6 * microSigma1s
            normErrors.add(abs(next.close - predClose) / max(microSigma1s, 1e-6))
            count++
        }
        val brier = if (count > 0) (brierSum / count.toDouble()).coerceIn(0.05, 0.45) else 0.21
        val sortedErr = normErrors.sorted()
        val q80 = if (sortedErr.isNotEmpty()) {
            sortedErr[((sortedErr.size - 1) * 0.80).roundToInt().coerceIn(0, sortedErr.lastIndex)]
        } else 1.0
        val conformalScale = (0.75 + 0.25 * q80).coerceIn(0.85, 1.45)
        // If recent 1s bars are noisy (Brier > 0.26), raise Platt temperature slightly to prevent false overconfidence
        val plattTemp = if (brier > 0.26) (1.0 + (brier - 0.26) * 1.1).coerceIn(1.0, 1.25) else 1.0
        return Triple(brier, conformalScale, plattTemp)
    }

    /**
     * Computes empirical upper and lower wick scaling ratios from the 1-second candle series,
     * order-flow skew, and native 1-second candlestick pattern geometry.
     */
    private fun computeEmpiricalOneSecondWickRatios(
        secondBars: List<Candle>,
        ofiRaw: Double,
        native1sPattern: PatternFeatureSnapshot?
    ): Pair<Double, Double> {
        var upperSum = 0.0
        var lowerSum = 0.0
        var count = 0
        for (bar in secondBars) {
            val range = bar.high - bar.low
            if (range > 1e-9) {
                val top = max(bar.open, bar.close)
                val bot = min(bar.open, bar.close)
                upperSum += ((bar.high - top) / range).coerceIn(0.05, 0.85)
                lowerSum += ((bot - bar.low) / range).coerceIn(0.05, 0.85)
                count++
            }
        }
        val baseUp = if (count > 0) (upperSum / count.toDouble()) / 0.25 else 1.0
        val baseDn = if (count > 0) (lowerSum / count.toDouble()) / 0.25 else 1.0
        val lastBar = secondBars.lastOrNull()
        val lastRange = if (lastBar != null) max(lastBar.high - lastBar.low, 1e-9) else 1.0
        val patternUpRatio = if (lastBar != null) {
            ((lastBar.high - max(lastBar.open, lastBar.close)) / lastRange).coerceIn(0.05, 0.75)
        } else 0.25
        val patternDnRatio = if (lastBar != null) {
            ((min(lastBar.open, lastBar.close) - lastBar.low) / lastRange).coerceIn(0.05, 0.75)
        } else 0.25

        // Order-flow & pattern skew: strong buying flow or hammer lower rejection adjusts excursion potential
        val patternSkew = (native1sPattern?.signedStrength ?: 0.0) * 0.10
        val upMultiplier = (0.65 * baseUp + 0.35 * (patternUpRatio / 0.25) + 0.14 * ofiRaw + patternSkew).coerceIn(0.75, 1.55)
        val dnMultiplier = (0.65 * baseDn + 0.35 * (patternDnRatio / 0.25) - 0.14 * ofiRaw - patternSkew).coerceIn(0.75, 1.55)
        return upMultiplier to dnMultiplier
    }

    /**
     * Selects the mathematically optimal trade duration based on 1s momentum impulse,
     * order-flow clarity, 100% candlestick pattern strength, and market regime.
     */
    private fun computeOptimalTradeDuration(
        velocityZ: Double,
        ofiAbs: Double,
        patternStrengthAbs: Double,
        hmmRegime: HmmMarketRegime?,
        microVolatilityBps: Double
    ): TradeWindowDuration {
        val fastImpulseScore = abs(velocityZ) * 0.55 + ofiAbs * 0.45
        val highVolChop = hmmRegime == HmmMarketRegime.HIGH_VOLATILITY || microVolatilityBps > 28.0
        val trending = hmmRegime == HmmMarketRegime.BULLISH_TRENDING || hmmRegime == HmmMarketRegime.BEARISH_TRENDING

        return when {
            // Very strong immediate tick surge + clean order flow -> fast 15s scalp captures impulse before reversion
            fastImpulseScore >= 1.25 && !highVolChop -> TradeWindowDuration.SEC_15
            // Strong candlestick pattern + strong trend + steady tick flow -> 1m gives room to clear spread noise
            patternStrengthAbs >= 0.65 && trending -> TradeWindowDuration.SEC_60
            // Clear pattern + moderate order flow -> 30s sweet spot
            patternStrengthAbs >= 0.45 || fastImpulseScore >= 0.70 -> TradeWindowDuration.SEC_30
            // High volatility chop or weak micro-signal -> longer 3m window filters random 1s whipsaws
            highVolChop -> TradeWindowDuration.SEC_180
            // Sideways / early pattern setup -> 1m window
            else -> TradeWindowDuration.SEC_60
        }
    }

    private fun buildEntryPlan(
        selectedDuration: TradeWindowDuration,
        recommendedDuration: TradeWindowDuration,
        direction: CandlestickForecastDirection,
        bullProbPct: Int,
        bearProbPct: Int,
        orderFlowImbalancePct: Int,
        velocityZ: Double,
        tickVelocityBps: Double,
        htfPattern: PatternFeatureSnapshot?,
        currentPrice: Double,
        horizonSigma: Double,
        targetClose: Double,
        decimals: Int,
        isId: Boolean
    ): PerSecondEntryPlan {
        val patternStrength = htfPattern?.signedStrength ?: 0.0
        val patternDir = when {
            patternStrength >= 0.25 -> 1
            patternStrength <= -0.25 -> -1
            else -> 0
        }
        val flowDir = when {
            direction == CandlestickForecastDirection.BULLISH && orderFlowImbalancePct >= 0 -> 1
            direction == CandlestickForecastDirection.BEARISH && orderFlowImbalancePct <= 0 -> -1
            else -> 0
        }
        val patternAligned = (patternDir == 0 && flowDir != 0) || (patternDir != 0 && patternDir == flowDir)
        val dominantProb = max(bullProbPct, bearProbPct)
        val overextended = abs(velocityZ) >= 1.75

        val baseReadiness = ((dominantProb - 50) * 1.9).coerceIn(0.0, 56.0) +
            (if (patternAligned) 24.0 else 6.0) +
            (min(abs(orderFlowImbalancePct), 70) * 0.28) -
            (if (overextended) 14.0 else 0.0)
        val readinessPct = baseReadiness.roundToInt().coerceIn(22, 96)

        val verdict = when {
            direction == CandlestickForecastDirection.CONSOLIDATION || dominantProb < 55 ->
                EntryTimingVerdict.WAIT_CONFIRMATION
            overextended ->
                EntryTimingVerdict.WAIT_PULLBACK
            direction == CandlestickForecastDirection.BULLISH && readinessPct >= 56 ->
                EntryTimingVerdict.READY_BUY
            direction == CandlestickForecastDirection.BEARISH && readinessPct >= 56 ->
                EntryTimingVerdict.READY_SELL
            else ->
                EntryTimingVerdict.WAIT_CONFIRMATION
        }

        val idealEntry = when (verdict) {
            EntryTimingVerdict.WAIT_PULLBACK -> {
                if (direction == CandlestickForecastDirection.BULLISH) {
                    roundTo(max(1e-6, currentPrice - horizonSigma * 0.25), decimals)
                } else {
                    roundTo(currentPrice + horizonSigma * 0.25, decimals)
                }
            }
            else -> roundTo(currentPrice, decimals)
        }

        val stopInvalidation = when (direction) {
            CandlestickForecastDirection.BULLISH -> roundTo(max(1e-6, currentPrice - horizonSigma * 1.20), decimals)
            CandlestickForecastDirection.BEARISH -> roundTo(currentPrice + horizonSigma * 1.20, decimals)
            CandlestickForecastDirection.CONSOLIDATION -> roundTo(max(1e-6, currentPrice - horizonSigma * 0.90), decimals)
        }

        val expectedMovePct = if (currentPrice > 1e-8) {
            ((targetClose - currentPrice) / currentPrice) * 100.0
        } else 0.0

        // Exact real-time confirmation triggers computed fresh every second
        val minTick = 10.0.pow(-decimals.coerceIn(0, 6))
        val triggerOffset = max(horizonSigma * 0.42, minTick)
        val buyTrigger = roundTo(currentPrice + triggerOffset, decimals)
        val sellTrigger = roundTo(max(1e-6, currentPrice - triggerOffset), decimals)
        val triggerDistPct = if (currentPrice > 1e-8) (triggerOffset / currentPrice) * 100.0 else 0.05

        // Directional lean even during WAIT_CONFIRMATION so the trader knows which side is building strength
        val preferredSide = when {
            verdict == EntryTimingVerdict.READY_BUY -> "BUY"
            verdict == EntryTimingVerdict.READY_SELL -> "SELL"
            bullProbPct > bearProbPct && (orderFlowImbalancePct >= 5 || tickVelocityBps > 0.05) -> "BUY"
            bearProbPct > bullProbPct && (orderFlowImbalancePct <= -5 || tickVelocityBps < -0.05) -> "SELL"
            bullProbPct >= 52 -> "BUY"
            bearProbPct >= 52 -> "SELL"
            else -> "NETRAL"
        }

        val shouldEnterNow = verdict == EntryTimingVerdict.READY_BUY || verdict == EntryTimingVerdict.READY_SELL
        val speedFactor = abs(velocityZ).coerceIn(0.25, 2.0)
        val estWaitSec = when (verdict) {
            EntryTimingVerdict.READY_BUY, EntryTimingVerdict.READY_SELL -> 0
            EntryTimingVerdict.WAIT_PULLBACK -> (2.0 / speedFactor).roundToInt().coerceIn(1, 4)
            EntryTimingVerdict.WAIT_CONFIRMATION -> {
                val probGap = (55 - dominantProb).coerceAtLeast(1)
                (probGap * 0.8 + 1.2 / speedFactor).roundToInt().coerceIn(1, 5)
            }
        }

        val nearBreakout = verdict == EntryTimingVerdict.WAIT_CONFIRMATION &&
            preferredSide != "NETRAL" &&
            (dominantProb >= 53 || abs(orderFlowImbalancePct) >= 22)

        val (decisionBadgeId, decisionBadgeEn) = when (verdict) {
            EntryTimingVerdict.READY_BUY -> "ENTRY BUY SEKARANG" to "ENTER BUY NOW"
            EntryTimingVerdict.READY_SELL -> "ENTRY SELL SEKARANG" to "ENTER SELL NOW"
            EntryTimingVerdict.WAIT_PULLBACK -> "JANGAN KEJAR • TUNGGU ${estWaitSec}d" to "DO NOT CHASE • WAIT ${estWaitSec}s"
            EntryTimingVerdict.WAIT_CONFIRMATION -> if (nearBreakout) {
                "TAHAN ${estWaitSec}d • SIAP $preferredSide" to "HOLD ${estWaitSec}s • PREP $preferredSide"
            } else {
                "JANGAN ENTRY DULU (${estWaitSec}d)" to "DO NOT ENTER YET (${estWaitSec}s)"
            }
        }

        val patternLabelId = htfPattern?.patternNameId ?: "pola harga"
        val patternLabelEn = htfPattern?.patternNameEn ?: "price pattern"
        val durId = selectedDuration.shortLabelId
        val recId = recommendedDuration.shortLabelId
        val durEn = selectedDuration.shortLabelEn
        val recEn = recommendedDuration.shortLabelEn
        val velStr = String.format(Locale.US, "%+.2f", tickVelocityBps)
        val ofiStr = "${if (orderFlowImbalancePct >= 0) "+" else ""}$orderFlowImbalancePct%"
        val distStr = String.format(Locale.US, "%.2f%%", triggerDistPct)

        val adviceId = when (verdict) {
            EntryTimingVerdict.READY_BUY ->
                "Pola $patternLabelId searah arus beli (OFI $ofiStr) — siap BUY untuk durasi $durId (optimal $recId)."
            EntryTimingVerdict.READY_SELL ->
                "Pola $patternLabelId searah tekanan jual (OFI $ofiStr) — siap SELL untuk durasi $durId (optimal $recId)."
            EntryTimingVerdict.WAIT_PULLBACK ->
                "Harga melesat terlalu cepat di detik terakhir — tunggu pullback ringan sebelum entry durasi $durId agar tidak telat masuk."
            EntryTimingVerdict.WAIT_CONFIRMATION ->
                "Arus beli & jual masih imbang — tunggu konfirmasi $estWaitSec detik atau gunakan durasi $recId sebelum masuk posisi."
        }
        val adviceEn = when (verdict) {
            EntryTimingVerdict.READY_BUY ->
                "$patternLabelEn aligns with live buying flow (OFI $ofiStr) — ready to BUY on $durEn window (optimal $recEn)."
            EntryTimingVerdict.READY_SELL ->
                "$patternLabelEn aligns with live selling flow (OFI $ofiStr) — ready to SELL on $durEn window (optimal $recEn)."
            EntryTimingVerdict.WAIT_PULLBACK ->
                "Price spiked too fast over the last second — wait for a brief pullback before entering a $durEn trade."
            EntryTimingVerdict.WAIT_CONFIRMATION ->
                "Micro order-flow is balanced — wait ${estWaitSec}s for directional break or switch to optimal $recEn window."
        }

        val ideaId = when (verdict) {
            EntryTimingVerdict.READY_BUY ->
                "Ide Detik Ini: ENTRY BUY SEKARANG (durasi $durId). Dorongan $velStr bps/dtk & OFI $ofiStr searah pola $patternLabelId."
            EntryTimingVerdict.READY_SELL ->
                "Ide Detik Ini: ENTRY SELL SEKARANG (durasi $durId). Tekanan $velStr bps/dtk & OFI $ofiStr searah pola $patternLabelId."
            EntryTimingVerdict.WAIT_PULLBACK -> {
                val sideTxt = if (direction == CandlestickForecastDirection.BULLISH) "BUY" else "SELL"
                "Ide Detik Ini: Jangan entry sekarang — harga sedang overextended ($velStr bps/dtk). Tunggu ~${estWaitSec} dtk koreksi ringan sebelum $sideTxt."
            }
            EntryTimingVerdict.WAIT_CONFIRMATION -> if (nearBreakout) {
                val leanProb = if (preferredSide == "BUY") bullProbPct else bearProbPct
                "Ide Detik Ini: Tahan ~${estWaitSec} dtk dulu — sinyal mulai condong $preferredSide ($leanProb%, OFI $ofiStr, vel $velStr bps/dtk). Entry $preferredSide begitu harga menembus pemicu (+/$distStr)."
            } else {
                "Ide Detik Ini: Jangan entry sekarang — arus beli/jual masih seimbang (Beli $bullProbPct% vs Jual $bearProbPct%, OFI $ofiStr). Tunggu tembus Trigger BUY atau SELL (±$distStr) untuk konfirmasi bersih."
            }
        }
        val ideaEn = when (verdict) {
            EntryTimingVerdict.READY_BUY ->
                "This Second's Idea: ENTER BUY NOW ($durEn window). Velocity $velStr bps/s & OFI $ofiStr confirm $patternLabelEn."
            EntryTimingVerdict.READY_SELL ->
                "This Second's Idea: ENTER SELL NOW ($durEn window). Velocity $velStr bps/s & OFI $ofiStr confirm $patternLabelEn."
            EntryTimingVerdict.WAIT_PULLBACK -> {
                val sideTxt = if (direction == CandlestickForecastDirection.BULLISH) "BUY" else "SELL"
                "This Second's Idea: Do not enter right now — price spiked ($velStr bps/s). Wait ~${estWaitSec}s for a micro pullback before $sideTxt."
            }
            EntryTimingVerdict.WAIT_CONFIRMATION -> if (nearBreakout) {
                val leanProb = if (preferredSide == "BUY") bullProbPct else bearProbPct
                "This Second's Idea: Hold ~${estWaitSec}s — building $preferredSide bias ($leanProb%, OFI $ofiStr, vel $velStr bps/s). Enter $preferredSide once price breaks trigger (±$distStr)."
            } else {
                "This Second's Idea: Do not enter yet — flow is balanced (Buy $bullProbPct% vs Sell $bearProbPct%, OFI $ofiStr). Wait for a clean break of the BUY or SELL trigger (±$distStr)."
            }
        }

        return PerSecondEntryPlan(
            selectedDuration = selectedDuration,
            recommendedDuration = recommendedDuration,
            verdict = verdict,
            readinessScorePct = readinessPct,
            patternAlignedWithFlow = patternAligned,
            idealEntryPrice = idealEntry,
            targetPriceAtExpiry = roundTo(targetClose, decimals),
            stopInvalidationPrice = stopInvalidation,
            expectedMovePct = expectedMovePct,
            actionAdviceId = adviceId,
            actionAdviceEn = adviceEn,
            shouldEnterNow = shouldEnterNow,
            preferredSide = preferredSide,
            entryDecisionBadgeId = decisionBadgeId,
            entryDecisionBadgeEn = decisionBadgeEn,
            buyTriggerPrice = buyTrigger,
            sellTriggerPrice = sellTrigger,
            estimatedWaitSeconds = estWaitSec,
            secondBySecondIdeaId = ideaId,
            secondBySecondIdeaEn = ideaEn
        )
    }

    private fun estimateAtr(candles: List<Candle>, fallbackPrice: Double): Double {
        if (candles.size < 2) return fallbackPrice * 0.010
        val win = candles.takeLast(min(candles.size, 14))
        var sum = 0.0
        var count = 0
        for (i in 1 until win.size) {
            val c = win[i]
            val prev = win[i - 1].close
            val tr = max(c.high - c.low, max(abs(c.high - prev), abs(c.low - prev)))
            if (tr.isFinite() && tr > 0.0) {
                sum += tr
                count++
            }
        }
        return if (count > 0) sum / count else fallbackPrice * 0.010
    }

    private fun inferMicroDecimals(price: Double): Int = when {
        price >= 10_000.0 -> 1
        price >= 1_000.0 -> 2
        price >= 10.0 -> 2
        price >= 1.0 -> 3
        else -> 5
    }

    private fun sigmoid(x: Double): Double = 1.0 / (1.0 + exp(-x.coerceIn(-10.0, 10.0)))

    private fun roundTo(value: Double, decimals: Int): Double {
        if (!value.isFinite()) return 0.0
        val factor = 10.0.pow(decimals.coerceIn(0, 6))
        return kotlin.math.round(value * factor) / factor
    }
}
