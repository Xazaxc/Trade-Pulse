package com.example.domain.candlestick

import com.example.data.MarketHeadline
import com.example.data.NewsSentiment
import com.example.domain.AdaptiveMlLearningEngine
import com.example.domain.Candle
import com.example.domain.CandlestickForecastDirection
import com.example.domain.CandlestickForwardForecast
import com.example.domain.PretrainedLocalLmEngine
import com.example.util.AppLanguage
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

enum class LiveSessionMode(val labelId: String, val labelEn: String) {
    MARKET_OPEN_LIVE("Pasar Buka · Live", "Market Open · Live"),
    EXTENDED_HOURS("Sesi Ekstensi · Live", "Extended Hours · Live"),
    MARKET_CLOSED_NEXT_OPEN("Pasar Tutup · Proyeksi Open", "Market Closed · Next Open")
}

enum class CalibrationReadinessTier(val labelId: String, val labelEn: String) {
    HIGH_CONFLUENCE("Terkalibrasi Kuat", "Strong Calibration"),
    MODERATE_CALIBRATED("Kalibrasi Sedang", "Moderate Calibration"),
    CAUTIOUS_UNCERTAIN("Hati-Hati · Diredam", "Cautious · Dampened")
}

data class LiveCandleShapeSummary(
    val isBullishNow: Boolean,
    val bodyPctOfRange: Int,
    val upperWickPct: Int,
    val lowerWickPct: Int,
    val intraBarMomentumPct: Double,
    val shapeLabelId: String,
    val shapeLabelEn: String
)

data class LiveCandlestickCalibrationReport(
    val calibratedForecast: CandlestickForwardForecast,
    val liveSyncedCandles: List<Candle>,
    val liveCandleShape: LiveCandleShapeSummary,
    val sessionMode: LiveSessionMode,
    val calibrationQualityPct: Int,
    val modelAgreementPct: Int,
    val calibrationErrorPct: Double,
    val temperatureScale: Double,
    val mlLmAdjustmentPts: Double,
    val onlineConformalScale: Double,
    val calibrationTicksTracked: Int,
    val readinessTier: CalibrationReadinessTier,
    val calibrationNoteId: String,
    val calibrationNoteEn: String,
    val decisionGuardNoteId: String,
    val decisionGuardNoteEn: String,
    val lastCalibratedEpochMs: Long
)

/**
 * Continuous Real-Time Candlestick Calibration & Hybrid Algo + ML/LM Fusion Engine.
 *
 * Bridges live tick-by-tick candlestick morphology (both when market is OPEN and CLOSED) with:
 *   1. 6-Stage Closed-Loop Pipeline (HMM, Walk-Forward Platt Calibration, UCB1 Bandit, ADWIN Drift, Trap Memory)
 *   2. 6-Model Time-Series & Sequence Ensemble (ARIMA, Prophet, Linear/Poly Regression, LSTM, Transformer)
 *   3. Adaptive Online ML Calibration (empirical Brier/FP damping + live residual conformal scaling)
 *   4. Pre-Trained Local LM + Live News Sentiment Context
 *
 * Strictly enforces anti-overconfidence temperature scaling (probabilities bounded 18%..82%)
 * so users never receive reckless 100% certainty claims and always see live Confirm/Invalidation guards.
 * Does NOT mutate Track-1 canonical TechnicalEngine scores.
 */
object LiveCandlestickCalibrationEngine {

    private data class SymbolOnlineTracker(
        var lastAnchorClose: Double = 0.0,
        var lastPredictedStep1Close: Double = 0.0,
        var lastPredictedBullProb: Double = 0.5,
        var lastMlFeatures: DoubleArray? = null,
        var ewmaBrier: Double = 0.22,
        var ewmaNormalizedResidual: Double = 1.0,
        var hitCount: Int = 0,
        var totalChecks: Int = 0,
        var lastUpdatedMs: Long = 0L
    )

    private val onlineTrackers = ConcurrentHashMap<String, SymbolOnlineTracker>()

    fun clearOnlineMemoryForTests() {
        onlineTrackers.clear()
    }

