package com.example.domain

import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

enum class CircuitBreakerState {
    CLOSED,
    HALF_OPEN,
    OPEN
}

enum class RemediationPlaybook(
    val id: String,
    val labelId: String,
    val labelEn: String
) {
    SURGICAL_CACHE_SANITIZE(
        id = "SURGICAL_CACHE_SANITIZE",
        labelId = "Sanitasi Cache & Invarian",
        labelEn = "Surgical Cache & Invariant Sanitize"
    ),
    VIEWPORT_RESET_AND_RECOMPUTE(
        id = "VIEWPORT_RESET_AND_RECOMPUTE",
        labelId = "Reset Viewport & Rekomputasi Teknikal",
        labelEn = "Viewport Reset & Technical Recompute"
    ),
    SAFE_LINE_DEGRADE_AND_EQUILIBRIUM(
        id = "SAFE_LINE_DEGRADE_AND_EQUILIBRIUM",
        labelId = "Mode Garis Aman + Equilibrium ML",
        labelEn = "Safe Line Degrade + ML Equilibrium"
    ),
    FULL_QUARANTINE_DEEP_REBUILD(
        id = "FULL_QUARANTINE_DEEP_REBUILD",
        labelId = "Karantina Penuh & Rekonstruksi State",
        labelEn = "Full Quarantine & State Rebuild"
    )
}

data class RootCausePosterior(
    val primaryDomain: CrashFaultDomain,
    val posteriorConfidence: Double,
    val runnerUpDomain: CrashFaultDomain?,
    val matchedEvidenceTokens: List<String>
)

data class CircuitBreakerSnapshot(
    val moduleKey: String,
    val state: CircuitBreakerState,
    val cusumStatistic: Double,
    val consecutiveFaults: Int,
    val openUntilEpochMs: Long,
    val backoffMultiplier: Int
)

/**
 * Purpose-built CS & Control-Theory algorithms powering live crash interception,
 * fault-burst isolation, root-cause diagnosis, and adaptive remediation selection:
 *
 * 1. **Page's CUSUM Change-Point Detector + Circuit Breaker FSM (`CLOSED -> OPEN -> HALF_OPEN`)**:
 *    Mathematically detects abnormal fault-rate bursts per module without reacting blindly to
 *    isolated transient glitches, preventing crash-loops during rapid user interactions
 *    (e.g., rapid timeframe switching on tablets).
 * 2. **Bayesian Log-Likelihood Stack-Trace Root-Cause Classifier**:
 *    Computes normalized posterior probabilities over all [CrashFaultDomain] hypotheses from
 *    exception class, stack-frame symbols, operation tag, and message tokens.
 * 3. **Beta-Bernoulli UCB Remediation Playbook Bandit**:
 *    Selects the optimal [RemediationPlaybook] for a `(CrashFaultDomain, isBurst)` context
 *    and updates Beta `(alpha, beta)` posteriors strictly from real post-repair verification outcomes.
 */
object SelfHealDiagnosisAndCircuitBreakerAlgorithms {

    private data class ModuleCircuitRecord(
        var state: CircuitBreakerState = CircuitBreakerState.CLOSED,
        var cusumS: Double = 0.0,
        var consecutiveFaults: Int = 0,
        var lastFaultEpochMs: Long = 0L,
        var openUntilEpochMs: Long = 0L,
        var backoffLevel: Int = 0
    )

    private data class PlaybookBetaArm(
        var alpha: Double = 2.0, // Mild optimistic Beta(2, 1) prior
        var beta: Double = 1.0,
        var trials: Int = 0
    ) {
        val meanSuccess: Double get() = alpha / (alpha + beta)
    }

    private const val CUSUM_DRIFT_K = 0.35
    private const val CUSUM_THRESHOLD_H = 1.85
    private const val BASE_OPEN_WINDOW_MS = 4_500L
    private const val MAX_OPEN_WINDOW_MS = 45_000L

