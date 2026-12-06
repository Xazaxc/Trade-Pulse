package com.example.domain

import com.example.data.MarketAssetSnapshot
import com.example.data.local.GoldHoldingEntity
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import kotlin.math.abs

/**
 * Pluang Gold product categories supported in the Portfolio Gold Tracking & Analysis module:
 * 1. [DIGITAL_PLUANG]: Pluang Digital Gold referencing global spot XAU/IDR per gram
 *    via real-time XAU/USD × USD/IDR conversion, with a 2.0% sell spread simulation for buyback.
 * 2. [ANTAM_FISIK]: Logam Mulia Antam Physical Gold referencing official Antam retail & buyback prices per gram.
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
        titleId = "Emas Digital Pluang (Spot XAU/IDR)",
        titleEn = "Pluang Digital Gold (Spot XAU/IDR)",
        shortBadgeId = "Emas Digital",
        shortBadgeEn = "Digital Gold"
    ),
    ANTAM_FISIK(
        storageKey = "ANTAM_FISIK",
        titleId = "Emas Fisik Antam (Logam Mulia)",
        titleEn = "Antam Physical Gold (Logam Mulia)",
        shortBadgeId = "Fisik Antam",
        shortBadgeEn = "Antam Physical"
    );

    companion object {
        fun fromStorageKey(key: String?): GoldProductCategory {
            return entries.firstOrNull { it.storageKey.equals(key?.trim(), ignoreCase = true) }
                ?: DIGITAL_PLUANG
        }
    }
}

/**
 * Official or spot-calibrated Logam Mulia Antam 1-gram retail & buyback price quote in IDR.
 */
data class AntamGoldPriceQuote(
    val retailPricePerGramIdr: Double,
    val buybackPricePerGramIdr: Double,
    val sourceLabel: String = "LOGAM_MULIA_ANTAM",
    val isOfficialLiveFeed: Boolean = false,
    val isManualOverride: Boolean = false,
    val fetchedAtMillis: Long = System.currentTimeMillis(),
    val dailyChangeIdr: Double = 0.0
)

/**
 * Real-time dual-product Gold pricing feed combining global XAU/USD × USD/IDR spot conversion
 * with Logam Mulia Antam retail & buyback rates.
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
    val lastUpdatedMillis: Long
)

/**
 * Precision-calculated valuation for a single user Gold holding (Digital Pluang or Antam Physical).
 */
