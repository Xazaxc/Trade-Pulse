package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.CloudBackupStatusSnapshot
import com.example.data.GoogleAuthHelper
import com.example.data.local.AppSystemTelemetrySnapshot
import com.example.data.local.LiveLearningSessionState
import com.example.domain.AdaptiveMlLearningEngine
import com.example.domain.AlgorithmCheckOutcome
import com.example.domain.AppProcessLogEntry
import com.example.domain.AppUpdateCheckerEngine
import com.example.domain.AppUpdateState
import com.example.domain.AppWideTrafficAndLagSelfHealer
import com.example.domain.AutonomousAlgorithmSynthesizerEngine
import com.example.domain.CircuitBreakerState
import com.example.domain.FalseCodeSelfRepairAndEquilibriumEngine
import com.example.domain.GemmaBackgroundRole
import com.example.domain.GemmaBackgroundState
import com.example.domain.LiveCrashAndStagedSelfHealEngine
import com.example.domain.MetaSelfHealReport
import com.example.domain.ProcessLogCategory
import com.example.domain.ProcessLogSeverity
import com.example.domain.SelfHealDiagnosisAndCircuitBreakerAlgorithms
import com.example.domain.SupremeGoverningOrchestrator
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.AppleAmber
import com.example.ui.theme.AppleGreen
import com.example.ui.theme.AppleRed
import com.example.ui.theme.AppleSystemBlue
import com.example.ui.theme.ConcentricTokens
import com.example.ui.theme.TabularMonoTextStyle
import com.example.ui.theme.TradePulseTheme
import com.example.ui.theme.rememberPrefersReducedMotion
import com.example.util.AppLanguage
import com.example.util.DisplayCurrency
import com.example.util.rememberTactileHaptics
import com.example.worker.AutonomousLmTrainingScheduler
import com.example.worker.BackgroundBatteryMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class SelfHealStatusFilter {
    ALL,
    FIX,
    ERROR
}

private val logClockFormatLocal = ThreadLocal.withInitial {
    SimpleDateFormat("HH:mm:ss", Locale.US)
}
private val settingsDateIdLocal = ThreadLocal.withInitial {
    SimpleDateFormat("dd MMM, HH:mm", Locale.forLanguageTag("id-ID"))
}
private val settingsDateEnLocal = ThreadLocal.withInitial {
    SimpleDateFormat("dd MMM, HH:mm", Locale.US)
}

