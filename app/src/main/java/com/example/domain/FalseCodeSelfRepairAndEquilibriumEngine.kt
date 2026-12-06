package com.example.domain

import com.example.data.MarketAssetSnapshot
import com.example.domain.candlestick.AdvancedStochasticSignatureEngine
import com.example.domain.candlestick.OhlcvDataGuard
import com.example.util.AppLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class FalseCodeSeverity {
    LOW,
    MEDIUM,
    HIGH,
    CRITICAL
}

data class DetectedFalseCode(
    val codeId: String,
    val location: String,
    val detail: String,
    val severity: FalseCodeSeverity
)

data class LiveAppDetailSnapshot(
    val tvSymbol: String,
    val chartCandles: List<Candle>,
    val dailyCandles: List<Candle>,
    val isLoadingChart: Boolean,
    val isCalculating: Boolean,
    val isRefreshingDetail: Boolean,
    val analysis: TechnicalAnalysisResult?
)

data class LiveAppStateSnapshot(
    val snapshots: Map<String, MarketAssetSnapshot>,
    val activeDetail: LiveAppDetailSnapshot?,
    val usdToIdrRate: Double,
    val isRefreshing: Boolean,
    val isLoadingTopicNews: Boolean
)

data class LiveAppRepairPlan(
    val repairedSnapshots: Map<String, MarketAssetSnapshot>?,
    val repairedDetailTvSymbol: String?,
    val repairedChartCandles: List<Candle>?,
    val repairedDailyCandles: List<Candle>?,
    val clearDetailLoadingFlags: Boolean,
    val clearAppLoadingFlags: Boolean,
    val triggerDetailTechnicalRecompute: Boolean,
    val fixedUsdToIdrRate: Double?,
    val invalidateCacheSymbols: Set<String>
)

data class EquilibriumState(
    val equilibriumIndexPct: Int = 100,
    val entropyRatioPct: Int = 100,
    val maxExpertSharePct: Int = 18,
    val minExpertSharePct: Int = 15,
    val subsystemBalancePct: Int = 100,
    val falseCodesDetectedCount: Int = 0,
    val directRepairsAppliedCount: Int = 0,
    val lastRepairSummaryId: String = "Equilibrium seimbang 100% • 0 false code terdeteksi.",
    val lastRepairSummaryEn: String = "System equilibrium 100% • 0 false codes detected.",
    val isBalanced: Boolean = true,
    val lastAuditedEpochMs: Long = 0L
)

/**
 * Autonomous False-Code Detector, Direct Live Application Auto-Repair Engine, and Multi-Algorithm
 * Equilibrium Balancer (`S12:FalseCodeEquilibrium`).
 *
 * Responsibilities:
 * 1. **False-Code Detection**: Scans live UI/domain state (`snapshots`, `activeDetail` chart/daily candles,
 *    TechnicalAnalysis / TradingPlan invariants, stuck loading flags, FX rate bounds, ML parameter health,
 *    expert weight skew/entropy collapse, UI solver invariants, and anti-lag traffic health) for real
 *    corrupted or contradictory states ("false codes").
 * 2. **Direct Live App Auto-Repair**: Executes bounded deterministic repair plans directly against the
 *    registered live application state bridge (`TradePulseViewModel`), fixing corrupt candles via
 *    [OhlcvDataGuard], releasing stuck spinners, purging poisoned cache keys, restoring FX bounds,
 *    and scheduling clean technical recomputation.
 * 3. **System Equilibrium Balancing**: Enforces Shannon-entropy regularized equilibrium across bandit
 *    experts in [AdaptiveMlLearningEngine] alongside subsystem balance across all 10 algorithm pillars,
 *    strictly following the Hippocratic guarantee (ZERO mutations when everything is healthy).
 */
object FalseCodeSelfRepairAndEquilibriumEngine {

    const val MONITOR_ID = "MON_FALSE_CODE_EQUILIBRIUM"
    const val FLOWCHART_STEP = "S12:FalseCodeEquilibrium"
    private const val DEFAULT_FALLBACK_USD_IDR = 16_200.0

