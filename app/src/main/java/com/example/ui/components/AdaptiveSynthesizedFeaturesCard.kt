package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.MarketAssetSnapshot
import com.example.data.ResolvedAsset
import com.example.data.SymbolResolver
import com.example.domain.GoldPortfolioSummary
import com.example.domain.AdaptiveUxLayoutBlueprint
import com.example.domain.AutonomousFeatureSynthesizerEngine
import com.example.domain.SynthesizedFeatureModule
import com.example.domain.SynthesizedFeatureType
import com.example.domain.SynthesizedQuickAction
import com.example.domain.UiScreenRole
import com.example.ui.theme.TabularMonoTextStyle
import com.example.ui.theme.TradePulseTheme
import com.example.util.AppLanguage
import com.example.util.DisplayCurrency
import com.example.util.PriceFormatter
import com.example.util.rememberTactileHaptics
import com.example.viewmodel.MarketCategoryFilter
import java.util.Locale

/**
 * Apple HIG Adaptive Feature Studio rendered on the home Markets feed.
 * Renders real interactive features dynamically synthesized by [AutonomousFeatureSynthesizerEngine]
 * from the user's stock interactions, session cadence, and tap frequency.
 */
@Composable
fun AdaptiveSynthesizedFeaturesCard(
    blueprint: AdaptiveUxLayoutBlueprint,
    snapshots: Map<String, MarketAssetSnapshot>,
    goldSummary: GoldPortfolioSummary?,
    currency: DisplayCurrency,
    usdToIdrRate: Double,
    language: AppLanguage,
    onSelectAsset: (ResolvedAsset) -> Unit,
    onSelectCategoryFilter: (MarketCategoryFilter) -> Unit,
    onOpenPortfolioSubTab: (Int?) -> Unit,
    onOpenCalculator: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isId = language == AppLanguage.ID
    val haptics = rememberTactileHaptics()
    val tpColors = TradePulseTheme.colors
    val appleColors = TradePulseTheme.appleColors
    val uiSelfHeal = TradePulseTheme.uiSelfHeal
    val textScale = uiSelfHeal.effectiveTextScale("adaptive_feature_studio")
    var showInsightsDrawer by remember { mutableStateOf(false) }

    val accent = appleColors.systemBlue
    val features = blueprint.synthesizedFeatures
    val primaryDock = features.firstOrNull { it.type == SynthesizedFeatureType.PERSONAL_ACTION_DOCK }
    val secondaryModules = features.filter { it.type != SynthesizedFeatureType.PERSONAL_ACTION_DOCK }.take(2)

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = tpColors.cardBg,
        border = BorderStroke(0.75.dp, accent.copy(alpha = if (tpColors.isDark) 0.34f else 0.22f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("adaptive_synthesized_features_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header Row: Persona Badge + Expand Insights + Instant Rebuild
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .uiSelfHealProbe(
                        screenId = "adaptive_feature_studio",
                        nodeId = "header_row",
                        groupId = "adaptive_header",
                        rowBaselineGroup = "adaptive_header_row",
                        role = UiScreenRole.DATA_DENSE_FEED
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = if (tpColors.isDark) 0.20f else 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (isId) "Fitur Otomatis Untuk Anda" else "Auto-Built For You",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = (13.5f * textScale).sp,
                                color = tpColors.textPrimary
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            onTextLayout = {
                                reportSelfHealTextLayout(
                                    screenId = "adaptive_feature_studio",
                                    nodeId = "studio_title",
                                    role = UiScreenRole.DATA_DENSE_FEED,
                                    maxLines = 1,
                                    result = it
                                )
                            }
                        )
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = accent.copy(alpha = if (tpColors.isDark) 0.22f else 0.11f)
                        ) {
                            Text(
                                text = "Gen #${blueprint.rebuildGeneration.coerceAtLeast(1)}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = (9.5f * textScale).sp,
                                    fontWeight = FontWeight.Bold,
                                    color = accent
                                ),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                maxLines = 1
                            )
                        }
                    }
                    Text(
                        text = if (isId) {
                            "${blueprint.persona.titleId} • ${blueprint.personaConfidencePct}% cocok • ${blueprint.totalInteractionsCollected} pola"
                        } else {
                            "${blueprint.persona.titleEn} • ${blueprint.personaConfidencePct}% match • ${blueprint.totalInteractionsCollected} signals"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = (10.5f * textScale).sp,
                            color = tpColors.textSecondary
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = {
                        haptics.tap()
                        showInsightsDrawer = !showInsightsDrawer
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("adaptive_studio_toggle_insights")
                ) {
                    Icon(
                        imageVector = if (showInsightsDrawer) Icons.Rounded.ExpandLess else Icons.Rounded.Tune,
                        contentDescription = if (isId) "Kelola fitur adaptif" else "Manage adaptive features",
                        tint = accent,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }

            // 1. Dynamic Quick-Launch Shortcut Chips (synthesized from top tapped buttons & stocks)
            if (primaryDock != null && primaryDock.quickActions.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    primaryDock.quickActions.forEach { qa ->
                        QuickActionPillChip(
                            action = qa,
                            language = language,
                            textScale = textScale,
                            onClick = {
                                haptics.tap()
                                executeSynthesizedQuickAction(
                                    action = qa,
                                    onSelectAsset = onSelectAsset,
                                    onSelectCategoryFilter = onSelectCategoryFilter,
                                    onOpenPortfolioSubTab = onOpenPortfolioSubTab,
                                    onOpenCalculator = onOpenCalculator
                                )
                            }
                        )
                    }
                }
            }

            // 2. Dynamically Synthesized Functional Modules (up to 2 compact live cards)
            secondaryModules.forEach { module ->
                SynthesizedFeatureModuleTile(
                    module = module,
                    snapshots = snapshots,
                    goldSummary = goldSummary,
                    currency = currency,
                    usdToIdrRate = usdToIdrRate,
                    language = language,
                    textScale = textScale,
                    onSelectAsset = onSelectAsset,
                    onSelectCategoryFilter = onSelectCategoryFilter,
                    onOpenPortfolioSubTab = onOpenPortfolioSubTab,
                    onOpenCalculator = onOpenCalculator,
                    onPin = {
                        haptics.tap()
                        AutonomousFeatureSynthesizerEngine.togglePinSynthesizedFeature(
                            context,
                            module.featureId,
                            language
                        )
                    },
                    onDismiss = {
                        haptics.tap()
                        AutonomousFeatureSynthesizerEngine.dismissSynthesizedFeature(
                            context,
                            module.featureId,
                            language
                        )
                    }
                )
            }

            // 3. Expandable Behavioral Intelligence & Rebuild Controls
            AnimatedVisibility(
                visible = showInsightsDrawer,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = tpColors.subtleSurface,
                    border = BorderStroke(0.5.dp, tpColors.hairline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = if (isId) {
                                "Analisis Perilaku Pengguna (Otomatis & Lokal)"
                            } else {
                                "On-Device User Behavior Analytics"
                            },
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = tpColors.textPrimary
                            )
                        )
                        Text(
                            text = if (isId) {
                                "Ritme: ${blueprint.dominantUsageWindowId} • Kepadatan: ${blueprint.densityPreset.labelId} • Timeframe favorit: ${blueprint.preferredChartTimeframe} • Sesi: ${blueprint.totalSessionsObserved}"
                            } else {
                                "Rhythm: ${blueprint.dominantUsageWindowEn} • Density: ${blueprint.densityPreset.labelEn} • Favorite TF: ${blueprint.preferredChartTimeframe} • Sessions: ${blueprint.totalSessionsObserved}"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                color = tpColors.textSecondary
                            )
                        )

                        if (blueprint.topTapActions.isNotEmpty()) {
                            val topTapsSummary = blueprint.topTapActions.take(3).joinToString(" · ") {
                                "${if (isId) it.labelId else it.labelEn} (${it.tapCount}x)"
                            }
                            Text(
                                text = (if (isId) "Paling sering diketuk: " else "Most tapped: ") + topTapsSummary,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.5.sp,
                                    color = tpColors.textMuted
                                ),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isId) "Bangun Fitur & UX Otomatis" else "Auto-Build Features & UX",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        color = tpColors.textPrimary
                                    )
                                )
                                Text(
                                    text = if (isId) {
                                        "Aktif merakit ulang fitur setiap Anda keluar aplikasi"
                                    } else {
                                        "Rebuilds personalized features automatically on app exit"
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        color = tpColors.textMuted
                                    )
                                )
                            }
                            AppleLiquidGlassSwitch(
                                checked = blueprint.autoAdaptationEnabled,
                                onCheckedChange = { enabled ->
                                    haptics.tap()
                                    AutonomousFeatureSynthesizerEngine.setAutoAdaptationEnabled(context, enabled)
                                },
                                isDark = tpColors.isDark,
                                modifier = Modifier.testTag("adaptive_auto_toggle")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = accent,
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable {
                                        haptics.tap()
                                        AutonomousFeatureSynthesizerEngine.rebuildAndPersistSync(
                                            context = context,
                                            language = language,
                                            triggerReason = "UserInstantRebuild"
                                        )
                                    }
                                    .testTag("adaptive_rebuild_now_button")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (isId) "Bangun Ulang Sekarang" else "Rebuild Features Now",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        ),
                                        maxLines = 1
                                    )
                                }
                            }

                            if (blueprint.dismissedFeatureIds.isNotEmpty()) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = tpColors.cardBg,
                                    border = BorderStroke(0.75.dp, tpColors.hairline),
                                    modifier = Modifier
                                        .clickable {
                                            haptics.tap()
                                            AutonomousFeatureSynthesizerEngine.restoreAllDismissedFeatures(
                                                context,
                                                language
                                            )
                                        }
                                        .testTag("adaptive_restore_dismissed_button")
                                ) {
                                    Text(
                                        text = if (isId) "Pulihkan" else "Restore",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            color = tpColors.textPrimary
                                        ),
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickActionPillChip(
    action: SynthesizedQuickAction,
    language: AppLanguage,
    textScale: Float,
    onClick: () -> Unit
) {
    val isId = language == AppLanguage.ID
    val tpColors = TradePulseTheme.colors
    val accent = TradePulseTheme.appleColors.systemBlue
    val icon: ImageVector = when {
        action.targetSymbol != null -> Icons.Rounded.ShowChart
        action.targetPortfolioSubTab == 2 -> Icons.Rounded.WorkspacePremium
        action.targetTab == "CALCULATOR" -> Icons.Rounded.Calculate
        else -> Icons.Rounded.Bolt
    }

    Surface(
        shape = RoundedCornerShape(50),
        color = accent.copy(alpha = if (tpColors.isDark) 0.16f else 0.09f),
        border = BorderStroke(0.75.dp, accent.copy(alpha = 0.28f)),
        modifier = Modifier
            .clickable(onClick = onClick)
            .testTag("adaptive_quick_action_${action.actionId}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = if (isId) action.labelId else action.labelEn,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = (11.5f * textScale).sp,
                    color = tpColors.textPrimary
                ),
                maxLines = 1
            )
            if (action.tapEvidenceCount > 0) {
                Text(
                    text = "${action.tapEvidenceCount}x",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = (9.5f * textScale).sp,
                        color = accent,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
        }
    }
}

@Composable
private fun SynthesizedFeatureModuleTile(
    module: SynthesizedFeatureModule,
    snapshots: Map<String, MarketAssetSnapshot>,
    goldSummary: GoldPortfolioSummary?,
    currency: DisplayCurrency,
    usdToIdrRate: Double,
    language: AppLanguage,
    textScale: Float,
    onSelectAsset: (ResolvedAsset) -> Unit,
    onSelectCategoryFilter: (MarketCategoryFilter) -> Unit,
    onOpenPortfolioSubTab: (Int?) -> Unit,
    onOpenCalculator: () -> Unit,
    onPin: () -> Unit,
    onDismiss: () -> Unit
) {
    val isId = language == AppLanguage.ID
    val tpColors = TradePulseTheme.colors
    val appleColors = TradePulseTheme.appleColors

    val moduleAccent = when (module.type) {
        SynthesizedFeatureType.FAVORITE_STOCKS_LIVE_RADAR -> appleColors.systemGreen
        SynthesizedFeatureType.GOLD_ANTAM_PULSE_CARD -> tpColors.amberAccent
        SynthesizedFeatureType.SMART_RISK_PREFILL_WIDGET -> appleColors.systemIndigo
        SynthesizedFeatureType.PROJECTION_FAST_TRACK_CARD -> appleColors.systemBlue
        else -> appleColors.systemTeal
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = tpColors.subtleSurface,
        border = BorderStroke(0.6.dp, moduleAccent.copy(alpha = if (tpColors.isDark) 0.28f else 0.18f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("synthesized_module_${module.featureId}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isId) module.titleId else module.titleEn,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = (12.5f * textScale).sp,
                            color = tpColors.textPrimary
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (isId) module.rationaleId else module.rationaleEn,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = (10f * textScale).sp,
                            color = tpColors.textMuted
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = onPin,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PushPin,
                        contentDescription = if (isId) "Sematkan fitur" else "Pin feature",
                        tint = if (module.isPinned) moduleAccent else tpColors.textMuted,
                        modifier = Modifier.size(15.dp)
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = if (isId) "Sembunyikan fitur" else "Dismiss feature",
                        tint = tpColors.textMuted,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }

            when (module.type) {
                SynthesizedFeatureType.FAVORITE_STOCKS_LIVE_RADAR -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        module.targetSymbols.forEach { tvSym ->
                            val resolved = remember(tvSym) { resolveAssetByTvSymbol(tvSym) }
                            val snap = snapshots[tvSym]
                            val pct = snap?.changePercent ?: 0.0
                            val up = pct >= 0.0
                            val deltaColor = if (up) tpColors.greenText else tpColors.redText
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = tpColors.cardBg,
                                border = BorderStroke(0.5.dp, tpColors.hairline),
                                modifier = Modifier.clickable { onSelectAsset(resolved) }
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = resolved.symbol,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.Bold,
                                            color = tpColors.textPrimary
                                        )
                                    )
                                    Text(
                                        text = if (snap != null && snap.lastPrice > 0.0) {
                                            formatCompactAssetPrice(
                                                price = snap.lastPrice,
                                                asset = resolved,
                                                currency = currency,
                                                usdToIdrRate = usdToIdrRate
                                            )
                                        } else {
                                            if (isId) "Buka" else "Open"
                                        },
                                        style = TabularMonoTextStyle.copy(
                                            fontSize = 11.sp,
                                            color = tpColors.textSecondary
                                        )
                                    )
                                    Text(
                                        text = String.format(Locale.US, "%+.2f%%", pct),
                                        style = TabularMonoTextStyle.copy(
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = deltaColor
                                        )
                                    )
                                }
                            }
                        }
                    }
                }

                SynthesizedFeatureType.GOLD_ANTAM_PULSE_CARD -> {
                    val spotPerGram = goldSummary?.pricingFeed?.digitalSpotPerGramIdr ?: 0.0
                    val antamBuyback = goldSummary?.pricingFeed?.antamBuybackPerGramIdr ?: 0.0
                    val totalGrams = goldSummary?.totalGrams ?: 0.0
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenPortfolioSubTab(5) },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (spotPerGram > 0.0) {
                                    if (isId) {
                                        "Spot XAU/gr: ${PriceFormatter.formatIdr(spotPerGram, compact = false)}"
                                    } else {
                                        "Spot XAU/g: ${PriceFormatter.formatIdr(spotPerGram, compact = false)}"
                                    }
                                } else {
                                    if (isId) "Buka Pelacak Emas Digital & Antam" else "Open Digital & Antam Gold Tracker"
                                },
                                style = TabularMonoTextStyle.copy(
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = tpColors.textPrimary
                                )
                            )
                            Text(
                                text = if (antamBuyback > 0.0) {
                                    if (isId) {
                                        "Antam Buyback: ${PriceFormatter.formatIdr(antamBuyback, compact = false)} • Total ${String.format(Locale.US, "%.2f", totalGrams)} gr"
                                    } else {
                                        "Antam Buyback: ${PriceFormatter.formatIdr(antamBuyback, compact = false)} • ${String.format(Locale.US, "%.2f", totalGrams)} g"
                                    }
                                } else {
                                    if (isId) "Pantau harga aplikasi Emas Digital & buyback resmi Logam Mulia" else "Track digital gold app prices & official Antam buyback"
                                },
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.5.sp,
                                    color = tpColors.textSecondary
                                )
                            )
                        }
                        AppleChevronRightIcon(tint = moduleAccent)
                    }
                }

                SynthesizedFeatureType.SMART_RISK_PREFILL_WIDGET -> {
                    val tvSym = module.targetSymbols.firstOrNull()
                    val resolved = tvSym?.let { resolveAssetByTvSymbol(it) }
                    val snap = tvSym?.let { snapshots[it] }
                    val livePrice = snap?.lastPrice?.takeIf { it > 0.0 }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenCalculator() },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (resolved != null && livePrice != null) {
                                    val slEst = livePrice * 0.97
                                    val tpEst = livePrice * 1.06
                                    val slFmt = formatCompactAssetPrice(slEst, resolved, currency, usdToIdrRate)
                                    val tpFmt = formatCompactAssetPrice(tpEst, resolved, currency, usdToIdrRate)
                                    "${resolved.symbol}: SL -3% ($slFmt) • TP +6% ($tpFmt)"
                                } else {
                                    if (isId) {
                                        "Buka Kalkulator Risiko 1% / 2% & R:R 1:2 instan"
                                    } else {
                                        "Open instant 1% / 2% Risk & 1:2 R:R Calculator"
                                    }
                                },
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = tpColors.textPrimary
                                ),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        AppleChevronRightIcon(tint = moduleAccent)
                    }
                }

                SynthesizedFeatureType.PROJECTION_FAST_TRACK_CARD -> {
                    val tvSym = module.targetSymbols.firstOrNull()
                    val resolved = remember(tvSym) {
                        tvSym?.let { resolveAssetByTvSymbol(it) }
                            ?: SymbolResolver.POPULAR_ASSETS_INDEX.first()
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectAsset(resolved) },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (isId) {
                                "Lanjut analisis ${resolved.symbol} di Timeframe ${module.preferredTimeframe} & Proyeksi Candle"
                            } else {
                                "Resume ${resolved.symbol} on ${module.preferredTimeframe} Chart & Candle Projection"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = tpColors.textPrimary
                            ),
                            modifier = Modifier.weight(1f),
                            maxLines = 2
                        )
                        AppleChevronRightIcon(tint = moduleAccent)
                    }
                }

                SynthesizedFeatureType.CADENCE_SMART_BRIEFING -> {
                    val filterEnum = runCatching {
                        MarketCategoryFilter.valueOf(module.recommendedFilter)
                    }.getOrDefault(MarketCategoryFilter.ALL)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectCategoryFilter(filterEnum) },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Schedule,
                                contentDescription = null,
                                tint = moduleAccent,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (isId) {
                                    "Ketuk untuk aktifkan fokus filter ${filterEnum.labelId}"
                                } else {
                                    "Tap to activate ${filterEnum.labelEn} focus filter"
                                },
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.sp,
                                    color = tpColors.textPrimary
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        AppleChevronRightIcon(tint = moduleAccent)
                    }
                }

                SynthesizedFeatureType.PERSONAL_ACTION_DOCK -> Unit
            }
        }
    }
}

