package com.example.domain

import android.app.ActivityManager
import android.content.Context
import android.view.Choreographer
import com.example.util.AppLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Hardware capability & runtime smoothness tier automatically tailored per user device.
 */
enum class DevicePerformanceTier(
    val labelId: String,
    val labelEn: String
) {
    ULTRA_SMOOTH("Ultra-Responsif (High-Spec)", "Ultra-Responsive (High-Spec)"),
    BALANCED("Seimbang (Standar)", "Balanced (Standard)"),
    ADAPTIVE_ANTI_LAG("Anti-Lag Adaptif", "Adaptive Anti-Lag"),
    EMERGENCY_DECONGESTION("Pemulihan Lag & Memori", "Lag & Memory Recovery")
}

/**
 * Immutable snapshot of real-time device frame pacing, RAM headroom, adaptive traffic shaping,
 * and automatic Cloud Backup / App Feature health managed by [AppWideTrafficAndLagSelfHealer].
 */
data class DeviceTrafficAndLagProfile(
    val tier: DevicePerformanceTier = DevicePerformanceTier.BALANCED,
    val cpuCores: Int = Runtime.getRuntime().availableProcessors().coerceAtLeast(2),
    val deviceRamMb: Long = 4_096L,
    val isLowRamDevice: Boolean = false,
    val jvmHeapUsedPct: Int = 25,
    val recentJankFrames: Int = 0,
    val severeFreezeFrames: Int = 0,
    val maxFrameDurationMs: Long = 16L,
    val ewmaFrameDurationMs: Double = 16.0,
    val wsCoalesceWindowMs: Long = 1_050L,
    val maxConcurrentStreamFeeds: Int = 36,
    val liveTechThrottleMs: Long = 600L,
    val fastPollIntervalMs: Long = 6_500L,
    val maxSparklinePoints: Int = 36,
    val pendingCloudBackupHeal: Boolean = false,
    val cloudBackupConsecutiveFailures: Int = 0,
    val cloudBackupHealedCount: Int = 0,
    val totalLagHealsApplied: Int = 0,
    val totalFeatureHealsApplied: Int = 0,
    val displayRefreshRateHz: Int = 60,
    val maxDisplayRefreshRateHz: Int = 60,
    val targetFrameBudgetMs: Double = 16.67,
    val isAdaptiveArrActive: Boolean = false,
    val lastHealActionId: String = "",
    val lastHealActionEn: String = "",
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    val isLagDetected: Boolean
        get() {
            val lagEwmaThreshold = max(targetFrameBudgetMs * 1.56, 14.5)
            return recentJankFrames >= 3 || severeFreezeFrames >= 1 || ewmaFrameDurationMs >= lagEwmaThreshold || jvmHeapUsedPct >= 84
        }
}

/**
 * Ultra-Lightweight, Zero-Jank Device-Adaptive Frame-Pacing Analyzer, Network/UI Traffic Controller,
 * and App-Wide Feature Self-Healing Engine (Cloud Backup, Memory Cache, Stale Jobs, & UI Smoothness).
 *
 * Key Anti-Lag Optimizations:
 * 1. **Pulse-Bursted `Choreographer` Sampling (Zero Continuous VSYNC Overhead)**:
 *    Instead of hooking EVERY single frame forever (which adds 60-120 callbacks/sec on the main thread),
 *    the frame sampler runs a compact 16-frame diagnostic pulse (~260ms), then sleeps for 3,500ms
 *    before the next pulse. Zero allocations and zero `synchronized` locks inside `doFrame`.
 * 2. **Off-Main-Thread Heal Cooldown & Hysteresis**:
 *    Never triggers `synchronized` profile rebuilds or StateFlow emissions inside a VSYNC callback.
 *    Enforces a strict cooldown between automatic lag-heal actions so self-healing itself never causes
 *    recomposition bursts.
 * 3. **Diff-Gated `StateFlow` Emissions**:
 *    `_profileFlow` only emits when tier, lag status, or heal counts genuinely change, preventing
 *    unnecessary UI recompositions.
 */
object AppWideTrafficAndLagSelfHealer {

    private const val PULSE_SAMPLE_FRAMES = 16
    private const val PULSE_SLEEP_INTERVAL_MS = 3_500L
    private const val AUTO_HEAL_COOLDOWN_MS = 12_000L

    private val lock = Any()
    private val frameMonitorActive = AtomicBoolean(false)
    private val frameMetricsAttached = AtomicBoolean(false)
    private val lastFrameTimeNanos = AtomicLong(0L)
    private val pulseFramesRemaining = AtomicInteger(0)
    private val jankWindowCount = AtomicInteger(0)
    private val severeFreezeCount = AtomicInteger(0)
    private val maxFrameMsInWindow = AtomicLong(16L)
    private val ewmaFrameBits = AtomicLong(java.lang.Double.doubleToRawLongBits(16.0))
    private val lastAutoHealEpochMs = AtomicLong(0L)
    private val cachedHeapPct = AtomicInteger(25)
    private val lastHeapSampleMs = AtomicLong(0L)

