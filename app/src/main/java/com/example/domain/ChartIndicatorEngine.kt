package com.example.domain

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

data class BollingerBandsSeries(
    val upper: DoubleArray,
    val middle: DoubleArray,
    val lower: DoubleArray
)

data class AtrTrailingStopSeries(
    val stopValues: DoubleArray,
    val isBullishTrend: BooleanArray
)

data class RsiSeries(
    val values: DoubleArray
)

data class MacdSeries(
    val macdLine: DoubleArray,
    val signalLine: DoubleArray,
    val histogram: DoubleArray
)

data class ChartIndicatorBundle(
    val bollinger: BollingerBandsSeries,
    val atrTrailingStop: AtrTrailingStopSeries,
    val rsi: RsiSeries,
    val macd: MacdSeries
)

/**
 * Fast, allocation-conscious O(N) quantitative indicator engine for native Compose chart
 * overlays (Bollinger Bands, ATR Trailing Stop) and synchronized oscillator sub-panels (RSI, MACD).
 * Every array strictly matches the input candle list size and uses Double.NaN only where warmup
 * bars do not yet exist, guarding all outputs against Inf/NaN propagation.
 */
object ChartIndicatorEngine {

    fun computeAll(
        candles: List<Candle>,
        bollingerPeriod: Int = 20,
        bollingerStdDev: Double = 2.0,
        atrPeriod: Int = 14,
        atrMultiplier: Double = 2.5,
        rsiPeriod: Int = 14,
        macdFast: Int = 12,
        macdSlow: Int = 26,
        macdSignal: Int = 9
    ): ChartIndicatorBundle {
        return ChartIndicatorBundle(
            bollinger = computeBollingerBands(candles, bollingerPeriod, bollingerStdDev),
            atrTrailingStop = computeAtrTrailingStop(candles, atrPeriod, atrMultiplier),
            rsi = computeRsiSeries(candles, rsiPeriod),
            macd = computeMacdSeries(candles, macdFast, macdSlow, macdSignal)
        )
    }

    fun computeBollingerBands(
        candles: List<Candle>,
        period: Int = 20,
        stdDevMultiplier: Double = 2.0
    ): BollingerBandsSeries {
        val n = candles.size
        if (n == 0) {
            return BollingerBandsSeries(DoubleArray(0), DoubleArray(0), DoubleArray(0))
        }
        val p = period.coerceAtLeast(2)
        val upper = DoubleArray(n) { Double.NaN }
        val middle = DoubleArray(n) { Double.NaN }
        val lower = DoubleArray(n) { Double.NaN }

        var rollingSum = 0.0
        var rollingSqSum = 0.0
        for (i in 0 until n) {
            val c = candles[i].close
            if (!c.isFinite()) continue
            rollingSum += c
            rollingSqSum += c * c
            if (i >= p) {
                val old = candles[i - p].close
                if (old.isFinite()) {
                    rollingSum -= old
                    rollingSqSum -= old * old
                }
            }
            val windowCount = min(i + 1, p)
            if (windowCount >= 2) {
                val sma = rollingSum / windowCount
                val variance = ((rollingSqSum / windowCount) - (sma * sma)).coerceAtLeast(0.0)
                val std = sqrt(variance)
                if (sma.isFinite() && std.isFinite()) {
                    middle[i] = sma
                    upper[i] = sma + stdDevMultiplier * std
                    lower[i] = (sma - stdDevMultiplier * std).coerceAtLeast(1e-8)
                }
            }
        }
        return BollingerBandsSeries(upper = upper, middle = middle, lower = lower)
    }

    /**
     * Computes a ratcheting ATR Trailing Stop (SuperTrend / Chandelier hybrid):
     * - In bullish regimes, stop ratchets upward only (`max(prevStop, close - mult*ATR)`).
     * - In bearish regimes, stop ratchets downward only (`min(prevStop, close + mult*ATR)`).
     * - Flips regime cleanly when close crosses the active trailing stop.
     */
    fun computeAtrTrailingStop(
        candles: List<Candle>,
        period: Int = 14,
        multiplier: Double = 2.5
    ): AtrTrailingStopSeries {
        val n = candles.size
        if (n == 0) {
            return AtrTrailingStopSeries(DoubleArray(0), BooleanArray(0))
        }
        val p = period.coerceAtLeast(2)
        val mult = multiplier.coerceIn(0.5, 10.0)
        val atr = computeWilderAtr(candles, p)
        val stops = DoubleArray(n) { Double.NaN }
        val bullish = BooleanArray(n) { true }

        var isBull = true
        var prevStop = (candles[0].close - atr[0] * mult).coerceAtLeast(1e-8)
        stops[0] = prevStop
        bullish[0] = true

        for (i in 1 until n) {
            val c = candles[i].close
            val prevClose = candles[i - 1].close
            val step = atr[i] * mult
            if (!c.isFinite() || !step.isFinite()) {
                stops[i] = prevStop
                bullish[i] = isBull
                continue
            }
            val longStopCandidate = (c - step).coerceAtLeast(1e-8)
            val shortStopCandidate = (c + step).coerceAtLeast(1e-8)

            if (isBull) {
                if (c < prevStop) {
                    // Flip to bearish trailing stop
                    isBull = false
                    prevStop = shortStopCandidate
                } else {
                    prevStop = if (prevClose >= prevStop) max(prevStop, longStopCandidate) else longStopCandidate
                }
            } else {
                if (c > prevStop) {
                    // Flip to bullish trailing stop
                    isBull = true
                    prevStop = longStopCandidate
                } else {
                    prevStop = if (prevClose <= prevStop) min(prevStop, shortStopCandidate) else shortStopCandidate
                }
            }
            stops[i] = prevStop
            bullish[i] = isBull
        }
        return AtrTrailingStopSeries(stopValues = stops, isBullishTrend = bullish)
    }

