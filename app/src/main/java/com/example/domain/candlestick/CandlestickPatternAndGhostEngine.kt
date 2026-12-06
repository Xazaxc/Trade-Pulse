package com.example.domain.candlestick

import com.example.domain.Candle
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

object CandlestickPatternAndGhostEngine {
    private const val CONE_Z_80 = 1.28155
    private const val DAMPING_PHI = 0.78

    /**
     * Context-aware textbook candlestick pattern classifier.
     * Enforces trend-context rules (e.g., Hammer in local downswing vs Hanging Man at peak,
     * Shooting Star at local peak vs Inverted Hammer in local downswing, true Three White Soldiers /
     * Three Black Crows opening inside prior body with bounded rejection wicks).
     */
    fun extractPatternAt(candles: List<Candle>, index: Int): PatternFeatureSnapshot {
        val c = candles[index]
        val prev = if (index >= 1) candles[index - 1] else c
        val prev2 = if (index >= 2) candles[index - 2] else prev
        val range = max(c.high - c.low, c.close * 5.0e-4)
        val body = abs(c.close - c.open)
        val bodyRatio = (body / range).coerceIn(0.0, 1.0)
        val upperWick = max(0.0, c.high - max(c.open, c.close))
        val lowerWick = max(0.0, min(c.open, c.close) - c.low)
        val isBull = c.close >= c.open

        val prevRange = max(prev.high - prev.low, prev.close * 5.0e-4)
        val prevBody = abs(prev.close - prev.open)
        val prevBodyRatio = (prevBody / prevRange).coerceIn(0.0, 1.0)
        val prevBull = prev.close >= prev.open

        val prev2Range = max(prev2.high - prev2.low, prev2.close * 5.0e-4)
        val prev2Body = abs(prev2.close - prev2.open)
        val prev2BodyRatio = (prev2Body / prev2Range).coerceIn(0.0, 1.0)
        val prev2Bull = prev2.close >= prev2.open

        // Local 5-bar trend context (strictly causal, zero allocations)
        val ctxStart = max(0, index - 5)
        var closeSum = 0.0
        var priorCount = 0
        for (idx in ctxStart until index) {
            closeSum += candles[idx].close
            priorCount++
        }
        val localAvgClose = if (priorCount > 0) closeSum / priorCount else c.open
        var localHigh = Double.NEGATIVE_INFINITY
        var localLow = Double.POSITIVE_INFINITY
        for (idx in ctxStart..index) {
            val h = candles[idx].high
            val l = candles[idx].low
            if (h > localHigh) localHigh = h
            if (l < localLow) localLow = l
        }
        val isLocalDownswing = index >= 2 && (prev.close < localAvgClose || c.low <= localLow * 1.004)
        val isLocalUpswing = index >= 2 && (prev.close > localAvgClose || c.high >= localHigh * 0.996)

        // 1. Three White Soldiers (opens inside or near prior body, closes progressively higher, small upper wicks)
        if (index >= 2 && prev2Bull && prevBull && isBull &&
            prev2BodyRatio >= 0.48 && prevBodyRatio >= 0.48 && bodyRatio >= 0.48 &&
            prev.close > prev2.close && c.close > prev.close &&
            prev.open >= prev2.open * 0.997 && c.open >= prev.open * 0.997 &&
            upperWick / range <= 0.34
        ) {
            return PatternFeatureSnapshot(
                "Three White Soldiers (Tiga Tentara Putih)",
                "Three White Soldiers",
                0.92,
                BanditStrategyArm.MARUBOZU_BREAKOUT
            )
        }

        // 2. Three Black Crows (opens inside or near prior body, closes progressively lower, small lower wicks)
        if (index >= 2 && !prev2Bull && !prevBull && !isBull &&
            prev2BodyRatio >= 0.48 && prevBodyRatio >= 0.48 && bodyRatio >= 0.48 &&
            prev.close < prev2.close && c.close < prev.close &&
            prev.open <= prev2.open * 1.003 && c.open <= prev.open * 1.003 &&
            lowerWick / range <= 0.34
        ) {
            return PatternFeatureSnapshot(
                "Three Black Crows (Tiga Gagak Hitam)",
                "Three Black Crows",
                -0.92,
                BanditStrategyArm.MARUBOZU_BREAKOUT
            )
        }

        // 3. Morning Star (bearish bar -> small indecision star -> strong bullish close above candle 1 midpoint)
        val prev2Mid = (prev2.open + prev2.close) / 2.0
        if (index >= 2 && !prev2Bull && prev2BodyRatio >= 0.46 &&
            prevBodyRatio <= 0.30 && isBull && bodyRatio >= 0.42 && c.close > prev2Mid
        ) {
            return PatternFeatureSnapshot(
                "Morning Star (Pembalikan Naik)",
                "Morning Star Reversal",
                0.86,
                BanditStrategyArm.HAMMER_REVERSAL
            )
        }

        // 4. Evening Star (bullish bar -> small indecision star -> strong bearish close below candle 1 midpoint)
        if (index >= 2 && prev2Bull && prev2BodyRatio >= 0.46 &&
            prevBodyRatio <= 0.30 && !isBull && bodyRatio >= 0.42 && c.close < prev2Mid
        ) {
            return PatternFeatureSnapshot(
                "Evening Star (Pembalikan Turun)",
                "Evening Star Reversal",
                -0.86,
                BanditStrategyArm.HAMMER_REVERSAL
            )
        }

        // 5. Bullish Engulfing (real body engulfs prior bearish body with meaningful conviction)
        if (index >= 1 && !prevBull && isBull &&
            bodyRatio >= 0.40 &&
            c.open <= prev.close * 1.0015 &&
            c.close >= prev.open * 0.9985 &&
            body > prevBody * 1.05
        ) {
            return PatternFeatureSnapshot(
                "Bullish Engulfing (Serapan Kuat)",
                "Bullish Engulfing",
                0.80,
                BanditStrategyArm.ENGULFING_MOMENTUM
            )
        }

        // 6. Bearish Engulfing (real body engulfs prior bullish body with meaningful conviction)
        if (index >= 1 && prevBull && !isBull &&
            bodyRatio >= 0.40 &&
            c.open >= prev.close * 0.9985 &&
            c.close <= prev.open * 1.0015 &&
            body > prevBody * 1.05
        ) {
            return PatternFeatureSnapshot(
                "Bearish Engulfing (Tekanan Jual)",
                "Bearish Engulfing",
                -0.80,
                BanditStrategyArm.ENGULFING_MOMENTUM
            )
        }

        // 7. Piercing Line / Dark Cloud Cover
        val prevMid = (prev.open + prev.close) / 2.0
        if (index >= 1 && !prevBull && isBull && prevBodyRatio >= 0.45 &&
            c.open <= prev.close && c.close > prevMid && c.close < prev.open
        ) {
            return PatternFeatureSnapshot(
                "Piercing Line (Pantulan Beli)",
                "Piercing Line",
                0.64,
                BanditStrategyArm.ENGULFING_MOMENTUM
            )
        }
        if (index >= 1 && prevBull && !isBull && prevBodyRatio >= 0.45 &&
            c.open >= prev.close && c.close < prevMid && c.close > prev.open
        ) {
            return PatternFeatureSnapshot(
                "Dark Cloud Cover (Penolakan Atas)",
                "Dark Cloud Cover",
                -0.64,
                BanditStrategyArm.ENGULFING_MOMENTUM
            )
        }

        // 7b. Tweezers Top / Tweezers Bottom (double rejection at matching high/low extremes)
        if (index >= 1 && isLocalUpswing && prevBull && !isBull &&
            abs(c.high - prev.high) <= max(range, prevRange) * 0.10 &&
            bodyRatio >= 0.30
        ) {
            return PatternFeatureSnapshot(
                "Tweezers Top (Puncak Kembar)",
                "Tweezers Top Reversal",
                -0.66,
                BanditStrategyArm.HAMMER_REVERSAL
            )
        }
        if (index >= 1 && isLocalDownswing && !prevBull && isBull &&
            abs(c.low - prev.low) <= max(range, prevRange) * 0.10 &&
            bodyRatio >= 0.30
        ) {
            return PatternFeatureSnapshot(
                "Tweezers Bottom (Dasar Kembar)",
                "Tweezers Bottom Reversal",
                0.66,
                BanditStrategyArm.HAMMER_REVERSAL
            )
        }

        // 8. Lower-wick Pin Bar: Hammer (in downswing) vs Hanging Man (at local upswing peak, red or green body)
        if (lowerWick >= max(body * 2.0, range * 0.48) && upperWick <= range * 0.22) {
            return if (isLocalUpswing && !isLocalDownswing) {
                PatternFeatureSnapshot(
                    "Hanging Man (Waspada Puncak)",
                    "Hanging Man",
                    if (!isBull) -0.56 else -0.42,
                    BanditStrategyArm.HAMMER_REVERSAL
                )
            } else {
                PatternFeatureSnapshot(
                    "Hammer (Penolakan Bawah)",
                    "Bullish Hammer",
                    if (isBull) 0.72 else 0.58,
                    BanditStrategyArm.HAMMER_REVERSAL
                )
            }
        }

        // 9. Upper-wick Pin Bar: Shooting Star (at local upswing) vs Inverted Hammer (in downswing, green or red body)
        if (upperWick >= max(body * 2.0, range * 0.48) && lowerWick <= range * 0.22) {
            return if (isLocalDownswing && !isLocalUpswing) {
                PatternFeatureSnapshot(
                    "Inverted Hammer (Uji Pembalikan)",
                    "Inverted Hammer",
                    if (isBull) 0.52 else 0.38,
                    BanditStrategyArm.HAMMER_REVERSAL
                )
            } else {
                PatternFeatureSnapshot(
                    "Shooting Star (Penolakan Puncak)",
                    "Shooting Star",
                    if (!isBull) -0.72 else -0.58,
                    BanditStrategyArm.HAMMER_REVERSAL
                )
            }
        }

        // 10. Bullish / Bearish Marubozu
        if (bodyRatio >= 0.78) {
            return if (isBull) {
                PatternFeatureSnapshot("Bullish Marubozu (Dominasi Beli)", "Bullish Marubozu", 0.74, BanditStrategyArm.MARUBOZU_BREAKOUT)
            } else {
                PatternFeatureSnapshot("Bearish Marubozu (Dominasi Jual)", "Bearish Marubozu", -0.74, BanditStrategyArm.MARUBOZU_BREAKOUT)
            }
        }

        // 11. Harami / Inside Bar
        if (index >= 1 && prevBody > 1.45 * body &&
            max(c.open, c.close) <= max(prev.open, prev.close) &&
            min(c.open, c.close) >= min(prev.open, prev.close)
        ) {
            if (!prevBull && isBull) {
                return PatternFeatureSnapshot("Bullish Harami (Redanya Jual)", "Bullish Harami", 0.40, BanditStrategyArm.DOJI_MEAN_REVERSION)
            }
            if (prevBull && !isBull) {
                return PatternFeatureSnapshot("Bearish Harami (Redanya Beli)", "Bearish Harami", -0.40, BanditStrategyArm.DOJI_MEAN_REVERSION)
            }
            return PatternFeatureSnapshot("Inside Bar (Kompresi Volatilitas)", "Inside Bar Compression", 0.0, BanditStrategyArm.DOJI_MEAN_REVERSION)
        }

        // 12. Doji family
        if (bodyRatio <= 0.12) {
            if (lowerWick / range >= 0.56) {
                return PatternFeatureSnapshot("Dragonfly Doji (Serapan Bawah)", "Dragonfly Doji", 0.48, BanditStrategyArm.DOJI_MEAN_REVERSION)
            }
            if (upperWick / range >= 0.56) {
                return PatternFeatureSnapshot("Gravestone Doji (Tekanan Atas)", "Gravestone Doji", -0.48, BanditStrategyArm.DOJI_MEAN_REVERSION)
            }
            return PatternFeatureSnapshot("Doji Keseimbangan (Indecision)", "Neutral Doji", 0.0, BanditStrategyArm.DOJI_MEAN_REVERSION)
        }

        val soft = if (isBull) bodyRatio * 0.30 else -bodyRatio * 0.30
        return PatternFeatureSnapshot(
            if (isBull) "Kelanjutan Candle Hijau" else "Kelanjutan Candle Merah",
            if (isBull) "Bullish Continuation Bar" else "Bearish Continuation Bar",
            soft,
            BanditStrategyArm.TREND_CONTINUATION
        )
    }