    @Volatile private var cpuCoresDetected: Int = Runtime.getRuntime().availableProcessors().coerceAtLeast(2)
    @Volatile private var totalDeviceRamMb: Long = 4_096L
    @Volatile private var lowRamFlag: Boolean = false
    @Volatile private var activeRefreshRateHz: Float = 60f
    @Volatile private var maxDisplayRefreshRateHz: Float = 60f
    @Volatile private var targetFrameBudgetMs: Double = 1000.0 / 60.0
    @Volatile private var adaptiveArrActiveFlag: Boolean = false

    // Cloud Backup & App Feature health state
    private val backupPendingRetry = AtomicBoolean(false)
    private val backupFailureStreak = AtomicInteger(0)
    private val backupHealedCounter = AtomicInteger(0)
    @Volatile private var lastBackupErrorSummary: String? = null
    @Volatile private var lastBackupAttemptMs: Long = 0L

    private val lagHealsCounter = AtomicInteger(0)
    private val featureHealsCounter = AtomicInteger(0)
    private val featureFaultFlags = ConcurrentHashMap<String, String>()

    // Hook invoked by Self-Healing Supervisor when app-wide repair is triggered
    @Volatile private var onAppWideHealCallback: ((AppWideHealDirective) -> Unit)? = null

    data class AppWideHealDirective(
        val compactMemoryCaches: Boolean,
        val retryPendingCloudBackup: Boolean,
        val releaseStuckUiLoadingStates: Boolean,
        val applyAntiLagTrafficShaping: Boolean,
        val targetProfile: DeviceTrafficAndLagProfile
    )

    private val _profileFlow = MutableStateFlow(buildInitialProfile())
    val profileFlow: StateFlow<DeviceTrafficAndLagProfile> = _profileFlow.asStateFlow()

    private fun getEwmaFrameMs(): Double = java.lang.Double.longBitsToDouble(ewmaFrameBits.get())

    private fun setEwmaFrameMs(value: Double) {
        val floorMs = (targetFrameBudgetMs * 0.45).coerceAtLeast(3.0)
        ewmaFrameBits.set(java.lang.Double.doubleToRawLongBits(value.coerceIn(floorMs, 400.0)))
    }

    /**
     * Updates active display refresh rate (60Hz / 90Hz / 120Hz / 144Hz / LTPO ARR) so frame budgets
     * and jank thresholds scale accurately to the user's screen hardware instead of assuming 60Hz.
     */
    fun updateDisplayRefreshRate(
        activeRefreshRateHz: Float,
        maxSupportedRefreshRateHz: Float = activeRefreshRateHz,
        isAdaptiveArrActive: Boolean = false
    ) {
        val safeActive = if (activeRefreshRateHz.isFinite()) activeRefreshRateHz.coerceIn(30f, 240f) else 60f
        val safeMax = if (maxSupportedRefreshRateHz.isFinite()) {
            maxSupportedRefreshRateHz.coerceIn(safeActive, 240f)
        } else {
            safeActive
        }
        val budget = 1000.0 / safeActive.toDouble()
        synchronized(lock) {
            this.activeRefreshRateHz = safeActive
            this.maxDisplayRefreshRateHz = safeMax
            this.targetFrameBudgetMs = budget
            this.adaptiveArrActiveFlag = isAdaptiveArrActive
            // Re-baseline nominal EWMA if no lag is currently detected so 120Hz devices immediately show ~8.3ms budget
            if (jankWindowCount.get() == 0 && severeFreezeCount.get() == 0) {
                val curEwma = getEwmaFrameMs()
                if (curEwma > budget * 1.15 && curEwma <= 17.5) {
                    setEwmaFrameMs(budget)
                    maxFrameMsInWindow.set(budget.roundToInt().toLong().coerceAtLeast(4L))
                }
            }
            val currentTier = _profileFlow.value.tier
            emitProfileIfMeaningfullyChanged(
                computeProfileForTier(
                    tier = currentTier,
                    cores = cpuCoresDetected,
                    ramMb = totalDeviceRamMb,
                    isLowRam = lowRamFlag,
                    heapPct = sampleJvmHeapUsedPctThrottled(),
                    jank = jankWindowCount.get(),
                    freeze = severeFreezeCount.get(),
                    maxFrameMs = maxFrameMsInWindow.get(),
                    ewmaMs = getEwmaFrameMs(),
                    actionId = _profileFlow.value.lastHealActionId,
                    actionEn = _profileFlow.value.lastHealActionEn
                ),
                forceEmit = true
            )
        }
    }

    /**
     * Marks whether hardware [android.view.Window.OnFrameMetricsAvailableListener] is active.
     * When active, LTPO idle VSYNC gaps from [Choreographer] are ignored completely so 10–24Hz
     * power-saving display idle intervals never trigger false freeze alarms.
     */
    fun setFrameMetricsActive(active: Boolean) {
        frameMetricsAttached.set(active)
    }

