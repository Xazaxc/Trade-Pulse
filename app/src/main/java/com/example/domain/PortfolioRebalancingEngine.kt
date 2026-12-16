package com.example.domain

import com.example.data.AssetCategory
import com.example.data.MarketAssetSnapshot
import com.example.data.MarketHeadline
import com.example.data.PortfolioHolding
import com.example.data.ResolvedAsset
import com.example.domain.candlestick.CandlestickProjectionPipeline
import com.example.domain.candlestick.OhlcvDataGuard
import com.example.util.AppLanguage
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

enum class RebalanceAction {
    BUY,
    SELL,
    HOLD
}

enum class VolatilityRegime(val labelId: String, val labelEn: String) {
    LOW("Volatilitas Rendah", "Low Volatility"),
    MODERATE("Volatilitas Normal", "Moderate Volatility"),
    ELEVATED("Volatilitas Meningkat", "Elevated Volatility"),
    HIGH("Volatilitas Tinggi", "High Volatility")
}

enum class RebalanceExecutionPacing(val labelId: String, val labelEn: String, val trancheFraction: Double) {
    IMMEDIATE_SINGLE("Eksekusi 1x Penuh", "Single Tranche (100%)", 1.0),
    DCA_TWO_TRANCHES("Cicil 2 Tahap (50%)", "Split 2 Tranches (50%)", 0.50),
    DCA_THREE_TRANCHES("Cicil 3 Tahap (34%)", "Split 3 Tranches (34%)", 0.34),
    NO_ACTION("Sesuai Target", "Within Drift Band", 0.0)
}

data class AssetVolatilityMetric(
    val annualizedVolatilityPct: Double,
    val atrPercent: Double
)

data class RebalanceRecommendation(
    val holdingId: String,
    val asset: ResolvedAsset,
    val currentUnits: Double,
    val livePriceNative: Double,
    val currentValueUsd: Double,
    val currentWeightPct: Double,
    val targetWeightPct: Double,
    val driftPct: Double,
    val annualizedVolatilityPct: Double,
    val atrPercent: Double,
    val effectiveDriftBandPct: Double,
    val action: RebalanceAction,
    val targetDeltaUsd: Double,
    val recommendedTrancheUsd: Double,
    val recommendedTrancheUnits: Double,
    val executionPacing: RebalanceExecutionPacing,
    val priorityScore: Int,
    val rationale: String
)

data class PortfolioRebalancePlan(
    val totalPortfolioUsd: Double,
    val targetSumPct: Double,
    val portfolioVolatilityPct: Double,
    val marketVolatilityScore: Int,
    val volatilityRegime: VolatilityRegime,
    val fearAndGreedScore: Int,
    val maxDriftPct: Double,
    val buyCount: Int,
    val sellCount: Int,
    val holdCount: Int,
    val totalBuyUsd: Double,
    val totalSellUsd: Double,
    val recommendations: List<RebalanceRecommendation>,
    val normalizedTargets: Map<String, Double>,
    val portfolioSignature: String,
    val complementarySuggestions: List<PortfolioComplementarySuggestion> = emptyList()
)

/**
 * Deterministic Volatility-Aware Portfolio Rebalancing Engine.
 * Calculates real-time portfolio weights, annualized volatility + ATR%,
 * dynamic anti-whipsaw drift tolerance bands, and DCA tranche sizing.
 */
object PortfolioRebalancingEngine {

