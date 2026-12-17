package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import com.example.data.ResolvedAsset
import com.example.data.SymbolResolver
import com.example.data.configureAppCheckAsync
import com.example.domain.LiveCrashAndStagedSelfHealEngine
import com.example.ui.components.AppleCanvasAtmosphere
import com.example.ui.components.AssetLogoPrewarmer
import com.example.ui.components.FloatingLiquidGlassNavBar
import com.example.ui.components.GlobalRuntimeErrorBoundary
import com.example.ui.components.GlobalSelfHealRecoveryBanner
import com.example.ui.components.LocalRuntimeErrorBoundary
import com.example.ui.screens.AssetDetailScreen
import com.example.ui.screens.CalculatorScreen
import com.example.ui.screens.HoldingFormDialog
import com.example.ui.screens.MarketsScreen
import com.example.ui.screens.PortfolioScreen
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.TradePulseTheme
import com.example.util.AppLanguage
import com.example.viewmodel.PortfolioListUiState
import com.example.viewmodel.PortfolioViewModel
import com.example.viewmodel.TradePulseViewModel
import com.example.viewmodel.TradingFeaturesViewModel

enum class MainTab(
    val labelId: String,
    val labelEn: String,
    val icon: ImageVector,
    val tag: String
) {
    MARKETS("Pasar", "Markets", Icons.Rounded.ShowChart, "tab_markets"),
    PORTFOLIO("Portofolio", "Portfolio", Icons.Rounded.AccountBalanceWallet, "tab_portfolio"),
    CALCULATOR("Kalkulator", "Calculator", Icons.Rounded.Calculate, "tab_calculator")
}

class MainActivity : ComponentActivity() {
    private val pendingNotificationSymbol = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)

    private fun extractAndConsumeNotificationTarget(intent: android.content.Intent?) {
        if (intent == null) return
        val tv = intent.getStringExtra(com.example.worker.PriceAlertNotificationHelper.EXTRA_TARGET_TV_SYMBOL)
            ?.trim()
            ?.takeIf { it.isNotBlank() }
        val sym = intent.getStringExtra(com.example.worker.PriceAlertNotificationHelper.EXTRA_TARGET_SYMBOL)
            ?.trim()
            ?.takeIf { it.isNotBlank() }
        val target = tv ?: sym
        if (target != null) {
            pendingNotificationSymbol.value = target
            intent.removeExtra(com.example.worker.PriceAlertNotificationHelper.EXTRA_TARGET_TV_SYMBOL)
            intent.removeExtra(com.example.worker.PriceAlertNotificationHelper.EXTRA_TARGET_SYMBOL)
            intent.removeExtra(com.example.worker.PriceAlertNotificationHelper.EXTRA_SIGNAL_ACTION)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Pre-arm App Check off the Main Thread so FirebaseApp discovery/token probe never blocks Frame 1
        configureAppCheckAsync(applicationContext, intent, lifecycleScope)
        extractAndConsumeNotificationTarget(intent)
        // Install global uncaught force-close crash interceptor so sudden crashes persist diagnostics and auto-heal on restart
        LiveCrashAndStagedSelfHealEngine.installGlobalCrashInterceptor(applicationContext)

        // Offload non-blocking persisted state hydration & legacy cleanup off the main thread so first frame renders well under 1000ms
        lifecycleScope.launch(Dispatchers.IO) {
            com.example.domain.AutonomousUiSelfHealingEngine.loadPersistedProfile(applicationContext)
            com.example.domain.AutonomousFeatureSynthesizerEngine.loadPersistedState(applicationContext)
            com.example.data.local.AppTelemetryStore.purgeLegacyGemmaModelFiles(applicationContext)
        }

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            ),
            navigationBarStyle = SystemBarStyle.auto(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            )
        )

        // Adapt window refresh rate to the device's native display (60Hz/90Hz/120Hz/144Hz & Android 15+ ARR)
        com.example.util.DisplayRefreshRateController.attach(this)

        setContent {
            TradePulseApp(
                pendingNotificationTargetFlow = pendingNotificationSymbol,
                onConsumeNotificationTarget = { pendingNotificationSymbol.value = null },
                onSystemBarThemeChange = { isDark ->
                    val style = if (isDark) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT
                        )
                    }
                    enableEdgeToEdge(
                        statusBarStyle = style,
                        navigationBarStyle = style
                    )
                }
            )
        }
    }

    override fun onResume() {
        super.onResume()
        com.example.util.DisplayRefreshRateController.onResume(this)
    }

    override fun onDestroy() {
        com.example.util.DisplayRefreshRateController.detach(this)
        super.onDestroy()
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        configureAppCheckAsync(applicationContext, intent, lifecycleScope)
        extractAndConsumeNotificationTarget(intent)
    }
}

