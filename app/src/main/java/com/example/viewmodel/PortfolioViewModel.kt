package com.example.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.CloudAccountInfo
import com.example.data.CloudBackupRepository
import com.example.data.PortfolioHolding
import com.example.data.PortfolioRepository
import com.example.data.ResolvedAsset
import com.example.data.WatchlistItem
import com.example.data.local.AppPreferencesStore
import com.example.domain.AppExecutionLogBus
import com.example.domain.PerformanceChartMode
import com.example.domain.PerformanceTimePeriod
import com.example.domain.ProcessLogCategory
import com.example.domain.ProcessLogSeverity
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface PortfolioListUiState<out T> {
    data object Loading : PortfolioListUiState<Nothing>
    data class Success<T>(val data: T) : PortfolioListUiState<T>
    data class Error(val message: String) : PortfolioListUiState<Nothing>
}

@OptIn(ExperimentalCoroutinesApi::class)
class PortfolioViewModel(
    private val repository: PortfolioRepository,
    private val cloudBackupRepository: CloudBackupRepository? = null
) : ViewModel() {

    private var autoBackupJob: Job? = null
    private val retrySyncTrigger = MutableStateFlow(0)

    val cloudAccountState: StateFlow<CloudAccountInfo?> =
        repository.observeAuthUserId()
            .map { uid ->
                if (uid.isNullOrBlank()) null
                else repository.getCurrentAccountInfo() ?: CloudAccountInfo(
                    uid = uid,
                    email = "",
                    displayName = "Google Account"
                )
            }
            .catch { error ->
                if (error is CancellationException) throw error
                emit(null)
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = repository.getCurrentAccountInfo()
            )

    val holdingsState: StateFlow<PortfolioListUiState<List<PortfolioHolding>>> =
        retrySyncTrigger
            .flatMapLatest {
                repository.observeHoldings()
                    .map<List<PortfolioHolding>, PortfolioListUiState<List<PortfolioHolding>>> {
                        PortfolioListUiState.Success(it)
                    }
                    .catch { error ->
                        val fsEx = unwrapFirestoreException(error)
                        if (error is CancellationException && fsEx == null) throw error
                        emit(
                            PortfolioListUiState.Error(
                                fsEx?.localizedMessage
                                    ?: error.localizedMessage
                                    ?: "Gagal memuat portofolio dari Firestore"
                            )
                        )
                    }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = PortfolioListUiState.Loading
            )

    val watchlistState: StateFlow<PortfolioListUiState<List<WatchlistItem>>> =
        retrySyncTrigger
            .flatMapLatest {
                repository.observeWatchlist()
                    .map<List<WatchlistItem>, PortfolioListUiState<List<WatchlistItem>>> {
                        PortfolioListUiState.Success(it)
                    }
                    .catch { error ->
                        val fsEx = unwrapFirestoreException(error)
                        if (error is CancellationException && fsEx == null) throw error
                        emit(
                            PortfolioListUiState.Error(
                                fsEx?.localizedMessage
                                    ?: error.localizedMessage
                                    ?: "Gagal memuat watchlist dari Firestore"
                            )
                        )
                    }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = PortfolioListUiState.Loading
            )

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private val _performancePeriod = MutableStateFlow(PerformanceTimePeriod.M3)
    val performancePeriod: StateFlow<PerformanceTimePeriod> = _performancePeriod.asStateFlow()

    private val _performanceChartMode = MutableStateFlow(PerformanceChartMode.AREA_CUMULATIVE)
    val performanceChartMode: StateFlow<PerformanceChartMode> = _performanceChartMode.asStateFlow()

    fun selectPerformancePeriod(period: PerformanceTimePeriod) {
        _performancePeriod.value = period
    }

    fun selectPerformanceChartMode(mode: PerformanceChartMode) {
        _performanceChartMode.value = mode
    }

    val cloudSyncError: StateFlow<String?> = repository.cloudSyncError

    fun clearActionMessage() {
        _actionMessage.value = null
    }

    fun retryCloudSync() {
        repository.clearCloudSyncError()
        retrySyncTrigger.value = retrySyncTrigger.value + 1
    }

    fun showCloudMessage(message: String) {
        _actionMessage.value = message
    }

    private fun triggerAutomaticCloudBackup(reason: String) {
        val cloudRepo = cloudBackupRepository ?: return
        if (cloudRepo.getSignedInAccount() == null) return
        autoBackupJob?.cancel()
        autoBackupJob = viewModelScope.launch(Dispatchers.IO) {
            delay(800L)
            var waits = 0
            while (!cloudRepo.isInitialReconcileCompleted() && waits < 12) {
                delay(250L)
                waits++
            }
            if (cloudRepo.getSignedInAccount() == null || !cloudRepo.isInitialReconcileCompleted()) {
                return@launch
            }
            cloudRepo.backupAllToCloud(
                silent = true,
                includePortfolioCollections = false
            ).onSuccess { res ->
                AppExecutionLogBus.log(
                    category = ProcessLogCategory.CLOUD_CACHE,
                    severity = ProcessLogSeverity.INFO,
                    algorithmName = "AutoCloudBackup",
                    stageFlow = "$reason -> Firestore",
                    message = "Auto-backup metadata Cloud berhasil (${res.holdingsSynced} portofolio, ${res.watchlistSynced} watchlist)."
                )
            }
        }
    }

    fun addHolding(
        asset: ResolvedAsset,
        quantity: Double,
        averagePrice: Double,
        notes: String?,
        onDone: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = repository.addHolding(asset, quantity, averagePrice, notes)
            result.fold(
                onSuccess = {
                    val synced = cloudAccountState.value != null
                    _actionMessage.value = if (synced) {
                        "${asset.symbol} disimpan & disinkronkan ke Firestore."
                    } else {
                        "${asset.symbol} disimpan ke Portofolio lokal."
                    }
                    onDone()
                    triggerAutomaticCloudBackup("AddHolding(${asset.symbol})")
                },
                onFailure = { err ->
                    _actionMessage.value = err.localizedMessage ?: "Gagal menyimpan aset."
                }
            )
        }
    }

    fun updateHolding(
        holdingId: String,
        quantity: Double,
        averagePrice: Double,
        notes: String?,
        onDone: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = repository.updateHolding(holdingId, quantity, averagePrice, notes)
            result.fold(
                onSuccess = {
                    _actionMessage.value = if (cloudAccountState.value != null) {
                        "Posisi portofolio diperbarui di Firestore."
                    } else {
                        "Posisi portofolio diperbarui."
                    }
                    onDone()
                    triggerAutomaticCloudBackup("UpdateHolding")
                },
                onFailure = { err ->
                    _actionMessage.value = err.localizedMessage ?: "Gagal memperbarui aset."
                }
            )
        }
    }

    fun replaceHoldingAsset(
        oldHoldingId: String,
        newAsset: ResolvedAsset,
        quantity: Double,
        averagePrice: Double,
        notes: String?,
        onDone: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = repository.replaceHoldingAsset(oldHoldingId, newAsset, quantity, averagePrice, notes)
            result.fold(
                onSuccess = {
                    _actionMessage.value = "Posisi diperbarui ke ${newAsset.symbol}."
                    onDone()
                    triggerAutomaticCloudBackup("ReplaceHolding(${newAsset.symbol})")
                },
                onFailure = { err ->
                    _actionMessage.value = err.localizedMessage ?: "Gagal memperbarui aset."
                }
            )
        }
    }

    fun deleteHolding(holdingId: String) {
        viewModelScope.launch {
            val result = repository.deleteHolding(holdingId)
            result.fold(
                onSuccess = {
                    triggerAutomaticCloudBackup("DeleteHolding")
                },
                onFailure = { err ->
                    _actionMessage.value = err.localizedMessage ?: "Gagal menghapus posisi."
                }
            )
        }
    }

    fun toggleWatchlist(asset: ResolvedAsset, currentlySaved: Boolean) {
        viewModelScope.launch {
            val result = repository.toggleWatchlist(asset, currentlySaved)
            result.fold(
                onSuccess = {
                    _actionMessage.value = if (currentlySaved) {
                        "${asset.symbol} dihapus dari Watchlist."
                    } else {
                        "${asset.symbol} ditambahkan ke Watchlist."
                    }
                    triggerAutomaticCloudBackup("ToggleWatchlist(${asset.symbol})")
                },
                onFailure = { err ->
                    _actionMessage.value = err.localizedMessage ?: "Gagal memperbarui Watchlist."
                }
            )
        }
    }

    fun reorderWatchlist(orderedItems: List<WatchlistItem>) {
        viewModelScope.launch {
            repository.reorderWatchlist(orderedItems).fold(
                onSuccess = {
                    triggerAutomaticCloudBackup("ReorderWatchlist")
                },
                onFailure = { err ->
                    _actionMessage.value = err.localizedMessage ?: "Gagal menyimpan urutan Watchlist."
                }
            )
        }
    }

    private fun unwrapFirestoreException(throwable: Throwable): FirebaseFirestoreException? {
        return generateSequence(throwable) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
    }

    class Factory(private val context: Context) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            val appCtx = context.applicationContext
            return PortfolioViewModel(
                repository = PortfolioRepository(appCtx),
                cloudBackupRepository = CloudBackupRepository(appCtx, AppPreferencesStore(appCtx))
            ) as T
        }
    }
}
