package com.example

import com.example.domain.Candle
import com.example.domain.CandlestickForecastDirection
import com.example.domain.candlestick.CandlestickProjectionPipeline
import com.example.domain.candlestick.DecisionRiskAndErrorEngine
import com.example.domain.candlestick.HmmMarketRegime
import com.example.domain.candlestick.MarketRegimeHmmEngine
import com.example.domain.candlestick.OhlcvDataGuard
import com.example.util.AppLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

class CandlestickProjectionPipelineTest {

    private fun buildSyntheticSeries(
        count: Int = 90,
        startPrice: Double = 100.0,
        driftPerBar: Double = 0.45,
        noiseAmp: Double = 0.60
    ): List<Candle> {
        val list = ArrayList<Candle>(count)
        var price = startPrice
        for (i in 0 until count) {
            val wave = sin(i * 0.45) * noiseAmp
            val open = price
            val close = max(1.0, price + driftPerBar + wave)
            val high = max(open, close) + 0.55 + abs(wave) * 0.4
            val low = max(0.5, min(open, close) - 0.55 - abs(wave) * 0.4)
            list.add(
                Candle(
                    timestampMillis = 1_700_000_000_000L + i * 86_400_000L,
                    label = "B$i",
                    open = open,
                    high = high,
                    low = low,
                    close = close,
                    volume = 1_000_000L + (i * 12_000L)
                )
            )
            price = close
        }
        return list
    }

    @Test
    fun zeroLookAheadBias_futureWildCrashNeverAltersPastCausalOutputs() {
        val base60 = buildSyntheticSeries(count = 60, startPrice = 120.0, driftPerBar = 0.65, noiseAmp = 0.45)

        // Append 25 wild future crash bars after index 59
        val withWildFuture = ArrayList(base60)
        var p = base60.last().close
        for (j in 0 until 25) {
            val open = p
            val close = max(2.0, p * (if (j % 2 == 0) 0.88 else 1.14))
            val high = max(open, close) * 1.05
            val low = min(open, close) * 0.94
            withWildFuture.add(
                Candle(
                    timestampMillis = base60.last().timestampMillis + (j + 1) * 86_400_000L,
                    label = "F$j",
                    open = open,
                    high = high,
                    low = low,
                    close = close,
                    volume = 9_500_000L
                )
            )
            p = close
        }

        // Stage 1: Data Guard causality
        val guardShort = OhlcvDataGuard.sanitizeAndValidate(base60).candles
        val guardLong = OhlcvDataGuard.sanitizeAndValidate(withWildFuture).candles
        for (i in base60.indices) {
            assertEquals("DataGuard close leaked at $i", guardShort[i].close, guardLong[i].close, 1e-12)
            assertEquals("DataGuard high leaked at $i", guardShort[i].high, guardLong[i].high, 1e-12)
            assertEquals("DataGuard low leaked at $i", guardShort[i].low, guardLong[i].low, 1e-12)
        }

        // Stage 3: HMM Forward Filtering causality
        val hmmShort = MarketRegimeHmmEngine.inferCausalRegimeSeries(guardShort)
        val hmmLong = MarketRegimeHmmEngine.inferCausalRegimeSeries(guardLong)
        for (i in base60.indices) {
            assertEquals("HMM bull posterior leaked at $i", hmmShort[i].bullishPosterior, hmmLong[i].bullishPosterior, 1e-12)
            assertEquals("HMM bear posterior leaked at $i", hmmShort[i].bearishPosterior, hmmLong[i].bearishPosterior, 1e-12)
            assertEquals("HMM regime leaked at $i", hmmShort[i].regime, hmmLong[i].regime)
        }

        // Stage 4: Causal Indicator Arrays causality
        val indShort = DecisionRiskAndErrorEngine.computeCausalIndicators(guardShort)
        val indLong = DecisionRiskAndErrorEngine.computeCausalIndicators(guardLong)
        for (i in base60.indices) {
            assertEquals("EMA20 leaked at $i", indShort.ema20[i], indLong.ema20[i], 1e-12)
            assertEquals("RSI14 leaked at $i", indShort.rsi14[i], indLong.rsi14[i], 1e-12)
            assertEquals("ATR14 leaked at $i", indShort.atr14[i], indLong.atr14[i], 1e-12)
            assertEquals("MACD hist leaked at $i", indShort.macdHist[i], indLong.macdHist[i], 1e-12)
        }
    }