    private val circuitRecords = ConcurrentHashMap<String, ModuleCircuitRecord>()
    private val playbookArms = ConcurrentHashMap<String, PlaybookBetaArm>()

    private val domainTokenWeights: Map<CrashFaultDomain, Map<String, Double>> = mapOf(
        CrashFaultDomain.CANDLESTICK_CHART to mapOf(
            "candlestick" to 3.4,
            "interactivecandlestick" to 3.6,
            "nativecandlestick" to 3.5,
            "chart" to 2.4,
            "timeframe" to 2.9,
            "viewport" to 2.8,
            "ema" to 2.0,
            "canvas" to 2.2,
            "crosshair" to 2.6,
            "scrub" to 2.2,
            "sublist" to 2.1,
            "indexoutofbounds" to 1.8,
            "illegalargument" to 1.2
        ),
        CrashFaultDomain.OHLCV_CACHE to mapOf(
            "ohlcv" to 3.4,
            "candle" to 2.4,
            "room" to 2.8,
            "sqlite" to 3.0,
            "cache" to 2.3,
            "dao" to 2.6,
            "cursor" to 2.5,
            "marketdatarepository" to 2.9,
            "nan" to 1.9,
            "infinity" to 1.9
        ),
        CrashFaultDomain.TECHNICAL_ENGINE to mapOf(
            "technicalengine" to 3.6,
            "technical" to 2.6,
            "indicator" to 2.7,
            "rsi" to 2.3,
            "macd" to 2.3,
            "atr" to 2.2,
            "bollinger" to 2.4,
            "tradingplan" to 2.5,
            "arithmetic" to 1.7
        ),
        CrashFaultDomain.ML_CALIBRATION to mapOf(
            "adaptiveml" to 3.6,
            "synthesizer" to 3.2,
            "platt" to 2.9,
            "adam" to 2.6,
            "bandit" to 2.5,
            "swarm" to 2.4,
            "kalman" to 2.6,
            "brier" to 2.8,
            "comprehension" to 2.5,
            "ml" to 2.0
        ),
        CrashFaultDomain.PORTFOLIO_SYNC to mapOf(
            "portfolio" to 3.3,
            "firestore" to 3.5,
            "watchlist" to 3.0,
            "holding" to 2.8,
            "firebase" to 2.7,
            "auth" to 2.2,
            "credential" to 2.5,
            "cloudbackup" to 2.9
        ),
        CrashFaultDomain.UI_LAYOUT to mapOf(
            "compose" to 2.8,
            "layout" to 2.7,
            "layoutnode" to 3.4,
            "subcomposelayout" to 3.9,
            "intrinsic" to 3.8,
            "boxwithconstraints" to 3.6,
            "androidcomposeview" to 3.1,
            "measureandlayout" to 3.2,
            "illegalstateexception" to 1.8,
            "measure" to 2.6,
            "constraints" to 2.7,
            "recompos" to 2.6,
            "lazy" to 2.4,
            "scroll" to 2.1,
            "drawing" to 2.2,
            "windowinsets" to 2.4
        ),
        CrashFaultDomain.GENERAL_RUNTIME to mapOf(
            "nullpointer" to 1.6,
            "illegalstate" to 1.5,
            "outofmemory" to 2.2,
            "concurrentmodification" to 2.1,
            "runtimeexception" to 1.2
        )
    )