    /**
     * Synchronizes the trailing candle with the exact live tick price while enforcing strict
     * OHLC invariants (`low <= min(open, close) <= max(open, close) <= high`).
     */
    fun syncCandlesWithLivePrice(
        candles: List<Candle>,
        livePrice: Double?
    ): List<Candle> {
        if (candles.isEmpty()) return emptyList()
        val p = livePrice?.takeIf { it.isFinite() && it > 0.0 } ?: return candles
        val last = candles.last()
        val open = last.open.takeIf { it.isFinite() && it > 0.0 } ?: p
        val safeLastHigh = last.high.takeIf { it.isFinite() && it > 0.0 } ?: p
        val safeLastLow = last.low.takeIf { it.isFinite() && it > 0.0 } ?: p
        val high = max(max(safeLastHigh, open), p)
        val low = min(min(safeLastLow, open), p).coerceAtLeast(1e-6)
        if (abs(last.close - p) <= max(p, 1e-6) * 1e-9 && last.high == high && last.low == low) {
            return candles
        }
        val patched = last.copy(
            open = open,
            high = high,
            low = low,
            close = p
        )
        return candles.dropLast(1) + patched
    }

    /**
     * Classifies the currently forming live candle's morphology directly from its live OHLC.
     */
    fun classifyLiveCandleShape(candle: Candle): LiveCandleShapeSummary {
        val range = max(candle.high - candle.low, candle.close * 5e-4)
        val body = abs(candle.close - candle.open)
        val upperWick = max(0.0, candle.high - max(candle.open, candle.close))
        val lowerWick = max(0.0, min(candle.open, candle.close) - candle.low)
        val bodyPct = ((body / range) * 100.0).roundToInt().coerceIn(0, 100)
        val upperPct = ((upperWick / range) * 100.0).roundToInt().coerceIn(0, 100)
        val lowerPct = ((lowerWick / range) * 100.0).roundToInt().coerceIn(0, 100)
        val isBull = candle.close >= candle.open
        val momPct = if (candle.open > 1e-8) ((candle.close - candle.open) / candle.open) * 100.0 else 0.0

        val (labelId, labelEn) = when {
            bodyPct <= 14 && lowerPct >= 52 ->
                "Dragonfly Doji · Serapan Bawah" to "Dragonfly Doji · Lower Absorption"
            bodyPct <= 14 && upperPct >= 52 ->
                "Gravestone Doji · Tekanan Atas" to "Gravestone Doji · Upper Rejection"
            bodyPct <= 14 ->
                "Doji Seimbang · Menunggu Arah" to "Balanced Doji · Awaiting Break"
            lowerPct >= 45 && upperPct <= 20 ->
                if (isBull) "Hammer Hijau · Pantulan Beli" to "Bullish Hammer · Dip Buying"
                else "Ekor Bawah Panjang · Uji Support" to "Long Lower Wick · Support Test"
            upperPct >= 45 && lowerPct <= 20 ->
                if (!isBull) "Shooting Star · Penolakan Atas" to "Shooting Star · Upper Rejection"
                else "Ekor Atas Panjang · Tekanan Jual" to "Long Upper Wick · Supply Pressure"
            bodyPct >= 74 ->
                if (isBull) "Marubozu Hijau · Dorongan Beli Kuat" to "Bullish Marubozu · Strong Buying"
                else "Marubozu Merah · Tekanan Jual Kuat" to "Bearish Marubozu · Strong Selling"
            isBull ->
                "Candle Naik · Pembeli Dominan" to "Bullish Bar · Buyers Active"
            else ->
                "Candle Turun · Penjual Dominan" to "Bearish Bar · Sellers Active"
        }

        return LiveCandleShapeSummary(
            isBullishNow = isBull,
            bodyPctOfRange = bodyPct,
            upperWickPct = upperPct,
            lowerWickPct = lowerPct,
            intraBarMomentumPct = momPct,
            shapeLabelId = labelId,
            shapeLabelEn = labelEn
        )
    }

