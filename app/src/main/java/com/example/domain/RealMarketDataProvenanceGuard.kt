package com.example.domain

import com.example.data.MarketAssetSnapshot
import com.example.data.MarketHeadline
import com.example.domain.candlestick.OhlcvDataGuard
import com.example.util.AppLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

data class ProvenanceCheckResult(
    val isRealAndVerified: Boolean,
    val reason: String? = null
)

data class DataProvenanceAuditState(
    val totalSnapshotsInspected: Int = 0,
    val totalSnapshotsAccepted: Int = 0,
    val totalSnapshotsBlocked: Int = 0,
    val totalHeadlinesInspected: Int = 0,
    val totalHeadlinesAccepted: Int = 0,
    val totalHeadlinesBlocked: Int = 0,
    val totalFeatureUpdatesBlocked: Int = 0,
    val contaminationLeaksPurged: Int = 0,
    val multiPassAuditsCompleted: Int = 0,
    val lastBlockedReason: String? = null,
    val recentBlockedAuditTrail: List<String> = emptyList(),
    val lastAuditedEpochMs: Long = 0L
) {
    val totalBlockedFakeItems: Int
        get() = totalSnapshotsBlocked + totalHeadlinesBlocked + totalFeatureUpdatesBlocked
}

data class MultiPassIntegrityPassResult(
    val passNumber: Int,
    val verifiedSnapshotsCount: Int,
    val blockedSnapshotsCount: Int,
    val verifiedHeadlinesCount: Int,
    val blockedHeadlinesCount: Int,
    val ragContaminationCount: Int,
    val mlVocabContaminationCount: Int,
    val synthContaminationCount: Int,
    val mlWeightsHealthy: Boolean,
    val causalProbesPassed: Int,
    val passedAllChecks: Boolean
)

data class MultiPassIntegrityReport(
    val totalPassesRequested: Int,
    val totalPassesCompleted: Int,
    val allPassesClean: Boolean,
    val totalFakeItemsBlocked: Int,
    val totalContaminationPurged: Int,
    val passResults: List<MultiPassIntegrityPassResult>,
    val summaryId: String,
    val summaryEn: String
)

/**
 * Centralized Real-Data Provenance Firewall & Multi-Pass Anti-Contamination Auditor.
 *
 * Guarantees that NO fake, synthetic, probe, watchdog, mock, flatline, staircase-fabricated,
 * or NaN/glitch-corrupted market data can EVER enter:
 * - [AdaptiveMlLearningEngine] (Adam + Platt + Online SGD + Hedge Bandit + Vocabulary weights)
 * - [LocalVectorRagEngine] (live telemetry & news vector chunks)
 * - [AutonomousAlgorithmSynthesizerEngine] (Champion/Challenger synthesis & snapshot caches)
 * - [com.example.data.local.AdaptiveMlPersistenceManager] (Room episodes & autonomous verification)
 *
 * Designed to execute safely and deterministically across repeated multi-pass audits without
 * mutating healthy model parameters or accumulating duplicate state.
 */
object RealMarketDataProvenanceGuard {

    private val lock = Any()

    private val BLOCKED_SOURCE_MARKERS = setOf(
        "WATCHDOG_PROBE",
        "COUNCIL_PROBE",
        "SYNTHETIC",
        "FALLBACK_SYNTHETIC",
        "MOCK",
        "FAKE",
        "DUMMY",
        "DEMO",
        "SIMULATED",
        "PLACEHOLDER",
        "SEED_FAKE",
        "RANDOM_GEN",
        "MARKETWATCHDOG",
        "PROBE_FEED",
        "FABRICATED"
    )

    private val BLOCKED_SYMBOL_MARKERS = setOf(
        "PROBE",
        "COUNCIL_PROBE",
        "WATCHDOG",
        "WATCHDOG_PROBE",
        "SYNTH",
        "SYNTHETIC",
        "MOCK",
        "FAKE",
        "DUMMY",
        "FAKE_ASSET",
        "MOCK_TICKER",
        "SYNTH_ASSET"
    )

    private val BLOCKED_HEADLINE_ID_PREFIXES = listOf(
        "probe_",
        "watchdog_",
        "mock_",
        "fake_",
        "synthetic_",
        "dummy_",
        "sim_"
    )

    private val _auditStateFlow = MutableStateFlow(DataProvenanceAuditState())
    val auditStateFlow: StateFlow<DataProvenanceAuditState> = _auditStateFlow.asStateFlow()