@Composable
fun SettingsAndDiagnosticsDialog(
    isLiveEnabled: Boolean,
    language: AppLanguage,
    currency: DisplayCurrency,
    themeMode: AppThemeMode,
    countdownSecondsFlow: StateFlow<Int>,
    systemTelemetryFlow: StateFlow<AppSystemTelemetrySnapshot>,
    liveLearningStateFlow: StateFlow<LiveLearningSessionState>,
    cloudBackupStatusFlow: StateFlow<CloudBackupStatusSnapshot>,
    processLogsFlow: StateFlow<List<AppProcessLogEntry>>,
    selfHealReportFlow: StateFlow<MetaSelfHealReport?>,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit,
    onToggleLive: () -> Unit,
    onToggleLanguage: () -> Unit,
    onToggleCurrency: () -> Unit,
    onSelectThemeMode: (AppThemeMode) -> Unit,
    onGoogleSignInSuccess: () -> Unit,
    onGoogleSignInError: (String) -> Unit,
    onBackupToCloud: () -> Unit,
    onRestoreFromCloud: () -> Unit,
    onSignOutCloud: () -> Unit,
    onClearTempCache: () -> Unit,
    onRunLearningNow: () -> Unit,
    onRunSelfHealAudit: () -> Unit,
    onRunSelfHealFaultTest: () -> Unit,
    onClearExecutionLogs: () -> Unit,
    onSynthesizeAlgo: () -> Unit,
    gemmaBackgroundStateFlow: StateFlow<GemmaBackgroundState> = remember { MutableStateFlow(GemmaBackgroundState()) },
    onToggleGemmaBackgroundEnabled: (Boolean) -> Unit = {},
    onToggleGemmaBackgroundRole: (GemmaBackgroundRole, Boolean) -> Unit = { _, _ -> },
    onRunGemmaBackgroundNow: () -> Unit = {},
    appUpdateStateFlow: StateFlow<AppUpdateState> = AppUpdateCheckerEngine.stateFlow,
    onCheckForAppUpdates: (() -> Unit)? = null
) {
    val isId = language == AppLanguage.ID
    val haptics = rememberTactileHaptics()
    val tpColors = TradePulseTheme.colors
    val adaptive = TradePulseTheme.adaptive
    val updateScope = rememberCoroutineScope()
    val triggerCheckForUpdates: () -> Unit = {
        if (onCheckForAppUpdates != null) {
            onCheckForAppUpdates()
        } else {
            updateScope.launch { AppUpdateCheckerEngine.checkForUpdates(force = true) }
        }
    }

    var isLogsExpanded by rememberSaveable { mutableStateOf(false) }
    var selectedCategoryName by rememberSaveable { mutableStateOf<String?>(null) }
    var statusFilterName by rememberSaveable { mutableStateOf(SelfHealStatusFilter.ALL.name) }

    val selectedCategory = remember(selectedCategoryName) {
        selectedCategoryName?.let { name -> ProcessLogCategory.entries.firstOrNull { it.name == name } }
    }
    val statusFilter = remember(statusFilterName) {
        SelfHealStatusFilter.entries.firstOrNull { it.name == statusFilterName } ?: SelfHealStatusFilter.ALL
    }

    LaunchedEffect(Unit) {
        onOpenSettings()
    }

    // Non-swipe-dismissible Dialog: avoids Compose ModalBottomSheet drag-vs-scroll bugs.
    // dismissOnClickOutside = false delegates backdrop dismissal solely to the scrim outside Surface bounds.
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnClickOutside = false,
            dismissOnBackPress = true
        )
    ) {
        BackHandler(onBack = onDismiss)

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding(),
            contentAlignment = if (adaptive.screenWidthDp >= 600f || adaptive.isWideLandscape) {
                Alignment.Center
            } else {
                Alignment.BottomCenter
            }
        ) {
            val isCompactHeight = maxHeight < 520.dp
            val isCenteredDialog = adaptive.screenWidthDp >= 600f || adaptive.isWideLandscape || maxWidth >= 600.dp
            val isTwoPane = maxWidth >= 680.dp

            // Scrim outside the sheet (ONLY reachable strictly outside Surface bounds)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.45f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    )
            )

            val containerShape = if (isCenteredDialog) {
                RoundedCornerShape(ConcentricTokens.SheetRadius)
            } else {
                RoundedCornerShape(
                    topStart = ConcentricTokens.SheetRadius,
                    topEnd = ConcentricTokens.SheetRadius
                )
            }

            // Surface captures pointer hit-testing across its entire area (PointerEventPass.Final)
            // so taps/stops on headers, spacers, labels, or log rows NEVER fall through to the scrim behind it.
            Surface(
                shape = containerShape,
                color = tpColors.canvasBg,
                tonalElevation = 8.dp,
                shadowElevation = 18.dp,
                modifier = Modifier
                    .padding(
                        horizontal = if (isCenteredDialog) 20.dp else 0.dp,
                        vertical = if (isCenteredDialog) 12.dp else 0.dp
                    )
                    .padding(top = if (isCenteredDialog) 0.dp else 14.dp)
                    .fillMaxWidth()
                    .widthIn(max = if (isTwoPane) 980.dp else 620.dp)
                    .fillMaxHeight(
                        when {
                            isCompactHeight -> 0.94f
                            isCenteredDialog -> 0.88f
                            else -> 0.91f
                        }
                    )
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                awaitPointerEvent(PointerEventPass.Final)
                            }
                        }
                    }
                    .testTag("settings_sheet_container")
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Subtle Apple HIG top sheet capsule indicator
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp, bottom = 2.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 36.dp, height = 4.dp)
                                .clip(CircleShape)
                                .background(tpColors.textMuted.copy(alpha = 0.28f))
                        )
                    }

                    // Sticky Sheet Header (never scrolls out of sight; explicit Done close button)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(tpColors.blueSoft),
                                contentAlignment = Alignment.Center
                            ) {
                                AppleSettingsGearIcon(
                                    tint = tpColors.blueAccent,
                                    contentDescription = null,
                                    size = 18.dp
                                )
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                Text(
                                    text = if (isId) "Pengaturan" else "Settings",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = tpColors.textPrimary
                                    )
                                )
                                Text(
                                    text = if (isId) {
                                        "Preferensi pasar, cloud, sintesis algo & diagnostik"
                                    } else {
                                        "Market preferences, cloud, algo synthesis & diagnostics"
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 11.sp,
                                        color = tpColors.textMuted
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Spacer(Modifier.width(8.dp))

                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(CircleShape)
                                .clickable {
                                    haptics.tap()
                                    onDismiss()
                                }
                                .testTag("settings_close_sheet_btn"),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(tpColors.blueSoft)
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = if (isId) "Selesai" else "Done",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = tpColors.blueAccent
                                    )
                                )
                            }
                        }
                    }

                    AppleInsetHairlineDivider(startIndent = 18.dp, endIndent = 18.dp)

                    // Collect Logs & SelfHeal ONLY where logs list items actually depend on them
                    val processLogs by processLogsFlow.collectAsStateWithLifecycle()
                    val selfHealReport by selfHealReportFlow.collectAsStateWithLifecycle()

                    val fixLogs = remember(processLogs) {
                        processLogs.filter {
                            it.severity == ProcessLogSeverity.HEALED || !it.actionTaken.isNullOrBlank()
                        }
                    }
                    val errorLogs = remember(processLogs) {
                        processLogs.filter {
                            it.severity == ProcessLogSeverity.ERROR || it.severity == ProcessLogSeverity.WARN
                        }
                    }
                    val repairedOutcomes = remember(selfHealReport) {
                        selfHealReport?.outcomes?.filter { it.repaired || !it.repairNote.isNullOrBlank() }.orEmpty()
                    }
                    val errorOutcomes = remember(selfHealReport) {
                        selfHealReport?.outcomes?.filter { it.anomalyFound }.orEmpty()
                    }
                    val fixCount = maxOf(fixLogs.size, selfHealReport?.repairsApplied ?: 0, repairedOutcomes.size)
                    val errorCount = maxOf(errorLogs.size, selfHealReport?.anomaliesDetected ?: 0, errorOutcomes.size)

                    val filteredLogs = remember(processLogs, selectedCategory, statusFilter, fixLogs, errorLogs) {
                        val base = when (statusFilter) {
                            SelfHealStatusFilter.ALL -> processLogs
                            SelfHealStatusFilter.FIX -> fixLogs
                            SelfHealStatusFilter.ERROR -> errorLogs
                        }
                        val filtered = if (selectedCategory == null) base else base.filter { it.category == selectedCategory }
                        if (filtered.size > 160) filtered.take(160) else filtered
                    }

                    if (isTwoPane) {
                        // Tablet / Wide Landscape: Independent side-by-side virtualized panes (zero scroll competition)
                        val leftListState = rememberLazyListState()
                        val rightListState = rememberLazyListState()

                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            LazyColumn(
                                state = leftListState,
                                modifier = Modifier
                                    .weight(0.49f)
                                    .fillMaxHeight()
                                    .systemGestureExclusion()
                                    .testTag("settings_scroll_list"),
                                contentPadding = PaddingValues(vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                item(key = "prefs_section", contentType = "prefs_card") {
                                    SettingsMarketPreferencesSection(
                                        isLiveEnabled = isLiveEnabled,
                                        language = language,
                                        currency = currency,
                                        themeMode = themeMode,
                                        countdownSecondsFlow = countdownSecondsFlow,
                                        onToggleLive = onToggleLive,
                                        onToggleLanguage = onToggleLanguage,
                                        onToggleCurrency = onToggleCurrency,
                                        onSelectThemeMode = onSelectThemeMode
                                    )
                                }
                                item(key = "cloud_section", contentType = "cloud_card") {
                                    SettingsCloudBackupSection(
                                        cloudBackupStatusFlow = cloudBackupStatusFlow,
                                        isId = isId,
                                        onGoogleSignInSuccess = onGoogleSignInSuccess,
                                        onGoogleSignInError = onGoogleSignInError,
                                        onBackupToCloud = onBackupToCloud,
                                        onRestoreFromCloud = onRestoreFromCloud,
                                        onSignOutCloud = onSignOutCloud
                                    )
                                }
                                item(key = "ota_update_section", contentType = "ota_update_card") {
                                    SettingsAppUpdateSection(
                                        updateStateFlow = appUpdateStateFlow,
                                        isId = isId,
                                        onCheckForUpdates = triggerCheckForUpdates
                                    )
                                }
                                item(key = "gemma_bg_section", contentType = "gemma_bg_card") {
                                    SettingsGemmaBackgroundSection(
                                        gemmaStateFlow = gemmaBackgroundStateFlow,
                                        isId = isId,
                                        onToggleEnabled = onToggleGemmaBackgroundEnabled,
                                        onToggleRole = onToggleGemmaBackgroundRole,
                                        onRunNow = onRunGemmaBackgroundNow
                                    )
                                }
                                item(key = "telemetry_section", contentType = "telemetry_card") {
                                    SettingsTelemetrySection(
                                        systemTelemetryFlow = systemTelemetryFlow,
                                        liveLearningStateFlow = liveLearningStateFlow,
                                        isId = isId,
                                        onRefreshTelemetry = onOpenSettings,
                                        onClearCache = onClearTempCache,
                                        onRunLearningNow = onRunLearningNow,
                                        onSynthesizeAlgo = onSynthesizeAlgo
                                    )
                                }
                            }

                            LazyColumn(
                                state = rightListState,
                                modifier = Modifier
                                    .weight(0.51f)
                                    .fillMaxHeight()
                                    .systemGestureExclusion()
                                    .testTag("settings_logs_list"),
                                contentPadding = PaddingValues(vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                item(key = "logs_header_controls", contentType = "logs_controls") {
                                    SettingsDiagnosticsHeaderCard(
                                        totalLogsCount = processLogs.size,
                                        fixCount = fixCount,
                                        errorCount = errorCount,
                                        selfHealReport = selfHealReport,
                                        isExpanded = isLogsExpanded,
                                        selectedCategory = selectedCategory,
                                        statusFilter = statusFilter,
                                        isId = isId,
                                        onToggleExpand = { isLogsExpanded = !isLogsExpanded },
                                        onSelectCategory = { selectedCategoryName = it?.name },
                                        onSelectStatusFilter = { statusFilterName = it.name },
                                        onRunSelfHealAudit = onRunSelfHealAudit,
                                        onRunSelfHealFaultTest = onRunSelfHealFaultTest,
                                        onClearLogs = onClearExecutionLogs
                                    )
                                }

                                if (isLogsExpanded) {
                                    virtualizedLogStreamItems(
                                        filteredLogs = filteredLogs,
                                        repairedOutcomes = repairedOutcomes,
                                        errorOutcomes = errorOutcomes,
                                        statusFilter = statusFilter,
                                        isId = isId
                                    )
                                }
                            }
                        }
                    } else {
                        // Phone / Compact: Single unified LazyColumn with ZERO nested vertical scroll!
                        val listState = rememberLazyListState()

                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .systemGestureExclusion()
                                .testTag("settings_scroll_list"),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Keep top 4 section headers together as item 0 so settings_logs_disclosure_row
                            // is always present in semantics tree without pre-rendering log rows.
                            item(key = "settings_core_cards", contentType = "settings_core_cards") {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    SettingsMarketPreferencesSection(
                                        isLiveEnabled = isLiveEnabled,
                                        language = language,
                                        currency = currency,
                                        themeMode = themeMode,
                                        countdownSecondsFlow = countdownSecondsFlow,
                                        onToggleLive = onToggleLive,
                                        onToggleLanguage = onToggleLanguage,
                                        onToggleCurrency = onToggleCurrency,
                                        onSelectThemeMode = onSelectThemeMode
                                    )

                                    SettingsCloudBackupSection(
                                        cloudBackupStatusFlow = cloudBackupStatusFlow,
                                        isId = isId,
                                        onGoogleSignInSuccess = onGoogleSignInSuccess,
                                        onGoogleSignInError = onGoogleSignInError,
                                        onBackupToCloud = onBackupToCloud,
                                        onRestoreFromCloud = onRestoreFromCloud,
                                        onSignOutCloud = onSignOutCloud
                                    )

                                    SettingsAppUpdateSection(
                                        updateStateFlow = appUpdateStateFlow,
                                        isId = isId,
                                        onCheckForUpdates = triggerCheckForUpdates
                                    )

                                    SettingsGemmaBackgroundSection(
                                        gemmaStateFlow = gemmaBackgroundStateFlow,
                                        isId = isId,
                                        onToggleEnabled = onToggleGemmaBackgroundEnabled,
                                        onToggleRole = onToggleGemmaBackgroundRole,
                                        onRunNow = onRunGemmaBackgroundNow
                                    )

                                    SettingsTelemetrySection(
                                        systemTelemetryFlow = systemTelemetryFlow,
                                        liveLearningStateFlow = liveLearningStateFlow,
                                        isId = isId,
                                        onRefreshTelemetry = onOpenSettings,
                                        onClearCache = onClearTempCache,
                                        onRunLearningNow = onRunLearningNow,
                                        onSynthesizeAlgo = onSynthesizeAlgo
                                    )

                                    SettingsDiagnosticsHeaderCard(
                                        totalLogsCount = processLogs.size,
                                        fixCount = fixCount,
                                        errorCount = errorCount,
                                        selfHealReport = selfHealReport,
                                        isExpanded = isLogsExpanded,
                                        selectedCategory = selectedCategory,
                                        statusFilter = statusFilter,
                                        isId = isId,
                                        onToggleExpand = { isLogsExpanded = !isLogsExpanded },
                                        onSelectCategory = { selectedCategoryName = it?.name },
                                        onSelectStatusFilter = { statusFilterName = it.name },
                                        onRunSelfHealAudit = onRunSelfHealAudit,
                                        onRunSelfHealFaultTest = onRunSelfHealFaultTest,
                                        onClearLogs = onClearExecutionLogs
                                    )
                                }
                            }

                            if (isLogsExpanded) {
                                virtualizedLogStreamItems(
                                    filteredLogs = filteredLogs,
                                    repairedOutcomes = repairedOutcomes,
                                    errorOutcomes = errorOutcomes,
                                    statusFilter = statusFilter,
                                    isId = isId
                                )
                            }

                            item(key = "settings_bottom_spacer", contentType = "spacer") {
                                Spacer(Modifier.height(10.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun LazyListScope.virtualizedLogStreamItems(
    filteredLogs: List<AppProcessLogEntry>,
    repairedOutcomes: List<AlgorithmCheckOutcome>,
    errorOutcomes: List<AlgorithmCheckOutcome>,
    statusFilter: SelfHealStatusFilter,
    isId: Boolean
) {
    if (statusFilter == SelfHealStatusFilter.FIX && repairedOutcomes.isNotEmpty()) {
        items(
            items = repairedOutcomes,
            key = { outcome -> "outcome_fix_${outcome.monitorId}" },
            contentType = { "outcome_fix" }
        ) { outcome ->
            SelfHealOutcomeRow(outcome = outcome, isErrorMode = false)
        }
    }

    if (statusFilter == SelfHealStatusFilter.ERROR && errorOutcomes.isNotEmpty()) {
        items(
            items = errorOutcomes,
            key = { outcome -> "outcome_err_${outcome.monitorId}" },
            contentType = { "outcome_err" }
        ) { outcome ->
            SelfHealOutcomeRow(outcome = outcome, isErrorMode = true)
        }
    }

    if (filteredLogs.isEmpty() &&
        !(statusFilter == SelfHealStatusFilter.FIX && repairedOutcomes.isNotEmpty()) &&
        !(statusFilter == SelfHealStatusFilter.ERROR && errorOutcomes.isNotEmpty())
    ) {
        item(key = "logs_empty_state", contentType = "logs_empty") {
            val tpColors = TradePulseTheme.colors
            val emptyText = when (statusFilter) {
                SelfHealStatusFilter.FIX -> if (isId) {
                    "Seluruh mesin algoritma berada dalam batas sehat (0 perbaikan diperlukan). Tekan Audit untuk memverifikasi ulang."
                } else {
                    "All algorithm engines are within healthy bounds (0 fixes required). Tap Audit to re-verify."
                }
                SelfHealStatusFilter.ERROR -> if (isId) {
                    "0 error atau anomali terdeteksi pada seluruh algoritma yang berjalan."
                } else {
                    "0 errors or anomalies detected across all running algorithms."
                }
                SelfHealStatusFilter.ALL -> if (isId) {
                    "Belum ada entri log pada kategori ini. Tekan Audit untuk menjalankan pemeriksaan sekarang."
                } else {
                    "No log entries in this category yet. Tap Audit to run a system check now."
                }
            }
            val isDark = tpColors.isDark
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(
                        Brush.linearGradient(
                            colors = if (isDark) {
                                listOf(tpColors.cardBg, Color(0xFF141B27))
                            } else {
                                listOf(Color(0xFFDDEAFF), Color(0xFFF3F8FF))
                            }
                        )
                    )
                    .padding(14.dp)
            ) {
                Text(
                    text = emptyText,
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = tpColors.textMuted
                    )
                )
            }
        }
    } else {
        itemsIndexed(
            items = filteredLogs,
            key = { _, entry -> "log_${entry.id}" },
            contentType = { _, _ -> "log_entry" }
        ) { index, entry ->
            VirtualizedLogEntryCard(
                entry = entry,
                showDividerBelow = index < filteredLogs.lastIndex
            )
        }
    }
}

@Composable
private fun SettingsMarketPreferencesSection(
    isLiveEnabled: Boolean,
    language: AppLanguage,
    currency: DisplayCurrency,
    themeMode: AppThemeMode,
    countdownSecondsFlow: StateFlow<Int>,
    onToggleLive: () -> Unit,
    onToggleLanguage: () -> Unit,
    onToggleCurrency: () -> Unit,
    onSelectThemeMode: (AppThemeMode) -> Unit
) {
    val isId = language == AppLanguage.ID
    val haptics = rememberTactileHaptics()
    val tpColors = TradePulseTheme.colors

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SettingsSectionLabel(
            title = if (isId) "PREFERENSI PASAR" else "MARKET PREFERENCES"
        )
        AppleInsetGroupedCard(
            cornerRadius = ConcentricTokens.CardRadius,
            elevation = 4.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isId) "Pembaruan Harga Live" else "Live Price Updates",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            color = tpColors.textPrimary
                        )
                    )
                    // Isolated 1-second tick collector so countdown never recomposes parent cards/logs
                    LivePriceUpdatesSubtitle(
                        countdownSecondsFlow = countdownSecondsFlow,
                        isLiveEnabled = isLiveEnabled,
                        isId = isId
                    )
                }
                Switch(
                    checked = isLiveEnabled,
                    onCheckedChange = { enabled ->
                        haptics.toggle(enabled)
                        onToggleLive()
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = AppleGreen
                    )
                )
            }

            AppleInsetHairlineDivider(startIndent = 14.dp, endIndent = 14.dp)

            Box(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                PreferenceThemeRow(
                    title = if (isId) "Tema Tampilan" else "Appearance",
                    selectedMode = themeMode,
                    isId = isId,
                    onSelectMode = onSelectThemeMode
                )
            }

            AppleInsetHairlineDivider(startIndent = 14.dp, endIndent = 14.dp)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    PreferenceSegmentedRow(
                        title = if (isId) "Mata Uang" else "Currency",
                        leftLabel = "USD ($)",
                        rightLabel = "IDR (Rp)",
                        isLeftSelected = currency == DisplayCurrency.USD,
                        testTag = "sheet_currency_toggle",
                        onToggle = onToggleCurrency
                    )
                }
                Box(modifier = Modifier.weight(1f)) {
                    PreferenceSegmentedRow(
                        title = if (isId) "Bahasa" else "Language",
                        leftLabel = "ID",
                        rightLabel = "EN",
                        isLeftSelected = language == AppLanguage.ID,
                        testTag = "language_toggle_pill",
                        onToggle = onToggleLanguage
                    )
                }
            }
        }
    }
}

