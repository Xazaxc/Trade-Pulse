package com.example.data.local

import android.content.Context
import com.example.domain.AdaptiveMlLearningEngine
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.storage.StorageException
import com.google.firebase.storage.StorageMetadata
import com.google.firebase.storage.storage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale
import java.util.UUID
import java.util.zip.GZIPOutputStream
import kotlin.coroutines.resume
import kotlin.math.max

/**
 * Configurable cache ceilings ensuring TradePulse remains responsive and lean during
 * intensive multi-asset technical analysis and real-time market streaming.
 */
data class CacheLimitPolicy(
    val softDbLimitMb: Double = 4.0,
    val hardDbLimitMb: Double = 8.0,
    val maxLocalCandles: Int = 3_500,
    val keepLocalCandlesAfterOffload: Int = 2_400,
    val maxLocalEpisodes: Int = 100,
    val keepLocalEpisodesAfterOffload: Int = 75,
    val keepTopTokenWeights: Int = 400,
    val maxDiskCacheMb: Double = 14.0,
    val maxOffloadBatchCandles: Int = 1_500,
    val maxOffloadBatchEpisodes: Int = 200
)

data class LocalCacheFootprint(
    val dbSizeMb: Double,
    val diskCacheMb: Double,
    val totalCacheMb: Double,
    val candleCount: Int,
    val episodeCount: Int
) {
    fun exceedsSoftLimit(policy: CacheLimitPolicy): Boolean {
        return dbSizeMb >= policy.softDbLimitMb ||
            diskCacheMb >= policy.maxDiskCacheMb ||
            candleCount > policy.maxLocalCandles ||
            episodeCount > policy.maxLocalEpisodes
    }

    fun exceedsHardLimit(policy: CacheLimitPolicy): Boolean {
        return dbSizeMb >= policy.hardDbLimitMb ||
            diskCacheMb >= policy.maxDiskCacheMb * 1.5 ||
            candleCount > (policy.maxLocalCandles * 1.4).toInt() ||
            episodeCount > (policy.maxLocalEpisodes * 1.6).toInt()
    }
}

data class OffloadArchivePayload(
    val storagePath: String,
    val compressedBytes: ByteArray,
    val rawByteCount: Int,
    val candleCount: Int,
    val episodeCount: Int,
    val createdAtMillis: Long
) {
    val totalItems: Int get() = candleCount + episodeCount
}

sealed interface CloudUploadResult {
    data class Uploaded(
        val storagePath: String,
        val bytesTransferred: Long
    ) : CloudUploadResult

    data class LocalArchiveFallback(
        val reason: String
    ) : CloudUploadResult

    data class TransientFailure(
        val reason: String
    ) : CloudUploadResult
}

interface CloudArchiveUploader {
    suspend fun uploadGzipArchive(
        storagePath: String,
        compressedBytes: ByteArray,
        customMetadata: Map<String, String>,
        onProgressFraction: (Float) -> Unit
    ): CloudUploadResult
}

/**
 * Production uploader backed by Firebase Storage (`Firebase.storage`) using the project's
 * configured Cloud Storage bucket (`gen-lang-client-0589941956.firebasestorage.app`).
 * Streams live byte-level progress back to callers and cancels cleanly if the worker stops.
 */
