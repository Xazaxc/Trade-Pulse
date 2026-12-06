package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.GoldHoldingEntity
import com.example.domain.GoldPortfolioEngine
import com.example.domain.GoldPortfolioSummary
import com.example.domain.GoldProductCategory
import com.example.domain.PortfolioHoldingMathEngine
import com.example.domain.ValuedGoldPosition
import com.example.ui.theme.AppleRed
import com.example.ui.theme.AppleSystemBlue
import com.example.ui.theme.ConcentricTokens
import com.example.ui.theme.TabularMonoTextStyle
import com.example.ui.theme.TradePulseTheme
import com.example.util.AppLanguage
import com.example.util.PriceFormatter
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs

private fun formatIdrExact(amount: Double): String {
    if (!amount.isFinite()) return "Rp0"
    val nf = NumberFormat.getNumberInstance(Locale("id", "ID")).apply {
        maximumFractionDigits = 0
        minimumFractionDigits = 0
    }
    val sign = if (amount < -0.5) "-" else ""
    return "${sign}Rp${nf.format(kotlin.math.round(abs(amount)))}"
}

private fun formatSignedIdrExact(amount: Double): String {
    if (!amount.isFinite()) return "Rp0"
    val nf = NumberFormat.getNumberInstance(Locale("id", "ID")).apply {
        maximumFractionDigits = 0
        minimumFractionDigits = 0
    }
    val prefix = when {
        amount > 0.5 -> "+Rp"
        amount < -0.5 -> "-Rp"
        else -> "Rp"
    }
    return "$prefix${nf.format(kotlin.math.round(abs(amount)))}"
}

private fun formatSignedPctExact(pct: Double): String {
    if (!pct.isFinite()) return "0.00%"
    val sign = if (pct > 0.0001) "+" else ""
    return "$sign${String.format(Locale.US, "%.2f", pct)}%"
}

private fun formatGramsExact(grams: Double): String {
    if (!grams.isFinite()) return "0 gr"
    return "${PortfolioHoldingMathEngine.formatUnitQuantity(grams)} gr"
}

/**
 * Compact clickable banner shown in Tab 0 ("Kurva") of PortfolioScreen so users immediately
 * see their Pluang Digital & Antam Gold summary or can jump straight to the dedicated Emas tab.
 */
