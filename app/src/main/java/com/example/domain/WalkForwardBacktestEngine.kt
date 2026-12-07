package com.example.domain

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

enum class BacktestSignalVerdict {
    VALIDATED_EDGE,
    MARGINAL_EDGE,
    UNRELIABLE_REGIME,
    INSUFFICIENT_DATA
}

data class BacktestStrategyParams(
    val fastEma: Int,
    val slowEma: Int,
    val rsiEntryMax: Double,
    val atrStopMult: Double,
    val takeProfitRMultiple: Double
)

data class BacktestTradeRecord(
    val entryIndex: Int,
    val exitIndex: Int,
    val entryTimestampMillis: Long,
    val exitTimestampMillis: Long,
    val entryPrice: Double,
    val exitPrice: Double,
    val returnPct: Double,
    val exitReason: String,
    val foldNumber: Int
)

data class WalkForwardFoldResult(
    val foldNumber: Int,
    val trainStartIdx: Int,
    val trainEndIdx: Int,
    val testStartIdx: Int,
    val testEndIdx: Int,
    val selectedParams: BacktestStrategyParams,
    val tradeCount: Int,
    val winRatePct: Double,
    val foldReturnPct: Double,
    val maxDrawdownPct: Double
)

data class WalkForwardBacktestReport(
    val symbol: String,
    val totalCandlesEvaluated: Int,
    val totalTrades: Int,
    val winningTrades: Int,
    val losingTrades: Int,
    val winRatePct: Double,
    val sharpeRatio: Double,
    val maxDrawdownPct: Double,
    val profitFactor: Double,
    val totalReturnPct: Double,
    val expectancyPct: Double,
    val outOfSampleStabilityPct: Double,
    val equityCurve: List<Double>,
    val folds: List<WalkForwardFoldResult>,
    val recentTrades: List<BacktestTradeRecord>,
    val verdict: BacktestSignalVerdict,
    val selfLearningConfidenceMultiplier: Double,
    val bestActiveParams: BacktestStrategyParams?,
    val summaryId: String,
    val summaryEn: String,
    val howToUseStepsId: List<String> = emptyList(),
    val howToUseStepsEn: List<String> = emptyList(),
    val actionDirectiveId: String = "",
    val actionDirectiveEn: String = "",
    val recommendedPositionSizingPct: Int = 60
)

/**
 * Institutional Walk-Forward Strategy Backtesting Engine.
 *
 * Strictly prevents look-ahead bias and overfitting by:
 * 1. Validating historical OHLCV integrity (finite, positive, non-synthetic-flat, monotonic).
 * 2. Splitting history into rolling train -> unseen out-of-sample (OOS) test folds.
 * 3. Selecting optimal EMA/RSI/ATR parameters ONLY inside each training window, then executing
 *    the strategy strictly forward on the unseen test window with realistic 0.08% per-side slippage/fees.
 * 4. Producing Win Rate, annualized Sharpe Ratio, Max Drawdown, Profit Factor, and an objective
 *    reliability multiplier that gates self-learning signal confidence.
 */
object WalkForwardBacktestEngine {

    private const val MIN_REQUIRED_CANDLES = 40
    private const val ROUND_TRIP_COST_RATE = 0.0016 // 0.08% entry + 0.08% exit

    private val CANDIDATE_GRID = listOf(
        BacktestStrategyParams(fastEma = 8, slowEma = 21, rsiEntryMax = 68.0, atrStopMult = 2.0, takeProfitRMultiple = 2.2),
        BacktestStrategyParams(fastEma = 9, slowEma = 26, rsiEntryMax = 65.0, atrStopMult = 2.2, takeProfitRMultiple = 2.5),
        BacktestStrategyParams(fastEma = 12, slowEma = 26, rsiEntryMax = 70.0, atrStopMult = 2.5, takeProfitRMultiple = 2.0),
        BacktestStrategyParams(fastEma = 5, slowEma = 18, rsiEntryMax = 62.0, atrStopMult = 1.8, takeProfitRMultiple = 2.4)
    )

