package com.example.domain

import com.example.data.MarketAssetSnapshot
import com.example.data.local.GoldHoldingEntity
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import kotlin.math.abs

/**
 * Gold product categories supported in the Portfolio Gold Tracking & Analysis module:
 * 1. [DIGITAL_PLUANG]: Digital Gold across Indonesian apps (Pegadaian Digital, Lakuemas, IndoGold, Pluang, Treasury, or Spot XAU/IDR).
 * 2. [ANTAM_FISIK]: Physical Gold bars (Antam Logam Mulia, Galeri 24 Pegadaian, UBS Gold).
 */
enum class GoldProductCategory(
    val storageKey: String,
    val titleId: String,
    val titleEn: String,
    val shortBadgeId: String,
    val shortBadgeEn: String
) {
    DIGITAL_PLUANG(
        storageKey = "DIGITAL_PLUANG",
        titleId = "Emas Digital (Multi-Aplikasi)",
        titleEn = "Digital Gold (Multi-Platform)",
        shortBadgeId = "Emas Digital",
        shortBadgeEn = "Digital Gold"
    ),
    ANTAM_FISIK(
        storageKey = "ANTAM_FISIK",
        titleId = "Emas Fisik (Antam / Galeri 24 / UBS)",
        titleEn = "Physical Gold (Antam / Galeri 24 / UBS)",
        shortBadgeId = "Fisik / Antam",
        shortBadgeEn = "Physical Gold"
    );

    companion object {
        fun fromStorageKey(key: String?): GoldProductCategory {
            return entries.firstOrNull { it.storageKey.equals(key?.trim(), ignoreCase = true) }
                ?: DIGITAL_PLUANG
        }
    }
}

/**
 * Indonesian Digital Gold apps and Physical bullion issuers with platform-calibrated
 * retail/buy markup and buyback spread characteristics.
 */
enum class GoldPlatformProvider(
    val providerKey: String,
    val category: GoldProductCategory,
    val displayNameId: String,
    val displayNameEn: String,
    val shortBadge: String,
    val buyOverSpotPct: Double,
    val buybackSpreadPct: Double
) {
    PEGADAIAN_DIGITAL(
        providerKey = "PEGADAIAN_DIGITAL",
        category = GoldProductCategory.DIGITAL_PLUANG,
        displayNameId = "Pegadaian Digital",
        displayNameEn = "Pegadaian Digital",
        shortBadge = "Pegadaian",
        buyOverSpotPct = 3.0,
        buybackSpreadPct = 3.0
    ),
    LAKUEMAS(
        providerKey = "LAKUEMAS",
        category = GoldProductCategory.DIGITAL_PLUANG,
        displayNameId = "Lakuemas",
        displayNameEn = "Lakuemas",
        shortBadge = "Lakuemas",
        buyOverSpotPct = 1.8,
        buybackSpreadPct = 2.5
    ),
    INDOGOLD(
        providerKey = "INDOGOLD",
        category = GoldProductCategory.DIGITAL_PLUANG,
        displayNameId = "IndoGold",
        displayNameEn = "IndoGold",
        shortBadge = "IndoGold",
        buyOverSpotPct = 1.9,
        buybackSpreadPct = 2.5
    ),
    PLUANG(
        providerKey = "PLUANG",
        category = GoldProductCategory.DIGITAL_PLUANG,
        displayNameId = "Pluang",
        displayNameEn = "Pluang",
        shortBadge = "Pluang",
        buyOverSpotPct = 0.8,
        buybackSpreadPct = 2.8
    ),
    TREASURY(
        providerKey = "TREASURY",
        category = GoldProductCategory.DIGITAL_PLUANG,
        displayNameId = "Treasury",
        displayNameEn = "Treasury",
        shortBadge = "Treasury",
        buyOverSpotPct = 1.5,
        buybackSpreadPct = 2.0
    ),
    DIGITAL_SPOT_GENERAL(
        providerKey = "DIGITAL_SPOT",
        category = GoldProductCategory.DIGITAL_PLUANG,
        displayNameId = "Emas Digital (Spot Umum)",
        displayNameEn = "Digital Gold (Spot Rate)",
        shortBadge = "Spot XAU",
        buyOverSpotPct = 0.0,
        buybackSpreadPct = 2.0
    ),
    ANTAM_LOGAM_MULIA(
        providerKey = "ANTAM_LM",
        category = GoldProductCategory.ANTAM_FISIK,
        displayNameId = "Antam (Logam Mulia)",
        displayNameEn = "Antam (Logam Mulia)",
        shortBadge = "Antam LM",
        buyOverSpotPct = 8.2,
        buybackSpreadPct = 6.8
    ),
    GALERI_24(
        providerKey = "GALERI_24",
        category = GoldProductCategory.ANTAM_FISIK,
        displayNameId = "Galeri 24 (Pegadaian)",
        displayNameEn = "Galeri 24 (Pegadaian)",
        shortBadge = "Galeri 24",
        buyOverSpotPct = 5.0,
        buybackSpreadPct = 6.0
    ),
    UBS_GOLD(
        providerKey = "UBS_GOLD",
        category = GoldProductCategory.ANTAM_FISIK,
        displayNameId = "UBS Gold",
        displayNameEn = "UBS Gold",
        shortBadge = "UBS Gold",
        buyOverSpotPct = 5.5,
        buybackSpreadPct = 6.2
    );

    companion object {
        fun defaultFor(category: GoldProductCategory): GoldPlatformProvider = when (category) {
            GoldProductCategory.DIGITAL_PLUANG -> DIGITAL_SPOT_GENERAL
            GoldProductCategory.ANTAM_FISIK -> ANTAM_LOGAM_MULIA
        }

        fun providersFor(category: GoldProductCategory): List<GoldPlatformProvider> {
            return entries.filter { it.category == category }
        }

        fun fromKey(key: String?, fallbackCategory: GoldProductCategory): GoldPlatformProvider {
            val clean = key?.trim().orEmpty()
            if (clean.isBlank()) return defaultFor(fallbackCategory)
            if (clean.equals("TOKOPEDIA_EMAS", ignoreCase = true)) {
                return DIGITAL_SPOT_GENERAL
            }
            return entries.firstOrNull {
                it.providerKey.equals(clean, ignoreCase = true) ||
                    it.name.equals(clean, ignoreCase = true)
            } ?: defaultFor(fallbackCategory)
        }
    }
}