    /**
     * Produces a continuously recalibrated live candlestick projection combining:
     *   - Exact live tick candle morphology (open market live ticks OR closed market next-open gap model)
     *   - 6-Stage Closed-Loop Quantitative Pipeline (HMM + Walk-Forward + Bandit + ADWIN + Trap Memory)
     *   - 6-Model Time-Series & Sequence Ensemble (ARIMA, Prophet, Linear/Poly, LSTM, Transformer)
     *   - Adaptive Online ML + Pre-Trained Local LM + Live News Sentiment
     *   - Anti-Overconfidence Temperature Scaling & Conformal Error Cone Adjustment
     */
    fun calibrateLiveProjection(
        symbol: String,
        rawCandles: List<Candle>,
        baseForecast: CandlestickForwardForecast,
        livePrice: Double?,
        sessionMode: LiveSessionMode,
        language: AppLanguage,
        assetNews: List<MarketHeadline> = emptyList(),
        nowMillis: Long = System.currentTimeMillis(),
        recordOnlineTelemetry: Boolean = true
    ): LiveCandlestickCalibrationReport {
        val isId = language == AppLanguage.ID
        val syncedCandles = syncCandlesWithLivePrice(rawCandles, livePrice)
        val liveBar = syncedCandles.lastOrNull() ?: Candle(
            timestampMillis = nowMillis,
            label = "Live",
            open = livePrice ?: 100.0,
            high = livePrice ?: 100.0,
            low = livePrice ?: 100.0,
            close = livePrice ?: 100.0,
            volume = 1L
        )
        val liveShape = classifyLiveCandleShape(liveBar)
        val isMarketLive = sessionMode != LiveSessionMode.MARKET_CLOSED_NEXT_OPEN

        // Estimate local ATR from synced candles
        val atr14 = estimateAtr(syncedCandles, liveBar.close)
        val safeAtr = max(atr14, liveBar.close * 0.005)

        // 1. Update rolling online self-calibration residual when live price moves meaningfully
        val trackerKey = symbol.uppercase(Locale.US)
        val tracker = onlineTrackers.getOrPut(trackerKey) { SymbolOnlineTracker() }
        var verifiedFeedbackPayload: Triple<DoubleArray, Double, Double>? = null
        var elevatedSurpriseScore = 0.0
        val (snapChecks, snapEwmaBrier, snapEwmaResidual) = synchronized(tracker) {
            if (recordOnlineTelemetry && isMarketLive && tracker.lastAnchorClose > 0.0 && tracker.lastPredictedStep1Close > 0.0) {
                val deltaFromAnchor = liveBar.close - tracker.lastAnchorClose
                val minCheckMove = max(safeAtr * 0.06, tracker.lastAnchorClose * 0.0005)
                if (abs(deltaFromAnchor) >= minCheckMove) {
                    val realizedUp = if (deltaFromAnchor > 0.0) 1.0 else 0.0
                    val prevProb = tracker.lastPredictedBullProb.coerceIn(0.18, 0.82)
                    val brier = (prevProb - realizedUp).pow(2)
                    val predictedHit = (prevProb >= 0.5 && realizedUp == 1.0) || (prevProb < 0.5 && realizedUp == 0.0)
                    val normResidual = (abs(liveBar.close - tracker.lastPredictedStep1Close) / safeAtr).coerceIn(0.25, 2.6)
                    tracker.ewmaBrier = (0.82 * tracker.ewmaBrier + 0.18 * brier).coerceIn(0.08, 0.42)
                    tracker.ewmaNormalizedResidual = (0.80 * tracker.ewmaNormalizedResidual + 0.20 * normResidual).coerceIn(0.65, 1.85)
                    tracker.totalChecks += 1
                    if (predictedHit) tracker.hitCount += 1
                    tracker.lastUpdatedMs = nowMillis
                    tracker.lastMlFeatures?.let { prevFeats ->
                        verifiedFeedbackPayload = Triple(prevFeats.copyOf(), prevProb, realizedUp)
                    }
                    if (brier >= 0.26 || normResidual >= 1.35) {
                        elevatedSurpriseScore = (brier + 0.25 * normResidual).coerceAtMost(2.5)
                    }
                }
            }
            Triple(tracker.totalChecks, tracker.ewmaBrier, tracker.ewmaNormalizedResidual)
        }
        // Closed-loop self-learning: feed verified live candlestick outcomes back into online SGD & priority scout
        verifiedFeedbackPayload?.let { (prevFeats, prevProb, realizedUp) ->
            AdaptiveMlLearningEngine.recordVerifiedLiveCandlestickOutcome(
                symbol = trackerKey,
                features = prevFeats,
                predictedProb = prevProb,
                realizedUp = realizedUp,
                nowMillis = nowMillis
            )
        }
        if (elevatedSurpriseScore > 0.0) {
            val estVolPct = ((safeAtr / liveBar.close.coerceAtLeast(1e-6)) * 15.87 * 100.0).coerceIn(8.0, 95.0)
            com.example.domain.AutonomousLearningBrainEngine.recordObservedAssetPriority(
                symbol = trackerKey,
                surpriseScore = elevatedSurpriseScore,
                volatilityPct = estVolPct,
                userEngaged = false,
                nowMillis = nowMillis
            )
        }

        // 2. Live intra-bar microstructure signal (CLV + momentum + wick asymmetry)
        val liveRange = max(liveBar.high - liveBar.low, safeAtr * 0.15)
        val liveClv = ((2.0 * liveBar.close - liveBar.high - liveBar.low) / liveRange).coerceIn(-1.0, 1.0)
        val wickAsym = ((liveShape.lowerWickPct - liveShape.upperWickPct) / 100.0).coerceIn(-1.0, 1.0)
        val bodyVel = ((liveBar.close - liveBar.open) / safeAtr).coerceIn(-1.6, 1.6)
        val microWeight = when (sessionMode) {
            LiveSessionMode.MARKET_OPEN_LIVE -> 1.0
            LiveSessionMode.EXTENDED_HOURS -> 0.72
            LiveSessionMode.MARKET_CLOSED_NEXT_OPEN -> 0.48
        }
        val liveMicroLogit = (0.46 * liveClv + 0.34 * bodyVel + 0.24 * wickAsym) * microWeight
        val liveMicroProb = sigmoid(liveMicroLogit).coerceIn(0.20, 0.80)

        // 3. Collect all model votes: Walk-Forward/HMM + 6-Model TS Ensemble + Adaptive ML + Pre-Trained LM/News
        val wfProb = ((baseForecast.walkForwardStats?.calibratedBullProbabilityPct
            ?: baseForecast.bullishProbabilityPct) / 100.0).coerceIn(0.15, 0.85)
        val ts = baseForecast.timeSeriesEnsemble
        val tsProb = (ts?.ensembleBullProb ?: wfProb).coerceIn(0.15, 0.85)

        val hmmProb = baseForecast.hmmRegime?.let { h ->
            (0.50 + (h.bullishPosterior - h.bearishPosterior) * 0.38).coerceIn(0.18, 0.82)
        } ?: wfProb

        // Adaptive Online ML + Classical ML Ensemble (RF/XGB) + Pre-Trained LM + News bounded calibration adjustment
        val mlSnap = AdaptiveMlLearningEngine.getCalibrationSnapshot()
        val pretrainedReady = PretrainedLocalLmEngine.isLoaded()
        val newsSentiment = computeNewsPolarity(assetNews)
        val mlReliabilityFactor = when {
            mlSnap.falsePositiveRatePct >= 34 -> 0.55
            mlSnap.falsePositiveRatePct >= 26 -> 0.78
            else -> 1.0
        }
        val prevClose = syncedCandles.getOrNull(syncedCandles.size - 2)?.close
            ?.takeIf { it.isFinite() && it > 0.0 }
            ?: liveBar.open.coerceAtLeast(1e-6)
        val liveVelPct = (((liveBar.close - prevClose) / prevClose) * 100.0).coerceIn(-6.0, 6.0)
        val recentCloses = syncedCandles.takeLast(min(20, syncedCandles.size)).map { it.close }.filter { it > 0.0 }
        val meanClose = recentCloses.takeIf { it.isNotEmpty() }?.average() ?: liveBar.close
        val liveOuZ = ((liveBar.close - meanClose) / safeAtr).coerceIn(-2.5, 2.5)
        val liveAnnVol = ((safeAtr / liveBar.close.coerceAtLeast(1e-6)) * 15.87 * 100.0).coerceIn(8.0, 95.0)
        val liveHurst = when (baseForecast.hmmRegime?.regime) {
            HmmMarketRegime.BULLISH_TRENDING, HmmMarketRegime.BEARISH_TRENDING -> 0.62
            HmmMarketRegime.SIDEWAYS -> 0.42
            else -> 0.50
        }
        val liveMlFeatures = AdaptiveMlLearningEngine.buildMarketFeatureVector(
            kalmanVelPct = liveVelPct,
            hurstH = liveHurst,
            ouZScore = liveOuZ,
            smartMoneyFlow = liveClv,
            vpinToxicity = if (baseForecast.hmmRegime?.regime == HmmMarketRegime.HIGH_VOLATILITY) 0.62 else 0.34,
            nlpPolarity = newsSentiment,
            hawkesIntensity = if (assetNews.isNotEmpty()) 0.60 else 0.25,
            rsi14 = (50.0 + bodyVel * 14.0).coerceIn(18.0, 82.0),
            garchAnnVolPct = liveAnnVol
        )
        val onlineMlProb = AdaptiveMlLearningEngine.predictMarketBullishProb(liveMlFeatures)
        val ensembleMl = com.example.domain.ClassicalMlEnsemble.evaluate(
            features = liveMlFeatures,
            snapshot = null,
            useCanonicalWeights = false,
            candles = syncedCandles
        )
        val realMlCenterEdge = ((0.50 * onlineMlProb + 0.50 * (ensembleMl.blendedProbPct / 100.0)) - 0.50)
            .coerceIn(-0.40, 0.40)
        val mlSignalNudge = ((realMlCenterEdge * 0.11 + liveClv * 0.025 + newsSentiment * 0.035) * mlReliabilityFactor)
            .coerceIn(-0.055, 0.055)
        val lmAnchorNudge = if (pretrainedReady && abs(newsSentiment) > 0.05) {
            (newsSentiment * 0.025).coerceIn(-0.03, 0.03)
        } else 0.0
        val mlLmTotalShift = (mlSignalNudge + lmAnchorNudge).coerceIn(-0.06, 0.06)
        val mlLmProb = (0.50 + (wfProb - 0.50) * 0.55 + mlLmTotalShift * 2.0).coerceIn(0.20, 0.80)

        // Weighted log-odds fusion across all layers
        val rawFusedProb = (
            0.40 * wfProb +
                0.22 * tsProb +
                0.15 * hmmProb +
                0.14 * liveMicroProb +
                0.09 * mlLmProb
            ).coerceIn(0.15, 0.85)

        // 4. Compute Model Agreement % across individual sub-models
        val modelVotes = buildList {
            add(wfProb)
            add(hmmProb)
            add(liveMicroProb)
            add(mlLmProb)
            if (ts != null) {
                add(ts.arimaBullProbPct / 100.0)
                add(ts.prophetBullProbPct / 100.0)
                add(ts.regressionBullProbPct / 100.0)
                add(ts.lstmBullProbPct / 100.0)
                add(ts.transformerBullProbPct / 100.0)
            }
        }
        val meanVote = modelVotes.average()
        val voteStd = sqrt(modelVotes.map { (it - meanVote).pow(2) }.average())
        val sameSideRatio = modelVotes.count { (it >= 0.5) == (rawFusedProb >= 0.5) }.toDouble() / modelVotes.size
        val modelAgreementPct = ((0.55 * sameSideRatio + 0.45 * (1.0 - (voteStd / 0.24).coerceIn(0.0, 1.0))) * 100.0)
            .roundToInt()
            .coerceIn(25, 96)

        // 5. Anti-Overconfidence Temperature Scaling (never 100% trust — dynamically dampens under risk!)
        val wfBrier = baseForecast.walkForwardStats?.brierScore ?: 0.23
        val combinedBrier = if (snapChecks >= 3) {
            0.60 * wfBrier + 0.40 * snapEwmaBrier
        } else {
            wfBrier
        }
        val driftActive = baseForecast.driftReport?.isDriftDetected == true
        val trapActive = baseForecast.trapAlert?.isTrapWarning == true
        val highVolHmm = baseForecast.hmmRegime?.regime == HmmMarketRegime.HIGH_VOLATILITY

        var temp = 1.08 // Permanent humility baseline: never overconfident
        if (driftActive) temp += 0.38
        if (trapActive) temp += 0.34
        if (!isMarketLive) temp += 0.24 // Overnight / closed-session gap risk
        if (highVolHmm) temp += 0.16
        if (modelAgreementPct < 65) temp += 0.24
        if (combinedBrier > 0.24) temp += ((combinedBrier - 0.24) * 2.2).coerceIn(0.0, 0.35)
        if (mlSnap.falsePositiveRatePct >= 28) temp += 0.18
        val temperatureScale = temp.coerceIn(1.08, 2.35)

        val fusedLogit = logit(rawFusedProb)
        val tempCalibratedProb = sigmoid(fusedLogit / temperatureScale).coerceIn(0.18, 0.82)
        val finalBullPct = (tempCalibratedProb * 100.0).roundToInt().coerceIn(18, 82)
        val finalBearPct = 100 - finalBullPct

        val finalDirection = when {
            finalBullPct >= 56 -> CandlestickForecastDirection.BULLISH
            finalBearPct >= 56 -> CandlestickForecastDirection.BEARISH
            else -> CandlestickForecastDirection.CONSOLIDATION
        }

        // 6. Re-project 1..5 Ghost Candles directly anchored on LIVE synced candles + calibrated prob + conformal cone
        val conformalScale = (
            snapEwmaResidual *
                (if (!isMarketLive) 1.18 else 1.0) *
                (if (driftActive || trapActive) 1.16 else 1.0)
            ).coerceIn(0.88, 1.65)

        val decimals = inferDecimals(liveBar.close)
        val horizon = baseForecast.ghostCandles.size.coerceIn(3, 5)
        val refreshedTs = if (syncedCandles.size >= 8) {
            TimeSeriesForecastEnsemble.forecast(
                candles = syncedCandles,
                atr14 = safeAtr,
                horizon = horizon,
                language = language
            )
        } else ts

        val livePatternSnap = if (syncedCandles.isNotEmpty()) {
            CandlestickPatternAndGhostEngine.extractPatternAt(syncedCandles, syncedCandles.lastIndex)
        } else null
        val rawGhosts = CandlestickPatternAndGhostEngine.projectGhostCandles(
            candles = syncedCandles,
            atr14 = safeAtr,
            calibratedBullProb = tempCalibratedProb,
            hmmRegime = baseForecast.hmmRegime?.regime ?: HmmMarketRegime.SIDEWAYS,
            horizon = horizon,
            tsEnsemble = refreshedTs,
            activePattern = livePatternSnap
        )

        val calibratedGhosts = rawGhosts.map { g ->
            val coneTopSpread = max(0.0, g.upperBound - g.close) * conformalScale
            val coneBotSpread = max(0.0, g.close - g.lowerBound) * conformalScale
            val scaledUpper = max(g.high, g.close + coneTopSpread)
            val scaledLower = max(1e-6, min(g.low, g.close - coneBotSpread))
            val dampStepProb = (50.0 + (g.bullProbabilityPct - 50.0) / sqrt(temperatureScale))
                .roundToInt()
                .coerceIn(18, 82)

            val rOpen = roundTo(g.open, decimals)
            var rClose = roundTo(g.close, decimals)
            val minTick = 10.0.pow(-decimals.coerceIn(0, 6))
            if (dampStepProb > 50 && rClose < rOpen) {
                rClose = roundTo(rOpen + minTick, decimals)
            } else if (dampStepProb < 50 && rClose > rOpen) {
                rClose = roundTo(max(1e-6, rOpen - minTick), decimals)
            }
            val bodyHi = max(rOpen, rClose)
            val bodyLo = min(rOpen, rClose)
            val rHigh = max(roundTo(g.high, decimals), bodyHi)
            val rLow = max(1e-6, min(roundTo(g.low, decimals), bodyLo))
            val rUpper = max(roundTo(scaledUpper, decimals), rHigh)
            val rLower = max(1e-6, min(roundTo(scaledLower, decimals), rLow))

            // Keep bullProbabilityPct 100% consistent with final rounded candle polarity
            val finalStepProb = when {
                rClose > rOpen -> dampStepProb.coerceAtLeast(51)
                rClose < rOpen -> dampStepProb.coerceAtMost(49)
                else -> 50
            }

            g.copy(
                open = rOpen,
                high = rHigh,
                low = rLow,
                close = rClose,
                upperBound = rUpper,
                lowerBound = rLower,
                bullProbabilityPct = finalStepProb
            )
        }

        // Save latest prediction anchor + causal feature vector into online tracker for subsequent live verification
        if (recordOnlineTelemetry && isMarketLive && calibratedGhosts.isNotEmpty()) {
            synchronized(tracker) {
                tracker.lastAnchorClose = liveBar.close
                tracker.lastPredictedStep1Close = calibratedGhosts.first().close
                tracker.lastPredictedBullProb = tempCalibratedProb
                tracker.lastMlFeatures = liveMlFeatures.copyOf()
                if (tracker.lastUpdatedMs == 0L) tracker.lastUpdatedMs = nowMillis
            }
        }

        // 7. Re-anchor Confirm / Invalidation / 1-3 bar band around live price
        val prevBar = syncedCandles.getOrNull(syncedCandles.size - 2) ?: liveBar
        val confirmPrice: Double
        val invalidationPrice: Double
        val projLow: Double
        val projHigh: Double
        when (finalDirection) {
            CandlestickForecastDirection.BULLISH -> {
                confirmPrice = max(liveBar.high, prevBar.high)
                invalidationPrice = max(1e-6, min(liveBar.low, liveBar.close - 1.15 * safeAtr))
                projLow = calibratedGhosts.take(3).minOfOrNull { it.low } ?: (liveBar.close + 0.3 * safeAtr)
                projHigh = calibratedGhosts.take(3).maxOfOrNull { it.high } ?: (liveBar.close + 1.4 * safeAtr)
            }
            CandlestickForecastDirection.BEARISH -> {
                confirmPrice = max(1e-6, min(liveBar.low, prevBar.low))
                invalidationPrice = max(liveBar.high, liveBar.close + 1.15 * safeAtr)
                projLow = calibratedGhosts.take(3).minOfOrNull { it.low } ?: max(1e-6, liveBar.close - 1.4 * safeAtr)
                projHigh = calibratedGhosts.take(3).maxOfOrNull { it.high } ?: max(projLow, liveBar.close - 0.3 * safeAtr)
            }
            CandlestickForecastDirection.CONSOLIDATION -> {
                confirmPrice = max(liveBar.high, liveBar.close + 0.45 * safeAtr)
                invalidationPrice = max(1e-6, min(liveBar.low, liveBar.close - 0.45 * safeAtr))
                projLow = calibratedGhosts.take(3).minOfOrNull { it.low } ?: max(1e-6, liveBar.close - 0.65 * safeAtr)
                projHigh = calibratedGhosts.take(3).maxOfOrNull { it.high } ?: (liveBar.close + 0.65 * safeAtr)
            }
        }

        // 8. Calibration Quality & Readiness Tier
        val calibrationErrorPct = (sqrt(combinedBrier.coerceIn(0.04, 0.45)) * 100.0 * 0.42).coerceIn(3.5, 29.0)
        val brierQuality = ((0.35 - combinedBrier) / 0.25).coerceIn(0.0, 1.0)
        val rawQuality = (
            0.42 * (modelAgreementPct / 100.0) +
                0.38 * brierQuality +
                0.20 * (if (driftActive || trapActive) 0.30 else if (isMarketLive) 0.92 else 0.72)
            ) * 100.0
        val calibrationQualityPct = rawQuality.roundToInt().coerceIn(36, 91)

        val readinessTier = when {
            driftActive || trapActive || calibrationQualityPct < 56 || modelAgreementPct < 58 ->
                CalibrationReadinessTier.CAUTIOUS_UNCERTAIN
            calibrationQualityPct >= 74 && modelAgreementPct >= 72 && isMarketLive ->
                CalibrationReadinessTier.HIGH_CONFLUENCE
            else ->
                CalibrationReadinessTier.MODERATE_CALIBRATED
        }

        val scenarioHeadline = when (finalDirection) {
            CandlestickForecastDirection.BULLISH -> if (isId) {
                if (isMarketLive) "Proyeksi Live: Candle Cenderung Naik ($finalBullPct%)"
                else "Proyeksi Pembukaan Berikutnya: Cenderung Naik ($finalBullPct%)"
            } else {
                if (isMarketLive) "Live Projection: Bullish Candles Favored ($finalBullPct%)"
                else "Next-Open Projection: Bullish Bias ($finalBullPct%)"
            }
            CandlestickForecastDirection.BEARISH -> if (isId) {
                if (isMarketLive) "Proyeksi Live: Waspada Candle Turun ($finalBearPct%)"
                else "Proyeksi Pembukaan Berikutnya: Cenderung Turun ($finalBearPct%)"
            } else {
                if (isMarketLive) "Live Projection: Bearish Candles Warning ($finalBearPct%)"
                else "Next-Open Projection: Bearish Risk ($finalBearPct%)"
            }
            CandlestickForecastDirection.CONSOLIDATION -> if (isId) {
                "Proyeksi Seimbang · Tunggu Breakout ($finalBullPct% / $finalBearPct%)"
            } else {
                "Balanced Projection · Awaiting Breakout ($finalBullPct% / $finalBearPct%)"
            }
        }

        val calibNoteId = buildString {
            append("Kalibrasi otomatis menggabungkan HMM, Walk-Forward, ARIMA/Prophet/LSTM/Transformer, dan model pembelajar adaptif ")
            append("(kesepakatan $modelAgreementPct%, redaman suhu ${String.format(Locale.US, "%.2fx", temperatureScale)}). ")
            if (!isMarketLive) {
                append("Karena bursa sedang tutup, kerucut ketidakpastian diperlebar untuk mengantisipasi gap pembukaan sesi berikutnya.")
            } else if (driftActive || trapActive) {
                append("Terdeteksi pergeseran pola/risiko jebakan sehingga probabilitas otomatis diredam mendekati 50%.")
            } else {
                append("Setiap perubahan tick live langsung mengkalibrasi ulang bentuk body, ekor, dan rentang candle +1 s/d +$horizon.")
            }
        }
        val calibNoteEn = buildString {
            append("Auto-calibration fuses HMM, Walk-Forward, ARIMA/Prophet/LSTM/Transformer, and adaptive learning ")
            append("($modelAgreementPct% agreement, ${String.format(Locale.US, "%.2fx", temperatureScale)} temp damping). ")
            if (!isMarketLive) {
                append("Market is closed, so the uncertainty cone widens automatically for next-session opening gap risk.")
            } else if (driftActive || trapActive) {
                append("Regime shift or historical trap similarity detected — odds are automatically pulled back toward 50%.")
            } else {
                append("Every live tick recalibrates the forming candle body, wicks, and projected +1..+$horizon candles.")
            }
        }

        val guardNoteId = if (readinessTier == CalibrationReadinessTier.CAUTIOUS_UNCERTAIN) {
            "Kenapa tidak 100%? Pergerakan pasar dipengaruhi berita mendadak, arus dana besar, dan gap sesi yang mustahil diprediksi sempurna. Saat ini terdeteksi risiko tinggi/pergeseran pola sehingga peluang otomatis diredam — tunggu penutupan candle menembus Konfirmasi dan jaga risiko di Invalidasi."
        } else {
            "Kenapa tidak 100%? Pasar dipengaruhi berita mendadak, sentimen global, dan gap antar sesi sehingga tidak ada model yang bisa 100% pasti. Sistem sengaja mengunci batas keyakinan maks 82% (redaman ${String.format(Locale.US, "%.2fx", temperatureScale)}) agar Anda tidak terlalu percaya diri — tunggu tembus Konfirmasi dan batasi risiko di Invalidasi."
        }
        val guardNoteEn = if (readinessTier == CalibrationReadinessTier.CAUTIOUS_UNCERTAIN) {
            "Why never 100%? Sudden news, institutional flows, and session gaps cannot be predicted perfectly. Elevated drift/trap risk is currently active so odds are dampened — wait for a close past Confirm and respect Invalidation."
        } else {
            "Why never 100%? Live markets react to unexpected news, order flow, and session gaps, so certainty never reaches 100%. Confidence is intentionally capped at 82% (${String.format(Locale.US, "%.2fx", temperatureScale)} damping) to prevent overconfidence — confirm breakouts and protect risk at Invalidation."
        }

        val updatedForecast = baseForecast.copy(
            direction = finalDirection,
            bullishProbabilityPct = finalBullPct,
            bearishProbabilityPct = finalBearPct,
            scenarioHeadline = scenarioHeadline,
            confirmTriggerPrice = roundTo(confirmPrice, decimals),
            invalidationPrice = roundTo(invalidationPrice, decimals),
            projectedLow = roundTo(projLow, decimals),
            projectedHigh = roundTo(projHigh, decimals),
            closeLocationValue = roundTo(liveClv, 2),
            ghostCandles = calibratedGhosts,
            timeSeriesEnsemble = refreshedTs ?: baseForecast.timeSeriesEnsemble
        )

        return LiveCandlestickCalibrationReport(
            calibratedForecast = updatedForecast,
            liveSyncedCandles = syncedCandles,
            liveCandleShape = liveShape,
            sessionMode = sessionMode,
            calibrationQualityPct = calibrationQualityPct,
            modelAgreementPct = modelAgreementPct,
            calibrationErrorPct = roundTo(calibrationErrorPct, 1),
            temperatureScale = roundTo(temperatureScale, 2),
            mlLmAdjustmentPts = roundTo(mlLmTotalShift * 100.0, 1),
            onlineConformalScale = roundTo(conformalScale, 2),
            calibrationTicksTracked = snapChecks,
            readinessTier = readinessTier,
            calibrationNoteId = calibNoteId,
            calibrationNoteEn = calibNoteEn,
            decisionGuardNoteId = guardNoteId,
            decisionGuardNoteEn = guardNoteEn,
            lastCalibratedEpochMs = nowMillis
        )
    }

