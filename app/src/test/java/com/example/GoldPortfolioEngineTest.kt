package com.example

import android.content.Context
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.AssetCategory
import com.example.data.GoldHoldingsRepository
import com.example.data.MarketAssetSnapshot
import com.example.data.PortfolioHolding
import com.example.data.ResolvedAsset
import com.example.data.SymbolResolver
import com.example.data.local.GoldHoldingEntity
import com.example.data.local.TradePulseDatabase
import com.example.domain.AdvancedPortfolioOptimizerEngine
import com.example.domain.AntamGoldPriceQuote
import com.example.domain.Candle
import com.example.domain.GoldPlatformProvider
import com.example.domain.GoldPortfolioEngine
import com.example.domain.GoldProductCategory
import com.example.domain.StrategyMode
import com.example.domain.TechnicalEngine
import com.example.domain.TradingJournalAnalyticsEngine
import com.example.domain.candlestick.CandlestickPatternAndGhostEngine
import com.example.domain.candlestick.HmmMarketRegime
import com.example.domain.candlestick.LiveSessionMode
import com.example.domain.candlestick.MicroTickSample
import com.example.domain.candlestick.PerSecondCandlestickEngine
import com.example.domain.candlestick.TimeSeriesForecastEnsemble
import com.example.domain.candlestick.TradeWindowDuration
import com.example.ui.components.CandlestickForecastCard
import com.example.ui.components.GoldPortfolioStudioSection
import com.example.ui.components.PortfolioQuantRiskCard
import com.example.ui.components.TradingJournalSectionCard
import com.example.ui.theme.TradePulseTheme
import com.example.util.AppLanguage
import com.example.util.DisplayCurrency
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.abs

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class GoldPortfolioEngineTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var database: TradePulseDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, TradePulseDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun digitalGold_convertsSpotXauUsdTimesUsdIdrPerGram_andAppliesExact2PercentBuybackSpread() {
        val spotXauUsd = 2650.00
        val usdToIdr = 15850.00

        // Expected XAU/IDR per gram = (2650 * 15850) / 31.1034768
        val expectedSpotPerGram = BigDecimal.valueOf(spotXauUsd)
            .multiply(BigDecimal.valueOf(usdToIdr))
            .divide(BigDecimal("31.1034768"), 6, RoundingMode.HALF_UP)
            .toDouble()

        val actualSpotPerGram = GoldPortfolioEngine.computeDigitalSpotPerGramIdr(
            xauUsdPerOz = spotXauUsd,
            usdToIdrRate = usdToIdr
        )
        assertEquals(expectedSpotPerGram, actualSpotPerGram, 0.05)

        // Expected 2% buyback spread: spot * 0.98
        val expectedBuybackPerGram = BigDecimal.valueOf(actualSpotPerGram)
            .multiply(BigDecimal("0.98"))
            .setScale(4, RoundingMode.HALF_UP)
            .toDouble()
        val actualBuybackPerGram = GoldPortfolioEngine.computeDigitalBuybackPerGramIdr(actualSpotPerGram)
        assertEquals(expectedBuybackPerGram, actualBuybackPerGram, 0.05)

        val goldAsset = SymbolResolver.POPULAR_ASSETS_INDEX.first { it.symbol == "XAUUSD" }
        val snapMap = mapOf(
            "OANDA:XAUUSD" to MarketAssetSnapshot(
                asset = goldAsset,
                lastPrice = spotXauUsd,
                previousClose = spotXauUsd - 12.0,
                changePercent = 0.45,
                sparklineCloses = listOf(spotXauUsd),
                dailyCandles = emptyList()
            )
        )
        val feed = GoldPortfolioEngine.buildPricingFeed(
            snapshots = snapMap,
            usdToIdrRate = usdToIdr,
            antamQuote = null
        )

        // Position valuation for 12.5 grams bought at Rp 1,200,000 / gram
        val entity = GoldHoldingEntity(
            productType = GoldProductCategory.DIGITAL_PLUANG.storageKey,
            providerId = GoldPlatformProvider.DIGITAL_SPOT_GENERAL.providerKey,
            label = "Emas Digital Spot",
            grams = 12.5,
            avgBuyPricePerGramIdr = 1_200_000.0
        )
        val pos = GoldPortfolioEngine.evaluatePosition(
            entity = entity,
            pricingFeed = feed
        )

        assertEquals(15_000_000.0, pos.totalCostBasisIdr, 0.01)
        assertEquals(12.5 * actualSpotPerGram, pos.currentPortfolioValueIdr, 1.0)
        assertEquals(12.5 * actualBuybackPerGram, pos.estimatedBuybackValueIdr, 1.0)
        assertEquals(pos.currentPortfolioValueIdr - 15_000_000.0, pos.unrealizedMarketPnlIdr, 1.0)
        assertEquals(
            (pos.unrealizedMarketPnlIdr / 15_000_000.0) * 100.0,
            pos.unrealizedMarketPnlPct,
            0.05
        )
        assertEquals(pos.estimatedBuybackValueIdr - 15_000_000.0, pos.unrealizedBuybackPnlIdr, 1.0)
        assertEquals(2.0, pos.effectiveSpreadPct, 0.01)
    }

    @Test
    fun antamFisikGold_usesOfficialRetailAndBuybackPerGram_andComputesPortfolioSummary() {
        val spotXauUsd = 2680.0
        val usdToIdr = 15900.0
        val goldAsset = SymbolResolver.POPULAR_ASSETS_INDEX.first { it.symbol == "XAUUSD" }
        val snapMap = mapOf(
            "OANDA:XAUUSD" to MarketAssetSnapshot(
                asset = goldAsset,
                lastPrice = spotXauUsd,
                previousClose = spotXauUsd - 10.0,
                changePercent = 0.37,
                sparklineCloses = listOf(spotXauUsd),
                dailyCandles = emptyList()
            )
        )
        val officialAntamQuote = AntamGoldPriceQuote(
            retailPricePerGramIdr = 1_540_000.0,
            buybackPricePerGramIdr = 1_392_000.0,
            sourceLabel = "LOGAM_MULIA_ANTAM",
            isOfficialLiveFeed = true,
            fetchedAtMillis = System.currentTimeMillis()
        )

        val holdings = listOf(
            GoldHoldingEntity(
                id = 1L,
                productType = GoldProductCategory.DIGITAL_PLUANG.storageKey,
                providerId = GoldPlatformProvider.PEGADAIAN_DIGITAL.providerKey,
                label = "Tabungan Emas Pegadaian",
                grams = 10.0,
                avgBuyPricePerGramIdr = 1_250_000.0
            ),
            GoldHoldingEntity(
                id = 2L,
                productType = GoldProductCategory.ANTAM_FISIK.storageKey,
                label = "CertiCard Antam 5gr",
                grams = 5.0,
                avgBuyPricePerGramIdr = 1_400_000.0
            )
        )

        val summary = GoldPortfolioEngine.evaluatePortfolio(
            holdings = holdings,
            snapshots = snapMap,
            usdToIdrRate = usdToIdr,
            antamQuote = officialAntamQuote
        )

        assertEquals(15.0, summary.totalGrams, 0.0001)
        assertEquals(10.0, summary.digitalGrams, 0.0001)
        assertEquals(5.0, summary.antamGrams, 0.0001)

        val antamPos = summary.positions.first { it.category == GoldProductCategory.ANTAM_FISIK }
        assertEquals(1_540_000.0, antamPos.currentReferencePricePerGramIdr, 0.01)
        assertEquals(1_392_000.0, antamPos.estimatedBuybackPricePerGramIdr, 0.01)
        assertEquals(5.0 * 1_540_000.0, antamPos.currentPortfolioValueIdr, 0.5)
        assertEquals(5.0 * 1_392_000.0, antamPos.estimatedBuybackValueIdr, 0.5)
        assertEquals(5.0 * (1_540_000.0 - 1_400_000.0), antamPos.unrealizedMarketPnlIdr, 0.5)
        assertEquals(5.0 * (1_392_000.0 - 1_400_000.0), antamPos.unrealizedBuybackPnlIdr, 0.5)
    }

    @Test
    fun goldHoldingDaoAndRepository_persistsAndUpdatesGoldPositions() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dao = database.goldHoldingDao()
        val repo = GoldHoldingsRepository(context, dao)

        val rowId = repo.upsertGoldHolding(
            category = GoldProductCategory.DIGITAL_PLUANG,
            label = "Treasury Auto-DCA",
            grams = 3.75,
            avgBuyPricePerGramIdr = 1_310_000.0,
            notes = "Rutinan bulanan",
            providerId = GoldPlatformProvider.TREASURY.providerKey
        )
        assertTrue(rowId > 0L)

        val allHoldings = repo.allGoldHoldings.first()
        assertEquals(1, allHoldings.size)
        assertEquals("Treasury Auto-DCA", allHoldings.first().label)
        assertEquals(GoldPlatformProvider.TREASURY.providerKey, allHoldings.first().providerId)
        assertEquals(3.75, allHoldings.first().grams, 0.0001)
        assertEquals(1_310_000.0, allHoldings.first().avgBuyPricePerGramIdr, 0.01)
    }

    @Test
    fun multiPlatformGoldProviders_computePlatformSpecificQuotesAndUseLiveOverrides() {
        val spotXauUsd = 2680.0
        val usdToIdr = 15900.0
        val goldAsset = SymbolResolver.POPULAR_ASSETS_INDEX.first { it.symbol == "XAUUSD" }
        val snapMap = mapOf(
            "OANDA:XAUUSD" to MarketAssetSnapshot(
                asset = goldAsset,
                lastPrice = spotXauUsd,
                previousClose = spotXauUsd - 10.0,
                changePercent = 0.37,
                sparklineCloses = listOf(spotXauUsd),
                dailyCandles = emptyList()
            )
        )
        val liveQuote = AntamGoldPriceQuote(
            retailPricePerGramIdr = 1_550_000.0,
            buybackPricePerGramIdr = 1_405_000.0,
            sourceLabel = "LOGAM_MULIA_ANTAM",
            isOfficialLiveFeed = true,
            fetchedAtMillis = System.currentTimeMillis(),
            pegadaianBuyPerGramIdr = 1_435_000.0,
            pegadaianBuybackPerGramIdr = 1_392_000.0,
            galeri24RetailPerGramIdr = 1_505_000.0,
            galeri24BuybackPerGramIdr = 1_415_000.0,
            ubsRetailPerGramIdr = 1_512_000.0,
            ubsBuybackPerGramIdr = 1_418_000.0
        )

        val feed = GoldPortfolioEngine.buildPricingFeed(
            snapshots = snapMap,
            usdToIdrRate = usdToIdr,
            antamQuote = liveQuote
        )

        // All 9 Indonesian Digital & Physical platforms should have distinct consistent quotes
        assertEquals(GoldPlatformProvider.entries.size, feed.platformQuotes.size)
        feed.platformQuotes.forEach { quote ->
            assertTrue(quote.buyPricePerGramIdr > 0.0)
            assertTrue(quote.buybackPricePerGramIdr > 0.0)
            assertTrue(quote.buybackPricePerGramIdr <= quote.buyPricePerGramIdr)
        }

        val pegadaian = feed.quoteForPlatform(GoldPlatformProvider.PEGADAIAN_DIGITAL)
        assertEquals(1_435_000.0, pegadaian.buyPricePerGramIdr, 0.01)
        assertEquals(1_392_000.0, pegadaian.buybackPricePerGramIdr, 0.01)
        assertTrue(pegadaian.isDirectLiveFeed)

        val galeri24 = feed.quoteForPlatform(GoldPlatformProvider.GALERI_24)
        assertEquals(1_505_000.0, galeri24.buyPricePerGramIdr, 0.01)
        assertEquals(1_415_000.0, galeri24.buybackPricePerGramIdr, 0.01)
        assertTrue(galeri24.isDirectLiveFeed)

        val treasury = feed.quoteForPlatform(GoldPlatformProvider.TREASURY)
        assertTrue(treasury.buyPricePerGramIdr > feed.digitalSpotPerGramIdr)

        val pluang = feed.quoteForPlatform(GoldPlatformProvider.PLUANG)
        assertEquals("Pluang", pluang.provider.shortBadge)
        assertTrue(pluang.buyPricePerGramIdr > feed.digitalSpotPerGramIdr)
        assertEquals(
            GoldPlatformProvider.DIGITAL_SPOT_GENERAL,
            GoldPlatformProvider.fromKey("TOKOPEDIA_EMAS", GoldProductCategory.DIGITAL_PLUANG)
        )

        val treasuryHolding = GoldHoldingEntity(
            id = 10L,
            productType = GoldProductCategory.DIGITAL_PLUANG.storageKey,
            providerId = GoldPlatformProvider.TREASURY.providerKey,
            label = "Emas Treasury",
            grams = 4.0,
            avgBuyPricePerGramIdr = 1_300_000.0
        )
        val valued = GoldPortfolioEngine.evaluatePosition(treasuryHolding, feed)
        assertEquals(GoldPlatformProvider.TREASURY, valued.provider)
        assertEquals(treasury.buyPricePerGramIdr, valued.currentReferencePricePerGramIdr, 0.01)
        assertEquals(treasury.buybackPricePerGramIdr, valued.estimatedBuybackPricePerGramIdr, 0.01)
    }

    @Test
    fun candlestickGhostAndPerSecondProjection_alignsDirectionAndNeverCollapsesFlat() {
        val baseTime = 1_710_000_000_000L
        val candles = (0 until 45).map { idx ->
            val open = 100.0 + idx * 0.45 + kotlin.math.sin(idx * 0.4) * 0.6
            val close = open + 0.35
            Candle(
                timestampMillis = baseTime + idx * 60_000L,
                label = "T$idx",
                open = open,
                high = close + 0.45,
                low = open - 0.30,
                close = close,
                volume = 1500L + idx * 35L
            )
        }

        val ensemble = TimeSeriesForecastEnsemble.forecast(candles = candles, atr14 = 1.2, horizon = 5)
        assertTrue(
            "Prophet forecast should remain close to latest price level",
            abs(ensemble.prophetNextClose - candles.last().close) < 15.0
        )

        val ghosts = CandlestickPatternAndGhostEngine.projectGhostCandles(
            candles = candles,
            atr14 = 1.2,
            calibratedBullProb = 0.66,
            hmmRegime = HmmMarketRegime.BULLISH_TRENDING,
            horizon = 3,
            tsEnsemble = ensemble
        )
        assertEquals(3, ghosts.size)
        ghosts.forEach { ghost ->
            if (ghost.bullProbabilityPct >= 50) {
                assertTrue(
                    "Ghost candle with >=50% bull probability must have close >= open",
                    ghost.close >= ghost.open
                )
            } else {
                assertTrue(
                    "Ghost candle with <50% bull probability must have close <= open",
                    ghost.close <= ghost.open
                )
            }
        }

        val analysis = TechnicalEngine.analyzeTechnicals(
            symbol = "XAUUSD",
            candles = candles,
            mode = StrategyMode.TRADING,
            category = AssetCategory.FUTURES,
            language = AppLanguage.ID
        )
        assertNotNull(analysis)
        val baseForecast = analysis!!.candlestickForecast
        assertNotNull(baseForecast)

        val ticks = (0 until 12).map { i ->
            MicroTickSample(
                timestampMillis = baseTime + 45 * 60_000L + i * 250L,
                price = candles.last().close + i * 0.04
            )
        }
        val perSecSnapshot = PerSecondCandlestickEngine.computePerSecondProjection(
            baseCandles = candles,
            baseForecast = baseForecast!!,
            ticks = ticks,
            livePrice = ticks.last().price,
            sessionMode = LiveSessionMode.entries.first(),
            language = AppLanguage.ID,
            nowMillis = ticks.last().timestampMillis,
            selectedDuration = TradeWindowDuration.SEC_3,
            symbol = "OANDA:XAUUSD"
        )
        val perSecGhosts = perSecSnapshot.secondForecast.ghostCandles
        assertEquals(3, perSecGhosts.size)
        perSecGhosts.forEach { ghost ->
            assertTrue(
                "1s ghost candle should have non-zero body displacement",
                abs(ghost.close - ghost.open) > 0.0
            )
            if (ghost.bullProbabilityPct >= 50) {
                assertTrue(ghost.close >= ghost.open)
            } else {
                assertTrue(ghost.close <= ghost.open)
            }
        }
    }

    @Test
    fun goldStudioAndRequestedUiEnhancements_renderAndInteractCleanly() {
        val summary = GoldPortfolioEngine.evaluatePortfolio(
            holdings = listOf(
                GoldHoldingEntity(
                    id = 1L,
                    productType = GoldProductCategory.DIGITAL_PLUANG.storageKey,
                    providerId = GoldPlatformProvider.PEGADAIAN_DIGITAL.providerKey,
                    label = "Tabungan Emas Pegadaian",
                    grams = 4.5,
                    avgBuyPricePerGramIdr = 1_280_000.0
                ),
                GoldHoldingEntity(
                    id = 2L,
                    productType = GoldProductCategory.ANTAM_FISIK.storageKey,
                    providerId = GoldPlatformProvider.ANTAM_LOGAM_MULIA.providerKey,
                    label = "Emas Fisik Antam",
                    grams = 2.0,
                    avgBuyPricePerGramIdr = 1_420_000.0
                )
            ),
            snapshots = emptyMap(),
            usdToIdrRate = 15880.0,
            antamQuote = null
        )

        val sampleAsset = ResolvedAsset(
            symbol = "NVDA",
            tvSymbol = "NASDAQ:NVDA",
            dataSymbol = "NVDA",
            displayName = "NVIDIA Corp",
            exchange = "NASDAQ",
            category = AssetCategory.US_STOCK,
            benchmarkSymbol = "FOREXCOM:SPX500"
        )
        val sampleCandles = (0 until 35).map { idx ->
            val c = 100.0 + idx * 0.8
            Candle(1_710_000_000_000L + idx * 86_400_000L, "D$idx", c - 0.4, c + 0.9, c - 0.7, c, 1_000_000L)
        }
        val sampleHolding = PortfolioHolding(
            id = "h1",
            symbol = "NVDA",
            tvSymbol = "NASDAQ:NVDA",
            dataSymbol = "NVDA",
            displayName = "NVIDIA Corp",
            exchange = "NASDAQ",
            category = AssetCategory.US_STOCK.name,
            quantity = 10.0,
            averagePrice = 110.0
        )
        val sampleSnap = MarketAssetSnapshot(
            asset = sampleAsset,
            lastPrice = 128.0,
            previousClose = 125.0,
            changePercent = 2.4,
            sparklineCloses = sampleCandles.map { it.close },
            dailyCandles = sampleCandles
        )
        val quantReport = AdvancedPortfolioOptimizerEngine.analyzePortfolio(
            holdings = listOf(sampleHolding),
            snapshots = mapOf(sampleAsset.tvSymbol to sampleSnap),
            usdToIdrRate = 15880.0
        )
        val journalAnalytics = TradingJournalAnalyticsEngine.evaluate(emptyList())

        val showSection = mutableStateOf("GOLD")
        var capturedUpsertProviderId = ""
        var capturedUpsertCategory: GoldProductCategory? = null

        composeTestRule.setContent {
            TradePulseTheme(darkTheme = true) {
                androidx.compose.foundation.layout.Column(
                    modifier = androidx.compose.ui.Modifier
                        .verticalScroll(androidx.compose.foundation.rememberScrollState())
                ) {
                    when (showSection.value) {
                        "GOLD" -> {
                            GoldPortfolioStudioSection(
                                summary = summary,
                                language = AppLanguage.ID,
                                onUpsertGoldHolding = { _, cat, _, _, _, _, providerId ->
                                    capturedUpsertCategory = cat
                                    capturedUpsertProviderId = providerId
                                },
                                onDeleteGoldHolding = {},
                                onRefreshAntamPrices = {},
                                onSetManualAntamOverride = { _, _ -> }
                            )
                        }
                        "QUANT_AND_JOURNAL" -> {
                            PortfolioQuantRiskCard(
                                report = quantReport!!,
                                currency = DisplayCurrency.IDR,
                                usdToIdrRate = 15880.0,
                                language = AppLanguage.ID,
                                onApplyTargets = {}
                            )
                        }
                        "JOURNAL" -> {
                            TradingJournalSectionCard(
                                entries = emptyList(),
                                analytics = journalAnalytics,
                                language = AppLanguage.ID,
                                onOpenAddDialog = {},
                                onCloseTrade = {},
                                onDeleteEntry = {}
                            )
                        }
                    }
                }
            }
        }

        // Verify redundant quick tracker card is permanently removed, while multi-platform comparison strip is shown
        composeTestRule.onNodeWithTag("gold_portfolio_studio_section").assertIsDisplayed()
        composeTestRule.onNodeWithTag("gold_dedicated_tracker_card").assertDoesNotExist()
        composeTestRule.onNodeWithTag("gold_multi_platform_rates_row").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("gold_platform_chip_PEGADAIAN_DIGITAL").assertExists()
        composeTestRule.onNodeWithTag("gold_platform_chip_LAKUEMAS").assertExists()
        composeTestRule.onNodeWithTag("gold_platform_chip_TOKOPEDIA_EMAS").assertDoesNotExist()
        composeTestRule.onNodeWithTag("gold_multi_platform_rates_row")
            .performScrollToNode(hasTestTag("gold_platform_chip_PLUANG"))
        composeTestRule.onNodeWithTag("gold_platform_chip_PLUANG").assertExists()
        composeTestRule.onNodeWithTag("gold_multi_platform_rates_row")
            .performScrollToNode(hasTestTag("gold_platform_chip_TREASURY"))
        composeTestRule.onNodeWithTag("gold_platform_chip_TREASURY").assertExists()
        composeTestRule.onNodeWithTag("gold_multi_platform_rates_row")
            .performScrollToNode(hasTestTag("gold_platform_chip_GALERI_24"))
        composeTestRule.onNodeWithTag("gold_platform_chip_GALERI_24").assertExists()

        // Verify unified segmented card switches cleanly between Positions list & Gold Quant Analysis
        composeTestRule.onNodeWithTag("gold_unified_detail_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("gold_positions_list_card").assertExists()
        composeTestRule.onNodeWithTag("gold_analysis_tab_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("gold_quantitative_analysis_card").assertExists()
        composeTestRule.onNodeWithTag("gold_positions_tab_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        // Open + Digital dialog, choose Treasury platform, enter position, and save
        composeTestRule.onNodeWithTag("gold_add_digital_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("gold_dialog_provider_TREASURY").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("gold_dialog_grams_input").performScrollTo().performTextInput("2.5")
        composeTestRule.onNodeWithTag("gold_dialog_avg_buy_input").performScrollTo().performTextReplacement("1350000")
        composeTestRule.onNodeWithTag("gold_dialog_save_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals(GoldProductCategory.DIGITAL_PLUANG, capturedUpsertCategory)
        assertEquals(GoldPlatformProvider.TREASURY.providerKey, capturedUpsertProviderId)

        // Switch to Quant Risk and test the adaptive '?' explainer toggle
        composeTestRule.runOnIdle { showSection.value = "QUANT_AND_JOURNAL" }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("quant_risk_help_toggle").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("quant_risk_help_card").assertExists()
        composeTestRule.onNodeWithTag("quant_risk_help_size_toggle").performScrollTo().performClick()

        // Switch to Journal and verify info card is hidden initially until blue button is clicked
        composeTestRule.runOnIdle { showSection.value = "JOURNAL" }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("journal_how_it_works_toggle").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("journal_how_it_works_card").assertExists()
    }

    @Test
    fun firstInstallOnboardingShowcaseAndContextualTabTutorial_showOnceAndPersistDismissal() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        com.example.ui.components.OnboardingPreferencesStore.resetAllTutorials(context)
        assertTrue(!com.example.ui.components.OnboardingPreferencesStore.hasCompletedFirstInstallOnboarding(context))
        assertTrue(!com.example.ui.components.OnboardingPreferencesStore.isTabTutorialDismissed(context, "MARKETS"))
        assertTrue(!com.example.ui.components.OnboardingPreferencesStore.hasSeenFirstStockChartTutorial(context))

        val showOnboarding = mutableStateOf(true)
        val tabDismissed = mutableStateOf(false)
        val hasSeenFirstStock = mutableStateOf(false)
        val activeStockSymbol = mutableStateOf("BBCA")

        composeTestRule.setContent {
            TradePulseTheme(darkTheme = false) {
                androidx.compose.foundation.layout.Box(
                    modifier = androidx.compose.ui.Modifier.fillMaxSize()
                ) {
                    androidx.compose.foundation.layout.Column(
                        modifier = androidx.compose.ui.Modifier
                            .verticalScroll(androidx.compose.foundation.rememberScrollState())
                    ) {
                        com.example.ui.components.ContextualTabTutorialBanner(
                            tabKey = "MARKETS",
                            titleId = "Tata Cara Tab Pasar & Saham Real-Time",
                            titleEn = "How to Use Live Markets & Stocks Tab",
                            stepsId = listOf("Langkah 1", "Langkah 2"),
                            stepsEn = listOf("Step 1", "Step 2"),
                            language = AppLanguage.ID,
                            isDismissed = tabDismissed.value,
                            onDismiss = {
                                com.example.ui.components.OnboardingPreferencesStore
                                    .setTabTutorialDismissed(context, "MARKETS", true)
                                tabDismissed.value = true
                            },
                            onReopen = {},
                            showReopenPillWhenDismissed = false
                        )
                    }

                    if (!hasSeenFirstStock.value && !showOnboarding.value && tabDismissed.value) {
                        com.example.ui.components.FirstTimeStockChartPopupOverlay(
                            assetSymbol = activeStockSymbol.value,
                            language = AppLanguage.ID,
                            onDismissOnceAndForAll = {
                                com.example.ui.components.OnboardingPreferencesStore
                                    .setFirstStockChartTutorialSeen(context, true)
                                hasSeenFirstStock.value = true
                            }
                        )
                    }

                    if (showOnboarding.value) {
                        com.example.ui.components.FirstLaunchMandatoryPopupOverlay(
                            language = AppLanguage.ID,
                            onCompleteOrSkip = {
                                com.example.ui.components.OnboardingPreferencesStore
                                    .setFirstInstallOnboardingCompleted(context, true)
                                showOnboarding.value = false
                            }
                        )
                    }
                }
            }
        }

        // 1. Verify Mandatory First-Launch Pop-Up Overlay with Image Carousel, Interactive Hotspots, Skip, Previous & Next
        composeTestRule.onNodeWithTag("first_launch_mandatory_popup_overlay").assertIsDisplayed()
        composeTestRule.onNodeWithTag("first_install_onboarding_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("onboarding_skip_button").assertExists()
        composeTestRule.onNodeWithTag("onboarding_image_carousel").assertExists()
        composeTestRule.onNodeWithTag("onboarding_feature_card_0").assertExists()
        composeTestRule.onNodeWithTag("onboarding_hotspots_section").assertExists()
        composeTestRule.onNodeWithTag("onboarding_hotspot_1").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("onboarding_hotspot_2").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("onboarding_hotspot_detail_card").assertExists()

        // Final "Saya Paham & Masuk" button is locked until user reads through all 4 slides
        composeTestRule.onNodeWithTag("onboarding_dismiss_ok_button").assertDoesNotExist()

        // Step forward -> step backward with Previous to re-read -> step forward through all 4 slides
        composeTestRule.onNodeWithTag("onboarding_carousel_next_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("onboarding_carousel_prev_button").performClick()
        composeTestRule.waitForIdle()
        repeat(3) {
            composeTestRule.onNodeWithTag("onboarding_carousel_next_button").performClick()
            composeTestRule.waitForIdle()
        }

        // Now on slide 4/4, "Saya Paham & Masuk" unlocks and completes first-launch onboarding
        composeTestRule.onNodeWithTag("onboarding_dismiss_ok_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        assertTrue(com.example.ui.components.OnboardingPreferencesStore.hasCompletedFirstInstallOnboarding(context))
        composeTestRule.onNodeWithTag("first_launch_mandatory_popup_overlay").assertDoesNotExist()
        composeTestRule.onNodeWithTag("first_install_onboarding_card").assertDoesNotExist()

        // 2. Verify dismissing Markets banner leaves zero residual banner or reopen pills
        composeTestRule.onNodeWithTag("contextual_tab_tutorial_MARKETS").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("dismiss_tab_tutorial_MARKETS").performClick()
        composeTestRule.waitForIdle()

        assertTrue(com.example.ui.components.OnboardingPreferencesStore.isTabTutorialDismissed(context, "MARKETS"))
        composeTestRule.onNodeWithTag("contextual_tab_tutorial_MARKETS").assertDoesNotExist()
        composeTestRule.onNodeWithTag("reopen_tab_tutorial_MARKETS").assertDoesNotExist()
        composeTestRule.onNodeWithTag("reopen_full_onboarding_MARKETS").assertDoesNotExist()

        // 3. Verify One-Time Per-Tab Stock Pop-Up Overlay appears on first stock ("BBCA"), supports per-tab navigation, and never returns on "NVDA"
        composeTestRule.onNodeWithTag("first_stock_chart_popup_overlay").assertIsDisplayed()
        composeTestRule.onNodeWithTag("first_stock_chart_tutorial_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("stock_tutorial_tab_0").assertExists()
        composeTestRule.onNodeWithTag("stock_tutorial_tab_3").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("stock_tutorial_page_3").assertIsDisplayed()
        composeTestRule.onNodeWithTag("stock_tutorial_next_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("stock_tutorial_page_4").assertIsDisplayed()

        composeTestRule.onNodeWithTag("dismiss_first_stock_chart_tutorial_button").performClick()
        composeTestRule.waitForIdle()

        assertTrue(com.example.ui.components.OnboardingPreferencesStore.hasSeenFirstStockChartTutorial(context))
        composeTestRule.onNodeWithTag("first_stock_chart_popup_overlay").assertDoesNotExist()
        composeTestRule.onNodeWithTag("first_stock_chart_tutorial_card").assertDoesNotExist()

        // Selecting another stock ("NVDA") must NOT re-show the one-time stock pop-up
        composeTestRule.runOnIdle { activeStockSymbol.value = "NVDA" }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("first_stock_chart_popup_overlay").assertDoesNotExist()
        composeTestRule.onNodeWithTag("first_stock_chart_tutorial_card").assertDoesNotExist()
    }

    @Test
    fun closedMarketPerSecondMode_freezesMovementVelocitiesAndTradeTimers() {
        val baseTime = 1_710_000_000_000L
        val candles = (0 until 40).map { idx ->
            val close = 2500.0 + idx * 1.1
            Candle(
                timestampMillis = baseTime + idx * 60_000L,
                label = "B$idx",
                open = close - 0.5,
                high = close + 0.6,
                low = close - 0.7,
                close = close,
                volume = 2000L + idx * 25L
            )
        }
        val analysis = TechnicalEngine.analyzeTechnicals(
            symbol = "BBCA",
            candles = candles,
            mode = StrategyMode.TRADING,
            category = AssetCategory.IDX_STOCK,
            language = AppLanguage.ID
        )!!
        val baseForecast = analysis.candlestickForecast!!
        val officialClose = candles.last().close

        // 1. Engine level: closed market must freeze velocity/acceleration, forbid entry timers, and keep quiet seconds flat
        val staticTick = listOf(MicroTickSample(timestampMillis = candles.last().timestampMillis, price = officialClose))
        val closedSnapshot = PerSecondCandlestickEngine.computePerSecondProjection(
            baseCandles = candles,
            baseForecast = baseForecast,
            ticks = staticTick,
            livePrice = officialClose,
            sessionMode = LiveSessionMode.MARKET_CLOSED_NEXT_OPEN,
            language = AppLanguage.ID,
            nowMillis = baseTime + 99_000_000L,
            selectedDuration = TradeWindowDuration.SEC_3,
            symbol = "IDX:BBCA"
        )
        assertFalse(closedSnapshot.entryPlan.shouldEnterNow)
        assertEquals(0.0, closedSnapshot.tickVelocityBps, 0.0001)
        assertEquals(0.0, closedSnapshot.tickAccelerationBpsPerSec2, 0.0001)
        assertEquals("TUTUP", closedSnapshot.recentSecondCandles.last().label)
        closedSnapshot.recentSecondCandles.forEach { bar ->
            assertEquals("Quiet seconds must not fabricate wicks or slopes when market is closed", officialClose, bar.open, 0.0001)
            assertEquals("Quiet seconds must not fabricate wicks or slopes when market is closed", officialClose, bar.close, 0.0001)
            assertEquals(officialClose, bar.high, 0.0001)
            assertEquals(officialClose, bar.low, 0.0001)
        }

        // 2. UI level: closed market in Per Detik tab displays closed-market notice and hides live BUY/SELL timer buttons
        composeTestRule.setContent {
            TradePulseTheme(darkTheme = true) {
                androidx.compose.foundation.layout.Column(
                    modifier = androidx.compose.ui.Modifier
                        .verticalScroll(androidx.compose.foundation.rememberScrollState())
                ) {
                    CandlestickForecastCard(
                        symbol = "IDX:BBCA",
                        candles = candles,
                        forecast = baseForecast,
                        language = AppLanguage.ID,
                        formatPrice = { "Rp ${it.toInt()}" },
                        livePrice = officialClose,
                        sessionMode = LiveSessionMode.MARKET_CLOSED_NEXT_OPEN
                    )
                }
            }
        }
        composeTestRule.onNodeWithTag("mode_per_second").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("per_second_market_closed_notice").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("per_second_start_buy_btn").assertDoesNotExist()
        composeTestRule.onNodeWithTag("per_second_start_sell_btn").assertDoesNotExist()
    }
}


