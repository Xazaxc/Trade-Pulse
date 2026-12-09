package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// ============================================================================
// Official Apple Human Interface Guidelines (iOS 18 / WWDC25) System Palette
// ============================================================================

// --- Light Mode System Accent Colors (Classic Vibrant Apple Blue & Vivid Bright Mint-Green) ---
val AppleSystemBlue = Color(0xFF007AFF) // Official iOS Light systemBlue
val AppleBlueBright = Color(0xFF29A3FF) // Vibrant Apple blue highlight
val AppleBlueDeep = Color(0xFF0055C4) // High-contrast Apple blue ink passing >= 4.5:1 on light tints
val AppleBlueSoft = Color(0xFFE8F2FF) // Crisp clean Apple blue pill/container wash
val AppleBlueTint = Color(0x28007AFF)

val AppleGreen = Color(0xFF4BFF94) // Vivid bright mint green matching LiveTickerTape
val AppleGreenDark = Color(0xFF007D42) // Crisp bright emerald ink passing >= 4.5:1 on AppleGreenSoft
val AppleGreenSoft = Color(0xFFCCFFE1) // Luminous bright mint wash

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
val AppleMintLight = Color(0xFF4BFF94)
val ApplePinkLight = Color(0xFFFF2D55)

// --- Light Mode System Backgrounds, Fills, Labels & Separators (Apple HIG Crisp Grouped Canvas) ---
val AppleSystemBackgroundLight = Color(0xFFF5F9FF)
val AppleSecondarySystemBackgroundLight = Color(0xFFEDF4FF)
val AppleTertiarySystemBackgroundLight = Color(0xFFFFFFFF)

val AppleGroupedBg = Color(0xFFEDF4FF) // Crisp Apple blue-tinted grouped canvas
val AppleAtmosphereTopLight = Color(0xFFD6E9FF) // Clean Apple blue morning atmosphere wash
val AppleCardWhite = Color(0xFFFFFFFF) // Pure crisp elevated card surface
val AppleSubtleInsetLight = Color(0xFFEAF3FF) // Clean subtle Apple-blue nested well surface
val ApplePillLight = Color(0xFFDDEBFF) // Crisp Apple blue-tinted pill background
val AppleGlassSurface = Color(0xEFF5F9FF)
val AppleGlassBorder = Color(0xFFC5DEFA)
val AppleHairline = Color(0xFFC8DFF8) // Clean hairline separator
val AppleOpaqueSeparatorLight = Color(0xFFB0D2F5)

val AppleSystemFillLight = Color(0x28007AFF) // 16% Apple blue fill
val AppleSecondarySystemFillLight = Color(0x1F007AFF) // 12% Apple blue fill
val AppleTertiarySystemFillLight = Color(0x14007AFF) // 8% Apple blue fill

val InkPrimary = Color(0xFF0A1E36) // Crisp deep label (>15:1 AAA contrast)
val InkSecondary = Color(0xFF1F3B5C) // Rich opaque secondary label (>9:1 contrast)
val InkMuted = Color(0xFF3C5C80) // High-contrast crisp muted label (>6.5:1 contrast)
val InkSubtle = Color(0xFF567699) // Balanced caption label

// --- Dark Mode System Accent Colors (Official Apple Dark System Blue & Vivid Mint-Green) ---
val DarkSystemBlue = Color(0xFF0A84FF) // Official iOS Dark systemBlue
val DarkBlueSoft = Color(0x380A84FF) // Crisp 22% Apple blue tinted fill
val DarkBlueOnSoft = Color(0xFF6BB5FF) // Luminous Apple blue text passing >= 4.5:1 on DarkBlueSoft

val AppleGreenDarkMode = Color(0xFF4BFF94) // Vivid bright mint green matching LiveTickerTape
val AppleRedDarkMode = Color(0xFFFF453A) // Official iOS Dark systemRed
val AppleAmberDarkMode = Color(0xFFFF9F0A) // Official iOS Dark systemOrange
val AppleYellowDark = Color(0xFFFFD60A)
val AppleIndigoDark = Color(0xFF706EFF)
val ApplePurpleDark = Color(0xFFC973FF)
val AppleTealDark = Color(0xFF5AC8FA)
val AppleMintDark = Color(0xFF4BFF94)
val ApplePinkDark = Color(0xFFFF375F)

// --- Dark Mode Surface Hierarchy (Deep Midnight Blue-Slate & Elevated Glass) ---
val AmoledBlackBg = Color(0xFF050A14) // Crisp deep midnight canvas
val AppleAtmosphereTopDark = Color(0xFF102C52) // Rich Apple blue atmosphere glow at top
val AmoledCardSurface = Color(0xFF111C2E) // Clean slate-blue card surface
val AmoledElevatedSurface = Color(0xFF182842) // Crisp elevated inset surface
val AmoledPillSurface = Color(0x380A84FF) // Translucent Apple blue pill fill
val AmoledCardBorder = Color(0xFF284773) // Crisp Apple-blue hairline border
val AmoledHairline = Color(0xAA3F6CA8) // Legible hairline separator

val AppleSystemFillDark = Color(0x470A84FF)
val AppleSecondarySystemFillDark = Color(0x380A84FF)
val AppleTertiarySystemFillDark = Color(0x280A84FF)

val DarkInkPrimary = Color(0xFFFFFFFF) // label (Dark)
val DarkInkSecondary = Color(0xFFE6F1FF) // Crisp secondaryLabel
val DarkInkMuted = Color(0xFFB3CCE8) // Elevated crisp muted label (Dark)
val DarkInkSubtle = Color(0xFF8CAED6) // Readable subtle label (Dark)

val DarkGreenSoft = Color(0x424BFF94)
val DarkGreenText = Color(0xFF5EFFA2)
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

// Institutional Candlestick Chart Palette (Vibrant Apple Blue & Neon Mint)
val ProChartContainerBg = Color(0xFF0C223D)
val ProChartBorder = Color(0xFF29A3FF)
val ProChartGrid = Color(0xFF1E4470)
val ProChartAxisText = Color(0xFFCCE4FF)
val ProChartCrosshair = Color(0xFF38ACFF)
val ProChartBullish = Color(0xFF4BFF94)
val ProChartBearish = Color(0xFFFF4D42)
val ProChartTooltipBg = Color(0xF5122D4F)
val ProChartTextPrimary = Color(0xFFF5FAFF)
val ProChartPillText = Color(0xFF042214)
val ProChartSegmentTrack = Color(0xFF143359)
val ProChartSegmentActive = Color(0xFF0A84FF)
val ProChartRsiLine = Color(0xFFC084FC)
