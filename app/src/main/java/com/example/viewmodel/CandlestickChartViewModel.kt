package com.example.viewmodel

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import com.example.domain.Candle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Canvas-ready candlestick bar produced by [CandlestickChartViewModel].
 *
 * All Y-coordinates are normalized to `[0f..1f]` in Canvas space (`0f` = top / padded max price,
 * `1f` = bottom / padded min price) so the Composable Canvas only multiplies by its `DrawScope.size`.
 */
@Immutable
data class TransformedCandle(
    val index: Int,
    val timestampMillis: Long,
    val label: String,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Long,
    val isBullish: Boolean,
    val highYFraction: Float,
    val lowYFraction: Float,
    val bodyTopYFraction: Float,
    val bodyBottomYFraction: Float
)

@Immutable
data class PriceAxisTick(
    val price: Double,
    val yFraction: Float
)

@Immutable
data class TimeAxisTick(
    val candleIndex: Int,
    val xFraction: Float,
    val label: String
)

@Immutable
data class CandlestickChartData(
    val symbol: String,
    val timeframeLabel: String,
    val candles: List<TransformedCandle>,
    val totalRawBars: Int,
    val activeWindowBars: Int,
    val minPrice: Double,
    val maxPrice: Double,
    val paddedMinPrice: Double,
    val paddedMaxPrice: Double,
    val periodChangePercent: Double,
    val priceTicks: List<PriceAxisTick>,
    val timeTicks: List<TimeAxisTick>,
    val selectedIndex: Int? = null
) {
    val selectedCandle: TransformedCandle?
        get() = selectedIndex?.let { candles.getOrNull(it) }

    val activeDisplayCandle: TransformedCandle?
        get() = selectedCandle ?: candles.lastOrNull()
}

sealed interface CandlestickChartUiState {
    data object Loading : CandlestickChartUiState
    data object Empty : CandlestickChartUiState
    data class Ready(val chartData: CandlestickChartData) : CandlestickChartUiState
    data class Error(val message: String) : CandlestickChartUiState
}

/**
 * Pure, deterministic transformation pipeline that converts raw historical [Candle] data
 * into sanitized, sorted, normalized [CandlestickChartData] ready for Jetpack Compose `Canvas`.
 */
object CandlestickDataTransformer {

    const val DEFAULT_PRICE_TICK_COUNT = 5
    const val DEFAULT_TIME_TICK_COUNT = 4
    private const val VERTICAL_PADDING_FRACTION = 0.08

    fun sanitizeAndSort(rawCandles: List<Candle>): List<Candle> {
        if (rawCandles.isEmpty()) return emptyList()

        val cleaned = rawCandles.mapNotNull { candle ->
            if (!candle.close.isFinite() || candle.close <= 0.0) return@mapNotNull null
            val safeOpen = if (candle.open.isFinite() && candle.open > 0.0) candle.open else candle.close
            val rawHigh = if (candle.high.isFinite() && candle.high > 0.0) candle.high else max(safeOpen, candle.close)
            val rawLow = if (candle.low.isFinite() && candle.low > 0.0) candle.low else min(safeOpen, candle.close)
            val safeHigh = max(rawHigh, max(safeOpen, candle.close))
            val safeLow = min(rawLow, min(safeOpen, candle.close)).coerceAtLeast(1e-8)
            candle.copy(
                open = safeOpen,
                high = safeHigh,
                low = safeLow,
                close = candle.close,
                volume = candle.volume.coerceAtLeast(0L)
            )
        }

        if (cleaned.size <= 1) return cleaned
        val alreadySorted = cleaned.zipWithNext().all { (a, b) -> a.timestampMillis <= b.timestampMillis }
        return if (alreadySorted) cleaned else cleaned.sortedBy { it.timestampMillis }
    }