@Composable
fun GoldPortfolioCompactBannerCard(
    summary: GoldPortfolioSummary,
    language: AppLanguage,
    onOpenGoldTab: () -> Unit,
    onQuickAddGold: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isId = language == AppLanguage.ID
    val tpColors = TradePulseTheme.colors
    val goldAccentInk = if (tpColors.isDark) Color(0xFFFDE68A) else Color(0xFF6E3200)
    val goldBadgeBg = if (tpColors.isDark) Color(0xFF231A0B) else Color(0xFFF6F2E8)
    val goldBorder = if (tpColors.isDark) Color(0xFFFBBF24).copy(alpha = 0.45f) else Color(0xFFD6C7A7)

    Ios3DCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("gold_portfolio_compact_banner")
            .clickable { onOpenGoldTab() },
        cornerRadius = ConcentricTokens.CardRadius,
        containerColor = if (tpColors.isDark) Color(0xFF17130B) else tpColors.cardBg,
        borderAccentColor = goldBorder
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(goldBadgeBg)
                            .border(BorderStroke(1.dp, goldBorder), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Savings,
                            contentDescription = if (isId) "Portofolio Emas Pluang & Antam" else "Pluang & Antam Gold Portfolio",
                            tint = goldAccentInk,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column {
                        Text(
                            text = if (isId) "Pelacakan & Analisis Aset Emas" else "Gold Asset Tracking & Analysis",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.ExtraBold,
                                color = tpColors.textPrimary
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isId) {
                                "Emas Digital Pluang (Spot XAU/IDR • Spread 2%) & Fisik Antam"
                            } else {
                                "Pluang Digital Gold (Spot XAU/IDR • 2% Spread) & Antam Physical"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = tpColors.textSecondary
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(CircleShape)
                        .background(goldBadgeBg)
                        .border(BorderStroke(1.dp, goldBorder), CircleShape)
                        .clickable { onQuickAddGold() }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("gold_banner_add_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isId) "+ Saldo Gram" else "+ Add Grams",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            color = goldAccentInk
                        )
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GoldMiniRateTile(
                    title = if (isId) "Digital Pluang (Spot)" else "Pluang Digital (Spot)",
                    primaryValue = "${formatIdrExact(summary.pricingFeed.digitalSpotPerGramIdr)}/gr",
                    subValue = "Buyback -2%: ${formatIdrExact(summary.pricingFeed.digitalBuybackPerGramIdr)}/gr",
                    accentInk = goldAccentInk,
                    modifier = Modifier.weight(1f)
                )
                GoldMiniRateTile(
                    title = if (isId) "Fisik Antam (Ritel)" else "Antam Physical (Retail)",
                    primaryValue = "${formatIdrExact(summary.pricingFeed.antamRetailPerGramIdr)}/gr",
                    subValue = "Buyback: ${formatIdrExact(summary.pricingFeed.antamBuybackPerGramIdr)}/gr",
                    accentInk = goldAccentInk,
                    modifier = Modifier.weight(1f)
                )
            }

            if (summary.positions.isNotEmpty()) {
                val isMarketProfit = summary.totalUnrealizedMarketPnlIdr >= 0.0
                val pnlInk = if (isMarketProfit) tpColors.greenText else tpColors.redText
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (tpColors.isDark) Color(0xFF211A0E) else Color(0xFFF4F6FA))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${formatGramsExact(summary.totalGrams)} • ${formatIdrExact(summary.totalCurrentValueIdr)}",
                        style = TabularMonoTextStyle.copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = tpColors.textPrimary
                        )
                    )
                    Text(
                        text = "${formatSignedIdrExact(summary.totalUnrealizedMarketPnlIdr)} (${formatSignedPctExact(summary.totalUnrealizedMarketPnlPct)})",
                        style = TabularMonoTextStyle.copy(
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = pnlInk
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun GoldMiniRateTile(
    title: String,
    primaryValue: String,
    subValue: String,
    accentInk: Color,
    modifier: Modifier = Modifier
) {
    val tpColors = TradePulseTheme.colors
    val tileBg = if (tpColors.isDark) Color(0xFF1E180D) else Color(0xFFF5F6FA)
    val tileBorder = if (tpColors.isDark) Color(0xFF4A3712) else Color(0xFFDCE2EC)
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(tileBg)
            .border(BorderStroke(0.75.dp, tileBorder), RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = accentInk
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = primaryValue,
            style = TabularMonoTextStyle.copy(
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                color = tpColors.textPrimary
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = subValue,
            style = TabularMonoTextStyle.copy(
                fontSize = 9.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = tpColors.textSecondary
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Streamlined, Apple HIG-styled Gold Portfolio Studio for the "Emas" tab of PortfolioScreen.
 * Consolidated from 5 lengthy redundant cards into 3 clean, compact, zero-duplication blocks:
 * 1. Unified Summary & Live Reference Header Card (Total Value, Buyback, P/L, XAU/IDR & Antam live rates, actions)
 * 2. Compact Dedicated Gold Tracker Card (Digital Gold + Physical Antam inline inputs & instant valuation)
 * 3. Unified Segmented Detail Card (Switches cleanly between Saved Positions list & Gold Quant Analysis)
 */
@Composable
fun GoldPortfolioStudioSection(
    summary: GoldPortfolioSummary,
    language: AppLanguage,
    onUpsertGoldHolding: (Long, GoldProductCategory, String, Double, Double, String?) -> Unit,
    onDeleteGoldHolding: (Long) -> Unit,
    onRefreshAntamPrices: () -> Unit,
    onSetManualAntamOverride: (Double?, Double?) -> Unit,
    onInspectGoldSpotChart: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val isId = language == AppLanguage.ID
    val tpColors = TradePulseTheme.colors
    val goldAccentInk = if (tpColors.isDark) Color(0xFFFDE68A) else Color(0xFF78350F)
    val goldPillBg = if (tpColors.isDark) Color(0xFF231A0B) else Color(0xFFFEF3C7)
    val goldBorder = if (tpColors.isDark) Color(0xFFFBBF24).copy(alpha = 0.42f) else Color(0xFFE2D3B5)

    var showAddOrEditDialog by remember { mutableStateOf(false) }
    var editingPosition by remember { mutableStateOf<ValuedGoldPosition?>(null) }
    var defaultDialogCategory by remember { mutableStateOf(GoldProductCategory.DIGITAL_PLUANG) }
    var showAntamCalibrateDialog by remember { mutableStateOf(false) }
    var showFormulaExplainer by remember { mutableStateOf(false) }

    // Segmented sub-tab inside Card 3: 0 = Daftar Posisi, 1 = Analisis Emas
    var detailSegment by remember { mutableIntStateOf(0) }

    val feed = summary.pricingFeed
    val marketProfit = summary.totalUnrealizedMarketPnlIdr >= 0.0
    val buybackProfit = summary.totalUnrealizedBuybackPnlIdr >= 0.0
    val marketPnlInk = if (marketProfit) tpColors.greenText else tpColors.redText
    val buybackPnlInk = if (buybackProfit) tpColors.greenText else tpColors.redText

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("gold_portfolio_studio_section"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // =========================================================================================
        // 1. UNIFIED HERO CARD: Portfolio Value + Buyback + P/L + Live Digital & Antam Rates
        // =========================================================================================
        Ios3DCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("gold_summary_hero_card"),
            cornerRadius = ConcentricTokens.HeroRadius,
            containerColor = if (tpColors.isDark) Color(0xFF17130B) else tpColors.cardBg,
            borderAccentColor = goldBorder
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Top Row: Title + Compact Utility Icons (Formula ?, Calibrate Antam, Refresh)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(goldPillBg)
                                .border(BorderStroke(1.dp, goldBorder), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Savings,
                                contentDescription = if (isId) "Portofolio Emas" else "Gold Portfolio",
                                tint = goldAccentInk,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Column {
                            Text(
                                text = if (isId) "Portofolio Emas" else "Gold Portfolio",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    color = tpColors.textPrimary
                                )
                            )
                            val feedStatus = when {
                                feed.isAntamManualOverride -> if (isId) "Antam Manual" else "Manual Antam"
                                feed.isSpotLiveFeed && feed.isAntamOfficialLive -> "Live Spot & Antam"
                                feed.isSpotLiveFeed -> if (isId) "Spot Live • Antam Est." else "Live Spot • Antam Est."
                                else -> if (isId) "Estimasi Offline" else "Offline Estimate"
                            }
                            Text(
                                text = "XAU $${String.format(Locale.US, "%,.0f", feed.xauUsdSpotPerOz)}/oz • ${formatIdrExact(feed.usdToIdrRate)} • $feedStatus",
                                style = TabularMonoTextStyle.copy(
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = tpColors.textSecondary
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { showFormulaExplainer = !showFormulaExplainer },
                            modifier = Modifier
                                .size(40.dp)
                                .minimumInteractiveComponentSize()
                                .testTag("gold_how_it_works_toggle")
                                .semantics {
                                    contentDescription = if (isId) "Penjelasan Rumus Emas" else "Gold Valuation Guide"
                                }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.HelpOutline,
                                contentDescription = if (isId) "Rumus Emas" else "Gold Formula",
                                tint = tpColors.textSecondary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        IconButton(
                            onClick = { showAntamCalibrateDialog = true },
                            modifier = Modifier
                                .size(40.dp)
                                .minimumInteractiveComponentSize()
                                .testTag("gold_calibrate_antam_button")
                                .semantics {
                                    contentDescription = if (isId) "Kalibrasi Harga Resmi Antam" else "Calibrate Official Antam Prices"
                                }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = if (isId) "Kalibrasi Antam" else "Calibrate Antam",
                                tint = tpColors.blueOnSoft,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        IconButton(
                            onClick = onRefreshAntamPrices,
                            modifier = Modifier
                                .size(40.dp)
                                .minimumInteractiveComponentSize()
                                .testTag("gold_refresh_antam_button")
                                .semantics {
                                    contentDescription = if (isId) "Muat Ulang Harga Emas" else "Refresh Gold Prices"
                                }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = if (isId) "Refresh Harga Emas" else "Refresh Gold Prices",
                                tint = goldAccentInk,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }

                // Optional Collapsible Formula Explainer
                AnimatedVisibility(visible = showFormulaExplainer) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (tpColors.isDark) Color(0xFF221B0F) else Color(0xFFFFF8E6),
                        border = BorderStroke(1.dp, goldBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("gold_how_it_works_card")
                    ) {
                        Text(
                            text = if (isId) {
                                "• Emas Digital Pluang: Spot XAU/IDR = (XAU/USD × Kurs USD/IDR) ÷ 31,1035 gr. Estimasi buyback memakai simulasi spread jual 2%.\n" +
                                    "• Fisik Antam: Mengacu harga ritel & buyback resmi Logam Mulia (bisa dikalibrasi manual lewat ikon pengaturan).\n" +
                                    "• P/L menampilkan selisih nilai pasar/ritel saat ini sekaligus estimasi cair bersih (buyback)."
                            } else {
                                "• Pluang Digital Gold: Spot XAU/IDR = (XAU/USD × USD/IDR) ÷ 31.1035g. Estimated buyback simulates a 2% sell spread.\n" +
                                    "• Antam Physical: Tracks official Logam Mulia 1g retail & buyback (supports manual calibration).\n" +
                                    "• P/L displays both current market/retail valuation and net buyback liquidation value."
                            },
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = tpColors.textPrimary,
                                fontSize = 11.5.sp,
                                lineHeight = 16.sp
                            ),
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                // Primary Hero Valuation Row (Apple Wallet / Stocks Hierarchy)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .testTag("gold_total_current_value_tile"),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = if (isId) "Total Nilai Portofolio Emas" else "Total Gold Portfolio Value",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = tpColors.textSecondary,
                                fontWeight = FontWeight.SemiBold
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        AutoFitSingleLineText(
                            text = formatIdrExact(summary.totalCurrentValueIdr),
                            style = TabularMonoTextStyle.copy(
                                fontSize = 23.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = tpColors.textPrimary
                            ),
                            minFontSize = 14.sp,
                            modifier = Modifier.fillMaxWidth(),
                            screenId = "gold_studio_card",
                            nodeId = "gold_total_value"
                        )
                    }

                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier.testTag("gold_total_market_pnl_tile")
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = goldPillBg,
                            border = BorderStroke(0.75.dp, goldBorder)
                        ) {
                            Text(
                                text = formatGramsExact(summary.totalGrams),
                                style = TabularMonoTextStyle.copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = goldAccentInk
                                ),
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                            )
                        }
                        AutoFitSingleLineText(
                            text = "${formatSignedIdrExact(summary.totalUnrealizedMarketPnlIdr)} (${formatSignedPctExact(summary.totalUnrealizedMarketPnlPct)})",
                            style = TabularMonoTextStyle.copy(
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = marketPnlInk
                            ),
                            minFontSize = 9.sp,
                            screenId = "gold_studio_card",
                            nodeId = "gold_market_pnl"
                        )
                    }
                }

                // Unified Inset Metrics Strip: Buyback Cashout + Net Buyback P/L + Modal
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (tpColors.isDark) Color(0xFF121620) else Color(0xFFF6F8FC),
                    border = BorderStroke(0.75.dp, tpColors.cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 11.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .testTag("gold_total_buyback_value_tile"),
                            verticalArrangement = Arrangement.spacedBy(1.dp)
                        ) {
                            Text(
                                text = if (isId) "Estimasi Cair Buyback" else "Est. Buyback Cashout",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    color = tpColors.textMuted
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            AutoFitSingleLineText(
                                text = formatIdrExact(summary.totalEstimatedBuybackValueIdr),
                                style = TabularMonoTextStyle.copy(
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = tpColors.textPrimary
                                ),
                                minFontSize = 10.sp,
                                modifier = Modifier.fillMaxWidth(),
                                screenId = "gold_studio_card",
                                nodeId = "gold_buyback_value"
                            )
                            Text(
                                text = if (isId) "Modal ${formatIdrExact(summary.totalCostBasisIdr)}" else "Cost ${formatIdrExact(summary.totalCostBasisIdr)}",
                                style = TabularMonoTextStyle.copy(
                                    fontSize = 10.sp,
                                    color = tpColors.textSecondary
                                )
                            )
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .testTag("gold_total_buyback_pnl_tile"),
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(1.dp)
                        ) {
                            Text(
                                text = if (isId) "P/L Bersih Buyback" else "Net Buyback P/L",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    color = tpColors.textMuted
                                )
                            )
                            Text(
                                text = formatSignedIdrExact(summary.totalUnrealizedBuybackPnlIdr),
                                style = TabularMonoTextStyle.copy(
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = buybackPnlInk
                                )
                            )
                            Text(
                                text = formatSignedPctExact(summary.totalUnrealizedBuybackPnlPct),
                                style = TabularMonoTextStyle.copy(
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = buybackPnlInk
                                )
                            )
                        }
                    }
                }

                // Compact Live Benchmark Rates (Merged here instead of a separate giant card!)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("gold_live_benchmark_rates_card"),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GoldMiniRateTile(
                        title = if (isId) "Digital Pluang (Spot)" else "Pluang Digital (Spot)",
                        primaryValue = "${formatIdrExact(feed.digitalSpotPerGramIdr)}/gr",
                        subValue = "Buyback -2%: ${formatIdrExact(feed.digitalBuybackPerGramIdr)}",
                        accentInk = if (tpColors.isDark) Color(0xFF38BDF8) else Color(0xFF0284C7),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("gold_benchmark_digital")
                    )
                    GoldMiniRateTile(
                        title = if (isId) "Antam Resmi (Ritel)" else "Official Antam (Retail)",
                        primaryValue = "${formatIdrExact(feed.antamRetailPerGramIdr)}/gr",
                        subValue = "Buyback: ${formatIdrExact(feed.antamBuybackPerGramIdr)}",
                        accentInk = goldAccentInk,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("gold_benchmark_antam")
                    )
                }

                // Slim Primary Actions Row: + Digital, + Antam, & XAU Chart
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = {
                            editingPosition = null
                            defaultDialogCategory = GoldProductCategory.DIGITAL_PLUANG
                            showAddOrEditDialog = true
                        },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF0284C7),
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp)
                            .minimumInteractiveComponentSize()
                            .testTag("gold_add_digital_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (isId) "Digital" else "Digital",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1
                        )
                    }

                    Button(
                        onClick = {
                            editingPosition = null
                            defaultDialogCategory = GoldProductCategory.ANTAM_FISIK
                            showAddOrEditDialog = true
                        },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFFB45309),
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp)
                            .minimumInteractiveComponentSize()
                            .testTag("gold_add_antam_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (isId) "Antam" else "Antam",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1
                        )
                    }

                    Surface(
                        shape = CircleShape,
                        color = tpColors.blueSoft,
                        border = BorderStroke(0.75.dp, tpColors.blueAccent.copy(alpha = 0.25f)),
                        modifier = Modifier
                            .heightIn(min = 44.dp)
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .clickable { onInspectGoldSpotChart() }
                            .testTag("gold_inspect_xauusd_chart_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ShowChart,
                                contentDescription = null,
                                tint = tpColors.blueOnSoft,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "XAU",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = tpColors.blueOnSoft
                                )
                            )
                        }
                    }
                }
            }
        }

        // =========================================================================================
        // 2. COMPACT DEDICATED GOLD TRACKER CARD: Digital Gold & Physical Antam (Inline Inputs)
        // =========================================================================================
        DedicatedGoldTrackerCard(
            summary = summary,
            language = language,
            onUpsertGoldHolding = onUpsertGoldHolding
        )

        // =========================================================================================
        // 3. UNIFIED SEGMENTED CARD: Riwayat Posisi Emas & Analisis Kuantitatif (1 Card, 2 Tabs)
        // =========================================================================================
        Ios3DCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("gold_unified_detail_card"),
            cornerRadius = ConcentricTokens.CardRadius
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Apple HIG Segmented Control Header
                val trackBg = if (tpColors.isDark) Color(0xFF141B26) else Color(0xFFEDF1F7)
                val activeBg = if (tpColors.isDark) Color(0xFF232E42) else Color.White
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(trackBg)
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val tabTitles = listOf(
                        if (isId) "Daftar Posisi (${summary.positions.size})" else "Holdings (${summary.positions.size})",
                        if (isId) "Analisis Emas" else "Gold Analysis"
                    )
                    tabTitles.forEachIndexed { idx, label ->
                        val selected = detailSegment == idx
                        Surface(
                            shape = RoundedCornerShape(9.dp),
                            color = if (selected) activeBg else Color.Transparent,
                            shadowElevation = if (selected && !tpColors.isDark) 1.dp else 0.dp,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 38.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .clickable { detailSegment = idx }
                                .testTag(if (idx == 0) "gold_positions_tab_button" else "gold_analysis_tab_button")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                        color = if (selected) tpColors.textPrimary else tpColors.textSecondary
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                if (detailSegment == 0) {
                    // Tab 0: Compact Saved Positions List
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("gold_positions_list_card"),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (summary.positions.isEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (tpColors.isDark) Color(0xFF141A24) else Color(0xFFF6F8FC),
                                border = BorderStroke(0.75.dp, tpColors.cardBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("gold_empty_positions_state")
                            ) {
                                Text(
                                    text = if (isId) {
                                        "Belum ada posisi tersimpan. Isi saldo gram & harga beli di kartu pelacak di atas atau tekan tombol + Digital / + Antam."
                                    } else {
                                        "No saved gold lots yet. Enter gram weight & average cost in the tracker above or tap + Digital / + Antam."
                                    },
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = tpColors.textSecondary,
                                        lineHeight = 16.5.sp
                                    ),
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        } else {
                            summary.positions.forEachIndexed { idx, position ->
                                if (idx > 0) {
                                    HorizontalDivider(color = tpColors.hairline.copy(alpha = 0.55f))
                                }
                                CompactGoldPositionRow(
                                    position = position,
                                    language = language,
                                    onEdit = {
                                        editingPosition = position
                                        defaultDialogCategory = position.category
                                        showAddOrEditDialog = true
                                    },
                                    onDelete = { onDeleteGoldHolding(position.entity.id) }
                                )
                            }
                        }
                    }
                } else {
                    // Tab 1: Compact Quantitative & Sensitivity Gold Analysis
                    CompactGoldQuantitativeAnalysisBody(
                        summary = summary,
                        language = language
                    )
                }
            }
        }
    }

    if (showAddOrEditDialog) {
        GoldHoldingFormDialog(
            editingPosition = editingPosition,
            initialCategory = editingPosition?.category ?: defaultDialogCategory,
            summary = summary,
            language = language,
            onDismiss = {
                showAddOrEditDialog = false
                editingPosition = null
            },
            onConfirm = { id, cat, label, grams, avgBuy, notes ->
                onUpsertGoldHolding(id, cat, label, grams, avgBuy, notes)
                showAddOrEditDialog = false
                editingPosition = null
            }
        )
    }

    if (showAntamCalibrateDialog) {
        AntamManualCalibrationDialog(
            currentRetailIdr = feed.antamRetailPerGramIdr,
            currentBuybackIdr = feed.antamBuybackPerGramIdr,
            isManualActive = feed.isAntamManualOverride,
            language = language,
            onDismiss = { showAntamCalibrateDialog = false },
            onSaveOverride = { retail, buyback ->
                onSetManualAntamOverride(retail, buyback)
                showAntamCalibrateDialog = false
            },
            onResetToAuto = {
                onSetManualAntamOverride(null, null)
                showAntamCalibrateDialog = false
            }
        )
    }
}

