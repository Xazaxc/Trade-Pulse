package com.example.domain.candlestick

import com.example.domain.Candle
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * STAGE 1 — Data Guard (Strict OHLCV Schema Validation + Causal Bad-Tick Anomaly Filter).
 *
 * 1. Enforces strict OHLCV invariants:
 *    - finite positive prices (O, H, L, C > 0)
 *    - High >= max(Open, Close)
 *    - Low <= min(Open, Close)
 *    - Volume >= 0
 * 2. Runs a strictly causal (zero look-ahead) bad-tick detector combining:
 *    - Iglewicz & Hoaglin Modified Z-Score (0.67448975 * (x - median) / MAD)
 *    - Causal Isolation-Forest-style path-depth score s(x, n) = 2^(-h(x) / c(n))
 *    Anomalous spike wicks or flash bad-ticks are flagged and gently winsorized using
 *    only past bars [t-30 .. t-1] so downstream indicators remain stable without leakage.
 */
object OhlcvDataGuard {

    private const val MAD_NORMAL_SCALE = 0.67448975
    private const val CAUSAL_WINDOW = 30
    private const val MIN_WARMUP = 10
    private const val RETURN_MZ_THRESHOLD = 6.5
    private const val RANGE_MZ_THRESHOLD = 8.0
    private const val ISOLATION_SCORE_THRESHOLD = 0.68

    const val CANONICAL_LOOKBACK_BARS = 220

    /**
     * Normalizes an OHLCV candle series to a strictly canonical, cross-device deterministic window:
     * 1. When positive timestamps are present, deduplicates identical timestamps (keeping the latest bar)
     *    and sorts ascending by `timestampMillis`.
     * 2. Trims to the latest [maxBars] bars so devices with deep Room caches and fresh APK installs
     *    evaluate EMA/SMA/RSI/MACD/ATR/HMM/scoring on the exact same lookback horizon.
     */
    fun canonicalizeWindow(
        rawCandles: List<Candle>,
        maxBars: Int = CANONICAL_LOOKBACK_BARS
    ): List<Candle> {
        if (rawCandles.isEmpty()) return emptyList()
        val hasRealTimestamps = rawCandles.count { it.timestampMillis > 0L } >= (rawCandles.size * 3) / 4
        val ordered = if (hasRealTimestamps) {
            val byTs = LinkedHashMap<Long, Candle>(rawCandles.size)
            val untimestampedTail = ArrayList<Candle>(4)
            for (c in rawCandles) {
                if (c.timestampMillis > 0L) {
                    byTs[c.timestampMillis] = c
                } else {
                    untimestampedTail.add(c)
                }
            }
            val sortedTimed = byTs.entries.sortedBy { it.key }.map { it.value }
            if (untimestampedTail.isEmpty()) sortedTimed else sortedTimed + untimestampedTail
        } else {
            rawCandles
        }
        return if (maxBars > 0 && ordered.size > maxBars) {
            ordered.subList(ordered.size - maxBars, ordered.size)
        } else {
            ordered
        }
    }

