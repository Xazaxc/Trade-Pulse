package com.example.domain

import com.example.data.AssetCategory
import com.example.data.MarketAssetSnapshot
import com.example.data.PortfolioHolding
import com.example.data.ResolvedAsset
import com.example.data.WatchlistItem
import java.util.Calendar
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

enum class HeatmapColorMode {
    RELATIVE_TO_PORTFOLIO,
    ABSOLUTE_CHANGE
}

enum class HeatmapTimeframe(val label: String) {
    D1("1D"),
    W1("1W"),
    M1("1M"),
    YTD("YTD")
}

enum class HeatmapSectorCluster(
    val labelId: String,
    val labelEn: String,
    val sortOrder: Int
) {
    US_TECH_GLOBAL("Saham AS & Global", "US & Global", 0),
    IDX_EQUITIES("Saham IDX", "IDX Stocks", 1),
    CRYPTO("Kripto", "Crypto", 2),
    COMMODITIES("Emas & Komoditas", "Gold & Commodities", 3),
    MACRO_FX("Indeks & Forex", "Indices & FX", 4);

    companion object {
        fun fromCategory(category: AssetCategory): HeatmapSectorCluster = when (category) {
            AssetCategory.US_STOCK -> US_TECH_GLOBAL
            AssetCategory.IDX_STOCK -> IDX_EQUITIES
            AssetCategory.CRYPTO -> CRYPTO
            AssetCategory.FUTURES -> COMMODITIES
            AssetCategory.INDEX, AssetCategory.FOREX -> MACRO_FX
        }
    }
}

data class HeatmapTileInput(
    val asset: ResolvedAsset,
    val rawChangePct: Double,
    val benchmarkChangePct: Double,
    val relativeChangePct: Double,
    val weightValue: Double,
    val portfolioValueUsd: Double,
    val isInPortfolio: Boolean,
    val hasLivePrice: Boolean,
    val volumeOrVolatilityDepth: Float = 0.5f,
    val volatilityPct: Double = 0.0,
    val sectorCluster: HeatmapSectorCluster = HeatmapSectorCluster.fromCategory(asset.category),
    val timeframe: HeatmapTimeframe = HeatmapTimeframe.D1,
    val correlationWithTopHolding: Double = 0.0,
    val topHoldingSymbol: String = "",
    val isHighCorrelation: Boolean = false
)

data class HeatmapTileRect(
    val item: HeatmapTileInput,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float
)

data class HeatmapClusterGroupRect(
    val cluster: HeatmapSectorCluster,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val aggregateChangePct: Double,
    val tiles: List<HeatmapTileRect>
)

data class WatchlistHeatmapModel(
    val benchmarkChangePct: Double,
    val isPortfolioBenchmark: Boolean,
    val outperformCount: Int,
    val underperformCount: Int,
    val inlineCount: Int,
    val maxAbsSpreadPct: Double,
    val tiles: List<HeatmapTileInput>,
    val timeframe: HeatmapTimeframe = HeatmapTimeframe.D1,
    val topHoldingSymbol: String = "",
    val highCorrelationCount: Int = 0
)

/**
 * Deterministic Squarified Treemap & Relative-Performance Heatmap Engine.
 * Uses the Bruls-Huizing-van Wijk squarification algorithm (the layout math behind D3 treemapSquarify),
 * supports multi-timeframe performance morphing, sector cluster subdivision, and Pearson correlation
 * concentration detection against the largest portfolio holding.
 */
object WatchlistHeatmapEngine {

    private const val NEUTRAL_BAND_PCT = 0.05
    private const val HIGH_CORRELATION_THRESHOLD = 0.65