/**
 * Platform-specific 1-gram buy/retail & buyback quote in IDR.
 */
data class GoldPlatformQuote(
    val provider: GoldPlatformProvider,
    val buyPricePerGramIdr: Double,
    val buybackPricePerGramIdr: Double,
    val spreadPct: Double,
    val isDirectLiveFeed: Boolean = false
)

/**
 * Official or spot-calibrated Logam Mulia Antam 1-gram retail & buyback price quote in IDR,
 * optionally enriched with live Pegadaian Digital, Galeri 24, and UBS quotes.
 */
data class AntamGoldPriceQuote(
    val retailPricePerGramIdr: Double,
    val buybackPricePerGramIdr: Double,
    val sourceLabel: String = "LOGAM_MULIA_ANTAM",
    val isOfficialLiveFeed: Boolean = false,
    val isManualOverride: Boolean = false,
    val fetchedAtMillis: Long = System.currentTimeMillis(),
    val dailyChangeIdr: Double = 0.0,
    val pegadaianBuyPerGramIdr: Double? = null,
    val pegadaianBuybackPerGramIdr: Double? = null,
    val galeri24RetailPerGramIdr: Double? = null,
    val galeri24BuybackPerGramIdr: Double? = null,
    val ubsRetailPerGramIdr: Double? = null,
    val ubsBuybackPerGramIdr: Double? = null
)

/**
 * Real-time multi-platform Gold pricing feed combining global XAU/USD × USD/IDR spot conversion
 * with Logam Mulia Antam and Indonesian platform/issuer pricing models.
 */
data class GoldPricingFeed(
    val xauUsdSpotPerOz: Double,
    val usdToIdrRate: Double,
    val xauUsdChangePercent: Double,
    val digitalSpotPerGramIdr: Double,
    val digitalBuybackPerGramIdr: Double,
    val digitalSpreadPct: Double = GoldPortfolioEngine.DIGITAL_SELL_SPREAD_PCT,
    val antamRetailPerGramIdr: Double,
    val antamBuybackPerGramIdr: Double,
    val antamSpreadPct: Double,
    val antamSourceLabel: String,
    val isAntamOfficialLive: Boolean,
    val isAntamManualOverride: Boolean,
    val isSpotLiveFeed: Boolean,
    val lastUpdatedMillis: Long,
    val platformQuotes: List<GoldPlatformQuote> = emptyList()
) {
    fun quoteForPlatform(provider: GoldPlatformProvider): GoldPlatformQuote {
        platformQuotes.firstOrNull { it.provider == provider }?.let { return it }
        return GoldPortfolioEngine.computePlatformQuote(
            provider = provider,
            digitalSpotPerGramIdr = digitalSpotPerGramIdr,
            antamRetailPerGramIdr = antamRetailPerGramIdr,
            antamBuybackPerGramIdr = antamBuybackPerGramIdr
        )
    }
}

/**
 * Precision-calculated valuation for a single user Gold holding (Digital or Physical).
 */
data class ValuedGoldPosition(
    val entity: GoldHoldingEntity,
    val category: GoldProductCategory,
    val provider: GoldPlatformProvider,
    val grams: Double,
    val avgBuyPricePerGramIdr: Double,
    val totalCostBasisIdr: Double,
    val currentReferencePricePerGramIdr: Double,
    val estimatedBuybackPricePerGramIdr: Double,
    val currentPortfolioValueIdr: Double,
    val estimatedBuybackValueIdr: Double,
    val unrealizedMarketPnlIdr: Double,
    val unrealizedMarketPnlPct: Double,
    val unrealizedBuybackPnlIdr: Double,
    val unrealizedBuybackPnlPct: Double,
    val effectiveSpreadPct: Double,
    val breakEvenReferencePerGramIdr: Double,
    val breakEvenBuybackReferencePerGramIdr: Double,
    val weightInGoldPortfolioPct: Double
)

/**
 * Quantitative & fundamental analysis insights for the Gold portfolio.
 */
data class GoldAnalysisMetrics(
    val xauRsi14: Double = 50.0,
    val xauEma20Usd: Double = 0.0,
    val xauTrendLabelId: String = "Netral / Konsolidasi",
    val xauTrendLabelEn: String = "Neutral / Consolidation",
    val antamPremiumOverSpotPct: Double = 0.0,
    val digitalVsAntamSpreadAdvantagePct: Double = 0.0,
    val usdIdr1PctImpactIdr: Double = 0.0,
    val xauUsd100MoveImpactIdr: Double = 0.0,
    val weightedBreakEvenPerGramIdr: Double = 0.0,
    val weightedBreakEvenXauUsdPerOz: Double = 0.0,
    val recommendationId: String = "",
    val recommendationEn: String = ""
)

/**
 * Complete reactive summary of the user's Digital & Physical Gold portfolio.
 */
data class GoldPortfolioSummary(
    val pricingFeed: GoldPricingFeed,
    val positions: List<ValuedGoldPosition> = emptyList(),
    val totalGrams: Double = 0.0,
    val digitalGrams: Double = 0.0,
    val antamGrams: Double = 0.0,
    val totalCostBasisIdr: Double = 0.0,
    val totalCurrentValueIdr: Double = 0.0,
    val totalEstimatedBuybackValueIdr: Double = 0.0,
    val totalUnrealizedMarketPnlIdr: Double = 0.0,
    val totalUnrealizedMarketPnlPct: Double = 0.0,
    val totalUnrealizedBuybackPnlIdr: Double = 0.0,
    val totalUnrealizedBuybackPnlPct: Double = 0.0,
    val digitalCurrentValueIdr: Double = 0.0,
    val digitalBuybackValueIdr: Double = 0.0,
    val antamCurrentValueIdr: Double = 0.0,
    val antamBuybackValueIdr: Double = 0.0,
    val analysis: GoldAnalysisMetrics = GoldAnalysisMetrics()
)

