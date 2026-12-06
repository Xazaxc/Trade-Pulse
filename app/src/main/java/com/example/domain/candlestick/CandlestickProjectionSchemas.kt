package com.example.domain.candlestick

import com.example.domain.Candle

/**
 * Stage 1-6 strict immutable data contracts (Kotlin equivalent of Pydantic schemas)
 * for the Closed-Loop Quantitative Candlestick Projection Engine.
 *
 * Every price, probability, ratio, and attribution value is locked here so downstream
 * UI rendering and LLM/NLG writers cannot hallucinate or mutate numerical outputs.
 */

enum class HmmMarketRegime(val labelId: String, val labelEn: String) {
    BULLISH_TRENDING("Tren Naik (Bullish)", "Bullish Trending"),
    BEARISH_TRENDING("Tren Turun (Bearish)", "Bearish Trending"),
    SIDEWAYS("Konsolidasi (Sideways)", "Sideways / Range"),
    HIGH_VOLATILITY("Volatilitas Tinggi", "High Volatility")
}

enum class BanditStrategyArm(val labelId: String, val labelEn: String) {
    HAMMER_REVERSAL("Pantulan Hammer / Wick", "Hammer / Wick Reversal"),
    ENGULFING_MOMENTUM("Momentum Engulfing", "Engulfing Momentum"),
    MARUBOZU_BREAKOUT("Breakout Marubozu", "Marubozu Breakout"),
    DOJI_MEAN_REVERSION("Mean-Reversion Doji", "Doji Mean Reversion"),
    TREND_CONTINUATION("Kelanjutan Tren EMA", "EMA Trend Continuation")
}

data class AnomalyTickFlag(
    val index: Int,
    val label: String,
    val modifiedZScore: Double,
    val isolationScore: Double,
    val reason: String
)

data class DataGuardReport(
    val inputCount: Int,
    val validCount: Int,
    val droppedInvalidCount: Int,
    val repairedOhlcInvariantsCount: Int,
    val anomalyTickCount: Int,
    val anomalies: List<AnomalyTickFlag> = emptyList(),
    val isDataHealthy: Boolean = true
)

data class SanitizedOhlcvSeries(
    val candles: List<Candle>,
    val report: DataGuardReport
)

/**
 * Single projected ghost candle (step 1..5 ahead) with strict OHLC invariants
 * and 80% statistical probability cone bounds (upperBound >= high, lowerBound <= low).
 */
data class ProjectedGhostCandle(
    val stepIndex: Int,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val upperBound: Double,
    val lowerBound: Double,
    val bullProbabilityPct: Int
)

data class PatternFeatureSnapshot(
    val patternNameId: String,
    val patternNameEn: String,
    val signedStrength: Double, // -1.0 (strong bearish) .. +1.0 (strong bullish)
    val activeArm: BanditStrategyArm
)

data class HmmRegimeReport(
    val regime: HmmMarketRegime,
    val bullishPosterior: Double,
    val bearishPosterior: Double,
    val sidewaysPosterior: Double,
    val highVolatilityPosterior: Double,
    val persistenceConfidencePct: Int,
    val newsSentimentScore: Double? = null // optional async plug-in (-1.0..+1.0)
)

data class BanditStrategyArmReport(
    val recommendedArm: BanditStrategyArm,
    val activeCandleArm: BanditStrategyArm,
    val ucbScore: Double,
    val winRatePct: Int,
    val trials: Int
)

/**
 * Fractional Quarter-Kelly Criterion combined with Volatility Targeting
 * and ATR-based Stop Loss.
 */
data class KellyVolatilitySizing(
    val fullKellyFraction: Double,
    val fractionalKellyFraction: Double,
    val volatilityTargetFraction: Double,
    val recommendedPositionPct: Double, // final capped allocation % (0..25%)
    val payoffRatioB: Double,           // b = reward / risk
    val realizedAnnualVolPct: Double,
    val atrStopLossPrice: Double,
    val riskReducedByAlert: Boolean
)

/**
 * SHAP-style additive marginal contribution of a single feature to the
 * directional probability shift away from 50%.
 */
data class FeatureAttributionItem(
    val key: String,
    val labelId: String,
    val labelEn: String,
    val signedImpactPts: Double, // percentage-point shift (e.g. +6.4 or -4.2)
    val featureValueLabel: String
)

/**
 * River ADWIN-equivalent Hoeffding-bound concept drift diagnostic on causal
 * out-of-sample walk-forward accuracy.
 */
data class AdwinDriftReport(
    val isDriftDetected: Boolean,
    val recentAccuracyPct: Int,
    val baselineAccuracyPct: Int,
    val accuracyDeltaPct: Int,
    val hoeffdingBoundPct: Double,
    val evaluatedSamples: Int
)

/**
 * Historical Trap Vector Memory (cosine similarity lookup over past failed
 * walk-forward setups) to warn before repeating a bull/bear trap.
 */
data class HistoricalTrapAlert(
    val isTrapWarning: Boolean,
    val maxSimilarityPct: Int,
    val matchedPatternLabel: String,
    val historicalFailReturnPct: Double,
    val trapCasesTracked: Int,
    val adviceId: String,
    val adviceEn: String
)

data class WalkForwardValidationStats(
    val evaluatedBars: Int,
    val directionalAccuracyPct: Int,
    val brierScore: Double,
    val rawBullProbabilityPct: Int,
    val calibratedBullProbabilityPct: Int
)