    fun computeTimeframeChangePct(
        category: AssetCategory,
        snapshot: MarketAssetSnapshot?,
        timeframe: HeatmapTimeframe
    ): Double {
        if (snapshot == null) return 0.0
        val dailyChange = snapshot.changePercent.takeIf { it.isFinite() } ?: 0.0
        if (timeframe == HeatmapTimeframe.D1) return dailyChange

        val candles = snapshot.dailyCandles
            .filter { it.close.isFinite() && it.close > 0.0 }
            .sortedBy { it.timestampMillis }
        val currentPrice = snapshot.lastPrice.takeIf { it.isFinite() && it > 0.0 }
            ?: candles.lastOrNull()?.close
            ?: return dailyChange
        if (candles.size < 2) return dailyChange

        val basePrice = when (timeframe) {
            HeatmapTimeframe.D1 -> return dailyChange
            HeatmapTimeframe.W1 -> {
                val barsBack = if (category == AssetCategory.CRYPTO) 7 else 5
                val idx = (candles.size - 1 - barsBack).coerceAtLeast(0)
                candles[idx].close
            }
            HeatmapTimeframe.M1 -> {
                val barsBack = if (category == AssetCategory.CRYPTO) 30 else 21
                val idx = (candles.size - 1 - barsBack).coerceAtLeast(0)
                candles[idx].close
            }
            HeatmapTimeframe.YTD -> {
                val latestTs = candles.last().timestampMillis
                val latestYear = Calendar.getInstance().apply { timeInMillis = latestTs }.get(Calendar.YEAR)
                val firstOfYear = candles.firstOrNull { candle ->
                    candle.timestampMillis > 0L &&
                        Calendar.getInstance().apply { timeInMillis = candle.timestampMillis }.get(Calendar.YEAR) == latestYear
                } ?: candles.first()
                firstOfYear.open.takeIf { it.isFinite() && it > 0.0 } ?: firstOfYear.close
            }
        }
        return if (basePrice > 0.0 && basePrice.isFinite()) {
            ((currentPrice - basePrice) / basePrice) * 100.0
        } else {
            dailyChange
        }
    }

    fun computePearsonCorrelation(
        seriesA: List<Double>,
        seriesB: List<Double>
    ): Double {
        val n = min(seriesA.size, seriesB.size)
        if (n < 6) return 0.0
        val a = seriesA.takeLast(n)
        val b = seriesB.takeLast(n)
        val meanA = a.average()
        val meanB = b.average()
        var num = 0.0
        var sumSqA = 0.0
        var sumSqB = 0.0
        for (i in 0 until n) {
            val da = a[i] - meanA
            val db = b[i] - meanB
            num += da * db
            sumSqA += da * da
            sumSqB += db * db
        }
        val denom = sqrt(sumSqA * sumSqB)
        if (denom <= 1e-12 || !denom.isFinite()) return 0.0
        return (num / denom).coerceIn(-1.0, 1.0)
    }

    private fun extractDailyReturns(snapshot: MarketAssetSnapshot?): List<Double> {
        val candles = snapshot?.dailyCandles
            ?.filter { it.close.isFinite() && it.close > 0.0 }
            ?.sortedBy { it.timestampMillis }
            ?.takeLast(30)
            .orEmpty()
        if (candles.size < 2) return emptyList()
        val returns = ArrayList<Double>(candles.size - 1)
        for (i in 1 until candles.size) {
            val prev = candles[i - 1].close
            val cur = candles[i].close
            if (prev > 0.0) {
                returns.add((cur - prev) / prev)
            }
        }
        return returns
    }

