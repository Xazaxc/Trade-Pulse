package com.example.domain.candlestick

import com.example.domain.Candle
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * STAGES 4 & 5 — Decision, Risk Sizing, Attribution, Concept Drift & Historical Trap Engine.
 *
 * Implements strictly chronological (zero look-ahead) closed-loop quantitative evaluation:
 *   - Stage 4a: Walk-Forward TimeSeriesSplit causal scoring & online logistic calibration
 *   - Stage 4b: UCB1 Multi-Armed Bandit dynamically weighting candlestick strategy arms
 *   - Stage 4c: Fractional Quarter-Kelly Criterion + Volatility Targeting + ATR Stop Loss
 *   - Stage 5a: SHAP-style additive feature attribution (signed percentage-point drivers)
 *   - Stage 5b: River ADWIN-equivalent Hoeffding-bound concept drift detector
 *   - Stage 5c: FAISS-style cosine similarity Historical Trap Vector Memory
 */
object DecisionRiskAndErrorEngine {

    private const val FEATURE_COUNT = 8
    private const val MIN_WF_WARMUP = 16
    private const val TARGET_ANNUAL_VOL = 0.15 // 15% annualized portfolio volatility target
    private const val QUARTER_KELLY_MULTIPLIER = 0.25
    private const val MAX_POSITION_FRACTION = 0.25
    private const val ADWIN_DELTA = 0.05
    private const val TRAP_COSINE_THRESHOLD = 0.84

    // Domain-prior base feature weights (calibrated online via strictly causal Walk-Forward SGD)
    private val BASE_WEIGHTS = doubleArrayOf(
        0.48, // f0: Live bar Close Location Value (CLV)
        0.34, // f1: Wick rejection asymmetry (lower - upper)
        0.44, // f2: Classical candlestick pattern strength
        0.52, // f3: EMA20/EMA50 trend & slope alignment
        0.32, // f4: MACD histogram acceleration
        0.26, // f5: Wilder RSI-14 regime signal
        0.40, // f6: HMM Regime directional prior
        0.24  // f7: Volume & OBV confirmation
    )

    data class CausalIndicatorArrays(
        val ema20: DoubleArray,
        val ema50: DoubleArray,
        val macdHist: DoubleArray,
        val rsi14: DoubleArray,
        val atr14: DoubleArray,
        val vma20: DoubleArray,
        val obv: DoubleArray
    )

    data class PrecomputedPartialIndicators(
        val ema20: DoubleArray,
        val ema50: DoubleArray,
        val macdHist: DoubleArray,
        val vma20: DoubleArray
    )

    data class DecisionAndErrorOutput(
        val calibratedBullProb: Double,
        val rawBullProb: Double,
        val activePattern: PatternFeatureSnapshot,
        val walkForwardStats: WalkForwardValidationStats,
        val banditReport: BanditStrategyArmReport,
        val attributions: List<FeatureAttributionItem>,
        val driftReport: AdwinDriftReport,
        val trapAlert: HistoricalTrapAlert,
        val indicators: CausalIndicatorArrays,
        val realizedAnnualVol: Double
    )

    private data class HistoricalTrapCase(
        val normalizedVector: DoubleArray,
        val patternLabel: String,
        val realizedReturnPct: Double
    )

