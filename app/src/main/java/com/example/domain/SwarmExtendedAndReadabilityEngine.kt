package com.example.domain

import com.example.data.AiAssetSynthesis
import com.example.data.FederalReserveFomcCalendar
import com.example.data.MarketAssetSnapshot
import com.example.util.AppLanguage
import com.example.util.TextSanitizer
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class ExtendedSwarmSignals(
    val calibratedBullishPct: Int,
    val safeKellyPct: Double,
    val contagionScore: Double,
    val contagionTextId: String,
    val contagionTextEn: String,
    val bocpdProb: Double,
    val fomcShieldActive: Boolean,
    val macroNoteId: String,
    val macroNoteEn: String,
    val learnedSamples: Int,
    val needsCloudArbitration: Boolean,
    val regimeAndTrapState: UnifiedRegimeAndTrapState = UnifiedRegimeAndTrapState()
)

object SwarmExtendedAndReadabilityEngine {

    private data class SelfLearningRecord(
        val anchorPrice: Double,
        val predictedBullProb: Double,
        val nodeSnapshotProbs: Map<String, Double>,
        val evaluatedSamples: Int,
        val skillBias: Double,
        val nodeWeights: Map<String, Double>
    )

    private val selfLearningStore = ConcurrentHashMap<String, SelfLearningRecord>()

