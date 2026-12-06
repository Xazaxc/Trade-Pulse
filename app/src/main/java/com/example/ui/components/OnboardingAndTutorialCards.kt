package com.example.ui.components

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.CandlestickChart
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.AppleSystemBlue
import com.example.ui.theme.ConcentricTokens
import com.example.ui.theme.TabularMonoTextStyle
import com.example.ui.theme.TradePulseTheme
import com.example.util.AppLanguage
import kotlinx.coroutines.launch

/**
 * Persistent preferences store for:
 * 1. First-Launch Welcome Pop-Up Overlay (with scrollable Image Carousel, Interactive Hotspots, and Complete Read Requirement)
 * 2. Per-Tab Contextual Tutorial Guides (Pasar, Portofolio + sub-tabs, Kalkulator)
 * 3. First-Time Stock / Chart Selection Guide (shown ONCE the very first time the user selects ANY stock/asset, and hidden for all subsequent stock selections)
 */
object OnboardingPreferencesStore {
    private const val PREFS_NAME = "tradepulse_onboarding_prefs_v1"
    private const val KEY_FIRST_INSTALL_COMPLETED = "has_completed_first_install_onboarding"
    private const val KEY_TAB_TUTORIAL_PREFIX = "dismissed_tutorial_tab_"
    private const val KEY_FIRST_STOCK_CHART_TUTORIAL_SEEN = "has_seen_first_stock_chart_tutorial"

    fun hasCompletedFirstInstallOnboarding(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_FIRST_INSTALL_COMPLETED, false)
    }

    fun setFirstInstallOnboardingCompleted(context: Context, completed: Boolean) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_FIRST_INSTALL_COMPLETED, completed).apply()
    }

    fun isTabTutorialDismissed(context: Context, tabKey: String): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean("$KEY_TAB_TUTORIAL_PREFIX$tabKey", false)
    }

    fun setTabTutorialDismissed(context: Context, tabKey: String, dismissed: Boolean) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean("$KEY_TAB_TUTORIAL_PREFIX$tabKey", dismissed).apply()
    }

    fun hasSeenFirstStockChartTutorial(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_FIRST_STOCK_CHART_TUTORIAL_SEEN, false)
    }

    fun setFirstStockChartTutorialSeen(context: Context, seen: Boolean) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_FIRST_STOCK_CHART_TUTORIAL_SEEN, seen).apply()
    }

    fun resetAllTutorials(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().clear().apply()
    }
}

data class TutorialSectionSpec(
    val titleId: String,
    val titleEn: String,
    val stepsId: List<String>,
    val stepsEn: List<String>
)

private data class OnboardingCarouselSlide(
    val titleId: String,
    val titleEn: String,
    val badgeId: String,
    val badgeEn: String,
    val descriptionId: String,
    val descriptionEn: String,
    val howToId: String,
    val howToEn: String,
    val icon: ImageVector,
    val accentColor: Color,
    val imageResId: Int
)

private data class InteractiveNavigationHotspot(
    val id: String,
    val labelId: String,
    val labelEn: String,
    val locationBadgeId: String,
    val locationBadgeEn: String,
    val detailTitleId: String,
    val detailTitleEn: String,
    val detailBodyId: String,
    val detailBodyEn: String,
    val icon: ImageVector,
    val accentColor: Color
)

/**
 * Full-screen mandatory First-Launch Pop-Up Overlay that sits in front of the entire app window.
 * Blocks all background clicks and intercepts the system Back button so the user cannot navigate
 * anywhere in the app until they read through the slides and tap "Saya Paham & Masuk" (or explicitly
 * tap "Lewati / Skip").
 */
@Composable
fun FirstLaunchMandatoryPopupOverlay(
    language: AppLanguage,
    onCompleteOrSkip: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Intercept hardware/gesture Back press while mandatory pop-up is visible
    androidx.activity.compose.BackHandler(enabled = true) {
        // Intentionally blocked: user must read & confirm or tap Skip inside the pop-up
    }

    val tpColors = TradePulseTheme.colors
    val scrimColor = if (tpColors.isDark) {
        Color(0xDE050A14)
    } else {
        Color(0xA80F172A)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("first_launch_mandatory_popup_overlay"),
        contentAlignment = Alignment.Center
    ) {
        // Dedicated full-screen dimmed scrim that blocks all background touches without merging card semantics
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(scrimColor)
                .clickable(
                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                    indication = null,
                    onClick = { /* Block background taps so user cannot leave pop-up */ }
                )
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            contentAlignment = Alignment.Center
        ) {
            FirstInstallOnboardingShowcaseCard(
                language = language,
                onDismissOk = onCompleteOrSkip,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 500.dp)
                    .heightIn(max = 720.dp)
            )
        }
    }
}