    /**
     * Executes strictly causal Walk-Forward evaluation on `0..n-2` and scores the live bar `n-1`.
     * Guaranteed zero data leakage: no computation at bar `t` ever inspects any index `> t`.
     */
    @JvmOverloads
    fun evaluateClosedLoop(
        candles: List<Candle>,
        hmmSeries: List<HmmRegimeReport>,
        precomputedPartial: PrecomputedPartialIndicators? = null
    ): DecisionAndErrorOutput {
        val n = candles.size
        val ind = computeCausalIndicators(candles, precomputedPartial)

        // Online causal model parameters (updated ONLY after observing y_t = C_{t+1} > C_t)
        val weights = BASE_WEIGHTS.copyOf()
        var plattA = 1.0
        var plattB = 0.0

        // UCB1 Multi-Armed Bandit state across the 5 candlestick strategy arms
        val arms = BanditStrategyArm.entries
        val armPlays = IntArray(arms.size) { 1 } // Laplace prior: 1 trial, 0.5 reward
        val armRewardSum = DoubleArray(arms.size) { 0.5 }
        var totalBanditPlays = arms.size

        // Walk-Forward out-of-sample outcomes & Historical Trap Vector Memory
        val hitStream = ArrayList<Double>(max(1, n))
        var brierSum = 0.0
        var evaluatedBars = 0
        val trapMemory = ArrayList<HistoricalTrapCase>()

        val fallbackHmm = HmmRegimeReport(
            regime = HmmMarketRegime.SIDEWAYS,
            bullishPosterior = 0.25,
            bearishPosterior = 0.25,
            sidewaysPosterior = 0.35,
            highVolatilityPosterior = 0.15,
            persistenceConfidencePct = 60
        )
        if (n == 0) {
            val emptyPattern = PatternFeatureSnapshot("Netral", "Neutral", 0.0, BanditStrategyArm.DOJI_MEAN_REVERSION)
            val emptyBandit = BanditStrategyArmReport(BanditStrategyArm.DOJI_MEAN_REVERSION, BanditStrategyArm.DOJI_MEAN_REVERSION, 0.5, 50, 0)
            return DecisionAndErrorOutput(
                calibratedBullProb = 0.50,
                rawBullProb = 0.50,
                activePattern = emptyPattern,
                walkForwardStats = WalkForwardValidationStats(0, 50, 0.25, 50, 50),
                banditReport = emptyBandit,
                attributions = emptyList(),
                driftReport = detectAdwinConceptDrift(emptyList()),
                trapAlert = evaluateHistoricalTrapAlert(DoubleArray(FEATURE_COUNT), emptyList()),
                indicators = ind,
                realizedAnnualVol = 0.25
            )
        }
        val warmup = min(MIN_WF_WARMUP, max(4, n / 3))

        for (t in warmup until (n - 1)) {
            val patternT = CandlestickPatternAndGhostEngine.extractPatternAt(candles, t)
            val hmmT = hmmSeries.getOrNull(t) ?: hmmSeries.lastOrNull() ?: fallbackHmm
            val featT = buildCausalFeatureVector(candles, ind, patternT, hmmT, t)

            val rawLogit = dot(weights, featT)
            val armIdx = patternT.activeArm.ordinal
            val armMean = armRewardSum[armIdx] / armPlays[armIdx]
            // Subtle causal bandit bonus: rewards arms that are actually winning in this asset
            val banditTilt = (armMean - 0.5) * 0.45 * signOf(patternT.signedStrength)
            val combinedLogit = rawLogit + banditTilt
            val calibratedProb = sigmoid(plattA * combinedLogit + plattB).coerceIn(0.15, 0.85)

            // Now reveal next bar (t + 1) strictly AFTER scoring bar t
            val nextClose = candles[t + 1].close
            val curClose = candles[t].close
            val priceDiff = nextClose - curClose
            // Skip exact flat/unchanged bars so illiquid/holiday ticks never introduce upward tie bias
            if (abs(priceDiff) <= max(curClose, 1e-6) * 1e-6) continue

            val retPct = (priceDiff / max(curClose, 1e-6)) * 100.0
            val yActual = if (priceDiff > 0.0) 1.0 else 0.0
            val predictedBull = calibratedProb >= 0.5
            val isHit = (predictedBull && yActual == 1.0) || (!predictedBull && yActual == 0.0)

            evaluatedBars++
            hitStream.add(if (isHit) 1.0 else 0.0)
            val err = calibratedProb - yActual
            brierSum += err * err

            // Update UCB1 Bandit arm statistics causally
            armPlays[armIdx] += 1
            armRewardSum[armIdx] += if (isHit) 1.0 else 0.0
            totalBanditPlays += 1

            // Gentle L2-regularized causal online SGD calibration (keeps prior stable, avoids overfitting)
            val lrW = 0.025
            for (k in 0 until FEATURE_COUNT) {
                val grad = err * featT[k] + 0.08 * (weights[k] - BASE_WEIGHTS[k])
                weights[k] = (weights[k] - lrW * grad).coerceIn(0.05, 1.15)
            }
            plattB = (plattB - 0.015 * err).coerceIn(-0.35, 0.35)
            plattA = (plattA - 0.010 * err * combinedLogit).coerceIn(0.75, 1.35)

            // Stage 5c: Record meaningful confident misses into Historical Trap Vector Memory
            // Ignore sub-noise sideways oscillations (< max(0.65%, 0.55 * ATR%)) so calm ranging bars
            // do not pollute trap memory with false-positive alarms.
            val atrPctAtT = (ind.atr14[t] / max(curClose, 1e-6)) * 100.0
            val minTrapMovePct = max(0.65, 0.55 * atrPctAtT)
            if (!isHit && abs(calibratedProb - 0.5) >= 0.06 && abs(retPct) >= minTrapMovePct) {
                trapMemory.add(
                    HistoricalTrapCase(
                        normalizedVector = l2Normalize(featT),
                        patternLabel = patternT.patternNameEn,
                        realizedReturnPct = retPct
                    )
                )
            }
        }

        // Evaluate the live bar (index = n - 1) using strictly causal parameters trained on 0..n-2
        val liveIdx = n - 1
        val livePattern = CandlestickPatternAndGhostEngine.extractPatternAt(candles, liveIdx)
        val liveHmm = hmmSeries.getOrNull(liveIdx) ?: hmmSeries.lastOrNull() ?: fallbackHmm
        val liveFeat = buildCausalFeatureVector(candles, ind, livePattern, liveHmm, liveIdx)

        val liveRawLogit = dot(weights, liveFeat)
        val rawBullProb = sigmoid(liveRawLogit).coerceIn(0.15, 0.85)

        val liveArmIdx = livePattern.activeArm.ordinal
        val liveArmMean = armRewardSum[liveArmIdx] / armPlays[liveArmIdx]
        val liveBanditTilt = (liveArmMean - 0.5) * 0.45 * signOf(livePattern.signedStrength)
        val calibratedBullProb = sigmoid(plattA * (liveRawLogit + liveBanditTilt) + plattB)
            .coerceIn(0.15, 0.85)

        // Pick best UCB1 strategy arm across all 5 arms
        var bestArmIdx = liveArmIdx
        var bestUcb = Double.NEGATIVE_INFINITY
        val lnTotal = ln(max(2, totalBanditPlays).toDouble())
        for (a in arms.indices) {
            val meanR = armRewardSum[a] / armPlays[a]
            val ucb = meanR + sqrt((2.0 * lnTotal) / armPlays[a])
            if (ucb > bestUcb) {
                bestUcb = ucb
                bestArmIdx = a
            }
        }
        val bestArm = arms[bestArmIdx]
        val bestWinRate = ((armRewardSum[bestArmIdx] / armPlays[bestArmIdx]) * 100.0).roundToInt().coerceIn(0, 100)
        val banditReport = BanditStrategyArmReport(
            recommendedArm = bestArm,
            activeCandleArm = livePattern.activeArm,
            ucbScore = bestUcb,
            winRatePct = bestWinRate,
            trials = max(0, armPlays[bestArmIdx] - 1)
        )

        // Stage 5a: SHAP-style additive feature attribution (exact Jacobian-scaled percentage points)
        val attributions = buildShapAttributions(
            weights = weights,
            feat = liveFeat,
            liveCandle = candles[liveIdx],
            liveRsi = ind.rsi14[liveIdx],
            liveHmm = liveHmm,
            livePattern = livePattern,
            calibratedProb = calibratedBullProb
        )

        // Stage 5b: River ADWIN Hoeffding-bound concept drift detection on Walk-Forward stream
        val driftReport = detectAdwinConceptDrift(hitStream)

        // Stage 5c: Historical Trap Similarity Lookup via cosine similarity
        val trapAlert = evaluateHistoricalTrapAlert(
            liveNormalizedVec = l2Normalize(liveFeat),
            trapMemory = trapMemory
        )

        // Walk-Forward summary telemetry
        val wfAccPct = if (evaluatedBars > 0) {
            ((hitStream.sum() / evaluatedBars) * 100.0).roundToInt().coerceIn(0, 100)
        } else {
            50
        }
        val brierScore = if (evaluatedBars > 0) brierSum / evaluatedBars else 0.25
        val wfStats = WalkForwardValidationStats(
            evaluatedBars = evaluatedBars,
            directionalAccuracyPct = wfAccPct,
            brierScore = brierScore,
            rawBullProbabilityPct = (rawBullProb * 100.0).roundToInt().coerceIn(15, 85),
            calibratedBullProbabilityPct = (calibratedBullProb * 100.0).roundToInt().coerceIn(15, 85)
        )

        // Realized 20-bar annualized volatility (strictly causal on 0..n-1)
        val realizedVol = computeRealizedAnnualVolatility(candles, lookback = 20)

        return DecisionAndErrorOutput(
            calibratedBullProb = calibratedBullProb,
            rawBullProb = rawBullProb,
            activePattern = livePattern,
            walkForwardStats = wfStats,
            banditReport = banditReport,
            attributions = attributions,
            driftReport = driftReport,
            trapAlert = trapAlert,
            indicators = ind,
            realizedAnnualVol = realizedVol
        )
    }

