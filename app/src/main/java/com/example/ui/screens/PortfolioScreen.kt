package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import kotlinx.coroutines.launch
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Balance
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.credentials.CredentialManager
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.AssetCategory
import com.example.data.CloudAccountInfo
import com.example.data.GoogleAuthHelper
import com.example.data.MarketAssetSnapshot
import com.example.data.MarketHeadline
import com.example.data.PortfolioHolding
import com.example.data.ResolvedAsset
import com.example.data.SymbolResolver
import com.example.data.WatchlistItem
import com.example.domain.HoldingInputBasis
import com.example.domain.HoldingInputCurrency
import com.example.domain.PerformanceChartMode
import com.example.domain.PerformanceTimePeriod
import com.example.domain.PortfolioHoldingMathEngine
import com.example.domain.PortfolioRebalancePlan
import com.example.domain.PortfolioRebalancingEngine
import com.example.ui.components.AppleAssetRowSkeleton
import com.example.ui.components.AppleInsetGroupedCard
import com.example.ui.components.AppleInsetHairlineDivider
import com.example.ui.components.ApplePartSectionHeader
import com.example.ui.components.AppleSkeletonBlock
import com.example.ui.components.AssetLogoAvatar
import com.example.ui.components.Ios3DCard
import com.example.ui.components.Ios3DSubTile
import com.example.ui.components.IosPullToRefreshBox
import com.example.ui.components.LiquidGlassButton
import com.example.ui.components.LiquidGlassChromeSurface
import com.example.ui.components.PortfolioGrowthChartCard
import com.example.ui.components.PortfolioPerformanceSummaryCard
import com.example.ui.components.PortfolioRebalanceSection
import com.example.ui.components.WatchlistCarouselSection
import com.example.ui.components.WatchlistHeatmapCard
import com.example.ui.components.appleBackdropBlur
import com.example.ui.components.ios3DHeroBevel
import com.example.ui.components.iosHeroScrollParallax
import com.example.ui.components.iosVerticalScrollItem3D
import com.example.ui.theme.AppleAmber
import com.example.ui.theme.AppleGreen
import com.example.ui.theme.AppleRed
import com.example.ui.theme.AppleSystemBlue
import com.example.ui.theme.ConcentricTokens
import com.example.ui.theme.TabularMonoTextStyle
import com.example.ui.theme.TradePulseTheme
import com.example.util.AppLanguage
import com.example.util.DisplayCurrency
import com.example.util.PriceFormatter
import com.example.util.PullToRefreshHapticEffect
import com.example.util.rememberTactileHaptics
import com.example.viewmodel.PortfolioListUiState
import com.example.viewmodel.RebalanceAiUiState

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PortfolioScreen(
    isRefreshing: Boolean,
    holdingsState: PortfolioListUiState<List<PortfolioHolding>>,
    watchlistState: PortfolioListUiState<List<WatchlistItem>>,
    snapshots: Map<String, MarketAssetSnapshot>,
    currency: DisplayCurrency,
    usdToIdrRate: Double,
    language: AppLanguage,
    actionMessage: String?,
    onRefresh: () -> Unit,
    onClearActionMessage: () -> Unit,
    onEnsureAssetsLoaded: (List<ResolvedAsset>) -> Unit,
    onAddHolding: (ResolvedAsset, Double, Double, String?) -> Unit,
    onUpdateHolding: (String, Double, Double, String?) -> Unit,
    onDeleteHolding: (String) -> Unit,
    onSelectAsset: (ResolvedAsset) -> Unit,
    modifier: Modifier = Modifier,
    sideRailClearanceDp: Dp = 0.dp,
    onScrollChromeVisibilityChange: ((Boolean) -> Unit)? = null,
    onReplaceHoldingAsset: ((String, ResolvedAsset, Double, Double, String?) -> Unit)? = null,
    onQuickAddWatchlist: ((ResolvedAsset) -> Unit)? = null,
    headlines: List<MarketHeadline> = emptyList(),
    rebalanceTargets: Map<String, Double> = emptyMap(),
    rebalanceAiState: RebalanceAiUiState = RebalanceAiUiState.Idle,
    onSaveRebalanceTargets: (Map<String, Double>) -> Unit = {},
    onRequestAiRebalance: (PortfolioRebalancePlan) -> Unit = {},
    portfolioChartRange: com.example.ui.components.PortfolioChartRange = com.example.ui.components.PortfolioChartRange.M3,
    onSelectPortfolioChartRange: (com.example.ui.components.PortfolioChartRange) -> Unit = {},
    performancePeriod: PerformanceTimePeriod = PerformanceTimePeriod.M3,
    performanceChartMode: PerformanceChartMode = PerformanceChartMode.AREA_CUMULATIVE,
    onSelectPerformancePeriod: (PerformanceTimePeriod) -> Unit = {},
    onSelectPerformanceChartMode: (PerformanceChartMode) -> Unit = {},
    onReorderWatchlist: ((List<WatchlistItem>) -> Unit)? = null,
    onRemoveWatchlist: ((ResolvedAsset) -> Unit)? = null,
    cloudAccount: CloudAccountInfo? = null,
    onGoogleSignInClick: (() -> Unit)? = null,
    onGoogleSignInSuccess: () -> Unit = {},
    onGoogleSignInError: (String) -> Unit = {},
    onSignOutCloud: () -> Unit = {},
    onRetryCloudSync: () -> Unit = {},
    journalEntries: List<com.example.data.TradingJournalEntry> = emptyList(),
    journalAnalytics: com.example.domain.TradingJournalAnalyticsReport = com.example.domain.TradingJournalAnalyticsEngine.evaluate(emptyList()),
    onAddJournalEntry: ((ResolvedAsset, String, Double, Double?, Double, String, String?, com.example.domain.TradePsychologyTag, String, Int) -> Unit)? = null,
    onCloseJournalEntry: ((com.example.data.TradingJournalEntry, Double, String, com.example.domain.TradePsychologyTag) -> Unit)? = null,
    onDeleteJournalEntry: ((String) -> Unit)? = null,
    hasMoreJournalEntries: Boolean = false,
    isLoadingMoreJournal: Boolean = false,
    onLoadMoreJournalEntries: (() -> Unit)? = null,
    psychologyProfile: com.example.domain.UserPsychologyProfile = com.example.domain.UserPsychologyProfile(),
    psychologyAnswers: Map<String, String> = emptyMap(),
    pricePredictions: List<com.example.domain.PricePredictionRecord> = emptyList(),
    onSelectQuizAnswer: (String, String) -> Unit = { _, _ -> },
    onResetQuiz: () -> Unit = {},
    onSubmitPrediction: (ResolvedAsset, Double, com.example.domain.PredictionDirection, Int, String, String) -> Unit = { _, _, _, _, _, _ -> },
    onRefreshPredictionEvaluations: () -> Unit = {},
    onDeletePrediction: (String) -> Unit = {},
    requestedTab: Int? = null,
    onRequestedTabConsumed: () -> Unit = {},
    goldSummary: com.example.domain.GoldPortfolioSummary = com.example.domain.GoldPortfolioEngine.emptySummary(usdToIdrRate),
    onUpsertGoldHolding: (Long, com.example.domain.GoldProductCategory, String, Double, Double, String?, String) -> Unit = { _, _, _, _, _, _, _ -> },
    onDeleteGoldHolding: (Long) -> Unit = {},
    onRefreshAntamPrices: () -> Unit = {},
    onSetManualAntamOverride: (Double?, Double?) -> Unit = { _, _ -> },
    selectedSubTab: Int? = null,
    onSelectSubTab: ((Int) -> Unit)? = null,
    cloudSyncError: String? = null
) {
    val isId = language == AppLanguage.ID
    val haptics = rememberTactileHaptics()
    val tpColors = TradePulseTheme.colors
    val listState = rememberLazyListState()
    var scrollAccumulator by remember { mutableFloatStateOf(0f) }
    val isAtListTop by remember(listState) {
        derivedStateOf {
            listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset <= 18
        }
    }
    LaunchedEffect(isAtListTop) {
        if (isAtListTop) {
            onScrollChromeVisibilityChange?.invoke(true)
            scrollAccumulator = 0f
        }
    }
    val navScrollConnection = remember(listState, onScrollChromeVisibilityChange) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val dy = available.y
                if (kotlin.math.abs(dy) > 0.5f) {
                    if ((dy < 0f && scrollAccumulator > 0f) || (dy > 0f && scrollAccumulator < 0f)) {
                        scrollAccumulator = 0f
                    }
                    scrollAccumulator += dy
                    if (scrollAccumulator < -16f &&
                        (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 30)
                    ) {
                        onScrollChromeVisibilityChange?.invoke(false)
                        scrollAccumulator = 0f
                    } else if (scrollAccumulator > 14f) {
                        onScrollChromeVisibilityChange?.invoke(true)
                        scrollAccumulator = 0f
                    }
                }
                return Offset.Zero
            }
        }
    }
    var showAddDialog by remember { mutableStateOf(false) }
    var showRegisteredHoldingsSheet by remember { mutableStateOf(false) }
    var showPortfolioGuide by remember { mutableStateOf(false) }
    var showExportReportSheet by remember { mutableStateOf(false) }
    var editingHolding by remember { mutableStateOf<PortfolioHolding?>(null) }
    var quickAddHoldingAsset by remember { mutableStateOf<ResolvedAsset?>(null) }
    var internalPortfolioTab by remember { androidx.compose.runtime.mutableIntStateOf((selectedSubTab ?: 0).coerceIn(0, 5)) }
    val selectedPortfolioTab = (selectedSubTab ?: internalPortfolioTab).coerceIn(0, 5)
    val setPortfolioTab: (Int) -> Unit = { nextTab ->
        val clamped = nextTab.coerceIn(0, 5)
        internalPortfolioTab = clamped
        onSelectSubTab?.invoke(clamped)
    }
    LaunchedEffect(selectedSubTab) {
        if (selectedSubTab != null) {
            internalPortfolioTab = selectedSubTab.coerceIn(0, 5)
        }
    }
    LaunchedEffect(requestedTab) {
        if (requestedTab != null) {
            setPortfolioTab(requestedTab)
            onRequestedTabConsumed()
        }
    }
    LaunchedEffect(selectedPortfolioTab) {
        if (selectedPortfolioTab == 5) {
            onRefreshAntamPrices()
        }
    }
    var showAddJournalDialog by remember { mutableStateOf(false) }
    var closingJournalEntry by remember { mutableStateOf<com.example.data.TradingJournalEntry?>(null) }

    PullToRefreshHapticEffect(isRefreshing = isRefreshing, haptics = haptics)

    val holdings = (holdingsState as? PortfolioListUiState.Success)?.data.orEmpty()
    val watchlist = (watchlistState as? PortfolioListUiState.Success)?.data.orEmpty()
    val rebalancePlan = remember(holdings, snapshots, rebalanceTargets, usdToIdrRate, headlines, language) {
        PortfolioRebalancingEngine.buildRebalancePlan(
            holdings = holdings,
            snapshots = snapshots,
            customTargets = rebalanceTargets,
            usdToIdrRate = usdToIdrRate,
            headlines = headlines,
            language = language
        )
    }
    val quantRiskReport by produceState<com.example.domain.AdvancedPortfolioOptimizationReport?>(
        initialValue = null,
        key1 = holdings,
        key2 = snapshots.size,
        key3 = usdToIdrRate
    ) {
        value = if (holdings.isNotEmpty()) {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                com.example.domain.AdvancedPortfolioOptimizerEngine.analyzePortfolio(
                    holdings = holdings,
                    snapshots = snapshots,
                    usdToIdrRate = usdToIdrRate
                )
            }
        } else null
    }

    LaunchedEffect(rebalancePlan, usdToIdrRate) {
        if (rebalancePlan.recommendations.isNotEmpty()) {
            com.example.domain.AutonomousLearningBrainEngine.latestPortfolioPlan = rebalancePlan
        }
        if (usdToIdrRate > 1_000.0) {
            com.example.domain.AutonomousLearningBrainEngine.latestUsdIdrRate = usdToIdrRate
        }
    }

    LaunchedEffect(holdings, watchlist) {
        val requiredAssets = (holdings.map { it.toResolvedAsset() } + watchlist.map { it.toResolvedAsset() })
            .distinctBy { it.tvSymbol }
        if (requiredAssets.isNotEmpty()) {
            onEnsureAssetsLoaded(requiredAssets)
        }
    }

    // Compute real-time portfolio valuation strictly in selected display currency (including Multi-Platform Digital & Physical Gold holdings)
    var totalValueUsd = 0.0
    var totalCostUsd = 0.0
    holdings.forEach { h ->
        val isIdx = h.category == AssetCategory.IDX_STOCK.name
        val liveNative = snapshots[h.tvSymbol]?.lastPrice ?: h.averagePrice
        val factorToUsd = if (isIdx && usdToIdrRate > 0.0) 1.0 / usdToIdrRate else 1.0
        totalValueUsd += liveNative * h.quantity * factorToUsd
        totalCostUsd += h.averagePrice * h.quantity * factorToUsd
    }
    if (goldSummary.totalCurrentValueIdr > 0.0 && usdToIdrRate > 0.0) {
        totalValueUsd += goldSummary.totalCurrentValueIdr / usdToIdrRate
        totalCostUsd += goldSummary.totalCostBasisIdr / usdToIdrRate
    }
    val totalPnlUsd = totalValueUsd - totalCostUsd
    val totalPnlPct = if (totalCostUsd > 0.0) (totalPnlUsd / totalCostUsd) * 100.0 else 0.0
    val isProfit = totalPnlUsd >= 0.0

    fun formatMoney(usdVal: Double): String {
        return if (currency == DisplayCurrency.IDR) {
            PriceFormatter.formatIdr(usdVal * usdToIdrRate, compact = false)
        } else {
            PriceFormatter.formatUsd(usdVal)
        }
    }

    val adaptive = TradePulseTheme.adaptive
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        val isLandscape = adaptive.isWideLandscape || maxWidth >= 600.dp
        val isCompactLandscape = maxWidth > maxHeight && minOf(maxWidth, maxHeight) < 600.dp
        val isExtraWideTablet = maxWidth >= 820.dp

        IosPullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = {
                haptics.refreshTrigger()
                onRefresh()
            },
            modifier = Modifier.fillMaxSize()
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .nestedScroll(navScrollConnection)
                    .testTag("portfolio_scroll_list"),
                contentPadding = PaddingValues(
                    start = maxOf(adaptive.horizontalPaddingDp.dp, sideRailClearanceDp),
                    end = adaptive.horizontalPaddingDp.dp,
                    top = 14.dp,
                    bottom = if (isCompactLandscape) 86.dp else 104.dp
                ),
                verticalArrangement = Arrangement.spacedBy(adaptive.sectionSpacingDp.dp)
            ) {
            // Apple HIG Large Title Header (strictly aligned with CalculatorScreen)
            item(key = "portfolio_ios_title") {
                val totalAssetsWithGoldCount = holdings.size + goldSummary.positions.size
                val headerSubtitle = when (selectedPortfolioTab) {
                    0 -> if (isId) "$totalAssetsWithGoldCount posisi aktif • ${watchlist.size} pantauan" else "$totalAssetsWithGoldCount active holdings • ${watchlist.size} watched"
                    1 -> if (isId) "Pantauan Live & Peta Sektor" else "Live Watchlist & Sector Heatmap"
                    2 -> if (isId) "Alokasi AI & Optimasi Kuantitatif" else "AI Allocation & Quant Optimization"
                    3 -> if (isId) "Catatan Eksekusi & Evaluasi P&L" else "Execution Logbook & P&L Review"
                    4 -> if (isId) "Profil Kognitif & Prediksi Live" else "Cognitive Mindset & Live Calls"
                    else -> if (isId) "Emas Digital & Fisik Multi-Platform" else "Multi-Platform Digital & Physical Gold"
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 2.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = if (isId) "Portofolio" else "Portfolio",
                            style = MaterialTheme.typography.displaySmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = tpColors.textPrimary
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = headerSubtitle,
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = tpColors.textMuted,
                                fontWeight = FontWeight.Medium
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(Modifier.width(8.dp))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LiquidGlassChromeSurface(
                            shape = CircleShape,
                            cornerRadius = 50.dp,
                            elevation = 5.dp
                        ) {
                            Text(
                                text = currency.code,
                                style = TabularMonoTextStyle.copy(
                                    fontSize = adaptive.constrainedBadgeSp(11.5f).sp,
                                    fontWeight = FontWeight.Bold,
                                    color = tpColors.blueAccent
                                ),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                            )
                        }

                        LiquidGlassChromeSurface(
                            shape = CircleShape,
                            cornerRadius = 50.dp,
                            elevation = 5.dp,
                            onClick = {
                                haptics.selectionTick()
                                showExportReportSheet = true
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("portfolio_export_report_button")
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Download,
                                    contentDescription = if (isId) "Ekspor laporan CSV atau PDF" else "Export CSV or PDF report",
                                    tint = tpColors.blueAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        LiquidGlassChromeSurface(
                            shape = CircleShape,
                            cornerRadius = 50.dp,
                            elevation = 5.dp,
                            tintColor = if (showPortfolioGuide) tpColors.blueAccent else null,
                            onClick = {
                                haptics.selectionTick()
                                showPortfolioGuide = !showPortfolioGuide
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("portfolio_guide_toggle")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.HelpOutline,
                                    contentDescription = if (isId) "Buka atau tutup panduan portofolio" else "Toggle portfolio guide",
                                    tint = tpColors.blueAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = if (isId) "Cara Pakai" else "Guide",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = adaptive.constrainedBadgeSp(12f).sp,
                                        fontWeight = FontWeight.Bold,
                                        color = tpColors.blueOnSoft
                                    )
                                )
                                Icon(
                                    imageVector = if (showPortfolioGuide) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = null,
                                    tint = tpColors.blueAccent,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Collapsible iOS Quick Guide Card (strictly mirrors CalculatorScreen calc_quick_guide)
            item(key = "portfolio_quick_guide") {
                AnimatedVisibility(visible = showPortfolioGuide) {
                    Ios3DCard(
                        cornerRadius = ConcentricTokens.HeroRadius,
                        elevation = 8.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("portfolio_usage_guide_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(tpColors.blueSoft),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        tint = tpColors.blueAccent,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                                Text(
                                    text = when (selectedPortfolioTab) {
                                        0 -> if (isId) "Panduan Portofolio & Kurva Aset" else "Portfolio & Growth Curve Guide"
                                        1 -> if (isId) "Panduan Daftar Pantauan & Heatmap" else "Watchlist & Heatmap Guide"
                                        2 -> if (isId) "Panduan Alokasi AI & Risiko VaR" else "AI Allocation & VaR Risk Guide"
                                        3 -> if (isId) "Panduan Jurnal Eksekusi Trading" else "Trading Execution Journal Guide"
                                        4 -> if (isId) "Panduan Psikologi & Prediksi Live" else "Mindset & Live Prediction Guide"
                                        else -> if (isId) "Panduan Emas Digital & Fisik" else "Digital & Physical Gold Guide"
                                    },
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = adaptive.constrainedBadgeSp(14f).sp,
                                        color = tpColors.textPrimary
                                    ),
                                    modifier = Modifier.weight(1f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("portfolio_guide_close")
                                        .clip(CircleShape)
                                        .background(tpColors.subtleSurface)
                                        .clickable {
                                            haptics.tap()
                                            showPortfolioGuide = false
                                        }
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = if (isId) "Sembunyikan panduan" else "Hide guide",
                                            tint = tpColors.textMuted,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = if (isId) "Tutup" else "Hide",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = tpColors.textMuted
                                            )
                                        )
                                    }
                                }
                            }

                            val guideSteps = when (selectedPortfolioTab) {
                                0 -> if (isId) listOf(
                                    "1. Ketuk 'Tambah Aset' di kartu biru untuk mencatat saham AS, IDX, ETF, atau kripto lengkap dengan modal beli.",
                                    "2. Geser tab Kurva Pertumbuhan & Performa P&L untuk memantau perkembangan nilai aset secara real-time.",
                                    "3. Ketuk baris aset mana pun untuk membuka grafik Candlestick, sinyal Swarm, dan rencana Entry/TP/SL."
                                ) else listOf(
                                    "1. Tap 'Add Asset' on the blue hero card to record US/IDX stocks, ETFs, or crypto with cost basis.",
                                    "2. Switch between Growth Curve & Performance P&L cards to inspect real-time portfolio trajectory.",
                                    "3. Tap any holding row to open its Candlestick chart, Swarm consensus, and Entry/TP/SL plan."
                                )
                                1 -> if (isId) listOf(
                                    "1. Geser kartu Watchlist untuk melihat sparkline harga live dan perubahan harian aset pantauan Anda.",
                                    "2. Warna hijau/merah pada Heatmap memudahkan pemindaian cepat sektor terkuat dan terlemah hari ini."
                                ) else listOf(
                                    "1. Swipe Watchlist cards to check live sparklines and daily changes across tracked tickers.",
                                    "2. Green/red Heatmap tiles highlight today's strongest and weakest sector movers at a glance."
                                )
                                2 -> if (isId) listOf(
                                    "1. Atur bobot target atau terapkan hasil optimasi Black-Litterman & Risk Parity dalam satu ketukan.",
                                    "2. Cek metrik Monte Carlo VaR 95%/99% dan korelasi antar aset untuk menjaga risiko drawdown."
                                ) else listOf(
                                    "1. Set custom target weights or apply Black-Litterman & Risk Parity weights in one tap.",
                                    "2. Review Monte Carlo VaR 95%/99% and pairwise correlation to control drawdown exposure."
                                )
                                3 -> if (isId) listOf(
                                    "1. Ketuk 'Catat' untuk merekam transaksi masuk beserta emosi psikologis saat eksekusi.",
                                    "2. Tandai posisi keluar (✓) untuk menghitung Win Rate, Profit Factor, dan sinkronisasi ke tab Psikologi."
                                ) else listOf(
                                    "1. Tap 'Log' to record an entry with live price, app signal alignment, and mindset state.",
                                    "2. Close open positions (✓) to calculate Win Rate, Profit Factor, and sync to Mindset."
                                )
                                4 -> if (isId) listOf(
                                    "1. Lengkapi kuis pola pikir singkat untuk mengidentifikasi bias kognitif (FOMO, overtrading, loss aversion).",
                                    "2. Uji kalibrasi insting Anda lewat Prediksi Live yang dievaluasi otomatis terhadap harga pasar nyata."
                                ) else listOf(
                                    "1. Complete the short mindset quiz to surface active biases (FOMO, overtrading, loss aversion).",
                                    "2. Benchmark your market intuition with Live Calls evaluated against real market moves."
                                )
                                else -> if (isId) listOf(
                                    "1. Catat saldo Emas Digital (Pegadaian, Pluang, Treasury, dll.) dan Emas Fisik (Antam, Galeri 24, UBS).",
                                    "2. Pantau estimasi nilai pasar sekaligus nilai cair bersih buyback secara otomatis dalam Rupiah."
                                ) else listOf(
                                    "1. Log Digital Gold (Pegadaian, Pluang, Treasury, etc.) and Physical Gold (Antam, Galeri 24, UBS).",
                                    "2. Track both live retail market value and net buyback liquidation value automatically in IDR."
                                )
                            }

                            guideSteps.forEach { step ->
                                Text(
                                    text = step,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontSize = adaptive.constrainedBadgeSp(11.5f).sp,
                                        lineHeight = 16.5.sp,
                                        color = tpColors.textSecondary
                                    )
                                )
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(
                                    (if (isId) "+ Tambah Aset" else "+ Add Asset") to {
                                        showPortfolioGuide = false
                                        showAddDialog = true
                                    },
                                    (if (isId) "Kelola Aset (${holdings.size})" else "Manage Assets (${holdings.size})") to {
                                        showPortfolioGuide = false
                                        showRegisteredHoldingsSheet = true
                                    },
                                    (if (isId) "Buka Studio Emas" else "Open Gold Studio") to {
                                        showPortfolioGuide = false
                                        setPortfolioTab(5)
                                    }
                                ).forEach { (label, action) ->
                                    Ios3DSubTile(
                                        cornerRadius = 10.dp,
                                        onClick = {
                                            haptics.selectionTick()
                                            action()
                                        }
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = adaptive.constrainedBadgeSp(10.5f).sp,
                                                fontWeight = FontWeight.Bold,
                                                color = tpColors.blueAccent
                                            ),
                                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Spatial Z2 Wealth Hero Card (Apple System Blue Liquid Glass Hero)
            item(key = "portfolio_hero_and_chart") {
                val heroRadius = ConcentricTokens.HeroRadius
                val heroShape = RoundedCornerShape(heroRadius)
                val innerWellShape = RoundedCornerShape(ConcentricTokens.innerCorner(heroRadius, 12.dp))
                val isHoldingsLoading = holdingsState is PortfolioListUiState.Loading
                val totalPositionsIncludingGold = holdings.size + goldSummary.positions.size

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .iosHeroScrollParallax(listState)
                        .ios3DHeroBevel(
                            shape = heroShape,
                            cornerRadius = heroRadius,
                            elevation = 13.dp,
                            spotColor = if (isProfit) AppleGreen.copy(alpha = 0.28f) else AppleSystemBlue.copy(alpha = 0.28f),
                            isDark = tpColors.isDark
                        )
                        .clip(heroShape)
                        .background(
                            Brush.linearGradient(
                                colors = if (tpColors.isDark) {
                                    listOf(Color(0xFF0A58CA), Color(0xFF0047B3), Color(0xFF00358C))
                                } else {
                                    listOf(Color(0xFF007AFF), Color(0xFF0058D6), Color(0xFF0040A8))
                                }
                            )
                        )
                ) {
                    val heroInk = Color.White
                    val heroInkSubtle = Color.White.copy(alpha = 0.86f)
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.radialGradient(
                                    colorStops = arrayOf(
                                        0.0f to Color.White.copy(alpha = 0.24f),
                                        0.58f to Color.White.copy(alpha = 0.06f),
                                        1.0f to Color.Transparent
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(13.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.22f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AccountBalanceWallet,
                                        contentDescription = null,
                                        tint = heroInk,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = if (isId) "Total Nilai Portofolio" else "Total Portfolio Value",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontSize = 13.5.sp,
                                        color = heroInkSubtle,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Spacer(Modifier.width(8.dp))

                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            totalCostUsd <= 0.0 -> Color.White.copy(alpha = 0.22f)
                                            isProfit -> Color(0xFF28B84E)
                                            else -> Color(0xFFFFD8D6)
                                        }
                                    )
                                    .padding(horizontal = 11.dp, vertical = 5.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = PriceFormatter.formatPercent(totalPnlPct),
                                    style = TabularMonoTextStyle.copy(
                                        fontSize = adaptive.constrainedBadgeSp(11.5f).sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = when {
                                            totalCostUsd <= 0.0 -> heroInk
                                            isProfit -> Color.White
                                            else -> Color(0xFF9E1414)
                                        }
                                    ),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }

                        if (isHoldingsLoading && holdings.isEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                AppleSkeletonBlock(
                                    modifier = Modifier
                                        .fillMaxWidth(0.62f)
                                        .height(34.dp),
                                    cornerRadius = 12.dp
                                )
                                AppleSkeletonBlock(
                                    modifier = Modifier
                                        .fillMaxWidth(0.45f)
                                        .height(16.dp),
                                    cornerRadius = 8.dp
                                )
                            }
                        } else {
                            com.example.ui.components.AutoFitSingleLineText(
                                text = formatMoney(totalValueUsd),
                                style = TabularMonoTextStyle.copy(
                                    fontSize = 30.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = (-0.6).sp,
                                    color = heroInk
                                ),
                                minFontSize = 18.sp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("portfolio_hero_total_value"),
                                screenId = "portfolio_hero",
                                nodeId = "portfolio_total_value"
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 60.dp)
                                    .clip(innerWellShape)
                                    .background(Color.White.copy(alpha = 0.16f))
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (isId) "Total Modal" else "Cost Basis",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = heroInkSubtle,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 10.5.sp
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                com.example.ui.components.AutoFitSingleLineText(
                                    text = formatMoney(totalCostUsd),
                                    style = TabularMonoTextStyle.copy(
                                        fontSize = adaptive.constrainedBadgeSp(13.5f).sp,
                                        fontWeight = FontWeight.Bold,
                                        color = heroInk
                                    ),
                                    minFontSize = 10.sp,
                                    modifier = Modifier.fillMaxWidth(),
                                    screenId = "portfolio_hero",
                                    nodeId = "portfolio_cost_basis"
                                )
                            }

                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 60.dp)
                                    .clip(innerWellShape)
                                    .background(Color.White.copy(alpha = 0.18f))
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (isId) "Keuntungan / P&L" else "Net P&L",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = heroInkSubtle,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 10.5.sp
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                com.example.ui.components.AutoFitSingleLineText(
                                    text = "${if (isProfit) "+" else ""}${formatMoney(totalPnlUsd)}",
                                    style = TabularMonoTextStyle.copy(
                                        fontSize = adaptive.constrainedBadgeSp(13.5f).sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isProfit) Color(0xFF7CF29C) else Color(0xFFFFC1BC)
                                    ),
                                    minFontSize = 10.sp,
                                    modifier = Modifier.fillMaxWidth(),
                                    screenId = "portfolio_hero",
                                    nodeId = "portfolio_net_pnl"
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.16f))
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isId) {
                                    "Cakupan: $totalPositionsIncludingGold Aset • ${watchlist.size} Pantau"
                                } else {
                                    "Coverage: $totalPositionsIncludingGold Held • ${watchlist.size} Watch"
                                },
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = heroInk,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = adaptive.constrainedBadgeSp(11.5f).sp
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "ROI ${PriceFormatter.formatPercent(totalPnlPct)}",
                                style = TabularMonoTextStyle.copy(
                                    fontSize = adaptive.constrainedBadgeSp(11.5f).sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = heroInk
                                ),
                                maxLines = 1,
                                softWrap = false
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("add_holding_button")
                                    .clip(CircleShape)
                                    .background(Color.White)
                                    .clickable {
                                        haptics.tap()
                                        showAddDialog = true
                                    }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = null,
                                        tint = Color(0xFF006BC4),
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        text = if (isId) "Tambah Aset" else "Add Asset",
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontSize = adaptive.constrainedBadgeSp(12.5f).sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF006BC4)
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("view_registered_holdings_button")
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.24f))
                                    .clickable {
                                        haptics.tap()
                                        showRegisteredHoldingsSheet = true
                                    }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.FormatListBulleted,
                                        contentDescription = null,
                                        tint = heroInk,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        text = if (isId) "Aset (${holdings.size})" else "My Assets (${holdings.size})",
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontSize = adaptive.constrainedBadgeSp(12.5f).sp,
                                            fontWeight = FontWeight.Bold,
                                            color = heroInk
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("portfolio_hero_export_button")
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.16f))
                                .clickable {
                                    haptics.tap()
                                    showExportReportSheet = true
                                }
                                .padding(horizontal = 16.dp, vertical = 11.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Description,
                                    contentDescription = null,
                                    tint = heroInk,
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(Modifier.width(7.dp))
                                Text(
                                    text = if (isId) "Ekspor Laporan (CSV / PDF)" else "Export Report (CSV / PDF)",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontSize = adaptive.constrainedBadgeSp(12.5f).sp,
                                        fontWeight = FontWeight.Bold,
                                        color = heroInk
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            val cloudErrorMessage = (holdingsState as? PortfolioListUiState.Error)?.message
                ?: (watchlistState as? PortfolioListUiState.Error)?.message
                ?: cloudSyncError
            if (cloudErrorMessage != null) {
                item(key = "portfolio_firestore_error") {
                    Surface(
                        shape = RoundedCornerShape(ConcentricTokens.CardRadius),
                        color = tpColors.redSoft,
                        border = BorderStroke(1.dp, tpColors.redAccent.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("portfolio_firestore_error_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = if (isId) "Kesalahan sinkronisasi cloud" else "Cloud sync error",
                                tint = tpColors.redText,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = cloudErrorMessage,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = tpColors.redText,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                modifier = Modifier.weight(1f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            TextButton(
                                onClick = {
                                    haptics.tap()
                                    onRetryCloudSync()
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("portfolio_retry_sync_button")
                            ) {
                                Text(
                                    text = if (isId) "Coba Lagi" else "Retry Sync",
                                    color = tpColors.redText,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            if (actionMessage != null) {
                item(key = "action_banner") {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = tpColors.blueSoft,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onClearActionMessage() }
                    ) {
                        Text(
                            text = actionMessage,
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = tpColors.blueOnSoft,
                                fontWeight = FontWeight.SemiBold
                            ),
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }

            // Apple HIG 2026 Detached Floating Liquid Glass Capsules (6 individually separated glass pills)
            // Uses 2 airy rows x 3 capsules on phones and 1 row x 6 on landscape so each tab floats distinctly without fusing together.
            item(key = "portfolio_segmented_tabs") {
                val tabSpecs = listOf(
                    (if (isId) "Kurva" else "Growth") to Icons.AutoMirrored.Rounded.ShowChart,
                    (if (isId) "Pantau" else "Watch") to Icons.Rounded.Visibility,
                    (if (isId) "Kuant" else "Quant") to Icons.Rounded.Balance,
                    (if (isId) "Jurnal" else "Journal") to Icons.AutoMirrored.Rounded.MenuBook,
                    (if (isId) "Psikologi" else "Mindset") to Icons.Rounded.Psychology,
                    (if (isId) "Emas" else "Gold") to Icons.Rounded.Savings
                )

                val renderDetachedGlassTab: @Composable androidx.compose.foundation.layout.RowScope.(Int, String, androidx.compose.ui.graphics.vector.ImageVector) -> Unit = { index, title, icon ->
                    val isSelected = selectedPortfolioTab == index
                    LiquidGlassChromeSurface(
                        shape = CircleShape,
                        cornerRadius = 50.dp,
                        elevation = if (isSelected) 8.dp else 4.dp,
                        tintColor = if (isSelected) tpColors.blueAccent else null,
                        contentAlignment = Alignment.Center,
                        onClick = {
                            if (!isSelected) {
                                haptics.selectionTick()
                                setPortfolioTab(index)
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 44.dp)
                            .testTag("portfolio_compartment_tab_$index")
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 44.dp)
                                .then(
                                    if (isSelected) {
                                        Modifier.background(
                                            Brush.horizontalGradient(
                                                if (tpColors.isDark) listOf(Color(0xFF0A84FF), Color(0xFF0058CC))
                                                else listOf(Color(0xFF007AFF), Color(0xFF0055D4))
                                            ),
                                            CircleShape
                                        )
                                    } else {
                                        Modifier
                                    }
                                )
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = if (isSelected) Color.White else tpColors.blueAccent,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontSize = adaptive.constrainedBadgeSp(11.5f).sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                        color = if (isSelected) Color.White else tpColors.textPrimary
                                    ),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                if (isLandscape) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        tabSpecs.forEachIndexed { index, (title, icon) ->
                            renderDetachedGlassTab(index, title, icon)
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        listOf(0..2, 3..5).forEach { range ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                range.forEach { index ->
                                    val (title, icon) = tabSpecs[index]
                                    renderDetachedGlassTab(index, title, icon)
                                }
                            }
                        }
                    }
                }
            }

            // Compartment 0: Growth & Performance Card-Stack + Multi-Platform Gold Banner + 2-Column Holdings Bento Grid
            if (selectedPortfolioTab == 0) {
                item(key = "portfolio_gold_compact_banner") {
                    com.example.ui.components.GoldPortfolioCompactBannerCard(
                        summary = goldSummary,
                        language = language,
                        onOpenGoldTab = {
                            haptics.selectionTick()
                            setPortfolioTab(5)
                        },
                        onQuickAddGold = {
                            haptics.selectionTick()
                            setPortfolioTab(5)
                        }
                    )
                }
                item(key = "portfolio_horizontal_charts") {
                    if (isLandscape) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            PortfolioGrowthChartCard(
                                holdings = holdings,
                                snapshots = snapshots,
                                currency = currency,
                                usdToIdrRate = usdToIdrRate,
                                language = language,
                                selectedRange = portfolioChartRange,
                                onSelectRange = onSelectPortfolioChartRange,
                                modifier = Modifier.weight(1f)
                            )
                            PortfolioPerformanceSummaryCard(
                                holdings = holdings,
                                snapshots = snapshots,
                                currency = currency,
                                usdToIdrRate = usdToIdrRate,
                                language = language,
                                selectedPeriod = performancePeriod,
                                chartMode = performanceChartMode,
                                onSelectPeriod = onSelectPerformancePeriod,
                                onSelectChartMode = onSelectPerformanceChartMode,
                                onSelectAsset = onSelectAsset,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    } else {
                        val pagerState = rememberPagerState(initialPage = 0, pageCount = { 2 })
                        val chartScope = rememberCoroutineScope()

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            // Detached 3D Liquid Glass Chart Switcher Capsules (Kurva Pertumbuhan | Performa & P&L)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val tabs = listOf(
                                    if (isId) "Kurva Pertumbuhan" else "Growth Curve",
                                    if (isId) "Performa & P&L" else "Performance & P&L"
                                )
                                val activeBlueBrush = Brush.verticalGradient(
                                    colors = listOf(
                                        lerp(tpColors.blueAccent, Color.White, 0.22f),
                                        tpColors.blueAccent,
                                        lerp(tpColors.blueAccent, Color.Black, 0.12f)
                                    )
                                )
                                tabs.forEachIndexed { idx, label ->
                                    val selected = pagerState.currentPage == idx
                                    LiquidGlassChromeSurface(
                                        shape = CircleShape,
                                        cornerRadius = 50.dp,
                                        elevation = if (selected) 7.dp else 4.dp,
                                        tintColor = if (selected) tpColors.blueAccent else null,
                                        contentAlignment = Alignment.Center,
                                        onClick = {
                                            if (!selected) {
                                                haptics.selectionTick()
                                                chartScope.launch { pagerState.animateScrollToPage(idx) }
                                            }
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("portfolio_chart_tab_$idx")
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .defaultMinSize(minHeight = 48.dp)
                                                .then(
                                                    if (selected) Modifier.background(activeBlueBrush)
                                                    else Modifier
                                                )
                                                .padding(horizontal = 10.dp, vertical = 10.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.labelLarge.copy(
                                                    fontSize = adaptive.constrainedBadgeSp(12f).sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (selected) Color.White else tpColors.textSecondary
                                                ),
                                                textAlign = TextAlign.Center,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }

                            HorizontalPager(
                                state = pagerState,
                                pageSpacing = 12.dp,
                                beyondViewportPageCount = 1,
                                verticalAlignment = Alignment.Top,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("portfolio_charts_pager")
                            ) { page ->
                                if (page == 0) {
                                    PortfolioGrowthChartCard(
                                        holdings = holdings,
                                        snapshots = snapshots,
                                        currency = currency,
                                        usdToIdrRate = usdToIdrRate,
                                        language = language,
                                        selectedRange = portfolioChartRange,
                                        onSelectRange = onSelectPortfolioChartRange,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                } else {
                                    PortfolioPerformanceSummaryCard(
                                        holdings = holdings,
                                        snapshots = snapshots,
                                        currency = currency,
                                        usdToIdrRate = usdToIdrRate,
                                        language = language,
                                        selectedPeriod = performancePeriod,
                                        chartMode = performanceChartMode,
                                        onSelectPeriod = onSelectPerformancePeriod,
                                        onSelectChartMode = onSelectPerformanceChartMode,
                                        onSelectAsset = onSelectAsset,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }

                            // Apple Page Indicator Pills
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                repeat(2) { idx ->
                                    val active = pagerState.currentPage == idx
                                    Box(
                                        modifier = Modifier
                                            .padding(horizontal = 3.dp)
                                            .height(6.dp)
                                            .width(if (active) 20.dp else 6.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (active) tpColors.blueAccent
                                                else tpColors.textSubtle.copy(alpha = 0.35f)
                                            )
                                    )
                                }
                            }
                        }
                    }
                }

                // Apple Stocks Inset Grouped Holdings Card (or Clean iOS Empty State when empty)
                if (holdings.isNotEmpty()) {
                    item(key = "portfolio_holdings_bento_grid") {
                        Ios3DCard(
                            modifier = Modifier.fillMaxWidth(),
                            cornerRadius = ConcentricTokens.HeroRadius,
                            elevation = 9.dp,
                            accentGlowColor = tpColors.blueAccent,
                            borderAccentColor = tpColors.blueAccent.copy(alpha = 0.32f)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = if (isId) "Daftar Kepemilikan" else "Portfolio Holdings",
                                            style = MaterialTheme.typography.titleMedium.copy(
                                                fontWeight = FontWeight.Bold,
                                                color = tpColors.textPrimary
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (isId) {
                                                "${holdings.size} aset terdaftar • ketuk untuk grafik & sinyal"
                                            } else {
                                                "${holdings.size} active holdings • tap for chart & signal"
                                            },
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                color = tpColors.textMuted
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Surface(
                                        shape = CircleShape,
                                        color = tpColors.blueAccent.copy(alpha = if (tpColors.isDark) 0.20f else 0.11f),
                                        border = BorderStroke(
                                            1.dp,
                                            tpColors.blueAccent.copy(alpha = if (tpColors.isDark) 0.45f else 0.28f)
                                        ),
                                        modifier = Modifier
                                            .heightIn(min = 40.dp)
                                            .minimumInteractiveComponentSize()
                                            .clip(CircleShape)
                                            .clickable {
                                                haptics.tap()
                                                showRegisteredHoldingsSheet = true
                                            }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Tune,
                                                contentDescription = null,
                                                tint = tpColors.blueOnSoft,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Text(
                                                text = if (isId) "Kelola (${holdings.size})" else "Manage (${holdings.size})",
                                                style = MaterialTheme.typography.labelMedium.copy(
                                                    fontWeight = FontWeight.Bold,
                                                    color = tpColors.blueOnSoft
                                                ),
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }

                                if (isExtraWideTablet) {
                                    val rows = holdings.chunked(2)
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        rows.forEach { rowHoldings ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                rowHoldings.forEach { holding ->
                                                    val resolved = holding.toResolvedAsset()
                                                    val snap = snapshots[holding.tvSymbol]
                                                    val isIdx = holding.category == AssetCategory.IDX_STOCK.name
                                                    val isGold = holding.symbol == "XAUUSD"
                                                    val livePrice = snap?.lastPrice?.takeIf { it.isFinite() && it > 0.0 } ?: holding.averagePrice
                                                    val totalValueNative = livePrice * holding.quantity
                                                    val totalCostNative = holding.averagePrice * holding.quantity
                                                    val pnlNative = totalValueNative - totalCostNative
                                                    val pnlPct = if (totalCostNative > 0.0) (pnlNative / totalCostNative) * 100.0 else 0.0
                                                    val posUp = pnlNative >= 0.0
                                                    val factorToUsd = if (isIdx && usdToIdrRate > 0.0) 1.0 / usdToIdrRate else 1.0
                                                    val holdingValueUsd = totalValueNative * factorToUsd

                                                    Ios3DSubTile(
                                                        modifier = Modifier.weight(1f),
                                                        cornerRadius = ConcentricTokens.TileRadius,
                                                        onClick = {
                                                            haptics.tap()
                                                            onSelectAsset(resolved)
                                                        }
                                                    ) {
                                                        Row(
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .padding(horizontal = 14.dp, vertical = 12.dp),
                                                            horizontalArrangement = Arrangement.SpaceBetween,
                                                            verticalAlignment = Alignment.CenterVertically
                                                        ) {
                                                            Row(
                                                                verticalAlignment = Alignment.CenterVertically,
                                                                modifier = Modifier.weight(1f)
                                                            ) {
                                                                AssetLogoAvatar(asset = resolved, size = 40.dp)
                                                                Spacer(Modifier.width(10.dp))
                                                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                                    Text(
                                                                        text = if (isGold) "XAU/USD" else holding.symbol,
                                                                        style = MaterialTheme.typography.titleSmall.copy(
                                                                            fontWeight = FontWeight.Bold,
                                                                            color = tpColors.textPrimary
                                                                        ),
                                                                        maxLines = 1,
                                                                        overflow = TextOverflow.Ellipsis
                                                                    )
                                                                    Text(
                                                                        text = "${PortfolioHoldingMathEngine.formatUnitQuantity(holding.quantity)} unit • ${resolved.exchange}",
                                                                        style = TabularMonoTextStyle.copy(
                                                                            fontSize = 11.sp,
                                                                            color = tpColors.textMuted
                                                                        ),
                                                                        maxLines = 1,
                                                                        overflow = TextOverflow.Ellipsis
                                                                    )
                                                                }
                                                            }
                                                            Spacer(Modifier.width(8.dp))
                                                            Column(
                                                                horizontalAlignment = Alignment.End,
                                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                                            ) {
                                                                Text(
                                                                    text = formatMoney(holdingValueUsd),
                                                                    style = TabularMonoTextStyle.copy(
                                                                        fontSize = 14.sp,
                                                                        fontWeight = FontWeight.Bold,
                                                                        color = tpColors.textPrimary
                                                                    ),
                                                                    maxLines = 1
                                                                )
                                                                Box(
                                                                    modifier = Modifier
                                                                        .clip(CircleShape)
                                                                        .background(if (posUp) tpColors.greenSoft else tpColors.redSoft)
                                                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                                                ) {
                                                                    Text(
                                                                        text = PriceFormatter.formatPercent(pnlPct),
                                                                        style = TabularMonoTextStyle.copy(
                                                                            fontSize = 10.5.sp,
                                                                            fontWeight = FontWeight.Bold,
                                                                            color = if (posUp) tpColors.greenText else tpColors.redText
                                                                        ),
                                                                        maxLines = 1
                                                                    )
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                                if (rowHoldings.size < 2) {
                                                    Spacer(Modifier.weight(1f))
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    // Iconic Apple Stocks Inset Grouped Rows
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        holdings.forEachIndexed { idx, holding ->
                                            val resolved = holding.toResolvedAsset()
                                            val snap = snapshots[holding.tvSymbol]
                                            val isIdx = holding.category == AssetCategory.IDX_STOCK.name
                                            val isGold = holding.symbol == "XAUUSD"
                                            val livePrice = snap?.lastPrice?.takeIf { it.isFinite() && it > 0.0 } ?: holding.averagePrice
                                            val totalValueNative = livePrice * holding.quantity
                                            val totalCostNative = holding.averagePrice * holding.quantity
                                            val pnlNative = totalValueNative - totalCostNative
                                            val pnlPct = if (totalCostNative > 0.0) (pnlNative / totalCostNative) * 100.0 else 0.0
                                            val posUp = pnlNative >= 0.0
                                            val factorToUsd = if (isIdx && usdToIdrRate > 0.0) 1.0 / usdToIdrRate else 1.0
                                            val holdingValueUsd = totalValueNative * factorToUsd
                                            val avgUnitUsd = holding.averagePrice * factorToUsd

                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(16.dp))
                                                    .clickable {
                                                        haptics.tap()
                                                        onSelectAsset(resolved)
                                                    }
                                                    .padding(vertical = 11.dp, horizontal = 4.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    AssetLogoAvatar(asset = resolved, size = 40.dp)
                                                    Spacer(Modifier.width(12.dp))
                                                    Column(
                                                        modifier = Modifier.weight(1f),
                                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                                    ) {
                                                        Row(
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                        ) {
                                                            Text(
                                                                text = if (isGold) "XAU/USD" else holding.symbol,
                                                                style = MaterialTheme.typography.titleSmall.copy(
                                                                    fontSize = 15.sp,
                                                                    fontWeight = FontWeight.Bold,
                                                                    color = tpColors.textPrimary
                                                                ),
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                            Box(
                                                                modifier = Modifier
                                                                    .clip(CircleShape)
                                                                    .background(tpColors.subtleSurface)
                                                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                                                            ) {
                                                                Text(
                                                                    text = resolved.exchange,
                                                                    style = TabularMonoTextStyle.copy(
                                                                        fontSize = 9.5.sp,
                                                                        fontWeight = FontWeight.SemiBold,
                                                                        color = tpColors.textMuted
                                                                    ),
                                                                    maxLines = 1
                                                                )
                                                            }
                                                        }
                                                        Text(
                                                            text = "${PortfolioHoldingMathEngine.formatUnitQuantity(holding.quantity)} unit • Avg ${formatMoney(avgUnitUsd)}",
                                                            style = TabularMonoTextStyle.copy(
                                                                fontSize = 11.sp,
                                                                color = tpColors.textMuted
                                                            ),
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }

                                                Spacer(Modifier.width(10.dp))

                                                Column(
                                                    horizontalAlignment = Alignment.End,
                                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Text(
                                                        text = formatMoney(holdingValueUsd),
                                                        style = TabularMonoTextStyle.copy(
                                                            fontSize = 14.5.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = tpColors.textPrimary
                                                        ),
                                                        maxLines = 1
                                                    )
                                                    Box(
                                                        modifier = Modifier
                                                            .clip(CircleShape)
                                                            .background(if (posUp) tpColors.greenSoft else tpColors.redSoft)
                                                            .padding(horizontal = 9.dp, vertical = 3.dp),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Text(
                                                            text = PriceFormatter.formatPercent(pnlPct),
                                                            style = TabularMonoTextStyle.copy(
                                                                fontSize = 10.5.sp,
                                                                fontWeight = FontWeight.Bold,
                                                                color = if (posUp) tpColors.greenText else tpColors.redText
                                                            ),
                                                            maxLines = 1
                                                        )
                                                    }
                                                }
                                            }

                                            if (idx < holdings.lastIndex) {
                                                AppleInsetHairlineDivider(startIndent = 56.dp, endIndent = 4.dp)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else if (holdingsState !is PortfolioListUiState.Loading) {
                    item(key = "portfolio_holdings_empty_state") {
                        Ios3DCard(
                            modifier = Modifier.fillMaxWidth(),
                            cornerRadius = ConcentricTokens.HeroRadius,
                            elevation = 8.dp
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 22.dp, vertical = 26.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(tpColors.blueSoft),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AccountBalanceWallet,
                                        contentDescription = null,
                                        tint = tpColors.blueAccent,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                                Text(
                                    text = if (isId) "Mulai Bangun Portofolio Anda" else "Start Building Your Portfolio",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = tpColors.textPrimary
                                    ),
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = if (isId) {
                                        "Catat saham AS, saham IDX, ETF, atau kripto untuk memantau pertumbuhan, P&L real-time, dan strategi alokasi AI."
                                    } else {
                                        "Add US stocks, IDX stocks, ETFs, or crypto to track real-time growth, P&L, and AI allocation insights."
                                    },
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = tpColors.textMuted,
                                        lineHeight = 18.sp
                                    ),
                                    textAlign = TextAlign.Center
                                )
                                Spacer(Modifier.height(2.dp))
                                LiquidGlassButton(
                                    onClick = {
                                        haptics.tap()
                                        showAddDialog = true
                                    },
                                    accentColor = tpColors.blueAccent,
                                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = if (isId) "Tambah Aset Pertama" else "Add First Asset",
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Compartment 1: Watchlist Sparkline Carousel & Relative Sector Heatmap Card-Stack
            if (selectedPortfolioTab == 1) {
                item(key = "watchlist_section") {
                    if (isLandscape && watchlist.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            WatchlistCarouselSection(
                                watchlist = watchlist,
                                snapshots = snapshots,
                                currency = currency,
                                usdToIdrRate = usdToIdrRate,
                                isId = isId,
                                onSelectAsset = onSelectAsset,
                                onQuickAddWatchlist = onQuickAddWatchlist,
                                onReorderWatchlist = onReorderWatchlist,
                                onRemoveWatchlist = onRemoveWatchlist,
                                modifier = Modifier.weight(1f)
                            )
                            WatchlistHeatmapCard(
                                watchlist = watchlist,
                                holdings = holdings,
                                snapshots = snapshots,
                                usdToIdrRate = usdToIdrRate,
                                isId = isId,
                                onSelectAsset = onSelectAsset,
                                rebalanceTargets = rebalanceTargets,
                                onSaveRebalanceTargets = onSaveRebalanceTargets,
                                onQuickAddToPortfolio = { asset -> quickAddHoldingAsset = asset },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    } else {
                        WatchlistCarouselSection(
                            watchlist = watchlist,
                            snapshots = snapshots,
                            currency = currency,
                            usdToIdrRate = usdToIdrRate,
                            isId = isId,
                            onSelectAsset = onSelectAsset,
                            onQuickAddWatchlist = onQuickAddWatchlist,
                            onReorderWatchlist = onReorderWatchlist,
                            onRemoveWatchlist = onRemoveWatchlist,
                            modifier = Modifier.iosVerticalScrollItem3D(
                                listState = listState,
                                itemKey = "watchlist_section"
                            )
                        )
                    }
                }

                if (!isLandscape && watchlist.isNotEmpty()) {
                    item(key = "watchlist_heatmap_section") {
                        WatchlistHeatmapCard(
                            watchlist = watchlist,
                            holdings = holdings,
                            snapshots = snapshots,
                            usdToIdrRate = usdToIdrRate,
                            isId = isId,
                            onSelectAsset = onSelectAsset,
                            rebalanceTargets = rebalanceTargets,
                            onSaveRebalanceTargets = onSaveRebalanceTargets,
                            onQuickAddToPortfolio = { asset -> quickAddHoldingAsset = asset }
                        )
                    }
                }
            }

            // Compartment 2: Allocation & AI Execution Strategy
            if (selectedPortfolioTab == 2) {
                if (holdings.isNotEmpty()) {
                    item(key = "portfolio_rebalance_section") {
                        PortfolioRebalanceSection(
                            holdings = holdings,
                            snapshots = snapshots,
                            plan = rebalancePlan,
                            rebalanceAiState = rebalanceAiState,
                            currency = currency,
                            usdToIdrRate = usdToIdrRate,
                            language = language,
                            onSaveTargets = onSaveRebalanceTargets,
                            onRequestAiRebalance = onRequestAiRebalance,
                            onSelectAsset = onSelectAsset
                        )
                    }
                    quantRiskReport?.let { qReport ->
                        item(key = "portfolio_quant_risk_section") {
                            com.example.ui.components.PortfolioQuantRiskCard(
                                report = qReport,
                                currency = currency,
                                usdToIdrRate = usdToIdrRate,
                                language = language,
                                onApplyTargets = onSaveRebalanceTargets
                            )
                        }
                    }
                } else {
                    item(key = "portfolio_rebalance_empty") {
                        Ios3DCard(
                            cornerRadius = ConcentricTokens.HeroRadius,
                            elevation = 8.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 22.dp, vertical = 26.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(tpColors.blueSoft),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Balance,
                                        contentDescription = null,
                                        tint = tpColors.blueAccent,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                                Text(
                                    text = if (isId) "Belum Ada Aset untuk Alokasi AI" else "No Holdings for AI Allocation",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = tpColors.textPrimary
                                    ),
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = if (isId) {
                                        "Tambahkan minimal satu aset ke portofolio Anda untuk mengaktifkan analisis bobot volatilitas & strategi rebalancing AI."
                                    } else {
                                        "Add at least one holding to your portfolio to unlock volatility-weighted allocation & AI rebalancing strategy."
                                    },
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = tpColors.textMuted,
                                        lineHeight = 18.sp
                                    ),
                                    textAlign = TextAlign.Center
                                )
                                Spacer(Modifier.height(2.dp))
                                LiquidGlassButton(
                                    onClick = {
                                        haptics.tap()
                                        showAddDialog = true
                                    },
                                    accentColor = tpColors.blueAccent,
                                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = if (isId) "Tambah Aset Portofolio" else "Add Portfolio Asset",
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Compartment 3: Separated Trading Journal Execution Logbook
            if (selectedPortfolioTab == 3) {
                item(key = "portfolio_trading_journal_section") {
                    com.example.ui.components.TradingJournalSectionCard(
                        entries = journalEntries,
                        analytics = journalAnalytics,
                        language = language,
                        onOpenAddDialog = { showAddJournalDialog = true },
                        onCloseTrade = { entry -> closingJournalEntry = entry },
                        onDeleteEntry = { id -> onDeleteJournalEntry?.invoke(id) },
                        snapshots = snapshots,
                        onNavigateToPsychology = {
                            haptics.selectionTick()
                            setPortfolioTab(4)
                        },
                        hasMoreEntries = hasMoreJournalEntries,
                        isLoadingMoreEntries = isLoadingMoreJournal,
                        onLoadMoreEntries = onLoadMoreJournalEntries
                    )
                }
            }

            // Compartment 4: Dedicated Cognitive Psychology Profiler, Interactive Quiz & Live Prediction Lab
            if (selectedPortfolioTab == 4) {
                item(key = "portfolio_psychology_studio_section") {
                    com.example.ui.components.PsychologyStudioCard(
                        profile = psychologyProfile,
                        answers = psychologyAnswers,
                        predictions = pricePredictions,
                        snapshots = snapshots,
                        currency = currency,
                        usdToIdrRate = usdToIdrRate,
                        language = language,
                        onSelectQuizAnswer = onSelectQuizAnswer,
                        onResetQuiz = onResetQuiz,
                        onSubmitPrediction = onSubmitPrediction,
                        onRefreshPredictionEvaluations = onRefreshPredictionEvaluations,
                        onDeletePrediction = onDeletePrediction
                    )
                }
            }

            // Compartment 5: Multi-Platform Digital Gold & Physical Gold Studio (Antam / Galeri 24 / UBS)
            if (selectedPortfolioTab == 5) {
                item(key = "portfolio_gold_studio_section") {
                    com.example.ui.components.GoldPortfolioStudioSection(
                        summary = goldSummary,
                        language = language,
                        onUpsertGoldHolding = onUpsertGoldHolding,
                        onDeleteGoldHolding = onDeleteGoldHolding,
                        onRefreshAntamPrices = onRefreshAntamPrices,
                        onSetManualAntamOverride = onSetManualAntamOverride,
                        onInspectGoldSpotChart = {
                            val goldAsset = SymbolResolver.POPULAR_ASSETS_INDEX.firstOrNull { it.symbol == "XAUUSD" }
                                ?: SymbolResolver.resolveAssetSymbol("OANDA:XAUUSD")
                            onSelectAsset(goldAsset)
                        }
                    )
                }
            }

        }
        }
    }

    if (showAddJournalDialog) {
        val defaultSymbol = holdings.firstOrNull()?.symbol ?: "NVDA"
        val defaultPrice = holdings.firstOrNull()?.let { snapshots[it.tvSymbol]?.lastPrice ?: it.averagePrice }
            ?: snapshots.values.firstOrNull()?.lastPrice
        com.example.ui.components.AddJournalEntryDialog(
            initialSymbol = defaultSymbol,
            initialEntryPrice = defaultPrice,
            language = language,
            onDismiss = { showAddJournalDialog = false },
            onConfirm = { resolved, dir, ep, xp, qty, er, xr, psych, sig, score ->
                onAddJournalEntry?.invoke(resolved, dir, ep, xp, qty, er, xr, psych, sig, score)
                showAddJournalDialog = false
            },
            snapshots = snapshots,
            holdings = holdings,
            psychologyProfile = psychologyProfile
        )
    }

    closingJournalEntry?.let { entry ->
        com.example.ui.components.CloseJournalTradeDialog(
            entry = entry,
            suggestedExitPrice = snapshots[entry.tvSymbol]?.lastPrice,
            language = language,
            onDismiss = { closingJournalEntry = null },
            onConfirm = { xp, xr, psych ->
                onCloseJournalEntry?.invoke(entry, xp, xr, psych)
                closingJournalEntry = null
            }
        )
    }

    if (showExportReportSheet) {
        com.example.ui.components.ReportExportSheet(
            holdings = holdings,
            watchlist = watchlist,
            snapshots = snapshots,
            goldSummary = goldSummary,
            journalEntries = journalEntries,
            journalAnalytics = journalAnalytics,
            pricePredictions = pricePredictions,
            quantRiskReport = quantRiskReport,
            currency = currency,
            usdToIdrRate = usdToIdrRate,
            language = language,
            onDismiss = { showExportReportSheet = false }
        )
    }

    if (showRegisteredHoldingsSheet) {
        RegisteredHoldingsBottomSheet(
            holdingsState = holdingsState,
            holdings = holdings,
            snapshots = snapshots,
            currency = currency,
            usdToIdrRate = usdToIdrRate,
            isId = isId,
            formatMoney = ::formatMoney,
            onDismiss = { showRegisteredHoldingsSheet = false },
            onAddNew = {
                showRegisteredHoldingsSheet = false
                showAddDialog = true
            },
            onSelectAsset = { resolved ->
                showRegisteredHoldingsSheet = false
                onSelectAsset(resolved)
            },
            onEditHolding = { holding ->
                showRegisteredHoldingsSheet = false
                editingHolding = holding
            },
            onDeleteHolding = { holdingId ->
                onDeleteHolding(holdingId)
            }
        )
    }

    if (showAddDialog) {
        HoldingFormDialog(
            title = if (isId) "Tambah Posisi Portofolio" else "Add Portfolio Holding",
            initialAsset = SymbolResolver.POPULAR_ASSETS_INDEX.first(),
            initialQuantity = "",
            initialAvgPrice = "",
            initialNotes = "",
            allowChangeSymbol = true,
            snapshots = snapshots,
            currency = currency,
            usdToIdrRate = usdToIdrRate,
            language = language,
            onDismiss = { showAddDialog = false },
            onConfirm = { asset, qty, avg, note ->
                haptics.confirm()
                onAddHolding(asset, qty, avg, note)
                showAddDialog = false
            }
        )
    }

    editingHolding?.let { target ->
        HoldingFormDialog(
            title = if (isId) "Ubah Posisi ${target.symbol}" else "Edit ${target.symbol} Position",
            initialAsset = target.toResolvedAsset(),
            initialQuantity = PortfolioHoldingMathEngine.formatUnitQuantity(target.quantity),
            initialAvgPrice = PortfolioHoldingMathEngine.formatPlainDecimal(
                target.averagePrice,
                maxDecimals = if (target.averagePrice < 1.0) 6 else 4
            ),
            initialNotes = target.notes.orEmpty(),
            allowChangeSymbol = false,
            snapshots = snapshots,
            currency = currency,
            usdToIdrRate = usdToIdrRate,
            language = language,
            onDismiss = { editingHolding = null },
            onConfirm = { newAsset, qty, avg, note ->
                haptics.confirm()
                if (newAsset.tvSymbol != target.tvSymbol && onReplaceHoldingAsset != null) {
                    onReplaceHoldingAsset(target.id, newAsset, qty, avg, note)
                } else {
                    onUpdateHolding(target.id, qty, avg, note)
                }
                editingHolding = null
            }
        )
    }

    quickAddHoldingAsset?.let { asset ->
        HoldingFormDialog(
            title = if (isId) "Tambah ${asset.symbol} ke Portofolio" else "Add ${asset.symbol} to Portfolio",
            initialAsset = asset,
            initialQuantity = "",
            initialAvgPrice = "",
            initialNotes = "",
            allowChangeSymbol = false,
            snapshots = snapshots,
            currency = currency,
            usdToIdrRate = usdToIdrRate,
            language = language,
            onDismiss = { quickAddHoldingAsset = null },
            onConfirm = { resolved, qty, avg, note ->
                haptics.confirm()
                onAddHolding(resolved, qty, avg, note)
                quickAddHoldingAsset = null
            }
        )
    }
}

@Composable
fun HoldingFormDialog(
    title: String,
    initialAsset: ResolvedAsset,
    initialQuantity: String,
    initialAvgPrice: String,
    initialNotes: String,
    allowChangeSymbol: Boolean,
    snapshots: Map<String, MarketAssetSnapshot>,
    language: AppLanguage,
    onDismiss: () -> Unit,
    onConfirm: (ResolvedAsset, Double, Double, String?) -> Unit,
    currency: DisplayCurrency = DisplayCurrency.USD,
    usdToIdrRate: Double = 16_350.0
) {
    val isId = language == AppLanguage.ID
    val haptics = rememberTactileHaptics()
    val tpColors = TradePulseTheme.colors
    val effectiveRate = usdToIdrRate.takeIf { it.isFinite() && it > 100.0 } ?: 16_350.0

    var symbolInput by remember(initialAsset.tvSymbol) { mutableStateOf(initialAsset.symbol) }
    var overriddenAsset by remember(initialAsset.tvSymbol) { mutableStateOf<ResolvedAsset?>(null) }
    val resolvedAsset = remember(symbolInput, allowChangeSymbol, initialAsset, overriddenAsset) {
        overriddenAsset
            ?: if (allowChangeSymbol && symbolInput.isNotBlank()) SymbolResolver.resolveAssetSymbol(symbolInput)
            else initialAsset
    }
    val isIdxAsset = resolvedAsset.category == AssetCategory.IDX_STOCK
    val liveSnapshot = snapshots[resolvedAsset.tvSymbol]
    val liveNativePrice = liveSnapshot?.lastPrice?.takeIf { it.isFinite() && it > 0.0 }

    val defaultCurrency = remember(initialAsset.tvSymbol, currency) {
        if (currency == DisplayCurrency.IDR) HoldingInputCurrency.IDR else HoldingInputCurrency.USD
    }
    var selectedCurrency by remember(initialAsset.tvSymbol, currency) { mutableStateOf(defaultCurrency) }
    var selectedBasis by remember(initialAsset.tvSymbol) { mutableStateOf(HoldingInputBasis.AVG_PRICE_PER_UNIT) }

    var quantityInput by remember(initialAsset.tvSymbol, initialQuantity) { mutableStateOf(initialQuantity) }

    // initialAvgPrice is always in canonical asset-native currency (USD for US/Crypto, IDR for IDX)
    val initialDisplayedAmount = remember(initialAsset.tvSymbol, initialAvgPrice, defaultCurrency, liveNativePrice) {
        val parsedInitialNative = PortfolioHoldingMathEngine.parseLocaleNumber(initialAvgPrice)
            ?.takeIf { it > 0.0 }
            ?: liveNativePrice
        if (parsedInitialNative != null && parsedInitialNative > 0.0) {
            val inTargetCurrency = PortfolioHoldingMathEngine.nativeToInputCurrency(
                nativeAmount = parsedInitialNative,
                isIdxAsset = isIdxAsset,
                targetCurrency = defaultCurrency,
                usdToIdrRate = effectiveRate
            )
            PortfolioHoldingMathEngine.formatEditableAmount(inTargetCurrency, defaultCurrency)
        } else ""
    }

    var amountInput by remember(initialAsset.tvSymbol, initialDisplayedAmount) {
        mutableStateOf(initialDisplayedAmount)
    }
    var isAmountUserEdited by remember(initialAsset.tvSymbol) {
        mutableStateOf(initialAvgPrice.isNotBlank())
    }
    var notesInput by remember(initialNotes) { mutableStateOf(initialNotes) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val parsedQty = remember(quantityInput) { PortfolioHoldingMathEngine.parseLocaleNumber(quantityInput) }
    val parsedAmount = remember(amountInput) { PortfolioHoldingMathEngine.parseLocaleNumber(amountInput) }
    val preview = remember(resolvedAsset, parsedQty, parsedAmount, selectedCurrency, selectedBasis, liveNativePrice, effectiveRate) {
        PortfolioHoldingMathEngine.computeHoldingPreview(
            asset = resolvedAsset,
            quantity = parsedQty,
            amountInput = parsedAmount,
            inputCurrency = selectedCurrency,
            inputBasis = selectedBasis,
            livePriceNative = liveNativePrice,
            usdToIdrRate = effectiveRate
        )
    }

    val quickSymbols = remember { listOf("SPY", "AMZN", "NVDA", "LLY", "AAPL", "VOO", "BBCA", "BTC", "XAUUSD") }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = tpColors.textPrimary,
        unfocusedTextColor = tpColors.textPrimary,
        focusedContainerColor = tpColors.subtleSurface.copy(alpha = 0.65f),
        unfocusedContainerColor = tpColors.subtleSurface.copy(alpha = 0.45f),
        focusedBorderColor = tpColors.blueAccent,
        unfocusedBorderColor = tpColors.cardBorder,
        focusedLabelColor = tpColors.blueAccent,
        unfocusedLabelColor = tpColors.textMuted,
        cursorColor = tpColors.blueAccent
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .imePadding(),
            contentAlignment = Alignment.Center
        ) {
            val maxDialogHeight = (maxHeight * 0.88f).coerceAtLeast(320.dp)
            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.93f)
                    .widthIn(max = 500.dp)
                    .heightIn(max = maxDialogHeight),
                shape = RoundedCornerShape(ConcentricTokens.SheetRadius),
                color = tpColors.cardBg,
                border = BorderStroke(
                    width = 0.9.dp,
                    color = if (tpColors.isDark) tpColors.cardBorder else Color.White.copy(alpha = 0.95f)
                ),
                shadowElevation = if (tpColors.isDark) 6.dp else 18.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                // Sticky Header Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp,
                            color = tpColors.textPrimary
                        ),
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    IconButton(
                        onClick = {
                            haptics.tap()
                            onDismiss()
                        },
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(tpColors.subtleSurface)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = if (isId) "Tutup" else "Close",
                            tint = tpColors.textMuted,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                // Scrollable Body (guaranteed scrollable on Largest display size + keyboard open)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {

                // Asset Identity Preview Card with Live Price (USD & IDR)
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = tpColors.subtleSurface,
                    border = BorderStroke(0.75.dp, tpColors.cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            AssetLogoAvatar(asset = resolvedAsset, size = 44.dp)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = resolvedAsset.symbol,
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            color = tpColors.textPrimary
                                        )
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(tpColors.blueSoft)
                                            .padding(horizontal = 7.dp, vertical = 1.5.dp)
                                    ) {
                                        Text(
                                            text = resolvedAsset.exchange,
                                            style = TabularMonoTextStyle.copy(
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = tpColors.blueOnSoft
                                            )
                                        )
                                    }
                                }
                                Text(
                                    text = resolvedAsset.displayName,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontSize = 11.sp,
                                        color = tpColors.textMuted
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        if (liveNativePrice != null) {
                            val liveUsd = if (isIdxAsset) liveNativePrice / effectiveRate else liveNativePrice
                            val liveIdr = liveUsd * effectiveRate
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = PriceFormatter.formatUsd(liveUsd),
                                    style = TabularMonoTextStyle.copy(
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = tpColors.textPrimary
                                    )
                                )
                                Text(
                                    text = PriceFormatter.formatIdr(liveIdr, compact = false),
                                    style = TabularMonoTextStyle.copy(
                                        fontSize = 10.sp,
                                        color = tpColors.textMuted
                                    )
                                )
                            }
                        }
                    }
                }

                // Symbol Input + Quick-Pick Chips (Add mode)
                if (allowChangeSymbol) {
                    OutlinedTextField(
                        value = symbolInput,
                        onValueChange = {
                            symbolInput = it.uppercase()
                            errorMsg = null
                        },
                        label = { Text(if (isId) "Simbol Aset (cth: SPY, NVDA, BBCA, BTC)" else "Asset Symbol (SPY, NVDA, BBCA, BTC)") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("holding_symbol_input")
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        quickSymbols.forEach { sym ->
                            val selected = symbolInput.trim().equals(sym, ignoreCase = true)
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) tpColors.blueSoft else tpColors.subtleSurface,
                                border = BorderStroke(
                                    0.8.dp,
                                    if (selected) tpColors.blueAccent else tpColors.cardBorder
                                ),
                                modifier = Modifier.clickable {
                                    haptics.selectionTick()
                                    symbolInput = sym
                                    val newAsset = SymbolResolver.resolveAssetSymbol(sym)
                                    val snapPrice = snapshots[newAsset.tvSymbol]?.lastPrice
                                        ?.takeIf { it.isFinite() && it > 0.0 }
                                    if (snapPrice != null) {
                                        val isNewIdx = newAsset.category == AssetCategory.IDX_STOCK
                                        val perUnitInCur = PortfolioHoldingMathEngine.nativeToInputCurrency(
                                            nativeAmount = snapPrice,
                                            isIdxAsset = isNewIdx,
                                            targetCurrency = selectedCurrency,
                                            usdToIdrRate = effectiveRate
                                        )
                                        val currentQty = parsedQty ?: 0.0
                                        if (selectedBasis == HoldingInputBasis.TOTAL_COST_BASIS) {
                                            amountInput = if (currentQty > 0.0) {
                                                PortfolioHoldingMathEngine.formatEditableAmount(perUnitInCur * currentQty, selectedCurrency)
                                            } else ""
                                        } else {
                                            amountInput = PortfolioHoldingMathEngine.formatEditableAmount(perUnitInCur, selectedCurrency)
                                        }
                                        isAmountUserEdited = false
                                    }
                                }
                            ) {
                                Text(
                                    text = sym,
                                    style = TabularMonoTextStyle.copy(
                                        fontSize = 11.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                        color = if (selected) tpColors.blueAccent else tpColors.textMuted
                                    ),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }

                    if (resolvedAsset.category == AssetCategory.INDEX) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(tpColors.amberSoft.copy(alpha = 0.65f))
                                .padding(horizontal = 10.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = if (isId) {
                                    "Tip: ${resolvedAsset.symbol} adalah indeks poin. Untuk ETF S&P 500 (~$685/unit), gunakan simbol SPY atau VOO."
                                } else {
                                    "Tip: ${resolvedAsset.symbol} is a point index. For S&P 500 ETF shares (~$685/unit), use SPY or VOO."
                                },
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = tpColors.amberText
                                )
                            )
                        }
                    }
                } else if (resolvedAsset.category == AssetCategory.INDEX) {
                    // When editing an existing SPX index holding, offer 1-tap conversion to SPY ETF
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = tpColors.amberSoft.copy(alpha = 0.72f),
                        border = BorderStroke(0.8.dp, tpColors.amberText.copy(alpha = 0.30f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (isId) {
                                    "${resolvedAsset.symbol} adalah indeks poin (~6.912). Konversi posisi ini ke S&P 500 ETF (SPY ~$685/unit)?"
                                } else {
                                    "${resolvedAsset.symbol} is a point index (~6,912). Switch this holding to S&P 500 ETF (SPY ~$685/unit)?"
                                },
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = tpColors.amberText
                                ),
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(tpColors.blueAccent)
                                    .clickable {
                                        haptics.confirm()
                                        val spyAsset = SymbolResolver.resolveAssetSymbol("SPY")
                                        overriddenAsset = spyAsset
                                        symbolInput = "SPY"
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = if (isId) "Ubah ke SPY" else "Switch to SPY",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                )
                            }
                        }
                    }
                }

                // Segmented Currency Selector (USD $ / IDR Rp) with Liquid Glass iOS capsule
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = if (isId) "Mata Uang Input Modal / Harga" else "Input Currency",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            color = tpColors.textMuted
                        )
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val activeBlueBrush = Brush.verticalGradient(
                            colors = listOf(
                                lerp(tpColors.blueAccent, Color.White, 0.22f),
                                tpColors.blueAccent,
                                lerp(tpColors.blueAccent, Color.Black, 0.12f)
                            )
                        )
                        listOf(
                            HoldingInputCurrency.USD to "USD ($)",
                            HoldingInputCurrency.IDR to "IDR (Rp)"
                        ).forEach { (cur, label) ->
                            val isSelected = selectedCurrency == cur
                            LiquidGlassChromeSurface(
                                shape = CircleShape,
                                cornerRadius = 50.dp,
                                elevation = if (isSelected) 6.dp else 3.dp,
                                tintColor = if (isSelected) tpColors.blueAccent else null,
                                contentAlignment = Alignment.Center,
                                onClick = {
                                    if (!isSelected) {
                                        haptics.selectionTick()
                                        amountInput = PortfolioHoldingMathEngine.convertAmountInput(
                                            rawText = amountInput,
                                            from = selectedCurrency,
                                            to = cur,
                                            usdToIdrRate = effectiveRate
                                        )
                                        selectedCurrency = cur
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("holding_currency_${cur.code.lowercase()}")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = 48.dp)
                                        .then(
                                            if (isSelected) Modifier.background(activeBlueBrush)
                                            else Modifier
                                        )
                                        .padding(horizontal = 10.dp, vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.Bold,
                                            color = if (isSelected) Color.White else tpColors.textSecondary
                                        ),
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }
                }

                // Segmented Basis Selector (Harga Rata-Rata / Unit  vs  Total Modal Investasi)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = if (isId) "Mode Input Nilai Beli" else "Cost Basis Input Mode",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            color = tpColors.textMuted
                        )
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val activeBlueBrush = Brush.verticalGradient(
                            colors = listOf(
                                lerp(tpColors.blueAccent, Color.White, 0.22f),
                                tpColors.blueAccent,
                                lerp(tpColors.blueAccent, Color.Black, 0.12f)
                            )
                        )
                        listOf(
                            HoldingInputBasis.AVG_PRICE_PER_UNIT to (if (isId) "Harga / Unit" else "Avg Price / Unit"),
                            HoldingInputBasis.TOTAL_COST_BASIS to (if (isId) "Total Modal" else "Total Invested")
                        ).forEach { (basis, label) ->
                            val isSelected = selectedBasis == basis
                            LiquidGlassChromeSurface(
                                shape = CircleShape,
                                cornerRadius = 50.dp,
                                elevation = if (isSelected) 6.dp else 3.dp,
                                tintColor = if (isSelected) tpColors.blueAccent else null,
                                contentAlignment = Alignment.Center,
                                onClick = {
                                    if (!isSelected) {
                                        haptics.selectionTick()
                                        val hasValidQty = (parsedQty ?: 0.0) > 0.0
                                        amountInput = if (!hasValidQty) {
                                            // Never carry a pre-filled live per-unit price into Total Modal when quantity is still blank
                                            if (basis == HoldingInputBasis.TOTAL_COST_BASIS && !isAmountUserEdited) {
                                                ""
                                            } else if (basis == HoldingInputBasis.AVG_PRICE_PER_UNIT && amountInput.isBlank() && liveNativePrice != null) {
                                                val unitInCur = PortfolioHoldingMathEngine.nativeToInputCurrency(
                                                    nativeAmount = liveNativePrice,
                                                    isIdxAsset = isIdxAsset,
                                                    targetCurrency = selectedCurrency,
                                                    usdToIdrRate = effectiveRate
                                                )
                                                PortfolioHoldingMathEngine.formatEditableAmount(unitInCur, selectedCurrency)
                                            } else {
                                                amountInput
                                            }
                                        } else {
                                            PortfolioHoldingMathEngine.convertBasisInput(
                                                rawAmountText = amountInput,
                                                rawQuantityText = quantityInput,
                                                from = selectedBasis,
                                                to = basis,
                                                currency = selectedCurrency
                                            )
                                        }
                                        selectedBasis = basis
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("holding_basis_${basis.name.lowercase()}")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = 48.dp)
                                        .then(
                                            if (isSelected) Modifier.background(activeBlueBrush)
                                            else Modifier
                                        )
                                        .padding(horizontal = 10.dp, vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.Bold,
                                            color = if (isSelected) Color.White else tpColors.textSecondary
                                        ),
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                    Text(
                        text = when (selectedBasis) {
                            HoldingInputBasis.AVG_PRICE_PER_UNIT -> if (isId) {
                                "Total Modal = Jumlah Unit × Harga / Unit (otomatis)"
                            } else {
                                "Total Cost = Units × Avg Price / Unit (automatic)"
                            }
                            HoldingInputBasis.TOTAL_COST_BASIS -> if (isId) {
                                "Harga / Unit = Total Modal ÷ Jumlah Unit (otomatis)"
                            } else {
                                "Avg Price / Unit = Total Invested ÷ Units (automatic)"
                            }
                        },
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.5.sp,
                            color = tpColors.textSubtle
                        )
                    )
                }

                // Quantity Input
                OutlinedTextField(
                    value = quantityInput,
                    onValueChange = {
                        quantityInput = it
                        errorMsg = null
                    },
                    label = { Text(if (isId) "Jumlah Unit / Saham (cth: 0,049133694)" else "Quantity / Units (e.g. 0.049133694)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("holding_quantity_input")
                )

                // Amount Input (Avg Buy Price OR Total Modal) + Quick Live Price Button
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val fieldTitle = when (selectedBasis) {
                            HoldingInputBasis.AVG_PRICE_PER_UNIT ->
                                if (isId) "Harga Beli Rata-Rata (${selectedCurrency.code})" else "Avg Buy Price (${selectedCurrency.code})"
                            HoldingInputBasis.TOTAL_COST_BASIS ->
                                if (isId) "Total Modal Investasi (${selectedCurrency.code})" else "Total Cost Basis (${selectedCurrency.code})"
                        }
                        Text(
                            text = fieldTitle,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                color = tpColors.textMuted
                            )
                        )
                        if (liveNativePrice != null) {
                            Text(
                                text = if (selectedBasis == HoldingInputBasis.TOTAL_COST_BASIS) {
                                    if (isId) "Hitung dari Harga Pasar" else "Est. from Live Price"
                                } else {
                                    if (isId) "Pakai Harga Pasar" else "Use Live Price"
                                },
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = tpColors.blueAccent
                                ),
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable {
                                        haptics.selectionTick()
                                        val perUnitInCur = PortfolioHoldingMathEngine.nativeToInputCurrency(
                                            nativeAmount = liveNativePrice,
                                            isIdxAsset = isIdxAsset,
                                            targetCurrency = selectedCurrency,
                                            usdToIdrRate = effectiveRate
                                        )
                                        val currentQty = parsedQty ?: 0.0
                                        if (selectedBasis == HoldingInputBasis.TOTAL_COST_BASIS && currentQty <= 0.0) {
                                            errorMsg = if (isId) {
                                                "Isi Jumlah Unit dulu agar Total Modal bisa dihitung dari harga pasar."
                                            } else {
                                                "Enter Units first to calculate Total Cost from live price."
                                            }
                                            return@clickable
                                        }
                                        val targetVal = if (selectedBasis == HoldingInputBasis.TOTAL_COST_BASIS) {
                                            perUnitInCur * currentQty
                                        } else perUnitInCur
                                        amountInput = PortfolioHoldingMathEngine.formatEditableAmount(targetVal, selectedCurrency)
                                        isAmountUserEdited = false
                                        errorMsg = null
                                    }
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }

                    OutlinedTextField(
                        value = amountInput,
                        onValueChange = {
                            amountInput = it
                            isAmountUserEdited = true
                            errorMsg = null
                        },
                        prefix = {
                            Text(
                                text = if (selectedCurrency == HoldingInputCurrency.USD) "$" else "Rp ",
                                style = TabularMonoTextStyle.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = tpColors.blueAccent
                                )
                            )
                        },
                        placeholder = {
                            val hint = when {
                                selectedBasis == HoldingInputBasis.TOTAL_COST_BASIS && selectedCurrency == HoldingInputCurrency.USD -> "33.65"
                                selectedBasis == HoldingInputBasis.TOTAL_COST_BASIS && selectedCurrency == HoldingInputCurrency.IDR -> "550000"
                                selectedCurrency == HoldingInputCurrency.USD -> "684.81"
                                else -> "11200000"
                            }
                            Text(hint, style = TabularMonoTextStyle.copy(color = tpColors.textSubtle))
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("holding_amount_input")
                    )
                }

                // Real-time Position Simulation & P&L Verification Card
                if (preview.isValid) {
                    val isPos = preview.pnlUsd >= 0.0
                    val avgPerUnitUsd = if (isIdxAsset) preview.averagePriceNative / effectiveRate else preview.averagePriceNative
                    val avgPerUnitIdr = avgPerUnitUsd * effectiveRate
                    val pnlColor = if (isPos) tpColors.greenText else tpColors.redText
                    val pnlSign = if (isPos) "+" else ""

                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = if (tpColors.isDark) Color(0xFF0E1726) else Color(0xFFF3F8FF),
                        border = BorderStroke(0.8.dp, tpColors.blueAccent.copy(alpha = 0.28f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = if (isId) "Simulasi Perhitungan Posisi" else "Position Calculation Preview",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = tpColors.blueAccent
                                )
                            )
                            HorizontalDivider(color = tpColors.hairline)

                            PreviewMetricRow(
                                label = if (isId) "Harga Rata-Rata / Unit" else "Avg Price / Unit",
                                value = if (selectedCurrency == HoldingInputCurrency.USD) {
                                    "${PriceFormatter.formatUsd(avgPerUnitUsd)} (${PriceFormatter.formatIdr(avgPerUnitIdr, compact = false)})"
                                } else {
                                    "${PriceFormatter.formatIdr(avgPerUnitIdr, compact = false)} (${PriceFormatter.formatUsd(avgPerUnitUsd)})"
                                },
                                valueColor = tpColors.textPrimary
                            )
                            PreviewMetricRow(
                                label = if (isId) "Total Modal Awal" else "Total Cost Basis",
                                value = if (selectedCurrency == HoldingInputCurrency.USD) {
                                    "${PriceFormatter.formatUsd(preview.totalCostUsd)} • ${PriceFormatter.formatIdr(preview.totalCostIdr, compact = false)}"
                                } else {
                                    "${PriceFormatter.formatIdr(preview.totalCostIdr, compact = false)} • ${PriceFormatter.formatUsd(preview.totalCostUsd)}"
                                },
                                valueColor = tpColors.textPrimary
                            )
                            PreviewMetricRow(
                                label = if (isId) "Nilai Pasar Saat Ini" else "Current Market Value",
                                value = if (selectedCurrency == HoldingInputCurrency.USD) {
                                    "${PriceFormatter.formatUsd(preview.currentValueUsd)} • ${PriceFormatter.formatIdr(preview.currentValueIdr, compact = false)}"
                                } else {
                                    "${PriceFormatter.formatIdr(preview.currentValueIdr, compact = false)} • ${PriceFormatter.formatUsd(preview.currentValueUsd)}"
                                },
                                valueColor = tpColors.textPrimary
                            )
                            if (liveNativePrice != null) {
                                PreviewMetricRow(
                                    label = if (isId) "Estimasi P&L" else "Estimated P&L",
                                    value = if (selectedCurrency == HoldingInputCurrency.USD) {
                                        "$pnlSign${PriceFormatter.formatUsd(preview.pnlUsd)} (${PriceFormatter.formatPercent(preview.pnlPct)})"
                                    } else {
                                        "$pnlSign${PriceFormatter.formatIdr(preview.pnlIdr, compact = false)} (${PriceFormatter.formatPercent(preview.pnlPct)})"
                                    },
                                    valueColor = pnlColor
                                )
                            }
                        }
                    }
                }

                // Notes
                OutlinedTextField(
                    value = notesInput,
                    onValueChange = { notesInput = it.take(200) },
                    label = { Text(if (isId) "Catatan (Opsional)" else "Notes (Optional)") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )

                    errorMsg?.let { msg ->
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = tpColors.redText,
                                fontWeight = FontWeight.Medium
                            )
                        )
                    }
                }

                // Sticky Action Buttons (always reachable at Largest display size & when keyboard opens)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TextButton(
                        onClick = {
                            haptics.tap()
                            onDismiss()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                        shape = CircleShape
                    ) {
                        Text(if (isId) "Batal" else "Cancel", color = tpColors.textMuted, fontWeight = FontWeight.SemiBold)
                    }
                    LiquidGlassButton(
                        onClick = {
                            val qty = parsedQty
                            if (qty == null || qty <= 0.0) {
                                errorMsg = if (isId) "Jumlah unit harus lebih besar dari 0." else "Quantity must be greater than 0."
                                return@LiquidGlassButton
                            }
                            if (!preview.isValid || preview.averagePriceNative <= 0.0) {
                                errorMsg = if (isId) "Harga beli atau modal harus lebih besar dari 0." else "Buy price or cost must be greater than 0."
                                return@LiquidGlassButton
                            }
                            onConfirm(
                                resolvedAsset,
                                preview.quantity,
                                preview.averagePriceNative,
                                notesInput.trim().takeIf { it.isNotEmpty() }
                            )
                        },
                        accentColor = tpColors.blueAccent,
                        modifier = Modifier
                            .weight(1.4f)
                            .testTag("holding_save_button")
                    ) {
                        Text(
                            text = if (isId) "Simpan Posisi" else "Save Position",
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                    }
                }
                }
            }
        }
    }
}

@Composable
private fun PreviewMetricRow(
    label: String,
    value: String,
    valueColor: Color
) {
    val tpColors = TradePulseTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = 11.sp,
                color = tpColors.textMuted
            )
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = value,
            style = TabularMonoTextStyle.copy(
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                color = valueColor
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RegisteredHoldingsBottomSheet(
    holdingsState: PortfolioListUiState<List<PortfolioHolding>>,
    holdings: List<PortfolioHolding>,
    snapshots: Map<String, MarketAssetSnapshot>,
    currency: DisplayCurrency,
    usdToIdrRate: Double,
    isId: Boolean,
    formatMoney: (Double) -> String,
    onDismiss: () -> Unit,
    onAddNew: () -> Unit,
    onSelectAsset: (ResolvedAsset) -> Unit,
    onEditHolding: (PortfolioHolding) -> Unit,
    onDeleteHolding: (String) -> Unit
) {
    val tpColors = TradePulseTheme.colors
    val adaptive = TradePulseTheme.adaptive
    val haptics = rememberTactileHaptics()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = tpColors.canvasBg,
        shape = RoundedCornerShape(topStart = ConcentricTokens.SheetRadius, topEnd = ConcentricTokens.SheetRadius)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 18.dp)
                .testTag("registered_holdings_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Sheet Header: Title + Count Pill + Quick Add Asset CTA
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = if (isId) "Aset Terdaftar" else "Registered Assets",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            color = tpColors.textPrimary
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(tpColors.blueSoft)
                            .padding(horizontal = 9.dp, vertical = 2.5.dp)
                    ) {
                        Text(
                            text = "${holdings.size}",
                            style = TabularMonoTextStyle.copy(
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = tpColors.blueOnSoft
                            )
                        )
                    }
                }

                Spacer(Modifier.width(8.dp))

                Row(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .minimumInteractiveComponentSize()
                        .testTag("sheet_add_holding_button")
                        .clip(CircleShape)
                        .background(tpColors.blueAccent)
                        .clickable {
                            haptics.tap()
                            onAddNew()
                        }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (isId) "Tambah" else "Add",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    )
                }
            }

            when (holdingsState) {
                is PortfolioListUiState.Loading -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        repeat(3) {
                            AppleAssetRowSkeleton()
                        }
                    }
                }

                is PortfolioListUiState.Error -> {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = tpColors.redSoft,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = holdingsState.message,
                            style = MaterialTheme.typography.bodySmall.copy(color = tpColors.redText),
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }

                is PortfolioListUiState.Success -> {
                    if (holdings.isEmpty()) {
                        Ios3DCard(
                            cornerRadius = ConcentricTokens.HeroRadius,
                            elevation = 8.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(tpColors.blueSoft),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AccountBalanceWallet,
                                        contentDescription = null,
                                        tint = tpColors.blueAccent,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Text(
                                    text = if (isId) "Belum ada aset terdaftar" else "No registered assets yet",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = tpColors.textPrimary
                                    )
                                )
                                Text(
                                    text = if (isId) {
                                        "Tambahkan saham AS, IDX, emas, atau kripto untuk memantau nilai dan P&L real-time di sini."
                                    } else {
                                        "Add US stocks, IDX stocks, gold, or crypto to monitor live value and P&L here."
                                    },
                                    style = MaterialTheme.typography.bodySmall.copy(color = tpColors.textMuted),
                                    textAlign = TextAlign.Center
                                )
                                Spacer(Modifier.height(4.dp))
                                LiquidGlassButton(
                                    onClick = {
                                        haptics.tap()
                                        onAddNew()
                                    },
                                    accentColor = tpColors.blueAccent,
                                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp)
                                ) {
                                    Text(
                                        text = if (isId) "Tambah Aset Pertama" else "Add First Asset",
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 460.dp),
                            contentPadding = PaddingValues(bottom = 8.dp)
                        ) {
                            item(key = "registered_holdings_inset_group") {
                                Ios3DCard(
                                    cornerRadius = ConcentricTokens.HeroRadius,
                                    elevation = 8.dp,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                    holdings.forEachIndexed { idx, holding ->
                                        val resolved = holding.toResolvedAsset()
                                        val snap = snapshots[holding.tvSymbol]
                                        val isIdx = holding.category == AssetCategory.IDX_STOCK.name
                                        val isGold = holding.symbol == "XAUUSD"
                                        val livePrice = snap?.lastPrice?.takeIf { it.isFinite() && it > 0.0 } ?: holding.averagePrice
                                        val totalValueNative = livePrice * holding.quantity
                                        val totalCostNative = holding.averagePrice * holding.quantity
                                        val pnlNative = totalValueNative - totalCostNative
                                        val pnlPct = if (totalCostNative > 0.0) (pnlNative / totalCostNative) * 100.0 else 0.0
                                        val posUp = pnlNative >= 0.0
                                        val formattedQty = PortfolioHoldingMathEngine.formatUnitQuantity(holding.quantity)
                                        val factorToUsd = if (isIdx && usdToIdrRate > 0.0) 1.0 / usdToIdrRate else 1.0
                                        val totalValueUsd = totalValueNative * factorToUsd
                                        val avgUnitUsd = holding.averagePrice * factorToUsd
                                        val pnlUsd = pnlNative * factorToUsd
                                        val pnlSign = if (posUp) "+" else ""
                                        val liveUnitText = PriceFormatter.formatPriceDisplay(
                                            price = livePrice,
                                            isIdxStock = isIdx,
                                            isIndex = resolved.category == AssetCategory.INDEX,
                                            isUsdIdr = resolved.symbol == "USDIDR",
                                            currency = currency,
                                            usdToIdrRate = usdToIdrRate,
                                            compact = false,
                                            priceScale = snap?.priceScale ?: 100,
                                            isGoldSpot = isGold
                                        )

                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("sheet_holding_${holding.symbol}")
                                                .clickable {
                                                    haptics.tap()
                                                    onSelectAsset(resolved)
                                                }
                                                .padding(horizontal = 14.dp, vertical = 13.dp),
                                            verticalArrangement = Arrangement.spacedBy(9.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.Top
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    AssetLogoAvatar(asset = resolved, size = 44.dp)
                                                    Spacer(Modifier.width(10.dp))
                                                    Column(
                                                        modifier = Modifier.weight(1f),
                                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                                    ) {
                                                        Row(
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                        ) {
                                                            Text(
                                                                text = if (isGold) "XAU/USD" else holding.symbol,
                                                                style = MaterialTheme.typography.titleMedium.copy(
                                                                    fontWeight = FontWeight.Bold,
                                                                    color = tpColors.textPrimary
                                                                ),
                                                                maxLines = 1
                                                            )
                                                            Box(
                                                                modifier = Modifier
                                                                    .clip(CircleShape)
                                                                    .background(tpColors.subtleSurface)
                                                                    .padding(horizontal = 7.dp, vertical = 1.5.dp)
                                                            ) {
                                                                Text(
                                                                    text = resolved.exchange,
                                                                    style = TabularMonoTextStyle.copy(
                                                                        fontSize = 9.sp,
                                                                        fontWeight = FontWeight.SemiBold,
                                                                        color = tpColors.textMuted
                                                                    ),
                                                                    maxLines = 1
                                                                )
                                                            }
                                                        }
                                                        Text(
                                                            text = "$formattedQty unit • Avg ${formatMoney(avgUnitUsd)}",
                                                            style = TabularMonoTextStyle.copy(
                                                                fontSize = adaptive.constrainedBadgeSp(10.5f).sp,
                                                                fontWeight = FontWeight.Medium,
                                                                color = tpColors.textMuted
                                                            ),
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Text(
                                                            text = "Live $liveUnitText",
                                                            style = TabularMonoTextStyle.copy(
                                                                fontSize = 10.5.sp,
                                                                fontWeight = FontWeight.SemiBold,
                                                                color = tpColors.blueAccent
                                                            ),
                                                            maxLines = 1
                                                        )
                                                    }
                                                }

                                                Spacer(Modifier.width(8.dp))

                                                Column(horizontalAlignment = Alignment.End) {
                                                    Text(
                                                        text = formatMoney(totalValueUsd),
                                                        style = TabularMonoTextStyle.copy(
                                                            fontSize = adaptive.constrainedBadgeSp(14.5f).sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = tpColors.textPrimary
                                                        ),
                                                        maxLines = 1
                                                    )
                                                    Spacer(Modifier.height(4.dp))
                                                    Box(
                                                        modifier = Modifier
                                                            .clip(CircleShape)
                                                            .background(if (posUp) tpColors.greenSoft else tpColors.redSoft)
                                                            .padding(horizontal = 8.dp, vertical = 3.dp)
                                                    ) {
                                                        Text(
                                                            text = "$pnlSign${formatMoney(pnlUsd)} (${PriceFormatter.formatPercent(pnlPct)})",
                                                            style = TabularMonoTextStyle.copy(
                                                                fontSize = adaptive.constrainedBadgeSp(10f).sp,
                                                                fontWeight = FontWeight.Bold,
                                                                color = if (posUp) tpColors.greenText else tpColors.redText
                                                            ),
                                                            maxLines = 1
                                                        )
                                                    }
                                                }
                                            }

                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = holding.notes.orEmpty().ifBlank { holding.displayName },
                                                    style = MaterialTheme.typography.bodySmall.copy(
                                                        color = tpColors.textMuted,
                                                        fontSize = 11.5.sp
                                                    ),
                                                    modifier = Modifier.weight(1f),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Spacer(Modifier.width(8.dp))
                                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(48.dp)
                                                            .clip(CircleShape)
                                                            .background(tpColors.blueSoft)
                                                            .clickable {
                                                                haptics.tap()
                                                                onEditHolding(holding)
                                                            },
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Edit,
                                                            contentDescription = if (isId) "Ubah" else "Edit",
                                                            tint = tpColors.blueAccent,
                                                            modifier = Modifier.size(20.dp)
                                                        )
                                                    }
                                                    Box(
                                                        modifier = Modifier
                                                            .size(48.dp)
                                                            .clip(CircleShape)
                                                            .background(tpColors.redSoft)
                                                            .clickable {
                                                                haptics.destructive()
                                                                onDeleteHolding(holding.id)
                                                            },
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.DeleteOutline,
                                                            contentDescription = if (isId) "Hapus" else "Delete",
                                                            tint = AppleRed,
                                                            modifier = Modifier.size(20.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        if (idx < holdings.lastIndex) {
                                            AppleInsetHairlineDivider(startIndent = 14.dp, endIndent = 14.dp)
                                        }
                                    }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

