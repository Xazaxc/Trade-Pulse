package com.example.domain

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Bounded stress-envelope haircut output from [UnifiedPositionSizingService].
 * Prevents extreme multiplicative compounding across overlapping risk guards
 * (GARCH CVaR, VPIN toxicity, BOCPD/FOMC shield, ADWIN drift, trap warnings, macro stress).
 */
data class UnifiedKellyHaircut(
    val multiplier: Double,
    val dominantPenalty: Double,
    val secondaryPenalty: Double,
    val activeGuardCount: Int,
    val isRiskReduced: Boolean
)

/**
 * Single-source-of-truth position sizing result shared by:
 * - [AutonomousQuantSwarmEngine] (`recommendedKellyCapPct`)
 * - [SwarmExtendedAndReadabilityEngine] (`safeKellyPct`)
 * - [com.example.domain.candlestick.DecisionRiskAndErrorEngine] (`KellyVolatilitySizing`)
 * - [PortfolioRebalancingEngine] (`kellyAllocationPct`)
 * - [com.example.ui.screens.AssetDetailScreen] & [com.example.ui.screens.CalculatorScreen]
 */
data class UnifiedKellySizingResult(
    val fullKellyFraction: Double,
    val fractionalKellyFraction: Double,
    val volatilityTargetFraction: Double,
    val recommendedPositionPct: Double,
    val payoffRatioB: Double,
    val realizedAnnualVolPct: Double,
    val haircut: UnifiedKellyHaircut
)

/**
 * Pilar 3 — Single Position Sizing Authority (`UnifiedPositionSizingService`).
 *
 * Consolidates all 6 legacy Kelly getters into one deterministic, NaN-safe,
 * bounded stress-envelope sizing formula.
 */
object UnifiedPositionSizingService {

    const val QUARTER_KELLY_MULTIPLIER = 0.25
    const val TARGET_ANNUAL_VOL_FRACTION = 0.15
    const val MAX_POSITION_PCT = 22.5
    const val MIN_ACTIVE_POSITION_PCT = 1.5
    const val MIN_HAIRCUT_FLOOR = 0.50

    /**
     * Computes a bounded risk-envelope haircut multiplier in `[MIN_HAIRCUT_FLOOR, 1.0]`.
     *
     * Instead of multiplying 5 independent penalties (which could collapse sizing below 0.20x),
     * takes the strongest active stress penalty plus a damped 22% contribution from additional
     * orthogonal alerts, clamped strictly to `[0.50, 1.00]`.
     */
    @JvmOverloads
    fun computeUnifiedKellyHaircut(
        cvar95DailyPct: Double = 0.0,
        vpinToxicity: Double = 0.0,
        isBocpdOrFomcShield: Boolean = false,
        isAdwinDrift: Boolean = false,
        isTrapDetected: Boolean = false,
        macroRiskScorePct: Int = 35,
        cloudTrapWarning: Boolean = false,
        falsePositiveRatePct: Int = 0
    ): UnifiedKellyHaircut {
        val safeCvar = cvar95DailyPct.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
        val safeVpin = vpinToxicity.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
        val safeMacro = macroRiskScorePct.coerceIn(0, 100)

        val penalties = ArrayList<Double>(6)

        // 1. Fat-tail GARCH CVaR / VPIN toxicity stress
        val tailPenalty = when {
            safeCvar >= 5.2 || safeVpin >= 0.76 -> 0.36
            safeCvar >= 3.6 || safeVpin >= 0.68 -> 0.22
            else -> 0.0
        }
        if (tailPenalty > 0.0) penalties.add(tailPenalty)

        // 2. BOCPD regime break or FOMC rate-decision shield
        if (isBocpdOrFomcShield) penalties.add(0.26)

        // 3. ADWIN concept drift
        if (isAdwinDrift) penalties.add(0.25)

        // 4. Historical trap cosine / VPIN-Hawkes trap / Cloud catalyst trap veto
        if (isTrapDetected || cloudTrapWarning) {
            penalties.add(if (isTrapDetected && cloudTrapWarning) 0.38 else 0.30)
        }

        // 5. Hybrid macro risk stress (non-directional guardrail)
        val macroPenalty = when {
            safeMacro >= 74 -> 0.16
            safeMacro >= 60 -> 0.08
            else -> 0.0
        }
        if (macroPenalty > 0.0) penalties.add(macroPenalty)

        // 6. Elevated false-positive rate damping
        if (falsePositiveRatePct >= 28) penalties.add(0.14)

        if (penalties.isEmpty()) {
            return UnifiedKellyHaircut(
                multiplier = 1.0,
                dominantPenalty = 0.0,
                secondaryPenalty = 0.0,
                activeGuardCount = 0,
                isRiskReduced = false
            )
        }

        val sortedDesc = penalties.sortedDescending()
        val dominant = sortedDesc.first()
        val secondarySum = sortedDesc.drop(1).sum() * 0.22
        val combinedPenalty = (dominant + secondarySum).coerceIn(0.0, 1.0 - MIN_HAIRCUT_FLOOR)
        val multiplier = (1.0 - combinedPenalty).coerceIn(MIN_HAIRCUT_FLOOR, 1.0)

        return UnifiedKellyHaircut(
            multiplier = multiplier,
            dominantPenalty = dominant,
            secondaryPenalty = secondarySum,
            activeGuardCount = penalties.size,
            isRiskReduced = multiplier < 0.999
        )
    }