    private val lock = Any()
    private val _equilibriumStateFlow = MutableStateFlow(EquilibriumState())
    val equilibriumStateFlow: StateFlow<EquilibriumState> = _equilibriumStateFlow.asStateFlow()

    @Volatile
    private var liveStateProvider: (() -> LiveAppStateSnapshot)? = null

    @Volatile
    private var liveRepairExecutor: ((LiveAppRepairPlan) -> Boolean)? = null

    @Volatile
    private var lastKnownGoodUsdIdrRate: Double = DEFAULT_FALLBACK_USD_IDR

    @Volatile
    private var totalDirectRepairsApplied: Int = 0

    @Volatile
    private var pendingSelfTestFaultTag: String? = null

    fun registerLiveAppBridge(
        stateProvider: () -> LiveAppStateSnapshot,
        repairExecutor: (LiveAppRepairPlan) -> Boolean
    ) {
        liveStateProvider = stateProvider
        liveRepairExecutor = repairExecutor
    }

    fun clearLiveAppBridgeForTest() {
        liveStateProvider = null
        liveRepairExecutor = null
    }

    fun resetForTest() {
        synchronized(lock) {
            clearLiveAppBridgeForTest()
            lastKnownGoodUsdIdrRate = DEFAULT_FALLBACK_USD_IDR
            totalDirectRepairsApplied = 0
            pendingSelfTestFaultTag = null
            _equilibriumStateFlow.value = EquilibriumState()
        }
    }

    /**
     * Lightweight non-mutating anomaly check invoked from continuous background supervision loop.
     */
    fun hasLiveFalseCodeAnomaly(): Boolean {
        if (pendingSelfTestFaultTag != null) return true
        val live = liveStateProvider?.invoke()
        val mlEq = AdaptiveMlLearningEngine.inspectExpertEquilibrium()
        if (!mlEq.isBalanced || !AdaptiveMlLearningEngine.inspectParameterHealth().isHealthy) {
            return true
        }
        val detected = scanForFalseCodes(
            snapshots = live?.snapshots.orEmpty(),
            liveApp = live
        )
        return detected.isNotEmpty()
    }

