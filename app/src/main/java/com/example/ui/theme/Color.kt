package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// ============================================================================
// Official Apple Human Interface Guidelines (iOS 18 / WWDC25) System Palette
// ============================================================================

// --- Light Mode System Accent Colors (Vivid Bright Azure & Luminous Emerald) ---
val AppleSystemBlue = Color(0xFF0A84FF)
val AppleBlueBright = Color(0xFF2DA1FF)
val AppleBlueDeep = Color(0xFF006AE6)
val AppleBlueSoft = Color(0xFFF0F7FF)
val AppleBlueTint = Color(0x280A84FF)

val AppleGreen = Color(0xFF00DC64) // Vivid luminous emerald green
val AppleGreenDark = Color(0xFF00803B) // Crisp emerald ink passing WCAG AA on AppleGreenSoft
val AppleGreenSoft = Color(0xFFEAFFF2)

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

// --- Light Mode System Backgrounds, Fills, Labels & Separators (Warm Alabaster & Soft Pearl) ---
val AppleSystemBackgroundLight = Color(0xFFFAFBFD)
val AppleSecondarySystemBackgroundLight = Color(0xFFF2F4F8)
val AppleTertiarySystemBackgroundLight = Color(0xFFFFFFFF)

val AppleGroupedBg = Color(0xFFF2F4F8) // Soothing warm alabaster-slate canvas (anti-glare)
val AppleAtmosphereTopLight = Color(0xFFE7F1FF) // Clean bright morning mist top wash
val AppleCardWhite = Color(0xFFFCFDFF) // Soft pearl elevated card surface
val AppleSubtleInsetLight = Color(0xFFF3F6FA) // Calm nested well & sub-tile surface
val ApplePillLight = Color(0xFFE8EDF5) // Clean opaque pill background
val AppleGlassSurface = Color(0xEBFAFBFD)
val AppleGlassBorder = Color(0xFFE2E8F0)
val AppleHairline = Color(0xFFDCE2EC) // Crisp soft slate separator (Light)
val AppleOpaqueSeparatorLight = Color(0xFFCBD5E1)

val AppleSystemFillLight = Color(0x2E64748B) // 18%
val AppleSecondarySystemFillLight = Color(0x2464748B) // 14%
val AppleTertiarySystemFillLight = Color(0x1A64748B) // 10%

val InkPrimary = Color(0xFF0F172A) // Deep slate navy label (>15:1 AAA contrast, gentler than #000000)
val InkSecondary = Color(0xFF334155) // Rich opaque secondary slate label (>9:1 contrast)
val InkMuted = Color(0xFF475569) // High-contrast legible muted slate (>7:1 contrast)
val InkSubtle = Color(0xFF64748B) // Balanced caption slate

// --- Dark Mode System Accent Colors (Bright Luminous Azure & Emerald) ---
val DarkSystemBlue = Color(0xFF1E96FF) // Bright luminous sky-azure blue
val DarkBlueSoft = Color(0x3D1E96FF) // Crisp 24% bright blue tinted fill
val DarkBlueOnSoft = Color(0xFF70C2FF)

val AppleGreenDarkMode = Color(0xFF28EE78) // Vivid bright emerald green in Dark Mode
val AppleRedDarkMode = Color(0xFFFF453A) // Official iOS Dark systemRed
val AppleAmberDarkMode = Color(0xFFFF9F0A) // Official iOS Dark systemOrange
val AppleYellowDark = Color(0xFFFFD60A)
val AppleIndigoDark = Color(0xFF5E5CE6)
val ApplePurpleDark = Color(0xFFBF5AF2)
val AppleTealDark = Color(0xFF40C8E0)
val AppleMintDark = Color(0xFF63E6E2)
val ApplePinkDark = Color(0xFFFF375F)

// --- Dark Mode Pure Black / Elevated Surface Hierarchy (iOS Dark Mode HIG) ---
val AmoledBlackBg = Color(0xFF000000) // systemGroupedBackground (Dark)
val AppleAtmosphereTopDark = Color(0xFF0C2344)
val AmoledCardSurface = Color(0xFF1C1C1E) // secondarySystemGroupedBackground (Dark)
val AmoledElevatedSurface = Color(0xFF2C2C2E) // tertiarySystemGroupedBackground (Dark)
val AmoledPillSurface = Color(0x3D767680) // tertiarySystemFill (Dark - 24%)
val AmoledCardBorder = Color(0xFF424246) // crisp opaqueSeparator (Dark)
val AmoledHairline = Color(0xAA68686E) // legible hairline separator (Dark)

val AppleSystemFillDark = Color(0x5C787880) // 36%
val AppleSecondarySystemFillDark = Color(0x52787880) // 32%
val AppleTertiarySystemFillDark = Color(0x3D767680) // 24%

val DarkInkPrimary = Color(0xFFFFFFFF) // label (Dark)
val DarkInkSecondary = Color(0xDDEBEBF5) // secondaryLabel (Dark - sharper legibility)
val DarkInkMuted = Color(0xFFB4B4BE) // elevated crisp muted label (Dark)
val DarkInkSubtle = Color(0xFF9898A2) // readable subtle label (Dark)

val DarkGreenSoft = Color(0x3D1EE876)
val DarkGreenText = Color(0xFF4BFF94)
val DarkRedSoft = Color(0x33FF453A)
val DarkRedText = Color(0xFFFF6961)
val DarkAmberSoft = Color(0x33FF9F0A)
val DarkAmberText = Color(0xFFFFB74D)
val DarkGoldCardBg = Color(0xFF1C180E)
val DarkGoldCardBorder = Color(0xFF5A4212)

// Backwards-compatible aliases
val DarkGroupedBg = AmoledBlackBg
val DarkCardSurface = AmoledCardSurface
val DarkElevatedSurface = AmoledElevatedSurface

// Dark / Professional Institutional Candlestick Chart Palette (Vivid & High-Contrast)
val ProChartContainerBg = Color(0xFF081220)
val ProChartBorder = Color(0xFF294A70)
val ProChartGrid = Color(0xFF1C314C)
val ProChartAxisText = Color(0xFFB4C6DF)
val ProChartCrosshair = Color(0xFF38A8FF)
val ProChartBullish = Color(0xFF1EE876)
val ProChartBearish = Color(0xFFFF453A)
val ProChartTooltipBg = Color(0xF5121B28)
val ProChartTextPrimary = Color(0xFFF3F6FC)
val ProChartPillText = Color(0xFF061018)
val ProChartSegmentTrack = Color(0xFF111D2E)
val ProChartSegmentActive = Color(0xFF1C3554)
val ProChartRsiLine = Color(0xFFC084FC)
