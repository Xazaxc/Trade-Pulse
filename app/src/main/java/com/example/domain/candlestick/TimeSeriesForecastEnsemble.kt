package com.example.domain.candlestick

import com.example.domain.Candle
import com.example.util.AppLanguage
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

data class TimeSeriesModelForecast(
    val modelId: String,
    val labelId: String,
    val labelEn: String,
    val stepCloses: DoubleArray,
    val bullProbability: Double,
    val rmsePct: Double
)

data class TimeSeriesEnsembleSummary(
    val arimaNextClose: Double,
    val arimaBullProbPct: Int,
    val prophetNextClose: Double,
    val prophetBullProbPct: Int,
    val linearNextClose: Double,
    val polynomialNextClose: Double,
    val regressionBullProbPct: Int,
    val lstmNextClose: Double,
    val lstmBullProbPct: Int,
    val transformerNextClose: Double,
    val transformerBullProbPct: Int,
    val ensembleStepCloses: DoubleArray,
    val ensembleBullProb: Double,
    val summaryId: String,
    val summaryEn: String
)

/**
 * Multi-Architecture Time-Series & Sequence Forecasting Ensemble for Candlestick Projection:
 *   1. ARIMA (AR(2) + I(1) + MA(1))
 *   2. Prophet (by Meta)-style Piecewise Trend + Fourier Seasonality + Event Shock Regressor
 *   3. Linear & Ridge-Regularized Polynomial Regression (Degree-1 & Degree-2)
 *   4. LSTM (Long Short-Term Memory) gated sequence recurrence
 *   5. Transformer Causal Scaled Dot-Product Self-Attention sequence model
 *
 * All calculations run strictly causally on historical bars `0..n-1` with zero look-ahead leakage.
 */
object TimeSeriesForecastEnsemble {

