package com.example.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.TrendingDown
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AssetCategory
import com.example.data.HoldingsHistoricalSummary
import com.example.data.ResolvedAsset
import com.example.data.SymbolResolver
import com.example.data.ValuedUserHolding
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
 * Persistent main-screen holdings summary card backed by Room [com.example.data.local.UserHoldingEntity],
 * Live/Antam Gold [GoldPortfolioSummary], and historical candle price updates.
 *
 * Apple HIG All-Blue Hero Bento layout: luminous sky-to-royal blue gradient, translucent blue-tinted
 * glass wells, crisp white typography, contrasting white `+ Tambah` CTA, emerald glass gain badges,
 * and WCAG AA+ Coral Red loss badges (zero white inner boxes, zero dark maroon).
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
    val adaptive = TradePulseTheme.adaptive
    val isId = language == AppLanguage.ID
    val effectiveRate = usdToIdrRate.takeIf { it.isFinite() && it > 100.0 } ?: 16_350.0
    val fontScale = LocalDensity.current.fontScale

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
    val innerWellShape = RoundedCornerShape(16.dp)
    val subTileShape = RoundedCornerShape(14.dp)

    val heroHeaderInk = AppleHigHeroPalette.HeroTextPrimary
    val heroHeaderSubInk = AppleHigHeroPalette.HeroTextSecondary
    val heroInk = AppleHigHeroPalette.HeroTextPrimary
    val heroSubInk = AppleHigHeroPalette.HeroTextSecondary
    val glassWellBg = AppleHigHeroPalette.GlassWellBg
    val glassSubTileBg = AppleHigHeroPalette.GlassSubTileBg
    val glassBorder = AppleHigHeroPalette.GlassWellBorder
    val gainBadgeBg = AppleHigHeroPalette.HeroGainBg
    val gainBadgeBorder = AppleHigHeroPalette.HeroGainBorder
    val gainBadgeInk = AppleHigHeroPalette.HeroGainText
    val lossBadgeBg = AppleHigHeroPalette.HeroLossBg
    val lossBadgeBorder = AppleHigHeroPalette.HeroLossBorder
    val lossBadgeInk = AppleHigHeroPalette.HeroLossText

    val updatedLabel = remember(summary.lastPriceUpdateMillis, isId) {
        if (summary.lastPriceUpdateMillis > 0L) {
            val timeStr = SimpleDateFormat("HH:mm", Locale.getDefault())
                .format(Date(summary.lastPriceUpdateMillis))
            if (isId) "Sinkron $timeStr" else "Sync $timeStr"
        } else {
            if (isId) "Portofolio siap" else "Portfolio ready"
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
                    Color(0xFF0A84FF).copy(alpha = 0.34f)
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
        // Specular top-left glass sheen
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.radialGradient(
                        colorStops = arrayOf(
                            0.0f to Color.White.copy(alpha = 0.26f),
                            0.55f to Color.White.copy(alpha = 0.06f),
                            1.0f to Color.Transparent
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Minimal Header Row: Total Kekayaan + Quick Add CTA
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
                            .background(Color.White.copy(alpha = 0.20f))
                            .border(0.8.dp, glassBorder, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AccountBalanceWallet,
                            contentDescription = if (isId) "Total Kekayaan" else "Total Wealth",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(
                        text = if (isId) "Total Kekayaan" else "Total Wealth",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.2.sp,
                            color = heroHeaderInk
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
                }

                Spacer(modifier = Modifier.width(8.dp))

                // Contrasting white primary action pill on the all-blue hero card
                FilledTonalButton(
                    onClick = onQuickAddHolding,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 13.dp, vertical = 6.dp),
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

            // Focused Total Wealth Amount + Total Wealth Curve inside translucent glass well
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
            val curvePositive = if (summary.historicalValueTimeline.size >= 2) histPositive else pnlPositive

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(innerWellShape)
                    .background(glassWellBg)
                    .border(1.dp, glassBorder, innerWellShape)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    AutoFitSingleLineText(
                        text = totalWealthFormatted,
                        style = TabularMonoTextStyle.copy(
                            fontSize = 26.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = heroInk,
                            letterSpacing = (-0.5).sp
                        ),
                        minFontSize = 16.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("main_holdings_total_value_text"),
                        screenId = "markets_wealth_card",
                        nodeId = "wealth_total_value"
                    )

                    if (combinedPositionsCount > 0) {
                        val sign = if (pnlPositive) "+" else "-"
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
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = if (pnlPositive) Icons.Rounded.TrendingUp else Icons.Rounded.TrendingDown,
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
                                    minFontSize = 9.sp,
                                    screenId = "markets_wealth_card",
                                    nodeId = "wealth_pnl_badge"
                                )
                            }
                        }
                    }
                }

                if (curveTimeline.size >= 2) {
                    HoldingsHistorySparkline(
                        values = curveTimeline,
                        lineColor = if (curvePositive) Color(0xFF86EFAC) else Color(0xFFFFB4AE),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(58.dp)
                            .testTag("main_holdings_wealth_curve")
                    )
                } else {
                    Text(
                        text = if (isId) {
                            "Ketuk + Tambah untuk mulai memantau kurva total kekayaan Anda."
                        } else {
                            "Tap + Add to start tracking your total wealth curve."
                        },
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = heroSubInk,
                            lineHeight = 16.sp
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Clean Footer Action Link: Detail Portofolio & Riwayat Harga
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.18f))
                    .border(1.dp, glassBorder, CircleShape)
                    .clickable(onClick = onOpenPortfolio)
                    .minimumInteractiveComponentSize()
                    .padding(horizontal = 14.dp, vertical = 9.dp)
                    .testTag("main_holdings_open_portfolio_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (isId) "Detail Portofolio & Riwayat Harga" else "Portfolio Details & Price History",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = heroInk
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    tint = heroInk,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun WealthMiniStatTile(
    label: String,
    value: String,
    valueColor: Color,
    bgColor: Color,
    borderColor: Color,
    shape: RoundedCornerShape,
    modifier: Modifier = Modifier,
    nodeId: String? = null
) {
    Column(
        modifier = modifier
            .clip(shape)
            .background(bgColor)
            .border(0.85.dp, borderColor, shape)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 9.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = AppleHigHeroPalette.HeroTextSecondary
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (nodeId != null) {
            AutoFitSingleLineText(
                text = value,
                style = TabularMonoTextStyle.copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = valueColor
                ),
                minFontSize = 9.5.sp,
                modifier = Modifier.fillMaxWidth(),
                screenId = "markets_wealth_card",
                nodeId = nodeId
            )
        } else {
            Text(
                text = value,
                style = TabularMonoTextStyle.copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = valueColor
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun HoldingMiniSummaryRow(
    holding: ValuedUserHolding,
    formatCurrency: (Double) -> String,
    onClick: () -> Unit
) {
    val asset = remember(holding.entity.tvSymbol, holding.entity.symbol) {
        resolveAssetFromHolding(holding)
    }
    val pnlPos = holding.unrealizedPnlUsd >= 0.0
    val rowInk = AppleHigHeroPalette.HeroTextPrimary
    val rowSubInk = AppleHigHeroPalette.HeroTextSecondary
    val badgeBg = if (pnlPos) AppleHigHeroPalette.HeroGainBg else AppleHigHeroPalette.HeroLossBg
    val badgeBorder = if (pnlPos) AppleHigHeroPalette.HeroGainBorder else AppleHigHeroPalette.HeroLossBorder
    val badgeInk = if (pnlPos) AppleHigHeroPalette.HeroGainText else AppleHigHeroPalette.HeroLossText

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .minimumInteractiveComponentSize()
            .padding(horizontal = 4.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            AssetLogoAvatar(asset = asset, size = 30.dp)
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = holding.entity.symbol,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = rowInk
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val qtyStr = if (holding.entity.quantity % 1.0 == 0.0) {
                    holding.entity.quantity.toLong().toString()
                } else {
                    String.format(Locale.US, "%.4f", holding.entity.quantity).trimEnd('0').trimEnd('.')
                }
                Text(
                    text = "$qtyStr × ${formatCurrency(holding.resolvedPriceUsd)}",
                    style = TabularMonoTextStyle.copy(
                        fontSize = 11.sp,
                        color = rowSubInk
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier.padding(start = 8.dp)
        ) {
            AutoFitSingleLineText(
                text = formatCurrency(holding.totalValueUsd),
                style = TabularMonoTextStyle.copy(
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = rowInk
                ),
                minFontSize = 10.sp
            )
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(badgeBg)
                    .border(0.75.dp, badgeBorder, CircleShape)
                    .padding(horizontal = 7.dp, vertical = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "${if (pnlPos) "▲ " else "▼ "}${PriceFormatter.formatPercent(holding.unrealizedPnlPct)}",
                    style = TabularMonoTextStyle.copy(
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = badgeInk
                    ),
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
private fun GoldMiniSummaryRow(
    goldSummary: GoldPortfolioSummary,
    formattedValue: String,
    isId: Boolean,
    onClick: () -> Unit
) {
    val goldAccent = Color(0xFFFDE68A)
    val goldBg = Color(0xFFF59E0B).copy(alpha = 0.28f)
    val pnlPos = goldSummary.totalUnrealizedMarketPnlPct >= 0.0
    val rowInk = AppleHigHeroPalette.HeroTextPrimary
    val rowSubInk = AppleHigHeroPalette.HeroTextSecondary
    val badgeBg = if (pnlPos) AppleHigHeroPalette.HeroGainBg else AppleHigHeroPalette.HeroLossBg
    val badgeBorder = if (pnlPos) AppleHigHeroPalette.HeroGainBorder else AppleHigHeroPalette.HeroLossBorder
    val badgeInk = if (pnlPos) AppleHigHeroPalette.HeroGainText else AppleHigHeroPalette.HeroLossText

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .minimumInteractiveComponentSize()
            .padding(horizontal = 4.dp, vertical = 5.dp)
            .testTag("main_holdings_gold_summary_row"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(goldBg)
                    .border(0.75.dp, Color(0xFFFDE68A).copy(alpha = 0.45f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Diamond,
                    contentDescription = if (isId) "Portofolio Emas" else "Gold Portfolio",
                    tint = goldAccent,
                    modifier = Modifier.size(16.dp)
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = if (isId) "Emas (Digital & Fisik)" else "Gold (Digital & Physical)",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = rowInk
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val gramStr = String.format(Locale.US, "%.2f", goldSummary.totalGrams).trimEnd('0').trimEnd('.')
                Text(
                    text = if (isId) "$gramStr gr • ${goldSummary.positions.size} kepemilikan" else "${gramStr}g • ${goldSummary.positions.size} positions",
                    style = TabularMonoTextStyle.copy(
                        fontSize = 11.sp,
                        color = rowSubInk
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier.padding(start = 8.dp)
        ) {
            AutoFitSingleLineText(
                text = formattedValue,
                style = TabularMonoTextStyle.copy(
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = rowInk
                ),
                minFontSize = 10.sp
            )
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(badgeBg)
                    .border(0.75.dp, badgeBorder, CircleShape)
                    .padding(horizontal = 7.dp, vertical = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "${if (pnlPos) "▲ " else "▼ "}${PriceFormatter.formatPercent(goldSummary.totalUnrealizedMarketPnlPct)}",
                    style = TabularMonoTextStyle.copy(
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = badgeInk
                    ),
                    maxLines = 1,
                    softWrap = false
                )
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

        val padY = 4.dp.toPx()
        val usableH = (size.height - padY * 2f).coerceAtLeast(1f)
        val stepX = size.width / (valid.size - 1).coerceAtLeast(1)

        val linePath = Path()
        val fillPath = Path()
        var lastPoint = Offset.Zero

        valid.forEachIndexed { idx, value ->
            val x = idx * stepX
            val ratio = ((value - minVal) / range).toFloat().coerceIn(0f, 1f)
            val y = padY + usableH * (1f - ratio)
            if (idx == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, size.height)
                fillPath.lineTo(x, y)
            } else {
                linePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
            if (idx == valid.lastIndex) {
                lastPoint = Offset(x, y)
            }
        }
        fillPath.lineTo(lastPoint.x, size.height)
        fillPath.close()

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(lineColor.copy(alpha = 0.34f), lineColor.copy(alpha = 0.04f))
            )
        )
        drawPath(
            path = linePath,
            color = lineColor,
            style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawCircle(
            color = Color.White,
            radius = 3.5.dp.toPx(),
            center = lastPoint
        )
        drawCircle(
            color = lineColor,
            radius = 2.dp.toPx(),
            center = lastPoint
        )
    }
}

private fun resolveAssetFromHolding(holding: ValuedUserHolding): ResolvedAsset {
    val entity = holding.entity
    val rawTv = entity.tvSymbol.trim()
    val rawSym = entity.symbol.trim().ifBlank { rawTv.substringAfter(':', rawTv).trim() }
    val matched = SymbolResolver.POPULAR_ASSETS_INDEX.find {
        (rawTv.isNotBlank() && it.tvSymbol.equals(rawTv, ignoreCase = true)) ||
            (rawSym.isNotBlank() && it.symbol.equals(rawSym, ignoreCase = true))
    }
    if (matched != null) return matched

    val lookupKey = rawTv.ifBlank { rawSym }
    if (lookupKey.isBlank()) {
        return SymbolResolver.POPULAR_ASSETS_INDEX.first()
    }
    val fallbackResolved = SymbolResolver.resolveAssetSymbol(lookupKey)
    val cat = AssetCategory.entries.firstOrNull { it.name.equals(entity.category, ignoreCase = true) }
        ?: fallbackResolved.category
    val safeSymbol = rawSym.ifBlank { fallbackResolved.symbol }.uppercase()
    val safeTv = rawTv.ifBlank { fallbackResolved.tvSymbol }.uppercase()
    val safeData = entity.dataSymbol.trim().ifBlank { fallbackResolved.dataSymbol }
    val safeExchange = entity.exchange.trim().ifBlank { fallbackResolved.exchange }
    val safeName = entity.displayName.trim().ifBlank { safeSymbol }
    return ResolvedAsset(
        symbol = safeSymbol,
        tvSymbol = safeTv,
        dataSymbol = safeData,
        binanceSymbol = fallbackResolved.binanceSymbol
            ?: if (cat == AssetCategory.CRYPTO) "${safeSymbol}USDT" else null,
        displayName = safeName,
        exchange = safeExchange,
        category = cat,
        benchmarkSymbol = when (cat) {
            AssetCategory.IDX_STOCK -> "IDX:COMPOSITE"
            AssetCategory.CRYPTO -> "BINANCE:BTCUSDT"
            else -> fallbackResolved.benchmarkSymbol
        },
        tvLogoId = fallbackResolved.tvLogoId
    )
}
