package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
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
 * Projection metrics for the Relative Strength Index (RSI) sub-panel, synchronized 1:1 horizontally
 * with the candlestick and volume layers of [CandlestickChart] and vertically mapped to `[0..100]`.
 */
@Immutable
internal data class RsiLayerMetrics(
    val visibleRange: IntRange,
    val startFloat: Float,
    val endFloat: Float,
    val overboughtThreshold: Float,
    val oversoldThreshold: Float,
    val topPadPx: Float,
    val rsiBottomYPx: Float,
    val rsiPlotHeightPx: Float
) {
    val visibleCount: Float get() = (endFloat - startFloat).coerceAtLeast(1f)

    fun barCenterX(index: Int, plotWidthPx: Float): Float =
        ((index.toFloat() + 0.5f - startFloat) / visibleCount) * plotWidthPx

    fun rsiToY(rsiValue: Double): Float {
        if (!rsiValue.isFinite() || rsiPlotHeightPx <= 1f) return topPadPx + rsiPlotHeightPx * 0.5f
        val norm = (rsiValue.coerceIn(0.0, 100.0) / 100.0).toFloat()
        return (topPadPx + (1f - norm) * rsiPlotHeightPx).coerceIn(topPadPx, rsiBottomYPx)
    }

    fun yToRsi(yPx: Float): Double {
        if (!yPx.isFinite() || rsiPlotHeightPx <= 1f) return 50.0
        val clamped = yPx.coerceIn(topPadPx, rsiBottomYPx)
        val norm = ((clamped - topPadPx) / rsiPlotHeightPx).toDouble().coerceIn(0.0, 1.0)
        return ((1.0 - norm) * 100.0).coerceIn(0.0, 100.0)
    }

    val overboughtYPx: Float get() = rsiToY(overboughtThreshold.toDouble())
    val midlineYPx: Float get() = rsiToY(50.0)
    val oversoldYPx: Float get() = rsiToY(oversoldThreshold.toDouble())
}

/**
 * Computes Wilder's Smoothed Relative Strength Index (RSI) in O(N) time over [OhlcData] closes.
 * Values are strictly bounded within `[0.0, 100.0]` with full NaN/Infinity/flat-price guards.
 */
internal fun computeOhlcRsiSeries(
    data: List<OhlcData>,
    period: Int = 14
): DoubleArray {
    val n = data.size
    if (n == 0) return DoubleArray(0)
    val p = period.coerceIn(2, 100)
    val out = DoubleArray(n) { 50.0 }
    if (n == 1) return out

    var avgGain = 0.0
    var avgLoss = 0.0
    for (i in 1 until n) {
        val prevClose = data[i - 1].close
        val currClose = data[i].close
        val delta = if (prevClose.isFinite() && currClose.isFinite()) currClose - prevClose else 0.0
        val gain = if (delta > 0.0) delta else 0.0
        val loss = if (delta < 0.0) -delta else 0.0
        if (i <= p) {
            avgGain += gain
            avgLoss += loss
            if (i == p) {
                avgGain /= p.toDouble()
                avgLoss /= p.toDouble()
                out[i] = rsiFromWilderAverages(avgGain, avgLoss)
            } else {
                out[i] = rsiFromWilderAverages(avgGain / i.toDouble(), avgLoss / i.toDouble())
            }
        } else {
            avgGain = ((avgGain * (p - 1)) + gain) / p.toDouble()
            avgLoss = ((avgLoss * (p - 1)) + loss) / p.toDouble()
            out[i] = rsiFromWilderAverages(avgGain, avgLoss)
        }
    }
    out[0] = out.getOrNull(1)?.takeIf { it.isFinite() } ?: 50.0
    return out
}

private fun rsiFromWilderAverages(avgGain: Double, avgLoss: Double): Double {
    if (!avgGain.isFinite() || !avgLoss.isFinite()) return 50.0
    if (avgLoss <= 1e-12 && avgGain <= 1e-12) return 50.0
    if (avgLoss <= 1e-12) return 100.0
    val rs = avgGain / avgLoss
    return (100.0 - (100.0 / (1.0 + rs))).coerceIn(0.0, 100.0)
}

