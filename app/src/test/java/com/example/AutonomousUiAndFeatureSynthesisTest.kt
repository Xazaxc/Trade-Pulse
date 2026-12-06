package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.domain.AdaptiveUserPersona
import com.example.domain.AlgorithmSelfHealingSupervisor
import com.example.domain.AppExecutionLogBus
import com.example.domain.AutonomousFeatureSynthesizerEngine
import com.example.domain.AutonomousUiSelfHealingEngine
import com.example.domain.HomeSectionSlot
import com.example.domain.MonitorStatus
import com.example.domain.SynthesizedFeatureType
import com.example.domain.UiDefectType
import com.example.domain.UiNodeGeometrySample
import com.example.domain.UiScreenRole
import com.example.domain.UiTextLayoutSample
import com.example.util.AppLanguage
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
class AutonomousUiAndFeatureSynthesisTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("tradepulse_autonomous_ui_self_heal_v1", Context.MODE_PRIVATE)
            .edit().clear().commit()
        context.getSharedPreferences("tradepulse_autonomous_feature_synth_v1", Context.MODE_PRIVATE)
            .edit().clear().commit()
        AutonomousUiSelfHealingEngine.resetForTest()
        AutonomousFeatureSynthesizerEngine.resetForTest()
        AlgorithmSelfHealingSupervisor.resetForTest()
        AppExecutionLogBus.clear()
    }

    @After
    fun tearDown() {
        AutonomousUiSelfHealingEngine.resetForTest()
        AutonomousFeatureSynthesizerEngine.resetForTest()
        AlgorithmSelfHealingSupervisor.resetForTest()
        AppExecutionLogBus.clear()
    }

    @Test
    fun uiSelfHealer_detectsOverlapMisalignmentOffCenterTextOverflowAndHealsPostExit() {
        val now = 1_770_000_000_000L

        // 1. Sibling overlap + vertical misalignment in portfolio_quant header
        AutonomousUiSelfHealingEngine.recordNodeGeometry(
            UiNodeGeometrySample(
                screenId = "portfolio_quant",
                nodeId = "title_node",
                groupId = "quant_header",
                rowBaselineGroup = "quant_row",
                role = UiScreenRole.PORTFOLIO_ANALYTICS,
                leftDp = 16f,
                topDp = 100f,
                rightDp = 240f,
                bottomDp = 148f,
                viewportWidthDp = 360f,
                viewportHeightDp = 780f,
                sampledAtMs = now
            )
        )
        AutonomousUiSelfHealingEngine.recordNodeGeometry(
            UiNodeGeometrySample(
                screenId = "portfolio_quant",
                nodeId = "gear_icon",
                groupId = "quant_header",
                rowBaselineGroup = "quant_row",
                role = UiScreenRole.PORTFOLIO_ANALYTICS,
                leftDp = 228f, // overlaps title_node by 12dp horizontally
                topDp = 107f,  // centerY = 123f vs title centerY = 124f; make larger shift
                rightDp = 266f,
                bottomDp = 143f, // height = 36dp (< 44dp touch target!), centerY = 125f
                viewportWidthDp = 360f,
                viewportHeightDp = 780f,
                isInteractive = true,
                sampledAtMs = now
            )
        )
        AutonomousUiSelfHealingEngine.recordNodeGeometry(
            UiNodeGeometrySample(
                screenId = "portfolio_quant",
                nodeId = "extra_badge",
                groupId = "quant_header_2",
                rowBaselineGroup = "quant_row",
                role = UiScreenRole.PORTFOLIO_ANALYTICS,
                leftDp = 280f,
                topDp = 112f, // centerY = 132f vs 124f (8dp vertical drift)
                rightDp = 350f,
                bottomDp = 152f,
                viewportWidthDp = 360f,
                viewportHeightDp = 780f,
                sampledAtMs = now
            )
        )

        // 2. Horizontal off-center element + viewport edge clip + text overflow
        AutonomousUiSelfHealingEngine.recordNodeGeometry(
            UiNodeGeometrySample(
                screenId = "nav_chrome",
                nodeId = "centered_pill",
                role = UiScreenRole.CHROME_NAVIGATION,
                leftDp = 60f,
                topDp = 700f,
                rightDp = 370f, // clips right viewport edge (360f)
                bottomDp = 752f,
                parentLeftDp = 0f,
                parentTopDp = 690f,
                parentRightDp = 360f,
                parentBottomDp = 760f,
                viewportWidthDp = 360f,
                viewportHeightDp = 780f,
                expectCenteredInParent = true,
                sampledAtMs = now
            )
        )
        AutonomousUiSelfHealingEngine.recordTextLayout(
            UiTextLayoutSample(
                screenId = "nav_chrome",
                nodeId = "nav_label_portfolio",
                role = UiScreenRole.CHROME_NAVIGATION,
                hasVisualOverflow = true,
                didOverflowWidth = true,
                didOverflowHeight = false,
                lineCount = 1,
                maxLines = 1,
                textLength = 14,
                sampledAtMs = now
            )
        )

        val defects = AutonomousUiSelfHealingEngine.detectLayoutDefectsFromCollectedData()
        val types = defects.map { it.type }.toSet()
        assertTrue("Expected SIBLING_OVERLAP, got $types", UiDefectType.SIBLING_OVERLAP in types)
        assertTrue("Expected VERTICAL_MISALIGNMENT, got $types", UiDefectType.VERTICAL_MISALIGNMENT in types)
        assertTrue("Expected TOUCH_TARGET_TOO_SMALL, got $types", UiDefectType.TOUCH_TARGET_TOO_SMALL in types)
        assertTrue("Expected OFF_CENTER_HORIZONTAL, got $types", UiDefectType.OFF_CENTER_HORIZONTAL in types)
        assertTrue("Expected VIEWPORT_CLIP, got $types", UiDefectType.VIEWPORT_CLIP in types)
        assertTrue("Expected TEXT_OVERFLOW, got $types", UiDefectType.TEXT_OVERFLOW in types)

        // Execute post-exit optimization
        val healReport = AutonomousUiSelfHealingEngine.runPostExitOptimizationSync(context, AppLanguage.ID)
        val healed = healReport.updatedProfile
        assertTrue(healReport.persistedSuccessfully)
        assertTrue(healed.isSafeAndBounded())
        assertTrue(healed.totalDefectsAutoRepaired >= 5)
        assertTrue(healed.postExitOptimizationRuns >= 1)

        val navPatch = healed.patchFor("nav_chrome")
        assertTrue("Nav text scale should tighten on overflow", navPatch.textScaleMultiplier < 1.0f)
        assertTrue("Off-center defect should enable strict centering", navPatch.enforceStrictCentering)

        val quantPatch = healed.patchFor("portfolio_quant")
        assertTrue("Overlap should add extra spacing", quantPatch.extraItemSpacingDp > 0f)
        assertTrue("Small touch target should raise floor", quantPatch.minTouchTargetFloorDp >= 48f)

        // Simulate clean restart & verify boot-canary clears after render verification
        AutonomousUiSelfHealingEngine.resetForTest()
        val reloaded = AutonomousUiSelfHealingEngine.loadPersistedProfile(context)
        assertTrue(reloaded.isSafeAndBounded())
        assertEquals(0, reloaded.rollbackCount)
        assertTrue(reloaded.totalDefectsAutoRepaired >= 5)
        AutonomousUiSelfHealingEngine.markActiveProfileRenderVerified(context)
    }

    @Test
    fun uiSelfHealer_bootCanaryAutomaticallyRollsBackAfterSimulatedCrash() {
        // First, persist a known healthy verified baseline
        val healthy = AutonomousUiSelfHealingEngine.runPostExitOptimizationSync(context, AppLanguage.ID).updatedProfile
        assertTrue(healthy.isSafeAndBounded())
        AutonomousUiSelfHealingEngine.markActiveProfileRenderVerified(context)

        // Inject a pending post-exit patch and DO NOT call markActiveProfileRenderVerified (simulating force close!)
        AutonomousUiSelfHealingEngine.recordTextLayout(
            UiTextLayoutSample(
                screenId = "markets_wealth_card",
                nodeId = "wealth_title",
                hasVisualOverflow = true,
                didOverflowWidth = true,
                didOverflowHeight = false,
                lineCount = 1,
                maxLines = 1,
                textLength = 24
            )
        )
        AutonomousUiSelfHealingEngine.runPostExitOptimizationSync(context, AppLanguage.ID)

        // First boot sets canary=true; simulate crash before markActiveProfileRenderVerified is called
        AutonomousUiSelfHealingEngine.resetForTest()
        AutonomousUiSelfHealingEngine.loadPersistedProfile(context)

        // Next boot detects unfinished boot canary and automatically rolls back safely!
        AutonomousUiSelfHealingEngine.resetForTest()
        val recovered = AutonomousUiSelfHealingEngine.loadPersistedProfile(context)
        assertTrue(recovered.isSafeAndBounded())
        assertTrue("Expected automatic rollback count >= 1", recovered.rollbackCount >= 1)
    }

    @Test
    fun uiSelfHealer_survivesCorruptFuzzedCoordinatesWithoutCrashing() {
        repeat(150) { idx ->
            AutonomousUiSelfHealingEngine.recordNodeGeometry(
                UiNodeGeometrySample(
                    screenId = "fuzz_${idx % 20}",
                    nodeId = "node_$idx",
                    leftDp = if (idx % 3 == 0) Float.NaN else -1000f,
                    topDp = if (idx % 4 == 0) Float.POSITIVE_INFINITY else 500f,
                    rightDp = -2000f,
                    bottomDp = 100f
                )
            )
        }
        val profile = AutonomousUiSelfHealingEngine.runPostExitOptimizationSync(context, AppLanguage.ID).updatedProfile
        assertTrue(profile.isSafeAndBounded())
    }

    @Test
    fun featureSynthesizer_learnsGoldAndStockBehaviorAndRebuildsPersonalizedFeatures() {
        val baseTime = 1_770_000_000_000L
        AutonomousFeatureSynthesizerEngine.onSessionStarted(context, nowMs = baseTime)

        // User repeatedly interacts with Gold & Portfolio + checks BBCA stock
        repeat(4) {
            AutonomousFeatureSynthesizerEngine.recordTabSelected("PORTFOLIO", nowMs = baseTime + it * 2000L)
            AutonomousFeatureSynthesizerEngine.recordTapAction(
                actionId = "gold_refresh_antam",
                labelId = "Cek Harga Antam",
                labelEn = "Check Antam Price",
                category = "PORTFOLIO_GOLD",
                nowMs = baseTime + it * 2500L
            )
        }
        AutonomousFeatureSynthesizerEngine.recordStockOpened(
            tvSymbol = "IDX:BBCA",
            symbol = "BBCA",
            displayName = "Bank Central Asia",
            categoryName = "IDX_STOCK",
            nowMs = baseTime + 15_000L
        )
        AutonomousFeatureSynthesizerEngine.recordStockDwellExplicit(
            tvSymbol = "IDX:BBCA",
            symbol = "BBCA",
            displayName = "Bank Central Asia",
            categoryName = "IDX_STOCK",
            dwellMs = 45_000L,
            nowMs = baseTime + 60_000L
        )
        AutonomousFeatureSynthesizerEngine.recordChartTimeframeSelected(
            timeframeLabel = "1W",
            tvSymbol = "IDX:BBCA",
            nowMs = baseTime + 65_000L
        )

        val bp = AutonomousFeatureSynthesizerEngine.rebuildAndPersistSync(context, AppLanguage.ID, "TestRebuild")
        assertTrue(bp.isSafeAndValid())
        assertEquals(AdaptiveUserPersona.GOLD_WEALTH_ACCUMULATOR, bp.persona)
        assertEquals(HomeSectionSlot.WEALTH_SUMMARY, bp.homeSectionOrder.first())
        assertTrue(bp.synthesizedFeatures.any { it.type == SynthesizedFeatureType.GOLD_ANTAM_PULSE_CARD })
        assertTrue(bp.synthesizedFeatures.any { it.type == SynthesizedFeatureType.FAVORITE_STOCKS_LIVE_RADAR })
        assertTrue(bp.topStocks.any { it.symbol == "BBCA" })

        // Verify pin / dismiss / persistence across restart
        AutonomousFeatureSynthesizerEngine.dismissSynthesizedFeature(context, "feat_cadence_briefing", AppLanguage.ID)
        AutonomousFeatureSynthesizerEngine.resetForTest()
        val hydrated = AutonomousFeatureSynthesizerEngine.loadPersistedState(context)
        assertTrue(hydrated.isSafeAndValid())
        assertEquals(AdaptiveUserPersona.GOLD_WEALTH_ACCUMULATOR, hydrated.persona)
        assertFalse(hydrated.synthesizedFeatures.any { it.featureId == "feat_cadence_briefing" })
    }

    @Test
    fun featureSynthesizer_adaptsForActiveMomentumTraderAndSupervisorSelfHealsBothS13AndS14() {
        val baseTime = 1_770_050_000_000L
        AutonomousFeatureSynthesizerEngine.onSessionStarted(context, nowMs = baseTime)

        // Rapidly checks NVDA & BTC with 1S chart and price alerts
        repeat(4) { i ->
            AutonomousFeatureSynthesizerEngine.recordStockOpened(
                tvSymbol = "NASDAQ:NVDA",
                symbol = "NVDA",
                displayName = "NVIDIA Corp",
                categoryName = "US_STOCK",
                nowMs = baseTime + i * 3000L
            )
            AutonomousFeatureSynthesizerEngine.recordChartTimeframeSelected(
                timeframeLabel = "1S",
                tvSymbol = "NASDAQ:NVDA",
                nowMs = baseTime + i * 3100L
            )
        }
        AutonomousFeatureSynthesizerEngine.recordTapAction(
            actionId = "add_price_alert",
            labelId = "Alert Harga",
            labelEn = "Price Alert",
            category = "PRICE_ALERT",
            nowMs = baseTime + 15_000L
        )

        val traderBp = AutonomousFeatureSynthesizerEngine.rebuildAndPersistSync(context, AppLanguage.ID, "TraderTest")
        assertEquals(AdaptiveUserPersona.ACTIVE_SCALPER_TRADER, traderBp.persona)
        assertEquals("1S", traderBp.preferredChartTimeframe)
        assertEquals(HomeSectionSlot.SYNTHESIZED_STUDIO, traderBp.homeSectionOrder.first())

        // Verify AlgorithmSelfHealingSupervisor detects and heals both S13 (UI Self-Healer) and S14 (Behavioral Feature Synthesizer)
        val report = AlgorithmSelfHealingSupervisor.runControlledFaultInjectionSelfTest(
            snapshots = emptyMap(),
            headlines = emptyList(),
            language = AppLanguage.ID
        )
        val s13 = report.outcomes.firstOrNull { it.monitorId == AutonomousUiSelfHealingEngine.MONITOR_ID }
        val s14 = report.outcomes.firstOrNull { it.monitorId == AutonomousFeatureSynthesizerEngine.MONITOR_ID }
        assertNotNull("Expected S13 UI Runtime Self-Healer outcome", s13)
        assertNotNull("Expected S14 Behavioral Feature Synthesizer outcome", s14)
        assertEquals(MonitorStatus.REPAIRED, s13?.status)
        assertEquals(MonitorStatus.REPAIRED, s14?.status)
    }
}