    fun forecast(
        candles: List<Candle>,
        atr14: Double,
        horizon: Int = 5,
        language: AppLanguage = AppLanguage.ID
    ): TimeSeriesEnsembleSummary {
        val safeHorizon = horizon.coerceIn(1, 10)
        val clean = candles.mapNotNull { c ->
            val close = c.close.takeIf { it.isFinite() && it > 0.0 } ?: return@mapNotNull null
            val open = c.open.takeIf { it.isFinite() && it > 0.0 } ?: close
            val high = c.high.takeIf { it.isFinite() && it > 0.0 }?.let { max(it, max(open, close)) } ?: max(open, close)
            val low = c.low.takeIf { it.isFinite() && it > 0.0 }?.let { min(it, min(open, close)) } ?: min(open, close)
            Candle(c.timestampMillis, c.label, open, high, low, close, max(0L, c.volume))
        }
        if (clean.size < 4) {
            val anchor = clean.lastOrNull()?.close ?: 100.0
            val flat = DoubleArray(safeHorizon) { anchor }
            return TimeSeriesEnsembleSummary(
                arimaNextClose = anchor,
                arimaBullProbPct = 50,
                prophetNextClose = anchor,
                prophetBullProbPct = 50,
                linearNextClose = anchor,
                polynomialNextClose = anchor,
                regressionBullProbPct = 50,
                lstmNextClose = anchor,
                lstmBullProbPct = 50,
                transformerNextClose = anchor,
                transformerBullProbPct = 50,
                ensembleStepCloses = flat,
                ensembleBullProb = 0.50,
                summaryId = "ARIMA, Prophet, Regresi Linear/Polinomial, LSTM & Transformer menimbang fase konsolidasi.",
                summaryEn = "ARIMA, Prophet, Linear/Polynomial Regression, LSTM & Transformer reflect short-history consolidation."
            )
        }

        val lastClose = clean.last().close
        val finiteAtr = atr14.takeIf { it.isFinite() && it > 0.0 } ?: 0.0
        val safeAtr = max(finiteAtr, lastClose * 0.006)

        val arima = runArima211(clean, safeAtr, safeHorizon)
        val prophet = runProphetDecomposed(clean, safeAtr, safeHorizon)
        val (linearFc, polyFc) = runLinearAndPolynomialRegression(clean, safeAtr, safeHorizon)
        val lstm = runLstmSequence(clean, safeAtr, safeHorizon)
        val transformer = runTransformerAttention(clean, safeAtr, safeHorizon)

        // Inverse-RMSE + architecture weights (stabilized so no single unstable fit dominates)
        val models = listOf(arima, prophet, linearFc, polyFc, lstm, transformer)
        val archPriors = doubleArrayOf(0.19, 0.17, 0.12, 0.12, 0.20, 0.20)
        val weights = DoubleArray(models.size) { i ->
            val errPenalty = 1.0 / (0.6 + models[i].rmsePct.coerceIn(0.2, 8.0))
            archPriors[i] * (0.55 + 0.45 * errPenalty)
        }
        val wSum = weights.sum().coerceAtLeast(1e-6)
        for (i in weights.indices) weights[i] /= wSum

        val blendedSteps = DoubleArray(safeHorizon) { idx ->
            val h = idx + 1
            var acc = 0.0
            for (mIdx in models.indices) {
                acc += weights[mIdx] * models[mIdx].stepCloses[idx]
            }
            // Clamp multi-step deviation within realistic +-4.2 * ATR cone
            val maxDev = safeAtr * (2.2 + 0.55 * h)
            acc.coerceIn(max(1e-4, lastClose - maxDev), lastClose + maxDev)
        }

        var blendedProb = 0.0
        for (mIdx in models.indices) {
            blendedProb += weights[mIdx] * models[mIdx].bullProbability
        }
        blendedProb = blendedProb.coerceIn(0.16, 0.84)

        val regProbPct = (((linearFc.bullProbability + polyFc.bullProbability) * 0.5) * 100.0)
            .roundToInt().coerceIn(15, 85)
        val arimaPct = (arima.bullProbability * 100.0).roundToInt().coerceIn(15, 85)
        val prophetPct = (prophet.bullProbability * 100.0).roundToInt().coerceIn(15, 85)
        val lstmPct = (lstm.bullProbability * 100.0).roundToInt().coerceIn(15, 85)
        val transPct = (transformer.bullProbability * 100.0).roundToInt().coerceIn(15, 85)

        val summaryId = String.format(
            Locale.US,
            "Ansambel deret waktu & sekuens: ARIMA %d%%, Prophet %d%%, Regresi Linear/Polinomial %d%%, LSTM %d%%, Transformer %d%%.",
            arimaPct, prophetPct, regProbPct, lstmPct, transPct
        )
        val summaryEn = String.format(
            Locale.US,
            "Time-series & sequence ensemble: ARIMA %d%%, Prophet %d%%, Linear/Polynomial %d%%, LSTM %d%%, Transformer %d%%.",
            arimaPct, prophetPct, regProbPct, lstmPct, transPct
        )

        return TimeSeriesEnsembleSummary(
            arimaNextClose = arima.stepCloses.first(),
            arimaBullProbPct = arimaPct,
            prophetNextClose = prophet.stepCloses.first(),
            prophetBullProbPct = prophetPct,
            linearNextClose = linearFc.stepCloses.first(),
            polynomialNextClose = polyFc.stepCloses.first(),
            regressionBullProbPct = regProbPct,
            lstmNextClose = lstm.stepCloses.first(),
            lstmBullProbPct = lstmPct,
            transformerNextClose = transformer.stepCloses.first(),
            transformerBullProbPct = transPct,
            ensembleStepCloses = blendedSteps,
            ensembleBullProb = blendedProb,
            summaryId = summaryId,
            summaryEn = summaryEn
        )
    }

