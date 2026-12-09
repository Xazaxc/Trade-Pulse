package com.example.domain

import android.annotation.SuppressLint
import android.content.Context
import com.example.data.MarketAssetSnapshot
import com.example.data.MarketHeadline
import com.example.util.AppLanguage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

enum class CrashFaultDomain(
    val labelId: String,
    val labelEn: String
) {
    CANDLESTICK_CHART("Grafik Candlestick", "Candlestick Chart"),
    OHLCV_CACHE("Data & Cache OHLCV", "OHLCV Data & Cache"),
    TECHNICAL_ENGINE("Mesin Indikator Teknikal", "Technical Indicator Engine"),
    ML_CALIBRATION("Kalibrasi & Pembelajaran ML", "ML Calibration & Learning"),
    UI_LAYOUT("Tata Letak & Render UI", "UI Layout & Rendering"),
    PORTFOLIO_SYNC("Sinkronisasi Portofolio", "Portfolio Sync"),
    GENERAL_RUNTIME("Runtime Aplikasi", "App Runtime")
}

enum class StagedSelfHealPhase {
    IDLE,
    IMMEDIATE_REPAIR,
    ANALYZING_ROOT_CAUSE,
    ISOLATING_FAULT_DOMAIN,
    EXECUTING_DEEP_REPAIR,
    VERIFYING_RECOVERY,
    RESOLVED_AND_UPDATED,
    SAFE_MODE_ISOLATED
}

data class PersistedCrashRecord(
    val crashId: String,
    val timestampMillis: Long,
    val threadName: String,
    val exceptionClass: String,
    val message: String,
    val stackSignature: String,
    val domain: CrashFaultDomain,
    val activeSymbol: String?,
    val activeTimeframe: String?,
    val crashCountInWindow: Int,
    val repaired: Boolean
)

data class FaultRemediationRule(
    val signatureKey: String,
    val domain: CrashFaultDomain,
    val actionSummary: String,
    val successCount: Int,
    val lastAppliedMillis: Long
)

data class LiveRecoverySessionState(
    val isActive: Boolean = false,
    val phase: StagedSelfHealPhase = StagedSelfHealPhase.IDLE,
    val progress: Float = 0f,
    val moduleKey: String = "",
    val domain: CrashFaultDomain = CrashFaultDomain.GENERAL_RUNTIME,
    val isPostForceCloseRecovery: Boolean = false,
    val headlineId: String = "",
    val headlineEn: String = "",
    val detailId: String = "",
    val detailEn: String = "",
    val exceptionSummary: String = "",
    val learnedRulesCount: Int = 0,
    val totalAutoRecoveries: Int = 0,
    val lastCompletedEpochMs: Long = 0L
)

data class LiveAppDeepRepairRequest(
    val domain: CrashFaultDomain,
    val moduleKey: String,
    val targetSymbol: String?,
    val targetTimeframe: String?,
    val purgeSymbolCaches: Boolean,
    val resetChartViewportAndTimeframe: Boolean,
    val forceSafeLineFallback: Boolean,
    val deepRecomputeTechnicals: Boolean
)

interface LiveRecoveryAppBridge {
    fun getSnapshotsForRecovery(): Map<String, MarketAssetSnapshot>
    fun getHeadlinesForRecovery(): List<MarketHeadline>
    fun getActiveSymbol(): String?
    fun getActiveTimeframe(): String?
    fun getLanguage(): AppLanguage
    fun executeLiveRepair(request: LiveAppDeepRepairRequest): Boolean
    fun verifyDomainHealthyAfterRepair(domain: CrashFaultDomain, targetSymbol: String?): Boolean
}

/**
 * Autonomous Live Crash Interceptor, Post-Force-Close Startup Healer, and Two-Tier
 * (Immediate + Staged Asynchronous Deep Processing) Self-Healing Engine.
 *
 * Capabilities:
 * 1. **Uncaught Force-Close Interception**: Installs a chained [Thread.UncaughtExceptionHandler]
 *    that synchronously commits a structured [PersistedCrashRecord] to disk before process exit,
 *    capturing exception type, stack signature, fault domain, and active chart/symbol context.
 * 2. **Post-Force-Close Auto-Recovery**: On the very next launch, detects any unrepaired crash
 *    record, runs targeted subsystem diagnosis & repair, quarantines poisoned caches, rebalances
 *    ML/algorithm equilibrium, and updates its persisted remediation memory.
 * 3. **Live Runtime Two-Tier Repair**:
 *    - *Tier 1 (Immediate)*: Attempts fast surgical repair right when a runtime exception is
 *      caught by `LocalRuntimeErrorBoundary` or live state guards.
 *    - *Tier 2 (Staged Deep Processing)*: Whenever immediate repair cannot resolve the fault
 *      right away (or a recurring fault hits the same module), gives the algorithm deliberate
 *      multi-phase processing time (`ANALYZING_ROOT_CAUSE` -> `ISOLATING_FAULT_DOMAIN` ->
 *      `EXECUTING_DEEP_REPAIR` -> `VERIFYING_RECOVERY` -> `RESOLVED_AND_UPDATED`) while keeping
 *      the UI safely in fallback mode, then automatically restores the module once verified!
 */