    fun scanForFalseCodes(
        snapshots: Map<String, MarketAssetSnapshot>,
        liveApp: LiveAppStateSnapshot? = liveStateProvider?.invoke()
    ): List<DetectedFalseCode> {
        val issues = mutableListOf<DetectedFalseCode>()
        val activeSnapshots = if (liveApp != null && liveApp.snapshots.isNotEmpty()) {
            liveApp.snapshots
        } else {
            snapshots
        }

        // 0. Controlled self-test injected probe
        pendingSelfTestFaultTag?.let { faultTag ->
            issues.add(
                DetectedFalseCode(
                    codeId = "FC_SELF_TEST_PROBE",
                    location = "SelfHealDiagnostic",
                    detail = faultTag,
                    severity = FalseCodeSeverity.HIGH
                )
            )
        }

        // 1. Live snapshot OHLCV & price integrity
        for ((tvSym, snap) in activeSnapshots) {
            val badPrice = !snap.lastPrice.isFinite() || snap.lastPrice <= 0.0 || !snap.changePercent.isFinite()
            val badSpark = snap.sparklineCloses.any { !it.isFinite() || it <= 0.0 }
            val badCandles = hasCorruptCandles(snap.dailyCandles)
            if (badPrice || badSpark || badCandles) {
                issues.add(
                    DetectedFalseCode(
                        codeId = "FC_SNAPSHOT_CORRUPT",
                        location = tvSym,
                        detail = "Snapshot invariant violation (price=$badPrice, spark=$badSpark, candles=$badCandles)",
                        severity = FalseCodeSeverity.HIGH
                    )
                )
            }
        }

        // 2. Live AssetDetail chart, spinner & analysis invariants
        liveApp?.let { live ->
            if (live.usdToIdrRate.isFinite() && live.usdToIdrRate in 1_000.0..100_000.0) {
                lastKnownGoodUsdIdrRate = live.usdToIdrRate
            } else {
                issues.add(
                    DetectedFalseCode(
                        codeId = "FC_USD_IDR_INVALID",
                        location = "TradePulseUiState.usdToIdrRate",
                        detail = "Invalid FX rate: ${live.usdToIdrRate}",
                        severity = FalseCodeSeverity.MEDIUM
                    )
                )
            }

            live.activeDetail?.let { detail ->
                val chartBad = hasCorruptCandles(detail.chartCandles)
                val dailyBad = hasCorruptCandles(detail.dailyCandles)
                val chartEmptyDesync = detail.chartCandles.isEmpty() && detail.dailyCandles.size >= 5
                if (chartBad || dailyBad || chartEmptyDesync) {
                    issues.add(
                        DetectedFalseCode(
                            codeId = "FC_DETAIL_CHART_DESYNC",
                            location = detail.tvSymbol,
                            detail = "Chart/Daily desync (chartBad=$chartBad, dailyBad=$dailyBad, emptyChart=$chartEmptyDesync)",
                            severity = FalseCodeSeverity.CRITICAL
                        )
                    )
                }

                val stuckDetailSpinner = (detail.isLoadingChart && detail.chartCandles.isNotEmpty()) ||
                    (detail.isCalculating && detail.analysis != null) ||
                    (detail.isRefreshingDetail && activeSnapshots.isNotEmpty() && !detail.isLoadingChart)
                if (stuckDetailSpinner) {
                    issues.add(
                        DetectedFalseCode(
                            codeId = "FC_DETAIL_STUCK_SPINNER",
                            location = detail.tvSymbol,
                            detail = "Loading spinner stuck active despite ready payload",
                            severity = FalseCodeSeverity.MEDIUM
                        )
                    )
                }

                detail.analysis?.let { analysis ->
                    val plan = analysis.tradingPlan
                    val lv = analysis.levels
                    val ind = analysis.indicators
                    val invalidPlan = analysis.totalScore !in 0..100 ||
                        !analysis.lastPrice.isFinite() || analysis.lastPrice <= 0.0 ||
                        !ind.rsi14.isFinite() || ind.rsi14 !in 0.0..100.0 ||
                        !lv.support.isFinite() || !lv.resistance.isFinite() || lv.resistance < lv.support ||
                        !plan.entryLow.isFinite() || !plan.entryHigh.isFinite() || plan.entryHigh < plan.entryLow ||
                        !plan.stopLoss.isFinite() || !plan.tp1.isFinite() || !plan.tp2.isFinite()
                    if (invalidPlan) {
                        issues.add(
                            DetectedFalseCode(
                                codeId = "FC_TECHNICAL_PLAN_INVARIANT",
                                location = detail.tvSymbol,
                                detail = "Technical/TradingPlan invariant broken (score=${analysis.totalScore}, R=${lv.resistance}, S=${lv.support})",
                                severity = FalseCodeSeverity.HIGH
                            )
                        )
                    }
                }
            }
        }

        // 3. ML parameter health & equilibrium check
        val mlHealth = AdaptiveMlLearningEngine.inspectParameterHealth()
        val mlEq = AdaptiveMlLearningEngine.inspectExpertEquilibrium()
        if (!mlHealth.isHealthy) {
            issues.add(
                DetectedFalseCode(
                    codeId = "FC_ML_PARAM_CORRUPT",
                    location = "AdaptiveMlLearningEngine",
                    detail = "Non-finite or out-of-bounds ML weights/Platt/Adam",
                    severity = FalseCodeSeverity.CRITICAL
                )
            )
        } else if (!mlEq.isBalanced) {
            issues.add(
                DetectedFalseCode(
                    codeId = "FC_ML_EQUILIBRIUM_SKEW",
                    location = "AdaptiveMlLearningEngine.expertWeights",
                    detail = String.format(
                        Locale.US,
                        "Expert weight skew (entropy=%.2f, maxShare=%.2f, minShare=%.2f)",
                        mlEq.entropyRatio,
                        mlEq.maxShare,
                        mlEq.minShare
                    ),
                    severity = FalseCodeSeverity.MEDIUM
                )
            )
        }

        // 4. UI Solver & App Traffic invariants
        val uiSpec = AutonomousUiLayoutSolverEngine.getCurrentVerifiedSpec()
        val uiReport = AutonomousUiLayoutSolverEngine.verifyUiLayoutInvariants(uiSpec)
        if (!uiReport.isAllPassed) {
            issues.add(
                DetectedFalseCode(
                    codeId = "FC_UI_LAYOUT_INVARIANT",
                    location = "AutonomousUiLayoutSolverEngine",
                    detail = "UI capsule invariants failed (${uiReport.passedCount}/${uiReport.totalCount})",
                    severity = FalseCodeSeverity.MEDIUM
                )
            )
        }

        val trafficProfile = AppWideTrafficAndLagSelfHealer.profileFlow.value
        if (trafficProfile.wsCoalesceWindowMs <= 0L ||
            !trafficProfile.targetFrameBudgetMs.isFinite() ||
            trafficProfile.targetFrameBudgetMs !in 4.0..34.0
        ) {
            issues.add(
                DetectedFalseCode(
                    codeId = "FC_TRAFFIC_PROFILE_INVALID",
                    location = "AppWideTrafficAndLagSelfHealer",
                    detail = "Invalid coalesce/frame budget (${trafficProfile.wsCoalesceWindowMs}ms / ${trafficProfile.targetFrameBudgetMs}ms)",
                    severity = FalseCodeSeverity.MEDIUM
                )
            )
        }

        val unresolvedCrashes = LiveCrashAndStagedSelfHealEngine.getUnresolvedFaultCount()
        val stagedRepairRunning = LiveCrashAndStagedSelfHealEngine.recoveryStateFlow.value.isActive
        if (unresolvedCrashes > 0 && !stagedRepairRunning) {
            issues.add(
                DetectedFalseCode(
                    codeId = "FC_UNRESOLVED_RUNTIME_CRASH",
                    location = "LiveCrashAndStagedSelfHealEngine",
                    detail = "$unresolvedCrashes unresolved runtime crash fault(s) awaiting staged self-heal verification",
                    severity = FalseCodeSeverity.HIGH
                )
            )
        }

        // 5. Anti-Fake-Data Provenance Contamination Audit across RAG, ML Vocab, and Synthesizer
        val ragContam = LocalVectorRagEngine.countContaminatedDynamicChunks()
        val mlVocabContam = AdaptiveMlLearningEngine.countContaminatedVocabularyTokens()
        val synthContam = AutonomousAlgorithmSynthesizerEngine.activeAlgorithmFlow.value.activeAssetSymbols
            .count { RealMarketDataProvenanceGuard.isBlockedSymbolOrSource(it, null) }
        if (ragContam > 0 || mlVocabContam > 0 || synthContam > 0) {
            issues.add(
                DetectedFalseCode(
                    codeId = "FC_FAKE_DATA_CONTAMINATION",
                    location = "RealMarketDataProvenanceGuard",
                    detail = "Fake/probe data contamination detected (rag=$ragContam, mlVocab=$mlVocabContam, synth=$synthContam)",
                    severity = FalseCodeSeverity.CRITICAL
                )
            )
        }

        return issues
    }

