package com.example

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.data.AssetCategory
import com.example.data.MarketAssetSnapshot
import com.example.data.PortfolioHolding
import com.example.data.PriceAlertRule
import com.example.data.PriceAlertType
import com.example.data.ResolvedAsset
import com.example.data.TradingJournalEntry
import com.example.domain.AdvancedPortfolioOptimizerEngine
import com.example.domain.BacktestSignalVerdict
import com.example.domain.Candle
import com.example.domain.ChartIndicatorEngine
import com.example.domain.JournalEntryRecord
import com.example.domain.TradePsychologyTag
import com.example.domain.TradingJournalAnalyticsEngine
import com.example.domain.WalkForwardBacktestEngine
import com.example.ui.components.InteractiveCandlestickChart
import com.example.ui.components.PortfolioQuantRiskCard
import com.example.ui.components.TradingJournalSectionCard
import com.example.ui.components.WalkForwardBacktestCard
import com.example.ui.theme.TradePulseTheme
import com.example.util.AppLanguage
import com.example.util.DisplayCurrency
import com.example.worker.PriceAlertEvaluator
import kotlin.math.cos
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class InstitutionalTradingFeaturesTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun buildMarketCandles(
        count: Int = 120,
        basePrice: Double = 100.0,
        trendSlope: Double = 0.35,
        phaseShift: Double = 0.0,
        waveAmp: Double = 4.5,
        lastVolumeMultiplier: Double = 1.0
    ): List<Candle> {
        return List(count) { i ->
            val close = (basePrice + i * trendSlope + sin(i * 0.28 + phaseShift) * waveAmp + cos(i * 0.11 + phaseShift) * 2.0)
                .coerceAtLeast(1.0)
            val open = (close - sin(i * 0.7 + phaseShift) * 1.1).coerceAtLeast(1.0)
            val high = maxOf(open, close) + 1.45
            val low = (minOf(open, close) - 1.35).coerceAtLeast(0.5)
            val baseVol = 1_000_000L + (i % 5) * 120_000L
            val vol = if (i == count - 1) (baseVol * lastVolumeMultiplier).toLong() else baseVol
            Candle(
                timestampMillis = 1_750_000_000_000L + i * 86_400_000L,
                label = "D$i",
                open = open,
                high = high,
                low = low,
                close = close,
                volume = vol
            )
        }
    }

    @Test
    fun chartIndicatorEngine_computesValidBollingerAtrRsiAndMacd() {
        val candles = buildMarketCandles(count = 80)
        val bundle = ChartIndicatorEngine.computeAll(candles)

        assertEquals(candles.size, bundle.bollinger.upper.size)
        assertEquals(candles.size, bundle.atrTrailingStop.stopValues.size)
        assertEquals(candles.size, bundle.rsi.values.size)
        assertEquals(candles.size, bundle.macd.histogram.size)

        // Bollinger: upper >= middle >= lower for all populated indices
        for (i in 2 until candles.size) {
            assertTrue(bundle.bollinger.upper[i].isFinite())
            assertTrue(bundle.bollinger.upper[i] >= bundle.bollinger.middle[i] - 1e-6)
            assertTrue(bundle.bollinger.middle[i] >= bundle.bollinger.lower[i] - 1e-6)
        }

        // ATR Trailing Stop: strictly positive and finite
        assertTrue(bundle.atrTrailingStop.stopValues.all { it.isFinite() && it > 0.0 })

        // RSI strictly in [0, 100]
        assertTrue(bundle.rsi.values.all { it.isFinite() && it in 0.0..100.0 })

        // MACD histogram == macd - signal
        for (i in candles.indices) {
            assertEquals(
                bundle.macd.macdLine[i] - bundle.macd.signalLine[i],
                bundle.macd.histogram[i],
                1e-6
            )
        }

        // Empty and tiny input guard
        val empty = ChartIndicatorEngine.computeAll(emptyList())
        assertEquals(0, empty.bollinger.middle.size)
        assertEquals(0, empty.rsi.values.size)
    }

    @Test
    fun chartIndicatorEngine_atrTrailingStopFlipsOnTrendBreakdown() {
        val rally = buildMarketCandles(count = 30, basePrice = 100.0, trendSlope = 1.2, waveAmp = 0.5)
        val crash = List(25) { idx ->
            val i = 30 + idx
            val close = (136.0 - idx * 3.0).coerceAtLeast(20.0)
            Candle(
                timestampMillis = 1_750_000_000_000L + i * 86_400_000L,
                label = "C$idx",
                open = close + 1.5,
                high = close + 2.0,
                low = close - 1.0,
                close = close,
                volume = 1_500_000L
            )
        }
        val combined = rally + crash
        val atrStop = ChartIndicatorEngine.computeAtrTrailingStop(combined)
        assertTrue("Rally portion should start bullish", atrStop.isBullishTrend[20])
        assertFalse("Crash portion should flip bearish", atrStop.isBullishTrend.last())
    }

    @Test
    fun walkForwardBacktestEngine_validatesMetricsAndRejectsFlatSyntheticData() {
        val candles = buildMarketCandles(count = 130, basePrice = 120.0, trendSlope = 0.5, waveAmp = 5.5)
        val report = WalkForwardBacktestEngine.runWalkForwardValidation(
            symbol = "NVDA",
            rawCandles = candles,
            foldCount = 4
        )

        assertEquals("NVDA", report.symbol)
        assertEquals(130, report.totalCandlesEvaluated)
        assertTrue(report.winRatePct in 0.0..100.0)
        assertTrue(report.maxDrawdownPct in 0.0..100.0)
        assertTrue(report.profitFactor >= 0.0 && report.profitFactor.isFinite())
        assertTrue(report.sharpeRatio.isFinite())
        assertTrue(report.equityCurve.size > 1)
        assertTrue(report.folds.isNotEmpty())
        assertTrue(report.selfLearningConfidenceMultiplier in 0.70..1.20)

        // Flat synthetic data must be strictly rejected
        val flatFake = List(60) { i ->
            Candle(
                timestampMillis = 1_750_000_000_000L + i * 86_400_000L,
                label = "F$i",
                open = 100.0,
                high = 100.0,
                low = 100.0,
                close = 100.0,
                volume = 1000L
            )
        }
        val rejected = WalkForwardBacktestEngine.runWalkForwardValidation("FAKE", flatFake)
        assertEquals(BacktestSignalVerdict.INSUFFICIENT_DATA, rejected.verdict)
        assertEquals(0, rejected.totalTrades)
    }

    @Test
    fun advancedPortfolioOptimizer_computesCorrelationRiskParityBlackLittermanAndMonteCarloVar() {
        val btcAsset = ResolvedAsset("BTC", "BINANCE:BTCUSDT", "BTC-USD", "BTCUSDT", "Bitcoin", "BINANCE", AssetCategory.CRYPTO, "BINANCE:BTCUSDT")
        val nvdaAsset = ResolvedAsset("NVDA", "NASDAQ:NVDA", "NVDA", null, "NVIDIA", "NASDAQ", AssetCategory.US_STOCK, "FOREXCOM:SPX500")
        val goldAsset = ResolvedAsset("XAUUSD", "OANDA:XAUUSD", "GC=F", null, "Gold", "OANDA", AssetCategory.FUTURES, "FOREXCOM:SPX500")

        val btcCandles = buildMarketCandles(count = 50, basePrice = 60_000.0, trendSlope = 180.0, phaseShift = 0.0, waveAmp = 2_400.0)
        val nvdaCandles = buildMarketCandles(count = 50, basePrice = 115.0, trendSlope = 0.65, phaseShift = 1.1, waveAmp = 5.5)
        val goldCandles = buildMarketCandles(count = 50, basePrice = 2_300.0, trendSlope = 4.0, phaseShift = 2.6, waveAmp = 25.0)

        val snapshots = mapOf(
            btcAsset.tvSymbol to MarketAssetSnapshot(btcAsset, btcCandles.last().close, btcCandles.first().close, 4.2, btcCandles.map { it.close }, btcCandles),
            nvdaAsset.tvSymbol to MarketAssetSnapshot(nvdaAsset, nvdaCandles.last().close, nvdaCandles.first().close, 2.8, nvdaCandles.map { it.close }, nvdaCandles),
            goldAsset.tvSymbol to MarketAssetSnapshot(goldAsset, goldCandles.last().close, goldCandles.first().close, 1.1, goldCandles.map { it.close }, goldCandles)
        )

        val holdings = listOf(
            PortfolioHolding(id = "h1", symbol = "BTC", tvSymbol = btcAsset.tvSymbol, category = AssetCategory.CRYPTO.name, quantity = 0.25, averagePrice = 62_000.0),
            PortfolioHolding(id = "h2", symbol = "NVDA", tvSymbol = nvdaAsset.tvSymbol, category = AssetCategory.US_STOCK.name, quantity = 80.0, averagePrice = 120.0),
            PortfolioHolding(id = "h3", symbol = "XAUUSD", tvSymbol = goldAsset.tvSymbol, category = AssetCategory.FUTURES.name, quantity = 4.0, averagePrice = 2_350.0)
        )

        val report1 = AdvancedPortfolioOptimizerEngine.analyzePortfolio(
            holdings = holdings,
            snapshots = snapshots,
            usdToIdrRate = 16_200.0,
            simulationPaths = 1_500,
            horizonDays = 21
        )
        val report2 = AdvancedPortfolioOptimizerEngine.analyzePortfolio(
            holdings = holdings,
            snapshots = snapshots,
            usdToIdrRate = 16_200.0,
            simulationPaths = 1_500,
            horizonDays = 21
        )
        assertNotNull(report1)
        assertNotNull(report2)
        val r = report1!!

        assertEquals(3, r.analyzedAssetCount)
        assertEquals(3, r.correlationMatrix.symbols.size)

        // Correlation matrix symmetry, unit diagonal, valid [-1, 1] bounds
        val mat = r.correlationMatrix.matrix
        for (i in 0 until 3) {
            assertEquals(1.0, mat[i][i], 1e-6)
            for (j in 0 until 3) {
                assertEquals(mat[i][j], mat[j][i], 1e-6)
                assertTrue(mat[i][j] in -1.0..1.0)
            }
        }

        // Risk Parity & Black-Litterman weights sum to 100%
        val rpSum = r.allocations.sumOf { it.riskParityWeightPct }
        val blSum = r.allocations.sumOf { it.blackLittermanWeightPct }
        assertEquals(100.0, rpSum, 0.5)
        assertEquals(100.0, blSum, 0.5)

        // Monte Carlo risk ordering: CVaR >= VaR >= 0, 99% >= 95%, deterministic
        assertTrue(r.monteCarlo.var95Pct >= 0.0)
        assertTrue(r.monteCarlo.cvar95Pct >= r.monteCarlo.var95Pct - 1e-6)
        assertTrue(r.monteCarlo.var99Pct >= r.monteCarlo.var95Pct - 1e-6)
        assertTrue(r.monteCarlo.cvar99Pct >= r.monteCarlo.cvar95Pct - 1e-6)
        assertEquals(r.monteCarlo.var95Pct, report2!!.monteCarlo.var95Pct, 1e-6)
    }

    @Test
    fun tradingJournalAnalyticsEngine_reconcilesSignalAlignmentAndPsychology() {
        assertEquals(10.0, TradingJournalAnalyticsEngine.computePnlPercent("LONG", 100.0, 110.0), 1e-6)
        assertEquals(10.0, TradingJournalAnalyticsEngine.computePnlPercent("SHORT", 100.0, 90.0), 1e-6)
        assertTrue(TradingJournalAnalyticsEngine.checkSignalAlignment("LONG", "STRONG_BUY"))
        assertTrue(TradingJournalAnalyticsEngine.checkSignalAlignment("SHORT", "AVOID"))
        assertFalse(TradingJournalAnalyticsEngine.checkSignalAlignment("LONG", "AVOID"))

        val records = listOf(
            JournalEntryRecord("j1", "NVDA", "NASDAQ:NVDA", "LONG", 100.0, 112.0, 10.0, 12.0, "Breakout volume tinggi sesuai EMA", "TP tercapai", TradePsychologyTag.DISCIPLINED, "STRONG_BUY", 82, true, "CLOSED", 1000L),
            JournalEntryRecord("j2", "BTC", "BINANCE:BTCUSDT", "LONG", 65000.0, 68250.0, 0.1, 5.0, "Pullback ke support EMA20", "Trailing stop", TradePsychologyTag.CONFIDENT, "STRONG_BUY", 78, true, "CLOSED", 2000L),
            JournalEntryRecord("j3", "TSLA", "NASDAQ:TSLA", "LONG", 250.0, 235.0, 5.0, -6.0, "Kejar hijau tanpa konfirmasi", "Cut loss", TradePsychologyTag.FOMO, "AVOID", 34, false, "CLOSED", 3000L),
            JournalEntryRecord("j4", "BBCA", "IDX:BBCA", "LONG", 9500.0, null, 100.0, 0.0, "Akumulasi area support mayor", null, TradePsychologyTag.DISCIPLINED, "STRONG_BUY", 74, true, "OPEN", 4000L)
        )

        val report = TradingJournalAnalyticsEngine.evaluate(records)
        assertEquals(4, report.totalTrades)
        assertEquals(1, report.openTrades)
        assertEquals(3, report.closedTrades)
        assertEquals(100.0, report.followedSignalWinRatePct, 0.1)
        assertEquals(0.0, report.overrideSignalWinRatePct, 0.1)
        assertTrue(report.disciplineScore in 0..100)
        assertTrue(report.psychologyBreakdown.any { it.tag == TradePsychologyTag.FOMO && it.avgPnlPct < 0.0 })
        assertTrue(report.coachingInsightId.isNotBlank())
    }

    @Test
    fun priceAlertEvaluator_triggersAllConditionsAndRespectsAntiSpamCooldown() {
        val now = 1_760_000_000_000L
        val bullishCandles = buildMarketCandles(count = 40, basePrice = 100.0, trendSlope = 2.8, waveAmp = 0.2, lastVolumeMultiplier = 3.2)
        val bearishCandles = buildMarketCandles(count = 40, basePrice = 200.0, trendSlope = -2.8, waveAmp = 0.2)

        val aboveAlert = PriceAlertRule(id = "a1", symbol = "NVDA", tvSymbol = "NASDAQ:NVDA", alertType = PriceAlertType.PRICE_ABOVE.name, threshold = 150.0, enabled = true)
        assertTrue(PriceAlertEvaluator.evaluate(aboveAlert, livePrice = 152.0, candles = bullishCandles, nowMillis = now).triggered)
        assertFalse(PriceAlertEvaluator.evaluate(aboveAlert, livePrice = 148.0, candles = bullishCandles, nowMillis = now).triggered)

        // Cooldown suppression within 45 minutes
        val cooledDown = aboveAlert.copy(lastTriggeredAtMillis = now - 10 * 60_000L)
        assertFalse(PriceAlertEvaluator.evaluate(cooledDown, livePrice = 155.0, candles = bullishCandles, nowMillis = now).triggered)

        val belowAlert = aboveAlert.copy(id = "a2", alertType = PriceAlertType.PRICE_BELOW.name, threshold = 100.0)
        assertTrue(PriceAlertEvaluator.evaluate(belowAlert, livePrice = 99.5, candles = bearishCandles, nowMillis = now).triggered)

        val rsiOverbought = aboveAlert.copy(id = "a3", alertType = PriceAlertType.RSI_OVERBOUGHT.name, threshold = 70.0)
        assertTrue(PriceAlertEvaluator.evaluate(rsiOverbought, livePrice = 210.0, candles = bullishCandles, nowMillis = now).triggered)

        val rsiOversold = aboveAlert.copy(id = "a4", alertType = PriceAlertType.RSI_OVERSOLD.name, threshold = 30.0)
        assertTrue(PriceAlertEvaluator.evaluate(rsiOversold, livePrice = 90.0, candles = bearishCandles, nowMillis = now).triggered)

        val volBreakout = aboveAlert.copy(id = "a5", alertType = PriceAlertType.VOLUME_BREAKOUT.name, threshold = 2.0)
        assertTrue(PriceAlertEvaluator.evaluate(volBreakout, livePrice = 210.0, candles = bullishCandles, nowMillis = now).triggered)
    }

    @Test
    fun interactiveCandlestickChart_togglesSubPanelsAndOverlaysWithoutCrash() {
        val candles = buildMarketCandles(count = 60)

        composeRule.setContent {
            TradePulseTheme(darkTheme = false) {
                Column(
                    modifier = Modifier
                        .width(360.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    InteractiveCandlestickChart(
                        candles = candles,
                        language = AppLanguage.ID,
                        isLoading = false,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // Initially RSI & MACD sub-panels are collapsed
        assertEquals(0, composeRule.onAllNodesWithTag("chart_rsi_subpanel").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("chart_macd_subpanel").fetchSemanticsNodes().size)

        // Toggle Bollinger, ATR Stop, RSI, and MACD on
        composeRule.onNodeWithTag("chart_toggle_bollinger").performClick()
        composeRule.onNodeWithTag("chart_toggle_atr_stop").performClick()
        composeRule.onNodeWithTag("chart_toggle_rsi_panel").performClick()
        composeRule.onNodeWithTag("chart_toggle_macd_panel").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("chart_rsi_subpanel").assertExists()
        composeRule.onNodeWithTag("chart_macd_subpanel").assertExists()
        assertEquals(1, composeRule.onAllNodesWithTag("chart_rsi_subpanel").fetchSemanticsNodes().size)
        assertEquals(1, composeRule.onAllNodesWithTag("chart_macd_subpanel").fetchSemanticsNodes().size)
    }

    @Test
    fun institutionalCards_renderCleanlyOnCompactPhoneWidth() {
        val candles = buildMarketCandles(count = 100)
        val backtestReport = WalkForwardBacktestEngine.runWalkForwardValidation("NVDA", candles)

        val btcAsset = ResolvedAsset("BTC", "BINANCE:BTCUSDT", "BTC-USD", "BTCUSDT", "Bitcoin", "BINANCE", AssetCategory.CRYPTO, "BINANCE:BTCUSDT")
        val nvdaAsset = ResolvedAsset("NVDA", "NASDAQ:NVDA", "NVDA", null, "NVIDIA", "NASDAQ", AssetCategory.US_STOCK, "FOREXCOM:SPX500")
        val btcCandles = buildMarketCandles(count = 40, basePrice = 60_000.0, trendSlope = 100.0, phaseShift = 0.0)
        val nvdaCandles = buildMarketCandles(count = 40, basePrice = 120.0, trendSlope = 0.6, phaseShift = 1.4)
        val quantReport = AdvancedPortfolioOptimizerEngine.analyzePortfolio(
            holdings = listOf(
                PortfolioHolding(id = "h1", symbol = "BTC", tvSymbol = btcAsset.tvSymbol, category = AssetCategory.CRYPTO.name, quantity = 0.2, averagePrice = 61_000.0),
                PortfolioHolding(id = "h2", symbol = "NVDA", tvSymbol = nvdaAsset.tvSymbol, category = AssetCategory.US_STOCK.name, quantity = 50.0, averagePrice = 125.0)
            ),
            snapshots = mapOf(
                btcAsset.tvSymbol to MarketAssetSnapshot(btcAsset, btcCandles.last().close, btcCandles.first().close, 2.0, btcCandles.map { it.close }, btcCandles),
                nvdaAsset.tvSymbol to MarketAssetSnapshot(nvdaAsset, nvdaCandles.last().close, nvdaCandles.first().close, 3.0, nvdaCandles.map { it.close }, nvdaCandles)
            ),
            usdToIdrRate = 16_200.0,
            simulationPaths = 600
        )!!

        val journalEntry = TradingJournalEntry(
            id = "j1",
            symbol = "NVDA",
            tvSymbol = "NASDAQ:NVDA",
            direction = "LONG",
            entryPrice = 125.0,
            exitPrice = 135.0,
            quantity = 10.0,
            pnlPercent = 8.0,
            entryReason = "Breakout resistance volume 2.3x",
            exitReason = "Target tercapai",
            psychologyTag = TradePsychologyTag.DISCIPLINED.name,
            appSignalAtEntry = "STRONG_BUY",
            appScoreAtEntry = 84,
            followedAppSignal = true,
            status = "CLOSED"
        )
        val journalAnalytics = TradingJournalAnalyticsEngine.evaluate(listOf(journalEntry.toAnalyticsRecord()))

        composeRule.setContent {
            TradePulseTheme(darkTheme = true) {
                Column(
                    modifier = Modifier
                        .width(360.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    WalkForwardBacktestCard(report = backtestReport, language = AppLanguage.ID)
                    PortfolioQuantRiskCard(
                        report = quantReport,
                        currency = DisplayCurrency.USD,
                        usdToIdrRate = 16_200.0,
                        language = AppLanguage.ID,
                        onApplyTargets = {}
                    )
                    TradingJournalSectionCard(
                        entries = listOf(journalEntry),
                        analytics = journalAnalytics,
                        language = AppLanguage.ID,
                        onOpenAddDialog = {},
                        onCloseTrade = {},
                        onDeleteEntry = {}
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("walk_forward_backtest_card").assertExists()
        composeRule.onNodeWithTag("portfolio_quant_risk_card").assertExists()
        composeRule.onNodeWithTag("trading_journal_card").assertExists()
    }
}