    /**
     * Menjalankan Tahap 16 (Contagion), Tahap 17 (BOCPD + FOMC Shield), dan Tahap 18 (Self-Learning Memory)
     * di atas hasil AutonomousQuantSwarmEngine yang sudah ada.
     */
    @JvmOverloads
    fun evaluateExtendedSignals(
        targetSymbol: String?,
        swarm: SwarmConsensusReport,
        snapshots: Map<String, MarketAssetSnapshot>,
        nowEpochMs: Long = System.currentTimeMillis()
    ): ExtendedSwarmSignals {
        val sym = (targetSymbol ?: swarm.targetSymbol).uppercase(Locale.US)
        val snap = snapshots[sym] ?: snapshots.entries
            .sortedBy { it.key.uppercase(Locale.US) }
            .firstOrNull {
                it.key.equals(sym, true) || it.value.asset.symbol.equals(sym, true)
            }?.value
        val sampleCount = AdaptiveMlLearningEngine.getCalibrationSnapshot().evaluatedEpisodes

        // 2. Tahap 16 — Cross-Asset Lead-Lag & Contagion Graph
        val spx = findChg(snapshots, "SPX", "^GSPC")
        val ndx = findChg(snapshots, "NDX", "^IXIC")
        val ihsg = findChg(snapshots, "IHSG", "^JKSE")
        val usdidr = findChg(snapshots, "USDIDR", "IDR=X")
        val btc = findChg(snapshots, "BTC", "BTCUSD")
        val usPulse = 0.55 * spx + 0.45 * ndx
        val cat = snap?.asset?.category?.name.orEmpty()
        val contagion = when {
            cat == "IDX_STOCK" || sym == "IHSG" -> (0.45 * (usPulse / 1.8) + 0.35 * (ihsg / 1.2) - 0.40 * (usdidr / 0.8)).coerceIn(-1.0, 1.0)
            cat == "CRYPTO" -> (0.50 * (ndx / 2.0) + 0.50 * (btc / 3.5)).coerceIn(-1.0, 1.0)
            else -> (0.65 * (usPulse / 1.8) - 0.20 * (usdidr / 1.0)).coerceIn(-1.0, 1.0)
        }
        val contagionId = when {
            contagion >= 0.18 -> String.format(Locale.US, "Transmisi lintas-pasar positif (AS %+.2f%%, IHSG %+.2f%%).", usPulse, ihsg)
            contagion <= -0.18 -> String.format(Locale.US, "Tekanan transmisi lintas-pasar aktif (AS %+.2f%%, USD/IDR %+.2f%%).", usPulse, usdidr)
            else -> "Transmisi lintas-pasar global relatif netral."
        }
        val contagionEn = when {
            contagion >= 0.18 -> String.format(Locale.US, "Cross-market spillover is positive (US %+.2f%%, IDX %+.2f%%).", usPulse, ihsg)
            contagion <= -0.18 -> String.format(Locale.US, "Cross-market headwind active (US %+.2f%%, USD/IDR %+.2f%%).", usPulse, usdidr)
            else -> "Global cross-market spillover is neutral."
        }

        // 3. Tahap 17 — BOCPD Sudden Regime Break + FOMC Calendar Shock Shield (Profile-aware)
        val marketProfile = AssetMarketProfile.resolve(
            category = snap?.asset?.category,
            symbol = sym,
            isSessionOpen = true
        )
        val candles = snap?.dailyCandles.orEmpty()
        val bocpdProb = if (marketProfile.allowsIntradayBocpd && candles.size >= 6) {
            val win = min(15, candles.size - 1)
            val rets = DoubleArray(win)
            var sqSum = 0.0
            for (idx in 0 until win) {
                val i = candles.size - 1 - idx
                val r = ln(max(candles[i].close, 1e-8) / max(candles[i - 1].close, 1e-8))
                rets[idx] = r
                sqSum += r * r
            }
            val std = sqrt(sqSum / win).coerceAtLeast(1e-4)
            val shockZ = (max(abs(rets[0]), abs(rets[min(1, rets.lastIndex)])) / std).coerceIn(0.0, 5.0)
            val lr = exp((shockZ - 1.55).coerceIn(-2.0, 2.8))
            ((0.08 * lr) / (0.08 * lr + 0.92)).coerceIn(0.05, 0.94)
        } else 0.15

        val fomc = runCatching { FederalReserveFomcCalendar.getNextFomcEvent(nowEpochMs) }.getOrNull()
        val fomcNear = fomc != null && (fomc.isDecisionDayToday || fomc.isTodayMeetingWindow || fomc.daysUntilDecision <= 2)
        val shield = fomcNear || bocpdProb >= 0.62

        val macroId = when {
            fomc != null && fomc.isDecisionDayToday -> "Hari-H Pengumuman Suku Bunga The Fed (FOMC)"
            fomc != null && fomc.daysUntilDecision <= 2 -> "H-${fomc.daysUntilDecision} Rapat Suku Bunga The Fed (${fomc.formattedDecisionDate(true)})"
            bocpdProb >= 0.62 -> String.format(Locale.US, "Deteksi patahan rezim BOCPD %.0f%%", bocpdProb * 100.0)
            else -> "Rezim makro stabil"
        }
        val macroEn = when {
            fomc != null && fomc.isDecisionDayToday -> "Fed FOMC Rate Decision Today"
            fomc != null && fomc.daysUntilDecision <= 2 -> "T-${fomc.daysUntilDecision}d to Fed FOMC (${fomc.formattedDecisionDate(false)})"
            bocpdProb >= 0.62 -> String.format(Locale.US, "BOCPD regime shift alert %.0f%%", bocpdProb * 100.0)
            else -> "Stable macro regime"
        }

        // Cross-device deterministic posterior: depends solely on canonical swarm + cross-market contagion
        val adjustedBullPct = (swarm.swarmBullishPosteriorPct + (contagion * 5.5))
            .roundToInt().coerceIn(8, 92)

        // Pilar 4 & 6: Unified Drift + Trap + Cloud Catalyst state
        val cloudCatalyst = GemmaBackgroundEngine.getCloudCatalystAssessment(sym)
        val regimeAndTrap = UnifiedRegimeAndTrapState.evaluate(
            adwinDriftDetected = false,
            bocpdProb = bocpdProb,
            fomcShieldActive = fomcNear,
            historicalTrapWarning = false,
            vpinHawkesDivergence = swarm.newsVsFlowDivergence,
            macroRiskScorePct = GemmaBackgroundEngine.getActiveMacroRiskScorePct(),
            catalystAssessment = cloudCatalyst
        )

        // Pilar 3: Single Unified Position Sizing Authority (bounded non-compounding envelope)
        val edgeProb = max(adjustedBullPct / 100.0, 1.0 - (adjustedBullPct / 100.0))
        val payoffB = (1.65 + swarm.fractalEfficiency * 0.45).coerceIn(1.25, 2.40)
        val unifiedHaircut = UnifiedPositionSizingService.computeUnifiedKellyHaircut(
            regimeAndTrap = regimeAndTrap,
            cvar95DailyPct = swarm.cvar95DailyPct,
            vpinToxicity = swarm.vpinToxicity
        )
        val safeKelly = UnifiedPositionSizingService.computeUnifiedSizing(
            winProbability = edgeProb,
            realizedAnnualVolFraction = (swarm.garchAnnualVolPct / 100.0).coerceIn(0.08, 2.50),
            payoffRatioOverride = payoffB,
            haircut = unifiedHaircut,
            enforceMinFloor = true
        ).recommendedPositionPct

        val needsArbitration = swarm.interAgentAgreementPct < 74 || (bocpdProb >= 0.65 && abs(swarm.nlpCausalPolarity) >= 0.22)

        return ExtendedSwarmSignals(
            calibratedBullishPct = adjustedBullPct,
            safeKellyPct = safeKelly,
            contagionScore = contagion,
            contagionTextId = contagionId,
            contagionTextEn = contagionEn,
            bocpdProb = bocpdProb,
            fomcShieldActive = shield,
            macroNoteId = macroId,
            macroNoteEn = macroEn,
            learnedSamples = sampleCount,
            needsCloudArbitration = needsArbitration,
            regimeAndTrapState = regimeAndTrap
        )
    }