@Composable
private fun LivePriceUpdatesSubtitle(
    countdownSecondsFlow: StateFlow<Int>,
    isLiveEnabled: Boolean,
    isId: Boolean
) {
    val tpColors = TradePulseTheme.colors
    val countdownSeconds by countdownSecondsFlow.collectAsStateWithLifecycle()
    Text(
        text = if (isLiveEnabled) {
            if (isId) "Aktif • menyegarkan dalam ${countdownSeconds}d" else "Active • refreshing in ${countdownSeconds}s"
        } else {
            if (isId) "Dijeda • tarik layar untuk muat manual" else "Paused • pull down to refresh manually"
        },
        style = MaterialTheme.typography.labelSmall.copy(
            fontSize = 11.sp,
            color = if (isLiveEnabled) tpColors.greenText else tpColors.textMuted
        )
    )
}

@Composable
private fun SettingsCloudBackupSection(
    cloudBackupStatusFlow: StateFlow<CloudBackupStatusSnapshot>,
    isId: Boolean,
    onGoogleSignInSuccess: () -> Unit,
    onGoogleSignInError: (String) -> Unit,
    onBackupToCloud: () -> Unit,
    onRestoreFromCloud: () -> Unit,
    onSignOutCloud: () -> Unit
) {
    val context = LocalContext.current
    val authScope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val haptics = rememberTactileHaptics()
    val status by cloudBackupStatusFlow.collectAsStateWithLifecycle()

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SettingsSectionLabel(
            title = if (isId) "CADANGAN CLOUD (FIREBASE)" else "CLOUD BACKUP (FIREBASE)"
        )
        SettingsCloudBackupCard(
            status = status,
            isId = isId,
            onSignInClick = {
                haptics.tap()
                GoogleAuthHelper.onGoogleSignInClicked(
                    context = context,
                    credentialManager = credentialManager,
                    onAuthSuccess = onGoogleSignInSuccess,
                    onAuthError = onGoogleSignInError,
                    scope = authScope
                )
            },
            onBackupClick = {
                haptics.tap()
                onBackupToCloud()
            },
            onRestoreClick = {
                haptics.tap()
                onRestoreFromCloud()
            },
            onSignOutClick = {
                haptics.tap()
                onSignOutCloud()
            }
        )
    }
}

@Composable
private fun SettingsTelemetrySection(
    systemTelemetryFlow: StateFlow<AppSystemTelemetrySnapshot>,
    liveLearningStateFlow: StateFlow<LiveLearningSessionState>,
    isId: Boolean,
    onRefreshTelemetry: () -> Unit,
    onClearCache: () -> Unit,
    onRunLearningNow: () -> Unit,
    onSynthesizeAlgo: () -> Unit
) {
    val tpColors = TradePulseTheme.colors
    val haptics = rememberTactileHaptics()
    val telemetry by systemTelemetryFlow.collectAsStateWithLifecycle()
    val liveLearning by liveLearningStateFlow.collectAsStateWithLifecycle()

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            SettingsSectionLabel(
                title = if (isId) "STATISTIK SISTEM & PEMBELAJARAN" else "SYSTEM & LEARNING TELEMETRY",
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(CircleShape)
                    .clickable {
                        haptics.tap()
                        onRefreshTelemetry()
                    }
                    .testTag("settings_refresh_telemetry_btn"),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(tpColors.blueSoft)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = if (isId) "Segarkan statistik" else "Refresh stats",
                        tint = tpColors.blueAccent,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = if (isId) "Segarkan" else "Refresh",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            color = tpColors.blueAccent
                        ),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
        SettingsSystemTelemetryCard(
            telemetry = telemetry,
            liveLearning = liveLearning,
            isId = isId,
            onClearCache = {
                haptics.tap()
                onClearCache()
            },
            onRunLearningNow = {
                haptics.tap()
                onRunLearningNow()
            },
            onSynthesizeAlgo = {
                haptics.tap()
                onSynthesizeAlgo()
            }
        )
    }
}

@Composable
private fun SettingsSectionLabel(
    title: String,
    modifier: Modifier = Modifier
) {
    val tpColors = TradePulseTheme.colors
    Text(
        text = title,
        style = MaterialTheme.typography.labelSmall.copy(
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.6.sp,
            color = tpColors.textMuted
        ),
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.padding(start = 6.dp)
    )
}

@Composable
private fun SettingsCloudBackupCard(
    status: CloudBackupStatusSnapshot,
    isId: Boolean,
    onSignInClick: () -> Unit,
    onBackupClick: () -> Unit,
    onRestoreClick: () -> Unit,
    onSignOutClick: () -> Unit
) {
    val tpColors = TradePulseTheme.colors
    val isDark = tpColors.isDark
    val account = status.account

    AppleInsetGroupedCard(
        cornerRadius = ConcentricTokens.HeroRadius,
        elevation = 5.dp,
        ambientTint = if (account != null) tpColors.greenAccent else tpColors.blueAccent,
        modifier = Modifier.testTag("settings_cloud_backup_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        colors = if (isDark) {
                            listOf(Color(0xFF131D2D), Color(0xFF10151F))
                        } else {
                            if (account != null) listOf(Color(0xFFD9F5E6), Color(0xFFF3FBF7), Color(0xFFFFFFFF))
                            else listOf(Color(0xFFDCEBFF), Color(0xFFF3F8FF), Color(0xFFFFFFFF))
                        }
                    )
                )
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(if (account != null) tpColors.greenSoft else tpColors.blueSoft),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (account != null) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff,
                        contentDescription = null,
                        tint = if (account != null) tpColors.greenAccent else tpColors.blueAccent,
                        modifier = Modifier.size(19.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = if (account != null) {
                            account.displayName
                        } else {
                            if (isId) "Belum Terhubung ke Cloud" else "Not Connected to Cloud"
                        },
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = tpColors.textPrimary
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (account != null) {
                            val idText = account.email.ifBlank { account.uid.take(12) }
                            if (isId) "$idText • Portofolio, Jurnal & Psikologi Tersinkron" else "$idText • Portfolio, Journal & Mindset Synced"
                        } else {
                            if (isId) "Sinkronisasi otomatis Portofolio, Watchlist & Jurnal di Cloud" else "Unified Cloud sync for Portfolio, Watchlist & Journal"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            color = tpColors.textMuted
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (account == null) {
                    Box(
                        modifier = Modifier
                            .heightIn(min = 42.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.horizontalGradient(
                                    colors = if (isDark) listOf(Color(0xFF29A3FF), Color(0xFF0A84FF))
                                    else listOf(Color(0xFF38ACFF), Color(0xFF0A84FF), Color(0xFF0072F5))
                                )
                            )
                            .clickable(enabled = !status.isSyncing, onClick = onSignInClick)
                            .padding(horizontal = 14.dp, vertical = 9.dp)
                            .testTag("settings_google_signin_btn"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (isId) "Masuk Google" else "Google Sign-In",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            ),
                            maxLines = 1
                        )
                    }
                }
            }

            if (account != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(
                            Brush.linearGradient(
                                colors = if (isDark) listOf(Color(0xFF172738), Color(0xFF121A24))
                                else listOf(Color(0xFFE0F4EA), Color(0xFFF3FBF7))
                            )
                        )
                        .padding(horizontal = 13.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    val lastText = if (status.lastBackupEpochMs > 0L) {
                        formatSettingsTimestamp(status.lastBackupEpochMs, isId)
                    } else {
                        if (isId) "Menunggu sinkronisasi otomatis..." else "Awaiting automatic sync..."
                    }
                    Text(
                        text = if (isId) "Cadangan terakhir: $lastText" else "Last backup: $lastText",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            color = tpColors.textPrimary
                        )
                    )
                    if (status.lastBackupEpochMs > 0L) {
                        Text(
                            text = if (isId) {
                                "${status.backedUpHoldingsCount} portofolio • ${status.backedUpWatchlistCount} watchlist • ${status.backedUpMlUpdates} bobot ML"
                            } else {
                                "${status.backedUpHoldingsCount} holdings • ${status.backedUpWatchlistCount} watchlist • ${status.backedUpMlUpdates} ML updates"
                            },
                            style = TabularMonoTextStyle.copy(
                                fontSize = 10.5.sp,
                                color = tpColors.textMuted
                            )
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.horizontalGradient(
                                    colors = if (isDark) listOf(Color(0xFF29A3FF), Color(0xFF0A84FF))
                                    else listOf(Color(0xFF38ACFF), Color(0xFF0A84FF), Color(0xFF0072F5))
                                )
                            )
                            .clickable(enabled = !status.isSyncing, onClick = onBackupClick)
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .testTag("settings_cloud_backup_btn"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        if (status.isSyncing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                                color = Color.White
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.CloudUpload,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = if (isId) "Cadangkan" else "Back Up",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            ),
                            maxLines = 1
                        )
                    }

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp)
                            .clip(CircleShape)
                            .background(tpColors.blueSoft)
                            .clickable(enabled = !status.isSyncing, onClick = onRestoreClick)
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .testTag("settings_cloud_restore_btn"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CloudDownload,
                            contentDescription = null,
                            tint = tpColors.blueOnSoft,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = if (isId) "Pulihkan" else "Restore",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = tpColors.blueOnSoft
                            ),
                            maxLines = 1
                        )
                    }

                    Row(
                        modifier = Modifier
                            .heightIn(min = 44.dp)
                            .clip(CircleShape)
                            .background(tpColors.subtleSurface)
                            .clickable(enabled = !status.isSyncing, onClick = onSignOutClick)
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .testTag("settings_cloud_signout_btn"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Logout,
                            contentDescription = null,
                            tint = tpColors.redText,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (isId) "Keluar" else "Out",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                color = tpColors.redText
                            )
                        )
                    }
                }
            }

            status.statusMessage?.takeIf { it.isNotBlank() }?.let { msg ->
                Text(
                    text = msg,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Medium,
                        color = tpColors.greenText
                    )
                )
            }
            status.errorMessage?.takeIf { it.isNotBlank() }?.let { err ->
                Text(
                    text = err,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Medium,
                        color = tpColors.redText
                    )
                )
            }
        }
    }
}