    fun buildRebalancePlan(
        holdings: List<PortfolioHolding>,
        snapshots: Map<String, MarketAssetSnapshot>,
        customTargets: Map<String, Double>,
        usdToIdrRate: Double,
        headlines: List<MarketHeadline> = emptyList(),
        language: AppLanguage = AppLanguage.ID
    ): PortfolioRebalancePlan {
        val isId = language == AppLanguage.ID
        val safeRate = if (usdToIdrRate.isFinite() && usdToIdrRate > 100.0) usdToIdrRate else 16_350.0
        val fg = TechnicalEngine.computeFearAndGreedIndex(snapshots, headlines)

        if (holdings.isEmpty()) {
            return PortfolioRebalancePlan(
                totalPortfolioUsd = 0.0,
                targetSumPct = 0.0,
                portfolioVolatilityPct = 0.0,
                marketVolatilityScore = 50,
                volatilityRegime = VolatilityRegime.MODERATE,
                fearAndGreedScore = fg.score,
                maxDriftPct = 0.0,
                buyCount = 0,
                sellCount = 0,
                holdCount = 0,
                totalBuyUsd = 0.0,
                totalSellUsd = 0.0,
                recommendations = emptyList(),
                normalizedTargets = emptyMap(),
                portfolioSignature = "empty_${language.code}"
            )
        }

        // Guard non-finite quantities/prices cleanly and preserve symbol-level valuation sums for multi-lot holdings
        val valuations = holdings.map { holding ->
            val resolved = holding.toResolvedAsset()
            val snap = snapshots[holding.tvSymbol]
            val safeAvg = holding.averagePrice.takeIf { it.isFinite() && it > 0.0 } ?: 0.0
            val safeQty = holding.quantity.takeIf { it.isFinite() && it > 0.0 } ?: 0.0
            val liveNative = snap?.lastPrice?.takeIf { it.isFinite() && it > 0.0 } ?: safeAvg
            val isIdx = holding.category == AssetCategory.IDX_STOCK.name
            val factorToUsd = if (isIdx) 1.0 / safeRate else 1.0
            val valueUsd = (liveNative * safeQty * factorToUsd).takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
            val rawDaily = snap?.dailyCandles.orEmpty()
            val preGuard = if (rawDaily.size >= 6) OhlcvDataGuard.sanitizeAndValidate(rawDaily) else null
            val vol = computeAssetVolatility(resolved.category, snap, preGuard)
            Triple(holding.copy(quantity = safeQty, averagePrice = safeAvg), Pair(Triple(resolved, liveNative, valueUsd), preGuard), vol)
        }

        val totalPortfolioUsd = valuations.sumOf { it.second.first.third }.coerceAtLeast(0.0001)
        val distinctSymbols = holdings.map { it.tvSymbol }.distinct()
        val symbolTotalsUsd = valuations.groupBy { it.first.tvSymbol }
            .mapValues { (_, list) -> list.sumOf { it.second.first.third } }
        val symbolLotCounts = holdings.groupingBy { it.tvSymbol }.eachCount()
        val resolvedTargets = resolveNormalizedTargets(holdings, customTargets)
        val rawTargetSum = distinctSymbols.sumOf { sym ->
            customTargets[sym]?.takeIf { v -> v.isFinite() && v >= 0.0 } ?: 0.0
        }

        // Compute weighted annualized volatility of portfolio
        val rawWeightedVol = valuations.sumOf { (_, valuePair, vol) ->
            val weight = valuePair.first.third / totalPortfolioUsd
            weight * vol.annualizedVolatilityPct
        }
        val diversificationFactor = when {
            distinctSymbols.size >= 5 -> 0.86
            distinctSymbols.size >= 3 -> 0.92
            else -> 1.0
        }
        val portfolioVolPct = (rawWeightedVol * diversificationFactor).coerceIn(5.0, 140.0)

        // Blend market stress (extreme Fear/Greed) + portfolio vol into a 0..100 volatility score
        val fgStress = abs(fg.score - 50) * 0.45
        val marketVolatilityScore = ((portfolioVolPct * 1.25) + fgStress).roundToInt().coerceIn(5, 100)
        val regime = when {
            portfolioVolPct >= 52.0 || marketVolatilityScore >= 76 -> VolatilityRegime.HIGH
            portfolioVolPct >= 35.0 || marketVolatilityScore >= 56 -> VolatilityRegime.ELEVATED
            portfolioVolPct < 20.0 && marketVolatilityScore < 32 -> VolatilityRegime.LOW
            else -> VolatilityRegime.MODERATE
        }

        val recommendations = valuations.map { (holding, valuePair, vol) ->
            val (resolved, liveNative, valueUsd) = valuePair.first
            val preGuard = valuePair.second
            val currentWeightPct = (valueUsd / totalPortfolioUsd) * 100.0
            val symbolTargetPct = resolvedTargets[holding.tvSymbol] ?: (100.0 / distinctSymbols.size.coerceAtLeast(1))
            val symTotalUsd = symbolTotalsUsd[holding.tvSymbol] ?: 0.0
            val lotCount = symbolLotCounts[holding.tvSymbol] ?: 1
            val lotFraction = when {
                lotCount <= 1 -> 1.0
                symTotalUsd > 0.0 -> (valueUsd / symTotalUsd).coerceIn(0.0, 1.0)
                else -> 1.0 / lotCount.toDouble()
            }
            val targetWeightPct = symbolTargetPct * lotFraction
            val driftPct = currentWeightPct - targetWeightPct

            // Volatility-adjusted tolerance band avoids over-trading volatile assets on daily noise
            val effectiveBandPct = (2.2 + vol.annualizedVolatilityPct * 0.075).coerceIn(2.5, 9.0)

            val action = when {
                driftPct <= -effectiveBandPct -> RebalanceAction.BUY
                driftPct >= effectiveBandPct -> RebalanceAction.SELL
                else -> RebalanceAction.HOLD
            }

            val targetValueUsd = (targetWeightPct / 100.0) * totalPortfolioUsd
            val targetDeltaUsd = targetValueUsd - valueUsd // + means BUY, - means SELL

            val snap = snapshots[holding.tvSymbol]
            val quantGuard = evaluateHoldingQuantRiskGuard(
                tvSymbol = holding.tvSymbol,
                snapshot = snap,
                headlines = headlines,
                language = language,
                precomputedGuard = preGuard
            )

            val basePacing = when {
                action == RebalanceAction.HOLD -> RebalanceExecutionPacing.NO_ACTION
                regime == VolatilityRegime.HIGH || vol.annualizedVolatilityPct >= 60.0 ->
                    RebalanceExecutionPacing.DCA_THREE_TRANCHES
                regime == VolatilityRegime.ELEVATED || vol.annualizedVolatilityPct >= 38.0 ->
                    RebalanceExecutionPacing.DCA_TWO_TRANCHES
                else -> RebalanceExecutionPacing.IMMEDIATE_SINGLE
            }

            val fallbackMacroTrap = if (quantGuard == null) {
                UnifiedRegimeAndTrapState.evaluate(
                    macroRiskScorePct = GemmaBackgroundEngine.getActiveMacroRiskScorePct(),
                    catalystAssessment = GemmaBackgroundEngine.getCloudCatalystAssessment(resolved.symbol)
                )
            } else {
                null
            }
            val unifiedRegimeTrap = quantGuard?.regimeAndTrap ?: fallbackMacroTrap
            // Enforce staged execution (1x/2x/3x) consistently from UnifiedRegimeAndTrapState (Pillar 4)
            val pacing = if (action == RebalanceAction.BUY && unifiedRegimeTrap != null) {
                when {
                    unifiedRegimeTrap.isTrapDetected || quantGuard?.isTrapWarning == true ->
                        RebalanceExecutionPacing.DCA_THREE_TRANCHES
                    (unifiedRegimeTrap.isRegimeShift || quantGuard?.isDriftDetected == true ||
                        quantGuard?.isFalsePositiveElevated == true ||
                        unifiedRegimeTrap.macroStressLevel == MacroStressLevel.ELEVATED ||
                        unifiedRegimeTrap.macroStressLevel == MacroStressLevel.CRITICAL) &&
                        basePacing == RebalanceExecutionPacing.IMMEDIATE_SINGLE ->
                        RebalanceExecutionPacing.DCA_TWO_TRANCHES
                    else -> basePacing
                }
            } else {
                basePacing
            }

            val rawTrancheUsd = if (action == RebalanceAction.HOLD) {
                0.0
            } else {
                abs(targetDeltaUsd) * pacing.trancheFraction
            }

            // Pillar 3: Single UnifiedPositionSizingService haircut (bounded non-compounding stress envelope)
            var riskAdjustmentNote = ""
            val trancheUsd = if (action == RebalanceAction.BUY && rawTrancheUsd > 0.0 && (quantGuard != null || unifiedRegimeTrap != null)) {
                val unifiedHaircut = UnifiedPositionSizingService.computeUnifiedKellyHaircut(
                    regimeAndTrap = unifiedRegimeTrap ?: UnifiedRegimeAndTrapState(),
                    falsePositiveRatePct = if (quantGuard?.isFalsePositiveElevated == true) 35 else 0
                )
                val isRiskRestricted = unifiedHaircut.multiplier < 0.99
                val riskScaledUsd = rawTrancheUsd * unifiedHaircut.multiplier
                val cappedUsd = if (quantGuard != null) {
                    val effectiveAllocPct = if (isRiskRestricted) {
                        quantGuard.kellyAllocationPct.coerceIn(2.0, 25.0)
                    } else {
                        max(quantGuard.kellyAllocationPct, quantGuard.volTargetAllocationPct * 0.75).coerceIn(8.0, 25.0)
                    }
                    val maxTrancheUsd = totalPortfolioUsd * (effectiveAllocPct / 100.0)
                    val trimmed = min(riskScaledUsd, maxTrancheUsd)
                    if (trimmed < rawTrancheUsd * 0.96) {
                        riskAdjustmentNote = buildQuantRiskAdjustmentNote(
                            guard = quantGuard,
                            effectiveAllocPct = effectiveAllocPct,
                            wasAllocCapped = riskScaledUsd > maxTrancheUsd,
                            isId = isId
                        )
                    }
                    trimmed
                } else {
                    if (unifiedHaircut.multiplier < 0.99) {
                        riskAdjustmentNote = if (isId) {
                            " Penyesuaian risiko makro/katalis aktif (x${String.format(Locale.US, "%.2f", unifiedHaircut.multiplier)})."
                        } else {
                            " Macro/catalyst risk haircut active (${String.format(Locale.US, "%.2f", unifiedHaircut.multiplier)}x)."
                        }
                    }
                    riskScaledUsd
                }
                val gemmaNote = if (GemmaBackgroundEngine.getPortfolioKellyRiskMultiplier() < 1.0) {
                    GemmaBackgroundEngine.getRebalanceMacroNote(isId).orEmpty()
                } else ""
                riskAdjustmentNote += gemmaNote
                cappedUsd
            } else {
                if (action == RebalanceAction.SELL &&
                    (unifiedRegimeTrap?.isTrapDetected == true || unifiedRegimeTrap?.isRegimeShift == true ||
                        quantGuard?.isTrapWarning == true || quantGuard?.isDriftDetected == true)
                ) {
                    riskAdjustmentNote = if (isId) {
                        " Prioritas pangkas dinaikkan karena deteksi ${if (quantGuard?.isTrapWarning == true || unifiedRegimeTrap?.isTrapDetected == true) "pola jebakan terpadu" else "pergeseran rezim"}."
                    } else {
                        " Trim priority boosted due to ${if (quantGuard?.isTrapWarning == true || unifiedRegimeTrap?.isTrapDetected == true) "unified trap warning" else "regime shift detection"}."
                    }
                }
                rawTrancheUsd
            }

            val isIdx = holding.category == AssetCategory.IDX_STOCK.name
            val trancheNative = if (isIdx) trancheUsd * safeRate else trancheUsd
            val trancheUnits = if (liveNative > 0.0 && action != RebalanceAction.HOLD) {
                trancheNative / liveNative
            } else {
                0.0
            }

            val driftRatio = abs(driftPct) / effectiveBandPct
            val quantPriorityBoost = if (action == RebalanceAction.SELL && quantGuard != null &&
                (quantGuard.isTrapWarning || quantGuard.isDriftDetected)
            ) 8.0 else 0.0
            val mlAdj = when (action) {
                RebalanceAction.BUY -> quantGuard?.mlAdjustmentPts ?: 0
                RebalanceAction.SELL -> -(quantGuard?.mlAdjustmentPts ?: 0)
                RebalanceAction.HOLD -> 0
            }
            val priorityScore = when (action) {
                RebalanceAction.HOLD -> (driftRatio * 35.0).roundToInt().coerceIn(5, 45)
                else -> (50.0 + driftRatio * 22.0 + (vol.annualizedVolatilityPct * 0.15) + quantPriorityBoost + mlAdj)
                    .roundToInt().coerceIn(52, 100)
            }

            val rationale = buildActionRationale(
                symbol = resolved.symbol,
                action = action,
                currentWeightPct = currentWeightPct,
                targetWeightPct = targetWeightPct,
                driftPct = driftPct,
                effectiveBandPct = effectiveBandPct,
                volPct = vol.annualizedVolatilityPct,
                pacing = pacing,
                isId = isId
            ) + riskAdjustmentNote

            RebalanceRecommendation(
                holdingId = holding.id,
                asset = resolved,
                currentUnits = holding.quantity,
                livePriceNative = liveNative,
                currentValueUsd = valueUsd,
                currentWeightPct = currentWeightPct,
                targetWeightPct = targetWeightPct,
                driftPct = driftPct,
                annualizedVolatilityPct = vol.annualizedVolatilityPct,
                atrPercent = vol.atrPercent,
                effectiveDriftBandPct = effectiveBandPct,
                action = action,
                targetDeltaUsd = targetDeltaUsd,
                recommendedTrancheUsd = trancheUsd,
                recommendedTrancheUnits = trancheUnits,
                executionPacing = pacing,
                priorityScore = priorityScore,
                rationale = rationale
            )
        }.sortedWith(
            compareByDescending<RebalanceRecommendation> { it.action != RebalanceAction.HOLD }
                .thenByDescending { it.priorityScore }
                .thenByDescending { abs(it.driftPct) }
        )

        val buyRecs = recommendations.filter { it.action == RebalanceAction.BUY }
        val sellRecs = recommendations.filter { it.action == RebalanceAction.SELL }
        val maxDrift = recommendations.maxOfOrNull { abs(it.driftPct) } ?: 0.0

        val signatureParts = recommendations.sortedBy { it.asset.tvSymbol }.joinToString("|") {
            "${it.asset.symbol}:${String.format(Locale.US, "%.1f", it.currentWeightPct)}->${String.format(Locale.US, "%.1f", it.targetWeightPct)}"
        }
        val riskGuardSig = GemmaBackgroundEngine.getRiskGuardSignature(null)
        val cacheVer = AnalysisCacheVersion.current()
        val signature = "${signatureParts}_${regime.name}_${language.code}_${riskGuardSig}_v$cacheVer"

        val weightBySymbol = recommendations.associate { it.asset.symbol.uppercase(Locale.US) to it.currentWeightPct }
        val complementary = PortfolioPatternAndCollabEngine.recommendComplements(
            holdings = holdings,
            snapshots = snapshots,
            currentWeightsBySymbol = weightBySymbol,
            maxSuggestions = 3
        )

        return PortfolioRebalancePlan(
            totalPortfolioUsd = totalPortfolioUsd,
            targetSumPct = if (rawTargetSum > 0.0) rawTargetSum else 100.0,
            portfolioVolatilityPct = portfolioVolPct,
            marketVolatilityScore = marketVolatilityScore,
            volatilityRegime = regime,
            fearAndGreedScore = fg.score,
            maxDriftPct = maxDrift,
            buyCount = buyRecs.size,
            sellCount = sellRecs.size,
            holdCount = recommendations.count { it.action == RebalanceAction.HOLD },
            totalBuyUsd = buyRecs.sumOf { it.recommendedTrancheUsd },
            totalSellUsd = sellRecs.sumOf { it.recommendedTrancheUsd },
            recommendations = recommendations,
            normalizedTargets = resolvedTargets,
            portfolioSignature = signature,
            complementarySuggestions = complementary
        )
    }

