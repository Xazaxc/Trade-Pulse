package com.example.domain

import com.example.data.AssetCategory
import com.example.data.MarketAssetSnapshot
import com.example.data.PortfolioHolding
import com.example.data.ResolvedAsset
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

enum class PerformanceTimePeriod(
    val label: String,
    val lookbackDays: Int,
    val fallbackMinPoints: Int
) {
    W1("1W", 7, 7),
    M1("1M", 30, 22),
    M3("3M", 90, 65),
    M6("6M", 180, 120),
    YTD("YTD", -1, 60),
    Y1("1Y", 365, 252),
    ALL("ALL", Int.MAX_VALUE, 365)
}

enum class PerformanceChartMode {
    AREA_CUMULATIVE,
    BAR_INTERVALS
}

data class PerformanceChartPoint(
    val timestampMillis: Long,
    val label: String,
    val portfolioValueUsd: Double,
    val cumulativePnlUsd: Double,
    val cumulativePnlPct: Double,
    val intervalDeltaUsd: Double,
    val intervalDeltaPct: Double
)

data class HoldingPeriodAttribution(
    val holding: PortfolioHolding,
    val asset: ResolvedAsset,
    val startValueUsd: Double,
    val endValueUsd: Double,
    val deltaUsd: Double,
    val deltaPct: Double
)

data class PortfolioPerformanceSummary(
    val period: PerformanceTimePeriod,
    val points: List<PerformanceChartPoint>,
    val barPoints: List<PerformanceChartPoint>,
    val startValueUsd: Double,
    val endValueUsd: Double,
    val totalCostBasisUsd: Double,
    val netGainLossUsd: Double,
    val netReturnPct: Double,
    val unrealizedPnlUsd: Double,
    val unrealizedPnlPct: Double,
    val bestSession: PerformanceChartPoint?,
    val worstSession: PerformanceChartPoint?,
    val winRatePct: Double,
    val winningSessions: Int,
    val losingSessions: Int,
    val maxDrawdownPct: Double,
    val topGainer: HoldingPeriodAttribution?,
    val topLoser: HoldingPeriodAttribution?,
    val isIntradayFallback: Boolean
)

/**
 * Pure Kotlin portfolio historical gains & losses engine (zero synthetic/random data).
 * Computes period-filtered cumulative P&L curves, diverging interval gain/loss bars,
 * win rate, max drawdown, best/worst sessions, and per-holding attribution from real daily candles.
 */
object PortfolioPerformanceEngine {

    private const val DAY_MS = 86_400_000L