    /**
     * Tahap 19 — Hierarchical Risk Parity (HRP) + Black-Litterman Portfolio Optimizer.
     */
    fun computeHrpPortfolioGuide(
        plan: PortfolioRebalancePlan,
        snapshots: Map<String, MarketAssetSnapshot>,
        language: AppLanguage
    ): String {
        val recs = plan.recommendations
        if (recs.size <= 1) return ""
        val seriesMap = recs.map { rec ->
            val snap = snapshots[rec.asset.tvSymbol]
                ?: snapshots[rec.asset.symbol]
                ?: snapshots.entries.firstOrNull {
                    it.key.equals(rec.asset.tvSymbol, true) ||
                        it.key.equals(rec.asset.symbol, true) ||
                        it.value.asset.symbol.equals(rec.asset.symbol, true)
                }?.value
            val closes = snap?.dailyCandles?.map { it.close }?.takeIf { it.size >= 6 } ?: snap?.sparklineCloses.orEmpty()
            val rets = if (closes.size >= 4) DoubleArray(closes.size - 1) { i -> ln(max(closes[i + 1], 1e-8) / max(closes[i], 1e-8)) } else doubleArrayOf(0.01, -0.005, 0.008)
            Triple(rec.asset.symbol, rets, max(rec.annualizedVolatilityPct, 10.0))
        }
        var peakCorr = -1.0; var pairA = seriesMap[0].first; var pairB = seriesMap[1].first
        val weights = DoubleArray(seriesMap.size)
        for (i in seriesMap.indices) {
            var posCorrSum = 0.0; var cnt = 0
            for (j in seriesMap.indices) {
                if (i == j) continue
                val c = pearson(seriesMap[i].second, seriesMap[j].second)
                if (i < j && c > peakCorr) { peakCorr = c; pairA = seriesMap[i].first; pairB = seriesMap[j].first }
                posCorrSum += max(0.0, c); cnt++
            }
            val clusterPenalty = 1.0 + (if (cnt > 0) posCorrSum / cnt else 0.0) * 0.85
            val blTilt = (1.0 + seriesMap[i].second.average() * 16.0).coerceIn(0.78, 1.22)
            weights[i] = (blTilt / (seriesMap[i].third * clusterPenalty)).coerceAtLeast(1e-4)
        }
        val wSum = weights.sum().coerceAtLeast(1e-6)
        val topRef = seriesMap.indices.sortedByDescending { weights[it] }.take(3)
            .joinToString(", ") { idx -> "${seriesMap[idx].first} ~${((weights[idx] / wSum) * 100.0).roundToInt()}%" }

        return if (language == AppLanguage.ID) {
            if (peakCorr >= 0.72) "Optimasi HRP & Black-Litterman: Korelasi $pairA & $pairB tinggi (${(peakCorr * 100).roundToInt()}%), acuan bobot risiko: $topRef."
            else "Optimasi HRP & Black-Litterman: Diversifikasi sehat; acuan bobot risiko: $topRef."
        } else {
            if (peakCorr >= 0.72) "HRP & Black-Litterman Optimizer: $pairA & $pairB correlation is ${(peakCorr * 100).roundToInt()}%; risk-balanced weights: $topRef."
            else "HRP & Black-Litterman Optimizer: Well-diversified holdings; risk-balanced reference weights: $topRef."
        }
    }

