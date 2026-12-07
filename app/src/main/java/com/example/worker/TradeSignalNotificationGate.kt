package com.example.worker

import android.content.Context
import android.content.SharedPreferences
import com.example.data.AssetCategory
import com.example.data.MarketAssetSnapshot
import com.example.data.ResolvedAsset
import com.example.domain.ActionableTradeTimingPlan
import com.example.domain.AssetMarketProfile
import com.example.domain.BacktestSignalVerdict
import com.example.domain.Candle
import com.example.domain.StrategyMode
import com.example.domain.TradeExecutionAction
import com.example.domain.UnifiedExecutionTimingEngine
import com.example.ui.components.MarketSessionHelper
import com.example.util.AppLanguage
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class SmartSignalNotificationDispatch(
    val tvSymbol: String,
    val symbol: String,
    val direction: String,
    val convictionScore: Int,
    val title: String,
    val body: String,
    val plan: ActionableTradeTimingPlan
)

data class SmartSignalGateEvaluation(
    val allowed: Boolean,
    val reason: String,
    val dispatch: SmartSignalNotificationDispatch? = null
)

/**
 * Synchronized, high-conviction, anti-spam smart trade signal notification gate.
 *
 * Only emits a notification when [UnifiedExecutionTimingEngine] produces a genuine
 * "MUST ACT TODAY" signal (strong technical + candlestick ensemble + walk-forward alignment + R:R >= 1.6),
 * and enforces strict throttling persisted in SharedPreferences so background WorkManager &
 * foreground ViewModel refreshes never spam the user:
 * - Minimum conviction >= 76 and Risk:Reward >= 1.6
 * - Never emits on [BacktestSignalVerdict.UNRELIABLE_REGIME]
 * - Per-(tvSymbol, direction) cooldown >= 20 hours
 * - Max 1 notification per tvSymbol per local calendar day
 * - Max 3 smart trade notifications globally per local calendar day
 */
object TradeSignalNotificationGate {

    private const val PREFS_NAME = "tradepulse_smart_signal_gate_v1"
    private const val KEY_HISTORY_JSON = "dispatch_history_v1"

    const val MIN_CONVICTION_SCORE = 76
    const val MIN_RISK_REWARD_RATIO = 1.6
    const val SYMBOL_DIRECTION_COOLDOWN_MS = 20L * 60L * 60L * 1000L // 20 hours
    const val MAX_PER_SYMBOL_PER_DAY = 1
    const val MAX_GLOBAL_PER_DAY = 3

    private data class DispatchRecord(
        val tvSymbol: String,
        val direction: String,
        val dayKey: String,
        val timestampMillis: Long
    )

    private val gateLock = Any()

    fun formatLocalDayKey(
        timestampMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        sdf.timeZone = timeZone
        return sdf.format(Date(timestampMillis))
    }

    fun isPlanEligibleForMustActNotification(plan: ActionableTradeTimingPlan): Boolean {
        if (!plan.isMustActToday) return false
        if (plan.mustActDirection != "BUY" && plan.mustActDirection != "SELL") return false
        if (plan.action != TradeExecutionAction.MUST_BUY_TODAY &&
            plan.action != TradeExecutionAction.MUST_SELL_TAKE_PROFIT_TODAY
        ) {
            return false
        }
        if (plan.convictionScore < MIN_CONVICTION_SCORE) return false
        if (!plan.riskRewardRatio.isFinite() || plan.riskRewardRatio < MIN_RISK_REWARD_RATIO) return false
        if (plan.walkForwardVerdict == BacktestSignalVerdict.UNRELIABLE_REGIME) return false
        return true
    }

