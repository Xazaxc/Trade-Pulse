package com.example

import com.example.domain.AdaptiveLayoutEngine
import com.example.domain.ViewportLayoutTier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdaptiveLayoutEngineTest {

    @Test
    fun `converts phone screen dimensions to physical inches and centimeters accurately`() {
        // 392dp x 852dp at 440dpi (~ 6.7cm wide, ~ 14.5cm tall phone)
        val metrics = AdaptiveLayoutEngine.compute(
            screenWidthDp = 392f,
            screenHeightDp = 852f,
            densityDpi = 440,
            xdpi = 440f,
            ydpi = 440f,
            fontScale = 1f
        )

        val expectedWidthInches = (392f * (440f / 160f)) / 440f // = 2.45 inches
        assertEquals(expectedWidthInches, metrics.physicalWidthInches, 0.01f)
        assertEquals(expectedWidthInches * 2.54f, metrics.physicalWidthCm, 0.02f)
        assertEquals(ViewportLayoutTier.STANDARD_HANDHELD, metrics.tier)
        assertFalse(metrics.shouldStackHeaderRows)
        assertFalse(metrics.useTwoColFactorGrid)
        assertTrue(metrics.minTouchTargetDp >= 48f)
    }

    @Test
    fun `enlarged display zoom and font scale activates constrained reflow flags`() {
        // User enables Display Size Large (effective 320dp) + Font Scale 1.3x -> effectiveCapacity ~246dp
        val metrics = AdaptiveLayoutEngine.compute(
            screenWidthDp = 320f,
            screenHeightDp = 690f,
            densityDpi = 520,
            xdpi = 420f,
            ydpi = 420f,
            fontScale = 1.3f
        )

        assertEquals(ViewportLayoutTier.CONSTRAINED_NARROW, metrics.tier)
        assertTrue(metrics.shouldStackHeaderRows)
        assertTrue(metrics.useTwoColFactorGrid)
        assertTrue(metrics.useTwoColBenchmarkGrid)
        assertTrue(metrics.horizontalPaddingDp <= 12f)
        assertTrue(metrics.sparklineWidthDp <= 56f)
        assertTrue(metrics.gaugeHeightDp >= 106f)
    }

    @Test
    fun `wide landscape or tablet device resolves expanded tier`() {
        val metrics = AdaptiveLayoutEngine.compute(
            screenWidthDp = 840f,
            screenHeightDp = 600f,
            densityDpi = 320,
            xdpi = 300f,
            ydpi = 300f,
            fontScale = 1f
        )

        assertEquals(ViewportLayoutTier.EXPANDED_TABLET, metrics.tier)
        assertTrue(metrics.isWideLandscape)
        assertFalse(metrics.shouldStackHeaderRows)
        assertFalse(metrics.useTwoColFactorGrid)
        assertEquals(20f, metrics.horizontalPaddingDp, 0.01f)
    }

    @Test
    fun `constrainedBadgeSp bounds extreme font scaling while staying legible`() {
        val largeFont = AdaptiveLayoutEngine.compute(
            screenWidthDp = 340f,
            screenHeightDp = 740f,
            densityDpi = 480,
            xdpi = 440f,
            ydpi = 440f,
            fontScale = 1.6f
        )

        val scaled = largeFont.constrainedBadgeSp(14f)
        assertTrue(scaled in 11.9f..16.1f)
    }
}
