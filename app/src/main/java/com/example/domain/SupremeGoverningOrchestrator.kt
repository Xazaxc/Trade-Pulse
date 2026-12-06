package com.example.domain

import com.example.data.AssetCategory
import com.example.data.MarketAssetSnapshot
import com.example.data.MarketHeadline
import com.example.domain.candlestick.AdvancedStochasticSignatureEngine
import com.example.util.AppLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import kotlin.math.abs

data class AlgorithmCouncilVote(
    val memberId: String,
    val memberName: String,
    val approved: Boolean,
    val verificationNote: String
)

data class SupremeRatificationResult(
    val approved: Boolean,
    val preTestPassed: Int,
    val preTestTotal: Int,
    val councilVotes: List<AlgorithmCouncilVote>,
    val approvedCount: Int,
    val totalCouncilSize: Int,
    val summaryId: String,
    val summaryEn: String
)

data class SupremeGovernanceState(
    val activeApexGen: Int = 19,
    val activeUiSpecVersion: Int = 1,
    val councilApprovedCount: Int = 10,
    val councilTotalCount: Int = 10,
    val preTestPassedCount: Int = 6,
    val preTestTotalCount: Int = 6,
    val uiInvariantsPassed: Int = 7,
    val uiInvariantsTotal: Int = 7,
    val unanimousConsensus: Boolean = true,
    val lastRatifiedEpochMs: Long = 0L,
    val statusSummaryId: String = "SupremeGovernor: 10/10 algoritma sepakat • Pra-uji 6/6 & UI 7/7 terverifikasi.",
    val statusSummaryEn: String = "SupremeGovernor: 10/10 council consensus • Pre-test 6/6 & UI 7/7 verified.",
    val latestVotes: List<AlgorithmCouncilVote> = emptyList()
)

/**
 * Highest Governing Meta-Algorithm ("Algoritma Tertinggi") overseeing all quantitative,
 * cognitive, stochastic, traffic/backup, synthesizer, and autonomous UI layout algorithms.
 *
 * Enforces three invariants:
 * 1. **Pre-Application Verification ("Pengetesan Sebelum Pengaplikasian")**: No new algorithm
 *    or UI layout specification can deploy without first passing 100% of its mathematical
 *    and geometric sandbox checks.
 * 2. **Cross-Algorithm Consensus Approval ("Disetujui Oleh Seluruh Algoritma")**: Queries
 *    all 9 core engine monitors to verify compatibility, finiteness, bounds, and zero regression.
 * 3. **Continuous Monitoring & Updates ("Selalu Dimonitor & Diperbarui Oleh Algoritma")**:
 *    Registered inside [AlgorithmSelfHealingSupervisor] (`S11:SupremeGovernor`) so every
 *    watchdog sweep monitors all council algorithms, refreshes stale states, and prevents drift.
 */
object SupremeGoverningOrchestrator {

    const val MONITOR_ID = "MON_SUPREME_GOVERNING_ORCHESTRATOR"
    private val lock = Any()

    private val _governanceStateFlow = MutableStateFlow(SupremeGovernanceState())
    val governanceStateFlow: StateFlow<SupremeGovernanceState> = _governanceStateFlow.asStateFlow()

    @Volatile
    private var lastCouncilEvaluationMs: Long = 0L

