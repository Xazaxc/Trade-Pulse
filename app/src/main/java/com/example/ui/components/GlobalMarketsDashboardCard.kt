package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EventBusy
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.AssetCategory
import com.example.data.LiveMarketScheduleTracker
import com.example.data.MarketAssetSnapshot
import com.example.data.MarketHeadline
import com.example.data.MarketSentimentBias
import com.example.data.MarketSentimentReport
import com.example.data.ResolvedAsset
import com.example.data.SymbolResolver
import com.example.domain.FearAndGreedResult
import com.example.domain.FearAndGreedZone
import com.example.domain.TechnicalEngine
import com.example.ui.theme.AppleAmber
import com.example.ui.theme.AppleGreen
import com.example.ui.theme.AppleRed
import com.example.ui.theme.ConcentricTokens
import com.example.ui.theme.TabularMonoTextStyle
import com.example.ui.theme.TradePulseTheme
import com.example.ui.theme.rememberPrefersReducedMotion
import com.example.util.AppLanguage
import com.example.util.DisplayCurrency
import com.example.util.PriceFormatter
import com.example.util.rememberTactileHaptics
import com.example.viewmodel.MarketSentimentUiState
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Apple HIG 'Cards and Groups' Global Market Dashboard:
 * 1. Major Market Indices (S&P 500, Nasdaq 100, IHSG) in spacious iOS Inset Grouped rows (no 3-col collisions)
 * 2. Redesigned Apple Health / Weather AQI–inspired Fear & Greed Index with precision ring dial,
 *    glowing full-width spectrum slider bar, and clean inset driver meters
 * 3. Redesigned Global Gold Spotlight (with blurred warm atmospheric halo) & Inset Grouped Commodities
 */
