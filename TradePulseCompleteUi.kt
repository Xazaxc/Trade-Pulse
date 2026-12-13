// ============================================================================
// TRADEPULSE — UNIFIED SINGLE-FILE JETPACK COMPOSE UI BLUEPRINT (KOTLIN)
// ============================================================================
// PURPOSE:
//   Single-file UI source of truth for visual redesign in Gemini / Gemini Canvas.
//   Contains ONLY the real TradePulse Android UI (Theme, Palette, Locked Logo,
//   Bottom Dock, 4 Screens, Charts, TimesFM Card, and Modal Sheets) — ZERO
//   external preview toolbars or debug controls.
//
// RULES FOR AI REDESIGN:
//   1. DO NOT MODIFY `TradePulseSquircleLogo` (keep exact squircle + 3 pillars + pulse wave).
//   2. DO NOT ADD any external switcher bar, debug toolbar, or "1, 2, 3, 4, 5 /
//      Download HTML" controls outside or inside the app UI.
//   3. Preserve Apple HIG (iOS 18 / WWDC25 Liquid Glass + ConcentricTokens) aesthetic,
//      Pure AMOLED Black (#000000) in Dark Mode, Classic Apple Blue (#007AFF / #0A84FF),
//      and True Stock-Chart Green (#34C759 light / #30D158 dark / #248A3D solid badge).
//   4. Keep the function & token names intact so redesign changes map 1:1 back to
//      app/src/main/java/com/example/ui/.
// ============================================================================

package com.example.ui.blueprint

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// ============================================================================
// 1. DESIGN SYSTEM TOKENS (Mapped 1:1 from Color.kt & Theme.kt)
// ============================================================================

object TradePulsePalette {
    // Light Mode — Apple HIG Grouped Canvas + True Stock-Chart Green
    val LightBlue = Color(0xFF007AFF)
    val LightBlueDeep = Color(0xFF004FC4)
    val LightBlueSoft = Color(0xFFEBF3FF)
    val LightGreen = Color(0xFF34C759)       // True iOS Stocks green
    val LightGreenInk = Color(0xFF1F7A36)
    val LightGreenBadge = Color(0xFF248A3D)
    val LightGreenSoft = Color(0xFFE6F7EC)
    val LightRed = Color(0xFFFF3B30)
    val LightRedInk = Color(0xFFAD1A1A)
    val LightRedSoft = Color(0xFFFDECEB)
    val LightAmber = Color(0xFFFF9500)
    val LightAmberInk = Color(0xFF753400)
    val LightAmberSoft = Color(0xFFFEF4E2)
    val LightCanvas = Color(0xFFF2F2F7)
    val LightCard = Color(0xFFFFFFFF)
    val LightBorder = Color(0xFFE5E5EA)
    val LightSubtle = Color(0xFFF2F2F7)
    val LightTextPrimary = Color(0xFF000000)
    val LightTextSecondary = Color(0xFF3C3C43)
    val LightTextMuted = Color(0xFF636366)

    // Dark Mode — Pure AMOLED Black + Official iOS Charcoal Elevations
    val DarkBlue = Color(0xFF0A84FF)
    val DarkBlueOnSoft = Color(0xFF64B5FF)
    val DarkBlueSoft = Color(0x330A84FF)
    val DarkGreen = Color(0xFF30D158)        // True iOS Dark Stocks green
    val DarkGreenBadge = Color(0xFF248A3D)
    val DarkGreenSoft = Color(0x2E30D158)
    val DarkRed = Color(0xFFFF453A)
    val DarkRedText = Color(0xFFFF6E66)
    val DarkRedSoft = Color(0x38FF453A)
    val DarkAmber = Color(0xFFFF9F0A)
    val DarkAmberText = Color(0xFFFFBD59)
    val DarkAmberSoft = Color(0x38FF9F0A)
    val DarkPurple = Color(0xFFC973FF)
    val DarkCanvas = Color(0xFF000000)       // Pure AMOLED Black
    val DarkCard = Color(0xFF1C1C1E)
    val DarkElevated = Color(0xFF2C2C2E)
    val DarkBorder = Color(0xFF2C2C2E)
    val DarkHairline = Color(0xFF38383A)
    val DarkTextPrimary = Color(0xFFFFFFFF)
    val DarkTextSecondary = Color(0xFFEBEBF5)
    val DarkTextMuted = Color(0xFFAEAEB2)

    // Institutional Pro Candlestick Chart (Always Obsidian)
    val ProChartBg = Color(0xFF0A0A0C)
    val ProChartSurface = Color(0xFF1A1A1C)
    val ProChartBorder = Color(0xFF2C2C2E)
    val ProChartGrid = Color(0xFF1F1F23)
    val ProChartBull = Color(0xFF30D158)
    val ProChartBear = Color(0xFFFF4D42)
    val ProChartRsi = Color(0xFFC084FC)

