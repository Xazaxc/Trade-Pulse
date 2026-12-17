package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.domain.ReportExportFormat
import com.example.domain.ReportExportOptions
import com.example.domain.TradePulseExportSnapshot
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

/**
 * Native zero-dependency Android PdfDocument exporter that produces multi-page,
 * executive Apple-styled A4 financial reports for Portfolio Summaries,
 * Trade History, and Technical Indicator Logs.
 */
object ReportPdfExporter {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN_X = 34f
    private const val TOP_MARGIN = 36f
    private const val FOOTER_RESERVED = 36f
    private const val CONTENT_WIDTH = PAGE_WIDTH - (MARGIN_X * 2f)

    // Apple HIG Executive Print Palette
    private val COLOR_PRIMARY_BLUE = Color.rgb(0, 122, 255)
    private val COLOR_HEADER_DARK = Color.rgb(18, 28, 45)
    private val COLOR_INK_PRIMARY = Color.rgb(20, 24, 31)
    private val COLOR_INK_SECONDARY = Color.rgb(92, 102, 118)
    private val COLOR_GREEN = Color.rgb(28, 156, 68)
    private val COLOR_GREEN_BG = Color.rgb(233, 248, 238)
    private val COLOR_RED = Color.rgb(218, 44, 36)
    private val COLOR_RED_BG = Color.rgb(253, 236, 235)
    private val COLOR_AMBER = Color.rgb(198, 128, 10)
    private val COLOR_AMBER_BG = Color.rgb(254, 246, 227)
    private val COLOR_SURFACE_TINT = Color.rgb(245, 247, 251)
    private val COLOR_ZEBRA = Color.rgb(249, 250, 252)
    private val COLOR_BORDER = Color.rgb(224, 229, 237)
    private val COLOR_TABLE_HEADER = Color.rgb(237, 242, 250)

    private data class ColumnSpec(
        val title: String,
        val weight: Float,
        val align: Paint.Align = Paint.Align.LEFT
    )

    fun generatePdfBytes(
        snapshot: TradePulseExportSnapshot,
        options: ReportExportOptions = ReportExportOptions()
    ): ByteArray {
        val baos = ByteArrayOutputStream(24_576)
        writePdf(snapshot, options, baos)
        return baos.toByteArray()
    }

    fun writePdf(
        snapshot: TradePulseExportSnapshot,
        options: ReportExportOptions,
        outputStream: OutputStream
    ) {
        val nativeResult = runCatching {
            val pdfDocument = PdfDocument()
            val writer = PdfPageWriter(pdfDocument, snapshot)
            try {
                writer.renderReport(options)
                writer.finishCurrentPage()
                pdfDocument.writeTo(outputStream)
                outputStream.flush()
            } finally {
                runCatching { pdfDocument.close() }
            }
        }
        if (nativeResult.isFailure) {
            val err = nativeResult.exceptionOrNull()
            val isNativePdfUnavailable = err is IllegalStateException || err is UnsatisfiedLinkError
            if (isNativePdfUnavailable) {
                PureKotlinPdf14Writer.writePdf(snapshot, options, outputStream)
            } else if (err != null) {
                throw err
            }
        }
    }

    /**
     * Standards-compliant pure-Kotlin PDF 1.4 fallback writer used automatically when
     * native Android Skia PdfDocument is unavailable (e.g., Robolectric JVM unit tests
     * or restricted headless runtimes). Produces valid multi-page A4 PDF documents.
     */
    private object PureKotlinPdf14Writer {
        private const val LINES_PER_PAGE = 48

        fun writePdf(
            snapshot: TradePulseExportSnapshot,
            options: ReportExportOptions,
            outputStream: OutputStream
        ) {
            val lines = buildReportLines(snapshot, options)
            val pages = lines.chunked(LINES_PER_PAGE).ifEmpty { listOf(listOf("TradePulse Report")) }

            val objects = ArrayList<String>()
            // 1: Catalog, 2: Pages, 3: Font (Helvetica), 4: FontBold (Helvetica-Bold)
            objects.add("<< /Type /Catalog /Pages 2 0 R >>")
            val pageObjIds = pages.indices.map { 5 + it * 2 }
            val kidsRef = pageObjIds.joinToString(" ") { "$it 0 R" }
            objects.add("<< /Type /Pages /Kids [$kidsRef] /Count ${pages.size} >>")
            objects.add("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>")
            objects.add("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold >>")

            pages.forEachIndexed { pageIdx, pageLines ->
                val pageId = 5 + pageIdx * 2
                val contentId = pageId + 1
                val stream = buildString {
                    append("BT\n")
                    var y = 804f
                    pageLines.forEachIndexed { lineIdx, line ->
                        val isTitle = pageIdx == 0 && lineIdx == 0
                        val isSection = line.startsWith("===")
                        val font = if (isTitle || isSection) "/F2" else "/F1"
                        val size = when {
                            isTitle -> 14
                            isSection -> 10
                            else -> 8
                        }
                        append("$font $size Tf\n")
                        append("1 0 0 1 36 ${y.toInt()} Tm\n")
                        append("(${escapePdfText(line.take(105))}) Tj\n")
                        y -= if (isTitle) 22f else 15f
                    }
                    append("/F1 7 Tf\n1 0 0 1 36 22 Tm\n(TradePulse Report - Page ${pageIdx + 1} of ${pages.size}) Tj\n")
                    append("ET\n")
                }
                val streamBytes = stream.toByteArray(Charsets.ISO_8859_1)
                objects.add(
                    "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 $PAGE_WIDTH $PAGE_HEIGHT] " +
                        "/Resources << /Font << /F1 3 0 R /F2 4 0 R >> >> /Contents $contentId 0 R >>"
                )
                objects.add("<< /Length ${streamBytes.size} >>\nstream\n$stream\nendstream")
            }

            val baos = ByteArrayOutputStream(8_192)
            fun writeAscii(s: String) = baos.write(s.toByteArray(Charsets.ISO_8859_1))

            writeAscii("%PDF-1.4\n")
            val offsets = IntArray(objects.size + 1)
            objects.forEachIndexed { idx, body ->
                val objNum = idx + 1
                offsets[objNum] = baos.size()
                writeAscii("$objNum 0 obj\n$body\nendobj\n")
            }
            val xrefOffset = baos.size()
            writeAscii("xref\n0 ${objects.size + 1}\n")
            writeAscii("0000000000 65535 f \n")
            for (i in 1..objects.size) {
                writeAscii(String.format(Locale.US, "%010d 00000 n \n", offsets[i]))
            }
            writeAscii("trailer\n<< /Size ${objects.size + 1} /Root 1 0 R >>\nstartxref\n$xrefOffset\n%%EOF\n")

            outputStream.write(baos.toByteArray())
            outputStream.flush()
        }