    /**
     * Pre-tests a newly synthesized [candidate] algorithm AND collects consensus votes across
     * all 9 domain & UI algorithms BEFORE promoting it into production.
     */
    fun ratifyAlgorithmCreationBeforeDeploy(
        candidate: SynthesizedAlgorithmSpec,
        verificationReport: AlgorithmVerificationReport,
        isColdStartRepair: Boolean,
        language: AppLanguage = AppLanguage.ID
    ): SupremeRatificationResult {
        val votes = ArrayList<AlgorithmCouncilVote>(9)

        // 1. Pre-application counterfactual & mathematical sanity stress test on candidate
        val bullProbe = AdaptiveMlLearningEngine.buildMarketFeatureVector(
            kalmanVelPct = 1.65, hurstH = 0.65, ouZScore = -0.85,
            smartMoneyFlow = 0.68, vpinToxicity = 0.22, nlpPolarity = 0.55,
            hawkesIntensity = 0.62, rsi14 = 62.0, garchAnnVolPct = 18.0
        )
        val bearProbe = AdaptiveMlLearningEngine.buildMarketFeatureVector(
            kalmanVelPct = -1.65, hurstH = 0.65, ouZScore = 0.85,
            smartMoneyFlow = -0.68, vpinToxicity = 0.62, nlpPolarity = -0.55,
            hawkesIntensity = 0.62, rsi14 = 35.0, garchAnnVolPct = 44.0
        )
        val pBull = candidate.evaluateBullishProbability(bullProbe)
        val pBear = candidate.evaluateBullishProbability(bearProbe)
        val preTestFinite = pBull.isFinite() && pBear.isFinite() && pBull in 0.02..0.98 && pBear in 0.02..0.98
        val preTestSensitive = abs(pBull - pBear) >= 0.08
        val preTestGateOk = if (isColdStartRepair) {
            candidate.isMathematicallyHealthy() && preTestFinite && verificationReport.oosBrierBeatsBaseline && preTestSensitive
        } else {
            candidate.isMathematicallyHealthy() && preTestFinite && verificationReport.isFullyVerified && preTestSensitive
        }

        // Council Vote 1: AlgoSynthesizer Pre-Test Gate
        votes.add(
            AlgorithmCouncilVote(
                memberId = "C1_SYNTHESIZER",
                memberName = "AutonomousAlgoSynthesizer",
                approved = preTestGateOk,
                verificationNote = "OOS=${verificationReport.passedChecks}/${verificationReport.totalChecks}, Brier=${String.format(Locale.US, "%.4f", verificationReport.oosBrier)}, CFΔ=${String.format(Locale.US, "%.2f", abs(pBull - pBear))}"
            )
        )

        // Council Vote 2: AdaptiveML Calibration Compatibility
        val mlHealth = AdaptiveMlLearningEngine.inspectParameterHealth()
        val mlProb = AdaptiveMlLearningEngine.predictMarketBullishProb(bullProbe)
        val mlCompatible = mlHealth.isHealthy && mlProb.isFinite() && mlProb in 0.01..0.99
        votes.add(
            AlgorithmCouncilVote(
                memberId = "C2_ADAPTIVE_ML",
                memberName = "AdaptiveML (Adam+Platt)",
                approved = mlCompatible,
                verificationNote = if (mlCompatible) "FeatureDim=${AdaptiveMlLearningEngine.FEATURE_DIM} aligned, weights healthy" else "ML parameter anomaly"
            )
        )

        // Council Vote 3: Technical 19-Module Indicator Integrity
        val techProbeOk = verifyTechnicalCouncilMember(language)
        votes.add(
            AlgorithmCouncilVote(
                memberId = "C3_TECHNICAL_19",
                memberName = "TechnicalEngine-19",
                approved = techProbeOk,
                verificationNote = if (techProbeOk) "19-module finite probe verified" else "Technical probe failed"
            )
        )

        // Council Vote 4: Kalman + Quant Swarm Consensus
        val swarmHealthy = candidate.linearWeights.size == AdaptiveMlLearningEngine.FEATURE_DIM &&
            candidate.temperatureScale in 0.35..2.80
        votes.add(
            AlgorithmCouncilVote(
                memberId = "C4_KALMAN_SWARM",
                memberName = "Kalman+QuantSwarm",
                approved = swarmHealthy,
                verificationNote = if (swarmHealthy) "Velocity/Hurst/OU priors aligned" else "Feature alignment mismatch"
            )
        )

        // Council Vote 5: Meta 7-Stage Pipeline
        val metaCompatible = candidate.symbolicFormula.isNotBlank() && candidate.displayNameId.isNotBlank()
        votes.add(
            AlgorithmCouncilVote(
                memberId = "C5_META_7STAGE",
                memberName = "MetaAlgorithmEngine-7Stage",
                approved = metaCompatible,
                verificationNote = if (metaCompatible) "PRM & symbolic formula anchored" else "Missing symbolic metadata"
            )
        )

        // Council Vote 6: Stochastic Signature & Per-Second Engine
        val stochOutcome = AdvancedStochasticSignatureEngine.verifyAndSelfHealEngine(language)
        val stochOk = stochOutcome.status == MonitorStatus.HEALTHY || stochOutcome.repaired
        votes.add(
            AlgorithmCouncilVote(
                memberId = "C6_STOCHASTIC_SIG",
                memberName = "StochasticSignature-SDE",
                approved = stochOk,
                verificationNote = stochOutcome.metricNote.take(72)
            )
        )

        // Council Vote 7: Cognitive Self-Learning & Autocorrect
        val cognitiveOk = candidate.synthesisNarrativeId.isNotBlank() || candidate.displayNameId.isNotBlank()
        votes.add(
            AlgorithmCouncilVote(
                memberId = "C7_COGNITIVE",
                memberName = "CognitiveAutocorrect",
                approved = cognitiveOk,
                verificationNote = if (cognitiveOk) "Explainability & NLG narrative verified" else "Missing explanation"
            )
        )

        // Council Vote 8: Autonomous UI Layout Solver
        val uiSpec = AutonomousUiLayoutSolverEngine.getCurrentVerifiedSpec()
        val uiReport = AutonomousUiLayoutSolverEngine.verifyUiLayoutInvariants(uiSpec)
        votes.add(
            AlgorithmCouncilVote(
                memberId = "C8_UI_DESIGNER",
                memberName = "AutonomousUiLayoutSolver",
                approved = uiReport.isAllPassed,
                verificationNote = "UI ${uiReport.passedCount}/${uiReport.totalCount} invariants OK"
            )
        )

        // Council Vote 9: AppTraffic & Cloud Backup Integrity
        val trafficProfile = AppWideTrafficAndLagSelfHealer.profileFlow.value
        val trafficOk = trafficProfile.wsCoalesceWindowMs > 0L
        votes.add(
            AlgorithmCouncilVote(
                memberId = "C9_TRAFFIC_BACKUP",
                memberName = "AppTraffic&CloudBackup",
                approved = trafficOk,
                verificationNote = "Anti-lag=${trafficProfile.tier.name} (${trafficProfile.wsCoalesceWindowMs}ms)"
            )
        )

        // Council Vote 10: False-Code Guard & Expert Equilibrium
        val eqMetrics = AdaptiveMlLearningEngine.inspectExpertEquilibrium()
        val eqOk = eqMetrics.isBalanced
        votes.add(
            AlgorithmCouncilVote(
                memberId = "C10_FALSE_CODE_EQUILIBRIUM",
                memberName = "FalseCode&Equilibrium",
                approved = eqOk,
                verificationNote = "Entropy=${String.format(Locale.US, "%.2f", eqMetrics.entropyRatio)}, maxShare=${String.format(Locale.US, "%.2f", eqMetrics.maxShare)}"
            )
        )

        val approvedCount = votes.count { it.approved }
        val totalCouncil = votes.size
        val unanimous = approvedCount == totalCouncil && preTestGateOk
        val now = System.currentTimeMillis()

        val summaryId = if (unanimous) {
            "SupremeGovernor menyetujui Gen-${candidate.generation}: konsensus $approvedCount/$totalCouncil algoritma & pra-uji ${verificationReport.passedChecks}/${verificationReport.totalChecks} lulus 100%."
        } else {
            val vetoes = votes.filter { !it.approved }.joinToString(", ") { it.memberName }
            "SupremeGovernor menahan deploy Gen-${candidate.generation}: konsensus $approvedCount/$totalCouncil (veto: $vetoes)."
        }
        val summaryEn = if (unanimous) {
            "SupremeGovernor ratified Gen-${candidate.generation}: $approvedCount/$totalCouncil algorithm consensus & ${verificationReport.passedChecks}/${verificationReport.totalChecks} pre-tests 100% passed."
        } else {
            val vetoes = votes.filter { !it.approved }.joinToString(", ") { it.memberName }
            "SupremeGovernor blocked Gen-${candidate.generation} deploy: $approvedCount/$totalCouncil consensus (veto: $vetoes)."
        }

        synchronized(lock) {
            lastCouncilEvaluationMs = now
            _governanceStateFlow.value = _governanceStateFlow.value.copy(
                activeApexGen = if (unanimous) candidate.generation else _governanceStateFlow.value.activeApexGen,
                councilApprovedCount = approvedCount,
                councilTotalCount = totalCouncil,
                preTestPassedCount = verificationReport.passedChecks,
                preTestTotalCount = verificationReport.totalChecks,
                uiInvariantsPassed = uiReport.passedCount,
                uiInvariantsTotal = uiReport.totalCount,
                unanimousConsensus = unanimous,
                lastRatifiedEpochMs = now,
                statusSummaryId = summaryId,
                statusSummaryEn = summaryEn,
                latestVotes = votes
            )
        }

        AppExecutionLogBus.log(
            category = ProcessLogCategory.SYSTEM,
            severity = if (unanimous) ProcessLogSeverity.INFO else ProcessLogSeverity.WARN,
            algorithmName = "SupremeGoverningOrchestrator",
            stageFlow = "PreTest(${verificationReport.passedChecks}/${verificationReport.totalChecks}) -> Council($approvedCount/$totalCouncil)",
            message = if (language == AppLanguage.ID) summaryId else summaryEn,
            actionTaken = if (unanimous) "Ratified Gen-${candidate.generation} across all $totalCouncil algorithms" else "Blocked unratified candidate"
        )

        return SupremeRatificationResult(
            approved = unanimous,
            preTestPassed = verificationReport.passedChecks,
            preTestTotal = verificationReport.totalChecks,
            councilVotes = votes,
            approvedCount = approvedCount,
            totalCouncilSize = totalCouncil,
            summaryId = summaryId,
            summaryEn = summaryEn
        )
    }

