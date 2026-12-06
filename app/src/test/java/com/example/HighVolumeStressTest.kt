package com.example

import com.example.data.AssetCategory
import com.example.data.MarketAssetSnapshot
import com.example.data.PortfolioHolding
import com.example.data.SymbolResolver
import com.example.data.local.CachedMarketSnapshotEntity
import com.example.data.local.HistoricalCandleEntity
import com.example.data.local.LocalPortfolioHoldingEntity
import com.example.domain.Candle
import com.example.domain.StrategyMode
import com.example.domain.TechnicalEngine
import com.example.ui.components.PortfolioChartRange
import com.example.ui.components.computePortfolioGrowthSeries
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.sin

/**
 * High-volume concurrency stress test suite verifying Trade Pulse stability under
 * heavy simultaneous data loads across:
 * 1. 250 assets x 120 historical candles (30,000 candle entities) concurrent mapping & cache hammering
 * 2. Bounded Semaphore(8) batch fetching throttling across 250 simultaneous requests
 * 3. 150 concurrent 240-candle TechnicalEngine analyses across all asset categories
 * 4. 80 mixed US/IDX/Crypto holdings x 120 daily candles Portfolio Growth Chart aggregations
 * 5. 1,000 concurrent SymbolResolver & HD TradingView (--big.svg) logo waterfall resolutions
 */
class HighVolumeStressTest {

    private fun buildDeterministicCandles(
        count: Int,
        basePrice: Double,
        startEpochMillis: Long = 1_735_689_600_000L
    ): List<Candle> {
        val dayMs = 86_400_000L
        var price = basePrice
        return List(count) { idx ->
            val wave = sin(idx * 0.27) * (basePrice * 0.018)
            val drift = basePrice * 0.0012
            val open = price
            val close = (price + drift + wave).coerceAtLeast(1.0)
            val high = maxOf(open, close) * 1.012
            val low = (minOf(open, close) * 0.988).coerceAtLeast(0.5)
            price = close
            Candle(
                timestampMillis = startEpochMillis + idx * dayMs,
                label = "D$idx",
                open = open,
                high = high,
                low = low,
                close = close,
                volume = 1_000_000L + (idx * 25_000L)
            )
        }
    }

    @Test
    fun stressTest_30kCandlesAnd250SnapshotsConcurrentEntityPipeline(): Unit = runBlocking {
        val assetCount = 250
        val candlesPerAsset = 120 // 30,000 candles total
        val snapshotStore = ConcurrentHashMap<String, CachedMarketSnapshotEntity>()
        val candleStore = ConcurrentHashMap<String, List<HistoricalCandleEntity>>()
        val holdingStore = ConcurrentHashMap<String, LocalPortfolioHoldingEntity>()
        val now = System.currentTimeMillis()

        // 25 parallel worker batches creating, serializing, and round-tripping 30,000 candles + 250 snapshots + 125 holdings
        val jobs = (0 until 25).map { batchIdx ->
            async(Dispatchers.Default) {
                val start = batchIdx * 10
                val end = start + 10
                for (i in start until end) {
                    val tvSym = "NASDAQ:STRESS$i"
                    val base = 50.0 + i * 2.5
                    val candles = buildDeterministicCandles(candlesPerAsset, base)
                    val resolved = SymbolResolver.resolveAssetSymbol("STRESS$i").copy(tvSymbol = tvSym)
                    val snap = MarketAssetSnapshot(
                        asset = resolved,
                        lastPrice = candles.last().close,
                        previousClose = candles[candles.lastIndex - 1].close,
                        changePercent = 1.45,
                        sparklineCloses = candles.takeLast(24).map { it.close },
                        dailyCandles = candles,
                        lastUpdatedMillis = now + i
                    )

                    val entity = CachedMarketSnapshotEntity.fromSnapshot(snap)
                    val candleEntities = candles.map { HistoricalCandleEntity.fromCandle(tvSym, "6M", it) }
                    snapshotStore[tvSym] = entity
                    candleStore[tvSym] = candleEntities

                    // Round-trip deserialize back to domain snapshot & candles
                    val restoredCandles = candleEntities.map { it.toCandle() }
                    val restoredSnap = entity.toSnapshot(restoredCandles)
                    assertEquals(candlesPerAsset, restoredSnap.dailyCandles.size)
                    assertEquals(24, restoredSnap.sparklineCloses.size)
                    assertTrue(restoredSnap.lastPrice.isFinite() && restoredSnap.lastPrice > 0.0)

                    if (i % 2 == 0) {
                        val domainHolding = PortfolioHolding(
                            id = "h_$i",
                            userId = "local",
                            symbol = "STRESS$i",
                            tvSymbol = tvSym,
                            dataSymbol = "STRESS$i",
                            displayName = "Stress Holding $i",
                            exchange = "NASDAQ",
                            category = AssetCategory.US_STOCK.name,
                            quantity = (i + 1).toDouble(),
                            averagePrice = base
                        )
                        val holdingEntity = LocalPortfolioHoldingEntity.fromDomain(domainHolding)
                        holdingStore[holdingEntity.id] = holdingEntity
                        assertEquals(domainHolding.symbol, holdingEntity.toDomain().symbol)
                    }
                }
            }
        }
        jobs.awaitAll()

        assertEquals(assetCount, snapshotStore.size)
        assertEquals(assetCount * candlesPerAsset, candleStore.values.sumOf { it.size })
        assertEquals(125, holdingStore.size)
    }