/**
 * High-precision [BigDecimal] financial engine for Multi-Platform Digital Gold & Physical Gold.
 *
 * Core formulas:
 * - 1 Troy Ounce = `31.1034768` grams
 * - Base Global Spot (`Rp/gr`) = `(XAU/USD × USD/IDR) / 31.1034768`
 * - Platform Digital Quote: App-specific retail markup & buyback spread (Pegadaian Digital, Lakuemas, IndoGold, Pluang, Treasury, or Spot 2% spread).
 * - Physical Gold (`Rp/gr`): Official Logam Mulia Antam, Galeri 24 (Pegadaian), or UBS retail & buyback rates.
 * - Current Portfolio Value (`Rp`) = `grams × currentReferencePricePerGramIdr`
 * - Estimated Buyback Value (`Rp`) = `grams × estimatedBuybackPricePerGramIdr`
 */
object GoldPortfolioEngine {

    const val GRAMS_PER_TROY_OUNCE: Double = 31.1034768
    const val DIGITAL_SELL_SPREAD_FRACTION: Double = 0.02
    const val DIGITAL_SELL_SPREAD_PCT: Double = 2.0

    // Typical Logam Mulia Antam 1g retail premium over raw international XAU/IDR spot (~8.2%)
    // and typical Antam buyback discount below Antam retail (~6.8%), used only when offline
    // or when logammulia.com is unreachable and no manual calibration override is set.
    private const val ANTAM_RETAIL_SPOT_MULTIPLIER: Double = 1.082
    private const val ANTAM_BUYBACK_RETAIL_MULTIPLIER: Double = 0.932

    private val MC = MathContext(16, RoundingMode.HALF_UP)
    private val BD_TROY_OZ = BigDecimal("31.1034768")
    private val BD_ONE = BigDecimal.ONE
    private val BD_HUNDRED = BigDecimal("100")
    private val BD_DIGITAL_SPREAD = BigDecimal("0.02")
    private val BD_DIGITAL_BUYBACK_FACTOR = BigDecimal("0.98")

    private fun bd(value: Double): BigDecimal {
        if (!value.isFinite()) return BigDecimal.ZERO
        return BigDecimal.valueOf(value)
    }

    /**
     * Exact conversion of global spot XAU/USD (USD per troy ounce) and USD/IDR exchange rate
     * into XAU/IDR per gram using BigDecimal arithmetic.
     */
    fun computeDigitalSpotPerGramIdr(
        xauUsdPerOz: Double,
        usdToIdrRate: Double
    ): Double {
        if (!xauUsdPerOz.isFinite() || xauUsdPerOz <= 0.0 || !usdToIdrRate.isFinite() || usdToIdrRate <= 0.0) {
            return 0.0
        }
        val spotIdrPerOz = bd(xauUsdPerOz).multiply(bd(usdToIdrRate), MC)
        return spotIdrPerOz.divide(BD_TROY_OZ, 6, RoundingMode.HALF_UP).toDouble()
    }

    /**
     * Applies sell spread simulation for Digital Gold to compute
     * the estimated buyback price per gram (`spotPerGramIdr * (1 - spread)`).
     */
    fun computeDigitalBuybackPerGramIdr(
        digitalSpotPerGramIdr: Double,
        spreadFraction: Double = DIGITAL_SELL_SPREAD_FRACTION
    ): Double {
        if (!digitalSpotPerGramIdr.isFinite() || digitalSpotPerGramIdr <= 0.0) return 0.0
        val clampedSpread = spreadFraction.coerceIn(0.0, 0.25)
        val factor = if (abs(clampedSpread - DIGITAL_SELL_SPREAD_FRACTION) < 1e-9) {
            BD_DIGITAL_BUYBACK_FACTOR
        } else {
            BD_ONE.subtract(bd(clampedSpread), MC)
        }
        return bd(digitalSpotPerGramIdr)
            .multiply(factor, MC)
            .setScale(4, RoundingMode.HALF_UP)
            .toDouble()
    }