class FirebaseStorageArchiveUploader(
    private val uploadTimeoutMs: Long = 25_000L
) : CloudArchiveUploader {

    override suspend fun uploadGzipArchive(
        storagePath: String,
        compressedBytes: ByteArray,
        customMetadata: Map<String, String>,
        onProgressFraction: (Float) -> Unit
    ): CloudUploadResult {
        // Avoid invoking Firebase.storage when unauthenticated so StorageUtil never logs
        // FirebaseNoSignedInUserException in background maintenance when user is not logged in.
        val signedInUid = runCatching { Firebase.auth.currentUser?.uid }.getOrNull()
        if (signedInUid.isNullOrBlank()) {
            return CloudUploadResult.LocalArchiveFallback(
                "Unauthenticated background session; retaining local compressed archive"
            )
        }

        val scopedPath = "cache_offloads/$signedInUid/${storagePath.substringAfterLast('/')}"
        return withTimeoutOrNull(uploadTimeoutMs) {
            suspendCancellableCoroutine { cont ->
                try {
                    val storageRef = Firebase.storage.reference.child(scopedPath)
                    val metaBuilder = StorageMetadata.Builder()
                        .setContentType("application/gzip")
                        .setContentEncoding("gzip")
                    customMetadata.forEach { (k, v) ->
                        metaBuilder.setCustomMetadata(k, v)
                    }
                    val uploadTask = storageRef.putBytes(compressedBytes, metaBuilder.build())

                    uploadTask.addOnProgressListener { snapshot ->
                        val total = snapshot.totalByteCount.coerceAtLeast(1L)
                        val frac = (snapshot.bytesTransferred.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                        onProgressFraction(frac)
                    }
                    uploadTask.addOnSuccessListener { snapshot ->
                        if (cont.isActive) {
                            cont.resume(
                                CloudUploadResult.Uploaded(
                                    storagePath = scopedPath,
                                    bytesTransferred = snapshot.totalByteCount.coerceAtLeast(compressedBytes.size.toLong())
                                )
                            )
                        }
                    }
                    uploadTask.addOnFailureListener { err ->
                        if (cont.isActive) {
                            val permanentConfigOrAuthError = (err as? StorageException)?.let { se ->
                                se.errorCode == StorageException.ERROR_OBJECT_NOT_FOUND ||
                                    se.errorCode == StorageException.ERROR_BUCKET_NOT_FOUND ||
                                    se.errorCode == StorageException.ERROR_PROJECT_NOT_FOUND ||
                                    se.errorCode == StorageException.ERROR_NOT_AUTHENTICATED ||
                                    se.errorCode == StorageException.ERROR_NOT_AUTHORIZED
                            } == true
                            cont.resume(
                                if (permanentConfigOrAuthError) {
                                    CloudUploadResult.LocalArchiveFallback(
                                        err.message ?: err.javaClass.simpleName
                                    )
                                } else {
                                    CloudUploadResult.TransientFailure(
                                        err.message ?: err.javaClass.simpleName
                                    )
                                }
                            )
                        }
                    }

                    cont.invokeOnCancellation {
                        runCatching { uploadTask.cancel() }
                    }
                } catch (e: Exception) {
                    if (cont.isActive) {
                        cont.resume(
                            CloudUploadResult.LocalArchiveFallback(
                                e.message ?: e.javaClass.simpleName
                            )
                        )
                    }
                }
            }
        } ?: CloudUploadResult.TransientFailure("Firebase Storage upload timed out after ${uploadTimeoutMs}ms")
    }
}

data class CacheOffloadOutcome(
    val performedWork: Boolean,
    val uploadedToFirebaseStorage: Boolean,
    val shouldRetry: Boolean,
    val offloadedCandles: Int,
    val offloadedEpisodes: Int,
    val prunedRows: Int,
    val reclaimedDiskBytes: Long,
    val storagePath: String?,
    val beforeMb: Double,
    val afterMb: Double,
    val message: String
)

/**
 * Manages local cache footprint and offloads excess historical OHLCV candles, evaluated learning
 * episodes, and adaptive weight snapshots to Firebase Storage as GZIP-compressed archives.
 *
 * Guarantees:
 * - Zero user PII or portfolio credentials are ever included in offloaded archives.
 * - Recent hot candles and active user portfolio/watchlist tables are never deleted.
 * - On transient network failure, returns [CacheOffloadOutcome.shouldRetry] = true so WorkManager
 *   retries with exponential backoff; if local storage hits [CacheLimitPolicy.hardDbLimitMb],
 *   disposable disk caches are trimmed immediately to preserve UI smoothness.
 */
class FirebaseCacheOffloadService(
    private val context: Context,
    private val uploader: CloudArchiveUploader = FirebaseStorageArchiveUploader(),
    private val policy: CacheLimitPolicy = CacheLimitPolicy()
) {

    private val appContext = context.applicationContext
    private val db: TradePulseDatabase by lazy { TradePulseDatabase.getInstance(appContext) }
    private val marketCacheDao: MarketCacheDao by lazy { db.marketCacheDao() }
    private val mlDao: AdaptiveMlDao by lazy { db.adaptiveMlDao() }
    private val prefs by lazy {
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    companion object {
        private const val PREFS_NAME = "trade_pulse_cache_offload_ledger"
        private const val KEY_DEVICE_CACHE_ID = "anonymized_cache_node_id"
        private const val KEY_LAST_OFFLOAD_MS = "last_offload_epoch_ms"
        private const val KEY_TOTAL_ARCHIVES = "total_archives_offloaded"
        private const val KEY_TOTAL_BYTES = "total_bytes_offloaded"
        private const val KEY_LAST_PATH = "last_storage_path"
        private const val DB_FILE_NAME = "trade_pulse_offline.db"

        fun gzipCompress(utf8Json: String): ByteArray {
            val raw = utf8Json.toByteArray(Charsets.UTF_8)
            val bos = ByteArrayOutputStream(max(256, raw.size / 3))
            GZIPOutputStream(bos).use { gz ->
                gz.write(raw)
            }
            return bos.toByteArray()
        }

        fun buildGzipOffloadArchive(
            deviceCacheId: String,
            candles: List<HistoricalCandleEntity>,
            episodes: List<MlLearningEpisodeEntity>,
            weights: MlModelWeightsEntity?,
            reason: String,
            nowMillis: Long = System.currentTimeMillis()
        ): OffloadArchivePayload {
            val root = JSONObject().apply {
                put("schemaVersion", 1)
                put("exportedAtMillis", nowMillis)
                put("triggerReason", reason)
                put("candleCount", candles.size)
                put("episodeCount", episodes.size)
                if (weights != null) {
                    put(
                        "modelCalibration",
                        JSONObject().apply {
                            put("modelKey", weights.modelKey)
                            put("featureWeightsCsv", weights.featureWeightsCsv)
                            put("expertWeightsCsv", weights.expertWeightsCsv)
                            put("totalUpdates", weights.totalUpdates)
                            put("evaluatedEpisodes", weights.evaluatedEpisodes)
                            put("updatedAtMillis", weights.updatedAtMillis)
                        }
                    )
                }
                put(
                    "archivedCandles",
                    JSONArray().apply {
                        candles.forEach { c ->
                            put(
                                JSONObject().apply {
                                    put("sym", c.tvSymbol)
                                    put("tf", c.timeframe)
                                    put("ts", c.timestampMillis)
                                    put("o", c.open)
                                    put("h", c.high)
                                    put("l", c.low)
                                    put("c", c.close)
                                    put("v", c.volume)
                                }
                            )
                        }
                    }
                )
                put(
                    "archivedEpisodes",
                    JSONArray().apply {
                        episodes.forEach { e ->
                            put(
                                JSONObject().apply {
                                    put("id", e.episodeId)
                                    put("src", e.sourceType)
                                    put("sym", e.targetSymbol)
                                    put("intent", e.intentLabel)
                                    put("prob", e.predictedBullishProb)
                                    put("entry", e.entryPrice)
                                    put("eval", e.outcomeEvaluated)
                                    if (e.realizedReturnPct != null) put("ret", e.realizedReturnPct)
                                    if (e.brierError != null) put("brier", e.brierError)
                                    put("ts", e.createdAtMillis)
                                }
                            )
                        }
                    }
                )
            }

            val jsonText = root.toString()
            val compressed = gzipCompress(jsonText)
            val path = "cache_offloads/$deviceCacheId/tradepulse_cache_$nowMillis.json.gz"
            return OffloadArchivePayload(
                storagePath = path,
                compressedBytes = compressed,
                rawByteCount = jsonText.toByteArray(Charsets.UTF_8).size,
                candleCount = candles.size,
                episodeCount = episodes.size,
                createdAtMillis = nowMillis
            )
        }
    }

    fun getOrCreateAnonymizedCacheNodeId(): String {
        val existing = prefs.getString(KEY_DEVICE_CACHE_ID, null)
        if (!existing.isNullOrBlank()) return existing
        val created = "node_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        prefs.edit().putString(KEY_DEVICE_CACHE_ID, created).apply()
        return created
    }

    suspend fun measureLocalFootprint(): LocalCacheFootprint = withContext(Dispatchers.IO) {
        val dbBytes = estimateRoomAndDataStoreBytes()
        val diskBytes = estimateDirectoryBytes(appContext.cacheDir)
        val candleCount = runCatching { marketCacheDao.countCandles() }.getOrDefault(0)
        val episodeCount = runCatching { mlDao.countEpisodes() }.getOrDefault(0)
        val dbMb = dbBytes.toDouble() / (1024.0 * 1024.0)
        val diskMb = diskBytes.toDouble() / (1024.0 * 1024.0)
        LocalCacheFootprint(
            dbSizeMb = dbMb,
            diskCacheMb = diskMb,
            totalCacheMb = dbMb + diskMb,
            candleCount = candleCount,
            episodeCount = episodeCount
        )
    }

    suspend fun evaluateAndOffloadIfNeeded(
        reason: String = "periodic_maintenance",
        forceRun: Boolean = false
    ): CacheOffloadOutcome = withContext(Dispatchers.IO) {
        val before = measureLocalFootprint()
        val overSoft = before.exceedsSoftLimit(policy)
        val overHard = before.exceedsHardLimit(policy)

        if (!overSoft && !forceRun) {
            return@withContext CacheOffloadOutcome(
                performedWork = false,
                uploadedToFirebaseStorage = false,
                shouldRetry = false,
                offloadedCandles = 0,
                offloadedEpisodes = 0,
                prunedRows = 0,
                reclaimedDiskBytes = 0L,
                storagePath = null,
                beforeMb = before.totalCacheMb,
                afterMb = before.totalCacheMb,
                message = "Cache within healthy limits (${String.format(Locale.US, "%.2f", before.totalCacheMb)} MB)."
            )
        }

        CloudTrafficStatusBus.emit(
            phase = CloudTrafficPhase.PREPARING_TRANSFER,
            progress = 0.15f,
            titleId = "Menyiapkan Offload Cache",
            titleEn = "Preparing Cache Offload",
            detailId = "Memeriksa ukuran cache (${String.format(Locale.US, "%.2f", before.totalCacheMb)} MB)...",
            detailEn = "Inspecting cache footprint (${String.format(Locale.US, "%.2f", before.totalCacheMb)} MB)...",
            cacheMb = before.totalCacheMb
        )

        val excessCandleCount = (before.candleCount - policy.keepLocalCandlesAfterOffload)
            .coerceIn(0, policy.maxOffloadBatchCandles)
        val excessCandles = if (excessCandleCount > 0) {
            marketCacheDao.getOldestCandlesForOffload(excessCandleCount)
        } else emptyList()

        val excessEpisodes = if (before.episodeCount > policy.keepLocalEpisodesAfterOffload) {
            mlDao.getExcessEpisodesForOffload(
                keepLatest = policy.keepLocalEpisodesAfterOffload,
                maxBatch = policy.maxOffloadBatchEpisodes
            )
        } else emptyList()

        val weights = runCatching { mlDao.getWeights() }.getOrNull()
        val hasStructuredExcess = excessCandles.isNotEmpty() || excessEpisodes.isNotEmpty() || (forceRun && weights != null)

        var uploaded = false
        var archivedLocally = false
        var uploadedPath: String? = null
        var uploadFailedReason: String? = null

        if (hasStructuredExcess) {
            val payload = buildGzipOffloadArchive(
                deviceCacheId = getOrCreateAnonymizedCacheNodeId(),
                candles = excessCandles,
                episodes = excessEpisodes,
                weights = weights,
                reason = reason
            )
            val totalOffloadItems = payload.candleCount + payload.episodeCount
            CloudTrafficStatusBus.emit(
                phase = CloudTrafficPhase.OFFLOADING_TO_CLOUD,
                progress = 0.25f,
                titleId = "Menyiarkan Arsip Cache",
                titleEn = "Offloading Cache Archive",
                detailId = "Mengunggah ${payload.candleCount} bar & ${payload.episodeCount} log...",
                detailEn = "Uploading ${payload.candleCount} bars & ${payload.episodeCount} episodes...",
                cacheMb = before.totalCacheMb,
                offloadedCount = totalOffloadItems
            )
            val uploadResult = uploader.uploadGzipArchive(
                storagePath = payload.storagePath,
                compressedBytes = payload.compressedBytes,
                customMetadata = mapOf(
                    "trigger_reason" to reason,
                    "candles" to payload.candleCount.toString(),
                    "episodes" to payload.episodeCount.toString(),
                    "raw_bytes" to payload.rawByteCount.toString()
                ),
                onProgressFraction = { frac ->
                    val scaled = (0.25f + (frac.toFloat().coerceIn(0f, 1f) * 0.50f)).coerceIn(0.25f, 0.75f)
                    CloudTrafficStatusBus.emit(
                        phase = CloudTrafficPhase.OFFLOADING_TO_CLOUD,
                        progress = scaled,
                        titleId = "Menyiarkan Arsip Cache",
                        titleEn = "Offloading Cache Archive",
                        detailId = "Mengunggah ${payload.candleCount} bar & ${payload.episodeCount} log (${(frac * 100).toInt()}%)...",
                        detailEn = "Uploading ${payload.candleCount} bars & ${payload.episodeCount} episodes (${(frac * 100).toInt()}%)...",
                        cacheMb = before.totalCacheMb,
                        offloadedCount = totalOffloadItems
                    )
                }
            )

            when (uploadResult) {
                is CloudUploadResult.Uploaded -> {
                    uploaded = true
                    uploadedPath = uploadResult.storagePath
                    recordOffloadLedger(uploadResult.storagePath, uploadResult.bytesTransferred)
                    AppTelemetryStore.recordCloudOrAiExchange(
                        approxBytes = uploadResult.bytesTransferred.coerceAtLeast(512L)
                    )
                }
                is CloudUploadResult.LocalArchiveFallback -> {
                    archivedLocally = writeLocalGzipArchive(payload)
                    uploadedPath = if (archivedLocally) "local_archive/${payload.createdAtMillis}.json.gz" else null
                    uploadFailedReason = uploadResult.reason
                }
                is CloudUploadResult.TransientFailure -> {
                    uploadFailedReason = uploadResult.reason
                }
            }
        }

        // Prune local excess rows once safely archived (cloud or bounded local GZIP), OR if hard limit is breached
        // so intensive market analysis never suffers SQLite bloat or OOM jank.
        var prunedRows = 0
        var reclaimedDiskBytes = 0L
        val shouldPruneRoom = uploaded || archivedLocally || overHard
        val shouldTrimDiskCache = before.diskCacheMb >= policy.maxDiskCacheMb || overHard

        if (shouldPruneRoom || shouldTrimDiskCache) {
            CloudTrafficStatusBus.emit(
                phase = CloudTrafficPhase.COMPACTING_CACHE,
                progress = 0.85f,
                titleId = "Memadatkan Cache Lokal",
                titleEn = "Compacting Local Cache",
                detailId = "Membersihkan data usang agar tetap responsif...",
                detailEn = "Pruning aged entries for responsiveness...",
                cacheMb = before.totalCacheMb
            )

            if (shouldPruneRoom) {
                if (excessCandles.isNotEmpty()) {
                    prunedRows += runCatching {
                        marketCacheDao.pruneOldestCandlesByCount(excessCandles.size)
                    }.getOrDefault(0)
                }
                if (excessEpisodes.isNotEmpty()) {
                    prunedRows += runCatching {
                        mlDao.pruneOldEpisodes(keepLatest = policy.keepLocalEpisodesAfterOffload)
                    }.getOrDefault(0)
                }
                prunedRows += runCatching {
                    mlDao.pruneLowWeightTokens(keepTop = policy.keepTopTokenWeights)
                }.getOrDefault(0)
            }

            if (shouldTrimDiskCache) {
                reclaimedDiskBytes = trimDisposableDiskCaches(
                    targetMaxBytes = (policy.maxDiskCacheMb * 0.6 * 1024.0 * 1024.0).toLong()
                )
            }
        }

        val after = measureLocalFootprint()
        val afterStr = String.format(Locale.US, "%.1f MB", after.totalCacheMb.coerceAtLeast(0.1))

        val summaryNote = when {
            uploaded -> "Offloaded ${excessCandles.size} candles & ${excessEpisodes.size} logs to Firebase Storage; local cache $afterStr."
            prunedRows > 0 || reclaimedDiskBytes > 0L -> "Local emergency compaction freed $prunedRows rows; cloud upload queued for retry."
            uploadFailedReason != null -> "Firebase Storage offload deferred ($uploadFailedReason); will retry automatically."
            else -> "Cache maintenance completed; local cache $afterStr."
        }

        AdaptiveMlLearningEngine.recordAutonomousSyncTimestamps(
            syncEpochMs = System.currentTimeMillis(),
            dbSizeMb = after.dbSizeMb,
            compactedDelta = prunedRows
        )

        val didWork = uploaded || archivedLocally || prunedRows > 0 || reclaimedDiskBytes > 0L
        if (didWork || forceRun) {
            CloudTrafficStatusBus.emit(
                phase = CloudTrafficPhase.COMPLETED,
                progress = 1f,
                titleId = if (uploaded) "Offload Cache Selesai" else "Pemeliharaan Cache Selesai",
                titleEn = if (uploaded) "Cache Offload Complete" else "Cache Maintenance Complete",
                detailId = "Cache lokal $afterStr",
                detailEn = "Local cache $afterStr",
                cacheMb = after.totalCacheMb,
                offloadedCount = if (uploaded || archivedLocally) excessCandles.size else prunedRows
            )
            CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
                CloudTrafficStatusBus.clearAfterDelay(1_800L)
            }
        } else {
            CloudTrafficStatusBus.clearImmediately()
        }

        CacheOffloadOutcome(
            performedWork = didWork,
            uploadedToFirebaseStorage = uploaded,
            shouldRetry = hasStructuredExcess && !uploaded && !archivedLocally,
            offloadedCandles = if (uploaded || archivedLocally) excessCandles.size else 0,
            offloadedEpisodes = if (uploaded || archivedLocally) excessEpisodes.size else 0,
            prunedRows = prunedRows,
            reclaimedDiskBytes = reclaimedDiskBytes,
            storagePath = uploadedPath,
            beforeMb = before.totalCacheMb,
            afterMb = after.totalCacheMb,
            message = summaryNote
        )
    }

    private fun writeLocalGzipArchive(payload: OffloadArchivePayload): Boolean {
        return runCatching {
            val dir = File(appContext.filesDir, "cache_archives").apply { mkdirs() }
            val outFile = File(dir, "tradepulse_cache_${payload.createdAtMillis}.json.gz")
            outFile.writeBytes(payload.compressedBytes)
            // Keep at most 4 rotated compressed archives locally so disk stays lean
            val archives = dir.listFiles()
                ?.filter { it.isFile && it.name.endsWith(".json.gz") }
                ?.sortedByDescending { it.lastModified() }
                .orEmpty()
            archives.drop(4).forEach { stale -> runCatching { stale.delete() } }
            true
        }.getOrDefault(false)
    }

    private fun recordOffloadLedger(storagePath: String, bytesTransferred: Long) {
        val prevArchives = prefs.getInt(KEY_TOTAL_ARCHIVES, 0)
        val prevBytes = prefs.getLong(KEY_TOTAL_BYTES, 0L)
        prefs.edit()
            .putLong(KEY_LAST_OFFLOAD_MS, System.currentTimeMillis())
            .putInt(KEY_TOTAL_ARCHIVES, prevArchives + 1)
            .putLong(KEY_TOTAL_BYTES, prevBytes + bytesTransferred.coerceAtLeast(0L))
            .putString(KEY_LAST_PATH, storagePath)
            .apply()
    }

    private fun estimateRoomAndDataStoreBytes(): Long {
        val dbFile = appContext.getDatabasePath(DB_FILE_NAME)
        val walFile = appContext.getDatabasePath("$DB_FILE_NAME-wal")
        val shmFile = appContext.getDatabasePath("$DB_FILE_NAME-shm")
        val dsDir = File(appContext.filesDir, "datastore")
        return fileLengthSafe(dbFile) +
            fileLengthSafe(walFile) +
            fileLengthSafe(shmFile) +
            estimateDirectoryBytes(dsDir)
    }

    private fun trimDisposableDiskCaches(targetMaxBytes: Long): Long {
        val cacheRoot = appContext.cacheDir ?: return 0L
        val allFiles = collectFilesRecursively(cacheRoot)
            .sortedBy { it.lastModified() }
        var totalBytes = allFiles.sumOf { fileLengthSafe(it) }
        if (totalBytes <= targetMaxBytes) return 0L

        var freed = 0L
        for (file in allFiles) {
            if (totalBytes <= targetMaxBytes) break
            val size = fileLengthSafe(file)
            if (file.delete()) {
                totalBytes -= size
                freed += size
            }
        }
        return freed
    }

    private fun collectFilesRecursively(dir: File): List<File> {
        if (!dir.exists()) return emptyList()
        val out = mutableListOf<File>()
        val stack = ArrayDeque<File>()
        stack.add(dir)
        while (stack.isNotEmpty()) {
            val cur = stack.removeFirst()
            val children = cur.listFiles() ?: continue
            for (child in children) {
                if (child.isDirectory) stack.add(child) else out.add(child)
            }
        }
        return out
    }

    private fun estimateDirectoryBytes(dir: File?): Long {
        if (dir == null || !dir.exists()) return 0L
        return collectFilesRecursively(dir).sumOf { fileLengthSafe(it) }
    }

    private fun fileLengthSafe(file: File?): Long = if (file != null && file.exists()) file.length() else 0L
}
