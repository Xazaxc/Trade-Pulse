package com.example

import androidx.activity.ComponentActivity
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.data.AssetCategory
import com.example.data.MarketAssetSnapshot
import com.example.data.MarketHeadline
import com.example.data.NewsSentiment
import com.example.data.PortfolioHolding
import com.example.data.ResolvedAsset
import com.example.data.local.AppPreferencesStore
import com.example.domain.AdaptiveMlLearningEngine
import com.example.domain.AnalysisTaskType
import com.example.domain.AutonomousQuantSwarmEngine
import com.example.domain.Candle
import com.example.domain.GemmaBackgroundEngine
import com.example.domain.GemmaBackgroundRole
import com.example.domain.GemmaBackgroundState
import com.example.domain.MetaAlgorithmEngine
import com.example.domain.PortfolioRebalancingEngine
import com.example.ui.components.SettingsGemmaBackgroundSection
import com.example.ui.theme.TradePulseTheme
import com.example.util.AppLanguage
import kotlin.math.abs
import kotlin.math.sin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class GemmaBackgroundEngineTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val nvdaAsset = ResolvedAsset(
        symbol = "NVDA",
        tvSymbol = "NASDAQ:NVDA",
        dataSymbol = "NVDA",
        displayName = "NVIDIA Corp",
        exchange = "NASDAQ",
        category = AssetCategory.US_STOCK,
        benchmarkSymbol = "FOREXCOM:SPX500"
    )

    private val goldAsset = ResolvedAsset(
        symbol = "XAUUSD",
        tvSymbol = "OANDA:XAUUSD",
        dataSymbol = "GC=F",
        displayName = "Gold Spot",
        exchange = "OANDA",
        category = AssetCategory.FUTURES,
        benchmarkSymbol = "FOREXCOM:SPX500"
    )

    private fun buildTrendingCandles(basePrice: Double, count: Int, drift: Double): List<Candle> {
        return List(count) { idx ->
            val wave = sin(idx * 0.45) * 1.4
            val p = (basePrice + idx * drift + wave).coerceAtLeast(5.0)
            Candle(
                timestampMillis = 1_700_000_000_000L + idx * 86_400_000L,
                label = "D$idx",
                open = p - 0.35,
                high = p + 1.35,
                low = p - 1.15,
                close = p + 0.45,
                volume = 35_000_000L + (idx % 7) * 1_200_000L
            )
        }
    }

    private fun sampleSnapshots(nvdaChangePct: Double = 3.2): Map<String, MarketAssetSnapshot> {
        val nvdaCandles = buildTrendingCandles(110.0, 90, 0.55)
        val goldCandles = buildTrendingCandles(2450.0, 90, 1.80)
        return linkedMapOf(
            nvdaAsset.tvSymbol to MarketAssetSnapshot(
                asset = nvdaAsset,
                lastPrice = nvdaCandles.last().close,
                previousClose = nvdaCandles[nvdaCandles.lastIndex - 1].close,
                changePercent = nvdaChangePct,
                sparklineCloses = nvdaCandles.map { it.close },
                dailyCandles = nvdaCandles
            ),
            goldAsset.tvSymbol to MarketAssetSnapshot(
                asset = goldAsset,
                lastPrice = goldCandles.last().close,
                previousClose = goldCandles[goldCandles.lastIndex - 1].close,
                changePercent = -3.8,
                sparklineCloses = goldCandles.map { it.close },
                dailyCandles = goldCandles
            )
        )
    }

    private fun stressHeadlines(): List<MarketHeadline> = listOf(
        MarketHeadline(
            id = "h1",
            title = "Tariff escalation and inflation spike rattle global equity outlook",
            url = "https://example.com/macro-stress",
            publishedTimeLabel = "30m ago",
            source = "Reuters",
            relatedSymbol = "XAUUSD",
            sentiment = NewsSentiment.BEARISH,
            excerpt = "Geopolitik dan tekanan inflasi memicu arus keluar risiko jangka pendek."
        ),
        MarketHeadline(
            id = "h2",
            title = "NVIDIA posts record datacenter inflow and Blackwell rally guidance",
            url = "https://example.com/nvda-rally",
            publishedTimeLabel = "1h ago",
            source = "Bloomberg",
            relatedSymbol = "NVDA",
            sentiment = NewsSentiment.BULLISH,
            excerpt = "Strong demand growth accelerates quarterly margin expansion."
        ),
        MarketHeadline(
            id = "h3",
            title = "Hawkish central bank warning spurs broad selloff fears",
            url = "https://example.com/hawkish",
            publishedTimeLabel = "2h ago",
            source = "CNBC",
            relatedSymbol = "SPX",
            sentiment = NewsSentiment.BEARISH,
            excerpt = "Rate hike risk remains elevated."
        )
    )

    @Before
    fun setUp() {
        GemmaBackgroundEngine.resetForTest()
        AdaptiveMlLearningEngine.resetForTest()
    }

    @After
    fun tearDown() {
        GemmaBackgroundEngine.resetForTest()
        AdaptiveMlLearningEngine.resetForTest()
    }

    @Test
    fun backgroundCycle_distillsHeadlinesCalibratesSwarmAndGuardsPortfolioRisk() = runBlocking {
        // Before any cycle runs, unprimed GemmaBackgroundEngine returns neutral values
        assertEquals(0.0 to null, GemmaBackgroundEngine.getSwarmCalibrationAdjustment("NVDA", 0.5))
        assertEquals(0, GemmaBackgroundEngine.getPosteriorNudgePct("NVDA"))
        assertEquals(1.0, GemmaBackgroundEngine.getPortfolioKellyRiskMultiplier(), 1e-6)
        assertNull(GemmaBackgroundEngine.getHotInsightForSymbol("NVDA", isId = true))

        val snapshots = sampleSnapshots()
        val headlines = stressHeadlines()

        // Capture Swarm output BEFORE any GemmaBackgroundEngine cycle (cyclesCompleted == 0)
        val swarmBefore = AutonomousQuantSwarmEngine.evaluateSwarm(
            targetSymbol = "NVDA",
            snapshots = snapshots,
            headlines = headlines,
            kalmanStates = emptyList(),
            pageRankScores = emptyMap(),
            prmValidityScore = 0.85,
            baseBullishPosteriorPct = null,
            language = AppLanguage.ID
        )

        val result = GemmaBackgroundEngine.runBackgroundCycle(
            snapshots = snapshots,
            headlines = headlines,
            language = AppLanguage.ID,
            usdToIdrRate = 16_350.0,
            runSource = "UnitTest",
            forceRun = true
        )

        assertEquals(1, result.cyclesCompleted)
        assertEquals(4, result.algorithmsBoostedCount)
        assertTrue(result.lastMacroDigestId.isNotBlank())
        assertTrue(result.symbolBiasPct.containsKey("NVDA"))
        assertTrue(result.macroRiskScorePct in 14..92)
        assertNotNull(GemmaBackgroundEngine.getHotInsightForSymbol("NVDA", isId = true))

        // Pillar 2: Zero directional double-counting — Swarm shift & posterior nudge MUST remain neutral
        assertEquals(0.0 to null, GemmaBackgroundEngine.getSwarmCalibrationAdjustment("NVDA", 0.6))
        assertEquals(0, GemmaBackgroundEngine.getPosteriorNudgePct("NVDA"))

        // Pillar 2 & 9: Bit-for-bit determinism on evaluateSwarm regardless of cyclesCompleted (0 vs > 0)
        val swarmAfter = AutonomousQuantSwarmEngine.evaluateSwarm(
            targetSymbol = "NVDA",
            snapshots = snapshots,
            headlines = headlines,
            kalmanStates = emptyList(),
            pageRankScores = emptyMap(),
            prmValidityScore = 0.85,
            baseBullishPosteriorPct = null,
            language = AppLanguage.ID
        )
        assertEquals(swarmBefore.swarmBullishPosteriorPct, swarmAfter.swarmBullishPosteriorPct)
        assertEquals(swarmBefore.interAgentAgreementPct, swarmAfter.interAgentAgreementPct)
        assertEquals(swarmBefore.recommendedKellyCapPct, swarmAfter.recommendedKellyCapPct, 1e-9)
        assertTrue(swarmAfter.swarmBullishPosteriorPct in 5..95)

        GemmaBackgroundEngine.setRoleEnabled(GemmaBackgroundRole.PROBABILITY_CALIBRATION, false)
        assertEquals(0.0 to null, GemmaBackgroundEngine.getSwarmCalibrationAdjustment("NVDA", 0.6))
        assertEquals(0, GemmaBackgroundEngine.getPosteriorNudgePct("NVDA"))

        val pipelineWithoutCal = MetaAlgorithmEngine.runPipeline(
            rawQuery = "Analisa NVDA",
            taskType = AnalysisTaskType.LIVE_TOPIC_RESEARCH,
            headlines = headlines,
            snapshots = snapshots,
            language = AppLanguage.ID,
            targetAssetSymbol = "NVDA"
        )
        assertTrue(pipelineWithoutCal.bayesianBullishPosteriorPct in 5..95)

        // Check Risk Rebalance Guard multiplier & Kelly note when stress is high
        val holdings = listOf(
            PortfolioHolding(
                id = "h1",
                symbol = nvdaAsset.symbol,
                tvSymbol = nvdaAsset.tvSymbol,
                dataSymbol = nvdaAsset.dataSymbol,
                displayName = nvdaAsset.displayName,
                exchange = nvdaAsset.exchange,
                category = nvdaAsset.category.name,
                quantity = 20.0,
                averagePrice = 110.0
            )
        )
        val planGuarded = PortfolioRebalancingEngine.buildRebalancePlan(
            holdings = holdings,
            snapshots = snapshots,
            customTargets = mapOf(nvdaAsset.tvSymbol to 50.0),
            usdToIdrRate = 16_350.0,
            headlines = headlines,
            language = AppLanguage.ID
        )
        GemmaBackgroundEngine.setRoleEnabled(GemmaBackgroundRole.RISK_REBALANCE_GUARD, false)
        assertEquals(1.0, GemmaBackgroundEngine.getPortfolioKellyRiskMultiplier(), 1e-6)
        assertNull(GemmaBackgroundEngine.getRebalanceMacroNote(isId = true))
        val planUnguarded = PortfolioRebalancingEngine.buildRebalancePlan(
            holdings = holdings,
            snapshots = snapshots,
            customTargets = mapOf(nvdaAsset.tvSymbol to 50.0),
            usdToIdrRate = 16_350.0,
            headlines = headlines,
            language = AppLanguage.ID
        )
        assertTrue(planGuarded.portfolioSignature != planUnguarded.portfolioSignature || result.macroRiskScorePct < 56)
    }

    @Test
    fun preferencesStore_persistsGemmaEnabledAndRoleMask() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val store = AppPreferencesStore(ctx)
        val customMask = GemmaBackgroundRole.encodeMask(
            setOf(
                GemmaBackgroundRole.NEWS_MACRO_DISTILLATION,
                GemmaBackgroundRole.RISK_REBALANCE_GUARD
            )
        )
        store.saveGemmaBgEnabled(false)
        store.saveGemmaBgRolesMask(customMask)

        val reloaded = store.load()
        assertFalse(reloaded.gemmaBgEnabled)
        assertEquals(customMask, reloaded.gemmaBgRolesMask)

        // Verify snapshot persistence across app restarts / GitHub APK updates
        GemmaBackgroundEngine.resetForTest()
        GemmaBackgroundEngine.attachPersistenceHook { json -> store.saveGemmaBgSnapshotJson(json) }
        runBlocking {
            GemmaBackgroundEngine.runBackgroundCycle(
                snapshots = sampleSnapshots(),
                headlines = stressHeadlines(),
                language = AppLanguage.ID,
                runSource = "UpdateSyncTest",
                forceRun = true
            )
        }
        val persistedJson = store.loadGemmaBgSnapshotJson()
        assertTrue(persistedJson.isNotBlank())

        // Simulate fresh process after GitHub APK update
        GemmaBackgroundEngine.resetForTest()
        assertEquals(0, GemmaBackgroundEngine.stateFlow.value.cyclesCompleted)
        GemmaBackgroundEngine.applyPersistedConfig(
            enabled = true,
            rolesMask = GemmaBackgroundRole.DEFAULT_ROLES_MASK,
            snapshotJson = persistedJson
        )
        assertEquals(1, GemmaBackgroundEngine.stateFlow.value.cyclesCompleted)
        assertTrue(GemmaBackgroundEngine.stateFlow.value.lastMacroDigestId.isNotBlank())
        assertEquals("UpdateSyncTest", GemmaBackgroundEngine.stateFlow.value.lastRunSource)
    }

    @Test
    fun settingsGemmaBackgroundSection_tabsRoleSwitchesAndRunNowWorkInteractively() {
        val flow = MutableStateFlow(GemmaBackgroundState())
        var runClickedCount = 0

        composeRule.setContent {
            TradePulseTheme(darkTheme = false) {
                androidx.compose.foundation.layout.Column(
                    modifier = androidx.compose.ui.Modifier.verticalScroll(
                        androidx.compose.foundation.rememberScrollState()
                    )
                ) {
                    SettingsGemmaBackgroundSection(
                        gemmaStateFlow = flow,
                        isId = true,
                        onToggleEnabled = { enabled ->
                            flow.value = flow.value.copy(enabled = enabled)
                        },
                        onToggleRole = { role, isEnabled ->
                            val next = if (isEnabled) flow.value.enabledRoles + role else flow.value.enabledRoles - role
                            flow.value = flow.value.copy(enabledRoles = next)
                        },
                        onRunNow = {
                            runClickedCount++
                            flow.value = flow.value.copy(
                                cyclesCompleted = flow.value.cyclesCompleted + 1,
                                lastMacroDigestId = "Risiko makro 42% • Analisis selesai",
                                symbolBiasPct = mapOf("NVDA" to 7)
                            )
                        }
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_gemma_background_card").assertIsDisplayed()
        composeRule.onNodeWithTag("gemma_status_pill").assertIsDisplayed()
        composeRule.onNodeWithTag("gemma_role_switch_PROBABILITY_CALIBRATION")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        assertFalse(GemmaBackgroundRole.PROBABILITY_CALIBRATION in flow.value.enabledRoles)

        composeRule.onNodeWithTag("gemma_tab_pipeline").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_gemma_run_now_btn").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(1, runClickedCount)
        assertEquals(1, flow.value.cyclesCompleted)

        composeRule.onNodeWithTag("gemma_explainer_disclosure").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("settings_gemma_master_switch").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertFalse(flow.value.enabled)
    }
}
