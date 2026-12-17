package com.example.util

import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.PowerManager
import android.view.Display
import android.view.FrameMetrics
import android.view.Window
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Immutable
import com.example.domain.AppWideTrafficAndLagSelfHealer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * User-selectable or automatic display refresh-rate policy.
 */
enum class DisplayRefreshRatePreference(
    val labelId: String,
    val labelEn: String
) {
    ADAPTIVE("Adaptif (Auto Hz)", "Adaptive (Auto Hz)"),
    HIGH_MAX("Maksimal (High Hz)", "Maximum (High Hz)"),
    STANDARD_60HZ("Hemat (60Hz)", "Battery (60Hz)")
}

/**
 * Pure, testable value representation of an Android [Display.Mode] for mode-selection algorithms.
 */
data class DisplayModeCandidate(
    val modeId: Int,
    val physicalWidth: Int,
    val physicalHeight: Int,
    val refreshRateHz: Float
)

/**
 * Live immutable snapshot of the device's display refresh-rate capabilities and active frame budget.
 */
@Immutable
data class DisplayRefreshRateState(
    val activeRefreshRateHz: Float = 60f,
    val maxSupportedRefreshRateHz: Float = 60f,
    val supportedRefreshRatesHz: List<Int> = listOf(60),
    val frameBudgetMs: Double = 1000.0 / 60.0,
    val isHighRefreshRateSupported: Boolean = false,
    val isAdaptiveArrEnabled: Boolean = false,
    val isPowerSaveMode: Boolean = false,
    val preference: DisplayRefreshRatePreference = DisplayRefreshRatePreference.ADAPTIVE
) {
    val activeRefreshRateInt: Int
        get() = activeRefreshRateHz.roundToInt().coerceIn(30, 240)

    val maxSupportedRefreshRateInt: Int
        get() = maxSupportedRefreshRateHz.roundToInt().coerceIn(60, 240)
}

/**
 * Adaptive Display Refresh Rate Controller (60Hz / 90Hz / 120Hz / 144Hz + Android 15+ LTPO ARR).
 *
 * Responsibilities:
 * 1. Discovers all hardware [Display.Mode]s matching the active physical resolution so screen
 *    resolution is never altered while enabling high refresh rate (90/120/144Hz).
 * 2. On Android 15+ (API 35+), enables official Adaptive Refresh Rate (`isFrameRatePowerSavingsBalanced`)
 *    and touch-boost (`frameRateBoostOnTouchEnabled`) so scrolling ramps smoothly to peak Hz while
 *    static screens save battery on LTPO panels.
 * 3. On Android 7–14 (API 24–34), sets `WindowManager.LayoutParams.preferredDisplayModeId` and
 *    `preferredRefreshRate` to the optimal matching-resolution mode (respecting Power Save Mode).
 * 4. Listens to [DisplayManager.DisplayListener] for live refresh-rate / foldable / Settings changes.
 * 5. Attaches [Window.OnFrameMetricsAvailableListener] (API 24+) on a dedicated background thread to
 *    measure genuine frame render duration (`TOTAL_DURATION` minus idle wait), feeding accurate
 *    frame telemetry into [AppWideTrafficAndLagSelfHealer] without LTPO false-freeze triggers.
 */
object DisplayRefreshRateController {

    private val _state = MutableStateFlow(DisplayRefreshRateState())
    val state: StateFlow<DisplayRefreshRateState> = _state.asStateFlow()

    @Volatile private var currentPreference: DisplayRefreshRatePreference = DisplayRefreshRatePreference.ADAPTIVE

    private var boundActivity: ComponentActivity? = null
    private var displayManager: DisplayManager? = null
    private var displayListener: DisplayManager.DisplayListener? = null
    private var frameMetricsListener: Window.OnFrameMetricsAvailableListener? = null
    private var metricsThread: HandlerThread? = null
    private var metricsHandler: Handler? = null
    private var pendingAttachRunnable: Runnable? = null
    private var pendingResumeRunnable: Runnable? = null

