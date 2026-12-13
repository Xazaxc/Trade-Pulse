package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.HorizontalRule
import androidx.compose.material.icons.rounded.StackedLineChart
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ChartDrawingObject
import com.example.data.ChartDrawingType
import com.example.domain.Candle
import com.example.ui.theme.AppleAmber
import com.example.ui.theme.AppleGreen
import com.example.ui.theme.ApplePurple
import com.example.ui.theme.ApplePurpleDark
import com.example.ui.theme.AppleRed
import com.example.ui.theme.AppleSystemBlue
import com.example.ui.theme.TabularMonoTextStyle
import com.example.ui.theme.TradePulseTheme
import com.example.util.AppLanguage
import kotlin.math.abs
import kotlin.math.min

data class PendingDrawingAnchor(
    val timestampMillis: Long,
    val price: Double
)

private val FIB_LEVELS = listOf(
    0.0 to "0%",
    0.236 to "23.6%",
    0.382 to "38.2%",
    0.5 to "50%",
    0.618 to "61.8%",
    0.786 to "78.6%",
    1.0 to "100%"
)

/**
 * Renders persisted user chart drawings (Trendline, Horizontal Support/Resistance, Fibonacci
 * Retracement) plus any active first-tap anchor directly onto the candlestick Canvas so all
 * technical drawings remain accurately anchored in (timestampMillis, price) space during pan/zoom.
 */
