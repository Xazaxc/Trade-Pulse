package com.example

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.domain.Candle
import com.example.ui.components.CandlestickInteractionMode
import com.example.ui.components.InteractiveCandlestickChart
import com.example.ui.components.InteractiveCandlestickChartState
import com.example.ui.components.computeEmaSeries
import com.example.ui.components.rememberInteractiveCandlestickState
import com.example.ui.components.sanitizeHistoricalCandles
import com.example.ui.theme.TradePulseTheme
import com.example.util.AppLanguage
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
class InteractiveCandlestickChartTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun buildHistoricalStockCandles(count: Int = 140): List<Candle> {
        return List(count) { i ->
            val close = 150.0 + i * 0.45 + sin(i * 0.35) * 4.2
            val open = close - ((i % 3) - 1) * 1.15
            val high = maxOf(open, close) + 1.4
            val low = minOf(open, close) - 1.3
            Candle(
                timestampMillis = 1_750_000_000_000L + i * 86_400_000L,
                label = "D$i",
                open = open,
                high = high,
                low = low,
                close = close,
                volume = 1_250_000L + (i % 7) * 280_000L
            )
        }
    }

    @Test
    fun sanitizeHistoricalCandles_repairsNaNInvertedHighLowAndUnsortedTimestamps() {
        val raw = listOf(
            Candle(3000L, "B3", open = 102.0, high = 99.0, low = 105.0, close = 104.0, volume = 500L),
            Candle(1000L, "B1", open = Double.NaN, high = -5.0, low = 200.0, close = 100.0, volume = -10L),
            Candle(2000L, "B2", open = 100.0, high = 105.0, low = 98.0, close = Double.POSITIVE_INFINITY, volume = 200L),
            Candle(2500L, "B_ZERO", open = 10.0, high = 12.0, low = 9.0, close = -2.0, volume = 100L)
        )

        val cleaned = sanitizeHistoricalCandles(raw)
        assertEquals(2, cleaned.size)
        assertEquals("B1", cleaned[0].label)
        assertEquals(100.0, cleaned[0].open, 1e-6)
        assertEquals(100.0, cleaned[0].high, 1e-6)
        assertEquals(100.0, cleaned[0].low, 1e-6)
        assertEquals(0L, cleaned[0].volume)

        assertEquals("B3", cleaned[1].label)
        assertTrue(cleaned[1].high >= maxOf(cleaned[1].open, cleaned[1].close))
        assertTrue(cleaned[1].low <= minOf(cleaned[1].open, cleaned[1].close))
    }

    @Test
    fun computeEmaSeries_producesFiniteMonotonicTrendTracking() {
        val candles = buildHistoricalStockCandles(60)
        val ema9 = computeEmaSeries(candles, period = 9)
        val ema20 = computeEmaSeries(candles, period = 20)

        assertEquals(candles.size, ema9.size)
        assertEquals(candles.size, ema20.size)
        assertTrue(ema9.all { it.isFinite() && it > 0.0 })
        assertTrue(ema20.all { it.isFinite() && it > 0.0 })
        // In an upward-drifting series, shorter EMA9 stays ahead of EMA20 near the end
        assertTrue(ema9.last() > ema20.last())
    }

    @Test
    fun interactiveCandlestickState_zoomPanAndResetBoundariesAreExact() {
        val state = InteractiveCandlestickChartState(initialTotalCount = 140)
        assertEquals(48, state.effectiveVisibleCount())
        assertTrue(state.isLiveEdgeAnchored())
        assertEquals(92..139, state.visibleRange())

        state.zoomIn()
        val afterZoomIn = state.effectiveVisibleCount()
        assertTrue(afterZoomIn < 48)

        state.panByBars(20)
        assertEquals(20, state.scrollOffsetFromEnd)
        assertFalse(state.isLiveEdgeAnchored())
        assertTrue(state.isViewportModified())

        // Panning past start clamps cleanly to valid range
        state.panByBars(500)
        assertEquals(0, state.visibleRange().first)

        state.zoomOut()
        assertTrue(state.effectiveVisibleCount() > afterZoomIn)

        state.resetViewport()
        assertEquals(48, state.effectiveVisibleCount())
        assertEquals(0, state.scrollOffsetFromEnd)
        assertFalse(state.isViewportModified())
    }

    @Test
    fun interactiveCandlestickChart_rendersToolbarControlsZoomAndTapInspection() {
        val candles = buildHistoricalStockCandles(140)
        lateinit var chartState: InteractiveCandlestickChartState

        composeRule.setContent {
            TradePulseTheme(darkTheme = true) {
                chartState = rememberInteractiveCandlestickState(candlesCount = candles.size)
                Box(modifier = Modifier.size(width = 400.dp, height = 420.dp)) {
                    InteractiveCandlestickChart(
                        candles = candles,
                        state = chartState,
                        language = AppLanguage.EN,
                        chartHeight = 250.dp
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("interactive_candlestick_canvas").assertExists()
        composeRule.onNodeWithTag("candlestick_ohlc_hud").assertExists()
        composeRule.onNodeWithTag("interactive_candlestick_time_axis").assertExists()

        // Zoom in button narrows visible bar count and reveals Reset/Live button
        val initialVisible = chartState.effectiveVisibleCount()
        composeRule.onNodeWithTag("candlestick_zoom_in_btn").performClick()
        composeRule.waitForIdle()
        assertTrue(chartState.effectiveVisibleCount() < initialVisible)
        composeRule.onNodeWithTag("candlestick_reset_btn").assertExists()

        // Default preset on chart entry starts clean with EMA & Volume OFF (Indikator (0))
        assertFalse(chartState.showEmaOverlays)
        assertFalse(chartState.showVolumeBars)
        assertFalse(chartState.showBollingerBands)
        assertFalse(chartState.showAtrTrailingStop)
        assertFalse(chartState.showRsiSubPanel)
        assertFalse(chartState.showMacdSubPanel)

        // Toggle EMA & Volume ON then OFF, and switch Mode controls
        composeRule.onNodeWithTag("candlestick_ema_toggle_btn").performClick()
        composeRule.waitForIdle()
        assertTrue(chartState.showEmaOverlays)
        composeRule.onNodeWithTag("candlestick_ema_toggle_btn").performClick()
        composeRule.waitForIdle()
        assertFalse(chartState.showEmaOverlays)

        composeRule.onNodeWithTag("candlestick_volume_toggle_btn").performClick()
        composeRule.waitForIdle()
        assertTrue(chartState.showVolumeBars)
        composeRule.onNodeWithTag("candlestick_volume_toggle_btn").performClick()
        composeRule.waitForIdle()
        assertFalse(chartState.showVolumeBars)

        composeRule.onNodeWithTag("candlestick_mode_toggle_btn").performClick()
        composeRule.waitForIdle()
        assertEquals(CandlestickInteractionMode.CROSSHAIR, chartState.interactionMode)

        // Tap inside canvas selects a candle
        composeRule.onNodeWithTag("interactive_candlestick_canvas").performTouchInput {
            click(center)
        }
        composeRule.waitForIdle()
        assertNotNull(chartState.inspectedGlobalIndex)

        // Reset restores default viewport and clears pinned inspection
        composeRule.onNodeWithTag("candlestick_reset_btn").performClick()
        composeRule.waitForIdle()
        assertEquals(48, chartState.effectiveVisibleCount())
        assertTrue(chartState.isLiveEdgeAnchored())
    }

    @Test
    fun interactiveCandlestickChart_handlesEmptySingleAndFlatEdgeCasesInLightAndDark() {
        var activeCandles by mutableStateOf<List<Candle>>(emptyList())
        var darkTheme by mutableStateOf(false)

        composeRule.setContent {
            TradePulseTheme(darkTheme = darkTheme) {
                Box(modifier = Modifier.width(340.dp)) {
                    InteractiveCandlestickChart(
                        candles = activeCandles,
                        language = AppLanguage.ID
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("interactive_candlestick_empty").assertExists()

        // Single flat candle in Light Mode
        activeCandles = listOf(
            Candle(1_760_000_000_000L, "10:00", 250.0, 250.0, 250.0, 250.0, 0L)
        )
        composeRule.waitForIdle()
        assertTrue(composeRule.onAllNodesWithTag("interactive_candlestick_empty").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithTag("interactive_candlestick_canvas").assertExists()

        // Switch to Pure Black Dark Mode with 2 candles
        darkTheme = true
        activeCandles = listOf(
            Candle(1_760_000_000_000L, "10:00", 250.0, 255.0, 248.0, 253.0, 50_000L),
            Candle(1_760_000_060_000L, "10:01", 253.0, 257.0, 251.0, 252.0, 82_000L)
        )
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("interactive_candlestick_canvas").assertExists()
    }

    @Test
    fun interactiveCandlestickChart_compactPhoneLayoutFitsAllButtonsAndBadgesWithoutOverlap() {
        val candles = buildHistoricalStockCandles(90)
        composeRule.setContent {
            TradePulseTheme(darkTheme = true) {
                Box(modifier = Modifier.size(width = 320.dp, height = 420.dp)) {
                    InteractiveCandlestickChart(
                        candles = candles,
                        language = AppLanguage.ID,
                        isLiveStreamActive = true,
                        chartHeight = 230.dp
                    )
                }
            }
        }
        composeRule.waitForIdle()

        val toolbarBounds = composeRule.onNodeWithTag("interactive_candlestick_toolbar").fetchSemanticsNode().boundsInRoot
        val modeBounds = composeRule.onNodeWithTag("candlestick_mode_toggle_btn").fetchSemanticsNode().boundsInRoot
        val emaBounds = composeRule.onNodeWithTag("candlestick_ema_toggle_btn").fetchSemanticsNode().boundsInRoot
        val volBounds = composeRule.onNodeWithTag("candlestick_volume_toggle_btn").fetchSemanticsNode().boundsInRoot
        val zoomOutBounds = composeRule.onNodeWithTag("candlestick_zoom_out_btn").fetchSemanticsNode().boundsInRoot
        val zoomInBounds = composeRule.onNodeWithTag("candlestick_zoom_in_btn").fetchSemanticsNode().boundsInRoot

        // Every toolbar control must fit cleanly inside the 320dp phone width without horizontal scroll
        assertTrue(modeBounds.right <= toolbarBounds.right + 1f)
        assertTrue(emaBounds.right <= toolbarBounds.right + 1f)
        assertTrue(volBounds.right <= toolbarBounds.right + 1f)
        assertTrue(zoomOutBounds.right <= toolbarBounds.right + 1f)
        assertTrue(zoomInBounds.right <= toolbarBounds.right + 1f)
        // Row 1 toggles sit side-by-side without overlapping each other
        assertTrue(modeBounds.right <= emaBounds.left + 1f)
        assertTrue(emaBounds.right <= volBounds.left + 1f)

        // LIVE, EMA, and H/L badges live cleanly above the canvas with zero candle or Y-axis overlap
        val canvasBounds = composeRule.onNodeWithTag("interactive_candlestick_canvas").fetchSemanticsNode().boundsInRoot
        val overlayBounds = composeRule.onNodeWithTag("interactive_candlestick_overlay_badges").fetchSemanticsNode().boundsInRoot
        composeRule.onNodeWithTag("interactive_candlestick_live_pill").assertExists()
        assertTrue(
            "Status/indicator chip bar must sit completely above the chart canvas without overlapping candles",
            overlayBounds.bottom <= canvasBounds.top + 1f
        )
        assertTrue(
            "Overlay badges must not collide with the right Y-axis price gutter",
            overlayBounds.right < canvasBounds.right - 30f
        )

        // Compact Indicators dropdown toggles RSI chip & sub-panel cleanly
        composeRule.onNodeWithTag("interactive_candlestick_indicators_dropdown_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("interactive_candlestick_indicators_dropdown").assertExists()
        composeRule.onNodeWithTag("interactive_dropdown_rsi").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("interactive_candlestick_rsi_pill").assertExists()
    }
}