    @Test
    fun stressTest_boundedConcurrencySemaphorePreventsSocketExhaustion(): Unit = runBlocking {
        val semaphore = Semaphore(permits = 8)
        val inFlight = AtomicInteger(0)
        val peakInFlight = AtomicInteger(0)
        val completed = AtomicInteger(0)

        val jobs = (0 until 250).map {
            async(Dispatchers.Default) {
                semaphore.withPermit {
                    val current = inFlight.incrementAndGet()
                    peakInFlight.accumulateAndGet(current) { prev, next -> maxOf(prev, next) }
                    delay(2L)
                    inFlight.decrementAndGet()
                    completed.incrementAndGet()
                }
            }
        }
        jobs.awaitAll()

        assertEquals(250, completed.get())
        assertTrue("Peak concurrency must never exceed 8 permits, was ${peakInFlight.get()}", peakInFlight.get() <= 8)
    }

    @Test
    fun stressTest_150ConcurrentTechnicalEngineAnalyses(): Unit = runBlocking {
        val categories = AssetCategory.entries
        val jobs = (0 until 150).map { idx ->
            async(Dispatchers.Default) {
                val candles = buildDeterministicCandles(count = 240, basePrice = 80.0 + idx * 5.0)
                val mode = if (idx % 2 == 0) StrategyMode.TRADING else StrategyMode.INVESTING
                val category = categories[idx % categories.size]
                val result = TechnicalEngine.analyzeTechnicals(
                    symbol = "ASSET$idx",
                    candles = candles,
                    mode = mode,
                    category = category
                )
                assertNotNull("Analysis should never be null for valid 240 candles", result)
                val r = result!!
                assertTrue("Score must be 0..100", r.totalScore in 0..100)
                assertTrue("RSI must be finite", r.indicators.rsi14.isFinite())
                assertTrue("EMA9 & EMA20 must be finite", r.indicators.ema9.isFinite() && r.indicators.ema20.isFinite())
                assertTrue("SMA125 must be finite", r.indicators.sma125.isFinite())
                assertTrue("CCI20 must be finite", r.indicators.cci20.isFinite())
                assertTrue("Williams %R must be in -100..0", r.indicators.williamsR14 in -100.1..0.1)
                assertTrue("MFI14 must be in 0..100", r.indicators.mfi14 in 0.0..100.0)
                assertTrue("VWAP must be > 0", r.indicators.vwap > 0.0)
                assertTrue("ATR14 must be finite", r.indicators.atr14.isFinite())
                assertTrue("Pivot P must be > 0", r.levels.pivotP > 0.0)
                assertTrue("Fib Ext 127.2% must be > 0", r.levels.fibExt1272 > 0.0)
                assertTrue("Per-asset Fear & Greed score must be 0..100", r.assetFearAndGreed.score in 0..100)
                assertTrue("Clean summary must be non-blank and free of Markdown", r.report.cleanSummary.isNotBlank() && !r.report.cleanSummary.contains("*") && !r.report.cleanSummary.contains("#"))
                assertTrue("Fibonacci usage note must be populated", r.tradingPlan.fibonacciUsageNote.isNotBlank())
                assertTrue("StopLoss must be > 0", r.tradingPlan.stopLoss > 0.0)
            }
        }
        jobs.awaitAll()
    }