    /**
     * ARIMA(2,1,1): First-differenced log-returns I(1), Ridge-fitted AR(2), plus damped MA(1) innovation term.
     */
    private fun runArima211(
        candles: List<Candle>,
        atr14: Double,
        horizon: Int
    ): TimeSeriesModelForecast {
        val closes = candles.takeLast(min(candles.size, 45)).map { it.close }
        val diffs = DoubleArray(closes.size - 1) { i ->
            ln(max(closes[i + 1], 1e-8) / max(closes[i], 1e-8)).coerceIn(-0.18, 0.18)
        }
        val m = diffs.size
        val meanD = diffs.average()

        // Yule-Walker damped ridge AR(2)
        var gamma0 = 1e-6
        var gamma1 = 0.0
        var gamma2 = 0.0
        for (t in diffs.indices) {
            val dt = diffs[t] - meanD
            gamma0 += dt * dt
            if (t >= 1) gamma1 += dt * (diffs[t - 1] - meanD)
            if (t >= 2) gamma2 += dt * (diffs[t - 2] - meanD)
        }
        val r1 = (gamma1 / (gamma0 + 1e-5)).coerceIn(-0.65, 0.65)
        val r2 = (gamma2 / (gamma0 + 1e-5)).coerceIn(-0.55, 0.55)
        val denom = max(0.25, 1.0 - r1 * r1)
        val phi1 = ((r1 * (1.0 - r2)) / denom).coerceIn(-0.55, 0.55)
        val phi2 = ((r2 - r1 * r1) / denom).coerceIn(-0.40, 0.40)

        // Causal innovation error series for MA(1)
        var prevErr = 0.0
        var sqErrSum = 0.0
        var errCount = 0
        val theta1 = (-0.28 * r1).coerceIn(-0.35, 0.35)
        for (t in 2 until m) {
            val d1 = diffs[t - 1] - meanD
            val d2 = diffs[t - 2] - meanD
            val pred = meanD * 0.5 + phi1 * d1 + phi2 * d2 + theta1 * prevErr
            val err = (diffs[t] - pred).coerceIn(-0.10, 0.10)
            sqErrSum += err * err
            errCount++
            prevErr = err
        }

        val lastClose = closes.last()
        var lag1 = diffs.last() - meanD
        var lag2 = if (m >= 2) diffs[m - 2] - meanD else 0.0
        var maErr = prevErr
        var runningLog = ln(lastClose)
        val steps = DoubleArray(horizon) { h ->
            val driftCenter = (meanD * 0.45) * 0.85.pow(h)
            val predDiff = (driftCenter + phi1 * lag1 + phi2 * lag2 + theta1 * maErr).coerceIn(-0.06, 0.06)
            runningLog += predDiff
            lag2 = lag1
            lag1 = predDiff - driftCenter
            maErr = 0.0 // MA(1) decays after h=1
            exp(runningLog).coerceAtLeast(1e-4)
        }

        val step1Pct = (steps.first() - lastClose) / max(atr14, 1e-6)
        val bullProb = sigmoid(step1Pct * 1.35).coerceIn(0.18, 0.82)
        val rmsePct = if (errCount > 0) sqrt(sqErrSum / errCount) * 100.0 else 1.8
        return TimeSeriesModelForecast(
            modelId = "ARIMA_211",
            labelId = "ARIMA(2,1,1)",
            labelEn = "ARIMA(2,1,1)",
            stepCloses = steps,
            bullProbability = bullProb,
            rmsePct = rmsePct
        )
    }

