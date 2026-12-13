package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CurrencyExchange
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.CloudBackupStatusSnapshot
import com.example.data.local.AppSystemTelemetrySnapshot
import com.example.data.local.LiveLearningSessionState
import com.example.domain.AppProcessLogEntry
import com.example.domain.GemmaBackgroundRole
import com.example.domain.GemmaBackgroundState
import com.example.domain.MetaSelfHealReport
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.AppleGreen
import com.example.ui.theme.LiquidGlassMode
import com.example.ui.theme.TabularMonoTextStyle
import com.example.ui.theme.TradePulseTheme
import com.example.util.AppLanguage
import com.example.util.DisplayCurrency
import com.example.util.rememberTactileHaptics
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Trade Pulse brand emblem retaining exact signature geometry across both Light (Classic Apple Blue)
 * and Dark Obsidian (Pluang / GoPay / Jago / TradingView Dark Icon) variants, matching the home
 * screen adaptive launcher icon 1:1.
 */
@Composable
fun TradePulseSquircleLogo(
    size: Dp = 44.dp,
    modifier: Modifier = Modifier
) {
    val tpColors = TradePulseTheme.colors
    val useDarkIcon = tpColors.isDark
    val corner = size * 0.28f

    Canvas(
        modifier = modifier
            .size(size)
            .shadow(
                elevation = if (tpColors.isDark) 4.dp else 3.dp,
                shape = RoundedCornerShape(corner),
                ambientColor = Color.Black.copy(alpha = if (tpColors.isDark) 0.45f else 0.18f)
            )
            .clip(RoundedCornerShape(corner))
    ) {
        val w = this.size.width
        val h = this.size.height
        val r = w * 0.28f

        // 1. Squircle Base (Classic Rich Apple Blue vs Pure Dark Obsidian)
        if (useDarkIcon) {
            drawRoundRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF222226),
                        Color(0xFF161618),
                        Color(0xFF0A0A0C)
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(w, h)
                ),
                cornerRadius = CornerRadius(r, r)
            )
            drawRoundRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF0A84FF).copy(alpha = 0.24f),
                        Color.Transparent
                    ),
                    center = Offset(w * 0.72f, h * 0.28f),
                    radius = w * 0.72f
                ),
                cornerRadius = CornerRadius(r, r)
            )
        } else {
            drawRoundRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF0A84FF),
                        Color(0xFF007AFF),
                        Color(0xFF0051C3)
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(w, h)
                ),
                cornerRadius = CornerRadius(r, r)
            )
        }

        // 2. Top-left Apple Liquid Glass specular sheen highlight
        drawRoundRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = if (useDarkIcon) 0.09f else 0.24f),
                    Color.Transparent
                ),
                startY = 0f,
                endY = h * 0.50f
            ),
            size = Size(w, h * 0.50f),
            cornerRadius = CornerRadius(r, r)
        )

        // 3. Classic Trade Pulse 3 ascending market bar pillars (strictly centered in safe zone)
        val barW = w * 0.095f
        val bar1Left = w * 0.264f
        val bar2Left = w * 0.455f
        val bar3Left = w * 0.646f
        val barBottom = h * 0.740f

        val bar1Top = h * 0.528f
        val bar2Top = h * 0.403f
        val bar3Top = h * 0.278f

        val pillar1Color = if (useDarkIcon) Color(0xFF0058CC).copy(alpha = 0.36f) else Color(0xFFBAE6FD).copy(alpha = 0.30f)
        val pillar2Color = if (useDarkIcon) Color(0xFF0A84FF).copy(alpha = 0.52f) else Color(0xFFBAE6FD).copy(alpha = 0.42f)
        val pillar3Color = if (useDarkIcon) Color(0xFF64B5FF).copy(alpha = 0.68f) else Color(0xFFE0F2FE).copy(alpha = 0.56f)

        drawRoundRect(
            color = pillar1Color,
            topLeft = Offset(bar1Left, bar1Top),
            size = Size(barW, barBottom - bar1Top),
            cornerRadius = CornerRadius(barW * 0.42f, barW * 0.42f)
        )
        drawRoundRect(
            color = pillar2Color,
            topLeft = Offset(bar2Left, bar2Top),
            size = Size(barW, barBottom - bar2Top),
            cornerRadius = CornerRadius(barW * 0.42f, barW * 0.42f)
        )
        drawRoundRect(
            color = pillar3Color,
            topLeft = Offset(bar3Left, bar3Top),
            size = Size(barW, barBottom - bar3Top),
            cornerRadius = CornerRadius(barW * 0.42f, barW * 0.42f)
        )

        // 4. Classic signature Trade Pulse heartbeat / market trend wave (matching launcher safe zone)
        val p1 = Offset(w * 0.229f, h * 0.618f)
        val p2 = Offset(w * 0.410f, h * 0.417f)
        val p3 = Offset(w * 0.535f, h * 0.535f)
        val p4 = Offset(w * 0.757f, h * 0.278f)

        val pulsePath = Path().apply {
            moveTo(p1.x, p1.y)
            lineTo(p2.x, p2.y)
            lineTo(p3.x, p3.y)
            lineTo(p4.x, p4.y)
        }

        // Soft outer halo along the pulse wave
        drawPath(
            path = pulsePath,
            color = if (useDarkIcon) Color(0xFF0A84FF).copy(alpha = 0.38f) else Color(0xFF7DD3FC).copy(alpha = 0.38f),
            style = Stroke(
                width = w * if (useDarkIcon) 0.112f else 0.098f,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )

        // Core pulse trend wave (Classic Apple System Blue on Dark, crisp white on Light)
        if (useDarkIcon) {
            drawPath(
                path = pulsePath,
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF0058CC),
                        Color(0xFF0A84FF),
                        Color(0xFF64B5FF)
                    ),
                    start = p1,
                    end = p4
                ),
                style = Stroke(
                    width = w * 0.064f,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )
        } else {
            drawPath(
                path = pulsePath,
                color = Color.White,
                style = Stroke(
                    width = w * 0.060f,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )
        }

        // Luminous apex dot at the top-right peak (strictly inside safe margin)
        drawCircle(
            color = if (useDarkIcon) Color(0xFF38BDF8).copy(alpha = 0.44f) else Color(0xFF7DD3FC).copy(alpha = 0.44f),
            radius = w * if (useDarkIcon) 0.070f else 0.064f,
            center = p4
        )
        drawCircle(
            color = if (useDarkIcon) Color(0xFFE0F7FF) else Color.White,
            radius = w * 0.043f,
            center = p4
        )

        // 5. Precision Apple Liquid Glass rim border
        drawRoundRect(
            brush = Brush.linearGradient(
                colors = if (useDarkIcon) {
                    listOf(
                        Color.White.copy(alpha = 0.18f),
                        Color(0xFF38BDF8).copy(alpha = 0.16f),
                        Color.White.copy(alpha = 0.07f)
                    )
                } else {
                    listOf(
                        Color.White.copy(alpha = 0.50f),
                        Color(0xFF7DD3FC).copy(alpha = 0.24f),
                        Color.White.copy(alpha = 0.14f)
                    )
                },
                start = Offset(0f, 0f),
                end = Offset(w, h)
            ),
            topLeft = Offset(0.7f, 0.7f),
            size = Size(w - 1.4f, h - 1.4f),
            cornerRadius = CornerRadius(r, r),
            style = Stroke(width = 1.1.dp.toPx())
        )
    }
}

