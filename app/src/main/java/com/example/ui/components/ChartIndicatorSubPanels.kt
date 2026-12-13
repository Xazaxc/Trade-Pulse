package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.AtrTrailingStopSeries
import com.example.domain.BollingerBandsSeries
import com.example.domain.MacdSeries
import com.example.domain.RsiSeries
import com.example.ui.theme.AppleAmber
import com.example.ui.theme.AppleGreen
import com.example.ui.theme.ApplePurple
import com.example.ui.theme.ApplePurpleDark
import com.example.ui.theme.AppleRed
import com.example.ui.theme.AppleSystemBlue
import com.example.ui.theme.TabularMonoTextStyle
import com.example.ui.theme.TradePulseTheme
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

/**
 * Draws Bollinger Bands (upper, middle SMA20, lower + subtle channel fill) directly on top
 * of the candlestick plot area using the caller's exact coordinate mapper.
 */
fun DrawScope.drawBollingerBandsOverlay(
    bollinger: BollingerBandsSeries,
    visibleRange: IntRange,
    plotLeft: Float,
    slotWidth: Float,
    yForPrice: (Double) -> Float,
    bandColor: Color = Color(0xFFAF52DE)
) {
    if (visibleRange.isEmpty() || bollinger.upper.isEmpty()) return
    val upperPath = Path()
    val midPath = Path()
    val lowerPath = Path()
    val fillPath = Path()
    val lowerPoints = ArrayList<Offset>(visibleRange.count())
    var started = false

    for (globalIdx in visibleRange) {
        if (globalIdx !in bollinger.upper.indices) continue
        val u = bollinger.upper[globalIdx]
        val m = bollinger.middle[globalIdx]
        val l = bollinger.lower[globalIdx]
        if (!u.isFinite() || !m.isFinite() || !l.isFinite()) continue
        val localIdx = globalIdx - visibleRange.first
        val cx = plotLeft + localIdx * slotWidth + slotWidth / 2f
        val uy = yForPrice(u)
        val my = yForPrice(m)
        val ly = yForPrice(l)
        if (!started) {
            upperPath.moveTo(cx, uy)
            midPath.moveTo(cx, my)
            lowerPath.moveTo(cx, ly)
            fillPath.moveTo(cx, uy)
            started = true
        } else {
            upperPath.lineTo(cx, uy)
            midPath.lineTo(cx, my)
            lowerPath.lineTo(cx, ly)
            fillPath.lineTo(cx, uy)
        }
        lowerPoints.add(Offset(cx, ly))
    }

    if (!started || lowerPoints.size < 2) return
    for (i in lowerPoints.lastIndex downTo 0) {
        fillPath.lineTo(lowerPoints[i].x, lowerPoints[i].y)
    }
    fillPath.close()

    drawPath(path = fillPath, color = bandColor.copy(alpha = 0.08f))
    drawPath(
        path = upperPath,
        color = bandColor.copy(alpha = 0.72f),
        style = Stroke(width = 1.15.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    drawPath(
        path = midPath,
        color = bandColor.copy(alpha = 0.55f),
        style = Stroke(
            width = 1.0.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f), 0f)
        )
    )
    drawPath(
        path = lowerPath,
        color = bandColor.copy(alpha = 0.72f),
        style = Stroke(width = 1.15.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
}

/**
 * Draws the ratcheting ATR Trailing Stop directly on top of the candlestick canvas,
 * coloring bullish stop support in green and bearish stop resistance in red.
 */
fun DrawScope.drawAtrTrailingStopOverlay(
    atrStop: AtrTrailingStopSeries,
    visibleRange: IntRange,
    plotLeft: Float,
    slotWidth: Float,
    yForPrice: (Double) -> Float,
    bullColor: Color = AppleGreen,
    bearColor: Color = AppleRed
) {
    if (visibleRange.isEmpty() || atrStop.stopValues.isEmpty()) return
    var prevX = Float.NaN
    var prevY = Float.NaN
    var prevBull = true
    val strokeW = 1.65.dp.toPx()

    for (globalIdx in visibleRange) {
        if (globalIdx !in atrStop.stopValues.indices) continue
        val stop = atrStop.stopValues[globalIdx]
        if (!stop.isFinite()) continue
        val isBull = atrStop.isBullishTrend[globalIdx]
        val localIdx = globalIdx - visibleRange.first
        val cx = plotLeft + localIdx * slotWidth + slotWidth / 2f
        val cy = yForPrice(stop)

        if (prevX.isFinite() && prevY.isFinite() && isBull == prevBull) {
            drawLine(
                color = (if (isBull) bullColor else bearColor).copy(alpha = 0.88f),
                start = Offset(prevX, prevY),
                end = Offset(cx, cy),
                strokeWidth = strokeW,
                cap = StrokeCap.Round
            )
        } else {
            drawCircle(
                color = if (isBull) bullColor else bearColor,
                radius = 2.6.dp.toPx(),
                center = Offset(cx, cy)
            )
        }
        prevX = cx
        prevY = cy
        prevBull = isBull
    }
}

/**
 * Synchronized RSI(14) sub-panel below the main candlestick chart with 70/30 overbought/oversold
 * zones and exact X-axis slot alignment.
 */
@Composable
fun CandlestickRsiSubPanel(
    rsiSeries: RsiSeries,
    visibleRange: IntRange,
    yAxisGutterDp: Dp,
    leftPadDp: Dp = 8.dp,
    inspectedGlobalIndex: Int? = null,
    modifier: Modifier = Modifier
) {
    val tpColors = TradePulseTheme.colors
    val purpleAccent = if (tpColors.isDark) com.example.ui.theme.ProChartRsiLine else Color(0xFF9333EA)
    val bullGreen = if (tpColors.isDark) com.example.ui.theme.ProChartBullish else com.example.ui.theme.AppleGreen
    val activeIdx = inspectedGlobalIndex?.takeIf { it in rsiSeries.values.indices }
        ?: visibleRange.last.takeIf { it in rsiSeries.values.indices }
    val latestRsi = activeIdx?.let { rsiSeries.values[it] }?.takeIf { it.isFinite() } ?: 50.0
    val rsiTint = when {
        latestRsi >= 70.0 -> tpColors.redAccent
        latestRsi <= 30.0 -> bullGreen
        else -> purpleAccent
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (tpColors.isDark) com.example.ui.theme.ProChartContainerBg else Color.White)
            .border(
                1.dp,
                if (tpColors.isDark) com.example.ui.theme.ProChartBorder else Color(0xFFE5E5EA),
                RoundedCornerShape(12.dp)
            )
            .padding(top = 6.dp, bottom = 4.dp)
            .testTag("chart_rsi_subpanel")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "RSI (14)",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    color = tpColors.textSecondary,
                    fontSize = 10.sp
                )
            )
            Text(
                text = String.format(Locale.US, "%.1f", latestRsi),
                style = TabularMonoTextStyle.copy(
                    fontWeight = FontWeight.ExtraBold,
                    color = rsiTint,
                    fontSize = 10.5.sp
                ),
                modifier = Modifier.testTag("chart_rsi_value")
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(68.dp)
        ) {
            val dashed = remember { PathEffect.dashPathEffect(floatArrayOf(5f, 5f), 0f) }
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp)
                    .semantics { contentDescription = "RSI 14 oscillator sub-panel" }
            ) {
                val count = visibleRange.count()
                if (count <= 0 || size.width < 32f) return@Canvas
                val plotLeft = leftPadDp.toPx()
                val plotRight = (size.width - yAxisGutterDp.toPx()).coerceAtLeast(plotLeft + 24f)
                val plotW = (plotRight - plotLeft).coerceAtLeast(1f)
                val topPad = 4.dp.toPx()
                val bottomPad = 4.dp.toPx()
                val plotH = (size.height - topPad - bottomPad).coerceAtLeast(12f)
                fun yForRsi(v: Double): Float {
                    val norm = (v.coerceIn(0.0, 100.0) / 100.0).toFloat()
                    return topPad + (1f - norm) * plotH
                }

                val y70 = yForRsi(70.0)
                val y50 = yForRsi(50.0)
                val y30 = yForRsi(30.0)

                // Shaded 30..70 neutral channel
                drawRect(
                    color = purpleAccent.copy(alpha = if (tpColors.isDark) 0.12f else 0.08f),
                    topLeft = Offset(plotLeft, y70),
                    size = Size(plotW, (y30 - y70).coerceAtLeast(1f))
                )
                drawLine(
                    color = AppleRed.copy(alpha = 0.65f),
                    start = Offset(plotLeft, y70),
                    end = Offset(plotRight, y70),
                    strokeWidth = 0.85.dp.toPx(),
                    pathEffect = dashed
                )
                drawLine(
                    color = tpColors.hairline.copy(alpha = 0.72f),
                    start = Offset(plotLeft, y50),
                    end = Offset(plotRight, y50),
                    strokeWidth = 0.7.dp.toPx(),
                    pathEffect = dashed
                )
                drawLine(
                    color = AppleGreen.copy(alpha = 0.65f),
                    start = Offset(plotLeft, y30),
                    end = Offset(plotRight, y30),
                    strokeWidth = 0.85.dp.toPx(),
                    pathEffect = dashed
                )

                val slotW = plotW / count
                val path = Path()
                var started = false
                for (globalIdx in visibleRange) {
                    if (globalIdx !in rsiSeries.values.indices) continue
                    val v = rsiSeries.values[globalIdx]
                    if (!v.isFinite()) continue
                    val localIdx = globalIdx - visibleRange.first
                    val cx = plotLeft + localIdx * slotW + slotW / 2f
                    val cy = yForRsi(v)
                    if (!started) {
                        path.moveTo(cx, cy)
                        started = true
                    } else {
                        path.lineTo(cx, cy)
                    }
                    if (inspectedGlobalIndex == globalIdx) {
                        drawLine(
                            color = tpColors.blueAccent.copy(alpha = 0.45f),
                            start = Offset(cx, topPad),
                            end = Offset(cx, size.height - bottomPad),
                            strokeWidth = 1.dp.toPx()
                        )
                        drawCircle(color = rsiTint, radius = 3.dp.toPx(), center = Offset(cx, cy))
                    }
                }
                if (started) {
                    drawPath(
                        path = path,
                        color = purpleAccent,
                        style = Stroke(width = 2.0.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
            }

            // Right axis 70 / 30 markers aligned in the gutter
            Column(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 6.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End
            ) {
                Text("70", style = TabularMonoTextStyle.copy(fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = tpColors.redAccent))
                Text("50", style = TabularMonoTextStyle.copy(fontSize = 8.5.sp, color = tpColors.textMuted))
                Text("30", style = TabularMonoTextStyle.copy(fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = tpColors.greenText))
            }
        }
    }
}

