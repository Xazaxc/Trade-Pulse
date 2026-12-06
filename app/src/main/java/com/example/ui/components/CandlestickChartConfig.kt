package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.AppleGreen
import com.example.ui.theme.ApplePurple
import com.example.ui.theme.AppleRed
import com.example.ui.theme.ProChartAxisText
import com.example.ui.theme.ProChartBearish
import com.example.ui.theme.ProChartBorder
import com.example.ui.theme.ProChartBullish
import com.example.ui.theme.ProChartContainerBg
import com.example.ui.theme.ProChartCrosshair
import com.example.ui.theme.ProChartGrid
import com.example.ui.theme.ProChartPillText
import com.example.ui.theme.ProChartRsiLine
import com.example.ui.theme.ProChartSegmentActive
import com.example.ui.theme.ProChartSegmentTrack
import com.example.ui.theme.ProChartTextPrimary
import com.example.ui.theme.ProChartTooltipBg

/**
 * Selectable color themes for [CandlestickChart] candles, volume bars, gridlines, and overlays.
 *
 * - [CLASSIC]: Traditional Green/Red market palette adapting to the host Material 3 color scheme.
 * - [DARK_PROFESSIONAL]: Institutional obsidian desk palette with luminous Cyan-Teal bullish and
 *   Coral-Magenta bearish candles and volume bars.
 */
enum class CandlestickColorTheme {
    CLASSIC,
    DARK_PROFESSIONAL
}

/**
 * Immutable configuration for the Relative Strength Index (RSI) sub-panel rendered below
 * the volume bars in [CandlestickChart].
 *
 * - [enabled]: whether the RSI sub-panel is rendered.
 * - [period]: Wilder smoothing lookback window (default `14`, clamped to `2..100`).
 * - [overboughtThreshold]: upper threshold line & alert zone (default `70f`, clamped safely above oversold).
 * - [oversoldThreshold]: lower threshold line & alert zone (default `30f`, clamped to `5f..45f`).
 * - [panelHeight]: height of the RSI Canvas plot area.
 */
@Immutable
data class CandlestickRsiConfig(
    val enabled: Boolean = true,
    val period: Int = 14,
    val overboughtThreshold: Float = 70f,
    val oversoldThreshold: Float = 30f,
    val panelHeight: Dp = 88.dp
) {
    val safePeriod: Int get() = period.coerceIn(2, 100)
    val safeOversold: Float get() = oversoldThreshold.coerceIn(5f, 45f)
    val safeOverbought: Float get() = overboughtThreshold.coerceIn((safeOversold + 5f).coerceAtMost(95f), 95f)
}

/**
 * Immutable configuration object controlling [CandlestickChart] visual theme, layers, dimensions,
 * RSI oscillator thresholds, and interactive chrome.
 */
@Immutable
data class CandlestickChartConfig(
    val colorTheme: CandlestickColorTheme = CandlestickColorTheme.CLASSIC,
    val showVolume: Boolean = true,
    val showControls: Boolean = true,
    val showOhlcHeader: Boolean = true,
    val showCrosshairTooltip: Boolean = true,
    val showThemeToggle: Boolean = true,
    val chartHeight: Dp = 240.dp,
    val volumeHeight: Dp = 84.dp,
    val rsi: CandlestickRsiConfig = CandlestickRsiConfig()
) {
    /** Returns a copy with [colorTheme] toggled between [CandlestickColorTheme.CLASSIC] and [CandlestickColorTheme.DARK_PROFESSIONAL]. */
    fun toggleColorTheme(): CandlestickChartConfig = copy(
        colorTheme = when (colorTheme) {
            CandlestickColorTheme.CLASSIC -> CandlestickColorTheme.DARK_PROFESSIONAL
            CandlestickColorTheme.DARK_PROFESSIONAL -> CandlestickColorTheme.CLASSIC
        }
    )

    /** Returns a copy with the specified [theme]. */
    fun withColorTheme(theme: CandlestickColorTheme): CandlestickChartConfig = copy(colorTheme = theme)

    /** Returns a copy with RSI sub-panel visibility updated. */
    fun withRsiEnabled(enabled: Boolean): CandlestickChartConfig = copy(rsi = rsi.copy(enabled = enabled))

    /** Returns a copy with updated RSI overbought and oversold threshold levels. */
    fun withRsiThresholds(overbought: Float, oversold: Float): CandlestickChartConfig = copy(
        rsi = rsi.copy(overboughtThreshold = overbought, oversoldThreshold = oversold)
    )

    /** Returns a copy with updated RSI lookback period. */
    fun withRsiPeriod(period: Int): CandlestickChartConfig = copy(rsi = rsi.copy(period = period))

    companion object {
        val Classic = CandlestickChartConfig(colorTheme = CandlestickColorTheme.CLASSIC)
        val DarkProfessional = CandlestickChartConfig(colorTheme = CandlestickColorTheme.DARK_PROFESSIONAL)
    }
}

@Composable
fun rememberCandlestickChartConfig(
    initialConfig: CandlestickChartConfig = CandlestickChartConfig()
): MutableState<CandlestickChartConfig> = remember { mutableStateOf(initialConfig) }

/**
 * Resolves a complete [CandlestickChartStyle] for the chosen [CandlestickColorTheme] so candles,
 * volume bars, gridlines, axis readouts, and floating tooltips remain high-contrast in both themes.
 */
