package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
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
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Projection metrics for the secondary volume bar chart layer, aligned 1:1 with the visible OHLC
 * window of [CandlestickChart].
 */
@Immutable
internal data class VolumeLayerMetrics(
    val visibleRange: IntRange,
    val startFloat: Float,
    val endFloat: Float,
    val maxVolume: Long,
    val averageVolume: Long,
    val topPadPx: Float,
    val volumeBottomYPx: Float,
    val volumePlotHeightPx: Float
) {
    val visibleCount: Float get() = (endFloat - startFloat).coerceAtLeast(1f)

    fun barCenterX(index: Int, plotWidthPx: Float): Float =
        ((index.toFloat() + 0.5f - startFloat) / visibleCount) * plotWidthPx

    fun volumeToBarHeight(volume: Long, minPositiveBarPx: Float = 1.5f): Float {
        if (volume <= 0L || maxVolume <= 0L || volumePlotHeightPx <= 1f) return 0f
        val ratio = (volume.toDouble() / maxVolume.toDouble()).toFloat().coerceIn(0f, 1f)
        return (ratio * volumePlotHeightPx).coerceAtLeast(minPositiveBarPx)
    }

    fun volumeToY(volume: Long): Float {
        val h = volumeToBarHeight(volume, minPositiveBarPx = 0f)
        return (volumeBottomYPx - h).coerceIn(topPadPx, volumeBottomYPx)
    }
}

internal fun computeVolumeLayerMetrics(
    data: List<OhlcData>,
    state: CandlestickChartState,
    canvasHeightPx: Float,
    bottomAxisPx: Float,
    topPadPx: Float
): VolumeLayerMetrics? {
    if (data.isEmpty() || canvasHeightPx <= 1f) return null
    val visibleRange = state.visibleIndexRange()
    if (visibleRange.isEmpty()) return null

    val (startFloat, endFloat) = state.visibleFloatWindow()
    val lastValidIdx = minOf(visibleRange.last, data.lastIndex)
    val firstValidIdx = visibleRange.first.coerceIn(0, lastValidIdx)

    var maxVol = 0L
    var sumVol = 0L
    var count = 0
    for (i in firstValidIdx..lastValidIdx) {
        val v = data[i].volume.coerceAtLeast(0L)
        if (v > maxVol) maxVol = v
        sumVol += v
        count++
    }
    val avgVol = if (count > 0) sumVol / count else 0L

    val volumeBottomY = (canvasHeightPx - bottomAxisPx).coerceAtLeast(topPadPx + 8f)
    val volumePlotHeight = (volumeBottomY - topPadPx).coerceAtLeast(1f)

    return VolumeLayerMetrics(
        visibleRange = firstValidIdx..lastValidIdx,
        startFloat = startFloat,
        endFloat = endFloat,
        maxVolume = maxVol,
        averageVolume = avgVol,
        topPadPx = topPadPx,
        volumeBottomYPx = volumeBottomY,
        volumePlotHeightPx = volumePlotHeight
    )
}

/**
 * Formats trading volume into compact financial notation (`1.42B`, `24.8M`, `310.5K`, `950`).
 */
internal fun defaultFinancialVolumeFormat(volume: Long): String {
    val safe = volume.coerceAtLeast(0L)
    return when {
        safe >= 1_000_000_000L -> String.format(Locale.US, "%.2fB", safe / 1_000_000_000.0)
        safe >= 1_000_000L -> String.format(Locale.US, "%.2fM", safe / 1_000_000.0)
        safe >= 1_000L -> String.format(Locale.US, "%.1fK", safe / 1_000.0)
        else -> safe.toString()
    }
}

/**
 * Secondary financial chart layer rendered below the primary candlesticks that displays per-candle
 * trading volume as vertical bars, synchronized 1:1 with horizontal scrolling, focal pinch-to-zoom,
 * crosshair selection, right Y-axis volume scale, and bottom X-axis timestamps.
 */