    fun buildHeatmapModel(
        watchlist: List<WatchlistItem>,
        holdings: List<PortfolioHolding>,
        snapshots: Map<String, MarketAssetSnapshot>,
        usdToIdrRate: Double,
        colorMode: HeatmapColorMode = HeatmapColorMode.RELATIVE_TO_PORTFOLIO,
        timeframe: HeatmapTimeframe = HeatmapTimeframe.D1
    ): WatchlistHeatmapModel {
        if (watchlist.isEmpty()) {
            return WatchlistHeatmapModel(
                benchmarkChangePct = 0.0,
                isPortfolioBenchmark = false,
                outperformCount = 0,
                underperformCount = 0,
                inlineCount = 0,
                maxAbsSpreadPct = 1.0,
                tiles = emptyList(),
                timeframe = timeframe
            )
        }

        val safeRate = if (usdToIdrRate.isFinite() && usdToIdrRate > 100.0) usdToIdrRate else 16_350.0

        // Value-weighted portfolio change components per tvSymbol
        val holdingValueBySymbol = mutableMapOf<String, Double>()
        val holdingWeightedDeltaBySymbol = mutableMapOf<String, Double>()
        val holdingShortSymbolByTv = mutableMapOf<String, String>()
        var totalPortfolioUsd = 0.0
        var totalPortfolioWeightedDelta = 0.0

        holdings.forEach { holding ->
            val snap = snapshots[holding.tvSymbol]
            val liveNative = snap?.lastPrice?.takeIf { it.isFinite() && it > 0.0 } ?: holding.averagePrice
            val isIdx = holding.category == AssetCategory.IDX_STOCK.name
            val factorToUsd = if (isIdx) 1.0 / safeRate else 1.0
            val valUsd = (liveNative * holding.quantity * factorToUsd).coerceAtLeast(0.0)
            val category = runCatching { AssetCategory.valueOf(holding.category) }.getOrDefault(AssetCategory.US_STOCK)
            val chgPct = computeTimeframeChangePct(category, snap, timeframe)

            holdingValueBySymbol[holding.tvSymbol] = (holdingValueBySymbol[holding.tvSymbol] ?: 0.0) + valUsd
            holdingWeightedDeltaBySymbol[holding.tvSymbol] =
                (holdingWeightedDeltaBySymbol[holding.tvSymbol] ?: 0.0) + (valUsd * chgPct)
            holdingShortSymbolByTv[holding.tvSymbol] = holding.symbol
            totalPortfolioUsd += valUsd
            totalPortfolioWeightedDelta += valUsd * chgPct
        }

        val topHoldingEntry = holdingValueBySymbol.maxByOrNull { it.value }
        val topHoldingTvSymbol = topHoldingEntry?.key
        val topHoldingShortSymbol = topHoldingTvSymbol?.let { holdingShortSymbolByTv[it].orEmpty() }.orEmpty()
        val topHoldingReturns = topHoldingTvSymbol?.let { extractDailyReturns(snapshots[it]) }.orEmpty()

        val distinctWatchlist = watchlist.distinctBy { it.tvSymbol }

        val hasPortfolioBenchmark = holdings.isNotEmpty() && totalPortfolioUsd > 0.0
        val overallPortfolioAvgPct = if (hasPortfolioBenchmark) {
            totalPortfolioWeightedDelta / totalPortfolioUsd
        } else {
            val validChanges = distinctWatchlist.mapNotNull { item ->
                val resolved = item.toResolvedAsset()
                val snap = snapshots[resolved.tvSymbol] ?: snapshots[item.tvSymbol]
                snap?.let { computeTimeframeChangePct(resolved.category, it, timeframe) }
            }
            if (validChanges.isNotEmpty()) validChanges.average() else 0.0
        }

        // Precompute distinct watchlist total for leave-one-out fallback when portfolio is empty
        val watchlistChangeSum = distinctWatchlist.sumOf { item ->
            val resolved = item.toResolvedAsset()
            val snap = snapshots[resolved.tvSymbol] ?: snapshots[item.tvSymbol]
            computeTimeframeChangePct(resolved.category, snap, timeframe)
        }

        val maxHoldingUsd = holdingValueBySymbol.values.maxOrNull()?.coerceAtLeast(1.0) ?: 1.0

        val tiles = distinctWatchlist.map { item ->
            val resolved = item.toResolvedAsset()
            val snap = snapshots[resolved.tvSymbol] ?: snapshots[item.tvSymbol]
            val hasLive = snap != null && snap.lastPrice > 0.0
            val rawChange = computeTimeframeChangePct(resolved.category, snap, timeframe)

            val holdingUsd = holdingValueBySymbol[resolved.tvSymbol] ?: 0.0
            val isInPortfolio = holdingUsd > 0.0

            // Leave-one-out benchmark: compare asset against "the rest of the portfolio"
            val assetBenchmarkPct = when {
                hasPortfolioBenchmark && isInPortfolio -> {
                    val restUsd = totalPortfolioUsd - holdingUsd
                    if (restUsd > 0.0001) {
                        val restWeighted = totalPortfolioWeightedDelta - (holdingWeightedDeltaBySymbol[resolved.tvSymbol] ?: 0.0)
                        restWeighted / restUsd
                    } else {
                        overallPortfolioAvgPct
                    }
                }
                hasPortfolioBenchmark -> overallPortfolioAvgPct
                distinctWatchlist.size > 1 -> {
                    (watchlistChangeSum - rawChange) / (distinctWatchlist.size - 1).toDouble()
                }
                else -> 0.0
            }

            val relativeSpread = rawChange - assetBenchmarkPct
            val metricForSize = if (colorMode == HeatmapColorMode.RELATIVE_TO_PORTFOLIO) {
                abs(relativeSpread)
            } else {
                abs(rawChange)
            }
            val holdingBoost = if (isInPortfolio) 0.75 + (holdingUsd / maxHoldingUsd) * 1.15 else 0.0
            val tileWeight = (1.0 + holdingBoost + (metricForSize * 0.35).coerceAtMost(1.8))
                .coerceAtLeast(0.85)

            val recentCandles = snap?.dailyCandles?.takeLast(14).orEmpty()
            val avgRangePct = if (recentCandles.isNotEmpty()) {
                recentCandles.mapNotNull { c ->
                    if (c.close > 0.0 && c.high >= c.low) ((c.high - c.low) / c.close) * 100.0 else null
                }.takeIf { it.isNotEmpty() }?.average() ?: (abs(rawChange) * 1.25)
            } else {
                abs(rawChange) * 1.25 + if (isInPortfolio) 0.8 else 0.0
            }
            val lastVol = recentCandles.lastOrNull()?.volume?.toDouble() ?: 0.0
            val volFactor = if (lastVol > 0.0) kotlin.math.ln(1.0 + lastVol) / 22.0 else 0.0
            val portfolioDepthBoost = if (isInPortfolio) 0.15 else 0.0
            val depthNormalized = ((avgRangePct / 6.0) * 0.65 + (volFactor.coerceIn(0.0, 1.0)) * 0.35 + portfolioDepthBoost)
                .toFloat()
                .coerceIn(0.25f, 1.0f)

            val corrWithTop = when {
                topHoldingTvSymbol == null -> 0.0
                resolved.tvSymbol == topHoldingTvSymbol -> 1.0
                else -> computePearsonCorrelation(extractDailyReturns(snap), topHoldingReturns)
            }
            val highCorr = topHoldingTvSymbol != null &&
                resolved.tvSymbol != topHoldingTvSymbol &&
                corrWithTop >= HIGH_CORRELATION_THRESHOLD

            HeatmapTileInput(
                asset = resolved,
                rawChangePct = rawChange,
                benchmarkChangePct = assetBenchmarkPct,
                relativeChangePct = relativeSpread,
                weightValue = tileWeight,
                portfolioValueUsd = holdingUsd,
                isInPortfolio = isInPortfolio,
                hasLivePrice = hasLive,
                volumeOrVolatilityDepth = depthNormalized,
                volatilityPct = avgRangePct,
                sectorCluster = HeatmapSectorCluster.fromCategory(resolved.category),
                timeframe = timeframe,
                correlationWithTopHolding = corrWithTop,
                topHoldingSymbol = topHoldingShortSymbol,
                isHighCorrelation = highCorr
            )
        }

        val activeSpreads = tiles.map {
            if (colorMode == HeatmapColorMode.RELATIVE_TO_PORTFOLIO) it.relativeChangePct else it.rawChangePct
        }
        val outperform = activeSpreads.count { it > NEUTRAL_BAND_PCT }
        val underperform = activeSpreads.count { it < -NEUTRAL_BAND_PCT }
        val inline = tiles.size - outperform - underperform
        val maxAbsSpread = activeSpreads.maxOfOrNull { abs(it) }?.coerceAtLeast(0.5) ?: 1.0

        return WatchlistHeatmapModel(
            benchmarkChangePct = overallPortfolioAvgPct,
            isPortfolioBenchmark = hasPortfolioBenchmark,
            outperformCount = outperform,
            underperformCount = underperform,
            inlineCount = inline,
            maxAbsSpreadPct = maxAbsSpread,
            tiles = tiles,
            timeframe = timeframe,
            topHoldingSymbol = topHoldingShortSymbol,
            highCorrelationCount = tiles.count { it.isHighCorrelation }
        )
    }