    // TimesFM Filled Risk / Target Cards (Dark Mode)
    val TimesFmDownsideBg = Color(0xFF581D1A)
    val TimesFmDownsideTitle = Color(0xFFFF8A80)
    val TimesFmUpsideBg = Color(0xFF1E5D35)
    val TimesFmUpsideTitle = Color(0xFF6EE79A)

    // Gold Card
    val GoldCardLightBg = Color(0xFFFFFCF3)
    val GoldCardLightBorder = Color(0xFFEED07D)
    val GoldCardDarkBg = Color(0xFF1C1910)
    val GoldCardDarkBorder = Color(0xFF6B5018)
}

object ConcentricRadii {
    val Hero = 30.dp
    val Card = 26.dp
    val Dock = 32.dp
    val Sheet = 30.dp
    val Tile = 18.dp
    val Well = 14.dp
    val Badge = 10.dp
}

@Immutable
data class UiColors(
    val isDark: Boolean,
    val canvasBg: Color,
    val cardBg: Color,
    val cardBorder: Color,
    val subtleSurface: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val blue: Color,
    val blueSoft: Color,
    val blueOnSoft: Color,
    val green: Color,
    val greenBadge: Color,
    val greenSoft: Color,
    val greenText: Color,
    val red: Color,
    val redSoft: Color,
    val redText: Color,
    val amberSoft: Color,
    val amberText: Color
)

fun uiColors(isDark: Boolean): UiColors = if (isDark) {
    UiColors(
        isDark = true,
        canvasBg = TradePulsePalette.DarkCanvas,
        cardBg = TradePulsePalette.DarkCard,
        cardBorder = TradePulsePalette.DarkBorder,
        subtleSurface = TradePulsePalette.DarkElevated,
        textPrimary = TradePulsePalette.DarkTextPrimary,
        textSecondary = TradePulsePalette.DarkTextSecondary,
        textMuted = TradePulsePalette.DarkTextMuted,
        blue = TradePulsePalette.DarkBlue,
        blueSoft = TradePulsePalette.DarkBlueSoft,
        blueOnSoft = TradePulsePalette.DarkBlueOnSoft,
        green = TradePulsePalette.DarkGreen,
        greenBadge = TradePulsePalette.DarkGreenBadge,
        greenSoft = TradePulsePalette.DarkGreenSoft,
        greenText = TradePulsePalette.DarkGreen,
        red = TradePulsePalette.DarkRed,
        redSoft = TradePulsePalette.DarkRedSoft,
        redText = TradePulsePalette.DarkRedText,
        amberSoft = TradePulsePalette.DarkAmberSoft,
        amberText = TradePulsePalette.DarkAmberText
    )
} else {
    UiColors(
        isDark = false,
        canvasBg = TradePulsePalette.LightCanvas,
        cardBg = TradePulsePalette.LightCard,
        cardBorder = TradePulsePalette.LightBorder,
        subtleSurface = TradePulsePalette.LightSubtle,
        textPrimary = TradePulsePalette.LightTextPrimary,
        textSecondary = TradePulsePalette.LightTextSecondary,
        textMuted = TradePulsePalette.LightTextMuted,
        blue = TradePulsePalette.LightBlue,
        blueSoft = TradePulsePalette.LightBlueSoft,
        blueOnSoft = TradePulsePalette.LightBlueDeep,
        green = TradePulsePalette.LightGreen,
        greenBadge = TradePulsePalette.LightGreenBadge,
        greenSoft = TradePulsePalette.LightGreenSoft,
        greenText = TradePulsePalette.LightGreenInk,
        red = TradePulsePalette.LightRed,
        redSoft = TradePulsePalette.LightRedSoft,
        redText = TradePulsePalette.LightRedInk,
        amberSoft = TradePulsePalette.LightAmberSoft,
        amberText = TradePulsePalette.LightAmberInk
    )
}

// ============================================================================
// 2. LOCKED BRAND EMBLEM — DO NOT MODIFY (Exact LiquidGlassHeader.kt Canvas)
// ============================================================================