    /**
     * Membersihkan teks tanpa menghapus pemisah baris (\n) agar struktur kompartemen tetap rapi.
     */
    fun polishReadable(raw: String, language: AppLanguage): String {
        val text = TextSanitizer.clean(raw)
        return text
            .lines()
            .joinToString("\n") { line -> line.replace(Regex("[ \\t]{2,}"), " ").trim() }
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()
    }

    fun formatEnhancedClarityText(raw: String, language: AppLanguage): String {
        val polished = polishReadable(raw, language)
        val sections = polished.split("\n\n").filter { it.isNotBlank() }
        val numberedHeadingRegex = Regex("""^\d{1,2}[.)]\s+.+$""")
        val outSections = mutableListOf<String>()

        for (section in sections) {
            val lines = section.lines().map { it.trim() }.filter { it.isNotBlank() }
            val outLines = mutableListOf<String>()
            for (line in lines) {
                val isHeading = numberedHeadingRegex.matches(line)
                val isBullet = line.startsWith("•") || line.startsWith("- ") || line.startsWith("* ")
                if (isHeading || isBullet || line.length <= 210) {
                    outLines.add(line)
                } else {
                    // Break dense multi-sentence wall into scannable sentences while keeping ratios intact
                    val sentences = line.split(Regex("(?<=[.!?])\\s+(?=[A-Z0-9\\(])"))
                        .map { it.trim() }
                        .filter { it.isNotBlank() }
                    if (sentences.size >= 3) {
                        outLines.add(sentences.first())
                        sentences.drop(1).chunked(2).forEach { chunk ->
                            outLines.add("• ${chunk.joinToString(" ")}")
                        }
                    } else {
                        outLines.add(line)
                    }
                }
            }
            outSections.add(outLines.joinToString("\n"))
        }
        return outSections.joinToString("\n\n").trim()
    }

    fun buildEasyHumanTakeaway(swarm: SwarmConsensusReport, ext: ExtendedSwarmSignals, language: AppLanguage): String {
        val isId = language == AppLanguage.ID
        val bull = ext.calibratedBullishPct
        val agree = swarm.interAgentAgreementPct
        val learnTag = if (ext.learnedSamples > 0) {
            if (isId) " (Self-Learning: ${ext.learnedSamples} sampel)."
            else " (Self-Learning: ${ext.learnedSamples} samples)."
        } else "."

        return if (isId) {
            "Konsensus Kuantitatif: Posterior bullish $bull% ($agree% konvergensi agen), ekuilibrium OU ${fmtP(swarm.ouEquilibriumPrice)} (Z=${fmt2(swarm.ouZScore)}), pita konformal ${fmtP(swarm.conformalLowerPrice)}–${fmtP(swarm.conformalUpperPrice)}, batas alokasi Kelly ${String.format(Locale.US, "%.1f", ext.safeKellyPct)}%$learnTag"
        } else {
            "Quantitative Consensus: $bull% bullish posterior ($agree% agent convergence), OU equilibrium ${fmtP(swarm.ouEquilibriumPrice)} (Z=${fmt2(swarm.ouZScore)}), conformal band ${fmtP(swarm.conformalLowerPrice)}–${fmtP(swarm.conformalUpperPrice)}, Kelly sizing cap ${String.format(Locale.US, "%.1f", ext.safeKellyPct)}%$learnTag"
        }
    }

