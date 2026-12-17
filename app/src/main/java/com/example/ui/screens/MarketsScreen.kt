package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Newspaper
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AssetCategory
import com.example.data.CloudBackupStatusSnapshot
import com.example.data.HoldingsHistoricalSummary
import com.example.data.MarketAssetSnapshot
import com.example.data.local.AppSystemTelemetrySnapshot
import com.example.data.local.LiveLearningSessionState
import com.example.domain.AppProcessLogEntry
import com.example.domain.MetaSelfHealReport
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import com.example.data.MarketHeadline
import com.example.data.NewsSentiment
import com.example.data.NewsSortOrder
import com.example.data.NewsTopic
import com.example.data.ResolvedAsset
import com.example.data.filterAndSortHeadlines
import com.example.ui.components.AppleAssetRowSkeleton
import com.example.ui.components.AppleChevronRightIcon
import com.example.ui.components.AppleInsetGroupedCard
import com.example.ui.components.AppleInsetHairlineDivider
import com.example.ui.components.ApplePartSectionHeader
import com.example.ui.components.AppleShimmerPill
import com.example.ui.components.AppleSkeletonBlock
import com.example.ui.components.AssetLogoAvatar
import com.example.ui.components.GlobalMarketsDashboardCard
import com.example.ui.components.Ios3DCard
import com.example.ui.components.IosPullToRefreshBox
import com.example.ui.components.LiquidGlassChromeSurface
import com.example.ui.components.LiquidGlassHeader
import com.example.ui.components.LiveTickerTape
import com.example.ui.components.MarketAssetRowContent
import com.example.ui.components.MarketListCard
import com.example.ui.components.NewsPreviewDialog
import com.example.ui.components.NewsThumbnailImage
import com.example.ui.components.PersistentHoldingsSummaryWidget
import com.example.ui.components.appleBackdropBlur
import com.example.ui.components.iosVerticalScrollItem3D
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.AppleAmber
import com.example.ui.theme.AppleGreen
import com.example.ui.theme.AppleSystemBlue
import com.example.ui.theme.ConcentricTokens
import com.example.ui.theme.TabularMonoTextStyle
import com.example.ui.theme.TradePulseTheme
import com.example.util.AppLanguage
import com.example.util.PriceFormatter
import com.example.util.PullToRefreshHapticEffect
import com.example.util.rememberTactileHaptics
import com.example.viewmodel.MarketCategoryFilter
import com.example.viewmodel.TradePulseUiState

private enum class MarketsSectionTab(
    val tag: String,
    val labelId: String,
    val labelEn: String
) {
    GLOBAL_SUMMARY("markets_subtab_global", "Ringkasan Global", "Global Summary"),
    MARKETS_AND_ASSETS("markets_subtab_assets", "Pasar Dunia & Aset", "Global Markets"),
    NEWS_FEED("markets_subtab_news", "Berita Ber-Tab", "News Feed")
}