    @JvmOverloads
    fun computeAssetVolatility(
        category: AssetCategory,
        snapshot: MarketAssetSnapshot?,
        precomputedGuard: com.example.domain.candlestick.SanitizedOhlcvSeries? = null
    ): AssetVolatilityMetric {
        val rawCandles = snapshot?.dailyCandles.orEmpty()
        val candles = if (rawCandles.size >= 6) {
            (precomputedGuard ?: OhlcvDataGuard.sanitizeAndValidate(rawCandles)).candles.ifEmpty { rawCandles }
        } else {
            rawCandles
        }
        if (candles.size >= 6) {
            val returns = ArrayList<Double>(candles.size - 1)
            val atrPcts = ArrayList<Double>(candles.size - 1)
            val startIdx = max(1, candles.size - 21)
            for (i in startIdx until candles.size) {
                val prevClose = candles[i - 1].close
                val cur = candles[i]
                if (prevClose > 0.0 && cur.close > 0.0) {
                    returns.add((cur.close - prevClose) / prevClose)
                    val tr = max(
                        cur.high - cur.low,
                        max(abs(cur.high - prevClose), abs(cur.low - prevClose))
                    )
                    atrPcts.add((tr / cur.close) * 100.0)
                }
            }
            if (returns.size >= 4) {
                val dailyStd = sampleStdDev(returns)
                val annualized = (dailyStd * sqrt(252.0) * 100.0).coerceIn(6.0, 140.0)
                val atrPct = if (atrPcts.isNotEmpty()) atrPcts.average().coerceIn(0.3, 25.0) else (annualized / sqrt(252.0))
                return AssetVolatilityMetric(annualizedVolatilityPct = annualized, atrPercent = atrPct)
            }
        }

        val spark = snapshot?.sparklineCloses.orEmpty().filter { it.isFinite() && it > 0.0 }
        if (spark.size >= 4) {
            val returns = ArrayList<Double>(spark.size - 1)
            for (i in 1 until spark.size) {
                returns.add((spark[i] - spark[i - 1]) / spark[i - 1])
            }
            val std = sampleStdDev(returns)
            val safeChg = snapshot?.changePercent?.takeIf { it.isFinite() } ?: 0.0
            val dailyChangeBoost = abs(safeChg) * 2.2
            val annualized = max(std * sqrt(252.0) * 100.0, defaultCategoryVol(category) * 0.65 + dailyChangeBoost)
                .coerceIn(7.0, 140.0)
            val atrPct = (annualized / sqrt(252.0) * 1.15).coerceIn(0.4, 20.0)
            return AssetVolatilityMetric(annualizedVolatilityPct = annualized, atrPercent = atrPct)
        }

        val safeChg = snapshot?.changePercent?.takeIf { it.isFinite() } ?: 0.0
        val changeBoost = abs(safeChg) * 4.5
        val fallbackVol = (defaultCategoryVol(category) + changeBoost).coerceIn(8.0, 130.0)
        return AssetVolatilityMetric(
            annualizedVolatilityPct = fallbackVol,
            atrPercent = (fallbackVol / sqrt(252.0) * 1.15).coerceIn(0.5, 18.0)
        )
    }

