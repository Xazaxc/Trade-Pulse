package com.example.domain

import com.example.data.AppCheckConnectionStatus
import com.example.data.FirebaseAiDiagnostics
import com.example.data.MarketAssetSnapshot
import com.example.data.MarketHeadline
import com.example.data.NewsSentiment
import com.example.util.AppLanguage
import com.example.util.TextSanitizer
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import org.json.JSONObject

enum class GemmaBackgroundRole(
    val bit: Int,
    val titleId: String,
    val titleEn: String,
    val usageDescId: String,
    val usageDescEn: String,
    val connectedEnginesId: String,
    val connectedEnginesEn: String
) {
    NEWS_MACRO_DISTILLATION(
        bit = 1 shl 0,
        titleId = "Distilasi Berita & Makro",
        titleEn = "News & Macro Distillation",
        usageDescId = "Meringkas berita terkini & pola semantik 24D di latar belakang untuk memantau stres makro dan klasifikasi katalis tanpa menggandakan arah sinyal harga.",
        usageDescEn = "Distills breaking headlines & 24D semantic context in the background to monitor macro stress and catalyst classes without double-counting price direction.",
        connectedEnginesId = "LocalVectorRagEngine • UnifiedRegimeAndTrapState",
        connectedEnginesEn = "LocalVectorRagEngine • UnifiedRegimeAndTrapState"
    ),
    PROBABILITY_CALIBRATION(
        bit = 1 shl 1,
        titleId = "Deteksi Jebakan & Katalis",
        titleEn = "Trap Veto & Catalyst Guard",
        usageDescId = "Mengekstrak katalis fundamental (Bank Sentral, Laba, Regulasi, Syok Makro) & peringatan jebakan ke UnifiedRegimeAndTrapState tanpa mengubah posterior Swarm.",
        usageDescEn = "Extracts orthogonal catalyst tags (Central Bank, Earnings, Regulation, Macro Shock) & trap vetoes into UnifiedRegimeAndTrapState without distorting Swarm posterior.",
        connectedEnginesId = "UnifiedRegimeAndTrapState • Arbitrase Cloud",
        connectedEnginesEn = "UnifiedRegimeAndTrapState • Cloud Arbitration"
    ),
    RISK_REBALANCE_GUARD(
        bit = 1 shl 2,
        titleId = "Pengawal Risiko & Portofolio",
        titleEn = "Portfolio & Risk Guardrail",
        usageDescId = "Memantau stres makro lintas aset untuk mengerem batas posisi via UnifiedPositionSizingService (0,84x–1,00x) dan memberi pengingat risiko saat rebalancing.",
        usageDescEn = "Monitors cross-asset macro stress to trim sizing caps via UnifiedPositionSizingService (0.84x–1.00x) and attach risk guard notes during rebalancing.",
        connectedEnginesId = "UnifiedPositionSizingService • PortfolioRebalancingEngine",
        connectedEnginesEn = "UnifiedPositionSizingService • PortfolioRebalancingEngine"
    ),
    FAST_RESEARCH_PREFETCH(
        bit = 1 shl 3,
        titleId = "Pre-Riset Kausal Cepat",
        titleEn = "Fast Causal Research Prefetch",
        usageDescId = "Menyiapkan ringkasan katalis per aset di memori agar Ringkasan Aset & Riset Topik langsung merespons cepat dengan konteks latar terbaru.",
        usageDescEn = "Pre-builds per-ticker causal catalyst briefs in memory so Asset Synthesis & Topic Research respond immediately with fresh background context.",
        connectedEnginesId = "QuantitativeAiContextBridge • GeminiAiService",
        connectedEnginesEn = "QuantitativeAiContextBridge • GeminiAiService"
    );

    companion object {
        const val DEFAULT_ROLES_MASK: Int = 0b1111

        fun encodeMask(roles: Set<GemmaBackgroundRole>): Int {
            var mask = 0
            for (role in roles) {
                mask = mask or role.bit
            }
            return mask
        }

        fun decodeMask(mask: Int): Set<GemmaBackgroundRole> {
            return entries.filter { (mask and it.bit) != 0 }.toSet()
        }
    }
}

