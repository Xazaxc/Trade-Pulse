package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// ============================================================================
// Official Apple Human Interface Guidelines (iOS 26 / WWDC25) System Palette
// ============================================================================

// --- Light Mode System Accent Colors (Official Apple Titanium / System Tints) ---
val AppleSystemBlue = Color(0xFF007AFF) // Official iOS Light systemBlue
val AppleBlueBright = Color(0xFF0A84FF) // Standard bright Apple blue pairing
val AppleBlueDeep = Color(0xFF0055D4) // Apple accessible deep systemBlue (WCAG AA+ >= 4.5:1 on AppleBlueSoft)
val AppleBlueSoft = Color(0xFFE5F1FF) // 10% Apple systemBlue composited on white
val AppleBlueTint = Color(0x1A007AFF)

val AppleGreen = Color(0xFF34C759) // Official iOS Light systemGreen (true stock-chart green)
val AppleGreenBadge = Color(0xFF28B84E) // Vivid Apple chart-green solid pill / badge
val AppleGreenDark = Color(0xFF147D33) // Apple accessible green ink (>= 4.5:1 WCAG AA on AppleGreenSoft & white)
val AppleGreenSoft = Color(0xFFE6F8EB) // 12% Apple systemGreen composited on white

val AppleRed = Color(0xFFFF3B30) // Official iOS Light systemRed
val AppleRedDark = Color(0xFFC92118) // Apple accessible red ink (>= 4.5:1 WCAG AA on AppleRedSoft & white)
val AppleRedSoft = Color(0xFFFFEBE9) // 10% Apple systemRed composited on white

val AppleAmber = Color(0xFFFF9500) // Official iOS Light systemOrange
val AppleAmberDark = Color(0xFFB02D00) // Apple accessible deep systemOrange (>= 4.5:1 WCAG AA on AppleAmberSoft & light grouped surface)
val AppleAmberSoft = Color(0xFFFFF4E5) // 10% Apple systemOrange composited on white

val AppleYellowLight = Color(0xFFFFCC00)
val AppleIndigoLight = Color(0xFF5856D6)
val ApplePurple = Color(0xFFAF52DE) // Official iOS Light systemPurple
val AppleTealLight = Color(0xFF30B0C7)
val AppleMintLight = Color(0xFF00C7BE)
val ApplePinkLight = Color(0xFFFF2D55)

// --- Light Mode System Backgrounds, Fills, Labels & Separators (Official Apple HIG Neutral Titanium Grouped) ---
val AppleSystemBackgroundLight = Color(0xFFFFFFFF)
val AppleSecondarySystemBackgroundLight = Color(0xFFF5F5F7)
val AppleTertiarySystemBackgroundLight = Color(0xFFFFFFFF)

val AppleGroupedBg = Color(0xFFF5F5F7) // Apple neutral titanium grouped canvas
val AppleAtmosphereTopLight = Color(0xFFEAF3FF) // Subtle airy Apple sky-blue top atmosphere wash
val AppleCardWhite = Color(0xFFFFFFFF) // Pure elevated card surface
val AppleSubtleInsetLight = Color(0xFFEFEFF4) // Apple recessed well surface
val ApplePillLight = Color(0xFFE5E5EA) // Apple systemGray5 pill background
val AppleGlassSurface = Color(0xF2FFFFFF)
val AppleGlassBorder = Color(0xFFD1D1D6)
val AppleHairline = Color(0xFFE5E5EA) // Apple systemGray5 hairline separator
val AppleOpaqueSeparatorLight = Color(0xFFC6C6C8)

val AppleSystemFillLight = Color(0x1F787880)
val AppleSecondarySystemFillLight = Color(0x16787880)
val AppleTertiarySystemFillLight = Color(0x10767680)

val InkPrimary = Color(0xFF1D1D1F) // Apple primary label ink (>16:1 AAA contrast)
val InkSecondary = Color(0xFF424245) // Apple secondary label ink
val InkMuted = Color(0xFF6E6E73) // Apple tertiary/muted ink
val InkSubtle = Color(0xFF8E8E93) // Apple systemGray

// --- Dark Mode System Accent Colors (Official Apple Dark System Blue & True Stock-Chart Green) ---
val DarkSystemBlue = Color(0xFF0A84FF) // Official iOS Dark systemBlue
val DarkBlueSoft = Color(0x260A84FF) // 15% Apple systemBlue tint
val DarkBlueOnSoft = Color(0xFF409CFF) // Apple accessible systemBlue (Dark)