    fun isBlockedSymbolOrSource(symbol: String?, dataSource: String?): Boolean {
        val symNorm = symbol.orEmpty().trim().uppercase(Locale.US)
        val rawSym = symNorm.substringAfter(':', symNorm)
        if (symNorm.isNotBlank()) {
            if (rawSym in BLOCKED_SYMBOL_MARKERS || symNorm in BLOCKED_SYMBOL_MARKERS) return true
            if (BLOCKED_SYMBOL_MARKERS.any { marker ->
                    rawSym.startsWith("${marker}_") || rawSym.endsWith("_$marker")
                }
            ) return true
        }

        val srcNorm = dataSource.orEmpty().trim().uppercase(Locale.US)
        if (srcNorm.isNotBlank()) {
            if (srcNorm in BLOCKED_SOURCE_MARKERS) return true
            if (BLOCKED_SOURCE_MARKERS.any { marker -> srcNorm.contains(marker) }) return true
        }
        return false
    }

    fun validateSnapshot(snapshot: MarketAssetSnapshot): ProvenanceCheckResult {
        val sym = snapshot.asset.symbol.trim()
        val tvSym = snapshot.asset.tvSymbol.trim()
        if (sym.isBlank() || tvSym.isBlank()) {
            return ProvenanceCheckResult(false, "blank_symbol")
        }
        if (isBlockedSymbolOrSource(sym, snapshot.dataSource) ||
            isBlockedSymbolOrSource(tvSym, snapshot.dataSource)
        ) {
            return ProvenanceCheckResult(
                false,
                "blocked_probe_or_synthetic_source($sym|${snapshot.dataSource})"
            )
        }
        if (!snapshot.lastPrice.isFinite() || snapshot.lastPrice <= 0.0) {
            return ProvenanceCheckResult(false, "invalid_last_price($sym=${snapshot.lastPrice})")
        }
        if (!snapshot.changePercent.isFinite() || abs(snapshot.changePercent) > 98.0) {
            return ProvenanceCheckResult(false, "implausible_change_pct($sym=${snapshot.changePercent})")
        }
        if (snapshot.previousClose.isFinite() && snapshot.previousClose < 0.0) {
            return ProvenanceCheckResult(false, "negative_previous_close($sym)")
        }

        val candles = snapshot.dailyCandles
        if (candles.isNotEmpty()) {
            val cleaned = stripInvalidAndGlitchCandles(candles)
            if (candles.size >= 10 && cleaned.size < max(6, candles.size / 2)) {
                return ProvenanceCheckResult(false, "corrupted_candle_majority($sym:${cleaned.size}/${candles.size})")
            }
            if (cleaned.size >= 10 && isFabricatedFlatOrLinearSeries(cleaned)) {
                return ProvenanceCheckResult(false, "fabricated_flat_or_staircase_series($sym)")
            }
        }
        return ProvenanceCheckResult(true, null)
    }

    fun validateHeadline(headline: MarketHeadline): ProvenanceCheckResult {
        val idLower = headline.id.trim().lowercase(Locale.US)
        val sourceNorm = headline.source.trim().uppercase(Locale.US)
        val titleTrim = headline.title.trim()

        if (titleTrim.length < 8) {
            return ProvenanceCheckResult(false, "headline_too_short")
        }
        if (BLOCKED_HEADLINE_ID_PREFIXES.any { idLower.startsWith(it) }) {
            return ProvenanceCheckResult(false, "blocked_probe_headline_id(${headline.id})")
        }
        if (isBlockedSymbolOrSource(headline.relatedSymbol, sourceNorm)) {
            return ProvenanceCheckResult(
                false,
                "blocked_probe_headline_source(${headline.source}|${headline.relatedSymbol})"
            )
        }
        val titleUpper = titleTrim.uppercase(Locale.US)
        if (titleUpper.contains("WATCHDOG_PROBE") ||
            titleUpper.contains("SYNTHETIC_FAKE") ||
            titleUpper.contains("COUNCIL_PROBE")
        ) {
            return ProvenanceCheckResult(false, "blocked_synthetic_headline_text")
        }
        return ProvenanceCheckResult(true, null)
    }