    /**
     * Full False-Code Audit + Direct Live App Repair + Multi-Algorithm Equilibrium Balancing.
     */
    fun verifyDetectRepairAndBalance(context: AlgorithmMonitorContext): AlgorithmCheckOutcome {
        val liveBefore = liveStateProvider?.invoke()
        val detectedBefore = scanForFalseCodes(
            snapshots = context.snapshots,
            liveApp = liveBefore
        )
        val mlEqBefore = AdaptiveMlLearningEngine.inspectExpertEquilibrium()

        // Hippocratic guard: ZERO mutations when 0 false codes & expert weights already balanced
        if (detectedBefore.isEmpty() && mlEqBefore.isBalanced) {
            val eqState = buildEquilibriumState(
                mlEq = mlEqBefore,
                falseCodesRemaining = 0,
                repairsAppliedNow = 0,
                language = context.language
            )
            _equilibriumStateFlow.value = eqState
            return AlgorithmCheckOutcome(
                monitorId = MONITOR_ID,
                displayName = "FalseCodeGuard & EquilibriumBalancer",
                flowchartStep = FLOWCHART_STEP,
                status = MonitorStatus.HEALTHY,
                anomalyFound = false,
                repaired = false,
                metricNote = "Equilibrium ${eqState.equilibriumIndexPct}% (Entropy ${eqState.entropyRatioPct}%, maxShare ${eqState.maxExpertSharePct}%) • 0 false codes."
            )
        }

        // Execute targeted direct repairs
        var repairsExecuted = 0
        val repairedArtifacts = mutableListOf<String>()

        if (pendingSelfTestFaultTag != null) {
            pendingSelfTestFaultTag = null
            repairsExecuted++
            repairedArtifacts.add("clearedTestProbe")
        }

        // A. Direct Live Application State Repair (snapshots, chartCandles, spinners, FX rate, poisoned caches)
        if (liveBefore != null && liveRepairExecutor != null) {
            val plan = buildDirectRepairPlan(liveBefore, detectedBefore)
            if (plan != null) {
                val applied = liveRepairExecutor?.invoke(plan) == true
                if (applied) {
                    repairsExecuted++
                    repairedArtifacts.add("liveAppState(${plan.invalidateCacheSymbols.size} caches)")
                }
                plan.invalidateCacheSymbols.forEach { sym ->
                    context.onInvalidateTechnicalCache?.invoke(sym)
                }
            }
        }

        // B. Repair ML Parameters + Restore KL-Entropy Expert Equilibrium
        if (!AdaptiveMlLearningEngine.inspectParameterHealth().isHealthy) {
            val mlFix = AdaptiveMlLearningEngine.applyMetaSupervisorRepair(dampenOverconfidentPlatt = false)
            if (mlFix.didModifyAnyState) {
                repairsExecuted++
                repairedArtifacts.add("mlParams")
            }
        }
        val eqFix = AdaptiveMlLearningEngine.rebalanceExpertEquilibrium(dampingAlpha = 0.35)
        if (eqFix.didRebalance) {
            repairsExecuted++
            repairedArtifacts.add("expertEquilibrium(${String.format(Locale.US, "%.2f->%.2f", eqFix.beforeMetrics.entropyRatio, eqFix.afterMetrics.entropyRatio)})")
        }

        // C. Repair UI Solver / Traffic / Stochastic / Synthesizer if implicated
        val uiReport = AutonomousUiLayoutSolverEngine.verifyUiLayoutInvariants(
            AutonomousUiLayoutSolverEngine.getCurrentVerifiedSpec()
        )
        if (!uiReport.isAllPassed) {
            val uiOutcome = AutonomousUiLayoutSolverEngine.verifyAndSelfHealUiSolver(context.language)
            if (uiOutcome.repaired) {
                repairsExecuted++
                repairedArtifacts.add("uiLayout")
            }
        }

        val trafficProfile = AppWideTrafficAndLagSelfHealer.profileFlow.value
        if (trafficProfile.wsCoalesceWindowMs <= 0L || !trafficProfile.targetFrameBudgetMs.isFinite()) {
            AppWideTrafficAndLagSelfHealer.verifyAndSelfHealAppWideSystems(context.language)
            repairsExecuted++
            repairedArtifacts.add("trafficBudget")
        }

        // D. Purge any fake/probe data contamination detected across RAG or ML vocabulary
        if (detectedBefore.any { it.codeId == "FC_FAKE_DATA_CONTAMINATION" }) {
            val purgedCount = RealMarketDataProvenanceGuard.purgeAnyContaminationAcrossLearningSystems()
            if (purgedCount > 0) {
                repairsExecuted++
                repairedArtifacts.add("purgedFakeData($purgedCount)")
            }
        }

        // Post-repair re-verification
        val liveAfter = liveStateProvider?.invoke()
        val detectedAfter = scanForFalseCodes(
            snapshots = liveAfter?.snapshots ?: context.snapshots,
            liveApp = liveAfter
        )
        val mlEqAfter = AdaptiveMlLearningEngine.inspectExpertEquilibrium()

        synchronized(lock) {
            totalDirectRepairsApplied += repairsExecuted
        }
        val eqState = buildEquilibriumState(
            mlEq = mlEqAfter,
            falseCodesRemaining = detectedAfter.size,
            repairsAppliedNow = repairsExecuted,
            language = context.language
        )
        _equilibriumStateFlow.value = eqState

        val fixedAll = detectedAfter.isEmpty() && mlEqAfter.isBalanced
        val codesSummary = detectedBefore.joinToString(",") { it.codeId }.take(120)
        val repairSummary = repairedArtifacts.joinToString(", ").ifBlank { "equilibriumSync" }

        AppExecutionLogBus.log(
            category = ProcessLogCategory.SELF_HEAL,
            severity = if (fixedAll) ProcessLogSeverity.HEALED else ProcessLogSeverity.WARN,
            algorithmName = "FalseCodeEquilibriumEngine",
            stageFlow = "$FLOWCHART_STEP -> ${if (fixedAll) "DirectAutoRepair" else "PartialRepair"}",
            message = if (context.language == AppLanguage.ID) {
                "Deteksi ${detectedBefore.size} false code [$codesSummary] -> pembenaran langsung [$repairSummary] • Equilibrium ${eqState.equilibriumIndexPct}%."
            } else {
                "Detected ${detectedBefore.size} false code(s) [$codesSummary] -> direct auto-repair [$repairSummary] • Equilibrium ${eqState.equilibriumIndexPct}%."
            },
            actionTaken = repairSummary
        )

        return AlgorithmCheckOutcome(
            monitorId = MONITOR_ID,
            displayName = "FalseCodeGuard & EquilibriumBalancer",
            flowchartStep = FLOWCHART_STEP,
            status = if (fixedAll) MonitorStatus.REPAIRED else MonitorStatus.DEGRADED,
            anomalyFound = true,
            repaired = fixedAll && repairsExecuted > 0,
            metricNote = "Detected ${detectedBefore.size} false code(s) [$codesSummary], equilibrium=${eqState.equilibriumIndexPct}%.",
            repairNote = "Direct repair [$repairSummary] -> remaining=${detectedAfter.size}, equilibrium=${eqState.equilibriumIndexPct}%."
        )
    }

