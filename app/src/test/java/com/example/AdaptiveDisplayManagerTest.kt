package com.example

import com.example.domain.AdaptiveDisplayManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

class AdaptiveDisplayManagerTest {

    @Test
    fun `computes exact population standard deviation over density cohort`() {
        val manager = AdaptiveDisplayManager(
            referenceDensityCohortDpi = floatArrayOf(160f, 320f, 480f, 640f)
        )
        val cohort = floatArrayOf(160f, 320f, 480f, 640f)
        val mean = manager.computeMean(cohort)
        assertEquals(400f, mean, 0.001f)

        // Deviations from 400: -240, -80, +80, +240 -> sq sum = 128000 -> variance = 32000
        val expectedStdDev = sqrt(32_000f)
        assertEquals(expectedStdDev, manager.computeStandardDeviation(cohort), 0.01f)
    }

    @Test
    fun `zero variance cohort yields zero standard deviation and zero z-score`() {
        val manager = AdaptiveDisplayManager()
        val constantValues = floatArrayOf(440f, 440f, 440f)
        assertEquals(0f, manager.computeStandardDeviation(constantValues), 0.0001f)
        assertEquals(0f, manager.computeZScore(480f, 440f, 0f), 0.0001f)
    }

    @Test
    fun `high dpi zoomed viewport shrinks layout margins while bounding extreme font inflation`() {
        val manager = AdaptiveDisplayManager()
        val standardProfile = manager.computeProfile(
            screenWidthDp = 392f,
            screenHeightDp = 852f,
            densityDpi = 440,
            fontScale = 1.0f
        )
        val zoomedLargeProfile = manager.computeProfile(
            screenWidthDp = 320f,
            screenHeightDp = 680f,
            densityDpi = 560,
            fontScale = 1.45f
        )

        assertTrue(zoomedLargeProfile.densityZScore > standardProfile.densityZScore)
        assertTrue(zoomedLargeProfile.viewportAxisStdDev > standardProfile.viewportAxisStdDev)
        assertTrue(zoomedLargeProfile.dynamicMarginScale < standardProfile.dynamicMarginScale)
        assertTrue(
            zoomedLargeProfile.scaleMarginDp(16f) < standardProfile.scaleMarginDp(16f)
        )
        val scaledFont = zoomedLargeProfile.scaleFontSp(14f, systemFontScale = 1.45f)
        assertTrue(scaledFont in 11.9f..16.1f)
    }

    @Test
    fun `tablet viewport scales margins upward safely without clipping`() {
        val manager = AdaptiveDisplayManager()
        val tabletProfile = manager.computeProfile(
            screenWidthDp = 840f,
            screenHeightDp = 600f,
            densityDpi = 320,
            fontScale = 1.0f
        )

        assertTrue(tabletProfile.scaleMarginDp(16f) >= 16f)
        assertTrue(tabletProfile.scaleMarginDp(16f) <= 20f)
    }
}