    @Test
    fun stressTest_portfolioHistoricalGrowthChartUnderHighLoad(): Unit = runBlocking {
        val usdToIdr = 16_250.0
        val holdings = mutableListOf<PortfolioHolding>()
        val snapshots = mutableMapOf<String, MarketAssetSnapshot>()

        // 80 mixed US, IDX, and Crypto holdings with 120 daily candles each
        for (i in 0 until 80) {
            val cat = when (i % 3) {
                0 -> AssetCategory.US_STOCK
                1 -> AssetCategory.IDX_STOCK
                else -> AssetCategory.CRYPTO
            }
            val tvSym = "${cat.name}:PORT$i"
            val basePrice = if (cat == AssetCategory.IDX_STOCK) 5_000.0 + i * 50.0 else 120.0 + i * 3.0
            val candles = buildDeterministicCandles(120, basePrice)
            val resolved = SymbolResolver.resolveAssetSymbol("PORT$i").copy(
                tvSymbol = tvSym,
                category = cat
            )
            holdings.add(
                PortfolioHolding(
                    id = "p_$i",
                    userId = "local",
                    symbol = "PORT$i",
                    tvSymbol = tvSym,
                    dataSymbol = "PORT$i",
                    displayName = "Portfolio Asset $i",
                    exchange = resolved.exchange,
                    category = cat.name,
                    quantity = 2.5 + (i % 5),
                    averagePrice = basePrice * 0.92
                )
            )
            snapshots[tvSym] = MarketAssetSnapshot(
                asset = resolved,
                lastPrice = candles.last().close,
                previousClose = candles[candles.lastIndex - 1].close,
                changePercent = 1.2,
                sparklineCloses = candles.takeLast(20).map { it.close },
                dailyCandles = candles,
                lastUpdatedMillis = System.currentTimeMillis()
            )
        }

        // Compute all 5 chart ranges concurrently 12x each (60 parallel heavy aggregations)
        val jobs = (0 until 60).map { idx ->
            async(Dispatchers.Default) {
                val range = PortfolioChartRange.entries[idx % PortfolioChartRange.entries.size]
                val series = computePortfolioGrowthSeries(
                    holdings = holdings,
                    snapshots = snapshots,
                    usdToIdrRate = usdToIdr,
                    range = range
                )
                assertTrue("Growth series must have >= 2 points for $range", series.size >= 2)
                assertTrue(
                    "All portfolio values must be finite and positive",
                    series.all { it.totalValueUsd.isFinite() && it.totalValueUsd > 0.0 && it.costBasisUsd > 0.0 }
                )
                assertTrue(
                    "Timestamps must be sorted ascending",
                    series.zipWithNext().all { (a, b) -> a.timestampMillis <= b.timestampMillis }
                )
            }
        }
        jobs.awaitAll()
    }

    @Test
    fun stressTest_1000ConcurrentSymbolAndHdTradingViewLogoResolutions(): Unit = runBlocking {
        val popular = SymbolResolver.POPULAR_ASSETS_INDEX
        val edgeCases = listOf(
            "", "   ", "NVDA", "IDX:BBCA", "BMRI.JK", "BINANCE:BTCUSDT",
            "OANDA:XAUUSD", "UNKNOWN_TICKER_999", "aapl", "SOL", "BBRI", "ASII"
        )

        // Verify all popular assets have valid HD TradingView logo URLs
        popular.forEach { asset ->
            val urls = SymbolResolver.resolveLogoUrls(asset)
            assertTrue("Expected at least 1 logo URL for ${asset.symbol}", urls.isNotEmpty())
            if (asset.tvLogoId != null) {
                assertTrue(
                    "Expected TradingView HD --big.svg as primary logo for ${asset.symbol}",
                    urls.first().startsWith("https://s3-symbol-logo.tradingview.com/") &&
                        urls.first().endsWith("--big.svg")
                )
            }
        }

        val jobs = (0 until 1000).map { i ->
            async(Dispatchers.Default) {
                val query = if (i % 2 == 0) {
                    popular[i % popular.size].tvSymbol
                } else {
                    edgeCases[i % edgeCases.size]
                }
                val resolved = SymbolResolver.resolveAssetSymbol(query)
                val urls = SymbolResolver.resolveLogoUrls(resolved)
                assertNotNull(resolved.symbol)
                assertNotNull(urls)
            }
        }
        jobs.awaitAll()
    }
}