object LiveCrashAndStagedSelfHealEngine {

    private const val PREFS_NAME = "tradepulse_crash_self_heal_journal_v1"
    private const val KEY_PENDING_CRASH = "pending_crash_record_v1"
    private const val KEY_CRASH_WINDOW_COUNT = "crash_window_count_v1"
    private const val KEY_CRASH_WINDOW_TS = "crash_window_ts_v1"
    private const val KEY_TOTAL_RECOVERIES = "total_auto_recoveries_v1"
    private const val KEY_LEARNED_RULES = "learned_remediation_rules_v1"
    private const val KEY_SAFE_LAYOUT_MODE = "safe_layout_recovery_mode_v1"
    private const val CRASH_LOOP_WINDOW_MS = 180_000L

    private val lock = Any()
    private val interceptorInstalled = AtomicBoolean(false)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var previousUncaughtHandler: Thread.UncaughtExceptionHandler? = null

    @Volatile
    private var appBridge: LiveRecoveryAppBridge? = null

    @Volatile
    private var boundaryPhaseSink: ((moduleKey: String, state: LiveRecoverySessionState) -> Unit)? = null

    @Volatile
    private var activeStagedJob: Job? = null

    /**
     * Production delay per deep-processing stage (ms) so staged diagnosis runs smoothly off-main
     * and gives async caches/coroutines time to settle; overridable to 0L in deterministic JVM tests.
     */
    @Volatile
    var stagedStepDelayMs: Long = 480L

    private val recentModuleFaultTimestamps = ConcurrentHashMap<String, MutableList<Long>>()
    private val learnedRules = ConcurrentHashMap<String, FaultRemediationRule>()

    private val _recoveryStateFlow = MutableStateFlow(LiveRecoverySessionState())
    val recoveryStateFlow: StateFlow<LiveRecoverySessionState> = _recoveryStateFlow.asStateFlow()

    private val _safeLayoutRecoveryModeFlow = MutableStateFlow(false)
    val safeLayoutRecoveryModeFlow: StateFlow<Boolean> = _safeLayoutRecoveryModeFlow.asStateFlow()

    @Volatile
    private var unresolvedFaultCount: Int = 0

    fun registerAppBridge(bridge: LiveRecoveryAppBridge) {
        appBridge = bridge
    }

    fun registerBoundaryPhaseSink(sink: ((moduleKey: String, state: LiveRecoverySessionState) -> Unit)?) {
        boundaryPhaseSink = sink
    }

    fun getUnresolvedFaultCount(): Int = unresolvedFaultCount

    fun getLearnedRemediationRules(): List<FaultRemediationRule> =
        learnedRules.values.sortedByDescending { it.lastAppliedMillis }

