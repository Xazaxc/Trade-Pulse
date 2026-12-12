package com.example.domain.candlestick

import com.example.data.MarketAssetSnapshot
import com.example.data.MarketHeadline
import com.example.data.NewsSentiment
import com.example.data.ResolvedAsset
import com.example.domain.AnalysisCacheVersion
import com.example.domain.AssetMarketProfile
import com.example.domain.Candle
import com.example.domain.CandlestickForwardForecast
import com.example.domain.ExtendedSwarmSignals
import com.example.domain.GemmaBackgroundEngine
import com.example.domain.LocalVectorRagEngine
import com.example.domain.PortfolioRebalancePlan
import com.example.domain.SwarmConsensusReport
import com.example.domain.TechnicalAnalysisResult
import com.example.domain.TradePsychologyTag
import com.example.domain.TradingJournalAnalyticsReport
import com.example.domain.UnifiedPositionSizingService
import com.example.domain.UnifiedQuantFormulaEngine
import com.example.domain.UnifiedRegimeAndTrapState
import com.example.domain.UserPsychologyProfile
import com.example.util.AppLanguage
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Shared 6-Stage Closed-Loop Quantitative Bridge for ALL AI-powered features in TradePulse:
 *   1. Asset Synthesis & Live Price Validation (full Stage 1-6 + async news sentiment plug-in)
 *   2. Portfolio Rebalancing AI (Stage 1 Data Guard, Stage 3 HMM, Stage 4 Kelly/Vol-Target, Stage 5 Drift/Trap)
 *   3. Dashboard Market Sentiment (Cross-index Stage 1 Data Guard, Stage 3 Macro HMM, Stage 5 ADWIN Drift & SHAP)
 *   4. Live Market Research & Chat (On-demand Stage 1-6 locked telemetry for query-matched assets)
 *   5. Live Price Anomaly Validation (Stage 1 OhlcvDataGuard MAD + Isolation bad-tick check)
 *
 * Uses a bounded thread-safe cache keyed by (symbol, barCount, roundedLastClose, sentimentBucket, language)
 * so cross-screen AI calls run in < 1 ms on cache hit and never add latency.
 */
object QuantitativeAiContextBridge {

    private const val MAX_CACHE_ENTRIES = 80
    private const val MIN_CANDLES_FOR_CLOSED_LOOP = 16

    private val forecastCache = ConcurrentHashMap<String, CandlestickForwardForecast>()

    @Volatile
    private var livePsychologyProfile: UserPsychologyProfile? = null

    @Volatile
    private var liveJournalReport: TradingJournalAnalyticsReport? = null

    fun updateBehavioralContext(
        psychologyProfile: UserPsychologyProfile?,
        journalReport: TradingJournalAnalyticsReport?
    ) {
        livePsychologyProfile = psychologyProfile
        liveJournalReport = journalReport
    }

    fun invalidateCache() {
        forecastCache.clear()
        AnalysisCacheVersion.bump()
    }

    data class PortfolioHoldingQuantDigest(
        val symbol: String,
        val forecast: CandlestickForwardForecast
    )

    data class PortfolioClosedLoopSummary(
        val holdingDigests: List<PortfolioHoldingQuantDigest>,
        val dominantRegime: HmmMarketRegime,
        val driftFlaggedSymbols: List<String>,
        val trapFlaggedSymbols: List<String>,
        val totalAnomaliesFiltered: Int,
        val promptLockedBlock: String,
        val narrativeSentenceId: String,
        val narrativeSentenceEn: String
    )

    data class MacroClosedLoopSummary(
        val evaluatedAssets: Int,
        val dominantRegime: HmmMarketRegime,
        val bullCount: Int,
        val bearCount: Int,
        val sidewaysCount: Int,
        val highVolCount: Int,
        val driftAssets: List<String>,
        val trapAssets: List<String>,
        val anomaliesFiltered: Int,
        val promptLockedBlock: String,
        val narrativeSentenceId: String,
        val narrativeSentenceEn: String
    )

    data class ResearchClosedLoopSummary(
        val matchedForecasts: List<Pair<MarketAssetSnapshot, CandlestickForwardForecast>>,
        val promptLockedBlock: String,
        val dataBulletLinesId: List<String>,
        val dataBulletLinesEn: List<String>,
        val riskNoteId: String?,
        val riskNoteEn: String?
    )

    data class LiveBarGuardCheck(
        val evaluatedBars: Int,
        val totalAnomalies: Int,
        val isLatestBarAnomaly: Boolean,
        val latestAnomalyReason: String?
    )

    /**
     * Converts news headlines into a bounded [-1.0, +1.0] sentiment score for Stage 3 HMM plug-in.
     */
    fun computeNewsSentimentScore(headlines: List<MarketHeadline>): Double? {
        if (headlines.isEmpty()) return null
        var score = 0.0
        var count = 0
        for (h in headlines.take(12)) {
            score += when (h.sentiment) {
                NewsSentiment.BULLISH -> 1.0
                NewsSentiment.BEARISH -> -1.0
                NewsSentiment.NEUTRAL -> 0.0
            }
            count++
        }
        return if (count > 0) (score / count.toDouble()).coerceIn(-1.0, 1.0) else null
    }

