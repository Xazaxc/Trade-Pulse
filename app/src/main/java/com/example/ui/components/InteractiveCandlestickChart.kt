package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CandlestickChart
import androidx.compose.material.icons.rounded.CenterFocusWeak
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import java.util.Locale
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.Candle
import com.example.ui.theme.AppleGreen
import com.example.ui.theme.AppleRed
import com.example.ui.theme.ConcentricTokens
import com.example.ui.theme.TabularMonoTextStyle
import com.example.ui.theme.TradePulseTheme
import com.example.ui.theme.rememberPrefersReducedMotion
import com.example.util.AppLanguage
import com.example.util.PriceFormatter
import com.example.util.rememberTactileHaptics
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class CandlestickInteractionMode {
    PAN_ZOOM,
    CROSSHAIR
}

/**
 * Sanitizes raw historical OHLCV bars so invalid, NaN, infinite, or inverted high/low values
 * never corrupt Y-axis scaling or crash Compose Canvas rendering.
 */
fun sanitizeHistoricalCandles(raw: List<Candle>): List<Candle> {
    if (raw.isEmpty()) return emptyList()
    val cleaned = raw.mapNotNull { candle ->
        if (!candle.close.isFinite() || candle.close <= 0.0) return@mapNotNull null
        val safeOpen = if (candle.open.isFinite() && candle.open > 0.0) candle.open else candle.close
        val rawHigh = if (candle.high.isFinite() && candle.high > 0.0) candle.high else max(safeOpen, candle.close)
        val rawLow = if (candle.low.isFinite() && candle.low > 0.0) candle.low else min(safeOpen, candle.close)
        val safeHigh = max(rawHigh, max(safeOpen, candle.close))
        val safeLow = min(rawLow, min(safeOpen, candle.close)).coerceAtLeast(1e-8)
        val safeVol = candle.volume.coerceAtLeast(0L)
        candle.copy(
            open = safeOpen,
            high = safeHigh,
            low = safeLow,
            close = candle.close,
            volume = safeVol
        )
    }
    if (cleaned.size <= 1) return cleaned
    val isNonDecreasing = cleaned.zipWithNext().all { (a, b) -> a.timestampMillis <= b.timestampMillis }
    return if (isNonDecreasing) cleaned else cleaned.sortedBy { it.timestampMillis }
}

/**
 * Computes Exponential Moving Average (EMA) across the entire historical series so edges of zoomed
 * viewports remain mathematically anchored to prior bars.
 */
fun computeEmaSeries(candles: List<Candle>, period: Int): DoubleArray {
    if (candles.isEmpty()) return DoubleArray(0)
    val safePeriod = period.coerceAtLeast(1)
    val k = 2.0 / (safePeriod + 1.0)
    val result = DoubleArray(candles.size)
    var ema = candles.first().close
    result[0] = ema
    for (i in 1 until candles.size) {
        val price = candles[i].close
        ema = if (i < safePeriod) {
            var sum = 0.0
            for (j in 0..i) sum += candles[j].close
            sum / (i + 1)
        } else {
            price * k + ema * (1.0 - k)
        }
        result[i] = ema
    }
    return result
}

@Stable
class InteractiveCandlestickChartState(
    initialTotalCount: Int = 0,
    initialVisibleBars: Int = DEFAULT_VISIBLE_BARS,
    val minVisibleBars: Int = MIN_VISIBLE_BARS,
    val maxVisibleBars: Int = MAX_VISIBLE_BARS,
    initialShowEma: Boolean = false,
    initialShowVolume: Boolean = false
) {
    var totalCount by mutableIntStateOf(initialTotalCount.coerceAtLeast(0))
        private set

    var visibleCandleCount by mutableIntStateOf(initialVisibleBars.coerceAtLeast(1))
        private set

    /**
     * Number of bars scrolled backwards from the live (rightmost) edge.
     * `0` means the latest bar is anchored on the right edge.
     */
    var scrollOffsetFromEnd by mutableIntStateOf(0)
        private set

    var inspectedGlobalIndex by mutableStateOf<Int?>(null)
        private set

    var interactionMode by mutableStateOf(CandlestickInteractionMode.PAN_ZOOM)

    var showEmaOverlays by mutableStateOf(initialShowEma)

    var showVolumeBars by mutableStateOf(initialShowVolume)

    var showBollingerBands by mutableStateOf(false)

    var showAtrTrailingStop by mutableStateOf(false)

    var showRsiSubPanel by mutableStateOf(false)

    var showMacdSubPanel by mutableStateOf(false)

    private var panPixelRemainder by mutableFloatStateOf(0f)
    private var zoomRatioRemainder by mutableFloatStateOf(1f)

    fun syncDatasetSize(newSize: Int) {
        val safeSize = newSize.coerceAtLeast(0)
        val previousSize = totalCount
        totalCount = safeSize
        if (safeSize == 0) {
            scrollOffsetFromEnd = 0
            inspectedGlobalIndex = null
            return
        }
        val maxCap = min(maxVisibleBars, safeSize)
        val minCap = min(minVisibleBars, safeSize)
        if (previousSize == 0) {
            visibleCandleCount = DEFAULT_VISIBLE_BARS.coerceIn(minCap, maxCap)
        } else {
            visibleCandleCount = visibleCandleCount.coerceIn(minCap, maxCap)
        }
        val maxOffset = (safeSize - effectiveVisibleCount()).coerceAtLeast(0)
        scrollOffsetFromEnd = scrollOffsetFromEnd.coerceIn(0, maxOffset)
        inspectedGlobalIndex = inspectedGlobalIndex?.takeIf { it in 0 until safeSize }
    }

    fun effectiveVisibleCount(): Int {
        if (totalCount <= 0) return 0
        val minCap = min(minVisibleBars, totalCount)
        val maxCap = min(maxVisibleBars, totalCount)
        return visibleCandleCount.coerceIn(minCap, maxCap)
    }

    fun visibleRange(): IntRange {
        if (totalCount <= 0) return IntRange.EMPTY
        val count = effectiveVisibleCount()
        val maxOffset = (totalCount - count).coerceAtLeast(0)
        val safeOffset = scrollOffsetFromEnd.coerceIn(0, maxOffset)
        val endExclusive = (totalCount - safeOffset).coerceIn(1, totalCount)
        val start = (endExclusive - count).coerceAtLeast(0)
        return if (start >= endExclusive) IntRange.EMPTY else start until endExclusive
    }

    fun isLiveEdgeAnchored(): Boolean = scrollOffsetFromEnd == 0

    fun isViewportModified(): Boolean {
        if (totalCount <= 0) return false
        val defaultCount = DEFAULT_VISIBLE_BARS.coerceIn(
            min(minVisibleBars, totalCount),
            min(maxVisibleBars, totalCount)
        )
        return scrollOffsetFromEnd > 0 || effectiveVisibleCount() != defaultCount
    }

    fun zoomBy(zoomFactor: Float) {
        if (totalCount <= 1 || !zoomFactor.isFinite() || zoomFactor <= 0f) return
        val combined = zoomRatioRemainder * zoomFactor
        val minCap = min(minVisibleBars, totalCount)
        val maxCap = min(maxVisibleBars, totalCount)
        val current = effectiveVisibleCount()
        val targetFloat = current.toFloat() / combined
        val target = targetFloat.roundToInt().coerceIn(minCap, maxCap)
        if (target != current) {
            visibleCandleCount = target
            val maxOffset = (totalCount - target).coerceAtLeast(0)
            scrollOffsetFromEnd = scrollOffsetFromEnd.coerceIn(0, maxOffset)
            zoomRatioRemainder = 1f
        } else {
            zoomRatioRemainder = combined.coerceIn(0.65f, 1.55f)
        }
    }

    fun zoomIn() {
        if (totalCount <= 1) return
        val current = effectiveVisibleCount()
        val minCap = min(minVisibleBars, totalCount)
        val next = min(current - 2, (current * 0.72f).roundToInt()).coerceIn(minCap, totalCount)
        visibleCandleCount = next
        val maxOffset = (totalCount - next).coerceAtLeast(0)
        scrollOffsetFromEnd = scrollOffsetFromEnd.coerceIn(0, maxOffset)
    }

    fun zoomOut() {
        if (totalCount <= 1) return
        val current = effectiveVisibleCount()
        val maxCap = min(maxVisibleBars, totalCount)
        val next = max(current + 2, (current * 1.38f).roundToInt()).coerceIn(1, maxCap)
        visibleCandleCount = next
        val maxOffset = (totalCount - next).coerceAtLeast(0)
        scrollOffsetFromEnd = scrollOffsetFromEnd.coerceIn(0, maxOffset)
    }

    /**
     * Positive [deltaBars] pans backward into older historical bars; negative pans forward toward live edge.
     */
    fun panByBars(deltaBars: Int) {
        if (totalCount <= 1 || deltaBars == 0) return
        val maxOffset = (totalCount - effectiveVisibleCount()).coerceAtLeast(0)
        scrollOffsetFromEnd = (scrollOffsetFromEnd + deltaBars).coerceIn(0, maxOffset)
    }

    fun panByPixels(dragDeltaX: Float, plotWidthPx: Float) {
        if (totalCount <= 1 || plotWidthPx <= 1f || !dragDeltaX.isFinite()) return
        val visible = effectiveVisibleCount().coerceAtLeast(1)
        val pxPerBar = (plotWidthPx / visible).coerceAtLeast(2f)
        panPixelRemainder += dragDeltaX
        val barShift = (panPixelRemainder / pxPerBar).toInt()
        if (barShift != 0) {
            // Dragging right (positive dx) moves the viewport left into older history -> higher scrollOffsetFromEnd.
            panByBars(barShift)
            panPixelRemainder -= barShift * pxPerBar
        }
    }

    fun resetViewport() {
        if (totalCount <= 0) return
        val minCap = min(minVisibleBars, totalCount)
        val maxCap = min(maxVisibleBars, totalCount)
        visibleCandleCount = DEFAULT_VISIBLE_BARS.coerceIn(minCap, maxCap)
        scrollOffsetFromEnd = 0
        panPixelRemainder = 0f
        zoomRatioRemainder = 1f
        inspectedGlobalIndex = null
    }

    fun selectGlobalIndex(globalIndex: Int?) {
        inspectedGlobalIndex = globalIndex?.takeIf { it in 0 until totalCount }
    }

    fun selectVisibleLocalIndex(localIndex: Int?, toggleIfSame: Boolean = false) {
        if (localIndex == null) {
            inspectedGlobalIndex = null
            return
        }
        val range = visibleRange()
        if (range.isEmpty()) return
        val target = (range.first + localIndex).coerceIn(range.first, range.last)
        inspectedGlobalIndex = if (toggleIfSame && inspectedGlobalIndex == target) null else target
    }

    fun clearInspection() {
        inspectedGlobalIndex = null
    }

    companion object {
        const val MIN_VISIBLE_BARS = 8
        const val DEFAULT_VISIBLE_BARS = 48
        const val MAX_VISIBLE_BARS = 160
    }
}