    fun computeEqualWeightTargets(holdings: List<PortfolioHolding>): Map<String, Double> {
        if (holdings.isEmpty()) return emptyMap()
        val distinctSymbols = holdings.map { it.tvSymbol }.distinct()
        val equal = 100.0 / distinctSymbols.size.toDouble()
        return distinctSymbols.associateWith { (equal * 10.0).roundToInt() / 10.0 }
            .let { normalizeMapTo100(it) }
    }

    fun computeRiskParityTargets(
        holdings: List<PortfolioHolding>,
        snapshots: Map<String, MarketAssetSnapshot>
    ): Map<String, Double> {
        if (holdings.isEmpty()) return emptyMap()
        val distinctHoldings = holdings.distinctBy { it.tvSymbol }
        val seriesInfo = distinctHoldings.map { h ->
            val snap = snapshots[h.tvSymbol]
            val vol = computeAssetVolatility(h.toResolvedAsset().category, snap)
            val closes = snap?.dailyCandles?.map { it.close }?.filter { it > 0.0 }?.takeIf { it.size >= 6 }
                ?: snap?.sparklineCloses?.filter { it > 0.0 }?.takeIf { it.size >= 6 }
                ?: emptyList()
            val rets = if (closes.size >= 6) {
                DoubleArray(closes.size - 1) { idx ->
                    ln(max(closes[idx + 1], 1e-8) / max(closes[idx], 1e-8)).coerceIn(-0.35, 0.35)
                }
            } else DoubleArray(0)
            Triple(h.tvSymbol, vol.annualizedVolatilityPct.coerceAtLeast(6.0), rets)
        }
        val raw = mutableMapOf<String, Double>()
        for (i in seriesInfo.indices) {
            val (symI, volI, retsI) = seriesInfo[i]
            var posCorrSum = 0.0
            var corrPairs = 0
            if (retsI.size >= 5 && seriesInfo.size >= 2) {
                for (j in seriesInfo.indices) {
                    if (i == j) continue
                    val retsJ = seriesInfo[j].third
                    if (retsJ.size >= 5) {
                        val c = pearsonCorrelation(retsI, retsJ)
                        posCorrSum += max(0.0, c)
                        corrPairs++
                    }
                }
            }
            val clusterPenalty = 1.0 + (if (corrPairs > 0) (posCorrSum / corrPairs) * 0.35 else 0.0)
            raw[symI] = 1.0 / (volI * clusterPenalty)
        }
        val sumInv = raw.values.sum().coerceAtLeast(0.0001)
        val pctMap = raw.mapValues { (_, w) -> (w / sumInv) * 100.0 }
        return normalizeMapTo100(pctMap)
    }