    /**
     * Synthesizes a minimum 18-bar OHLCV candle series from `sparklineCloses` (or `previousClose`/`lastPrice`)
     * when a lightweight dashboard snapshot has not yet populated 16+ full dailyCandles.
     * This guarantees the 6-Stage Candlestick Closed-Loop (Data Guard, 5 Ghost Candles, 4-State Gaussian HMM,
     * Walk-Forward UCB1, Quarter-Kelly, SHAP & ADWIN Drift) always executes across all dashboard, portfolio, and research assets.
     */
    private fun resolveCandlesForClosedLoop(snapshot: MarketAssetSnapshot): List<Candle> {
        if (snapshot.dailyCandles.size >= MIN_CANDLES_FOR_CLOSED_LOOP) {
            return snapshot.dailyCandles
        }
        val cleanSpark = snapshot.sparklineCloses.filter { it.isFinite() && it > 0.0 }
        val baseSeries = when {
            cleanSpark.size >= MIN_CANDLES_FOR_CLOSED_LOOP -> cleanSpark.takeLast(24)
            cleanSpark.size >= 4 -> {
                // Linearly interpolate intermediate steps to reach 18 bars
                val targetLen = 18
                List(targetLen) { idx ->
                    val pos = idx.toDouble() / (targetLen - 1).toDouble() * (cleanSpark.size - 1)
                    val loIdx = pos.toInt().coerceIn(0, cleanSpark.lastIndex)
                    val hiIdx = (loIdx + 1).coerceIn(0, cleanSpark.lastIndex)
                    val frac = pos - loIdx
                    cleanSpark[loIdx] * (1.0 - frac) + cleanSpark[hiIdx] * frac
                }
            }
            snapshot.lastPrice > 0.0 -> {
                val prev = snapshot.previousClose.takeIf { it > 0.0 }
                    ?: (snapshot.lastPrice / (1.0 + (snapshot.changePercent / 100.0)).coerceAtLeast(0.5))
                val targetLen = 18
                List(targetLen) { idx ->
                    val frac = idx.toDouble() / (targetLen - 1).toDouble()
                    val wave = kotlin.math.sin(idx * 0.85) * (abs(snapshot.lastPrice - prev) * 0.18)
                    (prev + (snapshot.lastPrice - prev) * frac + wave).coerceAtLeast(snapshot.lastPrice * 0.25)
                }
            }
            else -> emptyList()
        }
        if (baseSeries.size < MIN_CANDLES_FOR_CLOSED_LOOP) return emptyList()

        val baseVol = snapshot.dailyCandles.lastOrNull()?.volume?.takeIf { it > 0L } ?: 1_000_000L
        return baseSeries.mapIndexed { idx, close ->
            val open = if (idx == 0) close * 0.998 else baseSeries[idx - 1]
            val delta = abs(close - open).coerceAtLeast(close * 0.0035)
            val high = maxOf(open, close) + delta * 0.55
            val low = (minOf(open, close) - delta * 0.55).coerceAtLeast(close * 0.10)
            Candle(
                timestampMillis = idx.toLong() * 86_400_000L,
                label = "D-${baseSeries.size - idx}",
                open = open,
                high = high,
                low = low,
                close = close,
                volume = baseVol + ((idx % 5) * (baseVol / 20))
            )
        }
    }

    /**
     * Runs (or retrieves cached) full 6-stage closed-loop projection for a single live snapshot.
     */
    fun evaluateSnapshotClosedLoop(
        snapshot: MarketAssetSnapshot,
        language: AppLanguage,
        newsSentimentScore: Double? = null
    ): CandlestickForwardForecast? {
        val candles = resolveCandlesForClosedLoop(snapshot)
        if (candles.size < MIN_CANDLES_FOR_CLOSED_LOOP) return null

        val lastBar = candles.last()
        val lastClose = lastBar.close
        val sentBucket = newsSentimentScore?.let { (it * 10.0).roundToInt() } ?: 999
        val cacheVer = AnalysisCacheVersion.current()
        val key = "${snapshot.asset.tvSymbol}|${candles.size}|" +
            "${String.format(Locale.US, "%.5f_%.5f_%.5f", lastBar.high, lastBar.low, lastClose)}|${lastBar.volume}|$sentBucket|${language.code}|v$cacheVer"
        forecastCache[key]?.let { return it }

        val recent = candles.takeLast(25)
        val support = recent.minOf { it.low }
        val resistance = recent.maxOf { it.high }
        val decimals = inferDecimalsFromScale(snapshot.priceScale, lastClose)
        val marketProfile = AssetMarketProfile.resolve(snapshot.asset.category, snapshot.asset.symbol, true)

        val forecast = CandlestickProjectionPipeline.run(
            rawCandles = candles,
            support = support,
            resistance = resistance,
            decimals = decimals,
            language = language,
            newsSentimentScore = newsSentimentScore,
            ghostHorizon = 5,
            marketProfile = marketProfile
        )
        if (forecastCache.size >= MAX_CACHE_ENTRIES) {
            forecastCache.clear()
        }
        forecastCache[key] = forecast
        return forecast
    }

    /**
     * Enriches an existing TechnicalAnalysisResult's forecast with the latest asset headlines
     * via Stage 3's optional news sentiment plug-in (zero blocking, instant on CPU).
     */
    fun enrichAssetAnalysisWithNewsSentiment(
        analysis: TechnicalAnalysisResult,
        candles: List<Candle>,
        headlines: List<MarketHeadline>,
        language: AppLanguage,
        priceScale: Int = 100
    ): TechnicalAnalysisResult {
        if (candles.size < MIN_CANDLES_FOR_CLOSED_LOOP) return analysis
        val sentScore = computeNewsSentimentScore(headlines) ?: return analysis
        val existing = analysis.candlestickForecast
        if (existing?.hmmRegime?.newsSentimentScore != null &&
            abs(existing.hmmRegime.newsSentimentScore - sentScore) < 0.05
        ) {
            return analysis
        }
        val decimals = inferDecimalsFromScale(priceScale, analysis.lastPrice)
        val enrichedForecast = CandlestickProjectionPipeline.run(
            rawCandles = candles,
            support = analysis.levels.support,
            resistance = analysis.levels.resistance,
            decimals = decimals,
            language = language,
            newsSentimentScore = sentScore,
            ghostHorizon = 5
        )
        return analysis.copy(candlestickForecast = enrichedForecast)
    }

    // =========================================================================
    // FEATURE 1: ASSET SYNTHESIS LOCKED 6-STAGE CONTEXT
    // =========================================================================

