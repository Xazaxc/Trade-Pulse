package com.example.data

import com.example.domain.AiProcessingProgress
import com.example.domain.AiProcessingTaskKind
import com.example.domain.AiProcessingTemplates
import com.example.domain.AlgorithmicNlgWriter
import com.example.domain.AnalysisTaskType
import com.example.domain.AutonomousLearningBrainEngine
import com.example.domain.AutonomousQuantSwarmEngine
import com.example.domain.GemmaBackgroundEngine
import com.example.domain.MetaAlgorithmEngine
import com.example.domain.PortfolioRebalancePlan
import com.example.domain.ResearchNlpAndGroundingEngine
import com.example.domain.StrategyMode
import com.example.domain.UnifiedQuantFormulaEngine
import com.example.domain.CloudCatalystAssessment
import com.example.domain.SwarmConsensusReport
import com.example.domain.SwarmExtendedAndReadabilityEngine
import com.example.domain.TechnicalAnalysisResult
import com.example.domain.candlestick.QuantitativeAiContextBridge
import com.example.domain.candlestick.TimesFmForecastResponse
import com.example.util.AppLanguage
import com.example.util.TextSanitizer
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

import android.util.Log

enum class MarketSentimentBias { BULLISH, NEUTRAL, BEARISH }
enum class AiValidationStatus { VERIFIED, ANOMALY_WARNING, LOCAL_READY }

enum class AiModelSlot(val modelId: String, val displayName: String) {
    PRIMARY("gemini-3.8-flash", "Gemini 3.8 Flash"),
    LITE("gemini-3.5-flash-lite", "Gemini 3.5 Flash-Lite")
}

data class RoutePlan(
    val candidates: List<AiModelSlot>,
    val retryAfterSeconds: Int,
    val isForceProbe: Boolean = false
)

class DualModelQuotaRouter(
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val rpmCooldownMs: Long = 25_000L,
    private val transientCooldownMs: Long = 20_000L,
    private val unavailableCooldownMs: Long = 45_000L,
    private val projectBillingCooldownMs: Long = 5 * 60_000L,
    private val liteMinSpacingMs: Long = 500L,
    private val liteMaxRequestsPerMinute: Int = 30
) {
    private val lock = Any()
    private val cooldownUntilMs = mutableMapOf(
        AiModelSlot.PRIMARY to 0L,
        AiModelSlot.LITE to 0L
    )
    private val consecutiveFailures = mutableMapOf(
        AiModelSlot.PRIMARY to 0,
        AiModelSlot.LITE to 0
    )
    private var projectBillingBlockedUntilMs: Long = 0L
    private var lastLiteCallMs: Long = 0L
    private val liteCallTimestamps = ArrayDeque<Long>()

    fun isInProjectBillingCooldown(): Boolean = synchronized(lock) {
        clock() < projectBillingBlockedUntilMs
    }

    fun markProjectBillingRequired() = synchronized(lock) {
        val until = clock() + projectBillingCooldownMs
        projectBillingBlockedUntilMs = until
        AiModelSlot.entries.forEach { slot ->
            cooldownUntilMs[slot] = maxOf(cooldownUntilMs[slot] ?: 0L, until)
        }
    }

    fun planCandidates(
        preferLiteFirst: Boolean = false,
        allowForceProbeWhenCoolingDown: Boolean = false
    ): RoutePlan = synchronized(lock) {
        val now = clock()
        pruneLiteWindowLocked(now)

        val primaryCooldownLeft = ((cooldownUntilMs[AiModelSlot.PRIMARY] ?: 0L) - now).coerceAtLeast(0L)
        val liteCooldownLeft = ((cooldownUntilMs[AiModelSlot.LITE] ?: 0L) - now).coerceAtLeast(0L)
        val liteSpacingLeft = if (lastLiteCallMs == 0L) 0L else (liteMinSpacingMs - (now - lastLiteCallMs)).coerceAtLeast(0L)
        val liteWindowLeft = if (liteCallTimestamps.size >= liteMaxRequestsPerMinute) {
            val oldest = liteCallTimestamps.first()
            (60_000L - (now - oldest)).coerceAtLeast(1_000L)
        } else 0L
        val liteEffectiveWaitMs = maxOf(liteCooldownLeft, liteSpacingLeft, liteWindowLeft)

        val candidates = mutableListOf<AiModelSlot>()
        if (preferLiteFirst) {
            if (liteEffectiveWaitMs == 0L) candidates.add(AiModelSlot.LITE)
            if (primaryCooldownLeft == 0L) candidates.add(AiModelSlot.PRIMARY)
        } else {
            if (primaryCooldownLeft == 0L) candidates.add(AiModelSlot.PRIMARY)
            if (liteEffectiveWaitMs == 0L) candidates.add(AiModelSlot.LITE)
        }

        if (candidates.isNotEmpty()) {
            return RoutePlan(candidates = candidates, retryAfterSeconds = 0, isForceProbe = false)
        }

        if (allowForceProbeWhenCoolingDown && now >= projectBillingBlockedUntilMs) {
            val probeOrder = listOf(
                AiModelSlot.PRIMARY to primaryCooldownLeft,
                AiModelSlot.LITE to liteCooldownLeft
            ).sortedBy { it.second }.map { it.first }
            return RoutePlan(candidates = probeOrder, retryAfterSeconds = 0, isForceProbe = true)
        }

        val waits = listOf(primaryCooldownLeft, liteEffectiveWaitMs).filter { it > 0L }
        val minWaitMs = waits.minOrNull() ?: Long.MAX_VALUE
        val waitSec = if (minWaitMs == Long.MAX_VALUE) 15 else ceil(minWaitMs / 1000.0).toInt().coerceIn(2, 90)
        return RoutePlan(candidates = emptyList(), retryAfterSeconds = waitSec, isForceProbe = false)
    }

    fun tryAcquireSlot(slot: AiModelSlot, forceProbe: Boolean = false): Boolean = synchronized(lock) {
        val now = clock()
        val cooldownLeft = ((cooldownUntilMs[slot] ?: 0L) - now).coerceAtLeast(0L)
        if (!forceProbe && cooldownLeft > 0L) return false

        if (slot == AiModelSlot.LITE) {
            pruneLiteWindowLocked(now)
            if (!forceProbe) {
                val spacingLeft = if (lastLiteCallMs == 0L) 0L else (liteMinSpacingMs - (now - lastLiteCallMs)).coerceAtLeast(0L)
                if (spacingLeft > 0L) return false
                if (liteCallTimestamps.size >= liteMaxRequestsPerMinute) return false
            }
            lastLiteCallMs = now
            liteCallTimestamps.addLast(now)
        }
        return true
    }

    fun markSuccess(slot: AiModelSlot) = synchronized(lock) {
        cooldownUntilMs[slot] = 0L
        consecutiveFailures[slot] = 0
    }

    fun markRateLimited(slot: AiModelSlot) = synchronized(lock) {
        val fails = (consecutiveFailures[slot] ?: 0) + 1
        consecutiveFailures[slot] = fails
        val penalty = (rpmCooldownMs * fails.coerceAtMost(2)).coerceAtMost(120_000L)
        cooldownUntilMs[slot] = clock() + penalty
    }

    fun markTransientFailure(slot: AiModelSlot) = synchronized(lock) {
        val fails = (consecutiveFailures[slot] ?: 0) + 1
        consecutiveFailures[slot] = fails
        val backoffMultiplier = if (fails >= 2) 2L else 1L
        cooldownUntilMs[slot] = clock() + (transientCooldownMs * backoffMultiplier)
    }

    fun markUnavailable(slot: AiModelSlot) = synchronized(lock) {
        consecutiveFailures[slot] = (consecutiveFailures[slot] ?: 0) + 1
        cooldownUntilMs[slot] = clock() + unavailableCooldownMs
    }

    private fun pruneLiteWindowLocked(now: Long) {
        while (liteCallTimestamps.isNotEmpty() && now - liteCallTimestamps.first() >= 60_000L) {
            liteCallTimestamps.removeFirst()
        }
    }
}

data class GroundedSource(val title: String, val url: String)
data class IndexSentimentItem(val symbol: String, val label: String, val bias: MarketSentimentBias, val score: Int)

data class MarketSentimentReport(
    val overallBias: MarketSentimentBias,
    val overallScore: Int,
    val summary: String,
    val indices: List<IndexSentimentItem>,
    val analyzedHeadlineCount: Int,
    val updatedAtMillis: Long = 0L,
    val usedCloudAi: Boolean = false,
    val engineLabel: String = "",
    val fallbackReason: String? = null
)

data class AiAssetSynthesis(
    val headlineVerdict: String,
    val executiveSummary: String,
    val catalystAndNews: String,
    val technicalInsight: String,
    val actionPlan: String,
    val riskGuard: String,
    val sources: List<GroundedSource> = emptyList(),
    val validationStatus: String = "VERIFIED",
    val validationNote: String = "",
    val usedCloudAi: Boolean = false,
    val engineLabel: String = "",
    val fallbackReason: String? = null
)

data class AiDataValidation(
    val status: AiValidationStatus,
    val note: String,
    val checkedAt: String,
    val fromCache: Boolean = false
)

data class AiRebalanceAdvice(
    val headlineStrategy: String,
    val volatilityBrief: String,
    val buySellSequence: String,
    val riskControl: String,
    val usedCloudAi: Boolean = false,
    val engineLabel: String = "",
    val fallbackReason: String? = null
)

data class ResearchStreamUpdate(
    val text: String,
    val sources: List<GroundedSource>,
    val isComplete: Boolean,
    val usedCloudAi: Boolean = false,
    val engineLabel: String = "",
    val fallbackReason: String? = null
)

data class TimesFmAiScenarioAnalysis(
    val symbol: String,
    val horizonDays: Int,
    val narrative: String,
    val engineLabel: String,
    val usedCloudAi: Boolean
)

class GeminiAiService {

    companion object {
        private const val LOG_TAG = "GeminiAiService"
        private const val PRIMARY_ATTEMPT_TIMEOUT_MS = 25_000L
        private const val FALLBACK_ATTEMPT_TIMEOUT_MS = 35_000L
        private const val HYBRID_CLOUD_TIMEOUT_MS = 25_000L
        private const val FEEDBACK_CLOUD_TIMEOUT_MS = 25_000L
        private const val CATALYST_ARBITRATION_TIMEOUT_MS = 18_000L
        private const val SENTIMENT_CLOUD_TIMEOUT_MS = 22_000L
        private const val SYNTHESIS_CLOUD_TIMEOUT_MS = 24_000L
        private const val REBALANCE_CLOUD_TIMEOUT_MS = 22_000L
        private const val TIMESFM_CLOUD_TIMEOUT_MS = 25_000L
        private val quotaRouter = DualModelQuotaRouter()
        // Serialize cloud Gemini requests to prevent cold-start thundering-herd 503 overloads
        private val cloudCallSemaphore = Semaphore(permits = 1)
        private val activeInteractiveRequests = AtomicInteger(0)

        @Volatile
        var lastCloudErrorSummary: String? = null
            private set

        @Volatile
        var lastSuccessfulModelLabel: String? = null
            private set
    }

    private data class GroundedInferenceResult(
        val slot: AiModelSlot,
        val text: String,
        val webSources: List<GroundedSource> = emptyList(),
        val customEngineLabel: String? = null
    )

    private data class CloudSynthesisResult(
        val slot: AiModelSlot,
        val text: String,
        val customEngineLabel: String? = null
    )

    private fun googleAiBackend() = Firebase.ai

    private fun isAcceptableCloudText(text: String, minChars: Int = 20): Boolean {
        val trimmed = text.trim()
        if (trimmed.length < minChars) return false
        val lower = trimmed.lowercase(Locale.US)
        if (Regex("""\bnan\b""").containsMatchIn(lower)) return false
        if (lower.contains("nullpointerexception") || lower.contains("exception:")) return false
        val refusals = listOf(
            "as an ai language model",
            "sebagai model bahasa ai",
            "i cannot provide real-time",
            "saya tidak memiliki akses data real-time"
        )
        if (refusals.any { lower.contains(it) }) return false
        return true
    }

