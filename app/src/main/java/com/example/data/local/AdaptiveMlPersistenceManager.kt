package com.example.data.local

import android.content.Context
import com.example.data.AiModelSlot
import com.example.data.MarketAssetSnapshot
import com.example.data.MarketHeadline
import com.example.domain.AdaptiveMlLearningEngine
import com.example.domain.AlgorithmSelfHealingSupervisor
import com.example.domain.AppExecutionLogBus
import com.example.domain.AutonomousLearningBrainEngine
import com.example.domain.AutonomousQuantSwarmEngine
import com.example.domain.MlCalibrationSnapshot
import com.example.domain.ProcessLogCategory
import com.example.domain.ProcessLogSeverity
import com.example.domain.UnifiedQuantFormulaEngine
import com.example.util.AppLanguage
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.Dispatchers
import com.example.worker.CacheOffloadScheduler
import com.example.worker.CacheOffloadWorker
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

/**
 * Coordinates persistent adaptive weight storage in Room, app-wide false-positive verification,
 * autonomous daily & internet self-learning, and zero-login Google Cloud Cache & Traffic Orchestration:
 * - Room DB & DataStore preferences sync automatically via Android Auto Backup (Google Drive background backup, zero in-app login).
 * - Excess local OHLCV candles and historical logs are automatically offloaded to Firebase Storage
 *   by the background [CacheOffloadWorker] via [CacheOffloadScheduler], emitting live transfer status
 *   to [CloudTrafficStatusBus] ONLY while actively exchanging/processing data.
 */
class AdaptiveMlPersistenceManager(private val context: Context) {

    private val db: TradePulseDatabase by lazy { TradePulseDatabase.getInstance(context) }
    private val mlDao: AdaptiveMlDao by lazy { db.adaptiveMlDao() }
    private val marketCacheDao: MarketCacheDao by lazy { db.marketCacheDao() }

    val trafficStatus: StateFlow<CloudTrafficStatus> = CloudTrafficStatusBus.status

    private val recentEpisodeTimestamps = ConcurrentHashMap<String, Long>()

    companion object {
        private const val MODEL_KEY = "global_quant_v1"
        private const val DAILY_INTERVAL_MS = 24L * 60L * 60L * 1000L
        private const val INTRADAY_VERIFY_MIN_MS = 10L * 60L * 1000L
        private const val EPISODE_DEDUP_MS = 8L * 60L * 1000L
        private const val SOFT_DB_MB_LIMIT = 4.0
        private const val MAX_EPISODES_BEFORE_COMPACT = 100
        private const val MAX_CANDLES_BEFORE_COMPACT = 3_500
    }

    private fun emitTraffic(
        phase: CloudTrafficPhase,
        progress: Float,
        titleId: String,
        titleEn: String,
        detailId: String,
        detailEn: String,
        cacheMb: Double,
        offloadedCount: Int = 0
    ) {
        CloudTrafficStatusBus.emit(
            phase = phase,
            progress = progress,
            titleId = titleId,
            titleEn = titleEn,
            detailId = detailId,
            detailEn = detailEn,
            cacheMb = cacheMb,
            offloadedCount = offloadedCount
        )
    }

    private suspend fun clearTrafficAfterDelay(delayMs: Long = 2_400L) {
        CloudTrafficStatusBus.clearAfterDelay(delayMs)
    }

    suspend fun hydrateEngineFromRoom(): MlCalibrationSnapshot = withContext(Dispatchers.IO) {
        runCatching {
            // 0. Hydrate persisted AI generations (Gen-19+) & verified Apex algorithm across upgrades
            com.example.domain.AutonomousAlgorithmSynthesizerEngine.initPersistence(context)
            // 1. Seed the Local LM & ML baseline from the bundled multi-epoch pre-trained checkpoint first
            com.example.domain.PretrainedLocalLmEngine.ensureLoaded(context)
            // 2. Overlay device-specific Room online learning & user feedback deltas on top
            val weights = mlDao.getWeights(MODEL_KEY)
            val tokenRows = mlDao.getRecentTokenWeights()
            val tokenTriples = tokenRows.map { Triple(it.token, it.label, it.weight) }
            if (weights != null) {
                AdaptiveMlLearningEngine.hydrateFromStorage(
                    featureWeightsCsv = weights.featureWeightsCsv,
                    expertWeightsCsv = weights.expertWeightsCsv,
                    tokenWeightList = tokenTriples,
                    storedTotalUpdates = weights.totalUpdates,
                    storedBrierSum = weights.cumulativeBrierSum,
                    storedEvaluatedEpisodes = weights.evaluatedEpisodes,
                    storedPositiveCount = weights.positiveFeedbackCount,
                    storedNegativeCount = weights.negativeFeedbackCount,
                    storedSyncMs = weights.lastInternetSyncEpochMs,
                    storedDailyMs = weights.lastDailyLearnEpochMs,
                    storedSummary = weights.distilledKnowledgeSummary
                )
            } else if (tokenTriples.isNotEmpty()) {
                AdaptiveMlLearningEngine.hydrateFromStorage(
                    featureWeightsCsv = null,
                    expertWeightsCsv = null,
                    tokenWeightList = tokenTriples,
                    storedTotalUpdates = 0,
                    storedBrierSum = 0.0,
                    storedEvaluatedEpisodes = 0,
                    storedPositiveCount = 0,
                    storedNegativeCount = 0,
                    storedSyncMs = 0L,
                    storedDailyMs = 0L,
                    storedSummary = ""
                )
            }
            val dbSizeMb = estimateLocalCacheSizeMb()
            AdaptiveMlLearningEngine.recordAutonomousSyncTimestamps(
                syncEpochMs = weights?.lastInternetSyncEpochMs ?: 0L,
                dbSizeMb = dbSizeMb
            )
            // One-time-only on-device post-install bootstrap & 5-module self-verification ("sekali perjalanan saja")
            FirstInstallBootstrapManager.runOncePerInstallationIfNeeded(context, AppLanguage.ID)
            // Verify baseline 4-pillar cognitive competency & autocorrect on startup
            com.example.domain.CognitiveSelfLearningAndAutocorrectEngine.runCognitiveSelfAudit(
                snapshots = emptyMap(),
                headlines = emptyList(),
                language = AppLanguage.ID
            )
            AlgorithmSelfHealingSupervisor.runFullSystemWatchdogAndSelfHeal(
                snapshots = emptyMap(),
                headlines = emptyList(),
                language = AppLanguage.ID
            )
            AppExecutionLogBus.log(
                category = ProcessLogCategory.SYSTEM,
                severity = ProcessLogSeverity.INFO,
                algorithmName = "RoomHydration",
                stageFlow = "PretrainedCheckpoint -> RoomOverlay -> SelfHeal",
                message = "Memuat bobot adaptif & status sistem dari Room (${tokenTriples.size} istilah)."
            )
        }
        AdaptiveMlLearningEngine.getCalibrationSnapshot()
    }