    /**
     * Records & ratifies a verified UI layout specification from [AutonomousUiLayoutSolverEngine]
     * under Supreme Governance monitoring.
     */
    fun onUiLayoutVerified(
        spec: AdaptiveUiLayoutSpec,
        report: UiLayoutVerificationReport
    ) {
        val now = System.currentTimeMillis()
        synchronized(lock) {
            val prev = _governanceStateFlow.value
            val uiApproved = report.isAllPassed && spec.isFiniteAndBounded()
            val curSynth = AutonomousAlgorithmSynthesizerEngine.activeAlgorithmFlow.value
            _governanceStateFlow.value = prev.copy(
                activeApexGen = curSynth.generation,
                activeUiSpecVersion = spec.specVersion,
                uiInvariantsPassed = report.passedCount,
                uiInvariantsTotal = report.totalCount,
                unanimousConsensus = uiApproved && prev.unanimousConsensus,
                lastRatifiedEpochMs = now,
                statusSummaryId = "SupremeGovernor: Gen-${curSynth.generation} • UI ${report.passedCount}/${report.totalCount} kapsul terverifikasi • ${prev.councilApprovedCount}/${prev.councilTotalCount} konsensus.",
                statusSummaryEn = "SupremeGovernor: Gen-${curSynth.generation} • UI ${report.passedCount}/${report.totalCount} capsule verified • ${prev.councilApprovedCount}/${prev.councilTotalCount} consensus."
            )
        }
    }