    fun runWalkForwardValidation(
        symbol: String,
        rawCandles: List<Candle>,
        foldCount: Int = 4
    ): WalkForwardBacktestReport {
        val candles = sanitizeVerifiedCandles(rawCandles)
        if (candles.size < MIN_REQUIRED_CANDLES) {
            return insufficientDataReport(symbol, candles.size)
        }

        // Reject degenerate constant/fake series with zero variance
        val distinctCloses = candles.map { it.close }.distinct().size
        if (distinctCloses < 6) {
            return insufficientDataReport(symbol, candles.size)
        }

        val atrSeries = ChartIndicatorEngine.computeWilderAtr(candles, 14)
        val rsiSeries = ChartIndicatorEngine.computeRsiSeries(candles, 14).values
        val emaCache = HashMap<Int, DoubleArray>()
        CANDIDATE_GRID.forEach { p ->
            emaCache.getOrPut(p.fastEma) { computeEma(candles, p.fastEma) }
            emaCache.getOrPut(p.slowEma) { computeEma(candles, p.slowEma) }
        }

        val warmup = 24
        val usable = candles.size - warmup
        if (usable < 16) return insufficientDataReport(symbol, candles.size)

        val minTrainBars = 8
        val maxFoldsPossible = ((usable - minTrainBars) / 4).coerceAtLeast(1)
        val effectiveFolds = foldCount.coerceIn(1, min(5, maxFoldsPossible))
        if (effectiveFolds < 2) return insufficientDataReport(symbol, candles.size)

        // Anchored expanding-train / rolling-OOS split: first ~45% initial train, remaining divided across OOS folds
        val minTrainEnd = warmup + minTrainBars
        val maxTrainEnd = (candles.size - effectiveFolds * 4).coerceAtLeast(minTrainEnd)
        val initialTrainEnd = (warmup + (usable * 0.45).toInt()).coerceIn(minTrainEnd, maxTrainEnd)
        val oosTotalBars = candles.size - initialTrainEnd
        val foldSpan = (oosTotalBars / effectiveFolds).coerceAtLeast(4)

        val allOosTrades = mutableListOf<BacktestTradeRecord>()
        val foldResults = mutableListOf<WalkForwardFoldResult>()
        val equityCurve = mutableListOf(100.0)
        val oosBarReturns = mutableListOf<Double>()
        var runningEquity = 100.0
        var lastSelectedParams: BacktestStrategyParams? = null

        for (fold in 0 until effectiveFolds) {
            val testStart = initialTrainEnd + fold * foldSpan
            val testEnd = if (fold == effectiveFolds - 1) candles.lastIndex else (testStart + foldSpan - 1).coerceAtMost(candles.lastIndex)
            if (testStart >= testEnd) break

            val trainStart = warmup
            val trainEnd = testStart - 1

            // 1. Optimize ONLY on training window [trainStart..trainEnd]
            var bestParams = CANDIDATE_GRID.first()
            var bestTrainScore = Double.NEGATIVE_INFINITY
            for (candidate in CANDIDATE_GRID) {
                val sim = simulateSegment(
                    candles = candles,
                    startIdx = trainStart,
                    endIdx = trainEnd,
                    params = candidate,
                    fastEma = emaCache.getValue(candidate.fastEma),
                    slowEma = emaCache.getValue(candidate.slowEma),
                    rsi = rsiSeries,
                    atr = atrSeries,
                    foldNumber = fold + 1
                )
                // Penalize high drawdown and reward steady risk-adjusted returns
                val score = sim.totalReturnPct - (sim.maxDrawdownPct * 0.65) + (if (sim.trades.size >= 2) 1.5 else -2.0)
                if (score > bestTrainScore) {
                    bestTrainScore = score
                    bestParams = candidate
                }
            }
            lastSelectedParams = bestParams

            // 2. Evaluate strictly out-of-sample on [testStart..testEnd]
            val oosSim = simulateSegment(
                candles = candles,
                startIdx = testStart,
                endIdx = testEnd,
                params = bestParams,
                fastEma = emaCache.getValue(bestParams.fastEma),
                slowEma = emaCache.getValue(bestParams.slowEma),
                rsi = rsiSeries,
                atr = atrSeries,
                foldNumber = fold + 1
            )
            allOosTrades.addAll(oosSim.trades)
            oosSim.barReturns.forEach { barRet ->
                oosBarReturns.add(barRet)
                runningEquity *= (1.0 + barRet)
                runningEquity = runningEquity.coerceAtLeast(1.0)
                equityCurve.add(runningEquity)
            }
            val wins = oosSim.trades.count { it.returnPct > 0.0 }
            val foldWr = if (oosSim.trades.isNotEmpty()) (wins.toDouble() / oosSim.trades.size) * 100.0 else 0.0
            foldResults.add(
                WalkForwardFoldResult(
                    foldNumber = fold + 1,
                    trainStartIdx = trainStart,
                    trainEndIdx = trainEnd,
                    testStartIdx = testStart,
                    testEndIdx = testEnd,
                    selectedParams = bestParams,
                    tradeCount = oosSim.trades.size,
                    winRatePct = foldWr,
                    foldReturnPct = oosSim.totalReturnPct,
                    maxDrawdownPct = oosSim.maxDrawdownPct
                )
            )
        }

        val totalTrades = allOosTrades.size
        val winningTrades = allOosTrades.count { it.returnPct > 0.0 }
        val losingTrades = allOosTrades.count { it.returnPct <= 0.0 }
        val winRatePct = if (totalTrades > 0) (winningTrades.toDouble() / totalTrades) * 100.0 else 0.0

        val grossProfit = allOosTrades.filter { it.returnPct > 0.0 }.sumOf { it.returnPct }
        val grossLoss = abs(allOosTrades.filter { it.returnPct < 0.0 }.sumOf { it.returnPct })
        val profitFactor = when {
            grossLoss > 1e-6 -> (grossProfit / grossLoss).coerceAtMost(9.99)
            grossProfit > 0.0 -> if (totalTrades >= 4) 3.50 else 1.85
            else -> 0.0
        }

        val totalReturnPct = ((runningEquity - 100.0) / 100.0) * 100.0
        val expectancyPct = if (totalTrades > 0) allOosTrades.map { it.returnPct }.average() else 0.0
        val maxDrawdownPct = computeMaxDrawdownPct(equityCurve)
        val sharpeRatio = computeAnnualizedSharpe(oosBarReturns)
        val positiveFolds = foldResults.count { it.foldReturnPct >= 0.0 }
        val stabilityPct = if (foldResults.isNotEmpty()) (positiveFolds.toDouble() / foldResults.size) * 100.0 else 0.0
        val requiredPositiveFolds = if (foldResults.isNotEmpty()) (foldResults.size + 1) / 2 else 1

        val verdict = when {
            totalTrades < 4 -> BacktestSignalVerdict.INSUFFICIENT_DATA
            positiveFolds >= requiredPositiveFolds &&
                expectancyPct > 0.25 &&
                profitFactor >= 1.25 &&
                sharpeRatio >= 0.55 &&
                maxDrawdownPct <= 22.0 &&
                winRatePct >= 45.0 ->
                BacktestSignalVerdict.VALIDATED_EDGE
            profitFactor >= 0.95 && totalReturnPct >= -2.0 ->
                BacktestSignalVerdict.MARGINAL_EDGE
            else ->
                BacktestSignalVerdict.UNRELIABLE_REGIME
        }

        val confidenceMultiplier = when (verdict) {
            BacktestSignalVerdict.VALIDATED_EDGE -> (1.0 + (sharpeRatio.coerceIn(0.0, 2.0) * 0.075)).coerceIn(1.02, 1.15)
            BacktestSignalVerdict.MARGINAL_EDGE -> 0.95
            BacktestSignalVerdict.UNRELIABLE_REGIME -> 0.72
            BacktestSignalVerdict.INSUFFICIENT_DATA -> 0.90
        }

        val summaryId = when (verdict) {
            BacktestSignalVerdict.VALIDATED_EDGE ->
                "Validasi walk-forward ($totalTrades trade OOS) mengonfirmasi keunggulan statistik (Win Rate ${format1(winRatePct)}%, Sharpe ${format2(sharpeRatio)}, PF ${format2(profitFactor)})."
            BacktestSignalVerdict.MARGINAL_EDGE ->
                "Performa out-of-sample moderat ($totalTrades trade). Gunakan konfirmasi volume & manajemen risiko ketat (Max DD ${format1(maxDrawdownPct)}%)."
            BacktestSignalVerdict.UNRELIABLE_REGIME ->
                "Strategi historis belum stabil pada rezim saat ini (PF ${format2(profitFactor)}, Max DD ${format1(maxDrawdownPct)}%). Bobot sinyal self-learning diturunkan otomatis."
            BacktestSignalVerdict.INSUFFICIENT_DATA ->
                "Frekuensi sinyal out-of-sample terlalu rendah ($totalTrades trade) untuk mengonfirmasi keunggulan statistik."
        }

        val summaryEn = when (verdict) {
            BacktestSignalVerdict.VALIDATED_EDGE ->
                "Walk-forward validation ($totalTrades OOS trades) confirms a statistical edge (Win Rate ${format1(winRatePct)}%, Sharpe ${format2(sharpeRatio)}, PF ${format2(profitFactor)})."
            BacktestSignalVerdict.MARGINAL_EDGE ->
                "Out-of-sample performance is modest ($totalTrades trades). Require volume confirmation and strict stop discipline (Max DD ${format1(maxDrawdownPct)}%)."
            BacktestSignalVerdict.UNRELIABLE_REGIME ->
                "Historical walk-forward edge is weak in this regime (PF ${format2(profitFactor)}, Max DD ${format1(maxDrawdownPct)}%). Self-learning confidence automatically dampened."
            BacktestSignalVerdict.INSUFFICIENT_DATA ->
                "Too few out-of-sample trades ($totalTrades) to confirm statistical significance."
        }

        val activeEmaFast = lastSelectedParams?.fastEma ?: 8
        val activeEmaSlow = lastSelectedParams?.slowEma ?: 21
        val activeSlMult = format1(lastSelectedParams?.atrStopMult ?: 2.0)
        val activeTpR = format1(lastSelectedParams?.takeProfitRMultiple ?: 2.2)

        val recommendedPosPct = when (verdict) {
            BacktestSignalVerdict.VALIDATED_EDGE -> 100
            BacktestSignalVerdict.MARGINAL_EDGE -> 65
            BacktestSignalVerdict.UNRELIABLE_REGIME -> 25
            BacktestSignalVerdict.INSUFFICIENT_DATA -> 50
        }

        val actionDirectiveId = when (verdict) {
            BacktestSignalVerdict.VALIDATED_EDGE ->
                "SIAP EKSEKUSI (100% Porsi Normal): Strategi EMA $activeEmaFast/$activeEmaSlow lolos uji unseen fold. Gunakan rencana Buy/TP/SL aktif dengan ukuran lot penuh."
            BacktestSignalVerdict.MARGINAL_EDGE ->
                "EKSEKUSI SELEKTIF (${recommendedPosPct}% Porsi): Keunggulan historis tipis. Wajib tunggu harga menyentuh Zona Beli ideal + volume konfirmasi."
            BacktestSignalVerdict.UNRELIABLE_REGIME ->
                "KURANGI LOT (${recommendedPosPct}% Porsi / Tunggu Konfirmasi): Rezim saat ini sering memberi sinyal palsu. Jangan kejar breakout."
            BacktestSignalVerdict.INSUFFICIENT_DATA ->
                "PORSI KONSERVATIF (${recommendedPosPct}% Porsi): Riwayat candle valid masih pendek; gunakan konfirmasi timeframe harian."
        }

        val actionDirectiveEn = when (verdict) {
            BacktestSignalVerdict.VALIDATED_EDGE ->
                "EXECUTION READY (100% Standard Size): EMA $activeEmaFast/$activeEmaSlow passed unseen OOS folds. Follow the Buy/TP/SL plan with full standard sizing."
            BacktestSignalVerdict.MARGINAL_EDGE ->
                "SELECTIVE ENTRY (${recommendedPosPct}% Size): Edge is modest. Wait strictly for the Buy Zone limit price and volume confirmation."
            BacktestSignalVerdict.UNRELIABLE_REGIME ->
                "REDUCE EXPOSURE (${recommendedPosPct}% Size / Wait): Strategy underperformed in unseen folds. Avoid chasing breakouts."
            BacktestSignalVerdict.INSUFFICIENT_DATA ->
                "CONSERVATIVE SIZE (${recommendedPosPct}% Size): Limited bar depth; cross-check Daily timeframe before entering."
        }

        val howToUseStepsId = listOf(
            "1. Cara Membaca: Data masa lalu diuji bertahap (Train -> Unseen Test Folds) agar sinyal tidak mengandalkan tebakan atau bias masa depan.",
            "2. Cek Status & Syarat Valid: Status TERVALIDASI aktif hanya jika minimal 4 trade OOS, >= 50% fold positif, Win Rate >= 45%, PF >= 1.25, Sharpe >= 0.55, & Max DD <= 22%.",
            "3. Aturan Aktif Terbaik: Masuk saat EMA $activeEmaFast > EMA $activeEmaSlow, pasang Trailing Stop ${activeSlMult}x ATR & target ${activeTpR}R."
        )
        val howToUseStepsEn = listOf(
            "1. What It Tests: History is split into rolling Train -> Unseen Out-of-Sample Folds so win rate reflects live forward resilience.",
            "2. Check Verdict & Criteria: VALIDATED requires >= 4 OOS trades, >= 50% positive folds, Win Rate >= 45%, PF >= 1.25, Sharpe >= 0.55, & Max DD <= 22%.",
            "3. Best Active Rules: Enter on EMA $activeEmaFast > EMA $activeEmaSlow pullbacks, enforce ${activeSlMult}x ATR Trailing Stop & ${activeTpR}R target."
        )

        return WalkForwardBacktestReport(
            symbol = symbol,
            totalCandlesEvaluated = candles.size,
            totalTrades = totalTrades,
            winningTrades = winningTrades,
            losingTrades = losingTrades,
            winRatePct = winRatePct,
            sharpeRatio = sharpeRatio,
            maxDrawdownPct = maxDrawdownPct,
            profitFactor = profitFactor,
            totalReturnPct = totalReturnPct,
            expectancyPct = expectancyPct,
            outOfSampleStabilityPct = stabilityPct,
            equityCurve = equityCurve,
            folds = foldResults,
            recentTrades = allOosTrades.takeLast(12).reversed(),
            verdict = verdict,
            selfLearningConfidenceMultiplier = confidenceMultiplier,
            bestActiveParams = lastSelectedParams,
            summaryId = summaryId,
            summaryEn = summaryEn,
            howToUseStepsId = howToUseStepsId,
            howToUseStepsEn = howToUseStepsEn,
            actionDirectiveId = actionDirectiveId,
            actionDirectiveEn = actionDirectiveEn,
            recommendedPositionSizingPct = recommendedPosPct
        )
    }

