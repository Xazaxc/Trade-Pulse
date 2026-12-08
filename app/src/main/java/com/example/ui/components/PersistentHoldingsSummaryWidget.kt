package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import com.example.ui.theme.AppleRed
import com.example.ui.theme.AppleSystemBlue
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
 * Styled with the exact Apple System Blue 3D Liquid Glass hero card visual language used on
 * PortfolioScreen's Total Wealth hero card so all wealth/holdings summaries stay visually unified.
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
    val subTileShape = RoundedCornerShape(ConcentricTokens.TileRadius)

    val updatedLabel = remember(summary.lastPriceUpdateMillis, isId) {
        if (summary.lastPriceUpdateMillis > 0L) {
            val timeStr = SimpleDateFormat("HH:mm", Locale.getDefault())
                .format(Date(summary.lastPriceUpdateMillis))
            if (isId) "Update historis $timeStr" else "Hist. sync $timeStr"
        } else {
            if (isId) "Basis data Room aktif" else "Room portfolio ready"
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .ios3DHeroBevel(
                shape = heroShape,
                cornerRadius = heroRadius,
                elevation = 13.dp,
                spotColor = if (pnlPositive && combinedPositionsCount > 0) {
                    AppleGreen.copy(alpha = 0.30f)
                } else {
                    Color(0xFF2DA1FF).copy(alpha = 0.32f)
                },
                isDark = tpColors.isDark
            )
            .clip(heroShape)
            .background(
                Brush.linearGradient(
                    colors = if (tpColors.isDark) {
                        listOf(Color(0xFF2DA1FF), Color(0xFF0A84FF), Color(0xFF006EE6))
                    } else {
                        listOf(Color(0xFF38ACFF), Color(0xFF0A84FF), Color(0xFF0072F5))
                    }
                )
            )
            .testTag("persistent_holdings_summary_widget")
    ) {
        // Specular top-left glass sheen matching Portfolio Total Wealth & Calculator hero cards
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.radialGradient(
                        colorStops = arrayOf(
                            0.0f to Color.White.copy(alpha = if (tpColors.isDark) 0.16f else 0.20f),
                            0.58f to Color.White.copy(alpha = 0.04f),
                            1.0f to Color.Transparent
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(13.dp),
            verticalArrangement = Arrangement.SpaceBetween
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
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.22f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AccountBalanceWallet,
                            contentDescription = if (isId) "Ringkasan Aset Saya" else "My Holdings Summary",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            text = if (isId) "RINGKASAN KEKAYAAN" else "HOLDINGS SUMMARY",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.75.sp,
                                color = Color.White.copy(alpha = 0.94f)
                            ),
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
                                if (isId) "Pantau nilai aset, saham & emas real-time" else "Track asset, stock & gold value live"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                color = Color.White.copy(alpha = 0.82f)
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                // Quick Add Asset Pill CTA matching Portfolio's Add Asset button design
                FilledTonalButton(
                    onClick = onQuickAddHolding,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = Color.White,
                        contentColor = AppleSystemBlue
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
                        text = if (isId) "Tambah Aset" else "Add Asset",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            if (combinedPositionsCount == 0) {
                // Compact Info-Dense Quick-Start + Metric Bento inside Hero when no holdings yet
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(innerWellShape)
                            .background(Color.White.copy(alpha = 0.18f))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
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
                            text = if (isId) "Belum ada posisi tersimpan" else "No saved holdings yet",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        )
                        Text(
                            text = if (isId) {
                                "Ketuk Tambah Aset untuk menghitung total kekayaan saham, kripto & emas secara otomatis."
                            } else {
                                "Tap Add Asset to compute total wealth across stocks, crypto & gold automatically."
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = Color.White.copy(alpha = 0.85f),
                                lineHeight = 15.sp
                            ),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.24f))
                            .clickable(onClick = onOpenPortfolio)
                            .padding(horizontal = 13.dp, vertical = 9.dp)
                            .testTag("main_holdings_open_portfolio_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (isId) "Portofolio" else "Portfolio",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(subTileShape)
                            .background(Color.White.copy(alpha = 0.14f))
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalArrangement = Arrangement.spacedBy(1.dp)
                    ) {
                        Text(
                            text = if (isId) "Total Modal Pokok" else "Cost Basis",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.5.sp,
                                color = Color.White.copy(alpha = 0.84f)
                            ),
                            maxLines = 1
                        )
                        Text(
                            text = formatUnifiedCurrency(0.0, false),
                            style = TabularMonoTextStyle.copy(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            ),
                            maxLines = 1
                        )
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(subTileShape)
                            .background(Color.White.copy(alpha = 0.14f))
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalArrangement = Arrangement.spacedBy(1.dp)
                    ) {
                        Text(
                            text = if (isId) "Kalkulasi & Kurs" else "FX Sync Rate",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.5.sp,
                                color = Color.White.copy(alpha = 0.84f)
                            ),
                            maxLines = 1
                        )
                        Text(
                            text = "1 USD ≈ Rp ${String.format(Locale.US, "%,.0f", effectiveRate)}",
                            style = TabularMonoTextStyle.copy(
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFFDE68A)
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                }
            } else {
                // Hero Total Asset Value + Historical Sparkline in Translucent Glass Well
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(innerWellShape)
                        .background(Color.White.copy(alpha = 0.16f))
                        .padding(12.dp)
                ) {
                    val totalWealthFormatted = formatUnifiedCurrency(combinedAssetValueUsd, false)
                    val stackSparkline = summary.historicalValueTimeline.size >= 2 &&
                        (maxWidth < 330.dp || fontScale >= 1.20f || totalWealthFormatted.length >= 16)

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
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
                                        if (isId) "Total Kekayaan (Saham + Emas)" else "Total Wealth (Assets + Gold)"
                                    } else {
                                        if (isId) "Total Nilai Kekayaan Aktif" else "Total Active Asset Value"
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = Color.White.copy(alpha = 0.85f),
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                AutoFitSingleLineText(
                                    text = totalWealthFormatted,
                                    style = TabularMonoTextStyle.copy(
                                        fontSize = 25.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White,
                                        letterSpacing = (-0.5).sp
                                    ),
                                    minFontSize = 15.sp,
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
                                            .background(
                                                if (pnlPositive) AppleGreen.copy(alpha = 0.36f)
                                                else AppleRed.copy(alpha = 0.40f)
                                            )
                                    ) {
                                        val sign = if (pnlPositive) "+" else "-"
                                        Row(
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (pnlPositive) Icons.Rounded.TrendingUp else Icons.Rounded.TrendingDown,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            AutoFitSingleLineText(
                                                text = "$sign${formatUnifiedCurrency(abs(combinedPnlUsd), true)} (${PriceFormatter.formatPercent(combinedPnlPct)})",
                                                style = TabularMonoTextStyle.copy(
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color.White
                                                ),
                                                minFontSize = 9.sp,
                                                screenId = "markets_wealth_card",
                                                nodeId = "wealth_pnl_badge"
                                            )
                                        }
                                    }

                                    if (summary.historicalValueTimeline.size >= 2) {
                                        val hPrefix = if (histPositive) "+" else ""
                                        Text(
                                            text = "$hPrefix${PriceFormatter.formatPercent(summary.historicalChangePct)}",
                                            style = TabularMonoTextStyle.copy(
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (histPositive) Color(0xFF86EFAC) else Color(0xFFFCA5A5)
                                            ),
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }

                            if (summary.historicalValueTimeline.size >= 2 && !stackSparkline) {
                                Spacer(modifier = Modifier.width(8.dp))
                                HoldingsHistorySparkline(
                                    values = summary.historicalValueTimeline,
                                    lineColor = if (histPositive) Color(0xFF6EE7B7) else Color(0xFFFCA5A5),
                                    modifier = Modifier
                                        .width(82.dp)
                                        .height(44.dp)
                                )
                            }
                        }

                        if (stackSparkline) {
                            HoldingsHistorySparkline(
                                values = summary.historicalValueTimeline,
                                lineColor = if (histPositive) Color(0xFF6EE7B7) else Color(0xFFFCA5A5),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(34.dp)
                            )
                        }

                        // Translucent Glass Sub-Wells (Total Modal Pokok & Porsi Emas / Histori)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(subTileShape)
                                    .background(Color.White.copy(alpha = 0.16f))
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = if (isId) "Total Modal Pokok" else "Total Cost Basis",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 9.5.sp,
                                        color = Color.White.copy(alpha = 0.80f)
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                AutoFitSingleLineText(
                                    text = formatUnifiedCurrency(combinedCostBasisUsd, false),
                                    style = TabularMonoTextStyle.copy(
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    ),
                                    minFontSize = 9.5.sp,
                                    modifier = Modifier.fillMaxWidth(),
                                    screenId = "markets_wealth_card",
                                    nodeId = "wealth_cost_basis"
                                )
                            }
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(subTileShape)
                                    .background(Color.White.copy(alpha = 0.22f))
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = if (goldPositionsCount > 0) {
                                        if (isId) "Porsi Emas (${String.format(Locale.US, "%.2f", goldSummary?.totalGrams ?: 0.0)} gr)" else "Gold (${String.format(Locale.US, "%.2f", goldSummary?.totalGrams ?: 0.0)}g)"
                                    } else {
                                        if (isId) "Data Historis Tersinkron" else "Synced Hist. Bars"
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 9.5.sp,
                                        color = Color.White.copy(alpha = 0.84f)
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                AutoFitSingleLineText(
                                    text = if (goldPositionsCount > 0) {
                                        formatUnifiedCurrency(goldValueUsd, false)
                                    } else if (isId) {
                                        "${summary.historicalPriceUpdatesCount} candle"
                                    } else {
                                        "${summary.historicalPriceUpdatesCount} bars"
                                    },
                                    style = TabularMonoTextStyle.copy(
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (goldPositionsCount > 0) Color(0xFFFDE68A) else Color.White
                                    ),
                                    minFontSize = 9.5.sp,
                                    modifier = Modifier.fillMaxWidth(),
                                    screenId = "markets_wealth_card",
                                    nodeId = "wealth_secondary_metric"
                                )
                            }
                        }
                    }
                }

                // Top 3 Positions Pill Strip + Gold Portfolio Strip inside Frosted Glass Container
                val topPositions = remember(summary.holdings) { summary.holdings.take(3) }
                if (topPositions.isNotEmpty() || goldPositionsCount > 0) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(innerWellShape)
                            .background(Color.White.copy(alpha = 0.14f))
                            .padding(horizontal = 9.dp, vertical = 5.dp),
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
                                    color = Color.White.copy(alpha = 0.18f),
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
                                    color = Color.White.copy(alpha = 0.18f),
                                    modifier = Modifier.padding(horizontal = 4.dp)
                                )
                            }
                        }
                    }
                }

                // Frosted Capsule Footer Action Link into Full Portfolio
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.20f))
                        .clickable(onClick = onOpenPortfolio)
                        .minimumInteractiveComponentSize()
                        .padding(horizontal = 14.dp, vertical = 7.dp)
                        .testTag("main_holdings_open_portfolio_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (isId) "Lihat detail portofolio & riwayat harga" else "View full portfolio & price history",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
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
                        color = Color.White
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
                        color = Color.White.copy(alpha = 0.78f)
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
                    color = Color.White
                ),
                minFontSize = 10.sp
            )
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(
                        if (pnlPos) AppleGreen.copy(alpha = 0.32f)
                        else AppleRed.copy(alpha = 0.36f)
                    )
                    .padding(horizontal = 7.dp, vertical = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = PriceFormatter.formatPercent(holding.unrealizedPnlPct),
                    style = TabularMonoTextStyle.copy(
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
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
    val goldBg = Color(0xFFFBBF24).copy(alpha = 0.26f)
    val pnlPos = goldSummary.totalUnrealizedMarketPnlPct >= 0.0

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
                        color = Color.White
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val gramStr = String.format(Locale.US, "%.2f", goldSummary.totalGrams).trimEnd('0').trimEnd('.')
                Text(
                    text = if (isId) "$gramStr gr • ${goldSummary.positions.size} kepemilikan" else "${gramStr}g • ${goldSummary.positions.size} positions",
                    style = TabularMonoTextStyle.copy(
                        fontSize = 11.sp,
                        color = Color.White.copy(alpha = 0.78f)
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
                    color = Color.White
                ),
                minFontSize = 10.sp
            )
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(
                        if (pnlPos) AppleGreen.copy(alpha = 0.32f)
                        else AppleRed.copy(alpha = 0.36f)
                    )
                    .padding(horizontal = 7.dp, vertical = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = PriceFormatter.formatPercent(goldSummary.totalUnrealizedMarketPnlPct),
                    style = TabularMonoTextStyle.copy(
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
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
