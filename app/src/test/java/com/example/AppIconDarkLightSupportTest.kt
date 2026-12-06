package com.example

import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.core.content.res.ResourcesCompat
import androidx.test.core.app.ApplicationProvider
import com.example.data.CloudBackupStatusSnapshot
import com.example.data.local.AppSystemTelemetrySnapshot
import com.example.data.local.LiveLearningSessionState
import com.example.ui.components.SettingsAndDiagnosticsDialog
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.TradePulseTheme
import com.example.util.AppLanguage
import com.example.util.DisplayCurrency
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AppIconDarkLightSupportTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun appIconResources_loadCleanlyInBothLightAndNightConfigurations() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()

        val lightConfig = Configuration(context.resources.configuration).apply {
            uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or Configuration.UI_MODE_NIGHT_NO
        }
        val nightConfig = Configuration(context.resources.configuration).apply {
            uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or Configuration.UI_MODE_NIGHT_YES
        }

        val lightCtx = context.createConfigurationContext(lightConfig)
        val nightCtx = context.createConfigurationContext(nightConfig)

        listOf(
            R.mipmap.ic_launcher,
            R.mipmap.ic_launcher_round,
            R.drawable.ic_launcher_background,
            R.drawable.ic_launcher_foreground,
            R.drawable.ic_launcher_monochrome
        ).forEach { resId ->
            assertNotNull("Light config failed to load resource $resId", ResourcesCompat.getDrawable(lightCtx.resources, resId, null))
            assertNotNull("Night config failed to load resource $resId", ResourcesCompat.getDrawable(nightCtx.resources, resId, null))
        }
    }

    @Test
    fun manifest_exposesSingleStandardLaunchableMainActivityForCleanInstall() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val launcherIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
            setPackage(context.packageName)
        }
        val resolved = context.packageManager.queryIntentActivities(launcherIntent, 0)
        assertEquals("Expected exactly one MAIN/LAUNCHER entry", 1, resolved.size)
        assertEquals(MainActivity::class.java.name, resolved.first().activityInfo.name)
    }

    @Test
    fun settingsDialog_doesNotDisplayManualAppIconPicker() {
        composeRule.setContent {
            TradePulseTheme(darkTheme = true) {
                SettingsAndDiagnosticsDialog(
                    isLiveEnabled = true,
                    language = AppLanguage.ID,
                    currency = DisplayCurrency.USD,
                    themeMode = AppThemeMode.SYSTEM,
                    countdownSecondsFlow = MutableStateFlow(15),
                    systemTelemetryFlow = MutableStateFlow(AppSystemTelemetrySnapshot()),
                    liveLearningStateFlow = MutableStateFlow(LiveLearningSessionState()),
                    cloudBackupStatusFlow = MutableStateFlow(CloudBackupStatusSnapshot()),
                    processLogsFlow = MutableStateFlow(emptyList()),
                    selfHealReportFlow = MutableStateFlow(null),
                    onOpenSettings = {},
                    onDismiss = {},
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

        assertTrue(composeRule.onAllNodesWithTag("app_icon_style_selector").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("app_icon_style_dark").fetchSemanticsNodes().isEmpty())
    }
}
