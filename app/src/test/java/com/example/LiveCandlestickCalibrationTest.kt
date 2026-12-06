package com.example

import com.example.data.AssetCategory
import com.example.data.MarketHeadline
import com.example.data.NewsSentiment
import com.example.data.NewsTopic
import com.example.domain.Candle
import com.example.domain.StrategyMode
import com.example.domain.TechnicalEngine
import com.example.domain.candlestick.AdwinDriftReport
import com.example.domain.candlestick.CalibrationReadinessTier
import com.example.domain.candlestick.CandlestickProjectionPipeline
import com.example.domain.candlestick.HistoricalTrapAlert
import com.example.domain.candlestick.LiveCandlestickCalibrationEngine
import com.example.domain.candlestick.LiveSessionMode
import com.example.util.AppLanguage
import kotlin.math.sin
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class LiveCandlestickCalibrationTest {

    @Before
    fun setUp() {
        LiveCandlestickCalibrationEngine.clearOnlineMemoryForTests()
    }

    @After
    fun tearDown() {
        LiveCandlestickCalibrationEngine.clearOnlineMemoryForTests()
    }

    private fun buildTrendCandles(
        count: Int = 55,
        startPrice: Double = 100.0,
        driftPerBar: Double = 0.65
    ): List<Candle> {
        return List(count) { i ->
            val close = startPrice + i * driftPerBar + sin(i * 0.4) * 0.9
            val open = close - driftPerBar * 0.65
            val high = maxOf(open, close) + 0.55
            val low = minOf(open, close) - 0.50
            Candle(
                timestampMillis = 1_760_000_000_000L + i * 3_600_000L,
                label = "H$i",
                open = open,
                high = high,
                low = low,
                close = close,
                volume = 1_500_000L + (i % 4) * 200_000L
            )
        }
    }

    @Test
    fun livePriceSyncPreservesStrictOhlcInvariantsOnUpAndDownTicks() {
        val base = buildTrendCandles(count = 20, startPrice = 200.0, driftPerBar = 0.5)
        val last = base.last()

        val upTick = last.high + 4.25
        val upSynced = LiveCandlestickCalibrationEngine.syncCandlesWithLivePrice(base, upTick)
        val upLast = upSynced.last()
        assertEquals(upTick, upLast.close, 1e-6)
        assertTrue("High must expand to live tick", upLast.high >= upTick)
        assertTrue("OHLC invariant: low <= min(open, close)", upLast.low <= minOf(upLast.open, upLast.close))
        assertTrue("OHLC invariant: high >= max(open, close)", upLast.high >= maxOf(upLast.open, upLast.close))

        val downTick = last.low - 3.80
        val downSynced = LiveCandlestickCalibrationEngine.syncCandlesWithLivePrice(base, downTick)
        val downLast = downSynced.last()
        assertEquals(downTick, downLast.close, 1e-6)
        assertTrue("Low must expand to downward live tick", downLast.low <= downTick)
        assertTrue("OHLC invariant: low <= min(open, close)", downLast.low <= minOf(downLast.open, downLast.close))
        assertTrue("OHLC invariant: high >= max(open, close)", downLast.high >= maxOf(downLast.open, downLast.close))
    }

    @Test
    fun liveCalibrationReactsToLiveTicksAndMaintainsValidGhostOhlcAndConeBounds() {
        val candles = buildTrendCandles(count = 55, startPrice = 140.0, driftPerBar = 0.55)
        val lastClose = candles.last().close
        val baseForecast = CandlestickProjectionPipeline.run(
            rawCandles = candles,
            support = lastClose - 5.0,
            resistance = lastClose + 5.0,
            decimals = 2,
            language = AppLanguage.ID
        )

        val bullishNews = listOf(
            MarketHeadline(
                id = "n1",
                title = "NVDA breaks higher on strong institutional demand",
                url = "https://example.com/nvda",
                publishedTimeLabel = "10m",
                source = "Reuters",
                publishedEpochSec = 1_765_000_000L,
                sentiment = NewsSentiment.BULLISH,
                relatedSymbol = "NVDA",
                topic = NewsTopic.MARKET_ANALYSIS
            )
        )
        val surgePrice = lastClose + 3.2
        val bullReport = LiveCandlestickCalibrationEngine.calibrateLiveProjection(
            symbol = "NVDA",
            rawCandles = candles,
            baseForecast = baseForecast,
            livePrice = surgePrice,
            sessionMode = LiveSessionMode.MARKET_OPEN_LIVE,
            language = AppLanguage.ID,
            assetNews = bullishNews,
            recordOnlineTelemetry = false
        )

        val dropPrice = lastClose - 3.6
        val bearReport = LiveCandlestickCalibrationEngine.calibrateLiveProjection(
            symbol = "NVDA",
            rawCandles = candles,
            baseForecast = baseForecast,
            livePrice = dropPrice,
            sessionMode = LiveSessionMode.MARKET_OPEN_LIVE,
            language = AppLanguage.ID,
            assetNews = emptyList(),
            recordOnlineTelemetry = false
        )

        assertTrue("Live surge must raise bullish probability vs live selloff", bullReport.calibratedForecast.bullishProbabilityPct > bearReport.calibratedForecast.bullishProbabilityPct)
        assertTrue("Live forming candle on surge must be bullish", bullReport.liveCandleShape.isBullishNow)
        assertFalse("Live forming candle on drop must be bearish", bearReport.liveCandleShape.isBullishNow)

        // Ghost candle strict OHLC & 80% cone bounds check
        val ghosts = bullReport.calibratedForecast.ghostCandles
        assertTrue("Must project 3..5 ghost candles", ghosts.size in 3..5)
        assertEquals("First ghost must anchor near live surge price", surgePrice, ghosts.first().open, 0.05)
        for (g in ghosts) {
            assertTrue("Ghost high >= max(open, close)", g.high >= maxOf(g.open, g.close) - 1e-4)
            assertTrue("Ghost low <= min(open, close)", g.low <= minOf(g.open, g.close) + 1e-4)
            assertTrue("Ghost upperBound >= high", g.upperBound >= g.high - 1e-4)
            assertTrue("Ghost lowerBound <= low", g.lowerBound <= g.low + 1e-4)
            assertTrue("Anti-overconfidence step prob bounded 18..82", g.bullProbabilityPct in 18..82)
        }
    }

    @Test
    fun antiOverconfidenceGuardDampensWhenMarketClosedOrDriftOrTrapActive() {
        val candles = buildTrendCandles(count = 55, startPrice = 500.0, driftPerBar = 1.4)
        val lastClose = candles.last().close
        val baseForecast = CandlestickProjectionPipeline.run(
            rawCandles = candles,
            support = lastClose - 12.0,
            resistance = lastClose + 12.0,
            decimals = 2,
            language = AppLanguage.ID
        )

        val openReport = LiveCandlestickCalibrationEngine.calibrateLiveProjection(
            symbol = "MSFT",
            rawCandles = candles,
            baseForecast = baseForecast,
            livePrice = lastClose,
            sessionMode = LiveSessionMode.MARKET_OPEN_LIVE,
            language = AppLanguage.ID,
            recordOnlineTelemetry = false
        )

        val closedReport = LiveCandlestickCalibrationEngine.calibrateLiveProjection(
            symbol = "MSFT",
            rawCandles = candles,
            baseForecast = baseForecast,
            livePrice = lastClose,
            sessionMode = LiveSessionMode.MARKET_CLOSED_NEXT_OPEN,
            language = AppLanguage.ID,
            recordOnlineTelemetry = false
        )

        assertTrue("Closed market must increase temperature damping for gap risk", closedReport.temperatureScale > openReport.temperatureScale)
        assertTrue("Closed market must widen conformal uncertainty cone", closedReport.onlineConformalScale > openReport.onlineConformalScale)
        assertTrue("Open probability strictly bounded 18..82 (never 100%)", openReport.calibratedForecast.bullishProbabilityPct in 18..82)
        assertTrue("Closed probability strictly bounded 18..82", closedReport.calibratedForecast.bullishProbabilityPct in 18..82)

        // Simulate ADWIN drift + Historical Trap active
        val riskyForecast = baseForecast.copy(
            driftReport = AdwinDriftReport(
                isDriftDetected = true,
                recentAccuracyPct = 41,
                baselineAccuracyPct = 62,
                accuracyDeltaPct = -21,
                hoeffdingBoundPct = 14.0,
                evaluatedSamples = 32
            ),
            trapAlert = HistoricalTrapAlert(
                isTrapWarning = true,
                maxSimilarityPct = 89,
                matchedPatternLabel = "Bull Trap",
                historicalFailReturnPct = -2.8,
                trapCasesTracked = 5,
                adviceId = "Waspada jebakan historis",
                adviceEn = "Historical trap warning"
            )
        )
        val cautiousReport = LiveCandlestickCalibrationEngine.calibrateLiveProjection(
            symbol = "MSFT",
            rawCandles = candles,
            baseForecast = riskyForecast,
            livePrice = lastClose,
            sessionMode = LiveSessionMode.MARKET_OPEN_LIVE,
            language = AppLanguage.ID,
            recordOnlineTelemetry = false
        )
        assertEquals(CalibrationReadinessTier.CAUTIOUS_UNCERTAIN, cautiousReport.readinessTier)
        assertTrue("Drift + trap must raise temperature damping significantly", cautiousReport.temperatureScale >= openReport.temperatureScale + 0.5)
    }

    @Test
    fun onlineSelfCalibrationTracksLiveTicksWithoutMutatingTrack1Determinism() {
        val candles = buildTrendCandles(count = 55, startPrice = 9_000.0, driftPerBar = 18.0)
        val analysisBefore = TechnicalEngine.analyzeTechnicals(
            symbol = "BBCA",
            candles = candles,
            mode = StrategyMode.TRADING,
            category = AssetCategory.IDX_STOCK,
            language = AppLanguage.ID
        )
        assertNotNull(analysisBefore)
        val baseForecast = analysisBefore!!.candlestickForecast!!

        // Feed 4 successive live ticks so online rolling calibration verifies & adapts
        val tickPrices = listOf(9_980.0, 10_040.0, 10_110.0, 10_010.0)
        var lastReport = LiveCandlestickCalibrationEngine.calibrateLiveProjection(
            symbol = "BBCA",
            rawCandles = candles,
            baseForecast = baseForecast,
            livePrice = tickPrices.first(),
            sessionMode = LiveSessionMode.MARKET_OPEN_LIVE,
            language = AppLanguage.ID,
            recordOnlineTelemetry = true
        )
        for (p in tickPrices.drop(1)) {
            lastReport = LiveCandlestickCalibrationEngine.calibrateLiveProjection(
                symbol = "BBCA",
                rawCandles = candles,
                baseForecast = baseForecast,
                livePrice = p,
                sessionMode = LiveSessionMode.MARKET_OPEN_LIVE,
                language = AppLanguage.ID,
                recordOnlineTelemetry = true
            )
        }
        assertTrue("Online tracker must record consecutive live tick calibration checks", lastReport.calibrationTicksTracked >= 2)

        // Track-1 canonical TechnicalEngine score must remain 100% deterministic and untouched!
        val analysisAfter = TechnicalEngine.analyzeTechnicals(
            symbol = "BBCA",
            candles = candles,
            mode = StrategyMode.TRADING,
            category = AssetCategory.IDX_STOCK,
            language = AppLanguage.ID
        )
        assertEquals(analysisBefore.totalScore, analysisAfter!!.totalScore)
        assertEquals(analysisBefore.decision, analysisAfter.decision)
    }
}
