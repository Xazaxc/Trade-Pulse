package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AssetCategory
import com.example.data.MarketAssetSnapshot
import com.example.data.PortfolioHolding
import com.example.ui.theme.ConcentricTokens
import com.example.ui.theme.TabularMonoTextStyle
import com.example.ui.theme.TradePulseTheme
import com.example.util.AppLanguage
import com.example.util.DisplayCurrency
import com.example.util.PriceFormatter
import com.example.util.rememberTactileHaptics
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

enum class PortfolioChartRange(val label: String, val maxPoints: Int) {
    W1("1W", 7),
    M1("1M", 22),
    M3("3M", 65),
    M6("6M", 120),
    ALL("ALL", 240)
}

data class PortfolioGrowthPoint(
    val timestampMillis: Long,
    val label: String,
    val totalValueUsd: Double,
    val costBasisUsd: Double
) {
    val pnlUsd: Double get() = totalValueUsd - costBasisUsd
    val pnlPercent: Double get() = if (costBasisUsd > 0.0) (pnlUsd / costBasisUsd) * 100.0 else 0.0
}

/**
 * Pure Kotlin historical portfolio growth engine (zero random/synthetic data).
 * Aligns real daily candles (or intraday sparkline fallback when daily candles are still hydrating)
 * across all user holdings in USD, then appends the live current mark-to-market point.
 */
fun computePortfolioGrowthSeries(
    holdings: List<PortfolioHolding>,
    snapshots: Map<String, MarketAssetSnapshot>,
    usdToIdrRate: Double,
    range: PortfolioChartRange
): List<PortfolioGrowthPoint> {
    if (holdings.isEmpty()) return emptyList()
    val safeRate = if (usdToIdrRate.isFinite() && usdToIdrRate > 100.0) usdToIdrRate else 16_350.0

    var totalCostUsd = 0.0
    var currentLiveUsd = 0.0
    holdings.forEach { h ->
        val factorToUsd = if (h.category == AssetCategory.IDX_STOCK.name) 1.0 / safeRate else 1.0
        val liveNative = snapshots[h.tvSymbol]?.lastPrice ?: h.averagePrice
        totalCostUsd += h.averagePrice * h.quantity * factorToUsd
        currentLiveUsd += liveNative * h.quantity * factorToUsd
    }

    // Collect normalized daily timestamp buckets across holdings that have daily candles
    val dayMs = 86_400_000L
    val holdingDayMaps = holdings.map { h ->
        val snap = snapshots[h.tvSymbol]
        val factorToUsd = if (h.category == AssetCategory.IDX_STOCK.name) 1.0 / safeRate else 1.0
        val candleMap = linkedMapOf<Long, Pair<String, Double>>()
        val daily = snap?.dailyCandles.orEmpty()
        daily.forEach { c ->
            if (c.timestampMillis > 0L && c.close.isFinite() && c.close > 0.0) {
                val bucket = (c.timestampMillis / dayMs) * dayMs
                candleMap[bucket] = c.label to (c.close * factorToUsd)
            }
        }
        Triple(h, factorToUsd, candleMap)
    }

    val allBuckets = holdingDayMaps
        .flatMap { it.third.keys }
        .distinct()
        .sorted()

    val dateFormatter = SimpleDateFormat("dd MMM", Locale.US)

    if (allBuckets.size >= 2) {
        val lastKnownUnitUsd = DoubleArray(holdingDayMaps.size) { idx ->
            val (h, factor, map) = holdingDayMaps[idx]
            map.values.firstOrNull()?.second ?: (h.averagePrice * factor)
        }
        val fullPoints = ArrayList<PortfolioGrowthPoint>(allBuckets.size)
        allBuckets.forEach { bucket ->
            var sumUsd = 0.0
            var labelForBucket = ""
            holdingDayMaps.forEachIndexed { idx, (h, _, map) ->
                val entry = map[bucket]
                if (entry != null) {
                    lastKnownUnitUsd[idx] = entry.second
                    if (labelForBucket.isBlank() && entry.first.isNotBlank()) {
                        labelForBucket = entry.first
                    }
                }
                sumUsd += lastKnownUnitUsd[idx] * h.quantity
            }
            val displayLabel = labelForBucket.ifBlank { dateFormatter.format(Date(bucket)) }
            fullPoints.add(
                PortfolioGrowthPoint(
                    timestampMillis = bucket,
                    label = displayLabel,
                    totalValueUsd = sumUsd,
                    costBasisUsd = totalCostUsd
                )
            )
        }
        // Keep final point strictly synced with live mark-to-market total
        val last = fullPoints.last()
        fullPoints[fullPoints.lastIndex] = last.copy(totalValueUsd = currentLiveUsd)
        return fullPoints.takeLast(range.maxPoints)
    }

    // Fallback using real intraday sparkline closes when daily candles are still hydrating
    val maxSpark = holdings.maxOfOrNull { snapshots[it.tvSymbol]?.sparklineCloses?.size ?: 0 } ?: 0
    if (maxSpark >= 2) {
        val count = maxSpark.coerceAtMost(24)
        val now = System.currentTimeMillis()
        return (0 until count).map { step ->
            var sumUsd = 0.0
            holdings.forEach { h ->
                val factorToUsd = if (h.category == AssetCategory.IDX_STOCK.name) 1.0 / safeRate else 1.0
                val spark = snapshots[h.tvSymbol]?.sparklineCloses.orEmpty()
                val priceNative = if (spark.size >= 2) {
                    val idx = ((step.toFloat() / (count - 1).coerceAtLeast(1)) * (spark.size - 1))
                        .roundToInt()
                        .coerceIn(0, spark.lastIndex)
                    spark[idx]
                } else {
                    snapshots[h.tvSymbol]?.lastPrice ?: h.averagePrice
                }
                sumUsd += priceNative * h.quantity * factorToUsd
            }
            val ts = now - (count - 1 - step) * 900_000L
            PortfolioGrowthPoint(
                timestampMillis = ts,
                label = if (step == count - 1) "Live" else "T-${count - 1 - step}",
                totalValueUsd = if (step == count - 1) currentLiveUsd else sumUsd,
                costBasisUsd = totalCostUsd
            )
        }
    }

    // Minimal 2-point cost basis -> current live valuation progression
    val now = System.currentTimeMillis()
    return listOf(
        PortfolioGrowthPoint(now - dayMs, "Modal", totalCostUsd, totalCostUsd),
        PortfolioGrowthPoint(now, "Live", currentLiveUsd, totalCostUsd)
    )
}

