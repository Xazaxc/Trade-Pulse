package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.AssetCategory
import com.example.data.MarketAssetSnapshot
import com.example.data.PortfolioHolding
import com.example.data.ResolvedAsset
import com.example.data.TradingJournalEntry
import com.example.data.WatchlistItem
import com.example.data.local.GoldHoldingEntity
import com.example.domain.AppProcessLogEntry
import com.example.domain.Candle
import com.example.domain.GoldPlatformProvider
import com.example.domain.GoldPortfolioEngine
import com.example.domain.GoldProductCategory
import com.example.domain.PredictionDirection
import com.example.domain.PricePredictionRecord
import com.example.domain.ProcessLogCategory
import com.example.domain.ProcessLogSeverity
import com.example.domain.ReportExportFormat
import com.example.domain.ReportExportOptions
import com.example.domain.ReportSnapshotBuilder
import com.example.domain.TradePsychologyTag
import com.example.domain.TradingJournalAnalyticsEngine
import com.example.util.AppLanguage
import com.example.util.DisplayCurrency
import com.example.util.ReportCsvExporter
import com.example.util.ReportFileDelivery
import com.example.util.ReportPdfExporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.sin

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ReportExporterTest {

    private fun buildSyntheticCandles(basePrice: Double, count: Int = 60): List<Candle> {
        val now = 1_760_000_000_000L
        return List(count) { idx ->
            val wave = sin(idx / 5.0) * (basePrice * 0.025)
            val drift = idx * (basePrice * 0.0018)
            val close = (basePrice + drift + wave).coerceAtLeast(1.0)
            val open = (close * (1.0 - 0.004 * sin(idx.toDouble()))).coerceAtLeast(1.0)
            val high = maxOf(open, close) * 1.012
            val low = minOf(open, close) * 0.988
            Candle(
                timestampMillis = now - (count - idx) * 86_400_000L,
                open = open,
                high = high,
                low = low,
                close = close,
                volume = 1_250_000L + idx * 15_000L
            )
        }
    }

    private fun buildSampleSnapshot(
        holdingCount: Int = 3,
        tradeCount: Int = 3,
        logCount: Int = 3,
        language: AppLanguage = AppLanguage.EN,
        currency: DisplayCurrency = DisplayCurrency.USD
    ) = run {
        val usdToIdr = 16_000.0
        val holdings = (1..holdingCount).map { i ->
            val isIdx = i % 3 == 0
            PortfolioHolding(
                id = "h_$i",
                symbol = if (isIdx) "BBCA$i" else "NVDA$i",
                tvSymbol = if (isIdx) "IDX:BBCA$i" else "NASDAQ:NVDA$i",
                dataSymbol = if (isIdx) "BBCA$i.JK" else "NVDA$i",
                displayName = if (isIdx) "Bank Central $i" else "Nvidia Corp $i",
                exchange = if (isIdx) "IDX" else "NASDAQ",
                category = if (isIdx) AssetCategory.IDX_STOCK.name else AssetCategory.US_STOCK.name,
                quantity = if (isIdx) 100.0 else 5.0,
                averagePrice = if (isIdx) 9_500.0 else 120.0,
                notes = if (i == 1) "=SUM(A1:A2), core \"long-term\" hold" else "Swing lot $i"
            )
        }

        val snapshots = holdings.associate { h ->
            val candles = buildSyntheticCandles(basePrice = h.averagePrice * 1.05, count = 64)
            val asset = ResolvedAsset(
                symbol = h.symbol,
                tvSymbol = h.tvSymbol,
                dataSymbol = h.dataSymbol,
                binanceSymbol = null,
                displayName = h.displayName,
                exchange = h.exchange,
                category = AssetCategory.valueOf(h.category),
                benchmarkSymbol = "FOREXCOM:SPX500"
            )
            h.tvSymbol to MarketAssetSnapshot(
                asset = asset,
                lastPrice = candles.last().close,
                previousClose = candles[candles.lastIndex - 1].close,
                changePercent = 2.15,
                sparklineCloses = candles.takeLast(20).map { it.close },
                dailyCandles = candles
            )
        }

        val goldHoldings = listOf(
            GoldHoldingEntity(
                id = 1L,
                productType = GoldProductCategory.DIGITAL_PLUANG.storageKey,
                providerId = GoldPlatformProvider.PLUANG.providerKey,
                label = "Pluang Core Gold",
                grams = 5.0,
                avgBuyPricePerGramIdr = 1_350_000.0,
                notes = "DCA monthly"
            )
        )
        val goldSummary = GoldPortfolioEngine.evaluatePortfolio(
            holdings = goldHoldings,
            snapshots = snapshots,
            usdToIdrRate = usdToIdr
        )

        val journalEntries = (1..tradeCount).map { i ->
            val closed = i % 2 == 1
            TradingJournalEntry(
                id = "t_$i",
                symbol = "NVDA1",
                tvSymbol = "NASDAQ:NVDA1",
                direction = if (i % 3 == 0) "SHORT" else "LONG",
                entryPrice = 120.0,
                exitPrice = if (closed) 132.0 else null,
                quantity = 2.0,
                pnlPercent = if (closed) 10.0 else 0.0,
                entryReason = "Breakout above EMA20, high volume",
                exitReason = if (closed) "Hit TP1 target" else null,
                psychologyTag = TradePsychologyTag.DISCIPLINED.name,
                appSignalAtEntry = "STRONG_BUY",
                appScoreAtEntry = 84,
                followedAppSignal = true,
                status = if (closed) "CLOSED" else "OPEN"
            )
        }
        val journalAnalytics = TradingJournalAnalyticsEngine.evaluate(
            journalEntries.map { it.toAnalyticsRecord() }
        )

        val predictions = listOf(
            PricePredictionRecord(
                id = "p_1",
                symbol = "NVDA1",
                tvSymbol = "NASDAQ:NVDA1",
                startPrice = 122.0,
                predictedDirection = PredictionDirection.BULLISH,
                confidencePct = 78,
                rationale = "Strong momentum & RSI breakout",
                appSignalAtPrediction = "STRONG_BUY",
                createdAtMillis = 1_760_000_000_000L,
                evaluatedPrice = 130.0,
                actualMovePct = 6.55,
                wasAccurate = true
            )
        )

        val logs = (1..logCount).map { i ->
            AppProcessLogEntry(
                id = i.toLong(),
                timestampMillis = 1_760_000_000_000L + i * 1_000L,
                category = ProcessLogCategory.TECHNICAL,
                severity = ProcessLogSeverity.INFO,
                algorithmName = "TechnicalEngine",
                stageFlow = "Stage $i",
                message = "Computed RSI/MACD/EMA/ADX for NVDA1",
                actionTaken = "Cached result",
                durationMs = 14L
            )
        }

        ReportSnapshotBuilder.build(
            holdings = holdings,
            watchlist = listOf(
                WatchlistItem(
                    id = "w_1",
                    symbol = "NVDA1",
                    tvSymbol = "NASDAQ:NVDA1",
                    dataSymbol = "NVDA1",
                    displayName = "Nvidia Corp 1",
                    exchange = "NASDAQ",
                    category = AssetCategory.US_STOCK.name
                )
            ),
            snapshots = snapshots,
            goldSummary = goldSummary,
            journalEntries = journalEntries,
            journalAnalytics = journalAnalytics,
            pricePredictions = predictions,
            quantRiskReport = null,
            processLogs = logs,
            currency = currency,
            usdToIdrRate = usdToIdr,
            language = language,
            generatedAtMillis = 1_760_000_000_000L
        )
    }

    @Test
    fun csvExporter_generatesStructuredUtf8CsvWithEscapingAndSectionToggles() {
        val snapshot = buildSampleSnapshot(language = AppLanguage.EN, currency = DisplayCurrency.USD)
        val csv = ReportCsvExporter.generateCsv(snapshot, ReportExportOptions())

        assertTrue("CSV must start with UTF-8 BOM for Excel", csv.startsWith("\uFEFF"))
        assertTrue(csv.contains("=== PORTFOLIO SUMMARY ==="))
        assertTrue(csv.contains("=== PORTFOLIO HOLDINGS BREAKDOWN ==="))
        assertTrue(csv.contains("=== DIGITAL & PHYSICAL GOLD PORTFOLIO ==="))
        assertTrue(csv.contains("=== TRADE EXECUTION HISTORY ==="))
        assertTrue(csv.contains("=== TECHNICAL INDICATOR SNAPSHOTS ==="))
        assertTrue(csv.contains("=== TECHNICAL ENGINE & EXECUTION LOGS ==="))

        // Verify RFC-4180 quoting & CWE-1236 formula neutralization
        assertTrue(
            "Formula injection must be neutralized and quotes escaped",
            csv.contains("\"'=SUM(A1:A2), core \"\"long-term\"\" hold\"")
        )

        // Verify section toggles omit unchecked sections cleanly
        val tradeOnlyCsv = ReportCsvExporter.generateCsv(
            snapshot,
            ReportExportOptions(
                includePortfolioSummary = false,
                includeTradeHistory = true,
                includeTechnicalLogs = false
            )
        )
        assertFalse(tradeOnlyCsv.contains("=== PORTFOLIO SUMMARY ==="))
        assertTrue(tradeOnlyCsv.contains("=== TRADE EXECUTION HISTORY ==="))
        assertFalse(tradeOnlyCsv.contains("=== TECHNICAL INDICATOR SNAPSHOTS ==="))
    }

    @Test
    fun pdfExporter_generatesValidMultiPagePdfDocument() {
        val largeSnapshot = buildSampleSnapshot(
            holdingCount = 22,
            tradeCount = 24,
            logCount = 25,
            language = AppLanguage.ID,
            currency = DisplayCurrency.IDR
        )
        val bytes = ReportPdfExporter.generatePdfBytes(largeSnapshot, ReportExportOptions())
        assertTrue("PDF output must be non-empty", bytes.size > 1_024)
        val header = String(bytes.copyOfRange(0, 5), Charsets.US_ASCII)
        assertEquals("%PDF-", header)
    }

    @Test
    fun reportFileDelivery_writesCsvAndPdfToScopedCacheDirectory() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val snapshot = buildSampleSnapshot()

        val csvFile = ReportFileDelivery.writeReportToShareCache(
            context = context,
            snapshot = snapshot,
            options = ReportExportOptions(),
            format = ReportExportFormat.CSV
        ).getOrThrow()
        assertTrue(csvFile.exists())
        assertTrue(csvFile.name.endsWith(".csv"))
        assertTrue(csvFile.readText(Charsets.UTF_8).contains("TRADEPULSE FINANCIAL REPORT"))

        val pdfFile = ReportFileDelivery.writeReportToShareCache(
            context = context,
            snapshot = snapshot,
            options = ReportExportOptions(),
            format = ReportExportFormat.PDF
        ).getOrThrow()
        assertTrue(pdfFile.exists())
        assertTrue(pdfFile.name.endsWith(".pdf"))
        assertTrue(pdfFile.length() > 1_000L)
    }
}