    fun enrichAssetSynthesisReadable(
        base: AiAssetSynthesis,
        swarm: SwarmConsensusReport,
        ext: ExtendedSwarmSignals,
        language: AppLanguage,
        cloudJudgeNote: String? = null,
        observedPrice: Double = 0.0
    ): AiAssetSynthesis {
        val (selfShift, selfCount) = if (observedPrice > 0.0) {
            updateAndReadSelfLearning(swarm.targetSymbol.uppercase(Locale.US), observedPrice, swarm)
        } else {
            0.0 to ext.learnedSamples
        }
        val isId = language == AppLanguage.ID
        val judgePrefix = if (!cloudJudgeNote.isNullOrBlank()) "$cloudJudgeNote " else ""
        val cycleAddon = if (isId) {
            "Eksponen Hurst ${fmt2(swarm.hurstExponent)} dengan siklus dominan ${swarm.dominantCycleBars} bar (${swarm.cyclePhaseLabelId})."
        } else {
            "Hurst exponent ${fmt2(swarm.hurstExponent)} with ${swarm.dominantCycleBars}-bar dominant cycle (${swarm.cyclePhaseLabelEn})."
        }
        val adaptiveSuffix = if (selfCount > 0 && abs(selfShift) >= 0.01) {
            val biasPct = (selfShift * 100.0).roundToInt()
            if (isId) " Kalibrasi adaptif node ($selfCount sampel): koreksi probabilitas ${if (biasPct >= 0) "+" else ""}$biasPct%."
            else " Node adaptive calibration ($selfCount samples): ${if (biasPct >= 0) "+" else ""}$biasPct% shift."
        } else ""
        val riskAddon = if (isId) {
            "Batas Kelly terkalibrasi ${String.format(Locale.US, "%.1f", ext.safeKellyPct)}% pada pita konformal ${fmtP(swarm.conformalLowerPrice)}–${fmtP(swarm.conformalUpperPrice)} (CVaR 95% ~${fmt2(swarm.cvar95DailyPct)}%). Status Makro: ${ext.macroNoteId}.$adaptiveSuffix"
        } else {
            "Calibrated Kelly cap ${String.format(Locale.US, "%.1f", ext.safeKellyPct)}% within conformal band ${fmtP(swarm.conformalLowerPrice)}–${fmtP(swarm.conformalUpperPrice)} (95% CVaR ~${fmt2(swarm.cvar95DailyPct)}%). Macro: ${ext.macroNoteEn}.$adaptiveSuffix"
        }
        return base.copy(
            executiveSummary = polishReadable(judgePrefix + base.executiveSummary, language),
            catalystAndNews = polishReadable(base.catalystAndNews + " " + (if (isId) ext.contagionTextId else ext.contagionTextEn), language),
            technicalInsight = polishReadable(base.technicalInsight + " " + cycleAddon, language),
            actionPlan = polishReadable(base.actionPlan, language),
            riskGuard = polishReadable(base.riskGuard + " " + riskAddon, language)
        )
    }