    fun transform(
        rawCandles: List<Candle>,
        symbol: String = "",
        timeframeLabel: String = "",
        maxVisibleBars: Int = CandlestickChartViewModel.WINDOW_ALL,
        selectedIndex: Int? = null,
        priceTickCount: Int = DEFAULT_PRICE_TICK_COUNT,
        timeTickCount: Int = DEFAULT_TIME_TICK_COUNT
    ): CandlestickChartData? {
        val sanitized = sanitizeAndSort(rawCandles)
        if (sanitized.isEmpty()) return null

        val visibleSlice = if (maxVisibleBars > 0 && sanitized.size > maxVisibleBars) {
            sanitized.takeLast(maxVisibleBars)
        } else {
            sanitized
        }

        val minPrice = visibleSlice.minOf { it.low }
        val maxPrice = visibleSlice.maxOf { it.high }
        val rawRange = (maxPrice - minPrice).takeIf { it.isFinite() && it > 0.0 }
        val padding = if (rawRange != null) {
            rawRange * VERTICAL_PADDING_FRACTION
        } else {
            max(abs(maxPrice) * 0.015, 1e-4)
        }

        val paddedMin = (minPrice - padding).coerceAtLeast(0.0)
        val paddedMax = maxPrice + padding
        val paddedSpan = (paddedMax - paddedMin).coerceAtLeast(1e-8)

        fun priceToYFraction(price: Double): Float {
            val normalized = ((paddedMax - price) / paddedSpan).toFloat()
            return if (normalized.isFinite()) normalized.coerceIn(0f, 1f) else 0.5f
        }

        val dateFormatter = SimpleDateFormat("MMM d", Locale.US)
        val intradayFormatter = SimpleDateFormat("HH:mm", Locale.US)
        val isIntradaySeries = visibleSlice.size >= 2 &&
            (visibleSlice.last().timestampMillis - visibleSlice.first().timestampMillis) in 1L..(3L * 86_400_000L)

        val transformedCandles = visibleSlice.mapIndexed { index, candle ->
            val resolvedLabel = candle.label.trim().ifBlank {
                if (candle.timestampMillis > 0L) {
                    val fmt = if (isIntradaySeries) intradayFormatter else dateFormatter
                    fmt.format(Date(candle.timestampMillis))
                } else {
                    "#${index + 1}"
                }
            }
            val openY = priceToYFraction(candle.open)
            val closeY = priceToYFraction(candle.close)
            TransformedCandle(
                index = index,
                timestampMillis = candle.timestampMillis,
                label = resolvedLabel,
                open = candle.open,
                high = candle.high,
                low = candle.low,
                close = candle.close,
                volume = candle.volume,
                isBullish = candle.close >= candle.open,
                highYFraction = priceToYFraction(candle.high),
                lowYFraction = priceToYFraction(candle.low),
                bodyTopYFraction = min(openY, closeY),
                bodyBottomYFraction = max(openY, closeY)
            )
        }

        val safePriceTicks = priceTickCount.coerceIn(2, 8)
        val priceTicks = List(safePriceTicks) { idx ->
            val fraction = idx.toFloat() / (safePriceTicks - 1).toFloat()
            val price = paddedMax - fraction * paddedSpan
            PriceAxisTick(price = price, yFraction = fraction)
        }

        val timeTicks = buildTimeTicks(transformedCandles, timeTickCount.coerceIn(2, 6))

        val firstOpen = transformedCandles.first().open
        val lastClose = transformedCandles.last().close
        val periodChangePct = if (firstOpen > 0.0 && lastClose.isFinite()) {
            ((lastClose - firstOpen) / firstOpen) * 100.0
        } else {
            0.0
        }

        val safeSelection = selectedIndex?.takeIf { it in transformedCandles.indices }

        return CandlestickChartData(
            symbol = symbol,
            timeframeLabel = timeframeLabel,
            candles = transformedCandles,
            totalRawBars = sanitized.size,
            activeWindowBars = maxVisibleBars,
            minPrice = minPrice,
            maxPrice = maxPrice,
            paddedMinPrice = paddedMin,
            paddedMaxPrice = paddedMax,
            periodChangePercent = periodChangePct,
            priceTicks = priceTicks,
            timeTicks = timeTicks,
            selectedIndex = safeSelection
        )
    }

    private fun buildTimeTicks(
        candles: List<TransformedCandle>,
        maxTicks: Int
    ): List<TimeAxisTick> {
        if (candles.isEmpty()) return emptyList()
        if (candles.size == 1) {
            return listOf(TimeAxisTick(candleIndex = 0, xFraction = 0.5f, label = candles[0].label))
        }
        val tickCount = min(maxTicks, candles.size)
        val lastIdx = candles.lastIndex
        val seenIndices = LinkedHashSet<Int>(tickCount)
        for (i in 0 until tickCount) {
            val idx = ((i.toFloat() / (tickCount - 1).toFloat()) * lastIdx).roundToInt()
                .coerceIn(0, lastIdx)
            seenIndices.add(idx)
        }
        val countFloat = candles.size.toFloat()
        return seenIndices.map { idx ->
            TimeAxisTick(
                candleIndex = idx,
                xFraction = (idx + 0.5f) / countFloat,
                label = candles[idx].label
            )
        }
    }
}

/**
 * ViewModel responsible for transforming raw historical OHLC price data into normalized
 * [CandlestickChartUiState] consumed by [com.example.ui.components.BasicCandlestickChart].
 */
