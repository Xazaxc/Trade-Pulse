package com.example.domain

import android.content.Context
import androidx.compose.runtime.Immutable
import com.example.util.AppLanguage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Behavioral archetype inferred purely from real on-device user interactions
 * (how the user interacts with stocks, app usage cadence, and top tapped controls).
 */
enum class AdaptiveUserPersona(
    val titleId: String,
    val titleEn: String,
    val summaryId: String,
    val summaryEn: String
) {
    BALANCED_SMART_INVESTOR(
        titleId = "Investor Cerdas Seimbang",
        titleEn = "Balanced Smart Investor",
        summaryId = "Pola penggunaan seimbang lintas pasar, portofolio, dan analisis.",
        summaryEn = "Balanced usage across markets, portfolio tracking, and analysis."
    ),
    ACTIVE_SCALPER_TRADER(
        titleId = "Trader Momentum Cepat",
        titleEn = "Active Momentum Trader",
        summaryId = "Sering memantau saham spesifik, timeframe cepat, dan pergerakan live.",
        summaryEn = "Frequently checks specific tickers, fast timeframes, and live momentum."
    ),
    SWING_CHART_ANALYST(
        titleId = "Analis Grafik & Proyeksi",
        titleEn = "Swing Chart & Forecast Analyst",
        summaryId = "Mendalami candlestick, indikator teknikal, dan proyeksi masa depan.",
        summaryEn = "Spends deep dwell time on candlesticks, technicals, and projections."
    ),
    GOLD_WEALTH_ACCUMULATOR(
        titleId = "Akumulator Emas & Kekayaan",
        titleEn = "Gold & Wealth Accumulator",
        summaryId = "Fokus pada pelacakan Emas Digital/Antam, P/L bersih, dan portofolio.",
        summaryEn = "Focused on Digital/Antam Gold tracking, net P/L, and portfolio growth."
    ),
    RISK_DISCIPLINED_STRATEGIST(
        titleId = "Perencana Risiko & Lot Presisi",
        titleEn = "Risk & Position-Sizing Strategist",
        summaryId = "Aktif menghitung ukuran lot, Risk-to-Reward, dan disiplin jurnal.",
        summaryEn = "Actively calculates position sizing, risk-to-reward, and trade plans."
    ),
    MULTI_MARKET_DISCOVERER(
        titleId = "Penjelajah Multi-Pasar Global",
        titleEn = "Multi-Market Global Explorer",
        summaryId = "Aktif menyaring kategori saham AS/IDX/Kripto, mencari ticker & berita.",
        summaryEn = "Frequently explores US/IDX/Crypto filters, ticker search, and news."
    )
}

enum class SynthesizedFeatureType {
    PERSONAL_ACTION_DOCK,
    FAVORITE_STOCKS_LIVE_RADAR,
    SMART_RISK_PREFILL_WIDGET,
    GOLD_ANTAM_PULSE_CARD,
    PROJECTION_FAST_TRACK_CARD,
    CADENCE_SMART_BRIEFING
}

enum class HomeSectionSlot {
    SYNTHESIZED_STUDIO,
    WEALTH_SUMMARY,
    PSYCHOLOGY_PULSE,
    GLOBAL_DASHBOARD
}

enum class UxDensityPreset(
    val labelId: String,
    val labelEn: String
) {
    COMPACT_PRO("Padat & Cepat (Pro)", "Compact Fast (Pro)"),
    BALANCED_HIG("Seimbang (Apple HIG)", "Balanced (Apple HIG)"),
    COMFORT_SPACIOUS("Lega & Nyaman", "Spacious Comfort")
}

@Immutable
data class StockBehaviorRecord(
    val tvSymbol: String,
    val symbol: String,
    val displayName: String,
    val categoryName: String,
    val openCount: Int = 0,
    val totalDwellMs: Long = 0L,
    val preferredTimeframe: String = "1D",
    val projectionViews: Int = 0,
    val alertActions: Int = 0,
    val portfolioAdds: Int = 0,
    val lastInteractedMs: Long = 0L
) {
    fun affinityScore(nowMs: Long = System.currentTimeMillis()): Double {
        val dwellMinutes = (totalDwellMs / 60_000.0).coerceIn(0.0, 240.0)
        val recencyHours = ((nowMs - lastInteractedMs).coerceAtLeast(0L) / 3_600_000.0)
        val recencyBoost = 1.0 / (1.0 + recencyHours * 0.04)
        val raw = openCount * 3.0 +
            ln(1.0 + dwellMinutes) * 4.2 +
            projectionViews * 2.0 +
            alertActions * 3.5 +
            portfolioAdds * 4.5
        return (raw * (0.65 + 0.35 * recencyBoost)).coerceAtLeast(0.0)
    }
}

@Immutable
data class TapActionRecord(
    val actionId: String,
    val labelId: String,
    val labelEn: String,
    val category: String,
    val tapCount: Int,
    val lastTappedMs: Long
)

@Immutable
data class SynthesizedQuickAction(
    val actionId: String,
    val labelId: String,
    val labelEn: String,
    val targetSymbol: String? = null,
    val targetFilter: String? = null,
    val targetTab: String? = null,
    val targetPortfolioSubTab: Int? = null,
    val tapEvidenceCount: Int = 0
)

@Immutable
data class SynthesizedFeatureModule(
    val featureId: String,
    val type: SynthesizedFeatureType,
    val titleId: String,
    val titleEn: String,
    val subtitleId: String,
    val subtitleEn: String,
    val rationaleId: String,
    val rationaleEn: String,
    val priorityScore: Double,
    val targetSymbols: List<String> = emptyList(),
    val quickActions: List<SynthesizedQuickAction> = emptyList(),
    val preferredTimeframe: String = "1D",
    val recommendedFilter: String = "ALL",
    val createdAtGeneration: Int = 1,
    val isPinned: Boolean = false
)

@Immutable
data class AdaptiveUxLayoutBlueprint(
    val persona: AdaptiveUserPersona = AdaptiveUserPersona.BALANCED_SMART_INVESTOR,
    val personaConfidencePct: Int = 45,
    val homeSectionOrder: List<HomeSectionSlot> = listOf(
        HomeSectionSlot.SYNTHESIZED_STUDIO,
        HomeSectionSlot.WEALTH_SUMMARY,
        HomeSectionSlot.PSYCHOLOGY_PULSE,
        HomeSectionSlot.GLOBAL_DASHBOARD
    ),
    val densityPreset: UxDensityPreset = UxDensityPreset.BALANCED_HIG,
    val preferredDefaultFilter: String = "ALL",
    val preferredChartTimeframe: String = "1D",
    val recommendedLandingTab: String = "MARKETS",
    val synthesizedFeatures: List<SynthesizedFeatureModule> = emptyList(),
    val dismissedFeatureIds: Set<String> = emptySet(),
    val pinnedFeatureIds: Set<String> = emptySet(),
    val topStocks: List<StockBehaviorRecord> = emptyList(),
    val topTapActions: List<TapActionRecord> = emptyList(),
    val totalInteractionsCollected: Int = 0,
    val totalSessionsObserved: Int = 0,
    val avgSessionDurationSec: Int = 0,
    val dominantUsageWindowId: String = "Fleksibel",
    val dominantUsageWindowEn: String = "Flexible",
    val rebuildGeneration: Int = 0,
    val lastRebuiltEpochMs: Long = 0L,
    val autoAdaptationEnabled: Boolean = true,
    val statusSummaryId: String = "Mengumpulkan interaksi saham, ritme sesi & tombol favorit untuk merakit fitur pribadi Anda.",
    val statusSummaryEn: String = "Collecting stock interactions, session cadence & favorite taps to synthesize personalized features."
) {
    fun isSafeAndValid(): Boolean {
        val validOrder = homeSectionOrder.isNotEmpty() && homeSectionOrder.distinct().size == homeSectionOrder.size
        val validConfidence = personaConfidencePct in 0..100
        val validFeatures = synthesizedFeatures.size <= 6 &&
            synthesizedFeatures.all { it.featureId.isNotBlank() && it.priorityScore.isFinite() }
        return validOrder && validConfidence && validFeatures
    }

    companion object {
        val Default = AdaptiveUxLayoutBlueprint()
    }
}

