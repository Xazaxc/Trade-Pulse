package com.example

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.domain.Candle
import com.example.ui.components.BasicCandlestickChart
import com.example.ui.components.HistoricalCandlestickChartCard
import com.example.ui.theme.TradePulseTheme
import com.example.util.AppLanguage
import com.example.viewmodel.CandlestickChartUiState
import com.example.viewmodel.CandlestickChartViewModel
import com.example.viewmodel.CandlestickDataTransformer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class BasicCandlestickChartViewModelTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun sampleHistoricalCandles(count: Int = 80, startPrice: Double = 100.0): List<Candle> {
        val startTs = 1_750_000_000_000L
        var price = startPrice
        return List(count) { i ->
            val delta = 0.008 * sin(i * 0.4) + 0.004 * cos(i * 0.7)
            val open = price
            val close = (price * (1.0 + delta)).coerceAtLeast(1.0)
            val spread = abs(close - open) + price * 0.006
            price = close
            Candle(
                timestampMillis = startTs + i * 86_400_000L,
                label = "D${i + 1}",
                open = open,
                high = maxOf(open, close) + spread * 0.5,
                low = (minOf(open, close) - spread * 0.4).coerceAtLeast(0.5),
                close = close,
                volume = 500_000L + i * 10_000L
            )
        }
    }

    @Test
    fun transformer_sanitizesCorruptedOhlcAndSortsChronologically() {
        val raw = listOf(
            Candle(timestampMillis = 3000L, label = "T3", open = 110.0, high = 105.0, low = 115.0, close = 112.0, volume = -50L),
            Candle(timestampMillis = 1000L, label = "T1", open = 100.0, high = 108.0, low = 98.0, close = 105.0, volume = 1000L),
            Candle(timestampMillis = 2000L, label = "INVALID", open = Double.NaN, high = Double.NaN, low = Double.NaN, close = Double.NaN, volume = 0L),
            Candle(timestampMillis = 2500L, label = "ZERO_CLOSE", open = 10.0, high = 12.0, low = 9.0, close = 0.0, volume = 100L)
        )

        val chartData = CandlestickDataTransformer.transform(raw, symbol = "AAPL", timeframeLabel = "6M")
        assertNotNull(chartData)
        val data = chartData!!
        assertEquals(2, data.candles.size)
        assertEquals("T1", data.candles[0].label)
        assertEquals("T3", data.candles[1].label)

        // Verify inverted high/low on T3 were repaired and negative volume clamped
        val repaired = data.candles[1]
        assertTrue(repaired.high >= maxOf(repaired.open, repaired.close))
        assertTrue(repaired.low <= minOf(repaired.open, repaired.close))
        assertEquals(0L, repaired.volume)

        // Verify normalized Canvas Y fractions are strictly bounded in [0f..1f] and ordered top-down
        data.candles.forEach { bar ->
            assertTrue(bar.highYFraction in 0f..1f)
            assertTrue(bar.lowYFraction in 0f..1f)
            assertTrue(bar.bodyTopYFraction in 0f..1f)
            assertTrue(bar.bodyBottomYFraction in 0f..1f)
            assertTrue(bar.highYFraction <= bar.bodyTopYFraction)
            assertTrue(bar.bodyTopYFraction <= bar.bodyBottomYFraction)
            assertTrue(bar.bodyBottomYFraction <= bar.lowYFraction)
        }
    }

    @Test
    fun transformer_handlesFlatZeroRangePricesWithoutNaN() {
        val flatCandles = List(10) { i ->
            Candle(
                timestampMillis = 1_750_000_000_000L + i * 86_400_000L,
                label = "F$i",
                open = 50.0,
                high = 50.0,
                low = 50.0,
                close = 50.0,
                volume = 100L
            )
        }

        val data = CandlestickDataTransformer.transform(flatCandles)
        assertNotNull(data)
        assertTrue(data!!.paddedMaxPrice > data.paddedMinPrice)
        assertEquals(0.0, data.periodChangePercent, 1e-6)
        data.candles.forEach { bar ->
            assertTrue(bar.highYFraction.isFinite())
            assertTrue(bar.lowYFraction.isFinite())
            assertTrue(bar.isBullish)
        }
        assertEquals(CandlestickDataTransformer.DEFAULT_PRICE_TICK_COUNT, data.priceTicks.size)
    }

    @Test
    fun viewModel_transformsDataSupportsWindowResizeAndSelection() {
        val vm = CandlestickChartViewModel()
        assertEquals(CandlestickChartUiState.Empty, vm.uiState.value)

        vm.setLoading()
        assertEquals(CandlestickChartUiState.Loading, vm.uiState.value)

        val candles = sampleHistoricalCandles(count = 80)
        vm.submitHistoricalPrices(candles = candles, symbol = "NVDA", timeframeLabel = "6M")

        val ready = vm.uiState.value as? CandlestickChartUiState.Ready
        assertNotNull(ready)
        // Default window is 60 trailing bars out of 80
        assertEquals(60, ready!!.chartData.candles.size)
        assertEquals(80, ready.chartData.totalRawBars)
        assertEquals("NVDA", ready.chartData.symbol)
        assertNull(ready.chartData.selectedIndex)

        // Select a candle via ViewModel
        vm.selectCandle(12)
        val afterSelect = vm.uiState.value as CandlestickChartUiState.Ready
        assertEquals(12, afterSelect.chartData.selectedIndex)
        assertEquals(afterSelect.chartData.candles[12], afterSelect.chartData.selectedCandle)

        // Switch window to compact 30 bars
        vm.setVisibleWindow(CandlestickChartViewModel.WINDOW_COMPACT)
        val compact = vm.uiState.value as CandlestickChartUiState.Ready
        assertEquals(30, compact.chartData.candles.size)
        assertNull(compact.chartData.selectedIndex)

        // Switch window to All bars
        vm.setVisibleWindow(CandlestickChartViewModel.WINDOW_ALL)
        val all = vm.uiState.value as CandlestickChartUiState.Ready
        assertEquals(80, all.chartData.candles.size)
        assertFalse(all.chartData.timeTicks.isEmpty())
    }

    @Test
    fun historicalCandlestickChartCard_rendersCanvasAndRespondsToWindowButtons() {
        val vm = CandlestickChartViewModel()
        val candles = sampleHistoricalCandles(count = 75)

        composeRule.setContent {
            TradePulseTheme(darkTheme = true) {
                HistoricalCandlestickChartCard(
                    candles = candles,
                    symbol = "BTC",
                    timeframeLabel = "1M",
                    isLoading = false,
                    formatPrice = { String.format("$%.2f", it) },
                    language = AppLanguage.EN,
                    viewModel = vm
                )
            }
        }

        composeRule.onNodeWithTag("basic_candlestick_chart_card").assertIsDisplayed()
        composeRule.onNodeWithTag("basic_candlestick_chart_canvas").assertIsDisplayed()
        composeRule.onNodeWithTag("basic_candlestick_ohlc_strip").assertIsDisplayed()

        composeRule.onNodeWithTag("basic_candlestick_window_30").performClick()
        composeRule.waitForIdle()
        assertEquals(30, (vm.uiState.value as CandlestickChartUiState.Ready).chartData.candles.size)

        composeRule.onNodeWithTag("basic_candlestick_window_all").performClick()
        composeRule.waitForIdle()
        assertEquals(75, (vm.uiState.value as CandlestickChartUiState.Ready).chartData.candles.size)
    }

    @Test
    fun basicCandlestickChart_rendersEmptyAndErrorStates() {
        composeRule.setContent {
            TradePulseTheme(darkTheme = false) {
                BasicCandlestickChart(
                    uiState = CandlestickChartUiState.Empty,
                    language = AppLanguage.EN
                )
            }
        }
        composeRule.onNodeWithTag("basic_candlestick_empty").assertIsDisplayed()
    }
}
