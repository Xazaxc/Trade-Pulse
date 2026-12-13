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
 * Redesigned with Apple HIG Bento layout: luminous bright sky-blue hero surface, crisp deep
 * sapphire typography, frosted white telemetry wells, and rich emerald stock-chart gain pills,
 * with zero BoxWithConstraints / IntrinsicSize dependencies for 100% crash safety on all devices.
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
    val innerWellShape = RoundedCornerShape(ConcentricTokens.innerCorner(heroRadius, 12.dp))
    val subTileShape = RoundedCornerShape(ConcentricTokens.WellRadius)

    val heroInk = tpColors.textPrimary
    val heroSubInk = tpColors.textMuted
    val recessedWellBg = tpColors.subtleSurface
    val recessedWellBorder = tpColors.cardBorder
    val subTileBg = if (tpColors.isDark) Color(0xFF1C1C1E) else Color.White
    val gainBadgeBg = tpColors.greenSoft
    val gainBadgeInk = tpColors.greenText
    val lossBadgeBg = tpColors.redSoft
    val lossBadgeInk = tpColors.redText

    val updatedLabel = remember(summary.lastPriceUpdateMillis, isId) {
        if (summary.lastPriceUpdateMillis > 0L) {
            val timeStr = SimpleDateFormat("HH:mm", Locale.getDefault())
                .format(Date(summary.lastPriceUpdateMillis))
            if (isId) "Sinkron $timeStr" else "Sync $timeStr"
        } else {
            if (isId) "Portofolio siap" else "Portfolio ready"
        }
    }

    Surface(
        shape = heroShape,
        color = tpColors.cardBg,
        border = BorderStroke(0.85.dp, tpColors.cardBorder),
        shadowElevation = if (tpColors.isDark) 2.dp else 4.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("persistent_holdings_summary_widget")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top Header Row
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
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(tpColors.blueSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AccountBalanceWallet,
                            contentDescription = if (isId) "Ringkasan Aset Saya" else "My Holdings Summary",
                            tint = tpColors.blueOnSoft,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            text = if (isId) "RINGKASAN KEKAYAAN" else "HOLDINGS SUMMARY",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.7.sp,
                                color = heroSubInk
                            ),
                            maxLines = 1,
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
                        Text(
                            text = if (combinedPositionsCount > 0) {
                                if (isId) {
                                    if (goldPositionsCount > 0) {
                                        "$combinedPositionsCount posisi (incl. Emas) • $updatedLabel"
                                    } else {
                                        "$combinedPositionsCount posisi aktif • $updatedLabel"
                                    }
                                } else {
                                    if (goldPositionsCount > 0) {
                                        "$combinedPositionsCount positions (incl. Gold) • $updatedLabel"
                                    } else {
                                        "$combinedPositionsCount active positions • $updatedLabel"
                                    }
                                }
                            } else {
                                if (isId) "Pantau saham, kripto & emas otomatis" else "Track stocks, crypto & gold live"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = tpColors.textSecondary
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                FilledTonalButton(
                    onClick = onQuickAddHolding,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 13.dp, vertical = 6.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = tpColors.blueAccent,
                        contentColor = Color.White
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
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }

            if (combinedPositionsCount == 0) {
                // Concentric recessed quick-start card + 2 live market conversion metrics
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(innerWellShape)
                        .background(recessedWellBg)
                        .border(0.75.dp, recessedWellBorder, innerWellShape)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = if (isId) "Mulai Catat Kekayaan Anda" else "Start Tracking Your Wealth",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = heroInk
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (isId) {
                                    "Ketuk + Tambah untuk memantau laba-rugi saham, kripto & emas secara otomatis."
                                } else {
                                    "Tap + Add to compute live P&L across stocks, crypto & gold."
                                },
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = heroSubInk,
                                    lineHeight = 15.sp
                                ),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Surface(
                            shape = CircleShape,
                            color = tpColors.greenSoft,
                            border = BorderStroke(0.75.dp, tpColors.greenText.copy(alpha = 0.28f)),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(CircleShape)
                                .clickable(onClick = onOpenPortfolio)
                                .testTag("main_holdings_open_portfolio_button")
                        ) {
                            Text(
                                text = if (isId) "Portofolio" else "Portfolio",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = tpColors.greenText
                                ),
                                modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp)
                            )
                        }
                    }

                    // Crisp 2-metric Bento bar inside Recessed Well
                    EqualHeightBentoRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalSpacing = 8.dp
                    ) {
                        WealthMiniStatTile(
                            label = if (isId) "Total Modal Pokok" else "Cost Basis",
                            value = formatUnifiedCurrency(0.0, false),
                            valueColor = heroInk,
                            bgColor = subTileBg,
                            shape = subTileShape,
                            modifier = Modifier.fillMaxWidth()
                        )
                        WealthMiniStatTile(
                            label = if (isId) "Kurs USD/IDR Live" else "Live USD/IDR",
                            value = "Rp ${String.format(Locale.US, "%,.0f", effectiveRate)}",
                            valueColor = tpColors.blueOnSoft,
                            bgColor = subTileBg,
                            shape = subTileShape,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            } else {
                // Active Holdings: Hero Total Wealth + Sparkline + 2-Stat Bento Strip inside Recessed Well
                val totalWealthFormatted = formatUnifiedCurrency(combinedAssetValueUsd, false)
                val stackSparkline = summary.historicalValueTimeline.size >= 2 &&
                    (adaptive.screenWidthDp < 350f || fontScale >= 1.20f || totalWealthFormatted.length >= 16)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(innerWellShape)
                        .background(recessedWellBg)
                        .border(0.75.dp, recessedWellBorder, innerWellShape)
                        .padding(13.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = if (goldPositionsCount > 0) {
                                    if (isId) "Total Kekayaan (Aset + Emas)" else "Total Wealth (Assets + Gold)"
                                } else {
                                    if (isId) "Total Nilai Kekayaan Aktif" else "Total Active Asset Value"
                                },
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = heroSubInk,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            AutoFitSingleLineText(
                                text = totalWealthFormatted,
                                style = TabularMonoTextStyle.copy(
                                    fontSize = 26.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = heroInk,
                                    letterSpacing = (-0.6).sp
                                ),
                                minFontSize = 16.sp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("main_holdings_total_value_text"),
                                screenId = "markets_wealth_card",
                                nodeId = "wealth_total_value"
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f, fill = false)
                                        .clip(CircleShape)
                                        .background(if (pnlPositive) gainBadgeBg else lossBadgeBg)
                                ) {
                                    val sign = if (pnlPositive) "+" else "-"
                                    Row(
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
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
                                                fontWeight = FontWeight.Bold,
                                                color = if (pnlPositive) gainBadgeInk else lossBadgeInk
                                            ),
                                            minFontSize = 9.sp,
                                            screenId = "markets_wealth_card",
                                            nodeId = "wealth_pnl_badge"
                                        )
                                    }
                                }

                                if (summary.historicalValueTimeline.size >= 2) {
                                    val hPrefix = if (histPositive) "+" else ""
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(subTileBg)
                                            .padding(horizontal = 7.dp, vertical = 3.5.dp)
                                    ) {
                                        Text(
                                            text = "$hPrefix${PriceFormatter.formatPercent(summary.historicalChangePct)}",
                                            style = TabularMonoTextStyle.copy(
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (histPositive) tpColors.greenText else tpColors.redText
                                            ),
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }

                        if (summary.historicalValueTimeline.size >= 2 && !stackSparkline) {
                            Spacer(modifier = Modifier.width(8.dp))
                            HoldingsHistorySparkline(
                                values = summary.historicalValueTimeline,
                                lineColor = if (histPositive) tpColors.greenAccent else tpColors.redAccent,
                                modifier = Modifier
                                    .width(84.dp)
                                    .height(46.dp)
                            )
                        }
                    }

                    if (stackSparkline) {
                        HoldingsHistorySparkline(
                            values = summary.historicalValueTimeline,
                            lineColor = if (histPositive) tpColors.greenAccent else tpColors.redAccent,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(34.dp)
                        )
                    }

                    // High-density 2-tile Modal Pokok + Emas/Histori Bento strip
                    EqualHeightBentoRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalSpacing = 8.dp
                    ) {
                        WealthMiniStatTile(
                            label = if (isId) "Total Modal Pokok" else "Total Cost Basis",
                            value = formatUnifiedCurrency(combinedCostBasisUsd, false),
                            valueColor = heroInk,
                            bgColor = subTileBg,
                            shape = subTileShape,
                            modifier = Modifier.fillMaxWidth(),
                            nodeId = "wealth_cost_basis"
                        )
                        WealthMiniStatTile(
                            label = if (goldPositionsCount > 0) {
                                if (isId) "Porsi Emas (${String.format(Locale.US, "%.2f", goldSummary?.totalGrams ?: 0.0)} gr)" else "Gold (${String.format(Locale.US, "%.2f", goldSummary?.totalGrams ?: 0.0)}g)"
                            } else {
                                if (isId) "Kurs & Bar Sinkron" else "FX & Synced Bars"
                            },
                            value = if (goldPositionsCount > 0) {
                                formatUnifiedCurrency(goldValueUsd, false)
                            } else {
                                "Rp ${String.format(Locale.US, "%,.0f", effectiveRate)} • ${summary.historicalPriceUpdatesCount}"
                            },
                            valueColor = if (goldPositionsCount > 0) tpColors.amberText else tpColors.blueOnSoft,
                            bgColor = subTileBg,
                            shape = subTileShape,
                            modifier = Modifier.fillMaxWidth(),
                            nodeId = "wealth_secondary_metric"
                        )
                    }
                }

                // Top 3 Positions Pill Strip + Gold Portfolio Strip inside Recessed Well
                val topPositions = remember(summary.holdings) { summary.holdings.take(3) }
                if (topPositions.isNotEmpty() || goldPositionsCount > 0) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(innerWellShape)
                            .background(recessedWellBg)
                            .border(0.75.dp, recessedWellBorder, innerWellShape)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        if (goldPositionsCount > 0 && goldSummary != null) {
                            GoldMiniSummaryRow(
                                goldSummary = goldSummary,
                                formattedValue = formatUnifiedCurrency(goldValueUsd, false),
                                isId = isId,
                                onClick = onOpenGoldTab
                            )
                            if (topPositions.isNotEmpty()) {
                                HorizontalDivider(
                                    thickness = 0.5.dp,
                                    color = tpColors.hairline,
                                    modifier = Modifier.padding(horizontal = 4.dp)
                                )
                            }
                        }
                        topPositions.forEachIndexed { idx, holding ->
                            HoldingMiniSummaryRow(
                                holding = holding,
                                formatCurrency = { usd -> formatUnifiedCurrency(usd, false) },
                                onClick = {
                                    onSelectAsset(resolveAssetFromHolding(holding))
                                }
                            )
                            if (idx < topPositions.lastIndex) {
                                HorizontalDivider(
                                    thickness = 0.5.dp,
                                    color = tpColors.hairline,
                                    modifier = Modifier.padding(horizontal = 4.dp)
                                )
                            }
                        }
                    }
                }

                // Capsule Footer Action Link into Full Portfolio
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(CircleShape)
                        .background(tpColors.blueSoft)
                        .clickable(onClick = onOpenPortfolio)
                        .minimumInteractiveComponentSize()
                        .padding(horizontal = 14.dp, vertical = 9.dp)
                        .testTag("main_holdings_open_portfolio_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (isId) "Lihat detail portofolio & riwayat harga" else "View full portfolio & price history",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = tpColors.blueOnSoft
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        tint = tpColors.blueOnSoft,
                        modifier = Modifier.size(16.dp)
                    )
                }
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
    shape: RoundedCornerShape,
    modifier: Modifier = Modifier,
    nodeId: String? = null
) {
    val tpColors = TradePulseTheme.colors
    Column(
        modifier = modifier
            .clip(shape)
            .background(bgColor)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                color = tpColors.textMuted
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (nodeId != null) {
            AutoFitSingleLineText(
                text = value,
                style = TabularMonoTextStyle.copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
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
                    fontWeight = FontWeight.Bold,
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
    val tpColors = TradePulseTheme.colors
    val asset = remember(holding.entity.tvSymbol, holding.entity.symbol) {
        resolveAssetFromHolding(holding)
    }
    val pnlPos = holding.unrealizedPnlUsd >= 0.0
    val rowInk = tpColors.textPrimary
    val rowSubInk = tpColors.textMuted

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ConcentricTokens.WellRadius))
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
                    .background(if (pnlPos) tpColors.greenSoft else tpColors.redSoft)
                    .padding(horizontal = 7.dp, vertical = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = PriceFormatter.formatPercent(holding.unrealizedPnlPct),
                    style = TabularMonoTextStyle.copy(
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (pnlPos) tpColors.greenText else tpColors.redText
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
    val tpColors = TradePulseTheme.colors
    val goldAccent = tpColors.amberText
    val goldBg = tpColors.amberSoft
    val pnlPos = goldSummary.totalUnrealizedMarketPnlPct >= 0.0
    val rowInk = tpColors.textPrimary
    val rowSubInk = tpColors.textMuted

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ConcentricTokens.WellRadius))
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
                    .background(goldBg),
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
                    .background(if (pnlPos) tpColors.greenSoft else tpColors.redSoft)
                    .padding(horizontal = 7.dp, vertical = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = PriceFormatter.formatPercent(goldSummary.totalUnrealizedMarketPnlPct),
                    style = TabularMonoTextStyle.copy(
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (pnlPos) tpColors.greenText else tpColors.redText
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