/**
 * Autonomous Behavioral Analytics, Dynamic Feature Synthesizer & UX Re-Builder Engine.
 *
 * 100% Native Declarative Feature Synthesis (Google Play Policy compliant — zero DCL).
 * Continuously observes:
 *  1) Stock interaction behavior (tickers opened, dwell duration, preferred timeframes, projections, alerts)
 *  2) App usage cadence (session frequency, quick check-in vs deep analysis, morning/midday/night rhythm, tab share)
 *  3) Tap heatmap (which buttons, filters, modules, and shortcuts the user taps most)
 *
 * Automatically synthesizes tailored interactive features and re-architects UX section order & density
 * on app exit/background (ON_STOP) or on user request, with atomic SharedPreferences persistence and
 * self-healing integrity checks registered under AlgorithmSelfHealingSupervisor (S14).
 */
object AutonomousFeatureSynthesizerEngine {

    const val MONITOR_ID = "MON_AUTONOMOUS_FEATURE_SYNTHESIZER"
    const val FLOWCHART_STEP = "S14:BehavioralFeatureSynthesizer"

    private const val PREFS_NAME = "tradepulse_autonomous_feature_synth_v1"
    private const val KEY_TELEMETRY_JSON = "behavioral_telemetry_json"
    private const val KEY_BLUEPRINT_JSON = "synthesized_blueprint_json"
    private const val KEY_AUTO_ENABLED = "auto_adaptation_enabled"

    private const val MAX_STOCK_RECORDS = 40
    private const val MAX_TAP_RECORDS = 48

    private val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val isRebuilding = AtomicBoolean(false)
    private val isLoaded = AtomicBoolean(false)

    // Passive in-memory behavioral stores (thread-safe, zero foreground recomposition overhead)
    private val stockBehaviors = ConcurrentHashMap<String, StockBehaviorRecord>()
    private val tapActions = ConcurrentHashMap<String, TapActionRecord>()
    private val tabVisits = ConcurrentHashMap<String, Int>()
    private val timeframeCounts = ConcurrentHashMap<String, Int>()
    private val dismissedFeatureIds = ConcurrentHashMap.newKeySet<String>()
    private val pinnedFeatureIds = ConcurrentHashMap.newKeySet<String>()

    private val totalSessions = AtomicInteger(0)
    private val totalForegroundMs = AtomicLong(0L)
    private val quickSessions = AtomicInteger(0)
    private val deepSessions = AtomicInteger(0)
    private val morningSessions = AtomicInteger(0)
    private val middaySessions = AtomicInteger(0)
    private val nightSessions = AtomicInteger(0)
    private val totalInteractionEvents = AtomicInteger(0)
    private val rebuildGeneration = AtomicInteger(0)

    @Volatile
    private var currentSessionStartMs: Long = 0L

    @Volatile
    private var activeStockSymbol: String? = null

    @Volatile
    private var activeStockEnteredMs: Long = 0L

    @Volatile
    private var autoAdaptationEnabled: Boolean = true

    @Volatile
    private var injectedFaultFlag: Boolean = false

    @Volatile
    private var lastPersistedContext: Context? = null

    private val _blueprintFlow = MutableStateFlow(AdaptiveUxLayoutBlueprint.Default)
    val blueprintFlow: StateFlow<AdaptiveUxLayoutBlueprint> = _blueprintFlow.asStateFlow()

    fun loadPersistedState(context: Context): AdaptiveUxLayoutBlueprint {
        return runCatching {
            val appCtx = context.applicationContext
            lastPersistedContext = appCtx
            val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            autoAdaptationEnabled = prefs.getBoolean(KEY_AUTO_ENABLED, true)

            val rawTelemetry = prefs.getString(KEY_TELEMETRY_JSON, null)
            if (!rawTelemetry.isNullOrBlank()) {
                hydrateTelemetryFromJson(rawTelemetry)
            }

            val rawBlueprint = prefs.getString(KEY_BLUEPRINT_JSON, null)
            val parsed = rawBlueprint?.let { decodeBlueprintJson(it) }
            val resolved = if (parsed != null && parsed.isSafeAndValid()) {
                parsed.copy(autoAdaptationEnabled = autoAdaptationEnabled)
            } else {
                synthesizeBlueprintLocked(language = AppLanguage.ID, incrementGeneration = false)
            }
            isLoaded.set(true)
            _blueprintFlow.value = resolved
            resolved
        }.getOrElse {
            AdaptiveUxLayoutBlueprint.Default
        }
    }

    fun onSessionStarted(context: Context? = null, nowMs: Long = System.currentTimeMillis()) {
        runCatching {
            if (context != null) {
                lastPersistedContext = context.applicationContext
                if (!isLoaded.get()) {
                    loadPersistedState(context)
                }
            }
            if (currentSessionStartMs > 0L) return
            currentSessionStartMs = nowMs
            totalSessions.incrementAndGet()
            val hour = Calendar.getInstance().apply { timeInMillis = nowMs }.get(Calendar.HOUR_OF_DAY)
            when (hour) {
                in 5..11 -> morningSessions.incrementAndGet()
                in 12..17 -> middaySessions.incrementAndGet()
                else -> nightSessions.incrementAndGet()
            }
        }
    }

    fun recordTabSelected(tabKey: String, nowMs: Long = System.currentTimeMillis()) {
        runCatching {
            val clean = tabKey.trim().uppercase(Locale.US)
            if (clean.isBlank()) return
            tabVisits.compute(clean) { _, prev -> (prev ?: 0) + 1 }
            val (labelId, labelEn) = when (clean) {
                "PORTFOLIO" -> "Tab Portofolio & Emas" to "Portfolio & Gold Tab"
                "CALCULATOR" -> "Kalkulator Risiko" to "Risk Calculator"
                else -> "Tab Pasar & Saham" to "Markets Tab"
            }
            recordTapAction(
                actionId = "tab_$clean",
                labelId = labelId,
                labelEn = labelEn,
                category = "NAVIGATION",
                nowMs = nowMs
            )
        }
    }

    fun recordStockOpened(
        tvSymbol: String,
        symbol: String,
        displayName: String,
        categoryName: String,
        nowMs: Long = System.currentTimeMillis()
    ) {
        runCatching {
            if (tvSymbol.isBlank() || symbol.isBlank()) return
            flushActiveStockDwell(nowMs)
            activeStockSymbol = tvSymbol
            activeStockEnteredMs = nowMs

            stockBehaviors.compute(tvSymbol) { _, prev ->
                if (prev == null) {
                    StockBehaviorRecord(
                        tvSymbol = tvSymbol,
                        symbol = symbol,
                        displayName = displayName.ifBlank { symbol },
                        categoryName = categoryName.ifBlank { "STOCK" },
                        openCount = 1,
                        lastInteractedMs = nowMs
                    )
                } else {
                    prev.copy(
                        symbol = symbol,
                        displayName = displayName.ifBlank { prev.displayName },
                        categoryName = categoryName.ifBlank { prev.categoryName },
                        openCount = prev.openCount + 1,
                        lastInteractedMs = nowMs
                    )
                }
            }
            trimStockStoreIfNeeded()
            recordTapAction(
                actionId = "open_stock_$symbol",
                labelId = "Buka $symbol",
                labelEn = "Open $symbol",
                category = "STOCK_DETAIL",
                nowMs = nowMs
            )
        }
    }

