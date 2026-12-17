package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.MarketAssetSnapshot
import com.example.data.PortfolioHolding
import com.example.data.TradingJournalEntry
import com.example.data.WatchlistItem
import com.example.domain.AdvancedPortfolioOptimizationReport
import com.example.domain.AppExecutionLogBus
import com.example.domain.AppProcessLogEntry
import com.example.domain.GoldPortfolioSummary
import com.example.domain.PricePredictionRecord
import com.example.domain.ReportExportFormat
import com.example.domain.ReportExportOptions
import com.example.domain.ReportSnapshotBuilder
import com.example.domain.TradingJournalAnalyticsReport
import com.example.ui.theme.TabularMonoTextStyle
import com.example.ui.theme.TradePulseTheme
import com.example.util.AppLanguage
import com.example.util.DisplayCurrency
import com.example.util.ReportFileDelivery
import com.example.util.rememberTactileHaptics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private sealed interface ExportFeedbackState {
    data object Idle : ExportFeedbackState
    data class Success(val message: String) : ExportFeedbackState
    data class Error(val message: String) : ExportFeedbackState
}

@Composable
fun ReportExportSheet(
    holdings: List<PortfolioHolding>,
    watchlist: List<WatchlistItem>,
    snapshots: Map<String, MarketAssetSnapshot>,
    goldSummary: GoldPortfolioSummary,
    journalEntries: List<TradingJournalEntry>,
    journalAnalytics: TradingJournalAnalyticsReport,
    pricePredictions: List<PricePredictionRecord>,
    quantRiskReport: AdvancedPortfolioOptimizationReport?,
    currency: DisplayCurrency,
    usdToIdrRate: Double,
    language: AppLanguage,
    processLogs: List<AppProcessLogEntry> = AppExecutionLogBus.getSnapshot(),
    onDismiss: () -> Unit
) {
    val isId = language == AppLanguage.ID
    val tpColors = TradePulseTheme.colors
    val haptics = rememberTactileHaptics()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedFormat by remember { mutableStateOf(ReportExportFormat.PDF) }
    var includePortfolio by remember { mutableStateOf(true) }
    var includeTrades by remember { mutableStateOf(true) }
    var includeTechnicals by remember { mutableStateOf(true) }
    var isExporting by remember { mutableStateOf(false) }
    var feedback by remember { mutableStateOf<ExportFeedbackState>(ExportFeedbackState.Idle) }

    val options = remember(includePortfolio, includeTrades, includeTechnicals) {
        ReportExportOptions(
            includePortfolioSummary = includePortfolio,
            includeTradeHistory = includeTrades,
            includeTechnicalLogs = includeTechnicals
        )
    }

    val technicalCandidateCount = remember(holdings, watchlist, snapshots) {
        val unique = LinkedHashSet<String>().apply {
            holdings.forEach { add(it.tvSymbol) }
            watchlist.forEach { add(it.tvSymbol) }
            snapshots.keys.forEach { add(it) }
        }
        unique.count { sym -> (snapshots[sym]?.dailyCandles?.size ?: 0) >= 14 }.coerceAtMost(36)
    }

    val previewFileName = remember(selectedFormat) {
        ReportFileDelivery.buildFileName(selectedFormat)
    }

    suspend fun buildSnapshot() = withContext(Dispatchers.Default) {
        ReportSnapshotBuilder.build(
            holdings = holdings,
            watchlist = watchlist,
            snapshots = snapshots,
            goldSummary = goldSummary,
            journalEntries = journalEntries,
            journalAnalytics = journalAnalytics,
            pricePredictions = pricePredictions,
            quantRiskReport = quantRiskReport,
            processLogs = processLogs.ifEmpty { AppExecutionLogBus.getSnapshot() },
            currency = currency,
            usdToIdrRate = usdToIdrRate,
            language = language
        )
    }

    fun handleSaveToUri(uri: android.net.Uri?, format: ReportExportFormat) {
        if (uri == null) return
        isExporting = true
        feedback = ExportFeedbackState.Idle
        scope.launch {
            val result = runCatching {
                val snap = buildSnapshot()
                withContext(Dispatchers.IO) {
                    ReportFileDelivery.writeReportToUri(
                        context = context,
                        uri = uri,
                        snapshot = snap,
                        options = options,
                        format = format
                    ).getOrThrow()
                }
            }
            isExporting = false
            result.onSuccess {
                haptics.confirm()
                feedback = ExportFeedbackState.Success(
                    if (isId) {
                        "Laporan ${format.extension.uppercase()} berhasil disimpan ke perangkat."
                    } else {
                        "${format.extension.uppercase()} report saved to your device."
                    }
                )
            }.onFailure { err ->
                feedback = ExportFeedbackState.Error(
                    err.localizedMessage ?: if (isId) "Gagal menyimpan laporan." else "Failed to save report."
                )
            }
        }
    }

    val createPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(ReportExportFormat.PDF.mimeType)
    ) { uri ->
        handleSaveToUri(uri, ReportExportFormat.PDF)
    }

    val createCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(ReportExportFormat.CSV.mimeType)
    ) { uri ->
        handleSaveToUri(uri, ReportExportFormat.CSV)
    }

    fun launchShare() {
        if (!options.hasAnySection || isExporting) return
        isExporting = true
        feedback = ExportFeedbackState.Idle
        scope.launch {
            val result = runCatching {
                val snap = buildSnapshot()
                withContext(Dispatchers.IO) {
                    ReportFileDelivery.writeReportToShareCache(
                        context = context,
                        snapshot = snap,
                        options = options,
                        format = selectedFormat
                    ).getOrThrow()
                }
            }
            isExporting = false
            result.onSuccess { file ->
                haptics.confirm()
                runCatching {
                    val shareIntent = ReportFileDelivery.createShareIntent(
                        context = context,
                        file = file,
                        format = selectedFormat,
                        isIndonesian = isId
                    )
                    context.startActivity(shareIntent)
                    feedback = ExportFeedbackState.Success(
                        if (isId) "Laporan siap dibagikan (${file.name})." else "Report ready to share (${file.name})."
                    )
                }.onFailure { err ->
                    feedback = ExportFeedbackState.Error(
                        err.localizedMessage ?: if (isId) "Tidak ada aplikasi untuk membagikan berkas." else "No app available to share this file."
                    )
                }
            }.onFailure { err ->
                feedback = ExportFeedbackState.Error(
                    err.localizedMessage ?: if (isId) "Gagal membuat berkas laporan." else "Failed to generate report file."
                )
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnClickOutside = false,
            dismissOnBackPress = true
        )
    ) {
        BackHandler(onBack = onDismiss)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = if (tpColors.isDark) 0.62f else 0.36f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { if (!isExporting) onDismiss() }
                )
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 18.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = if (tpColors.isDark) Color(0xFF141519) else Color.White,
                border = BorderStroke(
                    0.75.dp,
                    if (tpColors.isDark) Color.White.copy(alpha = 0.14f) else Color(0xFFE3E7EF)
                ),
                shadowElevation = 18.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .testTag("report_export_sheet")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(tpColors.blueSoft),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Description,
                                    contentDescription = null,
                                    tint = tpColors.blueAccent,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = if (isId) "Ekspor Laporan" else "Export Report",
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = tpColors.textPrimary
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (isId) {
                                        "Portofolio, riwayat trade & indikator (${currency.code})"
                                    } else {
                                        "Portfolio, trade history & indicators (${currency.code})"
                                    },
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = tpColors.textMuted
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        IconButton(
                            onClick = onDismiss,
                            enabled = !isExporting,
                            modifier = Modifier.testTag("report_export_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = if (isId) "Tutup dialog ekspor" else "Close export dialog",
                                tint = tpColors.textSecondary
                            )
                        }
                    }

                    // Format Picker
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = if (isId) "FORMAT BERKAS" else "FILE FORMAT",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.6.sp,
                                color = tpColors.textMuted
                            )
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            FormatChoiceCard(
                                title = if (isId) ReportExportFormat.PDF.labelId else ReportExportFormat.PDF.labelEn,
                                subtitle = if (isId) "Dokumen A4 rapi" else "Formatted A4 report",
                                icon = Icons.Rounded.PictureAsPdf,
                                selected = selectedFormat == ReportExportFormat.PDF,
                                onClick = {
                                    haptics.selectionTick()
                                    selectedFormat = ReportExportFormat.PDF
                                    feedback = ExportFeedbackState.Idle
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("report_format_pdf")
                            )
                            FormatChoiceCard(
                                title = if (isId) ReportExportFormat.CSV.labelId else ReportExportFormat.CSV.labelEn,
                                subtitle = if (isId) "Excel & Sheets" else "Excel & Sheets",
                                icon = Icons.Rounded.TableChart,
                                selected = selectedFormat == ReportExportFormat.CSV,
                                onClick = {
                                    haptics.selectionTick()
                                    selectedFormat = ReportExportFormat.CSV
                                    feedback = ExportFeedbackState.Idle
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("report_format_csv")
                            )
                        }
                    }

                    // Sections Checklist
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = if (isId) "ISI LAPORAN" else "INCLUDED SECTIONS",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.6.sp,
                                color = tpColors.textMuted
                            )
                        )

                        ExportSectionToggleCard(
                            icon = Icons.Rounded.AccountBalanceWallet,
                            title = if (isId) "Ringkasan Portofolio" else "Portfolio Summary",
                            detail = if (isId) {
                                "${holdings.size} posisi aset • ${goldSummary.positions.size} emas • risiko VaR"
                            } else {
                                "${holdings.size} holdings • ${goldSummary.positions.size} gold • VaR risk"
                            },
                            checked = includePortfolio,
                            onToggle = {
                                haptics.selectionTick()
                                includePortfolio = !includePortfolio
                                feedback = ExportFeedbackState.Idle
                            },
                            modifier = Modifier.testTag("report_toggle_portfolio")
                        )

                        ExportSectionToggleCard(
                            icon = Icons.Rounded.History,
                            title = if (isId) "Riwayat Transaksi & Jurnal" else "Trade History & Journal",
                            detail = if (isId) {
                                "${journalEntries.size} transaksi jurnal • ${pricePredictions.size} prediksi"
                            } else {
                                "${journalEntries.size} journal trades • ${pricePredictions.size} predictions"
                            },
                            checked = includeTrades,
                            onToggle = {
                                haptics.selectionTick()
                                includeTrades = !includeTrades
                                feedback = ExportFeedbackState.Idle
                            },
                            modifier = Modifier.testTag("report_toggle_trades")
                        )

                        ExportSectionToggleCard(
                            icon = Icons.Rounded.Insights,
                            title = if (isId) "Log Indikator Teknikal" else "Technical Indicator Logs",
                            detail = if (isId) {
                                "$technicalCandidateCount aset (RSI, MACD, EMA, SL/TP) • ${processLogs.size} log"
                            } else {
                                "$technicalCandidateCount assets (RSI, MACD, EMA, SL/TP) • ${processLogs.size} logs"
                            },
                            checked = includeTechnicals,
                            onToggle = {
                                haptics.selectionTick()
                                includeTechnicals = !includeTechnicals
                                feedback = ExportFeedbackState.Idle
                            },
                            modifier = Modifier.testTag("report_toggle_technicals")
                        )
                    }

                    // Filename Preview Well
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (tpColors.isDark) Color(0xFF1D1F25) else Color(0xFFF3F5F9))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (isId) "Nama Berkas" else "File Name",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = tpColors.textMuted,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = previewFileName,
                            style = TabularMonoTextStyle.copy(
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = tpColors.textPrimary
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Inline Status Feedback Banner
                    AnimatedVisibility(visible = feedback !is ExportFeedbackState.Idle || !options.hasAnySection) {
                        val (bannerBg, bannerTint, bannerIcon, bannerMsg) = when (val f = feedback) {
                            is ExportFeedbackState.Success -> Quad(
                                tpColors.greenSoft,
                                tpColors.greenAccent,
                                Icons.Rounded.CheckCircle,
                                f.message
                            )
                            is ExportFeedbackState.Error -> Quad(
                                tpColors.redSoft,
                                tpColors.redAccent,
                                Icons.Rounded.ErrorOutline,
                                f.message
                            )
                            ExportFeedbackState.Idle -> Quad(
                                tpColors.amberSoft,
                                tpColors.amberAccent,
                                Icons.Rounded.ErrorOutline,
                                if (isId) "Pilih minimal satu bagian untuk diekspor." else "Select at least one section to export."
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(bannerBg)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = bannerIcon,
                                contentDescription = null,
                                tint = bannerTint,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = bannerMsg,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = tpColors.textPrimary,
                                    fontWeight = FontWeight.Medium
                                ),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // Action Buttons (Save via SAF + Share via FileProvider)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { launchShare() },
                            enabled = options.hasAnySection && !isExporting,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, tpColors.blueAccent.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("report_export_share_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = null,
                                tint = tpColors.blueAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (isId) "Bagikan" else "Share",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = tpColors.blueAccent
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Button(
                            onClick = {
                                if (!options.hasAnySection || isExporting) return@Button
                                haptics.selectionTick()
                                val fileName = ReportFileDelivery.buildFileName(selectedFormat)
                                when (selectedFormat) {
                                    ReportExportFormat.PDF -> createPdfLauncher.launch(fileName)
                                    ReportExportFormat.CSV -> createCsvLauncher.launch(fileName)
                                }
                            },
                            enabled = options.hasAnySection && !isExporting,
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = tpColors.blueAccent,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .weight(1.25f)
                                .heightIn(min = 48.dp)
                                .testTag("report_export_save_button")
                        ) {
                            if (isExporting) {
                                IosActivityIndicator(
                                    color = Color.White,
                                    size = 16.dp
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = if (isId) "Membuat..." else "Exporting...",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    maxLines = 1
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Download,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (isId) "Simpan ${selectedFormat.extension.uppercase()}" else "Save ${selectedFormat.extension.uppercase()}",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

@Composable
private fun FormatChoiceCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tpColors = TradePulseTheme.colors
    val shape = RoundedCornerShape(18.dp)
    val bgColor = when {
        selected -> tpColors.blueSoft
        tpColors.isDark -> Color(0xFF1D1F25)
        else -> Color(0xFFF5F7FB)
    }
    val borderColor = when {
        selected -> tpColors.blueAccent
        tpColors.isDark -> Color.White.copy(alpha = 0.10f)
        else -> Color(0xFFE3E7EF)
    }

    Column(
        modifier = modifier
            .heightIn(min = 76.dp)
            .clip(shape)
            .background(bgColor)
            .border(if (selected) 1.5.dp else 0.75.dp, borderColor, shape)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) tpColors.blueAccent else tpColors.textSecondary,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.Bold,
                    color = if (selected) tpColors.blueOnSoft else tpColors.textPrimary
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall.copy(
                color = tpColors.textMuted,
                fontSize = 11.5.sp
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ExportSectionToggleCard(
    icon: ImageVector,
    title: String,
    detail: String,
    checked: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tpColors = TradePulseTheme.colors
    val shape = RoundedCornerShape(18.dp)
    val bgColor = when {
        checked && tpColors.isDark -> Color(0xFF1A2230)
        checked -> Color(0xFFF3F8FF)
        tpColors.isDark -> Color(0xFF1B1D22)
        else -> Color(0xFFF7F8FA)
    }
    val borderColor = when {
        checked -> tpColors.blueAccent.copy(alpha = 0.45f)
        tpColors.isDark -> Color.White.copy(alpha = 0.08f)
        else -> Color(0xFFE5E8F0)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .clip(shape)
            .background(bgColor)
            .border(1.dp, borderColor, shape)
            .clickable(role = Role.Checkbox, onClick = onToggle)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(if (checked) tpColors.blueSoft else tpColors.subtleSurface),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (checked) tpColors.blueAccent else tpColors.textMuted,
                modifier = Modifier.size(19.dp)
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.Bold,
                    color = tpColors.textPrimary
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall.copy(
                    color = tpColors.textMuted,
                    fontSize = 11.5.sp
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Icon(
            imageVector = if (checked) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (checked) tpColors.blueAccent else tpColors.textMuted.copy(alpha = 0.6f),
            modifier = Modifier.size(22.dp)
        )
    }
}
