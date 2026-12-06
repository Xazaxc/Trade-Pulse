package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.AiAssetSynthesis
import com.example.data.AiDataValidation
import com.example.data.AiRebalanceAdvice
import com.example.data.AiValidationStatus
import com.example.data.GroundedSource
import com.example.data.IndexSentimentItem
import com.example.data.MarketSentimentBias
import com.example.data.MarketSentimentReport
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

private val Context.aiInsightsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "trade_pulse_ai_insights_datastore"
)

data class CachedAiSynthesis(
    val synthesis: AiAssetSynthesis,
    val savedAtMillis: Long
)

data class CachedRebalanceAdvice(
    val advice: AiRebalanceAdvice,
    val signature: String,
    val savedAtMillis: Long
)

/**
 * Jetpack Preferences DataStore-backed persistent local cache for Asset Insights,
 * AI Price/Catalyst Validation, and Dashboard Market Sentiment.
 *
 * Asset Insights & AI Validation persist indefinitely across app restarts and asset revisits
 * with ZERO automatic expiration until the user explicitly triggers Refresh or Pull-to-Refresh.
 */
class AiResponseCacheStore(context: Context) {

    private val dataStore: DataStore<Preferences> = context.applicationContext.aiInsightsDataStore

    private val safePreferences: Flow<Preferences> = dataStore.data.catch { err ->
        if (err is IOException) {
            emit(emptyPreferences())
        } else {
            throw err
        }
    }

    fun observeCachedAssetCount(): Flow<Int> = safePreferences.map { prefs ->
        prefs.asMap().keys.count { it.name.startsWith(KEY_ASSET_PREFIX) }
    }

    suspend fun countTotalEntries(): Int = runCatching {
        safePreferences.first().asMap().size
    }.getOrDefault(0)

    suspend fun clearAllCache() {
        runCatching {
            dataStore.edit { it.clear() }
        }
    }

    /**
     * Loads persisted Asset Synthesis with its saved timestamp.
     * By default [maxAgeMillis] = [Long.MAX_VALUE] (persists until explicit manual Refresh).
     */
    suspend fun loadAssetSynthesisWithMeta(
        cacheKey: String,
        maxAgeMillis: Long = PERSISTENT_NO_EXPIRY_MS
    ): CachedAiSynthesis? {
        val prefKey = stringPreferencesKey("$KEY_ASSET_PREFIX$cacheKey")
        val raw = runCatching { safePreferences.first()[prefKey] }.getOrNull() ?: return null
        return parseAssetSynthesisWithMeta(raw, maxAgeMillis)
    }

    suspend fun loadAssetSynthesis(
        cacheKey: String,
        maxAgeMillis: Long = PERSISTENT_NO_EXPIRY_MS
    ): AiAssetSynthesis? {
        return loadAssetSynthesisWithMeta(cacheKey, maxAgeMillis)?.synthesis
    }

    suspend fun saveAssetSynthesis(cacheKey: String, synthesis: AiAssetSynthesis, savedAtMillis: Long = System.currentTimeMillis()) {
        runCatching {
            val serialized = serializeAssetSynthesis(synthesis, savedAtMillis)
            val prefKey = stringPreferencesKey("$KEY_ASSET_PREFIX$cacheKey")
            dataStore.edit { prefs ->
                prefs[prefKey] = serialized
                pruneKeysIfNeeded(prefs, KEY_ASSET_PREFIX, MAX_CACHED_ASSETS)
            }
        }
    }

    /**
     * Loads persisted AI Price/Catalyst Validation from DataStore without auto-expiration.
     * Returned instance always carries `fromCache = true`.
     */
    suspend fun loadAssetValidation(cacheKey: String): AiDataValidation? {
        val prefKey = stringPreferencesKey("$KEY_VALIDATION_PREFIX$cacheKey")
        val raw = runCatching { safePreferences.first()[prefKey] }.getOrNull() ?: return null
        return parseAssetValidation(raw)
    }

    suspend fun saveAssetValidation(cacheKey: String, validation: AiDataValidation) {
        runCatching {
            val serialized = serializeAssetValidation(validation)
            val prefKey = stringPreferencesKey("$KEY_VALIDATION_PREFIX$cacheKey")
            dataStore.edit { prefs ->
                prefs[prefKey] = serialized
                pruneKeysIfNeeded(prefs, KEY_VALIDATION_PREFIX, MAX_CACHED_ASSETS)
            }
        }
    }

    suspend fun loadDashboardSentiment(
        langCode: String,
        maxAgeMillis: Long = SENTIMENT_TTL_MS
    ): MarketSentimentReport? {
        val prefKey = stringPreferencesKey("$KEY_SENTIMENT_PREFIX$langCode")
        val raw = runCatching { safePreferences.first()[prefKey] }.getOrNull() ?: return null
        return parseDashboardSentiment(raw, maxAgeMillis)
    }