    /**
     * Computes live 1-gram buy & buyback price quote calibrated for any Indonesian Gold app/issuer.
     */
    fun computePlatformQuote(
        provider: GoldPlatformProvider,
        digitalSpotPerGramIdr: Double,
        antamRetailPerGramIdr: Double,
        antamBuybackPerGramIdr: Double,
        antamQuote: AntamGoldPriceQuote? = null
    ): GoldPlatformQuote {
        val safeSpot = digitalSpotPerGramIdr.takeIf { it.isFinite() && it > 0.0 } ?: 0.0
        return when (provider) {
            GoldPlatformProvider.DIGITAL_SPOT_GENERAL -> {
                val buyback = computeDigitalBuybackPerGramIdr(safeSpot, DIGITAL_SELL_SPREAD_FRACTION)
                GoldPlatformQuote(
                    provider = provider,
                    buyPricePerGramIdr = safeSpot,
                    buybackPricePerGramIdr = buyback,
                    spreadPct = DIGITAL_SELL_SPREAD_PCT,
                    isDirectLiveFeed = false
                )
            }
            GoldPlatformProvider.PEGADAIAN_DIGITAL -> {
                val liveBuy = antamQuote?.pegadaianBuyPerGramIdr?.takeIf { it > 200_000.0 }
                val liveSell = antamQuote?.pegadaianBuybackPerGramIdr?.takeIf { it > 150_000.0 }
                if (liveBuy != null && liveSell != null && liveSell <= liveBuy) {
                    val spread = (((liveBuy - liveSell) / liveBuy) * 100.0).coerceIn(0.5, 15.0)
                    GoldPlatformQuote(provider, liveBuy, liveSell, kotlin.math.round(spread * 100.0) / 100.0, true)
                } else {
                    val buy = kotlin.math.round((safeSpot * (1.0 + provider.buyOverSpotPct / 100.0)) / 100.0) * 100.0
                    val buyback = kotlin.math.round((buy * (1.0 - provider.buybackSpreadPct / 100.0)) / 100.0) * 100.0
                    GoldPlatformQuote(provider, buy, buyback.coerceAtMost(buy), provider.buybackSpreadPct, false)
                }
            }
            GoldPlatformProvider.LAKUEMAS,
            GoldPlatformProvider.INDOGOLD,
            GoldPlatformProvider.PLUANG,
            GoldPlatformProvider.TREASURY -> {
                val buy = kotlin.math.round((safeSpot * (1.0 + provider.buyOverSpotPct / 100.0)) / 100.0) * 100.0
                val buyback = kotlin.math.round((buy * (1.0 - provider.buybackSpreadPct / 100.0)) / 100.0) * 100.0
                GoldPlatformQuote(
                    provider = provider,
                    buyPricePerGramIdr = buy,
                    buybackPricePerGramIdr = buyback.coerceAtMost(buy),
                    spreadPct = provider.buybackSpreadPct,
                    isDirectLiveFeed = false
                )
            }
            GoldPlatformProvider.ANTAM_LOGAM_MULIA -> {
                val retail = antamRetailPerGramIdr.takeIf { it.isFinite() && it > 0.0 } ?: 0.0
                val buyback = antamBuybackPerGramIdr.takeIf { it.isFinite() && it > 0.0 }?.coerceAtMost(retail) ?: 0.0
                val spread = if (retail > 0.0) {
                    kotlin.math.round((((retail - buyback) / retail) * 100.0).coerceAtLeast(0.0) * 100.0) / 100.0
                } else provider.buybackSpreadPct
                GoldPlatformQuote(
                    provider = provider,
                    buyPricePerGramIdr = retail,
                    buybackPricePerGramIdr = buyback,
                    spreadPct = spread,
                    isDirectLiveFeed = antamQuote?.isOfficialLiveFeed == true
                )
            }
            GoldPlatformProvider.GALERI_24 -> {
                val liveRetail = antamQuote?.galeri24RetailPerGramIdr?.takeIf { it > 200_000.0 }
                val liveBuyback = antamQuote?.galeri24BuybackPerGramIdr?.takeIf { it > 150_000.0 }
                if (liveRetail != null && liveBuyback != null && liveBuyback <= liveRetail) {
                    val spread = (((liveRetail - liveBuyback) / liveRetail) * 100.0).coerceIn(1.0, 20.0)
                    GoldPlatformQuote(provider, liveRetail, liveBuyback, kotlin.math.round(spread * 100.0) / 100.0, true)
                } else {
                    val base = if (antamRetailPerGramIdr > 200_000.0) antamRetailPerGramIdr * 0.970 else safeSpot * 1.050
                    val retail = (kotlin.math.round(base / 1000.0) * 1000.0).coerceAtLeast(100_000.0)
                    val buyback = (kotlin.math.round((retail * 0.940) / 1000.0) * 1000.0).coerceAtMost(retail)
                    GoldPlatformQuote(provider, retail, buyback, 6.0, false)
                }
            }
            GoldPlatformProvider.UBS_GOLD -> {
                val liveRetail = antamQuote?.ubsRetailPerGramIdr?.takeIf { it > 200_000.0 }
                val liveBuyback = antamQuote?.ubsBuybackPerGramIdr?.takeIf { it > 150_000.0 }
                if (liveRetail != null && liveBuyback != null && liveBuyback <= liveRetail) {
                    val spread = (((liveRetail - liveBuyback) / liveRetail) * 100.0).coerceIn(1.0, 20.0)
                    GoldPlatformQuote(provider, liveRetail, liveBuyback, kotlin.math.round(spread * 100.0) / 100.0, true)
                } else {
                    val base = if (antamRetailPerGramIdr > 200_000.0) antamRetailPerGramIdr * 0.975 else safeSpot * 1.055
                    val retail = (kotlin.math.round(base / 1000.0) * 1000.0).coerceAtLeast(100_000.0)
                    val buyback = (kotlin.math.round((retail * 0.938) / 1000.0) * 1000.0).coerceAtMost(retail)
                    GoldPlatformQuote(provider, retail, buyback, 6.2, false)
                }
            }
        }
    }

    /**
     * Derives a calibrated Logam Mulia Antam 1-gram retail & buyback quote from live XAU/IDR spot
     * when the official Logam Mulia endpoint is unreachable offline, rounding to standard Rp 1.000 increments.
     */
    fun deriveAntamFromSpot(
        xauUsdPerOz: Double,
        usdToIdrRate: Double
    ): AntamGoldPriceQuote {
        val spotPerGram = computeDigitalSpotPerGramIdr(xauUsdPerOz, usdToIdrRate)
        if (spotPerGram <= 0.0) {
            return AntamGoldPriceQuote(
                retailPricePerGramIdr = 2_350_000.0,
                buybackPricePerGramIdr = 2_190_000.0,
                sourceLabel = "SPOT_XAU_IDR_CALIBRATED",
                isOfficialLiveFeed = false
            )
        }
        val rawRetail = spotPerGram * ANTAM_RETAIL_SPOT_MULTIPLIER
        val roundedRetail = (kotlin.math.round(rawRetail / 1000.0) * 1000.0).coerceAtLeast(500_000.0)
        val rawBuyback = roundedRetail * ANTAM_BUYBACK_RETAIL_MULTIPLIER
        val roundedBuyback = (kotlin.math.round(rawBuyback / 1000.0) * 1000.0)
            .coerceIn(400_000.0, roundedRetail)
        return AntamGoldPriceQuote(
            retailPricePerGramIdr = roundedRetail,
            buybackPricePerGramIdr = roundedBuyback,
            sourceLabel = "SPOT_XAU_IDR_CALIBRATED",
            isOfficialLiveFeed = false
        )
    }