@Composable
private fun CompactGoldPositionRow(
    position: ValuedGoldPosition,
    language: AppLanguage,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val isId = language == AppLanguage.ID
    val tpColors = TradePulseTheme.colors
    val isDigital = position.category == GoldProductCategory.DIGITAL_PLUANG
    val catBadgeInk = if (isDigital) {
        if (tpColors.isDark) Color(0xFF38BDF8) else Color(0xFF0284C7)
    } else {
        if (tpColors.isDark) Color(0xFFFDE68A) else Color(0xFF78350F)
    }
    val catBadgeBg = if (isDigital) {
        if (tpColors.isDark) Color(0xFF0C2238) else Color(0xFFE0F2FE)
    } else {
        if (tpColors.isDark) Color(0xFF231A0B) else Color(0xFFFEF3C7)
    }
    val marketPnlInk = if (position.unrealizedMarketPnlIdr >= 0.0) tpColors.greenText else tpColors.redText
    val buybackPnlInk = if (position.unrealizedBuybackPnlIdr >= 0.0) tpColors.greenText else tpColors.redText

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("gold_position_row_${position.entity.id}")
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(catBadgeBg)
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = if (isId) position.category.shortBadgeId else position.category.shortBadgeEn,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = catBadgeInk
                            )
                        )
                    }
                    Text(
                        text = position.entity.label,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontWeight = FontWeight.ExtraBold,
                            color = tpColors.textPrimary
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = "${formatGramsExact(position.grams)} × ${formatIdrExact(position.avgBuyPricePerGramIdr)}/gr",
                    style = TabularMonoTextStyle.copy(
                        fontSize = 10.5.sp,
                        color = tpColors.textSecondary
                    )
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onEdit,
                    modifier = Modifier
                        .size(40.dp)
                        .minimumInteractiveComponentSize()
                        .testTag("gold_edit_position_${position.entity.id}")
                        .semantics {
                            contentDescription = if (isId) "Ubah Posisi Emas" else "Edit Gold Position"
                        }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = if (isId) "Ubah" else "Edit",
                        tint = tpColors.textSecondary,
                        modifier = Modifier.size(17.dp)
                    )
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .size(40.dp)
                        .minimumInteractiveComponentSize()
                        .testTag("gold_delete_position_${position.entity.id}")
                        .semantics {
                            contentDescription = if (isId) "Hapus Posisi Emas" else "Delete Gold Position"
                        }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = if (isId) "Hapus" else "Delete",
                        tint = tpColors.redText,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }

        // Single sleek 2-column valuation bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(9.dp))
                .background(if (tpColors.isDark) Color(0xFF141A24) else Color(0xFFF6F8FC))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isId) "Nilai ${formatIdrExact(position.currentPortfolioValueIdr)}" else "Val ${formatIdrExact(position.currentPortfolioValueIdr)}",
                    style = TabularMonoTextStyle.copy(
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = tpColors.textPrimary
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Buyback ${formatIdrExact(position.estimatedBuybackValueIdr)}",
                    style = TabularMonoTextStyle.copy(
                        fontSize = 10.sp,
                        color = tpColors.textSecondary
                    ),
                    maxLines = 1
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "${formatSignedIdrExact(position.unrealizedMarketPnlIdr)} (${formatSignedPctExact(position.unrealizedMarketPnlPct)})",
                    style = TabularMonoTextStyle.copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = marketPnlInk
                    ),
                    maxLines = 1
                )
                Text(
                    text = "Cair ${formatSignedIdrExact(position.unrealizedBuybackPnlIdr)}",
                    style = TabularMonoTextStyle.copy(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = buybackPnlInk
                    ),
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun CompactGoldQuantitativeAnalysisBody(
    summary: GoldPortfolioSummary,
    language: AppLanguage
) {
    val isId = language == AppLanguage.ID
    val tpColors = TradePulseTheme.colors
    val goldAccentInk = if (tpColors.isDark) Color(0xFFFDE68A) else Color(0xFF78350F)
    val analysis = summary.analysis

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("gold_quantitative_analysis_card"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Analytics,
                contentDescription = null,
                tint = goldAccentInk,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = if (isId) analysis.xauTrendLabelId else analysis.xauTrendLabelEn,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.ExtraBold,
                    color = goldAccentInk
                )
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            GoldMiniRateTile(
                title = "RSI(14) & EMA(20)",
                primaryValue = "RSI ${String.format(Locale.US, "%.1f", analysis.xauRsi14)}",
                subValue = "EMA20 $${String.format(Locale.US, "%,.0f", analysis.xauEma20Usd)}/oz",
                accentInk = goldAccentInk,
                modifier = Modifier.weight(1f)
            )
            GoldMiniRateTile(
                title = if (isId) "Efisiensi Spread" else "Spread Advantage",
                primaryValue = formatSignedPctExact(analysis.digitalVsAntamSpreadAdvantagePct),
                subValue = "Premi Antam ${formatSignedPctExact(analysis.antamPremiumOverSpotPct)}",
                accentInk = tpColors.greenText,
                modifier = Modifier.weight(1f)
            )
        }

        if (summary.totalGrams > 0.0) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GoldMiniRateTile(
                    title = if (isId) "Kurs +1% USD/IDR" else "FX +1% USD/IDR",
                    primaryValue = formatSignedIdrExact(analysis.usdIdr1PctImpactIdr),
                    subValue = if (isId) "Dampak portofolio" else "Portfolio impact",
                    accentInk = tpColors.blueOnSoft,
                    modifier = Modifier.weight(1f)
                )
                GoldMiniRateTile(
                    title = if (isId) "Spot +$100 XAU" else "Spot +$100 XAU",
                    primaryValue = formatSignedIdrExact(analysis.xauUsd100MoveImpactIdr),
                    subValue = "Impas ${formatIdrExact(analysis.weightedBreakEvenPerGramIdr)}/gr",
                    accentInk = goldAccentInk,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(10.dp),
            color = if (tpColors.isDark) Color(0xFF141A24) else Color(0xFFF6F8FC),
            border = BorderStroke(0.75.dp, tpColors.cardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = if (isId) analysis.recommendationId else analysis.recommendationEn,
                style = MaterialTheme.typography.bodySmall.copy(
                    color = tpColors.textPrimary,
                    fontSize = 11.5.sp,
                    lineHeight = 16.5.sp
                ),
                modifier = Modifier.padding(10.dp)
            )
        }
    }
}