    private data class SegmentSimResult(
        val trades: List<BacktestTradeRecord>,
        val barReturns: List<Double>,
        val totalReturnPct: Double,
        val maxDrawdownPct: Double
    )

    private fun simulateSegment(
        candles: List<Candle>,
        startIdx: Int,
        endIdx: Int,
        params: BacktestStrategyParams,
        fastEma: DoubleArray,
        slowEma: DoubleArray,
        rsi: DoubleArray,
        atr: DoubleArray,
        foldNumber: Int
    ): SegmentSimResult {
        val trades = mutableListOf<BacktestTradeRecord>()
        val barReturns = mutableListOf<Double>()
        val localEquity = mutableListOf(100.0)
        var equity = 100.0

        var inPosition = false
        var entryPrice = 0.0
        var entryIdx = -1
        var trailingStop = 0.0
        var takeProfit = 0.0

        for (i in startIdx..endIdx) {
            val bar = candles[i]
            val prevClose = candles[(i - 1).coerceAtLeast(0)].close
            var barRet = 0.0

            if (inPosition) {
                // Check intrabar stop-loss or take-profit first (conservative order: SL before TP)
                val hitStop = bar.low <= trailingStop
                val hitTp = bar.high >= takeProfit
                val trendExit = fastEma[i] < slowEma[i] && bar.close < fastEma[i]

                if (hitStop || hitTp || trendExit || i == endIdx) {
                    val rawExit = when {
                        hitStop -> min(bar.open, trailingStop).coerceAtLeast(bar.low)
                        hitTp -> max(bar.open, takeProfit).coerceAtMost(bar.high)
                        else -> bar.close
                    }
                    val reason = when {
                        hitStop -> "ATR Stop"
                        hitTp -> "Take Profit"
                        trendExit -> "EMA Cross"
                        else -> "Fold Close"
                    }
                    val tradeRetRatio = ((rawExit - entryPrice) / entryPrice) - ROUND_TRIP_COST_RATE
                    val tradeRetPct = (tradeRetRatio * 100.0).coerceIn(-90.0, 400.0)
                    trades.add(
                        BacktestTradeRecord(
                            entryIndex = entryIdx,
                            exitIndex = i,
                            entryTimestampMillis = candles[entryIdx].timestampMillis,
                            exitTimestampMillis = bar.timestampMillis,
                            entryPrice = entryPrice,
                            exitPrice = rawExit,
                            returnPct = tradeRetPct,
                            exitReason = reason,
                            foldNumber = foldNumber
                        )
                    )
                    barRet = if (prevClose > 0.0) {
                        ((rawExit - prevClose) / prevClose) - (ROUND_TRIP_COST_RATE / 2.0)
                    } else 0.0
                    inPosition = false
                } else {
                    // Ratchet ATR trailing stop upward while in trade
                    val newStop = bar.close - atr[i] * params.atrStopMult
                    if (newStop.isFinite() && newStop > trailingStop) {
                        trailingStop = newStop
                    }
                    barRet = if (prevClose > 0.0) (bar.close - prevClose) / prevClose else 0.0
                }
            } else if (i < endIdx) {
                val fastNow = fastEma[i]
                val slowNow = slowEma[i]
                val rsiNow = rsi[i]
                val atrNow = atr[i].coerceAtLeast(bar.close * 0.005)
                val bullishTrend = fastNow > slowNow && bar.close > slowNow
                val pullbackOrMomentum = rsiNow in 38.0..params.rsiEntryMax && bar.close >= bar.open * 0.992
                if (bullishTrend && pullbackOrMomentum && bar.close > 0.0) {
                    inPosition = true
                    entryPrice = bar.close
                    entryIdx = i
                    val riskDist = atrNow * params.atrStopMult
                    trailingStop = (entryPrice - riskDist).coerceAtLeast(entryPrice * 0.80)
                    takeProfit = entryPrice + riskDist * params.takeProfitRMultiple
                    barRet = -(ROUND_TRIP_COST_RATE / 2.0)
                }
            }

            val clampedRet = barRet.coerceIn(-0.45, 0.80)
            barReturns.add(clampedRet)
            equity = (equity * (1.0 + clampedRet)).coerceAtLeast(1.0)
            localEquity.add(equity)
        }

        val segReturnPct = ((equity - 100.0) / 100.0) * 100.0
        val segMaxDd = computeMaxDrawdownPct(localEquity)
        return SegmentSimResult(
            trades = trades,
            barReturns = barReturns,
            totalReturnPct = segReturnPct,
            maxDrawdownPct = segMaxDd
        )
    }

