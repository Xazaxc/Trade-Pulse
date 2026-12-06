package com.example

import com.example.data.MarketAssetSnapshot
import com.example.data.PortfolioHolding
import com.example.data.SymbolResolver
import com.example.domain.Candle
import com.example.domain.PortfolioRebalancingEngine
import com.example.domain.RebalanceAction
import com.example.domain.RebalanceExecutionPacing
import com.example.domain.VolatilityRegime
import com.example.util.AppLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class PortfolioRebalancingEngineTest {

    private fun calmCandles(base: Double, count: Int = 20): List<Candle> {
        return (0 until count).map { i ->
            val close = base * (1.0 + (if (i % 2 == 0) 0.002 else -0.0015))
            Candle(
                timestampMillis = i * 86_400_000L,
                label = "D$i",
                open = close * 0.998,
                high = close * 1.004,
                low = close * 0.996,
                close = close,
                volume = 1_000_000L
            )
        }
    }

    private fun volatileCandles(base: Double, count: Int = 20): List<Candle> {
        return (0 until count).map { i ->
            val swing = if (i % 2 == 0) 0.055 else -0.048
            val close = base * (1.0 + swing)
            Candle(
                timestampMillis = i * 86_400_000L,
                label = "D$i",
                open = close * 0.96,
                high = close * 1.05,
                low = close * 0.95,
                close = close,
                volume = 5_000_000L
            )
        }
    }

    private fun snapshotFor(symbol: String, price: Double, candles: List<Candle>): Pair<String, MarketAssetSnapshot> {
        val asset = SymbolResolver.POPULAR_ASSETS_INDEX.first { it.symbol == symbol }
        return asset.tvSymbol to MarketAssetSnapshot(
            asset = asset,
            lastPrice = price,
            previousClose = price * 0.99,
            changePercent = 1.0,
            sparklineCloses = candles.map { it.close },
            dailyCandles = candles
        )
    }

    private fun holdingFor(symbol: String, qty: Double, avgPrice: Double): PortfolioHolding {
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
            averagePrice = avgPrice,
            notes = null
        )
    }

    @Test
    fun `buildRebalancePlan detects SELL BUY and HOLD with IDR FX conversion and volatility DCA pacing`() {
        // Total ~$10,000 USD:
        // BTC: 0.075 * $80,000 = $6,000 (60% current vs 30% target -> SELL overweight, high vol -> DCA 3 tranches)
        // NVDA: 20 * $100 = $2,000 (20% current vs 40% target -> BUY underweight)
        // BBCA (IDX): 3,200 units * Rp 10,000 = Rp 32,000,000 / 16,000 = $2,000 (20% current vs 30% target -> BUY)
        val btcSnap = snapshotFor("BTC", 80_000.0, volatileCandles(80_000.0))
        val nvdaSnap = snapshotFor("NVDA", 100.0, calmCandles(100.0))
        val bbcaSnap = snapshotFor("BBCA", 10_000.0, calmCandles(10_000.0))

        val holdings = listOf(
            holdingFor("BTC", 0.075, 65_000.0),
            holdingFor("NVDA", 20.0, 90.0),
            holdingFor("BBCA", 3_200.0, 9_500.0)
        )
        val targets = mapOf(
            btcSnap.first to 30.0,
            nvdaSnap.first to 40.0,
            bbcaSnap.first to 30.0
        )

        val plan = PortfolioRebalancingEngine.buildRebalancePlan(
            holdings = holdings,
            snapshots = mapOf(btcSnap, nvdaSnap, bbcaSnap),
            customTargets = targets,
            usdToIdrRate = 16_000.0,
            language = AppLanguage.ID
        )

        assertEquals(10_000.0, plan.totalPortfolioUsd, 1.0)
        assertEquals(1, plan.sellCount)
        assertEquals(2, plan.buyCount)
        assertEquals(0, plan.holdCount)
        assertTrue(plan.volatilityRegime == VolatilityRegime.HIGH || plan.volatilityRegime == VolatilityRegime.ELEVATED)

        val btcRec = plan.recommendations.first { it.asset.symbol == "BTC" }
        assertEquals(RebalanceAction.SELL, btcRec.action)
        assertEquals(60.0, btcRec.currentWeightPct, 0.2)
        assertEquals(30.0, btcRec.targetWeightPct, 0.2)
        assertEquals(RebalanceExecutionPacing.DCA_THREE_TRANCHES, btcRec.executionPacing)
        assertTrue(btcRec.effectiveDriftBandPct > 4.0)
        assertTrue(btcRec.recommendedTrancheUsd in 950.0..1100.0)

        val nvdaRec = plan.recommendations.first { it.asset.symbol == "NVDA" }
        assertEquals(RebalanceAction.BUY, nvdaRec.action)
        assertEquals(20.0, nvdaRec.currentWeightPct, 0.2)
        assertTrue(nvdaRec.recommendedTrancheUnits > 0.0)

        val bbcaRec = plan.recommendations.first { it.asset.symbol == "BBCA" }
        assertEquals(RebalanceAction.BUY, bbcaRec.action)
        assertEquals(20.0, bbcaRec.currentWeightPct, 0.2)
        assertTrue(bbcaRec.recommendedTrancheUnits > 500.0) // Converted back to IDR units cleanly
    }

    @Test
    fun `volatile asset gets wider tolerance band and lower Risk Parity weight`() {
        val btcSnap = snapshotFor("BTC", 80_000.0, volatileCandles(80_000.0))
        val nvdaSnap = snapshotFor("NVDA", 100.0, calmCandles(100.0))

        val holdings = listOf(
            holdingFor("BTC", 0.0675, 80_000.0), // $5,400 -> 54%
            holdingFor("NVDA", 46.0, 100.0)      // $4,600 -> 46%
        )
        // Drift is ±4% on 50/50 target.
        // Calm NVDA (~low vol) has narrower drift band (~2.7%) -> triggers BUY.
        // Ultra-volatile BTC (~100% vol) has wider anti-whipsaw drift band (>5%) -> stays HOLD!
        val plan = PortfolioRebalancingEngine.buildRebalancePlan(
            holdings = holdings,
            snapshots = mapOf(btcSnap, nvdaSnap),
            customTargets = emptyMap(), // defaults to 50/50 Equal Weight
            usdToIdrRate = 16_000.0,
            language = AppLanguage.EN
        )

        val btcRec = plan.recommendations.first { it.asset.symbol == "BTC" }
        val nvdaRec = plan.recommendations.first { it.asset.symbol == "NVDA" }
        assertTrue(btcRec.effectiveDriftBandPct > nvdaRec.effectiveDriftBandPct)
        assertEquals(RebalanceAction.HOLD, btcRec.action)
        assertEquals(RebalanceAction.BUY, nvdaRec.action)

        val riskParity = PortfolioRebalancingEngine.computeRiskParityTargets(
            holdings = holdings,
            snapshots = mapOf(btcSnap, nvdaSnap)
        )
        assertTrue(abs(riskParity.values.sum() - 100.0) < 0.2)
        assertTrue((riskParity[nvdaSnap.first] ?: 0.0) > (riskParity[btcSnap.first] ?: 0.0))
    }
}
