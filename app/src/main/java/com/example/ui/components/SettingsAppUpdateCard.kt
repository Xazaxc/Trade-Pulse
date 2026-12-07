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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SystemUpdate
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
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = if (isId) {
                "PEMBARUAN APLIKASI • OTA INTERNET"
            } else {
                "APP UPDATES • OVER-THE-AIR (OTA)"
            },
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.6.sp,
                color = tpColors.textMuted
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 6.dp)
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

    AppleInsetGroupedCard(
        cornerRadius = ConcentricTokens.CardRadius,
        elevation = 4.dp,
        ambientTint = if (hasUpdate) tpColors.blueAccent else null,
        modifier = Modifier.testTag("settings_ota_update_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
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
                        .background(
                            brush = Brush.linearGradient(
                                colors = if (hasUpdate) {
                                    listOf(tpColors.blueAccent, Color(0xFF0051B3))
                                } else {
                                    listOf(tpColors.blueSoft, tpColors.subtleSurface)
                                }
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (isChecking) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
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
                            contentDescription = if (isId) "Status Pembaruan OTA" else "OTA Update Status",
                            tint = when {
                                hasUpdate -> Color.White
                                state.status == AppUpdateStatus.UP_TO_DATE -> tpColors.greenText
                                else -> tpColors.blueAccent
                            },
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = if (isId) "Update Lewat Internet (Tanpa USB)" else "Internet OTA Updates (No USB)",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Bold,
                            color = tpColors.textPrimary
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "v${state.currentVersionName} • Build #${state.currentVersionCode}",
                        style = TabularMonoTextStyle.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = tpColors.textMuted
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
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
                        "OTA"
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(badgeBg)
                        .padding(horizontal = 9.dp, vertical = 4.dp)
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

            if (hasUpdate && state.latestRelease != null) {
                val release = state.latestRelease
                Ios3DSubTile(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = ConcentricTokens.TileRadius,
                    containerColor = tpColors.blueSoft.copy(alpha = if (tpColors.isDark) 0.35f else 0.72f)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val buildSuffix = release.versionCode?.let { " (Build #$it)" }.orEmpty()
                        Text(
                            text = if (isId) {
                                "Versi baru tersedia: v${release.versionName}$buildSuffix"
                            } else {
                                "New version ready: v${release.versionName}$buildSuffix"
                            },
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = tpColors.blueOnSoft
                            )
                        )
                        if (release.changelog.isNotBlank()) {
                            Text(
                                text = release.changelog,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 11.5.sp,
                                    lineHeight = 16.sp,
                                    color = tpColors.textSecondary
                                ),
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            if (state.status == AppUpdateStatus.ERROR && !state.errorMessage.isNullOrBlank()) {
                Text(
                    text = state.errorMessage,
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = tpColors.amberText,
                        fontWeight = FontWeight.Medium
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            val helperCopy = if (isId) {
                "Ketuk Update Sekarang untuk mengunduh APK bertanda tangan resmi langsung lewat browser HP Anda—tanpa kabel USB dan data lokal tetap aman."
            } else {
                "Tap Update Now to download the signed APK directly in your phone's browser—no USB cable needed and local data stays intact."
            }
            Text(
                text = helperCopy,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 11.sp,
                    lineHeight = 15.5.sp,
                    color = tpColors.textMuted
                )
            )

            // Primary Action Row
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
                        containerColor = if (hasUpdate) AppleSystemBlue else tpColors.blueSoft,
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

            // Secondary row: Release Notes link + last checked timestamp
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
                Text(
                    text = checkedText,
                    style = TabularMonoTextStyle.copy(
                        fontSize = 10.sp,
                        color = tpColors.textSubtle
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable {
                            haptics.tap()
                            AppUpdateCheckerEngine.openUpdateUrlInBrowser(context, state.releasePageUrl)
                        }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .testTag("settings_ota_open_release_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = if (isId) "Catatan Rilis" else "Release Notes",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = tpColors.blueAccent
                        )
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        tint = tpColors.blueAccent,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }
    }
}

/**
 * Sleek dismissible Apple HIG Liquid Glass banner displayed automatically when a newer OTA
 * release is published on GitHub Releases, giving 1-tap access without USB debugging.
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
            shape = RoundedCornerShape(22.dp),
            cornerRadius = 22.dp,
            elevation = 8.dp,
            tintColor = tpColors.blueAccent,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("ota_update_floating_banner")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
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
                        text = if (isId) "Unduh langsung via internet (tanpa USB)" else "Download over internet (no USB)",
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
                        .background(AppleSystemBlue)
                        .clickable {
                            haptics.confirm()
                            AppUpdateCheckerEngine.openUpdateUrlInBrowser(context, state.apkDownloadUrl)
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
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