    /**
     * Builds the unified [GoldPricingFeed] from live market snapshots, USD/IDR exchange rate,
     * and the latest Antam + platform quotes.
     */
    fun buildPricingFeed(
        snapshots: Map<String, MarketAssetSnapshot>,
        usdToIdrRate: Double,
        antamQuote: AntamGoldPriceQuote? = null
    ): GoldPricingFeed {
        val safeUsdIdr = if (usdToIdrRate.isFinite() && usdToIdrRate > 1_000.0) usdToIdrRate else 16_350.0
        val goldSnap = snapshots["OANDA:XAUUSD"]
            ?: snapshots["FOREXCOM:XAUUSD"]
            ?: snapshots["TVC:GOLD"]
            ?: snapshots["COMEX:GC1!"]
            ?: snapshots.entries.firstOrNull {
                it.key.endsWith("XAUUSD", ignoreCase = true) ||
                    it.value.asset.symbol.equals("XAUUSD", ignoreCase = true) ||
                    it.value.asset.symbol.equals("GOLD", ignoreCase = true)
            }?.value

        val snapPrice = goldSnap?.lastPrice?.takeIf { it.isFinite() && it > 500.0 }
            ?: goldSnap?.dailyCandles?.lastOrNull()?.close?.takeIf { it.isFinite() && it > 500.0 }
        val liveSpotUsd = snapPrice ?: 4_150.0
        val isSpotLive = snapPrice != null
        val changePct = goldSnap?.changePercent?.takeIf { it.isFinite() } ?: 0.0

        val digitalSpotIdr = computeDigitalSpotPerGramIdr(liveSpotUsd, safeUsdIdr)
        val digitalBuybackIdr = computeDigitalBuybackPerGramIdr(digitalSpotIdr, DIGITAL_SELL_SPREAD_FRACTION)

        val resolvedAntam = antamQuote?.takeIf {
            it.retailPricePerGramIdr.isFinite() &&
                it.retailPricePerGramIdr > 200_000.0 &&
                it.buybackPricePerGramIdr.isFinite() &&
                it.buybackPricePerGramIdr > 150_000.0
        } ?: deriveAntamFromSpot(liveSpotUsd, safeUsdIdr)

        val antamRetail = resolvedAntam.retailPricePerGramIdr
        val antamBuyback = resolvedAntam.buybackPricePerGramIdr.coerceAtMost(antamRetail)
        val antamSpreadPct = if (antamRetail > 0.0) {
            bd(antamRetail).subtract(bd(antamBuyback), MC)
                .divide(bd(antamRetail), 6, RoundingMode.HALF_UP)
                .multiply(BD_HUNDRED, MC)
                .setScale(2, RoundingMode.HALF_UP)
                .toDouble()
                .coerceAtLeast(0.0)
        } else {
            0.0
        }

        val platformQuotes = GoldPlatformProvider.entries.map { provider ->
            computePlatformQuote(
                provider = provider,
                digitalSpotPerGramIdr = digitalSpotIdr,
                antamRetailPerGramIdr = antamRetail,
                antamBuybackPerGramIdr = antamBuyback,
                antamQuote = resolvedAntam
            )
        }

        return GoldPricingFeed(
            xauUsdSpotPerOz = liveSpotUsd,
            usdToIdrRate = safeUsdIdr,
            xauUsdChangePercent = changePct,
            digitalSpotPerGramIdr = digitalSpotIdr,
            digitalBuybackPerGramIdr = digitalBuybackIdr,
            digitalSpreadPct = DIGITAL_SELL_SPREAD_PCT,
            antamRetailPerGramIdr = antamRetail,
            antamBuybackPerGramIdr = antamBuyback,
            antamSpreadPct = antamSpreadPct,
            antamSourceLabel = resolvedAntam.sourceLabel,
            isAntamOfficialLive = resolvedAntam.isOfficialLiveFeed,
            isAntamManualOverride = resolvedAntam.isManualOverride,
            isSpotLiveFeed = isSpotLive,
            lastUpdatedMillis = maxOf(goldSnap?.lastUpdatedMillis ?: 0L, resolvedAntam.fetchedAtMillis),
            platformQuotes = platformQuotes
        )
    }