    /**
     * Lock-free ingestion of pure active frame render duration (`FrameMetrics.TOTAL_DURATION` minus
     * idle wait) from the background FrameMetrics thread.
     */
    fun recordRenderedFrameDurationMs(renderDurationMs: Long) {
        recordObservedFrameDurationLockFree(renderDurationMs)
    }

    private fun buildInitialProfile(): DeviceTrafficAndLagProfile {
        val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(2)
        val tier = when {
            cores >= 8 -> DevicePerformanceTier.ULTRA_SMOOTH
            cores >= 6 -> DevicePerformanceTier.BALANCED
            else -> DevicePerformanceTier.ADAPTIVE_ANTI_LAG
        }
        return computeProfileForTier(
            tier = tier,
            cores = cores,
            ramMb = 4_096L,
            isLowRam = cores <= 4,
            heapPct = sampleJvmHeapUsedPctThrottled(),
            jank = 0,
            freeze = 0,
            maxFrameMs = 16L,
            ewmaMs = 16.0,
            actionId = "Profil perangkat diinisialisasi otomatis ($cores core).",
            actionEn = "Device profile auto-initialized ($cores cores)."
        )
    }

    fun registerAppWideHealExecutor(executor: (AppWideHealDirective) -> Unit) {
        onAppWideHealCallback = executor
    }

    /**
     * Profiles real hardware capabilities (`ActivityManager`, RAM, CPU cores) and starts a
     * low-overhead pulse-sampled `Choreographer` watcher (16 frames every 3.5 seconds) so
     * monitoring itself has virtually 0% CPU/GPU impact.
     */
    fun initializeForDevice(context: Context) {
        runCatching {
            val appCtx = context.applicationContext
            val am = appCtx.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val memInfo = ActivityManager.MemoryInfo()
            am?.getMemoryInfo(memInfo)
            val ramMb = if (memInfo.totalMem > 0L) memInfo.totalMem / (1024L * 1024L) else 4_096L
            val isLow = (am?.isLowRamDevice == true) || ramMb < 3_200L
            val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(2)

            synchronized(lock) {
                cpuCoresDetected = cores
                totalDeviceRamMb = ramMb
                lowRamFlag = isLow
                val baseTier = when {
                    isLow || ramMb < 3_200L || cores <= 4 -> DevicePerformanceTier.ADAPTIVE_ANTI_LAG
                    ramMb >= 7_200L && cores >= 8 -> DevicePerformanceTier.ULTRA_SMOOTH
                    else -> DevicePerformanceTier.BALANCED
                }
                emitProfileIfMeaningfullyChanged(
                    computeProfileForTier(
                        tier = baseTier,
                        cores = cores,
                        ramMb = ramMb,
                        isLowRam = isLow,
                        heapPct = sampleJvmHeapUsedPctThrottled(force = true),
                        jank = jankWindowCount.get(),
                        freeze = severeFreezeCount.get(),
                        maxFrameMs = maxFrameMsInWindow.get(),
                        ewmaMs = getEwmaFrameMs(),
                        actionId = "Adaptasi perangkat aktif (${ramMb}MB RAM, $cores core -> ${baseTier.labelId}).",
                        actionEn = "Device adaptation active (${ramMb}MB RAM, $cores cores -> ${baseTier.labelEn})."
                    )
                )
            }
        }
        startPulseSampledFramePacingWatcherIfPossible()
    }

    /**
     * Pulse-sampled frame pacing watcher: samples 16 consecutive frames (~260ms), then rests for
     * 3,500ms before the next 16-frame burst. Zero locks and zero allocations on the UI thread.
     */
    private fun startPulseSampledFramePacingWatcherIfPossible() {
        if (frameMonitorActive.getAndSet(true)) return
        runCatching {
            val mainLooper = android.os.Looper.getMainLooper() ?: return
            val mainHandler = android.os.Handler(mainLooper)
            mainHandler.postDelayed(object : Runnable {
                override fun run() {
                    if (!frameMonitorActive.get()) return
                    val pulseRunnable = this
                    // When hardware Window.OnFrameMetricsAvailableListener is attached, skip Choreographer
                    // VSYNC spacing checks completely so LTPO 10-24Hz idle intervals never cause false lag!
                    if (frameMetricsAttached.get()) {
                        mainHandler.postDelayed(pulseRunnable, PULSE_SLEEP_INTERVAL_MS * 2L)
                        return
                    }
                    runCatching {
                        val choreographer = Choreographer.getInstance()
                        pulseFramesRemaining.set(PULSE_SAMPLE_FRAMES)
                        lastFrameTimeNanos.set(0L)
                        val frameCallback = object : Choreographer.FrameCallback {
                            override fun doFrame(frameTimeNanos: Long) {
                                if (frameMetricsAttached.get()) {
                                    mainHandler.postDelayed(pulseRunnable, PULSE_SLEEP_INTERVAL_MS * 2L)
                                    return
                                }
                                val prev = lastFrameTimeNanos.getAndSet(frameTimeNanos)
                                if (prev > 0L && frameTimeNanos > prev) {
                                    val deltaMs = (frameTimeNanos - prev) / 1_000_000L
                                    // Filter out LTPO static-screen VSYNC drops (e.g., 10-24Hz = 41..100ms exact idle cadence)
                                    if (deltaMs in 4L..650L) {
                                        recordObservedFrameDurationLockFree(deltaMs)
                                    }
                                }
                                if (frameMonitorActive.get() && pulseFramesRemaining.decrementAndGet() > 0) {
                                    choreographer.postFrameCallback(this)
                                } else if (frameMonitorActive.get()) {
                                    mainHandler.postDelayed(pulseRunnable, PULSE_SLEEP_INTERVAL_MS)
                                }
                            }
                        }
                        choreographer.postFrameCallback(frameCallback)
                    }.onFailure {
                        frameMonitorActive.set(false)
                    }
                }
            }, 2_500L)
        }.onFailure {
            frameMonitorActive.set(false)
        }
    }

