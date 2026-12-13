package com.example.data.local

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import com.example.data.ChartTimeframe
import com.example.domain.GemmaBackgroundRole
import com.example.domain.StrategyMode
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.LiquidGlassMode
import com.example.util.AppLanguage
import com.example.util.DisplayCurrency
import com.example.viewmodel.MarketCategoryFilter

import org.json.JSONObject

data class PersistedAppPreferences(
    val themeMode: AppThemeMode,
    val language: AppLanguage,
    val currency: DisplayCurrency,
    val strategyMode: StrategyMode,
    val isLiveEnabled: Boolean,
    val selectedFilter: MarketCategoryFilter,
    val lastUsdToIdrRate: Double,
    val rebalanceTargets: Map<String, Double> = emptyMap(),
    val chartTimeframe: ChartTimeframe = ChartTimeframe.M6,
    val isCandlestickStyle: Boolean = true,
    val gemmaBgEnabled: Boolean = true,
    val gemmaBgRolesMask: Int = GemmaBackgroundRole.DEFAULT_ROLES_MASK,
    val gemmaBgSnapshotJson: String = "",
    val liquidGlassMode: LiquidGlassMode = LiquidGlassMode.REGULAR,
    val liquidGlassRefraction: Boolean = true,
    val reduceTransparency: Boolean = false
)

/**
 * Synchronous, process-death-safe preferences store backed by Android SharedPreferences.
 * Reads synchronously on cold start so Dark Mode and all user settings apply on frame 0
 * with zero white flash, and commits immediately so swiping the app away never loses state.
 */
class AppPreferencesStore(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): PersistedAppPreferences {
        val themeMode = enumValueOrDefault(prefs.getString(KEY_THEME_MODE, null), AppThemeMode.SYSTEM)
        val language = enumValueOrDefault(prefs.getString(KEY_LANGUAGE, null), AppLanguage.ID)
        val currency = enumValueOrDefault(prefs.getString(KEY_CURRENCY, null), DisplayCurrency.USD)
        val strategyMode = enumValueOrDefault(prefs.getString(KEY_STRATEGY_MODE, null), StrategyMode.TRADING)
        val isLiveEnabled = prefs.getBoolean(KEY_IS_LIVE_ENABLED, true)
        val migratedOrder = prefs.getBoolean(KEY_FILTER_ORDER_V2, false)
        val selectedFilter = if (!migratedOrder) {
            prefs.edit()
                .putBoolean(KEY_FILTER_ORDER_V2, true)
                .putString(KEY_SELECTED_FILTER, MarketCategoryFilter.US_STOCK.name)
                .apply()
            MarketCategoryFilter.US_STOCK
        } else {
            enumValueOrDefault(prefs.getString(KEY_SELECTED_FILTER, null), MarketCategoryFilter.US_STOCK)
        }
        val lastRate = prefs.getString(KEY_USD_TO_IDR, null)?.toDoubleOrNull()
            ?.takeIf { it.isFinite() && it > 1000.0 } ?: 16_350.0
        val rebalanceTargets = parseTargetsJson(prefs.getString(KEY_REBALANCE_TARGETS, null))
        val chartTimeframe = enumValueOrDefault(prefs.getString(KEY_CHART_TIMEFRAME, null), ChartTimeframe.M6)
        val isCandlestickStyle = prefs.getBoolean(KEY_IS_CANDLE_STYLE, true)
        val gemmaBgEnabled = prefs.getBoolean(KEY_GEMMA_BG_ENABLED, true)
        val gemmaBgRolesMask = prefs.getInt(KEY_GEMMA_BG_ROLES_MASK, GemmaBackgroundRole.DEFAULT_ROLES_MASK)
        val gemmaBgSnapshotJson = prefs.getString(KEY_GEMMA_BG_SNAPSHOT, "").orEmpty()
        val liquidGlassMode = enumValueOrDefault(prefs.getString(KEY_LIQUID_GLASS_MODE, null), LiquidGlassMode.REGULAR)
        val liquidGlassRefraction = prefs.getBoolean(KEY_LIQUID_GLASS_REFRACTION, true)
        val reduceTransparency = prefs.getBoolean(KEY_REDUCE_TRANSPARENCY, false)

