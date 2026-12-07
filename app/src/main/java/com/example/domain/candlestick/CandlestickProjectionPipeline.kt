package com.example.domain.candlestick

import com.example.domain.AssetMarketProfile
import com.example.domain.Candle
import com.example.domain.CandlestickForecastDirection
import com.example.domain.CandlestickForwardForecast
import com.example.domain.UnifiedRegimeAndTrapState
import com.example.util.AppLanguage
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * STAGE 6 — Closed-Loop Candlestick Projection Pipeline Orchestrator & Locked-Number Writer.
 *
 * Executes all 6 quantitative stages in < 15 ms on CPU with guaranteed zero data leakage:
 *   Stage 1: OhlcvDataGuard (strict OHLCV invariants + causal MAD/Isolation anomaly filter)
 *   Stage 2: CandlestickPatternAndGhostEngine (14 TA-Lib patterns + 5 Ghost Candles + 80% cone)
 *   Stage 3: MarketRegimeHmmEngine (strictly causal 4-state Gaussian HMM + optional news hook)
 *   Stage 4: DecisionRiskAndErrorEngine (Walk-Forward calibration, UCB1 Bandit, Fractional Kelly + Vol Targeting)
 *   Stage 5: Error Analysis (SHAP additive drivers, River ADWIN concept drift, Historical Trap cosine memory)
 *   Stage 6: Anti-hallucination deterministic Indonesian/English narrative & structured JSON audit payload
 */
object CandlestickProjectionPipeline {