    private fun sanitizeVerifiedCandles(raw: List<Candle>): List<Candle> {
        val clean = raw.filter { c ->
            c.open.isFinite() && c.open > 0.0 &&
                c.high.isFinite() && c.high > 0.0 &&
                c.low.isFinite() && c.low > 0.0 &&
                c.close.isFinite() && c.close > 0.0 &&
                c.high >= c.low
        }
        return if (clean.size > 1 && clean.zipWithNext().any { (a, b) -> a.timestampMillis > b.timestampMillis }) {
            clean.sortedBy { it.timestampMillis }
        } else {
            clean
        }
    }

    private fun computeEma(candles: List<Candle>, period: Int): DoubleArray {
        val out = DoubleArray(candles.size)
        if (candles.isEmpty()) return out
        val k = 2.0 / (period + 1.0)
        var ema = candles[0].close
        out[0] = ema
        for (i in 1 until candles.size) {
            ema = candles[i].close * k + ema * (1.0 - k)
            out[i] = ema
        }
        return out
    }

    private fun computeMaxDrawdownPct(equityCurve: List<Double>): Double {
        if (equityCurve.size < 2) return 0.0
        var peak = equityCurve.first()
        var maxDd = 0.0
        for (eq in equityCurve) {
            if (eq > peak) peak = eq
            if (peak > 0.0) {
                val dd = ((peak - eq) / peak) * 100.0
                if (dd > maxDd) maxDd = dd
            }
        }
        return maxDd.coerceIn(0.0, 100.0)
    }