/**
 * First-Launch Welcome Pop-Up Card featuring:
 * 1. Scrollable / Swipeable Image Carousel (`onboarding_image_carousel`) with 4 bespoke Apple HIG illustrations.
 * 2. Interactive Navigation Hotspots (`onboarding_hotspot_0`..`4`) for key navigation elements.
 * 3. Forced-read step progression with Previous, Next, Skip, and final completion confirmation.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FirstInstallOnboardingShowcaseCard(
    language: AppLanguage,
    onDismissOk: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isId = language == AppLanguage.ID
    val tpColors = TradePulseTheme.colors
    val scrollState = rememberScrollState()
    val coroutineScope = rememberCoroutineScope()

    val carouselSlides = remember {
        listOf(
            OnboardingCarouselSlide(
                titleId = "Pasar Real-Time & Proyeksi Candlestick Masa Depan",
                titleEn = "Real-Time Markets & Future Candlestick Projection",
                badgeId = "LANGKAH 1/4 • PASAR & CHART",
                badgeEn = "STEP 1/4 • MARKETS & CHART",
                descriptionId = "Pantau Saham IDX, Saham AS, Kripto 24/7, dan Emas Spot dengan grafik Candlestick interaktif, indikator teknikal (EMA, BB, ATR, RSI, MACD), serta proyeksi candle masa depan berbasis ansambel ARIMA, Prophet, LSTM & Transformer.",
                descriptionEn = "Monitor live IDX & US Stocks, 24/7 Crypto, and Spot Gold with interactive Candlestick charts, technical indicators (EMA, BB, ATR, RSI, MACD), and multi-model future candle projections.",
                howToId = "Cara Pakai: Pilih filter kategori di Tab Pasar, lalu ketuk aset apa pun untuk membuka Chart Candlestick, Indikator, dan Proyeksi Candle.",
                howToEn = "How to Use: Pick a category filter in Markets tab, then tap any asset to open its Candlestick Chart, Indicators, and Projections.",
                icon = Icons.Rounded.CandlestickChart,
                accentColor = AppleSystemBlue,
                imageResId = R.drawable.img_ob_markets_chart_1796386543579
            ),
            OnboardingCarouselSlide(
                titleId = "Ringkasan Kekayaan & Pelacak Emas Digital + Fisik Antam",
                titleEn = "Wealth Summary & Digital + Physical Antam Gold Tracker",
                badgeId = "LANGKAH 2/4 • PORTOFOLIO & EMAS",
                badgeEn = "STEP 2/4 • PORTFOLIO & GOLD",
                descriptionId = "Kelola kekayaan lintas aset dalam satu layar. Tab Emas memisahkan Emas Digital (Pegadaian Digital, Treasury, Tokopedia, Lakuemas, IndoGold, atau Spot XAU/IDR) dan Emas Fisik (Antam, Galeri 24, UBS) dengan hitungan harga aplikasi & Unrealized P/L otomatis.",
                descriptionEn = "Track total wealth across every asset class. The Gold tab separates Digital Gold apps (Pegadaian, Treasury, Tokopedia, Lakuemas, IndoGold, Spot XAU/IDR) and Physical Gold (Antam, Galeri 24, UBS) with automatic platform P/L.",
                howToId = "Cara Pakai: Buka Tab Portofolio -> sub-tab 'Emas', tekan + Digital atau + Fisik, pilih aplikasi tempat Anda membeli, lalu isi gram & harga beli.",
                howToEn = "How to Use: Open Portfolio -> 'Gold' sub-tab, tap + Digital or + Physical, pick your app/issuer, then enter grams & cost basis.",
                icon = Icons.Rounded.WorkspacePremium,
                accentColor = Color(0xFFD97706),
                imageResId = R.drawable.img_ob_gold_antam_1796386544135
            ),
            OnboardingCarouselSlide(
                titleId = "Trading Plan Otomatis, Kuantitatif (VaR) & Kalkulator Lot",
                titleEn = "Automated Trading Plan, Quant VaR & Lot Risk Calculator",
                badgeId = "LANGKAH 3/4 • RENCANA & RISIKO",
                badgeEn = "STEP 3/4 • PLAN & RISK",
                descriptionId = "Setiap saham menyediakan Trading Plan siap pakai (Zona Entry, Stop Loss, Target TP1/TP2), analisis risiko portofolio Value at Risk (VaR 95%) & Sharpe Ratio, serta Kalkulator Lot Risiko & Simulasi DCA Compounding.",
                descriptionEn = "Every stock includes a ready-to-use Trading Plan (Entry Zone, Stop Loss, TP1/TP2), portfolio Value at Risk (95% VaR) & Sharpe Ratio analytics, plus a Position Lot Risk & DCA Compounding Calculator.",
                howToId = "Cara Pakai: Di layar saham ketuk tab 'Trading Plan' untuk level Entry/SL/TP, lalu gunakan Tab Kalkulator di bawah untuk hitung lot aman.",
                howToEn = "How to Use: Inside any stock screen tap 'Trading Plan' for Entry/SL/TP levels, then use the bottom Calculator tab for safe lot sizing.",
                icon = Icons.Rounded.Insights,
                accentColor = Color(0xFF0284C7),
                imageResId = R.drawable.img_ob_quant_plan_1796386544939
            ),
            OnboardingCarouselSlide(
                titleId = "Self-Learning Adaptif, Jurnal Trading & Studio Psikologi",
                titleEn = "Adaptive Self-Learning, Trading Journal & Mindset Studio",
                badgeId = "LANGKAH 4/4 • AI & PSIKOLOGI",
                badgeEn = "STEP 4/4 • AI & MINDSET",
                descriptionId = "Otak self-learning TradePulse terus mengumpulkan data pasar real-time secara cerdas, memverifikasi hasil proyeksi candlestick, dan mengkalibrasi akurasi otomatis—dilengkapi Jurnal Trading & Studio Psikologi untuk menjaga disiplin.",
                descriptionEn = "TradePulse's self-learning engine continuously gathers high-value market data, verifies live candlestick outcomes, and sharpens calibration—paired with a Trading Journal & Psychology Studio to keep you disciplined.",
                howToId = "Cara Pakai: Di Tab Portofolio buka 'Jurnal' untuk mencatat transaksi (ketuk tombol biru untuk ringkasan) atau 'Psikologi' untuk Prediksi Live.",
                howToEn = "How to Use: In Portfolio open 'Journal' to log trades (tap the blue button for insights) or 'Mindset' for Live Predictions.",
                icon = Icons.Rounded.Psychology,
                accentColor = Color(0xFF059669),
                imageResId = R.drawable.img_ob_mind_brain_1796386544738
            )
        )
    }

    val interactiveHotspots = remember {
        listOf(
            InteractiveNavigationHotspot(
                id = "markets_tab",
                labelId = "Tab Pasar & Saham",
                labelEn = "Markets & Stocks Tab",
                locationBadgeId = "NAVIGASI BAWAH KIRI",
                locationBadgeEn = "BOTTOM-LEFT NAV",
                detailTitleId = "Hotspot: Tab Pasar & Filter Saham (IDX / AS / Kripto / Emas)",
                detailTitleEn = "Hotspot: Markets Tab & Stock Filters (IDX / US / Crypto / Gold)",
                detailBodyId = "Menampilkan Ringkasan Kekayaan di bagian atas, Indeks Fear & Greed, serta daftar harga saham real-time. Ketuk pil kategori (Saham AS, Saham IDX, Kripto, Emas & Komoditas) untuk menyaring aset, lalu ketuk saham apa pun untuk membuka grafik dan analisisnya.",
                detailBodyEn = "Displays your Wealth Summary at the top, Fear & Greed Index, and real-time stock quotes. Tap category pills (US Stocks, IDX Stocks, Crypto, Gold & Commodities) to filter assets, then tap any stock to open its chart and analysis.",
                icon = Icons.Rounded.ShowChart,
                accentColor = AppleSystemBlue
            ),
            InteractiveNavigationHotspot(
                id = "portfolio_tab",
                labelId = "Tab Portofolio",
                labelEn = "Portfolio Tab",
                locationBadgeId = "NAVIGASI BAWAH TENGAH",
                locationBadgeEn = "BOTTOM-CENTER NAV",
                detailTitleId = "Hotspot: Tab Portofolio (Kurva, Pantau, Kuant, Jurnal, Psikologi, Emas)",
                detailTitleEn = "Hotspot: Portfolio Tab (Growth, Watch, Quant, Journal, Mindset, Gold)",
                detailBodyId = "Pusat kendali seluruh aset Anda. Memiliki 6 sub-tab: (1) Kurva Pertumbuhan & Daftar Aset, (2) Pantauan & Heatmap, (3) Kuantitatif VaR & Rebalance, (4) Jurnal Trading, (5) Psikologi & Prediksi Live, serta (6) Pelacak Emas Digital & Fisik Lintas Aplikasi.",
                detailBodyEn = "Command center for all your holdings with 6 sub-tabs: (1) Growth Curve & Holdings, (2) Watchlist & Heatmap, (3) Quant VaR & Rebalance, (4) Trading Journal, (5) Mindset & Live Prediction, and (6) Multi-Platform Digital & Physical Gold Tracker.",
                icon = Icons.Rounded.AccountBalanceWallet,
                accentColor = Color(0xFF0284C7)
            ),
            InteractiveNavigationHotspot(
                id = "trading_plan_hotspot",
                labelId = "Chart & Trading Plan",
                labelEn = "Chart & Trading Plan",
                locationBadgeId = "LAYAR DETAIL SAHAM",
                locationBadgeEn = "STOCK DETAIL SCREEN",
                detailTitleId = "Hotspot: Chart Candlestick Interaktif & Tab Trading Plan",
                detailTitleEn = "Hotspot: Interactive Candlestick Chart & Trading Plan Tab",
                detailBodyId = "Muncul saat Anda mengetuk saham apa pun. Di bagian atas terdapat grafik Candlestick interaktif (dengan tombol indikator EMA, Vol, BB, ATR Stop, RSI, MACD yang bisa diaktifkan dari nol). Di bagian bawah terdapat 4 tab: Ringkasan AI, Berita, Teknikal (Proyeksi Candle 100%), dan Trading Plan (Zona Entry, Stop Loss, Target TP1/TP2).",
                detailBodyEn = "Opens when you tap any stock. The top features an interactive Candlestick chart (with toggleable EMA, Vol, BB, ATR Stop, RSI, MACD indicators starting clean from zero). Below are 4 tabs: Summary, News, Technicals (100% Candle Projection), and Trading Plan (Entry Zone, Stop Loss, TP1/TP2).",
                icon = Icons.Rounded.CandlestickChart,
                accentColor = Color(0xFF7C3AED)
            ),
            InteractiveNavigationHotspot(
                id = "gold_tracker_hotspot",
                labelId = "Pelacak Emas",
                labelEn = "Gold Tracker",
                locationBadgeId = "PORTOFOLIO -> TAB EMAS",
                locationBadgeEn = "PORTFOLIO -> GOLD TAB",
                detailTitleId = "Hotspot: Portofolio Emas Digital & Fisik Lintas Aplikasi",
                detailTitleEn = "Hotspot: Multi-Platform Digital & Physical Gold",
                detailBodyId = "Menghitung Emas Digital (Pegadaian, Treasury, Tokopedia, Lakuemas, IndoGold, Spot) dan Emas Fisik (Antam, Galeri 24, UBS) sesuai tarif & spread masing-masing penerbit. Tekan + Digital atau + Fisik, pilih aplikasinya, lalu simpan gram & harga beli.",
                detailBodyEn = "Calculates Digital Gold (Pegadaian, Treasury, Tokopedia, Lakuemas, IndoGold, Spot) and Physical Gold (Antam, Galeri 24, UBS) with issuer-calibrated pricing & spreads. Tap + Digital or + Physical, pick your platform, and save your position.",
                icon = Icons.Rounded.WorkspacePremium,
                accentColor = Color(0xFFD97706)
            ),
            InteractiveNavigationHotspot(
                id = "calculator_tab",
                labelId = "Tab Kalkulator",
                labelEn = "Calculator Tab",
                locationBadgeId = "NAVIGASI BAWAH KANAN",
                locationBadgeEn = "BOTTOM-RIGHT NAV",
                detailTitleId = "Hotspot: Tab Kalkulator Risiko Posisi & Simulasi DCA",
                detailTitleEn = "Hotspot: Position Risk Calculator & DCA Planner Tab",
                detailBodyId = "Menghitung ukuran posisi (lot/lembar) yang aman agar kerugian tidak melebihi batas risiko harian Anda, sekaligus menyediakan kalkulator simulasi tabungan rutin (DCA & Bunga Majemuk).",
                detailBodyEn = "Calculates safe position sizing (lots/shares) so losses never exceed your risk budget, plus a recurring investment (DCA & Compounding) simulator.",
                icon = Icons.Rounded.Calculate,
                accentColor = Color(0xFF059669)
            )
        )
    }

    val pagerState = rememberPagerState(pageCount = { carouselSlides.size })
    var selectedHotspotIndex by remember { mutableIntStateOf(0) }

    val isOnFirstSlide = pagerState.currentPage == 0
    val isOnLastSlide = pagerState.currentPage == carouselSlides.lastIndex
    val activeAccent = carouselSlides[pagerState.currentPage].accentColor

    val pulseTransition = rememberInfiniteTransition(label = "hotspot_pulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(950),
            repeatMode = RepeatMode.Reverse
        ),
        label = "hotspot_scale"
    )

    val outerBrush = if (tpColors.isDark) {
        Brush.verticalGradient(listOf(Color(0xFF171D28), Color(0xFF10141D)))
    } else {
        Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFF6F8FC)))
    }
    val cardBorderColor = if (tpColors.isDark) {
        Color.White.copy(alpha = 0.12f)
    } else {
        Color(0xFFDCE4F0)
    }
    val iOSCapBg = if (tpColors.isDark) Color.White.copy(alpha = 0.10f) else Color(0xFFEEF2F8)
    val iOSCapBorder = if (tpColors.isDark) Color.White.copy(alpha = 0.10f) else Color(0xFFD5DFEE)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(spring(stiffness = Spring.StiffnessMediumLow))
            .testTag("first_install_onboarding_card"),
        shape = RoundedCornerShape(28.dp),
        color = Color.Transparent,
        border = BorderStroke(width = 0.85.dp, color = cardBorderColor),
        shadowElevation = 24.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(outerBrush)
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Sleek iOS Header matching screenshot (Squircle Icon + Title + Capsule Dismiss Pill)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(11.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(activeAccent.copy(alpha = if (tpColors.isDark) 0.20f else 0.12f))
                            .border(
                                width = 0.75.dp,
                                color = activeAccent.copy(alpha = 0.30f),
                                shape = RoundedCornerShape(12.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = activeAccent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = if (isId) {
                                "Selamat Datang di TradePulse"
                            } else {
                                "Welcome to TradePulse"
                            },
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = tpColors.textPrimary,
                                letterSpacing = (-0.3).sp
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isId) {
                                "Panduan Fitur • Langkah ${pagerState.currentPage + 1} dari ${carouselSlides.size}"
                            } else {
                                "Feature Tour • Step ${pagerState.currentPage + 1} of ${carouselSlides.size}"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Medium,
                                color = tpColors.textSecondary
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Sleek iOS Translucent Capsule Skip Pill (matches "× Tutup" style in screenshot)
                Surface(
                    onClick = onDismissOk,
                    shape = CircleShape,
                    color = iOSCapBg,
                    border = BorderStroke(0.75.dp, iOSCapBorder),
                    modifier = Modifier
                        .heightIn(min = 36.dp)
                        .testTag("onboarding_skip_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = if (isId) "Lewati panduan" else "Skip guide",
                            tint = tpColors.textSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (isId) "Lewati" else "Skip",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                color = tpColors.textPrimary
                            ),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            // Sleek iOS Segmented Step Track
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(if (tpColors.isDark) Color(0xFF0B0F17) else Color(0xFFEAEEF6))
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                carouselSlides.indices.forEach { idx ->
                    val barColor = when {
                        idx == pagerState.currentPage -> activeAccent
                        idx < pagerState.currentPage -> activeAccent.copy(alpha = 0.45f)
                        else -> Color.Transparent
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(barColor)
                            .clickable {
                                coroutineScope.launch {
                                    pagerState.animateScrollToPage(idx)
                                }
                            }
                            .testTag("onboarding_carousel_dot_$idx")
                    )
                }
            }

            // 2. Scrollable Middle Showcase: Full-Bleed Hero Carousel + Interactive Hotspots
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .heightIn(max = 480.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (tpColors.isDark) Color(0xFF0C121C) else Color(0xFFF3F6FB))
                    .verticalScroll(scrollState)
                    .padding(10.dp)
                    .testTag("onboarding_scroll_container"),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 2A. Swipeable Apple HIG Showcase Carousel
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("onboarding_image_carousel"),
                    pageSpacing = 10.dp
                ) { pageIndex ->
                    val slide = carouselSlides[pageIndex]
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("onboarding_feature_card_$pageIndex"),
                        shape = RoundedCornerShape(18.dp),
                        color = if (tpColors.isDark) Color(0xFF151F2E) else Color.White,
                        border = BorderStroke(
                            width = 0.85.dp,
                            color = if (tpColors.isDark) slide.accentColor.copy(alpha = 0.28f) else Color(0xFFE5EAF3)
                        ),
                        shadowElevation = if (tpColors.isDark) 0.dp else 1.5.dp
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            // Full-bleed crisp 16:9 bespoke artwork with subtle glass overlay
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(158.dp)
                                    .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
                            ) {
                                Image(
                                    painter = painterResource(id = slide.imageResId),
                                    contentDescription = if (isId) slide.titleId else slide.titleEn,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                // Subtle top & bottom gradient scrim for crystal-clear badge contrast
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.verticalGradient(
                                                colors = listOf(
                                                    Color(0x450B1220),
                                                    Color.Transparent,
                                                    Color(0x8A0B1220)
                                                )
                                            )
                                        )
                                )
                                Surface(
                                    shape = CircleShape,
                                    color = Color(0xCC0F172A),
                                    border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.25f)),
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(10.dp)
                                ) {
                                    Text(
                                        text = if (isId) slide.badgeId else slide.badgeEn,
                                        style = TabularMonoTextStyle.copy(
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color.White
                                        ),
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = slide.accentColor.copy(alpha = 0.92f),
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = slide.icon,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(
                                            text = "${pageIndex + 1} / ${carouselSlides.size}",
                                            style = TabularMonoTextStyle.copy(
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = Color.White
                                            )
                                        )
                                    }
                                }
                            }

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 13.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = if (isId) slide.titleId else slide.titleEn,
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontWeight = FontWeight.ExtraBold,
                                        color = tpColors.textPrimary,
                                        lineHeight = 19.sp
                                    )
                                )

                                Text(
                                    text = if (isId) slide.descriptionId else slide.descriptionEn,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = tpColors.textSecondary,
                                        fontSize = 12.sp,
                                        lineHeight = 17.5.sp
                                    )
                                )

                                // Clean Apple HIG Inset "Cara Pakai" Callout
                                Surface(
                                    shape = RoundedCornerShape(11.dp),
                                    color = slide.accentColor.copy(alpha = if (tpColors.isDark) 0.14f else 0.08f),
                                    border = BorderStroke(
                                        width = 0.85.dp,
                                        color = slide.accentColor.copy(alpha = if (tpColors.isDark) 0.32f else 0.22f)
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.Top,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.TouchApp,
                                            contentDescription = null,
                                            tint = slide.accentColor,
                                            modifier = Modifier
                                                .padding(top = 1.dp)
                                                .size(15.dp)
                                        )
                                        Text(
                                            text = if (isId) slide.howToId else slide.howToEn,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                color = tpColors.textPrimary,
                                                fontWeight = FontWeight.SemiBold,
                                                lineHeight = 16.sp
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 2B. Interactive Navigation Hotspots Section
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (tpColors.isDark) Color(0xFF141D2B) else Color.White,
                    border = BorderStroke(1.dp, tpColors.cardBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("onboarding_hotspots_section")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Radar,
                                contentDescription = null,
                                tint = activeAccent,
                                modifier = Modifier
                                    .size(17.dp)
                                    .scale(pulseScale)
                            )
                            Text(
                                text = if (isId) {
                                    "Peta Hotspot Navigasi (Ketuk Menu untuk Lihat Fungsi)"
                                } else {
                                    "Interactive Navigation Hotspots (Tap Any Menu)"
                                },
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    color = tpColors.textPrimary
                                )
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            interactiveHotspots.forEachIndexed { idx, hotspot ->
                                val isSelected = selectedHotspotIndex == idx
                                Surface(
                                    shape = CircleShape,
                                    color = if (isSelected) {
                                        hotspot.accentColor
                                    } else {
                                        hotspot.accentColor.copy(alpha = if (tpColors.isDark) 0.16f else 0.09f)
                                    },
                                    border = BorderStroke(
                                        width = if (isSelected) 1.4.dp else 0.9.dp,
                                        color = if (isSelected) Color.White.copy(alpha = 0.7f) else hotspot.accentColor.copy(alpha = 0.38f)
                                    ),
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .clickable { selectedHotspotIndex = idx }
                                        .testTag("onboarding_hotspot_$idx")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .scale(if (isSelected) pulseScale else 1f)
                                                .clip(CircleShape)
                                                .background(if (isSelected) Color.White else hotspot.accentColor)
                                        )
                                        Icon(
                                            imageVector = hotspot.icon,
                                            contentDescription = null,
                                            tint = if (isSelected) Color.White else hotspot.accentColor,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = if (isId) hotspot.labelId else hotspot.labelEn,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.ExtraBold,
                                                color = if (isSelected) Color.White else tpColors.textPrimary
                                            )
                                        )
                                    }
                                }
                            }
                        }

                        val activeHotspot = interactiveHotspots[selectedHotspotIndex]
                        Surface(
                            shape = RoundedCornerShape(13.dp),
                            color = activeHotspot.accentColor.copy(alpha = if (tpColors.isDark) 0.14f else 0.07f),
                            border = BorderStroke(1.dp, activeHotspot.accentColor.copy(alpha = 0.30f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("onboarding_hotspot_detail_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(11.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = activeHotspot.accentColor.copy(alpha = 0.18f)
                                ) {
                                    Text(
                                        text = if (isId) activeHotspot.locationBadgeId else activeHotspot.locationBadgeEn,
                                        style = TabularMonoTextStyle.copy(
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = activeHotspot.accentColor
                                        ),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                                Text(
                                    text = if (isId) activeHotspot.detailTitleId else activeHotspot.detailTitleEn,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = FontWeight.ExtraBold,
                                        color = tpColors.textPrimary
                                    )
                                )
                                Text(
                                    text = if (isId) activeHotspot.detailBodyId else activeHotspot.detailBodyEn,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = tpColors.textSecondary,
                                        fontSize = 11.5.sp,
                                        lineHeight = 16.sp
                                    )
                                )
                            }
                        }
                    }
                }
            }

            // 3. Sleek iOS Bottom Controls: Soft Frosted Pill Prev + Vibrant iOS System Action Pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = {
                        if (!isOnFirstSlide) {
                            coroutineScope.launch {
                                pagerState.animateScrollToPage(pagerState.currentPage - 1)
                            }
                        }
                    },
                    enabled = !isOnFirstSlide,
                    shape = CircleShape,
                    color = iOSCapBg.copy(alpha = if (isOnFirstSlide) 0.45f else 1f),
                    border = BorderStroke(0.75.dp, iOSCapBorder),
                    modifier = Modifier
                        .weight(0.92f)
                        .heightIn(min = 46.dp)
                        .testTag("onboarding_carousel_prev_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = null,
                            tint = if (isOnFirstSlide) tpColors.textMuted else tpColors.textPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = if (isId) "Sebelumnya" else "Previous",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                color = if (isOnFirstSlide) tpColors.textMuted else tpColors.textPrimary
                            ),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                if (!isOnLastSlide) {
                    Button(
                        onClick = {
                            coroutineScope.launch {
                                pagerState.animateScrollToPage(pagerState.currentPage + 1)
                            }
                        },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AppleSystemBlue,
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 11.dp),
                        modifier = Modifier
                            .weight(1.38f)
                            .heightIn(min = 46.dp)
                            .testTag("onboarding_carousel_next_button")
                    ) {
                        Text(
                            text = if (isId) {
                                "Lanjut (${pagerState.currentPage + 1}/${carouselSlides.size})"
                            } else {
                                "Next (${pagerState.currentPage + 1}/${carouselSlides.size})"
                            },
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            softWrap = false
                        )
                        Spacer(Modifier.width(5.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                } else {
                    Button(
                        onClick = onDismissOk,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF059669),
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 11.dp),
                        modifier = Modifier
                            .weight(1.38f)
                            .heightIn(min = 46.dp)
                            .testTag("onboarding_dismiss_ok_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (isId) "Saya Paham & Masuk" else "I Understand, Enter",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.Bold
                            ),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}

private data class StockTabGuidePage(
    val tabKey: String,
    val tabLabelId: String,
    val tabLabelEn: String,
    val headlineId: String,
    val headlineEn: String,
    val icon: ImageVector,
    val accentColor: Color,
    val highlightsId: List<Pair<String, String>>,
    val highlightsEn: List<Pair<String, String>>
)

/**
 * Full-screen modal Pop-Up Overlay explaining the Stock Detail screen organized cleanly PER TAB
 * (Grafik & Indikator, Ringkasan, Berita, Teknikal, Trading Plan).
 * Shown automatically once the first time the user opens any stock/asset, never again afterward.
 */
