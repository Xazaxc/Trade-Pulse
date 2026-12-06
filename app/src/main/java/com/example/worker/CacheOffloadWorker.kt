package com.example.worker

import android.content.Context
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
import com.example.data.local.CacheLimitPolicy
import com.example.data.local.CloudArchiveUploader
import com.example.data.local.FirebaseCacheOffloadService
import com.example.data.local.FirebaseStorageArchiveUploader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * Jetpack WorkManager background worker that continuously guards local cache ceilings and
 * automatically offloads excess historical OHLCV candles and learning logs to Firebase Storage
 * so intensive multi-asset market analysis remains fast and memory-stable.
 */
class CacheOffloadWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val reason = inputData.getString(KEY_TRIGGER_REASON) ?: REASON_PERIODIC
        val forceRun = inputData.getBoolean(KEY_FORCE_RUN, false)

        val uploader = testUploaderOverride ?: FirebaseStorageArchiveUploader()
        val policy = testPolicyOverride ?: CacheLimitPolicy()
        val service = FirebaseCacheOffloadService(
            context = applicationContext,
            uploader = uploader,
            policy = policy
        )

        val outcome = runCatching {
            service.evaluateAndOffloadIfNeeded(
                reason = reason,
                forceRun = forceRun
            )
        }.getOrElse { err ->
            return if (runAttemptCount < MAX_RETRY_ATTEMPTS) {
                Result.retry()
            } else {
                Result.failure(workDataOf(KEY_RESULT_MESSAGE to (err.message ?: "Offload error")))
            }
        }

        if (outcome.shouldRetry && runAttemptCount < MAX_RETRY_ATTEMPTS) {
            return Result.retry()
        }

        return Result.success(
            workDataOf(
                KEY_PERFORMED_WORK to outcome.performedWork,
                KEY_UPLOADED_TO_STORAGE to outcome.uploadedToFirebaseStorage,
                KEY_OFFLOADED_CANDLES to outcome.offloadedCandles,
                KEY_OFFLOADED_EPISODES to outcome.offloadedEpisodes,
                KEY_PRUNED_ROWS to outcome.prunedRows,
                KEY_STORAGE_PATH to (outcome.storagePath ?: ""),
                KEY_BEFORE_MB to outcome.beforeMb,
                KEY_AFTER_MB to outcome.afterMb,
                KEY_RESULT_MESSAGE to outcome.message
            )
        )
    }

    companion object {
        const val KEY_TRIGGER_REASON = "trigger_reason"
        const val KEY_FORCE_RUN = "force_run"
        const val KEY_PERFORMED_WORK = "performed_work"
        const val KEY_UPLOADED_TO_STORAGE = "uploaded_to_storage"
        const val KEY_OFFLOADED_CANDLES = "offloaded_candles"
        const val KEY_OFFLOADED_EPISODES = "offloaded_episodes"
        const val KEY_PRUNED_ROWS = "pruned_rows"
        const val KEY_STORAGE_PATH = "storage_path"
        const val KEY_BEFORE_MB = "before_mb"
        const val KEY_AFTER_MB = "after_mb"
        const val KEY_RESULT_MESSAGE = "result_message"

        const val REASON_PERIODIC = "periodic_cache_guard"
        const val REASON_INTENSIVE_ANALYSIS = "intensive_market_analysis"
        const val REASON_APP_STARTUP = "app_startup_check"

        private const val MAX_RETRY_ATTEMPTS = 3

        @Volatile
        internal var testUploaderOverride: CloudArchiveUploader? = null

        @Volatile
        internal var testPolicyOverride: CacheLimitPolicy? = null
    }
}

/**
 * Coordinates both periodic WorkManager maintenance and on-demand offload scheduling whenever
 * intensive market analysis pushes local Room / disk caches beyond safe ceilings.
 */
object CacheOffloadScheduler {

    const val UNIQUE_PERIODIC_WORK_NAME = "tradepulse_periodic_firebase_cache_offload"
    const val UNIQUE_IMMEDIATE_WORK_NAME = "tradepulse_immediate_firebase_cache_offload"

    private const val MIN_CHECK_INTERVAL_MS = 60_000L

    @Volatile
    private var lastThresholdCheckMs: Long = 0L

    /**
     * Registers a battery-friendly periodic background worker (every 6 hours with 30-min flex)
     * that requires network connectivity before offloading excess cache to Firebase Storage.
     */
    fun schedulePeriodicCacheManagement(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .setRequiresBatteryNotLow(true)
            .build()

        val periodicRequest = PeriodicWorkRequestBuilder<CacheOffloadWorker>(
            repeatInterval = 6L,
            repeatIntervalTimeUnit = TimeUnit.HOURS,
            flexTimeInterval = 30L,
            flexTimeIntervalUnit = TimeUnit.MINUTES
        )
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15L, TimeUnit.MINUTES)
            .setInputData(workDataOf(CacheOffloadWorker.KEY_TRIGGER_REASON to CacheOffloadWorker.REASON_PERIODIC))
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
     * Evaluates local cache footprint off the main thread and enqueues a deduplicated immediate
     * WorkManager offload job whenever cache limits are crossed during intensive market analysis.
     */
    suspend fun checkAndEnqueueIfOverLimit(
        context: Context,
        reason: String = CacheOffloadWorker.REASON_INTENSIVE_ANALYSIS,
        policy: CacheLimitPolicy = CacheLimitPolicy(),
        bypassThrottle: Boolean = false
    ): Boolean = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (!bypassThrottle && (now - lastThresholdCheckMs) < MIN_CHECK_INTERVAL_MS) {
            return@withContext false
        }
        lastThresholdCheckMs = now

        val service = FirebaseCacheOffloadService(context.applicationContext, policy = policy)
        val footprint = service.measureLocalFootprint()
        if (!footprint.exceedsSoftLimit(policy)) {
            return@withContext false
        }
        enqueueImmediateOffload(context, reason = reason, forceRun = false)
        true
    }

    /**
     * Enqueues a single deduplicated background WorkManager job to offload excess data to
     * Firebase Storage with exponential backoff on transient failures.
     */
    fun enqueueImmediateOffload(
        context: Context,
        reason: String = CacheOffloadWorker.REASON_INTENSIVE_ANALYSIS,
        forceRun: Boolean = false
    ) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = OneTimeWorkRequestBuilder<CacheOffloadWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30L, TimeUnit.SECONDS)
            .setInputData(
                workDataOf(
                    CacheOffloadWorker.KEY_TRIGGER_REASON to reason,
                    CacheOffloadWorker.KEY_FORCE_RUN to forceRun
                )
            )
            .build()

        runCatching {
            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                UNIQUE_IMMEDIATE_WORK_NAME,
                ExistingWorkPolicy.KEEP,
                request
            )
        }
    }
}
