package com.example.worker

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.data.CloudBackupRepository
import com.example.data.GeminiAiService
import com.example.data.MarketAssetSnapshot
import com.example.data.MarketDataRepository
import com.example.data.local.AdaptiveMlPersistenceManager
import com.example.data.local.AppPreferencesStore
import com.example.domain.AppExecutionLogBus
import com.example.domain.AutonomousLearningBrainEngine
import com.example.domain.GemmaBackgroundEngine
import com.example.domain.PretrainedLocalLmEngine
import com.example.domain.ProcessLogCategory
import com.example.domain.ProcessLogSeverity
import java.util.Locale
import java.util.concurrent.TimeUnit

enum class BackgroundBatteryMode {
    CHARGING_OPTIMAL,
    HEALTHY_AUTONOMOUS,
    ECO_POWER_SAVER
}

data class DeviceBatteryTelemetry(
    val batteryPct: Int,
    val isCharging: Boolean,
    val isPowerSaveMode: Boolean,
    val isIgnoringBatteryOptimizations: Boolean,
    val mode: BackgroundBatteryMode
) {
    val ecoMode: Boolean get() = mode == BackgroundBatteryMode.ECO_POWER_SAVER
}

data class AutonomousLearningScheduleStatus(
    val intervalDays: Int = AutonomousLmTrainingScheduler.BIWEEKLY_INTERVAL_DAYS,
    val cyclesCompleted: Int = 0,
    val lastTrainedEpochMs: Long = 0L,
    val nextScheduledEpochMs: Long = 0L,
    val lastSummaryId: String = "",
    val lastSummaryEn: String = "",
    val lastBatteryMode: BackgroundBatteryMode = BackgroundBatteryMode.HEALTHY_AUTONOMOUS
)

data class BackgroundLearningHealthSnapshot(
    val schedule: AutonomousLearningScheduleStatus,
    val battery: DeviceBatteryTelemetry,
    val nextCatchUpDueEpochMs: Long
)

/**
 * Periodic & Charging-Triggered Jetpack WorkManager Worker that keeps TradePulse's AI & ML
 * learning genuinely online in the background even when the user rarely opens the app (e.g. Tablet):
 * 1. Inspects real device battery level, charging state, and Android Power Saver mode to select
 *    Optimal/Full vs battery-friendly Eco mode automatically.
 * 2. If signed in with Google, reconciles Cloud state FIRST so cross-device updates are inherited
 *    before local training or cloud upload runs.
 * 3. Fetches fresh live market candles (Yahoo 3mo OHLCV + TradingView scanner) & news headlines,
 *    persisting those enriched OHLCV candles straight into Room so tablets build deep bar history.
 * 4. Runs the unified 6-stage training, OOS episode verification, cognitive audit, and Room flush.
 */
class AutonomousLmTrainingWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val reason = inputData.getString(KEY_REASON) ?: REASON_CONTINUOUS_15M
        val ctx = applicationContext
        val battery = AutonomousLmTrainingScheduler.readBatteryTelemetry(ctx)

        return runCatching {
            val prefsStore = AppPreferencesStore(ctx)
            val savedPrefs = runCatching { prefsStore.load() }.getOrNull()
            val prefLanguage = savedPrefs?.language ?: com.example.util.AppLanguage.ID
            GemmaBackgroundEngine.attachPersistenceHook { snapshotJson ->
                prefsStore.saveGemmaBgSnapshotJson(snapshotJson)
            }
            if (savedPrefs != null) {
                GemmaBackgroundEngine.applyPersistedConfig(
                    enabled = savedPrefs.gemmaBgEnabled,
                    rolesMask = savedPrefs.gemmaBgRolesMask,
                    snapshotJson = savedPrefs.gemmaBgSnapshotJson
                )
            }

            PretrainedLocalLmEngine.ensureLoaded(ctx)
            val persistence = AdaptiveMlPersistenceManager(ctx)
            persistence.hydrateEngineFromRoom()

            // Reconcile Cloud BEFORE local background training/backup so a rarely-opened tablet
            // inherits newer ML weights/AI generations instead of overwriting cloud state.
            val cloudRepo = CloudBackupRepository(ctx, prefsStore)
            val signedInAccount = cloudRepo.getSignedInAccount()
            var cloudSafeToUpload = true
            if (signedInAccount != null && !cloudRepo.isInitialReconcileCompleted(signedInAccount.uid)) {
                val reconcileResult = runCatching { cloudRepo.reconcileCloudOnSessionStart() }.getOrNull()
                if (reconcileResult?.isSuccess != true) {
                    cloudSafeToUpload = false
                }
            }

            val repo = MarketDataRepository(ctx, GeminiAiService())
            val cachedSnapshots = runCatching { repo.loadCachedSnapshots() }.getOrDefault(emptyMap())
            val rssHeadlines = runCatching { repo.fetchLatestHeadlines(prefLanguage) }.getOrDefault(emptyList())

            val report = AutonomousLearningBrainEngine.runScheduledAutonomousCurriculum(
                existingSnapshots = cachedSnapshots,
                language = prefLanguage,
                ecoMode = battery.ecoMode,
                runWalkForwardPass = false
            )

            // Persist newly fetched 3-month OHLCV candles + live quotes directly into Room
            val enrichedSnapshots = LinkedHashMap<String, MarketAssetSnapshot>(cachedSnapshots).apply {
                report.enrichedSnapshots.forEach { (k, snap) ->
                    val prev = this[k]
                    if (prev == null || snap.dailyCandles.size >= prev.dailyCandles.size) {
                        this[k] = snap
                    }
                }
            }
            if (report.enrichedSnapshots.isNotEmpty()) {
                runCatching { repo.persistSnapshotsWithDailyHistory(report.enrichedSnapshots.values) }
            }

            val mergedHeadlines = (rssHeadlines + report.studiedHeadlinesList)
                .distinctBy { it.title.trim().lowercase(Locale.US) }
                .take(if (battery.ecoMode) 16 else 36)

            val (calibrationSnap, sessionState) = persistence.runLiveAutonomousTrainingPipeline(
                snapshots = enrichedSnapshots,
                headlines = mergedHeadlines,
                usdToIdrRate = AutonomousLearningBrainEngine.latestUsdIdrRate,
                language = prefLanguage,
                allowCloudDistillation = false,
                ecoMode = battery.ecoMode
            )

            runCatching {
                GemmaBackgroundEngine.runBackgroundCycle(
                    snapshots = enrichedSnapshots,
                    headlines = mergedHeadlines,
                    language = prefLanguage,
                    usdToIdrRate = AutonomousLearningBrainEngine.latestUsdIdrRate,
                    runSource = "WorkManager"
                )
            }

            val finishedMs = System.currentTimeMillis()
            val summaryId = "Belajar ${if (battery.ecoMode) "Eco" else "Penuh"} selesai (${battery.batteryPct}%): ${enrichedSnapshots.size} aset, +${sessionState.trainedBarsDelta} bar, OOS ${calibrationSnap.walkForwardDirectionalAccuracyPct}%, Kognitif ${calibrationSnap.cognitiveMasteryPct}%."
            val summaryEn = "${if (battery.ecoMode) "Eco" else "Full"} study complete (${battery.batteryPct}%): ${enrichedSnapshots.size} assets, +${sessionState.trainedBarsDelta} bars, OOS ${calibrationSnap.walkForwardDirectionalAccuracyPct}%, Cognitive ${calibrationSnap.cognitiveMasteryPct}%."

            AutonomousLmTrainingScheduler.recordCycleCompleted(
                context = ctx,
                summaryId = summaryId,
                summaryEn = summaryEn,
                completedAtMillis = finishedMs,
                batteryMode = battery.mode
            )

            if (signedInAccount != null && cloudSafeToUpload) {
                runCatching { cloudRepo.backupAllToCloud(silent = true) }
            }

            AppExecutionLogBus.log(
                category = ProcessLogCategory.ML_LEARNING,
                severity = ProcessLogSeverity.INFO,
                algorithmName = when {
                    reason == REASON_CHARGING_DEEP -> "ChargingDeepLearner"
                    battery.ecoMode -> "BackgroundEco15m"
                    else -> "BackgroundWorker15m"
                },
                stageFlow = "CloudReconcile -> FetchData+Candles -> RoomSave -> 6StageTrain -> CloudSync",
                message = "Latar belakang ${battery.mode.name} (${battery.batteryPct}%): ${enrichedSnapshots.size} aset, +${sessionState.trainedBarsDelta} bar, eval=${sessionState.evaluatedEpisodesDelta}, Kognitif=${calibrationSnap.cognitiveMasteryPct}%, Pasar=${calibrationSnap.estimatedAccuracyPct}%."
            )

            Result.success(
                workDataOf(
                    KEY_REASON to reason,
                    KEY_ASSETS_STUDIED to enrichedSnapshots.size,
                    KEY_HEADLINES_STUDIED to mergedHeadlines.size,
                    KEY_BARS_TRAINED to sessionState.trainedBarsDelta,
                    KEY_TERMS_LEARNED to sessionState.learnedTermsDelta,
                    KEY_SUMMARY to summaryId
                )
            )
        }.getOrElse { err ->
            AppExecutionLogBus.log(
                category = ProcessLogCategory.ML_LEARNING,
                severity = ProcessLogSeverity.WARN,
                algorithmName = "BackgroundWorker15m",
                stageFlow = "WorkManager -> Retry",
                message = "Retry latar belakang: ${err.message ?: err::class.java.simpleName}"
            )
            if (runAttemptCount < MAX_RETRY_ATTEMPTS) {
                Result.retry()
            } else {
                Result.failure(workDataOf(KEY_SUMMARY to (err.message ?: "Autonomous training error")))
            }
        }
    }

    companion object {
        const val KEY_REASON = "training_reason"
        const val KEY_ASSETS_STUDIED = "assets_studied"
        const val KEY_HEADLINES_STUDIED = "headlines_studied"
        const val KEY_BARS_TRAINED = "bars_trained"
        const val KEY_TERMS_LEARNED = "terms_learned"
        const val KEY_SUMMARY = "summary"

        const val REASON_CONTINUOUS_15M = "continuous_15m_background_learning"
        const val REASON_CHARGING_DEEP = "charging_deep_autonomous_learning"
        const val REASON_BIWEEKLY_PERIODIC = "biweekly_autonomous_curriculum"
        const val REASON_OVERDUE_CATCHUP = "biweekly_overdue_catchup"
        const val REASON_BG_CATCHUP = "background_overdue_catchup"

        private const val MAX_RETRY_ATTEMPTS = 3
    }
}