    fun computeSummary(
        holdings: List<PortfolioHolding>,
        snapshots: Map<String, MarketAssetSnapshot>,
        usdToIdrRate: Double,
        period: PerformanceTimePeriod
    ): PortfolioPerformanceSummary? {
        if (holdings.isEmpty()) return null
        val safeRate = if (usdToIdrRate.isFinite() && usdToIdrRate > 100.0) usdToIdrRate else 16_350.0

        var totalCostBasisUsd = 0.0
        var currentLiveUsd = 0.0
        val holdingData = holdings.map { h ->
            val safeQty = h.quantity.takeIf { it.isFinite() && it > 0.0 } ?: 0.0
            val safeAvg = h.averagePrice.takeIf { it.isFinite() && it > 0.0 } ?: 0.0
            val factorToUsd = if (h.category == AssetCategory.IDX_STOCK.name) 1.0 / safeRate else 1.0
            val snap = snapshots[h.tvSymbol]
            val liveNative = snap?.lastPrice?.takeIf { it.isFinite() && it > 0.0 } ?: safeAvg
            totalCostBasisUsd += safeAvg * safeQty * factorToUsd
            currentLiveUsd += liveNative * safeQty * factorToUsd

            val candleMap = linkedMapOf<Long, Pair<String, Double>>()
            snap?.dailyCandles.orEmpty().forEach { c ->
                if (c.timestampMillis > 0L && c.close.isFinite() && c.close > 0.0) {
                    val bucket = (c.timestampMillis / DAY_MS) * DAY_MS
                    candleMap[bucket] = c.label to (c.close * factorToUsd)
                }
            }
            Triple(h.copy(quantity = safeQty, averagePrice = safeAvg), liveNative * factorToUsd, candleMap)
        }

        val unrealizedPnlUsd = currentLiveUsd - totalCostBasisUsd
        val unrealizedPnlPct = if (totalCostBasisUsd > 0.0) {
            (unrealizedPnlUsd / totalCostBasisUsd) * 100.0
        } else 0.0

        val allBuckets = holdingData
            .flatMap { it.third.keys }
            .distinct()
            .sorted()

        val dateFormatter = SimpleDateFormat("dd MMM", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }

        if (allBuckets.size >= 2) {
            // Forward-fill each holding's unit USD valuation across the full sorted timeline
            val lastUnitUsd = DoubleArray(holdingData.size) { idx ->
                val (h, _, map) = holdingData[idx]
                val factor = if (h.category == AssetCategory.IDX_STOCK.name) 1.0 / safeRate else 1.0
                map.values.firstOrNull()?.second ?: (h.averagePrice * factor)
            }

            val fullTimelineValues = DoubleArray(allBuckets.size)
            val fullLabels = Array(allBuckets.size) { "" }
            val perHoldingTimelineUsd = Array(holdingData.size) { DoubleArray(allBuckets.size) }

            allBuckets.forEachIndexed { bIdx, bucket ->
                var totalBucketUsd = 0.0
                var labelForBucket = ""
                holdingData.forEachIndexed { hIdx, (h, _, map) ->
                    val entry = map[bucket]
                    if (entry != null) {
                        lastUnitUsd[hIdx] = entry.second
                        if (labelForBucket.isBlank() && entry.first.isNotBlank()) {
                            labelForBucket = entry.first
                        }
                    }
                    val holdingVal = lastUnitUsd[hIdx] * h.quantity
                    perHoldingTimelineUsd[hIdx][bIdx] = holdingVal
                    totalBucketUsd += holdingVal
                }
                fullTimelineValues[bIdx] = totalBucketUsd
                fullLabels[bIdx] = labelForBucket.ifBlank { dateFormatter.format(Date(bucket)) }
            }

            // Strictly sync final bucket with live mark-to-market total
            val lastIdx = allBuckets.lastIndex
            fullTimelineValues[lastIdx] = currentLiveUsd
            holdingData.forEachIndexed { hIdx, (h, liveUnitUsd, _) ->
                perHoldingTimelineUsd[hIdx][lastIdx] = liveUnitUsd * h.quantity
            }

            val startBucketIdx = resolveStartIndex(allBuckets, period)

            val rawPoints = ArrayList<PerformanceChartPoint>(allBuckets.size - startBucketIdx)
            val startValueUsd = fullTimelineValues[startBucketIdx]
            for (i in startBucketIdx until allBuckets.size) {
                val valUsd = fullTimelineValues[i]
                val cumPnl = valUsd - startValueUsd
                val cumPct = if (startValueUsd > 0.0) (cumPnl / startValueUsd) * 100.0 else 0.0
                val deltaUsd = if (i == startBucketIdx) 0.0 else valUsd - fullTimelineValues[i - 1]
                val prevVal = if (i == startBucketIdx) startValueUsd else fullTimelineValues[i - 1]
                val deltaPct = if (i == startBucketIdx || prevVal <= 0.0) 0.0 else (deltaUsd / prevVal) * 100.0

                rawPoints.add(
                    PerformanceChartPoint(
                        timestampMillis = allBuckets[i],
                        label = fullLabels[i],
                        portfolioValueUsd = valUsd,
                        cumulativePnlUsd = cumPnl,
                        cumulativePnlPct = cumPct,
                        intervalDeltaUsd = deltaUsd,
                        intervalDeltaPct = deltaPct
                    )
                )
            }

            val attributions = holdingData.mapIndexed { hIdx, (h, _, _) ->
                val startH = perHoldingTimelineUsd[hIdx][startBucketIdx]
                val endH = perHoldingTimelineUsd[hIdx][lastIdx]
                val delta = endH - startH
                val pct = if (startH > 0.0) (delta / startH) * 100.0 else 0.0
                HoldingPeriodAttribution(
                    holding = h,
                    asset = h.toResolvedAsset(),
                    startValueUsd = startH,
                    endValueUsd = endH,
                    deltaUsd = delta,
                    deltaPct = pct
                )
            }

            return buildSummaryObject(
                period = period,
                points = rawPoints,
                totalCostBasisUsd = totalCostBasisUsd,
                unrealizedPnlUsd = unrealizedPnlUsd,
                unrealizedPnlPct = unrealizedPnlPct,
                attributions = attributions,
                isIntradayFallback = false
            )
        }

        // Intraday sparkline fallback while daily candles hydrate
        val maxSpark = holdings.maxOfOrNull {
            snapshots[it.tvSymbol]?.sparklineCloses.orEmpty().count { p -> p.isFinite() && p > 0.0 }
        } ?: 0
        if (maxSpark >= 2) {
            val count = maxSpark.coerceAtMost(24)
            val now = System.currentTimeMillis()
            val values = DoubleArray(count)
            for (step in 0 until count) {
                var sumUsd = 0.0
                holdingData.forEach { (h, _, _) ->
                    val factorToUsd = if (h.category == AssetCategory.IDX_STOCK.name) 1.0 / safeRate else 1.0
                    val spark = snapshots[h.tvSymbol]?.sparklineCloses.orEmpty().filter { it.isFinite() && it > 0.0 }
                    val priceNative = if (spark.size >= 2) {
                        val idx = ((step.toFloat() / (count - 1).coerceAtLeast(1)) * (spark.size - 1))
                            .roundToInt()
                            .coerceIn(0, spark.lastIndex)
                        spark[idx]
                    } else {
                        snapshots[h.tvSymbol]?.lastPrice?.takeIf { it.isFinite() && it > 0.0 }
                            ?: spark.lastOrNull()
                            ?: h.averagePrice
                    }
                    sumUsd += priceNative * h.quantity * factorToUsd
                }
                values[step] = if (step == count - 1) currentLiveUsd else sumUsd
            }
            val startVal = values.first()
            val points = (0 until count).map { i ->
                val valUsd = values[i]
                val cumPnl = valUsd - startVal
                val cumPct = if (startVal > 0.0) (cumPnl / startVal) * 100.0 else 0.0
                val delta = if (i == 0) 0.0 else valUsd - values[i - 1]
                val deltaPct = if (i == 0 || values[i - 1] <= 0.0) 0.0 else (delta / values[i - 1]) * 100.0
                PerformanceChartPoint(
                    timestampMillis = now - (count - 1 - i) * 900_000L,
                    label = if (i == count - 1) "Live" else "T-${count - 1 - i}",
                    portfolioValueUsd = valUsd,
                    cumulativePnlUsd = cumPnl,
                    cumulativePnlPct = cumPct,
                    intervalDeltaUsd = delta,
                    intervalDeltaPct = deltaPct
                )
            }
            val intradayAttributions = holdingData.map { (h, _, _) ->
                val factorToUsd = if (h.category == AssetCategory.IDX_STOCK.name) 1.0 / safeRate else 1.0
                val spark = snapshots[h.tvSymbol]?.sparklineCloses.orEmpty().filter { it.isFinite() && it > 0.0 }
                val startNative = spark.firstOrNull() ?: h.averagePrice
                val endNative = snapshots[h.tvSymbol]?.lastPrice?.takeIf { it.isFinite() && it > 0.0 }
                    ?: spark.lastOrNull()
                    ?: h.averagePrice
                val startH = startNative * h.quantity * factorToUsd
                val endH = endNative * h.quantity * factorToUsd
                val delta = endH - startH
                HoldingPeriodAttribution(
                    holding = h,
                    asset = h.toResolvedAsset(),
                    startValueUsd = startH,
                    endValueUsd = endH,
                    deltaUsd = delta,
                    deltaPct = if (startH > 0.0) (delta / startH) * 100.0 else 0.0
                )
            }
            return buildSummaryObject(
                period = period,
                points = points,
                totalCostBasisUsd = totalCostBasisUsd,
                unrealizedPnlUsd = unrealizedPnlUsd,
                unrealizedPnlPct = unrealizedPnlPct,
                attributions = intradayAttributions,
                isIntradayFallback = true
            )
        }

        // Minimal 2-point cost basis -> live gain/loss fallback
        val now = System.currentTimeMillis()
        val points = listOf(
            PerformanceChartPoint(
                timestampMillis = now - DAY_MS,
                label = "Cost",
                portfolioValueUsd = totalCostBasisUsd,
                cumulativePnlUsd = 0.0,
                cumulativePnlPct = 0.0,
                intervalDeltaUsd = 0.0,
                intervalDeltaPct = 0.0
            ),
            PerformanceChartPoint(
                timestampMillis = now,
                label = "Live",
                portfolioValueUsd = currentLiveUsd,
                cumulativePnlUsd = unrealizedPnlUsd,
                cumulativePnlPct = unrealizedPnlPct,
                intervalDeltaUsd = unrealizedPnlUsd,
                intervalDeltaPct = unrealizedPnlPct
            )
        )
        val attributions = holdingData.map { (h, _, _) ->
            val factor = if (h.category == AssetCategory.IDX_STOCK.name) 1.0 / safeRate else 1.0
            val liveNative = snapshots[h.tvSymbol]?.lastPrice?.takeIf { it.isFinite() && it > 0.0 } ?: h.averagePrice
            val startH = h.averagePrice * h.quantity * factor
            val endH = liveNative * h.quantity * factor
            val delta = endH - startH
            HoldingPeriodAttribution(
                holding = h,
                asset = h.toResolvedAsset(),
                startValueUsd = startH,
                endValueUsd = endH,
                deltaUsd = delta,
                deltaPct = if (startH > 0.0) (delta / startH) * 100.0 else 0.0
            )
        }
        return buildSummaryObject(
            period = period,
            points = points,
            totalCostBasisUsd = totalCostBasisUsd,
            unrealizedPnlUsd = unrealizedPnlUsd,
            unrealizedPnlPct = unrealizedPnlPct,
            attributions = attributions,
            isIntradayFallback = true
        )
    }

