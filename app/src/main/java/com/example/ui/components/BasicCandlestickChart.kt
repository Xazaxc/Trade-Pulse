package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.CandlestickChart
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.domain.Candle
import com.example.ui.theme.ConcentricTokens
import com.example.ui.theme.ProChartAxisText
import com.example.ui.theme.ProChartBorder
import com.example.ui.theme.ProChartContainerBg
import com.example.ui.theme.TabularMonoTextStyle
import com.example.ui.theme.TradePulseTheme
import com.example.util.AppLanguage
import com.example.util.PriceFormatter
import com.example.viewmodel.CandlestickChartData
import com.example.viewmodel.CandlestickChartUiState
import com.example.viewmodel.CandlestickChartViewModel
import com.example.viewmodel.TransformedCandle
import java.util.Locale

/**
 * ViewModel-connected historical candlestick chart card.
 *
 * Delegates all OHLC sanitization, Y-axis scaling, tick generation, and normalized coordinate
 * transformation to [CandlestickChartViewModel], while rendering purely via Compose [Canvas].
 */
@Composable
fun HistoricalCandlestickChartCard(
    candles: List<Candle>,
    symbol: String,
    timeframeLabel: String,
    isLoading: Boolean,
    formatPrice: (Double) -> String,
    language: AppLanguage,
    modifier: Modifier = Modifier,
    chartHeight: Dp = 220.dp,
    livePrice: Double? = null,
    viewModel: CandlestickChartViewModel = viewModel(key = "basic_candlestick_$symbol")
) {
    LaunchedEffect(candles, symbol, timeframeLabel, isLoading) {
        if (isLoading && candles.isEmpty()) {
            viewModel.setLoading()
        } else {
            viewModel.submitHistoricalPrices(
                candles = candles,
                symbol = symbol,
                timeframeLabel = timeframeLabel
            )
        }
    }

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    BasicCandlestickChart(
        uiState = uiState,
        formatPrice = formatPrice,
        language = language,
        onSelectCandle = { index -> viewModel.selectCandle(index) },
        onSelectWindowBars = { bars -> viewModel.setVisibleWindow(bars) },
        chartHeight = chartHeight,
        livePrice = livePrice,
        modifier = modifier
    )
}

/**
 * Stateless, basic Canvas-based candlestick chart component consuming pre-transformed
 * [CandlestickChartUiState] from [CandlestickChartViewModel].
 */
