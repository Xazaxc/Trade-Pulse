package com.example

import com.example.data.AssetCategory
import com.example.data.MarketAssetSnapshot
import com.example.data.ResolvedAsset
import com.example.domain.AdaptiveMlLearningEngine
import com.example.domain.AppWideTrafficAndLagSelfHealer
import com.example.domain.Candle
import com.example.domain.MonitorStatus
import com.example.domain.SupremeGoverningOrchestrator
import com.example.domain.candlestick.AdvancedStochasticSignatureEngine
import com.example.util.AppLanguage
import com.example.util.DisplayModeCandidate
import com.example.util.DisplayRefreshRateController
import com.example.util.DisplayRefreshRatePreference
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class AlgorithmAuditAndRefreshRateTest {

    @After
    fun tearDown() {
        AppWideTrafficAndLagSelfHealer.resetForTest()
        AdvancedStochasticSignatureEngine.resetForTest()
        AdaptiveMlLearningEngine.resetForTest()
    }

    @Test
    fun displayRefreshRateControllerSelectsOptimalMatchingResolutionMode() {
        val candidates = listOf(
            DisplayModeCandidate(modeId = 1, physicalWidth = 1080, physicalHeight = 2400, refreshRateHz = 60f),
            DisplayModeCandidate(modeId = 2, physicalWidth = 1080, physicalHeight = 2400, refreshRateHz = 90f),
            DisplayModeCandidate(modeId = 3, physicalWidth = 1080, physicalHeight = 2400, refreshRateHz = 120f),
            DisplayModeCandidate(modeId = 4, physicalWidth = 720, physicalHeight = 1600, refreshRateHz = 144f)
        )

        // Adaptive must pick 120Hz at native 1080x2400 (must NOT drop resolution to 720p for 144Hz)
        val adaptiveMode = DisplayRefreshRateController.selectBestDisplayMode(
            candidates = candidates,
            activeWidth = 1080,
            activeHeight = 2400,
            preference = DisplayRefreshRatePreference.ADAPTIVE,
            isPowerSaveMode = false
        )
        assertNotNull(adaptiveMode)
        assertEquals(3, adaptiveMode!!.modeId)
        assertEquals(120f, adaptiveMode.refreshRateHz, 0.01f)

        // Power Saver mode gracefully drops ADAPTIVE down to 60Hz
        val powerSaveMode = DisplayRefreshRateController.selectBestDisplayMode(
            candidates = candidates,
            activeWidth = 1080,
            activeHeight = 2400,
            preference = DisplayRefreshRatePreference.ADAPTIVE,
            isPowerSaveMode = true
        )
        assertNotNull(powerSaveMode)
        assertEquals(1, powerSaveMode!!.modeId)
        assertEquals(60f, powerSaveMode.refreshRateHz, 0.01f)

        // Frame budget math across 60 / 90 / 120 / 144Hz
        assertEquals(16.6667, DisplayRefreshRateController.frameBudgetMsFor(60f), 0.01)
        assertEquals(11.1111, DisplayRefreshRateController.frameBudgetMsFor(90f), 0.01)
        assertEquals(8.3333, DisplayRefreshRateController.frameBudgetMsFor(120f), 0.01)
        assertEquals(6.9444, DisplayRefreshRateController.frameBudgetMsFor(144f), 0.01)
    }

    @Test
    fun trafficAndLagSelfHealerScalesFrameBudgetsTo120HzAndDetects120HzJank() {
        AppWideTrafficAndLagSelfHealer.resetForTest()
        AppWideTrafficAndLagSelfHealer.updateDisplayRefreshRate(
            activeRefreshRateHz = 120f,
            maxSupportedRefreshRateHz = 120f,
            isAdaptiveArrActive = true
        )

        val profile120 = AppWideTrafficAndLagSelfHealer.profileFlow.value
        assertEquals(120, profile120.displayRefreshRateHz)
        assertEquals(8.333, profile120.targetFrameBudgetMs, 0.05)
        assertTrue(profile120.isAdaptiveArrActive)
        assertFalse("Nominal 120Hz baseline must not falsely report lag", profile120.isLagDetected)

        // Feed healthy 7ms frames at 120Hz -> stays completely smooth
        repeat(8) {
            AppWideTrafficAndLagSelfHealer.recordRenderedFrameDurationMs(7L)
        }
        assertFalse(AppWideTrafficAndLagSelfHealer.hasDetectedProblemOrLag())

        // Feed sustained 19ms frames at 120Hz (> 2x 8.33ms budget): previously invisible under hardcoded 60Hz (34ms),
        // now accurately caught as jank on a 120Hz display!
        repeat(5) {
            AppWideTrafficAndLagSelfHealer.recordObservedFrameDurationMs(19L, autoHealOnSpike = false)
        }
        assertTrue(
            "Sustained 19ms frames on a 120Hz display must be detected as jank",
            AppWideTrafficAndLagSelfHealer.hasDetectedProblemOrLag()
        )
    }

    @Test
    fun stochasticSignatureRollingMaeRemainsStationaryOverManyEvaluations() {
        AdvancedStochasticSignatureEngine.resetForTest()
        var now = 1_765_000_000_000L
        var currentPrice = 100.0
        var lastBoard = AdvancedStochasticSignatureEngine.getLiveScoreboard()

        // Seed initial pending prediction anchored at 100.0 predicting +5 bps
        AdvancedStochasticSignatureEngine.verifyAndRecordLivePrediction(
            symbolKey = "TEST:SYM",
            nowMillis = now,
            currentPrice = currentPrice,
            predictedStep1Close = currentPrice * 1.0005,
            predictedBullProb = 0.65,
            stepHorizonSeconds = 2.0
        )

        // Simulate 120 matured live predictions with a consistent ~2.5 bps error per step.
        // Previously, multiplying errBps by (totalEvaluatedCount / 12.0) caused MAE to diverge to 45.0 bps!
        for (i in 0 until 120) {
            now += 3_000L
            currentPrice *= 1.00075 // +7.5 bps realized vs +5 bps predicted => ~2.5 bps error
            lastBoard = AdvancedStochasticSignatureEngine.verifyAndRecordLivePrediction(
                symbolKey = "TEST:SYM",
                nowMillis = now,
                currentPrice = currentPrice,
                predictedStep1Close = currentPrice * 1.0005,
                predictedBullProb = 0.65,
                stepHorizonSeconds = 2.0
            )
        }

        assertTrue("Evaluations should exceed 100", lastBoard.evaluatedPredictions >= 100)
        assertTrue(
            "Stationary rolling MAE with 2.5 bps error must stay near ~2.5 bps instead of diverging to 45 bps (actual=${lastBoard.meanAbsoluteErrorBps})",
            lastBoard.meanAbsoluteErrorBps in 1.5..4.5
        )
    }

    @Test
    fun stochasticSignatureTransferEntropyIsMeanCenteredForConstantTrend() {
        AdvancedStochasticSignatureEngine.resetForTest()
        val baseTs = 1_765_000_000_000L
        // Constant exact +0.10 increment every bar -> zero innovation variance around the mean trend
        val linearBars = (0 until 14).map { idx ->
            val o = 100.0 + idx * 0.10
            val c = o + 0.10
            Candle(
                timestampMillis = baseTs + idx * 1_000L,
                label = "T$idx",
                open = o,
                high = c + 0.02,
                low = o - 0.02,
                close = c,
                volume = 1_000L
            )
        }
        val res = AdvancedStochasticSignatureEngine.analyze(
            candles = linearBars,
            microSigma = 0.10,
            orderFlowImbalanceRaw = 0.10,
            velocityZ = 0.5,
            language = AppLanguage.ID
        )
        assertTrue(res.isMathematicallyHealthy())
        assertTrue(
            "Mean-centered Gaussian Transfer Entropy on constant-slope bars must stay near zero (P->OFI=${res.transferEntropyPriceToFlow})",
            abs(res.transferEntropyPriceToFlow) < 0.05
        )
    }

    @Test
    fun supremeGovernorVerifiesAllNineCouncilMembersWithLiveTelemetry() {
        AppWideTrafficAndLagSelfHealer.resetForTest()
        AppWideTrafficAndLagSelfHealer.updateDisplayRefreshRate(120f, 120f, isAdaptiveArrActive = true)
        val outcome = SupremeGoverningOrchestrator.verifyAndMonitorAllAlgorithms(language = AppLanguage.ID)
        assertTrue(outcome.status == MonitorStatus.HEALTHY || outcome.status == MonitorStatus.REPAIRED)

        val govState = SupremeGoverningOrchestrator.governanceStateFlow.value
        assertEquals(10, govState.councilTotalCount)
        assertEquals(10, govState.councilApprovedCount)
        assertTrue(govState.unanimousConsensus)

        val trafficVote = govState.latestVotes.first { it.memberId == "C9_TRAFFIC" }
        assertTrue("C9_TRAFFIC vote should report active display Hz", trafficVote.verificationNote.contains("120Hz"))
        val meta7Vote = govState.latestVotes.first { it.memberId == "C5_META7" }
        assertTrue("C5_META7 vote should report real Brier telemetry", meta7Vote.verificationNote.contains("Brier="))
        val eqVote = govState.latestVotes.first { it.memberId == "C10_FALSE_CODE_EQUILIBRIUM" }
        assertTrue("C10_FALSE_CODE_EQUILIBRIUM vote should be approved", eqVote.approved)
    }

    @Test
    fun mlCalibrationDiagnosticsSerializeWithinCloudLimitAndHydrateExactlyAcrossDevices() {
        AdaptiveMlLearningEngine.resetForTest()
        val baseTs = 1_765_000_000_000L
        val candles = (0 until 60).map { i ->
            val wave = kotlin.math.sin(i * 0.25) * 2.5
            val c = 100.0 + i * 0.35 + wave
            Candle(
                timestampMillis = baseTs + i * 86_400_000L,
                label = "B$i",
                open = c - 0.5,
                high = c + 1.2,
                low = c - 1.1,
                close = c,
                volume = 500_000L + i * 10_000L
            )
        }
        val asset = ResolvedAsset(
            symbol = "NVDA",
            tvSymbol = "NASDAQ:NVDA",
            dataSymbol = "NVDA",
            displayName = "NVIDIA",
            exchange = "NASDAQ",
            category = AssetCategory.US_STOCK,
            benchmarkSymbol = "^GSPC"
        )
        val snap = MarketAssetSnapshot(
            asset = asset,
            lastPrice = candles.last().close,
            previousClose = candles[candles.size - 2].close,
            changePercent = 1.25,
            sparklineCloses = candles.takeLast(24).map { it.close },
            dailyCandles = candles,
            lastUpdatedMillis = baseTs,
            isLoading = false,
            dataSource = "Test"
        )
        AdaptiveMlLearningEngine.trainWalkForwardFromHistoricalCandles(
            snapshots = mapOf(asset.tvSymbol to snap),
            headlines = emptyList(),
            forceContinuousRefinement = true
        )

        val before = AdaptiveMlLearningEngine.getCalibrationSnapshot()
        val featureCsv = AdaptiveMlLearningEngine.exportFeatureWeightsCsv()
        val expertCsv = AdaptiveMlLearningEngine.exportPersistedExpertAndConfusionCsv()

        assertTrue("Exported expert+diag CSV must contain __DIAG__ token", expertCsv.contains("__DIAG__:"))
        assertTrue("Exported expert+diag CSV must fit inside 1024-char Firestore rule limit (${expertCsv.length})", expertCsv.length <= 1024)
        assertTrue("Exported feature CSV must fit inside 1024-char Firestore rule limit (${featureCsv.length})", featureCsv.length <= 1024)

        // Simulate clean secondary device (e.g., Tablet) restoring from Firestore backup
        AdaptiveMlLearningEngine.resetForTest()
        AdaptiveMlLearningEngine.hydrateFromStorage(
            featureWeightsCsv = featureCsv,
            expertWeightsCsv = expertCsv,
            tokenWeightList = emptyList(),
            storedTotalUpdates = before.totalUpdates,
            storedBrierSum = before.meanBrierScore * before.evaluatedEpisodes.coerceAtLeast(1),
            storedEvaluatedEpisodes = before.evaluatedEpisodes,
            storedPositiveCount = before.positiveFeedbackCount,
            storedNegativeCount = before.negativeFeedbackCount,
            storedSyncMs = 1_765_500_000_000L,
            storedDailyMs = 1_765_500_000_000L,
            storedSummary = "Synced"
        )

        val after = AdaptiveMlLearningEngine.getCalibrationSnapshot()
        assertEquals(before.walkForwardDirectionalAccuracyPct, after.walkForwardDirectionalAccuracyPct)
        assertEquals(before.highConvictionAccuracyPct, after.highConvictionAccuracyPct)
        assertEquals(before.trainingEpochsCompleted, after.trainingEpochsCompleted)
        assertEquals(before.walkForwardBarsTrained, after.walkForwardBarsTrained)
        assertEquals(before.brierSkillScorePct, after.brierSkillScorePct, 0.05)
        assertEquals(before.mccScore, after.mccScore, 0.01)
    }
}