fun DrawScope.drawPersistedChartDrawings(
    drawings: List<ChartDrawingObject>,
    pendingAnchor: PendingDrawingAnchor?,
    activeTool: ChartDrawingType?,
    allCandles: List<Candle>,
    visibleRange: IntRange,
    plotLeft: Float,
    plotRight: Float,
    slotWidth: Float,
    yForPrice: (Double) -> Float,
    textMeasurer: TextMeasurer,
    labelStyle: TextStyle,
    formatPrice: (Double) -> String,
    blueColor: Color = AppleSystemBlue,
    amberColor: Color = AppleAmber,
    purpleColor: Color = ApplePurple
) {
    if (visibleRange.isEmpty() || allCandles.isEmpty()) return

    fun xForTimestamp(ts: Long): Float {
        // Find nearest candle index by timestamp for exact horizontal anchoring across zoom/pan
        var bestIdx = visibleRange.first
        var bestDist = Long.MAX_VALUE
        for (i in allCandles.indices) {
            val d = abs(allCandles[i].timestampMillis - ts)
            if (d < bestDist) {
                bestDist = d
                bestIdx = i
            }
        }
        val localOffset = bestIdx - visibleRange.first
        return plotLeft + localOffset * slotWidth + slotWidth / 2f
    }

    val dashedEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
    val fibDash = PathEffect.dashPathEffect(floatArrayOf(5f, 5f), 0f)

    drawings.forEach { drawing ->
        val type = drawing.drawingTypeEnum()
        when (type) {
            ChartDrawingType.HORIZONTAL_SR -> {
                val y = yForPrice(drawing.startPrice)
                val lineColor = amberColor
                drawLine(
                    color = lineColor,
                    start = Offset(plotLeft, y),
                    end = Offset(plotRight, y),
                    strokeWidth = 1.6.dp.toPx(),
                    pathEffect = dashedEffect
                )
                val tag = "S/R ${formatPrice(drawing.startPrice)}"
                val measured = textMeasurer.measure(tag, style = labelStyle.copy(color = Color.White))
                val padH = 5.dp.toPx()
                val padV = 2.dp.toPx()
                val bx = (plotRight - measured.size.width - padH * 2f - 4.dp.toPx()).coerceAtLeast(plotLeft + 4.dp.toPx())
                val by = (y - measured.size.height - padV * 2f - 2.dp.toPx()).coerceAtLeast(4f)
                drawRoundRect(
                    color = lineColor.copy(alpha = 0.90f),
                    topLeft = Offset(bx, by),
                    size = Size(measured.size.width + padH * 2f, measured.size.height + padV * 2f),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(5.dp.toPx(), 5.dp.toPx())
                )
                drawText(measured, topLeft = Offset(bx + padH, by + padV))
            }

            ChartDrawingType.TRENDLINE -> {
                val x1 = xForTimestamp(drawing.startTimeMillis)
                val y1 = yForPrice(drawing.startPrice)
                val x2 = xForTimestamp(drawing.endTimeMillis)
                val y2 = yForPrice(drawing.endPrice)
                val lineColor = blueColor
                drawLine(
                    color = lineColor,
                    start = Offset(x1, y1),
                    end = Offset(x2, y2),
                    strokeWidth = 2.0.dp.toPx(),
                    cap = StrokeCap.Round
                )
                drawCircle(color = lineColor, radius = 4.dp.toPx(), center = Offset(x1, y1))
                drawCircle(color = Color.White, radius = 1.8.dp.toPx(), center = Offset(x1, y1))
                drawCircle(color = lineColor, radius = 4.dp.toPx(), center = Offset(x2, y2))
                drawCircle(color = Color.White, radius = 1.8.dp.toPx(), center = Offset(x2, y2))
            }

            ChartDrawingType.FIBONACCI -> {
                val xStart = xForTimestamp(drawing.startTimeMillis).coerceIn(plotLeft, plotRight)
                val xEnd = xForTimestamp(drawing.endTimeMillis).coerceIn(plotLeft, plotRight)
                val leftX = min(xStart, xEnd).coerceAtLeast(plotLeft)
                val rightX = plotRight // Extend Fib levels cleanly to right axis
                val anchorZero = drawing.endPrice
                val anchorOne = drawing.startPrice
                val diff = anchorOne - anchorZero

                // Golden pocket highlight between 38.2% and 61.8%
                val y382 = yForPrice(anchorZero + diff * 0.382)
                val y618 = yForPrice(anchorZero + diff * 0.618)
                drawRect(
                    color = amberColor.copy(alpha = 0.11f),
                    topLeft = Offset(leftX, min(y382, y618)),
                    size = Size((rightX - leftX).coerceAtLeast(1f), abs(y618 - y382).coerceAtLeast(1f))
                )

                FIB_LEVELS.forEach { (ratio, pctLabel) ->
                    val price = anchorZero + diff * ratio
                    val y = yForPrice(price)
                    val levelColor = when {
                        ratio == 0.618 || ratio == 0.5 -> amberColor
                        ratio == 0.0 || ratio == 1.0 -> blueColor
                        else -> purpleColor
                    }
                    drawLine(
                        color = levelColor.copy(alpha = 0.80f),
                        start = Offset(leftX, y),
                        end = Offset(rightX, y),
                        strokeWidth = if (ratio == 0.618 || ratio == 0.5) 1.35.dp.toPx() else 1.0.dp.toPx(),
                        pathEffect = fibDash
                    )
                    val measured = textMeasurer.measure(
                        "$pctLabel ${formatPrice(price)}",
                        style = labelStyle.copy(color = levelColor)
                    )
                    drawText(
                        measured,
                        topLeft = Offset(leftX + 4.dp.toPx(), (y - measured.size.height - 1f).coerceAtLeast(2f))
                    )
                }
            }
        }
    }

    // Draw live pending anchor marker while user is placing point 2 of Trendline or Fibonacci
    if (pendingAnchor != null && activeTool != null) {
        val ax = xForTimestamp(pendingAnchor.timestampMillis)
        val ay = yForPrice(pendingAnchor.price)
        drawCircle(color = blueColor.copy(alpha = 0.25f), radius = 10.dp.toPx(), center = Offset(ax, ay))
        drawCircle(color = blueColor, radius = 4.5.dp.toPx(), center = Offset(ax, ay))
        drawCircle(color = Color.White, radius = 2.dp.toPx(), center = Offset(ax, ay))
    }
}

