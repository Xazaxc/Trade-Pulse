package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AssetCategory
import com.example.domain.AdaptiveMlLearningEngine
import com.example.domain.CognitivePsychologyEngine
import com.example.domain.PortfolioHoldingMathEngine
import com.example.domain.TechnicalAnalysisResult
import com.example.domain.UnifiedPositionSizingService
import com.example.domain.UnifiedQuantFormulaEngine
import com.example.domain.UserPsychologyProfile
import com.example.ui.components.Ios3DCard
import com.example.ui.components.Ios3DSubTile
import com.example.ui.components.LiquidGlassButton
import com.example.ui.components.LiquidGlassChromeSurface
import com.example.ui.components.ios3DHeroBevel
import com.example.ui.theme.AppleAmber
import com.example.ui.theme.AppleGreen
import com.example.ui.theme.ApplePurple
import com.example.ui.theme.AppleRed
import com.example.ui.theme.AppleSystemBlue
import com.example.ui.theme.ConcentricTokens
import com.example.ui.theme.TabularMonoTextStyle
import com.example.ui.theme.TradePulseTheme
import com.example.util.AppLanguage
import com.example.util.DisplayCurrency
import com.example.util.PriceFormatter
import com.example.util.rememberTactileHaptics
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.roundToLong

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CalculatorScreen(
    activeAnalysis: TechnicalAnalysisResult?,
    currency: DisplayCurrency,
    usdToIdrRate: Double,
    language: AppLanguage,
    modifier: Modifier = Modifier,
    sideRailClearanceDp: Dp = 0.dp,
    onScrollChromeVisibilityChange: ((Boolean) -> Unit)? = null,
    onRecordCalculatorSetup: (
        symbol: String?,
        entryPrice: Double,
        rrr: Double,
        riskPct: Double,
        analysis: TechnicalAnalysisResult?
    ) -> Unit = { _, _, _, _, _ -> },
    psychologyProfile: UserPsychologyProfile = UserPsychologyProfile()
) {
    val isId = language == AppLanguage.ID
    val haptics = rememberTactileHaptics()
    val tpColors = TradePulseTheme.colors
    val listState = rememberLazyListState()
    var scrollAccumulator by remember { mutableFloatStateOf(0f) }
    val isAtListTop by remember(listState) {
        derivedStateOf {
            listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset <= 18
        }
    }
    LaunchedEffect(isAtListTop) {
        if (isAtListTop) {
            onScrollChromeVisibilityChange?.invoke(true)
            scrollAccumulator = 0f
        }
    }
    val navScrollConnection = remember(listState, onScrollChromeVisibilityChange) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val dy = available.y
                if (kotlin.math.abs(dy) > 0.5f) {
                    if ((dy < 0f && scrollAccumulator > 0f) || (dy > 0f && scrollAccumulator < 0f)) {
                        scrollAccumulator = 0f
                    }
                    scrollAccumulator += dy
                    if (scrollAccumulator < -16f &&
                        (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 30)
                    ) {
                        onScrollChromeVisibilityChange?.invoke(false)
                        scrollAccumulator = 0f
                    } else if (scrollAccumulator > 14f) {
                        onScrollChromeVisibilityChange?.invoke(true)
                        scrollAccumulator = 0f
                    }
                }
                return Offset.Zero
            }
        }
    }
    var selectedTab by remember { mutableIntStateOf(0) }
    var showGuide by remember { mutableStateOf(false) }

    val effectiveRate = usdToIdrRate.takeIf { it.isFinite() && it > 100.0 } ?: 16_350.0
    val isIdxAsset = activeAnalysis?.category == AssetCategory.IDX_STOCK
    val capitalInIdr = isIdxAsset || currency == DisplayCurrency.IDR
    val dcaInIdr = currency == DisplayCurrency.IDR

    var capitalText by remember { mutableStateOf(if (capitalInIdr) "100000000" else "10000") }
    var lastCapitalInIdr by remember { mutableStateOf(capitalInIdr) }
    var riskPercentText by remember { mutableStateOf("1.5") }
    var entryText by remember { mutableStateOf("130.00") }
    var stopLossText by remember { mutableStateOf("122.00") }
    var targetText by remember { mutableStateOf("152.00") }

    var initialText by remember { mutableStateOf(if (dcaInIdr) "15000000" else "1000") }
    var monthlyText by remember { mutableStateOf(if (dcaInIdr) "3000000" else "300") }
    var lastDcaInIdr by remember { mutableStateOf(dcaInIdr) }
    var annualReturnText by remember { mutableStateOf("12") }
    var yearsText by remember { mutableStateOf("10") }

    // Smoothly convert capital input when switching between IDR and USD so values stay realistic
    LaunchedEffect(capitalInIdr) {
        if (lastCapitalInIdr != capitalInIdr) {
            val currentVal = PortfolioHoldingMathEngine.parseLocaleNumber(capitalText)?.coerceAtLeast(0.0)
            if (currentVal != null && currentVal > 0.0) {
                val converted = if (capitalInIdr) {
                    (currentVal * effectiveRate).roundToLong().toString()
                } else {
                    String.format(Locale.US, "%.0f", currentVal / effectiveRate)
                }
                capitalText = converted
            }
            lastCapitalInIdr = capitalInIdr
        }
    }

    LaunchedEffect(dcaInIdr) {
        if (lastDcaInIdr != dcaInIdr) {
            val curInit = PortfolioHoldingMathEngine.parseLocaleNumber(initialText)?.coerceAtLeast(0.0)
            val curMon = PortfolioHoldingMathEngine.parseLocaleNumber(monthlyText)?.coerceAtLeast(0.0)
            if (curInit != null && curInit > 0.0) {
                initialText = if (dcaInIdr) {
                    (curInit * effectiveRate).roundToLong().toString()
                } else {
                    String.format(Locale.US, "%.0f", curInit / effectiveRate)
                }
            }
            if (curMon != null && curMon > 0.0) {
                monthlyText = if (dcaInIdr) {
                    (curMon * effectiveRate).roundToLong().toString()
                } else {
                    String.format(Locale.US, "%.0f", curMon / effectiveRate)
                }
            }
            lastDcaInIdr = dcaInIdr
        }
    }

    val unitLabel = if (isIdxAsset) {
        if (isId) "Lot (100 Lembar)" else "Lots (100 Shares)"
    } else {
        if (isId) "Lembar / Unit" else "Shares / Units"
    }

    fun formatCalcInputPrice(price: Double, idx: Boolean): String {
        if (!price.isFinite() || price <= 0.0) return "0"
        return when {
            idx -> String.format(Locale.US, "%.0f", price)
            price >= 0.10 -> String.format(Locale.US, "%.2f", price)
            price >= 0.01 -> String.format(Locale.US, "%.3f", price)
            price >= 0.001 -> String.format(Locale.US, "%.4f", price)
            else -> String.format(Locale.US, "%.6f", price)
        }
    }

    // Automatically sync Calculator inputs whenever a stock is clicked & analyzed
    LaunchedEffect(
        activeAnalysis?.symbol,
        activeAnalysis?.mode,
        activeAnalysis?.tradingPlan
    ) {
        val analysis = activeAnalysis ?: return@LaunchedEffect
        val plan = analysis.tradingPlan
        val midEntry = (plan.entryLow + plan.entryHigh) / 2.0
        val idx = analysis.category == AssetCategory.IDX_STOCK
        entryText = formatCalcInputPrice(midEntry, idx)
        stopLossText = formatCalcInputPrice(plan.stopLoss, idx)
        targetText = formatCalcInputPrice(plan.tp1, idx)
        val unifiedRiskPct = UnifiedPositionSizingService.recommendedCalculatorRiskPct(analysis)
        riskPercentText = String.format(Locale.US, "%.1f", unifiedRiskPct)
    }

    fun fmtPositionCurrency(value: Double): String {
        return if (capitalInIdr) {
            PriceFormatter.formatIdr(value, compact = false)
        } else {
            PriceFormatter.formatUsd(value)
        }
    }

    fun fmtDcaCurrency(value: Double): String {
        return if (dcaInIdr) {
            PriceFormatter.formatIdr(value, compact = false)
        } else {
            PriceFormatter.formatUsd(value)
        }
    }

    val adaptive = TradePulseTheme.adaptive
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        val isLandscape = adaptive.isWideLandscape || maxWidth >= 600.dp
        val isCompactLandscape = maxWidth > maxHeight && minOf(maxWidth, maxHeight) < 600.dp
        val isWideTwoCol = maxWidth >= 720.dp

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(navScrollConnection),
            contentPadding = PaddingValues(
                start = maxOf(adaptive.horizontalPaddingDp.dp, sideRailClearanceDp),
                end = adaptive.horizontalPaddingDp.dp,
                top = 14.dp,
                bottom = if (isCompactLandscape) 86.dp else 104.dp
            ),
            verticalArrangement = Arrangement.spacedBy(adaptive.sectionSpacingDp.dp)
        ) {
        item(key = "calc_ios_title") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = if (isId) "Kalkulator" else "Calculator",
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontWeight = FontWeight.Bold,
                            color = tpColors.textPrimary
                        )
                    )
                    Text(
                        text = if (selectedTab == 0) {
                            if (isId) "Ukuran Posisi & Disiplin Risiko" else "Position Sizing & Risk Discipline"
                        } else {
                            if (isId) "Simulasi DCA & Bunga Majemuk" else "DCA & Compounding Simulation"
                        },
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = tpColors.textMuted,
                            fontWeight = FontWeight.Medium
                        )
                    )
                }

                LiquidGlassChromeSurface(
                    shape = CircleShape,
                    cornerRadius = 50.dp,
                    elevation = 5.dp,
                    tintColor = if (showGuide) tpColors.blueAccent else null,
                    contentAlignment = Alignment.Center,
                    onClick = {
                        haptics.selectionTick()
                        showGuide = !showGuide
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .heightIn(min = 48.dp)
                        .testTag("calc_guide_toggle")
                ) {
                    Row(
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.HelpOutline,
                            contentDescription = if (isId) "Buka atau tutup panduan kalkulator" else "Toggle calculator guide",
                            tint = tpColors.blueAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (isId) "Cara Pakai" else "How to Use",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = adaptive.constrainedBadgeSp(12f).sp,
                                fontWeight = FontWeight.Bold,
                                color = tpColors.blueOnSoft
                            ),
                            maxLines = 1,
                            softWrap = false
                        )
                        Icon(
                            imageVector = if (showGuide) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = tpColors.blueAccent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        item(key = "calc_segment") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf(
                    if (isId) "Position Sizer & Risk" else "Position Sizer",
                    if (isId) "DCA & Compound" else "DCA Planner"
                ).forEachIndexed { idx, label ->
                    val active = selectedTab == idx
                    LiquidGlassChromeSurface(
                        shape = CircleShape,
                        cornerRadius = 50.dp,
                        elevation = if (active) 8.dp else 4.dp,
                        tintColor = if (active) tpColors.blueAccent else null,
                        contentAlignment = Alignment.Center,
                        onClick = {
                            if (selectedTab != idx) {
                                haptics.selectionTick()
                                selectedTab = idx
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("calc_tab_$idx")
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .then(
                                    if (active) {
                                        Modifier.background(
                                            Brush.verticalGradient(
                                                listOf(
                                                    lerp(tpColors.blueAccent, Color.White, 0.20f),
                                                    tpColors.blueAccent,
                                                    lerp(tpColors.blueAccent, Color.Black, 0.14f)
                                                )
                                            ),
                                            CircleShape
                                        )
                                    } else {
                                        Modifier
                                    }
                                )
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontSize = adaptive.constrainedBadgeSp(12.5f).sp,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                                    color = if (active) Color.White else tpColors.textPrimary
                                ),
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        item(key = "calc_quick_guide") {
            AnimatedVisibility(visible = showGuide) {
                Ios3DCard(
                    cornerRadius = ConcentricTokens.HeroRadius,
                    elevation = 8.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("calculator_usage_guide_card")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(tpColors.blueSoft),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = tpColors.blueAccent,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            Text(
                                text = if (selectedTab == 0) {
                                    if (isId) "Panduan Position Sizer & Manajemen Risiko" else "Position Sizer & Risk Guide"
                                } else {
                                    if (isId) "Panduan Simulasi DCA & Bunga Majemuk" else "DCA & Compounding Guide"
                                },
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = adaptive.constrainedBadgeSp(14f).sp,
                                    color = tpColors.textPrimary
                                ),
                                modifier = Modifier.weight(1f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("calc_guide_close")
                                    .clip(CircleShape)
                                    .background(tpColors.subtleSurface)
                                    .clickable {
                                        haptics.tap()
                                        showGuide = false
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = if (isId) "Sembunyikan panduan" else "Hide guide",
                                        tint = tpColors.textMuted,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = if (isId) "Tutup" else "Hide",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = tpColors.textMuted
                                        )
                                    )
                                }
                            }
                        }

                        val steps = if (selectedTab == 0) {
                            if (isId) {
                                listOf(
                                    "1. Masukkan Modal akun & batas Risiko (%) per transaksi (umumnya 1% - 2%).",
                                    "2. Isi harga Entry, Stop Loss, dan Target TP (atau klik aset apa pun di tab Pasar untuk sinkron otomatis).",
                                    "3. Cek Ukuran Posisi (Unit/Lot), Risiko Maksimal ($/Rp), dan pastikan rasio R:R minimal 1:1.5 atau 1:2 sebelum masuk."
                                )
                            } else {
                                listOf(
                                    "1. Enter your total Capital and max Risk (%) per trade (typically 1% - 2%).",
                                    "2. Fill Entry, Stop Loss, and Target TP (or tap any asset in Markets to auto-sync).",
                                    "3. Read recommended Position Size (Units/Lots), Max Risk, and target R:R of at least 1:1.5 or 1:2 before executing."
                                )
                            }
                        } else {
                            if (isId) {
                                listOf(
                                    "1. Isi Modal Awal dan nominal investasi rutin per bulan (Setor / Bulan).",
                                    "2. Geser slider Estimasi Return Tahunan (%) dan Durasi Tahun investasi.",
                                    "3. Grafik biru menampilkan proyeksi pertumbuhan aset dibanding garis modal yang disetor."
                                )
                            } else {
                                listOf(
                                    "1. Enter your Initial capital and recurring Monthly DCA contribution.",
                                    "2. Slide Expected Annual Return (%) and Investment Horizon (Years).",
                                    "3. The blue curve compares projected compounding value against total contributed capital."
                                )
                            }
                        }

                        steps.forEach { step ->
                            Text(
                                text = step,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = adaptive.constrainedBadgeSp(11.5f).sp,
                                    lineHeight = 16.sp,
                                    color = tpColors.textSecondary
                                )
                            )
                        }

                        // Interactive 1-Tap Preset Scenarios
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (selectedTab == 0) {
                                val presetCapLarge = if (capitalInIdr) "150000000" else "10000"
                                val presetCapSmall = if (capitalInIdr) "15000000" else "1000"
                                val presetLabel1 = when {
                                    isIdxAsset && isId -> "Contoh Saham IDX (Rp150jt)"
                                    isIdxAsset -> "IDX Stock (Rp150M)"
                                    capitalInIdr && isId -> "Contoh Saham AS (Rp150jt)"
                                    capitalInIdr -> "US Stock (Rp150M)"
                                    isId -> "Contoh Saham AS ($10k)"
                                    else -> "US Stock ($10k)"
                                }
                                val presetLabel2 = when {
                                    isIdxAsset && isId -> "Modal Awal IDX (Rp15jt)"
                                    isIdxAsset -> "Starter IDX (Rp15M)"
                                    capitalInIdr && isId -> "Contoh S&P 500 (Rp15jt)"
                                    capitalInIdr -> "S&P 500 ETF (Rp15M)"
                                    isId -> "Contoh S&P 500 ETF ($1k)"
                                    else -> "S&P 500 ETF ($1k)"
                                }
                                val p1Prices = if (isIdxAsset) Triple("1.5", "9000", "8650" to "9800") else Triple("1.5", "185.00", "178.00" to "205.00")
                                val p2Prices = if (isIdxAsset) Triple("1.0", "4500", "4320" to "4950") else Triple("1.0", "685.00", "670.00" to "720.00")
                                listOf(
                                    Triple(presetLabel1, presetCapLarge, p1Prices),
                                    Triple(presetLabel2, presetCapSmall, p2Prices),
                                    Triple(if (isId) "Konservatif (Risiko 0.5%)" else "Conservative (0.5% Risk)", capitalText, Triple("0.5", entryText, stopLossText to targetText))
                                ).forEach { (label, cap, params) ->
                                    Ios3DSubTile(
                                        cornerRadius = 10.dp,
                                        onClick = {
                                            haptics.selectionTick()
                                            capitalText = cap
                                            riskPercentText = params.first
                                            entryText = params.second
                                            stopLossText = params.third.first
                                            targetText = params.third.second
                                        }
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = adaptive.constrainedBadgeSp(10.5f).sp,
                                                fontWeight = FontWeight.Bold,
                                                color = tpColors.blueAccent
                                            ),
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            } else {
                                val dcaPreset1 = if (dcaInIdr) "15000000" to "3500000" else "1000" to "250"
                                val dcaPreset2 = if (dcaInIdr) "30000000" to "6000000" else "2000" to "400"
                                val dcaPreset3 = if (dcaInIdr) "15000000" to "3000000" else "1000" to "200"
                                listOf(
                                    Triple(if (isId) "S&P 500 Historis (10%/thn)" else "S&P 500 Avg (10%/yr)", dcaPreset1, "10" to "10"),
                                    Triple(if (isId) "Agresif Tech (15%/thn)" else "Tech Growth (15%/yr)", dcaPreset2, "15" to "12"),
                                    Triple(if (isId) "Jangka Panjang (20 Thn)" else "Long Horizon (20 Yrs)", dcaPreset3, "11" to "20")
                                ).forEach { (label, capPair, rateYears) ->
                                    Ios3DSubTile(
                                        cornerRadius = 10.dp,
                                        onClick = {
                                            haptics.selectionTick()
                                            initialText = capPair.first
                                            monthlyText = capPair.second
                                            annualReturnText = rateYears.first
                                            yearsText = rateYears.second
                                        }
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = adaptive.constrainedBadgeSp(10.5f).sp,
                                                fontWeight = FontWeight.Bold,
                                                color = tpColors.blueAccent
                                            ),
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (selectedTab == 0) {
            item(key = "position_sizer") {
                val capital = PortfolioHoldingMathEngine.parseLocaleNumber(capitalText)?.coerceAtLeast(0.0) ?: 0.0
                val riskPct = (PortfolioHoldingMathEngine.parseLocaleNumber(riskPercentText) ?: 0.0).coerceIn(0.0, 100.0)
                val entry = PortfolioHoldingMathEngine.parseLocaleNumber(entryText)?.coerceAtLeast(0.0) ?: 0.0
                val stop = PortfolioHoldingMathEngine.parseLocaleNumber(stopLossText)?.coerceAtLeast(0.0) ?: 0.0
                val target = PortfolioHoldingMathEngine.parseLocaleNumber(targetText)?.coerceAtLeast(0.0) ?: 0.0

                // Risk amount in the capital's currency (IDR or USD)
                val riskAmountDisplay = capital * (riskPct / 100.0)
                // Convert risk amount into the asset's native quote currency (USD for US/Crypto/Commodity, IDR for IDX)
                // so dividing by |entry - stop| produces the exact unit count with zero currency-mixing error.
                val assetPriceInIdr = isIdxAsset
                val sizing = PortfolioHoldingMathEngine.computePositionSizing(
                    capital = capital,
                    riskPct = riskPct,
                    entry = entry,
                    stop = stop,
                    target = target,
                    capitalInIdr = capitalInIdr,
                    assetPriceInIdr = assetPriceInIdr,
                    usdToIdrRate = effectiveRate
                )
                val units = sizing.units
                val positionValue = sizing.positionValueDisplay
                val potentialProfit = sizing.potentialProfitDisplay
                val rrr = sizing.rrr
                val riskAmount = sizing.riskAmountDisplay

                val positionSizeText = if (!sizing.isValid) {
                    "--"
                } else if (isIdxAsset) {
                    val lots = units / 100.0
                    if (isId) {
                        "${String.format(Locale.US, "%.1f", lots)} Lot (${units.roundToInt()} Lbr)"
                    } else {
                        "${String.format(Locale.US, "%.1f", lots)} Lots (${units.roundToInt()} Sh)"
                    }
                } else {
                    "${String.format(Locale.US, "%.2f", units)} ${if (isId) "unit" else "units"}"
                }

                val setupCalibration = remember(activeAnalysis?.symbol, activeAnalysis?.totalScore, entry, stop, target, riskPct, sizing.isValid) {
                    if (activeAnalysis != null && sizing.isValid) {
                        val ind = activeAnalysis.indicators
                        val safePrice = activeAnalysis.lastPrice.coerceAtLeast(1e-6)
                        val velPct = ((safePrice - ind.ema20) / ind.ema20.coerceAtLeast(1e-6) * 100.0).coerceIn(-6.0, 6.0)
                        val annVol = ((ind.atr14 / safePrice) * 15.87 * 100.0).coerceIn(8.0, 95.0)
                        val features = AdaptiveMlLearningEngine.buildMarketFeatureVector(
                            kalmanVelPct = velPct,
                            hurstH = (0.45 + (ind.adx14 / 100.0) * 0.35).coerceIn(0.35, 0.78),
                            ouZScore = ((safePrice - ind.bbMiddle) / (ind.bbUpper - ind.bbLower).coerceAtLeast(safePrice * 0.01) * 2.0).coerceIn(-2.5, 2.5),
                            smartMoneyFlow = ((ind.mfi14 - 50.0) / 50.0).coerceIn(-1.0, 1.0),
                            vpinToxicity = if (ind.obvRising) 0.28 else 0.52,
                            nlpPolarity = 0.0,
                            hawkesIntensity = 0.35,
                            rsi14 = ind.rsi14,
                            garchAnnVolPct = annVol
                        )
                        AdaptiveMlLearningEngine.evaluateCanonicalSignal(
                            rawScore = activeAnalysis.totalScore,
                            features = features,
                            maxAdjustmentPoints = 5
                        )
                    } else null
                }

                val quantGuidance = remember(activeAnalysis?.symbol, activeAnalysis?.totalScore, entry, stop, target, riskPct, language, sizing.isValid) {
                    if (sizing.isValid) {
                        UnifiedQuantFormulaEngine.evaluateCalculatorSetup(
                            symbol = activeAnalysis?.symbol,
                            entryPrice = entry,
                            stopLossPrice = stop,
                            targetPrice = target,
                            riskPercent = riskPct,
                            analysis = activeAnalysis,
                            language = language
                        )
                    } else null
                }

                LaunchedEffect(activeAnalysis?.symbol, entry, stop, target, riskPct, sizing.isValid) {
                    if (sizing.isValid && rrr > 0.0 && activeAnalysis != null) {
                        delay(700L)
                        onRecordCalculatorSetup(activeAnalysis.symbol, entry, rrr, riskPct, activeAnalysis)
                    }
                }

                val posHeroCard: @Composable (Modifier) -> Unit = { cardModifier ->
                    // Spatial Z2 Live Position Hero Card (Apple System Blue Liquid Glass Hero)
                    val heroShape = RoundedCornerShape(ConcentricTokens.HeroRadius)
                    val innerWellShape = RoundedCornerShape(ConcentricTokens.innerCorner(ConcentricTokens.HeroRadius, 12.dp))
                    Box(
                        modifier = cardModifier
                            .ios3DHeroBevel(
                                shape = heroShape,
                                cornerRadius = ConcentricTokens.HeroRadius,
                                elevation = 13.dp,
                                spotColor = if (rrr >= 2.0) AppleGreen.copy(alpha = 0.28f) else AppleSystemBlue.copy(alpha = 0.28f),
                                isDark = tpColors.isDark
                            )
                            .clip(heroShape)
                            .background(
                                Brush.linearGradient(
                                    colors = if (tpColors.isDark) {
                                        listOf(Color(0xFF0A58CA), Color(0xFF0047B3), Color(0xFF00358C))
                                    } else {
                                        listOf(Color(0xFF007AFF), Color(0xFF0058D6), Color(0xFF0040A8))
                                    }
                                )
                            )
                            .padding(20.dp)
                    ) {
                        val calcInk = Color.White
                        val calcInkSubtle = Color.White.copy(alpha = 0.86f)
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                com.example.ui.components.AutoFitSingleLineText(
                                    text = if (isId) "Ukuran Posisi Disarankan" else "Recommended Position Size",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontSize = 13.5.sp,
                                        color = calcInkSubtle,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    minFontSize = 10.sp,
                                    modifier = Modifier.weight(1f),
                                    screenId = "calculator_position_card",
                                    nodeId = "calc_pos_header"
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(
                                            when {
                                                !sizing.isValid -> Color(0xFFFFD8A8)
                                                rrr >= 2.0 -> Color(0xFF28B84E)
                                                else -> Color.White.copy(alpha = 0.22f)
                                            }
                                        )
                                        .padding(horizontal = 9.dp, vertical = 4.dp)
                                        .testTag("calculator_rrr_badge"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (sizing.isValid) {
                                            "R:R 1:${String.format(Locale.US, "%.2f", rrr)}"
                                        } else {
                                            if (isId) "Periksa Parameter" else "Check Inputs"
                                        },
                                        style = TabularMonoTextStyle.copy(
                                            fontSize = adaptive.constrainedBadgeSp(11f).sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = when {
                                                !sizing.isValid -> Color(0xFF7C2D12)
                                                rrr >= 2.0 -> Color.White
                                                else -> calcInk
                                            }
                                        ),
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Clip
                                    )
                                }
                            }

                            com.example.ui.components.AutoFitSingleLineText(
                                text = positionSizeText,
                                style = TabularMonoTextStyle.copy(
                                    fontSize = 28.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = (-0.5).sp,
                                    color = calcInk
                                ),
                                minFontSize = 18.sp,
                                modifier = Modifier.fillMaxWidth(),
                                screenId = "calculator_position_card",
                                nodeId = "calc_pos_amount"
                            )

                            if (!sizing.isValid || sizing.exceedsCapital) {
                                val warningText = when {
                                    sizing.issue == com.example.domain.PositionSizingIssue.CAPITAL_INVALID ->
                                        if (isId) "Masukkan modal (> 0) untuk menghitung ukuran posisi." else "Enter positive capital (> 0) to calculate position size."
                                    sizing.issue == com.example.domain.PositionSizingIssue.RISK_INVALID ->
                                        if (isId) "Persentase risiko harus lebih dari 0% hingga 100%." else "Risk percent must be greater than 0% up to 100%."
                                    sizing.issue == com.example.domain.PositionSizingIssue.PRICE_INVALID ->
                                        if (isId) "Harga Entry, Stop Loss, dan Target Profit harus lebih dari 0." else "Entry, Stop Loss, and Target Profit must all be > 0."
                                    sizing.issue == com.example.domain.PositionSizingIssue.STOP_NOT_BELOW_ENTRY ->
                                        if (isId) "Stop Loss harus lebih rendah dari harga Entry." else "Stop Loss must be strictly below Entry price."
                                    sizing.issue == com.example.domain.PositionSizingIssue.TARGET_NOT_ABOVE_ENTRY ->
                                        if (isId) "Target Profit harus lebih tinggi dari harga Entry." else "Target Profit must be strictly above Entry price."
                                    else ->
                                        if (isId) "Eksposur posisi melebihi modal tersedia (butuh margin / lebarkan Stop Loss)." else "Position exposure exceeds available capital (widen Stop Loss or reduce risk)."
                                }
                                Text(
                                    text = warningText,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color(0xFF7C2D12)
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("calculator_validation_banner")
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0xFFFFF3E0))
                                        .padding(horizontal = 10.dp, vertical = 7.dp)
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(innerWellShape)
                                        .background(Color.White.copy(alpha = 0.16f))
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = if (isId) "Risiko Maksimal" else "Max Risk",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            color = calcInkSubtle,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 10.5.sp
                                        )
                                    )
                                    Text(
                                        text = if (riskAmount > 0.0) fmtPositionCurrency(riskAmount) else "--",
                                        style = TabularMonoTextStyle.copy(
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = calcInk
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(innerWellShape)
                                        .background(Color.White.copy(alpha = 0.18f))
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = if (isId) "Potensi Profit" else "Potential Profit",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            color = calcInkSubtle,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 10.5.sp
                                        )
                                    )
                                    Text(
                                        text = if (sizing.isValid) fmtPositionCurrency(potentialProfit) else "--",
                                        style = TabularMonoTextStyle.copy(
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF7CF29C)
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.18f))
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isId) "Total Nilai Pembelian" else "Total Position Exposure",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = calcInk,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                )
                                Text(
                                    text = if (sizing.isValid) fmtPositionCurrency(positionValue) else "--",
                                    style = TabularMonoTextStyle.copy(
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                )
                            }

                            if (setupCalibration != null) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("calculator_setup_calibration_pill")
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(
                                            if (setupCalibration.falsePositiveRiskElevated) {
                                                Color(0xFFFFB340).copy(alpha = 0.24f)
                                            } else {
                                                Color.White.copy(alpha = 0.14f)
                                            }
                                        )
                                        .padding(horizontal = 12.dp, vertical = 7.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (setupCalibration.falsePositiveRiskElevated) {
                                            if (isId) "Waspada sinyal palsu • Perketat SL" else "False-signal caution • Tighten SL"
                                        } else {
                                            if (isId) "Kalibrasi Setup ${activeAnalysis?.symbol.orEmpty()}" else "${activeAnalysis?.symbol.orEmpty()} Setup Calibration"
                                        },
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color.White.copy(alpha = 0.92f)
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "${setupCalibration.bullishProbPct}% / ${setupCalibration.bullishThresholdPct}%",
                                        style = TabularMonoTextStyle.copy(
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                    )
                                }
                            }

                            if (quantGuidance != null) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("calculator_quant_readiness_card")
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color.White.copy(alpha = 0.14f))
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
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
                                            Icon(
                                                imageVector = Icons.Rounded.AutoAwesome,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = if (isId) {
                                                    "Konsensus Kuantitatif • ${quantGuidance.stanceLabelId}"
                                                } else {
                                                    "Quant Consensus • ${quantGuidance.stanceLabelEn}"
                                                },
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color.White
                                                ),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "${quantGuidance.readinessScore}/100",
                                            style = TabularMonoTextStyle.copy(
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White
                                            )
                                        )
                                    }
                                    Text(
                                        text = if (isId) quantGuidance.adviceId else quantGuidance.adviceEn,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontSize = 11.sp,
                                            lineHeight = 15.sp,
                                            color = Color.White.copy(alpha = 0.88f)
                                        )
                                    )
                                }
                            }
                        }
                    }

                }

                val posInputCard: @Composable (Modifier) -> Unit = { cardModifier ->
                    // Parameter Input Group Card
                    Ios3DCard(
                        cornerRadius = ConcentricTokens.HeroRadius,
                        elevation = 9.dp,
                        modifier = cardModifier
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = if (isId) "Parameter Modal & Level Harga" else "Capital & Price Parameters",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = tpColors.textPrimary
                                )
                            )

                            if (activeAnalysis != null) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(ConcentricTokens.TileRadius))
                                        .background(tpColors.blueSoft.copy(alpha = 0.72f))
                                        .padding(horizontal = 12.dp, vertical = 9.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = if (isId) {
                                                "Tersinkron: ${activeAnalysis.symbol}"
                                            } else {
                                                "Synced: ${activeAnalysis.symbol}"
                                            },
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontWeight = FontWeight.Bold,
                                                color = tpColors.blueOnSoft
                                            )
                                        )
                                        Text(
                                            text = unitLabel,
                                            style = TabularMonoTextStyle.copy(
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = tpColors.blueAccent
                                            )
                                        )
                                    }
                                }

                                LiquidGlassButton(
                                    onClick = {
                                        haptics.confirm()
                                        val p = activeAnalysis.tradingPlan
                                        val mid = (p.entryLow + p.entryHigh) / 2.0
                                        entryText = formatCalcInputPrice(mid, isIdxAsset)
                                        stopLossText = formatCalcInputPrice(p.stopLoss, isIdxAsset)
                                        targetText = formatCalcInputPrice(p.tp1, isIdxAsset)
                                    },
                                    isOutlined = true,
                                    accentColor = tpColors.blueAccent,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = if (isId) {
                                            "Reset ke Trading Plan ${activeAnalysis.symbol}"
                                        } else {
                                            "Reset to ${activeAnalysis.symbol} Trading Plan"
                                        },
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            val activeCurrencyCode = if (isIdxAsset) "IDR" else currency.code
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CalcInput(
                                    value = capitalText,
                                    onValueChange = { capitalText = it },
                                    label = if (isId) "Modal ($activeCurrencyCode)" else "Capital ($activeCurrencyCode)",
                                    modifier = Modifier.weight(1f)
                                )
                                CalcInput(
                                    value = riskPercentText,
                                    onValueChange = { riskPercentText = it },
                                    label = if (isId) "Risiko (%)" else "Risk (%)",
                                    modifier = Modifier.weight(0.7f)
                                )
                            }

                            TactileSliderControl(
                                label = if (isId) "Atur Risiko per Transaksi" else "Adjust Risk per Trade",
                                valueDisplay = "${String.format(Locale.US, "%.1f", riskPct.coerceIn(0.5, 10.0))}%",
                                value = riskPct.toFloat().coerceIn(0.5f, 10f),
                                valueRange = 0.5f..10f,
                                stepSize = 0.5f,
                                testTag = "risk_percent_slider",
                                onValueSnapped = { snapped ->
                                    haptics.selectionTick()
                                    riskPercentText = String.format(Locale.US, "%.1f", snapped)
                                },
                                onFinish = { haptics.tap() }
                            )

                            val psychGuardrail = remember(psychologyProfile, riskPct, rrr, language) {
                                CognitivePsychologyEngine.buildCalculatorGuardrail(
                                    profile = psychologyProfile,
                                    currentRiskPct = riskPct,
                                    rrr = rrr,
                                    language = language
                                )
                            }
                            val guardAccent = when (psychGuardrail.severity) {
                                "ALERT" -> AppleRed
                                "CAUTION" -> AppleAmber
                                else -> ApplePurple
                            }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = guardAccent.copy(alpha = if (tpColors.isDark) 0.16f else 0.09f),
                                border = BorderStroke(0.8.dp, guardAccent.copy(alpha = 0.35f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("calculator_psychology_guardrail_card")
                            ) {
                                Column(
                                    modifier = Modifier.padding(11.dp),
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Text(
                                        text = if (isId) psychGuardrail.headlineId else psychGuardrail.headlineEn,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.Bold,
                                            color = tpColors.textPrimary
                                        )
                                    )
                                    Text(
                                        text = if (isId) psychGuardrail.messageId else psychGuardrail.messageEn,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontSize = 11.5.sp,
                                            lineHeight = 16.sp,
                                            color = tpColors.textSecondary
                                        )
                                    )
                                    if (abs(riskPct - psychGuardrail.suggestedMaxRiskPct) >= 0.15) {
                                        val idealRiskStr = String.format(Locale.US, "%.1f", psychGuardrail.suggestedMaxRiskPct)
                                        LiquidGlassButton(
                                            onClick = {
                                                haptics.confirm()
                                                riskPercentText = idealRiskStr
                                            },
                                            isOutlined = true,
                                            accentColor = guardAccent,
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("calculator_apply_ideal_risk_btn")
                                        ) {
                                            Text(
                                                text = if (isId) {
                                                    "Terapkan Risiko Ideal Psikologi ($idealRiskStr%)"
                                                } else {
                                                    "Apply Ideal Mindset Risk ($idealRiskStr%)"
                                                },
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.Bold
                                                ),
                                                textAlign = TextAlign.Center,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }

                            val quoteCurrencyCode = if (isIdxAsset) "IDR" else "USD"
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CalcInput(
                                    value = entryText,
                                    onValueChange = { entryText = it },
                                    label = "Entry ($quoteCurrencyCode)",
                                    modifier = Modifier.weight(1f)
                                )
                                CalcInput(
                                    value = stopLossText,
                                    onValueChange = { stopLossText = it },
                                    label = "SL ($quoteCurrencyCode)",
                                    modifier = Modifier.weight(1f)
                                )
                                CalcInput(
                                    value = targetText,
                                    onValueChange = { targetText = it },
                                    label = "TP ($quoteCurrencyCode)",
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                if (isWideTwoCol) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        posHeroCard(Modifier.weight(0.95f))
                        posInputCard(Modifier.weight(1.05f))
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        posHeroCard(Modifier.fillMaxWidth())
                        posInputCard(Modifier.fillMaxWidth())
                    }
                }
            }
        } else {
            item(key = "dca_planner") {
                val initial = PortfolioHoldingMathEngine.parseLocaleNumber(initialText)?.coerceAtLeast(0.0) ?: 0.0
                val monthly = PortfolioHoldingMathEngine.parseLocaleNumber(monthlyText)?.coerceAtLeast(0.0) ?: 0.0
                val annualRate = (PortfolioHoldingMathEngine.parseLocaleNumber(annualReturnText) ?: 0.0).coerceIn(0.0, 100.0) / 100.0
                val years = (yearsText.trim().toIntOrNull() ?: 1).coerceIn(1, 40)

                val yearlyTotals = remember(initial, monthly, annualRate, years) {
                    val points = mutableListOf<Pair<Double, Double>>()
                    var balance = initial
                    var contributed = initial
                    val rMonthly = annualRate / 12.0
                    points.add(contributed to balance)
                    for (y in 1..years) {
                        for (m in 1..12) {
                            balance = balance * (1.0 + rMonthly) + monthly
                            contributed += monthly
                        }
                        points.add(contributed to balance)
                    }
                    points
                }

                val finalContributed = yearlyTotals.last().first
                val finalBalance = yearlyTotals.last().second
                val totalGain = finalBalance - finalContributed
                val growthMultiple = if (finalContributed > 0.0) finalBalance / finalContributed else 1.0

                val dcaHeroCard: @Composable (Modifier) -> Unit = { cardModifier ->
                    // Spatial Z2 Projected Wealth Hero Card (Apple System Blue Liquid Glass Hero)
                    val heroShape = RoundedCornerShape(ConcentricTokens.HeroRadius)
                    val innerWellShape = RoundedCornerShape(ConcentricTokens.innerCorner(ConcentricTokens.HeroRadius, 12.dp))
                    Box(
                        modifier = cardModifier
                            .ios3DHeroBevel(
                                shape = heroShape,
                                cornerRadius = ConcentricTokens.HeroRadius,
                                elevation = 13.dp,
                                spotColor = AppleSystemBlue.copy(alpha = 0.28f),
                                isDark = tpColors.isDark
                            )
                            .clip(heroShape)
                            .background(
                                Brush.linearGradient(
                                    colors = if (tpColors.isDark) {
                                        listOf(Color(0xFF0A58CA), Color(0xFF0047B3), Color(0xFF00358C))
                                    } else {
                                        listOf(Color(0xFF007AFF), Color(0xFF0058D6), Color(0xFF0040A8))
                                    }
                                )
                            )
                            .padding(20.dp)
                    ) {
                        val dcaInk = Color.White
                        val dcaInkSubtle = Color.White.copy(alpha = 0.86f)
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isId) "Estimasi Nilai Akhir (${years} Thn)" else "Projected Value (${years} Yrs)",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        color = dcaInkSubtle,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(Color(0xFF28B84E))
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = "${String.format(Locale.US, "%.2f", growthMultiple)}×",
                                        style = TabularMonoTextStyle.copy(
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color.White
                                        )
                                    )
                                }
                            }

                            Text(
                                text = fmtDcaCurrency(finalBalance),
                                style = TabularMonoTextStyle.copy(
                                    fontSize = 28.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = (-0.5).sp,
                                    color = dcaInk
                                )
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(innerWellShape)
                                        .background(Color.White.copy(alpha = 0.16f))
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = if (isId) "Modal Disetor" else "Contributed",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            color = dcaInkSubtle,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 10.5.sp
                                        )
                                    )
                                    Text(
                                        text = fmtDcaCurrency(finalContributed),
                                        style = TabularMonoTextStyle.copy(
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = dcaInk
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(innerWellShape)
                                        .background(Color.White.copy(alpha = 0.18f))
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = if (isId) "Bunga Majemuk" else "Compounding Gain",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            color = dcaInkSubtle,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 10.5.sp
                                        )
                                    )
                                    Text(
                                        text = "+${fmtDcaCurrency(totalGain)}",
                                        style = TabularMonoTextStyle.copy(
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF7CF29C)
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                }

                val dcaInputCard: @Composable (Modifier) -> Unit = { cardModifier ->
                    Ios3DCard(
                        cornerRadius = ConcentricTokens.HeroRadius,
                        elevation = 9.dp,
                        modifier = cardModifier
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = if (isId) "Simulasi DCA & Bunga Majemuk" else "DCA & Compounding Simulator",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = tpColors.textPrimary
                                )
                            )

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CalcInput(
                                    value = initialText,
                                    onValueChange = { initialText = it },
                                    label = if (isId) "Modal Awal (${currency.code})" else "Initial (${currency.code})",
                                    modifier = Modifier.weight(1f)
                                )
                                CalcInput(
                                    value = monthlyText,
                                    onValueChange = { monthlyText = it },
                                    label = if (isId) "Setor/Bln (${currency.code})" else "Monthly (${currency.code})",
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CalcInput(
                                    value = annualReturnText,
                                    onValueChange = { annualReturnText = it },
                                    label = if (isId) "Return / Tahun (%)" else "Annual Return (%)",
                                    modifier = Modifier.weight(1f)
                                )
                                CalcInput(
                                    value = yearsText,
                                    onValueChange = { yearsText = it },
                                    label = if (isId) "Durasi (Tahun)" else "Years",
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            TactileSliderControl(
                                label = if (isId) "Estimasi Imbal Hasil Tahunan" else "Expected Annual Return",
                                valueDisplay = "${(annualRate * 100.0).roundToInt().coerceIn(2, 30)}%",
                                value = (annualRate * 100.0).toFloat().coerceIn(2f, 30f),
                                valueRange = 2f..30f,
                                stepSize = 1f,
                                testTag = "dca_return_slider",
                                onValueSnapped = { snapped ->
                                    haptics.selectionTick()
                                    annualReturnText = snapped.roundToInt().toString()
                                },
                                onFinish = { haptics.tap() }
                            )

                            TactileSliderControl(
                                label = if (isId) "Jangka Waktu Investasi" else "Investment Horizon",
                                valueDisplay = "${years.coerceIn(1, 30)} ${if (isId) "Thn" else "Yrs"}",
                                value = years.toFloat().coerceIn(1f, 30f),
                                valueRange = 1f..30f,
                                stepSize = 1f,
                                testTag = "dca_years_slider",
                                onValueSnapped = { snapped ->
                                    haptics.selectionTick()
                                    yearsText = snapped.roundToInt().toString()
                                },
                                onFinish = { haptics.tap() }
                            )

                            val curveAccent = tpColors.blueAccent
                            val contribLineColor = tpColors.textMuted
                            Canvas(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(166.dp)
                                    .clip(RoundedCornerShape(ConcentricTokens.TileRadius))
                                    .background(if (tpColors.isDark) Color(0xFF07080B) else Color(0xFFF6F7FB))
                                    .padding(14.dp)
                            ) {
                                val w = size.width
                                val h = size.height
                                val maxVal = max(yearlyTotals.maxOfOrNull { it.second } ?: 1.0, 1.0)
                                val stepX = w / (yearlyTotals.size - 1).coerceAtLeast(1)

                                val valuePath = Path()
                                val fillPath = Path()
                                val contribPath = Path()

                                yearlyTotals.forEachIndexed { idx, (contrib, total) ->
                                    val x = idx * stepX
                                    val yTotal = h - (total / maxVal).toFloat().coerceIn(0f, 1f) * h
                                    val yContrib = h - (contrib / maxVal).toFloat().coerceIn(0f, 1f) * h
                                    if (idx == 0) {
                                        valuePath.moveTo(x, yTotal)
                                        fillPath.moveTo(x, h)
                                        fillPath.lineTo(x, yTotal)
                                        contribPath.moveTo(x, yContrib)
                                    } else {
                                        valuePath.lineTo(x, yTotal)
                                        fillPath.lineTo(x, yTotal)
                                        contribPath.lineTo(x, yContrib)
                                    }
                                }
                                fillPath.lineTo(w, h)
                                fillPath.close()

                                drawPath(
                                    path = fillPath,
                                    brush = Brush.verticalGradient(
                                        colors = listOf(curveAccent.copy(alpha = 0.28f), Color.Transparent),
                                        startY = 0f,
                                        endY = h
                                    )
                                )
                                drawPath(
                                    path = contribPath,
                                    color = contribLineColor,
                                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                                )
                                drawPath(
                                    path = valuePath,
                                    color = curveAccent,
                                    style = Stroke(width = 2.8.dp.toPx(), cap = StrokeCap.Round)
                                )
                            }
                        }
                    }
                }

                if (isWideTwoCol) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        dcaHeroCard(Modifier.weight(0.95f))
                        dcaInputCard(Modifier.weight(1.05f))
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        dcaHeroCard(Modifier.fillMaxWidth())
                        dcaInputCard(Modifier.fillMaxWidth())
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun CalcInput(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier
) {
    val tpColors = TradePulseTheme.colors
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = {
            Text(
                text = label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.5.sp)
            )
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = tpColors.textPrimary,
            unfocusedTextColor = tpColors.textPrimary,
            focusedBorderColor = tpColors.blueAccent,
            unfocusedBorderColor = tpColors.cardBorder,
            focusedLabelColor = tpColors.blueAccent,
            unfocusedLabelColor = tpColors.textMuted,
            cursorColor = tpColors.blueAccent
        ),
        modifier = modifier
    )
}