    suspend fun saveDashboardSentiment(langCode: String, report: MarketSentimentReport) {
        runCatching {
            val serialized = serializeDashboardSentiment(report)
            val prefKey = stringPreferencesKey("$KEY_SENTIMENT_PREFIX$langCode")
            dataStore.edit { prefs ->
                prefs[prefKey] = serialized
            }
        }
    }

    suspend fun loadRebalanceAdvice(langCode: String): CachedRebalanceAdvice? {
        val prefKey = stringPreferencesKey("$KEY_REBALANCE_PREFIX$langCode")
        val raw = runCatching { safePreferences.first()[prefKey] }.getOrNull() ?: return null
        return runCatching {
            val obj = JSONObject(raw)
            val savedAt = obj.optLong("savedAt", 0L)
            if (savedAt <= 0L) return@runCatching null
            val usedCloud = obj.optBoolean("usedCloudAi", false)
            CachedRebalanceAdvice(
                advice = AiRebalanceAdvice(
                    headlineStrategy = obj.optString("headlineStrategy"),
                    volatilityBrief = obj.optString("volatilityBrief"),
                    buySellSequence = obj.optString("buySellSequence"),
                    riskControl = obj.optString("riskControl"),
                    usedCloudAi = usedCloud,
                    engineLabel = obj.optString("engineLabel", ""),
                    fallbackReason = obj.optString("fallbackReason", "").ifBlank { null }
                ),
                signature = obj.optString("signature"),
                savedAtMillis = savedAt
            )
        }.getOrNull()
    }

    suspend fun saveRebalanceAdvice(
        langCode: String,
        signature: String,
        advice: AiRebalanceAdvice,
        savedAtMillis: Long = System.currentTimeMillis()
    ) {
        runCatching {
            val serialized = JSONObject().apply {
                put("savedAt", savedAtMillis)
                put("signature", signature)
                put("headlineStrategy", advice.headlineStrategy)
                put("volatilityBrief", advice.volatilityBrief)
                put("buySellSequence", advice.buySellSequence)
                put("riskControl", advice.riskControl)
                put("usedCloudAi", advice.usedCloudAi)
                put("engineLabel", advice.engineLabel)
                put("fallbackReason", advice.fallbackReason.orEmpty())
            }.toString()
            val prefKey = stringPreferencesKey("$KEY_REBALANCE_PREFIX$langCode")
            dataStore.edit { prefs ->
                prefs[prefKey] = serialized
            }
        }
    }

    private fun pruneKeysIfNeeded(
        prefs: androidx.datastore.preferences.core.MutablePreferences,
        prefix: String,
        maxEntries: Int
    ) {
        val keys = prefs.asMap().keys.filter { it.name.startsWith(prefix) }
        if (keys.size > maxEntries) {
            val orderedByAge = keys.map { key ->
                val rawJson = prefs[key] as? String
                val savedAt = runCatching {
                    JSONObject(rawJson ?: "{}").optLong("savedAt", 0L)
                }.getOrDefault(0L)
                key to savedAt
            }.sortedBy { it.second }

            orderedByAge.take(keys.size - maxEntries).forEach { (oldKey, _) ->
                prefs.remove(oldKey)
            }
        }
    }

    private fun parseAssetSynthesisWithMeta(raw: String, maxAgeMillis: Long): CachedAiSynthesis? {
        return runCatching {
            val obj = JSONObject(raw)
            val savedAt = obj.optLong("savedAt", 0L)
            if (savedAt <= 0L) return@runCatching null
            if (maxAgeMillis != PERSISTENT_NO_EXPIRY_MS && (System.currentTimeMillis() - savedAt) > maxAgeMillis) {
                return@runCatching null
            }
            val sourcesArr = obj.optJSONArray("sources") ?: JSONArray()
            val sources = buildList {
                for (i in 0 until sourcesArr.length()) {
                    val item = sourcesArr.optJSONObject(i) ?: continue
                    val title = item.optString("title")
                    val url = item.optString("url")
                    if (title.isNotBlank() && url.isNotBlank()) {
                        add(GroundedSource(title = title, url = url))
                    }
                }
            }
            CachedAiSynthesis(
                synthesis = AiAssetSynthesis(
                    headlineVerdict = obj.optString("headlineVerdict"),
                    executiveSummary = obj.optString("executiveSummary"),
                    catalystAndNews = obj.optString("catalystAndNews"),
                    technicalInsight = obj.optString("technicalInsight"),
                    actionPlan = obj.optString("actionPlan"),
                    riskGuard = obj.optString("riskGuard"),
                    sources = sources,
                    usedCloudAi = obj.optBoolean("usedCloudAi", false),
                    engineLabel = obj.optString("engineLabel", ""),
                    fallbackReason = obj.optString("fallbackReason", "").ifBlank { null }
                ),
                savedAtMillis = savedAt
            )
        }.getOrNull()
    }