    private fun pearsonCorrelation(a: DoubleArray, b: DoubleArray): Double {
        val w = min(20, min(a.size, b.size))
        if (w < 4) return 0.0
        val oa = a.size - w
        val ob = b.size - w
        var ma = 0.0
        var mb = 0.0
        for (k in 0 until w) {
            ma += a[oa + k]
            mb += b[ob + k]
        }
        ma /= w
        mb /= w
        var num = 0.0
        var da2 = 0.0
        var db2 = 0.0
        for (k in 0 until w) {
            val da = a[oa + k] - ma
            val db = b[ob + k] - mb
            num += da * db
            da2 += da * da
            db2 += db * db
        }
        val den = sqrt(da2 * db2)
        return if (den > 1e-10) (num / den).coerceIn(-1.0, 1.0) else 0.0
    }

    fun normalizeMapTo100(raw: Map<String, Double>): Map<String, Double> {
        if (raw.isEmpty()) return emptyMap()
        val positive = raw.mapValues { (_, v) ->
            if (v.isFinite() && v > 0.0) v else 0.0
        }
        val total = positive.values.sum()
        if (!total.isFinite() || total <= 0.0001) {
            val equalRounded = (((100.0 / raw.size) * 10.0).roundToInt() / 10.0)
            val equalMap = raw.keys.associateWith { equalRounded }.toMutableMap()
            val eqDiff = 100.0 - equalMap.values.sum()
            val firstKey = equalMap.keys.firstOrNull()
            if (firstKey != null && abs(eqDiff) >= 0.05) {
                equalMap[firstKey] = (((equalMap[firstKey] ?: 0.0) + eqDiff) * 10.0).roundToInt() / 10.0
            }
            return equalMap
        }
        val scaled = positive.mapValues { (_, v) -> ((v / total) * 1000.0).roundToInt() / 10.0 }.toMutableMap()
        val diff = 100.0 - scaled.values.sum()
        val largestKey = scaled.maxByOrNull { it.value }?.key
        if (largestKey != null && abs(diff) >= 0.05) {
            scaled[largestKey] = (((scaled[largestKey] ?: 0.0) + diff) * 10.0).roundToInt() / 10.0
        }
        return scaled
    }