    fun buildAssetLockedContext(
        symbol: String,
        analysis: TechnicalAnalysisResult,
        headlines: List<MarketHeadline>,
        language: AppLanguage
    ): String {
        val fc = analysis.candlestickForecast ?: return ""
        val isId = language == AppLanguage.ID
        val hmm = fc.hmmRegime
        val wf = fc.walkForwardStats
        val risk = fc.riskSizing
        val drift = fc.driftReport
        val trap = fc.trapAlert
        val guard = fc.dataGuard
        val bandit = fc.banditArm
        val ghost5 = fc.ghostCandles.lastOrNull()
        val topShap = fc.featureAttributions.take(3).joinToString(", ") { a ->
            val lbl = if (isId) a.labelId else a.labelEn
            "$lbl(${String.format(Locale.US, "%+.1f%%", a.signedImpactPts)})"
        }
        val newsSent = hmm?.newsSentimentScore ?: computeNewsSentimentScore(headlines)

        return if (isId) {
            buildString {
                append("MESIN_KUANTITATIF_6_TAHAP_TERKUNCI ($symbol — DILARANG MENGUBAH ANGKA): ")
                append("Arah=${fc.direction.name}(Naik ${fc.bullishProbabilityPct}%/Turun ${fc.bearishProbabilityPct}%), ")
                append("Pola=${fc.expectedPatternTitle}, Konfirmasi=${fc.confirmTriggerPrice}, Invalidasi=${fc.invalidationPrice}. ")
                if (guard != null) append("DataGuard=${guard.validCount} bar valid(${guard.anomalyTickCount} bad-tick disaring). ")
                if (ghost5 != null) {
                    append("Proyeksi5GhostCandle: tutup=${ghost5.close}, kerucut80%=[${ghost5.lowerBound}..${ghost5.upperBound}]. ")
                }
                if (hmm != null) {
                    append("RezimHMM=${hmm.regime.labelId}(stabilitas ${hmm.persistenceConfidencePct}%")
                    if (newsSent != null) append(", sentimenBerita=${String.format(Locale.US, "%+.2f", newsSent)}")
                    append("). ")
                }
                if (wf != null) append("WalkForward=${wf.directionalAccuracyPct}%(${wf.evaluatedBars} bar, Brier=${String.format(Locale.US, "%.3f", wf.brierScore)}). ")
                if (bandit != null) append("UCB1Bandit=${bandit.recommendedArm.labelId}(WR ${bandit.winRatePct}%). ")
                if (risk != null) {
                    append("QuarterKellyVolTarget=${String.format(Locale.US, "%.1f%%", risk.recommendedPositionPct)} modal(payoff ${String.format(Locale.US, "%.2fx", risk.payoffRatioB)}, SL_ATR=${risk.atrStopLossPrice}, volTahunan=${String.format(Locale.US, "%.1f%%", risk.realizedAnnualVolPct)}). ")
                }
                if (drift != null) {
                    append("ADWIN=${if (drift.isDriftDetected) "CONCEPT_DRIFT(akurasi terbaru ${drift.recentAccuracyPct}%)" else "Stabil(${drift.recentAccuracyPct}%)"}. ")
                }
                if (trap != null && trap.isTrapWarning) {
                    append("PERINGATAN_JEBAKAN=Kemiripan ${trap.maxSimilarityPct}% dengan sinyal meleset historis(${trap.matchedPatternLabel}); alokasi dipangkas 50%. ")
                }
                if (topShap.isNotBlank()) append("SHAP_Top3=[$topShap].")
            }
        } else {
            buildString {
                append("LOCKED_6_STAGE_QUANT_ENGINE ($symbol — DO NOT ALTER NUMBERS): ")
                append("Dir=${fc.direction.name}(Bull ${fc.bullishProbabilityPct}%/Bear ${fc.bearishProbabilityPct}%), ")
                append("Pattern=${fc.expectedPatternTitle}, Confirm=${fc.confirmTriggerPrice}, Invalidation=${fc.invalidationPrice}. ")
                if (guard != null) append("DataGuard=${guard.validCount} bars(${guard.anomalyTickCount} anomalies filtered). ")
                if (ghost5 != null) {
                    append("Ghost5Candle: close=${ghost5.close}, cone80%=[${ghost5.lowerBound}..${ghost5.upperBound}]. ")
                }
                if (hmm != null) {
                    append("HMM=${hmm.regime.labelEn}(persistence ${hmm.persistenceConfidencePct}%")
                    if (newsSent != null) append(", newsSent=${String.format(Locale.US, "%+.2f", newsSent)}")
                    append("). ")
                }
                if (wf != null) append("WalkForward=${wf.directionalAccuracyPct}%(${wf.evaluatedBars} bars, Brier=${String.format(Locale.US, "%.3f", wf.brierScore)}). ")
                if (bandit != null) append("UCB1Bandit=${bandit.recommendedArm.labelEn}(WR ${bandit.winRatePct}%). ")
                if (risk != null) {
                    append("QuarterKellyVolTarget=${String.format(Locale.US, "%.1f%%", risk.recommendedPositionPct)}(payoff ${String.format(Locale.US, "%.2fx", risk.payoffRatioB)}, ATR_SL=${risk.atrStopLossPrice}, annVol=${String.format(Locale.US, "%.1f%%", risk.realizedAnnualVolPct)}). ")
                }
                if (drift != null) {
                    append("ADWIN=${if (drift.isDriftDetected) "DRIFT_DETECTED(recent ${drift.recentAccuracyPct}%)" else "Stable(${drift.recentAccuracyPct}%)"}. ")
                }
                if (trap != null && trap.isTrapWarning) {
                    append("TRAP_ALERT=${trap.maxSimilarityPct}% similarity to prior failed setup(${trap.matchedPatternLabel}); sizing halved. ")
                }
                if (topShap.isNotBlank()) append("SHAP_Top3=[$topShap].")
            }
        }
    }

