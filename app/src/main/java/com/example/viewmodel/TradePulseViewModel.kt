package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AiAssetSynthesis
import com.example.data.AiDataValidation
import com.example.data.AiRebalanceAdvice
import com.example.data.AiValidationStatus
import com.example.data.AssetCategory
import com.example.data.ChartTimeframe
import com.example.data.GeminiAiService
import com.example.data.GroundedSource
import com.example.data.MarketAssetSnapshot
import com.example.data.MarketDataRepository
import com.example.data.MarketHeadline
import com.example.data.MarketSentimentReport
import com.example.data.NewsSentiment
import com.example.data.NewsSortOrder
import com.example.data.NewsTopic
import com.example.data.ResolvedAsset
import com.example.data.SymbolResolver
import com.example.data.extractResearchSearchPlan
import com.example.data.scoreHeadlineForQuery
import com.example.data.CloudAccountInfo
import com.example.data.CloudBackupRepository
import com.example.data.CloudBackupStatusSnapshot
import com.example.data.HoldingsHistoricalSummary
import com.example.data.TradingViewLiveQuote
import com.example.data.UserHoldingsRepository
import com.example.data.local.AdaptiveMlPersistenceManager
import com.example.data.local.AiResponseCacheStore
import com.example.data.local.AppPreferencesStore
import com.example.data.local.AppSystemTelemetrySnapshot
import com.example.data.local.AppTelemetryStore
import com.example.data.local.ChartPreferencesDataStore
import com.example.data.local.CloudTrafficStatus
import com.example.data.local.LiveLearningSessionState
import com.example.data.local.TechnicalAnalysisCacheRepository
import com.example.worker.AutonomousLmTrainingScheduler
import com.example.worker.CacheOffloadScheduler
import com.example.worker.CacheOffloadWorker
import com.example.worker.MarketPriceAlertScheduler
import com.example.worker.TradeSignalNotificationGate
import com.example.domain.AdaptiveMlLearningEngine
import com.example.domain.AiProcessingProgress
import com.example.domain.AiProcessingTaskKind
import com.example.domain.AiProcessingTemplates
import com.example.domain.AlgorithmSelfHealingSupervisor
import com.example.domain.AlgorithmicNlgWriter
import com.example.domain.AppExecutionLogBus
import com.example.domain.AppProcessLogEntry
import com.example.domain.AppUpdateCheckerEngine
import com.example.domain.AppUpdateState
import com.example.domain.AppWideTrafficAndLagSelfHealer
import com.example.domain.AutonomousLearningBrainEngine
import com.example.domain.AutonomousQuantSwarmEngine
import com.example.domain.Candle
import com.example.domain.CrashFaultDomain
import com.example.domain.DeviceTrafficAndLagProfile
import com.example.domain.FalseCodeSelfRepairAndEquilibriumEngine
import com.example.domain.GemmaBackgroundEngine
import com.example.domain.GemmaBackgroundRole
import com.example.domain.GemmaBackgroundState
import com.example.domain.LiveAppDeepRepairRequest
import com.example.domain.LiveAppDetailSnapshot
import com.example.domain.LiveAppRepairPlan
import com.example.domain.LiveAppStateSnapshot
import com.example.domain.LiveCrashAndStagedSelfHealEngine
import com.example.domain.LiveRecoveryAppBridge
import com.example.domain.MetaSelfHealReport
import com.example.domain.MlCalibrationSnapshot
import com.example.domain.PortfolioRebalancePlan
import com.example.domain.PortfolioRebalancingEngine
import com.example.domain.ProcessLogCategory
import com.example.domain.ProcessLogSeverity
import com.example.domain.RebalanceAction
import com.example.domain.ResearchNlpAndGroundingEngine
import com.example.domain.ResearchTopicEngine
import com.example.domain.StrategyMode
import com.example.domain.TechnicalAnalysisResult
import com.example.domain.TechnicalEngine
import com.example.domain.UnifiedQuantFormulaEngine
import com.example.domain.candlestick.OhlcvDataGuard
import com.example.domain.candlestick.QuantitativeAiContextBridge
import com.example.ui.components.PortfolioChartRange
import com.example.ui.theme.AppThemeMode
import com.example.util.AppLanguage
import com.example.util.DisplayCurrency
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

sealed interface AiSynthesisUiState {
    data object Idle : AiSynthesisUiState
    data class Loading(val progress: AiProcessingProgress? = null) : AiSynthesisUiState
    data class Success(val synthesis: AiAssetSynthesis) : AiSynthesisUiState
    data class AlgorithmicFallback(val reason: String) : AiSynthesisUiState
}

sealed interface ResearchUiState {
    data object Idle : ResearchUiState
    data class Loading(val progress: AiProcessingProgress? = null) : ResearchUiState
    data class Streaming(
        val text: String,
        val sources: List<GroundedSource>,
        val usedCloudAi: Boolean = false,
        val engineLabel: String = "",
        val fallbackReason: String? = null
    ) : ResearchUiState
    data class Success(
        val text: String,
        val sources: List<GroundedSource>,
        val usedCloudAi: Boolean = false,
        val engineLabel: String = "",
        val fallbackReason: String? = null,
        val episodeId: String = "",
        val questionAsked: String = "",
        val predictedIntent: String = "GENERAL_MARKET",
        val chosenDepth: String = "BALANCED",
        val awaitingFeedback: Boolean = false,
        val feedbackGivenHelpful: Boolean? = null,
        val revisionCount: Int = 0
    ) : ResearchUiState
    data class Error(val message: String) : ResearchUiState
}

sealed interface MarketSentimentUiState {
    data object Idle : MarketSentimentUiState
    data class Loading(val progress: AiProcessingProgress? = null) : MarketSentimentUiState
    data class Success(val report: MarketSentimentReport) : MarketSentimentUiState
    data class Error(val message: String) : MarketSentimentUiState
}

sealed interface RebalanceAiUiState {
    data object Idle : RebalanceAiUiState
    data class Loading(val progress: AiProcessingProgress? = null) : RebalanceAiUiState
    data class Success(
        val advice: AiRebalanceAdvice,
        val signature: String,
        val fromCache: Boolean,
        val updatedAt: String
    ) : RebalanceAiUiState
    data class AlgorithmicFallback(val reason: String) : RebalanceAiUiState
}

enum class MarketCategoryFilter(val labelId: String, val labelEn: String) {
    US_STOCK("Saham AS", "US Stocks"),
    CRYPTO("Kripto", "Crypto"),
    GOLD_COMMODITIES("Emas & Komoditas", "Gold & Commodities"),
    MACRO("Indeks Global", "Global Indices"),
    IDX_STOCK("Saham IDX", "IDX Stocks"),
    ALL("Semua", "All")
}

data class AssetDetailState(
    val asset: ResolvedAsset,
    val selectedTimeframe: ChartTimeframe = ChartTimeframe.M6,
    val isTradingViewExpanded: Boolean = false,
    val isLoadingChart: Boolean = true,
    val isCalculating: Boolean = false,
    val isRefreshingDetail: Boolean = false,
    val chartCandles: List<Candle> = emptyList(),
    val dailyCandles: List<Candle> = emptyList(),
    val analysis: TechnicalAnalysisResult? = null,
    val analysisFromCache: Boolean = false,
    val analysisUpdatedAt: String = "",
    val calculationProgress: AiProcessingProgress? = null,
    val aiSynthesis: AiSynthesisUiState = AiSynthesisUiState.Idle,
    val aiSynthesisFromCache: Boolean = false,
    val aiSynthesisUpdatedAt: String = "",
    val aiValidation: AiDataValidation? = null,
    val isRefreshingValidation: Boolean = false,
    val timesFmAiRiskState: com.example.ui.components.TimesFmAiRiskUiState =
        com.example.ui.components.TimesFmAiRiskUiState.Idle,
    val assetNews: List<MarketHeadline> = emptyList(),
    val isLoadingNews: Boolean = true,
    val errorMessage: String? = null
)

data class TradePulseUiState(
    val isLiveEnabled: Boolean = true,
    val countdownSeconds: Int = 15,
    val isRefreshing: Boolean = false,
    val strategyMode: StrategyMode = StrategyMode.TRADING,
    val language: AppLanguage = AppLanguage.ID,
    val currency: DisplayCurrency = DisplayCurrency.USD,
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val liquidGlassMode: com.example.ui.theme.LiquidGlassMode = com.example.ui.theme.LiquidGlassMode.REGULAR,
    val liquidGlassRefraction: Boolean = true,
    val reduceTransparency: Boolean = false,
    val usdToIdrRate: Double = 16_350.0,
    val isUsdIdrLive: Boolean = false,
    val selectedFilter: MarketCategoryFilter = MarketCategoryFilter.US_STOCK,
    val snapshots: Map<String, MarketAssetSnapshot> = emptyMap(),
    val headlines: List<MarketHeadline> = emptyList(),
    val selectedNewsTopic: NewsTopic = NewsTopic.ALL,
    val newsSortOrder: NewsSortOrder = NewsSortOrder.LATEST,
    val isLoadingTopicNews: Boolean = false,
    val sentimentState: MarketSentimentUiState = MarketSentimentUiState.Idle,
    val searchQuery: String = "",
    val isSearching: Boolean = false,
    val searchResults: List<ResolvedAsset> = emptyList(),
    val selectedAssetTvSymbol: String? = null,
    val activeDetail: AssetDetailState? = null,
    val lastAnalyzedResult: TechnicalAnalysisResult? = null,
    val researchQuery: String = "",
    val researchState: ResearchUiState = ResearchUiState.Idle,
    val rebalanceTargets: Map<String, Double> = emptyMap(),
    val rebalanceAiState: RebalanceAiUiState = RebalanceAiUiState.Idle,
    val preferredChartTimeframe: ChartTimeframe = ChartTimeframe.M6,
    val isCandlestickStyle: Boolean = true,
    val portfolioChartRange: PortfolioChartRange = PortfolioChartRange.M3,
    val mlCalibration: MlCalibrationSnapshot = AdaptiveMlLearningEngine.getCalibrationSnapshot(),
    val cloudTraffic: CloudTrafficStatus = CloudTrafficStatus()
)

class TradePulseViewModel(application: Application) : AndroidViewModel(application) {

    private val preferencesStore = AppPreferencesStore(application.applicationContext)
    private val chartDataStore = ChartPreferencesDataStore(application.applicationContext)
    private val aiCacheStore = AiResponseCacheStore(application.applicationContext)
    private val mlPersistenceManager = AdaptiveMlPersistenceManager(application.applicationContext)
    private val analysisCacheRepo = TechnicalAnalysisCacheRepository(application.applicationContext)
    private val cloudBackupRepository = CloudBackupRepository(application.applicationContext, preferencesStore)
    private val geminiAiService = GeminiAiService()
    private val marketRepository = MarketDataRepository(application.applicationContext, geminiAiService)
    private val userHoldingsRepository = UserHoldingsRepository(application.applicationContext)
    private val goldHoldingsRepository = com.example.data.GoldHoldingsRepository(application.applicationContext)
    @Volatile private var lastFocusedHeadline: MarketHeadline? = null
    @Volatile private var lastResearchHeadlines: List<MarketHeadline> = emptyList()
    @Volatile private var lastResearchSnapshots: Map<String, MarketAssetSnapshot> = emptyMap()
    @Volatile private var lastResearchMarketContext: String = ""

    private val _uiState = MutableStateFlow(
        preferencesStore.load().let { saved ->
            TradePulseUiState(
                isLiveEnabled = saved.isLiveEnabled,
                strategyMode = saved.strategyMode,
                language = saved.language,
                currency = saved.currency,
                themeMode = saved.themeMode,
                liquidGlassMode = saved.liquidGlassMode,
                liquidGlassRefraction = saved.liquidGlassRefraction,
                reduceTransparency = saved.reduceTransparency,
                usdToIdrRate = saved.lastUsdToIdrRate,
                selectedFilter = saved.selectedFilter,
                sentimentState = MarketSentimentUiState.Idle,
                rebalanceTargets = saved.rebalanceTargets,
                preferredChartTimeframe = saved.chartTimeframe,
                isCandlestickStyle = saved.isCandlestickStyle
            )
        }
    )
    val uiState: StateFlow<TradePulseUiState> = _uiState.asStateFlow()

    // Isolated lightweight StateFlows so 1-second timer & Settings diagnostics NEVER recompose main tabs
    private val _countdownSeconds = MutableStateFlow(15)
    val countdownSecondsFlow: StateFlow<Int> = _countdownSeconds.asStateFlow()

    private val _systemTelemetry = MutableStateFlow(AppSystemTelemetrySnapshot())
    val systemTelemetryFlow: StateFlow<AppSystemTelemetrySnapshot> = _systemTelemetry.asStateFlow()

    private val _liveLearningState = MutableStateFlow(LiveLearningSessionState())
    val liveLearningStateFlow: StateFlow<LiveLearningSessionState> = _liveLearningState.asStateFlow()

    val processLogsFlow: StateFlow<List<AppProcessLogEntry>> = AppExecutionLogBus.logsFlow
    val selfHealReportFlow: StateFlow<MetaSelfHealReport?> = AlgorithmSelfHealingSupervisor.latestReportFlow
    val deviceTrafficProfileFlow: StateFlow<DeviceTrafficAndLagProfile> = AppWideTrafficAndLagSelfHealer.profileFlow

    private val _cloudBackupStatus = MutableStateFlow(CloudBackupStatusSnapshot())
    val cloudBackupStatusFlow: StateFlow<CloudBackupStatusSnapshot> = _cloudBackupStatus.asStateFlow()

    private val cloudAuthStateListener = com.google.firebase.auth.FirebaseAuth.AuthStateListener { auth ->
        val firebaseUser = auth.currentUser
        val account = if (firebaseUser != null) {
            CloudAccountInfo(
                uid = firebaseUser.uid,
                email = firebaseUser.email.orEmpty(),
                displayName = firebaseUser.displayName?.takeIf { it.isNotBlank() }
                    ?: firebaseUser.email?.substringBefore('@')
                    ?: "Google User"
            )
        } else {
            runCatching { cloudBackupRepository.getSignedInAccount() }.getOrNull()
        }
        var shouldTriggerReconcile = false
        _cloudBackupStatus.update { prev ->
            val accountChanged = prev.account?.uid != account?.uid
            if (account != null && accountChanged) {
                shouldTriggerReconcile = true
            }
            if (!accountChanged) {
                prev.copy(
                    account = account,
                    isSigningIn = if (account != null) false else prev.isSigningIn
                )
            } else {
                prev.copy(
                    account = account,
                    isSigningIn = false,
                    errorMessage = if (account != null) null else prev.errorMessage,
                    statusMessage = if (account != null && prev.statusMessage.isNullOrBlank()) {
                        val isId = _uiState.value.language == AppLanguage.ID
                        if (isId) "Akun Google terhubung • Menyinkronkan Firestore..." else "Google account connected • Syncing Firestore..."
                    } else {
                        prev.statusMessage
                    }
                )
            }
        }
        if (shouldTriggerReconcile && cloudSyncJob?.isActive != true) {
            isInitialCloudReconcileComplete = false
            reconcileCloudSessionAsync(reason = "AuthStateListenerSync", delayMs = 150L)
        }
    }

    val gemmaBackgroundStateFlow: StateFlow<GemmaBackgroundState> = GemmaBackgroundEngine.stateFlow
    val appUpdateStateFlow: StateFlow<AppUpdateState> = AppUpdateCheckerEngine.stateFlow