@Composable
private fun SettingsSystemTelemetryCard(
    telemetry: AppSystemTelemetrySnapshot,
    liveLearning: LiveLearningSessionState,
    isId: Boolean,
    onClearCache: () -> Unit,
    onRunLearningNow: () -> Unit,
    onSynthesizeAlgo: () -> Unit
) {
    val tpColors = TradePulseTheme.colors
    val isDark = tpColors.isDark
    val haptics = rememberTactileHaptics()
    val synthesizedAlgo by AutonomousAlgorithmSynthesizerEngine.activeAlgorithmFlow.collectAsStateWithLifecycle()

    AppleInsetGroupedCard(
        cornerRadius = ConcentricTokens.HeroRadius,
        elevation = 5.dp,
        ambientTint = Color(0xFFAF52DE),
        modifier = Modifier.testTag("settings_telemetry_card")
    ) {
        val lastExStr = remember(telemetry.lastExchangeEpochMs, isId) {
            if (telemetry.lastExchangeEpochMs > 0L) {
                formatSettingsTimestamp(telemetry.lastExchangeEpochMs, isId)
            } else {
                if (isId) "Belum ada" else "None yet"
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        colors = if (isDark) {
                            listOf(Color(0xFF171326), Color(0xFF111622), Color(0xFF10131A))
                        } else {
                            listOf(Color(0xFFE9DEFF), Color(0xFFF3F7FF), Color(0xFFFFFFFF))
                        }
                    )
                )
        ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(24.dp))
                    .background(
                        Brush.verticalGradient(
                            colors = if (isDark) {
                                listOf(Color(0xFF182942), Color(0xFF121824))
                            } else {
                                listOf(Color(0xFFD5E7FF), Color(0xFFF1F7FF))
                            }
                        )
                    )
                    .border(
                        width = 0.75.dp,
                        color = if (isDark) Color.White.copy(alpha = 0.10f) else Color(0xFFBBD6F7),
                        shape = RoundedCornerShape(24.dp)
                    )
                    .padding(11.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(tpColors.blueSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Storage,
                                contentDescription = null,
                                tint = tpColors.blueAccent,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        Text(
                            text = if (isId) "Cache Tersimpan" else "Stored Cache",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                color = tpColors.textPrimary
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(tpColors.cardBg)
                            .clickable(onClick = onClearCache)
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                            .testTag("settings_clear_cache_btn"),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteSweep,
                                contentDescription = if (isId) "Bersihkan cache" else "Clear cache",
                                tint = tpColors.textSecondary,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = if (isId) "Bersihkan" else "Clear",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = tpColors.textSecondary
                                ),
                                maxLines = 1
                            )
                        }
                    }
                }
                Text(
                    text = formatByteSize(telemetry.totalCacheBytes),
                    style = TabularMonoTextStyle.copy(
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = tpColors.textPrimary
                    )
                )
                Text(
                    text = if (isId) {
                        "${telemetry.totalCacheItemsCount} item (${telemetry.cachedSnapshotsCount} aset • ${telemetry.cachedCandlesCount} bar)"
                    } else {
                        "${telemetry.totalCacheItemsCount} items (${telemetry.cachedSnapshotsCount} assets • ${telemetry.cachedCandlesCount} bars)"
                    },
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        color = tpColors.textSecondary
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (isId) {
                        "AI:${telemetry.cachedAiEntriesCount} • Tek:${telemetry.cachedTechnicalAnalysesCount} • Log:${telemetry.cachedEpisodesCount}"
                    } else {
                        "AI:${telemetry.cachedAiEntriesCount} • Tech:${telemetry.cachedTechnicalAnalysesCount} • Log:${telemetry.cachedEpisodesCount}"
                    },
                    style = TabularMonoTextStyle.copy(
                        fontSize = 9.5.sp,
                        color = tpColors.textMuted
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(24.dp))
                    .background(
                        Brush.verticalGradient(
                            colors = if (isDark) {
                                listOf(Color(0xFF142E25), Color(0xFF121821))
                            } else {
                                listOf(Color(0xFFD2F4E3), Color(0xFFF1FBF6))
                            }
                        )
                    )
                    .border(
                        width = 0.75.dp,
                        color = if (isDark) Color.White.copy(alpha = 0.10f) else Color(0xFFAADEC2),
                        shape = RoundedCornerShape(24.dp)
                    )
                    .padding(11.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(tpColors.greenSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SwapVert,
                            contentDescription = null,
                            tint = tpColors.greenAccent,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Text(
                        text = if (isId) "Pertukaran Data" else "Data Exchanges",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            color = tpColors.textPrimary
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = "${telemetry.totalDataExchanges}x • ${formatByteSize(telemetry.totalTransferredBytes)}",
                    style = TabularMonoTextStyle.copy(
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = tpColors.textPrimary
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (isId) {
                        "Pasar:${telemetry.marketDataExchanges}x • Berita:${telemetry.newsExchanges}x • AI:${telemetry.cloudAndAiExchanges}x"
                    } else {
                        "Mkt:${telemetry.marketDataExchanges}x • News:${telemetry.newsExchanges}x • AI:${telemetry.cloudAndAiExchanges}x"
                    },
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        color = tpColors.textSecondary
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (isId) "Terakhir: $lastExStr" else "Latest: $lastExStr",
                    style = TabularMonoTextStyle.copy(
                        fontSize = 9.5.sp,
                        color = tpColors.textMuted
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        AppleInsetHairlineDivider(startIndent = 14.dp, endIndent = 14.dp)

        val lastLearnStr = remember(telemetry.lastLearnedEpochMs, isId) {
            if (telemetry.lastLearnedEpochMs > 0L) {
                formatSettingsTimestamp(telemetry.lastLearnedEpochMs, isId)
            } else {
                if (isId) "Kalibrasi awal aktif" else "Initial baseline active"
            }
        }
        val bssStr = String.format(Locale.US, "%+.1f%%", telemetry.brierSkillScorePct)
        val mccStr = String.format(Locale.US, "%+.2f", telemetry.mccScore)
        val eceStr = String.format(Locale.US, "%.1f%%", telemetry.ecePct)
        val marketAccDisp = telemetry.estimatedAccuracyPct.toInt().coerceIn(0, 100)
        val oosDisp = telemetry.walkForwardDirectionalAccuracyPct.takeIf { it > 0 } ?: marketAccDisp
        val hcDisp = telemetry.highConvictionAccuracyPct.takeIf { it > 0 } ?: oosDisp
        val purpleAccent = Color(0xFFAF52DE)
        val purpleBg = purpleAccent.copy(alpha = if (tpColors.isDark) 0.22f else 0.12f)

        SettingsTelemetryRow(
            icon = Icons.Rounded.Psychology,
            iconTint = purpleAccent,
            iconBg = purpleBg,
            title = if (isId) "Progres Pembelajaran" else "Learning Progress",
            headlineValue = if (isId) {
                "Kognitif ${telemetry.cognitiveMasteryPct}% • Pasar $marketAccDisp% • ${telemetry.totalWeightUpdates} upd"
            } else {
                "Cognitive ${telemetry.cognitiveMasteryPct}% • Market $marketAccDisp% • ${telemetry.totalWeightUpdates} upd"
            },
            detailLine1 = "",
            detailLine2 = if (isId) {
                "${telemetry.trainingEpochsCompleted} epoch • ${telemetry.walkForwardBarsTrained} bar • ${telemetry.learnedVocabularyCount} istilah • $lastLearnStr"
            } else {
                "${telemetry.trainingEpochsCompleted} epochs • ${telemetry.walkForwardBarsTrained} bars • ${telemetry.learnedVocabularyCount} terms • $lastLearnStr"
            },
            trailingAction = {
                val isTrainingNow = liveLearning.isTraining
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .clickable(enabled = !isTrainingNow, onClick = onRunLearningNow)
                        .testTag("settings_train_audit_btn"),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(purpleBg)
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (isTrainingNow) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(12.dp),
                                strokeWidth = 1.8.dp,
                                color = purpleAccent
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Bolt,
                                contentDescription = if (isId) "Latih dan audit sekarang" else "Train and audit now",
                                tint = purpleAccent,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                        Text(
                            text = if (isTrainingNow) {
                                if (isId) "Berlatih..." else "Training..."
                            } else {
                                if (isId) "Latih" else "Train"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = purpleAccent
                            ),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            },
            extraContent = {
                val prefersReducedMotion = rememberPrefersReducedMotion()
                val targetProgress = if (liveLearning.isTraining) {
                    liveLearning.progress.coerceIn(0.05f, 1f)
                } else {
                    (telemetry.cognitiveMasteryPct / 100f).coerceIn(0.02f, 1f)
                }
                val animatedProgress by animateFloatAsState(
                    targetValue = targetProgress,
                    animationSpec = if (prefersReducedMotion) tween(0) else spring(dampingRatio = 0.80f, stiffness = 140f),
                    label = "live_learning_progress"
                )
                val pulseAlpha = if (liveLearning.isTraining && !prefersReducedMotion) {
                    val inf = rememberInfiniteTransition(label = "live_learn_pulse")
                    inf.animateFloat(
                        initialValue = 0.35f,
                        targetValue = 1f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(durationMillis = 650),
                            repeatMode = RepeatMode.Reverse
                        ),
                        label = "pulse_dot"
                    ).value
                } else {
                    1f
                }
                val stageBadgeText = if (liveLearning.isTraining) {
                    "${kotlin.math.round(animatedProgress * 100f).toInt().coerceIn(1, 99)}%"
                } else {
                    "OOS $oosDisp%"
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .background(
                                Brush.linearGradient(
                                    colors = if (liveLearning.isTraining) {
                                        if (isDark) listOf(Color(0xFF2D1942), Color(0xFF1D132B))
                                        else listOf(Color(0xFFE7D3FB), Color(0xFFF6EEFE))
                                    } else {
                                        if (isDark) listOf(Color(0xFF201830), Color(0xFF141824))
                                        else listOf(Color(0xFFEDE0FC), Color(0xFFF7F2FE))
                                    }
                                )
                            )
                            .border(
                                width = 0.75.dp,
                                color = if (isDark) purpleAccent.copy(alpha = 0.30f) else purpleAccent.copy(alpha = 0.25f),
                                shape = RoundedCornerShape(22.dp)
                            )
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .testTag("settings_live_learning_progress"),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .alpha(pulseAlpha)
                                        .clip(CircleShape)
                                        .background(if (liveLearning.isTraining) purpleAccent else tpColors.greenAccent)
                                )
                                val stageHeadline = if (liveLearning.isTraining) {
                                    val title = if (isId) liveLearning.stageTitleId else liveLearning.stageTitleEn
                                    if (liveLearning.currentStepIndex > 0) {
                                        "${liveLearning.currentStepIndex}/${liveLearning.totalSteps} • $title"
                                    } else {
                                        title
                                    }
                                } else if (liveLearning.completedAtMillis > 0L) {
                                    if (isId) liveLearning.stageDetailId else liveLearning.stageDetailEn
                                } else {
                                    if (isId) "Kalibrasi Walk-Forward Aktif" else "Walk-Forward Calibration Active"
                                }
                                Text(
                                    text = stageHeadline,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (liveLearning.isTraining) purpleAccent else tpColors.textPrimary
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stageBadgeText,
                                style = TabularMonoTextStyle.copy(
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = purpleAccent
                                ),
                                maxLines = 1
                            )
                        }

                        if (liveLearning.isTraining) {
                            val subDetail = if (isId) liveLearning.stageDetailId else liveLearning.stageDetailEn
                            if (subDetail.isNotBlank()) {
                                Text(
                                    text = subDetail,
                                    style = TabularMonoTextStyle.copy(
                                        fontSize = 9.5.sp,
                                        color = tpColors.textSecondary
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        LinearProgressIndicator(
                            progress = { animatedProgress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(CircleShape),
                            color = purpleAccent,
                            trackColor = tpColors.textMuted.copy(alpha = 0.16f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        TelemetryMiniChip(
                            label = if (isId) "Deskripsi" else "Describe",
                            value = "${telemetry.describeScorePct}%",
                            accent = purpleAccent,
                            modifier = Modifier.weight(1f)
                        )
                        TelemetryMiniChip(
                            label = if (isId) "Jelaskan" else "Explain",
                            value = "${telemetry.explainScorePct}%",
                            accent = purpleAccent,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        TelemetryMiniChip(
                            label = if (isId) "Penalaran" else "Reasoning",
                            value = "${telemetry.reasoningScorePct}%",
                            accent = purpleAccent,
                            modifier = Modifier.weight(1f)
                        )
                        TelemetryMiniChip(
                            label = "Autocorrect",
                            value = "${telemetry.autocorrectScorePct}% (${telemetry.autocorrectFixesApplied}x)",
                            accent = purpleAccent,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(CircleShape)
                            .background(
                                Brush.horizontalGradient(
                                    colors = if (isDark) listOf(tpColors.subtleSurface, Color(0xFF151923))
                                    else listOf(Color(0xFFE7EFFC), Color(0xFFF3F6FC))
                                )
                            )
                            .padding(horizontal = 11.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "OOS $oosDisp% (${hcDisp}%)",
                            style = TabularMonoTextStyle.copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = tpColors.textSecondary
                            ),
                            maxLines = 1
                        )
                        Text(
                            text = "BSS $bssStr",
                            style = TabularMonoTextStyle.copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (telemetry.brierSkillScorePct >= 0.0) tpColors.greenText else tpColors.amberText
                            ),
                            maxLines = 1
                        )
                        Text(
                            text = "MCC $mccStr · ECE $eceStr",
                            style = TabularMonoTextStyle.copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = tpColors.textSecondary
                            ),
                            maxLines = 1
                        )
                    }

                    val comprehension by AdaptiveMlLearningEngine.comprehensionReportFlow.collectAsStateWithLifecycle()
                    val gateTint = when (comprehension.generalizationGateStatus) {
                        "ACCEPTED", "VERIFIED_BASELINE" -> tpColors.greenText
                        "DAMPED_PROXIMAL" -> tpColors.amberText
                        else -> AppleRed
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(CircleShape)
                            .background(
                                Brush.horizontalGradient(
                                    colors = if (isDark) listOf(tpColors.subtleSurface, Color(0xFF151C24))
                                    else listOf(Color(0xFFDDF3E8), Color(0xFFEBF4FF))
                                )
                            )
                            .padding(horizontal = 11.dp, vertical = 5.dp)
                            .testTag("settings_ml_comprehension_strip"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isId) {
                                "Pemahaman Kausal ${comprehension.comprehensionScorePct}% (${comprehension.causalProbesPassed}/${comprehension.causalProbesTotal})"
                            } else {
                                "Causal Comprehension ${comprehension.comprehensionScorePct}% (${comprehension.causalProbesPassed}/${comprehension.causalProbesTotal})"
                            },
                            style = TabularMonoTextStyle.copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = tpColors.textPrimary
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = comprehension.generalizationGateStatus,
                            style = TabularMonoTextStyle.copy(
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = gateTint
                            ),
                            maxLines = 1
                        )
                    }

                    // Autonomous Algorithm Synthesizer Live Card
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .background(
                                Brush.linearGradient(
                                    colors = if (isDark) {
                                        listOf(Color(0xFF16253E), Color(0xFF131A26))
                                    } else {
                                        listOf(Color(0xFFD5E6FF), Color(0xFFEFF5FF))
                                    }
                                )
                            )
                            .border(
                                width = 0.75.dp,
                                color = if (isDark) tpColors.blueAccent.copy(alpha = 0.25f) else Color(0xFFB3CEF8),
                                shape = RoundedCornerShape(24.dp)
                            )
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(tpColors.blueSoft)
                                        .padding(horizontal = 7.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = "GEN-${synthesizedAlgo.generation}",
                                        style = TabularMonoTextStyle.copy(
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = tpColors.blueAccent
                                        )
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(
                                            if (synthesizedAlgo.isOosVerified) tpColors.greenSoft
                                            else AppleAmber.copy(alpha = if (tpColors.isDark) 0.20f else 0.18f)
                                        )
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = "${synthesizedAlgo.verifiedChecksPassed}/${synthesizedAlgo.verifiedChecksTotal} Verif",
                                        style = TabularMonoTextStyle.copy(
                                            fontSize = 8.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (synthesizedAlgo.isOosVerified) tpColors.greenText else tpColors.amberText
                                        )
                                    )
                                }
                                Text(
                                    text = if (isId) synthesizedAlgo.displayNameId else synthesizedAlgo.displayNameEn,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = tpColors.textPrimary
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.width(6.dp))
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(
                                        Brush.horizontalGradient(
                                            colors = if (isDark) listOf(tpColors.blueSoft, Color(0xFF1A3458))
                                            else listOf(Color(0xFFC0DCFF), tpColors.blueSoft)
                                        )
                                    )
                                    .clickable {
                                        haptics.tap()
                                        onSynthesizeAlgo()
                                    }
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                                    .testTag("settings_evolve_synth_algo_btn")
                            ) {
                                Text(
                                    text = if (isId) "Sintesis Baru" else "Synthesize",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = tpColors.blueOnSoft
                                    )
                                )
                            }
                        }
                        Text(
                            text = "${synthesizedAlgo.symbolicFormula} • ${synthesizedAlgo.walkForwardBarsEvaluated} sampel • WinRate ${synthesizedAlgo.walkForwardWinRatePct}% • Brier ${String.format(Locale.US, "%.4f", synthesizedAlgo.walkForwardBrierScore)} (${String.format(Locale.US, "%+.1f%%", synthesizedAlgo.brierSkillImprovementPct)} vs ${if (isId) synthesizedAlgo.baselineDescriptionId else synthesizedAlgo.baselineDescriptionEn})",
                            style = TabularMonoTextStyle.copy(
                                fontSize = 9.5.sp,
                                color = tpColors.blueAccent
                            ),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isId) synthesizedAlgo.synthesisNarrativeId else synthesizedAlgo.synthesisNarrativeEn,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                color = tpColors.textSecondary,
                                lineHeight = 13.sp
                            ),
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                        val supremeState by SupremeGoverningOrchestrator.governanceStateFlow.collectAsStateWithLifecycle()
                        val equilibriumState by FalseCodeSelfRepairAndEquilibriumEngine.equilibriumStateFlow.collectAsStateWithLifecycle()
                        val uiSpec = TradePulseTheme.adaptive.uiSpec
                        Text(
                            text = if (isId) {
                                "Algoritma Tertinggi • Konsensus ${supremeState.councilApprovedCount}/${supremeState.councilTotalCount} • UI ${uiSpec.verifiedInvariantsPassed}/${uiSpec.verifiedInvariantsTotal} Kapsul • Equilibrium ${equilibriumState.equilibriumIndexPct}%"
                            } else {
                                "SupremeGovernor • Consensus ${supremeState.councilApprovedCount}/${supremeState.councilTotalCount} • UI ${uiSpec.verifiedInvariantsPassed}/${uiSpec.verifiedInvariantsTotal} Capsule • Equilibrium ${equilibriumState.equilibriumIndexPct}%"
                            },
                            style = TabularMonoTextStyle.copy(
                                fontSize = 9.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (supremeState.unanimousConsensus && uiSpec.isPreRenderVerified && equilibriumState.isBalanced) tpColors.greenText else tpColors.amberText
                            ),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Battery-Smart Background Online Learning Status & Doze Exemption Strip
                    val bgContext = LocalContext.current
                    val bgHealth = remember(telemetry.lastLearnedEpochMs, telemetry.totalWeightUpdates, isId) {
                        AutonomousLmTrainingScheduler.readBackgroundLearningHealth(bgContext)
                    }
                    val modeLabel = when (bgHealth.battery.mode) {
                        BackgroundBatteryMode.CHARGING_OPTIMAL ->
                            if (isId) "Cas Penuh (${bgHealth.battery.batteryPct}%)" else "Charging Full (${bgHealth.battery.batteryPct}%)"
                        BackgroundBatteryMode.ECO_POWER_SAVER ->
                            if (isId) "Hemat Baterai Eco (${bgHealth.battery.batteryPct}%)" else "Battery Saver Eco (${bgHealth.battery.batteryPct}%)"
                        BackgroundBatteryMode.HEALTHY_AUTONOMOUS ->
                            if (isId) "Aktif 15m (${bgHealth.battery.batteryPct}%)" else "15m Active (${bgHealth.battery.batteryPct}%)"
                    }
                    val bgCyclesText = if (bgHealth.schedule.lastTrainedEpochMs > 0L) {
                        val ts = formatSettingsTimestamp(bgHealth.schedule.lastTrainedEpochMs, isId)
                        if (isId) "${bgHealth.schedule.cyclesCompleted} siklus • $ts" else "${bgHealth.schedule.cyclesCompleted} cycles • $ts"
                    } else {
                        if (isId) "Menunggu siklus latar 15m / cas" else "Awaiting 15m / charging cycle"
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .background(
                                Brush.horizontalGradient(
                                    colors = if (isDark) listOf(Color(0xFF152420), Color(0xFF131A24))
                                    else listOf(Color(0xFFD8F4E6), Color(0xFFEAF4FF))
                                )
                            )
                            .border(
                                width = 0.75.dp,
                                color = if (isDark) Color.White.copy(alpha = 0.10f) else Color(0xFFB3DFCA),
                                shape = RoundedCornerShape(22.dp)
                            )
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(1.dp)
                        ) {
                            Text(
                                text = if (isId) {
                                    "Belajar Latar: $modeLabel"
                                } else {
                                    "Bg Learner: $modeLabel"
                                },
                                style = TabularMonoTextStyle.copy(
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = when {
                                        bgHealth.battery.mode == BackgroundBatteryMode.ECO_POWER_SAVER -> tpColors.amberText
                                        bgHealth.battery.isIgnoringBatteryOptimizations -> tpColors.greenText
                                        else -> tpColors.blueAccent
                                    }
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = bgCyclesText,
                                style = TabularMonoTextStyle.copy(
                                    fontSize = 9.sp,
                                    color = tpColors.textSecondary
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        val isUnrestricted = bgHealth.battery.isIgnoringBatteryOptimizations
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(CircleShape)
                                .clickable {
                                    haptics.tap()
                                    AutonomousLmTrainingScheduler.openBatteryOptimizationSettings(bgContext)
                                }
                                .testTag("settings_battery_optimization_btn"),
                            contentAlignment = Alignment.CenterEnd
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (isUnrestricted) tpColors.greenSoft else tpColors.blueSoft)
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (isUnrestricted) {
                                        if (isId) "Baterai Bebas ✓" else "Unrestricted ✓"
                                    } else {
                                        if (isId) "Bebaskan Baterai" else "Allow Bg Battery"
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isUnrestricted) tpColors.greenText else tpColors.blueAccent
                                    ),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        )
        }
    }
}

@Composable
private fun SettingsDiagnosticsHeaderCard(
    totalLogsCount: Int,
    fixCount: Int,
    errorCount: Int,
    selfHealReport: MetaSelfHealReport?,
    isExpanded: Boolean,
    selectedCategory: ProcessLogCategory?,
    statusFilter: SelfHealStatusFilter,
    isId: Boolean,
    onToggleExpand: () -> Unit,
    onSelectCategory: (ProcessLogCategory?) -> Unit,
    onSelectStatusFilter: (SelfHealStatusFilter) -> Unit,
    onRunSelfHealAudit: () -> Unit,
    onRunSelfHealFaultTest: () -> Unit,
    onClearLogs: () -> Unit
) {
    val tpColors = TradePulseTheme.colors
    val isDark = tpColors.isDark
    val haptics = rememberTactileHaptics()
    val trafficProfile by AppWideTrafficAndLagSelfHealer.profileFlow.collectAsStateWithLifecycle()
    val synthesizedAlgo by AutonomousAlgorithmSynthesizerEngine.activeAlgorithmFlow.collectAsStateWithLifecycle()
    val liveCrashState by LiveCrashAndStagedSelfHealEngine.recoveryStateFlow.collectAsStateWithLifecycle()
    val chartCircuit = SelfHealDiagnosisAndCircuitBreakerAlgorithms.getCircuitSnapshot(
        LiveCrashAndStagedSelfHealEngine.MODULE_CANDLESTICK_CHART
    )
    var showTechnicalDetails by rememberSaveable { mutableStateOf(false) }

    val healthPct = selfHealReport?.healthScorePct ?: 100
    val healthAccent = when {
        healthPct >= 90 -> tpColors.greenAccent
        healthPct >= 60 -> AppleAmber
        else -> AppleRed
    }
    val healthTextColor = when {
        healthPct >= 90 -> tpColors.greenText
        healthPct >= 60 -> if (isDark) AppleAmber else Color(0xFFB45309)
        else -> tpColors.redText
    }
    val healthBg = when {
        healthPct >= 90 -> tpColors.greenSoft
        else -> healthAccent.copy(alpha = if (isDark) 0.22f else 0.16f)
    }

    AppleInsetGroupedCard(
        cornerRadius = ConcentricTokens.HeroRadius,
        elevation = 5.dp,
        ambientTint = tpColors.blueAccent,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_hidden_logs_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        colors = if (isDark) {
                            listOf(Color(0xFF122132), Color(0xFF0E1724))
                        } else {
                            listOf(Color(0xFFE6F4FF), Color(0xFFF4FAFF), Color(0xFFFFFFFF))
                        }
                    )
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clickable {
                        haptics.tap()
                        onToggleExpand()
                    }
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .testTag("settings_logs_disclosure_row"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(
                            Brush.linearGradient(
                                colors = if (isDark) listOf(Color(0xFF2DA1FF), Color(0xFF0A84FF))
                                else listOf(Color(0xFF38ACFF), Color(0xFF0A84FF))
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VerifiedUser,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = if (isId) "Kesehatan & Proteksi Aplikasi" else "App Health & Protection",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = tpColors.textPrimary
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (isId) {
                            "Anti-crash aktif • $totalLogsCount catatan • $fixCount perbaikan otomatis"
                        } else {
                            "Crash guard active • $totalLogsCount records • $fixCount auto-repairs"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            color = tpColors.textSecondary
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(healthBg)
                        .border(0.75.dp, healthAccent.copy(alpha = 0.45f), CircleShape)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "$healthPct%",
                        style = TabularMonoTextStyle.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = healthTextColor
                        )
                    )
                }

                Icon(
                    imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (isExpanded) {
                        if (isId) "Tutup kesehatan aplikasi" else "Collapse app health"
                    } else {
                        if (isId) "Buka kesehatan aplikasi" else "Expand app health"
                    },
                    tint = tpColors.blueAccent,
                    modifier = Modifier.size(22.dp)
                )
            }

            AnimatedVisibility(
                visible = isExpanded,
                enter = expandVertically(tween(200)) + fadeIn(tween(160)),
                exit = shrinkVertically(tween(160)) + fadeOut(tween(120))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 14.dp)
                        .testTag("settings_logs_expanded_panel"),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AppleInsetHairlineDivider(startIndent = 0.dp, endIndent = 0.dp)

                    // 1. Plain-language guide & primary actions
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(if (isDark) Color(0xFF152436) else Color(0xFFFFFFFF))
                            .border(
                                width = 0.75.dp,
                                color = tpColors.blueAccent.copy(alpha = if (isDark) 0.28f else 0.22f),
                                shape = RoundedCornerShape(18.dp)
                            )
                            .padding(horizontal = 13.dp, vertical = 11.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isId) "Penjaga Stabilitas Otomatis" else "Automatic Stability Guard",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = tpColors.textPrimary
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(tpColors.greenSoft)
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = if (chartCircuit.state == CircuitBreakerState.CLOSED) {
                                        if (isId) "AKTIF & AMAN" else "ACTIVE & SAFE"
                                    } else {
                                        if (isId) "PEMULIHAN" else "RECOVERING"
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (chartCircuit.state == CircuitBreakerState.CLOSED) tpColors.greenText else AppleAmber
                                    )
                                )
                            }
                        }

                        Text(
                            text = selfHealReport?.let { rep ->
                                if (isId) rep.summaryId else rep.summaryEn
                            } ?: if (isId) {
                                "Memantau kelancaran layar, memperbaiki error data secara otomatis, dan mencegah aplikasi keluar mendadak."
                            } else {
                                "Monitors smoothness, repairs data glitches automatically, and prevents unexpected crashes."
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.5.sp,
                                color = tpColors.textSecondary,
                                lineHeight = 16.sp
                            )
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 42.dp)
                                    .clip(CircleShape)
                                    .background(
                                        Brush.horizontalGradient(
                                            colors = if (isDark) listOf(Color(0xFF2DA1FF), Color(0xFF0A84FF))
                                            else listOf(Color(0xFF38ACFF), Color(0xFF0A84FF))
                                        )
                                    )
                                    .clickable {
                                        haptics.tap()
                                        onRunSelfHealAudit()
                                    }
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                                    .testTag("settings_run_self_heal_btn"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = if (isId) "Cek Kesehatan" else "Health Check",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    ),
                                    maxLines = 1
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .heightIn(min = 42.dp)
                                    .clip(CircleShape)
                                    .background(AppleAmber.copy(alpha = if (isDark) 0.22f else 0.16f))
                                    .border(0.75.dp, AppleAmber.copy(alpha = 0.45f), CircleShape)
                                    .clickable {
                                        haptics.tap()
                                        onRunSelfHealFaultTest()
                                    }
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                                    .testTag("settings_run_fault_test_btn"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = if (isId) "Tes Pemulihan" else "Recovery Test",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = if (isDark) AppleAmber else Color(0xFFB45309)
                                    ),
                                    maxLines = 1
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .heightIn(min = 42.dp)
                                    .clip(CircleShape)
                                    .background(tpColors.subtleSurface)
                                    .clickable {
                                        haptics.tap()
                                        onClearLogs()
                                    }
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                                    .testTag("settings_clear_logs_btn"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = if (isId) "Bersihkan" else "Clear",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        color = tpColors.textSecondary
                                    ),
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    // 2. Compact 2x2 Plain-Language Status Bento Grid
                    val uiHealProfile = TradePulseTheme.uiSelfHeal
                    val featureBlueprint by com.example.domain.AutonomousFeatureSynthesizerEngine
                        .blueprintFlow
                        .collectAsStateWithLifecycle()

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (isDark) Color(0xFF122320) else Color(0xFFEAFBF3))
                                .border(
                                    0.75.dp,
                                    tpColors.greenAccent.copy(alpha = if (isDark) 0.35f else 0.40f),
                                    RoundedCornerShape(16.dp)
                                )
                                .padding(horizontal = 11.dp, vertical = 9.dp)
                                .testTag("settings_crash_self_heal_strip"),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isId) "Anti-Crash" else "Crash Shield",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = tpColors.greenText
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = chartCircuit.state.name,
                                    style = TabularMonoTextStyle.copy(
                                        fontSize = 8.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = tpColors.greenText
                                    )
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = if (isId) "${liveCrashState.totalAutoRecoveries}x pulih otomatis" else "${liveCrashState.totalAutoRecoveries}x auto-healed",
                                style = TabularMonoTextStyle.copy(
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = tpColors.textPrimary
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (isId) "${liveCrashState.learnedRulesCount} pola pengaman aktif" else "${liveCrashState.learnedRulesCount} safety rules active",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 9.5.sp,
                                    color = tpColors.textMuted
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (isDark) Color(0xFF132236) else Color(0xFFEAF4FF))
                                .border(
                                    0.75.dp,
                                    tpColors.blueAccent.copy(alpha = if (isDark) 0.35f else 0.35f),
                                    RoundedCornerShape(16.dp)
                                )
                                .padding(horizontal = 11.dp, vertical = 9.dp)
                                .testTag("settings_autonomous_ui_and_feature_strip"),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isId) "Tata Letak" else "Adaptive UI",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = tpColors.blueOnSoft
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "AUTO",
                                    style = TabularMonoTextStyle.copy(
                                        fontSize = 8.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = tpColors.blueOnSoft
                                    )
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = if (isId) "${uiHealProfile.totalDefectsAutoRepaired} perbaikan UI" else "${uiHealProfile.totalDefectsAutoRepaired} UI repairs",
                                style = TabularMonoTextStyle.copy(
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = tpColors.textPrimary
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (isId) "Mode: ${featureBlueprint.persona.titleId}" else "Mode: ${featureBlueprint.persona.titleEn}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 9.5.sp,
                                    color = tpColors.textMuted
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (isDark) Color(0xFF14212B) else Color(0xFFF3FAFF))
                                .border(
                                    0.75.dp,
                                    (if (trafficProfile.isLagDetected) AppleAmber else tpColors.greenAccent).copy(alpha = 0.35f),
                                    RoundedCornerShape(16.dp)
                                )
                                .padding(horizontal = 11.dp, vertical = 9.dp)
                                .testTag("settings_self_heal_traffic_strip"),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isId) "Kelancaran Layar" else "Smoothness",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = tpColors.textPrimary
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (trafficProfile.isLagDetected) {
                                        if (isId) "OPTIMASI" else "TUNING"
                                    } else {
                                        if (isId) "MULUS" else "SMOOTH"
                                    },
                                    style = TabularMonoTextStyle.copy(
                                        fontSize = 8.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (trafficProfile.isLagDetected) AppleAmber else tpColors.greenText
                                    )
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "${trafficProfile.displayRefreshRateHz}Hz • ${String.format(Locale.US, "%.1f", trafficProfile.ewmaFrameDurationMs)}ms",
                                style = TabularMonoTextStyle.copy(
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = tpColors.textPrimary
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (isId) "Memori ${trafficProfile.jvmHeapUsedPct}% • ${trafficProfile.maxConcurrentStreamFeeds} jalur" else "Memory ${trafficProfile.jvmHeapUsedPct}% • ${trafficProfile.maxConcurrentStreamFeeds} streams",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 9.5.sp,
                                    color = tpColors.textMuted
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (isDark) Color(0xFF162135) else Color(0xFFEAF4FF))
                                .border(
                                    0.75.dp,
                                    tpColors.blueAccent.copy(alpha = if (isDark) 0.35f else 0.35f),
                                    RoundedCornerShape(16.dp)
                                )
                                .padding(horizontal = 11.dp, vertical = 9.dp)
                                .testTag("settings_synthesized_algo_strip"),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isId) "Mesin Sinyal" else "Signal Engine",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = tpColors.blueOnSoft
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "V${synthesizedAlgo.generation + 1}",
                                    style = TabularMonoTextStyle.copy(
                                        fontSize = 8.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = tpColors.blueOnSoft
                                    )
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = if (isId) synthesizedAlgo.displayNameId else synthesizedAlgo.displayNameEn,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = tpColors.textPrimary
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (isId) {
                                    "Akurasi uji ${synthesizedAlgo.walkForwardWinRatePct}% • ${synthesizedAlgo.regime.labelId}"
                                } else {
                                    "Test accuracy ${synthesizedAlgo.walkForwardWinRatePct}% • ${synthesizedAlgo.regime.labelEn}"
                                },
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 9.5.sp,
                                    color = tpColors.textMuted
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // 3. Clickable Fix & Error Counters
                    val checkedModules = (selfHealReport?.checkedModulesCount ?: 6).coerceAtLeast(1)
                    val fixBarProgress = if (fixCount > 0) {
                        (fixCount.toFloat() / maxOf(checkedModules, fixCount).toFloat()).coerceIn(0.18f, 1f)
                    } else 1f
                    val errorBarProgress = if (errorCount > 0) {
                        (errorCount.toFloat() / maxOf(checkedModules, errorCount).toFloat()).coerceIn(0.18f, 1f)
                    } else 0.06f

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val isFixSelected = statusFilter == SelfHealStatusFilter.FIX
                        val fixAccent = if (fixCount > 0) tpColors.blueAccent else tpColors.greenAccent
                        val fixLabelColor = if (fixCount > 0) tpColors.blueOnSoft else tpColors.greenText
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    if (isFixSelected) fixAccent.copy(alpha = if (isDark) 0.25f else 0.16f)
                                    else tpColors.cardBg
                                )
                                .border(
                                    width = if (isFixSelected) 1.dp else 0.65.dp,
                                    color = fixAccent.copy(alpha = if (isFixSelected) 0.7f else 0.28f),
                                    shape = RoundedCornerShape(16.dp)
                                )
                                .clickable {
                                    onSelectStatusFilter(if (isFixSelected) SelfHealStatusFilter.ALL else SelfHealStatusFilter.FIX)
                                }
                                .padding(horizontal = 12.dp, vertical = 9.dp)
                                .testTag("settings_self_heal_fix_bar"),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isId) "Diperbaiki" else "Auto-Fixed",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isFixSelected) fixLabelColor else tpColors.textPrimary
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "$fixCount",
                                    style = TabularMonoTextStyle.copy(
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = fixLabelColor
                                    )
                                )
                            }
                            LinearProgressIndicator(
                                progress = { fixBarProgress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(CircleShape),
                                color = fixAccent,
                                trackColor = fixAccent.copy(alpha = 0.18f)
                            )
                            Text(
                                text = if (fixCount > 0) {
                                    if (isId) "$fixCount koreksi otomatis" else "$fixCount auto-repairs"
                                } else {
                                    if (isId) "Semua komponen sehat" else "All components healthy"
                                },
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 9.5.sp,
                                    color = tpColors.textMuted
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        val isErrorSelected = statusFilter == SelfHealStatusFilter.ERROR
                        val errAccent = if (errorCount > 0) AppleRed else tpColors.greenAccent
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    if (isErrorSelected) AppleRed.copy(alpha = if (isDark) 0.25f else 0.14f)
                                    else tpColors.cardBg
                                )
                                .border(
                                    width = if (isErrorSelected) 1.dp else 0.65.dp,
                                    color = errAccent.copy(alpha = if (isErrorSelected) 0.7f else 0.28f),
                                    shape = RoundedCornerShape(16.dp)
                                )
                                .clickable {
                                    onSelectStatusFilter(if (isErrorSelected) SelfHealStatusFilter.ALL else SelfHealStatusFilter.ERROR)
                                }
                                .padding(horizontal = 12.dp, vertical = 9.dp)
                                .testTag("settings_self_heal_error_bar"),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isId) "Gangguan" else "Issues",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isErrorSelected) tpColors.redText else tpColors.textPrimary
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "$errorCount",
                                    style = TabularMonoTextStyle.copy(
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (errorCount > 0) tpColors.redText else tpColors.greenText
                                    )
                                )
                            }
                            LinearProgressIndicator(
                                progress = { errorBarProgress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(CircleShape),
                                color = errAccent,
                                trackColor = errAccent.copy(alpha = 0.18f)
                            )
                            Text(
                                text = if (errorCount > 0) {
                                    if (isId) "$errorCount gangguan tercatat" else "$errorCount issues logged"
                                } else {
                                    if (isId) "0 gangguan terdeteksi" else "0 issues detected"
                                },
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 9.5.sp,
                                    color = tpColors.textMuted
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Optional tucked-away Technical Details (clean by default)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                haptics.tap()
                                showTechnicalDetails = !showTechnicalDetails
                            }
                            .padding(horizontal = 4.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isId) "Detail Teknis & Parameter Algoritma" else "Technical Details & Algorithm Params",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = tpColors.blueOnSoft
                            )
                        )
                        Icon(
                            imageVector = if (showTechnicalDetails) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = tpColors.blueOnSoft,
                            modifier = Modifier.size(16.dp)
                        )
                    }

                    AnimatedVisibility(visible = showTechnicalDetails) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(tpColors.subtleSurface)
                                .padding(horizontal = 11.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "CUSUM ${String.format(Locale.US, "%.2f", chartCircuit.cusumStatistic)} • S13 ${uiHealProfile.totalTelemetryNodesCollected} nodes • S14 Gen #${featureBlueprint.rebuildGeneration} • Traffic ${trafficProfile.wsCoalesceWindowMs}ms",
                                style = TabularMonoTextStyle.copy(
                                    fontSize = 9.5.sp,
                                    color = tpColors.textSecondary
                                )
                            )
                            Text(
                                text = "${synthesizedAlgo.symbolicFormula} • Brier ${String.format(Locale.US, "%.4f", synthesizedAlgo.walkForwardBrierScore)} (${String.format(Locale.US, "%+.1f%%", synthesizedAlgo.brierSkillImprovementPct)})",
                                style = TabularMonoTextStyle.copy(
                                    fontSize = 9.5.sp,
                                    color = tpColors.textMuted
                                )
                            )
                            selfHealReport?.flowchartTrace?.takeIf { it.isNotBlank() }?.let { trace ->
                                Text(
                                    text = trace,
                                    style = TabularMonoTextStyle.copy(
                                        fontSize = 9.5.sp,
                                        color = tpColors.textMuted
                                    ),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    // 4. Category filter chips
                    val categories = remember {
                        listOf<ProcessLogCategory?>(
                            null,
                            ProcessLogCategory.SELF_HEAL,
                            ProcessLogCategory.ML_LEARNING,
                            ProcessLogCategory.PIPELINE,
                            ProcessLogCategory.MARKET_DATA,
                            ProcessLogCategory.TECHNICAL,
                            ProcessLogCategory.CLOUD_CACHE
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .systemGestureExclusion()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val isFixChip = statusFilter == SelfHealStatusFilter.FIX
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (isFixChip) tpColors.blueAccent else tpColors.blueSoft)
                                .clickable {
                                    onSelectStatusFilter(if (isFixChip) SelfHealStatusFilter.ALL else SelfHealStatusFilter.FIX)
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                .testTag("settings_filter_fix_chip")
                        ) {
                            Text(
                                text = "Fix ($fixCount)",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.5.sp,
                                    fontWeight = if (isFixChip) FontWeight.Bold else FontWeight.SemiBold,
                                    color = if (isFixChip) Color.White else tpColors.blueOnSoft
                                ),
                                maxLines = 1
                            )
                        }

                        val isErrChip = statusFilter == SelfHealStatusFilter.ERROR
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (isErrChip) AppleRed else tpColors.subtleSurface)
                                .clickable {
                                    onSelectStatusFilter(if (isErrChip) SelfHealStatusFilter.ALL else SelfHealStatusFilter.ERROR)
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                .testTag("settings_filter_error_chip")
                        ) {
                            Text(
                                text = "Error ($errorCount)",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.5.sp,
                                    fontWeight = if (isErrChip) FontWeight.Bold else FontWeight.SemiBold,
                                    color = if (isErrChip) Color.White else if (errorCount > 0) tpColors.redText else tpColors.textSecondary
                                ),
                                maxLines = 1
                            )
                        }

                        categories.forEach { cat ->
                            val active = selectedCategory == cat && (cat != null || statusFilter == SelfHealStatusFilter.ALL)
                            val label = when {
                                cat == null && isId -> "Semua"
                                cat == null -> "All"
                                isId -> cat.labelId
                                else -> cat.labelEn
                            }
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (active) tpColors.blueAccent else tpColors.subtleSurface)
                                    .clickable {
                                        onSelectCategory(cat)
                                        if (cat == null) {
                                            onSelectStatusFilter(SelfHealStatusFilter.ALL)
                                        }
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.5.sp,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                        color = if (active) Color.White else tpColors.textSecondary
                                    ),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SelfHealOutcomeRow(
    outcome: AlgorithmCheckOutcome,
    isErrorMode: Boolean
) {
    val tpColors = TradePulseTheme.colors
    val isDark = tpColors.isDark
    val bgBrush = if (isErrorMode) {
        Brush.horizontalGradient(
            colors = if (isDark) listOf(AppleRed.copy(alpha = 0.20f), Color(0xFF1A1215))
            else listOf(Color(0xFFFFDCDC), Color(0xFFFFF3F3))
        )
    } else {
        Brush.horizontalGradient(
            colors = if (isDark) listOf(tpColors.blueSoft.copy(alpha = 0.65f), Color(0xFF131B26))
            else listOf(Color(0xFFD5E7FF), Color(0xFFF0F6FF))
        )
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(bgBrush)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = outcome.displayName,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = tpColors.textPrimary
                )
            )
            Text(
                text = when {
                    !isErrorMode -> "FIXED"
                    outcome.repaired -> "ERR -> FIXED"
                    else -> "ERROR"
                },
                style = TabularMonoTextStyle.copy(
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isErrorMode) AppleRed else tpColors.blueAccent
                )
            )
        }
        Text(
            text = outcome.metricNote,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                color = tpColors.textSecondary
            )
        )
        outcome.repairNote?.takeIf { it.isNotBlank() }?.let { note ->
            Text(
                text = "-> $note",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = tpColors.blueAccent
                )
            )
        }
    }
}

