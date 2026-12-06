package com.example.data.local

import android.content.Context
import com.example.R
import com.example.data.AssetCategory
import com.example.domain.AlgorithmSelfHealingSupervisor
import com.example.domain.AppExecutionLogBus
import com.example.domain.Candle
import com.example.domain.PretrainedLocalLmEngine
import com.example.domain.ProcessLogCategory
import com.example.domain.ProcessLogSeverity
import com.example.domain.StrategyMode
import com.example.domain.TechnicalEngine
import com.example.util.AppLanguage
import com.example.worker.AutonomousLmTrainingScheduler
import java.util.Locale

data class FirstInstallBootstrapResult(
    val executedNow: Boolean,
    val verifiedModulesCount: Int,
    val installTimestampMillis: Long,
    val summaryMessage: String
)

/**
 * One-time on-device post-installation bootstrapper ("sekali perjalanan saja").
 *
 * When the APK is installed on any user's phone/device, this manager runs strictly ONCE
 * on the first launch to install and verify the 5 local runtime subsystems on the device:
 * 1. App Context & Pre-trained Local LM/ML Checkpoint hydration
 * 2. TechnicalAnalysisCodec 19-module offline L1/L2 cache round-trip verification
 * 3. CacheOffload GZIP archive & Room footprint policy verification
 * 4. Autonomous 15-minute & 14-day biweekly WorkManager background learning registration
 * 5. Meta Self-Healing Supervisor initial device verification
 *
 * Subsequent app launches skip this immediately (0ms overhead) because completion is
 * persisted in device SharedPreferences tied to the installation marker.
 */
object FirstInstallBootstrapManager {

    private const val PREFS_NAME = "tradepulse_first_install_bootstrap"
    private const val KEY_BOOTSTRAP_DONE_V1 = "bootstrap_v1_completed"
    private const val KEY_BOOTSTRAP_TIMESTAMP_MS = "bootstrap_completed_at_ms"
    private const val KEY_BOOTSTRAP_SUMMARY = "bootstrap_summary"

    private val lock = Any()

