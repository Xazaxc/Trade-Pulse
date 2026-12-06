package com.example

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.data.AssetCategory
import com.example.data.ChartTimeframe
import com.example.data.MarketAssetSnapshot
import com.example.data.MarketHeadline
import com.example.data.NewsSentiment
import com.example.data.NewsTopic
import com.example.data.ResolvedAsset
import com.example.domain.Candle
import com.example.domain.StrategyMode
import com.example.domain.TechnicalEngine
import com.example.domain.candlestick.CandlestickProjectionPipeline
import com.example.domain.candlestick.LiveSessionMode
import com.example.ui.components.CandlestickForecastCard
import com.example.ui.screens.AssetDetailScreen
import com.example.ui.theme.TradePulseTheme
import com.example.util.AppLanguage
import com.example.util.DisplayCurrency
import com.example.viewmodel.AiSynthesisUiState
import com.example.viewmodel.AssetDetailState
import kotlin.math.sin
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class UiRenderAndCrashReproTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val btcAsset = ResolvedAsset(
        symbol = "BTC",
        tvSymbol = "BINANCE:BTCUSDT",
        dataSymbol = "BTC-USD",
        binanceSymbol = "BTCUSDT",
        displayName = "Bitcoin",
        exchange = "BINANCE",
        category = AssetCategory.CRYPTO,
        benchmarkSymbol = "BINANCE:BTCUSDT"
    )

    private fun buildTrendCandles(
        count: Int = 60,
        startPrice: Double = 94_000.0,
        drift: Double = 120.0
    ): List<Candle> {
        return List(count) { i ->
            val close = startPrice + i * drift + sin(i * 0.45) * 450.0
            val open = close - drift * 0.55
            val high = maxOf(open, close) + 210.0
            val low = minOf(open, close) - 190.0
            Candle(
                timestampMillis = 1_760_000_000_000L + i * 3_600_000L,
                label = "H$i",
                open = open,
                high = high,
                low = low,
                close = close,
                volume = 2_400_000L + (i % 5) * 150_000L
            )
        }
    }

    private fun buildFlatCandles(count: Int = 12, price: Double = 100.0): List<Candle> {
        return List(count) { i ->
            Candle(
                timestampMillis = 1_760_000_000_000L + i * 60_000L,
                label = "F$i",
                open = price,
                high = price,
                low = price,
                close = price,
                volume = 1_000L
            )
        }
    }

    @Test
    fun candlestickForecastCard_narrowNormalAndWideWidths_perSecondAndDetails_doesNotCrash() {
        val candles = buildTrendCandles()
        val last = candles.last()
        val forecast = CandlestickProjectionPipeline.run(
            rawCandles = candles,
            support = last.close * 0.96,
            resistance = last.close * 1.04,
            decimals = 2,
            language = AppLanguage.ID,
            ghostHorizon = 5
        )
        var cardWidthDp by mutableStateOf(140.dp)
        var activeCandles by mutableStateOf(candles)
        var activeLivePrice by mutableStateOf<Double?>(last.close * 1.0012)

        composeRule.setContent {
            TradePulseTheme(darkTheme = true) {
                Box(modifier = Modifier.width(cardWidthDp)) {
                    CandlestickForecastCard(
                        symbol = "BTC",
                        candles = activeCandles,
                        forecast = forecast,
                        language = AppLanguage.ID,
                        formatPrice = { "$${String.format(java.util.Locale.US, "%,.2f", it)}" },
                        livePrice = activeLivePrice,
                        sessionMode = LiveSessionMode.MARKET_OPEN_LIVE,
                        sessionBadgeLabel = "LIVE 24/7",
                        timeframeLabel = "6M",
                        assetNews = listOf(
                            MarketHeadline(
                                id = "h-btc-1",
                                title = "Bitcoin breaks key resistance on ETF inflows",
                                source = "Reuters",
                                url = "https://example.com/1",
                                publishedTimeLabel = "1h",
                                relatedSymbol = "BTC",
                                sentiment = NewsSentiment.BULLISH,
                                topic = NewsTopic.CRYPTO_DIGITAL
                            )
                        )
                    )
                }
            }
        }

        // Narrow (140.dp) width + standard & per-second modes
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("mode_per_second").performClick()
        composeRule.waitForIdle()

        // Test duration chips + start buy timer + details toggle
        listOf("duration_chip_sec_3", "duration_chip_sec_15", "duration_chip_sec_60", "duration_chip_sec_300").forEach { tag ->
            if (composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()) {
                composeRule.onNodeWithTag(tag).performClick()
                composeRule.waitForIdle()
            }
        }
        composeRule.onNodeWithTag("per_second_start_buy_btn").performClick()
        composeRule.waitForIdle()
        if (composeRule.onAllNodesWithTag("per_second_cancel_timer_btn").fetchSemanticsNodes().isNotEmpty()) {
            composeRule.onNodeWithTag("per_second_cancel_timer_btn").performClick()
            composeRule.waitForIdle()
        }
        composeRule.onNodeWithTag("candlestick_details_toggle").performClick()
        composeRule.waitForIdle()

        // Resize to 360.dp & 760.dp and feed flat + 2-candle edge cases
        cardWidthDp = 360.dp
        composeRule.waitForIdle()
        cardWidthDp = 760.dp
        composeRule.waitForIdle()
        activeCandles = buildFlatCandles(count = 2)
        activeLivePrice = 100.0
        composeRule.waitForIdle()
    }

    @Test
    fun assetDetailScreen_populatedLiveAnalysisAndTabs_doesNotCrash() {
        val candles = buildTrendCandles()
        val analysis = TechnicalEngine.analyzeTechnicals(
            symbol = "BTC",
            candles = candles,
            mode = StrategyMode.TRADING,
            category = AssetCategory.CRYPTO,
            language = AppLanguage.ID,
            newsSentimentScore = 0.35
        )
        assertNotNull(analysis)

        val snapshot = MarketAssetSnapshot(
            asset = btcAsset,
            lastPrice = candles.last().close,
            previousClose = candles[candles.lastIndex - 1].close,
            changePercent = 2.15,
            sparklineCloses = candles.takeLast(24).map { it.close },
            dailyCandles = candles,
            priceScale = 100
        )
        val detailState = AssetDetailState(
            asset = btcAsset,
            selectedTimeframe = ChartTimeframe.M6,
            isTradingViewExpanded = false,
            isLoadingChart = false,
            isCalculating = false,
            isRefreshingDetail = false,
            chartCandles = candles,
            dailyCandles = candles,
            analysis = analysis,
            aiSynthesis = AiSynthesisUiState.Idle,
            assetNews = listOf(
                MarketHeadline(
                    id = "h-btc-2",
                    title = "Bitcoin Institutional Custody Volume Hits New High",
                    source = "Bloomberg",
                    url = "https://example.com/btc",
                    publishedTimeLabel = "15m",
                    relatedSymbol = "BTC",
                    sentiment = NewsSentiment.BULLISH,
                    topic = NewsTopic.CRYPTO_DIGITAL
                )
            ),
            isLoadingNews = false
        )

        composeRule.setContent {
            TradePulseTheme(darkTheme = false) {
                Box(modifier = Modifier.fillMaxSize()) {
                    AssetDetailScreen(
                        detail = detailState,
                        snapshot = snapshot,
                        currency = DisplayCurrency.USD,
                        usdToIdrRate = 16_350.0,
                        language = AppLanguage.ID,
                        strategyMode = StrategyMode.TRADING,
                        isWatchlisted = true,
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
        }

        composeRule.waitForIdle()
        // Exercise detail section tabs and technical pager tabs
        listOf(
            "detail_tab_news",
            "detail_tab_plan",
            "detail_tab_technical",
            "technical_gauge_subtab_1",
            "mode_per_second",
            "candlestick_details_toggle",
            "technical_part_tab_1",
            "detail_tab_ai_insight"
        ).forEach { tag ->
            if (composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()) {
                composeRule.onNodeWithTag(tag).performClick()
                composeRule.waitForIdle()
            }
        }
    }

    @Test
    fun tabletLayout_headerLockupAndSideRailLabels_renderUnclipped() {
        composeRule.setContent {
            TradePulseTheme(darkTheme = false) {
                Column(
                    modifier = Modifier.size(width = 900.dp, height = 600.dp)
                ) {
                    com.example.ui.components.LiquidGlassHeader(
                        isLiveEnabled = true,
                        isRefreshing = false,
                        isSearchActive = false,
                        language = AppLanguage.ID,
                        currency = DisplayCurrency.USD,
                        themeMode = com.example.ui.theme.AppThemeMode.LIGHT,
                        onToggleSearch = {},
                        onToggleLive = {},
                        onToggleLanguage = {},
                        onToggleCurrency = {},
                        onSelectThemeMode = {}
                    )
                    com.example.ui.components.FloatingLiquidGlassSideRail(
                        selectedTab = MainTab.MARKETS,
                        language = AppLanguage.ID,
                        onSelectTab = {}
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNode(androidx.compose.ui.test.hasText("Trade")).assertExists()
        composeRule.onNode(androidx.compose.ui.test.hasText("Pulse")).assertExists()
        composeRule.onNode(androidx.compose.ui.test.hasText("Pasar")).assertExists()
        composeRule.onNode(androidx.compose.ui.test.hasText("Portofolio")).assertExists()
        composeRule.onNode(androidx.compose.ui.test.hasText("Kalkulator")).assertExists()
    }

    @Test
    fun settingsDialog_fastVerticalScrollWithLogsExpanded_staysOpenUntilDoneClicked() {
        composeRule.setContent {
            TradePulseTheme(darkTheme = false) {
                Box(modifier = Modifier.size(width = 412.dp, height = 892.dp)) {
                    com.example.ui.components.LiquidGlassHeader(
                        isLiveEnabled = true,
                        isRefreshing = false,
                        isSearchActive = false,
                        language = AppLanguage.ID,
                        currency = DisplayCurrency.USD,
                        themeMode = com.example.ui.theme.AppThemeMode.LIGHT,
                        onToggleSearch = {},
                        onToggleLive = {},
                        onToggleLanguage = {},
                        onToggleCurrency = {},
                        onSelectThemeMode = {}
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("header_preferences_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("settings_sheet_container").assertExists()
        composeRule.onNodeWithTag("settings_close_sheet_btn").assertExists()

        // Scroll down to logs card, expand logs, then fling up & down aggressively — dialog must NOT dismiss
        composeRule.onNodeWithTag("settings_logs_disclosure_row")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_logs_expanded_panel").assertExists()

        composeRule.onNodeWithTag("settings_sheet_container").performTouchInput {
            swipeUp(durationMillis = 80)
            swipeDown(durationMillis = 80)
            swipeUp(durationMillis = 80)
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_sheet_container").assertExists()

        // Explicitly verify close button dismisses Settings cleanly
        composeRule.onNodeWithTag("settings_close_sheet_btn").performClick()
        composeRule.waitForIdle()
        org.junit.Assert.assertTrue(
            composeRule.onAllNodesWithTag("settings_sheet_container").fetchSemanticsNodes().isEmpty()
        )
    }

    @Test
    @Config(sdk = [36], qualifiers = "w412dp-h892dp-xxhdpi")
    fun settingsAndLogs_phoneScrollAndStrayTaps_neverDismissOrReturnHome() {
        val sampleLogs = List(120) { i ->
            com.example.domain.AppProcessLogEntry(
                id = (i + 1).toLong(),
                timestampMillis = 1_760_000_000_000L + i * 1_000L,
                category = com.example.domain.ProcessLogCategory.entries[i % com.example.domain.ProcessLogCategory.entries.size],
                severity = com.example.domain.ProcessLogSeverity.entries[i % com.example.domain.ProcessLogSeverity.entries.size],
                algorithmName = "AlgoSynth-Gen20-$i",
                stageFlow = "COLLECT->VERIFY->APPLY",
                message = "Walk-forward verification sample $i completed without regression",
                actionTaken = if (i % 4 == 1) "Calibrated weight delta" else null,
                durationMs = 12L + (i % 9)
            )
        }
        val logsFlow = kotlinx.coroutines.flow.MutableStateFlow(sampleLogs)
        val countdownFlow = kotlinx.coroutines.flow.MutableStateFlow(15)
        var settingsOpen by mutableStateOf(true)

        composeRule.setContent {
            TradePulseTheme(darkTheme = false) {
                Box(modifier = Modifier.fillMaxSize()) {
                    if (settingsOpen) {
                        com.example.ui.components.SettingsAndDiagnosticsDialog(
                            isLiveEnabled = true,
                            language = AppLanguage.ID,
                            currency = DisplayCurrency.USD,
                            themeMode = com.example.ui.theme.AppThemeMode.LIGHT,
                            countdownSecondsFlow = countdownFlow,
                            systemTelemetryFlow = rememberStateFlow(com.example.data.local.AppSystemTelemetrySnapshot()),
                            liveLearningStateFlow = rememberStateFlow(com.example.data.local.LiveLearningSessionState()),
                            cloudBackupStatusFlow = rememberStateFlow(com.example.data.CloudBackupStatusSnapshot()),
                            processLogsFlow = logsFlow,
                            selfHealReportFlow = rememberStateFlow(null),
                            onOpenSettings = {},
                            onDismiss = { settingsOpen = false },
                            onToggleLive = {},
                            onToggleLanguage = {},
                            onToggleCurrency = {},
                            onSelectThemeMode = {},
                            onGoogleSignInSuccess = {},
                            onGoogleSignInError = {},
                            onBackupToCloud = {},
                            onRestoreFromCloud = {},
                            onSignOutCloud = {},
                            onClearTempCache = {},
                            onRunLearningNow = {},
                            onRunSelfHealAudit = {},
                            onRunSelfHealFaultTest = {},
                            onClearExecutionLogs = {},
                            onSynthesizeAlgo = {}
                        )
                    }
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_logs_disclosure_row").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_logs_expanded_panel").assertExists()

        // Tick countdown while flinging aggressively across single-pane LazyColumn
        countdownFlow.value = 14
        composeRule.onNodeWithTag("settings_scroll_list").performTouchInput {
            swipeUp(startY = bottom * 0.8f, endY = bottom * 0.15f, durationMillis = 70)
            swipeDown(startY = bottom * 0.2f, endY = bottom * 0.85f, durationMillis = 70)
            swipeUp(startY = bottom * 0.8f, endY = bottom * 0.15f, durationMillis = 70)
        }
        composeRule.waitForIdle()

        // Stray tap on non-clickable title text inside sheet must NOT fall through to scrim
        composeRule.onNode(androidx.compose.ui.test.hasText("Pengaturan")).performTouchInput {
            down(center)
            up()
        }
        composeRule.waitForIdle()
        org.junit.Assert.assertTrue(settingsOpen)
        composeRule.onNodeWithTag("settings_sheet_container").assertExists()

        // Only explicit Done button dismisses cleanly
        composeRule.onNodeWithTag("settings_close_sheet_btn").performClick()
        composeRule.waitForIdle()
        org.junit.Assert.assertFalse(settingsOpen)
    }

    @Test
    @Config(sdk = [36], qualifiers = "sw600dp-w1024dp-h720dp-land-xhdpi")
    fun settingsAndLogs_tabletTwoPaneScroll_neverDismissOrReturnHome() {
        val sampleLogs = List(120) { i ->
            com.example.domain.AppProcessLogEntry(
                id = (i + 1).toLong(),
                timestampMillis = 1_760_000_000_000L + i * 1_000L,
                category = com.example.domain.ProcessLogCategory.entries[i % com.example.domain.ProcessLogCategory.entries.size],
                severity = com.example.domain.ProcessLogSeverity.entries[i % com.example.domain.ProcessLogSeverity.entries.size],
                algorithmName = "AlgoSynth-Tablet-$i",
                stageFlow = "COLLECT->VERIFY->APPLY",
                message = "Two-pane tablet virtualized log stream entry $i",
                actionTaken = null,
                durationMs = 8L
            )
        }
        var settingsOpen by mutableStateOf(true)

        composeRule.setContent {
            TradePulseTheme(darkTheme = false) {
                Box(modifier = Modifier.fillMaxSize()) {
                    if (settingsOpen) {
                        com.example.ui.components.SettingsAndDiagnosticsDialog(
                            isLiveEnabled = true,
                            language = AppLanguage.ID,
                            currency = DisplayCurrency.USD,
                            themeMode = com.example.ui.theme.AppThemeMode.LIGHT,
                            countdownSecondsFlow = rememberStateFlow(12),
                            systemTelemetryFlow = rememberStateFlow(com.example.data.local.AppSystemTelemetrySnapshot()),
                            liveLearningStateFlow = rememberStateFlow(com.example.data.local.LiveLearningSessionState()),
                            cloudBackupStatusFlow = rememberStateFlow(com.example.data.CloudBackupStatusSnapshot()),
                            processLogsFlow = rememberStateFlow(sampleLogs),
                            selfHealReportFlow = rememberStateFlow(null),
                            onOpenSettings = {},
                            onDismiss = { settingsOpen = false },
                            onToggleLive = {},
                            onToggleLanguage = {},
                            onToggleCurrency = {},
                            onSelectThemeMode = {},
                            onGoogleSignInSuccess = {},
                            onGoogleSignInError = {},
                            onBackupToCloud = {},
                            onRestoreFromCloud = {},
                            onSignOutCloud = {},
                            onClearTempCache = {},
                            onRunLearningNow = {},
                            onRunSelfHealAudit = {},
                            onRunSelfHealFaultTest = {},
                            onClearExecutionLogs = {},
                            onSynthesizeAlgo = {}
                        )
                    }
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_scroll_list").assertExists()
        composeRule.onNodeWithTag("settings_logs_list").assertExists()
        composeRule.onNodeWithTag("settings_logs_disclosure_row").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_logs_expanded_panel").assertExists()

        // Fast vertical flings on both independent tablet panes stay open
        composeRule.onNodeWithTag("settings_scroll_list").performTouchInput {
            swipeUp(durationMillis = 70)
            swipeDown(durationMillis = 70)
        }
        composeRule.onNodeWithTag("settings_logs_list").performTouchInput {
            swipeUp(durationMillis = 70)
            swipeDown(durationMillis = 70)
        }
        composeRule.waitForIdle()
        org.junit.Assert.assertTrue(settingsOpen)

        composeRule.onNodeWithTag("settings_close_sheet_btn").performClick()
        composeRule.waitForIdle()
        org.junit.Assert.assertFalse(settingsOpen)
    }

    @Test
    @Config(sdk = [36], qualifiers = "w640dp-h360dp-land-hdpi")
    fun settingsAndLogs_compactLandscapeScroll_neverDismissOrReturnHome() {
        val sampleLogs = List(80) { i ->
            com.example.domain.AppProcessLogEntry(
                id = (i + 1).toLong(),
                timestampMillis = 1_760_000_000_000L + i * 1_000L,
                category = com.example.domain.ProcessLogCategory.entries[i % com.example.domain.ProcessLogCategory.entries.size],
                severity = com.example.domain.ProcessLogSeverity.entries[i % com.example.domain.ProcessLogSeverity.entries.size],
                algorithmName = "AlgoSynth-CompactLand-$i",
                stageFlow = "COLLECT->VERIFY->APPLY",
                message = "Compact landscape log entry $i",
                actionTaken = null,
                durationMs = 9L
            )
        }
        var settingsOpen by mutableStateOf(true)

        composeRule.setContent {
            TradePulseTheme(darkTheme = false) {
                Box(modifier = Modifier.fillMaxSize()) {
                    if (settingsOpen) {
                        com.example.ui.components.SettingsAndDiagnosticsDialog(
                            isLiveEnabled = true,
                            language = AppLanguage.ID,
                            currency = DisplayCurrency.USD,
                            themeMode = com.example.ui.theme.AppThemeMode.LIGHT,
                            countdownSecondsFlow = rememberStateFlow(10),
                            systemTelemetryFlow = rememberStateFlow(com.example.data.local.AppSystemTelemetrySnapshot()),
                            liveLearningStateFlow = rememberStateFlow(com.example.data.local.LiveLearningSessionState()),
                            cloudBackupStatusFlow = rememberStateFlow(com.example.data.CloudBackupStatusSnapshot()),
                            processLogsFlow = rememberStateFlow(sampleLogs),
                            selfHealReportFlow = rememberStateFlow(null),
                            onOpenSettings = {},
                            onDismiss = { settingsOpen = false },
                            onToggleLive = {},
                            onToggleLanguage = {},
                            onToggleCurrency = {},
                            onSelectThemeMode = {},
                            onGoogleSignInSuccess = {},
                            onGoogleSignInError = {},
                            onBackupToCloud = {},
                            onRestoreFromCloud = {},
                            onSignOutCloud = {},
                            onClearTempCache = {},
                            onRunLearningNow = {},
                            onRunSelfHealAudit = {},
                            onRunSelfHealFaultTest = {},
                            onClearExecutionLogs = {},
                            onSynthesizeAlgo = {}
                        )
                    }
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_logs_disclosure_row").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_logs_expanded_panel").assertExists()

        composeRule.onNodeWithTag("settings_scroll_list").performTouchInput {
            swipeUp(startY = bottom * 0.8f, endY = bottom * 0.2f, durationMillis = 70)
            swipeDown(startY = bottom * 0.25f, endY = bottom * 0.8f, durationMillis = 70)
        }
        composeRule.waitForIdle()
        org.junit.Assert.assertTrue(settingsOpen)

        composeRule.onNodeWithTag("settings_close_sheet_btn").performClick()
        composeRule.waitForIdle()
        org.junit.Assert.assertFalse(settingsOpen)
    }

    private fun <T> rememberStateFlow(value: T): kotlinx.coroutines.flow.StateFlow<T> =
        kotlinx.coroutines.flow.MutableStateFlow(value)


    @Test
    fun calculatorScreen_tabletWideWidth_rendersBothTabsWithoutCrash() {
        val candles = buildTrendCandles()
        val analysis = TechnicalEngine.analyzeTechnicals(
            symbol = "BTC",
            candles = candles,
            mode = StrategyMode.TRADING,
            category = AssetCategory.CRYPTO,
            language = AppLanguage.ID
        )
        composeRule.setContent {
            TradePulseTheme(darkTheme = true) {
                Box(modifier = Modifier.size(width = 1024.dp, height = 720.dp)) {
                    com.example.ui.screens.CalculatorScreen(
                        activeAnalysis = analysis,
                        currency = DisplayCurrency.USD,
                        usdToIdrRate = 16_350.0,
                        language = AppLanguage.ID
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("calc_tab_0").assertExists()
        composeRule.onNodeWithTag("calc_tab_1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dca_return_slider").assertExists()
    }

    @Test
    @Config(sdk = [36], qualifiers = "sw600dp-w1024dp-h720dp-land-xhdpi")
    fun tabletFullLayerLayout_borderlessHeaderBottomDockAndScrollHide_renderCleanly() {
        val nvdaAsset = ResolvedAsset(
            symbol = "NVDA",
            tvSymbol = "NASDAQ:NVDA",
            dataSymbol = "NVDA",
            displayName = "NVIDIA Corp",
            exchange = "NASDAQ",
            category = AssetCategory.US_STOCK,
            benchmarkSymbol = "^GSPC"
        )
        val nvdaCandles = buildTrendCandles(startPrice = 128.0, drift = 0.8)
        val nvdaSnap = MarketAssetSnapshot(
            asset = nvdaAsset,
            lastPrice = nvdaCandles.last().close,
            previousClose = nvdaCandles[nvdaCandles.lastIndex - 1].close,
            changePercent = 1.85,
            sparklineCloses = nvdaCandles.takeLast(20).map { it.close },
            dailyCandles = nvdaCandles,
            priceScale = 100
        )

        var selectedTab by mutableStateOf(MainTab.MARKETS)
        var isBottomNavVisible by mutableStateOf(true)

        composeRule.setContent {
            TradePulseTheme(darkTheme = false) {
                Box(modifier = Modifier.fillMaxSize()) {
                    when (selectedTab) {
                        MainTab.MARKETS -> {
                            com.example.ui.components.LiquidGlassHeader(
                                isLiveEnabled = true,
                                isRefreshing = false,
                                isSearchActive = false,
                                language = AppLanguage.ID,
                                currency = DisplayCurrency.USD,
                                themeMode = com.example.ui.theme.AppThemeMode.LIGHT,
                                onToggleSearch = {},
                                onToggleLive = {},
                                onToggleLanguage = {},
                                onToggleCurrency = {},
                                onSelectThemeMode = {}
                            )
                        }
                        MainTab.PORTFOLIO -> {
                            com.example.ui.screens.PortfolioScreen(
                                isRefreshing = false,
                                holdingsState = com.example.viewmodel.PortfolioListUiState.Success(emptyList()),
                                watchlistState = com.example.viewmodel.PortfolioListUiState.Success(emptyList()),
                                snapshots = mapOf(nvdaAsset.tvSymbol to nvdaSnap),
                                currency = DisplayCurrency.USD,
                                usdToIdrRate = 16_350.0,
                                language = AppLanguage.ID,
                                actionMessage = null,
                                onRefresh = {},
                                onClearActionMessage = {},
                                onEnsureAssetsLoaded = {},
                                onAddHolding = { _, _, _, _ -> },
                                onUpdateHolding = { _, _, _, _ -> },
                                onDeleteHolding = {},
                                onSelectAsset = {},
                                onScrollChromeVisibilityChange = { isBottomNavVisible = it }
                            )
                        }
                        MainTab.CALCULATOR -> Unit
                    }

                    androidx.compose.animation.AnimatedVisibility(
                        visible = isBottomNavVisible,
                        modifier = Modifier.align(androidx.compose.ui.Alignment.BottomCenter)
                    ) {
                        com.example.ui.components.FloatingLiquidGlassNavBar(
                            selectedTab = selectedTab,
                            language = AppLanguage.ID,
                            onSelectTab = { selectedTab = it },
                            modifier = Modifier.width(400.dp)
                        )
                    }
                }
            }
        }

        composeRule.waitForIdle()
        // Borderless classic header + bottom Liquid Glass dock (no unified giant top capsule)
        composeRule.onNodeWithTag("liquid_glass_header_bar").assertExists()
        org.junit.Assert.assertTrue(
            composeRule.onAllNodesWithTag("tablet_unified_header_capsule").fetchSemanticsNodes().isEmpty()
        )
        composeRule.onNodeWithTag("floating_bottom_liquid_nav").assertExists()
        composeRule.onNode(androidx.compose.ui.test.hasText("Trade")).assertExists()
        composeRule.onNode(androidx.compose.ui.test.hasText("Pulse")).assertExists()
        composeRule.onNode(androidx.compose.ui.test.hasText("Pasar")).assertExists()
        composeRule.onNode(androidx.compose.ui.test.hasText("Portofolio")).assertExists()
        composeRule.onNode(androidx.compose.ui.test.hasText("Kalkulator")).assertExists()

        // Switch to Portfolio, verify scroll down hides bottom Liquid Glass nav and scroll up restores it
        selectedTab = MainTab.PORTFOLIO
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("add_holding_button").assertExists()
        composeRule.onNodeWithTag("floating_bottom_liquid_nav").assertExists()

        composeRule.onNodeWithTag("portfolio_scroll_list").performTouchInput {
            swipeUp(
                startY = bottom * 0.72f,
                endY = bottom * 0.22f,
                durationMillis = 120
            )
        }
        composeRule.waitForIdle()
        org.junit.Assert.assertFalse(isBottomNavVisible)

        composeRule.onNodeWithTag("portfolio_scroll_list").performTouchInput {
            swipeDown(
                startY = bottom * 0.25f,
                endY = bottom * 0.78f,
                durationMillis = 120
            )
        }
        composeRule.waitForIdle()
        org.junit.Assert.assertTrue(isBottomNavVisible)
    }
}