private data class MarketAssetGroup(
    val id: String,
    val titleId: String,
    val titleEn: String,
    val accent: Color,
    val assets: List<ResolvedAsset>
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MarketsScreen(
    state: TradePulseUiState,
    cachedSnapshots: Map<String, MarketAssetSnapshot>,
    tickerAssets: List<ResolvedAsset>,
    marketAssets: List<ResolvedAsset>,
    listState: LazyListState,
    onToggleLive: () -> Unit,
    onToggleLanguage: () -> Unit,
    onToggleCurrency: () -> Unit,
    onSelectThemeMode: (AppThemeMode) -> Unit,
    onRefresh: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onClearSearch: () -> Unit,
    onSelectCategory: (MarketCategoryFilter) -> Unit,
    onSelectAsset: (ResolvedAsset) -> Unit,
    onRefreshSentiment: () -> Unit,
    onFetchHeadlineExcerpt: suspend (MarketHeadline) -> String,
    modifier: Modifier = Modifier,
    sideRailClearanceDp: Dp = 0.dp,
    onScrollChromeVisibilityChange: ((Boolean) -> Unit)? = null,
    onSelectNewsTopic: (NewsTopic) -> Unit = {},
    onSelectNewsSort: (NewsSortOrder) -> Unit = {},
    onRefreshTopicNews: () -> Unit = {},
    onResolveDirectUrl: (suspend (MarketHeadline) -> String)? = null,
    countdownSecondsFlow: StateFlow<Int> = remember { MutableStateFlow(15) },
    systemTelemetryFlow: StateFlow<AppSystemTelemetrySnapshot> = remember { MutableStateFlow(AppSystemTelemetrySnapshot()) },
    liveLearningStateFlow: StateFlow<LiveLearningSessionState> = remember { MutableStateFlow(LiveLearningSessionState()) },
    cloudBackupStatusFlow: StateFlow<CloudBackupStatusSnapshot> = remember { MutableStateFlow(CloudBackupStatusSnapshot()) },
    processLogsFlow: StateFlow<List<AppProcessLogEntry>> = remember { MutableStateFlow(emptyList()) },
    selfHealReportFlow: StateFlow<MetaSelfHealReport?> = remember { MutableStateFlow(null) },
    onOpenSettings: () -> Unit = {},
    onStartGoogleSignIn: ((android.content.Context) -> Unit)? = null,
    onGoogleSignInSuccess: () -> Unit = {},
    onGoogleSignInError: (String) -> Unit = {},
    onBackupToCloud: () -> Unit = {},
    onRestoreFromCloud: () -> Unit = {},
    onSignOutCloud: () -> Unit = {},
    onClearTempCache: () -> Unit = {},
    onRunLearningNow: () -> Unit = {},
    onRunSelfHealAudit: () -> Unit = {},
    onRunSelfHealFaultTest: () -> Unit = {},
    onClearExecutionLogs: () -> Unit = {},
    onSynthesizeAlgo: () -> Unit = {},
    holdingsSummary: HoldingsHistoricalSummary = HoldingsHistoricalSummary(),
    goldSummary: com.example.domain.GoldPortfolioSummary? = null,
    adaptiveBlueprint: com.example.domain.AdaptiveUxLayoutBlueprint = com.example.domain.AdaptiveUxLayoutBlueprint.Default,
    onOpenPortfolio: () -> Unit = {},
    onOpenPortfolioSubTab: (Int?) -> Unit = { onOpenPortfolio() },
    onOpenCalculator: () -> Unit = {},
    onQuickAddHolding: () -> Unit = {},
    psychologyProfile: com.example.domain.UserPsychologyProfile = com.example.domain.UserPsychologyProfile(),
    onOpenPsychology: () -> Unit = {},
    onReopenFirstLaunchPopup: () -> Unit = {},
    hasCompletedFirstLaunchOnboarding: Boolean? = null,
    gemmaBackgroundStateFlow: StateFlow<com.example.domain.GemmaBackgroundState> = remember { MutableStateFlow(com.example.domain.GemmaBackgroundState()) },
    onToggleGemmaBackgroundEnabled: (Boolean) -> Unit = {},
    onToggleGemmaBackgroundRole: (com.example.domain.GemmaBackgroundRole, Boolean) -> Unit = { _, _ -> },
    onRunGemmaBackgroundNow: () -> Unit = {},
    onSelectLiquidGlassMode: (com.example.ui.theme.LiquidGlassMode) -> Unit = {},
    onToggleLiquidGlassRefraction: (Boolean) -> Unit = {},
    onToggleReduceTransparency: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val isId = state.language == AppLanguage.ID
    val haptics = rememberTactileHaptics()
    val tpColors = TradePulseTheme.colors
    var previewHeadline by remember { mutableStateOf<MarketHeadline?>(null) }
    var isSearchExpanded by remember { mutableStateOf(false) }
    var isSettingsOpen by rememberSaveable { mutableStateOf(false) }
    var selectedSectionTab by rememberSaveable { mutableStateOf(MarketsSectionTab.GLOBAL_SUMMARY) }
    val showSearchPanel = isSearchExpanded || state.searchQuery.isNotBlank()

    // Scroll-direction-aware header state (Pasar tab only): hides on scroll down, returns immediately on scroll up anywhere
    var isHeaderVisible by remember { mutableStateOf(true) }
    var scrollAccumulator by remember { mutableFloatStateOf(0f) }
    val isAtListTop by remember(listState) {
        androidx.compose.runtime.derivedStateOf {
            listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset <= 18
        }
    }

    LaunchedEffect(isAtListTop) {
        if (isAtListTop) {
            isHeaderVisible = true
            onScrollChromeVisibilityChange?.invoke(true)
            scrollAccumulator = 0f
        }
    }

    val headerScrollConnection = remember(listState, showSearchPanel) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val dy = available.y
                if (kotlin.math.abs(dy) > 0.5f) {
                    if ((dy < 0f && scrollAccumulator > 0f) || (dy > 0f && scrollAccumulator < 0f)) {
                        scrollAccumulator = 0f
                    }
                    scrollAccumulator += dy
                    if (scrollAccumulator < -16f && !showSearchPanel &&
                        (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 30)
                    ) {
                        isHeaderVisible = false
                        onScrollChromeVisibilityChange?.invoke(false)
                        scrollAccumulator = 0f
                    } else if (scrollAccumulator > 14f) {
                        isHeaderVisible = true
                        onScrollChromeVisibilityChange?.invoke(true)
                        scrollAccumulator = 0f
                    }
                }
                return Offset.Zero
            }
        }
    }

    // Collapsible category groups when viewing "Semua" (ALL)
    val collapsedGroups = remember { mutableStateMapOf<String, Boolean>() }

    val groupedMarkets = remember(
        marketAssets,
        state.selectedFilter,
        tpColors.isDark,
        adaptiveBlueprint.autoAdaptationEnabled,
        adaptiveBlueprint.preferredDefaultFilter,
        adaptiveBlueprint.topStocks
    ) {
        if (state.selectedFilter != MarketCategoryFilter.ALL) {
            emptyList()
        } else {
            val stockAffinityRank = if (adaptiveBlueprint.autoAdaptationEnabled) {
                adaptiveBlueprint.topStocks.withIndex().associate { (i, rec) -> rec.tvSymbol to i }
            } else {
                emptyMap()
            }
            fun prioritize(list: List<ResolvedAsset>): List<ResolvedAsset> {
                if (stockAffinityRank.isEmpty()) return list
                return list.sortedBy { stockAffinityRank[it.tvSymbol] ?: Int.MAX_VALUE }
            }

            val baseGroups = listOf(
                MarketAssetGroup(
                    id = "us_stocks",
                    titleId = "Saham Global (AS)",
                    titleEn = "US Equities",
                    accent = tpColors.blueAccent,
                    assets = prioritize(marketAssets.filter { it.category == AssetCategory.US_STOCK })
                ),
                MarketAssetGroup(
                    id = "crypto",
                    titleId = "Aset Kripto (24/7)",
                    titleEn = "Crypto Assets (24/7)",
                    accent = if (tpColors.isDark) Color(0xFFBF5AF2) else Color(0xFF8B5CF6),
                    assets = prioritize(marketAssets.filter { it.category == AssetCategory.CRYPTO })
                ),
                MarketAssetGroup(
                    id = "commodities",
                    titleId = "Emas & Komoditas Global",
                    titleEn = "Global Gold & Commodities",
                    accent = tpColors.amberAccent,
                    assets = prioritize(marketAssets.filter { it.category == AssetCategory.FUTURES })
                ),
                MarketAssetGroup(
                    id = "indices_fx",
                    titleId = "Indeks Global & Forex",
                    titleEn = "Global Indices & Forex",
                    accent = if (tpColors.isDark) Color(0xFF38BDF8) else Color(0xFF0EA5E9),
                    assets = prioritize(
                        marketAssets.filter {
                            it.category == AssetCategory.INDEX || it.category == AssetCategory.FOREX
                        }
                    )
                ),
                MarketAssetGroup(
                    id = "idx_stocks",
                    titleId = "Saham Indonesia (IDX)",
                    titleEn = "Indonesia Stocks (IDX)",
                    accent = tpColors.greenAccent,
                    assets = prioritize(marketAssets.filter { it.category == AssetCategory.IDX_STOCK })
                )
            ).filter { it.assets.isNotEmpty() }

            if (!adaptiveBlueprint.autoAdaptationEnabled) {
                baseGroups
            } else {
                val preferredGroupId = when (adaptiveBlueprint.preferredDefaultFilter) {
                    "IDX_STOCK" -> "idx_stocks"
                    "US_STOCK" -> "us_stocks"
                    "CRYPTO" -> "crypto"
                    "GOLD_COMMODITIES" -> "commodities"
                    "MACRO" -> "indices_fx"
                    else -> null
                }
                if (preferredGroupId == null) {
                    baseGroups
                } else {
                    baseGroups.sortedBy { if (it.id == preferredGroupId) 0 else 1 }
                }
            }
        }
    }

    PullToRefreshHapticEffect(isRefreshing = state.isRefreshing, haptics = haptics)

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isLandscapeGrid = maxWidth >= 600.dp
        val assetGridColumns = when {
            maxWidth >= 960.dp -> 3
            maxWidth >= 600.dp -> 2
            else -> 1
        }
        val isCompactLandscape = maxWidth > maxHeight && minOf(maxWidth, maxHeight) < 600.dp
        val adaptive = TradePulseTheme.adaptive
        val horizPad = adaptive.horizontalPaddingDp.dp
        val bodyStartPad = maxOf(horizPad, sideRailClearanceDp)

        IosPullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = {
                haptics.refreshTrigger()
                onRefresh()
            },
            respectStatusBarInset = true,
            indicatorTopOffset = 66.dp,
            modifier = Modifier.fillMaxSize()
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .nestedScroll(headerScrollConnection),
                contentPadding = PaddingValues(bottom = if (isCompactLandscape) 86.dp else 104.dp)
            ) {
                // 0. Reserve top space under the floating scroll-aware Trade Pulse header
                item(key = "markets_header_spacer") {
                    Spacer(
                        modifier = Modifier
                            .statusBarsPadding()
                            .height(64.dp)
                    )
                }

                // 1. Native Smooth Live Ticker Tape (always pinned at top)
                item(key = "live_ticker_tape") {
                    LiveTickerTape(
                        assets = tickerAssets,
                        snapshots = state.snapshots,
                        currency = state.currency,
                        usdToIdrRate = state.usdToIdrRate,
                        onSelectAsset = onSelectAsset,
                        isParentScrolling = listState.isScrollInProgress
                    )
                }

                // 2. All-Blue Apple HIG Persistent Holdings Summary Hero Card (always pinned on top)
                item(key = "persistent_holdings_summary") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = bodyStartPad, end = horizPad, top = 6.dp, bottom = 2.dp)
                    ) {
                        PersistentHoldingsSummaryWidget(
                            summary = holdingsSummary,
                            currency = state.currency,
                            usdToIdrRate = state.usdToIdrRate,
                            language = state.language,
                            onOpenPortfolio = onOpenPortfolio,
                            onQuickAddHolding = onQuickAddHolding,
                            onSelectAsset = onSelectAsset,
                            goldSummary = goldSummary,
                            onOpenGoldTab = { onOpenPortfolioSubTab(5) }
                        )
                    }
                }

                // 3. Minimal-Scroll 3 Detached Floating Liquid Glass Sub-Tabs (Ringkasan Global | Pasar Dunia & Aset | Berita Ber-Tab)
                item(key = "markets_section_subtabs") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = bodyStartPad, end = horizPad, top = 4.dp, bottom = 4.dp)
                            .horizontalScroll(rememberScrollState())
                            .testTag("markets_section_tab_bar"),
                        horizontalArrangement = Arrangement.spacedBy(9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MarketsSectionTab.entries.forEach { tab ->
                            val isSelected = selectedSectionTab == tab
                            val label = if (isId) tab.labelId else tab.labelEn
                            LiquidGlassChromeSurface(
                                shape = CircleShape,
                                cornerRadius = 50.dp,
                                elevation = if (isSelected) 7.dp else 4.dp,
                                tintColor = if (isSelected) tpColors.blueAccent else null,
                                contentAlignment = Alignment.Center,
                                onClick = {
                                    if (selectedSectionTab != tab) {
                                        haptics.selectionTick()
                                        selectedSectionTab = tab
                                    }
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag(tab.tag)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .then(
                                            if (isSelected) {
                                                Modifier.background(
                                                    Brush.verticalGradient(
                                                        if (tpColors.isDark) {
                                                            listOf(Color(0xFF42A8FF), Color(0xFF0A84FF), Color(0xFF0058CC))
                                                        } else {
                                                            listOf(Color(0xFF3DA6FF), Color(0xFF007AFF), Color(0xFF0055D4))
                                                        }
                                                    ),
                                                    CircleShape
                                                )
                                            } else {
                                                Modifier
                                            }
                                        )
                                        .padding(horizontal = 16.dp, vertical = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontSize = 12.5.sp,
                                            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                            color = if (isSelected) Color.White else tpColors.textPrimary
                                        ),
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    if (tab == MarketsSectionTab.NEWS_FEED && state.headlines.isNotEmpty()) {
                                        Box(
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(
                                                    if (isSelected) Color.White.copy(alpha = 0.24f) else tpColors.blueSoft
                                                )
                                                .padding(horizontal = 6.dp, vertical = 1.dp)
                                        ) {
                                            Text(
                                                text = "${state.headlines.size}",
                                                style = TabularMonoTextStyle.copy(
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (isSelected) Color.White else tpColors.blueAccent
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 4. Active Sub-Tab Content (Zero Long-Scroll Fatigue)
                when (selectedSectionTab) {
                    MarketsSectionTab.GLOBAL_SUMMARY -> {
                        item(key = "global_markets_dashboard") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = bodyStartPad, end = horizPad, top = 6.dp, bottom = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(adaptive.sectionSpacingDp.dp)
                            ) {
                                GlobalMarketsDashboardCard(
                                    cachedSnapshots = cachedSnapshots,
                                    liveSnapshots = state.snapshots,
                                    headlines = state.headlines,
                                    sentimentState = state.sentimentState,
                                    currency = state.currency,
                                    usdToIdrRate = state.usdToIdrRate,
                                    language = state.language,
                                    onSelectAsset = onSelectAsset,
                                    onRefreshSentiment = onRefreshSentiment,
                                    holdingsSummaryWidget = null
                                )
                            }
                        }

                        item(key = "markets_psychology_pulse") {
                            val psychAccent = if (tpColors.isDark) com.example.ui.theme.ApplePurpleDark else Color(0xFF8B5CF6)
                            val psychStatusGreen = if (tpColors.isDark) Color(0xFF34D399) else Color(0xFF10B981)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = bodyStartPad, end = horizPad, top = 4.dp, bottom = 8.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = psychAccent.copy(alpha = if (tpColors.isDark) 0.14f else 0.08f),
                                    border = BorderStroke(0.75.dp, psychAccent.copy(alpha = 0.28f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            haptics.tap()
                                            onOpenPsychology()
                                        }
                                        .testTag("markets_psychology_status_card")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 11.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(32.dp)
                                                .clip(CircleShape)
                                                .background(psychAccent.copy(alpha = 0.18f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Psychology,
                                                contentDescription = null,
                                                tint = psychAccent,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = if (psychologyProfile.isCalibrated) {
                                                    if (isId) {
                                                        "${psychologyProfile.archetype.titleId} • Kesiapan ${psychologyProfile.readinessScore}/100"
                                                    } else {
                                                        "${psychologyProfile.archetype.titleEn} • Readiness ${psychologyProfile.readinessScore}/100"
                                                    }
                                                } else {
                                                    if (isId) {
                                                        "Analisis Psikologi & Kuis Prediksi (${psychologyProfile.answeredCount}/8)"
                                                    } else {
                                                        "Cognitive Psychology & Prediction Quiz (${psychologyProfile.answeredCount}/8)"
                                                    }
                                                },
                                                style = MaterialTheme.typography.labelMedium.copy(
                                                    fontWeight = FontWeight.Bold,
                                                    color = tpColors.textPrimary
                                                ),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = if (isId) psychologyProfile.dominantBlindSpotId else psychologyProfile.dominantBlindSpotEn,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontSize = 10.5.sp,
                                                    color = if (psychologyProfile.isCalibrated) psychStatusGreen else tpColors.textSecondary
                                                ),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        AppleChevronRightIcon(tint = tpColors.textMuted)
                                    }
                                }
                            }
                        }
                    }

                    MarketsSectionTab.MARKETS_AND_ASSETS -> {
                        item(key = "markets_header") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        start = bodyStartPad,
                                        end = horizPad,
                                        top = 6.dp,
                                        bottom = 6.dp
                                    ),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                ApplePartSectionHeader(
                                    partTag = if (isId) "DAFTAR PANTAUAN PASAR" else "GLOBAL WATCHLIST",
                                    title = if (isId) "Pasar Dunia & Aset" else "Global Markets & Assets",
                                    trailingContent = {
                                        Box(
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(tpColors.subtleSurface)
                                                .padding(horizontal = 10.dp, vertical = 5.dp)
                                        ) {
                                            Text(
                                                text = "USD/IDR ${PriceFormatter.formatIdr(state.usdToIdrRate, compact = false)}",
                                                style = TabularMonoTextStyle.copy(
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = tpColors.textMuted
                                                )
                                            )
                                        }
                                    }
                                )

                                // WWDC25 Translucent Capsule Category Bar
                                MarketCategoryTabBar(
                                    selectedFilter = state.selectedFilter,
                                    isId = isId,
                                    onSelectCategory = { filter ->
                                        haptics.selectionTick()
                                        onSelectCategory(filter)
                                    }
                                )
                            }
                        }

                        // Cold-Start Skeleton Loading State
                        val isColdHydrating = state.isRefreshing && state.snapshots.isEmpty() && cachedSnapshots.isEmpty()
                        if (isColdHydrating && marketAssets.isEmpty()) {
                            items(count = 4, key = { "market_skeleton_$it" }) {
                                Box(modifier = Modifier.padding(start = bodyStartPad, end = horizPad, top = 4.dp, bottom = 4.dp)) {
                                    AppleAssetRowSkeleton()
                                }
                            }
                        }

                        if (state.selectedFilter == MarketCategoryFilter.ALL && groupedMarkets.isNotEmpty()) {
                            groupedMarkets.forEach { group ->
                                val isCollapsed = collapsedGroups[group.id] == true
                                item(key = "group_header_${group.id}") {
                                    MarketGroupHeaderRow(
                                        title = if (isId) group.titleId else group.titleEn,
                                        count = group.assets.size,
                                        accent = group.accent,
                                        isCollapsed = isCollapsed,
                                        startPadding = bodyStartPad,
                                        endPadding = horizPad,
                                        onToggle = {
                                            haptics.selectionTick()
                                            collapsedGroups[group.id] = !isCollapsed
                                        }
                                    )
                                }
                                if (!isCollapsed) {
                                    if (assetGridColumns >= 2) {
                                        val rows = group.assets.chunked(assetGridColumns)
                                        items(
                                            items = rows,
                                            key = { row -> "${group.id}_row_${row.first().tvSymbol}" }
                                        ) { rowItems ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(start = bodyStartPad, end = horizPad, top = 3.5.dp, bottom = 3.5.dp),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                rowItems.forEach { asset ->
                                                    MarketListCard(
                                                        asset = asset,
                                                        snapshot = state.snapshots[asset.tvSymbol] ?: cachedSnapshots[asset.tvSymbol],
                                                        currency = state.currency,
                                                        usdToIdrRate = state.usdToIdrRate,
                                                        onClick = { onSelectAsset(asset) },
                                                        modifier = Modifier.weight(1f),
                                                        isSelected = state.selectedAssetTvSymbol == asset.tvSymbol
                                                    )
                                                }
                                                repeat((assetGridColumns - rowItems.size).coerceAtLeast(0)) {
                                                    Spacer(Modifier.weight(1f))
                                                }
                                            }
                                        }
                                    } else {
                                        val groupLastIdx = group.assets.lastIndex
                                        itemsIndexed(
                                            items = group.assets,
                                            key = { _, asset -> "group_${group.id}_${asset.tvSymbol}" },
                                            contentType = { _, _ -> "market_asset_row" }
                                        ) { idx, asset ->
                                            val isFirst = idx == 0
                                            val isLast = idx == groupLastIdx
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(
                                                        start = bodyStartPad,
                                                        end = horizPad,
                                                        top = if (isFirst) 2.dp else 0.dp,
                                                        bottom = if (isLast) 2.dp else 0.dp
                                                    )
                                            ) {
                                                com.example.ui.components.AppleInsetGroupedRowContainer(
                                                    isFirst = isFirst,
                                                    isLast = isLast,
                                                    cornerRadius = ConcentricTokens.CardRadius,
                                                    ambientTint = if (isFirst) group.accent.copy(alpha = 0.65f) else null
                                                ) {
                                                    MarketAssetRowContent(
                                                        asset = asset,
                                                        snapshot = state.snapshots[asset.tvSymbol] ?: cachedSnapshots[asset.tvSymbol],
                                                        currency = state.currency,
                                                        usdToIdrRate = state.usdToIdrRate,
                                                        onClick = { onSelectAsset(asset) },
                                                        isSelected = state.selectedAssetTvSymbol == asset.tvSymbol
                                                    )
                                                    if (!isLast) {
                                                        AppleInsetHairlineDivider(startIndent = 64.dp, endIndent = 14.dp)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            if (assetGridColumns >= 2) {
                                val rows = marketAssets.chunked(assetGridColumns)
                                items(
                                    items = rows,
                                    key = { row -> "row_${row.first().tvSymbol}" }
                                ) { rowItems ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = bodyStartPad, end = horizPad, top = 3.5.dp, bottom = 3.5.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        rowItems.forEach { asset ->
                                            MarketListCard(
                                                asset = asset,
                                                snapshot = state.snapshots[asset.tvSymbol] ?: cachedSnapshots[asset.tvSymbol],
                                                currency = state.currency,
                                                usdToIdrRate = state.usdToIdrRate,
                                                onClick = { onSelectAsset(asset) },
                                                modifier = Modifier.weight(1f),
                                                isSelected = state.selectedAssetTvSymbol == asset.tvSymbol
                                            )
                                        }
                                        repeat((assetGridColumns - rowItems.size).coerceAtLeast(0)) {
                                            Spacer(Modifier.weight(1f))
                                        }
                                    }
                                }
                            } else if (marketAssets.isNotEmpty()) {
                                val filteredLastIdx = marketAssets.lastIndex
                                itemsIndexed(
                                    items = marketAssets,
                                    key = { _, asset -> "filtered_${state.selectedFilter.name}_${asset.tvSymbol}" },
                                    contentType = { _, _ -> "market_asset_row" }
                                ) { idx, asset ->
                                    val isFirst = idx == 0
                                    val isLast = idx == filteredLastIdx
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(
                                                start = bodyStartPad,
                                                end = horizPad,
                                                top = if (isFirst) 4.dp else 0.dp,
                                                bottom = if (isLast) 4.dp else 0.dp
                                            )
                                    ) {
                                        com.example.ui.components.AppleInsetGroupedRowContainer(
                                            isFirst = isFirst,
                                            isLast = isLast,
                                            cornerRadius = ConcentricTokens.CardRadius
                                        ) {
                                            MarketAssetRowContent(
                                                asset = asset,
                                                snapshot = state.snapshots[asset.tvSymbol] ?: cachedSnapshots[asset.tvSymbol],
                                                currency = state.currency,
                                                usdToIdrRate = state.usdToIdrRate,
                                                onClick = { onSelectAsset(asset) },
                                                isSelected = state.selectedAssetTvSymbol == asset.tvSymbol
                                            )
                                            if (!isLast) {
                                                AppleInsetHairlineDivider(startIndent = 64.dp, endIndent = 14.dp)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    MarketsSectionTab.NEWS_FEED -> {
                        item(key = "headlines_section") {
                            CleanHeadlinesCard(
                                title = if (isId) "Berita & Analisis Terkini" else "Market & Global News Feed",
                                headlines = state.headlines,
                                selectedTopic = state.selectedNewsTopic,
                                sortOrder = state.newsSortOrder,
                                isLoadingTopic = state.isLoadingTopicNews,
                                isId = isId,
                                onSelectTopic = onSelectNewsTopic,
                                onSelectSort = onSelectNewsSort,
                                onRefreshTopic = onRefreshTopicNews,
                                onHeadlineClick = { headline -> previewHeadline = headline },
                                modifier = Modifier.padding(start = bodyStartPad, end = horizPad, top = 6.dp, bottom = 12.dp)
                            )
                        }
                    }
                }
            }

            // Floating scroll-aware Trade Pulse header (Pasar tab): hides on scroll down unless Search or Settings is open
            AnimatedVisibility(
                visible = isHeaderVisible || showSearchPanel || isSettingsOpen,
                enter = slideInVertically(animationSpec = tween(240)) { -it } + fadeIn(tween(200)),
                exit = slideOutVertically(animationSpec = tween(210)) { -it } + fadeOut(tween(160)),
                modifier = Modifier.align(Alignment.TopCenter)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .imePadding()
                ) {
                    LiquidGlassHeader(
                        isLiveEnabled = state.isLiveEnabled,
                        isRefreshing = state.isRefreshing,
                        isSearchActive = showSearchPanel,
                        language = state.language,
                        currency = state.currency,
                        themeMode = state.themeMode,
                        onToggleSearch = {
                            if (showSearchPanel) {
                                focusManager.clearFocus()
                                isSearchExpanded = false
                                onClearSearch()
                            } else {
                                isSearchExpanded = true
                            }
                        },
                        onToggleLive = onToggleLive,
                        onToggleLanguage = onToggleLanguage,
                        onToggleCurrency = onToggleCurrency,
                        onSelectThemeMode = onSelectThemeMode,
                        countdownSecondsFlow = countdownSecondsFlow,
                        systemTelemetryFlow = systemTelemetryFlow,
                        liveLearningStateFlow = liveLearningStateFlow,
                        cloudBackupStatusFlow = cloudBackupStatusFlow,
                        processLogsFlow = processLogsFlow,
                        selfHealReportFlow = selfHealReportFlow,
                        isSettingsOpen = isSettingsOpen,
                        onSettingsOpenChange = { isSettingsOpen = it },
                        onOpenSettings = onOpenSettings,
                        onStartGoogleSignIn = onStartGoogleSignIn,
                        onGoogleSignInSuccess = onGoogleSignInSuccess,
                        onGoogleSignInError = onGoogleSignInError,
                        onBackupToCloud = onBackupToCloud,
                        onRestoreFromCloud = onRestoreFromCloud,
                        onSignOutCloud = onSignOutCloud,
                        onClearTempCache = onClearTempCache,
                        onRunLearningNow = onRunLearningNow,
                        onRunSelfHealAudit = onRunSelfHealAudit,
                        onRunSelfHealFaultTest = onRunSelfHealFaultTest,
                        onClearExecutionLogs = onClearExecutionLogs,
                        onSynthesizeAlgo = onSynthesizeAlgo,
                        gemmaBackgroundStateFlow = gemmaBackgroundStateFlow,
                        onToggleGemmaBackgroundEnabled = onToggleGemmaBackgroundEnabled,
                        onToggleGemmaBackgroundRole = onToggleGemmaBackgroundRole,
                        onRunGemmaBackgroundNow = onRunGemmaBackgroundNow,
                        liquidGlassMode = state.liquidGlassMode,
                        liquidGlassRefraction = state.liquidGlassRefraction,
                        reduceTransparency = state.reduceTransparency,
                        onSelectLiquidGlassMode = onSelectLiquidGlassMode,
                        onToggleLiquidGlassRefraction = onToggleLiquidGlassRefraction,
                        onToggleReduceTransparency = onToggleReduceTransparency
                    )

                    AnimatedVisibility(
                        visible = showSearchPanel,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = bodyStartPad, end = horizPad, top = 6.dp, bottom = 6.dp),
                            contentAlignment = Alignment.TopCenter
                        ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 640.dp)
                        ) {
                            LiquidGlassChromeSurface(
                                shape = RoundedCornerShape(28.dp),
                                cornerRadius = 28.dp,
                                elevation = 12.dp,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                OutlinedTextField(
                                    value = state.searchQuery,
                                    onValueChange = onSearchQueryChange,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("universal_search_input"),
                                    placeholder = {
                                        Text(
                                            text = if (isId) {
                                                "Cari saham, crypto, IDX, forex (cth: LLY, BBCA, BTC)..."
                                            } else {
                                                "Search global stocks, crypto, IDX, forex (LLY, BBCA, BTC)..."
                                            },
                                            style = MaterialTheme.typography.bodyMedium.copy(color = tpColors.textSubtle),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Search,
                                            contentDescription = null,
                                            tint = tpColors.blueAccent
                                        )
                                    },
                                    trailingIcon = {
                                        when {
                                            state.isSearching -> AppleShimmerPill(
                                                width = 22.dp,
                                                height = 22.dp
                                            )
                                            else -> IconButton(
                                                onClick = {
                                                    haptics.tap()
                                                    focusManager.clearFocus()
                                                    isSearchExpanded = false
                                                    onClearSearch()
                                                },
                                                modifier = Modifier.testTag("clear_search_button")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Close,
                                                    contentDescription = "Clear search",
                                                    tint = tpColors.textMuted
                                                )
                                            }
                                        }
                                    },
                                    singleLine = true,
                                    shape = RoundedCornerShape(28.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = tpColors.textPrimary,
                                        unfocusedTextColor = tpColors.textPrimary,
                                        focusedContainerColor = Color.Transparent,
                                        unfocusedContainerColor = Color.Transparent,
                                        focusedBorderColor = Color.Transparent,
                                        unfocusedBorderColor = Color.Transparent,
                                        cursorColor = tpColors.blueAccent
                                    )
                                )
                            }

                            // Universal Search Dropdown Results inside Scrollable Liquid Glass Panel
                            if (state.searchQuery.isNotBlank() && state.searchResults.isNotEmpty()) {
                                Spacer(Modifier.height(8.dp))
                                LiquidGlassChromeSurface(
                                    shape = RoundedCornerShape(22.dp),
                                    cornerRadius = 22.dp,
                                    elevation = 14.dp,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 14.dp, vertical = 8.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = if (isId) {
                                                    "${state.searchResults.size} hasil ditemukan"
                                                } else {
                                                    "${state.searchResults.size} matches found"
                                                },
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = tpColors.textMuted
                                                )
                                            )
                                            if (state.searchResults.size > 4) {
                                                Text(
                                                    text = if (isId) "Gulir ke bawah" else "Scroll for more",
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        color = tpColors.blueAccent
                                                    )
                                                )
                                            }
                                        }
                                        AppleInsetHairlineDivider(startIndent = 14.dp, endIndent = 14.dp)

                                        LazyColumn(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(max = 360.dp)
                                                .testTag("universal_search_results_list"),
                                            contentPadding = PaddingValues(bottom = 6.dp)
                                        ) {
                                            itemsIndexed(
                                                items = state.searchResults,
                                                key = { idx, item -> "${item.tvSymbol}_$idx" }
                                            ) { index, item ->
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .heightIn(min = 56.dp)
                                                        .testTag("search_result_${item.symbol}")
                                                        .clickable {
                                                            haptics.tap()
                                                            focusManager.clearFocus()
                                                            isSearchExpanded = false
                                                            onSelectAsset(item)
                                                        }
                                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    AssetLogoAvatar(asset = item, size = 40.dp)
                                                    Spacer(Modifier.width(10.dp))
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                                            Text(
                                                                text = item.symbol,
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
                                                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                                                            ) {
                                                                Text(
                                                                    text = item.exchange,
                                                                    style = TabularMonoTextStyle.copy(
                                                                        fontSize = 9.5.sp,
                                                                        fontWeight = FontWeight.Bold,
                                                                        color = tpColors.blueOnSoft
                                                                    )
                                                                )
                                                            }
                                                        }
                                                        Text(
                                                            text = item.displayName,
                                                            style = MaterialTheme.typography.bodySmall.copy(color = tpColors.textMuted),
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                    AppleChevronRightIcon(
                                                        tint = tpColors.textSubtle,
                                                        size = 14.dp,
                                                        strokeWidthDp = 1.9.dp
                                                    )
                                                }
                                                if (index < state.searchResults.lastIndex) {
                                                    AppleInsetHairlineDivider(startIndent = 64.dp, endIndent = 14.dp)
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
    }

    previewHeadline?.let { selected ->
        NewsPreviewDialog(
            headline = selected,
            symbolLabel = selected.relatedSymbol.ifBlank { if (isId) "Pasar" else "Market" },
            language = state.language,
            onFetchRichExcerpt = onFetchHeadlineExcerpt,
            onResolveDirectUrl = onResolveDirectUrl,
            onAnalyzeInResearch = null,
            onOpenFullArticle = { url ->
                com.example.domain.AppUpdateCheckerEngine.openSafeExternalHttpsUrl(context, url)
            },
            onDismiss = { previewHeadline = null }
        )
    }
}

@Composable
private fun MarketCategoryTabBar(
    selectedFilter: MarketCategoryFilter,
    isId: Boolean,
    onSelectCategory: (MarketCategoryFilter) -> Unit
) {
    val tpColors = TradePulseTheme.colors
    val haptics = rememberTactileHaptics()

    // Apple HIG 2026 Detached Floating Liquid Glass Category Pills (individually separated, never fused)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(vertical = 2.dp)
            .testTag("markets_category_tab_bar"),
        horizontalArrangement = Arrangement.spacedBy(9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        MarketCategoryFilter.entries.forEach { filter ->
            val isSelected = filter == selectedFilter
            val dotColor = when (filter) {
                MarketCategoryFilter.US_STOCK -> AppleSystemBlue
                MarketCategoryFilter.CRYPTO -> Color(0xFF8B5CF6)
                MarketCategoryFilter.GOLD_COMMODITIES -> AppleAmber
                MarketCategoryFilter.MACRO -> Color(0xFF0EA5E9)
                MarketCategoryFilter.IDX_STOCK -> AppleGreen
                MarketCategoryFilter.ALL -> tpColors.textMuted
            }

            LiquidGlassChromeSurface(
                shape = CircleShape,
                cornerRadius = 50.dp,
                elevation = if (isSelected) 7.dp else 4.dp,
                tintColor = if (isSelected) tpColors.blueAccent else null,
                contentAlignment = Alignment.Center,
                onClick = {
                    if (!isSelected) {
                        haptics.selectionTick()
                    }
                    onSelectCategory(filter)
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("filter_${filter.name}")
            ) {
                Row(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .then(
                            if (isSelected) {
                                Modifier.background(
                                    Brush.verticalGradient(
                                        if (tpColors.isDark) {
                                            listOf(Color(0xFF42A8FF), Color(0xFF0A84FF), Color(0xFF0058CC))
                                        } else {
                                            listOf(Color(0xFF3DA6FF), Color(0xFF007AFF), Color(0xFF0055D4))
                                        }
                                    ),
                                    CircleShape
                                )
                            } else {
                                Modifier
                            }
                        )
                        .padding(horizontal = 15.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.5.dp)
                            .clip(CircleShape)
                            .background(if (isSelected) Color.White else dotColor)
                    )
                    Spacer(Modifier.width(7.dp))
                    Text(
                        text = if (isId) filter.labelId else filter.labelEn,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 12.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                            color = if (isSelected) Color.White else tpColors.textPrimary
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

@Composable
private fun MarketGroupHeaderRow(
    title: String,
    count: Int,
    accent: Color,
    isCollapsed: Boolean,
    startPadding: Dp = TradePulseTheme.adaptive.horizontalPaddingDp.dp,
    endPadding: Dp = TradePulseTheme.adaptive.horizontalPaddingDp.dp,
    onToggle: () -> Unit
) {
    val tpColors = TradePulseTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = startPadding + 2.dp,
                end = endPadding + 2.dp,
                top = 12.dp,
                bottom = 2.dp
            )
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onToggle)
            .padding(horizontal = 6.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(accent)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = title.uppercase(),
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.55.sp,
                    color = tpColors.textMuted,
                    fontSize = 11.5.sp
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(tpColors.subtleSurface)
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text(
                    text = "$count",
                    style = TabularMonoTextStyle.copy(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = tpColors.textMuted
                    )
                )
            }
        }
        Icon(
            imageVector = if (isCollapsed) Icons.Rounded.ExpandMore else Icons.Rounded.ExpandLess,
            contentDescription = null,
            tint = tpColors.textMuted,
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
private fun newsTopicAccentColor(topic: NewsTopic): Color = when (topic) {
    NewsTopic.ALL -> AppleSystemBlue
    NewsTopic.MARKET_ANALYSIS -> AppleSystemBlue
    NewsTopic.TECH_TRENDS -> Color(0xFF6366F1)
    NewsTopic.GLOBAL_ECONOMICS -> Color(0xFF0EA5E9)
    NewsTopic.COMMODITIES_GOLD -> AppleAmber
    NewsTopic.CRYPTO_DIGITAL -> Color(0xFF8B5CF6)
}

@Composable
private fun CleanHeadlinesCard(
    title: String,
    headlines: List<MarketHeadline>,
    selectedTopic: NewsTopic,
    sortOrder: NewsSortOrder,
    isLoadingTopic: Boolean,
    isId: Boolean,
    onSelectTopic: (NewsTopic) -> Unit,
    onSelectSort: (NewsSortOrder) -> Unit,
    onRefreshTopic: () -> Unit,
    onHeadlineClick: (MarketHeadline) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = rememberTactileHaptics()
    val tpColors = TradePulseTheme.colors
    var expanded by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }

    val filteredHeadlines = remember(headlines, selectedTopic, sortOrder) {
        filterAndSortHeadlines(
            headlines = headlines,
            topic = selectedTopic,
            sortOrder = sortOrder
        )
    }
    val topicCounts = remember(headlines) {
        NewsTopic.entries.associateWith { topic ->
            if (topic == NewsTopic.ALL) headlines.size
            else headlines.count { it.topic == topic }
        }
    }
    val visibleItems = remember(filteredHeadlines, expanded) {
        if (expanded) filteredHeadlines else filteredHeadlines.take(5)
    }

    Ios3DCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("markets_news_feed_card"),
        cornerRadius = ConcentricTokens.HeroRadius,
        elevation = 8.dp
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp)) {
            // Header Row: Title + Count + Sort Dropdown + Refresh
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(tpColors.blueSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Newspaper,
                            contentDescription = null,
                            tint = tpColors.blueAccent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = tpColors.textPrimary,
                                fontSize = 14.5.sp
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isId) {
                                "${filteredHeadlines.size} artikel • ${if (selectedTopic == NewsTopic.ALL) "Semua topik" else selectedTopic.labelId}"
                            } else {
                                "${filteredHeadlines.size} articles • ${if (selectedTopic == NewsTopic.ALL) "All topics" else selectedTopic.labelEn}"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.5.sp,
                                color = tpColors.textMuted
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(Modifier.width(6.dp))

                // Sort Dropdown Pill + Refresh Action
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box {
                        Row(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("news_sort_button")
                                .clip(CircleShape)
                                .background(tpColors.subtleSurface)
                                .clickable {
                                    haptics.selectionTick()
                                    showSortMenu = true
                                }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SwapVert,
                                contentDescription = if (isId) "Urutkan berita" else "Sort news",
                                tint = tpColors.blueAccent,
                                modifier = Modifier.size(17.dp)
                            )
                            Text(
                                text = if (isId) sortOrder.labelId else sortOrder.labelEn,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = tpColors.textPrimary
                                ),
                                maxLines = 1
                            )
                        }

                        DropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false },
                            containerColor = tpColors.cardBg
                        ) {
                            NewsSortOrder.entries.forEach { order ->
                                val active = order == sortOrder
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = if (isId) order.labelId else order.labelEn,
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                                color = if (active) tpColors.blueAccent else tpColors.textPrimary
                                            )
                                        )
                                    },
                                    trailingIcon = if (active) {
                                        {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = null,
                                                tint = tpColors.blueAccent,
                                                modifier = Modifier.size(19.dp)
                                            )
                                        }
                                    } else null,
                                    onClick = {
                                        haptics.selectionTick()
                                        onSelectSort(order)
                                        showSortMenu = false
                                    },
                                    modifier = Modifier.testTag("news_sort_${order.name}")
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = {
                            haptics.tap()
                            onRefreshTopic()
                        },
                        enabled = !isLoadingTopic,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(tpColors.subtleSurface)
                            .testTag("refresh_topic_news_button")
                    ) {
                        if (isLoadingTopic) {
                            AppleShimmerPill(
                                width = 20.dp,
                                height = 20.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = if (isId) "Segarkan berita topik" else "Refresh topic news",
                                tint = tpColors.blueAccent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Detached Floating Liquid Glass Topic Filter Pills
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(vertical = 2.dp)
                    .testTag("news_topic_filter_bar"),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                NewsTopic.entries.forEach { topic ->
                    val isSelected = topic == selectedTopic
                    val count = topicCounts[topic] ?: 0
                    val accent = newsTopicAccentColor(topic)
                    LiquidGlassChromeSurface(
                        shape = CircleShape,
                        cornerRadius = 50.dp,
                        elevation = if (isSelected) 6.dp else 3.dp,
                        tintColor = if (isSelected) tpColors.blueAccent else null,
                        contentAlignment = Alignment.Center,
                        onClick = {
                            haptics.selectionTick()
                            expanded = false
                            onSelectTopic(topic)
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("news_topic_${topic.name}")
                    ) {
                        Row(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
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
                                .padding(horizontal = 13.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(if (isSelected) Color.White else accent)
                            )
                            Text(
                                text = if (isId) topic.labelId else topic.labelEn,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSelected) Color.White else tpColors.textPrimary
                                ),
                                maxLines = 1,
                                softWrap = false
                            )
                            if (count > 0) {
                                Text(
                                    text = "$count",
                                    style = TabularMonoTextStyle.copy(
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSelected) Color.White.copy(alpha = 0.88f) else tpColors.textMuted
                                    )
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            if (visibleItems.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(ConcentricTokens.TileRadius))
                        .background(tpColors.subtleSurface)
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (isLoadingTopic) {
                        repeat(3) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    AppleSkeletonBlock(
                                        modifier = Modifier
                                            .fillMaxWidth(0.42f)
                                            .height(10.dp),
                                        cornerRadius = 5.dp
                                    )
                                    AppleSkeletonBlock(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(14.dp),
                                        cornerRadius = 7.dp
                                    )
                                }
                                AppleSkeletonBlock(
                                    modifier = Modifier.size(54.dp),
                                    cornerRadius = 14.dp
                                )
                            }
                        }
                    }
                    Text(
                        text = if (isLoadingTopic) {
                            if (isId) "Memuat berita ${selectedTopic.labelId}..." else "Loading ${selectedTopic.labelEn} articles..."
                        } else {
                            if (isId) "Belum ada artikel untuk topik ${selectedTopic.labelId}." else "No articles found for ${selectedTopic.labelEn} yet."
                        },
                        style = MaterialTheme.typography.bodySmall.copy(color = tpColors.textMuted)
                    )
                    if (!isLoadingTopic) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(tpColors.blueAccent)
                                    .clickable {
                                        haptics.tap()
                                        onRefreshTopic()
                                    }
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = if (isId) "Muat Topik" else "Load Topic",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                )
                            }
                            if (selectedTopic != NewsTopic.ALL) {
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(tpColors.pillBg)
                                        .clickable {
                                            haptics.selectionTick()
                                            onSelectTopic(NewsTopic.ALL)
                                        }
                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = if (isId) "Semua Topik" else "All Topics",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            color = tpColors.textPrimary
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    visibleItems.forEachIndexed { idx, item ->
                        val topicAccent = newsTopicAccentColor(item.topic)
                        val (sentColor, sentBg, sentLabel) = when (item.sentiment) {
                            NewsSentiment.BULLISH -> Triple(tpColors.greenText, tpColors.greenSoft, "▲ Bullish")
                            NewsSentiment.BEARISH -> Triple(tpColors.redText, tpColors.redSoft, "▼ Bearish")
                            NewsSentiment.NEUTRAL -> Triple(tpColors.textMuted, tpColors.pillBg, if (isId) "● Netral" else "● Neutral")
                        }
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = tpColors.subtleSurface,
                            border = BorderStroke(0.5.dp, tpColors.cardBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("news_item_${idx}")
                                .clip(RoundedCornerShape(16.dp))
                                .clickable {
                                    haptics.tap()
                                    onHeadlineClick(item)
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    // Top Meta Row: Topic Pill + Sentiment Badge + Source & Time
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .background(topicAccent.copy(alpha = if (tpColors.isDark) 0.20f else 0.12f))
                                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                                            ) {
                                                Text(
                                                    text = if (isId) item.topic.labelId else item.topic.labelEn,
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        fontSize = 9.5.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = topicAccent
                                                    ),
                                                    maxLines = 1
                                                )
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .background(sentBg)
                                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                                            ) {
                                                Text(
                                                    text = sentLabel,
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        fontSize = 9.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = sentColor
                                                    ),
                                                    maxLines = 1
                                                )
                                            }
                                            if (item.source.isNotBlank()) {
                                                Text(
                                                    text = item.source,
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        fontSize = 10.sp,
                                                        color = tpColors.textSubtle
                                                    ),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        if (item.publishedTimeLabel.isNotBlank()) {
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                text = item.publishedTimeLabel,
                                                style = TabularMonoTextStyle.copy(
                                                    fontSize = 10.sp,
                                                    color = tpColors.textSubtle
                                                )
                                            )
                                        }
                                    }

                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            color = tpColors.textPrimary,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 13.5.sp,
                                            lineHeight = 18.sp
                                        ),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (item.excerpt.isNotBlank()) {
                                        Text(
                                            text = item.excerpt,
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                color = tpColors.textMuted,
                                                fontSize = 11.5.sp,
                                                lineHeight = 15.sp
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                NewsThumbnailImage(
                                    imageUrl = item.imageUrl,
                                    relatedSymbol = item.relatedSymbol,
                                    topic = item.topic,
                                    width = 64.dp,
                                    height = 64.dp,
                                    cornerRadius = 15.dp
                                )
                            }
                        }
                    }
                }
            }

            if (filteredHeadlines.size > 5) {
                Spacer(Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(tpColors.subtleSurface)
                        .clickable {
                            haptics.selectionTick()
                            expanded = !expanded
                        }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (expanded) {
                            if (isId) "Tampilkan Ringkas" else "Show Less"
                        } else {
                            if (isId) "Lihat Semua (${filteredHeadlines.size})" else "Show All (${filteredHeadlines.size})"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            color = tpColors.blueAccent
                        )
                    )
                }
            }
        }
    }
}