/**
 * Coordinates continuous background learning, charging-only deep training, biweekly validation,
 * overdue catch-up, and Play-compliant battery optimization telemetry across Phone & Tablet.
 */
object AutonomousLmTrainingScheduler {

    const val BIWEEKLY_INTERVAL_DAYS = 14
    const val BACKGROUND_INTERVAL_MINUTES = 120L
    const val CHARGING_DEEP_INTERVAL_HOURS = 2L
    const val BACKGROUND_CATCHUP_HOURS = 2L
    const val UNIQUE_PERIODIC_WORK_NAME = "tradepulse_biweekly_autonomous_lm_learning"
    const val UNIQUE_CONTINUOUS_BG_WORK_NAME = "tradepulse_continuous_bg_lm_learning_15m"
    const val UNIQUE_CHARGING_DEEP_WORK_NAME = "tradepulse_charging_deep_lm_learning"
    const val UNIQUE_CATCHUP_WORK_NAME = "tradepulse_overdue_autonomous_lm_learning"
    const val UNIQUE_BG_CATCHUP_WORK_NAME = "tradepulse_bg_catchup_autonomous_lm_learning"

    private const val PREFS_NAME = "tradepulse_autonomous_lm_schedule"
    private const val PREF_CYCLES = "cycles_completed"
    private const val PREF_LAST_TRAIN_MS = "last_trained_epoch_ms"
    private const val PREF_SUMMARY_ID = "last_summary_id"
    private const val PREF_SUMMARY_EN = "last_summary_en"
    private const val PREF_LAST_BATTERY_MODE = "last_battery_mode"
    private val BIWEEKLY_MS = TimeUnit.DAYS.toMillis(BIWEEKLY_INTERVAL_DAYS.toLong())
    private val BG_CATCHUP_MS = TimeUnit.HOURS.toMillis(BACKGROUND_CATCHUP_HOURS)

    fun readBatteryTelemetry(context: Context): DeviceBatteryTelemetry {
        val appCtx = context.applicationContext
        val batteryIntent = runCatching {
            appCtx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()

        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100)?.takeIf { it > 0 } ?: 100
        val batteryPct = if (level >= 0) ((level * 100f) / scale).toInt().coerceIn(0, 100) else 80

        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val plugged = batteryIntent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val isCharging = plugged != 0 ||
            status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        val pm = appCtx.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val isPowerSave = runCatching { pm?.isPowerSaveMode == true }.getOrDefault(false)
        val isIgnoringOpt = runCatching {
            pm?.isIgnoringBatteryOptimizations(appCtx.packageName) == true
        }.getOrDefault(false)

        val mode = when {
            isCharging -> BackgroundBatteryMode.CHARGING_OPTIMAL
            isPowerSave || batteryPct < 20 -> BackgroundBatteryMode.ECO_POWER_SAVER
            else -> BackgroundBatteryMode.HEALTHY_AUTONOMOUS
        }
        return DeviceBatteryTelemetry(
            batteryPct = batteryPct,
            isCharging = isCharging,
            isPowerSaveMode = isPowerSave,
            isIgnoringBatteryOptimizations = isIgnoringOpt,
            mode = mode
        )
    }

