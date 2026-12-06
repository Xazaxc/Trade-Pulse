package com.example.domain

import androidx.compose.runtime.Immutable
import com.example.data.AssetCategory
import com.example.domain.candlestick.HmmMarketRegime
import com.example.ui.components.MarketSessionPhase
import com.example.ui.components.MarketSessionStatus
import com.example.util.AppLanguage
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class TradeExecutionAction(
    val labelId: String,
    val labelEn: String
) {
    MUST_BUY_TODAY("BELI HARI INI", "BUY TODAY"),
    WAIT_BUY_LIMIT_PULLBACK("PASANG BUY LIMIT", "PLACE BUY LIMIT"),
    HOLD_WAIT("TAHAN / PANTAU", "HOLD / WAIT"),
    MUST_SELL_TAKE_PROFIT_TODAY("JUAL / AMBIL PROFIT", "SELL / TAKE PROFIT"),
    EXIT_AVOID("HINDARI / JUAL", "AVOID / EXIT")
}

@Immutable
data class ActionableTradeTimingPlan(
    val symbol: String,
    val action: TradeExecutionAction,
    val isMustActToday: Boolean,
    val mustActDirection: String, // "BUY", "SELL", or "NONE"
    val convictionScore: Int,
    val recommendedBuyPrice: Double,
    val buyZoneLow: Double,
    val buyZoneHigh: Double,
    val sellTakeProfit1: Double,
    val sellTakeProfit2: Double,
    val stopLossPrice: Double,
    val breakoutTriggerPrice: Double,
    val riskRewardRatio: Double,
    val actionBadgeId: String,
    val actionBadgeEn: String,
    val todayDecisionId: String,
    val todayDecisionEn: String,
    val whenToBuyId: String,
    val whenToBuyEn: String,
    val whenToSellId: String,
    val whenToSellEn: String,
    val holdingHorizonId: String,
    val holdingHorizonEn: String,
    val algorithmAlignmentSummaryId: String,
    val algorithmAlignmentSummaryEn: String,
    val walkForwardVerdict: BacktestSignalVerdict?,
    val recommendedPositionPct: Int,
    val componentScores: Map<String, Int>
)

/**
 * Multi-Algorithm Buy/Sell Price & Execution Timing Unification Engine.
 *
 * Strictly fuses:
 * 1. [TechnicalEngine] (5-pillar technical score, Support/Resistance, Fibonacci Golden Pocket, ATR-14)
 * 2. [CandlestickProjectionPipeline] (calibrated ghost candle probability, HMM regime, trap/ADWIN drift guard)
 * 3. [WalkForwardBacktestEngine] (out-of-sample Sharpe, Profit Factor, Fold stability, confidence gate)
 * 4. [MarketSessionStatus] (exchange open/closed timing awareness)
 *
 * Produces one deterministic, non-contradictory "When to Buy / What Price / When to Sell / Act Today?" plan
 * that powers both AssetDetailScreen and synchronized throttled notifications.
 */
object UnifiedExecutionTimingEngine {

    fun evaluateWithCandles(
        symbol: String,
        candles: List<Candle>,
        mode: StrategyMode = StrategyMode.TRADING,
        category: AssetCategory = AssetCategory.US_STOCK,
        language: AppLanguage = AppLanguage.ID,
        newsSentimentScore: Double = 0.0,
        sessionStatus: MarketSessionStatus? = null
    ): Pair<TechnicalAnalysisResult, ActionableTradeTimingPlan>? {
        val analysis = TechnicalEngine.analyzeTechnicals(
            symbol = symbol,
            candles = candles,
            mode = mode,
            category = category,
            language = language,
            newsSentimentScore = newsSentimentScore
        ) ?: return null

        val wfReport = if (candles.size >= 40) {
            WalkForwardBacktestEngine.runWalkForwardValidation(
                symbol = symbol,
                rawCandles = candles,
                foldCount = 4
            )
        } else null

        val plan = evaluate(
            analysis = analysis,
            walkForwardReport = wfReport,
            sessionStatus = sessionStatus,
            language = language,
            sufficientCandleDepth = candles.size >= 20
        )
        return analysis to plan
    }

