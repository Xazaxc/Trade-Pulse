package com.example.domain

import com.example.data.AssetCategory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

/**
 * Pilar 7 — Global Analysis Cache Version.
 * Synchronizes cache invalidation across Markets, AssetDetail, Portfolio, Swarm, and hotInsights.
 */
object AnalysisCacheVersion {
    private val counter = AtomicLong(1L)
    private val _versionFlow = MutableStateFlow(1L)
    val versionFlow: StateFlow<Long> = _versionFlow.asStateFlow()

    @Volatile
    var lastBumpReason: String = "init"
        private set

    fun current(): Long = counter.get()

    fun bump(reason: String = "update"): Long {
        val next = counter.incrementAndGet()
        lastBumpReason = reason
        _versionFlow.value = next
        return next
    }
}

/**
 * Pilar 5 — Market Microstructure Profile per Asset Class.
 *
 * Isolates per-second tick analytics, VPIN order-flow toxicity, and BOCPD jump detection
 * so assets without live tick feeds (daily-spread Antam/Digital Gold or closed IDX equity sessions)
 * fall back safely without generating noisy or fabricated signals.
 */
enum class AssetMarketProfile(
    val allowsPerSecondTicks: Boolean,
    val allowsIntradayVpin: Boolean,
    val allowsIntradayBocpd: Boolean,
    val labelId: String,
    val labelEn: String
) {
    CRYPTO_24_7(
        allowsPerSecondTicks = true,
        allowsIntradayVpin = true,
        allowsIntradayBocpd = true,
        labelId = "Kripto 24/7",
        labelEn = "24/7 Crypto"
    ),
    EQUITY_SESSION(
        allowsPerSecondTicks = true,
        allowsIntradayVpin = true,
        allowsIntradayBocpd = true,
        labelId = "Bursa Sesi Aktif",
        labelEn = "Session Equity"
    ),
    GOLD_DAILY_SPREAD(
        allowsPerSecondTicks = false,
        allowsIntradayVpin = false,
        allowsIntradayBocpd = false,
        labelId = "Emas Spread Harian",
        labelEn = "Daily Spread Gold"
    );

    companion object {
        private val DAILY_GOLD_KEYWORDS = listOf(
            "ANTAM", "PEGADAIAN", "LAKUEMAS", "INDOGOLD", "PLUANG_GOLD", "TREASURY_GOLD", "EMAS_"
        )

        fun resolve(
            category: AssetCategory?,
            symbol: String?,
            isSessionOpen: Boolean = true
        ): AssetMarketProfile {
            val upper = symbol.orEmpty().trim().uppercase(Locale.US)
            if (DAILY_GOLD_KEYWORDS.any { upper.contains(it) }) {
                return GOLD_DAILY_SPREAD
            }
            return when (category) {
                AssetCategory.CRYPTO -> CRYPTO_24_7
                AssetCategory.IDX_STOCK, AssetCategory.US_STOCK, AssetCategory.INDEX -> {
                    if (isSessionOpen) EQUITY_SESSION else EQUITY_SESSION
                }
                AssetCategory.FOREX, AssetCategory.FUTURES -> {
                    if (upper.startsWith("ANTAM") || upper == "GOLD_ID") GOLD_DAILY_SPREAD else EQUITY_SESSION
                }
                null -> {
                    if (upper.contains("BTC") || upper.contains("ETH") || upper.contains("SOL")) {
                        CRYPTO_24_7
                    } else {
                        EQUITY_SESSION
                    }
                }
            }
        }

        fun isMicrostructureActive(profile: AssetMarketProfile, isSessionOpen: Boolean): Boolean {
            return when (profile) {
                CRYPTO_24_7 -> true
                EQUITY_SESSION -> isSessionOpen
                GOLD_DAILY_SPREAD -> false
            }
        }
    }
}

/**
 * Pilar 6 — Structured Catalyst Classification extracted by `gemini-3.5-flash-lite`
 * when `needsCloudArbitration` fires (with deterministic offline JSON fallback).
 */
enum class CloudCatalystType {
    CENTRAL_BANK,
    EARNINGS_SURPRISE,
    REGULATION_LEGAL,
    MACRO_SHOCK,
    NOISE;

    companion object {
        fun parseOrDefault(raw: String?): CloudCatalystType {
            val key = raw.orEmpty().trim().uppercase(Locale.US)
            return entries.firstOrNull { it.name == key } ?: NOISE
        }
    }
}

enum class CatalystSeverity {
    LOW,
    MEDIUM,
    HIGH;

    companion object {
        fun parseOrDefault(raw: String?): CatalystSeverity {
            val key = raw.orEmpty().trim().uppercase(Locale.US)
            return entries.firstOrNull { it.name == key } ?: LOW
        }
    }
}