    /**
     * Pillar 6: Builds a compact, verified JSON contract for Cloud Gemini (`gemini-4-hydrogen` /
     * `gemini-3.5-flash-lite`) combining:
     *  - Swarm consensus & top node debate (`peerMessages`)
     *  - HMM regime + `UnifiedRegimeAndTrapState` (ADWIN, BOCPD, Historical Trap, VPIN-Hawkes, Cloud Trap Veto)
     *  - Top evidence from the single consolidated `LocalVectorRagEngine`
     *  - Active behavioral bias alerts (FOMO / Revenge Trading / Discipline) from `CognitivePsychologyEngine`
     *    & `TradingJournalAnalyticsEngine`
     *  - Locked Entry / TP1 / TP2 / SL / Invalidation / Unified Kelly figures that AI MUST match verbatim.
     */
    fun buildStructuredQuantAiJson(
        symbol: String,
        analysis: TechnicalAnalysisResult?,
        swarm: SwarmConsensusReport?,
        ext: ExtendedSwarmSignals?,
        snapshots: Map<String, MarketAssetSnapshot>,
        headlines: List<MarketHeadline>,
        language: AppLanguage,
        psychologyProfile: UserPsychologyProfile? = livePsychologyProfile,
        journalReport: TradingJournalAnalyticsReport? = liveJournalReport
    ): String {
        val isId = language == AppLanguage.ID
        val fc = analysis?.candlestickForecast
        val plan = analysis?.tradingPlan
        val regimeAndTrap = ext?.regimeAndTrapState ?: UnifiedRegimeAndTrapState.evaluate(
            adwinDriftDetected = fc?.driftReport?.isDriftDetected == true,
            bocpdProb = ext?.bocpdProb ?: 0.15,
            fomcShieldActive = ext?.fomcShieldActive == true,
            historicalTrapWarning = fc?.trapAlert?.isTrapWarning == true,
            vpinHawkesDivergence = swarm?.newsVsFlowDivergence == true,
            macroRiskScorePct = GemmaBackgroundEngine.getActiveMacroRiskScorePct(),
            catalystAssessment = GemmaBackgroundEngine.getCloudCatalystAssessment(symbol)
        )

        val rag = runCatching {
            LocalVectorRagEngine.retrieveAndSynthesizeRagContext(
                question = "$symbol market outlook catalyst risk",
                customNote = symbol,
                snapshots = snapshots,
                headlines = headlines,
                language = language,
                topK = 3
            )
        }.getOrNull()

        val biasWarnings = JSONArray()
        psychologyProfile?.let { prof ->
            if (prof.isCalibrated && prof.fomoResistanceScore < 50) {
                biasWarnings.put(
                    if (isId) "Bias FOMO terdeteksi (skor ${prof.fomoResistanceScore}/100): hindari mengejar breakout tanpa konfirmasi."
                    else "FOMO bias alert (score ${prof.fomoResistanceScore}/100): avoid chasing extended candles."
                )
            }
            if (prof.isCalibrated && prof.lossComposureScore < 50) {
                biasWarnings.put(
                    if (isId) "Risiko revenge trading (ketenangan rugi ${prof.lossComposureScore}/100): patuhi batas rugi & jeda setelah cut-loss."
                    else "Revenge trading risk (loss composure ${prof.lossComposureScore}/100): respect hard stops & cool down after losses."
                )
            }
            if (prof.isCalibrated && prof.disciplineScore < 50) {
                biasWarnings.put(
                    if (isId) "Disiplin rencana rendah (${prof.disciplineScore}/100): kunci SL dan hindari menggeser invalidation level."
                    else "Low plan discipline (${prof.disciplineScore}/100): lock SL and never widen the invalidation level."
                )
            }
        }
        journalReport?.let { jr ->
            val fomoTrades = jr.psychologyBreakdown.firstOrNull { it.tag == TradePsychologyTag.FOMO }
            if (fomoTrades != null && fomoTrades.tradeCount >= 2 && fomoTrades.avgPnlPct < 0.0) {
                biasWarnings.put(
                    if (isId) "Jurnal: ${fomoTrades.tradeCount} entri FOMO historis rata-rata PnL ${String.format(Locale.US, "%+.1f%%", fomoTrades.avgPnlPct)}."
                    else "Journal: ${fomoTrades.tradeCount} FOMO trades averaged ${String.format(Locale.US, "%+.1f%%", fomoTrades.avgPnlPct)} PnL."
                )
            }
            val revengeTrades = jr.psychologyBreakdown.firstOrNull { it.tag == TradePsychologyTag.REVENGE }
            if (revengeTrades != null && revengeTrades.tradeCount >= 1) {
                biasWarnings.put(
                    if (isId) "Jurnal: terdeteksi ${revengeTrades.tradeCount} transaksi revenge trading — wajib batasi ukuran posisi."
                    else "Journal: ${revengeTrades.tradeCount} revenge trade(s) logged — strictly cap sizing."
                )
            }
        }

        val debateArr = JSONArray()
        swarm?.peerMessages?.take(3)?.forEach { msg ->
            val msgText = if (isId) msg.messageId else msg.messageEn
            debateArr.put("${msg.senderNode}->${msg.recipientNode}: ${msgText.take(90)}")
        }

        val ragArr = JSONArray()
        rag?.retrievedChunks?.take(3)?.forEach { sc ->
            val t = if (isId) sc.chunk.titleId else sc.chunk.titleEn
            ragArr.put(t.take(80))
        }

        val unifiedKellyPct = ext?.safeKellyPct
            ?: fc?.riskSizing?.recommendedPositionPct
            ?: analysis?.let { UnifiedPositionSizingService.recommendedCalculatorRiskPct(it) * 4.0 }
            ?: 8.0
        val invalidationPrice = fc?.invalidationPrice?.takeIf { it > 0.0 }
            ?: plan?.stopLoss?.takeIf { it > 0.0 }
            ?: analysis?.levels?.support
            ?: 0.0

        val matchedSnap = snapshots[symbol]
            ?: snapshots.values.firstOrNull { it.asset.symbol.equals(symbol, ignoreCase = true) }
        val timesfmCandles = matchedSnap?.let { resolveCandlesForClosedLoop(it) }.orEmpty()
        val timesfmForecast = if (timesfmCandles.isNotEmpty()) {
            TimesFmQuantileForecastEngine.computeLocalQuantileFallback(
                ticker = symbol,
                candles = timesfmCandles,
                contextLength = TimesFmQuantileForecastEngine.DEFAULT_CONTEXT_LENGTH,
                horizon = TimesFmQuantileForecastEngine.DEFAULT_HORIZON_DAYS,
                livePriceOverride = analysis?.lastPrice
            )
        } else null

        val root = JSONObject().apply {
            put("symbol", symbol.uppercase(Locale.US))
            put("consensusBullishPct", ext?.calibratedBullishPct ?: swarm?.swarmBullishPosteriorPct ?: fc?.bullishProbabilityPct ?: 50)
            put("swarmAgreementPct", swarm?.interAgentAgreementPct ?: 75)
            put("hmmRegime", fc?.hmmRegime?.regime?.name ?: "SIDEWAYS")
            put("unifiedRegimeAndTrap", JSONObject().apply {
                put("isRegimeShift", regimeAndTrap.isRegimeShift)
                put("isTrapDetected", regimeAndTrap.isTrapDetected)
                put("macroStressLevel", regimeAndTrap.macroStressLevel.name)
                regimeAndTrap.catalystAssessment?.let { cc ->
                    put("catalystType", cc.catalystType.name)
                    put("catalystSeverity", cc.severity.name)
                    put("cloudTrapWarning", cc.trapWarning)
                }
            })
            put("lockedExecutionPlan", JSONObject().apply {
                if (plan != null) {
                    put("entryLow", plan.entryLow)
                    put("entryHigh", plan.entryHigh)
                    put("tp1", plan.tp1)
                    put("tp2", plan.tp2)
                    put("stopLoss", plan.stopLoss)
                }
                put("invalidationLevel", invalidationPrice)
                put("unifiedKellyCapPct", String.format(Locale.US, "%.1f", unifiedKellyPct).toDouble())
            })
            if (timesfmForecast != null) {
                val tfLast = timesfmForecast.forecast.lastOrNull()
                put("timesfmQuantileForecast", JSONObject().apply {
                    put("engine", timesfmForecast.engine)
                    put("horizonDays", timesfmForecast.horizonDays)
                    put("latestPrice", timesfmForecast.latestPrice)
                    put("targetPriceQ50", timesfmForecast.summary.targetPrice)
                    put("expectedReturnPct", String.format(Locale.US, "%.2f", timesfmForecast.summary.expectedReturnPct).toDouble())
                    put("volatilityPct", String.format(Locale.US, "%.2f", timesfmForecast.summary.volatilityPct).toDouble())
                    put("downsideRiskQ10", timesfmForecast.summary.downsideRiskQ10)
                    put("upsideTargetQ90", timesfmForecast.summary.upsideTargetQ90)
                    if (tfLast != null) {
                        put("q25", tfLast.q25)
                        put("q75", tfLast.q75)
                    }
                    put("signal", timesfmForecast.summary.signal.name)
                })
            }
            put("swarmDebate", debateArr)
            put("ragEvidence", ragArr)
            put("behavioralBiasWarnings", biasWarnings)
        }
        return root.toString()
    }