    /**
     * Bayesian Stack-Trace & Exception Root-Cause Classifier:
     * Computes log-posterior across all [CrashFaultDomain] hypotheses using normalized softmax
     * over domain-specific stack/message likelihood weights.
     */
    fun classifyRootCauseBayesian(
        throwable: Throwable,
        stackSignature: String,
        moduleHint: String?
    ): RootCausePosterior {
        val rawText = listOfNotNull(
            moduleHint,
            moduleHint, // Module hint carries strong structural prior
            throwable::class.java.name,
            throwable.message,
            stackSignature
        ).joinToString(" ").lowercase(Locale.US)

        val logScores = LinkedHashMap<CrashFaultDomain, Double>(CrashFaultDomain.entries.size)
        val matchedPerDomain = LinkedHashMap<CrashFaultDomain, MutableList<String>>()

        for (domain in CrashFaultDomain.entries) {
            var score = if (domain == CrashFaultDomain.GENERAL_RUNTIME) 0.35 else 0.0
            val matches = mutableListOf<String>()
            val lexicon = domainTokenWeights[domain].orEmpty()
            for ((token, weight) in lexicon) {
                if (rawText.contains(token)) {
                    score += weight
                    matches.add(token)
                }
            }
            if (!moduleHint.isNullOrBlank()) {
                val hintLower = moduleHint.lowercase(Locale.US)
                if (domain == CrashFaultDomain.CANDLESTICK_CHART && hintLower.contains("candlestick")) {
                    score += 2.2
                    matches.add("hint:candlestick")
                }
            }
            logScores[domain] = score
            matchedPerDomain[domain] = matches
        }

        val maxLog = logScores.values.maxOrNull() ?: 0.0
        var expSum = 0.0
        val posteriors = LinkedHashMap<CrashFaultDomain, Double>(logScores.size)
        for ((dom, ls) in logScores) {
            val e = exp((ls - maxLog).coerceIn(-12.0, 12.0))
            posteriors[dom] = e
            expSum += e
        }
        val ranked = posteriors.entries
            .map { (d, e) -> d to (e / max(expSum, 1e-9)) }
            .sortedByDescending { it.second }

        val top = ranked.first()
        val runnerUp = ranked.getOrNull(1)?.takeIf { it.second >= 0.12 }?.first
        return RootCausePosterior(
            primaryDomain = top.first,
            posteriorConfidence = top.second.coerceIn(0.0, 1.0),
            runnerUpDomain = runnerUp,
            matchedEvidenceTokens = matchedPerDomain[top.first].orEmpty().distinct().take(6)
        )
    }

    /**
     * Records a caught fault into Page's CUSUM detector and updates the module's Circuit Breaker FSM.
     *
     * CUSUM recursion:
     *   `S_t = max(0, decay * S_{t-1} + severityImpulse - k)`
     * When `S_t >= H` or `consecutiveFaults >= 2`, trips breaker to [CircuitBreakerState.OPEN]
     * with exponential backoff so staged deep recovery runs cleanly without crash loops.
     */
    fun recordFaultAndUpdateCircuitBreaker(
        moduleKey: String,
        severityWeight: Double = 1.0,
        nowEpochMs: Long = System.currentTimeMillis()
    ): CircuitBreakerSnapshot {
        val rec = circuitRecords.computeIfAbsent(moduleKey) { ModuleCircuitRecord() }
        synchronized(rec) {
            val elapsedMs = if (rec.lastFaultEpochMs > 0L) (nowEpochMs - rec.lastFaultEpochMs).coerceAtLeast(0L) else Long.MAX_VALUE
            // Exponential decay of CUSUM memory over idle time (half-life ~45s)
            val decay = if (elapsedMs == Long.MAX_VALUE) 0.0 else exp(-elapsedMs.toDouble() / 45_000.0)
            val impulse = severityWeight.coerceIn(0.5, 2.5)
            rec.cusumS = max(0.0, rec.cusumS * decay + impulse - CUSUM_DRIFT_K)
            rec.consecutiveFaults = if (elapsedMs <= 60_000L) rec.consecutiveFaults + 1 else 1
            rec.lastFaultEpochMs = nowEpochMs

            if (rec.cusumS >= CUSUM_THRESHOLD_H || rec.consecutiveFaults >= 2) {
                rec.backoffLevel = (rec.backoffLevel + 1).coerceAtMost(4)
                val openDuration = min(
                    MAX_OPEN_WINDOW_MS,
                    BASE_OPEN_WINDOW_MS * (1L shl (rec.backoffLevel - 1))
                )
                rec.state = CircuitBreakerState.OPEN
                rec.openUntilEpochMs = nowEpochMs + openDuration
            } else if (rec.state == CircuitBreakerState.HALF_OPEN) {
                // Failed probe during HALF_OPEN immediately re-opens circuit
                rec.backoffLevel = (rec.backoffLevel + 1).coerceAtMost(4)
                rec.state = CircuitBreakerState.OPEN
                rec.openUntilEpochMs = nowEpochMs + BASE_OPEN_WINDOW_MS * 2L
            }

            return CircuitBreakerSnapshot(
                moduleKey = moduleKey,
                state = rec.state,
                cusumStatistic = rec.cusumS,
                consecutiveFaults = rec.consecutiveFaults,
                openUntilEpochMs = rec.openUntilEpochMs,
                backoffMultiplier = 1 shl rec.backoffLevel.coerceAtLeast(0)
            )
        }
    }