    /**
     * Play-policy-compliant helper redirecting the user to Android's Battery Optimization
     * settings screen where they can manually choose "Unrestricted" if their tablet Doze policy
     * restricts background sync (never uses restricted REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).
     */
    fun openBatteryOptimizationSettings(context: Context): Boolean {
        val appCtx = context.applicationContext
        val intents = buildList {
            add(
                Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
            add(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", appCtx.packageName, null)
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        }
        for (intent in intents) {
            val launched = runCatching {
                if (intent.resolveActivity(appCtx.packageManager) != null || Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    appCtx.startActivity(intent)
                    true
                } else false
            }.getOrDefault(false)
            if (launched) return true
        }
        return false
    }

    /**
     * Pillar 7: Battery-safe periodic background learning — scheduled ONLY while charging + idle
     * (every 2 hours) instead of waking the radio/CPU every 15 minutes on battery.
     */
    fun scheduleContinuousBackgroundLearning(context: Context) {
        val constraintsBuilder = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .setRequiresCharging(true)
            .setRequiresBatteryNotLow(true)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            constraintsBuilder.setRequiresDeviceIdle(true)
        }
        val constraints = constraintsBuilder.build()

        val continuousRequest = PeriodicWorkRequestBuilder<AutonomousLmTrainingWorker>(
            repeatInterval = BACKGROUND_INTERVAL_MINUTES,
            repeatIntervalTimeUnit = TimeUnit.MINUTES,
            flexTimeInterval = 30L,
            flexTimeIntervalUnit = TimeUnit.MINUTES
        )
            .setConstraints(constraints)
            .setInputData(workDataOf(AutonomousLmTrainingWorker.KEY_REASON to AutonomousLmTrainingWorker.REASON_CHARGING_DEEP))
            .build()

        runCatching {
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                UNIQUE_CONTINUOUS_BG_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                continuousRequest
            )
        }
    }

    /**
     * Registers a charging-only deep learning worker (every 2 hours while connected & charging),
     * letting rarely-opened tablets study full 10-asset OHLCV history with zero battery impact.
     */
    fun scheduleChargingDeepLearning(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .setRequiresCharging(true)
            .setRequiresBatteryNotLow(true)
            .build()

        val chargingRequest = PeriodicWorkRequestBuilder<AutonomousLmTrainingWorker>(
            repeatInterval = CHARGING_DEEP_INTERVAL_HOURS,
            repeatIntervalTimeUnit = TimeUnit.HOURS,
            flexTimeInterval = 30L,
            flexTimeIntervalUnit = TimeUnit.MINUTES
        )
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15L, TimeUnit.MINUTES)
            .setInputData(workDataOf(AutonomousLmTrainingWorker.KEY_REASON to AutonomousLmTrainingWorker.REASON_CHARGING_DEEP))
            .build()