/**
 * Synchronized MACD(12, 26, 9) sub-panel below candlesticks with histogram bars, MACD line,
 * Signal line, and exact X-axis slot alignment.
 */
@Composable
fun CandlestickMacdSubPanel(
    macdSeries: MacdSeries,
    visibleRange: IntRange,
    yAxisGutterDp: Dp,
    leftPadDp: Dp = 8.dp,
    inspectedGlobalIndex: Int? = null,
    modifier: Modifier = Modifier
) {
    val tpColors = TradePulseTheme.colors
    val activeIdx = inspectedGlobalIndex?.takeIf { it in macdSeries.macdLine.indices }
        ?: visibleRange.last.takeIf { it in macdSeries.macdLine.indices }
    val mVal = activeIdx?.let { macdSeries.macdLine[it] } ?: 0.0
    val sVal = activeIdx?.let { macdSeries.signalLine[it] } ?: 0.0
    val hVal = activeIdx?.let { macdSeries.histogram[it] } ?: 0.0

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (tpColors.isDark) com.example.ui.theme.ProChartContainerBg else Color.White)
            .border(
                1.dp,
                if (tpColors.isDark) com.example.ui.theme.ProChartBorder else Color(0xFFE5E5EA),
                RoundedCornerShape(12.dp)
            )
            .padding(top = 6.dp, bottom = 4.dp)
            .testTag("chart_macd_subpanel")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "MACD (12,26,9)",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    color = tpColors.textSecondary,
                    fontSize = 10.sp
                )
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "M ${fmtCompact(mVal)}",
                    style = TabularMonoTextStyle.copy(fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = tpColors.blueOnSoft)
                )
                Text(
                    text = "S ${fmtCompact(sVal)}",
                    style = TabularMonoTextStyle.copy(fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = tpColors.amberText)
                )
                Text(
                    text = "H ${fmtCompact(hVal)}",
                    style = TabularMonoTextStyle.copy(
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (hVal >= 0.0) tpColors.greenText else tpColors.redText
                    )
                )
            }
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(72.dp)
                .semantics { contentDescription = "MACD 12 26 9 sub-panel" }
        ) {
            val count = visibleRange.count()
            if (count <= 0 || size.width < 32f) return@Canvas
            val plotLeft = leftPadDp.toPx()
            val plotRight = (size.width - yAxisGutterDp.toPx()).coerceAtLeast(plotLeft + 24f)
            val plotW = (plotRight - plotLeft).coerceAtLeast(1f)
            val topPad = 5.dp.toPx()
            val bottomPad = 5.dp.toPx()
            val plotH = (size.height - topPad - bottomPad).coerceAtLeast(12f)

            var maxAbs = 1e-6
            for (i in visibleRange) {
                if (i !in macdSeries.macdLine.indices) continue
                maxAbs = max(maxAbs, abs(macdSeries.macdLine[i]))
                maxAbs = max(maxAbs, abs(macdSeries.signalLine[i]))
                maxAbs = max(maxAbs, abs(macdSeries.histogram[i]))
            }
            maxAbs *= 1.12
            val zeroY = topPad + plotH / 2f
            fun yForVal(v: Double): Float {
                val norm = (v / maxAbs).toFloat().coerceIn(-1f, 1f)
                return zeroY - norm * (plotH / 2f)
            }

            // Zero line
            drawLine(
                color = tpColors.hairline.copy(alpha = 0.75f),
                start = Offset(plotLeft, zeroY),
                end = Offset(plotRight, zeroY),
                strokeWidth = 0.85.dp.toPx()
            )

            val slotW = plotW / count
            val barW = (slotW * 0.58f).coerceIn(1.5.dp.toPx(), 10.dp.toPx())
            val macdPath = Path()
            val sigPath = Path()
            var started = false

            for (globalIdx in visibleRange) {
                if (globalIdx !in macdSeries.macdLine.indices) continue
                val localIdx = globalIdx - visibleRange.first
                val cx = plotLeft + localIdx * slotW + slotW / 2f
                val h = macdSeries.histogram[globalIdx]
                val hy = yForVal(h)
                val barTop = if (h >= 0.0) hy else zeroY
                val barHeight = abs(hy - zeroY).coerceAtLeast(1.dp.toPx())
                drawRoundRect(
                    color = (if (h >= 0.0) com.example.ui.theme.ProChartBullish else AppleRed).copy(alpha = 0.72f),
                    topLeft = Offset(cx - barW / 2f, barTop),
                    size = Size(barW, barHeight),
                    cornerRadius = CornerRadius(1.2.dp.toPx(), 1.2.dp.toPx())
                )

                val my = yForVal(macdSeries.macdLine[globalIdx])
                val sy = yForVal(macdSeries.signalLine[globalIdx])
                if (!started) {
                    macdPath.moveTo(cx, my)
                    sigPath.moveTo(cx, sy)
                    started = true
                } else {
                    macdPath.lineTo(cx, my)
                    sigPath.lineTo(cx, sy)
                }
            }

            if (started) {
                drawPath(
                    path = macdPath,
                    color = Color(0xFF2DA1FF),
                    style = Stroke(width = 1.75.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                drawPath(
                    path = sigPath,
                    color = Color(0xFFFFB800),
                    style = Stroke(width = 1.55.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }
        }
    }
}

private fun fmtCompact(v: Double): String {
    if (!v.isFinite()) return "0.00"
    val a = abs(v)
    return when {
        a >= 100.0 -> String.format(Locale.US, "%.1f", v)
        a >= 1.0 -> String.format(Locale.US, "%.2f", v)
        else -> String.format(Locale.US, "%.4f", v)
    }
}
