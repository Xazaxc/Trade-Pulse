package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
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
import com.example.domain.GemmaBackgroundRole
import com.example.domain.GemmaBackgroundState
import com.example.ui.theme.AppleAmber
import com.example.ui.theme.AppleGreen
import com.example.ui.theme.ConcentricTokens
import com.example.ui.theme.TabularMonoTextStyle
import com.example.ui.theme.TradePulseTheme
import com.example.util.rememberTactileHaptics
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale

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

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = if (isId) {
                "ASISTEN MAKRO & KATALIS • HYBRID AI"
            } else {
                "MACRO & CATALYST ASSISTANT • HYBRID AI"
            },
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.6.sp,
                color = tpColors.textMuted
            ),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 6.dp)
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
    val haptics = rememberTactileHaptics()
    var activeTabIndex by rememberSaveable { mutableIntStateOf(0) }

    AppleInsetGroupedCard(
        cornerRadius = ConcentricTokens.CardRadius,
        elevation = 4.dp,
        ambientTint = if (state.enabled) tpColors.blueAccent else null,
        modifier = Modifier.testTag("settings_gemma_background_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Card Header: Gemma 3 1B badge + compact telemetry + working Master Switch
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(
                            brush = Brush.linearGradient(
                                colors = if (state.enabled) {
                                    listOf(tpColors.blueSoft, tpColors.greenSoft)
                                } else {
                                    listOf(tpColors.subtleSurface, tpColors.subtleSurface)
                                }
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = if (isId) "Asisten Makro & Katalis Hybrid AI" else "Macro & Catalyst Hybrid AI",
                        tint = if (state.enabled) tpColors.blueAccent else tpColors.textMuted,
                        modifier = Modifier.size(19.dp)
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
                            text = if (isId) "Asisten Makro & Katalis (Hybrid AI)" else "Macro & Catalyst Assistant (Hybrid AI)",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = tpColors.textPrimary
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    val statusLabel = if (isId) {
                        "${state.localFootprintLabel} lokal • ${state.cyclesCompleted} siklus • ${state.lastLatencyMs ?: 3} ms"
                    } else {
                        "${state.localFootprintLabel} local • ${state.cyclesCompleted} cycles • ${state.lastLatencyMs ?: 3} ms"
                    }
                    Text(
                        text = statusLabel,
                        style = TabularMonoTextStyle.copy(
                            fontSize = 11.sp,
                            color = if (state.enabled) tpColors.greenText else tpColors.textMuted
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Switch(
                    checked = state.enabled,
                    onCheckedChange = { checked ->
                        haptics.toggle(checked)
                        onToggleEnabled(checked)
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = AppleGreen
                    ),
                    modifier = Modifier.testTag("settings_gemma_master_switch")
                )
            }

            // Working 2-Tab Bar: Kegunaan & Koneksi Algoritma vs Pipeline Langsung
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(tpColors.subtleSurface)
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                GemmaSubTabChip(
                    label = if (isId) "Kegunaan & Modul (${state.enabledRoles.size}/4)" else "Usage & Roles (${state.enabledRoles.size}/4)",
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
                // TAB 0: Clear explanation of what Gemma 3 1B is used for + 4 functional role toggles
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(tpColors.blueSoft.copy(alpha = if (tpColors.isDark) 0.36f else 0.55f))
                        .padding(horizontal = 11.dp, vertical = 9.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = if (isId) "Apa guna Asisten Makro & Katalis ini?" else "What does Macro & Catalyst Assistant do?",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = tpColors.blueAccent
                        )
                    )
                    Text(
                        text = if (isId) {
                            "Berjalan deterministik (<5 ms, korpus 175 KB lokal) + arbitrase Cloud Gemini saat dibutuhkan: menyaring katalis berita, mengaktifkan rem risiko & jebakan (UnifiedRegimeAndTrapState), dan menjaga ukuran posisi Quarter-Kelly tanpa menduplikasi sinyal arah Swarm."
                        } else {
                            "Runs deterministically (<5 ms, 175 KB local corpus) + on-demand Cloud Gemini arbitration: filters news catalysts, feeds UnifiedRegimeAndTrapState trap/risk guards, and bounds Quarter-Kelly sizing without double-counting Swarm directional odds."
                        },
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            lineHeight = 15.5.sp,
                            color = tpColors.textSecondary
                        )
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(if (state.enabled) 1f else 0.62f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    GemmaBackgroundRole.entries.forEach { role ->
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
                // TAB 1: Live Pipeline metrics, latest macro digest, symbol bias chips, and Run Now action
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        GemmaMetricTile(
                            label = if (isId) "Siklus" else "Cycles",
                            value = "${state.cyclesCompleted}",
                            accent = tpColors.blueAccent,
                            modifier = Modifier.weight(1f)
                        )
                        GemmaMetricTile(
                            label = if (isId) "Risiko Makro" else "Macro Stress",
                            value = "${state.macroRiskScorePct}%",
                            accent = when {
                                state.macroRiskScorePct >= 70 -> tpColors.redText
                                state.macroRiskScorePct >= 55 -> AppleAmber
                                else -> tpColors.greenText
                            },
                            modifier = Modifier.weight(1f)
                        )
                        GemmaMetricTile(
                            label = if (isId) "Boost Algo" else "Algo Boosts",
                            value = "${state.algorithmsBoostedCount}",
                            accent = tpColors.greenText,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Cloud pairing badge (Firebase App Check + Gemini 3.5 Flash-Lite)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(tpColors.subtleSurface)
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Speed,
                                contentDescription = null,
                                tint = if (state.cloudEngineReady) tpColors.greenAccent else tpColors.blueAccent,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = if (isId) {
                                    "Pasangan Cloud: ${state.cloudEngineLabel}"
                                } else {
                                    "Cloud Pair: ${state.cloudEngineLabel}"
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
                                .padding(horizontal = 8.dp, vertical = 3.dp)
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
                                    color = if (state.cloudEngineReady) tpColors.greenText else tpColors.blueAccent
                                )
                            )
                        }
                    }

                    // Latest distilled macro insight box
                    val digestText = if (isId) state.lastMacroDigestId else state.lastMacroDigestEn
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(tpColors.subtleSurface)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = if (isId) {
                                "Ringkasan Latar Terbaru" + (state.lastRunSource.takeIf { it.isNotBlank() }?.let { " • $it" } ?: "")
                            } else {
                                "Latest Background Digest" + (state.lastRunSource.takeIf { it.isNotBlank() }?.let { " • $it" } ?: "")
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = tpColors.textPrimary
                            )
                        )
                        Text(
                            text = digestText.ifBlank {
                                if (isId) {
                                    "Belum ada siklus latar dijalankan di sesi ini. Tekan tombol di bawah untuk memicu analisis latar instan."
                                } else {
                                    "No background cycle run in this session yet. Tap below to trigger an instant background pass."
                                }
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                lineHeight = 15.sp,
                                color = tpColors.textSecondary
                            )
                        )
                    }

                    // Symbol bias calibration chips
                    AnimatedVisibility(
                        visible = state.symbolBiasPct.isNotEmpty(),
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
                                    val chipBg = when {
                                        bias >= 4 -> tpColors.greenSoft
                                        bias <= -4 -> tpColors.redSoft
                                        else -> tpColors.subtleSurface
                                    }
                                    val chipFg = when {
                                        bias >= 4 -> tpColors.greenText
                                        bias <= -4 -> tpColors.redText
                                        else -> tpColors.textSecondary
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(chipBg)
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = "$sym ${String.format(Locale.US, "%+d%%", bias)}",
                                            style = TabularMonoTextStyle.copy(
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = chipFg
                                            ),
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Interactive Action Button: Run Background Analysis Now
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(tpColors.blueAccent)
                            .clickable(enabled = !state.isRunning) {
                                haptics.tap()
                                onRunNow()
                            }
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                            .testTag("settings_gemma_run_now_btn"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        if (state.isRunning) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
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
        }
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
            .heightIn(min = 38.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(if (selected) tpColors.cardBg else Color.Transparent)
            .then(
                if (selected) Modifier.border(0.75.dp, tpColors.hairline, RoundedCornerShape(9.dp))
                else Modifier
            )
            .semantics {
                this.selected = selected
            }
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) tpColors.blueAccent else tpColors.textSecondary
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
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(11.dp))
            .background(tpColors.subtleSurface)
            .clickable(enabled = masterEnabled) { onToggle(!isChecked) }
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(if (isChecked && masterEnabled) tpColors.blueSoft else tpColors.pillBg),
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
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = if (isId) role.titleId else role.titleEn,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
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
                            .padding(horizontal = 6.dp, vertical = 1.dp)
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
                    fontSize = 10.5.sp,
                    lineHeight = 14.sp,
                    color = tpColors.textSecondary
                )
            )
            Text(
                text = if (isId) "Terhubung: ${role.connectedEnginesId}" else "Connected: ${role.connectedEnginesEn}",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = tpColors.blueAccent
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Switch(
            checked = isChecked,
            enabled = masterEnabled,
            onCheckedChange = onToggle,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = AppleGreen
            ),
            modifier = Modifier.testTag("gemma_role_switch_${role.name}")
        )
    }
}

@Composable
private fun GemmaMetricTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val tpColors = TradePulseTheme.colors
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(tpColors.subtleSurface)
            .padding(horizontal = 8.dp, vertical = 7.dp),
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                color = tpColors.textMuted
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            style = TabularMonoTextStyle.copy(
                fontSize = 14.sp,
                fontWeight = FontWeight.ExtraBold,
                color = accent
            ),
            maxLines = 1
        )
    }
}

private fun roleIcon(role: GemmaBackgroundRole): ImageVector = when (role) {
    GemmaBackgroundRole.NEWS_MACRO_DISTILLATION -> Icons.Rounded.Psychology
    GemmaBackgroundRole.PROBABILITY_CALIBRATION -> Icons.Rounded.Tune
    GemmaBackgroundRole.RISK_REBALANCE_GUARD -> Icons.Rounded.Shield
    GemmaBackgroundRole.FAST_RESEARCH_PREFETCH -> Icons.Rounded.Bolt
}
