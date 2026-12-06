package com.example

import com.example.data.AssetCategory
import com.example.data.IndexSentimentItem
import com.example.data.MarketAssetSnapshot
import com.example.data.MarketHeadline
import com.example.data.MarketSentimentBias
import com.example.data.NewsSentiment
import com.example.data.ResolvedAsset
import com.example.domain.AlgorithmicNlgWriter
import com.example.domain.Candle
import com.example.domain.StrategyMode
import com.example.domain.TechnicalEngine
import com.example.domain.UnifiedQuantFormulaEngine
import com.example.domain.candlestick.CandlestickPatternAndGhostEngine
import com.example.domain.candlestick.LiveSessionMode
import com.example.domain.candlestick.MicroTickSample
import com.example.domain.candlestick.PerSecondCandlestickEngine
import com.example.util.AppLanguage
import com.example.util.TextSanitizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TechnicalCandlestickAndRiskEngineTest {

    private fun buildTrendCandles(
        count: Int,
        startPrice: Double,
        stepPerBar: Double,
        spread: Double = 1.2
    ): List<Candle> {
        val baseTs = 1_700_000_000_000L
        val list = ArrayList<Candle>(count)
        var price = startPrice
        for (i in 0 until count) {
            val open = price
            val close = (open + stepPerBar).coerceAtLeast(1.0)
            val high = maxOf(open, close) + spread
            val low = (minOf(open, close) - spread).coerceAtLeast(0.5)
            list.add(
                Candle(
                    timestampMillis = baseTs + i * 86_400_000L,
                    label = "D$i",
                    open = open,
                    high = high,
                    low = low,
                    close = close,
                    volume = 1_000_000L + i * 25_000L
                )
            )
            price = close
        }
        return list
    }

    @Test
    fun candlestickPatterns_distinguishHammerFromHangingManByTrendContext() {
        // Downtrend ending with a textbook Hammer (small body near top, long lower shadow >= 2x body)
        val downBase = buildTrendCandles(count = 14, startPrice = 150.0, stepPerBar = -2.2, spread = 0.8).toMutableList()
        val lastDown = downBase.last().close
        downBase.add(
            Candle(
                timestampMillis = downBase.last().timestampMillis + 86_400_000L,
                label = "HAMMER",
                open = lastDown - 0.3,
                high = lastDown + 0.15,
                low = lastDown - 4.8,
                close = lastDown,
                volume = 2_400_000L
            )
        )
        val downPattern = CandlestickPatternAndGhostEngine.extractPatternAt(downBase, downBase.lastIndex)
        assertTrue(
            "Downtrend hammer must be recognized as Hammer, found: ${downPattern.patternNameId}",
            downPattern.patternNameId.contains("Hammer", ignoreCase = true)
        )
        assertTrue("Downtrend hammer must carry positive bullish strength", downPattern.signedStrength > 0.0)

        // Uptrend ending with the exact same candle shape -> must be Hanging Man, not Hammer!
        val upBase = buildTrendCandles(count = 14, startPrice = 100.0, stepPerBar = 2.4, spread = 0.8).toMutableList()
        val lastUp = upBase.last().close
        upBase.add(
            Candle(
                timestampMillis = upBase.last().timestampMillis + 86_400_000L,
                label = "HANGING",
                open = lastUp,
                high = lastUp + 0.15,
                low = lastUp - 4.8,
                close = lastUp - 0.35,
                volume = 2_400_000L
            )
        )
        val upPattern = CandlestickPatternAndGhostEngine.extractPatternAt(upBase, upBase.lastIndex)
        assertTrue(
            "Uptrend lower-wick candle must be recognized as Hanging Man, found: ${upPattern.patternNameId}",
            upPattern.patternNameId.contains("Hanging Man", ignoreCase = true)
        )
        assertTrue("Uptrend Hanging Man must carry bearish negative strength", upPattern.signedStrength < 0.0)
    }

    @Test
    fun candlestickStandardForecast_enforcesOhlcInvariantsAndDirectionProbabilityParity() {
        val candles = buildTrendCandles(count = 60, startPrice = 100.0, stepPerBar = 0.75, spread = 1.4)
        val result = TechnicalEngine.analyzeTechnicals(
            symbol = "NVDA",
            candles = candles,
            mode = StrategyMode.TRADING,
            category = AssetCategory.US_STOCK,
            language = AppLanguage.ID
        )
        assertNotNull(result)
        val forecast = result!!.candlestickForecast
        assertNotNull(forecast)
        assertTrue("Expected at least 3 projected ghost candles", forecast!!.ghostCandles.size >= 3)

        for (bar in forecast.ghostCandles) {
            assertTrue("OHLC low <= open violated on +${bar.stepIndex}", bar.low <= bar.open + 1e-6)
            assertTrue("OHLC low <= close violated on +${bar.stepIndex}", bar.low <= bar.close + 1e-6)
            assertTrue("OHLC high >= open violated on +${bar.stepIndex}", bar.high >= bar.open - 1e-6)
            assertTrue("OHLC high >= close violated on +${bar.stepIndex}", bar.high >= bar.close - 1e-6)
            assertTrue("OHLC low > 0 violated on +${bar.stepIndex}", bar.low > 0.0)
            if (bar.close > bar.open) {
                assertTrue(
                    "Bullish candle +${bar.stepIndex} had bullProb=${bar.bullProbabilityPct}% (<50%)",
                    bar.bullProbabilityPct >= 50
                )
            } else if (bar.close < bar.open) {
                assertTrue(
                    "Bearish candle +${bar.stepIndex} had bullProb=${bar.bullProbabilityPct}% (>50%)",
                    bar.bullProbabilityPct <= 50
                )
            }
        }
    }

    @Test
    fun perSecondCandlestickEngine_runs100PercentFiveLayerProjectionWithStrictInvariants() {
        val candles = buildTrendCandles(count = 50, startPrice = 200.0, stepPerBar = 0.5, spread = 1.5)
        val analysis = TechnicalEngine.analyzeTechnicals(
            symbol = "AAPL",
            candles = candles,
            mode = StrategyMode.TRADING,
            category = AssetCategory.US_STOCK,
            language = AppLanguage.ID
        )!!
        val baseForecast = analysis.candlestickForecast!!
        val nowMs = 1_750_000_000_000L

        val bullishTicks = (0..12).map { i ->
            MicroTickSample(
                timestampMillis = nowMs - (12 - i) * 500L,
                price = candles.last().close + i * 0.14
            )
        }
        val snapshot = PerSecondCandlestickEngine.computePerSecondProjection(
            baseCandles = candles,
            baseForecast = baseForecast,
            ticks = bullishTicks,
            livePrice = bullishTicks.last().price,
            sessionMode = LiveSessionMode.MARKET_OPEN_LIVE,
            language = AppLanguage.ID,
            nowMillis = nowMs
        )

        assertEquals(100, snapshot.analysisCoveragePct)
        assertEquals(5, snapshot.activeLayersCount)
        assertEquals(3, snapshot.secondForecast.ghostCandles.size)
        assertTrue("Bullish ticks must yield positive order-flow imbalance", snapshot.orderFlowImbalancePct > 0)
        assertTrue("Bullish ticks must yield positive tick velocity", snapshot.tickVelocityBps > 0.0)

        for (bar in snapshot.secondForecast.ghostCandles) {
            assertTrue("1s low <= min(O,C) on +${bar.stepIndex}s", bar.low <= minOf(bar.open, bar.close) + 1e-6)
            assertTrue("1s high >= max(O,C) on +${bar.stepIndex}s", bar.high >= maxOf(bar.open, bar.close) - 1e-6)
            if (bar.close > bar.open) {
                assertTrue("1s bullish bar must have bullProb >= 50%", bar.bullProbabilityPct >= 50)
            } else if (bar.close < bar.open) {
                assertTrue("1s bearish bar must have bullProb <= 50%", bar.bullProbabilityPct <= 50)
            }
        }
    }

    @Test
    fun riskAppetiteAndSanitizer_produceSynchronizedSummaryAndStripGoogleLinks() {
        val spx = ResolvedAsset(
            symbol = "SPX",
            tvSymbol = "SP:SPX",
            dataSymbol = "^GSPC",
            displayName = "S&P 500",
            exchange = "INDEX",
            category = AssetCategory.INDEX,
            benchmarkSymbol = "SP:SPX"
        )
        val ihsg = ResolvedAsset(
            symbol = "IHSG",
            tvSymbol = "IDX:COMPOSITE",
            dataSymbol = "^JKSE",
            displayName = "IHSG",
            exchange = "IDX",
            category = AssetCategory.INDEX,
            benchmarkSymbol = "IDX:COMPOSITE"
        )
        val snapMap = mapOf(
            spx.tvSymbol to MarketAssetSnapshot(
                asset = spx,
                lastPrice = 5820.0,
                previousClose = 5760.0,
                changePercent = 1.04,
                sparklineCloses = listOf(5740.0, 5760.0, 5790.0, 5820.0),
                dailyCandles = buildTrendCandles(30, 5600.0, 7.2, 18.0),
                lastUpdatedMillis = System.currentTimeMillis()
            ),
            ihsg.tvSymbol to MarketAssetSnapshot(
                asset = ihsg,
                lastPrice = 7380.0,
                previousClose = 7320.0,
                changePercent = 0.82,
                sparklineCloses = listOf(7300.0, 7320.0, 7350.0, 7380.0),
                dailyCandles = buildTrendCandles(30, 7100.0, 9.0, 22.0),
                lastUpdatedMillis = System.currentTimeMillis()
            )
        )
        val headlines = listOf(
            MarketHeadline(
                id = "h1",
                title = "Wall Street rallies on strong earnings",
                url = "",
                publishedTimeLabel = "10m",
                source = "Reuters",
                publishedEpochSec = System.currentTimeMillis() / 1000L,
                sentiment = NewsSentiment.BULLISH,
                relatedSymbol = "SPX"
            ),
            MarketHeadline(
                id = "h2",
                title = "IHSG menguat didorong sektor perbankan",
                url = "",
                publishedTimeLabel = "15m",
                source = "CNBC ID",
                publishedEpochSec = System.currentTimeMillis() / 1000L,
                sentiment = NewsSentiment.BULLISH,
                relatedSymbol = "IHSG"
            )
        )

        val fg = TechnicalEngine.computeFearAndGreedIndex(snapMap, headlines)
        assertTrue("Bullish breadth & indices should score >= 52, got ${fg.score}", fg.score >= 52)

        val regime = UnifiedQuantFormulaEngine.computeCrossAssetRegime(snapMap, headlines)
        val indices = listOf(
            IndexSentimentItem("SPX", "S&P 500", MarketSentimentBias.BULLISH, 66),
            IndexSentimentItem("IHSG", "IHSG", MarketSentimentBias.BULLISH, 61)
        )
        val summary = AlgorithmicNlgWriter.buildCrispRiskAppetiteSummary(
            overallScore = fg.score,
            overallBias = MarketSentimentBias.BULLISH,
            indices = indices,
            regime = regime,
            headlines = headlines,
            isId = true
        )
        assertTrue("Summary must mention leading index S&P 500", summary.contains("S&P 500"))
        assertFalse("Summary must never leak HTML or URLs", summary.contains("http") || summary.contains("<"))

        val dirty = "Hasil analisis <b>IHSG</b> lihat https://www.google.com/search?q=ihsg dan https://vertexaisearch.cloud.google.com/grounding-api-redirect/abc123 selesai."
        val cleaned = TextSanitizer.clean(dirty)
        assertFalse("Must strip google.com links: $cleaned", cleaned.contains("google.com"))
        assertFalse("Must strip HTML tags: $cleaned", cleaned.contains("<b>"))
    }

    @Test
    fun candlestickPatterns_detectGreenHangingManAndTweezersTopBottomAccurately() {
        // Green Hanging Man in uptrend (bullish small body near high, long lower shadow >= 2x body)
        val upBase = buildTrendCandles(count = 14, startPrice = 100.0, stepPerBar = 2.0, spread = 0.7).toMutableList()
        val lastUp = upBase.last().close
        upBase.add(
            Candle(
                timestampMillis = upBase.last().timestampMillis + 86_400_000L,
                label = "GREEN_HANGING",
                open = lastUp - 0.25,
                high = lastUp + 0.10,
                low = lastUp - 4.5,
                close = lastUp,
                volume = 2_100_000L
            )
        )
        val greenHanging = CandlestickPatternAndGhostEngine.extractPatternAt(upBase, upBase.lastIndex)
        assertTrue(
            "Uptrend small green body with long lower shadow must still be Hanging Man, got: ${greenHanging.patternNameId}",
            greenHanging.patternNameId.contains("Hanging Man", ignoreCase = true)
        )
        assertTrue("Hanging Man must be bearish (< 0)", greenHanging.signedStrength < 0.0)

        // Tweezers Bottom in downtrend: two matching lows, bearish then bullish candle
        val downBase = buildTrendCandles(count = 14, startPrice = 140.0, stepPerBar = -2.0, spread = 0.6).toMutableList()
        val dClose = downBase.last().close
        downBase.add(
            Candle(
                timestampMillis = downBase.last().timestampMillis + 86_400_000L,
                label = "TB1",
                open = dClose + 1.2,
                high = dClose + 1.4,
                low = dClose - 2.0,
                close = dClose - 1.4,
                volume = 1_800_000L
            )
        )
        downBase.add(
            Candle(
                timestampMillis = downBase.last().timestampMillis + 86_400_000L,
                label = "TB2",
                open = dClose - 1.3,
                high = dClose + 1.6,
                low = dClose - 2.02,
                close = dClose + 1.1,
                volume = 2_300_000L
            )
        )
        val tweezersBottom = CandlestickPatternAndGhostEngine.extractPatternAt(downBase, downBase.lastIndex)
        assertTrue(
            "Downtrend matching-low bullish reversal must carry positive bullish strength (${tweezersBottom.patternNameId})",
            tweezersBottom.signedStrength > 0.0
        )
    }

    @Test
    fun perSecondEngine_scalesProjectionBySelectedDurationAndBuildsValidEntryPlan() {
        val candles = buildTrendCandles(count = 50, startPrice = 150.0, stepPerBar = 0.6, spread = 1.2)
        val analysis = TechnicalEngine.analyzeTechnicals(
            symbol = "MSFT",
            candles = candles,
            mode = StrategyMode.TRADING,
            category = AssetCategory.US_STOCK,
            language = AppLanguage.ID
        )!!
        val baseForecast = analysis.candlestickForecast!!
        val nowMs = 1_750_000_000_000L
        val bullishTicks = (0..10).map { i ->
            MicroTickSample(
                timestampMillis = nowMs - (10 - i) * 500L,
                price = candles.last().close + i * 0.09
            )
        }

        val snap3s = PerSecondCandlestickEngine.computePerSecondProjection(
            baseCandles = candles,
            baseForecast = baseForecast,
            ticks = bullishTicks,
            livePrice = bullishTicks.last().price,
            sessionMode = LiveSessionMode.MARKET_OPEN_LIVE,
            language = AppLanguage.ID,
            nowMillis = nowMs,
            selectedDuration = com.example.domain.candlestick.TradeWindowDuration.SEC_3
        )
        val snap5m = PerSecondCandlestickEngine.computePerSecondProjection(
            baseCandles = candles,
            baseForecast = baseForecast,
            ticks = bullishTicks,
            livePrice = bullishTicks.last().price,
            sessionMode = LiveSessionMode.MARKET_OPEN_LIVE,
            language = AppLanguage.ID,
            nowMillis = nowMs,
            selectedDuration = com.example.domain.candlestick.TradeWindowDuration.SEC_300
        )

        assertEquals(com.example.domain.candlestick.TradeWindowDuration.SEC_3, snap3s.selectedDuration)
        assertEquals(com.example.domain.candlestick.TradeWindowDuration.SEC_300, snap5m.selectedDuration)
        assertTrue("5m horizon range must be wider than 3s range",
            (snap5m.secondForecast.projectedHigh - snap5m.secondForecast.projectedLow) >
                (snap3s.secondForecast.projectedHigh - snap3s.secondForecast.projectedLow)
        )
        assertTrue("Entry plan readiness must be bounded 22..96", snap3s.entryPlan.readinessScorePct in 22..96)
        assertTrue("Entry plan advice must be non-empty", snap3s.entryPlan.actionAdviceId.isNotBlank())
        assertTrue("Stop invalidation must be positive", snap3s.entryPlan.stopInvalidationPrice > 0.0)
        assertEquals("+1 dtk", com.example.domain.candlestick.TradeWindowDuration.SEC_3.formatStepLabel(1, true))
        assertEquals("+5 mnt", com.example.domain.candlestick.TradeWindowDuration.SEC_300.formatStepLabel(3, true))
    }

    @Test
    fun perSecondEngine_providesLiveEnterNowOrWaitConfirmIdeaWithTriggers() {
        val flatCandles = buildTrendCandles(count = 50, startPrice = 100.0, stepPerBar = 0.0, spread = 0.6)
        val flatAnalysis = TechnicalEngine.analyzeTechnicals(
            symbol = "BBCA",
            candles = flatCandles,
            mode = StrategyMode.TRADING,
            category = AssetCategory.IDX_STOCK,
            language = AppLanguage.ID
        )!!
        val nowMs = 1_760_000_000_000L
        val choppyTicks = (0..10).map { i ->
            val offset = if (i % 2 == 0) 0.005 else -0.005
            MicroTickSample(
                timestampMillis = nowMs - (10 - i) * 500L,
                price = 100.0 + offset
            )
        }
        val waitSnap = PerSecondCandlestickEngine.computePerSecondProjection(
            baseCandles = flatCandles,
            baseForecast = flatAnalysis.candlestickForecast!!,
            ticks = choppyTicks,
            livePrice = 100.0,
            sessionMode = LiveSessionMode.MARKET_OPEN_LIVE,
            language = AppLanguage.ID,
            nowMillis = nowMs
        )
        val waitPlan = waitSnap.entryPlan
        assertFalse("Balanced choppy ticks should advise waiting, not immediate entry", waitPlan.shouldEnterNow)
        assertTrue("Wait decision must have positive estimated wait seconds", waitPlan.estimatedWaitSeconds in 1..5)
        assertTrue("BUY trigger must be above live price", waitPlan.buyTriggerPrice > 100.0)
        assertTrue("SELL trigger must be below live price", waitPlan.sellTriggerPrice < 100.0)
        assertTrue(
            "Indonesian second-by-second idea must guide current second",
            waitPlan.secondBySecondIdeaId.contains("Ide Detik Ini")
        )
        assertTrue("Decision badge must be non-blank", waitPlan.entryDecisionBadgeId.isNotBlank())

        // Strong persistent bullish impulse -> should recommend immediate BUY entry
        val bullCandles = buildTrendCandles(count = 50, startPrice = 100.0, stepPerBar = 0.9, spread = 1.0)
        val bullAnalysis = TechnicalEngine.analyzeTechnicals(
            symbol = "NVDA",
            candles = bullCandles,
            mode = StrategyMode.TRADING,
            category = AssetCategory.US_STOCK,
            language = AppLanguage.ID
        )!!
        val lastBull = bullCandles.last().close
        val strongBullTicks = (0..12).map { i ->
            MicroTickSample(
                timestampMillis = nowMs - (12 - i) * 500L,
                price = lastBull + i * 0.08
            )
        }
        val readySnap = PerSecondCandlestickEngine.computePerSecondProjection(
            baseCandles = bullCandles,
            baseForecast = bullAnalysis.candlestickForecast!!,
            ticks = strongBullTicks,
            livePrice = strongBullTicks.last().price,
            sessionMode = LiveSessionMode.MARKET_OPEN_LIVE,
            language = AppLanguage.ID,
            nowMillis = nowMs
        )
        val readyPlan = readySnap.entryPlan
        assertTrue("Strong aligned bullish impulse should give actionable BUY plan or pullback watch",
            readyPlan.preferredSide == "BUY"
        )
        assertTrue("Second-by-second idea must be populated in both languages",
            readyPlan.secondBySecondIdeaId.isNotBlank() && readyPlan.secondBySecondIdeaEn.isNotBlank()
        )
        if (readyPlan.shouldEnterNow) {
            assertEquals(0, readyPlan.estimatedWaitSeconds)
            assertEquals("ENTRY BUY SEKARANG", readyPlan.entryDecisionBadgeId)
        } else {
            assertTrue("Non-immediate bullish setup should give 1..5s wait window", readyPlan.estimatedWaitSeconds in 1..5)
        }
    }

    @Test
    fun technicalCardLayoutTokens_enforceBalancedProjectionSplitAndCappedVerticalConeBounds() {
        val split = com.example.ui.components.TechnicalCardLayoutTokens.computeChartHorizontalSplit(
            plotWidthPx = 300f,
            historyCount = 6,
            ghostCount = 5, // Even if 5 ghosts exist, split caps visible projection slots to max 3
            minBodyWidthPx = 5f,
            maxBodyWidthPx = 12f
        )
        assertEquals(186f, split.historyWidthPx, 0.01f)
        assertEquals(114f, split.projectionWidthPx, 0.01f)
        assertEquals(186f, split.separatorX, 0.01f)
        assertTrue(
            "Projection zone must stay fixed at 38% of plot width",
            kotlin.math.abs((split.projectionWidthPx / 300f) - 0.38f) < 1e-4f
        )
        assertTrue("Candle body width must stay bounded 5..12px", split.candleBodyWidthPx in 5f..12f)

        // Verify extreme confidence cones cannot squash core candle bodies vertically
        val candles = buildTrendCandles(count = 6, startPrice = 100.0, stepPerBar = 0.5, spread = 1.0)
        val coreMin = candles.minOf { it.low }
        val coreMax = candles.maxOf { it.high }
        val coreSpan = coreMax - coreMin

        val extremeGhost = com.example.domain.candlestick.ProjectedGhostCandle(
            stepIndex = 1,
            open = 102.5,
            high = 103.5,
            low = 101.8,
            close = 103.0,
            upperBound = 140.0, // Artificially huge volatility fan
            lowerBound = 65.0,
            bullProbabilityPct = 62
        )
        val bounds = com.example.ui.components.TechnicalCardLayoutTokens.computeBalancedChartBounds(
            recentCandles = candles,
            visibleGhosts = listOf(extremeGhost),
            fallbackLow = 95.0,
            fallbackHigh = 108.0,
            isPerSecondMode = false
        )
        assertNotNull(bounds)
        val totalAllowedMaxRange = (coreSpan * (1.0 + 2.0 * com.example.ui.components.TechnicalCardLayoutTokens.MaxConeRangeExpansionRatio)) * 1.25
        assertTrue(
            "Balanced chart bounds (${bounds!!.range}) must prevent extreme cone from stretching vertically beyond $totalAllowedMaxRange",
            bounds.range <= totalAllowedMaxRange
        )
        assertTrue("All historical lows must remain visible", bounds.minPrice <= coreMin)
        assertTrue("All historical highs must remain visible", bounds.maxPrice >= coreMax)
    }
}


