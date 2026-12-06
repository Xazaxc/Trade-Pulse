package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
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
import com.example.R
import com.example.domain.Candle
import com.example.ui.theme.AppleGreen
import com.example.ui.theme.ApplePurple
import com.example.ui.theme.AppleRed
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Self-contained OHLCV data point consumed by the reusable [CandlestickChart] composable.
 */
@Immutable
data class OhlcData(
    val timestampMillis: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Long = 0L,
    val label: String = ""
)

fun Candle.toOhlcData(): OhlcData = OhlcData(
    timestampMillis = timestampMillis,
    open = open,
    high = high,
    low = low,
    close = close,
    volume = volume,
    label = label
)

fun List<Candle>.toOhlcDataList(): List<OhlcData> = map { it.toOhlcData() }

/**
 * Styling tokens for [CandlestickChart], adapting cleanly to [MaterialTheme.colorScheme].
 */
@Immutable
data class CandlestickChartStyle(
    val bullishColor: Color,
    val bearishColor: Color,
    val gridColor: Color,
    val axisTextColor: Color,
    val crosshairColor: Color,
    val volumeBullishColor: Color,
    val volumeBearishColor: Color,
    val containerColor: Color,
    val borderColor: Color,
    val pricePillTextColor: Color,
    val primaryTextColor: Color = Color.Unspecified,
    val tooltipContainerColor: Color = Color.Unspecified,
    val rsiLineColor: Color = ApplePurple,
    val rsiOverboughtColor: Color = Color.Unspecified,
    val rsiOversoldColor: Color = Color.Unspecified,
    val rsiZoneFillColor: Color = Color.Unspecified,
    val rightAxisWidth: Dp = 62.dp,
    val bottomAxisHeight: Dp = 24.dp,
    val wickStrokeWidth: Dp = 1.5.dp,
    val bodyWidthFraction: Float = 0.66f,
    val candleCornerRadius: Dp = 1.5.dp
)

object CandlestickChartDefaults {
    @Composable
    fun style(
        bullishColor: Color = AppleGreen,
        bearishColor: Color = AppleRed,
        gridColor: Color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
        axisTextColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
        crosshairColor: Color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
        volumeBullishColor: Color = bullishColor.copy(alpha = 0.52f),
        volumeBearishColor: Color = bearishColor.copy(alpha = 0.52f),
        containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
        borderColor: Color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
        pricePillTextColor: Color = MaterialTheme.colorScheme.onPrimary,
        primaryTextColor: Color = MaterialTheme.colorScheme.onSurface,
        tooltipContainerColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.96f),
        rsiLineColor: Color = ApplePurple,
        rsiOverboughtColor: Color = bearishColor,
        rsiOversoldColor: Color = bullishColor,
        rsiZoneFillColor: Color = rsiLineColor.copy(alpha = 0.08f)
    ): CandlestickChartStyle = CandlestickChartStyle(
        bullishColor = bullishColor,
        bearishColor = bearishColor,
        gridColor = gridColor,
        axisTextColor = axisTextColor,
        crosshairColor = crosshairColor,
        volumeBullishColor = volumeBullishColor,
        volumeBearishColor = volumeBearishColor,
        containerColor = containerColor,
        borderColor = borderColor,
        pricePillTextColor = pricePillTextColor,
        primaryTextColor = primaryTextColor,
        tooltipContainerColor = tooltipContainerColor,
        rsiLineColor = rsiLineColor,
        rsiOverboughtColor = rsiOverboughtColor,
        rsiOversoldColor = rsiOversoldColor,
        rsiZoneFillColor = rsiZoneFillColor
    )
}

/**
 * Holds continuous scroll, focal pinch-to-zoom, and crosshair selection state for [CandlestickChart].
 *
 * - [visibleBars]: continuous number of candles visible across the plot width.
 * - [scrollOffsetBars]: continuous offset measured in bars from the rightmost (latest) candle.
 *   `0f` keeps the chart anchored to the latest bar; positive values scroll backward into history.
 */
@Stable
class CandlestickChartState(
    initialDataSize: Int = 0,
    initialVisibleBars: Float = DEFAULT_VISIBLE_BARS,
    val minVisibleBars: Float = MIN_VISIBLE_BARS,
    val maxVisibleBars: Float = MAX_VISIBLE_BARS
) {
    private val defaultVisible = initialVisibleBars.coerceIn(minVisibleBars, maxVisibleBars)

    var totalBars by mutableIntStateOf(initialDataSize.coerceAtLeast(0))
        private set

    var visibleBars by mutableFloatStateOf(defaultVisible)
        private set

    var scrollOffsetBars by mutableFloatStateOf(0f)
        private set

    var selectedIndex by mutableStateOf<Int?>(null)
        private set

    var crosshairPoint by mutableStateOf<CrosshairPoint?>(null)
        private set

    var isCrosshairMode by mutableStateOf(false)

    val isViewportModified: Boolean
        get() = scrollOffsetBars > 0.05f || abs(visibleBars - effectiveDefaultVisibleBars()) > 0.5f

    private fun effectiveMinBars(): Float =
        if (totalBars <= 0) minVisibleBars else min(minVisibleBars, totalBars.toFloat()).coerceAtLeast(1f)

    private fun effectiveMaxBars(): Float =
        if (totalBars <= 0) maxVisibleBars else max(effectiveMinBars(), min(maxVisibleBars, totalBars.toFloat()))

    private fun effectiveDefaultVisibleBars(): Float =
        if (totalBars <= 0) defaultVisible else defaultVisible.coerceIn(effectiveMinBars(), effectiveMaxBars())

    fun maxScrollOffset(): Float =
        if (totalBars <= 0) 0f else (totalBars.toFloat() - effectiveVisibleBars()).coerceAtLeast(0f)

    fun effectiveVisibleBars(): Float =
        if (totalBars <= 0) 0f else visibleBars.coerceIn(effectiveMinBars(), effectiveMaxBars())

    fun syncDataSize(newSize: Int) {
        val safeSize = newSize.coerceAtLeast(0)
        val prevSize = totalBars
        totalBars = safeSize
        if (safeSize == 0) {
            scrollOffsetBars = 0f
            selectedIndex = null
            crosshairPoint = null
            return
        }
        visibleBars = if (prevSize == 0) {
            effectiveDefaultVisibleBars()
        } else {
            visibleBars.coerceIn(effectiveMinBars(), effectiveMaxBars())
        }
        scrollOffsetBars = scrollOffsetBars.coerceIn(0f, maxScrollOffset())
        selectedIndex = selectedIndex?.takeIf { it in 0 until safeSize }
        crosshairPoint = crosshairPoint?.takeIf { it.barIndex in 0 until safeSize }
    }

    /**
     * Returns the continuous `[startBarFloat, endBarFloat]` range of bars currently visible.
     */
    fun visibleFloatWindow(): Pair<Float, Float> {
        if (totalBars <= 0) return 0f to 0f
        val count = effectiveVisibleBars()
        val endFloat = (totalBars.toFloat() - scrollOffsetBars.coerceIn(0f, maxScrollOffset()))
            .coerceIn(count, totalBars.toFloat())
        val startFloat = (endFloat - count).coerceAtLeast(0f)
        return startFloat to endFloat
    }

    fun visibleIndexRange(): IntRange {
        if (totalBars <= 0) return IntRange.EMPTY
        val (startF, endF) = visibleFloatWindow()
        val startIdx = floor(startF).toInt().coerceIn(0, totalBars - 1)
        val endIdx = (ceil(endF).toInt() - 1).coerceIn(startIdx, totalBars - 1)
        return startIdx..endIdx
    }

    /**
     * Scrolls horizontally based on finger drag delta in pixels (`+dragDeltaPx` moves right,
     * revealing older historical bars on the left).
     */
    fun scrollByPixels(dragDeltaPx: Float, plotWidthPx: Float) {
        if (totalBars <= 1 || !dragDeltaPx.isFinite() || !plotWidthPx.isFinite() || plotWidthPx <= 1f) return
        val barsDelta = (dragDeltaPx / plotWidthPx) * effectiveVisibleBars()
        scrollOffsetBars = (scrollOffsetBars + barsDelta).coerceIn(0f, maxScrollOffset())
    }

    /**
     * Zooms smoothly around [focusFraction] (`0f` = left edge, `1f` = right edge) so the candle
     * directly under the user's pinch centroid stays anchored in place.
     */
    fun zoomBy(zoomFactor: Float, focusFraction: Float = 0.5f) {
        if (totalBars <= 1 || !zoomFactor.isFinite() || zoomFactor <= 0f) return
        val clampedFocus = focusFraction.coerceIn(0f, 1f)
        val oldVisible = effectiveVisibleBars()
        val (oldStart, _) = visibleFloatWindow()
        val focusBar = oldStart + clampedFocus * oldVisible

        val newVisible = (oldVisible / zoomFactor).coerceIn(effectiveMinBars(), effectiveMaxBars())
        val newStart = focusBar - clampedFocus * newVisible
        val newEnd = newStart + newVisible
        val newOffset = (totalBars.toFloat() - newEnd).coerceIn(0f, (totalBars.toFloat() - newVisible).coerceAtLeast(0f))

        visibleBars = newVisible
        scrollOffsetBars = newOffset
    }

    fun selectBar(index: Int?) {
        selectedIndex = index?.takeIf { it in 0 until totalBars }
        if (selectedIndex == null) {
            crosshairPoint = null
        }
    }

    fun updateCrosshair(point: CrosshairPoint?) {
        val valid = point?.takeIf { it.barIndex in 0 until totalBars }
        crosshairPoint = valid
        selectedIndex = valid?.barIndex
    }

    fun clearCrosshair() {
        crosshairPoint = null
        selectedIndex = null
    }

    fun toggleBarSelection(index: Int?) {
        val valid = index?.takeIf { it in 0 until totalBars }
        selectedIndex = if (selectedIndex == valid) null else valid
        if (selectedIndex == null) {
            crosshairPoint = null
        }
    }

    fun resetViewport() {
        visibleBars = effectiveDefaultVisibleBars()
        scrollOffsetBars = 0f
        selectedIndex = null
        crosshairPoint = null
        isCrosshairMode = false
    }

    companion object {
        const val MIN_VISIBLE_BARS = 8f
        const val MAX_VISIBLE_BARS = 140f
        const val DEFAULT_VISIBLE_BARS = 36f
    }
}

