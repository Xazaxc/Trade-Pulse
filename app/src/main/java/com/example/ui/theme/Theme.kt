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
 * Official Apple Liquid Glass Appearance Modes (iOS 26 / iOS 26.1+ HIG).
 * Neutral-first optical crystal system applied strictly to floating functional chrome
 * (dock, header capsules, floating pills, sheet chrome) — never stacked on content cards.
 */
enum class LiquidGlassMode(
    val label: String,
    val subtitleId: String,
    val subtitleEn: String,
    val refractionIntensity: Float,
    val dispersionStrokeDp: Dp,
    val fresnelStrokeDp: Dp,
    val innerHaloInsetDp: Dp
) {
    CLEAR(
        label = "Clear",
        subtitleId = "Transparan kristal dengan efek lensa tepi maksimal",
        subtitleEn = "Crystal clear with maximum convex edge refraction",
        refractionIntensity = 1.15f,
        dispersionStrokeDp = 2.0.dp,
        fresnelStrokeDp = 1.35.dp,
        innerHaloInsetDp = 2.6.dp
    ),
    REGULAR(
        label = "Regular",
        subtitleId = "Standar adaptif Apple Liquid Glass",
        subtitleEn = "Adaptive standard Apple Liquid Glass",
        refractionIntensity = 0.78f,
        dispersionStrokeDp = 1.45.dp,
        fresnelStrokeDp = 1.1.dp,
        innerHaloInsetDp = 2.0.dp
    ),
    TINTED(
        label = "Tinted",
        subtitleId = "Opasitas lebih pekat untuk keterbacaan tinggi",
        subtitleEn = "Higher opacity tint for maximum contrast",
        refractionIntensity = 0.28f,
        dispersionStrokeDp = 0.9.dp,
        fresnelStrokeDp = 0.85.dp,
        innerHaloInsetDp = 1.4.dp
    );

    fun subtitle(isId: Boolean): String = if (isId) subtitleId else subtitleEn
}

@Immutable
data class LiquidGlassSpec(
    val fillTop: Color,
    val fillBottom: Color,
    val specularTopRim: Color,
    val specularBottomCaustic: Color,
    val outerHairline: Color,
    val innerRefractionRim: Color,
    val dispersionCool: Color,
    val dispersionWarm: Color,
    val shadowElevation: Dp
)

fun liquidGlassSpec(
    isDark: Boolean,
    mode: LiquidGlassMode
): LiquidGlassSpec = when (mode) {
    // CLEAR: Ultra-clean colorless crystal lens, minimal frost, crisp Fresnel edge
    LiquidGlassMode.CLEAR -> if (isDark) {
        LiquidGlassSpec(
            fillTop = Color(0x402C2C2E),
            fillBottom = Color(0x2B161618),
            specularTopRim = Color(0x99FFFFFF),
            specularBottomCaustic = Color(0x2EFFFFFF),
            outerHairline = Color(0x47FFFFFF),
            innerRefractionRim = Color(0x36FFFFFF),
            dispersionCool = Color(0x297AC8FF),      // Restrained optical cool edge (16%)
            dispersionWarm = Color(0x1CFFE2BD),      // Restrained optical warm edge (11%)
            shadowElevation = 16.dp
        )
    } else {
        LiquidGlassSpec(
            fillTop = Color(0x78FFFFFF),
            fillBottom = Color(0x52F5F5F7),
            specularTopRim = Color(0xFAFFFFFF),
            specularBottomCaustic = Color(0x52FFFFFF),
            outerHairline = Color(0x70D2D2D7),
            innerRefractionRim = Color(0x9EFFFFFF),
            dispersionCool = Color(0x1F007AFF),      // Subtle Apple blue prism hint (12%)
            dispersionWarm = Color(0x14FF9F0A),      // Subtle warm prism hint (8%)
            shadowElevation = 11.dp
        )
    }

    // REGULAR: Official adaptive Apple Liquid Glass — balanced crystal depth & legibility
    LiquidGlassMode.REGULAR -> if (isDark) {
        LiquidGlassSpec(
            fillTop = Color(0xAD262628),
            fillBottom = Color(0x9918181A),
            specularTopRim = Color(0x6EFFFFFF),
            specularBottomCaustic = Color(0x1FFFFFFF),
            outerHairline = Color(0x36FFFFFF),
            innerRefractionRim = Color(0x24FFFFFF),
            dispersionCool = Color(0x1F64B5FF),      // 12%
            dispersionWarm = Color(0x14FFE0B8),      // 8%
            shadowElevation = 18.dp
        )
    } else {
        LiquidGlassSpec(
            fillTop = Color(0xC7FFFFFF),
            fillBottom = Color(0xB3F5F5F7),
            specularTopRim = Color(0xFFFFFFFF),
            specularBottomCaustic = Color(0x66FFFFFF),
            outerHairline = Color(0xB8DCDCE2),
            innerRefractionRim = Color(0x94FFFFFF),
            dispersionCool = Color(0x17007AFF),      // 9%
            dispersionWarm = Color(0x0FFF9F0A),      // 6%
            shadowElevation = 13.dp
        )
    }

    // TINTED: iOS 26.1+ High-contrast translucent titanium/graphite surface
    LiquidGlassMode.TINTED -> if (isDark) {
        LiquidGlassSpec(
            fillTop = Color(0xEB222224),
            fillBottom = Color(0xF0171719),
            specularTopRim = Color(0x3DFFFFFF),
            specularBottomCaustic = Color(0x14FFFFFF),
            outerHairline = Color(0x3DFFFFFF),
            innerRefractionRim = Color(0x17FFFFFF),
            dispersionCool = Color(0x0F64B5FF),      // 6%
            dispersionWarm = Color(0x08FFFFFF),      // 3%
            shadowElevation = 20.dp
        )
    } else {
        LiquidGlassSpec(
            fillTop = Color(0xF5FFFFFF),
            fillBottom = Color(0xEDF0F0F5),
            specularTopRim = Color(0xF2FFFFFF),
            specularBottomCaustic = Color(0x47FFFFFF),
            outerHairline = Color(0xFFD2D2D7),
            innerRefractionRim = Color(0x70FFFFFF),
            dispersionCool = Color(0x0D007AFF),      // 5%
            dispersionWarm = Color(0x08FFFFFF),      // 3%
            shadowElevation = 15.dp
        )
    }
}

