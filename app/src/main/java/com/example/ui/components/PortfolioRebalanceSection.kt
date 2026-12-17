package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Balance
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.MarketAssetSnapshot
import com.example.data.PortfolioHolding
import com.example.data.ResolvedAsset
import com.example.domain.PortfolioRebalancePlan
import com.example.domain.PortfolioRebalancingEngine
import com.example.domain.RebalanceAction
import com.example.domain.RebalanceRecommendation
import com.example.domain.VolatilityRegime
import com.example.ui.theme.AppleAmber
import com.example.ui.theme.AppleBlueBright
import com.example.ui.theme.AppleBlueDeep
import com.example.ui.theme.AppleGreen
import com.example.ui.theme.AppleRed
import com.example.ui.theme.AppleSystemBlue
import com.example.ui.theme.ConcentricTokens
import com.example.ui.theme.QuantActionPalette
import com.example.ui.theme.TabularMonoTextStyle
import com.example.ui.theme.TradePulseTheme
import com.example.util.AppLanguage
import com.example.util.DisplayCurrency
import com.example.util.PriceFormatter
import com.example.util.rememberTactileHaptics
import com.example.viewmodel.RebalanceAiUiState
import java.util.Locale
import kotlin.math.abs

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PortfolioRebalanceSection(
    holdings: List<PortfolioHolding>,
    snapshots: Map<String, MarketAssetSnapshot>,
    plan: PortfolioRebalancePlan,
    rebalanceAiState: RebalanceAiUiState,
    currency: DisplayCurrency,
    usdToIdrRate: Double,
    language: AppLanguage,
    onSaveTargets: (Map<String, Double>) -> Unit,
    onRequestAiRebalance: (PortfolioRebalancePlan) -> Unit,
    onSelectAsset: (ResolvedAsset) -> Unit,
    modifier: Modifier = Modifier
) {
    if (holdings.isEmpty() || plan.recommendations.isEmpty()) return

    val isId = language == AppLanguage.ID
    val haptics = rememberTactileHaptics()
    val tpColors = TradePulseTheme.colors
    var showTargetEditor by remember { mutableStateOf(false) }
    var selectedSubTab by remember { mutableIntStateOf(0) }
    var showAllAllocations by remember { mutableStateOf(false) }
    var selectedAiStep by remember { mutableIntStateOf(1) }

    val hasPairs = plan.complementarySuggestions.isNotEmpty()
    val safeSubTab = if (!hasPairs && selectedSubTab >= 2) 1 else selectedSubTab

    fun formatMoney(usdVal: Double): String {
        return if (currency == DisplayCurrency.IDR) {
            PriceFormatter.formatIdr(usdVal * usdToIdrRate, compact = true)
        } else {
            PriceFormatter.formatUsd(usdVal)
        }
    }

    val (volBg, volFg) = when (plan.volatilityRegime) {
        VolatilityRegime.LOW -> tpColors.greenSoft to tpColors.greenText
        VolatilityRegime.MODERATE -> tpColors.blueSoft to tpColors.blueOnSoft
        VolatilityRegime.ELEVATED -> tpColors.amberSoft to tpColors.amberText
        VolatilityRegime.HIGH -> tpColors.redSoft to tpColors.redText
    }

    val secondarySchemeColor = MaterialTheme.colorScheme.secondary
    val tertiarySchemeColor = MaterialTheme.colorScheme.tertiary
    val allocationPalette = remember(secondarySchemeColor, tertiarySchemeColor) {
        listOf(
            AppleSystemBlue,
            AppleGreen,
            AppleAmber,
            tertiarySchemeColor,
            AppleBlueBright,
            secondarySchemeColor,
            AppleBlueDeep,
            AppleRed
        )
    }

    val topBarSegments = remember(plan.recommendations) {
        plan.recommendations
            .sortedByDescending { it.currentWeightPct }
            .take(5)
    }

    Ios3DCard(
        cornerRadius = ConcentricTokens.HeroRadius,
        elevation = 9.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Compact Header + Target % Trigger
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(tpColors.blueSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Balance,
                            contentDescription = null,
                            tint = tpColors.blueAccent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isId) "Alokasi & Strategi AI" else "AI Allocation & Strategy",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = tpColors.textPrimary
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(volBg)
                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = if (isId) {
                                        "${plan.volatilityRegime.labelId} • Vol ${fmt1(plan.portfolioVolatilityPct)}%"
                                    } else {
                                        "${plan.volatilityRegime.labelEn} • ${fmt1(plan.portfolioVolatilityPct)}% Vol"
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        color = volFg,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.width(8.dp))

                LiquidGlassChromeSurface(
                    shape = CircleShape,
                    cornerRadius = 50.dp,
                    elevation = 4.dp,
                    tintColor = tpColors.blueAccent,
                    contentAlignment = Alignment.Center,
                    onClick = {
                        haptics.tap()
                        showTargetEditor = true
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .heightIn(min = 48.dp)
                        .testTag("edit_rebalance_targets_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        AppleSettingsGearIcon(
                            tint = tpColors.blueAccent,
                            contentDescription = if (isId) "Atur target bobot" else "Edit targets",
                            size = 16.dp
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (isId) "Target %" else "Targets",
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = tpColors.blueAccent,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                }
            }

            // 2. Slim 3-Metric Strip + Stacked Distribution Overview
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(tpColors.subtleSurface)
                    .border(0.65.dp, tpColors.cardBorder, RoundedCornerShape(16.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CompactMetricPill(
                        label = if (isId) "Beli" else "Buy",
                        value = "${plan.buyCount} (${formatMoney(plan.totalBuyUsd)})",
                        bgColor = tpColors.greenSoft,
                        valueColor = tpColors.greenText,
                        modifier = Modifier.weight(1f)
                    )
                    CompactMetricPill(
                        label = if (isId) "Jual" else "Sell",
                        value = "${plan.sellCount} (${formatMoney(plan.totalSellUsd)})",
                        bgColor = tpColors.redSoft,
                        valueColor = tpColors.redText,
                        modifier = Modifier.weight(1f)
                    )
                    CompactMetricPill(
                        label = if (isId) "Drift" else "Drift",
                        value = "${fmt1(plan.maxDriftPct)}%",
                        bgColor = volBg,
                        valueColor = volFg,
                        modifier = Modifier.weight(0.72f)
                    )
                }

                // Multi-segment current allocation bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(CircleShape)
                        .background(tpColors.cardBorder.copy(alpha = 0.45f)),
                    horizontalArrangement = Arrangement.spacedBy(1.5.dp)
                ) {
                    topBarSegments.forEachIndexed { idx, rec ->
                        val weight = rec.currentWeightPct.toFloat().coerceAtLeast(1.5f)
                        Box(
                            modifier = Modifier
                                .weight(weight)
                                .fillMaxHeight()
                                .background(allocationPalette[idx % allocationPalette.size])
                        )
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    topBarSegments.forEachIndexed { idx, rec ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(allocationPalette[idx % allocationPalette.size])
                            )
                            Text(
                                text = "${rec.asset.symbol} ${fmt1(rec.currentWeightPct)}%",
                                style = TabularMonoTextStyle.copy(
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = tpColors.textSecondary
                                ),
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // 3. Apple HIG Segmented Compartment Switcher (Zero Long Vertical Scroll)
            val subTabs = remember(isId, hasPairs, plan.recommendations.size, plan.complementarySuggestions.size) {
                buildList {
                    add(if (isId) "Alokasi (${plan.recommendations.size})" else "Allocation (${plan.recommendations.size})")
                    add(if (isId) "Strategi AI" else "AI Strategy")
                    if (hasPairs) {
                        add(if (isId) "Pasangan (${plan.complementarySuggestions.size})" else "Pairs (${plan.complementarySuggestions.size})")
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(tpColors.subtleSurface)
                    .border(0.65.dp, tpColors.cardBorder, CircleShape)
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                subTabs.forEachIndexed { idx, title ->
                    val selected = safeSubTab == idx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .clip(CircleShape)
                            .background(
                                if (selected) {
                                    if (tpColors.isDark) tpColors.blueAccent else Color.White
                                } else {
                                    Color.Transparent
                                }
                            )
                            .clickable {
                                if (!selected) {
                                    haptics.selectionTick()
                                    selectedSubTab = idx
                                }
                            }
                            .padding(horizontal = 8.dp)
                            .testTag("rebalance_subtab_$idx"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) {
                                    if (tpColors.isDark) Color.White else tpColors.blueAccent
                                } else {
                                    tpColors.textMuted
                                }
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // 4. Seamless Crossfade Sub-View
            AnimatedContent(
                targetState = safeSubTab,
                transitionSpec = {
                    fadeIn(tween(180)) togetherWith fadeOut(tween(140))
                },
                label = "PortfolioRebalanceSubTab"
            ) { tab ->
                when (tab) {
                    // SUB-TAB 0: Compact Allocation & Drift Action Rows
                    0 -> {
                        val visibleCount = if (showAllAllocations || plan.recommendations.size <= 4) {
                            plan.recommendations.size
                        } else 4
                        val displayed = remember(plan.recommendations, visibleCount) {
                            plan.recommendations.take(visibleCount)
                        }
                        val innerRadius = ConcentricTokens.TileRadius

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(innerRadius))
                                    .background(tpColors.subtleSurface)
                                    .border(0.65.dp, tpColors.cardBorder, RoundedCornerShape(innerRadius))
                            ) {
                                displayed.forEachIndexed { idx, rec ->
                                    RebalanceRecommendationTile(
                                        rec = rec,
                                        currency = currency,
                                        usdToIdrRate = usdToIdrRate,
                                        isId = isId,
                                        onClick = {
                                            haptics.tap()
                                            onSelectAsset(rec.asset)
                                        },
                                        modifier = Modifier.testTag("rebalance_action_row_$idx")
                                    )
                                    if (idx < displayed.lastIndex) {
                                        AppleInsetHairlineDivider(startIndent = 52.dp, endIndent = 12.dp)
                                    }
                                }
                            }

                            if (plan.recommendations.size > 4) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 42.dp)
                                        .clip(CircleShape)
                                        .background(tpColors.subtleSurface)
                                        .border(0.65.dp, tpColors.cardBorder, CircleShape)
                                        .clickable {
                                            haptics.tap()
                                            showAllAllocations = !showAllAllocations
                                        }
                                        .padding(horizontal = 14.dp, vertical = 8.dp)
                                        .testTag("rebalance_expand_all_btn"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = if (showAllAllocations) {
                                            if (isId) "Ringkas daftar aset" else "Show fewer assets"
                                        } else {
                                            if (isId) "Lihat semua (${plan.recommendations.size} aset)" else "View all (${plan.recommendations.size} assets)"
                                        },
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            color = tpColors.blueAccent
                                        )
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Icon(
                                        imageVector = if (showAllAllocations) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                        contentDescription = null,
                                        tint = tpColors.blueAccent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            // 1-tap AI Strategy bridge strip
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(tpColors.blueSoft.copy(alpha = if (tpColors.isDark) 0.45f else 0.75f))
                                    .border(0.65.dp, tpColors.blueAccent.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
                                    .clickable {
                                        haptics.tap()
                                        selectedSubTab = 1
                                        if (rebalanceAiState is RebalanceAiUiState.Idle) {
                                            onRequestAiRebalance(plan)
                                        }
                                    }
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                                    .testTag("rebalance_ai_quick_jump_btn"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        tint = tpColors.blueAccent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = when (rebalanceAiState) {
                                            is RebalanceAiUiState.Success -> rebalanceAiState.advice.headlineStrategy
                                            is RebalanceAiUiState.Loading -> if (isId) "Menyusun strategi AI..." else "Generating AI strategy..."
                                            else -> if (isId) "Buka Strategi Eksekusi AI 3-Langkah" else "Open 3-Step AI Execution Strategy"
                                        },
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            color = tpColors.blueOnSoft
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                    contentDescription = if (isId) "Buka tab strategi AI" else "Open AI strategy tab",
                                    tint = tpColors.blueAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    // SUB-TAB 1: Compact AI Execution Strategist (Tabbed 3-Step Focus)
                    1 -> {
                        val isAiLoading = rebalanceAiState is RebalanceAiUiState.Loading
                        val isPrimaryRunCta = rebalanceAiState !is RebalanceAiUiState.Success

                        Box(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(tpColors.subtleSurface)
                                    .border(
                                        width = 0.8.dp,
                                        color = tpColors.blueAccent.copy(alpha = if (tpColors.isDark) 0.30f else 0.20f),
                                        shape = RoundedCornerShape(20.dp)
                                    )
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(tpColors.blueSoft),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.AutoAwesome,
                                                contentDescription = null,
                                                tint = tpColors.blueAccent,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Spacer(Modifier.width(9.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = if (isId) "Strategi Eksekusi AI" else "AI Execution Strategist",
                                                style = MaterialTheme.typography.titleSmall.copy(
                                                    fontWeight = FontWeight.Bold,
                                                    color = tpColors.textPrimary
                                                ),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = when (rebalanceAiState) {
                                                    is RebalanceAiUiState.Success -> if (rebalanceAiState.fromCache) {
                                                        if (isId) "Tersimpan • ${rebalanceAiState.updatedAt}" else "Cached • ${rebalanceAiState.updatedAt}"
                                                    } else {
                                                        if (isId) "AI Live • ${rebalanceAiState.updatedAt}" else "Live AI • ${rebalanceAiState.updatedAt}"
                                                    }
                                                    else -> if (isId) "Panduan bertahap anti-geser" else "Volatility-aware step guide"
                                                },
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    color = tpColors.textMuted,
                                                    fontSize = 10.5.sp
                                                ),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }

                                    Spacer(Modifier.width(8.dp))

                                    Row(
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .heightIn(min = 48.dp)
                                            .testTag("rebalance_ai_button")
                                            .clip(CircleShape)
                                            .background(if (isPrimaryRunCta && !isAiLoading) tpColors.blueAccent else tpColors.blueSoft)
                                            .clickable(enabled = !isAiLoading) {
                                                haptics.tap()
                                                onRequestAiRebalance(plan)
                                            }
                                            .padding(horizontal = 13.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (isAiLoading) {
                                            AppleShimmerPill(width = 14.dp, height = 14.dp)
                                        } else {
                                            Icon(
                                                imageVector = if (isPrimaryRunCta) Icons.Rounded.AutoAwesome else Icons.Rounded.Refresh,
                                                contentDescription = if (isId) "Jalankan AI Rebalance" else "Run AI Rebalance",
                                                tint = if (isPrimaryRunCta) Color.White else tpColors.blueAccent,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                        Spacer(Modifier.width(5.dp))
                                        Text(
                                            text = when {
                                                isAiLoading -> if (isId) "Memuat..." else "Loading..."
                                                rebalanceAiState is RebalanceAiUiState.Success -> if (isId) "Segarkan" else "Refresh"
                                                else -> if (isId) "Analisis AI" else "Run AI"
                                            },
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                color = if (isPrimaryRunCta && !isAiLoading) Color.White else tpColors.blueOnSoft,
                                                fontWeight = FontWeight.Bold
                                            )
                                        )
                                    }
                                }

                                when (rebalanceAiState) {
                                    is RebalanceAiUiState.Loading -> {
                                        AiLiquidFlowLoadingBox(
                                            statusText = if (isId) {
                                                "Menyusun urutan beli/jual sesuai volatilitas pasar..."
                                            } else {
                                                "Sequencing buy/sell tranches for market volatility..."
                                            },
                                            progress = rebalanceAiState.progress,
                                            language = language
                                        )
                                    }

                                    is RebalanceAiUiState.Success -> {
                                        val isOutdated = rebalanceAiState.signature != plan.portfolioSignature
                                        if (isOutdated) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .background(tpColors.amberSoft)
                                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                                            ) {
                                                Text(
                                                    text = if (isId) "Bobot berubah • Ketuk Segarkan" else "Weights shifted • Tap Refresh",
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        color = tpColors.amberText,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                )
                                            }
                                        }

                                        // Compact Key Strategy Highlight
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(tpColors.blueSoft.copy(alpha = if (tpColors.isDark) 0.40f else 0.72f))
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Text(
                                                text = if (isId) "STRATEGI UTAMA" else "KEY STRATEGY",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontSize = 9.5.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    letterSpacing = 0.6.sp,
                                                    color = tpColors.blueOnSoft
                                                )
                                            )
                                            Text(
                                                text = rebalanceAiState.advice.headlineStrategy,
                                                style = MaterialTheme.typography.bodyMedium.copy(
                                                    fontSize = 13.5.sp,
                                                    lineHeight = 19.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = tpColors.textPrimary
                                                ),
                                                maxLines = 3,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }

                                        // Compact 3-Step Segmented Focus Switcher (Eliminates vertical stack)
                                        val stepLabels = if (isId) {
                                            listOf("1. Volatilitas", "2. Beli & Jual", "3. Risiko")
                                        } else {
                                            listOf("1. Volatility", "2. Execution", "3. Risk")
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            stepLabels.forEachIndexed { idx, label ->
                                                val active = selectedAiStep == idx
                                                Box(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .height(34.dp)
                                                        .clip(CircleShape)
                                                        .background(if (active) tpColors.blueAccent else tpColors.cardBg)
                                                        .border(
                                                            0.65.dp,
                                                            if (active) tpColors.blueAccent else tpColors.cardBorder,
                                                            CircleShape
                                                        )
                                                        .clickable {
                                                            haptics.selectionTick()
                                                            selectedAiStep = idx
                                                        }
                                                        .padding(horizontal = 6.dp)
                                                        .testTag("rebalance_step_tab_$idx"),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = label,
                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                            fontSize = 10.5.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = if (active) Color.White else tpColors.textSecondary
                                                        ),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }

                                        AnimatedContent(
                                            targetState = selectedAiStep,
                                            transitionSpec = {
                                                fadeIn(tween(150)) togetherWith fadeOut(tween(120))
                                            },
                                            label = "AiStrategyStepFocus"
                                        ) { stepIdx ->
                                            when (stepIdx) {
                                                0 -> ExecutionStepCard(
                                                    stepNumber = 1,
                                                    title = if (isId) "Kondisi Pasar & Volatilitas" else "Market Volatility Context",
                                                    icon = Icons.Rounded.Timeline,
                                                    accentColor = tpColors.blueAccent,
                                                    badgeBg = tpColors.blueSoft,
                                                    cardBg = tpColors.cardBg,
                                                    borderColor = tpColors.cardBorder
                                                ) {
                                                    Text(
                                                        text = rebalanceAiState.advice.volatilityBrief.ifBlank {
                                                            if (isId) "Tidak ada catatan volatilitas tambahan." else "No additional volatility notes."
                                                        },
                                                        style = MaterialTheme.typography.bodySmall.copy(
                                                            fontSize = 12.5.sp,
                                                            lineHeight = 18.5.sp,
                                                            color = tpColors.textSecondary
                                                        )
                                                    )
                                                }

                                                1 -> {
                                                    val actionSubSteps = remember(rebalanceAiState.advice.buySellSequence) {
                                                        parseExecutionSubSteps(rebalanceAiState.advice.buySellSequence)
                                                    }
                                                    ExecutionStepCard(
                                                        stepNumber = 2,
                                                        title = if (isId) "Urutan Eksekusi Beli & Jual" else "Buy & Sell Execution Steps",
                                                        icon = Icons.Rounded.SwapHoriz,
                                                        accentColor = tpColors.greenText,
                                                        badgeBg = tpColors.greenSoft,
                                                        cardBg = tpColors.cardBg,
                                                        borderColor = tpColors.cardBorder
                                                    ) {
                                                        if (actionSubSteps.isEmpty()) {
                                                            Text(
                                                                text = if (isId) "Portofolio sudah seimbang dalam batas toleransi." else "Portfolio is already balanced within bands.",
                                                                style = MaterialTheme.typography.bodySmall.copy(color = tpColors.textSecondary)
                                                            )
                                                        } else {
                                                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                                actionSubSteps.forEachIndexed { subIdx, line ->
                                                                    Row(
                                                                        modifier = Modifier.fillMaxWidth(),
                                                                        verticalAlignment = Alignment.Top,
                                                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                                    ) {
                                                                        Box(
                                                                            modifier = Modifier
                                                                                .padding(top = 2.dp)
                                                                                .size(18.dp)
                                                                                .clip(CircleShape)
                                                                                .background(tpColors.greenSoft),
                                                                            contentAlignment = Alignment.Center
                                                                        ) {
                                                                            Text(
                                                                                text = "${subIdx + 1}",
                                                                                style = TabularMonoTextStyle.copy(
                                                                                    fontSize = 9.5.sp,
                                                                                    fontWeight = FontWeight.ExtraBold,
                                                                                    color = tpColors.greenText
                                                                                )
                                                                            )
                                                                        }
                                                                        Text(
                                                                            text = line,
                                                                            style = MaterialTheme.typography.bodySmall.copy(
                                                                                fontSize = 12.5.sp,
                                                                                lineHeight = 18.sp,
                                                                                color = tpColors.textPrimary
                                                                            ),
                                                                            modifier = Modifier.weight(1f)
                                                                        )
                                                                    }
                                                                }
                                                            }
                                                        }
                                                    }
                                                }

                                                else -> ExecutionStepCard(
                                                    stepNumber = 3,
                                                    title = if (isId) "Kontrol Risiko & Disiplin Modal" else "Risk Control & Position Sizing",
                                                    icon = Icons.Rounded.Shield,
                                                    accentColor = tpColors.amberText,
                                                    badgeBg = tpColors.amberSoft,
                                                    cardBg = tpColors.amberSoft.copy(alpha = if (tpColors.isDark) 0.28f else 0.52f),
                                                    borderColor = tpColors.amberAccent.copy(alpha = if (tpColors.isDark) 0.35f else 0.28f)
                                                ) {
                                                    Text(
                                                        text = rebalanceAiState.advice.riskControl.ifBlank {
                                                            if (isId) "Terapkan eksekusi bertahap sesuai ukuran tranche." else "Execute in gradual volatility-sized tranches."
                                                        },
                                                        style = MaterialTheme.typography.bodySmall.copy(
                                                            fontSize = 12.5.sp,
                                                            lineHeight = 18.5.sp,
                                                            fontWeight = FontWeight.Medium,
                                                            color = tpColors.textPrimary
                                                        )
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    is RebalanceAiUiState.AlgorithmicFallback -> {
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            ExecutionStepPreviewPills(isId = isId)
                                            Text(
                                                text = "${rebalanceAiState.reason}. ${
                                                    if (isId) {
                                                        "Panduan beli/jual & ukuran DCA berbasis volatilitas pada tab Alokasi tetap aktif secara akurat."
                                                    } else {
                                                        "Deterministic volatility-adjusted buy/sell sizing in Allocation remains active."
                                                    }
                                                }",
                                                style = MaterialTheme.typography.bodySmall.copy(
                                                    fontSize = 12.sp,
                                                    color = tpColors.textSecondary,
                                                    lineHeight = 17.5.sp
                                                )
                                            )
                                        }
                                    }

                                    is RebalanceAiUiState.Idle -> {
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            ExecutionStepPreviewPills(isId = isId)
                                            Text(
                                                text = if (isId) {
                                                    "Mesin kuantitatif lokal aktif real-time. Ketuk \"Analisis AI\" untuk menyusun rencana eksekusi 3 langkah."
                                                } else {
                                                    "Local volatility engine is live. Tap \"Run AI\" to generate a concise 3-step execution guide."
                                                },
                                                style = MaterialTheme.typography.bodySmall.copy(
                                                    fontSize = 12.sp,
                                                    color = tpColors.textSecondary,
                                                    lineHeight = 17.5.sp
                                                )
                                            )
                                        }
                                    }
                                }
                            }

                            AiFlowAnimatedBorderOverlay(
                                isActive = isAiLoading,
                                cornerRadius = 20.dp,
                                modifier = Modifier.matchParentSize()
                            )
                        }
                    }

                    // SUB-TAB 2: Complementary Portfolio Pairs (Apriori / Collaborative Filtering)
                    else -> {
                        val innerRadius = ConcentricTokens.TileRadius
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(innerRadius))
                                .background(tpColors.subtleSurface)
                                .border(0.65.dp, tpColors.cardBorder, RoundedCornerShape(innerRadius))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (isId) "Kandidat Diversifikasi Cerdas" else "Smart Diversification Candidates",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = tpColors.textPrimary
                                    ),
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(tpColors.blueSoft)
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        text = "Apriori • Collab",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = tpColors.blueOnSoft
                                        )
                                    )
                                }
                            }

                            plan.complementarySuggestions.forEachIndexed { idx, sug ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 52.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(tpColors.cardBg)
                                        .border(0.6.dp, tpColors.cardBorder, RoundedCornerShape(14.dp))
                                        .clickable {
                                            haptics.tap()
                                            onSelectAsset(sug.asset)
                                        }
                                        .padding(horizontal = 10.dp, vertical = 9.dp)
                                        .testTag("portfolio_collab_suggestion_$idx"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(9.dp)
                                ) {
                                    AssetLogoAvatar(asset = sug.asset, size = 32.dp)
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "${sug.asset.symbol} • ${sug.asset.displayName}",
                                                style = MaterialTheme.typography.labelMedium.copy(
                                                    fontWeight = FontWeight.Bold,
                                                    color = tpColors.textPrimary
                                                ),
                                                modifier = Modifier.weight(1f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Box(
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .background(tpColors.greenSoft)
                                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                                            ) {
                                                Text(
                                                    text = if (isId) "Cocok ${sug.combinedScore}%" else "${sug.combinedScore}% Fit",
                                                    style = TabularMonoTextStyle.copy(
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = tpColors.greenText
                                                    )
                                                )
                                            }
                                        }
                                        Text(
                                            text = if (isId) sug.reasonId else sug.reasonEn,
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                color = tpColors.textMuted,
                                                fontSize = 11.sp,
                                                lineHeight = 15.sp
                                            ),
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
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

    if (showTargetEditor) {
        RebalanceTargetsDialog(
            holdings = holdings,
            snapshots = snapshots,
            currentTargets = plan.normalizedTargets,
            language = language,
            onDismiss = { showTargetEditor = false },
            onSave = { newTargets ->
                haptics.confirm()
                onSaveTargets(newTargets)
                showTargetEditor = false
            }
        )
    }
}

@Composable
private fun CompactMetricPill(
    label: String,
    value: String,
    bgColor: Color,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    val tpColors = TradePulseTheme.colors
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(bgColor.copy(alpha = if (tpColors.isDark) 0.50f else 0.78f))
            .padding(horizontal = 9.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(1.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                color = valueColor.copy(alpha = 0.85f),
                fontSize = 9.5.sp
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            style = TabularMonoTextStyle.copy(
                color = valueColor,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ExecutionStepCard(
    stepNumber: Int,
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accentColor: Color,
    badgeBg: Color,
    cardBg: Color,
    borderColor: Color,
    content: @Composable () -> Unit
) {
    val tpColors = TradePulseTheme.colors
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = cardBg,
        border = BorderStroke(0.7.dp, borderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(badgeBg),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "$stepNumber",
                        style = TabularMonoTextStyle.copy(
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = accentColor
                        )
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Bold,
                        color = tpColors.textPrimary
                    ),
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor.copy(alpha = 0.85f),
                    modifier = Modifier.size(17.dp)
                )
            }
            content()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExecutionStepPreviewPills(isId: Boolean) {
    val tpColors = TradePulseTheme.colors
    val steps = if (isId) {
        listOf("1. Volatilitas", "2. Urutan Beli/Jual", "3. Kontrol Risiko")
    } else {
        listOf("1. Volatility", "2. Buy/Sell Order", "3. Risk Control")
    }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        steps.forEach { label ->
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(tpColors.cardBg)
                    .border(0.65.dp, tpColors.cardBorder, CircleShape)
                    .padding(horizontal = 9.dp, vertical = 4.dp)
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = tpColors.textSecondary
                    )
                )
            }
        }
    }
}

private fun parseExecutionSubSteps(raw: String): List<String> {
    val cleaned = raw.trim()
    if (cleaned.isBlank()) return emptyList()
    val byLines = cleaned
        .split('\n')
        .map { it.trim().replace(Regex("^(\\d+[.)]|[-•*])\\s*"), "") }
        .filter { it.isNotBlank() }
    if (byLines.size >= 2) return byLines

    val byNumbers = cleaned
        .split(Regex("(?=\\b\\d+[.)]\\s+)"))
        .map { it.trim().replace(Regex("^\\d+[.)]\\s*"), "") }
        .filter { it.isNotBlank() }
    if (byNumbers.size >= 2) return byNumbers

    val bySemi = cleaned
        .split(';')
        .map { it.trim() }
        .filter { it.length >= 8 }
    if (bySemi.size >= 2) return bySemi

    return listOf(cleaned)
}

@Composable
private fun RebalanceRecommendationTile(
    rec: RebalanceRecommendation,
    currency: DisplayCurrency,
    usdToIdrRate: Double,
    isId: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tpColors = TradePulseTheme.colors
    var showRationale by remember(rec.asset.tvSymbol) { mutableStateOf(false) }

    val badgeStyle = when (rec.action) {
        RebalanceAction.BUY -> QuantActionPalette.buy(tpColors.isDark)
        RebalanceAction.SELL -> QuantActionPalette.sell(tpColors.isDark)
        RebalanceAction.HOLD -> QuantActionPalette.hold(tpColors.isDark)
    }
    val actionLabel = when (rec.action) {
        RebalanceAction.BUY -> "${badgeStyle.symbol} ${if (isId) "BELI" else "BUY"}"
        RebalanceAction.SELL -> "${badgeStyle.symbol} ${if (isId) "JUAL" else "SELL"}"
        RebalanceAction.HOLD -> "${badgeStyle.symbol} ${if (isId) "TAHAN" else "HOLD"}"
    }
    val actionBg = badgeStyle.background
    val actionFg = badgeStyle.foreground
    val actionBorder = badgeStyle.border

    val tradeDisplayUsd = rec.recommendedTrancheUsd
    val tradeMoney = if (currency == DisplayCurrency.IDR) {
        PriceFormatter.formatIdr(tradeDisplayUsd * usdToIdrRate, compact = true)
    } else {
        PriceFormatter.formatUsd(tradeDisplayUsd)
    }

    val unitsFormatted = when {
        rec.recommendedTrancheUnits >= 100.0 -> String.format(Locale.US, "%.0f", rec.recommendedTrancheUnits)
        rec.recommendedTrancheUnits >= 1.0 -> String.format(Locale.US, "%.2f", rec.recommendedTrancheUnits)
        else -> String.format(Locale.US, "%.4f", rec.recommendedTrancheUnits)
    }

    val curFraction = (rec.currentWeightPct / 100.0).toFloat().coerceIn(0.02f, 1f)
    val tgtFraction = (rec.targetWeightPct / 100.0).toFloat().coerceIn(0.02f, 1f)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                AssetLogoAvatar(asset = rec.asset, size = 32.dp)
                Spacer(Modifier.width(9.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = rec.asset.symbol,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = tpColors.textPrimary
                            ),
                            maxLines = 1
                        )
                        Text(
                            text = "${fmt1(rec.currentWeightPct)}% -> ${fmt1(rec.targetWeightPct)}% (${if (rec.driftPct >= 0) "+" else ""}${fmt1(rec.driftPct)}%)",
                            style = TabularMonoTextStyle.copy(
                                fontSize = 10.5.sp,
                                color = tpColors.textMuted
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    val metaLine = if (rec.action != RebalanceAction.HOLD) {
                        val sign = if (rec.action == RebalanceAction.BUY) "+" else "-"
                        "$sign$unitsFormatted unit (~$tradeMoney) • ${if (isId) rec.executionPacing.labelId else rec.executionPacing.labelEn}"
                    } else {
                        "Vol ${fmt1(rec.annualizedVolatilityPct)}% • Band ±${fmt1(rec.effectiveDriftBandPct)}%"
                    }
                    Text(
                        text = metaLine,
                        style = TabularMonoTextStyle.copy(
                            fontSize = 10.5.sp,
                            color = if (rec.action == RebalanceAction.HOLD) tpColors.textSecondary else actionFg,
                            fontWeight = FontWeight.SemiBold
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(Modifier.width(6.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(actionBg)
                        .border(0.85.dp, actionBorder, CircleShape)
                        .padding(horizontal = 9.dp, vertical = 3.5.dp)
                ) {
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            color = actionFg,
                            fontWeight = FontWeight.ExtraBold
                        ),
                        maxLines = 1,
                        softWrap = false
                    )
                }
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(32.dp)
                        .clip(CircleShape)
                        .clickable { showRationale = !showRationale },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (showRationale) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (isId) "Detail alasan" else "Rationale detail",
                        tint = tpColors.textMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // Sleek Dual Current vs Target Bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(CircleShape)
                .background(tpColors.cardBorder.copy(alpha = 0.55f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(tgtFraction)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(tpColors.blueAccent.copy(alpha = 0.28f))
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(curFraction)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(actionFg)
            )
        }

        AnimatedVisibility(
            visible = showRationale,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Text(
                text = "${rec.rationale} (Vol ${fmt1(rec.annualizedVolatilityPct)}% • Band ±${fmt1(rec.effectiveDriftBandPct)}%)",
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 11.sp,
                    color = tpColors.textMuted,
                    lineHeight = 16.sp
                ),
                modifier = Modifier.padding(top = 2.dp)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RebalanceTargetsDialog(
    holdings: List<PortfolioHolding>,
    snapshots: Map<String, MarketAssetSnapshot>,
    currentTargets: Map<String, Double>,
    language: AppLanguage,
    onDismiss: () -> Unit,
    onSave: (Map<String, Double>) -> Unit
) {
    val isId = language == AppLanguage.ID
    val haptics = rememberTactileHaptics()
    val tpColors = TradePulseTheme.colors
    val distinctHoldings = remember(holdings) { holdings.distinctBy { it.tvSymbol } }

    val draftTextMap = remember(distinctHoldings, currentTargets) {
        mutableStateMapOf<String, String>().apply {
            distinctHoldings.forEach { h ->
                val v = currentTargets[h.tvSymbol] ?: (100.0 / distinctHoldings.size.coerceAtLeast(1))
                put(h.tvSymbol, String.format(Locale.US, "%.1f", v))
            }
        }
    }

    val parsedValues = distinctHoldings.associate { h ->
        h.tvSymbol to (draftTextMap[h.tvSymbol]?.replace(",", ".")?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0)
    }
    val totalPct = parsedValues.values.sum()
    val isBalanced = abs(totalPct - 100.0) <= 0.6

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = tpColors.cardBg,
        shape = RoundedCornerShape(ConcentricTokens.SheetRadius),
        title = {
            Text(
                text = if (isId) "Atur Target Alokasi (%)" else "Target Asset Allocation (%)",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    color = tpColors.textPrimary
                )
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (isId) {
                        "Pilih preset otomatis atau masukkan target bobot per aset (total otomatis dinormalisasi ke 100%)."
                    } else {
                        "Choose an algorithmic preset or customize target weights per asset (auto-normalized to 100%)."
                    },
                    style = MaterialTheme.typography.bodySmall.copy(color = tpColors.textMuted)
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(tpColors.blueSoft)
                            .clickable {
                                haptics.tap()
                                val eq = PortfolioRebalancingEngine.computeEqualWeightTargets(distinctHoldings)
                                eq.forEach { (k, v) -> draftTextMap[k] = String.format(Locale.US, "%.1f", v) }
                            }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = "Equal Weight",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = tpColors.blueOnSoft,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }

                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(tpColors.greenSoft)
                            .clickable {
                                haptics.tap()
                                val rp = PortfolioRebalancingEngine.computeRiskParityTargets(distinctHoldings, snapshots)
                                rp.forEach { (k, v) -> draftTextMap[k] = String.format(Locale.US, "%.1f", v) }
                            }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = if (isId) "Risk Parity (Vol Rendah)" else "Risk Parity (Low Vol)",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = tpColors.greenText,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                }

                distinctHoldings.forEach { h ->
                    val vol = PortfolioRebalancingEngine.computeAssetVolatility(
                        h.toResolvedAsset().category,
                        snapshots[h.tvSymbol]
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = h.symbol,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = tpColors.textPrimary
                                )
                            )
                            Text(
                                text = "Vol ${fmt1(vol.annualizedVolatilityPct)}%",
                                style = MaterialTheme.typography.labelSmall.copy(color = tpColors.textMuted)
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        OutlinedTextField(
                            value = draftTextMap[h.tvSymbol].orEmpty(),
                            onValueChange = { input ->
                                if (input.length <= 6) {
                                    draftTextMap[h.tvSymbol] = input
                                }
                            },
                            suffix = { Text("%") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = tpColors.textPrimary,
                                unfocusedTextColor = tpColors.textPrimary,
                                focusedBorderColor = tpColors.blueAccent,
                                unfocusedBorderColor = tpColors.cardBorder,
                                cursorColor = tpColors.blueAccent
                            ),
                            modifier = Modifier.width(110.dp)
                        )
                    }
                }

                Text(
                    text = if (isId) {
                        "Total saat ini: ${fmt1(totalPct)}%${if (!isBalanced) " (akan dinormalisasi ke 100%)" else " ✓"}"
                    } else {
                        "Current total: ${fmt1(totalPct)}%${if (!isBalanced) " (will normalize to 100%)" else " ✓"}"
                    },
                    style = TabularMonoTextStyle.copy(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isBalanced) tpColors.greenText else tpColors.amberText
                    )
                )
            }
        },
        confirmButton = {
            LiquidGlassButton(
                onClick = { onSave(parsedValues) },
                enabled = totalPct > 0.0,
                accentColor = tpColors.blueAccent
            ) {
                Text(
                    text = if (isId) "Simpan Target" else "Save Targets",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    softWrap = false
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isId) "Batal" else "Cancel", color = tpColors.textMuted)
            }
        }
    )
}

private fun fmt1(value: Double): String = String.format(Locale.US, "%.1f", value)