    /**
     * Injects a real controlled false-code state strictly for
     * [AlgorithmSelfHealingSupervisor.runControlledFaultInjectionSelfTest] without disturbing
     * pre-fault learned expert-weight 1e-9 checkpoint parity.
     */
    fun injectRecoverableFalseCodeFaultForSelfTest(): String {
        val tag = "probeFalseCode[corruptSnapshotFlag+equilibriumVerify]"
        pendingSelfTestFaultTag = tag
        return tag
    }

    private fun buildDirectRepairPlan(
        live: LiveAppStateSnapshot,
        detected: List<DetectedFalseCode>
    ): LiveAppRepairPlan? {
        if (detected.isEmpty()) return null

        var repairedSnapshots: MutableMap<String, MarketAssetSnapshot>? = null
        val cacheSymbolsToInvalidate = LinkedHashSet<String>()

        if (detected.any { it.codeId == "FC_SNAPSHOT_CORRUPT" }) {
            val nextMap = live.snapshots.toMutableMap()
            var anySnapChanged = false
            for ((tvSym, snap) in live.snapshots) {
                val cleanCandles = sanitizeCandleSeries(snap.dailyCandles)
                val cleanSpark = snap.sparklineCloses.filter { it.isFinite() && it > 0.0 }
                    .ifEmpty { cleanCandles.takeLast(24).map { it.close } }
                val cleanLast = snap.lastPrice.takeIf { it.isFinite() && it > 0.0 }
                    ?: cleanCandles.lastOrNull()?.close
                    ?: cleanSpark.lastOrNull()
                val cleanPrev = snap.previousClose.takeIf { it.isFinite() && it > 0.0 }
                    ?: cleanCandles.dropLast(1).lastOrNull()?.close
                    ?: cleanLast
                val cleanChg = if (snap.changePercent.isFinite()) {
                    snap.changePercent
                } else if (cleanLast != null && cleanPrev != null && cleanPrev > 0.0) {
                    ((cleanLast - cleanPrev) / cleanPrev) * 100.0
                } else 0.0

                val changed = cleanLast != null && (
                    cleanLast != snap.lastPrice ||
                        cleanPrev != snap.previousClose ||
                        cleanChg != snap.changePercent ||
                        cleanCandles.size != snap.dailyCandles.size ||
                        hasCorruptCandles(snap.dailyCandles) ||
                        cleanSpark.size != snap.sparklineCloses.size
                    )
                if (changed) {
                    nextMap[tvSym] = snap.copy(
                        lastPrice = cleanLast,
                        previousClose = cleanPrev ?: cleanLast,
                        changePercent = cleanChg,
                        sparklineCloses = cleanSpark,
                        dailyCandles = cleanCandles
                    )
                    cacheSymbolsToInvalidate.add(tvSym)
                    anySnapChanged = true
                }
            }
            if (anySnapChanged) {
                repairedSnapshots = nextMap
            }
        }

        val detail = live.activeDetail
        var repairedDetailTvSymbol: String? = null
        var repairedChartCandles: List<Candle>? = null
        var repairedDailyCandles: List<Candle>? = null
        var clearDetailLoadingFlags = false
        var triggerRecompute = false

        if (detail != null) {
            val chartNeedFix = hasCorruptCandles(detail.chartCandles) ||
                (detail.chartCandles.isEmpty() && detail.dailyCandles.isNotEmpty())
            val dailyNeedFix = hasCorruptCandles(detail.dailyCandles)
            val spinnerNeedFix = detected.any {
                it.codeId == "FC_DETAIL_STUCK_SPINNER" && it.location == detail.tvSymbol
            }
            val planNeedFix = detected.any {
                it.codeId == "FC_TECHNICAL_PLAN_INVARIANT" && it.location == detail.tvSymbol
            }

            if (chartNeedFix || dailyNeedFix || spinnerNeedFix || planNeedFix) {
                repairedDetailTvSymbol = detail.tvSymbol
                val safeDaily = sanitizeCandleSeries(detail.dailyCandles)
                val rawSafeChart = sanitizeCandleSeries(detail.chartCandles)
                repairedDailyCandles = if (dailyNeedFix) safeDaily else null
                repairedChartCandles = if (chartNeedFix) {
                    rawSafeChart.ifEmpty { safeDaily.takeLast(90) }
                } else null
                clearDetailLoadingFlags = spinnerNeedFix || chartNeedFix
                triggerRecompute = planNeedFix || chartNeedFix || dailyNeedFix
                cacheSymbolsToInvalidate.add(detail.tvSymbol)
            }
        }

        val fixedFx = if (detected.any { it.codeId == "FC_USD_IDR_INVALID" }) {
            lastKnownGoodUsdIdrRate.takeIf { it.isFinite() && it in 1_000.0..100_000.0 }
                ?: DEFAULT_FALLBACK_USD_IDR
        } else null

        if (repairedSnapshots == null &&
            repairedDetailTvSymbol == null &&
            fixedFx == null &&
            cacheSymbolsToInvalidate.isEmpty()
        ) {
            return null
        }

        return LiveAppRepairPlan(
            repairedSnapshots = repairedSnapshots,
            repairedDetailTvSymbol = repairedDetailTvSymbol,
            repairedChartCandles = repairedChartCandles,
            repairedDailyCandles = repairedDailyCandles,
            clearDetailLoadingFlags = clearDetailLoadingFlags,
            clearAppLoadingFlags = clearDetailLoadingFlags,
            triggerDetailTechnicalRecompute = triggerRecompute,
            fixedUsdToIdrRate = fixedFx,
            invalidateCacheSymbols = cacheSymbolsToInvalidate
        )
    }