@Composable
fun GlobalMarketsDashboardCard(
    cachedSnapshots: Map<String, MarketAssetSnapshot>,
    liveSnapshots: Map<String, MarketAssetSnapshot>,
    headlines: List<MarketHeadline>,
    sentimentState: MarketSentimentUiState,
    currency: DisplayCurrency,
    usdToIdrRate: Double,
    language: AppLanguage,
    onSelectAsset: (ResolvedAsset) -> Unit,
    onRefreshSentiment: () -> Unit,
    modifier: Modifier = Modifier,
    holdingsSummaryWidget: (@Composable (Modifier) -> Unit)? = null
) {
    val isId = language == AppLanguage.ID
    val mergedSnapshots = remember(cachedSnapshots, liveSnapshots) {
        cachedSnapshots + liveSnapshots
    }

    val majorIndices = remember {
        listOf("SPX", "NDX", "IHSG").mapNotNull { sym ->
            SymbolResolver.POPULAR_ASSETS_INDEX.firstOrNull { it.symbol == sym }
        }
    }
    val goldAsset = remember {
        SymbolResolver.POPULAR_ASSETS_INDEX.firstOrNull { it.symbol == "XAUUSD" }
    }
    val globalCommodities = remember {
        listOf("XAGUSD", "COPPER", "OIL", "BRENT").mapNotNull { sym ->
            SymbolResolver.POPULAR_ASSETS_INDEX.firstOrNull { it.symbol == sym }
        }
    }

    val isUsingOfflineCacheOnly = liveSnapshots.isEmpty() && cachedSnapshots.isNotEmpty()
    val aiOverallScore = (sentimentState as? MarketSentimentUiState.Success)?.report?.overallScore

    val fearAndGreed = remember(mergedSnapshots, headlines, aiOverallScore, isUsingOfflineCacheOnly) {
        TechnicalEngine.computeFearAndGreedIndex(
            snapshots = mergedSnapshots,
            headlines = headlines,
            aiScore = aiOverallScore,
            isOfflineCached = isUsingOfflineCacheOnly
        )
    }

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val fullWidth = maxWidth
        val isWideLandscape = fullWidth >= 600.dp
        val isThreeColTablet = fullWidth >= 840.dp
        val halfCardWidth = (fullWidth - 10.dp) / 2f

        if (isWideLandscape) {
            if (holdingsSummaryWidget != null) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Top Bento Row: Crash-proof equal-height pair
                    EqualHeightBentoRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalSpacing = 10.dp
                    ) {
                        holdingsSummaryWidget(Modifier.fillMaxSize())
                        MajorIndicesSummaryCard(
                            majorIndices = majorIndices,
                            mergedSnapshots = mergedSnapshots,
                            isUsingOfflineCacheOnly = isUsingOfflineCacheOnly,
                            currency = currency,
                            usdToIdrRate = usdToIdrRate,
                            isId = isId,
                            onSelectAsset = onSelectAsset,
                            allowThreeColumns = halfCardWidth >= 500.dp,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    // Bottom Bento Row: Equal-height Fear & Greed + Global Gold & Commodities pair
                    EqualHeightBentoRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalSpacing = 10.dp
                    ) {
                        FearAndGreedDashboardCard(
                            fearAndGreed = fearAndGreed,
                            sentimentState = sentimentState,
                            language = language,
                            onRefresh = onRefreshSentiment,
                            modifier = Modifier.fillMaxSize()
                        )
                        GlobalGoldAndCommoditiesCard(
                            goldAsset = goldAsset,
                            commodities = globalCommodities,
                            mergedSnapshots = mergedSnapshots,
                            currency = currency,
                            usdToIdrRate = usdToIdrRate,
                            isId = isId,
                            onSelectAsset = onSelectAsset,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            } else if (isThreeColTablet) {
                // Symmetric 3-Column Landscape Tablet Layout: Indeks Utama | Fear & Greed | Emas & Komoditas
                EqualHeightBentoRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalSpacing = 10.dp,
                    weights = listOf(1f, 1f, 1f)
                ) {
                    MajorIndicesSummaryCard(
                        majorIndices = majorIndices,
                        mergedSnapshots = mergedSnapshots,
                        isUsingOfflineCacheOnly = isUsingOfflineCacheOnly,
                        currency = currency,
                        usdToIdrRate = usdToIdrRate,
                        isId = isId,
                        onSelectAsset = onSelectAsset,
                        allowThreeColumns = false,
                        modifier = Modifier.fillMaxSize()
                    )
                    FearAndGreedDashboardCard(
                        fearAndGreed = fearAndGreed,
                        sentimentState = sentimentState,
                        language = language,
                        onRefresh = onRefreshSentiment,
                        modifier = Modifier.fillMaxSize()
                    )
                    GlobalGoldAndCommoditiesCard(
                        goldAsset = goldAsset,
                        commodities = globalCommodities,
                        mergedSnapshots = mergedSnapshots,
                        currency = currency,
                        usdToIdrRate = usdToIdrRate,
                        isId = isId,
                        onSelectAsset = onSelectAsset,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            } else {
                // Balanced 2-Column Landscape Layout (600dp–839dp) preventing dial clipping
                EqualHeightBentoRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalSpacing = 10.dp,
                    weights = listOf(1f, 1f)
                ) {
                    FearAndGreedDashboardCard(
                        fearAndGreed = fearAndGreed,
                        sentimentState = sentimentState,
                        language = language,
                        onRefresh = onRefreshSentiment,
                        modifier = Modifier.fillMaxSize()
                    )

                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MajorIndicesSummaryCard(
                            majorIndices = majorIndices,
                            mergedSnapshots = mergedSnapshots,
                            isUsingOfflineCacheOnly = isUsingOfflineCacheOnly,
                            currency = currency,
                            usdToIdrRate = usdToIdrRate,
                            isId = isId,
                            onSelectAsset = onSelectAsset,
                            allowThreeColumns = halfCardWidth >= 500.dp
                        )

                        GlobalGoldAndCommoditiesCard(
                            goldAsset = goldAsset,
                            commodities = globalCommodities,
                            mergedSnapshots = mergedSnapshots,
                            currency = currency,
                            usdToIdrRate = usdToIdrRate,
                            isId = isId,
                            onSelectAsset = onSelectAsset,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (holdingsSummaryWidget != null) {
                    holdingsSummaryWidget(Modifier.fillMaxWidth())
                }

                MajorIndicesSummaryCard(
                    majorIndices = majorIndices,
                    mergedSnapshots = mergedSnapshots,
                    isUsingOfflineCacheOnly = isUsingOfflineCacheOnly,
                    currency = currency,
                    usdToIdrRate = usdToIdrRate,
                    isId = isId,
                    onSelectAsset = onSelectAsset,
                    allowThreeColumns = fullWidth >= 500.dp
                )

                FearAndGreedDashboardCard(
                    fearAndGreed = fearAndGreed,
                    sentimentState = sentimentState,
                    language = language,
                    onRefresh = onRefreshSentiment
                )

                GlobalGoldAndCommoditiesCard(
                    goldAsset = goldAsset,
                    commodities = globalCommodities,
                    mergedSnapshots = mergedSnapshots,
                    currency = currency,
                    usdToIdrRate = usdToIdrRate,
                    isId = isId,
                    onSelectAsset = onSelectAsset
                )
            }
        }
    }
}

/**
 * Apple Stocks Inset Grouped Major Benchmarks Card:
 * Portrait uses spacious full-width horizontal inset rows (>= 64dp touch target) with 0.5dp hairlines
 * so S&P 500, Nasdaq, and IHSG NEVER collide on phones. Wide tablets scale cleanly to 3 columns.
 */
@Composable
private fun MajorIndicesSummaryCard(
    majorIndices: List<ResolvedAsset>,
    mergedSnapshots: Map<String, MarketAssetSnapshot>,
    isUsingOfflineCacheOnly: Boolean,
    currency: DisplayCurrency,
    usdToIdrRate: Double,
    isId: Boolean,
    onSelectAsset: (ResolvedAsset) -> Unit,
    allowThreeColumns: Boolean = false,
    modifier: Modifier = Modifier
) {
    val haptics = rememberTactileHaptics()
    val tpColors = TradePulseTheme.colors
    val adaptive = TradePulseTheme.adaptive
    val scheduleSnapshot by LiveMarketScheduleTracker.snapshot.collectAsStateWithLifecycle()
    val liveClockMillis = rememberLiveMarketClockMillis()
    val spxAsset = remember(majorIndices) { majorIndices.firstOrNull { it.symbol == "SPX" } }
    val usSessionStatus = remember(spxAsset, liveClockMillis, scheduleSnapshot) {
        spxAsset?.let { MarketSessionHelper.getSessionStatus(it, liveClockMillis, scheduleSnapshot) }
    }
    var selectedStatusAsset by remember { mutableStateOf<Pair<ResolvedAsset, MarketSessionStatus>?>(null) }

    val cardRadius = ConcentricTokens.HeroRadius
    val insetWellRadius = ConcentricTokens.innerCorner(cardRadius, 10.dp)

    AppleInsetGroupedCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("dashboard_major_indices_card"),
        cornerRadius = cardRadius,
        elevation = 8.dp,
        ambientTint = tpColors.blueAccent
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 13.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Card Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isId) "Indeks Utama Global" else "Major Market Indices",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.5.sp,
                            letterSpacing = (-0.25).sp,
                            color = tpColors.textPrimary
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (isId) "Acuan AS 23/5 & Bursa Indonesia" else "US 23/5 & Indonesia pulse",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            color = tpColors.textMuted
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(Modifier.width(8.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    val usPillBg = if (tpColors.isDark) Color(0xFF133B6B) else Color(0xFF007AFF)
                    val usPillInk = if (tpColors.isDark) Color(0xFF6BB5FF) else Color.White
                    val livePillBg = if (isUsingOfflineCacheOnly) {
                        tpColors.amberSoft
                    } else {
                        tpColors.greenSoft
                    }
                    val livePillInk = if (isUsingOfflineCacheOnly) {
                        tpColors.amberText
                    } else {
                        tpColors.greenText
                    }
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(usPillBg)
                            .border(0.8.dp, tpColors.blueAccent.copy(alpha = 0.65f), CircleShape)
                            .clickable(enabled = spxAsset != null && usSessionStatus != null) {
                                if (spxAsset != null && usSessionStatus != null) {
                                    haptics.tap()
                                    selectedStatusAsset = spxAsset to usSessionStatus
                                }
                            }
                            .padding(horizontal = 8.dp, vertical = 3.5.dp)
                    ) {
                        Text(
                            text = "AS 23/5",
                            style = TabularMonoTextStyle.copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = usPillInk
                            )
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(livePillBg)
                            .border(
                                0.8.dp,
                                (if (isUsingOfflineCacheOnly) tpColors.amberText else tpColors.greenAccent).copy(alpha = 0.55f),
                                CircleShape
                            )
                            .padding(horizontal = 8.dp, vertical = 3.5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(if (isUsingOfflineCacheOnly) AppleAmber else livePillInk)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (isUsingOfflineCacheOnly) {
                                if (isId) "Offline" else "Cached"
                            } else {
                                "Live"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = adaptive.constrainedBadgeSp(10f).sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = livePillInk
                            )
                        )
                    }
                }
            }

            // US Exchange Holiday / Early Close Notification Banner
            val holidayNotice = usSessionStatus?.activeHoliday
                ?: usSessionStatus?.earlyCloseToday
                ?: usSessionStatus?.upcomingHoliday?.takeIf { (usSessionStatus.daysUntilUpcomingHoliday ?: 99) <= 7 }
            if (usSessionStatus != null && spxAsset != null && holidayNotice != null) {
                val isTodayHoliday = usSessionStatus.phase == MarketSessionPhase.HOLIDAY
                val isTodayEarlyClose = usSessionStatus.earlyCloseToday != null
                val daysLeft = usSessionStatus.daysUntilUpcomingHoliday ?: 0
                val noticeBg = if (isTodayHoliday) tpColors.redSoft else tpColors.amberSoft
                val noticeFg = if (isTodayHoliday) tpColors.redText else tpColors.amberText
                val noticeText = when {
                    isTodayHoliday -> if (isId) {
                        "Libur Bursa AS Hari Ini: ${holidayNotice.nameId}"
                    } else {
                        "US Market Holiday Today: ${holidayNotice.nameEn}"
                    }
                    isTodayEarlyClose -> if (isId) {
                        "Bursa AS Tutup Awal 13:00 ET: ${holidayNotice.nameId}"
                    } else {
                        "US Early Close 13:00 ET: ${holidayNotice.nameEn}"
                    }
                    else -> if (isId) {
                        "Jadwal Libur AS (${daysLeft}h lagi): ${holidayNotice.nameId}"
                    } else {
                        "Upcoming US Holiday (in ${daysLeft}d): ${holidayNotice.nameEn}"
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(noticeBg)
                        .clickable {
                            haptics.tap()
                            selectedStatusAsset = spxAsset to usSessionStatus
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (isTodayHoliday) Icons.Rounded.EventBusy else Icons.Rounded.NotificationsActive,
                        contentDescription = null,
                        tint = noticeFg,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = noticeText,
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = noticeFg,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.5.sp
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    TradingViewSessionLogo(
                        phase = if (isTodayHoliday) MarketSessionPhase.HOLIDAY else usSessionStatus.phase,
                        size = 22.dp
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            // Compact Info-Dense Bento Index Tiles with high/low day range & live session badge
            val useThreeColumns = allowThreeColumns && !adaptive.useTwoColBenchmarkGrid

            @Composable
            fun renderIndexBentoTile(idxAsset: ResolvedAsset, tileModifier: Modifier, isFullRowTile: Boolean = false) {
                    val snap = mergedSnapshots[idxAsset.tvSymbol]
                    val idxSession = remember(idxAsset.tvSymbol, liveClockMillis, scheduleSnapshot) {
                        MarketSessionHelper.getSessionStatus(idxAsset, liveClockMillis, scheduleSnapshot)
                    }
                    val tickFlash = rememberLivePriceTickFlash(
                        price = snap?.lastPrice,
                        symbolKey = idxAsset.tvSymbol
                    )
                    val pct = snap?.changePercent ?: 0.0
                    val isUp = pct >= 0.0
                    val sparkColor = if (isUp) tpColors.greenAccent else tpColors.redAccent
                    val title = when (idxAsset.symbol) {
                        "SPX" -> "S&P 500"
                        "NDX" -> "Nasdaq 100"
                        else -> "IHSG"
                    }
                    val subTag = when (idxAsset.symbol) {
                        "SPX" -> "SPX • US 23/5"
                        "NDX" -> "NDX • US 23/5"
                        else -> "ID KOMPOS • IDX"
                    }
                    val priceStr = snap?.let {
                        PriceFormatter.formatPriceDisplay(
                            price = it.lastPrice,
                            isIdxStock = false,
                            isIndex = true,
                            isUsdIdr = false,
                            currency = currency,
                            usdToIdrRate = usdToIdrRate,
                            compact = true,
                            priceScale = it.priceScale
                        )
                    }
                    val prevStr = snap?.previousClose?.takeIf { it > 0.0 }?.let { prev ->
                        PriceFormatter.formatPriceDisplay(
                            price = prev,
                            isIdxStock = false,
                            isIndex = true,
                            isUsdIdr = false,
                            currency = currency,
                            usdToIdrRate = usdToIdrRate,
                            compact = true,
                            priceScale = snap.priceScale
                        )
                    }

                    Ios3DSubTile(
                        modifier = tileModifier.testTag("dashboard_index_${idxAsset.symbol}"),
                        cornerRadius = insetWellRadius,
                        onClick = {
                            haptics.tap()
                            onSelectAsset(idxAsset)
                        }
                    ) {
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .background(
                                    Brush.radialGradient(
                                        colorStops = arrayOf(
                                            0.0f to (if (isUp) tpColors.greenAccent else AppleRed).copy(alpha = if (tpColors.isDark) 0.16f else 0.10f),
                                            0.70f to Color.Transparent,
                                            1.0f to Color.Transparent
                                        )
                                    )
                                )
                        )

                        if (isFullRowTile) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 11.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(9.dp)
                            ) {
                                AssetLogoAvatar(asset = idxAsset, size = 32.dp)
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Text(
                                            text = title,
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontWeight = FontWeight.Bold,
                                                color = tpColors.textPrimary
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        TradingViewSessionLogo(
                                            phase = idxSession.phase,
                                            size = 18.dp,
                                            modifier = Modifier.clickable {
                                                haptics.tap()
                                                selectedStatusAsset = idxAsset to idxSession
                                            }
                                        )
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = subTag,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = tpColors.greenText
                                            ),
                                            maxLines = 1
                                        )
                                        if (prevStr != null) {
                                            Text(
                                                text = "• Prev $prevStr",
                                                style = TabularMonoTextStyle.copy(
                                                    fontSize = 9.5.sp,
                                                    color = tpColors.textMuted
                                                ),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }

                                IntradaySparkline(
                                    prices = snap?.effectiveSparklinePrices().orEmpty(),
                                    previousClose = snap?.previousClose,
                                    lineColor = sparkColor,
                                    tickFlash = tickFlash,
                                    modifier = Modifier
                                        .width(56.dp)
                                        .height(22.dp)
                                )

                                Column(
                                    horizontalAlignment = Alignment.End,
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = priceStr ?: "—",
                                        style = TabularMonoTextStyle.copy(
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = tpColors.textPrimary
                                        ),
                                        maxLines = 1
                                    )
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(if (isUp) tpColors.greenSoft else tpColors.redSoft)
                                            .padding(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = if (snap != null) PriceFormatter.formatPercent(pct) else "•••",
                                            style = TabularMonoTextStyle.copy(
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isUp) tpColors.greenText else tpColors.redText
                                            ),
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        } else {
                            Column(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .padding(horizontal = 10.dp, vertical = 9.dp),
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    AssetLogoAvatar(asset = idxAsset, size = 26.dp)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = title,
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.5.sp,
                                                color = tpColors.textPrimary
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = subTag,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (idxAsset.symbol == "IHSG") tpColors.greenText else tpColors.blueAccent
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    TradingViewSessionLogo(
                                        phase = idxSession.phase,
                                        size = 18.dp,
                                        modifier = Modifier.clickable {
                                            haptics.tap()
                                            selectedStatusAsset = idxAsset to idxSession
                                        }
                                    )
                                }

                                Spacer(Modifier.height(5.dp))

                                IntradaySparkline(
                                    prices = snap?.effectiveSparklinePrices().orEmpty(),
                                    previousClose = snap?.previousClose,
                                    lineColor = sparkColor,
                                    tickFlash = tickFlash,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(20.dp)
                                )

                                Spacer(Modifier.height(5.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(
                                            text = priceStr ?: "—",
                                            style = TabularMonoTextStyle.copy(
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = tpColors.textPrimary
                                            ),
                                            maxLines = 1
                                        )
                                        if (prevStr != null) {
                                            Text(
                                                text = "Prev $prevStr",
                                                style = TabularMonoTextStyle.copy(
                                                    fontSize = 8.5.sp,
                                                    color = tpColors.textMuted
                                                ),
                                                maxLines = 1
                                            )
                                        }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(if (isUp) tpColors.greenSoft else tpColors.redSoft)
                                            .padding(horizontal = 7.dp, vertical = 2.5.dp)
                                    ) {
                                        Text(
                                            text = if (snap != null) PriceFormatter.formatPercent(pct) else "•••",
                                            style = TabularMonoTextStyle.copy(
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isUp) tpColors.greenText else tpColors.redText
                                            ),
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (useThreeColumns) {
                    EqualHeightBentoRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalSpacing = 8.dp
                    ) {
                        majorIndices.forEach { idxAsset ->
                            renderIndexBentoTile(
                                idxAsset,
                                Modifier.fillMaxSize(),
                                isFullRowTile = false
                            )
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        val topPair = majorIndices.take(2)
                        if (topPair.isNotEmpty()) {
                            EqualHeightBentoRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalSpacing = 7.dp
                            ) {
                                topPair.forEach { idxAsset ->
                                    renderIndexBentoTile(
                                        idxAsset,
                                        Modifier.fillMaxSize(),
                                        isFullRowTile = false
                                    )
                                }
                                if (topPair.size == 1) Spacer(Modifier.fillMaxWidth())
                            }
                        }
                        majorIndices.drop(2).forEach { idxAsset ->
                            renderIndexBentoTile(idxAsset, Modifier.fillMaxWidth(), isFullRowTile = true)
                        }
                    }
                }
        }
    }

    selectedStatusAsset?.let { (statusAsset, statusInfo) ->
        TradingViewMarketStatusSheet(
            asset = statusAsset,
            status = statusInfo,
            language = if (isId) AppLanguage.ID else AppLanguage.EN,
            onDismiss = { selectedStatusAsset = null }
        )
    }
}

/**
 * Redesigned Global Gold Spotlight + Apple Stocks Inset Grouped Commodities Card.
 */
@Composable
private fun GlobalGoldAndCommoditiesCard(
    goldAsset: ResolvedAsset?,
    commodities: List<ResolvedAsset>,
    mergedSnapshots: Map<String, MarketAssetSnapshot>,
    currency: DisplayCurrency,
    usdToIdrRate: Double,
    isId: Boolean,
    onSelectAsset: (ResolvedAsset) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = rememberTactileHaptics()
    val tpColors = TradePulseTheme.colors
    val adaptive = TradePulseTheme.adaptive
    val outerRadius = ConcentricTokens.HeroRadius
    val goldRadius = ConcentricTokens.innerCorner(outerRadius, 8.dp)
    val listRadius = ConcentricTokens.innerCorner(outerRadius, 10.dp)

    AppleInsetGroupedCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("dashboard_global_commodities_card"),
        cornerRadius = outerRadius,
        elevation = 8.dp,
        ambientTint = AppleAmber
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 13.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Section Title Row with SF-style Commodity Bars Icon
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(tpColors.amberSoft),
                    contentAlignment = Alignment.Center
                ) {
                    AppleCommodityBarsIcon(
                        primaryColor = Color(0xFFF59E0B),
                        secondaryColor = Color(0xFFD97706),
                        size = 18.dp
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isId) "Emas & Komoditas Global" else "Global Gold & Commodities",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.5.sp,
                            letterSpacing = (-0.25).sp,
                            color = tpColors.textPrimary
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (isId) "Logam mulia, tembaga, dan energi dunia" else "Precious metals, copper & global energy",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            color = tpColors.textMuted
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Hero Spotlight: Emas Dunia (XAU/USD + IDR/gram + USD/gram)
            if (goldAsset != null) {
                val goldSnap = mergedSnapshots[goldAsset.tvSymbol]
                val goldUsdPerOz = goldSnap?.lastPrice
                val goldIdrPerGramStr = goldUsdPerOz?.let { PriceFormatter.formatGoldIdrPerGram(it, usdToIdrRate) }
                val goldUsdPerGramStr = goldUsdPerOz?.takeIf { it > 0.0 }?.let {
                    String.format(java.util.Locale.US, "$%.2f/gr", it / 31.1034768)
                }
                val goldPct = goldSnap?.changePercent ?: 0.0
                val goldUp = goldPct >= 0.0
                val goldTickFlash = rememberLivePriceTickFlash(
                    price = goldUsdPerOz,
                    symbolKey = goldAsset.tvSymbol
                )
                val goldPriceDisplay = goldUsdPerOz?.let {
                    PriceFormatter.formatGoldSpotUsd(it, priceScale = goldSnap?.priceScale ?: 100)
                }

                Spacer(Modifier.height(9.dp))

                val goldShape = RoundedCornerShape(goldRadius)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("global_gold_spotlight_card")
                        .clip(goldShape)
                        .background(
                            Brush.linearGradient(
                                colors = if (tpColors.isDark) {
                                    listOf(Color(0xFF2B200E), Color(0xFF1A1409))
                                } else {
                                    listOf(Color(0xFFFFFBEB), Color(0xFFFEF3C7))
                                }
                            )
                        )
                        .drawWithContent {
                            drawContent()
                            val r = goldRadius.toPx()
                            val strokePx = 1.dp.toPx()
                            val inset = strokePx / 2f
                            drawRoundRect(
                                brush = Brush.verticalGradient(
                                    colors = if (tpColors.isDark) {
                                        listOf(Color(0xFFFBBF24).copy(alpha = 0.52f), Color(0xFFD97706).copy(alpha = 0.18f))
                                    } else {
                                        listOf(Color(0xFFF59E0B).copy(alpha = 0.58f), Color(0xFFD97706).copy(alpha = 0.25f))
                                    }
                                ),
                                topLeft = Offset(inset, inset),
                                size = Size((size.width - strokePx).coerceAtLeast(0f), (size.height - strokePx).coerceAtLeast(0f)),
                                cornerRadius = CornerRadius(r, r),
                                style = Stroke(width = strokePx)
                            )
                        }
                        .iosTactilePress {
                            haptics.tap()
                            onSelectAsset(goldAsset)
                        }
                ) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.radialGradient(
                                    colorStops = arrayOf(
                                        0.0f to Color(0xFFFBBF24).copy(alpha = if (tpColors.isDark) 0.28f else 0.24f),
                                        0.55f to Color(0xFFF59E0B).copy(alpha = if (tpColors.isDark) 0.10f else 0.08f),
                                        1.0f to Color.Transparent
                                    )
                                )
                            )
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                AssetLogoAvatar(asset = goldAsset, size = 34.dp)
                                Spacer(Modifier.width(9.dp))
                                Column {
                                    Text(
                                        text = if (isId) "Emas Dunia" else "Global Gold",
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.5.sp,
                                            color = tpColors.textPrimary
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (goldUsdPerGramStr != null) "XAU/USD • $goldUsdPerGramStr" else "XAU/USD • Spot Global",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 10.sp,
                                            color = tpColors.textSecondary
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Spacer(Modifier.width(8.dp))

                            Box(
                                modifier = Modifier
                                    .widthIn(min = 62.dp)
                                    .clip(CircleShape)
                                    .background(if (goldUp) tpColors.greenSoft else tpColors.redSoft)
                                    .padding(horizontal = 9.dp, vertical = 4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (goldSnap != null) PriceFormatter.formatPercent(goldPct) else "Live",
                                    style = TabularMonoTextStyle.copy(
                                        fontSize = adaptive.constrainedBadgeSp(10.5f).sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (goldUp) tpColors.greenText else tpColors.redText
                                    ),
                                    maxLines = 1
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (goldPriceDisplay != null) {
                                    Text(
                                        text = goldPriceDisplay,
                                        style = TabularMonoTextStyle.copy(
                                            fontSize = 20.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            letterSpacing = (-0.5).sp,
                                            color = tpColors.textPrimary
                                        ),
                                        maxLines = 1
                                    )
                                } else {
                                    AppleSkeletonBlock(
                                        modifier = Modifier
                                            .width(120.dp)
                                            .height(20.dp),
                                        cornerRadius = 8.dp
                                    )
                                }

                                if (goldIdrPerGramStr != null) {
                                    val goldPillBg = if (tpColors.isDark) Color(0xFF1F170B) else Color.White.copy(alpha = 0.94f)
                                    val goldPillBorder = if (tpColors.isDark) {
                                        Color(0xFFFBBF24).copy(alpha = 0.55f)
                                    } else {
                                        Color(0xFFF59E0B).copy(alpha = 0.60f)
                                    }
                                    val goldPillInk = if (tpColors.isDark) Color(0xFFFDE68A) else tpColors.textPrimary
                                    Box(
                                        modifier = Modifier
                                            .testTag("gold_idr_per_gram_pill")
                                            .clip(CircleShape)
                                            .background(goldPillBg)
                                            .border(BorderStroke(1.dp, goldPillBorder), CircleShape)
                                            .padding(horizontal = 9.dp, vertical = 3.5.dp)
                                    ) {
                                        Text(
                                            text = "≈ $goldIdrPerGramStr",
                                            style = TabularMonoTextStyle.copy(
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = goldPillInk
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            Spacer(Modifier.width(10.dp))

                            Box(
                                modifier = Modifier
                                    .width(88.dp)
                                    .height(38.dp)
                                    .clip(RoundedCornerShape(ConcentricTokens.innerCorner(goldRadius, 8.dp)))
                                    .background(
                                        if (tpColors.isDark) Color.Black.copy(alpha = 0.32f)
                                        else Color.White.copy(alpha = 0.78f)
                                    )
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                IntradaySparkline(
                                    prices = goldSnap?.effectiveSparklinePrices().orEmpty(),
                                    previousClose = goldSnap?.previousClose,
                                    lineColor = if (goldUp) tpColors.greenAccent else tpColors.redAccent,
                                    tickFlash = goldTickFlash,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(28.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Commodities Bento Grid: Tight 2x2 Crash-Proof EqualHeightBentoRow Rows
            if (commodities.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    commodities.chunked(2).forEach { rowItems ->
                        EqualHeightBentoRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalSpacing = 7.dp
                        ) {
                            rowItems.forEach { comAsset ->
                                CommodityGridSubTile(
                                    asset = comAsset,
                                    snapshot = mergedSnapshots[comAsset.tvSymbol],
                                    currency = currency,
                                    usdToIdrRate = usdToIdrRate,
                                    isId = isId,
                                    onClick = {
                                        haptics.tap()
                                        onSelectAsset(comAsset)
                                    },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            if (rowItems.size == 1) Spacer(Modifier.fillMaxWidth())
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CommodityInsetListRow(
    asset: ResolvedAsset,
    snapshot: MarketAssetSnapshot?,
    currency: DisplayCurrency,
    usdToIdrRate: Double,
    isId: Boolean,
    onClick: () -> Unit
) {
    val tpColors = TradePulseTheme.colors
    val adaptive = TradePulseTheme.adaptive
    val pct = snapshot?.changePercent ?: 0.0
    val isUp = pct >= 0.0
    val tickFlash = rememberLivePriceTickFlash(
        price = snapshot?.lastPrice,
        symbolKey = asset.tvSymbol
    )

    val (displayTitle, unitLabel) = when (asset.symbol) {
        "XAGUSD" -> (if (isId) "Perak" else "Silver") to "XAG/USD • Spot"
        "COPPER" -> (if (isId) "Tembaga" else "Copper") to "HG • COMEX"
        "OIL" -> "WTI Crude" to "CL • NYMEX"
        "BRENT" -> "Brent Oil" to "UKOIL • ICE"
        else -> asset.symbol to asset.exchange
    }

    val priceStr = snapshot?.let {
        PriceFormatter.formatPriceDisplay(
            price = it.lastPrice,
            isIdxStock = asset.category == AssetCategory.IDX_STOCK,
            isIndex = false,
            isUsdIdr = false,
            currency = currency,
            usdToIdrRate = usdToIdrRate,
            compact = true,
            priceScale = it.priceScale
        )
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .testTag("dashboard_commodity_${asset.symbol}")
            .iosTactilePress(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        AssetLogoAvatar(asset = asset, size = 34.dp)

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                text = displayTitle,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = tpColors.textPrimary
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = unitLabel,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.5.sp,
                    color = tpColors.textMuted
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        IntradaySparkline(
            prices = snapshot?.effectiveSparklinePrices().orEmpty(),
            previousClose = snapshot?.previousClose,
            lineColor = if (isUp) AppleGreen else AppleRed,
            tickFlash = tickFlash,
            modifier = Modifier
                .width(54.dp)
                .height(24.dp)
        )

        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = priceStr ?: "—",
                style = TabularMonoTextStyle.copy(
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = tpColors.textPrimary
                ),
                maxLines = 1
            )
            Box(
                modifier = Modifier
                    .widthIn(min = 64.dp)
                    .clip(RoundedCornerShape(50))
                    .background(
                        when {
                            snapshot == null -> tpColors.pillBg
                            isUp -> tpColors.greenSoft
                            else -> tpColors.redSoft
                        }
                    )
                    .padding(horizontal = 8.dp, vertical = 2.5.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = snapshot?.let { PriceFormatter.formatPercent(pct) } ?: "•••",
                    style = TabularMonoTextStyle.copy(
                        fontSize = adaptive.constrainedBadgeSp(10.5f).sp,
                        fontWeight = FontWeight.Bold,
                        color = when {
                            snapshot == null -> tpColors.textMuted
                            isUp -> tpColors.greenText
                            else -> tpColors.redText
                        }
                    ),
                    textAlign = TextAlign.Center,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun CommodityGridSubTile(
    asset: ResolvedAsset,
    snapshot: MarketAssetSnapshot?,
    currency: DisplayCurrency,
    usdToIdrRate: Double,
    isId: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tpColors = TradePulseTheme.colors
    val adaptive = TradePulseTheme.adaptive
    val pct = snapshot?.changePercent ?: 0.0
    val isUp = pct >= 0.0
    val tickFlash = rememberLivePriceTickFlash(
        price = snapshot?.lastPrice,
        symbolKey = asset.tvSymbol
    )

    val (displayTitle, unitLabel) = when (asset.symbol) {
        "XAGUSD" -> (if (isId) "Perak" else "Silver") to "XAG/USD"
        "COPPER" -> (if (isId) "Tembaga" else "Copper") to "HG • COMEX"
        "OIL" -> "WTI Crude" to "CL • NYMEX"
        "BRENT" -> "Brent Oil" to "UKOIL"
        else -> asset.symbol to asset.exchange
    }

    val priceStr = snapshot?.let {
        PriceFormatter.formatPriceDisplay(
            price = it.lastPrice,
            isIdxStock = asset.category == AssetCategory.IDX_STOCK,
            isIndex = false,
            isUsdIdr = false,
            currency = currency,
            usdToIdrRate = usdToIdrRate,
            compact = true,
            priceScale = it.priceScale
        )
    } ?: "—"

    Ios3DSubTile(
        modifier = modifier
            .heightIn(min = 92.dp)
            .testTag("dashboard_commodity_${asset.symbol}"),
        cornerRadius = 18.dp,
        onClick = onClick
    ) {
        // Warm yellow-gold & directional silhouette glow inside each commodity Bento box
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.radialGradient(
                        colorStops = arrayOf(
                            0.0f to Color(0xFFF59E0B).copy(alpha = if (tpColors.isDark) 0.16f else 0.11f),
                            0.65f to (if (isUp) AppleGreen else AppleRed).copy(alpha = if (tpColors.isDark) 0.08f else 0.05f),
                            1.0f to Color.Transparent
                        )
                    )
                )
        )

        Column(modifier = Modifier.padding(horizontal = 11.dp, vertical = 10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AssetLogoAvatar(asset = asset, size = 30.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = displayTitle,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = tpColors.textPrimary
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = unitLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            color = tpColors.textMuted
                        ),
                        maxLines = 1
                    )
                }
            }

            Spacer(Modifier.height(7.dp))

            IntradaySparkline(
                prices = snapshot?.effectiveSparklinePrices().orEmpty(),
                previousClose = snapshot?.previousClose,
                lineColor = if (isUp) AppleGreen else AppleRed,
                tickFlash = tickFlash,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(19.dp)
            )

            Spacer(Modifier.height(7.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = priceStr,
                    style = TabularMonoTextStyle.copy(
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = tpColors.textPrimary
                    ),
                    maxLines = 1
                )
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(
                            when {
                                snapshot == null -> tpColors.pillBg
                                isUp -> tpColors.greenSoft
                                else -> tpColors.redSoft
                            }
                        )
                        .padding(horizontal = 8.dp, vertical = 2.5.dp)
                ) {
                    Text(
                        text = snapshot?.let { PriceFormatter.formatPercent(pct) } ?: "...",
                        style = TabularMonoTextStyle.copy(
                            fontSize = adaptive.constrainedBadgeSp(10.5f).sp,
                            fontWeight = FontWeight.Bold,
                            color = when {
                                snapshot == null -> tpColors.textMuted
                                isUp -> tpColors.greenText
                                else -> tpColors.redText
                            }
                        ),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/**
 * Completely Redesigned Fear & Greed Index Card (Apple Health + Apple Weather AQI Style):
 * - Split Hero Header: Big bold score + Zone Pill + concise summary on left;
 *   animated 240-deg gradient Ring Dial on right (zero text collision at any scale).
 * - Full-width Apple Weather AQI-style glowing spectrum linear meter with animated thumb bead.
 * - Clean Inset Grouped driver meters (Momentum, Breadth, Risk-On, News) with horizontal fills.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FearAndGreedDashboardCard(
    fearAndGreed: FearAndGreedResult,
    sentimentState: MarketSentimentUiState,
    language: AppLanguage,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isId = language == AppLanguage.ID
    val haptics = rememberTactileHaptics()
    val tpColors = TradePulseTheme.colors
    val adaptive = TradePulseTheme.adaptive
    val isSentimentLoading = sentimentState is MarketSentimentUiState.Loading

    val (zoneInk, zoneBg, silhouetteTint) = when (fearAndGreed.zone) {
        FearAndGreedZone.EXTREME_FEAR -> Triple(tpColors.redText, tpColors.redSoft, Color(0xFFEF4444))
        FearAndGreedZone.FEAR -> Triple(Color(0xFFF59E0B), tpColors.amberSoft, Color(0xFFF59E0B))
        FearAndGreedZone.NEUTRAL -> Triple(
            if (tpColors.isDark) Color(0xFFFBBF24) else Color(0xFFD97706),
            tpColors.amberSoft,
            Color(0xFFFBBF24)
        )
        FearAndGreedZone.GREED -> Triple(
            tpColors.greenText,
            tpColors.greenSoft,
            tpColors.greenAccent
        )
        FearAndGreedZone.EXTREME_GREED -> Triple(
            tpColors.greenText,
            tpColors.greenSoft,
            tpColors.greenAccent
        )
    }

    val sourceSubtitle = when {
        fearAndGreed.isAiBlended -> if (isId) "Psikologi Pasar & Analisis AI" else "Market Psychology + AI Blend"
        fearAndGreed.isOfflineCached -> if (isId) "Indikator Kuantitatif Tersimpan" else "Cached Quantitative Pulse"
        else -> if (isId) "Indikator Psikologi Pasar Real-Time" else "Real-Time Market Psychology"
    }

    val outerRadius = ConcentricTokens.HeroRadius
    val heroWellRadius = ConcentricTokens.innerCorner(outerRadius, 8.dp)
    val groupRadius = ConcentricTokens.innerCorner(outerRadius, 12.dp)

    Box(modifier = modifier.fillMaxWidth()) {
        AppleInsetGroupedCard(
            modifier = Modifier
                .fillMaxSize()
                .testTag("dashboard_sentiment_card"),
            cornerRadius = outerRadius,
            elevation = 8.dp,
            ambientTint = silhouetteTint
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 13.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Header Row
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
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(zoneBg),
                            contentAlignment = Alignment.Center
                        ) {
                            AppleGaugeIcon(
                                tint = zoneInk,
                                size = 18.dp
                            )
                        }
                        Spacer(Modifier.width(9.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Fear & Greed Index",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.5.sp,
                                    letterSpacing = (-0.25).sp,
                                    color = tpColors.textPrimary
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = sourceSubtitle,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = tpColors.textMuted,
                                    fontSize = 11.sp
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(Modifier.width(8.dp))

                    IconButton(
                        onClick = {
                            haptics.tap()
                            onRefresh()
                        },
                        enabled = !isSentimentLoading,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(tpColors.blueSoft)
                            .testTag("refresh_sentiment_button")
                    ) {
                        if (isSentimentLoading) {
                            AppleSkeletonBlock(
                                modifier = Modifier.size(20.dp),
                                cornerRadius = 10.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = if (isId) "Perbarui sentimen" else "Refresh sentiment",
                                tint = tpColors.blueAccent,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(9.dp))

                // Compact Info-Dense Apple Health / Weather AQI Hero Gauge
                AppleFearAndGreedHeroMeter(
                    result = fearAndGreed,
                    zoneInk = zoneInk,
                    zoneBg = zoneBg,
                    cornerRadius = heroWellRadius,
                    isId = isId
                )

                Spacer(Modifier.height(9.dp))

                // Compact 2x2 Bento Grid for 4 Drivers (Momentum, Luas Pasar, Selera Risiko, Berita) — zero dead height!
                val driverItems = listOf(
                    Triple(
                        if (isId) "Momentum" else "Momentum",
                        "${fearAndGreed.momentumScore}",
                        fearAndGreed.momentumScore
                    ),
                    Triple(
                        if (isId) "Luas Pasar" else "Breadth",
                        if (fearAndGreed.advancingCount + fearAndGreed.decliningCount > 0) {
                            "${fearAndGreed.advancingCount}↑ ${fearAndGreed.decliningCount}↓"
                        } else {
                            "${fearAndGreed.breadthScore}"
                        },
                        fearAndGreed.breadthScore
                    ),
                    Triple(
                        if (isId) "Selera Risiko" else "Risk Appetite",
                        "${fearAndGreed.riskAppetiteScore}",
                        fearAndGreed.riskAppetiteScore
                    ),
                    Triple(
                        if (isId) "Berita" else "News Pulse",
                        "${fearAndGreed.newsSentimentScore}",
                        fearAndGreed.newsSentimentScore
                    )
                )

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    driverItems.chunked(2).forEach { pair ->
                        EqualHeightBentoRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalSpacing = 7.dp
                        ) {
                            pair.forEach { (label, valText, score) ->
                                val accent = scoreToneColor(score)
                                val scoreTextInk = scoreTextToneColor(score, tpColors)
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(groupRadius))
                                        .background(tpColors.subtleSurface)
                                        .border(0.75.dp, tpColors.cardBorder, RoundedCornerShape(groupRadius))
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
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
                                                    .background(accent)
                                            )
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontSize = 11.sp,
                                                    color = tpColors.textPrimary
                                                ),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Text(
                                            text = valText,
                                            style = TabularMonoTextStyle.copy(
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = scoreTextInk
                                            ),
                                            maxLines = 1
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(CircleShape)
                                            .background(if (tpColors.isDark) Color(0xFF1F2A3A) else Color(0xFFE5EAF3))
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth((score / 100f).coerceIn(0.08f, 1f))
                                                .fillMaxHeight()
                                                .clip(CircleShape)
                                                .background(accent)
                                        )
                                    }
                                }
                            }
                            if (pair.size == 1) Spacer(Modifier.fillMaxWidth())
                        }
                    }
                }

                // Automatic AI Index Sentiment Enrichment
                when (sentimentState) {
                    is MarketSentimentUiState.Idle -> Unit

                    is MarketSentimentUiState.Loading -> {
                        Spacer(Modifier.height(12.dp))
                        AiLiquidFlowLoadingBox(
                            statusText = if (isId) {
                                "Menyelaraskan sentimen berita indeks..."
                            } else {
                                "Syncing market news sentiment..."
                            },
                            compact = true,
                            progress = sentimentState.progress,
                            language = if (isId) AppLanguage.ID else AppLanguage.EN
                        )
                    }

                    is MarketSentimentUiState.Error -> {
                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(tpColors.amberSoft.copy(alpha = 0.78f))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = sentimentState.message,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = tpColors.amberText,
                                    fontSize = 11.5.sp,
                                    lineHeight = 16.sp
                                ),
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .heightIn(min = 36.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(tpColors.cardBg)
                                    .clickable {
                                        haptics.tap()
                                        onRefresh()
                                    }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (isId) "Muat Ulang" else "Retry",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = tpColors.blueAccent
                                    )
                                )
                            }
                        }
                    }

                    is MarketSentimentUiState.Success -> {
                        Spacer(Modifier.height(12.dp))
                        AiIndexSentimentBreakdown(
                            report = sentimentState.report,
                            isId = isId
                        )
                    }
                }
            }
        }

        AiFlowAnimatedBorderOverlay(
            isActive = isSentimentLoading,
            cornerRadius = outerRadius,
            modifier = Modifier.matchParentSize()
        )
    }
}

@Composable
private fun AppleFearAndGreedHeroMeter(
    result: FearAndGreedResult,
    zoneInk: Color,
    zoneBg: Color,
    cornerRadius: androidx.compose.ui.unit.Dp,
    isId: Boolean
) {
    val haptics = rememberTactileHaptics()
    val tpColors = TradePulseTheme.colors
    val adaptive = TradePulseTheme.adaptive
    val prefersReducedMotion = rememberPrefersReducedMotion()

    val targetFraction = (result.score / 100f).coerceIn(0.02f, 0.98f)
    val dialAnim = remember {
        Animatable(if (prefersReducedMotion) targetFraction else 0.02f)
    }
    val pulseScale = remember { Animatable(1f) }
    var tapCount by remember { mutableIntStateOf(0) }
    var lastHandledTap by remember { mutableIntStateOf(0) }

    LaunchedEffect(targetFraction, tapCount, prefersReducedMotion) {
        val isUserTap = tapCount != lastHandledTap
        lastHandledTap = tapCount
        if (prefersReducedMotion) {
            dialAnim.snapTo(targetFraction)
            pulseScale.snapTo(1f)
        } else if (isUserTap) {
            val swingTarget = (if (targetFraction >= 0.5f) targetFraction - 0.18f else targetFraction + 0.18f)
                .coerceIn(0.04f, 0.96f)
            dialAnim.animateTo(
                targetValue = swingTarget,
                animationSpec = tween(durationMillis = 120)
            )
            dialAnim.animateTo(
                targetValue = targetFraction,
                initialVelocity = if (targetFraction >= 0.5f) 0.95f else -0.95f,
                animationSpec = spring(dampingRatio = 0.45f, stiffness = 145f)
            )
            pulseScale.snapTo(0.94f)
            pulseScale.animateTo(1f, spring(dampingRatio = 0.56f, stiffness = 280f))
        } else {
            val delta = kotlin.math.abs(targetFraction - dialAnim.value)
            if (delta >= 0.005f) {
                dialAnim.animateTo(
                    targetValue = targetFraction,
                    initialVelocity = 0f,
                    animationSpec = spring(dampingRatio = 0.76f, stiffness = 95f)
                )
            } else {
                dialAnim.snapTo(targetFraction)
            }
        }
    }

    val animFraction = dialAnim.value.coerceIn(0.0f, 1.0f)
    val displayedScore = if (kotlin.math.abs(animFraction - targetFraction) < 0.012f) {
        result.score
    } else {
        kotlin.math.round(animFraction * 100f).toInt().coerceIn(0, 100)
    }

    val interpretationText = when (result.zone) {
        FearAndGreedZone.EXTREME_FEAR -> if (isId) "Pasar defensif ekstrem; peluang akumulasi selektif" else "Deeply defensive mood; selective accumulation zone"
        FearAndGreedZone.FEAR -> if (isId) "Pelaku pasar berhati-hati menanti katalis baru" else "Cautious sentiment while awaiting clearer catalysts"
        FearAndGreedZone.NEUTRAL -> if (isId) "Keseimbangan sehat antara minat beli & lindung nilai" else "Balanced positioning between buyers and hedges"
        FearAndGreedZone.GREED -> if (isId) "Momentum beli dominan; kelola risiko kenaikan" else "Strong risk appetite driving healthy momentum"
        FearAndGreedZone.EXTREME_GREED -> if (isId) "Euforia tinggi; waspadai konsolidasi jangka pendek" else "Elevated euphoria; watch short-term pullbacks"
    }

    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("fear_and_greed_gauge")
            .clip(shape)
            .background(tpColors.subtleSurface)
            .clickable {
                haptics.bounceImpact()
                tapCount++
            }
    ) {
        // Dynamic zone + warm gold silhouette glow in backdrop for unmistakable Apple depth
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.horizontalGradient(
                        colorStops = arrayOf(
                            0.0f to zoneInk.copy(alpha = if (tpColors.isDark) 0.24f else 0.18f),
                            0.55f to Color(0xFFF59E0B).copy(alpha = if (tpColors.isDark) 0.12f else 0.09f),
                            1.0f to zoneInk.copy(alpha = if (tpColors.isDark) 0.10f else 0.06f)
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Top Split: Left Score + Zone Callout | Right Precision 240° Ring Dial
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        modifier = Modifier.graphicsLayer {
                            scaleX = pulseScale.value
                            scaleY = pulseScale.value
                        }
                    ) {
                        Text(
                            text = "$displayedScore",
                            style = TabularMonoTextStyle.copy(
                                fontSize = 34.sp,
                                lineHeight = 36.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.8).sp,
                                color = zoneInk
                            ),
                            maxLines = 1
                        )
                        Text(
                            text = "/100",
                            style = TabularMonoTextStyle.copy(
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = tpColors.textMuted
                            ),
                            modifier = Modifier.padding(bottom = 4.dp, start = 2.dp),
                            maxLines = 1
                        )
                    }

                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(zoneBg)
                            .padding(horizontal = 10.dp, vertical = 3.5.dp)
                    ) {
                        Text(
                            text = if (isId) result.zone.labelId else result.zone.labelEn,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = adaptive.constrainedBadgeSp(11f).sp,
                                fontWeight = FontWeight.Bold,
                                color = zoneInk
                            ),
                            maxLines = 1
                        )
                    }
                }

                Spacer(Modifier.width(10.dp))

                // Precision 240° Apple Ring Dial
                val trackColor = if (tpColors.isDark) Color(0xFF202533) else Color(0xFFE3E6F0)
                val spectrumColors = listOf(
                    AppleRed,
                    Color(0xFFFF9500),
                    Color(0xFFFFCC00),
                    Color(0xFF3BF08A),
                    tpColors.greenAccent
                )
                androidx.compose.foundation.Canvas(
                    modifier = Modifier
                        .size(76.dp)
                        .graphicsLayer {
                            scaleX = pulseScale.value
                            scaleY = pulseScale.value
                        }
                ) {
                    val strokeW = 8.5.dp.toPx()
                    val pad = strokeW / 2f + 3.dp.toPx()
                    val arcDim = (size.minDimension - pad * 2f).coerceAtLeast(24f)
                    val topLeft = Offset((size.width - arcDim) / 2f, (size.height - arcDim) / 2f)
                    val arcSize = Size(arcDim, arcDim)
                    val startDeg = 150f
                    val totalSweep = 240f

                    // Track groove
                    drawArc(
                        color = trackColor,
                        startAngle = startDeg,
                        sweepAngle = totalSweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round)
                    )

                    // Multi-segment smooth color spectrum
                    val gap = 4.5f
                    val segSweep = (totalSweep - gap * 4f) / 5f
                    spectrumColors.forEachIndexed { idx, col ->
                        val sAngle = startDeg + idx * (segSweep + gap)
                        drawArc(
                            color = col.copy(alpha = 0.30f),
                            startAngle = sAngle,
                            sweepAngle = segSweep,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokeW, cap = StrokeCap.Round)
                        )
                    }

                    // Active sweep fill in bright zone color
                    drawArc(
                        color = zoneInk,
                        startAngle = startDeg,
                        sweepAngle = (totalSweep * animFraction).coerceAtLeast(4f),
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round)
                    )

                    // Glowing live thumb dot on ring
                    val angleDeg = startDeg + totalSweep * animFraction
                    val angleRad = angleDeg * PI / 180.0
                    val r = arcDim / 2f
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val dotPt = Offset(
                        x = cx + (r * cos(angleRad)).toFloat(),
                        y = cy + (r * sin(angleRad)).toFloat()
                    )
                    drawCircle(
                        color = Color.White,
                        radius = strokeW * 0.62f,
                        center = dotPt
                    )
                    drawCircle(
                        color = zoneInk,
                        radius = strokeW * 0.36f,
                        center = dotPt
                    )
                }
            }

            // Full-width unclipped Risk Appetite / Market Psychology Interpretation Banner
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (tpColors.isDark) Color.White.copy(alpha = 0.05f) else Color.White.copy(alpha = 0.72f))
                    .padding(horizontal = 12.dp, vertical = 9.dp)
            ) {
                Text(
                    text = interpretationText,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        fontWeight = FontWeight.Medium,
                        color = tpColors.textPrimary
                    )
                )
            }

            // Full-Width Apple Weather AQI–style Spectrum Linear Track (Canvas — zero SubcomposeLayout)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                androidx.compose.foundation.Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(18.dp)
                ) {
                    val trackH = 8.dp.toPx()
                    val trackY = (size.height - trackH) / 2f
                    val trackRadius = trackH / 2f
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                AppleRed,
                                Color(0xFFFF9500),
                                Color(0xFFFFCC00),
                                Color(0xFF69D887),
                                AppleGreen
                            )
                        ),
                        topLeft = Offset(0f, trackY),
                        size = Size(size.width, trackH),
                        cornerRadius = CornerRadius(trackRadius, trackRadius)
                    )
                    val outerR = 8.dp.toPx()
                    val innerR = 4.5.dp.toPx()
                    val cx = (outerR + (size.width - outerR * 2f).coerceAtLeast(0f) * animFraction)
                        .coerceIn(outerR, (size.width - outerR).coerceAtLeast(outerR))
                    val cy = size.height / 2f
                    drawCircle(
                        color = Color.White,
                        radius = outerR,
                        center = Offset(cx, cy)
                    )
                    drawCircle(
                        color = zoneInk,
                        radius = innerR,
                        center = Offset(cx, cy)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (isId) "0 • Takut Ekstrem" else "0 • Extreme Fear",
                        style = TabularMonoTextStyle.copy(
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = tpColors.redText
                        ),
                        maxLines = 1
                    )
                    Text(
                        text = if (isId) "Euforia • 100" else "Greed • 100",
                        style = TabularMonoTextStyle.copy(
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = tpColors.greenText
                        ),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AiIndexSentimentBreakdown(
    report: MarketSentimentReport,
    isId: Boolean
) {
    val tpColors = TradePulseTheme.colors
    val adaptive = TradePulseTheme.adaptive
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        AppleInsetHairlineDivider(startIndent = 0.dp, endIndent = 0.dp)

        if (report.indices.isNotEmpty()) {
            // Always keep SPX, NDX, and IHSG in a single balanced 3-column horizontal row (never 2 on top + 1 below)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                report.indices.take(3).forEach { item ->
                    val (bg, ink, biasLabel) = when (item.bias) {
                        MarketSentimentBias.BULLISH -> Triple(tpColors.greenSoft, tpColors.greenText, "Bullish")
                        MarketSentimentBias.BEARISH -> Triple(tpColors.redSoft, tpColors.redText, "Bearish")
                        MarketSentimentBias.NEUTRAL -> Triple(tpColors.amberSoft, tpColors.amberText, if (isId) "Netral" else "Neutral")
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(bg)
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = item.symbol,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = adaptive.constrainedBadgeSp(11.5f).sp,
                                    color = tpColors.textPrimary
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${item.score}",
                                style = TabularMonoTextStyle.copy(
                                    fontSize = adaptive.constrainedBadgeSp(12.5f).sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ink
                                ),
                                maxLines = 1
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(ink)
                            )
                            Text(
                                text = biasLabel,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = adaptive.constrainedBadgeSp(10.5f).sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ink
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        if (report.summary.isNotBlank()) {
            val conciseSummary = remember(report.summary, report.overallBias, report.overallScore, isId) {
                com.example.domain.AlgorithmicNlgWriter.compressRiskAppetiteSummary(
                    rawSummary = report.summary,
                    bias = report.overallBias,
                    score = report.overallScore,
                    isId = isId
                )
            }
            val strongestIndex = remember(report.indices) {
                report.indices.maxByOrNull { it.score }
            }
            val (postureText, actionChipText, chipInk, chipBg) = when (report.overallBias) {
                MarketSentimentBias.BULLISH -> Quadruple(
                    if (isId) "Minat Beli Kuat" else "Risk-On",
                    if (isId) "Akumulasi Bertahap" else "Gradual Buy",
                    tpColors.greenText,
                    tpColors.greenSoft
                )
                MarketSentimentBias.BEARISH -> Quadruple(
                    if (isId) "Waspada Risiko" else "Risk-Off",
                    if (isId) "Jaga Modal" else "Protect Capital",
                    tpColors.redText,
                    tpColors.redSoft
                )
                MarketSentimentBias.NEUTRAL -> Quadruple(
                    if (isId) "Pasar Seimbang" else "Balanced",
                    if (isId) "Selektif di Support" else "Selective Entry",
                    tpColors.amberText,
                    tpColors.amberSoft
                )
            }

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
                        text = if (isId) "Ringkasan Selera Risiko Pasar" else "Market Risk Appetite Summary",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = tpColors.blueAccent,
                            letterSpacing = 0.1.sp
                        )
                    )
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(chipBg)
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = actionChipText,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = chipInk
                            ),
                            maxLines = 1
                        )
                    }
                }

                // Scannable 2-pill takeaway bar (Kondisi Pasar + Indeks Pendorong)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (tpColors.isDark) Color.White.copy(alpha = 0.04f) else Color.White.copy(alpha = 0.75f))
                            .padding(horizontal = 9.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = if (isId) "Arah: $postureText (${report.overallScore}/100)" else "Tone: $postureText (${report.overallScore}/100)",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = tpColors.textPrimary
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (strongestIndex != null) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (tpColors.isDark) Color.White.copy(alpha = 0.04f) else Color.White.copy(alpha = 0.75f))
                                .padding(horizontal = 9.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = if (isId) "Terkuat: ${strongestIndex.symbol} (${strongestIndex.score})" else "Leader: ${strongestIndex.symbol} (${strongestIndex.score})",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = tpColors.textPrimary
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Text(
                    text = conciseSummary,
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = tpColors.textSecondary,
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp
                    )
                )
            }
        }
    }
}

private data class Quadruple<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D
)

private fun scoreToneColor(score: Int): Color = when {
    score >= 60 -> AppleGreen
    score <= 40 -> AppleRed
    else -> AppleAmber
}

private fun scoreTextToneColor(
    score: Int,
    tpColors: com.example.ui.theme.TradePulseColors
): Color = when {
    score >= 60 -> tpColors.greenText
    score <= 40 -> tpColors.redText
    else -> tpColors.amberText
}