data class ValuedGoldPosition(
    val entity: GoldHoldingEntity,
    val category: GoldProductCategory,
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
 * Complete reactive summary of the user's Pluang Digital & Antam Physical Gold portfolio.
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
 * High-precision [BigDecimal] financial engine for Pluang Digital Gold & Antam Physical Gold.
 *
 * Core formulas:
 * - 1 Troy Ounce = `31.1034768` grams
 * - Digital Pluang Spot (`Rp/gr`) = `(XAU/USD × USD/IDR) / 31.1034768`
 * - Digital Pluang Estimated Buyback (`Rp/gr`, 2% sell spread) = `DigitalSpot × (1 - 0.02) = DigitalSpot × 0.98`
 * - Antam Physical (`Rp/gr`): Official Logam Mulia retail price (`Harga Dasar Ritel`) & official buyback price (`Harga Buyback`).
 * - Current Portfolio Value (`Rp`) = `grams × currentReferencePricePerGramIdr`
 * - Estimated Buyback Value (`Rp`) = `grams × estimatedBuybackPricePerGramIdr`
 * - Unrealized Market P/L (`Rp` & `%`) = `currentPortfolioValueIdr - totalCostBasisIdr`
 * - Unrealized Buyback / Liquidation P/L (`Rp` & `%`) = `estimatedBuybackValueIdr - totalCostBasisIdr`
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
     * Applies the 2.0% sell spread simulation for Pluang Digital Gold to compute
     * the estimated buyback price per gram (`spotPerGramIdr * 0.98`).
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
     * and the latest Antam quote (or optional manual user calibration).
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
            lastUpdatedMillis = maxOf(goldSnap?.lastUpdatedMillis ?: 0L, resolvedAntam.fetchedAtMillis)
        )
    }

    /**
     * Evaluates a single [GoldHoldingEntity] against [pricingFeed] with exact [BigDecimal] math.
     */
    fun evaluatePosition(
        entity: GoldHoldingEntity,
        pricingFeed: GoldPricingFeed,
        totalPortfolioValueIdr: Double = 0.0
    ): ValuedGoldPosition {
        val category = GoldProductCategory.fromStorageKey(entity.productType)
        val safeGrams = if (entity.grams.isFinite() && entity.grams > 0.0) entity.grams else 0.0
        val safeAvgBuy = if (entity.avgBuyPricePerGramIdr.isFinite() && entity.avgBuyPricePerGramIdr > 0.0) {
            entity.avgBuyPricePerGramIdr
        } else {
            0.0
        }

        val currentRefPerGram = when (category) {
            GoldProductCategory.DIGITAL_PLUANG -> pricingFeed.digitalSpotPerGramIdr
            GoldProductCategory.ANTAM_FISIK -> pricingFeed.antamRetailPerGramIdr
        }
        val buybackRefPerGram = when (category) {
            GoldProductCategory.DIGITAL_PLUANG -> pricingFeed.digitalBuybackPerGramIdr
            GoldProductCategory.ANTAM_FISIK -> pricingFeed.antamBuybackPerGramIdr
        }
        val effectiveSpreadPct = when (category) {
            GoldProductCategory.DIGITAL_PLUANG -> pricingFeed.digitalSpreadPct
            GoldProductCategory.ANTAM_FISIK -> pricingFeed.antamSpreadPct
        }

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
        // For Digital (2% spread): spot * 0.98 = avgBuy -> spot = avgBuy / 0.98
        // For Antam: retail price needed assuming current buyback-to-retail ratio
        val breakEvenBuybackRef = when (category) {
            GoldProductCategory.DIGITAL_PLUANG -> {
                if (safeAvgBuy > 0.0) {
                    bdAvgBuy.divide(BD_DIGITAL_BUYBACK_FACTOR, 2, RoundingMode.HALF_UP).toDouble()
                } else 0.0
            }
            GoldProductCategory.ANTAM_FISIK -> {
                val ratio = if (currentRefPerGram > 0.0 && buybackRefPerGram > 0.0) {
                    (buybackRefPerGram / currentRefPerGram).coerceIn(0.70, 1.0)
                } else {
                    ANTAM_BUYBACK_RETAIL_MULTIPLIER
                }
                if (safeAvgBuy > 0.0 && ratio > 0.0) {
                    bdAvgBuy.divide(bd(ratio), 2, RoundingMode.HALF_UP).toDouble()
                } else 0.0
            }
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
                "Spread Emas Digital Pluang (2,00%) lebih efisien ${String.format(java.util.Locale.US, "%.2f", spreadAdvantagePct)}% " +
                    "dibanding spread fisik Antam (${String.format(java.util.Locale.US, "%.2f", feed.antamSpreadPct)}%). "
            )
            when {
                totalGrams <= 0.0 -> append("Tambahkan saldo gram Emas Digital atau Antam untuk memantau nilai portofolio, estimasi buyback bersih, dan titik impas otomatis.")
                totalBuybackPnlPct >= 5.0 -> append("Posisi emas Anda sudah profit bersih di atas spread buyback. Pertimbangkan trailing profit atau lanjutkan DCA bertahap.")
                totalBuybackPnlPct < 0.0 -> append("Nilai buyback bersih masih di bawah modal rata-rata karena faktor spread; tahan untuk horizon menengah-panjang atau akumulasi saat RSI XAU/USD koreksi.")
                else -> append("Posisi emas berada di zona impas pasca-spread. Emas Digital cocok untuk swing/DCA taktis, sedangkan Antam Fisik optimal untuk lindung nilai jangka panjang.")
            }
        }

        val recEn = buildString {
            append(
                "Pluang Digital Gold spread (2.00%) is ${String.format(java.util.Locale.US, "%.2f", spreadAdvantagePct)}% tighter " +
                    "than physical Antam spread (${String.format(java.util.Locale.US, "%.2f", feed.antamSpreadPct)}%). "
            )
            when {
                totalGrams <= 0.0 -> append("Add your Digital or Antam gram balance to track live portfolio value, net buyback cashout, and break-even levels.")
                totalBuybackPnlPct >= 5.0 -> append("Your gold position is profitably above the buyback spread hurdle. Consider holding core allocation or scaling on dips.")
                totalBuybackPnlPct < 0.0 -> append("Net buyback value is currently below average cost basis due to spread; holding medium-to-long term or DCA on XAU/USD pullbacks is optimal.")
                else -> append("Your position is near post-spread break-even. Digital Gold suits tactical DCA/swing, while Antam Physical suits long-horizon wealth preservation.")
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