    private fun resolveNormalizedTargets(
        holdings: List<PortfolioHolding>,
        customTargets: Map<String, Double>
    ): Map<String, Double> {
        val distinctSymbols = holdings.map { it.tvSymbol }.distinct()
        if (distinctSymbols.isEmpty()) return emptyMap()

        val hasAnySaved = distinctSymbols.any {
            val v = customTargets[it]
            v != null && v.isFinite() && v > 0.0
        }
        if (!hasAnySaved) {
            return computeEqualWeightTargets(holdings)
        }

        val filled = distinctSymbols.associateWith { sym ->
            customTargets[sym]?.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
        }
        return normalizeMapTo100(filled)
    }

    private fun buildActionRationale(
        symbol: String,
        action: RebalanceAction,
        currentWeightPct: Double,
        targetWeightPct: Double,
        driftPct: Double,
        effectiveBandPct: Double,
        volPct: Double,
        pacing: RebalanceExecutionPacing,
        isId: Boolean
    ): String {
        val curStr = fmt1(currentWeightPct)
        val tgtStr = fmt1(targetWeightPct)
        val driftStr = "${if (driftPct >= 0) "+" else ""}${fmt1(driftPct)}%"
        val bandStr = fmt1(effectiveBandPct)
        val volStr = fmt1(volPct)

        return if (isId) {
            when (action) {
                RebalanceAction.BUY ->
                    "Bobot $symbol ($curStr%) di bawah target $tgtStr% (drift $driftStr, batas ±$bandStr%). Volatilitas ${volStr}%: sarankan beli bertahap (${pacing.labelId})."
                RebalanceAction.SELL ->
                    "Bobot $symbol ($curStr%) melebihi target $tgtStr% (drift $driftStr, batas ±$bandStr%). Volatilitas ${volStr}%: amankan profit sebagian (${pacing.labelId})."
                RebalanceAction.HOLD ->
                    "Bobot $symbol ($curStr%) masih di dalam koridor target $tgtStr% (±$bandStr% pada volatilitas ${volStr}%)."
            }
        } else {
            when (action) {
                RebalanceAction.BUY ->
                    "$symbol weight ($curStr%) is below target $tgtStr% ($driftStr drift vs ±$bandStr% vol-band). At ${volStr}% vol, accumulate via ${pacing.labelEn}."
                RebalanceAction.SELL ->
                    "$symbol weight ($curStr%) exceeds target $tgtStr% ($driftStr drift vs ±$bandStr% vol-band). At ${volStr}% vol, trim via ${pacing.labelEn}."
                RebalanceAction.HOLD ->
                    "$symbol ($curStr%) sits inside its ±$bandStr% volatility-adjusted tolerance band around target $tgtStr%."
            }
        }
    }