val AppleGreenDarkMode = Color(0xFF30D158) // Official iOS Dark systemGreen (true stock-chart green)
val AppleRedDarkMode = Color(0xFFFF453A) // Official iOS Dark systemRed
val AppleAmberDarkMode = Color(0xFFFF9F0A) // Official iOS Dark systemOrange
val AppleYellowDark = Color(0xFFFFD60A)
val AppleIndigoDark = Color(0xFF706EFF)
val ApplePurpleDark = Color(0xFFBF5AF2) // Official Apple systemPurple (Dark)
val AppleTealDark = Color(0xFF5AC8FA)
val AppleMintDark = Color(0xFF63E6E2)
val ApplePinkDark = Color(0xFFFF375F)

// --- Dark Mode Surface Hierarchy (Stepped OLED Elevation + Anti-Halation Inks) ---
val AmoledBlackBg = Color(0xFF000000) // Level 0: Official iOS Dark systemBackground
val AppleAtmosphereTopDark = Color(0xFF000000) // Pure OLED black canvas top
val AmoledCardSurface = Color(0xFF1C1C1E) // Level 1: Official iOS Dark secondarySystemGroupedBackground
val AmoledElevatedSurface = Color(0xFF2C2C2E) // Level 2: Official iOS Dark tertiarySystemGroupedBackground
val AmoledPillSurface = Color(0xFF2C2C2E) // Level 2 neutral dark pill fill
val AmoledCardBorder = Color(0xFF2C2C2E) // Official iOS Dark subtle card border
val AmoledHairline = Color(0xFF3A3A3C) // Level 3: Official iOS Dark separator hairline
val AppleSheetDarkBg = Color(0xFF121214) // Authentic iOS Dark modal sheet base

val AppleSystemFillDark = Color(0x3D787880)
val AppleSecondarySystemFillDark = Color(0x2E787880)
val AppleTertiarySystemFillDark = Color(0x1F767680)

val DarkInkPrimary = Color(0xFFF5F5F7) // Apple anti-halation primary white
val DarkInkSecondary = Color(0xFFD1D1D6) // Apple secondary label (Dark)
val DarkInkMuted = Color(0xFF8E8E93) // Apple systemGray
val DarkInkSubtle = Color(0xFF8E8E93) // Apple systemGray

val DarkGreenSoft = Color(0x2630D158) // 15% Apple systemGreen tint
val DarkGreenText = Color(0xFF30D158)
val DarkRedSoft = Color(0x26FF453A) // 15% Apple systemRed tint
val DarkRedText = Color(0xFFFF6961) // Apple accessible chart-red text (Dark, >= 4.5:1 WCAG AA on DarkRedSoft)
val DarkAmberSoft = Color(0x26FF9F0A) // 15% Apple systemOrange tint
val DarkAmberText = Color(0xFFFF9F0A) // Vivid Apple systemOrange text (Dark)
val DarkGoldCardBg = Color(0xFF1F1C14)
val DarkGoldCardBorder = Color(0xFF6B5522)

// TimesFM Semantic Tinted Risk / Target Cards (Apple HIG Translucent Tints)
val TimesFmDownsideBg = Color(0x26FF453A)
val TimesFmDownsideBorder = Color(0x47FF6961)
val TimesFmDownsideTitle = Color(0xFFFF6961)
val TimesFmUpsideBg = Color(0x2630D158)
val TimesFmUpsideBorder = Color(0x4D30D158)
val TimesFmUpsideTitle = Color(0xFF30D158)

// Backwards-compatible aliases
val DarkGroupedBg = AmoledBlackBg
val DarkCardSurface = AmoledCardSurface
val DarkElevatedSurface = AmoledElevatedSurface

// Institutional Pro Candlestick Chart Palette (Apple Stocks Dark Surface)
val ProChartContainerBg = Color(0xFF141416)
val ProChartSurface = Color(0xFF1C1C1E)
val ProChartBorder = Color(0xFF333336)
val ProChartGrid = Color(0xFF262629)
val ProChartAxisText = Color(0xFFAEAEB2)
val ProChartCrosshair = Color(0xFF0A84FF)
val ProChartBullish = Color(0xFF30D158)
val ProChartBearish = Color(0xFFFF453A)
val ProChartTooltipBg = Color(0xF51C1C1E)
val ProChartTextPrimary = Color(0xFFF5F5F7)
val ProChartPillText = Color(0xFFF5F5F7)
val ProChartSegmentTrack = Color(0xFF1C1C1E)
val ProChartSegmentActive = Color(0xFF0A84FF)
val ProChartRsiLine = Color(0xFFBF5AF2)
