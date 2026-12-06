package com.example.ui.components

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.domain.Candle
import com.example.domain.candlestick.ProjectedGhostCandle
import com.example.ui.theme.ConcentricTokens
import kotlin.math.max
import kotlin.math.min

/**
 * Shared Apple HIG layout & aspect-ratio tokens that synchronize
 * [NativeTechnicalGaugeCard] and [CandlestickForecastCard] inside
 * the Technical compartment so both cards share identical spacing,
 * proportions, and bounded projection geometry across phones and tablets.
 */
object TechnicalCardLayoutTokens {
    val CardOuterPadding: Dp = 16.dp
    val CardSectionGap: Dp = 10.dp

    val HeaderIconSize: Dp = 40.dp
    val HeaderIconInnerSize: Dp = 21.dp
    val HeaderIconGap: Dp = 12.dp

    val HeroTileCornerRadius: Dp = ConcentricTokens.TileRadius
    val HeroTilePaddingH: Dp = 14.dp
    val HeroTilePaddingV: Dp = 12.dp
    val HeroInnerGap: Dp = 10.dp

    val BottomStripGap: Dp = 8.dp
    val BottomTileCornerRadius: Dp = ConcentricTokens.WellRadius
    val BottomTileMinHeight: Dp = 54.dp

    val FooterRowMinHeight: Dp = 36.dp
    val FooterCornerRadius: Dp = 12.dp

    /** Harmonized 1:1 dial size for [NativeTechnicalGaugeCard]. */
    val GaugeDialSize: Dp = 96.dp

    /**
     * Bounded responsive aspect ratio (width : height) for the candlestick projection canvas.
     * Prevents overly tall vertical projection stretching on narrow phones and prevents flat
     * squishing on tablets/foldables.
     */
    const val CandlestickCanvasAspectRatio: Float = 2.35f
    val CandlestickCanvasMinHeight: Dp = 124.dp
    val CandlestickCanvasMaxHeight: Dp = 152.dp

    /**
     * Fixed horizontal proportion inside the candlestick canvas:
     * 62% historical + LIVE bars, 38% future projection zone (max 3 ghost candles).
     * Eliminates horizontal elongation when the forecast engine emits extra ghost steps.
     */
    const val MaxVisibleGhostCandles: Int = 3
    const val HistoryZoneWidthFraction: Float = 0.62f
    const val ProjectionZoneWidthFraction: Float = 0.38f

    /**
     * Maximum extra Y-axis expansion allowed for the confidence cone beyond actual candle
     * + ghost OHLC extremes so wide volatility cones never squash candle bodies vertically.
     */
    const val MaxConeRangeExpansionRatio: Double = 0.30

    /** Adaptive side-by-side layout breakpoint (tablets & unfolded foldables). */
    val ExpandedSideBySideThreshold: Dp = 680.dp

    data class ChartHorizontalSplit(
        val historyWidthPx: Float,
        val projectionWidthPx: Float,
        val separatorX: Float,
        val historySlotWidthPx: Float,
        val projectionSlotWidthPx: Float,
        val candleBodyWidthPx: Float
    )

    data class BalancedPriceBounds(
        val minPrice: Double,
        val maxPrice: Double,
        val range: Double
    )

    /**
     * Splits the available [plotWidthPx] into a balanced 62% history / 38% projection ratio
     * with matched candle body widths so neither side looks cramped or elongated.
     */
    fun computeChartHorizontalSplit(
        plotWidthPx: Float,
        historyCount: Int,
        ghostCount: Int,
        minBodyWidthPx: Float,
        maxBodyWidthPx: Float
    ): ChartHorizontalSplit {
        val safePlot = plotWidthPx.coerceAtLeast(1f)
        val safeHistCount = historyCount.coerceAtLeast(1)
        val safeGhostCount = ghostCount.coerceIn(1, MaxVisibleGhostCandles)

        val histW = safePlot * HistoryZoneWidthFraction
        val projW = safePlot - histW
        val histSlotW = histW / safeHistCount.toFloat()
        val projSlotW = projW / safeGhostCount.toFloat()
        val safeMinBody = minBodyWidthPx.coerceAtLeast(1f)
        val safeMaxBody = maxBodyWidthPx.coerceAtLeast(safeMinBody)
        val bodyW = (min(histSlotW, projSlotW) * 0.48f).coerceIn(safeMinBody, safeMaxBody)

        return ChartHorizontalSplit(
            historyWidthPx = histW,
            projectionWidthPx = projW,
            separatorX = histW,
            historySlotWidthPx = histSlotW,
            projectionSlotWidthPx = projSlotW,
            candleBodyWidthPx = bodyW
        )
    }

    /**
     * Computes Y-axis bounds anchored to actual historical + projected OHLC candles,
     * capping confidence-cone vertical stretch to [MaxConeRangeExpansionRatio] so the
     * projection area stays crisp, readable, and visually proportional.
     */
    fun computeBalancedChartBounds(
        recentCandles: List<Candle>,
        visibleGhosts: List<ProjectedGhostCandle>,
        fallbackLow: Double,
        fallbackHigh: Double,
        isPerSecondMode: Boolean
    ): BalancedPriceBounds? {
        if (recentCandles.isEmpty()) return null
        val lastClose = recentCandles.last().close
        if (!lastClose.isFinite() || lastClose <= 0.0) return null

        var coreMin = Double.POSITIVE_INFINITY
        var coreMax = Double.NEGATIVE_INFINITY
        for (c in recentCandles) {
            if (c.low.isFinite() && c.low < coreMin) coreMin = c.low
            if (c.high.isFinite() && c.high > coreMax) coreMax = c.high
        }

        if (visibleGhosts.isNotEmpty()) {
            for (g in visibleGhosts) {
                if (g.low.isFinite() && g.low < coreMin) coreMin = g.low
                if (g.high.isFinite() && g.high > coreMax) coreMax = g.high
            }
        } else {
            if (fallbackLow.isFinite()) coreMin = min(coreMin, fallbackLow)
            if (fallbackHigh.isFinite()) coreMax = max(coreMax, fallbackHigh)
        }

        if (!coreMin.isFinite() || !coreMax.isFinite()) return null

        val minFloorSpan = lastClose * if (isPerSecondMode) 0.0005 else 0.004
        val coreSpan = max(coreMax - coreMin, minFloorSpan).coerceAtLeast(1e-6)

        // Allow confidence cone to expand bounds only within a disciplined cap
        val maxConeExtra = coreSpan * MaxConeRangeExpansionRatio
        var finalMin = coreMin
        var finalMax = coreMax
        for (g in visibleGhosts) {
            if (g.lowerBound.isFinite() && g.lowerBound < finalMin) {
                finalMin = max(g.lowerBound, coreMin - maxConeExtra)
            }
            if (g.upperBound.isFinite() && g.upperBound > finalMax) {
                finalMax = min(g.upperBound, coreMax + maxConeExtra)
            }
        }

        // Gentle 8% vertical breathing room top & bottom
        val rawSpan = max(finalMax - finalMin, minFloorSpan).coerceAtLeast(1e-6)
        val pad = rawSpan * 0.08
        val paddedMin = (finalMin - pad).coerceAtLeast(1e-6)
        val paddedMax = finalMax + pad
        val paddedRange = (paddedMax - paddedMin).coerceAtLeast(1e-6)

        return BalancedPriceBounds(
            minPrice = paddedMin,
            maxPrice = paddedMax,
            range = paddedRange
        )
    }
}