    fun recordStockClosed(nowMs: Long = System.currentTimeMillis()) {
        runCatching { flushActiveStockDwell(nowMs) }
    }

    fun recordStockDwellExplicit(
        tvSymbol: String,
        symbol: String,
        displayName: String,
        categoryName: String,
        dwellMs: Long,
        nowMs: Long = System.currentTimeMillis()
    ) {
        runCatching {
            if (tvSymbol.isBlank() || dwellMs <= 0L) return
            val boundedDwell = dwellMs.coerceIn(500L, 1_800_000L)
            stockBehaviors.compute(tvSymbol) { _, prev ->
                val base = prev ?: StockBehaviorRecord(
                    tvSymbol = tvSymbol,
                    symbol = symbol.ifBlank { tvSymbol },
                    displayName = displayName.ifBlank { symbol },
                    categoryName = categoryName.ifBlank { "STOCK" }
                )
                base.copy(
                    totalDwellMs = base.totalDwellMs + boundedDwell,
                    lastInteractedMs = nowMs
                )
            }
            trimStockStoreIfNeeded()
        }
    }

    fun recordChartTimeframeSelected(
        timeframeLabel: String,
        tvSymbol: String? = null,
        nowMs: Long = System.currentTimeMillis()
    ) {
        runCatching {
            val clean = timeframeLabel.trim().uppercase(Locale.US)
            if (clean.isBlank()) return
            timeframeCounts.compute(clean) { _, prev -> (prev ?: 0) + 1 }
            if (!tvSymbol.isNullOrBlank()) {
                stockBehaviors.computeIfPresent(tvSymbol) { _, prev ->
                    prev.copy(
                        preferredTimeframe = clean,
                        projectionViews = prev.projectionViews + 1,
                        lastInteractedMs = nowMs
                    )
                }
            }
            recordTapAction(
                actionId = "timeframe_$clean",
                labelId = "Chart $clean",
                labelEn = "$clean Chart",
                category = "CHART_TIMEFRAME",
                nowMs = nowMs
            )
        }
    }

    fun recordStockDeepAction(
        tvSymbol: String,
        actionType: String,
        nowMs: Long = System.currentTimeMillis()
    ) {
        runCatching {
            if (tvSymbol.isBlank()) return
            stockBehaviors.computeIfPresent(tvSymbol) { _, prev ->
                when (actionType) {
                    "PROJECTION" -> prev.copy(projectionViews = prev.projectionViews + 1, lastInteractedMs = nowMs)
                    "ALERT" -> prev.copy(alertActions = prev.alertActions + 1, lastInteractedMs = nowMs)
                    "PORTFOLIO_ADD" -> prev.copy(portfolioAdds = prev.portfolioAdds + 1, lastInteractedMs = nowMs)
                    else -> prev.copy(lastInteractedMs = nowMs)
                }
            }
        }
    }

    fun recordTapAction(
        actionId: String,
        labelId: String,
        labelEn: String,
        category: String,
        nowMs: Long = System.currentTimeMillis()
    ) {
        runCatching {
            val cleanId = actionId.trim()
            if (cleanId.isBlank()) return
            val countAfter = totalInteractionEvents.incrementAndGet()
            tapActions.compute(cleanId) { _, prev ->
                TapActionRecord(
                    actionId = cleanId,
                    labelId = labelId.ifBlank { prev?.labelId ?: cleanId },
                    labelEn = labelEn.ifBlank { prev?.labelEn ?: cleanId },
                    category = category.ifBlank { prev?.category ?: "GENERAL" },
                    tapCount = (prev?.tapCount ?: 0) + 1,
                    lastTappedMs = nowMs
                )
            }
            trimTapStoreIfNeeded()

            // First-session light milestone rebuild so users see live feature adaptation early without jitter
            if (autoAdaptationEnabled && (countAfter == 4 || countAfter == 10)) {
                val ctx = lastPersistedContext
                if (ctx != null) {
                    backgroundScope.launch {
                        runCatching {
                            rebuildAndPersistSync(ctx, AppLanguage.ID, triggerReason = "Milestone($countAfter)")
                        }
                    }
                }
            }
        }
    }

    fun setAutoAdaptationEnabled(context: Context?, enabled: Boolean) {
        runCatching {
            autoAdaptationEnabled = enabled
            context?.applicationContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                ?.edit()
                ?.putBoolean(KEY_AUTO_ENABLED, enabled)
                ?.apply()
            _blueprintFlow.value = _blueprintFlow.value.copy(autoAdaptationEnabled = enabled)
        }
    }

    fun dismissSynthesizedFeature(context: Context?, featureId: String, language: AppLanguage = AppLanguage.ID) {
        runCatching {
            if (featureId.isBlank()) return
            dismissedFeatureIds.add(featureId)
            pinnedFeatureIds.remove(featureId)
            val updated = synthesizeBlueprintLocked(language = language, incrementGeneration = false)
            _blueprintFlow.value = updated
            if (context != null) persistAll(context.applicationContext, updated)
        }
    }

    fun togglePinSynthesizedFeature(context: Context?, featureId: String, language: AppLanguage = AppLanguage.ID) {
        runCatching {
            if (featureId.isBlank()) return
            if (featureId in pinnedFeatureIds) {
                pinnedFeatureIds.remove(featureId)
            } else {
                pinnedFeatureIds.add(featureId)
                dismissedFeatureIds.remove(featureId)
            }
            val updated = synthesizeBlueprintLocked(language = language, incrementGeneration = false)
            _blueprintFlow.value = updated
            if (context != null) persistAll(context.applicationContext, updated)
        }
    }

    fun restoreAllDismissedFeatures(context: Context?, language: AppLanguage = AppLanguage.ID) {
        runCatching {
            dismissedFeatureIds.clear()
            val updated = synthesizeBlueprintLocked(language = language, incrementGeneration = true)
            _blueprintFlow.value = updated
            if (context != null) persistAll(context.applicationContext, updated)
        }
    }

    /**
     * Triggered automatically when the user backgrounds/exits the app (Lifecycle.Event.ON_STOP).
     * Flushes session duration & stock dwell, analyzes all accumulated usage data,
     * synthesizes new/improved personalized features & UX layout blueprint, and persists atomically.
     */
    fun onAppExitedOrBackgrounded(
        context: Context,
        language: AppLanguage = AppLanguage.ID,
        nowMs: Long = System.currentTimeMillis()
    ) {
        val appCtx = context.applicationContext
        lastPersistedContext = appCtx
        runCatching {
            flushActiveStockDwell(nowMs)
            if (currentSessionStartMs > 0L) {
                val durationMs = (nowMs - currentSessionStartMs).coerceIn(1_000L, 7_200_000L)
                totalForegroundMs.addAndGet(durationMs)
                if (durationMs < 90_000L) {
                    quickSessions.incrementAndGet()
                } else if (durationMs >= 180_000L) {
                    deepSessions.incrementAndGet()
                }
                currentSessionStartMs = 0L
            }
        }
        if (!isRebuilding.compareAndSet(false, true)) return
        backgroundScope.launch {
            try {
                rebuildAndPersistSync(appCtx, language, triggerReason = "PostExit(ON_STOP)")
            } finally {
                isRebuilding.set(false)
            }
        }
    }

