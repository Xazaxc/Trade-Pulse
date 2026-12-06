package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.example.ui.theme.AppleGreen
import com.example.ui.theme.AppleRed
import com.example.ui.theme.TradePulseColors
import kotlin.math.abs

/**
 * Represents a live price tick flash animation:
 * - [direction]: `+1` = price ticked UP (green flash), `-1` = price ticked DOWN (red flash), `0` = idle
 * - [intensity]: smoothly decays from `1f` -> `0f` over ~750ms on every real-time price tick
 */
@Stable
data class LiveTickFlashState(
    val direction: Int = 0,
    val intensity: Float = 0f
) {
    val isActive: Boolean get() = direction != 0 && intensity > 0.01f

    fun accentColor(): Color = Color.Transparent

    fun highlightFillColor(isDark: Boolean): Color = Color.Transparent

    fun priceTextColor(baseColor: Color, tpColors: TradePulseColors): Color = baseColor

    fun borderFlashColor(isDark: Boolean): Color? = null
}

/**
 * Observes [price] for [symbolKey] and triggers a crisp TradingView / Apple Stocks style
 * red or green tick flash whenever the real-time price updates.
 */
@Composable
fun rememberLivePriceTickFlash(
    price: Double?,
    symbolKey: String
): LiveTickFlashState {
    var previousPrice by remember(symbolKey) { mutableStateOf<Double?>(null) }
    var flashDirection by remember(symbolKey) { mutableIntStateOf(0) }
    val flashAnim = remember(symbolKey) { Animatable(0f) }

    LaunchedEffect(symbolKey, price) {
        if (price == null || !price.isFinite() || price <= 0.0) return@LaunchedEffect
        val prev = previousPrice
        previousPrice = price
        if (prev != null && abs(price - prev) > 1e-9) {
            flashDirection = if (price > prev) 1 else -1
            flashAnim.snapTo(1f)
            flashAnim.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 760, easing = FastOutSlowInEasing)
            )
        }
    }

    return LiveTickFlashState(
        direction = flashDirection,
        intensity = flashAnim.value
    )
}
