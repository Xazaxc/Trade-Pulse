package com.example

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.ui.components.AppleButton
import com.example.ui.components.AppleButtonSize
import com.example.ui.components.AppleButtonStyle
import com.example.ui.components.AppleNavigationBar
import com.example.ui.components.AppleNavigationBarMode
import com.example.ui.components.AppleSymbol
import com.example.ui.components.AppleSymbolName
import com.example.ui.components.AppleSymbolRenderingMode
import com.example.ui.components.liquidGlassOpticalParams
import com.example.ui.theme.DarkAppleSemanticPalette
import com.example.ui.theme.DefaultAppleSpacing
import com.example.ui.theme.DefaultAppleTypography
import com.example.ui.theme.LightAppleSemanticPalette
import com.example.ui.theme.LiquidGlassMode
import com.example.ui.theme.TradePulseTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class AppleHigDesignSystemTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun appleTypography_matchesOfficialDynamicTypeScale() {
        val t = DefaultAppleTypography
        assertEquals(34.sp, t.largeTitle.fontSize)
        assertEquals(41.sp, t.largeTitle.lineHeight)
        assertEquals(28.sp, t.title1.fontSize)
        assertEquals(22.sp, t.title2.fontSize)
        assertEquals(20.sp, t.title3.fontSize)
        assertEquals(17.sp, t.headline.fontSize)
        assertEquals(17.sp, t.body.fontSize)
        assertEquals(16.sp, t.callout.fontSize)
        assertEquals(15.sp, t.subheadline.fontSize)
        assertEquals(13.sp, t.footnote.fontSize)
        assertEquals(12.sp, t.caption1.fontSize)
        assertEquals(11.sp, t.caption2.fontSize)
    }

    @Test
    fun appleSemanticPaletteAndSpacing_meetPlatformStandards() {
        // Light & Dark system blue / green / red match restored classic Apple HIG TradePulse tokens
        assertEquals(0xFF007AFF.toInt(), LightAppleSemanticPalette.systemBlue.toArgb())
        assertEquals(0xFF0A84FF.toInt(), DarkAppleSemanticPalette.systemBlue.toArgb())
        assertEquals(0xFF34C759.toInt(), LightAppleSemanticPalette.systemGreen.toArgb())
        assertEquals(0xFF30D158.toInt(), DarkAppleSemanticPalette.systemGreen.toArgb())
        assertEquals(0xFFFF3B30.toInt(), LightAppleSemanticPalette.systemRed.toArgb())
        assertEquals(0xFFFF453A.toInt(), DarkAppleSemanticPalette.systemRed.toArgb())

        // Spacing tokens follow 8dp grid & >= 44pt/48dp accessibility touch targets
        assertEquals(16.dp, DefaultAppleSpacing.screenMarginCompact)
        assertEquals(20.dp, DefaultAppleSpacing.screenMarginExpanded)
        assertEquals(44.dp, DefaultAppleSpacing.navBarInlineHeight)
        assertTrue(DefaultAppleSpacing.minTouchTarget >= 48.dp)
    }

    @Test
    fun appleDesignComponents_renderNavBarSymbolsAndAllButtonStyles() {
        var backClicks = 0
        var filledClicks = 0

        composeRule.setContent {
            TradePulseTheme(darkTheme = true) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    AppleNavigationBar(
                        title = "Markets",
                        mode = AppleNavigationBarMode.LARGE_TITLE,
                        isScrolled = false,
                        backLabel = "Back",
                        onBackClick = { backClicks++ },
                        trailingActions = {
                            AppleSymbol(
                                symbol = AppleSymbolName.GEARSHAPE_FILL,
                                contentDescription = "Settings",
                                renderingMode = AppleSymbolRenderingMode.HIERARCHICAL
                            )
                        }
                    )
                    AppleButton(
                        text = "Primary Action",
                        style = AppleButtonStyle.FILLED,
                        size = AppleButtonSize.LARGE,
                        leadingSymbol = AppleSymbolName.PLUS_CIRCLE_FILL,
                        onClick = { filledClicks++ }
                    )
                    AppleButton(
                        text = "Secondary Tinted",
                        style = AppleButtonStyle.TINTED,
                        onClick = {}
                    )
                    AppleButton(
                        text = "Gray Action",
                        style = AppleButtonStyle.GRAY,
                        onClick = {}
                    )
                    AppleButton(
                        text = "Plain Link",
                        style = AppleButtonStyle.PLAIN,
                        onClick = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag("apple_navigation_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("apple_nav_large_title").assertIsDisplayed()
        composeRule.onNodeWithTag("apple_nav_back_button").performClick()
        composeRule.onNodeWithTag("apple_button_filled").performClick()
        composeRule.onNodeWithTag("apple_button_tinted").assertIsDisplayed()
        composeRule.onNodeWithTag("apple_button_gray").assertIsDisplayed()
        composeRule.onNodeWithTag("apple_button_plain").assertIsDisplayed()
        composeRule.onNodeWithTag("apple_symbol_gearshape_fill").assertIsDisplayed()
        composeRule.waitForIdle()

        assertEquals(1, backClicks)
        assertEquals(1, filledClicks)
    }

    @Test
    fun liquidGlassOpticalRefractor_calibratesAllModesAndAccessibilityFallback() {
        val clear = liquidGlassOpticalParams(
            mode = LiquidGlassMode.CLEAR,
            refractionEnabled = true,
            isDragging = false,
            reduceTransparency = false
        )
        val regular = liquidGlassOpticalParams(
            mode = LiquidGlassMode.REGULAR,
            refractionEnabled = true,
            isDragging = false,
            reduceTransparency = false
        )
        val tinted = liquidGlassOpticalParams(
            mode = LiquidGlassMode.TINTED,
            refractionEnabled = true,
            isDragging = false,
            reduceTransparency = false
        )

        assertTrue(clear.enabled)
        assertTrue(regular.enabled)
        assertTrue(tinted.enabled)

        assertTrue(clear.refractPx > regular.refractPx)
        assertTrue(regular.refractPx > tinted.refractPx)

        assertTrue(clear.dispersionPx > regular.dispersionPx)
        assertTrue(regular.dispersionPx > tinted.dispersionPx)

        val clearDragging = liquidGlassOpticalParams(
            mode = LiquidGlassMode.CLEAR,
            refractionEnabled = true,
            isDragging = true,
            reduceTransparency = false
        )
        assertTrue(clearDragging.refractPx > clear.refractPx)
        assertTrue(clearDragging.magnification > clear.magnification)

        val accessibilityFallback = liquidGlassOpticalParams(
            mode = LiquidGlassMode.CLEAR,
            refractionEnabled = true,
            isDragging = true,
            reduceTransparency = true
        )
        assertFalse(accessibilityFallback.enabled)
        assertEquals(0f, accessibilityFallback.refractPx, 0.0001f)
        assertEquals(1.0f, accessibilityFallback.magnification, 0.0001f)
        assertEquals(0f, accessibilityFallback.dispersionPx, 0.0001f)
        assertEquals(0f, accessibilityFallback.rimStrength, 0.0001f)

        val disabledRefraction = liquidGlassOpticalParams(
            mode = LiquidGlassMode.REGULAR,
            refractionEnabled = false,
            isDragging = false,
            reduceTransparency = false
        )
        assertFalse(disabledRefraction.enabled)
        assertEquals(0f, disabledRefraction.refractPx, 0.0001f)
        assertEquals(1.0f, disabledRefraction.magnification, 0.0001f)
    }
}
