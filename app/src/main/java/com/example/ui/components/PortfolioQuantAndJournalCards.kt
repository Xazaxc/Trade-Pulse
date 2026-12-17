package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.MarketAssetSnapshot
import com.example.data.PortfolioHolding
import com.example.data.ResolvedAsset
import com.example.data.SymbolResolver
import com.example.data.TradingJournalEntry
import com.example.domain.AdvancedPortfolioOptimizationReport
import com.example.domain.CognitivePsychologyEngine
import com.example.domain.StrategyMode
import com.example.domain.TechnicalEngine
import com.example.domain.TradePsychologyTag
import com.example.domain.TradingJournalAnalyticsEngine
import com.example.domain.TradingJournalAnalyticsReport
import com.example.domain.UserPsychologyProfile
import com.example.ui.theme.AppleAmber
import com.example.ui.theme.AppleGreen
import com.example.ui.theme.AppleRed
import com.example.ui.theme.AppleSystemBlue
import com.example.ui.theme.ConcentricTokens
import com.example.ui.theme.TabularMonoTextStyle
import com.example.ui.theme.TradePulseTheme
import com.example.util.AppLanguage
import com.example.util.DisplayCurrency
import com.example.util.PriceFormatter
import java.util.Locale

/**
 * Institutional Quantitative Risk & Portfolio Optimization Card:
 * - Monte Carlo Value at Risk (VaR 95% / 99%) & Conditional VaR (CVaR / Expected Shortfall)
 * - Black-Litterman & Risk Parity target allocation table with 1-tap target apply
 * - Pairwise Asset Correlation Matrix heatmap
 */