    private fun serializeAssetSynthesis(synthesis: AiAssetSynthesis, savedAtMillis: Long): String {
        val sourcesArr = JSONArray()
        synthesis.sources.forEach { src ->
            sourcesArr.put(
                JSONObject().apply {
                    put("title", src.title)
                    put("url", src.url)
                }
            )
        }
        return JSONObject().apply {
            put("savedAt", savedAtMillis)
            put("headlineVerdict", synthesis.headlineVerdict)
            put("executiveSummary", synthesis.executiveSummary)
            put("catalystAndNews", synthesis.catalystAndNews)
            put("technicalInsight", synthesis.technicalInsight)
            put("actionPlan", synthesis.actionPlan)
            put("riskGuard", synthesis.riskGuard)
            put("sources", sourcesArr)
            put("usedCloudAi", synthesis.usedCloudAi)
            put("engineLabel", synthesis.engineLabel)
            put("fallbackReason", synthesis.fallbackReason.orEmpty())
        }.toString()
    }

    private fun parseAssetValidation(raw: String): AiDataValidation? {
        return runCatching {
            val obj = JSONObject(raw)
            val status = runCatching {
                AiValidationStatus.valueOf(obj.optString("status", "VERIFIED"))
            }.getOrDefault(AiValidationStatus.VERIFIED)
            val note = obj.optString("note")
            if (note.isBlank()) return@runCatching null
            AiDataValidation(
                status = status,
                note = note,
                checkedAt = obj.optString("checkedAt", ""),
                fromCache = true
            )
        }.getOrNull()
    }

    private fun serializeAssetValidation(validation: AiDataValidation): String {
        return JSONObject().apply {
            put("savedAt", System.currentTimeMillis())
            put("status", validation.status.name)
            put("note", validation.note)
            put("checkedAt", validation.checkedAt)
        }.toString()
    }

    private fun parseDashboardSentiment(raw: String, maxAgeMillis: Long): MarketSentimentReport? {
        return runCatching {
            val obj = JSONObject(raw)
            val savedAt = obj.optLong("savedAt", 0L)
            if (savedAt <= 0L) return@runCatching null
            if (maxAgeMillis != PERSISTENT_NO_EXPIRY_MS && (System.currentTimeMillis() - savedAt) > maxAgeMillis) {
                return@runCatching null
            }
            val bias = runCatching {
                MarketSentimentBias.valueOf(obj.optString("overallBias", "NEUTRAL"))
            }.getOrDefault(MarketSentimentBias.NEUTRAL)
            val indicesArr = obj.optJSONArray("indices") ?: JSONArray()
            val indices = buildList {
                for (i in 0 until indicesArr.length()) {
                    val it = indicesArr.optJSONObject(i) ?: continue
                    val itemBias = runCatching {
                        MarketSentimentBias.valueOf(it.optString("bias", "NEUTRAL"))
                    }.getOrDefault(MarketSentimentBias.NEUTRAL)
                    add(
                        IndexSentimentItem(
                            symbol = it.optString("symbol"),
                            label = it.optString("label"),
                            bias = itemBias,
                            score = it.optInt("score", 50)
                        )
                    )
                }
            }
            MarketSentimentReport(
                overallBias = bias,
                overallScore = obj.optInt("overallScore", 50),
                summary = obj.optString("summary"),
                indices = indices,
                analyzedHeadlineCount = obj.optInt("analyzedHeadlineCount", 0),
                updatedAtMillis = savedAt,
                usedCloudAi = obj.optBoolean("usedCloudAi", false),
                engineLabel = obj.optString("engineLabel", ""),
                fallbackReason = obj.optString("fallbackReason", "").ifBlank { null }
            )
        }.getOrNull()
    }

    private fun serializeDashboardSentiment(report: MarketSentimentReport): String {
        val indicesArr = JSONArray()
        report.indices.forEach { item ->
            indicesArr.put(
                JSONObject().apply {
                    put("symbol", item.symbol)
                    put("label", item.label)
                    put("bias", item.bias.name)
                    put("score", item.score)
                }
            )
        }
        return JSONObject().apply {
            put("savedAt", report.updatedAtMillis)
            put("overallBias", report.overallBias.name)
            put("overallScore", report.overallScore)
            put("summary", report.summary)
            put("analyzedHeadlineCount", report.analyzedHeadlineCount)
            put("indices", indicesArr)
            put("usedCloudAi", report.usedCloudAi)
            put("engineLabel", report.engineLabel)
            put("fallbackReason", report.fallbackReason.orEmpty())
        }.toString()
    }

    companion object {
        private const val KEY_ASSET_PREFIX = "asset_insight_"
        private const val KEY_VALIDATION_PREFIX = "asset_validation_"
        private const val KEY_SENTIMENT_PREFIX = "market_sentiment_"
        private const val KEY_REBALANCE_PREFIX = "portfolio_rebalance_"
        private const val MAX_CACHED_ASSETS = 60
        const val PERSISTENT_NO_EXPIRY_MS = Long.MAX_VALUE
        const val ASSET_SYNTHESIS_TTL_MS = Long.MAX_VALUE // Persists indefinitely until manual Refresh
        const val SENTIMENT_TTL_MS = 6 * 60 * 60_000L // 6 hours
    }
}