    /**
     * Exact Fractional Quarter-Kelly Criterion + Volatility Targeting + ATR Stop Loss.
     *
     * Formula:
     *   f* = (p * b - q) / b, where q = 1 - p, b = rewardPerUnit / riskPerUnit
     *   f_kelly = clamp(0.25 * max(0, f*), 0.0, 0.25)
     *   f_vol   = clamp(targetAnnualVol / realizedAnnualVol, 0.03, 0.35)
     *   alloc   = min(f_kelly, f_vol) * (0.5 if drift/trap else 1.0)
     */
    fun computeKellyVolatilitySizing(
        winProbability: Double,
        entryPrice: Double,
        stopLossPrice: Double,
        targetPrice: Double,
        atr14: Double,
        realizedAnnualVol: Double,
        isDriftOrTrapActive: Boolean
    ): KellyVolatilitySizing {
        val p = (winProbability.takeIf { it.isFinite() } ?: 0.50).coerceIn(0.05, 0.95)
        val q = 1.0 - p
        val safeEntry = entryPrice.takeIf { it.isFinite() && it > 0.0 } ?: 100.0
        val finiteAtr = atr14.takeIf { it.isFinite() && it > 0.0 } ?: 0.0
        val safeAtr = max(finiteAtr, safeEntry * 0.006)
        val safeStop = stopLossPrice.takeIf { it.isFinite() && it > 0.0 } ?: (safeEntry - safeAtr)
        val safeTarget = targetPrice.takeIf { it.isFinite() && it > 0.0 } ?: (safeEntry + 1.5 * safeAtr)
        val risk = max(abs(safeEntry - safeStop), 0.5 * safeAtr)
        val reward = max(abs(safeTarget - safeEntry), 0.75 * safeAtr)
        val b = (reward / risk).coerceIn(0.35, 6.0)

        val fullKelly = ((p * b) - q) / b
        val fractionalKelly = (max(0.0, fullKelly) * QUARTER_KELLY_MULTIPLIER).coerceIn(0.0, MAX_POSITION_FRACTION)

        val safeVol = max(realizedAnnualVol.takeIf { it.isFinite() && it > 0.0 } ?: 0.25, 0.08)
        val volTargetFrac = (TARGET_ANNUAL_VOL / safeVol).coerceIn(0.03, 0.35)

        val baseAlloc = min(fractionalKelly, volTargetFrac)
        val dampedAlloc = if (isDriftOrTrapActive) baseAlloc * 0.5 else baseAlloc

        return KellyVolatilitySizing(
            fullKellyFraction = fullKelly,
            fractionalKellyFraction = fractionalKelly,
            volatilityTargetFraction = volTargetFrac,
            recommendedPositionPct = (dampedAlloc * 100.0).coerceIn(0.0, MAX_POSITION_FRACTION * 100.0),
            payoffRatioB = b,
            realizedAnnualVolPct = safeVol * 100.0,
            atrStopLossPrice = stopLossPrice,
            riskReducedByAlert = isDriftOrTrapActive
        )
    }