data class CloudCatalystAssessment(
    val symbol: String,
    val catalystType: CloudCatalystType = CloudCatalystType.NOISE,
    val severity: CatalystSeverity = CatalystSeverity.LOW,
    val trapWarning: Boolean = false,
    val summaryId: String = "",
    val summaryEn: String = "",
    val fromCloud: Boolean = false,
    val evaluatedAtEpochMs: Long = 0L
) {
    companion object {
        /**
         * Strict JSON parser for `gemini-3.5-flash-lite` arbitration payloads.
         * Returns null if malformed so callers automatically fall back to deterministic local extraction.
         */
        fun parseStrictJson(
            symbol: String,
            rawJson: String?,
            nowEpochMs: Long = System.currentTimeMillis()
        ): CloudCatalystAssessment? {
            if (rawJson.isNullOrBlank()) return null
            return runCatching {
                val trimmed = rawJson.trim()
                    .removePrefix("```json")
                    .removePrefix("```")
                    .removeSuffix("```")
                    .trim()
                val obj = JSONObject(trimmed)
                val cat = CloudCatalystType.parseOrDefault(obj.optString("catalystType"))
                val sev = CatalystSeverity.parseOrDefault(obj.optString("severity"))
                val trap = obj.optBoolean("trapWarning", false)
                val summary = obj.optString("summary", "").ifBlank { obj.optString("rationale", "") }.trim().take(200)
                CloudCatalystAssessment(
                    symbol = symbol.trim().uppercase(Locale.US),
                    catalystType = cat,
                    severity = sev,
                    trapWarning = trap,
                    summaryId = summary,
                    summaryEn = summary,
                    fromCloud = true,
                    evaluatedAtEpochMs = nowEpochMs
                )
            }.getOrNull()
        }

        /**
         * Deterministic offline fallback catalyst extractor (zero network, < 1 ms).
         */
        fun buildDeterministicFallback(
            symbol: String,
            headlineTexts: List<String>,
            bocpdProb: Double,
            vpinHawkesDivergence: Boolean,
            nowEpochMs: Long = System.currentTimeMillis()
        ): CloudCatalystAssessment {
            val corpus = headlineTexts.joinToString(" ").lowercase(Locale.US)
            val catalystType = when {
                listOf("fomc", "fed", "bank indonesia", "suku bunga", "rate hike", "rate cut", "powell", "ecb", "boj")
                    .any { corpus.contains(it) } -> CloudCatalystType.CENTRAL_BANK
                listOf("earnings", "laba", "pendapatan", "revenue", "eps", "guidance", "dividen", "kuartal")
                    .any { corpus.contains(it) } -> CloudCatalystType.EARNINGS_SURPRISE
                listOf("sec", "ojk", "regulasi", "regulation", "lawsuit", "sanksi", "sanction", "antitrust", "ban")
                    .any { corpus.contains(it) } -> CloudCatalystType.REGULATION_LEGAL
                listOf("war", "perang", "tariff", "tarif", "recession", "resesi", "inflation", "inflasi", "geopolitik", "default", "crash")
                    .any { corpus.contains(it) } -> CloudCatalystType.MACRO_SHOCK
                else -> CloudCatalystType.NOISE
            }
            val severity = when {
                bocpdProb >= 0.70 || (catalystType == CloudCatalystType.MACRO_SHOCK && vpinHawkesDivergence) -> CatalystSeverity.HIGH
                catalystType != CloudCatalystType.NOISE || bocpdProb >= 0.52 -> CatalystSeverity.MEDIUM
                else -> CatalystSeverity.LOW
            }
            val trapWarning = vpinHawkesDivergence ||
                (severity == CatalystSeverity.HIGH && catalystType in setOf(CloudCatalystType.MACRO_SHOCK, CloudCatalystType.REGULATION_LEGAL))

            val symUpper = symbol.trim().uppercase(Locale.US)
            return CloudCatalystAssessment(
                symbol = symUpper,
                catalystType = catalystType,
                severity = severity,
                trapWarning = trapWarning,
                summaryId = "Klasifikasi lokal $symUpper: katalis ${catalystType.name} (tingkat ${severity.name}${if (trapWarning) ", waspada jebakan" else ""}).",
                summaryEn = "Local classification $symUpper: ${catalystType.name} catalyst (${severity.name} severity${if (trapWarning) ", trap warning" else ""}).",
                fromCloud = false,
                evaluatedAtEpochMs = nowEpochMs
            )
        }
    }
}

enum class MacroStressLevel(val labelId: String, val labelEn: String) {
    LOW("Rendah", "Low"),
    MODERATE("Moderat", "Moderate"),
    ELEVATED("Meningkat", "Elevated"),
    CRITICAL("Kritis", "Critical")
}