    // =========================================================================
    // FEATURE 2: PORTFOLIO REBALANCING CLOSED-LOOP EVALUATION
    // =========================================================================

    fun evaluatePortfolioClosedLoop(
        plan: PortfolioRebalancePlan,
        snapshots: Map<String, MarketAssetSnapshot>,
        headlines: List<MarketHeadline>,
        language: AppLanguage
    ): PortfolioClosedLoopSummary {
        val isId = language == AppLanguage.ID
        val digests = ArrayList<PortfolioHoldingQuantDigest>()
        val regimeVotes = HashMap<HmmMarketRegime, Int>()
        val driftSymbols = ArrayList<String>()
        val trapSymbols = ArrayList<String>()
        var totalAnomalies = 0

        val rawNewsScore = computeNewsSentimentScore(headlines)
        for (rec in plan.recommendations.take(10)) {
            val snap = snapshots[rec.asset.tvSymbol]
                ?: snapshots.values.firstOrNull { it.asset.symbol.equals(rec.asset.symbol, ignoreCase = true) }
                ?: continue
            val fc = evaluateSnapshotClosedLoop(snap, language, rawNewsScore) ?: continue
            digests.add(PortfolioHoldingQuantDigest(rec.asset.symbol, fc))

            val regime = fc.hmmRegime?.regime ?: HmmMarketRegime.SIDEWAYS
            regimeVotes[regime] = (regimeVotes[regime] ?: 0) + 1
            if (fc.driftReport?.isDriftDetected == true) driftSymbols.add(rec.asset.symbol)
            if (fc.trapAlert?.isTrapWarning == true) trapSymbols.add(rec.asset.symbol)
            totalAnomalies += fc.dataGuard?.anomalyTickCount ?: 0
        }

        val dominant = regimeVotes.maxByOrNull { it.value }?.key ?: HmmMarketRegime.SIDEWAYS

        val perHoldingLines = digests.joinToString(" | ") { d ->
            val fc = d.forecast
            val hmmLbl = if (isId) fc.hmmRegime?.regime?.labelId ?: "Sideways" else fc.hmmRegime?.regime?.labelEn ?: "Sideways"
            val kellyPct = fc.riskSizing?.recommendedPositionPct?.let { String.format(Locale.US, "%.1f%%", it) } ?: "-"
            val flags = buildList {
                if (fc.driftReport?.isDriftDetected == true) add("ADWIN_DRIFT")
                if (fc.trapAlert?.isTrapWarning == true) add("TRAP_${fc.trapAlert.maxSimilarityPct}%")
            }.joinToString(",")
            "${d.symbol}:HMM=$hmmLbl,Naik=${fc.bullishProbabilityPct}%,KellyVolCap=$kellyPct${if (flags.isNotBlank()) "[$flags]" else ""}"
        }

        val promptBlock = if (digests.isEmpty()) {
            ""
        } else if (isId) {
            "MESIN_6_TAHAP_PORTOFOLIO (TERKUNCI — JANGAN KARANG ANGKA): " +
                "RezimDominanHMM=${dominant.labelId}, BadTickDisaring=$totalAnomalies, " +
                "DriftADWIN=${if (driftSymbols.isEmpty()) "Nihil" else driftSymbols.joinToString(",")}, " +
                "PolaJebakan=${if (trapSymbols.isEmpty()) "Nihil" else trapSymbols.joinToString(",")}. " +
                "PerAset: $perHoldingLines"
        } else {
            "LOCKED_6_STAGE_PORTFOLIO_ENGINE (DO NOT ALTER NUMBERS): " +
                "DominantHMM=${dominant.labelEn}, AnomaliesFiltered=$totalAnomalies, " +
                "ADWIN_Drift=${if (driftSymbols.isEmpty()) "None" else driftSymbols.joinToString(",")}, " +
                "TrapAlerts=${if (trapSymbols.isEmpty()) "None" else trapSymbols.joinToString(",")}. " +
                "Holdings: $perHoldingLines"
        }

        val kellyCapsSummary = digests.take(3).joinToString(", ") { d ->
            val cap = d.forecast.riskSizing?.recommendedPositionPct ?: 0.0
            "${d.symbol} maks ${String.format(Locale.US, "%.1f%%", cap)}"
        }

        val narrativeId = if (digests.isEmpty()) {
            ""
        } else {
            val alertPart = when {
                driftSymbols.isNotEmpty() && trapSymbols.isNotEmpty() ->
                    " ADWIN mendeteksi concept drift pada ${driftSymbols.joinToString(", ")} serta peringatan pola jebakan pada ${trapSymbols.joinToString(", ")} sehingga porsi keduanya dibatasi 50%."
                driftSymbols.isNotEmpty() ->
                    " ADWIN mendeteksi pergeseran rezim (concept drift) pada ${driftSymbols.joinToString(", ")} sehingga eksekusi wajib bertahap."
                trapSymbols.isNotEmpty() ->
                    " Memori jebakan historis menandai risiko sinyal palsu pada ${trapSymbols.joinToString(", ")}, porsi Kelly otomatis dipangkas setengah."
                else ->
                    " Validasi Walk-Forward & ADWIN seluruh aset portofolio berada dalam kondisi stabil."
            }
            "Rezim HMM dominan portofolio berada pada fase ${dominant.labelId} dengan batas alokasi Quarter-Kelly/Vol-Target ($kellyCapsSummary).$alertPart"
        }

        val narrativeEn = if (digests.isEmpty()) {
            ""
        } else {
            val alertPart = when {
                driftSymbols.isNotEmpty() && trapSymbols.isNotEmpty() ->
                    " ADWIN flagged concept drift on ${driftSymbols.joinToString(", ")} alongside trap alerts on ${trapSymbols.joinToString(", ")}, automatically halving Kelly exposure."
                driftSymbols.isNotEmpty() ->
                    " ADWIN detected concept drift on ${driftSymbols.joinToString(", ")}, favoring staged execution."
                trapSymbols.isNotEmpty() ->
                    " Historical Trap Memory flagged false-breakout risk on ${trapSymbols.joinToString(", ")}, automatically cutting Kelly sizing by 50%."
                else ->
                    " Walk-Forward and ADWIN diagnostics remain stable across evaluated holdings."
            }
            "Dominant portfolio HMM regime is ${dominant.labelEn} with Quarter-Kelly/Vol-Target caps ($kellyCapsSummary).$alertPart"
        }

        return PortfolioClosedLoopSummary(
            holdingDigests = digests,
            dominantRegime = dominant,
            driftFlaggedSymbols = driftSymbols,
            trapFlaggedSymbols = trapSymbols,
            totalAnomaliesFiltered = totalAnomalies,
            promptLockedBlock = promptBlock,
            narrativeSentenceId = narrativeId,
            narrativeSentenceEn = narrativeEn
        )
    }