    @Test
    fun stage1DataGuard_repairsCorruptedOhlcAndFiltersExtremeBadTick() {
        val raw = buildSyntheticSeries(count = 40, startPrice = 100.0, driftPerBar = 0.25, noiseAmp = 0.30).toMutableList()

        // Inject NaN invalid bar
        raw[5] = raw[5].copy(close = Double.NaN)
        // Inject broken OHLC invariant (high < close, low > open, negative volume)
        raw[10] = raw[10].copy(high = raw[10].close - 5.0, low = raw[10].open + 5.0, volume = -999L)
        // Inject massive 450% bad-tick flash spike at bar 25
        val prev24 = raw[24]
        raw[25] = raw[25].copy(
            open = prev24.close,
            high = prev24.close * 5.5,
            low = prev24.close * 0.99,
            close = prev24.close * 4.8
        )

        val result = OhlcvDataGuard.sanitizeAndValidate(raw)
        assertEquals("Should drop 1 NaN candle", 1, result.report.droppedInvalidCount)
        assertTrue("Should repair broken OHLC/volume bar", result.report.repairedOhlcInvariantsCount >= 1)
        assertTrue("Should flag bad-tick spike anomaly", result.report.anomalyTickCount >= 1)

        // Verify strict OHLC invariants on EVERY sanitized candle
        for (c in result.candles) {
            assertTrue("High >= max(O,C)", c.high >= max(c.open, c.close))
            assertTrue("Low <= min(O,C)", c.low <= min(c.open, c.close))
            assertTrue("Volume >= 0", c.volume >= 0L)
            assertTrue("Finite close", c.close.isFinite() && c.close > 0.0)
        }

        // Verify the bad tick at bar 24 (after dropping index 5) was winsorized well below 4.8x jump
        val fixedBadTick = result.candles[24]
        val beforeBadTick = result.candles[23]
        assertTrue(
            "Winsorized close must be dramatically smaller than raw 4.8x bad tick",
            fixedBadTick.close < beforeBadTick.close * 1.45
        )
    }

    @Test
    fun stage2GhostCandles_enforceOhlcInvariantsAndWideningProbabilityCone() {
        val series = buildSyntheticSeries(count = 80, startPrice = 150.0, driftPerBar = 0.80, noiseAmp = 0.35)
        val forecast = CandlestickProjectionPipeline.run(
            rawCandles = series,
            support = series.minOf { it.low },
            resistance = series.maxOf { it.high },
            decimals = 4,
            language = AppLanguage.ID,
            ghostHorizon = 5
        )

        assertEquals("Should produce 5 projected ghost candles", 5, forecast.ghostCandles.size)
        var prevConeWidth = 0.0
        for ((idx, g) in forecast.ghostCandles.withIndex()) {
            assertEquals(idx + 1, g.stepIndex)
            assertTrue("lowerBound <= low", g.lowerBound <= g.low + 1e-6)
            assertTrue("low <= min(O,C)", g.low <= min(g.open, g.close) + 1e-6)
            assertTrue("max(O,C) <= high", max(g.open, g.close) <= g.high + 1e-6)
            assertTrue("high <= upperBound", g.high <= g.upperBound + 1e-6)
            val width = g.upperBound - g.lowerBound
            assertTrue("Cone width should expand with sqrt(horizon)", width >= prevConeWidth - 1e-4)
            prevConeWidth = width
        }
    }

    @Test
    fun stage3HmmRegime_classifiesBullishAndBearishTrendsWithValidPosteriors() {
        val bullSeries = buildSyntheticSeries(count = 70, startPrice = 100.0, driftPerBar = 1.2, noiseAmp = 0.15)
        val bullHmm = MarketRegimeHmmEngine.inferCausalRegimeSeries(bullSeries).last()
        val sumBull = bullHmm.bullishPosterior + bullHmm.bearishPosterior +
            bullHmm.sidewaysPosterior + bullHmm.highVolatilityPosterior
        assertEquals("HMM posteriors must sum to 1.0", 1.0, sumBull, 1e-6)
        assertEquals(HmmMarketRegime.BULLISH_TRENDING, bullHmm.regime)

        val bearSeries = buildSyntheticSeries(count = 70, startPrice = 220.0, driftPerBar = -1.2, noiseAmp = 0.15)
        val bearHmm = MarketRegimeHmmEngine.inferCausalRegimeSeries(bearSeries).last()
        assertEquals(HmmMarketRegime.BEARISH_TRENDING, bearHmm.regime)
    }

