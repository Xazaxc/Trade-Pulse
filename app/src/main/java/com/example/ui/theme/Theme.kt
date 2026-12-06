package com.example.ui.theme

import android.provider.Settings
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.domain.AdaptiveLayoutEngine
import com.example.domain.AdaptiveViewportMetrics

enum class AppThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

/**
 * WWDC25 Session 356 Concentric Geometry Tokens:
 * Inner corners track outer radii minus container padding so nested tiles & wells stay concentric.
 */
object ConcentricTokens {
    val HeroRadius: Dp = 30.dp
    val CardRadius: Dp = 26.dp
    val DockRadius: Dp = 32.dp
    val SheetRadius: Dp = 30.dp
    val TileRadius: Dp = 18.dp
    val WellRadius: Dp = 14.dp
    val BadgeRadius: Dp = 10.dp

    fun innerCorner(outerCorner: Dp, insetPadding: Dp): Dp =
        (outerCorner - insetPadding).coerceAtLeast(8.dp)
}

/**
 * Apple HIG Motion Tokens (physics-based damped springs + Reduced Motion awareness).
 */
object TradePulseMotion {
    fun <T> tactileSpring() = spring<T>(
        dampingRatio = 0.72f,
        stiffness = 460f
    )

    fun <T> spatialSpring() = spring<T>(
        dampingRatio = 0.80f,
        stiffness = Spring.StiffnessMediumLow
    )

    fun <T> quickFade(durationMs: Int = 200) = tween<T>(durationMillis = durationMs)
}

@Composable
@ReadOnlyComposable
fun rememberPrefersReducedMotion(): Boolean = LocalPrefersReducedMotion.current

@Immutable
data class TradePulseColors(
    val isDark: Boolean,
    val canvasBg: Color,
    val atmosphereTop: Color,
    val cardBg: Color,
    val cardBorder: Color,
    val subtleSurface: Color,
    val pillBg: Color,
    val hairline: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val textSubtle: Color,
    val blueAccent: Color,
    val blueSoft: Color,
    val blueOnSoft: Color,
    val greenAccent: Color,
    val greenSoft: Color,
    val greenText: Color,
    val redAccent: Color,
    val redSoft: Color,
    val redText: Color,
    val amberAccent: Color,
    val amberSoft: Color,
    val amberText: Color,
    val goldCardBg: Color,
    val goldCardBorder: Color,
    val chartGrid: Color,
    val glassBase: Color,
    val glassRim: Color,
    val logoBackdrop: Color
) {
    val surfaceWell: Color get() = subtleSurface
    val surfaceElevated: Color get() = cardBg
}

private val LightTradePulseColors = TradePulseColors(
    isDark = false,
    canvasBg = AppleGroupedBg,
    atmosphereTop = AppleAtmosphereTopLight,
    cardBg = AppleCardWhite,
    cardBorder = AppleHairline,
    subtleSurface = AppleSubtleInsetLight,
    pillBg = ApplePillLight,
    hairline = AppleHairline,
    textPrimary = InkPrimary,
    textSecondary = InkSecondary,
    textMuted = InkMuted,
    textSubtle = InkSubtle,
    blueAccent = AppleSystemBlue,
    blueSoft = AppleBlueSoft,
    blueOnSoft = AppleBlueDeep,
    greenAccent = AppleGreen,
    greenSoft = AppleGreenSoft,
    greenText = AppleGreenDark,
    redAccent = AppleRed,
    redSoft = AppleRedSoft,
    redText = AppleRedDark,
    amberAccent = AppleAmber,
    amberSoft = AppleAmberSoft,
    amberText = AppleAmberDark,
    goldCardBg = Color(0xFFFFFCF3),
    goldCardBorder = Color(0xFFEED07D),
    chartGrid = Color(0xFFE5E6EB),
    glassBase = AppleGlassSurface,
    glassRim = AppleGlassBorder,
    logoBackdrop = Color(0xFFF6F7FB)
)

private val AmoledDarkTradePulseColors = TradePulseColors(
    isDark = true,
    canvasBg = AmoledBlackBg,
    atmosphereTop = AppleAtmosphereTopDark,
    cardBg = AmoledCardSurface,
    cardBorder = AmoledCardBorder,
    subtleSurface = AmoledElevatedSurface,
    pillBg = AmoledPillSurface,
    hairline = AmoledHairline,
    textPrimary = DarkInkPrimary,
    textSecondary = DarkInkSecondary,
    textMuted = DarkInkMuted,
    textSubtle = DarkInkSubtle,
    blueAccent = DarkSystemBlue,
    blueSoft = DarkBlueSoft,
    blueOnSoft = DarkBlueOnSoft,
    greenAccent = AppleGreenDarkMode,
    greenSoft = DarkGreenSoft,
    greenText = DarkGreenText,
    redAccent = AppleRedDarkMode,
    redSoft = DarkRedSoft,
    redText = DarkRedText,
    amberAccent = AppleAmberDarkMode,
    amberSoft = DarkAmberSoft,
    amberText = DarkAmberText,
    goldCardBg = DarkGoldCardBg,
    goldCardBorder = DarkGoldCardBorder,
    chartGrid = ProChartGrid,
    glassBase = Color(0xD91C1C1E),
    glassRim = Color(0x4DFFFFFF),
    logoBackdrop = Color(0xFF1C1C1E)
)