@Composable
fun rememberCandlestickChartState(
    dataSize: Int = 0,
    initialVisibleBars: Float = CandlestickChartState.DEFAULT_VISIBLE_BARS,
    minVisibleBars: Float = CandlestickChartState.MIN_VISIBLE_BARS,
    maxVisibleBars: Float = CandlestickChartState.MAX_VISIBLE_BARS
): CandlestickChartState {
    val state = remember(minVisibleBars, maxVisibleBars) {
        CandlestickChartState(
            initialDataSize = dataSize,
            initialVisibleBars = initialVisibleBars,
            minVisibleBars = minVisibleBars,
            maxVisibleBars = maxVisibleBars
        )
    }
    remember(state, dataSize) {
        state.syncDataSize(dataSize)
    }
    return state
}

/**
 * Reusable, native Jetpack Compose [Canvas] financial candlestick chart accepting arbitrary [OhlcData].
 *
 * Features:
 * - Smooth sub-bar horizontal drag scrolling (yields vertical drags to parent scrollables).
 * - Focal-point two-finger pinch-to-zoom plus accessible 48dp zoom/reset toolbar controls.
 * - Tap or mouse-hover crosshair inspection with crisp OHLC HUD and right-axis price pill.
 * - Optional volume histogram, dashed Y-axis gridlines, dynamic X-axis timestamps, and strict
 *   NaN/Infinity/zero-range sanitization for zero-lag, crash-free rendering.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CandlestickChart(
    data: List<OhlcData>,
    modifier: Modifier = Modifier,
    state: CandlestickChartState = rememberCandlestickChartState(data.size),
    config: CandlestickChartConfig = CandlestickChartConfig(),
    onConfigChange: ((CandlestickChartConfig) -> Unit)? = null,
    style: CandlestickChartStyle? = null,
    chartHeight: Dp = config.chartHeight,
    volumeHeight: Dp = config.volumeHeight,
    showVolume: Boolean = config.showVolume,
    showRsi: Boolean = config.rsi.enabled,
    rsiPeriod: Int = config.rsi.safePeriod,
    rsiOverboughtThreshold: Float = config.rsi.safeOverbought,
    rsiOversoldThreshold: Float = config.rsi.safeOversold,
    rsiHeight: Dp = config.rsi.panelHeight,
    showControls: Boolean = config.showControls,
    showOhlcHeader: Boolean = config.showOhlcHeader,
    showCrosshairTooltip: Boolean = config.showCrosshairTooltip,
    priceFormatter: (Double) -> String = ::defaultFinancialPriceFormat,
    timeFormatter: (OhlcData) -> String = ::defaultFinancialTimeFormat,
    tooltipTimeFormatter: (OhlcData) -> String = ::defaultTooltipTimestampFormat,
    volumeFormatter: (Long) -> String = ::defaultFinancialVolumeFormat,
    onCandleSelected: ((OhlcData?) -> Unit)? = null,
    onCrosshairChange: ((CrosshairPoint?) -> Unit)? = null,
    isLive: Boolean = false
) {
    val errorBoundary = LocalRuntimeErrorBoundary.current
    val moduleKey = com.example.domain.LiveCrashAndStagedSelfHealEngine.MODULE_CANDLESTICK_CHART
    val textMeasurer = rememberTextMeasurer()

    var internalColorTheme by remember(config.colorTheme) { mutableStateOf(config.colorTheme) }
    var internalShowVolume by remember(showVolume) { mutableStateOf(showVolume) }
    var internalRsiConfig by remember(
        showRsi,
        rsiPeriod,
        rsiOverboughtThreshold,
        rsiOversoldThreshold,
        rsiHeight
    ) {
        mutableStateOf(
            CandlestickRsiConfig(
                enabled = showRsi,
                period = rsiPeriod,
                overboughtThreshold = rsiOverboughtThreshold,
                oversoldThreshold = rsiOversoldThreshold,
                panelHeight = rsiHeight
            )
        )
    }

    val activeColorTheme = if (onConfigChange != null) config.colorTheme else internalColorTheme
    val effectiveShowVolume = if (onConfigChange != null) config.showVolume else internalShowVolume
    val effectiveRsiConfig = if (onConfigChange != null) config.rsi else internalRsiConfig
    val effectiveShowRsi = effectiveRsiConfig.enabled
    val safeRsiPeriod = effectiveRsiConfig.safePeriod
    val safeRsiOversold = effectiveRsiConfig.safeOversold
    val safeRsiOverbought = effectiveRsiConfig.safeOverbought
    val effectiveRsiHeight = effectiveRsiConfig.panelHeight
    val hasLowerSubPanel = effectiveShowVolume || effectiveShowRsi

    fun updateVolumeEnabled(enabled: Boolean) {
        if (onConfigChange != null) {
            onConfigChange(config.copy(showVolume = enabled))
        } else {
            internalShowVolume = enabled
        }
    }

    fun updateRsiConfig(transform: (CandlestickRsiConfig) -> CandlestickRsiConfig) {
        if (onConfigChange != null) {
            onConfigChange(config.copy(rsi = transform(config.rsi)))
        } else {
            internalRsiConfig = transform(internalRsiConfig)
        }
    }

    val resolvedStyle = style ?: resolveCandlestickChartStyle(activeColorTheme)
    val effectiveStyle = if (
        resolvedStyle.primaryTextColor == Color.Unspecified ||
        resolvedStyle.tooltipContainerColor == Color.Unspecified
    ) {
        resolvedStyle.copy(
            primaryTextColor = resolvedStyle.primaryTextColor.takeIf { it != Color.Unspecified }
                ?: MaterialTheme.colorScheme.onSurface,
            tooltipContainerColor = resolvedStyle.tooltipContainerColor.takeIf { it != Color.Unspecified }
                ?: MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.96f)
        )
    } else {
        resolvedStyle
    }

    val sanitizedData = remember(data) {
        errorBoundary.guardOperation(
            moduleKey = moduleKey,
            operationTag = "CandlestickChart.sanitizeOhlc",
            fallback = emptyList()
        ) {
            sanitizeOhlcList(data)
        }
    }
    val rsiValues = remember(sanitizedData, safeRsiPeriod, effectiveShowRsi) {
        if (!effectiveShowRsi || sanitizedData.isEmpty()) {
            DoubleArray(0)
        } else {
            errorBoundary.guardOperation(
                moduleKey = moduleKey,
                operationTag = "CandlestickChart.computeRsi",
                fallback = DoubleArray(sanitizedData.size) { 50.0 }
            ) {
                computeOhlcRsiSeries(sanitizedData, safeRsiPeriod)
            }
        }
    }
    remember(state, sanitizedData.size) {
        state.syncDataSize(sanitizedData.size)
    }

    var hoverCrosshair by remember { mutableStateOf<CrosshairPoint?>(null) }
    var canvasPixelSize by remember { mutableStateOf(IntSize.Zero) }
    val activeCrosshair = state.crosshairPoint ?: hoverCrosshair
    val activeIndex = activeCrosshair?.barIndex ?: state.selectedIndex
    val activeBar = activeIndex?.let { sanitizedData.getOrNull(it) } ?: sanitizedData.lastOrNull()

    val gridDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f) }
    val crosshairDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f) }
    val axisTextStyle = remember(effectiveStyle.axisTextColor) {
        TextStyle(
            color = effectiveStyle.axisTextColor,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            fontFamily = FontFamily.Monospace
        )
    }
    val pillTextStyle = remember(effectiveStyle.pricePillTextColor) {
        TextStyle(
            color = effectiveStyle.pricePillTextColor,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.Monospace
        )
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("candlestick_chart_root"),
        shape = RoundedCornerShape(16.dp),
        color = effectiveStyle.containerColor,
        border = BorderStroke(1.dp, effectiveStyle.borderColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (showOhlcHeader || showControls || config.showThemeToggle) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("candlestick_chart_controls_panel"),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (showOhlcHeader || showControls) {
                        FlowRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("candlestick_chart_header_flow"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)
                        ) {
                            if (showOhlcHeader && activeBar != null) {
                                OhlcHeaderSummary(
                                    bar = activeBar,
                                    style = effectiveStyle,
                                    priceFormatter = priceFormatter,
                                    modifier = Modifier
                                        .widthIn(min = 180.dp, max = 380.dp)
                                        .testTag("candlestick_chart_ohlc_hud")
                                )
                            }

                            if (showControls && sanitizedData.isNotEmpty()) {
                                FlowRow(
                                    modifier = Modifier.testTag("candlestick_chart_actions_row"),
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)
                                ) {
                                    IconButton(
                                        onClick = {
                                            state.isCrosshairMode = !state.isCrosshairMode
                                            if (!state.isCrosshairMode) {
                                                state.clearCrosshair()
                                                hoverCrosshair = null
                                                onCrosshairChange?.invoke(null)
                                                onCandleSelected?.invoke(null)
                                            }
                                        },
                                        modifier = Modifier
                                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                            .testTag("candlestick_chart_crosshair_btn")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.MyLocation,
                                            contentDescription = stringResource(R.string.candlestick_chart_crosshair_toggle_cd),
                                            tint = if (state.isCrosshairMode || activeCrosshair != null) {
                                                effectiveStyle.bullishColor
                                            } else {
                                                effectiveStyle.axisTextColor
                                            }
                                        )
                                    }
                                    IconButton(
                                        onClick = { state.zoomBy(0.80f) },
                                        modifier = Modifier
                                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                            .testTag("candlestick_chart_zoom_out_btn")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Remove,
                                            contentDescription = stringResource(R.string.candlestick_chart_zoom_out_cd),
                                            tint = effectiveStyle.axisTextColor
                                        )
                                    }
                                    IconButton(
                                        onClick = { state.zoomBy(1.25f) },
                                        modifier = Modifier
                                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                            .testTag("candlestick_chart_zoom_in_btn")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Add,
                                            contentDescription = stringResource(R.string.candlestick_chart_zoom_in_cd),
                                            tint = effectiveStyle.axisTextColor
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            state.resetViewport()
                                            hoverCrosshair = null
                                            onCrosshairChange?.invoke(null)
                                            onCandleSelected?.invoke(null)
                                        },
                                        modifier = Modifier
                                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                            .testTag("candlestick_chart_reset_btn")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Refresh,
                                            contentDescription = stringResource(R.string.candlestick_chart_reset_cd),
                                            tint = if (state.isViewportModified) effectiveStyle.bullishColor else effectiveStyle.axisTextColor
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (sanitizedData.isNotEmpty() && (showControls || config.showThemeToggle)) {
                        var indicatorsMenuExpanded by remember { mutableStateOf(false) }
                        val latestRsi = activeIndex?.let { rsiValues.getOrNull(it) }
                            ?: rsiValues.lastOrNull()?.takeIf { it.isFinite() }

                        FlowRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("candlestick_chart_secondary_controls_flow"),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)
                        ) {
                            if (showControls) {
                                // Vertically scrolling chip bar holding Live status & indicator chips so mobile screens never overlap
                                FlowRow(
                                    modifier = Modifier
                                        .heightIn(max = 84.dp)
                                        .verticalScroll(rememberScrollState())
                                        .testTag("candlestick_chart_indicator_chip_bar"),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)
                                ) {
                                    if (isLive) {
                                        CandlestickLiveBadgeChip(
                                            accentColor = effectiveStyle.bullishColor,
                                            containerColor = effectiveStyle.bullishColor.copy(alpha = 0.14f),
                                            borderColor = effectiveStyle.bullishColor.copy(alpha = 0.40f),
                                            modifier = Modifier.testTag("candlestick_chart_live_pill")
                                        )
                                    }

                                    CandlestickIndicatorChip(
                                        label = if (effectiveShowVolume && activeBar != null) {
                                            "${stringResource(R.string.candlestick_chart_volume_label)} ${volumeFormatter(activeBar.volume)}"
                                        } else if (effectiveShowVolume) {
                                            stringResource(R.string.candlestick_chart_volume_label)
                                        } else {
                                            stringResource(R.string.candlestick_chart_volume_off)
                                        },
                                        selected = effectiveShowVolume,
                                        accentColor = effectiveStyle.bullishColor,
                                        style = effectiveStyle,
                                        onClick = { updateVolumeEnabled(!effectiveShowVolume) },
                                        modifier = Modifier.testTag("candlestick_chart_chip_volume")
                                    )

                                    val rsiChipText = if (effectiveShowRsi) {
                                        val base = stringResource(R.string.candlestick_chart_rsi_label, safeRsiPeriod)
                                        if (latestRsi != null && latestRsi.isFinite()) {
                                            "$base ${String.format(Locale.US, "%.1f", latestRsi)}"
                                        } else {
                                            base
                                        }
                                    } else {
                                        stringResource(R.string.candlestick_chart_rsi_off)
                                    }
                                    val rsiChipColor = when {
                                        !effectiveShowRsi -> effectiveStyle.axisTextColor
                                        latestRsi != null && latestRsi >= safeRsiOverbought -> effectiveStyle.rsiOverboughtColor
                                        latestRsi != null && latestRsi <= safeRsiOversold -> effectiveStyle.rsiOversoldColor
                                        else -> effectiveStyle.rsiLineColor
                                    }
                                    CandlestickIndicatorChip(
                                        label = rsiChipText,
                                        selected = effectiveShowRsi,
                                        accentColor = rsiChipColor,
                                        style = effectiveStyle,
                                        onClick = { updateRsiConfig { it.copy(enabled = !it.enabled) } },
                                        modifier = Modifier.testTag("candlestick_chart_chip_rsi")
                                    )

                                    Box {
                                        CandlestickIndicatorDropdownTrigger(
                                            label = stringResource(R.string.candlestick_chart_indicators_label),
                                            contentDesc = stringResource(R.string.candlestick_chart_indicators_cd),
                                            style = effectiveStyle,
                                            onClick = { indicatorsMenuExpanded = true },
                                            modifier = Modifier.testTag("candlestick_chart_indicators_dropdown_btn")
                                        )
                                        DropdownMenu(
                                            expanded = indicatorsMenuExpanded,
                                            onDismissRequest = { indicatorsMenuExpanded = false },
                                            modifier = Modifier.testTag("candlestick_chart_indicators_menu")
                                        ) {
                                            DropdownMenuItem(
                                                text = { Text(stringResource(R.string.candlestick_chart_volume_label)) },
                                                trailingIcon = {
                                                    if (effectiveShowVolume) {
                                                        Icon(Icons.Rounded.Check, contentDescription = null)
                                                    }
                                                },
                                                onClick = {
                                                    updateVolumeEnabled(!effectiveShowVolume)
                                                    indicatorsMenuExpanded = false
                                                },
                                                modifier = Modifier.testTag("candlestick_chart_dropdown_volume")
                                            )
                                            DropdownMenuItem(
                                                text = { Text(stringResource(R.string.candlestick_chart_rsi_label, safeRsiPeriod)) },
                                                trailingIcon = {
                                                    if (effectiveShowRsi) {
                                                        Icon(Icons.Rounded.Check, contentDescription = null)
                                                    }
                                                },
                                                onClick = {
                                                    updateRsiConfig { it.copy(enabled = !it.enabled) }
                                                    indicatorsMenuExpanded = false
                                                },
                                                modifier = Modifier.testTag("candlestick_chart_dropdown_rsi")
                                            )
                                            HorizontalDivider()
                                            DropdownMenuItem(
                                                text = { Text(stringResource(R.string.candlestick_chart_rsi_preset_standard)) },
                                                trailingIcon = {
                                                    if (safeRsiOverbought.roundToInt() == 70 && safeRsiOversold.roundToInt() == 30) {
                                                        Icon(Icons.Rounded.Check, contentDescription = null)
                                                    }
                                                },
                                                onClick = {
                                                    updateRsiConfig {
                                                        it.copy(enabled = true, overboughtThreshold = 70f, oversoldThreshold = 30f)
                                                    }
                                                    indicatorsMenuExpanded = false
                                                },
                                                modifier = Modifier.testTag("candlestick_chart_dropdown_rsi_70_30")
                                            )
                                            DropdownMenuItem(
                                                text = { Text(stringResource(R.string.candlestick_chart_rsi_preset_balanced)) },
                                                trailingIcon = {
                                                    if (safeRsiOverbought.roundToInt() == 75 && safeRsiOversold.roundToInt() == 25) {
                                                        Icon(Icons.Rounded.Check, contentDescription = null)
                                                    }
                                                },
                                                onClick = {
                                                    updateRsiConfig {
                                                        it.copy(enabled = true, overboughtThreshold = 75f, oversoldThreshold = 25f)
                                                    }
                                                    indicatorsMenuExpanded = false
                                                },
                                                modifier = Modifier.testTag("candlestick_chart_dropdown_rsi_75_25")
                                            )
                                            DropdownMenuItem(
                                                text = { Text(stringResource(R.string.candlestick_chart_rsi_preset_strict)) },
                                                trailingIcon = {
                                                    if (safeRsiOverbought.roundToInt() == 80 && safeRsiOversold.roundToInt() == 20) {
                                                        Icon(Icons.Rounded.Check, contentDescription = null)
                                                    }
                                                },
                                                onClick = {
                                                    updateRsiConfig {
                                                        it.copy(enabled = true, overboughtThreshold = 80f, oversoldThreshold = 20f)
                                                    }
                                                    indicatorsMenuExpanded = false
                                                },
                                                modifier = Modifier.testTag("candlestick_chart_dropdown_rsi_80_20")
                                            )
                                        }
                                    }
                                }
                            }

                            if (config.showThemeToggle) {
                                CandlestickThemeToggleBar(
                                    selectedTheme = activeColorTheme,
                                    onSelectTheme = { chosen ->
                                        if (onConfigChange != null) {
                                            onConfigChange(config.withColorTheme(chosen))
                                        } else {
                                            internalColorTheme = chosen
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }

            if (sanitizedData.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(chartHeight)
                        .testTag("candlestick_chart_empty"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.candlestick_chart_empty_state),
                        style = MaterialTheme.typography.bodyMedium,
                        color = effectiveStyle.axisTextColor
                    )
                }
            } else {
                val canvasCd = stringResource(R.string.candlestick_chart_canvas_cd)
                val gestureModifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(10.dp))
                    .onSizeChanged { canvasPixelSize = it }
                    .semantics { contentDescription = canvasCd }
                    .testTag("candlestick_chart_canvas")
                    .pointerInput(sanitizedData, effectiveStyle.rightAxisWidth, effectiveStyle.bottomAxisHeight, hasLowerSubPanel) {
                        val rightAxisPx = effectiveStyle.rightAxisWidth.toPx()
                        val bottomAxisPx = if (hasLowerSubPanel) 0f else effectiveStyle.bottomAxisHeight.toPx()
                        val topPadPx = 10.dp.toPx()
                        val volGapPx = 0f

                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val plotWidth = (size.width - rightAxisPx.coerceAtMost(size.width * 0.35f)).coerceAtLeast(1f)
                            val touchSlop = viewConfiguration.touchSlop
                            val longPressMs = 220L
                            var totalDragX = 0f
                            var totalDragY = 0f
                            var isHorizontalPanLocked = false
                            var isMultiTouch = false
                            var isCrosshairDragging = state.isCrosshairMode
                            var lastSingleTouchPos = down.position
                            var gestureEnded = false

                            fun updateCrosshairFromPosition(pos: Offset, dragging: Boolean) {
                                val metrics = computeVisiblePriceWindowMetrics(
                                    data = sanitizedData,
                                    state = state,
                                    canvasHeightPx = size.height.toFloat(),
                                    bottomAxisPx = bottomAxisPx.coerceAtMost(size.height * 0.25f),
                                    topPadPx = topPadPx,
                                    volumeGapPx = volGapPx,
                                    showVolume = false
                                ) ?: return
                                val point = resolveCrosshairPointAtTouch(
                                    touchX = pos.x,
                                    touchY = pos.y,
                                    plotWidthPx = plotWidth,
                                    metrics = metrics,
                                    data = sanitizedData,
                                    isTouchDragging = dragging
                                )
                                state.updateCrosshair(point)
                                onCrosshairChange?.invoke(point)
                                onCandleSelected?.invoke(point?.bar)
                            }

                            if (isCrosshairDragging) {
                                updateCrosshairFromPosition(down.position, dragging = true)
                            } else {
                                // Wait up to longPressMs for stationary hold -> immediate crosshair scrub,
                                // while still reacting instantly to pan, pinch, vertical scroll, or quick tap.
                                val timedOut = withTimeoutOrNull(longPressMs) {
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val pressed = event.changes.filter { it.pressed }
                                        if (pressed.isEmpty()) {
                                            gestureEnded = true
                                            break
                                        }
                                        if (pressed.size >= 2) {
                                            isMultiTouch = true
                                            state.clearCrosshair()
                                            onCrosshairChange?.invoke(null)
                                            val zoom = event.calculateZoom()
                                            val pan = event.calculatePan()
                                            val centroid = event.calculateCentroid(useCurrent = true)
                                            val focusFraction = if (centroid != Offset.Unspecified) {
                                                (centroid.x / plotWidth).coerceIn(0f, 1f)
                                            } else {
                                                0.5f
                                            }
                                            if (abs(zoom - 1f) > 0.004f) {
                                                state.zoomBy(zoom, focusFraction)
                                            }
                                            if (abs(pan.x) > 0.5f) {
                                                state.scrollByPixels(pan.x, plotWidth)
                                            }
                                            pressed.forEach { if (it.positionChanged()) it.consume() }
                                            break
                                        }
                                        val change = pressed.firstOrNull() ?: break
                                        val heldBeforeMove = (change.uptimeMillis - down.uptimeMillis) >= longPressMs &&
                                            abs(totalDragX) <= touchSlop && abs(totalDragY) <= touchSlop
                                        if (heldBeforeMove) {
                                            isCrosshairDragging = true
                                            updateCrosshairFromPosition(change.position, dragging = true)
                                            if (change.positionChanged()) change.consume()
                                            break
                                        }
                                        val dx = change.position.x - change.previousPosition.x
                                        val dy = change.position.y - change.previousPosition.y
                                        totalDragX += dx
                                        totalDragY += dy
                                        lastSingleTouchPos = change.position
                                        if (abs(totalDragX) > touchSlop && abs(totalDragX) > abs(totalDragY) * 1.15f) {
                                            isHorizontalPanLocked = true
                                            state.clearCrosshair()
                                            onCrosshairChange?.invoke(null)
                                            onCandleSelected?.invoke(null)
                                            state.scrollByPixels(dx, plotWidth)
                                            if (change.positionChanged()) change.consume()
                                            break
                                        } else if (abs(totalDragY) > touchSlop && abs(totalDragY) > abs(totalDragX)) {
                                            // Yield vertical gesture to parent LazyColumn/ScrollView
                                            gestureEnded = true
                                            break
                                        }
                                    }
                                    Unit
                                } == null

                                if (timedOut && !gestureEnded && !isMultiTouch && !isHorizontalPanLocked) {
                                    isCrosshairDragging = true
                                    updateCrosshairFromPosition(lastSingleTouchPos, dragging = true)
                                }
                            }

                            while (!gestureEnded) {
                                val event = awaitPointerEvent()
                                val pressed = event.changes.filter { it.pressed }
                                if (pressed.isEmpty()) break

                                if (pressed.size >= 2) {
                                    isMultiTouch = true
                                    isCrosshairDragging = false
                                    state.clearCrosshair()
                                    onCrosshairChange?.invoke(null)
                                    val zoom = event.calculateZoom()
                                    val pan = event.calculatePan()
                                    val centroid = event.calculateCentroid(useCurrent = true)
                                    val focusFraction = if (centroid != Offset.Unspecified) {
                                        (centroid.x / plotWidth).coerceIn(0f, 1f)
                                    } else {
                                        0.5f
                                    }
                                    if (abs(zoom - 1f) > 0.004f) {
                                        state.zoomBy(zoom, focusFraction)
                                    }
                                    if (abs(pan.x) > 0.5f) {
                                        state.scrollByPixels(pan.x, plotWidth)
                                    }
                                    pressed.forEach { if (it.positionChanged()) it.consume() }
                                } else if (!isMultiTouch) {
                                    val change = pressed.firstOrNull() ?: continue
                                    val dx = change.position.x - change.previousPosition.x
                                    val dy = change.position.y - change.previousPosition.y
                                    totalDragX += dx
                                    totalDragY += dy

                                    if (isCrosshairDragging) {
                                        updateCrosshairFromPosition(change.position, dragging = true)
                                        if (change.positionChanged()) change.consume()
                                    } else if (isHorizontalPanLocked) {
                                        state.scrollByPixels(dx, plotWidth)
                                        if (change.positionChanged()) change.consume()
                                    }
                                }
                            }

                            if (isCrosshairDragging) {
                                // Keep the final inspected point pinned on release with isTouchDragging = false
                                val pinned = state.crosshairPoint?.copy(isTouchDragging = false)
                                state.updateCrosshair(pinned)
                                onCrosshairChange?.invoke(pinned)
                            } else if (!isMultiTouch && !isHorizontalPanLocked &&
                                abs(totalDragX) <= touchSlop && abs(totalDragY) <= touchSlop
                            ) {
                                val metrics = computeVisiblePriceWindowMetrics(
                                    data = sanitizedData,
                                    state = state,
                                    canvasHeightPx = size.height.toFloat(),
                                    bottomAxisPx = bottomAxisPx.coerceAtMost(size.height * 0.25f),
                                    topPadPx = topPadPx,
                                    volumeGapPx = volGapPx,
                                    showVolume = false
                                )
                                if (metrics != null) {
                                    val tapped = resolveCrosshairPointAtTouch(
                                        touchX = down.position.x,
                                        touchY = down.position.y,
                                        plotWidthPx = plotWidth,
                                        metrics = metrics,
                                        data = sanitizedData,
                                        isTouchDragging = false
                                    )
                                    if (tapped != null && state.crosshairPoint?.barIndex == tapped.barIndex) {
                                        state.clearCrosshair()
                                        onCrosshairChange?.invoke(null)
                                        onCandleSelected?.invoke(null)
                                    } else {
                                        state.updateCrosshair(tapped)
                                        onCrosshairChange?.invoke(tapped)
                                        onCandleSelected?.invoke(tapped?.bar)
                                    }
                                }
                            }
                        }
                    }
                    .pointerInput(sanitizedData, effectiveStyle.rightAxisWidth, effectiveStyle.bottomAxisHeight, hasLowerSubPanel) {
                        val rightAxisPx = effectiveStyle.rightAxisWidth.toPx()
                        val bottomAxisPx = if (hasLowerSubPanel) 0f else effectiveStyle.bottomAxisHeight.toPx()
                        val topPadPx = 10.dp.toPx()
                        val volGapPx = 0f
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                val plotWidth = (size.width - rightAxisPx.coerceAtMost(size.width * 0.35f)).coerceAtLeast(1f)
                                when (event.type) {
                                    PointerEventType.Move -> {
                                        val mouseChange = event.changes.firstOrNull {
                                            it.type == PointerType.Mouse && !it.pressed
                                        }
                                        val pos = mouseChange?.position
                                        if (pos != null && pos.x in 0f..plotWidth) {
                                            val metrics = computeVisiblePriceWindowMetrics(
                                                data = sanitizedData,
                                                state = state,
                                                canvasHeightPx = size.height.toFloat(),
                                                bottomAxisPx = bottomAxisPx.coerceAtMost(size.height * 0.25f),
                                                topPadPx = topPadPx,
                                                volumeGapPx = volGapPx,
                                                showVolume = false
                                            )
                                            hoverCrosshair = metrics?.let {
                                                resolveCrosshairPointAtTouch(
                                                    touchX = pos.x,
                                                    touchY = pos.y,
                                                    plotWidthPx = plotWidth,
                                                    metrics = it,
                                                    data = sanitizedData,
                                                    isTouchDragging = false
                                                )
                                            }
                                        } else if (mouseChange != null) {
                                            hoverCrosshair = null
                                        }
                                    }
                                    PointerEventType.Exit -> hoverCrosshair = null
                                    else -> Unit
                                }
                            }
                        }
                    }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(chartHeight)
                ) {
                    Canvas(modifier = gestureModifier) {
                        val rightAxisPx = effectiveStyle.rightAxisWidth.toPx().coerceAtMost(size.width * 0.35f)
                        val bottomAxisPx = if (hasLowerSubPanel) 0f else effectiveStyle.bottomAxisHeight.toPx().coerceAtMost(size.height * 0.25f)
                        val plotWidth = (size.width - rightAxisPx).coerceAtLeast(1f)
                        val topPad = 10.dp.toPx()
                        val volGap = 0f
                        val metrics = computeVisiblePriceWindowMetrics(
                            data = sanitizedData,
                            state = state,
                            canvasHeightPx = size.height,
                            bottomAxisPx = bottomAxisPx,
                            topPadPx = topPad,
                            volumeGapPx = volGap,
                            showVolume = false
                        ) ?: return@Canvas

                        val visibleRange = metrics.visibleRange
                        val visibleCount = metrics.visibleCount
                        val totalPlotHeight = metrics.totalPlotHeightPx
                        val priceBottomY = metrics.priceBottomYPx
                        val priceHeight = metrics.priceHeightPx

                        val slotWidth = plotWidth / visibleCount
                        val bodyWidth = (slotWidth * effectiveStyle.bodyWidthFraction).coerceIn(2.dp.toPx(), 26.dp.toPx())
                        val wickStrokePx = effectiveStyle.wickStrokeWidth.toPx().coerceAtLeast(1f)
                        val cornerPx = effectiveStyle.candleCornerRadius.toPx()
                        val minBodyPx = 1.5.dp.toPx()

                        // 1. Horizontal dashed gridlines & right Y-axis labels
                        val gridRows = 4
                        for (step in 0..gridRows) {
                            val frac = step.toFloat() / gridRows.toFloat()
                            val y = topPad + frac * priceHeight
                            val levelPrice = metrics.paddedMax - frac * metrics.priceSpan
                            drawLine(
                                color = effectiveStyle.gridColor,
                                start = Offset(0f, y),
                                end = Offset(plotWidth, y),
                                strokeWidth = 1f,
                                pathEffect = gridDashEffect
                            )
                            val measured = textMeasurer.measure(priceFormatter(levelPrice), axisTextStyle)
                            val labelY = (y - measured.size.height / 2f).coerceIn(0f, totalPlotHeight - measured.size.height)
                            drawText(
                                textLayoutResult = measured,
                                topLeft = Offset(plotWidth + 6.dp.toPx(), labelY)
                            )
                        }

                        // 2. Plot area clipped: OHLC Candles (dedicated full-height price pane)
                        clipRect(left = 0f, top = 0f, right = plotWidth, bottom = totalPlotHeight) {
                            for (i in visibleRange) {
                                val bar = sanitizedData[i]
                                val cx = metrics.barCenterX(i, plotWidth)
                                val isBullish = bar.close >= bar.open
                                val candleColor = if (isBullish) effectiveStyle.bullishColor else effectiveStyle.bearishColor

                                val highY = metrics.priceToY(bar.high)
                                val lowY = metrics.priceToY(bar.low)
                                val openY = metrics.priceToY(bar.open)
                                val closeY = metrics.priceToY(bar.close)
                                val bodyTop = min(openY, closeY)
                                val bodyHeight = max(abs(closeY - openY), minBodyPx)

                                drawLine(
                                    color = candleColor,
                                    start = Offset(cx, highY),
                                    end = Offset(cx, lowY),
                                    strokeWidth = wickStrokePx,
                                    cap = StrokeCap.Round
                                )
                                drawRoundRect(
                                    color = candleColor,
                                    topLeft = Offset(cx - bodyWidth / 2f, bodyTop),
                                    size = Size(bodyWidth, bodyHeight),
                                    cornerRadius = CornerRadius(cornerPx, cornerPx)
                                )
                            }

                            // 3. Latest close reference dashed line
                            val latestBar = sanitizedData.lastOrNull() ?: return@Canvas
                            val latestY = metrics.priceToY(latestBar.close).coerceIn(topPad, priceBottomY)
                            val latestColor = if (latestBar.close >= latestBar.open) effectiveStyle.bullishColor else effectiveStyle.bearishColor
                            drawLine(
                                color = latestColor.copy(alpha = 0.65f),
                                start = Offset(0f, latestY),
                                end = Offset(plotWidth, latestY),
                                strokeWidth = 1.2.dp.toPx(),
                                pathEffect = gridDashEffect
                            )

                            // 4. Touch-following interactive crosshair lines & target reticle
                            val ch = activeCrosshair?.takeIf { it.barIndex in visibleRange }
                            if (ch != null) {
                                val selX = metrics.barCenterX(ch.barIndex, plotWidth)
                                val selY = metrics.priceToY(ch.touchPrice).coerceIn(topPad, priceBottomY)
                                val chAccent = if (ch.bar.close >= ch.bar.open) effectiveStyle.bullishColor else effectiveStyle.bearishColor
                                drawLine(
                                    color = effectiveStyle.crosshairColor,
                                    start = Offset(selX, topPad),
                                    end = Offset(selX, totalPlotHeight),
                                    strokeWidth = 1.1.dp.toPx(),
                                    pathEffect = crosshairDashEffect
                                )
                                drawLine(
                                    color = effectiveStyle.crosshairColor,
                                    start = Offset(0f, selY),
                                    end = Offset(plotWidth, selY),
                                    strokeWidth = 1.1.dp.toPx(),
                                    pathEffect = crosshairDashEffect
                                )
                                drawCircle(
                                    color = chAccent.copy(alpha = 0.24f),
                                    radius = 8.dp.toPx(),
                                    center = Offset(selX, selY)
                                )
                                drawCircle(
                                    color = chAccent,
                                    radius = 3.5.dp.toPx(),
                                    center = Offset(selX, selY)
                                )
                            }
                        }

                        // 5. Right-axis price pill (tracks exact touched crosshair price when active, else latest close)
                        val visibleCrosshair = activeCrosshair?.takeIf { it.barIndex in visibleRange }
                        val latestSafeBar = sanitizedData.lastOrNull() ?: return@Canvas
                        val pillPrice = visibleCrosshair?.touchPrice ?: latestSafeBar.close
                        val pillBarRef = visibleCrosshair?.bar ?: latestSafeBar
                        val pillColor = if (pillBarRef.close >= pillBarRef.open) effectiveStyle.bullishColor else effectiveStyle.bearishColor
                        val pillY = metrics.priceToY(pillPrice).coerceIn(topPad, priceBottomY)
                        val pillLayout = textMeasurer.measure(priceFormatter(pillPrice), pillTextStyle)
                        val pillH = pillLayout.size.height + 6.dp.toPx()
                        val pillTop = (pillY - pillH / 2f).coerceIn(0f, (totalPlotHeight - pillH).coerceAtLeast(0f))
                        drawRoundRect(
                            color = pillColor,
                            topLeft = Offset(plotWidth + 2.dp.toPx(), pillTop),
                            size = Size((rightAxisPx - 4.dp.toPx()).coerceAtLeast(24f), pillH),
                            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                        )
                        drawText(
                            textLayoutResult = pillLayout,
                            topLeft = Offset(
                                plotWidth + 6.dp.toPx(),
                                pillTop + (pillH - pillLayout.size.height) / 2f
                            )
                        )

                        // 6. Bottom X-axis time labels (rendered here only when no lower sub-panel is visible)
                        if (!hasLowerSubPanel) {
                            val maxTicks = (plotWidth / 72.dp.toPx()).roundToInt().coerceIn(2, 6)
                            val visibleSpanBars = (visibleRange.last - visibleRange.first).coerceAtLeast(1)
                            val tickStep = max(1, (visibleSpanBars / maxTicks).coerceAtLeast(1))
                            var lastRightEdge = -100f
                            var idx = visibleRange.first
                            while (idx <= visibleRange.last) {
                                val cx = metrics.barCenterX(idx, plotWidth)
                                if (cx in 0f..plotWidth) {
                                    val txt = timeFormatter(sanitizedData[idx])
                                    val measured = textMeasurer.measure(txt, axisTextStyle)
                                    val left = (cx - measured.size.width / 2f).coerceIn(0f, (plotWidth - measured.size.width).coerceAtLeast(0f))
                                    if (left > lastRightEdge + 8.dp.toPx()) {
                                        drawText(
                                            textLayoutResult = measured,
                                            topLeft = Offset(left, totalPlotHeight + 5.dp.toPx())
                                        )
                                        lastRightEdge = left + measured.size.width
                                    }
                                }
                                idx += tickStep
                            }

                            // 7. Bottom X-axis highlighted timestamp pill under active crosshair
                            if (visibleCrosshair != null) {
                                val cx = metrics.barCenterX(visibleCrosshair.barIndex, plotWidth)
                                val tsText = timeFormatter(visibleCrosshair.bar)
                                val tsMeasured = textMeasurer.measure(tsText, pillTextStyle)
                                val padX = 6.dp.toPx()
                                val tsPillW = tsMeasured.size.width + padX * 2f
                                val tsPillH = (bottomAxisPx - 4.dp.toPx()).coerceAtLeast(tsMeasured.size.height + 4.dp.toPx())
                                val tsLeft = (cx - tsPillW / 2f).coerceIn(0f, (plotWidth - tsPillW).coerceAtLeast(0f))
                                drawRoundRect(
                                    color = pillColor,
                                    topLeft = Offset(tsLeft, totalPlotHeight + 2.dp.toPx()),
                                    size = Size(tsPillW, tsPillH),
                                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                                )
                                drawText(
                                    textLayoutResult = tsMeasured,
                                    topLeft = Offset(
                                        tsLeft + padX,
                                        totalPlotHeight + 2.dp.toPx() + (tsPillH - tsMeasured.size.height) / 2f
                                    )
                                )
                            }
                        }
                    }

                    // 8. Floating tooltip displaying exact touched price, timestamp, OHLC, volume, and RSI
                    if (showCrosshairTooltip && activeCrosshair != null && canvasPixelSize.width > 0) {
                        val density = LocalDensity.current
                        val rightAxisPx = with(density) { effectiveStyle.rightAxisWidth.toPx() }
                            .coerceAtMost(canvasPixelSize.width * 0.35f)
                        val bottomAxisPx = if (hasLowerSubPanel) {
                            0f
                        } else {
                            with(density) { effectiveStyle.bottomAxisHeight.toPx() }
                                .coerceAtMost(canvasPixelSize.height * 0.25f)
                        }
                        val plotW = (canvasPixelSize.width - rightAxisPx).coerceAtLeast(1f)
                        val plotH = (canvasPixelSize.height - bottomAxisPx).coerceAtLeast(1f)
                        CandlestickCrosshairTooltip(
                            crosshair = activeCrosshair,
                            plotWidthPx = plotW,
                            plotHeightPx = plotH,
                            style = effectiveStyle,
                            priceFormatter = priceFormatter,
                            timestampFormatter = tooltipTimeFormatter,
                            showVolume = effectiveShowVolume,
                            volumeFormatter = volumeFormatter,
                            showRsi = effectiveShowRsi,
                            rsiValue = rsiValues.getOrNull(activeCrosshair.barIndex),
                            rsiPeriod = safeRsiPeriod,
                            rsiOverbought = safeRsiOverbought,
                            rsiOversold = safeRsiOversold
                        )
                    }
                }

                val handleSubPanelTap: (Int, OhlcData) -> Unit = { idx, bar ->
                    if (state.crosshairPoint?.barIndex == idx) {
                        state.clearCrosshair()
                        onCrosshairChange?.invoke(null)
                        onCandleSelected?.invoke(null)
                    } else {
                        val (startF, endF) = state.visibleFloatWindow()
                        val visCount = (endF - startF).coerceAtLeast(1f)
                        val xFrac = ((idx.toFloat() + 0.5f - startF) / visCount).coerceIn(0f, 1f)
                        val point = CrosshairPoint(
                            barIndex = idx,
                            bar = bar,
                            touchPrice = bar.close,
                            crosshairXFraction = xFrac,
                            crosshairYFraction = 0.5f,
                            isTouchDragging = false
                        )
                        state.updateCrosshair(point)
                        onCrosshairChange?.invoke(point)
                        onCandleSelected?.invoke(bar)
                    }
                }
                val handleSubPanelGestureStart: () -> Unit = {
                    state.clearCrosshair()
                    hoverCrosshair = null
                    onCrosshairChange?.invoke(null)
                    onCandleSelected?.invoke(null)
                }

                // 9. Secondary trading volume chart layer directly below the candlesticks
                if (effectiveShowVolume) {
                    CandlestickVolumeLayer(
                        data = sanitizedData,
                        state = state,
                        style = effectiveStyle,
                        activeCrosshair = activeCrosshair,
                        activeBar = activeBar,
                        volumeHeight = volumeHeight,
                        volumeFormatter = volumeFormatter,
                        timeFormatter = timeFormatter,
                        onBarTapSelect = handleSubPanelTap,
                        onViewportGestureStart = handleSubPanelGestureStart,
                        showBottomAxis = !effectiveShowRsi
                    )
                }

                // 10. Relative Strength Index (RSI) indicator sub-panel below the volume bars
                if (effectiveShowRsi && rsiValues.isNotEmpty()) {
                    CandlestickRsiLayer(
                        data = sanitizedData,
                        rsiValues = rsiValues,
                        state = state,
                        style = effectiveStyle,
                        activeCrosshair = activeCrosshair,
                        rsiPeriod = safeRsiPeriod,
                        overboughtThreshold = safeRsiOverbought,
                        oversoldThreshold = safeRsiOversold,
                        rsiHeight = effectiveRsiHeight,
                        showBottomAxis = true,
                        timeFormatter = timeFormatter,
                        onBarTapSelect = handleSubPanelTap,
                        onViewportGestureStart = handleSubPanelGestureStart
                    )
                }
            }
        }
    }
}

@Composable
private fun CandlestickLiveBadgeChip(
    accentColor: Color,
    containerColor: Color,
    borderColor: Color,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .heightIn(min = 32.dp)
            .clip(CircleShape)
            .background(containerColor)
            .border(0.85.dp, borderColor, CircleShape)
            .padding(horizontal = 9.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(accentColor)
        )
        Text(
            text = stringResource(R.string.candlestick_chart_live_label),
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp
            ),
            color = accentColor,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun CandlestickIndicatorChip(
    label: String,
    selected: Boolean,
    accentColor: Color,
    style: CandlestickChartStyle,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor = if (selected) accentColor.copy(alpha = 0.14f) else style.gridColor.copy(alpha = 0.25f)
    val borderColor = if (selected) accentColor.copy(alpha = 0.55f) else style.borderColor
    val textColor = if (selected) accentColor else style.axisTextColor

    Row(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 32.dp)
            .clip(CircleShape)
            .background(bgColor)
            .border(0.85.dp, borderColor, CircleShape)
            .clickable(role = Role.Switch, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(if (selected) accentColor else style.axisTextColor.copy(alpha = 0.5f))
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.5.sp
            ),
            color = textColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun CandlestickIndicatorDropdownTrigger(
    label: String,
    contentDesc: String,
    style: CandlestickChartStyle,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 32.dp)
            .clip(CircleShape)
            .background(style.gridColor.copy(alpha = 0.28f))
            .border(0.85.dp, style.borderColor, CircleShape)
            .semantics { contentDescription = contentDesc }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.Tune,
            contentDescription = null,
            tint = style.primaryTextColor,
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 10.5.sp
            ),
            color = style.primaryTextColor,
            maxLines = 1,
            softWrap = false
        )
        Icon(
            imageVector = Icons.Rounded.KeyboardArrowDown,
            contentDescription = null,
            tint = style.axisTextColor,
            modifier = Modifier.size(14.dp)
        )
    }
}

@Composable
private fun OhlcHeaderSummary(
    bar: OhlcData,
    style: CandlestickChartStyle,
    priceFormatter: (Double) -> String,
    modifier: Modifier = Modifier
) {
    val isBullish = bar.close >= bar.open
    val deltaColor = if (isBullish) style.bullishColor else style.bearishColor
    val pctChange = if (bar.open > 0.0) ((bar.close - bar.open) / bar.open) * 100.0 else 0.0
    val pctLabel = String.format(Locale.US, "%+.2f%%", pctChange)
    val ohlcLine = "O ${priceFormatter(bar.open)}  H ${priceFormatter(bar.high)}  L ${priceFormatter(bar.low)}  C ${priceFormatter(bar.close)}"

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = priceFormatter(bar.close),
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                ),
                color = style.primaryTextColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = pctLabel,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Monospace
                ),
                color = deltaColor,
                maxLines = 1
            )
        }
        Text(
            text = ohlcLine,
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
            color = style.axisTextColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

internal fun sanitizeOhlcList(raw: List<OhlcData>): List<OhlcData> {
    if (raw.isEmpty()) return emptyList()
    val out = ArrayList<OhlcData>(raw.size)
    for (bar in raw) {
        if (!bar.open.isFinite() || !bar.high.isFinite() || !bar.low.isFinite() || !bar.close.isFinite()) continue
        if (bar.open <= 0.0 || bar.close <= 0.0 || bar.high <= 0.0 || bar.low <= 0.0) continue
        val safeHigh = max(max(bar.high, bar.low), max(bar.open, bar.close))
        val safeLow = min(min(bar.high, bar.low), min(bar.open, bar.close)).coerceAtLeast(1e-8)
        out.add(
            bar.copy(
                high = safeHigh,
                low = safeLow,
                volume = bar.volume.coerceAtLeast(0L)
            )
        )
    }
    return out
}

internal fun defaultFinancialPriceFormat(price: Double): String {
    if (!price.isFinite()) return "--"
    val absP = abs(price)
    return when {
        absP >= 10_000.0 -> String.format(Locale.US, "%,.0f", price)
        absP >= 100.0 -> String.format(Locale.US, "%,.2f", price)
        absP >= 1.0 -> String.format(Locale.US, "%.2f", price)
        else -> String.format(Locale.US, "%.4f", price)
    }
}

private val axisDateFormatter = ThreadLocal.withInitial {
    SimpleDateFormat("MM/dd", Locale.US)
}

internal fun defaultFinancialTimeFormat(bar: OhlcData): String {
    if (bar.label.isNotBlank()) return bar.label.take(10)
    if (bar.timestampMillis <= 0L) return ""
    return axisDateFormatter.get()?.format(Date(bar.timestampMillis)).orEmpty()
}