    /**
     * Synchronous full behavioral analysis + dynamic feature creation + UX re-architecture.
     * Safe to invoke both post-exit and on-demand from Adaptive Studio / unit tests.
     */
    @Synchronized
    fun rebuildAndPersistSync(
        context: Context?,
        language: AppLanguage = AppLanguage.ID,
        triggerReason: String = "ManualRebuild"
    ): AdaptiveUxLayoutBlueprint {
        return runCatching {
            if (!autoAdaptationEnabled) {
                val current = _blueprintFlow.value.copy(autoAdaptationEnabled = false)
                if (context != null) persistAll(context.applicationContext, current)
                return current
            }
            val next = synthesizeBlueprintLocked(language = language, incrementGeneration = true)
            val safeBlueprint = if (next.isSafeAndValid()) next else AdaptiveUxLayoutBlueprint.Default
            _blueprintFlow.value = safeBlueprint
            if (context != null) {
                persistAll(context.applicationContext, safeBlueprint)
            }
            AppExecutionLogBus.log(
                category = ProcessLogCategory.ML_LEARNING,
                severity = ProcessLogSeverity.INFO,
                algorithmName = "AutonomousFeatureSynthesizer",
                stageFlow = "$FLOWCHART_STEP -> $triggerReason -> Gen#${safeBlueprint.rebuildGeneration}",
                message = if (language == AppLanguage.ID) {
                    "Algoritma membangun ulang ${safeBlueprint.synthesizedFeatures.size} fitur adaptif untuk profil ${safeBlueprint.persona.titleId} (${safeBlueprint.personaConfidencePct}%) dari ${safeBlueprint.totalInteractionsCollected} interaksi."
                } else {
                    "Algorithm rebuilt ${safeBlueprint.synthesizedFeatures.size} adaptive features for ${safeBlueprint.persona.titleEn} (${safeBlueprint.personaConfidencePct}%) from ${safeBlueprint.totalInteractionsCollected} interactions."
                },
                actionTaken = "Persona=${safeBlueprint.persona.name}, Features=${safeBlueprint.synthesizedFeatures.joinToString(",") { it.type.name }}"
            )
            safeBlueprint
        }.getOrElse {
            _blueprintFlow.value
        }
    }

    @Synchronized
    private fun synthesizeBlueprintLocked(
        language: AppLanguage,
        incrementGeneration: Boolean
    ): AdaptiveUxLayoutBlueprint {
        val nowMs = System.currentTimeMillis()
        val sortedStocks = stockBehaviors.values
            .sortedByDescending { it.affinityScore(nowMs) }
            .take(8)
        val sortedTaps = tapActions.values
            .sortedWith(compareByDescending<TapActionRecord> { it.tapCount }.thenByDescending { it.lastTappedMs })
            .take(10)

        val sessions = totalSessions.get().coerceAtLeast(1)
        val interactions = totalInteractionEvents.get()
        val avgSec = ((totalForegroundMs.get() / sessions) / 1000L).toInt().coerceIn(0, 7200)

        // Category signal accumulation from real taps + stock interactions + tab visits
        val goldScore = (tapCountByCategory("PORTFOLIO_GOLD") * 3.0) +
            sortedStocks.filter { it.categoryName.contains("GOLD", true) || it.categoryName.contains("COMMOD", true) }
                .sumOf { it.affinityScore(nowMs) * 0.7 } +
            (tabVisits["PORTFOLIO"] ?: 0) * 1.4

        val calcRiskScore = (tapCountByCategory("RISK_CALCULATOR") * 3.2) +
            (tabVisits["CALCULATOR"] ?: 0) * 3.0 +
            (tapCountByCategory("PSYCHOLOGY_JOURNAL") * 1.8)

        val fastTimeframeHits = (timeframeCounts["1S"] ?: 0) + (timeframeCounts["1D"] ?: 0)
        val swingTimeframeHits = (timeframeCounts["1W"] ?: 0) + (timeframeCounts["1M"] ?: 0) + (timeframeCounts["1Y"] ?: 0)
        val totalDwellSec = sortedStocks.sumOf { it.totalDwellMs } / 1000.0
        val totalStockOpens = sortedStocks.sumOf { it.openCount }
        val totalProjections = sortedStocks.sumOf { it.projectionViews }

        val scalperScore = fastTimeframeHits * 3.0 +
            totalStockOpens * 1.4 +
            quickSessions.get() * 2.2 +
            tapCountByCategory("PRICE_ALERT") * 2.5

        val swingScore = swingTimeframeHits * 3.2 +
            (totalDwellSec / 45.0).coerceAtMost(25.0) +
            totalProjections * 2.4 +
            deepSessions.get() * 2.5

        val explorerScore = tapCountByCategory("MARKET_FILTER") * 2.4 +
            tapCountByCategory("SEARCH") * 2.8 +
            tapCountByCategory("NEWS_BRIEFING") * 2.2 +
            sortedStocks.map { it.categoryName }.distinct().size * 2.0

        val personaScores = listOf(
            AdaptiveUserPersona.ACTIVE_SCALPER_TRADER to scalperScore,
            AdaptiveUserPersona.SWING_CHART_ANALYST to swingScore,
            AdaptiveUserPersona.GOLD_WEALTH_ACCUMULATOR to goldScore,
            AdaptiveUserPersona.RISK_DISCIPLINED_STRATEGIST to calcRiskScore,
            AdaptiveUserPersona.MULTI_MARKET_DISCOVERER to explorerScore
        ).sortedByDescending { it.second }

        val topPersonaEntry = personaScores.first()
        val secondPersonaScore = personaScores.getOrNull(1)?.second ?: 0.0
        val totalSignalMass = personaScores.sumOf { it.second }.coerceAtLeast(1.0)

        val persona = if (interactions < 3 || topPersonaEntry.second < 4.0) {
            AdaptiveUserPersona.BALANCED_SMART_INVESTOR
        } else {
            topPersonaEntry.first
        }

        val confidencePct = if (persona == AdaptiveUserPersona.BALANCED_SMART_INVESTOR) {
            (42 + interactions * 4).coerceIn(42, 68)
        } else {
            val dominance = ((topPersonaEntry.second - secondPersonaScore * 0.45) / totalSignalMass).coerceIn(0.15, 1.0)
            val evidenceBoost = (ln(1.0 + interactions) * 14.0).coerceAtMost(35.0)
            (48.0 + dominance * 32.0 + evidenceBoost).roundToInt().coerceIn(55, 98)
        }

        // Preferred chart timeframe
        val preferredTf = timeframeCounts.entries
            .maxByOrNull { it.value }
            ?.key
            ?: when (persona) {
                AdaptiveUserPersona.ACTIVE_SCALPER_TRADER -> "1S"
                AdaptiveUserPersona.SWING_CHART_ANALYST -> "1W"
                else -> "1D"
            }

        // Preferred market filter inferred from stock interactions & filter taps
        val preferredFilter = inferPreferredMarketFilter(sortedStocks, sortedTaps, persona)

        // Dominant time-of-day usage cadence
        val (windowId, windowEn) = when {
            morningSessions.get() >= middaySessions.get() && morningSessions.get() >= nightSessions.get() && morningSessions.get() > 0 ->
                "Pagi (Pre-Market IDX)" to "Morning (IDX Open)"
            nightSessions.get() >= morningSessions.get() && nightSessions.get() >= middaySessions.get() && nightSessions.get() > 0 ->
                "Malam (Sesi US & Kripto)" to "Night (US & Crypto)"
            middaySessions.get() > 0 ->
                "Siang (Aktif Intraday)" to "Midday (Intraday)"
            else ->
                "Fleksibel" to "Flexible"
        }

        val densityPreset = when {
            persona == AdaptiveUserPersona.ACTIVE_SCALPER_TRADER || quickSessions.get() > deepSessions.get() + 1 ->
                UxDensityPreset.COMPACT_PRO
            persona == AdaptiveUserPersona.GOLD_WEALTH_ACCUMULATOR && deepSessions.get() >= quickSessions.get() ->
                UxDensityPreset.COMFORT_SPACIOUS
            else ->
                UxDensityPreset.BALANCED_HIG
        }

        val recommendedTab = when (persona) {
            AdaptiveUserPersona.GOLD_WEALTH_ACCUMULATOR -> "PORTFOLIO"
            AdaptiveUserPersona.RISK_DISCIPLINED_STRATEGIST -> "CALCULATOR"
            else -> "MARKETS"
        }

        val gen = if (incrementGeneration) rebuildGeneration.incrementAndGet() else rebuildGeneration.get().coerceAtLeast(1)

        // Dynamically synthesize real interactive feature modules based on the user's behavioral fingerprint
        val synthesized = buildSynthesizedFeatureModules(
            persona = persona,
            topStocks = sortedStocks,
            topTaps = sortedTaps,
            goldScore = goldScore,
            calcRiskScore = calcRiskScore,
            swingScore = swingScore,
            scalperScore = scalperScore,
            preferredTf = preferredTf,
            preferredFilter = preferredFilter,
            windowId = windowId,
            windowEn = windowEn,
            generation = gen
        )

        // Dynamically re-architect home section order based on persona
        val sectionOrder = when (persona) {
            AdaptiveUserPersona.GOLD_WEALTH_ACCUMULATOR -> listOf(
                HomeSectionSlot.WEALTH_SUMMARY,
                HomeSectionSlot.SYNTHESIZED_STUDIO,
                HomeSectionSlot.GLOBAL_DASHBOARD,
                HomeSectionSlot.PSYCHOLOGY_PULSE
            )
            AdaptiveUserPersona.RISK_DISCIPLINED_STRATEGIST -> listOf(
                HomeSectionSlot.SYNTHESIZED_STUDIO,
                HomeSectionSlot.PSYCHOLOGY_PULSE,
                HomeSectionSlot.WEALTH_SUMMARY,
                HomeSectionSlot.GLOBAL_DASHBOARD
            )
            AdaptiveUserPersona.ACTIVE_SCALPER_TRADER -> listOf(
                HomeSectionSlot.SYNTHESIZED_STUDIO,
                HomeSectionSlot.GLOBAL_DASHBOARD,
                HomeSectionSlot.WEALTH_SUMMARY,
                HomeSectionSlot.PSYCHOLOGY_PULSE
            )
            else -> listOf(
                HomeSectionSlot.SYNTHESIZED_STUDIO,
                HomeSectionSlot.WEALTH_SUMMARY,
                HomeSectionSlot.PSYCHOLOGY_PULSE,
                HomeSectionSlot.GLOBAL_DASHBOARD
            )
        }

        val summaryId = "Gen #$gen • Profil ${persona.titleId} ($confidencePct%) • ${synthesized.size} fitur otomatis aktif dari $interactions interaksi."
        val summaryEn = "Gen #$gen • ${persona.titleEn} ($confidencePct%) • ${synthesized.size} auto-built features from $interactions interactions."

        return AdaptiveUxLayoutBlueprint(
            persona = persona,
            personaConfidencePct = confidencePct,
            homeSectionOrder = sectionOrder,
            densityPreset = densityPreset,
            preferredDefaultFilter = preferredFilter,
            preferredChartTimeframe = preferredTf,
            recommendedLandingTab = recommendedTab,
            synthesizedFeatures = synthesized,
            dismissedFeatureIds = dismissedFeatureIds.toSet(),
            pinnedFeatureIds = pinnedFeatureIds.toSet(),
            topStocks = sortedStocks,
            topTapActions = sortedTaps,
            totalInteractionsCollected = interactions,
            totalSessionsObserved = totalSessions.get(),
            avgSessionDurationSec = avgSec,
            dominantUsageWindowId = windowId,
            dominantUsageWindowEn = windowEn,
            rebuildGeneration = gen,
            lastRebuiltEpochMs = nowMs,
            autoAdaptationEnabled = autoAdaptationEnabled,
            statusSummaryId = summaryId,
            statusSummaryEn = summaryEn
        )
    }

