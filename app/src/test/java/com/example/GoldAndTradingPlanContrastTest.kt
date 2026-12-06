package com.example

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.data.AssetCategory
import com.example.data.ChartTimeframe
import com.example.data.MarketAssetSnapshot
import com.example.data.ResolvedAsset
import com.example.data.SymbolResolver
import com.example.domain.Candle
import com.example.domain.StrategyMode
import com.example.domain.TechnicalEngine
import com.example.ui.components.GlobalMarketsDashboardCard
import com.example.ui.components.MarketAssetRowContent
import com.example.ui.screens.AssetDetailScreen
import com.example.ui.theme.AppleAmberDark
import com.example.ui.theme.AppleAmberSoft
import com.example.ui.theme.AppleBlueDeep
import com.example.ui.theme.AppleBlueSoft
import com.example.ui.theme.AppleGreenDark
import com.example.ui.theme.AppleGreenSoft
import com.example.ui.theme.AppleRedDark
import com.example.ui.theme.AppleRedSoft
import com.example.ui.theme.DarkAmberSoft
import com.example.ui.theme.DarkAmberText
import com.example.ui.theme.DarkBlueOnSoft
import com.example.ui.theme.DarkBlueSoft
import com.example.ui.theme.DarkGreenSoft
import com.example.ui.theme.DarkGreenText
import com.example.ui.theme.DarkInkPrimary
import com.example.ui.theme.DarkInkSecondary
import com.example.ui.theme.DarkRedSoft
import com.example.ui.theme.DarkRedText
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.TradePulseTheme
import com.example.util.AppLanguage
import com.example.util.DisplayCurrency
import com.example.viewmodel.AiSynthesisUiState
import com.example.viewmodel.AssetDetailState
import com.example.viewmodel.MarketSentimentUiState
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class GoldAndTradingPlanContrastTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun relativeLuminance(color: Color): Double {
        fun channel(c: Float): Double {
            val v = c.toDouble()
            return if (v <= 0.03928) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(color.red) +
            0.7152 * channel(color.green) +
            0.0722 * channel(color.blue)
    }

    private fun contrastRatio(fg: Color, bg: Color): Double {
        val opaqueFg = if (fg.alpha < 1f) fg.compositeOver(bg) else fg
        val l1 = relativeLuminance(opaqueFg)
        val l2 = relativeLuminance(bg)
        return (max(l1, l2) + 0.05) / (min(l1, l2) + 0.05)
    }

    private fun buildGoldCandles(): List<Candle> {
        return List(60) { i ->
            val close = 2650.0 + i * 3.2 + sin(i * 0.4) * 14.0
            val open = close - 1.8
            Candle(
                timestampMillis = 1_760_000_000_000L + i * 3_600_000L,
                label = "G$i",
                open = open,
                high = maxOf(open, close) + 8.5,
                low = minOf(open, close) - 7.5,
                close = close,
                volume = 95_000L + i * 1_000L
            )
        }
    }

    @Test
    fun goldAndTradingPlanPalette_passesWcagAaContrastInLightAndDark() {
        // Light & Dark Gold IDR/gram pill tokens
        val goldLightInk = Color(0xFF6E3200)
        val goldLightPillBg = Color.White
        val goldLightRowBg = Color(0xFFFFF8E6)
        assertTrue(contrastRatio(goldLightInk, goldLightPillBg) >= 4.5)
        assertTrue(contrastRatio(goldLightInk, goldLightRowBg) >= 4.5)

        val goldDarkInk = Color(0xFFFDE68A)
        val goldDarkPillBg = Color(0xFF141008)
        val goldDarkRowBg = Color(0xFF231A0B)
        assertTrue(contrastRatio(goldDarkInk, goldDarkPillBg) >= 4.5)
        assertTrue(contrastRatio(goldDarkInk, goldDarkRowBg) >= 4.5)

        // Trading Plan neutral tile surfaces & semantic inks (Light)
        val lightTileSurface = Color(0xFFF8FAFC)
        val tp2LightInk = Color(0xFF0F766E)
        val tp2LightSoft = Color(0xFFE6FFFA)
        assertTrue(contrastRatio(InkPrimary, lightTileSurface) >= 4.5)
        assertTrue(contrastRatio(AppleBlueDeep, lightTileSurface) >= 4.5)
        assertTrue(contrastRatio(AppleBlueDeep, AppleBlueSoft) >= 4.5)
        assertTrue(contrastRatio(AppleRedDark, AppleRedSoft) >= 4.5)
        assertTrue(contrastRatio(AppleGreenDark, AppleGreenSoft) >= 4.5)
        assertTrue(contrastRatio(tp2LightInk, tp2LightSoft) >= 4.5)
        assertTrue(contrastRatio(AppleAmberDark, AppleAmberSoft) >= 4.5)
        assertTrue(contrastRatio(AppleAmberDark, Color(0xFFF2F2F7)) >= 4.5)

        // Trading Plan neutral tile surfaces & semantic inks (Dark)
        val darkTileSurface = Color(0xFF151923)
        val tp2DarkInk = Color(0xFF5EEAD4)
        val tp2DarkSoft = Color(0x2E14B8A6).compositeOver(darkTileSurface)
        assertTrue(contrastRatio(DarkInkPrimary, darkTileSurface) >= 4.5)
        assertTrue(contrastRatio(DarkInkSecondary, darkTileSurface) >= 4.5)
        assertTrue(contrastRatio(DarkBlueOnSoft, DarkBlueSoft.compositeOver(darkTileSurface)) >= 4.5)
        assertTrue(contrastRatio(DarkRedText, DarkRedSoft.compositeOver(darkTileSurface)) >= 4.5)
        assertTrue(contrastRatio(DarkGreenText, DarkGreenSoft.compositeOver(darkTileSurface)) >= 4.5)
        assertTrue(contrastRatio(tp2DarkInk, tp2DarkSoft) >= 4.5)
        assertTrue(contrastRatio(DarkAmberText, DarkAmberSoft.compositeOver(darkTileSurface)) >= 4.5)
        assertTrue(contrastRatio(DarkAmberText, Color(0xFF2C2C2E)) >= 4.5)
    }

    @Test
    fun goldCardsAndTradingPlanTiles_renderCleanlyInLightAndDarkOnPhoneWidth() {
        val goldAsset = SymbolResolver.POPULAR_ASSETS_INDEX.first { it.symbol == "XAUUSD" }
        val goldCandles = buildGoldCandles()
        val goldSnap = MarketAssetSnapshot(
            asset = goldAsset,
            lastPrice = goldCandles.last().close,
            previousClose = goldCandles[goldCandles.lastIndex - 1].close,
            changePercent = 1.42,
            sparklineCloses = goldCandles.takeLast(24).map { it.close },
            dailyCandles = goldCandles,
            priceScale = 100
        )
        val goldAnalysis = TechnicalEngine.analyzeTechnicals(
            symbol = goldAsset.symbol,
            candles = goldCandles,
            mode = StrategyMode.TRADING,
            category = goldAsset.category,
            language = AppLanguage.ID
        )!!
        val detailState = AssetDetailState(
            asset = goldAsset,
            selectedTimeframe = ChartTimeframe.M6,
            chartCandles = goldCandles,
            dailyCandles = goldCandles,
            analysis = goldAnalysis,
            aiSynthesis = AiSynthesisUiState.Idle,
            assetNews = emptyList(),
            isLoadingChart = false,
            isCalculating = false,
            isRefreshingDetail = false,
            isLoadingNews = false
        )

        val isDarkState = androidx.compose.runtime.mutableStateOf(false)
        val screenMode = androidx.compose.runtime.mutableStateOf("CARDS")

        composeRule.setContent {
            TradePulseTheme(darkTheme = isDarkState.value) {
                if (screenMode.value == "CARDS") {
                    Column(modifier = Modifier.width(360.dp)) {
                        MarketAssetRowContent(
                            asset = goldAsset,
                            snapshot = goldSnap,
                            currency = DisplayCurrency.USD,
                            usdToIdrRate = 16_350.0,
                            onClick = {}
                        )
                        GlobalMarketsDashboardCard(
                            cachedSnapshots = mapOf(goldAsset.tvSymbol to goldSnap),
                            liveSnapshots = mapOf(goldAsset.tvSymbol to goldSnap),
                            headlines = emptyList(),
                            sentimentState = MarketSentimentUiState.Idle,
                            currency = DisplayCurrency.USD,
                            usdToIdrRate = 16_350.0,
                            language = AppLanguage.ID,
                            onSelectAsset = {},
                            onRefreshSentiment = {}
                        )
                    }
                } else {
                    Box(modifier = Modifier.fillMaxSize()) {
                        AssetDetailScreen(
                            detail = detailState,
                            snapshot = goldSnap,
                            currency = DisplayCurrency.IDR,
                            usdToIdrRate = 16_350.0,
                            language = AppLanguage.ID,
                            strategyMode = StrategyMode.TRADING,
                            isWatchlisted = false,
                            onBack = {},
                            onRefreshDetail = {},
                            onRefreshNews = {},
                            onFetchHeadlineExcerpt = { "" },
                            onSelectTimeframe = {},
                            onSetTradingViewExpanded = {},
                            onRefreshAi = {},
                            onToggleWatchlist = {},
                            onAddToPortfolio = { _, _ -> }
                        )
                    }
                }
            }
        }

        listOf(false, true).forEach { isDark ->
            composeRule.runOnIdle { isDarkState.value = isDark }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("market_gold_idr_label", useUnmergedTree = true).assertExists()
            composeRule.onNodeWithTag("dashboard_global_commodities_card", useUnmergedTree = true).assertExists()
            composeRule.onNodeWithTag("global_gold_spotlight_card", useUnmergedTree = true).assertExists()
            composeRule.onNodeWithTag("gold_idr_per_gram_pill", useUnmergedTree = true).assertExists()
        }

        // Verify Trading Plan tab tiles on compact phone width in Dark theme
        com.example.ui.components.OnboardingPreferencesStore.setFirstStockChartTutorialSeen(
            androidx.test.core.app.ApplicationProvider.getApplicationContext(),
            true
        )
        composeRule.runOnIdle {
            isDarkState.value = true
            screenMode.value = "DETAIL"
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("asset_detail_scroll_list")
            .performScrollToNode(androidx.compose.ui.test.hasTestTag("detail_tab_plan"))
        composeRule.onNodeWithTag("detail_tab_plan").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("asset_detail_scroll_list")
            .performScrollToNode(androidx.compose.ui.test.hasTestTag("trading_plan_card"))
        composeRule.onNodeWithTag("trading_plan_card").assertExists()
        composeRule.onNodeWithTag("plan_tile_entry", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("plan_tile_sl", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("plan_tile_tp1", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("plan_tile_tp2", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("trading_plan_dca_zone_card", useUnmergedTree = true).assertExists()
        assertTrue(composeRule.onAllNodesWithTag("plan_tile_tp2", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
    }
}