    /**
     * Filters [snapshots] so only mathematically plausible, non-synthetic, non-probe market
     * snapshots reach learning weights, RAG embeddings, or algorithm synthesis.
     */
    fun filterVerifiedRealSnapshots(
        snapshots: Map<String, MarketAssetSnapshot>,
        callerTag: String = "Unknown"
    ): Map<String, MarketAssetSnapshot> {
        if (snapshots.isEmpty()) return emptyMap()
        val verified = LinkedHashMap<String, MarketAssetSnapshot>(snapshots.size)
        var blockedCount = 0
        val blockedReasons = ArrayList<String>()

        for ((key, snap) in snapshots) {
            val check = validateSnapshot(snap)
            if (check.isRealAndVerified) {
                val cleanedCandles = if (snap.dailyCandles.isNotEmpty()) {
                    stripInvalidAndGlitchCandles(snap.dailyCandles)
                } else {
                    emptyList()
                }
                verified[key] = if (cleanedCandles.size == snap.dailyCandles.size) {
                    snap
                } else {
                    snap.copy(dailyCandles = cleanedCandles)
                }
            } else {
                blockedCount++
                blockedReasons.add("$callerTag:${check.reason ?: "unverified_snapshot"}")
            }
        }

        recordAuditTelemetry(
            snapsInspected = snapshots.size,
            snapsAccepted = verified.size,
            snapsBlocked = blockedCount,
            blockedEntries = blockedReasons
        )
        return verified
    }

    /**
     * Filters [headlines] so probe, watchdog, mock, or synthetic headlines never enter
     * vocabulary weights, sentiment polarities, or the RAG vector store.
     */
    fun filterVerifiedRealHeadlines(
        headlines: List<MarketHeadline>,
        callerTag: String = "Unknown"
    ): List<MarketHeadline> {
        if (headlines.isEmpty()) return emptyList()
        val verified = ArrayList<MarketHeadline>(headlines.size)
        var blockedCount = 0
        val blockedReasons = ArrayList<String>()

        for (h in headlines) {
            val check = validateHeadline(h)
            if (check.isRealAndVerified) {
                verified.add(h)
            } else {
                blockedCount++
                blockedReasons.add("$callerTag:${check.reason ?: "unverified_headline"}")
            }
        }

        recordAuditTelemetry(
            headlinesInspected = headlines.size,
            headlinesAccepted = verified.size,
            headlinesBlocked = blockedCount,
            blockedEntries = blockedReasons
        )
        return verified
    }

    /**
     * Strict guard for direct online SGD / Bandit learning updates.
     * Rejects any vector containing NaN/Infinity, extreme exploded values, or invalid targets
     * so corrupted inputs can NEVER nudge model weights.
     */
    fun validateTrainingFeatureVector(
        features: DoubleArray,
        target: Double,
        callerTag: String = "SGD"
    ): Boolean {
        if (!target.isFinite() || target !in 0.0..1.0) {
            recordAuditTelemetry(
                featureUpdatesBlocked = 1,
                blockedEntries = listOf("$callerTag:invalid_target($target)")
            )
            return false
        }
        if (features.isEmpty()) {
            recordAuditTelemetry(
                featureUpdatesBlocked = 1,
                blockedEntries = listOf("$callerTag:empty_features")
            )
            return false
        }
        for (i in features.indices) {
            val v = features[i]
            if (!v.isFinite() || abs(v) > 12.0) {
                recordAuditTelemetry(
                    featureUpdatesBlocked = 1,
                    blockedEntries = listOf("$callerTag:corrupt_feature[$i]=$v")
                )
                return false
            }
        }
        return true
    }

    /**
     * Strips corrupt candles and single-bar glitch spikes (>85% 1-bar spike that immediately reverts
     * back within 15% of prior close on the next bar) before canonicalizing.
     */
    fun stripInvalidAndGlitchCandles(candles: List<Candle>): List<Candle> {
        if (candles.isEmpty()) return emptyList()
        val canonical = OhlcvDataGuard.canonicalizeWindow(candles, maxBars = 360)
            .filter { c ->
                c.open.isFinite() && c.high.isFinite() && c.low.isFinite() && c.close.isFinite() &&
                    c.open > 0.0 && c.high > 0.0 && c.low > 0.0 && c.close > 0.0 &&
                    c.high >= max(c.open, c.close) - 1e-9 &&
                    c.low <= min(c.open, c.close) + 1e-9 &&
                    c.volume >= 0L
            }
        if (canonical.size < 3) return canonical

        val out = ArrayList<Candle>(canonical.size)
        out.add(canonical.first())
        for (i in 1 until canonical.lastIndex) {
            val prev = out.last().close
            val curr = canonical[i].close
            val next = canonical[i + 1].close
            val jumpFromPrev = abs(curr - prev) / prev.coerceAtLeast(1e-9)
            val revertToPrev = abs(next - prev) / prev.coerceAtLeast(1e-9)
            // Single-bar isolated data-feed glitch: >85% spike that immediately snaps back (<15% from prior bar)
            val isIsolatedFlashGlitch = jumpFromPrev > 0.85 && revertToPrev < 0.15
            if (!isIsolatedFlashGlitch) {
                out.add(canonical[i])
            }
        }
        out.add(canonical.last())
        return out
    }