    /**
     * Prophet (by Meta)-style additive decomposition:
     *   y(t) = g(t) piecewise-linear changepoint trend
     *        + s(t) 2-harmonic Fourier seasonality (period = 5 bars)
     *        + h(t) recent volatility/shock holiday-like impulse decay
     */
    private fun runProphetDecomposed(
        candles: List<Candle>,
        atr14: Double,
        horizon: Int
    ): TimeSeriesModelForecast {
        val win = candles.takeLast(min(candles.size, 30))
        val n = win.size
        val y = DoubleArray(n) { win[it].close }
        val split = max(2, n / 2)

        // Two-piece continuous linear trend with L1 slope regularization around recent half
        val earlySlope = linearSlope(y, 0, split)
        val lateSlope = linearSlope(y, max(0, split - 1), n)
        // L1 soft-thresholding changepoint delta
        val rawDelta = lateSlope - earlySlope
        val dampThreshold = atr14 * 0.05
        val regDelta = when {
            rawDelta > dampThreshold -> (rawDelta - dampThreshold) * 0.65
            rawDelta < -dampThreshold -> (rawDelta + dampThreshold) * 0.65
            else -> 0.0
        }
        val effectiveSlope = (earlySlope * 0.35 + (earlySlope + regDelta) * 0.65)
            .coerceIn(-atr14 * 0.55, atr14 * 0.55)

        val anchorLevel = y.last()
        val trendMidLevel = y.average()
        val trendEndLevel = trendMidLevel + effectiveSlope * ((n - 1) / 2.0)
        // Detrended residuals -> fit 2-harmonic Fourier seasonality (period = 5 bars)
        val period = 5.0
        var c1 = 0.0; var s1 = 0.0; var c2 = 0.0; var s2 = 0.0
        var sqResid = 0.0
        for (i in 0 until n) {
            val trendAtI = trendEndLevel - effectiveSlope * (n - 1 - i)
            val resid = y[i] - trendAtI
            val ang1 = 2.0 * PI * i / period
            val ang2 = 4.0 * PI * i / period
            c1 += resid * cos(ang1)
            s1 += resid * sin(ang1)
            c2 += resid * cos(ang2)
            s2 += resid * sin(ang2)
        }
        val norm = max(1.0, n / 2.0)
        val a1 = (c1 / norm).coerceIn(-atr14 * 0.45, atr14 * 0.45)
        val b1 = (s1 / norm).coerceIn(-atr14 * 0.45, atr14 * 0.45)
        val a2 = (c2 / norm).coerceIn(-atr14 * 0.25, atr14 * 0.25)
        val b2 = (s2 / norm).coerceIn(-atr14 * 0.25, atr14 * 0.25)

        val baseSeasonalNow = a1 * cos(2.0 * PI * (n - 1) / period) + b1 * sin(2.0 * PI * (n - 1) / period) +
            a2 * cos(4.0 * PI * (n - 1) / period) + b2 * sin(4.0 * PI * (n - 1) / period)
        for (i in 0 until n) {
            val trendAtI = trendEndLevel - effectiveSlope * (n - 1 - i)
            val sAtI = a1 * cos(2.0 * PI * i / period) + b1 * sin(2.0 * PI * i / period) +
                a2 * cos(4.0 * PI * i / period) + b2 * sin(4.0 * PI * i / period)
            val errPct = abs(y[i] - (trendAtI + sAtI)) / max(y[i], 1e-6) * 100.0
            sqResid += errPct * errPct
        }

        // Event/shock regressor h(t): recent bar surprise reversion vs momentum continuation
        val prevClose = win[n - 2].close
        val shockPct = ((anchorLevel - prevClose) / max(atr14, 1e-6)).coerceIn(-2.0, 2.0)
        val eventImpulse = shockPct * atr14 * 0.14

        val steps = DoubleArray(horizon) { idx ->
            val h = idx + 1
            val futureIdx = (n - 1) + h
            val seasonalH = a1 * cos(2.0 * PI * futureIdx / period) + b1 * sin(2.0 * PI * futureIdx / period) +
                a2 * cos(4.0 * PI * futureIdx / period) + b2 * sin(4.0 * PI * futureIdx / period)
            val deltaSeasonal = (seasonalH - baseSeasonalNow) * 0.45 * 0.85.pow(h - 1)
            val trendH = effectiveSlope * h * 0.82.pow((h - 1) * 0.4)
            val shockH = eventImpulse * 0.55.pow(h - 1)
            (anchorLevel + trendH + deltaSeasonal + shockH).coerceAtLeast(1e-4)
        }

        val edgeNorm = (steps.first() - anchorLevel) / max(atr14, 1e-6)
        return TimeSeriesModelForecast(
            modelId = "PROPHET",
            labelId = "Prophet (Trend + Fourier)",
            labelEn = "Prophet (Trend + Fourier)",
            stepCloses = steps,
            bullProbability = sigmoid(edgeNorm * 1.45).coerceIn(0.18, 0.82),
            rmsePct = sqrt(sqResid / max(1, n)).coerceIn(0.3, 8.0)
        )
    }