    /**
     * Exact River ADWIN-equivalent Adaptive Windowing Concept Drift Detector.
     *
     * Scans chronological splits W0 (older, n0 >= 8) | W1 (recent, n1 >= 8) across the
     * walk-forward hit stream and tests whether older vs recent accuracy diverged beyond
     * the exact Hoeffding/ADWIN cut bound:
     *   m = 1 / (1/n0 + 1/n1)
     *   epsilon_cut = sqrt((1 / (2 * m)) * ln(4 / delta))
     */
    fun detectAdwinConceptDrift(
        hitStream: List<Double>,
        delta: Double = ADWIN_DELTA
    ): AdwinDriftReport {
        val n = hitStream.size
        if (n < 16) {
            val acc = if (n > 0) ((hitStream.sum() / n) * 100.0).roundToInt() else 50
            return AdwinDriftReport(
                isDriftDetected = false,
                recentAccuracyPct = acc,
                baselineAccuracyPct = acc,
                accuracyDeltaPct = 0,
                hoeffdingBoundPct = 0.0,
                evaluatedSamples = n
            )
        }

        // Prefix sums for O(n) exact scan over all valid ADWIN split points
        val prefix = DoubleArray(n + 1)
        for (i in 0 until n) {
            prefix[i + 1] = prefix[i] + hitStream[i]
        }

        var driftDetected = false
        var bestMargin = Double.NEGATIVE_INFINITY
        var bestBaseMean = prefix[n / 2] / (n / 2)
        var bestRecentMean = (prefix[n] - prefix[n / 2]) / (n - n / 2)
        var bestEpsilon = 0.0

        val minSeg = 8
        for (split in minSeg..(n - minSeg)) {
            val n0 = split.toDouble()
            val n1 = (n - split).toDouble()
            val mean0 = prefix[split] / n0
            val mean1 = (prefix[n] - prefix[split]) / n1
            val harmonicM = 1.0 / ((1.0 / n0) + (1.0 / n1))
            val epsilonCut = sqrt((1.0 / (2.0 * harmonicM)) * ln(4.0 / delta))

            // Track worst accuracy drop (mean0 - mean1) relative to Hoeffding bound
            val drop = mean0 - mean1
            val margin = drop - epsilonCut
            if (margin > bestMargin) {
                bestMargin = margin
                bestBaseMean = mean0
                bestRecentMean = mean1
                bestEpsilon = epsilonCut
            }
            if (drop >= epsilonCut) {
                driftDetected = true
            }
        }

        val basePct = (bestBaseMean * 100.0).roundToInt().coerceIn(0, 100)
        val recPct = (bestRecentMean * 100.0).roundToInt().coerceIn(0, 100)
        return AdwinDriftReport(
            isDriftDetected = driftDetected,
            recentAccuracyPct = recPct,
            baselineAccuracyPct = basePct,
            accuracyDeltaPct = recPct - basePct,
            hoeffdingBoundPct = bestEpsilon * 100.0,
            evaluatedSamples = n
        )
    }