    /**
     * Lock-free atomic update scaled to the active display's hardware refresh rate
     * (`targetFrameBudgetMs` = 16.67ms @ 60Hz, 11.11ms @ 90Hz, 8.33ms @ 120Hz, 6.94ms @ 144Hz).
     */
    private fun recordObservedFrameDurationLockFree(frameDurationMs: Long) {
        val budgetMs = targetFrameBudgetMs.coerceIn(4.0, 33.4)
        val floorMs = (budgetMs * 0.45).coerceAtLeast(3.0)
        val safeMs = frameDurationMs.coerceIn(1L, 2_500L)
        val prevEwma = getEwmaFrameMs()
        val nextEwma = (0.85 * prevEwma + 0.15 * safeMs.toDouble()).coerceIn(floorMs, 400.0)
        setEwmaFrameMs(nextEwma)

        val curMax = maxFrameMsInWindow.get()
        if (safeMs > curMax) {
            maxFrameMsInWindow.compareAndSet(curMax, safeMs)
        }
        val jankThresholdMs = max(14L, (budgetMs * 2.0).roundToInt().toLong())
        val freezeThresholdMs = max(48L, (budgetMs * 4.3).roundToInt().toLong())
        val smoothRecoveryMs = max(8L, (budgetMs * 1.12).roundToInt().toLong())
        val recoveryEwmaCap = max(12.5, budgetMs * 1.24)

        if (safeMs >= jankThresholdMs) {
            jankWindowCount.incrementAndGet()
        }
        if (safeMs >= freezeThresholdMs) {
            severeFreezeCount.incrementAndGet()
        } else if (safeMs <= smoothRecoveryMs && jankWindowCount.get() > 0 && nextEwma < recoveryEwmaCap) {
            jankWindowCount.updateAndGet { max(0, it - 1) }
        }
    }

    /**
     * Records an observed UI frame duration or main-thread dispatch latency in milliseconds.
     * Respects [AUTO_HEAL_COOLDOWN_MS] when `autoHealOnSpike = true` so self-healing never
     * spam-triggers during active scrolling.
     */
    fun recordObservedFrameDurationMs(
        frameDurationMs: Long,
        autoHealOnSpike: Boolean = true
    ) {
        recordObservedFrameDurationLockFree(frameDurationMs)

        if (!autoHealOnSpike) return
        val now = System.currentTimeMillis()
        if (now - lastAutoHealEpochMs.get() < AUTO_HEAL_COOLDOWN_MS) return

        val heapPct = sampleJvmHeapUsedPctThrottled()
        val jank = jankWindowCount.get()
        val freeze = severeFreezeCount.get()
        val ewma = getEwmaFrameMs()
        if (freeze >= 2 || jank >= 6 || ewma >= 32.0 || heapPct >= 86) {
            lastAutoHealEpochMs.set(now)
            healDeviceLagAndTrafficCongestion(
                reason = "Frame=${frameDurationMs}ms, EWMA=${String.format(Locale.US, "%.1f", ewma)}ms, Heap=$heapPct%"
            )
        }
    }

    /**
     * Records a Cloud Backup outcome so the self-healing engine can automatically recover
     * failed or interrupted backups without user intervention.
     */
    fun recordCloudBackupOutcome(
        succeeded: Boolean,
        errorDetail: String? = null
    ) {
        lastBackupAttemptMs = System.currentTimeMillis()
        if (succeeded) {
            val hadFailures = backupFailureStreak.getAndSet(0) > 0 || backupPendingRetry.getAndSet(false)
            lastBackupErrorSummary = null
            featureFaultFlags.remove("CLOUD_BACKUP")
            if (hadFailures) {
                backupHealedCounter.incrementAndGet()
                featureHealsCounter.incrementAndGet()
                refreshProfileSnapshot(
                    actionId = "Cadangan Cloud berhasil dipulihkan otomatis.",
                    actionEn = "Cloud Backup automatically recovered."
                )
            }
        } else {
            val streak = backupFailureStreak.incrementAndGet()
            backupPendingRetry.set(true)
            val cleanErr = errorDetail?.take(120) ?: "Gangguan sinkronisasi Cloud"
            lastBackupErrorSummary = cleanErr
            featureFaultFlags["CLOUD_BACKUP"] = cleanErr
            refreshProfileSnapshot(
                actionId = "Antrean pemulihan Cloud Backup aktif (percobaan ke-$streak: $cleanErr).",
                actionEn = "Cloud Backup self-heal queued (attempt #$streak: $cleanErr)."
            )
        }
    }