    /**
     * OLS Linear Regression (degree-1) & Ridge-regularized Quadratic Polynomial Regression (degree-2).
     */
    private fun runLinearAndPolynomialRegression(
        candles: List<Candle>,
        atr14: Double,
        horizon: Int
    ): Pair<TimeSeriesModelForecast, TimeSeriesModelForecast> {
        val win = candles.takeLast(min(candles.size, 22))
        val n = win.size
        val y = DoubleArray(n) { win[it].close }
        val lastClose = y.last()

        // Standardized x in [-1, +1] for numerical stability
        val x = DoubleArray(n) { i ->
            if (n <= 1) 0.0 else (2.0 * i / (n - 1).toDouble()) - 1.0
        }
        val stepDx = if (n <= 1) 0.1 else 2.0 / (n - 1).toDouble()

        // 1. Linear OLS: y = b0 + b1 * x
        val mx = x.average()
        val my = y.average()
        var sxx = 0.0; var sxy = 0.0
        for (i in 0 until n) {
            val dx = x[i] - mx
            sxx += dx * dx
            sxy += dx * (y[i] - my)
        }
        val b1 = if (sxx > 1e-9) sxy / sxx else 0.0
        val b0 = my - b1 * mx
        var linSqPct = 0.0
        for (i in 0 until n) {
            val e = (y[i] - (b0 + b1 * x[i])) / max(y[i], 1e-6) * 100.0
            linSqPct += e * e
        }
        val linSteps = DoubleArray(horizon) { idx ->
            val h = idx + 1
            val predAbs = b0 + b1 * (1.0 + stepDx * h)
            val delta = ((predAbs - lastClose) * 0.55 + (b1 * stepDx * h) * 0.45)
                .coerceIn(-atr14 * (1.2 + 0.4 * h), atr14 * (1.2 + 0.4 * h))
            (lastClose + delta).coerceAtLeast(1e-4)
        }
        val linForecast = TimeSeriesModelForecast(
            modelId = "LINEAR_REG",
            labelId = "Regresi Linear",
            labelEn = "Linear Regression",
            stepCloses = linSteps,
            bullProbability = sigmoid(((linSteps.first() - lastClose) / max(atr14, 1e-6)) * 1.3).coerceIn(0.18, 0.82),
            rmsePct = sqrt(linSqPct / max(1, n)).coerceIn(0.3, 8.0)
        )

        // 2. Ridge Polynomial Regression (degree-2): y = a0 + a1*x + a2*x^2
        var sum1 = n.toDouble()
        var sumX = 0.0; var sumX2 = 0.0; var sumX3 = 0.0; var sumX4 = 0.0
        var sumY = 0.0; var sumXY = 0.0; var sumX2Y = 0.0
        for (i in 0 until n) {
            val xi = x[i]
            val x2 = xi * xi
            sumX += xi
            sumX2 += x2
            sumX3 += x2 * xi
            sumX4 += x2 * x2
            sumY += y[i]
            sumXY += xi * y[i]
            sumX2Y += x2 * y[i]
        }
        val ridge = 0.35
        val mat = arrayOf(
            doubleArrayOf(sum1, sumX, sumX2),
            doubleArrayOf(sumX, sumX2 + ridge, sumX3),
            doubleArrayOf(sumX2, sumX3, sumX4 + ridge * 2.5)
        )
        val rhs = doubleArrayOf(sumY, sumXY, sumX2Y)
        val coeffs = solve3x3(mat, rhs) ?: doubleArrayOf(b0, b1, 0.0)
        var polySqPct = 0.0
        for (i in 0 until n) {
            val xi = x[i]
            val pred = coeffs[0] + coeffs[1] * xi + coeffs[2] * xi * xi
            val e = (y[i] - pred) / max(y[i], 1e-6) * 100.0
            polySqPct += e * e
        }
        val polySteps = DoubleArray(horizon) { idx ->
            val h = idx + 1
            val xFuture = 1.0 + stepDx * min(h, 4) * 0.72
            val polyPred = coeffs[0] + coeffs[1] * xFuture + coeffs[2] * xFuture * xFuture
            val rawDelta = polyPred - lastClose
            val capped = (rawDelta * 0.65).coerceIn(-atr14 * (1.3 + 0.45 * h), atr14 * (1.3 + 0.45 * h))
            (lastClose + capped).coerceAtLeast(1e-4)
        }
        val polyForecast = TimeSeriesModelForecast(
            modelId = "POLY_REG",
            labelId = "Regresi Polinomial",
            labelEn = "Polynomial Regression",
            stepCloses = polySteps,
            bullProbability = sigmoid(((polySteps.first() - lastClose) / max(atr14, 1e-6)) * 1.35).coerceIn(0.18, 0.82),
            rmsePct = sqrt(polySqPct / max(1, n)).coerceIn(0.3, 8.0)
        )

        return linForecast to polyForecast
    }