@Composable
fun FirstTimeStockChartPopupOverlay(
    assetSymbol: String,
    language: AppLanguage,
    onDismissOnceAndForAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    androidx.activity.compose.BackHandler(enabled = true) {
        onDismissOnceAndForAll()
    }

    val tpColors = TradePulseTheme.colors
    val scrimColor = if (tpColors.isDark) Color(0xDE050A14) else Color(0xA80F172A)

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("first_stock_chart_popup_overlay"),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(scrimColor)
                .clickable(
                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                    indication = null,
                    onClick = { /* Modal overlay: user interacts with tabs or taps Tutup */ }
                )
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            contentAlignment = Alignment.Center
        ) {
            FirstTimeStockChartTutorialCard(
                assetSymbol = assetSymbol,
                language = language,
                onDismissOnceAndForAll = onDismissOnceAndForAll,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 500.dp)
                    .heightIn(max = 660.dp)
            )
        }
    }
}

/**
 * Sleek Apple HIG Pop-Up Card for Stock Detail onboarding organized strictly PER TAB:
 * - Tab 0: Grafik (Candlestick, Preset Indikator dari Nol & Tombol Aksi Atas)
 * - Tab 1: Ringkasan (Sinyal Beli/Jual, Rezim Pasar & Psikologi)
 * - Tab 2: Berita (Berita Aset Real-Time & Label Sentimen)
 * - Tab 3: Teknikal (Gauge Indikator, Proyeksi Candle Masa Depan & Backtest)
 * - Tab 4: Trading Plan (Zona Entry, Stop Loss, TP1/TP2 & R:R)
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FirstTimeStockChartTutorialCard(
    assetSymbol: String,
    language: AppLanguage,
    onDismissOnceAndForAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isId = language == AppLanguage.ID
    val tpColors = TradePulseTheme.colors
    val coroutineScope = rememberCoroutineScope()

    val tabPages = remember(assetSymbol) {
        listOf(
            StockTabGuidePage(
                tabKey = "chart",
                tabLabelId = "Grafik",
                tabLabelEn = "Chart",
                headlineId = "Grafik Candlestick & Indikator $assetSymbol",
                headlineEn = "$assetSymbol Candlestick Chart & Overlays",
                icon = Icons.Rounded.CandlestickChart,
                accentColor = AppleSystemBlue,
                highlightsId = listOf(
                    "Preset Bersih dari Nol" to "EMA dan Volume sengaja dimulai nonaktif. Ketuk pil EMA, Vol, atau Indikator (BB 20, ATR Stop, RSI, MACD, S/R, Fibonacci) untuk menyalakan.",
                    "Gestur & Timeframe" to "Cubit layar untuk zoom, geser untuk riwayat, ketuk satu bar candle untuk baca OHLC, dan pilih timeframe 1D hingga ALL (plus 1S Live).",
                    "Kapsul Aksi Atas Kanan" to "Gunakan ikon Pita untuk Watchlist, Lonceng untuk Price Alert otomatis, dan tombol '+' untuk mencatat ke Portofolio."
                ),
                highlightsEn = listOf(
                    "Zero-Preset Clean Start" to "EMA and Volume begin disabled for clarity. Toggle EMA, Vol, or Indicators (BB 20, ATR Stop, RSI, MACD, S/R, Fibonacci) as needed.",
                    "Chart Gestures & Timeframes" to "Pinch to zoom, drag for history, tap any bar to inspect OHLC values, and switch 1D through ALL (plus 1S Live).",
                    "Top-Right Action Capsule" to "Tap Bookmark for Watchlist, Bell for automated Price Alerts, and '+' to record directly into your Portfolio."
                )
            ),
            StockTabGuidePage(
                tabKey = "summary",
                tabLabelId = "Ringkasan",
                tabLabelEn = "Summary",
                headlineId = "Tab Ringkasan AI & Skor Keyakinan",
                headlineEn = "Summary Tab & Confidence Verdict",
                icon = Icons.Rounded.AutoAwesome,
                accentColor = Color(0xFF0284C7),
                highlightsId = listOf(
                    "Keputusan Sinyal Utama" to "Menampilkan status Beli, Tahan, atau Jual beserta skor keyakinan gabungan dari seluruh modul kuantitatif dan teknikal.",
                    "Pembaca Rezim Pasar" to "Mendeteksi otomatis apakah $assetSymbol sedang dalam fase Trending Kuat, Sideways, atau Volatilitas Tinggi.",
                    "Penjaga Disiplin Mindset" to "Menampilkan pengingat psikologi trading agar Anda tidak FOMO saat masuk posisi."
                ),
                highlightsEn = listOf(
                    "Primary Signal Verdict" to "Displays Buy, Hold, or Sell ratings backed by a composite confidence score across technical and quant modules.",
                    "Market Regime Detector" to "Automatically identifies whether $assetSymbol is Trending, Ranging, or in High Volatility.",
                    "Mindset Discipline Guardrail" to "Surfaces tailored psychology reminders before you commit capital."
                )
            ),
            StockTabGuidePage(
                tabKey = "news",
                tabLabelId = "Berita",
                tabLabelEn = "News",
                headlineId = "Tab Berita Khusus $assetSymbol",
                headlineEn = "$assetSymbol Dedicated News Tab",
                icon = Icons.Rounded.MenuBook,
                accentColor = Color(0xFF059669),
                highlightsId = listOf(
                    "Berita Spesifik Emiten" to "Menyaring berita terbaru yang relevan langsung dengan pergerakan $assetSymbol dan sektornya.",
                    "Label Sentimen Otomatis" to "Setiap judul diberi tanda sentimen Bullish, Netral, atau Bearish berbasis pemrosesan bahasa alami.",
                    "Baca Cepat di Dalam App" to "Ketuk berita mana saja untuk membaca ringkasan isi artikel tanpa harus keluar dari layar."
                ),
                highlightsEn = listOf(
                    "Asset-Specific Headlines" to "Filters live market news directly tied to $assetSymbol and its macro catalysts.",
                    "Instant Sentiment Badges" to "Each headline is tagged Bullish, Neutral, or Bearish using on-device NLP scoring.",
                    "In-App Article Excerpt" to "Tap any news card to preview key takeaways cleanly inside the app."
                )
            ),
            StockTabGuidePage(
                tabKey = "technical",
                tabLabelId = "Teknikal",
                tabLabelEn = "Technical",
                headlineId = "Tab Teknikal & Proyeksi Candle Masa Depan",
                headlineEn = "Technical Tab & Future Candle Projection",
                icon = Icons.Rounded.Insights,
                accentColor = Color(0xFF7C3AED),
                highlightsId = listOf(
                    "Proyeksi Candle Masa Depan" to "Menggabungkan ARIMA, Prophet, Linear, LSTM & Transformer untuk memproyeksikan arah candle (mode Standar Bar & Per-Detik 100%).",
                    "Riwayat Pola Candlestick" to "Mendeteksi pola seperti Engulfing, Hammer, atau Doji lengkap dengan statistik probabilitas keberhasilan historisnya.",
                    "Gauge & Backtest Walk-Forward" to "Lihat skor gabungan RSI/MACD/Trend serta uji akurasi strategi secara historis sebelum dipakai."
                ),
                highlightsEn = listOf(
                    "Future Candle Projection" to "Combines ARIMA, Prophet, Linear, LSTM & Transformer ensembles to project future candles (Standard Bar & 100% Per-Second).",
                    "Candlestick Pattern History" to "Identifies Engulfing, Hammer, and Doji formations with historical win-rate context.",
                    "Multi-Indicator & Backtest" to "Inspect unified RSI/MACD/Trend gauges and walk-forward validation metrics."
                )
            ),
            StockTabGuidePage(
                tabKey = "plan",
                tabLabelId = "Trading Plan",
                tabLabelEn = "Trading Plan",
                headlineId = "Tab Trading Plan Presisi (Entry, SL & TP)",
                headlineEn = "Precision Trading Plan Tab (Entry, SL & TP)",
                icon = Icons.Rounded.WorkspacePremium,
                accentColor = Color(0xFFD97706),
                highlightsId = listOf(
                    "Zona Entry Ideal" to "Menghitung rentang harga beli optimal berdasarkan level Support dinamis dan ATR agar tidak mengejar harga pucuk.",
                    "Stop Loss (SL) & Take Profit (TP1/TP2)" to "Menyediakan batas risiko (SL) dan target profit bertahap yang dihitung otomatis mengikuti volatilitas saham.",
                    "Rasio Risk/Reward & Jurnal" to "Menampilkan perbandingan imbal hasil vs risiko (R:R) serta tombol cepat untuk mencatat eksekusi ke Jurnal."
                ),
                highlightsEn = listOf(
                    "Optimal Entry Zone" to "Computes ideal accumulation ranges anchored to dynamic Support and ATR volatility.",
                    "Stop Loss & TP1/TP2 Targets" to "Provides volatility-calibrated protective Stop Loss and staged Take Profit levels.",
                    "Risk/Reward & Quick Journal" to "Displays exact R:R ratios with 1-tap logging straight to your Trading Journal."
                )
            )
        )
    }

    val pagerState = rememberPagerState(pageCount = { tabPages.size })
    val activePage = tabPages[pagerState.currentPage]
    val activeAccent = activePage.accentColor
    val isFirstTab = pagerState.currentPage == 0
    val isLastTab = pagerState.currentPage == tabPages.lastIndex

    val cardBrush = if (tpColors.isDark) {
        Brush.verticalGradient(listOf(Color(0xFF171D28), Color(0xFF10141D)))
    } else {
        Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFF6F8FC)))
    }
    val iOSBorder = if (tpColors.isDark) Color.White.copy(alpha = 0.12f) else Color(0xFFDCE4F0)
    val iOSCapBg = if (tpColors.isDark) Color.White.copy(alpha = 0.10f) else Color(0xFFEEF2F8)
    val iOSCapBorder = if (tpColors.isDark) Color.White.copy(alpha = 0.10f) else Color(0xFFD5DFEE)
    val iOSSegTrackBg = if (tpColors.isDark) Color(0xFF0B0F17) else Color(0xFFEAEEF6)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(spring(stiffness = Spring.StiffnessMediumLow))
            .testTag("first_stock_chart_tutorial_card"),
        shape = RoundedCornerShape(28.dp),
        color = Color.Transparent,
        border = BorderStroke(width = 0.85.dp, color = iOSBorder),
        shadowElevation = 24.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(cardBrush)
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Sleek iOS Header matching screenshot (Squircle Icon + Title + Capsule "× Tutup" Pill)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(11.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(activeAccent.copy(alpha = if (tpColors.isDark) 0.20f else 0.12f))
                            .border(
                                width = 0.75.dp,
                                color = activeAccent.copy(alpha = 0.30f),
                                shape = RoundedCornerShape(12.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = activePage.icon,
                            contentDescription = null,
                            tint = activeAccent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = if (isId) {
                                "Panduan Saham $assetSymbol"
                            } else {
                                "$assetSymbol Screen Guide"
                            },
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = tpColors.textPrimary,
                                letterSpacing = (-0.3).sp
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isId) {
                                "Tab ${pagerState.currentPage + 1} dari ${tabPages.size} • Penjelasan per tab"
                            } else {
                                "Tab ${pagerState.currentPage + 1} of ${tabPages.size} • Per-tab guide"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Medium,
                                color = tpColors.textSecondary
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Sleek iOS Capsule "× Tutup" button matching screenshot
                Surface(
                    onClick = onDismissOnceAndForAll,
                    shape = CircleShape,
                    color = iOSCapBg,
                    border = BorderStroke(0.75.dp, iOSCapBorder),
                    modifier = Modifier
                        .heightIn(min = 36.dp)
                        .testTag("close_first_stock_chart_tutorial_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = if (isId) "Tutup panduan saham" else "Close stock guide",
                            tint = tpColors.textSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (isId) "Tutup" else "Close",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                color = tpColors.textPrimary
                            ),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            // 2. iOS Segmented Pill Selector inside frosted track (Grafik, Ringkasan, Berita, Teknikal, Trading Plan)
            Surface(
                shape = CircleShape,
                color = iOSSegTrackBg,
                border = BorderStroke(0.75.dp, iOSBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    tabPages.forEachIndexed { idx, tabSpec ->
                        val isSelected = pagerState.currentPage == idx
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (isSelected) AppleSystemBlue else Color.Transparent)
                                .clickable {
                                    coroutineScope.launch {
                                        pagerState.animateScrollToPage(idx)
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                                .testTag("stock_tutorial_tab_$idx"),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = tabSpec.icon,
                                    contentDescription = null,
                                    tint = if (isSelected) Color.White else tpColors.textSecondary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = if (isId) tabSpec.tabLabelId else tabSpec.tabLabelEn,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) Color.White else tpColors.textSecondary
                                    ),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }

            // 3. Per-Tab Swipeable Content Card
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .testTag("stock_tutorial_pager"),
                pageSpacing = 10.dp
            ) { pageIdx ->
                val spec = tabPages[pageIdx]
                val rows = if (isId) spec.highlightsId else spec.highlightsEn
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = if (tpColors.isDark) Color(0xFF0E1624) else Color.White,
                    border = BorderStroke(
                        width = 0.9.dp,
                        color = if (tpColors.isDark) spec.accentColor.copy(alpha = 0.26f) else Color(0xFFE3EAF4)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("stock_tutorial_page_$pageIdx")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 300.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(13.dp),
                        verticalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        Text(
                            text = if (isId) spec.headlineId else spec.headlineEn,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.ExtraBold,
                                color = spec.accentColor
                            )
                        )

                        rows.forEachIndexed { rowIdx, (title, body) ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = spec.accentColor.copy(alpha = if (tpColors.isDark) 0.11f else 0.06f),
                                border = BorderStroke(
                                    width = 0.65.dp,
                                    color = spec.accentColor.copy(alpha = 0.20f)
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 9.dp),
                                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .padding(top = 1.dp)
                                            .size(20.dp)
                                            .clip(CircleShape)
                                            .background(spec.accentColor.copy(alpha = 0.18f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "${rowIdx + 1}",
                                            style = TabularMonoTextStyle.copy(
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = spec.accentColor
                                            )
                                        )
                                    }
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = title,
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontWeight = FontWeight.Bold,
                                                color = tpColors.textPrimary
                                            )
                                        )
                                        Text(
                                            text = body,
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                fontSize = 11.5.sp,
                                                lineHeight = 16.sp,
                                                color = tpColors.textSecondary
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 4. Footer Note + Clean Prev / Next / Dismiss Controls
            Text(
                text = if (isId) {
                    "Panduan ini muncul 1x saja di awal dan tidak tampil lagi pada saham berikutnya."
                } else {
                    "This guide appears once and won't show again on other stocks."
                },
                style = MaterialTheme.typography.labelSmall.copy(
                    color = tpColors.textMuted,
                    fontSize = 10.5.sp
                )
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = {
                        if (!isFirstTab) {
                            coroutineScope.launch {
                                pagerState.animateScrollToPage(pagerState.currentPage - 1)
                            }
                        }
                    },
                    enabled = !isFirstTab,
                    shape = CircleShape,
                    color = iOSCapBg.copy(alpha = if (isFirstTab) 0.45f else 1f),
                    border = BorderStroke(0.75.dp, iOSCapBorder),
                    modifier = Modifier
                        .weight(0.95f)
                        .heightIn(min = 44.dp)
                        .testTag("stock_tutorial_prev_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = null,
                            tint = if (isFirstTab) tpColors.textMuted else tpColors.textPrimary,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (isId) "Kembali" else "Prev",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                color = if (isFirstTab) tpColors.textMuted else tpColors.textPrimary
                            ),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                if (!isLastTab) {
                    Surface(
                        onClick = {
                            coroutineScope.launch {
                                pagerState.animateScrollToPage(pagerState.currentPage + 1)
                            }
                        },
                        shape = CircleShape,
                        color = AppleSystemBlue.copy(alpha = if (tpColors.isDark) 0.22f else 0.12f),
                        border = BorderStroke(0.85.dp, AppleSystemBlue.copy(alpha = 0.42f)),
                        modifier = Modifier
                            .weight(1.0f)
                            .heightIn(min = 44.dp)
                            .testTag("stock_tutorial_next_button")
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)) {
                            Text(
                                text = if (isId) "Lanjut" else "Next",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = if (tpColors.isDark) Color(0xFF60A5FA) else AppleSystemBlue
                                ),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                Button(
                    onClick = onDismissOnceAndForAll,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AppleSystemBlue,
                        contentColor = Color.White
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 9.dp),
                    modifier = Modifier
                        .weight(if (isLastTab) 1.35f else 1.05f)
                        .heightIn(min = 44.dp)
                        .testTag("dismiss_first_stock_chart_tutorial_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (isId) "Mengerti" else "Got It",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

/**
 * Per-Tab Contextual How-To Guide Banner shown when the user visits or switches to a tab
 * (Pasar/Saham, Portofolio & sub-tabs, or Kalkulator).
 * When [showReopenPillWhenDismissed] is false, dismissing hides the banner completely cleanly.
 */