@Composable
fun TradePulseSquircleLogo(
    isDark: Boolean,
    size: Dp = 44.dp,
    modifier: Modifier = Modifier
) {
    val corner = size * 0.28f
    Canvas(
        modifier = modifier
            .size(size)
            .shadow(if (isDark) 4.dp else 3.dp, RoundedCornerShape(corner))
            .clip(RoundedCornerShape(corner))
    ) {
        val w = this.size.width
        val h = this.size.height
        val r = w * 0.28f

        if (isDark) {
            drawRoundRect(
                brush = Brush.linearGradient(listOf(Color(0xFF222226), Color(0xFF161618), Color(0xFF0A0A0C))),
                cornerRadius = CornerRadius(r, r)
            )
            drawRoundRect(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF0A84FF).copy(alpha = 0.24f), Color.Transparent),
                    center = Offset(w * 0.72f, h * 0.28f),
                    radius = w * 0.72f
                ),
                cornerRadius = CornerRadius(r, r)
            )
        } else {
            drawRoundRect(
                brush = Brush.linearGradient(listOf(Color(0xFF0A84FF), Color(0xFF007AFF), Color(0xFF0051C3))),
                cornerRadius = CornerRadius(r, r)
            )
        }

        val barW = w * 0.095f
        val barBottom = h * 0.740f
        val pillars = listOf(
            Triple(w * 0.264f, h * 0.528f, if (isDark) Color(0xFF0058CC).copy(0.36f) else Color(0xFFBAE6FD).copy(0.30f)),
            Triple(w * 0.455f, h * 0.403f, if (isDark) Color(0xFF0A84FF).copy(0.52f) else Color(0xFFBAE6FD).copy(0.42f)),
            Triple(w * 0.646f, h * 0.278f, if (isDark) Color(0xFF64B5FF).copy(0.68f) else Color(0xFFE0F2FE).copy(0.56f))
        )
        pillars.forEach { (left, top, color) ->
            drawRoundRect(
                color = color,
                topLeft = Offset(left, top),
                size = Size(barW, barBottom - top),
                cornerRadius = CornerRadius(barW * 0.42f, barW * 0.42f)
            )
        }

        val pulsePath = Path().apply {
            moveTo(w * 0.229f, h * 0.618f)
            lineTo(w * 0.410f, h * 0.417f)
            lineTo(w * 0.535f, h * 0.535f)
            lineTo(w * 0.757f, h * 0.278f)
        }
        drawPath(
            path = pulsePath,
            brush = Brush.linearGradient(listOf(Color(0xFF0058CC), Color(0xFF0A84FF), Color(0xFF64B5FF))),
            style = Stroke(width = w * 0.064f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawCircle(color = Color(0xFFE0F7FF), radius = w * 0.043f, center = Offset(w * 0.757f, h * 0.278f))
    }
}

// ============================================================================
// 3. APP SHELL & NAVIGATION (3-Tab Floating Liquid Glass Dock — Hidden on Detail)
// ============================================================================

enum class MainTab(val label: String) {
    MARKETS("Pasar"),
    PORTFOLIO("Portofolio"),
    CALCULATOR("Kalkulator")
}

enum class ActiveModal { NONE, SETTINGS, ONBOARDING, PRICE_ALERT, NEWS_PREVIEW }

@Composable
fun TradePulseAppBlueprint() {
    var isDark by remember { mutableStateOf(true) }
    var currentTab by remember { mutableStateOf(MainTab.MARKETS) }
    var selectedAssetSymbol by remember { mutableStateOf<String?>(null) }
    var activeModal by remember { mutableStateOf(ActiveModal.NONE) }
    val c = uiColors(isDark)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(c.canvasBg)
    ) {
        if (selectedAssetSymbol != null) {
            AssetDetailScreenBlueprint(
                symbol = selectedAssetSymbol!!,
                colors = c,
                onBack = { selectedAssetSymbol = null },
                onOpenAlert = { activeModal = ActiveModal.PRICE_ALERT },
                onAddJournal = {
                    selectedAssetSymbol = null
                    currentTab = MainTab.PORTFOLIO
                }
            )
        } else {
            when (currentTab) {
                MainTab.MARKETS -> MarketsScreenBlueprint(
                    colors = c,
                    onSelectAsset = { selectedAssetSymbol = it },
                    onOpenSettings = { activeModal = ActiveModal.SETTINGS },
                    onOpenNews = { activeModal = ActiveModal.NEWS_PREVIEW },
                    onOpenPortfolio = { currentTab = MainTab.PORTFOLIO }
                )
                MainTab.PORTFOLIO -> PortfolioScreenBlueprint(
                    colors = c,
                    onSelectAsset = { selectedAssetSymbol = it },
                    onOpenOnboarding = { activeModal = ActiveModal.ONBOARDING }
                )
                MainTab.CALCULATOR -> CalculatorScreenBlueprint(
                    colors = c,
                    onOpenOnboarding = { activeModal = ActiveModal.ONBOARDING }
                )
            }

            // Floating 3-Tab Liquid Glass Bottom Dock (Hidden on Asset Detail)
            FloatingLiquidGlassNavBarBlueprint(
                selectedTab = currentTab,
                colors = c,
                onSelectTab = { currentTab = it },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 18.dp, vertical = 14.dp)
            )
        }

        // Authentic iOS Rounded Bottom Sheets (Settings, Onboarding, Alert, News)
        when (activeModal) {
            ActiveModal.SETTINGS -> SettingsSheetBlueprint(
                colors = c,
                isDark = isDark,
                onToggleTheme = { isDark = it },
                onDismiss = { activeModal = ActiveModal.NONE }
            )
            ActiveModal.ONBOARDING -> OnboardingSheetBlueprint(
                colors = c,
                onDismiss = { activeModal = ActiveModal.NONE }
            )
            ActiveModal.PRICE_ALERT -> PriceAlertSheetBlueprint(
                colors = c,
                symbol = selectedAssetSymbol ?: "NDX",
                onDismiss = { activeModal = ActiveModal.NONE }
            )
            ActiveModal.NEWS_PREVIEW -> NewsPreviewSheetBlueprint(
                colors = c,
                onDismiss = { activeModal = ActiveModal.NONE }
            )
            ActiveModal.NONE -> Unit
        }
    }
}