    /**
     * Pure, deterministic display mode selection algorithm:
     * Filters candidates strictly to the active physical resolution (`activeWidth x activeHeight`),
     * guards against non-finite / abnormal refresh rates, respects Power Saver mode, and chooses
     * the optimal mode for [preference].
     */
    fun selectBestDisplayMode(
        candidates: List<DisplayModeCandidate>,
        activeWidth: Int,
        activeHeight: Int,
        preference: DisplayRefreshRatePreference,
        isPowerSaveMode: Boolean
    ): DisplayModeCandidate? {
        if (candidates.isEmpty()) return null
        val sameResolution = candidates.filter { c ->
            c.physicalWidth == activeWidth &&
                c.physicalHeight == activeHeight &&
                c.refreshRateHz.isFinite() &&
                c.refreshRateHz in 24f..240f
        }
        val pool = if (sameResolution.isNotEmpty()) sameResolution else {
            candidates.filter { it.refreshRateHz.isFinite() && it.refreshRateHz in 24f..240f }
        }
        if (pool.isEmpty()) return null

        val effectivePref = if (isPowerSaveMode && preference != DisplayRefreshRatePreference.HIGH_MAX) {
            DisplayRefreshRatePreference.STANDARD_60HZ
        } else {
            preference
        }

        return when (effectivePref) {
            DisplayRefreshRatePreference.STANDARD_60HZ -> {
                // Pick the mode closest to 60Hz (preferring <= 62Hz)
                pool.minByOrNull { abs(it.refreshRateHz - 60f) }
            }
            DisplayRefreshRatePreference.ADAPTIVE,
            DisplayRefreshRatePreference.HIGH_MAX -> {
                // Pick the highest refresh rate available at the native physical resolution (capped at 144Hz+)
                pool.maxByOrNull { it.refreshRateHz }
            }
        }
    }

    /**
     * Computes the exact frame budget in milliseconds for a given display refresh rate.
     */
    fun frameBudgetMsFor(refreshRateHz: Float): Double {
        val safeHz = if (refreshRateHz.isFinite()) refreshRateHz.coerceIn(30f, 240f) else 60f
        return 1000.0 / safeHz.toDouble()
    }

    fun setPreference(preference: DisplayRefreshRatePreference) {
        currentPreference = preference
        val act = boundActivity ?: return
        if (Looper.myLooper() == Looper.getMainLooper()) {
            applyRefreshRatePolicy(act)
        } else {
            act.runOnUiThread {
                boundActivity?.let { applyRefreshRatePolicy(it) }
            }
        }
    }

    fun attach(activity: ComponentActivity) {
        boundActivity = activity
        val decor = activity.window?.decorView
        pendingAttachRunnable?.let { runnable -> decor?.removeCallbacks(runnable) }
        val runnable = Runnable {
            if (boundActivity === activity && !activity.isFinishing && !activity.isDestroyed) {
                applyRefreshRatePolicy(activity)
                registerDisplayListener(activity)
                attachFrameMetricsListener(activity)
            }
        }
        pendingAttachRunnable = runnable
        if (decor != null) {
            // Post well past Frame 1 SurfaceSyncGroup (wmsSync-VRI / VRI) so ARR / mode negotiation
            // never triggers a synchronous WindowManager relayout during startup.
            decor.postDelayed(runnable, 380L)
        } else {
            runnable.run()
        }
    }

    fun onResume(activity: ComponentActivity) {
        if (boundActivity !== activity) {
            boundActivity = activity
        }
        val decor = activity.window?.decorView
        pendingResumeRunnable?.let { runnable -> decor?.removeCallbacks(runnable) }
        val runnable = Runnable {
            if (boundActivity === activity && !activity.isFinishing && !activity.isDestroyed) {
                applyRefreshRatePolicy(activity)
            }
        }
        pendingResumeRunnable = runnable
        if (decor != null) {
            decor.postDelayed(runnable, 420L)
        } else {
            runnable.run()
        }
    }

    fun detach(activity: ComponentActivity) {
        if (boundActivity !== activity) return
        val decor = activity.window?.decorView
        pendingAttachRunnable?.let { decor?.removeCallbacks(it) }
        pendingResumeRunnable?.let { decor?.removeCallbacks(it) }
        pendingAttachRunnable = null
        pendingResumeRunnable = null
        detachFrameMetricsListener(activity)
        unregisterDisplayListener()
        boundActivity = null
    }

