package com.example

import com.example.data.AssetCategory
import com.example.data.ResolvedAsset
import com.example.domain.HoldingInputBasis
import com.example.domain.HoldingInputCurrency
import com.example.domain.PortfolioHoldingMathEngine
import com.example.domain.PositionSizingIssue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PortfolioHoldingMathEngineTest {

    private val spyAsset = ResolvedAsset(
        symbol = "SPY",
        tvSymbol = "AMEX:SPY",
        dataSymbol = "SPY",
        displayName = "SPDR S&P 500 ETF Trust",
        exchange = "NYSE Arca",
        category = AssetCategory.US_STOCK,
        benchmarkSymbol = "FOREXCOM:SPX500",
        tvLogoId = "spdr"
    )

    private val bbcaAsset = ResolvedAsset(
        symbol = "BBCA",
        tvSymbol = "IDX:BBCA",
        dataSymbol = "BBCA.JK",
        displayName = "Bank Central Asia Tbk",
        exchange = "IDX",
        category = AssetCategory.IDX_STOCK,
        benchmarkSymbol = "IDX:COMPOSITE",
        tvLogoId = "bank-central-asia"
    )

    @Test
    fun `parses Indonesian and US decimal formats accurately`() {
        assertEquals(0.049133694, PortfolioHoldingMathEngine.parseLocaleNumber("0,049133694")!!, 1e-10)
        assertEquals(0.049133694, PortfolioHoldingMathEngine.parseLocaleNumber("0.049133694")!!, 1e-10)
        assertEquals(34.70, PortfolioHoldingMathEngine.parseLocaleNumber("$34,70")!!, 1e-6)
        assertEquals(11_197_624.0, PortfolioHoldingMathEngine.parseLocaleNumber("Rp 11.197.624")!!, 1e-3)
        assertEquals(11_197_624.5, PortfolioHoldingMathEngine.parseLocaleNumber("11.197.624,50")!!, 1e-3)
        assertEquals(1234.56, PortfolioHoldingMathEngine.parseLocaleNumber("1,234.56")!!, 1e-3)
    }

    @Test
    fun `formats fractional share units cleanly without scientific notation`() {
        assertEquals("0.049133694", PortfolioHoldingMathEngine.formatUnitQuantity(0.049133694))
        assertEquals("10", PortfolioHoldingMathEngine.formatUnitQuantity(10.0))
        assertEquals("0.5", PortfolioHoldingMathEngine.formatUnitQuantity(0.5000))
    }

    @Test
    fun `formats plain decimals without scientific notation or invalid tails`() {
        assertEquals("0.000015", PortfolioHoldingMathEngine.formatPlainDecimal(0.000015, maxDecimals = 6))
        assertEquals("125.5", PortfolioHoldingMathEngine.formatPlainDecimal(125.5000, maxDecimals = 6))
        assertEquals("10000", PortfolioHoldingMathEngine.formatPlainDecimal(10000.0, maxDecimals = 6))
        assertEquals("0", PortfolioHoldingMathEngine.formatPlainDecimal(Double.NaN))
        assertEquals("0", PortfolioHoldingMathEngine.formatPlainDecimal(-42.5))
    }

    @Test
    fun `computes exact SPY fractional position matching $34_70 value and +$1_05 (+3_13pct) PnL`() {
        val qty = PortfolioHoldingMathEngine.parseLocaleNumber("0,049133694")!!
        val livePriceUsd = 34.70 / qty // ~706.2363
        val totalCostUsd = 33.647 // Cost basis yielding +$1.053 (+3.13%)

        val preview = PortfolioHoldingMathEngine.computeHoldingPreview(
            asset = spyAsset,
            quantity = qty,
            amountInput = totalCostUsd,
            inputCurrency = HoldingInputCurrency.USD,
            inputBasis = HoldingInputBasis.TOTAL_COST_BASIS,
            livePriceNative = livePriceUsd,
            usdToIdrRate = 16_350.0
        )

        assertTrue(preview.isValid)
        assertEquals(34.70, preview.currentValueUsd, 0.01)
        assertEquals(1.053, preview.pnlUsd, 0.01)
        assertEquals(3.13, preview.pnlPct, 0.02)
        // Average buy price per unit matches ~684.805
        assertEquals(totalCostUsd / qty, preview.averagePriceNative, 0.01)
    }

    @Test
    fun `toggling USD and IDR converts typed cost and preserves canonical native asset price`() {
        val rate = 16_000.0
        val idrText = PortfolioHoldingMathEngine.convertAmountInput(
            rawText = "33.65",
            from = HoldingInputCurrency.USD,
            to = HoldingInputCurrency.IDR,
            usdToIdrRate = rate
        )
        assertEquals("538400", idrText)

        // When user enters Rp 538.400 for 0.049133694 SPY units in TOTAL_COST_BASIS mode,
        // canonical stored averagePriceNative (USD) must equal 33.65 / 0.049133694
        val preview = PortfolioHoldingMathEngine.computeHoldingPreview(
            asset = spyAsset,
            quantity = 0.049133694,
            amountInput = 538_400.0,
            inputCurrency = HoldingInputCurrency.IDR,
            inputBasis = HoldingInputBasis.TOTAL_COST_BASIS,
            livePriceNative = 706.2363,
            usdToIdrRate = rate
        )
        assertEquals(33.65, preview.totalCostUsd, 0.01)
        assertEquals(33.65 / 0.049133694, preview.averagePriceNative, 0.01)

        // IDX stock (BBCA) entered in USD converts back to canonical IDR
        val idxPreview = PortfolioHoldingMathEngine.computeHoldingPreview(
            asset = bbcaAsset,
            quantity = 100.0,
            amountInput = 0.625, // $0.625 * 16,000 = Rp 10,000 per share
            inputCurrency = HoldingInputCurrency.USD,
            inputBasis = HoldingInputBasis.AVG_PRICE_PER_UNIT,
            livePriceNative = 10_500.0,
            usdToIdrRate = rate
        )
        assertEquals(10_000.0, idxPreview.averagePriceNative, 0.01)
        assertEquals(5.0, idxPreview.pnlPct, 0.01)
    }

    @Test
    fun `position sizing validates strict SL below Entry below TP and flags issues`() {
        val stopAboveEntry = PortfolioHoldingMathEngine.computePositionSizing(
            capital = 10_000.0,
            riskPct = 2.0,
            entry = 100.0,
            stop = 105.0,
            target = 120.0,
            capitalInIdr = false,
            assetPriceInIdr = false,
            usdToIdrRate = 16_000.0
        )
        assertFalse(stopAboveEntry.isValid)
        assertEquals(PositionSizingIssue.STOP_NOT_BELOW_ENTRY, stopAboveEntry.issue)
        assertEquals(0.0, stopAboveEntry.units, 1e-6)
        assertEquals(0.0, stopAboveEntry.rrr, 1e-6)

        val targetBelowEntry = PortfolioHoldingMathEngine.computePositionSizing(
            capital = 10_000.0,
            riskPct = 2.0,
            entry = 100.0,
            stop = 95.0,
            target = 98.0,
            capitalInIdr = false,
            assetPriceInIdr = false,
            usdToIdrRate = 16_000.0
        )
        assertFalse(targetBelowEntry.isValid)
        assertEquals(PositionSizingIssue.TARGET_NOT_ABOVE_ENTRY, targetBelowEntry.issue)

        val invalidRisk = PortfolioHoldingMathEngine.computePositionSizing(
            capital = 10_000.0,
            riskPct = 150.0,
            entry = 100.0,
            stop = 95.0,
            target = 120.0,
            capitalInIdr = false,
            assetPriceInIdr = false,
            usdToIdrRate = 16_000.0
        )
        assertFalse(invalidRisk.isValid)
        assertEquals(PositionSizingIssue.RISK_INVALID, invalidRisk.issue)

        val invalidCapital = PortfolioHoldingMathEngine.computePositionSizing(
            capital = 0.0,
            riskPct = 2.0,
            entry = 100.0,
            stop = 95.0,
            target = 120.0,
            capitalInIdr = false,
            assetPriceInIdr = false,
            usdToIdrRate = 16_000.0
        )
        assertFalse(invalidCapital.isValid)
        assertEquals(PositionSizingIssue.CAPITAL_INVALID, invalidCapital.issue)
    }

    @Test
    fun `position sizing computes cross-currency IDR capital to USD stock and exposure warning`() {
        val rate = 16_000.0
        // Capital Rp 16,000,000 ($1,000), Risk 2% (Rp 320,000 = $20), Entry $100, Stop $98 -> risk/unit $2 -> 10 units ($1,000 = Rp 16,000,000)
        val exactCap = PortfolioHoldingMathEngine.computePositionSizing(
            capital = 16_000_000.0,
            riskPct = 2.0,
            entry = 100.0,
            stop = 98.0,
            target = 106.0,
            capitalInIdr = true,
            assetPriceInIdr = false,
            usdToIdrRate = rate
        )
        assertTrue(exactCap.isValid)
        assertEquals(PositionSizingIssue.NONE, exactCap.issue)
        assertEquals(320_000.0, exactCap.riskAmountDisplay, 1e-2)
        assertEquals(10.0, exactCap.units, 1e-6)
        assertEquals(16_000_000.0, exactCap.positionValueDisplay, 1e-2)
        assertEquals(960_000.0, exactCap.potentialProfitDisplay, 1e-2)
        assertEquals(3.0, exactCap.rrr, 1e-6)
        assertFalse(exactCap.exceedsCapital)

        // Tighter stop ($99 -> $1 risk/unit -> 20 units -> Rp 32,000,000 exposure > Rp 16,000,000 capital)
        val overLeveraged = PortfolioHoldingMathEngine.computePositionSizing(
            capital = 16_000_000.0,
            riskPct = 2.0,
            entry = 100.0,
            stop = 99.0,
            target = 106.0,
            capitalInIdr = true,
            assetPriceInIdr = false,
            usdToIdrRate = rate
        )
        assertTrue(overLeveraged.isValid)
        assertTrue(overLeveraged.exceedsCapital)
        assertEquals(20.0, overLeveraged.units, 1e-6)
    }
}