@Composable
fun FloatingLiquidGlassNavBarBlueprint(
    selectedTab: MainTab,
    colors: UiColors,
    onSelectTab: (MainTab) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(60.dp),
        shape = CircleShape,
        color = if (colors.isDark) Color(0xEA1C1C1E) else Color(0xF5FFFFFF),
        border = BorderStroke(1.dp, if (colors.isDark) Color(0x33FFFFFF) else colors.cardBorder),
        shadowElevation = if (colors.isDark) 20.dp else 14.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(4.5.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            MainTab.entries.forEach { tab ->
                val selected = tab == selectedTab
                val icon = when (tab) {
                    MainTab.MARKETS -> Icons.AutoMirrored.Rounded.ShowChart
                    MainTab.PORTFOLIO -> Icons.Rounded.AccountBalanceWallet
                    MainTab.CALCULATOR -> Icons.Rounded.Calculate
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(
                            if (selected) Brush.verticalGradient(listOf(Color(0xFF0A84FF), Color(0xFF0058CC)))
                            else Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent))
                        )
                        .clickable { onSelectTab(tab) },
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = icon,
                            contentDescription = tab.label,
                            tint = if (selected) Color.White else colors.textSecondary,
                            modifier = Modifier.size(19.dp)
                        )
                        Text(
                            text = tab.label,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (selected) Color.White else colors.textSecondary
                        )
                    }
                }
            }
        }
    }
}

// ============================================================================
// 4. SCREEN 1: MARKETS (MarketsScreen.kt + PersistentHoldingsSummaryWidget.kt)
// ============================================================================