@Composable
fun BasicCandlestickChart(
    uiState: CandlestickChartUiState,
    modifier: Modifier = Modifier,
    formatPrice: (Double) -> String = ::formatDefaultCandlePrice,
    language: AppLanguage = AppLanguage.EN,
    onSelectCandle: (Int?) -> Unit = {},
    onSelectWindowBars: ((Int) -> Unit)? = null,
    chartHeight: Dp = 220.dp,
    livePrice: Double? = null
) {
    val tpColors = TradePulseTheme.colors
    val isId = language == AppLanguage.ID
    val titleText = if (isId) {
        stringResource(R.string.basic_candlestick_title_id)
    } else {
        stringResource(R.string.basic_candlestick_title)
    }
    val subtitleText = if (isId) {
        stringResource(R.string.basic_candlestick_subtitle_id)
    } else {
        stringResource(R.string.basic_candlestick_subtitle)
    }

    AppleInsetGroupedCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("basic_candlestick_chart_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (uiState) {
                is CandlestickChartUiState.Loading -> {
                    BasicCandlestickHeader(
                        title = titleText,
                        subtitle = subtitleText,
                        symbol = "",
                        timeframeLabel = "",
                        periodChangePercent = null,
                        barCount = null
                    )
                    AppleChartSkeletonBox(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(chartHeight)
                            .testTag("basic_candlestick_loading"),
                        cornerRadius = ConcentricTokens.TileRadius
                    )
                }

                is CandlestickChartUiState.Empty -> {
                    BasicCandlestickHeader(
                        title = titleText,
                        subtitle = subtitleText,
                        symbol = "",
                        timeframeLabel = "",
                        periodChangePercent = null,
                        barCount = null
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(chartHeight)
                            .clip(RoundedCornerShape(ConcentricTokens.TileRadius))
                            .background(tpColors.subtleSurface)
                            .testTag("basic_candlestick_empty"),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(20.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CandlestickChart,
                                contentDescription = null,
                                tint = tpColors.textMuted,
                                modifier = Modifier.size(28.dp)
                            )
                            Text(
                                text = if (isId) {
                                    stringResource(R.string.basic_candlestick_empty_state_id)
                                } else {
                                    stringResource(R.string.basic_candlestick_empty_state)
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = tpColors.textMuted
                            )
                        }
                    }
                }

                is CandlestickChartUiState.Error -> {
                    BasicCandlestickHeader(
                        title = titleText,
                        subtitle = subtitleText,
                        symbol = "",
                        timeframeLabel = "",
                        periodChangePercent = null,
                        barCount = null
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(chartHeight)
                            .clip(RoundedCornerShape(ConcentricTokens.TileRadius))
                            .background(tpColors.redSoft)
                            .padding(16.dp)
                            .testTag("basic_candlestick_error"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = uiState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = tpColors.redText
                        )
                    }
                }

                is CandlestickChartUiState.Ready -> {
                    val chartData = uiState.chartData
                    BasicCandlestickHeader(
                        title = titleText,
                        subtitle = subtitleText,
                        symbol = chartData.symbol,
                        timeframeLabel = chartData.timeframeLabel,
                        periodChangePercent = chartData.periodChangePercent,
                        barCount = chartData.candles.size
                    )

                    if (onSelectWindowBars != null && chartData.totalRawBars > CandlestickChartViewModel.WINDOW_COMPACT) {
                        BasicCandlestickWindowSelector(
                            activeWindowBars = chartData.activeWindowBars,
                            isId = isId,
                            onSelectWindowBars = onSelectWindowBars
                        )
                    }

                    chartData.activeDisplayCandle?.let { activeCandle ->
                        BasicCandlestickOhlcStrip(
                            candle = activeCandle,
                            formatPrice = formatPrice
                        )
                    }

                    BasicCandlestickCanvas(
                        chartData = chartData,
                        formatPrice = formatPrice,
                        onSelectCandle = onSelectCandle,
                        livePrice = livePrice,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(chartHeight)
                    )
                }
            }
        }
    }
}