        private fun buildReportLines(
            snapshot: TradePulseExportSnapshot,
            options: ReportExportOptions
        ): List<String> {
            val isId = snapshot.language == AppLanguage.ID
            val cur = snapshot.currency.code
            val out = ArrayList<String>(128)
            out.add(if (isId) "Laporan Eksekutif TradePulse ($cur)" else "TradePulse Executive Report ($cur)")
            out.add("USD/IDR: ${String.format(Locale.US, "%.0f", snapshot.usdToIdrRate)}")
            out.add("")

            if (options.includePortfolioSummary) {
                val ps = snapshot.portfolioSummary
                out.add(if (isId) "=== 1. RINGKASAN PORTOFOLIO ===" else "=== 1. PORTFOLIO SUMMARY ===")
                out.add("Total Wealth: ${String.format(Locale.US, "%.2f", ps.totalWealthDisplay)} $cur | Cost: ${String.format(Locale.US, "%.2f", ps.totalCostBasisDisplay)} $cur | P&L: ${String.format(Locale.US, "%.2f", ps.totalUnrealizedPnlPct)}%")
                ps.holdings.forEach { h ->
                    out.add("${h.symbol} | ${h.category} | Qty ${h.quantity} | Val ${String.format(Locale.US, "%.2f", h.marketValueDisplay)} | P&L ${String.format(Locale.US, "%.2f", h.unrealizedPnlPct)}%")
                }
                ps.goldHoldings.forEach { g ->
                    out.add("GOLD: ${g.label} (${g.providerLabel}) | ${g.grams} g | Val ${String.format(Locale.US, "%.2f", g.marketValueDisplay)}")
                }
                out.add("")
            }
            if (options.includeTradeHistory) {
                val th = snapshot.tradeHistory
                out.add(if (isId) "=== 2. RIWAYAT TRANSAKSI ===" else "=== 2. TRADE HISTORY ===")
                out.add("Total: ${th.totalTrades} | WinRate: ${String.format(Locale.US, "%.1f", th.winRatePct)}% | ProfitFactor: ${String.format(Locale.US, "%.2f", th.profitFactor)}")
                th.trades.forEach { t ->
                    out.add("${t.symbol} | ${t.direction} | ${t.status} | Entry ${t.entryPrice} | P&L ${String.format(Locale.US, "%.2f", t.pnlPct)}% | ${t.psychologyTag}")
                }
                out.add("")
            }
            if (options.includeTechnicalLogs) {
                out.add(if (isId) "=== 3. LOG INDIKATOR TEKNIKAL ===" else "=== 3. TECHNICAL INDICATOR LOGS ===")
                snapshot.technicalIndicators.forEach { ti ->
                    out.add("${ti.symbol} | ${ti.decisionLabel} (${ti.totalScore}) | RSI ${String.format(Locale.US, "%.1f", ti.rsi14)} | ADX ${String.format(Locale.US, "%.1f", ti.adx14)} | R:R ${String.format(Locale.US, "%.1f", ti.riskRewardRatio)}x")
                }
                snapshot.processLogs.forEach { log ->
                    out.add("[${log.severity}] ${log.algorithmName}: ${log.message}")
                }
            }
            return out
        }

        private fun escapePdfText(raw: String): String {
            val sb = StringBuilder(raw.length)
            raw.forEach { ch ->
                val safe = if (ch.code in 32..126) ch else ' '
                when (safe) {
                    '\\' -> sb.append("\\\\")
                    '(' -> sb.append("\\(")
                    ')' -> sb.append("\\)")
                    else -> sb.append(safe)
                }
            }
            return sb.toString()
        }
    }