class CandlestickChartViewModel : ViewModel() {

    private val _uiState = MutableStateFlow<CandlestickChartUiState>(CandlestickChartUiState.Empty)
    val uiState: StateFlow<CandlestickChartUiState> = _uiState.asStateFlow()

    private var cachedRawCandles: List<Candle> = emptyList()
    private var cachedSymbol: String = ""
    private var cachedTimeframeLabel: String = ""
    private var activeWindowBars: Int = DEFAULT_VISIBLE_BARS
    private var lastInputSignature: Int = 0

    fun setLoading() {
        _uiState.value = CandlestickChartUiState.Loading
    }

    fun setError(message: String) {
        _uiState.value = CandlestickChartUiState.Error(message)
    }

    /**
     * Submits raw historical price bars for transformation into Canvas-ready chart geometry.
     */
    fun submitHistoricalPrices(
        candles: List<Candle>,
        symbol: String = "",
        timeframeLabel: String = "",
        maxVisibleBars: Int = activeWindowBars
    ) {
        val contextChanged = symbol != cachedSymbol || timeframeLabel != cachedTimeframeLabel
        val signature = computeInputSignature(candles, symbol, timeframeLabel, maxVisibleBars)
        if (!contextChanged && signature == lastInputSignature && _uiState.value is CandlestickChartUiState.Ready) {
            return
        }

        cachedRawCandles = candles
        cachedSymbol = symbol
        cachedTimeframeLabel = timeframeLabel
        activeWindowBars = maxVisibleBars
        lastInputSignature = signature

        val preservedSelection = if (contextChanged) {
            null
        } else {
            (_uiState.value as? CandlestickChartUiState.Ready)?.chartData?.selectedIndex
        }

        recomputeState(selectedIndex = preservedSelection)
    }

    /**
     * Changes the number of trailing historical bars rendered (e.g. 30, 60, or [WINDOW_ALL]).
     */
    fun setVisibleWindow(maxVisibleBars: Int) {
        if (activeWindowBars == maxVisibleBars && _uiState.value is CandlestickChartUiState.Ready) return
        activeWindowBars = maxVisibleBars
        lastInputSignature = computeInputSignature(
            cachedRawCandles,
            cachedSymbol,
            cachedTimeframeLabel,
            activeWindowBars
        )
        recomputeState(selectedIndex = null)
    }

    /**
     * Selects a candle index for OHLC inspection, or clears selection when null / out of bounds.
     */
    fun selectCandle(index: Int?) {
        _uiState.update { current ->
            if (current !is CandlestickChartUiState.Ready) return@update current
            val validIndex = index?.takeIf { it in current.chartData.candles.indices }
            if (current.chartData.selectedIndex == validIndex) {
                current
            } else {
                current.copy(chartData = current.chartData.copy(selectedIndex = validIndex))
            }
        }
    }

    fun clearSelection() {
        selectCandle(null)
    }

    private fun recomputeState(selectedIndex: Int?) {
        val transformed = CandlestickDataTransformer.transform(
            rawCandles = cachedRawCandles,
            symbol = cachedSymbol,
            timeframeLabel = cachedTimeframeLabel,
            maxVisibleBars = activeWindowBars,
            selectedIndex = selectedIndex
        )
        _uiState.value = if (transformed == null) {
            CandlestickChartUiState.Empty
        } else {
            CandlestickChartUiState.Ready(transformed)
        }
    }

    private fun computeInputSignature(
        candles: List<Candle>,
        symbol: String,
        timeframeLabel: String,
        maxVisibleBars: Int
    ): Int {
        val first = candles.firstOrNull()
        val last = candles.lastOrNull()
        var hash = 17
        hash = 31 * hash + symbol.hashCode()
        hash = 31 * hash + timeframeLabel.hashCode()
        hash = 31 * hash + maxVisibleBars
        hash = 31 * hash + candles.size
        hash = 31 * hash + (first?.timestampMillis?.hashCode() ?: 0)
        hash = 31 * hash + (first?.close?.hashCode() ?: 0)
        hash = 31 * hash + (last?.timestampMillis?.hashCode() ?: 0)
        hash = 31 * hash + (last?.close?.hashCode() ?: 0)
        hash = 31 * hash + (last?.high?.hashCode() ?: 0)
        hash = 31 * hash + (last?.low?.hashCode() ?: 0)
        return hash
    }

    companion object {
        const val WINDOW_COMPACT = 30
        const val WINDOW_STANDARD = 60
        const val WINDOW_ALL = 0
        const val DEFAULT_VISIBLE_BARS = WINDOW_STANDARD
    }
}