@Composable
private fun BasicCandlestickHeader(
    title: String,
    subtitle: String,
    symbol: String,
    timeframeLabel: String,
    periodChangePercent: Double?,
    barCount: Int?
) {
    val tpColors = TradePulseTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(tpColors.blueSoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.CandlestickChart,
                    contentDescription = null,
                    tint = tpColors.blueAccent,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = tpColors.textPrimary
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val metaText = buildString {
                    append(subtitle)
                    if (symbol.isNotBlank()) append(" · $symbol")
                    if (timeframeLabel.isNotBlank()) append(" ($timeframeLabel)")
                    if (barCount != null) append(" · $barCount")
                }
                Text(
                    text = metaText,
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = tpColors.textMuted,
                        fontSize = 11.5.sp
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (periodChangePercent != null && periodChangePercent.isFinite()) {
            val isPositive = periodChangePercent >= 0.0
            val pillBg = if (isPositive) tpColors.greenSoft else tpColors.redSoft
            val pillFg = if (isPositive) tpColors.greenText else tpColors.redText
            Spacer(Modifier.width(8.dp))
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(ConcentricTokens.BadgeRadius))
                    .background(pillBg)
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Icon(
                    imageVector = if (isPositive) {
                        Icons.AutoMirrored.Rounded.TrendingUp
                    } else {
                        Icons.AutoMirrored.Rounded.TrendingDown
                    },
                    contentDescription = null,
                    tint = pillFg,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = PriceFormatter.formatPercent(periodChangePercent),
                    style = TabularMonoTextStyle.copy(
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = pillFg
                    ),
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun BasicCandlestickWindowSelector(
    activeWindowBars: Int,
    isId: Boolean,
    onSelectWindowBars: (Int) -> Unit
) {
    val tpColors = TradePulseTheme.colors
    val allLabel = if (isId) {
        stringResource(R.string.basic_candlestick_window_all_id)
    } else {
        stringResource(R.string.basic_candlestick_window_all)
    }
    val options = listOf(
        Triple(CandlestickChartViewModel.WINDOW_COMPACT, "30", "basic_candlestick_window_30"),
        Triple(CandlestickChartViewModel.WINDOW_STANDARD, "60", "basic_candlestick_window_60"),
        Triple(CandlestickChartViewModel.WINDOW_ALL, allLabel, "basic_candlestick_window_all")
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        options.forEach { (bars, label, tag) ->
            val selected = activeWindowBars == bars
            Surface(
                shape = CircleShape,
                color = if (selected) tpColors.blueAccent else tpColors.subtleSurface,
                border = if (selected) null else BorderStroke(0.75.dp, tpColors.cardBorder),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(CircleShape)
                    .clickable(role = Role.RadioButton) { onSelectWindowBars(bars) }
                    .testTag(tag)
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            color = if (selected) MaterialTheme.colorScheme.onPrimary else tpColors.textSecondary
                        ),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun BasicCandlestickOhlcStrip(
    candle: TransformedCandle,
    formatPrice: (Double) -> String
) {
    val tpColors = TradePulseTheme.colors
    val closeColor = if (candle.isBullish) tpColors.greenText else tpColors.redText

    val badgeBg = if (candle.isBullish) tpColors.greenSoft else tpColors.redSoft
    val deltaPct = if (candle.open > 0.0) ((candle.close - candle.open) / candle.open) * 100.0 else 0.0
    val deltaPrefix = if (deltaPct >= 0.0) "+" else ""

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ConcentricTokens.WellRadius))
            .background(tpColors.subtleSurface)
            .border(0.75.dp, tpColors.cardBorder, RoundedCornerShape(ConcentricTokens.WellRadius))
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag("basic_candlestick_ohlc_strip"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = candle.label,
                style = TabularMonoTextStyle.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = tpColors.textSecondary
                ),
                maxLines = 1
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(badgeBg)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = String.format(java.util.Locale.US, "%s%.2f%%", deltaPrefix, deltaPct),
                    style = TabularMonoTextStyle.copy(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = closeColor
                    ),
                    maxLines = 1
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            OhlcInlineMetric(
                label = stringResource(R.string.basic_candlestick_open_short),
                value = formatPrice(candle.open),
                labelColor = tpColors.textMuted,
                valueColor = tpColors.textPrimary
            )
            OhlcInlineMetric(
                label = stringResource(R.string.basic_candlestick_high_short),
                value = formatPrice(candle.high),
                labelColor = tpColors.greenText,
                valueColor = tpColors.textPrimary
            )
            OhlcInlineMetric(
                label = stringResource(R.string.basic_candlestick_low_short),
                value = formatPrice(candle.low),
                labelColor = tpColors.redText,
                valueColor = tpColors.textPrimary
            )
            OhlcInlineMetric(
                label = stringResource(R.string.basic_candlestick_close_short),
                value = formatPrice(candle.close),
                labelColor = closeColor,
                valueColor = closeColor
            )
        }
    }
}

@Composable
private fun OhlcInlineMetric(
    label: String,
    value: String,
    labelColor: Color,
    valueColor: Color
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = label,
            style = TabularMonoTextStyle.copy(
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = labelColor
            )
        )
        Text(
            text = value,
            style = TabularMonoTextStyle.copy(
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = valueColor
            ),
            maxLines = 1
        )
    }
}

/**
 * Pure Jetpack Compose [Canvas] renderer that plots [CandlestickChartData] directly using
 * pre-normalized coordinates computed by [CandlestickChartViewModel].
 */
@Composable
fun BasicCandlestickCanvas(
    chartData: CandlestickChartData,
    formatPrice: (Double) -> String,
    onSelectCandle: (Int?) -> Unit,
    modifier: Modifier = Modifier,
    livePrice: Double? = null
) {
    val tpColors = TradePulseTheme.colors
    val textMeasurer = rememberTextMeasurer()
    val canvasCd = stringResource(R.string.basic_candlestick_canvas_cd)

    val gridDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f) }
    val liveLineDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(4f, 4f), 0f) }
    val crosshairDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(5f, 5f), 0f) }
    val axisColor = if (tpColors.isDark) ProChartAxisText else tpColors.textMuted
    val axisTextStyle = remember(axisColor) {
        TextStyle(
            color = axisColor,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Medium,
            fontFamily = FontFamily.Monospace
        )
    }

    val bullishColor = tpColors.greenAccent
    val bearishColor = tpColors.redAccent
    val gridColor = tpColors.chartGrid
    val crosshairColor = tpColors.blueAccent
    val surfaceColor = if (tpColors.isDark) ProChartContainerBg else tpColors.subtleSurface
    val borderColor = if (tpColors.isDark) ProChartBorder else tpColors.cardBorder

    val rightAxisWidth = 64.dp
    val bottomAxisHeight = 22.dp
    val topPadding = 10.dp
    val leftPadding = 8.dp

    Canvas(
        modifier = modifier
            .clip(RoundedCornerShape(ConcentricTokens.TileRadius))
            .background(surfaceColor)
            .border(0.75.dp, borderColor, RoundedCornerShape(ConcentricTokens.TileRadius))
            .semantics { contentDescription = canvasCd }
            .testTag("basic_candlestick_chart_canvas")
            .pointerInput(chartData.candles.size, chartData.selectedIndex) {
                val leftPadPx = leftPadding.toPx()
                val rightAxisPx = rightAxisWidth.toPx().coerceAtMost(size.width * 0.34f)
                val plotWidth = (size.width - leftPadPx - rightAxisPx).coerceAtLeast(1f)

                fun resolveIndex(xPx: Float): Int? {
                    val count = chartData.candles.size
                    if (count <= 0) return null
                    val fraction = ((xPx - leftPadPx) / plotWidth).coerceIn(0f, 0.9999f)
                    return (fraction * count).toInt().coerceIn(0, count - 1)
                }

                detectTapGestures { offset ->
                    val tapped = resolveIndex(offset.x)
                    if (tapped == chartData.selectedIndex) {
                        onSelectCandle(null)
                    } else {
                        onSelectCandle(tapped)
                    }
                }
            }
            .pointerInput(chartData.candles.size) {
                val leftPadPx = leftPadding.toPx()
                val rightAxisPx = rightAxisWidth.toPx().coerceAtMost(size.width * 0.34f)
                val plotWidth = (size.width - leftPadPx - rightAxisPx).coerceAtLeast(1f)

                fun resolveIndex(xPx: Float): Int? {
                    val count = chartData.candles.size
                    if (count <= 0) return null
                    val fraction = ((xPx - leftPadPx) / plotWidth).coerceIn(0f, 0.9999f)
                    return (fraction * count).toInt().coerceIn(0, count - 1)
                }

                detectHorizontalDragGestures(
                    onHorizontalDrag = { change, _ ->
                        onSelectCandle(resolveIndex(change.position.x))
                    }
                )
            }
    ) {
        val canvasWidth = size.width
        val canvasHeight = size.height
        if (canvasWidth < 16f || canvasHeight < 16f || chartData.candles.isEmpty()) return@Canvas

        val leftPadPx = leftPadding.toPx()
        val topPadPx = topPadding.toPx()
        val rightAxisPx = rightAxisWidth.toPx().coerceAtMost(canvasWidth * 0.34f)
        val bottomAxisPx = bottomAxisHeight.toPx().coerceAtMost(canvasHeight * 0.25f)

        val plotLeft = leftPadPx
        val plotTop = topPadPx
        val plotRight = (canvasWidth - rightAxisPx).coerceAtLeast(plotLeft + 1f)
        val plotBottom = (canvasHeight - bottomAxisPx).coerceAtLeast(plotTop + 1f)
        val plotWidth = plotRight - plotLeft
        val plotHeight = plotBottom - plotTop

        // Precompute live price pill vertical geometry so Y-axis price ticks never collide with it
        val latestBar = chartData.candles.last()
        val effectiveLive = livePrice?.takeIf { it.isFinite() && it > 0.0 } ?: latestBar.close
        val paddedSpan = (chartData.paddedMaxPrice - chartData.paddedMinPrice).coerceAtLeast(1e-8)
        val liveYFraction = ((chartData.paddedMaxPrice - effectiveLive) / paddedSpan)
            .toFloat()
            .coerceIn(0f, 1f)
        val liveY = plotTop + liveYFraction * plotHeight
        val isLatestBullish = effectiveLive >= latestBar.open
        val liveBadgeColor = if (isLatestBullish) bullishColor else bearishColor
        val liveBadgeText = formatPrice(effectiveLive)
        val measuredBadge = textMeasurer.measure(
            text = liveBadgeText,
            style = axisTextStyle.copy(
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 9.sp
            ),
            maxLines = 1
        )
        val padH = 5.dp.toPx()
        val padV = 2.5.dp.toPx()
        val pillW = (measuredBadge.size.width + padH * 2f).coerceAtMost(rightAxisPx - 4.dp.toPx())
        val pillH = measuredBadge.size.height + padV * 2f
        val pillX = (plotRight + 3.dp.toPx()).coerceAtMost(canvasWidth - pillW - 1.dp.toPx())
        val pillY = (liveY - pillH * 0.5f).coerceIn(2f, (plotBottom - pillH).coerceAtLeast(2f))
        val pillGuardPx = 3.dp.toPx()

        // 1. Horizontal price gridlines & right Y-axis labels (skipping labels that overlap live pill)
        chartData.priceTicks.forEach { tick ->
            val y = plotTop + tick.yFraction * plotHeight
            drawLine(
                color = gridColor,
                start = Offset(plotLeft, y),
                end = Offset(plotRight, y),
                strokeWidth = 1.dp.toPx(),
                pathEffect = gridDashEffect
            )
            val measured = textMeasurer.measure(
                text = formatPrice(tick.price),
                style = axisTextStyle,
                maxLines = 1
            )
            val labelX = (plotRight + 6.dp.toPx()).coerceAtMost(canvasWidth - measured.size.width)
            val labelY = (y - measured.size.height * 0.5f)
                .coerceIn(2f, (plotBottom - measured.size.height).coerceAtLeast(2f))
            val labelBottom = labelY + measured.size.height
            val collidesWithPill = labelBottom >= (pillY - pillGuardPx) && labelY <= (pillY + pillH + pillGuardPx)
            if (!collidesWithPill) {
                drawText(
                    textLayoutResult = measured,
                    topLeft = Offset(labelX, labelY)
                )
            }
        }

        // 2. Candlesticks (wick + body) from ViewModel-normalized coordinates
        val count = chartData.candles.size
        val slotWidth = plotWidth / count.toFloat()
        val bodyWidth = (slotWidth * 0.64f).coerceIn(2.dp.toPx(), 16.dp.toPx())
        val wickStrokePx = (bodyWidth * 0.22f).coerceIn(1.dp.toPx(), 2.dp.toPx())
        val minBodyHeightPx = 1.5.dp.toPx()
        val bodyCornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx())

        chartData.candles.forEachIndexed { idx, candle ->
            val centerX = plotLeft + (idx + 0.5f) * slotWidth
            val highY = plotTop + candle.highYFraction * plotHeight
            val lowY = plotTop + candle.lowYFraction * plotHeight
            val rawBodyTopY = plotTop + candle.bodyTopYFraction * plotHeight
            val rawBodyBottomY = plotTop + candle.bodyBottomYFraction * plotHeight
            val bodyHeight = (rawBodyBottomY - rawBodyTopY).coerceAtLeast(minBodyHeightPx)
            val bodyTopY = if (rawBodyBottomY - rawBodyTopY < minBodyHeightPx) {
                (rawBodyTopY - minBodyHeightPx * 0.5f).coerceIn(plotTop, plotBottom - minBodyHeightPx)
            } else {
                rawBodyTopY
            }

            val candleColor = if (candle.isBullish) bullishColor else bearishColor

            // Highlight selected candle column + vertical crosshair guide
            if (idx == chartData.selectedIndex) {
                drawRect(
                    color = crosshairColor.copy(alpha = 0.10f),
                    topLeft = Offset(centerX - slotWidth * 0.5f, plotTop),
                    size = Size(slotWidth, plotHeight)
                )
                drawLine(
                    color = crosshairColor.copy(alpha = 0.70f),
                    start = Offset(centerX, plotTop),
                    end = Offset(centerX, plotBottom),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = crosshairDashEffect
                )
            }

            // High-Low Wick
            drawLine(
                color = candleColor,
                start = Offset(centerX, highY),
                end = Offset(centerX, lowY),
                strokeWidth = wickStrokePx,
                cap = StrokeCap.Round
            )

            // Open-Close Body
            drawRoundRect(
                color = candleColor,
                topLeft = Offset(centerX - bodyWidth * 0.5f, bodyTopY),
                size = Size(bodyWidth, bodyHeight),
                cornerRadius = bodyCornerRadius
            )
        }

        // 3. Subtle vertical time gridlines + bottom X-axis time/date labels (with 10dp anti-overlap guard)
        var lastDrawnRightPx = -10_000f
        val minTickGapPx = 10.dp.toPx()
        chartData.timeTicks.forEach { tick ->
            val tickX = plotLeft + tick.xFraction * plotWidth
            drawLine(
                color = gridColor.copy(alpha = 0.55f),
                start = Offset(tickX, plotTop),
                end = Offset(tickX, plotBottom),
                strokeWidth = 0.8.dp.toPx(),
                pathEffect = gridDashEffect
            )
            val measured = textMeasurer.measure(
                text = tick.label,
                style = axisTextStyle,
                maxLines = 1
            )
            val targetX = tickX - measured.size.width * 0.5f
            val clampedX = targetX.coerceIn(plotLeft, (plotRight - measured.size.width).coerceAtLeast(plotLeft))
            if (clampedX >= lastDrawnRightPx + minTickGapPx) {
                val labelY = plotBottom + (bottomAxisPx - measured.size.height) * 0.5f
                drawText(
                    textLayoutResult = measured,
                    topLeft = Offset(clampedX, labelY)
                )
                lastDrawnRightPx = clampedX + measured.size.width
            }
        }

        // 4. Live price horizontal ray & right Y-axis badge (TradingView style)
        drawLine(
            color = liveBadgeColor.copy(alpha = 0.82f),
            start = Offset(plotLeft, liveY),
            end = Offset(plotRight, liveY),
            strokeWidth = 1.dp.toPx(),
            pathEffect = liveLineDashEffect
        )
        drawRoundRect(
            color = liveBadgeColor,
            topLeft = Offset(pillX, pillY),
            size = Size(pillW, pillH),
            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
        )
        drawText(
            textLayoutResult = measuredBadge,
            topLeft = Offset(pillX + padH, pillY + padV)
        )
    }
}

private fun formatDefaultCandlePrice(price: Double): String {
    if (!price.isFinite()) return "--"
    return when {
        price >= 1_000.0 -> String.format(Locale.US, "%.0f", price)
        price >= 1.0 -> String.format(Locale.US, "%.2f", price)
        else -> String.format(Locale.US, "%.4f", price)
    }
}