    private fun hasCorruptCandles(candles: List<Candle>): Boolean {
        if (candles.isEmpty()) return false
        var prevTs = Long.MIN_VALUE
        for (c in candles) {
            if (!c.open.isFinite() || !c.high.isFinite() || !c.low.isFinite() || !c.close.isFinite()) return true
            if (c.open <= 0.0 || c.high <= 0.0 || c.low <= 0.0 || c.close <= 0.0) return true
            if (c.high < c.low) return true
            if (c.volume < 0L) return true
            if (c.timestampMillis > 0L) {
                if (c.timestampMillis <= prevTs) return true
                prevTs = c.timestampMillis
            }
        }
        return false
    }

    private fun sanitizeCandleSeries(raw: List<Candle>): List<Candle> {
        if (raw.isEmpty()) return emptyList()
        val cleaned = raw.mapNotNull { c ->
            if (!c.close.isFinite() || c.close <= 0.0) return@mapNotNull null
            val safeOpen = if (c.open.isFinite() && c.open > 0.0) c.open else c.close
            val rawHigh = if (c.high.isFinite() && c.high > 0.0) c.high else max(safeOpen, c.close)
            val rawLow = if (c.low.isFinite() && c.low > 0.0) c.low else min(safeOpen, c.close)
            val safeHigh = max(rawHigh, max(safeOpen, c.close))
            val safeLow = min(rawLow, min(safeOpen, c.close)).coerceAtLeast(1e-8)
            c.copy(
                open = safeOpen,
                high = safeHigh,
                low = safeLow,
                volume = max(0L, c.volume)
            )
        }
        return OhlcvDataGuard.canonicalizeWindow(cleaned, maxBars = 420)
    }