    /**
     * Marks a verified recovery on [moduleKey], transitioning OPEN -> HALF_OPEN -> CLOSED
     * and smoothly relaxing CUSUM fault pressure.
     */
    fun recordRecoverySuccess(
        moduleKey: String,
        fullClose: Boolean = true,
        nowEpochMs: Long = System.currentTimeMillis()
    ): CircuitBreakerSnapshot {
        val rec = circuitRecords.computeIfAbsent(moduleKey) { ModuleCircuitRecord() }
        synchronized(rec) {
            rec.cusumS = (rec.cusumS * 0.25).coerceAtLeast(0.0)
            rec.consecutiveFaults = 0
            rec.backoffLevel = (rec.backoffLevel - 1).coerceAtLeast(0)
            rec.state = if (fullClose) CircuitBreakerState.CLOSED else CircuitBreakerState.HALF_OPEN
            if (fullClose) rec.openUntilEpochMs = 0L
            return CircuitBreakerSnapshot(
                moduleKey = moduleKey,
                state = rec.state,
                cusumStatistic = rec.cusumS,
                consecutiveFaults = rec.consecutiveFaults,
                openUntilEpochMs = rec.openUntilEpochMs,
                backoffMultiplier = 1 shl rec.backoffLevel
            )
        }
    }

    fun getCircuitSnapshot(
        moduleKey: String,
        nowEpochMs: Long = System.currentTimeMillis()
    ): CircuitBreakerSnapshot {
        val rec = circuitRecords[moduleKey] ?: return CircuitBreakerSnapshot(
            moduleKey = moduleKey,
            state = CircuitBreakerState.CLOSED,
            cusumStatistic = 0.0,
            consecutiveFaults = 0,
            openUntilEpochMs = 0L,
            backoffMultiplier = 1
        )
        synchronized(rec) {
            if (rec.state == CircuitBreakerState.OPEN && rec.openUntilEpochMs > 0L && nowEpochMs >= rec.openUntilEpochMs) {
                rec.state = CircuitBreakerState.HALF_OPEN
            }
            return CircuitBreakerSnapshot(
                moduleKey = moduleKey,
                state = rec.state,
                cusumStatistic = rec.cusumS,
                consecutiveFaults = rec.consecutiveFaults,
                openUntilEpochMs = rec.openUntilEpochMs,
                backoffMultiplier = 1 shl rec.backoffLevel
            )
        }
    }

