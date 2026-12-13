package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Newspaper
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.TrendingDown
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.AiAssetSynthesis
import com.example.data.AiDataValidation
import com.example.data.AiValidationStatus
import com.example.data.AssetCategory
import com.example.data.ChartTimeframe
import com.example.data.LiveMarketScheduleTracker
import com.example.data.MarketAssetSnapshot
import com.example.data.MarketHeadline
import com.example.data.NewsSentiment
import com.example.data.NewsSortOrder
import com.example.data.NewsTopic
import com.example.data.ResolvedAsset
import com.example.data.filterAndSortHeadlines
import com.example.domain.CognitivePsychologyEngine
import com.example.domain.FearAndGreedZone
import com.example.domain.MarketCyclePhase
import com.example.domain.MarketRegime
import com.example.domain.PatternCategory
import com.example.domain.StrategyMode
import com.example.domain.TechnicalAnalysisResult
import com.example.domain.TradeDecision
import com.example.domain.UserPsychologyProfile
import com.example.ui.components.AiFlowAnimatedBorderOverlay
import com.example.ui.components.AiLiquidFlowLoadingBox
import com.example.ui.components.AppleAssetRowSkeleton
import com.example.ui.components.AppleCanvasAtmosphere
import com.example.ui.components.AppleShimmerPill
import com.example.ui.components.AppleShimmerTextLines
import com.example.ui.components.AppleSkeletonBlock
import com.example.ui.components.AssetChartSection
import com.example.ui.components.AssetLogoAvatar
import com.example.ui.components.Ios3DCard
import com.example.ui.components.Ios3DSubTile
import com.example.ui.components.IosPullToRefreshBox
import com.example.ui.components.LiquidGlassChromeSurface
import com.example.ui.components.NativeTechnicalGaugeCard
import com.example.ui.components.NewsPreviewDialog
import com.example.ui.components.NewsThumbnailImage
import com.example.ui.components.ScrollEdgeAtmosphereFade
import com.example.ui.components.TechnicalCardLayoutTokens
import com.example.ui.theme.AppleAmber
import com.example.ui.theme.AppleGreen
import com.example.ui.theme.ApplePurple
import com.example.ui.theme.AppleRed
import com.example.ui.theme.ConcentricTokens
import com.example.ui.theme.TabularMonoTextStyle
import com.example.ui.theme.TradePulseTheme
import com.example.ui.theme.rememberPrefersReducedMotion
import com.example.util.AppLanguage
import com.example.util.DisplayCurrency
import com.example.util.PriceFormatter
import com.example.util.PullToRefreshHapticEffect
import com.example.util.rememberTactileHaptics
import com.example.util.rememberTradePulseTts
import com.example.viewmodel.AiSynthesisUiState
import com.example.viewmodel.AssetDetailState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun AssetDetailScreen(
    detail: AssetDetailState,
    snapshot: MarketAssetSnapshot?,
    currency: DisplayCurrency,
    usdToIdrRate: Double,
    language: AppLanguage,
    strategyMode: StrategyMode,
    isWatchlisted: Boolean,
    onBack: () -> Unit,
    onRefreshDetail: () -> Unit,
    onRefreshNews: () -> Unit,
    onFetchHeadlineExcerpt: suspend (MarketHeadline) -> String,
    onSelectTimeframe: (ChartTimeframe) -> Unit,
    onSetTradingViewExpanded: (Boolean) -> Unit,
    onRefreshAi: () -> Unit,
    onToggleStrategyMode: () -> Unit = {},
    onToggleWatchlist: (ResolvedAsset) -> Unit,
    onAddToPortfolio: (ResolvedAsset, Double) -> Unit,
    modifier: Modifier = Modifier,
    isCandlestickStyle: Boolean = true,
    onToggleChartStyle: ((Boolean) -> Unit)? = null,
    onResolveDirectUrl: (suspend (MarketHeadline) -> String)? = null,
    onRefreshSchedule: (() -> Unit)? = null,
    priceAlertsForAsset: List<com.example.data.PriceAlertRule> = emptyList(),
    onAddPriceAlert: ((com.example.data.PriceAlertType, Double, String?) -> Unit)? = null,
    onTogglePriceAlert: ((String, Boolean) -> Unit)? = null,
    onDeletePriceAlert: ((String) -> Unit)? = null,
    onRunImmediateAlertCheck: (() -> Unit)? = null,
    chartDrawings: List<com.example.data.ChartDrawingObject> = emptyList(),
    onSaveChartDrawing: ((com.example.data.ChartDrawingType, Long, Double, Long, Double) -> Unit)? = null,
    onClearChartDrawings: (() -> Unit)? = null,
    onLogToJournal: ((ResolvedAsset, String, Double, Double?, Double, String, String?, com.example.domain.TradePsychologyTag, String, Int) -> Unit)? = null,
    psychologyProfile: UserPsychologyProfile = UserPsychologyProfile(),
    onAnalyzeTimesFmRisk: ((com.example.domain.candlestick.TimesFmForecastResponse) -> Unit)? = null
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val isId = language == AppLanguage.ID
    val haptics = rememberTactileHaptics()
    val tpColors = TradePulseTheme.colors
    val asset = detail.asset
    val analysis = detail.analysis
    val livePrice = snapshot?.lastPrice ?: analysis?.lastPrice ?: detail.chartCandles.lastOrNull()?.close
    val changePct = snapshot?.changePercent ?: analysis?.priceChangePercent
    val scheduleSnapshot by LiveMarketScheduleTracker.snapshot.collectAsStateWithLifecycle()
    val liveClockMillis = com.example.ui.components.rememberLiveMarketClockMillis()
    var previewHeadline by remember { mutableStateOf<MarketHeadline?>(null) }
    var selectedSection by remember(asset.tvSymbol) { mutableStateOf(DetailSectionTab.AI_INSIGHT) }
    var selectedTechnicalPart by remember(asset.tvSymbol) { mutableIntStateOf(0) }
    var showTopBarMarketStatusSheet by remember { mutableStateOf(false) }
    var showPriceAlertSheet by remember { mutableStateOf(false) }
    var showQuickJournalDialog by remember { mutableStateOf(false) }
    val activeEnabledAlertCount = remember(priceAlertsForAsset) { priceAlertsForAsset.count { it.enabled } }

    val backtestCandles = detail.dailyCandles.takeIf { it.size >= 40 } ?: detail.chartCandles
    val walkForwardReport by produceState<com.example.domain.WalkForwardBacktestReport?>(
        initialValue = null,
        key1 = asset.tvSymbol,
        key2 = backtestCandles.size
    ) {
        if (backtestCandles.size >= 20) {
            value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                com.example.domain.WalkForwardBacktestEngine.runWalkForwardValidation(
                    symbol = asset.symbol,
                    rawCandles = backtestCandles
                )
            }
        } else {
            value = null
        }
    }

    val detailSession = remember(asset.tvSymbol, liveClockMillis, scheduleSnapshot) {
        com.example.ui.components.MarketSessionHelper.getSessionStatus(
            asset = asset,
            nowMillis = liveClockMillis,
            scheduleSnapshot = scheduleSnapshot
        )
    }
    val unifiedTimingPlan = remember(analysis, walkForwardReport, detailSession, language) {
        analysis?.let {
            com.example.domain.UnifiedExecutionTimingEngine.evaluate(
                analysis = it,
                walkForwardReport = walkForwardReport,
                sessionStatus = detailSession,
                language = language
            )
        }
    }

    PullToRefreshHapticEffect(isRefreshing = detail.isRefreshingDetail, haptics = haptics)

    val activePriceScale = snapshot?.priceScale ?: 100

    fun fmtPrice(value: Double): String = PriceFormatter.formatPriceDisplay(
        price = value,
        isIdxStock = asset.category == AssetCategory.IDX_STOCK,
        isIndex = asset.category == AssetCategory.INDEX,
        isUsdIdr = asset.symbol == "USDIDR",
        currency = currency,
        usdToIdrRate = usdToIdrRate,
        compact = false,
        priceScale = activePriceScale,
        isGoldSpot = asset.symbol == "XAUUSD"
    )

    AppleCanvasAtmosphere(
        modifier = modifier.fillMaxSize()
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isLandscapeSplit = maxWidth > maxHeight || maxWidth >= 600.dp

            Column(
                modifier = Modifier.fillMaxSize()
            ) {
                // Floating WWDC25 Liquid Glass Navigation Header
                Box(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(
                                horizontal = 12.dp,
                                vertical = if (isLandscapeSplit) 4.dp else 8.dp
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        val topSessionStatus = remember(asset.tvSymbol, liveClockMillis, scheduleSnapshot) {
                            com.example.ui.components.MarketSessionHelper.getSessionStatus(asset, liveClockMillis, scheduleSnapshot)
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            LiquidGlassChromeSurface(
                                modifier = Modifier
                                    .size(if (isLandscapeSplit) 40.dp else 48.dp)
                                    .testTag("detail_back_button"),
                                shape = CircleShape,
                                cornerRadius = 24.dp,
                                elevation = 8.dp,
                                onClick = {
                                    haptics.tap()
                                    onBack()
                                }
                            ) {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                        contentDescription = if (isId) "Kembali" else "Back",
                                        tint = tpColors.textPrimary,
                                        modifier = Modifier.size(if (isLandscapeSplit) 18.dp else 21.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            AssetLogoAvatar(
                                asset = asset,
                                size = if (isLandscapeSplit) 32.dp else 42.dp
                            )
                            Spacer(Modifier.width(8.dp))
                            if (isLandscapeSplit) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = when (asset.symbol) {
                                            "USDIDR" -> "USD/IDR"
                                            "XAUUSD" -> "XAU/USD"
                                            "XAGUSD" -> "XAG/USD"
                                            else -> asset.symbol
                                        },
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.ExtraBold,
                                            color = tpColors.textPrimary,
                                            fontSize = 14.5.sp
                                        ),
                                        maxLines = 1
                                    )
                                    com.example.ui.components.TradingViewSessionLogo(
                                        phase = topSessionStatus.phase,
                                        size = 22.dp,
                                        modifier = Modifier.clickable {
                                            haptics.tap()
                                            showTopBarMarketStatusSheet = true
                                        }
                                    )
                                    Text(
                                        text = asset.displayName,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            color = tpColors.textMuted,
                                            fontSize = 11.5.sp
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            } else {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = when (asset.symbol) {
                                                "USDIDR" -> "USD/IDR"
                                                "XAUUSD" -> "XAU/USD"
                                                "XAGUSD" -> "XAG/USD"
                                                else -> asset.symbol
                                            },
                                            style = MaterialTheme.typography.titleMedium.copy(
                                                fontWeight = FontWeight.Bold,
                                                color = tpColors.textPrimary,
                                                fontSize = 17.sp
                                            ),
                                            maxLines = 1
                                        )
                                        com.example.ui.components.TradingViewSessionLogo(
                                            phase = topSessionStatus.phase,
                                            size = 25.dp,
                                            modifier = Modifier.clickable {
                                                haptics.tap()
                                                showTopBarMarketStatusSheet = true
                                            }
                                        )
                                    }
                                    Text(
                                        text = asset.displayName,
                                        style = MaterialTheme.typography.bodySmall.copy(color = tpColors.textMuted),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        // Right: Cohesive WWDC25 Liquid Glass Action Capsule
                        LiquidGlassChromeSurface(
                            shape = CircleShape,
                            cornerRadius = 24.dp,
                            elevation = 8.dp
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 3.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(
                                            width = if (isLandscapeSplit) 38.dp else 44.dp,
                                            height = if (isLandscapeSplit) 34.dp else 42.dp
                                        )
                                        .clip(CircleShape)
                                        .background(if (isWatchlisted) tpColors.blueSoft else Color.Transparent)
                                        .clickable {
                                            haptics.toggle(!isWatchlisted)
                                            onToggleWatchlist(asset)
                                        }
                                        .testTag("toggle_watchlist_button"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (isWatchlisted) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                        contentDescription = "Watchlist",
                                        tint = if (isWatchlisted) tpColors.blueAccent else tpColors.textMuted,
                                        modifier = Modifier.size(if (isLandscapeSplit) 19.dp else 22.dp)
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .width(0.8.dp)
                                        .height(18.dp)
                                        .background(tpColors.hairline)
                                )
                                Box(
                                    modifier = Modifier
                                        .size(
                                            width = if (isLandscapeSplit) 36.dp else 42.dp,
                                            height = if (isLandscapeSplit) 34.dp else 42.dp
                                        )
                                        .clip(CircleShape)
                                        .background(if (activeEnabledAlertCount > 0) tpColors.blueSoft else Color.Transparent)
                                        .clickable {
                                            haptics.tap()
                                            showPriceAlertSheet = true
                                        }
                                        .testTag("open_price_alert_button"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (activeEnabledAlertCount > 0) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsNone,
                                        contentDescription = if (isId) "Price Alert" else "Price Alerts",
                                        tint = if (activeEnabledAlertCount > 0) tpColors.blueAccent else tpColors.textMuted,
                                        modifier = Modifier.size(if (isLandscapeSplit) 18.dp else 21.dp)
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .width(0.8.dp)
                                        .height(18.dp)
                                        .background(tpColors.hairline)
                                )
                                Box(
                                    modifier = Modifier
                                        .size(
                                            width = if (isLandscapeSplit) 36.dp else 42.dp,
                                            height = if (isLandscapeSplit) 34.dp else 42.dp
                                        )
                                        .clip(CircleShape)
                                        .clickable {
                                            haptics.tap()
                                            onAddToPortfolio(asset, livePrice ?: 0.0)
                                        }
                                        .testTag("quick_add_portfolio_button"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AddCircleOutline,
                                        contentDescription = if (isId) "Tambah ke Portofolio" else "Add to Portfolio",
                                        tint = tpColors.blueAccent,
                                        modifier = Modifier.size(if (isLandscapeSplit) 18.dp else 21.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                IosPullToRefreshBox(
                    isRefreshing = detail.isRefreshingDetail,
                    onRefresh = {
                        haptics.refreshTrigger()
                        onRefreshDetail()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                val renderActiveSection: LazyListScope.() -> Unit = {
                    when (selectedSection) {
                        DetailSectionTab.AI_INSIGHT -> {
                            if (detail.isCalculating || (analysis == null && detail.errorMessage == null)) {
                                item(key = "ai_loading_placeholder") {
                                    AiLiquidFlowLoadingBox(
                                        statusText = if (isId) {
                                            "Menghitung analisis resmi ${asset.symbol}..."
                                        } else {
                                            "Calculating official ${asset.symbol} analysis..."
                                        },
                                        progress = detail.calculationProgress,
                                        language = language
                                    )
                                }
                            } else if (analysis != null) {
                                if (detail.analysisFromCache) {
                                    item(key = "cached_analysis_banner") {
                                        Ios3DSubTile(
                                            modifier = Modifier.fillMaxWidth(),
                                            cornerRadius = ConcentricTokens.TileRadius
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = if (isId) {
                                                        val ts = detail.analysisUpdatedAt.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
                                                        "Cache tersimpan untuk ${asset.symbol}$ts • Klik Perbarui jika ingin analisis ulang"
                                                    } else {
                                                        val ts = detail.analysisUpdatedAt.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
                                                        "Saved cache for ${asset.symbol}$ts • Tap Refresh to update"
                                                    },
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        color = tpColors.textMuted,
                                                        fontSize = 11.sp,
                                                        lineHeight = 15.sp
                                                    ),
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Spacer(Modifier.width(8.dp))
                                                LiquidGlassChromeSurface(
                                                    modifier = Modifier.testTag("refresh_cached_analysis_button"),
                                                    shape = CircleShape,
                                                    cornerRadius = 50.dp,
                                                    elevation = 4.dp,
                                                    tintColor = tpColors.blueAccent,
                                                    onClick = {
                                                        haptics.tap()
                                                        onRefreshDetail()
                                                    }
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Refresh,
                                                            contentDescription = if (isId) "Perbarui Analisis" else "Refresh Analysis",
                                                            tint = tpColors.blueAccent,
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                        Text(
                                                            text = if (isId) "Perbarui" else "Refresh",
                                                            style = MaterialTheme.typography.labelSmall.copy(
                                                                color = tpColors.blueOnSoft,
                                                                fontWeight = FontWeight.Bold,
                                                                fontSize = 11.sp
                                                            )
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                                item(key = "unified_asset_summary_card") {
                                    UnifiedAssetSummaryCard(
                                        analysis = analysis,
                                        aiState = detail.aiSynthesis,
                                        aiFromCache = detail.aiSynthesisFromCache,
                                        aiUpdatedAt = detail.aiSynthesisUpdatedAt,
                                        aiValidation = detail.aiValidation,
                                        isRefreshingValidation = detail.isRefreshingValidation,
                                        strategyMode = strategyMode,
                                        language = language,
                                        formatPrice = ::fmtPrice,
                                        onToggleStrategyMode = onToggleStrategyMode,
                                        onRefreshAi = onRefreshAi,
                                        onOpenUrl = { url ->
                                            com.example.domain.AppUpdateCheckerEngine.openSafeExternalHttpsUrl(context, url)
                                        },
                                        timingPlan = unifiedTimingPlan
                                    )
                                }
                                item(key = "asset_psychology_guardrail") {
                                    AssetPsychologyCoachCard(
                                        profile = psychologyProfile,
                                        symbol = asset.symbol,
                                        analysis = analysis,
                                        language = language
                                    )
                                }
                            }
                        }

                        DetailSectionTab.NEWS -> {
                            item(key = "asset_specific_news") {
                                AssetSpecificNewsCard(
                                    asset = asset,
                                    headlines = detail.assetNews,
                                    isLoading = detail.isLoadingNews,
                                    language = language,
                                    onRefreshNews = onRefreshNews,
                                    onSelectHeadline = { headline -> previewHeadline = headline }
                                )
                            }
                        }

                        DetailSectionTab.TECHNICAL -> {
                            item(key = "technical_portfolio_style_section") {
                                val liveSessionMode = when (detailSession.phase) {
                                    com.example.ui.components.MarketSessionPhase.OPEN ->
                                        com.example.domain.candlestick.LiveSessionMode.MARKET_OPEN_LIVE
                                    com.example.ui.components.MarketSessionPhase.PRE_MARKET,
                                    com.example.ui.components.MarketSessionPhase.POST_MARKET,
                                    com.example.ui.components.MarketSessionPhase.OVERNIGHT ->
                                        com.example.domain.candlestick.LiveSessionMode.EXTENDED_HOURS
                                    com.example.ui.components.MarketSessionPhase.CLOSED,
                                    com.example.ui.components.MarketSessionPhase.HOLIDAY ->
                                        com.example.domain.candlestick.LiveSessionMode.MARKET_CLOSED_NEXT_OPEN
                                }
                                val activeCandles = detail.chartCandles.takeIf { it.size >= 10 }
                                    ?: detail.dailyCandles.ifEmpty { detail.chartCandles }
                                val historicalCandles = detail.dailyCandles.takeIf { it.size >= 5 }
                                    ?: detail.chartCandles.ifEmpty { detail.dailyCandles }

                                TechnicalSwipeableCompartmentSection(
                                    asset = asset,
                                    analysis = analysis,
                                    activeCandles = activeCandles,
                                    historicalCandles = historicalCandles,
                                    isLoadingChart = detail.isLoadingChart,
                                    walkForwardReport = walkForwardReport,
                                    timingPlan = unifiedTimingPlan,
                                    livePrice = livePrice,
                                    liveSessionMode = liveSessionMode,
                                    sessionBadgeLabel = if (isId) detailSession.titleId else detailSession.titleEn,
                                    timeframeLabel = detail.selectedTimeframe.label,
                                    assetNews = detail.assetNews,
                                    liveClockMillis = liveClockMillis,
                                    selectedPart = selectedTechnicalPart,
                                    onSelectPart = { selectedTechnicalPart = it },
                                    timesFmAiRiskState = detail.timesFmAiRiskState,
                                    onAnalyzeTimesFmRisk = onAnalyzeTimesFmRisk,
                                    language = language,
                                    formatPrice = ::fmtPrice
                                )
                            }

                            if (onLogToJournal != null) {
                                item(key = "quick_log_journal_cta") {
                                    androidx.compose.material3.OutlinedButton(
                                        onClick = {
                                            haptics.tap()
                                            showQuickJournalDialog = true
                                        },
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("detail_log_journal_button")
                                    ) {
                                        Text(
                                            text = if (isId) "Catat Setup ${asset.symbol} ke Jurnal Trading" else "Log ${asset.symbol} Setup to Trading Journal",
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }

                        DetailSectionTab.PLAN -> {
                            if (analysis != null) {
                                item(key = "trading_plan_card") {
                                    TradingPlanCard(
                                        analysis = analysis,
                                        strategyMode = strategyMode,
                                        language = language,
                                        formatPrice = ::fmtPrice,
                                        onToggleStrategyMode = onToggleStrategyMode,
                                        timingPlan = unifiedTimingPlan
                                    )
                                }
                                item(key = "plan_psychology_guardrail") {
                                    AssetPsychologyCoachCard(
                                        profile = psychologyProfile,
                                        symbol = asset.symbol,
                                        analysis = analysis,
                                        language = language
                                    )
                                }
                            } else {
                                item(key = "plan_loading_placeholder") {
                                    Ios3DCard(
                                        modifier = Modifier.fillMaxWidth(),
                                        cornerRadius = ConcentricTokens.HeroRadius,
                                        elevation = 8.dp
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(18.dp),
                                            verticalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            AppleShimmerTextLines(
                                                lineFractions = listOf(0.58f, 0.40f),
                                                lineHeight = 13.dp
                                            )
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                AppleSkeletonBlock(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .height(64.dp),
                                                    cornerRadius = ConcentricTokens.TileRadius
                                                )
                                                AppleSkeletonBlock(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .height(64.dp),
                                                    cornerRadius = ConcentricTokens.TileRadius
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (isLandscapeSplit) {
                    // Landscape Full-Height Split Layout:
                    // Left Pane = Full top-to-bottom Chart
                    // Right Pane = Top-right pinned DetailSectionTabBar (Ringkasan / Berita / Teknikal / Trading Plan) + scrollable analysis
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .navigationBarsPadding()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1.18f)
                                .fillMaxHeight()
                        ) {
                            AssetChartSection(
                                asset = asset,
                                candles = detail.chartCandles,
                                lastPrice = livePrice,
                                changePercent = changePct,
                                selectedTimeframe = detail.selectedTimeframe,
                                isLoadingChart = detail.isLoadingChart,
                                isTradingViewExpanded = detail.isTradingViewExpanded,
                                currency = currency,
                                usdToIdrRate = usdToIdrRate,
                                language = language,
                                onSelectTimeframe = onSelectTimeframe,
                                onSetTradingViewExpanded = onSetTradingViewExpanded,
                                analysis = analysis,
                                isCandlestickStyle = isCandlestickStyle,
                                onToggleChartStyle = onToggleChartStyle,
                                onRefreshSchedule = onRefreshSchedule,
                                priceScale = activePriceScale,
                                chartDrawings = chartDrawings,
                                onSaveChartDrawing = onSaveChartDrawing,
                                onClearChartDrawings = onClearChartDrawings,
                                fillMaxHeight = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                            )
                        }

                        Column(
                            modifier = Modifier
                                .weight(0.92f)
                                .fillMaxHeight(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            DetailSectionTabBar(
                                selectedTab = selectedSection,
                                newsCount = detail.assetNews.size,
                                isId = isId,
                                onSelectTab = { tab ->
                                    haptics.selectionTick()
                                    selectedSection = tab
                                }
                            )

                            LazyColumn(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .testTag("asset_detail_scroll_list"),
                                contentPadding = PaddingValues(bottom = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (detail.errorMessage != null && analysis == null) {
                                    item(key = "detail_error_landscape") {
                                        Surface(
                                            shape = RoundedCornerShape(18.dp),
                                            color = tpColors.amberSoft,
                                            shadowElevation = 0.dp
                                        ) {
                                            Text(
                                                text = detail.errorMessage,
                                                style = MaterialTheme.typography.bodyMedium.copy(color = tpColors.amberText),
                                                modifier = Modifier.padding(14.dp)
                                            )
                                        }
                                    }
                                }
                                renderActiveSection()
                            }
                        }
                    }
                } else {
                    // Portrait Single-Column Flow
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .navigationBarsPadding()
                            .testTag("asset_detail_scroll_list"),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item(key = "asset_chart_section") {
                            AssetChartSection(
                                asset = asset,
                                candles = detail.chartCandles,
                                lastPrice = livePrice,
                                changePercent = changePct,
                                selectedTimeframe = detail.selectedTimeframe,
                                isLoadingChart = detail.isLoadingChart,
                                isTradingViewExpanded = detail.isTradingViewExpanded,
                                currency = currency,
                                usdToIdrRate = usdToIdrRate,
                                language = language,
                                onSelectTimeframe = onSelectTimeframe,
                                onSetTradingViewExpanded = onSetTradingViewExpanded,
                                analysis = analysis,
                                isCandlestickStyle = isCandlestickStyle,
                                onToggleChartStyle = onToggleChartStyle,
                                onRefreshSchedule = onRefreshSchedule,
                                priceScale = activePriceScale,
                                chartDrawings = chartDrawings,
                                onSaveChartDrawing = onSaveChartDrawing,
                                onClearChartDrawings = onClearChartDrawings
                            )
                        }

                        if (detail.errorMessage != null && analysis == null) {
                            item(key = "detail_error") {
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = tpColors.amberSoft,
                                    shadowElevation = 0.dp
                                ) {
                                    Text(
                                        text = detail.errorMessage,
                                        style = MaterialTheme.typography.bodyMedium.copy(color = tpColors.amberText),
                                        modifier = Modifier.padding(14.dp)
                                    )
                                }
                            }
                        }

                        item(key = "detail_section_tabs") {
                            DetailSectionTabBar(
                                selectedTab = selectedSection,
                                newsCount = detail.assetNews.size,
                                isId = isId,
                                onSelectTab = { tab ->
                                    haptics.selectionTick()
                                    selectedSection = tab
                                }
                            )
                        }

                        renderActiveSection()
                    }
                }
                ScrollEdgeAtmosphereFade(
                    isTop = true,
                    height = 14.dp,
                    modifier = Modifier.align(Alignment.TopCenter)
                )
            }
        }
        }
    }

    if (showTopBarMarketStatusSheet) {
        val topStatus = remember(asset.tvSymbol, liveClockMillis, scheduleSnapshot) {
            com.example.ui.components.MarketSessionHelper.getSessionStatus(asset, liveClockMillis, scheduleSnapshot)
        }
        com.example.ui.components.TradingViewMarketStatusSheet(
            asset = asset,
            status = topStatus,
            language = language,
            onRefreshSchedule = onRefreshSchedule,
            onDismiss = { showTopBarMarketStatusSheet = false }
        )
    }

    if (showPriceAlertSheet) {
        com.example.ui.components.PriceAlertBottomSheet(
            asset = asset,
            livePrice = livePrice,
            analysis = analysis,
            alertsForAsset = priceAlertsForAsset,
            language = language,
            onDismiss = { showPriceAlertSheet = false },
            onAddAlert = { type, threshold, note ->
                onAddPriceAlert?.invoke(type, threshold, note)
            },
            onToggleAlert = { id, enabled ->
                onTogglePriceAlert?.invoke(id, enabled)
            },
            onDeleteAlert = { id ->
                onDeletePriceAlert?.invoke(id)
            },
            onRunImmediateCheck = {
                onRunImmediateAlertCheck?.invoke()
            }
        )
    }

    if (showQuickJournalDialog && onLogToJournal != null) {
        com.example.ui.components.AddJournalEntryDialog(
            initialSymbol = asset.symbol,
            initialEntryPrice = livePrice,
            initialAppSignal = analysis?.decision?.name ?: "UNKNOWN",
            initialAppScore = analysis?.totalScore ?: 50,
            language = language,
            onDismiss = { showQuickJournalDialog = false },
            onConfirm = { resolved, dir, ep, xp, qty, er, xr, psych, sig, score ->
                onLogToJournal(resolved, dir, ep, xp, qty, er, xr, psych, sig, score)
                showQuickJournalDialog = false
            },
            snapshots = snapshot?.let { mapOf(asset.tvSymbol to it) }.orEmpty(),
            psychologyProfile = psychologyProfile
        )
    }

    previewHeadline?.let { selected ->
        NewsPreviewDialog(
            headline = selected,
            symbolLabel = asset.symbol,
            language = language,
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

private enum class DetailSectionTab { AI_INSIGHT, NEWS, TECHNICAL, PLAN }

@Composable
private fun DetailSectionTabBar(
    selectedTab: DetailSectionTab,
    newsCount: Int,
    isId: Boolean,
    onSelectTab: (DetailSectionTab) -> Unit
) {
    val tpColors = TradePulseTheme.colors
    val isDark = tpColors.isDark
    val haptics = rememberTactileHaptics()
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val density = androidx.compose.ui.platform.LocalDensity.current

    val tabs = listOf(
        DetailSectionTab.AI_INSIGHT to (if (isId) "Ringkasan" else "Summary"),
        DetailSectionTab.NEWS to (if (isId) "Berita" else "News"),
        DetailSectionTab.TECHNICAL to (if (isId) "Teknikal" else "Technical"),
        DetailSectionTab.PLAN to (if (isId) "Trading Plan" else "Plan")
    )
    val tabCount = tabs.size
    val currentSelectedIndex = tabs.indexOfFirst { it.first == selectedTab }.coerceAtLeast(0)
    val latestOnSelectTab by androidx.compose.runtime.rememberUpdatedState(onSelectTab)
    val latestSelectedIndex by androidx.compose.runtime.rememberUpdatedState(currentSelectedIndex)

    val prefersReducedMotion = rememberPrefersReducedMotion()
    val pillPosition = remember { androidx.compose.animation.core.Animatable(currentSelectedIndex.toFloat()) }
    var isDragging by remember { mutableStateOf(false) }
    var dragPreviewIndex by remember { androidx.compose.runtime.mutableIntStateOf(currentSelectedIndex) }

    androidx.compose.runtime.LaunchedEffect(currentSelectedIndex, prefersReducedMotion) {
        if (!isDragging) {
            dragPreviewIndex = currentSelectedIndex
            if (prefersReducedMotion) {
                pillPosition.snapTo(currentSelectedIndex.toFloat())
            } else {
                pillPosition.animateTo(
                    targetValue = currentSelectedIndex.toFloat(),
                    animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.80f, stiffness = 220f)
                )
            }
        }
    }

    val lensScale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (isDragging && !prefersReducedMotion) 1.035f else 1.0f,
        animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.78f, stiffness = 260f),
        label = "detail_tab_lens_scale"
    )

    val outerShape = CircleShape
    val lensShape = CircleShape

    LiquidGlassChromeSurface(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .testTag("detail_section_tab_bar"),
        shape = outerShape,
        cornerRadius = 26.dp,
        elevation = 8.dp
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 4.dp, vertical = 4.dp)
                .pointerInput(tabCount) {
                    val slotWidthPx = size.width.toFloat() / tabCount.toFloat()
                    val touchSlop = viewConfiguration.touchSlop
                    val cancelMarginPx = 18.dp.toPx()

                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val startX = down.position.x
                        val startY = down.position.y
                        val downTimeMs = down.uptimeMillis
                        val downSlotIdx = (startX / slotWidthPx)
                            .toInt()
                            .coerceIn(0, tabCount - 1)
                        var dragged = false
                        var cancelled = false
                        var movedBeyondTap = false
                        var lastNotifiedIdx = latestSelectedIndex
                        var lastStepChangeMs = downTimeMs

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break

                            if (!change.pressed) {
                                val insideBounds =
                                    change.position.y >= -cancelMarginPx &&
                                        change.position.y <= size.height + cancelMarginPx &&
                                        change.position.x >= -cancelMarginPx &&
                                        change.position.x <= size.width + cancelMarginPx

                                val releaseIdx = when {
                                    cancelled || !insideBounds -> latestSelectedIndex
                                    dragged -> lastNotifiedIdx
                                    !movedBeyondTap -> {
                                        val upSlotIdx = (change.position.x / slotWidthPx)
                                            .toInt()
                                            .coerceIn(0, tabCount - 1)
                                        if (upSlotIdx == downSlotIdx) upSlotIdx else latestSelectedIndex
                                    }
                                    else -> latestSelectedIndex
                                }

                                val shouldCommit = !cancelled && insideBounds && (
                                    (dragged && releaseIdx != latestSelectedIndex) ||
                                        (!dragged && !movedBeyondTap && releaseIdx == downSlotIdx && releaseIdx != latestSelectedIndex)
                                    )

                                isDragging = false
                                dragPreviewIndex = releaseIdx
                                if (shouldCommit) {
                                    haptics.selectionTick()
                                    latestOnSelectTab(tabs[releaseIdx].first)
                                }
                                scope.launch {
                                    if (prefersReducedMotion) {
                                        pillPosition.snapTo(releaseIdx.toFloat())
                                    } else {
                                        pillPosition.animateTo(
                                            targetValue = releaseIdx.toFloat(),
                                            animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.80f, stiffness = 220f)
                                        )
                                    }
                                }
                                break
                            }

                            val dx = change.position.x - startX
                            val dy = change.position.y - startY
                            val heldMs = change.uptimeMillis - downTimeMs

                            if (kotlin.math.abs(dx) > touchSlop * 1.1f || kotlin.math.abs(dy) > touchSlop * 1.1f) {
                                movedBeyondTap = true
                            }

                            if (!dragged && !cancelled &&
                                kotlin.math.abs(dy) > touchSlop * 1.15f &&
                                kotlin.math.abs(dy) > kotlin.math.abs(dx) * 1.15f
                            ) {
                                cancelled = true
                            }

                            if (!dragged && !cancelled &&
                                kotlin.math.abs(dx) > touchSlop * 2.0f &&
                                kotlin.math.abs(dx) > kotlin.math.abs(dy) * 1.6f &&
                                heldMs >= 110L
                            ) {
                                dragged = true
                                isDragging = true
                                lastNotifiedIdx = latestSelectedIndex
                                haptics.selectionTick()
                            }

                            if (dragged) {
                                change.consume()
                                val rawSlot = ((change.position.x / slotWidthPx) - 0.5f)
                                    .coerceIn(0f, (tabCount - 1).toFloat())
                                val currentVisual = pillPosition.value
                                val dampedSlot = currentVisual + (rawSlot - currentVisual) * 0.24f
                                scope.launch { pillPosition.snapTo(dampedSlot) }

                                val deltaFromActive = rawSlot - lastNotifiedIdx.toFloat()
                                val canStep = (change.uptimeMillis - lastStepChangeMs) >= 120L
                                val hoveredIdx = if (canStep) {
                                    when {
                                        deltaFromActive > 0.72f -> (lastNotifiedIdx + 1).coerceIn(0, tabCount - 1)
                                        deltaFromActive < -0.72f -> (lastNotifiedIdx - 1).coerceIn(0, tabCount - 1)
                                        else -> lastNotifiedIdx
                                    }
                                } else {
                                    lastNotifiedIdx
                                }
                                if (hoveredIdx != lastNotifiedIdx) {
                                    lastNotifiedIdx = hoveredIdx
                                    lastStepChangeMs = change.uptimeMillis
                                    dragPreviewIndex = hoveredIdx
                                    haptics.selectionTick()
                                }
                            }
                        }
                    }
                }
        ) {
            val slotWidthDp = maxWidth / tabCount
            val slotWidthPx = with(density) { slotWidthDp.toPx() }
            val activeIdx = if (isDragging) dragPreviewIndex else currentSelectedIndex

            // Sliding WWDC25 Liquid Glass Capsule Lens
            Box(
                modifier = Modifier
                    .offset {
                        androidx.compose.ui.unit.IntOffset(
                            x = (pillPosition.value * slotWidthPx).roundToInt(),
                            y = 0
                        )
                    }
                    .width(slotWidthDp)
                    .fillMaxHeight()
                    .graphicsLayer {
                        scaleX = lensScale
                        scaleY = lensScale
                    }
                    .clip(lensShape)
                    .background(
                        androidx.compose.ui.graphics.Brush.verticalGradient(
                            colors = if (isDark) {
                                listOf(
                                    Color(0xFF2C2C2E),
                                    Color(0xFF222224)
                                )
                            } else {
                                listOf(
                                    Color.White,
                                    Color(0xFFFAFAFC)
                                )
                            }
                        )
                    )
            ) {
                androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                    val r = size.height / 2f
                    drawRoundRect(
                        brush = androidx.compose.ui.graphics.Brush.verticalGradient(
                            colors = if (isDark) {
                                listOf(
                                    Color.White.copy(alpha = 0.22f),
                                    Color.White.copy(alpha = 0.06f)
                                )
                            } else {
                                listOf(
                                    Color.White,
                                    Color(0xFFD1D1D6).copy(alpha = 0.65f)
                                )
                            }
                        ),
                        topLeft = androidx.compose.ui.geometry.Offset(0.6f, 0.6f),
                        size = androidx.compose.ui.geometry.Size(
                            (size.width - 1.2f).coerceAtLeast(0f),
                            (size.height - 1.2f).coerceAtLeast(0f)
                        ),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx())
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEachIndexed { idx, (tab, label) ->
                    val isSelected = idx == activeIdx
                    val textColor = if (isSelected) {
                        if (isDark) Color.White else tpColors.blueAccent
                    } else {
                        tpColors.textMuted
                    }

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .testTag("detail_tab_${tab.name.lowercase()}")
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        if (tab == DetailSectionTab.AI_INSIGHT) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = if (isSelected) tpColors.blueAccent else tpColors.textMuted,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                        }
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 12.5.sp,
                                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                color = textColor
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (tab == DetailSectionTab.NEWS && newsCount > 0) {
                            Spacer(Modifier.width(4.dp))
                            Box(
                                modifier = Modifier
                                    .size(5.5.dp)
                                    .clip(CircleShape)
                                    .background(AppleGreen)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Portfolio-style Segmented & Swipeable Technical Analysis Section:
 * - Top segmented compartment pill (`Gauge & Proyeksi` | `Indikator & Fibo`)
 * - Below each compartment: tactile capsule switcher + smooth HorizontalPager (swipe left/right)
 *   + Apple page indicator pills, keeping Technical Analysis uncluttered and effortless to browse.
 */
@Composable
private fun TechnicalSwipeableCompartmentSection(
    asset: ResolvedAsset,
    analysis: TechnicalAnalysisResult?,
    activeCandles: List<com.example.domain.Candle>,
    historicalCandles: List<com.example.domain.Candle>,
    isLoadingChart: Boolean,
    walkForwardReport: com.example.domain.WalkForwardBacktestReport?,
    timingPlan: com.example.domain.ActionableTradeTimingPlan? = null,
    livePrice: Double?,
    liveSessionMode: com.example.domain.candlestick.LiveSessionMode,
    sessionBadgeLabel: String,
    timeframeLabel: String,
    assetNews: List<MarketHeadline>,
    liveClockMillis: Long,
    selectedPart: Int,
    onSelectPart: (Int) -> Unit,
    timesFmAiRiskState: com.example.ui.components.TimesFmAiRiskUiState = com.example.ui.components.TimesFmAiRiskUiState.Idle,
    onAnalyzeTimesFmRisk: ((com.example.domain.candlestick.TimesFmForecastResponse) -> Unit)? = null,
    language: AppLanguage,
    formatPrice: (Double) -> String
) {
    val isId = language == AppLanguage.ID
    val tpColors = TradePulseTheme.colors
    val adaptive = TradePulseTheme.adaptive
    val haptics = rememberTactileHaptics()
    val pagerScope = rememberCoroutineScope()

    val gaugeForecastPagerState = rememberPagerState(initialPage = 0, pageCount = { 3 })
    val indicatorFiboPagerState = rememberPagerState(initialPage = 0, pageCount = { 2 })

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("technical_compartment_section"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Layer 1: Apple HIG 3-Part Segmented Compartment Bar (Gauge & Proyeksi | Indikator & Fibo | Histori & Uji)
        val partTitles = if (isId) {
            listOf("Gauge & Proyeksi", "Indikator & Fibo", "Histori & Uji")
        } else {
            listOf("Gauge & Forecast", "Indicators & Fib", "History & Test")
        }
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("technical_compartment_tabs"),
            shape = CircleShape,
            color = tpColors.cardBg,
            border = BorderStroke(1.dp, tpColors.cardBorder)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                partTitles.forEachIndexed { idx, title ->
                    val isSelected = selectedPart == idx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                            .clip(CircleShape)
                            .background(if (isSelected) tpColors.blueAccent else Color.Transparent)
                            .clickable {
                                if (!isSelected) {
                                    haptics.selectionTick()
                                    onSelectPart(idx)
                                }
                            }
                            .padding(horizontal = 6.dp)
                            .testTag("technical_part_tab_$idx"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = adaptive.constrainedBadgeSp(11f).sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isSelected) Color.White else tpColors.textPrimary
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        if (selectedPart == 0) {
            // Part 0: Gauge Teknikal <-> Proyeksi Candlestick <-> Prediksi TimesFM
            // Adaptive: side-by-side + full-width TimesFM on tablets/foldables (>= 680.dp), 3-tab swipeable pager on phones
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val useSideBySide = maxWidth >= com.example.ui.components.TechnicalCardLayoutTokens.ExpandedSideBySideThreshold
                if (useSideBySide) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("technical_gauge_side_by_side"),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            NativeTechnicalGaugeCard(
                                asset = asset,
                                analysis = analysis,
                                language = language,
                                modifier = Modifier.weight(1f)
                            )
                            val forecast = analysis?.candlestickForecast
                            if (forecast != null) {
                                com.example.ui.components.CandlestickForecastCard(
                                    symbol = asset.symbol,
                                    candles = activeCandles,
                                    forecast = forecast,
                                    language = language,
                                    formatPrice = formatPrice,
                                    livePrice = livePrice,
                                    sessionMode = liveSessionMode,
                                    sessionBadgeLabel = sessionBadgeLabel,
                                    timeframeLabel = timeframeLabel,
                                    assetNews = assetNews,
                                    liveClockMillis = liveClockMillis,
                                    modifier = Modifier.weight(1f)
                                )
                            } else {
                                Box(modifier = Modifier.weight(1f)) {
                                    TechnicalCardLoadingPlaceholder(
                                        title = if (isId) "Menyiapkan Proyeksi Candlestick..." else "Preparing Candlestick Projection..."
                                    )
                                }
                            }
                        }

                        com.example.ui.components.TimesFmQuantileForecastCard(
                            symbol = asset.symbol,
                            candles = historicalCandles.ifEmpty { activeCandles },
                            language = language,
                            formatPrice = formatPrice,
                            livePrice = livePrice,
                            aiRiskUiState = timesFmAiRiskState,
                            onAnalyzeRiskWithAi = onAnalyzeTimesFmRisk,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val subTabs = if (isId) {
                            listOf("Gauge Teknikal", "Proyeksi Candle", "Prediksi TimesFM")
                        } else {
                            listOf("Technical Gauge", "Candle Forecast", "TimesFM Forecast")
                        }

                        GoogleStyleSlidingTabBar(
                            tabs = subTabs,
                            pagerState = gaugeForecastPagerState,
                            tagPrefix = "technical_gauge_subtab_",
                            onSelectPage = { idx ->
                                haptics.selectionTick()
                                pagerScope.launch { gaugeForecastPagerState.animateScrollToPage(idx) }
                            }
                        )

                        HorizontalPager(
                            state = gaugeForecastPagerState,
                            pageSpacing = 12.dp,
                            beyondViewportPageCount = 0,
                            verticalAlignment = Alignment.Top,
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateContentSize(animationSpec = tween(220))
                                .testTag("technical_gauge_pager")
                        ) { page ->
                            when (page) {
                                0 -> NativeTechnicalGaugeCard(
                                    asset = asset,
                                    analysis = analysis,
                                    language = language,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                1 -> {
                                    val forecast = analysis?.candlestickForecast
                                    if (forecast != null) {
                                        com.example.ui.components.CandlestickForecastCard(
                                            symbol = asset.symbol,
                                            candles = activeCandles,
                                            forecast = forecast,
                                            language = language,
                                            formatPrice = formatPrice,
                                            livePrice = livePrice,
                                            sessionMode = liveSessionMode,
                                            sessionBadgeLabel = sessionBadgeLabel,
                                            timeframeLabel = timeframeLabel,
                                            assetNews = assetNews,
                                            liveClockMillis = liveClockMillis,
                                            modifier = Modifier.fillMaxWidth(),
                                            onOpenTimesFm = {
                                                haptics.selectionTick()
                                                pagerScope.launch { gaugeForecastPagerState.animateScrollToPage(2) }
                                            }
                                        )
                                    } else {
                                        TechnicalCardLoadingPlaceholder(
                                            title = if (isId) "Menyiapkan Proyeksi Candlestick..." else "Preparing Candlestick Projection..."
                                        )
                                    }
                                }
                                else -> com.example.ui.components.TimesFmQuantileForecastCard(
                                    symbol = asset.symbol,
                                    candles = historicalCandles.ifEmpty { activeCandles },
                                    language = language,
                                    formatPrice = formatPrice,
                                    livePrice = livePrice,
                                    aiRiskUiState = timesFmAiRiskState,
                                    onAnalyzeRiskWithAi = onAnalyzeTimesFmRisk,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        GoogleStylePagerProgressTrack(
                            pagerState = gaugeForecastPagerState,
                            pageCount = 3
                        )
                    }
                }
            }
        } else if (selectedPart == 1) {
            // Part 1: Matriks Indikator <-> Level Fibonacci (synchronized adaptive layout with Gauge & Proyeksi)
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val useSideBySide = maxWidth >= TechnicalCardLayoutTokens.ExpandedSideBySideThreshold
                if (useSideBySide) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("technical_indicators_side_by_side"),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        if (analysis != null) {
                            IndicatorsMatrixCard(
                                analysis = analysis,
                                language = language,
                                formatPrice = formatPrice,
                                modifier = Modifier.weight(1f)
                            )
                            FibonacciLevelsCard(
                                analysis = analysis,
                                language = language,
                                formatPrice = formatPrice,
                                modifier = Modifier.weight(1f)
                            )
                        } else {
                            Box(modifier = Modifier.weight(1f)) {
                                TechnicalCardLoadingPlaceholder(
                                    title = if (isId) "Menghitung Indikator Teknikal..." else "Calculating Technical Indicators..."
                                )
                            }
                            Box(modifier = Modifier.weight(1f)) {
                                TechnicalCardLoadingPlaceholder(
                                    title = if (isId) "Menghitung Level Fibonacci..." else "Calculating Fibonacci Levels..."
                                )
                            }
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val subTabs = if (isId) {
                            listOf("Matriks Indikator", "Level Fibonacci")
                        } else {
                            listOf("Indicators Matrix", "Fibonacci Levels")
                        }

                        GoogleStyleSlidingTabBar(
                            tabs = subTabs,
                            pagerState = indicatorFiboPagerState,
                            tagPrefix = "technical_ind_subtab_",
                            onSelectPage = { idx ->
                                haptics.selectionTick()
                                pagerScope.launch { indicatorFiboPagerState.animateScrollToPage(idx) }
                            }
                        )

                        HorizontalPager(
                            state = indicatorFiboPagerState,
                            pageSpacing = 12.dp,
                            beyondViewportPageCount = 0,
                            verticalAlignment = Alignment.Top,
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateContentSize(animationSpec = tween(220))
                                .testTag("technical_indicators_pager")
                        ) { page ->
                            if (analysis != null) {
                                if (page == 0) {
                                    IndicatorsMatrixCard(
                                        analysis = analysis,
                                        language = language,
                                        formatPrice = formatPrice,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                } else {
                                    FibonacciLevelsCard(
                                        analysis = analysis,
                                        language = language,
                                        formatPrice = formatPrice,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            } else {
                                TechnicalCardLoadingPlaceholder(
                                    title = if (isId) "Menghitung Indikator Teknikal..." else "Calculating Technical Indicators..."
                                )
                            }
                        }

                        GoogleStylePagerProgressTrack(
                            pagerState = indicatorFiboPagerState,
                            pageCount = 2
                        )
                    }
                }
            }
        } else {
            // Part 2: Candlestick History & Walk-Forward Out-of-Sample Backtest (organized into dedicated compartment to avoid long scroll)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("technical_history_backtest_compartment"),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                com.example.ui.components.HistoricalCandlestickChartCard(
                    candles = historicalCandles,
                    symbol = asset.symbol,
                    timeframeLabel = timeframeLabel,
                    isLoading = isLoadingChart,
                    formatPrice = formatPrice,
                    language = language,
                    livePrice = livePrice
                )
                walkForwardReport?.let { wfReport ->
                    com.example.ui.components.WalkForwardBacktestCard(
                        report = wfReport,
                        language = language,
                        timingPlan = timingPlan
                    )
                }
            }
        }
    }
}

/**
 * Google Material 3 / Google Finance-style sliding tab bar whose bottom active indicator
 * tracks finger drag 1:1 via [PagerState.currentPageOffsetFraction].
 */
@Composable
private fun GoogleStyleSlidingTabBar(
    tabs: List<String>,
    pagerState: PagerState,
    tagPrefix: String,
    onSelectPage: (Int) -> Unit
) {
    val tpColors = TradePulseTheme.colors
    val adaptive = TradePulseTheme.adaptive
    val count = tabs.size.coerceAtLeast(1)
    val pageProgress = (pagerState.currentPage + pagerState.currentPageOffsetFraction)
        .coerceIn(0f, (count - 1).toFloat())

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabs.forEachIndexed { idx, label ->
                val proximity = (1f - kotlin.math.abs(pageProgress - idx)).coerceIn(0f, 1f)
                val textColor = lerp(tpColors.textMuted, tpColors.blueAccent, proximity)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clip(RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp))
                        .clickable { onSelectPage(idx) }
                        .padding(horizontal = 8.dp)
                        .testTag("$tagPrefix$idx"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = adaptive.constrainedBadgeSp(13f).sp,
                            fontWeight = if (proximity > 0.5f) FontWeight.Bold else FontWeight.Medium,
                            color = textColor
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        // Continuous 1:1 sliding Google Material 3 indicator bar over subtle hairline track
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.5.dp)
        ) {
            val hairlineY = size.height - 0.75.dp.toPx()
            drawLine(
                color = tpColors.hairline,
                start = Offset(0f, hairlineY),
                end = Offset(size.width, hairlineY),
                strokeWidth = 1.dp.toPx()
            )
            val tabWidth = size.width / count.toFloat()
            val inset = (tabWidth * 0.16f).coerceAtMost(24.dp.toPx())
            val indicatorWidth = (tabWidth - inset * 2f).coerceAtLeast(24.dp.toPx())
            val indicatorStart = pageProgress * tabWidth + inset
            drawRoundRect(
                color = tpColors.blueAccent,
                topLeft = Offset(indicatorStart, 0f),
                size = Size(indicatorWidth, size.height),
                cornerRadius = CornerRadius(size.height / 2f, size.height / 2f)
            )
        }
    }
}

/**
 * Sleek Google-style continuous sliding rail synced 1:1 with the HorizontalPager offset.
 */
@Composable
private fun GoogleStylePagerProgressTrack(
    pagerState: PagerState,
    pageCount: Int
) {
    val tpColors = TradePulseTheme.colors
    val safeCount = pageCount.coerceAtLeast(2)
    val fraction = ((pagerState.currentPage + pagerState.currentPageOffsetFraction) / (safeCount - 1).toFloat())
        .coerceIn(0f, 1f)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .width(68.dp)
                .height(4.dp)
        ) {
            val radius = size.height / 2f
            drawRoundRect(
                color = tpColors.textMuted.copy(alpha = 0.20f),
                topLeft = Offset.Zero,
                size = size,
                cornerRadius = CornerRadius(radius, radius)
            )
            val thumbWidth = size.width * 0.52f
            val travel = (size.width - thumbWidth).coerceAtLeast(0f)
            drawRoundRect(
                color = tpColors.blueAccent,
                topLeft = Offset(travel * fraction, 0f),
                size = Size(thumbWidth, size.height),
                cornerRadius = CornerRadius(radius, radius)
            )
        }
    }
}

@Composable
private fun TechnicalPagerIndicatorPills(
    pageCount: Int,
    currentPage: Int
) {
    val tpColors = TradePulseTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(pageCount) { idx ->
            val active = currentPage == idx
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

@Composable
private fun TechnicalCardLoadingPlaceholder(title: String) {
    val tpColors = TradePulseTheme.colors
    Ios3DCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = ConcentricTokens.HeroRadius,
        elevation = 8.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.Bold,
                    color = tpColors.textPrimary
                )
            )
            AppleSkeletonBlock(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp),
                cornerRadius = ConcentricTokens.TileRadius
            )
        }
    }
}

private enum class NewsFilterTab { ALL, BULLISH, BEARISH }

/**
 * Compact, sleek Apple Stocks-inspired Latest News card.
 * Keeps vertical height crisp & scannable (4 compact rows by default with expand toggle),
 * while full excerpts & Price Impact details appear smoothly in NewsPreviewDialog on tap.
 */
@Composable
private fun AssetSpecificNewsCard(
    asset: ResolvedAsset,
    headlines: List<MarketHeadline>,
    isLoading: Boolean,
    language: AppLanguage,
    onRefreshNews: () -> Unit,
    onSelectHeadline: (MarketHeadline) -> Unit
) {
    val isId = language == AppLanguage.ID
    val haptics = rememberTactileHaptics()
    val tpColors = TradePulseTheme.colors
    var activeFilter by remember(asset.tvSymbol) { mutableStateOf(NewsFilterTab.ALL) }
    var activeTopic by remember(asset.tvSymbol) { mutableStateOf(NewsTopic.ALL) }
    var sortOrder by remember(asset.tvSymbol) { mutableStateOf(NewsSortOrder.LATEST) }
    var isExpanded by remember(asset.tvSymbol) { mutableStateOf(false) }

    val todayLabel = remember(language) {
        val locale = if (isId) Locale("id", "ID") else Locale.US
        SimpleDateFormat("dd MMM", locale).format(Date())
    }

    val bullishCount = remember(headlines) { headlines.count { it.sentiment == NewsSentiment.BULLISH } }
    val bearishCount = remember(headlines) { headlines.count { it.sentiment == NewsSentiment.BEARISH } }
    val presentTopics = remember(headlines) {
        val distinct = headlines.map { it.topic }.distinct()
        listOf(NewsTopic.ALL) + NewsTopic.entries.filter { it != NewsTopic.ALL && it in distinct }
    }
    val filteredHeadlines = remember(headlines, activeFilter, activeTopic, sortOrder) {
        val sentimentFilter = when (activeFilter) {
            NewsFilterTab.ALL -> null
            NewsFilterTab.BULLISH -> NewsSentiment.BULLISH
            NewsFilterTab.BEARISH -> NewsSentiment.BEARISH
        }
        filterAndSortHeadlines(
            headlines = headlines,
            topic = activeTopic,
            sortOrder = sortOrder,
            sentimentFilter = sentimentFilter
        )
    }
    val visibleHeadlines = remember(filteredHeadlines, isExpanded) {
        if (isExpanded) filteredHeadlines else filteredHeadlines.take(4)
    }

    Ios3DCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("asset_specific_news_card"),
        cornerRadius = ConcentricTokens.HeroRadius,
        elevation = 10.dp
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp)) {
            // Compact Header Row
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
                            .size(40.dp)
                            .clip(RoundedCornerShape(ConcentricTokens.WellRadius))
                            .background(tpColors.blueSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Newspaper,
                            contentDescription = null,
                            tint = tpColors.blueAccent,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isId) "Berita ${asset.symbol}" else "${asset.symbol} News",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = tpColors.textPrimary,
                                fontSize = 15.5.sp
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isId) "Terbaru • $todayLabel" else "Updated • $todayLabel",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = tpColors.textMuted,
                                fontSize = 11.sp
                            ),
                            maxLines = 1
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (headlines.isNotEmpty()) {
                        LiquidGlassChromeSurface(
                            modifier = Modifier.testTag("asset_news_sort_button"),
                            shape = CircleShape,
                            cornerRadius = 50.dp,
                            elevation = 4.dp,
                            onClick = {
                                haptics.selectionTick()
                                val entries = NewsSortOrder.entries
                                sortOrder = entries[(entries.indexOf(sortOrder) + 1) % entries.size]
                            }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SwapVert,
                                    contentDescription = if (isId) "Urutkan" else "Sort",
                                    tint = tpColors.blueAccent,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (isId) sortOrder.labelId else sortOrder.labelEn,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = tpColors.textPrimary
                                    )
                                )
                            }
                        }
                    }

                    LiquidGlassChromeSurface(
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("refresh_asset_news_button"),
                        shape = CircleShape,
                        cornerRadius = 22.dp,
                        elevation = 4.dp,
                        onClick = if (!isLoading) {
                            {
                                haptics.tap()
                                onRefreshNews()
                            }
                        } else null
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isLoading) {
                                AppleShimmerPill(width = 20.dp, height = 20.dp)
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = if (isId) "Segarkan berita" else "Refresh news",
                                    tint = tpColors.blueAccent,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Compact Topic + Sentiment Filter Chips
            if (headlines.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (presentTopics.size > 2) {
                        presentTopics.forEach { topic ->
                            val count = if (topic == NewsTopic.ALL) headlines.size else headlines.count { it.topic == topic }
                            NewsFilterChip(
                                label = "${if (isId) topic.labelId else topic.labelEn} ($count)",
                                selected = activeTopic == topic,
                                onClick = {
                                    haptics.selectionTick()
                                    activeTopic = topic
                                }
                            )
                        }
                    }
                    NewsFilterChip(
                        label = "${if (isId) "Semua" else "All"} (${headlines.size})",
                        selected = activeFilter == NewsFilterTab.ALL && activeTopic == NewsTopic.ALL,
                        onClick = {
                            haptics.selectionTick()
                            activeFilter = NewsFilterTab.ALL
                            activeTopic = NewsTopic.ALL
                        }
                    )
                    NewsFilterChip(
                        label = "Bullish ($bullishCount)",
                        selected = activeFilter == NewsFilterTab.BULLISH,
                        onClick = {
                            haptics.selectionTick()
                            activeFilter = if (activeFilter == NewsFilterTab.BULLISH) NewsFilterTab.ALL else NewsFilterTab.BULLISH
                        }
                    )
                    NewsFilterChip(
                        label = "Bearish ($bearishCount)",
                        selected = activeFilter == NewsFilterTab.BEARISH,
                        onClick = {
                            haptics.selectionTick()
                            activeFilter = if (activeFilter == NewsFilterTab.BEARISH) NewsFilterTab.ALL else NewsFilterTab.BEARISH
                        }
                    )
                }
            }

            Spacer(Modifier.height(6.dp))

            when {
                isLoading -> {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(vertical = 8.dp)
                    ) {
                        AppleSkeletonBlock(
                            modifier = Modifier
                                .fillMaxWidth(0.48f)
                                .height(13.dp),
                            cornerRadius = 7.dp
                        )
                        repeat(3) {
                            AppleAssetRowSkeleton()
                        }
                    }
                }

                filteredHeadlines.isEmpty() -> {
                    Text(
                        text = if (headlines.isEmpty()) {
                            if (isId) {
                                "Belum ada berita hari ini untuk ${asset.symbol}."
                            } else {
                                "No headlines found today for ${asset.symbol}."
                            }
                        } else {
                            if (isId) "Tidak ada berita pada kategori ini." else "No headlines match this filter."
                        },
                        style = MaterialTheme.typography.bodySmall.copy(color = tpColors.textMuted),
                        modifier = Modifier.padding(vertical = 6.dp)
                    )
                }

                else -> {
                    Column {
                        visibleHeadlines.forEachIndexed { idx, item ->
                            AssetNewsCompactRow(
                                headline = item,
                                fallbackSymbol = asset.symbol,
                                isId = isId,
                                onClick = {
                                    haptics.tap()
                                    onSelectHeadline(item)
                                }
                            )
                            if (idx < visibleHeadlines.lastIndex) {
                                HorizontalDivider(thickness = 0.5.dp, color = tpColors.hairline)
                            }
                        }

                        if (filteredHeadlines.size > 4) {
                            Spacer(Modifier.height(4.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(tpColors.subtleSurface)
                                    .clickable {
                                        haptics.selectionTick()
                                        isExpanded = !isExpanded
                                    }
                                    .padding(vertical = 7.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isExpanded) {
                                        if (isId) "Tampilkan Ringkas" else "Show Less"
                                    } else {
                                        if (isId) "Lihat Semua Berita (${filteredHeadlines.size})" else "Show All News (${filteredHeadlines.size})"
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = tpColors.blueAccent
                                    )
                                )
                                Spacer(Modifier.width(4.dp))
                                Icon(
                                    imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = null,
                                    tint = tpColors.blueAccent,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NewsFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val tpColors = TradePulseTheme.colors
    Surface(
        modifier = Modifier
            .clip(CircleShape)
            .clickable(onClick = onClick),
        shape = CircleShape,
        color = if (selected) tpColors.blueAccent else tpColors.pillBg
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                color = if (selected) Color.White else tpColors.textSecondary
            ),
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun AssetNewsCompactRow(
    headline: MarketHeadline,
    fallbackSymbol: String,
    isId: Boolean,
    onClick: () -> Unit
) {
    val tpColors = TradePulseTheme.colors
    val (sentDotColor, sentBg, sentInk, sentLabel) = when (headline.sentiment) {
        NewsSentiment.BULLISH -> listOf(AppleGreen, tpColors.greenSoft, tpColors.greenText, "Bullish")
        NewsSentiment.BEARISH -> listOf(AppleRed, tpColors.redSoft, tpColors.redText, "Bearish")
        NewsSentiment.NEUTRAL -> listOf(tpColors.blueAccent, tpColors.blueSoft, tpColors.blueOnSoft, if (isId) "Netral" else "Neutral")
    }
    val metaText = listOfNotNull(
        headline.source.takeIf { it.isNotBlank() },
        headline.publishedTimeLabel.takeIf { it.isNotBlank() }
    ).joinToString(" • ")

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        NewsThumbnailImage(
            imageUrl = headline.imageUrl,
            relatedSymbol = headline.relatedSymbol.ifBlank { fallbackSymbol },
            topic = headline.topic,
            width = 58.dp,
            height = 58.dp,
            cornerRadius = 14.dp
        )
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(tpColors.blueSoft)
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = if (isId) headline.topic.labelId else headline.topic.labelEn,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = tpColors.blueAccent
                        )
                    )
                }
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(sentBg as Color)
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(sentDotColor as Color)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = sentLabel as String,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = sentInk as Color
                        )
                    )
                }

                if (metaText.isNotBlank()) {
                    Text(
                        text = metaText,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            color = tpColors.textMuted
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(Modifier.height(4.dp))

            Text(
                text = headline.title,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    color = tpColors.textPrimary,
                    fontSize = 13.5.sp,
                    lineHeight = 18.sp
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            if (headline.excerpt.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = headline.excerpt,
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

        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = tpColors.textSubtle,
            modifier = Modifier.size(22.dp)
        )
    }
}

/**
 * Single clean Unified Summary Card on the Asset Detail primary screen.
 * Keeps raw indicator tables/badges completely hidden in the background engine and presents:
 * - Clean plain-text summary & action guidance (zero Markdown)
 * - Quantitative 5-Factor Per-Asset Fear & Greed Index (0-100)
 * - 3 Key Price Levels (Area Beli, Stop Loss, Target TP) + Fibonacci guidance
 * - Persistent-until-Refresh AI Validation & Synthesis status
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UnifiedAssetSummaryCard(
    analysis: TechnicalAnalysisResult,
    aiState: AiSynthesisUiState,
    aiFromCache: Boolean,
    aiUpdatedAt: String,
    aiValidation: AiDataValidation?,
    isRefreshingValidation: Boolean,
    strategyMode: StrategyMode,
    language: AppLanguage,
    formatPrice: (Double) -> String,
    onToggleStrategyMode: () -> Unit,
    onRefreshAi: () -> Unit,
    onOpenUrl: (String) -> Unit,
    timingPlan: com.example.domain.ActionableTradeTimingPlan? = null
) {
    val isId = language == AppLanguage.ID
    val haptics = rememberTactileHaptics()
    val tpColors = TradePulseTheme.colors
    val isAiLoading = aiState is AiSynthesisUiState.Loading || isRefreshingValidation
    val fg = analysis.assetFearAndGreed
    val plan = analysis.tradingPlan

    val (decisionBg, decisionInk, scoreColor) = when (analysis.decision) {
        TradeDecision.STRONG_BUY -> Triple(tpColors.greenSoft, tpColors.greenText, AppleGreen)
        TradeDecision.WAIT_AND_SEE -> Triple(tpColors.amberSoft, tpColors.amberText, AppleAmber)
        TradeDecision.AVOID -> Triple(tpColors.redSoft, tpColors.redText, AppleRed)
    }

    val fgColor = when (fg.zone) {
        FearAndGreedZone.EXTREME_FEAR -> AppleRed
        FearAndGreedZone.FEAR -> Color(0xFFFF6B35)
        FearAndGreedZone.NEUTRAL -> AppleAmber
        FearAndGreedZone.GREED -> Color(0xFF30D158)
        FearAndGreedZone.EXTREME_GREED -> AppleGreen
    }

    val fgBg = when (fg.zone) {
        FearAndGreedZone.EXTREME_FEAR, FearAndGreedZone.FEAR -> tpColors.redSoft
        FearAndGreedZone.NEUTRAL -> tpColors.amberSoft
        FearAndGreedZone.GREED, FearAndGreedZone.EXTREME_GREED -> tpColors.greenSoft
    }

    val adaptive = TradePulseTheme.adaptive
    Box(modifier = Modifier.fillMaxWidth()) {
        Ios3DCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("unified_asset_summary_card"),
            cornerRadius = ConcentricTokens.HeroRadius,
            elevation = 12.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(TechnicalCardLayoutTokens.CardOuterPadding),
                verticalArrangement = Arrangement.spacedBy(TechnicalCardLayoutTokens.CardSectionGap)
            ) {
                // 1. Synchronized Apple HIG Header Row (Icon + Title/Mode Subtitle + Voice & Refresh Controls)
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
                                .size(TechnicalCardLayoutTokens.HeaderIconSize)
                                .clip(CircleShape)
                                .background(tpColors.blueSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = tpColors.blueAccent,
                                modifier = Modifier.size(TechnicalCardLayoutTokens.HeaderIconInnerSize)
                            )
                        }
                        Spacer(Modifier.width(TechnicalCardLayoutTokens.HeaderIconGap))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = if (isId) "Ringkasan Cerdas" else "Smart Summary",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = tpColors.textPrimary
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                LiquidGlassChromeSurface(
                                    modifier = Modifier.testTag("detail_strategy_mode_badge"),
                                    shape = CircleShape,
                                    cornerRadius = 50.dp,
                                    elevation = 3.dp,
                                    tintColor = tpColors.blueAccent,
                                    onClick = {
                                        haptics.selectionTick()
                                        onToggleStrategyMode()
                                    }
                                ) {
                                    Text(
                                        text = if (strategyMode == StrategyMode.INVESTING) "Investing" else "Trading",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = adaptive.constrainedBadgeSp(10f).sp,
                                            fontWeight = FontWeight.Bold,
                                            color = tpColors.blueOnSoft
                                        ),
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            val validation = aiValidation
                            val statusSubtitle = when {
                                validation?.fromCache == true && validation.checkedAt.isNotBlank() ->
                                    if (isId) "Terverifikasi • ${validation.checkedAt}" else "Verified • ${validation.checkedAt}"
                                validation != null && validation.checkedAt.isNotBlank() ->
                                    if (isId) "Feed Bursa Live • ${validation.checkedAt}" else "Live Exchange • ${validation.checkedAt}"
                                aiFromCache && aiUpdatedAt.isNotBlank() ->
                                    if (isId) "Tersimpan • $aiUpdatedAt" else "Saved • $aiUpdatedAt"
                                else ->
                                    if (isId) "Sintesis Kuantitatif & Rencana Eksekusi" else "Quantitative Synthesis & Action Plan"
                            }
                            Text(
                                text = statusSubtitle,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = tpColors.textMuted,
                                    fontSize = 11.sp
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(Modifier.width(6.dp))

                    val summaryTts = rememberTradePulseTts()
                    val spokenSummaryText = remember(analysis, aiState, language) {
                        when (aiState) {
                            is AiSynthesisUiState.Success -> {
                                val s = aiState.synthesis
                                listOf(
                                    s.headlineVerdict,
                                    s.executiveSummary,
                                    s.catalystAndNews,
                                    s.technicalInsight,
                                    s.actionPlan,
                                    s.riskGuard
                                ).filter { it.isNotBlank() }.joinToString(". ")
                            }
                            else -> listOf(
                                analysis.report.cleanSummary,
                                analysis.report.actionGuidance
                            ).filter { it.isNotBlank() }.joinToString(". ")
                        }
                    }
                    LaunchedEffect(analysis.symbol, aiState) {
                        if (aiState is AiSynthesisUiState.Loading) summaryTts.stop()
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (spokenSummaryText.isNotBlank() && !summaryTts.isUnavailable) {
                            val isSpeaking = summaryTts.isSpeaking
                            IconButton(
                                onClick = {
                                    haptics.tap()
                                    if (isSpeaking) summaryTts.stop() else summaryTts.speak(spokenSummaryText, language)
                                },
                                enabled = summaryTts.isReady && !isAiLoading,
                                modifier = Modifier
                                    .size(adaptive.minTouchTargetDp.dp)
                                    .clip(CircleShape)
                                    .background(if (isSpeaking) tpColors.redSoft else tpColors.pillBg)
                                    .testTag("smart_summary_tts_button")
                            ) {
                                Icon(
                                    imageVector = if (isSpeaking) Icons.Rounded.StopCircle else Icons.Rounded.VolumeUp,
                                    contentDescription = if (isSpeaking) {
                                        if (isId) "Hentikan suara ringkasan" else "Stop summary voice"
                                    } else {
                                        if (isId) "Dengarkan ringkasan cerdas" else "Listen to smart summary"
                                    },
                                    tint = if (isSpeaking) tpColors.redText else tpColors.blueAccent,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        }

                        IconButton(
                            onClick = {
                                haptics.tap()
                                summaryTts.stop()
                                onRefreshAi()
                            },
                            enabled = !isAiLoading,
                            modifier = Modifier
                                .size(adaptive.minTouchTargetDp.dp)
                                .clip(CircleShape)
                                .background(tpColors.pillBg)
                                .testTag("refresh_ai_synthesis_button")
                        ) {
                            if (isAiLoading) {
                                AppleShimmerPill(width = 20.dp, height = 20.dp)
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = if (isId) "Segarkan analisis AI" else "Refresh AI analysis",
                                    tint = tpColors.blueAccent,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        }
                    }
                }

                // 2. Unified Verdict + Score + Per-Asset Fear & Greed Hero Tile (replaces 3 separate blocks)
                Ios3DSubTile(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = TechnicalCardLayoutTokens.HeroTileCornerRadius
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                horizontal = TechnicalCardLayoutTokens.HeroTilePaddingH,
                                vertical = TechnicalCardLayoutTokens.HeroTilePaddingV
                            ),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Top Row: Decision Pill + Score on Left | Fear & Greed Badge on Right
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(decisionBg)
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = analysis.decisionLabel,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = adaptive.constrainedBadgeSp(11f).sp,
                                            fontWeight = FontWeight.Bold,
                                            color = decisionInk
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = "${analysis.totalScore}/100",
                                    style = TabularMonoTextStyle.copy(
                                        fontSize = adaptive.constrainedBadgeSp(13.5f).sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = scoreColor
                                    ),
                                    maxLines = 1
                                )
                            }

                            Spacer(Modifier.width(8.dp))

                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(fgBg)
                                    .padding(horizontal = 9.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(fgColor)
                                )
                                Text(
                                    text = "F&G ${fg.score} • ${fg.displayLabel}",
                                    style = TabularMonoTextStyle.copy(
                                        fontSize = adaptive.constrainedBadgeSp(10.5f).sp,
                                        fontWeight = FontWeight.Bold,
                                        color = fgColor
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        // Slim Fear & Greed meter bar
                        LinearProgressIndicator(
                            progress = { (fg.score / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(CircleShape),
                            color = fgColor,
                            trackColor = tpColors.pillBg
                        )

                        // Concise Headline Takeaway or Clean Quantitative Summary
                        val aiSuccess = (aiState as? AiSynthesisUiState.Success)?.synthesis
                        val primaryHeadline = aiSuccess?.headlineVerdict?.takeIf { it.isNotBlank() }
                        if (primaryHeadline != null) {
                            Text(
                                text = primaryHeadline,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = tpColors.textPrimary,
                                    fontSize = 13.5.sp,
                                    lineHeight = 19.sp
                                )
                            )
                        } else if (analysis.report.cleanSummary.isNotBlank()) {
                            Text(
                                text = analysis.report.cleanSummary,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = tpColors.textPrimary,
                                    fontSize = 13.sp,
                                    lineHeight = 19.sp
                                )
                            )
                        }

                        val secondaryGuidance = if (primaryHeadline != null) {
                            analysis.report.actionGuidance.ifBlank { fg.guidance }
                        } else {
                            analysis.report.actionGuidance.ifBlank { fg.guidance }
                        }
                        if (secondaryGuidance.isNotBlank()) {
                            Text(
                                text = secondaryGuidance,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = tpColors.textSecondary,
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            )
                        }
                    }
                }

                // 3. Synchronized 3-Column Execution Price Levels (Area Beli | Stop Loss | Target TP)
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val buyLabel = if (strategyMode == StrategyMode.INVESTING) {
                        if (isId) "Area Akumulasi" else "Buy Zone"
                    } else {
                        if (isId) "Area Beli" else "Buy Zone"
                    }
                    if (maxWidth < 400.dp) {
                        Column(verticalArrangement = Arrangement.spacedBy(TechnicalCardLayoutTokens.BottomStripGap)) {
                            CompactKeyLevelTile(
                                label = buyLabel,
                                value = "${formatPrice(plan.entryLow)} – ${formatPrice(plan.entryHigh)}",
                                subBadge = "Entry",
                                accent = tpColors.blueOnSoft,
                                badgeBg = tpColors.blueSoft,
                                borderAccent = tpColors.blueAccent,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(TechnicalCardLayoutTokens.BottomStripGap)
                            ) {
                                CompactKeyLevelTile(
                                    label = "Stop Loss",
                                    value = formatPrice(plan.stopLoss),
                                    subBadge = "-${plan.riskPercent}%",
                                    accent = tpColors.redText,
                                    badgeBg = tpColors.redSoft,
                                    borderAccent = tpColors.redAccent,
                                    modifier = Modifier.weight(1f)
                                )
                                CompactKeyLevelTile(
                                    label = "Target TP",
                                    value = formatPrice(plan.tp1),
                                    subBadge = "+${plan.rewardPercent}%",
                                    accent = tpColors.greenText,
                                    badgeBg = tpColors.greenSoft,
                                    borderAccent = tpColors.greenAccent,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(TechnicalCardLayoutTokens.BottomStripGap)
                        ) {
                            CompactKeyLevelTile(
                                label = buyLabel,
                                value = formatPrice(plan.entryLow),
                                subBadge = "– ${formatPrice(plan.entryHigh)}",
                                accent = tpColors.blueOnSoft,
                                badgeBg = tpColors.blueSoft,
                                borderAccent = tpColors.blueAccent,
                                modifier = Modifier.weight(1f)
                            )
                            CompactKeyLevelTile(
                                label = "Stop Loss",
                                value = formatPrice(plan.stopLoss),
                                subBadge = "-${plan.riskPercent}%",
                                accent = tpColors.redText,
                                badgeBg = tpColors.redSoft,
                                borderAccent = tpColors.redAccent,
                                modifier = Modifier.weight(1f)
                            )
                            CompactKeyLevelTile(
                                label = "Target TP",
                                value = formatPrice(plan.tp1),
                                subBadge = "+${plan.rewardPercent}%",
                                accent = tpColors.greenText,
                                badgeBg = tpColors.greenSoft,
                                borderAccent = tpColors.greenAccent,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // 3b. Unified Execution Timing Decision (Kapan Beli / Harga Beli / Kapan Jual / Fix Hari Ini?)
                if (timingPlan != null) {
                    UnifiedTimingExecutionBox(
                        timingPlan = timingPlan,
                        language = language,
                        formatPrice = formatPrice
                    )
                }

                // 4. Compact Interactive AI Synthesis Section (Swipeable/Tabbed Deck — Zero Long Vertical Scroll)
                when (aiState) {
                    is AiSynthesisUiState.Loading -> {
                        AiLiquidFlowLoadingBox(
                            statusText = if (isId) {
                                "Memvalidasi harga & menyusun wawasan AI..."
                            } else {
                                "Validating price & synthesizing AI insights..."
                            },
                            progress = aiState.progress,
                            language = language
                        )
                    }

                    is AiSynthesisUiState.Success -> {
                        val s: AiAssetSynthesis = aiState.synthesis
                        val insightPages = remember(s, isId, tpColors.isDark) {
                            buildList {
                                if (s.executiveSummary.isNotBlank()) {
                                    add(
                                        SmartInsightSpec(
                                            tabLabel = if (isId) "Gambaran" else "Overview",
                                            title = if (isId) "Gambaran Utama" else "Executive Overview",
                                            body = s.executiveSummary,
                                            icon = Icons.Rounded.AutoAwesome,
                                            accentColor = tpColors.blueAccent,
                                            accentBg = tpColors.blueSoft
                                        )
                                    )
                                }
                                if (s.actionPlan.isNotBlank()) {
                                    add(
                                        SmartInsightSpec(
                                            tabLabel = if (isId) "Aksi" else "Action",
                                            title = if (isId) "Rencana Aksi & Strategi" else "Action Plan & Strategy",
                                            body = s.actionPlan,
                                            icon = Icons.Rounded.TrendingUp,
                                            accentColor = tpColors.greenAccent,
                                            accentBg = tpColors.greenSoft
                                        )
                                    )
                                }
                                if (s.technicalInsight.isNotBlank()) {
                                    add(
                                        SmartInsightSpec(
                                            tabLabel = if (isId) "Teknikal" else "Technical",
                                            title = if (isId) "Struktur & Konfluensi Teknikal" else "Technical Structure",
                                            body = s.technicalInsight,
                                            icon = Icons.Rounded.ShowChart,
                                            accentColor = Color(0xFF38BDF8),
                                            accentBg = Color(0xFF38BDF8).copy(alpha = if (tpColors.isDark) 0.18f else 0.14f)
                                        )
                                    )
                                }
                                if (s.catalystAndNews.isNotBlank()) {
                                    add(
                                        SmartInsightSpec(
                                            tabLabel = if (isId) "Katalis" else "Catalysts",
                                            title = if (isId) "Katalis & Sentimen Berita" else "Catalysts & News",
                                            body = s.catalystAndNews,
                                            icon = Icons.Rounded.Public,
                                            accentColor = tpColors.amberAccent,
                                            accentBg = tpColors.amberSoft
                                        )
                                    )
                                }
                                if (s.riskGuard.isNotBlank()) {
                                    add(
                                        SmartInsightSpec(
                                            tabLabel = if (isId) "Risiko" else "Risk",
                                            title = if (isId) "Batas Risiko & Invalidasi" else "Risk Guard & Invalidation",
                                            body = s.riskGuard,
                                            icon = Icons.Rounded.Shield,
                                            accentColor = tpColors.redAccent,
                                            accentBg = tpColors.redSoft
                                        )
                                    )
                                }
                            }
                        }

                        if (insightPages.isNotEmpty()) {
                            val insightPagerState = rememberPagerState(
                                initialPage = 0,
                                pageCount = { insightPages.size }
                            )
                            val insightScope = rememberCoroutineScope()

                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                GoogleStyleSlidingTabBar(
                                    tabs = insightPages.map { it.tabLabel },
                                    pagerState = insightPagerState,
                                    tagPrefix = "smart_summary_tab_",
                                    onSelectPage = { idx ->
                                        haptics.selectionTick()
                                        insightScope.launch { insightPagerState.animateScrollToPage(idx) }
                                    }
                                )

                                HorizontalPager(
                                    state = insightPagerState,
                                    pageSpacing = 10.dp,
                                    beyondViewportPageCount = 0,
                                    verticalAlignment = Alignment.Top,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .animateContentSize(animationSpec = tween(200))
                                        .testTag("smart_summary_insight_pager")
                                ) { pageIdx ->
                                    val spec = insightPages[pageIdx]
                                    val isCatalystTab = spec.icon == Icons.Rounded.Public
                                    if (isCatalystTab) {
                                        MacroCatalystInsightCard(
                                            body = spec.body,
                                            analysis = analysis,
                                            isId = isId,
                                            updatedAt = aiUpdatedAt,
                                            pageNumber = pageIdx + 1,
                                            totalPages = insightPages.size,
                                            engineBadge = if (s.usedCloudAi) {
                                                s.engineLabel.ifBlank { "Gemini AI" }
                                            } else {
                                                if (isId) "Kuantitatif 7-Tahap" else "7-Stage Quant"
                                            }
                                        )
                                    } else {
                                        SmartSummaryInsightTile(
                                            title = spec.title,
                                            body = spec.body,
                                            icon = spec.icon,
                                            accentColor = spec.accentColor,
                                            accentBg = spec.accentBg,
                                            pageNumber = pageIdx + 1,
                                            totalPages = insightPages.size,
                                            engineBadge = if (s.usedCloudAi) {
                                                s.engineLabel.ifBlank { "Gemini AI" }
                                            } else {
                                                if (isId) "Kuantitatif 7-Tahap" else "7-Stage Quant"
                                            }
                                        )
                                    }
                                }

                                GoogleStylePagerProgressTrack(
                                    pagerState = insightPagerState,
                                    pageCount = insightPages.size
                                )
                            }
                        }
                    }

                    is AiSynthesisUiState.AlgorithmicFallback -> {
                        if (aiState.reason.isNotBlank()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(tpColors.amberSoft)
                                    .padding(horizontal = 10.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    text = aiState.reason,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        color = tpColors.amberText,
                                        lineHeight = 16.sp
                                    )
                                )
                            }
                        }
                    }

                    is AiSynthesisUiState.Idle -> {
                        // Compact footer status bar when AI synthesis has not been triggered manually yet
                        val validation = aiValidation
                        val (valDot, valLabel) = when (validation?.status) {
                            AiValidationStatus.VERIFIED -> tpColors.greenAccent to (if (isId) "Harga Terverifikasi" else "Price Verified")
                            AiValidationStatus.ANOMALY_WARNING -> tpColors.amberAccent to (if (isId) "Periksa Anomali Data" else "Data Warning")
                            else -> tpColors.blueAccent to (if (isId) "Perhitungan Resmi Bursa Aktif" else "Live Exchange Calculation Active")
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = TechnicalCardLayoutTokens.FooterRowMinHeight)
                                .clip(RoundedCornerShape(TechnicalCardLayoutTokens.FooterCornerRadius))
                                .background(tpColors.subtleSurface)
                                .clickable {
                                    haptics.tap()
                                    onRefreshAi()
                                }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(valDot)
                                )
                                Text(
                                    text = plan.fibonacciUsageNote.ifBlank { valLabel },
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 11.sp,
                                        color = tpColors.textSecondary,
                                        fontWeight = FontWeight.Medium
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (isId) "Analisis AI →" else "AI Insights →",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = tpColors.blueAccent
                                ),
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        AiFlowAnimatedBorderOverlay(
            isActive = isAiLoading,
            cornerRadius = ConcentricTokens.HeroRadius,
            modifier = Modifier.matchParentSize()
        )
    }
}

private data class SmartInsightSpec(
    val tabLabel: String,
    val title: String,
    val body: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val accentColor: Color,
    val accentBg: Color
)

@Composable
private fun CompactKeyLevelTile(
    label: String,
    value: String,
    subBadge: String,
    accent: Color,
    badgeBg: Color,
    borderAccent: Color = accent,
    modifier: Modifier = Modifier
) {
    val tpColors = TradePulseTheme.colors
    val tileSurface = if (tpColors.isDark) Color(0xFF1C1C1E) else Color(0xFFF8FAFC)
    val borderColor = borderAccent.copy(alpha = if (tpColors.isDark) 0.48f else 0.34f)
    val tileShape = RoundedCornerShape(TechnicalCardLayoutTokens.BottomTileCornerRadius)
    Box(
        modifier = modifier
            .heightIn(min = TechnicalCardLayoutTokens.BottomTileMinHeight)
            .clip(tileShape)
            .background(tileSurface)
            .border(BorderStroke(1.dp, borderColor), tileShape)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.5.dp)
                            .clip(CircleShape)
                            .background(borderAccent)
                    )
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.5.sp,
                            color = tpColors.textSecondary,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (subBadge.isNotBlank()) {
                    Spacer(Modifier.width(4.dp))
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(badgeBg)
                            .padding(horizontal = 6.dp, vertical = 1.5.dp)
                    ) {
                        Text(
                            text = subBadge,
                            style = TabularMonoTextStyle.copy(
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = accent
                            ),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
            Text(
                text = value,
                style = TabularMonoTextStyle.copy(
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = tpColors.textPrimary
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SmartSummaryInsightTile(
    title: String,
    body: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accentColor: Color,
    accentBg: Color,
    pageNumber: Int = 1,
    totalPages: Int = 1,
    engineBadge: String = ""
) {
    if (body.isBlank()) return
    val tpColors = TradePulseTheme.colors
    Ios3DSubTile(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = TechnicalCardLayoutTokens.HeroTileCornerRadius
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = TechnicalCardLayoutTokens.HeroTilePaddingH,
                    vertical = TechnicalCardLayoutTokens.HeroTilePaddingV
                ),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(accentBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = tpColors.textPrimary,
                            fontSize = 12.5.sp
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (engineBadge.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(tpColors.subtleSurface)
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = engineBadge,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = tpColors.textMuted
                                ),
                                maxLines = 1
                            )
                        }
                    }
                    Text(
                        text = "$pageNumber/$totalPages",
                        style = TabularMonoTextStyle.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = accentColor
                        )
                    )
                }
            }
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = tpColors.textSecondary,
                    fontSize = 13.sp,
                    lineHeight = 19.5.sp
                )
            )
        }
    }
}

@Composable
private fun MacroCatalystInsightCard(
    body: String,
    analysis: TechnicalAnalysisResult,
    isId: Boolean,
    updatedAt: String,
    pageNumber: Int,
    totalPages: Int,
    engineBadge: String
) {
    if (body.isBlank()) return
    val tpColors = TradePulseTheme.colors
    val isDark = tpColors.isDark
    val haptics = rememberTactileHaptics()
    var isDetailsExpanded by rememberSaveable(analysis.symbol) { mutableStateOf(false) }

    val cardBg = if (isDark) Color(0xFF1C1C1E) else Color(0xFFFFFFFF)
    val nestedBg = if (isDark) Color(0xFF2C2C2E) else Color(0xFFF5F5F7)
    val digestInk = if (isDark) Color(0xFFF5F5F7) else Color(0xFF1D1D1F)

    val fgScore = analysis.assetFearAndGreed.score
    val isBullish = analysis.decision == TradeDecision.STRONG_BUY || fgScore >= 58
    val isRiskOff = analysis.decision == TradeDecision.AVOID || fgScore <= 38
    val (statusLabel, statusColor) = when {
        isRiskOff -> "• Risk-Off" to (if (isDark) Color(0xFFFF453A) else AppleRed)
        isBullish -> "• Bullish Catalyst" to (if (isDark) Color(0xFF30D158) else AppleGreen)
        else -> "• Neutral" to tpColors.textSecondary
    }
    val macroRiskPct = (100 - fgScore).coerceIn(15, 92)
    val macroRiskColor = when {
        macroRiskPct >= 65 -> if (isDark) Color(0xFFFF453A) else AppleRed
        macroRiskPct >= 48 -> AppleAmber
        else -> if (isDark) Color(0xFF30D158) else AppleGreen
    }
    val sentimentLabel = when {
        fgScore >= 58 -> if (isId) "Bullish" else "Bullish"
        fgScore <= 40 -> if (isId) "Bearish" else "Bearish"
        else -> if (isId) "Netral" else "Neutral"
    }
    val sentimentColor = when {
        fgScore >= 58 -> if (isDark) Color(0xFF30D158) else AppleGreen
        fgScore <= 40 -> if (isDark) Color(0xFFFF453A) else AppleRed
        else -> tpColors.blueAccent
    }
    val impactLabel = when {
        analysis.totalScore >= 72 -> if (isId) "Tinggi" else "High"
        analysis.totalScore >= 48 -> if (isId) "Moderat" else "Moderate"
        else -> if (isId) "Defensif" else "Defensive"
    }

    val sentences = remember(body) {
        body.split(Regex("(?<=[.!?])\\s+"))
            .map { it.trim() }
            .filter { it.isNotBlank() }
    }
    val headlineDigest = sentences.firstOrNull() ?: body.trim()
    val catalystBullets = remember(sentences, body) {
        val list = if (sentences.size > 1) sentences.take(3) else listOf(body.trim())
        list.take(3)
    }
    val syncMeta = updatedAt.ifBlank { if (isId) "Live" else "Live" }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(cardBg)
            .border(0.5.dp, tpColors.hairline, RoundedCornerShape(26.dp))
            .testTag("detail_macro_catalyst_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Compact Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(statusColor.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Public,
                            contentDescription = "Macro & Catalyst Analysis",
                            tint = statusColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = "Macro & Catalyst Analysis",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = tpColors.textPrimary
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(statusColor.copy(alpha = 0.14f))
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = statusLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = statusColor
                                    ),
                                    maxLines = 1
                                )
                            }
                            Text(
                                text = "$syncMeta • $pageNumber/$totalPages",
                                style = TabularMonoTextStyle.copy(
                                    fontSize = 10.sp,
                                    color = tpColors.textMuted
                                ),
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // 2. Headline Digest (2 lines, high contrast)
            Text(
                text = headlineDigest,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.Medium,
                    color = digestInk
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            // 3. Bento Metric Row (3 Sub-Wells 16.dp)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    Triple(if (isId) "Risiko Makro" else "Macro Stress", "$macroRiskPct%", macroRiskColor),
                    Triple(if (isId) "Sentimen Berita" else "News Sentiment", sentimentLabel, sentimentColor),
                    Triple(if (isId) "Dampak Katalis" else "Catalyst Impact", impactLabel, tpColors.blueAccent)
                ).forEach { (metricLabel, metricVal, metricTint) ->
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .background(metricTint.copy(alpha = if (isDark) 0.15f else 0.12f))
                            .border(0.5.dp, metricTint.copy(alpha = 0.22f), RoundedCornerShape(16.dp))
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = metricLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.5.sp,
                                color = tpColors.textSecondary
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = metricVal,
                            style = TabularMonoTextStyle.copy(
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = metricTint
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // 4. Inset Grouped Catalyst List (Max 3 key points)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(nestedBg)
                    .border(0.5.dp, tpColors.hairline, RoundedCornerShape(16.dp))
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            ) {
                catalystBullets.forEachIndexed { idx, bullet ->
                    if (idx > 0) {
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 16.dp),
                            thickness = 0.5.dp,
                            color = tpColors.hairline
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(top = 5.dp)
                                .size(6.5.dp)
                                .clip(CircleShape)
                                .background(statusColor)
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = bullet,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 12.5.sp,
                                    lineHeight = 17.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = tpColors.textPrimary
                                ),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${engineBadge.ifBlank { "TradePulse AI" }} • $syncMeta",
                                style = TabularMonoTextStyle.copy(
                                    fontSize = 9.5.sp,
                                    color = tpColors.textMuted
                                ),
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // 5. Expandable Disclosure (Smooth AnimatedVisibility + spring)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(nestedBg)
                    .border(0.5.dp, tpColors.hairline, RoundedCornerShape(16.dp))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                        .clickable {
                            haptics.selectionTick()
                            isDetailsExpanded = !isDetailsExpanded
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("detail_macro_catalyst_disclosure"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (isId) "Detail Lengkap Katalis & Sumber" else "Full Catalyst Breakdown & Context",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            color = tpColors.textPrimary
                        )
                    )
                    Icon(
                        imageVector = if (isDetailsExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = tpColors.textMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
                AnimatedVisibility(
                    visible = isDetailsExpanded,
                    enter = expandVertically(animationSpec = spring(stiffness = 380f)) + fadeIn(),
                    exit = shrinkVertically(animationSpec = spring(stiffness = 380f)) + fadeOut()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        HorizontalDivider(thickness = 0.5.dp, color = tpColors.hairline)
                        Text(
                            text = body,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 12.sp,
                                lineHeight = 18.sp,
                                color = tpColors.textSecondary
                            )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TradingPlanCard(
    analysis: TechnicalAnalysisResult,
    strategyMode: StrategyMode,
    language: AppLanguage,
    formatPrice: (Double) -> String,
    onToggleStrategyMode: () -> Unit = {},
    timingPlan: com.example.domain.ActionableTradeTimingPlan? = null
) {
    val isId = language == AppLanguage.ID
    val haptics = rememberTactileHaptics()
    val tpColors = TradePulseTheme.colors
    val plan = analysis.tradingPlan

    Ios3DCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("trading_plan_card"),
        cornerRadius = ConcentricTokens.HeroRadius,
        elevation = 10.dp
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = if (strategyMode == StrategyMode.INVESTING) {
                            if (isId) "Rencana Akumulasi & DCA" else "Accumulation & DCA Plan"
                        } else {
                            if (isId) "Trading Plan Presisi" else "Precision Trading Plan"
                        },
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = tpColors.textPrimary
                        )
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = if (strategyMode == StrategyMode.INVESTING) {
                            if (isId) "Horizon 3–12+ bln • SL makro 2.2× ATR" else "3–12+ mo horizon • 2.2× ATR macro stop"
                        } else {
                            if (isId) "Swing 1–14 hari • SL taktis 1.5× ATR" else "1–14d swing • 1.5× ATR tactical stop"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = tpColors.textMuted,
                            fontSize = 11.sp
                        )
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(tpColors.pillBg)
                            .clickable {
                                haptics.selectionTick()
                                onToggleStrategyMode()
                            }
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = if (strategyMode == StrategyMode.INVESTING) "Investing" else "Trading",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = tpColors.textPrimary
                            )
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(tpColors.blueSoft)
                            .border(BorderStroke(0.75.dp, tpColors.blueAccent.copy(alpha = 0.35f)), CircleShape)
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "RRR 1 : ${plan.rrr}",
                            style = TabularMonoTextStyle.copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = tpColors.blueOnSoft
                            )
                        )
                    }
                }
            }

            if (timingPlan != null) {
                Spacer(Modifier.height(12.dp))
                UnifiedTimingExecutionBox(
                    timingPlan = timingPlan,
                    language = language,
                    formatPrice = formatPrice
                )
            }

            Spacer(Modifier.height(12.dp))

            val midEntry = ((plan.entryLow + plan.entryHigh) / 2.0).coerceAtLeast(1e-6)
            val tp2GainPct = (((plan.tp2 - midEntry) / midEntry) * 100.0).coerceAtLeast(plan.rewardPercent)
            val tp2GainBadge = String.format(Locale.US, "+%.1f%%", tp2GainPct)
            val tp2Ink = if (tpColors.isDark) Color(0xFF5EEAD4) else Color(0xFF0F766E)
            val tp2Soft = if (tpColors.isDark) Color(0x2E14B8A6) else Color(0xFFE6FFFA)
            val tp2Dot = if (tpColors.isDark) Color(0xFF2DD4BF) else Color(0xFF0D9488)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PlanMetricTile(
                    label = if (isId) "Zona Entry" else "Entry Zone",
                    badge = if (strategyMode == StrategyMode.INVESTING) "DCA" else "Entry",
                    value = "${formatPrice(plan.entryLow)}\n– ${formatPrice(plan.entryHigh)}",
                    accentInk = tpColors.blueOnSoft,
                    dotColor = tpColors.blueAccent,
                    badgeBg = tpColors.blueSoft,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .testTag("plan_tile_entry")
                )
                PlanMetricTile(
                    label = "Stop Loss",
                    badge = "-${plan.riskPercent}%",
                    value = formatPrice(plan.stopLoss),
                    accentInk = tpColors.redText,
                    dotColor = tpColors.redAccent,
                    badgeBg = tpColors.redSoft,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .testTag("plan_tile_sl")
                )
            }

            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PlanMetricTile(
                    label = "Target TP1",
                    badge = "+${plan.rewardPercent}%",
                    value = formatPrice(plan.tp1),
                    accentInk = tpColors.greenText,
                    dotColor = tpColors.greenAccent,
                    badgeBg = tpColors.greenSoft,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .testTag("plan_tile_tp1")
                )
                PlanMetricTile(
                    label = "Target TP2",
                    badge = "$tp2GainBadge • Ext",
                    value = formatPrice(plan.tp2),
                    accentInk = tp2Ink,
                    dotColor = tp2Dot,
                    badgeBg = tp2Soft,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .testTag("plan_tile_tp2")
                )
            }

            Spacer(Modifier.height(10.dp))

            // Spacious 2-row Zona DCA card — eliminates horizontal text collision on NVDA, IDR, and BTC
            val dcaLow = minOf(plan.dcaZoneLow, plan.dcaZoneHigh)
            val dcaHigh = maxOf(plan.dcaZoneLow, plan.dcaZoneHigh)
            val inDcaZone = analysis.lastPrice in dcaLow..dcaHigh
            val belowDcaZone = analysis.lastPrice < dcaLow
            val dcaStatusText = when {
                inDcaZone -> if (isId) "Di Zona DCA" else "In DCA Zone"
                belowDcaZone -> if (isId) "Diskon Dalam" else "Deep Discount"
                else -> if (isId) "Pantau Pullback" else "Watch Pullback"
            }
            val dcaStatusBg = when {
                inDcaZone || belowDcaZone -> tpColors.greenSoft
                else -> tpColors.amberSoft
            }
            val dcaStatusInk = when {
                inDcaZone || belowDcaZone -> tpColors.greenText
                else -> tpColors.amberText
            }
            Ios3DSubTile(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("trading_plan_dca_zone_card"),
                cornerRadius = ConcentricTokens.TileRadius,
                containerColor = tpColors.subtleSurface
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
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
                                text = if (isId) "Zona DCA Optimal" else "Optimal DCA Zone",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = tpColors.textPrimary
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Fibonacci 50.0% – 61.8%",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.sp,
                                    color = tpColors.textMuted
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(dcaStatusBg)
                                .border(BorderStroke(0.75.dp, dcaStatusInk.copy(alpha = 0.35f)), CircleShape)
                                .padding(horizontal = 9.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = dcaStatusText,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = dcaStatusInk
                                ),
                                maxLines = 1
                            )
                        }
                    }

                    HorizontalDivider(thickness = 0.5.dp, color = tpColors.hairline)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = if (isId) "Batas Bawah (61.8%)" else "Lower Bound (61.8%)",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.5.sp,
                                    color = tpColors.textMuted,
                                    fontWeight = FontWeight.Medium
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = formatPrice(dcaLow),
                                style = TabularMonoTextStyle.copy(
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = tpColors.textPrimary
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(30.dp)
                                .background(tpColors.hairline)
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = if (isId) "Batas Atas (50.0%)" else "Upper Bound (50.0%)",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.5.sp,
                                    color = tpColors.textMuted,
                                    fontWeight = FontWeight.Medium
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = formatPrice(dcaHigh),
                                style = TabularMonoTextStyle.copy(
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = tpColors.textPrimary
                                ),
                                textAlign = TextAlign.End,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlanMetricTile(
    label: String,
    badge: String,
    value: String,
    accentInk: Color,
    dotColor: Color,
    badgeBg: Color,
    modifier: Modifier = Modifier
) {
    val tpColors = TradePulseTheme.colors
    val tileSurface = if (tpColors.isDark) Color(0xFF1C1C1E) else Color(0xFFF8FAFC)
    val tileShape = RoundedCornerShape(ConcentricTokens.TileRadius)
    val borderColor = dotColor.copy(alpha = if (tpColors.isDark) 0.50f else 0.36f)
    Box(
        modifier = modifier
            .clip(tileShape)
            .background(tileSurface)
            .border(BorderStroke(1.dp, borderColor), tileShape)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 11.sp,
                            color = tpColors.textSecondary,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (badge.isNotBlank()) {
                    Spacer(Modifier.width(4.dp))
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(badgeBg)
                            .border(BorderStroke(0.75.dp, dotColor.copy(alpha = 0.32f)), CircleShape)
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = badge,
                            style = TabularMonoTextStyle.copy(
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = accentInk
                            ),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
            Text(
                text = value,
                style = TabularMonoTextStyle.copy(
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = tpColors.textPrimary,
                    lineHeight = 19.sp
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Google Finance-style horizontal range slider displaying a live marker dot along a bounded scale,
 * with optional highlighted sweet-spot zone (e.g., Golden Fibonacci 50%-61.8% or RSI neutral band).
 */
@Composable
private fun GoogleStyleRangeSlider(
    title: String,
    liveValueLabel: String,
    leftCaption: String,
    rightCaption: String,
    positionFraction: Float,
    accentColor: Color,
    highlightStartFraction: Float? = null,
    highlightEndFraction: Float? = null,
    highlightColor: Color = accentColor.copy(alpha = 0.28f),
    centerCaption: String? = null
) {
    val tpColors = TradePulseTheme.colors
    val prefersReducedMotion = rememberPrefersReducedMotion()
    val targetPos = positionFraction.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0.5f
    val clampedPos by animateFloatAsState(
        targetValue = targetPos,
        animationSpec = if (prefersReducedMotion) snap() else spring(dampingRatio = 0.78f, stiffness = 160f),
        label = "google_slider_pos"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(tpColors.subtleSurface)
            .padding(horizontal = 13.dp, vertical = 11.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = tpColors.textSecondary
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = liveValueLabel,
                style = TabularMonoTextStyle.copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = accentColor
                ),
                maxLines = 1
            )
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(18.dp)
        ) {
            val trackY = size.height / 2f
            val trackHeight = 5.dp.toPx()
            val padX = 7.dp.toPx()
            val usableW = (size.width - padX * 2f).coerceAtLeast(1f)

            // Base rounded track
            drawLine(
                color = tpColors.textMuted.copy(alpha = 0.22f),
                start = Offset(padX, trackY),
                end = Offset(padX + usableW, trackY),
                strokeWidth = trackHeight,
                cap = StrokeCap.Round
            )

            // Optional highlighted zone (e.g., Golden Zone 50%-61.8% or RSI neutral)
            if (highlightStartFraction != null && highlightEndFraction != null) {
                val hs = minOf(highlightStartFraction, highlightEndFraction).coerceIn(0f, 1f)
                val he = maxOf(highlightStartFraction, highlightEndFraction).coerceIn(0f, 1f)
                drawLine(
                    color = highlightColor,
                    start = Offset(padX + usableW * hs, trackY),
                    end = Offset(padX + usableW * he, trackY),
                    strokeWidth = trackHeight,
                    cap = StrokeCap.Round
                )
            }

            // Active filled bar up to live marker
            val thumbX = padX + usableW * clampedPos
            drawLine(
                color = accentColor.copy(alpha = 0.78f),
                start = Offset(padX, trackY),
                end = Offset(thumbX, trackY),
                strokeWidth = trackHeight,
                cap = StrokeCap.Round
            )

            // Google-style elevated circular marker thumb
            drawCircle(
                color = accentColor.copy(alpha = 0.22f),
                radius = 8.5.dp.toPx(),
                center = Offset(thumbX, trackY)
            )
            drawCircle(
                color = Color.White,
                radius = 6.dp.toPx(),
                center = Offset(thumbX, trackY)
            )
            drawCircle(
                color = accentColor,
                radius = 4.2.dp.toPx(),
                center = Offset(thumbX, trackY)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = leftCaption,
                style = TabularMonoTextStyle.copy(
                    fontSize = 10.5.sp,
                    color = tpColors.textMuted
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!centerCaption.isNullOrBlank()) {
                Text(
                    text = centerCaption,
                    style = TabularMonoTextStyle.copy(
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = tpColors.textSecondary
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = rightCaption,
                style = TabularMonoTextStyle.copy(
                    fontSize = 10.5.sp,
                    color = tpColors.textMuted
                ),
                textAlign = TextAlign.End,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun IndicatorsMatrixCard(
    analysis: TechnicalAnalysisResult,
    language: AppLanguage,
    formatPrice: (Double) -> String,
    modifier: Modifier = Modifier
) {
    val isId = language == AppLanguage.ID
    val tpColors = TradePulseTheme.colors
    val ind = analysis.indicators

    fun fmtNum(v: Double, decimals: Int = 2): String =
        if (v.isFinite()) String.format(Locale.US, "%.${decimals}f", v) else "--"

    val rsiColor = when {
        ind.rsi14 > 70 -> AppleRed
        ind.rsi14 < 30 -> AppleGreen
        else -> tpColors.blueAccent
    }
    val rsiFormatted = fmtNum(ind.rsi14, 1)
    val rsiZoneLabel = when {
        ind.rsi14 > 70 -> "$rsiFormatted • Overbought"
        ind.rsi14 < 30 -> "$rsiFormatted • Oversold"
        ind.bullishDivergence -> "$rsiFormatted • Bull Div"
        ind.bearishDivergence -> "$rsiFormatted • Bear Div"
        else -> "$rsiFormatted • " + if (isId) "Netral" else "Neutral"
    }
    val bbPctSafe = if (ind.bbPercentB.isFinite()) (ind.bbPercentB * 100).roundToInt() else 50
    val bbColor = when {
        ind.bbPercentB >= 0.85 -> AppleRed
        ind.bbPercentB <= 0.15 -> AppleGreen
        else -> tpColors.blueAccent
    }
    val regimeText = when (ind.marketRegime) {
        MarketRegime.TRENDING -> if (isId) "Tren Kuat" else "Trending"
        MarketRegime.SIDEWAYS -> if (isId) "Konsolidasi" else "Sideways"
    }
    val cycleText = when (ind.marketCyclePhase) {
        MarketCyclePhase.ACCUMULATION -> if (isId) "Akumulasi" else "Accumulation"
        MarketCyclePhase.MARKUP -> if (isId) "Markup" else "Markup"
        MarketCyclePhase.DISTRIBUTION -> if (isId) "Distribusi" else "Distribution"
        MarketCyclePhase.MARKDOWN -> if (isId) "Markdown" else "Markdown"
    }
    val volumeCompact = if (ind.lastVolume <= 0L && ind.vma20 <= 0L) {
        if (isId) "Indeks/FX" else "Index/FX"
    } else {
        "${PriceFormatter.formatVolume(ind.lastVolume)} / ${PriceFormatter.formatVolume(ind.vma20)}" +
            if (ind.validBreakout) " • BO" else ""
    }
    val patternCompact = ind.candlestickPattern
        .takeIf { it.isNotBlank() && !it.equals("None", ignoreCase = true) }
        ?: ind.chartPattern.takeIf { it.isNotBlank() && !it.equals("None", ignoreCase = true) }
        ?: if (isId) "Konsolidasi" else "Neutral"

    Ios3DCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("indicators_matrix_card"),
        cornerRadius = ConcentricTokens.HeroRadius,
        elevation = 10.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(TechnicalCardLayoutTokens.CardOuterPadding),
            verticalArrangement = Arrangement.spacedBy(TechnicalCardLayoutTokens.CardSectionGap)
        ) {
            // Synchronized Apple HIG Card Header matching NativeTechnicalGaugeCard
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
                            .size(TechnicalCardLayoutTokens.HeaderIconSize)
                            .clip(CircleShape)
                            .background(tpColors.blueSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ShowChart,
                            contentDescription = null,
                            tint = tpColors.blueAccent,
                            modifier = Modifier.size(TechnicalCardLayoutTokens.HeaderIconInnerSize)
                        )
                    }
                    Spacer(Modifier.width(TechnicalCardLayoutTokens.HeaderIconGap))
                    Column {
                        Text(
                            text = if (isId) "Matriks Indikator" else "Indicators Matrix",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = tpColors.textPrimary
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isId) {
                                "19 Modul Kuantitatif (${analysis.symbol})"
                            } else {
                                "19 Quantitative Modules (${analysis.symbol})"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = tpColors.textMuted,
                                fontSize = 11.5.sp
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(tpColors.subtleSurface)
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = regimeText,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = tpColors.blueAccent
                        ),
                        maxLines = 1
                    )
                }
            }

            // Oscillators visual strip
            GoogleStyleRangeSlider(
                title = "RSI 14 (Wilder)",
                liveValueLabel = rsiZoneLabel,
                leftCaption = "0 Oversold",
                centerCaption = "30 – 70",
                rightCaption = "Overbought 100",
                positionFraction = (ind.rsi14 / 100.0).toFloat(),
                accentColor = rsiColor,
                highlightStartFraction = 0.30f,
                highlightEndFraction = 0.70f,
                highlightColor = tpColors.blueAccent.copy(alpha = 0.22f)
            )
            GoogleStyleRangeSlider(
                title = "Bollinger %B" + if (ind.bbSqueeze) " • Squeeze" else "",
                liveValueLabel = "$bbPctSafe%",
                leftCaption = formatPrice(ind.bbLower),
                centerCaption = if (isId) "Tengah" else "Mid",
                rightCaption = formatPrice(ind.bbUpper),
                positionFraction = ind.bbPercentB.toFloat(),
                accentColor = bbColor,
                highlightStartFraction = 0.20f,
                highlightEndFraction = 0.80f,
                highlightColor = tpColors.blueAccent.copy(alpha = 0.18f)
            )

            // Balanced 3-column tile groups matching FibonacciLevelsCard proportions
            IndicatorMultiLevelRow(
                label = if (isId) "Moving Averages Jangka Pendek" else "Short-Term Moving Averages",
                items = listOf(
                    "EMA 9" to formatPrice(ind.ema9),
                    "EMA 20" to formatPrice(ind.ema20),
                    "EMA 50" to formatPrice(ind.ema50)
                )
            )
            IndicatorMultiLevelRow(
                label = if (isId) "Tren Makro & VWAP" else "Macro Trend & VWAP",
                items = listOf(
                    "SMA 125" to formatPrice(ind.sma125),
                    "SMA 200" to formatPrice(ind.sma200),
                    "VWAP 20" to formatPrice(ind.vwap)
                )
            )
            IndicatorMultiLevelRow(
                label = "Momentum (MACD / Stoch / CCI)",
                items = listOf(
                    "MACD / Sig" to "${fmtNum(ind.macdLine, 1)} / ${fmtNum(ind.macdSignal, 1)}",
                    "Stoch K/D" to "${fmtNum(ind.stochK, 0)} / ${fmtNum(ind.stochD, 0)}",
                    "CCI / %R" to "${fmtNum(ind.cci20, 0)} / ${fmtNum(ind.williamsR14, 0)}"
                )
            )
            IndicatorMultiLevelRow(
                label = if (isId) "Kekuatan Tren, Arus & Volatilitas" else "Trend, Money Flow & Volatility",
                items = listOf(
                    "ADX (+ / -)" to "${fmtNum(ind.adx14, 1)} (${fmtNum(ind.plusDI, 0)}/${fmtNum(ind.minusDI, 0)})",
                    "MFI / OBV" to "${fmtNum(ind.mfi14, 0)} • ${if (ind.obvRising) "↑" else "↓"}",
                    "ATR 14" to formatPrice(ind.atr14)
                )
            )
            IndicatorMultiLevelRow(
                label = if (isId) "Volume, Siklus & Pola Harga" else "Volume, Cycle & Price Pattern",
                items = listOf(
                    "Vol / VMA" to volumeCompact,
                    (if (isId) "Siklus" else "Cycle") to cycleText,
                    (if (isId) "Pola" else "Pattern") to patternCompact
                ),
                showDivider = false
            )
        }
    }
}

@Composable
private fun IndicatorMultiLevelRow(
    label: String,
    items: List<Pair<String, String>>,
    showDivider: Boolean = true
) {
    val tpColors = TradePulseTheme.colors
    Column(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.5.sp,
                    color = tpColors.textMuted,
                    fontWeight = FontWeight.SemiBold
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(TechnicalCardLayoutTokens.BottomStripGap)
            ) {
                items.forEach { (subLabel, subValue) ->
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = TechnicalCardLayoutTokens.BottomTileMinHeight)
                            .clip(RoundedCornerShape(TechnicalCardLayoutTokens.BottomTileCornerRadius))
                            .background(tpColors.subtleSurface)
                            .padding(horizontal = 9.dp, vertical = 7.dp),
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = subLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                color = tpColors.textMuted,
                                fontWeight = FontWeight.Medium
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = subValue,
                            style = TabularMonoTextStyle.copy(
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = tpColors.textPrimary
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
        if (showDivider) {
            HorizontalDivider(thickness = 0.5.dp, color = tpColors.hairline)
        }
    }
}

@Composable
private fun FibonacciLevelsCard(
    analysis: TechnicalAnalysisResult,
    language: AppLanguage,
    formatPrice: (Double) -> String,
    modifier: Modifier = Modifier
) {
    val isId = language == AppLanguage.ID
    val tpColors = TradePulseTheme.colors
    val lv = analysis.levels
    val rangeLow = minOf(lv.swingLow, lv.support, lv.fib786, lv.fib618, lv.fib236)
    val rangeHigh = maxOf(lv.swingHigh, lv.resistance, lv.fib236, lv.fib382, lv.fib786)
    val span = (rangeHigh - rangeLow).coerceAtLeast(1e-6)
    val livePos = ((analysis.lastPrice - rangeLow) / span).toFloat().coerceIn(0f, 1f)
    val goldenLowPos = ((minOf(lv.fib618, lv.fib500) - rangeLow) / span).toFloat().coerceIn(0f, 1f)
    val goldenHighPos = ((maxOf(lv.fib618, lv.fib500) - rangeLow) / span).toFloat().coerceIn(0f, 1f)
    val isFibUptrend = lv.isFibUptrend
    val fibDirBg = if (isFibUptrend) tpColors.greenSoft else tpColors.redSoft
    val fibDirAccent = if (isFibUptrend) tpColors.greenAccent else tpColors.redAccent
    val fibDirText = if (isFibUptrend) tpColors.greenText else tpColors.redText

    Ios3DCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("fibonacci_levels_card"),
        cornerRadius = ConcentricTokens.HeroRadius,
        elevation = 10.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(TechnicalCardLayoutTokens.CardOuterPadding),
            verticalArrangement = Arrangement.spacedBy(TechnicalCardLayoutTokens.CardSectionGap)
        ) {
            // Synchronized Apple HIG Card Header matching IndicatorsMatrixCard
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
                            .size(TechnicalCardLayoutTokens.HeaderIconSize)
                            .clip(CircleShape)
                            .background(fibDirBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isFibUptrend) Icons.Rounded.TrendingUp else Icons.Rounded.TrendingDown,
                            contentDescription = null,
                            tint = fibDirAccent,
                            modifier = Modifier.size(TechnicalCardLayoutTokens.HeaderIconInnerSize)
                        )
                    }
                    Spacer(Modifier.width(TechnicalCardLayoutTokens.HeaderIconGap))
                    Column {
                        Text(
                            text = if (isId) "Pivot & Fibonacci" else "Pivots & Fibonacci",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = tpColors.textPrimary
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = when {
                                isId && isFibUptrend -> "Swing Naik (Low→High) · Zona Pullback"
                                isId -> "Swing Turun (High→Low) · Zona Pantulan"
                                isFibUptrend -> "Uptrend Swing (Low→High) · Pullback Support"
                                else -> "Downtrend Swing (High→Low) · Bounce Resistance"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = tpColors.textMuted,
                                fontSize = 11.5.sp
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(fibDirBg)
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = formatPrice(analysis.lastPrice),
                        style = TabularMonoTextStyle.copy(
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = fibDirText
                        ),
                        maxLines = 1
                    )
                }
            }

            // Fibonacci Retracement Position Slider with Golden Zone highlight
            GoogleStyleRangeSlider(
                title = if (isId) "Posisi Harga di Rentang Fibonacci" else "Price Position in Fibonacci Range",
                liveValueLabel = formatPrice(analysis.lastPrice),
                leftCaption = formatPrice(rangeLow),
                centerCaption = "Golden 50%–61.8%",
                rightCaption = formatPrice(rangeHigh),
                positionFraction = livePos,
                accentColor = tpColors.blueAccent,
                highlightStartFraction = goldenLowPos,
                highlightEndFraction = goldenHighPos,
                highlightColor = fibDirAccent.copy(alpha = 0.34f)
            )

            IndicatorMultiLevelRow(
                label = if (isId) "Support, Pivot P & Resistance" else "Support, Pivot P & Resistance",
                items = listOf(
                    "Support" to formatPrice(lv.support),
                    "Pivot P" to formatPrice(lv.pivotP),
                    "Resistance" to formatPrice(lv.resistance)
                )
            )
            IndicatorMultiLevelRow(
                label = "Classic Pivot (R1 / S1 / R2 / S2)",
                items = listOf(
                    "R1 / S1" to "${formatPrice(lv.pivotR1)} / ${formatPrice(lv.pivotS1)}",
                    "R2 / S2" to "${formatPrice(lv.pivotR2)} / ${formatPrice(lv.pivotS2)}"
                )
            )
            IndicatorMultiLevelRow(
                label = "Fibonacci Pivot (38.2%)",
                items = listOf(
                    "Fib R1" to formatPrice(lv.fibPivotR1),
                    "Fib S1" to formatPrice(lv.fibPivotS1)
                )
            )
            IndicatorMultiLevelRow(
                label = "Fibonacci Retracement (23.6% / 38.2%)",
                items = listOf(
                    "Fib 23.6%" to formatPrice(lv.fib236),
                    "Fib 38.2%" to formatPrice(lv.fib382)
                )
            )
            IndicatorMultiLevelRow(
                label = if (isId) "Golden Zone DCA (50.0% / 61.8%)" else "Golden DCA Zone (50.0% / 61.8%)",
                items = listOf(
                    "Fib 50.0%" to formatPrice(lv.fib500),
                    "Fib 61.8%" to formatPrice(lv.fib618)
                )
            )
            IndicatorMultiLevelRow(
                label = if (isId) "Ekstensi & Retrace Dalam" else "Deep Retrace & Extension",
                items = listOf(
                    "Fib 78.6%" to formatPrice(lv.fib786),
                    "Ext 127.2%" to formatPrice(lv.fibExt1272),
                    "Ext 161.8%" to formatPrice(lv.fibExt1618)
                ),
                showDivider = false
            )
        }
    }
}

@Composable
private fun AssetPsychologyCoachCard(
    profile: UserPsychologyProfile,
    symbol: String,
    analysis: TechnicalAnalysisResult?,
    language: AppLanguage
) {
    val tpColors = TradePulseTheme.colors
    val isId = language == AppLanguage.ID
    val guardrail = remember(profile, symbol, analysis?.decision, analysis?.totalScore, language) {
        CognitivePsychologyEngine.buildAssetGuardrail(
            profile = profile,
            symbol = symbol,
            analysis = analysis,
            language = language
        )
    }
    val accent = when (guardrail.severity) {
        "ALERT" -> AppleRed
        "CAUTION" -> AppleAmber
        else -> ApplePurple
    }

    Ios3DCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("asset_psychology_guardrail_card"),
        cornerRadius = ConcentricTokens.CardRadius,
        elevation = 5.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(accent.copy(alpha = if (tpColors.isDark) 0.14f else 0.08f))
                .padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Psychology,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(19.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = if (isId) guardrail.headlineId else guardrail.headlineEn,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold,
                        color = tpColors.textPrimary
                    )
                )
                Text(
                    text = if (isId) guardrail.messageId else guardrail.messageEn,
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = tpColors.textSecondary,
                        lineHeight = 16.sp
                    )
                )
            }
        }
    }
}

@Composable
private fun UnifiedTimingExecutionBox(
    timingPlan: com.example.domain.ActionableTradeTimingPlan,
    language: AppLanguage,
    formatPrice: (Double) -> String
) {
    val isId = language == AppLanguage.ID
    val tpColors = TradePulseTheme.colors

    val actionAccent = when (timingPlan.action) {
        com.example.domain.TradeExecutionAction.MUST_BUY_TODAY -> AppleGreen
        com.example.domain.TradeExecutionAction.WAIT_BUY_LIMIT_PULLBACK -> tpColors.blueAccent
        com.example.domain.TradeExecutionAction.HOLD_WAIT -> AppleAmber
        com.example.domain.TradeExecutionAction.MUST_SELL_TAKE_PROFIT_TODAY -> Color(0xFFFF6B35)
        com.example.domain.TradeExecutionAction.EXIT_AVOID -> AppleRed
    }
    val actionSoft = actionAccent.copy(alpha = if (tpColors.isDark) 0.14f else 0.09f)

    Surface(
        shape = RoundedCornerShape(ConcentricTokens.TileRadius),
        color = actionSoft,
        border = BorderStroke(0.9.dp, actionAccent.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("unified_timing_execution_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(actionAccent)
                    )
                    com.example.ui.components.AutoFitSingleLineText(
                        text = if (isId) timingPlan.actionBadgeId else timingPlan.actionBadgeEn,
                        style = TabularMonoTextStyle.copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = actionAccent
                        ),
                        minFontSize = 9.5.sp,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = actionAccent.copy(alpha = if (tpColors.isDark) 0.24f else 0.16f)
                ) {
                    Text(
                        text = "${if (isId) "Keyakinan" else "Conviction"} ${timingPlan.convictionScore}/100",
                        style = TabularMonoTextStyle.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = actionAccent
                        ),
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Text(
                text = if (isId) timingPlan.todayDecisionId else timingPlan.todayDecisionEn,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontWeight = FontWeight.Bold,
                    color = tpColors.textPrimary,
                    lineHeight = 16.5.sp
                )
            )

            // Exact Ideal Buy & Target Sell Strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = tpColors.cardBg.copy(alpha = if (tpColors.isDark) 0.72f else 0.92f),
                    border = BorderStroke(0.65.dp, tpColors.cardBorder),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = if (isId) "Harga Beli Ideal" else "Target Buy Price",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.5.sp,
                                color = tpColors.textMuted
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        com.example.ui.components.AutoFitSingleLineText(
                            text = formatPrice(timingPlan.recommendedBuyPrice),
                            style = TabularMonoTextStyle.copy(
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = tpColors.blueOnSoft
                            ),
                            minFontSize = 9.5.sp,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = tpColors.cardBg.copy(alpha = if (tpColors.isDark) 0.72f else 0.92f),
                    border = BorderStroke(0.65.dp, tpColors.cardBorder),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = if (isId) "Harga Jual (TP1)" else "Target Sell (TP1)",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.5.sp,
                                color = tpColors.textMuted
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        com.example.ui.components.AutoFitSingleLineText(
                            text = formatPrice(timingPlan.sellTakeProfit1),
                            style = TabularMonoTextStyle.copy(
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = tpColors.greenText
                            ),
                            minFontSize = 9.5.sp,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "• ${if (isId) "Kapan Beli: ${timingPlan.whenToBuyId}" else "When to Buy: ${timingPlan.whenToBuyEn}"}",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 11.sp,
                        lineHeight = 15.5.sp,
                        color = tpColors.textSecondary
                    )
                )
                Text(
                    text = "• ${if (isId) "Kapan Jual: ${timingPlan.whenToSellId}" else "When to Sell: ${timingPlan.whenToSellEn}"}",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 11.sp,
                        lineHeight = 15.5.sp,
                        color = tpColors.textSecondary
                    )
                )
                Text(
                    text = if (isId) timingPlan.algorithmAlignmentSummaryId else timingPlan.algorithmAlignmentSummaryEn,
                    style = TabularMonoTextStyle.copy(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = tpColors.textMuted
                    )
                )
            }
        }
    }
}