    /**
     * LSTM (Long Short-Term Memory) gated sequence evaluator over normalized 4D candle states.
     */
    private fun runLstmSequence(
        candles: List<Candle>,
        atr14: Double,
        horizon: Int
    ): TimeSeriesModelForecast {
        val win = candles.takeLast(min(candles.size, 24))
        val n = win.size
        val lastClose = win.last().close
        val avgVol = win.map { max(1.0, it.volume.toDouble()) }.average().coerceAtLeast(1.0)

        var h0 = 0.0; var h1 = 0.0
        var c0 = 0.0; var c1 = 0.0
        var lstmSqErrPct = 0.0
        var lstmErrCount = 0

        for (i in 1 until n) {
            val prev = win[i - 1]
            val cur = win[i]
            val retNorm = ((cur.close - prev.close) / max(atr14, 1e-6)).coerceIn(-2.0, 2.0)
            val range = max(cur.high - cur.low, cur.close * 0.001)
            val clv = ((2.0 * cur.close - cur.high - cur.low) / range).coerceIn(-1.0, 1.0)
            val bodySigned = ((cur.close - cur.open) / range).coerceIn(-1.0, 1.0)
            val volZ = ((cur.volume.toDouble() / avgVol) - 1.0).coerceIn(-1.0, 2.0)

            // Forget gate f_t, Input gate i_t, Candidate g_t, Output gate o_t
            val f0 = sigmoid(0.75 + 0.35 * retNorm - 0.15 * abs(volZ) + 0.20 * h0)
            val f1 = sigmoid(0.65 - 0.25 * clv + 0.18 * h1)
            val in0 = sigmoid(-0.15 + 0.65 * abs(retNorm) + 0.35 * volZ + 0.20 * h0)
            val in1 = sigmoid(-0.10 + 0.55 * abs(clv) + 0.25 * bodySigned + 0.15 * h1)
            val g0 = tanh(0.85 * retNorm + 0.55 * clv + 0.30 * bodySigned + 0.22 * h0)
            val g1 = tanh(0.40 * retNorm + 0.60 * bodySigned + 0.35 * (volZ * retNorm) + 0.18 * h1)

            c0 = (f0 * c0 + in0 * g0).coerceIn(-2.5, 2.5)
            c1 = (f1 * c1 + in1 * g1).coerceIn(-2.5, 2.5)

            val o0 = sigmoid(0.30 + 0.40 * volZ + 0.25 * retNorm)
            val o1 = sigmoid(0.25 + 0.45 * clv + 0.20 * h0)
            h0 = o0 * tanh(c0)
            h1 = o1 * tanh(c1)

            // Causal 1-step rolling walk-forward error (predicts bar i+1 using state at bar i only)
            if (i >= 3 && i + 1 < n) {
                val stepLogit = (1.35 * h0 + 0.95 * h1).coerceIn(-2.2, 2.2)
                val predNextClose = max(1e-4, cur.close + tanh(stepLogit * 0.75) * atr14 * 0.62)
                val actualNext = win[i + 1].close
                val errPct = (abs(actualNext - predNextClose) / max(actualNext, 1e-6)) * 100.0
                lstmSqErrPct += errPct * errPct
                lstmErrCount++
            }
        }

        val lstmLogit = (1.35 * h0 + 0.95 * h1).coerceIn(-2.2, 2.2)
        val bullProb = sigmoid(lstmLogit).coerceIn(0.18, 0.82)
        val drift1 = tanh(lstmLogit * 0.75) * atr14 * 0.62
        val lstmRmsePct = if (lstmErrCount > 0) {
            sqrt(lstmSqErrPct / lstmErrCount).coerceIn(0.35, 8.0)
        } else {
            ((atr14 / max(lastClose, 1e-6)) * 100.0).coerceIn(0.45, 6.0)
        }

        var cur = lastClose
        val steps = DoubleArray(horizon) { idx ->
            cur = max(1e-4, cur + drift1 * 0.76.pow(idx))
            cur
        }
        return TimeSeriesModelForecast(
            modelId = "LSTM",
            labelId = "LSTM (Memori Sekuens)",
            labelEn = "LSTM (Sequence Memory)",
            stepCloses = steps,
            bullProbability = bullProb,
            rmsePct = lstmRmsePct
        )
    }

