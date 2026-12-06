package com.example

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.data.AssetCategory
import com.example.data.MarketAssetSnapshot
import com.example.data.MarketHeadline
import com.example.data.NewsSentiment
import com.example.data.NewsTopic
import com.example.data.ResolvedAsset
import com.example.domain.AdaptiveMlLearningEngine
import com.example.domain.AlgorithmSelfHealingSupervisor
import com.example.domain.AutonomousAlgorithmSynthesizerEngine
import com.example.domain.Candle
import com.example.domain.FalseCodeSelfRepairAndEquilibriumEngine
import com.example.domain.LocalVectorRagEngine
import com.example.domain.RealMarketDataProvenanceGuard
import com.example.ui.components.InteractiveCandlestickChart
import com.example.ui.components.RealTimeCandlestickTickEngine
import com.example.ui.components.RealtimeMarketTick
import com.example.ui.components.RealtimeTickDirection
import com.example.ui.theme.TradePulseTheme
import com.example.util.AppLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.math.abs
import kotlin.math.sin

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class RealtimeCandlestickAndProvenanceAuditTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun setUp() {
        RealMarketDataProvenanceGuard.resetForTest()
        AdaptiveMlLearningEngine.resetForTest()
        AutonomousAlgorithmSynthesizerEngine.resetForTest()
        AlgorithmSelfHealingSupervisor.resetForTest()
        FalseCodeSelfRepairAndEquilibriumEngine.resetForTest()
        LocalVectorRagEngine.purgeContaminatedDynamicChunks()
    }

    private fun buildRealisticMarketCandles(
        basePrice: Double = 140.0,
        count: Int = 64,
        phase: Double = 0.0
    ): List<Candle> {
        val baseTs = 1_750_000_000_000L
        var price = basePrice
        return List(count) { i ->
            val drift = 0.0022 * sin(i * 0.37 + phase) + 0.0014 * kotlin.math.cos(i * 0.71 - phase) +
                if (i % 7 == 0) 0.0045 else if (i % 5 == 0) -0.0031 else 0.0011
            val open = price
            val close = (price * (1.0 + drift)).coerceAtLeast(1.0)
            val spread = abs(close - open) + price * (0.004 + (i % 4) * 0.0012)
            val high = maxOf(open, close) + spread * 0.6
            val low = (minOf(open, close) - spread * 0.5).coerceAtLeast(0.5)
            price = close
            Candle(
                timestampMillis = baseTs + i * 86_400_000L,
                label = "D$i",
                open = open,
                high = high,
                low = low,
                close = close,
                volume = 1_500_000L + (i * 37_500L) + ((i % 5) * 90_000L)
            )
        }
    }

    private fun buildRealSnapshot(
        symbol: String,
        tvSymbol: String,
        basePrice: Double,
        dataSource: String = "YAHOO",
        phase: Double = 0.0
    ): MarketAssetSnapshot {
        val candles = buildRealisticMarketCandles(basePrice = basePrice, count = 64, phase = phase)
        val last = candles.last().close
        val prev = candles[candles.size - 2].close
        val chg = ((last - prev) / prev) * 100.0
        val asset = ResolvedAsset(
            symbol = symbol,
            tvSymbol = tvSymbol,
            dataSymbol = symbol,
            displayName = "$symbol Market Equity",
            exchange = tvSymbol.substringBefore(':'),
            category = AssetCategory.US_STOCK,
            benchmarkSymbol = "^GSPC"
        )
        return MarketAssetSnapshot(
            asset = asset,
            lastPrice = last,
            previousClose = prev,
            changePercent = chg,
            sparklineCloses = candles.takeLast(24).map { it.close },
            dailyCandles = candles,
            lastUpdatedMillis = System.currentTimeMillis(),
            dataSource = dataSource
        )
    }

    private fun buildFakeProbeSnapshot(): MarketAssetSnapshot {
        val candles = buildRealisticMarketCandles(basePrice = 100.0, count = 40)
        val asset = ResolvedAsset(
            symbol = "PROBE",
            tvSymbol = "NASDAQ:PROBE",
            dataSymbol = "PROBE",
            displayName = "Watchdog Synthetic Probe",
            exchange = "NASDAQ",
            category = AssetCategory.US_STOCK,
            benchmarkSymbol = "^GSPC"
        )
        return MarketAssetSnapshot(
            asset = asset,
            lastPrice = candles.last().close,
            previousClose = candles[candles.size - 2].close,
            changePercent = 2.4,
            sparklineCloses = candles.map { it.close },
            dailyCandles = candles,
            lastUpdatedMillis = System.currentTimeMillis(),
            dataSource = "WATCHDOG_PROBE"
        )
    }

    private fun buildFlatlineFabricatedSnapshot(): MarketAssetSnapshot {
        val baseTs = 1_750_000_000_000L
        val flatCandles = List(36) { i ->
            Candle(
                timestampMillis = baseTs + i * 86_400_000L,
                label = "F$i",
                open = 250.0,
                high = 250.0,
                low = 250.0,
                close = 250.0,
                volume = 100_000L
            )
        }
        val asset = ResolvedAsset(
            symbol = "FLATX",
            tvSymbol = "NASDAQ:FLATX",
            dataSymbol = "FLATX",
            displayName = "Flatline Feed",
            exchange = "NASDAQ",
            category = AssetCategory.US_STOCK,
            benchmarkSymbol = "^GSPC"
        )
        return MarketAssetSnapshot(
            asset = asset,
            lastPrice = 250.0,
            previousClose = 250.0,
            changePercent = 0.0,
            sparklineCloses = flatCandles.map { it.close },
            dailyCandles = flatCandles,
            lastUpdatedMillis = System.currentTimeMillis(),
            dataSource = "YAHOO"
        )
    }

    private fun buildStaircaseSyntheticSnapshot(): MarketAssetSnapshot {
        val baseTs = 1_750_000_000_000L
        val linearCandles = List(36) { i ->
            val p = 100.0 + i * 1.0
            Candle(
                timestampMillis = baseTs + i * 86_400_000L,
                label = "S$i",
                open = p - 0.5,
                high = p + 0.5,
                low = p - 0.5,
                close = p,
                volume = 200_000L
            )
        }
        val asset = ResolvedAsset(
            symbol = "STAIR",
            tvSymbol = "NASDAQ:STAIR",
            dataSymbol = "STAIR",
            displayName = "Staircase Feed",
            exchange = "NASDAQ",
            category = AssetCategory.US_STOCK,
            benchmarkSymbol = "^GSPC"
        )
        return MarketAssetSnapshot(
            asset = asset,
            lastPrice = linearCandles.last().close,
            previousClose = linearCandles[linearCandles.size - 2].close,
            changePercent = 0.74,
            sparklineCloses = linearCandles.map { it.close },
            dailyCandles = linearCandles,
            lastUpdatedMillis = System.currentTimeMillis(),
            dataSource = "TRADINGVIEW"
        )
    }

    private fun buildRealHeadline(id: String, symbol: String): MarketHeadline = MarketHeadline(
        id = id,
        title = "$symbol quarterly revenue surges on institutional datacenter demand",
        url = "https://example.com/news/$id",
        publishedTimeLabel = "5m ago",
        source = "Reuters",
        publishedEpochSec = System.currentTimeMillis() / 1000L,
        sentiment = NewsSentiment.BULLISH,
        relatedSymbol = symbol,
        topic = NewsTopic.MARKET_ANALYSIS,
        excerpt = "Strong volume expansion and earnings beat lifted $symbol outlook."
    )

    private fun buildFakeProbeHeadline(): MarketHeadline = MarketHeadline(
        id = "probe_headline_1",
        title = "WATCHDOG_PROBE synthetic liquidity test message",
        url = "",
        publishedTimeLabel = "Live",
        source = "MarketWatchdog",
        publishedEpochSec = System.currentTimeMillis() / 1000L,
        sentiment = NewsSentiment.BULLISH,
        relatedSymbol = "PROBE",
        topic = NewsTopic.MARKET_ANALYSIS
    )

    @Test
    fun realtimeCandlestickEngine_handles150TickBurstAndCorruptTicksWithExactIncrementalEma() {
        val baseCandles = buildRealisticMarketCandles(basePrice = 180.0, count = 48)
        var series = baseCandles
        val baseEma9 = computeFullEma(series.map { it.close }, 9)
        val prevEma9 = baseEma9[baseEma9.size - 2]

        var currentPrice = series.last().close
        val baseTs = series.last().timestampMillis

        for (step in 1..150) {
            // Interleave corrupt NaN / Infinity / negative ticks that must NEVER crash or corrupt state
            val tickPrice = when (step % 19) {
                0 -> Double.NaN
                7 -> Double.POSITIVE_INFINITY
                13 -> -42.0
                else -> currentPrice + (if (step % 3 == 0) 0.42 else -0.21)
            }
            val tick = RealtimeMarketTick(
                price = tickPrice,
                timestampMillis = baseTs + (step * 1_500L),
                volumeDelta = if (step % 11 == 0) -10L else 500L
            )
            val prevLast = series.last()
            val updated = RealTimeCandlestickTickEngine.applyTickToSeries(
                candles = series,
                tick = tick,
                bucketDurationMs = 60_000L,
                maxBars = 120
            )
            if (tickPrice.isFinite() && tickPrice > 0.0) {
                currentPrice = tickPrice
                assertEquals(tickPrice, updated.last().close, 1e-9)
                assertTrue(updated.last().high >= maxOf(updated.last().open, updated.last().close))
                assertTrue(updated.last().low <= minOf(updated.last().open, updated.last().close))
            } else {
                // Corrupt ticks must leave the series completely untouched
                assertEquals(prevLast, updated.last())
            }
            series = updated
        }

        // Verify O(1) incremental EMA matches exact full-series EMA for same-bar updates
        val testCandleUpdate = RealTimeCandlestickTickEngine.applyTickToFormingCandle(
            baseCandle = baseCandles.last(),
            tick = RealtimeMarketTick(
                price = baseCandles.last().close + 2.75,
                timestampMillis = baseCandles.last().timestampMillis + 500L
            )
        )
        assertEquals(RealtimeTickDirection.UP, testCandleUpdate.direction)
        val incrementalEma9 = RealTimeCandlestickTickEngine.computeIncrementalLastEma(
            emaSeries = baseEma9.toDoubleArray(),
            liveClose = testCandleUpdate.candle.close,
            period = 9
        )
        val recomputedSeries = baseCandles.dropLast(1) + testCandleUpdate.candle
        val exactEma9 = computeFullEma(recomputedSeries.map { it.close }, 9).last()
        assertEquals(exactEma9, incrementalEma9, 1e-9)
    }

    @Test
    fun interactiveCandlestickChart_rendersLiveTickAndLiveBadgeWithoutCrashing() {
        val candles = buildRealisticMarketCandles(basePrice = 220.0, count = 42)
        val chartState = com.example.ui.components.InteractiveCandlestickChartState(
            initialTotalCount = candles.size,
            initialVisibleBars = 24
        )
        chartState.panByBars(6)
        val panEndBeforeTick = chartState.scrollOffsetFromEnd

        val liveTick = RealtimeMarketTick(
            price = candles.last().close + 1.85,
            timestampMillis = candles.last().timestampMillis + 2_000L,
            volumeDelta = 12_500L
        )

        composeRule.setContent {
            TradePulseTheme(darkTheme = true) {
                InteractiveCandlestickChart(
                    candles = candles,
                    state = chartState,
                    liveTick = liveTick,
                    isLiveStreamActive = true,
                    language = AppLanguage.ID
                )
            }
        }

        composeRule.onNodeWithTag("interactive_candlestick_canvas").assertIsDisplayed()
        composeRule.onNodeWithTag("interactive_candlestick_live_pill").assertIsDisplayed()
        composeRule.onNodeWithTag("candlestick_ohlc_hud").assertIsDisplayed()
        assertEquals(
            "Incoming live tick must NOT snap-reset the user's pan viewport",
            panEndBeforeTick,
            chartState.scrollOffsetFromEnd
        )
    }

    @Test
    fun provenanceFirewall_blocksAllFakeProbeSyntheticAndCorruptDataAcrossEveryLearningSystem() {
        // Seed genuine live market data first so we also prove probe sweeps NEVER wipe real chunks
        val realNvda = buildRealSnapshot("NVDA", "NASDAQ:NVDA", 132.0, "YAHOO", phase = 0.2)
        val realHeadline = buildRealHeadline("reuters_nvda_1", "NVDA")
        LocalVectorRagEngine.ingestLiveMarketState(
            snapshots = mapOf(realNvda.asset.tvSymbol to realNvda),
            headlines = listOf(realHeadline)
        )
        assertTrue(
            "Verified NVDA chunk should be present before probe attempt",
            LocalVectorRagEngine.getDynamicChunkIdsForAudit().contains("live_snap_NVDA")
        )

        // Attempt to poison ALL engines with fake/probe/flatline/staircase/mock data
        val fakeSnaps = mapOf(
            "NASDAQ:PROBE" to buildFakeProbeSnapshot(),
            "NASDAQ:FLATX" to buildFlatlineFabricatedSnapshot(),
            "NASDAQ:STAIR" to buildStaircaseSyntheticSnapshot(),
            "NASDAQ:MOCK1" to buildRealSnapshot("MOCK1", "NASDAQ:MOCK1", 88.0, dataSource = "MOCK_FEED")
        )
        val fakeHeadlines = listOf(
            buildFakeProbeHeadline(),
            MarketHeadline(
                id = "mock_headline_2",
                title = "Mock fabricated rally headline for testing",
                url = "",
                publishedTimeLabel = "Now",
                source = "SYNTHETIC",
                publishedEpochSec = System.currentTimeMillis() / 1000L,
                sentiment = NewsSentiment.BULLISH,
                relatedSymbol = "MOCK"
            )
        )

        val beforeMl = AdaptiveMlLearningEngine.getCalibrationSnapshot()
        val beforeChamp = AutonomousAlgorithmSynthesizerEngine.activeAlgorithmFlow.value

        // 1. LocalVectorRagEngine must reject ALL fake snapshots & headlines AND preserve real NVDA chunk
        LocalVectorRagEngine.ingestLiveMarketState(fakeSnaps, fakeHeadlines)
        assertEquals(0, LocalVectorRagEngine.countContaminatedDynamicChunks())
        assertTrue(
            "Probe/fake sweep must NOT wipe existing genuine live NVDA RAG chunk",
            LocalVectorRagEngine.getDynamicChunkIdsForAudit().contains("live_snap_NVDA")
        )
        assertFalse(LocalVectorRagEngine.getDynamicChunkIdsForAudit().contains("live_snap_PROBE"))

        // 2. AdaptiveMlLearningEngine walk-forward, corpus, and SGD must reject all fake/corrupt inputs
        val wfSummary = AdaptiveMlLearningEngine.trainWalkForwardFromHistoricalCandles(
            snapshots = fakeSnaps,
            headlines = fakeHeadlines,
            forceContinuousRefinement = true
        )
        assertEquals("Fake snapshots must train 0 bars", 0, wfSummary.trainedBars)
        assertEquals("Fake headlines/snapshots must learn 0 terms", 0, wfSummary.learnedTermsDelta)

        val corruptFeats = doubleArrayOf(1.0, Double.NaN, 0.5, 0.2, 0.1, 0.0, 0.3, -0.1)
        AdaptiveMlLearningEngine.updateMarketLogisticSgd(corruptFeats, 1.0)
        AdaptiveMlLearningEngine.updateMarketLogisticSgd(DoubleArray(8) { 0.2 }, Double.NaN)
        AdaptiveMlLearningEngine.updateMarketLogisticSgd(DoubleArray(8) { 0.2 }, 1.75)

        val afterMl = AdaptiveMlLearningEngine.getCalibrationSnapshot()
        assertEquals("No ML updates may occur from fake/corrupt inputs", beforeMl.totalUpdates, afterMl.totalUpdates)
        assertEquals("No ML weights may drift from fake/corrupt inputs", beforeMl.featureWeights, afterMl.featureWeights)
        assertEquals(0, AdaptiveMlLearningEngine.countContaminatedVocabularyTokens())

        // 3. AutonomousAlgorithmSynthesizerEngine must NEVER promote or fabricate synthetic samples
        val afterSynth = AutonomousAlgorithmSynthesizerEngine.synthesizeOptimalAlgorithmForCurrentRegime(
            snapshots = fakeSnaps,
            headlines = fakeHeadlines,
            language = AppLanguage.ID,
            forceResynthesize = true,
            bypassCooldown = true
        )
        assertEquals(
            "Synthesizer must retain incumbent Champion untouched when only fake data is supplied",
            beforeChamp.algorithmId,
            afterSynth.algorithmId
        )
        assertTrue(
            "Synthesizer active symbols must contain zero blocked/probe symbols",
            afterSynth.activeAssetSymbols.none { RealMarketDataProvenanceGuard.isBlockedSymbolOrSource(it, null) }
        )

        // 4. AlgorithmSelfHealingSupervisor running with empty snapshots must NEVER leak probe chunks to RAG
        AlgorithmSelfHealingSupervisor.runFullSystemWatchdogAndSelfHeal(
            snapshots = emptyMap(),
            headlines = emptyList(),
            language = AppLanguage.ID
        )
        assertEquals(0, LocalVectorRagEngine.countContaminatedDynamicChunks())
        assertEquals(0, AdaptiveMlLearningEngine.countContaminatedVocabularyTokens())
        assertTrue(RealMarketDataProvenanceGuard.auditStateFlow.value.totalBlockedFakeItems >= 6)
    }

    @Test
    fun repeatedMultiPassAudit_staysCleanStableAndUncontaminatedAcrossFiveConsecutivePasses() {
        val realNvda = buildRealSnapshot("NVDA", "NASDAQ:NVDA", 136.0, "YAHOO", phase = 0.3)
        val realAapl = buildRealSnapshot("AAPL", "NASDAQ:AAPL", 224.0, "TRADINGVIEW", phase = 1.1)
        val realBtc = buildRealSnapshot("BTC", "BINANCE:BTCUSDT", 84_500.0, "BINANCE", phase = 2.0)

        // Mix genuine market data WITH adversarial fake/probe/flatline/staircase payloads on EVERY pass!
        val mixedSnapshots = linkedMapOf(
            realNvda.asset.tvSymbol to realNvda,
            "NASDAQ:PROBE" to buildFakeProbeSnapshot(),
            realAapl.asset.tvSymbol to realAapl,
            "NASDAQ:FLATX" to buildFlatlineFabricatedSnapshot(),
            realBtc.asset.tvSymbol to realBtc,
            "NASDAQ:STAIR" to buildStaircaseSyntheticSnapshot()
        )
        val mixedHeadlines = listOf(
            buildRealHeadline("reuters_1", "NVDA"),
            buildFakeProbeHeadline(),
            buildRealHeadline("reuters_2", "AAPL")
        )

        // Execute 5 consecutive full multi-pass integrity audits + supervisor sweeps + synthesizer evaluations
        val report = RealMarketDataProvenanceGuard.runRepeatedMultiPassIntegrityAudit(
            passes = 5,
            snapshots = mixedSnapshots,
            headlines = mixedHeadlines,
            language = AppLanguage.ID
        )

        assertEquals(5, report.totalPassesCompleted)
        assertTrue("All 5 consecutive passes must remain completely clean", report.allPassesClean)
        assertEquals(5, report.passResults.size)

        for (pass in report.passResults) {
            assertEquals("Pass ${pass.passNumber}: exactly 3 real snapshots verified", 3, pass.verifiedSnapshotsCount)
            assertEquals("Pass ${pass.passNumber}: all 3 fake snapshots blocked", 3, pass.blockedSnapshotsCount)
            assertEquals("Pass ${pass.passNumber}: exactly 2 real headlines verified", 2, pass.verifiedHeadlinesCount)
            assertEquals("Pass ${pass.passNumber}: probe headline blocked", 1, pass.blockedHeadlinesCount)
            assertEquals("Pass ${pass.passNumber}: zero RAG contamination", 0, pass.ragContaminationCount)
            assertEquals("Pass ${pass.passNumber}: zero ML vocab contamination", 0, pass.mlVocabContaminationCount)
            assertEquals("Pass ${pass.passNumber}: zero synthesizer contamination", 0, pass.synthContaminationCount)
            assertTrue("Pass ${pass.passNumber}: ML weights finite & healthy", pass.mlWeightsHealthy)
            assertTrue(
                "Pass ${pass.passNumber}: causal comprehension preserved (>= 3/4)",
                pass.causalProbesPassed >= 3
            )
        }

        // Also run 3 repeated full Watchdog + FalseCode + Synthesizer cycles to verify multi-cycle stability
        for (cycle in 1..3) {
            val synth = AutonomousAlgorithmSynthesizerEngine.synthesizeOptimalAlgorithmForCurrentRegime(
                snapshots = mixedSnapshots,
                headlines = mixedHeadlines,
                language = AppLanguage.ID,
                forceResynthesize = false,
                bypassCooldown = true
            )
            assertTrue("Cycle $cycle: synthesized algorithm must be healthy", synth.isMathematicallyHealthy())
            assertTrue(
                "Cycle $cycle: no fake symbols in active synthesizer",
                synth.activeAssetSymbols.none { RealMarketDataProvenanceGuard.isBlockedSymbolOrSource(it, null) }
            )

            val watchdog = AlgorithmSelfHealingSupervisor.runFullSystemWatchdogAndSelfHeal(
                snapshots = mixedSnapshots,
                headlines = mixedHeadlines,
                language = AppLanguage.ID
            )
            assertTrue("Cycle $cycle: watchdog must stay healthy (${watchdog.healthScorePct}%)", watchdog.healthScorePct >= 90)

            val falseCodes = FalseCodeSelfRepairAndEquilibriumEngine.scanForFalseCodes(
                snapshots = RealMarketDataProvenanceGuard.filterVerifiedRealSnapshots(mixedSnapshots, "TestCycle$cycle")
            )
            assertFalse(
                "Cycle $cycle: zero fake-data contamination false codes",
                falseCodes.any { it.codeId == "FC_FAKE_DATA_CONTAMINATION" }
            )
        }

        // Final ML calibration check after repeated runs: finite, bounded, zero NaN drift
        val finalMl = AdaptiveMlLearningEngine.getCalibrationSnapshot()
        assertTrue(finalMl.featureWeights.all { it.isFinite() && abs(it) <= 2.25 })
        assertTrue(AdaptiveMlLearningEngine.inspectParameterHealth().isHealthy)
        assertTrue(RealMarketDataProvenanceGuard.auditStateFlow.value.multiPassAuditsCompleted >= 1)
    }

    private fun computeFullEma(values: List<Double>, period: Int): List<Double> {
        if (values.isEmpty()) return emptyList()
        val k = 2.0 / (period + 1).toDouble()
        val out = ArrayList<Double>(values.size)
        var ema = values.first()
        out.add(ema)
        for (i in 1 until values.size) {
            ema = values[i] * k + ema * (1.0 - k)
            out.add(ema)
        }
        return out
    }
}