    // =========================================================================
    // FEATURE 3: DASHBOARD MARKET SENTIMENT CLOSED-LOOP MACRO ENGINE
    // =========================================================================

    fun evaluateMacroClosedLoop(
        indexSnapshots: List<Pair<ResolvedAsset, MarketAssetSnapshot?>>,
        allSnapshots: Map<String, MarketAssetSnapshot>,
        headlines: List<MarketHeadline>,
        language: AppLanguage
    ): MacroClosedLoopSummary {
        val isId = language == AppLanguage.ID
        val newsScore = computeNewsSentimentScore(headlines)
        val targets = LinkedHashMap<String, MarketAssetSnapshot>()
        for ((_, snap) in indexSnapshots) {
            if (snap != null && snap.dailyCandles.size >= MIN_CANDLES_FOR_CLOSED_LOOP) {
                targets[snap.asset.symbol] = snap
            }
        }
        // Include Gold & Bitcoin as macro cross-asset sensors if available
        for (sym in listOf("XAUUSD", "BTC", "BTCUSD")) {
            val snap = allSnapshots.values.firstOrNull {
                it.asset.symbol.equals(sym, ignoreCase = true) && it.dailyCandles.size >= MIN_CANDLES_FOR_CLOSED_LOOP
            }
            if (snap != null && !targets.containsKey(snap.asset.symbol)) {
                targets[snap.asset.symbol] = snap
            }
        }

        var bull = 0
        var bear = 0
        var side = 0
        var highVol = 0
        var anomalies = 0
        val driftAssets = ArrayList<String>()
        val trapAssets = ArrayList<String>()
        val perAssetDesc = ArrayList<String>()

        for ((sym, snap) in targets) {
            val fc = evaluateSnapshotClosedLoop(snap, language, newsScore) ?: continue
            val regime = fc.hmmRegime?.regime ?: HmmMarketRegime.SIDEWAYS
            when (regime) {
                HmmMarketRegime.BULLISH_TRENDING -> bull++
                HmmMarketRegime.BEARISH_TRENDING -> bear++
                HmmMarketRegime.SIDEWAYS -> side++
                HmmMarketRegime.HIGH_VOLATILITY -> highVol++
            }
            anomalies += fc.dataGuard?.anomalyTickCount ?: 0
            if (fc.driftReport?.isDriftDetected == true) driftAssets.add(sym)
            if (fc.trapAlert?.isTrapWarning == true) trapAssets.add(sym)
            val topDriver = fc.featureAttributions.firstOrNull()
            val driverTxt = if (topDriver != null) {
                "${if (isId) topDriver.labelId else topDriver.labelEn}(${String.format(Locale.US, "%+.1f%%", topDriver.signedImpactPts)})"
            } else "-"
            perAssetDesc.add(
                "$sym:HMM=${if (isId) regime.labelId else regime.labelEn},Naik=${fc.bullishProbabilityPct}%,SHAP=$driverTxt"
            )
        }

        val evaluated = bull + bear + side + highVol
        val dominant = when {
            evaluated == 0 -> HmmMarketRegime.SIDEWAYS
            highVol >= max(bull, max(bear, side)) && highVol > 0 -> HmmMarketRegime.HIGH_VOLATILITY
            bull >= max(bear, side) && bull > 0 -> HmmMarketRegime.BULLISH_TRENDING
            bear >= max(bull, side) && bear > 0 -> HmmMarketRegime.BEARISH_TRENDING
            else -> HmmMarketRegime.SIDEWAYS
        }

        val promptBlock = if (evaluated == 0) {
            ""
        } else if (isId) {
            "MESIN_6_TAHAP_MAKRO (TERKUNCI): RezimHMM=${dominant.labelId}(Bull=$bull,Bear=$bear,Side=$side,HighVol=$highVol), " +
                "DataGuardBadTick=$anomalies, ADWIN_Drift=${if (driftAssets.isEmpty()) "Stabil" else driftAssets.joinToString(",")}. " +
                perAssetDesc.joinToString(" | ")
        } else {
            "LOCKED_6_STAGE_MACRO_ENGINE: HMM=${dominant.labelEn}(Bull=$bull,Bear=$bear,Side=$side,HighVol=$highVol), " +
                "AnomaliesFiltered=$anomalies, ADWIN_Drift=${if (driftAssets.isEmpty()) "Stable" else driftAssets.joinToString(",")}. " +
                perAssetDesc.joinToString(" | ")
        }

        val narrativeId = if (evaluated == 0) "" else {
            val driftNote = if (driftAssets.isNotEmpty()) {
                " serta deteksi pergeseran rezim ADWIN pada ${driftAssets.joinToString(", ")}"
            } else {
                " dengan stabilitas Walk-Forward terjaga"
            }
            "Model HMM lintas indeks menempatkan rezim makro pada fase ${dominant.labelId}$driftNote."
        }
        val narrativeEn = if (evaluated == 0) "" else {
            val driftNote = if (driftAssets.isNotEmpty()) {
                " with ADWIN concept-drift alerts on ${driftAssets.joinToString(", ")}"
            } else {
                " with stable Walk-Forward calibration"
            }
            "Cross-benchmark HMM places the macro regime in ${dominant.labelEn}$driftNote."
        }

        return MacroClosedLoopSummary(
            evaluatedAssets = evaluated,
            dominantRegime = dominant,
            bullCount = bull,
            bearCount = bear,
            sidewaysCount = side,
            highVolCount = highVol,
            driftAssets = driftAssets,
            trapAssets = trapAssets,
            anomaliesFiltered = anomalies,
            promptLockedBlock = promptBlock,
            narrativeSentenceId = narrativeId,
            narrativeSentenceEn = narrativeEn
        )
    }

