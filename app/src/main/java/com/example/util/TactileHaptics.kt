package com.example.util

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView

/**
 * Apple Taptic Engine-inspired haptic feedback controller backed by Android's
 * native [HapticFeedbackConstants]. Uses API-level guards so every tactile
 * gesture degrades cleanly down to minSdk 24 while using crisp modern waveforms
 * on Android 11+ (API 30) and Android 14+ (API 34).
 */
@Immutable
class TactileHaptics(private val view: View) {

    /** Crisp light impact for tapping dashboard cards, market rows, and primary buttons. */
    fun tap() {
        view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
    }

    /** Ultra-light mechanical detent for slider steps, chart scrubbing, and segment/tab ticks. */
    fun selectionTick() {
        val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            HapticFeedbackConstants.SEGMENT_FREQUENT_TICK
        } else {
            HapticFeedbackConstants.CLOCK_TICK
        }
        view.performHapticFeedback(constant)
    }

    /** Distinct toggle pulse for switches, live feed toggles, and watchlist bookmarks. */
    fun toggle(enabled: Boolean) {
        val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            if (enabled) HapticFeedbackConstants.TOGGLE_ON else HapticFeedbackConstants.TOGGLE_OFF
        } else {
            if (enabled) HapticFeedbackConstants.CONTEXT_CLICK else HapticFeedbackConstants.CLOCK_TICK
        }
        view.performHapticFeedback(constant)
    }

    /** Tactile pull-to-refresh activation detent when crossing the refresh threshold. */
    fun refreshTrigger() {
        val constant = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE ->
                HapticFeedbackConstants.GESTURE_THRESHOLD_ACTIVATE
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R ->
                HapticFeedbackConstants.GESTURE_START
            else -> HapticFeedbackConstants.VIRTUAL_KEY
        }
        view.performHapticFeedback(constant)
    }

    /** Satisfying confirmation pulse after refresh completion, saving a holding, or auto-fill. */
    fun confirm() {
        val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.CONFIRM
        } else {
            HapticFeedbackConstants.CONTEXT_CLICK
        }
        view.performHapticFeedback(constant)
    }

    /** Spring-like medium impact for bouncy gauges, expanding charts, or grabbing the Liquid Glass dock. */
    fun bounceImpact() {
        val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.GESTURE_START
        } else {
            HapticFeedbackConstants.VIRTUAL_KEY
        }
        view.performHapticFeedback(constant)
    }

    /** Distinct tactile thud for destructive actions like deleting a portfolio position. */
    fun destructive() {
        val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.REJECT
        } else {
            HapticFeedbackConstants.LONG_PRESS
        }
        view.performHapticFeedback(constant)
    }
}

@Composable
fun rememberTactileHaptics(): TactileHaptics {
    val view = LocalView.current
    return remember(view) { TactileHaptics(view) }
}

/**
 * Emits a subtle [TactileHaptics.confirm] pulse when a pull-to-refresh cycle transitions
 * from active refreshing back to idle, giving tactile closure when fresh market data lands.
 */
@Composable
fun PullToRefreshHapticEffect(
    isRefreshing: Boolean,
    haptics: TactileHaptics = rememberTactileHaptics()
) {
    var wasRefreshing by remember { mutableStateOf(false) }
    LaunchedEffect(isRefreshing) {
        if (wasRefreshing && !isRefreshing) {
            haptics.confirm()
        }
        wasRefreshing = isRefreshing
    }
}