    fun cosineSimilarity(a: DoubleArray, b: DoubleArray): Double {
        if (a.size != b.size || a.isEmpty()) return 0.0
        var dotProd = 0.0
        var normA = 0.0
        var normB = 0.0
        for (i in a.indices) {
            dotProd += a[i] * b[i]
            normA += a[i] * a[i]
            normB += b[i] * b[i]
        }
        val denom = sqrt(normA) * sqrt(normB)
        return if (denom > 1e-12) (dotProd / denom).coerceIn(-1.0, 1.0) else 0.0
    }

    private fun evaluateHistoricalTrapAlert(
        liveNormalizedVec: DoubleArray,
        trapMemory: List<HistoricalTrapCase>
    ): HistoricalTrapAlert {
        if (trapMemory.isEmpty()) {
            return HistoricalTrapAlert(
                isTrapWarning = false,
                maxSimilarityPct = 0,
                matchedPatternLabel = "-",
                historicalFailReturnPct = 0.0,
                trapCasesTracked = 0,
                adviceId = "Belum ada kecocokan pola jebakan historis pada setup live ini.",
                adviceEn = "No historical trap match detected for this live setup."
            )
        }

        var bestSim = -1.0
        var bestCase = trapMemory[0]
        for (tc in trapMemory) {
            val sim = dot(liveNormalizedVec, tc.normalizedVector).coerceIn(-1.0, 1.0)
            if (sim > bestSim) {
                bestSim = sim
                bestCase = tc
            }
        }
        val simPct = (max(0.0, bestSim) * 100.0).roundToInt().coerceIn(0, 100)
        val isWarn = bestSim >= TRAP_COSINE_THRESHOLD

        return HistoricalTrapAlert(
            isTrapWarning = isWarn,
            maxSimilarityPct = simPct,
            matchedPatternLabel = bestCase.patternLabel,
            historicalFailReturnPct = bestCase.realizedReturnPct,
            trapCasesTracked = trapMemory.size,
            adviceId = if (isWarn) {
                "Waspada pola jebakan (kemiripan $simPct% dengan sinyal meleset historis ${bestCase.patternLabel}); ukuran posisi dipangkas 50%."
            } else {
                "Kemiripan pola jebakan historis rendah ($simPct%), struktur sinyal bersih."
            },
            adviceEn = if (isWarn) {
                "Trap warning ($simPct% similarity to past failed ${bestCase.patternLabel} setup); position sizing halved."
            } else {
                "Low similarity to historical failed setups ($simPct%)."
            }
        )
    }

