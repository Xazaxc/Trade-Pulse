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
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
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
import androidx.compose.runtime.remember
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
import com.example.domain.SigningCompatibility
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
internal fun SettingsAppUpdateCard(
    state: AppUpdateState,
    isId: Boolean,
    onCheckForUpdates: () -> Unit,
    installedSigningSha1Override: String? = null
) {
    val tpColors = TradePulseTheme.colors
    val haptics = rememberTactileHaptics()
    val context = LocalContext.current
    val isChecking = state.status == AppUpdateStatus.CHECKING
    val hasUpdate = state.status == AppUpdateStatus.UPDATE_AVAILABLE
    val installedSha1 = installedSigningSha1Override
        ?: remember(context) { AppUpdateCheckerEngine.getInstalledSigningSha1(context) }
    val signingCompat = remember(installedSha1, state.latestRelease?.signingSha1) {
        AppUpdateCheckerEngine.evaluateSigningCompatibility(
            installedSha1 = installedSha1,
            remoteSha1 = state.latestRelease?.signingSha1
        )
    }

    val isDark = tpColors.isDark

    AppleInsetGroupedCard(
        cornerRadius = ConcentricTokens.HeroRadius,
        elevation = 4.dp,
        ambientTint = if (hasUpdate) tpColors.blueAccent else tpColors.blueAccent.copy(alpha = 0.75f),
        modifier = Modifier.testTag("settings_ota_update_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(tpColors.cardBg)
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

            // Signing Certificate Compatibility Badge (In-Place Update vs One-Time Migration)
            when (signingCompat) {
                SigningCompatibility.COMPATIBLE -> {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(tpColors.greenSoft)
                            .padding(horizontal = 11.dp, vertical = 6.dp)
                            .testTag("settings_ota_signing_badge"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VerifiedUser,
                            contentDescription = null,
                            tint = tpColors.greenText,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (isId) {
                                "Update Langsung (Data Aman)"
                            } else {
                                "Direct Update (Data Safe)"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = tpColors.greenText
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                SigningCompatibility.MISMATCH_MIGRATION_NEEDED -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(tpColors.amberSoft)
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag("settings_ota_signing_badge"),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = tpColors.amberText,
                            modifier = Modifier
                                .padding(top = 1.dp)
                                .size(16.dp)
                        )
                        Text(
                            text = if (isId) {
                                "Migrasi sertifikat 1x: sinkronkan Cloud Backup dulu, lalu install APK rilis permanen ini agar semua update berikutnya bisa menimpa langsung tanpa uninstall."
                            } else {
                                "One-time signing migration: sync Cloud Backup first, then install this permanent-key APK so all future updates install in-place without uninstalling."
                            },
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 11.sp,
                                lineHeight = 15.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = tpColors.amberText
                            ),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                SigningCompatibility.UNKNOWN -> Unit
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

            // Clean Stacked Apple HIG Action Pills (never cramped or truncated on compact screens)
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (hasUpdate) {
                    // When an update is available, primary CTA is downloading the new Release APK
                    Button(
                        onClick = {
                            haptics.confirm()
                            AppUpdateCheckerEngine.openUpdateUrlInBrowser(context, state.apkDownloadUrl)
                        },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tpColors.blueAccent,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("settings_ota_update_now_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CloudDownload,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (isId) "Update Sekarang" else "Update Now",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Secondary full-width crisp "Check Update" pill
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(CircleShape)
                            .background(tpColors.subtleSurface)
                            .clickable(enabled = !isChecking) {
                                haptics.tap()
                                onCheckForUpdates()
                            }
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .testTag("settings_ota_check_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            if (isChecking) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(15.dp),
                                    strokeWidth = 2.dp,
                                    color = tpColors.blueAccent
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    tint = tpColors.blueAccent,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                            Text(
                                text = "Check Update",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = tpColors.blueAccent
                                ),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                } else {
                    // Default / Up-to-Date state: prominent full-width "Check Update" pill
                    Button(
                        onClick = {
                            haptics.tap()
                            onCheckForUpdates()
                        },
                        enabled = !isChecking,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tpColors.blueAccent,
                            contentColor = Color.White,
                            disabledContainerColor = tpColors.blueSoft,
                            disabledContentColor = tpColors.blueOnSoft
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("settings_ota_check_button")
                    ) {
                        if (isChecking) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = tpColors.blueOnSoft
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Check Update",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    // Secondary full-width pill to re-download the latest Release APK directly
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(CircleShape)
                            .background(tpColors.blueSoft)
                            .clickable {
                                haptics.confirm()
                                AppUpdateCheckerEngine.openUpdateUrlInBrowser(context, state.apkDownloadUrl)
                            }
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .testTag("settings_ota_update_now_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CloudDownload,
                                contentDescription = null,
                                tint = tpColors.blueOnSoft,
                                modifier = Modifier.size(17.dp)
                            )
                            Text(
                                text = if (isId) "Unduh APK Terbaru" else "Download Latest APK",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = tpColors.blueOnSoft
                                ),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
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

            // Directly below "Check Update": Real, Accurate Bullet Points of What's Updated & What's New
            val displayVersion = state.latestRelease?.versionName ?: state.currentVersionName
            val updatedBullets = state.latestRelease?.updatedItems
                ?.takeIf { it.isNotEmpty() }
                ?: defaultUpdatedBullets(isId)
            val newBullets = state.latestRelease?.newItems
                ?.takeIf { it.isNotEmpty() }
                ?: defaultNewBullets(isId)

            Ios3DSubTile(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_ota_whats_updated_panel"),
                cornerRadius = 22.dp,
                containerColor = tpColors.subtleSurface.copy(alpha = if (isDark) 0.72f else 0.94f)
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
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isId) "Apa yang Diperbarui:" else "What's Updated:",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.Bold,
                                color = tpColors.textPrimary
                            )
                        )
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(tpColors.blueSoft)
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "v$displayVersion",
                                style = TabularMonoTextStyle.copy(
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = tpColors.blueOnSoft
                                )
                            )
                        }
                    }

                    // Section 1: Yang Diperbarui (Updated)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        UpdateSectionTag(
                            icon = Icons.Rounded.Tune,
                            label = if (isId) "Yang Diperbarui" else "Updated",
                            tint = tpColors.blueAccent,
                            container = tpColors.blueSoft
                        )
                        updatedBullets.forEach { bullet ->
                            UpdateBulletPointRow(
                                text = bullet,
                                bulletColor = tpColors.blueAccent
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 1.dp)
                            .background(tpColors.hairline)
                    )

                    // Section 2: Yang Baru (What's New)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        UpdateSectionTag(
                            icon = Icons.Rounded.AutoAwesome,
                            label = if (isId) "Yang Baru" else "What's New",
                            tint = tpColors.greenText,
                            container = tpColors.greenSoft
                        )
                        newBullets.forEach { bullet ->
                            UpdateBulletPointRow(
                                text = bullet,
                                bulletColor = tpColors.greenAccent
                            )
                        }
                    }
                }
            }

            val shaNote = state.latestRelease?.apkSha256?.let { " • SHA-256: ${it.take(12)}…" }.orEmpty()
            Text(
                text = if (isId) {
                    "APK Release resmi GitHub dengan signing key konsisten sehingga data lokal & Asisten Makro tetap aman$shaNote."
                } else {
                    "Official GitHub Release APK with consistent signing so local data & Macro Assistant stay intact$shaNote."
                },
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 11.sp,
                    lineHeight = 15.5.sp,
                    color = tpColors.textMuted
                ),
                modifier = Modifier.padding(horizontal = 2.dp)
            )

            // Secondary Row: Rounded Timestamp Pill + Rounded Release Notes Pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val remoteTag = state.latestRelease?.let { rel ->
                    val buildTag = rel.versionCode?.let { " #$it" }.orEmpty()
                    "GitHub v${rel.versionName}$buildTag"
                }
                val checkedText = if (state.lastCheckedEpochMs > 0L) {
                    val fmt = SimpleDateFormat("HH:mm", Locale.US)
                    val timeLabel = fmt.format(Date(state.lastCheckedEpochMs))
                    if (remoteTag != null) {
                        "$remoteTag • $timeLabel"
                    } else if (isId) {
                        "Dicek: $timeLabel"
                    } else {
                        "Checked: $timeLabel"
                    }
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

private fun defaultUpdatedBullets(isId: Boolean): List<String> = if (isId) {
    listOf(
        "Grafik TimesFM kini proporsional tanpa angka bertumpuk di sumbu kanan dengan pilihan horizon 3, 7, dan 14 Hari.",
        "Analisis Risiko & Skenario AI memakai jalur cepat Gemini Flash-Lite agar selesai dalam hitungan detik.",
        "Ukuran Release APK penuh (~26 MB) dengan sertifikat pemasangan konsisten agar langsung menimpa versi lama tanpa konflik.",
        "Tema AMOLED hitam pekat & terang netral dengan aksen biru klasik Apple serta sinkronisasi Asisten Makro otomatis."
    )
} else {
    listOf(
        "Proportional TimesFM fan chart without overlapping right Y-axis labels and clearer 3, 7, and 14 Day horizons.",
        "Fast-path Gemini Flash-Lite Risk & Scenario analysis responding in seconds instead of stalling.",
        "Full signed Release APK (~26 MB) with consistent certificate for seamless in-place updates.",
        "AMOLED black dark & neutral light theme with classic Apple Blue accent and automatic Macro Assistant sync."
    )
}

private fun defaultNewBullets(isId: Boolean): List<String> = if (isId) {
    listOf(
        "Label target q50, Batas Risiko (q10), dan Target Atas (q90) lebih mudah dipahami langsung pada detail aset.",
        "Langsung masuk aplikasi & halaman saham tanpa popup penjelasan awal serta tombol Check Update lebih rapi.",
        "Verifikasi integritas SHA-256 pada rilis GitHub serta pemulihan otomatis anti-crash."
    )
} else {
    listOf(
        "Clearer q50 target, Risk Floor (q10), and Upside Target (q90) labels directly on the asset forecast card.",
        "Instant start with zero onboarding or stock explanation popups plus a cleaner Check Update button.",
        "SHA-256 release integrity metadata and improved automatic self-healing stability."
    )
}

@Composable
private fun UpdateSectionTag(
    icon: ImageVector,
    label: String,
    tint: Color,
    container: Color
) {
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(container)
            .padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(13.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                color = tint
            )
        )
    }
}

@Composable
private fun UpdateBulletPointRow(
    text: String,
    bulletColor: Color
) {
    val tpColors = TradePulseTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .padding(top = 6.dp)
                .size(5.dp)
                .clip(CircleShape)
                .background(bulletColor)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = 11.sp,
                lineHeight = 15.5.sp,
                color = tpColors.textSecondary
            ),
            modifier = Modifier.weight(1f)
        )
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