@Composable
fun resolveCandlestickChartStyle(
    colorTheme: CandlestickColorTheme
): CandlestickChartStyle = when (colorTheme) {
    CandlestickColorTheme.CLASSIC -> CandlestickChartDefaults.style(
        bullishColor = AppleGreen,
        bearishColor = AppleRed,
        gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
        axisTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
        crosshairColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
        volumeBullishColor = AppleGreen.copy(alpha = 0.52f),
        volumeBearishColor = AppleRed.copy(alpha = 0.52f),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
        pricePillTextColor = MaterialTheme.colorScheme.onPrimary,
        primaryTextColor = MaterialTheme.colorScheme.onSurface,
        tooltipContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.96f),
        rsiLineColor = ApplePurple,
        rsiOverboughtColor = AppleRed,
        rsiOversoldColor = AppleGreen,
        rsiZoneFillColor = ApplePurple.copy(alpha = 0.08f)
    )

    CandlestickColorTheme.DARK_PROFESSIONAL -> CandlestickChartDefaults.style(
        bullishColor = ProChartBullish,
        bearishColor = ProChartBearish,
        gridColor = ProChartGrid,
        axisTextColor = ProChartAxisText,
        crosshairColor = ProChartCrosshair.copy(alpha = 0.72f),
        volumeBullishColor = ProChartBullish.copy(alpha = 0.58f),
        volumeBearishColor = ProChartBearish.copy(alpha = 0.58f),
        containerColor = ProChartContainerBg,
        borderColor = ProChartBorder,
        pricePillTextColor = ProChartPillText,
        primaryTextColor = ProChartTextPrimary,
        tooltipContainerColor = ProChartTooltipBg,
        rsiLineColor = ProChartRsiLine,
        rsiOverboughtColor = ProChartBearish,
        rsiOversoldColor = ProChartBullish,
        rsiZoneFillColor = ProChartRsiLine.copy(alpha = 0.11f)
    )
}

/**
 * Apple HIG-inspired segmented pill switcher allowing instant toggling between 'Classic'
 * (Green/Red) and 'Dark/Professional' chart themes with 48dp accessible touch targets.
 */
@Composable
internal fun CandlestickThemeToggleBar(
    selectedTheme: CandlestickColorTheme,
    onSelectTheme: (CandlestickColorTheme) -> Unit,
    modifier: Modifier = Modifier
) {
    val isDarkPro = selectedTheme == CandlestickColorTheme.DARK_PROFESSIONAL
    val trackColor = if (isDarkPro) ProChartSegmentTrack else MaterialTheme.colorScheme.surfaceContainerHigh
    val activeBg = if (isDarkPro) ProChartSegmentActive else MaterialTheme.colorScheme.surface
    val activeText = if (isDarkPro) ProChartTextPrimary else MaterialTheme.colorScheme.onSurface
    val inactiveText = if (isDarkPro) ProChartAxisText else MaterialTheme.colorScheme.onSurfaceVariant
    val trackBorder = if (isDarkPro) ProChartBorder else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)

    val toggleCd = stringResource(R.string.candlestick_chart_theme_toggle_cd)
    val classicLabel = stringResource(R.string.candlestick_chart_theme_classic)
    val darkProLabel = stringResource(R.string.candlestick_chart_theme_dark_pro)
    val classicCd = stringResource(R.string.candlestick_chart_theme_classic_cd)
    val darkProCd = stringResource(R.string.candlestick_chart_theme_dark_pro_cd)

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(trackColor)
            .border(1.dp, trackBorder, RoundedCornerShape(12.dp))
            .padding(3.dp)
            .semantics { contentDescription = toggleCd }
            .testTag("candlestick_chart_theme_toggle"),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ThemeSegmentPill(
            label = classicLabel,
            contentDesc = classicCd,
            isSelected = selectedTheme == CandlestickColorTheme.CLASSIC,
            bullishDotColor = AppleGreen,
            bearishDotColor = AppleRed,
            activeBg = activeBg,
            activeText = activeText,
            inactiveText = inactiveText,
            onClick = { onSelectTheme(CandlestickColorTheme.CLASSIC) },
            modifier = Modifier.testTag("candlestick_chart_theme_classic_btn")
        )
        ThemeSegmentPill(
            label = darkProLabel,
            contentDesc = darkProCd,
            isSelected = selectedTheme == CandlestickColorTheme.DARK_PROFESSIONAL,
            bullishDotColor = ProChartBullish,
            bearishDotColor = ProChartBearish,
            activeBg = activeBg,
            activeText = activeText,
            inactiveText = inactiveText,
            onClick = { onSelectTheme(CandlestickColorTheme.DARK_PROFESSIONAL) },
            modifier = Modifier.testTag("candlestick_chart_theme_dark_pro_btn")
        )
    }
}

@Composable
private fun ThemeSegmentPill(
    label: String,
    contentDesc: String,
    isSelected: Boolean,
    bullishDotColor: Color,
    bearishDotColor: Color,
    activeBg: Color,
    activeText: Color,
    inactiveText: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pillShape = RoundedCornerShape(9.dp)
    Row(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(pillShape)
            .background(if (isSelected) activeBg else Color.Transparent)
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .semantics {
                contentDescription = contentDesc
                selected = isSelected
            },
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(bullishDotColor)
            )
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(bearishDotColor)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = if (isSelected) activeText else inactiveText,
            maxLines = 1
        )
    }
}