    private fun buildShapAttributions(
        weights: DoubleArray,
        feat: DoubleArray,
        liveCandle: Candle,
        liveRsi: Double,
        liveHmm: HmmRegimeReport,
        livePattern: PatternFeatureSnapshot,
        calibratedProb: Double
    ): List<FeatureAttributionItem> {
        // Local sigmoid Jacobian scales logit contribution into interpretable probability points
        val localSlope = max(0.14, calibratedProb * (1.0 - calibratedProb)) * 100.0
        val rawShifts = DoubleArray(FEATURE_COUNT) { k -> weights[k] * feat[k] * localSlope }

        val items = listOf(
            FeatureAttributionItem(
                key = "clv",
                labelId = "Posisi Tutup (CLV)",
                labelEn = "Close Location (CLV)",
                signedImpactPts = rawShifts[0],
                featureValueLabel = String.format(java.util.Locale.US, "%+.2f", feat[0])
            ),
            FeatureAttributionItem(
                key = "wick",
                labelId = "Asimetri Ekor (Wick)",
                labelEn = "Wick Asymmetry",
                signedImpactPts = rawShifts[1],
                featureValueLabel = String.format(java.util.Locale.US, "%+.2f", feat[1])
            ),
            FeatureAttributionItem(
                key = "pattern",
                labelId = "Pola Candlestick",
                labelEn = "Candle Pattern",
                signedImpactPts = rawShifts[2],
                featureValueLabel = livePattern.patternNameEn.take(18)
            ),
            FeatureAttributionItem(
                key = "ema_trend",
                labelId = "Tren EMA 20/50",
                labelEn = "EMA 20/50 Trend",
                signedImpactPts = rawShifts[3],
                featureValueLabel = String.format(java.util.Locale.US, "%+.2f", feat[3])
            ),
            FeatureAttributionItem(
                key = "macd",
                labelId = "Akselerasi MACD",
                labelEn = "MACD Accel",
                signedImpactPts = rawShifts[4],
                featureValueLabel = String.format(java.util.Locale.US, "%+.2f", feat[4])
            ),
            FeatureAttributionItem(
                key = "rsi",
                labelId = "Regime RSI-14",
                labelEn = "RSI-14 Regime",
                signedImpactPts = rawShifts[5],
                featureValueLabel = String.format(java.util.Locale.US, "%.1f", liveRsi)
            ),
            FeatureAttributionItem(
                key = "hmm",
                labelId = "Rezim Pasar HMM",
                labelEn = "HMM Regime",
                signedImpactPts = rawShifts[6],
                featureValueLabel = liveHmm.regime.labelId.take(16)
            ),
            FeatureAttributionItem(
                key = "volume",
                labelId = "Volume & OBV",
                labelEn = "Volume & OBV",
                signedImpactPts = rawShifts[7],
                featureValueLabel = if (liveCandle.volume > 0L) String.format(java.util.Locale.US, "%+.2f", feat[7]) else "N/A"
            )
        )
        return items.sortedByDescending { abs(it.signedImpactPts) }
    }

