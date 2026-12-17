package com.example.domain

import com.example.data.AssetCategory
import com.example.data.MarketAssetSnapshot
import com.example.data.PortfolioHolding
import com.example.data.TradingJournalEntry
import com.example.data.WatchlistItem
import com.example.util.AppLanguage
import com.example.util.DisplayCurrency
import kotlin.math.abs

enum class ReportExportFormat(
    val mimeType: String,
    val extension: String,
    val labelEn: String,
    val labelId: String
) {
    PDF(
        mimeType = "application/pdf",
        extension = "pdf",
        labelEn = "PDF Report",
        labelId = "Laporan PDF"
    ),
    CSV(
        mimeType = "text/csv",
        extension = "csv",
        labelEn = "CSV Spreadsheet",
        labelId = "Spreadsheet CSV"
    )
}

data class ReportExportOptions(
    val includePortfolioSummary: Boolean = true,
    val includeTradeHistory: Boolean = true,
    val includeTechnicalLogs: Boolean = true
) {
    val hasAnySection: Boolean
        get() = includePortfolioSummary || includeTradeHistory || includeTechnicalLogs
}

data class PortfolioHoldingExportRow(
    val symbol: String,
    val displayName: String,
    val category: String,
    val exchange: String,
    val quantity: Double,
    val avgPriceDisplay: Double,
    val currentPriceDisplay: Double,
    val costBasisDisplay: Double,
    val marketValueDisplay: Double,
    val unrealizedPnlDisplay: Double,
    val unrealizedPnlPct: Double,
    val allocationWeightPct: Double,
    val dayChangePct: Double,
    val notes: String
)

data class GoldHoldingExportRow(
    val label: String,
    val categoryLabel: String,
    val providerLabel: String,
    val grams: Double,
    val avgBuyPerGramIdr: Double,
    val marketPricePerGramIdr: Double,
    val buybackPricePerGramIdr: Double,
    val costBasisDisplay: Double,
    val marketValueDisplay: Double,
    val buybackValueDisplay: Double,
    val unrealizedMarketPnlDisplay: Double,
    val unrealizedMarketPnlPct: Double,
    val spreadPct: Double,
    val notes: String
)

data class QuantRiskExportSummary(
    val annualizedVolPct: Double,
    val var95Pct: Double,
    val var99Pct: Double,
    val cvar95Pct: Double,
    val diversificationScore: Int,
    val analyzedAssets: Int,
    val horizonDays: Int
)

data class PortfolioSummaryExport(
    val totalWealthDisplay: Double,
    val totalCostBasisDisplay: Double,
    val totalUnrealizedPnlDisplay: Double,
    val totalUnrealizedPnlPct: Double,
    val equityCryptoValueDisplay: Double,
    val goldMarketValueDisplay: Double,
    val goldBuybackValueDisplay: Double,
    val totalGoldGrams: Double,
    val holdings: List<PortfolioHoldingExportRow>,
    val goldHoldings: List<GoldHoldingExportRow>,
    val quantRisk: QuantRiskExportSummary?
)

data class TradeHistoryExportRow(
    val timestampMillis: Long,
    val symbol: String,
    val direction: String,
    val status: String,
    val quantity: Double,
    val entryPrice: Double,
    val exitOrCurrentPrice: Double?,
    val pnlPct: Double,
    val psychologyTag: String,
    val appSignalAtEntry: String,
    val appScoreAtEntry: Int,
    val followedAppSignal: Boolean,
    val entryReason: String,
    val exitReason: String
)

data class PredictionExportRow(
    val timestampMillis: Long,
    val symbol: String,
    val direction: String,
    val confidencePct: Int,
    val startPrice: Double,
    val evaluatedPrice: Double?,
    val actualMovePct: Double?,
    val wasAccurate: Boolean?,
    val appSignal: String,
    val rationale: String
)

data class TradeHistorySummaryExport(
    val totalTrades: Int,
    val openTrades: Int,
    val closedTrades: Int,
    val winRatePct: Double,
    val avgPnlPct: Double,
    val profitFactor: Double,
    val disciplineScore: Int,
    val followedSignalWinRatePct: Double,
    val trades: List<TradeHistoryExportRow>,
    val predictions: List<PredictionExportRow>
)