    private fun buildSynthesizedFeatureModules(
        persona: AdaptiveUserPersona,
        topStocks: List<StockBehaviorRecord>,
        topTaps: List<TapActionRecord>,
        goldScore: Double,
        calcRiskScore: Double,
        swingScore: Double,
        scalperScore: Double,
        preferredTf: String,
        preferredFilter: String,
        windowId: String,
        windowEn: String,
        generation: Int
    ): List<SynthesizedFeatureModule> {
        val candidates = mutableListOf<SynthesizedFeatureModule>()

        // 1. Dynamic Quick-Launch Action Dock — built directly from user's most-tapped controls & favorite tickers
        val quickActions = buildQuickActionsFromBehavior(topStocks, topTaps, preferredFilter)
        val topTapHint = topTaps.firstOrNull()
        candidates += SynthesizedFeatureModule(
            featureId = "feat_personal_action_dock",
            type = SynthesizedFeatureType.PERSONAL_ACTION_DOCK,
            titleId = "Pintasan Otomatis Anda",
            titleEn = "Your Auto-Built Shortcuts",
            subtitleId = "Disusun dari tombol & aset yang paling sering Anda ketuk",
            subtitleEn = "Built from your most frequently tapped actions & tickers",
            rationaleId = if (topTapHint != null) {
                "Dibuat karena '${topTapHint.labelId}' diketuk ${topTapHint.tapCount}x beserta ${topTaps.size} pola tombol lain."
            } else {
                "Siap beradaptasi otomatis setiap kali Anda mengetuk saham, tab, atau kalkulator."
            },
            rationaleEn = if (topTapHint != null) {
                "Created because '${topTapHint.labelEn}' was tapped ${topTapHint.tapCount}x across ${topTaps.size} tracked actions."
            } else {
                "Adapts automatically as you tap stocks, tabs, and tools."
            },
            priorityScore = 92.0 + min(8.0, topTaps.size.toDouble()),
            targetSymbols = topStocks.take(3).map { it.tvSymbol },
            quickActions = quickActions,
            preferredTimeframe = preferredTf,
            recommendedFilter = preferredFilter,
            createdAtGeneration = generation,
            isPinned = "feat_personal_action_dock" in pinnedFeatureIds
        )

        // 2. Favorite Stocks Live Radar — synthesized once user interacts with 1+ stocks
        if (topStocks.isNotEmpty()) {
            val lead = topStocks.first()
            candidates += SynthesizedFeatureModule(
                featureId = "feat_favorite_stock_radar",
                type = SynthesizedFeatureType.FAVORITE_STOCKS_LIVE_RADAR,
                titleId = "Radar Saham Andalan (${topStocks.take(4).size})",
                titleEn = "Favorite Stocks Radar (${topStocks.take(4).size})",
                subtitleId = "Pantauan 1-ketuk real-time untuk saham yang paling sering Anda buka",
                subtitleEn = "1-tap real-time monitor for the tickers you inspect most",
                rationaleId = "Dibuat karena Anda membuka ${lead.symbol} ${lead.openCount}x (${(lead.totalDwellMs / 1000L).coerceAtLeast(1)} dtk).",
                rationaleEn = "Created because you opened ${lead.symbol} ${lead.openCount}x (${(lead.totalDwellMs / 1000L).coerceAtLeast(1)}s dwell).",
                priorityScore = (86.0 + min(12.0, lead.openCount * 2.0 + scalperScore * 0.3)),
                targetSymbols = topStocks.take(4).map { it.tvSymbol },
                preferredTimeframe = preferredTf,
                recommendedFilter = preferredFilter,
                createdAtGeneration = generation,
                isPinned = "feat_favorite_stock_radar" in pinnedFeatureIds
            )
        }

        // 3. Smart Risk Pre-Fill Widget — synthesized when user uses Calculator or checks multiple stocks
        if (calcRiskScore >= 2.0 || persona == AdaptiveUserPersona.RISK_DISCIPLINED_STRATEGIST || topStocks.size >= 2) {
            val anchorStock = topStocks.firstOrNull()
            candidates += SynthesizedFeatureModule(
                featureId = "feat_smart_risk_prefill",
                type = SynthesizedFeatureType.SMART_RISK_PREFILL_WIDGET,
                titleId = if (anchorStock != null) "Estimasi Lot & Risiko ${anchorStock.symbol}" else "Estimasi Risiko Cepat 1-Ketuk",
                titleEn = if (anchorStock != null) "${anchorStock.symbol} Quick Risk Sizer" else "1-Tap Quick Risk Sizer",
                subtitleId = "Hitung otomatis batas risiko 1% & 2% tanpa bolak-balik tab",
                subtitleEn = "Instant 1% & 2% risk sizing without switching tabs",
                rationaleId = "Dibuat otomatis dari intensitas penggunaan Kalkulator Risiko & analisis entry Anda.",
                rationaleEn = "Auto-created from your Risk Calculator usage and stock entry analysis.",
                priorityScore = (72.0 + min(26.0, calcRiskScore * 2.4)),
                targetSymbols = listOfNotNull(anchorStock?.tvSymbol),
                preferredTimeframe = preferredTf,
                createdAtGeneration = generation,
                isPinned = "feat_smart_risk_prefill" in pinnedFeatureIds
            )
        }

        // 4. Gold Digital & Antam Live Spread Monitor — synthesized for Gold/Portfolio-focused users
        if (goldScore >= 2.5 || persona == AdaptiveUserPersona.GOLD_WEALTH_ACCUMULATOR) {
            candidates += SynthesizedFeatureModule(
                featureId = "feat_gold_antam_pulse",
                type = SynthesizedFeatureType.GOLD_ANTAM_PULSE_CARD,
                titleId = "Monitor Cepat Emas & Antam",
                titleEn = "Gold Digital & Antam Quick Pulse",
                subtitleId = "Spot XAU/IDR vs Buyback Antam langsung di halaman utama",
                subtitleEn = "Live XAU/IDR spot vs Antam buyback right on home",
                rationaleId = "Dibuat otomatis karena Anda sering memantau Tab Emas & Portofolio.",
                rationaleEn = "Auto-created because you frequently track Gold & Portfolio assets.",
                priorityScore = (74.0 + min(24.0, goldScore * 2.2)),
                preferredTimeframe = preferredTf,
                createdAtGeneration = generation,
                isPinned = "feat_gold_antam_pulse" in pinnedFeatureIds
            )
        }

        // 5. Projection & Chart Fast-Track — synthesized for chart/projection analysts
        if (swingScore >= 3.0 || scalperScore >= 4.0 || topStocks.any { it.projectionViews > 0 }) {
            val lead = topStocks.firstOrNull()
            candidates += SynthesizedFeatureModule(
                featureId = "feat_projection_fast_track",
                type = SynthesizedFeatureType.PROJECTION_FAST_TRACK_CARD,
                titleId = "Jalur Cepat Chart $preferredTf" + (lead?.let { " • ${it.symbol}" } ?: ""),
                titleEn = "$preferredTf Chart Fast-Track" + (lead?.let { " • ${it.symbol}" } ?: ""),
                subtitleId = "Langsung buka proyeksi candlestick & indikator di timeframe favorit Anda",
                subtitleEn = "Jump straight into candlestick projections at your favorite timeframe",
                rationaleId = "Dibuat dari kebiasaan analisis chart ($preferredTf) dan durasi pantau grafik Anda.",
                rationaleEn = "Created from your chart timeframe ($preferredTf) and technical analysis dwell time.",
                priorityScore = (70.0 + min(25.0, (swingScore + scalperScore) * 1.1)),
                targetSymbols = listOfNotNull(lead?.tvSymbol),
                preferredTimeframe = preferredTf,
                createdAtGeneration = generation,
                isPinned = "feat_projection_fast_track" in pinnedFeatureIds
            )
        }

        // 6. Session Cadence Smart Briefing — always available as fallback/contextual helper
        candidates += SynthesizedFeatureModule(
            featureId = "feat_cadence_briefing",
            type = SynthesizedFeatureType.CADENCE_SMART_BRIEFING,
            titleId = "Mode Ritme $windowId",
            titleEn = "$windowEn Rhythm Mode",
            subtitleId = "Filter pasar & kepadatan tampilan disesuaikan otomatis dengan jam aktif Anda",
            subtitleEn = "Market filter & layout density adapted to your active usage hours",
            rationaleId = "Dibuat dari pola ${totalSessions.get().coerceAtLeast(1)} sesi penggunaan dan preferensi filter $preferredFilter.",
            rationaleEn = "Created from ${totalSessions.get().coerceAtLeast(1)} usage sessions and $preferredFilter market focus.",
            priorityScore = 66.0,
            recommendedFilter = preferredFilter,
            preferredTimeframe = preferredTf,
            createdAtGeneration = generation,
            isPinned = "feat_cadence_briefing" in pinnedFeatureIds
        )

        return candidates
            .filterNot { it.featureId in dismissedFeatureIds }
            .sortedWith(
                compareByDescending<SynthesizedFeatureModule> { it.isPinned }
                    .thenByDescending { it.priorityScore }
            )
            .take(4)
    }