    private fun buildCausalFeatureVector(
        candles: List<Candle>,
        ind: CausalIndicatorArrays,
        pattern: PatternFeatureSnapshot,
        hmm: HmmRegimeReport,
        t: Int
    ): DoubleArray {
        val c = candles[t]
        val range = max(c.high - c.low, c.close * 0.0008)
        val clv = ((2.0 * c.close - c.high - c.low) / range).coerceIn(-1.0, 1.0)
        val upWick = ((c.high - max(c.open, c.close)) / range).coerceIn(0.0, 1.0)
        val dnWick = ((min(c.open, c.close) - c.low) / range).coerceIn(0.0, 1.0)
        val wickAsym = (dnWick - upWick).coerceIn(-1.0, 1.0)

        // Causal EMA trend & 4-bar slope
        val ema20Now = ind.ema20[t]
        val ema50Now = ind.ema50[t]
        val slopeIdx = max(0, t - 4)
        val emaSlope = if (ind.ema20[slopeIdx] > 0.0) {
            ((ema20Now - ind.ema20[slopeIdx]) / ind.ema20[slopeIdx]) * 45.0
        } else 0.0
        val priceVsEma = if (c.close >= ema20Now) 0.45 else -0.45
        val emaCross = if (ema20Now >= ema50Now) 0.40 else -0.40
        val trendFeat = (priceVsEma + emaCross + emaSlope.coerceIn(-0.6, 0.6)).coerceIn(-1.2, 1.2)

        // Causal MACD histogram acceleration normalized by ATR
        val safeAtr = max(ind.atr14[t], c.close * 0.005)
        val macdAccel = if (t >= 1) ind.macdHist[t] - ind.macdHist[t - 1] else 0.0
        val macdFeat = ((macdAccel / safeAtr) * 3.2 + (ind.macdHist[t] / safeAtr) * 0.9).coerceIn(-1.2, 1.2)

        // Wilder RSI-14 regime signal
        val rsi = ind.rsi14[t]
        val rsiFeat = when {
            rsi < 28.0 -> 0.85   // deep oversold mean-reversion bounce
            rsi in 48.0..68.0 -> 0.45 // constructive bullish trend zone
            rsi > 76.0 -> -0.80  // overbought exhaustion
            rsi in 32.0..46.0 -> -0.45
            else -> 0.0
        }

        // HMM Regime directional prior attenuated by high-volatility uncertainty
        val hmmNet = (hmm.bullishPosterior - hmm.bearishPosterior) * (1.0 - 0.35 * hmm.highVolatilityPosterior)
        val hmmFeat = hmmNet.coerceIn(-1.0, 1.0)

        // Volume & OBV confirmation (strictly causal)
        val obvPrevIdx = max(0, t - 5)
        val obvDir = if (ind.obv[t] > ind.obv[obvPrevIdx]) 0.45 else if (ind.obv[t] < ind.obv[obvPrevIdx]) -0.45 else 0.0
        val volRatio = if (ind.vma20[t] > 0.0) c.volume.toDouble() / ind.vma20[t] else 1.0
        val volSurge = if (volRatio >= 1.25) {
            if (c.close >= c.open) 0.55 else -0.55
        } else 0.0
        val volFeat = (obvDir + volSurge).coerceIn(-1.0, 1.0)

        return doubleArrayOf(
            clv,
            wickAsym,
            pattern.signedStrength.coerceIn(-1.0, 1.0),
            trendFeat,
            macdFeat,
            rsiFeat,
            hmmFeat,
            volFeat
        )
    }