data class TechnicalIndicatorExportRow(
    val symbol: String,
    val displayName: String,
    val category: String,
    val lastPrice: Double,
    val changePercent: Double,
    val decision: String,
    val decisionLabel: String,
    val totalScore: Int,
    val marketRegime: String,
    val rsi14: Double,
    val macdLine: Double,
    val macdSignal: Double,
    val macdHistogram: Double,
    val ema20: Double,
    val ema50: Double,
    val sma200: Double,
    val adx14: Double,
    val atr14: Double,
    val bbUpper: Double,
    val bbLower: Double,
    val support: Double,
    val resistance: Double,
    val entryZoneLow: Double,
    val entryZoneHigh: Double,
    val stopLoss: Double,
    val tp1: Double,
    val tp2: Double,
    val riskRewardRatio: Double,
    val candlestickPattern: String,
    val chartPattern: String
)

data class EngineProcessLogExportRow(
    val timestampMillis: Long,
    val category: String,
    val severity: String,
    val algorithmName: String,
    val stageFlow: String,
    val message: String,
    val actionTaken: String,
    val durationMs: Long?
)

data class TradePulseExportSnapshot(
    val generatedAtMillis: Long,
    val language: AppLanguage,
    val currency: DisplayCurrency,
    val usdToIdrRate: Double,
    val portfolioSummary: PortfolioSummaryExport,
    val tradeHistory: TradeHistorySummaryExport,
    val technicalIndicators: List<TechnicalIndicatorExportRow>,
    val processLogs: List<EngineProcessLogExportRow>
)

object ReportSnapshotBuilder {

    private const val MAX_TECHNICAL_ASSETS = 36
    private const val MAX_PROCESS_LOGS = 60