/**
 * Compact Dedicated Gold Tracker Card with two clean inset sections:
 * 'Digital Gold' (Emas Digital Pluang — Spot XAU/IDR with 2% buyback spread) and
 * 'Physical Antam' (Emas Fisik Antam — Logam Mulia official retail & buyback).
 * Displays current value, estimated buyback, unrealized P/L (Rp & %), and inline manual inputs
 * for gram weight and average cost per gram without redundant rate tiles or bloated nested cards.
 */
@Composable
fun DedicatedGoldTrackerCard(
    summary: GoldPortfolioSummary,
    language: AppLanguage,
    onUpsertGoldHolding: (
        id: Long,
        category: GoldProductCategory,
        label: String,
        grams: Double,
        averageBuyPriceIdrPerGram: Double,
        notes: String?
    ) -> Unit,
    modifier: Modifier = Modifier
) {
    val isId = language == AppLanguage.ID
    val tpColors = TradePulseTheme.colors
    val cardBgBrush = if (tpColors.isDark) {
        Brush.verticalGradient(listOf(Color(0xFF161C28), Color(0xFF101520)))
    } else {
        Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFF7F9FC)))
    }

    val digitalPositions = remember(summary.positions) {
        summary.positions.filter { it.category == GoldProductCategory.DIGITAL_PLUANG }
    }
    val antamPositions = remember(summary.positions) {
        summary.positions.filter { it.category == GoldProductCategory.ANTAM_FISIK }
    }
    val digitalExisting = digitalPositions.firstOrNull()
    val antamExisting = antamPositions.firstOrNull()

    val digitalCostBasisIdr = remember(digitalPositions) {
        digitalPositions.sumOf { it.totalCostBasisIdr }
    }
    val digitalMarketPnlIdr = summary.digitalCurrentValueIdr - digitalCostBasisIdr
    val digitalMarketPnlPct = if (digitalCostBasisIdr > 0.0) (digitalMarketPnlIdr / digitalCostBasisIdr) * 100.0 else 0.0
    val digitalBuybackPnlIdr = summary.digitalBuybackValueIdr - digitalCostBasisIdr
    val digitalBuybackPnlPct = if (digitalCostBasisIdr > 0.0) (digitalBuybackPnlIdr / digitalCostBasisIdr) * 100.0 else 0.0

    val antamCostBasisIdr = remember(antamPositions) {
        antamPositions.sumOf { it.totalCostBasisIdr }
    }
    val antamMarketPnlIdr = summary.antamCurrentValueIdr - antamCostBasisIdr
    val antamMarketPnlPct = if (antamCostBasisIdr > 0.0) (antamMarketPnlIdr / antamCostBasisIdr) * 100.0 else 0.0
    val antamBuybackPnlIdr = summary.antamBuybackValueIdr - antamCostBasisIdr
    val antamBuybackPnlPct = if (antamCostBasisIdr > 0.0) (antamBuybackPnlIdr / antamCostBasisIdr) * 100.0 else 0.0

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("gold_dedicated_tracker_card"),
        shape = RoundedCornerShape(ConcentricTokens.CardRadius),
        color = Color.Transparent,
        border = BorderStroke(
            width = 1.dp,
            color = if (tpColors.isDark) Color(0xFF2D3748) else Color(0xFFDCE2EC)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(cardBgBrush)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Compact Card Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.WorkspacePremium,
                    contentDescription = null,
                    tint = if (tpColors.isDark) Color(0xFFFBBF24) else Color(0xFFB45309),
                    modifier = Modifier.size(19.dp)
                )
                Text(
                    text = if (isId) "Pelacak Cepat • Digital Gold & Physical Antam" else "Quick Tracker • Digital Gold & Physical Antam",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        color = tpColors.textPrimary
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Section 1: Digital Gold (Compact)
            CompactGoldTrackerSubSection(
                sectionTag = "gold_tracker_digital_section",
                gramsInputTag = "gold_digital_grams_input",
                avgCostInputTag = "gold_digital_avg_cost_input",
                fillBenchmarkTag = "gold_digital_fill_spot_button",
                saveButtonTag = "gold_digital_save_inline_button",
                currentValueTag = "gold_digital_current_value",
                buybackValueTag = "gold_digital_buyback_value",
                unrealizedPnlTag = "gold_digital_unrealized_pnl",
                badgeLabel = "DIGITAL GOLD",
                rateHint = if (isId) {
                    "Spot ${formatIdrExact(summary.pricingFeed.digitalSpotPerGramIdr)}/gr • Buyback -2%"
                } else {
                    "Spot ${formatIdrExact(summary.pricingFeed.digitalSpotPerGramIdr)}/gr • -2% Spread"
                },
                accentColor = if (tpColors.isDark) Color(0xFF38BDF8) else Color(0xFF0284C7),
                softSurfaceColor = if (tpColors.isDark) Color(0xFF0E1D30) else Color(0xFFF2F8FF),
                softBorderColor = if (tpColors.isDark) Color(0xFF1E3A5F) else Color(0xFFCCE6FF),
                category = GoldProductCategory.DIGITAL_PLUANG,
                defaultLabel = if (isId) "Tabungan Emas Digital Pluang" else "Pluang Digital Gold",
                referencePricePerGramIdr = summary.pricingFeed.digitalSpotPerGramIdr,
                buybackPricePerGramIdr = summary.pricingFeed.digitalBuybackPerGramIdr,
                fillButtonText = if (isId) "Isi Spot" else "Use Spot",
                saveButtonText = if (isId) "Simpan" else "Save",
                existingId = digitalExisting?.entity?.id ?: 0L,
                existingLabel = digitalExisting?.entity?.label,
                existingNotes = digitalExisting?.entity?.notes,
                totalGrams = summary.digitalGrams,
                existingAvgBuyIdrPerGram = if (summary.digitalGrams > 0.0) {
                    digitalCostBasisIdr / summary.digitalGrams
                } else {
                    summary.pricingFeed.digitalSpotPerGramIdr
                },
                currentValueIdr = summary.digitalCurrentValueIdr,
                buybackValueIdr = summary.digitalBuybackValueIdr,
                unrealizedPnlIdr = digitalMarketPnlIdr,
                unrealizedPnlPct = digitalMarketPnlPct,
                buybackNetPnlIdr = digitalBuybackPnlIdr,
                buybackNetPnlPct = digitalBuybackPnlPct,
                isId = isId,
                onUpsertGoldHolding = onUpsertGoldHolding
            )

            // Section 2: Physical Antam (Compact)
            CompactGoldTrackerSubSection(
                sectionTag = "gold_tracker_antam_section",
                gramsInputTag = "gold_antam_grams_input",
                avgCostInputTag = "gold_antam_avg_cost_input",
                fillBenchmarkTag = "gold_antam_fill_retail_button",
                saveButtonTag = "gold_antam_save_inline_button",
                currentValueTag = "gold_antam_current_value",
                buybackValueTag = "gold_antam_buyback_value",
                unrealizedPnlTag = "gold_antam_unrealized_pnl",
                badgeLabel = "PHYSICAL ANTAM",
                rateHint = if (isId) {
                    "Ritel ${formatIdrExact(summary.pricingFeed.antamRetailPerGramIdr)}/gr • Buyback Resmi"
                } else {
                    "Retail ${formatIdrExact(summary.pricingFeed.antamRetailPerGramIdr)}/gr • Official Buyback"
                },
                accentColor = if (tpColors.isDark) Color(0xFFFBBF24) else Color(0xFFB45309),
                softSurfaceColor = if (tpColors.isDark) Color(0xFF211A0E) else Color(0xFFFFFBF0),
                softBorderColor = if (tpColors.isDark) Color(0xFF4B381A) else Color(0xFFF3E2B8),
                category = GoldProductCategory.ANTAM_FISIK,
                defaultLabel = if (isId) "Emas Batangan Antam CertiEye" else "Physical Antam Gold Bar",
                referencePricePerGramIdr = summary.pricingFeed.antamRetailPerGramIdr,
                buybackPricePerGramIdr = summary.pricingFeed.antamBuybackPerGramIdr,
                fillButtonText = if (isId) "Isi Ritel" else "Use Retail",
                saveButtonText = if (isId) "Simpan" else "Save",
                existingId = antamExisting?.entity?.id ?: 0L,
                existingLabel = antamExisting?.entity?.label,
                existingNotes = antamExisting?.entity?.notes,
                totalGrams = summary.antamGrams,
                existingAvgBuyIdrPerGram = if (summary.antamGrams > 0.0) {
                    antamCostBasisIdr / summary.antamGrams
                } else {
                    summary.pricingFeed.antamRetailPerGramIdr
                },
                currentValueIdr = summary.antamCurrentValueIdr,
                buybackValueIdr = summary.antamBuybackValueIdr,
                unrealizedPnlIdr = antamMarketPnlIdr,
                unrealizedPnlPct = antamMarketPnlPct,
                buybackNetPnlIdr = antamBuybackPnlIdr,
                buybackNetPnlPct = antamBuybackPnlPct,
                isId = isId,
                onUpsertGoldHolding = onUpsertGoldHolding
            )
        }
    }
}

