package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.GoldHoldingEntity
import com.example.domain.GoldPlatformProvider
import com.example.domain.GoldPlatformQuote
import com.example.domain.GoldPortfolioEngine
import com.example.domain.GoldPortfolioSummary
import com.example.domain.GoldProductCategory
import com.example.domain.PortfolioHoldingMathEngine
import com.example.domain.ValuedGoldPosition
import com.example.ui.theme.AppleAmber
import com.example.ui.theme.AppleRed
import com.example.ui.theme.AppleSystemBlue
import com.example.ui.theme.ConcentricTokens
import com.example.ui.theme.TabularMonoTextStyle
import com.example.ui.theme.TradePulseTheme
import com.example.util.AppLanguage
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
 * see their Multi-Platform Digital & Physical Gold summary or can jump straight to the Emas tab.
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
    val goldSilhouette = Color(0xFFF59E0B)
    val goldAccentInk = if (tpColors.isDark) Color(0xFFFBBF24) else Color(0xFFD97706)
    val goldBadgeBg = goldSilhouette.copy(alpha = if (tpColors.isDark) 0.22f else 0.14f)

    Ios3DCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("gold_portfolio_compact_banner")
            .clickable { onOpenGoldTab() },
        cornerRadius = ConcentricTokens.HeroRadius,
        elevation = 9.dp,
        accentGlowColor = goldSilhouette,
        borderAccentColor = goldSilhouette.copy(alpha = 0.45f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(goldBadgeBg)
                            .border(1.dp, goldSilhouette.copy(alpha = 0.38f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Savings,
                            contentDescription = if (isId) "Portofolio Emas Digital & Fisik" else "Digital & Physical Gold Portfolio",
                            tint = goldAccentInk,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = if (isId) "Pelacakan & Analisis Aset Emas" else "Gold Asset Tracking & Analysis",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = tpColors.textPrimary
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isId) {
                                "Emas Digital (Pegadaian, Treasury, dll.) & Fisik (Antam, Galeri 24, UBS)"
                            } else {
                                "Digital Gold Apps (Pegadaian, Treasury, etc.) & Physical (Antam, Galeri 24, UBS)"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = tpColors.textSecondary
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                LiquidGlassButton(
                    onClick = { onQuickAddGold() },
                    accentColor = AppleSystemBlue,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier.testTag("gold_banner_add_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (isId) "Tambah Emas" else "Add Gold",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        ),
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GoldMiniRateTile(
                    title = if (isId) "Emas Digital (Spot)" else "Digital Gold (Spot)",
                    primaryValue = "${formatIdrExact(summary.pricingFeed.digitalSpotPerGramIdr)}/gr",
                    subValue = "Buyback -2%: ${formatIdrExact(summary.pricingFeed.digitalBuybackPerGramIdr)}/gr",
                    accentInk = if (tpColors.isDark) Color(0xFF38BDF8) else Color(0xFF0284C7),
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
                Ios3DSubTile(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = ConcentricTokens.TileRadius
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${formatGramsExact(summary.totalGrams)} • ${formatIdrExact(summary.totalCurrentValueIdr)}",
                            style = TabularMonoTextStyle.copy(
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = tpColors.textPrimary
                            )
                        )
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (isMarketProfit) tpColors.greenSoft else tpColors.redSoft)
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = "${formatSignedIdrExact(summary.totalUnrealizedMarketPnlIdr)} (${formatSignedPctExact(summary.totalUnrealizedMarketPnlPct)})",
                                style = TabularMonoTextStyle.copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = pnlInk
                                )
                            )
                        }
                    }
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
    val tileSilhouetteBrush = Brush.radialGradient(
        colors = listOf(
            accentInk.copy(alpha = if (tpColors.isDark) 0.20f else 0.12f),
            accentInk.copy(alpha = if (tpColors.isDark) 0.06f else 0.03f),
            Color.Transparent
        )
    )
    Ios3DSubTile(
        modifier = modifier,
        cornerRadius = ConcentricTokens.TileRadius
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(tileSilhouetteBrush)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(accentInk)
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = accentInk
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = primaryValue,
                    style = TabularMonoTextStyle.copy(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = tpColors.textPrimary
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subValue,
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
    }
}

/**
 * Streamlined, Apple HIG-styled Gold Portfolio Studio for the "Emas" tab of PortfolioScreen:
 * 1. Unified Summary, Multi-App Benchmark & Action Header Card (Total Value, Buyback, P/L,
 *    app-specific rates across Pegadaian/Lakuemas/IndoGold/Pluang/Treasury/Antam/Galeri24/UBS, + Digital / + Fisik)
 * 2. Unified Segmented Detail Card (Daftar Posisi & Analisis Emas)
 */
@Composable
fun GoldPortfolioStudioSection(
    summary: GoldPortfolioSummary,
    language: AppLanguage,
    onUpsertGoldHolding: (Long, GoldProductCategory, String, Double, Double, String?, String) -> Unit,
    onDeleteGoldHolding: (Long) -> Unit,
    onRefreshAntamPrices: () -> Unit,
    onSetManualAntamOverride: (Double?, Double?) -> Unit,
    onInspectGoldSpotChart: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val isId = language == AppLanguage.ID
    val tpColors = TradePulseTheme.colors
    val goldSilhouette = Color(0xFFF59E0B)
    val goldAccentInk = if (tpColors.isDark) Color(0xFFFBBF24) else Color(0xFFD97706)
    val goldPillBg = goldSilhouette.copy(alpha = if (tpColors.isDark) 0.22f else 0.14f)
    val goldBorder = goldSilhouette.copy(alpha = if (tpColors.isDark) 0.42f else 0.34f)

    var showAddOrEditDialog by remember { mutableStateOf(false) }
    var editingPosition by remember { mutableStateOf<ValuedGoldPosition?>(null) }
    var defaultDialogCategory by remember { mutableStateOf(GoldProductCategory.DIGITAL_PLUANG) }
    var defaultDialogProvider by remember { mutableStateOf<GoldPlatformProvider?>(null) }
    var showAntamCalibrateDialog by remember { mutableStateOf(false) }
    var showFormulaExplainer by remember { mutableStateOf(false) }

    // Segmented sub-tab inside Detail Card: 0 = Daftar Posisi, 1 = Analisis Emas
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
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // =========================================================================================
        // 1. UNIFIED HERO CARD: Portfolio Value + Buyback + P/L + Live Digital & Antam Rates
        // =========================================================================================
        Ios3DCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("gold_summary_hero_card"),
            cornerRadius = ConcentricTokens.HeroRadius,
            elevation = 9.dp,
            accentGlowColor = goldSilhouette,
            borderAccentColor = goldBorder
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Top Row: Title + Compact Utility Icons (Formula ?, Calibrate Antam, Refresh)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(goldPillBg)
                                .border(1.dp, goldBorder, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Savings,
                                contentDescription = if (isId) "Portofolio Emas" else "Gold Portfolio",
                                tint = goldAccentInk,
                                modifier = Modifier.size(20.dp)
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
                                "• Emas Digital: Spot XAU/IDR = (XAU/USD × Kurs USD/IDR) ÷ 31,1035 gr, dikalibrasi mengikuti tarif beli & spread buyback aplikasi pilihan Anda (Pegadaian Digital, Lakuemas, IndoGold, Pluang, Treasury, atau Spot Umum).\n" +
                                    "• Emas Fisik: Mengacu harga ritel & buyback resmi Logam Mulia Antam, Galeri 24, atau UBS Gold (bisa dikalibrasi manual).\n" +
                                    "• P/L menampilkan selisih nilai pasar/ritel saat ini sekaligus estimasi cair bersih (buyback)."
                            } else {
                                "• Digital Gold: Spot XAU/IDR = (XAU/USD × USD/IDR) ÷ 31.1035g, calibrated to your selected app's buy & buyback spread (Pegadaian Digital, Lakuemas, IndoGold, Pluang, Treasury, or Spot Rate).\n" +
                                    "• Physical Gold: Tracks official Logam Mulia Antam, Galeri 24, or UBS Gold retail & buyback prices (supports manual calibration).\n" +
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

                // Compact Live Benchmark Rates + Multi-Platform App & Issuer Comparison Strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("gold_live_benchmark_rates_card"),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GoldMiniRateTile(
                        title = if (isId) "Emas Digital (Spot)" else "Digital Gold (Spot)",
                        primaryValue = "${formatIdrExact(feed.digitalSpotPerGramIdr)}/gr",
                        subValue = "Buyback -2%: ${formatIdrExact(feed.digitalBuybackPerGramIdr)}",
                        accentInk = if (tpColors.isDark) Color(0xFF38BDF8) else Color(0xFF0284C7),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("gold_benchmark_digital")
                    )
                    GoldMiniRateTile(
                        title = if (isId) "Fisik Antam (Ritel)" else "Official Antam (Retail)",
                        primaryValue = "${formatIdrExact(feed.antamRetailPerGramIdr)}/gr",
                        subValue = "Buyback: ${formatIdrExact(feed.antamBuybackPerGramIdr)}",
                        accentInk = goldAccentInk,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("gold_benchmark_antam")
                    )
                }

                if (feed.platformQuotes.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = if (isId) "Harga Aplikasi & Penerbit (Ketuk untuk Catat)" else "App & Issuer Quotes (Tap to Add)",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = tpColors.textSecondary
                            )
                        )
                        LazyRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("gold_multi_platform_rates_row"),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(
                                items = feed.platformQuotes,
                                key = { it.provider.providerKey }
                            ) { quote ->
                                GoldPlatformQuoteChip(
                                    quote = quote,
                                    isId = isId,
                                    onClick = {
                                        editingPosition = null
                                        defaultDialogCategory = quote.provider.category
                                        defaultDialogProvider = quote.provider
                                        showAddOrEditDialog = true
                                    }
                                )
                            }
                        }
                    }
                }

                // Symmetrical 50/50 Primary Gold Actions + Balanced Full-Width XAU Spot Chart Liquid Glass Button
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LiquidGlassButton(
                            onClick = {
                                editingPosition = null
                                defaultDialogCategory = GoldProductCategory.DIGITAL_PLUANG
                                defaultDialogProvider = GoldPlatformProvider.PEGADAIAN_DIGITAL
                                showAddOrEditDialog = true
                            },
                            accentColor = AppleSystemBlue,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("gold_add_digital_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = if (isId) "Emas Digital" else "Digital Gold",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        LiquidGlassButton(
                            onClick = {
                                editingPosition = null
                                defaultDialogCategory = GoldProductCategory.ANTAM_FISIK
                                defaultDialogProvider = GoldPlatformProvider.ANTAM_LOGAM_MULIA
                                showAddOrEditDialog = true
                            },
                            accentColor = Color(0xFFD97706),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("gold_add_antam_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = if (isId) "Emas Fisik" else "Physical Gold",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    LiquidGlassButton(
                        onClick = { onInspectGoldSpotChart() },
                        isOutlined = true,
                        accentColor = goldAccentInk,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("gold_inspect_xauusd_chart_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ShowChart,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (isId) "Grafik Emas Spot Global (XAU/USD)" else "Global Gold Spot Chart (XAU/USD)",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // =========================================================================================
        // 2. UNIFIED SEGMENTED CARD: Riwayat Posisi Emas & Analisis Kuantitatif (1 Card, 2 Tabs)
        // =========================================================================================
        Ios3DCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("gold_unified_detail_card"),
            cornerRadius = ConcentricTokens.HeroRadius,
            elevation = 9.dp,
            accentGlowColor = goldSilhouette,
            borderAccentColor = goldBorder
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Symmetrical Detached 3D Liquid Glass Tab Switcher (Daftar Posisi vs Analisis Emas)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val tabTitles = listOf(
                        if (isId) "Daftar Posisi (${summary.positions.size})" else "Holdings (${summary.positions.size})",
                        if (isId) "Analisis Emas" else "Gold Analysis"
                    )
                    val activeBlueBrush = Brush.verticalGradient(
                        colors = listOf(
                            lerp(tpColors.blueAccent, Color.White, 0.22f),
                            tpColors.blueAccent,
                            lerp(tpColors.blueAccent, Color.Black, 0.12f)
                        )
                    )
                    tabTitles.forEachIndexed { idx, label ->
                        val selected = detailSegment == idx
                        LiquidGlassChromeSurface(
                            shape = CircleShape,
                            cornerRadius = 50.dp,
                            elevation = if (selected) 7.dp else 4.dp,
                            tintColor = if (selected) tpColors.blueAccent else null,
                            contentAlignment = Alignment.Center,
                            onClick = { detailSegment = idx },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag(if (idx == 0) "gold_positions_tab_button" else "gold_analysis_tab_button")
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                                    .then(
                                        if (selected) Modifier.background(activeBlueBrush)
                                        else Modifier
                                    )
                                    .padding(horizontal = 10.dp, vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (selected) Color.White else tpColors.textSecondary
                                    ),
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    softWrap = false,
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
                                        "Belum ada posisi tersimpan. Tekan tombol + Digital atau + Fisik di atas untuk mencatat posisi emas & memilih aplikasinya."
                                    } else {
                                        "No saved gold lots yet. Tap + Digital or + Physical above to log a position and choose its platform."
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
                                        defaultDialogProvider = position.provider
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
            initialProvider = editingPosition?.provider ?: defaultDialogProvider,
            summary = summary,
            language = language,
            onDismiss = {
                showAddOrEditDialog = false
                editingPosition = null
                defaultDialogProvider = null
            },
            onConfirm = { id, cat, label, grams, avgBuy, notes, providerId ->
                onUpsertGoldHolding(id, cat, label, grams, avgBuy, notes, providerId)
                showAddOrEditDialog = false
                editingPosition = null
                defaultDialogProvider = null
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
        if (tpColors.isDark) Color(0xFFFBBF24) else Color(0xFFD97706)
    }
    val catBadgeBg = if (isDigital) {
        if (tpColors.isDark) Color(0xFF0C2238) else Color(0xFFE0F2FE)
    } else {
        Color(0xFFF59E0B).copy(alpha = if (tpColors.isDark) 0.20f else 0.14f)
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
                            text = position.provider.shortBadge,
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
                .clip(RoundedCornerShape(14.dp))
                .background(if (tpColors.isDark) Color(0xFF1C1C1E) else Color(0xFFF6F8FC))
                .padding(horizontal = 12.dp, vertical = 7.dp),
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
    val goldAccentInk = if (tpColors.isDark) Color(0xFFFBBF24) else Color(0xFFD97706)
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

@Composable
private fun GoldPlatformQuoteChip(
    quote: GoldPlatformQuote,
    isId: Boolean,
    onClick: () -> Unit
) {
    val tpColors = TradePulseTheme.colors
    val isDigital = quote.provider.category == GoldProductCategory.DIGITAL_PLUANG
    val accent = if (isDigital) {
        if (tpColors.isDark) Color(0xFF38BDF8) else Color(0xFF0284C7)
    } else {
        if (tpColors.isDark) Color(0xFFFBBF24) else Color(0xFFD97706)
    }
    val bg = if (tpColors.isDark) Color(0xFF141A24) else Color(0xFFF8FAFC)
    val border = accent.copy(alpha = if (tpColors.isDark) 0.35f else 0.25f)
    val chipSilhouette = Brush.radialGradient(
        colors = listOf(
            accent.copy(alpha = if (tpColors.isDark) 0.18f else 0.11f),
            Color.Transparent
        )
    )

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = bg,
        border = BorderStroke(0.9.dp, border),
        modifier = Modifier
            .width(158.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .testTag("gold_platform_chip_${quote.provider.providerKey}")
    ) {
        Column(
            modifier = Modifier
                .background(chipSilhouette)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = quote.provider.shortBadge,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = accent
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "-${String.format(Locale.US, "%.1f", quote.spreadPct)}%",
                    style = TabularMonoTextStyle.copy(
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = tpColors.textMuted
                    )
                )
            }
            Text(
                text = "${formatIdrExact(quote.buyPricePerGramIdr)}/gr",
                style = TabularMonoTextStyle.copy(
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = tpColors.textPrimary
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (isId) {
                    "Cair ${formatIdrExact(quote.buybackPricePerGramIdr)}"
                } else {
                    "Sell ${formatIdrExact(quote.buybackPricePerGramIdr)}"
                },
                style = TabularMonoTextStyle.copy(
                    fontSize = 9.5.sp,
                    color = tpColors.textSecondary
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Dialog for manual input of Gold platform/issuer (`providerId`), gram balance (`grams`),
 * and average buy price (`avgBuyPricePerGramIdr`) with instant platform-calibrated live calculation preview.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GoldHoldingFormDialog(
    editingPosition: ValuedGoldPosition?,
    initialCategory: GoldProductCategory,
    summary: GoldPortfolioSummary,
    language: AppLanguage,
    onDismiss: () -> Unit,
    onConfirm: (Long, GoldProductCategory, String, Double, Double, String?, String) -> Unit,
    initialProvider: GoldPlatformProvider? = null
) {
    val isId = language == AppLanguage.ID
    val tpColors = TradePulseTheme.colors
    val feed = summary.pricingFeed

    var selectedCategory by remember(editingPosition, initialCategory) {
        mutableStateOf(editingPosition?.category ?: initialCategory)
    }
    var selectedProvider by remember(editingPosition, initialCategory, initialProvider) {
        mutableStateOf(
            editingPosition?.provider
                ?: initialProvider?.takeIf { it.category == (editingPosition?.category ?: initialCategory) }
                ?: GoldPlatformProvider.defaultFor(editingPosition?.category ?: initialCategory)
        )
    }
    val selectedPlatformQuote = remember(selectedProvider, feed) {
        feed.quoteForPlatform(selectedProvider)
    }

    var labelInput by remember(editingPosition, selectedCategory) {
        mutableStateOf(
            editingPosition?.entity?.label
                ?: if (isId) selectedProvider.displayNameId else selectedProvider.displayNameEn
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
                ?: kotlin.math.round(selectedPlatformQuote.buyPricePerGramIdr).toLong().toString()
        )
    }
    var notesInput by remember(editingPosition) {
        mutableStateOf(editingPosition?.entity?.notes.orEmpty())
    }
    var errorText by remember { mutableStateOf<String?>(null) }

    val parsedGrams = PortfolioHoldingMathEngine.parseLocaleNumber(gramsInput)
    val parsedAvgBuy = PortfolioHoldingMathEngine.parseLocaleNumber(avgBuyInput)

    val livePreviewPosition = remember(selectedCategory, selectedProvider, parsedGrams, parsedAvgBuy, feed) {
        if (parsedGrams != null && parsedGrams > 0.0 && parsedAvgBuy != null && parsedAvgBuy > 0.0) {
            GoldPortfolioEngine.evaluatePosition(
                entity = GoldHoldingEntity(
                    id = editingPosition?.entity?.id ?: 0L,
                    productType = selectedCategory.storageKey,
                    providerId = selectedProvider.providerKey,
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
                        val pillBg = if (isSelected) {
                            if (cat == GoldProductCategory.DIGITAL_PLUANG) AppleSystemBlue else Color(0xFFD97706)
                        } else {
                            tpColors.subtleSurface
                        }
                        val pillInk = if (isSelected) Color.White else tpColors.textPrimary
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(CircleShape)
                                .background(pillBg)
                                .clickable {
                                    selectedCategory = cat
                                    val nextProvider = if (editingPosition != null && editingPosition.provider.category == cat) {
                                        editingPosition.provider
                                    } else {
                                        GoldPlatformProvider.defaultFor(cat)
                                    }
                                    selectedProvider = nextProvider
                                    if (editingPosition == null) {
                                        labelInput = if (isId) nextProvider.displayNameId else nextProvider.displayNameEn
                                        val nextQuote = feed.quoteForPlatform(nextProvider)
                                        avgBuyInput = kotlin.math.round(nextQuote.buyPricePerGramIdr).toLong().toString()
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

                // Multi-Platform App / Issuer Selector
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = if (isId) "Aplikasi / Penerbit Emas" else "Gold App / Issuer",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            color = tpColors.textSecondary
                        )
                    )
                    val providers = remember(selectedCategory) {
                        GoldPlatformProvider.providersFor(selectedCategory)
                    }
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        providers.forEach { provider ->
                            val isSelected = selectedProvider == provider
                            val chipBg = if (isSelected) {
                                if (selectedCategory == GoldProductCategory.DIGITAL_PLUANG) AppleSystemBlue else Color(0xFFD97706)
                            } else {
                                tpColors.subtleSurface
                            }
                            val chipInk = if (isSelected) Color.White else tpColors.textPrimary
                            Surface(
                                shape = CircleShape,
                                color = chipBg,
                                border = if (isSelected) null else BorderStroke(0.75.dp, tpColors.cardBorder),
                                modifier = Modifier
                                    .heightIn(min = 38.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        val prevDefaultNameId = selectedProvider.displayNameId
                                        val prevDefaultNameEn = selectedProvider.displayNameEn
                                        selectedProvider = provider
                                        if (editingPosition == null && (labelInput.isBlank() || labelInput == prevDefaultNameId || labelInput == prevDefaultNameEn)) {
                                            labelInput = if (isId) provider.displayNameId else provider.displayNameEn
                                        }
                                        if (editingPosition == null) {
                                            val q = feed.quoteForPlatform(provider)
                                            avgBuyInput = kotlin.math.round(q.buyPricePerGramIdr).toLong().toString()
                                        }
                                    }
                                    .testTag("gold_dialog_provider_${provider.providerKey}")
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = provider.shortBadge,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            color = chipInk
                                        )
                                    )
                                }
                            }
                        }
                    }
                    Text(
                        text = if (isId) {
                            "${selectedProvider.displayNameId}: Beli ${formatIdrExact(selectedPlatformQuote.buyPricePerGramIdr)}/gr • Buyback ${formatIdrExact(selectedPlatformQuote.buybackPricePerGramIdr)}/gr (-${String.format(Locale.US, "%.1f", selectedPlatformQuote.spreadPct)}%)"
                        } else {
                            "${selectedProvider.displayNameEn}: Buy ${formatIdrExact(selectedPlatformQuote.buyPricePerGramIdr)}/g • Buyback ${formatIdrExact(selectedPlatformQuote.buybackPricePerGramIdr)}/g (-${String.format(Locale.US, "%.1f", selectedPlatformQuote.spreadPct)}%)"
                        },
                        style = TabularMonoTextStyle.copy(
                            fontSize = 10.sp,
                            color = tpColors.textSecondary
                        )
                    )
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
                    val currentRef = selectedPlatformQuote.buyPricePerGramIdr
                    TextButton(
                        onClick = {
                            avgBuyInput = kotlin.math.round(currentRef).toLong().toString()
                        },
                        modifier = Modifier.testTag("gold_dialog_fill_spot_button")
                    ) {
                        Text(
                            text = if (isId) {
                                "Gunakan Harga ${selectedProvider.shortBadge} (${formatIdrExact(currentRef)}/gr)"
                            } else {
                                "Use ${selectedProvider.shortBadge} Rate (${formatIdrExact(currentRef)}/gr)"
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
                                text = if (isId) "Nilai Saat Ini (${selectedProvider.shortBadge}): ${formatIdrExact(livePreviewPosition.currentPortfolioValueIdr)}" else "Current Value (${selectedProvider.shortBadge}): ${formatIdrExact(livePreviewPosition.currentPortfolioValueIdr)}",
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
            LiquidGlassButton(
                onClick = {
                    val g = PortfolioHoldingMathEngine.parseLocaleNumber(gramsInput)
                    val avg = PortfolioHoldingMathEngine.parseLocaleNumber(avgBuyInput)
                    if (g == null || g <= 0.0) {
                        errorText = if (isId) "Masukkan saldo gram yang valid (> 0)." else "Enter a valid gram balance (> 0)."
                        return@LiquidGlassButton
                    }
                    if (avg == null || avg <= 0.0) {
                        errorText = if (isId) "Masukkan harga beli rata-rata (Rp/gr) yang valid." else "Enter a valid average buy price (IDR/g)."
                        return@LiquidGlassButton
                    }
                    onConfirm(
                        editingPosition?.entity?.id ?: 0L,
                        selectedCategory,
                        labelInput,
                        g,
                        avg,
                        notesInput,
                        selectedProvider.providerKey
                    )
                },
                accentColor = AppleSystemBlue,
                modifier = Modifier.testTag("gold_dialog_save_button")
            ) {
                Text(
                    text = if (isId) "Simpan Posisi" else "Save Position",
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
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
            LiquidGlassButton(
                onClick = {
                    val r = PortfolioHoldingMathEngine.parseLocaleNumber(retailInput)
                    val b = PortfolioHoldingMathEngine.parseLocaleNumber(buybackInput)
                    if (r == null || r < 200_000.0 || b == null || b < 150_000.0 || b > r) {
                        err = if (isId) "Pastikan harga ritel & buyback valid (buyback <= ritel)." else "Ensure retail and buyback prices are valid (buyback <= retail)."
                        return@LiquidGlassButton
                    }
                    onSaveOverride(r, b)
                },
                accentColor = AppleSystemBlue,
                modifier = Modifier.testTag("antam_calibrate_save_button")
            ) {
                Text(
                    text = if (isId) "Terapkan" else "Apply",
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isId) "Batal" else "Cancel")
            }
        }
    )
}
