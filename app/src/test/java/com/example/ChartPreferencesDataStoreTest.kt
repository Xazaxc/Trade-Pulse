package com.example

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.example.data.ChartTimeframe
import com.example.data.local.ChartPreferencesDataStore
import com.example.data.local.PersistedAppPreferences
import com.example.domain.StrategyMode
import com.example.ui.components.PortfolioChartRange
import com.example.ui.theme.AppThemeMode
import com.example.util.AppLanguage
import com.example.util.DisplayCurrency
import com.example.viewmodel.MarketCategoryFilter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ChartPreferencesDataStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun chartTimeframeAndStylePersistInDataStoreAcrossRestarts() = runTest {
        val prefsFile = File(tempFolder.root, "test_chart_prefs.preferences_pb")

        // App session 1: User changes timeframe to 1M, line chart mode, and ALL portfolio range
        val scope1 = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val ds1 = PreferenceDataStoreFactory.create(scope = scope1) { prefsFile }
        val store1 = ChartPreferencesDataStore(dataStore = ds1)
        store1.saveChartTimeframe(ChartTimeframe.M1)
        store1.saveCandlestickStyle(false)
        store1.savePortfolioChartRange(PortfolioChartRange.ALL)
        scope1.cancel()

        // App session 2 (restart): New DataStore instance on same file must override defaults
        val scope2 = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val ds2 = PreferenceDataStoreFactory.create(scope = scope2) { prefsFile }
        val store2 = ChartPreferencesDataStore(dataStore = ds2)
        val reloaded = store2.readCurrent()
        assertTrue(reloaded.hasExplicitSavedTimeframe)
        assertEquals(ChartTimeframe.M1, reloaded.selectedTimeframe)
        assertFalse(reloaded.isCandlestickStyle)
        assertEquals(PortfolioChartRange.ALL, reloaded.portfolioChartRange)

        // Session 2: Switch explicitly to 6M and verify 6M also persists explicitly across session 3
        store2.saveChartTimeframe(ChartTimeframe.M6)
        scope2.cancel()

        val scope3 = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val ds3 = PreferenceDataStoreFactory.create(scope = scope3) { prefsFile }
        val store3 = ChartPreferencesDataStore(dataStore = ds3)
        val reloaded3 = store3.readCurrent()
        assertTrue(reloaded3.hasExplicitSavedTimeframe)
        assertEquals(ChartTimeframe.M6, reloaded3.selectedTimeframe)
        scope3.cancel()
    }

    @Test
    fun legacySharedPreferencesFallbackWorksBeforeFirstDataStoreWrite() = runTest {
        val prefsFile = File(tempFolder.root, "fresh_chart_prefs.preferences_pb")
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val ds = PreferenceDataStoreFactory.create(scope = scope) { prefsFile }

        val legacy = PersistedAppPreferences(
            themeMode = AppThemeMode.DARK,
            language = AppLanguage.ID,
            currency = DisplayCurrency.USD,
            strategyMode = StrategyMode.TRADING,
            isLiveEnabled = true,
            selectedFilter = MarketCategoryFilter.US_STOCK,
            lastUsdToIdrRate = 16_350.0,
            chartTimeframe = ChartTimeframe.Y1,
            isCandlestickStyle = false
        )

        val store = ChartPreferencesDataStore(dataStore = ds, legacyPrefsProvider = { legacy })
        val initial = store.readCurrent()
        assertFalse(initial.hasExplicitSavedTimeframe)
        assertEquals(ChartTimeframe.Y1, initial.selectedTimeframe)
        assertFalse(initial.isCandlestickStyle)
        scope.cancel()
    }
}