internal fun computeRsiLayerMetrics(
    dataSize: Int,
    state: CandlestickChartState,
    canvasHeightPx: Float,
    bottomAxisPx: Float,
    topPadPx: Float,
    overboughtThreshold: Float,
    oversoldThreshold: Float
): RsiLayerMetrics? {
    if (dataSize <= 0 || canvasHeightPx <= 1f) return null
    val visibleRange = state.visibleIndexRange()
    if (visibleRange.isEmpty()) return null

    val (startFloat, endFloat) = state.visibleFloatWindow()
    val lastValidIdx = minOf(visibleRange.last, dataSize - 1)
    val firstValidIdx = visibleRange.first.coerceIn(0, lastValidIdx)

    val safeOversold = oversoldThreshold.coerceIn(5f, 45f)
    val safeOverbought = overboughtThreshold.coerceIn((safeOversold + 5f).coerceAtMost(95f), 95f)

    val rsiBottomY = (canvasHeightPx - bottomAxisPx).coerceAtLeast(topPadPx + 12f)
    val rsiPlotHeight = (rsiBottomY - topPadPx).coerceAtLeast(1f)

    return RsiLayerMetrics(
        visibleRange = firstValidIdx..lastValidIdx,
        startFloat = startFloat,
        endFloat = endFloat,
        overboughtThreshold = safeOverbought,
        oversoldThreshold = safeOversold,
        topPadPx = topPadPx,
        rsiBottomYPx = rsiBottomY,
        rsiPlotHeightPx = rsiPlotHeight
    )
}

/**
 * Relative Strength Index (RSI) oscillator sub-panel rendered below the volume bars in
 * [CandlestickChart], synchronized 1:1 with horizontal pan, focal pinch-to-zoom, crosshair
 * inspection, configurable overbought/oversold thresholds, right Y-axis scale, and optional
 * unified bottom X-axis timestamps.
 */