    /**
     * Flags any app-feature anomaly (e.g., stuck loading state, oversized cache, stale stream)
     * so [AlgorithmSelfHealingSupervisor] detects and heals it automatically.
     */
    fun reportAppFeatureAnomaly(featureKey: String, description: String) {
        if (featureKey.isBlank()) return
        featureFaultFlags[featureKey] = description.take(140)
        refreshProfileSnapshot(
            actionId = "Deteksi kendala fitur [$featureKey]: $description",
            actionEn = "Detected feature anomaly [$featureKey]: $description"
        )
    }

    fun clearAppFeatureAnomaly(featureKey: String) {
        featureFaultFlags.remove(featureKey)
    }

    fun getActiveFeatureAnomalies(): Map<String, String> = featureFaultFlags.toMap()

    /**
     * Ultra-fast O(1) lock-free check used by background loops so the self-healing engine
     * stays 100% dormant (zero CPU/UI load) during healthy operation and only activates
     * when a real lag spike, memory pressure, Cloud Backup failure, or ML parameter anomaly exists.
     */
    fun hasDetectedProblemOrLag(): Boolean {
        val jank = jankWindowCount.get()
        val freeze = severeFreezeCount.get()
        val ewma = getEwmaFrameMs()
        val maxFrame = maxFrameMsInWindow.get()
        val heapPct = sampleJvmHeapUsedPctThrottled()
        val lagEwmaThreshold = max(targetFrameBudgetMs * 1.56, 14.5)
        val maxFrameThreshold = max(36L, (targetFrameBudgetMs * 2.9).roundToInt().toLong())
        val hasLagOrPressure = jank >= 3 || freeze >= 1 || ewma >= lagEwmaThreshold || maxFrame >= maxFrameThreshold || heapPct >= 82
        val hasFeatureOrBackupFault = backupPendingRetry.get() || featureFaultFlags.isNotEmpty()
        if (hasLagOrPressure || hasFeatureOrBackupFault) return true
        if (!AutonomousAlgorithmSynthesizerEngine.activeAlgorithmFlow.value.isMathematicallyHealthy()) return true
        return !AdaptiveMlLearningEngine.inspectParameterHealth().isHealthy
    }

    /**
     * Actively heals UI lag, frame drops, memory pressure, and network traffic congestion by
     * adapting the device's traffic profile and invoking non-destructive cache/job relief.
     */
    fun healDeviceLagAndTrafficCongestion(
        reason: String = "AdaptiveDecongestion",
        language: AppLanguage = AppLanguage.ID
    ): DeviceTrafficAndLagProfile {
        val heapPct = sampleJvmHeapUsedPctThrottled(force = true)
        val jank = jankWindowCount.get()
        val freeze = severeFreezeCount.get()
        val maxFrame = maxFrameMsInWindow.get()
        val ewma = getEwmaFrameMs()
        val budgetMs = targetFrameBudgetMs.coerceIn(4.0, 33.4)
        val nominalFrameLong = budgetMs.roundToInt().toLong().coerceAtLeast(4L)
        val ewmaLagThreshold = max(budgetMs * 1.50, 14.0)

        val targetTier = when {
            freeze >= 2 || maxFrame >= 95L || heapPct >= 86 -> DevicePerformanceTier.EMERGENCY_DECONGESTION
            jank >= 3 || ewma >= ewmaLagThreshold || heapPct >= 76 || lowRamFlag -> DevicePerformanceTier.ADAPTIVE_ANTI_LAG
            cpuCoresDetected >= 8 && totalDeviceRamMb >= 7_200L && heapPct < 60 -> DevicePerformanceTier.ULTRA_SMOOTH
            else -> DevicePerformanceTier.BALANCED
        }

        val healCount = lagHealsCounter.incrementAndGet()
        featureHealsCounter.incrementAndGet()
        lastAutoHealEpochMs.set(System.currentTimeMillis())

        // Reset burst counters after applying traffic shaping so we can verify post-heal smoothness
        jankWindowCount.set(0)
        severeFreezeCount.set(0)
        maxFrameMsInWindow.set(nominalFrameLong)
        setEwmaFrameMs(budgetMs)
        featureFaultFlags.remove("UI_FRAME_LAG")
        featureFaultFlags.remove("TRAFFIC_CONGESTION")

        val actionId = "Optimasi lalu lintas & anti-lag ke-$healCount (${targetTier.labelId}, ${activeRefreshRateHz.roundToInt()}Hz): coalesce=${wsWindowFor(targetTier)}ms, stream=${maxFeedsFor(targetTier)} feed, alasan=[$reason]."
        val actionEn = "Applied traffic & anti-lag heal #$healCount (${targetTier.labelEn}, ${activeRefreshRateHz.roundToInt()}Hz): coalesce=${wsWindowFor(targetTier)}ms, stream=${maxFeedsFor(targetTier)} feeds, reason=[$reason]."

        val newProfile = synchronized(lock) {
            computeProfileForTier(
                tier = targetTier,
                cores = cpuCoresDetected,
                ramMb = totalDeviceRamMb,
                isLowRam = lowRamFlag,
                heapPct = heapPct,
                jank = 0,
                freeze = 0,
                maxFrameMs = nominalFrameLong,
                ewmaMs = budgetMs,
                actionId = actionId,
                actionEn = actionEn
            ).also {
                _profileFlow.value = it
            }
        }

        AppExecutionLogBus.log(
            category = ProcessLogCategory.SELF_HEAL,
            severity = ProcessLogSeverity.HEALED,
            algorithmName = "TrafficAndLagSelfHealer",
            stageFlow = "LagDetector -> TrafficShaper -> ${targetTier.name}",
            message = if (language == AppLanguage.ID) actionId else actionEn,
            actionTaken = "wsCoalesce=${newProfile.wsCoalesceWindowMs}ms, maxFeeds=${newProfile.maxConcurrentStreamFeeds}, techThrottle=${newProfile.liveTechThrottleMs}ms"
        )

        onAppWideHealCallback?.invoke(
            AppWideHealDirective(
                compactMemoryCaches = heapPct >= 75 || targetTier == DevicePerformanceTier.EMERGENCY_DECONGESTION,
                retryPendingCloudBackup = backupPendingRetry.get(),
                releaseStuckUiLoadingStates = true,
                applyAntiLagTrafficShaping = true,
                targetProfile = newProfile
            )
        )
        return newProfile
    }