    suspend fun recordResearchEpisode(
        episodeId: String,
        targetSymbol: String,
        intentLabel: String,
        depthLabel: String,
        queryText: String,
        predictedBullishProb: Double,
        entryPrice: Double,
        featureVector: DoubleArray = DoubleArray(AdaptiveMlLearningEngine.FEATURE_DIM)
    ) = recordAppCalculationEpisode(
        episodeId = episodeId,
        sourceType = "RESEARCH_QA",
        targetSymbol = targetSymbol,
        intentLabel = intentLabel,
        depthLabel = depthLabel,
        summaryText = queryText,
        predictedBullishProb = predictedBullishProb,
        entryPrice = entryPrice,
        featureVector = featureVector,
        deduplicateWindow = false
    )

    /**
     * App-wide continuous learning recorder used across ALL modules:
     * DASHBOARD_SENTIMENT, ASSET_TECHNICAL, ASSET_SYNTHESIS, PORTFOLIO_REBALANCE, CALCULATOR_SETUP, RESEARCH_QA.
     * Each calculation stores its predicted directional probability & 8-D feature vector so live market quotes
     * later verify True Positives vs False Positives automatically.
     */
    suspend fun recordAppCalculationEpisode(
        sourceType: String,
        targetSymbol: String,
        intentLabel: String,
        depthLabel: String,
        summaryText: String,
        predictedBullishProb: Double,
        entryPrice: Double,
        featureVector: DoubleArray = DoubleArray(AdaptiveMlLearningEngine.FEATURE_DIM),
        episodeId: String = newEpisodeId(),
        deduplicateWindow: Boolean = true
    ) = withContext(Dispatchers.IO) {
        if (com.example.domain.RealMarketDataProvenanceGuard.isBlockedSymbolOrSource(targetSymbol, null) ||
            !entryPrice.isFinite() || entryPrice <= 0.0 ||
            !predictedBullishProb.isFinite() ||
            featureVector.any { !it.isFinite() }
        ) {
            return@withContext
        }
        val now = System.currentTimeMillis()
        if (deduplicateWindow) {
            val dedupKey = "${sourceType}_${targetSymbol.uppercase(Locale.US)}"
            val prev = recentEpisodeTimestamps[dedupKey] ?: 0L
            if (now - prev < EPISODE_DEDUP_MS) return@withContext
            recentEpisodeTimestamps[dedupKey] = now
        }
        runCatching {
            mlDao.upsertEpisode(
                MlLearningEpisodeEntity(
                    episodeId = episodeId,
                    sourceType = sourceType,
                    targetSymbol = targetSymbol.uppercase(Locale.US),
                    intentLabel = intentLabel,
                    depthLabel = depthLabel,
                    queryText = summaryText.take(280),
                    predictedBullishProb = predictedBullishProb.coerceIn(0.05, 0.95),
                    entryPrice = entryPrice.coerceAtLeast(0.0),
                    featureVectorCsv = featureVector.joinToString(",") { String.format(Locale.US, "%.4f", it) },
                    userFeedbackScore = 0,
                    critiqueReason = null,
                    outcomeEvaluated = false,
                    realizedReturnPct = null,
                    brierError = null,
                    createdAtMillis = now,
                    updatedAtMillis = now
                )
            )
            persistCurrentWeightsLocked()
        }
    }

    suspend fun applyUserFeedbackAndPersist(
        episodeId: String?,
        query: String,
        predictedIntent: String,
        chosenDepth: String,
        isHelpful: Boolean,
        critiqueCode: String?,
        customNote: String? = null
    ): MlCalibrationSnapshot = withContext(Dispatchers.IO) {
        val touchedTokens = AdaptiveMlLearningEngine.applyUserFeedbackUpdate(
            query = query,
            predictedIntent = predictedIntent,
            chosenDepth = chosenDepth,
            isHelpful = isHelpful,
            critiqueCode = critiqueCode,
            customNote = customNote
        )
        persistFeedbackOutcomeOnly(
            episodeId = episodeId,
            touchedTokens = touchedTokens,
            isHelpful = isHelpful,
            critiqueCode = critiqueCode,
            customNote = customNote
        )
        AdaptiveMlLearningEngine.getCalibrationSnapshot()
    }

    /**
     * Persists already-computed online feedback token/weight updates to Room asynchronously,
     * allowing the UI & re-development pipeline to respond immediately without awaiting disk I/O.
     */
    suspend fun persistFeedbackOutcomeOnly(
        episodeId: String?,
        touchedTokens: List<Triple<String, String, Double>>,
        isHelpful: Boolean,
        critiqueCode: String?,
        customNote: String? = null
    ) = withContext(Dispatchers.IO) {
        runCatching {
            val now = System.currentTimeMillis()
            if (touchedTokens.isNotEmpty()) {
                mlDao.upsertTokenWeights(
                    touchedTokens.map { (tok, label, w) ->
                        MlTextTokenWeightEntity(
                            token = tok,
                            label = label,
                            weight = w,
                            hits = 1,
                            updatedAtMillis = now
                        )
                    }
                )
            }
            val cleanNote = customNote?.trim()?.takeIf { it.isNotBlank() }?.take(180)
            val combinedReason = listOfNotNull(
                critiqueCode?.takeIf { it.isNotBlank() },
                cleanNote
            ).joinToString(" | ").ifBlank { null }
            if (!episodeId.isNullOrBlank()) {
                val existing = mlDao.getEpisode(episodeId)
                if (existing != null) {
                    mlDao.upsertEpisode(
                        existing.copy(
                            userFeedbackScore = if (isHelpful) 1 else -1,
                            critiqueReason = combinedReason ?: existing.critiqueReason,
                            updatedAtMillis = now
                        )
                    )
                }
            }
            persistCurrentWeightsLocked()
        }
    }