val LocalTradePulseColors = staticCompositionLocalOf { LightTradePulseColors }
val LocalAppleSemanticPalette = staticCompositionLocalOf { LightAppleSemanticPalette }
val LocalAppleTypography = staticCompositionLocalOf { DefaultAppleTypography }
val LocalAppleSpacing = staticCompositionLocalOf { DefaultAppleSpacing }
val LocalAdaptiveMetrics = staticCompositionLocalOf { AdaptiveViewportMetrics.Default }
val LocalPrefersReducedMotion = staticCompositionLocalOf { false }
val LocalUiSelfHealProfile = staticCompositionLocalOf {
    com.example.domain.UiSelfHealedDesignProfile.Default
}

private val LightColorScheme = lightColorScheme(
    primary = AppleSystemBlue,
    onPrimary = Color.White,
    primaryContainer = AppleBlueSoft,
    onPrimaryContainer = AppleBlueDeep,
    secondary = AppleGreen,
    onSecondary = Color.White,
    secondaryContainer = AppleGreenSoft,
    onSecondaryContainer = AppleGreenDark,
    tertiary = AppleAmber,
    onTertiary = Color.White,
    tertiaryContainer = AppleAmberSoft,
    onTertiaryContainer = AppleAmberDark,
    error = AppleRed,
    onError = Color.White,
    errorContainer = AppleRedSoft,
    onErrorContainer = AppleRedDark,
    background = AppleGroupedBg,
    onBackground = InkPrimary,
    surface = AppleCardWhite,
    onSurface = InkPrimary,
    surfaceVariant = AppleSubtleInsetLight,
    onSurfaceVariant = InkMuted,
    outline = AppleOpaqueSeparatorLight,
    outlineVariant = AppleHairline
)

private val AmoledDarkColorScheme = darkColorScheme(
    primary = DarkSystemBlue,
    onPrimary = Color.White,
    primaryContainer = DarkBlueSoft,
    onPrimaryContainer = DarkBlueOnSoft,
    secondary = AppleGreenDarkMode,
    onSecondary = Color.Black,
    secondaryContainer = DarkGreenSoft,
    onSecondaryContainer = DarkGreenText,
    tertiary = AppleAmberDarkMode,
    onTertiary = Color.Black,
    tertiaryContainer = DarkAmberSoft,
    onTertiaryContainer = DarkAmberText,
    error = AppleRedDarkMode,
    onError = Color.White,
    errorContainer = DarkRedSoft,
    onErrorContainer = DarkRedText,
    background = AmoledBlackBg,
    onBackground = DarkInkPrimary,
    surface = AmoledCardSurface,
    onSurface = DarkInkPrimary,
    surfaceVariant = AmoledElevatedSurface,
    onSurfaceVariant = DarkInkMuted,
    outline = AmoledCardBorder,
    outlineVariant = AmoledHairline
)

val TradePulseShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

object LiquidGlassTokens {
    val CardCorner = RoundedCornerShape(ConcentricTokens.CardRadius)
    val HeroCorner = RoundedCornerShape(ConcentricTokens.HeroRadius)
    val DockCorner = RoundedCornerShape(ConcentricTokens.DockRadius)
    val PillCorner = RoundedCornerShape(50)
    val CardBorderLight = BorderStroke(1.dp, Color(0xF5FFFFFF))
    val SubtleBorderLight = BorderStroke(0.5.dp, AppleHairline)
    val SubtleBorderDark = BorderStroke(0.5.dp, AmoledCardBorder)
}

object TradePulseTheme {
    val colors: TradePulseColors
        @Composable
        @ReadOnlyComposable
        get() = LocalTradePulseColors.current

    val appleColors: AppleSemanticPalette
        @Composable
        @ReadOnlyComposable
        get() = LocalAppleSemanticPalette.current

    val appleTypography: AppleHigTypography
        @Composable
        @ReadOnlyComposable
        get() = LocalAppleTypography.current

    val spacing: AppleSpacingSpec
        @Composable
        @ReadOnlyComposable
        get() = LocalAppleSpacing.current

    val adaptive: AdaptiveViewportMetrics
        @Composable
        @ReadOnlyComposable
        get() = LocalAdaptiveMetrics.current

    val uiSelfHeal: com.example.domain.UiSelfHealedDesignProfile
        @Composable
        @ReadOnlyComposable
        get() = LocalUiSelfHealProfile.current
}