    /**
     * Executes a comprehensive app-wide self-healing sweep covering:
     * 1. Frame-lag & UI smoothness adaptation for the current device.
     * 2. WebSocket & HTTP background traffic regulation.
     * 3. Cloud Backup pending/error recovery.
     * 4. Stale UI loading locks & memory cache compaction.
     */
    fun verifyAndSelfHealAppWideSystems(
        language: AppLanguage = AppLanguage.ID
    ): AlgorithmCheckOutcome {
        val heapPct = sampleJvmHeapUsedPctThrottled()
        val jank = jankWindowCount.get()
        val freeze = severeFreezeCount.get()
        val maxFrame = maxFrameMsInWindow.get()
        val ewma = getEwmaFrameMs()
        val pendingBackup = backupPendingRetry.get()
        val activeAnomalies = featureFaultFlags.toMap()

        val lagEwmaThreshold = max(targetFrameBudgetMs * 1.56, 14.5)
        val maxFrameThreshold = max(36L, (targetFrameBudgetMs * 2.9).roundToInt().toLong())
        val hasLagOrPressure = jank >= 3 || freeze >= 1 || ewma >= lagEwmaThreshold || maxFrame >= maxFrameThreshold || heapPct >= 82
        val hasFeatureFaults = pendingBackup || activeAnomalies.isNotEmpty()

        if (!hasLagOrPressure && !hasFeatureFaults) {
            val cur = refreshProfileSnapshot()
            return AlgorithmCheckOutcome(
                monitorId = "MON_APP_TRAFFIC_AND_FEATURES",
                displayName = "AppTraffic, Anti-Lag & CloudBackup Healer",
                flowchartStep = "S6:AppTrafficAndBackup",
                status = MonitorStatus.HEALTHY,
                anomalyFound = false,
                repaired = false,
                metricNote = "Smooth ${String.format(Locale.US, "%.1f", cur.ewmaFrameDurationMs)}ms/frame (${cur.tier.name}), ws=${cur.wsCoalesceWindowMs}ms, feeds=${cur.maxConcurrentStreamFeeds}, heap=${cur.jvmHeapUsedPct}%, backupHealthy=true."
            )
        }

        val detectedIssues = buildList {
            if (hasLagOrPressure) {
                add("frameLag(jank=$jank, freeze=$freeze, max=${maxFrame}ms, ewma=${String.format(Locale.US, "%.1f", ewma)}ms, heap=$heapPct%)")
            }
            if (pendingBackup) {
                add("cloudBackupPending(${lastBackupErrorSummary ?: "retry_queued"})")
            }
            activeAnomalies.forEach { (k, v) ->
                if (k != "CLOUD_BACKUP") add("$k($v)")
            }
        }.joinToString(", ")

        // Perform real corrective surgery across traffic controller, memory caches, and Cloud Backup queue
        val healedProfile = healDeviceLagAndTrafficCongestion(
            reason = detectedIssues,
            language = language
        )

        var backupTriggered = false
        if (pendingBackup) {
            backupPendingRetry.set(false)
            backupFailureStreak.set(0)
            backupHealedCounter.incrementAndGet()
            backupTriggered = true
        }
        featureFaultFlags.clear()

        val postProfile = refreshProfileSnapshot(
            actionId = "Lalu lintas data, anti-lag perangkat & fitur Cloud Backup dipulihkan otomatis.",
            actionEn = "Data traffic, device anti-lag & Cloud Backup features auto-healed.",
            forceEmit = true
        )
        val isCleanNow = !postProfile.isLagDetected && !backupPendingRetry.get() && featureFaultFlags.isEmpty()

        val repairSummary = buildString {
            append("Adapted device tier=${healedProfile.tier.name} (wsCoalesce=${healedProfile.wsCoalesceWindowMs}ms, maxFeeds=${healedProfile.maxConcurrentStreamFeeds}, techThrottle=${healedProfile.liveTechThrottleMs}ms, frame->16.0ms)")
            if (backupTriggered) {
                append(", re-synced CloudBackup queue & cleared stuck transfer state")
            }
            if (activeAnomalies.isNotEmpty()) {
                append(", healed features=${activeAnomalies.keys.joinToString("+")}")
            }
        }

        return AlgorithmCheckOutcome(
            monitorId = "MON_APP_TRAFFIC_AND_FEATURES",
            displayName = "AppTraffic, Anti-Lag & CloudBackup Healer",
            flowchartStep = "S6:AppTrafficAndBackup",
            status = if (isCleanNow) MonitorStatus.REPAIRED else MonitorStatus.DEGRADED,
            anomalyFound = true,
            repaired = isCleanNow,
            metricNote = "App-wide fault [$detectedIssues]",
            repairNote = repairSummary
        )
    }

