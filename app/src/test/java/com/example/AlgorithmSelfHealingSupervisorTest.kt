package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import com.example.data.AssetCategory
import com.example.data.MarketAssetSnapshot
import com.example.data.ResolvedAsset
import com.example.domain.AdaptiveMlLearningEngine
import com.example.domain.AlgorithmCheckOutcome
import com.example.domain.AlgorithmMonitorContext
import com.example.domain.AlgorithmMonitorSpec
import com.example.domain.AlgorithmSelfHealingSupervisor
import com.example.domain.AppExecutionLogBus
import com.example.domain.Candle
import com.example.domain.MonitorStatus
import com.example.domain.ProcessLogCategory
import com.example.domain.ProcessLogSeverity
import com.example.domain.StrategyMode
import com.example.domain.TechnicalEngine
import com.example.util.AppLanguage
import com.example.worker.AutonomousLmTrainingScheduler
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
class AlgorithmSelfHealingSupervisorTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        val config = Configuration.Builder().build()
        WorkManagerTestInitHelper.initializeTestWorkManager(context, config)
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

    private fun buildSampleSnapshot(): Pair<Map<String, MarketAssetSnapshot>, List<Candle>> {
        val asset = ResolvedAsset(
            symbol = "NVDA",
            tvSymbol = "NASDAQ:NVDA",
            dataSymbol = "NVDA",
            displayName = "NVIDIA Corp",
            exchange = "NASDAQ",
            category = AssetCategory.US_STOCK,
            benchmarkSymbol = "^GSPC"
        )
        val candles = List(45) { idx ->
            val close = 120.0 + idx * 0.65 + kotlin.math.sin(idx * 0.4) * 2.2
            val open = close - 0.35
            Candle(
                timestampMillis = 1_765_000_000_000L + idx * 86_400_000L,
                label = "D$idx",
                open = open,
                high = maxOf(open, close) + 1.1,
                low = minOf(open, close) - 0.9,
                close = close,
                volume = 42_000_000L + idx * 150_000L
            )
        }
        val last = candles.last().close
        val prev = candles[candles.lastIndex - 1].close
        val snap = MarketAssetSnapshot(
            asset = asset,
            lastPrice = last,
            previousClose = prev,
            changePercent = ((last - prev) / prev) * 100.0,
            sparklineCloses = candles.takeLast(20).map { it.close },
            dailyCandles = candles,
            lastUpdatedMillis = candles.last().timestampMillis,
            dataSource = "TRADINGVIEW"
        )
        return mapOf(asset.tvSymbol to snap) to candles
    }

    @Test
    fun healthySystemPassesWithZeroMutationsAndExactTechnicalParity() {
        val (snaps, candles) = buildSampleSnapshot()

        // Bring system to trained, active baseline before verifying non-interference
        AdaptiveMlLearningEngine.trainWalkForwardFromHistoricalCandles(
            snapshots = snaps,
            headlines = emptyList(),
            forceContinuousRefinement = true
        )
        com.example.domain.CognitiveSelfLearningAndAutocorrectEngine.runCognitiveSelfAudit(
            snapshots = snaps,
            headlines = emptyList(),
            language = AppLanguage.ID
        )

        val mlBefore = AdaptiveMlLearningEngine.getCalibrationSnapshot()
        val techBefore = TechnicalEngine.analyzeTechnicals(
            symbol = "NVDA",
            candles = candles,
            mode = StrategyMode.TRADING,
            category = AssetCategory.US_STOCK,
            language = AppLanguage.ID
        )
        assertNotNull(techBefore)

        val report = AlgorithmSelfHealingSupervisor.runFullSystemWatchdogAndSelfHeal(
            snapshots = snaps,
            headlines = emptyList(),
            language = AppLanguage.ID
        )

        val flagged = report.outcomes.filter { it.anomalyFound }
        assertEquals("Unexpected anomalies flagged on healthy system: $flagged", 0, report.anomaliesDetected)
        assertEquals(0, report.repairsApplied)
        assertEquals(100, report.healthScorePct)
        assertTrue(report.outcomes.all { it.status == MonitorStatus.HEALTHY })

        val mlAfter = AdaptiveMlLearningEngine.getCalibrationSnapshot()
        val techAfter = TechnicalEngine.analyzeTechnicals(
            symbol = "NVDA",
            candles = candles,
            mode = StrategyMode.TRADING,
            category = AssetCategory.US_STOCK,
            language = AppLanguage.ID
        )
        assertNotNull(techAfter)
        assertEquals(mlBefore.totalUpdates, mlAfter.totalUpdates)
        assertEquals(mlBefore.estimatedAccuracyPct, mlAfter.estimatedAccuracyPct)
        assertEquals(techBefore!!.totalScore, techAfter!!.totalScore)
        assertEquals(techBefore.indicators.rsi14, techAfter.indicators.rsi14, 1e-9)
        assertEquals(techBefore.levels.fib618, techAfter.levels.fib618, 1e-9)

        val logs = AppExecutionLogBus.getSnapshot()
        assertTrue(logs.any { it.category == ProcessLogCategory.SELF_HEAL && it.algorithmName == "AlgorithmSelfHealingSupervisor" })
    }

    @Test
    fun corruptedMlParametersAreDetectedSelfRepairedAndLogged() {
        val (snaps, _) = buildSampleSnapshot()

        // Inject realistic faults: NaN weight + collapsed bandit expert
        AdaptiveMlLearningEngine.injectCorruptParametersForAuditTest(
            corruptFeatureIdx = 1,
            corruptFeatureValue = Double.NaN,
            corruptExpertKey = "HURST_FRACTAL",
            corruptExpertValue = 0.01
        )
        assertFalse(AdaptiveMlLearningEngine.inspectParameterHealth().isHealthy)

        val report = AlgorithmSelfHealingSupervisor.runFullSystemWatchdogAndSelfHeal(
            snapshots = snaps,
            headlines = emptyList(),
            language = AppLanguage.ID
        )

        assertTrue("Anomaly must be detected", report.anomaliesDetected >= 1)
        assertTrue("Repair must be applied", report.repairsApplied >= 1)
        assertTrue("Post-repair parameter health must be clean", AdaptiveMlLearningEngine.inspectParameterHealth().isHealthy)

        val mlOutcome = report.outcomes.firstOrNull { it.monitorId == "MON_ADAPTIVE_ML" }
        assertNotNull(mlOutcome)
        assertEquals(MonitorStatus.REPAIRED, mlOutcome!!.status)
        assertTrue(mlOutcome.repaired)

        val logs = AppExecutionLogBus.getSnapshot()
        assertTrue(
            "Self-heal repair event must be recorded in AppExecutionLogBus",
            logs.any { it.category == ProcessLogCategory.SELF_HEAL && it.severity == ProcessLogSeverity.HEALED }
        )
    }

    @Test
    fun extensibleRegistrySupervisesCustomAlgorithmsViaFlowchart() {
        val (snaps, _) = buildSampleSnapshot()
        var customHealthy = false

        AlgorithmSelfHealingSupervisor.registerMonitor(object : AlgorithmMonitorSpec {
            override val monitorId: String = "MON_CUSTOM_TEST"
            override val displayName: String = "CustomSignalFilter"
            override val flowchartStep: String = "S6:CustomTest"

            override fun verifyAndSelfHeal(context: AlgorithmMonitorContext): AlgorithmCheckOutcome {
                return if (!customHealthy) {
                    customHealthy = true
                    AlgorithmCheckOutcome(
                        monitorId = monitorId,
                        displayName = displayName,
                        flowchartStep = flowchartStep,
                        status = MonitorStatus.REPAIRED,
                        anomalyFound = true,
                        repaired = true,
                        metricNote = "Synthetic filter drift detected",
                        repairNote = "Reset filter gain to 1.0"
                    )
                } else {
                    AlgorithmCheckOutcome(
                        monitorId = monitorId,
                        displayName = displayName,
                        flowchartStep = flowchartStep,
                        status = MonitorStatus.HEALTHY,
                        anomalyFound = false,
                        repaired = false,
                        metricNote = "Filter healthy"
                    )
                }
            }
        })

        val firstReport = AlgorithmSelfHealingSupervisor.runFullSystemWatchdogAndSelfHeal(
            snapshots = snaps,
            headlines = emptyList(),
            language = AppLanguage.ID
        )
        assertTrue(firstReport.flowchartTrace.contains("S6:CustomTest[FIX]"))
        assertTrue(customHealthy)

        val secondReport = AlgorithmSelfHealingSupervisor.runFullSystemWatchdogAndSelfHeal(
            snapshots = snaps,
            headlines = emptyList(),
            language = AppLanguage.ID
        )
        assertTrue(secondReport.flowchartTrace.contains("S6:CustomTest[OK]"))

        AlgorithmSelfHealingSupervisor.unregisterCustomMonitors()
    }

    @Test
    fun continuous15MinuteBackgroundSchedulerEnqueuesUniqueWorkAlongsideBiweekly() {
        AutonomousLmTrainingScheduler.scheduleContinuousBackgroundLearning(context)
        AutonomousLmTrainingScheduler.scheduleBiweeklySelfLearning(context)

        val workManager = WorkManager.getInstance(context)
        val continuousInfos = workManager
            .getWorkInfosForUniqueWork(AutonomousLmTrainingScheduler.UNIQUE_CONTINUOUS_BG_WORK_NAME)
            .get()
        val biweeklyInfos = workManager
            .getWorkInfosForUniqueWork(AutonomousLmTrainingScheduler.UNIQUE_PERIODIC_WORK_NAME)
            .get()

        assertTrue("15-min continuous worker must be enqueued", continuousInfos.isNotEmpty())
        assertTrue(
            continuousInfos.any {
                it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.RUNNING
            }
        )
        assertTrue("Biweekly worker must also remain scheduled", biweeklyInfos.isNotEmpty())
    }

    @Test
    fun oneTimeFirstInstallBootstrapExecutesStrictlyOncePerDeviceInstall() {
        com.example.data.local.FirstInstallBootstrapManager.resetForTest(context)
        assertFalse(com.example.data.local.FirstInstallBootstrapManager.isBootstrapCompleted(context))

        val firstRun = com.example.data.local.FirstInstallBootstrapManager.runOncePerInstallationIfNeeded(context)
        assertTrue("First install run must execute verification", firstRun.executedNow)
        assertEquals(5, firstRun.verifiedModulesCount)
        assertTrue(com.example.data.local.FirstInstallBootstrapManager.isBootstrapCompleted(context))

        val secondRun = com.example.data.local.FirstInstallBootstrapManager.runOncePerInstallationIfNeeded(context)
        assertFalse("Second run must skip execution (single-trip guarantee)", secondRun.executedNow)
        assertEquals(firstRun.installTimestampMillis, secondRun.installTimestampMillis)
    }
}