    /**
     * Computes all technical indicator arrays strictly causally in forward pass `0..n-1`.
     */
    @JvmOverloads
    fun computeCausalIndicators(
        candles: List<Candle>,
        precomputedPartial: PrecomputedPartialIndicators? = null
    ): CausalIndicatorArrays {
        val n = candles.size
        val closes = DoubleArray(n) { candles[it].close }
        val validPartial = precomputedPartial?.takeIf {
            it.ema20.size == n &&
                it.ema50.size == n &&
                it.macdHist.size == n &&
                it.vma20.size == n
        }

        val ema20 = validPartial?.ema20 ?: causalEma(closes, 20)
        val ema50 = validPartial?.ema50 ?: causalEma(closes, 50)
        val macdHist = validPartial?.macdHist ?: run {
            val ema12 = causalEma(closes, 12)
            val ema26 = causalEma(closes, 26)
            val macdLine = DoubleArray(n) { ema12[it] - ema26[it] }
            val macdSignal = causalEma(macdLine, 9)
            DoubleArray(n) { macdLine[it] - macdSignal[it] }
        }

        // Strictly causal Wilder RSI-14
        val rsi14 = DoubleArray(n) { 50.0 }
        var avgGain = 0.0
        var avgLoss = 0.0
        for (i in 1 until n) {
            val diff = closes[i] - closes[i - 1]
            val gain = max(diff, 0.0)
            val loss = max(-diff, 0.0)
            if (i <= 14) {
                avgGain += gain / 14.0
                avgLoss += loss / 14.0
                if (i == 14) {
                    rsi14[i] = when {
                        avgGain < 1e-12 && avgLoss < 1e-12 -> 50.0
                        avgLoss < 1e-12 -> 100.0
                        else -> 100.0 - (100.0 / (1.0 + avgGain / avgLoss))
                    }
                } else {
                    val gTmp = avgGain * 14.0 / i
                    val lTmp = avgLoss * 14.0 / i
                    rsi14[i] = when {
                        gTmp < 1e-12 && lTmp < 1e-12 -> 50.0
                        lTmp < 1e-12 -> 80.0
                        else -> 100.0 - (100.0 / (1.0 + gTmp / lTmp))
                    }
                }
            } else {
                avgGain = (avgGain * 13.0 + gain) / 14.0
                avgLoss = (avgLoss * 13.0 + loss) / 14.0
                rsi14[i] = when {
                    avgGain < 1e-12 && avgLoss < 1e-12 -> 50.0
                    avgLoss < 1e-12 -> 100.0
                    else -> 100.0 - (100.0 / (1.0 + avgGain / avgLoss))
                }
            }
        }

        // Strictly causal Wilder ATR-14
        val atr14 = DoubleArray(n)
        var atrSum = 0.0
        for (i in 0 until n) {
            val c = candles[i]
            val tr = if (i == 0) {
                c.high - c.low
            } else {
                val prevC = candles[i - 1].close
                max(c.high - c.low, max(abs(c.high - prevC), abs(c.low - prevC)))
            }
            if (i < 14) {
                atrSum += tr
                atr14[i] = atrSum / (i + 1)
            } else {
                atr14[i] = (atr14[i - 1] * 13.0 + tr) / 14.0
            }
        }

        // Strictly causal rolling VMA-20 and OBV
        val vma20 = validPartial?.vma20 ?: DoubleArray(n)
        val obv = DoubleArray(n)
        var volWindowSum = 0.0
        for (i in 0 until n) {
            if (validPartial == null) {
                volWindowSum += candles[i].volume.toDouble()
                if (i >= 20) volWindowSum -= candles[i - 20].volume.toDouble()
                vma20[i] = volWindowSum / min(i + 1, 20)
            }

            obv[i] = if (i == 0) {
                0.0
            } else if (candles[i].close > candles[i - 1].close) {
                obv[i - 1] + candles[i].volume.toDouble()
            } else if (candles[i].close < candles[i - 1].close) {
                obv[i - 1] - candles[i].volume.toDouble()
            } else {
                obv[i - 1]
            }
        }

        return CausalIndicatorArrays(
            ema20 = ema20,
            ema50 = ema50,
            macdHist = macdHist,
            rsi14 = rsi14,
            atr14 = atr14,
            vma20 = vma20,
            obv = obv
        )
    }

    private fun causalEma(values: DoubleArray, period: Int): DoubleArray {
        val n = values.size
        val out = DoubleArray(n)
        if (n == 0) return out
        val p = max(1, period)
        val k = 2.0 / (p + 1.0)
        val warmup = min(p, n)
        var runningSum = 0.0
        for (i in 0 until warmup) {
            runningSum += values[i]
            out[i] = runningSum / (i + 1)
        }
        var prevEma = out[warmup - 1]
        for (i in p until n) {
            prevEma = values[i] * k + prevEma * (1.0 - k)
            out[i] = prevEma
        }
        return out
    }

    private fun computeRealizedAnnualVolatility(candles: List<Candle>, lookback: Int): Double {
        if (candles.size < 4) return 0.25
        val count = min(lookback, candles.size - 1)
        val start = candles.size - count
        val rets = DoubleArray(count)
        var mean = 0.0
        for (i in 0 until count) {
            val lr = ln(candles[start + i].close / max(candles[start + i - 1].close, 1e-6))
            rets[i] = lr
            mean += lr
        }
        mean /= count
        var sumSq = 0.0
        for (r in rets) {
            val d = r - mean
            sumSq += d * d
        }
        val dailyStd = if (count > 1) sqrt(sumSq / (count - 1)) else 0.015
        return (dailyStd * sqrt(252.0)).coerceIn(0.08, 2.50)
    }

    private fun dot(a: DoubleArray, b: DoubleArray): Double {
        var s = 0.0
        for (i in a.indices) s += a[i] * b[i]
        return s
    }

    private fun l2Normalize(v: DoubleArray): DoubleArray {
        var sumSq = 0.0
        for (x in v) sumSq += x * x
        val norm = sqrt(sumSq)
        if (norm <= 1e-12) return DoubleArray(v.size)
        return DoubleArray(v.size) { v[it] / norm }
    }

    private fun sigmoid(x: Double): Double = 1.0 / (1.0 + exp(-x.coerceIn(-12.0, 12.0)))

    private fun signOf(x: Double): Double = when {
        x > 0.05 -> 1.0
        x < -0.05 -> -1.0
        else -> 0.0
    }
}