private fun scaleTextStyleSafely(
    style: androidx.compose.ui.text.TextStyle,
    multiplier: Float
): androidx.compose.ui.text.TextStyle {
    if (multiplier >= 0.999f || style.fontSize == androidx.compose.ui.unit.TextUnit.Unspecified) {
        return style
    }
    val scaledSize = (style.fontSize.value * multiplier).coerceIn(10f, 44f)
    val scaledLine = if (style.lineHeight != androidx.compose.ui.unit.TextUnit.Unspecified) {
        (style.lineHeight.value * multiplier).coerceAtLeast(scaledSize * 1.22f)
    } else {
        scaledSize * 1.28f
    }
    return style.copy(
        fontSize = androidx.compose.ui.unit.TextUnit(scaledSize, style.fontSize.type),
        lineHeight = androidx.compose.ui.unit.TextUnit(scaledLine, style.fontSize.type)
    )
}

@Composable
fun TradePulseTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) AmoledDarkColorScheme else LightColorScheme
    val tpColors = if (darkTheme) AmoledDarkTradePulseColors else LightTradePulseColors
    val applePalette = if (darkTheme) DarkAppleSemanticPalette else LightAppleSemanticPalette
    val uiSelfHealProfile = com.example.domain.AutonomousUiSelfHealingEngine
        .activeProfileFlow
        .collectAsState()
        .value

    val context = LocalContext.current
    val config = LocalConfiguration.current
    val density = LocalDensity.current
    val displayMetrics = context.resources.displayMetrics
    val prefersReducedMotion = remember(context) {
        runCatching {
            val scale = Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            )
            scale == 0f
        }.getOrDefault(false)
    }
    val adaptive = remember(
        config.screenWidthDp,
        config.screenHeightDp,
        config.densityDpi,
        displayMetrics.xdpi,
        displayMetrics.ydpi,
        density.fontScale
    ) {
        AdaptiveLayoutEngine.compute(
            screenWidthDp = config.screenWidthDp.toFloat(),
            screenHeightDp = config.screenHeightDp.toFloat(),
            densityDpi = config.densityDpi,
            xdpi = displayMetrics.xdpi,
            ydpi = displayMetrics.ydpi,
            fontScale = density.fontScale,
            registerUiSpec = true
        )
    }

    val healedSpacing = remember(
        uiSelfHealProfile.globalSpacingBonusDp,
        uiSelfHealProfile.globalMinTouchTargetDp,
        uiSelfHealProfile.globalCompactMode
    ) {
        val bonus = uiSelfHealProfile.globalSpacingBonusDp.coerceIn(0f, 4f)
        val minTouch = uiSelfHealProfile.globalMinTouchTargetDp.coerceIn(44f, 52f)
        if (bonus <= 0.01f && !uiSelfHealProfile.globalCompactMode && kotlin.math.abs(minTouch - 48f) <= 0.01f) {
            DefaultAppleSpacing
        } else {
            DefaultAppleSpacing.copy(
                xs = (DefaultAppleSpacing.xs.value + bonus * 0.5f).dp,
                sm = (DefaultAppleSpacing.sm.value + bonus * 0.75f).dp,
                md = (DefaultAppleSpacing.md.value + bonus).dp,
                sectionGap = (DefaultAppleSpacing.sectionGap.value + bonus).dp,
                cardPadding = (
                    DefaultAppleSpacing.cardPadding.value +
                        if (uiSelfHealProfile.globalCompactMode) -1.5f else bonus * 0.4f
                    ).coerceIn(12f, 20f).dp,
                minTouchTarget = minTouch.dp
            )
        }
    }

    val healedTypography = remember(uiSelfHealProfile.globalTextScaleMultiplier) {
        val scale = uiSelfHealProfile.globalTextScaleMultiplier.coerceIn(0.86f, 1.02f)
        if (scale >= 0.999f) {
            Typography
        } else {
            Typography.copy(
                displayLarge = scaleTextStyleSafely(Typography.displayLarge, scale),
                headlineLarge = scaleTextStyleSafely(Typography.headlineLarge, scale),
                headlineMedium = scaleTextStyleSafely(Typography.headlineMedium, scale),
                titleLarge = scaleTextStyleSafely(Typography.titleLarge, scale),
                titleMedium = scaleTextStyleSafely(Typography.titleMedium, scale),
                titleSmall = scaleTextStyleSafely(Typography.titleSmall, scale),
                bodyLarge = scaleTextStyleSafely(Typography.bodyLarge, scale),
                bodyMedium = scaleTextStyleSafely(Typography.bodyMedium, scale),
                bodySmall = scaleTextStyleSafely(Typography.bodySmall, scale),
                labelLarge = scaleTextStyleSafely(Typography.labelLarge, scale),
                labelMedium = scaleTextStyleSafely(Typography.labelMedium, scale),
                labelSmall = scaleTextStyleSafely(Typography.labelSmall, scale)
            )
        }
    }

    CompositionLocalProvider(
        LocalTradePulseColors provides tpColors,
        LocalAppleSemanticPalette provides applePalette,
        LocalAppleTypography provides DefaultAppleTypography,
        LocalAppleSpacing provides healedSpacing,
        LocalAdaptiveMetrics provides adaptive,
        LocalPrefersReducedMotion provides prefersReducedMotion,
        LocalUiSelfHealProfile provides uiSelfHealProfile
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = healedTypography,
            shapes = TradePulseShapes,
            content = content
        )
    }
}