    private fun buildQuickActionsFromBehavior(
        topStocks: List<StockBehaviorRecord>,
        topTaps: List<TapActionRecord>,
        preferredFilter: String
    ): List<SynthesizedQuickAction> {
        val actions = mutableListOf<SynthesizedQuickAction>()

        // Top 2 favorite stocks as 1-tap jump buttons
        topStocks.take(2).forEach { stock ->
            actions += SynthesizedQuickAction(
                actionId = "qa_stock_${stock.symbol}",
                labelId = stock.symbol,
                labelEn = stock.symbol,
                targetSymbol = stock.tvSymbol,
                tapEvidenceCount = stock.openCount
            )
        }

        // Add behavior-driven utility shortcuts
        val goldTaps = tapCountByCategory("PORTFOLIO_GOLD")
        val calcTaps = tapCountByCategory("RISK_CALCULATOR") + (tabVisits["CALCULATOR"] ?: 0)
        val filterTaps = tapCountByCategory("MARKET_FILTER")

        if (goldTaps > 0 || actions.size < 3) {
            actions += SynthesizedQuickAction(
                actionId = "qa_open_gold",
                labelId = "Tab Emas",
                labelEn = "Gold Tab",
                targetTab = "PORTFOLIO",
                targetPortfolioSubTab = 2,
                tapEvidenceCount = goldTaps
            )
        }
        if (calcTaps > 0 || actions.size < 4) {
            actions += SynthesizedQuickAction(
                actionId = "qa_open_calc",
                labelId = "Kalkulator",
                labelEn = "Calculator",
                targetTab = "CALCULATOR",
                tapEvidenceCount = calcTaps
            )
        }
        if (preferredFilter != "ALL" && (filterTaps > 0 || actions.size < 4)) {
            val (fId, fEn) = when (preferredFilter) {
                "IDX_STOCK" -> "Filter IDX" to "IDX Filter"
                "US_STOCK" -> "Filter US" to "US Filter"
                "CRYPTO" -> "Filter Kripto" to "Crypto Filter"
                "GOLD_COMMODITIES" -> "Filter Emas" to "Gold Filter"
                else -> "Semua Pasar" to "All Markets"
            }
            actions += SynthesizedQuickAction(
                actionId = "qa_filter_$preferredFilter",
                labelId = fId,
                labelEn = fEn,
                targetFilter = preferredFilter,
                tapEvidenceCount = filterTaps
            )
        }

        return actions.distinctBy { it.actionId }.take(4)
    }

