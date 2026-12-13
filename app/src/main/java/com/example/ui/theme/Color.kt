package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// ============================================================================
// Official Apple Human Interface Guidelines (iOS 18 / WWDC25) System Palette
// ============================================================================

// --- Light Mode System Accent Colors (Classic Rich Apple Blue & True Stock-Chart Green) ---
val AppleSystemBlue = Color(0xFF007AFF) // Official iOS Light systemBlue
val AppleBlueBright = Color(0xFF0055D4) // Rich deep Apple blue pairing
val AppleBlueDeep = Color(0xFF004FC4) // High-contrast Apple blue ink passing >= 4.5:1 on light tints
val AppleBlueSoft = Color(0xFFEBF3FF) // Subtle clean Apple blue pill/container wash
val AppleBlueTint = Color(0x24007AFF)

val AppleGreen = Color(0xFF34C759) // Official iOS Light systemGreen (true rich stock-chart green)
val AppleGreenDark = Color(0xFF1F7A36) // Deep chart-green ink passing >= 5.2:1 on AppleGreenSoft & white
val AppleGreenSoft = Color(0xFFE6F7EC) // Clean subtle Apple green pill wash

val AppleRed = Color(0xFFFF3B30) // Official iOS Light systemRed
val AppleRedDark = Color(0xFFAD1A1A)
val AppleRedSoft = Color(0xFFFDECEB)

val AppleAmber = Color(0xFFFF9500) // Official iOS Light systemOrange
val AppleAmberDark = Color(0xFF753400)
val AppleAmberSoft = Color(0xFFFEF4E2)

val AppleYellowLight = Color(0xFFFFCC00)
val AppleIndigoLight = Color(0xFF5856D6)
val ApplePurple = Color(0xFFAF52DE) // Official iOS Light systemPurple
val AppleTealLight = Color(0xFF30B0C7)
val AppleMintLight = Color(0xFF00C7BE)
val ApplePinkLight = Color(0xFFFF2D55)

// --- Light Mode System Backgrounds, Fills, Labels & Separators (Official Apple HIG Neutral Grouped Canvas) ---
val AppleSystemBackgroundLight = Color(0xFFFFFFFF)
val AppleSecondarySystemBackgroundLight = Color(0xFFF2F2F7)
val AppleTertiarySystemBackgroundLight = Color(0xFFFFFFFF)

val AppleGroupedBg = Color(0xFFF2F2F7) // Official iOS Light systemGroupedBackground
val AppleAtmosphereTopLight = Color(0xFFF2F2F7) // Pure neutral Apple Light canvas top
val AppleCardWhite = Color(0xFFFFFFFF) // Pure crisp elevated card surface
val AppleSubtleInsetLight = Color(0xFFF2F2F7) // Clean neutral inset well surface
val ApplePillLight = Color(0xFFE5E5EA) // Official iOS Light systemGray5 pill background
val AppleGlassSurface = Color(0xF2FFFFFF)
val AppleGlassBorder = Color(0xFFD1D1D6)
val AppleHairline = Color(0xFFE5E5EA) // Official iOS neutral hairline separator
val AppleOpaqueSeparatorLight = Color(0xFFC6C6C8)

val AppleSystemFillLight = Color(0x1F787880) // Official iOS Light systemFill
val AppleSecondarySystemFillLight = Color(0x16787880) // Official iOS Light secondarySystemFill
val AppleTertiarySystemFillLight = Color(0x10767680) // Official iOS Light tertiarySystemFill

val InkPrimary = Color(0xFF000000) // Official iOS label (>18:1 AAA contrast)
val InkSecondary = Color(0xFF3C3C43) // Official iOS secondaryLabel (>9:1 contrast)
val InkMuted = Color(0xFF636366) // Official iOS systemGray2 (>5.7:1 contrast)
val InkSubtle = Color(0xFF8E8E93) // Official iOS systemGray