    private class PdfPageWriter(
        private val document: PdfDocument,
        private val snapshot: TradePulseExportSnapshot
    ) {
        private val isId = snapshot.language == AppLanguage.ID
        private val dateFormat = SimpleDateFormat("dd MMM yyyy, HH:mm", if (isId) Locale.forLanguageTag("id-ID") else Locale.US)
        private val shortDateFormat = SimpleDateFormat("dd/MM/yy HH:mm", Locale.US)
        private val generatedLabel = dateFormat.format(Date(snapshot.generatedAtMillis))

        private var pageNumber = 0
        private var currentPage: PdfDocument.Page? = null
        private var canvas: Canvas? = null
        private var cursorY = TOP_MARGIN

        // Reusable Paint instances
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 0.75f
            color = COLOR_BORDER
        }
        private val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 18f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        private val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(209, 226, 252)
            textSize = 9.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        private val sectionTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_INK_PRIMARY
            textSize = 12.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        private val sectionMetaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_INK_SECONDARY
            textSize = 8.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        private val kpiLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_INK_SECONDARY
            textSize = 8f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        private val kpiValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_INK_PRIMARY
            textSize = 12.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        private val tableHeaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_INK_PRIMARY
            textSize = 8f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        private val cellPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_INK_PRIMARY
            textSize = 8f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        private val cellBoldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_INK_PRIMARY
            textSize = 8f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        private val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_INK_SECONDARY
            textSize = 7.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }

        private fun startNewPage(isCoverPage: Boolean = false) {
            finishCurrentPage()
            pageNumber += 1
            val info = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
            val page = document.startPage(info)
            currentPage = page
            val c = page.canvas
            canvas = c
            c.drawColor(Color.WHITE)

            if (isCoverPage) {
                drawHeroBanner(c)
            } else {
                // Clean running header on continuation pages
                fillPaint.color = COLOR_PRIMARY_BLUE
                c.drawRect(MARGIN_X, 24f, MARGIN_X + 26f, 27f, fillPaint)
                sectionMetaPaint.textAlign = Paint.Align.LEFT
                c.drawText(
                    if (isId) "TradePulse • Laporan Keuangan & Teknikal" else "TradePulse • Financial & Technical Report",
                    MARGIN_X + 34f,
                    28f,
                    sectionMetaPaint
                )
                sectionMetaPaint.textAlign = Paint.Align.RIGHT
                c.drawText(generatedLabel, PAGE_WIDTH - MARGIN_X, 28f, sectionMetaPaint)
                sectionMetaPaint.textAlign = Paint.Align.LEFT
                c.drawLine(MARGIN_X, 36f, PAGE_WIDTH - MARGIN_X, 36f, strokePaint)
                cursorY = 50f
            }
        }

        fun finishCurrentPage() {
            val page = currentPage ?: return
            val c = page.canvas
            val footerY = PAGE_HEIGHT - 18f
            c.drawLine(MARGIN_X, footerY - 12f, PAGE_WIDTH - MARGIN_X, footerY - 12f, strokePaint)
            footerPaint.textAlign = Paint.Align.LEFT
            c.drawText(
                if (isId) "Dibuat otomatis oleh TradePulse • Hanya untuk analisis pribadi" else "Generated by TradePulse • For personal portfolio review",
                MARGIN_X,
                footerY,
                footerPaint
            )
            footerPaint.textAlign = Paint.Align.RIGHT
            c.drawText(
                if (isId) "Halaman $pageNumber" else "Page $pageNumber",
                PAGE_WIDTH - MARGIN_X,
                footerY,
                footerPaint
            )
            footerPaint.textAlign = Paint.Align.LEFT
            document.finishPage(page)
            currentPage = null
            canvas = null
        }

        private fun ensureSpace(requiredHeight: Float): Boolean {
            val maxY = PAGE_HEIGHT - FOOTER_RESERVED
            if (cursorY + requiredHeight > maxY) {
                startNewPage(isCoverPage = false)
                return true
            }
            return false
        }

        private fun drawHeroBanner(c: Canvas) {
            val bannerRect = RectF(MARGIN_X, TOP_MARGIN, PAGE_WIDTH - MARGIN_X, TOP_MARGIN + 74f)
            fillPaint.color = COLOR_HEADER_DARK
            c.drawRoundRect(bannerRect, 14f, 14f, fillPaint)

            // Subtle Apple Blue accent pill on top-left inside banner
            fillPaint.color = COLOR_PRIMARY_BLUE
            c.drawRoundRect(RectF(MARGIN_X + 16f, TOP_MARGIN + 15f, MARGIN_X + 22f, TOP_MARGIN + 59f), 3f, 3f, fillPaint)

            c.drawText(
                if (isId) "Laporan Eksekutif TradePulse" else "TradePulse Executive Report",
                MARGIN_X + 32f,
                TOP_MARGIN + 36f,
                titlePaint
            )
            val metaLine = if (isId) {
                "Dibuat: $generatedLabel  •  Mata Uang: ${snapshot.currency.code}  •  USD/IDR: ${formatPlain(snapshot.usdToIdrRate, 0)}"
            } else {
                "Generated: $generatedLabel  •  Currency: ${snapshot.currency.code}  •  USD/IDR: ${formatPlain(snapshot.usdToIdrRate, 0)}"
            }
            c.drawText(metaLine, MARGIN_X + 32f, TOP_MARGIN + 55f, subtitlePaint)
            cursorY = bannerRect.bottom + 18f
        }

        fun renderReport(options: ReportExportOptions) {
            startNewPage(isCoverPage = true)
            if (options.includePortfolioSummary) {
                renderPortfolioSection()
            }
            if (options.includeTradeHistory) {
                renderTradeHistorySection()
            }
            if (options.includeTechnicalLogs) {
                renderTechnicalIndicatorSection()
            }
        }

        private fun drawSectionHeader(title: String, subtitle: String? = null) {
            ensureSpace(34f)
            val c = canvas ?: return
            fillPaint.color = COLOR_PRIMARY_BLUE
            c.drawRoundRect(RectF(MARGIN_X, cursorY + 1f, MARGIN_X + 4f, cursorY + 15f), 2f, 2f, fillPaint)
            c.drawText(title, MARGIN_X + 11f, cursorY + 12.5f, sectionTitlePaint)
            if (!subtitle.isNullOrBlank()) {
                sectionMetaPaint.textAlign = Paint.Align.RIGHT
                c.drawText(truncateText(subtitle, sectionMetaPaint, 230f), PAGE_WIDTH - MARGIN_X, cursorY + 12f, sectionMetaPaint)
                sectionMetaPaint.textAlign = Paint.Align.LEFT
            }
            cursorY += 22f
        }

        private fun drawKpiBentoRow(items: List<Triple<String, String, Int>>) {
            if (items.isEmpty()) return
            ensureSpace(58f)
            val c = canvas ?: return
            val gap = 8f
            val cardW = (CONTENT_WIDTH - gap * (items.size - 1)) / items.size
            val cardH = 48f

            items.forEachIndexed { idx, (label, value, valueColor) ->
                val left = MARGIN_X + idx * (cardW + gap)
                val rect = RectF(left, cursorY, left + cardW, cursorY + cardH)
                fillPaint.color = COLOR_SURFACE_TINT
                c.drawRoundRect(rect, 10f, 10f, fillPaint)
                c.drawRoundRect(rect, 10f, 10f, strokePaint)

                c.drawText(truncateText(label, kpiLabelPaint, cardW - 18f), left + 10f, cursorY + 17f, kpiLabelPaint)
                kpiValuePaint.color = valueColor
                c.drawText(truncateText(value, kpiValuePaint, cardW - 18f), left + 10f, cursorY + 36f, kpiValuePaint)
            }
            kpiValuePaint.color = COLOR_INK_PRIMARY
            cursorY += cardH + 14f
        }

        private fun renderPortfolioSection() {
            val ps = snapshot.portfolioSummary
            val pnlColor = if (ps.totalUnrealizedPnlDisplay >= 0.0) COLOR_GREEN else COLOR_RED
            val pnlSign = if (ps.totalUnrealizedPnlDisplay >= 0.0) "+" else ""

            drawSectionHeader(
                title = if (isId) "1. Ringkasan Portofolio" else "1. Portfolio Summary",
                subtitle = if (isId) "${ps.holdings.size} aset • ${ps.goldHoldings.size} emas" else "${ps.holdings.size} holdings • ${ps.goldHoldings.size} gold"
            )

            drawKpiBentoRow(
                listOf(
                    Triple(
                        if (isId) "TOTAL KEKAYAAN" else "TOTAL WEALTH",
                        formatCurrency(ps.totalWealthDisplay),
                        COLOR_INK_PRIMARY
                    ),
                    Triple(
                        if (isId) "TOTAL MODAL" else "COST BASIS",
                        formatCurrency(ps.totalCostBasisDisplay),
                        COLOR_INK_PRIMARY
                    ),
                    Triple(
                        "UNREALIZED P&L",
                        "$pnlSign${formatCurrency(ps.totalUnrealizedPnlDisplay)} ($pnlSign${formatPlain(ps.totalUnrealizedPnlPct, 2)}%)",
                        pnlColor
                    )
                )
            )

            // Secondary Quant / Gold strip if present
            val secondaryKpis = buildList {
                if (ps.totalGoldGrams > 0.0) {
                    add(
                        Triple(
                            if (isId) "EMAS (${formatPlain(ps.totalGoldGrams, 2)} gr)" else "GOLD (${formatPlain(ps.totalGoldGrams, 2)} g)",
                            formatCurrency(ps.goldMarketValueDisplay),
                            COLOR_AMBER
                        )
                    )
                }
                ps.quantRisk?.let { q ->
                    add(
                        Triple(
                            if (isId) "VOLATILITAS / THN" else "ANNUAL VOL",
                            "${formatPlain(q.annualizedVolPct, 1)}%",
                            COLOR_INK_PRIMARY
                        )
                    )
                    add(
                        Triple(
                            "VaR 95% (${q.horizonDays}D)",
                            "-${formatPlain(abs(q.var95Pct), 2)}%",
                            COLOR_RED
                        )
                    )
                    add(
                        Triple(
                            if (isId) "DIVERSIFIKASI" else "DIVERSIFICATION",
                            "${q.diversificationScore}/100",
                            if (q.diversificationScore >= 65) COLOR_GREEN else COLOR_AMBER
                        )
                    )
                }
            }
            if (secondaryKpis.isNotEmpty()) {
                drawKpiBentoRow(secondaryKpis)
            }

            // Holdings Table
            val holdingCols = listOf(
                ColumnSpec(if (isId) "Aset" else "Asset", 1.55f, Paint.Align.LEFT),
                ColumnSpec(if (isId) "Kategori" else "Category", 0.95f, Paint.Align.LEFT),
                ColumnSpec(if (isId) "Qty" else "Qty", 0.70f, Paint.Align.RIGHT),
                ColumnSpec(if (isId) "Rata2" else "Avg Cost", 1.05f, Paint.Align.RIGHT),
                ColumnSpec(if (isId) "Harga" else "Price", 1.05f, Paint.Align.RIGHT),
                ColumnSpec(if (isId) "Nilai" else "Value", 1.25f, Paint.Align.RIGHT),
                ColumnSpec("P&L %", 0.85f, Paint.Align.RIGHT),
                ColumnSpec(if (isId) "Bobot" else "Wt%", 0.65f, Paint.Align.RIGHT)
            )
            if (ps.holdings.isEmpty()) {
                drawEmptyNote(if (isId) "Belum ada posisi saham, kripto, atau komoditas yang dicatat." else "No equity, crypto, or commodity holdings recorded.")
            } else {
                drawTable(
                    columns = holdingCols,
                    rows = ps.holdings.map { h ->
                        val sign = if (h.unrealizedPnlPct >= 0.0) "+" else ""
                        listOf(
                            "${h.symbol} (${h.displayName})",
                            h.category,
                            formatQty(h.quantity),
                            formatCurrencyCompact(h.avgPriceDisplay),
                            formatCurrencyCompact(h.currentPriceDisplay),
                            formatCurrencyCompact(h.marketValueDisplay),
                            "$sign${formatPlain(h.unrealizedPnlPct, 2)}%",
                            "${formatPlain(h.allocationWeightPct, 1)}%"
                        )
                    },
                    highlightColumnIndex = 6
                )
            }

            // Gold Holdings Table
            if (ps.goldHoldings.isNotEmpty()) {
                cursorY += 4f
                drawSubheading(if (isId) "Portofolio Emas Digital & Fisik" else "Digital & Physical Gold Holdings")
                val goldCols = listOf(
                    ColumnSpec(if (isId) "Label" else "Label", 1.6f, Paint.Align.LEFT),
                    ColumnSpec("Platform", 1.15f, Paint.Align.LEFT),
                    ColumnSpec("Gram", 0.7f, Paint.Align.RIGHT),
                    ColumnSpec(if (isId) "Modal" else "Cost", 1.15f, Paint.Align.RIGHT),
                    ColumnSpec(if (isId) "Nilai Pasar" else "Market Val", 1.2f, Paint.Align.RIGHT),
                    ColumnSpec("Buyback", 1.2f, Paint.Align.RIGHT),
                    ColumnSpec("P&L %", 0.8f, Paint.Align.RIGHT)
                )
                drawTable(
                    columns = goldCols,
                    rows = ps.goldHoldings.map { g ->
                        val sign = if (g.unrealizedMarketPnlPct >= 0.0) "+" else ""
                        listOf(
                            g.label,
                            g.providerLabel,
                            "${formatPlain(g.grams, 2)} g",
                            formatCurrencyCompact(g.costBasisDisplay),
                            formatCurrencyCompact(g.marketValueDisplay),
                            formatCurrencyCompact(g.buybackValueDisplay),
                            "$sign${formatPlain(g.unrealizedMarketPnlPct, 2)}%"
                        )
                    },
                    highlightColumnIndex = 6
                )
            }
            cursorY += 10f
        }

        private fun renderTradeHistorySection() {
            val th = snapshot.tradeHistory
            drawSectionHeader(
                title = if (isId) "2. Riwayat Transaksi & Jurnal" else "2. Trade History & Journal",
                subtitle = if (isId) "${th.totalTrades} transaksi • ${th.predictions.size} prediksi" else "${th.totalTrades} trades • ${th.predictions.size} predictions"
            )

            drawKpiBentoRow(
                listOf(
                    Triple(
                        if (isId) "TOTAL TRANSAKSI" else "TOTAL TRADES",
                        "${th.totalTrades} (${th.openTrades} Open)",
                        COLOR_INK_PRIMARY
                    ),
                    Triple(
                        "WIN RATE",
                        "${formatPlain(th.winRatePct, 1)}%",
                        if (th.winRatePct >= 50.0) COLOR_GREEN else COLOR_AMBER
                    ),
                    Triple(
                        "PROFIT FACTOR",
                        formatPlain(th.profitFactor, 2),
                        if (th.profitFactor >= 1.2) COLOR_GREEN else COLOR_INK_PRIMARY
                    ),
                    Triple(
                        if (isId) "DISIPLIN" else "DISCIPLINE",
                        "${th.disciplineScore}/100",
                        if (th.disciplineScore >= 65) COLOR_GREEN else COLOR_AMBER
                    )
                )
            )

            val tradeCols = listOf(
                ColumnSpec(if (isId) "Tanggal" else "Date", 1.15f, Paint.Align.LEFT),
                ColumnSpec(if (isId) "Simbol" else "Symbol", 0.80f, Paint.Align.LEFT),
                ColumnSpec(if (isId) "Arah" else "Side", 0.65f, Paint.Align.LEFT),
                ColumnSpec("Status", 0.72f, Paint.Align.LEFT),
                ColumnSpec(if (isId) "Masuk" else "Entry", 0.95f, Paint.Align.RIGHT),
                ColumnSpec(if (isId) "Keluar" else "Exit", 0.95f, Paint.Align.RIGHT),
                ColumnSpec("P&L %", 0.82f, Paint.Align.RIGHT),
                ColumnSpec(if (isId) "Psikologi / Catatan" else "Psychology / Notes", 1.75f, Paint.Align.LEFT)
            )
            if (th.trades.isEmpty()) {
                drawEmptyNote(if (isId) "Belum ada riwayat transaksi jurnal yang tersimpan." else "No trade history entries recorded yet.")
            } else {
                drawTable(
                    columns = tradeCols,
                    rows = th.trades.map { t ->
                        val sign = if (t.pnlPct >= 0.0) "+" else ""
                        val noteSummary = buildString {
                            append(t.psychologyTag)
                            if (t.entryReason.isNotBlank()) {
                                append(" • ")
                                append(t.entryReason)
                            }
                        }
                        listOf(
                            shortDateFormat.format(Date(t.timestampMillis)),
                            t.symbol,
                            t.direction,
                            t.status,
                            formatPlainPrice(t.entryPrice),
                            t.exitOrCurrentPrice?.let { formatPlainPrice(it) } ?: "-",
                            "$sign${formatPlain(t.pnlPct, 2)}%",
                            noteSummary
                        )
                    },
                    highlightColumnIndex = 6
                )
            }

            if (th.predictions.isNotEmpty()) {
                cursorY += 4f
                drawSubheading(if (isId) "Riwayat Prediksi Harga Live" else "Live Price Prediction Log")
                val predCols = listOf(
                    ColumnSpec(if (isId) "Tanggal" else "Date", 1.1f, Paint.Align.LEFT),
                    ColumnSpec(if (isId) "Simbol" else "Symbol", 0.85f, Paint.Align.LEFT),
                    ColumnSpec(if (isId) "Arah" else "Call", 0.85f, Paint.Align.LEFT),
                    ColumnSpec(if (isId) "Yakin" else "Conf", 0.65f, Paint.Align.RIGHT),
                    ColumnSpec(if (isId) "Awal" else "Start", 1.0f, Paint.Align.RIGHT),
                    ColumnSpec(if (isId) "Gerak" else "Move", 0.85f, Paint.Align.RIGHT),
                    ColumnSpec(if (isId) "Hasil" else "Result", 0.85f, Paint.Align.LEFT)
                )
                drawTable(
                    columns = predCols,
                    rows = th.predictions.map { p ->
                        val moveStr = p.actualMovePct?.let {
                            val s = if (it >= 0.0) "+" else ""
                            "$s${formatPlain(it, 2)}%"
                        } ?: "-"
                        val resStr = when (p.wasAccurate) {
                            true -> if (isId) "Akurat" else "Hit"
                            false -> if (isId) "Meleset" else "Miss"
                            null -> if (isId) "Aktif" else "Open"
                        }
                        listOf(
                            shortDateFormat.format(Date(p.timestampMillis)),
                            p.symbol,
                            p.direction,
                            "${p.confidencePct}%",
                            formatPlainPrice(p.startPrice),
                            moveStr,
                            resStr
                        )
                    },
                    highlightColumnIndex = 5
                )
            }
            cursorY += 10f
        }

        private fun renderTechnicalIndicatorSection() {
            val indicators = snapshot.technicalIndicators
            val logs = snapshot.processLogs
            drawSectionHeader(
                title = if (isId) "3. Log Indikator Teknikal & Sistem" else "3. Technical Indicator & System Logs",
                subtitle = if (isId) "${indicators.size} aset • ${logs.size} log" else "${indicators.size} assets • ${logs.size} logs"
            )

            val techCols = listOf(
                ColumnSpec(if (isId) "Simbol" else "Symbol", 0.90f, Paint.Align.LEFT),
                ColumnSpec(if (isId) "Harga" else "Price", 0.95f, Paint.Align.RIGHT),
                ColumnSpec(if (isId) "Sinyal" else "Signal", 1.05f, Paint.Align.LEFT),
                ColumnSpec(if (isId) "Skor" else "Score", 0.58f, Paint.Align.RIGHT),
                ColumnSpec("RSI14", 0.65f, Paint.Align.RIGHT),
                ColumnSpec("MACD", 0.72f, Paint.Align.RIGHT),
                ColumnSpec("ADX14", 0.65f, Paint.Align.RIGHT),
                ColumnSpec("EMA20/50", 1.15f, Paint.Align.RIGHT),
                ColumnSpec("SL / TP1", 1.25f, Paint.Align.RIGHT),
                ColumnSpec("R:R", 0.52f, Paint.Align.RIGHT)
            )
            if (indicators.isEmpty()) {
                drawEmptyNote(if (isId) "Belum ada data candle historis yang termuat untuk perhitungan indikator." else "No historical candle data loaded for technical indicators.")
            } else {
                drawTable(
                    columns = techCols,
                    rows = indicators.map { ti ->
                        listOf(
                            ti.symbol,
                            formatPlainPrice(ti.lastPrice),
                            ti.decisionLabel,
                            "${ti.totalScore}",
                            formatPlain(ti.rsi14, 1),
                            formatPlain(ti.macdHistogram, 3),
                            formatPlain(ti.adx14, 1),
                            "${formatPlainPrice(ti.ema20)}/${formatPlainPrice(ti.ema50)}",
                            "${formatPlainPrice(ti.stopLoss)}/${formatPlainPrice(ti.tp1)}",
                            "${formatPlain(ti.riskRewardRatio, 1)}x"
                        )
                    },
                    signalColumnIndex = 2
                )
            }

            if (logs.isNotEmpty()) {
                cursorY += 4f
                drawSubheading(if (isId) "Log Eksekusi Mesin & Audit Indikator" else "Engine Execution & Indicator Audit Logs")
                val logCols = listOf(
                    ColumnSpec(if (isId) "Waktu" else "Time", 1.05f, Paint.Align.LEFT),
                    ColumnSpec(if (isId) "Kategori" else "Category", 0.85f, Paint.Align.LEFT),
                    ColumnSpec("Lvl", 0.50f, Paint.Align.LEFT),
                    ColumnSpec(if (isId) "Algoritma" else "Algorithm", 1.25f, Paint.Align.LEFT),
                    ColumnSpec(if (isId) "Detail Log" else "Message", 2.90f, Paint.Align.LEFT)
                )
                drawTable(
                    columns = logCols,
                    rows = logs.take(30).map { l ->
                        listOf(
                            shortDateFormat.format(Date(l.timestampMillis)),
                            l.category,
                            l.severity,
                            l.algorithmName,
                            l.message
                        )
                    }
                )
            }
        }

        private fun drawSubheading(text: String) {
            ensureSpace(22f)
            val c = canvas ?: return
            cellBoldPaint.textSize = 9.5f
            cellBoldPaint.color = COLOR_INK_PRIMARY
            c.drawText(text, MARGIN_X, cursorY + 11f, cellBoldPaint)
            cellBoldPaint.textSize = 8f
            cursorY += 17f
        }

        private fun drawEmptyNote(message: String) {
            ensureSpace(26f)
            val c = canvas ?: return
            val rect = RectF(MARGIN_X, cursorY, PAGE_WIDTH - MARGIN_X, cursorY + 22f)
            fillPaint.color = COLOR_SURFACE_TINT
            c.drawRoundRect(rect, 6f, 6f, fillPaint)
            sectionMetaPaint.textAlign = Paint.Align.LEFT
            c.drawText(message, MARGIN_X + 10f, cursorY + 14f, sectionMetaPaint)
            cursorY += 30f
        }

        private fun drawTable(
            columns: List<ColumnSpec>,
            rows: List<List<String>>,
            highlightColumnIndex: Int = -1,
            signalColumnIndex: Int = -1
        ) {
            val totalWeight = columns.sumOf { it.weight.toDouble() }.toFloat().coerceAtLeast(1f)
            val colWidths = columns.map { (it.weight / totalWeight) * CONTENT_WIDTH }
            val headerHeight = 20f
            val rowHeight = 18.5f

            fun drawTableHeader() {
                val c = canvas ?: return
                val rect = RectF(MARGIN_X, cursorY, PAGE_WIDTH - MARGIN_X, cursorY + headerHeight)
                fillPaint.color = COLOR_TABLE_HEADER
                c.drawRoundRect(rect, 5f, 5f, fillPaint)
                var x = MARGIN_X
                columns.forEachIndexed { idx, col ->
                    val w = colWidths[idx]
                    tableHeaderPaint.textAlign = col.align
                    val textX = if (col.align == Paint.Align.RIGHT) x + w - 5f else x + 5f
                    c.drawText(truncateText(col.title, tableHeaderPaint, w - 8f), textX, cursorY + 13f, tableHeaderPaint)
                    x += w
                }
                tableHeaderPaint.textAlign = Paint.Align.LEFT
                cursorY += headerHeight + 2f
            }

            ensureSpace(headerHeight + rowHeight + 4f)
            drawTableHeader()

            rows.forEachIndexed { rowIdx, cells ->
                if (ensureSpace(rowHeight + 2f)) {
                    drawTableHeader()
                }
                val c = canvas ?: return
                if (rowIdx % 2 == 1) {
                    fillPaint.color = COLOR_ZEBRA
                    c.drawRect(MARGIN_X, cursorY, PAGE_WIDTH - MARGIN_X, cursorY + rowHeight, fillPaint)
                }

                var x = MARGIN_X
                columns.forEachIndexed { colIdx, col ->
                    val w = colWidths[colIdx]
                    val rawText = cells.getOrNull(colIdx).orEmpty()
                    val paint = if (colIdx == 0 || colIdx == highlightColumnIndex || colIdx == signalColumnIndex) {
                        cellBoldPaint
                    } else {
                        cellPaint
                    }

                    paint.color = when {
                        colIdx == highlightColumnIndex && rawText.startsWith("+") -> COLOR_GREEN
                        colIdx == highlightColumnIndex && rawText.startsWith("-") -> COLOR_RED
                        colIdx == signalColumnIndex -> resolveSignalColor(rawText)
                        else -> COLOR_INK_PRIMARY
                    }
                    paint.textAlign = col.align

                    if (colIdx == signalColumnIndex) {
                        val badgeColor = resolveSignalBgColor(rawText)
                        fillPaint.color = badgeColor
                        c.drawRoundRect(
                            RectF(x + 3f, cursorY + 2.5f, x + w - 3f, cursorY + rowHeight - 2.5f),
                            4f,
                            4f,
                            fillPaint
                        )
                    }

                    val textX = if (col.align == Paint.Align.RIGHT) x + w - 5f else x + 5f
                    c.drawText(truncateText(rawText, paint, w - 9f), textX, cursorY + 12.5f, paint)
                    x += w
                }

                cellPaint.color = COLOR_INK_PRIMARY
                cellBoldPaint.color = COLOR_INK_PRIMARY
                cellPaint.textAlign = Paint.Align.LEFT
                cellBoldPaint.textAlign = Paint.Align.LEFT

                c.drawLine(MARGIN_X, cursorY + rowHeight, PAGE_WIDTH - MARGIN_X, cursorY + rowHeight, strokePaint)
                cursorY += rowHeight
            }
            cursorY += 8f
        }

        private fun resolveSignalColor(signal: String): Int {
            val upper = signal.uppercase(Locale.US)
            return when {
                upper.contains("BELI") || upper.contains("BUY") || upper.contains("BULL") -> COLOR_GREEN
                upper.contains("HINDARI") || upper.contains("AVOID") || upper.contains("JUAL") || upper.contains("SELL") -> COLOR_RED
                else -> COLOR_AMBER
            }
        }

        private fun resolveSignalBgColor(signal: String): Int {
            val upper = signal.uppercase(Locale.US)
            return when {
                upper.contains("BELI") || upper.contains("BUY") || upper.contains("BULL") -> COLOR_GREEN_BG
                upper.contains("HINDARI") || upper.contains("AVOID") || upper.contains("JUAL") || upper.contains("SELL") -> COLOR_RED_BG
                else -> COLOR_AMBER_BG
            }
        }

        private fun truncateText(text: String, paint: Paint, maxWidth: Float): String {
            if (maxWidth <= 4f) return ""
            if (paint.measureText(text) <= maxWidth) return text
            val ellipsis = "…"
            val ellipsisWidth = paint.measureText(ellipsis)
            val available = (maxWidth - ellipsisWidth).coerceAtLeast(0f)
            val count = paint.breakText(text, true, available, null)
            return if (count <= 0) ellipsis else text.substring(0, count) + ellipsis
        }

        private fun formatCurrency(amount: Double): String {
            return if (snapshot.currency == DisplayCurrency.IDR) {
                PriceFormatter.formatIdr(amount, compact = false)
            } else {
                PriceFormatter.formatUsd(amount)
            }
        }

        private fun formatCurrencyCompact(amount: Double): String {
            return if (snapshot.currency == DisplayCurrency.IDR) {
                PriceFormatter.formatIdr(amount, compact = abs(amount) >= 100_000_000.0)
            } else {
                PriceFormatter.formatUsd(amount, compact = abs(amount) >= 1_000_000.0)
            }
        }

        private fun formatPlain(value: Double, decimals: Int): String {
            if (!value.isFinite()) return "0"
            val clean = if (abs(value) < 1e-12) 0.0 else value
            return String.format(Locale.US, "%.${decimals}f", clean)
        }

        private fun formatPlainPrice(value: Double): String {
            if (!value.isFinite()) return "0"
            val a = abs(value)
            val d = when {
                a >= 1000.0 -> 0
                a >= 1.0 -> 2
                a >= 0.01 -> 4
                else -> 6
            }
            return formatPlain(value, d)
        }

        private fun formatQty(value: Double): String {
            if (!value.isFinite()) return "0"
            return if (abs(value - value.toLong().toDouble()) < 1e-6) {
                value.toLong().toString()
            } else {
                formatPlain(value, if (abs(value) < 1.0) 4 else 2)
            }
        }
    }
}