@Composable
fun MarketsScreenBlueprint(
    colors: UiColors,
    onSelectAsset: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenNews: () -> Unit,
    onOpenPortfolio: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1A. LiquidGlassHeader (Locked Logo + Floating Glass Action Capsule)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TradePulseSquircleLogo(isDark = colors.isDark, size = 42.dp)
                    Column {
                        Text("Trade Pulse", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = colors.textPrimary)
                        Text("● Live • IDR", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = colors.greenText)
                    }
                }
                // Unified Liquid Glass Capsule: Search | IDR | Settings
                Surface(
                    shape = CircleShape,
                    color = if (colors.isDark) Color(0xDC1C1C1E) else Color(0xE8FFFFFF),
                    border = BorderStroke(1.dp, colors.cardBorder)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)) {
                        IconButton(onClick = {}, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Rounded.Search, "Cari Aset", tint = colors.textPrimary, modifier = Modifier.size(18.dp))
                        }
                        Text("IDR", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = colors.blue, modifier = Modifier.padding(horizontal = 6.dp))
                        IconButton(onClick = onOpenSettings, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Rounded.Settings, "Pengaturan", tint = colors.textPrimary, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }

        // 1B. LiveTickerTape
        item {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    Triple("NDX", "26,242", "+1.24%"),
                    Triple("IHSG", "7,412", "+0.84%"),
                    Triple("GOLD", "$2,748", "-0.41%"),
                    Triple("BTC", "$98,420", "+2.95%")
                ).forEach { (sym, price, chg) ->
                    Surface(
                        shape = CircleShape,
                        color = colors.cardBg,
                        border = BorderStroke(1.dp, colors.cardBorder),
                        modifier = Modifier.clickable { onSelectAsset(sym) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(sym, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                            Text(price, fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = colors.textSecondary)
                            Text(
                                chg,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (chg.startsWith("+")) colors.greenText else colors.redText
                            )
                        }
                    }
                }
            }
        }

        // 1C. PersistentHoldingsSummaryWidget (Blue Gradient Shell + Frosted Pure-White Inner Bento Well)
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(ConcentricRadii.Hero))
                    .background(
                        Brush.linearGradient(
                            if (colors.isDark) listOf(Color(0xFF0A58CA), Color(0xFF0047B3), Color(0xFF00358C))
                            else listOf(Color(0xFF007AFF), Color(0xFF0058D6), Color(0xFF0040A8))
                        )
                    )
                    .padding(14.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("RINGKASAN KEKAYAAN", fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                            Text("6 posisi (incl. Emas) • Sinkron 06:09", fontSize = 10.5.sp, color = Color.White.copy(0.88f))
                        }
                        Surface(
                            shape = CircleShape,
                            color = Color.White,
                            modifier = Modifier.clickable { onOpenPortfolio() }
                        ) {
                            Text(
                                "+ Tambah",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF004FC4),
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                            )
                        }
                    }

                    // Iconic Frosted White Inner Well
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color(0xF2FFFFFF)
                    ) {
                        Column(
                            modifier = Modifier.padding(13.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text("Total Kekayaan (Aset + Emas)", fontSize = 11.sp, color = Color(0xFF48484A))
                                    Text("Rp 184.650.000", fontSize = 23.sp, fontWeight = FontWeight.Black, fontFamily = FontFamily.Monospace, color = Color(0xFF111113))
                                }
                                Surface(shape = CircleShape, color = colors.greenBadge) {
                                    Text("+6.42%", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = Color.White, modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp))
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(
                                    Triple("Modal Pokok", "Rp 173,5 Jt", Color(0xFF111113)),
                                    Triple("Laba / Rugi", "+Rp 11,1 Jt", Color(0xFF1F7A36)),
                                    Triple("Emas Antam", "24.50 gr", Color(0xFF006BC4))
                                ).forEach { (k, v, ink) ->
                                    Surface(
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(12.dp),
                                        color = Color(0xFFF5F5F7)
                                    ) {
                                        Column(modifier = Modifier.padding(8.dp)) {
                                            Text(k, fontSize = 9.5.sp, color = Color(0xFF636366))
                                            Text(v, fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace, color = ink)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 1D. Psychology Pulse Strip + Fear & Greed Sentiment Card
        item {
            Surface(
                shape = RoundedCornerShape(ConcentricRadii.Card),
                color = colors.cardBg,
                border = BorderStroke(1.dp, colors.cardBorder)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text("INDEKS SENTIMEN PASAR", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = colors.textMuted)
                            Text("Greed • Skor 67 / 100", fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                        }
                        Surface(shape = CircleShape, color = colors.greenSoft) {
                            Text("● LIVE", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = colors.greenText, modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp))
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(CircleShape)
                            .background(Brush.horizontalGradient(listOf(Color(0xFFFF3B30), Color(0xFFFF9500), Color(0xFF34C759))))
                    )
                }
            }
        }

        // 1E. Grouped Asset List + News Preview Trigger
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("SAHAM GLOBAL (AS) & INDEKS", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = colors.textMuted)
                listOf(
                    Triple("NDX", "Nasdaq 100 Index", "26,242.63" to "+1.24%"),
                    Triple("NVDA", "NVIDIA Corporation", "$142.85" to "+3.18%"),
                    Triple("BBCA.JK", "Bank Central Asia Tbk", "Rp 10.275" to "+0.98%"),
                    Triple("XAU/USD", "Gold Spot / Antam", "$2,748.40" to "-0.41%")
                ).forEach { (sym, name, quote) ->
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = colors.cardBg,
                        border = BorderStroke(1.dp, colors.cardBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectAsset(sym) }
                    ) {
                        Row(
                            modifier = Modifier.padding(13.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(sym, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                                Text(name, fontSize = 11.5.sp, color = colors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(quote.first, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace, color = colors.textPrimary)
                                val pos = quote.second.startsWith("+")
                                Text(quote.second, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = if (pos) colors.greenText else colors.redText)
                            }
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))
                Surface(
                    shape = RoundedCornerShape(ConcentricRadii.Card),
                    color = colors.cardBg,
                    border = BorderStroke(1.dp, colors.cardBorder),
                    modifier = Modifier.fillMaxWidth().clickable { onOpenNews() }
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("BERITA & ANALISIS TERKINI", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = colors.blue)
                        Text("Saham Teknologi & Semikonduktor Menguat Jelang Data Inflasi AS", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                    }
                }
            }
        }
    }
}

// ============================================================================
// 5. SCREEN 2: ASSET DETAIL (Candlestick + RSI + TimesFM Forecast Card)
// ============================================================================

@Composable
fun AssetDetailScreenBlueprint(
    symbol: String,
    colors: UiColors,
    onBack: () -> Unit,
    onOpenAlert: () -> Unit,
    onAddJournal: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(2) } // 0: Gauge, 1: Proyeksi Candle, 2: Prediksi TimesFM
    var selectedHorizon by remember { mutableIntStateOf(14) } // 3 Hari, 7 Hari, 14 Hari

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 2A. Floating Liquid Glass Detail Header (Back | Cyan Avatar + Ticker | Glass Capsule)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = CircleShape,
                        color = colors.cardBg,
                        border = BorderStroke(1.dp, colors.cardBorder),
                        modifier = Modifier.size(40.dp).clickable { onBack() }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali", tint = colors.textPrimary)
                        }
                    }
                    Box(
                        modifier = Modifier.size(40.dp).clip(CircleShape).background(Color(0xFF29A8DF)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("100", fontSize = 12.sp, fontWeight = FontWeight.Black, color = Color.White)
                    }
                    Column {
                        Text(symbol, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = colors.textPrimary)
                        Text("Nasdaq 100 Index", fontSize = 12.sp, color = colors.textMuted)
                    }
                }

                // Unified Liquid Glass Action Capsule: Bookmark | Bell | Blue (+)
                Surface(shape = CircleShape, color = colors.cardBg, border = BorderStroke(1.dp, colors.cardBorder)) {
                    Row(modifier = Modifier.padding(horizontal = 4.dp)) {
                        IconButton(onClick = {}, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Rounded.BookmarkBorder, "Watchlist", tint = colors.textPrimary, modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = onOpenAlert, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Rounded.NotificationsNone, "Alert Harga", tint = colors.textPrimary, modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = onAddJournal, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Rounded.AddCircleOutline, "Tambah", tint = colors.blue, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }

        // 2B. Pro Obsidian Candlestick Chart + Volume + RSI(14)
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = TradePulsePalette.ProChartBg,
                border = BorderStroke(1.dp, TradePulsePalette.ProChartBorder)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("26,242.63", fontSize = 22.sp, fontWeight = FontWeight.Black, fontFamily = FontFamily.Monospace, color = Color.White)
                    Text("+321.45 (+1.24%) • EMA 20/50 • RSI(14) 58.4", fontSize = 11.sp, color = TradePulsePalette.ProChartBull)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(TradePulsePalette.ProChartSurface),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("NativeCandlestickChart + Volume + RSI(14) Canvas", fontSize = 11.sp, color = TradePulsePalette.DarkTextMuted)
                    }
                }
            }
        }

        // 2C. Exact Blue-Underline Text Tabs (Gauge Teknikal | Proyeksi Candle | Prediksi TimesFM)
        item {
            val tabs = listOf("Gauge Teknikal", "Proyeksi Candle", "Prediksi TimesFM")
            Row(modifier = Modifier.fillMaxWidth()) {
                tabs.forEachIndexed { idx, label ->
                    val active = idx == selectedTab
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { selectedTab = idx }
                            .padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            label,
                            fontSize = 12.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            color = if (active) colors.blue else colors.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(6.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.75f)
                                .height(2.5.dp)
                                .background(if (active) colors.blue else Color.Transparent, CircleShape)
                        )
                    }
                }
            }
        }

        // 2D. Prediksi Harga TimesFM Card (3 Hari / 7 Hari / 14 Hari + Downside/Upside Cards + Gemini AI Risk)
        item {
            Surface(
                shape = RoundedCornerShape(ConcentricRadii.Hero),
                color = colors.cardBg,
                border = BorderStroke(1.dp, colors.cardBorder)
            ) {
                Column(modifier = Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Prediksi Harga TimesFM", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = colors.textPrimary)
                            Text("Proyeksi $selectedHorizon hari ke depan (30 hari data)", fontSize = 11.sp, color = colors.textMuted)
                        }
                        Surface(shape = CircleShape, color = colors.redSoft) {
                            Text("↘ BEARISH", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = colors.redText, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
                        }
                    }

                    // Horizon Selector: 3 Hari | 7 Hari | 14 Hari
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.subtleSurface)
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(3, 7, 14).forEach { h ->
                            val sel = h == selectedHorizon
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(if (sel) colors.cardBg else Color.Transparent)
                                    .clickable { selectedHorizon = h }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("$h Hari", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (sel) colors.blue else colors.textMuted)
                            }
                        }
                    }

                    // Anti-Overlap Quantile Fan Canvas Placeholder
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(124.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(TradePulsePalette.ProChartSurface)
                            .padding(12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("TimesFM Quantile Fan Chart (q10 / q50 / q90 Collision-Free Labels)", fontSize = 11.sp, color = TradePulsePalette.DarkTextMuted)
                    }

                    // 3 Summary Metric Tiles
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            Triple("Target (q50)", "26,242.63", colors.textPrimary),
                            Triple("Exp. Return", "-0.27%", colors.redText),
                            Triple("Volatilitas", "2.59%", colors.amberText)
                        ).forEach { (k, v, ink) ->
                            Surface(modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp), color = colors.subtleSurface) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(k, fontSize = 10.sp, color = colors.textMuted)
                                    Text(v, fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace, color = ink)
                                }
                            }
                        }
                    }

                    // Deep Crimson Downside (q10) & Deep Emerald Upside (q90) Cards
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(18.dp),
                            color = if (colors.isDark) TradePulsePalette.TimesFmDownsideBg else TradePulsePalette.LightRedSoft
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Downside Risk (q10)", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (colors.isDark) TradePulsePalette.TimesFmDownsideTitle else colors.redText)
                                Text("25,123.94", fontSize = 16.sp, fontWeight = FontWeight.Black, fontFamily = FontFamily.Monospace, color = colors.textPrimary)
                                Text("Referensi Support / Stop-Loss", fontSize = 10.sp, color = colors.textMuted)
                            }
                        }
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(18.dp),
                            color = if (colors.isDark) TradePulsePalette.TimesFmUpsideBg else TradePulsePalette.LightGreenSoft
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Upside Target (q90)", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (colors.isDark) TradePulsePalette.TimesFmUpsideTitle else colors.greenText)
                                Text("27,361.32", fontSize = 16.sp, fontWeight = FontWeight.Black, fontFamily = FontFamily.Monospace, color = colors.textPrimary)
                                Text("Referensi Resistance / Take-Profit", fontSize = 10.sp, color = colors.textMuted)
                            }
                        }
                    }

                    // Analisis Risiko & Skenario AI Card
                    Surface(shape = RoundedCornerShape(16.dp), color = colors.subtleSurface) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("✨ Analisis Risiko & Skenario AI", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                                OutlinedButton(onClick = {}, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
                                    Text("Analisis", fontSize = 11.5.sp, color = colors.blue)
                                }
                            }
                            Text("Skenario dasar memperkirakan konsolidasi di dekat 26,242 dengan batas risiko utama di 25,123.", fontSize = 11.sp, color = colors.textMuted)
                        }
                    }
                }
            }
        }

        // 2E. Bottom Outlined CTA
        item {
            OutlinedButton(
                onClick = onAddJournal,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, colors.cardBorder)
            ) {
                Text("Catat Setup $symbol ke Jurnal Trading", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = colors.blue, modifier = Modifier.padding(vertical = 6.dp))
            }
        }
    }
}