@Composable
private fun VirtualizedLogEntryCard(
    entry: AppProcessLogEntry,
    showDividerBelow: Boolean
) {
    val tpColors = TradePulseTheme.colors
    val isDark = tpColors.isDark
    val clockStr = remember(entry.id, entry.timestampMillis) {
        formatLogClock(entry.timestampMillis)
    }
    val sevColor = when (entry.severity) {
        ProcessLogSeverity.INFO -> tpColors.greenAccent
        ProcessLogSeverity.HEALED -> tpColors.blueAccent
        ProcessLogSeverity.WARN -> AppleAmber
        ProcessLogSeverity.ERROR -> AppleRed
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(
                Brush.linearGradient(
                    colors = if (isDark) {
                        listOf(sevColor.copy(alpha = 0.08f), tpColors.cardBg)
                    } else {
                        listOf(sevColor.copy(alpha = 0.12f), tpColors.cardBg)
                    }
                )
            )
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = clockStr,
                style = TabularMonoTextStyle.copy(
                    fontSize = 10.sp,
                    color = tpColors.textMuted
                )
            )
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(sevColor.copy(alpha = if (isDark) 0.20f else 0.18f))
                    .padding(horizontal = 7.dp, vertical = 1.5.dp)
            ) {
                Text(
                    text = entry.severity.badge,
                    style = TabularMonoTextStyle.copy(
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = sevColor
                    )
                )
            }
            Text(
                text = entry.algorithmName,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = tpColors.textPrimary
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            entry.durationMs?.let { dur ->
                Text(
                    text = "${dur}ms",
                    style = TabularMonoTextStyle.copy(
                        fontSize = 9.5.sp,
                        color = tpColors.textMuted
                    )
                )
            }
        }
        Text(
            text = entry.stageFlow,
            style = TabularMonoTextStyle.copy(
                fontSize = 9.5.sp,
                color = tpColors.blueAccent
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = entry.message,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.5.sp,
                color = tpColors.textSecondary,
                lineHeight = 14.sp
            )
        )
        entry.actionTaken?.takeIf { it.isNotBlank() }?.let { act ->
            Text(
                text = "-> $act",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    color = sevColor
                )
            )
        }
        if (showDividerBelow) {
            Spacer(Modifier.height(2.dp))
        }
    }
}

