package com.example.data.local

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class CloudTrafficPhase {
    IDLE,
    PREPARING_TRANSFER,
    OFFLOADING_TO_CLOUD,
    CLOUD_PROCESSING,
    COMPACTING_CACHE,
    COMPLETED
}

data class CloudTrafficStatus(
    val isActive: Boolean = false,
    val phase: CloudTrafficPhase = CloudTrafficPhase.IDLE,
    val progress: Float = 0f,
    val titleId: String = "",
    val titleEn: String = "",
    val detailId: String = "",
    val detailEn: String = "",
    val cacheMb: Double = 0.0,
    val offloadedCount: Int = 0,
    val updatedAtMillis: Long = 0L
)

/**
 * Shared real-time status bus connecting both foreground/ViewModel cloud routines and
 * WorkManager background cache-offload workers to the non-intrusive top status banner.
 * The banner stays completely hidden when [CloudTrafficPhase.IDLE].
 */
object CloudTrafficStatusBus {

    private val _status = MutableStateFlow(CloudTrafficStatus())
    val status: StateFlow<CloudTrafficStatus> = _status.asStateFlow()

    fun emit(
        phase: CloudTrafficPhase,
        progress: Float,
        titleId: String,
        titleEn: String,
        detailId: String,
        detailEn: String,
        cacheMb: Double,
        offloadedCount: Int = 0
    ) {
        _status.value = CloudTrafficStatus(
            isActive = phase != CloudTrafficPhase.IDLE,
            phase = phase,
            progress = progress.coerceIn(0f, 1f),
            titleId = titleId,
            titleEn = titleEn,
            detailId = detailId,
            detailEn = detailEn,
            cacheMb = cacheMb,
            offloadedCount = offloadedCount,
            updatedAtMillis = System.currentTimeMillis()
        )
    }

    fun clearImmediately() {
        _status.value = CloudTrafficStatus(isActive = false, phase = CloudTrafficPhase.IDLE)
    }

    suspend fun clearAfterDelay(delayMs: Long = 2_400L) {
        val emittedAt = _status.value.updatedAtMillis
        delay(delayMs)
        // Only clear if no newer transfer started while waiting
        if (_status.value.updatedAtMillis == emittedAt) {
            clearImmediately()
        }
    }
}