    /**
     * Projects 1..[horizon] future candlesticks with 100% OHLC invariant guarantees
     * (`low <= min(open, close) <= max(open, close) <= high`, `lowerBound <= low`, `upperBound >= high`)
     * AND strict directional alignment between projected candle color (`close >= open`) and
     * `bullProbabilityPct` (`>= 50%` for bullish projected steps, `< 50%` for bearish projected steps).
     */
    @JvmOverloads
    fun projectGhostCandles(
        candles: List<Candle>,
        atr14: Double,
        calibratedBullProb: Double,
        hmmRegime: HmmMarketRegime,
        horizon: Int = 5,
        tsEnsemble: TimeSeriesEnsembleSummary? = null,
        activePattern: PatternFeatureSnapshot? = null,
        support: Double? = null,
        resistance: Double? = null
    ): List<ProjectedGhostCandle> {
        if (candles.isEmpty() || horizon <= 0) return emptyList()
        val lastBar = candles.last()
        val finiteClose = lastBar.close.takeIf { it.isFinite() && it > 0.0 } ?: 100.0
        val finiteAtr = atr14.takeIf { it.isFinite() && it > 0.0 } ?: 0.0
        val safeAtr = max(finiteAtr, finiteClose * 0.005)
        val safeCalibratedProb = (calibratedBullProb.takeIf { it.isFinite() } ?: 0.50).coerceIn(0.10, 0.90)
        val lookback = min(candles.size, 10)
        val startIdx = candles.size - lookback

        var level = candles[startIdx].close
        var trend = if (lookback >= 2) candles[startIdx + 1].close - candles[startIdx].close else 0.0
        for (i in (startIdx + 1) until candles.size) {
            val prevLevel = level
            level = 0.35 * candles[i].close + 0.65 * (level + trend * DAMPING_PHI)
            trend = (level - prevLevel) * 0.22 + 0.78 * DAMPING_PHI * trend
        }
        val (ouMu, ouTheta) = estimateOuAnchor(candles, lastBar.close)

        var sumUp = 0.0
        var sumDn = 0.0
        for (i in startIdx until candles.size) {
            val b = candles[i]
            val r = max(b.high - b.low, safeAtr * 0.2)
            sumUp += ((b.high - max(b.open, b.close)) / r).coerceIn(0.06, 0.45)
            sumDn += ((min(b.open, b.close) - b.low) / r).coerceIn(0.06, 0.45)
        }
        val avgUp = (sumUp / lookback).coerceIn(0.10, 0.38)
        val avgDn = (sumDn / lookback).coerceIn(0.10, 0.38)
        val regimeDamp = when (hmmRegime) {
            HmmMarketRegime.BULLISH_TRENDING, HmmMarketRegime.BEARISH_TRENDING -> 1.04
            HmmMarketRegime.SIDEWAYS -> 0.58
            HmmMarketRegime.HIGH_VOLATILITY -> 0.86
        }
        val resolvedTs = tsEnsemble ?: TimeSeriesForecastEnsemble.forecast(
            candles = candles,
            atr14 = safeAtr,
            horizon = horizon
        )
        val resolvedPattern = activePattern ?: extractPatternAt(candles, candles.lastIndex)
        val patternStrength = resolvedPattern.signedStrength.takeIf { it.isFinite() }?.coerceIn(-1.0, 1.0) ?: 0.0
        val validSupport = support?.takeIf { it.isFinite() && it > 0.0 && it < finiteClose * 1.15 }
        val validResistance = resistance?.takeIf { it.isFinite() && it > 0.0 && it > finiteClose * 0.85 }

        val blendedProbBase = (0.72 * safeCalibratedProb + 0.28 * resolvedTs.ensembleBullProb)
            .coerceIn(0.18, 0.82)
        val baseDrift = (
            ((blendedProbBase - 0.5) * 2.0 * safeAtr * 0.70) +
                (0.30 * trend.coerceIn(-safeAtr * 0.55, safeAtr * 0.55))
            ) * regimeDamp

        val ghosts = ArrayList<ProjectedGhostCandle>(horizon)
        var runningOpen = finiteClose
        var prevTsLevel = finiteClose
        val minMeaningfulBody = max(safeAtr * 0.08, runningOpen * 0.0005)

        for (h in 1..horizon) {
            val ouPull = ((ouMu - runningOpen) * ouTheta * (if (hmmRegime == HmmMarketRegime.SIDEWAYS) 0.24 else 0.12) * (h.toDouble() / horizon))
                .coerceIn(-safeAtr * 0.32, safeAtr * 0.32)
            // Pattern-confirmation/reversal impulse strongest at Candle +1, decaying rapidly for +2..+horizon
            val patternImpulse = if (abs(patternStrength) >= 0.45) {
                patternStrength * safeAtr * 0.22 * 0.45.pow(h - 1)
            } else {
                0.0
            }
            val classicProjClose = max(1.0e-4, runningOpen + baseDrift * DAMPING_PHI.pow(h - 1) + ouPull + patternImpulse)
            val tsAbsTarget = resolvedTs.ensembleStepCloses.getOrNull(h - 1)
            val tsStepClose = if (tsAbsTarget != null && tsAbsTarget.isFinite() && tsAbsTarget > 0.0) {
                val tsStepDelta = (tsAbsTarget - prevTsLevel).coerceIn(-safeAtr * 1.35, safeAtr * 1.35)
                prevTsLevel = tsAbsTarget
                // Blend absolute TS anchor with relative step continuity so Candle +2 never snaps backward abruptly
                max(1.0e-4, 0.55 * tsAbsTarget + 0.45 * (runningOpen + tsStepDelta))
            } else {
                classicProjClose
            }
            var blendedClose = max(1.0e-4, 0.62 * classicProjClose + 0.38 * tsStepClose)

            // Soft Support / Resistance friction unless strong breakout conviction is active
            var nearResistanceRejection = false
            var nearSupportBounce = false
            if (validResistance != null && blendedClose > runningOpen && blendedClose >= validResistance - safeAtr * 0.25 && blendedProbBase < 0.66) {
                val overshoot = max(0.0, blendedClose - validResistance)
                blendedClose = max(runningOpen + minMeaningfulBody * 0.6, validResistance - safeAtr * 0.06 + overshoot * 0.25)
                nearResistanceRejection = true
            } else if (validSupport != null && blendedClose < runningOpen && blendedClose <= validSupport + safeAtr * 0.25 && blendedProbBase > 0.34) {
                val undershoot = max(0.0, validSupport - blendedClose)
                blendedClose = max(1.0e-4, min(runningOpen - minMeaningfulBody * 0.6, validSupport + safeAtr * 0.06 - undershoot * 0.25))
                nearSupportBounce = true
            }

            // Compute step probability anchored cleanly to the projected move + decayed calibrated base
            val rawStepProb = (DAMPING_PHI.pow(h - 1) * (blendedProbBase - 0.5) + 0.5).coerceIn(0.18, 0.82)
            val moveRatio = ((blendedClose - runningOpen) / safeAtr).coerceIn(-1.5, 1.5)
            var alignedProb = (0.70 * rawStepProb + 0.30 * (0.5 + moveRatio * 0.22)).coerceIn(0.18, 0.82)

            // Guarantee Candle +1 never contradicts a strong calibrated overall directional bias
            if (h == 1) {
                if (safeCalibratedProb >= 0.54 && alignedProb < 0.51) {
                    alignedProb = max(0.52, safeCalibratedProb * 0.94)
                } else if (safeCalibratedProb <= 0.46 && alignedProb > 0.49) {
                    alignedProb = min(0.48, 1.0 - (1.0 - safeCalibratedProb) * 0.94)
                }
            }

            var stepProbPct = (alignedProb * 100.0).roundToInt().coerceIn(18, 82)

            // Guarantee 100% directional consistency between stepProbPct and candle body direction
            val expectUp = if (stepProbPct == 50) alignedProb >= 0.5 else stepProbPct > 50
            if (expectUp && blendedClose <= runningOpen) {
                blendedClose = runningOpen + max(abs(blendedClose - runningOpen) * 0.45, minMeaningfulBody)
            } else if (!expectUp && blendedClose >= runningOpen) {
                blendedClose = max(1.0e-4, runningOpen - max(abs(blendedClose - runningOpen) * 0.45, minMeaningfulBody))
            }
            if (blendedClose > runningOpen) {
                stepProbPct = stepProbPct.coerceAtLeast(51)
            } else if (blendedClose < runningOpen) {
                stepProbPct = stepProbPct.coerceAtMost(49)
            }

            val bodyTop = max(runningOpen, blendedClose)
            val bodyBot = min(runningOpen, blendedClose)
            val barScale = (h * 0.06 + 0.58) * safeAtr
            // Pattern & S/R wick asymmetry: strong bullish confirmation trims upper wick; S/R rejection lengthens probe wick
            val upWickMult = when {
                nearResistanceRejection -> 1.35
                h == 1 && patternStrength >= 0.65 && expectUp -> 0.72
                h == 1 && patternStrength <= -0.65 && !expectUp -> 1.18
                else -> 1.0
            }
            val dnWickMult = when {
                nearSupportBounce -> 1.35
                h == 1 && patternStrength <= -0.65 && !expectUp -> 0.72
                h == 1 && patternStrength >= 0.65 && expectUp -> 1.18
                else -> 1.0
            }
            val projHigh = max(bodyTop + barScale * avgUp * upWickMult, bodyTop)
            val projLow = max(1.0e-4, min(bodyBot - barScale * avgDn * dnWickMult, bodyBot))
            val coneHalf = sqrt(h.toDouble()) * CONE_Z_80 * safeAtr * (if (hmmRegime == HmmMarketRegime.HIGH_VOLATILITY) 1.15 else 0.95)
            val upperBound = max(projHigh, blendedClose + coneHalf)
            val lowerBound = max(1.0e-4, min(projLow, blendedClose - coneHalf))

            ghosts.add(
                ProjectedGhostCandle(
                    stepIndex = h,
                    open = runningOpen,
                    high = projHigh,
                    low = projLow,
                    close = blendedClose,
                    upperBound = upperBound,
                    lowerBound = lowerBound,
                    bullProbabilityPct = stepProbPct
                )
            )
            runningOpen = blendedClose
        }
        return ghosts
    }

    private fun estimateOuAnchor(candles: List<Candle>, fallback: Double): Pair<Double, Double> {
        if (candles.size < 8) return Pair(fallback, 0.12)
        val win = min(30, candles.size)
        val off = candles.size - win
        val m = win - 1
        var sx = 0.0
        var sy = 0.0
        for (i in 0 until m) {
            sx += candles[off + i].close
            sy += candles[off + i + 1].close
        }
        val mx = sx / m
        val my = sy / m
        var cov = 0.0
        var vx = 0.0
        for (i in 0 until m) {
            val dx = candles[off + i].close - mx
            cov += dx * (candles[off + i + 1].close - my)
            vx += dx * dx
        }
        val phi = if (vx > 1e-9) (cov / vx).coerceIn(0.45, 0.96) else 0.88
        val mu = ((my - phi * mx) / max(1.0 - phi, 0.04)).coerceIn(fallback * 0.82, fallback * 1.18)
        return Pair(mu, (-ln(phi)).coerceIn(0.04, 0.65))
    }
}