@Composable
private fun TelemetryMiniChip(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val tpColors = TradePulseTheme.colors
    val isDark = tpColors.isDark
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(
                Brush.horizontalGradient(
                    colors = if (isDark) {
                        listOf(accent.copy(alpha = 0.18f), tpColors.subtleSurface)
                    } else {
                        listOf(accent.copy(alpha = 0.16f), Color(0xFFF3F6FC))
                    }
                )
            )
            .padding(horizontal = 11.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.5.sp,
                color = tpColors.textMuted
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = value,
            style = TabularMonoTextStyle.copy(
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                color = accent
            ),
            maxLines = 1
        )
    }
}

@Composable
private fun SettingsTelemetryRow(
    icon: ImageVector,
    iconTint: Color,
    iconBg: Color,
    title: String,
    headlineValue: String,
    detailLine1: String,
    detailLine2: String,
    trailingAction: (@Composable () -> Unit)? = null,
    extraContent: (@Composable () -> Unit)? = null
) {
    val tpColors = TradePulseTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(iconBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(18.dp)
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        color = tpColors.textPrimary
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (trailingAction != null) {
                    Spacer(Modifier.width(8.dp))
                    trailingAction.invoke()
                }
            }
            Text(
                text = headlineValue,
                style = TabularMonoTextStyle.copy(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = tpColors.textPrimary
                )
            )
            if (detailLine1.isNotBlank()) {
                Text(
                    text = detailLine1,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        color = tpColors.textSecondary
                    )
                )
            }
            extraContent?.invoke()
            if (detailLine2.isNotBlank()) {
                Text(
                    text = detailLine2,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.5.sp,
                        color = tpColors.textMuted
                    )
                )
            }
        }
    }
}