@Composable
internal fun CandlestickVolumeLayer(
    data: List<OhlcData>,
    state: CandlestickChartState,
    style: CandlestickChartStyle,
    activeCrosshair: CrosshairPoint?,
    activeBar: OhlcData?,
    volumeHeight: Dp,
    volumeFormatter: (Long) -> String,
    timeFormatter: (OhlcData) -> String,
    onBarTapSelect: (Int, OhlcData) -> Unit,
    onViewportGestureStart: () -> Unit,
    showBottomAxis: Boolean = true,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()
    val gridDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f) }
    val crosshairDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f) }
    val axisTextStyle = remember(style.axisTextColor) {
        TextStyle(
            color = style.axisTextColor,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            fontFamily = FontFamily.Monospace
        )
    }
    val pillTextStyle = remember(style.pricePillTextColor) {
        TextStyle(
            color = style.pricePillTextColor,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.Monospace
        )
    }

    val visibleRange = state.visibleIndexRange()
    val visibleAverageVolume = remember(data, visibleRange.first, visibleRange.last) {
        if (data.isEmpty() || visibleRange.isEmpty()) {
            0L
        } else {
            val first = visibleRange.first.coerceIn(0, data.lastIndex)
            val last = visibleRange.last.coerceIn(first, data.lastIndex)
            var sum = 0L
            for (i in first..last) {
                sum += data[i].volume.coerceAtLeast(0L)
            }
            sum / (last - first + 1).coerceAtLeast(1)
        }
    }

    val headerBar = activeCrosshair?.bar ?: activeBar ?: data.lastOrNull()
    val isHeaderBullish = (headerBar?.close ?: 0.0) >= (headerBar?.open ?: 0.0)
    val headerVolColor = if (isHeaderBullish) style.bullishColor else style.bearishColor
    val volumeCanvasCd = stringResource(R.string.candlestick_chart_volume_canvas_cd)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("candlestick_chart_volume_layer"),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        HorizontalDivider(
            thickness = 1.dp,
            color = style.borderColor.copy(alpha = 0.7f)
        )

        // Compact secondary layer header showing active bar volume & visible average volume
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp)
                .testTag("candlestick_chart_volume_header"),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.candlestick_chart_volume_label),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp
                ),
                color = style.axisTextColor
            )
            Text(
                text = headerBar?.let { volumeFormatter(it.volume) } ?: "0",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp
                ),
                color = headerVolColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("candlestick_chart_volume_value")
            )
            if (visibleAverageVolume > 0L) {
                Text(
                    text = "${stringResource(R.string.candlestick_chart_volume_avg_label)} ${volumeFormatter(visibleAverageVolume)}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp
                    ),
                    color = style.axisTextColor.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        val volumeGestureModifier = Modifier
            .fillMaxWidth()
            .height(volumeHeight)
            .semantics { contentDescription = volumeCanvasCd }
            .testTag("candlestick_chart_volume_canvas")
            .pointerInput(data, style.rightAxisWidth) {
                val rightAxisPx = style.rightAxisWidth.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val plotWidth = (size.width - rightAxisPx.coerceAtMost(size.width * 0.35f)).coerceAtLeast(1f)
                    val touchSlop = viewConfiguration.touchSlop
                    var totalDragX = 0f
                    var totalDragY = 0f
                    var isHorizontalPanLocked = false
                    var isMultiTouch = false

                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty()) break

                        if (pressed.size >= 2) {
                            isMultiTouch = true
                            onViewportGestureStart()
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
                            val change = pressed.first()
                            val dx = change.position.x - change.previousPosition.x
                            val dy = change.position.y - change.previousPosition.y
                            totalDragX += dx
                            totalDragY += dy
                            if (!isHorizontalPanLocked) {
                                if (abs(totalDragX) > touchSlop && abs(totalDragX) > abs(totalDragY) * 1.15f) {
                                    isHorizontalPanLocked = true
                                    onViewportGestureStart()
                                } else if (abs(totalDragY) > touchSlop && abs(totalDragY) > abs(totalDragX)) {
                                    break
                                }
                            }
                            if (isHorizontalPanLocked) {
                                state.scrollByPixels(dx, plotWidth)
                                if (change.positionChanged()) change.consume()
                            }
                        }
                    }

                    if (!isMultiTouch && !isHorizontalPanLocked &&
                        abs(totalDragX) <= touchSlop && abs(totalDragY) <= touchSlop
                    ) {
                        val (startF, endF) = state.visibleFloatWindow()
                        val visibleCount = (endF - startF).coerceAtLeast(1f)
                        val relX = (down.position.x / plotWidth).coerceIn(0f, 1f)
                        val barIdx = floor(startF + relX * visibleCount).toInt().coerceIn(0, data.lastIndex)
                        onBarTapSelect(barIdx, data[barIdx])
                    }
                }
            }

        Canvas(modifier = volumeGestureModifier) {
            val rightAxisPx = style.rightAxisWidth.toPx().coerceAtMost(size.width * 0.35f)
            val bottomAxisPx = if (showBottomAxis) {
                style.bottomAxisHeight.toPx().coerceAtMost(size.height * 0.42f)
            } else {
                0f
            }
            val plotWidth = (size.width - rightAxisPx).coerceAtLeast(1f)
            val topPadPx = 4.dp.toPx()

            val metrics = computeVolumeLayerMetrics(
                data = data,
                state = state,
                canvasHeightPx = size.height,
                bottomAxisPx = bottomAxisPx,
                topPadPx = topPadPx
            ) ?: return@Canvas

            val slotWidth = plotWidth / metrics.visibleCount
            val barWidth = (slotWidth * style.bodyWidthFraction).coerceIn(2.dp.toPx(), 26.dp.toPx())
            val cornerPx = style.candleCornerRadius.toPx().coerceAtMost(barWidth * 0.35f)
            val minBarPx = 1.5.dp.toPx()

            // 1. Subtle horizontal baseline & mid-level gridline
            val midY = metrics.topPadPx + metrics.volumePlotHeightPx * 0.5f
            drawLine(
                color = style.gridColor.copy(alpha = 0.65f),
                start = Offset(0f, midY),
                end = Offset(plotWidth, midY),
                strokeWidth = 1f,
                pathEffect = gridDashEffect
            )
            drawLine(
                color = style.gridColor,
                start = Offset(0f, metrics.volumeBottomYPx),
                end = Offset(plotWidth, metrics.volumeBottomYPx),
                strokeWidth = 1f
            )

            // 2. Clipped vertical volume bars synchronized 1:1 with candlesticks
            val visibleCrosshair = activeCrosshair?.takeIf { it.barIndex in metrics.visibleRange }
            clipRect(left = 0f, top = 0f, right = plotWidth, bottom = metrics.volumeBottomYPx) {
                for (i in metrics.visibleRange) {
                    val bar = data[i]
                    val barH = metrics.volumeToBarHeight(bar.volume, minPositiveBarPx = minBarPx)
                    if (barH <= 0f) continue

                    val cx = metrics.barCenterX(i, plotWidth)
                    val isBullish = bar.close >= bar.open
                    val isHighlighted = visibleCrosshair?.barIndex == i
                    val baseColor = when {
                        isHighlighted && isBullish -> style.bullishColor
                        isHighlighted && !isBullish -> style.bearishColor
                        isBullish -> style.volumeBullishColor
                        else -> style.volumeBearishColor
                    }
                    val topY = (metrics.volumeBottomYPx - barH).coerceAtLeast(metrics.topPadPx)
                    val brush = Brush.verticalGradient(
                        colors = listOf(
                            baseColor,
                            baseColor.copy(alpha = (baseColor.alpha * 0.55f).coerceIn(0.12f, 1f))
                        ),
                        startY = topY,
                        endY = metrics.volumeBottomYPx
                    )
                    drawRoundRect(
                        brush = brush,
                        topLeft = Offset(cx - barWidth / 2f, topY),
                        size = Size(barWidth, barH),
                        cornerRadius = CornerRadius(cornerPx, cornerPx)
                    )
                }

                // Average volume dashed reference line across visible window
                if (metrics.averageVolume > 0L) {
                    val avgY = metrics.volumeToY(metrics.averageVolume)
                    drawLine(
                        color = style.axisTextColor.copy(alpha = 0.45f),
                        start = Offset(0f, avgY),
                        end = Offset(plotWidth, avgY),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = gridDashEffect
                    )
                }

                // Crosshair vertical guide line aligned with candlestick crosshair above
                if (visibleCrosshair != null) {
                    val selX = metrics.barCenterX(visibleCrosshair.barIndex, plotWidth)
                    drawLine(
                        color = style.crosshairColor,
                        start = Offset(selX, 0f),
                        end = Offset(selX, metrics.volumeBottomYPx),
                        strokeWidth = 1.1.dp.toPx(),
                        pathEffect = crosshairDashEffect
                    )
                }
            }

            // 3. Right Y-axis volume scale (max & mid) + active crosshair volume pill
            if (metrics.maxVolume > 0L) {
                val maxLabel = textMeasurer.measure(volumeFormatter(metrics.maxVolume), axisTextStyle)
                drawText(
                    textLayoutResult = maxLabel,
                    topLeft = Offset(plotWidth + 6.dp.toPx(), metrics.topPadPx)
                )
                val midVol = metrics.maxVolume / 2L
                if (midVol > 0L && metrics.volumePlotHeightPx >= maxLabel.size.height * 2.2f) {
                    val midLabel = textMeasurer.measure(volumeFormatter(midVol), axisTextStyle)
                    val midLabelY = (midY - midLabel.size.height / 2f)
                        .coerceIn(metrics.topPadPx + maxLabel.size.height, (metrics.volumeBottomYPx - midLabel.size.height).coerceAtLeast(metrics.topPadPx))
                    drawText(
                        textLayoutResult = midLabel,
                        topLeft = Offset(plotWidth + 6.dp.toPx(), midLabelY)
                    )
                }
            }

            if (visibleCrosshair != null) {
                val volVal = visibleCrosshair.bar.volume
                val volY = metrics.volumeToY(volVal)
                val pillColor = if (visibleCrosshair.bar.close >= visibleCrosshair.bar.open) {
                    style.bullishColor
                } else {
                    style.bearishColor
                }
                val pillLayout = textMeasurer.measure(volumeFormatter(volVal), pillTextStyle)
                val pillH = pillLayout.size.height + 4.dp.toPx()
                val pillTop = (volY - pillH / 2f)
                    .coerceIn(0f, (metrics.volumeBottomYPx - pillH).coerceAtLeast(0f))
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
            }

            // 4. Unified bottom X-axis timestamps (rendered here when volume is the bottom-most layer)
            if (showBottomAxis) {
                val maxTicks = (plotWidth / 72.dp.toPx()).roundToInt().coerceIn(2, 6)
                val visibleSpanBars = (metrics.visibleRange.last - metrics.visibleRange.first).coerceAtLeast(1)
                val tickStep = max(1, (visibleSpanBars / maxTicks).coerceAtLeast(1))
                var lastRightEdge = -100f
                var idx = metrics.visibleRange.first
                while (idx <= metrics.visibleRange.last) {
                    val cx = metrics.barCenterX(idx, plotWidth)
                    if (cx in 0f..plotWidth) {
                        val txt = timeFormatter(data[idx])
                        val measured = textMeasurer.measure(txt, axisTextStyle)
                        val left = (cx - measured.size.width / 2f)
                            .coerceIn(0f, (plotWidth - measured.size.width).coerceAtLeast(0f))
                        if (left > lastRightEdge + 8.dp.toPx()) {
                            drawText(
                                textLayoutResult = measured,
                                topLeft = Offset(left, metrics.volumeBottomYPx + 5.dp.toPx())
                            )
                            lastRightEdge = left + measured.size.width
                        }
                    }
                    idx += tickStep
                }

                // 5. Highlighted bottom X-axis timestamp pill under active crosshair
                if (visibleCrosshair != null) {
                    val cx = metrics.barCenterX(visibleCrosshair.barIndex, plotWidth)
                    val tsText = timeFormatter(visibleCrosshair.bar)
                    val tsMeasured = textMeasurer.measure(tsText, pillTextStyle)
                    val padX = 6.dp.toPx()
                    val tsPillW = tsMeasured.size.width + padX * 2f
                    val tsPillH = (bottomAxisPx - 4.dp.toPx()).coerceAtLeast(tsMeasured.size.height + 4.dp.toPx())
                    val tsLeft = (cx - tsPillW / 2f).coerceIn(0f, (plotWidth - tsPillW).coerceAtLeast(0f))
                    val pillColor = if (visibleCrosshair.bar.close >= visibleCrosshair.bar.open) {
                        style.bullishColor
                    } else {
                        style.bearishColor
                    }
                    drawRoundRect(
                        color = pillColor,
                        topLeft = Offset(tsLeft, metrics.volumeBottomYPx + 2.dp.toPx()),
                        size = Size(tsPillW, tsPillH),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                    )
                    drawText(
                        textLayoutResult = tsMeasured,
                        topLeft = Offset(
                            tsLeft + padX,
                            metrics.volumeBottomYPx + 2.dp.toPx() + (tsPillH - tsMeasured.size.height) / 2f
                        )
                    )
                }
            }
        }
    }
}