    /**
     * Convenience overload accepting [UnifiedRegimeAndTrapState] directly.
     */
    @JvmOverloads
    fun computeUnifiedKellyHaircut(
        regimeAndTrap: UnifiedRegimeAndTrapState,
        cvar95DailyPct: Double = 0.0,
        vpinToxicity: Double = 0.0,
        falsePositiveRatePct: Int = 0
    ): UnifiedKellyHaircut {
        return computeUnifiedKellyHaircut(
            cvar95DailyPct = cvar95DailyPct,
            vpinToxicity = vpinToxicity,
            isBocpdOrFomcShield = regimeAndTrap.fomcShieldActive || regimeAndTrap.bocpdProb >= 0.62,
            isAdwinDrift = regimeAndTrap.adwinDriftDetected,
            isTrapDetected = regimeAndTrap.isTrapDetected,
            macroRiskScorePct = regimeAndTrap.macroRiskScorePct,
            cloudTrapWarning = regimeAndTrap.cloudTrapVeto,
            falsePositiveRatePct = falsePositiveRatePct
        )
    }

    /**
     * Computes unified Quarter-Kelly + Volatility-Target allocation with full NaN/Inf protection.
     *
     * @param enforceMinFloor when true (Swarm/Portfolio advisory caps), clamps to `[1.5%, 22.5%]`;
     *                        when false (strict trade sizing with negative edge), allows `0.0%`.
     */
    @JvmOverloads
    fun computeUnifiedSizing(
        winProbability: Double,
        entryPrice: Double = 100.0,
        stopLossPrice: Double = 95.0,
        targetPrice: Double = 110.0,
        atr14: Double = 2.0,
        realizedAnnualVolFraction: Double = 0.25,
        payoffRatioOverride: Double? = null,
        haircut: UnifiedKellyHaircut = UnifiedKellyHaircut(1.0, 0.0, 0.0, 0, false),
        enforceMinFloor: Boolean = false
    ): UnifiedKellySizingResult {
        val p = (winProbability.takeIf { it.isFinite() } ?: 0.50).coerceIn(0.05, 0.95)
        val q = 1.0 - p

        val payoffB = if (payoffRatioOverride != null && payoffRatioOverride.isFinite() && payoffRatioOverride > 0.0) {
            payoffRatioOverride.coerceIn(0.35, 6.0)
        } else {
            val safeEntry = entryPrice.takeIf { it.isFinite() && it > 0.0 } ?: 100.0
            val finiteAtr = atr14.takeIf { it.isFinite() && it > 0.0 } ?: 0.0
            val safeAtr = max(finiteAtr, safeEntry * 0.006)
            val safeStop = stopLossPrice.takeIf { it.isFinite() && it > 0.0 } ?: (safeEntry - safeAtr)
            val safeTarget = targetPrice.takeIf { it.isFinite() && it > 0.0 } ?: (safeEntry + 1.5 * safeAtr)
            val risk = max(abs(safeEntry - safeStop), 0.5 * safeAtr)
            val reward = max(abs(safeTarget - safeEntry), 0.75 * safeAtr)
            (reward / risk).coerceIn(0.35, 6.0)
        }

        val fullKelly = (((p * payoffB) - q) / payoffB).takeIf { it.isFinite() } ?: 0.0
        val fractionalKelly = (max(0.0, fullKelly) * QUARTER_KELLY_MULTIPLIER).coerceIn(0.0, MAX_POSITION_PCT / 100.0)

        val safeVolFrac = (realizedAnnualVolFraction.takeIf { it.isFinite() && it > 0.0 } ?: 0.25).coerceIn(0.08, 2.50)
        val volTargetFrac = (TARGET_ANNUAL_VOL_FRACTION / safeVolFrac).coerceIn(0.03, 0.35)

        val baseAlloc = min(fractionalKelly, volTargetFrac)
        val safeMult = haircut.multiplier.takeIf { it.isFinite() }?.coerceIn(MIN_HAIRCUT_FLOOR, 1.0) ?: 1.0
        val rawPct = (baseAlloc * safeMult * 100.0).takeIf { it.isFinite() } ?: 0.0
        val recommendedPct = if (enforceMinFloor) {
            rawPct.coerceIn(MIN_ACTIVE_POSITION_PCT, MAX_POSITION_PCT)
        } else {
            rawPct.coerceIn(0.0, MAX_POSITION_PCT)
        }

        return UnifiedKellySizingResult(
            fullKellyFraction = fullKelly,
            fractionalKellyFraction = fractionalKelly,
            volatilityTargetFraction = volTargetFrac,
            recommendedPositionPct = recommendedPct,
            payoffRatioB = payoffB,
            realizedAnnualVolPct = safeVolFrac * 100.0,
            haircut = haircut
        )
    }

    /**
     * Derives a safe default risk-per-trade percentage for [com.example.ui.screens.CalculatorScreen]
     * anchored to the active asset's unified Kelly sizing and regime stress.
     */
    fun recommendedCalculatorRiskPct(
        analysis: TechnicalAnalysisResult?,
        defaultRiskPct: Double = 2.0
    ): Double {
        val fc = analysis?.candlestickForecast ?: return defaultRiskPct.coerceIn(0.5, 5.0)
        val basePosPct = fc.riskSizing?.recommendedPositionPct?.takeIf { it.isFinite() && it > 0.0 } ?: 8.0
        val isRiskReduced = fc.driftReport?.isDriftDetected == true || fc.trapAlert?.isTrapWarning == true
        val riskFraction = (basePosPct * 0.18 * (if (isRiskReduced) 0.75 else 1.0))
        return riskFraction.coerceIn(0.5, 3.0)
    }
}