        return PersistedAppPreferences(
            themeMode = themeMode,
            language = language,
            currency = currency,
            strategyMode = strategyMode,
            isLiveEnabled = isLiveEnabled,
            selectedFilter = selectedFilter,
            lastUsdToIdrRate = lastRate,
            rebalanceTargets = rebalanceTargets,
            chartTimeframe = chartTimeframe,
            isCandlestickStyle = isCandlestickStyle,
            gemmaBgEnabled = gemmaBgEnabled,
            gemmaBgRolesMask = gemmaBgRolesMask,
            gemmaBgSnapshotJson = gemmaBgSnapshotJson,
            liquidGlassMode = liquidGlassMode,
            liquidGlassRefraction = liquidGlassRefraction,
            reduceTransparency = reduceTransparency
        )
    }

    @SuppressLint("ApplySharedPref")
    fun saveThemeMode(mode: AppThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, mode.name).commit()
    }

    @SuppressLint("ApplySharedPref")
    fun saveLiquidGlassMode(mode: LiquidGlassMode) {
        prefs.edit().putString(KEY_LIQUID_GLASS_MODE, mode.name).commit()
    }

    @SuppressLint("ApplySharedPref")
    fun saveLiquidGlassRefraction(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LIQUID_GLASS_REFRACTION, enabled).commit()
    }

    @SuppressLint("ApplySharedPref")
    fun saveReduceTransparency(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_REDUCE_TRANSPARENCY, enabled).commit()
    }

    @SuppressLint("ApplySharedPref")
    fun saveLanguage(language: AppLanguage) {
        prefs.edit().putString(KEY_LANGUAGE, language.name).commit()
    }

    @SuppressLint("ApplySharedPref")
    fun saveCurrency(currency: DisplayCurrency) {
        prefs.edit().putString(KEY_CURRENCY, currency.name).commit()
    }

    @SuppressLint("ApplySharedPref")
    fun saveStrategyMode(mode: StrategyMode) {
        prefs.edit().putString(KEY_STRATEGY_MODE, mode.name).commit()
    }

    @SuppressLint("ApplySharedPref")
    fun saveLiveEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_IS_LIVE_ENABLED, enabled).commit()
    }

    @SuppressLint("ApplySharedPref")
    fun saveSelectedFilter(filter: MarketCategoryFilter) {
        prefs.edit().putString(KEY_SELECTED_FILTER, filter.name).commit()
    }

    @SuppressLint("ApplySharedPref")
    fun saveChartTimeframe(timeframe: ChartTimeframe) {
        prefs.edit().putString(KEY_CHART_TIMEFRAME, timeframe.name).commit()
    }

    @SuppressLint("ApplySharedPref")
    fun saveCandlestickStyle(isCandlestick: Boolean) {
        prefs.edit().putBoolean(KEY_IS_CANDLE_STYLE, isCandlestick).commit()
    }

    fun saveUsdToIdrRate(rate: Double) {
        if (rate.isFinite() && rate > 1000.0) {
            prefs.edit().putString(KEY_USD_TO_IDR, rate.toString()).apply()
        }
    }

    @SuppressLint("ApplySharedPref")
    fun saveRebalanceTargets(targets: Map<String, Double>) {
        val obj = JSONObject()
        targets.forEach { (tvSymbol, pct) ->
            if (tvSymbol.isNotBlank() && pct.isFinite() && pct >= 0.0) {
                obj.put(tvSymbol, pct)
            }
        }
        prefs.edit().putString(KEY_REBALANCE_TARGETS, obj.toString()).commit()
    }

    @SuppressLint("ApplySharedPref")
    fun saveGemmaBgEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_GEMMA_BG_ENABLED, enabled).commit()
    }

    @SuppressLint("ApplySharedPref")
    fun saveGemmaBgRolesMask(mask: Int) {
        prefs.edit().putInt(KEY_GEMMA_BG_ROLES_MASK, mask).commit()
    }

    @SuppressLint("ApplySharedPref")
    fun saveGemmaBgSnapshotJson(json: String) {
        prefs.edit().putString(KEY_GEMMA_BG_SNAPSHOT, json.take(4096)).commit()
    }

    fun loadGemmaBgSnapshotJson(): String {
        return prefs.getString(KEY_GEMMA_BG_SNAPSHOT, "").orEmpty()
    }

    private fun parseTargetsJson(raw: String?): Map<String, Double> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            buildMap {
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val v = obj.optDouble(key, Double.NaN)
                    if (key.isNotBlank() && v.isFinite() && v >= 0.0) {
                        put(key, v)
                    }
                }
            }
        }.getOrDefault(emptyMap())
    }

    private inline fun <reified T : Enum<T>> enumValueOrDefault(raw: String?, defaultValue: T): T {
        if (raw.isNullOrBlank()) return defaultValue
        return runCatching { enumValueOf<T>(raw) }.getOrDefault(defaultValue)
    }

    companion object {
        private const val PREFS_NAME = "trade_pulse_user_prefs_v1"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_LANGUAGE = "language"
        private const val KEY_CURRENCY = "currency"
        private const val KEY_STRATEGY_MODE = "strategy_mode"
        private const val KEY_IS_LIVE_ENABLED = "is_live_enabled"
        private const val KEY_SELECTED_FILTER = "selected_filter"
        private const val KEY_FILTER_ORDER_V2 = "filter_order_v2_migrated"
        private const val KEY_USD_TO_IDR = "last_usd_to_idr"
        private const val KEY_REBALANCE_TARGETS = "rebalance_targets_v1"
        private const val KEY_CHART_TIMEFRAME = "chart_timeframe_v1"
        private const val KEY_IS_CANDLE_STYLE = "is_candlestick_style_v1"
        private const val KEY_GEMMA_BG_ENABLED = "gemma_bg_enabled_v1"
        private const val KEY_GEMMA_BG_ROLES_MASK = "gemma_bg_roles_mask_v1"
        private const val KEY_GEMMA_BG_SNAPSHOT = "gemma_bg_snapshot_v1"
        private const val KEY_LIQUID_GLASS_MODE = "liquid_glass_mode_v1"
        private const val KEY_LIQUID_GLASS_REFRACTION = "liquid_glass_refraction_v1"
        private const val KEY_REDUCE_TRANSPARENCY = "reduce_transparency_v1"
    }
}