private fun executeSynthesizedQuickAction(
    action: SynthesizedQuickAction,
    onSelectAsset: (ResolvedAsset) -> Unit,
    onSelectCategoryFilter: (MarketCategoryFilter) -> Unit,
    onOpenPortfolioSubTab: (Int?) -> Unit,
    onOpenCalculator: () -> Unit
) {
    when {
        !action.targetSymbol.isNullOrBlank() -> {
            onSelectAsset(resolveAssetByTvSymbol(action.targetSymbol))
        }
        !action.targetFilter.isNullOrBlank() -> {
            val filter = runCatching {
                MarketCategoryFilter.valueOf(action.targetFilter)
            }.getOrDefault(MarketCategoryFilter.ALL)
            onSelectCategoryFilter(filter)
        }
        action.targetTab == "PORTFOLIO" -> {
            onOpenPortfolioSubTab(action.targetPortfolioSubTab)
        }
        action.targetTab == "CALCULATOR" -> {
            onOpenCalculator()
        }
    }
}

private fun resolveAssetByTvSymbol(tvSymbol: String): ResolvedAsset {
    return SymbolResolver.POPULAR_ASSETS_INDEX.firstOrNull {
        it.tvSymbol.equals(tvSymbol, ignoreCase = true) ||
            it.symbol.equals(tvSymbol, ignoreCase = true)
    } ?: SymbolResolver.resolveAssetSymbol(tvSymbol.substringAfter(":"))
}

private fun formatCompactAssetPrice(
    price: Double,
    asset: ResolvedAsset,
    currency: DisplayCurrency,
    usdToIdrRate: Double
): String {
    return PriceFormatter.formatPriceDisplay(
        price = price,
        isIdxStock = asset.category == com.example.data.AssetCategory.IDX_STOCK,
        isIndex = asset.category == com.example.data.AssetCategory.INDEX,
        isUsdIdr = asset.symbol.equals("USDIDR", ignoreCase = true),
        currency = currency,
        usdToIdrRate = usdToIdrRate,
        compact = true,
        isGoldSpot = asset.symbol.equals("XAUUSD", ignoreCase = true)
    )
}
