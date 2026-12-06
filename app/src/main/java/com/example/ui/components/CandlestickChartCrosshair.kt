package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Snapshot of an active crosshair inspection point driven by user touch, drag, tap, or hover.
 *
 * - [barIndex] & [bar]: the OHLC candle directly under the user's horizontal touch coordinate.
 * - [touchPrice]: the exact financial price corresponding to the user's vertical touch coordinate.
 * - [crosshairXFraction] & [crosshairYFraction]: normalized `[0f..1f]` positions within the plot area.
 */
@Immutable
data class CrosshairPoint(
    val barIndex: Int,
    val bar: OhlcData,
    val touchPrice: Double,
    val crosshairXFraction: Float,
    val crosshairYFraction: Float,
    val isTouchDragging: Boolean = false
)

/**
 * Shared coordinate projection metrics between Canvas rendering and pointer gesture tracking so
 * touch Y coordinates and drawn Y-axis price levels stay pixel-exact.
 */
@Immutable
internal data class VisiblePriceWindowMetrics(
    val visibleRange: IntRange,
    val startFloat: Float,
    val endFloat: Float,
    val paddedMin: Double,
    val paddedMax: Double,
    val priceSpan: Double,
    val maxVolume: Long,
    val topPadPx: Float,
    val priceBottomYPx: Float,
    val priceHeightPx: Float,
    val totalPlotHeightPx: Float
) {
    val visibleCount: Float get() = (endFloat - startFloat).coerceAtLeast(1f)

    fun priceToY(price: Double): Float {
        if (!price.isFinite()) return topPadPx + priceHeightPx * 0.5f
        val norm = ((paddedMax - price) / priceSpan).toFloat().coerceIn(-0.2f, 1.2f)
        return topPadPx + norm * priceHeightPx
    }

    fun yToPrice(yPx: Float): Double {
        if (!yPx.isFinite() || priceHeightPx <= 1f) return (paddedMax + paddedMin) * 0.5
        val clampedY = yPx.coerceIn(topPadPx, priceBottomYPx)
        val norm = ((clampedY - topPadPx) / priceHeightPx).toDouble().coerceIn(0.0, 1.0)
        return (paddedMax - norm * priceSpan).coerceIn(paddedMin, paddedMax)
    }

    fun barCenterX(index: Int, plotWidthPx: Float): Float =
        ((index.toFloat() + 0.5f - startFloat) / visibleCount) * plotWidthPx
}

internal fun computeVisiblePriceWindowMetrics(
    data: List<OhlcData>,
    state: CandlestickChartState,
    canvasHeightPx: Float,
    bottomAxisPx: Float,
    topPadPx: Float,
    volumeGapPx: Float,
    showVolume: Boolean
): VisiblePriceWindowMetrics? {
    if (data.isEmpty() || canvasHeightPx <= 1f) return null
    val visibleRange = state.visibleIndexRange()
    if (visibleRange.isEmpty()) return null

    val (startFloat, endFloat) = state.visibleFloatWindow()
    val totalPlotHeight = (canvasHeightPx - bottomAxisPx).coerceAtLeast(1f)
    val volumeHeight = if (showVolume) totalPlotHeight * 0.18f else 0f
    val priceBottomY = (totalPlotHeight - volumeHeight - volumeGapPx).coerceAtLeast(topPadPx + 16f)
    val priceHeight = (priceBottomY - topPadPx).coerceAtLeast(1f)

    var minPrice = Double.POSITIVE_INFINITY
    var maxPrice = Double.NEGATIVE_INFINITY
    var maxVol = 0L
    val lastValidIdx = minOf(visibleRange.last, data.lastIndex)
    val firstValidIdx = visibleRange.first.coerceIn(0, lastValidIdx)
    for (i in firstValidIdx..lastValidIdx) {
        val bar = data[i]
        if (bar.low < minPrice) minPrice = bar.low
        if (bar.high > maxPrice) maxPrice = bar.high
        if (bar.volume > maxVol) maxVol = bar.volume
    }
    if (!minPrice.isFinite() || !maxPrice.isFinite()) return null

    val rawSpan = (maxPrice - minPrice).takeIf { it > 1e-9 } ?: max(abs(maxPrice) * 0.02, 1.0)
    val paddedMin = (minPrice - rawSpan * 0.08).coerceAtLeast(0.0)
    val paddedMax = maxPrice + rawSpan * 0.08
    val priceSpan = (paddedMax - paddedMin).coerceAtLeast(1e-9)

    return VisiblePriceWindowMetrics(
        visibleRange = firstValidIdx..lastValidIdx,
        startFloat = startFloat,
        endFloat = endFloat,
        paddedMin = paddedMin,
        paddedMax = paddedMax,
        priceSpan = priceSpan,
        maxVolume = maxVol,
        topPadPx = topPadPx,
        priceBottomYPx = priceBottomY,
        priceHeightPx = priceHeight,
        totalPlotHeightPx = totalPlotHeight
    )
}