    /**
     * Autonomous Internet + Daily Self-Learning Loop:
     * Runs without user interaction whenever live snapshots & headlines arrive from the internet.
     * 1) Evaluates prior stored directional predictions against fresh live market quotes.
     * 2) Updates Logistic Regression SGD + Bandit weights via Brier loss gradients.
     * 3) Performs a 24h daily internet market regime training pass + checks Cloud Cache Overflow compaction.
     */
    suspend fun runAutonomousInternetLearning(
        snapshots: Map<String, MarketAssetSnapshot>,
        headlines: List<MarketHeadline>,
        usdToIdrRate: Double,
        language: AppLanguage,
        allowCloudDistillation: Boolean = true
    ): MlCalibrationSnapshot = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val verifiedSnapshots = com.example.domain.RealMarketDataProvenanceGuard.filterVerifiedRealSnapshots(
            snapshots = snapshots,
            callerTag = "Persistence.AutoLearn"
        )
        val verifiedHeadlines = com.example.domain.RealMarketDataProvenanceGuard.filterVerifiedRealHeadlines(
            headlines = headlines,
            callerTag = "Persistence.AutoLearn"
        )
        runCatching {
            val bySymbol = verifiedSnapshots.values
                .filter { it.lastPrice > 0.0 && it.changePercent.isFinite() }
                .associateBy { it.asset.symbol.uppercase(Locale.US) }

            // 1. Verify open prediction episodes across ALL app modules against live internet quotes
            //    Explicitly catches False Positives (bullish call that fell) and applies asymmetric correction!
            val openEpisodes = mlDao.getUnevaluatedSignalEpisodes()
            var verifiedCount = 0
            var correctedFalsePositives = 0
            val currentBullBar = AdaptiveMlLearningEngine.getCalibratedBullishThreshold()
            for (ep in openEpisodes) {
                val snap = bySymbol[ep.targetSymbol.uppercase(Locale.US)] ?: continue
                val ageMs = now - ep.createdAtMillis
                if (ageMs < INTRADAY_VERIFY_MIN_MS) continue
                val retPct = ((snap.lastPrice - ep.entryPrice) / ep.entryPrice.coerceAtLeast(1e-6)) * 100.0
                if (!retPct.isFinite()) continue
                // Skip ultra-flat noise bands (< 0.04%) so sideways jitter doesn't create noisy labels
                if (abs(retPct) < 0.04 && ageMs < 60L * 60L * 1000L) continue
                val outcome = if (retPct > 0.02) 1.0 else if (retPct < -0.02) 0.0 else if (snap.changePercent >= 0.0) 1.0 else 0.0
                val wasFalsePositive = ep.predictedBullishProb >= currentBullBar && outcome < 0.5
                if (wasFalsePositive) correctedFalsePositives++

                val featArr = ep.featureVectorCsv
                    .split(",")
                    .mapNotNull { it.trim().toDoubleOrNull() }
                    .toDoubleArray()
                val err = if (featArr.size == AdaptiveMlLearningEngine.FEATURE_DIM) {
                    AdaptiveMlLearningEngine.updateMarketLogisticSgd(featArr, outcome)
                } else 0.20

                val expertProbs = AutonomousQuantSwarmEngine.evaluateNodeBullishProbs(
                    symbol = ep.targetSymbol,
                    snapshot = snap,
                    headlines = verifiedHeadlines,
                    baseBullishPosteriorPct = (ep.predictedBullishProb * 100.0).toInt().coerceIn(10, 90)
                )
                AdaptiveMlLearningEngine.updateExpertBanditWeights(
                    expertProbs = expertProbs,
                    realizedOutcome = outcome
                )

                mlDao.upsertEpisode(
                    ep.copy(
                        outcomeEvaluated = true,
                        realizedReturnPct = retPct,
                        brierError = err,
                        updatedAtMillis = now
                    )
                )
                verifiedCount++
            }

            // 1b. Causal Historical Walk-Forward Self-Training (Adam + Platt) + Domain Vocabulary Learning
            //     + 4-Pillar Cognitive & Autocorrect Self-Verification Audit
            val wfSummary = AdaptiveMlLearningEngine.trainWalkForwardFromHistoricalCandles(
                snapshots = verifiedSnapshots,
                headlines = verifiedHeadlines,
                forceContinuousRefinement = true
            )
            val corpusTokens = AdaptiveMlLearningEngine.learnFromMarketCorpus(
                headlines = verifiedHeadlines,
                snapshots = verifiedSnapshots,
                queryText = null
            )
            com.example.domain.CognitiveSelfLearningAndAutocorrectEngine.runCognitiveSelfAudit(
                snapshots = verifiedSnapshots,
                headlines = verifiedHeadlines,
                language = language
            )
            if (corpusTokens.isNotEmpty()) {
                val tokenEntities = corpusTokens.map { (tok, lbl, w) ->
                    MlTextTokenWeightEntity(
                        token = tok,
                        label = lbl,
                        weight = w,
                        hits = 1,
                        updatedAtMillis = now
                    )
                }
                mlDao.upsertTokenWeights(tokenEntities)
            }
            if (wfSummary.trainedBars > 0 || corpusTokens.isNotEmpty()) {
                verifiedCount += wfSummary.trainedBars
                com.example.domain.ResearchNlpAndGroundingEngine.clearCache()
            }

            // 2. Daily & live internet sampling across benchmark assets
            val currentSnap = AdaptiveMlLearningEngine.getCalibrationSnapshot()
            val dailyDue = (now - currentSnap.lastDailyLearnEpochMs) >= DAILY_INTERVAL_MS ||
                currentSnap.lastDailyLearnEpochMs == 0L

            if (dailyDue && bySymbol.isNotEmpty()) {
                val targets = listOf("SPX", "XAUUSD", "BTC", "USDIDR", "IHSG", "NVDA", "BBCA")
                    .mapNotNull { bySymbol[it] }
                    .ifEmpty { bySymbol.values.take(5) }

                for (snap in targets) {
                    val metrics = UnifiedQuantFormulaEngine.computeSnapshotMetrics(snap)
                    val relHeadlines = headlines.filter {
                        it.relatedSymbol.equals(snap.asset.symbol, ignoreCase = true) ||
                            it.title.contains(snap.asset.symbol, true)
                    }
                    val headlineScore = if (relHeadlines.isNotEmpty()) {
                        relHeadlines.count { it.sentiment.name == "BULLISH" }
                            .minus(relHeadlines.count { it.sentiment.name == "BEARISH" })
                            .toDouble() / relHeadlines.size
                    } else null
                    val feat = AutonomousQuantSwarmEngine.extractRealMlFeatures(
                        symbol = snap.asset.symbol,
                        snapshot = snap,
                        headlines = headlines,
                        kalmanVelPctOverride = snap.changePercent * 0.45,
                        rsi14Override = metrics.rsi14,
                        newsSentimentOverride = headlineScore
                    )
                    val prob = AdaptiveMlLearningEngine.predictMarketBullishProb(feat)
                    // Record open prediction episode ONLY (strictly zero same-bar target leakage:
                    // actual SGD weight updates happen in Step 1 once genuine future price moves settle!)
                    mlDao.upsertEpisode(
                        MlLearningEpisodeEntity(
                            episodeId = "daily_${snap.asset.symbol}_${now / 3_600_000L}",
                            sourceType = "DAILY_INTERNET",
                            targetSymbol = snap.asset.symbol,
                            intentLabel = "MARKET_REGIME",
                            depthLabel = "BALANCED",
                            queryText = "Autonomous internet market calibration (${snap.asset.symbol} ${String.format(Locale.US, "%+.2f%%", snap.changePercent)})",
                            predictedBullishProb = prob,
                            entryPrice = snap.lastPrice,
                            featureVectorCsv = feat.joinToString(",") { String.format(Locale.US, "%.4f", it) },
                            userFeedbackScore = 0,
                            critiqueReason = null,
                            outcomeEvaluated = false,
                            realizedReturnPct = null,
                            brierError = null,
                            createdAtMillis = now,
                            updatedAtMillis = now
                        )
                    )
                }
            }

            // 3. Automatic Google Cloud Traffic Control, Offload Processing & Cache Overflow Compaction
            //    Emits live real-time UI status ONLY when actively transferring/processing with Google Cloud or compacting cache!
            val cacheSummary = orchestrateCloudTrafficAndCacheOverflow(
                headlines = headlines,
                usdToIdrRate = usdToIdrRate,
                language = language,
                allowCloudDistillation = allowCloudDistillation && (dailyDue || verifiedCount >= 3),
                verifiedCount = verifiedCount,
                correctedFalsePositives = correctedFalsePositives
            )

            val dbSizeMb = estimateLocalCacheSizeMb()
            AdaptiveMlLearningEngine.recordAutonomousSyncTimestamps(
                syncEpochMs = now,
                dailyEpochMs = if (dailyDue) now else null,
                summaryText = cacheSummary.first,
                dbSizeMb = dbSizeMb,
                compactedDelta = cacheSummary.second
            )
            persistCurrentWeightsLocked()
        }
        AdaptiveMlLearningEngine.getCalibrationSnapshot()
    }

    /**
     * Explicit on-demand deep mathematical learning & 4-pillar self-audit cycle invoked from Settings
     * ("Latih & Audit") so the user can observe real Adam + Platt convergence, BSS/MCC/ECE updates,
     * and verified Describe/Explain/Reason/Autocorrect scores persisting straight to Room.
     */
    suspend fun runInteractiveLearningAndMathAudit(
        snapshots: Map<String, MarketAssetSnapshot>,
        headlines: List<MarketHeadline>,
        language: AppLanguage
    ): MlCalibrationSnapshot = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val verifiedSnapshots = com.example.domain.RealMarketDataProvenanceGuard.filterVerifiedRealSnapshots(
            snapshots = snapshots,
            callerTag = "Persistence.InteractiveAudit"
        )
        val verifiedHeadlines = com.example.domain.RealMarketDataProvenanceGuard.filterVerifiedRealHeadlines(
            headlines = headlines,
            callerTag = "Persistence.InteractiveAudit"
        )
        runCatching {
            val corpusTokens = AdaptiveMlLearningEngine.learnFromMarketCorpus(
                headlines = verifiedHeadlines,
                snapshots = verifiedSnapshots,
                queryText = null
            )
            if (corpusTokens.isNotEmpty()) {
                mlDao.upsertTokenWeights(
                    corpusTokens.map { (tok, lbl, w) ->
                        MlTextTokenWeightEntity(
                            token = tok,
                            label = lbl,
                            weight = w,
                            hits = 1,
                            updatedAtMillis = now
                        )
                    }
                )
            }
            AdaptiveMlLearningEngine.runContinuousMathematicalLearningAndAudit(
                snapshots = verifiedSnapshots,
                headlines = verifiedHeadlines,
                language = language,
                forceContinuousRefinement = true
            )
            AdaptiveMlLearningEngine.recordAutonomousSyncTimestamps(
                syncEpochMs = now,
                dailyEpochMs = now,
                dbSizeMb = estimateLocalCacheSizeMb()
            )
            persistCurrentWeightsLocked()
        }
        AdaptiveMlLearningEngine.getCalibrationSnapshot()
    }

    /**
     * Full 6-stage observable autonomous training pipeline used by both continuous background
     * learning and the interactive Settings "Latih" action. Emits genuine step-by-step progress
     * across open-episode verification, corpus vocabulary learning, walk-forward Adam + Platt
     * calibration, 4-pillar cognitive & autocorrect audit, alpha formula evolution, and Room flush.
     */
    suspend fun runLiveAutonomousTrainingPipeline(
        snapshots: Map<String, MarketAssetSnapshot>,
        headlines: List<MarketHeadline>,
        usdToIdrRate: Double,
        language: AppLanguage,
        allowCloudDistillation: Boolean = false,
        ecoMode: Boolean = false,
        onProgress: (LiveLearningSessionState) -> Unit = {}
    ): Pair<MlCalibrationSnapshot, LiveLearningSessionState> = withContext(Dispatchers.IO) {
        val verifiedSnapshots = com.example.domain.RealMarketDataProvenanceGuard.filterVerifiedRealSnapshots(
            snapshots = snapshots,
            callerTag = "Persistence.LivePipeline"
        )
        val verifiedHeadlines = com.example.domain.RealMarketDataProvenanceGuard.filterVerifiedRealHeadlines(
            headlines = headlines,
            callerTag = "Persistence.LivePipeline"
        )
        val totalSteps = 6
        var evaluatedEpisodesCount = 0
        var trainedBarsCount = 0
        var learnedTermsCount = 0
        var pendingOpenCount = 0
        val bySymbol = verifiedSnapshots.values
            .filter { it.lastPrice > 0.0 && it.changePercent.isFinite() }
            .associateBy { it.asset.symbol.uppercase(Locale.US) }

        fun emitStep(
            step: Int,
            progress: Float,
            titleId: String,
            titleEn: String,
            detailId: String,
            detailEn: String,
            cognitivePct: Int = AdaptiveMlLearningEngine.getCalibrationSnapshot().cognitiveMasteryPct
        ) {
            onProgress(
                LiveLearningSessionState(
                    isTraining = true,
                    progress = progress.coerceIn(0.05f, 0.99f),
                    currentStepIndex = step,
                    totalSteps = totalSteps,
                    stageTitleId = titleId,
                    stageTitleEn = titleEn,
                    stageDetailId = detailId,
                    stageDetailEn = detailEn,
                    trainedBarsDelta = trainedBarsCount,
                    learnedTermsDelta = learnedTermsCount,
                    evaluatedEpisodesDelta = evaluatedEpisodesCount,
                    cognitiveScorePct = cognitivePct,
                    completedAtMillis = 0L
                )
            )
        }

        runCatching {
            val now = System.currentTimeMillis()
            // Step 1: Verify pending app-wide signal episodes against live quotes (SGD + Bandit)
            emitStep(
                step = 1,
                progress = 0.14f,
                titleId = "Verifikasi Prediksi & Bandit",
                titleEn = "Verifying Signals & Bandit",
                detailId = "Mengevaluasi episode aktif terhadap kuotasi pasar...",
                detailEn = "Checking open episodes against live market quotes..."
            )
            val openEpisodes = mlDao.getUnevaluatedSignalEpisodes()
            var correctedFalsePositives = 0
            val currentBullBar = AdaptiveMlLearningEngine.getCalibratedBullishThreshold()
            for (ep in openEpisodes) {
                val snap = bySymbol[ep.targetSymbol.uppercase(Locale.US)]
                if (snap == null) {
                    pendingOpenCount++
                    continue
                }
                val ageMs = now - ep.createdAtMillis
                if (ageMs < INTRADAY_VERIFY_MIN_MS) {
                    pendingOpenCount++
                    continue
                }
                val retPct = ((snap.lastPrice - ep.entryPrice) / ep.entryPrice.coerceAtLeast(1e-6)) * 100.0
                if (!retPct.isFinite()) continue
                if (abs(retPct) < 0.04 && ageMs < 60L * 60L * 1000L) {
                    pendingOpenCount++
                    continue
                }
                val outcome = if (retPct > 0.02) 1.0 else if (retPct < -0.02) 0.0 else if (snap.changePercent >= 0.0) 1.0 else 0.0
                if (ep.predictedBullishProb >= currentBullBar && outcome < 0.5) {
                    correctedFalsePositives++
                }
                val featArr = ep.featureVectorCsv
                    .split(",")
                    .mapNotNull { it.trim().toDoubleOrNull() }
                    .toDoubleArray()
                val err = if (featArr.size == AdaptiveMlLearningEngine.FEATURE_DIM) {
                    AdaptiveMlLearningEngine.updateMarketLogisticSgd(featArr, outcome)
                } else 0.20

                val expertProbs = AutonomousQuantSwarmEngine.evaluateNodeBullishProbs(
                    symbol = ep.targetSymbol,
                    snapshot = snap,
                    headlines = headlines,
                    baseBullishPosteriorPct = (ep.predictedBullishProb * 100.0).toInt().coerceIn(10, 90)
                )
                AdaptiveMlLearningEngine.updateExpertBanditWeights(expertProbs, outcome)
                mlDao.upsertEpisode(
                    ep.copy(
                        outcomeEvaluated = true,
                        realizedReturnPct = retPct,
                        brierError = err,
                        updatedAtMillis = now
                    )
                )
                evaluatedEpisodesCount++
            }

            // Step 2: Domain vocabulary & catalyst polarity learning
            emitStep(
                step = 2,
                progress = 0.30f,
                titleId = "Memperkaya Kosakata Pasar",
                titleEn = "Learning Market Vocabulary",
                detailId = "Menyerap pola berita (${headlines.size}) & penggerak (${snapshots.size})...",
                detailEn = "Distilling headline catalysts (${headlines.size}) & movers (${snapshots.size})..."
            )
            val corpusTokens = AdaptiveMlLearningEngine.learnFromMarketCorpus(
                headlines = verifiedHeadlines,
                snapshots = verifiedSnapshots,
                queryText = null
            )
            learnedTermsCount = corpusTokens.size
            if (corpusTokens.isNotEmpty()) {
                mlDao.upsertTokenWeights(
                    corpusTokens.map { (tok, lbl, w) ->
                        MlTextTokenWeightEntity(
                            token = tok,
                            label = lbl,
                            weight = w,
                            hits = 1,
                            updatedAtMillis = now
                        )
                    }
                )
                com.example.domain.ResearchNlpAndGroundingEngine.clearCache()
            }

            // Step 3: Walk-Forward Adam + Platt self-training on historical OHLCV candles with live epoch telemetry
            emitStep(
                step = 3,
                progress = 0.32f,
                titleId = "Kalibrasi Walk-Forward Adam",
                titleEn = "Walk-Forward Adam Calibration",
                detailId = "Menyiapkan fold kronologis untuk ${verifiedSnapshots.size} aset terverifikasi...",
                detailEn = "Preparing chronological folds across ${verifiedSnapshots.size} verified assets..."
            )
            val wfSummary = AdaptiveMlLearningEngine.trainWalkForwardFromHistoricalCandles(
                snapshots = verifiedSnapshots,
                headlines = verifiedHeadlines,
                forceContinuousRefinement = !ecoMode,
                onEpochProgress = { stepIdx, totalSubSteps, curLoss ->
                    val frac = (stepIdx.toFloat() / totalSubSteps.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
                    val lossStr = String.format(Locale.US, "%.4f", curLoss)
                    val detailId = when {
                        stepIdx == totalSubSteps -> "Evaluasi OOS prekuensial selesai • Loss $lossStr"
                        stepIdx == totalSubSteps - 1 -> "Kalibrasi suhu Platt selesai • Loss $lossStr"
                        else -> "Optimasi Adam epoch $stepIdx/${totalSubSteps - 2} • Loss $lossStr"
                    }
                    val detailEn = when {
                        stepIdx == totalSubSteps -> "Prequential OOS validation complete • Loss $lossStr"
                        stepIdx == totalSubSteps - 1 -> "Platt calibration finished • Loss $lossStr"
                        else -> "Adam epoch $stepIdx/${totalSubSteps - 2} • Loss $lossStr"
                    }
                    emitStep(
                        step = 3,
                        progress = (0.32f + 0.34f * frac).coerceIn(0.32f, 0.66f),
                        titleId = "Kalibrasi Walk-Forward Adam",
                        titleEn = "Walk-Forward Adam Calibration",
                        detailId = detailId,
                        detailEn = detailEn
                    )
                }
            )
            trainedBarsCount = wfSummary.trainedBars

            // Step 4: 4-Pillar Cognitive Self-Audit & Autocorrect verification
            emitStep(
                step = 4,
                progress = 0.72f,
                titleId = "Audit Kognitif & Autocorrect",
                titleEn = "Cognitive & Autocorrect Audit",
                detailId = "Menguji Deskripsi, Jelaskan, Penalaran, dan Autocorrect...",
                detailEn = "Verifying Describe, Explain, Reasoning, and Autocorrect..."
            )
            com.example.domain.CognitiveSelfLearningAndAutocorrectEngine.runCognitiveSelfAudit(
                snapshots = verifiedSnapshots,
                headlines = verifiedHeadlines,
                language = language
            )

            // Step 5: Champion-vs-Challenger OOS Algorithm Validation + Swarm & Regime Calibration
            emitStep(
                step = 5,
                progress = 0.82f,
                titleId = "Validasi Champion vs Kandidat",
                titleEn = "Champion vs Challenger Validation",
                detailId = "Menguji kandidat baru terhadap Champion aktif pada sampel OOS...",
                detailEn = "Benchmarking new candidates against incumbent Champion on OOS data..."
            )
            val prevChampId = com.example.domain.AutonomousAlgorithmSynthesizerEngine.activeAlgorithmFlow.value.algorithmId
            val benchmarkSnap = bySymbol["SPX"] ?: bySymbol["NVDA"] ?: bySymbol["BBCA"] ?: bySymbol.values.firstOrNull()
            if (benchmarkSnap != null) {
                val sym = benchmarkSnap.asset.symbol
                val swarm = AutonomousQuantSwarmEngine.evaluateSwarm(sym, verifiedSnapshots, verifiedHeadlines, language = language)
                AutonomousLearningBrainEngine.evolveCustomAlgorithmForAsset(sym, benchmarkSnap, swarm, null)
            }
            val currentSnap = AdaptiveMlLearningEngine.getCalibrationSnapshot()
            val dailyDue = (now - currentSnap.lastDailyLearnEpochMs) >= DAILY_INTERVAL_MS ||
                currentSnap.lastDailyLearnEpochMs == 0L
            val needFreshOpenEpisodes = pendingOpenCount < 3
            if ((dailyDue || needFreshOpenEpisodes) && bySymbol.isNotEmpty()) {
                val targetPool = listOf("SPX", "XAUUSD", "BTC", "USDIDR", "IHSG", "NVDA", "BBCA")
                    .mapNotNull { bySymbol[it] }
                    .ifEmpty { bySymbol.values.take(5) }
                val targets = if (ecoMode && !dailyDue) targetPool.take(3) else targetPool
                for (snap in targets) {
                    val metrics = UnifiedQuantFormulaEngine.computeSnapshotMetrics(snap)
                    val relHeadlines = verifiedHeadlines.filter {
                        it.relatedSymbol.equals(snap.asset.symbol, ignoreCase = true) ||
                            it.title.contains(snap.asset.symbol, true)
                    }
                    val headlineScore = if (relHeadlines.isNotEmpty()) {
                        relHeadlines.count { it.sentiment.name == "BULLISH" }
                            .minus(relHeadlines.count { it.sentiment.name == "BEARISH" })
                            .toDouble() / relHeadlines.size
                    } else null
                    val feat = AutonomousQuantSwarmEngine.extractRealMlFeatures(
                        symbol = snap.asset.symbol,
                        snapshot = snap,
                        headlines = verifiedHeadlines,
                        kalmanVelPctOverride = snap.changePercent * 0.45,
                        rsi14Override = metrics.rsi14,
                        newsSentimentOverride = headlineScore
                    )
                    val prob = AdaptiveMlLearningEngine.predictMarketBullishProb(feat)
                    // Persist open episode without same-bar target leakage; verified strictly on future bars
                    mlDao.upsertEpisode(
                        MlLearningEpisodeEntity(
                            episodeId = "daily_${snap.asset.symbol}_${now / 3_600_000L}",
                            sourceType = "DAILY_INTERNET",
                            targetSymbol = snap.asset.symbol,
                            intentLabel = "MARKET_REGIME",
                            depthLabel = "BALANCED",
                            queryText = "Autonomous calibration (${snap.asset.symbol} ${String.format(Locale.US, "%+.2f%%", snap.changePercent)})",
                            predictedBullishProb = prob,
                            entryPrice = snap.lastPrice,
                            featureVectorCsv = feat.joinToString(",") { String.format(Locale.US, "%.4f", it) },
                            userFeedbackScore = 0,
                            critiqueReason = null,
                            outcomeEvaluated = false,
                            realizedReturnPct = null,
                            brierError = null,
                            createdAtMillis = now,
                            updatedAtMillis = now
                        )
                    )
                }
            }
            val synthOutcome = com.example.domain.AutonomousAlgorithmSynthesizerEngine.synthesizeOptimalAlgorithmForCurrentRegime(
                snapshots = verifiedSnapshots,
                headlines = verifiedHeadlines,
                language = language,
                forceResynthesize = false,
                bypassCooldown = true
            )
            val wasPromoted = synthOutcome.algorithmId != prevChampId
            emitStep(
                step = 5,
                progress = 0.90f,
                titleId = if (wasPromoted) "Kandidat Lebih Baik Dipromosikan" else "Champion Bertahan di Uji OOS",
                titleEn = if (wasPromoted) "Superior Challenger Promoted" else "Incumbent Champion Retained",
                detailId = if (wasPromoted) {
                    "Promosi ke Gen-${synthOutcome.generation} (OOS Brier ${String.format(Locale.US, "%.4f", synthOutcome.walkForwardBrierScore)})"
                } else {
                    "Gen-${synthOutcome.generation} bertahan (OOS WinRate ${synthOutcome.walkForwardWinRatePct}%)"
                },
                detailEn = if (wasPromoted) {
                    "Promoted Gen-${synthOutcome.generation} (OOS Brier ${String.format(Locale.US, "%.4f", synthOutcome.walkForwardBrierScore)})"
                } else {
                    "Gen-${synthOutcome.generation} retained (OOS WinRate ${synthOutcome.walkForwardWinRatePct}%)"
                }
            )

            // Step 6: Persist updated calibration, run Meta Self-Healing Watchdog, & check cloud cache limits
            emitStep(
                step = 6,
                progress = 0.96f,
                titleId = "Menyimpan Bobot & Audit Watchdog",
                titleEn = "Saving Weights & Watchdog Audit",
                detailId = "Memverifikasi integritas algoritma & memperbarui Room...",
                detailEn = "Verifying algorithm invariants & persisting to Room..."
            )
            val cacheSummary = orchestrateCloudTrafficAndCacheOverflow(
                headlines = headlines,
                usdToIdrRate = usdToIdrRate,
                language = language,
                allowCloudDistillation = allowCloudDistillation && (dailyDue || evaluatedEpisodesCount >= 3),
                verifiedCount = evaluatedEpisodesCount + trainedBarsCount,
                correctedFalsePositives = correctedFalsePositives
            )
            val finishMs = System.currentTimeMillis()
            AdaptiveMlLearningEngine.recordAutonomousSyncTimestamps(
                syncEpochMs = finishMs,
                dailyEpochMs = if (dailyDue) finishMs else null,
                summaryText = cacheSummary.first,
                dbSizeMb = estimateLocalCacheSizeMb(),
                compactedDelta = cacheSummary.second
            )
            var needsTechCacheClear = false
            val healReport = AlgorithmSelfHealingSupervisor.runFullSystemWatchdogAndSelfHeal(
                snapshots = snapshots,
                headlines = headlines,
                language = language,
                lightweightBackgroundSweep = ecoMode,
                onInvalidateTechnicalCache = { _ ->
                    needsTechCacheClear = true
                }
            )
            if (needsTechCacheClear) {
                runCatching { db.technicalAnalysisCacheDao().deleteAll() }
            }
            persistCurrentWeightsLocked()
            AppExecutionLogBus.log(
                category = ProcessLogCategory.ML_LEARNING,
                severity = if (healReport.repairsApplied > 0) ProcessLogSeverity.HEALED else ProcessLogSeverity.INFO,
                algorithmName = "LiveLearningPipeline",
                stageFlow = "1:Verify -> 2:Corpus -> 3:WalkFwd -> 4:CogAudit -> 5:ChampGate -> 6:Room+Watchdog",
                message = "Selesai (+${trainedBarsCount} bar, +${learnedTermsCount} istilah, eval=${evaluatedEpisodesCount}, synth=Gen-${synthOutcome.generation}, health=${healReport.healthScorePct}%).",
                actionTaken = if (healReport.repairsApplied > 0) healReport.summaryId else null
            )
        }

        val finalCalibration = AdaptiveMlLearningEngine.getCalibrationSnapshot()
        val activeSynth = com.example.domain.AutonomousAlgorithmSynthesizerEngine.activeAlgorithmFlow.value
        val finalState = LiveLearningSessionState(
            isTraining = false,
            progress = 1f,
            currentStepIndex = totalSteps,
            totalSteps = totalSteps,
            stageTitleId = "Pembelajaran Selesai",
            stageTitleEn = "Training Complete",
            stageDetailId = "+$trainedBarsCount bar • +$learnedTermsCount istilah • Gen-${activeSynth.generation} OOS ${finalCalibration.walkForwardDirectionalAccuracyPct}%",
            stageDetailEn = "+$trainedBarsCount bars • +$learnedTermsCount terms • Gen-${activeSynth.generation} OOS ${finalCalibration.walkForwardDirectionalAccuracyPct}%",
            trainedBarsDelta = trainedBarsCount,
            learnedTermsDelta = learnedTermsCount,
            evaluatedEpisodesDelta = evaluatedEpisodesCount,
            cognitiveScorePct = finalCalibration.cognitiveMasteryPct,
            completedAtMillis = System.currentTimeMillis()
        )
        onProgress(finalState)
        finalCalibration to finalState
    }

    private suspend fun orchestrateCloudTrafficAndCacheOverflow(
        headlines: List<MarketHeadline>,
        usdToIdrRate: Double,
        language: AppLanguage,
        allowCloudDistillation: Boolean,
        verifiedCount: Int,
        correctedFalsePositives: Int
    ): Pair<String?, Int> {
        val dbMb = estimateLocalCacheSizeMb()
        val episodeCount = mlDao.countEpisodes()
        val candleCount = marketCacheDao.countCandles()

        val needsCompact = dbMb >= SOFT_DB_MB_LIMIT ||
            episodeCount > MAX_EPISODES_BEFORE_COMPACT ||
            candleCount > MAX_CANDLES_BEFORE_COMPACT

        val willUseCloud = allowCloudDistillation && headlines.isNotEmpty()
        val hasActiveWork = needsCompact || willUseCloud

        if (!hasActiveWork) {
            return null to 0
        }

        var distilledSummary: String? = null
        if (willUseCloud) {
            distilledSummary = distillDailyKnowledgeOnGoogleCloud(headlines, usdToIdrRate, language)
            if (!distilledSummary.isNullOrBlank()) {
                AppTelemetryStore.recordCloudOrAiExchange(approxBytes = 1_100L)
            }
        }

        var removedRows = 0
        if (needsCompact) {
            CacheOffloadScheduler.enqueueImmediateOffload(
                context = context,
                reason = CacheOffloadWorker.REASON_INTENSIVE_ANALYSIS,
                forceRun = false
            )
            removedRows += mlDao.pruneLowWeightTokens(keepTop = 400)
        }

        val finalSummary = distilledSummary ?: if (removedRows > 0) {
            if (language == AppLanguage.ID) {
                "Cache lokal dipadatkan ($removedRows entri lama diringkas ke memori adaptif)."
            } else {
                "Local cache compacted ($removedRows legacy entries condensed into adaptive memory)."
            }
        } else null

        return finalSummary to removedRows
    }

    /**
     * Uses Firebase AI Logic (Google Cloud via App Check, zero user login) to compress bulky daily
     * news feeds into a concise semantic memory capsule stored inside ML weights.
     */
    private suspend fun distillDailyKnowledgeOnGoogleCloud(
        headlines: List<MarketHeadline>,
        usdToIdrRate: Double,
        language: AppLanguage
    ): String? {
        val digest = headlines.take(5).joinToString("; ") { it.title.take(80) }
        if (digest.isBlank()) return null
        val prompt = if (language == AppLanguage.ID) {
            "Ringkas dalam 1 kalimat padat sentimen utama dari berita pasar ini (kurs USD/IDR ${usdToIdrRate.toInt()}): $digest"
        } else {
            "Summarize in 1 crisp sentence the dominant market theme (USD/IDR ${usdToIdrRate.toInt()}): $digest"
        }
        val cloudDistilled = withTimeoutOrNull(14_000L) {
            runCatching {
                com.example.data.awaitAppCheckWarmupIfNeeded()
                val model = Firebase.ai.generativeModel(
                    modelName = AiModelSlot.LITE.modelId,
                    generationConfig = generationConfig {
                        temperature = 0.2f
                        maxOutputTokens = 1024
                        thinkingConfig = com.google.firebase.ai.type.thinkingConfig {
                            thinkingLevel = com.google.firebase.ai.type.ThinkingLevel.MINIMAL
                        }
                    }
                )
                val sb = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) sb.append(delta)
                }
                sb.toString().trim().takeIf { it.isNotBlank() }?.take(220)
            }.getOrNull()
        }
        return cloudDistilled ?: run {
            val titles = headlines.map { com.example.util.TextSanitizer.clean(it.title) }
                .filter { it.isNotBlank() }
                .take(8)
            if (titles.isEmpty()) null else {
                com.example.domain.ResearchNlpAndGroundingEngine.rankSentencesTextRankAndTransformer(
                    query = "global market catalyst sentiment gold stock crypto",
                    sentences = titles,
                    topK = 2,
                    useLearnedBoosts = true
                ).joinToString(" • ") { it.sentence }.take(210).ifBlank { null }
            }
        }
    }

    private suspend fun persistCurrentWeightsLocked() {
        val snap = AdaptiveMlLearningEngine.getCalibrationSnapshot()
        mlDao.upsertWeights(
            MlModelWeightsEntity(
                modelKey = MODEL_KEY,
                featureWeightsCsv = AdaptiveMlLearningEngine.exportFeatureWeightsCsv(),
                expertWeightsCsv = AdaptiveMlLearningEngine.exportPersistedExpertAndConfusionCsv(),
                totalUpdates = snap.totalUpdates,
                cumulativeBrierSum = AdaptiveMlLearningEngine.getCumulativeBrierSumInternal(),
                evaluatedEpisodes = snap.evaluatedEpisodes,
                positiveFeedbackCount = snap.positiveFeedbackCount,
                negativeFeedbackCount = snap.negativeFeedbackCount,
                lastInternetSyncEpochMs = snap.lastInternetSyncEpochMs,
                lastDailyLearnEpochMs = snap.lastDailyLearnEpochMs,
                distilledKnowledgeSummary = snap.distilledKnowledgeSummary,
                updatedAtMillis = System.currentTimeMillis()
            )
        )
    }

    private fun estimateLocalCacheSizeMb(): Double {
        val dbFile = context.getDatabasePath("trade_pulse_offline.db")
        val walFile = context.getDatabasePath("trade_pulse_offline.db-wal")
        val bytes = (if (dbFile.exists()) dbFile.length() else 0L) +
            (if (walFile.exists()) walFile.length() else 0L)
        return (bytes.toDouble() / (1024.0 * 1024.0)).coerceAtLeast(0.0)
    }

    fun newEpisodeId(): String = "ep_${UUID.randomUUID().toString().take(12)}"
}