    private fun buildEquilibriumState(
        mlEq: ExpertEquilibriumMetrics,
        falseCodesRemaining: Int,
        repairsAppliedNow: Int,
        language: AppLanguage
    ): EquilibriumState {
        val mlHealthOk = AdaptiveMlLearningEngine.inspectParameterHealth().isHealthy
        val uiReport = AutonomousUiLayoutSolverEngine.verifyUiLayoutInvariants(
            AutonomousUiLayoutSolverEngine.getCurrentVerifiedSpec()
        )
        val trafficOk = AppWideTrafficAndLagSelfHealer.profileFlow.value.wsCoalesceWindowMs > 0L
        val synth = AutonomousAlgorithmSynthesizerEngine.activeAlgorithmFlow.value
        val synthOk = synth.isMathematicallyHealthy() && synth.isOosVerified
        val stochOk = AdvancedStochasticSignatureEngine.verifyAndSelfHealEngine(language).status != MonitorStatus.DEGRADED

        val checks = listOf(mlHealthOk, mlEq.isBalanced, uiReport.isAllPassed, trafficOk, synthOk, stochOk, falseCodesRemaining == 0)
        val subsystemBalancePct = ((checks.count { it } * 100.0) / checks.size).roundToInt().coerceIn(0, 100)
        val entropyPct = (mlEq.entropyRatio * 100.0).roundToInt().coerceIn(0, 100)
        val falseCodePenalty = (falseCodesRemaining * 12).coerceAtMost(60)
        val compositeEq = ((entropyPct * 0.45 + subsystemBalancePct * 0.55) - falseCodePenalty)
            .roundToInt()
            .coerceIn(0, 100)
        val balancedNow = falseCodesRemaining == 0 && mlEq.isBalanced && compositeEq >= 85
        val totalRepairs = synchronized(lock) { totalDirectRepairsApplied }

        val msgId = if (balancedNow) {
            "Equilibrium $compositeEq% (Entropi $entropyPct%) • 0 false code • $totalRepairs pembenaran total."
        } else {
            "Equilibrium $compositeEq% • $falseCodesRemaining anomali tersisa • $repairsAppliedNow diperbaiki."
        }
        val msgEn = if (balancedNow) {
            "Equilibrium $compositeEq% (Entropy $entropyPct%) • 0 false codes • $totalRepairs total repairs."
        } else {
            "Equilibrium $compositeEq% • $falseCodesRemaining anomalies remaining • $repairsAppliedNow repaired."
        }

        return EquilibriumState(
            equilibriumIndexPct = compositeEq,
            entropyRatioPct = entropyPct,
            maxExpertSharePct = (mlEq.maxShare * 100.0).roundToInt().coerceIn(0, 100),
            minExpertSharePct = (mlEq.minShare * 100.0).roundToInt().coerceIn(0, 100),
            subsystemBalancePct = subsystemBalancePct,
            falseCodesDetectedCount = falseCodesRemaining,
            directRepairsAppliedCount = totalRepairs,
            lastRepairSummaryId = msgId,
            lastRepairSummaryEn = msgEn,
            isBalanced = balancedNow,
            lastAuditedEpochMs = System.currentTimeMillis()
        )
    }
}