@Composable
fun ContextualTabTutorialBanner(
    tabKey: String,
    titleId: String,
    titleEn: String,
    stepsId: List<String>,
    stepsEn: List<String>,
    language: AppLanguage,
    isDismissed: Boolean,
    onDismiss: () -> Unit,
    onReopen: () -> Unit,
    onReopenFullShowcase: (() -> Unit)? = null,
    showReopenPillWhenDismissed: Boolean = true,
    modifier: Modifier = Modifier
) {
    if (isDismissed && !showReopenPillWhenDismissed) return

    val isId = language == AppLanguage.ID
    val tpColors = TradePulseTheme.colors

    Column(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(spring(stiffness = Spring.StiffnessMediumLow))
    ) {
        if (isDismissed) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onReopenFullShowcase != null) {
                    Surface(
                        shape = CircleShape,
                        color = tpColors.subtleSurface,
                        border = BorderStroke(0.75.dp, tpColors.cardBorder),
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(onClick = onReopenFullShowcase)
                            .testTag("reopen_full_onboarding_$tabKey")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MenuBook,
                                contentDescription = null,
                                tint = tpColors.blueAccent,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = if (isId) "Pop-Up Panduan Awal" else "Welcome Guide",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    color = tpColors.textSecondary,
                                    fontSize = 10.5.sp
                                )
                            )
                        }
                    }
                    Spacer(Modifier.width(6.dp))
                }

                Surface(
                    shape = CircleShape,
                    color = tpColors.blueSoft,
                    border = BorderStroke(0.75.dp, tpColors.blueAccent.copy(alpha = 0.25f)),
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(onClick = onReopen)
                        .testTag("reopen_tab_tutorial_$tabKey")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.HelpOutline,
                            contentDescription = null,
                            tint = tpColors.blueOnSoft,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = if (isId) "Tata Cara Tab Ini" else "How to Use Tab",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = tpColors.blueOnSoft,
                                fontSize = 10.5.sp
                            )
                        )
                    }
                }
            }
        } else {
            AnimatedVisibility(
                visible = !isDismissed,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                val bannerBrush = if (tpColors.isDark) {
                    Brush.verticalGradient(listOf(Color(0xFF171D28), Color(0xFF121721)))
                } else {
                    Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFF6F8FC)))
                }
                val bannerBorder = if (tpColors.isDark) Color.White.copy(alpha = 0.12f) else Color(0xFFDCE4F0)
                val closePillBg = if (tpColors.isDark) Color.White.copy(alpha = 0.10f) else Color(0xFFEEF2F8)
                val closePillBorder = if (tpColors.isDark) Color.White.copy(alpha = 0.10f) else Color(0xFFD5DFEE)

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("contextual_tab_tutorial_$tabKey"),
                    shape = RoundedCornerShape(22.dp),
                    color = Color.Transparent,
                    border = BorderStroke(0.85.dp, bannerBorder),
                    shadowElevation = if (tpColors.isDark) 6.dp else 2.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(bannerBrush)
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(AppleSystemBlue.copy(alpha = if (tpColors.isDark) 0.20f else 0.12f))
                                        .border(
                                            0.75.dp,
                                            AppleSystemBlue.copy(alpha = 0.30f),
                                            RoundedCornerShape(10.dp)
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        tint = if (tpColors.isDark) Color(0xFF60A5FA) else AppleSystemBlue,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Text(
                                    text = if (isId) titleId else titleEn,
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = tpColors.textPrimary,
                                        fontSize = 14.sp,
                                        lineHeight = 18.sp
                                    ),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            Surface(
                                onClick = onDismiss,
                                shape = CircleShape,
                                color = closePillBg,
                                border = BorderStroke(0.75.dp, closePillBorder),
                                modifier = Modifier
                                    .heightIn(min = 34.dp)
                                    .testTag("dismiss_tab_tutorial_$tabKey")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = if (isId) "Tutup" else "Close",
                                        tint = tpColors.textSecondary,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = if (isId) "Tutup" else "Close",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            color = tpColors.textPrimary
                                        ),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = tpColors.hairline.copy(alpha = 0.65f))

                        val steps = if (isId) stepsId else stepsEn
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            steps.forEach { step ->
                                Text(
                                    text = step,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = tpColors.textSecondary,
                                        fontSize = 12.sp,
                                        lineHeight = 17.sp
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