// ============================================================================
// 6. SCREEN 3: PORTOFOLIO (Large Title + Blue Hero + All 6 Sub-Tabs)
// ============================================================================

@Composable
fun PortfolioScreenBlueprint(
    colors: UiColors,
    onSelectAsset: (String) -> Unit,
    onOpenOnboarding: () -> Unit
) {
    val subTabs = listOf("Kurva", "Pantau", "Kuant", "Jurnal", "Psikologi", "Emas")
    var selectedSubTab by remember { mutableIntStateOf(0) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("Portofolio", fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, color = colors.textPrimary)
                    Text("6 posisi aktif • 12 pantauan", fontSize = 12.sp, color = colors.textMuted)
                }
                TextButton(onClick = onOpenOnboarding) {
                    Text("? Cara Pakai", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = colors.blue)
                }
            }
        }

        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(ConcentricRadii.Hero))
                    .background(Brush.linearGradient(listOf(Color(0xFF0A58CA), Color(0xFF0047B3), Color(0xFF00358C))))
                    .padding(16.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Total Nilai Portofolio", fontSize = 13.sp, color = Color.White.copy(0.88f))
                        Surface(shape = CircleShape, color = colors.greenBadge) {
                            Text("+8.75%", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = Color.White, modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp))
                        }
                    }
                    Text("$12,480.50", fontSize = 28.sp, fontWeight = FontWeight.Black, fontFamily = FontFamily.Monospace, color = Color.White)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp), color = Color.White.copy(0.14f)) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text("Modal Investasi", fontSize = 10.5.sp, color = Color.White.copy(0.8f))
                                Text("$11,476.00", fontSize = 13.5.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                            }
                        }
                        Surface(modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp), color = Color.White.copy(0.14f)) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text("Keuntungan / P&L", fontSize = 10.5.sp, color = Color.White.copy(0.8f))
                                Text("+$1,004.50", fontSize = 13.5.sp, fontWeight = FontWeight.ExtraBold, color = TradePulsePalette.DarkGreen)
                            }
                        }
                    }
                }
            }
        }

        item {
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                subTabs.forEachIndexed { idx, title ->
                    val sel = idx == selectedSubTab
                    Surface(
                        shape = CircleShape,
                        color = if (sel) colors.blue else colors.cardBg,
                        border = BorderStroke(1.dp, if (sel) colors.blue else colors.cardBorder),
                        modifier = Modifier.clickable { selectedSubTab = idx }
                    ) {
                        Text(title, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (sel) Color.White else colors.textSecondary, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
                    }
                }
            }
        }

        item {
            Surface(shape = RoundedCornerShape(ConcentricRadii.Card), color = colors.cardBg, border = BorderStroke(1.dp, colors.cardBorder)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val activeTitle = when (selectedSubTab) {
                        0 -> "Kurva Pertumbuhan Portofolio (+14.2%)"
                        1 -> "Heatmap Watchlist (1D • Classic Stock Green/Red)"
                        2 -> "Analitik Kuantitatif (Sharpe 1.84 • VaR 95% -$248)"
                        3 -> "Jurnal Trading & Evaluasi Setup"
                        4 -> "Studio Psikologi & Prediksi Live (Skor 86/100)"
                        else -> "Pelacak Emas Antam & Digital (24.50 gr)"
                    }
                    Text(activeTitle, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                    Text("Ketuk aset untuk melihat chart & prediksi TimesFM.", fontSize = 12.sp, color = colors.textMuted, modifier = Modifier.clickable { onSelectAsset("NVDA") })
                }
            }
        }
    }
}