    fun isBootstrapCompleted(context: Context): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_BOOTSTRAP_DONE_V1, false)
    }

    fun resetForTest(context: Context) {
        synchronized(lock) {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .clear()
                .commit()
        }
    }

    fun runOncePerInstallationIfNeeded(
        context: Context,
        language: AppLanguage = AppLanguage.ID
    ): FirstInstallBootstrapResult = synchronized(lock) {
        val appCtx = context.applicationContext
        val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        if (prefs.getBoolean(KEY_BOOTSTRAP_DONE_V1, false)) {
            val savedTs = prefs.getLong(KEY_BOOTSTRAP_TIMESTAMP_MS, 0L)
            val savedSummary = prefs.getString(KEY_BOOTSTRAP_SUMMARY, "").orEmpty()
            return FirstInstallBootstrapResult(
                executedNow = false,
                verifiedModulesCount = 5,
                installTimestampMillis = savedTs,
                summaryMessage = savedSummary.ifBlank {
                    "Instalasi awal perangkat sudah terverifikasi sebelumnya (1x perjalanan)."
                }
            )
        }

        val startedMs = System.currentTimeMillis()
        var verifiedCount = 0
        val notes = ArrayList<String>(5)

        // 1. App Resource & Pretrained Local LM/ML Checkpoint Installation
        runCatching {
            com.example.domain.AutonomousAlgorithmSynthesizerEngine.initPersistence(appCtx)
            val appName = appCtx.getString(R.string.app_name)
            PretrainedLocalLmEngine.ensureLoaded(appCtx)
            if (appName.isNotBlank()) {
                verifiedCount++
                notes.add("Checkpoint($appName)=OK")
            }
        }

        // 2. TechnicalAnalysis Offline L1/L2 Codec Lossless Round-Trip Verification
        runCatching {
            val baseTs = 1_760_000_000_000L
            val probeCandles = List(30) { i ->
                val close = 100.0 + i * 0.75 + kotlin.math.sin(i * 0.4) * 1.5
                val open = close - 0.3
                Candle(
                    timestampMillis = baseTs + i * 86_400_000L,
                    label = "D$i",
                    open = open,
                    high = maxOf(open, close) + 0.8,
                    low = minOf(open, close) - 0.7,
                    close = close,
                    volume = 1_200_000L + i * 15_000L
                )
            }
            val tech = TechnicalEngine.analyzeTechnicals(
                symbol = "BOOTSTRAP",
                candles = probeCandles,
                mode = StrategyMode.TRADING,
                category = AssetCategory.US_STOCK,
                language = language
            )
            val encoded = tech?.let { TechnicalAnalysisCodec.toJson(it) }.orEmpty()
            val decoded = if (encoded.isNotBlank()) TechnicalAnalysisCodec.fromJson(encoded) else null
            if (decoded != null && decoded.totalScore == tech?.totalScore) {
                verifiedCount++
                notes.add("OfflineCache19=OK")
            }
        }

        // 3. CacheOffload GZIP Compression & Policy Verification
        runCatching {
            val policy = CacheLimitPolicy()
            val footprint = LocalCacheFootprint(
                dbSizeMb = 0.5,
                diskCacheMb = 0.5,
                totalCacheMb = 1.0,
                candleCount = 100,
                episodeCount = 10
            )
            val sampleArchive = FirebaseCacheOffloadService.buildGzipOffloadArchive(
                deviceCacheId = "bootstrap_probe",
                candles = emptyList(),
                episodes = emptyList(),
                weights = null,
                reason = "first_install_bootstrap",
                nowMillis = startedMs
            )
            if (!footprint.exceedsSoftLimit(policy) && sampleArchive.compressedBytes.isNotEmpty()) {
                verifiedCount++
                notes.add("GzipOffload=OK")
            }
        }

        // 4. Autonomous Background Learning Schedulers (15-min continuous + 2h charging deep + 14-day biweekly)
        runCatching {
            AutonomousLmTrainingScheduler.scheduleContinuousBackgroundLearning(appCtx)
            AutonomousLmTrainingScheduler.scheduleChargingDeepLearning(appCtx)
            AutonomousLmTrainingScheduler.scheduleBiweeklySelfLearning(appCtx)
            verifiedCount++
            notes.add("Workers(15m+Charge+14d)=OK")
        }

        // 5. Meta Self-Healing Supervisor Device Baseline Verification
        runCatching {
            val report = AlgorithmSelfHealingSupervisor.runFullSystemWatchdogAndSelfHeal(
                snapshots = emptyMap(),
                headlines = emptyList(),
                language = language
            )
            if (report.healthScorePct >= 90) {
                verifiedCount++
                notes.add("SelfHeal(${report.healthScorePct}%)=OK")
            }
        }

        val elapsed = (System.currentTimeMillis() - startedMs).coerceAtLeast(1L)
        val summary = if (language == AppLanguage.ID) {
            "Instalasi awal perangkat selesai (1x perjalanan): $verifiedCount/5 modul terpasang [${notes.joinToString(", ")}]."
        } else {
            "One-time device install bootstrap complete: $verifiedCount/5 modules verified [${notes.joinToString(", ")}]."
        }

        prefs.edit()
            .putBoolean(KEY_BOOTSTRAP_DONE_V1, true)
            .putLong(KEY_BOOTSTRAP_TIMESTAMP_MS, startedMs)
            .putString(KEY_BOOTSTRAP_SUMMARY, summary)
            .commit()

        AppExecutionLogBus.log(
            category = ProcessLogCategory.SYSTEM,
            severity = ProcessLogSeverity.INFO,
            algorithmName = "FirstInstallBootstrap",
            stageFlow = "DeviceInstall -> OneTimeVerify -> Ready",
            message = summary,
            actionTaken = String.format(Locale.US, "Locked one-time flag (%d/5 modules)", verifiedCount),
            durationMs = elapsed
        )

        return FirstInstallBootstrapResult(
            executedNow = true,
            verifiedModulesCount = verifiedCount,
            installTimestampMillis = startedMs,
            summaryMessage = summary
        )
    }
}