    private fun inferPreferredMarketFilter(
        topStocks: List<StockBehaviorRecord>,
        topTaps: List<TapActionRecord>,
        persona: AdaptiveUserPersona
    ): String {
        val explicitFilterTap = topTaps.firstOrNull { it.actionId.startsWith("filter_") }
        if (explicitFilterTap != null) {
            val raw = explicitFilterTap.actionId.removePrefix("filter_")
            if (raw in setOf("ALL", "US_STOCK", "IDX_STOCK", "CRYPTO", "GOLD_COMMODITIES", "MACRO")) {
                return raw
            }
        }
        val dominantCat = topStocks
            .groupingBy { it.categoryName.uppercase(Locale.US) }
            .eachCount()
            .maxByOrNull { it.value }
            ?.key
        return when {
            dominantCat == "IDX_STOCK" -> "IDX_STOCK"
            dominantCat == "US_STOCK" -> "US_STOCK"
            dominantCat == "CRYPTO" -> "CRYPTO"
            dominantCat == "COMMODITY" || persona == AdaptiveUserPersona.GOLD_WEALTH_ACCUMULATOR -> "GOLD_COMMODITIES"
            else -> "ALL"
        }
    }

    private fun tapCountByCategory(category: String): Int =
        tapActions.values.filter { it.category == category }.sumOf { it.tapCount }

    private fun flushActiveStockDwell(nowMs: Long) {
        val sym = activeStockSymbol ?: return
        val entered = activeStockEnteredMs
        activeStockSymbol = null
        activeStockEnteredMs = 0L
        if (entered <= 0L) return
        val dwell = (nowMs - entered).coerceIn(500L, 1_800_000L)
        stockBehaviors.computeIfPresent(sym) { _, prev ->
            prev.copy(
                totalDwellMs = prev.totalDwellMs + dwell,
                lastInteractedMs = nowMs
            )
        }
    }

    private fun trimStockStoreIfNeeded() {
        if (stockBehaviors.size <= MAX_STOCK_RECORDS) return
        val victims = stockBehaviors.entries
            .sortedBy { it.value.affinityScore() }
            .take(stockBehaviors.size - MAX_STOCK_RECORDS)
        victims.forEach { stockBehaviors.remove(it.key) }
    }

    private fun trimTapStoreIfNeeded() {
        if (tapActions.size <= MAX_TAP_RECORDS) return
        val victims = tapActions.entries
            .sortedWith(compareBy<Map.Entry<String, TapActionRecord>> { it.value.tapCount }.thenBy { it.value.lastTappedMs })
            .take(tapActions.size - MAX_TAP_RECORDS)
        victims.forEach { tapActions.remove(it.key) }
    }

    // -------------------------------------------------------------------------
    // AlgorithmSelfHealingSupervisor Integration (S14:BehavioralFeatureSynthesizer)
    // -------------------------------------------------------------------------

    fun injectRecoverableBehavioralFaultForTest(): String {
        injectedFaultFlag = true
        return "BehavioralFeatureSynth[corruptedBlueprintPriority=NaN, duplicateHomeSlots]"
    }

    fun asSelfHealingMonitorSpec(): AlgorithmMonitorSpec = object : AlgorithmMonitorSpec {
        override val monitorId: String = MONITOR_ID
        override val displayName: String = "AutonomousFeatureSynthesizer (User-Adaptive UX)"
        override val flowchartStep: String = FLOWCHART_STEP

        override fun verifyAndSelfHeal(context: AlgorithmMonitorContext): AlgorithmCheckOutcome {
            val current = _blueprintFlow.value
            val hasFault = injectedFaultFlag || !current.isSafeAndValid()
            if (!hasFault) {
                return AlgorithmCheckOutcome(
                    monitorId = monitorId,
                    displayName = displayName,
                    flowchartStep = flowchartStep,
                    status = MonitorStatus.HEALTHY,
                    anomalyFound = false,
                    repaired = false,
                    metricNote = "Persona=${current.persona.name}(${current.personaConfidencePct}%), features=${current.synthesizedFeatures.size}, interactions=${current.totalInteractionsCollected}."
                )
            }
            injectedFaultFlag = false
            val rebuilt = rebuildAndPersistSync(
                context = lastPersistedContext,
                language = context.language,
                triggerReason = "SupervisorSelfHeal"
            )
            val fixed = rebuilt.isSafeAndValid()
            return AlgorithmCheckOutcome(
                monitorId = monitorId,
                displayName = displayName,
                flowchartStep = flowchartStep,
                status = if (fixed) MonitorStatus.REPAIRED else MonitorStatus.DEGRADED,
                anomalyFound = true,
                repaired = fixed,
                metricNote = "Detected corrupted adaptive UX blueprint or duplicate feature slot.",
                repairNote = "Re-synthesized bounded Gen#${rebuilt.rebuildGeneration} blueprint (${rebuilt.synthesizedFeatures.size} active features, persona=${rebuilt.persona.name})."
            )
        }
    }

    // -------------------------------------------------------------------------
    // Atomic JSON Persistence
    // -------------------------------------------------------------------------

    private fun persistAll(context: Context, blueprint: AdaptiveUxLayoutBlueprint) {
        runCatching {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit()
                .putString(KEY_TELEMETRY_JSON, encodeTelemetryJson())
                .putString(KEY_BLUEPRINT_JSON, encodeBlueprintJson(blueprint))
                .putBoolean(KEY_AUTO_ENABLED, autoAdaptationEnabled)
                .apply()
        }
    }

    private fun encodeTelemetryJson(): String {
        val root = JSONObject()
        root.put("totalSessions", totalSessions.get())
        root.put("totalForegroundMs", totalForegroundMs.get())
        root.put("quickSessions", quickSessions.get())
        root.put("deepSessions", deepSessions.get())
        root.put("morningSessions", morningSessions.get())
        root.put("middaySessions", middaySessions.get())
        root.put("nightSessions", nightSessions.get())
        root.put("totalInteractions", totalInteractionEvents.get())
        root.put("rebuildGeneration", rebuildGeneration.get())

        val stocksArr = JSONArray()
        stockBehaviors.values.forEach { s ->
            stocksArr.put(JSONObject().apply {
                put("tvSymbol", s.tvSymbol)
                put("symbol", s.symbol)
                put("displayName", s.displayName)
                put("categoryName", s.categoryName)
                put("openCount", s.openCount)
                put("totalDwellMs", s.totalDwellMs)
                put("preferredTimeframe", s.preferredTimeframe)
                put("projectionViews", s.projectionViews)
                put("alertActions", s.alertActions)
                put("portfolioAdds", s.portfolioAdds)
                put("lastInteractedMs", s.lastInteractedMs)
            })
        }
        root.put("stocks", stocksArr)

        val tapsArr = JSONArray()
        tapActions.values.forEach { t ->
            tapsArr.put(JSONObject().apply {
                put("actionId", t.actionId)
                put("labelId", t.labelId)
                put("labelEn", t.labelEn)
                put("category", t.category)
                put("tapCount", t.tapCount)
                put("lastTappedMs", t.lastTappedMs)
            })
        }
        root.put("taps", tapsArr)

        val tabsObj = JSONObject()
        tabVisits.forEach { (k, v) -> tabsObj.put(k, v) }
        root.put("tabVisits", tabsObj)

        val tfObj = JSONObject()
        timeframeCounts.forEach { (k, v) -> tfObj.put(k, v) }
        root.put("timeframes", tfObj)

        root.put("dismissed", JSONArray(dismissedFeatureIds.toList()))
        root.put("pinned", JSONArray(pinnedFeatureIds.toList()))
        return root.toString()
    }