@Composable
private fun PreferenceThemeRow(
    title: String,
    selectedMode: AppThemeMode,
    isId: Boolean,
    onSelectMode: (AppThemeMode) -> Unit
) {
    val haptics = rememberTactileHaptics()
    val tpColors = TradePulseTheme.colors
    val options = remember(isId) {
        listOf(
            AppThemeMode.SYSTEM to (if (isId) "Sistem" else "System"),
            AppThemeMode.LIGHT to (if (isId) "Terang" else "Light"),
            AppThemeMode.DARK to "Dark"
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.SemiBold,
                color = tpColors.textMuted
            )
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("theme_mode_selector")
                .clip(CircleShape)
                .background(tpColors.subtleSurface)
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            options.forEach { (mode, label) ->
                val isSelected = selectedMode == mode
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .testTag("theme_mode_${mode.name.lowercase()}")
                        .clip(CircleShape)
                        .background(
                            if (isSelected) {
                                if (tpColors.isDark) tpColors.pillBg else Color.White
                            } else Color.Transparent
                        )
                        .clickable {
                            if (!isSelected) {
                                haptics.selectionTick()
                                onSelectMode(mode)
                            }
                        }
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) tpColors.blueAccent else tpColors.textMuted
                        ),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun PreferenceSegmentedRow(
    title: String,
    leftLabel: String,
    rightLabel: String,
    isLeftSelected: Boolean,
    testTag: String,
    onToggle: () -> Unit
) {
    val haptics = rememberTactileHaptics()
    val tpColors = TradePulseTheme.colors
    val selectedBg = if (tpColors.isDark) tpColors.pillBg else Color.White

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.SemiBold,
                color = tpColors.textMuted
            )
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .testTag(testTag)
                .clip(CircleShape)
                .background(tpColors.subtleSurface)
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(CircleShape)
                    .background(if (isLeftSelected) selectedBg else Color.Transparent)
                    .clickable {
                        if (!isLeftSelected) {
                            haptics.selectionTick()
                            onToggle()
                        }
                    }
                    .padding(vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = leftLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = if (isLeftSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isLeftSelected) tpColors.blueAccent else tpColors.textMuted
                    ),
                    maxLines = 1
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(CircleShape)
                    .background(if (!isLeftSelected) selectedBg else Color.Transparent)
                    .clickable {
                        if (isLeftSelected) {
                            haptics.selectionTick()
                            onToggle()
                        }
                    }
                    .padding(vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = rightLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = if (!isLeftSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (!isLeftSelected) tpColors.blueAccent else tpColors.textMuted
                    ),
                    maxLines = 1
                )
            }
        }
    }
}

private fun formatLogClock(epochMs: Long): String {
    if (epochMs <= 0L) return "--:--:--"
    return logClockFormatLocal.get()?.format(Date(epochMs)) ?: "--:--:--"
}

private fun formatByteSize(bytes: Long): String {
    if (bytes <= 0L) return "0 KB"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
    val mb = kb / 1024.0
    return String.format(Locale.US, "%.2f MB", mb)
}

private fun formatSettingsTimestamp(epochMs: Long, isId: Boolean): String {
    val fmt = if (isId) settingsDateIdLocal.get() else settingsDateEnLocal.get()
    return fmt?.format(Date(epochMs)) ?: "--"
}