/**
 * Optical lens tokens for the sliding/draggable Liquid Glass tab selector capsule
 * (iOS 26 / iOS 26.1+ floating dock & rail active lens). Adapts translucency, specular dome,
 * Fresnel rim, caustic glow, chromatic dispersion, and active ink to Clear / Regular / Tinted.
 */
@Immutable
data class LiquidGlassLensSpec(
    val fillTop: Color,
    val fillMid: Color,
    val fillBottom: Color,
    val specularDome: Color,
    val causticGlow: Color,
    val rimTop: Color,
    val rimBottom: Color,
    val outerContour: Color,
    val dispersionCool: Color,
    val dispersionWarm: Color,
    val shadowTint: Color,
    val activeInk: Color
)

fun liquidGlassLensSpec(
    isDark: Boolean,
    mode: LiquidGlassMode
): LiquidGlassLensSpec = when (mode) {
    LiquidGlassMode.CLEAR -> if (isDark) {
        LiquidGlassLensSpec(
            fillTop = Color(0x30FFFFFF),
            fillMid = Color(0x0DFFFFFF),
            fillBottom = Color(0x1CFFFFFF),
            specularDome = Color(0x78FFFFFF),
            causticGlow = Color(0x33A8DCFF),
            rimTop = Color(0xEBFFFFFF),
            rimBottom = Color(0x52FFFFFF),
            outerContour = Color(0x38FFFFFF),
            dispersionCool = Color(0x4764D2FF),      // Refined 28%
            dispersionWarm = Color(0x30FFD6A5),      // Refined 19%
            shadowTint = Color(0x47000000),
            activeInk = Color(0xFFF5F5F7)
        )
    } else {
        LiquidGlassLensSpec(
            fillTop = Color(0x8AFFFFFF),
            fillMid = Color(0x26FFFFFF),
            fillBottom = Color(0x47F5F5F7),
            specularDome = Color(0xFAFFFFFF),
            causticGlow = Color(0x26007AFF),
            rimTop = Color(0xFFFFFFFF),
            rimBottom = Color(0x66C7C7CC),
            outerContour = Color(0x24000000),
            dispersionCool = Color(0x36007AFF),      // Refined 21%
            dispersionWarm = Color(0x24FF9F0A),      // Refined 14%
            shadowTint = Color(0x2B000000),
            activeInk = Color(0xFF007AFF)            // Official Apple System Blue
        )
    }

    LiquidGlassMode.REGULAR -> if (isDark) {
        LiquidGlassLensSpec(
            fillTop = Color(0x42FFFFFF),
            fillMid = Color(0x1FFFFFFF),
            fillBottom = Color(0x29F2F2F7),
            specularDome = Color(0x5CFFFFFF),
            causticGlow = Color(0x268CC8FF),
            rimTop = Color(0xC2FFFFFF),
            rimBottom = Color(0x47FFFFFF),
            outerContour = Color(0x33FFFFFF),
            dispersionCool = Color(0x3364C2FF),      // 20%
            dispersionWarm = Color(0x21FFD8A8),      // 13%
            shadowTint = Color(0x52000000),
            activeInk = Color(0xFFF5F5F7)
        )
    } else {
        LiquidGlassLensSpec(
            fillTop = Color(0xE6FFFFFF),
            fillMid = Color(0xB8FFFFFF),
            fillBottom = Color(0xCCF5F5F7),
            specularDome = Color(0xFFFFFFFF),
            causticGlow = Color(0x1C007AFF),
            rimTop = Color(0xFFFFFFFF),
            rimBottom = Color(0x6BC7C7CC),
            outerContour = Color(0x1F000000),
            dispersionCool = Color(0x24007AFF),      // 14%
            dispersionWarm = Color(0x17FF9F0A),      // 9%
            shadowTint = Color(0x2E000000),
            activeInk = Color(0xFF007AFF)            // Official Apple System Blue
        )
    }

    LiquidGlassMode.TINTED -> if (isDark) {
        LiquidGlassLensSpec(
            fillTop = Color(0x59FFFFFF),
            fillMid = Color(0x38FFFFFF),
            fillBottom = Color(0x40E5E5EA),
            specularDome = Color(0x3DFFFFFF),
            causticGlow = Color(0x1A80C4FF),
            rimTop = Color(0xA6FFFFFF),
            rimBottom = Color(0x42FFFFFF),
            outerContour = Color(0x3DFFFFFF),
            dispersionCool = Color(0x1C64B5FF),      // 11%
            dispersionWarm = Color(0x12FFE0B2),      // 7%
            shadowTint = Color(0x61000000),
            activeInk = Color(0xFFF5F5F7)
        )
    } else {
        LiquidGlassLensSpec(
            fillTop = Color(0xFCFFFFFF),
            fillMid = Color(0xF2FFFFFF),
            fillBottom = Color(0xF5F2F2F7),
            specularDome = Color(0xFFFFFFFF),
            causticGlow = Color(0x14007AFF),
            rimTop = Color(0xFFFFFFFF),
            rimBottom = Color(0x7AC7C7CC),
            outerContour = Color(0x26000000),
            dispersionCool = Color(0x17007AFF),      // 9%
            dispersionWarm = Color(0x0DFFFFFF),      // 5%
            shadowTint = Color(0x36000000),
            activeInk = Color(0xFF0040DD)            // Official Apple Accessible Blue
        )
    }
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
        (outerCorner - insetPadding).coerceAtLeast(10.dp)
}