    fun computeWilderAtr(candles: List<Candle>, period: Int = 14): DoubleArray {
        val n = candles.size
        if (n == 0) return DoubleArray(0)
        val p = period.coerceAtLeast(1)
        val tr = DoubleArray(n)
        for (i in 0 until n) {
            val h = candles[i].high
            val l = candles[i].low
            val hl = abs(h - l)
            tr[i] = if (i == 0) {
                hl
            } else {
                val pc = candles[i - 1].close
                max(hl, max(abs(h - pc), abs(l - pc)))
            }
        }
        val atr = DoubleArray(n)
        var running = 0.0
        for (i in 0 until n) {
            if (i < p) {
                running += tr[i]
                atr[i] = running / (i + 1)
            } else {
                atr[i] = ((atr[i - 1] * (p - 1)) + tr[i]) / p
            }
            if (!atr[i].isFinite() || atr[i] < 0.0) {
                atr[i] = abs(candles[i].high - candles[i].low).coerceAtLeast(1e-8)
            }
        }
        return atr
    }

    fun computeRsiSeries(candles: List<Candle>, period: Int = 14): RsiSeries {
        val n = candles.size
        if (n == 0) return RsiSeries(DoubleArray(0))
        val p = period.coerceAtLeast(2)
        val rsi = DoubleArray(n) { Double.NaN }
        if (n == 1) {
            rsi[0] = 50.0
            return RsiSeries(rsi)
        }

        var avgGain = 0.0
        var avgLoss = 0.0
        for (i in 1 until n) {
            val delta = candles[i].close - candles[i - 1].close
            val gain = if (delta > 0.0) delta else 0.0
            val loss = if (delta < 0.0) -delta else 0.0
            if (i <= p) {
                avgGain += gain
                avgLoss += loss
                if (i == p) {
                    avgGain /= p
                    avgLoss /= p
                    rsi[i] = rsiFromAverages(avgGain, avgLoss)
                } else {
                    // Progressive warmup estimate so short series still render smoothly
                    val g = avgGain / i
                    val l = avgLoss / i
                    rsi[i] = rsiFromAverages(g, l)
                }
            } else {
                avgGain = ((avgGain * (p - 1)) + gain) / p
                avgLoss = ((avgLoss * (p - 1)) + loss) / p
                rsi[i] = rsiFromAverages(avgGain, avgLoss)
            }
        }
        rsi[0] = rsi.getOrNull(1)?.takeIf { it.isFinite() } ?: 50.0
        return RsiSeries(rsi)
    }

    fun computeMacdSeries(
        candles: List<Candle>,
        fastPeriod: Int = 12,
        slowPeriod: Int = 26,
        signalPeriod: Int = 9
    ): MacdSeries {
        val n = candles.size
        if (n == 0) return MacdSeries(DoubleArray(0), DoubleArray(0), DoubleArray(0))
        val fast = computeEmaFromCloses(candles, fastPeriod.coerceAtLeast(2))
        val slow = computeEmaFromCloses(candles, slowPeriod.coerceAtLeast(fastPeriod + 1))
        val macd = DoubleArray(n) { i ->
            val v = fast[i] - slow[i]
            if (v.isFinite()) v else 0.0
        }
        val signal = computeEmaFromDoubles(macd, signalPeriod.coerceAtLeast(2))
        val hist = DoubleArray(n) { i ->
            val h = macd[i] - signal[i]
            if (h.isFinite()) h else 0.0
        }
        return MacdSeries(macdLine = macd, signalLine = signal, histogram = hist)
    }

    private fun rsiFromAverages(avgGain: Double, avgLoss: Double): Double {
        if (!avgGain.isFinite() || !avgLoss.isFinite()) return 50.0
        if (avgLoss <= 1e-12 && avgGain <= 1e-12) return 50.0
        if (avgLoss <= 1e-12) return 100.0
        val rs = avgGain / avgLoss
        return (100.0 - (100.0 / (1.0 + rs))).coerceIn(0.0, 100.0)
    }

    private fun computeEmaFromCloses(candles: List<Candle>, period: Int): DoubleArray {
        val closes = DoubleArray(candles.size) { candles[it].close }
        return computeEmaFromDoubles(closes, period)
    }

    private fun computeEmaFromDoubles(values: DoubleArray, period: Int): DoubleArray {
        val n = values.size
        if (n == 0) return DoubleArray(0)
        val k = 2.0 / (period + 1.0)
        val out = DoubleArray(n)
        var ema = if (values[0].isFinite()) values[0] else 0.0
        out[0] = ema
        for (i in 1 until n) {
            val v = if (values[i].isFinite()) values[i] else ema
            ema = v * k + ema * (1.0 - k)
            out[i] = ema
        }
        return out
    }
}
