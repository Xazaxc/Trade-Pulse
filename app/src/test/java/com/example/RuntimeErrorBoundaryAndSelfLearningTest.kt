package com.example

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.data.AssetCategory
import com.example.data.ChartTimeframe
import com.example.data.MarketAssetSnapshot
import com.example.data.MarketHeadline
import com.example.data.NewsSentiment
import com.example.data.NewsTopic
import com.example.data.ResolvedAsset
import com.example.domain.AdaptiveMlLearningEngine
import com.example.domain.AlgorithmSelfHealingSupervisor
import com.example.domain.AutonomousLearningBrainEngine
import com.example.domain.Candle
import com.example.domain.CircuitBreakerState
import com.example.domain.ClassicalMlEnsemble
import com.example.domain.CrashFaultDomain
import com.example.domain.LiveAppDeepRepairRequest
import com.example.domain.LiveCrashAndStagedSelfHealEngine
import com.example.domain.LiveRecoveryAppBridge
import com.example.domain.RemediationPlaybook
import com.example.domain.SelfHealDiagnosisAndCircuitBreakerAlgorithms
import com.example.domain.StagedSelfHealPhase
import com.example.ui.components.BoundaryFaultPhase
import com.example.ui.components.CandlestickChartErrorBoundary
import com.example.ui.components.GlobalRuntimeErrorBoundary
import com.example.ui.components.LocalRuntimeErrorBoundary
import com.example.ui.theme.TradePulseTheme
import com.example.util.AppLanguage
import com.example.util.DisplayCurrency
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicInteger

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class RuntimeErrorBoundaryAndSelfLearningTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val sampleAsset = ResolvedAsset(
        symbol = "NVDA",
        tvSymbol = "NASDAQ:NVDA",
        dataSymbol = "NVDA",
        displayName = "NVIDIA Corp",
        exchange = "NASDAQ",
        category = AssetCategory.US_STOCK,
        benchmarkSymbol = "^GSPC"
    )

    @Before
    fun setUp() {
        AlgorithmSelfHealingSupervisor.resetForTest()
        AdaptiveMlLearningEngine.resetForTest()
        GlobalRuntimeErrorBoundary.resetForTest()
        LiveCrashAndStagedSelfHealEngine.stagedStepDelayMs = 0L
    }

    @After
    fun tearDown() {
        AlgorithmSelfHealingSupervisor.resetForTest()
        AdaptiveMlLearningEngine.resetForTest()
        GlobalRuntimeErrorBoundary.resetForTest()
    }

    @Test
    fun candlestickErrorBoundaryCatchesRuntimeExceptionAndAutoRecovers() {
        val candles = buildStructuredTrendCandles(40, startPrice = 120.0, drift = 0.65)
        val repairCalls = AtomicInteger(0)

        LiveCrashAndStagedSelfHealEngine.registerAppBridge(
            object : LiveRecoveryAppBridge {
                override fun getSnapshotsForRecovery(): Map<String, MarketAssetSnapshot> = emptyMap()
                override fun getHeadlinesForRecovery(): List<MarketHeadline> = emptyList()
                override fun getActiveSymbol(): String = sampleAsset.tvSymbol
                override fun getActiveTimeframe(): String = ChartTimeframe.M1.name
                override fun getLanguage(): AppLanguage = AppLanguage.ID
                override fun executeLiveRepair(request: LiveAppDeepRepairRequest): Boolean {
                    repairCalls.incrementAndGet()
                    return true
                }
                override fun verifyDomainHealthyAfterRepair(domain: CrashFaultDomain, targetSymbol: String?): Boolean = true
            }
        )

        // Hold staged repair momentarily so Compose can observe the fallback UI before recovery finishes
        LiveCrashAndStagedSelfHealEngine.stagedStepDelayMs = 80L

        composeRule.setContent {
            TradePulseTheme {
                CompositionLocalProvider(LocalRuntimeErrorBoundary provides GlobalRuntimeErrorBoundary) {
                    CandlestickChartErrorBoundary(
                        asset = sampleAsset,
                        candles = candles,
                        lastPrice = candles.last().close,
                        changePercent = 2.45,
                        selectedTimeframe = ChartTimeframe.M1,
                        currency = DisplayCurrency.USD,
                        usdToIdrRate = 16_350.0,
                        language = AppLanguage.ID,
                        onRetryResetChart = {},
                        onSwitchSafeLineMode = {}
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp)
                                .testTag("live_chart_child")
                        ) {
                            Text("Live Chart Ready")
                        }
                    }
                }
            }
        }

        // Initially healthy: live chart child is visible
        composeRule.onNodeWithTag("live_chart_child").assertExists()

        // Inject a runtime exception inside guarded chart operation (forcing Tier 2 staged processing)
        val fallbackValue = GlobalRuntimeErrorBoundary.guardOperation(
            moduleKey = LiveCrashAndStagedSelfHealEngine.MODULE_CANDLESTICK_CHART,
            operationTag = "candlestick_timeframe_switch_state",
            fallback = -1,
            contextSymbol = sampleAsset.tvSymbol,
            timeframe = ChartTimeframe.M1.name,
            language = AppLanguage.ID,
            allowImmediateRepair = false
        ) {
            throw IllegalStateException("Simulated NaN scale division in candlestick viewport")
        }
        assertEquals(-1, fallbackValue)

        // Fallback UI must be rendered while staged deep processing runs (no force close!)
        composeRule.waitUntil(timeoutMillis = 3_000L) {
            composeRule.onAllNodesWithTag("candlestick_error_boundary_fallback").fetchSemanticsNodes().isNotEmpty() ||
                GlobalRuntimeErrorBoundary.getModuleState(LiveCrashAndStagedSelfHealEngine.MODULE_CANDLESTICK_CHART).phase == BoundaryFaultPhase.AUTO_RECOVERED
        }

        // Wait for staged async self-heal to finish and restore the live chart automatically
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            GlobalRuntimeErrorBoundary.getModuleState(LiveCrashAndStagedSelfHealEngine.MODULE_CANDLESTICK_CHART).phase == BoundaryFaultPhase.AUTO_RECOVERED
        }
        composeRule.waitForIdle()

        assertTrue("Bridge live repair should have executed during staged recovery", repairCalls.get() >= 1)
        composeRule.onNodeWithTag("live_chart_child").assertExists()
        composeRule.onNodeWithTag("candlestick_auto_recovered_badge").assertExists()
    }

    @Test
    fun uncaughtFatalCrashPersistsSynchronouslyAndAutoHealsOnNextStartup() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val bridgeRepairs = AtomicInteger(0)

        LiveCrashAndStagedSelfHealEngine.registerAppBridge(
            object : LiveRecoveryAppBridge {
                override fun getSnapshotsForRecovery(): Map<String, MarketAssetSnapshot> = emptyMap()
                override fun getHeadlinesForRecovery(): List<MarketHeadline> = emptyList()
                override fun getActiveSymbol(): String = sampleAsset.tvSymbol
                override fun getActiveTimeframe(): String = ChartTimeframe.W1.name
                override fun getLanguage(): AppLanguage = AppLanguage.ID
                override fun executeLiveRepair(request: LiveAppDeepRepairRequest): Boolean {
                    bridgeRepairs.incrementAndGet()
                    return true
                }
                override fun verifyDomainHealthyAfterRepair(domain: CrashFaultDomain, targetSymbol: String?): Boolean = true
            }
        )

        val simulatedCrash = RuntimeException("Candlestick viewport index out of bounds during W1 switch").apply {
            stackTrace = arrayOf(
                StackTraceElement("com.example.ui.components.InteractiveCandlestickChartKt", "InteractiveCandlestickChart", "InteractiveCandlestickChart.kt", 312),
                StackTraceElement("com.example.ui.components.NativeCandlestickChartKt", "NativeCandlestickChart", "NativeCandlestickChart.kt", 118)
            )
        }

        val persisted = LiveCrashAndStagedSelfHealEngine.recordFatalCrashSynchronously(
            context = ctx,
            threadName = "main",
            throwable = simulatedCrash
        )
        assertEquals(CrashFaultDomain.CANDLESTICK_CHART, persisted.domain)
        assertNotNull("Pending crash must be persisted on disk", LiveCrashAndStagedSelfHealEngine.readPendingCrashRecord(ctx))

        val recoveryResult = LiveCrashAndStagedSelfHealEngine.processPendingPostCrashRecovery(ctx, AppLanguage.ID)
        assertNotNull(recoveryResult)
        assertEquals(StagedSelfHealPhase.RESOLVED_AND_UPDATED, recoveryResult?.phase)
        assertTrue(recoveryResult?.isPostForceCloseRecovery == true)
        assertTrue("Bridge repair must run during startup post-crash healing", bridgeRepairs.get() >= 1)
        assertNull("Repaired crash should be cleared from pending slot", LiveCrashAndStagedSelfHealEngine.readPendingCrashRecord(ctx))
        assertTrue(
            "Learned remediation rules should record the healed crash signature",
            LiveCrashAndStagedSelfHealEngine.getLearnedRemediationRules().isNotEmpty()
        )
    }

    @Test
    fun cusumCircuitBreakerBayesianClassifierAndUcbBanditExecuteMathematically() {
        val baseTime = 1_750_000_000_000L
        val mod = "test_chart_module"

        // 1. Page's CUSUM burst detector trips Circuit Breaker from CLOSED -> OPEN
        var snap = SelfHealDiagnosisAndCircuitBreakerAlgorithms.recordFaultAndUpdateCircuitBreaker(mod, 1.3, baseTime)
        snap = SelfHealDiagnosisAndCircuitBreakerAlgorithms.recordFaultAndUpdateCircuitBreaker(mod, 1.3, baseTime + 1_000L)
        snap = SelfHealDiagnosisAndCircuitBreakerAlgorithms.recordFaultAndUpdateCircuitBreaker(mod, 1.3, baseTime + 2_000L)
        assertEquals(CircuitBreakerState.OPEN, snap.state)
        assertTrue("CUSUM stat should exceed threshold on burst", snap.cusumStatistic >= 2.2)

        val closedSnap = SelfHealDiagnosisAndCircuitBreakerAlgorithms.recordRecoverySuccess(mod, fullClose = true, nowEpochMs = baseTime + 5_000L)
        assertEquals(CircuitBreakerState.CLOSED, closedSnap.state)

        // 2. Bayesian stack-trace classifier isolates distinct fault domains
        val chartErr = IllegalArgumentException("Invalid candlestick viewport bounds")
        val chartDiag = SelfHealDiagnosisAndCircuitBreakerAlgorithms.classifyRootCauseBayesian(
            throwable = chartErr,
            stackSignature = "InteractiveCandlestickChart.drawCandles:220",
            moduleHint = LiveCrashAndStagedSelfHealEngine.MODULE_CANDLESTICK_CHART
        )
        assertEquals(CrashFaultDomain.CANDLESTICK_CHART, chartDiag.primaryDomain)
        assertTrue("Posterior confidence should be decisive", chartDiag.posteriorConfidence >= 0.45)

        val portfolioDiag = SelfHealDiagnosisAndCircuitBreakerAlgorithms.classifyRootCauseBayesian(
            throwable = IllegalStateException("Firestore portfolio watchlist sync failure"),
            stackSignature = "CloudPortfolioRepository.syncHoldings:88",
            moduleHint = "portfolio_sync"
        )
        assertEquals(CrashFaultDomain.PORTFOLIO_SYNC, portfolioDiag.primaryDomain)

        // 3. Beta-Bernoulli UCB1 bandit learns optimal playbook from verified outcomes
        repeat(6) {
            SelfHealDiagnosisAndCircuitBreakerAlgorithms.recordPlaybookOutcome(
                domain = CrashFaultDomain.CANDLESTICK_CHART,
                playbook = RemediationPlaybook.SURGICAL_CACHE_SANITIZE,
                succeeded = false
            )
            SelfHealDiagnosisAndCircuitBreakerAlgorithms.recordPlaybookOutcome(
                domain = CrashFaultDomain.CANDLESTICK_CHART,
                playbook = RemediationPlaybook.VIEWPORT_RESET_AND_RECOMPUTE,
                succeeded = true
            )
        }
        val goodRate = SelfHealDiagnosisAndCircuitBreakerAlgorithms.getPlaybookSuccessRatePct(
            CrashFaultDomain.CANDLESTICK_CHART,
            RemediationPlaybook.VIEWPORT_RESET_AND_RECOMPUTE
        )
        val badRate = SelfHealDiagnosisAndCircuitBreakerAlgorithms.getPlaybookSuccessRatePct(
            CrashFaultDomain.CANDLESTICK_CHART,
            RemediationPlaybook.SURGICAL_CACHE_SANITIZE
        )
        assertTrue("Winning playbook posterior ($goodRate%) must significantly beat failing playbook ($badRate%)", goodRate > badRate + 35)
    }

    @Test
    fun comprehensionVerifiedSelfLearningAcceptsValidTrendAndGuardsAgainstAdversarialNoise() {
        val trendCandles = buildStructuredTrendCandles(96, startPrice = 100.0, drift = 0.55)
        val trendSnap = buildSnapshot(sampleAsset, trendCandles)
        val headlines = listOf(
            MarketHeadline(
                id = "h1",
                title = "NVDA surges on strong institutional data-center demand",
                url = "",
                publishedTimeLabel = "Now",
                source = "Reuters",
                publishedEpochSec = System.currentTimeMillis() / 1000L,
                sentiment = NewsSentiment.BULLISH,
                relatedSymbol = "NVDA",
                topic = NewsTopic.MARKET_ANALYSIS
            )
        )

        val summary = AdaptiveMlLearningEngine.trainWalkForwardFromHistoricalCandles(
            snapshots = mapOf(sampleAsset.tvSymbol to trendSnap),
            headlines = headlines,
            forceContinuousRefinement = true
        )
        assertTrue("Should train on real walk-forward bars", summary.trainedBars >= 20)

        val compAfterValid = AdaptiveMlLearningEngine.comprehensionReportFlow.value
        assertTrue(
            "Valid structured training must pass >=3/4 causal probes (got ${compAfterValid.causalProbesPassed})",
            compAfterValid.causalProbesPassed >= 3
        )
        assertTrue(
            "Comprehension score must be high (${compAfterValid.comprehensionScorePct}%)",
            compAfterValid.comprehensionScorePct >= 75
        )
        assertTrue(
            "Gate should accept or proximally damp healthy learning (was ${compAfterValid.generalizationGateStatus})",
            compAfterValid.generalizationGateStatus == "ACCEPTED" || compAfterValid.generalizationGateStatus == "DAMPED_PROXIMAL"
        )

        // Now feed an adversarial zig-zag regime where momentum flips immediately into crashes
        val adversarialCandles = buildAdversarialFlipCandles(96, startPrice = 100.0)
        val advAsset = sampleAsset.copy(symbol = "ADVX", tvSymbol = "NASDAQ:ADVX", dataSymbol = "ADVX")
        val advSnap = buildSnapshot(advAsset, adversarialCandles)
        AdaptiveMlLearningEngine.trainWalkForwardFromHistoricalCandles(
            snapshots = mapOf(advAsset.tvSymbol to advSnap),
            headlines = emptyList(),
            forceContinuousRefinement = true
        )

        // Verify the model NEVER lost fundamental directional comprehension even after adversarial candles
        val bullFeat = AdaptiveMlLearningEngine.buildMarketFeatureVector(
            kalmanVelPct = 2.2,
            hurstH = 0.65,
            ouZScore = -0.3,
            smartMoneyFlow = 0.7,
            vpinToxicity = 0.25,
            nlpPolarity = 0.6,
            hawkesIntensity = 0.6,
            rsi14 = 58.0,
            garchAnnVolPct = 18.0
        )
        val bearFeat = AdaptiveMlLearningEngine.buildMarketFeatureVector(
            kalmanVelPct = -2.2,
            hurstH = 0.65,
            ouZScore = 0.5,
            smartMoneyFlow = -0.7,
            vpinToxicity = 0.7,
            nlpPolarity = -0.6,
            hawkesIntensity = 0.7,
            rsi14 = 38.0,
            garchAnnVolPct = 42.0
        )
        val pBull = AdaptiveMlLearningEngine.predictMarketBullishProb(bullFeat)
        val pBear = AdaptiveMlLearningEngine.predictMarketBullishProb(bearFeat)
        assertTrue(
            "Comprehension gate must preserve bullish > bearish causality (pBull=$pBull, pBear=$pBear)",
            pBull > pBear + 0.12
        )
    }

    @Test
    fun auditedClassicalEnsembleAndBrainEngineWorkWithoutProxyOrMemoryPoisoning() {
        val candles = buildStructuredTrendCandles(36, startPrice = 150.0, drift = 0.80)
        val feat = AdaptiveMlLearningEngine.buildMarketFeatureVector(
            kalmanVelPct = 1.8,
            hurstH = 0.64,
            ouZScore = -0.25,
            smartMoneyFlow = 0.55,
            vpinToxicity = 0.30,
            nlpPolarity = 0.45,
            hawkesIntensity = 0.55,
            rsi14 = 59.0,
            garchAnnVolPct = 21.0
        )

        // With real candles passed directly, LSTM & Transformer are genuinely computed (not hardcoded 50% placeholder)
        val withCandles = ClassicalMlEnsemble.evaluate(
            features = feat,
            snapshot = null,
            useCanonicalWeights = false,
            candles = candles
        )
        val withoutCandles = ClassicalMlEnsemble.evaluate(
            features = feat,
            snapshot = null,
            useCanonicalWeights = false,
            candles = null
        )
        assertEquals(50, withoutCandles.lstmSequenceProbPct)
        assertEquals(50, withoutCandles.transformerProbPct)
        assertTrue(
            "Real candles must activate genuine LSTM/Transformer forecasts (lstm=${withCandles.lstmSequenceProbPct}, tf=${withCandles.transformerProbPct})",
            withCandles.lstmSequenceProbPct != 50 || withCandles.transformerProbPct != 50
        )

        // Canonical determinism remains 100% intact
        val canon1 = ClassicalMlEnsemble.evaluate(feat, snapshot = null, useCanonicalWeights = true, candles = candles)
        val canon2 = ClassicalMlEnsemble.evaluate(feat, snapshot = null, useCanonicalWeights = true, candles = candles)
        assertEquals(canon1, canon2)

        // Ambiguous query in AutonomousLearningBrainEngine must NOT self-poison QA memory on low confidence
        val (_, p1) = AutonomousLearningBrainEngine.classifyIntentPreTrained(
            question = "qwertyzxv blorpfungle snarkle",
            detectedSymbols = emptyList(),
            hasMoneyNumber = false
        )
        val (_, p2) = AutonomousLearningBrainEngine.classifyIntentPreTrained(
            question = "qwertyzxv blorpfungle snarkle",
            detectedSymbols = emptyList(),
            hasMoneyNumber = false
        )
        assertEquals(
            "Ambiguous low-confidence query must not self-reinforce probability via unverified memory writes",
            p1,
            p2,
            1e-6
        )
    }

    private fun buildStructuredTrendCandles(count: Int, startPrice: Double, drift: Double): List<Candle> {
        val baseTs = 1_720_000_000_000L
        var price = startPrice
        return List(count) { i ->
            val wave = if (i % 7 == 0) -drift * 0.45 else drift * (0.7 + (i % 3) * 0.25)
            val open = price
            val close = (price + wave).coerceAtLeast(10.0)
            val high = maxOf(open, close) + 0.9
            val low = (minOf(open, close) - 0.6).coerceAtLeast(5.0)
            price = close
            Candle(
                timestampMillis = baseTs + i * 86_400_000L,
                label = "D$i",
                open = open,
                high = high,
                low = low,
                close = close,
                volume = 1_500_000L + i * 18_000L
            )
        }
    }

    private fun buildAdversarialFlipCandles(count: Int, startPrice: Double): List<Candle> {
        val baseTs = 1_725_000_000_000L
        var price = startPrice
        return List(count) { i ->
            // Alternate 3 up bars then 3 sharp down bars so trailing momentum strictly predicts the opposite
            val block = (i / 3) % 2
            val step = if (block == 0) 2.2 else -2.15
            val open = price
            val close = (price + step).coerceAtLeast(20.0)
            val high = maxOf(open, close) + 1.2
            val low = (minOf(open, close) - 1.2).coerceAtLeast(10.0)
            price = close
            Candle(
                timestampMillis = baseTs + i * 86_400_000L,
                label = "A$i",
                open = open,
                high = high,
                low = low,
                close = close,
                volume = 900_000L + (i % 5) * 40_000L
            )
        }
    }

    private fun buildSnapshot(asset: ResolvedAsset, candles: List<Candle>): MarketAssetSnapshot {
        val last = candles.last().close
        val prev = candles[candles.size - 2].close
        return MarketAssetSnapshot(
            asset = asset,
            lastPrice = last,
            previousClose = prev,
            changePercent = ((last - prev) / prev) * 100.0,
            sparklineCloses = candles.takeLast(24).map { it.close },
            dailyCandles = candles,
            lastUpdatedMillis = System.currentTimeMillis(),
            dataSource = "TEST"
        )
    }
}