    /**
     * Subdivides the treemap into Sector / Asset-Class clusters first, reserving a compact header bar
     * and thin glass container padding per cluster before squarifying child tiles inside each cluster.
     */
    fun computeClusteredLayout(
        items: List<HeatmapTileInput>,
        width: Float,
        height: Float,
        colorMode: HeatmapColorMode = HeatmapColorMode.RELATIVE_TO_PORTFOLIO
    ): List<HeatmapClusterGroupRect> {
        if (items.isEmpty() || width <= 0f || height <= 0f) return emptyList()

        val grouped = items.groupBy { it.sectorCluster }
        val clusterList = grouped.entries
            .sortedBy { it.key.sortOrder }
            .map { (cluster, clusterItems) ->
                val representative = clusterItems.first().copy(
                    weightValue = clusterItems.sumOf { it.weightValue.coerceAtLeast(0.01) }
                )
                Triple(cluster, clusterItems, representative)
            }

        val clusterReps = clusterList.map { it.third }
        val outerRects = computeSquarifiedLayout(clusterReps, width, height)

        return outerRects.mapNotNull { outer ->
            val match = clusterList.firstOrNull { it.first == outer.item.sectorCluster } ?: return@mapNotNull null
            val cluster = match.first
            val clusterItems = match.second
            val containerPad = if (clusterList.size > 1) 2.5f else 0f
            val boxX = outer.x + containerPad
            val boxY = outer.y + containerPad
            val boxW = (outer.width - containerPad * 2f).coerceAtLeast(1f)
            val boxH = (outer.height - containerPad * 2f).coerceAtLeast(1f)

            val headerHeight = if (boxH >= 54f && boxW >= 64f) 22f else 0f
            val innerPad = 2.5f
            val innerW = (boxW - innerPad * 2f).coerceAtLeast(1f)
            val innerH = (boxH - headerHeight - innerPad * 2f).coerceAtLeast(1f)

            val childRects = computeSquarifiedLayout(clusterItems, innerW, innerH).map { child ->
                child.copy(
                    x = boxX + innerPad + child.x,
                    y = boxY + headerHeight + innerPad + child.y
                )
            }

            val totalWeight = clusterItems.sumOf { it.weightValue.coerceAtLeast(0.01) }
            val aggregateChange = if (totalWeight > 0.0) {
                clusterItems.sumOf { item ->
                    val delta = if (colorMode == HeatmapColorMode.RELATIVE_TO_PORTFOLIO) {
                        item.relativeChangePct
                    } else {
                        item.rawChangePct
                    }
                    delta * item.weightValue
                } / totalWeight
            } else 0.0

            HeatmapClusterGroupRect(
                cluster = cluster,
                x = boxX,
                y = boxY,
                width = boxW,
                height = boxH,
                aggregateChangePct = aggregateChange,
                tiles = childRects
            )
        }
    }

