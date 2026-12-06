package com.example.domain

import kotlin.math.sqrt

/**
 * Statistical display-scaling profile produced by [AdaptiveDisplayManager].
 * Encapsulates mean, standard deviation (sigma), and z-scores across Android's
 * system DPI cohort and normalized multi-axis viewport dimensions so font sizes
 * and layout margins scale proportionally without UI overlap.
 */
data class DisplayAdaptiveProfile(
    val cohortMeanDpi: Float,
    val densityStdDev: Float,
    val densityZScore: Float,
    val viewportAxisMean: Float,
    val viewportAxisStdDev: Float,
    val dynamicFontScale: Float,
    val dynamicMarginScale: Float,
    val effectiveCapacityRatio: Float
) {
    /**
     * Scales a base font size (`sp`) using standard-deviation-dampened capacity weighting
     * so labels remain crisp and readable while preventing text clipping or overlap inside
     * constrained pills, gauges, and compact rows.
     */
    fun scaleFontSp(
        baseSp: Float,
        systemFontScale: Float,
        minMult: Float = 0.85f,
        maxMult: Float = 1.15f
    ): Float {
        val safeSystemScale = systemFontScale.coerceAtLeast(1f)
        val capacityRatio = effectiveCapacityRatio.coerceIn(minMult, 1.04f)
        val distortionDampener = (1f - (viewportAxisStdDev * 0.14f)).coerceIn(0.88f, 1.02f)
        val fontBoost = (systemFontScale.coerceIn(0.95f, maxMult) / safeSystemScale)
        val scaled = baseSp * capacityRatio * fontBoost * distortionDampener * dynamicFontScale
        return scaled.coerceIn(baseSp * minMult, baseSp * maxMult)
    }

    /**
     * Scales a base spacing or padding margin (`dp`) based on viewport capacity,
     * density z-score, and multi-axis standard deviation.
     */
    fun scaleMarginDp(
        baseDp: Float,
        minMult: Float = 0.72f,
        maxMult: Float = 1.25f
    ): Float {
        return (baseDp * dynamicMarginScale).coerceIn(baseDp * minMult, baseDp * maxMult)
    }

    companion object {
        val Default: DisplayAdaptiveProfile = AdaptiveDisplayManager().computeProfile(
            screenWidthDp = 392f,
            screenHeightDp = 852f,
            densityDpi = 440,
            fontScale = 1f
        )
    }
}

/**
 * Responsive display scaling manager using population mean (μ), standard deviation (σ),
 * and z-score normalization over system display density and viewport geometry.
 *
 * Prevents UI overlap across Android "Display Size: Small/Default/Large" presets,
 * oversized OS font scales, foldables, and compact narrow viewports.
 */
class AdaptiveDisplayManager(
    private val referenceDensityCohortDpi: FloatArray = floatArrayOf(160f, 240f, 320f, 440f, 480f, 640f),
    private val baselineWidthDp: Float = 392f,
    private val baselineHeightDp: Float = 852f,
    private val baselineDpi: Float = 440f
) {

    fun computeMean(values: FloatArray): Float {
        if (values.isEmpty()) return 0f
        var sum = 0f
        for (v in values) sum += v
        return sum / values.size.toFloat()
    }

    /**
     * Computes population standard deviation:
     * σ = sqrt( (1/N) * Σ (x_i - μ)^2 )
     */
    fun computeStandardDeviation(values: FloatArray): Float {
        if (values.size <= 1) return 0f
        val mean = computeMean(values)
        var sumSq = 0f
        for (v in values) {
            val diff = v - mean
            sumSq += diff * diff
        }
        return sqrt(sumSq / values.size.toFloat())
    }

    fun computeZScore(value: Float, mean: Float, stdDev: Float): Float {
        if (stdDev <= 1e-5f) return 0f
        return (value - mean) / stdDev
    }

    fun computeProfile(
        screenWidthDp: Float,
        screenHeightDp: Float,
        densityDpi: Int,
        fontScale: Float
    ): DisplayAdaptiveProfile {
        val safeWidth = screenWidthDp.coerceIn(240f, 2200f)
        val safeHeight = screenHeightDp.coerceIn(320f, 2400f)
        val safeDpi = densityDpi.coerceIn(120, 800).toFloat()
        val safeFontScale = fontScale.coerceIn(0.80f, 2.20f)

        // 1. Cohort DPI statistical moments (mean, standard deviation σ, z-score)
        val cohortMeanDpi = computeMean(referenceDensityCohortDpi)
        val densityStdDev = computeStandardDeviation(referenceDensityCohortDpi)
        val densityZScore = computeZScore(safeDpi, cohortMeanDpi, densityStdDev)

        // 2. Normalized multi-axis viewport distortion vector across width, height, DPI, fontScale
        val effectiveCapacityDp = safeWidth / safeFontScale.coerceIn(0.85f, 1.85f)
        val effectiveCapacityRatio = (effectiveCapacityDp / baselineWidthDp).coerceIn(0.55f, 2.50f)

        val axisVector = floatArrayOf(
            safeWidth / baselineWidthDp,
            safeHeight / baselineHeightDp,
            safeDpi / baselineDpi,
            safeFontScale
        )
        val axisMean = computeMean(axisVector)
        val axisStdDev = computeStandardDeviation(axisVector)

        // 3. Convert statistical dispersion + density z-score into bounded margin & font factors
        // Positive axisStdDev on cramped/zoomed screens tightens outer margins smoothly so content retains room.
        val zoomPressure = ((baselineWidthDp - effectiveCapacityDp) / baselineWidthDp).coerceIn(-0.45f, 0.45f)
        val densityPressure = (densityZScore * 0.045f).coerceIn(-0.08f, 0.08f)
        val dispersionMarginAdjustment = if (effectiveCapacityDp < baselineWidthDp) {
            -(axisStdDev * 0.28f)
        } else {
            (axisStdDev * 0.08f).coerceAtMost(0.14f)
        }

        val dynamicMarginScale = (1f - (zoomPressure * 0.52f) - densityPressure + dispersionMarginAdjustment)
            .coerceIn(0.72f, 1.25f)

        // When font scale + density deviate strongly from baseline (high axisStdDev), gently normalize badges
        // so single-line headers, price pills, and gauges stay collision-free.
        val dynamicFontScale = (1f - (axisStdDev * 0.06f) - (densityZScore.coerceAtLeast(0f) * 0.015f))
            .coerceIn(0.90f, 1.06f)

        return DisplayAdaptiveProfile(
            cohortMeanDpi = cohortMeanDpi,
            densityStdDev = densityStdDev,
            densityZScore = densityZScore,
            viewportAxisMean = axisMean,
            viewportAxisStdDev = axisStdDev,
            dynamicFontScale = dynamicFontScale,
            dynamicMarginScale = dynamicMarginScale,
            effectiveCapacityRatio = effectiveCapacityRatio
        )
    }
}