internal fun resolveCrosshairPointAtTouch(
    touchX: Float,
    touchY: Float,
    plotWidthPx: Float,
    metrics: VisiblePriceWindowMetrics,
    data: List<OhlcData>,
    isTouchDragging: Boolean
): CrosshairPoint? {
    if (data.isEmpty() || plotWidthPx <= 1f) return null
    val relX = (touchX / plotWidthPx).coerceIn(0f, 1f)
    val barFloat = metrics.startFloat + relX * metrics.visibleCount
    val barIdx = floor(barFloat).toInt().coerceIn(metrics.visibleRange.first, metrics.visibleRange.last)
    val bar = data.getOrNull(barIdx) ?: return null

    val snappedX = metrics.barCenterX(barIdx, plotWidthPx).coerceIn(0f, plotWidthPx)
    val clampedY = touchY.coerceIn(metrics.topPadPx, metrics.priceBottomYPx)
    val touchPrice = metrics.yToPrice(clampedY)
    val yFrac = ((clampedY - metrics.topPadPx) / metrics.priceHeightPx).coerceIn(0f, 1f)

    return CrosshairPoint(
        barIndex = barIdx,
        bar = bar,
        touchPrice = touchPrice,
        crosshairXFraction = (snappedX / plotWidthPx).coerceIn(0f, 1f),
        crosshairYFraction = yFrac,
        isTouchDragging = isTouchDragging
    )
}

private val tooltipDateTimeFormatter = ThreadLocal.withInitial {
    SimpleDateFormat("MMM dd, HH:mm", Locale.US)
}

internal fun defaultTooltipTimestampFormat(bar: OhlcData): String {
    if (bar.timestampMillis > 0L) {
        val formatted = tooltipDateTimeFormatter.get()?.format(Date(bar.timestampMillis)).orEmpty()
        if (formatted.isNotBlank()) return formatted
    }
    return bar.label.ifBlank { "--" }
}

/**
 * Floating financial tooltip that tracks the active [CrosshairPoint], automatically flipping
 * horizontally to stay clear of the user's finger and plot edges while displaying the exact
 * touched price, bar timestamp, percentage move, and OHLC breakdown.
 *
 * Uses a non-intercepting [Box] so touches pass directly through to the chart canvas beneath.
 */
