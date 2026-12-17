package com.example.util

import com.example.domain.ReportExportOptions
import com.example.domain.TradePulseExportSnapshot
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

/**
 * Generates RFC-4180 compliant, UTF-8 (with BOM) CSV reports containing structured
 * Portfolio Summaries, Trade History, and Technical Indicator Logs.
 */
object ReportCsvExporter {

    private const val UTF8_BOM = "\uFEFF"

    fun generateCsv(
        snapshot: TradePulseExportSnapshot,
        options: ReportExportOptions = ReportExportOptions()
    ): String {
        val isId = snapshot.language == AppLanguage.ID
        val cur = snapshot.currency.code
        val timestampFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        val generatedStr = timestampFormat.format(Date(snapshot.generatedAtMillis))
        val sb = StringBuilder(8_192)
        sb.append(UTF8_BOM)

        // Report Metadata Header
        appendRow(sb, listOf("TRADEPULSE FINANCIAL REPORT", if (isId) "Laporan Ekspor CSV" else "CSV Export Report"))
        appendRow(sb, listOf(if (isId) "Waktu Dibuat" else "Generated At", generatedStr))
        appendRow(sb, listOf(if (isId) "Mata Uang" else "Display Currency", cur))
        appendRow(sb, listOf("USD/IDR Rate", fmt(snapshot.usdToIdrRate, 2)))
        sb.append("\r\n")

        // SECTION 1: PORTFOLIO SUMMARY
        if (options.includePortfolioSummary) {
            val ps = snapshot.portfolioSummary
            appendSectionHeader(sb, if (isId) "RINGKASAN PORTOFOLIO" else "PORTFOLIO SUMMARY")
            appendRow(sb, listOf(if (isId) "Metrik" else "Metric", if (isId) "Nilai ($cur)" else "Value ($cur)"))
            appendRow(sb, listOf(if (isId) "Total Kekayaan Gabungan" else "Combined Total Wealth", fmt(ps.totalWealthDisplay, 2)))
            appendRow(sb, listOf(if (isId) "Total Modal (Cost Basis)" else "Total Cost Basis", fmt(ps.totalCostBasisDisplay, 2)))
            appendRow(sb, listOf(if (isId) "Unrealized P&L ($cur)" else "Unrealized P&L ($cur)", fmt(ps.totalUnrealizedPnlDisplay, 2)))
            appendRow(sb, listOf("Unrealized P&L (%)", fmt(ps.totalUnrealizedPnlPct, 2)))
            appendRow(sb, listOf(if (isId) "Nilai Saham & Kripto" else "Equities & Crypto Value", fmt(ps.equityCryptoValueDisplay, 2)))
            appendRow(sb, listOf(if (isId) "Nilai Emas (Harga Pasar)" else "Gold Value (Market)", fmt(ps.goldMarketValueDisplay, 2)))
            appendRow(sb, listOf(if (isId) "Nilai Emas (Estimasi Buyback)" else "Gold Value (Est. Buyback)", fmt(ps.goldBuybackValueDisplay, 2)))
            appendRow(sb, listOf(if (isId) "Total Berat Emas (Gram)" else "Total Gold Weight (Grams)", fmt(ps.totalGoldGrams, 4)))
            ps.quantRisk?.let { q ->
                appendRow(sb, listOf(if (isId) "Volatilitas Tahunan (%)" else "Annualized Volatility (%)", fmt(q.annualizedVolPct, 2)))
                appendRow(sb, listOf("VaR 95% (${q.horizonDays}d %)", fmt(q.var95Pct, 2)))
                appendRow(sb, listOf("VaR 99% (${q.horizonDays}d %)", fmt(q.var99Pct, 2)))
                appendRow(sb, listOf("CVaR 95% (${q.horizonDays}d %)", fmt(q.cvar95Pct, 2)))
                appendRow(sb, listOf(if (isId) "Skor Diversifikasi (/100)" else "Diversification Score (/100)", q.diversificationScore.toString()))
            }
            sb.append("\r\n")

            // Holdings Table
            appendSectionHeader(sb, if (isId) "RINCIAN POSISI ASET" else "PORTFOLIO HOLDINGS BREAKDOWN")
            appendRow(
                sb,
                if (isId) {
                    listOf(
                        "Simbol", "Nama Aset", "Kategori", "Bursa", "Jumlah",
                        "Harga Rata-Rata ($cur)", "Harga Pasar ($cur)", "Modal ($cur)",
                        "Nilai Pasar ($cur)", "P&L ($cur)", "P&L (%)", "Bobot (%)", "Perubahan 24J (%)", "Catatan"
                    )
                } else {
                    listOf(
                        "Symbol", "Asset Name", "Category", "Exchange", "Quantity",
                        "Avg Cost ($cur)", "Market Price ($cur)", "Cost Basis ($cur)",
                        "Market Value ($cur)", "Unrealized P&L ($cur)", "P&L (%)", "Weight (%)", "24h Change (%)", "Notes"
                    )
                }
            )
            if (ps.holdings.isEmpty()) {
                appendRow(sb, listOf(if (isId) "Belum ada posisi saham/kripto tercatat" else "No equity/crypto holdings recorded"))
            } else {
                ps.holdings.forEach { row ->
                    appendRow(
                        sb,
                        listOf(
                            row.symbol,
                            sanitizeFreeText(row.displayName),
                            row.category,
                            row.exchange,
                            fmtPrice(row.quantity),
                            fmtPrice(row.avgPriceDisplay),
                            fmtPrice(row.currentPriceDisplay),
                            fmt(row.costBasisDisplay, 2),
                            fmt(row.marketValueDisplay, 2),
                            fmt(row.unrealizedPnlDisplay, 2),
                            fmt(row.unrealizedPnlPct, 2),
                            fmt(row.allocationWeightPct, 2),
                            fmt(row.dayChangePct, 2),
                            sanitizeFreeText(row.notes)
                        )
                    )
                }
            }
            sb.append("\r\n")

            // Gold Holdings Table
            if (ps.goldHoldings.isNotEmpty()) {
                appendSectionHeader(sb, if (isId) "PORTOFOLIO EMAS DIGITAL & FISIK" else "DIGITAL & PHYSICAL GOLD PORTFOLIO")
                appendRow(
                    sb,
                    if (isId) {
                        listOf(
                            "Label", "Jenis", "Platform/Penerbit", "Berat (gr)",
                            "Harga Beli/gr (IDR)", "Harga Pasar/gr (IDR)", "Buyback/gr (IDR)",
                            "Modal ($cur)", "Nilai Pasar ($cur)", "Nilai Buyback ($cur)",
                            "P&L Pasar ($cur)", "P&L (%)", "Spread (%)", "Catatan"
                        )
                    } else {
                        listOf(
                            "Label", "Type", "Platform/Issuer", "Weight (g)",
                            "Avg Buy/g (IDR)", "Market/g (IDR)", "Buyback/g (IDR)",
                            "Cost Basis ($cur)", "Market Value ($cur)", "Buyback Value ($cur)",
                            "Market P&L ($cur)", "P&L (%)", "Spread (%)", "Notes"
                        )
                    }
                )
                ps.goldHoldings.forEach { g ->
                    appendRow(
                        sb,
                        listOf(
                            sanitizeFreeText(g.label),
                            g.categoryLabel,
                            g.providerLabel,
                            fmt(g.grams, 4),
                            fmt(g.avgBuyPerGramIdr, 0),
                            fmt(g.marketPricePerGramIdr, 0),
                            fmt(g.buybackPricePerGramIdr, 0),
                            fmt(g.costBasisDisplay, 2),
                            fmt(g.marketValueDisplay, 2),
                            fmt(g.buybackValueDisplay, 2),
                            fmt(g.unrealizedMarketPnlDisplay, 2),
                            fmt(g.unrealizedMarketPnlPct, 2),
                            fmt(g.spreadPct, 2),
                            sanitizeFreeText(g.notes)
                        )
                    )
                }
                sb.append("\r\n")
            }
        }

        // SECTION 2: TRADE HISTORY
        if (options.includeTradeHistory) {
            val th = snapshot.tradeHistory
            appendSectionHeader(sb, if (isId) "RINGKASAN RIWAYAT TRANSAKSI" else "TRADE HISTORY SUMMARY")
            appendRow(
                sb,
                if (isId) {
                    listOf("Total Transaksi", "Terbuka", "Tertutup", "Win Rate (%)", "Rata-Rata P&L (%)", "Profit Factor", "Skor Disiplin (/100)", "Win Rate Ikut Sinyal (%)")
                } else {
                    listOf("Total Trades", "Open", "Closed", "Win Rate (%)", "Avg P&L (%)", "Profit Factor", "Discipline Score (/100)", "Signal-Aligned Win Rate (%)")
                }
            )
            appendRow(
                sb,
                listOf(
                    th.totalTrades.toString(),
                    th.openTrades.toString(),
                    th.closedTrades.toString(),
                    fmt(th.winRatePct, 2),
                    fmt(th.avgPnlPct, 2),
                    fmt(th.profitFactor, 2),
                    th.disciplineScore.toString(),
                    fmt(th.followedSignalWinRatePct, 2)
                )
            )
            sb.append("\r\n")

            appendSectionHeader(sb, if (isId) "JURNAL & RIWAYAT EKSEKUSI TRADING" else "TRADE EXECUTION HISTORY")
            appendRow(
                sb,
                if (isId) {
                    listOf(
                        "Tanggal", "Simbol", "Arah", "Status", "Jumlah", "Harga Masuk",
                        "Harga Keluar/Live", "P&L (%)", "Psikologi", "Sinyal App",
                        "Skor App", "Ikut Sinyal", "Alasan Masuk", "Catatan Keluar"
                    )
                } else {
                    listOf(
                        "Date", "Symbol", "Direction", "Status", "Quantity", "Entry Price",
                        "Exit/Live Price", "P&L (%)", "Psychology Tag", "App Signal",
                        "App Score", "Followed Signal", "Entry Rationale", "Exit Notes"
                    )
                }
            )
            if (th.trades.isEmpty()) {
                appendRow(sb, listOf(if (isId) "Belum ada riwayat transaksi tercatat" else "No trade history recorded"))
            } else {
                th.trades.forEach { t ->
                    appendRow(
                        sb,
                        listOf(
                            timestampFormat.format(Date(t.timestampMillis)),
                            t.symbol,
                            t.direction,
                            t.status,
                            fmtPrice(t.quantity),
                            fmtPrice(t.entryPrice),
                            t.exitOrCurrentPrice?.let { fmtPrice(it) } ?: "-",
                            fmt(t.pnlPct, 2),
                            t.psychologyTag,
                            t.appSignalAtEntry,
                            t.appScoreAtEntry.toString(),
                            if (t.followedAppSignal) (if (isId) "Ya" else "Yes") else (if (isId) "Tidak" else "No"),
                            sanitizeFreeText(t.entryReason),
                            sanitizeFreeText(t.exitReason)
                        )
                    )
                }
            }
            sb.append("\r\n")

            if (th.predictions.isNotEmpty()) {
                appendSectionHeader(sb, if (isId) "CATATAN PREDIKSI HARGA" else "PRICE PREDICTION LOG")
                appendRow(
                    sb,
                    if (isId) {
                        listOf("Tanggal", "Simbol", "Prediksi", "Keyakinan (%)", "Harga Awal", "Harga Evaluasi", "Pergerakan (%)", "Akurat", "Sinyal App", "Alasan")
                    } else {
                        listOf("Date", "Symbol", "Direction", "Confidence (%)", "Start Price", "Evaluated Price", "Actual Move (%)", "Accurate", "App Signal", "Rationale")
                    }
                )
                th.predictions.forEach { p ->
                    appendRow(
                        sb,
                        listOf(
                            timestampFormat.format(Date(p.timestampMillis)),
                            p.symbol,
                            p.direction,
                            p.confidencePct.toString(),
                            fmtPrice(p.startPrice),
                            p.evaluatedPrice?.let { fmtPrice(it) } ?: "-",
                            p.actualMovePct?.let { fmt(it, 2) } ?: "-",
                            when (p.wasAccurate) {
                                true -> if (isId) "Benar" else "Accurate"
                                false -> if (isId) "Meleset" else "Missed"
                                null -> if (isId) "Menunggu" else "Pending"
                            },
                            p.appSignal,
                            sanitizeFreeText(p.rationale)
                        )
                    )
                }
                sb.append("\r\n")
            }
        }

        // SECTION 3: TECHNICAL INDICATOR LOGS
        if (options.includeTechnicalLogs) {
            appendSectionHeader(sb, if (isId) "LOG INDIKATOR TEKNIKAL ASET" else "TECHNICAL INDICATOR SNAPSHOTS")
            appendRow(
                sb,
                if (isId) {
                    listOf(
                        "Simbol", "Nama Aset", "Kategori", "Harga Terakhir", "Perubahan (%)",
                        "Keputusan", "Skor (/100)", "Regime Pasar", "RSI(14)", "MACD",
                        "MACD Signal", "MACD Hist", "EMA 20", "EMA 50", "SMA 200",
                        "ADX(14)", "ATR(14)", "BB Upper", "BB Lower", "Support", "Resistance",
                        "Zona Masuk", "Stop Loss", "TP 1", "TP 2", "R:R", "Pola Candle", "Pola Chart"
                    )
                } else {
                    listOf(
                        "Symbol", "Asset Name", "Category", "Last Price", "Change (%)",
                        "Decision", "Score (/100)", "Market Regime", "RSI(14)", "MACD",
                        "MACD Signal", "MACD Hist", "EMA 20", "EMA 50", "SMA 200",
                        "ADX(14)", "ATR(14)", "BB Upper", "BB Lower", "Support", "Resistance",
                        "Entry Zone", "Stop Loss", "TP 1", "TP 2", "R:R", "Candle Pattern", "Chart Pattern"
                    )
                }
            )
            if (snapshot.technicalIndicators.isEmpty()) {
                appendRow(sb, listOf(if (isId) "Belum ada data candle teknikal yang dimuat" else "No technical candle data loaded yet"))
            } else {
                snapshot.technicalIndicators.forEach { ti ->
                    appendRow(
                        sb,
                        listOf(
                            ti.symbol,
                            sanitizeFreeText(ti.displayName),
                            ti.category,
                            fmtPrice(ti.lastPrice),
                            fmt(ti.changePercent, 2),
                            ti.decisionLabel,
                            ti.totalScore.toString(),
                            ti.marketRegime,
                            fmt(ti.rsi14, 2),
                            fmt(ti.macdLine, 4),
                            fmt(ti.macdSignal, 4),
                            fmt(ti.macdHistogram, 4),
                            fmtPrice(ti.ema20),
                            fmtPrice(ti.ema50),
                            fmtPrice(ti.sma200),
                            fmt(ti.adx14, 2),
                            fmtPrice(ti.atr14),
                            fmtPrice(ti.bbUpper),
                            fmtPrice(ti.bbLower),
                            fmtPrice(ti.support),
                            fmtPrice(ti.resistance),
                            "${fmtPrice(ti.entryZoneLow)} - ${fmtPrice(ti.entryZoneHigh)}",
                            fmtPrice(ti.stopLoss),
                            fmtPrice(ti.tp1),
                            fmtPrice(ti.tp2),
                            fmt(ti.riskRewardRatio, 2),
                            sanitizeFreeText(ti.candlestickPattern),
                            sanitizeFreeText(ti.chartPattern)
                        )
                    )
                }
            }
            sb.append("\r\n")

            appendSectionHeader(sb, if (isId) "LOG EKSEKUSI MESIN TEKNIKAL & SISTEM" else "TECHNICAL ENGINE & EXECUTION LOGS")
            appendRow(
                sb,
                if (isId) {
                    listOf("Waktu", "Kategori", "Level", "Algoritma", "Tahap", "Pesan", "Tindakan", "Durasi (ms)")
                } else {
                    listOf("Timestamp", "Category", "Severity", "Algorithm", "Stage", "Message", "Action Taken", "Duration (ms)")
                }
            )
            if (snapshot.processLogs.isEmpty()) {
                appendRow(sb, listOf(if (isId) "Belum ada log eksekusi sistem pada sesi ini" else "No engine execution logs captured in this session"))
            } else {
                snapshot.processLogs.forEach { log ->
                    appendRow(
                        sb,
                        listOf(
                            timestampFormat.format(Date(log.timestampMillis)),
                            log.category,
                            log.severity,
                            sanitizeFreeText(log.algorithmName),
                            sanitizeFreeText(log.stageFlow),
                            sanitizeFreeText(log.message),
                            sanitizeFreeText(log.actionTaken),
                            log.durationMs?.toString() ?: "-"
                        )
                    )
                }
            }
        }

        return sb.toString()
    }