// --- Dark Mode System Accent Colors (Official Apple Dark System Blue & True Stock-Chart Green) ---
val DarkSystemBlue = Color(0xFF0A84FF) // Official iOS Dark systemBlue
val DarkBlueSoft = Color(0x330A84FF) // Crisp 20% Apple blue tinted fill
val DarkBlueOnSoft = Color(0xFF64B5FF) // Luminous Apple blue text passing >= 4.5:1 on DarkBlueSoft

val AppleGreenDarkMode = Color(0xFF30D158) // Official iOS Dark systemGreen (true stock-chart green)
val AppleRedDarkMode = Color(0xFFFF453A) // Official iOS Dark systemRed
val AppleAmberDarkMode = Color(0xFFFF9F0A) // Official iOS Dark systemOrange
val AppleYellowDark = Color(0xFFFFD60A)
val AppleIndigoDark = Color(0xFF706EFF)
val ApplePurpleDark = Color(0xFFC973FF)
val AppleTealDark = Color(0xFF5AC8FA)
val AppleMintDark = Color(0xFF63E6E2)
val ApplePinkDark = Color(0xFFFF375F)

// --- Dark Mode Surface Hierarchy (Pure AMOLED Black & Official iOS Charcoal Elevations) ---
val AmoledBlackBg = Color(0xFF000000) // Pure AMOLED black canvas
val AppleAtmosphereTopDark = Color(0xFF000000) // Pure AMOLED black top (no navy glow)
val AmoledCardSurface = Color(0xFF1C1C1E) // Official iOS Dark secondarySystemGroupedBackground
val AmoledElevatedSurface = Color(0xFF2C2C2E) // Official iOS Dark tertiarySystemGroupedBackground
val AmoledPillSurface = Color(0xFF2C2C2E) // Clean neutral dark pill fill
val AmoledCardBorder = Color(0xFF2C2C2E) // Crisp neutral dark hairline border
val AmoledHairline = Color(0xFF38383A) // Official iOS Dark separator

val AppleSystemFillDark = Color(0x3D787880)
val AppleSecondarySystemFillDark = Color(0x2E787880)
val AppleTertiarySystemFillDark = Color(0x1F767680)

val DarkInkPrimary = Color(0xFFFFFFFF) // Official iOS Dark label
val DarkInkSecondary = Color(0xFFEBEBF5) // Official iOS Dark secondaryLabel
val DarkInkMuted = Color(0xFFAEAEB2) // Official iOS Dark systemGray2
val DarkInkSubtle = Color(0xFF8E8E93) // Official iOS Dark systemGray

val DarkGreenSoft = Color(0x2E30D158)
val DarkGreenText = Color(0xFF30D158)
val DarkRedSoft = Color(0x38FF453A)
val DarkRedText = Color(0xFFFF6E66)
val DarkAmberSoft = Color(0x38FF9F0A)
val DarkAmberText = Color(0xFFFFBD59)
val DarkGoldCardBg = Color(0xFF1C1910)
val DarkGoldCardBorder = Color(0xFF6B5018)

// Backwards-compatible aliases
val DarkGroupedBg = AmoledBlackBg
val DarkCardSurface = AmoledCardSurface
val DarkElevatedSurface = AmoledElevatedSurface

// Institutional Candlestick Chart Palette (Pure Obsidian Black — Zero Blue Cast)
val ProChartContainerBg = Color(0xFF0A0A0C)
val ProChartBorder = Color(0xFF2C2C2E)
val ProChartGrid = Color(0xFF1F1F23)
val ProChartAxisText = Color(0xFFAEAEB2)
val ProChartCrosshair = Color(0xFF0A84FF)
val ProChartBullish = Color(0xFF30D158)
val ProChartBearish = Color(0xFFFF4D42)
val ProChartTooltipBg = Color(0xF51C1C1E)
val ProChartTextPrimary = Color(0xFFFFFFFF)
val ProChartPillText = Color(0xFFFFFFFF)
val ProChartSegmentTrack = Color(0xFF1C1C1E)
val ProChartSegmentActive = Color(0xFF0A84FF)
val ProChartRsiLine = Color(0xFFC084FC)