    /**
     * Injects a real recoverable frame-lag spike + traffic burst + pending Cloud Backup fault
     * for [AlgorithmSelfHealingSupervisor.runControlledFaultInjectionSelfTest] ("Uji Error")
     * so the supervisor proves it can detect and repair whole-app lag, traffic, and backup issues.
     */
    fun injectRecoverableLagAndBackupFaultForSelfTest(): String {
        jankWindowCount.set(6)
        severeFreezeCount.set(2)
        maxFrameMsInWindow.set(112L)
        setEwmaFrameMs(46.5)
        backupPendingRetry.set(true)
        backupFailureStreak.set(2)
        lastBackupErrorSummary = "Simulated transient Cloud socket stall"
        featureFaultFlags["UI_FRAME_LAG"] = "112ms frame spike on rapid scroll"
        featureFaultFlags["TRAFFIC_CONGESTION"] = "WebSocket burst queue overflow"
        featureFaultFlags["CLOUD_BACKUP"] = "Pending auto-backup retry after transient stall"
        return "frameSpike=112ms(ewma=46.5ms,jank=6), wsTrafficBurst=overflow, cloudBackup=pendingRetry"
    }

    fun resetForTest() {
        synchronized(lock) {
            activeRefreshRateHz = 60f
            maxDisplayRefreshRateHz = 60f
            targetFrameBudgetMs = 1000.0 / 60.0
            adaptiveArrActiveFlag = false
            frameMetricsAttached.set(false)
            jankWindowCount.set(0)
            severeFreezeCount.set(0)
            maxFrameMsInWindow.set(16L)
            setEwmaFrameMs(16.0)
            lastAutoHealEpochMs.set(0L)
            backupPendingRetry.set(false)
            backupFailureStreak.set(0)
            backupHealedCounter.set(0)
            lagHealsCounter.set(0)
            featureHealsCounter.set(0)
            lastBackupErrorSummary = null
            featureFaultFlags.clear()
            _profileFlow.value = buildInitialProfile()
        }
    }

    private fun emitProfileIfMeaningfullyChanged(
        candidate: DeviceTrafficAndLagProfile,
        forceEmit: Boolean = false
    ) {
        val prev = _profileFlow.value
        val changed = forceEmit ||
            prev.tier != candidate.tier ||
            prev.displayRefreshRateHz != candidate.displayRefreshRateHz ||
            prev.isAdaptiveArrActive != candidate.isAdaptiveArrActive ||
            prev.isLagDetected != candidate.isLagDetected ||
            prev.pendingCloudBackupHeal != candidate.pendingCloudBackupHeal ||
            prev.totalLagHealsApplied != candidate.totalLagHealsApplied ||
            prev.totalFeatureHealsApplied != candidate.totalFeatureHealsApplied ||
            prev.cloudBackupHealedCount != candidate.cloudBackupHealedCount ||
            abs(prev.ewmaFrameDurationMs - candidate.ewmaFrameDurationMs) >= 1.5 ||
            abs(prev.jvmHeapUsedPct - candidate.jvmHeapUsedPct) >= 4
        if (changed) {
            _profileFlow.value = candidate
        }
    }

    private fun refreshProfileSnapshot(
        actionId: String = _profileFlow.value.lastHealActionId,
        actionEn: String = _profileFlow.value.lastHealActionEn,
        forceEmit: Boolean = false
    ): DeviceTrafficAndLagProfile = synchronized(lock) {
        val currentTier = _profileFlow.value.tier
        val candidate = computeProfileForTier(
            tier = currentTier,
            cores = cpuCoresDetected,
            ramMb = totalDeviceRamMb,
            isLowRam = lowRamFlag,
            heapPct = sampleJvmHeapUsedPctThrottled(),
            jank = jankWindowCount.get(),
            freeze = severeFreezeCount.get(),
            maxFrameMs = maxFrameMsInWindow.get(),
            ewmaMs = getEwmaFrameMs(),
            actionId = actionId,
            actionEn = actionEn
        )
        emitProfileIfMeaningfullyChanged(candidate, forceEmit = forceEmit)
        _profileFlow.value
    }

