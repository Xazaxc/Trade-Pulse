package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.AppCheckConnectionStatus
import com.example.data.FirebaseAiDiagnostics
import com.example.data.GeminiAiService
import com.example.domain.GemmaBackgroundRole
import com.example.domain.GemmaBackgroundState
import com.example.ui.theme.AppleAmber
import com.example.ui.theme.AppleGreen
import com.example.ui.theme.AppleRed
import com.example.ui.theme.ConcentricTokens
import com.example.ui.theme.TabularMonoTextStyle
import com.example.ui.theme.TradePulseTheme
import com.example.util.rememberTactileHaptics
import kotlinx.coroutines.flow.StateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val gemmaSyncTimeFormat = ThreadLocal.withInitial {
    SimpleDateFormat("HH:mm", Locale.US)
}

private data class CatalystHighlightItem(
    val title: String,
    val sourceMeta: String,
    val dotColor: Color
)

@Composable
fun SettingsGemmaBackgroundSection(
    gemmaStateFlow: StateFlow<GemmaBackgroundState>,
    isId: Boolean,
    onToggleEnabled: (Boolean) -> Unit,
    onToggleRole: (GemmaBackgroundRole, Boolean) -> Unit,
    onRunNow: () -> Unit
) {
    val tpColors = TradePulseTheme.colors
    val state by gemmaStateFlow.collectAsStateWithLifecycle()

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = if (isId) {
                "MACRO & CATALYST ANALYSIS • HYBRID AI"
            } else {
                "MACRO & CATALYST ANALYSIS • HYBRID AI"
            },
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.6.sp,
                color = tpColors.textMuted
            ),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 8.dp)
        )

        SettingsGemmaBackgroundCard(
            state = state,
            isId = isId,
            onToggleEnabled = onToggleEnabled,
            onToggleRole = onToggleRole,
            onRunNow = onRunNow
        )
    }
}