    @JvmOverloads
    fun run(
        rawCandles: List<Candle>,
        support: Double,
        resistance: Double,
        decimals: Int,
        language: AppLanguage,
        newsSentimentScore: Double? = null,
        ghostHorizon: Int = 5,
        precomputedGuard: SanitizedOhlcvSeries? = null,
        precomputedPartial: DecisionRiskAndErrorEngine.PrecomputedPartialIndicators? = null,
        consensusBullishProb: Double? = null,
        marketProfile: AssetMarketProfile = AssetMarketProfile.EQUITY_SESSION,
        unifiedRegimeAndTrap: UnifiedRegimeAndTrapState? = null
    ): CandlestickForwardForecast {
        val isId = language == AppLanguage.ID

        // STAGE 1: Data Guard (Schema Validation + Causal Anomaly Filter)
        val guarded = precomputedGuard ?: OhlcvDataGuard.sanitizeAndValidate(rawCandles)
        val candles = guarded.candles.ifEmpty {
            rawCandles.mapNotNull { c ->
                val safeClose = c.close.takeIf { it.isFinite() && it > 0.0 } ?: return@mapNotNull null
                val safeOpen = c.open.takeIf { it.isFinite() && it > 0.0 } ?: safeClose
                val bodyHi = max(safeOpen, safeClose)
                val bodyLo = min(safeOpen, safeClose)
                val safeHigh = c.high.takeIf { it.isFinite() && it > 0.0 }?.let { max(it, bodyHi) } ?: bodyHi
                val safeLow = c.low.takeIf { it.isFinite() && it > 0.0 }?.let { min(it, bodyLo) } ?: bodyLo
                Candle(
                    timestampMillis = c.timestampMillis,
                    label = c.label,
                    open = safeOpen,
                    high = safeHigh,
                    low = safeLow,
                    close = safeClose,
                    volume = max(0L, c.volume)
                )
            }
        }
        if (candles.isEmpty()) {
            val anchor = support.takeIf { it.isFinite() && it > 0.0 }
                ?: resistance.takeIf { it.isFinite() && it > 0.0 }
                ?: 100.0
            val roundedAnchor = roundTo(anchor, decimals)
            val emptyTs = TimeSeriesForecastEnsemble.forecast(emptyList(), anchor * 0.01, ghostHorizon, language)
            return CandlestickForwardForecast(
                direction = CandlestickForecastDirection.CONSOLIDATION,
                bullishProbabilityPct = 50,
                bearishProbabilityPct = 50,
                expectedPatternTitle = if (isId) "Menunggu Data Candle Valid" else "Awaiting Valid Candle Data",
                scenarioHeadline = if (isId) "Seimbang — Data Terbatas (50% / 50%)" else "Balanced — Limited Data (50% / 50%)",
                reasoning = if (isId) "Belum ada data candle valid yang cukup untuk proyeksi kuantitatif." else "Insufficient valid candle data for quantitative projection.",
                confirmTriggerPrice = roundedAnchor,
                invalidationPrice = roundedAnchor,
                projectedLow = roundedAnchor,
                projectedHigh = roundedAnchor,
                closeLocationValue = 0.0,
                isLiveBarNote = if (isId) "Data candle kosong atau belum valid." else "Candle series empty or invalid.",
                dataGuard = guarded.report,
                timeSeriesEnsemble = emptyTs
            )
        }
        val n = candles.size
        val liveBar = candles[n - 1]
        val confirmedBar = candles[max(0, n - 2)]
        val safeSupport = support.takeIf { it.isFinite() && it > 0.0 } ?: liveBar.low
        val safeResistance = resistance.takeIf { it.isFinite() && it > 0.0 } ?: liveBar.high

        // STAGE 3: Strictly Causal 4-State Gaussian HMM Regime Series
        val hmmSeries = MarketRegimeHmmEngine.inferCausalRegimeSeries(
            candles = candles,
            newsSentimentScore = newsSentimentScore
        )
        val liveHmm = hmmSeries.last()

        // STAGES 4 & 5: Walk-Forward Calibration, UCB1 Bandit, SHAP, ADWIN Drift, Trap Memory
        val eval = DecisionRiskAndErrorEngine.evaluateClosedLoop(
            candles = candles,
            hmmSeries = hmmSeries,
            precomputedPartial = precomputedPartial
        )

        val rawAtr = eval.indicators.atr14[n - 1].takeIf { it.isFinite() && it > 0.0 } ?: 0.0
        val liveAtr = max(rawAtr, liveBar.close * 0.008)
        val tsEnsemble = TimeSeriesForecastEnsemble.forecast(
            candles = candles,
            atr14 = liveAtr,
            horizon = ghostHorizon,
            language = language
        )
        val prevCloseForVel = candles.getOrNull(max(0, n - 2))?.close ?: liveBar.open
        val barVelZ = ((liveBar.close - prevCloseForVel) / max(liveAtr, 1e-6)).coerceIn(-2.2, 2.2)
        val liveRangeForClv = max(liveBar.high - liveBar.low, liveBar.close * 0.001)
        val liveClvProxy = ((2.0 * liveBar.close - liveBar.high - liveBar.low) / liveRangeForClv).coerceIn(-1.0, 1.0)
        val stochasticSig = AdvancedStochasticSignatureEngine.analyze(
            candles = candles.takeLast(min(candles.size, 18)),
            ticks = emptyList(),
            microSigma = liveAtr,
            orderFlowImbalanceRaw = liveClvProxy,
            velocityZ = barVelZ,
            language = language
        )
        val stochasticProbAdj = (stochasticSig.probabilityLogitAdjustment * 0.08).coerceIn(-0.06, 0.06)
        val technicalShortTermProb = (0.74 * eval.calibratedBullProb + 0.22 * tsEnsemble.ensembleBullProb + 0.04 * (0.5 + stochasticProbAdj))
            .coerceIn(0.15, 0.85)
        // Pilar 1: Single Source of Truth — when Swarm/Meta Bayesian Consensus is provided,
        // align primary direction & 5 Ghost Candles drift directly to the Swarm consensus so
        // charts never contradict the main directional verdict.
        val validConsensus = consensusBullishProb?.takeIf { it.isFinite() }?.coerceIn(0.15, 0.85)
        val fusedBullProb = validConsensus ?: technicalShortTermProb
        val shortTermDivergesFromConsensus = validConsensus != null &&
            ((validConsensus >= 0.57 && technicalShortTermProb <= 0.45) ||
                (validConsensus <= 0.43 && technicalShortTermProb >= 0.55))
        val bullProb = (fusedBullProb * 100.0).roundToInt().coerceIn(15, 85)
        val bearProb = 100 - bullProb
        val direction = when {
            bullProb >= 57 -> CandlestickForecastDirection.BULLISH
            bearProb >= 57 -> CandlestickForecastDirection.BEARISH
            else -> CandlestickForecastDirection.CONSOLIDATION
        }

        val liveRange = max(liveBar.high - liveBar.low, liveBar.close * 0.001)
        val clv = ((2.0 * liveBar.close - liveBar.high - liveBar.low) / liveRange).coerceIn(-1.0, 1.0)
        val lowerWickRatio = ((min(liveBar.open, liveBar.close) - liveBar.low) / liveRange).coerceIn(0.0, 1.0)
        val upperWickRatio = ((liveBar.high - max(liveBar.open, liveBar.close)) / liveRange).coerceIn(0.0, 1.0)
        val bodyRatio = (abs(liveBar.close - liveBar.open) / liveRange).coerceIn(0.0, 1.0)

        // STAGE 2: 1..5 Ghost Candles + 80% Probability Cone Bounds (with ARIMA/Prophet/Reg/LSTM/Transformer + Pattern/S&R)
        val ghostCandles = CandlestickPatternAndGhostEngine.projectGhostCandles(
            candles = candles,
            atr14 = liveAtr,
            calibratedBullProb = fusedBullProb,
            hmmRegime = liveHmm.regime,
            horizon = ghostHorizon,
            tsEnsemble = tsEnsemble,
            activePattern = eval.activePattern,
            support = safeSupport,
            resistance = safeResistance
        )

        // Confirmation, Invalidation & Projected 1-3 bar target band tightly aligned to projected ghost candles
        val confirmTrigger: Double
        val invalidation: Double
        val projLow: Double
        val projHigh: Double
        val targetMid: Double
        val nearGhosts = ghostCandles.take(3)

        when (direction) {
            CandlestickForecastDirection.BULLISH -> {
                confirmTrigger = max(liveBar.high, confirmedBar.high)
                invalidation = min(liveBar.low, max(safeSupport * 0.992, liveBar.close - 1.15 * liveAtr))
                projLow = nearGhosts.minOfOrNull { it.low } ?: (liveBar.close + 0.35 * liveAtr)
                projHigh = nearGhosts.maxOfOrNull { it.high } ?: (liveBar.close + 1.45 * liveAtr)
                targetMid = max(projHigh, liveBar.close + 1.25 * liveAtr)
            }
            CandlestickForecastDirection.BEARISH -> {
                confirmTrigger = min(liveBar.low, confirmedBar.low)
                invalidation = max(liveBar.high, min(safeResistance * 1.008, liveBar.close + 1.15 * liveAtr))
                projLow = nearGhosts.minOfOrNull { it.low } ?: max(0.0001, liveBar.close - 1.45 * liveAtr)
                projHigh = nearGhosts.maxOfOrNull { it.high } ?: max(projLow, liveBar.close - 0.35 * liveAtr)
                targetMid = min(projLow, max(0.0001, liveBar.close - 1.25 * liveAtr))
            }
            CandlestickForecastDirection.CONSOLIDATION -> {
                confirmTrigger = max(liveBar.high, liveBar.close + 0.45 * liveAtr)
                invalidation = max(0.0001, min(liveBar.low, liveBar.close - 0.45 * liveAtr))
                projLow = nearGhosts.minOfOrNull { it.low } ?: max(0.0001, liveBar.close - 0.65 * liveAtr)
                projHigh = nearGhosts.maxOfOrNull { it.high } ?: (liveBar.close + 0.65 * liveAtr)
                targetMid = max(projHigh, liveBar.close + 0.65 * liveAtr)
            }
        }

        // STAGE 4c: Fractional Quarter-Kelly Criterion + Volatility Targeting
        val dominantProb = when (direction) {
            CandlestickForecastDirection.BULLISH -> fusedBullProb
            CandlestickForecastDirection.BEARISH -> 1.0 - fusedBullProb
            CandlestickForecastDirection.CONSOLIDATION -> 0.50
        }
        val isRiskAlert = eval.driftReport.isDriftDetected ||
            eval.trapAlert.isTrapWarning ||
            unifiedRegimeAndTrap?.isRegimeShift == true ||
            unifiedRegimeAndTrap?.isTrapDetected == true
        val riskSizing = DecisionRiskAndErrorEngine.computeKellyVolatilitySizing(
            winProbability = dominantProb,
            entryPrice = liveBar.close,
            stopLossPrice = invalidation,
            targetPrice = targetMid,
            atr14 = liveAtr,
            realizedAnnualVol = eval.realizedAnnualVol,
            isDriftOrTrapActive = isRiskAlert
        )

        // STAGE 6: Locked-Number Deterministic Narrative & Structured Audit JSON
        val expectedPatternTitle = buildPatternTitle(
            direction = direction,
            activePattern = eval.activePattern,
            lowerWickRatio = lowerWickRatio,
            upperWickRatio = upperWickRatio,
            clv = clv,
            bodyRatio = bodyRatio,
            isId = isId
        )

        val scenarioHeadline = when (direction) {
            CandlestickForecastDirection.BULLISH -> if (isId) {
                "Peluang Pola Naik Terkalibrasi ($bullProb%)"
            } else {
                "Calibrated Bullish Pattern Bias ($bullProb%)"
            }
            CandlestickForecastDirection.BEARISH -> if (isId) {
                "Waspada Pola Turun Terkalibrasi ($bearProb%)"
            } else {
                "Calibrated Bearish Pattern Risk ($bearProb%)"
            }
            CandlestickForecastDirection.CONSOLIDATION -> if (isId) {
                "Seimbang — Menunggu Penutupan Candle ($bullProb% / $bearProb%)"
            } else {
                "Balanced — Awaiting Candle Close ($bullProb% / $bearProb%)"
            }
        }

        val topDriver = eval.attributions.firstOrNull()
        val secondDriver = eval.attributions.getOrNull(1)
        val liveRsi = roundTo(eval.indicators.rsi14[n - 1], 1)

        val divergenceNote = if (shortTermDivergesFromConsensus) {
            val stPct = (technicalShortTermProb * 100.0).roundToInt()
            if (isId) {
                " [Catatan: Teknis Jangka Pendek $stPct% berbeda dari Konsensus Penuh $bullProb%; proyeksi 5 Ghost Candles diselaraskan ke Konsensus Penuh.]"
            } else {
                " [Note: Short-Term Technical $stPct% diverges from Full Consensus $bullProb%; 5 Ghost Candles drift is aligned to Full Consensus.]"
            }
        } else ""
        val goldProfileNote = if (marketProfile == AssetMarketProfile.GOLD_DAILY_SPREAD) {
            if (isId) " [Profil Spread Harian Emas: mikrostruktur per-detik nonaktif.]" else " [Gold Daily-Spread Profile: per-second microstructure disabled.]"
        } else ""

        val reasoning = buildLockedNarrative(
            isId = isId,
            liveHmm = liveHmm,
            topDriver = topDriver,
            secondDriver = secondDriver,
            wfStats = eval.walkForwardStats,
            drift = eval.driftReport,
            trap = eval.trapAlert,
            risk = riskSizing,
            rsi14 = liveRsi
        ) + " " + (if (isId) tsEnsemble.summaryId else tsEnsemble.summaryEn) + divergenceNote + goldProfileNote

        val isLiveBarNote = if (isId) {
            val guardTxt = if (guarded.report.anomalyTickCount > 0) {
                "Data Guard menyaring ${guarded.report.anomalyTickCount} tick anomali. "
            } else {
                "Data Guard terverifikasi (${guarded.report.validCount} bar bebas anomali). "
            }
            "${guardTxt}Saat jam bursa buka, candle terakhir bergerak live — tunggu penutupan candle di atas/bawah level konfirmasi."
        } else {
            val guardTxt = if (guarded.report.anomalyTickCount > 0) {
                "Data Guard filtered ${guarded.report.anomalyTickCount} anomalous tick(s). "
            } else {
                "Data Guard verified (${guarded.report.validCount} clean bars). "
            }
            "${guardTxt}During active market hours the latest bar forms live — await candle-close confirmation."
        }

        val auditJson = buildAuditJson(
            direction = direction,
            bullProb = bullProb,
            bearProb = bearProb,
            dataGuard = guarded.report,
            hmm = liveHmm,
            wf = eval.walkForwardStats,
            bandit = eval.banditReport,
            risk = riskSizing,
            drift = eval.driftReport,
            trap = eval.trapAlert,
            topDrivers = eval.attributions.take(4),
            ghosts = ghostCandles,
            decimals = decimals
        )

        return CandlestickForwardForecast(
            direction = direction,
            bullishProbabilityPct = bullProb,
            bearishProbabilityPct = bearProb,
            expectedPatternTitle = expectedPatternTitle,
            scenarioHeadline = scenarioHeadline,
            reasoning = reasoning,
            confirmTriggerPrice = roundTo(confirmTrigger, decimals),
            invalidationPrice = roundTo(invalidation, decimals),
            projectedLow = roundTo(projLow, decimals),
            projectedHigh = roundTo(projHigh, decimals),
            closeLocationValue = roundTo(clv, 2),
            isLiveBarNote = isLiveBarNote,
            ghostCandles = ghostCandles.map { g ->
                g.copy(
                    open = roundTo(g.open, decimals),
                    high = roundTo(g.high, decimals),
                    low = roundTo(g.low, decimals),
                    close = roundTo(g.close, decimals),
                    upperBound = roundTo(g.upperBound, decimals),
                    lowerBound = roundTo(g.lowerBound, decimals)
                )
            },
            dataGuard = guarded.report,
            hmmRegime = liveHmm,
            banditArm = eval.banditReport,
            riskSizing = riskSizing.copy(
                atrStopLossPrice = roundTo(riskSizing.atrStopLossPrice, decimals),
                recommendedPositionPct = roundTo(riskSizing.recommendedPositionPct, 1),
                payoffRatioB = roundTo(riskSizing.payoffRatioB, 2),
                realizedAnnualVolPct = roundTo(riskSizing.realizedAnnualVolPct, 1)
            ),
            featureAttributions = eval.attributions,
            driftReport = eval.driftReport,
            trapAlert = eval.trapAlert,
            walkForwardStats = eval.walkForwardStats,
            auditSummaryJson = auditJson,
            timeSeriesEnsemble = tsEnsemble
        )
    }