@Composable
private fun CompactGoldTrackerSubSection(
    sectionTag: String,
    gramsInputTag: String,
    avgCostInputTag: String,
    fillBenchmarkTag: String,
    saveButtonTag: String,
    currentValueTag: String,
    buybackValueTag: String,
    unrealizedPnlTag: String,
    badgeLabel: String,
    rateHint: String,
    accentColor: Color,
    softSurfaceColor: Color,
    softBorderColor: Color,
    category: GoldProductCategory,
    defaultLabel: String,
    referencePricePerGramIdr: Double,
    buybackPricePerGramIdr: Double,
    fillButtonText: String,
    saveButtonText: String,
    existingId: Long,
    existingLabel: String?,
    existingNotes: String?,
    totalGrams: Double,
    existingAvgBuyIdrPerGram: Double,
    currentValueIdr: Double,
    buybackValueIdr: Double,
    unrealizedPnlIdr: Double,
    unrealizedPnlPct: Double,
    buybackNetPnlIdr: Double,
    buybackNetPnlPct: Double,
    isId: Boolean,
    onUpsertGoldHolding: (
        id: Long,
        category: GoldProductCategory,
        label: String,
        grams: Double,
        averageBuyPriceIdrPerGram: Double,
        notes: String?
    ) -> Unit
) {
    val tpColors = TradePulseTheme.colors
    var gramsText by remember(totalGrams) {
        mutableStateOf(
            if (totalGrams > 0.0) {
                String.format(Locale.US, "%.4f", totalGrams).trimEnd('0').trimEnd('.')
            } else {
                ""
            }
        )
    }
    var avgCostText by remember(totalGrams, existingAvgBuyIdrPerGram) {
        mutableStateOf(
            if (existingAvgBuyIdrPerGram > 0.0) {
                kotlin.math.round(existingAvgBuyIdrPerGram).toLong().toString()
            } else {
                ""
            }
        )
    }
    var inlineFeedback by remember { mutableStateOf<String?>(null) }
    var isFeedbackError by remember { mutableStateOf(false) }

    val parsedGrams = PortfolioHoldingMathEngine.parseLocaleNumber(gramsText)
    val parsedAvgCost = PortfolioHoldingMathEngine.parseLocaleNumber(avgCostText)
    val effectiveGrams = if (parsedGrams != null && parsedGrams >= 0.0) parsedGrams else totalGrams
    val effectiveAvgCost = if (parsedAvgCost != null && parsedAvgCost > 0.0) parsedAvgCost else existingAvgBuyIdrPerGram

    val liveCostBasisIdr = effectiveGrams * effectiveAvgCost
    val liveCurrentValueIdr = if (parsedGrams != null && parsedGrams >= 0.0) {
        parsedGrams * referencePricePerGramIdr
    } else {
        currentValueIdr
    }
    val liveBuybackValueIdr = if (parsedGrams != null && parsedGrams >= 0.0) {
        parsedGrams * buybackPricePerGramIdr
    } else {
        buybackValueIdr
    }
    val liveUnrealizedPnlIdr = if (parsedGrams != null && parsedGrams >= 0.0 && parsedAvgCost != null && parsedAvgCost > 0.0) {
        liveCurrentValueIdr - liveCostBasisIdr
    } else {
        unrealizedPnlIdr
    }
    val liveUnrealizedPnlPct = if (liveCostBasisIdr > 0.0 && parsedGrams != null && parsedAvgCost != null) {
        (liveUnrealizedPnlIdr / liveCostBasisIdr) * 100.0
    } else {
        unrealizedPnlPct
    }
    val liveBuybackPnlIdr = if (parsedGrams != null && parsedGrams >= 0.0 && parsedAvgCost != null && parsedAvgCost > 0.0) {
        liveBuybackValueIdr - liveCostBasisIdr
    } else {
        buybackNetPnlIdr
    }
    val liveBuybackPnlPct = if (liveCostBasisIdr > 0.0 && parsedGrams != null && parsedAvgCost != null) {
        (liveBuybackPnlIdr / liveCostBasisIdr) * 100.0
    } else {
        buybackNetPnlPct
    }

    val isProfit = liveUnrealizedPnlIdr >= 0.0
    val isBuybackProfit = liveBuybackPnlIdr >= 0.0

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(sectionTag),
        shape = RoundedCornerShape(14.dp),
        color = softSurfaceColor,
        border = BorderStroke(1.dp, softBorderColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(11.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // 1. Single-Line Header: Badge + Live Rate Hint + Total Grams
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = accentColor.copy(alpha = if (tpColors.isDark) 0.22f else 0.14f)
                    ) {
                        Text(
                            text = badgeLabel,
                            style = TabularMonoTextStyle.copy(
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = accentColor
                            ),
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        text = rateHint,
                        style = TabularMonoTextStyle.copy(
                            fontSize = 10.sp,
                            color = tpColors.textSecondary
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = String.format(Locale.US, "%.2f gr", effectiveGrams),
                    style = TabularMonoTextStyle.copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = tpColors.textPrimary
                    )
                )
            }

            // 2. Single Compact Valuation & Unrealized P/L Bar
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                color = if (tpColors.isDark) Color(0xFF111722) else Color.White,
                border = BorderStroke(0.75.dp, tpColors.cardBorder)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .testTag(currentValueTag),
                        verticalArrangement = Arrangement.spacedBy(1.dp)
                    ) {
                        Text(
                            text = if (isId) "Nilai Saat Ini" else "Current Value",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.5.sp,
                                color = tpColors.textMuted
                            )
                        )
                        Text(
                            text = PriceFormatter.formatIdr(liveCurrentValueIdr, compact = false),
                            style = TabularMonoTextStyle.copy(
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = tpColors.textPrimary
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Buyback ${PriceFormatter.formatIdr(liveBuybackValueIdr, compact = false)}",
                            style = TabularMonoTextStyle.copy(
                                fontSize = 9.5.sp,
                                color = tpColors.textSecondary
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag(buybackValueTag)
                        )
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .testTag(unrealizedPnlTag),
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(1.dp)
                    ) {
                        Text(
                            text = if (isId) "Unrealized P/L" else "Unrealized P/L",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.5.sp,
                                color = tpColors.textMuted
                            )
                        )
                        val sign = if (isProfit) "+" else ""
                        Text(
                            text = "$sign${PriceFormatter.formatIdr(liveUnrealizedPnlIdr, compact = true)} (${PriceFormatter.formatPercent(liveUnrealizedPnlPct)})",
                            style = TabularMonoTextStyle.copy(
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (isProfit) tpColors.greenText else tpColors.redText
                            ),
                            maxLines = 1
                        )
                        val bSign = if (isBuybackProfit) "+" else ""
                        Text(
                            text = "Cair $bSign${PriceFormatter.formatIdr(liveBuybackPnlIdr, compact = true)} (${PriceFormatter.formatPercent(liveBuybackPnlPct)})",
                            style = TabularMonoTextStyle.copy(
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isBuybackProfit) tpColors.greenText else tpColors.redText
                            ),
                            maxLines = 1
                        )
                    }
                }
            }

            // 3. Direct Manual Input Row (Gram Weight & Average Cost)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = gramsText,
                    onValueChange = {
                        gramsText = it
                        inlineFeedback = null
                    },
                    label = {
                        Text(
                            text = if (isId) "Gram (gr)" else "Grams (g)",
                            style = MaterialTheme.typography.labelSmall
                        )
                    },
                    placeholder = { Text("10.5") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = if (tpColors.isDark) Color(0xFF141B26) else Color.White,
                        unfocusedContainerColor = if (tpColors.isDark) Color(0xFF141B26) else Color.White,
                        focusedBorderColor = accentColor,
                        unfocusedBorderColor = tpColors.cardBorder
                    ),
                    modifier = Modifier
                        .weight(0.85f)
                        .testTag(gramsInputTag)
                )

                OutlinedTextField(
                    value = avgCostText,
                    onValueChange = {
                        avgCostText = it
                        inlineFeedback = null
                    },
                    label = {
                        Text(
                            text = if (isId) "Harga Beli (Rp/gr)" else "Avg Cost (IDR/g)",
                            style = MaterialTheme.typography.labelSmall
                        )
                    },
                    placeholder = {
                        Text(kotlin.math.round(referencePricePerGramIdr).toLong().toString())
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = if (tpColors.isDark) Color(0xFF141B26) else Color.White,
                        unfocusedContainerColor = if (tpColors.isDark) Color(0xFF141B26) else Color.White,
                        focusedBorderColor = accentColor,
                        unfocusedBorderColor = tpColors.cardBorder
                    ),
                    modifier = Modifier
                        .weight(1.25f)
                        .testTag(avgCostInputTag)
                )
            }

            // 4. Compact Action Row: Fill Benchmark + Save Button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = {
                        avgCostText = kotlin.math.round(referencePricePerGramIdr).toLong().toString()
                        inlineFeedback = null
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag(fillBenchmarkTag)
                ) {
                    Text(
                        text = fillButtonText,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            color = accentColor
                        )
                    )
                }

                Button(
                    onClick = {
                        val g = PortfolioHoldingMathEngine.parseLocaleNumber(gramsText)
                        val avg = PortfolioHoldingMathEngine.parseLocaleNumber(avgCostText)
                        if (g == null || g <= 0.0) {
                            isFeedbackError = true
                            inlineFeedback = if (isId) "Masukkan berat gram > 0." else "Enter gram weight > 0."
                            return@Button
                        }
                        if (avg == null || avg < 100_000.0) {
                            isFeedbackError = true
                            inlineFeedback = if (isId) "Masukkan harga beli (Rp/gr) yang valid." else "Enter a valid average buy cost (IDR/g)."
                            return@Button
                        }
                        onUpsertGoldHolding(
                            existingId,
                            category,
                            existingLabel ?: defaultLabel,
                            g,
                            avg,
                            existingNotes
                        )
                        isFeedbackError = false
                        inlineFeedback = if (isId) {
                            "Tersimpan: ${String.format(Locale.US, "%.2f", g)} gr @ ${PriceFormatter.formatIdr(avg, compact = false)}/gr"
                        } else {
                            "Saved: ${String.format(Locale.US, "%.2f", g)} gr @ ${PriceFormatter.formatIdr(avg, compact = false)}/gr"
                        }
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accentColor,
                        contentColor = Color.White
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag(saveButtonTag)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = saveButtonText,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
            }

            inlineFeedback?.let { msg ->
                Text(
                    text = msg,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        color = if (isFeedbackError) tpColors.redText else tpColors.greenText
                    )
                )
            }
        }
    }
}