    /**
     * Evaluates a single [GoldHoldingEntity] against [pricingFeed] with exact [BigDecimal] math
     * calibrated to its chosen [GoldPlatformProvider].
     */
    fun evaluatePosition(
        entity: GoldHoldingEntity,
        pricingFeed: GoldPricingFeed,
        totalPortfolioValueIdr: Double = 0.0
    ): ValuedGoldPosition {
        val category = GoldProductCategory.fromStorageKey(entity.productType)
        val provider = GoldPlatformProvider.fromKey(entity.providerId, category)
        val safeGrams = if (entity.grams.isFinite() && entity.grams > 0.0) entity.grams else 0.0
        val safeAvgBuy = if (entity.avgBuyPricePerGramIdr.isFinite() && entity.avgBuyPricePerGramIdr > 0.0) {
            entity.avgBuyPricePerGramIdr
        } else {
            0.0
        }

        val quote = pricingFeed.quoteForPlatform(provider)
        val currentRefPerGram = quote.buyPricePerGramIdr
        val buybackRefPerGram = quote.buybackPricePerGramIdr
        val effectiveSpreadPct = quote.spreadPct

        val bdGrams = bd(safeGrams)
        val bdAvgBuy = bd(safeAvgBuy)
        val bdCurrentRef = bd(currentRefPerGram)
        val bdBuybackRef = bd(buybackRefPerGram)

        val bdCostBasis = bdGrams.multiply(bdAvgBuy, MC)
        val bdCurrentVal = bdGrams.multiply(bdCurrentRef, MC)
        val bdBuybackVal = bdGrams.multiply(bdBuybackRef, MC)

        val bdMarketPnl = bdCurrentVal.subtract(bdCostBasis, MC)
        val bdBuybackPnl = bdBuybackVal.subtract(bdCostBasis, MC)

        val marketPnlPct = if (bdCostBasis > BigDecimal.ZERO) {
            bdMarketPnl.divide(bdCostBasis, 8, RoundingMode.HALF_UP)
                .multiply(BD_HUNDRED, MC)
                .setScale(2, RoundingMode.HALF_UP)
                .toDouble()
        } else {
            0.0
        }

        val buybackPnlPct = if (bdCostBasis > BigDecimal.ZERO) {
            bdBuybackPnl.divide(bdCostBasis, 8, RoundingMode.HALF_UP)
                .multiply(BD_HUNDRED, MC)
                .setScale(2, RoundingMode.HALF_UP)
                .toDouble()
        } else {
            0.0
        }

        // Break-even reference price needed so that buyback value >= cost basis:
        val breakEvenBuybackRef = if (provider == GoldPlatformProvider.DIGITAL_SPOT_GENERAL) {
            if (safeAvgBuy > 0.0) {
                bdAvgBuy.divide(BD_DIGITAL_BUYBACK_FACTOR, 2, RoundingMode.HALF_UP).toDouble()
            } else 0.0
        } else {
            val ratio = if (currentRefPerGram > 0.0 && buybackRefPerGram > 0.0) {
                (buybackRefPerGram / currentRefPerGram).coerceIn(0.70, 1.0)
            } else {
                (1.0 - provider.buybackSpreadPct / 100.0).coerceIn(0.70, 1.0)
            }
            if (safeAvgBuy > 0.0 && ratio > 0.0) {
                bdAvgBuy.divide(bd(ratio), 2, RoundingMode.HALF_UP).toDouble()
            } else 0.0
        }

        val currentValDouble = bdCurrentVal.setScale(2, RoundingMode.HALF_UP).toDouble()
        val weightPct = if (totalPortfolioValueIdr > 0.0) {
            ((currentValDouble / totalPortfolioValueIdr) * 100.0).coerceIn(0.0, 100.0)
        } else {
            0.0
        }

        return ValuedGoldPosition(
            entity = entity,
            category = category,
            provider = provider,
            grams = safeGrams,
            avgBuyPricePerGramIdr = safeAvgBuy,
            totalCostBasisIdr = bdCostBasis.setScale(2, RoundingMode.HALF_UP).toDouble(),
            currentReferencePricePerGramIdr = currentRefPerGram,
            estimatedBuybackPricePerGramIdr = buybackRefPerGram,
            currentPortfolioValueIdr = currentValDouble,
            estimatedBuybackValueIdr = bdBuybackVal.setScale(2, RoundingMode.HALF_UP).toDouble(),
            unrealizedMarketPnlIdr = bdMarketPnl.setScale(2, RoundingMode.HALF_UP).toDouble(),
            unrealizedMarketPnlPct = marketPnlPct,
            unrealizedBuybackPnlIdr = bdBuybackPnl.setScale(2, RoundingMode.HALF_UP).toDouble(),
            unrealizedBuybackPnlPct = buybackPnlPct,
            effectiveSpreadPct = effectiveSpreadPct,
            breakEvenReferencePerGramIdr = safeAvgBuy,
            breakEvenBuybackReferencePerGramIdr = breakEvenBuybackRef,
            weightInGoldPortfolioPct = weightPct
        )
    }