/**
 * Compact, zero-scroll adaptive indicator & drawing tools panel for phones and tablets.
 * Uses FlowRow so chips wrap cleanly onto balanced lines without ever requiring horizontal scroll
 * or overlapping text on narrow screens.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChartIndicatorsAndDrawingBar(
    showBollinger: Boolean,
    showAtrStop: Boolean,
    showRsiPanel: Boolean,
    showMacdPanel: Boolean,
    activeDrawingTool: ChartDrawingType?,
    hasPendingAnchor: Boolean,
    drawingsCount: Int,
    language: AppLanguage,
    onToggleBollinger: () -> Unit,
    onToggleAtrStop: () -> Unit,
    onToggleRsiPanel: () -> Unit,
    onToggleMacdPanel: () -> Unit,
    onSelectDrawingTool: (ChartDrawingType?) -> Unit,
    onClearDrawings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tpColors = TradePulseTheme.colors
    val purpleAccent = if (tpColors.isDark) Color(0xFFC084FC) else Color(0xFF9333EA)
    val greenAccent = tpColors.greenText
    val blueAccent = tpColors.blueAccent
    val amberAccent = tpColors.amberText
    val isId = language == AppLanguage.ID

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("chart_indicators_drawing_bar"),
        shape = RoundedCornerShape(14.dp),
        color = if (tpColors.isDark) Color(0xFF141416) else tpColors.subtleSurface,
        border = BorderStroke(0.85.dp, tpColors.hairline.copy(alpha = if (tpColors.isDark) 0.72f else 0.85f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Row 1: 4 Equal-Width Technical Overlays & Sub-Panels (zero orphan wrapping)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ChartMiniFilterPill(
                    label = "BB(20)",
                    selected = showBollinger,
                    accentColor = purpleAccent,
                    onClick = onToggleBollinger,
                    testTag = "chart_toggle_bollinger",
                    modifier = Modifier.weight(1f)
                )
                ChartMiniFilterPill(
                    label = "ATR Stop",
                    selected = showAtrStop,
                    accentColor = greenAccent,
                    onClick = onToggleAtrStop,
                    testTag = "chart_toggle_atr_stop",
                    modifier = Modifier.weight(1f)
                )
                ChartMiniFilterPill(
                    label = "RSI(14)",
                    selected = showRsiPanel,
                    accentColor = purpleAccent,
                    onClick = onToggleRsiPanel,
                    testTag = "chart_toggle_rsi_panel",
                    modifier = Modifier.weight(1f)
                )
                ChartMiniFilterPill(
                    label = "MACD",
                    selected = showMacdPanel,
                    accentColor = blueAccent,
                    onClick = onToggleMacdPanel,
                    testTag = "chart_toggle_macd_panel",
                    modifier = Modifier.weight(1f)
                )
            }

            // Row 2: Symmetrical Equal-Width Interactive Drawing Tools + Optional Clear Pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ChartMiniFilterPill(
                    label = "Trendline",
                    selected = activeDrawingTool == ChartDrawingType.TRENDLINE,
                    accentColor = blueAccent,
                    icon = Icons.Rounded.Timeline,
                    onClick = {
                        onSelectDrawingTool(
                            if (activeDrawingTool == ChartDrawingType.TRENDLINE) null else ChartDrawingType.TRENDLINE
                        )
                    },
                    testTag = "chart_tool_trendline",
                    modifier = Modifier.weight(1f)
                )
                ChartMiniFilterPill(
                    label = "S/R",
                    selected = activeDrawingTool == ChartDrawingType.HORIZONTAL_SR,
                    accentColor = amberAccent,
                    icon = Icons.Rounded.HorizontalRule,
                    onClick = {
                        onSelectDrawingTool(
                            if (activeDrawingTool == ChartDrawingType.HORIZONTAL_SR) null else ChartDrawingType.HORIZONTAL_SR
                        )
                    },
                    testTag = "chart_tool_horizontal_sr",
                    modifier = Modifier.weight(1f)
                )
                ChartMiniFilterPill(
                    label = "Fibonacci",
                    selected = activeDrawingTool == ChartDrawingType.FIBONACCI,
                    accentColor = purpleAccent,
                    icon = Icons.Rounded.StackedLineChart,
                    onClick = {
                        onSelectDrawingTool(
                            if (activeDrawingTool == ChartDrawingType.FIBONACCI) null else ChartDrawingType.FIBONACCI
                        )
                    },
                    testTag = "chart_tool_fibonacci",
                    modifier = Modifier.weight(1f)
                )
                if (drawingsCount > 0) {
                    Surface(
                        shape = CircleShape,
                        color = tpColors.redSoft,
                        border = BorderStroke(0.85.dp, tpColors.redText.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .height(32.dp)
                            .testTag("chart_tool_clear_drawings")
                            .clickable(role = Role.Button, onClick = onClearDrawings)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = if (isId) "Hapus semua gambar" else "Clear drawings",
                                tint = tpColors.redText,
                                modifier = Modifier.size(13.5.dp)
                            )
                            Text(
                                text = "$drawingsCount",
                                style = TabularMonoTextStyle.copy(
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = tpColors.redText
                                ),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            // Contextual 1-line guidance when a drawing tool is armed
            if (activeDrawingTool != null) {
                val hint = when (activeDrawingTool) {
                    ChartDrawingType.HORIZONTAL_SR ->
                        if (isId) "Ketuk grafik pada level harga untuk memasang garis Support/Resistance."
                        else "Tap the chart at a price level to place a horizontal Support/Resistance line."
                    ChartDrawingType.TRENDLINE ->
                        if (hasPendingAnchor) {
                            if (isId) "Titik 1 terpasang — ketuk titik 2 di grafik untuk menyelesaikan Trendline."
                            else "Anchor 1 set — tap point 2 on the chart to complete the Trendline."
                        } else {
                            if (isId) "Ketuk titik awal (1/2) di grafik untuk menggambar Trendline."
                            else "Tap start point (1/2) on the chart to draw a Trendline."
                        }
                    ChartDrawingType.FIBONACCI ->
                        if (hasPendingAnchor) {
                            if (isId) "Swing 1 terpasang — ketuk swing 2 untuk menggambar Fibonacci Retracement."
                            else "Swing 1 set — tap swing 2 to project Fibonacci Retracement levels."
                        } else {
                            if (isId) "Ketuk titik swing awal (1/2) di grafik untuk Fibonacci Retracement."
                            else "Tap first swing point (1/2) on the chart for Fibonacci Retracement."
                        }
                }
                Text(
                    text = hint,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        color = tpColors.blueOnSoft,
                        fontWeight = FontWeight.SemiBold
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("chart_drawing_hint_text")
                )
            }
        }
    }
}

@Composable
private fun ChartMiniFilterPill(
    label: String,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null
) {
    val tpColors = TradePulseTheme.colors
    val pillBg = when {
        selected -> accentColor.copy(alpha = if (tpColors.isDark) 0.28f else 0.16f)
        tpColors.isDark -> tpColors.subtleSurface
        else -> Color.White
    }
    val pillBorder = if (selected) {
        accentColor
    } else {
        tpColors.hairline.copy(alpha = if (tpColors.isDark) 0.85f else 0.90f)
    }
    val labelColor = if (selected) accentColor else tpColors.textPrimary
    Surface(
        shape = CircleShape,
        color = pillBg,
        border = BorderStroke(
            width = if (selected) 1.25.dp else 0.85.dp,
            color = pillBorder
        ),
        modifier = modifier
            .height(33.dp)
            .testTag(testTag)
            .semantics { contentDescription = label }
            .clickable(role = Role.Button, onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (selected) accentColor else tpColors.blueAccent,
                    modifier = Modifier.size(12.5.dp)
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(accentColor)
                )
            }
            Text(
                text = label,
                style = TabularMonoTextStyle.copy(
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = labelColor
                ),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