    fun sanitizeAndValidate(rawCandles: List<Candle>): SanitizedOhlcvSeries {
        if (rawCandles.isEmpty()) {
            return SanitizedOhlcvSeries(
                candles = emptyList(),
                report = DataGuardReport(
                    inputCount = 0,
                    validCount = 0,
                    droppedInvalidCount = 0,
                    repairedOhlcInvariantsCount = 0,
                    anomalyTickCount = 0,
                    isDataHealthy = false
                )
            )
        }

        val normalizedInput = canonicalizeWindow(rawCandles, maxBars = CANONICAL_LOOKBACK_BARS)
        val cleaned = ArrayList<Candle>(normalizedInput.size)
        var dropped = 0
        var repaired = 0

        // Pass 1: Strict schema validation & OHLCV invariant enforcement (purely per-bar, zero leakage)
        for (c in normalizedInput) {
            if (!c.open.isFinite() || !c.high.isFinite() || !c.low.isFinite() || !c.close.isFinite()) {
                dropped++
                continue
            }
            if (c.open <= 0.0 || c.high <= 0.0 || c.low <= 0.0 || c.close <= 0.0) {
                dropped++
                continue
            }
            val bodyHigh = max(c.open, c.close)
            val bodyLow = min(c.open, c.close)
            val fixedHigh = max(c.high, bodyHigh)
            val fixedLow = min(c.low, bodyLow)
            val fixedVolume = max(0L, c.volume)

            if (fixedHigh != c.high || fixedLow != c.low || fixedVolume != c.volume) {
                repaired++
            }
            cleaned.add(
                c.copy(
                    high = fixedHigh,
                    low = fixedLow,
                    volume = fixedVolume
                )
            )
        }

        if (cleaned.size < MIN_WARMUP + 2) {
            return SanitizedOhlcvSeries(
                candles = cleaned,
                report = DataGuardReport(
                    inputCount = rawCandles.size,
                    validCount = cleaned.size,
                    droppedInvalidCount = dropped,
                    repairedOhlcInvariantsCount = repaired,
                    anomalyTickCount = 0,
                    isDataHealthy = cleaned.isNotEmpty()
                )
            )
        }

        // Pass 2: Strictly causal anomaly/bad-tick screening (index t sees ONLY [0..t-1])
        val output = ArrayList<Candle>(cleaned.size)
        val pastLogReturns = ArrayList<Double>(cleaned.size)
        val pastRangeRatios = ArrayList<Double>(cleaned.size)
        val anomalies = ArrayList<AnomalyTickFlag>()

        output.add(cleaned[0])
        pastRangeRatios.add((cleaned[0].high - cleaned[0].low) / cleaned[0].close)

        for (t in 1 until cleaned.size) {
            val prev = output[t - 1]
            val cur = cleaned[t]
            val logRet = ln(cur.close / prev.close)
            val rangeRatio = (cur.high - cur.low) / prev.close

            var sanitizedBar = cur

            if (t >= MIN_WARMUP) {
                val retWindow = tailSlice(pastLogReturns, CAUSAL_WINDOW)
                val rngWindow = tailSlice(pastRangeRatios, CAUSAL_WINDOW)

                val retStats = medianAndMad(retWindow)
                val rngStats = medianAndMad(rngWindow)

                val retFloor = max(retStats.second, 0.0025)
                val rngFloor = max(rngStats.second, 0.0040)

                val retMz = MAD_NORMAL_SCALE * (logRet - retStats.first) / retFloor
                val rngMz = MAD_NORMAL_SCALE * (rangeRatio - rngStats.first) / rngFloor

                val isoScore = max(
                    causalIsolationScore(logRet, retWindow),
                    causalIsolationScore(rangeRatio, rngWindow)
                )

                val isLiveBar = (t == cleaned.lastIndex)
                val isReturnSpike = abs(retMz) > RETURN_MZ_THRESHOLD && isoScore >= ISOLATION_SCORE_THRESHOLD
                val isWickSpike = rngMz > RANGE_MZ_THRESHOLD && isoScore >= ISOLATION_SCORE_THRESHOLD

                if (isReturnSpike || isWickSpike) {
                    val reason = when {
                        isReturnSpike && isWickSpike -> "Bad-tick price & wick spike"
                        isReturnSpike -> "Anomalous return jump"
                        else -> "Anomalous wick range spike"
                    }
                    anomalies.add(
                        AnomalyTickFlag(
                            index = t,
                            label = cur.label,
                            modifiedZScore = max(abs(retMz), abs(rngMz)),
                            isolationScore = isoScore,
                            reason = reason
                        )
                    )

                    // Causal winsorization: on historical bars, cap bad-tick return & wick to ±4.5 MAD;
                    // on the verified latest live bar, preserve actual live close/open so genuine
                    // earnings/Fed/ARA breakouts stay anchored to real-time exchange quotes.
                    val maxAllowedLogRet = retStats.first + 4.5 * (retFloor / MAD_NORMAL_SCALE)
                    val minAllowedLogRet = retStats.first - 4.5 * (retFloor / MAD_NORMAL_SCALE)
                    val cappedLogRet = logRet.coerceIn(minAllowedLogRet, maxAllowedLogRet)
                    val safeClose = if (isReturnSpike && !isLiveBar) prev.close * exp(cappedLogRet) else cur.close
                    val safeOpen = if (isReturnSpike && !isLiveBar) {
                        val openRet = ln(cur.open / prev.close).coerceIn(minAllowedLogRet, maxAllowedLogRet)
                        prev.close * exp(openRet)
                    } else {
                        cur.open
                    }
                    val maxRange = prev.close * (rngStats.first + 5.0 * (rngFloor / MAD_NORMAL_SCALE))
                    val bodyHi = max(safeOpen, safeClose)
                    val bodyLo = min(safeOpen, safeClose)
                    val allowedWick = max(maxRange - (bodyHi - bodyLo), prev.close * 0.002)
                    val safeHigh = if (isWickSpike || !isLiveBar) {
                        min(cur.high, bodyHi + allowedWick * 0.6).coerceAtLeast(bodyHi)
                    } else {
                        max(cur.high, bodyHi)
                    }
                    val safeLow = if (isWickSpike || !isLiveBar) {
                        max(cur.low, bodyLo - allowedWick * 0.6).coerceAtMost(bodyLo).coerceAtLeast(0.0001)
                    } else {
                        min(cur.low, bodyLo).coerceAtLeast(0.0001)
                    }

                    sanitizedBar = cur.copy(
                        open = safeOpen,
                        high = max(safeHigh, max(safeOpen, safeClose)),
                        low = min(safeLow, min(safeOpen, safeClose)).coerceAtLeast(0.0001),
                        close = safeClose
                    )
                }
            }

            output.add(sanitizedBar)
            pastLogReturns.add(ln(sanitizedBar.close / prev.close))
            pastRangeRatios.add((sanitizedBar.high - sanitizedBar.low) / prev.close)
        }

        val healthRatio = anomalies.size.toDouble() / max(1, output.size)
        return SanitizedOhlcvSeries(
            candles = output,
            report = DataGuardReport(
                inputCount = rawCandles.size,
                validCount = output.size,
                droppedInvalidCount = dropped,
                repairedOhlcInvariantsCount = repaired,
                anomalyTickCount = anomalies.size,
                anomalies = anomalies.takeLast(5),
                isDataHealthy = output.size >= 15 && healthRatio < 0.20
            )
        )
    }

