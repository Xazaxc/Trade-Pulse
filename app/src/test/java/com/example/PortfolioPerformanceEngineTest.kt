package com.example

import com.example.data.AssetCategory
import com.example.data.MarketAssetSnapshot
import com.example.data.PortfolioHolding
import com.example.data.SymbolResolver
import com.example.domain.Candle
import com.example.domain.PerformanceTimePeriod
import com.example.domain.PortfolioPerformanceEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class PortfolioPerformanceEngineTest {

    private val dayMs = 86_400_000L
    // Jan 15, 2026 00:00:00 UTC minus 120 days -> ends in 2026 so YTD cleanly splits
    private val endAnchorMs = 1_770_000_000_000L // ~Feb 2026 UTC

    private fun buildDailyCandles(prices: List<Double>): List<Candle> {
        val startMs = endAnchorMs - (prices.size - 1) * dayMs
        return prices.mapIndexed { idx, close ->
            Candle(
                timestampMillis = startMs + idx * dayMs,
                label = "D$idx",
                open = close,
                high = close * 1.01,
                low = close * 0.99,
                close = close,
                volume = 1_000_000L
            )
        }
    }

    @Test
    fun emptyHoldings_returnsNull() {
        val result = PortfolioPerformanceEngine.computeSummary(
            holdings = emptyList(),
            snapshots = emptyMap(),
            usdToIdrRate = 16_350.0,
            period = PerformanceTimePeriod.M3
        )
        assertNull(result)
    }

    @Test
    fun computesPeriodFiltering_gainsLosses_drawdown_winRate_andBars() {
        val nvda = SymbolResolver.POPULAR_ASSETS_INDEX.first { it.symbol == "NVDA" }
        val bbca = SymbolResolver.POPULAR_ASSETS_INDEX.first { it.symbol == "BBCA" }

        // 120 daily closes with initial drop (losses) followed by steady rally (gains)
        val nvdaCloses = (0 until 120).map { i ->
            when {
                i < 40 -> 120.0 + i * 0.2
                i < 70 -> 128.0 - (i - 40) * 0.8 // drawdown phase
                else -> 104.0 + (i - 70) * 1.1   // strong recovery
            }
        }
        val bbcaCloses = (0 until 120).map { i ->
            10_000.0 - i * 10.0 // mild decline in IDR -> top drag
        }

        val holdings = listOf(
            PortfolioHolding(
                id = "h_nvda",
                symbol = nvda.symbol,
                displayName = nvda.displayName,
                tvSymbol = nvda.tvSymbol,
                category = nvda.category.name,
                quantity = 10.0,
                averagePrice = 110.0
            ),
            PortfolioHolding(
                id = "h_bbca",
                symbol = bbca.symbol,
                displayName = bbca.displayName,
                tvSymbol = bbca.tvSymbol,
                category = AssetCategory.IDX_STOCK.name,
                quantity = 1635.0, // ~ $1,000 cost at 10,000 IDR and 16,350 FX
                averagePrice = 10_000.0
            )
        )

        val snapshots = mapOf(
            nvda.tvSymbol to MarketAssetSnapshot(
                asset = nvda,
                lastPrice = nvdaCloses.last(),
                previousClose = nvdaCloses[nvdaCloses.lastIndex - 1],
                changePercent = 1.0,
                sparklineCloses = nvdaCloses.takeLast(5),
                dailyCandles = buildDailyCandles(nvdaCloses)
            ),
            bbca.tvSymbol to MarketAssetSnapshot(
                asset = bbca,
                lastPrice = bbcaCloses.last(),
                previousClose = bbcaCloses[bbcaCloses.lastIndex - 1],
                changePercent = -0.1,
                sparklineCloses = bbcaCloses.takeLast(5),
                dailyCandles = buildDailyCandles(bbcaCloses)
            )
        )

        val summaryAll = PortfolioPerformanceEngine.computeSummary(
            holdings = holdings,
            snapshots = snapshots,
            usdToIdrRate = 16_350.0,
            period = PerformanceTimePeriod.ALL
        )
        assertNotNull(summaryAll)
        summaryAll!!

        val summary1W = PortfolioPerformanceEngine.computeSummary(
            holdings = holdings,
            snapshots = snapshots,
            usdToIdrRate = 16_350.0,
            period = PerformanceTimePeriod.W1
        )!!

        // 1W should inspect significantly fewer points than ALL
        assertTrue(summary1W.points.size < summaryAll.points.size)
        assertTrue(summary1W.points.size in 7..9)
        assertEquals(120, summaryAll.points.size)

        // Cumulative P&L starts at 0.0 and ends at netGainLossUsd
        assertEquals(0.0, summaryAll.points.first().cumulativePnlUsd, 1e-6)
        assertEquals(summaryAll.netGainLossUsd, summaryAll.points.last().cumulativePnlUsd, 1e-6)

        // Aggregated bar deltas sum accurately to total period netGainLossUsd
        val barSum = summaryAll.barPoints.sumOf { it.intervalDeltaUsd }
        assertTrue(abs(barSum - summaryAll.netGainLossUsd) < 1e-4)

        // Both winning and losing sessions + negative drawdown are captured
        assertTrue(summaryAll.winningSessions > 0)
        assertTrue(summaryAll.losingSessions > 0)
        assertTrue(summaryAll.winRatePct in 0.0..100.0)
        assertTrue(summaryAll.maxDrawdownPct < 0.0)
        assertTrue((summaryAll.bestSession?.intervalDeltaUsd ?: 0.0) > 0.0)
        assertTrue((summaryAll.worstSession?.intervalDeltaUsd ?: 0.0) < 0.0)

        // Attribution identifies NVDA as top gainer and BBCA as top drag
        assertEquals("NVDA", summaryAll.topGainer?.asset?.symbol)
        assertEquals("BBCA", summaryAll.topLoser?.asset?.symbol)
    }
}