@Composable
private fun SettingsGemmaBackgroundCard(
    state: GemmaBackgroundState,
    isId: Boolean,
    onToggleEnabled: (Boolean) -> Unit,
    onToggleRole: (GemmaBackgroundRole, Boolean) -> Unit,
    onRunNow: () -> Unit
) {
    val tpColors = TradePulseTheme.colors
    val isDark = tpColors.isDark
    val haptics = rememberTactileHaptics()
    var activeTabIndex by rememberSaveable { mutableIntStateOf(0) }
    var isExplainerExpanded by rememberSaveable { mutableStateOf(false) }

    val neutralCardSurface = if (isDark) Color(0xFF1C1C1E) else Color(0xFFFFFFFF)
    val nestedWellBg = if (isDark) Color(0xFF2C2C2E) else Color(0xFFF5F5F7)
    val digestInk = if (isDark) Color(0xFFF5F5F7) else Color(0xFF1D1D1F)

    val avgBias = remember(state.symbolBiasPct) {
        if (state.symbolBiasPct.isEmpty()) 0.0 else state.symbolBiasPct.values.average()
    }
    val isRiskOff = state.macroRiskScorePct >= 65 || avgBias <= -4.0
    val isBullishCatalyst = !isRiskOff && (state.macroRiskScorePct <= 48 || avgBias >= 3.0)

    val (statusPillText, statusPillColor) = when {
        !state.enabled -> (if (isId) "• Nonaktif" else "• Paused") to tpColors.textMuted
        isRiskOff -> "• Risk-Off" to (if (isDark) Color(0xFFFF453A) else AppleRed)
        isBullishCatalyst -> "• Bullish Catalyst" to (if (isDark) Color(0xFF30D158) else AppleGreen)
        else -> "• Neutral" to tpColors.textSecondary
    }
    val statusPillBg = statusPillColor.copy(alpha = if (isDark) 0.16f else 0.13f)

    val syncTimeText = remember(state.lastUpdatedEpochMs, isId) {
        if (state.lastUpdatedEpochMs > 0L) {
            val formatted = gemmaSyncTimeFormat.get()?.format(Date(state.lastUpdatedEpochMs)) ?: "--:--"
            if (isId) "Sinkron $formatted" else "Synced $formatted"
        } else {
            if (isId) "Siap Sinkron" else "Ready to Sync"
        }
    }

    val headlineDigest = remember(state.lastMacroDigestId, state.lastMacroDigestEn, isId) {
        val raw = if (isId) state.lastMacroDigestId else state.lastMacroDigestEn
        raw.trim().ifBlank {
            if (isId) {
                "Pemantauan makro & katalis berita aktif di latar untuk menjaga kalibrasi risiko portofolio."
            } else {
                "Background macro & news catalyst screening is ready to calibrate portfolio risk guardrails."
            }
        }
    }

    val macroStressAccent = when {
        state.macroRiskScorePct >= 70 -> if (isDark) Color(0xFFFF453A) else AppleRed
        state.macroRiskScorePct >= 55 -> AppleAmber
        else -> if (isDark) Color(0xFF30D158) else AppleGreen
    }
    val sentimentLabel = when {
        avgBias >= 3.0 -> if (isId) "Positif" else "Bullish"
        avgBias <= -3.0 -> if (isId) "Waspada" else "Bearish"
        else -> if (isId) "Netral" else "Neutral"
    }
    val sentimentAccent = when {
        avgBias >= 3.0 -> if (isDark) Color(0xFF30D158) else AppleGreen
        avgBias <= -3.0 -> if (isDark) Color(0xFFFF453A) else AppleRed
        else -> tpColors.blueAccent
    }
    val impactValue = if (state.algorithmsBoostedCount > 0) {
        "+${state.algorithmsBoostedCount}"
    } else {
        "${state.cyclesCompleted}x"
    }

    val catalystItems = remember(state.symbolBiasPct, state.lastRunSource, state.macroRiskScorePct, isId, isDark) {
        val greenDot = if (isDark) Color(0xFF30D158) else AppleGreen
        val redDot = if (isDark) Color(0xFFFF453A) else AppleRed
        val blueDot = if (isDark) Color(0xFF0A84FF) else Color(0xFF007AFF)
        val fromSymbols = state.symbolBiasPct.entries
            .sortedByDescending { kotlin.math.abs(it.value) }
            .take(3)
            .map { (sym, bias) ->
                val direction = when {
                    bias >= 3 -> if (isId) "Momentum katalis positif" else "Positive catalyst momentum"
                    bias <= -3 -> if (isId) "Tekanan risiko meningkat" else "Elevated downside pressure"
                    else -> if (isId) "Konsolidasi netral" else "Neutral consolidation"
                }
                val dot = when {
                    bias >= 3 -> greenDot
                    bias <= -3 -> redDot
                    else -> blueDot
                }
                CatalystHighlightItem(
                    title = "$sym (${String.format(Locale.US, "%+d%%", bias)}) — $direction",
                    sourceMeta = "${state.lastRunSource.ifBlank { "Hybrid AI" }} • $syncTimeText",
                    dotColor = dot
                )
            }
        if (fromSymbols.isNotEmpty()) {
            fromSymbols
        } else {
            listOf(
                CatalystHighlightItem(
                    title = if (isId) {
                        "Sinyal makro global & suku bunga dalam batas terukur (${state.macroRiskScorePct}%)"
                    } else {
                        "Global macro & rate regime within measured bounds (${state.macroRiskScorePct}%)"
                    },
                    sourceMeta = "${state.cloudEngineLabel.ifBlank { "Hybrid AI" }} • $syncTimeText",
                    dotColor = macroStressAccent
                ),
                CatalystHighlightItem(
                    title = if (isId) {
                        "Penyaringan sentimen berita real-time siap mengkalibrasi ukuran posisi"
                    } else {
                        "Real-time news sentiment screening ready for position sizing calibration"
                    },
                    sourceMeta = "${state.localFootprintLabel} • ${state.lastLatencyMs ?: 3} ms",
                    dotColor = blueDot
                )
            )
        }
    }

    // Neutral Apple HIG 2026 Level 1 Card (26.dp, 0.5.dp hairline border, 16-20.dp breathing room)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ConcentricTokens.HeroRadius))
            .background(neutralCardSurface)
            .border(0.5.dp, tpColors.hairline, RoundedCornerShape(ConcentricTokens.HeroRadius))
            .testTag("settings_gemma_background_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Compact Header: SF-style rounded icon + Title + dynamic Status Pill + sync timestamp + Switch
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(statusPillBg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = "Macro & Catalyst Analysis",
                        tint = if (state.enabled) statusPillColor else tpColors.textMuted,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Macro & Catalyst Analysis",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.2).sp,
                            color = tpColors.textPrimary
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(statusPillBg)
                                .padding(horizontal = 9.dp, vertical = 3.dp)
                                .testTag("gemma_status_pill")
                        ) {
                            Text(
                                text = statusPillText,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = statusPillColor
                                ),
                                maxLines = 1
                            )
                        }
                        Text(
                            text = syncTimeText,
                            style = TabularMonoTextStyle.copy(
                                fontSize = 10.5.sp,
                                color = tpColors.textMuted
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                AppleLiquidGlassSwitch(
                    checked = state.enabled,
                    onCheckedChange = { checked ->
                        haptics.toggle(checked)
                        onToggleEnabled(checked)
                    },
                    isDark = isDark,
                    modifier = Modifier.testTag("settings_gemma_master_switch")
                )
            }

            // 2. Headline Digest (Clean 2-line Apple Stocks / Apple Intelligence summary)
            Text(
                text = headlineDigest,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.Medium,
                    color = digestInk
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            // 3. Bento Metric Row (3 Sub-Wells 16.dp, tabular numerals, 12%-15% translucent semantic tint)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MacroBentoMetricWell(
                    label = if (isId) "Risiko Makro" else "Macro Stress",
                    value = "${state.macroRiskScorePct}%",
                    accent = macroStressAccent,
                    modifier = Modifier.weight(1f)
                )
                MacroBentoMetricWell(
                    label = if (isId) "Sentimen Berita" else "News Sentiment",
                    value = sentimentLabel,
                    accent = sentimentAccent,
                    modifier = Modifier.weight(1f)
                )
                MacroBentoMetricWell(
                    label = if (isId) "Dampak Katalis" else "Catalyst Impact",
                    value = impactValue,
                    accent = tpColors.blueAccent,
                    modifier = Modifier.weight(1f)
                )
            }

            // 4. Inset Grouped Catalyst List (Max 3 key points with semantic dot & 0.5.dp inset hairline)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(nestedWellBg)
                    .border(0.5.dp, tpColors.hairline, RoundedCornerShape(16.dp))
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                catalystItems.take(3).forEachIndexed { idx, item ->
                    if (idx > 0) {
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 18.dp),
                            thickness = 0.5.dp,
                            color = tpColors.hairline
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(top = 5.dp)
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(item.dotColor)
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 12.5.sp,
                                    lineHeight = 17.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = tpColors.textPrimary
                                ),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = item.sourceMeta,
                                style = TabularMonoTextStyle.copy(
                                    fontSize = 10.sp,
                                    color = tpColors.textMuted
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Capsule Segmented Control: Modules vs Live Pipeline
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(nestedWellBg)
                    .border(0.5.dp, tpColors.hairline, CircleShape)
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                GemmaSubTabChip(
                    label = if (isId) "Modul (${state.enabledRoles.size}/4)" else "Modules (${state.enabledRoles.size}/4)",
                    selected = activeTabIndex == 0,
                    testTag = "gemma_tab_usage",
                    onClick = {
                        haptics.selectionTick()
                        activeTabIndex = 0
                    },
                    modifier = Modifier.weight(1f)
                )
                GemmaSubTabChip(
                    label = if (isId) "Pipeline Langsung" else "Live Pipeline",
                    selected = activeTabIndex == 1,
                    testTag = "gemma_tab_pipeline",
                    onClick = {
                        haptics.selectionTick()
                        activeTabIndex = 1
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            if (activeTabIndex == 0) {
                // TAB 0: Clean Apple Inset Grouped Role Switches
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(if (state.enabled) 1f else 0.58f)
                        .clip(RoundedCornerShape(18.dp))
                        .background(nestedWellBg)
                        .border(0.5.dp, tpColors.hairline, RoundedCornerShape(18.dp))
                ) {
                    GemmaBackgroundRole.entries.forEachIndexed { idx, role ->
                        if (idx > 0) {
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 54.dp),
                                thickness = 0.5.dp,
                                color = tpColors.hairline
                            )
                        }
                        val isRoleChecked = role in state.enabledRoles
                        val boostCount = state.roleBoostCounts[role] ?: 0
                        GemmaRoleToggleRow(
                            role = role,
                            icon = roleIcon(role),
                            isId = isId,
                            masterEnabled = state.enabled,
                            isChecked = isRoleChecked,
                            boostCount = boostCount,
                            onToggle = { nextChecked ->
                                haptics.toggle(nextChecked)
                                onToggleRole(role, nextChecked)
                            }
                        )
                    }
                }
            } else {
                // TAB 1: Live Pipeline controls, asset bias pills, and Run Now CTA
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(nestedWellBg)
                            .border(0.5.dp, tpColors.hairline, RoundedCornerShape(16.dp))
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(if (state.cloudEngineReady) tpColors.greenSoft else tpColors.blueSoft),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Speed,
                                    contentDescription = null,
                                    tint = if (state.cloudEngineReady) tpColors.greenAccent else tpColors.blueAccent,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                            Text(
                                text = if (isId) {
                                    "Mesin: ${state.cloudEngineLabel}"
                                } else {
                                    "Engine: ${state.cloudEngineLabel}"
                                },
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
                                .background(if (state.cloudEngineReady) tpColors.greenSoft else tpColors.blueSoft)
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = if (state.cloudEngineReady) {
                                    if (isId) "Terverifikasi" else "Verified"
                                } else {
                                    if (isId) "Lokal Instan" else "Instant Local"
                                },
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (state.cloudEngineReady) tpColors.greenText else tpColors.blueOnSoft
                                )
                            )
                        }
                    }

                    val cloudDiag = GeminiAiService.lastCloudErrorSummary
                        ?: FirebaseAiDiagnostics.lastDiagnosticMessage.takeIf {
                            FirebaseAiDiagnostics.connectionStatus == AppCheckConnectionStatus.TOKEN_FAILED ||
                                FirebaseAiDiagnostics.connectionStatus == AppCheckConnectionStatus.CONFIG_ERROR
                        }
                    if (!cloudDiag.isNullOrBlank()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(tpColors.amberSoft)
                                .border(0.5.dp, tpColors.amberAccent.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = null,
                                tint = tpColors.amberAccent,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = cloudDiag,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.5.sp,
                                    color = tpColors.amberText,
                                    lineHeight = 14.sp
                                ),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    AnimatedVisibility(
                        visible = state.symbolBiasPct.isNotEmpty(),
                        enter = expandVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn(),
                        exit = shrinkVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeOut()
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = if (isId) "Bias Kalibrasi Aset Aktif" else "Active Asset Calibration Bias",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = tpColors.textMuted
                                )
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                state.symbolBiasPct.entries.take(8).forEach { (sym, bias) ->
                                    val chipTint = when {
                                        bias >= 4 -> (if (isDark) Color(0xFF30D158) else AppleGreen)
                                        bias <= -4 -> (if (isDark) Color(0xFFFF453A) else AppleRed)
                                        else -> tpColors.textSecondary
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(chipTint.copy(alpha = 0.14f))
                                            .padding(horizontal = 10.dp, vertical = 5.dp)
                                    ) {
                                        Text(
                                            text = "$sym ${String.format(Locale.US, "%+d%%", bias)}",
                                            style = TabularMonoTextStyle.copy(
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = chipTint
                                            ),
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 48.dp)
                            .clip(CircleShape)
                            .background(tpColors.blueAccent)
                            .clickable(enabled = !state.isRunning) {
                                haptics.tap()
                                onRunNow()
                            }
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                            .testTag("settings_gemma_run_now_btn"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        if (state.isRunning) {
                            IosActivityIndicator(
                                size = 16.dp,
                                color = Color.White
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (isId) "Menyelaraskan Algoritma..." else "Calibrating Algorithms...",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (isId) "Jalankan Analisis Latar Sekarang" else "Run Background Pass Now",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                ),
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // 5. Progressive Disclosure Panel: Explainer + Cycle Diagnostics (Collapsed by default)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(nestedWellBg)
                    .border(0.5.dp, tpColors.hairline, RoundedCornerShape(16.dp))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .heightIn(min = 48.dp)
                        .clickable {
                            haptics.selectionTick()
                            isExplainerExpanded = !isExplainerExpanded
                        }
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                        .testTag("gemma_explainer_disclosure"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = tpColors.blueAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (isId) "Apa guna Asisten Makro & Katalis?" else "What does Macro & Catalyst Assistant do?",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                color = tpColors.textPrimary
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = if (isExplainerExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = tpColors.textMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }

                AnimatedVisibility(
                    visible = isExplainerExpanded,
                    enter = expandVertically(
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    ) + fadeIn(),
                    exit = shrinkVertically(
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    ) + fadeOut()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HorizontalDivider(thickness = 0.5.dp, color = tpColors.hairline)
                        Text(
                            text = if (isId) {
                                "Menyaring katalis berita (<5 ms lokal + Cloud Gemini), menjaga guardrail risiko makro, dan menyelaraskan batas Kelly tanpa menggandakan sinyal Swarm."
                            } else {
                                "Screens news catalysts (<5 ms local + Cloud Gemini), enforces macro risk guardrails, and bounds Kelly sizing without double-counting Swarm odds."
                            },
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 12.sp,
                                lineHeight = 18.sp,
                                color = tpColors.textSecondary
                            )
                        )
                        Text(
                            text = if (isId) {
                                "Log Siklus: ${state.cyclesCompleted} siklus • ${state.localFootprintLabel} lokal • Latensi ${state.lastLatencyMs ?: 3} ms • Sumber: ${state.lastRunSource.ifBlank { "Standby" }}"
                            } else {
                                "Cycle Log: ${state.cyclesCompleted} cycles • ${state.localFootprintLabel} local • Latency ${state.lastLatencyMs ?: 3} ms • Source: ${state.lastRunSource.ifBlank { "Standby" }}"
                            },
                            style = TabularMonoTextStyle.copy(
                                fontSize = 10.5.sp,
                                color = tpColors.textMuted
                            )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MacroBentoMetricWell(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val tpColors = TradePulseTheme.colors
    val wellShape = RoundedCornerShape(16.dp)
    val tintAlpha = if (tpColors.isDark) 0.15f else 0.12f

    Column(
        modifier = modifier
            .clip(wellShape)
            .background(accent.copy(alpha = tintAlpha))
            .border(0.5.dp, accent.copy(alpha = 0.22f), wellShape)
            .padding(horizontal = 11.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                color = tpColors.textSecondary
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            style = TabularMonoTextStyle.copy(
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Bold,
                color = accent
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun GemmaSubTabChip(
    label: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tpColors = TradePulseTheme.colors

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 40.dp)
            .clip(CircleShape)
            .background(if (selected) tpColors.cardBg else Color.Transparent)
            .semantics {
                this.selected = selected
            }
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                color = if (selected) tpColors.textPrimary else tpColors.textMuted
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun GemmaRoleToggleRow(
    role: GemmaBackgroundRole,
    icon: ImageVector,
    isId: Boolean,
    masterEnabled: Boolean,
    isChecked: Boolean,
    boostCount: Int,
    onToggle: (Boolean) -> Unit
) {
    val tpColors = TradePulseTheme.colors
    val isDark = tpColors.isDark

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(
                    if (isChecked && masterEnabled) tpColors.blueAccent.copy(alpha = 0.14f)
                    else tpColors.pillBg
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isChecked && masterEnabled) tpColors.blueAccent else tpColors.textMuted,
                modifier = Modifier.size(16.dp)
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = if (isId) role.titleId else role.titleEn,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        color = tpColors.textPrimary
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (boostCount > 0) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(tpColors.greenSoft)
                            .padding(horizontal = 7.dp, vertical = 1.5.dp)
                    ) {
                        Text(
                            text = "+$boostCount",
                            style = TabularMonoTextStyle.copy(
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = tpColors.greenText
                            )
                        )
                    }
                }
            }
            Text(
                text = if (isId) role.usageDescId else role.usageDescEn,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.sp,
                    lineHeight = 14.5.sp,
                    color = tpColors.textMuted
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        AppleLiquidGlassSwitch(
            checked = isChecked,
            enabled = masterEnabled,
            onCheckedChange = onToggle,
            isDark = isDark,
            modifier = Modifier.testTag("gemma_role_switch_${role.name}")
        )
    }
}

private fun roleIcon(role: GemmaBackgroundRole): ImageVector = when (role) {
    GemmaBackgroundRole.NEWS_MACRO_DISTILLATION -> Icons.Rounded.Psychology
    GemmaBackgroundRole.PROBABILITY_CALIBRATION -> Icons.Rounded.Tune
    GemmaBackgroundRole.RISK_REBALANCE_GUARD -> Icons.Rounded.Shield
    GemmaBackgroundRole.FAST_RESEARCH_PREFETCH -> Icons.Rounded.Bolt
}