@Composable
fun rememberInteractiveCandlestickState(
    candlesCount: Int = 0,
    initialVisibleBars: Int = InteractiveCandlestickChartState.DEFAULT_VISIBLE_BARS,
    initialShowEma: Boolean = false,
    initialShowVolume: Boolean = false
): InteractiveCandlestickChartState {
    val state = remember {
        InteractiveCandlestickChartState(
            initialTotalCount = candlesCount,
            initialVisibleBars = initialVisibleBars,
            initialShowEma = initialShowEma,
            initialShowVolume = initialShowVolume
        )
    }
    remember(state, candlesCount) {
        state.syncDatasetSize(candlesCount)
    }
    return state
}

/**
 * Pure native Jetpack Compose interactive historical candlestick chart component.
 *
 * Features:
 * - Pinch-to-zoom & horizontal pan across full historical OHLCV bars without vertical scroll capture
 * - Tap or Crosshair scrub mode with crisp right Y-axis price labels, live price reference tag,
 *   and bottom time X-axis ticks that update dynamically while panning
 * - Toggleable EMA-9 / EMA-20 curves computed across full dataset + Volume sub-histogram
 * - Adaptive Light and Pure Black AMOLED Dark Mode styling aligned with TradePulseTheme
 */
@Composable
fun InteractiveCandlestickChart(
    candles: List<Candle>,
    modifier: Modifier = Modifier,
    state: InteractiveCandlestickChartState = rememberInteractiveCandlestickState(candles.size),
    accentColor: Color = AppleGreen,
    bullColor: Color = AppleGreen,
    bearColor: Color = AppleRed,
    language: AppLanguage = AppLanguage.EN,
    formatPrice: (Double) -> String = { PriceFormatter.formatUsd(it, priceScale = 100) },
    isLoading: Boolean = false,
    chartHeight: Dp = 250.dp,
    fillMaxHeight: Boolean = false,
    showToolbar: Boolean = true,
    showInternalOhlcHud: Boolean = true,
    liveTick: RealtimeMarketTick? = null,
    isLiveStreamActive: Boolean = false,
    onInspectedCandleChange: ((Candle?) -> Unit)? = null,
    chartDrawings: List<com.example.data.ChartDrawingObject> = emptyList(),
    onSaveChartDrawing: ((com.example.data.ChartDrawingType, Long, Double, Long, Double) -> Unit)? = null,
    onClearChartDrawings: (() -> Unit)? = null,
    showIndicatorsAndDrawingBar: Boolean = true
) {
    val tpColors = TradePulseTheme.colors
    val haptics = rememberTactileHaptics()
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    val prefersReducedMotion = rememberPrefersReducedMotion()
    val errorBoundary = LocalRuntimeErrorBoundary.current
    val chartModuleKey = com.example.domain.LiveCrashAndStagedSelfHealEngine.MODULE_CANDLESTICK_CHART
    val isId = language == AppLanguage.ID

    val sanitizedCandles = remember(candles) {
        errorBoundary.guardOperation(
            moduleKey = chartModuleKey,
            operationTag = "InteractiveCandlestick.sanitize",
            fallback = emptyList(),
            language = language
        ) {
            sanitizeHistoricalCandles(candles)
        }
    }
    remember(state, sanitizedCandles.size) {
        errorBoundary.guardUnit(
            moduleKey = chartModuleKey,
            operationTag = "InteractiveCandlestick.syncDatasetSize",
            language = language
        ) {
            state.syncDatasetSize(sanitizedCandles.size)
        }
    }

    val ema9Series = remember(sanitizedCandles) {
        errorBoundary.guardOperation(
            moduleKey = chartModuleKey,
            operationTag = "InteractiveCandlestick.ema9",
            fallback = DoubleArray(0),
            language = language
        ) {
            computeEmaSeries(sanitizedCandles, period = 9)
        }
    }
    val ema20Series = remember(sanitizedCandles) {
        errorBoundary.guardOperation(
            moduleKey = chartModuleKey,
            operationTag = "InteractiveCandlestick.ema20",
            fallback = DoubleArray(0),
            language = language
        ) {
            computeEmaSeries(sanitizedCandles, period = 20)
        }
    }
    val indicatorBundle = remember(sanitizedCandles) {
        errorBoundary.guardOperation(
            moduleKey = chartModuleKey,
            operationTag = "InteractiveCandlestick.indicators",
            fallback = com.example.domain.ChartIndicatorEngine.computeAll(emptyList()),
            language = language
        ) {
            com.example.domain.ChartIndicatorEngine.computeAll(sanitizedCandles)
        }
    }
    var activeDrawingTool by remember { mutableStateOf<com.example.data.ChartDrawingType?>(null) }
    var pendingDrawingAnchor by remember { mutableStateOf<PendingDrawingAnchor?>(null) }

    val rawVisibleRange = errorBoundary.guardOperation(
        moduleKey = chartModuleKey,
        operationTag = "InteractiveCandlestick.visibleRange",
        fallback = IntRange.EMPTY,
        language = language
    ) {
        state.visibleRange()
    }
    val visibleRange = remember(sanitizedCandles.size, rawVisibleRange) {
        errorBoundary.guardOperation(
            moduleKey = chartModuleKey,
            operationTag = "InteractiveCandlestick.clampVisibleRange",
            fallback = IntRange.EMPTY,
            language = language
        ) {
            if (sanitizedCandles.isEmpty() || rawVisibleRange.isEmpty()) {
                IntRange.EMPTY
            } else {
                val start = rawVisibleRange.first.coerceIn(0, sanitizedCandles.lastIndex)
                val endInclusive = rawVisibleRange.last.coerceIn(start, sanitizedCandles.lastIndex)
                start..endInclusive
            }
        }
    }
    val visibleCandles = remember(sanitizedCandles, visibleRange) {
        errorBoundary.guardOperation(
            moduleKey = chartModuleKey,
            operationTag = "InteractiveCandlestick.sliceVisibleCandles",
            fallback = emptyList(),
            language = language
        ) {
            if (visibleRange.isEmpty() || visibleRange.last >= sanitizedCandles.size) {
                emptyList()
            } else {
                sanitizedCandles.subList(visibleRange.first, visibleRange.last + 1)
            }
        }
    }

    // O(1) live forming-candle fold + event-driven smooth tick animation (zero idle GPU/battery cost!)
    val validLiveTick = remember(liveTick) {
        if (RealTimeCandlestickTickEngine.isValidTick(liveTick)) liveTick else null
    }
    val baseLastCandle = sanitizedCandles.lastOrNull()
    val targetLivePrice = remember(validLiveTick, baseLastCandle) {
        val p = validLiveTick?.price ?: baseLastCandle?.close
        if (p != null && p.isFinite() && p > 0.0) p else 0.0
    }
    val animatedLiveClose = remember { Animatable(targetLivePrice.toFloat()) }
    val tickPulseAlpha = remember { Animatable(0f) }
    var lastTickDirection by remember { mutableStateOf(RealtimeTickDirection.FLAT) }
    var previousObservedTickPrice by remember { mutableStateOf(targetLivePrice) }

    LaunchedEffect(targetLivePrice, prefersReducedMotion) {
        try {
            if (!targetLivePrice.isFinite() || targetLivePrice <= 0.0) return@LaunchedEffect
            val prev = previousObservedTickPrice
            val targetF = targetLivePrice.toFloat()
            if (!targetF.isFinite() || targetF <= 0f) return@LaunchedEffect

            val isFirstOrJump = prev <= 0.0 || abs(targetLivePrice - prev) / prev.coerceAtLeast(1e-6) > 0.35
            if (isFirstOrJump || prefersReducedMotion) {
                previousObservedTickPrice = targetLivePrice
                lastTickDirection = if (isFirstOrJump) {
                    RealtimeTickDirection.FLAT
                } else {
                    RealTimeCandlestickTickEngine.computeDirection(prev, targetLivePrice)
                }
                animatedLiveClose.snapTo(targetF)
                tickPulseAlpha.snapTo(0f)
            } else {
                val dir = RealTimeCandlestickTickEngine.computeDirection(prev, targetLivePrice)
                previousObservedTickPrice = targetLivePrice
                if (dir != RealtimeTickDirection.FLAT) {
                    lastTickDirection = dir
                    launch {
                        animatedLiveClose.animateTo(
                            targetValue = targetF,
                            animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing)
                        )
                    }
                    launch {
                        tickPulseAlpha.snapTo(0.82f)
                        tickPulseAlpha.animateTo(
                            targetValue = 0f,
                            animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing)
                        )
                    }
                } else {
                    animatedLiveClose.snapTo(targetF)
                }
            }
        } catch (ce: kotlinx.coroutines.CancellationException) {
            throw ce
        } catch (t: Throwable) {
            errorBoundary.reportCaughtException(
                moduleKey = chartModuleKey,
                operationTag = "InteractiveCandlestick.animateLiveTick",
                throwable = t,
                language = language
            )
        }
    }

    val effectiveLiveCandle = remember(baseLastCandle, validLiveTick) {
        if (baseLastCandle != null && validLiveTick != null) {
            RealTimeCandlestickTickEngine.applyTickToFormingCandle(baseLastCandle, validLiveTick).candle
        } else {
            baseLastCandle
        }
    }

    val inspectedCandle = state.inspectedGlobalIndex?.let { idx ->
        if (idx == sanitizedCandles.lastIndex && effectiveLiveCandle != null) {
            effectiveLiveCandle
        } else {
            sanitizedCandles.getOrNull(idx)
        }
    }
    LaunchedEffect(inspectedCandle) {
        errorBoundary.guardUnit(
            moduleKey = chartModuleKey,
            operationTag = "InteractiveCandlestick.inspectedCallback",
            language = language
        ) {
            onInspectedCandleChange?.invoke(inspectedCandle)
        }
    }

    val canZoomIn = sanitizedCandles.size > min(state.minVisibleBars, sanitizedCandles.size) &&
        state.effectiveVisibleCount() > min(state.minVisibleBars, sanitizedCandles.size)
    val canZoomOut = sanitizedCandles.size > 1 &&
        state.effectiveVisibleCount() < min(state.maxVisibleBars, sanitizedCandles.size)

    val isLiveUiActive = isLiveStreamActive || validLiveTick != null
    val includesLiveBar = !visibleRange.isEmpty() && visibleRange.last == sanitizedCandles.lastIndex
    val liveBarHigh = effectiveLiveCandle?.high ?: 0.0
    val liveBarLow = effectiveLiveCandle?.low ?: Double.MAX_VALUE
    val maxHighRaw = if (visibleCandles.isEmpty()) {
        0.0
    } else if (includesLiveBar && liveBarHigh.isFinite() && liveBarHigh > 0.0) {
        max(visibleCandles.maxOf { it.high }, liveBarHigh)
    } else {
        visibleCandles.maxOf { it.high }
    }
    val minLowRaw = if (visibleCandles.isEmpty()) {
        0.0
    } else if (includesLiveBar && liveBarLow.isFinite() && liveBarLow > 0.0 && liveBarLow < Double.MAX_VALUE) {
        min(visibleCandles.minOf { it.low }, liveBarLow)
    } else {
        visibleCandles.minOf { it.low }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        if (showToolbar && sanitizedCandles.isNotEmpty()) {
            InteractiveCandlestickToolbar(
                visibleCount = visibleCandles.size,
                totalCount = sanitizedCandles.size,
                isModified = state.isViewportModified(),
                showEma = state.showEmaOverlays,
                showVolume = state.showVolumeBars,
                showBollinger = state.showBollingerBands,
                showAtrStop = state.showAtrTrailingStop,
                showRsiPanel = state.showRsiSubPanel,
                showMacdPanel = state.showMacdSubPanel,
                interactionMode = state.interactionMode,
                canZoomIn = canZoomIn,
                canZoomOut = canZoomOut,
                isId = isId,
                onToggleEma = {
                    haptics.selectionTick()
                    state.showEmaOverlays = !state.showEmaOverlays
                },
                onToggleVolume = {
                    haptics.selectionTick()
                    state.showVolumeBars = !state.showVolumeBars
                },
                onToggleBollinger = {
                    haptics.selectionTick()
                    state.showBollingerBands = !state.showBollingerBands
                },
                onToggleAtrStop = {
                    haptics.selectionTick()
                    state.showAtrTrailingStop = !state.showAtrTrailingStop
                },
                onToggleRsiPanel = {
                    haptics.selectionTick()
                    state.showRsiSubPanel = !state.showRsiSubPanel
                },
                onToggleMacdPanel = {
                    haptics.selectionTick()
                    state.showMacdSubPanel = !state.showMacdSubPanel
                },
                onToggleInteractionMode = {
                    haptics.selectionTick()
                    state.interactionMode = if (state.interactionMode == CandlestickInteractionMode.PAN_ZOOM) {
                        CandlestickInteractionMode.CROSSHAIR
                    } else {
                        CandlestickInteractionMode.PAN_ZOOM
                    }
                },
                onZoomOut = {
                    errorBoundary.guardUnit(chartModuleKey, "InteractiveCandlestick.zoomOut", language = language) {
                        haptics.selectionTick()
                        state.zoomOut()
                    }
                },
                onZoomIn = {
                    errorBoundary.guardUnit(chartModuleKey, "InteractiveCandlestick.zoomIn", language = language) {
                        haptics.selectionTick()
                        state.zoomIn()
                    }
                },
                onResetViewport = {
                    errorBoundary.guardUnit(chartModuleKey, "InteractiveCandlestick.resetViewport", language = language) {
                        haptics.tap()
                        state.resetViewport()
                    }
                }
            )
            if (showIndicatorsAndDrawingBar) {
                Spacer(Modifier.height(8.dp))
                ChartIndicatorsAndDrawingBar(
                    showBollinger = state.showBollingerBands,
                    showAtrStop = state.showAtrTrailingStop,
                    showRsiPanel = state.showRsiSubPanel,
                    showMacdPanel = state.showMacdSubPanel,
                    activeDrawingTool = activeDrawingTool,
                    hasPendingAnchor = pendingDrawingAnchor != null,
                    drawingsCount = chartDrawings.size,
                    language = language,
                    onToggleBollinger = {
                        haptics.selectionTick()
                        state.showBollingerBands = !state.showBollingerBands
                    },
                    onToggleAtrStop = {
                        haptics.selectionTick()
                        state.showAtrTrailingStop = !state.showAtrTrailingStop
                    },
                    onToggleRsiPanel = {
                        haptics.selectionTick()
                        state.showRsiSubPanel = !state.showRsiSubPanel
                    },
                    onToggleMacdPanel = {
                        haptics.selectionTick()
                        state.showMacdSubPanel = !state.showMacdSubPanel
                    },
                    onSelectDrawingTool = { tool ->
                        haptics.selectionTick()
                        activeDrawingTool = tool
                        pendingDrawingAnchor = null
                    },
                    onClearDrawings = {
                        haptics.tap()
                        pendingDrawingAnchor = null
                        onClearChartDrawings?.invoke()
                    }
                )
            }
            Spacer(Modifier.height(8.dp))
        }

        if (showInternalOhlcHud && sanitizedCandles.isNotEmpty()) {
            val hudCandle = inspectedCandle ?: effectiveLiveCandle ?: visibleCandles.lastOrNull()
            if (hudCandle != null) {
                InteractiveCandlestickOhlcHud(
                    candle = hudCandle,
                    isPinnedInspection = inspectedCandle != null,
                    isId = isId,
                    formatPrice = formatPrice,
                    onClearInspection = {
                        haptics.selectionTick()
                        state.clearInspection()
                    }
                )
                Spacer(Modifier.height(6.dp))
            }
        }

        // Dedicated non-overlapping vertically scrolling chip bar above the canvas for LIVE, EMA, RSI, and H/L labels
        if (visibleCandles.isNotEmpty()) {
            val rsiArr = indicatorBundle.rsi.values
            val activeRsiIdx = state.inspectedGlobalIndex?.takeIf { it in rsiArr.indices }
                ?: rsiArr.lastIndex.takeIf { it >= 0 }
            val latestRsiValue = activeRsiIdx?.let { rsiArr[it] }?.takeIf { it.isFinite() }

            InteractiveChartStatusAndIndicatorChipBar(
                isLiveUiActive = isLiveUiActive,
                lastTickDirection = lastTickDirection,
                bullColor = bullColor,
                bearColor = bearColor,
                accentColor = accentColor,
                showEma = state.showEmaOverlays,
                showRsi = state.showRsiSubPanel,
                rsiValue = latestRsiValue,
                showBollinger = state.showBollingerBands,
                showAtrStop = state.showAtrTrailingStop,
                showMacd = state.showMacdSubPanel,
                maxHighText = "H ${formatPrice(maxHighRaw)}",
                minLowText = "L ${formatPrice(minLowRaw)}"
            )
            Spacer(Modifier.height(6.dp))
        }

        val canvasContainerModifier = (if (fillMaxHeight) {
            Modifier
                .fillMaxWidth()
                .weight(1f)
        } else {
            Modifier
                .fillMaxWidth()
                .height(chartHeight)
        })
            .clip(RoundedCornerShape(ConcentricTokens.TileRadius))
            .background(
                if (tpColors.isDark) com.example.ui.theme.ProChartContainerBg
                else Color.White
            )
            .border(
                width = 1.dp,
                color = if (tpColors.isDark) com.example.ui.theme.ProChartBorder else Color(0xFFE5E5EA),
                shape = RoundedCornerShape(ConcentricTokens.TileRadius)
            )

        BoxWithConstraints(modifier = canvasContainerModifier) {
            if (isLoading && visibleCandles.isEmpty()) {
                AppleChartSkeletonBox(
                    modifier = Modifier.fillMaxSize(),
                    cornerRadius = ConcentricTokens.TileRadius
                )
            } else if (visibleCandles.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("interactive_candlestick_empty"),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CandlestickChart,
                            contentDescription = null,
                            tint = tpColors.textMuted,
                            modifier = Modifier.size(28.dp)
                        )
                        Text(
                            text = if (isId) "Data historis candlestick belum tersedia" else "Historical candlestick data unavailable",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = tpColors.textMuted,
                                fontWeight = FontWeight.Medium
                            )
                        )
                    }
                }
            } else {
                val rawSpan = (maxHighRaw - minLowRaw).takeIf { it > 0.0 }
                    ?: (maxHighRaw * 0.02).coerceAtLeast(1e-4)
                val paddedMin = (minLowRaw - rawSpan * 0.08).coerceAtLeast(0.0)
                val paddedMax = maxHighRaw + rawSpan * 0.08
                val priceRange = (paddedMax - paddedMin).coerceAtLeast(1e-6)
                val maxVolume = if (state.showVolumeBars) {
                    val baseMaxVol = visibleCandles.maxOfOrNull { it.volume }?.coerceAtLeast(1L) ?: 1L
                    if (includesLiveBar && effectiveLiveCandle != null) {
                        max(baseMaxVol, effectiveLiveCandle.volume)
                    } else baseMaxVol
                } else 1L

                val sampleLabel = formatPrice(paddedMax)
                val yAxisGutterDp = when {
                    sampleLabel.length >= 12 -> 78.dp
                    sampleLabel.length >= 9 -> 68.dp
                    else -> 58.dp
                }
                val yAxisGutterPx = with(density) { yAxisGutterDp.toPx() }
                val leftPadPx = with(density) { 8.dp.toPx() }
                val topPadPx = with(density) { 10.dp.toPx() }
                val bottomPadPx = with(density) { 8.dp.toPx() }

                val gridColor = if (tpColors.isDark) com.example.ui.theme.ProChartGrid else Color(0xFFECECF0)
                val hairlineColor = if (tpColors.isDark) com.example.ui.theme.ProChartBorder else Color(0xFFE5E5EA)
                val labelColor = if (tpColors.isDark) com.example.ui.theme.ProChartAxisText else tpColors.textSecondary
                val axisLabelStyle: TextStyle = TabularMonoTextStyle.copy(
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = labelColor
                )
                val pillLabelStyle: TextStyle = TabularMonoTextStyle.copy(
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                val ema9Color = Color(0xFF0A84FF)
                val ema20Color = Color(0xFFFFB800)
                val crosshairColor = com.example.ui.theme.ProChartCrosshair
                val canvasWidthPx = with(density) { maxWidth.toPx() }
                val plotWidthEstimatePx = (canvasWidthPx - leftPadPx - yAxisGutterPx).coerceAtLeast(1f)

                // Pre-allocated Compose Graphics primitives & cached Y-axis TextLayoutResults
                // so 60-120Hz real-time ticks incur ZERO per-frame Path / PathEffect / TextMeasurer GC churn!
                val ema9Path = remember { Path() }
                val ema20Path = remember { Path() }
                val dashedGrid = remember { PathEffect.dashPathEffect(floatArrayOf(7f, 7f), 0f) }
                val liveRayDash = remember { PathEffect.dashPathEffect(floatArrayOf(5f, 5f), 0f) }
                val tickCount = 4
                val yAxisTickLayouts = remember(paddedMin, paddedMax, axisLabelStyle) {
                    List(tickCount + 1) { t ->
                        val frac = t.toFloat() / tickCount
                        val tickPrice = paddedMin + (1.0 - frac) * priceRange
                        textMeasurer.measure(
                            text = formatPrice(tickPrice),
                            style = axisLabelStyle,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
                val chartAccessibilityText = if (isId) {
                    "Grafik candlestick interaktif menampilkan ${visibleCandles.size} dari ${sanitizedCandles.size} bar historis. Cubit untuk zoom, geser untuk riwayat, ketuk untuk inspeksi OHLC."
                } else {
                    "Interactive candlestick chart showing ${visibleCandles.size} of ${sanitizedCandles.size} historical bars. Pinch to zoom, drag to pan history, tap to inspect OHLC."
                }

                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("interactive_candlestick_canvas")
                        .semantics { contentDescription = chartAccessibilityText }
                        .pointerInput(sanitizedCandles.size, plotWidthEstimatePx) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val touchSlop = viewConfiguration.touchSlop
                                var lockedHorizontal = false
                                var accumDx = 0f
                                var accumDy = 0f

                                while (true) {
                                    val event = awaitPointerEvent()
                                    val pressedChanges = event.changes.filter { it.pressed }
                                    if (pressedChanges.isEmpty()) break

                                    if (pressedChanges.size >= 2) {
                                        errorBoundary.guardUnit(chartModuleKey, "InteractiveCandlestick.pinchZoom", language = language) {
                                            val zoomChange = event.calculateZoom()
                                            val panChange = event.calculatePan()
                                            val plotW = (size.width - leftPadPx - yAxisGutterPx).coerceAtLeast(1f)
                                            if (abs(zoomChange - 1f) > 0.005f) {
                                                state.zoomBy(zoomChange)
                                            }
                                            if (abs(panChange.x) > 0.5f) {
                                                state.panByPixels(panChange.x, plotW)
                                            }
                                        }
                                        pressedChanges.forEach { if (it.positionChanged()) it.consume() }
                                        lockedHorizontal = true
                                        continue
                                    }

                                    val change = pressedChanges.firstOrNull() ?: break
                                    val delta = change.position - change.previousPosition
                                    accumDx += delta.x
                                    accumDy += delta.y

                                    if (!lockedHorizontal) {
                                        val absX = abs(accumDx)
                                        val absY = abs(accumDy)
                                        if (absY > touchSlop && absY > absX * 1.1f) {
                                            // Yield immediately to parent vertical scroll containers
                                            break
                                        }
                                        if (absX > touchSlop && absX > absY * 1.15f) {
                                            lockedHorizontal = true
                                        }
                                    }

                                    if (lockedHorizontal) {
                                        errorBoundary.guardUnit(chartModuleKey, "InteractiveCandlestick.dragPan", language = language) {
                                            val plotW = (size.width - leftPadPx - yAxisGutterPx).coerceAtLeast(1f)
                                            if (state.interactionMode == CandlestickInteractionMode.CROSSHAIR) {
                                                val relX = (change.position.x - leftPadPx).coerceIn(0f, plotW)
                                                val count = state.effectiveVisibleCount().coerceAtLeast(1)
                                                val localIdx = ((relX / plotW) * count).toInt().coerceIn(0, count - 1)
                                                state.selectVisibleLocalIndex(localIdx, toggleIfSame = false)
                                            } else {
                                                state.panByPixels(delta.x, plotW)
                                            }
                                        }
                                        if (change.positionChanged()) change.consume()
                                    }
                                }
                            }
                        }
                        .pointerInput(sanitizedCandles.size, visibleRange, activeDrawingTool, pendingDrawingAnchor, paddedMin, paddedMax) {
                            detectTapGestures(
                                onTap = { offset ->
                                    errorBoundary.guardUnit(chartModuleKey, "InteractiveCandlestick.tap", language = language) {
                                        if (visibleCandles.isEmpty()) return@guardUnit
                                        val plotW = (size.width - leftPadPx - yAxisGutterPx).coerceAtLeast(1f)
                                        val relX = (offset.x - leftPadPx).coerceIn(0f, plotW)
                                        val count = visibleCandles.size.coerceAtLeast(1)
                                        val localIdx = ((relX / plotW) * count).toInt().coerceIn(0, count - 1)

                                        val tool = activeDrawingTool
                                        if (tool != null && onSaveChartDrawing != null) {
                                            val priceBottomTap = if (state.showVolumeBars) size.height * 0.77f else size.height - bottomPadPx
                                            val priceHeightTap = (priceBottomTap - topPadPx).coerceAtLeast(24f)
                                            val normY = ((priceBottomTap - offset.y) / priceHeightTap).coerceIn(0f, 1f)
                                            val tappedPrice = (paddedMin + normY * priceRange).coerceAtLeast(1e-6)
                                            val tappedTs = visibleCandles[localIdx].timestampMillis
                                            haptics.selectionTick()
                                            if (tool == com.example.data.ChartDrawingType.HORIZONTAL_SR) {
                                                onSaveChartDrawing(tool, tappedTs, tappedPrice, tappedTs, tappedPrice)
                                                activeDrawingTool = null
                                                pendingDrawingAnchor = null
                                            } else {
                                                val anchor = pendingDrawingAnchor
                                                if (anchor == null) {
                                                    pendingDrawingAnchor = PendingDrawingAnchor(tappedTs, tappedPrice)
                                                } else {
                                                    onSaveChartDrawing(tool, anchor.timestampMillis, anchor.price, tappedTs, tappedPrice)
                                                    pendingDrawingAnchor = null
                                                    activeDrawingTool = null
                                                }
                                            }
                                            return@guardUnit
                                        }

                                        haptics.selectionTick()
                                        state.selectVisibleLocalIndex(localIdx, toggleIfSame = true)
                                    }
                                },
                                onLongPress = { offset ->
                                    errorBoundary.guardUnit(chartModuleKey, "InteractiveCandlestick.longPress", language = language) {
                                        if (visibleCandles.isEmpty()) return@guardUnit
                                        val plotW = (size.width - leftPadPx - yAxisGutterPx).coerceAtLeast(1f)
                                        val relX = (offset.x - leftPadPx).coerceIn(0f, plotW)
                                        val count = visibleCandles.size.coerceAtLeast(1)
                                        val localIdx = ((relX / plotW) * count).toInt().coerceIn(0, count - 1)
                                        haptics.selectionTick()
                                        state.selectVisibleLocalIndex(localIdx, toggleIfSame = false)
                                    }
                                }
                            )
                        }
                ) {
                    errorBoundary.guardUnit(
                        moduleKey = chartModuleKey,
                        operationTag = "InteractiveCandlestick.drawCanvas",
                        language = language
                    ) {
                    val totalW = size.width
                    val totalH = size.height
                    if (totalW < 24f || totalH < 24f || visibleCandles.isEmpty() || sanitizedCandles.isEmpty()) {
                        return@guardUnit
                    }
                    val plotLeft = leftPadPx
                    val plotRight = (totalW - yAxisGutterPx).coerceAtLeast(plotLeft + 24f)
                    val plotWidth = (plotRight - plotLeft).coerceAtLeast(1f)

                    val showVol = state.showVolumeBars
                    val priceTop = topPadPx
                    val priceBottom = if (showVol) {
                        totalH * 0.77f
                    } else {
                        totalH - bottomPadPx
                    }
                    val priceHeight = (priceBottom - priceTop).coerceAtLeast(24f)
                    val volTop = priceBottom + 6.dp.toPx()
                    val volBottom = (totalH - bottomPadPx).coerceAtLeast(volTop + 8f)
                    val volHeight = (volBottom - volTop).coerceAtLeast(1f)

                    fun yForPrice(price: Double): Float {
                        val norm = ((price - paddedMin) / priceRange).toFloat().coerceIn(0f, 1f)
                        return priceBottom - norm * priceHeight
                    }

                    val animCloseRaw = animatedLiveClose.value.toDouble()
                    val latestClose = if (animCloseRaw.isFinite() && animCloseRaw > 0.0) {
                        animCloseRaw
                    } else {
                        (effectiveLiveCandle ?: sanitizedCandles.last()).close
                    }
                    val pulseAlpha = tickPulseAlpha.value.coerceIn(0f, 1f)
                    val liveTickAccent = when (lastTickDirection) {
                        RealtimeTickDirection.UP -> bullColor
                        RealtimeTickDirection.DOWN -> bearColor
                        RealtimeTickDirection.FLAT -> accentColor
                    }

                    // Pre-compute right Y-axis live/inspected price pill bounds so colliding Y-axis tick labels
                    // gracefully yield instead of getting half-clipped behind the pill
                    val badgePrice = inspectedCandle?.close ?: latestClose
                    val tailOpen = (effectiveLiveCandle ?: sanitizedCandles.last()).open
                    val badgeColor = when {
                        inspectedCandle != null -> tpColors.blueAccent
                        pulseAlpha > 0.08f && lastTickDirection != RealtimeTickDirection.FLAT -> liveTickAccent
                        latestClose >= tailOpen -> bullColor
                        else -> bearColor
                    }
                    val badgeVisible = badgePrice in paddedMin..paddedMax
                    val badgeMeasured = if (badgeVisible) {
                        textMeasurer.measure(
                            text = formatPrice(badgePrice),
                            style = pillLabelStyle,
                            maxLines = 1,
                            softWrap = false
                        )
                    } else null
                    val pillPadH = 5.dp.toPx()
                    val pillPadV = 2.5.dp.toPx()
                    val pillH = (badgeMeasured?.size?.height ?: 0) + pillPadV * 2f
                    val pillTop = if (badgeVisible) {
                        val badgeY = yForPrice(badgePrice)
                        (badgeY - pillH / 2f).coerceIn(2f, (priceBottom - pillH).coerceAtLeast(2f))
                    } else -1000f
                    val pillClearancePx = 2.5.dp.toPx()

                    // 1. Horizontal price gridlines + vertical TradingView time gridlines + collision-free Y-axis labels
                    val vGridCols = 4
                    for (c in 1 until vGridCols) {
                        val vx = plotLeft + (c.toFloat() / vGridCols) * plotWidth
                        drawLine(
                            color = gridColor.copy(alpha = if (tpColors.isDark) 0.55f else 0.48f),
                            start = Offset(vx, priceTop),
                            end = Offset(vx, totalH - bottomPadPx),
                            strokeWidth = 0.7.dp.toPx(),
                            pathEffect = dashedGrid
                        )
                    }
                    for (t in 0..tickCount) {
                        val frac = t.toFloat() / tickCount
                        val y = priceTop + frac * priceHeight
                        drawLine(
                            color = gridColor.copy(alpha = if (tpColors.isDark) 0.85f else 0.72f),
                            start = Offset(plotLeft, y),
                            end = Offset(plotRight, y),
                            strokeWidth = 0.85.dp.toPx(),
                            pathEffect = dashedGrid
                        )
                        val measured = yAxisTickLayouts[t]
                        val labelX = plotRight + 6.dp.toPx()
                        val labelY = (y - measured.size.height / 2f).coerceIn(
                            2f,
                            (totalH - measured.size.height - 2f).coerceAtLeast(2f)
                        )
                        val labelBottom = labelY + measured.size.height
                        val overlapsPricePill = badgeVisible &&
                            labelBottom >= (pillTop - pillClearancePx) &&
                            labelY <= (pillTop + pillH + pillClearancePx)
                        if (!overlapsPricePill) {
                            drawText(
                                textLayoutResult = measured,
                                topLeft = Offset(labelX, labelY)
                            )
                        }
                    }

                    // Y-axis vertical separator hairline
                    drawLine(
                        color = hairlineColor.copy(alpha = 0.85f),
                        start = Offset(plotRight, priceTop),
                        end = Offset(plotRight, totalH - bottomPadPx),
                        strokeWidth = 0.9.dp.toPx()
                    )

                    if (showVol) {
                        drawLine(
                            color = hairlineColor.copy(alpha = 0.55f),
                            start = Offset(plotLeft, priceBottom + 2.dp.toPx()),
                            end = Offset(plotRight, priceBottom + 2.dp.toPx()),
                            strokeWidth = 0.75.dp.toPx()
                        )
                    }

                    val count = visibleCandles.size.coerceAtLeast(1)
                    val slotWidth = plotWidth / count
                    val bodyWidth = (slotWidth * 0.64f).coerceIn(2.dp.toPx(), 15.dp.toPx())
                    val wickStroke = (slotWidth * 0.14f).coerceIn(1.1.dp.toPx(), 2.2.dp.toPx())

                    val inspectedLocalIdx = state.inspectedGlobalIndex?.let { globalIdx ->
                        if (globalIdx in visibleRange) globalIdx - visibleRange.first else null
                    }

                    // 2. Clipped plot area: Volume histogram, Candlesticks, EMA overlays, Live price ray & beacon
                    clipRect(
                        left = plotLeft,
                        top = 0f,
                        right = plotRight,
                        bottom = totalH
                    ) {
                        // Volume sub-histogram
                        if (showVol) {
                            visibleCandles.forEachIndexed { localIdx, rawCandle ->
                                val isLiveTail = (visibleRange.first + localIdx) == sanitizedCandles.lastIndex
                                val candle = if (isLiveTail && effectiveLiveCandle != null) effectiveLiveCandle else rawCandle
                                val drawClose = if (isLiveTail) latestClose else candle.close
                                val cx = plotLeft + localIdx * slotWidth + slotWidth / 2f
                                val isBull = drawClose >= candle.open
                                val volFrac = (candle.volume.toDouble() / maxVolume.toDouble())
                                    .toFloat()
                                    .coerceIn(0f, 1f)
                                val barH = max(volFrac * volHeight, if (candle.volume > 0L) 2.dp.toPx() else 0f)
                                if (barH > 0f) {
                                    val isInspected = inspectedLocalIdx == localIdx
                                    val barAlpha = when {
                                        isInspected -> 0.78f
                                        isLiveTail && isLiveUiActive -> 0.44f + pulseAlpha * 0.22f
                                        else -> 0.28f
                                    }
                                    drawRoundRect(
                                        color = (if (isBull) bullColor else bearColor).copy(alpha = barAlpha),
                                        topLeft = Offset(cx - bodyWidth / 2f, volBottom - barH),
                                        size = Size(bodyWidth, barH),
                                        cornerRadius = CornerRadius(1.2.dp.toPx(), 1.2.dp.toPx())
                                    )
                                }
                            }
                        }

                        // Candlesticks (wicks + bodies, with live animated O(1) forming bar on rightmost edge)
                        visibleCandles.forEachIndexed { localIdx, rawCandle ->
                            val isLiveTail = (visibleRange.first + localIdx) == sanitizedCandles.lastIndex
                            val candle = if (isLiveTail && effectiveLiveCandle != null) effectiveLiveCandle else rawCandle
                            val drawClose = if (isLiveTail) latestClose else candle.close
                            val drawHigh = if (isLiveTail) max(candle.high, drawClose) else candle.high
                            val drawLow = if (isLiveTail) min(candle.low, drawClose) else candle.low

                            val cx = plotLeft + localIdx * slotWidth + slotWidth / 2f
                            val isBull = drawClose >= candle.open
                            val candleColor = if (isBull) bullColor else bearColor
                            val isInspected = inspectedLocalIdx == localIdx

                            val highY = yForPrice(drawHigh)
                            val lowY = yForPrice(drawLow)
                            val openY = yForPrice(candle.open)
                            val closeY = yForPrice(drawClose)

                            if (isInspected) {
                                drawRect(
                                    color = crosshairColor.copy(alpha = 0.08f),
                                    topLeft = Offset(cx - slotWidth / 2f, priceTop),
                                    size = Size(slotWidth, priceHeight)
                                )
                            }

                            drawLine(
                                color = candleColor,
                                start = Offset(cx, highY),
                                end = Offset(cx, lowY),
                                strokeWidth = wickStroke,
                                cap = StrokeCap.Round
                            )

                            val bodyTop = min(openY, closeY)
                            val bodyHeight = max(abs(openY - closeY), 1.8.dp.toPx())
                            if (isLiveTail && isLiveUiActive) {
                                drawRoundRect(
                                    brush = Brush.verticalGradient(
                                        colors = listOf(
                                            candleColor.copy(alpha = 1f),
                                            candleColor.copy(alpha = 0.82f)
                                        ),
                                        startY = bodyTop,
                                        endY = bodyTop + bodyHeight
                                    ),
                                    topLeft = Offset(cx - bodyWidth / 2f, bodyTop),
                                    size = Size(bodyWidth, bodyHeight),
                                    cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx())
                                )
                                if (pulseAlpha > 0.02f) {
                                    drawRoundRect(
                                        color = Color.White.copy(alpha = pulseAlpha * 0.55f),
                                        topLeft = Offset(cx - bodyWidth / 2f, bodyTop),
                                        size = Size(bodyWidth, bodyHeight),
                                        cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx()),
                                        style = Stroke(width = 1.dp.toPx())
                                    )
                                }
                            } else {
                                drawRoundRect(
                                    color = candleColor,
                                    topLeft = Offset(cx - bodyWidth / 2f, bodyTop),
                                    size = Size(bodyWidth, bodyHeight),
                                    cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx())
                                )
                            }

                            if (isInspected) {
                                drawRoundRect(
                                    color = Color.White.copy(alpha = 0.85f),
                                    topLeft = Offset(cx - bodyWidth / 2f - 1.dp.toPx(), bodyTop - 1.dp.toPx()),
                                    size = Size(bodyWidth + 2.dp.toPx(), bodyHeight + 2.dp.toPx()),
                                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                                    style = Stroke(width = 1.dp.toPx())
                                )
                            }
                        }

                        // EMA-9 and EMA-20 Overlays (pre-allocated Paths + O(1) live tail EMA update)
                        if (state.showEmaOverlays && visibleCandles.size >= 2) {
                            ema9Path.reset()
                            ema20Path.reset()
                            val liveEma9Tail = RealTimeCandlestickTickEngine.computeIncrementalLastEma(
                                emaSeries = ema9Series,
                                liveClose = latestClose,
                                period = 9
                            )
                            val liveEma20Tail = RealTimeCandlestickTickEngine.computeIncrementalLastEma(
                                emaSeries = ema20Series,
                                liveClose = latestClose,
                                period = 20
                            )
                            visibleCandles.forEachIndexed { localIdx, _ ->
                                val globalIdx = visibleRange.first + localIdx
                                val isLiveTail = globalIdx == sanitizedCandles.lastIndex
                                val cx = plotLeft + localIdx * slotWidth + slotWidth / 2f
                                val val9 = if (isLiveTail) liveEma9Tail else ema9Series.getOrElse(globalIdx) { visibleCandles[localIdx].close }
                                val val20 = if (isLiveTail) liveEma20Tail else ema20Series.getOrElse(globalIdx) { visibleCandles[localIdx].close }
                                val y9 = yForPrice(val9)
                                val y20 = yForPrice(val20)
                                if (localIdx == 0) {
                                    ema9Path.moveTo(cx, y9)
                                    ema20Path.moveTo(cx, y20)
                                } else {
                                    ema9Path.lineTo(cx, y9)
                                    ema20Path.lineTo(cx, y20)
                                }
                            }
                            drawPath(
                                path = ema20Path,
                                color = ema20Color,
                                style = Stroke(
                                    width = 1.7.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                            )
                            drawPath(
                                path = ema9Path,
                                color = ema9Color,
                                style = Stroke(
                                    width = 1.9.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                            )
                        }

                        // Bollinger Bands (20, 2σ) Overlay
                        if (state.showBollingerBands && visibleCandles.size >= 3) {
                            drawBollingerBandsOverlay(
                                bollinger = indicatorBundle.bollinger,
                                visibleRange = visibleRange,
                                plotLeft = plotLeft,
                                slotWidth = slotWidth,
                                yForPrice = ::yForPrice,
                                bandColor = if (tpColors.isDark) com.example.ui.theme.ApplePurpleDark else com.example.ui.theme.ApplePurple
                            )
                        }

                        // ATR Trailing Stop Overlay
                        if (state.showAtrTrailingStop && visibleCandles.size >= 3) {
                            drawAtrTrailingStopOverlay(
                                atrStop = indicatorBundle.atrTrailingStop,
                                visibleRange = visibleRange,
                                plotLeft = plotLeft,
                                slotWidth = slotWidth,
                                yForPrice = ::yForPrice,
                                bullColor = bullColor,
                                bearColor = bearColor
                            )
                        }

                        // User Technical Drawings (Trendline, Horizontal S/R, Fibonacci Retracement)
                        if (chartDrawings.isNotEmpty() || pendingDrawingAnchor != null) {
                            drawPersistedChartDrawings(
                                drawings = chartDrawings,
                                pendingAnchor = pendingDrawingAnchor,
                                activeTool = activeDrawingTool,
                                allCandles = sanitizedCandles,
                                visibleRange = visibleRange,
                                plotLeft = plotLeft,
                                plotRight = plotRight,
                                slotWidth = slotWidth,
                                yForPrice = ::yForPrice,
                                textMeasurer = textMeasurer,
                                labelStyle = axisLabelStyle.copy(fontSize = 8.5.sp, fontWeight = FontWeight.Bold),
                                formatPrice = formatPrice,
                                blueColor = tpColors.blueAccent,
                                amberColor = tpColors.amberAccent,
                                purpleColor = if (tpColors.isDark) com.example.ui.theme.ApplePurpleDark else com.example.ui.theme.ApplePurple
                            )
                        }

                        // Live price dashed horizontal ray + event-driven tick beacon on live forming candle
                        if (latestClose in paddedMin..paddedMax) {
                            val liveY = yForPrice(latestClose)
                            val rayColor = if (pulseAlpha > 0.05f) liveTickAccent else accentColor
                            drawLine(
                                color = rayColor.copy(alpha = (0.72f + pulseAlpha * 0.24f).coerceAtMost(0.96f)),
                                start = Offset(plotLeft, liveY),
                                end = Offset(plotRight, liveY),
                                strokeWidth = (1.dp.toPx() + pulseAlpha * 0.5.dp.toPx()),
                                pathEffect = liveRayDash
                            )

                            if (isLiveUiActive && includesLiveBar && state.isLiveEdgeAnchored()) {
                                val liveCx = plotLeft + (visibleCandles.lastIndex) * slotWidth + slotWidth / 2f
                                val beaconCenter = Offset(liveCx, liveY)
                                if (pulseAlpha > 0.02f) {
                                    val haloRadius = (5.dp.toPx() + (1f - pulseAlpha) * 11.dp.toPx())
                                    drawCircle(
                                        brush = Brush.radialGradient(
                                            colors = listOf(
                                                liveTickAccent.copy(alpha = pulseAlpha * 0.52f),
                                                Color.Transparent
                                            ),
                                            center = beaconCenter,
                                            radius = haloRadius
                                        ),
                                        radius = haloRadius,
                                        center = beaconCenter
                                    )
                                }
                                drawCircle(
                                    color = Color.White,
                                    radius = 3.2.dp.toPx(),
                                    center = beaconCenter
                                )
                                drawCircle(
                                    color = liveTickAccent,
                                    radius = 2.1.dp.toPx(),
                                    center = beaconCenter
                                )
                            }
                        }

                        // Inspected candle crosshair vertical + horizontal lines
                        inspectedLocalIdx?.let { localIdx ->
                            val candle = visibleCandles.getOrNull(localIdx) ?: return@let
                            val isLiveTail = (visibleRange.first + localIdx) == sanitizedCandles.lastIndex
                            val cx = plotLeft + localIdx * slotWidth + slotWidth / 2f
                            val cy = yForPrice(if (isLiveTail) latestClose else candle.close)
                            drawLine(
                                color = crosshairColor,
                                start = Offset(cx, priceTop),
                                end = Offset(cx, totalH - bottomPadPx),
                                strokeWidth = 1.dp.toPx(),
                                pathEffect = dashedGrid
                            )
                            drawLine(
                                color = crosshairColor,
                                start = Offset(plotLeft, cy),
                                end = Offset(plotRight, cy),
                                strokeWidth = 1.dp.toPx(),
                                pathEffect = dashedGrid
                            )
                            drawCircle(
                                color = Color.White,
                                radius = 4.dp.toPx(),
                                center = Offset(cx, cy)
                            )
                            drawCircle(
                                color = tpColors.blueAccent,
                                radius = 2.6.dp.toPx(),
                                center = Offset(cx, cy)
                            )
                        }
                    }

                    // 3. Right Y-Axis Price Pill Badge (Latest live tick price or Inspected Crosshair price)
                    if (badgeVisible && badgeMeasured != null) {
                        val pillW = min(badgeMeasured.size.width + pillPadH * 2, yAxisGutterPx - 4.dp.toPx())
                        drawRoundRect(
                            color = badgeColor,
                            topLeft = Offset(plotRight + 2.dp.toPx(), pillTop),
                            size = Size(pillW, pillH),
                            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                        )
                        drawText(
                            textLayoutResult = badgeMeasured,
                            topLeft = Offset(plotRight + 2.dp.toPx() + pillPadH, pillTop + pillPadV)
                        )
                    }
                    }
                }
            }
        }

        // Dynamic Bottom Time X-Axis Row aligned to current visible historical slice
        if (visibleCandles.isNotEmpty()) {
            val subSampleMax = visibleCandles.maxOfOrNull { it.high } ?: 100.0
            val subSampleLabel = formatPrice(subSampleMax)
            val subGutterDp = when {
                subSampleLabel.length >= 12 -> 78.dp
                subSampleLabel.length >= 9 -> 68.dp
                else -> 58.dp
            }
            if (state.showRsiSubPanel || state.showMacdSubPanel) {
                if (state.showRsiSubPanel) {
                    Spacer(Modifier.height(6.dp))
                    CandlestickRsiSubPanel(
                        rsiSeries = indicatorBundle.rsi,
                        visibleRange = visibleRange,
                        yAxisGutterDp = subGutterDp,
                        inspectedGlobalIndex = state.inspectedGlobalIndex
                    )
                }
                if (state.showMacdSubPanel) {
                    Spacer(Modifier.height(6.dp))
                    CandlestickMacdSubPanel(
                        macdSeries = indicatorBundle.macd,
                        visibleRange = visibleRange,
                        yAxisGutterDp = subGutterDp,
                        inspectedGlobalIndex = state.inspectedGlobalIndex
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 6.dp, end = subGutterDp + 4.dp)
                    .testTag("interactive_candlestick_time_axis"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val sampleLen = visibleCandles.firstOrNull()?.label?.length ?: 0
                val maxLabelCount = if (sampleLen >= 10) 3 else 4
                val indices = remember(visibleCandles.size, maxLabelCount) {
                    val rawIndices = when {
                        visibleCandles.size <= 1 -> listOf(0)
                        visibleCandles.size == 2 -> listOf(0, 1)
                        visibleCandles.size <= 5 || maxLabelCount == 3 -> listOf(
                            0,
                            visibleCandles.size / 2,
                            visibleCandles.lastIndex
                        )
                        else -> listOf(
                            0,
                            visibleCandles.size / 3,
                            (visibleCandles.size * 2) / 3,
                            visibleCandles.lastIndex
                        )
                    }
                    rawIndices.distinct()
                }
                val dedupedLabels = remember(indices, visibleCandles) {
                    val seen = HashSet<String>()
                    indices.mapNotNull { idx ->
                        val lbl = visibleCandles.getOrNull(idx)?.label?.trim().orEmpty()
                        if (lbl.isNotEmpty() && seen.add(lbl)) lbl else null
                    }
                }
                dedupedLabels.forEach { label ->
                    Text(
                        text = label,
                        style = TabularMonoTextStyle.copy(
                            fontSize = 9.5.sp,
                            color = tpColors.textSubtle
                        ),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InteractiveChartStatusAndIndicatorChipBar(
    isLiveUiActive: Boolean,
    lastTickDirection: RealtimeTickDirection,
    bullColor: Color,
    bearColor: Color,
    accentColor: Color,
    showEma: Boolean,
    showRsi: Boolean,
    rsiValue: Double?,
    showBollinger: Boolean,
    showAtrStop: Boolean,
    showMacd: Boolean,
    maxHighText: String,
    minLowText: String
) {
    val tpColors = TradePulseTheme.colors
    val liveDotColor = when (lastTickDirection) {
        RealtimeTickDirection.UP -> bullColor
        RealtimeTickDirection.DOWN -> bearColor
        RealtimeTickDirection.FLAT -> accentColor
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        FlowRow(
            modifier = Modifier
                .weight(1f, fill = false)
                .padding(end = 8.dp)
                .heightIn(max = 52.dp)
                .verticalScroll(rememberScrollState())
                .testTag("interactive_candlestick_overlay_badges"),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
        ) {
            if (isLiveUiActive) {
                LiveTickIndicatorPill(
                    dotColor = liveDotColor,
                    modifier = Modifier.testTag("interactive_candlestick_live_pill")
                )
            }
            if (showEma) {
                EmaLegendPill(
                    ema9Color = tpColors.blueOnSoft,
                    ema20Color = tpColors.amberText
                )
            }
            if (showRsi) {
                val rsiLabel = if (rsiValue != null && rsiValue.isFinite()) {
                    "RSI(14) ${String.format(Locale.US, "%.1f", rsiValue)}"
                } else {
                    "RSI(14)"
                }
                val purpleAccent = if (tpColors.isDark) com.example.ui.theme.ApplePurpleDark else Color(0xFF7E22CE)
                val rsiAccent = when {
                    rsiValue != null && rsiValue >= 70.0 -> tpColors.redText
                    rsiValue != null && rsiValue <= 30.0 -> tpColors.greenText
                    else -> purpleAccent
                }
                IndicatorLegendBadgePill(
                    text = rsiLabel,
                    dotColor = rsiAccent,
                    modifier = Modifier.testTag("interactive_candlestick_rsi_pill")
                )
            }
            if (showBollinger) {
                IndicatorLegendBadgePill(
                    text = "BB(20)",
                    dotColor = if (tpColors.isDark) com.example.ui.theme.ApplePurpleDark else Color(0xFF7E22CE),
                    modifier = Modifier.testTag("interactive_candlestick_bb_pill")
                )
            }
            if (showAtrStop) {
                IndicatorLegendBadgePill(
                    text = "ATR Stop",
                    dotColor = tpColors.greenText,
                    modifier = Modifier.testTag("interactive_candlestick_atr_pill")
                )
            }
            if (showMacd) {
                IndicatorLegendBadgePill(
                    text = "MACD",
                    dotColor = tpColors.blueOnSoft,
                    modifier = Modifier.testTag("interactive_candlestick_macd_pill")
                )
            }
        }

        // Right-aligned compact H/L price range capsule matching LIVE / EMA / indicator pills
        val hlBg = if (tpColors.isDark) tpColors.subtleSurface else Color.White.copy(alpha = 0.96f)
        val hlBorder = if (tpColors.isDark) tpColors.hairline else tpColors.cardBorder
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(hlBg)
                .border(0.85.dp, hlBorder, CircleShape)
                .padding(horizontal = 8.dp, vertical = 3.5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = maxHighText,
                style = TabularMonoTextStyle.copy(
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = tpColors.greenText
                ),
                maxLines = 1,
                softWrap = false
            )
            Box(
                modifier = Modifier
                    .width(0.85.dp)
                    .height(10.dp)
                    .background(tpColors.hairline)
            )
            Text(
                text = minLowText,
                style = TabularMonoTextStyle.copy(
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = tpColors.redText
                ),
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun InteractiveCandlestickToolbar(
    visibleCount: Int,
    totalCount: Int,
    isModified: Boolean,
    showEma: Boolean,
    showVolume: Boolean,
    showBollinger: Boolean,
    showAtrStop: Boolean,
    showRsiPanel: Boolean,
    showMacdPanel: Boolean,
    interactionMode: CandlestickInteractionMode,
    canZoomIn: Boolean,
    canZoomOut: Boolean,
    isId: Boolean,
    onToggleEma: () -> Unit,
    onToggleVolume: () -> Unit,
    onToggleBollinger: () -> Unit,
    onToggleAtrStop: () -> Unit,
    onToggleRsiPanel: () -> Unit,
    onToggleMacdPanel: () -> Unit,
    onToggleInteractionMode: () -> Unit,
    onZoomOut: () -> Unit,
    onZoomIn: () -> Unit,
    onResetViewport: () -> Unit
) {
    val tpColors = TradePulseTheme.colors
    var indicatorsDropdownExpanded by remember { mutableStateOf(false) }
    val modeLabel = if (interactionMode == CandlestickInteractionMode.PAN_ZOOM) {
        if (isId) "Geser" else "Pan"
    } else {
        if (isId) "Kursor" else "Scrub"
    }
    val modeIcon = if (interactionMode == CandlestickInteractionMode.PAN_ZOOM) {
        Icons.Rounded.OpenWith
    } else {
        Icons.Rounded.CenterFocusWeak
    }
    val modeCd = if (isId) "Ubah mode geser atau kursor OHLC" else "Switch between pan and crosshair scrub mode"
    val emaCd = if (isId) "Tampilkan atau sembunyikan EMA 9 dan EMA 20" else "Toggle EMA 9 and EMA 20 overlays"
    val volCd = if (isId) "Tampilkan atau sembunyikan batang volume" else "Toggle volume histogram"
    val indicatorsCd = if (isId) "Buka menu indikator teknikal" else "Open technical indicators menu"
    val zoomOutCd = if (isId) "Perkecil grafik candlestick" else "Zoom out candlestick chart"
    val zoomInCd = if (isId) "Perbesar grafik candlestick" else "Zoom in candlestick chart"
    val resetCd = if (isId) "Kembalikan grafik ke posisi terbaru" else "Reset chart zoom and jump to latest bar"

    val activeIndicatorCount = listOf(showEma, showVolume, showBollinger, showAtrStop, showRsiPanel, showMacdPanel).count { it }

    // Clean 2-tier Apple HIG toolbar:
    // Row 1: Primary quick toggles (Pan, EMA, Vol) on the left | Zoom (- / +) flush on the right
    // Row 2: Indicators dropdown + Reset on the left | Visible bar counter flush on the right
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("interactive_candlestick_toolbar"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ChartToolPillButton(
                    label = modeLabel,
                    icon = modeIcon,
                    isSelected = interactionMode == CandlestickInteractionMode.CROSSHAIR,
                    contentDesc = modeCd,
                    modifier = Modifier.testTag("candlestick_mode_toggle_btn"),
                    onClick = onToggleInteractionMode
                )
                ChartToolPillButton(
                    label = "EMA",
                    icon = Icons.AutoMirrored.Rounded.ShowChart,
                    isSelected = showEma,
                    contentDesc = emaCd,
                    modifier = Modifier.testTag("candlestick_ema_toggle_btn"),
                    onClick = onToggleEma
                )
                ChartToolPillButton(
                    label = "Vol",
                    icon = Icons.Rounded.BarChart,
                    isSelected = showVolume,
                    contentDesc = volCd,
                    modifier = Modifier.testTag("candlestick_volume_toggle_btn"),
                    onClick = onToggleVolume
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ChartIconPillButton(
                    icon = Icons.Rounded.Remove,
                    enabled = canZoomOut,
                    contentDesc = zoomOutCd,
                    modifier = Modifier.testTag("candlestick_zoom_out_btn"),
                    onClick = onZoomOut
                )
                ChartIconPillButton(
                    icon = Icons.Rounded.Add,
                    enabled = canZoomIn,
                    contentDesc = zoomInCd,
                    modifier = Modifier.testTag("candlestick_zoom_in_btn"),
                    onClick = onZoomIn
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box {
                    ChartToolPillButton(
                        label = if (isId) "Indikator ($activeIndicatorCount)" else "Indicators ($activeIndicatorCount)",
                        icon = Icons.Rounded.Tune,
                        trailingIcon = Icons.Rounded.KeyboardArrowDown,
                        isSelected = showBollinger || showAtrStop || showRsiPanel || showMacdPanel,
                        contentDesc = indicatorsCd,
                        modifier = Modifier.testTag("interactive_candlestick_indicators_dropdown_btn"),
                        onClick = { indicatorsDropdownExpanded = true }
                    )
                    DropdownMenu(
                        expanded = indicatorsDropdownExpanded,
                        onDismissRequest = { indicatorsDropdownExpanded = false },
                        modifier = Modifier.testTag("interactive_candlestick_indicators_dropdown")
                    ) {
                        DropdownMenuItem(
                            text = { Text("EMA 9 / EMA 20") },
                            trailingIcon = { if (showEma) Icon(Icons.Rounded.Check, contentDescription = null) },
                            onClick = {
                                onToggleEma()
                                indicatorsDropdownExpanded = false
                            },
                            modifier = Modifier.testTag("interactive_dropdown_ema")
                        )
                        DropdownMenuItem(
                            text = { Text(if (isId) "Volume Histogram" else "Volume Bars") },
                            trailingIcon = { if (showVolume) Icon(Icons.Rounded.Check, contentDescription = null) },
                            onClick = {
                                onToggleVolume()
                                indicatorsDropdownExpanded = false
                            },
                            modifier = Modifier.testTag("interactive_dropdown_volume")
                        )
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text("RSI(14)") },
                            trailingIcon = { if (showRsiPanel) Icon(Icons.Rounded.Check, contentDescription = null) },
                            onClick = {
                                onToggleRsiPanel()
                                indicatorsDropdownExpanded = false
                            },
                            modifier = Modifier.testTag("interactive_dropdown_rsi")
                        )
                        DropdownMenuItem(
                            text = { Text("MACD") },
                            trailingIcon = { if (showMacdPanel) Icon(Icons.Rounded.Check, contentDescription = null) },
                            onClick = {
                                onToggleMacdPanel()
                                indicatorsDropdownExpanded = false
                            },
                            modifier = Modifier.testTag("interactive_dropdown_macd")
                        )
                        DropdownMenuItem(
                            text = { Text("Bollinger Bands (20)") },
                            trailingIcon = { if (showBollinger) Icon(Icons.Rounded.Check, contentDescription = null) },
                            onClick = {
                                onToggleBollinger()
                                indicatorsDropdownExpanded = false
                            },
                            modifier = Modifier.testTag("interactive_dropdown_bollinger")
                        )
                        DropdownMenuItem(
                            text = { Text("ATR Trailing Stop") },
                            trailingIcon = { if (showAtrStop) Icon(Icons.Rounded.Check, contentDescription = null) },
                            onClick = {
                                onToggleAtrStop()
                                indicatorsDropdownExpanded = false
                            },
                            modifier = Modifier.testTag("interactive_dropdown_atr")
                        )
                    }
                }

                AnimatedVisibility(
                    visible = isModified,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    ChartToolPillButton(
                        label = "Reset",
                        icon = Icons.Rounded.Refresh,
                        isSelected = true,
                        contentDesc = resetCd,
                        modifier = Modifier.testTag("candlestick_reset_btn"),
                        onClick = onResetViewport
                    )
                }
            }

            Box(
                modifier = Modifier
                    .height(32.dp)
                    .clip(CircleShape)
                    .background(tpColors.subtleSurface)
                    .border(0.75.dp, tpColors.hairline, CircleShape)
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "$visibleCount/$totalCount bar",
                    style = TabularMonoTextStyle.copy(
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = tpColors.textSecondary
                    ),
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
private fun ChartToolPillButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    isSelected: Boolean,
    contentDesc: String,
    modifier: Modifier = Modifier,
    trailingIcon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    onClick: () -> Unit
) {
    val tpColors = TradePulseTheme.colors
    val bgModifier = if (isSelected) {
        Modifier.background(
            Brush.verticalGradient(
                if (tpColors.isDark) listOf(Color(0xFF0A84FF), Color(0xFF0058CC))
                else listOf(Color(0xFF007AFF), Color(0xFF0055D4))
            )
        )
    } else {
        Modifier.background(
            if (tpColors.isDark) Color(0xFF1C1C1E) else Color.White
        )
    }
    val border = if (isSelected) {
        Color.White.copy(alpha = 0.28f)
    } else {
        if (tpColors.isDark) Color(0xFF2C2C2E) else Color(0xFFD1D1D6)
    }
    val fg = if (isSelected) Color.White else tpColors.textPrimary

    Row(
        modifier = modifier
            .height(33.dp)
            .clip(CircleShape)
            .then(bgModifier)
            .border(if (isSelected) 1.dp else 0.85.dp, border, CircleShape)
            .semantics { contentDescription = contentDesc }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (isSelected) Color.White else tpColors.blueAccent,
            modifier = Modifier.size(13.5.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                color = fg
            ),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
        if (trailingIcon != null) {
            Icon(
                imageVector = trailingIcon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(14.dp)
            )
        }
    }
}

@Composable
private fun ChartIconPillButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    enabled: Boolean,
    contentDesc: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val tpColors = TradePulseTheme.colors
    val fg = if (enabled) tpColors.blueAccent else tpColors.textSubtle.copy(alpha = 0.45f)

    Box(
        modifier = modifier
            .size(33.dp)
            .clip(CircleShape)
            .background(if (tpColors.isDark) Color(0xFF1C1C1E) else Color.White)
            .border(
                0.85.dp,
                if (tpColors.isDark) Color(0xFF2C2C2E) else Color(0xFFD1D1D6),
                CircleShape
            )
            .semantics { contentDescription = contentDesc }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = fg,
            modifier = Modifier.size(15.5.dp)
        )
    }
}

@Composable
private fun InteractiveCandlestickOhlcHud(
    candle: Candle,
    isPinnedInspection: Boolean,
    isId: Boolean,
    formatPrice: (Double) -> String,
    onClearInspection: () -> Unit
) {
    val tpColors = TradePulseTheme.colors
    val isBull = candle.close >= candle.open
    val deltaPct = if (candle.open > 0.0) ((candle.close - candle.open) / candle.open) * 100.0 else 0.0
    val deltaColor = if (isBull) tpColors.greenText else tpColors.redText

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("candlestick_ohlc_hud")
            .clip(RoundedCornerShape(12.dp))
            .background(tpColors.subtleSurface)
            .border(
                width = 0.75.dp,
                color = if (isPinnedInspection) tpColors.blueAccent.copy(alpha = 0.38f) else tpColors.hairline,
                shape = RoundedCornerShape(12.dp)
            )
            .then(
                if (isPinnedInspection) {
                    Modifier.clickable(role = Role.Button, onClick = onClearInspection)
                } else {
                    Modifier
                }
            )
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (candle.label.isNotBlank()) candle.label else (if (isId) "Bar" else "Bar"),
                style = TabularMonoTextStyle.copy(
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isPinnedInspection) tpColors.blueAccent else tpColors.textSecondary
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = PriceFormatter.formatPercent(deltaPct),
                    style = TabularMonoTextStyle.copy(
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = deltaColor
                    ),
                    maxLines = 1
                )
                if (candle.volume > 0L) {
                    Text(
                        text = "Vol ${PriceFormatter.formatVolume(candle.volume)}",
                        style = TabularMonoTextStyle.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            color = tpColors.textMuted
                        ),
                        maxLines = 1
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OhlcMiniCell(label = "O", value = formatPrice(candle.open), modifier = Modifier.weight(1f))
            OhlcMiniCell(label = "H", value = formatPrice(candle.high), labelColor = tpColors.greenText, modifier = Modifier.weight(1f))
            OhlcMiniCell(label = "L", value = formatPrice(candle.low), labelColor = tpColors.redText, modifier = Modifier.weight(1f))
            OhlcMiniCell(label = "C", value = formatPrice(candle.close), valueColor = deltaColor, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun OhlcMiniCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    labelColor: Color? = null,
    valueColor: Color? = null
) {
    val tpColors = TradePulseTheme.colors
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = TabularMonoTextStyle.copy(
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = labelColor ?: tpColors.textMuted
            ),
            maxLines = 1
        )
        Text(
            text = value,
            style = TabularMonoTextStyle.copy(
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = valueColor ?: tpColors.textPrimary
            ),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun RangeBadgePill(
    text: String,
    modifier: Modifier = Modifier
) {
    val tpColors = TradePulseTheme.colors
    val pillBg = if (tpColors.isDark) tpColors.subtleSurface else Color.White.copy(alpha = 0.96f)
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(pillBg)
            .border(0.85.dp, tpColors.cardBorder, CircleShape)
            .padding(horizontal = 8.dp, vertical = 3.5.dp)
    ) {
        Text(
            text = text,
            style = TabularMonoTextStyle.copy(
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = tpColors.textPrimary
            ),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun IndicatorLegendBadgePill(
    text: String,
    dotColor: Color,
    modifier: Modifier = Modifier
) {
    val tpColors = TradePulseTheme.colors
    val pillBg = if (tpColors.isDark) {
        tpColors.subtleSurface
    } else {
        Color.White.copy(alpha = 0.96f)
    }
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(pillBg)
            .border(0.85.dp, dotColor.copy(alpha = if (tpColors.isDark) 0.45f else 0.40f), CircleShape)
            .padding(horizontal = 8.dp, vertical = 3.5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Text(
            text = text,
            style = TabularMonoTextStyle.copy(
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = dotColor
            ),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun EmaLegendPill(
    ema9Color: Color,
    ema20Color: Color
) {
    val tpColors = TradePulseTheme.colors
    val pillBg = if (tpColors.isDark) tpColors.subtleSurface else Color.White.copy(alpha = 0.96f)
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(pillBg)
            .border(0.85.dp, tpColors.cardBorder, CircleShape)
            .padding(horizontal = 8.dp, vertical = 3.5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(ema9Color))
            Text(
                text = "EMA9",
                style = TabularMonoTextStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold, color = ema9Color),
                maxLines = 1
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(ema20Color))
            Text(
                text = "EMA20",
                style = TabularMonoTextStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold, color = ema20Color),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun LiveTickIndicatorPill(
    dotColor: Color,
    modifier: Modifier = Modifier
) {
    val tpColors = TradePulseTheme.colors
    val liveTextColor = when {
        dotColor == com.example.ui.theme.AppleGreen || dotColor == com.example.ui.theme.AppleGreenDarkMode -> tpColors.greenText
        dotColor == com.example.ui.theme.AppleRed || dotColor == com.example.ui.theme.AppleRedDarkMode -> tpColors.redText
        else -> tpColors.blueOnSoft
    }
    val pillBg = if (tpColors.isDark) {
        liveTextColor.copy(alpha = 0.18f)
    } else {
        Color.White.copy(alpha = 0.96f)
    }
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(pillBg)
            .border(0.9.dp, liveTextColor.copy(alpha = 0.45f), CircleShape)
            .padding(horizontal = 8.dp, vertical = 3.5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(liveTextColor)
        )
        Text(
            text = "LIVE",
            style = TabularMonoTextStyle.copy(
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = liveTextColor
            ),
            maxLines = 1,
            softWrap = false
        )
    }
}