data class GemmaBackgroundState(
    val enabled: Boolean = true,
    val enabledRoles: Set<GemmaBackgroundRole> = GemmaBackgroundRole.entries.toSet(),
    val isRunning: Boolean = false,
    val cyclesCompleted: Int = 0,
    val algorithmsBoostedCount: Int = 0,
    val lastLatencyMs: Long? = null,
    val localFootprintLabel: String = "~0.1 MB",
    val cloudEngineReady: Boolean = false,
    val cloudEngineLabel: String = "Gemini 4 Hydrogen • 3.8 Flash • 3.5 Flash-Lite",
    val lastMacroDigestId: String = "",
    val lastMacroDigestEn: String = "",
    val symbolBiasPct: Map<String, Int> = emptyMap(),
    val catalystAssessments: Map<String, CloudCatalystAssessment> = emptyMap(),
    val hotInsightsId: Map<String, String> = emptyMap(),
    val hotInsightsEn: Map<String, String> = emptyMap(),
    val macroRiskScorePct: Int = 35,
    val roleBoostCounts: Map<GemmaBackgroundRole, Int> = emptyMap(),
    val lastUpdatedEpochMs: Long = 0L,
    val lastRunSource: String = ""
)

/**
 * Orthogonal Hybrid Macro & Catalyst Co-Processor (`Asisten Makro & Katalis (Hybrid AI)`).
 *
 * Refactored per Pilar 2, 3, 4, 6 & 7:
 * - Zero `priceMomTilt` and ZERO directional probability double-counting (`gemmaShift = 0.0`, `posteriorNudge = 0`)
 *   so [AutonomousQuantSwarmEngine.evaluateSwarm] remains 100% bit-for-bit deterministic.
 * - Produces strictly orthogonal macro stress (`macroRiskScorePct`), catalyst classifications
 *   (`CloudCatalystAssessment`), trap vetoes, portfolio risk guardrails via [UnifiedPositionSizingService],
 *   and pre-digested `hotInsights` for [com.example.data.GeminiAiService].
 */
object GemmaBackgroundEngine {

    private val _stateFlow = MutableStateFlow(GemmaBackgroundState())
    val stateFlow: StateFlow<GemmaBackgroundState> = _stateFlow.asStateFlow()

    @Volatile
    private var persistenceHook: ((String) -> Unit)? = null

    private val NEGATIVE_MACRO_TERMS = listOf(
        "recession", "resesi", "tariff", "tarif", "war", "perang", "sanction", "sanksi",
        "inflation", "inflasi", "rate hike", "suku bunga naik", "selloff", "crash",
        "anjlok", "geopolitik", "default", "gagal bayar", "outflow", "hawkish"
    )

    private val POSITIVE_MACRO_TERMS = listOf(
        "rate cut", "pemangkasan bunga", "stimulus", "easing", "dovish", "inflow",
        "rally", "melonjak", "surplus", "breakout", "beat", "rekor", "akumulasi", "tumbuh"
    )

    fun attachPersistenceHook(onSave: ((String) -> Unit)?) {
        persistenceHook = onSave
    }

    private fun persistCurrentStateSilently() {
        val hook = persistenceHook ?: return
        runCatching { hook(exportPersistedSnapshotJson()) }
    }

    fun syncCloudReadinessFromDiagnostics(readyOverride: Boolean? = null) {
        val verified = readyOverride == true ||
            FirebaseAiDiagnostics.connectionStatus == AppCheckConnectionStatus.TOKEN_VERIFIED
        if (!verified) return
        _stateFlow.update { cur ->
            if (cur.cloudEngineReady) cur else cur.copy(cloudEngineReady = true)
        }
    }

    fun applyPersistedConfig(enabled: Boolean, rolesMask: Int, snapshotJson: String? = null) {
        val decoded = GemmaBackgroundRole.decodeMask(rolesMask)
        if (!snapshotJson.isNullOrBlank()) {
            restorePersistedSnapshotJson(snapshotJson, keepNewerLocal = true)
        }
        _stateFlow.update { cur ->
            cur.copy(
                enabled = enabled,
                enabledRoles = decoded,
                cloudEngineReady = cur.cloudEngineReady ||
                    FirebaseAiDiagnostics.connectionStatus == AppCheckConnectionStatus.TOKEN_VERIFIED
            )
        }
    }