    private fun resolveStartIndex(
        allBuckets: List<Long>,
        period: PerformanceTimePeriod
    ): Int {
        if (allBuckets.size <= 2 || period == PerformanceTimePeriod.ALL) return 0
        val latest = allBuckets.last()
        val cutoffMillis = when (period) {
            PerformanceTimePeriod.YTD -> {
                val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                    timeInMillis = latest
                    set(Calendar.MONTH, Calendar.JANUARY)
                    set(Calendar.DAY_OF_MONTH, 1)
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                cal.timeInMillis
            }
            else -> latest - period.lookbackDays.toLong() * DAY_MS
        }

        val firstInside = allBuckets.indexOfFirst { it >= cutoffMillis }
        val candidate = when {
            firstInside <= 0 -> 0
            else -> (firstInside - 1).coerceAtLeast(0)
        }
        // Guarantee at least 2 points so chart + period return never collapse
        return candidate.coerceAtMost(allBuckets.size - 2)
    }

    private fun buildSummaryObject(
        period: PerformanceTimePeriod,
        points: List<PerformanceChartPoint>,
        totalCostBasisUsd: Double,
        unrealizedPnlUsd: Double,
        unrealizedPnlPct: Double,
        attributions: List<HoldingPeriodAttribution>,
        isIntradayFallback: Boolean
    ): PortfolioPerformanceSummary {
        val startValue = points.first().portfolioValueUsd
        val endValue = points.last().portfolioValueUsd
        val netGainLoss = endValue - startValue
        val netReturnPct = if (startValue > 0.0) (netGainLoss / startValue) * 100.0 else 0.0

        val sessions = if (points.size > 2) points.drop(1) else points.takeLast(1)
        val best = sessions.maxByOrNull { it.intervalDeltaUsd }
        val worst = sessions.minByOrNull { it.intervalDeltaUsd }
        val wins = sessions.count { it.intervalDeltaUsd > 0.0 }
        val losses = sessions.count { it.intervalDeltaUsd < 0.0 }
        val totalActionable = (wins + losses).coerceAtLeast(1)
        val winRate = if (sessions.isEmpty()) 0.0 else (wins.toDouble() / totalActionable) * 100.0

        var runningPeak = points.first().portfolioValueUsd
        var maxDrawdownPct = 0.0
        points.forEach { pt ->
            if (pt.portfolioValueUsd > runningPeak) runningPeak = pt.portfolioValueUsd
            if (runningPeak > 0.0) {
                val dd = ((pt.portfolioValueUsd - runningPeak) / runningPeak) * 100.0
                if (dd < maxDrawdownPct) maxDrawdownPct = dd
            }
        }

        val barPoints = aggregateBars(sessions, maxBars = 22)

        val topGainer = attributions.filter { it.deltaUsd > 0.0 }.maxByOrNull { it.deltaUsd }
        val topLoser = attributions.filter { it.deltaUsd < 0.0 }.minByOrNull { it.deltaUsd }

        return PortfolioPerformanceSummary(
            period = period,
            points = points,
            barPoints = barPoints,
            startValueUsd = startValue,
            endValueUsd = endValue,
            totalCostBasisUsd = totalCostBasisUsd,
            netGainLossUsd = netGainLoss,
            netReturnPct = netReturnPct,
            unrealizedPnlUsd = unrealizedPnlUsd,
            unrealizedPnlPct = unrealizedPnlPct,
            bestSession = best,
            worstSession = worst,
            winRatePct = winRate,
            winningSessions = wins,
            losingSessions = losses,
            maxDrawdownPct = maxDrawdownPct,
            topGainer = topGainer,
            topLoser = topLoser,
            isIntradayFallback = isIntradayFallback
        )
    }

    private fun aggregateBars(
        sessions: List<PerformanceChartPoint>,
        maxBars: Int
    ): List<PerformanceChartPoint> {
        if (sessions.size <= maxBars) return sessions
        val bucketSize = ceil(sessions.size.toDouble() / maxBars).toInt().coerceAtLeast(2)
        return sessions.chunked(bucketSize).map { chunk ->
            val sumDelta = chunk.sumOf { it.intervalDeltaUsd.takeIf { d -> d.isFinite() } ?: 0.0 }
            val firstVal = chunk.first().portfolioValueUsd.takeIf { it.isFinite() } ?: 0.0
            val firstDelta = chunk.first().intervalDeltaUsd.takeIf { it.isFinite() } ?: 0.0
            val startBase = (firstVal - firstDelta).coerceAtLeast(1e-6)
            val deltaPct = ((sumDelta / startBase) * 100.0).takeIf { it.isFinite() } ?: 0.0
            val last = chunk.last()
            val label = if (chunk.size == 1) last.label else "${chunk.first().label}–${last.label}"
            last.copy(
                label = label,
                intervalDeltaUsd = sumDelta,
                intervalDeltaPct = deltaPct
            )
        }
    }
}