    private fun defaultCategoryVol(category: AssetCategory): Double = when (category) {
        AssetCategory.CRYPTO -> 52.0
        AssetCategory.US_STOCK -> 26.0
        AssetCategory.IDX_STOCK -> 22.0
        AssetCategory.FUTURES -> 20.0
        AssetCategory.FOREX -> 12.0
        AssetCategory.INDEX -> 16.0
    }

    private fun sampleStdDev(values: List<Double>): Double {
        if (values.size < 2) return 0.0
        val mean = values.average()
        val variance = values.sumOf { (it - mean).pow(2) } / (values.size - 1).toDouble()
        return sqrt(max(0.0, variance))
    }

    private data class HoldingQuantRiskGuard(
        val kellyAllocationPct: Double,
        val volTargetAllocationPct: Double,
        val isDriftDetected: Boolean,
        val isTrapWarning: Boolean,
        val isFalsePositiveElevated: Boolean,
        val mlAdjustmentPts: Int,
        val regimeAndTrap: UnifiedRegimeAndTrapState
    )

    private val quantGuardLock = Any()
    private val quantGuardCache = object : LinkedHashMap<String, HoldingQuantRiskGuard>(48, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, HoldingQuantRiskGuard>?): Boolean {
            return size > 40
        }
    }

    private fun resolveGuardCandles(snapshot: MarketAssetSnapshot?): List<Candle> {
        val raw = snapshot?.dailyCandles.orEmpty().filter { it.close > 0.0 }
        if (raw.size >= 12) return raw
        val spark = snapshot?.sparklineCloses.orEmpty().filter { it.isFinite() && it > 0.0 }
        val closes = when {
            spark.size >= 14 -> spark.takeLast(20)
            spark.size >= 4 -> {
                val targetLen = 16
                List(targetLen) { idx ->
                    val pos = idx.toDouble() / (targetLen - 1).toDouble() * (spark.size - 1)
                    val lo = pos.toInt().coerceIn(0, spark.lastIndex)
                    val hi = (lo + 1).coerceIn(0, spark.lastIndex)
                    val frac = pos - lo
                    spark[lo] * (1.0 - frac) + spark[hi] * frac
                }
            }
            snapshot != null && snapshot.lastPrice > 0.0 -> {
                val prev = snapshot.previousClose.takeIf { it > 0.0 } ?: snapshot.lastPrice
                List(14) { idx ->
                    val frac = idx.toDouble() / 13.0
                    val wave = sin(idx * 0.8) * abs(snapshot.lastPrice - prev) * 0.12
                    (prev + (snapshot.lastPrice - prev) * frac + wave).coerceAtLeast(snapshot.lastPrice * 0.25)
                }
            }
            else -> return emptyList()
        }
        val baseTs = System.currentTimeMillis() - closes.size * 86_400_000L
        return closes.mapIndexed { idx, c ->
            val prev = if (idx == 0) c else closes[idx - 1]
            val spread = max(abs(c - prev) * 0.4, c * 0.004)
            Candle(
                timestampMillis = baseTs + idx * 86_400_000L,
                label = "S$idx",
                open = prev,
                high = max(prev, c) + spread * 0.5,
                low = max(1e-6, min(prev, c) - spread * 0.5),
                close = c,
                volume = 100_000L
            )
        }
    }

    private fun evaluateHoldingQuantRiskGuard(
        tvSymbol: String,
        snapshot: MarketAssetSnapshot?,
        headlines: List<MarketHeadline>,
        language: AppLanguage,
        precomputedGuard: com.example.domain.candlestick.SanitizedOhlcvSeries? = null
    ): HoldingQuantRiskGuard? {
        val rawDaily = snapshot?.dailyCandles.orEmpty()
        val usePreGuard = if (rawDaily.size >= 12) precomputedGuard else null
        val candles = usePreGuard?.candles?.takeIf { it.size >= 12 } ?: resolveGuardCandles(snapshot)
        if (candles.size < 12) return null
        val tail = candles.last()
        val headlineHash = headlines.take(4).joinToString("|") { it.id }.hashCode()
        val cacheVer = AnalysisCacheVersion.current()
        val key = "${tvSymbol}_${candles.size}_${tail.high}_${tail.low}_${tail.close}_h${headlineHash}_v$cacheVer"
        synchronized(quantGuardLock) {
            quantGuardCache[key]?.let { return it }
        }
        val low = candles.takeLast(20).minOfOrNull { it.low }?.takeIf { it > 0.0 } ?: (tail.close * 0.95)
        val high = candles.takeLast(20).maxOfOrNull { it.high }?.takeIf { it > 0.0 } ?: (tail.close * 1.05)
        val sym = snapshot?.asset?.symbol ?: tvSymbol.substringAfter(':')
        val marketProfile = AssetMarketProfile.resolve(snapshot?.asset?.category, sym, true)
        val fc = CandlestickProjectionPipeline.run(
            rawCandles = candles,
            support = low,
            resistance = high,
            decimals = if (tail.close < 5.0) 4 else 2,
            language = language,
            ghostHorizon = 3,
            precomputedGuard = usePreGuard,
            marketProfile = marketProfile
        )
        val mlFeatures = AutonomousQuantSwarmEngine.extractRealMlFeatures(
            symbol = sym,
            snapshot = snapshot,
            headlines = headlines
        )
        val canonicalCal = AdaptiveMlLearningEngine.evaluateCanonicalSignal(
            rawScore = 60,
            features = mlFeatures,
            maxAdjustmentPoints = 5,
            snapshot = snapshot
        )
        val volPct = (fc.riskSizing?.realizedAnnualVolPct ?: 20.0)
        val cloudAssessment = GemmaBackgroundEngine.getCloudCatalystAssessment(sym)
        val unifiedState = UnifiedRegimeAndTrapState.evaluate(
            adwinDriftDetected = fc.driftReport?.isDriftDetected == true,
            bocpdProb = if (marketProfile.allowsIntradayBocpd) 0.15 else 0.0,
            fomcShieldActive = false,
            historicalTrapWarning = fc.trapAlert?.isTrapWarning == true,
            vpinHawkesDivergence = false,
            macroRiskScorePct = GemmaBackgroundEngine.getActiveMacroRiskScorePct(),
            catalystAssessment = cloudAssessment
        )
        val guard = HoldingQuantRiskGuard(
            kellyAllocationPct = fc.riskSizing?.recommendedPositionPct ?: 12.0,
            volTargetAllocationPct = (fc.riskSizing?.volatilityTargetFraction ?: 0.18) * 100.0,
            isDriftDetected = unifiedState.isRegimeShift,
            isTrapWarning = unifiedState.isTrapDetected,
            isFalsePositiveElevated = canonicalCal.falsePositiveRiskElevated &&
                canonicalCal.bullishProbPct < canonicalCal.bullishThresholdPct &&
                volPct >= 20.0,
            mlAdjustmentPts = canonicalCal.calibratedScore - 60,
            regimeAndTrap = unifiedState
        )
        synchronized(quantGuardLock) {
            quantGuardCache[key] = guard
        }
        return guard
    }

    private fun buildQuantRiskAdjustmentNote(
        guard: HoldingQuantRiskGuard,
        effectiveAllocPct: Double,
        wasAllocCapped: Boolean,
        isId: Boolean
    ): String {
        val reasons = mutableListOf<String>()
        if (guard.isTrapWarning) {
            reasons.add(if (isId) "pola jebakan historis (x0.50)" else "historical trap guard (0.50x)")
        } else if (guard.isDriftDetected) {
            reasons.add(if (isId) "ADWIN drift (x0.70)" else "ADWIN drift guard (0.70x)")
        } else if (guard.isFalsePositiveElevated) {
            reasons.add(if (isId) "filter sinyal palsu (x0.85)" else "false-positive guard (0.85x)")
        }
        if (wasAllocCapped) {
            val pct = fmt1(effectiveAllocPct)
            reasons.add(if (isId) "batas alokasi risiko $pct%" else "risk allocation cap $pct%")
        }
        if (reasons.isEmpty()) return ""
        return if (isId) {
            " Penyesuaian risiko aktif: ${reasons.joinToString(" + ")}."
        } else {
            " Risk guard applied: ${reasons.joinToString(" + ")}."
        }
    }

    private fun fmt1(value: Double): String = String.format(Locale.US, "%.1f", value)
}