    private fun hydrateTelemetryFromJson(raw: String) {
        runCatching {
            val root = JSONObject(raw)
            totalSessions.set(root.optInt("totalSessions", 0).coerceAtLeast(0))
            totalForegroundMs.set(root.optLong("totalForegroundMs", 0L).coerceAtLeast(0L))
            quickSessions.set(root.optInt("quickSessions", 0).coerceAtLeast(0))
            deepSessions.set(root.optInt("deepSessions", 0).coerceAtLeast(0))
            morningSessions.set(root.optInt("morningSessions", 0).coerceAtLeast(0))
            middaySessions.set(root.optInt("middaySessions", 0).coerceAtLeast(0))
            nightSessions.set(root.optInt("nightSessions", 0).coerceAtLeast(0))
            totalInteractionEvents.set(root.optInt("totalInteractions", 0).coerceAtLeast(0))
            rebuildGeneration.set(root.optInt("rebuildGeneration", 0).coerceAtLeast(0))

            stockBehaviors.clear()
            val stocksArr = root.optJSONArray("stocks")
            if (stocksArr != null) {
                for (i in 0 until min(stocksArr.length(), MAX_STOCK_RECORDS)) {
                    val o = stocksArr.optJSONObject(i) ?: continue
                    val tv = o.optString("tvSymbol")
                    if (tv.isBlank()) continue
                    stockBehaviors[tv] = StockBehaviorRecord(
                        tvSymbol = tv,
                        symbol = o.optString("symbol", tv),
                        displayName = o.optString("displayName", tv),
                        categoryName = o.optString("categoryName", "STOCK"),
                        openCount = o.optInt("openCount", 0).coerceAtLeast(0),
                        totalDwellMs = o.optLong("totalDwellMs", 0L).coerceAtLeast(0L),
                        preferredTimeframe = o.optString("preferredTimeframe", "1D"),
                        projectionViews = o.optInt("projectionViews", 0).coerceAtLeast(0),
                        alertActions = o.optInt("alertActions", 0).coerceAtLeast(0),
                        portfolioAdds = o.optInt("portfolioAdds", 0).coerceAtLeast(0),
                        lastInteractedMs = o.optLong("lastInteractedMs", 0L)
                    )
                }
            }

            tapActions.clear()
            val tapsArr = root.optJSONArray("taps")
            if (tapsArr != null) {
                for (i in 0 until min(tapsArr.length(), MAX_TAP_RECORDS)) {
                    val o = tapsArr.optJSONObject(i) ?: continue
                    val id = o.optString("actionId")
                    if (id.isBlank()) continue
                    tapActions[id] = TapActionRecord(
                        actionId = id,
                        labelId = o.optString("labelId", id),
                        labelEn = o.optString("labelEn", id),
                        category = o.optString("category", "GENERAL"),
                        tapCount = o.optInt("tapCount", 0).coerceAtLeast(0),
                        lastTappedMs = o.optLong("lastTappedMs", 0L)
                    )
                }
            }

            tabVisits.clear()
            root.optJSONObject("tabVisits")?.let { obj ->
                obj.keys().forEach { k -> tabVisits[k] = obj.optInt(k, 0).coerceAtLeast(0) }
            }

            timeframeCounts.clear()
            root.optJSONObject("timeframes")?.let { obj ->
                obj.keys().forEach { k -> timeframeCounts[k] = obj.optInt(k, 0).coerceAtLeast(0) }
            }

            dismissedFeatureIds.clear()
            root.optJSONArray("dismissed")?.let { arr ->
                for (i in 0 until arr.length()) {
                    arr.optString(i).takeIf { it.isNotBlank() }?.let { dismissedFeatureIds.add(it) }
                }
            }
            pinnedFeatureIds.clear()
            root.optJSONArray("pinned")?.let { arr ->
                for (i in 0 until arr.length()) {
                    arr.optString(i).takeIf { it.isNotBlank() }?.let { pinnedFeatureIds.add(it) }
                }
            }
        }
    }

    private fun encodeBlueprintJson(bp: AdaptiveUxLayoutBlueprint): String {
        val root = JSONObject()
        root.put("persona", bp.persona.name)
        root.put("personaConfidencePct", bp.personaConfidencePct)
        root.put("densityPreset", bp.densityPreset.name)
        root.put("preferredDefaultFilter", bp.preferredDefaultFilter)
        root.put("preferredChartTimeframe", bp.preferredChartTimeframe)
        root.put("recommendedLandingTab", bp.recommendedLandingTab)
        root.put("totalInteractionsCollected", bp.totalInteractionsCollected)
        root.put("totalSessionsObserved", bp.totalSessionsObserved)
        root.put("avgSessionDurationSec", bp.avgSessionDurationSec)
        root.put("dominantUsageWindowId", bp.dominantUsageWindowId)
        root.put("dominantUsageWindowEn", bp.dominantUsageWindowEn)
        root.put("rebuildGeneration", bp.rebuildGeneration)
        root.put("lastRebuiltEpochMs", bp.lastRebuiltEpochMs)
        root.put("statusSummaryId", bp.statusSummaryId)
        root.put("statusSummaryEn", bp.statusSummaryEn)
        root.put("sectionOrder", JSONArray(bp.homeSectionOrder.map { it.name }))
        return root.toString()
    }

    private fun decodeBlueprintJson(raw: String): AdaptiveUxLayoutBlueprint? {
        return runCatching {
            val root = JSONObject(raw)
            // Always re-synthesize features cleanly from hydrated telemetry so models stay 100% consistent
            val fresh = synthesizeBlueprintLocked(language = AppLanguage.ID, incrementGeneration = false)
            val savedGen = root.optInt("rebuildGeneration", fresh.rebuildGeneration).coerceAtLeast(fresh.rebuildGeneration)
            rebuildGeneration.set(savedGen)
            val parsedOrder = mutableListOf<HomeSectionSlot>()
            root.optJSONArray("sectionOrder")?.let { arr ->
                for (i in 0 until arr.length()) {
                    runCatching { HomeSectionSlot.valueOf(arr.optString(i)) }.getOrNull()?.let { parsedOrder += it }
                }
            }
            fresh.copy(
                homeSectionOrder = if (parsedOrder.size == HomeSectionSlot.entries.size && parsedOrder.distinct().size == parsedOrder.size) {
                    parsedOrder
                } else {
                    fresh.homeSectionOrder
                },
                rebuildGeneration = savedGen,
                lastRebuiltEpochMs = root.optLong("lastRebuiltEpochMs", fresh.lastRebuiltEpochMs)
            )
        }.getOrNull()
    }

    fun resetForTest() {
        stockBehaviors.clear()
        tapActions.clear()
        tabVisits.clear()
        timeframeCounts.clear()
        dismissedFeatureIds.clear()
        pinnedFeatureIds.clear()
        totalSessions.set(0)
        totalForegroundMs.set(0L)
        quickSessions.set(0)
        deepSessions.set(0)
        morningSessions.set(0)
        middaySessions.set(0)
        nightSessions.set(0)
        totalInteractionEvents.set(0)
        rebuildGeneration.set(0)
        currentSessionStartMs = 0L
        activeStockSymbol = null
        activeStockEnteredMs = 0L
        autoAdaptationEnabled = true
        injectedFaultFlag = false
        isLoaded.set(false)
        _blueprintFlow.value = AdaptiveUxLayoutBlueprint.Default
    }
}
