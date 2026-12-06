package com.example.domain

import kotlin.math.hypot

enum class ViewportLayoutTier {
    CONSTRAINED_NARROW,
    COMPACT_HANDHELD,
    STANDARD_HANDHELD,
    EXPANDED_TABLET
}

/**
 * Physical & OS-accessibility-aware viewport metrics computed algorithmically
 * from screen dimensions (dp), physical DPI (inches/centimeters), and font scale.
 */
data class AdaptiveViewportMetrics(
    val screenWidthDp: Float,
    val screenHeightDp: Float,
    val densityDpi: Int,
    val physicalWidthInches: Float,
    val physicalHeightInches: Float,
    val physicalWidthCm: Float,
    val physicalHeightCm: Float,
    val diagonalCm: Float,
    val fontScale: Float,
    val effectiveCapacityDp: Float,
    val aspectRatio: Float,
    val isTallNarrowAspect: Boolean,
    val tier: ViewportLayoutTier,
    val horizontalPaddingDp: Float,
    val cardPaddingDp: Float,
    val sectionSpacingDp: Float,
    val itemSpacingDp: Float,
    val shouldStackHeaderRows: Boolean,
    val useTwoColFactorGrid: Boolean,
    val useTwoColBenchmarkGrid: Boolean,
    val isWideLandscape: Boolean,
    val gaugeDiameterDp: Float,
    val gaugeHeightDp: Float,
    val gaugeStrokeDp: Float,
    val sparklineWidthDp: Float,
    val avatarSizeDp: Float,
    val minTouchTargetDp: Float = 48f,
    val displayProfile: DisplayAdaptiveProfile = DisplayAdaptiveProfile.Default,
    val uiSpec: AdaptiveUiLayoutSpec = AutonomousUiLayoutSolverEngine.getCurrentVerifiedSpec()
) {
    /**
     * Dampens extreme OS font magnification ONLY inside strict fixed-proportion badges/labels
     * using [AdaptiveDisplayManager] standard-deviation dispersion math so text stays legible
     * while preventing overflow inside constrained pills & gauges.
     */
    fun constrainedBadgeSp(baseSp: Float, minMult: Float = 0.85f, maxMult: Float = 1.15f): Float {
        return displayProfile.scaleFontSp(
            baseSp = baseSp,
            systemFontScale = fontScale,
            minMult = minMult,
            maxMult = maxMult
        )
    }

    /**
     * Scales arbitrary padding or spacing margins proportionally via [AdaptiveDisplayManager].
     */
    fun scaledMarginDp(baseDp: Float, minMult: Float = 0.72f, maxMult: Float = 1.25f): Float {
        return displayProfile.scaleMarginDp(baseDp = baseDp, minMult = minMult, maxMult = maxMult)
    }

    companion object {
        val Default: AdaptiveViewportMetrics = AdaptiveLayoutEngine.compute(
            screenWidthDp = 392f,
            screenHeightDp = 852f,
            densityDpi = 440,
            xdpi = 440f,
            ydpi = 440f,
            fontScale = 1f
        )
    }
}

/**
 * Algorithmic layout geometry engine that converts device physical dimensions (inches & cm),
 * display zoom (`screenWidthDp`), and OS font magnification (`fontScale`) into deterministic
 * spacing, column reflows, gauge sizing, and typography constraints via [AdaptiveDisplayManager]
 * standard deviation math so UI elements never overlap.
 */
object AdaptiveLayoutEngine {

    private const val CM_PER_INCH = 2.54f
    val displayManager: AdaptiveDisplayManager = AdaptiveDisplayManager()