        runCatching {
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                UNIQUE_CHARGING_DEEP_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                chargingRequest
            )
        }
    }

    /**
     * Registers a battery-friendly periodic background worker that runs every 14 days (2 weeks)
     * whenever the device has an active network connection and healthy battery level.
     */
    fun scheduleBiweeklySelfLearning(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .setRequiresBatteryNotLow(true)
            .build()

        val periodicRequest = PeriodicWorkRequestBuilder<AutonomousLmTrainingWorker>(
            repeatInterval = BIWEEKLY_INTERVAL_DAYS.toLong(),
            repeatIntervalTimeUnit = TimeUnit.DAYS,
            flexTimeInterval = 24L,
            flexTimeIntervalUnit = TimeUnit.HOURS
        )
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30L, TimeUnit.MINUTES)
            .setInputData(workDataOf(AutonomousLmTrainingWorker.KEY_REASON to AutonomousLmTrainingWorker.REASON_BIWEEKLY_PERIODIC))
            .build()

        runCatching {
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                UNIQUE_PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                periodicRequest
            )
        }
    }

    /**
     * Enqueues a catch-up job if the 14-day biweekly curriculum window was missed.
     */
    fun enqueueCatchUpIfOverdue(context: Context, nowMs: Long = System.currentTimeMillis()): Boolean {
        val status = readScheduleStatus(context, nowMs)
        val overdue = status.lastTrainedEpochMs > 0L && (nowMs - status.lastTrainedEpochMs) >= BIWEEKLY_MS
        if (!overdue) return false

        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = OneTimeWorkRequestBuilder<AutonomousLmTrainingWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10L, TimeUnit.MINUTES)
            .setInputData(workDataOf(AutonomousLmTrainingWorker.KEY_REASON to AutonomousLmTrainingWorker.REASON_OVERDUE_CATCHUP))
            .build()

        runCatching {
            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                UNIQUE_CATCHUP_WORK_NAME,
                ExistingWorkPolicy.KEEP,
                request
            )
        }
        return true
    }

    /**
     * Enqueues an immediate background catch-up job whenever >= 2 hours have elapsed since
     * the last background cycle (or on first install before cycle 1 has completed).
     */
    fun enqueueBackgroundCatchUpIfNeeded(
        context: Context,
        nowMs: Long = System.currentTimeMillis(),
        minElapsedMs: Long = BG_CATCHUP_MS
    ): Boolean {
        val status = readScheduleStatus(context, nowMs)
        val due = status.lastTrainedEpochMs == 0L || (nowMs - status.lastTrainedEpochMs) >= minElapsedMs
        if (!due) return false

        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = OneTimeWorkRequestBuilder<AutonomousLmTrainingWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 5L, TimeUnit.MINUTES)
            .setInputData(workDataOf(AutonomousLmTrainingWorker.KEY_REASON to AutonomousLmTrainingWorker.REASON_BG_CATCHUP))
            .build()

        runCatching {
            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                UNIQUE_BG_CATCHUP_WORK_NAME,
                ExistingWorkPolicy.KEEP,
                request
            )
        }
        return true
    }

    fun recordCycleCompleted(
        context: Context,
        summaryId: String,
        summaryEn: String,
        completedAtMillis: Long = System.currentTimeMillis(),
        batteryMode: BackgroundBatteryMode = BackgroundBatteryMode.HEALTHY_AUTONOMOUS
    ) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val nextCount = prefs.getInt(PREF_CYCLES, 0) + 1
        prefs.edit()
            .putInt(PREF_CYCLES, nextCount)
            .putLong(PREF_LAST_TRAIN_MS, completedAtMillis)
            .putString(PREF_SUMMARY_ID, summaryId)
            .putString(PREF_SUMMARY_EN, summaryEn)
            .putString(PREF_LAST_BATTERY_MODE, batteryMode.name)
            .apply()
    }

    fun readScheduleStatus(
        context: Context,
        nowMs: Long = System.currentTimeMillis()
    ): AutonomousLearningScheduleStatus {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val cycles = prefs.getInt(PREF_CYCLES, 0)
        val lastMs = prefs.getLong(PREF_LAST_TRAIN_MS, 0L)
        val nextMs = if (lastMs > 0L) lastMs + BIWEEKLY_MS else nowMs + BIWEEKLY_MS
        val modeName = prefs.getString(PREF_LAST_BATTERY_MODE, BackgroundBatteryMode.HEALTHY_AUTONOMOUS.name)
        val mode = BackgroundBatteryMode.entries.firstOrNull { it.name == modeName }
            ?: BackgroundBatteryMode.HEALTHY_AUTONOMOUS
        return AutonomousLearningScheduleStatus(
            intervalDays = BIWEEKLY_INTERVAL_DAYS,
            cyclesCompleted = cycles,
            lastTrainedEpochMs = lastMs,
            nextScheduledEpochMs = nextMs,
            lastSummaryId = prefs.getString(PREF_SUMMARY_ID, "").orEmpty(),
            lastSummaryEn = prefs.getString(PREF_SUMMARY_EN, "").orEmpty(),
            lastBatteryMode = mode
        )
    }

    fun readBackgroundLearningHealth(
        context: Context,
        nowMs: Long = System.currentTimeMillis()
    ): BackgroundLearningHealthSnapshot {
        val schedule = readScheduleStatus(context, nowMs)
        val battery = readBatteryTelemetry(context)
        val nextCatchUp = if (schedule.lastTrainedEpochMs > 0L) {
            schedule.lastTrainedEpochMs + TimeUnit.MINUTES.toMillis(BACKGROUND_INTERVAL_MINUTES)
        } else {
            nowMs
        }
        return BackgroundLearningHealthSnapshot(
            schedule = schedule,
            battery = battery,
            nextCatchUpDueEpochMs = nextCatchUp
        )
    }
}
