package com.example

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.data.AssetCategory
import com.example.data.ChartTimeframe
import com.example.data.HoldingsValuationCalculator
import com.example.data.TradingViewLiveQuote
import com.example.data.TradingViewRealtimeClient
import com.example.data.ValuedUserHolding
import com.example.data.HoldingsHistoricalSummary
import com.example.data.local.HistoricalCandleEntity
import com.example.data.local.TechnicalAnalysisCodec
import com.example.data.local.TradePulseDatabase
import com.example.data.local.UserHoldingEntity
import com.example.domain.Candle
import com.example.domain.StrategyMode
import com.example.domain.TechnicalEngine
import com.example.ui.components.PersistentHoldingsSummaryWidget
import com.example.ui.theme.TradePulseTheme
import com.example.util.AppLanguage
import com.example.util.DisplayCurrency
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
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
class ComprehensiveFeaturesAndFixesTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun roomUserHoldingEntityAndHistoricalCandles_calculateTotalAssetValue() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, TradePulseDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val holdingDao = db.userHoldingDao()
            val cacheDao = db.marketCacheDao()

            val aaplHolding = UserHoldingEntity(
                externalId = "hold_aapl",
                symbol = "AAPL",
                tvSymbol = "NASDAQ:AAPL",
                dataSymbol = "AAPL",
                displayName = "Apple Inc.",
                exchange = "NASDAQ",
                category = AssetCategory.US_STOCK.name,
                quantity = 10.0,
                averageCostPrice = 180.0
            )
            val bbcaHolding = UserHoldingEntity(
                externalId = "hold_bbca",
                symbol = "BBCA",
                tvSymbol = "IDX:BBCA",
                dataSymbol = "BBCA.JK",
                displayName = "Bank Central Asia",
                exchange = "IDX",
                category = AssetCategory.IDX_STOCK.name,
                quantity = 100.0,
                averageCostPrice = 9_000.0
            )

            holdingDao.upsertHolding(aaplHolding)
            holdingDao.upsertHolding(bbcaHolding)

            val baseTs = 1_750_000_000_000L
            val candles = listOf(
                HistoricalCandleEntity("NASDAQ:AAPL", "DAILY_6M", baseTs, "D1", 190.0, 195.0, 189.0, 192.0, 1_000L),
                HistoricalCandleEntity("NASDAQ:AAPL", "DAILY_6M", baseTs + 86_400_000L, "D2", 192.0, 212.0, 191.0, 210.0, 1_200L),
                HistoricalCandleEntity("IDX:BBCA", "DAILY_6M", baseTs, "D1", 9_200.0, 9_500.0, 9_150.0, 9_400.0, 2_000L),
                HistoricalCandleEntity("IDX:BBCA", "DAILY_6M", baseTs + 86_400_000L, "D2", 9_400.0, 10_200.0, 9_350.0, 10_000.0, 2_200L)
            )
            cacheDao.insertCandles(candles)
            holdingDao.updateLastKnownPriceForSymbol("NASDAQ:AAPL", 210.0, baseTs + 86_400_000L)

            val persistedHoldings = holdingDao.observeAllHoldings().first()
            val persistedCandles = cacheDao.getCandles("NASDAQ:AAPL", "DAILY_6M") +
                cacheDao.getCandles("IDX:BBCA", "DAILY_6M")

            assertEquals(2, persistedHoldings.size)
            assertEquals(210.0, persistedHoldings.first { it.symbol == "AAPL" }.lastKnownPrice, 1e-6)

            val summary = HoldingsValuationCalculator.calculate(
                holdings = persistedHoldings,
                historicalCandles = persistedCandles,
                usdToIdrRate = 16_000.0
            )
            // AAPL: 10 * 210 = $2100. BBCA: (100 * 10000) / 16000 = $62.50. Total = $2162.50
            assertEquals(2, summary.holdingsCount)
            assertEquals(2162.5, summary.totalAssetValueUsd, 0.05)
            // Cost: AAPL 10*180=$1800 + BBCA (100*9000)/16000=$56.25 -> $1856.25
            assertEquals(1856.25, summary.totalCostBasisUsd, 0.05)
            assertEquals(306.25, summary.totalUnrealizedPnlUsd, 0.05)
            assertTrue(summary.historicalValueTimeline.size >= 2)
        } finally {
            db.close()
        }
    }

    @Test
    fun tradingViewTimeframesAndLiveCandleRollover_behaveCorrectly() {
        assertTrue(ChartTimeframe.D1.isIntraday)
        assertTrue(ChartTimeframe.W1.isIntraday)
        assertTrue(ChartTimeframe.M1.isIntraday)
        assertFalse(ChartTimeframe.M6.isIntraday)
        assertFalse(ChartTimeframe.Y1.isIntraday)
        assertFalse(ChartTimeframe.ALL.isIntraday)

        assertEquals("5m", ChartTimeframe.D1.yahooInterval)
        assertEquals("30m", ChartTimeframe.W1.yahooInterval)
        assertEquals("1h", ChartTimeframe.M1.yahooInterval)
        assertEquals("1d", ChartTimeframe.M6.yahooInterval)
        assertEquals("1wk", ChartTimeframe.ALL.yahooInterval)

        val tvClient = TradingViewRealtimeClient(OkHttpClient())
        val baseTs = 1_750_000_000_000L
        val candles = listOf(
            Candle(baseTs, "10:00", 100.0, 102.0, 99.5, 101.0, 500L)
        )

        // Same bucket tick updates forming candle high/low/close
        val sameBucket = tvClient.patchCandlesWithLiveQuote(
            candles = candles,
            quote = TradingViewLiveQuote(
                tvSymbol = "NASDAQ:AAPL",
                lastPrice = 103.5,
                changePercent = 2.0,
                changeAbs = 2.5,
                previousClose = 101.0,
                openPrice = 100.0,
                highPrice = 104.0,
                lowPrice = 99.0,
                volume = 700L,
                timestampMillis = baseTs + 5 * 60_000L
            ),
            bucketDurationMs = ChartTimeframe.D1.bucketDurationMs
        )
        assertEquals(1, sameBucket.size)
        assertEquals(103.5, sameBucket.last().close, 1e-6)
        assertEquals(103.5, sameBucket.last().high, 1e-6)

        // Closed/flat price tick beyond bucket boundary must NOT append a fake flat candle
        val flatBeyondBucket = tvClient.patchCandlesWithLiveQuote(
            candles = sameBucket,
            quote = TradingViewLiveQuote(
                tvSymbol = "NASDAQ:AAPL",
                lastPrice = 103.5,
                changePercent = 2.0,
                changeAbs = 2.5,
                previousClose = 101.0,
                openPrice = 100.0,
                highPrice = 104.0,
                lowPrice = 99.0,
                volume = 700L,
                timestampMillis = baseTs + 20 * 60_000L
            ),
            bucketDurationMs = ChartTimeframe.D1.bucketDurationMs
        )
        assertEquals(1, flatBeyondBucket.size)

        // Live active tick beyond 15m bucket boundary rolls over to a new forming candle
        val rolledNewBar = tvClient.patchCandlesWithLiveQuote(
            candles = sameBucket,
            quote = TradingViewLiveQuote(
                tvSymbol = "NASDAQ:AAPL",
                lastPrice = 104.25,
                changePercent = 2.5,
                changeAbs = 3.25,
                previousClose = 101.0,
                openPrice = 100.0,
                highPrice = 105.0,
                lowPrice = 99.0,
                volume = 900L,
                timestampMillis = baseTs + 20 * 60_000L
            ),
            bucketDurationMs = ChartTimeframe.D1.bucketDurationMs
        )
        assertEquals(2, rolledNewBar.size)
        assertEquals(103.5, rolledNewBar.last().open, 1e-6)
        assertEquals(104.25, rolledNewBar.last().close, 1e-6)
    }

    @Test
    fun technicalEngineAutoFibonacci_tracksUptrendPullbackAndDowntrendBounceAccurately() {
        val baseTs = 1_750_000_000_000L
        // 1. Clear uptrend swing: Low ~100 early -> High ~200 late
        val uptrendCandles = List(40) { i ->
            val p = 100.0 + i * 2.5
            Candle(baseTs + i * 86_400_000L, "U$i", p, p + 2.5, p, p + 2.0, 100_000L + i * 1_000L)
        }
        val upAnalysis = TechnicalEngine.analyzeTechnicals(
            symbol = "NVDA",
            candles = uptrendCandles,
            mode = StrategyMode.TRADING,
            category = AssetCategory.US_STOCK,
            language = AppLanguage.EN
        )
        assertNotNull(upAnalysis)
        val upLevels = upAnalysis!!.levels
        assertTrue("Expected uptrend Fib swing direction", upLevels.isFibUptrend)
        assertTrue(upLevels.fib236 > upLevels.fib382)
        assertTrue(upLevels.fib382 > upLevels.fib500)
        assertTrue(upLevels.fib500 > upLevels.fib618)
        assertTrue(upLevels.fib618 > upLevels.fib786)

        // 2. Clear downtrend swing: High ~200 early -> Low ~100 late
        val downtrendCandles = List(40) { i ->
            val p = 200.0 - i * 2.5
            Candle(baseTs + i * 86_400_000L, "D$i", p, p + 1.0, p - 2.0, p - 1.5, 100_000L + i * 1_000L)
        }
        val downAnalysis = TechnicalEngine.analyzeTechnicals(
            symbol = "TSLA",
            candles = downtrendCandles,
            mode = StrategyMode.TRADING,
            category = AssetCategory.US_STOCK,
            language = AppLanguage.EN
        )
        assertNotNull(downAnalysis)
        val downLevels = downAnalysis!!.levels
        assertFalse("Expected downtrend Fib swing direction", downLevels.isFibUptrend)
        assertTrue("Bounce 23.6% should be closer to Low than 38.2%", downLevels.fib236 < downLevels.fib382)
        assertTrue(downLevels.fib382 < downLevels.fib500)
        assertTrue(downLevels.fib500 < downLevels.fib618)
        assertTrue(downLevels.fib618 < downLevels.fib786)

        // Verify TechnicalAnalysisCodec round-trip preserves directional Fib metadata
        val json = TechnicalAnalysisCodec.toJson(downAnalysis)
        val decoded = TechnicalAnalysisCodec.fromJson(json)
        assertNotNull(decoded)
        assertFalse(decoded!!.levels.isFibUptrend)
        assertEquals(downLevels.swingLow, decoded.levels.swingLow, 1e-4)
        assertEquals(downLevels.swingHigh, decoded.levels.swingHigh, 1e-4)
    }

    @Test
    fun persistentHoldingsSummaryWidget_rendersInDarkModeWithHoldings() {
        val sampleEntity = UserHoldingEntity(
            externalId = "w1",
            symbol = "AAPL",
            tvSymbol = "NASDAQ:AAPL",
            dataSymbol = "AAPL",
            displayName = "Apple Inc.",
            exchange = "NASDAQ",
            category = AssetCategory.US_STOCK.name,
            quantity = 5.0,
            averageCostPrice = 180.0,
            lastKnownPrice = 210.0
        )
        val summary = HoldingsHistoricalSummary(
            holdings = listOf(
                ValuedUserHolding(
                    entity = sampleEntity,
                    resolvedPriceUsd = 210.0,
                    totalValueUsd = 1050.0,
                    totalCostUsd = 900.0,
                    unrealizedPnlUsd = 150.0,
                    unrealizedPnlPct = 16.67,
                    usedHistoricalUpdate = true,
                    priceTimestampMillis = 1_750_000_000_000L
                )
            ),
            holdingsCount = 1,
            totalAssetValueUsd = 1050.0,
            totalCostBasisUsd = 900.0,
            totalUnrealizedPnlUsd = 150.0,
            totalUnrealizedPnlPct = 16.67,
            historicalChangeUsd = 150.0,
            historicalChangePct = 16.67,
            historicalValueTimeline = listOf(900.0, 960.0, 1010.0, 1050.0),
            historicalPriceUpdatesCount = 12,
            lastPriceUpdateMillis = 1_750_000_000_000L
        )

        composeRule.setContent {
            TradePulseTheme(darkTheme = true) {
                PersistentHoldingsSummaryWidget(
                    summary = summary,
                    currency = DisplayCurrency.USD,
                    usdToIdrRate = 16_000.0,
                    language = AppLanguage.EN,
                    onOpenPortfolio = {},
                    onQuickAddHolding = {},
                    onSelectAsset = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("persistent_holdings_summary_widget").assertIsDisplayed()
        composeRule.onNodeWithTag("main_holdings_add_button").assertIsDisplayed()
        composeRule.onNodeWithTag("main_holdings_open_portfolio_button").assertIsDisplayed()
    }
}