/**
 * WWDC25 Session 356 Floating Liquid Glass Top Header:
 * Translucent Liquid Glass action capsules floating over a borderless transparent canvas.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiquidGlassHeader(
    isLiveEnabled: Boolean,
    isRefreshing: Boolean,
    isSearchActive: Boolean,
    language: AppLanguage,
    currency: DisplayCurrency,
    themeMode: AppThemeMode,
    onToggleSearch: () -> Unit,
    onToggleLive: () -> Unit,
    onToggleLanguage: () -> Unit,
    onToggleCurrency: () -> Unit,
    onSelectThemeMode: (AppThemeMode) -> Unit,
    modifier: Modifier = Modifier,
    countdownSecondsFlow: StateFlow<Int> = remember { MutableStateFlow(15) },
    systemTelemetryFlow: StateFlow<AppSystemTelemetrySnapshot> = remember { MutableStateFlow(AppSystemTelemetrySnapshot()) },
    liveLearningStateFlow: StateFlow<LiveLearningSessionState> = remember { MutableStateFlow(LiveLearningSessionState()) },
    cloudBackupStatusFlow: StateFlow<CloudBackupStatusSnapshot> = remember { MutableStateFlow(CloudBackupStatusSnapshot()) },
    processLogsFlow: StateFlow<List<AppProcessLogEntry>> = remember { MutableStateFlow(emptyList()) },
    selfHealReportFlow: StateFlow<MetaSelfHealReport?> = remember { MutableStateFlow(null) },
    isSettingsOpen: Boolean? = null,
    onSettingsOpenChange: ((Boolean) -> Unit)? = null,
    onOpenSettings: () -> Unit = {},
    onStartGoogleSignIn: ((android.content.Context) -> Unit)? = null,
    onGoogleSignInSuccess: () -> Unit = {},
    onGoogleSignInError: (String) -> Unit = {},
    onBackupToCloud: () -> Unit = {},
    onRestoreFromCloud: () -> Unit = {},
    onSignOutCloud: () -> Unit = {},
    onClearTempCache: () -> Unit = {},
    onRunLearningNow: () -> Unit = {},
    onRunSelfHealAudit: () -> Unit = {},
    onRunSelfHealFaultTest: () -> Unit = {},
    onClearExecutionLogs: () -> Unit = {},
    onSynthesizeAlgo: () -> Unit = {
        com.example.domain.AutonomousAlgorithmSynthesizerEngine.synthesizeNextGenerationNow(language)
    },
    gemmaBackgroundStateFlow: StateFlow<GemmaBackgroundState> = remember { MutableStateFlow(GemmaBackgroundState()) },
    onToggleGemmaBackgroundEnabled: (Boolean) -> Unit = {},
    onToggleGemmaBackgroundRole: (GemmaBackgroundRole, Boolean) -> Unit = { _, _ -> },
    onRunGemmaBackgroundNow: () -> Unit = {},
    liquidGlassMode: LiquidGlassMode = TradePulseTheme.liquidGlassMode,
    liquidGlassRefraction: Boolean = TradePulseTheme.liquidGlassRefraction,
    reduceTransparency: Boolean = TradePulseTheme.reduceTransparency,
    onSelectLiquidGlassMode: (LiquidGlassMode) -> Unit = {},
    onToggleLiquidGlassRefraction: (Boolean) -> Unit = {},
    onToggleReduceTransparency: (Boolean) -> Unit = {}
) {
    val isId = language == AppLanguage.ID
    val haptics = rememberTactileHaptics()
    val tpColors = TradePulseTheme.colors
    val adaptive = TradePulseTheme.adaptive
    var internalShowPreferences by rememberSaveable { mutableStateOf(false) }
    val showPreferencesSheet = isSettingsOpen ?: internalShowPreferences
    val setShowPreferencesSheet: (Boolean) -> Unit = { open ->
        internalShowPreferences = open
        onSettingsOpenChange?.invoke(open)
    }
    val headerCompact = adaptive.shouldStackHeaderRows

    BoxWithConstraints(
        modifier = modifier.fillMaxWidth()
    ) {
        val isLandscape = maxWidth > maxHeight || maxWidth >= 520.dp || adaptive.isWideLandscape || adaptive.screenWidthDp >= 600f
        val pillHeight = if (isLandscape) 46.dp else 48.dp
        val iconSize = if (isLandscape) 19.dp else 21.dp
        val titleSizeSp = adaptive.constrainedBadgeSp(
            when {
                isLandscape -> 16.5f
                headerCompact -> 15.0f
                else -> 16.5f
            }
        ).sp
        val titleLineHeightSp = (titleSizeSp.value * 1.24f).sp

        val controlCluster: @Composable () -> Unit = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (isLandscape || headerCompact) 5.dp else 6.dp)
            ) {
                // Paired Search + Live Toggle Liquid Glass Pill
                LiquidGlassChromeSurface(
                    shape = CircleShape,
                    cornerRadius = 50.dp,
                    elevation = 8.dp
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 2.dp, vertical = 2.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 46.dp, height = pillHeight - 4.dp)
                                .clip(CircleShape)
                                .background(if (isSearchActive) tpColors.blueSoft else Color.Transparent)
                                .clickable {
                                    haptics.tap()
                                    onToggleSearch()
                                }
                                .testTag("header_search_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isSearchActive) Icons.Rounded.Close else Icons.Rounded.Search,
                                contentDescription = if (isId) "Cari aset" else "Search assets",
                                tint = if (isSearchActive) tpColors.blueAccent else tpColors.textPrimary,
                                modifier = Modifier.size(iconSize)
                            )
                        }

                        Box(
                            modifier = Modifier
                                .width(0.6.dp)
                                .height(18.dp)
                                .background(tpColors.hairline)
                        )

                        val boltActiveBg = if (tpColors.isDark) {
                            Color(0xFF248A3D).copy(alpha = 0.24f)
                        } else {
                            tpColors.greenSoft.copy(alpha = 0.88f)
                        }
                        val boltActiveTint = if (tpColors.isDark) {
                            Color(0xFF5CD685)
                        } else {
                            tpColors.greenText
                        }
                        val boltDotColor = if (isRefreshing) {
                            tpColors.blueAccent
                        } else if (tpColors.isDark) {
                            Color(0xFF5CD685)
                        } else {
                            AppleGreen
                        }

                        Box(
                            modifier = Modifier
                                .size(width = 46.dp, height = pillHeight - 4.dp)
                                .clip(CircleShape)
                                .background(if (isLiveEnabled) boltActiveBg else Color.Transparent)
                                .clickable {
                                    haptics.toggle(!isLiveEnabled)
                                    onToggleLive()
                                }
                                .testTag("live_toggle_pill"),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Bolt,
                                    contentDescription = if (isLiveEnabled) "Live aktif" else "Live dijeda",
                                    tint = if (isLiveEnabled) boltActiveTint else tpColors.textMuted,
                                    modifier = Modifier.size(iconSize + 1.dp)
                                )
                                if (isLiveEnabled) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(boltDotColor)
                                    )
                                }
                            }
                        }
                    }
                }

                // Currency Capsule
                LiquidGlassChromeSurface(
                    shape = CircleShape,
                    cornerRadius = 50.dp,
                    elevation = 8.dp,
                    onClick = {
                        haptics.selectionTick()
                        onToggleCurrency()
                    },
                    modifier = Modifier.testTag("currency_toggle_pill")
                ) {
                    if (isLandscape) {
                        Row(
                            modifier = Modifier
                                .height(pillHeight)
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CurrencyExchange,
                                contentDescription = currency.code,
                                tint = tpColors.blueAccent,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = currency.code,
                                style = TabularMonoTextStyle.copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = tpColors.textPrimary
                                )
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier.size(pillHeight),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    imageVector = Icons.Outlined.CurrencyExchange,
                                    contentDescription = currency.code,
                                    tint = tpColors.textPrimary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = currency.code,
                                    style = TabularMonoTextStyle.copy(
                                        fontSize = 8.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = tpColors.blueAccent
                                    )
                                )
                            }
                        }
                    }
                }

                // Preferences Trigger Capsule with Custom Apple Gear Cogwheel
                LiquidGlassChromeSurface(
                    shape = CircleShape,
                    cornerRadius = 50.dp,
                    elevation = 8.dp,
                    onClick = {
                        haptics.tap()
                        setShowPreferencesSheet(true)
                    },
                    modifier = Modifier
                        .size(pillHeight)
                        .testTag("header_preferences_button")
                ) {
                    Box(
                        modifier = Modifier.size(pillHeight),
                        contentAlignment = Alignment.Center
                    ) {
                        AppleSettingsGearIcon(
                            tint = tpColors.textPrimary,
                            contentDescription = if (isId) "Pengaturan Tampilan" else "Display Preferences",
                            size = iconSize + 1.dp
                        )
                    }
                }
            }
        }

        // Classic borderless transparent header across ALL devices (Phone & Tablet)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(
                    start = adaptive.horizontalPaddingDp.dp,
                    end = (adaptive.horizontalPaddingDp - 2f).coerceAtLeast(10f).dp,
                    top = 9.dp,
                    bottom = 10.dp
                )
                .testTag("liquid_glass_header_bar"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = pillHeight)
            ) {
                TradePulseSquircleLogo(size = pillHeight)
                Spacer(Modifier.width(if (headerCompact) 9.dp else 11.dp))
                Column(
                    modifier = Modifier
                        .heightIn(min = pillHeight)
                        .padding(vertical = 1.dp),
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "Trade",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.ExtraBold,
                            color = tpColors.textPrimary,
                            fontSize = titleSizeSp,
                            lineHeight = titleLineHeightSp,
                            letterSpacing = (-0.4).sp
                        ),
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = "Pulse",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.ExtraBold,
                            color = tpColors.blueAccent,
                            fontSize = titleSizeSp,
                            lineHeight = titleLineHeightSp,
                            letterSpacing = (-0.4).sp
                        ),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            Spacer(Modifier.width(6.dp))
            controlCluster()
        }
    }

    if (showPreferencesSheet) {
        SettingsAndDiagnosticsDialog(
            isLiveEnabled = isLiveEnabled,
            language = language,
            currency = currency,
            themeMode = themeMode,
            countdownSecondsFlow = countdownSecondsFlow,
            systemTelemetryFlow = systemTelemetryFlow,
            liveLearningStateFlow = liveLearningStateFlow,
            cloudBackupStatusFlow = cloudBackupStatusFlow,
            processLogsFlow = processLogsFlow,
            selfHealReportFlow = selfHealReportFlow,
            onOpenSettings = onOpenSettings,
            onDismiss = { setShowPreferencesSheet(false) },
            onToggleLive = onToggleLive,
            onToggleLanguage = onToggleLanguage,
            onToggleCurrency = onToggleCurrency,
            onSelectThemeMode = onSelectThemeMode,
            onStartGoogleSignIn = onStartGoogleSignIn,
            onGoogleSignInSuccess = onGoogleSignInSuccess,
            onGoogleSignInError = onGoogleSignInError,
            onBackupToCloud = onBackupToCloud,
            onRestoreFromCloud = onRestoreFromCloud,
            onSignOutCloud = onSignOutCloud,
            onClearTempCache = onClearTempCache,
            onRunLearningNow = onRunLearningNow,
            onRunSelfHealAudit = onRunSelfHealAudit,
            onRunSelfHealFaultTest = onRunSelfHealFaultTest,
            onClearExecutionLogs = onClearExecutionLogs,
            onSynthesizeAlgo = onSynthesizeAlgo,
            gemmaBackgroundStateFlow = gemmaBackgroundStateFlow,
            onToggleGemmaBackgroundEnabled = onToggleGemmaBackgroundEnabled,
            onToggleGemmaBackgroundRole = onToggleGemmaBackgroundRole,
            onRunGemmaBackgroundNow = onRunGemmaBackgroundNow,
            liquidGlassMode = liquidGlassMode,
            liquidGlassRefraction = liquidGlassRefraction,
            reduceTransparency = reduceTransparency,
            onSelectLiquidGlassMode = onSelectLiquidGlassMode,
            onToggleLiquidGlassRefraction = onToggleLiquidGlassRefraction,
            onToggleReduceTransparency = onToggleReduceTransparency
        )
    }
}