    private suspend fun collectModelStreamText(
        model: GenerativeModel,
        prompt: String,
        timeoutMs: Long
    ): Pair<String, List<GroundedSource>> = withContext(Dispatchers.IO) {
        cloudCallSemaphore.withPermit {
            withTimeout(timeoutMs) {
                val sb = StringBuilder()
                val sources = LinkedHashMap<String, GroundedSource>()
                model.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        sb.append(delta)
                    }
                    chunk.candidates.firstOrNull()
                        ?.groundingMetadata
                        ?.groundingChunks
                        ?.forEach { gChunk ->
                            val web = gChunk.web
                            val uri = web?.uri?.takeIf { it.startsWith("http", ignoreCase = true) }
                            val title = web?.title?.takeIf { it.isNotBlank() } ?: uri
                            if (uri != null && title != null) {
                                sources.putIfAbsent(uri.lowercase(Locale.US), GroundedSource(title = title, url = uri))
                            }
                        }
                }
                sb.toString().trim() to sources.values.toList()
            }
        }
    }

    private fun recordCloudError(slot: AiModelSlot, err: Throwable, context: String) {
        val raw = err.message.orEmpty().trim()
        val msg = raw.lowercase(Locale.US)
        val summary = "${slot.displayName}: ${raw.ifBlank { err::class.java.simpleName }.take(140)}"
        lastCloudErrorSummary = summary
        val isTransientOverloadOrTimeout = err is TimeoutCancellationException ||
            msg.contains("overloaded") ||
            msg.contains("503") ||
            msg.contains("temporarily unavailable") ||
            msg.contains("timed out") ||
            msg.contains("timeout")
        if (isTransientOverloadOrTimeout) {
            Log.w(LOG_TAG, "[$context] slot=${slot.modelId} transient failover: ${err::class.java.simpleName}: ${raw.take(120)}")
        } else {
            Log.e(LOG_TAG, "[$context] slot=${slot.modelId} failed: ${err::class.java.simpleName}: $raw", err)
        }
        when {
            msg.contains("billing") || msg.contains("blaze") || msg.contains("payment") -> {
                quotaRouter.markProjectBillingRequired()
            }
            msg.contains("app check") || msg.contains("attestation") || msg.contains("403") || msg.contains("permission_denied") -> {
                triggerAppCheckTokenRefreshAsync()
                quotaRouter.markTransientFailure(slot)
            }
            msg.contains("429") || msg.contains("quota") || msg.contains("resource_exhausted") -> {
                quotaRouter.markRateLimited(slot)
            }
            msg.contains("not found") || msg.contains("404") || msg.contains("unsupported") -> {
                quotaRouter.markUnavailable(slot)
            }
            else -> {
                quotaRouter.markTransientFailure(slot)
            }
        }
    }

    private fun buildUserFacingCloudError(isId: Boolean): String {
        val raw = lastCloudErrorSummary.orEmpty()
        val lower = raw.lowercase(Locale.US)
        val appCheckDiag = FirebaseAiDiagnostics.lastDiagnosticMessage
        return when {
            lower.contains("app check") || lower.contains("403") || lower.contains("attestation") -> {
                if (isId) {
                    "Verifikasi App Check Firebase AI belum lolos (${appCheckDiag.ifBlank { "HTTP 403" }}). Pastikan koneksi internet stabil lalu ketuk Coba Lagi."
                } else {
                    "Firebase AI App Check verification failed (${appCheckDiag.ifBlank { "HTTP 403" }}). Check your network and tap Retry AI."
                }
            }
            lower.contains("429") || lower.contains("quota") || lower.contains("resource_exhausted") -> {
                if (isId) {
                    "Batas permintaan Gemini AI sementara penuh (429). Tunggu beberapa detik lalu ketuk Coba Lagi."
                } else {
                    "Gemini AI rate limit reached (429). Wait a few seconds and tap Retry AI."
                }
            }
            lower.contains("timeout") -> {
                if (isId) {
                    "Server Gemini AI sedang lambat (timeout). Ketuk Coba Lagi untuk percobaan ulang."
                } else {
                    "Gemini AI request timed out. Tap Retry AI to try again."
                }
            }
            raw.isNotBlank() -> {
                if (isId) "Gemini AI gagal merespons ($raw)." else "Gemini AI failed to respond ($raw)."
            }
            else -> {
                if (isId) "Gemini AI belum merespons. Periksa koneksi lalu ketuk Coba Lagi."
                else "Gemini AI did not respond. Check connection and tap Retry AI."
            }
        }
    }

    // Primary versatile model: gemini-3.8-flash (requires ThinkingLevel.LOW; generous maxOutputTokens for thinking + text)
    private val primaryResearchModel: GenerativeModel by lazy {
        googleAiBackend().generativeModel(
            modelName = AiModelSlot.PRIMARY.modelId,
            generationConfig = generationConfig {
                temperature = 0.14f
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.LOW
                }
            }
        )
    }

    private val groundedResearchModel: GenerativeModel by lazy {
        googleAiBackend().generativeModel(
            modelName = AiModelSlot.PRIMARY.modelId,
            tools = listOf(Tool.googleSearch()),
            generationConfig = generationConfig {
                temperature = 0.14f
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.LOW
                }
            }
        )
    }

    // Ultra-fast high-volume model: gemini-3.5-flash-lite (ThinkingLevel.MINIMAL + no-thinking retry)
    private val ultraLiteJudgeModel: GenerativeModel by lazy {
        googleAiBackend().generativeModel(
            modelName = AiModelSlot.LITE.modelId,
            generationConfig = generationConfig {
                temperature = 0.14f
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            }
        )
    }

    private val ultraLiteNoThinkingModel: GenerativeModel by lazy {
        googleAiBackend().generativeModel(
            modelName = AiModelSlot.LITE.modelId,
            generationConfig = generationConfig {
                temperature = 0.14f
                maxOutputTokens = 4096
            }
        )
    }

    private val timesFmScenarioModel: GenerativeModel by lazy {
        googleAiBackend().generativeModel(
            modelName = AiModelSlot.LITE.modelId,
            generationConfig = generationConfig {
                temperature = 0.12f
                maxOutputTokens = 2048
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            }
        )
    }

    private val timesFmScenarioNoThinkingModel: GenerativeModel by lazy {
        googleAiBackend().generativeModel(
            modelName = AiModelSlot.LITE.modelId,
            generationConfig = generationConfig {
                temperature = 0.12f
                maxOutputTokens = 2048
            }
        )
    }

    private fun buildCatalystSchema(): Schema = Schema.obj(
        properties = mapOf(
            "catalystType" to Schema.enumeration(
                listOf("CENTRAL_BANK", "EARNINGS_SURPRISE", "REGULATION_LEGAL", "MACRO_SHOCK", "NOISE")
            ),
            "severity" to Schema.enumeration(listOf("LOW", "MEDIUM", "HIGH")),
            "trapWarning" to Schema.boolean(),
            "rationale" to Schema.string()
        )
    )

    /**
     * Pillar 6: Structured JSON Cloud Catalyst Arbitrator (`gemini-3.5-flash-lite`)
     * with automatic retry without `thinkingConfig` and fallback to `gemini-3.8-flash` (`ThinkingLevel.LOW`).
     * Uses generous `maxOutputTokens` so internal thinking tokens never trigger `ResponseStoppedException`.
     */
    private val catalystArbitrationModel: GenerativeModel by lazy {
        googleAiBackend().generativeModel(
            modelName = AiModelSlot.LITE.modelId,
            generationConfig = generationConfig {
                temperature = 0.05f
                maxOutputTokens = 2048
                responseMimeType = "application/json"
                responseSchema = buildCatalystSchema()
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            }
        )
    }

    private val catalystArbitrationNoThinkingModel: GenerativeModel by lazy {
        googleAiBackend().generativeModel(
            modelName = AiModelSlot.LITE.modelId,
            generationConfig = generationConfig {
                temperature = 0.05f
                maxOutputTokens = 2048
                responseMimeType = "application/json"
                responseSchema = buildCatalystSchema()
            }
        )
    }

    private val catalystArbitrationPrimaryModel: GenerativeModel by lazy {
        googleAiBackend().generativeModel(
            modelName = AiModelSlot.PRIMARY.modelId,
            generationConfig = generationConfig {
                temperature = 0.05f
                maxOutputTokens = 4096
                responseMimeType = "application/json"
                responseSchema = buildCatalystSchema()
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.LOW
                }
            }
        )
    }

    private fun isThinkingConfigUnsupportedError(err: Throwable): Boolean {
        val m = (err.message ?: "").lowercase(Locale.US)
        return m.contains("thinking") || m.contains("invalid_argument") || m.contains("unsupported field")
    }

    suspend fun arbitrateCloudCatalyst(
        symbol: String,
        headlines: List<MarketHeadline>,
        bocpdProb: Double,
        vpinHawkesDivergence: Boolean,
        language: AppLanguage
    ): CloudCatalystAssessment {
        val cleanSym = symbol.trim().uppercase(Locale.US)
        val topTitles = headlines
            .filter { it.title.isNotBlank() }
            .sortedByDescending { it.relatedSymbol.equals(cleanSym, ignoreCase = true) }
            .take(5)
            .map { it.title.take(120) }

        val fallback = CloudCatalystAssessment.buildDeterministicFallback(
            symbol = cleanSym,
            headlineTexts = topTitles,
            bocpdProb = bocpdProb,
            vpinHawkesDivergence = vpinHawkesDivergence
        )

        if (topTitles.isEmpty() || quotaRouter.isInProjectBillingCooldown()) {
            GemmaBackgroundEngine.recordCloudCatalystAssessment(fallback)
            return fallback
        }

        awaitAppCheckWarmupIfNeeded()

        val plan = quotaRouter.planCandidates(preferLiteFirst = true, allowForceProbeWhenCoolingDown = false)
        val candidateSlots = plan.candidates
        if (candidateSlots.isEmpty()) {
            GemmaBackgroundEngine.recordCloudCatalystAssessment(fallback)
            return fallback
        }

        val prompt = buildString {
            append("Classify the dominant market catalyst for ").append(cleanSym).append(". ")
            append("BOCPD_change_point=").append(String.format(Locale.US, "%.2f", bocpdProb)).append(", ")
            append("VPIN_Hawkes_divergence=").append(vpinHawkesDivergence).append(". ")
            append("Headlines: ").append(topTitles.joinToString(" | ")).append(". ")
            append("Return JSON with catalystType (CENTRAL_BANK|EARNINGS_SURPRISE|REGULATION_LEGAL|MACRO_SHOCK|NOISE), ")
            append("severity (LOW|MEDIUM|HIGH), trapWarning (true if fundamental falling-knife or bull-trap risk), ")
            append("and concise rationale (max 18 words in ").append(if (language == AppLanguage.ID) "Indonesian" else "English").append(").")
        }

        var parsed: CloudCatalystAssessment? = null
        for ((idx, slot) in candidateSlots.withIndex()) {
            if (!quotaRouter.tryAcquireSlot(slot, forceProbe = false)) continue
            val attemptTimeoutMs = if (idx == 0) CATALYST_ARBITRATION_TIMEOUT_MS else FALLBACK_ATTEMPT_TIMEOUT_MS
            val attempt = try {
                val model = if (slot == AiModelSlot.LITE) catalystArbitrationModel else catalystArbitrationPrimaryModel
                val (rawText, _) = collectModelStreamText(model, prompt, attemptTimeoutMs)
                CloudCatalystAssessment.parseStrictJson(symbol = cleanSym, rawJson = rawText)
            } catch (tce: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                recordCloudError(slot, tce, "arbitrateCloudCatalyst:timeout")
                null
            } catch (ce: CancellationException) {
                throw ce
            } catch (err: Throwable) {
                if (slot == AiModelSlot.LITE && isThinkingConfigUnsupportedError(err)) {
                    try {
                        val (rawRetry, _) = collectModelStreamText(catalystArbitrationNoThinkingModel, prompt, attemptTimeoutMs)
                        CloudCatalystAssessment.parseStrictJson(symbol = cleanSym, rawJson = rawRetry)
                    } catch (tce: TimeoutCancellationException) {
                        currentCoroutineContext().ensureActive()
                        recordCloudError(slot, tce, "arbitrateCloudCatalyst:retryTimeout")
                        null
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (retryErr: Throwable) {
                        recordCloudError(slot, retryErr, "arbitrateCloudCatalyst:retry")
                        null
                    }
                } else {
                    recordCloudError(slot, err, "arbitrateCloudCatalyst")
                    null
                }
            }
            if (attempt != null) {
                quotaRouter.markSuccess(slot)
                lastCloudErrorSummary = null
                lastSuccessfulModelLabel = slot.displayName
                GemmaBackgroundEngine.syncCloudReadinessFromDiagnostics(readyOverride = true)
                parsed = attempt
                break
            }
        }

        val result = parsed ?: fallback
        GemmaBackgroundEngine.recordCloudCatalystAssessment(result)
        return result
    }

    private fun badge(
        language: AppLanguage,
        usedHybrid: Boolean,
        slot: AiModelSlot? = null,
        customEngineLabel: String? = null
    ): String {
        if (usedHybrid && !customEngineLabel.isNullOrBlank()) {
            return customEngineLabel
        }
        return if (usedHybrid) {
            val modelName = slot?.displayName ?: AiModelSlot.PRIMARY.displayName
            "RAG Vector Store + Google Search + $modelName"
        } else {
            if (language == AppLanguage.ID) {
                "RAG Vector Store + Google Search • 10-Algoritma Kuantitatif"
            } else {
                "RAG Vector Store + Google Search • 10-Algorithm Quant Engine"
            }
        }
    }

    private suspend fun tryRequestGroundedCloudSynthesis(
        prompt: String,
        preferLiteFirst: Boolean = false,
        useSearchGrounding: Boolean = true,
        timeoutMs: Long = HYBRID_CLOUD_TIMEOUT_MS,
        maxTokens: Int = 520,
        allowForceProbe: Boolean = false
    ): GroundedInferenceResult? = withContext(Dispatchers.IO) {
        activeInteractiveRequests.incrementAndGet()
        try {
            awaitAppCheckWarmupIfNeeded()
            val plan = quotaRouter.planCandidates(
                preferLiteFirst = preferLiteFirst,
                allowForceProbeWhenCoolingDown = allowForceProbe
            )
            val eligibleSlots = plan.candidates
            if (eligibleSlots.isEmpty()) return@withContext null

            for ((idx, slot) in eligibleSlots.withIndex()) {
                if (!quotaRouter.tryAcquireSlot(slot, plan.isForceProbe)) continue
                val attemptTimeoutMs = if (idx == 0) {
                    timeoutMs.coerceAtMost(PRIMARY_ATTEMPT_TIMEOUT_MS)
                } else {
                    FALLBACK_ATTEMPT_TIMEOUT_MS.coerceAtMost(28_000L)
                }
            try {
                val model = when (slot) {
                    AiModelSlot.PRIMARY -> if (useSearchGrounding) groundedResearchModel else primaryResearchModel
                    AiModelSlot.LITE -> ultraLiteJudgeModel
                }
                val (text, webChunks) = collectModelStreamText(model, prompt, attemptTimeoutMs)
                if (text.length >= 20) {
                    quotaRouter.markSuccess(slot)
                    lastCloudErrorSummary = null
                    lastSuccessfulModelLabel = slot.displayName
                    GemmaBackgroundEngine.syncCloudReadinessFromDiagnostics(readyOverride = true)
                    com.example.data.local.AppTelemetryStore.recordCloudOrAiExchange(
                        approxBytes = (prompt.length + text.length).toLong().coerceAtLeast(1_024L)
                    )
                    return@withContext GroundedInferenceResult(slot = slot, text = text, webSources = webChunks)
                }
            } catch (tce: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                recordCloudError(slot, tce, "tryRequestGroundedCloudSynthesis:timeout")
                // If grounded search timed out on PRIMARY, try direct non-search PRIMARY briefly before failing over to LITE
                if (useSearchGrounding && slot == AiModelSlot.PRIMARY) {
                    val directText = try {
                        collectModelStreamText(primaryResearchModel, prompt, 18_000L).first
                    } catch (innerTce: TimeoutCancellationException) {
                        currentCoroutineContext().ensureActive()
                        ""
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (_: Throwable) {
                        ""
                    }
                    if (directText.length >= 20) {
                        quotaRouter.markSuccess(slot)
                        lastCloudErrorSummary = null
                        lastSuccessfulModelLabel = slot.displayName
                        GemmaBackgroundEngine.syncCloudReadinessFromDiagnostics(readyOverride = true)
                        return@withContext GroundedInferenceResult(slot = slot, text = directText, webSources = emptyList())
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Throwable) {
                if (useSearchGrounding && slot == AiModelSlot.PRIMARY) {
                    val fallbackText = try {
                        collectModelStreamText(primaryResearchModel, prompt, 20_000L).first
                    } catch (innerTce: TimeoutCancellationException) {
                        currentCoroutineContext().ensureActive()
                        ""
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (_: Throwable) {
                        ""
                    }
                    if (fallbackText.length >= 20) {
                        quotaRouter.markSuccess(slot)
                        lastCloudErrorSummary = null
                        lastSuccessfulModelLabel = slot.displayName
                        GemmaBackgroundEngine.syncCloudReadinessFromDiagnostics(readyOverride = true)
                        com.example.data.local.AppTelemetryStore.recordCloudOrAiExchange(
                            approxBytes = (prompt.length + fallbackText.length).toLong().coerceAtLeast(1_024L)
                        )
                        return@withContext GroundedInferenceResult(slot = slot, text = fallbackText, webSources = emptyList())
                    }
                } else if (slot == AiModelSlot.LITE && isThinkingConfigUnsupportedError(e)) {
                    val noThinkText = try {
                        collectModelStreamText(ultraLiteNoThinkingModel, prompt, 20_000L).first
                    } catch (innerTce: TimeoutCancellationException) {
                        currentCoroutineContext().ensureActive()
                        ""
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (_: Throwable) {
                        ""
                    }
                    if (noThinkText.length >= 20) {
                        quotaRouter.markSuccess(slot)
                        lastCloudErrorSummary = null
                        lastSuccessfulModelLabel = slot.displayName
                        GemmaBackgroundEngine.syncCloudReadinessFromDiagnostics(readyOverride = true)
                        com.example.data.local.AppTelemetryStore.recordCloudOrAiExchange(
                            approxBytes = (prompt.length + noThinkText.length).toLong().coerceAtLeast(1_024L)
                        )
                        return@withContext GroundedInferenceResult(slot = slot, text = noThinkText, webSources = emptyList())
                    }
                }
                recordCloudError(slot, e, "tryRequestGroundedCloudSynthesis")
                if (quotaRouter.isInProjectBillingCooldown()) return@withContext null
            }
        }
        return@withContext null
        } finally {
            activeInteractiveRequests.decrementAndGet()
        }
    }

    private suspend fun tryRequestCloudSynthesis(
        prompt: String,
        preferLiteFirst: Boolean = true,
        timeoutMs: Long = HYBRID_CLOUD_TIMEOUT_MS,
        maxTokens: Int = 180,
        allowForceProbe: Boolean = false
    ): CloudSynthesisResult? {
        val grounded = tryRequestGroundedCloudSynthesis(
            prompt = prompt,
            preferLiteFirst = preferLiteFirst,
            useSearchGrounding = false,
            timeoutMs = timeoutMs,
            maxTokens = maxTokens,
            allowForceProbe = allowForceProbe
        )
        return grounded?.let { CloudSynthesisResult(it.slot, it.text, it.customEngineLabel) }
    }

    suspend fun distillBackgroundMacroTheme(prompt: String): String? = withContext(Dispatchers.IO) {
        // Yield immediately to interactive user AI requests or active server-overload cooldowns
        if (activeInteractiveRequests.get() > 0 || quotaRouter.isInProjectBillingCooldown()) {
            return@withContext null
        }
        awaitAppCheckWarmupIfNeeded()
        if (activeInteractiveRequests.get() > 0) return@withContext null
        if (!quotaRouter.tryAcquireSlot(AiModelSlot.LITE, forceProbe = false)) {
            return@withContext null
        }
        try {
            val (text, _) = collectModelStreamText(ultraLiteJudgeModel, prompt, 12_000L)
            if (text.length >= 18) {
                quotaRouter.markSuccess(AiModelSlot.LITE)
                lastCloudErrorSummary = null
                lastSuccessfulModelLabel = AiModelSlot.LITE.displayName
                GemmaBackgroundEngine.syncCloudReadinessFromDiagnostics(readyOverride = true)
                com.example.data.local.AppTelemetryStore.recordCloudOrAiExchange(
                    approxBytes = (prompt.length + text.length).toLong().coerceAtLeast(512L)
                )
                text
            } else {
                null
            }
        } catch (tce: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            recordCloudError(AiModelSlot.LITE, tce, "distillBackgroundMacroTheme:timeout")
            null
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Throwable) {
            if (isThinkingConfigUnsupportedError(e)) {
                val retryText = try {
                    collectModelStreamText(ultraLiteNoThinkingModel, prompt, 12_000L).first
                } catch (innerTce: TimeoutCancellationException) {
                    currentCoroutineContext().ensureActive()
                    ""
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Throwable) {
                    ""
                }
                if (retryText.length >= 18) {
                    quotaRouter.markSuccess(AiModelSlot.LITE)
                    lastCloudErrorSummary = null
                    lastSuccessfulModelLabel = AiModelSlot.LITE.displayName
                    GemmaBackgroundEngine.syncCloudReadinessFromDiagnostics(readyOverride = true)
                    return@withContext retryText
                }
            }
            recordCloudError(AiModelSlot.LITE, e, "distillBackgroundMacroTheme")
            null
        }
    }

    private fun dedupHeadlines(headlines: List<MarketHeadline>): List<MarketHeadline> {
        val seen = HashSet<String>()
        return headlines.filter { it.title.isNotBlank() && seen.add(it.title.trim().lowercase(Locale.US)) }
    }

    private fun groundedSources(headlines: List<MarketHeadline>, maxItems: Int = 5): List<GroundedSource> =
        headlines.filter { it.url.startsWith("http", true) }.take(maxItems).map { GroundedSource(it.title, it.url) }

    suspend fun analyzeDashboardSentiment(
        headlines: List<MarketHeadline>,
        indexSnapshots: List<Pair<ResolvedAsset, MarketAssetSnapshot?>>,
        language: AppLanguage,
        allSnapshots: Map<String, MarketAssetSnapshot> = emptyMap(),
        onProgress: ((AiProcessingProgress) -> Unit)? = null
    ): Result<MarketSentimentReport> = runCatching {
        val started = System.currentTimeMillis()
        val steps = AiProcessingTemplates.marketSentimentSteps(language)
        onProgress?.invoke(AiProcessingTemplates.build(AiProcessingTaskKind.MARKET_SENTIMENT, steps, 0, badge(language, false), startedAtMillis = started))
        val baseReport = generateAlgorithmicSentimentReport(headlines, indexSnapshots, language, allSnapshots)
        val unique = dedupHeadlines(headlines)
        onProgress?.invoke(AiProcessingTemplates.build(AiProcessingTaskKind.MARKET_SENTIMENT, steps, (steps.lastIndex - 1).coerceAtLeast(0), badge(language, false), startedAtMillis = started))
        val complexity = MetaAlgorithmEngine.assessTaskComplexity(
            taskType = AnalysisTaskType.MARKET_BRIEFING,
            headlineCount = unique.size,
            snapshotCount = allSnapshots.size + indexSnapshots.count { it.second != null }
        )
        val gemmaDigest = GemmaBackgroundEngine.getBackgroundDigest(language == AppLanguage.ID)
            ?.let { if (language == AppLanguage.ID) " Konteks latar Gemma: $it." else " Gemma background context: $it." }
            .orEmpty()
        val cloudPrompt = if (language == AppLanguage.ID) {
            "Ringkas kondisi pasar global dalam 2 kalimat Bahasa Indonesia bersih (tanpa markdown ** atau #, tanpa menyebut kata Machine Learning/ML). Skor sentimen: ${baseReport.overallScore}/100 (${baseReport.overallBias.name}). Berita utama: ${unique.take(3).joinToString("; ") { it.title }}.$gemmaDigest Acuan lokal: ${baseReport.summary.take(340)}"
        } else {
            "Summarize global market posture in 2 crisp English sentences (plain text, zero markdown ** or #, never say Machine Learning/ML). Score: ${baseReport.overallScore}/100 (${baseReport.overallBias.name}). Top headlines: ${unique.take(3).joinToString("; ") { it.title }}.$gemmaDigest Local baseline: ${baseReport.summary.take(340)}"
        }
        val cloudRes = tryRequestCloudSynthesis(
            prompt = cloudPrompt,
            preferLiteFirst = true,
            timeoutMs = SENTIMENT_CLOUD_TIMEOUT_MS,
            maxTokens = 160
        )
        onProgress?.invoke(AiProcessingTemplates.build(AiProcessingTaskKind.MARKET_SENTIMENT, steps, steps.lastIndex, badge(language, cloudRes != null, cloudRes?.slot, cloudRes?.customEngineLabel), startedAtMillis = started))
        if (cloudRes != null) {
            val cleaned = SwarmExtendedAndReadabilityEngine.polishReadable(TextSanitizer.clean(cloudRes.text), language)
            if (isAcceptableCloudText(cleaned, minChars = 24)) {
                baseReport.copy(
                    summary = cleaned,
                    usedCloudAi = true,
                    engineLabel = badge(language, true, cloudRes.slot, cloudRes.customEngineLabel)
                )
            } else {
                com.example.domain.AdaptiveMlLearningEngine.recordBlunderPrevented()
                baseReport.copy(
                    usedCloudAi = false,
                    engineLabel = badge(language, false)
                )
            }
        } else {
            baseReport.copy(
                usedCloudAi = false,
                engineLabel = badge(language, false)
            )
        }
    }

    @JvmOverloads
    fun generateAlgorithmicSentimentReport(
        headlines: List<MarketHeadline>,
        indexSnapshots: List<Pair<ResolvedAsset, MarketAssetSnapshot?>>,
        language: AppLanguage,
        allSnapshots: Map<String, MarketAssetSnapshot> = emptyMap()
    ): MarketSentimentReport {
        val unique = dedupHeadlines(headlines)
        val merged = LinkedHashMap<String, MarketAssetSnapshot>(allSnapshots)
        for ((a, s) in indexSnapshots) if (s != null) merged.putIfAbsent(a.symbol, s)
        val primarySym = indexSnapshots.firstOrNull { it.second != null }?.first?.symbol ?: "SPX"
        val pipeline = MetaAlgorithmEngine.runPipeline(
            rawQuery = "Global market sentiment briefing $primarySym",
            taskType = AnalysisTaskType.MARKET_BRIEFING,
            headlines = unique,
            snapshots = merged,
            language = language,
            targetAssetSymbol = primarySym
        )
        val base = AlgorithmicNlgWriter.writeMarketSentimentReport(
            headlines = unique,
            indexSnapshots = indexSnapshots,
            allSnapshots = merged,
            language = language,
            pipeline = pipeline
        )
        val fpBullishBar = ((com.example.domain.AdaptiveMlLearningEngine.getCalibratedBullishThreshold() * 100.0).roundToInt() + 5).coerceIn(57, 68)
        var primaryExt: com.example.domain.ExtendedSwarmSignals? = null
        val calibratedIndices = base.indices.map { item ->
            val idxSwarm = AutonomousQuantSwarmEngine.evaluateSwarm(
                targetSymbol = item.symbol,
                snapshots = merged,
                headlines = unique,
                kalmanStates = pipeline.kalmanStates,
                pageRankScores = pipeline.pageRankScores,
                prmValidityScore = pipeline.prmValidityScore,
                baseBullishPosteriorPct = item.score,
                language = language
            )
            val idxExt = SwarmExtendedAndReadabilityEngine.evaluateExtendedSignals(item.symbol, idxSwarm, merged)
            if (item.symbol.equals(primarySym, ignoreCase = true)) {
                primaryExt = idxExt
            }
            val blendedIdxScore = (0.50 * item.score + 0.50 * idxExt.calibratedBullishPct).roundToInt().coerceIn(8, 94)
            val idxBias = if (blendedIdxScore >= fpBullishBar) MarketSentimentBias.BULLISH else if (blendedIdxScore <= 42) MarketSentimentBias.BEARISH else MarketSentimentBias.NEUTRAL
            item.copy(score = blendedIdxScore, bias = idxBias)
        }
        val ext = primaryExt ?: run {
            val swarm = AutonomousQuantSwarmEngine.evaluateSwarm(
                targetSymbol = primarySym,
                snapshots = merged,
                headlines = unique,
                kalmanStates = pipeline.kalmanStates,
                pageRankScores = pipeline.pageRankScores,
                prmValidityScore = pipeline.prmValidityScore,
                baseBullishPosteriorPct = base.overallScore,
                language = language
            )
            SwarmExtendedAndReadabilityEngine.evaluateExtendedSignals(primarySym, swarm, merged)
        }
        val avgIdxScore = if (calibratedIndices.isNotEmpty()) calibratedIndices.map { it.score }.average() else ext.calibratedBullishPct.toDouble()
        val score = (0.38 * base.overallScore + 0.30 * ext.calibratedBullishPct + 0.32 * avgIdxScore).roundToInt().coerceIn(8, 94)
        val bias = if (score >= fpBullishBar) MarketSentimentBias.BULLISH else if (score <= 42) MarketSentimentBias.BEARISH else MarketSentimentBias.NEUTRAL
        val finalRegime = com.example.domain.UnifiedQuantFormulaEngine.computeCrossAssetRegime(merged, unique)
        val synchronizedSummary = AlgorithmicNlgWriter.buildCrispRiskAppetiteSummary(
            overallScore = score,
            overallBias = bias,
            indices = calibratedIndices,
            regime = finalRegime,
            headlines = unique,
            isId = language == AppLanguage.ID
        )
        return base.copy(
            overallBias = bias,
            overallScore = score,
            indices = calibratedIndices,
            summary = SwarmExtendedAndReadabilityEngine.polishReadable(synchronizedSummary, language),
            analyzedHeadlineCount = unique.size,
            updatedAtMillis = System.currentTimeMillis(),
            usedCloudAi = false,
            engineLabel = badge(language, false),
            fallbackReason = null
        )
    }

    suspend fun synthesizeAssetAnalysis(
        asset: ResolvedAsset,
        analysis: TechnicalAnalysisResult,
        recentHeadlines: List<MarketHeadline>,
        language: AppLanguage,
        snapshots: Map<String, MarketAssetSnapshot> = emptyMap(),
        onProgress: ((AiProcessingProgress) -> Unit)? = null
    ): Result<AiAssetSynthesis> = runCatching {
        val started = System.currentTimeMillis()
        val steps = AiProcessingTemplates.assetSynthesisSteps(asset.symbol, language)
        onProgress?.invoke(AiProcessingTemplates.build(AiProcessingTaskKind.ASSET_SYNTHESIS, steps, 0, badge(language, false), startedAtMillis = started))
        val unique = dedupHeadlines(recentHeadlines)
        val pipeline = MetaAlgorithmEngine.runPipeline("Synthesis for ${asset.symbol}", AnalysisTaskType.SMART_SUMMARY, unique, snapshots, language, asset.symbol)
        val base = AlgorithmicNlgWriter.writeAssetSynthesis(asset, analysis, unique, pipeline, groundedSources(unique, 5), language, snapshots)
        val swarm = AutonomousQuantSwarmEngine.evaluateSwarm(asset.symbol, snapshots, unique, pipeline.kalmanStates, pipeline.pageRankScores, pipeline.prmValidityScore, null, language)
        var ext = SwarmExtendedAndReadabilityEngine.evaluateExtendedSignals(asset.symbol, swarm, snapshots)
        // Pillar 6: Invoke fast Cloud Catalyst Arbitration (<= 2.6s) only when Swarm agreement is low
        // or BOCPD + NLP conflict triggers needsCloudArbitration.
        if (ext.needsCloudArbitration) {
            arbitrateCloudCatalyst(
                symbol = asset.symbol,
                headlines = unique,
                bocpdProb = ext.bocpdProb,
                vpinHawkesDivergence = swarm.newsVsFlowDivergence,
                language = language
            )
            // Re-evaluate extended state so UnifiedRegimeAndTrapState & Unified Kelly reflect Cloud Trap Veto
            ext = SwarmExtendedAndReadabilityEngine.evaluateExtendedSignals(asset.symbol, swarm, snapshots)
        }
        onProgress?.invoke(AiProcessingTemplates.build(AiProcessingTaskKind.ASSET_SYNTHESIS, steps, (steps.lastIndex - 1).coerceAtLeast(0), badge(language, false), startedAtMillis = started))

        val complexity = MetaAlgorithmEngine.assessTaskComplexity(
            taskType = AnalysisTaskType.SMART_SUMMARY,
            headlineCount = unique.size,
            snapshotCount = snapshots.size,
            technicalScore = analysis.totalScore
        )
        val compactMeta = MetaAlgorithmEngine.buildCompactPromptContextBlock(pipeline, language)
        val preDigest = MetaAlgorithmEngine.preDigestAssetTelemetry(asset.symbol, analysis, language)
        val structuredQuantJson = QuantitativeAiContextBridge.buildStructuredQuantAiJson(
            symbol = asset.symbol,
            analysis = analysis,
            swarm = swarm,
            ext = ext,
            snapshots = snapshots,
            headlines = unique,
            language = language
        )
        val gemmaInsight = GemmaBackgroundEngine.getHotInsightForSymbol(asset.symbol, language == AppLanguage.ID)
            ?.let { "\n$it" }
            .orEmpty()
        val synthPrompt = if (language == AppLanguage.ID) {
            "$compactMeta\nTELEMETRI: $preDigest$gemmaInsight\nQUANT_CONTEXT_JSON: $structuredQuantJson\nBerikan verifikasi eksekutif 1-2 kalimat Bahasa Indonesia bersih (tanpa markdown ** atau #, jangan sebut Machine Learning/ML) untuk ${asset.symbol}. WAJIB selaras 100% dengan Entry/TP/SL/Kelly dan pita kuantil TimesFM (q10/q50/q90 bila tersedia) di QUANT_CONTEXT_JSON, sebutkan invalidationLevel, dan sertakan peringatan bias jika behavioralBiasWarnings tidak kosong. Acuan: ${base.executiveSummary.take(220)}"
        } else {
            "$compactMeta\nTELEMETRY: $preDigest$gemmaInsight\nQUANT_CONTEXT_JSON: $structuredQuantJson\nProvide a crisp 1-2 sentence executive verification in plain English (no markdown ** or #, never say Machine Learning/ML) for ${asset.symbol}. MUST align 100% with locked Entry/TP/SL/Kelly and TimesFM quantile bands (q10/q50/q90 when present) in QUANT_CONTEXT_JSON, cite invalidationLevel, and include behavioral warning if behavioralBiasWarnings is non-empty. Baseline: ${base.executiveSummary.take(220)}"
        }
        val cloudRes = tryRequestCloudSynthesis(
            prompt = synthPrompt,
            preferLiteFirst = true,
            timeoutMs = SYNTHESIS_CLOUD_TIMEOUT_MS,
            maxTokens = 200
        )
        var judgeNote: String? = null
        var cloudSlot: AiModelSlot? = null
        var customCloudBadge: String? = null
        if (cloudRes != null) {
            val cleaned = SwarmExtendedAndReadabilityEngine.polishReadable(TextSanitizer.clean(cloudRes.text), language)
            if (isAcceptableCloudText(cleaned, minChars = 24)) {
                judgeNote = cleaned
                cloudSlot = cloudRes.slot
                customCloudBadge = cloudRes.customEngineLabel
            } else {
                com.example.domain.AdaptiveMlLearningEngine.recordBlunderPrevented()
            }
        }
        onProgress?.invoke(AiProcessingTemplates.build(AiProcessingTaskKind.ASSET_SYNTHESIS, steps, steps.lastIndex, badge(language, judgeNote != null, cloudSlot, customCloudBadge), startedAtMillis = started))

        val enriched = SwarmExtendedAndReadabilityEngine.enrichAssetSynthesisReadable(base, swarm, ext, language, judgeNote, observedPrice = analysis.lastPrice).copy(
            usedCloudAi = judgeNote != null,
            engineLabel = badge(language, judgeNote != null, cloudSlot, customCloudBadge),
            fallbackReason = null
        )
        enriched
    }

    @JvmOverloads
    fun generateAlgorithmicAssetSynthesis(
        asset: ResolvedAsset,
        analysis: TechnicalAnalysisResult,
        recentHeadlines: List<MarketHeadline>,
        language: AppLanguage,
        snapshots: Map<String, MarketAssetSnapshot> = emptyMap()
    ): AiAssetSynthesis {
        val unique = dedupHeadlines(recentHeadlines)
        val pipeline = MetaAlgorithmEngine.runPipeline("Synthesis for ${asset.symbol}", AnalysisTaskType.SMART_SUMMARY, unique, snapshots, language, asset.symbol)
        val base = AlgorithmicNlgWriter.writeAssetSynthesis(asset, analysis, unique, pipeline, groundedSources(unique, 5), language, snapshots)
        val swarm = AutonomousQuantSwarmEngine.evaluateSwarm(asset.symbol, snapshots, unique, pipeline.kalmanStates, pipeline.pageRankScores, pipeline.prmValidityScore, pipeline.bayesianBullishPosteriorPct, language)
        val ext = SwarmExtendedAndReadabilityEngine.evaluateExtendedSignals(asset.symbol, swarm, snapshots)
        return SwarmExtendedAndReadabilityEngine.enrichAssetSynthesisReadable(base, swarm, ext, language, null, observedPrice = analysis.lastPrice).copy(
            usedCloudAi = false,
            engineLabel = badge(language, false),
            fallbackReason = null
        )
    }

    /**
     * Synthesizes a concise risk & scenario commentary anchored directly to TimesFM quantile bands
     * (`q10` downside support/stop-loss, `q50` median target, `q90` upside resistance/take-profit)
     * via Gemini cloud AI (`gemini-3.5-flash-lite` / `gemini-3.8-flash`).
     */
    suspend fun analyzeTimesFmQuantileScenario(
        asset: ResolvedAsset,
        forecast: TimesFmForecastResponse,
        language: AppLanguage
    ): Result<TimesFmAiScenarioAnalysis> {
        val last = forecast.forecast.lastOrNull()
            ?: return Result.failure(
                IllegalArgumentException(
                    if (language == AppLanguage.ID) "Data kuantil TimesFM belum tersedia."
                    else "TimesFM quantile forecast is empty."
                )
            )
        val isId = language == AppLanguage.ID
        val sum = forecast.summary
        val fmt: (Double) -> String = { v ->
            when {
                v >= 1000.0 -> String.format(Locale.US, "%.2f", v)
                v >= 10.0 -> String.format(Locale.US, "%.3f", v)
                else -> String.format(Locale.US, "%.4f", v)
            }
        }
        val prompt = if (isId) {
            "Analisis risiko & skenario teknikal ${asset.symbol} untuk horizon +${forecast.horizonDays} bar berdasarkan TimesFM Quantile Forecast (${forecast.engine}): " +
                "HargaSaatIni=${fmt(forecast.latestPrice)}, Sinyal=${sum.signal.name}, " +
                "Target_q50=${fmt(sum.targetPrice)} (ExpReturn=${String.format(Locale.US, "%+.2f%%", sum.expectedReturnPct)}), " +
                "Volatilitas=${String.format(Locale.US, "%.2f%%", sum.volatilityPct)}, " +
                "ZonaInti_q25_q75=[${fmt(last.q25)}..${fmt(last.q75)}], " +
                "DownsideRisk_q10(Support/SL)=${fmt(sum.downsideRiskQ10)}, " +
                "UpsideTarget_q90(Resistance/TP)=${fmt(sum.upsideTargetQ90)}. " +
                "Tulis 2 kalimat Bahasa Indonesia bersih (tanpa markdown ** atau #) yang menjelaskan skenario bullish/bearish, acuan Stop-Loss di q10, dan target Take-Profit di q90."
        } else {
            "Provide a 2-sentence plain-English technical risk & scenario commentary (no markdown ** or #) for ${asset.symbol} over +${forecast.horizonDays} periods from TimesFM Quantile Forecast (${forecast.engine}): " +
                "LatestPrice=${fmt(forecast.latestPrice)}, Signal=${sum.signal.name}, " +
                "Target_q50=${fmt(sum.targetPrice)} (ExpReturn=${String.format(Locale.US, "%+.2f%%", sum.expectedReturnPct)}), " +
                "Volatility=${String.format(Locale.US, "%.2f%%", sum.volatilityPct)}, " +
                "CoreZone_q25_q75=[${fmt(last.q25)}..${fmt(last.q75)}], " +
                "DownsideRisk_q10(Support/SL)=${fmt(sum.downsideRiskQ10)}, " +
                "UpsideTarget_q90(Resistance/TP)=${fmt(sum.upsideTargetQ90)}. " +
                "Cite exact q10 support/stop-loss and q90 resistance/take-profit levels."
        }

        return try {
            awaitAppCheckWarmupIfNeeded()
            val fastCloudRes = if (!quotaRouter.isInProjectBillingCooldown()) {
                try {
                    val (rawText, _) = collectModelStreamText(timesFmScenarioModel, prompt, TIMESFM_CLOUD_TIMEOUT_MS)
                    if (rawText.length >= 20) {
                        quotaRouter.markSuccess(AiModelSlot.LITE)
                        lastCloudErrorSummary = null
                        lastSuccessfulModelLabel = AiModelSlot.LITE.displayName
                        GemmaBackgroundEngine.syncCloudReadinessFromDiagnostics(readyOverride = true)
                        com.example.data.local.AppTelemetryStore.recordCloudOrAiExchange(
                            approxBytes = (prompt.length + rawText.length).toLong().coerceAtLeast(1_024L)
                        )
                        CloudSynthesisResult(slot = AiModelSlot.LITE, text = rawText)
                    } else null
                } catch (tce: TimeoutCancellationException) {
                    currentCoroutineContext().ensureActive()
                    recordCloudError(AiModelSlot.LITE, tce, "analyzeTimesFmQuantileScenario:timeout")
                    null
                } catch (ce: CancellationException) {
                    throw ce
                } catch (e: Throwable) {
                    if (isThinkingConfigUnsupportedError(e)) {
                        val retryText = try {
                            collectModelStreamText(timesFmScenarioNoThinkingModel, prompt, TIMESFM_CLOUD_TIMEOUT_MS).first
                        } catch (innerTce: TimeoutCancellationException) {
                            currentCoroutineContext().ensureActive()
                            ""
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (_: Throwable) {
                            ""
                        }
                        if (retryText.length >= 20) {
                            quotaRouter.markSuccess(AiModelSlot.LITE)
                            lastCloudErrorSummary = null
                            lastSuccessfulModelLabel = AiModelSlot.LITE.displayName
                            GemmaBackgroundEngine.syncCloudReadinessFromDiagnostics(readyOverride = true)
                            CloudSynthesisResult(slot = AiModelSlot.LITE, text = retryText)
                        } else null
                    } else {
                        recordCloudError(AiModelSlot.LITE, e, "analyzeTimesFmQuantileScenario")
                        null
                    }
                }
            } else null

            val cloudRes = fastCloudRes ?: tryRequestCloudSynthesis(
                prompt = prompt,
                preferLiteFirst = false,
                timeoutMs = FALLBACK_ATTEMPT_TIMEOUT_MS,
                maxTokens = 240
            )
            if (cloudRes == null || cloudRes.text.isBlank()) {
                Result.failure(
                    IllegalStateException(buildUserFacingCloudError(isId))
                )
            } else {
                val cleaned = SwarmExtendedAndReadabilityEngine.polishReadable(
                    TextSanitizer.clean(cloudRes.text),
                    language
                )
                Result.success(
                    TimesFmAiScenarioAnalysis(
                        symbol = asset.symbol,
                        horizonDays = forecast.horizonDays,
                        narrative = cleaned,
                        engineLabel = badge(language, true, cloudRes.slot, cloudRes.customEngineLabel),
                        usedCloudAi = true
                    )
                )
            }
        } catch (tce: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Result.failure(IllegalStateException(buildUserFacingCloudError(isId)))
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    suspend fun validateAssetPriceAndCatalyst(
        asset: ResolvedAsset,
        fetchedPrice: Double,
        currencyLabel: String,
        recentHeadlines: List<MarketHeadline>,
        language: AppLanguage,
        snapshots: Map<String, MarketAssetSnapshot> = emptyMap()
    ): Result<AiDataValidation> {
        if (!fetchedPrice.isFinite() || fetchedPrice <= 0.0) {
            return Result.failure(IllegalArgumentException(if (language == AppLanguage.ID) "Harga tidak valid." else "Invalid price."))
        }
        return Result.success(synthesizeStandalonePriceValidation(asset, fetchedPrice, currencyLabel, recentHeadlines, language, snapshots))
    }

    suspend fun validateAssetMarketData(
        asset: ResolvedAsset,
        fetchedPrice: Double,
        currencyLabel: String,
        recentHeadlines: List<MarketHeadline>,
        language: AppLanguage,
        snapshots: Map<String, MarketAssetSnapshot> = emptyMap()
    ): Result<AiDataValidation> = validateAssetPriceAndCatalyst(
        asset = asset,
        fetchedPrice = fetchedPrice,
        currencyLabel = currencyLabel,
        recentHeadlines = recentHeadlines,
        language = language,
        snapshots = snapshots
    )

    @JvmOverloads
    internal fun synthesizeStandalonePriceValidation(
        asset: ResolvedAsset,
        fetchedPrice: Double,
        currencyLabel: String,
        recentHeadlines: List<MarketHeadline>,
        language: AppLanguage,
        snapshots: Map<String, MarketAssetSnapshot> = emptyMap()
    ): AiDataValidation {
        val unique = dedupHeadlines(recentHeadlines)
        val baseVal = AlgorithmicNlgWriter.writePriceValidation(asset, fetchedPrice, currencyLabel, unique, language, snapshots)
        val pipeline = MetaAlgorithmEngine.runPipeline(
            rawQuery = "Price validation ${asset.symbol}",
            taskType = AnalysisTaskType.PRICE_VALIDATION,
            headlines = unique,
            snapshots = snapshots,
            language = language,
            targetAssetSymbol = asset.symbol
        )
        val swarm = AutonomousQuantSwarmEngine.evaluateSwarm(
            targetSymbol = asset.symbol,
            snapshots = snapshots,
            headlines = unique,
            kalmanStates = pipeline.kalmanStates,
            pageRankScores = pipeline.pageRankScores,
            prmValidityScore = pipeline.prmValidityScore,
            baseBullishPosteriorPct = pipeline.bayesianBullishPosteriorPct,
            language = language
        )
        val ext = SwarmExtendedAndReadabilityEngine.evaluateExtendedSignals(asset.symbol, swarm, snapshots)
        val extra = if (language == AppLanguage.ID) {
            " Harga wajar terverifikasi (${ext.calibratedBullishPct}% peluang positif, pita konformal ${fmt2(swarm.conformalLowerPrice)}–${fmt2(swarm.conformalUpperPrice)})."
        } else {
            " Verified (${ext.calibratedBullishPct}% bullish posterior, conformal band ${fmt2(swarm.conformalLowerPrice)}–${fmt2(swarm.conformalUpperPrice)})."
        }
        return baseVal.copy(note = SwarmExtendedAndReadabilityEngine.polishReadable(baseVal.note + extra, language))
    }

    suspend fun generatePortfolioRebalanceAdvice(
        plan: PortfolioRebalancePlan,
        recentHeadlines: List<MarketHeadline>,
        usdToIdrRate: Double,
        strategyMode: StrategyMode,
        language: AppLanguage,
        snapshots: Map<String, MarketAssetSnapshot> = emptyMap(),
        onProgress: ((AiProcessingProgress) -> Unit)? = null
    ): Result<AiRebalanceAdvice> = runCatching {
        AutonomousLearningBrainEngine.latestPortfolioPlan = plan
        if (usdToIdrRate > 1_000.0) AutonomousLearningBrainEngine.latestUsdIdrRate = usdToIdrRate
        val started = System.currentTimeMillis()
        val steps = AiProcessingTemplates.portfolioRebalanceSteps(language)
        onProgress?.invoke(AiProcessingTemplates.build(AiProcessingTaskKind.PORTFOLIO_REBALANCE, steps, 0, badge(language, false), startedAtMillis = started))
        val baseAdvice = generateAlgorithmicRebalanceAdvice(plan, recentHeadlines, usdToIdrRate, strategyMode, language, snapshots)
        val unique = dedupHeadlines(recentHeadlines)
        onProgress?.invoke(AiProcessingTemplates.build(AiProcessingTaskKind.PORTFOLIO_REBALANCE, steps, (steps.lastIndex - 1).coerceAtLeast(0), badge(language, false), startedAtMillis = started))
        val complexity = MetaAlgorithmEngine.assessTaskComplexity(
            taskType = AnalysisTaskType.PORTFOLIO_REBALANCE,
            headlineCount = unique.size,
            snapshotCount = snapshots.size,
            actionCount = plan.buyCount + plan.sellCount
        )
        val topActions = plan.recommendations.filter { it.action != com.example.domain.RebalanceAction.HOLD }
            .take(3)
            .joinToString(", ") { "${it.action.name} ${it.asset.symbol} (${String.format(Locale.US, "%+.1f%%", it.driftPct)})" }
        val gemmaRiskGuard = GemmaBackgroundEngine.getRebalanceMacroNote(language == AppLanguage.ID)
            ?: GemmaBackgroundEngine.getBackgroundDigest(language == AppLanguage.ID)?.let { " ($it)" }
            ?: ""
        val prompt = if (language == AppLanguage.ID) {
            "Perhalus 1-2 kalimat strategi utama rebalancing portofolio (Bahasa Indonesia polos tanpa markdown ** atau #, jangan sebut Machine Learning/ML). Aksi: $topActions.$gemmaRiskGuard Ringkasan: ${baseAdvice.headlineStrategy.take(250)}"
        } else {
            "Refine into 1-2 crisp plain-English strategy sentences (no markdown ** or #, never say Machine Learning/ML) for portfolio rebalance. Actions: $topActions.$gemmaRiskGuard Draft: ${baseAdvice.headlineStrategy.take(250)}"
        }
        val cloudRes = tryRequestCloudSynthesis(
            prompt = prompt,
            preferLiteFirst = true,
            timeoutMs = REBALANCE_CLOUD_TIMEOUT_MS,
            maxTokens = 180
        )
        onProgress?.invoke(AiProcessingTemplates.build(AiProcessingTaskKind.PORTFOLIO_REBALANCE, steps, steps.lastIndex, badge(language, cloudRes != null, cloudRes?.slot, cloudRes?.customEngineLabel), startedAtMillis = started))
        if (cloudRes != null) {
            val cleaned = SwarmExtendedAndReadabilityEngine.polishReadable(TextSanitizer.clean(cloudRes.text), language)
            if (isAcceptableCloudText(cleaned, minChars = 24)) {
                baseAdvice.copy(
                    headlineStrategy = cleaned,
                    usedCloudAi = true,
                    engineLabel = badge(language, true, cloudRes.slot, cloudRes.customEngineLabel)
                )
            } else {
                com.example.domain.AdaptiveMlLearningEngine.recordBlunderPrevented()
                baseAdvice.copy(
                    usedCloudAi = false,
                    engineLabel = badge(language, false)
                )
            }
        } else {
            baseAdvice.copy(
                usedCloudAi = false,
                engineLabel = badge(language, false)
            )
        }
    }

    @JvmOverloads
    fun generateAlgorithmicRebalanceAdvice(
        plan: PortfolioRebalancePlan,
        recentHeadlines: List<MarketHeadline>,
        usdToIdrRate: Double,
        strategyMode: StrategyMode,
        language: AppLanguage,
        snapshots: Map<String, MarketAssetSnapshot> = emptyMap()
    ): AiRebalanceAdvice {
        AutonomousLearningBrainEngine.latestPortfolioPlan = plan
        if (usdToIdrRate > 1_000.0) AutonomousLearningBrainEngine.latestUsdIdrRate = usdToIdrRate
        val unique = dedupHeadlines(recentHeadlines)
        val topSym = plan.recommendations.firstOrNull()?.asset?.symbol
        val pipeline = MetaAlgorithmEngine.runPipeline("Portfolio rebalance", AnalysisTaskType.PORTFOLIO_REBALANCE, unique, snapshots, language, topSym)
        val base = AlgorithmicNlgWriter.writePortfolioRebalanceAdvice(plan, unique, usdToIdrRate, strategyMode, pipeline, language, snapshots)
        val swarm = AutonomousQuantSwarmEngine.evaluateSwarm(topSym, snapshots, unique, pipeline.kalmanStates, pipeline.pageRankScores, pipeline.prmValidityScore, pipeline.bayesianBullishPosteriorPct, language)
        val ext = SwarmExtendedAndReadabilityEngine.evaluateExtendedSignals(topSym, swarm, snapshots)
        val hrpGuide = SwarmExtendedAndReadabilityEngine.computeHrpPortfolioGuide(plan, snapshots, language)
        val mlSnap = com.example.domain.AdaptiveMlLearningEngine.getCalibrationSnapshot()
        val fpDampFactor = if (mlSnap.falsePositiveRatePct >= 28) 0.85 else 1.0
        val calibratedKellyPct = (ext.safeKellyPct * fpDampFactor).coerceIn(2.0, 25.0)
        val macroShield = if (language == AppLanguage.ID) {
            " Batas Alokasi Risiko: Maksimal porsi per aset ${String.format(Locale.US, "%.1f", calibratedKellyPct)}% (${ext.macroNoteId})."
        } else {
            " Risk Sizing Cap: Max ${String.format(Locale.US, "%.1f", calibratedKellyPct)}% sizing (${ext.macroNoteEn})."
        }
        return base.copy(
            volatilityBrief = SwarmExtendedAndReadabilityEngine.polishReadable(base.volatilityBrief + " " + hrpGuide, language),
            buySellSequence = SwarmExtendedAndReadabilityEngine.polishReadable(base.buySellSequence, language),
            riskControl = SwarmExtendedAndReadabilityEngine.polishReadable(base.riskControl + macroShield, language),
            usedCloudAi = false,
            engineLabel = badge(language, false),
            fallbackReason = null
        )
    }

    @JvmOverloads
    fun generateAlgorithmicResearchReport(
        question: String,
        liveMarketContext: String,
        liveHeadlines: List<MarketHeadline>,
        language: AppLanguage,
        snapshots: Map<String, MarketAssetSnapshot> = emptyMap(),
        fallbackReason: String? = null,
        depthOverride: AlgorithmicNlgWriter.ResponseDepthProfile? = null,
        focusedHeadline: MarketHeadline? = null,
        critiqueCode: String? = null,
        customNote: String? = null,
        tvBySymbol: Map<String, com.example.domain.TradingViewScannerFundamentals> = emptyMap()
    ): String {
        val unique = dedupHeadlines(liveHeadlines)
        val searchQ = if (!customNote.isNullOrBlank()) "$question $customNote" else question
        val targetSym = focusedHeadline?.relatedSymbol?.takeIf { it.isNotBlank() }
            ?: AlgorithmicNlgWriter.findExampleSnapshotForQuery(searchQ, snapshots)?.asset?.symbol
        val scope = AlgorithmicNlgWriter.classifyResearchQuery(question, snapshots)
        val pipeline = MetaAlgorithmEngine.runPipeline(question, AnalysisTaskType.LIVE_TOPIC_RESEARCH, unique, snapshots, language, targetSym)

        // Always synthesize directly from live market data, regional NLU parser, and Google News RSS
        // (never hijack live market questions into static canned PretrainedLocalLmEngine paragraphs)
        val baseReport = AlgorithmicNlgWriter.writeResearchReport(
            question = question,
            liveMarketContext = liveMarketContext,
            liveHeadlines = unique,
            snapshots = snapshots,
            pipeline = pipeline,
            language = language,
            fallbackReason = fallbackReason,
            depthOverride = depthOverride,
            focusedHeadline = focusedHeadline,
            critiqueCode = critiqueCode,
            customNote = customNote
        )

        if (scope == AlgorithmicNlgWriter.ResearchQueryScope.DISALLOWED_UNSAFE || scope == AlgorithmicNlgWriter.ResearchQueryScope.OUT_OF_SCOPE_GENERAL) {
            return baseReport
        }
        val targetSnap = targetSym?.let { sym ->
            snapshots.values.firstOrNull { it.asset.symbol.equals(sym, ignoreCase = true) }
        }
        val lowerSearchQ = searchQ.lowercase(Locale.US)
        val hasCapitalOrPortfolioQuery = Regex(
            "\\b(\\d+(?:[.,]\\d+)?\\s*(juta|jt|miliar|milyar|ribu|lot)|rp\\s*\\d+|modal|portofolio|portfolio|average\\s*down|nyangkut)\\b",
            RegexOption.IGNORE_CASE
        ).containsMatchIn(searchQ)
        val wantsCustomFormula = lowerSearchQ.contains("rumus") || lowerSearchQ.contains("ciptakan") ||
            lowerSearchQ.contains("algoritma sendiri") || lowerSearchQ.contains("buatkan algoritma") ||
            lowerSearchQ.contains("custom formula") || lowerSearchQ.contains("invent")

        val capitalMathBlock = if (hasCapitalOrPortfolioQuery) {
            AutonomousLearningBrainEngine.buildPortfolioAndCapitalMathSection(
                question = searchQ,
                targetAsset = targetSnap?.asset,
                livePrice = targetSnap?.lastPrice,
                language = language
            ).takeIf { it.isNotBlank() }
        } else null

        val effectiveDepth = AlgorithmicNlgWriter.inferResponseDepthProfile(
            question = question,
            angle = com.example.domain.LocalNewsDigestEngine.detectQuestionAngle(question),
            depthOverride = depthOverride
        )
        val isShortDirect = (effectiveDepth == AlgorithmicNlgWriter.ResponseDepthProfile.SHORT_DIRECT ||
            critiqueCode == com.example.domain.MlFeedbackCritique.TOO_LONG.code) &&
            scope != AlgorithmicNlgWriter.ResearchQueryScope.METHODOLOGY_OR_CALCULATION

        val swarm = AutonomousQuantSwarmEngine.evaluateSwarm(
            targetSymbol = targetSym,
            snapshots = snapshots,
            headlines = unique,
            kalmanStates = pipeline.kalmanStates,
            pageRankScores = pipeline.pageRankScores,
            prmValidityScore = pipeline.prmValidityScore,
            baseBullishPosteriorPct = pipeline.bayesianBullishPosteriorPct,
            language = language
        )
        val formulaSym = targetSym ?: targetSnap?.asset?.symbol ?: "IHSG"
        val evolvedAlgo = AutonomousLearningBrainEngine.evolveCustomAlgorithmForAsset(
            symbol = formulaSym,
            snap = targetSnap,
            swarm = swarm,
            tvData = tvBySymbol[formulaSym.uppercase(Locale.US)]
        )
        val evolvedFormulaBlock = if (wantsCustomFormula) {
            if (language == AppLanguage.ID) {
                "Algoritma Khusus Hasil Uji Walk-Forward ($formulaSym — ${evolvedAlgo.formulaName}):\n" +
                    "• Persamaan: ${evolvedAlgo.mathematicalEquation} (win-rate historis ${evolvedAlgo.walkForwardWinRatePct}%, Profit Factor ${fmt2(evolvedAlgo.profitFactor)}x).\n" +
                    "• Sinyal: ${evolvedAlgo.signalVerdictId} | Entry ${fmt2(evolvedAlgo.entryPrice)} | Stop Loss ${fmt2(evolvedAlgo.stopLossPrice)} | TP1 ${fmt2(evolvedAlgo.takeProfit1)} / TP2 ${fmt2(evolvedAlgo.takeProfit2)}."
            } else {
                "Walk-Forward Evolved Formula ($formulaSym — ${evolvedAlgo.formulaName}):\n" +
                    "• Equation: ${evolvedAlgo.mathematicalEquation} (historical win-rate ${evolvedAlgo.walkForwardWinRatePct}%, Profit Factor ${fmt2(evolvedAlgo.profitFactor)}x).\n" +
                    "• Signal: ${evolvedAlgo.signalVerdictEn} | Entry ${fmt2(evolvedAlgo.entryPrice)} | Stop Loss ${fmt2(evolvedAlgo.stopLossPrice)} | TP1 ${fmt2(evolvedAlgo.takeProfit1)} / TP2 ${fmt2(evolvedAlgo.takeProfit2)}."
            }
        } else null

        val decomposedClauses = AutonomousLearningBrainEngine.decomposeUserQuestionIntoClauses(
            question = question,
            customNote = customNote,
            knownSymbols = snapshots.values.map { it.asset.symbol }.toSet()
        )
        val decomposedAnswersBlock = if (decomposedClauses.size >= 2 || !customNote.isNullOrBlank()) {
            AutonomousLearningBrainEngine.buildSubQuestionAnswersSection(
                subQuestions = decomposedClauses,
                snapshots = snapshots,
                tvBySymbol = tvBySymbol,
                headlines = unique,
                language = language
            )
        } else null

        var refinedReport = baseReport
        if (!decomposedAnswersBlock.isNullOrBlank()) {
            decomposedAnswersBlock.lines().filter { it.isNotBlank() }.forEach { line ->
                refinedReport = UnifiedQuantFormulaEngine.insertBulletIntoTargetSection(
                    report = refinedReport,
                    targetSectionIndex = 1,
                    bulletLine = line
                )
            }
        }
        if (!evolvedFormulaBlock.isNullOrBlank()) {
            evolvedFormulaBlock.lines().filter { it.isNotBlank() }.forEach { line ->
                refinedReport = UnifiedQuantFormulaEngine.insertBulletIntoTargetSection(
                    report = refinedReport,
                    targetSectionIndex = 3,
                    bulletLine = line
                )
            }
        }
        if (!capitalMathBlock.isNullOrBlank()) {
            capitalMathBlock.lines().filter { it.isNotBlank() }.forEach { line ->
                refinedReport = UnifiedQuantFormulaEngine.insertBulletIntoTargetSection(
                    report = refinedReport,
                    targetSectionIndex = 4,
                    bulletLine = line
                )
            }
        }

        if (isShortDirect || scope == AlgorithmicNlgWriter.ResearchQueryScope.METHODOLOGY_OR_CALCULATION) {
            return SwarmExtendedAndReadabilityEngine.formatEnhancedClarityText(refinedReport.trimEnd(), language)
        }

        // Retrieve context-aware causal knowledge & live telemetry from the 64D Hybrid Dense + BM25F RAG Vector Store
        // and place it cleanly in Section 2 (Catalysts & Knowledge Synthesis) — never inside Section 4 (Pilihan Eksekusi)
        val ragResult = com.example.domain.LocalVectorRagEngine.retrieveAndSynthesizeRagContext(
            question = question,
            customNote = customNote,
            snapshots = snapshots,
            headlines = unique,
            language = language,
            topK = 4
        )
        val ragBullets = if (language == AppLanguage.ID) ragResult.ragEvidenceBulletsId else ragResult.ragEvidenceBulletsEn
        ragBullets.take(2).forEach { ragBullet ->
            refinedReport = UnifiedQuantFormulaEngine.insertBulletIntoTargetSection(
                report = refinedReport,
                targetSectionIndex = 2,
                bulletLine = ragBullet
            )
        }

        val ext = SwarmExtendedAndReadabilityEngine.evaluateExtendedSignals(targetSym, swarm, snapshots)

        // Add crisp 10-Algorithm Quantitative Consensus bullet into Section 3 (Quantitative & Technical Data)
        val ouPartId = if (swarm.ouEquilibriumPrice > 0.0) ", nilai wajar Ornstein-Uhlenbeck ${fmt2(swarm.ouEquilibriumPrice)}, koridor Conformal 90% (${fmt2(swarm.conformalLowerPrice)}–${fmt2(swarm.conformalUpperPrice)})" else ""
        val ouPartEn = if (swarm.ouEquilibriumPrice > 0.0) ", Ornstein-Uhlenbeck equilibrium ${fmt2(swarm.ouEquilibriumPrice)}, 90% Conformal corridor (${fmt2(swarm.conformalLowerPrice)}–${fmt2(swarm.conformalUpperPrice)})" else ""
        val quantConsensusBullet = if (language == AppLanguage.ID) {
            "• Konsensus 10-Algoritma Kuantitatif: Probabilitas arah positif ${swarm.swarmBullishPosteriorPct}% (kesepakatan antar-node ${swarm.interAgentAgreementPct}%)$ouPartId, sinyal formula Walk-Forward ${evolvedAlgo.formulaName} (${evolvedAlgo.signalVerdictId}, win-rate ${evolvedAlgo.walkForwardWinRatePct}%), dan porsi alokasi Quarter-Kelly optimal ${String.format(Locale.US, "%.1f", swarm.recommendedKellyCapPct)}% ekuitas."
        } else {
            "• 10-Algorithm Quantitative Consensus: Bullish posterior ${swarm.swarmBullishPosteriorPct}% (${swarm.interAgentAgreementPct}% node agreement)$ouPartEn, Walk-Forward formula ${evolvedAlgo.formulaName} (${evolvedAlgo.signalVerdictEn}, ${evolvedAlgo.walkForwardWinRatePct}% win-rate), and optimal Quarter-Kelly sizing at ${String.format(Locale.US, "%.1f", swarm.recommendedKellyCapPct)}% of equity."
        }
        refinedReport = UnifiedQuantFormulaEngine.insertBulletIntoTargetSection(
            report = refinedReport,
            targetSectionIndex = 3,
            bulletLine = quantConsensusBullet
        )

        if (ext.fomcShieldActive) {
            val shieldBullet = if (language == AppLanguage.ID) {
                "• Perisai Makro Aktif: ${ext.macroNoteId} — batas risiko disarankan maks ${String.format(Locale.US, "%.1f", ext.safeKellyPct)}% per posisi."
            } else {
                "• Active Macro Shield: ${ext.macroNoteEn} — keep per-position sizing capped near ${String.format(Locale.US, "%.1f", ext.safeKellyPct)}%."
            }
            refinedReport = UnifiedQuantFormulaEngine.insertBulletIntoTargetSection(
                report = refinedReport,
                targetSectionIndex = 4,
                bulletLine = shieldBullet
            )
        }
        return SwarmExtendedAndReadabilityEngine.formatEnhancedClarityText(refinedReport, language)
    }

    @JvmOverloads
    fun streamMarketResearch(
        question: String,
        liveMarketContext: String,
        liveHeadlines: List<MarketHeadline>,
        language: AppLanguage,
        snapshots: Map<String, MarketAssetSnapshot> = emptyMap(),
        depthOverride: AlgorithmicNlgWriter.ResponseDepthProfile? = null,
        focusedHeadline: MarketHeadline? = null,
        feedbackCritique: String? = null,
        previousAnswer: String? = null,
        onProgress: ((AiProcessingProgress) -> Unit)? = null,
        critiqueCode: String? = null,
        customNote: String? = null
    ): Flow<ResearchStreamUpdate> = flow {
        val started = System.currentTimeMillis()
        val steps = AiProcessingTemplates.liveResearchSteps(language)
        val unique = dedupHeadlines(liveHeadlines)
        var mergedSources = groundedSources(unique, 6)
        val isFeedbackRevision = !feedbackCritique.isNullOrBlank() ||
            !critiqueCode.isNullOrBlank() ||
            !customNote.isNullOrBlank()

        // 100% Real Damerau-Levenshtein Query & Ticker Autocorrector before RAG/NLP/NLG
        val autocorrected = com.example.domain.CognitiveSelfLearningAndAutocorrectEngine.autocorrectQuery(
            rawQuery = question,
            snapshots = snapshots
        )
        val effectiveQuestion = autocorrected.correctedQuery.ifBlank { question }
        val effectiveCustomNote = customNote?.takeIf { it.isNotBlank() }?.let { note ->
            com.example.domain.CognitiveSelfLearningAndAutocorrectEngine.autocorrectQuery(note, snapshots).correctedQuery.ifBlank { note }
        }

        val combinedLearningQuery = listOfNotNull(
            effectiveQuestion.takeIf { it.isNotBlank() },
            effectiveCustomNote?.takeIf { it.isNotBlank() }
        ).joinToString(" ")
        com.example.domain.AdaptiveMlLearningEngine.learnFromMarketCorpus(
            headlines = unique,
            snapshots = snapshots,
            queryText = combinedLearningQuery
        )

        val canonicalSig = ResearchNlpAndGroundingEngine.buildCanonicalSignature(
            question = effectiveQuestion,
            snapshots = snapshots,
            focusedHeadline = focusedHeadline,
            language = language,
            depthOverride = depthOverride,
            critiqueCode = critiqueCode,
            customNote = effectiveCustomNote
        )

        // Sub-5ms consistency cache hit for semantically identical or rephrased questions
        if (!isFeedbackRevision && previousAnswer == null) {
            val cached = ResearchNlpAndGroundingEngine.getCachedReport(canonicalSig.key)
            if (cached != null) {
                emit(
                    ResearchStreamUpdate(
                        text = cached.text,
                        sources = cached.sources.ifEmpty { mergedSources },
                        isComplete = true,
                        usedCloudAi = cached.usedCloudAi,
                        engineLabel = cached.engineLabel,
                        fallbackReason = null
                    )
                )
                return@flow
            }
        }

        onProgress?.invoke(
            AiProcessingTemplates.build(
                taskKind = AiProcessingTaskKind.LIVE_RESEARCH,
                steps = steps,
                stepIndex = 0,
                activeEngineLabel = badge(language, false),
                startedAtMillis = started
            )
        )

        val rawLocalBody = generateAlgorithmicResearchReport(
            question = effectiveQuestion,
            liveMarketContext = liveMarketContext,
            liveHeadlines = unique,
            language = language,
            snapshots = snapshots,
            fallbackReason = null,
            depthOverride = canonicalSig.depth,
            focusedHeadline = focusedHeadline,
            critiqueCode = critiqueCode,
            customNote = effectiveCustomNote
        )
        val scope = canonicalSig.scope
        val localTargetSym = focusedHeadline?.relatedSymbol?.takeIf { it.isNotBlank() }
            ?: canonicalSig.canonicalSymbols.firstOrNull()
        val localTargetSnap = localTargetSym?.let { sym ->
            snapshots.values.firstOrNull { it.asset.symbol.equals(sym, ignoreCase = true) }
        }
        val localBody = com.example.domain.CognitiveSelfLearningAndAutocorrectEngine.selfCorrectDraftAnswer(
            draft = rawLocalBody,
            question = effectiveQuestion,
            expectedSymbol = localTargetSym,
            targetSnapshot = localTargetSnap,
            language = language,
            isFinanceScope = scope == AlgorithmicNlgWriter.ResearchQueryScope.FINANCE_MARKET,
            allowAlgorithmicTerms = scope == AlgorithmicNlgWriter.ResearchQueryScope.METHODOLOGY_OR_CALCULATION
        ).correctedText
        val isShortDirect = critiqueCode == com.example.domain.MlFeedbackCritique.TOO_LONG.code ||
            canonicalSig.depth == AlgorithmicNlgWriter.ResponseDepthProfile.SHORT_DIRECT

        var activeText = localBody
        var usedHybrid = false
        var activeSlot: AiModelSlot? = null
        var activeCustomBadge: String? = null
        val canTryHybrid = scope == AlgorithmicNlgWriter.ResearchQueryScope.FINANCE_MARKET ||
            scope == AlgorithmicNlgWriter.ResearchQueryScope.METHODOLOGY_OR_CALCULATION ||
            isFeedbackRevision

        // Immediate single-frame render for near-zero perceived latency
        emit(
            ResearchStreamUpdate(
                text = localBody,
                sources = mergedSources,
                isComplete = !canTryHybrid,
                usedCloudAi = false,
                engineLabel = badge(language, false),
                fallbackReason = null
            )
        )

        if (canTryHybrid) {
            onProgress?.invoke(
                AiProcessingTemplates.build(
                    taskKind = AiProcessingTaskKind.LIVE_RESEARCH,
                    steps = steps,
                    stepIndex = (steps.size - 2).coerceAtLeast(0),
                    activeEngineLabel = badge(language, false),
                    startedAtMillis = started
                )
            )

            val searchQ = if (!effectiveCustomNote.isNullOrBlank()) "$effectiveQuestion $effectiveCustomNote" else effectiveQuestion
            val targetSym = focusedHeadline?.relatedSymbol?.takeIf { it.isNotBlank() }
                ?: AlgorithmicNlgWriter.findExampleSnapshotForQuery(searchQ, snapshots)?.asset?.symbol
            val targetSnap = targetSym?.let { sym ->
                snapshots.values.firstOrNull { it.asset.symbol.equals(sym, ignoreCase = true) }
            }
            // Live Self-Hosted Brain Enrichment: Word-by-Word Regional & Multi-Clause Decomposition,
            // Google News/Web Search RSS, TradingView Global Scanner fundamentals, Yahoo 3-mo OHLCV,
            // Walk-Forward evolved algorithm formula, and IDR capital/lot/average-down math.
            val liveEnrichment = runCatching {
                AutonomousLearningBrainEngine.enrichResearchWithLiveBrain(
                    question = effectiveQuestion,
                    targetAsset = targetSnap?.asset,
                    snapshots = snapshots,
                    liveHeadlines = unique,
                    language = language,
                    timeoutMs = 3_400L,
                    customNote = effectiveCustomNote
                )
            }.getOrNull()

            if (liveEnrichment != null && liveEnrichment.discoveredSources.isNotEmpty()) {
                mergedSources = (liveEnrichment.discoveredSources + mergedSources)
                    .distinctBy { it.url.trim().lowercase(Locale.US) }
                    .take(6)
            }

            val enrichedSnapshots = liveEnrichment?.enrichedSnapshots ?: snapshots
            val enrichedHeadlines = if (liveEnrichment != null && liveEnrichment.freshHeadlines.isNotEmpty()) {
                (liveEnrichment.freshHeadlines + unique).distinctBy { it.title.trim().lowercase(Locale.US) }.take(12)
            } else unique

            // Re-synthesize self-hosted report with newly fetched Google News RSS headlines, live regional snapshots & TradingView fundamentals
            var enrichedLocalBody = if (liveEnrichment != null && (liveEnrichment.freshHeadlines.isNotEmpty() || enrichedSnapshots.size > snapshots.size || liveEnrichment.tvBySymbol.isNotEmpty())) {
                generateAlgorithmicResearchReport(
                    question = effectiveQuestion,
                    liveMarketContext = liveMarketContext,
                    liveHeadlines = enrichedHeadlines,
                    language = language,
                    snapshots = enrichedSnapshots,
                    fallbackReason = null,
                    depthOverride = canonicalSig.depth,
                    focusedHeadline = focusedHeadline,
                    critiqueCode = critiqueCode,
                    customNote = effectiveCustomNote,
                    tvBySymbol = liveEnrichment.tvBySymbol
                )
            } else {
                localBody
            }

            if (liveEnrichment != null) {
                liveEnrichment.wikiInsightSection?.takeIf { it.isNotBlank() }?.let { wikiLine ->
                    enrichedLocalBody = UnifiedQuantFormulaEngine.insertBulletIntoTargetSection(
                        report = enrichedLocalBody,
                        targetSectionIndex = 1,
                        bulletLine = wikiLine
                    )
                }
                liveEnrichment.googleWebDigestSection?.takeIf { it.isNotBlank() && !enrichedLocalBody.contains("Konsensus Mesin Pencari") && !enrichedLocalBody.contains("Google Search Engine Consensus") }?.let { googleBlock ->
                    // Only insert the concise 1-line Google Search sentiment summary into Section 2 (Catalysts & News), never into Section 4 (Pilihan Eksekusi)
                    googleBlock.lines().firstOrNull { it.isNotBlank() }?.let { summaryLine ->
                        enrichedLocalBody = UnifiedQuantFormulaEngine.insertBulletIntoTargetSection(
                            report = enrichedLocalBody,
                            targetSectionIndex = 2,
                            bulletLine = summaryLine
                        )
                    }
                }
                liveEnrichment.fundamentalsSection?.takeIf { it.isNotBlank() && !enrichedLocalBody.contains("TradingView") }?.let { fundLine ->
                    enrichedLocalBody = UnifiedQuantFormulaEngine.insertBulletIntoTargetSection(
                        report = enrichedLocalBody,
                        targetSectionIndex = 3,
                        bulletLine = fundLine
                    )
                }
                liveEnrichment.capitalAndPortfolioSection?.takeIf { it.isNotBlank() && !enrichedLocalBody.contains("Kalkulasi Modal") && !enrichedLocalBody.contains("Capital & Lot") }?.let { capBlock ->
                    capBlock.lines().filter { it.isNotBlank() }.forEach { line ->
                        val bullet = if (line.startsWith("•")) line else "• $line"
                        enrichedLocalBody = UnifiedQuantFormulaEngine.insertBulletIntoTargetSection(
                            report = enrichedLocalBody,
                            targetSectionIndex = 4,
                            bulletLine = bullet
                        )
                    }
                }
                activeText = SwarmExtendedAndReadabilityEngine.formatEnhancedClarityText(enrichedLocalBody, language)
                if (activeText != localBody) {
                    emit(
                        ResearchStreamUpdate(
                            text = activeText,
                            sources = mergedSources,
                            isComplete = false,
                            usedCloudAi = false,
                            engineLabel = badge(language, false),
                            fallbackReason = null
                        )
                    )
                }
            }

            onProgress?.invoke(
                AiProcessingTemplates.build(
                    taskKind = AiProcessingTaskKind.LIVE_RESEARCH,
                    steps = steps,
                    stepIndex = steps.lastIndex,
                    activeEngineLabel = badge(language, false),
                    startedAtMillis = started
                )
            )

            val resolvedTargetSym = targetSym
                ?: liveEnrichment?.decomposedSubQuestions?.flatMap { it.detectedSymbols }?.firstOrNull()
            val resolvedTargetSnap = resolvedTargetSym?.let { sym ->
                enrichedSnapshots.values.firstOrNull { it.asset.symbol.equals(sym, ignoreCase = true) }
            } ?: targetSnap

            val pipeline = MetaAlgorithmEngine.runPipeline(
                rawQuery = searchQ,
                taskType = AnalysisTaskType.LIVE_TOPIC_RESEARCH,
                headlines = enrichedHeadlines,
                snapshots = enrichedSnapshots,
                language = language,
                targetAssetSymbol = resolvedTargetSym
            )
            val reconciledBullishPct = pipeline.bayesianBullishPosteriorPct.coerceIn(12, 88)
            val snapMetrics = resolvedTargetSnap?.takeIf { it.lastPrice > 0.0 }?.let { UnifiedQuantFormulaEngine.computeSnapshotMetrics(it) }
            val verifiedFactSheetId = buildString {
                append("FAKTA_KUANTITATIF_TERVERIFIKASI (${resolvedTargetSym ?: "PASAR"}): ")
                if (snapMetrics != null) {
                    val s = snapMetrics.symbol
                    append("Harga=${UnifiedQuantFormulaEngine.fmtPriceCompact(snapMetrics.lastPrice, s)} (${String.format(Locale.US, "%+.2f%%", snapMetrics.changePercent)}), ")
                    append("EMA20=${UnifiedQuantFormulaEngine.fmtPriceCompact(snapMetrics.ema20, s)}, ")
                    append("Support=${UnifiedQuantFormulaEngine.fmtPriceCompact(snapMetrics.support, s)}, ")
                    append("Resistance=${UnifiedQuantFormulaEngine.fmtPriceCompact(snapMetrics.resistance, s)}, ")
                    append("RSI14=${String.format(Locale.US, "%.1f", snapMetrics.rsi14)}. ")
                }
                append("PeluangArahTerpadu=${reconciledBullishPct}% bullish.")
            }
            val verifiedFactSheetEn = buildString {
                append("VERIFIED_QUANT_FACTS (${resolvedTargetSym ?: "MARKET"}): ")
                if (snapMetrics != null) {
                    val s = snapMetrics.symbol
                    append("Spot=${UnifiedQuantFormulaEngine.fmtPriceCompact(snapMetrics.lastPrice, s)} (${String.format(Locale.US, "%+.2f%%", snapMetrics.changePercent)}), ")
                    append("EMA20=${UnifiedQuantFormulaEngine.fmtPriceCompact(snapMetrics.ema20, s)}, ")
                    append("Support=${UnifiedQuantFormulaEngine.fmtPriceCompact(snapMetrics.support, s)}, ")
                    append("Resistance=${UnifiedQuantFormulaEngine.fmtPriceCompact(snapMetrics.resistance, s)}, ")
                    append("RSI14=${String.format(Locale.US, "%.1f", snapMetrics.rsi14)}. ")
                }
                append("UnifiedBullishPosterior=${reconciledBullishPct}%.")
            }

            val ragEnriched = com.example.domain.LocalVectorRagEngine.retrieveAndSynthesizeRagContext(
                question = question,
                customNote = customNote,
                snapshots = enrichedSnapshots,
                headlines = enrichedHeadlines,
                language = language,
                topK = 5
            )
            val ragPromptBlock = if (language == AppLanguage.ID) ragEnriched.ragPromptContextBlockId else ragEnriched.ragPromptContextBlockEn

            val newsSnippet = (listOfNotNull(focusedHeadline) + enrichedHeadlines).distinctBy { it.title }.take(5)
                .joinToString(" | ") { "${it.title} (${it.sentiment.name})" }
            val gemmaHotInsight = GemmaBackgroundEngine.getHotInsightForSymbol(resolvedTargetSym, language == AppLanguage.ID)
            val researchQuantJson = resolvedTargetSym?.let { sym ->
                val resSwarm = AutonomousQuantSwarmEngine.evaluateSwarm(
                    targetSymbol = sym,
                    snapshots = enrichedSnapshots,
                    headlines = enrichedHeadlines,
                    kalmanStates = pipeline.kalmanStates,
                    pageRankScores = pipeline.pageRankScores,
                    prmValidityScore = pipeline.prmValidityScore,
                    baseBullishPosteriorPct = null,
                    language = language
                )
                var resExt = SwarmExtendedAndReadabilityEngine.evaluateExtendedSignals(sym, resSwarm, enrichedSnapshots)
                if (resExt.needsCloudArbitration) {
                    arbitrateCloudCatalyst(
                        symbol = sym,
                        headlines = enrichedHeadlines,
                        bocpdProb = resExt.bocpdProb,
                        vpinHawkesDivergence = resSwarm.newsVsFlowDivergence,
                        language = language
                    )
                    resExt = SwarmExtendedAndReadabilityEngine.evaluateExtendedSignals(sym, resSwarm, enrichedSnapshots)
                }
                "QUANT_CONTEXT_JSON: " + QuantitativeAiContextBridge.buildStructuredQuantAiJson(
                    symbol = sym,
                    analysis = null,
                    swarm = resSwarm,
                    ext = resExt,
                    snapshots = enrichedSnapshots,
                    headlines = enrichedHeadlines,
                    language = language
                )
            }
            val liveBrainExtras = listOfNotNull(
                gemmaHotInsight,
                researchQuantJson,
                ragPromptBlock.takeIf { it.isNotBlank() },
                liveEnrichment?.subQuestionDecompositionSection,
                liveEnrichment?.googleWebDigestSection,
                liveEnrichment?.fundamentalsSection,
                liveEnrichment?.capitalAndPortfolioSection,
                liveEnrichment?.evolvedFormulaSection,
                liveEnrichment?.wikiInsightSection
            ).filter { it.isNotBlank() }.joinToString("\n")

            val critiqueLine = if (!feedbackCritique.isNullOrBlank() || !customNote.isNullOrBlank()) {
                val customPartId = if (!customNote.isNullOrBlank()) " Ketikan/Masukan langsung User yang WAJIB dijawab tuntas dan dimasukkan ke analisis utama: \"$customNote\"." else ""
                val customPartEn = if (!customNote.isNullOrBlank()) " Exact user typed instruction that MUST be thoroughly answered and integrated: \"$customNote\"." else ""
                val priorSummary = previousAnswer?.lines()?.firstOrNull { it.isNotBlank() && !it.startsWith("1.") }?.take(180)
                val priorRefId = if (!priorSummary.isNullOrBlank()) " (Ringkasan jawaban sebelumnya: \"$priorSummary\")." else ""
                val priorRefEn = if (!priorSummary.isNullOrBlank()) " (Prior answer summary: \"$priorSummary\")." else ""
                if (language == AppLanguage.ID) {
                    "\nKOREKSI & MASUKAN USER PADA JAWABAN SEBELUMNYA: \"${feedbackCritique.orEmpty()}\".$customPartId$priorRefId Susun ulang pemikiran AI agar 100% menjawab ketikan dan koreksi ini secara tajam sejak kalimat pertama."
                } else {
                    "\nUSER FEEDBACK ON PRIOR RESPONSE: \"${feedbackCritique.orEmpty()}\".$customPartEn$priorRefEn Re-architect your AI reasoning to directly answer this exact typed input right from sentence 1."
                }
            } else ""

            val lengthHint = when {
                isShortDirect ->
                    if (language == AppLanguage.ID) "Sangat ringkas, tajam & langsung ke inti (2 bagian terstruktur dengan poin •)." else "Ultra-concise, sharp & direct (2 structured sections with • bullets)."
                critiqueCode == com.example.domain.MlFeedbackCritique.NEED_ACTIONABLE.code ->
                    if (language == AppLanguage.ID) "Fokus penuh pada pilihan eksekusi praktis yang rapi (zona entri bertahap, TP1, TP2, Stop Loss ATR, ukuran modal/lot, dan pemicu batal)." else "Full focus on clean actionable execution options (staged entry zone, TP1, TP2, ATR Stop Loss, capital sizing, and invalidation)."
                else ->
                    if (language == AppLanguage.ID) "Analisis komprehensif, kausal (Sebab -> Mekanisme -> Bukti Data Kuantitatif -> Pilihan Eksekusi Rapi) dalam 4 bagian bernomor (1. ... 2. ... 3. ... 4. Pilihan Eksekusi & Manajemen Risiko) dengan poin • yang rapi." else "Comprehensive causal analysis (Cause -> Mechanism -> Quantitative Evidence -> Clean Execution Options) in 4 numbered sections (1. ... 2. ... 3. ... 4. Execution Options & Risk Management) with clean • bullets."
            }
            val allowAlgoTerms = scope == AlgorithmicNlgWriter.ResearchQueryScope.METHODOLOGY_OR_CALCULATION
            val mlRuleId = if (allowAlgoTerms) "" else "(JANGAN menyebut kata 'Machine Learning' atau 'ML'), "
            val mlRuleEn = if (allowAlgoTerms) "" else "(do NOT mention 'Machine Learning' or 'ML'), "
            val subQuestionsSummary = liveEnrichment?.decomposedSubQuestions
                ?.takeIf { it.isNotEmpty() }
                ?.joinToString(" ; ") { "Sub-Q${it.index} [${it.dimension.name}]: \"${it.clauseText}\"" }
                .orEmpty()
            val extrasPromptLine = if (liveBrainExtras.isNotBlank()) "\nHasil Bedah Multi-Algoritma, Google Search & Fundamental Live:\n${liveBrainExtras.take(1400)}" else ""

            val cloudPrompt = if (language == AppLanguage.ID) {
                """
                Anda adalah Mesin Pemikiran Riset Kuantitatif & Google Search Grounding Senior di TradePulse (bahasa Indonesia alami, tajam, objektif, teks polos TANPA markdown ** atau #).
                Pertanyaan Utama User: $question
                Sub-Pertanyaan yang Terdeteksi & Wajib Dijawab Semua: ${subQuestionsSummary.ifBlank { question }}
                Instruksi Struktur & Kedalaman: $lengthHint$critiqueLine
                $verifiedFactSheetId$extrasPromptLine
                Konteks Pasar Live: ${liveMarketContext.take(520)}
                Berita Google & Pasar Terkini: $newsSnippet
                Draft Kuantitatif Terverifikasi:
                ${activeText.take(1300)}
                ATURAN PEMIKIRAN WAJIB:
                1. Bedah dan jawab TUNTAS setiap sub-pertanyaan user (serta ketikan masukan user jika ada) di Bagian 1 tanpa menghindar atau menjawab generik, dan JANGAN mengulangi kalimat tanya user.
                2. Gunakan pencarian Google Search Grounding + Berita Google + Data Live TradingView/Yahoo di atas untuk menjelaskan SEBAB-AKIBAT secara langsung, namun JANGAN PERNAH menampilkan link, URL (http/https), atau tautan web Google di bagian mana pun.
                3. Pertahankan SATU angka peluang arah konsisten ($reconciledBullishPct% bullish) dan gunakan angka harga, Support, Resistance, EMA 20, RSI-14, ATR-14, PER/PBV/ROE, serta ukuran posisi Quarter-Kelly yang terverifikasi tanpa kontradiksi.
                4. Buat Bagian 4 (4. Pilihan Eksekusi & Manajemen Risiko) sangat rapi dan terstruktur per baris • (pisahkan dengan jelas antara Strategi Utama, Zona Entri & Akumulasi, Target Profit TP1 & TP2, serta Batas Proteksi Stop Loss & Porsi Modal) tanpa mencampur berita atau link Google di dalamnya.
                5. Format menggunakan judul bagian bernomor (1. ... 2. ... 3. ... 4. ...) dan daftar poin memakai simbol •, ${mlRuleId}jangan mengulang kalimat, dan taruh tepat 1 pertanyaan lanjutan yang relevan HANYA di baris paling akhir.
                """.trimIndent()
            } else {
                """
                You are TradePulse's Senior Google Search Grounding & Multi-Algorithm Quantitative Research Engine (natural, sharp, objective plain English with NO ** or # markdown).
                User Question: $question
                Detected Sub-Questions That MUST All Be Answered: ${subQuestionsSummary.ifBlank { question }}
                Structure & Depth Guidance: $lengthHint$critiqueLine
                $verifiedFactSheetEn$extrasPromptLine
                Live Market Context: ${liveMarketContext.take(520)}
                Google & Live Market Headlines: $newsSnippet
                Verified Quantitative Draft:
                ${activeText.take(1300)}
                MANDATORY REASONING RULES:
                1. Explicitly dissect and answer EVERY sub-question in the user's prompt (and any typed feedback note) right in Section 1 with zero generic filler, and NEVER echo the user's question back.
                2. Combine Google Search Grounding + Google News + live TradingView/Yahoo data to explain the CAUSAL chain directly, but NEVER include any URLs, web links (http/https), or Google link citations anywhere in the output.
                3. Keep ONE consistent directional probability ($reconciledBullishPct% bullish) and use verified live prices, Support, Resistance, EMA 20, RSI-14, ATR-14, PER/PBV/ROE, and Quarter-Kelly sizing with zero contradictions.
                4. Format Section 4 (4. Execution Options & Risk Management) with crisp, well-structured • bullets separating Primary Strategy, Entry & Accumulation Zone, Profit Targets (TP1 & TP2), and Stop Loss & Position Sizing without mixing news or Google links inside it.
                5. Format with numbered section headers (1. ... 2. ... 3. ... 4. ...) and • bullet points, ${mlRuleEn}avoid repeating blocks, and place 1 relevant follow-up question ONLY on the final line.
                """.trimIndent()
            }

            val cloudRes = tryRequestGroundedCloudSynthesis(
                prompt = cloudPrompt,
                preferLiteFirst = false,
                useSearchGrounding = true,
                timeoutMs = if (isFeedbackRevision) FEEDBACK_CLOUD_TIMEOUT_MS else HYBRID_CLOUD_TIMEOUT_MS,
                maxTokens = if (isShortDirect) 280 else 680,
                allowForceProbe = true
            )

            if (cloudRes != null && cloudRes.webSources.isNotEmpty()) {
                mergedSources = (cloudRes.webSources + mergedSources)
                    .distinctBy { it.url.trim().lowercase(Locale.US) }
                    .take(6)
            }

            if (cloudRes != null && cloudRes.text.isNotBlank()) {
                val formattedCandidate = SwarmExtendedAndReadabilityEngine.formatEnhancedClarityText(
                    TextSanitizer.clean(cloudRes.text),
                    language
                )
                val expectedSym = resolvedTargetSym
                val selfCorrected = com.example.domain.CognitiveSelfLearningAndAutocorrectEngine.selfCorrectDraftAnswer(
                    draft = formattedCandidate,
                    question = effectiveQuestion,
                    expectedSymbol = expectedSym,
                    targetSnapshot = resolvedTargetSnap,
                    language = language,
                    isFinanceScope = scope == AlgorithmicNlgWriter.ResearchQueryScope.FINANCE_MARKET,
                    allowAlgorithmicTerms = allowAlgoTerms
                )
                if (selfCorrected.fullyRepaired || isAcceptableCloudText(selfCorrected.correctedText, minChars = 36)) {
                    activeSlot = cloudRes.slot
                    activeCustomBadge = cloudRes.customEngineLabel
                    activeText = selfCorrected.correctedText
                    usedHybrid = true
                } else {
                    com.example.domain.AdaptiveMlLearningEngine.recordBlunderPrevented()
                }
            }
            // Also guarantee final local activeText passes full mathematical self-correction
            if (!usedHybrid) {
                activeText = com.example.domain.CognitiveSelfLearningAndAutocorrectEngine.selfCorrectDraftAnswer(
                    draft = activeText,
                    question = effectiveQuestion,
                    expectedSymbol = resolvedTargetSym,
                    targetSnapshot = resolvedTargetSnap,
                    language = language,
                    isFinanceScope = scope == AlgorithmicNlgWriter.ResearchQueryScope.FINANCE_MARKET,
                    allowAlgorithmicTerms = allowAlgoTerms
                ).correctedText
            }
        }

        val finalLabel = badge(language, usedHybrid, activeSlot, activeCustomBadge)
        if (!isFeedbackRevision && canTryHybrid) {
            ResearchNlpAndGroundingEngine.putCachedReport(
                signatureKey = canonicalSig.key,
                text = activeText,
                sources = mergedSources,
                usedCloudAi = usedHybrid,
                engineLabel = finalLabel
            )
        }
        emit(ResearchStreamUpdate(activeText, mergedSources, true, usedHybrid, finalLabel, null))
    }

    fun formatFriendlyError(error: Throwable, language: AppLanguage): String {
        val d = error.message?.take(100).orEmpty()
        return if (language == AppLanguage.ID) "Mesin Analisis Kuantitatif aktif secara lokal" + if (d.isNotBlank()) " ($d)." else "."
        else "Local Quantitative Engine active" + if (d.isNotBlank()) " ($d)." else "."
    }

    private fun fmt2(v: Double): String = String.format(Locale.US, "%.2f", if (abs(v) < 1e-9) 0.0 else v)
}
