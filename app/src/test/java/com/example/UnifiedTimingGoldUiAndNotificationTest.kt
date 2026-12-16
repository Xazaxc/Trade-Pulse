package com.example

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.data.AssetCategory
import com.example.data.GeminiAiService
import com.example.data.HoldingsHistoricalSummary
import com.example.data.MarketAssetSnapshot
import com.example.data.MarketDataRepository
import com.example.data.PortfolioHolding
import com.example.data.ResolvedAsset
import com.example.data.local.GoldHoldingEntity
import com.example.data.local.UserHoldingEntity
import com.example.data.ValuedUserHolding
import com.example.domain.AntamGoldPriceQuote
import com.example.domain.BacktestSignalVerdict
import com.example.domain.Candle
import com.example.domain.GoldPortfolioEngine
import com.example.domain.GoldProductCategory
import com.example.domain.StrategyMode
import com.example.domain.TechnicalEngine
import com.example.domain.TradeExecutionAction
import com.example.domain.UnifiedExecutionTimingEngine
import com.example.domain.WalkForwardBacktestEngine
import com.example.ui.components.FirstLaunchMandatoryPopupOverlay
import com.example.ui.components.FirstTimeStockChartPopupOverlay
import com.example.ui.components.PersistentHoldingsSummaryWidget
import com.example.ui.components.WalkForwardBacktestCard
import com.example.ui.screens.CalculatorScreen
import com.example.ui.screens.PortfolioScreen
import com.example.ui.theme.TradePulseTheme
import com.example.util.AppLanguage
import com.example.util.DisplayCurrency
import com.example.viewmodel.PortfolioListUiState
import com.example.worker.TradeSignalNotificationGate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.util.TimeZone

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class UnifiedTimingGoldUiAndNotificationTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun buildTrendingPullbackCandles(count: Int = 110): List<Candle> {
        // Construct strong uptrend followed by a healthy shallow pullback into EMA zone on rising volume
        val prices = MutableList(count) { i ->
            when {
                i < count - 8 -> 100.0 + i * 0.48
                i < count - 2 -> 100.0 + (count - 9) * 0.48 - (i - (count - 9)) * 0.45
                else -> 100.0 + (count - 9) * 0.48 - 2.3 + (i - (count - 3)) * 0.65
            }
        }
        return prices.mapIndexed { i, close ->
            val prev = if (i > 0) prices[i - 1] else close - 0.3
            val open = (prev * 0.6 + close * 0.4).coerceAtLeast(1.0)
            val high = maxOf(open, close) + 1.15
            val low = (minOf(open, close) - 1.05).coerceAtLeast(0.5)
            val vol = if (i >= count - 2) 2_600_000L else 1_100_000L + (i % 4) * 90_000L
            Candle(
                timestampMillis = 1_750_000_000_000L + i * 86_400_000L,
                label = "D$i",
                open = open,
                high = high,
                low = low,
                close = close,
                volume = vol
            )
        }
    }

    private fun buildExtendedOverboughtCandles(count: Int = 110): List<Candle> {
        return List(count) { i ->
            val close = if (i < count - 10) {
                100.0 + i * 0.25
            } else {
                // Parabolic rally far above support/EMA zone
                100.0 + (count - 11) * 0.25 + (i - (count - 11)) * 2.8
            }
            val open = (close - 1.4).coerceAtLeast(1.0)
            Candle(
                timestampMillis = 1_750_000_000_000L + i * 86_400_000L,
                label = "E$i",
                open = open,
                high = close + 0.9,
                low = open - 0.8,
                close = close,
                volume = 1_500_000L
            )
        }
    }

    private fun buildBearishBreakdownCandles(count: Int = 110): List<Candle> {
        return List(count) { i ->
            val close = (180.0 - i * 0.72).coerceAtLeast(12.0)
            val open = close + 1.1
            Candle(
                timestampMillis = 1_750_000_000_000L + i * 86_400_000L,
                label = "B$i",
                open = open,
                high = open + 0.7,
                low = close - 0.9,
                close = close,
                volume = 1_800_000L
            )
        }
    }

    @Test
    fun unifiedExecutionTimingEngine_enforcesStrictPriceGeometryAcrossMarketRegimes() {
        val bullCandles = buildTrendingPullbackCandles()
        val bullEval = UnifiedExecutionTimingEngine.evaluateWithCandles(
            symbol = "AAPL",
            candles = bullCandles,
            mode = StrategyMode.TRADING,
            category = AssetCategory.US_STOCK,
            language = AppLanguage.ID
        )
        assertNotNull(bullEval)
        val (_, bullPlan) = bullEval!!
        assertTrue(bullPlan.stopLossPrice > 0.0)
        assertTrue(bullPlan.stopLossPrice < bullPlan.buyZoneLow)
        assertTrue(bullPlan.buyZoneLow <= bullPlan.recommendedBuyPrice)
        assertTrue(bullPlan.recommendedBuyPrice <= bullPlan.buyZoneHigh)
        assertTrue(bullPlan.buyZoneHigh < bullPlan.sellTakeProfit1)
        assertTrue(bullPlan.sellTakeProfit1 < bullPlan.sellTakeProfit2)
        assertTrue(bullPlan.whenToBuyId.isNotBlank() && bullPlan.whenToSellId.isNotBlank())

        // Extended parabolic move should recommend waiting for pullback (buy price below current price) or selling
        val extCandles = buildExtendedOverboughtCandles()
        val extEval = UnifiedExecutionTimingEngine.evaluateWithCandles(
            symbol = "NVDA",
            candles = extCandles,
            mode = StrategyMode.TRADING,
            category = AssetCategory.US_STOCK,
            language = AppLanguage.ID
        )
        assertNotNull(extEval)
        val (_, extPlan) = extEval!!
        assertNotEqualsAction(TradeExecutionAction.MUST_BUY_TODAY, extPlan.action)
        assertTrue(extPlan.stopLossPrice < extPlan.buyZoneLow)
        assertTrue(extPlan.sellTakeProfit1 < extPlan.sellTakeProfit2)

        // Bearish breakdown should output EXIT_AVOID or MUST_SELL_TAKE_PROFIT_TODAY (never buy)
        val bearCandles = buildBearishBreakdownCandles()
        val bearEval = UnifiedExecutionTimingEngine.evaluateWithCandles(
            symbol = "BABA",
            candles = bearCandles,
            mode = StrategyMode.TRADING,
            category = AssetCategory.US_STOCK,
            language = AppLanguage.ID
        )
        assertNotNull(bearEval)
        val (_, bearPlan) = bearEval!!
        assertFalse(bearPlan.action == TradeExecutionAction.MUST_BUY_TODAY)
        assertTrue(
            bearPlan.action == TradeExecutionAction.EXIT_AVOID ||
                bearPlan.action == TradeExecutionAction.MUST_SELL_TAKE_PROFIT_TODAY ||
                bearPlan.action == TradeExecutionAction.HOLD_WAIT
        )
    }

    private fun assertNotEqualsAction(unexpected: TradeExecutionAction, actual: TradeExecutionAction) {
        assertFalse("Unexpected action $unexpected", actual == unexpected)
    }

    @Test
    fun tradeSignalNotificationGate_enforcesStrictConvictionAndAntiSpamCaps() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("test_smart_signal_gate", Context.MODE_PRIVATE)
        TradeSignalNotificationGate.clearHistoryForTesting(prefs)

        val candles = buildTrendingPullbackCandles()
        val baseAnalysis = TechnicalEngine.analyzeTechnicals(
            symbol = "MSFT",
            candles = candles,
            mode = StrategyMode.TRADING,
            category = AssetCategory.US_STOCK,
            language = AppLanguage.ID
        )!!
        val wf = WalkForwardBacktestEngine.runWalkForwardValidation("MSFT", candles, foldCount = 4)
        val rawPlan = UnifiedExecutionTimingEngine.evaluate(baseAnalysis, wf)

        // Synthesize guaranteed qualifying MUST_BUY_TODAY plan & weak HOLD_WAIT plan for deterministic gate tests
        val strongPlan = rawPlan.copy(
            symbol = "MSFT",
            action = TradeExecutionAction.MUST_BUY_TODAY,
            isMustActToday = true,
            mustActDirection = "BUY",
            convictionScore = 84,
            riskRewardRatio = 2.1,
            walkForwardVerdict = BacktestSignalVerdict.VALIDATED_EDGE
        )
        val weakPlan = rawPlan.copy(
            symbol = "MSFT",
            action = TradeExecutionAction.HOLD_WAIT,
            isMustActToday = false,
            mustActDirection = "NONE",
            convictionScore = 58,
            riskRewardRatio = 1.2
        )

        val msftAsset = ResolvedAsset(
            symbol = "MSFT",
            tvSymbol = "NASDAQ:MSFT",
            dataSymbol = "MSFT",
            displayName = "Microsoft Corp",
            exchange = "NASDAQ",
            category = AssetCategory.US_STOCK,
            benchmarkSymbol = "FOREXCOM:SPX500"
        )

        val day1Morning = 1_765_000_000_000L // fixed epoch
        val tz = TimeZone.getTimeZone("UTC")

        // 1. Weak plan NEVER emits
        val weakRes = TradeSignalNotificationGate.evaluateAndDispatchCandidate(
            prefs = prefs,
            asset = msftAsset,
            plan = weakPlan,
            nowMillis = day1Morning,
            timeZone = tz
        ) { true }
        assertFalse(weakRes.allowed)

        // 2. First strong qualifying signal emits cleanly
        var dispatchCount = 0
        val firstRes = TradeSignalNotificationGate.evaluateAndDispatchCandidate(
            prefs = prefs,
            asset = msftAsset,
            plan = strongPlan,
            nowMillis = day1Morning,
            timeZone = tz
        ) {
            dispatchCount++
            true
        }
        assertTrue(firstRes.allowed)
        assertEquals(1, dispatchCount)
        assertTrue(firstRes.dispatch!!.title.contains("FIX BELI HARI INI"))

        // 3. Re-evaluating 2 hours later MUST be blocked by 20h cooldown + 1/day symbol limit
        val twoHoursLater = day1Morning + 2L * 60L * 60L * 1000L
        val repeat2h = TradeSignalNotificationGate.evaluateAndDispatchCandidate(
            prefs = prefs,
            asset = msftAsset,
            plan = strongPlan,
            nowMillis = twoHoursLater,
            timeZone = tz
        ) {
            dispatchCount++
            true
        }
        assertFalse(repeat2h.allowed)
        assertEquals(1, dispatchCount)

        // 4. Even 10 hours later (possibly across UTC day boundary or same day), < 20h cooldown blocks duplicate
        val tenHoursLater = day1Morning + 10L * 60L * 60L * 1000L
        val repeat10h = TradeSignalNotificationGate.evaluateAndDispatchCandidate(
            prefs = prefs,
            asset = msftAsset,
            plan = strongPlan,
            nowMillis = tenHoursLater,
            timeZone = tz
        ) {
            dispatchCount++
            true
        }
        assertFalse(repeat10h.allowed)
        assertEquals(1, dispatchCount)

        // 5. Global daily cap of max 3 notifications across other distinct symbols
        val otherSymbols = listOf("AAPL", "NVDA", "GOOGL", "AMZN")
        otherSymbols.forEachIndexed { idx, sym ->
            val asset = msftAsset.copy(symbol = sym, tvSymbol = "NASDAQ:$sym", dataSymbol = sym)
            val res = TradeSignalNotificationGate.evaluateAndDispatchCandidate(
                prefs = prefs,
                asset = asset,
                plan = strongPlan.copy(symbol = sym),
                nowMillis = day1Morning + (idx + 1) * 60_000L,
                timeZone = tz
            ) {
                dispatchCount++
                true
            }
            if (idx < 2) {
                assertTrue("Expected allowed for slot ${idx + 2}/3 ($sym)", res.allowed)
            } else {
                assertFalse("Expected global daily cap 3/day to block $sym", res.allowed)
            }
        }
        assertEquals(3, dispatchCount)

        // 6. After 25 hours (next calendar day & >= 20h cooldown elapsed), symbol can notify again
        val nextDay25h = day1Morning + 25L * 60L * 60L * 1000L
        val nextDayRes = TradeSignalNotificationGate.evaluateAndDispatchCandidate(
            prefs = prefs,
            asset = msftAsset,
            plan = strongPlan,
            nowMillis = nextDay25h,
            timeZone = tz
        ) {
            dispatchCount++
            true
        }
        assertTrue(nextDayRes.allowed)
        assertEquals(4, dispatchCount)
    }

    @Test
    fun antamHtmlParser_extractsStrictOneGramRetailAndBuybackAndSpotFallbackMatches() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = MarketDataRepository(context, GeminiAiService())

        val mockHtml = """
            <table>
              <tr><td>0.5 gr</td><td>Rp 1.245.000</td></tr>
              <tr><td>1 gr</td><td>Rp 2.385.000</td></tr>
              <tr><td>10 gr</td><td>Rp 23.345.000</td></tr>
            </table>
            <div>Harga Buyback hari ini: Rp 2.238.000 per gram</div>
        """.trimIndent()

        val retail = repo.parseAntam1GramRetailFromHtml(mockHtml)
        val buyback = repo.parseAntamBuybackFromHtml(mockHtml, mockHtml, retail)

        assertNotNull(retail)
        assertEquals(2_385_000.0, retail!!, 0.1)
        assertNotNull(buyback)
        assertEquals(2_238_000.0, buyback!!, 0.1)

        // Spot-derived fallback check
        val fallback = GoldPortfolioEngine.deriveAntamFromSpot(xauUsdPerOz = 4_150.0, usdToIdrRate = 16_350.0)
        assertTrue(fallback.retailPricePerGramIdr > fallback.buybackPricePerGramIdr)
        assertTrue(fallback.retailPricePerGramIdr in 1_800_000.0..3_500_000.0)
    }

    @Test
    fun persistentHoldingsSummaryWidget_includesGoldSummaryAndFitsNarrowScaledScreen() {
        val aapl = ResolvedAsset(
            symbol = "AAPL",
            tvSymbol = "NASDAQ:AAPL",
            dataSymbol = "AAPL",
            displayName = "Apple Inc.",
            exchange = "NASDAQ",
            category = AssetCategory.US_STOCK,
            benchmarkSymbol = "FOREXCOM:SPX500"
        )
        val equitySummary = HoldingsHistoricalSummary(
            holdings = listOf(
                ValuedUserHolding(
                    entity = UserHoldingEntity(
                        id = 1L,
                        externalId = "h1",
                        symbol = "AAPL",
                        tvSymbol = "NASDAQ:AAPL",
                        dataSymbol = "AAPL",
                        displayName = "Apple Inc.",
                        exchange = "NASDAQ",
                        category = AssetCategory.US_STOCK.name,
                        quantity = 10.0,
                        averageCostPrice = 200.0
                    ),
                    resolvedPriceUsd = 225.0,
                    totalValueUsd = 2_250.0,
                    totalCostUsd = 2_000.0,
                    unrealizedPnlUsd = 250.0,
                    unrealizedPnlPct = 12.5,
                    usedHistoricalUpdate = true,
                    priceTimestampMillis = 1_765_000_000_000L
                )
            ),
            holdingsCount = 1,
            totalAssetValueUsd = 2_250.0,
            totalCostBasisUsd = 2_000.0,
            totalUnrealizedPnlUsd = 250.0,
            totalUnrealizedPnlPct = 12.5,
            historicalChangeUsd = 40.0,
            historicalChangePct = 1.8,
            historicalValueTimeline = listOf(2_180.0, 2_210.0, 2_250.0),
            historicalPriceUpdatesCount = 3
        )
        val goldSummary = GoldPortfolioEngine.evaluatePortfolio(
            holdings = listOf(
                GoldHoldingEntity(
                    id = 10L,
                    productType = GoldProductCategory.ANTAM_FISIK.storageKey,
                    label = "Antam 5g",
                    grams = 5.0,
                    avgBuyPricePerGramIdr = 2_100_000.0
                )
            ),
            snapshots = emptyMap(),
            usdToIdrRate = 16_350.0,
            antamQuote = AntamGoldPriceQuote(2_385_000.0, 2_238_000.0)
        )

        var openedGoldTab = false
        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity.density, fontScale = 1.35f)
            ) {
                TradePulseTheme(darkTheme = true) {
                    Column(
                        modifier = Modifier
                            .width(320.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        PersistentHoldingsSummaryWidget(
                            summary = equitySummary,
                            goldSummary = goldSummary,
                            currency = DisplayCurrency.IDR,
                            usdToIdrRate = 16_350.0,
                            language = AppLanguage.ID,
                            onOpenPortfolio = { openedGoldTab = true },
                            onQuickAddHolding = {},
                            onSelectAsset = {},
                            onOpenGoldTab = {}
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("persistent_holdings_summary_widget").assertIsDisplayed()
        composeRule.onNodeWithTag("main_holdings_total_value_text").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("main_holdings_wealth_curve").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("main_holdings_open_portfolio_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("main_holdings_open_portfolio_button").performClick()
        assertTrue(openedGoldTab)
    }

    @Test
    fun portfolioScreen_preservesSelectedGoldSubTabAcrossDetailNavigation() {
        var currentSubTab by mutableIntStateOf(0)
        var showDetail by mutableStateOf(false)

        composeRule.setContent {
            TradePulseTheme(darkTheme = true) {
                if (!showDetail) {
                    PortfolioScreen(
                        isRefreshing = false,
                        holdingsState = PortfolioListUiState.Success(emptyList<PortfolioHolding>()),
                        watchlistState = PortfolioListUiState.Success(emptyList()),
                        snapshots = emptyMap<String, MarketAssetSnapshot>(),
                        currency = DisplayCurrency.IDR,
                        usdToIdrRate = 16_350.0,
                        language = AppLanguage.ID,
                        actionMessage = null,
                        onRefresh = {},
                        onClearActionMessage = {},
                        onEnsureAssetsLoaded = {},
                        onAddHolding = { _, _, _, _ -> },
                        onUpdateHolding = { _, _, _, _ -> },
                        onDeleteHolding = {},
                        onSelectAsset = { showDetail = true },
                        selectedSubTab = currentSubTab,
                        onSelectSubTab = { currentSubTab = it }
                    )
                } else {
                    Box(modifier = Modifier.fillMaxSize().width(360.dp)) {
                        androidx.compose.material3.Button(
                            onClick = { showDetail = false },
                            modifier = Modifier.width(120.dp)
                        ) {
                            androidx.compose.material3.Text("Back")
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()

        // Scroll to compartment tabs and tap Tab 5 (Emas / Gold Studio)
        composeRule.onNodeWithTag("portfolio_scroll_list").performScrollToKey("portfolio_segmented_tabs")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("portfolio_compartment_tab_5").performClick()
        composeRule.waitForIdle()
        assertEquals(5, currentSubTab)

        // Simulate navigating to AssetDetail and returning
        showDetail = true
        composeRule.waitForIdle()
        showDetail = false
        composeRule.waitForIdle()

        assertEquals(5, currentSubTab)
        composeRule.onNodeWithTag("portfolio_scroll_list").performScrollToKey("portfolio_gold_studio_section")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("gold_portfolio_studio_section").assertIsDisplayed()
    }

    @Test
    fun walkForwardCard_andIosRedesignedPopups_renderWithoutError() {
        val candles = buildTrendingPullbackCandles()
        val report = WalkForwardBacktestEngine.runWalkForwardValidation("AAPL", candles, foldCount = 4)
        val timingPair = UnifiedExecutionTimingEngine.evaluateWithCandles("AAPL", candles)

        var showMandatoryPopup by mutableStateOf(true)
        var showChartPopup by mutableStateOf(true)

        composeRule.setContent {
            TradePulseTheme(darkTheme = true) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                    ) {
                        WalkForwardBacktestCard(
                            report = report,
                            language = AppLanguage.ID,
                            timingPlan = timingPair?.second
                        )
                    }

                    if (showMandatoryPopup) {
                        FirstLaunchMandatoryPopupOverlay(
                            language = AppLanguage.ID,
                            onCompleteOrSkip = { showMandatoryPopup = false }
                        )
                    } else if (showChartPopup) {
                        FirstTimeStockChartPopupOverlay(
                            assetSymbol = "AAPL",
                            language = AppLanguage.ID,
                            onDismissOnceAndForAll = { showChartPopup = false }
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()

        // 1. iOS Mandatory Pop-up renders and dismisses cleanly
        composeRule.onNodeWithTag("first_launch_mandatory_popup_overlay").assertIsDisplayed()
        composeRule.onNodeWithTag("onboarding_skip_button").performClick()
        composeRule.waitForIdle()
        assertFalse(showMandatoryPopup)

        // 2. iOS Chart Tutorial Pop-up (per-tab) renders and dismisses cleanly
        composeRule.onNodeWithTag("first_stock_chart_popup_overlay").assertIsDisplayed()
        composeRule.onNodeWithTag("stock_tutorial_tab_2").performClick()
        composeRule.onNodeWithTag("close_first_stock_chart_tutorial_button").performClick()
        composeRule.waitForIdle()
        assertFalse(showChartPopup)

        // 3. Walk-Forward action directive + How-To-Use guide render cleanly
        composeRule.onNodeWithTag("walk_forward_action_directive").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("walk_forward_how_to_use_box").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun calculatorScreen_rrrBadgeAndPositionSize_fitCleanlyOnNarrowScaledScreen() {
        val candles = buildTrendingPullbackCandles()
        val timingPair = UnifiedExecutionTimingEngine.evaluateWithCandles("AAPL", candles)

        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity.density, fontScale = 1.25f)
            ) {
                TradePulseTheme(darkTheme = true) {
                    Box(modifier = Modifier.width(340.dp).fillMaxSize()) {
                        CalculatorScreen(
                            activeAnalysis = timingPair?.first,
                            currency = DisplayCurrency.IDR,
                            usdToIdrRate = 16_350.0,
                            language = AppLanguage.ID
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("calculator_rrr_badge").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodes(androidx.compose.ui.test.hasText("Tata Cara Tab Ini")).fetchSemanticsNodes().size)
    }

    @Test
    fun hardenedAlgorithms_preventFalsePositivesOnZeroVolumeShortDepthAndSparseOosTrades() {
        // 1. Assets lacking reported volume (volume = 0) stay in neutral cap [4..9], never inflating to 15/15
        val zeroVolCandles = buildTrendingPullbackCandles().map { it.copy(volume = 0L) }
        val noVolAnalysis = TechnicalEngine.analyzeTechnicals(
            symbol = "XAUUSD",
            candles = zeroVolCandles,
            mode = StrategyMode.TRADING,
            category = AssetCategory.FUTURES,
            language = AppLanguage.ID
        )!!
        assertTrue(
            "Zero-volume score (${noVolAnalysis.pillars.volume}) must stay in conservative band 4..9",
            noVolAnalysis.pillars.volume in 4..9
        )

        // 2. Short candle depth cannot trigger MUST_BUY_TODAY even when indicators look strong
        val shortEval = UnifiedExecutionTimingEngine.evaluateWithCandles(
            symbol = "AAPL",
            candles = buildTrendingPullbackCandles(count = 16),
            mode = StrategyMode.TRADING,
            category = AssetCategory.US_STOCK,
            language = AppLanguage.ID
        )
        if (shortEval != null) {
            assertNotEqualsAction(TradeExecutionAction.MUST_BUY_TODAY, shortEval.second.action)
        }

        // 3. Direct evaluate(..., sufficientCandleDepth = false) never emits MUST_BUY_TODAY
        val fullCandles = buildTrendingPullbackCandles()
        val fullAnalysis = TechnicalEngine.analyzeTechnicals("MSFT", fullCandles)!!
        val blockedPlan = UnifiedExecutionTimingEngine.evaluate(
            analysis = fullAnalysis,
            walkForwardReport = null,
            sufficientCandleDepth = false
        )
        assertNotEqualsAction(TradeExecutionAction.MUST_BUY_TODAY, blockedPlan.action)

        // 4. Sparse Walk-Forward OOS (< 4 trades) must yield INSUFFICIENT_DATA, never false-positive VALIDATED_EDGE
        val barelyOverMinCandles = buildTrendingPullbackCandles(count = 42)
        val sparseWf = WalkForwardBacktestEngine.runWalkForwardValidation("SPARSE", barelyOverMinCandles, foldCount = 4)
        if (sparseWf.totalTrades < 4) {
            assertEquals(BacktestSignalVerdict.INSUFFICIENT_DATA, sparseWf.verdict)
        }
    }

    @Test
    fun priceAlertNotificationHelper_attachesDeepLinkAssetExtrasAndUniqueAction() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val intent = com.example.worker.PriceAlertNotificationHelper.buildOpenAssetIntent(
            context = context,
            notificationId = 101,
            targetTvSymbol = "NASDAQ:NVDA",
            targetSymbol = "NVDA",
            signalAction = "BUY"
        )
        assertEquals("com.example.OPEN_ASSET_NASDAQ:NVDA", intent.action)
        assertEquals("NASDAQ:NVDA", intent.getStringExtra(com.example.worker.PriceAlertNotificationHelper.EXTRA_TARGET_TV_SYMBOL))
        assertEquals("NVDA", intent.getStringExtra(com.example.worker.PriceAlertNotificationHelper.EXTRA_TARGET_SYMBOL))
        assertEquals("BUY", intent.getStringExtra(com.example.worker.PriceAlertNotificationHelper.EXTRA_SIGNAL_ACTION))
    }
}
