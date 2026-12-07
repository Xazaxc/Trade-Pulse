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
import com.example.data.MarketAssetSnapshot
import com.example.data.MarketDataRepository
import com.example.data.PriceAlertRule
import com.example.data.PriceAlertType
import com.example.data.ResolvedAsset
import com.example.data.SymbolResolver
import com.example.data.TradingFeaturesRepository
import com.example.data.local.AppPreferencesStore
import com.example.data.local.TradePulseDatabase
import com.example.domain.Candle
import com.example.domain.ChartIndicatorEngine
import java.util.Locale
import java.util.concurrent.TimeUnit

data class AlertTriggerEvaluation(
    val triggered: Boolean,
    val title: String,
    val body: String
)

/**
 * Pure, deterministic alert trigger evaluator supporting Price S/R crosses, Wilder RSI(14)
 * overbought/oversold zones, and 20-bar Volume Breakout ratios with anti-spam cooldown.
 */
object PriceAlertEvaluator {

    const val DEFAULT_COOLDOWN_MS = 45L * 60L * 1000L // 45 minutes

    @JvmOverloads
    fun evaluate(
        alert: PriceAlertRule,
        livePrice: Double,
        candles: List<Candle>,
        nowMillis: Long = System.currentTimeMillis(),
        cooldownMillis: Long = DEFAULT_COOLDOWN_MS,
        useClosedBarOnly: Boolean = false
    ): AlertTriggerEvaluation {
        if (!alert.enabled || !livePrice.isFinite() || livePrice <= 0.0 || alert.threshold <= 0.0) {
            return AlertTriggerEvaluation(false, "", "")
        }
        if (alert.lastTriggeredAtMillis > 0L && (nowMillis - alert.lastTriggeredAtMillis) < cooldownMillis) {
            return AlertTriggerEvaluation(false, "", "")
        }
        val structuralCandles = if (useClosedBarOnly && candles.size > 21) candles.dropLast(1) else candles
        val type = alert.alertTypeEnum()
        return when (type) {
            PriceAlertType.PRICE_ABOVE -> {
                if (livePrice >= alert.threshold) {
                    AlertTriggerEvaluation(
                        triggered = true,
                        title = "${alert.symbol} Breakout Resistance",
                        body = "Harga ${alert.symbol} menembus batas atas ${fmt(alert.threshold)} (sekarang ${fmt(livePrice)})."
                    )
                } else AlertTriggerEvaluation(false, "", "")
            }

            PriceAlertType.PRICE_BELOW -> {
                if (livePrice <= alert.threshold) {
                    AlertTriggerEvaluation(
                        triggered = true,
                        title = "${alert.symbol} Tembus Support",
                        body = "Harga ${alert.symbol} turun melewati batas bawah ${fmt(alert.threshold)} (sekarang ${fmt(livePrice)})."
                    )
                } else AlertTriggerEvaluation(false, "", "")
            }

            PriceAlertType.RSI_OVERBOUGHT -> {
                val rsi = ChartIndicatorEngine.computeRsiSeries(structuralCandles, 14).values.lastOrNull()
                if (rsi != null && rsi.isFinite() && rsi >= alert.threshold) {
                    AlertTriggerEvaluation(
                        triggered = true,
                        title = "${alert.symbol} RSI Overbought (${fmt1(rsi)})",
                        body = "RSI(14) ${alert.symbol} memasuki zona jenuh beli >= ${fmt1(alert.threshold)} di harga ${fmt(livePrice)}."
                    )
                } else AlertTriggerEvaluation(false, "", "")
            }

            PriceAlertType.RSI_OVERSOLD -> {
                val rsi = ChartIndicatorEngine.computeRsiSeries(structuralCandles, 14).values.lastOrNull()
                if (rsi != null && rsi.isFinite() && rsi <= alert.threshold) {
                    AlertTriggerEvaluation(
                        triggered = true,
                        title = "${alert.symbol} RSI Oversold (${fmt1(rsi)})",
                        body = "RSI(14) ${alert.symbol} memasuki zona jenuh jual <= ${fmt1(alert.threshold)} di harga ${fmt(livePrice)}."
                    )
                } else AlertTriggerEvaluation(false, "", "")
            }

            PriceAlertType.VOLUME_BREAKOUT -> {
                if (structuralCandles.size < 5) return AlertTriggerEvaluation(false, "", "")
                val latestVol = structuralCandles.last().volume.toDouble()
                val prior = structuralCandles.dropLast(1).takeLast(20).map { it.volume.toDouble() }.filter { it > 0.0 }
                if (prior.isEmpty() || latestVol <= 0.0) return AlertTriggerEvaluation(false, "", "")
                val avgVol = prior.average()
                val ratio = latestVol / avgVol
                if (ratio.isFinite() && ratio >= alert.threshold) {
                    AlertTriggerEvaluation(
                        triggered = true,
                        title = "${alert.symbol} Volume Breakout (${fmt1(ratio)}x)",
                        body = "Volume ${alert.symbol} melonjak ${fmt1(ratio)}x rata-rata 20 bar (target >= ${fmt1(alert.threshold)}x) di harga ${fmt(livePrice)}."
                    )
                } else AlertTriggerEvaluation(false, "", "")
            }
        }
    }

    private fun fmt(v: Double): String = if (v >= 1000.0) String.format(Locale.US, "%,.2f", v) else String.format(Locale.US, "%.4f", v)
    private fun fmt1(v: Double): String = String.format(Locale.US, "%.1f", v)
}

/**
 * Background Jetpack WorkManager worker that periodically checks active user price, RSI, and
 * volume breakout alerts PLUS synchronized high-conviction "MUST ACT TODAY" signals from
 * [UnifiedExecutionTimingEngine] via [TradeSignalNotificationGate] with strict anti-spam caps.
 */
class MarketPriceAlertWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val featuresRepo = TradingFeaturesRepository(applicationContext)
        val activeAlerts = featuresRepo.getCachedEnabledAlertsForWorker()
        val marketRepo = MarketDataRepository(applicationContext, com.example.data.GeminiAiService())
        val groupedBySymbol = activeAlerts.groupBy { it.tvSymbol }
        var triggeredCount = 0
        val now = System.currentTimeMillis()
        val fetchedSnapshots = LinkedHashMap<String, MarketAssetSnapshot>()

        // 1. Evaluate explicit user alerts
        for ((_, alertsForAsset) in groupedBySymbol) {
            val asset = alertsForAsset.first().toResolvedAsset()
            val snapshot = runCatching {
                marketRepo.fetchAssetSnapshot(asset = asset, includeDailyHistory = true)
            }.getOrNull() ?: continue

            fetchedSnapshots[asset.tvSymbol.uppercase()] = snapshot
            val livePrice = snapshot.lastPrice
            val candles = snapshot.dailyCandles

            for (alert in alertsForAsset) {
                val eval = PriceAlertEvaluator.evaluate(
                    alert = alert,
                    livePrice = livePrice,
                    candles = candles,
                    nowMillis = now,
                    useClosedBarOnly = true
                )
                if (eval.triggered) {
                    val notifId = (alert.id.hashCode() and 0x7fffffff)
                    PriceAlertNotificationHelper.postMarketAlertNotification(
                        context = applicationContext,
                        notificationId = notifId,
                        title = eval.title,
                        body = eval.body,
                        targetTvSymbol = asset.tvSymbol,
                        targetSymbol = asset.symbol
                    )
                    featuresRepo.markAlertTriggered(alert.id, now)
                    triggeredCount++
                }
            }
        }

        // 2. Always check user holdings, watchlist, and flagship market leaders via strict anti-spam gate
        val db = TradePulseDatabase.getInstance(applicationContext)
        val holdingAssets = runCatching {
            db.userHoldingDao().getAllHoldings().map {
                SymbolResolver.resolveAssetSymbol(it.tvSymbol.ifBlank { it.symbol })
            }
        }.getOrDefault(emptyList())
        val watchlistAssets = runCatching {
            db.localPortfolioDao().getAllWatchlist().map {
                SymbolResolver.resolveAssetSymbol(it.tvSymbol.ifBlank { it.symbol })
            }
        }.getOrDefault(emptyList())
        val prioritizedTvSymbols = (holdingAssets + watchlistAssets)
            .map { it.tvSymbol.uppercase() }
            .toSet()

        val flagshipAssets = SymbolResolver.DEFAULT_MARKET_LIST_SYMBOLS
            .take(6)
            .mapNotNull { sym -> SymbolResolver.POPULAR_ASSETS_INDEX.find { it.symbol == sym } }

        val candidateAssets: List<ResolvedAsset> = (holdingAssets + watchlistAssets + flagshipAssets)
            .distinctBy { it.tvSymbol.uppercase() }
            .take(10)

        for (asset in candidateAssets) {
            val key = asset.tvSymbol.uppercase()
            if (fetchedSnapshots.containsKey(key)) continue
            val snapshot = runCatching {
                marketRepo.fetchAssetSnapshot(asset = asset, includeDailyHistory = true)
            }.getOrNull() ?: continue
            fetchedSnapshots[key] = snapshot
        }

        val prefs = runCatching { AppPreferencesStore(applicationContext).load() }.getOrNull()
        val smartDispatches = runCatching {
            TradeSignalNotificationGate.evaluateAndNotifyFromSnapshots(
                context = applicationContext,
                snapshots = fetchedSnapshots.values,
                prioritizedTvSymbols = prioritizedTvSymbols,
                language = prefs?.language ?: com.example.util.AppLanguage.ID,
                mode = prefs?.strategyMode ?: com.example.domain.StrategyMode.TRADING,
                nowMillis = now
            )
        }.getOrDefault(emptyList())

        triggeredCount += smartDispatches.size

        return Result.success(
            workDataOf(
                KEY_CHECKED_COUNT to (activeAlerts.size + fetchedSnapshots.size),
                KEY_TRIGGERED_COUNT to triggeredCount
            )
        )
    }

    companion object {
        const val KEY_CHECKED_COUNT = "checked_alerts_count"
        const val KEY_TRIGGERED_COUNT = "triggered_alerts_count"
    }
}

object MarketPriceAlertScheduler {
    const val UNIQUE_PERIODIC_ALERT_WORK = "tradepulse_periodic_market_price_alerts"
    const val UNIQUE_IMMEDIATE_ALERT_WORK = "tradepulse_immediate_market_price_alerts"

    fun schedulePeriodicMonitoring(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = PeriodicWorkRequestBuilder<MarketPriceAlertWorker>(
            repeatInterval = 15L,
            repeatIntervalTimeUnit = TimeUnit.MINUTES
        )
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 5L, TimeUnit.MINUTES)
            .build()

        runCatching {
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                UNIQUE_PERIODIC_ALERT_WORK,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }

    fun cancelPeriodicMonitoring(context: Context) {
        runCatching {
            WorkManager.getInstance(context.applicationContext).cancelUniqueWork(UNIQUE_PERIODIC_ALERT_WORK)
        }
    }

    fun runImmediateAlertCheck(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = OneTimeWorkRequestBuilder<MarketPriceAlertWorker>()
            .setConstraints(constraints)
            .build()

        runCatching {
            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                UNIQUE_IMMEDIATE_ALERT_WORK,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }
    }
}
