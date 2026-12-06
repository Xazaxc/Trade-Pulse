package com.example.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
    val pnlAccent = if (pnlPositive) tpColors.greenAccent else tpColors.redAccent
    val pnlText = if (pnlPositive) tpColors.greenText else tpColors.redText
    val pnlBg = if (pnlPositive) tpColors.greenSoft else tpColors.redSoft

    val updatedLabel = remember(summary.lastPriceUpdateMillis, isId) {
        if (summary.lastPriceUpdateMillis > 0L) {
            val timeStr = SimpleDateFormat("HH:mm", Locale.getDefault())
                .format(Date(summary.lastPriceUpdateMillis))
            if (isId) "Update historis $timeStr" else "Hist. sync $timeStr"
        } else {
            if (isId) "Basis data Room aktif" else "Room portfolio ready"
        }
    }

    AppleInsetGroupedCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("persistent_holdings_summary_widget")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    if (tpColors.isDark) {
                        Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent))
                    } else {
                        Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFF6F9FE)))
                    }
                )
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
                            .size(38.dp)
                            .clip(RoundedCornerShape(ConcentricTokens.BadgeRadius))
                            .background(tpColors.blueSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AccountBalanceWallet,
                            contentDescription = if (isId) "Ringkasan Aset Saya" else "My Holdings Summary",
                            tint = tpColors.blueAccent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = if (isId) "RINGKASAN KEKAYAAN" else "HOLDINGS SUMMARY",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.8.sp,
                                color = tpColors.blueOnSoft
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
                                        "$combinedPositionsCount posisi aktif (incl. Emas) • $updatedLabel"
                                    } else {
                                        "$combinedPositionsCount posisi aktif • $updatedLabel"
                                    }
                                } else {
                                    if (goldPositionsCount > 0) {
                                        "$combinedPositionsCount active positions (incl. Gold) • $updatedLabel"
                                    } else {
                                        "$combinedPositionsCount active positions • $updatedLabel"
                                    }
                                }
                            } else {
                                if (isId) "Pantau nilai aset, saham & emas secara real-time" else "Track asset, stock & gold value in real time"
                            },
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = tpColors.textSecondary
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Quick Portfolio Action Buttons (min 48dp touch targets)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalButton(
                        onClick = onQuickAddHolding,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 13.dp, vertical = 6.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = tpColors.blueSoft,
                            contentColor = tpColors.blueOnSoft
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("main_holdings_add_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = if (isId) "Tambah Aset" else "Add Holding",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isId) "Tambah" else "Add",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
            }

            if (combinedPositionsCount == 0) {
                // Clean Apple HIG Empty CTA
                Surface(
                    shape = RoundedCornerShape(ConcentricTokens.TileRadius),
                    color = if (tpColors.isDark) tpColors.subtleSurface else Color(0xFFF2F6FC),
                    border = BorderStroke(0.75.dp, tpColors.cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = if (isId) "Belum ada posisi tersimpan" else "No saved holdings yet",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = tpColors.textPrimary
                                )
                            )
                            Text(
                                text = if (isId) {
                                    "Tambahkan saham, kripto, atau emas untuk menghitung total nilai aset dari update harga historis."
                                } else {
                                    "Add stocks, crypto, or gold to compute total asset value from historical price updates."
                                },
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = tpColors.textSecondary,
                                    lineHeight = 17.sp
                                )
                            )
                        }
                        OutlinedButton(
                            onClick = onOpenPortfolio,
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            border = BorderStroke(1.dp, tpColors.cardBorder),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("main_holdings_open_portfolio_button")
                        ) {
                            Text(
                                text = if (isId) "Portofolio" else "Portfolio",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = tpColors.textPrimary
                                )
                            )
                        }
                    }
                }
            } else {
                // Hero Total Asset Value + Historical Sparkline in a calm Daylight well
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (tpColors.isDark) Color(0xFF151C28) else Color(0xFFF3F7FD),
                    border = BorderStroke(0.75.dp, if (tpColors.isDark) Color(0xFF283347) else Color(0xFFDCE5F2)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(13.dp)
                    ) {
                        val totalWealthFormatted = formatUnifiedCurrency(combinedAssetValueUsd, false)
                        val stackSparkline = summary.historicalValueTimeline.size >= 2 &&
                            (maxWidth < 340.dp || fontScale >= 1.20f || totalWealthFormatted.length >= 16)

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = if (goldPositionsCount > 0) {
                                            if (isId) "Total Kekayaan (Saham + Emas)" else "Total Wealth (Assets + Gold)"
                                        } else {
                                            if (isId) "Total Nilai Kekayaan Aktif" else "Total Active Asset Value"
                                        },
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            color = tpColors.textSecondary,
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
                                            color = tpColors.textPrimary,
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
                                        Surface(
                                            shape = CircleShape,
                                            color = pnlBg,
                                            modifier = Modifier.weight(1f, fill = false)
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
                                                    tint = pnlText,
                                                    modifier = Modifier.size(13.dp)
                                                )
                                                AutoFitSingleLineText(
                                                    text = "$sign${formatUnifiedCurrency(abs(combinedPnlUsd), true)} (${PriceFormatter.formatPercent(combinedPnlPct)})",
                                                    style = TabularMonoTextStyle.copy(
                                                        fontSize = 11.5.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = pnlText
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
                                                    color = if (histPositive) tpColors.greenText else tpColors.redText
                                                ),
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                }

                                if (summary.historicalValueTimeline.size >= 2 && !stackSparkline) {
                                    Spacer(modifier = Modifier.width(10.dp))
                                    HoldingsHistorySparkline(
                                        values = summary.historicalValueTimeline,
                                        lineColor = if (histPositive) tpColors.greenAccent else tpColors.redAccent,
                                        modifier = Modifier
                                            .width(86.dp)
                                            .height(48.dp)
                                    )
                                }
                            }

                            if (stackSparkline) {
                                HoldingsHistorySparkline(
                                    values = summary.historicalValueTimeline,
                                    lineColor = if (histPositive) tpColors.greenAccent else tpColors.redAccent,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(38.dp)
                                )
                            }

                            // Compact Summary Sub-Pills (Modal & Sinkronisasi Candle Historis / Emas)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (tpColors.isDark) Color(0xFF101620) else Color.White,
                                    border = BorderStroke(0.5.dp, tpColors.cardBorder)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalArrangement = Arrangement.spacedBy(1.dp)
                                    ) {
                                        Text(
                                            text = if (isId) "Total Modal Pokok" else "Total Cost Basis",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 9.5.sp,
                                                color = tpColors.textMuted
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        AutoFitSingleLineText(
                                            text = formatUnifiedCurrency(combinedCostBasisUsd, false),
                                            style = TabularMonoTextStyle.copy(
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = tpColors.textPrimary
                                            ),
                                            minFontSize = 9.5.sp,
                                            modifier = Modifier.fillMaxWidth(),
                                            screenId = "markets_wealth_card",
                                            nodeId = "wealth_cost_basis"
                                        )
                                    }
                                }
                                Surface(
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (tpColors.isDark) Color(0xFF101620) else Color.White,
                                    border = BorderStroke(0.5.dp, tpColors.cardBorder)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalArrangement = Arrangement.spacedBy(1.dp)
                                    ) {
                                        Text(
                                            text = if (goldPositionsCount > 0) {
                                                if (isId) "Porsi Emas (${String.format(Locale.US, "%.2f", goldSummary?.totalGrams ?: 0.0)} gr)" else "Gold (${String.format(Locale.US, "%.2f", goldSummary?.totalGrams ?: 0.0)}g)"
                                            } else {
                                                if (isId) "Data Historis Tersinkron" else "Synced Hist. Bars"
                                            },
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 9.5.sp,
                                                color = tpColors.textMuted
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
                                                color = if (goldPositionsCount > 0) Color(0xFFF59E0B) else tpColors.blueOnSoft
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
                    }
                }

                // Top 3 Positions Pill Strip + Gold Portfolio Strip
                val topPositions = remember(summary.holdings) { summary.holdings.take(3) }
                if (topPositions.isNotEmpty() || goldPositionsCount > 0) {
                    AppleInsetHairlineDivider()
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (goldPositionsCount > 0 && goldSummary != null) {
                            GoldMiniSummaryRow(
                                goldSummary = goldSummary,
                                formattedValue = formatUnifiedCurrency(goldValueUsd, false),
                                isId = isId,
                                onClick = onOpenGoldTab
                            )
                        }
                        topPositions.forEach { holding ->
                            HoldingMiniSummaryRow(
                                holding = holding,
                                formatCurrency = { usd -> formatUnifiedCurrency(usd, false) },
                                onClick = {
                                    onSelectAsset(resolveAssetFromHolding(holding))
                                }
                            )
                        }
                    }
                }

                // Footer action link into Portfolio
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(ConcentricTokens.WellRadius))
                        .clickable(onClick = onOpenPortfolio)
                        .minimumInteractiveComponentSize()
                        .padding(horizontal = 6.dp, vertical = 6.dp)
                        .testTag("main_holdings_open_portfolio_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (isId) "Lihat detail portofolio & riwayat harga" else "View full portfolio & price history",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            color = tpColors.blueAccent
                        )
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        tint = tpColors.blueAccent,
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
    val tpColors = TradePulseTheme.colors
    val asset = remember(holding.entity.tvSymbol, holding.entity.symbol) {
        resolveAssetFromHolding(holding)
    }
    val pnlPos = holding.unrealizedPnlUsd >= 0.0
    val pnlText = if (pnlPos) tpColors.greenText else tpColors.redText

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ConcentricTokens.WellRadius))
            .clickable(onClick = onClick)
            .minimumInteractiveComponentSize()
            .padding(horizontal = 4.dp, vertical = 4.dp),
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
                        fontWeight = FontWeight.SemiBold,
                        color = tpColors.textPrimary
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
                        color = tpColors.textMuted
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(1.dp),
            modifier = Modifier.padding(start = 8.dp)
        ) {
            AutoFitSingleLineText(
                text = formatCurrency(holding.totalValueUsd),
                style = TabularMonoTextStyle.copy(
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = tpColors.textPrimary
                ),
                minFontSize = 10.sp
            )
            Text(
                text = PriceFormatter.formatPercent(holding.unrealizedPnlPct),
                style = TabularMonoTextStyle.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = pnlText
                ),
                maxLines = 1,
                softWrap = false
            )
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
    val goldAccent = if (tpColors.isDark) Color(0xFFFBBF24) else Color(0xFFB45309)
    val goldBg = if (tpColors.isDark) Color(0x2EF59E0B) else Color(0xFFFEF3C7)
    val pnlPos = goldSummary.totalUnrealizedMarketPnlPct >= 0.0
    val pnlText = if (pnlPos) tpColors.greenText else tpColors.redText

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ConcentricTokens.WellRadius))
            .clickable(onClick = onClick)
            .minimumInteractiveComponentSize()
            .padding(horizontal = 4.dp, vertical = 4.dp)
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
                        fontWeight = FontWeight.SemiBold,
                        color = tpColors.textPrimary
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val gramStr = String.format(Locale.US, "%.2f", goldSummary.totalGrams).trimEnd('0').trimEnd('.')
                Text(
                    text = if (isId) "$gramStr gr • ${goldSummary.positions.size} kepemilikan" else "${gramStr}g • ${goldSummary.positions.size} positions",
                    style = TabularMonoTextStyle.copy(
                        fontSize = 11.sp,
                        color = tpColors.textMuted
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(1.dp),
            modifier = Modifier.padding(start = 8.dp)
        ) {
            AutoFitSingleLineText(
                text = formattedValue,
                style = TabularMonoTextStyle.copy(
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = tpColors.textPrimary
                ),
                minFontSize = 10.sp
            )
            Text(
                text = PriceFormatter.formatPercent(goldSummary.totalUnrealizedMarketPnlPct),
                style = TabularMonoTextStyle.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = pnlText
                ),
                maxLines = 1,
                softWrap = false
            )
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
                colors = listOf(lineColor.copy(alpha = 0.28f), lineColor.copy(alpha = 0.02f))
            )
        )
        drawPath(
            path = linePath,
            color = lineColor,
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawCircle(
            color = lineColor,
            radius = 3.dp.toPx(),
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
