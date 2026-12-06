package com.example

import com.example.data.AssetCategory
import com.example.domain.AlgorithmicNlgWriter
import com.example.domain.AnalysisTaskType
import com.example.domain.Candle
import com.example.domain.CandlestickForecastDirection
import com.example.domain.MetaAlgorithmEngine
import com.example.domain.StrategyMode
import com.example.domain.TechnicalEngine
import com.example.util.AppLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CandlestickForecastAndMetaQaTest {

    private fun buildTrendCandles(
        count: Int = 80,
        startPrice: Double = 100.0,
        stepPerBar: Double = 0.85,
        bullishWickBias: Boolean = true
    ): List<Candle> {
        val list = ArrayList<Candle>(count)
        var price = startPrice
        for (i in 0 until count) {
            val open = price
            val close = (price + stepPerBar).coerceAtLeast(1.0)
            val high = if (bullishWickBias) maxOf(open, close) + 0.35 else maxOf(open, close) + 1.45
            val low = if (bullishWickBias) minOf(open, close) - 1.35 else minOf(open, close) - 0.30
            list.add(
                Candle(
                    timestampMillis = 1_700_000_000_000L + i * 86_400_000L,
                    label = "D$i",
                    open = open,
                    high = high,
                    low = low,
                    close = close,
                    volume = 1_200_000L + (i * 15_000L)
                )
            )
            price = close
        }
        return list
    }

    @Test
    fun technicalIndicatorsAndForwardForecast_bullishTrend_producesValidProbabilitiesAndLevels() {
        val candles = buildTrendCandles(count = 80, startPrice = 100.0, stepPerBar = 0.75, bullishWickBias = true)
        val result = TechnicalEngine.analyzeTechnicals(
            symbol = "NVDA",
            candles = candles,
            mode = StrategyMode.TRADING,
            category = AssetCategory.US_STOCK,
            language = AppLanguage.ID
        )
        assertNotNull(result)
        val analysis = result!!
        // Core technical formulas sanity verification
        assertTrue("EMA20 should be above EMA50 in steady uptrend", analysis.indicators.ema20 > analysis.indicators.ema50)
        assertTrue("EMA50 should be above SMA200 in steady uptrend", analysis.indicators.ema50 > analysis.indicators.sma200)
        assertTrue("RSI14 should be > 50 in steady uptrend", analysis.indicators.rsi14 > 50.0)
        assertTrue("ADX14 should be positive and finite", analysis.indicators.adx14 > 0.0 && analysis.indicators.adx14.isFinite())
        assertTrue("ATR14 should be positive", analysis.indicators.atr14 > 0.0)

        val forecast = analysis.candlestickForecast
        assertNotNull("Candlestick forward forecast must be populated", forecast)
        forecast!!
        assertEquals(100, forecast.bullishProbabilityPct + forecast.bearishProbabilityPct)
        assertTrue("Bullish odds should be in 15..85", forecast.bullishProbabilityPct in 15..85)
        assertEquals(CandlestickForecastDirection.BULLISH, forecast.direction)
        assertTrue("Projected high should exceed projected low", forecast.projectedHigh >= forecast.projectedLow)
        assertTrue("Confirmation trigger should be above invalidation for bullish bias", forecast.confirmTriggerPrice > forecast.invalidationPrice)
        assertTrue("Live bar note should be populated", forecast.isLiveBarNote.isNotBlank())
    }

    @Test
    fun technicalForwardForecast_downtrend_favorsBearishOutlook() {
        val candles = buildTrendCandles(count = 80, startPrice = 250.0, stepPerBar = -1.10, bullishWickBias = false)
        val result = TechnicalEngine.analyzeTechnicals(
            symbol = "TSLA",
            candles = candles,
            mode = StrategyMode.TRADING,
            category = AssetCategory.US_STOCK,
            language = AppLanguage.ID
        )
        assertNotNull(result)
        val forecast = result!!.candlestickForecast
        assertNotNull(forecast)
        forecast!!
        assertEquals(100, forecast.bullishProbabilityPct + forecast.bearishProbabilityPct)
        assertEquals(CandlestickForecastDirection.BEARISH, forecast.direction)
        assertTrue("Bearish odds should lead in persistent downtrend", forecast.bearishProbabilityPct >= 57)
    }

    @Test
    fun chatMetaQuestion_explainsModelsAndMathFormulasCleanlyInIndonesian() {
        val question = "Kamu menggunakan model apa dan bagaimana rumus matematika kamu bekerja?"
        assertTrue(AlgorithmicNlgWriter.isModelOrFormulaQuestion(question))

        val pipeline = MetaAlgorithmEngine.runPipeline(
            rawQuery = question,
            taskType = AnalysisTaskType.LIVE_TOPIC_RESEARCH,
            headlines = emptyList(),
            snapshots = emptyMap(),
            language = AppLanguage.ID
        )
        val report = AlgorithmicNlgWriter.writeResearchReport(
            question = question,
            liveMarketContext = "",
            liveHeadlines = emptyList(),
            snapshots = emptyMap(),
            pipeline = pipeline,
            language = AppLanguage.ID
        )

        assertTrue("Must mention Gemini 3.8 Flash", report.contains("Gemini 3.8 Flash"))
        assertTrue("Must mention Gemini 3.5 Flash-Lite", report.contains("Gemini 3.5 Flash-Lite"))
        assertTrue("Must explain EMA formula", report.contains("EMA", ignoreCase = true))
        assertTrue("Must explain Wilder RSI-14 formula", report.contains("RSI-14", ignoreCase = true))
        assertTrue("Must explain MACD formula", report.contains("MACD", ignoreCase = true))
        assertTrue("Must explain ATR-14 formula", report.contains("ATR-14", ignoreCase = true))
        assertTrue("Must explain ADX-14 formula", report.contains("ADX-14", ignoreCase = true))
        assertTrue("Must explain LexRank/TF-IDF algorithmic NLG", report.contains("LexRank", ignoreCase = true))
        assertFalse("Must contain zero markdown bold markers", report.contains("**"))
        assertFalse("Must contain zero markdown headers", report.contains("##"))
    }
}
