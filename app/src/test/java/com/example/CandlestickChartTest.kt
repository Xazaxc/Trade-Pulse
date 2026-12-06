package com.example

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.domain.Candle
import com.example.ui.components.CandlestickChart
import com.example.ui.components.CandlestickChartConfig
import com.example.ui.components.CandlestickChartState
import com.example.ui.components.CandlestickChartStyle
import com.example.ui.components.CandlestickColorTheme
import com.example.ui.components.CandlestickRsiConfig
import com.example.ui.components.CrosshairPoint
import com.example.ui.components.OhlcData
import com.example.ui.components.computeOhlcRsiSeries
import com.example.ui.components.computeRsiLayerMetrics
import com.example.ui.components.computeVisiblePriceWindowMetrics
import com.example.ui.components.computeVolumeLayerMetrics
import com.example.ui.components.defaultFinancialPriceFormat
import com.example.ui.components.defaultFinancialVolumeFormat
import com.example.ui.components.defaultTooltipTimestampFormat
import com.example.ui.components.resolveCandlestickChartStyle
import com.example.ui.components.resolveCrosshairPointAtTouch
import com.example.ui.components.sanitizeOhlcList
import com.example.ui.components.toOhlcDataList
import java.util.Locale
import com.example.ui.theme.AppleGreen
import com.example.ui.theme.AppleRed
import com.example.ui.theme.ProChartBearish
import com.example.ui.theme.ProChartBullish
import com.example.ui.theme.ProChartContainerBg
import com.example.ui.theme.TradePulseTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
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
class CandlestickChartTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun buildSampleOhlc(count: Int = 80, basePrice: Double = 150.0): List<OhlcData> {
        val startTs = 1_750_000_000_000L
        var price = basePrice
        return List(count) { i ->
            val drift = 0.003 * sin(i * 0.35) + 0.002 * cos(i * 0.62)
            val open = price
            val close = (price * (1.0 + drift)).coerceAtLeast(1.0)
            val spread = abs(close - open) + price * 0.005
            price = close
            OhlcData(
                timestampMillis = startTs + i * 86_400_000L,
                open = open,
                high = maxOf(open, close) + spread * 0.6,
                low = (minOf(open, close) - spread * 0.5).coerceAtLeast(0.5),
                close = close,
                volume = 1_000_000L + i * 25_000L,
                label = "D$i"
            )
        }
    }

    @Test
    fun candlestickChart_rendersOhlcAndSupportsZoomScrollAndResetControls() {
        val data = buildSampleOhlc(count = 80)
        val state = CandlestickChartState(initialDataSize = data.size, initialVisibleBars = 36f)

        composeRule.setContent {
            TradePulseTheme(darkTheme = true) {
                CandlestickChart(
                    data = data,
                    state = state
                )
            }
        }

        composeRule.onNodeWithTag("candlestick_chart_root").assertIsDisplayed()
        composeRule.onNodeWithTag("candlestick_chart_canvas").assertIsDisplayed()
        composeRule.onNodeWithTag("candlestick_chart_ohlc_hud").assertIsDisplayed()

        // Zoom in decreases visible bars
        val initialVisible = state.visibleBars
        composeRule.onNodeWithTag("candlestick_chart_zoom_in_btn").performClick()
        composeRule.waitForIdle()
        assertTrue("Zoom in should show fewer bars", state.visibleBars < initialVisible)

        // Zoom out increases visible bars
        val afterZoomIn = state.visibleBars
        composeRule.onNodeWithTag("candlestick_chart_zoom_out_btn").performClick()
        composeRule.waitForIdle()
        assertTrue("Zoom out should show more bars", state.visibleBars > afterZoomIn)

        // Horizontal swipe right reveals older historical bars (positive scrollOffsetBars)
        composeRule.onNodeWithTag("candlestick_chart_canvas").performTouchInput {
            swipeRight()
        }
        composeRule.waitForIdle()
        assertTrue("Horizontal swipe should scroll into history", state.scrollOffsetBars > 0f)

        // Reset button restores default viewport & latest bar anchor
        composeRule.onNodeWithTag("candlestick_chart_reset_btn").performClick()
        composeRule.waitForIdle()
        assertEquals(0f, state.scrollOffsetBars, 0.01f)
        assertEquals(initialVisible, state.visibleBars, 0.01f)
    }

    @Test
    fun candlestickChart_crosshairFollowsTouchDragAndDisplaysFloatingPriceTimestampTooltip() {
        val data = buildSampleOhlc(count = 60, basePrice = 200.0)
        val state = CandlestickChartState(initialDataSize = data.size, initialVisibleBars = 30f)
        val trackedPoints = mutableListOf<CrosshairPoint>()

        composeRule.setContent {
            TradePulseTheme(darkTheme = true) {
                CandlestickChart(
                    data = data,
                    state = state,
                    onCrosshairChange = { point ->
                        if (point != null) trackedPoints.add(point)
                    }
                )
            }
        }

        // Initially no floating tooltip until touched
        composeRule.onNodeWithTag("candlestick_chart_crosshair_tooltip").assertDoesNotExist()

        // Enable dedicated Crosshair Scrub mode via accessible 48dp button
        composeRule.onNodeWithTag("candlestick_chart_crosshair_btn").performClick()
        composeRule.waitForIdle()
        assertTrue("Crosshair mode should be enabled", state.isCrosshairMode)

        // Drag finger from left-bottom toward right-top across plot area
        composeRule.onNodeWithTag("candlestick_chart_canvas").performTouchInput {
            val start = Offset(width * 0.15f, height * 0.65f)
            val mid = Offset(width * 0.42f, height * 0.45f)
            val end = Offset(width * 0.68f, height * 0.25f)
            down(start)
            moveTo(mid)
            moveTo(end)
            up()
        }
        composeRule.waitForIdle()

        // Crosshair must have followed multiple bars and price levels without scrolling viewport
        assertEquals("Crosshair scrub should not scroll chart", 0f, state.scrollOffsetBars, 0.01f)
        assertTrue("Should emit multiple tracked crosshair points", trackedPoints.size >= 3)
        assertTrue(
            "Dragging right must advance bar index",
            trackedPoints.last().barIndex > trackedPoints.first().barIndex
        )
        assertTrue(
            "Dragging upward must increase touched price",
            trackedPoints.last().touchPrice > trackedPoints.first().touchPrice
        )

        // Floating tooltip must be visible and show exact formatted price & timestamp for final point
        val finalPoint = state.crosshairPoint
        assertNotNull("Final crosshair point should remain pinned on release", finalPoint)
        composeRule.onNodeWithTag("candlestick_chart_crosshair_tooltip").assertIsDisplayed()
        composeRule.onNodeWithTag("candlestick_chart_tooltip_price")
            .assertIsDisplayed()
            .assertTextContains(defaultFinancialPriceFormat(finalPoint!!.touchPrice))
        composeRule.onNodeWithTag("candlestick_chart_tooltip_timestamp")
            .assertIsDisplayed()
            .assertTextContains(defaultTooltipTimestampFormat(finalPoint.bar))

        // Toggling crosshair mode off dismisses the floating tooltip
        composeRule.onNodeWithTag("candlestick_chart_crosshair_btn").performClick()
        composeRule.waitForIdle()
        assertNull(state.crosshairPoint)
        composeRule.onNodeWithTag("candlestick_chart_crosshair_tooltip").assertDoesNotExist()
    }

    @Test
    fun candlestickChart_pressAndHoldScrubsCrosshairAndTapTogglesTooltip() {
        val data = buildSampleOhlc(count = 50, basePrice = 120.0)
        val state = CandlestickChartState(initialDataSize = data.size, initialVisibleBars = 25f)

        composeRule.setContent {
            TradePulseTheme(darkTheme = false) {
                CandlestickChart(
                    data = data,
                    state = state
                )
            }
        }

        // Single tap pins crosshair tooltip
        composeRule.onNodeWithTag("candlestick_chart_canvas").performTouchInput {
            click(Offset(width * 0.35f, height * 0.40f))
        }
        composeRule.waitForIdle()
        assertNotNull(state.crosshairPoint)
        composeRule.onNodeWithTag("candlestick_chart_crosshair_tooltip").assertIsDisplayed()

        // Tapping the same candle dismisses the tooltip
        composeRule.onNodeWithTag("candlestick_chart_canvas").performTouchInput {
            click(Offset(width * 0.35f, height * 0.40f))
        }
        composeRule.waitForIdle()
        assertNull(state.crosshairPoint)
        composeRule.onNodeWithTag("candlestick_chart_crosshair_tooltip").assertDoesNotExist()

        // Press and hold >= 220ms then drag activates touch-following crosshair in Pan/Zoom mode
        composeRule.onNodeWithTag("candlestick_chart_canvas").performTouchInput {
            val holdPoint = Offset(width * 0.25f, height * 0.55f)
            val dragTarget = Offset(width * 0.60f, height * 0.30f)
            down(holdPoint)
            advanceEventTime(260L)
            moveTo(dragTarget)
            up()
        }
        composeRule.waitForIdle()
        val heldPoint = state.crosshairPoint
        assertNotNull("Press-and-hold drag should track crosshair", heldPoint)
        assertEquals("Press-and-hold crosshair drag should not pan viewport", 0f, state.scrollOffsetBars, 0.01f)
        composeRule.onNodeWithTag("candlestick_chart_crosshair_tooltip").assertIsDisplayed()

        // Reset button clears active crosshair tooltip
        composeRule.onNodeWithTag("candlestick_chart_reset_btn").performClick()
        composeRule.waitForIdle()
        assertNull(state.crosshairPoint)
        composeRule.onNodeWithTag("candlestick_chart_crosshair_tooltip").assertDoesNotExist()
    }

    @Test
    fun crosshairProjection_roundTripsPriceAndAdvancesTimestampMonotonically() {
        val data = buildSampleOhlc(count = 40, basePrice = 300.0)
        val state = CandlestickChartState(initialDataSize = data.size, initialVisibleBars = 20f)
        val metrics = computeVisiblePriceWindowMetrics(
            data = data,
            state = state,
            canvasHeightPx = 400f,
            bottomAxisPx = 36f,
            topPadPx = 16f,
            volumeGapPx = 6f,
            showVolume = true
        )
        assertNotNull(metrics)
        val m = metrics!!

        // Verify exact price <-> Y round trip across the plot range
        val midPrice = (m.paddedMin + m.paddedMax) * 0.5
        val y = m.priceToY(midPrice)
        assertEquals(midPrice, m.yToPrice(y), 1e-3)

        // Left-lower touch vs right-higher touch
        val leftLower = resolveCrosshairPointAtTouch(
            touchX = 100f,
            touchY = m.priceBottomYPx - 20f,
            plotWidthPx = 600f,
            metrics = m,
            data = data,
            isTouchDragging = true
        )
        val rightHigher = resolveCrosshairPointAtTouch(
            touchX = 480f,
            touchY = m.topPadPx + 20f,
            plotWidthPx = 600f,
            metrics = m,
            data = data,
            isTouchDragging = true
        )
        assertNotNull(leftLower)
        assertNotNull(rightHigher)
        assertTrue(rightHigher!!.barIndex > leftLower!!.barIndex)
        assertTrue(rightHigher.bar.timestampMillis > leftLower.bar.timestampMillis)
        assertTrue(rightHigher.touchPrice > leftLower.touchPrice)
    }

    @Test
    fun candlestickChart_rendersEmptyAndEdgeCaseOhlcWithoutCrashing() {
        composeRule.setContent {
            TradePulseTheme(darkTheme = false) {
                CandlestickChart(data = emptyList())
            }
        }
        composeRule.onNodeWithTag("candlestick_chart_empty").assertIsDisplayed()

        // Sanitizer removes corrupt NaN/Inf/<=0 bars and repairs inverted high/low
        val dirty = listOf(
            OhlcData(1L, Double.NaN, 100.0, 95.0, 99.0),
            OhlcData(2L, 100.0, Double.POSITIVE_INFINITY, 95.0, 99.0),
            OhlcData(3L, -10.0, 100.0, 95.0, 99.0),
            OhlcData(4L, 100.0, 92.0, 105.0, 102.0, volume = -50L), // inverted high/low & negative volume
            OhlcData(5L, 100.0, 100.0, 100.0, 100.0) // flat doji
        )
        val clean = sanitizeOhlcList(dirty)
        assertEquals(2, clean.size)
        assertEquals(105.0, clean[0].high, 1e-9)
        assertEquals(92.0, clean[0].low, 1e-9)
        assertEquals(0L, clean[0].volume)
        assertEquals(100.0, clean[1].close, 1e-9)
    }

    @Test
    fun candlestickChartState_focalZoomPreservesAnchorAndSyncPreservesViewport() {
        val state = CandlestickChartState(initialDataSize = 100, initialVisibleBars = 40f)
        state.scrollByPixels(dragDeltaPx = 250f, plotWidthPx = 500f)
        val (startBefore, _) = state.visibleFloatWindow()
        val focusFraction = 0.25f
        val focalBarBefore = startBefore + focusFraction * state.effectiveVisibleBars()

        state.zoomBy(zoomFactor = 1.6f, focusFraction = focusFraction)
        val (startAfter, _) = state.visibleFloatWindow()
        val focalBarAfter = startAfter + focusFraction * state.effectiveVisibleBars()
        assertEquals(
            "Focal pinch zoom must keep the bar under the pinch centroid anchored",
            focalBarBefore,
            focalBarAfter,
            0.05f
        )

        // Appending new bars preserves user's scroll/zoom offset
        val offsetBeforeAppend = state.scrollOffsetBars
        val visibleBeforeAppend = state.visibleBars
        state.syncDataSize(105)
        assertEquals(offsetBeforeAppend, state.scrollOffsetBars, 0.01f)
        assertEquals(visibleBeforeAppend, state.visibleBars, 0.01f)

        // Verify domain Candle -> OhlcData adapter
        val candles = listOf(
            Candle(1_750_000_000_000L, "D0", 10.0, 12.0, 9.5, 11.5, 50_000L)
        )
        val converted = candles.toOhlcDataList()
        assertEquals(1, converted.size)
        assertEquals(11.5, converted.first().close, 1e-9)
        assertEquals("D0", converted.first().label)
    }

    @Test
    fun candlestickChart_rendersSecondaryVolumeLayerBelowCandlesticksAndSynchronizesGestures() {
        val data = buildSampleOhlc(count = 60, basePrice = 180.0)
        val state = CandlestickChartState(initialDataSize = data.size, initialVisibleBars = 30f)

        composeRule.setContent {
            TradePulseTheme(darkTheme = true) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                ) {
                    CandlestickChart(
                        data = data,
                        state = state,
                        showVolume = true
                    )
                }
            }
        }

        // Secondary volume layer must render directly below the primary candlestick canvas
        composeRule.onNodeWithTag("candlestick_chart_canvas").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("candlestick_chart_volume_layer").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("candlestick_chart_volume_header").assertIsDisplayed()
        composeRule.onNodeWithTag("candlestick_chart_volume_canvas").assertIsDisplayed()

        val candleBounds = composeRule.onNodeWithTag("candlestick_chart_canvas").getUnclippedBoundsInRoot()
        val volumeBounds = composeRule.onNodeWithTag("candlestick_chart_volume_layer").getUnclippedBoundsInRoot()
        assertTrue(
            "Secondary volume layer must sit below the candlestick chart",
            volumeBounds.top >= candleBounds.bottom
        )

        // Volume header displays latest bar's formatted volume by default
        composeRule.onNodeWithTag("candlestick_chart_volume_value")
            .assertTextContains(defaultFinancialVolumeFormat(data.last().volume))

        // Tapping a bar in the volume layer selects the corresponding OHLC candle & updates tooltip volume
        composeRule.onNodeWithTag("candlestick_chart_volume_canvas").performTouchInput {
            click(Offset(width * 0.30f, height * 0.50f))
        }
        composeRule.waitForIdle()
        val selected = state.crosshairPoint
        assertNotNull("Tapping volume layer should select corresponding OHLC bar", selected)
        composeRule.onNodeWithTag("candlestick_chart_volume_value")
            .assertTextContains(defaultFinancialVolumeFormat(selected!!.bar.volume))
        composeRule.onNodeWithTag("candlestick_chart_canvas").performScrollTo()
        composeRule.onNodeWithTag("candlestick_chart_tooltip_volume")
            .assertIsDisplayed()
            .assertTextContains(defaultFinancialVolumeFormat(selected.bar.volume), substring = true)

        // Swiping horizontally on the volume layer scrolls the shared candlestick viewport
        composeRule.onNodeWithTag("candlestick_chart_volume_canvas").performScrollTo().performTouchInput {
            swipeRight()
        }
        composeRule.waitForIdle()
        assertTrue(
            "Horizontal swipe on volume layer must scroll shared chart state",
            state.scrollOffsetBars > 0f
        )
    }

    @Test
    fun candlestickChart_hidesSecondaryVolumeLayerWhenShowVolumeIsFalse() {
        val data = buildSampleOhlc(count = 40, basePrice = 95.0)
        composeRule.setContent {
            TradePulseTheme(darkTheme = false) {
                CandlestickChart(
                    data = data,
                    showVolume = false
                )
            }
        }
        composeRule.onNodeWithTag("candlestick_chart_canvas").assertIsDisplayed()
        composeRule.onNodeWithTag("candlestick_chart_volume_layer").assertDoesNotExist()
    }

    @Test
    fun volumeLayerMetrics_aligns1To1WithCandlesticksAndFormatsCompactVolume() {
        val data = buildSampleOhlc(count = 40, basePrice = 220.0)
        val state = CandlestickChartState(initialDataSize = data.size, initialVisibleBars = 20f)
        state.scrollByPixels(dragDeltaPx = 140f, plotWidthPx = 500f)

        val priceMetrics = computeVisiblePriceWindowMetrics(
            data = data,
            state = state,
            canvasHeightPx = 300f,
            bottomAxisPx = 0f,
            topPadPx = 10f,
            volumeGapPx = 0f,
            showVolume = false
        )!!
        val volumeMetrics = computeVolumeLayerMetrics(
            data = data,
            state = state,
            canvasHeightPx = 110f,
            bottomAxisPx = 24f,
            topPadPx = 4f
        )!!

        // Exact 1:1 horizontal center alignment between candlesticks and volume bars
        assertEquals(priceMetrics.visibleRange, volumeMetrics.visibleRange)
        for (i in volumeMetrics.visibleRange) {
            assertEquals(
                priceMetrics.barCenterX(i, 600f),
                volumeMetrics.barCenterX(i, 600f),
                1e-4f
            )
        }

        // Exact proportional bar height scaling + zero safety
        assertEquals(
            volumeMetrics.volumePlotHeightPx,
            volumeMetrics.volumeToBarHeight(volumeMetrics.maxVolume),
            0.05f
        )
        assertEquals(
            volumeMetrics.volumePlotHeightPx * 0.5f,
            volumeMetrics.volumeToBarHeight(volumeMetrics.maxVolume / 2L),
            1.0f
        )
        assertEquals(0f, volumeMetrics.volumeToBarHeight(0L), 1e-6f)

        // Compact volume formatter checks
        assertEquals("0", defaultFinancialVolumeFormat(0L))
        assertEquals("850", defaultFinancialVolumeFormat(850L))
        assertEquals("12.5K", defaultFinancialVolumeFormat(12_500L))
        assertEquals("2.45M", defaultFinancialVolumeFormat(2_450_000L))
        assertEquals("1.50B", defaultFinancialVolumeFormat(1_500_000_000L))
    }

    @Test
    fun candlestickChartConfig_togglesBetweenClassicAndDarkProfessionalThemesForCandlesAndVolume() {
        val data = buildSampleOhlc(count = 50, basePrice = 160.0)
        var chartConfig by mutableStateOf(CandlestickChartConfig.Classic)
        lateinit var classicStyle: CandlestickChartStyle
        lateinit var darkProStyle: CandlestickChartStyle

        composeRule.setContent {
            TradePulseTheme(darkTheme = false) {
                classicStyle = resolveCandlestickChartStyle(CandlestickColorTheme.CLASSIC)
                darkProStyle = resolveCandlestickChartStyle(CandlestickColorTheme.DARK_PROFESSIONAL)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                ) {
                    CandlestickChart(
                        data = data,
                        config = chartConfig,
                        onConfigChange = { updated -> chartConfig = updated }
                    )
                }
            }
        }

        // Starts on Classic (Green/Red) theme
        assertEquals(CandlestickColorTheme.CLASSIC, chartConfig.colorTheme)
        composeRule.onNodeWithTag("candlestick_chart_theme_toggle").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("candlestick_chart_theme_classic_btn").assertIsSelected()
        composeRule.onNodeWithTag("candlestick_chart_theme_dark_pro_btn").assertIsNotSelected()

        // Verify Classic & Dark/Professional resolve distinct candle and volume bar palettes
        assertEquals(AppleGreen, classicStyle.bullishColor)
        assertEquals(AppleRed, classicStyle.bearishColor)
        assertEquals(ProChartBullish, darkProStyle.bullishColor)
        assertEquals(ProChartBearish, darkProStyle.bearishColor)
        assertEquals(ProChartContainerBg, darkProStyle.containerColor)
        assertNotEquals(classicStyle.volumeBullishColor, darkProStyle.volumeBullishColor)
        assertNotEquals(classicStyle.volumeBearishColor, darkProStyle.volumeBearishColor)

        // Toggle to Dark/Professional via the interactive theme switcher
        composeRule.onNodeWithTag("candlestick_chart_theme_dark_pro_btn").performClick()
        composeRule.waitForIdle()
        assertEquals(CandlestickColorTheme.DARK_PROFESSIONAL, chartConfig.colorTheme)
        composeRule.onNodeWithTag("candlestick_chart_theme_dark_pro_btn").assertIsSelected()
        composeRule.onNodeWithTag("candlestick_chart_theme_classic_btn").assertIsNotSelected()
        composeRule.onNodeWithTag("candlestick_chart_canvas").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("candlestick_chart_volume_canvas").performScrollTo().assertIsDisplayed()

        // Toggle back to Classic
        composeRule.onNodeWithTag("candlestick_chart_theme_classic_btn").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(CandlestickColorTheme.CLASSIC, chartConfig.colorTheme)
        composeRule.onNodeWithTag("candlestick_chart_theme_classic_btn").assertIsSelected()

        // Pure config helper check
        assertEquals(
            CandlestickColorTheme.DARK_PROFESSIONAL,
            CandlestickChartConfig.Classic.toggleColorTheme().colorTheme
        )
        assertEquals(
            CandlestickColorTheme.CLASSIC,
            CandlestickChartConfig.DarkProfessional.toggleColorTheme().colorTheme
        )
    }

    @Test
    fun candlestickChart_supportsUncontrolledThemeToggleAndHidingThemeSwitcher() {
        val data = buildSampleOhlc(count = 40, basePrice = 110.0)
        var showToggle by mutableStateOf(true)

        composeRule.setContent {
            TradePulseTheme(darkTheme = true) {
                CandlestickChart(
                    data = data,
                    config = CandlestickChartConfig(showThemeToggle = showToggle)
                )
            }
        }

        // Uncontrolled mode toggles internally without requiring onConfigChange
        composeRule.onNodeWithTag("candlestick_chart_theme_classic_btn").assertIsSelected()
        composeRule.onNodeWithTag("candlestick_chart_theme_dark_pro_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("candlestick_chart_theme_dark_pro_btn").assertIsSelected()

        // Config showThemeToggle = false hides the theme switcher cleanly
        showToggle = false
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("candlestick_chart_theme_toggle").assertDoesNotExist()
    }

    @Test
    fun candlestickChart_rendersRsiSubPanelBelowVolumeBarsWithSynchronizedGestures() {
        val data = buildSampleOhlc(count = 60, basePrice = 180.0)
        val state = CandlestickChartState(initialDataSize = data.size, initialVisibleBars = 30f)
        val expectedRsi = computeOhlcRsiSeries(data, period = 14)

        composeRule.setContent {
            TradePulseTheme(darkTheme = true) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                ) {
                    CandlestickChart(
                        data = data,
                        state = state,
                        config = CandlestickChartConfig.DarkProfessional
                    )
                }
            }
        }

        // RSI sub-panel renders strictly below the volume bar layer, which sits below candlesticks
        composeRule.onNodeWithTag("candlestick_chart_canvas").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("candlestick_chart_volume_layer").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("candlestick_chart_rsi_layer").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("candlestick_chart_rsi_header").assertIsDisplayed()
        composeRule.onNodeWithTag("candlestick_chart_rsi_canvas").assertIsDisplayed()

        val candleBounds = composeRule.onNodeWithTag("candlestick_chart_canvas").getUnclippedBoundsInRoot()
        val volumeBounds = composeRule.onNodeWithTag("candlestick_chart_volume_layer").getUnclippedBoundsInRoot()
        val rsiBounds = composeRule.onNodeWithTag("candlestick_chart_rsi_layer").getUnclippedBoundsInRoot()
        assertTrue("Volume layer must sit below candlesticks", volumeBounds.top >= candleBounds.bottom)
        assertTrue("RSI sub-panel must sit below volume bars", rsiBounds.top >= volumeBounds.bottom)

        // Default RSI header shows period 14, default 70/30 thresholds, and latest RSI reading
        composeRule.onNodeWithTag("candlestick_chart_rsi_label").assertTextContains("RSI(14)")
        composeRule.onNodeWithTag("candlestick_chart_rsi_thresholds_label").assertTextContains("OB 70 / OS 30")
        composeRule.onNodeWithTag("candlestick_chart_rsi_value")
            .assertTextContains(String.format(Locale.US, "%.1f", expectedRsi.last()))

        // Tapping the RSI sub-panel selects the corresponding candle & updates tooltip RSI readout
        composeRule.onNodeWithTag("candlestick_chart_rsi_canvas").performTouchInput {
            click(Offset(width * 0.35f, height * 0.45f))
        }
        composeRule.waitForIdle()
        val selected = state.crosshairPoint
        assertNotNull("Tapping RSI sub-panel should select corresponding OHLC bar", selected)
        val selectedRsiStr = String.format(Locale.US, "%.1f", expectedRsi[selected!!.barIndex])
        composeRule.onNodeWithTag("candlestick_chart_rsi_value").assertTextContains(selectedRsiStr)
        composeRule.onNodeWithTag("candlestick_chart_canvas").performScrollTo()
        composeRule.onNodeWithTag("candlestick_chart_tooltip_rsi")
            .assertIsDisplayed()
            .assertTextContains(selectedRsiStr, substring = true)

        // Horizontal swipe on RSI canvas scrolls the shared chart viewport
        composeRule.onNodeWithTag("candlestick_chart_rsi_canvas").performScrollTo().performTouchInput {
            swipeRight()
        }
        composeRule.waitForIdle()
        assertTrue(
            "Horizontal swipe on RSI sub-panel must scroll shared chart state",
            state.scrollOffsetBars > 0f
        )
    }

    @Test
    fun candlestickChart_supportsConfigurableRsiThresholdsZoneBadgesAndToggle() {
        val rallyData = List(40) { i ->
            val open = 100.0 + i * 2.4
            val close = open + 1.8
            OhlcData(
                timestampMillis = 1_750_000_000_000L + i * 86_400_000L,
                open = open,
                high = close + 0.6,
                low = open - 0.3,
                close = close,
                volume = 900_000L + i * 10_000L,
                label = "R$i"
            )
        }
        var chartConfig by mutableStateOf(
            CandlestickChartConfig.Classic
                .withRsiPeriod(9)
                .withRsiThresholds(overbought = 80f, oversold = 20f)
        )

        composeRule.setContent {
            TradePulseTheme(darkTheme = false) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                ) {
                    CandlestickChart(
                        data = rallyData,
                        config = chartConfig
                    )
                }
            }
        }

        // Custom period & configurable overbought/oversold thresholds reflect immediately in UI
        composeRule.onNodeWithTag("candlestick_chart_rsi_layer").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("candlestick_chart_rsi_label").assertTextContains("RSI(9)")
        composeRule.onNodeWithTag("candlestick_chart_rsi_thresholds_label").assertTextContains("OB 80 / OS 20")
        composeRule.onNodeWithTag("candlestick_chart_rsi_zone_badge")
            .assertIsDisplayed()
            .assertTextContains("OB")

        // Dynamically reconfiguring thresholds updates the sub-panel
        chartConfig = chartConfig.withRsiThresholds(overbought = 75f, oversold = 25f)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("candlestick_chart_rsi_thresholds_label").assertTextContains("OB 75 / OS 25")

        // Disabling RSI hides the sub-panel cleanly
        chartConfig = chartConfig.withRsiEnabled(false)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("candlestick_chart_rsi_layer").assertDoesNotExist()

        // Guardrails clamp inverted or out-of-range thresholds safely
        val clamped = CandlestickRsiConfig(period = 1, overboughtThreshold = 20f, oversoldThreshold = 45f)
        assertEquals(2, clamped.safePeriod)
        assertEquals(45f, clamped.safeOversold, 1e-4f)
        assertTrue(clamped.safeOverbought >= clamped.safeOversold + 5f)
    }

    @Test
    fun rsiComputationAndMetrics_aligns1To1WithCandlesticksAndMapsConfigurableThresholds() {
        val data = buildSampleOhlc(count = 50, basePrice = 200.0)
        val rsi = computeOhlcRsiSeries(data, period = 14)
        assertEquals(data.size, rsi.size)
        assertTrue("All RSI values must stay within [0, 100]", rsi.all { it.isFinite() && it in 0.0..100.0 })

        // Pure rally -> high RSI near 100; pure decline -> low RSI near 0; flat -> 50
        val pureUp = List(30) { i -> OhlcData(i * 1000L, 10.0 + i, 11.0 + i, 9.5 + i, 10.5 + i) }
        val pureDown = List(30) { i -> OhlcData(i * 1000L, 100.0 - i, 101.0 - i, 99.0 - i, 99.5 - i) }
        val flat = List(20) { i -> OhlcData(i * 1000L, 50.0, 50.0, 50.0, 50.0) }
        assertTrue(computeOhlcRsiSeries(pureUp, 14).last() > 90.0)
        assertTrue(computeOhlcRsiSeries(pureDown, 14).last() < 10.0)
        assertEquals(50.0, computeOhlcRsiSeries(flat, 14).last(), 1e-6)
        assertEquals(0, computeOhlcRsiSeries(emptyList(), 14).size)

        // Exact 1:1 horizontal alignment across Candlesticks, Volume, and RSI
        val state = CandlestickChartState(initialDataSize = data.size, initialVisibleBars = 22f)
        state.scrollByPixels(dragDeltaPx = 120f, plotWidthPx = 500f)

        val priceMetrics = computeVisiblePriceWindowMetrics(
            data = data,
            state = state,
            canvasHeightPx = 300f,
            bottomAxisPx = 0f,
            topPadPx = 10f,
            volumeGapPx = 0f,
            showVolume = false
        )!!
        val volumeMetrics = computeVolumeLayerMetrics(
            data = data,
            state = state,
            canvasHeightPx = 90f,
            bottomAxisPx = 0f,
            topPadPx = 4f
        )!!
        val rsiDefault = computeRsiLayerMetrics(
            dataSize = data.size,
            state = state,
            canvasHeightPx = 110f,
            bottomAxisPx = 24f,
            topPadPx = 5f,
            overboughtThreshold = 70f,
            oversoldThreshold = 30f
        )!!
        val rsiStrict = computeRsiLayerMetrics(
            dataSize = data.size,
            state = state,
            canvasHeightPx = 110f,
            bottomAxisPx = 24f,
            topPadPx = 5f,
            overboughtThreshold = 80f,
            oversoldThreshold = 20f
        )!!

        assertEquals(priceMetrics.visibleRange, rsiDefault.visibleRange)
        for (i in rsiDefault.visibleRange) {
            assertEquals(priceMetrics.barCenterX(i, 600f), rsiDefault.barCenterX(i, 600f), 1e-4f)
            assertEquals(volumeMetrics.barCenterX(i, 600f), rsiDefault.barCenterX(i, 600f), 1e-4f)
        }

        // Vertical rsi <-> Y round trip and configurable threshold vertical positioning
        val sampleRsi = 63.5
        assertEquals(sampleRsi, rsiDefault.yToRsi(rsiDefault.rsiToY(sampleRsi)), 1e-3)
        assertTrue("Higher overbought threshold (80) must sit above 70", rsiStrict.overboughtYPx < rsiDefault.overboughtYPx)
        assertTrue("Lower oversold threshold (20) must sit below 30", rsiStrict.oversoldYPx > rsiDefault.oversoldYPx)
        assertTrue("Overbought line sits above midline which sits above oversold line",
            rsiDefault.overboughtYPx < rsiDefault.midlineYPx && rsiDefault.midlineYPx < rsiDefault.oversoldYPx)
    }

    @Test
    fun candlestickChart_compactPhoneFlowControlsChipBarAndDropdownPreventOverlap() {
        val data = buildSampleOhlc(count = 45, basePrice = 150.0)
        composeRule.setContent {
            TradePulseTheme(darkTheme = true) {
                Box(
                    modifier = Modifier
                        .width(320.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    CandlestickChart(
                        data = data,
                        config = CandlestickChartConfig.DarkProfessional,
                        isLive = true
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("candlestick_chart_controls_panel").assertIsDisplayed()
        composeRule.onNodeWithTag("candlestick_chart_live_pill").assertIsDisplayed()
        composeRule.onNodeWithTag("candlestick_chart_chip_volume").assertIsDisplayed()
        composeRule.onNodeWithTag("candlestick_chart_chip_rsi").assertIsDisplayed()
        composeRule.onNodeWithTag("candlestick_chart_indicators_dropdown_btn").assertIsDisplayed()

        val rootBounds = composeRule.onNodeWithTag("candlestick_chart_root").getUnclippedBoundsInRoot()
        val hudBounds = composeRule.onNodeWithTag("candlestick_chart_ohlc_hud").getUnclippedBoundsInRoot()
        val actionsBounds = composeRule.onNodeWithTag("candlestick_chart_actions_row").getUnclippedBoundsInRoot()
        val chipBarBounds = composeRule.onNodeWithTag("candlestick_chart_indicator_chip_bar").getUnclippedBoundsInRoot()
        val canvasBounds = composeRule.onNodeWithTag("candlestick_chart_canvas").getUnclippedBoundsInRoot()

        assertTrue("OHLC HUD must stay within 320dp card", hudBounds.right <= rootBounds.right)
        assertTrue("Actions row must stay within 320dp card", actionsBounds.right <= rootBounds.right)
        assertTrue("Indicator chip bar must stay within 320dp card", chipBarBounds.right <= rootBounds.right)
        assertTrue(
            "OHLC HUD and action buttons must never overlap vertically or horizontally",
            hudBounds.bottom <= actionsBounds.top || hudBounds.right <= actionsBounds.left
        )
        assertTrue("Indicator chip bar must sit completely above canvas", chipBarBounds.bottom <= canvasBounds.top)

        // Compact dropdown updates RSI thresholds dynamically
        composeRule.onNodeWithTag("candlestick_chart_indicators_dropdown_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("candlestick_chart_indicators_menu").assertIsDisplayed()
        composeRule.onNodeWithTag("candlestick_chart_dropdown_rsi_80_20").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("candlestick_chart_rsi_layer").performScrollTo()
        composeRule.onNodeWithTag("candlestick_chart_rsi_thresholds_label").assertTextContains("OB 80 / OS 20")

        // Chip toggles hide/show volume & RSI sub-panels (scroll outer container back to controls panel first)
        composeRule.onNodeWithTag("candlestick_chart_controls_panel").performScrollTo()
        composeRule.onNodeWithTag("candlestick_chart_chip_volume").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("candlestick_chart_volume_layer").assertDoesNotExist()

        composeRule.onNodeWithTag("candlestick_chart_chip_rsi").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("candlestick_chart_rsi_layer").assertDoesNotExist()
    }
}