    /**
     * Bruls-Huizing-van Wijk Squarified Treemap layout solver.
     * Partitions [items] into non-overlapping rectangles covering [width] x [height].
     */
    fun computeSquarifiedLayout(
        items: List<HeatmapTileInput>,
        width: Float,
        height: Float
    ): List<HeatmapTileRect> {
        if (items.isEmpty() || width <= 0f || height <= 0f) return emptyList()

        val sorted = items.sortedByDescending { it.weightValue }
        val totalWeight = sorted.sumOf { it.weightValue.coerceAtLeast(0.01) }
        val totalArea = (width * height).toDouble()
        val scaledAreas = sorted.map { item ->
            item to ((item.weightValue.coerceAtLeast(0.01) / totalWeight) * totalArea)
        }

        val results = ArrayList<HeatmapTileRect>(sorted.size)
        squarify(
            remaining = scaledAreas,
            currentRow = emptyList(),
            rect = RectBox(0f, 0f, width, height),
            out = results
        )
        return results
    }

    private data class RectBox(
        val x: Float,
        val y: Float,
        val w: Float,
        val h: Float
    ) {
        val shorterSide: Float get() = min(w, h)
    }

    private fun squarify(
        remaining: List<Pair<HeatmapTileInput, Double>>,
        currentRow: List<Pair<HeatmapTileInput, Double>>,
        rect: RectBox,
        out: MutableList<HeatmapTileRect>
    ) {
        if (remaining.isEmpty()) {
            if (currentRow.isNotEmpty()) {
                layoutRow(currentRow, rect, out)
            }
            return
        }

        val next = remaining.first()
        val side = rect.shorterSide.coerceAtLeast(1f)
        if (currentRow.isEmpty()) {
            squarify(remaining.drop(1), listOf(next), rect, out)
            return
        }

        val candidateRow = currentRow + next
        if (worstAspectRatio(candidateRow, side) <= worstAspectRatio(currentRow, side)) {
            squarify(remaining.drop(1), candidateRow, rect, out)
        } else {
            val nextRect = layoutRow(currentRow, rect, out)
            squarify(remaining, emptyList(), nextRect, out)
        }
    }