    private fun resolveActiveDisplay(activity: ComponentActivity): Display? {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                activity.display
            } else {
                @Suppress("DEPRECATION")
                activity.windowManager?.defaultDisplay
            }
        }.getOrNull()
    }

    private fun applyRefreshRatePolicy(activity: ComponentActivity) {
        runCatching {
            val window = activity.window ?: return
            val display = resolveActiveDisplay(activity)
            val powerManager = activity.getSystemService(Context.POWER_SERVICE) as? PowerManager
            val isPowerSave = powerManager?.isPowerSaveMode == true

            val currentMode = display?.mode
            val activeWidth = currentMode?.physicalWidth ?: 0
            val activeHeight = currentMode?.physicalHeight ?: 0
            val activeHz = (currentMode?.refreshRate ?: display?.refreshRate ?: 60f)
                .takeIf { it.isFinite() && it in 24f..240f } ?: 60f

            val rawModes = runCatching { display?.supportedModes?.toList().orEmpty() }.getOrDefault(emptyList())
            val candidates = rawModes.map { mode ->
                DisplayModeCandidate(
                    modeId = mode.modeId,
                    physicalWidth = mode.physicalWidth,
                    physicalHeight = mode.physicalHeight,
                    refreshRateHz = mode.refreshRate
                )
            }

            val sameResRates = candidates
                .filter { (activeWidth == 0 || it.physicalWidth == activeWidth) && (activeHeight == 0 || it.physicalHeight == activeHeight) }
                .map { it.refreshRateHz.roundToInt().coerceIn(30, 240) }
                .distinct()
                .sorted()
                .ifEmpty { listOf(activeHz.roundToInt().coerceIn(30, 240)) }

            val maxSupportedHz = candidates
                .filter { (activeWidth == 0 || it.physicalWidth == activeWidth) && (activeHeight == 0 || it.physicalHeight == activeHeight) }
                .maxOfOrNull { it.refreshRateHz }
                ?.takeIf { it.isFinite() && it >= 30f }
                ?: activeHz

            val pref = currentPreference
            var arrEnabled = false
            val targetMode = selectBestDisplayMode(
                candidates = candidates,
                activeWidth = activeWidth,
                activeHeight = activeHeight,
                preference = pref,
                isPowerSaveMode = isPowerSave
            )

            val lp = window.attributes
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                // Android 15+ Adaptive Refresh Rate (ARR) & Touch Boost
                when {
                    pref == DisplayRefreshRatePreference.ADAPTIVE && !isPowerSave -> {
                        arrEnabled = true
                        runCatching {
                            if (!window.isFrameRatePowerSavingsBalanced) {
                                window.isFrameRatePowerSavingsBalanced = true
                            }
                            if (!window.frameRateBoostOnTouchEnabled) {
                                window.frameRateBoostOnTouchEnabled = true
                            }
                        }
                        // Only mutate window.attributes when values actually differ to avoid triggering
                        // unnecessary WindowManager SurfaceSyncGroup relayout transactions on startup.
                        if (lp != null && (lp.preferredDisplayModeId != 0 || abs(lp.preferredRefreshRate) > 0.01f)) {
                            lp.preferredDisplayModeId = 0
                            lp.preferredRefreshRate = 0f
                            window.attributes = lp
                        }
                    }
                    pref == DisplayRefreshRatePreference.HIGH_MAX -> {
                        runCatching {
                            if (window.isFrameRatePowerSavingsBalanced) {
                                window.isFrameRatePowerSavingsBalanced = false
                            }
                            if (!window.frameRateBoostOnTouchEnabled) {
                                window.frameRateBoostOnTouchEnabled = true
                            }
                        }
                        if (lp != null && targetMode != null && targetMode.modeId != 0 &&
                            (lp.preferredDisplayModeId != targetMode.modeId ||
                                abs(lp.preferredRefreshRate - targetMode.refreshRateHz) > 0.5f)
                        ) {
                            lp.preferredDisplayModeId = targetMode.modeId
                            lp.preferredRefreshRate = targetMode.refreshRateHz
                            window.attributes = lp
                        }
                    }
                    else -> {
                        runCatching {
                            if (!window.isFrameRatePowerSavingsBalanced) {
                                window.isFrameRatePowerSavingsBalanced = true
                            }
                            if (window.frameRateBoostOnTouchEnabled) {
                                window.frameRateBoostOnTouchEnabled = false
                            }
                        }
                        if (lp != null && targetMode != null && targetMode.modeId != 0 &&
                            (lp.preferredDisplayModeId != targetMode.modeId ||
                                abs(lp.preferredRefreshRate - targetMode.refreshRateHz) > 0.5f)
                        ) {
                            lp.preferredDisplayModeId = targetMode.modeId
                            lp.preferredRefreshRate = targetMode.refreshRateHz
                            window.attributes = lp
                        }
                    }
                }
            } else if (lp != null && targetMode != null && targetMode.modeId != 0) {
                // Android 7..14: explicitly request optimal matching-resolution mode (90/120/144Hz or 60Hz)
                if (lp.preferredDisplayModeId != targetMode.modeId ||
                    abs(lp.preferredRefreshRate - targetMode.refreshRateHz) > 0.5f
                ) {
                    lp.preferredDisplayModeId = targetMode.modeId
                    lp.preferredRefreshRate = targetMode.refreshRateHz
                    window.attributes = lp
                }
            }

            // Effective active Hz: when ARR is active or targetMode requested, use current hardware mode or target
            val effectiveHz = when {
                arrEnabled -> maxSupportedHz.coerceAtLeast(activeHz)
                targetMode != null -> targetMode.refreshRateHz
                else -> activeHz
            }.coerceIn(30f, 240f)

            val budgetMs = frameBudgetMsFor(effectiveHz)
            val newState = DisplayRefreshRateState(
                activeRefreshRateHz = effectiveHz,
                maxSupportedRefreshRateHz = maxSupportedHz.coerceAtLeast(effectiveHz),
                supportedRefreshRatesHz = sameResRates,
                frameBudgetMs = budgetMs,
                isHighRefreshRateSupported = maxSupportedHz >= 75f,
                isAdaptiveArrEnabled = arrEnabled,
                isPowerSaveMode = isPowerSave,
                preference = pref
            )
            _state.value = newState
            AppWideTrafficAndLagSelfHealer.updateDisplayRefreshRate(
                activeRefreshRateHz = effectiveHz,
                maxSupportedRefreshRateHz = newState.maxSupportedRefreshRateHz,
                isAdaptiveArrActive = arrEnabled
            )
        }
    }

    private fun registerDisplayListener(activity: ComponentActivity) {
        if (displayListener != null) return
        runCatching {
            val dm = activity.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager ?: return
            val listener = object : DisplayManager.DisplayListener {
                override fun onDisplayAdded(displayId: Int) = Unit
                override fun onDisplayRemoved(displayId: Int) = Unit
                override fun onDisplayChanged(displayId: Int) {
                    val act = boundActivity ?: return
                    val activeId = resolveActiveDisplay(act)?.displayId ?: Display.DEFAULT_DISPLAY
                    if (displayId == activeId) {
                        applyRefreshRatePolicy(act)
                    }
                }
            }
            dm.registerDisplayListener(listener, Handler(Looper.getMainLooper()))
            displayManager = dm
            displayListener = listener
        }
    }

    private fun unregisterDisplayListener() {
        runCatching {
            val dm = displayManager
            val listener = displayListener
            if (dm != null && listener != null) {
                dm.unregisterDisplayListener(listener)
            }
        }
        displayListener = null
        displayManager = null
    }

    /**
     * Measures genuine GPU+UI frame render time via [Window.OnFrameMetricsAvailableListener] on a
     * dedicated background thread (zero UI-thread work and zero false freeze spikes on LTPO idle).
     */
    private fun attachFrameMetricsListener(activity: ComponentActivity) {
        if (frameMetricsListener != null) return
        runCatching {
            val window = activity.window ?: return
            val thread = HandlerThread("TradePulseFrameMetrics").apply { start() }
            val handler = Handler(thread.looper)
            val listener = Window.OnFrameMetricsAvailableListener { _, frameMetrics, _ ->
                if (frameMetrics == null) return@OnFrameMetricsAvailableListener
                val firstDraw = frameMetrics.getMetric(FrameMetrics.FIRST_DRAW_FRAME) == 1L
                if (firstDraw) return@OnFrameMetricsAvailableListener

                // Compute pure active render + sync + draw duration excluding unknown idle wait
                val totalNs = frameMetrics.getMetric(FrameMetrics.TOTAL_DURATION)
                val unknownDelayNs = frameMetrics.getMetric(FrameMetrics.UNKNOWN_DELAY_DURATION).coerceAtLeast(0L)
                val activeRenderNs = (totalNs - unknownDelayNs).coerceAtLeast(0L)
                val renderMs = activeRenderNs / 1_000_000L
                if (renderMs in 1L..1_500L) {
                    AppWideTrafficAndLagSelfHealer.recordRenderedFrameDurationMs(renderMs)
                }
            }
            window.addOnFrameMetricsAvailableListener(listener, handler)
            metricsThread = thread
            metricsHandler = handler
            frameMetricsListener = listener
            AppWideTrafficAndLagSelfHealer.setFrameMetricsActive(true)
        }
    }

    private fun detachFrameMetricsListener(activity: ComponentActivity) {
        runCatching {
            val listener = frameMetricsListener
            if (listener != null) {
                activity.window?.removeOnFrameMetricsAvailableListener(listener)
            }
        }
        frameMetricsListener = null
        metricsHandler = null
        runCatching { metricsThread?.quitSafely() }
        metricsThread = null
        AppWideTrafficAndLagSelfHealer.setFrameMetricsActive(false)
    }
}