/**
 * Apple HIG Light Blue Hero Surface & Translucent Glass Well Tokens
 * (eliminates harsh white boxes and maroon loss tones on blue hero cards).
 */
object AppleHigHeroPalette {
    val LightBlueGradient = listOf(Color(0xFF2196FF), Color(0xFF0A84FF), Color(0xFF0062D6))
    val DarkBlueGradient = listOf(Color(0xFF0A84FF), Color(0xFF0066D6), Color(0xFF00449E))

    val GlassWellBg = Color.White.copy(alpha = 0.15f)
    val GlassSubTileBg = Color.White.copy(alpha = 0.12f)
    val GlassWellBorder = Color.White.copy(alpha = 0.24f)
    val HeroTextPrimary = Color.White
    val HeroTextSecondary = Color.White.copy(alpha = 0.86f)
    val HeroAddButtonBg = Color.White
    val HeroAddButtonContent = Color(0xFF0062D6)

    // Gain & Coral Red Loss Badges on Blue Hero (WCAG AA+ legible, never dark maroon)
    val HeroGainBg = Color(0xFF34C759).copy(alpha = 0.28f)
    val HeroGainBorder = Color(0xFF86EFAC).copy(alpha = 0.45f)
    val HeroGainText = Color(0xFFE8FFF0)

    val HeroLossBg = Color(0xFFFF5252).copy(alpha = 0.30f)
    val HeroLossBorder = Color(0xFFFFA8A8).copy(alpha = 0.50f)
    val HeroLossText = Color(0xFFFFE8E6)
}