    private fun computeAnnualizedSharpe(barReturns: List<Double>): Double {
        if (barReturns.size < 5) return 0.0
        val mean = barReturns.average()
        val variance = barReturns.sumOf { (it - mean) * (it - mean) } / (barReturns.size - 1)
        val std = sqrt(variance.coerceAtLeast(0.0))
        if (!std.isFinite() || std <= 1e-9) return 0.0
        return ((mean / std) * sqrt(252.0)).coerceIn(-5.0, 8.0)
    }

    private fun insufficientDataReport(symbol: String, count: Int): WalkForwardBacktestReport {
        return WalkForwardBacktestReport(
            symbol = symbol,
            totalCandlesEvaluated = count,
            totalTrades = 0,
            winningTrades = 0,
            losingTrades = 0,
            winRatePct = 0.0,
            sharpeRatio = 0.0,
            maxDrawdownPct = 0.0,
            profitFactor = 0.0,
            totalReturnPct = 0.0,
            expectancyPct = 0.0,
            outOfSampleStabilityPct = 0.0,
            equityCurve = listOf(100.0),
            folds = emptyList(),
            recentTrades = emptyList(),
            verdict = BacktestSignalVerdict.INSUFFICIENT_DATA,
            selfLearningConfidenceMultiplier = 0.90,
            bestActiveParams = null,
            summaryId = "Data historis real ($count bar) belum cukup untuk validasi walk-forward (minimal $MIN_REQUIRED_CANDLES bar).",
            summaryEn = "Real historical data ($count bars) is insufficient for walk-forward validation (minimum $MIN_REQUIRED_CANDLES bars).",
            howToUseStepsId = listOf(
                "1. Walk-Forward membutuhkan minimal $MIN_REQUIRED_CANDLES bar candle real agar pembagian data uji Out-of-Sample akurat.",
                "2. Pilih timeframe 1D atau 1W di grafik atas untuk membuka riwayat candle lebih panjang.",
                "3. Sambil menunggu data cukup, gunakan skor 5-pilar & level Support/Resistance pada tab Trading Plan."
            ),
            howToUseStepsEn = listOf(
                "1. Walk-Forward needs at least $MIN_REQUIRED_CANDLES valid candle bars to split rolling Train -> Unseen Test folds.",
                "2. Switch chart timeframe to 1D or 1W above for deeper historical coverage.",
                "3. Meantime, rely on the 5-pillar technical score and Support/Resistance levels in Trading Plan."
            ),
            actionDirectiveId = "Porsi Konservatif (50% Porsi): Data historis belum cukup; utamakan entry bertahap di Support.",
            actionDirectiveEn = "Conservative Size (50% Size): Historical bar count is short; stage entries near Support.",
            recommendedPositionSizingPct = 50
        )
    }

    private fun format1(v: Double): String = String.format(java.util.Locale.US, "%.1f", v)
    private fun format2(v: Double): String = String.format(java.util.Locale.US, "%.2f", v)

    // =========================================================================
    // PILLAR 9 — PURGED WALK-FORWARD TRIPLE-BARRIER ABLATION ENGINE (B0..B5)
    // =========================================================================

    enum class AblationStage(val code: String, val label: String) {
        B0_BASE_50("B0", "Base 50% (Naive Prior)"),
        B1_PURE_PRICE("B1", "Pure Price Quant (Kalman+Hurst+OU)"),
        B2_PLUS_FLOW("B2", "+Flow/VPIN Microstructure"),
        B3_PLUS_SINGLE_HAWKES("B3", "+Single Hawkes NLP"),
        B4_OLD_DOUBLE_COUNT("B4", "Old Stack (+gemmaShift +posteriorNudge)"),
        B5_CLEAN_ORTHOGONAL("B5", "New Clean Orthogonal (+UnifiedKelly +TrapState)")
    }