    fun build(
        holdings: List<PortfolioHolding>,
        watchlist: List<WatchlistItem>,
        snapshots: Map<String, MarketAssetSnapshot>,
        goldSummary: GoldPortfolioSummary,
        journalEntries: List<TradingJournalEntry>,
        journalAnalytics: TradingJournalAnalyticsReport,
        pricePredictions: List<PricePredictionRecord>,
        quantRiskReport: AdvancedPortfolioOptimizationReport?,
        processLogs: List<AppProcessLogEntry>,
        currency: DisplayCurrency,
        usdToIdrRate: Double,
        language: AppLanguage,
        generatedAtMillis: Long = System.currentTimeMillis()
    ): TradePulseExportSnapshot {
        val safeRate = if (usdToIdrRate.isFinite() && usdToIdrRate > 1_000.0) usdToIdrRate else 16_000.0
        val isId = language == AppLanguage.ID

        fun usdToDisplay(usdAmount: Double): Double {
            if (!usdAmount.isFinite()) return 0.0
            return if (currency == DisplayCurrency.IDR) usdAmount * safeRate else usdAmount
        }

        fun idrToDisplay(idrAmount: Double): Double {
            if (!idrAmount.isFinite()) return 0.0
            return if (currency == DisplayCurrency.IDR) idrAmount else idrAmount / safeRate
        }

        // 1. Portfolio valuation (exact parity with PortfolioScreen math)
        var equityCryptoValueUsd = 0.0
        var equityCryptoCostUsd = 0.0

        data class RawHoldingValuation(
            val holding: PortfolioHolding,
            val avgDisplay: Double,
            val liveDisplay: Double,
            val costDisplay: Double,
            val valueDisplay: Double,
            val pnlDisplay: Double,
            val pnlPct: Double,
            val dayChangePct: Double
        )

        val rawHoldings = holdings.map { h ->
            val isIdx = h.category == AssetCategory.IDX_STOCK.name
            val snap = snapshots[h.tvSymbol]
            val liveNative = snap?.lastPrice?.takeIf { it.isFinite() && it > 0.0 } ?: h.averagePrice
            val factorToUsd = if (isIdx) 1.0 / safeRate else 1.0
            val valueUsd = liveNative * h.quantity * factorToUsd
            val costUsd = h.averagePrice * h.quantity * factorToUsd
            equityCryptoValueUsd += valueUsd
            equityCryptoCostUsd += costUsd

            val avgDisplay = if (isIdx) idrToDisplay(h.averagePrice) else usdToDisplay(h.averagePrice)
            val liveDisplay = if (isIdx) idrToDisplay(liveNative) else usdToDisplay(liveNative)
            val costDisplay = usdToDisplay(costUsd)
            val valueDisplay = usdToDisplay(valueUsd)
            val pnlDisplay = valueDisplay - costDisplay
            val pnlPct = if (costDisplay > 0.0) (pnlDisplay / costDisplay) * 100.0 else 0.0
            val dayChangePct = snap?.changePercent?.takeIf { it.isFinite() } ?: 0.0

            RawHoldingValuation(
                holding = h,
                avgDisplay = avgDisplay,
                liveDisplay = liveDisplay,
                costDisplay = costDisplay,
                valueDisplay = valueDisplay,
                pnlDisplay = pnlDisplay,
                pnlPct = pnlPct,
                dayChangePct = dayChangePct
            )
        }

        val goldValueUsd = if (goldSummary.totalCurrentValueIdr > 0.0) goldSummary.totalCurrentValueIdr / safeRate else 0.0
        val goldCostUsd = if (goldSummary.totalCostBasisIdr > 0.0) goldSummary.totalCostBasisIdr / safeRate else 0.0
        val totalWealthUsd = equityCryptoValueUsd + goldValueUsd
        val totalCostUsd = equityCryptoCostUsd + goldCostUsd

        val totalWealthDisplay = usdToDisplay(totalWealthUsd)
        val totalCostDisplay = usdToDisplay(totalCostUsd)
        val totalPnlDisplay = totalWealthDisplay - totalCostDisplay
        val totalPnlPct = if (totalCostDisplay > 0.0) (totalPnlDisplay / totalCostDisplay) * 100.0 else 0.0

        val holdingRows = rawHoldings
            .sortedByDescending { it.valueDisplay }
            .map { r ->
                val weightPct = if (totalWealthDisplay > 0.0) (r.valueDisplay / totalWealthDisplay) * 100.0 else 0.0
                PortfolioHoldingExportRow(
                    symbol = r.holding.symbol,
                    displayName = r.holding.displayName.ifBlank { r.holding.symbol },
                    category = formatCategoryLabel(r.holding.category, isId),
                    exchange = r.holding.exchange,
                    quantity = r.holding.quantity,
                    avgPriceDisplay = r.avgDisplay,
                    currentPriceDisplay = r.liveDisplay,
                    costBasisDisplay = r.costDisplay,
                    marketValueDisplay = r.valueDisplay,
                    unrealizedPnlDisplay = r.pnlDisplay,
                    unrealizedPnlPct = r.pnlPct,
                    allocationWeightPct = weightPct,
                    dayChangePct = r.dayChangePct,
                    notes = r.holding.notes.orEmpty().trim()
                )
            }

        val goldRows = goldSummary.positions
            .sortedByDescending { it.currentPortfolioValueIdr }
            .map { pos ->
                GoldHoldingExportRow(
                    label = pos.entity.label.ifBlank {
                        if (isId) pos.provider.displayNameId else pos.provider.displayNameEn
                    },
                    categoryLabel = if (isId) pos.category.shortBadgeId else pos.category.shortBadgeEn,
                    providerLabel = if (isId) pos.provider.displayNameId else pos.provider.displayNameEn,
                    grams = pos.grams,
                    avgBuyPerGramIdr = pos.avgBuyPricePerGramIdr,
                    marketPricePerGramIdr = pos.currentReferencePricePerGramIdr,
                    buybackPricePerGramIdr = pos.estimatedBuybackPricePerGramIdr,
                    costBasisDisplay = idrToDisplay(pos.totalCostBasisIdr),
                    marketValueDisplay = idrToDisplay(pos.currentPortfolioValueIdr),
                    buybackValueDisplay = idrToDisplay(pos.estimatedBuybackValueIdr),
                    unrealizedMarketPnlDisplay = idrToDisplay(pos.unrealizedMarketPnlIdr),
                    unrealizedMarketPnlPct = pos.unrealizedMarketPnlPct,
                    spreadPct = pos.effectiveSpreadPct,
                    notes = pos.entity.notes.orEmpty().trim()
                )
            }

        val quantExport = quantRiskReport?.let { q ->
            QuantRiskExportSummary(
                annualizedVolPct = q.annualizedPortfolioVolPct,
                var95Pct = q.monteCarlo.var95Pct,
                var99Pct = q.monteCarlo.var99Pct,
                cvar95Pct = q.monteCarlo.cvar95Pct,
                diversificationScore = q.correlationMatrix.diversificationScore,
                analyzedAssets = q.analyzedAssetCount,
                horizonDays = q.monteCarlo.horizonDays
            )
        }

        val portfolioSummary = PortfolioSummaryExport(
            totalWealthDisplay = totalWealthDisplay,
            totalCostBasisDisplay = totalCostDisplay,
            totalUnrealizedPnlDisplay = totalPnlDisplay,
            totalUnrealizedPnlPct = totalPnlPct,
            equityCryptoValueDisplay = usdToDisplay(equityCryptoValueUsd),
            goldMarketValueDisplay = idrToDisplay(goldSummary.totalCurrentValueIdr),
            goldBuybackValueDisplay = idrToDisplay(goldSummary.totalEstimatedBuybackValueIdr),
            totalGoldGrams = goldSummary.totalGrams,
            holdings = holdingRows,
            goldHoldings = goldRows,
            quantRisk = quantExport
        )

        // 2. Trade History & Predictions
        val tradeRows = journalEntries
            .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            .map { entry ->
                val isClosed = entry.status.equals("CLOSED", ignoreCase = true)
                val livePrice = snapshots[entry.tvSymbol]?.lastPrice?.takeIf { it.isFinite() && it > 0.0 }
                val effectiveExit = if (isClosed) entry.exitPrice else livePrice
                val computedPnlPct = if (isClosed) {
                    entry.pnlPercent
                } else if (effectiveExit != null && entry.entryPrice > 0.0) {
                    TradingJournalAnalyticsEngine.computePnlPercent(
                        direction = entry.direction,
                        entryPrice = entry.entryPrice,
                        exitPrice = effectiveExit
                    )
                } else {
                    entry.pnlPercent
                }
                val psychTag = TradePsychologyTag.fromRaw(entry.psychologyTag)
                TradeHistoryExportRow(
                    timestampMillis = entry.createdAt?.toDate()?.time ?: generatedAtMillis,
                    symbol = entry.symbol,
                    direction = entry.direction.uppercase(),
                    status = entry.status.uppercase(),
                    quantity = entry.quantity,
                    entryPrice = entry.entryPrice,
                    exitOrCurrentPrice = effectiveExit,
                    pnlPct = computedPnlPct,
                    psychologyTag = if (isId) psychTag.labelId else psychTag.labelEn,
                    appSignalAtEntry = entry.appSignalAtEntry,
                    appScoreAtEntry = entry.appScoreAtEntry,
                    followedAppSignal = entry.followedAppSignal,
                    entryReason = entry.entryReason.trim(),
                    exitReason = entry.exitReason.orEmpty().trim()
                )
            }

        val predictionRows = pricePredictions
            .sortedByDescending { it.createdAtMillis }
            .map { pred ->
                PredictionExportRow(
                    timestampMillis = pred.createdAtMillis,
                    symbol = pred.symbol,
                    direction = pred.predictedDirection.name,
                    confidencePct = pred.confidencePct,
                    startPrice = pred.startPrice,
                    evaluatedPrice = pred.evaluatedPrice,
                    actualMovePct = pred.actualMovePct,
                    wasAccurate = pred.wasAccurate,
                    appSignal = pred.appSignalAtPrediction,
                    rationale = pred.rationale.trim()
                )
            }

        val tradeHistory = TradeHistorySummaryExport(
            totalTrades = journalAnalytics.totalTrades,
            openTrades = journalAnalytics.openTrades,
            closedTrades = journalAnalytics.closedTrades,
            winRatePct = journalAnalytics.overallWinRatePct,
            avgPnlPct = journalAnalytics.avgPnlPct,
            profitFactor = journalAnalytics.profitFactor,
            disciplineScore = journalAnalytics.disciplineScore,
            followedSignalWinRatePct = journalAnalytics.followedSignalWinRatePct,
            trades = tradeRows,
            predictions = predictionRows
        )

        // 3. Technical Indicator Logs (prioritize holdings -> watchlist -> active market snapshots with OHLC candles)
        val prioritySymbols = LinkedHashSet<String>().apply {
            holdings.forEach { add(it.tvSymbol) }
            watchlist.forEach { add(it.tvSymbol) }
            snapshots.keys.forEach { add(it) }
        }

        val indicatorRows = ArrayList<TechnicalIndicatorExportRow>()
        for (tvSym in prioritySymbols) {
            if (indicatorRows.size >= MAX_TECHNICAL_ASSETS) break
            val snap = snapshots[tvSym] ?: continue
            val candles = snap.dailyCandles
            if (candles.size < 14) continue
            val analysis = runCatching {
                TechnicalEngine.analyzeTechnicals(
                    symbol = snap.asset.symbol,
                    candles = candles,
                    mode = StrategyMode.TRADING,
                    category = snap.asset.category,
                    language = language
                )
            }.getOrNull() ?: continue

            val ind = analysis.indicators
            val lv = analysis.levels
            val plan = analysis.tradingPlan
            indicatorRows.add(
                TechnicalIndicatorExportRow(
                    symbol = analysis.symbol,
                    displayName = snap.asset.displayName.ifBlank { analysis.symbol },
                    category = formatCategoryLabel(analysis.category.name, isId),
                    lastPrice = analysis.lastPrice,
                    changePercent = analysis.priceChangePercent,
                    decision = analysis.decision.name,
                    decisionLabel = analysis.decisionLabel,
                    totalScore = analysis.totalScore,
                    marketRegime = ind.marketRegime.name,
                    rsi14 = ind.rsi14,
                    macdLine = ind.macdLine,
                    macdSignal = ind.macdSignal,
                    macdHistogram = ind.macdHistogram,
                    ema20 = ind.ema20,
                    ema50 = ind.ema50,
                    sma200 = ind.sma200,
                    adx14 = ind.adx14,
                    atr14 = ind.atr14,
                    bbUpper = ind.bbUpper,
                    bbLower = ind.bbLower,
                    support = lv.support,
                    resistance = lv.resistance,
                    entryZoneLow = plan.entryLow,
                    entryZoneHigh = plan.entryHigh,
                    stopLoss = plan.stopLoss,
                    tp1 = plan.tp1,
                    tp2 = plan.tp2,
                    riskRewardRatio = plan.rrr,
                    candlestickPattern = ind.candlestickPattern,
                    chartPattern = ind.chartPattern
                )
            )
        }

        // 4. Execution & Technical Process Logs
        val prioritizedLogs = processLogs
            .sortedWith(
                compareByDescending<AppProcessLogEntry> { it.category == ProcessLogCategory.TECHNICAL }
                    .thenByDescending { it.timestampMillis }
            )
            .take(MAX_PROCESS_LOGS)
            .map { log ->
                EngineProcessLogExportRow(
                    timestampMillis = log.timestampMillis,
                    category = if (isId) log.category.labelId else log.category.labelEn,
                    severity = log.severity.badge,
                    algorithmName = log.algorithmName,
                    stageFlow = log.stageFlow,
                    message = log.message,
                    actionTaken = log.actionTaken.orEmpty(),
                    durationMs = log.durationMs
                )
            }

        return TradePulseExportSnapshot(
            generatedAtMillis = generatedAtMillis,
            language = language,
            currency = currency,
            usdToIdrRate = safeRate,
            portfolioSummary = portfolioSummary,
            tradeHistory = tradeHistory,
            technicalIndicators = indicatorRows,
            processLogs = prioritizedLogs
        )
    }

    private fun formatCategoryLabel(rawCategory: String, isId: Boolean): String {
        return when (rawCategory) {
            AssetCategory.US_STOCK.name -> if (isId) "Saham AS" else "US Stock"
            AssetCategory.IDX_STOCK.name -> if (isId) "Saham IDX" else "IDX Stock"
            AssetCategory.CRYPTO.name -> if (isId) "Kripto" else "Crypto"
            AssetCategory.FUTURES.name -> if (isId) "Komoditas / Berjangka" else "Commodity / Futures"
            AssetCategory.INDEX.name -> if (isId) "Indeks" else "Index"
            AssetCategory.FOREX.name -> "Forex"
            else -> rawCategory.replace('_', ' ')
        }
    }

    internal fun formatNumber(value: Double, decimals: Int = 2): String {
        if (!value.isFinite()) return "0"
        val clean = if (abs(value) < 1e-12) 0.0 else value
        return String.format(java.util.Locale.US, "%.${decimals}f", clean)
    }
}
