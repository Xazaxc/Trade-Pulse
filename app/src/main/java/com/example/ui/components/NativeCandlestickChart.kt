package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.EventNote
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.AssetCategory
import com.example.data.ChartTimeframe
import com.example.data.LiveMarketScheduleTracker
import com.example.data.ResolvedAsset
import com.example.domain.Candle
import com.example.ui.theme.AppleGreen
import com.example.ui.theme.AppleRed
import com.example.ui.theme.ConcentricTokens
import com.example.ui.theme.TabularMonoTextStyle
import com.example.ui.theme.TradePulseTheme
import com.example.util.AppLanguage
import com.example.util.DisplayCurrency
import com.example.util.PriceFormatter
import com.example.util.rememberTactileHaptics
import kotlin.math.max
import kotlin.math.min

private enum class NativeChartStyle { CANDLE, LINE }

/**
 * Stage 1 Default View: Sleek Native Interactive Chart (Candlestick & Line modes)
 * with compact iOS-style timeframe bar, 2-icon Candlestick/Line segmented pill toggle,
 * inline expand-to-TradingView trigger, and Pure Black Dark Mode support.
 */
@Composable
fun NativeCandlestickChart(
    asset: ResolvedAsset,
    candles: List<Candle>,
    lastPrice: Double?,
    changePercent: Double?,
    selectedTimeframe: ChartTimeframe,
    isLoading: Boolean,
    currency: DisplayCurrency,
    usdToIdrRate: Double,
    language: AppLanguage,
    onSelectTimeframe: (ChartTimeframe) -> Unit,
    onExpandTradingView: () -> Unit,
    modifier: Modifier = Modifier,
    fillMaxHeight: Boolean = false,
    isCandlestickStyle: Boolean = true,
    onToggleChartStyle: ((Boolean) -> Unit)? = null,
    onRefreshSchedule: (() -> Unit)? = null,
    priceScale: Int = 100,
    chartDrawings: List<com.example.data.ChartDrawingObject> = emptyList(),
    onSaveChartDrawing: ((com.example.data.ChartDrawingType, Long, Double, Long, Double) -> Unit)? = null,
    onClearChartDrawings: (() -> Unit)? = null
) {
    val haptics = rememberTactileHaptics()
    val tpColors = TradePulseTheme.colors
    val errorBoundary = LocalRuntimeErrorBoundary.current
    val chartModuleKey = com.example.domain.LiveCrashAndStagedSelfHealEngine.MODULE_CANDLESTICK_CHART
    val isId = language == AppLanguage.ID
    var showMarketStatusSheet by remember { mutableStateOf(false) }

    val scheduleSnapshot by LiveMarketScheduleTracker.snapshot.collectAsStateWithLifecycle()
    val liveClockMillis = rememberLiveMarketClockMillis()
    val sessionStatus = remember(asset.tvSymbol, liveClockMillis, scheduleSnapshot) {
        MarketSessionHelper.getSessionStatus(asset, liveClockMillis, scheduleSnapshot)
    }
    // Sanitize historical bars ONLY when the underlying candle list changes (NOT on every sub-second tick!)
    val historicalCandles = remember(candles) {
        errorBoundary.guardOperation(
            moduleKey = chartModuleKey,
            operationTag = "NativeChart.historicalCandles",
            fallback = emptyList(),
            contextSymbol = asset.symbol,
            timeframe = selectedTimeframe.label,
            language = language
        ) {
            sanitizeHistoricalCandles(candles)
        }
    }
    val liveTick = remember(asset.symbol, lastPrice) {
        if (lastPrice != null && lastPrice.isFinite() && lastPrice > 0.0) {
            RealtimeMarketTick(
                symbol = asset.symbol,
                price = lastPrice,
                timestampMillis = System.currentTimeMillis()
            )
        } else null
    }
    val isLiveSessionStreaming = sessionStatus.phase == MarketSessionPhase.OPEN ||
        sessionStatus.phase == MarketSessionPhase.PRE_MARKET ||
        sessionStatus.phase == MarketSessionPhase.POST_MARKET ||
        sessionStatus.phase == MarketSessionPhase.OVERNIGHT
    val visibleCandles = remember(historicalCandles, lastPrice) {
        errorBoundary.guardOperation(
            moduleKey = chartModuleKey,
            operationTag = "NativeChart.downsampleVisibleCandles",
            fallback = historicalCandles.takeLast(72),
            contextSymbol = asset.symbol,
            timeframe = selectedTimeframe.label,
            language = language
        ) {
            val base = if (historicalCandles.size <= 72) {
                historicalCandles
            } else {
                val targetCount = 72
                val step = (historicalCandles.size - 1).toDouble() / (targetCount - 1).toDouble()
                List(targetCount) { i ->
                    val idx = if (i == targetCount - 1) {
                        historicalCandles.lastIndex
                    } else {
                        (i * step).toInt().coerceIn(0, historicalCandles.lastIndex)
                    }
                    historicalCandles[idx]
                }
            }
            if (base.isNotEmpty() && liveTick != null) {
                RealTimeCandlestickTickEngine.applyTickToSeries(
                    candles = base,
                    tick = liveTick,
                    bucketDurationMs = selectedTimeframe.bucketDurationMs
                )
            } else {
                base
            }
        }
    }
    val interactiveCandleState = rememberInteractiveCandlestickState(
        candlesCount = historicalCandles.size,
        initialShowEma = false,
        initialShowVolume = false
    )
    // Reset all indicator presets to zero whenever entering an asset chart so candlesticks render clean first
    androidx.compose.runtime.LaunchedEffect(asset.tvSymbol) {
        interactiveCandleState.showEmaOverlays = false
        interactiveCandleState.showVolumeBars = false
        interactiveCandleState.showBollingerBands = false
        interactiveCandleState.showAtrTrailingStop = false
        interactiveCandleState.showRsiSubPanel = false
        interactiveCandleState.showMacdSubPanel = false
    }
    // Reset viewport ONLY on symbol or timeframe switch — NEVER reset user zoom/pan when live ticks append/update bars!
    androidx.compose.runtime.LaunchedEffect(asset.tvSymbol, selectedTimeframe) {
        errorBoundary.guardUnit(
            moduleKey = chartModuleKey,
            operationTag = "NativeChart.resetViewportOnSwitch",
            contextSymbol = asset.symbol,
            timeframe = selectedTimeframe.label,
            language = language
        ) {
            interactiveCandleState.syncDatasetSize(historicalCandles.size)
            interactiveCandleState.resetViewport()
        }
    }
    androidx.compose.runtime.LaunchedEffect(historicalCandles.size) {
        errorBoundary.guardUnit(
            moduleKey = chartModuleKey,
            operationTag = "NativeChart.syncDatasetSize",
            contextSymbol = asset.symbol,
            timeframe = selectedTimeframe.label,
            language = language
        ) {
            interactiveCandleState.syncDatasetSize(historicalCandles.size)
        }
    }
    var inspectedCandleFromInteractive by remember(asset.tvSymbol, selectedTimeframe) { mutableStateOf<Candle?>(null) }
    var inspectedIndex by remember(visibleCandles.size) { mutableStateOf<Int?>(null) }
    var localChartStyle by remember { mutableStateOf(if (isCandlestickStyle) NativeChartStyle.CANDLE else NativeChartStyle.LINE) }
    val chartStyle = if (onToggleChartStyle != null) {
        if (isCandlestickStyle) NativeChartStyle.CANDLE else NativeChartStyle.LINE
    } else {
        localChartStyle
    }

    val activeCandle = if (chartStyle == NativeChartStyle.CANDLE) {
        inspectedCandleFromInteractive
    } else {
        inspectedIndex?.let { visibleCandles.getOrNull(it) }
    }
    val displayPrice = activeCandle?.close ?: lastPrice ?: historicalCandles.lastOrNull()?.close ?: 0.0
    val pct = changePercent ?: 0.0
    val isUp = pct >= 0.0
    val vividBullColor = com.example.ui.theme.ProChartBullish
    val vividBearColor = if (tpColors.isDark) Color(0xFFFF4D42) else AppleRed
    val accentColor = if (isUp) vividBullColor else vividBearColor
    val isGoldSpot = asset.symbol == "XAUUSD"

    fun fmtPrice(value: Double): String = PriceFormatter.formatPriceDisplay(
        price = value,
        isIdxStock = asset.category == AssetCategory.IDX_STOCK,
        isIndex = asset.category == AssetCategory.INDEX,
        isUsdIdr = asset.symbol == "USDIDR",
        currency = currency,
        usdToIdrRate = usdToIdrRate,
        compact = false,
        priceScale = priceScale,
        isGoldSpot = isGoldSpot
    )

    val maxHigh = visibleCandles.maxOfOrNull { it.high } ?: 0.0
    val minLow = visibleCandles.minOfOrNull { it.low } ?: 0.0

    Ios3DCard(
        modifier = if (fillMaxHeight) modifier.fillMaxSize() else modifier.fillMaxWidth(),
        cornerRadius = if (fillMaxHeight) ConcentricTokens.CardRadius else ConcentricTokens.HeroRadius,
        elevation = if (fillMaxHeight) 8.dp else 10.dp
    ) {
        Column(
            modifier = (if (fillMaxHeight) Modifier.fillMaxSize() else Modifier.fillMaxWidth())
                .padding(
                    horizontal = if (fillMaxHeight) 14.dp else 18.dp,
                    vertical = if (fillMaxHeight) 12.dp else 18.dp
                )
        ) {
            // Chart Header: Clean 2-tier institutional quote layout
            val sessionTitle = if (isId) sessionStatus.titleId else sessionStatus.titleEn
            val sessionCd = if (isId) {
                "Status pasar: ${sessionStatus.titleId}. Ketuk untuk melihat jadwal lengkap."
            } else {
                "Market status: ${sessionStatus.titleEn}. Tap for schedule details."
            }
            val sessionAccentColor = when (sessionStatus.phase) {
                MarketSessionPhase.OPEN -> tpColors.greenText
                MarketSessionPhase.PRE_MARKET -> tpColors.amberText
                MarketSessionPhase.POST_MARKET, MarketSessionPhase.OVERNIGHT -> tpColors.blueOnSoft
                MarketSessionPhase.HOLIDAY -> tpColors.redText
                MarketSessionPhase.CLOSED -> tpColors.textSecondary
            }
            val sessionBadgeBg = when (sessionStatus.phase) {
                MarketSessionPhase.OPEN -> if (tpColors.isDark) Color(0xFF114D31) else Color(0xFF4BFF94)
                MarketSessionPhase.PRE_MARKET -> tpColors.amberSoft
                MarketSessionPhase.POST_MARKET, MarketSessionPhase.OVERNIGHT -> tpColors.blueSoft
                MarketSessionPhase.HOLIDAY -> tpColors.redSoft
                MarketSessionPhase.CLOSED -> tpColors.subtleSurface
            }
            val sessionBadgeBorder = when (sessionStatus.phase) {
                MarketSessionPhase.OPEN -> Color(0xFF4BFF94).copy(alpha = if (tpColors.isDark) 0.72f else 0.90f)
                else -> sessionAccentColor.copy(alpha = 0.50f)
            }
            val sessionBadgeTextColor = when (sessionStatus.phase) {
                MarketSessionPhase.OPEN -> if (tpColors.isDark) Color(0xFF8CFFBE) else Color(0xFF032D17)
                else -> sessionAccentColor
            }

            if (fillMaxHeight) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .clip(RoundedCornerShape(8.dp))
                                .background(tpColors.blueSoft)
                                .border(0.75.dp, tpColors.blueAccent.copy(alpha = 0.24f), RoundedCornerShape(8.dp))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = asset.tvSymbol,
                                style = TabularMonoTextStyle.copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = tpColors.blueOnSoft
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = fmtPrice(displayPrice),
                            style = TabularMonoTextStyle.copy(
                                fontSize = 19.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.4).sp,
                                color = tpColors.textPrimary
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (activeCandle != null && activeCandle.label.isNotBlank()) {
                            Text(
                                text = activeCandle.label,
                                style = TabularMonoTextStyle.copy(
                                    fontSize = 10.5.sp,
                                    color = tpColors.textMuted,
                                    fontWeight = FontWeight.Medium
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .testTag("chart_market_status_badge")
                                .clip(CircleShape)
                                .background(sessionBadgeBg)
                                .border(1.dp, sessionBadgeBorder, CircleShape)
                                .semantics { contentDescription = sessionCd }
                                .clickable(role = Role.Button) {
                                    haptics.tap()
                                    showMarketStatusSheet = true
                                }
                                .padding(start = 5.dp, end = 9.dp, top = 3.5.dp, bottom = 3.5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.5.dp)
                        ) {
                            TradingViewSessionLogo(phase = sessionStatus.phase, size = 19.dp)
                            Text(
                                text = sessionTitle,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = sessionBadgeTextColor
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (isUp) tpColors.greenSoft else tpColors.redSoft)
                                .border(
                                    width = 0.7.dp,
                                    color = accentColor.copy(alpha = 0.28f),
                                    shape = RoundedCornerShape(9.dp)
                                )
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = if (isUp) Icons.AutoMirrored.Rounded.TrendingUp else Icons.AutoMirrored.Rounded.TrendingDown,
                                contentDescription = null,
                                tint = if (isUp) tpColors.greenText else tpColors.redText,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = PriceFormatter.formatPercent(pct),
                                style = TabularMonoTextStyle.copy(
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isUp) tpColors.greenText else tpColors.redText
                                )
                            )
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Tier 1: Exchange Ticker Pill (Left) + Unified Session Status Pill (Right) with balanced height
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f, fill = false)
                                    .height(28.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(tpColors.blueSoft)
                                    .border(0.8.dp, tpColors.blueAccent.copy(alpha = 0.24f), RoundedCornerShape(9.dp))
                                    .padding(horizontal = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = asset.tvSymbol,
                                    style = TabularMonoTextStyle.copy(
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.1.sp,
                                        color = tpColors.blueOnSoft
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (activeCandle != null && activeCandle.label.isNotBlank()) {
                                Box(
                                    modifier = Modifier
                                        .height(28.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(tpColors.subtleSurface)
                                        .padding(horizontal = 7.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = activeCandle.label,
                                        style = TabularMonoTextStyle.copy(
                                            fontSize = 10.sp,
                                            color = tpColors.textSecondary,
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .height(28.dp)
                                .testTag("chart_market_status_badge")
                                .clip(CircleShape)
                                .background(sessionBadgeBg)
                                .border(1.dp, sessionBadgeBorder, CircleShape)
                                .semantics { contentDescription = sessionCd }
                                .clickable(role = Role.Button) {
                                    haptics.tap()
                                    showMarketStatusSheet = true
                                }
                                .padding(start = 5.dp, end = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            TradingViewSessionLogo(
                                phase = sessionStatus.phase,
                                size = 18.dp
                            )
                            Text(
                                text = sessionTitle,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = sessionBadgeTextColor
                                ),
                                maxLines = 1
                            )
                        }
                    }

                    // Tier 2: Hero Live Price (Left) paired directly with Performance Delta Pill (Right)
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
                                text = fmtPrice(displayPrice),
                                style = TabularMonoTextStyle.copy(
                                    fontSize = 26.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = (-0.6).sp,
                                    color = tpColors.textPrimary
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (isGoldSpot && displayPrice > 0.0 && usdToIdrRate > 0.0) {
                                val goldInk = if (tpColors.isDark) Color(0xFFFDE68A) else Color(0xFF6E3200)
                                Text(
                                    text = "USD / troy oz  •  ≈ ${PriceFormatter.formatGoldIdrPerGram(displayPrice, usdToIdrRate)}",
                                    style = TabularMonoTextStyle.copy(
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = goldInk
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Spacer(Modifier.width(10.dp))

                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(11.dp))
                                .background(if (isUp) tpColors.greenSoft else tpColors.redSoft)
                                .border(
                                    width = 0.8.dp,
                                    color = accentColor.copy(alpha = 0.30f),
                                    shape = RoundedCornerShape(11.dp)
                                )
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = if (isUp) Icons.AutoMirrored.Rounded.TrendingUp else Icons.AutoMirrored.Rounded.TrendingDown,
                                contentDescription = null,
                                tint = if (isUp) tpColors.greenText else tpColors.redText,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = PriceFormatter.formatPercent(pct),
                                style = TabularMonoTextStyle.copy(
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isUp) tpColors.greenText else tpColors.redText
                                )
                            )
                        }
                    }
                }
            }

            // Borderless Soft-Fill US Stock Holiday / Early Close Banner (restored clean Apple pill look)
            val usHolidayNotice = sessionStatus.activeHoliday ?: sessionStatus.earlyCloseToday ?: sessionStatus.upcomingHoliday
            val usNoticeDays = if (sessionStatus.activeHoliday != null || sessionStatus.earlyCloseToday != null) 0 else sessionStatus.daysUntilUpcomingHoliday
            val isUsRelevant = asset.category == AssetCategory.US_STOCK || asset.symbol in setOf("SPX", "NDX", "DJI")
            if (isUsRelevant && usHolidayNotice != null && usNoticeDays != null && usNoticeDays <= 7) {
                Spacer(Modifier.height(if (fillMaxHeight) 6.dp else 10.dp))
                val isHolidayNow = sessionStatus.activeHoliday != null
                val noticeAccent = if (isHolidayNow) tpColors.redText else tpColors.amberText
                val noticeBg = if (isHolidayNow) {
                    tpColors.redSoft.copy(alpha = if (tpColors.isDark) 0.72f else 0.90f)
                } else {
                    tpColors.amberSoft.copy(alpha = if (tpColors.isDark) 0.68f else 0.88f)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("chart_holiday_schedule_banner")
                        .clip(CircleShape)
                        .background(noticeBg)
                        .clickable(role = Role.Button) {
                            haptics.tap()
                            showMarketStatusSheet = true
                        }
                        .padding(horizontal = 10.dp, vertical = if (fillMaxHeight) 5.dp else 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(noticeAccent.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.EventNote,
                            contentDescription = if (isId) "Jadwal libur bursa" else "Exchange holiday schedule",
                            tint = noticeAccent,
                            modifier = Modifier.size(13.5.dp)
                        )
                    }
                    val noticeText = when {
                        isHolidayNow -> if (isId) {
                            "Bursa AS Libur: ${usHolidayNotice.nameId}"
                        } else {
                            "US Holiday: ${usHolidayNotice.nameEn}"
                        }
                        usNoticeDays == 0 -> if (isId) {
                            "${usHolidayNotice.nameId} hari ini"
                        } else {
                            "${usHolidayNotice.nameEn} today"
                        }
                        usNoticeDays == 1 -> if (isId) {
                            "Besok: ${usHolidayNotice.nameId}"
                        } else {
                            "Tomorrow: ${usHolidayNotice.nameEn}"
                        }
                        else -> if (isId) {
                            "$usNoticeDays hari lagi: ${usHolidayNotice.nameId}"
                        } else {
                            "In $usNoticeDays days: ${usHolidayNotice.nameEn}"
                        }
                    }
                    Text(
                        text = noticeText,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = noticeAccent
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Row(
                        modifier = Modifier.padding(end = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(1.dp)
                    ) {
                        Text(
                            text = if (isId) "Jadwal" else "Schedule",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = tpColors.blueAccent
                            )
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = tpColors.blueAccent,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }

            // Inspected OHLC Readout panel when scrubbing — adaptive 2x2 / 4-column layout prevents text overlap
            if (activeCandle != null) {
                val openText = fmtPrice(activeCandle.open)
                val highText = fmtPrice(activeCandle.high)
                val lowText = fmtPrice(activeCandle.low)
                val closeText = fmtPrice(activeCandle.close)
                val maxValChars = maxOf(openText.length, highText.length, lowText.length, closeText.length)
                val closeAccent = if (activeCandle.close >= activeCandle.open) tpColors.greenText else tpColors.redText

                Spacer(Modifier.height(if (fillMaxHeight) 4.dp else 6.dp))
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(tpColors.subtleSurface)
                        .padding(horizontal = 10.dp, vertical = if (fillMaxHeight) 5.dp else 7.dp)
                        .testTag("chart_ohlc_readout_bar")
                ) {
                    val useSingleRow = maxWidth >= 460.dp && maxValChars <= 8
                    if (useSingleRow) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OhlcTag(
                                label = if (isId) "Buka" else "O",
                                value = openText,
                                modifier = Modifier.weight(1f)
                            )
                            OhlcTag(
                                label = if (isId) "Tinggi" else "H",
                                value = highText,
                                labelColor = tpColors.greenText,
                                modifier = Modifier.weight(1f)
                            )
                            OhlcTag(
                                label = if (isId) "Rendah" else "L",
                                value = lowText,
                                labelColor = tpColors.redText,
                                modifier = Modifier.weight(1f)
                            )
                            OhlcTag(
                                label = if (isId) "Tutup" else "C",
                                value = closeText,
                                valueColor = closeAccent,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    } else {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OhlcTag(
                                    label = "O",
                                    value = openText,
                                    modifier = Modifier.weight(1f)
                                )
                                OhlcTag(
                                    label = "H",
                                    value = highText,
                                    labelColor = tpColors.greenText,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OhlcTag(
                                    label = "L",
                                    value = lowText,
                                    labelColor = tpColors.redText,
                                    modifier = Modifier.weight(1f)
                                )
                                OhlcTag(
                                    label = "C",
                                    value = closeText,
                                    valueColor = closeAccent,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(if (fillMaxHeight) 6.dp else 10.dp))

            // Native Chart Canvas (Interactive Historical Candlestick or Smooth Area/Line)
            if (chartStyle == NativeChartStyle.CANDLE) {
                InteractiveCandlestickChart(
                    candles = historicalCandles,
                    modifier = if (fillMaxHeight) {
                        Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    } else {
                        Modifier.fillMaxWidth()
                    },
                    state = interactiveCandleState,
                    accentColor = accentColor,
                    bullColor = vividBullColor,
                    bearColor = vividBearColor,
                    language = language,
                    formatPrice = ::fmtPrice,
                    isLoading = isLoading,
                    chartHeight = 232.dp,
                    fillMaxHeight = fillMaxHeight,
                    showToolbar = true,
                    showInternalOhlcHud = false,
                    liveTick = liveTick,
                    isLiveStreamActive = isLiveSessionStreaming,
                    onInspectedCandleChange = { inspectedCandleFromInteractive = it },
                    chartDrawings = chartDrawings,
                    onSaveChartDrawing = onSaveChartDrawing,
                    onClearChartDrawings = onClearChartDrawings
                )
            } else {
                Box(
                    modifier = (if (fillMaxHeight) {
                        Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    } else {
                        Modifier
                            .fillMaxWidth()
                            .height(224.dp)
                    })
                        .clip(RoundedCornerShape(ConcentricTokens.TileRadius))
                        .background(
                            if (tpColors.isDark) com.example.ui.theme.ProChartContainerBg
                            else Color(0xFFEAF7FF)
                        )
                        .border(
                            width = 1.dp,
                            color = if (tpColors.isDark) com.example.ui.theme.ProChartBorder else Color(0xFF8CD9FF),
                            shape = RoundedCornerShape(ConcentricTokens.TileRadius)
                        )
                ) {
                    if (isLoading && visibleCandles.isEmpty()) {
                        AppleChartSkeletonBox(
                            modifier = Modifier.fillMaxSize(),
                            cornerRadius = ConcentricTokens.TileRadius
                        )
                    } else if (visibleCandles.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = if (language == AppLanguage.ID) "Data grafik tidak tersedia" else "Chart data unavailable",
                                style = MaterialTheme.typography.bodySmall.copy(color = tpColors.textMuted)
                            )
                        }
                    } else {
                        val gridColor = if (tpColors.isDark) com.example.ui.theme.ProChartGrid else Color(0xFFC4E7FF)
                        val crosshairColor = tpColors.blueAccent.copy(alpha = 0.85f)
                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 10.dp, vertical = 14.dp)
                                .pointerInput(visibleCandles) {
                                    detectTapGestures { offset ->
                                        errorBoundary.guardUnit(
                                            moduleKey = chartModuleKey,
                                            operationTag = "NativeLineChart.tap",
                                            contextSymbol = asset.symbol,
                                            timeframe = selectedTimeframe.label,
                                            language = language
                                        ) {
                                            if (visibleCandles.isEmpty()) return@guardUnit
                                            val idx = ((offset.x / size.width.coerceAtLeast(1)) * visibleCandles.size)
                                                .toInt()
                                                .coerceIn(0, visibleCandles.lastIndex)
                                            haptics.selectionTick()
                                            inspectedIndex = if (inspectedIndex == idx) null else idx
                                        }
                                    }
                                }
                                .pointerInput(visibleCandles) {
                                    detectHorizontalDragGestures(
                                        onDragStart = { haptics.selectionTick() },
                                        onDragEnd = { inspectedIndex = null },
                                        onDragCancel = { inspectedIndex = null }
                                    ) { change, _ ->
                                        errorBoundary.guardUnit(
                                            moduleKey = chartModuleKey,
                                            operationTag = "NativeLineChart.drag",
                                            contextSymbol = asset.symbol,
                                            timeframe = selectedTimeframe.label,
                                            language = language
                                        ) {
                                            if (visibleCandles.isEmpty()) return@guardUnit
                                            val idx = ((change.position.x / size.width.coerceAtLeast(1)) * visibleCandles.size)
                                                .toInt()
                                                .coerceIn(0, visibleCandles.lastIndex)
                                            if (idx != inspectedIndex) {
                                                haptics.selectionTick()
                                                inspectedIndex = idx
                                            }
                                        }
                                    }
                                }
                        ) {
                            errorBoundary.guardUnit(
                                moduleKey = chartModuleKey,
                                operationTag = "NativeLineChart.drawCanvas",
                                contextSymbol = asset.symbol,
                                timeframe = selectedTimeframe.label,
                                language = language
                            ) {
                                val w = size.width
                                val h = size.height
                                if (w < 8f || h < 8f || visibleCandles.isEmpty() || !maxHigh.isFinite() || !minLow.isFinite()) return@guardUnit
                                val range = (maxHigh - minLow).takeIf { it.isFinite() && it > 0.0 }
                                    ?: (maxHigh * 0.02).takeIf { it.isFinite() && it > 0.0 }
                                    ?: 1e-6

                                fun yFor(price: Double): Float {
                                    val norm = ((price - minLow) / range).toFloat()
                                    return if (!norm.isFinite()) h * 0.5f else h - norm.coerceIn(0f, 1f) * h
                                }

                                val dashedGray = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)

                                drawLine(
                                    color = gridColor,
                                    start = Offset(0f, 0f),
                                    end = Offset(w, 0f),
                                    strokeWidth = 1.dp.toPx(),
                                    pathEffect = dashedGray
                                )
                                drawLine(
                                    color = gridColor,
                                    start = Offset(0f, h),
                                    end = Offset(w, h),
                                    strokeWidth = 1.dp.toPx(),
                                    pathEffect = dashedGray
                                )

                                val latestClose = visibleCandles.last().close
                                val liveY = yFor(latestClose)
                                drawLine(
                                    color = accentColor.copy(alpha = 0.65f),
                                    start = Offset(0f, liveY),
                                    end = Offset(w, liveY),
                                    strokeWidth = 1.1.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                                )

                                val count = visibleCandles.size
                                val linePath = Path()
                                val areaPath = Path()
                                visibleCandles.forEachIndexed { idx, c ->
                                    val cx = if (count <= 1) w / 2f else (idx.toFloat() / (count - 1)) * w
                                    val cy = yFor(c.close)
                                    if (idx == 0) {
                                        linePath.moveTo(cx, cy)
                                        areaPath.moveTo(cx, h)
                                        areaPath.lineTo(cx, cy)
                                    } else {
                                        linePath.lineTo(cx, cy)
                                        areaPath.lineTo(cx, cy)
                                    }
                                    if (idx == count - 1) {
                                        areaPath.lineTo(cx, h)
                                        areaPath.close()
                                    }
                                }
                                drawPath(
                                    path = areaPath,
                                    brush = Brush.verticalGradient(
                                        colors = listOf(accentColor.copy(alpha = 0.34f), accentColor.copy(alpha = 0.04f), Color.Transparent),
                                        startY = 0f,
                                        endY = h
                                    )
                                )
                                drawPath(
                                    path = linePath,
                                    color = accentColor,
                                    style = Stroke(
                                        width = 2.4.dp.toPx(),
                                        cap = StrokeCap.Round,
                                        join = StrokeJoin.Round
                                    )
                                )
                                inspectedIndex?.let { idx ->
                                    val c = visibleCandles.getOrNull(idx) ?: return@let
                                    val cx = if (count <= 1) w / 2f else (idx.toFloat() / (count - 1)) * w
                                    val cy = yFor(c.close)
                                    drawLine(
                                        color = crosshairColor,
                                        start = Offset(cx, 0f),
                                        end = Offset(cx, h),
                                        strokeWidth = 1.dp.toPx(),
                                        pathEffect = dashedGray
                                    )
                                    drawCircle(color = Color.White, radius = 5.5.dp.toPx(), center = Offset(cx, cy))
                                    drawCircle(color = accentColor, radius = 3.5.dp.toPx(), center = Offset(cx, cy))
                                }
                            }
                        }

                        // Max Badge (Top Left)
                        val lineBadgeBg = if (tpColors.isDark) tpColors.subtleSurface else Color.White.copy(alpha = 0.94f)
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(start = 8.dp, top = 6.dp)
                                .clip(CircleShape)
                                .background(lineBadgeBg)
                                .border(0.8.dp, tpColors.cardBorder, CircleShape)
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = "Max ${fmtPrice(maxHigh)}",
                                style = TabularMonoTextStyle.copy(
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = tpColors.greenText
                                ),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        // Min Badge (Bottom Left)
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(start = 8.dp, bottom = 6.dp)
                                .clip(CircleShape)
                                .background(lineBadgeBg)
                                .border(0.8.dp, tpColors.cardBorder, CircleShape)
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = "Min ${fmtPrice(minLow)}",
                                style = TabularMonoTextStyle.copy(
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = tpColors.redText
                                ),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Bottom Time Axis Labels (LINE mode) or Gesture Hint (CANDLE mode) + Compact Inline Expand-to-TradingView Icon
            Spacer(Modifier.height(if (fillMaxHeight) 6.dp else 8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    if (chartStyle == NativeChartStyle.CANDLE) {
                        Text(
                            text = if (isId) {
                                "Cubit zoom • Geser riwayat • Ketuk bar untuk OHLC"
                            } else {
                                "Pinch to zoom • Drag history • Tap bar for OHLC"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                color = tpColors.textSubtle
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else if (visibleCandles.size >= 3) {
                        Text(
                            visibleCandles.first().label,
                            style = TabularMonoTextStyle.copy(fontSize = 10.sp, color = tpColors.textSubtle),
                            maxLines = 1,
                            softWrap = false
                        )
                        Text(
                            visibleCandles[visibleCandles.size / 2].label,
                            style = TabularMonoTextStyle.copy(fontSize = 10.sp, color = tpColors.textSubtle),
                            maxLines = 1,
                            softWrap = false
                        )
                        Text(
                            visibleCandles.last().label,
                            style = TabularMonoTextStyle.copy(fontSize = 10.sp, color = tpColors.textSubtle),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                // Compact rounded-square Liquid Glass TradingView expand button
                LiquidGlassChromeSurface(
                    modifier = Modifier
                        .size(38.dp)
                        .testTag("expand_tradingview_button"),
                    shape = RoundedCornerShape(12.dp),
                    cornerRadius = 12.dp,
                    elevation = 6.dp,
                    tintColor = tpColors.blueAccent,
                    onClick = {
                        haptics.tap()
                        onExpandTradingView()
                    }
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.OpenInFull,
                            contentDescription = if (language == AppLanguage.ID) {
                                "Buka grafik TradingView Live"
                            } else {
                                "Expand TradingView Live Chart"
                            },
                            tint = tpColors.blueAccent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(if (fillMaxHeight) 7.dp else 10.dp))

            // Single-Row Liquid Glass Control Bar: Sliding Liquid Glass Timeframes + Liquid Glass Candlestick/Line Pill Toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LiquidGlassTimeframeBar(
                    selectedTimeframe = selectedTimeframe,
                    onSelectTimeframe = { tf ->
                        errorBoundary.guardUnit(
                            moduleKey = chartModuleKey,
                            operationTag = "NativeChart.selectTimeframe(${tf.label})",
                            contextSymbol = asset.symbol,
                            timeframe = tf.label,
                            language = language
                        ) {
                            inspectedIndex = null
                            inspectedCandleFromInteractive = null
                            onSelectTimeframe(tf)
                        }
                    },
                    modifier = Modifier.weight(1f)
                )

                // Liquid Glass 2-icon segmented pill toggle (Candlestick vs Line)
                Row(
                    modifier = Modifier
                        .height(40.dp)
                        .clip(CircleShape)
                        .background(
                            if (tpColors.isDark) Color(0xFF102A46)
                            else Color(0xFFE2F5FF)
                        )
                        .border(
                            width = 0.9.dp,
                            color = tpColors.blueAccent.copy(alpha = if (tpColors.isDark) 0.45f else 0.35f),
                            shape = CircleShape
                        )
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val activePillBrush = if (tpColors.isDark) {
                        Brush.verticalGradient(
                            listOf(
                                Color(0xFF29A3FF),
                                Color(0xFF0A84FF)
                            )
                        )
                    } else {
                        Brush.verticalGradient(
                            listOf(
                                Color(0xFF29A3FF),
                                Color(0xFF007AFF)
                            )
                        )
                    }
                    // Candlestick mode icon
                    Box(
                        modifier = Modifier
                            .testTag("chart_style_candle")
                            .clip(CircleShape)
                            .then(
                                if (chartStyle == NativeChartStyle.CANDLE) {
                                    Modifier
                                        .background(activePillBrush)
                                        .border(
                                            0.9.dp,
                                            Color.White.copy(alpha = 0.65f),
                                            CircleShape
                                        )
                                } else Modifier
                            )
                            .clickable {
                                errorBoundary.guardUnit(
                                    moduleKey = chartModuleKey,
                                    operationTag = "NativeChart.switchStyle(CANDLE)",
                                    contextSymbol = asset.symbol,
                                    timeframe = selectedTimeframe.label,
                                    language = language
                                ) {
                                    if (chartStyle != NativeChartStyle.CANDLE) {
                                        haptics.selectionTick()
                                        localChartStyle = NativeChartStyle.CANDLE
                                        onToggleChartStyle?.invoke(true)
                                    }
                                }
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        MiniCandlestickGlyph(
                            isSelected = chartStyle == NativeChartStyle.CANDLE,
                            mutedColor = tpColors.textPrimary.copy(alpha = 0.78f)
                        )
                    }
                    // Line mode icon
                    Box(
                        modifier = Modifier
                            .testTag("chart_style_line")
                            .clip(CircleShape)
                            .then(
                                if (chartStyle == NativeChartStyle.LINE) {
                                    Modifier
                                        .background(activePillBrush)
                                        .border(
                                            0.9.dp,
                                            Color.White.copy(alpha = 0.65f),
                                            CircleShape
                                        )
                                } else Modifier
                            )
                            .clickable {
                                errorBoundary.guardUnit(
                                    moduleKey = chartModuleKey,
                                    operationTag = "NativeChart.switchStyle(LINE)",
                                    contextSymbol = asset.symbol,
                                    timeframe = selectedTimeframe.label,
                                    language = language
                                ) {
                                    if (chartStyle != NativeChartStyle.LINE) {
                                        haptics.selectionTick()
                                        localChartStyle = NativeChartStyle.LINE
                                        onToggleChartStyle?.invoke(false)
                                    }
                                }
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        MiniLineChartGlyph(
                            color = if (chartStyle == NativeChartStyle.LINE) Color.White else tpColors.textPrimary.copy(alpha = 0.80f)
                        )
                    }
                }
            }
        }
    }

    if (showMarketStatusSheet) {
        TradingViewMarketStatusSheet(
            asset = asset,
            status = sessionStatus,
            language = language,
            onRefreshSchedule = onRefreshSchedule,
            onDismiss = { showMarketStatusSheet = false }
        )
    }
}

@Composable
private fun MiniCandlestickGlyph(
    isSelected: Boolean,
    mutedColor: Color
) {
    Canvas(modifier = Modifier.size(width = 20.dp, height = 18.dp)) {
        val red = if (isSelected) Color(0xFFFFB4B0) else mutedColor
        val green = if (isSelected) Color(0xFF8CFFBE) else mutedColor
        val stroke = 1.5.dp.toPx()

        // Left candle (bearish)
        val x1 = size.width * 0.28f
        drawLine(red, Offset(x1, size.height * 0.14f), Offset(x1, size.height * 0.86f), strokeWidth = stroke, cap = StrokeCap.Round)
        drawRoundRect(
            color = red,
            topLeft = Offset(x1 - 2.6.dp.toPx(), size.height * 0.30f),
            size = Size(5.2.dp.toPx(), size.height * 0.38f),
            cornerRadius = CornerRadius(1.2.dp.toPx(), 1.2.dp.toPx())
        )

        // Right candle (bullish)
        val x2 = size.width * 0.72f
        drawLine(green, Offset(x2, size.height * 0.08f), Offset(x2, size.height * 0.92f), strokeWidth = stroke, cap = StrokeCap.Round)
        drawRoundRect(
            color = green,
            topLeft = Offset(x2 - 2.6.dp.toPx(), size.height * 0.22f),
            size = Size(5.2.dp.toPx(), size.height * 0.50f),
            cornerRadius = CornerRadius(1.2.dp.toPx(), 1.2.dp.toPx())
        )
    }
}

@Composable
private fun MiniLineChartGlyph(color: Color) {
    Canvas(modifier = Modifier.size(width = 20.dp, height = 18.dp)) {
        val path = Path().apply {
            moveTo(size.width * 0.08f, size.height * 0.76f)
            lineTo(size.width * 0.36f, size.height * 0.42f)
            lineTo(size.width * 0.62f, size.height * 0.64f)
            lineTo(size.width * 0.92f, size.height * 0.22f)
        }
        drawPath(
            path = path,
            color = color,
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

@Composable
private fun OhlcTag(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    labelColor: Color? = null,
    valueColor: Color? = null
) {
    val tpColors = TradePulseTheme.colors
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = TabularMonoTextStyle.copy(
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                color = labelColor ?: tpColors.textMuted
            ),
            maxLines = 1,
            softWrap = false
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = value,
            style = TabularMonoTextStyle.copy(
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = valueColor ?: tpColors.textPrimary
            ),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f)
        )
    }
}
