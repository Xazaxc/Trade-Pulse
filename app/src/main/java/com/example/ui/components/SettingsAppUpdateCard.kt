package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.AppUpdateCheckerEngine
import com.example.domain.AppUpdateState
import com.example.domain.AppUpdateStatus
import com.example.ui.theme.AppleSystemBlue
import com.example.ui.theme.ConcentricTokens
import com.example.ui.theme.TabularMonoTextStyle
import com.example.ui.theme.TradePulseTheme
import com.example.util.rememberTactileHaptics
import kotlinx.coroutines.flow.StateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsAppUpdateSection(
    updateStateFlow: StateFlow<AppUpdateState>,
    isId: Boolean,
    onCheckForUpdates: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tpColors = TradePulseTheme.colors
    val state by updateStateFlow.collectAsStateWithLifecycle()

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = if (isId) {
                "PEMBARUAN APLIKASI • GITHUB"
            } else {
                "APP UPDATES • GITHUB"
            },
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.6.sp,
                color = tpColors.textMuted
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 8.dp)
        )

        SettingsAppUpdateCard(
            state = state,
            isId = isId,
            onCheckForUpdates = onCheckForUpdates
        )
    }
}

@Composable
private fun SettingsAppUpdateCard(
    state: AppUpdateState,
    isId: Boolean,
    onCheckForUpdates: () -> Unit
) {
    val tpColors = TradePulseTheme.colors
    val haptics = rememberTactileHaptics()
    val context = LocalContext.current
    val isChecking = state.status == AppUpdateStatus.CHECKING
    val hasUpdate = state.status == AppUpdateStatus.UPDATE_AVAILABLE

    val isDark = tpColors.isDark
    val cardWash = Brush.linearGradient(
        colors = if (isDark) {
            listOf(Color(0xFF1C1C1E), Color(0xFF141416))
        } else {
            listOf(Color(0xFFFFFFFF), Color(0xFFF7F7FA))
        }
    )

    AppleInsetGroupedCard(
        cornerRadius = ConcentricTokens.HeroRadius,
        elevation = 5.dp,
        ambientTint = if (hasUpdate) tpColors.blueAccent else tpColors.blueAccent.copy(alpha = 0.75f),
        modifier = Modifier.testTag("settings_ota_update_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(cardWash)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header Row: Circle Icon + Title + Version Pill + Status Badge Pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(
                            brush = Brush.linearGradient(
                                colors = if (hasUpdate) {
                                    if (isDark) listOf(Color(0xFF0A84FF), Color(0xFF0058CC))
                                    else listOf(Color(0xFF007AFF), Color(0xFF0055D4))
                                } else {
                                    listOf(tpColors.blueSoft, tpColors.subtleSurface)
                                }
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (isChecking) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(19.dp),
                            strokeWidth = 2.dp,
                            color = if (hasUpdate) Color.White else tpColors.blueAccent
                        )
                    } else {
                        Icon(
                            imageVector = when (state.status) {
                                AppUpdateStatus.UPDATE_AVAILABLE -> Icons.Rounded.SystemUpdate
                                AppUpdateStatus.UP_TO_DATE -> Icons.Rounded.CheckCircle
                                else -> Icons.Rounded.CloudDownload
                            },
                            contentDescription = if (isId) "Status Pembaruan Aplikasi" else "App Update Status",
                            tint = when {
                                hasUpdate -> Color.White
                                state.status == AppUpdateStatus.UP_TO_DATE -> tpColors.greenText
                                else -> tpColors.blueAccent
                            },
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = if (isId) "Auto Update via GitHub" else "GitHub Auto-Updates",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Bold,
                            color = tpColors.textPrimary
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(tpColors.subtleSurface)
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "v${state.currentVersionName} • Build #${state.currentVersionCode}",
                            style = TabularMonoTextStyle.copy(
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = tpColors.textMuted
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                val (badgeBg, badgeFg, badgeLabel) = when (state.status) {
                    AppUpdateStatus.CHECKING -> Triple(
                        tpColors.blueSoft,
                        tpColors.blueOnSoft,
                        if (isId) "Mengecek..." else "Checking..."
                    )
                    AppUpdateStatus.UPDATE_AVAILABLE -> Triple(
                        tpColors.blueAccent,
                        Color.White,
                        "v${state.latestRelease?.versionName ?: "Baru"}"
                    )
                    AppUpdateStatus.UP_TO_DATE -> Triple(
                        tpColors.greenSoft,
                        tpColors.greenText,
                        if (isId) "Terbaru" else "Up to Date"
                    )
                    AppUpdateStatus.ERROR -> Triple(
                        tpColors.amberSoft,
                        tpColors.amberText,
                        if (isId) "Offline" else "Retry"
                    )
                    AppUpdateStatus.IDLE -> Triple(
                        tpColors.subtleSurface,
                        tpColors.textMuted,
                        "GitHub"
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(badgeBg)
                        .padding(horizontal = 11.dp, vertical = 5.dp)
                        .testTag("settings_ota_status_badge"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = badgeLabel,
                        style = TabularMonoTextStyle.copy(
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = badgeFg
                        ),
                        maxLines = 1
                    )
                }
            }

            // Rounded Highlight Card when a newer GitHub Release is available
            if (hasUpdate && state.latestRelease != null) {
                val release = state.latestRelease
                Ios3DSubTile(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 24.dp,
                    containerColor = tpColors.blueSoft.copy(alpha = if (isDark) 0.35f else 0.85f)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.linearGradient(
                                    colors = if (isDark) {
                                        listOf(Color(0xFF242426), Color(0xFF1C1C1E))
                                    } else {
                                        listOf(Color(0xFFF2F2F7), Color(0xFFFFFFFF))
                                    }
                                )
                            )
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val buildSuffix = release.versionCode?.let { " • Build #$it" }.orEmpty()
                            Text(
                                text = if (isId) {
                                    "Versi baru v${release.versionName}$buildSuffix"
                                } else {
                                    "New version v${release.versionName}$buildSuffix"
                                },
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = tpColors.blueOnSoft
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(6.dp))
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(tpColors.blueAccent)
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = if (isId) "BARU" else "NEW",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White
                                    )
                                )
                            }
                        }
                        if (release.changelog.isNotBlank()) {
                            Text(
                                text = release.changelog,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 11.5.sp,
                                    lineHeight = 16.5.sp,
                                    color = tpColors.textSecondary
                                ),
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Rounded Panel Explaining What Gets Updated in Trade Pulse
            Ios3DSubTile(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_ota_whats_updated_panel"),
                cornerRadius = 24.dp,
                containerColor = tpColors.subtleSurface.copy(alpha = if (isDark) 0.72f else 0.92f)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                colors = if (isDark) {
                                    listOf(Color(0xFF242426), Color(0xFF1C1C1E))
                                } else {
                                    listOf(Color(0xFFF2F2F7), Color(0xFFFAFAFC))
                                }
                            )
                        )
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    Text(
                        text = if (isId) "Apa yang Diperbarui:" else "What Gets Updated:",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = tpColors.textPrimary
                        )
                    )

                    UpdateScopeRow(
                        icon = Icons.Rounded.AutoAwesome,
                        iconTint = tpColors.blueAccent,
                        iconBg = tpColors.blueSoft,
                        title = if (isId) "Fitur & Tampilan UI Terbaru" else "New Features & iOS UI Polish",
                        detail = if (isId) {
                            "Pembaruan desain portofolio, grafik candle, serta alat bantu analisis terbaru."
                        } else {
                            "Refreshed portfolio layouts, interactive charts, and new analysis tools."
                        }
                    )

                    UpdateScopeRow(
                        icon = Icons.Rounded.Tune,
                        iconTint = tpColors.greenText,
                        iconBg = tpColors.greenSoft,
                        title = if (isId) "Kalibrasi Algoritma & Sinyal" else "Algorithm & Signal Calibration",
                        detail = if (isId) {
                            "Penyempurnaan akurasi Swarm, proyeksi harga, dan manajemen risiko."
                        } else {
                            "Precision upgrades for Swarm signals, projections, and position sizing."
                        }
                    )

                    UpdateScopeRow(
                        icon = Icons.Rounded.Speed,
                        iconTint = tpColors.amberText,
                        iconBg = tpColors.amberSoft,
                        title = if (isId) "Release Terverifikasi & Keamanan" else "Verified Release & Security",
                        detail = if (isId) {
                            "APK Release resmi non-debug dengan enkripsi HTTPS, R8, dan data lokal tetap aman."
                        } else {
                            "Official non-debug Release APK with HTTPS-only transport, R8, and preserved local data."
                        }
                    )
                }
            }

            if (state.status == AppUpdateStatus.ERROR && !state.errorMessage.isNullOrBlank()) {
                Ios3DSubTile(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 22.dp,
                    containerColor = tpColors.amberSoft.copy(alpha = if (tpColors.isDark) 0.35f else 0.78f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(tpColors.amberText.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = tpColors.amberText,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                        Text(
                            text = state.errorMessage,
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = tpColors.amberText,
                                fontWeight = FontWeight.Medium
                            ),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            val shaNote = state.latestRelease?.apkSha256?.let { " (SHA-256: ${it.take(12)}…)" }.orEmpty()
            val helperCopy = if (isId) {
                "Ketuk Update Sekarang untuk mengunduh APK Release resmi$shaNote langsung lewat browser HP Anda."
            } else {
                "Tap Update Now to download the official Release APK$shaNote directly in your phone's browser."
            }
            Text(
                text = helperCopy,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    color = tpColors.textMuted
                ),
                modifier = Modifier.padding(horizontal = 4.dp)
            )

            // Primary Action Row (Pill Buttons)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = {
                        haptics.confirm()
                        AppUpdateCheckerEngine.openUpdateUrlInBrowser(context, state.apkDownloadUrl)
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (hasUpdate) tpColors.blueAccent else tpColors.blueSoft,
                        contentColor = if (hasUpdate) Color.White else tpColors.blueOnSoft
                    ),
                    modifier = Modifier
                        .weight(1.25f)
                        .heightIn(min = 48.dp)
                        .testTag("settings_ota_update_now_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CloudDownload,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (hasUpdate) {
                            if (isId) "Update Sekarang" else "Update Now"
                        } else {
                            if (isId) "Unduh APK Terbaru" else "Download Latest APK"
                        },
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(0.9f)
                        .heightIn(min = 48.dp)
                        .clip(CircleShape)
                        .background(tpColors.subtleSurface)
                        .clickable(enabled = !isChecking) {
                            haptics.tap()
                            onCheckForUpdates()
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .testTag("settings_ota_check_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            tint = tpColors.blueAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (isId) "Cek Update" else "Check",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = tpColors.blueAccent
                            ),
                            maxLines = 1
                        )
                    }
                }
            }

            // Secondary Row: Rounded Timestamp Pill + Rounded Release Notes Pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val checkedText = if (state.lastCheckedEpochMs > 0L) {
                    val fmt = SimpleDateFormat("dd MMM, HH:mm", Locale.US)
                    if (isId) "Dicek: ${fmt.format(Date(state.lastCheckedEpochMs))}"
                    else "Checked: ${fmt.format(Date(state.lastCheckedEpochMs))}"
                } else {
                    if (isId) "Sumber: GitHub Releases" else "Source: GitHub Releases"
                }

                Box(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .clip(CircleShape)
                        .background(tpColors.subtleSurface)
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = checkedText,
                        style = TabularMonoTextStyle.copy(
                            fontSize = 10.sp,
                            color = tpColors.textMuted
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(Modifier.width(8.dp))

                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(tpColors.blueSoft)
                        .clickable {
                            haptics.tap()
                            AppUpdateCheckerEngine.openUpdateUrlInBrowser(context, state.releasePageUrl)
                        }
                        .minimumInteractiveComponentSize()
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                        .testTag("settings_ota_open_release_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = if (isId) "Catatan Rilis" else "Release Notes",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = tpColors.blueOnSoft
                        )
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        tint = tpColors.blueOnSoft,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun UpdateScopeRow(
    icon: ImageVector,
    iconTint: Color,
    iconBg: Color,
    title: String,
    detail: String
) {
    val tpColors = TradePulseTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(iconBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(14.dp)
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = tpColors.textPrimary
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 10.5.sp,
                    lineHeight = 14.5.sp,
                    color = tpColors.textSecondary
                )
            )
        }
    }
}