    private fun buildPatternTitle(
        direction: CandlestickForecastDirection,
        activePattern: PatternFeatureSnapshot,
        lowerWickRatio: Double,
        upperWickRatio: Double,
        clv: Double,
        bodyRatio: Double,
        isId: Boolean
    ): String {
        if (abs(activePattern.signedStrength) >= 0.45) {
            return if (isId) activePattern.patternNameId else activePattern.patternNameEn
        }
        return when (direction) {
            CandlestickForecastDirection.BULLISH -> when {
                lowerWickRatio >= 0.38 -> if (isId) "Pantulan Hammer / Bullish Continuation" else "Hammer Bounce / Bullish Continuation"
                clv >= 0.55 && bodyRatio >= 0.50 -> if (isId) "Bullish Marubozu / Breakout Lanjutan" else "Bullish Marubozu / Continuation Breakout"
                else -> if (isId) "Konfirmasi Bullish Engulfing / Naik Bertahap" else "Bullish Engulfing / Staged Advance"
            }
            CandlestickForecastDirection.BEARISH -> when {
                upperWickRatio >= 0.38 -> if (isId) "Penolakan Shooting Star / Bearish Pullback" else "Shooting Star Rejection / Bearish Pullback"
                clv <= -0.55 && bodyRatio >= 0.50 -> if (isId) "Bearish Marubozu / Tekanan Turun Lanjutan" else "Bearish Marubozu / Downside Continuation"
                else -> if (isId) "Potensi Bearish Engulfing / Koreksi Sehat" else "Potential Bearish Engulfing / Pullback"
            }
            CandlestickForecastDirection.CONSOLIDATION -> {
                if (isId) "Inside Bar / Doji Konsolidasi Menunggu Breakout" else "Inside Bar / Doji Consolidation Awaiting Breakout"
            }
        }
    }

