package com.example.ui.components

import androidx.compose.runtime.Immutable
import com.example.domain.Candle
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Direction of the latest real-time market tick relative to the previous price.
 */
enum class RealtimeTickDirection {
    UP,
    DOWN,
    FLAT
}

/**
 * Immutable real-time market data tick consumed directly by Jetpack Compose Graphics
 * candlestick charts without forcing full historical series re-allocation on every tick.
 */
@Immutable
data class RealtimeMarketTick(
    val symbol: String = "",
    val price: Double,
    val volumeDelta: Long = 0L,
    val timestampMillis: Long = System.currentTimeMillis(),
    val bid: Double? = null,
    val ask: Double? = null
)

/**
 * Result of folding a validated [RealtimeMarketTick] into the active forming candle.
 */
@Immutable
data class FormingCandleUpdate(
    val candle: Candle,
    val direction: RealtimeTickDirection,
    val tickDelta: Double,
    val tickDeltaPct: Double,
    val isNewBar: Boolean
)

/**
 * Allocation-light, crash-proof real-time tick aggregator for Jetpack Compose candlestick charts.
 *
 * Guarantees:
 * - Rejects NaN, Infinite, zero, or negative tick prices so Compose Canvas scaling never crashes.
 * - Updates the rightmost forming candle in O(1) time (expanding high/low wicks & accumulating volume).
 * - Optionally rolls over into a new bar when [bucketDurationMs] > 0 and caps series length to
 *   [maxBars] so streaming ticks never cause unbounded memory growth or UI lag.
 * - Computes incremental O(1) EMA updates for the forming candle without rescanning history.
 */
object RealTimeCandlestickTickEngine {

    fun isValidTick(tick: RealtimeMarketTick?): Boolean {
        if (tick == null) return false
        return tick.price.isFinite() && tick.price > 0.0
    }

    fun computeDirection(previousPrice: Double, newPrice: Double): RealtimeTickDirection {
        if (!previousPrice.isFinite() || !newPrice.isFinite()) return RealtimeTickDirection.FLAT
        val eps = max(abs(previousPrice) * 1e-7, 1e-9)
        return when {
            newPrice > previousPrice + eps -> RealtimeTickDirection.UP
            newPrice < previousPrice - eps -> RealtimeTickDirection.DOWN
            else -> RealtimeTickDirection.FLAT
        }
    }

    /**
     * Folds a live [tick] into [baseCandle] without mutating or reallocating historical bars.
     */
    fun applyTickToFormingCandle(
        baseCandle: Candle,
        tick: RealtimeMarketTick
    ): FormingCandleUpdate {
        if (!isValidTick(tick)) {
            return FormingCandleUpdate(
                candle = baseCandle,
                direction = RealtimeTickDirection.FLAT,
                tickDelta = 0.0,
                tickDeltaPct = 0.0,
                isNewBar = false
            )
        }
        val prevClose = baseCandle.close.takeIf { it.isFinite() && it > 0.0 } ?: tick.price
        val safeOpen = baseCandle.open.takeIf { it.isFinite() && it > 0.0 } ?: prevClose
        val safeHigh = max(
            baseCandle.high.takeIf { it.isFinite() && it > 0.0 } ?: max(safeOpen, prevClose),
            max(safeOpen, tick.price)
        )
        val safeLow = min(
            baseCandle.low.takeIf { it.isFinite() && it > 0.0 } ?: min(safeOpen, prevClose),
            min(safeOpen, tick.price)
        ).coerceAtLeast(1e-8)
        val safeVol = (baseCandle.volume.coerceAtLeast(0L) + tick.volumeDelta.coerceAtLeast(0L))
            .coerceAtLeast(0L)

        val dir = computeDirection(prevClose, tick.price)
        val delta = tick.price - prevClose
        val deltaPct = if (prevClose > 0.0) (delta / prevClose) * 100.0 else 0.0

        val updated = baseCandle.copy(
            open = safeOpen,
            high = safeHigh,
            low = safeLow,
            close = tick.price,
            volume = safeVol,
            timestampMillis = max(baseCandle.timestampMillis, tick.timestampMillis)
        )
        return FormingCandleUpdate(
            candle = updated,
            direction = dir,
            tickDelta = delta,
            tickDeltaPct = deltaPct,
            isNewBar = false
        )
    }

    /**
     * Applies a real-time [tick] onto a historical candle list:
     * - If [candles] is empty, bootstraps a clean single live candle.
     * - If [bucketDurationMs] > 0 and [tick.timestampMillis] crossed the next bar bucket,
     *   appends a brand-new forming candle and trims the oldest bar if exceeding [maxBars].
     * - Otherwise updates only the rightmost forming bar in-place on a shallow list copy.
     */
    fun applyTickToSeries(
        candles: List<Candle>,
        tick: RealtimeMarketTick,
        bucketDurationMs: Long = 0L,
        maxBars: Int = 360,
        newBarLabel: String = "Live"
    ): List<Candle> {
        if (!isValidTick(tick)) return candles
        val cap = maxBars.coerceAtLeast(8)
        if (candles.isEmpty()) {
            return listOf(
                Candle(
                    timestampMillis = tick.timestampMillis,
                    label = newBarLabel,
                    open = tick.price,
                    high = tick.price,
                    low = tick.price,
                    close = tick.price,
                    volume = tick.volumeDelta.coerceAtLeast(0L)
                )
            )
        }

        val last = candles.last()
        val shouldRolloverBar = bucketDurationMs > 0L &&
            last.timestampMillis > 0L &&
            tick.timestampMillis >= last.timestampMillis + bucketDurationMs

        if (shouldRolloverBar) {
            val openPrice = last.close.takeIf { it.isFinite() && it > 0.0 } ?: tick.price
            val rolled = Candle(
                timestampMillis = tick.timestampMillis,
                label = newBarLabel,
                open = openPrice,
                high = max(openPrice, tick.price),
                low = min(openPrice, tick.price).coerceAtLeast(1e-8),
                close = tick.price,
                volume = tick.volumeDelta.coerceAtLeast(0L)
            )
            val startIdx = if (candles.size >= cap) candles.size - cap + 1 else 0
            val out = ArrayList<Candle>(candles.size - startIdx + 1)
            for (i in startIdx until candles.size) {
                out.add(candles[i])
            }
            out.add(rolled)
            return out
        }

        val folded = applyTickToFormingCandle(last, tick).candle
        if (folded == last) return candles
        val out = ArrayList<Candle>(candles.size)
        for (i in 0 until candles.lastIndex) {
            out.add(candles[i])
        }
        out.add(folded)
        return out
    }

    /**
     * O(1) incremental EMA computation for the live rightmost candle so high-frequency ticks
     * never need to recompute the full historical EMA array.
     */
    fun computeIncrementalLastEma(
        emaSeries: DoubleArray,
        liveClose: Double,
        period: Int
    ): Double {
        if (!liveClose.isFinite() || liveClose <= 0.0) {
            return emaSeries.lastOrNull() ?: 0.0
        }
        if (emaSeries.size < 2) return liveClose
        val prevEma = emaSeries[emaSeries.lastIndex - 1]
        if (!prevEma.isFinite() || prevEma <= 0.0) return liveClose
        val safePeriod = period.coerceAtLeast(1)
        val k = 2.0 / (safePeriod + 1.0)
        return liveClose * k + prevEma * (1.0 - k)
    }
}
