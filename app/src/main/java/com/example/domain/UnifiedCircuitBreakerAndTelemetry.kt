package com.example.domain

import java.util.concurrent.ConcurrentHashMap

/**
 * Pilar 7 — Consolidated Lightweight Circuit Breaker & Telemetry.
 *
 * Replaces overlapping governance/self-healing layers with one predictable,
 * low-overhead state machine (`CLOSED` -> `OPEN` -> `HALF_OPEN`) that records
 * real latency/errors without swallowing genuine application bugs.
 */
enum class CircuitBreakerStatus {
    CLOSED,
    OPEN,
    HALF_OPEN
}

data class ModuleCircuitSnapshot(
    val moduleId: String,
    val status: CircuitBreakerStatus,
    val consecutiveFailures: Int,
    val totalExecutions: Long,
    val lastLatencyMs: Long,
    val lastErrorSummary: String? = null,
    val openUntilEpochMs: Long = 0L
)

object UnifiedCircuitBreakerAndTelemetry {

    private const val DEFAULT_FAILURE_THRESHOLD = 3
    private const val DEFAULT_OPEN_COOLDOWN_MS = 30_000L

    private val states = ConcurrentHashMap<String, ModuleCircuitSnapshot>()

    fun snapshot(moduleId: String): ModuleCircuitSnapshot {
        return states[moduleId] ?: ModuleCircuitSnapshot(
            moduleId = moduleId,
            status = CircuitBreakerStatus.CLOSED,
            consecutiveFailures = 0,
            totalExecutions = 0L,
            lastLatencyMs = 0L
        )
    }

    fun allSnapshots(): Map<String, ModuleCircuitSnapshot> = states.toMap()

    fun canExecute(moduleId: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        val cur = states[moduleId] ?: return true
        return when (cur.status) {
            CircuitBreakerStatus.CLOSED, CircuitBreakerStatus.HALF_OPEN -> true
            CircuitBreakerStatus.OPEN -> {
                if (nowMs >= cur.openUntilEpochMs) {
                    states[moduleId] = cur.copy(status = CircuitBreakerStatus.HALF_OPEN)
                    true
                } else {
                    false
                }
            }
        }
    }

    fun recordSuccess(moduleId: String, latencyMs: Long) {
        states.compute(moduleId) { _, prev ->
            val base = prev ?: ModuleCircuitSnapshot(moduleId, CircuitBreakerStatus.CLOSED, 0, 0L, 0L)
            base.copy(
                status = CircuitBreakerStatus.CLOSED,
                consecutiveFailures = 0,
                totalExecutions = base.totalExecutions + 1L,
                lastLatencyMs = latencyMs.coerceAtLeast(0L),
                lastErrorSummary = null,
                openUntilEpochMs = 0L
            )
        }
    }

    fun recordFailure(
        moduleId: String,
        error: Throwable,
        latencyMs: Long = 0L,
        failureThreshold: Int = DEFAULT_FAILURE_THRESHOLD,
        openCooldownMs: Long = DEFAULT_OPEN_COOLDOWN_MS,
        nowMs: Long = System.currentTimeMillis()
    ) {
        states.compute(moduleId) { _, prev ->
            val base = prev ?: ModuleCircuitSnapshot(moduleId, CircuitBreakerStatus.CLOSED, 0, 0L, 0L)
            val nextFails = base.consecutiveFailures + 1
            val tripOpen = nextFails >= failureThreshold
            base.copy(
                status = if (tripOpen) CircuitBreakerStatus.OPEN else base.status,
                consecutiveFailures = nextFails,
                totalExecutions = base.totalExecutions + 1L,
                lastLatencyMs = latencyMs.coerceAtLeast(0L),
                lastErrorSummary = "${error::class.java.simpleName}: ${error.message.orEmpty().take(120)}",
                openUntilEpochMs = if (tripOpen) nowMs + openCooldownMs else base.openUntilEpochMs
            )
        }
    }

    /**
     * Executes [block] with latency & fault telemetry without swallowing real exceptions.
     */
    inline fun <T> observe(moduleId: String, block: () -> T): T {
        val start = System.currentTimeMillis()
        return try {
            val result = block()
            recordSuccess(moduleId, System.currentTimeMillis() - start)
            result
        } catch (t: Throwable) {
            recordFailure(moduleId, t, System.currentTimeMillis() - start)
            throw t
        }
    }

    fun resetForTest() {
        states.clear()
    }
}