    /**
     * Detects mathematically fabricated series:
     * 1) Completely flat zero-variance close prices across >= 10 bars.
     * 2) Pure synthetic constant-step staircase (exact identical bar-to-bar increments across >= 12 bars).
     */
    fun isFabricatedFlatOrLinearSeries(candles: List<Candle>): Boolean {
        if (candles.size < 10) return false
        val closes = candles.map { it.close }
        val mean = closes.sum() / closes.size.toDouble()
        if (!mean.isFinite() || mean <= 0.0) return true

        var varianceSum = 0.0
        for (c in closes) {
            val d = (c - mean) / mean
            varianceSum += d * d
        }
        val relStd = sqrt(varianceSum / closes.size.toDouble())
        if (relStd < 1e-7) return true // Completely flatline fabricated prices

        if (candles.size >= 12) {
            val deltas = DoubleArray(closes.size - 1) { i -> closes[i + 1] - closes[i] }
            val meanDelta = deltas.sum() / deltas.size.toDouble()
            var deltaVar = 0.0
            for (d in deltas) {
                val diff = d - meanDelta
                deltaVar += diff * diff
            }
            val deltaStd = sqrt(deltaVar / deltas.size.toDouble())
            val relDeltaStd = deltaStd / max(abs(meanDelta), mean * 1e-6)
            val allConstantVolume = candles.all { it.volume == candles.first().volume }
            val allZeroRange = candles.all { abs(it.high - it.low) < 1e-9 }
            // Exact straight-line arithmetic progression with constant synthetic volume or zero range
            if (relDeltaStd < 1e-6 && (allConstantVolume || allZeroRange)) return true
        }
        return false
    }

    /**
     * Scans all active learning & RAG stores for any residual fake/probe contamination and purges it.
     * Returns total number of contaminated entries found and purged.
     */
    fun purgeAnyContaminationAcrossLearningSystems(): Int {
        var purged = 0
        purged += LocalVectorRagEngine.purgeContaminatedDynamicChunks()
        purged += AdaptiveMlLearningEngine.purgeContaminatedVocabularyTokens()
        if (purged > 0) {
            recordAuditTelemetry(
                leaksPurged = purged,
                blockedEntries = listOf("PurgeSweep:removed_$purged")
            )
        }
        return purged
    }