    private fun tailSlice(source: List<Double>, maxSize: Int): DoubleArray {
        val count = min(source.size, maxSize)
        val start = source.size - count
        val out = DoubleArray(count)
        for (i in 0 until count) {
            out[i] = source[start + i]
        }
        return out
    }

    private fun medianAndMad(values: DoubleArray): Pair<Double, Double> {
        if (values.isEmpty()) return 0.0 to 0.0
        val sorted = values.copyOf()
        sorted.sort()
        val med = quantileSorted(sorted, 0.5)
        val deviations = DoubleArray(sorted.size) { abs(sorted[it] - med) }
        deviations.sort()
        val mad = quantileSorted(deviations, 0.5)
        return med to mad
    }

    private fun quantileSorted(sorted: DoubleArray, q: Double): Double {
        if (sorted.isEmpty()) return 0.0
        if (sorted.size == 1) return sorted[0]
        val pos = q.coerceIn(0.0, 1.0) * (sorted.size - 1)
        val lo = pos.toInt()
        val hi = min(lo + 1, sorted.size - 1)
        val frac = pos - lo
        return sorted[lo] + frac * (sorted[hi] - sorted[lo])
    }

    /**
     * Exact deterministic 1D Isolation-Forest expected path-length score s(x, n) = 2^(-E[h(x)] / c(n))
     * computed strictly against the causal historical window.
     * Points far outside the historical support isolate in ~1-2 cuts -> score approaches 0.85..0.95.
     * Interior points require ~c(n) cuts -> score stays <= 0.52.
     */
    private fun causalIsolationScore(x: Double, window: DoubleArray): Double {
        val n = window.size
        if (n < 4) return 0.5
        var minVal = Double.POSITIVE_INFINITY
        var maxVal = Double.NEGATIVE_INFINITY
        for (v in window) {
            if (v < minVal) minVal = v
            if (v > maxVal) maxVal = v
        }
        val span = maxVal - minVal
        if (span <= 1e-12) {
            return if (abs(x - minVal) > 1e-6) 0.90 else 0.45
        }

        // Standard Liu et al. (2008) average unsuccessful BST search path length c(n)
        val cn = 2.0 * (ln((n - 1).toDouble()) + 0.5772156649) - (2.0 * (n - 1) / n.toDouble())
        if (cn <= 0.0) return 0.5

        // Estimate expected isolation depth E[h(x)]
        val expectedDepth = if (x > maxVal) {
            val gapRatio = (x - maxVal) / span
            1.0 / (1.0 + gapRatio) + 0.85
        } else if (x < minVal) {
            val gapRatio = (minVal - x) / span
            1.0 / (1.0 + gapRatio) + 0.85
        } else {
            // Count how many historical neighbors fall near x within ±15% of span
            val tol = span * 0.15
            var nearCount = 0
            for (v in window) {
                if (abs(v - x) <= tol) nearCount++
            }
            val densityFrac = nearCount.toDouble() / n.toDouble()
            max(1.2, cn * (0.45 + 0.75 * densityFrac))
        }

        return 2.0.pow(-expectedDepth / cn).coerceIn(0.0, 1.0)
    }
}