    private fun estimateAtr(candles: List<Candle>, fallbackPrice: Double): Double {
        if (candles.size < 2) return fallbackPrice * 0.012
        val win = candles.takeLast(min(candles.size, 15))
        var trSum = 0.0
        var count = 0
        for (i in 1 until win.size) {
            val cur = win[i]
            val prevClose = win[i - 1].close
            val tr = max(
                cur.high - cur.low,
                max(abs(cur.high - prevClose), abs(cur.low - prevClose))
            )
            if (tr.isFinite() && tr > 0.0) {
                trSum += tr
                count++
            }
        }
        return if (count > 0) trSum / count else fallbackPrice * 0.012
    }

    private fun computeNewsPolarity(headlines: List<MarketHeadline>): Double {
        if (headlines.isEmpty()) return 0.0
        var sum = 0.0
        val sample = headlines.take(8)
        for (h in sample) {
            sum += when (h.sentiment) {
                NewsSentiment.BULLISH -> 1.0
                NewsSentiment.BEARISH -> -1.0
                NewsSentiment.NEUTRAL -> 0.0
            }
        }
        return (sum / sample.size).coerceIn(-1.0, 1.0)
    }

    private fun inferDecimals(price: Double): Int = when {
        price >= 1_000.0 -> 0
        price >= 100.0 -> 2
        price >= 1.0 -> 3
        else -> 5
    }

    private fun sigmoid(x: Double): Double = 1.0 / (1.0 + exp(-x.coerceIn(-12.0, 12.0)))

    private fun logit(p: Double): Double {
        val c = p.coerceIn(0.01, 0.99)
        return ln(c / (1.0 - c))
    }

    private fun roundTo(value: Double, decimals: Int): Double {
        if (!value.isFinite()) return 0.0
        val factor = 10.0.pow(decimals.coerceIn(0, 6))
        return kotlin.math.round(value * factor) / factor
    }
}