    fun buildNotificationContent(
        asset: ResolvedAsset,
        plan: ActionableTradeTimingPlan,
        language: AppLanguage = AppLanguage.ID
    ): Pair<String, String> {
        val isIdx = asset.category == AssetCategory.IDX_STOCK
        fun fp(v: Double): String = when {
            !v.isFinite() || v <= 0.0 -> "-"
            isIdx -> "Rp${String.format(Locale.US, "%,.0f", v)}"
            v >= 1000.0 -> "$${String.format(Locale.US, "%,.2f", v)}"
            v >= 1.0 -> "$${String.format(Locale.US, "%.2f", v)}"
            else -> "$${String.format(Locale.US, "%.4f", v)}"
        }

        return if (language == AppLanguage.ID) {
            if (plan.action == TradeExecutionAction.MUST_BUY_TODAY) {
                val title = "${asset.symbol}: FIX BELI HARI INI (${plan.convictionScore}/100)"
                val body = "Beli ideal ${fp(plan.recommendedBuyPrice)} • TP1 ${fp(plan.sellTakeProfit1)} • TP2 ${fp(plan.sellTakeProfit2)} • SL ${fp(plan.stopLossPrice)} (R:R 1:${String.format(Locale.US, "%.2f", plan.riskRewardRatio)})."
                title to body
            } else {
                val title = "${asset.symbol}: JUAL / AMBIL PROFIT HARI INI (${plan.convictionScore}/100)"
                val body = "Harga menyentuh target/sinyal keluar. Amankan profit dekat ${fp(plan.sellTakeProfit1)} atau proteksi ketat SL ${fp(plan.stopLossPrice)}."
                title to body
            }
        } else {
            if (plan.action == TradeExecutionAction.MUST_BUY_TODAY) {
                val title = "${asset.symbol}: BUY TODAY CONFIRMED (${plan.convictionScore}/100)"
                val body = "Target entry ${fp(plan.recommendedBuyPrice)} • TP1 ${fp(plan.sellTakeProfit1)} • TP2 ${fp(plan.sellTakeProfit2)} • SL ${fp(plan.stopLossPrice)} (R:R 1:${String.format(Locale.US, "%.2f", plan.riskRewardRatio)})."
                title to body
            } else {
                val title = "${asset.symbol}: SELL / TAKE PROFIT TODAY (${plan.convictionScore}/100)"
                val body = "Price hit target or exit confirmation active. Lock in gains near ${fp(plan.sellTakeProfit1)} or tighten SL at ${fp(plan.stopLossPrice)}."
                title to body
            }
        }
    }

    /**
     * Evaluates a single asset's [ActionableTradeTimingPlan] against conviction + anti-spam rules,
     * optionally committing to [prefs] and calling [onDispatch] if permitted.
     */
    fun evaluateAndDispatchCandidate(
        prefs: SharedPreferences,
        asset: ResolvedAsset,
        plan: ActionableTradeTimingPlan,
        language: AppLanguage = AppLanguage.ID,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
        onDispatch: (SmartSignalNotificationDispatch) -> Boolean
    ): SmartSignalGateEvaluation {
        if (!isPlanEligibleForMustActNotification(plan)) {
            return SmartSignalGateEvaluation(
                allowed = false,
                reason = "Plan did not pass strict must-act-today conviction/R:R/regime gate."
            )
        }

        val canonicalTv = asset.tvSymbol.trim().uppercase().ifBlank { asset.symbol.uppercase() }
        val direction = plan.mustActDirection
        val todayKey = formatLocalDayKey(nowMillis, timeZone)

        synchronized(gateLock) {
            val history = loadHistory(prefs)
                .filter { (nowMillis - it.timestampMillis) <= 7L * 24L * 60L * 60L * 1000L }

            val todayRecords = history.filter { it.dayKey == todayKey }
            if (todayRecords.size >= MAX_GLOBAL_PER_DAY) {
                return SmartSignalGateEvaluation(
                    allowed = false,
                    reason = "Global daily notification cap ($MAX_GLOBAL_PER_DAY/day) reached."
                )
            }

            val symbolTodayCount = todayRecords.count { it.tvSymbol == canonicalTv }
            if (symbolTodayCount >= MAX_PER_SYMBOL_PER_DAY) {
                return SmartSignalGateEvaluation(
                    allowed = false,
                    reason = "Per-symbol daily cap ($MAX_PER_SYMBOL_PER_DAY/day) reached for $canonicalTv."
                )
            }

            val recentSameDir = history.lastOrNull {
                it.tvSymbol == canonicalTv && it.direction == direction
            }
            if (recentSameDir != null && (nowMillis - recentSameDir.timestampMillis) < SYMBOL_DIRECTION_COOLDOWN_MS) {
                return SmartSignalGateEvaluation(
                    allowed = false,
                    reason = "20h cooldown active for $canonicalTv ($direction)."
                )
            }

            val (title, body) = buildNotificationContent(asset, plan, language)
            val dispatch = SmartSignalNotificationDispatch(
                tvSymbol = canonicalTv,
                symbol = asset.symbol,
                direction = direction,
                convictionScore = plan.convictionScore,
                title = title,
                body = body,
                plan = plan
            )

            val delivered = onDispatch(dispatch)
            if (delivered) {
                val updated = (history + DispatchRecord(
                    tvSymbol = canonicalTv,
                    direction = direction,
                    dayKey = todayKey,
                    timestampMillis = nowMillis
                )).takeLast(40)
                saveHistory(prefs, updated)
                return SmartSignalGateEvaluation(
                    allowed = true,
                    reason = "Dispatched must-act notification for $canonicalTv.",
                    dispatch = dispatch
                )
            }

            return SmartSignalGateEvaluation(
                allowed = false,
                reason = "Notification dispatcher declined or lacked permission."
            )
        }
    }

