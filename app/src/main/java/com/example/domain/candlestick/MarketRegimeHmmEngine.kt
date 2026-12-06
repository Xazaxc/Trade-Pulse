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
 * STAGE 3 — Market Reasoning Engine (Strictly Causal 4-State Gaussian Hidden Markov Model).
 *
 * Infers latent market regime posteriors at every bar `t` using ONLY observations `0..t`
 * (standard HMM Forward Filtering algorithm — zero future look-ahead, no backward smoothing!).
 *
 * Latent States:
 *   0 = BULLISH_TRENDING  (positive drift, controlled vol)
 *   1 = BEARISH_TRENDING  (negative drift, elevated vol)
 *   2 = SIDEWAYS          (zero drift, compressed vol)
 *   3 = HIGH_VOLATILITY   (wide dispersion, elevated range/vol ratio)
 *
 * Supports an optional async news sentiment score plug-in (`-1.0..+1.0`) without blocking
 * core quantitative inference.
 */
object MarketRegimeHmmEngine {

    private const val STATE_BULL = 0
    private const val STATE_BEAR = 1
    private const val STATE_SIDEWAYS = 2
    private const val STATE_HIGH_VOL = 3

    // Sticky Markov transition matrix A[i][j] = P(S_t = j | S_{t-1} = i)
    private val TRANSITION = arrayOf(
        doubleArrayOf(0.84, 0.04, 0.08, 0.04), // from BULL
        doubleArrayOf(0.04, 0.84, 0.07, 0.05), // from BEAR
        doubleArrayOf(0.09, 0.09, 0.78, 0.04), // from SIDEWAYS
        doubleArrayOf(0.08, 0.10, 0.07, 0.75)  // from HIGH_VOL
    )

    // Emission parameters for standardized 3-bar drift (zRet) and relative volatility ratio (volRatio)
    private val MU_RET = doubleArrayOf(0.85, -0.85, 0.00, 0.00)
    private val SIGMA_RET = doubleArrayOf(0.95, 0.95, 0.42, 1.35)

    private val MU_VOL = doubleArrayOf(1.00, 1.05, 0.65, 1.95)
    private val SIGMA_VOL = doubleArrayOf(0.40, 0.45, 0.25, 0.45)