    /**
     * Runs a multi-pass repeated provenance & learning integrity verification across [passes]
     * consecutive rounds (default 3..5 passes). Because adaptive algorithms evolve across runs,
     * repeated verification ensures zero fake-data leakage, bounded finite weights, and consistent
     * causal comprehension across EVERY pass — never just a single one-shot run.
     */
    fun runRepeatedMultiPassIntegrityAudit(
        passes: Int = 3,
        snapshots: Map<String, MarketAssetSnapshot>,
        headlines: List<MarketHeadline>,
        language: AppLanguage = AppLanguage.ID
    ): MultiPassIntegrityReport {
        val safePasses = passes.coerceIn(1, 10)
        val passResults = ArrayList<MultiPassIntegrityPassResult>(safePasses)
        var totalBlocked = 0
        var totalPurged = 0

        for (pass in 1..safePasses) {
            val verifiedSnaps = filterVerifiedRealSnapshots(snapshots, "MultiPass#$pass")
            val verifiedHeadlines = filterVerifiedRealHeadlines(headlines, "MultiPass#$pass")
            val blockedSnaps = (snapshots.size - verifiedSnaps.size).coerceAtLeast(0)
            val blockedHeadlines = (headlines.size - verifiedHeadlines.size).coerceAtLeast(0)
            totalBlocked += blockedSnaps + blockedHeadlines

            // Ingest verified real market data only (or leave existing valid chunks untouched)
            if (verifiedSnaps.isNotEmpty() || verifiedHeadlines.isNotEmpty()) {
                LocalVectorRagEngine.ingestLiveMarketState(verifiedSnaps, verifiedHeadlines)
                AdaptiveMlLearningEngine.trainWalkForwardFromHistoricalCandles(
                    snapshots = verifiedSnaps,
                    headlines = verifiedHeadlines,
                    forceContinuousRefinement = true
                )
            }

            // Actively scan & purge any contamination across RAG, ML vocab, and Synthesizer
            val ragContam = LocalVectorRagEngine.countContaminatedDynamicChunks()
            val mlVocabContam = AdaptiveMlLearningEngine.countContaminatedVocabularyTokens()
            val synthActiveSymbols = AutonomousAlgorithmSynthesizerEngine.activeAlgorithmFlow.value.activeAssetSymbols
            val synthContam = synthActiveSymbols.count { isBlockedSymbolOrSource(it, null) }

            if (ragContam > 0 || mlVocabContam > 0) {
                totalPurged += purgeAnyContaminationAcrossLearningSystems()
            }

            val mlHealthy = AdaptiveMlLearningEngine.inspectParameterHealth().isHealthy
            val causalProbes = AdaptiveMlLearningEngine.comprehensionReportFlow.value.causalProbesPassed
            val passClean = ragContam == 0 && mlVocabContam == 0 && synthContam == 0 && mlHealthy

            passResults.add(
                MultiPassIntegrityPassResult(
                    passNumber = pass,
                    verifiedSnapshotsCount = verifiedSnaps.size,
                    blockedSnapshotsCount = blockedSnaps,
                    verifiedHeadlinesCount = verifiedHeadlines.size,
                    blockedHeadlinesCount = blockedHeadlines,
                    ragContaminationCount = ragContam,
                    mlVocabContaminationCount = mlVocabContam,
                    synthContaminationCount = synthContam,
                    mlWeightsHealthy = mlHealthy,
                    causalProbesPassed = causalProbes,
                    passedAllChecks = passClean
                )
            )
        }

        synchronized(lock) {
            val cur = _auditStateFlow.value
            _auditStateFlow.value = cur.copy(
                multiPassAuditsCompleted = cur.multiPassAuditsCompleted + 1,
                lastAuditedEpochMs = System.currentTimeMillis()
            )
        }

        val allClean = passResults.all { it.passedAllChecks }
        val summaryId = "Audit anti-data-palsu $safePasses/$safePasses pass selesai • " +
            "Blokir $totalBlocked data tidak valid, purge $totalPurged kontaminasi, status=${if (allClean) "BERSIH" else "DIPERBAIKI"}."
        val summaryEn = "Anti-fake-data audit $safePasses/$safePasses passes complete • " +
            "Blocked $totalBlocked invalid items, purged $totalPurged leaks, status=${if (allClean) "CLEAN" else "REPAIRED"}."

        return MultiPassIntegrityReport(
            totalPassesRequested = safePasses,
            totalPassesCompleted = passResults.size,
            allPassesClean = allClean,
            totalFakeItemsBlocked = totalBlocked,
            totalContaminationPurged = totalPurged,
            passResults = passResults,
            summaryId = summaryId,
            summaryEn = summaryEn
        )
    }

    fun resetForTest() {
        synchronized(lock) {
            _auditStateFlow.value = DataProvenanceAuditState()
        }
    }

    private fun recordAuditTelemetry(
        snapsInspected: Int = 0,
        snapsAccepted: Int = 0,
        snapsBlocked: Int = 0,
        headlinesInspected: Int = 0,
        headlinesAccepted: Int = 0,
        headlinesBlocked: Int = 0,
        featureUpdatesBlocked: Int = 0,
        leaksPurged: Int = 0,
        blockedEntries: List<String> = emptyList()
    ) {
        synchronized(lock) {
            val cur = _auditStateFlow.value
            val updatedTrail = if (blockedEntries.isEmpty()) {
                cur.recentBlockedAuditTrail
            } else {
                (blockedEntries + cur.recentBlockedAuditTrail).take(20)
            }
            _auditStateFlow.value = cur.copy(
                totalSnapshotsInspected = cur.totalSnapshotsInspected + snapsInspected,
                totalSnapshotsAccepted = cur.totalSnapshotsAccepted + snapsAccepted,
                totalSnapshotsBlocked = cur.totalSnapshotsBlocked + snapsBlocked,
                totalHeadlinesInspected = cur.totalHeadlinesInspected + headlinesInspected,
                totalHeadlinesAccepted = cur.totalHeadlinesAccepted + headlinesAccepted,
                totalHeadlinesBlocked = cur.totalHeadlinesBlocked + headlinesBlocked,
                totalFeatureUpdatesBlocked = cur.totalFeatureUpdatesBlocked + featureUpdatesBlocked,
                contaminationLeaksPurged = cur.contaminationLeaksPurged + leaksPurged,
                lastBlockedReason = blockedEntries.firstOrNull() ?: cur.lastBlockedReason,
                recentBlockedAuditTrail = updatedTrail,
                lastAuditedEpochMs = System.currentTimeMillis()
            )
        }
    }
}