    /**
     * Evaluates a batch of live/fetched market snapshots (e.g., from background Worker or
     * ViewModel refresh) via [UnifiedExecutionTimingEngine] and emits at most the remaining daily quota.
     */
    fun evaluateAndNotifyFromSnapshots(
        context: Context,
        snapshots: Collection<MarketAssetSnapshot>,
        prioritizedTvSymbols: Set<String> = emptySet(),
        language: AppLanguage = AppLanguage.ID,
        mode: StrategyMode = StrategyMode.TRADING,
        nowMillis: Long = System.currentTimeMillis(),
        customDispatcher: ((SmartSignalNotificationDispatch) -> Boolean)? = null
    ): List<SmartSignalNotificationDispatch> {
        if (snapshots.isEmpty()) return emptyList()
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val priorityUpper = prioritizedTvSymbols.map { it.uppercase() }.toSet()

        // Evaluate prioritized holdings/watchlist first, then higher-activity snapshots
        val ordered = snapshots
            .filter { it.dailyCandles.size >= 40 && it.lastPrice > 0.0 }
            .sortedWith(
                compareByDescending<MarketAssetSnapshot> { it.asset.tvSymbol.uppercase() in priorityUpper }
                    .thenByDescending { kotlin.math.abs(it.changePercent) }
            )

        val emitted = mutableListOf<SmartSignalNotificationDispatch>()
        for (snap in ordered) {
            val session = runCatching {
                MarketSessionHelper.getSessionStatus(asset = snap.asset, nowMillis = nowMillis)
            }.getOrNull()
            val isSessionOpen = session?.phase == com.example.ui.components.MarketSessionPhase.OPEN
            val marketProfile = AssetMarketProfile.resolve(
                category = snap.asset.category,
                symbol = snap.asset.symbol,
                isSessionOpen = isSessionOpen
            )
            // Pilar 5: Structural bar-close only — drop the still-forming intraday bar when session is live
            // so notifications never fire from per-second micro-noise or unclosed wicks.
            val structuralCandles: List<Candle> = if (
                isSessionOpen &&
                marketProfile != AssetMarketProfile.GOLD_DAILY_SPREAD &&
                snap.dailyCandles.size > 40
            ) {
                snap.dailyCandles.dropLast(1)
            } else {
                snap.dailyCandles
            }

            val evalPair = UnifiedExecutionTimingEngine.evaluateWithCandles(
                symbol = snap.asset.symbol,
                candles = structuralCandles,
                mode = mode,
                category = snap.asset.category,
                language = language,
                sessionStatus = session
            ) ?: continue

            val plan = evalPair.second
            if (!isPlanEligibleForMustActNotification(plan)) continue

            val result = evaluateAndDispatchCandidate(
                prefs = prefs,
                asset = snap.asset,
                plan = plan,
                language = language,
                nowMillis = nowMillis
            ) { dispatch ->
                customDispatcher?.invoke(dispatch) ?: run {
                    val notifId = (("smart_${dispatch.tvSymbol}_${dispatch.direction}").hashCode() and 0x7fffffff)
                    PriceAlertNotificationHelper.postMarketAlertNotification(
                        context = context.applicationContext,
                        notificationId = notifId,
                        title = dispatch.title,
                        body = dispatch.body,
                        targetTvSymbol = dispatch.tvSymbol,
                        targetSymbol = dispatch.symbol,
                        signalAction = dispatch.direction
                    )
                }
            }
            if (result.allowed && result.dispatch != null) {
                emitted.add(result.dispatch)
            }
        }
        return emitted
    }

    fun getPreferences(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun clearHistoryForTesting(prefs: SharedPreferences) {
        synchronized(gateLock) {
            prefs.edit().remove(KEY_HISTORY_JSON).commit()
        }
    }

    private fun loadHistory(prefs: SharedPreferences): List<DispatchRecord> {
        val raw = prefs.getString(KEY_HISTORY_JSON, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val tv = obj.optString("tvSymbol")
                    val dir = obj.optString("direction")
                    val day = obj.optString("dayKey")
                    val ts = obj.optLong("timestampMillis", 0L)
                    if (tv.isNotBlank() && dir.isNotBlank() && day.isNotBlank() && ts > 0L) {
                        add(DispatchRecord(tv, dir, day, ts))
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun saveHistory(prefs: SharedPreferences, records: List<DispatchRecord>) {
        val arr = JSONArray()
        records.forEach { r ->
            arr.put(
                JSONObject().apply {
                    put("tvSymbol", r.tvSymbol)
                    put("direction", r.direction)
                    put("dayKey", r.dayKey)
                    put("timestampMillis", r.timestampMillis)
                }
            )
        }
        prefs.edit().putString(KEY_HISTORY_JSON, arr.toString()).commit()
    }
}