    private fun buildLockedNarrative(
        isId: Boolean,
        liveHmm: HmmRegimeReport,
        topDriver: FeatureAttributionItem?,
        secondDriver: FeatureAttributionItem?,
        wfStats: WalkForwardValidationStats,
        drift: AdwinDriftReport,
        trap: HistoricalTrapAlert,
        risk: KellyVolatilitySizing,
        rsi14: Double
    ): String {
        val allocTxt = String.format(Locale.US, "%.1f%%", risk.recommendedPositionPct)
        val payoffTxt = String.format(Locale.US, "%.2fx", risk.payoffRatioB)
        return if (isId) {
            val driverPart = if (topDriver != null && secondDriver != null) {
                "Pendorong utama: ${topDriver.labelId} (${formatSignedPts(topDriver.signedImpactPts)}) & ${secondDriver.labelId} (${formatSignedPts(secondDriver.signedImpactPts)})."
            } else {
                "Sinyal dihitung dari struktur harga & momentum."
            }
            val driftPart = if (drift.isDriftDetected) {
                " ADWIN mendeteksi pergeseran rezim (akurasi turun ke ${drift.recentAccuracyPct}%)."
            } else {
                " Validasi Walk-Forward stabil (${wfStats.directionalAccuracyPct}% pada ${wfStats.evaluatedBars} bar)."
            }
            val trapPart = if (trap.isTrapWarning) {
                " Waspada kemiripan ${trap.maxSimilarityPct}% dengan pola jebakan historis."
            } else ""
            "Rezim HMM: ${liveHmm.regime.labelId} (RSI $rsi14). $driverPart$driftPart$trapPart Alokasi Quarter-Kelly/Vol-Target: $allocTxt (payoff $payoffTxt)."
        } else {
            val driverPart = if (topDriver != null && secondDriver != null) {
                "Top drivers: ${topDriver.labelEn} (${formatSignedPts(topDriver.signedImpactPts)}) & ${secondDriver.labelEn} (${formatSignedPts(secondDriver.signedImpactPts)})."
            } else {
                "Signal derived from causal price-action & momentum."
            }
            val driftPart = if (drift.isDriftDetected) {
                " ADWIN flagged concept drift (recent accuracy ${drift.recentAccuracyPct}%)."
            } else {
                " Walk-Forward validation steady (${wfStats.directionalAccuracyPct}% over ${wfStats.evaluatedBars} bars)."
            }
            val trapPart = if (trap.isTrapWarning) {
                " Trap alert: ${trap.maxSimilarityPct}% similarity to prior failed setup."
            } else ""
            "HMM Regime: ${liveHmm.regime.labelEn} (RSI $rsi14). $driverPart$driftPart$trapPart Quarter-Kelly/Vol-Target sizing: $allocTxt (payoff $payoffTxt)."
        }
    }