    /**
     * Evaluates the entire Gold portfolio and generates quantitative & spread analysis metrics.
     */
    fun evaluatePortfolio(
        holdings: List<GoldHoldingEntity>,
        snapshots: Map<String, MarketAssetSnapshot>,
        usdToIdrRate: Double,
        antamQuote: AntamGoldPriceQuote? = null
    ): GoldPortfolioSummary {
        val feed = buildPricingFeed(
            snapshots = snapshots,
            usdToIdrRate = usdToIdrRate,
            antamQuote = antamQuote
        )

        val preliminary = holdings.map { evaluatePosition(it, feed, totalPortfolioValueIdr = 0.0) }
        var bdTotalGrams = BigDecimal.ZERO
        var bdDigitalGrams = BigDecimal.ZERO
        var bdAntamGrams = BigDecimal.ZERO
        var bdTotalCost = BigDecimal.ZERO
        var bdTotalCurrent = BigDecimal.ZERO
        var bdTotalBuyback = BigDecimal.ZERO
        var bdDigitalCurrent = BigDecimal.ZERO
        var bdDigitalBuyback = BigDecimal.ZERO
        var bdAntamCurrent = BigDecimal.ZERO
        var bdAntamBuyback = BigDecimal.ZERO

        for (pos in preliminary) {
            val g = bd(pos.grams)
            val c = bd(pos.totalCostBasisIdr)
            val cur = bd(pos.currentPortfolioValueIdr)
            val buy = bd(pos.estimatedBuybackValueIdr)
            bdTotalGrams = bdTotalGrams.add(g, MC)
            bdTotalCost = bdTotalCost.add(c, MC)
            bdTotalCurrent = bdTotalCurrent.add(cur, MC)
            bdTotalBuyback = bdTotalBuyback.add(buy, MC)
            when (pos.category) {
                GoldProductCategory.DIGITAL_PLUANG -> {
                    bdDigitalGrams = bdDigitalGrams.add(g, MC)
                    bdDigitalCurrent = bdDigitalCurrent.add(cur, MC)
                    bdDigitalBuyback = bdDigitalBuyback.add(buy, MC)
                }
                GoldProductCategory.ANTAM_FISIK -> {
                    bdAntamGrams = bdAntamGrams.add(g, MC)
                    bdAntamCurrent = bdAntamCurrent.add(cur, MC)
                    bdAntamBuyback = bdAntamBuyback.add(buy, MC)
                }
            }
        }

        val totalCurrentDouble = bdTotalCurrent.setScale(2, RoundingMode.HALF_UP).toDouble()
        val valuedPositions = preliminary.map { pos ->
            val w = if (totalCurrentDouble > 0.0) {
                ((pos.currentPortfolioValueIdr / totalCurrentDouble) * 100.0).coerceIn(0.0, 100.0)
            } else 0.0
            pos.copy(weightInGoldPortfolioPct = w)
        }

        val bdMarketPnl = bdTotalCurrent.subtract(bdTotalCost, MC)
        val bdBuybackPnl = bdTotalBuyback.subtract(bdTotalCost, MC)

        val marketPnlPct = if (bdTotalCost > BigDecimal.ZERO) {
            bdMarketPnl.divide(bdTotalCost, 8, RoundingMode.HALF_UP)
                .multiply(BD_HUNDRED, MC)
                .setScale(2, RoundingMode.HALF_UP)
                .toDouble()
        } else 0.0

        val buybackPnlPct = if (bdTotalCost > BigDecimal.ZERO) {
            bdBuybackPnl.divide(bdTotalCost, 8, RoundingMode.HALF_UP)
                .multiply(BD_HUNDRED, MC)
                .setScale(2, RoundingMode.HALF_UP)
                .toDouble()
        } else 0.0

        val analysis = buildGoldAnalysisMetrics(
            feed = feed,
            snapshots = snapshots,
            totalGrams = bdTotalGrams.toDouble(),
            totalCostBasisIdr = bdTotalCost.toDouble(),
            totalCurrentValueIdr = totalCurrentDouble,
            totalBuybackPnlPct = buybackPnlPct
        )

        return GoldPortfolioSummary(
            pricingFeed = feed,
            positions = valuedPositions,
            totalGrams = bdTotalGrams.setScale(4, RoundingMode.HALF_UP).toDouble(),
            digitalGrams = bdDigitalGrams.setScale(4, RoundingMode.HALF_UP).toDouble(),
            antamGrams = bdAntamGrams.setScale(4, RoundingMode.HALF_UP).toDouble(),
            totalCostBasisIdr = bdTotalCost.setScale(2, RoundingMode.HALF_UP).toDouble(),
            totalCurrentValueIdr = totalCurrentDouble,
            totalEstimatedBuybackValueIdr = bdTotalBuyback.setScale(2, RoundingMode.HALF_UP).toDouble(),
            totalUnrealizedMarketPnlIdr = bdMarketPnl.setScale(2, RoundingMode.HALF_UP).toDouble(),
            totalUnrealizedMarketPnlPct = marketPnlPct,
            totalUnrealizedBuybackPnlIdr = bdBuybackPnl.setScale(2, RoundingMode.HALF_UP).toDouble(),
            totalUnrealizedBuybackPnlPct = buybackPnlPct,
            digitalCurrentValueIdr = bdDigitalCurrent.setScale(2, RoundingMode.HALF_UP).toDouble(),
            digitalBuybackValueIdr = bdDigitalBuyback.setScale(2, RoundingMode.HALF_UP).toDouble(),
            antamCurrentValueIdr = bdAntamCurrent.setScale(2, RoundingMode.HALF_UP).toDouble(),
            antamBuybackValueIdr = bdAntamBuyback.setScale(2, RoundingMode.HALF_UP).toDouble(),
            analysis = analysis
        )
    }