@Composable
internal fun CandlestickCrosshairTooltip(
    crosshair: CrosshairPoint,
    plotWidthPx: Float,
    plotHeightPx: Float,
    style: CandlestickChartStyle,
    priceFormatter: (Double) -> String,
    timestampFormatter: (OhlcData) -> String,
    showVolume: Boolean = true,
    volumeFormatter: (Long) -> String = ::defaultFinancialVolumeFormat,
    showRsi: Boolean = false,
    rsiValue: Double? = null,
    rsiPeriod: Int = 14,
    rsiOverbought: Float = 70f,
    rsiOversold: Float = 30f,
    modifier: Modifier = Modifier
) {
    if (plotWidthPx <= 1f || plotHeightPx <= 1f) return
    val density = LocalDensity.current
    var tooltipSize by remember { mutableStateOf(IntSize.Zero) }

    val bar = crosshair.bar
    val isBullish = bar.close >= bar.open
    val accentColor = if (isBullish) style.bullishColor else style.bearishColor
    val pctChange = if (bar.open > 0.0) ((bar.close - bar.open) / bar.open) * 100.0 else 0.0
    val pctLabel = String.format(Locale.US, "%+.2f%%", pctChange)
    val timestampLabel = timestampFormatter(bar)
    val priceLabel = priceFormatter(crosshair.touchPrice)

    val marginPx = with(density) { 8.dp.toPx() }
    val fingerGapPx = with(density) { 14.dp.toPx() }
    val estimatedW = if (tooltipSize.width > 0) tooltipSize.width.toFloat() else with(density) { 154.dp.toPx() }
    val estimatedH = if (tooltipSize.height > 0) tooltipSize.height.toFloat() else with(density) { 82.dp.toPx() }

    val anchorX = crosshair.crosshairXFraction * plotWidthPx
    val anchorY = crosshair.crosshairYFraction * plotHeightPx

    // Flip tooltip to opposite side of crosshair so it never sits under the finger or clips out of bounds
    val preferLeft = crosshair.crosshairXFraction > 0.52f
    val rawOffsetX = if (preferLeft) anchorX - estimatedW - fingerGapPx else anchorX + fingerGapPx
    val maxX = (plotWidthPx - estimatedW - marginPx).coerceAtLeast(marginPx)
    val clampedX = rawOffsetX.coerceIn(marginPx, maxX)

    val rawOffsetY = anchorY - estimatedH * 0.5f
    val maxY = (plotHeightPx - estimatedH - marginPx).coerceAtLeast(marginPx)
    val clampedY = rawOffsetY.coerceIn(marginPx, maxY)

    val tooltipShape = RoundedCornerShape(12.dp)
    Box(
        modifier = modifier
            .offset { IntOffset(clampedX.roundToInt(), clampedY.roundToInt()) }
            .onSizeChanged { tooltipSize = it }
            .widthIn(min = 136.dp, max = 188.dp)
            .shadow(elevation = 6.dp, shape = tooltipShape, clip = false)
            .background(
                color = style.tooltipContainerColor,
                shape = tooltipShape
            )
            .border(
                width = 1.dp,
                color = accentColor.copy(alpha = 0.45f),
                shape = tooltipShape
            )
            .testTag("candlestick_chart_crosshair_tooltip")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = timestampLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Medium,
                        fontFamily = FontFamily.Monospace
                    ),
                    color = style.axisTextColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("candlestick_chart_tooltip_timestamp")
                )
                Text(
                    text = pctLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    ),
                    color = accentColor,
                    maxLines = 1
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.candlestick_chart_tooltip_price_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = style.axisTextColor
                )
                Text(
                    text = priceLabel,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp
                    ),
                    color = style.primaryTextColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("candlestick_chart_tooltip_price")
                )
            }

            Text(
                text = "O ${priceFormatter(bar.open)}  H ${priceFormatter(bar.high)}",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp
                ),
                color = style.axisTextColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "L ${priceFormatter(bar.low)}  C ${priceFormatter(bar.close)}",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp
                ),
                color = style.axisTextColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (showVolume && bar.volume > 0L) {
                Text(
                    text = "${stringResource(R.string.candlestick_chart_volume_label)} ${volumeFormatter(bar.volume)}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Medium,
                        fontSize = 10.sp
                    ),
                    color = accentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("candlestick_chart_tooltip_volume")
                )
            }
            if (showRsi && rsiValue != null && rsiValue.isFinite()) {
                val rsiTint = when {
                    rsiValue >= rsiOverbought.toDouble() -> style.rsiOverboughtColor.takeIf { it != androidx.compose.ui.graphics.Color.Unspecified } ?: style.bearishColor
                    rsiValue <= rsiOversold.toDouble() -> style.rsiOversoldColor.takeIf { it != androidx.compose.ui.graphics.Color.Unspecified } ?: style.bullishColor
                    else -> style.rsiLineColor
                }
                Text(
                    text = "${stringResource(R.string.candlestick_chart_rsi_label, rsiPeriod)} ${String.format(Locale.US, "%.1f", rsiValue)}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Medium,
                        fontSize = 10.sp
                    ),
                    color = rsiTint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("candlestick_chart_tooltip_rsi")
                )
            }
        }
    }
}
