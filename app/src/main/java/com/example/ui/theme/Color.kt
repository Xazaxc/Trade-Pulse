package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// ============================================================================
// Official Apple Human Interface Guidelines (iOS 18 / WWDC25) System Palette
// ============================================================================

// --- Light Mode System Accent Colors (Apple HIG Daylight Comfort) ---
val AppleSystemBlue = Color(0xFF007AFF)
val AppleBlueBright = Color(0xFF1A8CFF)
val AppleBlueDeep = Color(0xFF004294)
val AppleBlueSoft = Color(0xFFEAF2FF)
val AppleBlueTint = Color(0x22007AFF) // 13% Apple HIG tinted fill

val AppleGreen = Color(0xFF34C759) // Official iOS Light systemGreen
val AppleGreenDark = Color(0xFF0F6329)
val AppleGreenSoft = Color(0xFFE7F7ED)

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
val AppleAtmosphereTopLight = Color(0xFFEAEFF7) // Calm morning mist top wash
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

// --- Dark Mode System Accent Colors (Official iOS Dark Mode HIG) ---
val DarkSystemBlue = Color(0xFF0A84FF) // Official iOS Dark systemBlue
val DarkBlueSoft = Color(0x380A84FF) // 22% Apple HIG Dark tinted fill
val DarkBlueOnSoft = Color(0xFF7CC4FF)

val AppleGreenDarkMode = Color(0xFF30D158) // Official iOS Dark systemGreen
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
val AppleAtmosphereTopDark = Color(0xFF081A33)
val AmoledCardSurface = Color(0xFF1C1C1E) // secondarySystemGroupedBackground (Dark)
val AmoledElevatedSurface = Color(0xFF2C2C2E) // tertiarySystemGroupedBackground (Dark)
val AmoledPillSurface = Color(0x3D767680) // tertiarySystemFill (Dark - 24%)
val AmoledCardBorder = Color(0xFF424246) // crisp opaqueSeparator (Dark)
val AmoledHairline = Color(0xAA68686E) // legible hairline separator (Dark)

val AppleSystemFillDark = Color(0x5C787880) // 36%
val AppleSecondarySystemFillDark = Color(0x52787880) // 32%
val AppleTertiarySystemFillDark = Color(0x3D767680) // 24%

val DarkInkPrimary = Color(0xFFFFFFFF) // label (Dark)
val DarkInkSecondary = Color(0xC2EBEBF5) // secondaryLabel (Dark - 76% high legibility)
val DarkInkMuted = Color(0xFFA8A8B0) // elevated systemGray (Dark)
val DarkInkSubtle = Color(0xFF8E8E93) // readable subtle label (Dark, >4.5:1 on black)

val DarkGreenSoft = Color(0x3330D158)
val DarkGreenText = Color(0xFF4ADE80)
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

// Dark / Professional Institutional Candlestick Chart Palette (TradingView Dark Parity)
val ProChartContainerBg = Color(0xFF0D1117)
val ProChartBorder = Color(0xFF2B3548)
val ProChartGrid = Color(0xFF232C3F)
val ProChartAxisText = Color(0xFFA0AEC6)
val ProChartCrosshair = Color(0xFF64B5FF)
val ProChartBullish = Color(0xFF30D158)
val ProChartBearish = Color(0xFFFF453A)
val ProChartTooltipBg = Color(0xF51C1C1E)
val ProChartTextPrimary = Color(0xFFF3F6FC)
val ProChartPillText = Color(0xFF061018)
val ProChartSegmentTrack = Color(0xFF141A26)
val ProChartSegmentActive = Color(0xFF212B3F)
val ProChartRsiLine = Color(0xFFBF5AF2)