    /**
     * Selects the highest-UCB [RemediationPlaybook] for `(domain, isBurstFault)` using
     * empirical Beta-Bernoulli success statistics learned from previous real repairs.
     */
    fun selectBestRemediationPlaybook(
        domain: CrashFaultDomain,
        isBurstFault: Boolean
    ): RemediationPlaybook {
        val eligible = when {
            isBurstFault && domain == CrashFaultDomain.CANDLESTICK_CHART -> listOf(
                RemediationPlaybook.SAFE_LINE_DEGRADE_AND_EQUILIBRIUM,
                RemediationPlaybook.FULL_QUARANTINE_DEEP_REBUILD,
                RemediationPlaybook.VIEWPORT_RESET_AND_RECOMPUTE
            )
            domain == CrashFaultDomain.CANDLESTICK_CHART -> listOf(
                RemediationPlaybook.VIEWPORT_RESET_AND_RECOMPUTE,
                RemediationPlaybook.SURGICAL_CACHE_SANITIZE,
                RemediationPlaybook.SAFE_LINE_DEGRADE_AND_EQUILIBRIUM
            )
            domain == CrashFaultDomain.UI_LAYOUT -> listOf(
                RemediationPlaybook.FULL_QUARANTINE_DEEP_REBUILD,
                RemediationPlaybook.SURGICAL_CACHE_SANITIZE,
                RemediationPlaybook.VIEWPORT_RESET_AND_RECOMPUTE
            )
            isBurstFault -> listOf(
                RemediationPlaybook.FULL_QUARANTINE_DEEP_REBUILD,
                RemediationPlaybook.VIEWPORT_RESET_AND_RECOMPUTE,
                RemediationPlaybook.SURGICAL_CACHE_SANITIZE
            )
            else -> listOf(
                RemediationPlaybook.SURGICAL_CACHE_SANITIZE,
                RemediationPlaybook.VIEWPORT_RESET_AND_RECOMPUTE,
                RemediationPlaybook.FULL_QUARANTINE_DEEP_REBUILD
            )
        }

        val totalTrials = eligible.sumOf { armKey(domain, it).let { k -> playbookArms[k]?.trials ?: 0 } }.coerceAtLeast(1)
        val lnTotal = ln(totalTrials.toDouble() + 1.0)
        var bestPlaybook = eligible.first()
        var bestScore = Double.NEGATIVE_INFINITY

        for ((priorityIdx, playbook) in eligible.withIndex()) {
            val arm = playbookArms.computeIfAbsent(armKey(domain, playbook)) { PlaybookBetaArm() }
            val ucb = synchronized(arm) {
                val exploration = sqrt((0.85 * lnTotal) / (arm.trials + 1.0))
                val domainPriorBonus = (eligible.size - priorityIdx) * 0.04
                arm.meanSuccess + exploration + domainPriorBonus
            }
            if (ucb > bestScore) {
                bestScore = ucb
                bestPlaybook = playbook
            }
        }
        return bestPlaybook
    }

    /**
     * Updates the Beta `(alpha, beta)` posterior of [playbook] strictly from the verified
     * post-repair health outcome (`succeeded = true/false`).
     */
    fun recordPlaybookOutcome(
        domain: CrashFaultDomain,
        playbook: RemediationPlaybook,
        succeeded: Boolean
    ) {
        val arm = playbookArms.computeIfAbsent(armKey(domain, playbook)) { PlaybookBetaArm() }
        synchronized(arm) {
            arm.trials += 1
            if (succeeded) {
                arm.alpha = (arm.alpha + 1.0).coerceAtMost(50.0)
            } else {
                arm.beta = (arm.beta + 1.25).coerceAtMost(50.0)
            }
        }
    }

    fun getPlaybookSuccessRatePct(domain: CrashFaultDomain, playbook: RemediationPlaybook): Int {
        val arm = playbookArms[armKey(domain, playbook)] ?: return 67
        return synchronized(arm) { (arm.meanSuccess * 100.0).toInt().coerceIn(5, 99) }
    }

    fun resetForTest() {
        circuitRecords.clear()
        playbookArms.clear()
    }

    private fun armKey(domain: CrashFaultDomain, playbook: RemediationPlaybook): String =
        "${domain.name}|${playbook.id}"
}