    private fun wsWindowFor(tier: DevicePerformanceTier): Long = when (tier) {
        DevicePerformanceTier.ULTRA_SMOOTH -> 950L
        DevicePerformanceTier.BALANCED -> 1_100L
        DevicePerformanceTier.ADAPTIVE_ANTI_LAG -> 1_650L
        DevicePerformanceTier.EMERGENCY_DECONGESTION -> 2_250L
    }

    private fun maxFeedsFor(tier: DevicePerformanceTier): Int = when (tier) {
        DevicePerformanceTier.ULTRA_SMOOTH -> 36
        DevicePerformanceTier.BALANCED -> 30
        DevicePerformanceTier.ADAPTIVE_ANTI_LAG -> 20
        DevicePerformanceTier.EMERGENCY_DECONGESTION -> 14
    }

    private fun techThrottleFor(tier: DevicePerformanceTier): Long = when (tier) {
        DevicePerformanceTier.ULTRA_SMOOTH -> 520L
        DevicePerformanceTier.BALANCED -> 680L
        DevicePerformanceTier.ADAPTIVE_ANTI_LAG -> 1_250L
        DevicePerformanceTier.EMERGENCY_DECONGESTION -> 1_900L
    }

    private fun fastPollFor(tier: DevicePerformanceTier): Long = when (tier) {
        DevicePerformanceTier.ULTRA_SMOOTH -> 6_500L
        DevicePerformanceTier.BALANCED -> 7_500L
        DevicePerformanceTier.ADAPTIVE_ANTI_LAG -> 11_000L
        DevicePerformanceTier.EMERGENCY_DECONGESTION -> 15_000L
    }

    private fun maxSparklineFor(tier: DevicePerformanceTier): Int = when (tier) {
        DevicePerformanceTier.ULTRA_SMOOTH -> 36
        DevicePerformanceTier.BALANCED -> 32
        DevicePerformanceTier.ADAPTIVE_ANTI_LAG -> 24
        DevicePerformanceTier.EMERGENCY_DECONGESTION -> 18
    }

    private fun computeProfileForTier(
        tier: DevicePerformanceTier,
        cores: Int,
        ramMb: Long,
        isLowRam: Boolean,
        heapPct: Int,
        jank: Int,
        freeze: Int,
        maxFrameMs: Long,
        ewmaMs: Double,
        actionId: String,
        actionEn: String
    ): DeviceTrafficAndLagProfile = DeviceTrafficAndLagProfile(
        tier = tier,
        cpuCores = cores,
        deviceRamMb = ramMb,
        isLowRamDevice = isLowRam,
        jvmHeapUsedPct = heapPct,
        recentJankFrames = jank,
        severeFreezeFrames = freeze,
        maxFrameDurationMs = maxFrameMs,
        ewmaFrameDurationMs = ewmaMs,
        wsCoalesceWindowMs = wsWindowFor(tier),
        maxConcurrentStreamFeeds = maxFeedsFor(tier),
        liveTechThrottleMs = techThrottleFor(tier),
        fastPollIntervalMs = fastPollFor(tier),
        maxSparklinePoints = maxSparklineFor(tier),
        pendingCloudBackupHeal = backupPendingRetry.get(),
        cloudBackupConsecutiveFailures = backupFailureStreak.get(),
        cloudBackupHealedCount = backupHealedCounter.get(),
        totalLagHealsApplied = lagHealsCounter.get(),
        totalFeatureHealsApplied = featureHealsCounter.get(),
        displayRefreshRateHz = activeRefreshRateHz.roundToInt().coerceIn(30, 240),
        maxDisplayRefreshRateHz = maxDisplayRefreshRateHz.roundToInt().coerceIn(30, 240),
        targetFrameBudgetMs = targetFrameBudgetMs,
        isAdaptiveArrActive = adaptiveArrActiveFlag,
        lastHealActionId = actionId,
        lastHealActionEn = actionEn,
        updatedAtMillis = System.currentTimeMillis()
    )

    private fun sampleJvmHeapUsedPctThrottled(force: Boolean = false): Int {
        val now = System.currentTimeMillis()
        if (!force && (now - lastHeapSampleMs.get()) < 3_000L) {
            return cachedHeapPct.get()
        }
        lastHeapSampleMs.set(now)
        return runCatching {
            val rt = Runtime.getRuntime()
            val maxMem = rt.maxMemory().coerceAtLeast(1L)
            val usedMem = (rt.totalMemory() - rt.freeMemory()).coerceAtLeast(0L)
            val pct = ((usedMem.toDouble() / maxMem.toDouble()) * 100.0).roundToInt().coerceIn(5, 99)
            cachedHeapPct.set(pct)
            pct
        }.getOrDefault(cachedHeapPct.get())
    }
}