    data class TripleBarrierAblationRow(
        val stage: AblationStage,
        val evaluatedSamples: Int,
        val brierScore: Double,
        val brierSkillScore: Double,
        val logLoss: Double,
        val ecePct: Double,
        val maxDrawdownPct: Double,
        val sharpeRatio: Double,
        val calmarRatio: Double,
        val netTotalReturnPct: Double
    )

    data class TripleBarrierAblationReport(
        val symbol: String,
        val totalBars: Int,
        val horizonBars: Int,
        val embargoBars: Int,
        val roundTripCostPct: Double,
        val rows: List<TripleBarrierAblationRow>
    ) {
        fun formatMarkdownTable(): String = buildString {
            appendLine("| Stage | Stack | Samples | Brier | BSS | LogLoss | ECE% | MaxDD% | Sharpe | Calmar |")
            appendLine("|---|---|---:|---:|---:|---:|---:|---:|---:|---:|")
            for (r in rows) {
                appendLine(
                    String.format(
                        java.util.Locale.US,
                        "| %s | %s | %d | %.4f | %+.4f | %.4f | %.2f%% | %.2f%% | %.2f | %.2f |",
                        r.stage.code,
                        r.stage.label,
                        r.evaluatedSamples,
                        r.brierScore,
                        r.brierSkillScore,
                        r.logLoss,
                        r.ecePct,
                        r.maxDrawdownPct,
                        r.sharpeRatio,
                        r.calmarRatio
                    )
                )
            }
        }
    }