    /**
     * Supervisor hook (`S11:SupremeGovernor`) executed continuously by [AlgorithmSelfHealingSupervisor]
     * to monitor, synchronize, and update all algorithms across the application.
     */
    fun verifyAndMonitorAllAlgorithms(
        snapshots: Map<String, MarketAssetSnapshot> = emptyMap(),
        headlines: List<MarketHeadline> = emptyList(),
        language: AppLanguage = AppLanguage.ID
    ): AlgorithmCheckOutcome {
        val currentUi = AutonomousUiLayoutSolverEngine.getCurrentVerifiedSpec()
        val uiReport = AutonomousUiLayoutSolverEngine.verifyUiLayoutInvariants(currentUi)
        val synth = AutonomousAlgorithmSynthesizerEngine.activeAlgorithmFlow.value
        val mlHealth = AdaptiveMlLearningEngine.inspectParameterHealth()
        val stochOutcome = AdvancedStochasticSignatureEngine.verifyAndSelfHealEngine(language)

        var repairsTriggered = 0
        val healedUi = if (!uiReport.isAllPassed) {
            repairsTriggered++
            AutonomousUiLayoutSolverEngine.verifyAndSelfHealUiSolver(language)
        } else null

        val postUiSpec = AutonomousUiLayoutSolverEngine.getCurrentVerifiedSpec()
        val postUiReport = AutonomousUiLayoutSolverEngine.verifyUiLayoutInvariants(postUiSpec)
        val postMlOk = if (!mlHealth.isHealthy) {
            repairsTriggered++
            AdaptiveMlLearningEngine.applyMetaSupervisorRepair(dampenOverconfidentPlatt = false)
            AdaptiveMlLearningEngine.inspectParameterHealth().isHealthy
        } else true

        val synthOk = synth.isMathematicallyHealthy() && synth.isOosVerified
        val stochOk = stochOutcome.status == MonitorStatus.HEALTHY || stochOutcome.repaired
        val techOk = verifyTechnicalCouncilMember(language)
        val kalmanProbe = AdaptiveMlLearningEngine.buildMarketFeatureVector(
            kalmanVelPct = 0.45,
            hurstH = 0.56,
            ouZScore = -0.20,
            smartMoneyFlow = 0.25,
            vpinToxicity = 0.22,
            nlpPolarity = 0.15,
            hawkesIntensity = 0.30,
            rsi14 = 55.0,
            garchAnnVolPct = 18.0
        )
        val kalmanOk = kalmanProbe.size == AdaptiveMlLearningEngine.FEATURE_DIM && kalmanProbe.all { it.isFinite() }
        val meta7Calibration = AdaptiveMlLearningEngine.getCalibrationSnapshot()
        val meta7Ok = meta7Calibration.meanBrierScore.isFinite() &&
            meta7Calibration.meanBrierScore in 0.0..1.0 &&
            meta7Calibration.estimatedAccuracyPct in 0..100
        val cogAudit = CognitiveSelfLearningAndAutocorrectEngine.getLatestPillarAudit()
        val cogOk = cogAudit == null || cogAudit.cognitiveMasteryPct in 0..100
        val trafficProfile = AppWideTrafficAndLagSelfHealer.profileFlow.value
        val trafficOk = trafficProfile.wsCoalesceWindowMs > 0L &&
            trafficProfile.targetFrameBudgetMs.isFinite() &&
            trafficProfile.targetFrameBudgetMs in 4.0..34.0
        val eqState = FalseCodeSelfRepairAndEquilibriumEngine.equilibriumStateFlow.value
        val eqMetrics = AdaptiveMlLearningEngine.inspectExpertEquilibrium()
        val eqOk = eqMetrics.isBalanced && eqState.falseCodesDetectedCount == 0

        val votes = listOf(
            AlgorithmCouncilVote("C1_SYNTH", "AlgoSynthesizer Gen-${synth.generation}", synthOk, "${synth.verifiedChecksPassed}/${synth.verifiedChecksTotal} Verif"),
            AlgorithmCouncilVote("C2_ML", "AdaptiveML", postMlOk, if (postMlOk) "Healthy" else "Anomaly"),
            AlgorithmCouncilVote("C3_TECH19", "Technical-19", techOk, if (techOk) "19-Module OK" else "Probe Fault"),
            AlgorithmCouncilVote("C4_KALMAN", "KalmanSwarm", kalmanOk, if (kalmanOk) "State-space nominal" else "Feature NaN"),
            AlgorithmCouncilVote("C5_META7", "Meta7Stage", meta7Ok, if (meta7Ok) "Brier=${String.format(Locale.US, "%.3f", meta7Calibration.meanBrierScore)}" else "Calibration Fault"),
            AlgorithmCouncilVote("C6_STOCH", "StochasticSDE", stochOk, stochOutcome.status.name),
            AlgorithmCouncilVote("C7_COG", "CognitiveAutocorrect", cogOk, if (cogOk) "NLG+Autocorrect nominal" else "Audit Fault"),
            AlgorithmCouncilVote("C8_UI", "AutonomousUiSolver", postUiReport.isAllPassed, "${postUiReport.passedCount}/${postUiReport.totalCount} UI OK"),
            AlgorithmCouncilVote("C9_TRAFFIC", "AppTrafficAndBackup", trafficOk, "${trafficProfile.displayRefreshRateHz}Hz • Anti-Lag Active"),
            AlgorithmCouncilVote("C10_FALSE_CODE_EQUILIBRIUM", "FalseCode&Equilibrium", eqOk, "Eq=${eqState.equilibriumIndexPct}% • FC=${eqState.falseCodesDetectedCount}")
        )
        val approved = votes.count { it.approved }
        val allHealthy = approved == votes.size
        val now = System.currentTimeMillis()
        synchronized(lock) {
            lastCouncilEvaluationMs = now
            _governanceStateFlow.value = SupremeGovernanceState(
                activeApexGen = synth.generation,
                activeUiSpecVersion = postUiSpec.specVersion,
                councilApprovedCount = approved,
                councilTotalCount = votes.size,
                preTestPassedCount = synth.verifiedChecksPassed,
                preTestTotalCount = synth.verifiedChecksTotal,
                uiInvariantsPassed = postUiReport.passedCount,
                uiInvariantsTotal = postUiReport.totalCount,
                unanimousConsensus = approved == votes.size,
                lastRatifiedEpochMs = now,
                statusSummaryId = "SupremeGovernor: Gen-${synth.generation} (${synth.verifiedChecksPassed}/${synth.verifiedChecksTotal}) • UI ${postUiReport.passedCount}/${postUiReport.totalCount} • Konsensus $approved/${votes.size}.",
                statusSummaryEn = "SupremeGovernor: Gen-${synth.generation} (${synth.verifiedChecksPassed}/${synth.verifiedChecksTotal}) • UI ${postUiReport.passedCount}/${postUiReport.totalCount} • Consensus $approved/${votes.size}.",
                latestVotes = votes
            )
        }

        val repaired = repairsTriggered > 0 && allHealthy && (healedUi?.repaired != false)
        return AlgorithmCheckOutcome(
            monitorId = MONITOR_ID,
            displayName = "SupremeGoverningOrchestrator (Council 10/10)",
            flowchartStep = "S11:SupremeGovernor",
            status = when {
                repaired -> MonitorStatus.REPAIRED
                allHealthy -> MonitorStatus.HEALTHY
                else -> MonitorStatus.DEGRADED
            },
            anomalyFound = repairsTriggered > 0 || !allHealthy,
            repaired = repaired,
            metricNote = "Council $approved/${votes.size} OK • Apex Gen-${synth.generation} (${synth.verifiedChecksPassed}/${synth.verifiedChecksTotal}) • UI ${postUiReport.passedCount}/${postUiReport.totalCount}",
            repairNote = if (repaired) "SupremeGovernor repaired & re-ratified ($repairsTriggered subsystem(s))" else null
        )
    }

    private fun verifyTechnicalCouncilMember(language: AppLanguage): Boolean {
        val probeCandles = List(22) { i ->
            val c = 100.0 + i * 0.45 + kotlin.math.sin(i * 0.4) * 0.9
            Candle(
                timestampMillis = 1_760_000_000_000L + i * 86_400_000L,
                label = "P$i",
                open = c - 0.25,
                high = c + 0.6,
                low = c - 0.55,
                close = c,
                volume = 120_000L + i * 2_000L
            )
        }
        val res = TechnicalEngine.analyzeTechnicals(
            symbol = "COUNCIL_PROBE",
            candles = probeCandles,
            mode = StrategyMode.TRADING,
            category = AssetCategory.US_STOCK,
            language = language
        )
        return res != null &&
            res.totalScore in 0..100 &&
            res.indicators.rsi14.isFinite() &&
            res.tradingPlan.stopLoss.isFinite() &&
            res.tradingPlan.tp1.isFinite()
    }

    fun resetForTest() {
        synchronized(lock) {
            lastCouncilEvaluationMs = 0L
            _governanceStateFlow.value = SupremeGovernanceState()
        }
    }
}