    /**
     * Causal Transformer Self-Attention Forecaster:
     * Embeds trailing K candle states + sinusoidal positional encodings, computes softmax(Q·K^T / sqrt(d)) * V,
     * followed by residual LayerNorm & FFN directional projection, plus strictly causal rolling RMSE.
     */
    private fun runTransformerAttention(
        candles: List<Candle>,
        atr14: Double,
        horizon: Int
    ): TimeSeriesModelForecast {
        val win = candles.takeLast(min(candles.size, 14))
        val m = win.size
        val lastClose = win.last().close
        val d = 4
        val tokens = Array(m) { i ->
            val prevC = if (i == 0) win[0].open else win[i - 1].close
            val cur = win[i]
            val ret = ((cur.close - prevC) / max(atr14, 1e-6)).coerceIn(-2.0, 2.0)
            val rng = max(cur.high - cur.low, cur.close * 0.001)
            val clv = ((2.0 * cur.close - cur.high - cur.low) / rng).coerceIn(-1.0, 1.0)
            val body = ((cur.close - cur.open) / rng).coerceIn(-1.0, 1.0)
            val posSin = sin(i.toDouble() / 3.2) * 0.35
            doubleArrayOf(ret, clv, body, posSin)
        }

        fun causalAttentionScoreZ(endInclusive: Int): Double {
            val q = tokens[endInclusive]
            val count = endInclusive + 1
            val l = DoubleArray(count) { j ->
                var dot = 0.0
                for (k in 0 until d) dot += q[k] * tokens[j][k]
                val recencyBias = (j.toDouble() / max(1, count - 1)) * 0.45
                (dot / sqrt(d.toDouble())) + recencyBias
            }
            val w = softMax(l)
            val ctx = DoubleArray(d)
            for (j in 0 until count) {
                val wj = w[j]
                for (k in 0 until d) ctx[k] += wj * tokens[j][k]
            }
            val res0 = 0.55 * q[0] + 0.45 * ctx[0]
            val res1 = 0.55 * q[1] + 0.45 * ctx[1]
            val res2 = 0.55 * q[2] + 0.45 * ctx[2]
            return (0.95 * res0 + 0.65 * res1 + 0.50 * res2).coerceIn(-2.2, 2.2)
        }

        // Strictly causal rolling 1-step walk-forward RMSE over historical bars
        var trSqErrPct = 0.0
        var trErrCount = 0
        val evalStart = max(2, m - 7)
        for (t in evalStart until (m - 1)) {
            val zt = causalAttentionScoreZ(t)
            val predNext = max(1e-4, win[t].close + tanh(zt * 0.72) * atr14 * 0.60)
            val actualNext = win[t + 1].close
            val errPct = (abs(actualNext - predNext) / max(actualNext, 1e-6)) * 100.0
            trSqErrPct += errPct * errPct
            trErrCount++
        }

        val scoreZ = causalAttentionScoreZ(m - 1)
        val bullProb = sigmoid(scoreZ).coerceIn(0.18, 0.82)
        val stepDrift = tanh(scoreZ * 0.72) * atr14 * 0.60
        val trRmsePct = if (trErrCount > 0) {
            sqrt(trSqErrPct / trErrCount).coerceIn(0.35, 8.0)
        } else {
            ((atr14 / max(lastClose, 1e-6)) * 100.0).coerceIn(0.45, 6.0)
        }

        var running = lastClose
        val steps = DoubleArray(horizon) { idx ->
            running = max(1e-4, running + stepDrift * 0.78.pow(idx))
            running
        }
        return TimeSeriesModelForecast(
            modelId = "TRANSFORMER",
            labelId = "Transformer (Self-Attention)",
            labelEn = "Transformer (Self-Attention)",
            stepCloses = steps,
            bullProbability = bullProb,
            rmsePct = trRmsePct
        )
    }