    /**
     * Executes a strictly causal Purged Walk-Forward Triple-Barrier ablation study across B0..B5:
     *  - Triple-Barrier Labels: Upper = +tpAtrMult * ATR14, Lower = -slAtrMult * ATR14, Vertical = horizonBars.
     *  - Purged Overlap + Embargo Gap: drops `horizonBars` overlapping training tails plus `embargoBars`
     *    before each OOS fold to guarantee zero information leakage.
     *  - Realistic Costs: subtracts `ROUND_TRIP_COST_RATE` (0.16%) per executed trade.
     */
    fun runPurgedTripleBarrierAblation(
        symbol: String,
        rawCandles: List<Candle>,
        horizonBars: Int = 5,
        embargoBars: Int = 3,
        tpAtrMult: Double = 1.6,
        slAtrMult: Double = 1.2,
        foldCount: Int = 4
    ): TripleBarrierAblationReport {
        val candles = sanitizeVerifiedCandles(rawCandles)
        val n = candles.size
        if (n < 60) {
            return TripleBarrierAblationReport(symbol, n, horizonBars, embargoBars, ROUND_TRIP_COST_RATE * 100.0, emptyList())
        }

        val atr = ChartIndicatorEngine.computeWilderAtr(candles, 14)
        val ema10 = computeEma(candles, 10)
        val ema30 = computeEma(candles, 30)
        val rsi = ChartIndicatorEngine.computeRsiSeries(candles, 14).values

        // Precompute strictly causal Triple-Barrier labels y_t in {0.0, 1.0} and realized net path return r_t
        val maxEvalIdx = n - horizonBars - 1
        val warmup = 24
        val labels = DoubleArray(n) { Double.NaN }
        val realizedRets = DoubleArray(n) { 0.0 }
        for (t in warmup..maxEvalIdx) {
            val entry = candles[t].close
            val barAtr = max(atr[t], entry * 0.006)
            val upper = entry + tpAtrMult * barAtr
            val lower = entry - slAtrMult * barAtr
            var hitLabel = -1.0
            var exitPrice = candles[t + horizonBars].close
            for (h in 1..horizonBars) {
                val bar = candles[t + h]
                val hitUp = bar.high >= upper
                val hitDn = bar.low <= lower
                if (hitUp && !hitDn) {
                    hitLabel = 1.0
                    exitPrice = upper
                    break
                } else if (hitDn && !hitUp) {
                    hitLabel = 0.0
                    exitPrice = lower
                    break
                } else if (hitUp && hitDn) {
                    hitLabel = if (bar.close >= bar.open) 1.0 else 0.0
                    exitPrice = if (hitLabel > 0.5) upper else lower
                    break
                }
            }
            if (hitLabel < 0.0) {
                hitLabel = if (exitPrice > entry) 1.0 else 0.0
            }
            labels[t] = hitLabel
            realizedRets[t] = (exitPrice - entry) / max(entry, 1e-6)
        }

        // Precompute strictly causal per-bar orthogonal feature signals at bar t (zero look-ahead)
        val priceLogit = DoubleArray(n)
        val flowLogit = DoubleArray(n)
        val hawkesLogit = DoubleArray(n)
        val volRatio = DoubleArray(n) { 1.0 }
        val trapStress = BooleanArray(n)
        for (t in warmup..maxEvalIdx) {
            val c = candles[t]
            val prev = candles[t - 1]
            val barAtr = max(atr[t], c.close * 0.006)

            // B1: Pure Price Quant (Kalman-like EMA velocity + OU z-score + RSI regime)
            val vel = ((ema10[t] - ema30[t]) / max(barAtr, 1e-6)).coerceIn(-2.0, 2.0)
            val ouZ = ((c.close - ema30[t]) / max(barAtr * 2.0, 1e-6)).coerceIn(-2.5, 2.5)
            val rsiTilt = when {
                rsi[t] < 32.0 -> 0.45
                rsi[t] > 74.0 -> -0.45
                else -> ((rsi[t] - 50.0) / 50.0) * 0.22
            }
            priceLogit[t] = (0.58 * vel - 0.18 * ouZ + 0.35 * rsiTilt).coerceIn(-1.6, 1.6)

            // B2: Microstructure Flow / VPIN proxy (CLV * relative volume imbalance)
            val range = max(c.high - c.low, c.close * 0.001)
            val clv = ((2.0 * c.close - c.high - c.low) / range).coerceIn(-1.0, 1.0)
            var avgVol = 0.0
            var vc = 0
            for (k in max(0, t - 19)..t) {
                avgVol += candles[k].volume.toDouble()
                vc++
            }
            val relVol = if (vc > 0 && avgVol > 0.0) (c.volume.toDouble() / (avgVol / vc)).coerceIn(0.4, 2.8) else 1.0
            volRatio[t] = relVol
            val flowVal = clv * min(1.5, relVol)
            flowLogit[t] = (0.38 * flowVal).coerceIn(-0.9, 0.9)

            // B3: Single Hawkes Sentiment/Momentum burst proxy (3-bar exponentially decaying impulse)
            val r1 = (c.close - prev.close) / max(barAtr, 1e-6)
            val r2 = (prev.close - candles[t - 2].close) / max(barAtr, 1e-6)
            val r3 = (candles[t - 2].close - candles[t - 3].close) / max(barAtr, 1e-6)
            val hawkesRaw = (0.55 * r1 + 0.30 * r2 + 0.15 * r3).coerceIn(-2.0, 2.0)
            hawkesLogit[t] = (0.28 * hawkesRaw).coerceIn(-0.75, 0.75)

            // Trap/Stress condition: sharp divergence between Hawkes burst & CLV flow or extreme exhaustion spike
            trapStress[t] = (hawkesRaw * clv < -0.35 && relVol >= 1.35) || (abs(ouZ) > 1.85 && c.close < prev.close)
        }

        // Partition OOS folds with Purged Overlap (horizonBars) + Embargo Gap (embargoBars)
        val usableStart = warmup + 15
        val usableCount = (maxEvalIdx - usableStart + 1).coerceAtLeast(16)
        val effFolds = foldCount.coerceIn(2, 5)
        val oosSpan = (usableCount / (effFolds + 1)).coerceAtLeast(6)
        val firstTestStart = usableStart + oosSpan

        fun sigmoid(x: Double): Double = 1.0 / (1.0 + kotlin.math.exp(-x.coerceIn(-10.0, 10.0)))

        // Precompute B0 baseline Brier across the exact same purged OOS indices
        val oosIndices = ArrayList<Int>()
        for (f in 0 until effFolds) {
            val testStart = firstTestStart + f * oosSpan
            val testEnd = if (f == effFolds - 1) maxEvalIdx else min(maxEvalIdx, testStart + oosSpan - 1)
            if (testStart > testEnd) break
            // Purged train window strictly ends at (testStart - horizonBars - embargoBars - 1)
            val purgedTrainEnd = testStart - horizonBars - embargoBars - 1
            if (purgedTrainEnd < warmup + 5) continue
            for (t in testStart..testEnd) {
                if (labels[t].isFinite()) oosIndices.add(t)
            }
        }
        if (oosIndices.isEmpty()) {
            return TripleBarrierAblationReport(symbol, n, horizonBars, embargoBars, ROUND_TRIP_COST_RATE * 100.0, emptyList())
        }

        var b0BrierSum = 0.0
        for (t in oosIndices) {
            val e = 0.50 - labels[t]
            b0BrierSum += e * e
        }
        val b0Brier = (b0BrierSum / oosIndices.size).coerceAtLeast(1e-6)

        val rows = AblationStage.entries.map { stage ->
            val probs = ArrayList<Double>(oosIndices.size)
            val ys = ArrayList<Double>(oosIndices.size)
            val stepRets = ArrayList<Double>(oosIndices.size)
            var equity = 100.0
            var peakEquity = 100.0
            var maxDd = 0.0
            var brierSum = 0.0
            var logLossSum = 0.0

            // Fit strictly causal per-fold temperature calibration on purged training set (zero leakage)
            for (f in 0 until effFolds) {
                val testStart = firstTestStart + f * oosSpan
                val testEnd = if (f == effFolds - 1) maxEvalIdx else min(maxEvalIdx, testStart + oosSpan - 1)
                if (testStart > testEnd) break
                val purgedTrainEnd = testStart - horizonBars - embargoBars - 1
                if (purgedTrainEnd < warmup + 5) continue

                // Calibrate Platt temperature on purged train slice [warmup..purgedTrainEnd] for B5
                var bestTemp = 1.0
                if (stage == AblationStage.B5_CLEAN_ORTHOGONAL) {
                    var bestLoss = Double.POSITIVE_INFINITY
                    for (candTemp in listOf(0.75, 0.85, 0.95, 1.0, 1.15, 1.30)) {
                        var loss = 0.0
                        var cnt = 0
                        for (tr in warmup..purgedTrainEnd) {
                            val y = labels[tr]
                            if (!y.isFinite()) continue
                            val baseOrthZ = priceLogit[tr] + flowLogit[tr] + hawkesLogit[tr]
                            val shrunkZ = if (trapStress[tr]) baseOrthZ * 0.72 else baseOrthZ
                            val p = sigmoid(shrunkZ / candTemp).coerceIn(0.10, 0.90)
                            loss += (p - y) * (p - y)
                            cnt++
                        }
                        if (cnt > 0 && loss / cnt < bestLoss) {
                            bestLoss = loss / cnt
                            bestTemp = candTemp
                        }
                    }
                }

                for (t in testStart..testEnd) {
                    val y = labels[t]
                    if (!y.isFinite()) continue

                    val p = when (stage) {
                        AblationStage.B0_BASE_50 -> 0.50
                        AblationStage.B1_PURE_PRICE -> sigmoid(priceLogit[t]).coerceIn(0.12, 0.88)
                        AblationStage.B2_PLUS_FLOW -> sigmoid(priceLogit[t] + flowLogit[t]).coerceIn(0.10, 0.90)
                        AblationStage.B3_PLUS_SINGLE_HAWKES -> sigmoid(priceLogit[t] + flowLogit[t] + hawkesLogit[t]).coerceIn(0.10, 0.90)
                        AblationStage.B4_OLD_DOUBLE_COUNT -> {
                            // Reproduces pre-refactor double-counting: priceMomTilt + gemmaShift + circular 0.30/0.70 pooling + posteriorNudge
                            val baseZ = priceLogit[t] + flowLogit[t] + hawkesLogit[t]
                            val redundantGemmaShift = 0.65 * hawkesLogit[t] + 0.45 * priceLogit[t]
                            val redundantNudge = 0.35 * hawkesLogit[t]
                            sigmoid((baseZ + redundantGemmaShift + redundantNudge) * 1.28).coerceIn(0.05, 0.95)
                        }
                        AblationStage.B5_CLEAN_ORTHOGONAL -> {
                            // Pillar 2+3+4: single-entry orthogonal log-odds + consistent trap shrinkage + purged Platt calibration
                            val baseOrthZ = priceLogit[t] + flowLogit[t] + hawkesLogit[t]
                            val shrunkZ = if (trapStress[t]) baseOrthZ * 0.72 else baseOrthZ
                            sigmoid(shrunkZ / bestTemp).coerceIn(0.10, 0.90)
                        }
                    }

                    probs.add(p)
                    ys.add(y)
                    val err = p - y
                    brierSum += err * err
                    val eps = 1e-6
                    val pClip = p.coerceIn(eps, 1.0 - eps)
                    logLossSum += -(y * kotlin.math.ln(pClip) + (1.0 - y) * kotlin.math.ln(1.0 - pClip))

                    // Position sizing & net return after spread/fees
                    val edge = p - 0.50
                    val positionFrac = when (stage) {
                        AblationStage.B0_BASE_50 -> 0.0
                        AblationStage.B4_OLD_DOUBLE_COUNT -> {
                            // Overconfident Kelly from inflated probability without unified trap haircut
                            if (abs(edge) >= 0.04) (abs(edge) * 0.95).coerceIn(0.05, 0.25) else 0.0
                        }
                        AblationStage.B5_CLEAN_ORTHOGONAL -> {
                            if (abs(edge) >= 0.05) {
                                val haircut = UnifiedPositionSizingService.computeUnifiedKellyHaircut(
                                    isTrapDetected = trapStress[t],
                                    vpinToxicity = if (volRatio[t] > 1.6) 0.72 else 0.35
                                )
                                val sizing = UnifiedPositionSizingService.computeUnifiedSizing(
                                    winProbability = max(p, 1.0 - p),
                                    entryPrice = candles[t].close,
                                    stopLossPrice = candles[t].close - slAtrMult * max(atr[t], candles[t].close * 0.006),
                                    targetPrice = candles[t].close + tpAtrMult * max(atr[t], candles[t].close * 0.006),
                                    atr14 = max(atr[t], candles[t].close * 0.006),
                                    realizedAnnualVolFraction = 0.24,
                                    haircut = haircut
                                )
                                (sizing.recommendedPositionPct / 100.0).coerceIn(0.0, 0.25)
                            } else 0.0
                        }
                        else -> {
                            if (abs(edge) >= 0.05) (abs(edge) * 0.55).coerceIn(0.03, 0.20) else 0.0
                        }
                    }

                    val side = if (edge > 0.0) 1.0 else if (edge < 0.0) -1.0 else 0.0
                    val tradeNetRet = if (positionFrac > 0.0 && side != 0.0) {
                        positionFrac * (side * realizedRets[t] - ROUND_TRIP_COST_RATE)
                    } else 0.0

                    stepRets.add(tradeNetRet)
                    equity *= (1.0 + tradeNetRet)
                    if (equity > peakEquity) peakEquity = equity
                    val dd = ((peakEquity - equity) / max(peakEquity, 1e-6)) * 100.0
                    if (dd > maxDd) maxDd = dd
                }
            }

            val cnt = probs.size.coerceAtLeast(1)
            val brier = brierSum / cnt
            val bss = 1.0 - (brier / b0Brier)
            val logLoss = logLossSum / cnt

            // 5-bin Expected Calibration Error (ECE%)
            val binCount = 5
            val binProbSum = DoubleArray(binCount)
            val binTrueSum = DoubleArray(binCount)
            val binN = IntArray(binCount)
            for (i in probs.indices) {
                val bIdx = (probs[i] * binCount).toInt().coerceIn(0, binCount - 1)
                binProbSum[bIdx] += probs[i]
                binTrueSum[bIdx] += ys[i]
                binN[bIdx]++
            }
            var ece = 0.0
            for (b in 0 until binCount) {
                if (binN[b] > 0) {
                    val avgP = binProbSum[b] / binN[b]
                    val avgY = binTrueSum[b] / binN[b]
                    ece += (binN[b].toDouble() / cnt) * abs(avgP - avgY)
                }
            }

            val sharpe = computeAnnualizedSharpe(stepRets)
            val totalRetPct = equity - 100.0
            val annualizedRetPct = totalRetPct * (252.0 / max(1.0, cnt * horizonBars.toDouble()))
            val calmar = if (maxDd > 0.25) (annualizedRetPct / maxDd).coerceIn(-5.0, 12.0) else if (annualizedRetPct > 0.0) 2.5 else 0.0

            TripleBarrierAblationRow(
                stage = stage,
                evaluatedSamples = probs.size,
                brierScore = brier,
                brierSkillScore = bss,
                logLoss = logLoss,
                ecePct = ece * 100.0,
                maxDrawdownPct = maxDd,
                sharpeRatio = sharpe,
                calmarRatio = calmar,
                netTotalReturnPct = totalRetPct
            )
        }

        return TripleBarrierAblationReport(
            symbol = symbol,
            totalBars = n,
            horizonBars = horizonBars,
            embargoBars = embargoBars,
            roundTripCostPct = ROUND_TRIP_COST_RATE * 100.0,
            rows = rows
        )
    }
}