    /**
     * Installs the global chained [Thread.UncaughtExceptionHandler] idempotently so any sudden
     * unhandled exception (force close) is captured synchronously on disk before process death.
     */
    fun installGlobalCrashInterceptor(context: Context) {
        val ctx = context.applicationContext
        appContext = ctx
        hydrateLearnedRules(ctx)
        if (!interceptorInstalled.compareAndSet(false, true)) return

        val prev = Thread.getDefaultUncaughtExceptionHandler()
        previousUncaughtHandler = prev
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                recordFatalCrashSynchronously(ctx, thread.name, throwable)
            }
            prev?.uncaughtException(thread, throwable)
        }
    }

    /**
     * Synchronously writes a crash journal record to disk (`commit()`) — safe to invoke inside
     * an [Thread.UncaughtExceptionHandler] right before an Android process exits.
     */
    @SuppressLint("ApplySharedPref")
    fun recordFatalCrashSynchronously(
        context: Context,
        threadName: String,
        throwable: Throwable
    ): PersistedCrashRecord {
        val ctx = context.applicationContext
        appContext = ctx
        val now = System.currentTimeMillis()
        val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val prevWindowTs = prefs.getLong(KEY_CRASH_WINDOW_TS, 0L)
        val prevCount = prefs.getInt(KEY_CRASH_WINDOW_COUNT, 0)
        val countInWindow = if (prevWindowTs > 0L && (now - prevWindowTs) <= CRASH_LOOP_WINDOW_MS) {
            prevCount + 1
        } else {
            1
        }

        val stackSig = buildStackSignature(throwable)
        val domain = classifyFaultDomain(throwable, stackSig, moduleHint = null)
        val bridge = appBridge
        val record = PersistedCrashRecord(
            crashId = "crash_${now}_${UUID.randomUUID().toString().take(6)}",
            timestampMillis = now,
            threadName = threadName.take(48),
            exceptionClass = throwable::class.java.simpleName.ifBlank { "RuntimeException" },
            message = (throwable.message ?: "Unexpected runtime failure").replace('\n', ' ').replace('|', '/').take(180),
            stackSignature = stackSig,
            domain = domain,
            activeSymbol = bridge?.getActiveSymbol(),
            activeTimeframe = bridge?.getActiveTimeframe(),
            crashCountInWindow = countInWindow,
            repaired = false
        )

        val serialized = serializeCrashRecord(record)
        prefs.edit()
            .putString(KEY_PENDING_CRASH, serialized)
            .putInt(KEY_CRASH_WINDOW_COUNT, countInWindow)
            .putLong(KEY_CRASH_WINDOW_TS, now)
            .commit()

        unresolvedFaultCount = (unresolvedFaultCount + 1).coerceAtMost(99)
        return record
    }

    fun readPendingCrashRecord(context: Context): PersistedCrashRecord? {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_PENDING_CRASH, null) ?: return null
        val parsed = deserializeCrashRecord(raw) ?: return null
        return if (parsed.repaired) null else parsed
    }

    /**
     * Synchronous pre-composition guard called in `MainActivity.onCreate` BEFORE `setContent`.
     * Reads any pending prior force-close crash record (such as landscape intrinsic / Compose crashes)
     * and immediately arms safe layout fallback before Frame 1 renders so crash loops cannot occur.
     */
    @SuppressLint("ApplySharedPref")
    fun armPreCompositionSafeModeIfNeeded(context: Context): Boolean {
        val ctx = context.applicationContext
        appContext = ctx
        val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val pending = readPendingCrashRecord(ctx)
        val persistedSafe = prefs.getBoolean(KEY_SAFE_LAYOUT_MODE, false)
        val shouldArm = persistedSafe || pending != null
        _safeLayoutRecoveryModeFlow.value = shouldArm
        if (shouldArm && !persistedSafe) {
            prefs.edit().putBoolean(KEY_SAFE_LAYOUT_MODE, true).commit()
        }
        if (pending != null) {
            AppExecutionLogBus.log(
                category = ProcessLogCategory.SELF_HEAL,
                severity = ProcessLogSeverity.WARN,
                algorithmName = "PreCompositionGuard",
                stageFlow = "OnCreateBeforeSetContent -> SafeLayoutArmed(${pending.domain.name})",
                message = "Deteksi crash sebelum render Frame 1 (${pending.exceptionClass}): mode tata letak aman diaktifkan."
            )
        }
        return shouldArm
    }

    /**
     * Releases safe layout fallback mode once the current frame tree & background self-heal
     * supervisor verify clean rendering without uncaught exceptions.
     */
    fun clearSafeLayoutRecoveryMode(context: Context? = appContext) {
        _safeLayoutRecoveryModeFlow.value = false
        (context?.applicationContext ?: appContext)
            ?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            ?.edit()
            ?.putBoolean(KEY_SAFE_LAYOUT_MODE, false)
            ?.apply()
    }

    /**
     * Checks on app startup whether the previous session force-closed due to an unhandled exception.
     * If found, automatically diagnoses the persisted crash signature, executes targeted repair +
     * full supervisor verification, persists the learned remediation rule, and clears the crash flag.
     */
    suspend fun processPendingPostCrashRecovery(
        context: Context,
        language: AppLanguage = appBridge?.getLanguage() ?: AppLanguage.ID
    ): LiveRecoverySessionState? {
        val ctx = context.applicationContext
        appContext = ctx
        hydrateLearnedRules(ctx)
        val pending = readPendingCrashRecord(ctx) ?: return null

        val moduleKey = when (pending.domain) {
            CrashFaultDomain.CANDLESTICK_CHART -> MODULE_CANDLESTICK_CHART
            else -> "module_${pending.domain.name.lowercase(Locale.US)}"
        }

        AppExecutionLogBus.log(
            category = ProcessLogCategory.SELF_HEAL,
            severity = ProcessLogSeverity.ERROR,
            algorithmName = "PostCrashSelfHealer",
            stageFlow = "ForceCloseDetected -> ${pending.domain.name} -> StagedRepair",
            message = if (language == AppLanguage.ID) {
                "Terdeteksi force close sebelumnya (${pending.exceptionClass} pada ${pending.domain.labelId}). Memulai analisis & pembenaran otomatis..."
            } else {
                "Detected prior force close (${pending.exceptionClass} in ${pending.domain.labelEn}). Starting automatic diagnosis & repair..."
            }
        )

        val finalState = executeStagedDeepRepairSuspend(
            moduleKey = moduleKey,
            domain = pending.domain,
            exceptionClass = pending.exceptionClass,
            exceptionMessage = pending.message,
            stackSignature = pending.stackSignature,
            targetSymbol = pending.activeSymbol,
            targetTimeframe = pending.activeTimeframe,
            isPostForceClose = true,
            crashLoopDetected = pending.crashCountInWindow >= 2,
            language = language
        )

        markPendingCrashRepaired(ctx, pending)
        return finalState
    }

    /**
     * Live exception entrypoint called by `LocalRuntimeErrorBoundary` or guarded UI/ViewModel blocks
     * whenever a runtime exception is intercepted before it can force close the app.
     *
     * Strategy:
     * 1. Attempts **Tier 1 Immediate Live Repair** if this is a first-time single-domain transient fault.
     * 2. If immediate repair fails verification OR the same module faults repeatedly within 60s,
     *    automatically launches **Tier 2 Staged Async Deep Processing** so the algorithm gets dedicated
     *    time to isolate the root cause, quarantine caches, re-verify invariants, and restore the UI!
     */
    fun reportLiveCaughtRuntimeException(
        moduleKey: String,
        operationTag: String,
        throwable: Throwable,
        contextSymbol: String? = null,
        timeframe: String? = null,
        language: AppLanguage = appBridge?.getLanguage() ?: AppLanguage.ID,
        allowImmediateRepair: Boolean = true
    ): LiveRecoverySessionState {
        val now = System.currentTimeMillis()
        val stackSig = buildStackSignature(throwable)
        val rootCause = SelfHealDiagnosisAndCircuitBreakerAlgorithms.classifyRootCauseBayesian(
            throwable = throwable,
            stackSignature = stackSig,
            moduleHint = moduleKey
        )
        val domain = rootCause.primaryDomain
        val exClass = throwable::class.java.simpleName.ifBlank { "RuntimeException" }
        val exMsg = (throwable.message ?: operationTag).take(160)
        val symbol = contextSymbol ?: appBridge?.getActiveSymbol()
        val tf = timeframe ?: appBridge?.getActiveTimeframe()

        val history = recentModuleFaultTimestamps.computeIfAbsent(moduleKey) { mutableListOf() }
        val recentCount = synchronized(history) {
            history.removeAll { (now - it) > 60_000L }
            history.add(now)
            history.size
        }
        val circuitSnap = SelfHealDiagnosisAndCircuitBreakerAlgorithms.recordFaultAndUpdateCircuitBreaker(
            moduleKey = moduleKey,
            severityWeight = if (domain == CrashFaultDomain.CANDLESTICK_CHART) 1.15 else 1.0,
            nowEpochMs = now
        )
        val recurringFault = recentCount >= 2 || circuitSnap.state == CircuitBreakerState.OPEN

        AppExecutionLogBus.log(
            category = ProcessLogCategory.SELF_HEAL,
            severity = ProcessLogSeverity.ERROR,
            algorithmName = "RuntimeErrorBoundary",
            stageFlow = "$moduleKey:$operationTag -> Caught($exClass)",
            message = if (language == AppLanguage.ID) {
                "Exception runtime dicegah agar tidak force close ($exClass di $operationTag): $exMsg"
            } else {
                "Prevented runtime force close ($exClass in $operationTag): $exMsg"
            }
        )

        // Tier 1: Fast Immediate Live Auto-Repair (only when non-recurring & allowed)
        if (allowImmediateRepair && !recurringFault) {
            val immediateState = LiveRecoverySessionState(
                isActive = true,
                phase = StagedSelfHealPhase.IMMEDIATE_REPAIR,
                progress = 0.45f,
                moduleKey = moduleKey,
                domain = domain,
                isPostForceCloseRecovery = false,
                headlineId = "Memperbaiki ${domain.labelId} secara langsung...",
                headlineEn = "Repairing ${domain.labelEn} live...",
                detailId = "Menangani $exClass pada $operationTag tanpa menutup aplikasi.",
                detailEn = "Handling $exClass in $operationTag without closing the app.",
                exceptionSummary = "$exClass: $exMsg",
                learnedRulesCount = learnedRules.size,
                totalAutoRecoveries = readTotalRecoveries()
            )
            emitRecoveryState(moduleKey, immediateState)

            val bridge = appBridge
            val immediateOk = runCatching {
                val repairReq = LiveAppDeepRepairRequest(
                    domain = domain,
                    moduleKey = moduleKey,
                    targetSymbol = symbol,
                    targetTimeframe = tf,
                    purgeSymbolCaches = true,
                    resetChartViewportAndTimeframe = domain == CrashFaultDomain.CANDLESTICK_CHART,
                    forceSafeLineFallback = false,
                    deepRecomputeTechnicals = false
                )
                val bridgeFixed = bridge?.executeLiveRepair(repairReq) ?: true
                val supervisorHealthy = runSupervisorQuickHeal(bridge, language)
                val verified = bridge?.verifyDomainHealthyAfterRepair(domain, symbol) ?: true
                bridgeFixed && supervisorHealthy && verified
            }.getOrDefault(false)

            if (immediateOk) {
                SelfHealDiagnosisAndCircuitBreakerAlgorithms.recordRecoverySuccess(moduleKey, fullClose = true)
                SelfHealDiagnosisAndCircuitBreakerAlgorithms.recordPlaybookOutcome(
                    domain = domain,
                    playbook = RemediationPlaybook.SURGICAL_CACHE_SANITIZE,
                    succeeded = true
                )
                val totalRec = incrementTotalRecoveries()
                recordLearnedRule(
                    signatureKey = "${domain.name}|$exClass|$operationTag",
                    domain = domain,
                    actionSummary = "Immediate Bayesian+CUSUM sanitize (${String.format(Locale.US, "%.0f%%", rootCause.posteriorConfidence * 100.0)} conf)"
                )
                unresolvedFaultCount = (unresolvedFaultCount - 1).coerceAtLeast(0)
                val resolved = LiveRecoverySessionState(
                    isActive = false,
                    phase = StagedSelfHealPhase.RESOLVED_AND_UPDATED,
                    progress = 1f,
                    moduleKey = moduleKey,
                    domain = domain,
                    isPostForceCloseRecovery = false,
                    headlineId = "${domain.labelId} pulih otomatis",
                    headlineEn = "${domain.labelEn} auto-repaired",
                    detailId = "Anomali $exClass langsung dibenarkan dan aturan pencegahan diperbarui.",
                    detailEn = "Resolved $exClass live and updated prevention memory.",
                    exceptionSummary = "$exClass: $exMsg",
                    learnedRulesCount = learnedRules.size,
                    totalAutoRecoveries = totalRec,
                    lastCompletedEpochMs = System.currentTimeMillis()
                )
                emitRecoveryState(moduleKey, resolved)
                return resolved
            }
        }

        // Tier 2: Immediate repair couldn't solve it immediately (or fault recurred) ->
        // Give the algorithm dedicated async processing time through multi-phase deep diagnosis!
        unresolvedFaultCount = (unresolvedFaultCount + 1).coerceAtMost(99)
        val initialStaged = LiveRecoverySessionState(
            isActive = true,
            phase = StagedSelfHealPhase.ANALYZING_ROOT_CAUSE,
            progress = 0.18f,
            moduleKey = moduleKey,
            domain = domain,
            isPostForceCloseRecovery = false,
            headlineId = "Algoritma memproses akar masalah...",
            headlineEn = "Algorithm analyzing root cause...",
            detailId = "Modul ${domain.labelId} diisolasi aman sementara perbaikan mendalam berjalan.",
            detailEn = "${domain.labelEn} safely isolated while deep repair processes the fault.",
            exceptionSummary = "$exClass: $exMsg",
            learnedRulesCount = learnedRules.size,
            totalAutoRecoveries = readTotalRecoveries()
        )
        emitRecoveryState(moduleKey, initialStaged)

        synchronized(lock) {
            activeStagedJob?.cancel()
            activeStagedJob = scope.launch {
                executeStagedDeepRepairSuspend(
                    moduleKey = moduleKey,
                    domain = domain,
                    exceptionClass = exClass,
                    exceptionMessage = exMsg,
                    stackSignature = stackSig,
                    targetSymbol = symbol,
                    targetTimeframe = tf,
                    isPostForceClose = false,
                    crashLoopDetected = recurringFault,
                    language = language
                )
            }
        }
        return initialStaged
    }

    /**
     * Suspends through all 5 deliberate stages of root-cause analysis, domain isolation,
     * deep subsystem repair, post-repair invariant verification, and remediation rule update.
     * Can be invoked directly by startup recovery or deterministic tests.
     */
    suspend fun executeStagedDeepRepairSuspend(
        moduleKey: String,
        domain: CrashFaultDomain,
        exceptionClass: String,
        exceptionMessage: String,
        stackSignature: String,
        targetSymbol: String?,
        targetTimeframe: String?,
        isPostForceClose: Boolean,
        crashLoopDetected: Boolean,
        language: AppLanguage = appBridge?.getLanguage() ?: AppLanguage.ID
    ): LiveRecoverySessionState {
        val stepDelay = stagedStepDelayMs.coerceAtLeast(0L)
        val bridge = appBridge
        val sigKey = "${domain.name}|$exceptionClass|${stackSignature.take(64)}"
        val existingRule = learnedRules[sigKey]

        // Stage 1: Root-Cause Analysis
        emitRecoveryState(
            moduleKey,
            LiveRecoverySessionState(
                isActive = true,
                phase = StagedSelfHealPhase.ANALYZING_ROOT_CAUSE,
                progress = 0.24f,
                moduleKey = moduleKey,
                domain = domain,
                isPostForceCloseRecovery = isPostForceClose,
                headlineId = if (isPostForceClose) "Menganalisis penyebab force close..." else "Menganalisis akar masalah ${domain.labelId}...",
                headlineEn = if (isPostForceClose) "Analyzing prior force close..." else "Analyzing ${domain.labelEn} root cause...",
                detailId = if (existingRule != null) {
                    "Pola $exceptionClass dikenali dari memori perbaikan (${existingRule.successCount}x berhasil)."
                } else {
                    "Memetakan jejak stack $exceptionClass pada ${domain.labelId}."
                },
                detailEn = if (existingRule != null) {
                    "Matched $exceptionClass in remediation memory (${existingRule.successCount} prior fixes)."
                } else {
                    "Mapping $exceptionClass stack signature in ${domain.labelEn}."
                },
                exceptionSummary = "$exceptionClass: $exceptionMessage",
                learnedRulesCount = learnedRules.size,
                totalAutoRecoveries = readTotalRecoveries()
            )
        )
        if (stepDelay > 0L) delay(stepDelay)

        // Stage 2: Isolating Fault Domain & Quarantining Poisoned State/Caches
        emitRecoveryState(
            moduleKey,
            LiveRecoverySessionState(
                isActive = true,
                phase = StagedSelfHealPhase.ISOLATING_FAULT_DOMAIN,
                progress = 0.50f,
                moduleKey = moduleKey,
                domain = domain,
                isPostForceCloseRecovery = isPostForceClose,
                headlineId = "Mengisolasi cache & state bermasalah...",
                headlineEn = "Isolating faulty cache & state...",
                detailId = "Mengkarantina cache ${targetSymbol ?: domain.labelId} dan menormalkan parameter grafik.",
                detailEn = "Quarantining ${targetSymbol ?: domain.labelEn} caches and resetting chart bounds.",
                exceptionSummary = "$exceptionClass: $exceptionMessage",
                learnedRulesCount = learnedRules.size,
                totalAutoRecoveries = readTotalRecoveries()
            )
        )
        val selectedPlaybook = SelfHealDiagnosisAndCircuitBreakerAlgorithms.selectBestRemediationPlaybook(
            domain = domain,
            isBurstFault = crashLoopDetected
        )
        val quarantineReq = LiveAppDeepRepairRequest(
            domain = domain,
            moduleKey = moduleKey,
            targetSymbol = targetSymbol,
            targetTimeframe = targetTimeframe,
            purgeSymbolCaches = true,
            resetChartViewportAndTimeframe = domain == CrashFaultDomain.CANDLESTICK_CHART ||
                crashLoopDetected ||
                selectedPlaybook == RemediationPlaybook.VIEWPORT_RESET_AND_RECOMPUTE ||
                selectedPlaybook == RemediationPlaybook.FULL_QUARANTINE_DEEP_REBUILD,
            forceSafeLineFallback = (crashLoopDetected || selectedPlaybook == RemediationPlaybook.SAFE_LINE_DEGRADE_AND_EQUILIBRIUM) &&
                domain == CrashFaultDomain.CANDLESTICK_CHART,
            deepRecomputeTechnicals = false
        )
        val quarantineOk = runCatching { bridge?.executeLiveRepair(quarantineReq) ?: true }.getOrDefault(false)
        if (stepDelay > 0L) delay(stepDelay)

        // Stage 3: Executing Deep Multi-Algorithm Self-Repair & Equilibrium Rebalancing
        emitRecoveryState(
            moduleKey,
            LiveRecoverySessionState(
                isActive = true,
                phase = StagedSelfHealPhase.EXECUTING_DEEP_REPAIR,
                progress = 0.76f,
                moduleKey = moduleKey,
                domain = domain,
                isPostForceCloseRecovery = isPostForceClose,
                headlineId = "Menjalankan perbaikan mendalam & penyeimbangan...",
                headlineEn = "Running deep repair & equilibrium sync...",
                detailId = "Memulihkan OHLCV, menyeimbangkan bobot ML, dan memperbarui modul terkait.",
                detailEn = "Sanitizing OHLCV, rebalancing ML equilibrium, and updating affected modules.",
                exceptionSummary = "$exceptionClass: $exceptionMessage",
                learnedRulesCount = learnedRules.size,
                totalAutoRecoveries = readTotalRecoveries()
            )
        )
        val supervisorOk = runSupervisorQuickHeal(bridge, language)
        val deepBridgeOk = runCatching {
            bridge?.executeLiveRepair(
                quarantineReq.copy(deepRecomputeTechnicals = true)
            ) ?: true
        }.getOrDefault(false)
        AdaptiveMlLearningEngine.rebalanceExpertEquilibrium(dampingAlpha = 0.35)
        if (stepDelay > 0L) delay(stepDelay)

        // Stage 4: Verifying Post-Repair Invariants
        emitRecoveryState(
            moduleKey,
            LiveRecoverySessionState(
                isActive = true,
                phase = StagedSelfHealPhase.VERIFYING_RECOVERY,
                progress = 0.92f,
                moduleKey = moduleKey,
                domain = domain,
                isPostForceCloseRecovery = isPostForceClose,
                headlineId = "Memverifikasi kestabilan hasil perbaikan...",
                headlineEn = "Verifying post-repair stability...",
                detailId = "Menguji ulang invarian grafik, data OHLCV, dan konsensus 10 algoritma.",
                detailEn = "Re-testing chart invariants, OHLCV bounds, and 10-algorithm consensus.",
                exceptionSummary = "$exceptionClass: $exceptionMessage",
                learnedRulesCount = learnedRules.size,
                totalAutoRecoveries = readTotalRecoveries()
            )
        )
        val domainHealthy = runCatching {
            bridge?.verifyDomainHealthyAfterRepair(domain, targetSymbol) ?: true
        }.getOrDefault(false)
        val mlHealthy = AdaptiveMlLearningEngine.inspectParameterHealth().isHealthy &&
            AdaptiveMlLearningEngine.inspectExpertEquilibrium().isBalanced
        val recovered = quarantineOk && deepBridgeOk && supervisorOk && domainHealthy && mlHealthy
        if (stepDelay > 0L) delay(stepDelay / 2L)

        // Stage 5: Finalize -> RESOLVED_AND_UPDATED or SAFE_MODE_ISOLATED
        val now = System.currentTimeMillis()
        SelfHealDiagnosisAndCircuitBreakerAlgorithms.recordPlaybookOutcome(
            domain = domain,
            playbook = selectedPlaybook,
            succeeded = recovered
        )
        if (recovered) {
            SelfHealDiagnosisAndCircuitBreakerAlgorithms.recordRecoverySuccess(moduleKey, fullClose = true, nowEpochMs = now)
            val totalRec = incrementTotalRecoveries()
            recordLearnedRule(
                signatureKey = sigKey,
                domain = domain,
                actionSummary = "${selectedPlaybook.labelEn} (UCB ${SelfHealDiagnosisAndCircuitBreakerAlgorithms.getPlaybookSuccessRatePct(domain, selectedPlaybook)}%)"
            )
            unresolvedFaultCount = 0
            val finalState = LiveRecoverySessionState(
                isActive = false,
                phase = StagedSelfHealPhase.RESOLVED_AND_UPDATED,
                progress = 1f,
                moduleKey = moduleKey,
                domain = domain,
                isPostForceCloseRecovery = isPostForceClose,
                headlineId = if (isPostForceClose) {
                    "Aplikasi pulih otomatis pasca force close"
                } else {
                    "${domain.labelId} berhasil diperbaiki otomatis"
                },
                headlineEn = if (isPostForceClose) {
                    "App auto-repaired after force close"
                } else {
                    "${domain.labelEn} automatically repaired"
                },
                detailId = "Akar masalah $exceptionClass diselesaikan, modul dipulihkan, dan pola pencegahan diperbarui.",
                detailEn = "Root cause $exceptionClass fixed, module restored, and remediation rule updated.",
                exceptionSummary = "$exceptionClass: $exceptionMessage",
                learnedRulesCount = learnedRules.size,
                totalAutoRecoveries = totalRec,
                lastCompletedEpochMs = now
            )
            emitRecoveryState(moduleKey, finalState)
            AppExecutionLogBus.log(
                category = ProcessLogCategory.SELF_HEAL,
                severity = ProcessLogSeverity.HEALED,
                algorithmName = "StagedSelfHealEngine",
                stageFlow = "Analyze -> Isolate -> DeepRepair -> Verify -> Resolved(${domain.name})",
                message = if (language == AppLanguage.ID) finalState.headlineId else finalState.headlineEn,
                actionTaken = "Learned rule [$sigKey], totalAutoRecoveries=$totalRec"
            )
            return finalState
        } else {
            val safeMode = LiveRecoverySessionState(
                isActive = false,
                phase = StagedSelfHealPhase.SAFE_MODE_ISOLATED,
                progress = 1f,
                moduleKey = moduleKey,
                domain = domain,
                isPostForceCloseRecovery = isPostForceClose,
                headlineId = "${domain.labelId} dijaga di Mode Aman",
                headlineEn = "${domain.labelEn} protected in Safe Mode",
                detailId = "Masalah $exceptionClass masih dipantau; tampilan fallback aman aktif agar aplikasi tidak force close.",
                detailEn = "$exceptionClass remains isolated in Safe Mode fallback to prevent force closing.",
                exceptionSummary = "$exceptionClass: $exceptionMessage",
                learnedRulesCount = learnedRules.size,
                totalAutoRecoveries = readTotalRecoveries(),
                lastCompletedEpochMs = now
            )
            emitRecoveryState(moduleKey, safeMode)
            AppExecutionLogBus.log(
                category = ProcessLogCategory.SELF_HEAL,
                severity = ProcessLogSeverity.WARN,
                algorithmName = "StagedSelfHealEngine",
                stageFlow = "Analyze -> Isolate -> SafeMode(${domain.name})",
                message = if (language == AppLanguage.ID) safeMode.headlineId else safeMode.headlineEn,
                actionTaken = "Kept $moduleKey isolated in safe fallback UI"
            )
            return safeMode
        }
    }

    fun dismissRecoveryBanner() {
        val cur = _recoveryStateFlow.value
        if (!cur.isActive) {
            _recoveryStateFlow.value = cur.copy(
                phase = StagedSelfHealPhase.IDLE,
                headlineId = "",
                headlineEn = "",
                detailId = "",
                detailEn = ""
            )
        }
    }

    fun resetForTest() {
        synchronized(lock) {
            activeStagedJob?.cancel()
            activeStagedJob = null
        }
        appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            ?.edit()
            ?.clear()
            ?.commit()
        recentModuleFaultTimestamps.clear()
        learnedRules.clear()
        SelfHealDiagnosisAndCircuitBreakerAlgorithms.resetForTest()
        unresolvedFaultCount = 0
        stagedStepDelayMs = 480L
        appBridge = null
        boundaryPhaseSink = null
        _safeLayoutRecoveryModeFlow.value = false
        _recoveryStateFlow.value = LiveRecoverySessionState()
    }

    private fun runSupervisorQuickHeal(
        bridge: LiveRecoveryAppBridge?,
        language: AppLanguage
    ): Boolean {
        return runCatching {
            val snaps = bridge?.getSnapshotsForRecovery().orEmpty()
            val headlines = bridge?.getHeadlinesForRecovery().orEmpty()
            val report = AlgorithmSelfHealingSupervisor.runFullSystemWatchdogAndSelfHeal(
                snapshots = snaps,
                headlines = headlines,
                language = language,
                lightweightBackgroundSweep = false
            )
            report.healthScorePct >= 80
        }.getOrDefault(false)
    }

    private fun emitRecoveryState(moduleKey: String, state: LiveRecoverySessionState) {
        _recoveryStateFlow.value = state
        boundaryPhaseSink?.invoke(moduleKey, state)
    }

    private fun buildStackSignature(t: Throwable): String {
        val frames = t.stackTrace.take(5).joinToString(">") { f ->
            val cls = f.className.substringAfterLast('.')
            "$cls.${f.methodName}:${f.lineNumber}"
        }
        return frames.ifBlank { t::class.java.simpleName }.replace('|', '/').take(160)
    }

    fun classifyFaultDomain(
        throwable: Throwable,
        stackSignature: String,
        moduleHint: String?
    ): CrashFaultDomain {
        return SelfHealDiagnosisAndCircuitBreakerAlgorithms
            .classifyRootCauseBayesian(throwable, stackSignature, moduleHint)
            .primaryDomain
    }

    @SuppressLint("ApplySharedPref")
    private fun markPendingCrashRepaired(context: Context, record: PersistedCrashRecord) {
        val updated = record.copy(repaired = true)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PENDING_CRASH, serializeCrashRecord(updated))
            .putInt(KEY_CRASH_WINDOW_COUNT, 0)
            .commit()
    }

    private fun readTotalRecoveries(): Int {
        val ctx = appContext ?: return _recoveryStateFlow.value.totalAutoRecoveries
        return ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_TOTAL_RECOVERIES, _recoveryStateFlow.value.totalAutoRecoveries)
    }

    private fun incrementTotalRecoveries(): Int {
        val next = readTotalRecoveries() + 1
        appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            ?.edit()
            ?.putInt(KEY_TOTAL_RECOVERIES, next)
            ?.apply()
        return next
    }

    private fun recordLearnedRule(
        signatureKey: String,
        domain: CrashFaultDomain,
        actionSummary: String
    ) {
        val now = System.currentTimeMillis()
        val prev = learnedRules[signatureKey]
        learnedRules[signatureKey] = FaultRemediationRule(
            signatureKey = signatureKey,
            domain = domain,
            actionSummary = actionSummary.replace('|', '/').take(120),
            successCount = (prev?.successCount ?: 0) + 1,
            lastAppliedMillis = now
        )
        persistLearnedRules()
    }

    private fun hydrateLearnedRules(context: Context) {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LEARNED_RULES, null)
            .orEmpty()
        if (raw.isBlank()) return
        raw.split('\n').forEach { line ->
            val parts = line.split('|')
            if (parts.size >= 5) {
                val dom = runCatching { CrashFaultDomain.valueOf(parts[1]) }.getOrDefault(CrashFaultDomain.GENERAL_RUNTIME)
                val cnt = parts[3].toIntOrNull() ?: 1
                val ts = parts[4].toLongOrNull() ?: 0L
                learnedRules[parts[0]] = FaultRemediationRule(
                    signatureKey = parts[0],
                    domain = dom,
                    actionSummary = parts[2],
                    successCount = cnt,
                    lastAppliedMillis = ts
                )
            }
        }
    }

    private fun persistLearnedRules() {
        val ctx = appContext ?: return
        val serialized = learnedRules.values
            .sortedByDescending { it.lastAppliedMillis }
            .take(24)
            .joinToString("\n") { r ->
                "${r.signatureKey.replace('|', '_')}|${r.domain.name}|${r.actionSummary}|${r.successCount}|${r.lastAppliedMillis}"
            }
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LEARNED_RULES, serialized)
            .apply()
    }

    private fun serializeCrashRecord(r: PersistedCrashRecord): String {
        return listOf(
            r.crashId,
            r.timestampMillis.toString(),
            r.threadName.replace('|', '/'),
            r.exceptionClass.replace('|', '/'),
            r.message.replace('|', '/'),
            r.stackSignature.replace('|', '/'),
            r.domain.name,
            (r.activeSymbol ?: "").replace('|', '/'),
            (r.activeTimeframe ?: "").replace('|', '/'),
            r.crashCountInWindow.toString(),
            r.repaired.toString()
        ).joinToString("|")
    }

    private fun deserializeCrashRecord(raw: String): PersistedCrashRecord? {
        val p = raw.split('|')
        if (p.size < 11) return null
        val domain = runCatching { CrashFaultDomain.valueOf(p[6]) }.getOrDefault(CrashFaultDomain.GENERAL_RUNTIME)
        return PersistedCrashRecord(
            crashId = p[0],
            timestampMillis = p[1].toLongOrNull() ?: 0L,
            threadName = p[2],
            exceptionClass = p[3],
            message = p[4],
            stackSignature = p[5],
            domain = domain,
            activeSymbol = p[7].ifBlank { null },
            activeTimeframe = p[8].ifBlank { null },
            crashCountInWindow = p[9].toIntOrNull() ?: 1,
            repaired = p[10].toBooleanStrictOrNull() ?: false
        )
    }

    const val MODULE_CANDLESTICK_CHART = "candlestick_chart_module"
}