@Composable
internal fun CandlestickRsiLayer(
    data: List<OhlcData>,
    rsiValues: DoubleArray,
    state: CandlestickChartState,
    style: CandlestickChartStyle,
    activeCrosshair: CrosshairPoint?,
    rsiPeriod: Int,
    overboughtThreshold: Float,
    oversoldThreshold: Float,
    rsiHeight: Dp,
    showBottomAxis: Boolean,
    timeFormatter: (OhlcData) -> String,
    onBarTapSelect: (Int, OhlcData) -> Unit,
    onViewportGestureStart: () -> Unit,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()
    val safeOversold = oversoldThreshold.coerceIn(5f, 45f)
    val safeOverbought = overboughtThreshold.coerceIn((safeOversold + 5f).coerceAtMost(95f), 95f)
    val safePeriod = rsiPeriod.coerceIn(2, 100)

    val rsiLineColor = style.rsiLineColor
    val overboughtColor = style.rsiOverboughtColor.takeIf { it != Color.Unspecified } ?: style.bearishColor
    val oversoldColor = style.rsiOversoldColor.takeIf { it != Color.Unspecified } ?: style.bullishColor
    val zoneFillColor = style.rsiZoneFillColor.takeIf { it != Color.Unspecified } ?: rsiLineColor.copy(alpha = 0.08f)

    val thresholdDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(6f, 5f), 0f) }
    val midlineDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(4f, 6f), 0f) }
    val crosshairDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f) }

    val axisTextStyle = remember(style.axisTextColor) {
        TextStyle(
            color = style.axisTextColor,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            fontFamily = FontFamily.Monospace
        )
    }
    val overboughtAxisTextStyle = remember(overboughtColor) {
        TextStyle(
            color = overboughtColor.copy(alpha = 0.9f),
            fontSize = 9.5.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.Monospace
        )
    }
    val oversoldAxisTextStyle = remember(oversoldColor) {
        TextStyle(
            color = oversoldColor.copy(alpha = 0.9f),
            fontSize = 9.5.sp,
            fontWeight = FontWeight.SemiBold,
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

    val activeIdx = activeCrosshair?.barIndex?.takeIf { it in rsiValues.indices }
        ?: state.selectedIndex?.takeIf { it in rsiValues.indices }
        ?: rsiValues.lastIndex.takeIf { it >= 0 }
    val activeRsi = activeIdx?.let { rsiValues[it] }?.takeIf { it.isFinite() } ?: 50.0
    val isOverbought = activeRsi >= safeOverbought.toDouble()
    val isOversold = activeRsi <= safeOversold.toDouble()
    val activeRsiColor = when {
        isOverbought -> overboughtColor
        isOversold -> oversoldColor
        else -> rsiLineColor
    }

    val rsiCanvasCd = stringResource(R.string.candlestick_chart_rsi_canvas_cd)
    val rsiHeaderLabel = stringResource(R.string.candlestick_chart_rsi_label, safePeriod)
    val obShortLabel = stringResource(R.string.candlestick_chart_rsi_overbought_short)
    val osShortLabel = stringResource(R.string.candlestick_chart_rsi_oversold_short)
    val thresholdsSummary = stringResource(
        R.string.candlestick_chart_rsi_thresholds_label,
        safeOverbought.roundToInt(),
        safeOversold.roundToInt()
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("candlestick_chart_rsi_layer"),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        HorizontalDivider(
            thickness = 1.dp,
            color = style.borderColor.copy(alpha = 0.7f)
        )

        // Compact RSI sub-panel header showing period, live/inspected value, zone state & thresholds
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp)
                .testTag("candlestick_chart_rsi_header"),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = rsiHeaderLabel,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp
                ),
                color = style.axisTextColor,
                modifier = Modifier.testTag("candlestick_chart_rsi_label")
            )
            Text(
                text = String.format(Locale.US, "%.1f", activeRsi),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp
                ),
                color = activeRsiColor,
                maxLines = 1,
                modifier = Modifier.testTag("candlestick_chart_rsi_value")
            )
            if (isOverbought || isOversold) {
                Text(
                    text = if (isOverbought) obShortLabel else osShortLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.sp
                    ),
                    color = activeRsiColor,
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(activeRsiColor.copy(alpha = 0.14f))
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                        .testTag("candlestick_chart_rsi_zone_badge")
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = thresholdsSummary,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.5.sp
                ),
                color = style.axisTextColor.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("candlestick_chart_rsi_thresholds_label")
            )
        }

        val rsiGestureModifier = Modifier
            .fillMaxWidth()
            .height(rsiHeight)
            .semantics { contentDescription = rsiCanvasCd }
            .testTag("candlestick_chart_rsi_canvas")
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
                        abs(totalDragX) <= touchSlop && abs(totalDragY) <= touchSlop &&
                        data.isNotEmpty()
                    ) {
                        val (startF, endF) = state.visibleFloatWindow()
                        val visibleCount = (endF - startF).coerceAtLeast(1f)
                        val relX = (down.position.x / plotWidth).coerceIn(0f, 1f)
                        val barIdx = floor(startF + relX * visibleCount).toInt().coerceIn(0, data.lastIndex)
                        onBarTapSelect(barIdx, data[barIdx])
                    }
                }
            }

        Canvas(modifier = rsiGestureModifier) {
            val rightAxisPx = style.rightAxisWidth.toPx().coerceAtMost(size.width * 0.35f)
            val bottomAxisPx = if (showBottomAxis) {
                style.bottomAxisHeight.toPx().coerceAtMost(size.height * 0.42f)
            } else {
                0f
            }
            val plotWidth = (size.width - rightAxisPx).coerceAtLeast(1f)
            val topPadPx = 5.dp.toPx()

            val metrics = computeRsiLayerMetrics(
                dataSize = data.size,
                state = state,
                canvasHeightPx = size.height,
                bottomAxisPx = bottomAxisPx,
                topPadPx = topPadPx,
                overboughtThreshold = safeOverbought,
                oversoldThreshold = safeOversold
            ) ?: return@Canvas

            val obY = metrics.overboughtYPx
            val midY = metrics.midlineYPx
            val osY = metrics.oversoldYPx

            // 1. Overbought, neutral channel, and oversold subtle background bands
            clipRect(left = 0f, top = 0f, right = plotWidth, bottom = metrics.rsiBottomYPx) {
                if (obY > metrics.topPadPx) {
                    drawRect(
                        color = overboughtColor.copy(alpha = 0.06f),
                        topLeft = Offset(0f, metrics.topPadPx),
                        size = Size(plotWidth, (obY - metrics.topPadPx).coerceAtLeast(0f))
                    )
                }
                drawRect(
                    color = zoneFillColor,
                    topLeft = Offset(0f, obY),
                    size = Size(plotWidth, (osY - obY).coerceAtLeast(1f))
                )
                if (metrics.rsiBottomYPx > osY) {
                    drawRect(
                        color = oversoldColor.copy(alpha = 0.06f),
                        topLeft = Offset(0f, osY),
                        size = Size(plotWidth, (metrics.rsiBottomYPx - osY).coerceAtLeast(0f))
                    )
                }

                // 2. Configurable overbought, midline (50), oversold, and bottom border lines
                drawLine(
                    color = overboughtColor.copy(alpha = 0.72f),
                    start = Offset(0f, obY),
                    end = Offset(plotWidth, obY),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = thresholdDashEffect
                )
                drawLine(
                    color = style.gridColor.copy(alpha = 0.8f),
                    start = Offset(0f, midY),
                    end = Offset(plotWidth, midY),
                    strokeWidth = 0.85.dp.toPx(),
                    pathEffect = midlineDashEffect
                )
                drawLine(
                    color = oversoldColor.copy(alpha = 0.72f),
                    start = Offset(0f, osY),
                    end = Offset(plotWidth, osY),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = thresholdDashEffect
                )
                drawLine(
                    color = style.gridColor,
                    start = Offset(0f, metrics.rsiBottomYPx),
                    end = Offset(plotWidth, metrics.rsiBottomYPx),
                    strokeWidth = 1f
                )

                // 3. Smooth RSI indicator polyline aligned 1:1 with visible candlesticks
                val rsiPath = Path()
                var started = false
                var lastX = 0f
                var lastY = midY
                val drawStart = (metrics.visibleRange.first - 1).coerceAtLeast(0)
                val drawEnd = (metrics.visibleRange.last + 1).coerceAtMost(rsiValues.lastIndex)
                for (i in drawStart..drawEnd) {
                    if (i !in rsiValues.indices) continue
                    val v = rsiValues[i]
                    if (!v.isFinite()) continue
                    val cx = metrics.barCenterX(i, plotWidth)
                    val cy = metrics.rsiToY(v)
                    if (!started) {
                        rsiPath.moveTo(cx, cy)
                        started = true
                    } else {
                        rsiPath.lineTo(cx, cy)
                    }
                    if (i in metrics.visibleRange) {
                        lastX = cx
                        lastY = cy
                    }
                }
                if (started) {
                    drawPath(
                        path = rsiPath,
                        color = rsiLineColor,
                        style = Stroke(
                            width = 1.75.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                }

                // 4. Crosshair vertical guide & RSI reticle dot aligned with candlesticks/volume
                val visibleCrosshair = activeCrosshair?.takeIf { it.barIndex in metrics.visibleRange }
                if (visibleCrosshair != null && visibleCrosshair.barIndex in rsiValues.indices) {
                    val selX = metrics.barCenterX(visibleCrosshair.barIndex, plotWidth)
                    val selRsi = rsiValues[visibleCrosshair.barIndex]
                    val selY = metrics.rsiToY(selRsi)
                    val selColor = when {
                        selRsi >= safeOverbought.toDouble() -> overboughtColor
                        selRsi <= safeOversold.toDouble() -> oversoldColor
                        else -> rsiLineColor
                    }
                    drawLine(
                        color = style.crosshairColor,
                        start = Offset(selX, 0f),
                        end = Offset(selX, metrics.rsiBottomYPx),
                        strokeWidth = 1.1.dp.toPx(),
                        pathEffect = crosshairDashEffect
                    )
                    drawLine(
                        color = selColor.copy(alpha = 0.45f),
                        start = Offset(0f, selY),
                        end = Offset(plotWidth, selY),
                        strokeWidth = 0.9.dp.toPx(),
                        pathEffect = crosshairDashEffect
                    )
                    drawCircle(
                        color = selColor.copy(alpha = 0.25f),
                        radius = 6.5.dp.toPx(),
                        center = Offset(selX, selY)
                    )
                    drawCircle(
                        color = selColor,
                        radius = 3.dp.toPx(),
                        center = Offset(selX, selY)
                    )
                } else if (started && metrics.visibleRange.last == rsiValues.lastIndex) {
                    drawCircle(
                        color = activeRsiColor,
                        radius = 2.6.dp.toPx(),
                        center = Offset(lastX, lastY)
                    )
                }
            }

            // 5. Right Y-axis configurable threshold scale (OB / 50 / OS) & active RSI pill
            val obText = textMeasurer.measure(safeOverbought.roundToInt().toString(), overboughtAxisTextStyle)
            val osText = textMeasurer.measure(safeOversold.roundToInt().toString(), oversoldAxisTextStyle)
            val obLabelY = (obY - obText.size.height / 2f)
                .coerceIn(0f, (metrics.rsiBottomYPx - obText.size.height).coerceAtLeast(0f))
            val osLabelY = (osY - osText.size.height / 2f)
                .coerceIn(0f, (metrics.rsiBottomYPx - osText.size.height).coerceAtLeast(0f))
            drawText(
                textLayoutResult = obText,
                topLeft = Offset(plotWidth + 6.dp.toPx(), obLabelY)
            )
            if (osLabelY - (obLabelY + obText.size.height) >= 4f) {
                drawText(
                    textLayoutResult = osText,
                    topLeft = Offset(plotWidth + 6.dp.toPx(), osLabelY)
                )
            }
            val midText = textMeasurer.measure("50", axisTextStyle)
            val midLabelY = (midY - midText.size.height / 2f)
            if (midLabelY > obLabelY + obText.size.height + 2f &&
                midLabelY + midText.size.height < osLabelY - 2f
            ) {
                drawText(
                    textLayoutResult = midText,
                    topLeft = Offset(plotWidth + 6.dp.toPx(), midLabelY)
                )
            }

            val visibleCrosshair = activeCrosshair?.takeIf { it.barIndex in metrics.visibleRange }
            if (visibleCrosshair != null && visibleCrosshair.barIndex in rsiValues.indices) {
                val selRsi = rsiValues[visibleCrosshair.barIndex]
                val selY = metrics.rsiToY(selRsi)
                val pillColor = when {
                    selRsi >= safeOverbought.toDouble() -> overboughtColor
                    selRsi <= safeOversold.toDouble() -> oversoldColor
                    else -> rsiLineColor
                }
                val pillLayout = textMeasurer.measure(String.format(Locale.US, "%.1f", selRsi), pillTextStyle)
                val pillH = pillLayout.size.height + 4.dp.toPx()
                val pillTop = (selY - pillH / 2f)
                    .coerceIn(0f, (metrics.rsiBottomYPx - pillH).coerceAtLeast(0f))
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

            // 6. Unified bottom X-axis timestamps when RSI is the bottom-most chart panel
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
                                topLeft = Offset(left, metrics.rsiBottomYPx + 5.dp.toPx())
                            )
                            lastRightEdge = left + measured.size.width
                        }
                    }
                    idx += tickStep
                }

                // Highlighted bottom X-axis timestamp pill under active crosshair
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
                        topLeft = Offset(tsLeft, metrics.rsiBottomYPx + 2.dp.toPx()),
                        size = Size(tsPillW, tsPillH),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                    )
                    drawText(
                        textLayoutResult = tsMeasured,
                        topLeft = Offset(
                            tsLeft + padX,
                            metrics.rsiBottomYPx + 2.dp.toPx() + (tsPillH - tsMeasured.size.height) / 2f
                        )
                    )
                }
            }
        }
    }
}