    private fun appendSectionHeader(sb: StringBuilder, title: String) {
        appendRow(sb, listOf("=== $title ==="))
    }

    private fun appendRow(sb: StringBuilder, fields: List<String>) {
        fields.forEachIndexed { index, raw ->
            if (index > 0) sb.append(',')
            sb.append(escapeCsvCell(raw))
        }
        sb.append("\r\n")
    }

    internal fun escapeCsvCell(raw: String): String {
        val needsQuoting = raw.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
        return if (!needsQuoting) {
            raw
        } else {
            "\"${raw.replace("\"", "\"\"")}\""
        }
    }

    /**
     * Neutralizes spreadsheet formula injection (CWE-1236) on untrusted free-text cells
     * while keeping numeric columns untouched.
     */
    internal fun sanitizeFreeText(raw: String): String {
        val cleaned = raw.replace('\r', ' ').replace('\n', ' ').trim()
        if (cleaned.isEmpty()) return ""
        val first = cleaned[0]
        return if (first == '=' || first == '+' || first == '-' || first == '@') {
            "'$cleaned"
        } else {
            cleaned
        }
    }

    private fun fmt(value: Double, decimals: Int): String {
        if (!value.isFinite()) return "0"
        val clean = if (abs(value) < 1e-12) 0.0 else value
        return String.format(Locale.US, "%.${decimals}f", clean)
    }

    private fun fmtPrice(value: Double): String {
        if (!value.isFinite()) return "0"
        val a = abs(value)
        val decimals = when {
            a == 0.0 -> 2
            a >= 1000.0 -> 2
            a >= 1.0 -> 2
            a >= 0.01 -> 4
            else -> 6
        }
        return fmt(value, decimals)
    }
}
