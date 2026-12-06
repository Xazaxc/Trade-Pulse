package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.testing.WorkManagerTestInitHelper
import com.example.data.AssetCategory
import com.example.data.MarketAssetSnapshot
import com.example.data.ResolvedAsset
import com.example.domain.AdaptiveMlLearningEngine
import com.example.domain.AlgorithmSelfHealingSupervisor
import com.example.domain.AppExecutionLogBus
import com.example.domain.Candle
import com.example.domain.FalseCodeSelfRepairAndEquilibriumEngine
import com.example.domain.LiveAppDetailSnapshot
import com.example.domain.LiveAppStateSnapshot
import com.example.domain.MonitorStatus
import com.example.domain.StrategyMode
import com.example.domain.SupremeGoverningOrchestrator
import com.example.domain.TechnicalEngine
import com.example.util.AppLanguage
import kotlin.math.sin
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class FalseCodeAndEquilibriumTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        WorkManagerTestInitHelper.initializeTestWorkManager(
            context,
            Configuration.Builder().build()
        )
        AdaptiveMlLearningEngine.resetForTest()
        AlgorithmSelfHealingSupervisor.resetForTest()
        AppExecutionLogBus.clear()
    }

    @After
    fun tearDown() {
        AlgorithmSelfHealingSupervisor.resetForTest()
        AdaptiveMlLearningEngine.resetForTest()
        AppExecutionLogBus.clear()
    }

    private fun buildAsset(): ResolvedAsset = ResolvedAsset(
        symbol = "AAPL",
        tvSymbol = "NASDAQ:AAPL",
        dataSymbol = "AAPL",
        displayName = "Apple Inc.",
        exchange = "NASDAQ",
        category = AssetCategory.US_STOCK,
        benchmarkSymbol = "^GSPC"
    )

    private fun buildCleanCandles(count: Int = 36): List<Candle> {
        return List(count) { i ->
            val close = 210.0 + i * 0.4 + sin(i * 0.25) * 1.8
            val open = close - 0.3
            Candle(
                timestampMillis = 1_760_000_000_000L + i * 86_400_000L,
                label = "D$i",
                open = open,
                high = maxOf(open, close) + 0.9,
                low = minOf(open, close) - 0.8,
                close = close,
                volume = 1_500_000L + i * 20_000L
            )
        }
    }

    @Test
    fun healthyLiveBridgeProducesZeroMutationsAndHighEquilibrium() {
        val asset = buildAsset()
        val candles = buildCleanCandles(40)
        val snap = MarketAssetSnapshot(
            asset = asset,
            lastPrice = candles.last().close,
            previousClose = candles[candles.lastIndex - 1].close,
            changePercent = 0.85,
            sparklineCloses = candles.takeLast(20).map { it.close },
            dailyCandles = candles,
            lastUpdatedMillis = candles.last().timestampMillis,
            dataSource = "TEST"
        )
        val snapshots = mapOf(asset.tvSymbol to snap)
        val tech = TechnicalEngine.analyzeTechnicals(
            symbol = asset.symbol,
            candles = candles,
            mode = StrategyMode.TRADING,
            category = asset.category,
            language = AppLanguage.ID
        )
        assertNotNull(tech)
        AdaptiveMlLearningEngine.trainWalkForwardFromHistoricalCandles(
            snapshots = snapshots,
            headlines = emptyList(),
            forceContinuousRefinement = true
        )

        var repairExecuted = false
        FalseCodeSelfRepairAndEquilibriumEngine.registerLiveAppBridge(
            stateProvider = {
                LiveAppStateSnapshot(
                    snapshots = snapshots,
                    activeDetail = LiveAppDetailSnapshot(
                        tvSymbol = asset.tvSymbol,
                        chartCandles = candles,
                        dailyCandles = candles,
                        isLoadingChart = false,
                        isCalculating = false,
                        isRefreshingDetail = false,
                        analysis = tech
                    ),
                    usdToIdrRate = 16_250.0,
                    isRefreshing = false,
                    isLoadingTopicNews = false
                )
            },
            repairExecutor = {
                repairExecuted = true
                true
            }
        )

        val detected = FalseCodeSelfRepairAndEquilibriumEngine.scanForFalseCodes(snapshots)
        assertTrue("Healthy state should produce zero false codes: $detected", detected.isEmpty())

        val report = AlgorithmSelfHealingSupervisor.runFullSystemWatchdogAndSelfHeal(
            snapshots = snapshots,
            headlines = emptyList(),
            language = AppLanguage.ID
        )
        val outcome = report.outcomes.first { it.monitorId == FalseCodeSelfRepairAndEquilibriumEngine.MONITOR_ID }
        assertEquals(MonitorStatus.HEALTHY, outcome.status)
        assertFalse("Hippocratic guarantee: healthy state must not trigger repair executor", repairExecuted)
        val eqState = FalseCodeSelfRepairAndEquilibriumEngine.equilibriumStateFlow.value
        assertTrue(eqState.isBalanced)
        assertTrue(eqState.equilibriumIndexPct >= 85)
    }

    @Test
    fun falseCodesAndSkewedWeightsAreDetectedAndDirectlyRepairedIntoBalancedEquilibrium() {
        val asset = buildAsset()
        val cleanCandles = buildCleanCandles(40)
        val badCandles = cleanCandles.mapIndexed { idx, c ->
            when (idx) {
                10 -> c.copy(close = Double.NaN, open = Double.NaN)
                12 -> c.copy(high = c.low * 0.65, low = c.high * 1.35, volume = -500L)
                else -> c
            }
        }
        val cleanSnap = MarketAssetSnapshot(
            asset = asset,
            lastPrice = cleanCandles.last().close,
            previousClose = cleanCandles[cleanCandles.lastIndex - 1].close,
            changePercent = 0.85,
            sparklineCloses = cleanCandles.takeLast(20).map { it.close },
            dailyCandles = cleanCandles,
            lastUpdatedMillis = cleanCandles.last().timestampMillis,
            dataSource = "TEST"
        )
        var liveState = LiveAppStateSnapshot(
            snapshots = mapOf(
                asset.tvSymbol to cleanSnap.copy(
                    lastPrice = Double.NaN,
                    dailyCandles = badCandles
                )
            ),
            activeDetail = LiveAppDetailSnapshot(
                tvSymbol = asset.tvSymbol,
                chartCandles = badCandles,
                dailyCandles = badCandles,
                isLoadingChart = true,
                isCalculating = false,
                isRefreshingDetail = true,
                analysis = null
            ),
            usdToIdrRate = -99.0,
            isRefreshing = true,
            isLoadingTopicNews = false
        )

        var invalidatedCaches = 0
        var recomputeTriggered = false
        FalseCodeSelfRepairAndEquilibriumEngine.registerLiveAppBridge(
            stateProvider = { liveState },
            repairExecutor = { plan ->
                invalidatedCaches += plan.invalidateCacheSymbols.size
                if (plan.triggerDetailTechnicalRecompute) recomputeTriggered = true
                val curDetail = liveState.activeDetail
                val nextDetail = if (curDetail != null && curDetail.tvSymbol == plan.repairedDetailTvSymbol) {
                    curDetail.copy(
                        chartCandles = plan.repairedChartCandles ?: curDetail.chartCandles,
                        dailyCandles = plan.repairedDailyCandles ?: curDetail.dailyCandles,
                        isLoadingChart = if (plan.clearDetailLoadingFlags) false else curDetail.isLoadingChart,
                        isCalculating = if (plan.clearDetailLoadingFlags) false else curDetail.isCalculating,
                        isRefreshingDetail = if (plan.clearDetailLoadingFlags) false else curDetail.isRefreshingDetail
                    )
                } else curDetail
                liveState = liveState.copy(
                    snapshots = plan.repairedSnapshots ?: liveState.snapshots,
                    usdToIdrRate = plan.fixedUsdToIdrRate ?: liveState.usdToIdrRate,
                    isRefreshing = if (plan.clearAppLoadingFlags) false else liveState.isRefreshing,
                    activeDetail = nextDetail
                )
                true
            }
        )

        // Also skew bandit expert weights to simulate algorithmic imbalance
        AdaptiveMlLearningEngine.injectExpertSkewFaultForSelfTest()
        assertFalse(AdaptiveMlLearningEngine.inspectExpertEquilibrium().isBalanced)

        val beforeIssues = FalseCodeSelfRepairAndEquilibriumEngine.scanForFalseCodes(liveState.snapshots)
        val codeIds = beforeIssues.map { it.codeId }.toSet()
        assertTrue(codeIds.contains("FC_SNAPSHOT_CORRUPT"))
        assertTrue(codeIds.contains("FC_DETAIL_CHART_DESYNC"))
        assertTrue(codeIds.contains("FC_DETAIL_STUCK_SPINNER"))
        assertTrue(codeIds.contains("FC_USD_IDR_INVALID"))
        assertTrue(codeIds.contains("FC_ML_EQUILIBRIUM_SKEW"))

        val report = AlgorithmSelfHealingSupervisor.runFullSystemWatchdogAndSelfHeal(
            snapshots = liveState.snapshots,
            headlines = emptyList(),
            language = AppLanguage.ID
        )

        val fcOutcome = report.outcomes.first { it.monitorId == FalseCodeSelfRepairAndEquilibriumEngine.MONITOR_ID }
        assertEquals(MonitorStatus.REPAIRED, fcOutcome.status)
        assertTrue(fcOutcome.repaired)
        val degradedDetails = report.outcomes
            .filter { it.status == MonitorStatus.DEGRADED || (!it.repaired && it.status != MonitorStatus.HEALTHY) }
            .joinToString(" | ") { "${it.flowchartStep}:${it.status}:${it.metricNote}" }
        assertEquals("Degraded monitors: $degradedDetails", 100, report.healthScorePct)

        // Verify direct app state repair
        assertTrue(invalidatedCaches > 0)
        assertTrue(recomputeTriggered)
        assertTrue(liveState.usdToIdrRate in 1_000.0..100_000.0)
        assertFalse(liveState.activeDetail!!.isLoadingChart)
        assertFalse(liveState.activeDetail!!.isRefreshingDetail)
        assertTrue(liveState.activeDetail!!.chartCandles.all { it.close.isFinite() && it.high >= it.low && it.volume >= 0L })
        assertTrue(liveState.snapshots.getValue(asset.tvSymbol).lastPrice.isFinite())

        // Verify balanced equilibrium & 10/10 council consensus
        val eqMetrics = AdaptiveMlLearningEngine.inspectExpertEquilibrium()
        assertTrue("Expert equilibrium must be restored", eqMetrics.isBalanced)
        val eqState = FalseCodeSelfRepairAndEquilibriumEngine.equilibriumStateFlow.value
        assertTrue(eqState.isBalanced)
        assertEquals(0, eqState.falseCodesDetectedCount)
        assertTrue(eqState.equilibriumIndexPct >= 85)

        val govState = SupremeGoverningOrchestrator.governanceStateFlow.value
        assertEquals(10, govState.councilTotalCount)
        assertEquals(10, govState.councilApprovedCount)
        assertTrue(govState.unanimousConsensus)
    }

    @Test
    fun controlledFaultInjectionSelfTestExercisesAllTwelveStages() {
        val asset = buildAsset()
        val candles = buildCleanCandles(40)
        val snaps = mapOf(
            asset.tvSymbol to MarketAssetSnapshot(
                asset = asset,
                lastPrice = candles.last().close,
                previousClose = candles[candles.lastIndex - 1].close,
                changePercent = 1.1,
                sparklineCloses = candles.takeLast(16).map { it.close },
                dailyCandles = candles,
                lastUpdatedMillis = candles.last().timestampMillis,
                dataSource = "TEST"
            )
        )
        val report = AlgorithmSelfHealingSupervisor.runControlledFaultInjectionSelfTest(
            snapshots = snaps,
            headlines = emptyList(),
            language = AppLanguage.ID
        )
        assertEquals(100, report.healthScorePct)
        assertTrue(report.flowchartTrace.contains("S12:FalseCodeEquilibrium[FIX]"))
        assertTrue(report.flowchartTrace.contains("S11:SupremeGovernor"))
    }
}