    @Test
    fun stage4FractionalKellyAndVolTargeting_matchesExactClosedFormMath() {
        // p = 0.65, q = 0.35, risk = 5.0, reward = 10.0 => b = 2.0
        // f* = (0.65 * 2.0 - 0.35) / 2.0 = 0.475 -> Quarter-Kelly = 0.11875 (11.875%)
        // With low vol (0.20), volTargetFrac = 0.15 / 0.20 = 0.75 (clamped to 0.35) -> min(0.11875, 0.35) = 11.875%
        val sizing = DecisionRiskAndErrorEngine.computeKellyVolatilitySizing(
            winProbability = 0.65,
            entryPrice = 100.0,
            stopLossPrice = 95.0,
            targetPrice = 110.0,
            atr14 = 2.5,
            realizedAnnualVol = 0.20,
            isDriftOrTrapActive = false
        )
        assertEquals(2.0, sizing.payoffRatioB, 1e-6)
        assertEquals(0.475, sizing.fullKellyFraction, 1e-6)
        assertEquals(0.11875, sizing.fractionalKellyFraction, 1e-6)
        assertEquals(11.875, sizing.recommendedPositionPct, 1e-4)

        // Pillar 3: When ADWIN drift or trap alert is active, allocation is scaled by UnifiedPositionSizingService bounded haircut
        val expectedHaircut = com.example.domain.UnifiedPositionSizingService.computeUnifiedKellyHaircut(
            isAdwinDrift = true,
            isTrapDetected = true
        ).multiplier
        val damped = DecisionRiskAndErrorEngine.computeKellyVolatilitySizing(
            winProbability = 0.65,
            entryPrice = 100.0,
            stopLossPrice = 95.0,
            targetPrice = 110.0,
            atr14 = 2.5,
            realizedAnnualVol = 0.20,
            isDriftOrTrapActive = true
        )
        assertEquals(11.875 * expectedHaircut, damped.recommendedPositionPct, 1e-4)
        assertTrue(damped.recommendedPositionPct < 11.875)
        assertTrue(damped.recommendedPositionPct >= 11.875 * 0.50 - 1e-4)
        assertTrue(damped.riskReducedByAlert)

        // Negative expectancy (p = 0.30, b = 1.0 -> f* = -0.40) must clamp position sizing to 0.0%
        val negExp = DecisionRiskAndErrorEngine.computeKellyVolatilitySizing(
            winProbability = 0.30,
            entryPrice = 100.0,
            stopLossPrice = 95.0,
            targetPrice = 105.0,
            atr14 = 2.0,
            realizedAnnualVol = 0.25,
            isDriftOrTrapActive = false
        )
        assertEquals(0.0, negExp.recommendedPositionPct, 1e-9)
    }

    @Test
    fun stage5AdwinConceptDrift_triggersOnSharpAccuracyDropAndStaysCalmWhenStable() {
        val collapsedStream = List(30) { 1.0 } + List(25) { 0.0 }
        val driftReport = DecisionRiskAndErrorEngine.detectAdwinConceptDrift(collapsedStream)
        assertTrue("ADWIN must detect severe accuracy collapse", driftReport.isDriftDetected)
        assertTrue("Recent accuracy should be far below baseline", driftReport.recentAccuracyPct < driftReport.baselineAccuracyPct)

        val stableStream = List(50) { if (it % 3 == 0) 0.0 else 1.0 }
        val stableReport = DecisionRiskAndErrorEngine.detectAdwinConceptDrift(stableStream)
        assertFalse("ADWIN must not false-alarm on stationary accuracy stream", stableReport.isDriftDetected)
    }

    @Test
    fun stage5CosineTrapSimilarityAndFullPipelineLatency_areFastAndAccurate() {
        val v = doubleArrayOf(0.5, -0.3, 0.8, 0.2)
        val negV = doubleArrayOf(-0.5, 0.3, -0.8, -0.2)
        assertEquals(1.0, DecisionRiskAndErrorEngine.cosineSimilarity(v, v), 1e-9)
        assertEquals(-1.0, DecisionRiskAndErrorEngine.cosineSimilarity(v, negV), 1e-9)

        val series120 = buildSyntheticSeries(count = 120, startPrice = 42.59350, driftPerBar = 0.125, noiseAmp = 0.08)
        val t0 = System.nanoTime()
        val forecast = CandlestickProjectionPipeline.run(
            rawCandles = series120,
            support = series120.minOf { it.low },
            resistance = series120.maxOf { it.high },
            decimals = 5,
            language = AppLanguage.ID
        )
        val elapsedMs = (System.nanoTime() - t0) / 1_000_000.0

        assertTrue("Full 6-stage pipeline over 120 bars must finish under 150ms (was ${elapsedMs}ms)", elapsedMs < 150.0)
        assertEquals(CandlestickForecastDirection.BULLISH, forecast.direction)
        assertNotNull(forecast.dataGuard)
        assertNotNull(forecast.hmmRegime)
        assertNotNull(forecast.banditArm)
        assertNotNull(forecast.riskSizing)
        assertNotNull(forecast.driftReport)
        assertNotNull(forecast.trapAlert)
        assertNotNull(forecast.walkForwardStats)
        assertTrue("SHAP feature attributions must be populated", forecast.featureAttributions.size == 8)
        assertTrue("Structured JSON audit contract must be populated", forecast.auditSummaryJson.contains("\"kellyVolRisk\""))
    }
}
