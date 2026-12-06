package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Official Apple Human Interface Guidelines Semantic Color Palette.
 * Mirrors UIKit / SwiftUI semantic roles across Light and Dark appearances.
 */
@Immutable
data class AppleSemanticPalette(
    val isDark: Boolean,
    // System Accent Colors
    val systemBlue: Color,
    val systemGreen: Color,
    val systemRed: Color,
    val systemOrange: Color,
    val systemYellow: Color,
    val systemIndigo: Color,
    val systemPurple: Color,
    val systemTeal: Color,
    val systemMint: Color,
    val systemPink: Color,
    // Label Hierarchy
    val label: Color,
    val secondaryLabel: Color,
    val tertiaryLabel: Color,
    val quaternaryLabel: Color,
    // Standard Backgrounds
    val systemBackground: Color,
    val secondarySystemBackground: Color,
    val tertiarySystemBackground: Color,
    // Grouped Backgrounds (Inset Grouped Lists & Cards)
    val systemGroupedBackground: Color,
    val secondarySystemGroupedBackground: Color,
    val tertiarySystemGroupedBackground: Color,
    // Fills for Interactive Controls & Pills
    val systemFill: Color,
    val secondarySystemFill: Color,
    val tertiarySystemFill: Color,
    // Separators
    val separator: Color,
    val opaqueSeparator: Color
)

val LightAppleSemanticPalette = AppleSemanticPalette(
    isDark = false,
    systemBlue = AppleSystemBlue,
    systemGreen = AppleGreen,
    systemRed = AppleRed,
    systemOrange = AppleAmber,
    systemYellow = AppleYellowLight,
    systemIndigo = AppleIndigoLight,
    systemPurple = ApplePurple,
    systemTeal = AppleTealLight,
    systemMint = AppleMintLight,
    systemPink = ApplePinkLight,
    label = InkPrimary,
    secondaryLabel = InkSecondary,
    tertiaryLabel = Color(0x4D3C3C43),
    quaternaryLabel = Color(0x2E3C3C43),
    systemBackground = AppleSystemBackgroundLight,
    secondarySystemBackground = AppleSecondarySystemBackgroundLight,
    tertiarySystemBackground = AppleTertiarySystemBackgroundLight,
    systemGroupedBackground = AppleGroupedBg,
    secondarySystemGroupedBackground = AppleCardWhite,
    tertiarySystemGroupedBackground = AppleSubtleInsetLight,
    systemFill = AppleSystemFillLight,
    secondarySystemFill = AppleSecondarySystemFillLight,
    tertiarySystemFill = AppleTertiarySystemFillLight,
    separator = AppleHairline,
    opaqueSeparator = AppleOpaqueSeparatorLight
)

val DarkAppleSemanticPalette = AppleSemanticPalette(
    isDark = true,
    systemBlue = DarkSystemBlue,
    systemGreen = AppleGreenDarkMode,
    systemRed = AppleRedDarkMode,
    systemOrange = AppleAmberDarkMode,
    systemYellow = AppleYellowDark,
    systemIndigo = AppleIndigoDark,
    systemPurple = ApplePurpleDark,
    systemTeal = AppleTealDark,
    systemMint = AppleMintDark,
    systemPink = ApplePinkDark,
    label = DarkInkPrimary,
    secondaryLabel = DarkInkSecondary,
    tertiaryLabel = Color(0x4DEBEBF5),
    quaternaryLabel = Color(0x2EEBEBF5),
    systemBackground = AmoledBlackBg,
    secondarySystemBackground = AmoledCardSurface,
    tertiarySystemBackground = AmoledElevatedSurface,
    systemGroupedBackground = AmoledBlackBg,
    secondarySystemGroupedBackground = AmoledCardSurface,
    tertiarySystemGroupedBackground = AmoledElevatedSurface,
    systemFill = AppleSystemFillDark,
    secondarySystemFill = AppleSecondarySystemFillDark,
    tertiarySystemFill = AppleTertiarySystemFillDark,
    separator = AmoledHairline,
    opaqueSeparator = AmoledCardBorder
)

/**
 * Apple Human Interface Guidelines Component Spacing & Ergonomic Rhythm Tokens.
 *
 * Aligned to an 8pt/4pt spatial grid, 16pt compact / 20pt regular screen margins,
 * and 48dp minimum touch targets (exceeding Apple's 44pt minimum while satisfying
 * Android Accessibility 48dp touch-target requirements).
 */
@Immutable
data class AppleSpacingSpec(
    // Base 4pt/8pt spatial scale
    val xxs: Dp = 4.dp,
    val xs: Dp = 8.dp,
    val sm: Dp = 12.dp,
    val md: Dp = 16.dp,
    val lg: Dp = 20.dp,
    val xl: Dp = 24.dp,
    val xxl: Dp = 32.dp,

    // Screen & Container Margins
    val screenMarginCompact: Dp = 16.dp,
    val screenMarginExpanded: Dp = 20.dp,
    val cardPadding: Dp = 16.dp,
    val sectionGap: Dp = 20.dp,
    val listItemVerticalPadding: Dp = 11.dp,
    val listItemHorizontalPadding: Dp = 16.dp,
    val listSeparatorInset: Dp = 16.dp,
    val listSeparatorIconInset: Dp = 56.dp,

    // Navigation Bar & Chrome Metrics
    val navBarInlineHeight: Dp = 44.dp,
    val navBarLargeTitleTotalHeight: Dp = 96.dp,
    val tabBarHeight: Dp = 56.dp,

    // Platform Interactive Control Metrics
    val minTouchTarget: Dp = 48.dp, // >= Apple 44pt & Android 48dp
    val listRowMinHeight: Dp = 44.dp,
    val buttonHeightSmall: Dp = 34.dp,
    val buttonHeightMedium: Dp = 44.dp,
    val buttonHeightLarge: Dp = 50.dp,
    val buttonCornerSmall: Dp = 8.dp,
    val buttonCornerMedium: Dp = 12.dp,
    val buttonCornerLarge: Dp = 14.dp,
    val buttonHorizontalPaddingSmall: Dp = 12.dp,
    val buttonHorizontalPaddingMedium: Dp = 16.dp,
    val buttonHorizontalPaddingLarge: Dp = 20.dp,
    val iconTextGap: Dp = 6.dp
)

val DefaultAppleSpacing = AppleSpacingSpec()
