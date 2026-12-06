package com.example.data.local

import android.content.Context
import com.example.domain.Candle
import com.example.domain.StrategyMode
import com.example.domain.TechnicalAnalysisResult
import com.example.util.AppLanguage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Collections
import java.util.Locale
import kotlin.math.roundToLong

/**
 * Two-tier (L1 in-memory LRU + L2 Room SQLite) cache repository for computed 19-module
 * [TechnicalAnalysisResult] snapshots. Allows reopened assets and offline views to hydrate
 * instantaneously without redundant quantitative re-computation while invalidating automatically
 * whenever candle series or headline sentiment meaningfully changes.
 */
class TechnicalAnalysisCacheRepository(context: Context) {

    private val dao: TechnicalAnalysisCacheDao by lazy {
        TradePulseDatabase.getInstance(context.applicationContext).technicalAnalysisCacheDao()
    }

    private data class MemoryEntry(
        val signature: String,
        val computedAtMillis: Long,
        val result: TechnicalAnalysisResult
    )

    private val l1Cache: MutableMap<String, MemoryEntry> = Collections.synchronizedMap(
        object : LinkedHashMap<String, MemoryEntry>(48, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, MemoryEntry>?): Boolean {
                return size > MAX_L1_ENTRIES
            }
        }
    )

    companion object {
        private const val MAX_L1_ENTRIES = 48
        private const val DEFAULT_MAX_AGE_MS = 24L * 60L * 60L * 1000L
        private const val PRUNE_AGE_MS = 7L * 24L * 60L * 60L * 1000L

        fun buildCacheKey(
            tvSymbol: String,
            mode: StrategyMode,
            language: AppLanguage
        ): String = "${tvSymbol.trim().uppercase(Locale.US)}_${mode.name}_${language.code}"

        /**
         * Produces a deterministic cache signature for a candle series + sentiment state so any
         * new bar, live candle close/high/low/volume change, or sentiment shift triggers recomputation.
         */
        fun buildCandleSignature(
            candles: List<Candle>,
            newsSentimentScore: Double?
        ): String {
            if (candles.isEmpty()) return "EMPTY"
            val first = candles.first()
            val last = candles.last()
            val sentBucket = if (newsSentimentScore != null && newsSentimentScore.isFinite()) {
                (newsSentimentScore * 100.0).roundToLong().toString()
            } else {
                "NONE"
            }
            return buildString(96) {
                append(candles.size)
                append('|')
                append(first.timestampMillis)
                append('|')
                append(last.timestampMillis)
                append('|')
                append(formatDoubleKey(last.open))
                append('|')
                append(formatDoubleKey(last.high))
                append('|')
                append(formatDoubleKey(last.low))
                append('|')
                append(formatDoubleKey(last.close))
                append('|')
                append(last.volume)
                append('|')
                append(sentBucket)
            }
        }

        private fun formatDoubleKey(v: Double): String {
            if (!v.isFinite()) return "0"
            return String.format(Locale.US, "%.6f", v)
        }
    }

    suspend fun getCachedIfValid(
        tvSymbol: String,
        mode: StrategyMode,
        language: AppLanguage,
        candles: List<Candle>,
        newsSentimentScore: Double?,
        maxAgeMs: Long = DEFAULT_MAX_AGE_MS
    ): Pair<Long, TechnicalAnalysisResult>? {
        if (candles.isEmpty()) return null
        val key = buildCacheKey(tvSymbol, mode, language)
        val expectedSig = buildCandleSignature(candles, newsSentimentScore)
        val now = System.currentTimeMillis()

        synchronized(l1Cache) {
            val hit = l1Cache[key]
            if (hit != null && hit.signature == expectedSig && (now - hit.computedAtMillis) <= maxAgeMs) {
                return hit.computedAtMillis to hit.result
            }
        }

        return withContext(Dispatchers.IO) {
            val entity = runCatching { dao.getByKey(key) }.getOrNull() ?: return@withContext null
            if (entity.candleSignature != expectedSig || (now - entity.computedAtMillis) > maxAgeMs) {
                return@withContext null
            }
            val decoded = TechnicalAnalysisCodec.fromJson(entity.payloadJson) ?: return@withContext null
            synchronized(l1Cache) {
                l1Cache[key] = MemoryEntry(
                    signature = entity.candleSignature,
                    computedAtMillis = entity.computedAtMillis,
                    result = decoded
                )
            }
            entity.computedAtMillis to decoded
        }
    }

    suspend fun put(
        tvSymbol: String,
        mode: StrategyMode,
        language: AppLanguage,
        candles: List<Candle>,
        newsSentimentScore: Double?,
        result: TechnicalAnalysisResult,
        computedAtMillis: Long = System.currentTimeMillis()
    ) {
        if (candles.isEmpty()) return
        val key = buildCacheKey(tvSymbol, mode, language)
        val sig = buildCandleSignature(candles, newsSentimentScore)
        synchronized(l1Cache) {
            l1Cache[key] = MemoryEntry(
                signature = sig,
                computedAtMillis = computedAtMillis,
                result = result
            )
        }
        withContext(Dispatchers.IO) {
            runCatching {
                val payload = TechnicalAnalysisCodec.toJson(result)
                dao.upsert(
                    CachedTechnicalAnalysisEntity(
                        cacheKey = key,
                        tvSymbol = tvSymbol.trim().uppercase(Locale.US),
                        strategyMode = mode.name,
                        languageCode = language.code,
                        candleSignature = sig,
                        payloadJson = payload,
                        computedAtMillis = computedAtMillis
                    )
                )
                dao.pruneOlderThan(computedAtMillis - PRUNE_AGE_MS)
            }
        }
    }

    suspend fun countPersisted(): Int = withContext(Dispatchers.IO) {
        runCatching { dao.count() }.getOrDefault(0)
    }

    suspend fun clearAll() {
        synchronized(l1Cache) {
            l1Cache.clear()
        }
        withContext(Dispatchers.IO) {
            runCatching { dao.deleteAll() }
        }
    }
}
