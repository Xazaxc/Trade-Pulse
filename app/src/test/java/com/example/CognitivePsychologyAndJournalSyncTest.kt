package com.example

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.data.AssetCategory
import com.example.data.MarketAssetSnapshot
import com.example.data.PortfolioHolding
import com.example.data.ResolvedAsset
import com.example.data.TradingFeaturesRepository
import com.example.domain.Candle
import com.example.domain.CognitiveArchetype
import com.example.domain.CognitivePsychologyEngine
import com.example.domain.JournalEntryRecord
import com.example.domain.PredictionDirection
import com.example.domain.PricePredictionRecord
import com.example.domain.TradePsychologyTag
import com.example.domain.TradingJournalAnalyticsEngine
import com.example.domain.UserPsychologyProfile
import com.example.ui.components.AddJournalEntryDialog
import com.example.ui.screens.AssetDetailScreen
import com.example.ui.screens.CalculatorScreen
import com.example.ui.screens.PortfolioScreen
import com.example.ui.theme.TradePulseTheme
import com.example.util.AppLanguage
import com.example.util.DisplayCurrency
import com.example.viewmodel.PortfolioListUiState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.math.sin

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class CognitivePsychologyAndJournalSyncTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun sampleAsset(symbol: String = "NVDA"): ResolvedAsset = ResolvedAsset(
        symbol = symbol,
        tvSymbol = "NASDAQ:$symbol",
        dataSymbol = symbol,
        displayName = "$symbol Corp",
        exchange = "NASDAQ",
        category = AssetCategory.US_STOCK,
        benchmarkSymbol = "FOREXCOM:SPX500"
    )

    private fun buildSampleCandles(count: Int = 40, basePrice: Double = 120.0): List<Candle> =
        List(count) { i ->
            val close = basePrice + i * 0.65 + sin(i * 0.3) * 2.1
            Candle(
                timestampMillis = 1_760_000_000_000L + i * 86_400_000L,
                label = "D$i",
                open = close - 0.5,
                high = close + 1.2,
                low = close - 1.1,
                close = close,
                volume = 1_500_000L
            )
        }

    @Test
    fun cognitivePsychologyEngine_evaluatesArchetypesGuardrailsAndPredictionsAccurately() {
        val asset = sampleAsset("NVDA")
        val candles = buildSampleCandles()
        val snapshots = mapOf(
            asset.tvSymbol to MarketAssetSnapshot(
                asset = asset,
                lastPrice = candles.last().close,
                previousClose = candles.first().close,
                changePercent = 4.5,
                sparklineCloses = candles.map { it.close },
                dailyCandles = candles
            )
        )

        val questions = CognitivePsychologyEngine.buildInteractiveQuestions(snapshots, language = AppLanguage.ID)
        assertEquals(8, questions.size)
        assertNotNull(questions.first().marketPrompt)
        assertEquals("NVDA", questions.first().marketPrompt?.symbol)

        // Systematic, calm answers yield SYSTEMATIC_STRATEGIST
        val systematicAnswers = mapOf(
            "q1_live_pred_momentum" to "q1_wait_pullback",
            "q2_fomo_spike" to "q2_let_it_go",
            "q3_stoploss_pain" to "q3_honor_sl",
            "q4_live_pred_structure" to "q4_calm_data_bull",
            "q5_profit_patience" to "q5_hold_or_trail",
            "q6_revenge_loop" to "q6_cool_off",
            "q7_signal_vs_hype" to "q7_trust_data",
            "q8_risk_comfort" to "q8_low_1pct"
        )
        val systematicProfile = CognitivePsychologyEngine.evaluateProfile(
            answers = systematicAnswers,
            questions = questions,
            predictions = listOf(
                PricePredictionRecord("p1", "NVDA", asset.tvSymbol, 130.0, PredictionDirection.BULLISH, 68, "Support", "STRONG_BUY", 100L, 134.0, 3.07, true)
            ),
            journalAnalytics = TradingJournalAnalyticsEngine.evaluate(
                listOf(
                    JournalEntryRecord("j1", "NVDA", asset.tvSymbol, "LONG", 120.0, 132.0, 5.0, 10.0, "Breakout konfirmasi", "TP1", TradePsychologyTag.DISCIPLINED, "STRONG_BUY", 82, true, "CLOSED", 1000L)
                )
            )
        )
        assertEquals(CognitiveArchetype.SYSTEMATIC_STRATEGIST, systematicProfile.archetype)
        assertTrue(systematicProfile.readinessScore >= 75)
        assertTrue(systematicProfile.isCalibrated)

        // Impulsive/revenge answers yield IMPULSIVE_REACTOR with tighter max risk
        val impulsiveAnswers = mapOf(
            "q1_live_pred_momentum" to "q1_buy_immediately",
            "q2_fomo_spike" to "q2_full_fomo",
            "q3_stoploss_pain" to "q3_remove_sl_dca",
            "q4_live_pred_structure" to "q4_100_percent_sure",
            "q6_revenge_loop" to "q6_double_lot",
            "q8_risk_comfort" to "q8_high_5pct"
        )
        val impulsiveProfile = CognitivePsychologyEngine.evaluateProfile(
            answers = impulsiveAnswers,
            questions = questions,
            predictions = emptyList(),
            journalAnalytics = TradingJournalAnalyticsEngine.evaluate(emptyList())
        )
        assertEquals(CognitiveArchetype.IMPULSIVE_REACTOR, impulsiveProfile.archetype)
        assertTrue(impulsiveProfile.recommendedMaxRiskPct <= 1.0)

        // Calculator guardrail detects excessive risk
        val calcGuard = CognitivePsychologyEngine.buildCalculatorGuardrail(
            profile = impulsiveProfile,
            currentRiskPct = 5.0,
            rrr = 2.0,
            language = AppLanguage.ID
        )
        assertEquals("ALERT", calcGuard.severity)
        assertEquals(impulsiveProfile.recommendedMaxRiskPct, calcGuard.suggestedMaxRiskPct, 0.01)

        // Live prediction grader checks BULLISH / BEARISH / SIDEWAYS outcomes
        val bullRecord = PricePredictionRecord("p2", "NVDA", asset.tvSymbol, 100.0, PredictionDirection.BULLISH, 70, "Trend", "STRONG_BUY", 0L)
        val evaluatedHit = CognitivePsychologyEngine.evaluatePredictionAgainstPrice(bullRecord, 103.0)
        assertEquals(true, evaluatedHit.wasAccurate)
        val evaluatedMiss = CognitivePsychologyEngine.evaluatePredictionAgainstPrice(bullRecord, 97.0)
        assertEquals(false, evaluatedMiss.wasAccurate)
    }

    @Test
    fun repository_persistsPsychologyQuizAndGradesLivePredictions() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val repo = TradingFeaturesRepository(ctx)
        repo.resetPsychologyAnswers()

        repo.savePsychologyAnswer("q2_fomo_spike", "q2_let_it_go")
        val savedAnswers = repo.observePsychologyAnswers().first()
        assertEquals("q2_let_it_go", savedAnswers["q2_fomo_spike"])

        val asset = sampleAsset("AAPL")
        val added = repo.addPricePrediction(
            asset = asset,
            startPrice = 200.0,
            direction = PredictionDirection.BULLISH,
            confidencePct = 72,
            rationale = "Pantulan Support",
            appSignalAtPrediction = "STRONG_BUY"
        )
        val snap = MarketAssetSnapshot(asset, lastPrice = 205.0, previousClose = 200.0, changePercent = 2.5, sparklineCloses = emptyList(), dailyCandles = emptyList())
        repo.evaluatePredictionsWithSnapshots(mapOf(asset.tvSymbol to snap))

        val preds = repo.observePricePredictions().first()
        val match = preds.firstOrNull { it.id == added.id }
        assertNotNull(match)
        assertEquals(true, match?.wasAccurate)
        repo.deletePrediction(added.id)
    }

    @Test
    fun portfolioScreen_separatesTradingJournalAndPsychologyTabsCleanly() {
        val asset = sampleAsset("NVDA")
        val candles = buildSampleCandles()
        val snapMap = mapOf(
            asset.tvSymbol to MarketAssetSnapshot(asset, candles.last().close, candles.first().close, 3.2, candles.map { it.close }, candles)
        )
        var savedQuestionId: String? = null

        composeRule.setContent {
            TradePulseTheme(darkTheme = false) {
                PortfolioScreen(
                    isRefreshing = false,
                    holdingsState = PortfolioListUiState.Success(
                        listOf(
                            PortfolioHolding(
                                id = "h1",
                                symbol = "NVDA",
                                tvSymbol = asset.tvSymbol,
                                dataSymbol = "NVDA",
                                displayName = "NVDA Corp",
                                exchange = "NASDAQ",
                                category = AssetCategory.US_STOCK.name,
                                quantity = 10.0,
                                averagePrice = 125.0
                            )
                        )
                    ),
                    watchlistState = PortfolioListUiState.Success(emptyList()),
                    snapshots = snapMap,
                    currency = DisplayCurrency.USD,
                    usdToIdrRate = 16_200.0,
                    language = AppLanguage.ID,
                    actionMessage = null,
                    onRefresh = {},
                    onClearActionMessage = {},
                    onEnsureAssetsLoaded = {},
                    onAddHolding = { _, _, _, _ -> },
                    onUpdateHolding = { _, _, _, _ -> },
                    onDeleteHolding = {},
                    onSelectAsset = {},
                    onSelectQuizAnswer = { qId, _ -> savedQuestionId = qId }
                )
            }
        }

        // Open Journal tab (tab 3) -> shows Trading Journal, NOT Psychology Studio
        composeRule.onNodeWithTag("portfolio_scroll_list")
            .performScrollToNode(hasTestTag("portfolio_compartment_tab_3"))
        composeRule.onNodeWithTag("portfolio_compartment_tab_3").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("portfolio_scroll_list")
            .performScrollToNode(hasTestTag("trading_journal_card"))
        composeRule.onNodeWithTag("trading_journal_card").assertExists()
        assertEquals(0, composeRule.onAllNodesWithTag("psychology_studio_card").fetchSemanticsNodes().size)

        // Open Psychology tab (tab 4) -> shows Psychology Studio, NOT Trading Journal
        composeRule.onNodeWithTag("portfolio_scroll_list")
            .performScrollToNode(hasTestTag("portfolio_compartment_tab_4"))
        composeRule.onNodeWithTag("portfolio_compartment_tab_4").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("portfolio_scroll_list")
            .performScrollToNode(hasTestTag("psychology_studio_card"))
        composeRule.onNodeWithTag("psychology_studio_card").assertExists()
        assertEquals(0, composeRule.onAllNodesWithTag("trading_journal_card").fetchSemanticsNodes().size)

        // Quiz panel renders live interactive options and micro-feedback hook fires
        composeRule.onNodeWithTag("portfolio_scroll_list")
            .performScrollToNode(hasTestTag("psych_subtab_1"))
        composeRule.onNodeWithTag("psych_subtab_1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("portfolio_scroll_list")
            .performScrollToNode(hasTestTag("psych_interactive_quiz_panel"))
        composeRule.onNodeWithTag("psych_interactive_quiz_panel").assertExists()
        composeRule.onNodeWithTag("portfolio_scroll_list")
            .performScrollToNode(hasTestTag("psych_quiz_option_q1_wait_pullback"))
        composeRule.onNodeWithTag("psych_quiz_option_q1_wait_pullback").performClick()
        composeRule.waitForIdle()
        assertEquals("q1_live_pred_momentum", savedQuestionId)

        // Prediction Lab renders live asset picker & lock button
        composeRule.onNodeWithTag("portfolio_scroll_list")
            .performScrollToNode(hasTestTag("psych_subtab_2"))
        composeRule.onNodeWithTag("psych_subtab_2").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("portfolio_scroll_list")
            .performScrollToNode(hasTestTag("psych_prediction_lab"))
        composeRule.onNodeWithTag("psych_prediction_lab").assertExists()
        composeRule.onNodeWithTag("portfolio_scroll_list")
            .performScrollToNode(hasTestTag("psych_submit_prediction_btn"))
        composeRule.onNodeWithTag("psych_submit_prediction_btn").assertExists()
    }

    @Test
    fun addJournalDialog_autoPopulatesLiveAppPriceAndSignal() {
        val asset = sampleAsset("NVDA")
        val candles = buildSampleCandles(count = 45, basePrice = 100.0)
        val snapMap = mapOf(
            asset.tvSymbol to MarketAssetSnapshot(asset, candles.last().close, candles.first().close, 4.1, candles.map { it.close }, candles)
        )
        var capturedEntryPrice = 0.0
        var capturedReason = ""

        composeRule.setContent {
            TradePulseTheme(darkTheme = true) {
                AddJournalEntryDialog(
                    initialSymbol = "NVDA",
                    initialEntryPrice = null,
                    language = AppLanguage.ID,
                    onDismiss = {},
                    onConfirm = { _, _, ep, _, _, er, _, _, _, _ ->
                        capturedEntryPrice = ep
                        capturedReason = er
                    },
                    snapshots = snapMap,
                    holdings = listOf(
                        PortfolioHolding(
                            id = "h1",
                            symbol = "NVDA",
                            tvSymbol = asset.tvSymbol,
                            dataSymbol = "NVDA",
                            displayName = "NVDA Corp",
                            exchange = "NASDAQ",
                            category = AssetCategory.US_STOCK.name,
                            quantity = 5.0,
                            averagePrice = 110.0
                        )
                    ),
                    psychologyProfile = UserPsychologyProfile(archetype = CognitiveArchetype.MOMENTUM_CHASER, fomoResistanceScore = 45)
                )
            }
        }

        composeRule.onNodeWithTag("journal_auto_data_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("journal_autofill_btn").performScrollTo().performClick()
        composeRule.onNodeWithTag("journal_psychology_hint").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("journal_submit_button").performClick()
        composeRule.waitForIdle()

        assertEquals(candles.last().close, capturedEntryPrice, 0.01)
        assertTrue(capturedReason.contains("Sinyal", ignoreCase = true))
    }

    @Test
    fun calculatorScreen_showsPsychologyGuardrailAndAppliesIdealRisk() {
        val profile = UserPsychologyProfile(
            archetype = CognitiveArchetype.MOMENTUM_CHASER,
            recommendedMaxRiskPct = 1.0,
            readinessScore = 52
        )
        composeRule.setContent {
            TradePulseTheme(darkTheme = false) {
                CalculatorScreen(
                    activeAnalysis = null,
                    currency = DisplayCurrency.USD,
                    usdToIdrRate = 16_200.0,
                    language = AppLanguage.ID,
                    psychologyProfile = profile
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("calculator_psychology_guardrail_card").performScrollTo().assertExists()
        // Default risk is 1.5% while ideal is 1.0% -> apply button should appear and disappear after 1-tap apply
        composeRule.onNodeWithTag("calculator_apply_ideal_risk_btn").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(0, composeRule.onAllNodesWithTag("calculator_apply_ideal_risk_btn").fetchSemanticsNodes().size)
    }

    @Test
    fun repository_buildsRulesCompliantFirestorePayloadsForPsychologyAndPredictions() {
        val answers = mapOf(
            "q1_live_pred_momentum" to "q1_wait_pullback",
            "q2_fomo_spike" to "q2_let_it_go"
        )
        val createPsych = TradingFeaturesRepository.buildCreatePsychologyProfilePayload("uid_123", answers)
        assertEquals("uid_123", createPsych["userId"])
        assertEquals(2, createPsych["answeredCount"])
        assertTrue(createPsych.containsKey("createdAt"))
        assertTrue(createPsych.containsKey("updatedAt"))
        val roundTrip = TradingFeaturesRepository.parsePsychAnswersJson(createPsych["answersJson"] as? String)
        assertEquals(answers, roundTrip)

        val updatePsych = TradingFeaturesRepository.buildUpdatePsychologyProfilePayload(emptyMap())
        assertEquals(0, updatePsych["answeredCount"])
        assertEquals("{}", updatePsych["answersJson"])
        assertFalse(updatePsych.containsKey("createdAt"))

        val record = PricePredictionRecord(
            id = "pred_1",
            symbol = "NVDA",
            tvSymbol = "NASDAQ:NVDA",
            startPrice = 132.5,
            predictedDirection = PredictionDirection.BULLISH,
            confidencePct = 78,
            rationale = "Breakout momentum",
            appSignalAtPrediction = "STRONG_BUY",
            createdAtMillis = 1_760_000_000_000L
        )
        val createPred = TradingFeaturesRepository.buildCreatePredictionPayload("uid_123", record)
        assertEquals("uid_123", createPred["userId"])
        assertEquals("NVDA", createPred["symbol"])
        assertEquals("BULLISH", createPred["predictedDirection"])
        assertEquals(78, createPred["confidencePct"])
        assertFalse(createPred.containsKey("evaluatedPrice"))
        assertFalse(createPred.containsKey("wasAccurate"))

        val evaluated = record.copy(evaluatedPrice = 139.0, actualMovePct = 4.91, wasAccurate = true)
        val evalPayload = TradingFeaturesRepository.buildEvaluatePredictionPayload(evaluated)
        assertEquals(139.0, evalPayload["evaluatedPrice"])
        assertEquals(true, evalPayload["wasAccurate"])
        assertFalse(evalPayload.containsKey("createdAt"))
    }

    @Test
    fun assetDetailScreen_neverDisplaysPerStockTutorialPopup() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        com.example.ui.components.OnboardingPreferencesStore.setFirstStockChartTutorialSeen(ctx, false)

        val asset = sampleAsset("BBCA")
        val candles = buildSampleCandles(count = 40, basePrice = 9_200.0)
        val analysis = com.example.domain.TechnicalEngine.analyzeTechnicals(
            symbol = asset.symbol,
            candles = candles,
            mode = com.example.domain.StrategyMode.TRADING,
            category = asset.category,
            language = AppLanguage.ID
        )
        val snap = MarketAssetSnapshot(
            asset = asset,
            lastPrice = candles.last().close,
            previousClose = candles.first().close,
            changePercent = 2.1,
            sparklineCloses = candles.map { it.close },
            dailyCandles = candles
        )
        val detail = com.example.viewmodel.AssetDetailState(
            asset = asset,
            selectedTimeframe = com.example.data.ChartTimeframe.M6,
            chartCandles = candles,
            dailyCandles = candles,
            analysis = analysis,
            aiSynthesis = com.example.viewmodel.AiSynthesisUiState.Idle,
            assetNews = emptyList(),
            isLoadingChart = false,
            isCalculating = false,
            isRefreshingDetail = false,
            isLoadingNews = false
        )

        composeRule.setContent {
            TradePulseTheme(darkTheme = false) {
                AssetDetailScreen(
                    detail = detail,
                    snapshot = snap,
                    currency = DisplayCurrency.IDR,
                    usdToIdrRate = 16_200.0,
                    language = AppLanguage.ID,
                    strategyMode = com.example.domain.StrategyMode.TRADING,
                    isWatchlisted = false,
                    onBack = {},
                    onRefreshDetail = {},
                    onRefreshNews = {},
                    onFetchHeadlineExcerpt = { "" },
                    onSelectTimeframe = {},
                    onSetTradingViewExpanded = {},
                    onRefreshAi = {},
                    onToggleWatchlist = {},
                    onAddToPortfolio = { _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()

        assertEquals(0, composeRule.onAllNodesWithTag("first_stock_chart_popup_overlay").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("first_stock_chart_tutorial_card").fetchSemanticsNodes().size)
    }
}