    private fun worstAspectRatio(
        row: List<Pair<HeatmapTileInput, Double>>,
        sideLength: Float
    ): Double {
        if (row.isEmpty()) return Double.MAX_VALUE
        val sum = row.sumOf { it.second }.coerceAtLeast(1e-6)
        val minArea = row.minOf { it.second }.coerceAtLeast(1e-6)
        val maxArea = row.maxOf { it.second }.coerceAtLeast(1e-6)
        val s2 = sideLength.toDouble() * sideLength.toDouble()
        val r1 = (s2 * maxArea) / (sum * sum)
        val r2 = (sum * sum) / (s2 * minArea)
        return max(r1, r2)
    }

    private fun layoutRow(
        row: List<Pair<HeatmapTileInput, Double>>,
        rect: RectBox,
        out: MutableList<HeatmapTileRect>
    ): RectBox {
        val rowArea = row.sumOf { it.second }.toFloat().coerceAtLeast(0.01f)
        val horizontalSlice = rect.w >= rect.h

        if (horizontalSlice) {
            // Vertical strip on the left side of rect
            val stripWidth = (rowArea / rect.h.coerceAtLeast(1f)).coerceIn(0f, rect.w)
            var curY = rect.y
            row.forEachIndexed { idx, (item, area) ->
                val tileH = if (idx == row.lastIndex) {
                    (rect.y + rect.h - curY).coerceAtLeast(0f)
                } else {
                    (area.toFloat() / stripWidth.coerceAtLeast(1f)).coerceIn(0f, rect.y + rect.h - curY)
                }
                out.add(
                    HeatmapTileRect(
                        item = item,
                        x = rect.x,
                        y = curY,
                        width = stripWidth,
                        height = tileH
                    )
                )
                curY += tileH
            }
            return RectBox(
                x = rect.x + stripWidth,
                y = rect.y,
                w = (rect.w - stripWidth).coerceAtLeast(0f),
                h = rect.h
            )
        } else {
            // Horizontal strip along the top edge of rect
            val stripHeight = (rowArea / rect.w.coerceAtLeast(1f)).coerceIn(0f, rect.h)
            var curX = rect.x
            row.forEachIndexed { idx, (item, area) ->
                val tileW = if (idx == row.lastIndex) {
                    (rect.x + rect.w - curX).coerceAtLeast(0f)
                } else {
                    (area.toFloat() / stripHeight.coerceAtLeast(1f)).coerceIn(0f, rect.x + rect.w - curX)
                }
                out.add(
                    HeatmapTileRect(
                        item = item,
                        x = curX,
                        y = rect.y,
                        width = tileW,
                        height = stripHeight
                    )
                )
                curX += tileW
            }
            return RectBox(
                x = rect.x,
                y = rect.y + stripHeight,
                w = rect.w,
                h = (rect.h - stripHeight).coerceAtLeast(0f)
            )
        }
    }
}
