package com.example.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.ChartDrawingObject
import com.example.data.ChartDrawingType
import com.example.data.PriceAlertRule
import com.example.data.PriceAlertType
import com.example.data.ResolvedAsset
import com.example.data.TradingFeaturesRepository
import com.example.data.TradingJournalEntry
import com.example.domain.CognitivePsychologyEngine
import com.example.domain.PredictionDirection
import com.example.domain.PricePredictionRecord
import com.example.domain.PsychologyQuestion
import com.example.domain.TradePsychologyTag
import com.example.domain.TradingJournalAnalyticsEngine
import com.example.domain.TradingJournalAnalyticsReport
import com.example.domain.UserPsychologyProfile
import com.example.worker.MarketPriceAlertScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Dedicated ViewModel managing the Firestore-synced & background-scheduled trading tools:
 * 1. Background Price/RSI/Volume Alerts (WorkManager + Push Notifications)
 * 2. Interactive Technical Chart Drawings (Trendline, Horizontal S/R, Fibonacci Retracement)
 * 3. Trading Journal & Execution Reconciliation
 * 4. Separate Cognitive Psychology Profiler & Live Price Prediction Lab synced app-wide
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TradingFeaturesViewModel(
    private val appContext: Context,
    private val repository: TradingFeaturesRepository
) : ViewModel() {

    private val activeDrawingSymbol = MutableStateFlow<String?>(null)

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    val priceAlerts: StateFlow<List<PriceAlertRule>> = repository.observePriceAlerts()
        .catch { err ->
            if (err is CancellationException) throw err
            emit(emptyList())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    val activeAssetDrawings: StateFlow<List<ChartDrawingObject>> = activeDrawingSymbol
        .flatMapLatest { tvSymbol ->
            if (tvSymbol.isNullOrBlank()) {
                flowOf(emptyList())
            } else {
                repository.observeChartDrawingsForAsset(tvSymbol)
                    .catch { err ->
                        if (err is CancellationException) throw err
                        emit(emptyList())
                    }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    val journalEntries: StateFlow<List<TradingJournalEntry>> = repository.observeJournalEntries()
        .catch { err ->
            if (err is CancellationException) throw err
            emit(emptyList())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    val hasMoreJournalEntries: StateFlow<Boolean> = repository.hasMoreJournalEntries
    val isLoadingMoreJournal: StateFlow<Boolean> = repository.isLoadingMoreJournal

    val journalAnalytics: StateFlow<TradingJournalAnalyticsReport> = journalEntries
        .map { entries ->
            TradingJournalAnalyticsEngine.evaluate(entries.map { it.toAnalyticsRecord() })
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = TradingJournalAnalyticsEngine.evaluate(emptyList())
        )

    val psychologyAnswers: StateFlow<Map<String, String>> = repository.observePsychologyAnswers()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyMap()
        )

    val pricePredictions: StateFlow<List<PricePredictionRecord>> = repository.observePricePredictions()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    val hasMorePredictions: StateFlow<Boolean> = repository.hasMorePredictions
    val isLoadingMorePredictions: StateFlow<Boolean> = repository.isLoadingMorePredictions

    private val baselineQuizQuestions: List<PsychologyQuestion> =
        CognitivePsychologyEngine.buildInteractiveQuestions(emptyMap())

    val psychologyProfile: StateFlow<UserPsychologyProfile> = combine(
        psychologyAnswers,
        pricePredictions,
        journalAnalytics
    ) { answers, predictions, jAnalytics ->
        CognitivePsychologyEngine.evaluateProfile(
            answers = answers,
            questions = baselineQuizQuestions,
            predictions = predictions,
            journalAnalytics = jAnalytics
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = UserPsychologyProfile()
    )

    init {
        // Ensure background periodic alert worker stays scheduled off the Main Thread past Frame 1
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            kotlinx.coroutines.delay(1_500L)
            priceAlerts.collect { list ->
                if (list.any { it.enabled }) {
                    MarketPriceAlertScheduler.schedulePeriodicMonitoring(appContext)
                }
            }
        }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun setActiveDrawingAsset(tvSymbol: String?) {
        activeDrawingSymbol.value = tvSymbol
    }

    // ==================== PRICE ALERTS ====================

    fun addPriceAlert(
        asset: ResolvedAsset,
        alertType: PriceAlertType,
        threshold: Double,
        note: String?
    ) {
        viewModelScope.launch {
            repository.addPriceAlert(asset, alertType, threshold, note).fold(
                onSuccess = {
                    MarketPriceAlertScheduler.schedulePeriodicMonitoring(appContext)
                    _statusMessage.value = "Alert ${asset.symbol} aktif dan dipantau di latar belakang."
                },
                onFailure = { err ->
                    _statusMessage.value = err.localizedMessage ?: "Gagal menyimpan price alert."
                }
            )
        }
    }

    fun togglePriceAlert(alertId: String, enabled: Boolean) {
        viewModelScope.launch {
            repository.setPriceAlertEnabled(alertId, enabled).fold(
                onSuccess = {
                    if (enabled) MarketPriceAlertScheduler.schedulePeriodicMonitoring(appContext)
                },
                onFailure = { err ->
                    _statusMessage.value = err.localizedMessage ?: "Gagal mengubah status alert."
                }
            )
        }
    }

    fun deletePriceAlert(alertId: String) {
        viewModelScope.launch {
            repository.deletePriceAlert(alertId).onFailure { err ->
                _statusMessage.value = err.localizedMessage ?: "Gagal menghapus alert."
            }
        }
    }

    fun runImmediateAlertCheck() {
        MarketPriceAlertScheduler.runImmediateAlertCheck(appContext)
        _statusMessage.value = "Pengecekan alert pasar dijalankan di latar belakang."
    }

    // ==================== CHART DRAWINGS ====================

    fun saveChartDrawing(
        asset: ResolvedAsset,
        timeframe: String,
        drawingType: ChartDrawingType,
        startTimeMillis: Long,
        startPrice: Double,
        endTimeMillis: Long,
        endPrice: Double
    ) {
        viewModelScope.launch {
            repository.saveChartDrawing(
                asset = asset,
                timeframe = timeframe,
                drawingType = drawingType,
                startTimeMillis = startTimeMillis,
                startPrice = startPrice,
                endTimeMillis = endTimeMillis,
                endPrice = endPrice
            ).fold(
                onSuccess = {
                    _statusMessage.value = "${drawingType.labelId} disimpan untuk ${asset.symbol}."
                },
                onFailure = { err ->
                    _statusMessage.value = err.localizedMessage ?: "Gagal menyimpan gambar chart."
                }
            )
        }
    }

    fun clearChartDrawingsForAsset(tvSymbol: String) {
        viewModelScope.launch {
            repository.clearChartDrawingsForAsset(tvSymbol).fold(
                onSuccess = {
                    _statusMessage.value = "Semua gambar teknikal pada chart dihapus."
                },
                onFailure = { err ->
                    _statusMessage.value = err.localizedMessage ?: "Gagal menghapus gambar chart."
                }
            )
        }
    }

    // ==================== TRADING JOURNAL ====================

    fun addJournalEntry(
        asset: ResolvedAsset,
        direction: String,
        entryPrice: Double,
        exitPrice: Double?,
        quantity: Double,
        entryReason: String,
        exitReason: String?,
        psychologyTag: TradePsychologyTag,
        appSignalAtEntry: String,
        appScoreAtEntry: Int
    ) {
        viewModelScope.launch {
            repository.addJournalEntry(
                asset = asset,
                direction = direction,
                entryPrice = entryPrice,
                exitPrice = exitPrice,
                quantity = quantity,
                entryReason = entryReason,
                exitReason = exitReason,
                psychologyTag = psychologyTag,
                appSignalAtEntry = appSignalAtEntry,
                appScoreAtEntry = appScoreAtEntry
            ).fold(
                onSuccess = {
                    _statusMessage.value = "Catatan jurnal ${asset.symbol} berhasil disimpan."
                },
                onFailure = { err ->
                    _statusMessage.value = err.localizedMessage ?: "Gagal menyimpan jurnal trading."
                }
            )
        }
    }

    fun closeJournalEntry(
        entry: TradingJournalEntry,
        exitPrice: Double,
        exitReason: String,
        psychologyTag: TradePsychologyTag
    ) {
        viewModelScope.launch {
            repository.closeJournalEntry(entry, exitPrice, exitReason, psychologyTag).fold(
                onSuccess = {
                    _statusMessage.value = "Trade ${entry.symbol} ditutup & dievaluasi terhadap sinyal."
                },
                onFailure = { err ->
                    _statusMessage.value = err.localizedMessage ?: "Gagal menutup trade jurnal."
                }
            )
        }
    }

    fun deleteJournalEntry(entryId: String) {
        viewModelScope.launch {
            repository.deleteJournalEntry(entryId).onFailure { err ->
                _statusMessage.value = err.localizedMessage ?: "Gagal menghapus catatan jurnal."
            }
        }
    }

    fun loadMoreJournalEntries() {
        viewModelScope.launch {
            repository.loadMoreJournalEntries().onFailure { err ->
                _statusMessage.value = err.localizedMessage ?: "Gagal memuat riwayat jurnal tambahan."
            }
        }
    }

    fun loadMorePricePredictions() {
        viewModelScope.launch {
            repository.loadMorePricePredictions().onFailure { err ->
                _statusMessage.value = err.localizedMessage ?: "Gagal memuat riwayat prediksi tambahan."
            }
        }
    }

    // ==================== COGNITIVE PSYCHOLOGY & PREDICTION LAB ====================

    fun submitPsychologyAnswer(questionId: String, optionId: String) {
        viewModelScope.launch {
            repository.savePsychologyAnswer(questionId, optionId)
        }
    }

    fun resetPsychologyAssessment() {
        viewModelScope.launch {
            repository.resetPsychologyAnswers()
            _statusMessage.value = "Kuis psikologi direset — silakan jawab ulang untuk kalibrasi terbaru."
        }
    }

    fun submitPricePrediction(
        asset: ResolvedAsset,
        currentPrice: Double,
        predictedDirection: PredictionDirection,
        confidencePct: Int,
        rationale: String,
        appSignalAtPrediction: String
    ) {
        if (!currentPrice.isFinite() || currentPrice <= 0.0) return
        viewModelScope.launch {
            repository.addPricePrediction(
                asset = asset,
                startPrice = currentPrice,
                direction = predictedDirection,
                confidencePct = confidencePct,
                rationale = rationale,
                appSignalAtPrediction = appSignalAtPrediction
            )
            _statusMessage.value = "Prediksi ${asset.symbol} (${predictedDirection.labelId}) dikunci & akan dinilai otomatis."
        }
    }

    fun syncPredictionsWithSnapshots(snapshots: Map<String, com.example.data.MarketAssetSnapshot>) {
        if (snapshots.isEmpty()) return
        viewModelScope.launch {
            repository.evaluatePredictionsWithSnapshots(snapshots)
        }
    }

    fun deletePricePrediction(predictionId: String) {
        viewModelScope.launch {
            repository.deletePrediction(predictionId)
        }
    }

    class Factory(private val context: Context) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            val appCtx = context.applicationContext
            return TradingFeaturesViewModel(
                appContext = appCtx,
                repository = TradingFeaturesRepository(appCtx)
            ) as T
        }
    }
}