    /**
     * Runs strictly causal Forward Filtering across `0..candles.lastIndex`.
     * Returns an array of `HmmRegimeReport` aligned 1-to-1 with `candles`, so any
     * Walk-Forward step at index `t` can read `reports[t]` with guaranteed zero look-ahead.
     */
    fun inferCausalRegimeSeries(
        candles: List<Candle>,
        newsSentimentScore: Double? = null
    ): List<HmmRegimeReport> {
        val n = candles.size
        if (n == 0) return emptyList()

        val reports = ArrayList<HmmRegimeReport>(n)
        var alpha = doubleArrayOf(0.25, 0.25, 0.35, 0.15)

        // Causal running statistics (zero-centered RMS return scale + rolling true-range mean)
        val logReturns = DoubleArray(n)
        val rangeRatios = DoubleArray(n)
        var retCount = 0
        var retSqSum = 0.0
        var rangeSum = 0.0

        for (t in 0 until n) {
            val c = candles[t]
            val rRatio = (c.high - c.low) / max(c.close, 1e-6)
            rangeRatios[t] = rRatio
            rangeSum += rRatio

            if (t > 0) {
                val prevC = candles[t - 1].close
                val lr = ln(c.close / max(prevC, 1e-6))
                logReturns[t] = lr
                retCount++
                retSqSum += lr * lr
            }

            if (t >= 3) {
                // Strictly causal zero-centered RMS scale up to bar t (immune to trend-variance collapse)
                val causalScale = if (retCount > 0) {
                    max(sqrt(retSqSum / retCount), 0.004)
                } else {
                    0.01
                }
                // Short 3-bar causal log-return drift standardized by causalScale * sqrt(3)
                val drift3 = ((logReturns[t] + logReturns[t - 1] + logReturns[t - 2]) / (causalScale * sqrt(3.0)))
                    .coerceIn(-2.5, 2.5)
                val avgRange = max(rangeSum / (t + 1), 0.004)
                val shortRange = (rangeRatios[t] + rangeRatios[t - 1] + rangeRatios[t - 2]) / 3.0
                val volRatio = (shortRange / avgRange).coerceIn(0.25, 3.5)

                // Forward step: alpha_t(j) = (sum_i alpha_{t-1}(i) * A[i][j]) * P(o_t | j)
                val nextAlpha = DoubleArray(4)
                var normSum = 0.0
                for (j in 0 until 4) {
                    var prior = 0.0
                    for (i in 0 until 4) {
                        prior += alpha[i] * TRANSITION[i][j]
                    }
                    val likRet = gaussianPdf(drift3, MU_RET[j], SIGMA_RET[j])
                    val likVol = gaussianPdf(volRatio, MU_VOL[j], SIGMA_VOL[j])
                    val emission = max(likRet * likVol, 1e-12)
                    nextAlpha[j] = prior * emission
                    normSum += nextAlpha[j]
                }

                if (normSum > 0.0 && normSum.isFinite()) {
                    for (j in 0 until 4) {
                        alpha[j] = nextAlpha[j] / normSum
                    }
                }
            }

            // Optional news sentiment plug-in applied ONLY on the live bar (t == n - 1)
            val effectiveAlpha = if (t == n - 1 && newsSentimentScore != null && newsSentimentScore.isFinite()) {
                blendNewsSentiment(alpha, newsSentimentScore.coerceIn(-1.0, 1.0))
            } else {
                alpha
            }

            val bestState = argMax(effectiveAlpha)
            val regime = when (bestState) {
                STATE_BULL -> HmmMarketRegime.BULLISH_TRENDING
                STATE_BEAR -> HmmMarketRegime.BEARISH_TRENDING
                STATE_SIDEWAYS -> HmmMarketRegime.SIDEWAYS
                else -> HmmMarketRegime.HIGH_VOLATILITY
            }
            val persistence = (effectiveAlpha[bestState] * TRANSITION[bestState][bestState] * 100.0)
                .roundToInt()
                .coerceIn(25, 95)

            reports.add(
                HmmRegimeReport(
                    regime = regime,
                    bullishPosterior = effectiveAlpha[STATE_BULL],
                    bearishPosterior = effectiveAlpha[STATE_BEAR],
                    sidewaysPosterior = effectiveAlpha[STATE_SIDEWAYS],
                    highVolatilityPosterior = effectiveAlpha[STATE_HIGH_VOL],
                    persistenceConfidencePct = persistence,
                    newsSentimentScore = if (t == n - 1) newsSentimentScore else null
                )
            )
        }
        return reports
    }

    private fun blendNewsSentiment(posterior: DoubleArray, sentiment: Double): DoubleArray {
        val out = posterior.copyOf()
        // Mild Bayesian tilt (max ±8% shift) so sentiment enriches without overriding price regime
        val shift = abs(sentiment) * 0.08
        if (sentiment > 0.0) {
            out[STATE_BULL] += shift
            out[STATE_BEAR] = max(0.01, out[STATE_BEAR] - shift * 0.6)
        } else if (sentiment < 0.0) {
            out[STATE_BEAR] += shift
            out[STATE_BULL] = max(0.01, out[STATE_BULL] - shift * 0.6)
        }
        val sum = out.sum()
        if (sum > 0.0) {
            for (i in out.indices) out[i] /= sum
        }
        return out
    }

    private fun gaussianPdf(x: Double, mu: Double, sigma: Double): Double {
        val z = (x - mu) / max(sigma, 1e-6)
        return exp(-0.5 * z * z) / (sigma * 2.5066282746)
    }

    private fun argMax(arr: DoubleArray): Int {
        var best = 0
        for (i in 1 until arr.size) {
            if (arr[i] > arr[best]) best = i
        }
        return best
    }
}