/**
 * Pilar 4 — Single Drift & Trap Contract (`UnifiedRegimeAndTrapState`).
 *
 * Unifies:
 * - Drift detectors: River ADWIN + BOCPD (+ FOMC shock shield)
 * - Trap detectors: Historical Trap Cosine + Round-2 VPIN-Hawkes Divergence + Cloud Trap Veto
 * - Macro stress level from Hybrid Macro Assistant
 *
 * Consumed consistently by Swarm, AssetDetail, PortfolioRebalancingEngine (1x/2x/3x pacing),
 * and QuantitativeAiContextBridge -> GeminiAiService.
 */
data class UnifiedRegimeAndTrapState(
    val isRegimeShift: Boolean = false,
    val isTrapDetected: Boolean = false,
    val macroStressLevel: MacroStressLevel = MacroStressLevel.LOW,
    val macroRiskScorePct: Int = 35,
    val adwinDriftDetected: Boolean = false,
    val bocpdProb: Double = 0.15,
    val fomcShieldActive: Boolean = false,
    val historicalTrapWarning: Boolean = false,
    val vpinHawkesDivergence: Boolean = false,
    val cloudTrapVeto: Boolean = false,
    val catalystAssessment: CloudCatalystAssessment? = null,
    val reasonsId: List<String> = emptyList(),
    val reasonsEn: List<String> = emptyList()
) {
    companion object {
        @JvmOverloads
        fun evaluate(
            adwinDriftDetected: Boolean = false,
            bocpdProb: Double = 0.15,
            fomcShieldActive: Boolean = false,
            historicalTrapWarning: Boolean = false,
            vpinHawkesDivergence: Boolean = false,
            macroRiskScorePct: Int = 35,
            catalystAssessment: CloudCatalystAssessment? = null
        ): UnifiedRegimeAndTrapState {
            val safeBocpd = (bocpdProb.takeIf { it.isFinite() } ?: 0.15).coerceIn(0.0, 1.0)
            val safeMacro = macroRiskScorePct.coerceIn(0, 100)
            val cloudTrap = catalystAssessment?.trapWarning == true
            val isRegimeShift = adwinDriftDetected || safeBocpd >= 0.62 || fomcShieldActive
            val isTrapDetected = historicalTrapWarning || vpinHawkesDivergence || cloudTrap

            val stressLevel = when {
                safeMacro >= 74 || (isRegimeShift && isTrapDetected) || catalystAssessment?.severity == CatalystSeverity.HIGH ->
                    MacroStressLevel.CRITICAL
                safeMacro >= 60 || isRegimeShift || isTrapDetected ->
                    MacroStressLevel.ELEVATED
                safeMacro >= 45 ->
                    MacroStressLevel.MODERATE
                else ->
                    MacroStressLevel.LOW
            }

            val reasonsId = ArrayList<String>(5)
            val reasonsEn = ArrayList<String>(5)
            if (adwinDriftDetected) {
                reasonsId.add("ADWIN mendeteksi pergeseran distribusi pasar")
                reasonsEn.add("ADWIN detected market concept drift")
            }
            if (safeBocpd >= 0.62) {
                reasonsId.add("BOCPD mendeteksi patahan rezim (${(safeBocpd * 100).toInt()}%)")
                reasonsEn.add("BOCPD detected regime break (${(safeBocpd * 100).toInt()}%)")
            }
            if (fomcShieldActive) {
                reasonsId.add("Perisai rapat suku bunga FOMC aktif")
                reasonsEn.add("Fed FOMC event shield active")
            }
            if (historicalTrapWarning) {
                reasonsId.add("Kemiripan tinggi dengan pola jebakan historis")
                reasonsEn.add("High similarity to historical trap setup")
            }
            if (vpinHawkesDivergence) {
                reasonsId.add("Divergensi arus volume VPIN vs berita Hawkes")
                reasonsEn.add("VPIN order-flow vs Hawkes news divergence")
            }
            if (cloudTrap) {
                reasonsId.add("Veto jebakan katalis (${catalystAssessment?.catalystType?.name})")
                reasonsEn.add("Catalyst trap veto (${catalystAssessment?.catalystType?.name})")
            }

            return UnifiedRegimeAndTrapState(
                isRegimeShift = isRegimeShift,
                isTrapDetected = isTrapDetected,
                macroStressLevel = stressLevel,
                macroRiskScorePct = safeMacro,
                adwinDriftDetected = adwinDriftDetected,
                bocpdProb = safeBocpd,
                fomcShieldActive = fomcShieldActive,
                historicalTrapWarning = historicalTrapWarning,
                vpinHawkesDivergence = vpinHawkesDivergence,
                cloudTrapVeto = cloudTrap,
                catalystAssessment = catalystAssessment,
                reasonsId = reasonsId,
                reasonsEn = reasonsEn
            )
        }
    }
}
