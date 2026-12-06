package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.ChartTimeframe
import com.example.ui.components.PortfolioChartRange
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.chartPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "trade_pulse_chart_prefs_v1"
)

data class PersistedChartPreferences(
    val selectedTimeframe: ChartTimeframe = ChartTimeframe.M6,
    val isCandlestickStyle: Boolean = true,
    val portfolioChartRange: PortfolioChartRange = PortfolioChartRange.M3,
    val hasExplicitSavedTimeframe: Boolean = false
)

/**
 * Jetpack Preferences DataStore for persisting chart view state (timeframe, candle/line style,
 * and portfolio range) across app restarts so default initializers never reset the user's chart view.
 */
class ChartPreferencesDataStore(
    private val dataStore: DataStore<Preferences>,
    private val legacyPrefsProvider: (() -> PersistedAppPreferences?)? = null
) {
    constructor(context: Context) : this(
        dataStore = context.applicationContext.chartPreferencesDataStore,
        legacyPrefsProvider = { runCatching { AppPreferencesStore(context.applicationContext).load() }.getOrNull() }
    )

    val chartPreferencesFlow: Flow<PersistedChartPreferences> = dataStore.data
        .catch { err ->
            if (err is IOException) emit(emptyPreferences()) else throw err
        }
        .map { prefs ->
            val rawTf = prefs[KEY_SELECTED_TIMEFRAME]
            val parsedTf = parseEnum<ChartTimeframe>(rawTf)
            val resolvedTf = parsedTf ?: legacyPrefsProvider?.invoke()?.chartTimeframe ?: ChartTimeframe.M6

            val isCandle = prefs[KEY_IS_CANDLESTICK_STYLE]
                ?: legacyPrefsProvider?.invoke()?.isCandlestickStyle
                ?: true

            val rawPortfolioRange = prefs[KEY_PORTFOLIO_CHART_RANGE]
            val resolvedPortfolioRange = parseEnum<PortfolioChartRange>(rawPortfolioRange) ?: PortfolioChartRange.M3

            PersistedChartPreferences(
                selectedTimeframe = resolvedTf,
                isCandlestickStyle = isCandle,
                portfolioChartRange = resolvedPortfolioRange,
                hasExplicitSavedTimeframe = parsedTf != null
            )
        }

    suspend fun readCurrent(): PersistedChartPreferences = chartPreferencesFlow.first()

    suspend fun saveChartTimeframe(timeframe: ChartTimeframe) {
        dataStore.edit { prefs ->
            prefs[KEY_SELECTED_TIMEFRAME] = timeframe.name
        }
    }

    suspend fun saveCandlestickStyle(isCandlestick: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_IS_CANDLESTICK_STYLE] = isCandlestick
        }
    }

    suspend fun savePortfolioChartRange(range: PortfolioChartRange) {
        dataStore.edit { prefs ->
            prefs[KEY_PORTFOLIO_CHART_RANGE] = range.name
        }
    }

    private inline fun <reified T : Enum<T>> parseEnum(raw: String?): T? {
        if (raw.isNullOrBlank()) return null
        return runCatching { enumValueOf<T>(raw) }.getOrNull()
    }

    companion object {
        private val KEY_SELECTED_TIMEFRAME = stringPreferencesKey("selected_chart_timeframe")
        private val KEY_IS_CANDLESTICK_STYLE = booleanPreferencesKey("is_candlestick_style")
        private val KEY_PORTFOLIO_CHART_RANGE = stringPreferencesKey("portfolio_chart_range")
    }
}