// ============================================================================
// 7. SCREEN 4: KALKULATOR (Ukuran Posisi & Simulasi DCA)
// ============================================================================

@Composable
fun CalculatorScreenBlueprint(
    colors: UiColors,
    onOpenOnboarding: () -> Unit
) {
    var modeDca by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("Kalkulator", fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, color = colors.textPrimary)
                    Text("Ukuran Posisi & Disiplin Risiko", fontSize = 12.sp, color = colors.textMuted)
                }
                TextButton(onClick = onOpenOnboarding) { Text("? Cara Pakai", color = colors.blue) }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(colors.subtleSurface).padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf("Ukuran Posisi" to false, "Simulasi DCA" to true).forEach { (title, dca) ->
                    val sel = modeDca == dca
                    Box(
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(11.dp)).background(if (sel) colors.cardBg else Color.Transparent).clickable { modeDca = dca }.padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(title, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = if (sel) colors.blue else colors.textMuted)
                    }
                }
            }
        }

        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(ConcentricRadii.Hero))
                    .background(Brush.linearGradient(listOf(Color(0xFF0A58CA), Color(0xFF0047B3), Color(0xFF00358C))))
                    .padding(16.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(if (modeDca) "Estimasi Nilai Akhir (10 Thn)" else "Ukuran Posisi Disarankan", fontSize = 13.sp, color = Color.White.copy(0.88f))
                        Surface(shape = CircleShape, color = colors.greenBadge) {
                            Text(if (modeDca) "2.84×" else "R:R 1:2.50", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = Color.White, modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp))
                        }
                    }
                    Text(if (modeDca) "Rp 682.400.000" else "45 Lot (4,500 lbr)", fontSize = 27.sp, fontWeight = FontWeight.Black, fontFamily = FontFamily.Monospace, color = Color.White)
                }
            }
        }
    }
}

