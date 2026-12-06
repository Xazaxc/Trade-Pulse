package com.example

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.data.AssetCategory
import com.example.data.CloudAccountInfo
import com.example.data.PortfolioHolding
import com.example.data.PortfolioRepository
import com.example.data.ResolvedAsset
import com.example.data.WatchlistItem
import com.example.ui.screens.PortfolioScreen
import com.example.ui.theme.TradePulseTheme
import com.example.util.AppLanguage
import com.example.util.DisplayCurrency
import com.example.viewmodel.PortfolioListUiState
import com.google.firebase.firestore.FieldValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class CloudPortfolioSyncTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun sampleAsset(): ResolvedAsset = ResolvedAsset(
        symbol = "NVDA",
        tvSymbol = "NASDAQ:NVDA",
        dataSymbol = "NVDA",
        displayName = "NVIDIA Corporation",
        exchange = "NASDAQ",
        category = AssetCategory.US_STOCK,
        benchmarkSymbol = "^GSPC"
    )

    @Test
    fun firestorePayloadsAndSanitizersMatchSecurityRulesExactly() {
        assertEquals("NASDAQ_NVDA", PortfolioRepository.sanitizeDocId("NASDAQ:NVDA"))
        assertEquals("BTC_USD", PortfolioRepository.sanitizeDocId(" BTC/USD "))
        assertEquals("US_STOCK", PortfolioRepository.normalizeValidCategory("unknown_cat"))
        assertEquals("IDX_STOCK", PortfolioRepository.normalizeValidCategory("idx_stock"))

        val asset = sampleAsset()
        val createPayload = PortfolioRepository.buildCreateHoldingPayload(
            uid = "uid_123",
            asset = asset,
            quantity = 12.5,
            averagePrice = 140.25,
            notes = "   "
        )
        // Keys must match firestore.rules exact schema & omit null notes
        assertFalse(createPayload.containsKey("notes"))
        assertEquals("uid_123", createPayload["userId"])
        assertEquals("NASDAQ:NVDA", createPayload["tvSymbol"])
        assertTrue(createPayload.containsKey("createdAt"))
        assertTrue(createPayload.containsKey("updatedAt"))
        assertEquals(
            setOf("userId", "symbol", "tvSymbol", "dataSymbol", "displayName", "exchange", "category", "quantity", "averagePrice", "createdAt", "updatedAt"),
            createPayload.keys
        )

        val updateBlankNotes = PortfolioRepository.buildUpdateHoldingPayload(
            quantity = 15.0,
            averagePrice = 142.0,
            notes = "  ",
            includeDeleteNotesIfBlank = true
        )
        assertTrue(updateBlankNotes["notes"] == FieldValue.delete())

        val watchPayload = PortfolioRepository.buildCreateWatchlistPayload("uid_123", asset)
        assertEquals(
            setOf("userId", "symbol", "tvSymbol", "dataSymbol", "displayName", "exchange", "category", "createdAt", "updatedAt"),
            watchPayload.keys
        )

        val goldHolding = com.example.data.local.GoldHoldingEntity(
            id = 1L,
            externalId = "gold_antam_1",
            productType = "ANTAM_FISIK",
            providerId = "GALERI_24",
            label = "Galeri 24 5g",
            grams = 5.0,
            avgBuyPricePerGramIdr = 2_150_000.0,
            notes = "   "
        )
        val goldCreatePayload = com.example.data.CloudBackupRepository.buildCreateGoldHoldingPayload("uid_123", goldHolding)
        assertFalse(goldCreatePayload.containsKey("notes"))
        assertEquals("uid_123", goldCreatePayload["userId"])
        assertEquals("gold_antam_1", goldCreatePayload["externalId"])
        assertEquals("ANTAM_FISIK", goldCreatePayload["productType"])
        assertEquals("GALERI_24", goldCreatePayload["providerId"])
        assertEquals(
            setOf("userId", "externalId", "productType", "providerId", "label", "grams", "avgBuyPricePerGramIdr", "createdAt", "updatedAt"),
            goldCreatePayload.keys
        )

        val goldUpdatePayload = com.example.data.CloudBackupRepository.buildUpdateGoldHoldingPayload(
            holding = goldHolding.copy(notes = "Brankas LM", providerId = "ANTAM_LM"),
            deleteNotesIfBlank = true
        )
        assertEquals("Brankas LM", goldUpdatePayload["notes"])
        assertEquals("ANTAM_LM", goldUpdatePayload["providerId"])
        assertEquals(
            setOf("providerId", "label", "grams", "avgBuyPricePerGramIdr", "notes", "updatedAt"),
            goldUpdatePayload.keys
        )
        val goldClearNotesPayload = com.example.data.CloudBackupRepository.buildUpdateGoldHoldingPayload(
            holding = goldHolding.copy(notes = "   "),
            deleteNotesIfBlank = true
        )
        assertTrue(goldClearNotesPayload["notes"] == FieldValue.delete())
    }

    @Test
    fun portfolioScreenOmitsDuplicateCloudSyncCardAndStillShowsSyncErrorBanner() {
        var retryClicks = 0
        composeRule.setContent {
            TradePulseTheme {
                PortfolioScreen(
                    isRefreshing = false,
                    holdingsState = PortfolioListUiState.Error("Gagal sinkronisasi Firestore: koneksi terputus."),
                    watchlistState = PortfolioListUiState.Success(emptyList()),
                    snapshots = emptyMap(),
                    currency = DisplayCurrency.USD,
                    usdToIdrRate = 16_200.0,
                    language = AppLanguage.ID,
                    actionMessage = null,
                    onRefresh = {},
                    onClearActionMessage = {},
                    onEnsureAssetsLoaded = {},
                    onAddHolding = { _, _, _, _ -> },
                    onUpdateHolding = { _, _, _, _ -> },
                    onDeleteHolding = {},
                    onSelectAsset = {},
                    cloudAccount = null,
                    onRetryCloudSync = { retryClicks++ }
                )
            }
        }

        composeRule.waitForIdle()
        assertEquals(0, composeRule.onAllNodes(hasTestTag("portfolio_cloud_sync_card")).fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodes(hasTestTag("portfolio_google_signin_button")).fetchSemanticsNodes().size)
        composeRule.onNodeWithTag("portfolio_scroll_list")
            .performScrollToNode(hasTestTag("portfolio_firestore_error_banner"))
        composeRule.onNodeWithTag("portfolio_firestore_error_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("portfolio_retry_sync_button").performClick()
        assertEquals(1, retryClicks)
    }

    @Test
    fun settingsDialogConsolidatesCloudSyncControls() {
        val signedOutFlow = kotlinx.coroutines.flow.MutableStateFlow(
            com.example.data.CloudBackupStatusSnapshot(account = null)
        )
        composeRule.setContent {
            TradePulseTheme {
                com.example.ui.components.SettingsAndDiagnosticsDialog(
                    isLiveEnabled = true,
                    language = AppLanguage.ID,
                    currency = DisplayCurrency.USD,
                    themeMode = com.example.ui.theme.AppThemeMode.LIGHT,
                    countdownSecondsFlow = kotlinx.coroutines.flow.MutableStateFlow(15),
                    systemTelemetryFlow = kotlinx.coroutines.flow.MutableStateFlow(com.example.data.local.AppSystemTelemetrySnapshot()),
                    liveLearningStateFlow = kotlinx.coroutines.flow.MutableStateFlow(com.example.data.local.LiveLearningSessionState()),
                    cloudBackupStatusFlow = signedOutFlow,
                    processLogsFlow = kotlinx.coroutines.flow.MutableStateFlow(emptyList()),
                    selfHealReportFlow = kotlinx.coroutines.flow.MutableStateFlow(null),
                    onDismiss = {},
                    onOpenSettings = {},
                    onToggleLive = {},
                    onToggleLanguage = {},
                    onToggleCurrency = {},
                    onSelectThemeMode = {},
                    onGoogleSignInSuccess = {},
                    onGoogleSignInError = {},
                    onBackupToCloud = {},
                    onRestoreFromCloud = {},
                    onSignOutCloud = {},
                    onClearTempCache = {},
                    onRunLearningNow = {},
                    onRunSelfHealAudit = {},
                    onRunSelfHealFaultTest = {},
                    onClearExecutionLogs = {},
                    onSynthesizeAlgo = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_cloud_backup_card").assertExists()
        composeRule.onNodeWithTag("settings_google_signin_btn").assertExists()

        signedOutFlow.value = com.example.data.CloudBackupStatusSnapshot(
            account = CloudAccountInfo(
                uid = "uid_abc",
                email = "investor@example.com",
                displayName = "Investor"
            ),
            lastBackupEpochMs = 1_750_000_000_000L,
            backedUpHoldingsCount = 3,
            backedUpWatchlistCount = 5,
            backedUpMlUpdates = 12
        )
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_cloud_backup_btn").assertExists()
        composeRule.onNodeWithTag("settings_cloud_restore_btn").assertExists()
        composeRule.onNodeWithTag("settings_cloud_signout_btn").assertExists()
    }
}
