package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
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
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material.icons.rounded.TrendingDown
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.MarketAssetSnapshot
import com.example.data.PortfolioHolding
import com.example.data.ResolvedAsset
import com.example.domain.PerformanceChartMode
import com.example.domain.PerformanceTimePeriod
import com.example.domain.PortfolioPerformanceEngine
import com.example.ui.theme.ConcentricTokens
import com.example.ui.theme.TabularMonoTextStyle
import com.example.ui.theme.TradePulseTheme
import com.example.util.AppLanguage
import com.example.util.DisplayCurrency
import com.example.util.PriceFormatter
import com.example.util.rememberTactileHaptics
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Interactive Recharts-style Portfolio Performance Summary section in Jetpack Compose.
 * Geometrically balanced 1:1 with [PortfolioGrowthChartCard] on mobile & tablet, with rounded
 * concentric chart wells and dynamic visual adaptation as prices & PnL move up or down.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PortfolioPerformanceSummaryCard(
    holdings: List<PortfolioHolding>,
    snapshots: Map<String, MarketAssetSnapshot>,
    currency: DisplayCurrency,
    usdToIdrRate: Double,
    language: AppLanguage,
    selectedPeriod: PerformanceTimePeriod,
    chartMode: PerformanceChartMode,
    onSelectPeriod: (PerformanceTimePeriod) -> Unit,
    onSelectChartMode: (PerformanceChartMode) -> Unit,
    onSelectAsset: (ResolvedAsset) -> Unit,
    modifier: Modifier = Modifier
) {
    val isId = language == AppLanguage.ID
    val tpColors = TradePulseTheme.colors
    val adaptive = TradePulseTheme.adaptive
    val haptics = rememberTactileHaptics()

    val summary = remember(holdings, snapshots, usdToIdrRate, selectedPeriod) {
        PortfolioPerformanceEngine.computeSummary(
            holdings = holdings,
            snapshots = snapshots,
            usdToIdrRate = usdToIdrRate,
            period = selectedPeriod
        )
    }

    var scrubbedIndex by remember(selectedPeriod, chartMode) { mutableIntStateOf(-1) }

    fun formatMoney(usdVal: Double, compact: Boolean = false): String {
        return if (currency == DisplayCurrency.IDR) {
            PriceFormatter.formatIdr(usdVal * usdToIdrRate, compact = compact)
        } else {
            PriceFormatter.formatUsd(usdVal, compact = compact)
        }
    }

    fun formatSignedMoney(usdVal: Double, compact: Boolean = true): String {
        val sign = if (usdVal >= 0.0) "+" else "-"
        return "$sign${formatMoney(abs(usdVal), compact = compact)}"
    }

    val chartSeries = if (chartMode == PerformanceChartMode.AREA_CUMULATIVE) {
        summary?.points.orEmpty()
    } else {
        summary?.barPoints.orEmpty()
    }
    val activePoint = if (chartSeries.isNotEmpty()) {
        if (scrubbedIndex in chartSeries.indices) chartSeries[scrubbedIndex] else chartSeries.last()
    } else null

    val displayDeltaUsd = when {
        activePoint != null && chartMode == PerformanceChartMode.BAR_INTERVALS && scrubbedIndex in chartSeries.indices ->
            activePoint.intervalDeltaUsd
        activePoint != null && chartMode == PerformanceChartMode.AREA_CUMULATIVE && scrubbedIndex in chartSeries.indices ->
            activePoint.cumulativePnlUsd
        else -> summary?.netGainLossUsd ?: 0.0
    }
    val displayReturnPct = when {
        activePoint != null && chartMode == PerformanceChartMode.BAR_INTERVALS && scrubbedIndex in chartSeries.indices ->
            activePoint.intervalDeltaPct
        activePoint != null && chartMode == PerformanceChartMode.AREA_CUMULATIVE && scrubbedIndex in chartSeries.indices ->
            activePoint.cumulativePnlPct
        else -> summary?.netReturnPct ?: 0.0
    }
    val isGain = displayDeltaUsd >= 0.0
    val deltaTint = if (isGain) tpColors.greenText else tpColors.redText
    val deltaAccent = if (isGain) tpColors.greenAccent else tpColors.redAccent
    val deltaBadgeBg = if (isGain) tpColors.greenSoft else tpColors.redSoft

    Ios3DCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("portfolio_performance_summary_card"),
        cornerRadius = ConcentricTokens.HeroRadius,
        elevation = 9.dp
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            // 1. Header Row (40.dp height — strictly matched with PortfolioGrowthChartCard)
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
                            .background(deltaBadgeBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isGain) Icons.Rounded.TrendingUp else Icons.Rounded.TrendingDown,
                            contentDescription = null,
                            tint = deltaAccent,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = if (isId) "Ringkasan Performa P&L" else "Performance Summary",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = tpColors.textPrimary
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isId) {
                                if (isGain) "Tren P&L menguat di periode ${selectedPeriod.label}"
                                else "Tren P&L terkoreksi di periode ${selectedPeriod.label}"
                            } else {
                                if (isGain) "P&L trending up over ${selectedPeriod.label}"
                                else "P&L pulling back over ${selectedPeriod.label}"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = tpColors.textMuted,
                                fontSize = 10.5.sp
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(Modifier.width(8.dp))

                // Detached 3D Liquid Glass Area / Bar Switcher Capsules
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val activeGlassBrush = Brush.verticalGradient(
                        colors = listOf(
                            lerp(tpColors.blueAccent, Color.White, 0.22f),
                            tpColors.blueAccent,
                            lerp(tpColors.blueAccent, Color.Black, 0.12f)
                        )
                    )
                    val neutralGlassBrush = Brush.verticalGradient(
                        colors = if (tpColors.isDark) {
                            listOf(Color(0xCC2A2B36), Color(0xB31E1F28))
                        } else {
                            listOf(Color(0xF5FFFFFF), Color(0xCCF1F5F9))
                        }
                    )
                    val neutralBorder = Brush.verticalGradient(
                        colors = if (tpColors.isDark) {
                            listOf(Color.White.copy(alpha = 0.20f), Color.White.copy(alpha = 0.05f))
                        } else {
                            listOf(Color.White, tpColors.hairline.copy(alpha = 0.85f))
                        }
                    )
                    val activeBorder = Brush.verticalGradient(
                        colors = listOf(Color.White.copy(alpha = 0.52f), Color.Black.copy(alpha = 0.14f))
                    )

                    val areaActive = chartMode == PerformanceChartMode.AREA_CUMULATIVE
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(width = 44.dp, height = 38.dp)
                            .clip(CircleShape)
                            .background(if (areaActive) activeGlassBrush else neutralGlassBrush)
                            .border(0.9.dp, if (areaActive) activeBorder else neutralBorder, CircleShape)
                            .clickable {
                                if (!areaActive) {
                                    haptics.selectionTick()
                                    onSelectChartMode(PerformanceChartMode.AREA_CUMULATIVE)
                                    scrubbedIndex = -1
                                }
                            }
                            .testTag("perf_mode_area"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ShowChart,
                            contentDescription = if (isId) "Grafik Area Kumulatif" else "Cumulative Area Chart",
                            tint = if (areaActive) Color.White else tpColors.textMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    val barActive = chartMode == PerformanceChartMode.BAR_INTERVALS
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(width = 44.dp, height = 38.dp)
                            .clip(CircleShape)
                            .background(if (barActive) activeGlassBrush else neutralGlassBrush)
                            .border(0.9.dp, if (barActive) activeBorder else neutralBorder, CircleShape)
                            .clickable {
                                if (!barActive) {
                                    haptics.selectionTick()
                                    onSelectChartMode(PerformanceChartMode.BAR_INTERVALS)
                                    scrubbedIndex = -1
                                }
                            }
                            .testTag("perf_mode_bars"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.BarChart,
                            contentDescription = if (isId) "Grafik Batang Untung Rugi" else "Gains & Losses Bar Chart",
                            tint = if (barActive) Color.White else tpColors.textMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // 2. Detached 3D Liquid Glass Time Period Filter Chips
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PerformanceTimePeriod.entries.forEach { period ->
                    val active = period == selectedPeriod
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
                            .border(0.9.dp, borderBrush, CircleShape)
                            .clickable {
                                if (!active) {
                                    haptics.selectionTick()
                                    onSelectPeriod(period)
                                    scrubbedIndex = -1
                                }
                            }
                            .testTag("perf_period_${period.label}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = period.label,
                            style = TabularMonoTextStyle.copy(
                                fontSize = 11.sp,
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

            if (summary == null || summary.points.size < 2 || activePoint == null) {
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
                            "Tambahkan aset ke portofolio Anda untuk memantau riwayat untung & rugi di berbagai periode."
                        } else {
                            "Add holdings to visualize your historical gains and losses across timeframes."
                        },
                        style = MaterialTheme.typography.bodySmall.copy(color = tpColors.textMuted),
                        modifier = Modifier.padding(horizontal = 20.dp)
                    )
                }
                return@Column
            }

            val startPortfolioVal = chartSeries.first().portfolioValueUsd
            val activePortfolioVal = activePoint.portfolioValueUsd
            val directionTag = if (isId) {
                if (isGain) "NAIK ▲" else "TURUN ▼"
            } else {
                if (isGain) "UP ▲" else "DOWN ▼"
            }

            // 3. Period Gain/Loss & Price Up/Down Transition Readout (44.dp height — strictly matched with Growth card)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = formatSignedMoney(displayDeltaUsd, compact = false),
                        style = TabularMonoTextStyle.copy(
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                            color = deltaTint
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val subtitleText = if (scrubbedIndex in chartSeries.indices) {
                        "${activePoint.label} • ${if (isId) "Nilai" else "Val"} ${formatMoney(activePortfolioVal, compact = true)} (${if (activePoint.intervalDeltaUsd >= 0.0) "▲" else "▼"} ${formatSignedMoney(activePoint.intervalDeltaUsd)})"
                    } else {
                        "${formatMoney(startPortfolioVal, compact = true)} → ${formatMoney(activePortfolioVal, compact = true)} • ${if (isId) "Total" else "All"} ${formatSignedMoney(summary.unrealizedPnlUsd)}"
                    }
                    Text(
                        text = subtitleText,
                        style = TabularMonoTextStyle.copy(
                            fontSize = 10.5.sp,
                            color = tpColors.textMuted
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(Modifier.width(8.dp))

                Box(
                    modifier = Modifier
                        .height(30.dp)
                        .clip(CircleShape)
                        .background(deltaBadgeBg)
                        .padding(horizontal = 11.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "$directionTag ${PriceFormatter.formatPercent(displayReturnPct)}",
                        style = TabularMonoTextStyle.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = deltaTint
                        ),
                        maxLines = 1
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            // 4. Rounded 22.dp Chart Well containing 154.dp Diverging Gains/Losses Canvas + X-axis Row (196.dp total height)
            val rawSeriesValues = remember(chartSeries, chartMode) {
                if (chartMode == PerformanceChartMode.AREA_CUMULATIVE) {
                    chartSeries.map { it.cumulativePnlUsd }
                } else {
                    chartSeries.map { it.intervalDeltaUsd }
                }
            }
            val minRaw = minOf(rawSeriesValues.minOrNull() ?: 0.0, 0.0)
            val maxRaw = maxOf(rawSeriesValues.maxOrNull() ?: 0.0, 0.0)
            val rawSpan = (maxRaw - minRaw).coerceAtLeast(1e-3)
            // Dynamic adaptive headroom for all-up, all-down, or mixed swing regimes
            val minAxis = if (minRaw >= -1e-6) {
                -rawSpan * 0.10
            } else {
                minRaw - rawSpan * 0.14
            }
            val maxAxis = if (maxRaw <= 1e-6) {
                rawSpan * 0.10
            } else {
                maxRaw + rawSpan * 0.14
            }
            val axisSpan = (maxAxis - minAxis).coerceAtLeast(1e-4)

            val greenColor = tpColors.greenAccent
            val redColor = tpColors.redAccent
            val gridColor = tpColors.chartGrid
            val zeroLineColor = tpColors.textSubtle.copy(alpha = 0.85f)
            val dotCenterColor = tpColors.cardBg

            val peakIdx = remember(rawSeriesValues) {
                rawSeriesValues.indices.maxByOrNull { rawSeriesValues[it] } ?: 0
            }
            val troughIdx = remember(rawSeriesValues) {
                rawSeriesValues.indices.minByOrNull { rawSeriesValues[it] } ?: 0
            }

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
                        .testTag("portfolio_performance_canvas")
                        .pointerInput(chartSeries.size, chartMode) {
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
                                            val idx = ((change.position.x / size.width.coerceAtLeast(1)) * (chartSeries.size - 1))
                                                .roundToInt()
                                                .coerceIn(0, chartSeries.lastIndex)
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
                                        val idx = ((change.position.x / size.width.coerceAtLeast(1)) * (chartSeries.size - 1))
                                            .roundToInt()
                                            .coerceIn(0, chartSeries.lastIndex)
                                        if (idx != scrubbedIndex) {
                                            scrubbedIndex = idx
                                            haptics.selectionTick()
                                        }
                                    }
                                }
                            }
                        }
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val w = size.width
                        val h = size.height
                        val topPad = 10.dp.toPx()
                        val bottomPad = 10.dp.toPx()
                        val usableH = (h - topPad - bottomPad).coerceAtLeast(1f)

                        fun yFor(v: Double): Float {
                            val norm = ((v - minAxis) / axisSpan).toFloat().coerceIn(0f, 1f)
                            return topPad + usableH * (1f - norm)
                        }

                        val zeroY = yFor(0.0)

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

                        // Prominent Zero ReferenceLine ($0 / Rp 0) separating Gains & Losses
                        drawLine(
                            color = zeroLineColor,
                            start = Offset(0f, zeroY),
                            end = Offset(w, zeroY),
                            strokeWidth = 1.3.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 6f), 0f)
                        )

                        if (chartMode == PerformanceChartMode.AREA_CUMULATIVE) {
                            val stepX = w / (chartSeries.size - 1).coerceAtLeast(1).toFloat()
                            val pts = chartSeries.mapIndexed { idx, pt ->
                                Offset(idx * stepX, yFor(pt.cumulativePnlUsd))
                            }

                            val strokePath = Path()
                            val areaPath = Path()
                            pts.forEachIndexed { idx, pt ->
                                if (idx == 0) {
                                    strokePath.moveTo(pt.x, pt.y)
                                    areaPath.moveTo(pt.x, zeroY)
                                    areaPath.lineTo(pt.x, pt.y)
                                } else {
                                    val prev = pts[idx - 1]
                                    val midX = (prev.x + pt.x) / 2f
                                    strokePath.cubicTo(midX, prev.y, midX, pt.y, pt.x, pt.y)
                                    areaPath.cubicTo(midX, prev.y, midX, pt.y, pt.x, pt.y)
                                }
                            }
                            areaPath.lineTo(pts.last().x, zeroY)
                            areaPath.close()

                            if (zeroY > topPad) {
                                clipRect(left = 0f, top = 0f, right = w, bottom = zeroY) {
                                    drawPath(
                                        path = areaPath,
                                        brush = Brush.verticalGradient(
                                            colors = listOf(
                                                greenColor.copy(alpha = if (tpColors.isDark) 0.38f else 0.28f),
                                                greenColor.copy(alpha = 0.04f)
                                            ),
                                            startY = topPad,
                                            endY = zeroY
                                        )
                                    )
                                    drawPath(
                                        path = strokePath,
                                        color = greenColor,
                                        style = Stroke(
                                            width = 2.5.dp.toPx(),
                                            cap = StrokeCap.Round,
                                            join = StrokeJoin.Round
                                        )
                                    )
                                }
                            }

                            if (zeroY < h - bottomPad) {
                                clipRect(left = 0f, top = zeroY, right = w, bottom = h) {
                                    drawPath(
                                        path = areaPath,
                                        brush = Brush.verticalGradient(
                                            colors = listOf(
                                                redColor.copy(alpha = 0.04f),
                                                redColor.copy(alpha = if (tpColors.isDark) 0.38f else 0.28f)
                                            ),
                                            startY = zeroY,
                                            endY = h - bottomPad
                                        )
                                    )
                                    drawPath(
                                        path = strokePath,
                                        color = redColor,
                                        style = Stroke(
                                            width = 2.5.dp.toPx(),
                                            cap = StrokeCap.Round,
                                            join = StrokeJoin.Round
                                        )
                                    )
                                }
                            }

                            // Peak Up (Green) & Trough Down (Red) reference markers on the curve
                            if (peakIdx in pts.indices && rawSeriesValues[peakIdx] > 0.0) {
                                val pOff = pts[peakIdx]
                                drawCircle(color = greenColor.copy(alpha = 0.28f), radius = 5.5.dp.toPx(), center = pOff)
                                drawCircle(color = greenColor, radius = 3.dp.toPx(), center = pOff)
                            }
                            if (troughIdx in pts.indices && troughIdx != peakIdx && rawSeriesValues[troughIdx] < 0.0) {
                                val tOff = pts[troughIdx]
                                drawCircle(color = redColor.copy(alpha = 0.28f), radius = 5.5.dp.toPx(), center = tOff)
                                drawCircle(color = redColor, radius = 3.dp.toPx(), center = tOff)
                            }

                            val activeIdx = if (scrubbedIndex in pts.indices) scrubbedIndex else pts.lastIndex
                            val activeOffset = pts[activeIdx]
                            val dotColor = if (chartSeries[activeIdx].cumulativePnlUsd >= 0.0) greenColor else redColor

                            if (scrubbedIndex in pts.indices) {
                                drawLine(
                                    color = dotColor.copy(alpha = 0.55f),
                                    start = Offset(activeOffset.x, topPad),
                                    end = Offset(activeOffset.x, h - bottomPad),
                                    strokeWidth = 1.2.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                                )
                            }

                            drawCircle(color = dotColor.copy(alpha = 0.24f), radius = 8.dp.toPx(), center = activeOffset)
                            drawCircle(color = dotColor, radius = 4.6.dp.toPx(), center = activeOffset)
                            drawCircle(color = dotCenterColor, radius = 2.dp.toPx(), center = activeOffset)
                        } else {
                            // Rounded Pill Diverging Interval Gain / Loss Bar Chart
                            val count = chartSeries.size.coerceAtLeast(1)
                            val slotW = w / count.toFloat()
                            val barW = (slotW * 0.62f).coerceIn(5.dp.toPx(), 24.dp.toPx())
                            val corner = CornerRadius(barW / 2f, barW / 2f)

                            chartSeries.forEachIndexed { idx, pt ->
                                val centerX = slotW * (idx + 0.5f)
                                val targetY = yFor(pt.intervalDeltaUsd)
                                val positive = pt.intervalDeltaUsd >= 0.0
                                val baseColor = if (positive) greenColor else redColor
                                val isSelected = scrubbedIndex == idx
                                val alpha = when {
                                    scrubbedIndex !in chartSeries.indices -> 0.90f
                                    isSelected -> 1.0f
                                    else -> 0.34f
                                }

                                val topY = minOf(zeroY, targetY)
                                val barH = abs(targetY - zeroY).coerceAtLeast(3.dp.toPx())
                                drawRoundRect(
                                    color = baseColor.copy(alpha = alpha),
                                    topLeft = Offset(centerX - barW / 2f, topY),
                                    size = Size(barW, barH),
                                    cornerRadius = corner
                                )
                                if (isSelected) {
                                    drawLine(
                                        color = baseColor.copy(alpha = 0.5f),
                                        start = Offset(centerX, topPad),
                                        end = Offset(centerX, h - bottomPad),
                                        strokeWidth = 1.1.dp.toPx(),
                                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f), 0f)
                                    )
                                }
                            }
                        }
                    }

                    // Adaptive Y-axis Max / Break-even / Min labels
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(vertical = 2.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (maxRaw > 0.0) formatSignedMoney(maxRaw, compact = true) else "0",
                            style = TabularMonoTextStyle.copy(
                                fontSize = 9.5.sp,
                                color = if (maxRaw > 0.0) tpColors.greenText else tpColors.textSubtle
                            )
                        )
                        if (maxRaw > 0.0 && minRaw < 0.0) {
                            Text(
                                text = "0",
                                style = TabularMonoTextStyle.copy(
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = tpColors.textSubtle
                                )
                            )
                        }
                        Text(
                            text = if (minRaw < 0.0) formatSignedMoney(minRaw, compact = true) else "0",
                            style = TabularMonoTextStyle.copy(
                                fontSize = 9.5.sp,
                                color = if (minRaw < 0.0) tpColors.redText else tpColors.textSubtle
                            )
                        )
                    }
                }

                // 5. X-axis Start / Mid / End labels inside rounded well
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = chartSeries.first().label,
                        style = TabularMonoTextStyle.copy(fontSize = 10.sp, color = tpColors.textSubtle),
                        maxLines = 1
                    )
                    Text(
                        text = chartSeries[chartSeries.size / 2].label,
                        style = TabularMonoTextStyle.copy(fontSize = 10.sp, color = tpColors.textSubtle),
                        maxLines = 1
                    )
                    Text(
                        text = chartSeries.last().label,
                        style = TabularMonoTextStyle.copy(fontSize = 10.sp, color = tpColors.textSubtle),
                        maxLines = 1
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            // 6. Period Performance KPIs (2x2 Bento Grid — 68.dp height each, 18.dp rounded corners)
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val fourColumns = maxWidth >= 520.dp
                val tiles = listOf(
                    PerformanceKpiItem(
                        title = if (isId) "Sesi Terbaik (Naik)" else "Best Gain Session",
                        value = summary.bestSession?.let { formatSignedMoney(it.intervalDeltaUsd) } ?: "—",
                        caption = summary.bestSession?.label ?: "",
                        accent = tpColors.greenText
                    ),
                    PerformanceKpiItem(
                        title = if (isId) "Sesi Terburuk (Turun)" else "Deepest Dip Session",
                        value = summary.worstSession?.let { formatSignedMoney(it.intervalDeltaUsd) } ?: "—",
                        caption = summary.worstSession?.label ?: "",
                        accent = tpColors.redText
                    ),
                    PerformanceKpiItem(
                        title = if (isId) "Rasio Sesi Naik" else "Up-Session Win Rate",
                        value = "${String.format(Locale.US, "%.0f", summary.winRatePct)}%",
                        caption = "${summary.winningSessions}▲ / ${summary.losingSessions}▼",
                        accent = tpColors.blueAccent
                    ),
                    PerformanceKpiItem(
                        title = if (isId) "Drawdown Maks" else "Max Drawdown",
                        value = PriceFormatter.formatPercent(summary.maxDrawdownPct),
                        caption = selectedPeriod.label,
                        accent = if (summary.maxDrawdownPct < -0.01) tpColors.redText else tpColors.textPrimary
                    )
                )

                if (fourColumns) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        tiles.forEach { kpi ->
                            PerformanceKpiTile(kpi = kpi, modifier = Modifier.weight(1f))
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PerformanceKpiTile(kpi = tiles[0], modifier = Modifier.weight(1f))
                            PerformanceKpiTile(kpi = tiles[1], modifier = Modifier.weight(1f))
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PerformanceKpiTile(kpi = tiles[2], modifier = Modifier.weight(1f))
                            PerformanceKpiTile(kpi = tiles[3], modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // 7. Balanced 2-Column 3D Liquid Glass Footer Capsules
            val gainer = summary.topGainer
            val loser = summary.topLoser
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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 42.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (gainer != null) {
                    AttributionPill(
                        label = if (isId) "Naik" else "Top +",
                        symbol = gainer.asset.symbol,
                        deltaText = PriceFormatter.formatPercent(gainer.deltaPct),
                        isGain = gainer.deltaUsd >= 0.0,
                        badgeSp = adaptive.constrainedBadgeSp(10.5f),
                        onClick = {
                            haptics.tap()
                            onSelectAsset(gainer.asset)
                        },
                        modifier = Modifier.weight(1f)
                    )
                } else {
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
                            text = "${if (isId) "Awal" else "Start"}: ${formatMoney(startPortfolioVal, compact = true)}",
                            style = TabularMonoTextStyle.copy(
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = tpColors.textSecondary
                            ),
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (loser != null && loser.asset.tvSymbol != gainer?.asset?.tvSymbol) {
                    AttributionPill(
                        label = if (isId) "Turun" else "Drag -",
                        symbol = loser.asset.symbol,
                        deltaText = PriceFormatter.formatPercent(loser.deltaPct),
                        isGain = loser.deltaUsd >= 0.0,
                        badgeSp = adaptive.constrainedBadgeSp(10.5f),
                        onClick = {
                            haptics.tap()
                            onSelectAsset(loser.asset)
                        },
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 42.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        lerp(deltaBadgeBg, Color.White, if (tpColors.isDark) 0.06f else 0.25f),
                                        deltaBadgeBg
                                    )
                                )
                            )
                            .border(0.85.dp, deltaTint.copy(alpha = 0.30f), CircleShape)
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${if (isId) "Kini" else "Now"}: ${formatMoney(activePortfolioVal, compact = true)} (${PriceFormatter.formatPercent(displayReturnPct)})",
                            style = TabularMonoTextStyle.copy(
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = deltaTint
                            ),
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

private data class PerformanceKpiItem(
    val title: String,
    val value: String,
    val caption: String,
    val accent: Color
)

@Composable
private fun PerformanceKpiTile(
    kpi: PerformanceKpiItem,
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
                text = kpi.title,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.sp,
                    color = tpColors.textMuted
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = kpi.value,
                style = TabularMonoTextStyle.copy(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = kpi.accent
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = kpi.caption.ifBlank { "—" },
                style = TabularMonoTextStyle.copy(
                    fontSize = 9.5.sp,
                    color = tpColors.textSubtle
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AttributionPill(
    label: String,
    symbol: String,
    deltaText: String,
    isGain: Boolean,
    badgeSp: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tpColors = TradePulseTheme.colors
    val bg = if (isGain) tpColors.greenSoft else tpColors.redSoft
    val ink = if (isGain) tpColors.greenText else tpColors.redText

    Row(
        modifier = modifier
            .height(40.dp)
            .clip(CircleShape)
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                imageVector = if (isGain) Icons.Rounded.TrendingUp else Icons.Rounded.TrendingDown,
                contentDescription = null,
                tint = ink,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = "$label · $symbol",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = badgeSp.sp,
                    fontWeight = FontWeight.Bold,
                    color = ink
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(4.dp))
        Text(
            text = deltaText,
            style = TabularMonoTextStyle.copy(
                fontSize = badgeSp.sp,
                fontWeight = FontWeight.Bold,
                color = ink
            ),
            maxLines = 1
        )
    }
}