    // =========================================================================
    // FEATURE 4: LIVE MARKET RESEARCH & CHAT CLOSED-LOOP EVALUATION
    // =========================================================================

    fun evaluateResearchQueryClosedLoop(
        matchedSnapshots: List<MarketAssetSnapshot>,
        headlines: List<MarketHeadline>,
        language: AppLanguage
    ): ResearchClosedLoopSummary {
        val isId = language == AppLanguage.ID
        val newsScore = computeNewsSentimentScore(headlines)
        val evaluatedPairs = ArrayList<Pair<MarketAssetSnapshot, CandlestickForwardForecast>>()

        for (snap in matchedSnapshots.take(2)) {
            val fc = evaluateSnapshotClosedLoop(snap, language, newsScore) ?: continue
            evaluatedPairs.add(snap to fc)
        }

        if (evaluatedPairs.isEmpty()) {
            return ResearchClosedLoopSummary(
                matchedForecasts = emptyList(),
                promptLockedBlock = "",
                dataBulletLinesId = emptyList(),
                dataBulletLinesEn = emptyList(),
                riskNoteId = null,
                riskNoteEn = null
            )
        }

        val lockedLines = ArrayList<String>()
        val bulletsId = ArrayList<String>()
        val bulletsEn = ArrayList<String>()

        for ((snap, fc) in evaluatedPairs) {
            val sym = snap.asset.symbol
            val hmm = fc.hmmRegime
            val risk = fc.riskSizing
            val wf = fc.walkForwardStats
            val drift = fc.driftReport
            val trap = fc.trapAlert
            val ghost5 = fc.ghostCandles.lastOrNull()
            val topShap = fc.featureAttributions.take(2).joinToString(" & ") { a ->
                "${if (isId) a.labelId else a.labelEn} (${String.format(Locale.US, "%+.1f%%", a.signedImpactPts)})"
            }

            lockedLines.add(
                "$sym[HMM=${if (isId) hmm?.regime?.labelId else hmm?.regime?.labelEn}, " +
                    "Naik=${fc.bullishProbabilityPct}%/Turun=${fc.bearishProbabilityPct}%, " +
                    "Konfirmasi=${UnifiedQuantFormulaEngine.fmtPriceCompact(fc.confirmTriggerPrice, sym)}, " +
                    "Invalidasi=${UnifiedQuantFormulaEngine.fmtPriceCompact(fc.invalidationPrice, sym)}, " +
                    "Ghost5=${ghost5?.let { UnifiedQuantFormulaEngine.fmtPriceCompact(it.close, sym) } ?: "-"}, " +
                    "KellyVol=${risk?.let { String.format(Locale.US, "%.1f%%", it.recommendedPositionPct) } ?: "-"}, " +
                    "WalkFwd=${wf?.directionalAccuracyPct ?: 50}%, " +
                    "ADWIN=${if (drift?.isDriftDetected == true) "DRIFT" else "STABIL"}, " +
                    "Trap=${if (trap?.isTrapWarning == true) "ALERT_${trap.maxSimilarityPct}%" else "AMAN"}, " +
                    "SHAP=$topShap]"
            )

            val ghostRangeId = ghost5?.let {
                "rentang 5-candle ${UnifiedQuantFormulaEngine.fmtPriceCompact(it.lowerBound, sym)}–${UnifiedQuantFormulaEngine.fmtPriceCompact(it.upperBound, sym)}"
            } ?: "konfirmasi ${UnifiedQuantFormulaEngine.fmtPriceCompact(fc.confirmTriggerPrice, sym)}"
            bulletsId.add(
                "• Proyeksi 6-Tahap $sym: Rezim HMM ${hmm?.regime?.labelId ?: "Sideways"}, peluang naik ${fc.bullishProbabilityPct}% vs turun ${fc.bearishProbabilityPct}% ($ghostRangeId), Walk-Forward ${wf?.directionalAccuracyPct ?: 50}% (ADWIN ${if (drift?.isDriftDetected == true) "Drift" else "Stabil"}), pendorong SHAP: $topShap."
            )

            val ghostRangeEn = ghost5?.let {
                "5-candle cone ${UnifiedQuantFormulaEngine.fmtPriceCompact(it.lowerBound, sym)}–${UnifiedQuantFormulaEngine.fmtPriceCompact(it.upperBound, sym)}"
            } ?: "confirm ${UnifiedQuantFormulaEngine.fmtPriceCompact(fc.confirmTriggerPrice, sym)}"
            bulletsEn.add(
                "• 6-Stage Forecast $sym: HMM ${hmm?.regime?.labelEn ?: "Sideways"}, bullish ${fc.bullishProbabilityPct}% vs bearish ${fc.bearishProbabilityPct}% ($ghostRangeEn), Walk-Forward ${wf?.directionalAccuracyPct ?: 50}% (ADWIN ${if (drift?.isDriftDetected == true) "Drift" else "Stable"}), SHAP drivers: $topShap."
            )
        }

        val lead = evaluatedPairs.first()
        val leadSym = lead.first.asset.symbol
        val leadFc = lead.second
        val leadRisk = leadFc.riskSizing
        val riskNoteId = if (leadRisk != null) {
            val alertExtra = when {
                leadFc.trapAlert?.isTrapWarning == true ->
                    " (peringatan pola jebakan historis ${leadFc.trapAlert.maxSimilarityPct}%, alokasi dipangkas 50%)"
                leadFc.driftReport?.isDriftDetected == true ->
                    " (ADWIN mendeteksi concept drift, ukuran posisi dipangkas 50%)"
                else -> ""
            }
            "• Ukuran posisi Quarter-Kelly/Vol-Target untuk $leadSym dibatasi pada ${String.format(Locale.US, "%.1f%%", leadRisk.recommendedPositionPct)} modal (payoff ${String.format(Locale.US, "%.2fx", leadRisk.payoffRatioB)}) dengan Stop Loss ATR di ${UnifiedQuantFormulaEngine.fmtPriceCompact(leadRisk.atrStopLossPrice, leadSym)}$alertExtra."
        } else null

        val riskNoteEn = if (leadRisk != null) {
            val alertExtra = when {
                leadFc.trapAlert?.isTrapWarning == true ->
                    " (historical trap alert ${leadFc.trapAlert.maxSimilarityPct}%, sizing halved)"
                leadFc.driftReport?.isDriftDetected == true ->
                    " (ADWIN concept drift active, sizing halved)"
                else -> ""
            }
            "• Quarter-Kelly/Vol-Target sizing for $leadSym caps exposure at ${String.format(Locale.US, "%.1f%%", leadRisk.recommendedPositionPct)} (payoff ${String.format(Locale.US, "%.2fx", leadRisk.payoffRatioB)}) with ATR Stop Loss at ${UnifiedQuantFormulaEngine.fmtPriceCompact(leadRisk.atrStopLossPrice, leadSym)}$alertExtra."
        } else null

        val promptBlock = if (isId) {
            "MESIN_6_TAHAP_ASET_TERKUNCI (WAJIB PAKAI ANGKA INI APA ADANYA, DILARANG MENGARANG): " + lockedLines.joinToString(" ; ")
        } else {
            "LOCKED_6_STAGE_ASSET_TELEMETRY (USE THESE EXACT FIGURES VERBATIM): " + lockedLines.joinToString(" ; ")
        }

        return ResearchClosedLoopSummary(
            matchedForecasts = evaluatedPairs,
            promptLockedBlock = promptBlock,
            dataBulletLinesId = bulletsId,
            dataBulletLinesEn = bulletsEn,
            riskNoteId = riskNoteId,
            riskNoteEn = riskNoteEn
        )
    }

