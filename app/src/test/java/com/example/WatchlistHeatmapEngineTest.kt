package com.example

import com.example.data.MarketAssetSnapshot
import com.example.data.PortfolioHolding
import com.example.data.SymbolResolver
import com.example.data.WatchlistItem
import com.example.domain.Candle
import com.example.domain.HeatmapColorMode
import com.example.domain.HeatmapSectorCluster
import com.example.domain.HeatmapTimeframe
import com.example.domain.WatchlistHeatmapEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchlistHeatmapEngineTest {

    private fun snap(symbol: String, price: Double, changePct: Double): Pair<String, MarketAssetSnapshot> {
        val asset = SymbolResolver.POPULAR_ASSETS_INDEX.first { it.symbol == symbol }
        return asset.tvSymbol to MarketAssetSnapshot(
            asset = asset,
            lastPrice = price,
            previousClose = price / (1.0 + changePct / 100.0),
            changePercent = changePct,
            sparklineCloses = listOf(price * 0.99, price),
            dailyCandles = emptyList()
        )
    }

    private fun watch(symbol: String): WatchlistItem {
        val asset = SymbolResolver.POPULAR_ASSETS_INDEX.first { it.symbol == symbol }
        return WatchlistItem(
            id = "w_$symbol",
            symbol = asset.symbol,
            tvSymbol = asset.tvSymbol,
            dataSymbol = asset.dataSymbol,
            displayName = asset.displayName,
            exchange = asset.exchange,
            category = asset.category.name
        )
    }

    private fun hold(symbol: String, qty: Double, avg: Double): PortfolioHolding {
        val asset = SymbolResolver.POPULAR_ASSETS_INDEX.first { it.symbol == symbol }
        return PortfolioHolding(
            id = "h_$symbol",
            symbol = asset.symbol,
            tvSymbol = asset.tvSymbol,
            dataSymbol = asset.dataSymbol,
            displayName = asset.displayName,
            exchange = asset.exchange,
            category = asset.category.name,
            quantity = qty,
            averagePrice = avg
        )
    }

    @Test
    fun `buildHeatmapModel compares each watchlist asset against the rest of the portfolio`() {
        val snapshots = mapOf(
            snap("BTC", 50_000.0, 5.0),
            snap("NVDA", 100.0, 1.0),
            snap("XAUUSD", 2_700.0, 2.0),
            snap("BBCA", 10_000.0, 4.0)
        )
        // Portfolio: BTC ($5,000, +5%) + NVDA ($5,000, +1%) -> total weighted avg = +3.0%
        val holdings = listOf(
            hold("BTC", 0.1, 45_000.0),
            hold("NVDA", 50.0, 90.0)
        )
        val watchlist = listOf(
            watch("BTC"),
            watch("NVDA"),
            watch("XAUUSD"),
            watch("BBCA")
        )

        val model = WatchlistHeatmapEngine.buildHeatmapModel(
            watchlist = watchlist,
            holdings = holdings,
            snapshots = snapshots,
            usdToIdrRate = 16_000.0,
            colorMode = HeatmapColorMode.RELATIVE_TO_PORTFOLIO
        )

        assertTrue(model.isPortfolioBenchmark)
        assertEquals(3.0, model.benchmarkChangePct, 0.05)

        val btc = model.tiles.first { it.asset.symbol == "BTC" }
        val nvda = model.tiles.first { it.asset.symbol == "NVDA" }
        val gold = model.tiles.first { it.asset.symbol == "XAUUSD" }
        val bbca = model.tiles.first { it.asset.symbol == "BBCA" }

        // BTC (+5%) compared to rest of portfolio (NVDA +1%) => +4.0% outperform
        assertEquals(4.0, btc.relativeChangePct, 0.05)
        // NVDA (+1%) compared to rest of portfolio (BTC +5%) => -4.0% lagging
        assertEquals(-4.0, nvda.relativeChangePct, 0.05)
        // XAUUSD (+2%) not in portfolio vs total portfolio (+3%) => -1.0% lagging
        assertEquals(-1.0, gold.relativeChangePct, 0.05)
        // BBCA (+4%) not in portfolio vs total portfolio (+3%) => +1.0% outperform
        assertEquals(1.0, bbca.relativeChangePct, 0.05)

        assertEquals(2, model.outperformCount)
        assertEquals(2, model.underperformCount)
        model.tiles.forEach { tile ->
            assertTrue(
                "3D extrusion depth should stay in [0.25f, 1.0f], got ${tile.volumeOrVolatilityDepth}",
                tile.volumeOrVolatilityDepth in 0.25f..1.0f
            )
        }
    }

    @Test
    fun `computeSquarifiedLayout partitions bounds completely without overlaps`() {
        val snapshots = mapOf(
            snap("BTC", 50_000.0, 5.0),
            snap("NVDA", 100.0, 1.0),
            snap("XAUUSD", 2_700.0, -2.5),
            snap("AAPL", 220.0, 0.4),
            snap("BBCA", 10_000.0, 3.2)
        )
        val watchlist = listOf("BTC", "NVDA", "XAUUSD", "AAPL", "BBCA").map(::watch)
        val model = WatchlistHeatmapEngine.buildHeatmapModel(
            watchlist = watchlist,
            holdings = listOf(hold("BTC", 0.1, 45_000.0)),
            snapshots = snapshots,
            usdToIdrRate = 16_000.0
        )

        val width = 360f
        val height = 240f
        val rects = WatchlistHeatmapEngine.computeSquarifiedLayout(model.tiles, width, height)

        assertEquals(5, rects.size)
        var areaSum = 0.0
        rects.forEach { r ->
            assertTrue(r.width > 1f)
            assertTrue(r.height > 1f)
            assertTrue(r.x >= -0.01f && r.y >= -0.01f)
            assertTrue(r.x + r.width <= width + 0.05f)
            assertTrue(r.y + r.height <= height + 0.05f)
            areaSum += (r.width * r.height).toDouble()
        }
        assertEquals((width * height).toDouble(), areaSum, 2.0)

        // Pairwise non-overlap check
        for (i in rects.indices) {
            for (j in i + 1 until rects.size) {
                val a = rects[i]
                val b = rects[j]
                val overlapX = a.x < b.x + b.width - 0.1f && a.x + a.width - 0.1f > b.x
                val overlapY = a.y < b.y + b.height - 0.1f && a.y + a.height - 0.1f > b.y
                assertTrue("Tiles ${a.item.asset.symbol} and ${b.item.asset.symbol} overlap", !(overlapX && overlapY))
            }
        }
    }

    @Test
    fun `timeframe morphing computes 1W and 1M performance from daily candles and clusters cleanly`() {
        val baseDayMs = 1_740_000_000_000L
        val dayMs = 86_400_000L
        // 25 daily candles climbing linearly from 100.0 to 124.0
        val nvdaCandles = (0..24).map { idx ->
            val p = 100.0 + idx
            Candle(baseDayMs + idx * dayMs, "D$idx", p, p * 1.01, p * 0.99, p, 10_000L)
        }
        // Highly correlated AAPL series (moves in lockstep with NVDA)
        val aaplCandles = (0..24).map { idx ->
            val p = 200.0 + idx * 2.0
            Candle(baseDayMs + idx * dayMs, "D$idx", p, p * 1.01, p * 0.99, p, 10_000L)
        }
        // Uncorrelated / inverse Gold series
        val goldCandles = (0..24).map { idx ->
            val swing = if (idx % 2 == 0) 20.0 else -10.0
            val p = 2_700.0 + swing - idx * 1.5
            Candle(baseDayMs + idx * dayMs, "D$idx", p, p * 1.005, p * 0.995, p, 5_000L)
        }

        val nvdaAsset = SymbolResolver.POPULAR_ASSETS_INDEX.first { it.symbol == "NVDA" }
        val aaplAsset = SymbolResolver.POPULAR_ASSETS_INDEX.first { it.symbol == "AAPL" }
        val goldAsset = SymbolResolver.POPULAR_ASSETS_INDEX.first { it.symbol == "XAUUSD" }
        val btcAsset = SymbolResolver.POPULAR_ASSETS_INDEX.first { it.symbol == "BTC" }

        val snapshots = mapOf(
            nvdaAsset.tvSymbol to MarketAssetSnapshot(nvdaAsset, 124.0, 123.0, 0.8, emptyList(), nvdaCandles),
            aaplAsset.tvSymbol to MarketAssetSnapshot(aaplAsset, 248.0, 246.0, 0.8, emptyList(), aaplCandles),
            goldAsset.tvSymbol to MarketAssetSnapshot(goldAsset, 2_664.0, 2_670.0, -0.2, emptyList(), goldCandles),
            btcAsset.tvSymbol to MarketAssetSnapshot(btcAsset, 80_000.0, 78_000.0, 2.5, emptyList(), emptyList())
        )

        val model1M = WatchlistHeatmapEngine.buildHeatmapModel(
            watchlist = listOf("NVDA", "AAPL", "XAUUSD", "BTC").map(::watch),
            holdings = listOf(hold("NVDA", 10.0, 100.0)),
            snapshots = snapshots,
            usdToIdrRate = 16_000.0,
            colorMode = HeatmapColorMode.ABSOLUTE_CHANGE,
            timeframe = HeatmapTimeframe.M1
        )

        assertEquals(HeatmapTimeframe.M1, model1M.timeframe)
        assertEquals("NVDA", model1M.topHoldingSymbol)

        val nvda1M = model1M.tiles.first { it.asset.symbol == "NVDA" }
        val aapl1M = model1M.tiles.first { it.asset.symbol == "AAPL" }
        val gold1M = model1M.tiles.first { it.asset.symbol == "XAUUSD" }

        // NVDA grew ~20%+ over the 21-bar 1M window
        assertTrue("Expected positive 1M return for NVDA, got ${nvda1M.rawChangePct}", nvda1M.rawChangePct > 15.0)
        // AAPL moves in lockstep with NVDA -> high correlation glow
        assertTrue("Expected high correlation for AAPL vs NVDA, got ${aapl1M.correlationWithTopHolding}", aapl1M.isHighCorrelation)
        assertFalse("Top holding itself shouldn't be flagged as external high correlation", nvda1M.isHighCorrelation)
        assertFalse("Gold inverse/oscillating shouldn't trigger high correlation", gold1M.isHighCorrelation)

        // Clustered layout check: 3 distinct clusters (US_TECH_GLOBAL, COMMODITIES, CRYPTO) within bounds
        val clusters = WatchlistHeatmapEngine.computeClusteredLayout(model1M.tiles, 360f, 260f)
        assertEquals(
            setOf(HeatmapSectorCluster.US_TECH_GLOBAL, HeatmapSectorCluster.COMMODITIES, HeatmapSectorCluster.CRYPTO),
            clusters.map { it.cluster }.toSet()
        )
        val childTiles = clusters.flatMap { it.tiles }
        assertEquals(4, childTiles.size)
        childTiles.forEach { t ->
            assertTrue(t.x >= -0.01f && t.y >= -0.01f)
            assertTrue(t.x + t.width <= 360.1f && t.y + t.height <= 260.1f)
        }
    }
}