/**
 * Storage-permission-free file delivery utilities using Storage Access Framework (SAF)
 * and scoped FileProvider under `cacheDir/exports/`.
 */
object ReportFileDelivery {

    private const val EXPORT_SUBDIR = "exports"
    private const val STALE_CACHE_MILLIS = 24L * 60L * 60L * 1000L

    fun buildFileName(
        format: ReportExportFormat,
        generatedAtMillis: Long = System.currentTimeMillis()
    ): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date(generatedAtMillis))
        return "TradePulse_Report_$stamp.${format.extension}"
    }

    fun writeReportToUri(
        context: Context,
        uri: Uri,
        snapshot: TradePulseExportSnapshot,
        options: ReportExportOptions,
        format: ReportExportFormat
    ): Result<Unit> = runCatching {
        context.contentResolver.openOutputStream(uri)?.use { out ->
            when (format) {
                ReportExportFormat.CSV -> {
                    val csv = ReportCsvExporter.generateCsv(snapshot, options)
                    out.write(csv.toByteArray(Charsets.UTF_8))
                    out.flush()
                }
                ReportExportFormat.PDF -> {
                    ReportPdfExporter.writePdf(snapshot, options, out)
                }
            }
        } ?: error("Unable to open destination file stream")
    }

    fun writeReportToShareCache(
        context: Context,
        snapshot: TradePulseExportSnapshot,
        options: ReportExportOptions,
        format: ReportExportFormat
    ): Result<File> = runCatching {
        val dir = File(context.cacheDir, EXPORT_SUBDIR)
        if (!dir.exists()) dir.mkdirs()
        cleanupStaleExports(dir)
        val outFile = File(dir, buildFileName(format, snapshot.generatedAtMillis))
        outFile.outputStream().use { out ->
            when (format) {
                ReportExportFormat.CSV -> {
                    val csv = ReportCsvExporter.generateCsv(snapshot, options)
                    out.write(csv.toByteArray(Charsets.UTF_8))
                    out.flush()
                }
                ReportExportFormat.PDF -> {
                    ReportPdfExporter.writePdf(snapshot, options, out)
                }
            }
        }
        outFile
    }

    fun createShareIntent(
        context: Context,
        file: File,
        format: ReportExportFormat,
        isIndonesian: Boolean
    ): Intent {
        val authority = "${context.packageName}.fileprovider"
        val contentUri = FileProvider.getUriForFile(context, authority, file)
        val subject = if (isIndonesian) {
            "Laporan TradePulse (${format.labelId})"
        } else {
            "TradePulse Financial Report (${format.labelEn})"
        }
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = format.mimeType
            putExtra(Intent.EXTRA_STREAM, contentUri)
            putExtra(Intent.EXTRA_SUBJECT, subject)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooserTitle = if (isIndonesian) "Bagikan Laporan TradePulse" else "Share TradePulse Report"
        return Intent.createChooser(sendIntent, chooserTitle).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    private fun cleanupStaleExports(dir: File) {
        val now = System.currentTimeMillis()
        dir.listFiles()?.forEach { file ->
            if (file.isFile && (now - file.lastModified()) > STALE_CACHE_MILLIS) {
                runCatching { file.delete() }
            }
        }
    }
}
