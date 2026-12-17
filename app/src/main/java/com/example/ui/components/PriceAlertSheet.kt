package com.example.ui.components

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.PriceAlertRule
import com.example.data.PriceAlertType
import com.example.data.ResolvedAsset
import com.example.domain.TechnicalAnalysisResult
import com.example.ui.theme.AppleAmber
import com.example.ui.theme.AppleGreen
import com.example.ui.theme.AppleRed
import com.example.ui.theme.AppleSystemBlue
import com.example.ui.theme.TabularMonoTextStyle
import com.example.ui.theme.TradePulseTheme
import com.example.util.AppLanguage
import com.example.worker.PriceAlertNotificationHelper
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PriceAlertBottomSheet(
    asset: ResolvedAsset,
    livePrice: Double?,
    analysis: TechnicalAnalysisResult?,
    alertsForAsset: List<PriceAlertRule>,
    language: AppLanguage,
    onDismiss: () -> Unit,
    onAddAlert: (PriceAlertType, Double, String?) -> Unit,
    onToggleAlert: (String, Boolean) -> Unit,
    onDeleteAlert: (String) -> Unit,
    onRunImmediateCheck: () -> Unit
) {
    val context = LocalContext.current
    val tpColors = TradePulseTheme.colors
    val isId = language == AppLanguage.ID
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var hasNotifPermission by remember {
        mutableStateOf(PriceAlertNotificationHelper.hasNotificationPermission(context))
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted
    }

    var selectedType by remember { mutableStateOf(PriceAlertType.PRICE_ABOVE) }
    var thresholdText by remember(livePrice) {
        val defaultVal = analysis?.tradingPlan?.tp1
            ?: livePrice?.let { it * 1.03 }
            ?: 100.0
        mutableStateOf(formatThresholdInput(defaultVal))
    }
    var noteText by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = tpColors.surfaceElevated
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .testTag("price_alert_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(tpColors.blueSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            tint = tpColors.blueAccent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column {
                        Text(
                            text = if (isId) "Price Alert ${asset.symbol}" else "${asset.symbol} Price Alerts",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = tpColors.textPrimary
                            )
                        )
                        Text(
                            text = if (isId) "Dipantau otomatis WorkManager tiap 15 menit" else "Monitored in background via WorkManager",
                            style = MaterialTheme.typography.labelSmall.copy(color = tpColors.textMuted)
                        )
                    }
                }
            }

            // Android 13+ POST_NOTIFICATIONS permission banner if not granted
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPermission) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = AppleAmber.copy(alpha = 0.14f),
                    border = BorderStroke(0.8.dp, AppleAmber.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.NotificationsOff,
                                contentDescription = null,
                                tint = AppleAmber,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (isId) "Aktifkan izin notifikasi agar peringatan muncul saat aplikasi ditutup."
                                else "Enable notification permission to receive alerts while the app is closed.",
                                style = MaterialTheme.typography.bodySmall.copy(color = tpColors.textPrimary)
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        LiquidGlassButton(
                            onClick = {
                                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            },
                            isOutlined = true,
                            accentColor = AppleAmber,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("alert_request_permission_button")
                        ) {
                            Text(
                                text = if (isId) "Izinkan" else "Allow",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            // Quick Technical Presets (S/R, RSI 70/30, Volume 2x)
            Text(
                text = if (isId) "Preset Cepat Teknikal" else "Quick Technical Presets",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Bold,
                    color = tpColors.textSecondary
                )
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val resTarget = analysis?.tradingPlan?.tp1 ?: livePrice?.let { it * 1.03 }
                if (resTarget != null && resTarget > 0.0) {
                    AlertPresetChip(
                        label = if (isId) "Resistance (${formatThresholdInput(resTarget)})" else "Resistance (${formatThresholdInput(resTarget)})",
                        onClick = {
                            selectedType = PriceAlertType.PRICE_ABOVE
                            thresholdText = formatThresholdInput(resTarget)
                            noteText = "Breakout Resistance"
                        }
                    )
                }
                val supTarget = analysis?.tradingPlan?.stopLoss ?: livePrice?.let { it * 0.97 }
                if (supTarget != null && supTarget > 0.0) {
                    AlertPresetChip(
                        label = if (isId) "Support (${formatThresholdInput(supTarget)})" else "Support (${formatThresholdInput(supTarget)})",
                        onClick = {
                            selectedType = PriceAlertType.PRICE_BELOW
                            thresholdText = formatThresholdInput(supTarget)
                            noteText = "Breakdown Support"
                        }
                    )
                }
                AlertPresetChip(
                    label = "RSI >= 70",
                    onClick = {
                        selectedType = PriceAlertType.RSI_OVERBOUGHT
                        thresholdText = "70"
                        noteText = "RSI Overbought"
                    }
                )
                AlertPresetChip(
                    label = "RSI <= 30",
                    onClick = {
                        selectedType = PriceAlertType.RSI_OVERSOLD
                        thresholdText = "30"
                        noteText = "RSI Oversold"
                    }
                )
                AlertPresetChip(
                    label = "Vol >= 2.0x",
                    onClick = {
                        selectedType = PriceAlertType.VOLUME_BREAKOUT
                        thresholdText = "2.0"
                        noteText = "Volume Breakout"
                    }
                )
            }

            // Alert Type Selector
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PriceAlertType.entries.forEach { type ->
                    val isSel = selectedType == type
                    Surface(
                        shape = CircleShape,
                        color = if (isSel) AppleSystemBlue.copy(alpha = 0.16f) else tpColors.surfaceWell,
                        border = BorderStroke(
                            width = if (isSel) 1.dp else 0.75.dp,
                            color = if (isSel) AppleSystemBlue else tpColors.hairline
                        ),
                        modifier = Modifier
                            .testTag("alert_type_${type.name.lowercase()}")
                            .clickable {
                                selectedType = type
                                thresholdText = when (type) {
                                    PriceAlertType.PRICE_ABOVE -> formatThresholdInput((livePrice ?: 100.0) * 1.03)
                                    PriceAlertType.PRICE_BELOW -> formatThresholdInput((livePrice ?: 100.0) * 0.97)
                                    PriceAlertType.RSI_OVERBOUGHT -> "70"
                                    PriceAlertType.RSI_OVERSOLD -> "30"
                                    PriceAlertType.VOLUME_BREAKOUT -> "2.0"
                                }
                            }
                    ) {
                        Text(
                            text = when (type) {
                                PriceAlertType.PRICE_ABOVE -> if (isId) "Harga >=" else "Price >="
                                PriceAlertType.PRICE_BELOW -> if (isId) "Harga <=" else "Price <="
                                PriceAlertType.RSI_OVERBOUGHT -> "RSI >="
                                PriceAlertType.RSI_OVERSOLD -> "RSI <="
                                PriceAlertType.VOLUME_BREAKOUT -> "Vol (x)"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSel) AppleSystemBlue else tpColors.textSecondary
                            ),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            OutlinedTextField(
                value = thresholdText,
                onValueChange = {
                    thresholdText = it
                    errorText = null
                },
                label = {
                    Text(
                        when (selectedType) {
                            PriceAlertType.PRICE_ABOVE, PriceAlertType.PRICE_BELOW ->
                                if (isId) "Target Harga (${asset.symbol})" else "Target Price (${asset.symbol})"
                            PriceAlertType.RSI_OVERBOUGHT, PriceAlertType.RSI_OVERSOLD ->
                                if (isId) "Ambang RSI (1-99)" else "RSI Threshold (1-99)"
                            PriceAlertType.VOLUME_BREAKOUT ->
                                if (isId) "Kelipatan Volume (mis. 2.0)" else "Volume Multiplier (e.g. 2.0)"
                        }
                    )
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("alert_threshold_input")
            )

            OutlinedTextField(
                value = noteText,
                onValueChange = { noteText = it.take(120) },
                label = { Text(if (isId) "Catatan opsional" else "Optional note") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("alert_note_input")
            )

            errorText?.let { err ->
                Text(
                    text = err,
                    style = MaterialTheme.typography.labelSmall.copy(color = AppleRed)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LiquidGlassButton(
                    onClick = {
                        val parsed = thresholdText.replace(",", ".").toDoubleOrNull()
                        if (parsed == null || !parsed.isFinite() || parsed <= 0.0) {
                            errorText = if (isId) "Masukkan angka valid > 0." else "Enter a valid number > 0."
                            return@LiquidGlassButton
                        }
                        if ((selectedType == PriceAlertType.RSI_OVERBOUGHT || selectedType == PriceAlertType.RSI_OVERSOLD) &&
                            (parsed < 5.0 || parsed > 95.0)
                        ) {
                            errorText = if (isId) "Ambang RSI harus di antara 5 dan 95." else "RSI threshold must be between 5 and 95."
                            return@LiquidGlassButton
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPermission) {
                            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        onAddAlert(selectedType, parsed, noteText.trim().takeIf { it.isNotEmpty() })
                        noteText = ""
                    },
                    accentColor = tpColors.blueAccent,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("alert_save_button")
                ) {
                    Text(
                        text = if (isId) "Simpan Alert" else "Save Alert",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        softWrap = false
                    )
                }

                LiquidGlassButton(
                    onClick = onRunImmediateCheck,
                    isOutlined = true,
                    accentColor = tpColors.blueAccent,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier.testTag("alert_check_now_button")
                ) {
                    Text(
                        text = if (isId) "Cek Sekarang" else "Check Now",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            if (alertsForAsset.isNotEmpty()) {
                HorizontalDivider(color = tpColors.hairline)
                Text(
                    text = if (isId) "Alert Aktif (${alertsForAsset.size})" else "Active Alerts (${alertsForAsset.size})",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Bold,
                        color = tpColors.textPrimary
                    )
                )
                alertsForAsset.forEach { alert ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = tpColors.surfaceWell,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${if (isId) alert.alertTypeEnum().labelId else alert.alertTypeEnum().labelEn}: ${formatThresholdInput(alert.threshold)}",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = tpColors.textPrimary
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = buildString {
                                        if (!alert.note.isNullOrBlank()) append("${alert.note} • ")
                                        append(if (isId) "Terpicu ${alert.triggeredCount}x" else "Triggered ${alert.triggeredCount}x")
                                    },
                                    style = TabularMonoTextStyle.copy(
                                        fontSize = 10.5.sp,
                                        color = tpColors.textMuted
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            AppleLiquidGlassSwitch(
                                checked = alert.enabled,
                                onCheckedChange = { onToggleAlert(alert.id, it) },
                                isDark = tpColors.isDark
                            )
                            IconButton(
                                onClick = { onDeleteAlert(alert.id) }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = if (isId) "Hapus alert" else "Delete alert",
                                    tint = AppleRed
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun AlertPresetChip(
    label: String,
    onClick: () -> Unit
) {
    val tpColors = TradePulseTheme.colors
    Surface(
        shape = CircleShape,
        color = tpColors.blueSoft,
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            style = TabularMonoTextStyle.copy(
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = tpColors.blueOnSoft
            ),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}

private fun formatThresholdInput(v: Double): String {
    if (!v.isFinite()) return "0"
    return when {
        v >= 1000.0 -> String.format(Locale.US, "%.2f", v)
        v >= 10.0 -> String.format(Locale.US, "%.2f", v)
        else -> String.format(Locale.US, "%.4f", v)
    }
}