/**
 * Recharts-inspired interactive Portfolio Historical Growth Area/Line Chart in Jetpack Compose.
 * Features smooth cubic Bezier curve, translucent gradient area fill, dashed cost-basis reference line,
 * horizontal gridlines, interactive drag/tap crosshair tooltip with tactile selectionTick() haptics,
 * timeframe selector pills (1W / 1M / 3M / 6M / ALL), and full AMOLED Pure Black Dark Mode support.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PortfolioGrowthChartCard(
    holdings: List<PortfolioHolding>,
    snapshots: Map<String, MarketAssetSnapshot>,
    currency: DisplayCurrency,
    usdToIdrRate: Double,
    language: AppLanguage,
    modifier: Modifier = Modifier,
    selectedRange: PortfolioChartRange = PortfolioChartRange.M3,
    onSelectRange: ((PortfolioChartRange) -> Unit)? = null
) {
    val isId = language == AppLanguage.ID
    val tpColors = TradePulseTheme.colors
    val haptics = rememberTactileHaptics()

    var localSelectedRange by remember { mutableStateOf(selectedRange) }
    val activeRange = if (onSelectRange != null) selectedRange else localSelectedRange
    var scrubbedIndex by remember(activeRange) { mutableIntStateOf(-1) }

    val series = remember(holdings, snapshots, usdToIdrRate, activeRange) {
        computePortfolioGrowthSeries(holdings, snapshots, usdToIdrRate, activeRange)
    }

    fun formatValue(usdVal: Double, compact: Boolean = false): String {
        return if (currency == DisplayCurrency.IDR) {
            PriceFormatter.formatIdr(usdVal * usdToIdrRate, compact = compact)
        } else {
            PriceFormatter.formatUsd(usdVal, compact = compact)
        }
    }

    val latestVal = series.lastOrNull()?.totalValueUsd ?: 0.0
    val firstSeriesVal = series.firstOrNull()?.totalValueUsd ?: 0.0
    val cardPositive = (latestVal - firstSeriesVal) >= 0.0

    Ios3DCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("portfolio_growth_chart_card"),
        cornerRadius = ConcentricTokens.HeroRadius,
        elevation = 9.dp
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            // 1. Header Row (40.dp height — strictly matched with PortfolioPerformanceSummaryCard)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(if (cardPositive) tpColors.blueSoft else tpColors.redSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ShowChart,
                            contentDescription = null,
                            tint = if (cardPositive) tpColors.blueAccent else tpColors.redAccent,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = if (isId) "Pertumbuhan Nilai Portofolio" else "Portfolio Value Growth",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = tpColors.textPrimary
                            ),
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isId) "Geser kurva untuk inspeksi nilai historis" else "Drag curve to inspect historical value",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = tpColors.textMuted,
                                fontSize = 10.5.sp
                            ),
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(Modifier.width(8.dp))

                // 3D Liquid Glass Cost Basis Legend Capsule
                LiquidGlassChromeSurface(
                    shape = CircleShape,
                    cornerRadius = 50.dp,
                    elevation = 3.dp,
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.heightIn(min = 38.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .width(12.dp)
                                .height(2.dp)
                                .clip(CircleShape)
                                .background(tpColors.textSubtle)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (isId) "Modal" else "Cost",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = tpColors.textMuted
                            ),
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // 2. Detached 3D Liquid Glass Timeframe Filter Chips
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PortfolioChartRange.entries.forEach { range ->
                    val active = range == activeRange
                    val chipBrush = if (active) {
                        Brush.verticalGradient(
                            colors = listOf(
                                lerp(tpColors.blueAccent, Color.White, 0.22f),
                                tpColors.blueAccent,
                                lerp(tpColors.blueAccent, Color.Black, 0.12f)
                            )
                        )
                    } else {
                        Brush.verticalGradient(
                            colors = if (tpColors.isDark) {
                                listOf(Color(0xCC2A2B36), Color(0xB31E1F28))
                            } else {
                                listOf(Color(0xF5FFFFFF), Color(0xCCF1F5F9))
                            }
                        )
                    }
                    val borderBrush = Brush.verticalGradient(
                        colors = if (active) {
                            listOf(Color.White.copy(alpha = 0.52f), Color.Black.copy(alpha = 0.14f))
                        } else if (tpColors.isDark) {
                            listOf(Color.White.copy(alpha = 0.20f), Color.White.copy(alpha = 0.05f))
                        } else {
                            listOf(Color.White, tpColors.hairline.copy(alpha = 0.85f))
                        }
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .height(40.dp)
                            .clip(CircleShape)
                            .background(chipBrush)
                            .border(width = 0.9.dp, brush = borderBrush, shape = CircleShape)
                            .clickable {
                                if (!active) {
                                    haptics.selectionTick()
                                    localSelectedRange = range
                                    onSelectRange?.invoke(range)
                                    scrubbedIndex = -1
                                }
                            }
                            .testTag("portfolio_range_${range.label}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = range.label,
                            style = TabularMonoTextStyle.copy(
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (active) Color.White else tpColors.textSecondary
                            ),
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            if (holdings.isNotEmpty() && snapshots.isEmpty()) {
                AppleChartSkeletonBox(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(196.dp),
                    cornerRadius = 22.dp
                )
                return@Column
            }

            if (series.size < 2) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(196.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(tpColors.subtleSurface),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isId) {
                            "Tambahkan minimal 1 aset untuk melihat kurva pertumbuhan historis portofolio Anda."
                        } else {
                            "Add at least 1 holding to view your historical portfolio growth curve."
                        },
                        style = MaterialTheme.typography.bodySmall.copy(color = tpColors.textMuted),
                        modifier = Modifier.padding(horizontal = 20.dp)
                    )
                }
                return@Column
            }

            val firstVal = series.first().totalValueUsd
            val activePoint = if (scrubbedIndex in series.indices) series[scrubbedIndex] else series.last()
            val periodDelta = activePoint.totalValueUsd - firstVal
            val periodPct = if (firstVal > 0.0) (periodDelta / firstVal) * 100.0 else 0.0
            val isPositive = periodDelta >= 0.0

            val lineColor = if (isPositive) tpColors.greenAccent else tpColors.redAccent
            val badgeBg = if (isPositive) tpColors.greenSoft else tpColors.redSoft
            val badgeInk = if (isPositive) tpColors.greenText else tpColors.redText

            // 3. Live / Scrubbed Readout Header (44.dp height — strictly matched with PnL card)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = formatValue(activePoint.totalValueUsd, compact = false),
                        style = TabularMonoTextStyle.copy(
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                            color = tpColors.textPrimary
                        ),
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (scrubbedIndex in series.indices) {
                            "${activePoint.label} • ${if (isId) "Modal" else "Cost"} ${formatValue(activePoint.costBasisUsd, compact = true)}"
                        } else {
                            "${formatValue(firstVal, compact = true)} → ${formatValue(activePoint.totalValueUsd, compact = true)} (${activeRange.label})"
                        },
                        style = TabularMonoTextStyle.copy(
                            fontSize = 10.5.sp,
                            color = tpColors.textMuted
                        ),
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                }

                Spacer(Modifier.width(8.dp))

                Box(
                    modifier = Modifier
                        .height(30.dp)
                        .clip(CircleShape)
                        .background(badgeBg)
                        .padding(horizontal = 11.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "${if (isPositive) "▲ +" else "▼ "}${formatValue(periodDelta, compact = true)} (${PriceFormatter.formatPercent(periodPct)})",
                        style = TabularMonoTextStyle.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = badgeInk
                        ),
                        maxLines = 1
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            // 4. Rounded 22.dp Chart Well containing 156.dp Curve Canvas + X-axis Row (196.dp total height)
            val values = remember(series) { series.map { it.totalValueUsd } }
            val costBasis = series.last().costBasisUsd
            val peakValue = values.maxOrNull() ?: activePoint.totalValueUsd
            val troughValue = values.minOrNull() ?: activePoint.totalValueUsd
            val rawDataSpan = (maxOf(peakValue, costBasis) - minOf(troughValue, costBasis))
                .coerceAtLeast(maxOf(peakValue, 1.0) * 0.008)
            val minVal = remember(values, costBasis) {
                (minOf(troughValue, costBasis) - rawDataSpan * 0.12).coerceAtLeast(0.0)
            }
            val maxVal = remember(values, costBasis) {
                maxOf(peakValue, costBasis) + rawDataSpan * 0.12
            }
            val span = (maxVal - minVal).coerceAtLeast(1e-6)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(196.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(tpColors.subtleSurface)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(154.dp)
                        .testTag("portfolio_growth_canvas")
                        .pointerInput(series.size) {
                            val slop = viewConfiguration.touchSlop
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val startPos = down.position
                                var draggingHorizontally = false
                                var abortedVertical = false

                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) {
                                        if (draggingHorizontally) {
                                            scrubbedIndex = -1
                                        } else if (!abortedVertical && (change.position - startPos).getDistance() <= slop) {
                                            val idx = ((change.position.x / size.width.coerceAtLeast(1)) * (series.size - 1))
                                                .roundToInt()
                                                .coerceIn(0, series.lastIndex)
                                            scrubbedIndex = if (scrubbedIndex == idx) -1 else idx
                                            haptics.selectionTick()
                                        }
                                        break
                                    }

                                    val dx = abs(change.position.x - startPos.x)
                                    val dy = abs(change.position.y - startPos.y)
                                    if (!draggingHorizontally && !abortedVertical) {
                                        if (dy > slop * 0.65f && dy >= dx) {
                                            abortedVertical = true
                                            break
                                        } else if (dx > slop && dx > dy * 1.35f) {
                                            draggingHorizontally = true
                                        }
                                    }

                                    if (draggingHorizontally) {
                                        change.consume()
                                        val idx = ((change.position.x / size.width.coerceAtLeast(1)) * (series.size - 1))
                                            .roundToInt()
                                            .coerceIn(0, series.lastIndex)
                                        if (idx != scrubbedIndex) {
                                            scrubbedIndex = idx
                                            haptics.selectionTick()
                                        }
                                    }
                                }
                            }
                        }
                ) {
                    val gridColor = tpColors.chartGrid
                    val costLineColor = tpColors.textSubtle.copy(alpha = 0.72f)
                    val dotCenterColor = tpColors.cardBg

                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val w = size.width
                        val h = size.height
                        val topPad = 10.dp.toPx()
                        val bottomPad = 10.dp.toPx()
                        val usableH = (h - topPad - bottomPad).coerceAtLeast(1f)

                        fun yFor(v: Double): Float {
                            val norm = ((v - minVal) / span).toFloat().coerceIn(0f, 1f)
                            return topPad + usableH * (1f - norm)
                        }

                        val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                        for (g in 0..3) {
                            val gy = topPad + (usableH * g / 3f)
                            drawLine(
                                color = gridColor.copy(alpha = 0.65f),
                                start = Offset(0f, gy),
                                end = Offset(w, gy),
                                strokeWidth = 1.dp.toPx(),
                                pathEffect = dashEffect
                            )
                        }

                        if (costBasis > 0.0) {
                            val costY = yFor(costBasis)
                            drawLine(
                                color = costLineColor,
                                start = Offset(0f, costY),
                                end = Offset(w, costY),
                                strokeWidth = 1.2.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                            )
                        }

                        val stepX = w / (series.size - 1).coerceAtLeast(1).toFloat()
                        val points = series.mapIndexed { idx, pt ->
                            Offset(idx * stepX, yFor(pt.totalValueUsd))
                        }

                        val strokePath = Path()
                        val fillPath = Path()
                        points.forEachIndexed { idx, pt ->
                            if (idx == 0) {
                                strokePath.moveTo(pt.x, pt.y)
                                fillPath.moveTo(pt.x, h - bottomPad)
                                fillPath.lineTo(pt.x, pt.y)
                            } else {
                                val prev = points[idx - 1]
                                val midX = (prev.x + pt.x) / 2f
                                strokePath.cubicTo(midX, prev.y, midX, pt.y, pt.x, pt.y)
                                fillPath.cubicTo(midX, prev.y, midX, pt.y, pt.x, pt.y)
                            }
                        }
                        fillPath.lineTo(points.last().x, h - bottomPad)
                        fillPath.close()

                        drawPath(
                            path = fillPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    lineColor.copy(alpha = if (tpColors.isDark) 0.34f else 0.24f),
                                    lineColor.copy(alpha = 0.02f)
                                ),
                                startY = topPad,
                                endY = h - bottomPad
                            )
                        )

                        drawPath(
                            path = strokePath,
                            color = lineColor,
                            style = Stroke(
                                width = 2.5.dp.toPx(),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )

                        val highlightIdx = if (scrubbedIndex in points.indices) scrubbedIndex else points.lastIndex
                        val activeOffset = points[highlightIdx]

                        if (scrubbedIndex in points.indices) {
                            drawLine(
                                color = lineColor.copy(alpha = 0.55f),
                                start = Offset(activeOffset.x, topPad),
                                end = Offset(activeOffset.x, h - bottomPad),
                                strokeWidth = 1.2.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                            )
                        }

                        drawCircle(
                            color = lineColor.copy(alpha = 0.24f),
                            radius = 8.dp.toPx(),
                            center = activeOffset
                        )
                        drawCircle(
                            color = lineColor,
                            radius = 4.6.dp.toPx(),
                            center = activeOffset
                        )
                        drawCircle(
                            color = dotCenterColor,
                            radius = 2.dp.toPx(),
                            center = activeOffset
                        )
                    }

                    // Compact Y-axis high/low labels overlaid subtly on left
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(vertical = 2.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = formatValue(maxVal, compact = true),
                            style = TabularMonoTextStyle.copy(fontSize = 9.5.sp, color = tpColors.textSubtle)
                        )
                        Text(
                            text = formatValue(minVal, compact = true),
                            style = TabularMonoTextStyle.copy(fontSize = 9.5.sp, color = tpColors.textSubtle)
                        )
                    }
                }

                // X-axis Start / Mid / End labels inside rounded well
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = series.first().label,
                        style = TabularMonoTextStyle.copy(fontSize = 10.sp, color = tpColors.textSubtle),
                        maxLines = 1
                    )
                    Text(
                        text = series[series.size / 2].label,
                        style = TabularMonoTextStyle.copy(fontSize = 10.sp, color = tpColors.textSubtle),
                        maxLines = 1
                    )
                    Text(
                        text = series.last().label,
                        style = TabularMonoTextStyle.copy(fontSize = 10.sp, color = tpColors.textSubtle),
                        maxLines = 1
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            // 5. Uniform 2x2 Bento Grid of Growth Indicator Containers (68.dp height each, 18.dp rounded corners)
            val totalPnlVsCost = activePoint.totalValueUsd - costBasis
            val totalPnlVsCostPct = if (costBasis > 0.0) (totalPnlVsCost / costBasis) * 100.0 else 0.0
            val costPositive = totalPnlVsCost >= 0.0

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GrowthIndicatorBentoTile(
                        title = if (isId) "Puncak Periode" else "Period Peak",
                        value = formatValue(peakValue, compact = true),
                        caption = activeRange.label,
                        accent = tpColors.greenText,
                        modifier = Modifier.weight(1f)
                    )
                    GrowthIndicatorBentoTile(
                        title = if (isId) "Terendah Periode" else "Period Low",
                        value = formatValue(troughValue, compact = true),
                        caption = activeRange.label,
                        accent = tpColors.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GrowthIndicatorBentoTile(
                        title = if (isId) "Pertumbuhan (${activeRange.label})" else "Growth (${activeRange.label})",
                        value = "${if (isPositive) "+" else ""}${formatValue(periodDelta, compact = true)}",
                        caption = PriceFormatter.formatPercent(periodPct),
                        accent = if (isPositive) tpColors.greenText else tpColors.redText,
                        modifier = Modifier.weight(1f)
                    )
                    GrowthIndicatorBentoTile(
                        title = if (isId) "Selisih vs Modal" else "Net vs Cost",
                        value = "${if (costPositive) "+" else ""}${formatValue(totalPnlVsCost, compact = true)}",
                        caption = PriceFormatter.formatPercent(totalPnlVsCostPct),
                        accent = if (costPositive) tpColors.greenText else tpColors.redText,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            // 6. Balanced 2-Column 3D Liquid Glass Footer Capsules
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 42.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val neutralGlassBrush = Brush.verticalGradient(
                    colors = if (tpColors.isDark) {
                        listOf(Color(0xCC262730), Color(0xB31C1D24))
                    } else {
                        listOf(Color(0xF5FFFFFF), Color(0xCCF1F5F9))
                    }
                )
                val neutralGlassBorder = Brush.verticalGradient(
                    colors = if (tpColors.isDark) {
                        listOf(Color.White.copy(alpha = 0.18f), Color.White.copy(alpha = 0.05f))
                    } else {
                        listOf(Color.White, tpColors.hairline.copy(alpha = 0.85f))
                    }
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 42.dp)
                        .clip(CircleShape)
                        .background(neutralGlassBrush)
                        .border(0.85.dp, neutralGlassBorder, CircleShape)
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "${if (isId) "Awal" else "Start"} (${series.first().label}): ${formatValue(firstVal, compact = true)}",
                        style = TabularMonoTextStyle.copy(
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = tpColors.textSecondary
                        ),
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 42.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    lerp(badgeBg, Color.White, if (tpColors.isDark) 0.06f else 0.25f),
                                    badgeBg
                                )
                            )
                        )
                        .border(0.85.dp, badgeInk.copy(alpha = 0.30f), CircleShape)
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "${if (isId) "Kini" else "Now"}: ${formatValue(activePoint.totalValueUsd, compact = true)} (${PriceFormatter.formatPercent(periodPct)})",
                        style = TabularMonoTextStyle.copy(
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = badgeInk
                        ),
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun GrowthIndicatorBentoTile(
    title: String,
    value: String,
    caption: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val tpColors = TradePulseTheme.colors
    Ios3DSubTile(
        cornerRadius = 18.dp,
        modifier = modifier.height(68.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.sp,
                    color = tpColors.textMuted
                ),
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = TabularMonoTextStyle.copy(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = accent
                ),
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
            Text(
                text = caption.ifBlank { "—" },
                style = TabularMonoTextStyle.copy(
                    fontSize = 9.5.sp,
                    color = tpColors.textSubtle
                ),
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
        }
    }
}