@Composable
fun TradePulseApp(
    pendingNotificationTargetFlow: kotlinx.coroutines.flow.StateFlow<String?> = kotlinx.coroutines.flow.MutableStateFlow(null),
    onConsumeNotificationTarget: () -> Unit = {},
    onSystemBarThemeChange: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current

    val tradePulseVm: TradePulseViewModel = viewModel()
    val portfolioVm: PortfolioViewModel = viewModel(
        factory = PortfolioViewModel.Factory(context)
    )
    val featuresVm: TradingFeaturesViewModel = viewModel(
        factory = TradingFeaturesViewModel.Factory(context)
    )

    val uiState by tradePulseVm.uiState.collectAsStateWithLifecycle()
    val cachedSnapshots by tradePulseVm.cachedSnapshots.collectAsStateWithLifecycle()
    val holdingsSummary by tradePulseVm.holdingsSummary.collectAsStateWithLifecycle()
    val goldSummary by tradePulseVm.goldSummary.collectAsStateWithLifecycle()
    val holdingsState by portfolioVm.holdingsState.collectAsStateWithLifecycle()
    val watchlistState by portfolioVm.watchlistState.collectAsStateWithLifecycle()
    val cloudSyncError by portfolioVm.cloudSyncError.collectAsStateWithLifecycle()
    val actionMessage by portfolioVm.actionMessage.collectAsStateWithLifecycle()
    val featureStatusMessage by featuresVm.statusMessage.collectAsStateWithLifecycle()
    val cloudAccount by portfolioVm.cloudAccountState.collectAsStateWithLifecycle()
    val performancePeriod by portfolioVm.performancePeriod.collectAsStateWithLifecycle()
    val performanceChartMode by portfolioVm.performanceChartMode.collectAsStateWithLifecycle()
    val priceAlerts by featuresVm.priceAlerts.collectAsStateWithLifecycle()
    val activeAssetDrawings by featuresVm.activeAssetDrawings.collectAsStateWithLifecycle()
    val journalEntries by featuresVm.journalEntries.collectAsStateWithLifecycle()
    val hasMoreJournalEntries by featuresVm.hasMoreJournalEntries.collectAsStateWithLifecycle()
    val isLoadingMoreJournal by featuresVm.isLoadingMoreJournal.collectAsStateWithLifecycle()
    val journalAnalytics by featuresVm.journalAnalytics.collectAsStateWithLifecycle()
    val psychologyAnswers by featuresVm.psychologyAnswers.collectAsStateWithLifecycle()
    val pricePredictions by featuresVm.pricePredictions.collectAsStateWithLifecycle()
    val psychologyProfile by featuresVm.psychologyProfile.collectAsStateWithLifecycle()
    val adaptiveBlueprint by com.example.domain.AutonomousFeatureSynthesizerEngine
        .blueprintFlow
        .collectAsStateWithLifecycle()
    val appUpdateState by tradePulseVm.appUpdateStateFlow.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(1_500L)
        tradePulseVm.checkForAppUpdates(force = false)
    }

    val updateLifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(updateLifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                tradePulseVm.checkForAppUpdates(force = false)
            }
        }
        updateLifecycleOwner.lifecycle.addObserver(observer)
        onDispose { updateLifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(uiState.activeDetail?.asset?.tvSymbol) {
        val activeAsset = uiState.activeDetail?.asset
        featuresVm.setActiveDrawingAsset(activeAsset?.tvSymbol)
        if (activeAsset != null) {
            com.example.domain.AutonomousFeatureSynthesizerEngine.recordStockOpened(
                tvSymbol = activeAsset.tvSymbol,
                symbol = activeAsset.symbol,
                displayName = activeAsset.displayName,
                categoryName = activeAsset.category.name
            )
        } else {
            com.example.domain.AutonomousFeatureSynthesizerEngine.recordStockClosed()
        }
    }
    LaunchedEffect(uiState.language) {
        com.example.domain.AutonomousUiSelfHealingEngine.setLanguageHint(uiState.language)
    }
    LaunchedEffect(uiState.snapshots) {
        if (uiState.snapshots.isNotEmpty()) {
            featuresVm.syncPredictionsWithSnapshots(cachedSnapshots + uiState.snapshots)
        }
    }

    val systemDark = isSystemInDarkTheme()
    val isDarkTheme = when (uiState.themeMode) {
        AppThemeMode.SYSTEM -> systemDark
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }

    var lastAppliedDark by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(isDarkTheme, uiState.themeMode) {
        // Avoid redundant WindowManager/SurfaceSyncGroup relayout on Frame 1 when SystemBarStyle.auto already matches
        if (lastAppliedDark == null && uiState.themeMode == AppThemeMode.SYSTEM) {
            lastAppliedDark = isDarkTheme
            return@LaunchedEffect
        }
        if (lastAppliedDark == null) {
            // Allow Frame 1 SurfaceSyncGroup transaction to complete before updating system bar contrast style
            androidx.compose.runtime.withFrameNanos { }
        }
        if (lastAppliedDark != isDarkTheme) {
            lastAppliedDark = isDarkTheme
            onSystemBarThemeChange(isDarkTheme)
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, tradePulseVm, context) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    tradePulseVm.setAppForegrounded(true)
                    com.example.domain.AutonomousFeatureSynthesizerEngine.onSessionStarted(context)
                }
                Lifecycle.Event.ON_STOP -> {
                    tradePulseVm.setAppForegrounded(false)
                    // Run both post-exit UI Self-Healing & Behavioral Feature Re-Synthesis safely when user leaves the app
                    com.example.domain.AutonomousUiSelfHealingEngine.onAppBackgroundedOrExited(
                        context = context,
                        language = uiState.language
                    )
                    com.example.domain.AutonomousFeatureSynthesizerEngine.onAppExitedOrBackgrounded(
                        context = context,
                        language = uiState.language
                    )
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val pendingNotificationTarget by pendingNotificationTargetFlow.collectAsStateWithLifecycle()
    LaunchedEffect(pendingNotificationTarget) {
        val rawTarget = pendingNotificationTarget?.trim()?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        val resolved = SymbolResolver.resolveAssetSymbol(rawTarget)
        tradePulseVm.selectAsset(resolved)
        onConsumeNotificationTarget()
    }

    LaunchedEffect(Unit) {
        // Confirm active self-healed UI profile rendered safely without crashing (clears boot canary)
        com.example.domain.AutonomousUiSelfHealingEngine.markActiveProfileRenderVerified(context)
        AssetLogoPrewarmer.prewarm(context, SymbolResolver.POPULAR_ASSETS_INDEX)
        runCatching {
            val credentialManager = androidx.credentials.CredentialManager.create(context)
            val activityScope = (context as? androidx.lifecycle.LifecycleOwner)?.lifecycleScope ?: this
            com.example.data.GoogleAuthHelper.attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = { tradePulseVm.onGoogleSignInSuccess() },
                onUnauthenticated = {},
                scope = activityScope
            )
        }
    }

    TradePulseTheme(
        darkTheme = isDarkTheme,
        liquidGlassMode = uiState.liquidGlassMode,
        liquidGlassRefraction = uiState.liquidGlassRefraction,
        reduceTransparency = uiState.reduceTransparency
    ) {
        CompositionLocalProvider(LocalRuntimeErrorBoundary provides GlobalRuntimeErrorBoundary) {
        val tpColors = TradePulseTheme.colors

        // Preserved scroll state so returning from AssetDetail or switching tabs NEVER resets scroll
        val marketsListState = rememberLazyListState()

        var selectedTab by rememberSaveable { mutableStateOf(MainTab.MARKETS) }
        var persistedPortfolioSubTab by rememberSaveable { mutableIntStateOf(0) }
        var requestedPortfolioTab by remember { mutableStateOf<Int?>(null) }
        var quickAddTarget by remember { mutableStateOf<Pair<ResolvedAsset, Double>?>(null) }
        var showMainAddHoldingDialog by remember { mutableStateOf(false) }

        val marketAssets = remember(uiState.selectedFilter) {
            tradePulseVm.getFilteredMarketAssets()
        }
        val watchlistedSymbols = remember(watchlistState) {
            (watchlistState as? PortfolioListUiState.Success)
                ?.data
                ?.map { it.tvSymbol }
                ?.toSet()
                .orEmpty()
        }

        val handleSelectTab: (MainTab) -> Unit = { tab ->
            if (uiState.activeDetail != null) {
                tradePulseVm.closeAssetDetail()
            }
            com.example.domain.AutonomousFeatureSynthesizerEngine.recordTabSelected(tab.name)
            selectedTab = tab
        }

        // Pressing system Back on secondary tabs returns cleanly to Markets instead of exiting immediately
        BackHandler(
            enabled = uiState.activeDetail == null &&
                quickAddTarget == null &&
                !showMainAddHoldingDialog &&
                selectedTab != MainTab.MARKETS
        ) {
            selectedTab = MainTab.MARKETS
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
        ) {
            val scopeMaxWidth = maxWidth
            val scopeMaxHeight = maxHeight
            AppleCanvasAtmosphere(modifier = Modifier.fillMaxSize()) {
                val adaptive = TradePulseTheme.adaptive
                val uiSpec = adaptive.uiSpec
                val isCompactLandscape = scopeMaxWidth > scopeMaxHeight && minOf(scopeMaxWidth, scopeMaxHeight) < 600.dp
                val prefersReducedMotion = com.example.ui.theme.rememberPrefersReducedMotion()
                var isBottomNavVisible by remember { mutableStateOf(true) }

                LaunchedEffect(selectedTab, uiState.activeDetail) {
                    isBottomNavVisible = true
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    val activeDetail = uiState.activeDetail
                    if (activeDetail != null) {
                        val isSaved = activeDetail.asset.tvSymbol in watchlistedSymbols

                        AssetDetailScreen(
                            detail = activeDetail,
                            snapshot = uiState.snapshots[activeDetail.asset.tvSymbol],
                            currency = uiState.currency,
                            usdToIdrRate = uiState.usdToIdrRate,
                            language = uiState.language,
                            strategyMode = uiState.strategyMode,
                            isWatchlisted = isSaved,
                            onBack = { tradePulseVm.closeAssetDetail() },
                            onRefreshDetail = { tradePulseVm.refreshActiveDetail() },
                            onRefreshNews = { tradePulseVm.refreshActiveAssetNews() },
                            onFetchHeadlineExcerpt = { headline ->
                                tradePulseVm.fetchHeadlinePreviewExcerpt(headline, activeDetail.asset.symbol)
                            },
                            onSelectTimeframe = { tf ->
                                com.example.domain.AutonomousFeatureSynthesizerEngine.recordChartTimeframeSelected(
                                    timeframeLabel = tf.label,
                                    tvSymbol = activeDetail.asset.tvSymbol
                                )
                                tradePulseVm.selectChartTimeframe(tf)
                            },
                            onSetTradingViewExpanded = { tradePulseVm.setTradingViewExpanded(it) },
                            onRefreshAi = { tradePulseVm.refreshAiSynthesis() },
                            onToggleStrategyMode = { tradePulseVm.toggleStrategyMode() },
                            onToggleWatchlist = { asset -> portfolioVm.toggleWatchlist(asset, isSaved) },
                            onAddToPortfolio = { asset, price ->
                                com.example.domain.AutonomousFeatureSynthesizerEngine.recordStockDeepAction(
                                    tvSymbol = asset.tvSymbol,
                                    actionType = "PORTFOLIO_ADD"
                                )
                                quickAddTarget = asset to price
                            },
                            isCandlestickStyle = uiState.isCandlestickStyle,
                            onToggleChartStyle = { tradePulseVm.setCandlestickStyle(it) },
                            onResolveDirectUrl = { headline ->
                                tradePulseVm.resolveDirectHeadlineUrl(headline)
                            },
                            onRefreshSchedule = { tradePulseVm.refreshMarketSchedules() },
                            priceAlertsForAsset = priceAlerts.filter { it.tvSymbol == activeDetail.asset.tvSymbol },
                            onAddPriceAlert = { type, threshold, note ->
                                com.example.domain.AutonomousFeatureSynthesizerEngine.recordStockDeepAction(
                                    tvSymbol = activeDetail.asset.tvSymbol,
                                    actionType = "ALERT"
                                )
                                com.example.domain.AutonomousFeatureSynthesizerEngine.recordTapAction(
                                    actionId = "add_price_alert",
                                    labelId = "Alert Harga",
                                    labelEn = "Price Alert",
                                    category = "PRICE_ALERT"
                                )
                                featuresVm.addPriceAlert(activeDetail.asset, type, threshold, note)
                            },
                            onTogglePriceAlert = { id, enabled ->
                                featuresVm.togglePriceAlert(id, enabled)
                            },
                            onDeletePriceAlert = { id ->
                                featuresVm.deletePriceAlert(id)
                            },
                            onRunImmediateAlertCheck = {
                                featuresVm.runImmediateAlertCheck()
                            },
                            chartDrawings = activeAssetDrawings,
                            onSaveChartDrawing = { drawType, startTs, startP, endTs, endP ->
                                featuresVm.saveChartDrawing(
                                    asset = activeDetail.asset,
                                    timeframe = activeDetail.selectedTimeframe.label,
                                    drawingType = drawType,
                                    startTimeMillis = startTs,
                                    startPrice = startP,
                                    endTimeMillis = endTs,
                                    endPrice = endP
                                )
                            },
                            onClearChartDrawings = {
                                featuresVm.clearChartDrawingsForAsset(activeDetail.asset.tvSymbol)
                            },
                            onLogToJournal = { resolved, dir, ep, xp, qty, er, xr, psych, sig, score ->
                                featuresVm.addJournalEntry(resolved, dir, ep, xp, qty, er, xr, psych, sig, score)
                            },
                            psychologyProfile = psychologyProfile,
                            onAnalyzeTimesFmRisk = { fc ->
                                tradePulseVm.analyzeTimesFmRiskWithGemini(fc)
                            }
                        )

                        quickAddTarget?.let { (asset, livePrice) ->
                            val isId = uiState.language == AppLanguage.ID
                            HoldingFormDialog(
                                title = if (isId) "Tambah ${asset.symbol} ke Portofolio" else "Add ${asset.symbol} to Portfolio",
                                initialAsset = asset,
                                initialQuantity = "1",
                                initialAvgPrice = if (livePrice > 0.0) livePrice.toString() else "",
                                initialNotes = "",
                                allowChangeSymbol = false,
                                snapshots = uiState.snapshots,
                                currency = uiState.currency,
                                usdToIdrRate = uiState.usdToIdrRate,
                                language = uiState.language,
                                onDismiss = { quickAddTarget = null },
                                onConfirm = { resolved, qty, avg, notes ->
                                    portfolioVm.addHolding(resolved, qty, avg, notes) {
                                        quickAddTarget = null
                                    }
                                }
                            )
                        }
                    } else {
                        androidx.compose.animation.AnimatedContent(
                            targetState = selectedTab,
                            transitionSpec = {
                                if (prefersReducedMotion) {
                                    androidx.compose.animation.EnterTransition.None togetherWith
                                        androidx.compose.animation.ExitTransition.None
                                } else {
                                    (androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(220)) +
                                        androidx.compose.animation.scaleIn(
                                            initialScale = 0.985f,
                                            animationSpec = androidx.compose.animation.core.tween(220)
                                        )) togetherWith
                                        androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(160))
                                }
                            },
                            label = "main_tab_transition"
                        ) { tab ->
                            when (tab) {
                                MainTab.MARKETS -> {
                                    MarketsScreen(
                                        state = uiState,
                                        cachedSnapshots = cachedSnapshots,
                                        tickerAssets = tradePulseVm.tickerTapeAssets,
                                        marketAssets = marketAssets,
                                        listState = marketsListState,
                                        onToggleLive = { tradePulseVm.toggleLive() },
                                        onToggleLanguage = { tradePulseVm.toggleLanguage() },
                                        onToggleCurrency = { tradePulseVm.toggleCurrency() },
                                        onSelectThemeMode = { tradePulseVm.setThemeMode(it) },
                                        onSelectLiquidGlassMode = { tradePulseVm.setLiquidGlassMode(it) },
                                        onToggleLiquidGlassRefraction = { tradePulseVm.setLiquidGlassRefraction(it) },
                                        onToggleReduceTransparency = { tradePulseVm.setReduceTransparency(it) },
                                        onRefresh = { tradePulseVm.refreshAllMarkets(silent = false) },
                                        onSearchQueryChange = { q ->
                                            if (q.length == 2) {
                                                com.example.domain.AutonomousFeatureSynthesizerEngine.recordTapAction(
                                                    actionId = "search_ticker",
                                                    labelId = "Cari Saham",
                                                    labelEn = "Search Ticker",
                                                    category = "SEARCH"
                                                )
                                            }
                                            tradePulseVm.onSearchQueryChanged(q)
                                        },
                                        onClearSearch = { tradePulseVm.clearSearch() },
                                        onSelectCategory = { cat ->
                                            com.example.domain.AutonomousFeatureSynthesizerEngine.recordTapAction(
                                                actionId = "filter_${cat.name}",
                                                labelId = "Filter ${cat.labelId}",
                                                labelEn = "${cat.labelEn} Filter",
                                                category = if (cat == com.example.viewmodel.MarketCategoryFilter.GOLD_COMMODITIES) {
                                                    "PORTFOLIO_GOLD"
                                                } else {
                                                    "MARKET_FILTER"
                                                }
                                            )
                                            tradePulseVm.setCategoryFilter(cat)
                                        },
                                        onSelectAsset = { tradePulseVm.selectAsset(it) },
                                        onRefreshSentiment = { tradePulseVm.refreshMarketSentiment(force = true) },
                                        onFetchHeadlineExcerpt = { headline ->
                                            com.example.domain.AutonomousFeatureSynthesizerEngine.recordTapAction(
                                                actionId = "read_news_briefing",
                                                labelId = "Berita Pasar",
                                                labelEn = "Market News",
                                                category = "NEWS_BRIEFING"
                                            )
                                            tradePulseVm.fetchHeadlinePreviewExcerpt(headline, headline.relatedSymbol)
                                        },
                                        sideRailClearanceDp = 0.dp,
                                        onScrollChromeVisibilityChange = { isBottomNavVisible = it },
                                        onSelectNewsTopic = { tradePulseVm.selectNewsTopic(it) },
                                        onSelectNewsSort = { tradePulseVm.setNewsSortOrder(it) },
                                        onRefreshTopicNews = { tradePulseVm.refreshSelectedNewsTopic() },
                                        onResolveDirectUrl = { headline ->
                                            tradePulseVm.resolveDirectHeadlineUrl(headline)
                                        },
                                        countdownSecondsFlow = tradePulseVm.countdownSecondsFlow,
                                        systemTelemetryFlow = tradePulseVm.systemTelemetryFlow,
                                        liveLearningStateFlow = tradePulseVm.liveLearningStateFlow,
                                        cloudBackupStatusFlow = tradePulseVm.cloudBackupStatusFlow,
                                        processLogsFlow = tradePulseVm.processLogsFlow,
                                        selfHealReportFlow = tradePulseVm.selfHealReportFlow,
                                        onOpenSettings = { tradePulseVm.refreshSettingsDiagnostics() },
                                        onStartGoogleSignIn = { ctx -> tradePulseVm.startGoogleSignIn(ctx) },
                                        onGoogleSignInSuccess = { tradePulseVm.onGoogleSignInSuccess() },
                                        onGoogleSignInError = { tradePulseVm.onGoogleSignInError(it) },
                                        onBackupToCloud = { tradePulseVm.backupDataToCloud() },
                                        onRestoreFromCloud = { tradePulseVm.restoreDataFromCloud() },
                                        onSignOutCloud = { tradePulseVm.signOutCloudAccount() },
                                        onClearTempCache = { tradePulseVm.clearTemporaryCache() },
                                        onRunLearningNow = { tradePulseVm.runInteractiveLearningNow() },
                                        onRunSelfHealAudit = { tradePulseVm.runSelfHealingAuditNow() },
                                        onRunSelfHealFaultTest = { tradePulseVm.runSelfHealingFaultTestNow() },
                                        onClearExecutionLogs = { tradePulseVm.clearExecutionLogs() },
                                        onSynthesizeAlgo = { tradePulseVm.synthesizeNextAlgoGenerationNow() },
                                        holdingsSummary = holdingsSummary,
                                        goldSummary = goldSummary,
                                        adaptiveBlueprint = adaptiveBlueprint,
                                        onOpenPortfolio = { handleSelectTab(MainTab.PORTFOLIO) },
                                        onOpenPortfolioSubTab = { subTab ->
                                            val target = (subTab ?: persistedPortfolioSubTab).coerceIn(0, 5)
                                            persistedPortfolioSubTab = target
                                            requestedPortfolioTab = target
                                            if (target == 5) {
                                                com.example.domain.AutonomousFeatureSynthesizerEngine.recordTapAction(
                                                    actionId = "open_gold_tab",
                                                    labelId = "Tab Emas",
                                                    labelEn = "Gold Tab",
                                                    category = "PORTFOLIO_GOLD"
                                                )
                                            }
                                            handleSelectTab(MainTab.PORTFOLIO)
                                        },
                                        onOpenCalculator = { handleSelectTab(MainTab.CALCULATOR) },
                                        onQuickAddHolding = { showMainAddHoldingDialog = true },
                                        psychologyProfile = psychologyProfile,
                                        onOpenPsychology = {
                                            com.example.domain.AutonomousFeatureSynthesizerEngine.recordTapAction(
                                                actionId = "open_psychology",
                                                labelId = "Psikologi Trading",
                                                labelEn = "Trading Psychology",
                                                category = "PSYCHOLOGY_JOURNAL"
                                            )
                                            persistedPortfolioSubTab = 4
                                            requestedPortfolioTab = 4
                                            handleSelectTab(MainTab.PORTFOLIO)
                                        },
                                        hasCompletedFirstLaunchOnboarding = true,
                                        gemmaBackgroundStateFlow = tradePulseVm.gemmaBackgroundStateFlow,
                                        onToggleGemmaBackgroundEnabled = { tradePulseVm.toggleGemmaBackgroundEnabled(it) },
                                        onToggleGemmaBackgroundRole = { role, enabled ->
                                            tradePulseVm.toggleGemmaBackgroundRole(role, enabled)
                                        },
                                        onRunGemmaBackgroundNow = { tradePulseVm.runGemmaBackgroundNow(forceRun = true) }
                                    )
                                }

                                MainTab.PORTFOLIO -> {
                                    val portfolioSnapshots = remember(cachedSnapshots, uiState.snapshots) {
                                        cachedSnapshots + uiState.snapshots
                                    }
                                    PortfolioScreen(
                                        isRefreshing = uiState.isRefreshing,
                                        holdingsState = holdingsState,
                                        watchlistState = watchlistState,
                                        snapshots = portfolioSnapshots,
                                        currency = uiState.currency,
                                        usdToIdrRate = uiState.usdToIdrRate,
                                        language = uiState.language,
                                        actionMessage = actionMessage ?: featureStatusMessage,
                                        onRefresh = { tradePulseVm.refreshAllMarkets(silent = false) },
                                        onClearActionMessage = {
                                            portfolioVm.clearActionMessage()
                                            featuresVm.clearStatusMessage()
                                        },
                                        onEnsureAssetsLoaded = {
                                            tradePulseVm.ensurePortfolioAssetsLoaded(it, includeHistory = true)
                                        },
                                        onAddHolding = { asset, qty, avg, notes ->
                                            portfolioVm.addHolding(asset, qty, avg, notes)
                                        },
                                        onUpdateHolding = { id, qty, avg, notes ->
                                            portfolioVm.updateHolding(id, qty, avg, notes)
                                        },
                                        onReplaceHoldingAsset = { id, newAsset, qty, avg, notes ->
                                            portfolioVm.replaceHoldingAsset(id, newAsset, qty, avg, notes)
                                        },
                                        onDeleteHolding = { id -> portfolioVm.deleteHolding(id) },
                                        onSelectAsset = { tradePulseVm.selectAsset(it) },
                                        sideRailClearanceDp = 0.dp,
                                        onScrollChromeVisibilityChange = { isBottomNavVisible = it },
                                        onQuickAddWatchlist = { asset ->
                                            portfolioVm.toggleWatchlist(asset, currentlySaved = false)
                                        },
                                        headlines = uiState.headlines,
                                        rebalanceTargets = uiState.rebalanceTargets,
                                        rebalanceAiState = uiState.rebalanceAiState,
                                        onSaveRebalanceTargets = { tradePulseVm.saveRebalanceTargets(it) },
                                        onRequestAiRebalance = {
                                            tradePulseVm.requestPortfolioRebalanceAi(it, forceRefresh = true)
                                        },
                                        portfolioChartRange = uiState.portfolioChartRange,
                                        onSelectPortfolioChartRange = { tradePulseVm.selectPortfolioChartRange(it) },
                                        performancePeriod = performancePeriod,
                                        performanceChartMode = performanceChartMode,
                                        onSelectPerformancePeriod = { portfolioVm.selectPerformancePeriod(it) },
                                        onSelectPerformanceChartMode = { portfolioVm.selectPerformanceChartMode(it) },
                                        onReorderWatchlist = { portfolioVm.reorderWatchlist(it) },
                                        onRemoveWatchlist = { asset ->
                                            portfolioVm.toggleWatchlist(asset, currentlySaved = true)
                                        },
                                        cloudAccount = cloudAccount,
                                        onGoogleSignInSuccess = { tradePulseVm.onGoogleSignInSuccess() },
                                        onGoogleSignInError = { msg ->
                                            tradePulseVm.onGoogleSignInError(msg)
                                            portfolioVm.showCloudMessage(msg)
                                        },
                                        onSignOutCloud = { tradePulseVm.signOutCloudAccount() },
                                        onRetryCloudSync = { portfolioVm.retryCloudSync() },
                                        cloudSyncError = cloudSyncError,
                                        journalEntries = journalEntries,
                                        journalAnalytics = journalAnalytics,
                                        onAddJournalEntry = { resolved, dir, ep, xp, qty, er, xr, psych, sig, score ->
                                            featuresVm.addJournalEntry(resolved, dir, ep, xp, qty, er, xr, psych, sig, score)
                                        },
                                        onCloseJournalEntry = { entry, xp, xr, psych ->
                                            featuresVm.closeJournalEntry(entry, xp, xr, psych)
                                        },
                                        onDeleteJournalEntry = { id ->
                                            featuresVm.deleteJournalEntry(id)
                                        },
                                        hasMoreJournalEntries = hasMoreJournalEntries,
                                        isLoadingMoreJournal = isLoadingMoreJournal,
                                        onLoadMoreJournalEntries = {
                                            featuresVm.loadMoreJournalEntries()
                                        },
                                        psychologyProfile = psychologyProfile,
                                        psychologyAnswers = psychologyAnswers,
                                        pricePredictions = pricePredictions,
                                        onSelectQuizAnswer = { qId, optId ->
                                            featuresVm.submitPsychologyAnswer(qId, optId)
                                        },
                                        onResetQuiz = {
                                            featuresVm.resetPsychologyAssessment()
                                        },
                                        onSubmitPrediction = { asset, price, dir, conf, rationale, sig ->
                                            featuresVm.submitPricePrediction(asset, price, dir, conf, rationale, sig)
                                        },
                                        onRefreshPredictionEvaluations = {
                                            featuresVm.syncPredictionsWithSnapshots(portfolioSnapshots)
                                        },
                                        onDeletePrediction = { id ->
                                            featuresVm.deletePricePrediction(id)
                                        },
                                        requestedTab = requestedPortfolioTab,
                                        onRequestedTabConsumed = { requestedPortfolioTab = null },
                                        goldSummary = goldSummary,
                                        onUpsertGoldHolding = { id, cat, label, grams, avgBuy, notes, providerId ->
                                            com.example.domain.AutonomousFeatureSynthesizerEngine.recordTapAction(
                                                actionId = "gold_upsert_${cat.name}_${providerId.ifBlank { "default" }}",
                                                labelId = "Update Emas ${cat.name}",
                                                labelEn = "Update Gold ${cat.name}",
                                                category = "PORTFOLIO_GOLD"
                                            )
                                            tradePulseVm.upsertGoldHolding(id, cat, label, grams, avgBuy, notes, providerId)
                                        },
                                        onDeleteGoldHolding = { id ->
                                            tradePulseVm.deleteGoldHolding(id)
                                        },
                                        onRefreshAntamPrices = {
                                            com.example.domain.AutonomousFeatureSynthesizerEngine.recordTapAction(
                                                actionId = "gold_refresh_antam",
                                                labelId = "Cek Harga Antam",
                                                labelEn = "Check Antam Price",
                                                category = "PORTFOLIO_GOLD"
                                            )
                                            tradePulseVm.refreshAntamGoldPrice()
                                        },
                                        onSetManualAntamOverride = { retail, buyback ->
                                            tradePulseVm.setManualAntamOverride(retail, buyback)
                                        },
                                        selectedSubTab = persistedPortfolioSubTab,
                                        onSelectSubTab = { nextSub ->
                                            persistedPortfolioSubTab = nextSub.coerceIn(0, 5)
                                        }
                                    )
                                }

                                MainTab.CALCULATOR -> {
                                    CalculatorScreen(
                                        activeAnalysis = uiState.activeDetail?.analysis ?: uiState.lastAnalyzedResult,
                                        currency = uiState.currency,
                                        usdToIdrRate = uiState.usdToIdrRate,
                                        language = uiState.language,
                                        sideRailClearanceDp = 0.dp,
                                        onScrollChromeVisibilityChange = { isBottomNavVisible = it },
                                        onRecordCalculatorSetup = { sym, entry, rrr, risk, analysis ->
                                            com.example.domain.AutonomousFeatureSynthesizerEngine.recordTapAction(
                                                actionId = "calculator_risk_setup",
                                                labelId = "Hitung Risiko & Lot",
                                                labelEn = "Risk & Lot Sizing",
                                                category = "RISK_CALCULATOR"
                                            )
                                            tradePulseVm.recordCalculatorSetup(sym, entry, rrr, risk, analysis)
                                        },
                                        psychologyProfile = psychologyProfile
                                    )
                                }
                            }
                        }
                    }

                    // Bottom Floating Liquid Glass Dock across ALL device types, hiding/showing cleanly on scroll
                    AnimatedVisibility(
                        visible = isBottomNavVisible && uiState.activeDetail == null,
                        enter = slideInVertically(
                            animationSpec = androidx.compose.animation.core.tween(240)
                        ) { it } + fadeIn(androidx.compose.animation.core.tween(200)),
                        exit = slideOutVertically(
                            animationSpec = androidx.compose.animation.core.tween(210)
                        ) { it } + fadeOut(androidx.compose.animation.core.tween(160)),
                        modifier = Modifier.align(Alignment.BottomCenter)
                    ) {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            com.example.ui.components.ScrollEdgeAtmosphereFade(
                                isTop = false,
                                height = 50.dp,
                                modifier = Modifier.align(Alignment.BottomCenter)
                            )
                            FloatingLiquidGlassNavBar(
                                selectedTab = selectedTab,
                                language = uiState.language,
                                onSelectTab = handleSelectTab,
                                isCompactLandscape = isCompactLandscape,
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .navigationBarsPadding()
                                    .padding(
                                        horizontal = if (isCompactLandscape) 16.dp else 20.dp,
                                        vertical = if (isCompactLandscape) 6.dp else 10.dp
                                    )
                                    .widthIn(
                                        max = when {
                                            uiSpec.isTabletLayout -> 400.dp
                                            isCompactLandscape -> 390.dp
                                            else -> 440.dp
                                        }
                                    )
                            )
                        }
                    }

                    // Non-intrusive top-level live / post-force-close staged self-heal banner
                    GlobalSelfHealRecoveryBanner(
                        language = uiState.language,
                        modifier = Modifier.align(Alignment.TopCenter)
                    )

                    // Policy-compliant OTA update notification banner when a newer GitHub Release exists
                    com.example.ui.components.OtaUpdateFloatingBanner(
                        state = appUpdateState,
                        isId = uiState.language == AppLanguage.ID,
                        onDismiss = { tradePulseVm.dismissAppUpdateBanner() },
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .statusBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                            .widthIn(max = 520.dp)
                    )

                    if (showMainAddHoldingDialog && uiState.activeDetail == null) {
                        val isId = uiState.language == AppLanguage.ID
                        val defaultAsset = remember {
                            SymbolResolver.POPULAR_ASSETS_INDEX.firstOrNull { it.symbol == "AAPL" }
                                ?: SymbolResolver.resolveAssetSymbol("AAPL")
                        }
                        val defaultLivePrice = uiState.snapshots[defaultAsset.tvSymbol]?.lastPrice ?: 0.0
                        HoldingFormDialog(
                            title = if (isId) "Tambah Aset ke Portofolio" else "Add Asset to Portfolio",
                            initialAsset = defaultAsset,
                            initialQuantity = "1",
                            initialAvgPrice = if (defaultLivePrice > 0.0) defaultLivePrice.toString() else "",
                            initialNotes = "",
                            allowChangeSymbol = true,
                            snapshots = uiState.snapshots,
                            currency = uiState.currency,
                            usdToIdrRate = uiState.usdToIdrRate,
                            language = uiState.language,
                            onDismiss = { showMainAddHoldingDialog = false },
                            onConfirm = { resolved, qty, avg, notes ->
                                portfolioVm.addHolding(resolved, qty, avg, notes) {
                                    showMainAddHoldingDialog = false
                                }
                            }
                        )
                    }
                }
            }
        }
        }
    }
}