    fun compute(
        screenWidthDp: Float,
        screenHeightDp: Float,
        densityDpi: Int,
        xdpi: Float,
        ydpi: Float,
        fontScale: Float,
        registerUiSpec: Boolean = false
    ): AdaptiveViewportMetrics {
        val safeWidthDp = screenWidthDp.coerceIn(240f, 2200f)
        val safeHeightDp = screenHeightDp.coerceIn(320f, 2400f)
        val safeDpi = densityDpi.coerceIn(120, 800)
        val safeFontScale = fontScale.coerceIn(0.80f, 2.20f)

        val effectiveXdpi = if (xdpi in 72f..1200f) xdpi else safeDpi.toFloat()
        val effectiveYdpi = if (ydpi in 72f..1200f) ydpi else safeDpi.toFloat()

        // Convert dp -> physical pixels -> inches -> centimeters
        val densityScale = safeDpi / 160f
        val widthInches = ((safeWidthDp * densityScale) / effectiveXdpi).coerceIn(1.5f, 20f)
        val heightInches = ((safeHeightDp * densityScale) / effectiveYdpi).coerceIn(2.0f, 24f)
        val widthCm = widthInches * CM_PER_INCH
        val heightCm = heightInches * CM_PER_INCH
        val diagonalCm = hypot(widthInches, heightInches) * CM_PER_INCH

        // Statistical standard-deviation adaptive scaling profile from system density & viewport
        val displayProfile = displayManager.computeProfile(
            screenWidthDp = safeWidthDp,
            screenHeightDp = safeHeightDp,
            densityDpi = safeDpi,
            fontScale = safeFontScale
        )

        // Effective horizontal layout capacity after accounting for OS Display Zoom & Font Scale
        val effectiveCapacityDp = safeWidthDp / safeFontScale.coerceIn(0.85f, 1.85f)
        val aspectRatio = safeWidthDp / safeHeightDp
        val isTallNarrowAspect = (safeHeightDp / safeWidthDp) >= 2.05f
        val isWideLandscape = safeWidthDp >= 600f

        val tier = when {
            isWideLandscape -> ViewportLayoutTier.EXPANDED_TABLET
            effectiveCapacityDp < 330f || widthCm < 5.6f -> ViewportLayoutTier.CONSTRAINED_NARROW
            effectiveCapacityDp < 385f -> ViewportLayoutTier.COMPACT_HANDHELD
            else -> ViewportLayoutTier.STANDARD_HANDHELD
        }

        val baseHorizontalPadding = when (tier) {
            ViewportLayoutTier.CONSTRAINED_NARROW -> 12f
            ViewportLayoutTier.COMPACT_HANDHELD -> 14f
            ViewportLayoutTier.STANDARD_HANDHELD -> 16f
            ViewportLayoutTier.EXPANDED_TABLET -> 20f
        }
        val horizontalPaddingDp = if (tier == ViewportLayoutTier.EXPANDED_TABLET) {
            20f
        } else {
            displayProfile.scaleMarginDp(baseHorizontalPadding, minMult = 0.78f, maxMult = 1.05f)
        }

        val cardPaddingDp = when (tier) {
            ViewportLayoutTier.CONSTRAINED_NARROW -> displayProfile.scaleMarginDp(12f, minMult = 0.84f, maxMult = 1.02f)
            ViewportLayoutTier.COMPACT_HANDHELD -> displayProfile.scaleMarginDp(14f, minMult = 0.86f, maxMult = 1.04f)
            ViewportLayoutTier.STANDARD_HANDHELD -> 16f
            ViewportLayoutTier.EXPANDED_TABLET -> 18f
        }

        val sectionSpacingDp = when (tier) {
            ViewportLayoutTier.CONSTRAINED_NARROW -> displayProfile.scaleMarginDp(10f, minMult = 0.84f, maxMult = 1.02f)
            ViewportLayoutTier.COMPACT_HANDHELD -> 11f
            ViewportLayoutTier.STANDARD_HANDHELD -> 12f
            ViewportLayoutTier.EXPANDED_TABLET -> 14f
        }

        val itemSpacingDp = when (tier) {
            ViewportLayoutTier.CONSTRAINED_NARROW -> displayProfile.scaleMarginDp(8f, minMult = 0.85f, maxMult = 1.02f)
            ViewportLayoutTier.COMPACT_HANDHELD -> 10f
            ViewportLayoutTier.STANDARD_HANDHELD -> 12f
            ViewportLayoutTier.EXPANDED_TABLET -> 12f
        }

        val shouldStackHeaderRows = effectiveCapacityDp < 340f || safeFontScale >= 1.22f
        val useTwoColFactorGrid = effectiveCapacityDp < 375f || safeFontScale >= 1.15f
        val useTwoColBenchmarkGrid = effectiveCapacityDp < 365f || safeFontScale >= 1.18f

        // Proportional Fear & Greed semi-circle gauge math tied to real viewport space
        val contentWidthDp = (safeWidthDp - horizontalPaddingDp * 2f - cardPaddingDp * 2f - 28f)
            .coerceIn(170f, 340f)
        val heightBudgetDp = (safeHeightDp * 0.24f).coerceIn(135f, 220f)
        val gaugeDiameterDp = minOf(contentWidthDp, heightBudgetDp * 1.65f).coerceIn(170f, 280f)
        val gaugeHeightDp = (gaugeDiameterDp * 0.56f).coerceIn(106f, 156f)
        val gaugeStrokeDp = (gaugeHeightDp * 0.095f).coerceIn(10f, 15f)

        val sparklineWidthDp = when (tier) {
            ViewportLayoutTier.CONSTRAINED_NARROW -> 54f
            ViewportLayoutTier.COMPACT_HANDHELD -> 64f
            ViewportLayoutTier.STANDARD_HANDHELD -> 74f
            ViewportLayoutTier.EXPANDED_TABLET -> 84f
        }

        val avatarSizeDp = when (tier) {
            ViewportLayoutTier.CONSTRAINED_NARROW -> 38f
            ViewportLayoutTier.COMPACT_HANDHELD -> 42f
            ViewportLayoutTier.STANDARD_HANDHELD -> 44f
            ViewportLayoutTier.EXPANDED_TABLET -> 48f
        }

        val uiSpec = AutonomousUiLayoutSolverEngine.solveAndVerifyUiLayout(
            screenWidthDp = safeWidthDp,
            screenHeightDp = safeHeightDp,
            densityDpi = safeDpi,
            fontScale = safeFontScale,
            displayProfile = displayProfile,
            registerWithGovernor = registerUiSpec
        )

        return AdaptiveViewportMetrics(
            screenWidthDp = safeWidthDp,
            screenHeightDp = safeHeightDp,
            densityDpi = safeDpi,
            physicalWidthInches = widthInches,
            physicalHeightInches = heightInches,
            physicalWidthCm = widthCm,
            physicalHeightCm = heightCm,
            diagonalCm = diagonalCm,
            fontScale = safeFontScale,
            effectiveCapacityDp = effectiveCapacityDp,
            aspectRatio = aspectRatio,
            isTallNarrowAspect = isTallNarrowAspect,
            tier = tier,
            horizontalPaddingDp = horizontalPaddingDp,
            cardPaddingDp = cardPaddingDp,
            sectionSpacingDp = sectionSpacingDp,
            itemSpacingDp = itemSpacingDp,
            shouldStackHeaderRows = shouldStackHeaderRows,
            useTwoColFactorGrid = useTwoColFactorGrid,
            useTwoColBenchmarkGrid = useTwoColBenchmarkGrid,
            isWideLandscape = isWideLandscape,
            gaugeDiameterDp = gaugeDiameterDp,
            gaugeHeightDp = gaugeHeightDp,
            gaugeStrokeDp = gaugeStrokeDp,
            sparklineWidthDp = sparklineWidthDp,
            avatarSizeDp = avatarSizeDp,
            minTouchTargetDp = 48f,
            displayProfile = displayProfile,
            uiSpec = uiSpec
        )
    }
}