/**
 * Sleek dismissible Apple HIG Liquid Glass banner displayed automatically when a newer
 * release is published on GitHub Releases, giving 1-tap browser download access.
 */
@Composable
fun OtaUpdateFloatingBanner(
    state: AppUpdateState,
    isId: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val visible = state.status == AppUpdateStatus.UPDATE_AVAILABLE &&
        !state.isBannerDismissed &&
        state.latestRelease != null
    val tpColors = TradePulseTheme.colors
    val haptics = rememberTactileHaptics()
    val context = LocalContext.current

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
        modifier = modifier
    ) {
        val release = state.latestRelease ?: return@AnimatedVisibility
        LiquidGlassChromeSurface(
            shape = RoundedCornerShape(28.dp),
            cornerRadius = 28.dp,
            elevation = 8.dp,
            tintColor = tpColors.blueAccent,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("ota_update_floating_banner")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 13.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(tpColors.blueSoft),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SystemUpdate,
                        contentDescription = null,
                        tint = tpColors.blueAccent,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    Text(
                        text = if (isId) {
                            "Update v${release.versionName} Tersedia"
                        } else {
                            "Update v${release.versionName} Available"
                        },
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.Bold,
                            color = tpColors.textPrimary
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (isId) {
                            "Fitur baru, UI & pembaruan algoritma siap diunduh"
                        } else {
                            "New features, UI polish & engine updates ready"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.5.sp,
                            color = tpColors.textMuted
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Box(
                    modifier = Modifier
                        .heightIn(min = 38.dp)
                        .clip(CircleShape)
                        .background(tpColors.blueAccent)
                        .clickable {
                            haptics.confirm()
                            AppUpdateCheckerEngine.openUpdateUrlInBrowser(context, state.apkDownloadUrl)
                        }
                        .padding(horizontal = 13.dp, vertical = 8.dp)
                        .testTag("ota_banner_update_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isId) "Update" else "Update",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    )
                }

                IconButton(
                    onClick = {
                        haptics.tap()
                        onDismiss()
                    },
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(tpColors.subtleSurface)
                        .minimumInteractiveComponentSize()
                        .testTag("ota_banner_dismiss_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = if (isId) "Tutup banner pembaruan" else "Dismiss update banner",
                        tint = tpColors.textMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