    fun exportPersistedSnapshotJson(maxChars: Int = 1800): String {
        val s = _stateFlow.value
        val obj = JSONObject().apply {
            put("v", 1)
            put("enabled", s.enabled)
            put("rolesMask", GemmaBackgroundRole.encodeMask(s.enabledRoles))
            put("cycles", s.cyclesCompleted)
            put("boosted", s.algorithmsBoostedCount)
            put("riskPct", s.macroRiskScorePct)
            put("updatedAt", s.lastUpdatedEpochMs)
            put("source", s.lastRunSource.take(32))
            put("digestId", s.lastMacroDigestId.take(220))
            put("digestEn", s.lastMacroDigestEn.take(220))
            val biasObj = JSONObject()
            s.symbolBiasPct.entries.take(12).forEach { (k, v) -> biasObj.put(k, v) }
            put("bias", biasObj)
            val roleCountsObj = JSONObject()
            s.roleBoostCounts.forEach { (role, count) -> roleCountsObj.put(role.name, count) }
            put("roleCounts", roleCountsObj)
        }
        val raw = obj.toString()
        return if (raw.length <= maxChars) raw else {
            JSONObject().apply {
                put("v", 1)
                put("enabled", s.enabled)
                put("rolesMask", GemmaBackgroundRole.encodeMask(s.enabledRoles))
                put("cycles", s.cyclesCompleted)
                put("boosted", s.algorithmsBoostedCount)
                put("riskPct", s.macroRiskScorePct)
                put("updatedAt", s.lastUpdatedEpochMs)
                put("source", s.lastRunSource.take(24))
                put("digestId", s.lastMacroDigestId.take(140))
                put("digestEn", s.lastMacroDigestEn.take(140))
            }.toString().take(maxChars)
        }
    }