    fun evaluate(
        analysis: TechnicalAnalysisResult,
        walkForwardReport: WalkForwardBacktestReport? = null,
        sessionStatus: MarketSessionStatus? = null,
        language: AppLanguage = AppLanguage.ID,
        sufficientCandleDepth: Boolean = true
    ): ActionableTradeTimingPlan {
        val lastPrice = analysis.lastPrice.coerceAtLeast(1e-6)
        val ind = analysis.indicators
        val plan = analysis.tradingPlan
        val forecast = analysis.candlestickForecast
        val fg = analysis.assetFearAndGreed

        // 1. Pillar Weights
        val techNorm = (analysis.totalScore / 100.0).coerceIn(0.0, 1.0)
        val candleBullPct = forecast?.bullishProbabilityPct ?: 50
        val candleProbNorm = (candleBullPct / 100.0).coerceIn(0.0, 1.0)
        val liveHmmRegime = forecast?.hmmRegime?.regime

        val regimeShift = when (liveHmmRegime) {
            HmmMarketRegime.BULLISH_TRENDING -> 0.08
            HmmMarketRegime.HIGH_VOLATILITY -> if (candleBullPct >= 55) 0.04 else -0.05
            HmmMarketRegime.SIDEWAYS -> 0.0
            HmmMarketRegime.BEARISH_TRENDING -> -0.14
            null -> 0.0
        }
        val trapAlert = forecast?.trapAlert
        val trapPenalty = when {
            trapAlert?.isTrapWarning == true && trapAlert.maxSimilarityPct >= 82 -> 0.16
            trapAlert?.isTrapWarning == true -> 0.08
            else -> 0.0
        }
        val driftPenalty = if (forecast?.driftReport?.isDriftDetected == true) 0.07 else 0.0
        val candlePillarNorm = (candleProbNorm + regimeShift - trapPenalty - driftPenalty).coerceIn(0.0, 1.0)

        val wfVerdict = walkForwardReport?.verdict
        val wfNorm = when (wfVerdict) {
            BacktestSignalVerdict.VALIDATED_EDGE -> {
                val sharpeBoost = (walkForwardReport.sharpeRatio.coerceIn(0.0, 2.0) / 2.0) * 0.15
                (0.84 + sharpeBoost).coerceIn(0.82, 1.0)
            }
            BacktestSignalVerdict.MARGINAL_EDGE -> 0.62
            BacktestSignalVerdict.INSUFFICIENT_DATA -> 0.50
            BacktestSignalVerdict.UNRELIABLE_REGIME -> 0.24
            null -> 0.46
        }
        val wfMultiplier = (walkForwardReport?.selfLearningConfidenceMultiplier ?: 1.0).coerceIn(0.75, 1.12)

        // Strict geometric invariants for Entry/Buy/SL/TP
        val rawStop = plan.stopLoss.coerceAtMost(plan.entryLow * 0.992).coerceAtLeast(1e-6)
        val rawBuyLow = min(plan.entryLow, plan.entryHigh).coerceAtLeast(rawStop * 1.008)
        val rawBuyHigh = max(plan.entryLow, plan.entryHigh).coerceAtLeast(rawBuyLow)

        // Pull exact confirm trigger when valid, else stay anchored inside entry zone
        val rawConfirm = forecast?.confirmTriggerPrice?.takeIf {
            it.isFinite() && it in (rawBuyLow * 0.98)..(rawBuyHigh * 1.04)
        }
        val isOverbought = ind.rsi14 > 70.0 || fg.score >= 78
        val inBuyZoneNow = lastPrice in (rawBuyLow * 0.992)..(rawBuyHigh * 1.015)
        val isChasingAboveEntry = lastPrice > rawBuyHigh * 1.018

        val optimalBuyRaw = when {
            isChasingAboveEntry || isOverbought -> (rawBuyLow + rawBuyHigh) * 0.50
            inBuyZoneNow -> min(lastPrice, (rawBuyLow * 0.45 + rawBuyHigh * 0.55))
            rawConfirm != null -> (rawBuyHigh * 0.60 + rawConfirm * 0.40)
            else -> (rawBuyLow + rawBuyHigh) * 0.50
        }

        val recommendedBuyPrice = optimalBuyRaw
            .coerceAtLeast(rawBuyLow)
            .coerceAtMost(rawBuyHigh)
        val buyZoneLow = rawBuyLow
        val buyZoneHigh = rawBuyHigh
        val stopLossPrice = rawStop.coerceAtMost(buyZoneLow * 0.992).coerceAtLeast(buyZoneLow * 0.50)

        val riskUnit = max(recommendedBuyPrice - stopLossPrice, recommendedBuyPrice * 0.005)
        val sellTp1 = max(plan.tp1, max(buyZoneHigh * 1.01, recommendedBuyPrice + riskUnit * 1.5))
        val sellTp2 = max(plan.tp2, max(sellTp1 * 1.04, recommendedBuyPrice + riskUnit * 2.5))
        val rrr = ((sellTp1 - recommendedBuyPrice) / riskUnit).coerceAtLeast(0.0)
        val breakoutTrigger = rawConfirm ?: (analysis.levels.resistance.takeIf { it > recommendedBuyPrice } ?: sellTp1)

        val geometryNorm = when {
            rrr >= 2.2 && (inBuyZoneNow || ind.validBreakout) -> 0.92
            rrr >= 1.8 && !isChasingAboveEntry -> 0.80
            rrr >= 1.5 -> 0.66
            rrr >= 1.1 -> 0.45
            else -> 0.22
        }

        val rawComposite = (
            techNorm * 0.35 +
                candlePillarNorm * 0.30 +
                wfNorm * 0.20 +
                geometryNorm * 0.15
            ) * wfMultiplier

        val convictionScore = (rawComposite * 100.0).roundToInt().coerceIn(8, 99)

        val nearOrAboveTp1 = lastPrice >= sellTp1 * 0.985
        val nearOrAboveTp2 = lastPrice >= sellTp2 * 0.99
        val coolingAtTarget = sufficientCandleDepth && nearOrAboveTp1 && (
            nearOrAboveTp2 ||
                ind.rsi14 >= 72.0 ||
                ind.bearishDivergence ||
                candleBullPct <= 43 ||
                liveHmmRegime == HmmMarketRegime.BEARISH_TRENDING
            )
        val severeStopBreakdown = lastPrice <= stopLossPrice * 1.005 && candleBullPct <= 45
        val strongBearishReversal = analysis.totalScore < 43 &&
            candleBullPct <= 39 &&
            liveHmmRegime == HmmMarketRegime.BEARISH_TRENDING

        val wfAllowsImmediateBuy = wfVerdict != BacktestSignalVerdict.UNRELIABLE_REGIME
        val highTrapBlock = trapAlert?.isTrapWarning == true && trapAlert.maxSimilarityPct >= 80
        val hasCandleReversalConfirm = (ind.candlestickPatternDetail.bias == PatternBias.BULLISH) || (candleBullPct >= 60)
        val fallingKnifeBlock = lastPrice < buyZoneLow * 0.97 && !hasCandleReversalConfirm

        val action = when {
            coolingAtTarget || severeStopBreakdown || strongBearishReversal ->
                TradeExecutionAction.MUST_SELL_TAKE_PROFIT_TODAY
            analysis.totalScore < 48 ||
                (liveHmmRegime == HmmMarketRegime.BEARISH_TRENDING && candleBullPct < 45) ||
                rrr < 1.2 ||
                (wfVerdict == BacktestSignalVerdict.UNRELIABLE_REGIME && analysis.totalScore < 65) ->
                TradeExecutionAction.EXIT_AVOID
            sufficientCandleDepth &&
                convictionScore >= 76 &&
                analysis.totalScore >= 72 &&
                candleBullPct >= 58 &&
                rrr >= 1.6 &&
                !isOverbought &&
                ind.rsi14 < 69.0 &&
                !ind.bearishDivergence &&
                liveHmmRegime != HmmMarketRegime.BEARISH_TRENDING &&
                wfAllowsImmediateBuy &&
                !highTrapBlock &&
                !fallingKnifeBlock &&
                (inBuyZoneNow || ind.validBreakout) ->
                TradeExecutionAction.MUST_BUY_TODAY
            convictionScore >= 57 &&
                analysis.totalScore >= 55 &&
                candleBullPct >= 50 &&
                rrr >= 1.4 &&
                !highTrapBlock ->
                TradeExecutionAction.WAIT_BUY_LIMIT_PULLBACK
            else ->
                TradeExecutionAction.HOLD_WAIT
        }

        val isMustActToday = action == TradeExecutionAction.MUST_BUY_TODAY ||
            action == TradeExecutionAction.MUST_SELL_TAKE_PROFIT_TODAY
        val mustActDir = when (action) {
            TradeExecutionAction.MUST_BUY_TODAY -> "BUY"
            TradeExecutionAction.MUST_SELL_TAKE_PROFIT_TODAY -> "SELL"
            else -> "NONE"
        }

        val recPosPct = when (wfVerdict) {
            BacktestSignalVerdict.VALIDATED_EDGE -> if (action == TradeExecutionAction.MUST_BUY_TODAY) 100 else 80
            BacktestSignalVerdict.MARGINAL_EDGE -> if (action == TradeExecutionAction.MUST_BUY_TODAY) 70 else 55
            BacktestSignalVerdict.UNRELIABLE_REGIME -> 30
            BacktestSignalVerdict.INSUFFICIENT_DATA, null -> 60
        }

        val isIdx = analysis.category == AssetCategory.IDX_STOCK
        fun fp(v: Double): String = formatPlanPrice(v, isIdx)

        val sessionOpen = sessionStatus?.phase == MarketSessionPhase.OPEN ||
            sessionStatus?.phase == MarketSessionPhase.PRE_MARKET ||
            sessionStatus?.phase == MarketSessionPhase.OVERNIGHT
        val sessionNoteId = when {
            sessionStatus == null -> "sesi berjalan"
            sessionOpen -> "bursa aktif (${sessionStatus.titleId})"
            else -> "bursa tutup — siapkan order limit untuk pembukaan berikutnya"
        }
        val sessionNoteEn = when {
            sessionStatus == null -> "current session"
            sessionOpen -> "market active (${sessionStatus.titleEn})"
            else -> "market closed — queue limit order for next session open"
        }

        val todayDecisionId = when (action) {
            TradeExecutionAction.MUST_BUY_TODAY ->
                "FIX BELI HARI INI ($convictionScore/100): Teknikal, proyeksi candle ($candleBullPct%), & validasi sejalan pada $sessionNoteId. Eksekusi di ${fp(recommendedBuyPrice)}."
            TradeExecutionAction.WAIT_BUY_LIMIT_PULLBACK ->
                "JANGAN KEJAR HARGA SEKARANG: Tren positif ($convictionScore/100), tetapi harga belum di titik beli ideal. Pasang Buy Limit di ${fp(recommendedBuyPrice)}."
            TradeExecutionAction.HOLD_WAIT ->
                "TAHAN DULU (BELUM FIX BELI): Konvergensi algoritma ($convictionScore/100) masih netral/konsolidasi. Tunggu tembus ${fp(breakoutTrigger)} atau turun ke ${fp(buyZoneLow)}."
            TradeExecutionAction.MUST_SELL_TAKE_PROFIT_TODAY ->
                "WAKTUNYA JUAL / AMBIL PROFIT HARI INI: Harga menyentuh area target atau konfirmasi pembalikan turun aktif. Amankan profit di ${fp(lastPrice)}."
            TradeExecutionAction.EXIT_AVOID ->
                "JANGAN BELI HARI INI (HINDARI): Tekanan distribusi/risiko masih mendominasi ($convictionScore/100). Jaga kas atau pasang proteksi ketat di SL ${fp(stopLossPrice)}."
        }

        val todayDecisionEn = when (action) {
            TradeExecutionAction.MUST_BUY_TODAY ->
                "BUY TODAY CONFIRMED ($convictionScore/100): Technicals, candle ensemble ($candleBullPct%), & backtest edge align ($sessionNoteEn). Enter near ${fp(recommendedBuyPrice)}."
            TradeExecutionAction.WAIT_BUY_LIMIT_PULLBACK ->
                "DO NOT CHASE TODAY: Trend is constructive ($convictionScore/100), but price is extended. Stage a Buy Limit order at ${fp(recommendedBuyPrice)}."
            TradeExecutionAction.HOLD_WAIT ->
                "HOLD / WAIT TODAY: Multi-algorithm score ($convictionScore/100) is consolidating. Wait for breakout above ${fp(breakoutTrigger)} or dip into ${fp(buyZoneLow)}."
            TradeExecutionAction.MUST_SELL_TAKE_PROFIT_TODAY ->
                "SELL / TAKE PROFIT TODAY: Price reached resistance target or bearish reversal triggered. Lock in gains near ${fp(lastPrice)}."
            TradeExecutionAction.EXIT_AVOID ->
                "DO NOT BUY TODAY (AVOID): Distribution or weak regime risk ($convictionScore/100). Stay in cash or protect below SL ${fp(stopLossPrice)}."
        }

        val whenToBuyId = when (action) {
            TradeExecutionAction.MUST_BUY_TODAY ->
                "Beli bertahap hari ini di ${fp(recommendedBuyPrice)} (rentang ${fp(buyZoneLow)}–${fp(buyZoneHigh)}), alokasi ${recPosPct}% dari porsi lot normal."
            TradeExecutionAction.WAIT_BUY_LIMIT_PULLBACK ->
                "Beli hanya saat harga pullback ke zona ${fp(buyZoneLow)}–${fp(buyZoneHigh)} (titik ideal ${fp(recommendedBuyPrice)}) dengan volume stabil."
            TradeExecutionAction.HOLD_WAIT ->
                "Tunggu konfirmasi penutupan candle di atas ${fp(breakoutTrigger)} atau pantulan valid dari Support ${fp(buyZoneLow)}."
            TradeExecutionAction.MUST_SELL_TAKE_PROFIT_TODAY, TradeExecutionAction.EXIT_AVOID ->
                "Tunda pembelian baru sampai skor teknikal kembali > 65 dan harga pulih di atas EMA 20."
        }

        val whenToBuyEn = when (action) {
            TradeExecutionAction.MUST_BUY_TODAY ->
                "Buy in tranches today near ${fp(recommendedBuyPrice)} (zone ${fp(buyZoneLow)}–${fp(buyZoneHigh)}) at ${recPosPct}% standard lot allocation."
            TradeExecutionAction.WAIT_BUY_LIMIT_PULLBACK ->
                "Buy only when price pulls back into ${fp(buyZoneLow)}–${fp(buyZoneHigh)} (target limit ${fp(recommendedBuyPrice)}) with steady volume."
            TradeExecutionAction.HOLD_WAIT ->
                "Wait for a confirmed candle close above ${fp(breakoutTrigger)} or bullish bounce off Support ${fp(buyZoneLow)}."
            TradeExecutionAction.MUST_SELL_TAKE_PROFIT_TODAY, TradeExecutionAction.EXIT_AVOID ->
                "Hold off on new buys until technical score recovers > 65 and price reclaims EMA 20."
        }

        val whenToSellId = "Jual 50% (TP1) di ${fp(sellTp1)} (+${fmt1(((sellTp1 - recommendedBuyPrice) / recommendedBuyPrice) * 100.0)}%), trailing sisa hingga TP2 ${fp(sellTp2)}, atau Cut Loss wajib jika jebol ${fp(stopLossPrice)}."
        val whenToSellEn = "Sell 50% (TP1) at ${fp(sellTp1)} (+${fmt1(((sellTp1 - recommendedBuyPrice) / recommendedBuyPrice) * 100.0)}%), trail remainder toward TP2 ${fp(sellTp2)}, or Stop Loss below ${fp(stopLossPrice)}."

        val horizonId = if (analysis.mode == StrategyMode.INVESTING) {
            "Investasi / Akumulasi 3–12+ bulan"
        } else {
            "Swing Trading 1–14 hari"
        }
        val horizonEn = if (analysis.mode == StrategyMode.INVESTING) {
            "3–12+ month Accumulation"
        } else {
            "1–14 day Swing Trade"
        }

        val wfLabelId = when (wfVerdict) {
            BacktestSignalVerdict.VALIDATED_EDGE -> "WF Tervalidasi (${fmt1(walkForwardReport.winRatePct)}%)"
            BacktestSignalVerdict.MARGINAL_EDGE -> "WF Moderat (${fmt1(walkForwardReport.winRatePct)}%)"
            BacktestSignalVerdict.UNRELIABLE_REGIME -> "WF Risiko Tinggi"
            BacktestSignalVerdict.INSUFFICIENT_DATA, null -> "WF Data Awal"
        }
        val wfLabelEn = when (wfVerdict) {
            BacktestSignalVerdict.VALIDATED_EDGE -> "WF Validated (${fmt1(walkForwardReport.winRatePct)}%)"
            BacktestSignalVerdict.MARGINAL_EDGE -> "WF Marginal (${fmt1(walkForwardReport.winRatePct)}%)"
            BacktestSignalVerdict.UNRELIABLE_REGIME -> "WF High Risk"
            BacktestSignalVerdict.INSUFFICIENT_DATA, null -> "WF Early Data"
        }

        val algoSummaryId = "Gabungan 4 Engine: Teknikal ${analysis.totalScore}/100 • Candle Bull $candleBullPct% (${liveHmmRegime?.labelId ?: "Normal"}) • $wfLabelId • R:R 1:${fmt2(rrr)}"
        val algoSummaryEn = "4-Engine Fusion: Tech ${analysis.totalScore}/100 • Candle Bull $candleBullPct% (${liveHmmRegime?.labelEn ?: "Normal"}) • $wfLabelEn • R:R 1:${fmt2(rrr)}"

        return ActionableTradeTimingPlan(
            symbol = analysis.symbol,
            action = action,
            isMustActToday = isMustActToday,
            mustActDirection = mustActDir,
            convictionScore = convictionScore,
            recommendedBuyPrice = recommendedBuyPrice,
            buyZoneLow = buyZoneLow,
            buyZoneHigh = buyZoneHigh,
            sellTakeProfit1 = sellTp1,
            sellTakeProfit2 = sellTp2,
            stopLossPrice = stopLossPrice,
            breakoutTriggerPrice = breakoutTrigger,
            riskRewardRatio = fmt2(rrr).toDoubleOrNull() ?: rrr,
            actionBadgeId = action.labelId,
            actionBadgeEn = action.labelEn,
            todayDecisionId = todayDecisionId,
            todayDecisionEn = todayDecisionEn,
            whenToBuyId = whenToBuyId,
            whenToBuyEn = whenToBuyEn,
            whenToSellId = whenToSellId,
            whenToSellEn = whenToSellEn,
            holdingHorizonId = horizonId,
            holdingHorizonEn = horizonEn,
            algorithmAlignmentSummaryId = algoSummaryId,
            algorithmAlignmentSummaryEn = algoSummaryEn,
            walkForwardVerdict = wfVerdict,
            recommendedPositionPct = recPosPct,
            componentScores = mapOf(
                "TECH" to (techNorm * 100.0).roundToInt(),
                "CANDLE" to (candlePillarNorm * 100.0).roundToInt(),
                "WALK_FORWARD" to (wfNorm * 100.0).roundToInt(),
                "GEOMETRY" to (geometryNorm * 100.0).roundToInt()
            )
        )
    }

    private fun formatPlanPrice(price: Double, isIdx: Boolean): String {
        if (!price.isFinite() || price <= 0.0) return "0"
        return when {
            isIdx -> "Rp${String.format(Locale.US, "%,.0f", price)}"
            price >= 1000.0 -> "$${String.format(Locale.US, "%,.2f", price)}"
            price >= 1.0 -> "$${String.format(Locale.US, "%.2f", price)}"
            else -> "$${String.format(Locale.US, "%.4f", price)}"
        }
    }

    private fun fmt1(v: Double): String = String.format(Locale.US, "%.1f", v)
    private fun fmt2(v: Double): String = String.format(Locale.US, "%.2f", v)
}