@Composable
private fun ResultChip(
    title: String,
    value: String,
    bg: Color,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val tpColors = TradePulseTheme.colors
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .padding(12.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall.copy(
                color = accent,
                fontWeight = FontWeight.Bold
            )
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = value,
            style = TabularMonoTextStyle.copy(
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = tpColors.textPrimary
            )
        )
    }
}

@Composable
private fun TactileSliderControl(
    label: String,
    valueDisplay: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    stepSize: Float,
    testTag: String,
    onValueSnapped: (Float) -> Unit,
    onFinish: () -> Unit
) {
    val tpColors = TradePulseTheme.colors
    val totalSteps = (((valueRange.endInclusive - valueRange.start) / stepSize).roundToInt() - 1).coerceAtLeast(0)
    var lastNotifiedStep by remember(valueRange, stepSize) {
        mutableIntStateOf(((value - valueRange.start) / stepSize).roundToInt())
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(tpColors.subtleSurface)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    color = tpColors.textMuted,
                    fontWeight = FontWeight.SemiBold
                )
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(tpColors.blueSoft)
                    .padding(horizontal = 9.dp, vertical = 2.5.dp)
            ) {
                Text(
                    text = valueDisplay,
                    style = TabularMonoTextStyle.copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = tpColors.blueOnSoft
                    )
                )
            }
        }
        Slider(
            value = value,
            onValueChange = { raw ->
                val stepIndex = ((raw - valueRange.start) / stepSize).roundToInt()
                val snapped = (valueRange.start + stepIndex * stepSize)
                    .coerceIn(valueRange.start, valueRange.endInclusive)
                if (stepIndex != lastNotifiedStep) {
                    lastNotifiedStep = stepIndex
                    onValueSnapped(snapped)
                }
            },
            onValueChangeFinished = onFinish,
            valueRange = valueRange,
            steps = totalSteps,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(testTag),
            colors = SliderDefaults.colors(
                thumbColor = tpColors.blueAccent,
                activeTrackColor = tpColors.blueAccent,
                inactiveTrackColor = tpColors.pillBg,
                activeTickColor = Color.Transparent,
                inactiveTickColor = Color.Transparent
            )
        )
    }
}