/**
 * WCAG 2.2 AA+ Quantitative Decision Badge Tokens (BELI / JUAL / TAHAN)
 * paired with non-color directional symbols (▲ / ▼ / ●) for color-blind accessibility.
 */
@Immutable
data class QuantBadgeStyle(
    val background: Color,
    val foreground: Color,
    val border: Color,
    val symbol: String
)

object QuantActionPalette {
    fun buy(isDark: Boolean): QuantBadgeStyle = if (isDark) {
        QuantBadgeStyle(
            background = Color(0x2E16A34A),
            foreground = Color(0xFF4ADE80),
            border = Color(0x574ADE80),
            symbol = "▲"
        )
    } else {
        QuantBadgeStyle(
            background = Color(0xFFE6F7EC),
            foreground = Color(0xFF0A6B30),
            border = Color(0x4716A34A),
            symbol = "▲"
        )
    }

    fun sell(isDark: Boolean): QuantBadgeStyle = if (isDark) {
        QuantBadgeStyle(
            background = Color(0x33FF453A),
            foreground = Color(0xFFFF7A72),
            border = Color(0x57FF7A72),
            symbol = "▼"
        )
    } else {
        QuantBadgeStyle(
            background = Color(0xFFFEECEB),
            foreground = Color(0xFFC01E1E),
            border = Color(0x47EF4444),
            symbol = "▼"
        )
    }

    fun hold(isDark: Boolean): QuantBadgeStyle = if (isDark) {
        QuantBadgeStyle(
            background = Color(0x2EF59E0B),
            foreground = Color(0xFFFBBF24),
            border = Color(0x52FBBF24),
            symbol = "●"
        )
    } else {
        QuantBadgeStyle(
            background = Color(0xFFFEF4E2),
            foreground = Color(0xFFA15C07),
            border = Color(0x4DF59E0B),
            symbol = "●"
        )
    }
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
    val greenBadge: Color,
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
    val logoBackdrop: Color,
    val sheetBg: Color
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
    greenBadge = AppleGreenBadge,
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
    chartGrid = Color(0xFFECECF0),
    glassBase = AppleGlassSurface,
    glassRim = AppleGlassBorder,
    logoBackdrop = Color(0xFFF5F5F7),
    sheetBg = AppleGroupedBg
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
    greenBadge = AppleGreenBadge,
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
    glassBase = Color(0xE61C1C1E),
    glassRim = Color(0x33FFFFFF),
    logoBackdrop = Color(0xFF1C1C1E),
    sheetBg = AppleSheetDarkBg
)

val LocalTradePulseColors = staticCompositionLocalOf { LightTradePulseColors }
val LocalAppleSemanticPalette = staticCompositionLocalOf { LightAppleSemanticPalette }
val LocalAppleTypography = staticCompositionLocalOf { DefaultAppleTypography }
val LocalAppleSpacing = staticCompositionLocalOf { DefaultAppleSpacing }
val LocalAdaptiveMetrics = staticCompositionLocalOf { AdaptiveViewportMetrics.Default }
val LocalPrefersReducedMotion = staticCompositionLocalOf { false }
val LocalLiquidGlassMode = staticCompositionLocalOf { LiquidGlassMode.REGULAR }
val LocalLiquidGlassRefraction = staticCompositionLocalOf { true }
val LocalReduceTransparency = staticCompositionLocalOf { false }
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

    val liquidGlassMode: LiquidGlassMode
        @Composable
        @ReadOnlyComposable
        get() = LocalLiquidGlassMode.current

    val liquidGlassRefraction: Boolean
        @Composable
        @ReadOnlyComposable
        get() = LocalLiquidGlassRefraction.current

    val reduceTransparency: Boolean
        @Composable
        @ReadOnlyComposable
        get() = LocalReduceTransparency.current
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
    liquidGlassMode: LiquidGlassMode = LiquidGlassMode.REGULAR,
    liquidGlassRefraction: Boolean = true,
    reduceTransparency: Boolean = false,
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
        LocalUiSelfHealProfile provides uiSelfHealProfile,
        LocalLiquidGlassMode provides liquidGlassMode,
        LocalLiquidGlassRefraction provides liquidGlassRefraction,
        LocalReduceTransparency provides reduceTransparency
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = healedTypography,
            shapes = TradePulseShapes,
            content = content
        )
    }
}
