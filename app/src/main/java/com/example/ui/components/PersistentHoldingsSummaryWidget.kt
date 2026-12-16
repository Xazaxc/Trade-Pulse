package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.HoldingsHistoricalSummary
import com.example.data.ResolvedAsset
import com.example.domain.GoldPortfolioSummary
import com.example.ui.theme.AppleGreen
import com.example.ui.theme.AppleHigHeroPalette
import com.example.ui.theme.ConcentricTokens
import com.example.ui.theme.TabularMonoTextStyle
import com.example.ui.theme.TradePulseTheme
import com.example.util.AppLanguage
import com.example.util.DisplayCurrency
import com.example.util.PriceFormatter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

/**
 * Persistent main-screen Total Wealth hero card backed by Room [com.example.data.local.UserHoldingEntity],
 * Live/Antam Gold [GoldPortfolioSummary], and historical candle price updates.
 *
 * Apple Wallet / Apple Stocks–inspired luminous blue hero bento: displays Total Wealth,
 * vivid chart-green/chart-red performance badge, an elevated frosted-glass wealth curve stage
 * with smooth Bezier line, reference gridlines, min/max scale labels, and direct navigation to
 * Portfolio Details & Price History.
 */
@Composable
fun PersistentHoldingsSummaryWidget(
    summary: HoldingsHistoricalSummary,
    currency: DisplayCurrency,
    usdToIdrRate: Double,
    language: AppLanguage,
    onOpenPortfolio: () -> Unit,
    onQuickAddHolding: () -> Unit,
    onSelectAsset: (ResolvedAsset) -> Unit,
    modifier: Modifier = Modifier,
    goldSummary: GoldPortfolioSummary? = null,
    onOpenGoldTab: () -> Unit = onOpenPortfolio
) {
    val tpColors = TradePulseTheme.colors
    val isId = language == AppLanguage.ID
    val effectiveRate = usdToIdrRate.takeIf { it.isFinite() && it > 100.0 } ?: 16_350.0

    val formatUnifiedCurrency: (Double, Boolean) -> String = { amountUsd, compact ->
        if (currency == DisplayCurrency.IDR) {
            PriceFormatter.formatIdr(amountUsd * effectiveRate, compact = compact)
        } else {
            PriceFormatter.formatUsd(amountUsd, compact = compact)
        }
    }

    val goldPositionsCount = goldSummary?.positions?.size ?: 0
    val goldValueUsd = (goldSummary?.totalCurrentValueIdr ?: 0.0) / effectiveRate
    val goldCostUsd = (goldSummary?.totalCostBasisIdr ?: 0.0) / effectiveRate
    val combinedAssetValueUsd = summary.totalAssetValueUsd + goldValueUsd
    val combinedCostBasisUsd = summary.totalCostBasisUsd + goldCostUsd
    val combinedPnlUsd = combinedAssetValueUsd - combinedCostBasisUsd
    val combinedPnlPct = if (combinedCostBasisUsd > 0.0) (combinedPnlUsd / combinedCostBasisUsd) * 100.0 else 0.0
    val combinedPositionsCount = summary.holdingsCount + goldPositionsCount

    val pnlPositive = combinedPnlUsd >= 0.0
    val histPositive = summary.historicalChangeUsd >= 0.0
    val heroRadius = ConcentricTokens.HeroRadius
    val heroShape = RoundedCornerShape(heroRadius)
    val chartStageShape = RoundedCornerShape(20.dp)

    val heroInk = AppleHigHeroPalette.HeroTextPrimary
    val heroSubInk = AppleHigHeroPalette.HeroTextSecondary
    val glassWellBg = AppleHigHeroPalette.GlassWellBg
    val glassBorder = AppleHigHeroPalette.GlassWellBorder
    val gainBadgeBg = AppleHigHeroPalette.HeroGainBg
    val gainBadgeBorder = AppleHigHeroPalette.HeroGainBorder
    val gainBadgeInk = AppleHigHeroPalette.HeroGainText
    val lossBadgeBg = AppleHigHeroPalette.HeroLossBg
    val lossBadgeBorder = AppleHigHeroPalette.HeroLossBorder
    val lossBadgeInk = AppleHigHeroPalette.HeroLossText

    val updatedSubtitle = remember(summary.lastPriceUpdateMillis, isId) {
        if (summary.lastPriceUpdateMillis > 0L) {
            val timeStr = SimpleDateFormat("HH:mm", Locale.getDefault())
                .format(Date(summary.lastPriceUpdateMillis))
            if (isId) "Live • Diperbarui $timeStr" else "Live • Updated $timeStr"
        } else {
            if (isId) "Pantauan langsung" else "Live tracking"
        }
    }

    val totalWealthFormatted = formatUnifiedCurrency(combinedAssetValueUsd, false)
    val curveTimeline = remember(summary.historicalValueTimeline, combinedAssetValueUsd, combinedCostBasisUsd) {
        when {
            summary.historicalValueTimeline.size >= 2 -> summary.historicalValueTimeline
            combinedAssetValueUsd > 0.0 -> {
                val base = combinedCostBasisUsd.takeIf { it > 0.0 } ?: combinedAssetValueUsd
                listOf(base, combinedAssetValueUsd)
            }
            else -> emptyList()
        }
    }
    val validCurvePoints = remember(curveTimeline) {
        curveTimeline.filter { it.isFinite() && it > 0.0 }
    }
    val curvePositive = if (summary.historicalValueTimeline.size >= 2) histPositive else pnlPositive
    val curveAccentColor = if (curvePositive) Color(0xFF4CE876) else Color(0xFFFF7A72)
    val curveMinVal = remember(validCurvePoints) { validCurvePoints.minOrNull() }
    val curveMaxVal = remember(validCurvePoints) { validCurvePoints.maxOrNull() }
    val curveMomentumLabel = remember(validCurvePoints, curvePositive, isId) {
        if (validCurvePoints.size < 2) {
            if (isId) "Siap dipantau" else "Ready"
        } else {
            val first = validCurvePoints.first()
            val last = validCurvePoints.last()
            val pct = if (first > 0.0) ((last - first) / first) * 100.0 else 0.0
            when {
                abs(pct) < 0.05 -> if (isId) "Stabil" else "Steady"
                curvePositive -> if (isId) "Menguat" else "Rising"
                else -> if (isId) "Melemah" else "Softening"
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .ios3DHeroBevel(
                shape = heroShape,
                cornerRadius = heroRadius,
                elevation = 12.dp,
                spotColor = if (pnlPositive && combinedPositionsCount > 0) {
                    AppleGreen.copy(alpha = 0.24f)
                } else {
                    Color(0xFF007AFF).copy(alpha = 0.34f)
                },
                isDark = tpColors.isDark
            )
            .clip(heroShape)
            .background(
                Brush.linearGradient(
                    colors = if (tpColors.isDark) {
                        AppleHigHeroPalette.DarkBlueGradient
                    } else {
                        AppleHigHeroPalette.LightBlueGradient
                    }
                )
            )
            .testTag("persistent_holdings_summary_widget")
    ) {
        // Specular top-left ambient light bloom for Apple Wallet glass depth
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.radialGradient(
                        colorStops = arrayOf(
                            0.0f to Color.White.copy(alpha = 0.28f),
                            0.48f to Color.White.copy(alpha = 0.07f),
                            1.0f to Color.Transparent
                        ),
                        center = Offset(120f, 60f),
                        radius = 780f
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // 1. Header Row: Frosted Wallet Emblem + "Total Kekayaan" + Inline Live Status + "+ Tambah" CTA
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .uiSelfHealProbe(
                        screenId = "markets_wealth_card",
                        nodeId = "wealth_header_row",
                        groupId = "wealth_header",
                        rowBaselineGroup = "wealth_header_row",
                        role = com.example.domain.UiScreenRole.PORTFOLIO_ANALYTICS
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = 0.28f),
                                        Color.White.copy(alpha = 0.14f)
                                    )
                                )
                            )
                            .border(0.85.dp, glassBorder, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AccountBalanceWallet,
                            contentDescription = if (isId) "Total Kekayaan" else "Total Wealth",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = if (isId) "Total Kekayaan" else "Total Wealth",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.1.sp,
                                color = heroInk
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            onTextLayout = {
                                reportSelfHealTextLayout(
                                    screenId = "markets_wealth_card",
                                    nodeId = "wealth_header_label",
                                    role = com.example.domain.UiScreenRole.PORTFOLIO_ANALYTICS,
                                    maxLines = 1,
                                    result = it
                                )
                            }
                        )
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.15f))
                                .padding(horizontal = 7.dp, vertical = 2.5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(5.5.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF4CE876))
                            )
                            Text(
                                text = updatedSubtitle,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = heroSubInk
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                FilledTonalButton(
                    onClick = onQuickAddHolding,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = AppleHigHeroPalette.HeroAddButtonBg,
                        contentColor = AppleHigHeroPalette.HeroAddButtonContent
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("main_holdings_add_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = if (isId) "Tambah Aset" else "Add Asset",
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (isId) "Tambah" else "Add",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold)
                    )
                }
            }

            // 2. Unified Frosted-Glass Balance & Wealth Curve Stage
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(chartStageShape)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.18f),
                                glassWellBg
                            )
                        )
                    )
                    .border(0.9.dp, glassBorder, chartStageShape)
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    AutoFitSingleLineText(
                        text = totalWealthFormatted,
                        style = TabularMonoTextStyle.copy(
                            fontSize = 26.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = heroInk,
                            letterSpacing = (-0.5).sp
                        ),
                        minFontSize = 17.sp,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("main_holdings_total_value_text"),
                        screenId = "markets_wealth_card",
                        nodeId = "wealth_total_value"
                    )

                    Spacer(modifier = Modifier.width(8.dp))

                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.15f))
                            .border(0.6.dp, Color.White.copy(alpha = 0.24f), CircleShape)
                            .padding(horizontal = 9.dp, vertical = 3.5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(curveAccentColor)
                        )
                        Text(
                            text = curveMomentumLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (validCurvePoints.size >= 2) {
                                    if (curvePositive) gainBadgeInk else lossBadgeInk
                                } else {
                                    heroInk.copy(alpha = 0.90f)
                                }
                            ),
                            maxLines = 1
                        )
                    }
                }

                if (combinedPositionsCount > 0) {
                    val sign = if (pnlPositive) "+" else "-"
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (pnlPositive) gainBadgeBg else lossBadgeBg)
                                .border(
                                    0.85.dp,
                                    if (pnlPositive) gainBadgeBorder else lossBadgeBorder,
                                    CircleShape
                                )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = if (pnlPositive) Icons.AutoMirrored.Rounded.TrendingUp else Icons.AutoMirrored.Rounded.TrendingDown,
                                    contentDescription = null,
                                    tint = if (pnlPositive) gainBadgeInk else lossBadgeInk,
                                    modifier = Modifier.size(13.dp)
                                )
                                AutoFitSingleLineText(
                                    text = "$sign${formatUnifiedCurrency(abs(combinedPnlUsd), true)} (${PriceFormatter.formatPercent(combinedPnlPct)})",
                                    style = TabularMonoTextStyle.copy(
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (pnlPositive) gainBadgeInk else lossBadgeInk
                                    ),
                                    minFontSize = 9.5.sp,
                                    screenId = "markets_wealth_card",
                                    nodeId = "wealth_pnl_badge"
                                )
                            }
                        }

                        Text(
                            text = if (isId) "Imbal hasil" else "Total return",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = heroSubInk
                            ),
                            maxLines = 1
                        )
                    }
                }

                if (validCurvePoints.size >= 2) {
                    HoldingsHistorySparkline(
                        values = validCurvePoints,
                        lineColor = curveAccentColor,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(72.dp)
                            .testTag("main_holdings_wealth_curve")
                    )

                    if (curveMinVal != null && curveMaxVal != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${if (isId) "Terendah" else "Low"} ${formatUnifiedCurrency(curveMinVal, true)}",
                                style = TabularMonoTextStyle.copy(
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = heroSubInk.copy(alpha = 0.88f)
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${if (isId) "Tertinggi" else "High"} ${formatUnifiedCurrency(curveMaxVal, true)}",
                                style = TabularMonoTextStyle.copy(
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = heroInk.copy(alpha = 0.92f)
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(34.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        EmptyCurveAmbientPreview(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(32.dp)
                        )
                        Text(
                            text = if (isId) {
                                "Tambahkan aset pertamamu untuk melihat grafik pertumbuhan kekayaan secara live."
                            } else {
                                "Add your first asset to watch your wealth curve update live."
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                color = heroInk.copy(alpha = 0.92f),
                                lineHeight = 15.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(end = 8.dp)
                        )
                    }
                }
            }

            // 4. Sleek Frosted-Glass Footer CTA: Detail Portofolio & Riwayat Harga
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.22f),
                                Color.White.copy(alpha = 0.14f)
                            )
                        )
                    )
                    .border(0.9.dp, glassBorder, CircleShape)
                    .clickable(onClick = onOpenPortfolio)
                    .minimumInteractiveComponentSize()
                    .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp)
                    .testTag("main_holdings_open_portfolio_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (isId) "Detail Portofolio & Riwayat Harga" else "Portfolio Details & Price History",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = heroInk
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.24f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        tint = heroInk,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun HoldingsHistorySparkline(
    values: List<Double>,
    lineColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val valid = values.filter { it.isFinite() && it > 0.0 }
        if (valid.size < 2 || size.width <= 4f || size.height <= 4f) return@Canvas

        val minVal = valid.minOrNull() ?: return@Canvas
        val maxVal = valid.maxOrNull() ?: return@Canvas
        val range = (maxVal - minVal).takeIf { it > 1e-8 } ?: (maxVal * 0.02).coerceAtLeast(1e-4)

        val padTop = 10.dp.toPx()
        val padBottom = 10.dp.toPx()
        val padRight = 8.dp.toPx()
        val usableW = (size.width - padRight).coerceAtLeast(1f)
        val usableH = (size.height - padTop - padBottom).coerceAtLeast(1f)
        val stepX = usableW / (valid.size - 1).coerceAtLeast(1)

        // Subtle dashed horizontal reference guide lines (top, mid, bottom)
        val dashEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 6.dp.toPx()), 0f)
        listOf(0f, 0.5f, 1f).forEach { frac ->
            val y = padTop + usableH * frac
            drawLine(
                color = Color.White.copy(alpha = if (frac == 0.5f) 0.16f else 0.10f),
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = 0.8.dp.toPx(),
                pathEffect = dashEffect
            )
        }

        val points = valid.mapIndexed { idx, value ->
            val x = idx * stepX
            val ratio = ((value - minVal) / range).toFloat().coerceIn(0f, 1f)
            val y = padTop + usableH * (1f - ratio)
            Offset(x, y)
        }

        // Smooth cubic Bezier spline path
        val linePath = Path().apply {
            moveTo(points.first().x, points.first().y)
            for (i in 0 until points.lastIndex) {
                val p0 = points[i]
                val p1 = points[i + 1]
                val midX = (p0.x + p1.x) * 0.5f
                cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
            }
        }

        val fillPath = Path().apply {
            addPath(linePath)
            lineTo(points.last().x, size.height)
            lineTo(points.first().x, size.height)
            close()
        }

        // Multi-stop luminous gradient fill under the curve
        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colorStops = arrayOf(
                    0.0f to lineColor.copy(alpha = 0.36f),
                    0.65f to lineColor.copy(alpha = 0.12f),
                    1.0f to Color.Transparent
                )
            )
        )

        // Soft outer luminous halo stroke
        drawPath(
            path = linePath,
            color = lineColor.copy(alpha = 0.24f),
            style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        // Crisp primary Bezier curve stroke
        drawPath(
            path = linePath,
            color = lineColor,
            style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        // Concentric glowing live endpoint beacon
        val lastPoint = points.last()
        drawCircle(
            color = lineColor.copy(alpha = 0.28f),
            radius = 8.5.dp.toPx(),
            center = lastPoint
        )
        drawCircle(
            color = Color.White,
            radius = 4.6.dp.toPx(),
            center = lastPoint
        )
        drawCircle(
            color = lineColor,
            radius = 2.6.dp.toPx(),
            center = lastPoint
        )
    }
}

@Composable
private fun EmptyCurveAmbientPreview(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 4f || h <= 4f) return@Canvas
        val path = Path().apply {
            moveTo(0f, h * 0.78f)
            cubicTo(w * 0.22f, h * 0.80f, w * 0.34f, h * 0.56f, w * 0.52f, h * 0.52f)
            cubicTo(w * 0.70f, h * 0.48f, w * 0.82f, h * 0.26f, w, h * 0.22f)
        }
        val fill = Path().apply {
            addPath(path)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        drawPath(
            path = fill,
            brush = Brush.verticalGradient(
                colors = listOf(Color.White.copy(alpha = 0.12f), Color.Transparent)
            )
        )
        drawPath(
            path = path,
            color = Color.White.copy(alpha = 0.28f),
            style = Stroke(
                width = 2.dp.toPx(),
                cap = StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx()), 0f)
            )
        )
    }
}