    private fun buildGoldAnalysisMetrics(
        feed: GoldPricingFeed,
        snapshots: Map<String, MarketAssetSnapshot>,
        totalGrams: Double,
        totalCostBasisIdr: Double,
        totalCurrentValueIdr: Double,
        totalBuybackPnlPct: Double
    ): GoldAnalysisMetrics {
        val goldSnap = snapshots["OANDA:XAUUSD"]
            ?: snapshots.entries.firstOrNull { it.value.asset.symbol.equals("XAUUSD", ignoreCase = true) }?.value
        val closes = goldSnap?.dailyCandles?.map { it.close }?.filter { it.isFinite() && it > 0.0 }
            ?.ifEmpty { goldSnap.sparklineCloses.filter { it.isFinite() && it > 0.0 } }
            .orEmpty()

        val rsi14 = computeWilderRsi14(closes)
        val ema20 = computeEma(closes, 20, fallback = feed.xauUsdSpotPerOz)
        val isAboveEma = feed.xauUsdSpotPerOz >= ema20

        val (trendId, trendEn) = when {
            isAboveEma && rsi14 in 52.0..72.0 -> "Uptrend Kuat (Bullish Momentum)" to "Strong Uptrend (Bullish Momentum)"
            isAboveEma && rsi14 > 72.0 -> "Bullish Overbought (Waspada Koreksi)" to "Bullish Overbought (Pullback Watch)"
            !isAboveEma && rsi14 < 35.0 -> "Oversold / Area Akumulasi DCA" to "Oversold / DCA Accumulation Zone"
            !isAboveEma && rsi14 < 48.0 -> "Tekanan Koreksi Jangka Pendek" to "Short-Term Pullback Pressure"
            else -> "Konsolidasi Seimbang" to "Balanced Consolidation"
        }

        val antamPremiumOverSpotPct = if (feed.digitalSpotPerGramIdr > 0.0) {
            (((feed.antamRetailPerGramIdr - feed.digitalSpotPerGramIdr) / feed.digitalSpotPerGramIdr) * 100.0)
        } else 0.0

        val spreadAdvantagePct = (feed.antamSpreadPct - feed.digitalSpreadPct).coerceAtLeast(0.0)

        // Sensitivity: +1% move in USD/IDR or +$100/oz move in XAU/USD
        val usdIdr1PctImpactIdr = totalCurrentValueIdr * 0.01
        val idrPerGramPer100UsdOz = (100.0 * feed.usdToIdrRate) / GRAMS_PER_TROY_OUNCE
        val xauUsd100MoveImpactIdr = totalGrams * idrPerGramPer100UsdOz

        val weightedBreakEvenPerGramIdr = if (totalGrams > 0.0) {
            totalCostBasisIdr / totalGrams
        } else 0.0

        val weightedBreakEvenXauUsd = if (weightedBreakEvenPerGramIdr > 0.0 && feed.usdToIdrRate > 0.0) {
            (weightedBreakEvenPerGramIdr * GRAMS_PER_TROY_OUNCE) / feed.usdToIdrRate
        } else 0.0

        val recId = buildString {
            append(
                "Spread rata-rata Emas Digital (sekitar 2,00%–2,50%, tergantung aplikasi) lebih efisien ~${String.format(java.util.Locale.US, "%.2f", spreadAdvantagePct)}% " +
                    "dibanding spread fisik Antam (${String.format(java.util.Locale.US, "%.2f", feed.antamSpreadPct)}%). "
            )
            when {
                totalGrams <= 0.0 -> append("Tambahkan posisi via + Digital atau + Fisik dan pilih aplikasi/penerbit Anda (Pegadaian, Lakuemas, IndoGold, Pluang, Treasury, Antam, Galeri 24, UBS) untuk memantau buyback & titik impas otomatis.")
                totalBuybackPnlPct >= 5.0 -> append("Posisi emas Anda sudah profit bersih di atas spread buyback. Pertimbangkan trailing profit atau lanjutkan DCA bertahap.")
                totalBuybackPnlPct < 0.0 -> append("Nilai buyback bersih masih di bawah modal rata-rata karena faktor spread; tahan untuk horizon menengah-panjang atau akumulasi saat RSI XAU/USD koreksi.")
                else -> append("Posisi emas berada di zona impas pasca-spread. Emas Digital cocok untuk swing/DCA taktis, sedangkan Emas Fisik (Antam/Galeri 24/UBS) optimal untuk lindung nilai jangka panjang.")
            }
        }

        val recEn = buildString {
            append(
                "Digital Gold spread (~2.00%–2.50%, depending on platform) is ~${String.format(java.util.Locale.US, "%.2f", spreadAdvantagePct)}% tighter " +
                    "than physical Antam spread (${String.format(java.util.Locale.US, "%.2f", feed.antamSpreadPct)}%). "
            )
            when {
                totalGrams <= 0.0 -> append("Add holdings via + Digital or + Physical and choose your app/issuer (Pegadaian, Lakuemas, IndoGold, Pluang, Treasury, Antam, Galeri 24, UBS) to track net buyback & break-even levels.")
                totalBuybackPnlPct >= 5.0 -> append("Your gold position is profitably above the buyback spread hurdle. Consider holding core allocation or scaling on dips.")
                totalBuybackPnlPct < 0.0 -> append("Net buyback value is currently below average cost basis due to spread; holding medium-to-long term or DCA on XAU/USD pullbacks is optimal.")
                else -> append("Your position is near post-spread break-even. Digital Gold suits tactical DCA/swing, while Physical Gold (Antam/Galeri 24/UBS) suits long-horizon wealth preservation.")
            }
        }

        return GoldAnalysisMetrics(
            xauRsi14 = rsi14,
            xauEma20Usd = ema20,
            xauTrendLabelId = trendId,
            xauTrendLabelEn = trendEn,
            antamPremiumOverSpotPct = antamPremiumOverSpotPct,
            digitalVsAntamSpreadAdvantagePct = spreadAdvantagePct,
            usdIdr1PctImpactIdr = usdIdr1PctImpactIdr,
            xauUsd100MoveImpactIdr = xauUsd100MoveImpactIdr,
            weightedBreakEvenPerGramIdr = weightedBreakEvenPerGramIdr,
            weightedBreakEvenXauUsdPerOz = weightedBreakEvenXauUsd,
            recommendationId = recId,
            recommendationEn = recEn
        )
    }

    private fun computeWilderRsi14(closes: List<Double>): Double {
        if (closes.size < 5) return 50.0
        val period = minOf(14, closes.size - 1)
        var avgGain = 0.0
        var avgLoss = 0.0
        for (i in 1..period) {
            val diff = closes[i] - closes[i - 1]
            if (diff > 0) avgGain += diff else avgLoss -= diff
        }
        avgGain /= period
        avgLoss /= period
        for (i in (period + 1) until closes.size) {
            val diff = closes[i] - closes[i - 1]
            val gain = if (diff > 0) diff else 0.0
            val loss = if (diff < 0) -diff else 0.0
            avgGain = ((avgGain * (period - 1)) + gain) / period
            avgLoss = ((avgLoss * (period - 1)) + loss) / period
        }
        if (avgLoss <= 1e-9) return if (avgGain <= 1e-9) 50.0 else 85.0
        val rs = avgGain / avgLoss
        return (100.0 - (100.0 / (1.0 + rs))).coerceIn(5.0, 95.0)
    }

    private fun computeEma(closes: List<Double>, period: Int, fallback: Double): Double {
        if (closes.isEmpty()) return fallback
        val k = 2.0 / (period + 1.0)
        var ema = closes.first()
        for (i in 1 until closes.size) {
            ema = closes[i] * k + ema * (1.0 - k)
        }
        return ema
    }

    fun emptySummary(
        usdToIdrRate: Double = 16_350.0
    ): GoldPortfolioSummary {
        return evaluatePortfolio(
            holdings = emptyList(),
            snapshots = emptyMap(),
            usdToIdrRate = usdToIdrRate,
            antamQuote = null
        )
    }
}