@Composable
fun PortfolioQuantRiskCard(
    report: AdvancedPortfolioOptimizationReport,
    currency: DisplayCurrency,
    usdToIdrRate: Double,
    language: AppLanguage,
    onApplyTargets: (Map<String, Double>) -> Unit,
    modifier: Modifier = Modifier
) {
    val tpColors = TradePulseTheme.colors
    val isId = language == AppLanguage.ID
    val mc = report.monteCarlo
    val corr = report.correlationMatrix

    fun fmtMoney(usd: Double): String {
        return if (currency == DisplayCurrency.IDR) {
            PriceFormatter.formatIdr(usd * usdToIdrRate, compact = true)
        } else {
            PriceFormatter.formatUsd(usd)
        }
    }

    var showQuantHelp by remember { mutableStateOf(false) }
    var isQuantHelpExpandedSize by remember { mutableStateOf(false) }

    Ios3DCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("portfolio_quant_risk_card"),
        cornerRadius = ConcentricTokens.HeroRadius,
        elevation = 9.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .uiSelfHealProbe(
                            screenId = "portfolio_quant",
                            nodeId = "quant_title_group",
                            groupId = "quant_header_siblings",
                            rowBaselineGroup = "quant_header_row",
                            role = com.example.domain.UiScreenRole.PORTFOLIO_ANALYTICS
                        )
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(tpColors.blueSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoGraph,
                            contentDescription = null,
                            tint = tpColors.blueAccent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column {
                        Text(
                            text = if (isId) "Optimasi Kuantitatif & Risiko VaR" else "Quant Optimization & VaR Risk",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = tpColors.textPrimary
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            onTextLayout = {
                                reportSelfHealTextLayout(
                                    screenId = "portfolio_quant",
                                    nodeId = "quant_title_text",
                                    role = com.example.domain.UiScreenRole.PORTFOLIO_ANALYTICS,
                                    maxLines = 1,
                                    result = it
                                )
                            }
                        )
                        Text(
                            text = "Black-Litterman • Risk Parity • Monte Carlo (${mc.simulationPaths}x)",
                            style = MaterialTheme.typography.labelSmall.copy(color = tpColors.textMuted),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .uiSelfHealProbe(
                            screenId = "portfolio_quant",
                            nodeId = "quant_help_button",
                            groupId = "quant_header_siblings",
                            rowBaselineGroup = "quant_header_row",
                            role = com.example.domain.UiScreenRole.PORTFOLIO_ANALYTICS,
                            isInteractive = true
                        )
                        .clickable { showQuantHelp = !showQuantHelp }
                        .testTag("quant_risk_help_toggle"),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(if (showQuantHelp) AppleSystemBlue else tpColors.blueSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "?",
                            style = TabularMonoTextStyle.copy(
                                fontSize = 14.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (showQuantHelp) Color.White else tpColors.blueOnSoft
                            )
                        )
                    }
                }
            }

            AnimatedVisibility(visible = showQuantHelp) {
                androidx.compose.foundation.layout.BoxWithConstraints(
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val isCompactWidth = maxWidth < 360.dp
                    val bodyFontSize = when {
                        isQuantHelpExpandedSize -> 13.sp
                        isCompactWidth -> 11.sp
                        else -> 11.8.sp
                    }
                    val bodyLineHeight = when {
                        isQuantHelpExpandedSize -> 19.sp
                        isCompactWidth -> 15.5.sp
                        else -> 17.sp
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = tpColors.blueSoft.copy(alpha = if (tpColors.isDark) 0.32f else 0.65f),
                        border = BorderStroke(1.dp, tpColors.blueAccent.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("quant_risk_help_card")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(if (isCompactWidth) 10.dp else 13.dp),
                            verticalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isId) {
                                        "Panduan Membaca & Menggunakan VaR / Optimasi"
                                    } else {
                                        "How to Read & Use VaR & Quant Optimization"
                                    },
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.ExtraBold,
                                        color = tpColors.blueOnSoft
                                    ),
                                    modifier = Modifier.weight(1f)
                                )
                                Surface(
                                    shape = CircleShape,
                                    color = tpColors.cardBg,
                                    border = BorderStroke(0.75.dp, tpColors.blueAccent.copy(alpha = 0.4f)),
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .clickable { isQuantHelpExpandedSize = !isQuantHelpExpandedSize }
                                        .testTag("quant_risk_help_size_toggle")
                                ) {
                                    Text(
                                        text = if (isQuantHelpExpandedSize) {
                                            if (isId) "Ringkas" else "Compact"
                                        } else {
                                            if (isId) "Perbesar" else "Expand"
                                        },
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = tpColors.blueOnSoft
                                        ),
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            val guideItems = if (isId) {
                                listOf(
                                    "• VaR 95% (Value at Risk): Estimasi batas penurunan wajar portofolio dalam ${mc.horizonDays} hari ke depan pada tingkat keyakinan 95% berdasarkan ${mc.simulationPaths} simulasi Monte Carlo.",
                                    "• CVaR 95% (Tail Risk / Expected Shortfall): Rata-rata potensi kerugian jika terjadi skenario pasar ekstrem (5% kondisi terburuk). Gunakan angka ini untuk menyiapkan cadangan kas.",
                                    "• Sharpe & Diversifikasi: Semakin tinggi Sharpe Ratio (>1,0) dan Skor Diversifikasi, semakin efisien imbal hasil dibanding gejolak risikonya.",
                                    "• Cara Pakai Tabel Bobot (Black-Litterman & Risk Parity): Bandingkan bobot 'Saat Ini' dengan 'Optimal'. Tekan tombol 'Terapkan Target Optimal' untuk menyelaraskan porsi aset secara otomatis."
                                )
                            } else {
                                listOf(
                                    "• VaR 95% (Value at Risk): Maximum expected portfolio loss over ${mc.horizonDays} days at 95% confidence across ${mc.simulationPaths} Monte Carlo paths.",
                                    "• CVaR 95% (Tail Risk): Average loss during extreme 5% tail-risk market events. Use this to size your cash buffer.",
                                    "• Sharpe & Diversification: Higher Sharpe (>1.0) and Diversification Score indicate stronger risk-adjusted efficiency.",
                                    "• How to Use Target Weights: Compare 'Current' vs 'Optimal' (Black-Litterman + Risk Parity) and tap 'Apply Optimal Targets' to sync your rebalance plan."
                                )
                            }

                            val displayedItems = if (isQuantHelpExpandedSize) guideItems else guideItems.take(3)
                            displayedItems.forEach { bullet ->
                                Text(
                                    text = bullet,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontSize = bodyFontSize,
                                        lineHeight = bodyLineHeight,
                                        color = tpColors.textPrimary
                                    )
                                )
                            }
                        }
                    }
                }
            }

            // 2x2 Monte Carlo Tail Risk Bento
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuantRiskWell(
                        label = "VaR 95% (${mc.horizonDays}D)",
                        value = "-${fmt1(mc.var95Pct)}%",
                        subValue = fmtMoney(mc.var95AmountUsd),
                        accent = tpColors.amberAccent,
                        modifier = Modifier.weight(1f)
                    )
                    QuantRiskWell(
                        label = "CVaR 95% (Tail)",
                        value = "-${fmt1(mc.cvar95Pct)}%",
                        subValue = fmtMoney(mc.cvar95AmountUsd),
                        accent = tpColors.redAccent,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuantRiskWell(
                        label = "VaR 99% (Extreme)",
                        value = "-${fmt1(mc.var99Pct)}%",
                        subValue = "Vol ${fmt1(report.annualizedPortfolioVolPct)}%/yr",
                        accent = tpColors.redAccent,
                        modifier = Modifier.weight(1f)
                    )
                    QuantRiskWell(
                        label = if (isId) "Skor Diversifikasi" else "Diversification",
                        value = "${corr.diversificationScore}/100",
                        subValue = "Avg r = ${fmt2(corr.averagePairwiseCorrelation)}",
                        accent = if (corr.diversificationScore >= 60) tpColors.greenAccent else tpColors.amberAccent,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Black-Litterman vs Risk Parity Weights Table
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(tpColors.surfaceWell)
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = if (isId) "Aset" else "Asset",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, color = tpColors.textMuted),
                        modifier = Modifier.weight(1.1f)
                    )
                    Text(
                        text = if (isId) "Saat Ini" else "Curr",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, color = tpColors.textMuted),
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(0.9f)
                    )
                    Text(
                        text = "Risk Par",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, color = tpColors.blueAccent),
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "Black-Lit",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, color = tpColors.greenAccent),
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(1f)
                    )
                }
                HorizontalDivider(color = tpColors.hairline)
                report.allocations.forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = row.symbol,
                            style = TabularMonoTextStyle.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = tpColors.textPrimary),
                            modifier = Modifier.weight(1.1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${fmt1(row.currentWeightPct)}%",
                            style = TabularMonoTextStyle.copy(fontSize = 11.sp, color = tpColors.textSecondary),
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(0.9f)
                        )
                        Text(
                            text = "${fmt1(row.riskParityWeightPct)}%",
                            style = TabularMonoTextStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = tpColors.blueAccent),
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${fmt1(row.blackLittermanWeightPct)}%",
                            style = TabularMonoTextStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold, color = tpColors.greenAccent),
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Apply buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LiquidGlassButton(
                    onClick = {
                        val targets = report.allocations.associate { it.tvSymbol to it.riskParityWeightPct }
                        onApplyTargets(targets)
                    },
                    isOutlined = true,
                    accentColor = tpColors.blueAccent,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("apply_risk_parity_button")
                ) {
                    Text(
                        text = if (isId) "Pakai Risk Parity" else "Apply Risk Parity",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.5.sp,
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
                        val targets = report.allocations.associate { it.tvSymbol to it.blackLittermanWeightPct }
                        onApplyTargets(targets)
                    },
                    accentColor = tpColors.blueAccent,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("apply_black_litterman_button")
                ) {
                    Text(
                        text = if (isId) "Pakai Black-Lit" else "Apply Black-Lit",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Correlation Matrix Heatmap (when >= 2 assets)
            if (corr.symbols.size >= 2) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = if (isId) "Matriks Korelasi Antar-Aset" else "Pairwise Asset Correlation Matrix",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = tpColors.textSecondary
                        )
                    )
                    // Header row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Spacer(Modifier.weight(1f))
                        corr.symbols.forEach { sym ->
                            Text(
                                text = sym.take(5),
                                style = TabularMonoTextStyle.copy(fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = tpColors.textMuted),
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    corr.symbols.forEachIndexed { r, rowSym ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = rowSym.take(5),
                                style = TabularMonoTextStyle.copy(fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = tpColors.textMuted),
                                maxLines = 1,
                                modifier = Modifier.weight(1f)
                            )
                            corr.matrix[r].forEachIndexed { c, corrVal ->
                                val cellColor = when {
                                    r == c -> tpColors.surfaceWell
                                    corrVal >= 0.70 -> tpColors.redAccent.copy(alpha = 0.28f)
                                    corrVal >= 0.35 -> tpColors.amberAccent.copy(alpha = 0.24f)
                                    corrVal <= 0.0 -> tpColors.greenAccent.copy(alpha = 0.28f)
                                    else -> tpColors.blueAccent.copy(alpha = 0.20f)
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(28.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(cellColor),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = String.format(Locale.US, "%.2f", corrVal),
                                        style = TabularMonoTextStyle.copy(
                                            fontSize = 9.5.sp,
                                            fontWeight = if (r == c) FontWeight.Normal else FontWeight.Bold,
                                            color = tpColors.textPrimary
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Text(
                text = if (isId) report.summaryId else report.summaryEn,
                style = MaterialTheme.typography.bodySmall.copy(
                    color = tpColors.textSecondary,
                    lineHeight = 16.sp
                )
            )
        }
    }
}

@Composable
private fun QuantRiskWell(
    label: String,
    value: String,
    subValue: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val tpColors = TradePulseTheme.colors
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(tpColors.surfaceWell)
            .border(0.75.dp, tpColors.hairline.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, color = tpColors.textMuted),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            style = TabularMonoTextStyle.copy(fontSize = 14.5.sp, fontWeight = FontWeight.ExtraBold, color = accent),
            maxLines = 1
        )
        Text(
            text = subValue,
            style = TabularMonoTextStyle.copy(fontSize = 9.5.sp, color = tpColors.textSecondary),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Execution Logbook & Signal Reconciliation Card (strictly separated from the Cognitive Psychology Studio).
 * Automatically reflects live market prices for OPEN trades and links into Mindset analytics.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TradingJournalSectionCard(
    entries: List<TradingJournalEntry>,
    analytics: TradingJournalAnalyticsReport,
    language: AppLanguage,
    onOpenAddDialog: () -> Unit,
    onCloseTrade: (TradingJournalEntry) -> Unit,
    onDeleteEntry: (String) -> Unit,
    modifier: Modifier = Modifier,
    snapshots: Map<String, MarketAssetSnapshot> = emptyMap(),
    onNavigateToPsychology: (() -> Unit)? = null,
    hasMoreEntries: Boolean = false,
    isLoadingMoreEntries: Boolean = false,
    onLoadMoreEntries: (() -> Unit)? = null
) {
    val tpColors = TradePulseTheme.colors
    val isId = language == AppLanguage.ID
    var showHowItWorks by remember { mutableStateOf(false) }
    var statusFilter by remember { mutableStateOf("ALL") } // "ALL", "OPEN", "CLOSED"
    var visibleCount by remember(statusFilter) { mutableStateOf(8) }

    val filteredEntries = remember(entries, statusFilter) {
        when (statusFilter) {
            "OPEN" -> entries.filter { !it.status.equals("CLOSED", ignoreCase = true) }
            "CLOSED" -> entries.filter { it.status.equals("CLOSED", ignoreCase = true) }
            else -> entries
        }
    }

    Ios3DCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("trading_journal_card"),
        cornerRadius = ConcentricTokens.HeroRadius,
        elevation = 9.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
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
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(tpColors.blueSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MenuBook,
                            contentDescription = null,
                            tint = tpColors.blueAccent,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Column {
                        Text(
                            text = if (isId) "Jurnal Trading" else "Trading Journal",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = tpColors.textPrimary
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isId) {
                                "${analytics.totalTrades} catatan (${analytics.openTrades} aktif • ${analytics.closedTrades} tutup)"
                            } else {
                                "${analytics.totalTrades} trades (${analytics.openTrades} open • ${analytics.closedTrades} closed)"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(color = tpColors.textMuted)
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    LiquidGlassButton(
                        onClick = { showHowItWorks = !showHowItWorks },
                        isOutlined = true,
                        accentColor = AppleSystemBlue,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("journal_how_it_works_toggle")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = if (isId) "Cara kerja jurnal" else "How journal works",
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Info",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold
                            ),
                            maxLines = 1,
                            softWrap = false
                        )
                        Spacer(Modifier.width(2.dp))
                        Icon(
                            imageVector = if (showHowItWorks) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                    }

                    LiquidGlassButton(
                        onClick = onOpenAddDialog,
                        accentColor = AppleSystemBlue,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("add_journal_entry_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (isId) "Catat" else "Log",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            // Friendly 3-Step Guide explaining how Journal connects to App Live Data & Psychology
            AnimatedVisibility(visible = showHowItWorks) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = tpColors.blueSoft.copy(alpha = if (tpColors.isDark) 0.30f else 0.60f),
                    border = BorderStroke(0.75.dp, tpColors.blueAccent.copy(alpha = 0.28f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("journal_how_it_works_card")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = if (isId) "Cara Kerja Jurnal (Otomatis Terhubung ke Data Pasar)" else "How It Works (Auto-Synced to Market Data)",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = tpColors.blueOnSoft
                            )
                        )
                        val steps = if (isId) {
                            listOf(
                                "1. Klik 'Catat' atau catat langsung dari Grafik Aset — harga pasar live & skor sinyal aplikasi langsung terisi otomatis.",
                                "2. Posisi berstatus OPEN akan terus memantau pergerakan harga pasar untuk menampilkan estimasi P&L berjalan.",
                                "3. Klik centang (✓) saat keluar posisi untuk menghitung Win Rate & menyalurkan data ke modul Psikologi."
                            )
                        } else {
                            listOf(
                                "1. Tap 'Log' or record from any Asset Detail page — live prices & technical scores auto-populate.",
                                "2. OPEN entries track live market price updates to show real-time floating P&L.",
                                "3. Tap checkmark (✓) on exit to calculate Win Rate & feed your Cognitive Psychology profile."
                            )
                        }
                        steps.forEach { step ->
                            Text(
                                text = step,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 11.5.sp,
                                    lineHeight = 16.sp,
                                    color = tpColors.textPrimary
                                )
                            )
                        }
                    }
                }
            }

            // Execution Reconciliation Wells
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QuantRiskWell(
                    label = if (isId) "Ikut Sinyal App" else "Aligned w/ Signal",
                    value = "${fmt1(analytics.followedSignalWinRatePct)}%",
                    subValue = "${analytics.followedSignalCount} trade (${fmtSigned1(analytics.followedSignalAvgPnlPct)}%)",
                    accent = AppleGreen,
                    modifier = Modifier.weight(1f)
                )
                QuantRiskWell(
                    label = if (isId) "Lawan / Manual" else "Override Signal",
                    value = "${fmt1(analytics.overrideSignalWinRatePct)}%",
                    subValue = "${analytics.overrideSignalCount} trade (${fmtSigned1(analytics.overrideSignalAvgPnlPct)}%)",
                    accent = AppleAmber,
                    modifier = Modifier.weight(1f)
                )
            }

            // Compact Execution Quality Strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    (if (isId) "Win Rate" else "Win Rate") to "${fmt1(analytics.overallWinRatePct)}%",
                    "Profit Factor" to "${fmt2(analytics.profitFactor)}×",
                    (if (isId) "Disiplin" else "Discipline") to "${analytics.disciplineScore}/100"
                ).forEach { (k, v) ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = tpColors.surfaceWell,
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = k,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, color = tpColors.textMuted),
                                maxLines = 1
                            )
                            Text(
                                text = v,
                                style = TabularMonoTextStyle.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = tpColors.textPrimary)
                            )
                        }
                    }
                }
            }

            // Execution Summary Note
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = tpColors.surfaceWell,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (isId) analytics.coachingInsightId else analytics.coachingInsightEn,
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = tpColors.textSecondary,
                        lineHeight = 16.sp
                    ),
                    modifier = Modifier.padding(10.dp)
                )
            }

            // Entries Filter + List
            if (entries.isNotEmpty()) {
                HorizontalDivider(color = tpColors.hairline)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf(
                        "ALL" to (if (isId) "Semua (${entries.size})" else "All (${entries.size})"),
                        "OPEN" to (if (isId) "Aktif (${analytics.openTrades})" else "Open (${analytics.openTrades})"),
                        "CLOSED" to (if (isId) "Tutup (${analytics.closedTrades})" else "Closed (${analytics.closedTrades})")
                    ).forEach { (code, title) ->
                        val active = statusFilter == code
                        Surface(
                            shape = CircleShape,
                            color = if (active) tpColors.blueSoft else tpColors.surfaceWell,
                            border = BorderStroke(0.75.dp, if (active) tpColors.blueAccent else tpColors.hairline),
                            modifier = Modifier.clickable { statusFilter = code }
                        ) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.5.sp,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    color = if (active) tpColors.blueOnSoft else tpColors.textPrimary
                                ),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }

                filteredEntries.take(visibleCount).forEach { entry ->
                    val isClosed = entry.status.equals("CLOSED", ignoreCase = true)
                    val liveSnapPrice = snapshots[entry.tvSymbol]?.lastPrice?.takeIf { it.isFinite() && it > 0.0 }
                    val liveFloatingPnlPct = if (!isClosed && liveSnapPrice != null) {
                        TradingJournalAnalyticsEngine.computePnlPercent(entry.direction, entry.entryPrice, liveSnapPrice)
                    } else null
                    val displayPct = if (isClosed) entry.pnlPercent else liveFloatingPnlPct
                    val pnlColor = when {
                        displayPct == null -> AppleSystemBlue
                        displayPct >= 0.0 -> AppleGreen
                        else -> AppleRed
                    }
                    val psych = TradePsychologyTag.fromRaw(entry.psychologyTag)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = tpColors.surfaceWell,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "${entry.symbol} • ${entry.direction}",
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            color = tpColors.textPrimary
                                        )
                                    )
                                    Text(
                                        text = when {
                                            isClosed -> "${fmtSigned1(entry.pnlPercent)}%"
                                            liveFloatingPnlPct != null -> "OPEN (${fmtSigned1(liveFloatingPnlPct)}%)"
                                            else -> "OPEN"
                                        },
                                        style = TabularMonoTextStyle.copy(
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = pnlColor
                                        )
                                    )
                                }
                                Text(
                                    text = "${if (isId) psych.labelId else psych.labelEn} • ${entry.entryReason}",
                                    style = MaterialTheme.typography.labelSmall.copy(color = tpColors.textSecondary),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Entry ${fmtPriceCompact(entry.entryPrice)} • Sinyal App: ${entry.appSignalAtEntry} (${entry.appScoreAtEntry}/100)",
                                    style = TabularMonoTextStyle.copy(fontSize = 9.5.sp, color = tpColors.textMuted),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (!isClosed) {
                                    IconButton(onClick = { onCloseTrade(entry) }) {
                                        Icon(
                                            imageVector = Icons.Rounded.CheckCircleOutline,
                                            contentDescription = if (isId) "Tutup trade" else "Close trade",
                                            tint = AppleGreen
                                        )
                                    }
                                }
                                IconButton(onClick = { onDeleteEntry(entry.id) }) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = if (isId) "Hapus jurnal" else "Delete journal entry",
                                        tint = AppleRed
                                    )
                                }
                            }
                        }
                    }
                }

                val hasMoreLocal = filteredEntries.size > visibleCount
                if (hasMoreLocal || (hasMoreEntries && onLoadMoreEntries != null)) {
                    LiquidGlassButton(
                        onClick = {
                            if (hasMoreLocal) {
                                visibleCount += 12
                            } else {
                                visibleCount += 25
                                onLoadMoreEntries?.invoke()
                            }
                        },
                        enabled = !isLoadingMoreEntries,
                        isOutlined = true,
                        accentColor = tpColors.blueAccent,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("journal_load_more_btn")
                    ) {
                        Text(
                            text = when {
                                isLoadingMoreEntries -> if (isId) "Memuat riwayat jurnal..." else "Loading older entries..."
                                hasMoreLocal -> if (isId) "Tampilkan lebih banyak (${filteredEntries.size - visibleCount} lagi)" else "Show more (${filteredEntries.size - visibleCount} more)"
                                else -> if (isId) "Muat riwayat sebelumnya dari Cloud" else "Load older history from Cloud"
                            },
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (onNavigateToPsychology != null) {
                LiquidGlassButton(
                    onClick = onNavigateToPsychology,
                    isOutlined = true,
                    accentColor = Color(0xFF9333EA),
                    shape = RoundedCornerShape(16.dp),
                    cornerRadius = 16.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("journal_goto_psychology_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Psychology,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isId) "Lihat Analisis Psikologi & Pola Pikir →" else "Open Cognitive Psychology & Mindset Lab →",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 11.5.sp,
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
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddJournalEntryDialog(
    initialSymbol: String = "NVDA",
    initialEntryPrice: Double? = null,
    initialAppSignal: String = "UNKNOWN",
    initialAppScore: Int = 50,
    language: AppLanguage,
    onDismiss: () -> Unit,
    onConfirm: (
        asset: ResolvedAsset,
        direction: String,
        entryPrice: Double,
        exitPrice: Double?,
        quantity: Double,
        entryReason: String,
        exitReason: String?,
        psychologyTag: TradePsychologyTag,
        appSignal: String,
        appScore: Int
    ) -> Unit,
    snapshots: Map<String, MarketAssetSnapshot> = emptyMap(),
    holdings: List<PortfolioHolding> = emptyList(),
    psychologyProfile: UserPsychologyProfile? = null
) {
    val isId = language == AppLanguage.ID
    val tpColors = TradePulseTheme.colors

    val quickAssetPool = remember(holdings) {
        val heldAssets = holdings.map { it.toResolvedAsset() }
        val popularDefaults = listOf("NVDA", "AAPL", "BTC", "XAUUSD", "BBCA", "SPY", "ETH")
            .mapNotNull { sym -> SymbolResolver.POPULAR_ASSETS_INDEX.firstOrNull { it.symbol == sym } }
        (heldAssets + popularDefaults).distinctBy { it.tvSymbol }.take(10)
    }

    var symbolInput by remember { mutableStateOf(initialSymbol) }
    val resolvedPreview = remember(symbolInput) {
        val clean = symbolInput.trim().ifBlank { initialSymbol }
        SymbolResolver.resolveAssetSymbol(clean)
    }
    val liveSnapshot = snapshots[resolvedPreview.tvSymbol]
    val liveAnalysis = remember(resolvedPreview.tvSymbol, liveSnapshot?.lastPrice, language) {
        liveSnapshot?.takeIf { it.dailyCandles.size >= 14 }?.let { snap ->
            TechnicalEngine.analyzeTechnicals(
                symbol = snap.asset.symbol,
                candles = snap.dailyCandles,
                mode = StrategyMode.TRADING,
                category = snap.asset.category,
                language = language
            )
        }
    }
    val matchedHolding = remember(resolvedPreview.tvSymbol, holdings) {
        holdings.firstOrNull { it.tvSymbol == resolvedPreview.tvSymbol }
    }
    val effectiveAppSignal = liveAnalysis?.decision?.name ?: initialAppSignal
    val effectiveAppScore = liveAnalysis?.totalScore ?: initialAppScore
    val effectiveLivePrice = liveSnapshot?.lastPrice?.takeIf { it.isFinite() && it > 0.0 }
        ?: initialEntryPrice?.takeIf { it > 0.0 }
        ?: matchedHolding?.averagePrice

    var direction by remember {
        mutableStateOf(if (effectiveAppSignal == "AVOID") "SHORT" else "LONG")
    }
    var entryPriceInput by remember {
        mutableStateOf(effectiveLivePrice?.takeIf { it > 0.0 }?.toString().orEmpty())
    }
    var exitPriceInput by remember { mutableStateOf("") }
    var qtyInput by remember {
        mutableStateOf(matchedHolding?.quantity?.takeIf { it > 0.0 }?.toString() ?: "1")
    }
    var entryReason by remember { mutableStateOf("") }
    var exitReason by remember { mutableStateOf("") }
    var selectedPsych by remember { mutableStateOf(TradePsychologyTag.DISCIPLINED) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (isId) "Catat Jurnal Trading" else "Log Trading Journal",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (quickAssetPool.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        quickAssetPool.forEach { quick ->
                            val isSelected = resolvedPreview.tvSymbol == quick.tvSymbol
                            Surface(
                                shape = CircleShape,
                                color = if (isSelected) tpColors.blueSoft else tpColors.subtleSurface,
                                border = BorderStroke(0.75.dp, if (isSelected) tpColors.blueAccent else tpColors.hairline),
                                modifier = Modifier
                                    .testTag("journal_quick_asset_${quick.symbol}")
                                    .clickable {
                                        symbolInput = quick.symbol
                                        val qPrice = snapshots[quick.tvSymbol]?.lastPrice?.takeIf { it > 0.0 }
                                            ?: holdings.firstOrNull { it.tvSymbol == quick.tvSymbol }?.averagePrice
                                        if (qPrice != null && qPrice > 0.0) {
                                            entryPriceInput = qPrice.toString()
                                        }
                                        val qQty = holdings.firstOrNull { it.tvSymbol == quick.tvSymbol }?.quantity
                                        if (qQty != null && qQty > 0.0) {
                                            qtyInput = qQty.toString()
                                        }
                                    }
                            ) {
                                Text(
                                    text = quick.symbol,
                                    style = TabularMonoTextStyle.copy(
                                        fontSize = 10.5.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) tpColors.blueOnSoft else tpColors.textPrimary
                                    ),
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = symbolInput,
                    onValueChange = { symbolInput = it.uppercase().take(16) },
                    label = { Text(if (isId) "Ticker Aset (mis. NVDA, BBCA, BTC)" else "Asset Ticker") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("journal_symbol_input")
                )

                // Live Auto-Data Preview Banner
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = tpColors.subtleSurface,
                    border = BorderStroke(0.75.dp, tpColors.hairline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("journal_auto_data_card")
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isId) "Data Live App (${resolvedPreview.symbol})" else "App Live Data (${resolvedPreview.symbol})",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = tpColors.blueOnSoft
                                )
                            )
                            Text(
                                text = "$effectiveAppSignal ($effectiveAppScore/100)",
                                style = TabularMonoTextStyle.copy(
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = tpColors.textPrimary
                                )
                            )
                        }
                        val priceStr = effectiveLivePrice?.let { fmtPriceCompact(it) } ?: "--"
                        val holdStr = matchedHolding?.let { " • Posisi: ${it.quantity}" }.orEmpty()
                        Text(
                            text = if (isId) "Harga pasar: $priceStr$holdStr" else "Market price: $priceStr$holdStr",
                            style = TabularMonoTextStyle.copy(fontSize = 10.5.sp, color = tpColors.textSecondary)
                        )
                        LiquidGlassButton(
                            onClick = {
                                if (effectiveLivePrice != null && effectiveLivePrice > 0.0) {
                                    entryPriceInput = effectiveLivePrice.toString()
                                }
                                if (matchedHolding != null && matchedHolding.quantity > 0.0) {
                                    qtyInput = matchedHolding.quantity.toString()
                                }
                                direction = if (effectiveAppSignal == "AVOID") "SHORT" else "LONG"
                                val rsiTxt = liveAnalysis?.indicators?.rsi14?.toInt()?.let { " • RSI $it" }.orEmpty()
                                val tpTxt = liveAnalysis?.tradingPlan?.tp1?.let { " • TP1 ${fmtPriceCompact(it)}" }.orEmpty()
                                entryReason = if (isId) {
                                    "Sinyal $effectiveAppSignal ($effectiveAppScore/100)$rsiTxt$tpTxt"
                                } else {
                                    "Signal $effectiveAppSignal ($effectiveAppScore/100)$rsiTxt$tpTxt"
                                }
                                errorMsg = null
                            },
                            isOutlined = true,
                            accentColor = tpColors.blueAccent,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("journal_autofill_btn")
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = if (isId) "Isi Otomatis Harga & Sinyal App" else "Auto-Fill Live Price & Signal",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf("LONG", "SHORT").forEach { dir ->
                        val active = direction == dir
                        LiquidGlassChromeSurface(
                            shape = CircleShape,
                            cornerRadius = 50.dp,
                            elevation = if (active) 7.dp else 3.dp,
                            tintColor = if (active) AppleSystemBlue else null,
                            contentAlignment = Alignment.Center,
                            onClick = { direction = dir },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                                    .then(
                                        if (active) {
                                            Modifier.background(
                                                Brush.verticalGradient(
                                                    listOf(
                                                        lerp(AppleSystemBlue, Color.White, 0.20f),
                                                        AppleSystemBlue,
                                                        lerp(AppleSystemBlue, Color.Black, 0.14f)
                                                    )
                                                ),
                                                CircleShape
                                            )
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = dir,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                                        color = if (active) Color.White else tpColors.textPrimary
                                    ),
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = entryPriceInput,
                        onValueChange = { entryPriceInput = it; errorMsg = null },
                        label = { Text(if (isId) "Harga Entry" else "Entry Price") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1.2f).testTag("journal_entry_price_input")
                    )
                    OutlinedTextField(
                        value = qtyInput,
                        onValueChange = { qtyInput = it },
                        label = { Text(if (isId) "Qty/Unit" else "Qty") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(0.8f)
                    )
                }
                OutlinedTextField(
                    value = exitPriceInput,
                    onValueChange = { exitPriceInput = it },
                    label = { Text(if (isId) "Harga Exit (Opsional jika sudah tutup)" else "Exit Price (Optional)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = entryReason,
                    onValueChange = { entryReason = it.take(250); errorMsg = null },
                    label = { Text(if (isId) "Alasan Entry (wajib)" else "Entry Rationale (required)") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth().testTag("journal_entry_reason_input")
                )
                if (exitPriceInput.isNotBlank()) {
                    OutlinedTextField(
                        value = exitReason,
                        onValueChange = { exitReason = it.take(250) },
                        label = { Text(if (isId) "Alasan Exit" else "Exit Rationale") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Text(
                    text = if (isId) "Kondisi Emosi Saat Eksekusi" else "Emotional State at Entry",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TradePsychologyTag.entries.forEach { tag ->
                        val active = selectedPsych == tag
                        Surface(
                            shape = CircleShape,
                            color = if (active) AppleSystemBlue.copy(alpha = 0.18f) else Color.Transparent,
                            border = BorderStroke(1.dp, if (active) AppleSystemBlue else Color.Gray.copy(alpha = 0.4f)),
                            modifier = Modifier.clickable { selectedPsych = tag }
                        ) {
                            Text(
                                text = if (isId) tag.labelId else tag.labelEn,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal
                                ),
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
                if (psychologyProfile != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFAF52DE).copy(alpha = 0.10f),
                        border = BorderStroke(0.75.dp, Color(0xFFAF52DE).copy(alpha = 0.30f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("journal_psychology_hint")
                    ) {
                        Text(
                            text = CognitivePsychologyEngine.buildJournalPreTradeHint(
                                profile = psychologyProfile,
                                symbol = resolvedPreview.symbol,
                                appSignal = effectiveAppSignal,
                                direction = direction,
                                language = language
                            ),
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = tpColors.textPrimary,
                                lineHeight = 15.sp
                            ),
                            modifier = Modifier.padding(9.dp)
                        )
                    }
                }
                errorMsg?.let { err ->
                    Text(err, color = AppleRed, style = MaterialTheme.typography.labelSmall)
                }
            }
        },
        confirmButton = {
            LiquidGlassButton(
                onClick = {
                    val ep = entryPriceInput.replace(",", ".").toDoubleOrNull()
                    if (symbolInput.isBlank() || ep == null || ep <= 0.0) {
                        errorMsg = if (isId) "Ticker & harga entry harus valid." else "Ticker and entry price must be valid."
                        return@LiquidGlassButton
                    }
                    if (entryReason.trim().isEmpty()) {
                        errorMsg = if (isId) "Isi alasan entry atau klik 'Isi Otomatis'." else "Fill in entry rationale or tap Auto-Fill."
                        return@LiquidGlassButton
                    }
                    val resolved = SymbolResolver.resolveAssetSymbol(symbolInput.trim())
                    val exitP = exitPriceInput.replace(",", ".").toDoubleOrNull()?.takeIf { it > 0.0 }
                    val qty = qtyInput.replace(",", ".").toDoubleOrNull()?.takeIf { it > 0.0 } ?: 1.0
                    onConfirm(
                        resolved,
                        direction,
                        ep,
                        exitP,
                        qty,
                        entryReason.trim(),
                        exitReason.trim().takeIf { it.isNotEmpty() },
                        selectedPsych,
                        effectiveAppSignal,
                        effectiveAppScore
                    )
                },
                accentColor = AppleSystemBlue,
                modifier = Modifier.testTag("journal_submit_button")
            ) {
                Text(
                    text = if (isId) "Simpan" else "Save",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    softWrap = false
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CloseJournalTradeDialog(
    entry: TradingJournalEntry,
    suggestedExitPrice: Double?,
    language: AppLanguage,
    onDismiss: () -> Unit,
    onConfirm: (exitPrice: Double, exitReason: String, psychologyTag: TradePsychologyTag) -> Unit
) {
    val isId = language == AppLanguage.ID
    var exitPriceInput by remember {
        mutableStateOf(suggestedExitPrice?.takeIf { it > 0.0 }?.toString() ?: entry.entryPrice.toString())
    }
    var exitReason by remember { mutableStateOf("") }
    var selectedPsych by remember { mutableStateOf(TradePsychologyTag.fromRaw(entry.psychologyTag)) }

    val previewExit = exitPriceInput.replace(",", ".").toDoubleOrNull()
    val previewPnlPct = if (previewExit != null && previewExit > 0.0) {
        TradingJournalAnalyticsEngine.computePnlPercent(entry.direction, entry.entryPrice, previewExit)
    } else null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isId) "Tutup Trade ${entry.symbol}" else "Close ${entry.symbol} Trade", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (previewPnlPct != null) {
                    val pnlColor = if (previewPnlPct >= 0.0) AppleGreen else AppleRed
                    Text(
                        text = (if (isId) "Estimasi P&L: " else "Est. P&L: ") + "${fmtSigned1(previewPnlPct)}%",
                        style = TabularMonoTextStyle.copy(
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = pnlColor
                        )
                    )
                }
                OutlinedTextField(
                    value = exitPriceInput,
                    onValueChange = { exitPriceInput = it },
                    label = { Text(if (isId) "Harga Exit" else "Exit Price") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = exitReason,
                    onValueChange = { exitReason = it.take(250) },
                    label = { Text(if (isId) "Catatan Exit & Evaluasi" else "Exit Reason & Lesson") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TradePsychologyTag.entries.forEach { tag ->
                        val active = selectedPsych == tag
                        Surface(
                            shape = CircleShape,
                            color = if (active) AppleSystemBlue.copy(alpha = 0.18f) else Color.Transparent,
                            border = BorderStroke(1.dp, if (active) AppleSystemBlue else Color.Gray.copy(alpha = 0.4f)),
                            modifier = Modifier.clickable { selectedPsych = tag }
                        ) {
                            Text(
                                text = if (isId) tag.labelId else tag.labelEn,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal
                                ),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            LiquidGlassButton(
                onClick = {
                    val xp = exitPriceInput.replace(",", ".").toDoubleOrNull()
                    if (xp != null && xp > 0.0) {
                        onConfirm(xp, exitReason.trim().ifBlank { "Exit executed" }, selectedPsych)
                    }
                },
                accentColor = AppleSystemBlue
            ) {
                Text(
                    text = if (isId) "Tutup Posisi" else "Close Trade",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    softWrap = false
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

private fun fmtPriceCompact(price: Double): String = when {
    price >= 1_000.0 -> String.format(Locale.US, "%.2f", price)
    price >= 1.0 -> String.format(Locale.US, "%.2f", price)
    else -> String.format(Locale.US, "%.4f", price)
}

private fun fmt1(v: Double): String = String.format(Locale.US, "%.1f", v)
private fun fmt2(v: Double): String = String.format(Locale.US, "%.2f", v)
private fun fmtSigned1(v: Double): String = "${if (v >= 0.0) "+" else ""}${fmt1(v)}"