    val cachedSnapshots: StateFlow<Map<String, MarketAssetSnapshot>> =
        marketRepository.observeCachedSnapshots()
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000L),
                initialValue = emptyMap()
            )

    val holdingsSummary: StateFlow<HoldingsHistoricalSummary> =
        userHoldingsRepository.observeHistoricalValuation(
            liveSnapshotsFlow = _uiState.map { it.snapshots }.distinctUntilChanged(),
            usdToIdrRateFlow = _uiState.map { it.usdToIdrRate }.distinctUntilChanged()
        ).stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = HoldingsHistoricalSummary()
        )

    val goldSummary: StateFlow<com.example.domain.GoldPortfolioSummary> =
        goldHoldingsRepository.observeGoldPortfolioSummary(
            liveSnapshotsFlow = kotlinx.coroutines.flow.combine(
                cachedSnapshots,
                _uiState.map { it.snapshots }.distinctUntilChanged()
            ) { cached, live -> cached + live },
            usdToIdrRateFlow = _uiState.map { it.usdToIdrRate }.distinctUntilChanged()
        ).stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = com.example.domain.GoldPortfolioEngine.emptySummary(_uiState.value.usdToIdrRate)
        )

    private var searchJob: Job? = null
    private var detailJob: Job? = null
    private var timeframeJob: Job? = null
    private var realtimeAssetStreamJob: Job? = null
    private var globalMarketsStreamJob: Job? = null
    private var globalMarketsFlushJob: Job? = null
    private var fastPollLoopJob: Job? = null
    private var countdownLoopJob: Job? = null
    private var assetNewsJob: Job? = null
    private var aiSynthesisJob: Job? = null
    private var timesFmAiJob: Job? = null
    private var backgroundEngineJob: Job? = null
    private var researchJob: Job? = null
    private var sentimentJob: Job? = null
    private var topicNewsJob: Job? = null
    private var rebalanceAiJob: Job? = null
    private var liveTechnicalRecomputeJob: Job? = null
    private var settingsDiagnosticsJob: Job? = null
    private var cloudSyncJob: Job? = null
    private var cloudReconcileJob: Job? = null
    private var autoCloudBackupJob: Job? = null
    @Volatile private var isInitialCloudReconcileComplete: Boolean = false
    private var deferredLearningJob: Job? = null
    private var continuousLearningLoopJob: Job? = null
    @Volatile private var lastLiveRecomputeMillis: Long = 0L
    @Volatile private var lastLiveRecomputePrice: Double = 0.0
    @Volatile private var lastLiveRecomputeSymbol: String? = null
    @Volatile private var isAppForegrounded: Boolean = true
    @Volatile private var lastBackgroundedMillis: Long = 0L
    @Volatile private var lastAutonomousLearnMillis: Long = 0L
    @Volatile private var lastCognitiveAuditSnapCount: Int = 0
    @Volatile private var lastWsLogMillis: Long = 0L
    @Volatile private var lastTechRecomputeLogMillis: Long = 0L
    @Volatile private var lastSmartSignalSweepMillis: Long = 0L
    @Volatile private var lastGemmaBgCycleMillis: Long = 0L
    private var gemmaBackgroundJob: Job? = null
    private val pendingGlobalQuotes = ConcurrentHashMap<String, Pair<ResolvedAsset, TradingViewLiveQuote>>()

    // Tracks freshest WebSocket tick timestamps per canonical tvSymbol so HTTP scanner fallback
    // never overwrites millisecond-fresh live WebSocket ticks.
    private val lastWsTickBySymbol = ConcurrentHashMap<String, Long>()

    // Persistent-until-manual-refresh in-memory mirrors backed by Jetpack Preferences DataStore & Room
    private val aiSynthesisCache = ConcurrentHashMap<String, Pair<Long, AiAssetSynthesis>>()
    private val aiValidationCache = ConcurrentHashMap<String, AiDataValidation>()
    private val analyzedStockCache = ConcurrentHashMap<String, Pair<Long, TechnicalAnalysisResult>>()

    // Per-symbol cached candles kept until manual refresh so revisiting an analyzed stock is instantaneous
    private val candleMemoryCache = ConcurrentHashMap<String, Pair<Long, List<Candle>>>()
    private val timeframeCandleCache = ConcurrentHashMap<String, Pair<Long, List<Candle>>>()
    private val assetRequestSeq = AtomicLong(0L)
    private val timeframeRequestSeq = AtomicLong(0L)
    private var lastSentimentFetchMillis: Long = 0L
    private var lastSentimentLang: AppLanguage? = null
    @Volatile private var userOverrodeTimeframeThisSession = false
    @Volatile private var userOverrodeStyleThisSession = false
    @Volatile private var userOverrodePortfolioRangeThisSession = false

    companion object {
        private const val CANDLE_CACHE_TTL_MS = 15_000L
    }

    private val defaultAssets: List<ResolvedAsset> =
        SymbolResolver.DEFAULT_MARKET_LIST_SYMBOLS.mapNotNull { sym ->
            SymbolResolver.POPULAR_ASSETS_INDEX.find { it.symbol == sym }
        }

    val tickerTapeAssets: List<ResolvedAsset> =
        SymbolResolver.TICKER_TAPE_SYMBOLS.mapNotNull { sym ->
            SymbolResolver.POPULAR_ASSETS_INDEX.find { it.symbol == sym }
        }

    init {
        AppWideTrafficAndLagSelfHealer.registerAppWideHealExecutor { directive ->
            applyAppWideSelfHealDirective(directive)
        }
        FalseCodeSelfRepairAndEquilibriumEngine.registerLiveAppBridge(
            stateProvider = {
                val cur = _uiState.value
                LiveAppStateSnapshot(
                    snapshots = cur.snapshots,
                    activeDetail = cur.activeDetail?.let { d ->
                        LiveAppDetailSnapshot(
                            tvSymbol = d.asset.tvSymbol,
                            chartCandles = d.chartCandles,
                            dailyCandles = d.dailyCandles,
                            isLoadingChart = d.isLoadingChart,
                            isCalculating = d.isCalculating,
                            isRefreshingDetail = d.isRefreshingDetail,
                            analysis = d.analysis
                        )
                    },
                    usdToIdrRate = cur.usdToIdrRate,
                    isRefreshing = cur.isRefreshing,
                    isLoadingTopicNews = cur.isLoadingTopicNews
                )
            },
            repairExecutor = { plan ->
                applyDirectLiveAppRepair(plan)
            }
        )
        LiveCrashAndStagedSelfHealEngine.registerAppBridge(
            object : LiveRecoveryAppBridge {
                override fun getSnapshotsForRecovery(): Map<String, MarketAssetSnapshot> = _uiState.value.snapshots
                override fun getHeadlinesForRecovery(): List<MarketHeadline> = _uiState.value.headlines
                override fun getActiveSymbol(): String? = _uiState.value.activeDetail?.asset?.tvSymbol
                override fun getActiveTimeframe(): String? = _uiState.value.activeDetail?.selectedTimeframe?.name
                override fun getLanguage(): AppLanguage = _uiState.value.language
                override fun executeLiveRepair(request: LiveAppDeepRepairRequest): Boolean =
                    executeLiveCrashDeepRepair(request)
                override fun verifyDomainHealthyAfterRepair(domain: CrashFaultDomain, targetSymbol: String?): Boolean =
                    verifyDomainHealthyForRecovery(domain, targetSymbol)
            }
        )
        observeChartPreferencesDataStore()
        AutonomousLearningBrainEngine.latestUsdIdrRate = _uiState.value.usdToIdrRate
        GemmaBackgroundEngine.attachPersistenceHook { snapshotJson ->
            preferencesStore.saveGemmaBgSnapshotJson(snapshotJson)
        }
        viewModelScope.launch(Dispatchers.IO) {
            val appCtx = application.applicationContext
            preferencesStore.load().let { saved ->
                GemmaBackgroundEngine.applyPersistedConfig(
                    enabled = saved.gemmaBgEnabled,
                    rolesMask = saved.gemmaBgRolesMask,
                    snapshotJson = saved.gemmaBgSnapshotJson
                )
            }
            AppTelemetryStore.init(appCtx)
            AppWideTrafficAndLagSelfHealer.initializeForDevice(appCtx)
            runCatching { cloudBackupRepository.addAuthStateListener(cloudAuthStateListener) }
            _cloudBackupStatus.value = CloudBackupStatusSnapshot(
                account = runCatching { cloudBackupRepository.getSignedInAccount() }.getOrNull(),
                lastBackupEpochMs = AppTelemetryStore.getLastRealCloudBackupEpochMs(appCtx)
            )
            LiveCrashAndStagedSelfHealEngine.processPendingPostCrashRecovery(
                context = appCtx,
                language = _uiState.value.language
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            // Defer non-critical background schedulers well past first frames so startup stays silky smooth
            delay(10_000L)
            val appCtx = application.applicationContext
            CacheOffloadScheduler.schedulePeriodicCacheManagement(appCtx)
            MarketPriceAlertScheduler.schedulePeriodicMonitoring(appCtx)
            AutonomousLmTrainingScheduler.scheduleContinuousBackgroundLearning(appCtx)
            AutonomousLmTrainingScheduler.scheduleChargingDeepLearning(appCtx)
            AutonomousLmTrainingScheduler.scheduleBiweeklySelfLearning(appCtx)
            AutonomousLmTrainingScheduler.enqueueCatchUpIfOverdue(appCtx)
            AutonomousLmTrainingScheduler.enqueueBackgroundCatchUpIfNeeded(appCtx)
        }
        hydrateOfflineCacheAndRefresh()
        startLiveCountdownLoop()
        startGlobalMarketsRealtimeStream()
        startRealtimeTradingViewFastLoop()
        startContinuousAutonomousLearningLoop()
        reconcileCloudSessionAsync(reason = "AppStartAutoSync", delayMs = 1_400L)
    }

    /**
     * Executes whole-app corrective directives dispatched by [AppWideTrafficAndLagSelfHealer]:
     * compacts oversized in-memory caches, clears stuck UI loading spinners, restarts streams
     * with anti-lag traffic shaping, and automatically retries any pending Cloud Backup.
     */
    private fun applyAppWideSelfHealDirective(
        directive: AppWideTrafficAndLagSelfHealer.AppWideHealDirective
    ) {
        if (directive.compactMemoryCaches) {
            if (candleMemoryCache.size > 16) candleMemoryCache.clear()
            if (timeframeCandleCache.size > 16) timeframeCandleCache.clear()
            if (analyzedStockCache.size > 24) analyzedStockCache.clear()
            pendingGlobalQuotes.clear()
        }
        if (directive.releaseStuckUiLoadingStates) {
            _uiState.update { state ->
                val cleanDetail = state.activeDetail?.let { d ->
                    if ((d.isLoadingChart && d.chartCandles.isNotEmpty()) ||
                        (d.isCalculating && d.analysis != null) ||
                        d.isRefreshingDetail
                    ) {
                        d.copy(
                            isLoadingChart = false,
                            isCalculating = false,
                            isRefreshingDetail = false
                        )
                    } else d
                }
                if (state.isRefreshing || state.isLoadingTopicNews || cleanDetail != state.activeDetail) {
                    state.copy(
                        isRefreshing = false,
                        isLoadingTopicNews = false,
                        activeDetail = cleanDetail
                    )
                } else state
            }
        }
        if (directive.retryPendingCloudBackup && cloudBackupRepository.getSignedInAccount() != null) {
            triggerAutoCloudBackupSilently(reason = "SelfHealAutoRecovery", delayMs = 350L)
        }
    }

    /**
     * Executes direct live-application repairs planned by [FalseCodeSelfRepairAndEquilibriumEngine]
     * against corrupted snapshots, detail candles, stuck loading flags, FX rate, and caches.
     */
    private fun applyDirectLiveAppRepair(plan: LiveAppRepairPlan): Boolean {
        plan.invalidateCacheSymbols.forEach { tvSym ->
            val prefix = tvSym.uppercase()
            candleMemoryCache.keys.filter { it.uppercase().startsWith(prefix) }.forEach { candleMemoryCache.remove(it) }
            timeframeCandleCache.keys.filter { it.uppercase().startsWith(prefix) }.forEach { timeframeCandleCache.remove(it) }
            analyzedStockCache.keys.filter { it.uppercase().startsWith(prefix) }.forEach { analyzedStockCache.remove(it) }
        }
        var updatedDetailAsset: ResolvedAsset? = null
        _uiState.update { state ->
            val nextSnapshots = plan.repairedSnapshots ?: state.snapshots
            val nextFx = plan.fixedUsdToIdrRate ?: state.usdToIdrRate
            val detail = state.activeDetail
            val nextDetail = if (detail != null && detail.asset.tvSymbol == plan.repairedDetailTvSymbol) {
                updatedDetailAsset = detail.asset
                detail.copy(
                    chartCandles = plan.repairedChartCandles ?: detail.chartCandles,
                    dailyCandles = plan.repairedDailyCandles ?: detail.dailyCandles,
                    isLoadingChart = if (plan.clearDetailLoadingFlags) false else detail.isLoadingChart,
                    isCalculating = if (plan.clearDetailLoadingFlags) false else detail.isCalculating,
                    isRefreshingDetail = if (plan.clearDetailLoadingFlags) false else detail.isRefreshingDetail
                )
            } else {
                detail
            }
            state.copy(
                snapshots = nextSnapshots,
                usdToIdrRate = nextFx,
                isRefreshing = if (plan.clearAppLoadingFlags) false else state.isRefreshing,
                isLoadingTopicNews = if (plan.clearAppLoadingFlags) false else state.isLoadingTopicNews,
                activeDetail = nextDetail
            )
        }
        if (plan.fixedUsdToIdrRate != null) {
            AutonomousLearningBrainEngine.latestUsdIdrRate = plan.fixedUsdToIdrRate
        }
        if (plan.triggerDetailTechnicalRecompute) {
            updatedDetailAsset?.let { asset ->
                scheduleLiveTechnicalRecompute(asset, force = true)
            }
        }
        return true
    }

    /**
     * Executes Tier 1 immediate or Tier 2 staged deep-repair requests issued by
     * [LiveCrashAndStagedSelfHealEngine] after catching a live runtime exception or recovering
     * from a prior force close.
     */
    private fun executeLiveCrashDeepRepair(request: LiveAppDeepRepairRequest): Boolean {
        val targetSym = request.targetSymbol ?: _uiState.value.activeDetail?.asset?.tvSymbol
        if (request.purgeSymbolCaches) {
            if (!targetSym.isNullOrBlank()) {
                val prefix = targetSym.uppercase()
                candleMemoryCache.keys.filter { it.uppercase().startsWith(prefix) }.forEach { candleMemoryCache.remove(it) }
                timeframeCandleCache.keys.filter { it.uppercase().startsWith(prefix) }.forEach { timeframeCandleCache.remove(it) }
                analyzedStockCache.keys.filter { it.uppercase().startsWith(prefix) }.forEach { analyzedStockCache.remove(it) }
            } else {
                candleMemoryCache.clear()
                timeframeCandleCache.clear()
                analyzedStockCache.clear()
            }
        }

        var detailAssetToRecompute: ResolvedAsset? = null
        _uiState.update { state ->
            val safeFx = if (state.usdToIdrRate.isFinite() && state.usdToIdrRate in 1_000.0..100_000.0) {
                state.usdToIdrRate
            } else {
                16_350.0
            }
            val nextStyle = if (request.forceSafeLineFallback) false else state.isCandlestickStyle
            val detail = state.activeDetail
            val nextDetail = detail?.let { d ->
                detailAssetToRecompute = d.asset
                val cleanDaily = OhlcvDataGuard.canonicalizeWindow(d.dailyCandles, maxBars = 420)
                val cleanChart = OhlcvDataGuard.canonicalizeWindow(d.chartCandles, maxBars = 420)
                    .ifEmpty { cleanDaily.takeLast(90) }
                d.copy(
                    selectedTimeframe = if (request.resetChartViewportAndTimeframe) ChartTimeframe.M1 else d.selectedTimeframe,
                    chartCandles = cleanChart,
                    dailyCandles = cleanDaily,
                    isLoadingChart = false,
                    isCalculating = false,
                    isRefreshingDetail = false,
                    errorMessage = null
                )
            }
            state.copy(
                usdToIdrRate = safeFx,
                isCandlestickStyle = nextStyle,
                isRefreshing = false,
                isLoadingTopicNews = false,
                activeDetail = nextDetail
            )
        }

        if (request.deepRecomputeTechnicals) {
            detailAssetToRecompute?.let { asset ->
                scheduleLiveTechnicalRecompute(asset, force = true)
            }
        }
        return true
    }

    private fun verifyDomainHealthyForRecovery(domain: CrashFaultDomain, targetSymbol: String?): Boolean {
        val state = _uiState.value
        val fxOk = state.usdToIdrRate.isFinite() && state.usdToIdrRate in 1_000.0..100_000.0
        val mlOk = AdaptiveMlLearningEngine.inspectParameterHealth().isHealthy
        val detailOk = state.activeDetail?.let { d ->
            if (targetSymbol != null && !d.asset.tvSymbol.equals(targetSymbol, ignoreCase = true)) {
                true
            } else {
                d.chartCandles.all { c ->
                    c.open.isFinite() && c.high.isFinite() && c.low.isFinite() && c.close.isFinite() &&
                        c.close > 0.0 && c.high >= c.low
                }
            }
        } ?: true
        return when (domain) {
            CrashFaultDomain.CANDLESTICK_CHART, CrashFaultDomain.OHLCV_CACHE -> detailOk && fxOk
            CrashFaultDomain.ML_CALIBRATION -> mlOk && fxOk
            else -> detailOk && fxOk && mlOk
        }
    }

    /**
     * Pauses all background WebSocket streams, fast polling, and timers when the app moves to
     * background, and cleanly resumes them on foreground return so reopening after long idle
     * feels instantaneous with zero queued socket burst jank.
     */
    fun setAppForegrounded(foreground: Boolean) {
        if (isAppForegrounded == foreground) return
        isAppForegrounded = foreground
        if (!foreground) {
            lastBackgroundedMillis = System.currentTimeMillis()
            globalMarketsStreamJob?.cancel()
            globalMarketsFlushJob?.cancel()
            pendingGlobalQuotes.clear()
            realtimeAssetStreamJob?.cancel()
            fastPollLoopJob?.cancel()
            countdownLoopJob?.cancel()
            continuousLearningLoopJob?.cancel()
            triggerAutoCloudBackupSilently(reason = "AppBackground", delayMs = 200L)
            val appCtx = getApplication<Application>().applicationContext
            AutonomousLmTrainingScheduler.scheduleContinuousBackgroundLearning(appCtx)
            AutonomousLmTrainingScheduler.scheduleChargingDeepLearning(appCtx)
            AppExecutionLogBus.log(
                category = ProcessLogCategory.SYSTEM,
                severity = ProcessLogSeverity.INFO,
                algorithmName = "LifecycleScheduler",
                stageFlow = "Background -> WorkManager15m+Charging",
                message = "Aplikasi ke latar belakang; jadwal pelatihan 15-menit & deep charging aktif."
            )
        } else {
            val idleDurationMs = if (lastBackgroundedMillis > 0L) {
                System.currentTimeMillis() - lastBackgroundedMillis
            } else 0L
            _countdownSeconds.value = 15
            startLiveCountdownLoop()
            startRealtimeTradingViewFastLoop()
            startContinuousAutonomousLearningLoop()
            if (_uiState.value.isLiveEnabled) {
                startGlobalMarketsRealtimeStream()
            }
            _uiState.value.activeDetail?.asset?.let { activeAsset ->
                startActiveAssetRealtimeStream(activeAsset)
            }
            if (idleDurationMs >= 60_000L && _uiState.value.isLiveEnabled) {
                refreshAllMarkets(silent = true)
            }
            if (idleDurationMs >= 300_000L) {
                viewModelScope.launch(Dispatchers.IO) {
                    AutonomousLmTrainingScheduler.enqueueBackgroundCatchUpIfNeeded(
                        getApplication<Application>().applicationContext
                    )
                }
            }
        }
    }

    private fun startContinuousAutonomousLearningLoop() {
        continuousLearningLoopJob?.cancel()
        continuousLearningLoopJob = viewModelScope.launch(Dispatchers.IO) {
            delay(15_000L)
            while (isAppForegrounded) {
                try {
                    val now = System.currentTimeMillis()
                    val hasActiveProblemOrLag = AppWideTrafficAndLagSelfHealer.hasDetectedProblemOrLag() ||
                        FalseCodeSelfRepairAndEquilibriumEngine.hasLiveFalseCodeAnomaly()

                    val stateSnap = _uiState.value
                    val shouldRunWatchdog = stateSnap.snapshots.isNotEmpty() || cachedSnapshots.value.isNotEmpty()
                    if (shouldRunWatchdog) {
                        val activeSnaps = stateSnap.snapshots.ifEmpty { cachedSnapshots.value }
                        AlgorithmSelfHealingSupervisor.runFullSystemWatchdogAndSelfHeal(
                            snapshots = activeSnaps,
                            headlines = stateSnap.headlines,
                            language = stateSnap.language,
                            lightweightBackgroundSweep = !hasActiveProblemOrLag
                        )
                    }

                    val cooldownOk = (now - lastAutonomousLearnMillis) >= 180_000L
                    if (!hasActiveProblemOrLag &&
                        cooldownOk &&
                        deferredLearningJob?.isActive != true &&
                        !_liveLearningState.value.isTraining
                    ) {
                        executeAutonomousLearningCycle(
                            allowCloudDistillation = false,
                            enrichMissingCandles = false
                        )
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    android.util.Log.w("TradePulseViewModel", "Self-healing sweep recovered safely", t)
                }
                delay(25_000L)
            }
        }
    }

    private fun mergeSnapshotsWithRichCandles(
        base: Map<String, MarketAssetSnapshot>,
        overlay: Map<String, MarketAssetSnapshot>
    ): Map<String, MarketAssetSnapshot> {
        val merged = base.toMutableMap()
        for ((key, incoming) in overlay) {
            val existing = merged[key]
            merged[key] = if (existing != null &&
                existing.dailyCandles.size > incoming.dailyCandles.size
            ) {
                val last = existing.dailyCandles.lastOrNull()
                val patchedCandles = if (incoming.lastPrice > 0.0 && last != null) {
                    existing.dailyCandles.dropLast(1) + last.copy(
                        close = incoming.lastPrice,
                        high = maxOf(last.high, incoming.lastPrice),
                        low = minOf(last.low, incoming.lastPrice)
                    )
                } else {
                    existing.dailyCandles
                }
                incoming.copy(dailyCandles = patchedCandles)
            } else {
                incoming
            }
        }
        return merged
    }

    /**
     * Refreshes real cache size, real network/cloud data exchanges, real ML learning stats,
     * and real Firebase Cloud Backup status — invoked ONLY when user opens Settings.
     */
    fun refreshSettingsDiagnostics() {
        settingsDiagnosticsJob?.cancel()
        settingsDiagnosticsJob = viewModelScope.launch(Dispatchers.IO) {
            val ctx = getApplication<Application>().applicationContext
            val stateSnap = _uiState.value
            val diskSnaps = runCatching { marketRepository.loadCachedSnapshots() }.getOrDefault(emptyMap())
            val mergedSnaps = mergeSnapshotsWithRichCandles(
                diskSnaps,
                mergeSnapshotsWithRichCandles(cachedSnapshots.value, stateSnap.snapshots)
            )
            // Ensure real mathematical calibration & 4-pillar cognitive audit have executed on current data
            val currentMl = com.example.domain.AdaptiveMlLearningEngine.getCalibrationSnapshot()
            val hasRichSnapsNow = mergedSnaps.values.any { it.dailyCandles.size >= 15 }
            val needsRichAudit = hasRichSnapsNow && lastCognitiveAuditSnapCount == 0
            if (currentMl.cognitiveMasteryPct == 0 ||
                needsRichAudit ||
                (currentMl.trainingEpochsCompleted == 0 && mergedSnaps.isNotEmpty())
            ) {
                val audited = mlPersistenceManager.runInteractiveLearningAndMathAudit(
                    snapshots = mergedSnaps,
                    headlines = stateSnap.headlines,
                    language = stateSnap.language
                )
                lastCognitiveAuditSnapCount = mergedSnaps.size
                _uiState.update { it.copy(mlCalibration = audited) }
            }
            // Populate initial Self-Healing report if not yet audited this session
            if (AlgorithmSelfHealingSupervisor.latestReportFlow.value == null && mergedSnaps.isNotEmpty()) {
                AlgorithmSelfHealingSupervisor.runFullSystemWatchdogAndSelfHeal(
                    snapshots = mergedSnaps,
                    headlines = stateSnap.headlines,
                    language = stateSnap.language
                )
            }
            val telemetry = AppTelemetryStore.collectSnapshot(ctx, aiCacheStore)
            _systemTelemetry.value = telemetry

            val currentAccount = cloudBackupRepository.getSignedInAccount()
            _cloudBackupStatus.update { prev ->
                prev.copy(account = currentAccount, errorMessage = null)
            }
            val remoteStatus = cloudBackupRepository.fetchRemoteBackupStatus()
            _cloudBackupStatus.update { prev ->
                remoteStatus.copy(
                    isSyncing = prev.isSyncing,
                    statusMessage = prev.statusMessage
                )
            }
            if (currentAccount != null && !_cloudBackupStatus.value.isSyncing) {
                if (isInitialCloudReconcileComplete && cloudBackupRepository.isInitialReconcileCompleted(currentAccount.uid)) {
                    triggerAutoCloudBackupSilently(reason = "OpenSettingsSync", delayMs = 400L)
                } else {
                    reconcileCloudSessionAsync(reason = "OpenSettingsReconcile", delayMs = 0L)
                }
            }
        }
    }

    /**
     * Triggers an immediate full 6-stage autonomous self-learning & mathematical audit cycle
     * with real-time live progress streamed to [liveLearningStateFlow].
     */
    fun runInteractiveLearningNow() {
        if (deferredLearningJob?.isActive == true || _liveLearningState.value.isTraining) return
        deferredLearningJob = viewModelScope.launch(Dispatchers.IO) {
            executeAutonomousLearningCycle(
                allowCloudDistillation = false,
                enrichMissingCandles = true
            )
        }
    }

    fun runSelfHealingAuditNow() {
        viewModelScope.launch(Dispatchers.IO) {
            val ctx = getApplication<Application>().applicationContext
            val stateSnap = _uiState.value
            val diskSnaps = runCatching { marketRepository.loadCachedSnapshots() }.getOrDefault(emptyMap())
            val mergedSnaps = mergeSnapshotsWithRichCandles(
                diskSnaps,
                mergeSnapshotsWithRichCandles(cachedSnapshots.value, stateSnap.snapshots)
            )
            AlgorithmSelfHealingSupervisor.runFullSystemWatchdogAndSelfHeal(
                snapshots = mergedSnaps,
                headlines = stateSnap.headlines,
                language = stateSnap.language,
                onInvalidateTechnicalCache = {
                    analyzedStockCache.clear()
                    viewModelScope.launch(Dispatchers.IO) {
                        analysisCacheRepo.clearAll()
                    }
                }
            )
            _uiState.update { it.copy(mlCalibration = AdaptiveMlLearningEngine.getCalibrationSnapshot()) }
            _systemTelemetry.value = AppTelemetryStore.collectSnapshot(ctx, aiCacheStore)
        }
    }

    fun runSelfHealingFaultTestNow() {
        viewModelScope.launch(Dispatchers.IO) {
            val ctx = getApplication<Application>().applicationContext
            val stateSnap = _uiState.value
            val diskSnaps = runCatching { marketRepository.loadCachedSnapshots() }.getOrDefault(emptyMap())
            val mergedSnaps = mergeSnapshotsWithRichCandles(
                diskSnaps,
                mergeSnapshotsWithRichCandles(cachedSnapshots.value, stateSnap.snapshots)
            )
            AlgorithmSelfHealingSupervisor.runControlledFaultInjectionSelfTest(
                snapshots = mergedSnaps,
                headlines = stateSnap.headlines,
                language = stateSnap.language,
                onInvalidateTechnicalCache = {
                    analyzedStockCache.clear()
                    viewModelScope.launch(Dispatchers.IO) {
                        analysisCacheRepo.clearAll()
                    }
                }
            )
            _uiState.update { it.copy(mlCalibration = AdaptiveMlLearningEngine.getCalibrationSnapshot()) }
            _systemTelemetry.value = AppTelemetryStore.collectSnapshot(ctx, aiCacheStore)
        }
    }

    fun clearExecutionLogs() {
        AppExecutionLogBus.clear()
    }

    private suspend fun executeAutonomousLearningCycle(
        allowCloudDistillation: Boolean,
        enrichMissingCandles: Boolean
    ) {
        val ctx = getApplication<Application>().applicationContext
        val stateSnap = _uiState.value
        _liveLearningState.value = LiveLearningSessionState(
            isTraining = true,
            progress = 0.06f,
            currentStepIndex = 0,
            totalSteps = 6,
            stageTitleId = "Menyiapkan Data Historis",
            stageTitleEn = "Preparing Market Candles",
            stageDetailId = "Memuat candle harian & berita pasar untuk pelatihan...",
            stageDetailEn = "Loading historical candles & market headlines...",
            cognitiveScorePct = stateSnap.mlCalibration.cognitiveMasteryPct
        )
        lastAutonomousLearnMillis = System.currentTimeMillis()
        val diskSnaps = runCatching { marketRepository.loadCachedSnapshots() }.getOrDefault(emptyMap())
        var mergedSnaps = mergeSnapshotsWithRichCandles(
            diskSnaps,
            mergeSnapshotsWithRichCandles(cachedSnapshots.value, stateSnap.snapshots)
        )
        if (enrichMissingCandles && mergedSnaps.values.count { it.dailyCandles.size >= 15 } < 4) {
            val popularBySym = SymbolResolver.POPULAR_ASSETS_INDEX.associateBy { it.symbol.uppercase(Locale.US) }
            val enriched = mergedSnaps.toMutableMap()
            val newlyFetched = mutableListOf<MarketAssetSnapshot>()
            for (sym in listOf("SPX", "NVDA", "BBCA", "XAUUSD", "BTC")) {
                val existing = enriched.values.firstOrNull { it.asset.symbol.equals(sym, true) }
                if (existing != null && existing.dailyCandles.size >= 15) continue
                val asset = existing?.asset ?: popularBySym[sym] ?: continue
                val freshSnap = runCatching {
                    AutonomousLearningBrainEngine.fetchLiveYahooSnapshotIfMissing(asset, null)
                }.getOrNull()
                if (freshSnap != null && freshSnap.dailyCandles.size >= 15) {
                    enriched[asset.tvSymbol] = freshSnap
                    newlyFetched.add(freshSnap)
                }
            }
            if (newlyFetched.isNotEmpty()) {
                runCatching { marketRepository.persistSnapshotsWithDailyHistory(newlyFetched) }
            }
            mergedSnaps = enriched
        }
        if (mergedSnaps.isEmpty()) {
            _liveLearningState.value = LiveLearningSessionState(
                isTraining = false,
                progress = 0f,
                completedAtMillis = System.currentTimeMillis()
            )
            return
        }
        val prevSynthGen = com.example.domain.AutonomousAlgorithmSynthesizerEngine.activeAlgorithmFlow.value.generation
        val (updatedMl, finalLiveState) = mlPersistenceManager.runLiveAutonomousTrainingPipeline(
            snapshots = mergedSnaps,
            headlines = stateSnap.headlines,
            usdToIdrRate = stateSnap.usdToIdrRate,
            language = stateSnap.language,
            allowCloudDistillation = allowCloudDistillation,
            onProgress = { progressState ->
                _liveLearningState.value = progressState
            }
        )
        _liveLearningState.value = finalLiveState
        _uiState.update { it.copy(mlCalibration = updatedMl) }
        val telemetry = AppTelemetryStore.collectSnapshot(ctx, aiCacheStore)
        _systemTelemetry.value = telemetry

        val newSynthGen = com.example.domain.AutonomousAlgorithmSynthesizerEngine.activeAlgorithmFlow.value.generation
        if (newSynthGen > prevSynthGen) {
            triggerAutoCloudBackupSilently(reason = "ApexAlgoPromoted(Gen-$newSynthGen)", delayMs = 450L)
        }
        runCatching {
            GemmaBackgroundEngine.runBackgroundCycle(
                snapshots = mergedSnaps,
                headlines = stateSnap.headlines,
                language = stateSnap.language,
                usdToIdrRate = stateSnap.usdToIdrRate,
                runSource = "AutoLearn",
                forceRun = false,
                cloudDistillFn = if (allowCloudDistillation) {
                    { prompt -> geminiAiService.distillBackgroundMacroTheme(prompt) }
                } else null
            )
        }
    }

    /**
     * Triggers an explicit research & verification synthesis pass for the next AI generation.
     * Backs up automatically to Cloud only if the candidate passes all verification gates and promotes.
     */
    fun synthesizeNextAlgoGenerationNow() {
        viewModelScope.launch(Dispatchers.IO) {
            val lang = _uiState.value.language
            val prevGen = com.example.domain.AutonomousAlgorithmSynthesizerEngine.activeAlgorithmFlow.value.generation
            val outcome = com.example.domain.AutonomousAlgorithmSynthesizerEngine.synthesizeNextGenerationNow(language = lang)
            runCatching {
                val cur = _uiState.value
                GemmaBackgroundEngine.runBackgroundCycle(
                    snapshots = cur.snapshots,
                    headlines = cur.headlines,
                    language = lang,
                    usdToIdrRate = cur.usdToIdrRate,
                    runSource = "AlgoSynth",
                    forceRun = false
                )
            }
            val ctx = getApplication<Application>().applicationContext
            _systemTelemetry.value = AppTelemetryStore.collectSnapshot(ctx, aiCacheStore)
            if (outcome.generation > prevGen) {
                triggerAutoCloudBackupSilently(reason = "ManualSynthPromoted(Gen-${outcome.generation})", delayMs = 400L)
            }
        }
    }

    /**
     * Automatically reconciles & auto-restores user data, preferences, ML calibration, and
     * synthesized AI generations from Cloud BEFORE any silent backup can run.
     */
    fun reconcileCloudSessionAsync(reason: String = "AutoReconcile", delayMs: Long = 0L) {
        val account = cloudBackupRepository.getSignedInAccount()
        if (account == null) {
            isInitialCloudReconcileComplete = true
            return
        }
        cloudReconcileJob?.cancel()
        cloudReconcileJob = viewModelScope.launch(Dispatchers.IO) {
            if (delayMs > 0L) delay(delayMs)
            val activeAccount = cloudBackupRepository.getSignedInAccount() ?: run {
                isInitialCloudReconcileComplete = true
                return@launch
            }
            val isId = _uiState.value.language == AppLanguage.ID
            _cloudBackupStatus.update {
                it.copy(
                    account = activeAccount,
                    isSyncing = true,
                    errorMessage = null,
                    statusMessage = if (isId) "Menyelaraskan & memulihkan akun Cloud..." else "Syncing & restoring Cloud account..."
                )
            }
            val result = cloudBackupRepository.reconcileCloudOnSessionStart()
            result.fold(
                onSuccess = { res ->
                    isInitialCloudReconcileComplete = true
                    if (res.preferencesRestored || res.mlWeightsRestored || res.synthAlgoRestored) {
                        analyzedStockCache.clear()
                        aiSynthesisCache.clear()
                        aiValidationCache.clear()
                        analysisCacheRepo.clearAll()
                    }
                    val reloaded = preferencesStore.load()
                    GemmaBackgroundEngine.applyPersistedConfig(
                        enabled = reloaded.gemmaBgEnabled,
                        rolesMask = reloaded.gemmaBgRolesMask,
                        snapshotJson = reloaded.gemmaBgSnapshotJson
                    )
                    _uiState.update { state ->
                        state.copy(
                            language = reloaded.language,
                            currency = reloaded.currency,
                            strategyMode = reloaded.strategyMode,
                            themeMode = reloaded.themeMode,
                            rebalanceTargets = reloaded.rebalanceTargets,
                            mlCalibration = AdaptiveMlLearningEngine.getCalibrationSnapshot()
                        )
                    }
                    recomputeActiveDetailAfterCloudSync()
                    if (reloaded.gemmaBgEnabled &&
                        (GemmaBackgroundEngine.stateFlow.value.cyclesCompleted == 0 ||
                            (System.currentTimeMillis() - GemmaBackgroundEngine.stateFlow.value.lastUpdatedEpochMs) >= 5 * 60_000L)
                    ) {
                        runGemmaBackgroundNow(forceRun = false)
                    }
                    val nowId = reloaded.language == AppLanguage.ID
                    _cloudBackupStatus.update {
                        it.copy(
                            account = cloudBackupRepository.getSignedInAccount(),
                            lastBackupEpochMs = if (res.backupTimestampMs > 0L) res.backupTimestampMs else it.lastBackupEpochMs,
                            backedUpHoldingsCount = res.holdingsRestored,
                            backedUpWatchlistCount = res.watchlistRestored,
                            backedUpMlUpdates = AdaptiveMlLearningEngine.getCalibrationSnapshot().totalUpdates,
                            isSyncing = false,
                            errorMessage = null,
                            statusMessage = if (nowId) {
                                "Tersinkron otomatis (${res.holdingsRestored} portofolio • Gen-${res.synthGeneration})"
                            } else {
                                "Auto-synced (${res.holdingsRestored} holdings • Gen-${res.synthGeneration})"
                            }
                        )
                    }
                    val ctx = getApplication<Application>().applicationContext
                    _systemTelemetry.value = AppTelemetryStore.collectSnapshot(ctx, aiCacheStore)
                },
                onFailure = { err ->
                    _cloudBackupStatus.update {
                        it.copy(
                            account = activeAccount,
                            isSyncing = false,
                            statusMessage = null,
                            errorMessage = err.message
                        )
                    }
                }
            )
        }
    }

    private suspend fun recomputeActiveDetailAfterCloudSync() {
        val openDetail = _uiState.value.activeDetail ?: return
        val curState = _uiState.value
        val recomputed = if (openDetail.dailyCandles.size >= 10) {
            withContext(Dispatchers.Default) {
                TechnicalEngine.analyzeTechnicals(
                    symbol = openDetail.asset.symbol,
                    candles = openDetail.dailyCandles,
                    mode = curState.strategyMode,
                    category = openDetail.asset.category,
                    language = curState.language,
                    newsSentimentScore = computeNewsSentimentScore(openDetail.assetNews)
                )
            }
        } else openDetail.analysis
        _uiState.update { state ->
            val cur = state.activeDetail ?: return@update state
            if (cur.asset.tvSymbol != openDetail.asset.tvSymbol) return@update state
            state.copy(
                activeDetail = cur.copy(
                    analysis = recomputed,
                    analysisFromCache = false,
                    aiSynthesis = AiSynthesisUiState.Idle,
                    aiSynthesisFromCache = false
                ),
                lastAnalyzedResult = recomputed ?: state.lastAnalyzedResult
            )
        }
        hydratePersistentAiForAsset(
            asset = openDetail.asset,
            mode = curState.strategyMode,
            language = curState.language,
            resetWhenMissing = true
        )
    }

    /**
     * Automatically backs up Portfolio, Watchlist, ML Calibration weights, Preferences, and AI
     * generations in the background whenever the user is signed in with Google and initial Cloud
     * reconciliation has completed.
     */
    fun triggerAutoCloudBackupSilently(reason: String = "AutoSync", delayMs: Long = 1_200L) {
        val account = cloudBackupRepository.getSignedInAccount() ?: return
        if (!isInitialCloudReconcileComplete || !cloudBackupRepository.isInitialReconcileCompleted(account.uid)) {
            return
        }
        if (_cloudBackupStatus.value.isSyncing) return
        autoCloudBackupJob?.cancel()
        autoCloudBackupJob = viewModelScope.launch(Dispatchers.IO) {
            if (delayMs > 0L) delay(delayMs)
            val current = cloudBackupRepository.getSignedInAccount() ?: return@launch
            if (!isInitialCloudReconcileComplete ||
                !cloudBackupRepository.isInitialReconcileCompleted(current.uid) ||
                _cloudBackupStatus.value.isSyncing
            ) {
                return@launch
            }
            val result = cloudBackupRepository.backupAllToCloud(silent = true)
            result.onSuccess { res ->
                _cloudBackupStatus.update { prev ->
                    prev.copy(
                        account = cloudBackupRepository.getSignedInAccount(),
                        lastBackupEpochMs = res.syncedAtEpochMs,
                        backedUpHoldingsCount = res.holdingsSynced,
                        backedUpWatchlistCount = res.watchlistSynced,
                        backedUpMlUpdates = res.mlUpdatesBackedUp,
                        errorMessage = null
                    )
                }
                AppExecutionLogBus.log(
                    category = ProcessLogCategory.CLOUD_CACHE,
                    severity = ProcessLogSeverity.INFO,
                    algorithmName = "AutoCloudBackup",
                    stageFlow = "$reason -> Firestore",
                    message = "Cadangan otomatis selesai (${res.holdingsSynced} portofolio, ${res.watchlistSynced} watchlist, Gen-${res.synthGeneration})."
                )
            }
        }
    }

    fun startGoogleSignIn(context: android.content.Context) {
        if (_cloudBackupStatus.value.isSigningIn || _cloudBackupStatus.value.isSyncing) return
        val isId = _uiState.value.language == AppLanguage.ID
        _cloudBackupStatus.update {
            it.copy(
                isSigningIn = true,
                errorMessage = null,
                statusMessage = if (isId) "Menghubungkan akun Google..." else "Connecting Google account..."
            )
        }
        val credentialManager = runCatching {
            androidx.credentials.CredentialManager.create(context)
        }.getOrElse { err ->
            onGoogleSignInError(com.example.data.GoogleAuthHelper.formatFriendlySignInError(err))
            return
        }
        com.example.data.GoogleAuthHelper.onGoogleSignInClicked(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = { onGoogleSignInSuccess() },
            onAuthError = { err -> onGoogleSignInError(err) },
            onAuthCancelled = { onGoogleSignInCancelled() },
            scope = viewModelScope
        )
    }

    fun onGoogleSignInSuccess() {
        val isId = _uiState.value.language == AppLanguage.ID
        val account = cloudBackupRepository.getSignedInAccount()
        isInitialCloudReconcileComplete = false
        autoCloudBackupJob?.cancel()
        _cloudBackupStatus.update {
            it.copy(
                account = account,
                isSigningIn = false,
                errorMessage = null,
                statusMessage = if (isId) "Memulihkan data & preferensi akun Google..." else "Restoring Google account data & preferences..."
            )
        }
        reconcileCloudSessionAsync(reason = "GoogleSignInAutoRestore", delayMs = 150L)
    }

    fun onGoogleSignInCancelled() {
        _cloudBackupStatus.update {
            it.copy(
                isSigningIn = false,
                statusMessage = if (it.account == null) null else it.statusMessage
            )
        }
    }

    fun onGoogleSignInError(message: String) {
        _cloudBackupStatus.update {
            it.copy(isSigningIn = false, isSyncing = false, statusMessage = null, errorMessage = message)
        }
    }

    fun backupDataToCloud() {
        if (_cloudBackupStatus.value.isSyncing) return
        val isId = _uiState.value.language == AppLanguage.ID
        cloudSyncJob?.cancel()
        cloudSyncJob = viewModelScope.launch {
            _cloudBackupStatus.update {
                it.copy(
                    isSyncing = true,
                    errorMessage = null,
                    statusMessage = if (isId) "Mencadangkan data ke Firebase Cloud..." else "Backing up data to Firebase Cloud..."
                )
            }
            val result = cloudBackupRepository.backupAllToCloud()
            result.fold(
                onSuccess = { res ->
                    AppExecutionLogBus.log(
                        category = ProcessLogCategory.CLOUD_CACHE,
                        severity = ProcessLogSeverity.INFO,
                        algorithmName = "CloudBackupRepository",
                        stageFlow = "Room -> Firestore",
                        message = "Cadangan Cloud berhasil (${res.holdingsSynced} portofolio, ${res.watchlistSynced} watchlist, ${res.mlUpdatesBackedUp} ML upd)."
                    )
                    _cloudBackupStatus.update {
                        it.copy(
                            account = cloudBackupRepository.getSignedInAccount(),
                            lastBackupEpochMs = res.syncedAtEpochMs,
                            backedUpHoldingsCount = res.holdingsSynced,
                            backedUpWatchlistCount = res.watchlistSynced,
                            backedUpMlUpdates = res.mlUpdatesBackedUp,
                            isSyncing = false,
                            errorMessage = null,
                            statusMessage = if (isId) {
                                "Cadangan berhasil (${res.holdingsSynced} portofolio, ${res.watchlistSynced} watchlist)."
                            } else {
                                "Backup complete (${res.holdingsSynced} holdings, ${res.watchlistSynced} watchlist)."
                            }
                        )
                    }
                    refreshSettingsDiagnostics()
                },
                onFailure = { err ->
                    AppExecutionLogBus.log(
                        category = ProcessLogCategory.CLOUD_CACHE,
                        severity = ProcessLogSeverity.ERROR,
                        algorithmName = "CloudBackupRepository",
                        stageFlow = "Room -> Firestore",
                        message = "Gagal cadangan Cloud: ${err.message ?: "unknown"}"
                    )
                    _cloudBackupStatus.update {
                        it.copy(
                            isSyncing = false,
                            statusMessage = null,
                            errorMessage = err.message ?: if (isId) "Gagal mencadangkan ke Cloud." else "Cloud backup failed."
                        )
                    }
                }
            )
        }
    }

    fun restoreDataFromCloud() {
        if (_cloudBackupStatus.value.isSyncing) return
        val isId = _uiState.value.language == AppLanguage.ID
        cloudSyncJob?.cancel()
        cloudSyncJob = viewModelScope.launch {
            _cloudBackupStatus.update {
                it.copy(
                    isSyncing = true,
                    errorMessage = null,
                    statusMessage = if (isId) "Memulihkan data dari Firebase Cloud..." else "Restoring data from Firebase Cloud..."
                )
            }
            val result = cloudBackupRepository.restoreFromCloud()
            result.fold(
                onSuccess = { res ->
                    analyzedStockCache.clear()
                    aiSynthesisCache.clear()
                    aiValidationCache.clear()
                    analysisCacheRepo.clearAll()

                    if (res.preferencesRestored) {
                        val reloaded = preferencesStore.load()
                        GemmaBackgroundEngine.applyPersistedConfig(
                            enabled = reloaded.gemmaBgEnabled,
                            rolesMask = reloaded.gemmaBgRolesMask,
                            snapshotJson = reloaded.gemmaBgSnapshotJson
                        )
                        _uiState.update { state ->
                            state.copy(
                                language = reloaded.language,
                                currency = reloaded.currency,
                                strategyMode = reloaded.strategyMode,
                                themeMode = reloaded.themeMode,
                                rebalanceTargets = reloaded.rebalanceTargets
                            )
                        }
                    }
                    if (res.mlWeightsRestored) {
                        _uiState.update { it.copy(mlCalibration = AdaptiveMlLearningEngine.getCalibrationSnapshot()) }
                    }
                    _uiState.value.activeDetail?.let { openDetail ->
                        val curState = _uiState.value
                        val recomputed = if (openDetail.dailyCandles.size >= 10) {
                            withContext(Dispatchers.Default) {
                                TechnicalEngine.analyzeTechnicals(
                                    symbol = openDetail.asset.symbol,
                                    candles = openDetail.dailyCandles,
                                    mode = curState.strategyMode,
                                    category = openDetail.asset.category,
                                    language = curState.language,
                                    newsSentimentScore = computeNewsSentimentScore(openDetail.assetNews)
                                )
                            }
                        } else openDetail.analysis
                        _uiState.update { state ->
                            val cur = state.activeDetail ?: return@update state
                            if (cur.asset.tvSymbol != openDetail.asset.tvSymbol) return@update state
                            state.copy(
                                activeDetail = cur.copy(
                                    analysis = recomputed,
                                    analysisFromCache = false,
                                    aiSynthesis = AiSynthesisUiState.Idle,
                                    aiSynthesisFromCache = false
                                ),
                                lastAnalyzedResult = recomputed ?: state.lastAnalyzedResult
                            )
                        }
                        hydratePersistentAiForAsset(
                            asset = openDetail.asset,
                            mode = curState.strategyMode,
                            language = curState.language,
                            resetWhenMissing = true
                        )
                    }
                    _cloudBackupStatus.update {
                        it.copy(
                            account = cloudBackupRepository.getSignedInAccount(),
                            lastBackupEpochMs = if (res.backupTimestampMs > 0L) res.backupTimestampMs else it.lastBackupEpochMs,
                            backedUpHoldingsCount = res.holdingsRestored,
                            backedUpWatchlistCount = res.watchlistRestored,
                            isSyncing = false,
                            errorMessage = null,
                            statusMessage = if (isId) {
                                "Data dipulihkan (${res.holdingsRestored} portofolio, ${res.watchlistRestored} watchlist)."
                            } else {
                                "Data restored (${res.holdingsRestored} holdings, ${res.watchlistRestored} watchlist)."
                            }
                        )
                    }
                    AppExecutionLogBus.log(
                        category = ProcessLogCategory.CLOUD_CACHE,
                        severity = ProcessLogSeverity.INFO,
                        algorithmName = "CloudBackupRepository",
                        stageFlow = "Firestore -> Room + InvalidateCache",
                        message = "Pemulihan Cloud selesai (${res.holdingsRestored} portofolio, ${res.watchlistRestored} watchlist)."
                    )
                    refreshSettingsDiagnostics()
                },
                onFailure = { err ->
                    AppExecutionLogBus.log(
                        category = ProcessLogCategory.CLOUD_CACHE,
                        severity = ProcessLogSeverity.ERROR,
                        algorithmName = "CloudBackupRepository",
                        stageFlow = "Firestore -> Room",
                        message = "Pemulihan Cloud gagal: ${err.message ?: "unknown"}"
                    )
                    _cloudBackupStatus.update {
                        it.copy(
                            isSyncing = false,
                            statusMessage = null,
                            errorMessage = err.message ?: if (isId) "Gagal memulihkan dari Cloud." else "Cloud restore failed."
                        )
                    }
                }
            )
        }
    }

    fun signOutCloudAccount() {
        val isId = _uiState.value.language == AppLanguage.ID
        cloudSyncJob?.cancel()
        cloudReconcileJob?.cancel()
        autoCloudBackupJob?.cancel()
        viewModelScope.launch {
            cloudBackupRepository.signOut()
            isInitialCloudReconcileComplete = true
            _cloudBackupStatus.value = CloudBackupStatusSnapshot(
                account = null,
                statusMessage = if (isId) "Berhasil keluar dari akun Google." else "Signed out of Google account."
            )
        }
    }

    fun clearTemporaryCache() {
        viewModelScope.launch(Dispatchers.IO) {
            val ctx = getApplication<Application>().applicationContext
            analyzedStockCache.clear()
            analysisCacheRepo.clearAll()
            val updated = AppTelemetryStore.clearTemporaryCache(ctx, aiCacheStore)
            _systemTelemetry.value = updated
            AppExecutionLogBus.log(
                category = ProcessLogCategory.CLOUD_CACHE,
                severity = ProcessLogSeverity.INFO,
                algorithmName = "AppTelemetryStore",
                stageFlow = "ClearMem -> RoomTechCache -> AiDiskCache",
                message = "Cache sementara dibersihkan."
            )
        }
    }

    private fun buildFeatureVectorFromAnalysis(
        analysis: TechnicalAnalysisResult,
        newsSentiment: Double = 0.0,
        candles: List<Candle> = emptyList()
    ): DoubleArray {
        val ind = analysis.indicators
        val price = analysis.lastPrice.coerceAtLeast(1e-6)
        val kalmanVelPct = ((price - ind.ema20) / ind.ema20.coerceAtLeast(1e-6) * 100.0).coerceIn(-6.0, 6.0)
        if (candles.size >= 5) {
            return AutonomousQuantSwarmEngine.extractRealMlFeaturesFromCandles(
                symbol = analysis.symbol,
                candles = candles,
                kalmanVelPct = kalmanVelPct,
                rsi14 = ind.rsi14,
                newsSentimentScore = if (newsSentiment != 0.0) newsSentiment else null,
                hasBreakout = analysis.signals.any { it.contains("Breakout", ignoreCase = true) }
            )
        }
        val hurstProxy = (0.45 + (ind.adx14 / 100.0) * 0.35).coerceIn(0.35, 0.78)
        val bbWidth = (ind.bbUpper - ind.bbLower).coerceAtLeast(price * 0.01)
        val ouZ = ((price - ind.bbMiddle) / (bbWidth * 0.5)).coerceIn(-2.5, 2.5)
        val smartFlow = ((ind.mfi14 - 50.0) / 50.0).coerceIn(-1.0, 1.0)
        val vpinProxy = if (ind.obvRising) 0.28 else 0.52
        val annVolPct = (analysis.candlestickForecast?.riskSizing?.realizedAnnualVolPct
            ?: ((ind.atr14 / price) * 15.87 * 100.0)).coerceIn(8.0, 95.0)
        return AdaptiveMlLearningEngine.buildMarketFeatureVector(
            kalmanVelPct = kalmanVelPct,
            hurstH = hurstProxy,
            ouZScore = ouZ,
            smartMoneyFlow = smartFlow,
            vpinToxicity = vpinProxy,
            nlpPolarity = newsSentiment.coerceIn(-1.0, 1.0),
            hawkesIntensity = if (newsSentiment != 0.0) 0.65 else 0.30,
            rsi14 = ind.rsi14,
            garchAnnVolPct = annVolPct
        )
    }

    private fun recordAppWideLearningSignal(
        sourceType: String,
        targetSymbol: String,
        intentLabel: String,
        summaryText: String,
        predictedBullishProb: Double,
        entryPrice: Double,
        featureVector: DoubleArray = DoubleArray(AdaptiveMlLearningEngine.FEATURE_DIM)
    ) {
        if (targetSymbol.isBlank() || entryPrice <= 0.0) return
        viewModelScope.launch(Dispatchers.IO) {
            mlPersistenceManager.recordAppCalculationEpisode(
                sourceType = sourceType,
                targetSymbol = targetSymbol,
                intentLabel = intentLabel,
                depthLabel = "APP_SIGNAL",
                summaryText = summaryText,
                predictedBullishProb = predictedBullishProb,
                entryPrice = entryPrice,
                featureVector = featureVector,
                deduplicateWindow = true
            )
            _uiState.update { it.copy(mlCalibration = AdaptiveMlLearningEngine.getCalibrationSnapshot()) }
        }
    }

    fun recordCalculatorSetup(
        symbol: String?,
        entryPrice: Double,
        rrr: Double,
        riskPct: Double,
        analysis: TechnicalAnalysisResult?
    ) {
        val targetSym = symbol?.takeIf { it.isNotBlank() } ?: analysis?.symbol ?: return
        if (!entryPrice.isFinite() || entryPrice <= 0.0 || !rrr.isFinite() || rrr <= 0.0) return
        val baseScore = analysis?.totalScore ?: 55
        val rrrBonus = ((rrr - 1.5) * 6.0).coerceIn(-6.0, 10.0)
        val riskPenalty = if (riskPct > 3.0) -6.0 else 0.0
        val prob = ((baseScore + rrrBonus + riskPenalty) / 100.0).coerceIn(0.15, 0.88)
        val features = if (analysis != null) {
            buildFeatureVectorFromAnalysis(analysis)
        } else {
            AdaptiveMlLearningEngine.buildMarketFeatureVector(
                kalmanVelPct = (rrr - 1.5).coerceIn(-2.0, 2.0),
                hurstH = 0.54,
                ouZScore = 0.0,
                smartMoneyFlow = 0.2,
                vpinToxicity = 0.35,
                nlpPolarity = 0.0,
                hawkesIntensity = 0.25,
                rsi14 = 52.0,
                garchAnnVolPct = (riskPct * 12.0).coerceIn(10.0, 60.0)
            )
        }
        recordAppWideLearningSignal(
            sourceType = "CALCULATOR_SETUP",
            targetSymbol = targetSym,
            intentLabel = "POSITION_SIZER",
            summaryText = "Setup $targetSym R:R 1:${String.format(Locale.US, "%.2f", rrr)} risk ${String.format(Locale.US, "%.1f", riskPct)}%",
            predictedBullishProb = prob,
            entryPrice = entryPrice,
            featureVector = features
        )
    }

    /**
     * Collects chart view preferences from Jetpack DataStore and unconditionally overrides
     * any default initialization logic (e.g., default M6) across app restarts unless the user
     * already interacted in the current active session.
     */
    private fun observeChartPreferencesDataStore() {
        viewModelScope.launch {
            chartDataStore.chartPreferencesFlow.collect { saved ->
                val shouldOverrideTf = !userOverrodeTimeframeThisSession &&
                    (saved.hasExplicitSavedTimeframe || saved.selectedTimeframe != _uiState.value.preferredChartTimeframe)
                val shouldOverrideStyle = !userOverrodeStyleThisSession
                val shouldOverridePortfolio = !userOverrodePortfolioRangeThisSession

                var activeNeedsTimeframeReload: Pair<ResolvedAsset, ChartTimeframe>? = null

                _uiState.update { state ->
                    val resolvedTf = if (shouldOverrideTf) saved.selectedTimeframe else state.preferredChartTimeframe
                    val resolvedStyle = if (shouldOverrideStyle) saved.isCandlestickStyle else state.isCandlestickStyle
                    val resolvedPortfolio = if (shouldOverridePortfolio) saved.portfolioChartRange else state.portfolioChartRange

                    val currentDetail = state.activeDetail
                    val updatedDetail = if (currentDetail != null && shouldOverrideTf && currentDetail.selectedTimeframe != resolvedTf) {
                        val tfKey = "${currentDetail.asset.tvSymbol.uppercase()}_${resolvedTf.name}"
                        val cachedTf = timeframeCandleCache[tfKey]?.second
                        val nextCandles = when {
                            !cachedTf.isNullOrEmpty() -> cachedTf
                            resolvedTf == ChartTimeframe.M6 && currentDetail.dailyCandles.isNotEmpty() -> currentDetail.dailyCandles
                            else -> {
                                activeNeedsTimeframeReload = currentDetail.asset to resolvedTf
                                currentDetail.chartCandles
                            }
                        }
                        if (cachedTf.isNullOrEmpty() && resolvedTf == ChartTimeframe.M6 && currentDetail.dailyCandles.isEmpty()) {
                            activeNeedsTimeframeReload = currentDetail.asset to resolvedTf
                        }
                        currentDetail.copy(
                            selectedTimeframe = resolvedTf,
                            chartCandles = nextCandles,
                            isLoadingChart = nextCandles.isEmpty()
                        )
                    } else {
                        currentDetail
                    }

                    state.copy(
                        preferredChartTimeframe = resolvedTf,
                        isCandlestickStyle = resolvedStyle,
                        portfolioChartRange = resolvedPortfolio,
                        activeDetail = updatedDetail
                    )
                }

                if (shouldOverrideTf) {
                    preferencesStore.saveChartTimeframe(saved.selectedTimeframe)
                }
                if (shouldOverrideStyle) {
                    preferencesStore.saveCandlestickStyle(saved.isCandlestickStyle)
                }

                activeNeedsTimeframeReload?.let { (_, targetTf) ->
                    applyTimeframeSelection(targetTf, persistToDataStore = false)
                }
            }
        }
    }

    private fun hydrateOfflineCacheAndRefresh() {
        viewModelScope.launch {
            val lang = _uiState.value.language
            // 1. Emit cached market snapshots & AI caches immediately so cold-start UI renders right away
            val fastCache = withContext(Dispatchers.IO) {
                val cachedSentiment = aiCacheStore.loadDashboardSentiment(lang.code)
                val cachedRebalance = aiCacheStore.loadRebalanceAdvice(lang.code)
                val cached = marketRepository.loadCachedSnapshots()
                Triple(cachedSentiment, cachedRebalance, cached)
            }
            val cachedSentiment = fastCache.first
            val cachedRebalance = fastCache.second
            val cached = fastCache.third

            if (cachedSentiment != null) {
                lastSentimentFetchMillis = cachedSentiment.updatedAtMillis
                lastSentimentLang = lang
            }
            _uiState.update { state ->
                val mergedSnapshots = if (cached.isNotEmpty()) {
                    mergeSnapshotsWithRichCandles(cached, state.snapshots)
                } else {
                    state.snapshots
                }
                state.copy(
                    sentimentState = if (cachedSentiment != null) MarketSentimentUiState.Success(cachedSentiment) else state.sentimentState,
                    rebalanceAiState = if (cachedRebalance != null) {
                        RebalanceAiUiState.Success(
                            advice = cachedRebalance.advice,
                            signature = cachedRebalance.signature,
                            fromCache = true,
                            updatedAt = formatClockTime(cachedRebalance.savedAtMillis)
                        )
                    } else state.rebalanceAiState,
                    snapshots = mergedSnapshots
                )
            }

            // 2. Hydrate Pretrained LM + Room ML weights concurrently without delaying market refresh
            launch(Dispatchers.IO) {
                com.example.domain.PretrainedLocalLmEngine.ensureLoaded(getApplication())
                val mlSnap = mlPersistenceManager.hydrateEngineFromRoom()
                _uiState.update { it.copy(mlCalibration = mlSnap) }
            }

            AppExecutionLogBus.log(
                category = ProcessLogCategory.CLOUD_CACHE,
                severity = ProcessLogSeverity.INFO,
                algorithmName = "RoomFastHydrator",
                stageFlow = "RoomDisk -> MemoryState",
                message = "Hidrasi cepat ${cached.size} aset tersimpan; lanjut sinkronisasi bursa live."
            )

            refreshAllMarkets(silent = false)
        }
    }

    /**
     * Streams live millisecond TradingView WebSocket ticks for Global Markets, Indices, Gold,
     * Commodities, and currently visible filter assets so every mini-chart & price card stays
     * synchronized in real time with TradingView.
     */
    private fun startGlobalMarketsRealtimeStream() {
        globalMarketsStreamJob?.cancel()
        globalMarketsFlushJob?.cancel()
        pendingGlobalQuotes.clear()
        if (!_uiState.value.isLiveEnabled || !isAppForegrounded) return

        val filterAssets = getFilteredMarketAssets(_uiState.value.selectedFilter)
        val priorityGlobalSymbols = listOf("SPX", "NDX", "IHSG", "XAUUSD", "XAGUSD", "COPPER", "OIL", "BRENT", "USDIDR", "BTC", "ETH")
            .mapNotNull { sym -> SymbolResolver.POPULAR_ASSETS_INDEX.firstOrNull { it.symbol == sym } }
        val maxFeeds = AppWideTrafficAndLagSelfHealer.profileFlow.value.maxConcurrentStreamFeeds.coerceIn(12, 36)
        val streamAssets = (priorityGlobalSymbols + filterAssets + defaultAssets)
            .distinctBy { it.tvSymbol.uppercase() }
            .take(maxFeeds)
        val assetByCanonical = streamAssets.associateBy { it.tvSymbol.uppercase() }

        // Producer: collects raw WebSocket ticks into lock-free buffer without hammering Compose state
        globalMarketsStreamJob = viewModelScope.launch(Dispatchers.IO) {
            marketRepository.streamRealtimeMarketBatch(streamAssets).collect { quote ->
                if (!_uiState.value.isLiveEnabled || !isAppForegrounded) return@collect
                val canonical = quote.tvSymbol.uppercase()
                val asset = assetByCanonical[canonical] ?: return@collect
                val activeSym = _uiState.value.activeDetail?.asset?.tvSymbol?.uppercase()
                if (activeSym != null && activeSym == canonical) return@collect
                lastWsTickBySymbol[canonical] = quote.timestampMillis
                pendingGlobalQuotes[canonical] = asset to quote
            }
        }

        // Batched Flusher: dynamically adapts coalescing window per device smoothness profile
        globalMarketsFlushJob = viewModelScope.launch(Dispatchers.Default) {
            while (true) {
                val coalesceMs = AppWideTrafficAndLagSelfHealer.profileFlow.value.wsCoalesceWindowMs.coerceIn(850L, 2_600L)
                delay(coalesceMs)
                if (!isAppForegrounded || !_uiState.value.isLiveEnabled) continue
                if (pendingGlobalQuotes.isEmpty()) continue

                val drained = ArrayList<Pair<ResolvedAsset, TradingViewLiveQuote>>(pendingGlobalQuotes.size)
                val keys = pendingGlobalQuotes.keys.toList()
                for (k in keys) {
                    pendingGlobalQuotes.remove(k)?.let { drained.add(it) }
                }
                if (drained.isEmpty()) continue
                AppTelemetryStore.recordWebSocketBatch(drained.size, drained.size * 180L)
                val nowLogMs = System.currentTimeMillis()
                if (nowLogMs - lastWsLogMillis >= 15_000L) {
                    lastWsLogMillis = nowLogMs
                    AppExecutionLogBus.log(
                        category = ProcessLogCategory.MARKET_DATA,
                        severity = ProcessLogSeverity.INFO,
                        algorithmName = "TradingViewWebSocket",
                        stageFlow = "WSS Stream -> Coalesced 1050ms Batch",
                        message = "Streaming ${drained.size} aset real-time aktif (${streamAssets.size} feed)."
                    )
                }

                _uiState.update { state ->
                    var anyChanged = false
                    val updatedSnapshots = state.snapshots.toMutableMap()
                    var newUsdIdrRate = state.usdToIdrRate
                    var isRateLive = state.isUsdIdrLive
                    val activeSym = state.activeDetail?.asset?.tvSymbol?.uppercase()

                    for ((asset, quote) in drained) {
                        if (activeSym != null && activeSym == asset.tvSymbol.uppercase()) continue
                        if (asset.symbol == "USDIDR" && quote.lastPrice > 1000.0) {
                            if (kotlin.math.abs(newUsdIdrRate - quote.lastPrice) > 1e-4) {
                                newUsdIdrRate = quote.lastPrice
                                isRateLive = true
                                anyChanged = true
                            }
                        }
                        val existing = updatedSnapshots[asset.tvSymbol] ?: cachedSnapshots.value[asset.tvSymbol]
                        if (existing != null) {
                            val priceUnchanged = kotlin.math.abs(existing.lastPrice - quote.lastPrice) < 1e-9 &&
                                kotlin.math.abs(existing.changePercent - quote.changePercent) < 1e-6
                            if (priceUnchanged && state.snapshots.containsKey(asset.tvSymbol)) {
                                continue
                            }
                            anyChanged = true
                            val patchedDaily = marketRepository.patchCandlesWithTradingViewQuote(existing.dailyCandles, quote)
                            val patchedSpark = updateLiveSparklineTail(existing.sparklineCloses, quote.previousClose, quote.lastPrice)
                            updatedSnapshots[asset.tvSymbol] = existing.copy(
                                lastPrice = quote.lastPrice,
                                previousClose = if (quote.previousClose > 0.0) quote.previousClose else existing.previousClose,
                                changePercent = quote.changePercent,
                                sparklineCloses = patchedSpark,
                                dailyCandles = patchedDaily,
                                lastUpdatedMillis = quote.timestampMillis,
                                dataSource = "TRADINGVIEW",
                                priceScale = quote.priceScale
                            )
                        } else {
                            anyChanged = true
                            val now = quote.timestampMillis
                            val open = quote.openPrice ?: quote.previousClose
                            val high = quote.highPrice ?: maxOf(open, quote.lastPrice)
                            val low = quote.lowPrice ?: minOf(open, quote.lastPrice)
                            updatedSnapshots[asset.tvSymbol] = MarketAssetSnapshot(
                                asset = asset,
                                lastPrice = quote.lastPrice,
                                previousClose = quote.previousClose,
                                changePercent = quote.changePercent,
                                sparklineCloses = quote.buildRealSessionSparkline(),
                                dailyCandles = listOf(Candle(now, "Live", open, high, low, quote.lastPrice, quote.volume ?: 1L)),
                                lastUpdatedMillis = now,
                                dataSource = "TRADINGVIEW",
                                priceScale = quote.priceScale
                            )
                        }
                    }

                    if (!anyChanged) {
                        state
                    } else {
                        if (newUsdIdrRate > 1_000.0) {
                            AutonomousLearningBrainEngine.latestUsdIdrRate = newUsdIdrRate
                        }
                        state.copy(
                            snapshots = updatedSnapshots,
                            usdToIdrRate = newUsdIdrRate,
                            isUsdIdrLive = isRateLive
                        )
                    }
                }
            }
        }
    }

    /**
     * Keeps mini-chart sparklines smoothly synchronized with live incoming ticks:
     * appends distinct live price movements (capped at 36 points) or updates the latest endpoint.
     */
    private fun updateLiveSparklineTail(
        existing: List<Double>,
        previousClose: Double,
        livePrice: Double
    ): List<Double> {
        if (existing.isEmpty()) {
            return if (previousClose > 0.0) listOf(previousClose, livePrice) else listOf(livePrice, livePrice)
        }
        val last = existing.lastOrNull()
            ?: return if (previousClose > 0.0) listOf(previousClose, livePrice) else listOf(livePrice, livePrice)
        if (last == livePrice) return existing
        // When sparkline is still thin (< 6 points before HTTP candles arrive), append distinct ticks so it forms a real curve
        val updated = if (existing.size < 6) {
            existing + livePrice
        } else {
            existing.dropLast(1) + livePrice
        }
        val cap = AppWideTrafficAndLagSelfHealer.profileFlow.value.maxSparklinePoints.coerceIn(16, 36)
        return if (updated.size > cap) updated.takeLast(cap) else updated
    }

    /**
     * Standby TradingView Global Scanner fallback synchronization loop.
     * Adapts polling interval automatically to the device's traffic & anti-lag tier.
     */
    private fun startRealtimeTradingViewFastLoop() {
        fastPollLoopJob?.cancel()
        fastPollLoopJob = viewModelScope.launch {
            while (true) {
                val pollIntervalMs = AppWideTrafficAndLagSelfHealer.profileFlow.value.fastPollIntervalMs.coerceIn(5_500L, 16_000L)
                delay(pollIntervalMs)
                if (!isAppForegrounded) continue
                val current = _uiState.value
                if (!current.isLiveEnabled) continue

                val filterAssets = getFilteredMarketAssets(current.selectedFilter)
                val activeAssetList = current.activeDetail?.asset?.let { listOf(it) }.orEmpty()
                val nowMs = System.currentTimeMillis()
                val trackedAssets = (defaultAssets + filterAssets + activeAssetList + current.snapshots.values.map { it.asset })
                    .distinctBy { it.tvSymbol }
                    .filter { asset ->
                        val lastWs = lastWsTickBySymbol[asset.tvSymbol.uppercase()] ?: 0L
                        (nowMs - lastWs) >= 10_000L
                    }

                if (trackedAssets.isEmpty()) continue

                val liveTvQuotes = runCatching {
                    marketRepository.fetchTradingViewLiveQuotes(trackedAssets)
                }.getOrDefault(emptyMap())

                if (liveTvQuotes.isNotEmpty()) {
                    _uiState.update { state ->
                        val updatedSnapshots = state.snapshots.toMutableMap()
                        var newUsdIdrRate = state.usdToIdrRate
                        var isRateLive = state.isUsdIdrLive
                        val checkMs = System.currentTimeMillis()

                        for (asset in trackedAssets) {
                            val canonical = asset.tvSymbol.uppercase()
                            if ((checkMs - (lastWsTickBySymbol[canonical] ?: 0L)) < 10_000L) continue
                            val quote = liveTvQuotes[canonical] ?: continue
                            if (asset.symbol == "USDIDR" && quote.lastPrice > 1000.0) {
                                newUsdIdrRate = quote.lastPrice
                                isRateLive = true
                            }
                            val existing = updatedSnapshots[asset.tvSymbol] ?: cachedSnapshots.value[asset.tvSymbol]
                            if (existing != null) {
                                val patchedDaily = marketRepository.patchCandlesWithTradingViewQuote(existing.dailyCandles, quote)
                                val patchedSpark = updateLiveSparklineTail(existing.sparklineCloses, quote.previousClose, quote.lastPrice)
                                updatedSnapshots[asset.tvSymbol] = existing.copy(
                                    lastPrice = quote.lastPrice,
                                    previousClose = if (quote.previousClose > 0.0) quote.previousClose else existing.previousClose,
                                    changePercent = quote.changePercent,
                                    sparklineCloses = patchedSpark,
                                    dailyCandles = patchedDaily,
                                    lastUpdatedMillis = quote.timestampMillis,
                                    dataSource = "TRADINGVIEW",
                                    priceScale = quote.priceScale
                                )
                            } else {
                                val now = quote.timestampMillis
                                val open = quote.openPrice ?: quote.previousClose
                                val high = quote.highPrice ?: maxOf(open, quote.lastPrice)
                                val low = quote.lowPrice ?: minOf(open, quote.lastPrice)
                                updatedSnapshots[asset.tvSymbol] = MarketAssetSnapshot(
                                    asset = asset,
                                    lastPrice = quote.lastPrice,
                                    previousClose = quote.previousClose,
                                    changePercent = quote.changePercent,
                                    sparklineCloses = quote.buildRealSessionSparkline(),
                                    dailyCandles = listOf(Candle(now, "Live", open, high, low, quote.lastPrice, quote.volume ?: 1L)),
                                    lastUpdatedMillis = now,
                                    dataSource = "TRADINGVIEW",
                                    priceScale = quote.priceScale
                                )
                            }
                        }

                        val detail = state.activeDetail
                        val detailCanonical = detail?.asset?.tvSymbol?.uppercase()
                        val detailWsFresh = detailCanonical != null && (checkMs - (lastWsTickBySymbol[detailCanonical] ?: 0L)) < 12_000L
                        val activeQuote = if (!detailWsFresh) detailCanonical?.let { liveTvQuotes[it] } else null
                        val updatedDetail = if (detail != null && activeQuote != null) {
                            detail.copy(
                                chartCandles = marketRepository.patchCandlesWithTradingViewQuote(
                                    candles = detail.chartCandles,
                                    quote = activeQuote,
                                    bucketDurationMs = detail.selectedTimeframe.bucketDurationMs
                                ),
                                dailyCandles = marketRepository.patchCandlesWithTradingViewQuote(
                                    candles = detail.dailyCandles,
                                    quote = activeQuote,
                                    bucketDurationMs = ChartTimeframe.M6.bucketDurationMs
                                )
                            )
                        } else detail

                        if (newUsdIdrRate > 1_000.0) {
                            AutonomousLearningBrainEngine.latestUsdIdrRate = newUsdIdrRate
                        }
                        state.copy(
                            snapshots = updatedSnapshots,
                            usdToIdrRate = newUsdIdrRate,
                            isUsdIdrLive = isRateLive,
                            activeDetail = updatedDetail
                        )
                    }
                    val activeAfterPoll = _uiState.value.activeDetail
                    if (activeAfterPoll != null && activeAfterPoll.dailyCandles.size >= 10) {
                        scheduleLiveTechnicalRecompute(activeAfterPoll.asset)
                    }
                }
            }
        }
    }

    private fun startActiveAssetRealtimeStream(asset: ResolvedAsset) {
        realtimeAssetStreamJob?.cancel()
        realtimeAssetStreamJob = viewModelScope.launch {
            launch {
                while (isActive) {
                    delay(25_000L)
                    val detail = _uiState.value.activeDetail ?: continue
                    if (!detail.asset.tvSymbol.equals(asset.tvSymbol, ignoreCase = true)) break
                    val tf = detail.selectedTimeframe
                    if (!tf.isIntraday || !isAppForegrounded) continue
                    val freshIntraday = runCatching {
                        marketRepository.fetchChartCandles(asset, tf)
                    }.getOrNull().orEmpty()
                    if (freshIntraday.isEmpty()) continue
                    val cleaned = OhlcvDataGuard.canonicalizeWindow(freshIntraday, maxBars = 420)
                        .filter { it.open.isFinite() && it.high.isFinite() && it.low.isFinite() && it.close.isFinite() && it.close > 0.0 }
                    if (cleaned.isEmpty()) continue
                    timeframeCandleCache["${asset.tvSymbol.uppercase()}_${tf.name}"] =
                        System.currentTimeMillis() to cleaned
                    _uiState.update { state ->
                        val active = state.activeDetail ?: return@update state
                        if (!active.asset.tvSymbol.equals(asset.tvSymbol, ignoreCase = true) ||
                            active.selectedTimeframe != tf
                        ) {
                            return@update state
                        }
                        val livePrice = state.snapshots[asset.tvSymbol]?.lastPrice
                        val lastClean = cleaned.lastOrNull()
                        val synced = if (livePrice != null && livePrice.isFinite() && livePrice > 0.0 && lastClean != null) {
                            cleaned.dropLast(1) + lastClean.copy(
                                close = livePrice,
                                high = maxOf(lastClean.high, livePrice),
                                low = if (lastClean.low > 0.0) minOf(lastClean.low, livePrice) else livePrice
                            )
                        } else {
                            cleaned
                        }
                        state.copy(
                            activeDetail = active.copy(
                                isLoadingChart = false,
                                chartCandles = synced
                            )
                        )
                    }
                }
            }

            marketRepository.streamRealtimeTradingViewAsset(asset).collect { quote ->
                if (!quote.lastPrice.isFinite() || quote.lastPrice <= 0.0) return@collect
                lastWsTickBySymbol[asset.tvSymbol.uppercase()] = quote.timestampMillis
                val prevSnap = _uiState.value.snapshots[asset.tvSymbol]
                val prevDetailLast = _uiState.value.activeDetail?.chartCandles?.lastOrNull()
                val unchangedTick = prevSnap != null &&
                    prevSnap.lastPrice == quote.lastPrice &&
                    prevSnap.changePercent == quote.changePercent &&
                    prevDetailLast?.close == quote.lastPrice
                if (unchangedTick) return@collect

                _uiState.update { state ->
                    val updatedSnapshots = state.snapshots.toMutableMap()
                    val existing = updatedSnapshots[asset.tvSymbol] ?: cachedSnapshots.value[asset.tvSymbol]
                    if (existing != null) {
                        val patchedDaily = marketRepository.patchCandlesWithTradingViewQuote(
                            candles = existing.dailyCandles,
                            quote = quote,
                            bucketDurationMs = ChartTimeframe.M6.bucketDurationMs
                        )
                        val patchedSpark = updateLiveSparklineTail(existing.sparklineCloses, quote.previousClose, quote.lastPrice)
                        updatedSnapshots[asset.tvSymbol] = existing.copy(
                            lastPrice = quote.lastPrice,
                            previousClose = if (quote.previousClose > 0.0) quote.previousClose else existing.previousClose,
                            changePercent = quote.changePercent,
                            sparklineCloses = patchedSpark,
                            dailyCandles = patchedDaily,
                            lastUpdatedMillis = quote.timestampMillis,
                            dataSource = "TRADINGVIEW",
                            priceScale = quote.priceScale
                        )
                    } else {
                        val now = quote.timestampMillis
                        val open = quote.openPrice ?: quote.previousClose
                        val high = quote.highPrice ?: maxOf(open, quote.lastPrice)
                        val low = quote.lowPrice ?: minOf(open, quote.lastPrice)
                        updatedSnapshots[asset.tvSymbol] = MarketAssetSnapshot(
                            asset = asset,
                            lastPrice = quote.lastPrice,
                            previousClose = quote.previousClose,
                            changePercent = quote.changePercent,
                            sparklineCloses = quote.buildRealSessionSparkline(),
                            dailyCandles = listOf(Candle(now, "Live", open, high, low, quote.lastPrice, quote.volume ?: 1L)),
                            lastUpdatedMillis = now,
                            dataSource = "TRADINGVIEW",
                            priceScale = quote.priceScale
                        )
                    }

                    val detail = state.activeDetail
                    val updatedDetail = if (detail != null && detail.asset.tvSymbol.equals(asset.tvSymbol, ignoreCase = true)) {
                        detail.copy(
                            chartCandles = marketRepository.patchCandlesWithTradingViewQuote(
                                candles = detail.chartCandles,
                                quote = quote,
                                bucketDurationMs = detail.selectedTimeframe.bucketDurationMs
                            ),
                            dailyCandles = marketRepository.patchCandlesWithTradingViewQuote(
                                candles = detail.dailyCandles,
                                quote = quote,
                                bucketDurationMs = ChartTimeframe.M6.bucketDurationMs
                            )
                        )
                    } else detail

                    state.copy(
                        snapshots = updatedSnapshots,
                        activeDetail = updatedDetail
                    )
                }
                scheduleLiveTechnicalRecompute(asset, tickPrice = quote.lastPrice)
            }
        }
    }

    /**
     * Recomputes full TechnicalEngine indicators + 6-stage CandlestickProjectionPipeline in the
     * background on live ticks (throttled to ~1.2s, or immediate on >= 0.08% price move) so live
     * candlestick patterns, RSI/EMA/ADX, and 5 Ghost Candles stay synchronized without UI jank.
     */
    private fun scheduleLiveTechnicalRecompute(
        asset: ResolvedAsset,
        tickPrice: Double? = null,
        force: Boolean = false
    ) {
        val now = System.currentTimeMillis()
        val sameSymbol = lastLiveRecomputeSymbol.equals(asset.tvSymbol, ignoreCase = true)
        val priceMovePct = if (sameSymbol && tickPrice != null && lastLiveRecomputePrice > 0.0) {
            kotlin.math.abs(tickPrice - lastLiveRecomputePrice) / lastLiveRecomputePrice * 100.0
        } else {
            100.0
        }
        val elapsed = now - lastLiveRecomputeMillis
        val dynamicThrottleMs = AppWideTrafficAndLagSelfHealer.profileFlow.value.liveTechThrottleMs.coerceIn(480L, 2_200L)
        if (!force && sameSymbol && elapsed < dynamicThrottleMs && priceMovePct < 0.015) return
        if (!force && liveTechnicalRecomputeJob?.isActive == true && elapsed < (dynamicThrottleMs * 2L)) return

        val detailSnapshot = _uiState.value.activeDetail ?: return
        if (!detailSnapshot.asset.tvSymbol.equals(asset.tvSymbol, ignoreCase = true)) return
        val candlesForCalc = detailSnapshot.chartCandles.takeIf { it.size >= 15 } ?: detailSnapshot.dailyCandles
        if (candlesForCalc.size < 10) return

        val strategyMode = _uiState.value.strategyMode
        val language = _uiState.value.language
        val newsSentiment = computeNewsSentimentScore(detailSnapshot.assetNews)
        val liveTickPrice = tickPrice ?: candlesForCalc.lastOrNull()?.close ?: return
        lastLiveRecomputeMillis = now
        lastLiveRecomputePrice = liveTickPrice
        lastLiveRecomputeSymbol = asset.tvSymbol

        liveTechnicalRecomputeJob?.cancel()
        liveTechnicalRecomputeJob = viewModelScope.launch(Dispatchers.Default) {
            try {
                val freshAnalysis = TechnicalEngine.analyzeTechnicals(
                    symbol = asset.symbol,
                    candles = candlesForCalc,
                    mode = strategyMode,
                    category = asset.category,
                    language = language,
                    newsSentimentScore = newsSentiment
                ) ?: return@launch

                val stockCacheKey = "${asset.tvSymbol}_${strategyMode.name}_${language.code}"
                analyzedStockCache[stockCacheKey] = System.currentTimeMillis() to freshAnalysis
                val nowTechLog = System.currentTimeMillis()
                if (nowTechLog - lastTechRecomputeLogMillis >= 15_000L) {
                    lastTechRecomputeLogMillis = nowTechLog
                    AppExecutionLogBus.log(
                        category = ProcessLogCategory.TECHNICAL,
                        severity = ProcessLogSeverity.INFO,
                        algorithmName = "TechnicalEngine19",
                        stageFlow = "LiveTick -> 19Indicators -> CandleProjection",
                        message = "Rekalkulasi ${asset.symbol}: skor ${freshAnalysis.totalScore}/100 (${freshAnalysis.decisionLabel})."
                    )
                }

                _uiState.update { state ->
                    val cur = state.activeDetail
                    if (cur != null && cur.asset.tvSymbol.equals(asset.tvSymbol, ignoreCase = true)) {
                        val liveSnap = state.snapshots[asset.tvSymbol]
                        val mergedAnalysis = if (liveSnap != null && liveSnap.lastPrice > 0.0) {
                            freshAnalysis.copy(
                                lastPrice = liveSnap.lastPrice,
                                priceChangePercent = liveSnap.changePercent
                            )
                        } else {
                            freshAnalysis
                        }
                        state.copy(
                            activeDetail = cur.copy(analysis = mergedAnalysis),
                            lastAnalyzedResult = mergedAnalysis
                        )
                    } else {
                        state
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppExecutionLogBus.log(
                    category = ProcessLogCategory.TECHNICAL,
                    severity = ProcessLogSeverity.WARN,
                    algorithmName = "TechnicalEngine19",
                    stageFlow = "LiveRecompute",
                    message = "Rekalkulasi ${asset.symbol} ditunda aman: ${e.message ?: e::class.java.simpleName}"
                )
            }
        }
    }

    private fun startLiveCountdownLoop() {
        countdownLoopJob?.cancel()
        countdownLoopJob = viewModelScope.launch {
            while (true) {
                delay(1_000L)
                if (!isAppForegrounded || !_uiState.value.isLiveEnabled) continue
                val next = _countdownSeconds.value - 1
                if (next <= 0) {
                    _countdownSeconds.value = 15
                    refreshAllMarkets(silent = true)
                } else {
                    _countdownSeconds.value = next
                }
            }
        }
    }

    fun toggleLive() {
        val next = !_uiState.value.isLiveEnabled
        preferencesStore.saveLiveEnabled(next)
        _countdownSeconds.value = 15
        _uiState.update { it.copy(isLiveEnabled = next) }
        if (next) {
            startGlobalMarketsRealtimeStream()
        } else {
            globalMarketsStreamJob?.cancel()
            globalMarketsFlushJob?.cancel()
            pendingGlobalQuotes.clear()
        }
    }

    fun toggleStrategyMode() {
        val nextMode = if (_uiState.value.strategyMode == StrategyMode.TRADING) {
            StrategyMode.INVESTING
        } else {
            StrategyMode.TRADING
        }
        preferencesStore.saveStrategyMode(nextMode)
        _uiState.update { it.copy(strategyMode = nextMode) }
        triggerAutoCloudBackupSilently(reason = "ToggleStrategyMode")

        val active = _uiState.value.activeDetail ?: return
        val lang = _uiState.value.language
        val cacheKey = buildAiCacheKey(active.asset.tvSymbol, nextMode, lang)

        backgroundEngineJob?.cancel()
        backgroundEngineJob = viewModelScope.launch {
            val newsSentiment = computeNewsSentimentScore(active.assetNews)
            val recalc = if (active.dailyCandles.isNotEmpty()) {
                val roomHit = analysisCacheRepo.getCachedIfValid(
                    tvSymbol = active.asset.tvSymbol,
                    mode = nextMode,
                    language = lang,
                    candles = active.dailyCandles,
                    newsSentimentScore = newsSentiment
                )
                roomHit?.second ?: withContext(Dispatchers.Default) {
                    TechnicalEngine.analyzeTechnicals(
                        symbol = active.asset.symbol,
                        candles = active.dailyCandles,
                        mode = nextMode,
                        category = active.asset.category,
                        language = lang,
                        newsSentimentScore = newsSentiment
                    )
                }?.also { computed ->
                    analyzedStockCache[cacheKey] = System.currentTimeMillis() to computed
                    viewModelScope.launch(Dispatchers.IO) {
                        analysisCacheRepo.put(
                            tvSymbol = active.asset.tvSymbol,
                            mode = nextMode,
                            language = lang,
                            candles = active.dailyCandles,
                            newsSentimentScore = newsSentiment,
                            result = computed
                        )
                    }
                }
            } else active.analysis

            // Hydrate cached AI synthesis for the switched strategy mode without firing unsolicited API calls
            val memCached = aiSynthesisCache[cacheKey]
            val diskCached = if (memCached == null) aiCacheStore.loadAssetSynthesisWithMeta(cacheKey) else null
            if (diskCached != null) {
                aiSynthesisCache[cacheKey] = diskCached.savedAtMillis to diskCached.synthesis
            }
            val resolvedSynthesis = memCached?.second ?: diskCached?.synthesis
            val resolvedTime = formatClockTime(memCached?.first ?: diskCached?.savedAtMillis ?: 0L)

            _uiState.update { state ->
                val detail = state.activeDetail ?: return@update state
                if (detail.asset.tvSymbol != active.asset.tvSymbol) return@update state
                state.copy(
                    activeDetail = detail.copy(
                        analysis = recalc,
                        aiSynthesis = if (resolvedSynthesis != null) AiSynthesisUiState.Success(resolvedSynthesis) else AiSynthesisUiState.Idle,
                        aiSynthesisFromCache = resolvedSynthesis != null,
                        aiSynthesisUpdatedAt = resolvedTime
                    ),
                    lastAnalyzedResult = recalc ?: state.lastAnalyzedResult
                )
            }
        }
    }

    fun toggleLanguage() {
        val nextLang = if (_uiState.value.language == AppLanguage.ID) AppLanguage.EN else AppLanguage.ID
        preferencesStore.saveLanguage(nextLang)
        val previousDetail = _uiState.value.activeDetail
        val hadActiveAiSynthesis = previousDetail?.aiSynthesis is AiSynthesisUiState.Success
        _uiState.update { it.copy(language = nextLang) }
        triggerAutoCloudBackupSilently(reason = "ToggleLanguage")

        // Immediately recalculate active detail's Smart Summary in the new language and auto-translate AI synthesis if already active
        previousDetail?.let { active ->
            val currentMode = _uiState.value.strategyMode
            val nextAiKey = buildAiCacheKey(active.asset.tvSymbol, currentMode, nextLang)
            val nextValKey = buildValidationCacheKey(active.asset.symbol, _uiState.value.currency, nextLang)
            val memAi = aiSynthesisCache[nextAiKey]
            val memVal = aiValidationCache[nextValKey]?.copy(fromCache = true)
                ?: buildLocalReadyValidation(nextLang)

            backgroundEngineJob?.cancel()
            backgroundEngineJob = viewModelScope.launch {
                val newsSentiment = computeNewsSentimentScore(active.assetNews)
                val localizedAnalysis = if (active.dailyCandles.isNotEmpty()) {
                    val roomHit = analysisCacheRepo.getCachedIfValid(
                        tvSymbol = active.asset.tvSymbol,
                        mode = currentMode,
                        language = nextLang,
                        candles = active.dailyCandles,
                        newsSentimentScore = newsSentiment
                    )
                    roomHit?.second ?: withContext(Dispatchers.Default) {
                        TechnicalEngine.analyzeTechnicals(
                            symbol = active.asset.symbol,
                            candles = active.dailyCandles,
                            mode = currentMode,
                            category = active.asset.category,
                            language = nextLang,
                            newsSentimentScore = newsSentiment
                        )
                    }?.also { computed ->
                        analyzedStockCache[nextAiKey] = System.currentTimeMillis() to computed
                        viewModelScope.launch(Dispatchers.IO) {
                            analysisCacheRepo.put(
                                tvSymbol = active.asset.tvSymbol,
                                mode = currentMode,
                                language = nextLang,
                                candles = active.dailyCandles,
                                newsSentimentScore = newsSentiment,
                                result = computed
                            )
                        }
                    }
                } else active.analysis

                val diskAi = if (memAi == null) aiCacheStore.loadAssetSynthesisWithMeta(nextAiKey) else null
                if (diskAi != null) {
                    aiSynthesisCache[nextAiKey] = diskAi.savedAtMillis to diskAi.synthesis
                }
                val diskVal = aiCacheStore.loadAssetValidation(nextValKey)
                if (diskVal != null) {
                    aiValidationCache[nextValKey] = diskVal
                }
                val resolvedAi = memAi?.second ?: diskAi?.synthesis
                val resolvedAiTime = memAi?.first ?: diskAi?.savedAtMillis ?: 0L

                _uiState.update { state ->
                    val detail = state.activeDetail ?: return@update state
                    if (detail.asset.tvSymbol != active.asset.tvSymbol) return@update state
                    state.copy(
                        activeDetail = detail.copy(
                            analysis = localizedAnalysis,
                            aiSynthesis = if (resolvedAi != null) AiSynthesisUiState.Success(resolvedAi) else AiSynthesisUiState.Idle,
                            aiSynthesisFromCache = resolvedAi != null,
                            aiSynthesisUpdatedAt = formatClockTime(resolvedAiTime),
                            aiValidation = diskVal ?: memVal
                        ),
                        lastAnalyzedResult = localizedAnalysis ?: state.lastAnalyzedResult
                    )
                }

                // If user already opened AI Smart Summary and switched language without cache in target language,
                // automatically synthesize in the new language so Smart Summary never stays untranslated.
                if (resolvedAi == null && hadActiveAiSynthesis && localizedAnalysis != null) {
                    runAiSynthesis(active.asset, localizedAnalysis, forceRefresh = true)
                }
            }
        }

        viewModelScope.launch {
            val cachedRebalance = aiCacheStore.loadRebalanceAdvice(nextLang.code)
            _uiState.update {
                it.copy(
                    rebalanceAiState = if (cachedRebalance != null) {
                        RebalanceAiUiState.Success(
                            advice = cachedRebalance.advice,
                            signature = cachedRebalance.signature,
                            fromCache = true,
                            updatedAt = formatClockTime(cachedRebalance.savedAtMillis)
                        )
                    } else {
                        RebalanceAiUiState.Idle
                    }
                )
            }

            val cachedSentiment = aiCacheStore.loadDashboardSentiment(nextLang.code)
            if (cachedSentiment != null) {
                lastSentimentFetchMillis = cachedSentiment.updatedAtMillis
                lastSentimentLang = nextLang
                _uiState.update { it.copy(sentimentState = MarketSentimentUiState.Success(cachedSentiment)) }
            } else {
                refreshMarketSentiment(force = false)
            }

            val headlines = marketRepository.fetchLatestHeadlines(nextLang)
            if (headlines.isNotEmpty()) {
                _uiState.update { it.copy(headlines = headlines) }
            }
            _uiState.value.activeDetail?.let { active ->
                loadAssetNews(active.asset, nextLang)
            }
        }
    }

    fun toggleCurrency() {
        val nextCurrency = if (_uiState.value.currency == DisplayCurrency.USD) DisplayCurrency.IDR else DisplayCurrency.USD
        preferencesStore.saveCurrency(nextCurrency)
        _uiState.update { it.copy(currency = nextCurrency) }
        triggerAutoCloudBackupSilently(reason = "ToggleCurrency")
    }

    fun setThemeMode(mode: AppThemeMode) {
        preferencesStore.saveThemeMode(mode)
        _uiState.update { it.copy(themeMode = mode) }
        triggerAutoCloudBackupSilently(reason = "SetThemeMode")
    }

    fun setLiquidGlassMode(mode: com.example.ui.theme.LiquidGlassMode) {
        preferencesStore.saveLiquidGlassMode(mode)
        _uiState.update { it.copy(liquidGlassMode = mode) }
    }

    fun setLiquidGlassRefraction(enabled: Boolean) {
        preferencesStore.saveLiquidGlassRefraction(enabled)
        _uiState.update { it.copy(liquidGlassRefraction = enabled) }
    }

    fun setReduceTransparency(enabled: Boolean) {
        preferencesStore.saveReduceTransparency(enabled)
        _uiState.update { it.copy(reduceTransparency = enabled) }
    }

    fun setCategoryFilter(filter: MarketCategoryFilter) {
        preferencesStore.saveSelectedFilter(filter)
        _uiState.update { it.copy(selectedFilter = filter) }
        val assetsForFilter = getFilteredMarketAssets(filter)
        ensurePortfolioAssetsLoaded(assetsForFilter)
        startGlobalMarketsRealtimeStream()
    }

    fun selectNewsTopic(topic: NewsTopic) {
        _uiState.update { it.copy(selectedNewsTopic = topic) }
        if (topic != NewsTopic.ALL) {
            val matchingCount = _uiState.value.headlines.count { it.topic == topic }
            if (matchingCount < 3) {
                fetchMoreHeadlinesForTopic(topic)
            }
        }
    }

    fun setNewsSortOrder(order: NewsSortOrder) {
        _uiState.update { it.copy(newsSortOrder = order) }
    }

    fun refreshSelectedNewsTopic() {
        fetchMoreHeadlinesForTopic(_uiState.value.selectedNewsTopic)
    }

    private fun fetchMoreHeadlinesForTopic(topic: NewsTopic) {
        val lang = _uiState.value.language
        topicNewsJob?.cancel()
        topicNewsJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoadingTopicNews = true) }
            try {
                val fresh = marketRepository.fetchHeadlinesForTopic(topic, lang)
                if (fresh.isNotEmpty()) {
                    _uiState.update { state ->
                        val seen = LinkedHashSet<String>()
                        val merged = (fresh + state.headlines)
                            .filter { it.title.isNotBlank() && seen.add(it.title.lowercase()) }
                            .sortedByDescending { it.publishedEpochSec }
                            .take(36)
                        state.copy(headlines = merged, isLoadingTopicNews = false)
                    }
                } else {
                    _uiState.update { it.copy(isLoadingTopicNews = false) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _uiState.update { it.copy(isLoadingTopicNews = false) }
            }
        }
    }

    fun refreshAllMarkets(silent: Boolean = false) {
        viewModelScope.launch {
            if (!silent) {
                _countdownSeconds.value = 15
                _uiState.update { it.copy(isRefreshing = true) }
            }
            try {
                // 1. Live USD/IDR rate
                val liveRate = marketRepository.fetchUsdToIdrRate()
                if (liveRate != null) {
                    preferencesStore.saveUsdToIdrRate(liveRate)
                    if (liveRate > 1_000.0) {
                        AutonomousLearningBrainEngine.latestUsdIdrRate = liveRate
                    }
                    _uiState.update { it.copy(usdToIdrRate = liveRate, isUsdIdrLive = true) }
                }

                // 2. Refresh default markets + active filter assets + tracked snapshots
                val filterAssets = getFilteredMarketAssets(_uiState.value.selectedFilter)
                val trackedAssets = (defaultAssets + filterAssets + _uiState.value.snapshots.values.map { it.asset })
                    .distinctBy { it.tvSymbol }
                val batch = marketRepository.fetchMarketBatch(trackedAssets)
                if (batch.isNotEmpty()) {
                    val nowMergeMs = System.currentTimeMillis()
                    _uiState.update { state ->
                        val merged = state.snapshots.toMutableMap()
                        val activeDetailSym = state.activeDetail?.asset?.tvSymbol?.uppercase()
                        for ((tvSym, incoming) in batch) {
                            val existing = merged[tvSym]
                            val canonical = tvSym.uppercase()
                            val wsAgeMs = nowMergeMs - (lastWsTickBySymbol[canonical] ?: 0L)
                            val preserveLiveTv = existing != null &&
                                existing.dataSource == "TRADINGVIEW" &&
                                existing.lastPrice > 0.0 &&
                                (wsAgeMs < 35_000L || canonical == activeDetailSym)
                            merged[tvSym] = if (preserveLiveTv && existing != null) {
                                // Refresh historical candles & multi-point sparkline from batch if richer,
                                // while keeping the exact live TradingView price anchored at the end!
                                val incomingLast = incoming.dailyCandles.lastOrNull()
                                val mergedCandles = if (incomingLast != null && incoming.dailyCandles.size > existing.dailyCandles.size) {
                                    incoming.dailyCandles.dropLast(1) + incomingLast.copy(
                                        close = existing.lastPrice,
                                        high = maxOf(incomingLast.high, existing.lastPrice),
                                        low = minOf(incomingLast.low, existing.lastPrice)
                                    )
                                } else {
                                    existing.dailyCandles
                                }
                                val incomingSpark = incoming.effectiveSparklinePrices()
                                val existingSpark = existing.sparklineCloses
                                val mergedSpark = if (
                                    incomingSpark.size > existingSpark.size ||
                                    (existingSpark.distinct().size < 3 && incomingSpark.distinct().size >= 2)
                                ) {
                                    if (incomingSpark.size >= 2) incomingSpark.dropLast(1) + existing.lastPrice else incomingSpark
                                } else {
                                    existingSpark
                                }
                                existing.copy(
                                    dailyCandles = mergedCandles,
                                    sparklineCloses = mergedSpark
                                )
                            } else {
                                val existingSpark = existing?.effectiveSparklinePrices().orEmpty()
                                val incomingSpark = incoming.effectiveSparklinePrices()
                                val preservedSpark = if (
                                    existingSpark.size > incomingSpark.size &&
                                    existingSpark.size >= 4 &&
                                    existingSpark.distinct().size >= 2 &&
                                    incoming.lastPrice > 0.0
                                ) {
                                    existingSpark.dropLast(1) + incoming.lastPrice
                                } else {
                                    incomingSpark.ifEmpty { incoming.sparklineCloses }
                                }
                                val existingLast = existing?.dailyCandles?.lastOrNull()
                                val preservedCandles = if (
                                    existing != null && existingLast != null && existing.dailyCandles.size > incoming.dailyCandles.size
                                ) {
                                    existing.dailyCandles.dropLast(1) + existingLast.copy(
                                        close = incoming.lastPrice,
                                        high = maxOf(existingLast.high, incoming.lastPrice),
                                        low = minOf(existingLast.low, incoming.lastPrice)
                                    )
                                } else {
                                    incoming.dailyCandles
                                }
                                incoming.copy(
                                    sparklineCloses = preservedSpark,
                                    dailyCandles = preservedCandles
                                )
                            }
                        }
                        state.copy(snapshots = merged)
                    }
                }

                // 3. Refresh clean today's global market & gold headlines
                val headlines = marketRepository.fetchLatestHeadlines(_uiState.value.language)
                if (headlines.isNotEmpty()) {
                    _uiState.update { it.copy(headlines = headlines) }
                }

                if (!silent || batch.isNotEmpty()) {
                    AppExecutionLogBus.log(
                        category = ProcessLogCategory.MARKET_DATA,
                        severity = ProcessLogSeverity.INFO,
                        algorithmName = "MarketBatchSync",
                        stageFlow = "TradingView/Yahoo -> RoomCache -> Headlines",
                        message = "Sinkronisasi ${batch.size} aset pasar & ${headlines.size} berita global${if (silent) " (latar)" else ""}."
                    )
                }

                // 4. Auto-sync Federal Reserve (FOMC) & live Exchange period schedules
                viewModelScope.launch {
                    marketRepository.syncFedAndExchangeSchedules(force = !silent)
                }

                // 4b. Keep Antam & Digital Gold pricing fresh automatically
                if (!silent || goldSummary.value.positions.isNotEmpty()) {
                    refreshAntamGoldPrice()
                }

                // 4c. Synchronized anti-spam Smart Signal Notification Gate (foreground + WorkManager share same store)
                val nowSignalSweepMs = System.currentTimeMillis()
                val shouldCheckSignals = !silent || (nowSignalSweepMs - lastSmartSignalSweepMillis) >= 5L * 60L * 1000L
                val sweepSnapshots = _uiState.value.snapshots.values.toList()
                if (shouldCheckSignals && sweepSnapshots.isNotEmpty()) {
                    lastSmartSignalSweepMillis = nowSignalSweepMs
                    val sweepLang = _uiState.value.language
                    val sweepMode = _uiState.value.strategyMode
                    viewModelScope.launch(Dispatchers.Default) {
                        val prioritizedSymbols = holdingsSummary.value.holdings
                            .map { it.entity.tvSymbol }
                            .toSet()
                        val emitted = TradeSignalNotificationGate.evaluateAndNotifyFromSnapshots(
                            context = getApplication(),
                            snapshots = sweepSnapshots,
                            prioritizedTvSymbols = prioritizedSymbols,
                            language = sweepLang,
                            mode = sweepMode,
                            nowMillis = System.currentTimeMillis()
                        )
                        if (emitted.isNotEmpty()) {
                            AppExecutionLogBus.log(
                                category = ProcessLogCategory.MARKET_DATA,
                                severity = ProcessLogSeverity.INFO,
                                algorithmName = "SmartSignalNotificationGate",
                                stageFlow = "UnifiedTimingEngine -> AntiSpamGate -> Notification",
                                message = "Notifikasi aksi hari ini terkirim untuk: ${emitted.joinToString { "${it.symbol} (${it.direction})" }}."
                            )
                        }
                    }
                }

                // 5. Auto-populate AI Market Sentiment in background if not yet persisted in DataStore
                if (!silent && _uiState.value.sentimentState !is MarketSentimentUiState.Success) {
                    refreshMarketSentiment(force = false)
                }

                // 6. Continuous Autonomous ML Learning (90s cooldown + 2s startup grace, always off main thread)
                val nowLearnMs = System.currentTimeMillis()
                val learnCooldownOk = (nowLearnMs - lastAutonomousLearnMillis) >= 90_000L
                if (learnCooldownOk && deferredLearningJob?.isActive != true && !_liveLearningState.value.isTraining) {
                    deferredLearningJob = viewModelScope.launch(Dispatchers.IO) {
                        if (lastAutonomousLearnMillis == 0L) delay(6_000L)
                        // Run instant on-device ML calibration without firing competing cold-start Gemini calls
                        executeAutonomousLearningCycle(
                            allowCloudDistillation = false,
                            enrichMissingCandles = false
                        )
                        CacheOffloadScheduler.checkAndEnqueueIfOverLimit(
                            context = getApplication(),
                            reason = CacheOffloadWorker.REASON_INTENSIVE_ANALYSIS
                        )
                    }
                }

                // 7. Lightweight Hybrid Macro & Catalyst Background Cycle (auto-refreshes if empty or stale > 5m)
                val gemmaSnap = GemmaBackgroundEngine.stateFlow.value
                val isGemmaStale = gemmaSnap.cyclesCompleted == 0 ||
                    (System.currentTimeMillis() - gemmaSnap.lastUpdatedEpochMs) >= 5 * 60_000L
                if (gemmaSnap.enabled && (!silent || isGemmaStale)) {
                    runGemmaBackgroundNow(forceRun = false)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Keep existing cached Room / live snapshots intact
            } finally {
                if (!silent) {
                    _uiState.update { it.copy(isRefreshing = false) }
                }
            }
        }
    }

    fun refreshMarketSchedules() {
        viewModelScope.launch {
            try {
                marketRepository.syncFedAndExchangeSchedules(force = true)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Keep cached schedule intact on transient network failure
            }
        }
    }

    fun refreshMarketSentiment(force: Boolean = false) {
        val lang = _uiState.value.language
        sentimentJob?.cancel()
        sentimentJob = viewModelScope.launch(Dispatchers.IO) {
            if (!force) {
                val now = System.currentTimeMillis()
                val currentReport = (_uiState.value.sentimentState as? MarketSentimentUiState.Success)?.report
                val memTtl = if (currentReport?.usedCloudAi == true) AiResponseCacheStore.SENTIMENT_TTL_MS else 4 * 60_000L
                val isMemValid = currentReport != null &&
                    lastSentimentLang == lang &&
                    (now - lastSentimentFetchMillis) < memTtl
                if (isMemValid) return@launch

                val cached = aiCacheStore.loadDashboardSentiment(lang.code)
                if (cached != null) {
                    val diskTtl = if (cached.usedCloudAi) AiResponseCacheStore.SENTIMENT_TTL_MS else 4 * 60_000L
                    if ((now - cached.updatedAtMillis) < diskTtl) {
                        lastSentimentFetchMillis = cached.updatedAtMillis
                        lastSentimentLang = lang
                        _uiState.update { it.copy(sentimentState = MarketSentimentUiState.Success(cached)) }
                        return@launch
                    }
                }
            }

            val sentimentSteps = AiProcessingTemplates.marketSentimentSteps(lang)
            val sentimentStartedAt = System.currentTimeMillis()
            _uiState.update {
                it.copy(
                    sentimentState = MarketSentimentUiState.Loading(
                        AiProcessingTemplates.build(
                            taskKind = AiProcessingTaskKind.MARKET_SENTIMENT,
                            steps = sentimentSteps,
                            stepIndex = 0,
                            activeEngineLabel = if (lang == AppLanguage.ID) "Feed Bursa Live" else "Live Market Feed",
                            startedAtMillis = sentimentStartedAt
                        )
                    )
                )
            }
            val currentState = _uiState.value
            val mergedSnapshots = cachedSnapshots.value + currentState.snapshots
            val majorIndices = listOf("SPX", "NDX", "IHSG").mapNotNull { sym ->
                SymbolResolver.POPULAR_ASSETS_INDEX.firstOrNull { it.symbol == sym }?.let { asset ->
                    asset to mergedSnapshots[asset.tvSymbol]
                }
            }
            val headlines = currentState.headlines.ifEmpty {
                runCatching { marketRepository.fetchLatestHeadlines(lang) }.getOrDefault(emptyList())
            }

            val report = try {
                val result = geminiAiService.analyzeDashboardSentiment(
                    headlines = headlines,
                    indexSnapshots = majorIndices,
                    language = lang,
                    allSnapshots = mergedSnapshots,
                    onProgress = { prog ->
                        _uiState.update { state ->
                            if (state.sentimentState is MarketSentimentUiState.Loading) {
                                state.copy(sentimentState = MarketSentimentUiState.Loading(prog))
                            } else state
                        }
                    }
                )
                result.getOrNull() ?: geminiAiService.generateAlgorithmicSentimentReport(
                    headlines = headlines,
                    indexSnapshots = majorIndices,
                    language = lang,
                    allSnapshots = mergedSnapshots
                )
            } catch (tce: kotlinx.coroutines.TimeoutCancellationException) {
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                geminiAiService.generateAlgorithmicSentimentReport(
                    headlines = headlines,
                    indexSnapshots = majorIndices,
                    language = lang,
                    allSnapshots = mergedSnapshots
                )
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                geminiAiService.generateAlgorithmicSentimentReport(
                    headlines = headlines,
                    indexSnapshots = majorIndices,
                    language = lang,
                    allSnapshots = mergedSnapshots
                )
            }

            lastSentimentFetchMillis = System.currentTimeMillis()
            lastSentimentLang = lang
            aiCacheStore.saveDashboardSentiment(lang.code, report)
            _uiState.update { it.copy(sentimentState = MarketSentimentUiState.Success(report)) }

            val benchmarkPair = majorIndices.firstOrNull { it.second != null && (it.second?.lastPrice ?: 0.0) > 0.0 }
            if (benchmarkPair != null) {
                val (benchAsset, benchSnap) = benchmarkPair
                val price = benchSnap?.lastPrice ?: 0.0
                val newsScore = computeNewsSentimentScore(headlines)
                val benchFeatures = AutonomousQuantSwarmEngine.extractRealMlFeatures(
                    symbol = benchAsset.symbol,
                    snapshot = benchSnap,
                    headlines = headlines,
                    kalmanVelPctOverride = benchSnap?.changePercent?.coerceIn(-5.0, 5.0),
                    rsi14Override = report.overallScore.toDouble().coerceIn(20.0, 80.0),
                    newsSentimentOverride = newsScore
                )
                recordAppWideLearningSignal(
                    sourceType = "DASHBOARD_SENTIMENT",
                    targetSymbol = benchAsset.symbol,
                    intentLabel = "MARKET_SENTIMENT",
                    summaryText = report.summary,
                    predictedBullishProb = (report.overallScore / 100.0).coerceIn(0.12, 0.88),
                    entryPrice = price,
                    featureVector = benchFeatures
                )
            }
        }
    }

    fun ensurePortfolioAssetsLoaded(assets: List<ResolvedAsset>, includeHistory: Boolean = false) {
        val currentSnaps = _uiState.value.snapshots
        val missing = assets.filter { asset ->
            val snap = currentSnaps[asset.tvSymbol]
            snap == null || (includeHistory && snap.dailyCandles.size < 5)
        }.distinctBy { it.tvSymbol }
        if (missing.isEmpty()) return
        viewModelScope.launch {
            try {
                val batch = marketRepository.fetchMarketBatch(missing, includeDailyHistory = includeHistory)
                if (batch.isNotEmpty()) {
                    _uiState.update { state ->
                        val merged = state.snapshots.toMutableMap()
                        merged.putAll(batch)
                        state.copy(snapshots = merged)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Retain cached snapshots on transient network failure
            }
        }
    }

    fun onSearchQueryChanged(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        searchJob?.cancel()
        if (query.isBlank()) {
            _uiState.update { it.copy(isSearching = false, searchResults = emptyList()) }
            return
        }
        searchJob = viewModelScope.launch {
            _uiState.update { it.copy(isSearching = true) }
            delay(250L)
            val results = SymbolResolver.searchAvailableAssets(query)
            _uiState.update { it.copy(isSearching = false, searchResults = results) }
        }
    }

    fun clearSearch() {
        searchJob?.cancel()
        _uiState.update { it.copy(searchQuery = "", isSearching = false, searchResults = emptyList()) }
    }

    fun selectAsset(rawAsset: ResolvedAsset) {
        clearSearch()
        val asset = if (
            rawAsset.symbol.isBlank() ||
            rawAsset.tvSymbol.isBlank() ||
            rawAsset.dataSymbol.isBlank()
        ) {
            SymbolResolver.resolveAssetSymbol(
                rawAsset.tvSymbol.ifBlank { rawAsset.symbol }.ifBlank { rawAsset.dataSymbol }.ifBlank { "AAPL" }
            )
        } else {
            rawAsset
        }
        val seq = assetRequestSeq.incrementAndGet()
        timeframeJob?.cancel()
        timesFmAiJob?.cancel()
        val symbolKey = asset.symbol.uppercase()
        com.example.domain.AutonomousLearningBrainEngine.recordObservedAssetPriority(
            symbol = symbolKey,
            userEngaged = true
        )
        val tvKey = asset.tvSymbol.uppercase()
        val currentMode = _uiState.value.strategyMode
        val currentLang = _uiState.value.language
        val preferredTf = _uiState.value.preferredChartTimeframe
        val cacheKey = buildAiCacheKey(asset.tvSymbol, currentMode, currentLang)
        val validationKey = buildValidationCacheKey(asset.symbol, _uiState.value.currency, currentLang)

        val memCachedAi = aiSynthesisCache[cacheKey]
        val memCachedValidation = aiValidationCache[validationKey]?.copy(fromCache = true)
            ?: buildLocalReadyValidation(currentLang)
        val memCachedAnalysis = analyzedStockCache[cacheKey]

        // Check persistent in-memory candle & analysis cache (kept until user explicitly clicks Refresh)
        val cachedCandleEntry = candleMemoryCache[symbolKey]
        val hasSavedDailyCandles = cachedCandleEntry != null && cachedCandleEntry.second.size >= 15

        val tfCacheKey = "${tvKey}_${preferredTf.name}"
        val cachedTfEntry = timeframeCandleCache[tfCacheKey]
        val hasSavedTfCandles = cachedTfEntry != null && cachedTfEntry.second.size >= 2

        val liveSnapMap = _uiState.value.snapshots
        val cachedSnapMap = cachedSnapshots.value
        val existingSnap = liveSnapMap[asset.tvSymbol]
            ?: liveSnapMap.entries.firstOrNull {
                it.key.equals(asset.tvSymbol, ignoreCase = true) ||
                    it.value.asset.symbol.equals(asset.symbol, ignoreCase = true)
            }?.value
            ?: cachedSnapMap[asset.tvSymbol]
            ?: cachedSnapMap.entries.firstOrNull {
                it.key.equals(asset.tvSymbol, ignoreCase = true) ||
                    it.value.asset.symbol.equals(asset.symbol, ignoreCase = true)
            }?.value
        val savedDaily = cachedCandleEntry?.second?.takeIf { it.size >= 15 }
        val savedTf = cachedTfEntry?.second?.takeIf { it.size >= 2 }
        val initialDaily = when {
            savedDaily != null -> savedDaily
            existingSnap != null && existingSnap.dailyCandles.size >= 15 -> existingSnap.dailyCandles
            else -> emptyList()
        }
        val initialChartCandles = when {
            savedTf != null -> savedTf
            preferredTf == ChartTimeframe.M6 -> initialDaily
            else -> emptyList()
        }

        val hasInstantCachedAnalysis = memCachedAnalysis != null && initialDaily.size >= 15
        val techSteps = AiProcessingTemplates.technicalCalculationSteps(asset.symbol, currentLang)

        // Clear stale analysis when switching stocks so previous asset numbers NEVER leak onto the new stock
        _uiState.update {
            it.copy(
                selectedAssetTvSymbol = asset.tvSymbol,
                activeDetail = AssetDetailState(
                    asset = asset,
                    selectedTimeframe = preferredTf,
                    isTradingViewExpanded = false, // STRICT RULE: NEVER auto-load TradingView!
                    isLoadingChart = initialChartCandles.isEmpty(),
                    isCalculating = !hasInstantCachedAnalysis,
                    isRefreshingDetail = false,
                    chartCandles = initialChartCandles,
                    dailyCandles = initialDaily,
                    analysis = memCachedAnalysis?.second,
                    analysisFromCache = hasInstantCachedAnalysis,
                    analysisUpdatedAt = formatClockTime(memCachedAnalysis?.first ?: cachedCandleEntry?.first ?: 0L),
                    calculationProgress = if (!hasInstantCachedAnalysis) {
                        AiProcessingTemplates.build(
                            taskKind = AiProcessingTaskKind.TECHNICAL_CALCULATION,
                            steps = techSteps,
                            stepIndex = 0,
                            activeEngineLabel = if (currentLang == AppLanguage.ID) "Cek Cache Lokal" else "Checking Local Cache"
                        )
                    } else null,
                    aiSynthesis = if (memCachedAi != null) AiSynthesisUiState.Success(memCachedAi.second) else AiSynthesisUiState.Idle,
                    aiSynthesisFromCache = memCachedAi != null,
                    aiSynthesisUpdatedAt = formatClockTime(memCachedAi?.first ?: 0L),
                    aiValidation = memCachedValidation,
                    isRefreshingValidation = false,
                    assetNews = emptyList(),
                    isLoadingNews = true
                )
            )
        }

        // 0. Start direct millisecond-latency TradingView WebSocket + fast scanner stream for this asset
        startActiveAssetRealtimeStream(asset)

        // 1. Hydrate persistent AI Synthesis & Validation from DataStore (0 Gemini API calls!)
        hydratePersistentAiForAsset(asset, currentMode, currentLang)

        // 2. Load news for this specific asset
        loadAssetNews(asset, currentLang)

        // 3. If this stock was already analyzed and cached in memory, return immediately — 0 network refresh for daily analysis,
        //    while still hydrating/fetching true intraday bars whenever preferredTf is intraday (1D / 1W / 1M).
        if (hasInstantCachedAnalysis) {
            detailJob?.cancel()
            backgroundEngineJob?.cancel()
            val tfIsFresh = cachedTfEntry != null &&
                (System.currentTimeMillis() - cachedTfEntry.first) < CANDLE_CACHE_TTL_MS &&
                savedTf != null
            if (initialChartCandles.isEmpty() || (preferredTf.isIntraday && !tfIsFresh)) {
                backgroundEngineJob = viewModelScope.launch {
                    try {
                        val roomTf = if (initialChartCandles.isNotEmpty()) {
                            initialChartCandles
                        } else {
                            marketRepository.getCachedCandles(asset.tvSymbol, preferredTf)
                        }
                        if (seq != assetRequestSeq.get()) return@launch
                        val resolvedChart = if (preferredTf.isIntraday) {
                            roomTf
                        } else {
                            roomTf.ifEmpty { initialDaily }
                        }
                        if (resolvedChart.isNotEmpty()) {
                            timeframeCandleCache[tfCacheKey] = (cachedTfEntry?.first ?: 0L) to resolvedChart
                        }
                        _uiState.update { state ->
                            val detail = state.activeDetail ?: return@update state
                            if (detail.asset.tvSymbol != asset.tvSymbol) return@update state
                            state.copy(
                                activeDetail = detail.copy(
                                    isLoadingChart = preferredTf.isIntraday && resolvedChart.isEmpty(),
                                    chartCandles = resolvedChart
                                )
                            )
                        }
                        if ((preferredTf.isIntraday && !tfIsFresh) || resolvedChart.isEmpty()) {
                            applyTimeframeSelection(preferredTf, persistToDataStore = false)
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        _uiState.update { state ->
                            val detail = state.activeDetail ?: return@update state
                            if (detail.asset.tvSymbol != asset.tvSymbol) return@update state
                            state.copy(activeDetail = detail.copy(isLoadingChart = false))
                        }
                    }
                }
            }
            return
        }

        // 4. Check Room persisted candles from previous analyses (survives app restarts!) before fetching network
        detailJob?.cancel()
        backgroundEngineJob?.cancel()
        backgroundEngineJob = viewModelScope.launch {
            try {
                val persistedDaily = initialDaily.ifEmpty {
                    marketRepository.getCachedCandles(asset.tvSymbol, timeframe = null)
                }
                if (seq != assetRequestSeq.get()) return@launch

                if (persistedDaily.size >= 15) {
                    val roomTf = initialChartCandles.ifEmpty {
                        marketRepository.getCachedCandles(asset.tvSymbol, timeframe = preferredTf)
                    }
                    val persistedTf = if (preferredTf.isIntraday) {
                        roomTf
                    } else {
                        roomTf.ifEmpty { persistedDaily }
                    }

                    val activeNewsScore = computeNewsSentimentScore(_uiState.value.activeDetail?.assetNews.orEmpty())
                    val cachedRoomHit = analysisCacheRepo.getCachedIfValid(
                        tvSymbol = asset.tvSymbol,
                        mode = currentMode,
                        language = currentLang,
                        candles = persistedDaily,
                        newsSentimentScore = activeNewsScore
                    )
                    val computed = cachedRoomHit?.second ?: withContext(Dispatchers.Default) {
                        TechnicalEngine.analyzeTechnicals(
                            symbol = asset.symbol,
                            candles = persistedDaily,
                            mode = currentMode,
                            category = asset.category,
                            language = currentLang,
                            newsSentimentScore = activeNewsScore
                        )
                    }
                    if (seq != assetRequestSeq.get()) return@launch
                    val savedTs = cachedRoomHit?.first
                        ?: existingSnap?.lastUpdatedMillis?.takeIf { it > 0L }
                        ?: System.currentTimeMillis()
                    candleMemoryCache[symbolKey] = savedTs to persistedDaily
                    if (persistedTf.isNotEmpty()) {
                        timeframeCandleCache[tfCacheKey] = (cachedTfEntry?.first ?: 0L) to persistedTf
                    }
                    if (computed != null) {
                        analyzedStockCache[cacheKey] = savedTs to computed
                        if (cachedRoomHit == null) {
                            viewModelScope.launch(Dispatchers.IO) {
                                runCatching {
                                    analysisCacheRepo.put(
                                        tvSymbol = asset.tvSymbol,
                                        mode = currentMode,
                                        language = currentLang,
                                        candles = persistedDaily,
                                        newsSentimentScore = activeNewsScore,
                                        result = computed,
                                        computedAtMillis = savedTs
                                    )
                                }
                            }
                        }
                        recordAppWideLearningSignal(
                            sourceType = "ASSET_TECHNICAL",
                            targetSymbol = asset.symbol,
                            intentLabel = computed.decision.name,
                            summaryText = "${asset.symbol} ${computed.decisionLabel} (${computed.totalScore}/100)",
                            predictedBullishProb = (computed.totalScore / 100.0).coerceIn(0.10, 0.90),
                            entryPrice = existingSnap?.lastPrice?.takeIf { it > 0.0 } ?: computed.lastPrice,
                            featureVector = buildFeatureVectorFromAnalysis(computed, activeNewsScore ?: 0.0, persistedDaily)
                        )
                    }
                    _uiState.update { state ->
                        val detail = state.activeDetail ?: return@update state
                        if (detail.asset.tvSymbol != asset.tvSymbol) return@update state
                        state.copy(
                            activeDetail = detail.copy(
                                isLoadingChart = preferredTf.isIntraday && persistedTf.isEmpty(),
                                isCalculating = false,
                                chartCandles = persistedTf,
                                dailyCandles = persistedDaily,
                                analysis = computed,
                                analysisFromCache = true,
                                analysisUpdatedAt = formatClockTime(savedTs),
                                calculationProgress = null
                            ),
                            lastAnalyzedResult = computed ?: state.lastAnalyzedResult
                        )
                    }
                    if (preferredTf.isIntraday) {
                        applyTimeframeSelection(preferredTf, persistToDataStore = false)
                    }
                    return@launch
                }

                // 5. Brand-new stock with no persisted cache yet -> fetch live candles & compute once, then cache!
                loadAssetDetailData(
                    asset = asset,
                    timeframe = preferredTf,
                    triggerManualAi = false,
                    isPullRefresh = false,
                    requestSeq = seq
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { state ->
                    val detail = state.activeDetail ?: return@update state
                    if (detail.asset.tvSymbol != asset.tvSymbol) return@update state
                    state.copy(
                        activeDetail = detail.copy(
                            isLoadingChart = false,
                            isCalculating = false,
                            errorMessage = e.message ?: "Gagal memuat data aset."
                        )
                    )
                }
            }
        }
    }

    /**
     * Triggered when user taps the Refresh button inside Smart Summary or performs Pull-to-Refresh.
     * Invalidates the cached analysis & candles for this stock, fetches fresh exchange candles,
     * recalculates technicals & candlestick forecast, and runs a fresh AI synthesis.
     */
    fun refreshActiveDetail() {
        val current = _uiState.value.activeDetail ?: return
        val seq = assetRequestSeq.incrementAndGet()
        val lang = _uiState.value.language
        val mode = _uiState.value.strategyMode
        val cacheKey = buildAiCacheKey(current.asset.tvSymbol, mode, lang)
        analyzedStockCache.remove(cacheKey)
        candleMemoryCache.remove(current.asset.symbol.uppercase())
        timeframeCandleCache.remove("${current.asset.tvSymbol.uppercase()}_${current.selectedTimeframe.name}")
        _uiState.update { state ->
            val detail = state.activeDetail ?: return@update state
            state.copy(
                activeDetail = detail.copy(
                    isRefreshingDetail = true,
                    analysisFromCache = false
                )
            )
        }
        loadAssetDetailData(
            asset = current.asset,
            timeframe = current.selectedTimeframe,
            triggerManualAi = true,
            isPullRefresh = true,
            requestSeq = seq
        )
        loadAssetNews(current.asset, lang)
    }

    fun closeAssetDetail() {
        realtimeAssetStreamJob?.cancel()
        liveTechnicalRecomputeJob?.cancel()
        detailJob?.cancel()
        timeframeJob?.cancel()
        assetNewsJob?.cancel()
        aiSynthesisJob?.cancel()
        timesFmAiJob?.cancel()
        backgroundEngineJob?.cancel()
        _uiState.update { it.copy(activeDetail = null) }
    }

    fun setCandlestickStyle(isCandlestick: Boolean) {
        userOverrodeStyleThisSession = true
        preferencesStore.saveCandlestickStyle(isCandlestick)
        _uiState.update { it.copy(isCandlestickStyle = isCandlestick) }
        viewModelScope.launch(NonCancellable) {
            chartDataStore.saveCandlestickStyle(isCandlestick)
        }
    }

    fun selectPortfolioChartRange(range: PortfolioChartRange) {
        userOverrodePortfolioRangeThisSession = true
        _uiState.update { it.copy(portfolioChartRange = range) }
        viewModelScope.launch(NonCancellable) {
            chartDataStore.savePortfolioChartRange(range)
        }
    }

    fun selectChartTimeframe(timeframe: ChartTimeframe) {
        userOverrodeTimeframeThisSession = true
        applyTimeframeSelection(timeframe, persistToDataStore = true)
    }

    private fun sliceCandlesForTimeframe(daily: List<Candle>, timeframe: ChartTimeframe): List<Candle> {
        if (daily.isEmpty()) return emptyList()
        val limit = when (timeframe) {
            ChartTimeframe.D1 -> 14
            ChartTimeframe.W1 -> 7
            ChartTimeframe.M1 -> 22
            ChartTimeframe.M6 -> 120
            ChartTimeframe.Y1 -> 252
            ChartTimeframe.ALL -> Int.MAX_VALUE
        }
        return daily.takeLast(limit)
    }

    private fun applyTimeframeSelection(
        timeframe: ChartTimeframe,
        persistToDataStore: Boolean
    ) {
        if (persistToDataStore) {
            preferencesStore.saveChartTimeframe(timeframe)
            viewModelScope.launch(NonCancellable) {
                chartDataStore.saveChartTimeframe(timeframe)
            }
        }
        val current = _uiState.value.activeDetail
        if (current == null) {
            _uiState.update { it.copy(preferredChartTimeframe = timeframe) }
            return
        }

        val tfReqSeq = timeframeRequestSeq.incrementAndGet()
        val tfCacheKey = "${current.asset.tvSymbol.uppercase()}_${timeframe.name}"
        val cachedEntry = timeframeCandleCache[tfCacheKey]
        val cleanedDaily = OhlcvDataGuard.canonicalizeWindow(current.dailyCandles)
            .filter { it.open.isFinite() && it.high.isFinite() && it.low.isFinite() && it.close.isFinite() && it.close > 0.0 }
        val slicedDaily = sliceCandlesForTimeframe(cleanedDaily, timeframe)
        val cachedValid = cachedEntry?.second
            ?.filter { it.open.isFinite() && it.high.isFinite() && it.low.isFinite() && it.close.isFinite() && it.close > 0.0 }
            ?.takeIf { it.isNotEmpty() }
        val warmCandles = cachedValid ?: if (!timeframe.isIntraday) {
            slicedDaily.takeIf { it.isNotEmpty() }
        } else {
            null
        }
        val isCacheFresh = cachedEntry != null &&
            (System.currentTimeMillis() - cachedEntry.first) < CANDLE_CACHE_TTL_MS &&
            cachedValid != null

        _uiState.update { state ->
            val detail = state.activeDetail ?: return@update state.copy(preferredChartTimeframe = timeframe)
            state.copy(
                preferredChartTimeframe = timeframe,
                activeDetail = detail.copy(
                    selectedTimeframe = timeframe,
                    isLoadingChart = warmCandles == null,
                    chartCandles = warmCandles ?: if (!timeframe.isIntraday) detail.chartCandles else emptyList()
                )
            )
        }

        if (warmCandles != null && warmCandles.size >= 5) {
            scheduleLiveTechnicalRecompute(current.asset, force = true)
        }
        if (isCacheFresh) return

        timeframeJob?.cancel()
        timeframeJob = viewModelScope.launch {
            try {
                val rawCandles = marketRepository.fetchChartCandles(current.asset, timeframe)
                val candles = OhlcvDataGuard.canonicalizeWindow(rawCandles, maxBars = 420)
                    .filter { it.open.isFinite() && it.high.isFinite() && it.low.isFinite() && it.close.isFinite() && it.close > 0.0 }
                if (candles.isNotEmpty()) {
                    timeframeCandleCache[tfCacheKey] = System.currentTimeMillis() to candles
                }
                if (tfReqSeq != timeframeRequestSeq.get()) return@launch
                _uiState.update { state ->
                    val detail = state.activeDetail ?: return@update state
                    if (detail.asset.tvSymbol != current.asset.tvSymbol ||
                        detail.selectedTimeframe != timeframe
                    ) {
                        return@update state
                    }
                    val snap = state.snapshots[current.asset.tvSymbol]
                    val livePrice = snap?.lastPrice
                    val safeDetailDaily = OhlcvDataGuard.canonicalizeWindow(detail.dailyCandles)
                        .filter { it.open.isFinite() && it.high.isFinite() && it.low.isFinite() && it.close.isFinite() && it.close > 0.0 }
                    val sourceCandles = candles.ifEmpty { sliceCandlesForTimeframe(safeDetailDaily, timeframe) }.ifEmpty { detail.chartCandles }
                    val last = sourceCandles.lastOrNull()
                    val synced = if (last != null && livePrice != null && livePrice.isFinite() && livePrice > 0.0) {
                        val tickTs = snap.lastUpdatedMillis.takeIf { it > 0L } ?: System.currentTimeMillis()
                        val hasLiveMove = kotlin.math.abs(livePrice - last.close) > last.close * 1e-9
                        if (timeframe.isIntraday && last.timestampMillis > 0L && tickTs >= last.timestampMillis + timeframe.bucketDurationMs && hasLiveMove) {
                            com.example.ui.components.RealTimeCandlestickTickEngine.applyTickToSeries(
                                candles = sourceCandles,
                                tick = com.example.ui.components.RealtimeMarketTick(
                                    price = livePrice,
                                    timestampMillis = tickTs
                                ),
                                bucketDurationMs = timeframe.bucketDurationMs
                            )
                        } else {
                            val patchedLast = last.copy(
                                close = livePrice,
                                high = maxOf(last.high, livePrice),
                                low = if (last.low > 0.0) minOf(last.low, livePrice) else livePrice
                            )
                            sourceCandles.dropLast(1) + patchedLast
                        }
                    } else {
                        sourceCandles
                    }
                    state.copy(
                        activeDetail = detail.copy(
                            isLoadingChart = false,
                            chartCandles = synced
                        )
                    )
                }
                scheduleLiveTechnicalRecompute(current.asset, force = true)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _uiState.update { state ->
                    val detail = state.activeDetail ?: return@update state
                    if (detail.asset.tvSymbol != current.asset.tvSymbol ||
                        detail.selectedTimeframe != timeframe
                    ) {
                        return@update state
                    }
                    state.copy(activeDetail = detail.copy(isLoadingChart = false))
                }
            }
        }
    }

    fun setTradingViewExpanded(expanded: Boolean) {
        _uiState.update { state ->
            val detail = state.activeDetail ?: return@update state
            state.copy(activeDetail = detail.copy(isTradingViewExpanded = expanded))
        }
    }

    fun refreshAiSynthesis() {
        val detail = _uiState.value.activeDetail ?: return
        val analysis = detail.analysis ?: return
        runAiSynthesis(detail.asset, analysis, forceRefresh = true)
    }

    fun refreshActiveAssetNews() {
        val detail = _uiState.value.activeDetail ?: return
        loadAssetNews(detail.asset, _uiState.value.language)
    }

    suspend fun fetchHeadlinePreviewExcerpt(headline: MarketHeadline, symbol: String): String {
        return marketRepository.fetchArticlePreviewExcerpt(headline, symbol)
    }

    suspend fun resolveDirectHeadlineUrl(headline: MarketHeadline): String {
        return marketRepository.resolveDirectArticleUrl(headline.url, headline.source, headline.title)
    }

    suspend fun resolveDirectArticleUrl(url: String): String {
        return marketRepository.resolveDirectArticleUrl(url)
    }

    private fun hydratePersistentAiForAsset(
        asset: ResolvedAsset,
        mode: StrategyMode,
        language: AppLanguage,
        resetWhenMissing: Boolean = false
    ) {
        val cacheKey = buildAiCacheKey(asset.tvSymbol, mode, language)
        val validationKey = buildValidationCacheKey(asset.symbol, _uiState.value.currency, language)

        viewModelScope.launch {
            val diskSynthesis = aiCacheStore.loadAssetSynthesisWithMeta(cacheKey)
            val diskValidation = aiCacheStore.loadAssetValidation(validationKey)

            if (diskSynthesis != null) {
                aiSynthesisCache[cacheKey] = diskSynthesis.savedAtMillis to diskSynthesis.synthesis
            }
            if (diskValidation != null) {
                aiValidationCache[validationKey] = diskValidation
            }

            _uiState.update { state ->
                val detail = state.activeDetail ?: return@update state
                if (detail.asset.tvSymbol != asset.tvSymbol) return@update state
                detail.copy(
                    aiSynthesis = when {
                        diskSynthesis != null -> AiSynthesisUiState.Success(diskSynthesis.synthesis)
                        resetWhenMissing || detail.aiSynthesis is AiSynthesisUiState.Loading -> AiSynthesisUiState.Idle
                        else -> detail.aiSynthesis
                    },
                    aiSynthesisFromCache = diskSynthesis != null,
                    aiSynthesisUpdatedAt = if (diskSynthesis != null) {
                        formatClockTime(diskSynthesis.savedAtMillis)
                    } else if (resetWhenMissing) {
                        ""
                    } else {
                        detail.aiSynthesisUpdatedAt
                    },
                    aiValidation = when {
                        diskValidation != null -> diskValidation
                        resetWhenMissing -> buildLocalReadyValidation(language)
                        else -> detail.aiValidation ?: buildLocalReadyValidation(language)
                    }
                ).let { updated ->
                    state.copy(activeDetail = updated)
                }
            }
        }
    }

    private fun loadAssetNews(asset: ResolvedAsset, language: AppLanguage) {
        assetNewsJob?.cancel()
        assetNewsJob = viewModelScope.launch {
            _uiState.update { state ->
                val detail = state.activeDetail ?: return@update state
                if (detail.asset.tvSymbol != asset.tvSymbol) return@update state
                state.copy(activeDetail = detail.copy(isLoadingNews = true))
            }
            try {
                val news = marketRepository.fetchAssetNews(asset, language)
                val newsScore = computeNewsSentimentScore(news)
                val detailBefore = _uiState.value.activeDetail
                val refreshedWithNews = if (newsScore != null &&
                    detailBefore != null &&
                    detailBefore.asset.tvSymbol == asset.tvSymbol &&
                    detailBefore.dailyCandles.size >= 10
                ) {
                    val mode = _uiState.value.strategyMode
                    val roomHit = analysisCacheRepo.getCachedIfValid(
                        tvSymbol = asset.tvSymbol,
                        mode = mode,
                        language = language,
                        candles = detailBefore.dailyCandles,
                        newsSentimentScore = newsScore
                    )
                    roomHit?.second ?: withContext(Dispatchers.Default) {
                        TechnicalEngine.analyzeTechnicals(
                            symbol = asset.symbol,
                            candles = detailBefore.dailyCandles,
                            mode = mode,
                            category = asset.category,
                            language = language,
                            newsSentimentScore = newsScore
                        )
                    }?.also { computed ->
                        val nowMs = System.currentTimeMillis()
                        analyzedStockCache[buildAiCacheKey(asset.tvSymbol, mode, language)] = nowMs to computed
                        viewModelScope.launch(Dispatchers.IO) {
                            analysisCacheRepo.put(
                                tvSymbol = asset.tvSymbol,
                                mode = mode,
                                language = language,
                                candles = detailBefore.dailyCandles,
                                newsSentimentScore = newsScore,
                                result = computed,
                                computedAtMillis = nowMs
                            )
                        }
                    }
                } else null
                _uiState.update { state ->
                    val detail = state.activeDetail ?: return@update state
                    if (detail.asset.tvSymbol != asset.tvSymbol) return@update state
                    val liveSnap = state.snapshots[asset.tvSymbol]
                    val mergedAnalysis = if (refreshedWithNews != null) {
                        if (liveSnap != null && liveSnap.lastPrice > 0.0) {
                            refreshedWithNews.copy(
                                lastPrice = liveSnap.lastPrice,
                                priceChangePercent = liveSnap.changePercent
                            )
                        } else refreshedWithNews
                    } else detail.analysis
                    state.copy(
                        activeDetail = detail.copy(
                            assetNews = news,
                            isLoadingNews = false,
                            analysis = mergedAnalysis
                        ),
                        lastAnalyzedResult = mergedAnalysis ?: state.lastAnalyzedResult
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _uiState.update { state ->
                    val detail = state.activeDetail ?: return@update state
                    if (detail.asset.tvSymbol != asset.tvSymbol) return@update state
                    state.copy(activeDetail = detail.copy(isLoadingNews = false))
                }
            }
        }
    }

    private fun computeNewsSentimentScore(headlines: List<MarketHeadline>): Double? {
        if (headlines.isEmpty()) return null
        val bullish = headlines.count { it.sentiment == NewsSentiment.BULLISH }
        val bearish = headlines.count { it.sentiment == NewsSentiment.BEARISH }
        val total = headlines.size.coerceAtLeast(1)
        return ((bullish - bearish).toDouble() / total.toDouble()).coerceIn(-1.0, 1.0)
    }

    private fun loadAssetDetailData(
        asset: ResolvedAsset,
        timeframe: ChartTimeframe,
        triggerManualAi: Boolean,
        isPullRefresh: Boolean,
        requestSeq: Long
    ) {
        detailJob?.cancel()
        detailJob = viewModelScope.launch {
            val lang = _uiState.value.language
            val mode = _uiState.value.strategyMode
            val techSteps = AiProcessingTemplates.technicalCalculationSteps(asset.symbol, lang)
            val startedAt = System.currentTimeMillis()
            fun emitCalcProgress(stepIdx: Int, engine: String) {
                _uiState.update { state ->
                    val detail = state.activeDetail ?: return@update state
                    if (detail.asset.tvSymbol != asset.tvSymbol) return@update state
                    state.copy(
                        activeDetail = detail.copy(
                            calculationProgress = AiProcessingTemplates.build(
                                taskKind = AiProcessingTaskKind.TECHNICAL_CALCULATION,
                                steps = techSteps,
                                stepIndex = stepIdx,
                                activeEngineLabel = engine,
                                startedAtMillis = startedAt
                            )
                        )
                    )
                }
            }
            try {
                emitCalcProgress(0, if (lang == AppLanguage.ID) "Bursa Live OHLCV" else "Live OHLCV Feed")
                val snapshotDef = async { marketRepository.fetchAssetSnapshot(asset, includeDailyHistory = true) }
                val candlesDef = async {
                    if (timeframe == ChartTimeframe.M6) emptyList()
                    else marketRepository.fetchChartCandles(asset, timeframe)
                }
                val snapshot = snapshotDef.await()
                val fetchedTfCandles = candlesDef.await()
                if (requestSeq != assetRequestSeq.get()) return@launch

                val chartCandles = if (timeframe == ChartTimeframe.M6) {
                    if (snapshot != null && snapshot.dailyCandles.isNotEmpty()) {
                        snapshot.dailyCandles
                    } else {
                        marketRepository.fetchChartCandles(asset, timeframe).ifEmpty {
                            snapshot?.dailyCandles.orEmpty()
                        }
                    }
                } else {
                    fetchedTfCandles.ifEmpty { snapshot?.dailyCandles.orEmpty() }
                }
                if (requestSeq != assetRequestSeq.get()) return@launch

                if (chartCandles.isNotEmpty()) {
                    timeframeCandleCache["${asset.tvSymbol.uppercase()}_${timeframe.name}"] =
                        System.currentTimeMillis() to chartCandles
                }

                if (snapshot != null) {
                    val daily = snapshot.dailyCandles.ifEmpty { chartCandles }
                    val savedNow = System.currentTimeMillis()
                    if (daily.size >= 5) {
                        candleMemoryCache[asset.symbol.uppercase()] = savedNow to daily
                        timeframeCandleCache["${asset.tvSymbol.uppercase()}_${ChartTimeframe.M6.name}"] =
                            savedNow to daily
                    }
                    emitCalcProgress(1, if (lang == AppLanguage.ID) "Mesin Kuantitatif" else "Quant Engine")
                    // Run O(N) quantitative technical engine strictly in background on Dispatchers.Default
                    val currentLang = _uiState.value.language
                    val activeNewsScore = computeNewsSentimentScore(_uiState.value.activeDetail?.assetNews.orEmpty())
                    val analysis = withContext(Dispatchers.Default) {
                        TechnicalEngine.analyzeTechnicals(
                            symbol = asset.symbol,
                            candles = daily,
                            mode = mode,
                            category = asset.category,
                            language = currentLang,
                            newsSentimentScore = activeNewsScore
                        )
                    }
                    if (requestSeq != assetRequestSeq.get()) return@launch

                    if (analysis != null) {
                        analyzedStockCache[buildAiCacheKey(asset.tvSymbol, mode, currentLang)] = savedNow to analysis
                        AppExecutionLogBus.log(
                            category = ProcessLogCategory.TECHNICAL,
                            severity = ProcessLogSeverity.INFO,
                            algorithmName = "TechnicalEngine19",
                            stageFlow = "OHLCV(${daily.size}) -> 19Modules -> Candle5Stage",
                            message = "Analisis ${asset.symbol}: ${analysis.decisionLabel} (${analysis.totalScore}/100)."
                        )
                        viewModelScope.launch(Dispatchers.IO) {
                            analysisCacheRepo.put(
                                tvSymbol = asset.tvSymbol,
                                mode = mode,
                                language = currentLang,
                                candles = daily,
                                newsSentimentScore = activeNewsScore,
                                result = analysis,
                                computedAtMillis = savedNow
                            )
                        }
                        recordAppWideLearningSignal(
                            sourceType = "ASSET_TECHNICAL",
                            targetSymbol = asset.symbol,
                            intentLabel = analysis.decision.name,
                            summaryText = "${asset.symbol} ${analysis.decisionLabel} (${analysis.totalScore}/100)",
                            predictedBullishProb = (analysis.totalScore / 100.0).coerceIn(0.10, 0.90),
                            entryPrice = snapshot.lastPrice.takeIf { it > 0.0 } ?: analysis.lastPrice,
                            featureVector = buildFeatureVectorFromAnalysis(analysis, activeNewsScore ?: 0.0, daily)
                        )
                        viewModelScope.launch(Dispatchers.IO) {
                            CacheOffloadScheduler.checkAndEnqueueIfOverLimit(
                                context = getApplication(),
                                reason = CacheOffloadWorker.REASON_INTENSIVE_ANALYSIS
                            )
                        }
                    }

                    _uiState.update { state ->
                        val updatedMap = state.snapshots.toMutableMap()
                        updatedMap[asset.tvSymbol] = snapshot
                        val detail = state.activeDetail
                        if (detail != null && detail.asset.tvSymbol == asset.tvSymbol) {
                            // CRITICAL: NEVER overwrite chartCandles if the user switched timeframe while loading!
                            val preserveUserTfCandles = detail.selectedTimeframe != timeframe &&
                                detail.chartCandles.isNotEmpty()
                            state.copy(
                                snapshots = updatedMap,
                                activeDetail = detail.copy(
                                    isLoadingChart = false,
                                    isCalculating = false,
                                    isRefreshingDetail = false,
                                    chartCandles = if (preserveUserTfCandles) detail.chartCandles else chartCandles,
                                    dailyCandles = daily,
                                    analysis = analysis,
                                    analysisFromCache = false,
                                    analysisUpdatedAt = formatClockTime(savedNow),
                                    calculationProgress = null,
                                    errorMessage = null
                                ),
                                lastAnalyzedResult = analysis ?: state.lastAnalyzedResult
                            )
                        } else {
                            state.copy(snapshots = updatedMap)
                        }
                    }
                    // ONLY invoke Gemini AI when the user explicitly tapped Refresh / Pull-to-Refresh
                    if (triggerManualAi && analysis != null) {
                        runAiSynthesis(asset, analysis, forceRefresh = true)
                    }
                } else {
                    _uiState.update { state ->
                        val detail = state.activeDetail
                        if (detail != null && detail.asset.tvSymbol == asset.tvSymbol) {
                            state.copy(
                                activeDetail = detail.copy(
                                    isLoadingChart = false,
                                    isCalculating = false,
                                    isRefreshingDetail = false,
                                    errorMessage = if (_uiState.value.language == AppLanguage.ID) {
                                        "Data pasar real-time untuk ${asset.symbol} belum tersedia dari bursa saat ini."
                                    } else {
                                        "Real-time exchange data for ${asset.symbol} is currently unavailable."
                                    }
                                )
                            )
                        } else state
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (requestSeq != assetRequestSeq.get()) return@launch
                _uiState.update { state ->
                    val detail = state.activeDetail
                    if (detail != null && detail.asset.tvSymbol == asset.tvSymbol) {
                        state.copy(
                            activeDetail = detail.copy(
                                isLoadingChart = false,
                                isCalculating = false,
                                isRefreshingDetail = false,
                                errorMessage = e.localizedMessage ?: if (_uiState.value.language == AppLanguage.ID) {
                                    "Gagal memuat data pasar real-time."
                                } else {
                                    "Failed to load real-time market data."
                                }
                            )
                        )
                    } else state
                }
            } finally {
                if (isPullRefresh && requestSeq == assetRequestSeq.get()) {
                    _uiState.update { state ->
                        val detail = state.activeDetail ?: return@update state
                        state.copy(activeDetail = detail.copy(isRefreshingDetail = false, isCalculating = false))
                    }
                }
            }
        }
    }

    private fun buildAiCacheKey(tvSymbol: String, mode: StrategyMode, lang: AppLanguage): String {
        return "${tvSymbol}_${mode.name}_${lang.code}"
    }

    private fun buildValidationCacheKey(symbol: String, currency: DisplayCurrency, lang: AppLanguage): String {
        return "${symbol.uppercase()}_${currency.name}_${lang.code}"
    }

    private fun buildLocalReadyValidation(language: AppLanguage): AiDataValidation {
        val nowTime = formatClockTime(System.currentTimeMillis())
        return AiDataValidation(
            status = AiValidationStatus.LOCAL_READY,
            note = if (language == AppLanguage.ID) {
                "Perhitungan resmi aktif dari feed harga bursa langsung."
            } else {
                "Quantitative calculation active from live exchange price feed."
            },
            checkedAt = nowTime,
            fromCache = false
        )
    }

    private fun formatClockTime(epochMillis: Long): String {
        if (epochMillis <= 0L) return ""
        return SimpleDateFormat("HH:mm", Locale("id", "ID")).format(Date(epochMillis))
    }

    private fun runAiSynthesis(
        asset: ResolvedAsset,
        analysis: TechnicalAnalysisResult,
        forceRefresh: Boolean = false
    ) {
        val lang = _uiState.value.language
        val currency = _uiState.value.currency
        val cacheKey = buildAiCacheKey(asset.tvSymbol, analysis.mode, lang)
        val validationKey = buildValidationCacheKey(asset.symbol, currency, lang)
        aiSynthesisJob?.cancel()
        aiSynthesisJob = viewModelScope.launch {
            if (!forceRefresh) {
                val now = System.currentTimeMillis()
                val localTtlMs = 4 * 60_000L
                val memEntry = aiSynthesisCache[cacheKey]?.takeIf { (_, syn) ->
                    syn.usedCloudAi
                } ?: aiSynthesisCache[cacheKey]?.takeIf { (ts, _) -> (now - ts) < localTtlMs }
                val diskEntry = if (memEntry == null) {
                    aiCacheStore.loadAssetSynthesisWithMeta(cacheKey)?.takeIf { entry ->
                        entry.synthesis.usedCloudAi || (now - entry.savedAtMillis) < localTtlMs
                    }
                } else null
                val cachedValidation = aiValidationCache[validationKey] ?: aiCacheStore.loadAssetValidation(validationKey)

                if (diskEntry != null) {
                    aiSynthesisCache[cacheKey] = diskEntry.savedAtMillis to diskEntry.synthesis
                }
                if (cachedValidation != null) {
                    aiValidationCache[validationKey] = cachedValidation
                }

                val resolved = memEntry?.second ?: diskEntry?.synthesis
                val savedAt = memEntry?.first ?: diskEntry?.savedAtMillis ?: 0L
                _uiState.update { state ->
                    val detail = state.activeDetail ?: return@update state
                    if (detail.asset.tvSymbol != asset.tvSymbol) return@update state
                    state.copy(
                        activeDetail = detail.copy(
                            aiSynthesis = if (resolved != null) AiSynthesisUiState.Success(resolved) else AiSynthesisUiState.Idle,
                            aiSynthesisFromCache = resolved != null,
                            aiSynthesisUpdatedAt = formatClockTime(savedAt),
                            aiValidation = cachedValidation?.copy(fromCache = true)
                                ?: detail.aiValidation
                                ?: buildLocalReadyValidation(lang)
                        )
                    )
                }
                return@launch
            }

            val synthSteps = AiProcessingTemplates.assetSynthesisSteps(asset.symbol, lang)
            val synthStartedAt = System.currentTimeMillis()
            _uiState.update { state ->
                val detail = state.activeDetail ?: return@update state
                if (detail.asset.tvSymbol != asset.tvSymbol) return@update state
                state.copy(
                    activeDetail = detail.copy(
                        aiSynthesis = AiSynthesisUiState.Loading(
                            AiProcessingTemplates.build(
                                taskKind = AiProcessingTaskKind.ASSET_SYNTHESIS,
                                steps = synthSteps,
                                stepIndex = 0,
                                activeEngineLabel = if (lang == AppLanguage.ID) "Sinkronisasi Data" else "Data Sync",
                                startedAtMillis = synthStartedAt
                            )
                        ),
                        isRefreshingValidation = true
                    )
                )
            }

            val currentNews = _uiState.value.activeDetail?.assetNews
                ?.takeIf { it.isNotEmpty() }
                ?: _uiState.value.headlines.filter { h ->
                    h.title.contains(asset.symbol, ignoreCase = true) ||
                        h.title.contains(asset.displayName.substringBefore(" "), ignoreCase = true)
                }.take(5)

            // Single fast Gemini request returning both AI Synthesis AND Price/Catalyst Validation,
            // guaranteed to overwrite any cloud error with full Algorithmic NLG output.
            // Also plug asset headlines into Stage 3 HMM asynchronously without blocking technical load.
            val mergedSnapshots = cachedSnapshots.value + _uiState.value.snapshots
            val activeDet = _uiState.value.activeDetail
            val detailCandles = activeDet?.dailyCandles?.takeIf { it.isNotEmpty() }
                ?: activeDet?.chartCandles.orEmpty()
            val detailScale = mergedSnapshots[asset.tvSymbol]?.priceScale ?: 100
            val enrichedAnalysis = QuantitativeAiContextBridge.enrichAssetAnalysisWithNewsSentiment(
                analysis = analysis,
                candles = detailCandles,
                headlines = currentNews,
                language = lang,
                priceScale = detailScale
            )
            if (enrichedAnalysis.candlestickForecast != analysis.candlestickForecast) {
                _uiState.update { state ->
                    val detail = state.activeDetail ?: return@update state
                    if (detail.asset.tvSymbol != asset.tvSymbol) return@update state
                    state.copy(activeDetail = detail.copy(analysis = enrichedAnalysis))
                }
            }

            val resolvedSynthesis: AiAssetSynthesis = try {
                val result = geminiAiService.synthesizeAssetAnalysis(
                    asset = asset,
                    analysis = enrichedAnalysis,
                    recentHeadlines = currentNews,
                    language = lang,
                    snapshots = mergedSnapshots,
                    onProgress = { prog ->
                        _uiState.update { state ->
                            val detail = state.activeDetail ?: return@update state
                            if (detail.asset.tvSymbol != asset.tvSymbol || detail.aiSynthesis !is AiSynthesisUiState.Loading) {
                                return@update state
                            }
                            state.copy(
                                activeDetail = detail.copy(
                                    aiSynthesis = AiSynthesisUiState.Loading(prog)
                                )
                            )
                        }
                    }
                )
                result.getOrNull() ?: geminiAiService.generateAlgorithmicAssetSynthesis(
                    asset = asset,
                    analysis = enrichedAnalysis,
                    recentHeadlines = currentNews,
                    language = lang,
                    snapshots = mergedSnapshots
                )
            } catch (tce: kotlinx.coroutines.TimeoutCancellationException) {
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                geminiAiService.generateAlgorithmicAssetSynthesis(
                    asset = asset,
                    analysis = enrichedAnalysis,
                    recentHeadlines = currentNews,
                    language = lang,
                    snapshots = mergedSnapshots
                )
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                geminiAiService.generateAlgorithmicAssetSynthesis(
                    asset = asset,
                    analysis = enrichedAnalysis,
                    recentHeadlines = currentNews,
                    language = lang,
                    snapshots = mergedSnapshots
                )
            }

            val nowMillis = System.currentTimeMillis()
            if (aiSynthesisCache.size >= 60) {
                val oldestKey = aiSynthesisCache.entries.minByOrNull { it.value.first }?.key
                if (oldestKey != null) aiSynthesisCache.remove(oldestKey)
            }
            aiSynthesisCache[cacheKey] = nowMillis to resolvedSynthesis
            aiCacheStore.saveAssetSynthesis(cacheKey, resolvedSynthesis, nowMillis)

            val valStatus = if (resolvedSynthesis.validationStatus.equals("ANOMALY_WARNING", ignoreCase = true)) {
                AiValidationStatus.ANOMALY_WARNING
            } else {
                AiValidationStatus.VERIFIED
            }
            val valNote = resolvedSynthesis.validationNote.ifBlank {
                if (lang == AppLanguage.ID) "Harga pasar ${asset.symbol} tervalidasi konsisten dengan data bursa."
                else "${asset.symbol} market feed validated against live exchange data."
            }
            val freshValidation = AiDataValidation(
                status = valStatus,
                note = valNote,
                checkedAt = formatClockTime(nowMillis),
                fromCache = false
            )
            aiValidationCache[validationKey] = freshValidation
            aiCacheStore.saveAssetValidation(validationKey, freshValidation)

            _uiState.update { state ->
                val detail = state.activeDetail ?: return@update state
                if (detail.asset.tvSymbol != asset.tvSymbol) return@update state
                state.copy(
                    activeDetail = detail.copy(
                        aiSynthesis = AiSynthesisUiState.Success(resolvedSynthesis),
                        aiSynthesisFromCache = false,
                        aiSynthesisUpdatedAt = formatClockTime(nowMillis),
                        aiValidation = freshValidation,
                        isRefreshingValidation = false
                    )
                )
            }

            val synthPrice = mergedSnapshots[asset.tvSymbol]?.lastPrice?.takeIf { it > 0.0 } ?: enrichedAnalysis.lastPrice
            val newsScoreSynth = computeNewsSentimentScore(currentNews) ?: 0.0
            val synthProb = (
                (enrichedAnalysis.candlestickForecast?.bullishProbabilityPct ?: enrichedAnalysis.totalScore) / 100.0
            ).coerceIn(0.10, 0.90)
            recordAppWideLearningSignal(
                sourceType = "ASSET_SYNTHESIS",
                targetSymbol = asset.symbol,
                intentLabel = enrichedAnalysis.decision.name,
                summaryText = resolvedSynthesis.headlineVerdict.ifBlank { enrichedAnalysis.decisionLabel },
                predictedBullishProb = synthProb,
                entryPrice = synthPrice,
                featureVector = buildFeatureVectorFromAnalysis(enrichedAnalysis, newsScoreSynth, detailCandles)
            )
        }
    }

    fun analyzeTimesFmRiskWithGemini(forecast: com.example.domain.candlestick.TimesFmForecastResponse) {
        val currentDetail = _uiState.value.activeDetail ?: return
        val asset = currentDetail.asset
        val lang = _uiState.value.language
        timesFmAiJob?.cancel()
        timesFmAiJob = viewModelScope.launch {
            _uiState.update { state ->
                val detail = state.activeDetail ?: return@update state
                if (detail.asset.tvSymbol != asset.tvSymbol) return@update state
                state.copy(
                    activeDetail = detail.copy(
                        timesFmAiRiskState = com.example.ui.components.TimesFmAiRiskUiState.Loading(asset.symbol)
                    )
                )
            }
            val result = try {
                geminiAiService.analyzeTimesFmQuantileScenario(
                    asset = asset,
                    forecast = forecast,
                    language = lang
                )
            } catch (tce: kotlinx.coroutines.TimeoutCancellationException) {
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                Result.failure(
                    IllegalStateException(
                        if (lang == AppLanguage.ID) {
                            "Permintaan Gemini AI timeout. Cek koneksi lalu coba lagi."
                        } else {
                            "Gemini AI request timed out. Check connection and retry."
                        }
                    )
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                Result.failure(t)
            }
            _uiState.update { state ->
                val detail = state.activeDetail ?: return@update state
                if (detail.asset.tvSymbol != asset.tvSymbol) return@update state
                val nextUiState = result.fold(
                    onSuccess = { ai ->
                        com.example.ui.components.TimesFmAiRiskUiState.Success(
                            horizonDays = ai.horizonDays,
                            narrative = ai.narrative,
                            engineLabel = ai.engineLabel,
                            usedCloudAi = ai.usedCloudAi
                        )
                    },
                    onFailure = { err ->
                        val fallbackMsg = if (lang == AppLanguage.ID) {
                            "Analisis Gemini AI belum tersedia saat ini. Cek koneksi lalu coba lagi."
                        } else {
                            "Gemini AI analysis is currently unavailable. Check connection and retry."
                        }
                        com.example.ui.components.TimesFmAiRiskUiState.Error(
                            err.message?.takeIf { it.isNotBlank() } ?: fallbackMsg
                        )
                    }
                )
                state.copy(activeDetail = detail.copy(timesFmAiRiskState = nextUiState))
            }
        }
    }

    fun onResearchQueryChanged(query: String) {
        _uiState.update { it.copy(researchQuery = query) }
    }

    /**
     * Triggered when the user clicks a breaking news item in Berita Terkini and selects
     * "Analisis Berita di Riset AI". Summarizes the headline & context cleanly into Research.
     */
    fun analyzeHeadlineInResearch(headline: MarketHeadline) {
        val lang = _uiState.value.language
        val symPart = headline.relatedSymbol.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
        val prompt = if (lang == AppLanguage.ID) {
            "Ringkas dan analisis berita terkini$symPart: \"${headline.title}\""
        } else {
            "Summarize and analyze this breaking news$symPart: \"${headline.title}\""
        }
        lastFocusedHeadline = headline
        executeResearchPipeline(
            rawQuestion = prompt,
            focusedHeadline = headline,
            depthOverride = null,
            feedbackCritique = null,
            previousAnswer = null,
            revisionCount = 0
        )
    }

    fun submitResearchQuestion(questionOverride: String? = null) {
        val rawQ = (questionOverride ?: _uiState.value.researchQuery).trim()
        if (rawQ.isBlank()) return
        lastFocusedHeadline = null
        executeResearchPipeline(
            rawQuestion = rawQ,
            focusedHeadline = null,
            depthOverride = null,
            feedbackCritique = null,
            previousAnswer = null,
            revisionCount = 0
        )
    }

    fun submitResearchFeedback(
        isHelpful: Boolean,
        critiqueCode: String? = null,
        customNote: String? = null
    ) {
        val success = _uiState.value.researchState as? ResearchUiState.Success ?: return
        val lang = _uiState.value.language
        val question = success.questionAsked.ifBlank { _uiState.value.researchQuery }
        val cleanCustomNote = customNote?.trim()?.takeIf { it.isNotBlank() }
        val effectiveCritiqueText = listOfNotNull(
            critiqueCode?.let { code ->
                com.example.domain.MlFeedbackCritique.entries.firstOrNull { it.code == code }
                    ?.let { if (lang == AppLanguage.ID) it.labelId else it.labelEn }
            },
            cleanCustomNote
        ).joinToString(" • ").ifBlank {
            if (lang == AppLanguage.ID) "Sesuaikan agar lebih tepat dengan pertanyaan" else "Adjust to better fit the question"
        }

        // 1. Update online weights synchronously in memory (sub-millisecond) so revision uses fresh weights & typed note immediately
        val touchedTokens = AdaptiveMlLearningEngine.applyUserFeedbackUpdate(
            query = question,
            predictedIntent = success.predictedIntent,
            chosenDepth = success.chosenDepth,
            isHelpful = isHelpful,
            critiqueCode = critiqueCode,
            customNote = cleanCustomNote
        )
        val updatedMl = AdaptiveMlLearningEngine.getCalibrationSnapshot()

        // 2. Dismiss popup & reflect calibration immediately on frame 1
        _uiState.update { state ->
            val cur = state.researchState as? ResearchUiState.Success
            state.copy(
                mlCalibration = updatedMl,
                researchState = if (cur != null) {
                    cur.copy(
                        awaitingFeedback = false,
                        feedbackGivenHelpful = if (isHelpful) true else null
                    )
                } else state.researchState
            )
        }

        // 3. Persist updated weights & feedback episode (including customNote) to Room asynchronously (zero UI blocking)
        viewModelScope.launch(Dispatchers.IO) {
            mlPersistenceManager.persistFeedbackOutcomeOnly(
                episodeId = success.episodeId,
                touchedTokens = touchedTokens,
                isHelpful = isHelpful,
                critiqueCode = critiqueCode,
                customNote = cleanCustomNote
            )
        }

        // 4. If user requested adjustment, re-develop immediately incorporating customNote into AI thinking
        if (!isHelpful) {
            val currentDepth = runCatching {
                AlgorithmicNlgWriter.ResponseDepthProfile.valueOf(success.chosenDepth)
            }.getOrDefault(AlgorithmicNlgWriter.ResponseDepthProfile.BALANCED)
            val nextDepth = AdaptiveMlLearningEngine.recommendDepthAfterCritique(currentDepth, critiqueCode, cleanCustomNote)
            executeResearchPipeline(
                rawQuestion = question,
                focusedHeadline = lastFocusedHeadline,
                depthOverride = nextDepth,
                feedbackCritique = effectiveCritiqueText,
                previousAnswer = success.text,
                revisionCount = success.revisionCount + 1,
                critiqueCode = critiqueCode,
                customNote = cleanCustomNote,
                reuseCachedContext = true
            )
        }
    }

    fun dismissResearchFeedbackPrompt() {
        _uiState.update { state ->
            val cur = state.researchState as? ResearchUiState.Success ?: return@update state
            state.copy(researchState = cur.copy(awaitingFeedback = false))
        }
    }

    private fun executeResearchPipeline(
        rawQuestion: String,
        focusedHeadline: MarketHeadline?,
        depthOverride: AlgorithmicNlgWriter.ResponseDepthProfile?,
        feedbackCritique: String?,
        previousAnswer: String?,
        revisionCount: Int,
        critiqueCode: String? = null,
        customNote: String? = null,
        reuseCachedContext: Boolean = false
    ) {
        val lang = _uiState.value.language
        val question = com.example.domain.MetaAlgorithmEngine.sanitizeVoiceOrTextQuery(rawQuestion)
        if (question.isBlank()) return
        researchJob?.cancel()
        val steps = AiProcessingTemplates.liveResearchSteps(lang)
        val startedAt = System.currentTimeMillis()
        val initialSnapshots = cachedSnapshots.value + _uiState.value.snapshots
        val queryScope = AlgorithmicNlgWriter.classifyResearchQuery(question, initialSnapshots)
        val isFinanceQuery = queryScope == AlgorithmicNlgWriter.ResearchQueryScope.FINANCE_MARKET || focusedHeadline != null
        val isMethodologyQuery = queryScope == AlgorithmicNlgWriter.ResearchQueryScope.METHODOLOGY_OR_CALCULATION
        val mlPrediction = AdaptiveMlLearningEngine.predictIntentAndDepth(question)
        val resolvedDepth = depthOverride ?: AlgorithmicNlgWriter.inferResponseDepthProfile(
            question = question,
            angle = com.example.domain.LocalNewsDigestEngine.detectQuestionAngle(question),
            depthOverride = runCatching {
                if (mlPrediction.confidence >= 0.72) {
                    AlgorithmicNlgWriter.ResponseDepthProfile.valueOf(mlPrediction.predictedDepth)
                } else null
            }.getOrNull()
        )
        val episodeId = mlPersistenceManager.newEpisodeId()

        // Fast-path: canonical semantic cache hit ensures instant (<5ms) & identical answers across phrasing variations
        val canonicalSig = if (revisionCount == 0 && feedbackCritique == null) {
            ResearchNlpAndGroundingEngine.buildCanonicalSignature(
                question = question,
                snapshots = initialSnapshots,
                focusedHeadline = focusedHeadline,
                language = lang,
                depthOverride = resolvedDepth,
                critiqueCode = critiqueCode,
                customNote = customNote
            )
        } else null
        val instantCached = canonicalSig?.let { ResearchNlpAndGroundingEngine.getCachedReport(it.key) }
        if (instantCached != null) {
            val matchedSym = focusedHeadline?.relatedSymbol?.takeIf { it.isNotBlank() }
                ?: AlgorithmicNlgWriter.findExampleSnapshotForQuery(question, initialSnapshots)?.asset?.symbol
                ?: "SPX"
            val snap = initialSnapshots.values.firstOrNull { it.asset.symbol.equals(matchedSym, true) }
            val feat = if (snap != null) {
                AutonomousQuantSwarmEngine.extractRealMlFeatures(
                    symbol = matchedSym,
                    snapshot = snap,
                    headlines = _uiState.value.headlines,
                    newsSentimentOverride = QuantitativeAiContextBridge.computeNewsSentimentScore(_uiState.value.headlines)
                )
            } else DoubleArray(AdaptiveMlLearningEngine.FEATURE_DIM)
            val prob = AdaptiveMlLearningEngine.predictMarketBullishProb(feat)
            viewModelScope.launch(Dispatchers.IO) {
                mlPersistenceManager.recordResearchEpisode(
                    episodeId = episodeId,
                    targetSymbol = matchedSym,
                    intentLabel = mlPrediction.predictedIntent,
                    depthLabel = resolvedDepth.name,
                    queryText = question,
                    predictedBullishProb = prob,
                    entryPrice = snap?.lastPrice ?: 0.0,
                    featureVector = feat
                )
            }
            _uiState.update {
                it.copy(
                    researchQuery = question,
                    researchState = ResearchUiState.Success(
                        text = instantCached.text,
                        sources = instantCached.sources,
                        usedCloudAi = instantCached.usedCloudAi,
                        engineLabel = instantCached.engineLabel,
                        fallbackReason = null,
                        episodeId = episodeId,
                        questionAsked = question,
                        predictedIntent = mlPrediction.predictedIntent,
                        chosenDepth = resolvedDepth.name,
                        awaitingFeedback = isFinanceQuery || isMethodologyQuery,
                        feedbackGivenHelpful = null,
                        revisionCount = 0
                    )
                )
            }
            return
        }

        fun emitResearchProgress(
            stepIdx: Int,
            engine: String,
            actionOverride: String? = null,
            sourceOverride: String? = null,
            calcOverride: String? = null
        ) {
            _uiState.update { state ->
                if (state.researchState is ResearchUiState.Loading || state.researchState is ResearchUiState.Idle) {
                    state.copy(
                        researchState = ResearchUiState.Loading(
                            AiProcessingTemplates.build(
                                taskKind = AiProcessingTaskKind.LIVE_RESEARCH,
                                steps = steps,
                                stepIndex = stepIdx,
                                activeEngineLabel = engine,
                                actionOverride = actionOverride,
                                dataSourceOverride = sourceOverride,
                                calculationOverride = calcOverride,
                                startedAtMillis = startedAt
                            )
                        )
                    )
                } else state
            }
        }

        _uiState.update {
            it.copy(
                researchQuery = question,
                researchState = ResearchUiState.Loading(
                    AiProcessingTemplates.build(
                        taskKind = AiProcessingTaskKind.LIVE_RESEARCH,
                        steps = steps,
                        stepIndex = if (isFinanceQuery) 0 else 2,
                        activeEngineLabel = when {
                            revisionCount > 0 -> if (lang == AppLanguage.ID) "Menyesuaikan Jawaban (#$revisionCount)" else "Refining Answer (#$revisionCount)"
                            isMethodologyQuery -> if (lang == AppLanguage.ID) "Arsitektur & Rumus Live" else "Live Math & Architecture"
                            !isFinanceQuery -> if (lang == AppLanguage.ID) "Asisten Percakapan" else "Conversational Assistant"
                            else -> if (lang == AppLanguage.ID) "Analisis Berita & Pasar" else "Live News & Market"
                        },
                        actionOverride = when {
                            revisionCount > 0 -> if (lang == AppLanguage.ID) "Menyesuaikan fokus & kedalaman jawaban dari masukan Anda" else "Adjusting answer focus & depth from your feedback"
                            isMethodologyQuery -> if (lang == AppLanguage.ID) "Menyiapkan status AI live, rumus & contoh hitungan saham" else "Loading live AI status, formulas & worked stock example"
                            !isFinanceQuery -> if (lang == AppLanguage.ID) "Menyiapkan respons wajar yang ramah & terarah" else "Preparing a natural, helpful reply"
                            else -> null
                        },
                        dataSourceOverride = when {
                            isMethodologyQuery -> if (lang == AppLanguage.ID) "Spesifikasi AI & Data Saham Live" else "AI Specs & Live Stock Data"
                            !isFinanceQuery -> if (lang == AppLanguage.ID) "Asisten Riset Trade Pulse" else "Trade Pulse Research Assistant"
                            else -> null
                        },
                        calculationOverride = if (isMethodologyQuery) {
                            "Google Search Grounding, Filter Kalman 1D, Ornstein-Uhlenbeck, VPIN Order-Flow, Bayesian Posterior, Walk-Forward"
                        } else null,
                        startedAtMillis = startedAt
                    )
                )
            )
        }

        researchJob = viewModelScope.launch {
            val cachedHeadlines = _uiState.value.headlines
            val effectiveSnapshots = LinkedHashMap<String, MarketAssetSnapshot>().apply {
                putAll(cachedSnapshots.value)
                putAll(_uiState.value.snapshots)
            }
            var liveNews: List<MarketHeadline> = emptyList()
            var liveMarketContext = ""
            try {
                val combinedQueryAndNote = if (!customNote.isNullOrBlank()) "$question $customNote" else question
                if (reuseCachedContext && lastResearchSnapshots.isNotEmpty()) {
                    // Instant reuse of cached context, while also resolving any new ticker/asset typed in customNote
                    effectiveSnapshots.putAll(lastResearchSnapshots)
                    if (!customNote.isNullOrBlank()) {
                        val notePlan = extractResearchSearchPlan(combinedQueryAndNote, lang)
                        val noteMissingTargets = notePlan.targetAssets
                            .filter { target ->
                                effectiveSnapshots.values.none {
                                    it.asset.symbol.equals(target.symbol, ignoreCase = true) && it.lastPrice > 0.0
                                }
                            }
                            .take(2)
                        if (noteMissingTargets.isNotEmpty()) {
                            val fetchedNoteSnaps = withTimeoutOrNull(1_400L) {
                                coroutineScope {
                                    noteMissingTargets.map { target ->
                                        async(Dispatchers.IO) {
                                            runCatching {
                                                marketRepository.fetchAssetSnapshot(asset = target, includeDailyHistory = true)
                                            }.getOrNull()
                                        }
                                    }.awaitAll().filterNotNull()
                                }
                            }.orEmpty()
                            fetchedNoteSnaps.forEach { snap ->
                                if (snap.lastPrice > 0.0) {
                                    effectiveSnapshots[snap.asset.tvSymbol] = snap
                                }
                            }
                        }
                    }
                    liveNews = lastResearchHeadlines.ifEmpty { cachedHeadlines.take(4) }
                    liveMarketContext = lastResearchMarketContext.ifBlank {
                        if (isFinanceQuery || isMethodologyQuery) buildLiveMarketContextSummary() else ""
                    }
                } else if (isFinanceQuery) {
                    val plan = extractResearchSearchPlan(combinedQueryAndNote, lang)
                    val isBroadMarketOverview = plan.targetAssets.isEmpty() && plan.relevanceKeywords.isEmpty()
                    val preMatchedCached = cachedHeadlines
                        .map { it to scoreHeadlineForQuery(it, plan) }
                        .filter { it.second > 0 }
                        .sortedByDescending { it.second }
                        .map { it.first }
                    val newsTimeoutMs = if (focusedHeadline != null || preMatchedCached.size >= 2) 900L else 1_500L

                    val missingTargets = plan.targetAssets
                        .filter { target ->
                            effectiveSnapshots.values.none {
                                it.asset.symbol.equals(target.symbol, ignoreCase = true) && it.lastPrice > 0.0
                            }
                        }
                        .take(2)

                    val (fetchedNews, fetchedTargetSnaps) = coroutineScope {
                        val newsDef = async(Dispatchers.IO) {
                            withTimeoutOrNull(newsTimeoutMs) {
                                runCatching { marketRepository.fetchNewsForQuery(question, lang) }.getOrDefault(emptyList())
                            }.orEmpty()
                        }
                        val snapsDef = async(Dispatchers.IO) {
                            if (missingTargets.isEmpty()) emptyList()
                            else {
                                withTimeoutOrNull(1_500L) {
                                    missingTargets.map { target ->
                                        async {
                                            runCatching {
                                                marketRepository.fetchAssetSnapshot(
                                                    asset = target,
                                                    includeDailyHistory = true
                                                )
                                            }.getOrNull()
                                        }
                                    }.awaitAll().filterNotNull()
                                }.orEmpty()
                            }
                        }
                        newsDef.await() to snapsDef.await()
                    }

                    fetchedTargetSnaps.forEach { snap ->
                        if (snap.lastPrice > 0.0) {
                            effectiveSnapshots[snap.asset.tvSymbol] = snap
                        }
                    }

                    val seenTitles = LinkedHashSet<String>()
                    val prioritizedRelevant = (listOfNotNull(focusedHeadline) + fetchedNews + preMatchedCached)
                        .filter { it.title.isNotBlank() && seenTitles.add(it.title.lowercase()) }

                    val chosenNews = when {
                        prioritizedRelevant.isNotEmpty() -> prioritizedRelevant.take(5)
                        isBroadMarketOverview -> cachedHeadlines
                            .filter { it.title.isNotBlank() && seenTitles.add(it.title.lowercase()) }
                            .take(4)
                        else -> emptyList()
                    }

                    emitResearchProgress(
                        stepIdx = 1,
                        engine = if (lang == AppLanguage.ID) "Analisis Adaptif & Berita" else "Adaptive News Engine",
                        sourceOverride = if (lang == AppLanguage.ID) {
                            "TradingView Live (${effectiveSnapshots.size} aset) & ${chosenNews.size} berita terverifikasi"
                        } else {
                            "TradingView Live (${effectiveSnapshots.size} assets) & ${chosenNews.size} verified headlines"
                        }
                    )

                    liveNews = chosenNews
                    liveMarketContext = buildLiveMarketContextSummary()
                    lastResearchHeadlines = liveNews
                    lastResearchSnapshots = effectiveSnapshots.toMap()
                    lastResearchMarketContext = liveMarketContext
                } else {
                    liveNews = emptyList()
                    liveMarketContext = if (isMethodologyQuery) buildLiveMarketContextSummary() else ""
                    lastResearchHeadlines = emptyList()
                    lastResearchSnapshots = effectiveSnapshots.toMap()
                    lastResearchMarketContext = liveMarketContext
                }

                geminiAiService.streamMarketResearch(
                    question = question,
                    liveMarketContext = liveMarketContext,
                    liveHeadlines = liveNews,
                    language = lang,
                    snapshots = effectiveSnapshots,
                    depthOverride = resolvedDepth,
                    focusedHeadline = focusedHeadline,
                    feedbackCritique = feedbackCritique,
                    previousAnswer = previousAnswer,
                    critiqueCode = critiqueCode,
                    customNote = customNote,
                    onProgress = { prog ->
                        _uiState.update { state ->
                            if (state.researchState is ResearchUiState.Loading) {
                                state.copy(researchState = ResearchUiState.Loading(prog))
                            } else state
                        }
                    }
                ).collect { update ->
                    if (update.isComplete) {
                        val matchedSym = focusedHeadline?.relatedSymbol?.takeIf { it.isNotBlank() }
                            ?: AlgorithmicNlgWriter.findExampleSnapshotForQuery(question, effectiveSnapshots)?.asset?.symbol
                            ?: "SPX"
                        val snap = effectiveSnapshots.values.firstOrNull { it.asset.symbol.equals(matchedSym, true) }
                        val feat = if (snap != null) {
                            AutonomousQuantSwarmEngine.extractRealMlFeatures(
                                symbol = matchedSym,
                                snapshot = snap,
                                headlines = liveNews,
                                newsSentimentOverride = QuantitativeAiContextBridge.computeNewsSentimentScore(liveNews)
                            )
                        } else DoubleArray(AdaptiveMlLearningEngine.FEATURE_DIM)
                        val prob = AdaptiveMlLearningEngine.predictMarketBullishProb(feat)

                        launch(Dispatchers.IO) {
                            mlPersistenceManager.recordResearchEpisode(
                                episodeId = episodeId,
                                targetSymbol = matchedSym,
                                intentLabel = mlPrediction.predictedIntent,
                                depthLabel = resolvedDepth.name,
                                queryText = question,
                                predictedBullishProb = prob,
                                entryPrice = snap?.lastPrice ?: 0.0,
                                featureVector = feat
                            )
                            val updatedMl = AdaptiveMlLearningEngine.getCalibrationSnapshot()
                            _uiState.update { it.copy(mlCalibration = updatedMl) }
                        }

                        _uiState.update {
                            it.copy(
                                mlCalibration = AdaptiveMlLearningEngine.getCalibrationSnapshot(),
                                researchState = ResearchUiState.Success(
                                    text = update.text,
                                    sources = update.sources,
                                    usedCloudAi = update.usedCloudAi,
                                    engineLabel = update.engineLabel,
                                    fallbackReason = update.fallbackReason,
                                    episodeId = episodeId,
                                    questionAsked = question,
                                    predictedIntent = mlPrediction.predictedIntent,
                                    chosenDepth = resolvedDepth.name,
                                    awaitingFeedback = isFinanceQuery || isMethodologyQuery || revisionCount > 0,
                                    feedbackGivenHelpful = null,
                                    revisionCount = revisionCount
                                )
                            )
                        }
                    } else {
                        _uiState.update {
                            it.copy(
                                researchState = ResearchUiState.Streaming(
                                    text = update.text,
                                    sources = update.sources,
                                    usedCloudAi = update.usedCloudAi,
                                    engineLabel = update.engineLabel,
                                    fallbackReason = update.fallbackReason
                                )
                            )
                        }
                    }
                }
            } catch (tce: kotlinx.coroutines.TimeoutCancellationException) {
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                val safeContext = liveMarketContext.ifBlank {
                    runCatching { buildLiveMarketContextSummary() }.getOrDefault("")
                }
                val reason = if (lang == AppLanguage.ID) {
                    "Permintaan Gemini AI melebihi batas waktu (timeout). Menampilkan analisis kuantitatif lokal."
                } else {
                    "Gemini AI request timed out. Showing local quantitative analysis."
                }
                val fallbackReport = geminiAiService.generateAlgorithmicResearchReport(
                    question = question,
                    liveMarketContext = safeContext,
                    liveHeadlines = liveNews,
                    language = lang,
                    snapshots = effectiveSnapshots,
                    fallbackReason = reason,
                    depthOverride = resolvedDepth,
                    focusedHeadline = focusedHeadline,
                    critiqueCode = critiqueCode,
                    customNote = customNote
                )
                val fallbackSources = if (isFinanceQuery) {
                    liveNews
                        .filter { it.url.startsWith("http") && !it.url.contains("news.google.com/rss", ignoreCase = true) }
                        .map { GroundedSource(title = it.title, url = it.url) }
                        .distinctBy { it.url }
                        .take(5)
                } else emptyList()
                val localEngineLabel = if (lang == AppLanguage.ID) "Analisis Kuantitatif Adaptif" else "Adaptive Quant Intelligence"
                _uiState.update {
                    it.copy(
                        researchState = ResearchUiState.Success(
                            text = fallbackReport,
                            sources = fallbackSources,
                            usedCloudAi = false,
                            engineLabel = localEngineLabel,
                            fallbackReason = reason,
                            episodeId = episodeId,
                            questionAsked = question,
                            predictedIntent = mlPrediction.predictedIntent,
                            chosenDepth = resolvedDepth.name,
                            awaitingFeedback = false,
                            feedbackGivenHelpful = null,
                            revisionCount = revisionCount
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val safeContext = liveMarketContext.ifBlank {
                    runCatching { buildLiveMarketContextSummary() }.getOrDefault("")
                }
                val reason = if (lang == AppLanguage.ID) {
                    "Mode AI Cloud dialihkan ke Mesin Lokal (${e.message?.take(60) ?: "offline"})"
                } else {
                    "Switched to Local Quant Engine (${e.message?.take(60) ?: "offline"})"
                }
                val fallbackReport = geminiAiService.generateAlgorithmicResearchReport(
                    question = question,
                    liveMarketContext = safeContext,
                    liveHeadlines = liveNews,
                    language = lang,
                    snapshots = effectiveSnapshots,
                    fallbackReason = reason,
                    depthOverride = resolvedDepth,
                    focusedHeadline = focusedHeadline,
                    critiqueCode = critiqueCode,
                    customNote = customNote
                )
                val fallbackSources = if (isFinanceQuery) {
                    liveNews
                        .filter { it.url.startsWith("http") && !it.url.contains("news.google.com/rss", ignoreCase = true) }
                        .map { GroundedSource(title = it.title, url = it.url) }
                        .distinctBy { it.url }
                        .take(5)
                } else emptyList()
                val localEngineLabel = if (lang == AppLanguage.ID) "Analisis Kuantitatif Adaptif" else "Adaptive Quant Intelligence"
                _uiState.update {
                    it.copy(
                        researchState = ResearchUiState.Success(
                            text = fallbackReport,
                            sources = fallbackSources,
                            usedCloudAi = false,
                            engineLabel = localEngineLabel,
                            fallbackReason = reason,
                            episodeId = episodeId,
                            questionAsked = question,
                            predictedIntent = mlPrediction.predictedIntent,
                            chosenDepth = resolvedDepth.name,
                            awaitingFeedback = true,
                            feedbackGivenHelpful = null,
                            revisionCount = revisionCount
                        )
                    )
                }
            }
        }
    }

    private fun buildLiveMarketContextSummary(): String {
        val state = _uiState.value
        val mergedSnapshots = cachedSnapshots.value + state.snapshots
        return ResearchTopicEngine.buildQuantitativeAiContext(
            snapshots = mergedSnapshots,
            headlines = state.headlines,
            usdToIdrRate = state.usdToIdrRate,
            strategyMode = state.strategyMode,
            language = state.language,
            includeHeadlines = false
        )
    }

    fun saveRebalanceTargets(rawTargets: Map<String, Double>) {
        val normalized = PortfolioRebalancingEngine.normalizeMapTo100(rawTargets)
        preferencesStore.saveRebalanceTargets(normalized)
        _uiState.update { it.copy(rebalanceTargets = normalized) }
        triggerAutoCloudBackupSilently(reason = "SaveRebalanceTargets")
    }

    fun requestPortfolioRebalanceAi(plan: PortfolioRebalancePlan, forceRefresh: Boolean = true) {
        if (plan.recommendations.isEmpty()) return
        AutonomousLearningBrainEngine.latestPortfolioPlan = plan
        if (_uiState.value.usdToIdrRate > 1_000.0) {
            AutonomousLearningBrainEngine.latestUsdIdrRate = _uiState.value.usdToIdrRate
        }
        val lang = _uiState.value.language
        rebalanceAiJob?.cancel()
        rebalanceAiJob = viewModelScope.launch {
            if (!forceRefresh) {
                val now = System.currentTimeMillis()
                val cached = aiCacheStore.loadRebalanceAdvice(lang.code)?.takeIf { entry ->
                    entry.advice.usedCloudAi || (now - entry.savedAtMillis) < 4 * 60_000L
                }
                if (cached != null && cached.signature == plan.portfolioSignature) {
                    _uiState.update {
                        it.copy(
                            rebalanceAiState = RebalanceAiUiState.Success(
                                advice = cached.advice,
                                signature = cached.signature,
                                fromCache = true,
                                updatedAt = formatClockTime(cached.savedAtMillis)
                            )
                        )
                    }
                    return@launch
                }
            }

            val rebalanceSteps = AiProcessingTemplates.portfolioRebalanceSteps(lang)
            val rebalanceStartedAt = System.currentTimeMillis()
            _uiState.update {
                it.copy(
                    rebalanceAiState = RebalanceAiUiState.Loading(
                        AiProcessingTemplates.build(
                            taskKind = AiProcessingTaskKind.PORTFOLIO_REBALANCE,
                            steps = rebalanceSteps,
                            stepIndex = 0,
                            activeEngineLabel = if (lang == AppLanguage.ID) "Database Portofolio" else "Portfolio DB",
                            startedAtMillis = rebalanceStartedAt
                        )
                    )
                )
            }

            val state = _uiState.value
            val mergedSnapshots = cachedSnapshots.value + state.snapshots
            val resolvedAdvice: AiRebalanceAdvice = try {
                val result = geminiAiService.generatePortfolioRebalanceAdvice(
                    plan = plan,
                    recentHeadlines = state.headlines,
                    usdToIdrRate = state.usdToIdrRate,
                    strategyMode = state.strategyMode,
                    language = lang,
                    snapshots = mergedSnapshots,
                    onProgress = { prog ->
                        _uiState.update { s ->
                            if (s.rebalanceAiState is RebalanceAiUiState.Loading) {
                                s.copy(rebalanceAiState = RebalanceAiUiState.Loading(prog))
                            } else s
                        }
                    }
                )
                result.getOrNull() ?: geminiAiService.generateAlgorithmicRebalanceAdvice(
                    plan = plan,
                    recentHeadlines = state.headlines,
                    usdToIdrRate = state.usdToIdrRate,
                    strategyMode = state.strategyMode,
                    language = lang,
                    snapshots = mergedSnapshots
                )
            } catch (tce: kotlinx.coroutines.TimeoutCancellationException) {
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                geminiAiService.generateAlgorithmicRebalanceAdvice(
                    plan = plan,
                    recentHeadlines = state.headlines,
                    usdToIdrRate = state.usdToIdrRate,
                    strategyMode = state.strategyMode,
                    language = lang,
                    snapshots = mergedSnapshots
                )
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                geminiAiService.generateAlgorithmicRebalanceAdvice(
                    plan = plan,
                    recentHeadlines = state.headlines,
                    usdToIdrRate = state.usdToIdrRate,
                    strategyMode = state.strategyMode,
                    language = lang,
                    snapshots = mergedSnapshots
                )
            }

            val nowMillis = System.currentTimeMillis()
            aiCacheStore.saveRebalanceAdvice(
                langCode = lang.code,
                signature = plan.portfolioSignature,
                advice = resolvedAdvice,
                savedAtMillis = nowMillis
            )
            _uiState.update {
                it.copy(
                    rebalanceAiState = RebalanceAiUiState.Success(
                        advice = resolvedAdvice,
                        signature = plan.portfolioSignature,
                        fromCache = false,
                        updatedAt = formatClockTime(nowMillis)
                    )
                )
            }

            val topRec = plan.recommendations.firstOrNull { it.action != RebalanceAction.HOLD }
                ?: plan.recommendations.firstOrNull()
            if (topRec != null && topRec.livePriceNative > 0.0) {
                val recProb = when (topRec.action) {
                    RebalanceAction.BUY -> (0.58 + (topRec.priorityScore / 300.0)).coerceIn(0.55, 0.85)
                    RebalanceAction.SELL -> (0.42 - (topRec.priorityScore / 300.0)).coerceIn(0.15, 0.45)
                    RebalanceAction.HOLD -> 0.50
                }
                val recFeatures = AutonomousQuantSwarmEngine.extractRealMlFeatures(
                    symbol = topRec.asset.symbol,
                    snapshot = mergedSnapshots[topRec.asset.tvSymbol],
                    headlines = state.headlines,
                    kalmanVelPctOverride = mergedSnapshots[topRec.asset.tvSymbol]?.changePercent?.coerceIn(-5.0, 5.0),
                    rsi14Override = (50.0 + (recProb - 0.5) * 40.0).coerceIn(20.0, 80.0),
                    newsSentimentOverride = computeNewsSentimentScore(state.headlines)
                )
                recordAppWideLearningSignal(
                    sourceType = "PORTFOLIO_REBALANCE",
                    targetSymbol = topRec.asset.symbol,
                    intentLabel = topRec.action.name,
                    summaryText = "${topRec.action.name} ${topRec.asset.symbol} (drift ${String.format(Locale.US, "%.1f", topRec.driftPct)}%)",
                    predictedBullishProb = recProb,
                    entryPrice = topRec.livePriceNative,
                    featureVector = recFeatures
                )
            }
        }
    }

    fun getFilteredMarketAssets(filter: MarketCategoryFilter = _uiState.value.selectedFilter): List<ResolvedAsset> {
        return when (filter) {
            MarketCategoryFilter.ALL -> defaultAssets
            MarketCategoryFilter.GOLD_COMMODITIES -> SymbolResolver.POPULAR_ASSETS_INDEX.filter {
                it.category == AssetCategory.FUTURES
            }
            MarketCategoryFilter.US_STOCK -> SymbolResolver.POPULAR_ASSETS_INDEX.filter {
                it.category == AssetCategory.US_STOCK
            }.take(14)
            MarketCategoryFilter.IDX_STOCK -> SymbolResolver.POPULAR_ASSETS_INDEX.filter {
                it.category == AssetCategory.IDX_STOCK
            }
            MarketCategoryFilter.CRYPTO -> SymbolResolver.POPULAR_ASSETS_INDEX.filter {
                it.category == AssetCategory.CRYPTO
            }
            MarketCategoryFilter.MACRO -> SymbolResolver.POPULAR_ASSETS_INDEX.filter {
                it.category == AssetCategory.INDEX || it.category == AssetCategory.FOREX
            }
        }
    }

    fun upsertGoldHolding(
        id: Long = 0L,
        category: com.example.domain.GoldProductCategory,
        label: String,
        grams: Double,
        avgBuyPricePerGramIdr: Double,
        notes: String? = null,
        providerId: String = ""
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                goldHoldingsRepository.upsertGoldHolding(
                    id = id,
                    category = category,
                    label = label,
                    grams = grams,
                    avgBuyPricePerGramIdr = avgBuyPricePerGramIdr,
                    notes = notes,
                    providerId = providerId
                )
            }.onSuccess {
                triggerAutoCloudBackupSilently(reason = "GoldHoldingUpsert", delayMs = 600L)
            }
        }
    }

    fun deleteGoldHolding(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                goldHoldingsRepository.deleteGoldHolding(id)
            }.onSuccess {
                triggerAutoCloudBackupSilently(reason = "GoldHoldingDelete", delayMs = 600L)
            }
        }
    }

    fun refreshAntamGoldPrice() {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val stateSnap = _uiState.value
                var effectiveUsdIdr = stateSnap.usdToIdrRate
                val existingGoldSnap = stateSnap.snapshots["OANDA:XAUUSD"]
                    ?: cachedSnapshots.value["OANDA:XAUUSD"]
                    ?: stateSnap.snapshots["FOREXCOM:XAUUSD"]
                    ?: stateSnap.snapshots["TVC:GOLD"]
                    ?: stateSnap.snapshots["COMEX:GC1!"]
                var spotUsd = existingGoldSnap?.lastPrice?.takeIf { it.isFinite() && it > 500.0 }

                if (effectiveUsdIdr <= 1_000.0 || !stateSnap.isUsdIdrLive) {
                    marketRepository.fetchUsdToIdrRate()?.let { liveRate ->
                        if (liveRate > 1_000.0) {
                            effectiveUsdIdr = liveRate
                            preferencesStore.saveUsdToIdrRate(liveRate)
                            _uiState.update { it.copy(usdToIdrRate = liveRate, isUsdIdrLive = true) }
                        }
                    }
                }
                if (spotUsd == null || spotUsd <= 500.0) {
                    val xauAsset = defaultAssets.firstOrNull { it.tvSymbol == "OANDA:XAUUSD" }
                        ?: SymbolResolver.resolveAssetSymbol("OANDA:XAUUSD")
                    val freshXau = runCatching {
                        marketRepository.fetchAssetSnapshot(xauAsset, includeDailyHistory = false)
                    }.getOrNull()?.takeIf { it.lastPrice > 500.0 }
                    val resolvedGoldSnap = freshXau ?: run {
                        val gcAsset = defaultAssets.firstOrNull { it.tvSymbol == "COMEX:GC1!" }
                            ?: SymbolResolver.resolveAssetSymbol("COMEX:GC1!")
                        runCatching {
                            marketRepository.fetchAssetSnapshot(gcAsset, includeDailyHistory = false)
                        }.getOrNull()?.takeIf { it.lastPrice > 500.0 }
                    }
                    if (resolvedGoldSnap != null) {
                        spotUsd = resolvedGoldSnap.lastPrice
                        _uiState.update { state ->
                            state.copy(
                                snapshots = state.snapshots +
                                    ("OANDA:XAUUSD" to resolvedGoldSnap.copy(asset = xauAsset))
                            )
                        }
                    }
                }

                val quote = marketRepository.fetchAntamGoldPrices(
                    spotXauUsd = spotUsd,
                    usdToIdrRate = effectiveUsdIdr
                )
                goldHoldingsRepository.updateLiveAntamQuote(quote)
            }
        }
    }

    fun setManualAntamOverride(retailPerGramIdr: Double?, buybackPerGramIdr: Double?) {
        goldHoldingsRepository.setManualAntamOverride(retailPerGramIdr, buybackPerGramIdr)
        if (retailPerGramIdr == null || buybackPerGramIdr == null) {
            refreshAntamGoldPrice()
        }
    }

    fun toggleGemmaBackgroundEnabled(enabled: Boolean) {
        preferencesStore.saveGemmaBgEnabled(enabled)
        GemmaBackgroundEngine.setEnabled(enabled)
        analyzedStockCache.clear()
        triggerAutoCloudBackupSilently(reason = "GemmaMacroToggle", delayMs = 600L)
        if (enabled && GemmaBackgroundEngine.stateFlow.value.cyclesCompleted == 0) {
            runGemmaBackgroundNow(forceRun = false)
        }
    }

    fun toggleGemmaBackgroundRole(role: GemmaBackgroundRole, isEnabled: Boolean) {
        GemmaBackgroundEngine.setRoleEnabled(role, isEnabled)
        val newMask = GemmaBackgroundRole.encodeMask(GemmaBackgroundEngine.stateFlow.value.enabledRoles)
        preferencesStore.saveGemmaBgRolesMask(newMask)
        analyzedStockCache.clear()
        triggerAutoCloudBackupSilently(reason = "GemmaMacroRole_${role.name}", delayMs = 600L)
    }

    fun runGemmaBackgroundNow(forceRun: Boolean = true) {
        val nowMs = System.currentTimeMillis()
        if (!forceRun && (nowMs - lastGemmaBgCycleMillis) < 60_000L) return
        if (gemmaBackgroundJob?.isActive == true && !forceRun) return
        if (forceRun) {
            gemmaBackgroundJob?.cancel()
        }
        lastGemmaBgCycleMillis = nowMs
        gemmaBackgroundJob = viewModelScope.launch(Dispatchers.IO) {
            if (!forceRun) {
                // Stagger automatic macro cycle slightly so startup sentiment & quotes settle first
                delay(4_000L)
            }
            val snap = _uiState.value
            val mergedSnaps = cachedSnapshots.value + snap.snapshots
            GemmaBackgroundEngine.runBackgroundCycle(
                snapshots = mergedSnaps,
                headlines = snap.headlines,
                language = snap.language,
                usdToIdrRate = snap.usdToIdrRate,
                runSource = if (forceRun) "Manual" else "MarketSync",
                forceRun = forceRun,
                cloudDistillFn = if (forceRun) {
                    { prompt -> geminiAiService.distillBackgroundMacroTheme(prompt) }
                } else null
            )
            analyzedStockCache.clear()
            val ctx = getApplication<Application>().applicationContext
            _systemTelemetry.value = AppTelemetryStore.collectSnapshot(ctx, aiCacheStore)
        }
    }

    fun checkForAppUpdates(force: Boolean = true) {
        viewModelScope.launch(Dispatchers.IO) {
            AppUpdateCheckerEngine.checkForUpdates(force = force)
        }
    }

    fun dismissAppUpdateBanner() {
        AppUpdateCheckerEngine.dismissBanner()
    }

    override fun onCleared() {
        cloudBackupRepository.removeAuthStateListener(cloudAuthStateListener)
        super.onCleared()
    }
}