/**
 * Dialog for manual input of Gold gram balance (`grams`) and average buy price (`avgBuyPricePerGramIdr`)
 * with instant live calculation preview before saving.
 */
@Composable
fun GoldHoldingFormDialog(
    editingPosition: ValuedGoldPosition?,
    initialCategory: GoldProductCategory,
    summary: GoldPortfolioSummary,
    language: AppLanguage,
    onDismiss: () -> Unit,
    onConfirm: (Long, GoldProductCategory, String, Double, Double, String?) -> Unit
) {
    val isId = language == AppLanguage.ID
    val tpColors = TradePulseTheme.colors
    val feed = summary.pricingFeed

    var selectedCategory by remember(editingPosition, initialCategory) {
        mutableStateOf(editingPosition?.category ?: initialCategory)
    }
    val defaultPriceForCategory = remember(selectedCategory, feed) {
        val ref = when (selectedCategory) {
            GoldProductCategory.DIGITAL_PLUANG -> feed.digitalSpotPerGramIdr
            GoldProductCategory.ANTAM_FISIK -> feed.antamRetailPerGramIdr
        }
        kotlin.math.round(ref).toLong().toString()
    }

    var labelInput by remember(editingPosition, selectedCategory) {
        mutableStateOf(
            editingPosition?.entity?.label ?: when (selectedCategory) {
                GoldProductCategory.DIGITAL_PLUANG -> if (isId) "Emas Digital Pluang" else "Pluang Digital Gold"
                GoldProductCategory.ANTAM_FISIK -> if (isId) "Emas Fisik Antam" else "Antam Physical Gold"
            }
        )
    }
    var gramsInput by remember(editingPosition) {
        mutableStateOf(
            editingPosition?.grams?.let { PortfolioHoldingMathEngine.formatUnitQuantity(it) } ?: "1"
        )
    }
    var avgBuyInput by remember(editingPosition, selectedCategory) {
        mutableStateOf(
            editingPosition?.avgBuyPricePerGramIdr?.let { kotlin.math.round(it).toLong().toString() }
                ?: defaultPriceForCategory
        )
    }
    var notesInput by remember(editingPosition) {
        mutableStateOf(editingPosition?.entity?.notes.orEmpty())
    }
    var errorText by remember { mutableStateOf<String?>(null) }

    val parsedGrams = PortfolioHoldingMathEngine.parseLocaleNumber(gramsInput)
    val parsedAvgBuy = PortfolioHoldingMathEngine.parseLocaleNumber(avgBuyInput)

    val livePreviewPosition = remember(selectedCategory, parsedGrams, parsedAvgBuy, feed) {
        if (parsedGrams != null && parsedGrams > 0.0 && parsedAvgBuy != null && parsedAvgBuy > 0.0) {
            GoldPortfolioEngine.evaluatePosition(
                entity = GoldHoldingEntity(
                    id = editingPosition?.entity?.id ?: 0L,
                    productType = selectedCategory.storageKey,
                    label = labelInput,
                    grams = parsedGrams,
                    avgBuyPricePerGramIdr = parsedAvgBuy
                ),
                pricingFeed = feed
            )
        } else null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (editingPosition != null) {
                    if (isId) "Ubah Kepemilikan Emas" else "Edit Gold Holding"
                } else {
                    if (isId) "Tambah Saldo Aset Emas" else "Add Gold Asset Holding"
                },
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold)
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GoldProductCategory.entries.forEach { cat ->
                        val isSelected = selectedCategory == cat
                        val pillBg = if (isSelected) Color(0xFFB45309) else tpColors.subtleSurface
                        val pillInk = if (isSelected) Color.White else tpColors.textPrimary
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(pillBg)
                                .clickable {
                                    selectedCategory = cat
                                    if (editingPosition == null) {
                                        labelInput = when (cat) {
                                            GoldProductCategory.DIGITAL_PLUANG -> if (isId) "Emas Digital Pluang" else "Pluang Digital Gold"
                                            GoldProductCategory.ANTAM_FISIK -> if (isId) "Emas Fisik Antam" else "Antam Physical Gold"
                                        }
                                        val ref = when (cat) {
                                            GoldProductCategory.DIGITAL_PLUANG -> feed.digitalSpotPerGramIdr
                                            GoldProductCategory.ANTAM_FISIK -> feed.antamRetailPerGramIdr
                                        }
                                        avgBuyInput = kotlin.math.round(ref).toLong().toString()
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                                .testTag("gold_dialog_category_${cat.storageKey}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (isId) cat.shortBadgeId else cat.shortBadgeEn,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = pillInk
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = labelInput,
                    onValueChange = { labelInput = it },
                    label = { Text(if (isId) "Nama / Label Posisi" else "Position Label") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("gold_dialog_label_input")
                )

                OutlinedTextField(
                    value = gramsInput,
                    onValueChange = {
                        gramsInput = it
                        errorText = null
                    },
                    label = { Text(if (isId) "Saldo Gram (gr) — desimal didukung" else "Gram Balance (g) — decimals supported") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("gold_dialog_grams_input")
                )

                OutlinedTextField(
                    value = avgBuyInput,
                    onValueChange = {
                        avgBuyInput = it
                        errorText = null
                    },
                    label = { Text(if (isId) "Harga Beli Rata-Rata (Rp / gram)" else "Average Buy Price (IDR / gram)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("gold_dialog_avg_buy_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    val currentRef = when (selectedCategory) {
                        GoldProductCategory.DIGITAL_PLUANG -> feed.digitalSpotPerGramIdr
                        GoldProductCategory.ANTAM_FISIK -> feed.antamRetailPerGramIdr
                    }
                    TextButton(
                        onClick = {
                            avgBuyInput = kotlin.math.round(currentRef).toLong().toString()
                        },
                        modifier = Modifier.testTag("gold_dialog_fill_spot_button")
                    ) {
                        Text(
                            text = if (isId) {
                                "Gunakan Harga Saat Ini (${formatIdrExact(currentRef)}/gr)"
                            } else {
                                "Use Current Rate (${formatIdrExact(currentRef)}/gr)"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }

                OutlinedTextField(
                    value = notesInput,
                    onValueChange = { notesInput = it },
                    label = { Text(if (isId) "Catatan (Opsional)" else "Notes (Optional)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("gold_dialog_notes_input")
                )

                if (livePreviewPosition != null) {
                    val mPnlColor = if (livePreviewPosition.unrealizedMarketPnlIdr >= 0.0) tpColors.greenText else tpColors.redText
                    val bPnlColor = if (livePreviewPosition.unrealizedBuybackPnlIdr >= 0.0) tpColors.greenText else tpColors.redText
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (tpColors.isDark) Color(0xFF151923) else Color(0xFFF8FAFC),
                        border = BorderStroke(1.dp, tpColors.cardBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("gold_dialog_live_preview_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = if (isId) "Nilai Saat Ini: ${formatIdrExact(livePreviewPosition.currentPortfolioValueIdr)}" else "Current Value: ${formatIdrExact(livePreviewPosition.currentPortfolioValueIdr)}",
                                style = TabularMonoTextStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold, color = tpColors.textPrimary)
                            )
                            Text(
                                text = "Buyback: ${formatIdrExact(livePreviewPosition.estimatedBuybackValueIdr)} (@ ${formatIdrExact(livePreviewPosition.estimatedBuybackPricePerGramIdr)}/gr)",
                                style = TabularMonoTextStyle.copy(fontSize = 11.sp, color = tpColors.textSecondary)
                            )
                            Text(
                                text = "P/L Pasar: ${formatSignedIdrExact(livePreviewPosition.unrealizedMarketPnlIdr)} (${formatSignedPctExact(livePreviewPosition.unrealizedMarketPnlPct)})",
                                style = TabularMonoTextStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = mPnlColor)
                            )
                            Text(
                                text = "P/L Buyback: ${formatSignedIdrExact(livePreviewPosition.unrealizedBuybackPnlIdr)} (${formatSignedPctExact(livePreviewPosition.unrealizedBuybackPnlPct)})",
                                style = TabularMonoTextStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = bPnlColor)
                            )
                        }
                    }
                }

                errorText?.let { err ->
                    Text(
                        text = err,
                        color = AppleRed,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val g = PortfolioHoldingMathEngine.parseLocaleNumber(gramsInput)
                    val avg = PortfolioHoldingMathEngine.parseLocaleNumber(avgBuyInput)
                    if (g == null || g <= 0.0) {
                        errorText = if (isId) "Masukkan saldo gram yang valid (> 0)." else "Enter a valid gram balance (> 0)."
                        return@Button
                    }
                    if (avg == null || avg <= 0.0) {
                        errorText = if (isId) "Masukkan harga beli rata-rata (Rp/gr) yang valid." else "Enter a valid average buy price (IDR/g)."
                        return@Button
                    }
                    onConfirm(
                        editingPosition?.entity?.id ?: 0L,
                        selectedCategory,
                        labelInput,
                        g,
                        avg,
                        notesInput
                    )
                },
                modifier = Modifier.testTag("gold_dialog_save_button")
            ) {
                Text(if (isId) "Simpan Posisi" else "Save Position")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isId) "Batal" else "Cancel")
            }
        }
    )
}

@Composable
private fun AntamManualCalibrationDialog(
    currentRetailIdr: Double,
    currentBuybackIdr: Double,
    isManualActive: Boolean,
    language: AppLanguage,
    onDismiss: () -> Unit,
    onSaveOverride: (Double, Double) -> Unit,
    onResetToAuto: () -> Unit
) {
    val isId = language == AppLanguage.ID
    var retailInput by remember(currentRetailIdr) {
        mutableStateOf(kotlin.math.round(currentRetailIdr).toLong().toString())
    }
    var buybackInput by remember(currentBuybackIdr) {
        mutableStateOf(kotlin.math.round(currentBuybackIdr).toLong().toString())
    }
    var err by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (isId) "Kalibrasi Harga Resmi Logam Mulia Antam" else "Calibrate Official Logam Mulia Antam Prices",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold)
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (isId) {
                        "Sesuaikan harga ritel dan buyback 1 gram Antam sesuai tabel resmi Butik Emas Logam Mulia hari ini, atau gunakan sinkronisasi otomatis."
                    } else {
                        "Set today's official 1-gram Antam retail and buyback prices from Logam Mulia, or reset to automatic feed."
                    },
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = retailInput,
                    onValueChange = {
                        retailInput = it
                        err = null
                    },
                    label = { Text(if (isId) "Harga Ritel Resmi Antam (Rp / gram)" else "Antam Retail Price (IDR / gram)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("antam_calibrate_retail_input")
                )
                OutlinedTextField(
                    value = buybackInput,
                    onValueChange = {
                        buybackInput = it
                        err = null
                    },
                    label = { Text(if (isId) "Harga Buyback Resmi Antam (Rp / gram)" else "Antam Buyback Price (IDR / gram)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("antam_calibrate_buyback_input")
                )
                if (isManualActive) {
                    TextButton(
                        onClick = onResetToAuto,
                        modifier = Modifier.testTag("antam_calibrate_reset_auto_button")
                    ) {
                        Text(if (isId) "Kembalikan ke Feed Otomatis" else "Reset to Automatic Feed")
                    }
                }
                err?.let { e ->
                    Text(text = e, color = AppleRed, style = MaterialTheme.typography.labelSmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val r = PortfolioHoldingMathEngine.parseLocaleNumber(retailInput)
                    val b = PortfolioHoldingMathEngine.parseLocaleNumber(buybackInput)
                    if (r == null || r < 200_000.0 || b == null || b < 150_000.0 || b > r) {
                        err = if (isId) "Pastikan harga ritel & buyback valid (buyback <= ritel)." else "Ensure retail and buyback prices are valid (buyback <= retail)."
                        return@Button
                    }
                    onSaveOverride(r, b)
                },
                modifier = Modifier.testTag("antam_calibrate_save_button")
            ) {
                Text(if (isId) "Terapkan" else "Apply")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isId) "Batal" else "Cancel")
            }
        }
    )
}
