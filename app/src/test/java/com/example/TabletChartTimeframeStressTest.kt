package com.example

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.data.AssetCategory
import com.example.data.ChartTimeframe
import com.example.data.ResolvedAsset
import com.example.domain.Candle
import com.example.ui.components.NativeCandlestickChart
import com.example.ui.theme.TradePulseTheme
import com.example.util.AppLanguage
import com.example.util.DisplayCurrency
import kotlin.math.sin
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "sw600dp-w1024dp-h720dp-land-xhdpi", sdk = [36])
class TabletChartTimeframeStressTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun buildAsset(): ResolvedAsset = ResolvedAsset(
        symbol = "NVDA",
        tvSymbol = "NASDAQ:NVDA",
        dataSymbol = "NVDA",
        displayName = "NVIDIA Corp",
        exchange = "NASDAQ",
        category = AssetCategory.US_STOCK,
        benchmarkSymbol = "^GSPC"
    )

    private fun buildCandles(count: Int, injectBadBar: Boolean = false): List<Candle> {
        return List(count) { i ->
            val close = 135.0 + i * 0.42 + sin(i * 0.3) * 3.1
            val open = close - ((i % 3) - 1) * 0.85
            if (injectBadBar && i == count / 2) {
                Candle(
                    timestampMillis = 1_750_000_000_000L + i * 3_600_000L,
                    label = "BAD$i",
                    open = Double.NaN,
                    high = close - 5.0,
                    low = close + 5.0,
                    close = Double.NaN,
                    volume = -500L
                )
            } else {
                Candle(
                    timestampMillis = 1_750_000_000_000L + i * 3_600_000L,
                    label = "B$i",
                    open = open,
                    high = maxOf(open, close) + 1.2,
                    low = minOf(open, close) - 1.1,
                    close = close,
                    volume = 1_000_000L + i * 10_000L
                )
            }
        }
    }

    @Test
    fun tabletSplitPaneRapidTimeframeSwitchingWithMixedAndShortCandlesNeverCrashes() {
        val asset = buildAsset()
        val datasets = mapOf(
            ChartTimeframe.M6 to buildCandles(120),
            ChartTimeframe.W1 to buildCandles(7, injectBadBar = true),
            ChartTimeframe.D1 to buildCandles(14, injectBadBar = true),
            ChartTimeframe.M1 to buildCandles(1),
            ChartTimeframe.Y1 to buildCandles(252),
            ChartTimeframe.ALL to emptyList()
        )
        var timeframeState by mutableStateOf(ChartTimeframe.M6)
        var candlesState by mutableStateOf(datasets.getValue(ChartTimeframe.M6))
        var candleStyleState by mutableStateOf(true)

        composeRule.setContent {
            TradePulseTheme {
                Box(modifier = Modifier.size(width = 620.dp, height = 560.dp)) {
                    NativeCandlestickChart(
                        asset = asset,
                        candles = candlesState,
                        lastPrice = 188.45,
                        changePercent = 2.34,
                        selectedTimeframe = timeframeState,
                        isLoading = false,
                        currency = DisplayCurrency.USD,
                        usdToIdrRate = 16_200.0,
                        language = AppLanguage.ID,
                        onSelectTimeframe = { tf ->
                            timeframeState = tf
                            candlesState = datasets[tf].orEmpty()
                        },
                        onExpandTradingView = {},
                        fillMaxHeight = true,
                        isCandlestickStyle = candleStyleState,
                        onToggleChartStyle = { candleStyleState = it },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        val sequence = listOf(
            ChartTimeframe.W1,
            ChartTimeframe.D1,
            ChartTimeframe.M1,
            ChartTimeframe.Y1,
            ChartTimeframe.ALL,
            ChartTimeframe.D1,
            ChartTimeframe.W1,
            ChartTimeframe.M6
        )

        // Rapid switching in CANDLE mode
        for (tf in sequence) {
            composeRule.runOnUiThread {
                timeframeState = tf
                candlesState = datasets[tf].orEmpty()
            }
            composeRule.waitForIdle()
            if (composeRule.onAllNodesWithTag("interactive_candlestick_canvas").fetchSemanticsNodes().isNotEmpty()) {
                composeRule.onNodeWithTag("interactive_candlestick_canvas").performTouchInput {
                    swipeLeft()
                    swipeRight()
                }
            }
        }

        // Switch to LINE mode and rapidly cycle all timeframes again including NaN & 1-bar & empty
        composeRule.runOnUiThread {
            candleStyleState = false
        }
        composeRule.waitForIdle()
        for (tf in sequence) {
            composeRule.runOnUiThread {
                timeframeState = tf
                candlesState = datasets[tf].orEmpty()
            }
            composeRule.waitForIdle()
        }

        assertTrue("Chart timeframe should finish cleanly on M6", timeframeState == ChartTimeframe.M6)
    }
}