    fun restorePersistedSnapshotJson(rawJson: String?, keepNewerLocal: Boolean = true): Boolean {
        if (rawJson.isNullOrBlank()) return false
        return runCatching {
            val obj = JSONObject(rawJson)
            val remoteEnabled = obj.optBoolean("enabled", _stateFlow.value.enabled)
            val remoteRolesMask = obj.optInt(
                "rolesMask",
                GemmaBackgroundRole.encodeMask(_stateFlow.value.enabledRoles)
            )
            val remoteCycles = obj.optInt("cycles", 0).coerceAtLeast(0)
            val remoteBoosted = obj.optInt("boosted", 0).coerceAtLeast(0)
            val remoteRisk = obj.optInt("riskPct", 35).coerceIn(14, 92)
            val remoteUpdatedAt = obj.optLong("updatedAt", 0L).coerceAtLeast(0L)
            val remoteSource = obj.optString("source", "").trim().take(32)
            val remoteDigestId = obj.optString("digestId", "").trim().take(220)
            val remoteDigestEn = obj.optString("digestEn", "").trim().take(220)
            val remoteBias = LinkedHashMap<String, Int>()
            obj.optJSONObject("bias")?.let { biasObj ->
                val keys = biasObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next().trim().uppercase(Locale.US)
                    if (k.isNotBlank()) {
                        remoteBias[k] = biasObj.optInt(k, 0).coerceIn(-12, 12)
                    }
                }
            }
            val remoteRoleCounts = LinkedHashMap<GemmaBackgroundRole, Int>()
            obj.optJSONObject("roleCounts")?.let { rcObj ->
                for (role in GemmaBackgroundRole.entries) {
                    val c = rcObj.optInt(role.name, 0)
                    if (c > 0) remoteRoleCounts[role] = c
                }
            }

            _stateFlow.update { cur ->
                val useRemoteMetrics = !keepNewerLocal ||
                    cur.cyclesCompleted == 0 ||
                    remoteUpdatedAt > cur.lastUpdatedEpochMs ||
                    remoteCycles > cur.cyclesCompleted
                val mergedRoles = GemmaBackgroundRole.decodeMask(remoteRolesMask)
                cur.copy(
                    enabled = remoteEnabled,
                    enabledRoles = mergedRoles,
                    cyclesCompleted = if (useRemoteMetrics) maxOf(cur.cyclesCompleted, remoteCycles) else cur.cyclesCompleted,
                    algorithmsBoostedCount = if (useRemoteMetrics) maxOf(cur.algorithmsBoostedCount, remoteBoosted) else cur.algorithmsBoostedCount,
                    macroRiskScorePct = if (useRemoteMetrics && (remoteCycles > 0 || remoteDigestId.isNotBlank())) remoteRisk else cur.macroRiskScorePct,
                    lastUpdatedEpochMs = if (useRemoteMetrics) maxOf(cur.lastUpdatedEpochMs, remoteUpdatedAt) else cur.lastUpdatedEpochMs,
                    lastRunSource = if (useRemoteMetrics && remoteSource.isNotBlank()) remoteSource else cur.lastRunSource,
                    lastMacroDigestId = if (useRemoteMetrics && remoteDigestId.isNotBlank()) remoteDigestId else cur.lastMacroDigestId,
                    lastMacroDigestEn = if (useRemoteMetrics && remoteDigestEn.isNotBlank()) remoteDigestEn else cur.lastMacroDigestEn,
                    symbolBiasPct = if (useRemoteMetrics && remoteBias.isNotEmpty()) remoteBias else cur.symbolBiasPct,
                    roleBoostCounts = if (useRemoteMetrics && remoteRoleCounts.isNotEmpty()) remoteRoleCounts else cur.roleBoostCounts,
                    cloudEngineReady = cur.cloudEngineReady ||
                        FirebaseAiDiagnostics.connectionStatus == AppCheckConnectionStatus.TOKEN_VERIFIED
                )
            }
            true
        }.getOrDefault(false)
    }

    fun setEnabled(enabled: Boolean) {
        _stateFlow.update { it.copy(enabled = enabled) }
        AnalysisCacheVersion.bump("hybrid_macro_toggle")
        persistCurrentStateSilently()
    }

    fun setRoleEnabled(role: GemmaBackgroundRole, isEnabled: Boolean) {
        _stateFlow.update { cur ->
            val next = if (isEnabled) cur.enabledRoles + role else cur.enabledRoles - role
            cur.copy(enabledRoles = next)
        }
        AnalysisCacheVersion.bump("hybrid_macro_role_${role.name}")
        persistCurrentStateSilently()
    }

    fun isRoleActive(role: GemmaBackgroundRole): Boolean {
        val s = _stateFlow.value
        return s.enabled && role in s.enabledRoles
    }

    fun isPrimed(): Boolean = _stateFlow.value.cyclesCompleted > 0

    /**
     * Returns `"0"` for Swarm determinism: orthogonal macro/catalyst assistant NEVER mutates
     * canonical Swarm direction or log-odds (Pillar 2).
     */
    fun getCalibrationSignature(symbol: String?): String = "0"

    /**
     * Separate cache signature for non-directional risk/rebalance/insight consumers.
     */
    fun getRiskGuardSignature(symbol: String?): String {
        val s = _stateFlow.value
        if (!s.enabled || s.cyclesCompleted <= 0) return "0"
        val sym = symbol?.trim()?.uppercase(Locale.US).orEmpty()
        val cat = if (sym.isNotBlank()) s.catalystAssessments[sym] else null
        val relevantMask = (if (GemmaBackgroundRole.PROBABILITY_CALIBRATION in s.enabledRoles) 2 else 0) or
            (if (GemmaBackgroundRole.RISK_REBALANCE_GUARD in s.enabledRoles) 4 else 0)
        if (relevantMask == 0) return "0"
        return "h${s.cyclesCompleted}_r${s.macroRiskScorePct}_t${if (cat?.trapWarning == true) 1 else 0}_m$relevantMask"
    }

    fun recordCloudCatalystAssessment(assessment: CloudCatalystAssessment) {
        val sym = assessment.symbol.trim().uppercase(Locale.US)
        if (sym.isBlank()) return
        _stateFlow.update { cur ->
            val nextMap = LinkedHashMap(cur.catalystAssessments)
            nextMap[sym] = assessment
            val nextInsightsId = LinkedHashMap(cur.hotInsightsId)
            val nextInsightsEn = LinkedHashMap(cur.hotInsightsEn)
            if (assessment.summaryId.isNotBlank()) {
                nextInsightsId[sym] = "Asisten Makro & Katalis [$sym • ${assessment.catalystType.name}/${assessment.severity.name}]: ${assessment.summaryId}"
            }
            if (assessment.summaryEn.isNotBlank()) {
                nextInsightsEn[sym] = "Macro & Catalyst Assistant [$sym • ${assessment.catalystType.name}/${assessment.severity.name}]: ${assessment.summaryEn}"
            }
            cur.copy(
                catalystAssessments = nextMap,
                hotInsightsId = nextInsightsId,
                hotInsightsEn = nextInsightsEn,
                cloudEngineReady = cur.cloudEngineReady || assessment.fromCloud
            )
        }
        AnalysisCacheVersion.bump("cloud_catalyst_$sym")
        persistCurrentStateSilently()
    }

    fun getCloudCatalystAssessment(symbol: String?): CloudCatalystAssessment? {
        val s = _stateFlow.value
        if (!s.enabled) return null
        if (GemmaBackgroundRole.PROBABILITY_CALIBRATION !in s.enabledRoles) return null
        val sym = symbol?.trim()?.uppercase(Locale.US).orEmpty()
        if (sym.isBlank()) return null
        return s.catalystAssessments[sym]
    }

    suspend fun runBackgroundCycle(
        snapshots: Map<String, MarketAssetSnapshot>,
        headlines: List<MarketHeadline>,
        language: AppLanguage,
        usdToIdrRate: Double = 16_350.0,
        runSource: String = "Auto",
        forceRun: Boolean = false,
        cloudDistillFn: (suspend (String) -> String?)? = null
    ): GemmaBackgroundState {
        val initialState = _stateFlow.value
        if (!initialState.enabled && !forceRun) {
            return initialState
        }
        val effectiveRoles = if (forceRun && !initialState.enabled) {
            if (initialState.enabledRoles.isEmpty()) GemmaBackgroundRole.entries.toSet() else initialState.enabledRoles
        } else {
            initialState.enabledRoles
        }
        if (effectiveRoles.isEmpty() && !forceRun) {
            return initialState
        }

        _stateFlow.update {
            it.copy(
                enabled = if (forceRun) true else it.enabled,
                enabledRoles = effectiveRoles,
                isRunning = true
            )
        }

        val startedMs = System.currentTimeMillis()
        return runCatching {
            runCatching { PretrainedLocalLmEngine.ensureLoadedFromJvmIfNeeded() }

            val uniqueHeadlines = headlines
                .filter { it.title.isNotBlank() }
                .distinctBy { it.title.trim().lowercase(Locale.US) }
                .take(24)

            val activeSnapshots = snapshots.values
                .filter { it.lastPrice > 0.0 && it.changePercent.isFinite() }
                .sortedByDescending { abs(it.changePercent) }
                .take(24)

            if (GemmaBackgroundRole.NEWS_MACRO_DISTILLATION in effectiveRoles &&
                (uniqueHeadlines.isNotEmpty() || activeSnapshots.isNotEmpty())
            ) {
                AdaptiveMlLearningEngine.learnFromMarketCorpus(
                    headlines = uniqueHeadlines,
                    snapshots = snapshots,
                    queryText = "hybrid_macro_catalyst_background"
                )
            }

            // Compute orthogonal headline macro stress & breadth dispersion (zero directional priceMomTilt)
            var negMacroHits = 0
            var posMacroHits = 0
            for (h in uniqueHeadlines) {
                val lower = "${h.title} ${h.excerpt}".lowercase(Locale.US)
                if (NEGATIVE_MACRO_TERMS.any { lower.contains(it) } || h.sentiment == NewsSentiment.BEARISH) {
                    negMacroHits++
                }
                if (POSITIVE_MACRO_TERMS.any { lower.contains(it) } || h.sentiment == NewsSentiment.BULLISH) {
                    posMacroHits++
                }
            }
            val avgAbsMove = if (activeSnapshots.isNotEmpty()) {
                activeSnapshots.map { abs(it.changePercent.coerceIn(-12.0, 12.0)) }.average()
            } else 1.2
            val breadthBearRatio = if (activeSnapshots.isNotEmpty()) {
                activeSnapshots.count { it.changePercent < -0.25 }.toDouble() / activeSnapshots.size.toDouble()
            } else 0.5
            val newsStressComponent = if (uniqueHeadlines.isNotEmpty()) {
                ((negMacroHits - posMacroHits * 0.6).coerceAtLeast(0.0) / uniqueHeadlines.size.toDouble()) * 42.0
            } else 10.0
            val macroRiskPct = (20.0 + avgAbsMove * 8.5 + breadthBearRatio * 24.0 + newsStressComponent)
                .roundToInt()
                .coerceIn(14, 92)

            val biasMap = LinkedHashMap<String, Int>()
            val catalystsMap = LinkedHashMap<String, CloudCatalystAssessment>(_stateFlow.value.catalystAssessments)
            val insightsId = LinkedHashMap<String, String>()
            val insightsEn = LinkedHashMap<String, String>()

            val targetSymbols = buildSet {
                activeSnapshots.forEach { add(it.asset.symbol.uppercase(Locale.US)) }
                uniqueHeadlines.mapNotNull { it.relatedSymbol.takeIf { s -> s.isNotBlank() } }
                    .forEach { add(it.uppercase(Locale.US)) }
            }.take(16)

            for (sym in targetSymbols) {
                val matchingNews = uniqueHeadlines.filter { h ->
                    h.relatedSymbol.equals(sym, ignoreCase = true) ||
                        h.title.contains(sym, ignoreCase = true)
                }
                val newsDelta = matchingNews.sumOf { h ->
                    when (h.sentiment) {
                        NewsSentiment.BULLISH -> 1.0
                        NewsSentiment.BEARISH -> -1.0
                        NewsSentiment.NEUTRAL -> 0.0
                    }
                }
                val newsTermAvg = if (matchingNews.isNotEmpty()) newsDelta / matchingNews.size.toDouble() else 0.0
                val globalNewsFallback = if (uniqueHeadlines.isNotEmpty()) {
                    ((posMacroHits - negMacroHits).toDouble() / uniqueHeadlines.size.toDouble()) * 0.35
                } else 0.0
                // Purely orthogonal news/catalyst tilt ONLY (priceMomTilt removed to prevent double-counting)
                val effectiveNewsTilt = if (matchingNews.isNotEmpty()) newsTermAvg else globalNewsFallback
                val catalystDisplayTilt = (effectiveNewsTilt * 11.0).roundToInt().coerceIn(-12, 12)
                biasMap[sym] = catalystDisplayTilt

                // Deterministic local catalyst classification (non-directional)
                val existingCloud = catalystsMap[sym]?.takeIf {
                    it.fromCloud && (System.currentTimeMillis() - it.evaluatedAtEpochMs) <= 15 * 60_000L
                }
                val catalyst = existingCloud ?: CloudCatalystAssessment.buildDeterministicFallback(
                    symbol = sym,
                    headlineTexts = matchingNews.map { "${it.title} ${it.excerpt}" }.ifEmpty {
                        uniqueHeadlines.take(4).map { it.title }
                    },
                    bocpdProb = if (macroRiskPct >= 74) 0.72 else 0.25,
                    vpinHawkesDivergence = false
                )
                catalystsMap[sym] = catalyst

                if (GemmaBackgroundRole.FAST_RESEARCH_PREFETCH in effectiveRoles) {
                    val pretrainedMatch = runCatching {
                        PretrainedLocalLmEngine.retrieveBestQaMatch(
                            query = "$sym katalis makro risiko",
                            targetSymbol = sym,
                            language = language
                        )
                    }.getOrNull()
                    val topHeadline = matchingNews.firstOrNull()?.title?.let { TextSanitizer.clean(it).take(84) }
                    val pretrainedHintId = pretrainedMatch?.entry?.actionId?.take(72)
                    val pretrainedHintEn = pretrainedMatch?.entry?.actionEn?.take(72)
                    val trapTagId = if (catalyst.trapWarning) " • WASPADA JEBAKAN" else ""
                    val trapTagEn = if (catalyst.trapWarning) " • TRAP WARNING" else ""
                    insightsId[sym] = buildString {
                        append("Asisten Makro & Katalis [$sym]: ${catalyst.catalystType.name} (${catalyst.severity.name}), risiko makro $macroRiskPct%$trapTagId")
                        if (!topHeadline.isNullOrBlank()) append(" — \"$topHeadline\"")
                        else if (!pretrainedHintId.isNullOrBlank()) append(" — $pretrainedHintId")
                    }
                    insightsEn[sym] = buildString {
                        append("Macro & Catalyst Assistant [$sym]: ${catalyst.catalystType.name} (${catalyst.severity.name}), macro stress $macroRiskPct%$trapTagEn")
                        if (!topHeadline.isNullOrBlank()) append(" — \"$topHeadline\"")
                        else if (!pretrainedHintEn.isNullOrBlank()) append(" — $pretrainedHintEn")
                    }
                }
            }

            val topMoved = activeSnapshots.take(3).joinToString(", ") {
                "${it.asset.symbol} ${String.format(Locale.US, "%+.1f%%", it.changePercent)}"
            }.ifBlank { "IHSG/SPX/XAUUSD" }
            val topNewsTitle = uniqueHeadlines.firstOrNull()?.title?.let { TextSanitizer.clean(it).take(90) }.orEmpty()

            var digestId = if (topNewsTitle.isNotBlank()) {
                "Risiko makro $macroRiskPct% • Penggerak $topMoved • Katalis utama: $topNewsTitle"
            } else {
                "Risiko makro $macroRiskPct% • Penggerak $topMoved • Pemindaian katalis ${targetSymbols.size} aset selesai."
            }
            var digestEn = if (topNewsTitle.isNotBlank()) {
                "Macro stress $macroRiskPct% • Movers $topMoved • Lead catalyst: $topNewsTitle"
            } else {
                "Macro stress $macroRiskPct% • Movers $topMoved • Scanned catalysts for ${targetSymbols.size} assets."
            }

            var cloudUsed = FirebaseAiDiagnostics.connectionStatus == AppCheckConnectionStatus.TOKEN_VERIFIED
            if (cloudDistillFn != null &&
                GemmaBackgroundRole.NEWS_MACRO_DISTILLATION in effectiveRoles &&
                uniqueHeadlines.isNotEmpty()
            ) {
                val prompt = if (language == AppLanguage.ID) {
                    "Ringkas 1 kalimat padat (tanpa markdown ** atau #) rezim risiko & katalis utama pasar saat ini (kurs USD/IDR ${usdToIdrRate.toInt()}, risiko makro $macroRiskPct%): ${uniqueHeadlines.take(4).joinToString("; ") { it.title.take(72) }}"
                } else {
                    "Summarize in 1 concise plain sentence (no markdown ** or #) today's market risk regime & key catalyst (USD/IDR ${usdToIdrRate.toInt()}, macro stress $macroRiskPct%): ${uniqueHeadlines.take(4).joinToString("; ") { it.title.take(72) }}"
                }
                val cloudText = runCatching { cloudDistillFn(prompt) }
                    .getOrNull()
                    ?.let { TextSanitizer.clean(it).trim() }
                    ?.takeIf { it.length >= 18 }
                if (!cloudText.isNullOrBlank()) {
                    cloudUsed = true
                    if (language == AppLanguage.ID) {
                        digestId = cloudText.take(200)
                    } else {
                        digestEn = cloudText.take(200)
                    }
                }
            }

            val latencyMs = max(1L, System.currentTimeMillis() - startedMs)
            val updatedAt = System.currentTimeMillis()
            val updatedState = _stateFlow.updateAndGet { cur ->
                val nextCounts = cur.roleBoostCounts.toMutableMap()
                for (role in effectiveRoles) {
                    nextCounts[role] = (nextCounts[role] ?: 0) + 1
                }
                cur.copy(
                    enabled = true,
                    enabledRoles = effectiveRoles,
                    isRunning = false,
                    cyclesCompleted = cur.cyclesCompleted + 1,
                    algorithmsBoostedCount = cur.algorithmsBoostedCount + effectiveRoles.size,
                    lastLatencyMs = latencyMs,
                    cloudEngineReady = cloudUsed || cur.cloudEngineReady,
                    lastMacroDigestId = digestId,
                    lastMacroDigestEn = digestEn,
                    symbolBiasPct = biasMap,
                    catalystAssessments = catalystsMap,
                    hotInsightsId = if (insightsId.isNotEmpty()) insightsId else cur.hotInsightsId,
                    hotInsightsEn = if (insightsEn.isNotEmpty()) insightsEn else cur.hotInsightsEn,
                    macroRiskScorePct = macroRiskPct,
                    roleBoostCounts = nextCounts,
                    lastUpdatedEpochMs = updatedAt,
                    lastRunSource = runSource
                )
            }

            AnalysisCacheVersion.bump("hybrid_macro_cycle")
            persistCurrentStateSilently()

            AppExecutionLogBus.log(
                category = ProcessLogCategory.ML_LEARNING,
                severity = ProcessLogSeverity.INFO,
                algorithmName = "HybridMacroAssistant",
                stageFlow = "Distill(${uniqueHeadlines.size} news) -> CatalystTags(${catalystsMap.size} syms) -> Risk(${macroRiskPct}%)",
                message = "Asisten Makro & Katalis selesai (${latencyMs}ms): ${effectiveRoles.size} modul aktif (risiko makro ${macroRiskPct}%).",
                durationMs = latencyMs
            )

            updatedState
        }.getOrElse { err ->
            _stateFlow.updateAndGet { it.copy(isRunning = false) }.also {
                AppExecutionLogBus.log(
                    category = ProcessLogCategory.ML_LEARNING,
                    severity = ProcessLogSeverity.WARN,
                    algorithmName = "HybridMacroAssistant",
                    stageFlow = "BackgroundCycle -> SafeFallback",
                    message = "Siklus latar Asisten Makro dilewati: ${err.message ?: err::class.java.simpleName}"
                )
            }
        }
    }

    /**
     * Pilar 2: Directional log-odds injection is permanently neutralized (`0.0 to null`)
     * to eliminate news/momentum double-counting and guarantee bit-for-bit Swarm determinism.
     */
    fun getSwarmCalibrationAdjustment(
        symbol: String,
        baseNlpPolarity: Double
    ): Pair<Double, String?> = 0.0 to null

    /**
     * Pilar 2: Posterior nudge is permanently neutralized (`0`) to guarantee a single
     * Bayesian probability source of truth without double-counting.
     */
    fun getPosteriorNudgePct(symbol: String?): Int = 0

    /**
     * Returns current macro stress score if Risk Guardrail is active and primed, else neutral `35`.
     */
    fun getActiveMacroRiskScorePct(): Int {
        val s = _stateFlow.value
        if (!s.enabled || s.cyclesCompleted <= 0) return 35
        if (GemmaBackgroundRole.RISK_REBALANCE_GUARD !in s.enabledRoles) return 35
        return s.macroRiskScorePct.coerceIn(14, 92)
    }

    /**
     * Bounded Quarter-Kelly macro safety multiplier `[0.84, 1.0]` delegated to [UnifiedPositionSizingService].
     */
    fun getPortfolioKellyRiskMultiplier(): Double {
        val s = _stateFlow.value
        if (!s.enabled || s.cyclesCompleted <= 0) return 1.0
        if (GemmaBackgroundRole.RISK_REBALANCE_GUARD !in s.enabledRoles) return 1.0
        return UnifiedPositionSizingService.computeUnifiedKellyHaircut(
            macroRiskScorePct = s.macroRiskScorePct
        ).multiplier
    }

    fun getRebalanceMacroNote(isId: Boolean): String? {
        val s = _stateFlow.value
        if (!s.enabled || s.cyclesCompleted <= 0) return null
        if (GemmaBackgroundRole.RISK_REBALANCE_GUARD !in s.enabledRoles) return null
        if (s.macroRiskScorePct < 56) return null

        val mult = getPortfolioKellyRiskMultiplier()
        val factorStr = String.format(Locale.US, "%.2fx", mult)
        return if (isId) {
            " Pengawal Makro Hybrid: risiko makro ${s.macroRiskScorePct}% (batas porsi $factorStr)."
        } else {
            " Hybrid Macro Guard: ${s.macroRiskScorePct}% macro stress ($factorStr cap)."
        }
    }

    /**
     * Pre-digested causal snippet injected into [com.example.data.GeminiAiService] prompts
     * when Fast Causal Research Prefetch is enabled.
     */
    fun getHotInsightForSymbol(symbol: String?, isId: Boolean): String? {
        val s = _stateFlow.value
        if (!s.enabled || s.cyclesCompleted <= 0) return null
        if (GemmaBackgroundRole.FAST_RESEARCH_PREFETCH !in s.enabledRoles) return null

        val sym = symbol?.trim()?.uppercase(Locale.US).orEmpty()
        val symInsight = if (sym.isNotBlank()) {
            if (isId) s.hotInsightsId[sym] else s.hotInsightsEn[sym]
        } else null
        return symInsight?.takeIf { it.isNotBlank() }
            ?: (if (isId) s.lastMacroDigestId else s.lastMacroDigestEn).takeIf { it.isNotBlank() }
    }

    fun getBackgroundDigest(isId: Boolean): String? {
        val s = _stateFlow.value
        if (!s.enabled || s.cyclesCompleted <= 0) return null
        return (if (isId) s.lastMacroDigestId else s.lastMacroDigestEn).takeIf { it.isNotBlank() }
    }

    fun resetForTest() {
        persistenceHook = null
        _stateFlow.value = GemmaBackgroundState()
    }
}
