package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.R

/**
 * Bundled static 400-weight font families from `res/font/`.
 * Declaring FontWeight.Normal ensures Android's TypefaceAdapter applies consistent
 * synthetic bolding for Medium / SemiBold / Bold / ExtraBold weights across all API levels.
 */
val PlusJakartaSansFamily = FontFamily(
    Font(R.font.plus_jakarta_sans, FontWeight.Normal)
)

val JetBrainsMonoFamily = FontFamily(
    Font(R.font.jetbrains_mono, FontWeight.Normal)
)

/**
 * Apple HIG Tabular Numeric Style:
 * Uses clean proportional sans-serif with OpenType tabular figures ("tnum")
 * so prices, percentages, and technical values align vertically like native iOS Stocks.
 */
val TabularMonoTextStyle = TextStyle(
    fontFamily = PlusJakartaSansFamily,
    fontWeight = FontWeight.SemiBold,
    fontFeatureSettings = "tnum",
    letterSpacing = (-0.23).sp
)

/**
 * Official Apple Human Interface Guidelines (iOS Default Dynamic Type Scale).
 *
 * All sizes use `sp` so Jetpack Compose automatically honors OS-level Dynamic Type /
 * Font Scale accessibility preferences without clipping or hardcoded pixel sizes.
 */
@Immutable
data class AppleHigTypography(
    val largeTitle: TextStyle = TextStyle(
        fontFamily = PlusJakartaSansFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 34.sp,
        lineHeight = 41.sp,
        letterSpacing = 0.37.sp
    ),
    val title1: TextStyle = TextStyle(
        fontFamily = PlusJakartaSansFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = 0.36.sp
    ),
    val title2: TextStyle = TextStyle(
        fontFamily = PlusJakartaSansFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = 0.35.sp
    ),
    val title3: TextStyle = TextStyle(
        fontFamily = PlusJakartaSansFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 25.sp,
        letterSpacing = 0.38.sp
    ),
    val headline: TextStyle = TextStyle(
        fontFamily = PlusJakartaSansFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.43).sp
    ),
    val body: TextStyle = TextStyle(
        fontFamily = PlusJakartaSansFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 17.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.43).sp
    ),
    val callout: TextStyle = TextStyle(
        fontFamily = PlusJakartaSansFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 21.sp,
        letterSpacing = (-0.31).sp
    ),
    val subheadline: TextStyle = TextStyle(
        fontFamily = PlusJakartaSansFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = (-0.23).sp
    ),
    val footnote: TextStyle = TextStyle(
        fontFamily = PlusJakartaSansFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = (-0.08).sp
    ),
    val caption1: TextStyle = TextStyle(
        fontFamily = PlusJakartaSansFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.sp
    ),
    val caption2: TextStyle = TextStyle(
        fontFamily = PlusJakartaSansFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 13.sp,
        letterSpacing = 0.06.sp
    ),
    val tabularNumeric: TextStyle = TabularMonoTextStyle
)

val DefaultAppleTypography = AppleHigTypography()

/**
 * Material 3 Typography mapped 1:1 onto the Apple HIG iOS Dynamic Type hierarchy
 * so standard M3 composables inherit exact Apple optical sizing, leading, and tracking.
 */
val Typography = Typography(
    displayLarge = DefaultAppleTypography.largeTitle,
    displayMedium = DefaultAppleTypography.title1,
    displaySmall = DefaultAppleTypography.title2,
    headlineLarge = DefaultAppleTypography.title1,
    headlineMedium = DefaultAppleTypography.title2,
    headlineSmall = DefaultAppleTypography.title3,
    titleLarge = DefaultAppleTypography.title3,
    titleMedium = DefaultAppleTypography.headline,
    titleSmall = DefaultAppleTypography.subheadline.copy(fontWeight = FontWeight.SemiBold),
    bodyLarge = DefaultAppleTypography.body,
    bodyMedium = DefaultAppleTypography.subheadline,
    bodySmall = DefaultAppleTypography.footnote,
    labelLarge = DefaultAppleTypography.callout.copy(fontWeight = FontWeight.SemiBold),
    labelMedium = DefaultAppleTypography.caption1.copy(fontWeight = FontWeight.SemiBold),
    labelSmall = DefaultAppleTypography.caption2
)
