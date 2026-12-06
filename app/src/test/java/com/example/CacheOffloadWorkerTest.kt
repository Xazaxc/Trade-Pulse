package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.workDataOf
import com.example.data.local.CacheLimitPolicy
import com.example.data.local.CloudArchiveUploader
import com.example.data.local.CloudTrafficPhase
import com.example.data.local.CloudTrafficStatusBus
import com.example.data.local.CloudUploadResult
import com.example.data.local.FirebaseCacheOffloadService
import com.example.data.local.HistoricalCandleEntity
import com.example.data.local.LocalCacheFootprint
import com.example.data.local.MlLearningEpisodeEntity
import com.example.data.local.MlModelWeightsEntity
import com.example.data.local.TradePulseDatabase
import com.example.worker.CacheOffloadWorker
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayInputStream
import java.util.zip.GZIPInputStream

@RunWith(RobolectricTestRunner::class)
class CacheOffloadWorkerTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        CloudTrafficStatusBus.clearImmediately()
        CacheOffloadWorker.testUploaderOverride = null
        CacheOffloadWorker.testPolicyOverride = null
    }

    @After
    fun tearDown() {
        CacheOffloadWorker.testUploaderOverride = null
        CacheOffloadWorker.testPolicyOverride = null
        CloudTrafficStatusBus.clearImmediately()
    }

    @Test
    fun cacheFootprintDetectsSoftAndHardLimitsAccurately() {
        val policy = CacheLimitPolicy(
            softDbLimitMb = 4.0,
            hardDbLimitMb = 8.0,
            maxLocalCandles = 3_500,
            maxLocalEpisodes = 100,
            maxDiskCacheMb = 14.0
        )

        val healthy = LocalCacheFootprint(
            dbSizeMb = 1.2,
            diskCacheMb = 2.0,
            totalCacheMb = 3.2,
            candleCount = 900,
            episodeCount = 30
        )
        assertFalse(healthy.exceedsSoftLimit(policy))
        assertFalse(healthy.exceedsHardLimit(policy))

        val overCandles = healthy.copy(candleCount = 3_650)
        assertTrue(overCandles.exceedsSoftLimit(policy))
        assertFalse(overCandles.exceedsHardLimit(policy))

        val criticalDb = healthy.copy(dbSizeMb = 8.5, totalCacheMb = 10.5)
        assertTrue(criticalDb.exceedsSoftLimit(policy))
        assertTrue(criticalDb.exceedsHardLimit(policy))
    }

    @Test
    fun gzipArchiveCompressesAndRoundTripsCandlesEpisodesAndWeightsWithoutPii() {
        val candles = List(40) { idx ->
            HistoricalCandleEntity(
                tvSymbol = "NASDAQ:NVDA",
                timeframe = "M6",
                timestampMillis = 1_760_000_000_000L + idx * 86_400_000L,
                label = "D$idx",
                open = 140.0 + idx,
                high = 142.0 + idx,
                low = 139.0 + idx,
                close = 141.0 + idx,
                volume = 1_500_000L + idx * 1_000L
            )
        }
        val episodes = List(12) { idx ->
            MlLearningEpisodeEntity(
                episodeId = "ep_$idx",
                sourceType = "ASSET_TECHNICAL",
                targetSymbol = "NVDA",
                intentLabel = "STRONG_BUY",
                depthLabel = "APP_SIGNAL",
                queryText = "NVDA signal $idx",
                predictedBullishProb = 0.68,
                entryPrice = 140.0 + idx,
                featureVectorCsv = "1.0,0.4,0.2,0.1,0.3,0.2,0.1,-0.1",
                userFeedbackScore = 0,
                critiqueReason = null,
                outcomeEvaluated = true,
                realizedReturnPct = 1.25,
                brierError = 0.08,
                createdAtMillis = 1_760_000_000_000L + idx * 3_600_000L,
                updatedAtMillis = 1_760_000_000_000L + idx * 3_600_000L
            )
        }
        val weights = MlModelWeightsEntity(
            modelKey = "global_quant_v1",
            featureWeightsCsv = "0.02,0.50,0.34,0.25,0.41,0.35,0.22,-0.20",
            expertWeightsCsv = "MICRO_VPIN:1.10",
            totalUpdates = 18,
            cumulativeBrierSum = 2.1,
            evaluatedEpisodes = 12,
            positiveFeedbackCount = 4,
            negativeFeedbackCount = 1,
            lastInternetSyncEpochMs = 1_760_050_000_000L,
            lastDailyLearnEpochMs = 1_760_050_000_000L,
            distilledKnowledgeSummary = "Constructive tech momentum",
            updatedAtMillis = 1_760_050_000_000L
        )

        val payload = FirebaseCacheOffloadService.buildGzipOffloadArchive(
            deviceCacheId = "node_test1234",
            candles = candles,
            episodes = episodes,
            weights = weights,
            reason = "intensive_market_analysis",
            nowMillis = 1_760_100_000_000L
        )

        assertTrue(payload.storagePath.startsWith("cache_offloads/node_test1234/"))
        assertTrue(payload.storagePath.endsWith(".json.gz"))
        assertTrue("GZIP must compress structured JSON significantly", payload.compressedBytes.size < payload.rawByteCount)
        assertEquals(40, payload.candleCount)
        assertEquals(12, payload.episodeCount)

        val decompressed = GZIPInputStream(ByteArrayInputStream(payload.compressedBytes))
            .bufferedReader(Charsets.UTF_8)
            .use { it.readText() }
        val json = JSONObject(decompressed)
        assertEquals(1, json.getInt("schemaVersion"))
        assertEquals(40, json.getJSONArray("archivedCandles").length())
        assertEquals(12, json.getJSONArray("archivedEpisodes").length())
        assertEquals("global_quant_v1", json.getJSONObject("modelCalibration").getString("modelKey"))
        assertFalse(decompressed.contains("email", ignoreCase = true))
    }

    @Test
    fun workerOffloadsExcessCandlesAndEpisodesToStorageThenPrunesRoom() = runBlocking {
        val db = TradePulseDatabase.getInstance(context)
        val candleDao = db.marketCacheDao()
        val mlDao = db.adaptiveMlDao()

        // Seed 25 historical candles and 14 learning episodes
        val seedCandles = List(25) { i ->
            HistoricalCandleEntity(
                tvSymbol = "NASDAQ:AAPL",
                timeframe = "M6",
                timestampMillis = 1_760_000_000_000L + i * 86_400_000L,
                label = "C$i",
                open = 210.0 + i,
                high = 212.0 + i,
                low = 208.0 + i,
                close = 211.0 + i,
                volume = 900_000L
            )
        }
        candleDao.replaceCandles("NASDAQ:AAPL", "M6", seedCandles)

        repeat(14) { i ->
            mlDao.upsertEpisode(
                MlLearningEpisodeEntity(
                    episodeId = "test_ep_$i",
                    sourceType = "ASSET_TECHNICAL",
                    targetSymbol = "AAPL",
                    intentLabel = "STRONG_BUY",
                    depthLabel = "APP_SIGNAL",
                    queryText = "AAPL analysis $i",
                    predictedBullishProb = 0.65,
                    entryPrice = 210.0 + i,
                    featureVectorCsv = "1.0,0.3,0.2,0.1,0.2,0.1,0.1,-0.1",
                    userFeedbackScore = 0,
                    critiqueReason = null,
                    outcomeEvaluated = true,
                    realizedReturnPct = 0.9,
                    brierError = 0.11,
                    createdAtMillis = 1_760_000_000_000L + i * 60_000L,
                    updatedAtMillis = 1_760_000_000_000L + i * 60_000L
                )
            )
        }

        var capturedPath = ""
        var capturedBytes = 0
        var progressCallbacks = 0
        CacheOffloadWorker.testUploaderOverride = object : CloudArchiveUploader {
            override suspend fun uploadGzipArchive(
                storagePath: String,
                compressedBytes: ByteArray,
                customMetadata: Map<String, String>,
                onProgressFraction: (Float) -> Unit
            ): CloudUploadResult {
                capturedPath = storagePath
                capturedBytes = compressedBytes.size
                onProgressFraction(0.5f)
                onProgressFraction(1.0f)
                progressCallbacks = 2
                return CloudUploadResult.Uploaded(storagePath, compressedBytes.size.toLong())
            }
        }
        CacheOffloadWorker.testPolicyOverride = CacheLimitPolicy(
            softDbLimitMb = 100.0,
            hardDbLimitMb = 200.0,
            maxLocalCandles = 20,
            keepLocalCandlesAfterOffload = 10,
            maxLocalEpisodes = 10,
            keepLocalEpisodesAfterOffload = 6,
            maxDiskCacheMb = 100.0
        )

        val worker = TestListenableWorkerBuilder<CacheOffloadWorker>(context)
            .setInputData(workDataOf(CacheOffloadWorker.KEY_TRIGGER_REASON to CacheOffloadWorker.REASON_INTENSIVE_ANALYSIS))
            .build()

        val result = worker.doWork()
        assertTrue("Worker should succeed on upload: $result", result is ListenableWorker.Result.Success)
        val out = (result as ListenableWorker.Result.Success).outputData
        assertTrue(out.getBoolean(CacheOffloadWorker.KEY_UPLOADED_TO_STORAGE, false))
        assertTrue(out.getInt(CacheOffloadWorker.KEY_OFFLOADED_CANDLES, 0) >= 15)
        assertTrue(out.getInt(CacheOffloadWorker.KEY_OFFLOADED_EPISODES, 0) >= 8)
        assertTrue(capturedPath.endsWith(".json.gz"))
        assertTrue(capturedBytes > 0)
        assertEquals(2, progressCallbacks)

        // Verify hot recent candles & episodes remain intact while excess was pruned
        assertEquals(10, candleDao.countCandles())
        assertEquals(6, mlDao.countEpisodes())
        val finalPhase = CloudTrafficStatusBus.status.value.phase
        assertTrue(
            "Expected COMPLETED or IDLE right after worker finishes, was $finalPhase",
            finalPhase == CloudTrafficPhase.COMPLETED || finalPhase == CloudTrafficPhase.IDLE
        )
    }

    @Test
    fun workerRetriesWithoutLosingLocalRowsOnTransientFirebaseStorageError() = runBlocking {
        val db = TradePulseDatabase.getInstance(context)
        val candleDao = db.marketCacheDao()
        candleDao.pruneOldCandles(Long.MAX_VALUE)

        // 15 candles: above softLimit (12), below hardLimit (12 * 1.4 = 16)
        val seedCandles = List(15) { i ->
            HistoricalCandleEntity(
                tvSymbol = "IDX:BBCA",
                timeframe = "M6",
                timestampMillis = 1_760_000_000_000L + i * 86_400_000L,
                label = "B$i",
                open = 9000.0 + i * 10,
                high = 9050.0 + i * 10,
                low = 8950.0 + i * 10,
                close = 9025.0 + i * 10,
                volume = 40_000_000L
            )
        }
        candleDao.replaceCandles("IDX:BBCA", "M6", seedCandles)
        val beforeCount = candleDao.countCandles()
        assertEquals(15, beforeCount)

        CacheOffloadWorker.testUploaderOverride = object : CloudArchiveUploader {
            override suspend fun uploadGzipArchive(
                storagePath: String,
                compressedBytes: ByteArray,
                customMetadata: Map<String, String>,
                onProgressFraction: (Float) -> Unit
            ): CloudUploadResult = CloudUploadResult.TransientFailure("Simulated network offline")
        }
        CacheOffloadWorker.testPolicyOverride = CacheLimitPolicy(
            softDbLimitMb = 100.0,
            hardDbLimitMb = 200.0,
            maxLocalCandles = 12,
            keepLocalCandlesAfterOffload = 8,
            maxLocalEpisodes = 200,
            keepLocalEpisodesAfterOffload = 150,
            maxDiskCacheMb = 100.0
        )

        val worker = TestListenableWorkerBuilder<CacheOffloadWorker>(context)
            .setRunAttemptCount(0)
            .build()

        val result = worker.doWork()
        assertEquals(ListenableWorker.Result.retry(), result)
        // Below hard limit -> local rows stay safely preserved until upload succeeds on retry
        assertEquals(beforeCount, candleDao.countCandles())
    }

    @Test
    fun workerPerformsEmergencyPruningWhenHardLimitBreachedOffline() = runBlocking {
        val db = TradePulseDatabase.getInstance(context)
        val candleDao = db.marketCacheDao()
        candleDao.pruneOldCandles(Long.MAX_VALUE)

        // 22 candles: above hardLimit (12 * 1.4 = 16) -> must compact locally even if offline
        val seedCandles = List(22) { i ->
            HistoricalCandleEntity(
                tvSymbol = "NYSE:V",
                timeframe = "M6",
                timestampMillis = 1_760_000_000_000L + i * 86_400_000L,
                label = "V$i",
                open = 300.0 + i,
                high = 302.0 + i,
                low = 298.0 + i,
                close = 301.0 + i,
                volume = 5_000_000L
            )
        }
        candleDao.replaceCandles("NYSE:V", "M6", seedCandles)

        CacheOffloadWorker.testUploaderOverride = object : CloudArchiveUploader {
            override suspend fun uploadGzipArchive(
                storagePath: String,
                compressedBytes: ByteArray,
                customMetadata: Map<String, String>,
                onProgressFraction: (Float) -> Unit
            ): CloudUploadResult = CloudUploadResult.TransientFailure("Offline during surge")
        }
        CacheOffloadWorker.testPolicyOverride = CacheLimitPolicy(
            softDbLimitMb = 100.0,
            hardDbLimitMb = 200.0,
            maxLocalCandles = 12,
            keepLocalCandlesAfterOffload = 8,
            maxLocalEpisodes = 200,
            keepLocalEpisodesAfterOffload = 150,
            maxDiskCacheMb = 100.0
        )

        val worker = TestListenableWorkerBuilder<CacheOffloadWorker>(context)
            .setRunAttemptCount(0)
            .build()

        val result = worker.doWork()
        assertEquals(ListenableWorker.Result.retry(), result)
        assertEquals(8, candleDao.countCandles())
    }

    @Test
    fun workerUsesLocalGzipArchiveFallbackWithoutRetryWhenUnauthenticated() = runBlocking {
        val db = TradePulseDatabase.getInstance(context)
        val candleDao = db.marketCacheDao()
        candleDao.pruneOldCandles(Long.MAX_VALUE)

        val seedCandles = List(16) { i ->
            HistoricalCandleEntity(
                tvSymbol = "NASDAQ:MSFT",
                timeframe = "M6",
                timestampMillis = 1_760_000_000_000L + i * 86_400_000L,
                label = "M$i",
                open = 410.0 + i,
                high = 412.0 + i,
                low = 408.0 + i,
                close = 411.0 + i,
                volume = 3_000_000L
            )
        }
        candleDao.replaceCandles("NASDAQ:MSFT", "M6", seedCandles)

        CacheOffloadWorker.testUploaderOverride = object : CloudArchiveUploader {
            override suspend fun uploadGzipArchive(
                storagePath: String,
                compressedBytes: ByteArray,
                customMetadata: Map<String, String>,
                onProgressFraction: (Float) -> Unit
            ): CloudUploadResult = CloudUploadResult.LocalArchiveFallback("Unauthenticated session")
        }
        CacheOffloadWorker.testPolicyOverride = CacheLimitPolicy(
            softDbLimitMb = 100.0,
            hardDbLimitMb = 200.0,
            maxLocalCandles = 12,
            keepLocalCandlesAfterOffload = 8,
            maxLocalEpisodes = 200,
            keepLocalEpisodesAfterOffload = 150,
            maxDiskCacheMb = 100.0
        )

        val worker = TestListenableWorkerBuilder<CacheOffloadWorker>(context)
            .setRunAttemptCount(0)
            .build()

        val result = worker.doWork()
        assertTrue("Worker should succeed with local archive fallback: $result", result is ListenableWorker.Result.Success)
        val out = (result as ListenableWorker.Result.Success).outputData
        assertFalse(out.getBoolean(CacheOffloadWorker.KEY_UPLOADED_TO_STORAGE, true))
        assertTrue(out.getBoolean(CacheOffloadWorker.KEY_PERFORMED_WORK, false))
        assertEquals(8, candleDao.countCandles())
    }
}