    private fun linearSlope(arr: DoubleArray, start: Int, endExclusive: Int): Double {
        val len = endExclusive - start
        if (len <= 1) return 0.0
        var sx = 0.0; var sy = 0.0
        for (i in 0 until len) {
            sx += i.toDouble()
            sy += arr[start + i]
        }
        val mx = sx / len; val my = sy / len
        var num = 0.0; var den = 0.0
        for (i in 0 until len) {
            val dx = i.toDouble() - mx
            num += dx * (arr[start + i] - my)
            den += dx * dx
        }
        return if (den > 1e-9) num / den else 0.0
    }

    private fun solve3x3(a: Array<DoubleArray>, b: DoubleArray): DoubleArray? {
        val m = Array(3) { r -> doubleArrayOf(a[r][0], a[r][1], a[r][2], b[r]) }
        for (col in 0 until 3) {
            var pivot = col
            for (row in (col + 1) until 3) {
                if (abs(m[row][col]) > abs(m[pivot][col])) pivot = row
            }
            if (abs(m[pivot][col]) < 1e-9) return null
            val tmp = m[col]; m[col] = m[pivot]; m[pivot] = tmp
            val div = m[col][col]
            for (c in col..3) m[col][c] /= div
            for (row in 0 until 3) {
                if (row == col) continue
                val factor = m[row][col]
                for (c in col..3) m[row][c] -= factor * m[col][c]
            }
        }
        return doubleArrayOf(m[0][3], m[1][3], m[2][3])
    }

    private fun softMax(logits: DoubleArray): DoubleArray {
        val maxV = logits.maxOrNull() ?: 0.0
        var sum = 0.0
        val exps = DoubleArray(logits.size) { i ->
            exp((logits[i] - maxV).coerceIn(-12.0, 12.0)).also { sum += it }
        }
        val denom = max(sum, 1e-8)
        return DoubleArray(logits.size) { i -> exps[i] / denom }
    }

    private fun sigmoid(z: Double): Double = 1.0 / (1.0 + exp(-z.coerceIn(-10.0, 10.0)))
}