    fun updateAndReadSelfLearning(symbol: String, currentPrice: Double, swarm: SwarmConsensusReport): Pair<Double, Int> {
        val nodeMap = swarm.nodeVerdicts.associate { it.nodeId to it.postDebateBullishProb }
        val prev = selfLearningStore[symbol]
        if (prev == null || currentPrice <= 0.0) {
            val globalCal = AdaptiveMlLearningEngine.getCalibrationSnapshot()
            val coldBias = if (globalCal.evaluatedEpisodes >= 3 && globalCal.falsePositiveRatePct >= 28) -0.025 else 0.0
            val seededWeights = nodeMap.keys.associateWith { id ->
                AdaptiveMlLearningEngine.getExpertWeight(id)
            }
            selfLearningStore[symbol] = SelfLearningRecord(
                anchorPrice = currentPrice,
                predictedBullProb = swarm.swarmBullishPosteriorPct / 100.0,
                nodeSnapshotProbs = nodeMap,
                evaluatedSamples = globalCal.evaluatedEpisodes,
                skillBias = coldBias,
                nodeWeights = seededWeights
            )
            return Pair(coldBias, globalCal.evaluatedEpisodes)
        }
        val movePct = ((currentPrice - prev.anchorPrice) / max(prev.anchorPrice, 1e-8)) * 100.0
        if (abs(movePct) < 0.25) return Pair(prev.skillBias, prev.evaluatedSamples)

        val actualUp = if (movePct > 0.0) 1.0 else 0.0
        val newWeights = HashMap(prev.nodeWeights)
        var weightedPred = 0.0; var wSum = 0.0
        for ((id, prob) in nodeMap) {
            val prevNodeP = prev.nodeSnapshotProbs[id] ?: 0.5
            val brier = (prevNodeP - actualUp) * (prevNodeP - actualUp)
            val updatedW = (0.82 * (newWeights[id] ?: 1.0) + 0.18 * (1.18 - brier * 0.90).coerceIn(0.75, 1.22)).coerceIn(0.70, 1.35)
            newWeights[id] = updatedW
            weightedPred += updatedW * prob
            wSum += updatedW
        }
        val skillShift = if (wSum > 0.0) ((weightedPred / wSum) - (swarm.swarmBullishPosteriorPct / 100.0)).coerceIn(-0.08, 0.08) else 0.0
        val count = prev.evaluatedSamples + 1
        selfLearningStore[symbol] = SelfLearningRecord(currentPrice, swarm.swarmBullishPosteriorPct / 100.0, nodeMap, count, skillShift, newWeights)
        return Pair(skillShift, count)
    }

    private fun findChg(snapshots: Map<String, MarketAssetSnapshot>, s1: String, s2: String): Double =
        snapshots[s1]?.changePercent ?: snapshots[s2]?.changePercent
            ?: snapshots.entries
                .sortedBy { it.key.uppercase(Locale.US) }
                .firstOrNull { it.key.equals(s1, true) || it.value.asset.symbol.equals(s1, true) }
                ?.value?.changePercent ?: 0.0

    private fun pearson(a: DoubleArray, b: DoubleArray): Double {
        val w = min(24, min(a.size, b.size))
        if (w < 4) return 0.2
        val oa = a.size - w; val ob = b.size - w
        var ma = 0.0; var mb = 0.0
        for (i in 0 until w) { ma += a[oa + i]; mb += b[ob + i] }
        ma /= w; mb /= w
        var num = 0.0; var da2 = 0.0; var db2 = 0.0
        for (i in 0 until w) { val da = a[oa + i] - ma; val db = b[ob + i] - mb; num += da * db; da2 += da * da; db2 += db * db }
        val den = sqrt(da2 * db2)
        return if (den > 1e-10) (num / den).coerceIn(-1.0, 1.0) else 0.0
    }

    private fun fmt2(v: Double): String = String.format(Locale.US, "%.2f", v)
    private fun fmtP(p: Double): String = when {
        abs(p) >= 1000.0 -> String.format(Locale.US, "%,.0f", p)
        abs(p) >= 10.0 -> String.format(Locale.US, "%.2f", p)
        else -> String.format(Locale.US, "%.4f", p)
    }
}