// ============================================================================
// 8. AUTHENTIC iOS BOTTOM SHEETS (Settings, Onboarding, Price Alert, News)
// ============================================================================

@Composable
fun SettingsSheetBlueprint(
    colors: UiColors,
    isDark: Boolean,
    onToggleTheme: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(0.55f)), contentAlignment = Alignment.BottomCenter) {
        Surface(
            modifier = Modifier.fillMaxWidth().fillMaxHeight(0.88f),
            shape = RoundedCornerShape(topStart = ConcentricRadii.Sheet, topEnd = ConcentricRadii.Sheet),
            color = colors.canvasBg
        ) {
            LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Pengaturan", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = colors.textPrimary)
                        TextButton(onClick = onDismiss) { Text("Selesai", color = colors.blue, fontWeight = FontWeight.Bold) }
                    }
                }
                item {
                    Surface(shape = RoundedCornerShape(ConcentricRadii.Card), color = colors.cardBg, border = BorderStroke(1.dp, colors.cardBorder)) {
                        Row(modifier = Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Mode Gelap (AMOLED)", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                            Switch(checked = isDark, onCheckedChange = onToggleTheme)
                        }
                    }
                }
                item {
                    Surface(shape = RoundedCornerShape(ConcentricRadii.Card), color = colors.cardBg, border = BorderStroke(1.dp, colors.cardBorder)) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Cadangan Cloud (Firebase Google Sign-In)", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                            Text("Sinkronisasi otomatis Portofolio, Watchlist & Jurnal.", fontSize = 11.5.sp, color = colors.textMuted)
                            Button(onClick = {}, shape = CircleShape) { Text("Masuk Google") }
                        }
                    }
                }
                item {
                    Surface(shape = RoundedCornerShape(ConcentricRadii.Card), color = colors.cardBg, border = BorderStroke(1.dp, colors.cardBorder)) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("TradePulse v2.1.0 • GitHub Releases", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                            Text("Asisten Makro Hybrid AI • Perisai Anti-Crash Aktif (100%)", fontSize = 11.5.sp, color = colors.greenText)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun OnboardingSheetBlueprint(colors: UiColors, onDismiss: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(0.55f)), contentAlignment = Alignment.BottomCenter) {
        Surface(shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp), color = colors.canvasBg, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Selamat Datang di TradePulse", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = colors.textPrimary)
                Text("Saham Global, IDX, Kripto & Emas Real-Time dengan Candlestick Pro, Prediksi TimesFM, Kalkulator Lot, dan Cadangan Cloud Google.", fontSize = 13.sp, color = colors.textMuted)
                Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth(), shape = CircleShape) { Text("Mulai Sekarang") }
            }
        }
    }
}

@Composable
fun PriceAlertSheetBlueprint(colors: UiColors, symbol: String, onDismiss: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(0.55f)), contentAlignment = Alignment.BottomCenter) {
        Surface(shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp), color = colors.canvasBg, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Atur Alert Harga $symbol", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = colors.textPrimary)
                Text("Target Naik: 27,000.00 • Target Turun: 25,500.00", fontSize = 13.sp, fontFamily = FontFamily.Monospace, color = colors.textSecondary)
                Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth(), shape = CircleShape) { Text("Simpan Alert") }
            }
        }
    }
}

@Composable
fun NewsPreviewSheetBlueprint(colors: UiColors, onDismiss: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(0.55f)), contentAlignment = Alignment.BottomCenter) {
        Surface(shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp), color = colors.canvasBg, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Berita Pasar • NDX", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = colors.blue)
                Text("Saham Teknologi & Semikonduktor Menguat Menjelang Rilis Data Inflasi AS", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth(), shape = CircleShape) { Text("Selesai") }
            }
        }
    }
}