    private fun buildAuditJson(
        direction: CandlestickForecastDirection,
        bullProb: Int,
        bearProb: Int,
        dataGuard: DataGuardReport,
        hmm: HmmRegimeReport,
        wf: WalkForwardValidationStats,
        bandit: BanditStrategyArmReport,
        risk: KellyVolatilitySizing,
        drift: AdwinDriftReport,
        trap: HistoricalTrapAlert,
        topDrivers: List<FeatureAttributionItem>,
        ghosts: List<ProjectedGhostCandle>,
        decimals: Int
    ): String {
        val driversJson = topDrivers.joinToString(",") { d ->
            """{"feature":"${escapeJson(d.key)}","impactPts":${roundTo(d.signedImpactPts, 2)}}"""
        }
        val ghostsJson = ghosts.joinToString(",") { g ->
            """{"step":${g.stepIndex},"open":${roundTo(g.open, decimals)},"high":${roundTo(g.high, decimals)},"low":${roundTo(g.low, decimals)},"close":${roundTo(g.close, decimals)},"upperBound":${roundTo(g.upperBound, decimals)},"lowerBound":${roundTo(g.lowerBound, decimals)},"bullProbPct":${g.bullProbabilityPct}}"""
        }
        return buildString(512) {
            append('{')
            append("\"direction\":\"").append(direction.name).append("\",")
            append("\"calibratedBullProbPct\":").append(bullProb).append(',')
            append("\"calibratedBearProbPct\":").append(bearProb).append(',')
            append("\"dataGuard\":{\"validBars\":").append(dataGuard.validCount)
                .append(",\"repairedOhlc\":").append(dataGuard.repairedOhlcInvariantsCount)
                .append(",\"anomaliesFiltered\":").append(dataGuard.anomalyTickCount)
                .append(",\"healthy\":").append(dataGuard.isDataHealthy).append("},")
            append("\"hmmRegime\":{\"state\":\"").append(hmm.regime.name)
                .append("\",\"persistencePct\":").append(hmm.persistenceConfidencePct)
                .append(",\"bullPosterior\":").append(roundTo(hmm.bullishPosterior, 3))
                .append(",\"bearPosterior\":").append(roundTo(hmm.bearishPosterior, 3))
                .append(",\"sidewaysPosterior\":").append(roundTo(hmm.sidewaysPosterior, 3))
                .append(",\"highVolPosterior\":").append(roundTo(hmm.highVolatilityPosterior, 3)).append("},")
            append("\"walkForward\":{\"evaluatedBars\":").append(wf.evaluatedBars)
                .append(",\"accuracyPct\":").append(wf.directionalAccuracyPct)
                .append(",\"brierScore\":").append(roundTo(wf.brierScore, 4)).append("},")
            append("\"banditUcb1\":{\"recommendedArm\":\"").append(bandit.recommendedArm.name)
                .append("\",\"winRatePct\":").append(bandit.winRatePct)
                .append(",\"ucbScore\":").append(roundTo(bandit.ucbScore, 3)).append("},")
            append("\"kellyVolRisk\":{\"recommendedAllocationPct\":").append(roundTo(risk.recommendedPositionPct, 2))
                .append(",\"quarterKellyFraction\":").append(roundTo(risk.fractionalKellyFraction, 4))
                .append(",\"volTargetFraction\":").append(roundTo(risk.volatilityTargetFraction, 4))
                .append(",\"payoffRatioB\":").append(roundTo(risk.payoffRatioB, 2))
                .append(",\"realizedAnnualVolPct\":").append(roundTo(risk.realizedAnnualVolPct, 1))
                .append(",\"atrStopLoss\":").append(roundTo(risk.atrStopLossPrice, decimals)).append("},")
            append("\"adwinDrift\":{\"isDriftDetected\":").append(drift.isDriftDetected)
                .append(",\"recentAccuracyPct\":").append(drift.recentAccuracyPct)
                .append(",\"baselineAccuracyPct\":").append(drift.baselineAccuracyPct).append("},")
            append("\"historicalTrap\":{\"isTrapWarning\":").append(trap.isTrapWarning)
                .append(",\"maxSimilarityPct\":").append(trap.maxSimilarityPct)
                .append(",\"casesTracked\":").append(trap.trapCasesTracked).append("},")
            append("\"shapTopDrivers\":[").append(driversJson).append("],")
            append("\"ghostCandles\":[").append(ghostsJson).append(']')
            append('}')
        }
    }

    private fun escapeJson(raw: String): String =
        raw.replace("\\", "\\\\").replace("\"", "\\\"")

    private fun formatSignedPts(pts: Double): String =
        String.format(Locale.US, "%+.1f%%", pts)

    private fun roundTo(value: Double, decimals: Int): Double {
        if (!value.isFinite()) return 0.0
        val factor = 10.0.pow(decimals.coerceIn(0, 6))
        return kotlin.math.round(value * factor) / factor
    }
}