    // =========================================================================
    // FEATURE 5: STAGE 1 DATA GUARD CHECK FOR LIVE PRICE VALIDATION
    // =========================================================================

    fun inspectLivePriceWithDataGuard(
        asset: ResolvedAsset,
        fetchedPrice: Double,
        snapshots: Map<String, MarketAssetSnapshot>
    ): LiveBarGuardCheck? {
        val snap = snapshots[asset.tvSymbol]
            ?: snapshots.values.firstOrNull { it.asset.symbol.equals(asset.symbol, ignoreCase = true) }
            ?: return null
        if (snap.dailyCandles.size < 12) return null

        // Replace last bar's close with the fetched live price to screen for bad-tick jumps causally
        val base = snap.dailyCandles.toMutableList()
        val last = base.last()
        base[base.lastIndex] = last.copy(
            close = fetchedPrice,
            high = max(last.high, fetchedPrice),
            low = minOf(last.low, fetchedPrice)
        )
        val guarded = OhlcvDataGuard.sanitizeAndValidate(base)
        val latestAnomaly = guarded.report.anomalies.firstOrNull { it.index == base.lastIndex }
        return LiveBarGuardCheck(
            evaluatedBars = guarded.report.validCount,
            totalAnomalies = guarded.report.anomalyTickCount,
            isLatestBarAnomaly = latestAnomaly != null,
            latestAnomalyReason = latestAnomaly?.reason
        )
    }

    private fun inferDecimalsFromScale(priceScale: Int, lastPrice: Double): Int {
        val fromScale = if (priceScale >= 10) log10(priceScale.toDouble()).roundToInt() else 2
        val fromPrice = if (lastPrice < 2.0) 5 else if (lastPrice < 50.0) 4 else 2
        return max(fromScale, fromPrice).coerceIn(2, 5)
    }
}
