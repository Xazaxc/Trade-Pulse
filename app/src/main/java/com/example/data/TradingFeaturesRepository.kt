package com.example.data

import android.content.Context
import android.content.SharedPreferences
import androidx.annotation.Keep
import com.example.R
import com.example.domain.CognitivePsychologyEngine
import com.example.domain.JournalEntryRecord
import com.example.domain.PredictionDirection
import com.example.domain.PricePredictionRecord
import com.example.domain.TradePsychologyTag
import com.example.domain.TradingJournalAnalyticsEngine
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.ServerTimestamp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class PriceAlertType(val labelId: String, val labelEn: String) {
    PRICE_ABOVE("Harga Tembus Atas (Resistance)", "Price Crosses Above (Resistance)"),
    PRICE_BELOW("Harga Tembus Bawah (Support)", "Price Crosses Below (Support)"),
    RSI_OVERBOUGHT("RSI Jenuh Beli (Overbought)", "RSI Overbought Zone"),
    RSI_OVERSOLD("RSI Jenuh Jual (Oversold)", "RSI Oversold Zone"),
    VOLUME_BREAKOUT("Breakout Volume (x Rata-rata)", "Volume Breakout (x Avg)");

    companion object {
        fun fromRaw(raw: String?): PriceAlertType {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PRICE_ABOVE
        }
    }
}

enum class ChartDrawingType(val labelId: String, val labelEn: String) {
    TRENDLINE("Trendline", "Trendline"),
    HORIZONTAL_SR("Support / Resistance", "Horizontal S/R"),
    FIBONACCI("Fibonacci", "Fibonacci");

    companion object {
        fun fromRaw(raw: String?): ChartDrawingType {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: TRENDLINE
        }
    }
}

@Keep
@IgnoreExtraProperties
data class PriceAlertRule(
    @DocumentId val id: String = "",
    val userId: String = "local",
    val symbol: String = "",
    val tvSymbol: String = "",
    val dataSymbol: String = "",
    val displayName: String = "",
    val category: String = AssetCategory.US_STOCK.name,
    val alertType: String = PriceAlertType.PRICE_ABOVE.name,
    val threshold: Double = 0.0,
    val enabled: Boolean = true,
    val triggeredCount: Int = 0,
    val lastTriggeredAtMillis: Long = 0L,
    val note: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun alertTypeEnum(): PriceAlertType = PriceAlertType.fromRaw(alertType)

    fun toResolvedAsset(): ResolvedAsset {
        val existing = SymbolResolver.POPULAR_ASSETS_INDEX.find { it.tvSymbol == tvSymbol || it.symbol == symbol }
        if (existing != null) return existing
        return SymbolResolver.resolveAssetSymbol(tvSymbol.ifBlank { symbol })
    }
}

@Keep
@IgnoreExtraProperties
data class ChartDrawingObject(
    @DocumentId val id: String = "",
    val userId: String = "local",
    val symbol: String = "",
    val tvSymbol: String = "",
    val timeframe: String = "6M",
    val drawingType: String = ChartDrawingType.TRENDLINE.name,
    val startTimeMillis: Long = 0L,
    val startPrice: Double = 0.0,
    val endTimeMillis: Long = 0L,
    val endPrice: Double = 0.0,
    val label: String? = null,
    val colorHex: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun drawingTypeEnum(): ChartDrawingType = ChartDrawingType.fromRaw(drawingType)
}

@Keep
@IgnoreExtraProperties
data class TradingJournalEntry(
    @DocumentId val id: String = "",
    val userId: String = "local",
    val symbol: String = "",
    val tvSymbol: String = "",
    val direction: String = "LONG",
    val entryPrice: Double = 0.0,
    val exitPrice: Double? = null,
    val quantity: Double = 1.0,
    val pnlPercent: Double = 0.0,
    val entryReason: String = "",
    val exitReason: String? = null,
    val psychologyTag: String = TradePsychologyTag.DISCIPLINED.name,
    val appSignalAtEntry: String = "UNKNOWN",
    val appScoreAtEntry: Int = 50,
    val followedAppSignal: Boolean = false,
    val status: String = "OPEN",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toAnalyticsRecord(): JournalEntryRecord = JournalEntryRecord(
        id = id,
        symbol = symbol,
        tvSymbol = tvSymbol,
        direction = direction,
        entryPrice = entryPrice,
        exitPrice = exitPrice,
        quantity = quantity,
        pnlPercent = pnlPercent,
        entryReason = entryReason,
        exitReason = exitReason,
        psychologyTag = TradePsychologyTag.fromRaw(psychologyTag),
        appSignalAtEntry = appSignalAtEntry,
        appScoreAtEntry = appScoreAtEntry,
        followedAppSignal = followedAppSignal,
        status = status,
        createdAtMillis = createdAt?.toDate()?.time ?: System.currentTimeMillis()
    )
}

/**
 * Cloud-synced repository for Price Alerts, Chart Drawings, and Trading Journal Entries.
 *
 * - Authenticated users (Google Sign-In via FirebaseAuth) persist in real time under:
 *   `/users/{uid}/priceAlerts/{alertId}`
 *   `/users/{uid}/chartDrawings/{drawingId}`
 *   `/users/{uid}/journalEntries/{entryId}`
 * - Always mirrors active alerts locally in SharedPreferences so background WorkManager
 *   alert checks work reliably even after process restart.
 * - Unauthenticated users stay cleanly device-local without touching Firestore.
 */
class TradingFeaturesRepository(
    context: Context,
    firestoreInstance: FirebaseFirestore? = null,
    firebaseAuthInstance: FirebaseAuth? = null,
    private val useDefaultFirebaseProviders: Boolean = (firestoreInstance == null && firebaseAuthInstance == null)
) {
    private val appContext: Context = context.applicationContext
    private val firestore: FirebaseFirestore? by lazy {
        firestoreInstance ?: if (useDefaultFirebaseProviders) {
            runCatching {
                FirebaseFirestore.getInstance(appContext.getString(R.string.firestore_database_id))
            }.getOrNull()
        } else null
    }
    private val firebaseAuth: FirebaseAuth? by lazy {
        firebaseAuthInstance ?: if (useDefaultFirebaseProviders) {
            runCatching { FirebaseAuth.getInstance() }.getOrNull()
        } else null
    }

    private val prefs: SharedPreferences by lazy {
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private val localAlertsFlow = MutableStateFlow<List<PriceAlertRule>>(emptyList())
    private val localDrawingsFlow = MutableStateFlow<List<ChartDrawingObject>>(emptyList())
    private val localJournalFlow = MutableStateFlow<List<TradingJournalEntry>>(emptyList())
    private val localPsychAnswersFlow = MutableStateFlow<Map<String, String>>(emptyMap())
    private val localPredictionsFlow = MutableStateFlow<List<PricePredictionRecord>>(emptyList())

    // Cursor-pagination state for large collections (`journalEntries` & `pricePredictions`)
    private val olderJournalPagesFlow = MutableStateFlow<List<TradingJournalEntry>>(emptyList())
    private val _hasMoreJournalEntries = MutableStateFlow(false)
    val hasMoreJournalEntries: StateFlow<Boolean> = _hasMoreJournalEntries.asStateFlow()
    private val _isLoadingMoreJournal = MutableStateFlow(false)
    val isLoadingMoreJournal: StateFlow<Boolean> = _isLoadingMoreJournal.asStateFlow()
    @Volatile private var lastJournalCursor: DocumentSnapshot? = null
    @Volatile private var journalPagesExhausted = false

    private val olderPredictionPagesFlow = MutableStateFlow<List<PricePredictionRecord>>(emptyList())
    private val _hasMorePredictions = MutableStateFlow(false)
    val hasMorePredictions: StateFlow<Boolean> = _hasMorePredictions.asStateFlow()
    private val _isLoadingMorePredictions = MutableStateFlow(false)
    val isLoadingMorePredictions: StateFlow<Boolean> = _isLoadingMorePredictions.asStateFlow()
    @Volatile private var lastPredictionCursor: DocumentSnapshot? = null
    @Volatile private var predictionPagesExhausted = false

    private val prefChangeListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        when (key) {
            KEY_PSYCH_ANSWERS_JSON -> localPsychAnswersFlow.value = loadLocalPsychAnswers()
            KEY_PSYCH_PREDICTIONS_JSON -> localPredictionsFlow.value = loadLocalPredictions()
            KEY_ALERTS_JSON -> localAlertsFlow.value = loadLocalAlerts()
            KEY_DRAWINGS_JSON -> localDrawingsFlow.value = loadLocalDrawings()
            KEY_JOURNAL_JSON -> localJournalFlow.value = loadLocalJournal()
        }
    }

    init {
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO).launch {
            localAlertsFlow.value = loadLocalAlerts()
            localDrawingsFlow.value = loadLocalDrawings()
            localJournalFlow.value = loadLocalJournal()
            localPsychAnswersFlow.value = loadLocalPsychAnswers()
            localPredictionsFlow.value = loadLocalPredictions()
            prefs.registerOnSharedPreferenceChangeListener(prefChangeListener)
        }
    }

    companion object {
        const val PREFS_NAME = "tradepulse_advanced_features_store"
        private const val KEY_ALERTS_JSON = "price_alerts_json_v1"
        private const val KEY_DRAWINGS_JSON = "chart_drawings_json_v1"
        private const val KEY_JOURNAL_JSON = "journal_entries_json_v1"
        const val KEY_PSYCH_ANSWERS_JSON = "psychology_answers_json_v1"
        const val KEY_PSYCH_PREDICTIONS_JSON = "psychology_predictions_json_v1"
        const val DEFAULT_PSYCH_PROFILE_DOC_ID = "default"

        const val ALERTS_QUERY_LIMIT = 80L
        const val DRAWINGS_QUERY_LIMIT = 50L
        const val JOURNAL_PAGE_SIZE = 25L
        const val PREDICTIONS_PAGE_SIZE = 25L

        private val VALID_SIGNALS = setOf("STRONG_BUY", "WAIT_AND_SEE", "AVOID", "UNKNOWN")
        private val VALID_DIRECTIONS = setOf("LONG", "SHORT")
        private val VALID_STATUSES = setOf("OPEN", "CLOSED")

        fun normalizeSignal(raw: String?): String {
            val u = raw?.trim()?.uppercase().orEmpty()
            return if (u in VALID_SIGNALS) u else "UNKNOWN"
        }

        fun normalizeDirection(raw: String?): String {
            val u = raw?.trim()?.uppercase().orEmpty()
            return if (u in VALID_DIRECTIONS) u else "LONG"
        }

        fun buildCreateAlertPayload(
            uid: String,
            asset: ResolvedAsset,
            alertType: PriceAlertType,
            threshold: Double,
            note: String?
        ): Map<String, Any> {
            val cleanNote = note?.trim()?.take(200)?.takeIf { it.isNotEmpty() }
            return buildMap {
                put("userId", uid)
                put("symbol", asset.symbol.trim().take(20).ifBlank { "ASSET" })
                put("tvSymbol", asset.tvSymbol.trim().take(40).ifBlank { asset.symbol.take(40) })
                put("dataSymbol", asset.dataSymbol.trim().take(30).ifBlank { asset.symbol.take(30) })
                put("displayName", asset.displayName.trim().take(100).ifBlank { asset.symbol.take(100) })
                put("category", PortfolioRepository.normalizeValidCategory(asset.category.name))
                put("alertType", alertType.name)
                put("threshold", threshold)
                put("enabled", true)
                put("triggeredCount", 0)
                put("lastTriggeredAtMillis", 0L)
                if (cleanNote != null) put("note", cleanNote)
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
        }

        fun buildCreateDrawingPayload(
            uid: String,
            asset: ResolvedAsset,
            timeframe: String,
            drawingType: ChartDrawingType,
            startTimeMillis: Long,
            startPrice: Double,
            endTimeMillis: Long,
            endPrice: Double,
            label: String?,
            colorHex: String?
        ): Map<String, Any> {
            val cleanLabel = label?.trim()?.take(60)?.takeIf { it.isNotEmpty() }
            val cleanColor = colorHex?.trim()?.take(16)?.takeIf { it.length >= 4 }
            return buildMap {
                put("userId", uid)
                put("symbol", asset.symbol.trim().take(20).ifBlank { "ASSET" })
                put("tvSymbol", asset.tvSymbol.trim().take(40).ifBlank { asset.symbol.take(40) })
                put("timeframe", timeframe.trim().take(16).ifBlank { "6M" })
                put("drawingType", drawingType.name)
                put("startTimeMillis", startTimeMillis.coerceAtLeast(0L))
                put("startPrice", startPrice)
                put("endTimeMillis", endTimeMillis.coerceAtLeast(0L))
                put("endPrice", endPrice)
                if (cleanLabel != null) put("label", cleanLabel)
                if (cleanColor != null) put("colorHex", cleanColor)
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
        }

        fun buildCreateJournalPayload(
            uid: String,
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
        ): Map<String, Any> {
            val dir = normalizeDirection(direction)
            val sig = normalizeSignal(appSignalAtEntry)
            val validExit = exitPrice?.takeIf { it.isFinite() && it > 0.0 && it <= 100_000_000_000.0 }
            val status = if (validExit != null) "CLOSED" else "OPEN"
            val pnlPct = if (validExit != null) {
                TradingJournalAnalyticsEngine.computePnlPercent(dir, entryPrice, validExit)
            } else 0.0
            val cleanExitReason = exitReason?.trim()?.take(300)?.takeIf { it.isNotEmpty() }
            return buildMap {
                put("userId", uid)
                put("symbol", asset.symbol.trim().take(20).ifBlank { "ASSET" })
                put("tvSymbol", asset.tvSymbol.trim().take(40).ifBlank { asset.symbol.take(40) })
                put("direction", dir)
                put("entryPrice", entryPrice)
                if (validExit != null) put("exitPrice", validExit)
                put("quantity", quantity)
                put("pnlPercent", pnlPct)
                put("entryReason", entryReason.trim().take(300).ifBlank { "Entry setup" })
                if (cleanExitReason != null) put("exitReason", cleanExitReason)
                put("psychologyTag", psychologyTag.name)
                put("appSignalAtEntry", sig)
                put("appScoreAtEntry", appScoreAtEntry.coerceIn(0, 100))
                put("followedAppSignal", TradingJournalAnalyticsEngine.checkSignalAlignment(dir, sig))
                put("status", status)
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
        }

        fun serializePsychAnswersJson(answers: Map<String, String>): String {
            val obj = JSONObject()
            answers.entries
                .sortedBy { it.key }
                .forEach { (k, v) ->
                    if (k.isNotBlank() && v.isNotBlank() && obj.toString().length < 7900) {
                        obj.put(k.trim().take(64), v.trim().take(64))
                    }
                }
            return obj.toString().take(8192).ifBlank { "{}" }
        }

        fun parsePsychAnswersJson(raw: String?): Map<String, String> {
            if (raw.isNullOrBlank()) return emptyMap()
            return runCatching {
                val obj = JSONObject(raw)
                buildMap {
                    val keys = obj.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        val value = obj.optString(key)
                        if (key.isNotBlank() && value.isNotBlank()) put(key, value)
                    }
                }
            }.getOrDefault(emptyMap())
        }

        fun serializePredictionsJson(items: List<PricePredictionRecord>): String {
            val arr = JSONArray()
            items.take(60).forEach { p ->
                arr.put(
                    JSONObject().apply {
                        put("id", p.id)
                        put("symbol", p.symbol)
                        put("tvSymbol", p.tvSymbol)
                        put("startPrice", p.startPrice)
                        put("predictedDirection", p.predictedDirection.name)
                        put("confidencePct", p.confidencePct)
                        put("rationale", p.rationale)
                        put("appSignalAtPrediction", p.appSignalAtPrediction)
                        put("createdAtMillis", p.createdAtMillis)
                        if (p.evaluatedPrice != null) put("evaluatedPrice", p.evaluatedPrice)
                        if (p.actualMovePct != null) put("actualMovePct", p.actualMovePct)
                        if (p.wasAccurate != null) put("wasAccurate", p.wasAccurate)
                    }
                )
            }
            return arr.toString()
        }

        fun parsePredictionsJson(raw: String?): List<PricePredictionRecord> {
            if (raw.isNullOrBlank()) return emptyList()
            return runCatching {
                val arr = JSONArray(raw)
                buildList {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val sp = o.optDouble("startPrice", 0.0)
                        if (!sp.isFinite() || sp <= 0.0) continue
                        val evalPrice = if (o.has("evaluatedPrice")) o.optDouble("evaluatedPrice").takeIf { it.isFinite() && it > 0.0 } else null
                        val movePct = if (o.has("actualMovePct")) o.optDouble("actualMovePct").takeIf { it.isFinite() } else null
                        val accurate = if (o.has("wasAccurate")) o.optBoolean("wasAccurate") else null
                        add(
                            PricePredictionRecord(
                                id = o.optString("id"),
                                symbol = o.optString("symbol"),
                                tvSymbol = o.optString("tvSymbol"),
                                startPrice = sp,
                                predictedDirection = PredictionDirection.fromRaw(o.optString("predictedDirection")),
                                confidencePct = o.optInt("confidencePct", 65).coerceIn(50, 95),
                                rationale = o.optString("rationale"),
                                appSignalAtPrediction = normalizeSignal(o.optString("appSignalAtPrediction")),
                                createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis()),
                                evaluatedPrice = evalPrice,
                                actualMovePct = movePct,
                                wasAccurate = accurate
                            )
                        )
                    }
                }
            }.getOrDefault(emptyList())
        }

        fun buildCreatePsychologyProfilePayload(
            uid: String,
            answers: Map<String, String>
        ): Map<String, Any> {
            val json = serializePsychAnswersJson(answers)
            return mapOf(
                "userId" to uid,
                "answersJson" to json,
                "answeredCount" to answers.size.coerceIn(0, 100),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        }

        fun buildUpdatePsychologyProfilePayload(
            answers: Map<String, String>
        ): Map<String, Any> {
            val json = serializePsychAnswersJson(answers)
            return mapOf(
                "answersJson" to json,
                "answeredCount" to answers.size.coerceIn(0, 100),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        }

        fun buildCreatePredictionPayload(
            uid: String,
            record: PricePredictionRecord
        ): Map<String, Any> {
            val safeStart = record.startPrice.takeIf { it.isFinite() && it > 0.0 && it <= 100_000_000_000.0 } ?: 1.0
            val safeConf = record.confidencePct.coerceIn(50, 95)
            val safeSignal = normalizeSignal(record.appSignalAtPrediction)
            val safeEval = record.evaluatedPrice?.takeIf { it.isFinite() && it > 0.0 && it <= 100_000_000_000.0 }
            val safeMove = record.actualMovePct?.takeIf { it.isFinite() && it >= -100_000.0 && it <= 100_000.0 }
            return buildMap {
                put("userId", uid)
                put("symbol", record.symbol.trim().take(20).ifBlank { "ASSET" })
                put("tvSymbol", record.tvSymbol.trim().take(40).ifBlank { record.symbol.take(40).ifBlank { "ASSET" } })
                put("startPrice", safeStart)
                put("predictedDirection", record.predictedDirection.name)
                put("confidencePct", safeConf)
                put("rationale", record.rationale.trim().take(200))
                put("appSignalAtPrediction", safeSignal)
                put("createdAtMillis", record.createdAtMillis.coerceAtLeast(0L))
                if (safeEval != null) put("evaluatedPrice", safeEval)
                if (safeMove != null) put("actualMovePct", safeMove)
                if (record.wasAccurate != null) put("wasAccurate", record.wasAccurate)
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
        }

        fun buildEvaluatePredictionPayload(
            record: PricePredictionRecord
        ): Map<String, Any> {
            val safeEval = record.evaluatedPrice?.takeIf { it.isFinite() && it > 0.0 && it <= 100_000_000_000.0 }
            val safeMove = record.actualMovePct?.takeIf { it.isFinite() && it >= -100_000.0 && it <= 100_000.0 }
            return buildMap {
                if (safeEval != null) put("evaluatedPrice", safeEval)
                if (safeMove != null) put("actualMovePct", safeMove)
                if (record.wasAccurate != null) put("wasAccurate", record.wasAccurate)
                put("updatedAt", FieldValue.serverTimestamp())
            }
        }
    }

    private fun observeAuthUid(): Flow<String?> = callbackFlow {
        val auth = withContext(Dispatchers.IO) { firebaseAuth }
        if (auth == null) {
            trySend(null)
            awaitClose { }
            return@callbackFlow
        }
        val listener = FirebaseAuth.AuthStateListener { trySend(it.currentUser?.uid) }
        auth.addAuthStateListener(listener)
        trySend(auth.currentUser?.uid)
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    // ==================== 1. PRICE ALERTS ====================

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observePriceAlerts(): Flow<List<PriceAlertRule>> = flow {
        val (db, auth) = withContext(Dispatchers.IO) { firestore to firebaseAuth }
        if (db == null || auth == null) {
            emitAll(localAlertsFlow)
            return@flow
        }
        emitAll(
            observeAuthUid().flatMapLatest { uid ->
                if (uid.isNullOrBlank()) {
                    localAlertsFlow
                } else {
                    observeCloudPriceAlerts(db, uid)
                }
            }
        )
    }

    private fun observeCloudPriceAlerts(db: FirebaseFirestore, uid: String): Flow<List<PriceAlertRule>> = callbackFlow {
        val path = "users/$uid/priceAlerts"
        val reg = db.collection("users").document(uid).collection("priceAlerts")
            .orderBy("updatedAt", Query.Direction.DESCENDING)
            .limit(ALERTS_QUERY_LIMIT)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    handleFirestoreError(err, OperationType.LIST, path)
                    trySend(localAlertsFlow.value)
                    return@addSnapshotListener
                }
                val parsed = snap?.documents?.mapNotNull { doc -> docToAlert(doc, uid) }.orEmpty()
                if (snap != null && !(snap.metadata.isFromCache && parsed.isEmpty())) {
                    saveLocalAlerts(parsed)
                }
                trySend(parsed)
            }
        awaitClose { reg.remove() }
    }

    /**
     * Composite-index backed query (`priceAlerts: enabled ASC, updatedAt DESC`) that fetches
     * only enabled alerts without downloading disabled alert history.
     */
    suspend fun fetchEnabledCloudAlerts(limit: Long = ALERTS_QUERY_LIMIT): List<PriceAlertRule> =
        withContext(Dispatchers.IO) {
            val uid = firebaseAuth?.currentUser?.uid
            val db = firestore
            if (uid.isNullOrBlank() || db == null) {
                return@withContext getCachedEnabledAlertsForWorker()
            }
            val path = "users/$uid/priceAlerts"
            val safeLimit = limit.coerceIn(1L, ALERTS_QUERY_LIMIT)
            try {
                val snap = db.collection("users").document(uid).collection("priceAlerts")
                    .whereEqualTo("enabled", true)
                    .orderBy("updatedAt", Query.Direction.DESCENDING)
                    .limit(safeLimit)
                    .get()
                    .await()
                snap.documents.mapNotNull { docToAlert(it, uid) }
            } catch (e: Exception) {
                val fsEx = unwrapFirestore(e)
                if (e is CancellationException && fsEx == null) throw e
                if (fsEx != null) handleFirestoreError(fsEx, OperationType.LIST, path)
                getCachedEnabledAlertsForWorker()
            }
        }

    fun getCachedEnabledAlertsForWorker(): List<PriceAlertRule> {
        return loadLocalAlerts().filter { it.enabled && it.threshold > 0.0 }
    }

    suspend fun addPriceAlert(
        asset: ResolvedAsset,
        alertType: PriceAlertType,
        threshold: Double,
        note: String?
    ): Result<PriceAlertRule> = withContext(Dispatchers.IO) {
        val docId = PortfolioRepository.sanitizeDocId("alert_${UUID.randomUUID()}")
        var path = "local/priceAlerts/$docId"
        try {
            require(threshold.isFinite() && threshold > 0.0 && threshold <= 100_000_000_000.0) {
                "Nilai ambang alert harus lebih besar dari 0."
            }
            val uid = firebaseAuth?.currentUser?.uid
            val newRule = PriceAlertRule(
                id = docId,
                userId = uid ?: PortfolioRepository.LOCAL_USER_ID,
                symbol = asset.symbol.trim().take(20),
                tvSymbol = asset.tvSymbol.trim().take(40),
                dataSymbol = asset.dataSymbol.trim().take(30),
                displayName = asset.displayName.trim().take(100),
                category = PortfolioRepository.normalizeValidCategory(asset.category.name),
                alertType = alertType.name,
                threshold = threshold,
                enabled = true,
                triggeredCount = 0,
                lastTriggeredAtMillis = 0L,
                note = note?.trim()?.take(200)?.takeIf { it.isNotEmpty() },
                createdAt = Timestamp.now(),
                updatedAt = Timestamp.now()
            )
            saveLocalAlerts(listOf(newRule) + loadLocalAlerts().filterNot { it.id == docId })

            val db = firestore
            if (!uid.isNullOrBlank() && db != null) {
                path = "users/$uid/priceAlerts/$docId"
                db.collection("users").document(uid)
                    .collection("priceAlerts").document(docId)
                    .set(buildCreateAlertPayload(uid, asset, alertType, threshold, note))
                    .await()
            }
            Result.success(newRule)
        } catch (e: Exception) {
            val fsEx = unwrapFirestore(e)
            if (e is CancellationException && fsEx == null) throw e
            if (fsEx != null) handleFirestoreError(fsEx, OperationType.CREATE, path)
            Result.failure(fsEx ?: e)
        }
    }

    suspend fun setPriceAlertEnabled(alertId: String, enabled: Boolean): Result<Unit> = withContext(Dispatchers.IO) {
        val docId = PortfolioRepository.sanitizeDocId(alertId)
        var path = "local/priceAlerts/$docId"
        try {
            val updatedList = loadLocalAlerts().map {
                if (it.id == docId) it.copy(enabled = enabled, updatedAt = Timestamp.now()) else it
            }
            saveLocalAlerts(updatedList)
            val uid = firebaseAuth?.currentUser?.uid
            val db = firestore
            if (!uid.isNullOrBlank() && db != null) {
                path = "users/$uid/priceAlerts/$docId"
                db.collection("users").document(uid)
                    .collection("priceAlerts").document(docId)
                    .update(
                        mapOf(
                            "enabled" to enabled,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    .await()
            }
            Result.success(Unit)
        } catch (e: Exception) {
            val fsEx = unwrapFirestore(e)
            if (e is CancellationException && fsEx == null) throw e
            if (fsEx != null) handleFirestoreError(fsEx, OperationType.UPDATE, path)
            Result.failure(fsEx ?: e)
        }
    }

    suspend fun markAlertTriggered(alertId: String, triggeredAtMillis: Long): Result<Unit> = withContext(Dispatchers.IO) {
        val docId = PortfolioRepository.sanitizeDocId(alertId)
        var path = "local/priceAlerts/$docId"
        try {
            var newCount = 1
            val updatedList = loadLocalAlerts().map { item ->
                if (item.id == docId) {
                    newCount = (item.triggeredCount + 1).coerceAtMost(1_000_000)
                    item.copy(
                        triggeredCount = newCount,
                        lastTriggeredAtMillis = triggeredAtMillis,
                        updatedAt = Timestamp.now()
                    )
                } else item
            }
            saveLocalAlerts(updatedList)
            val uid = firebaseAuth?.currentUser?.uid
            val db = firestore
            if (!uid.isNullOrBlank() && db != null) {
                path = "users/$uid/priceAlerts/$docId"
                db.collection("users").document(uid)
                    .collection("priceAlerts").document(docId)
                    .update(
                        mapOf(
                            "triggeredCount" to newCount,
                            "lastTriggeredAtMillis" to triggeredAtMillis.coerceAtLeast(0L),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    .await()
            }
            Result.success(Unit)
        } catch (e: Exception) {
            val fsEx = unwrapFirestore(e)
            if (e is CancellationException && fsEx == null) throw e
            if (fsEx != null) handleFirestoreError(fsEx, OperationType.UPDATE, path)
            Result.failure(fsEx ?: e)
        }
    }

    suspend fun deletePriceAlert(alertId: String): Result<Unit> = withContext(Dispatchers.IO) {
        val docId = PortfolioRepository.sanitizeDocId(alertId)
        var path = "local/priceAlerts/$docId"
        try {
            saveLocalAlerts(loadLocalAlerts().filterNot { it.id == docId })
            val uid = firebaseAuth?.currentUser?.uid
            val db = firestore
            if (!uid.isNullOrBlank() && db != null) {
                path = "users/$uid/priceAlerts/$docId"
                db.collection("users").document(uid)
                    .collection("priceAlerts").document(docId)
                    .delete()
                    .await()
            }
            Result.success(Unit)
        } catch (e: Exception) {
            val fsEx = unwrapFirestore(e)
            if (e is CancellationException && fsEx == null) throw e
            if (fsEx != null) handleFirestoreError(fsEx, OperationType.DELETE, path)
            Result.failure(fsEx ?: e)
        }
    }

    // ==================== 2. CHART DRAWINGS ====================

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeChartDrawingsForAsset(tvSymbol: String): Flow<List<ChartDrawingObject>> = flow {
        val (db, auth) = withContext(Dispatchers.IO) { firestore to firebaseAuth }
        if (db == null || auth == null) {
            emitAll(
                localDrawingsFlow.map { list -> list.filter { it.tvSymbol == tvSymbol } }
            )
            return@flow
        }
        emitAll(
            observeAuthUid().flatMapLatest { uid ->
                if (uid.isNullOrBlank()) {
                    localDrawingsFlow.map { list -> list.filter { it.tvSymbol == tvSymbol } }
                } else {
                    observeCloudChartDrawings(db, uid, tvSymbol)
                }
            }
        )
    }

    private fun observeCloudChartDrawings(
        db: FirebaseFirestore,
        uid: String,
        tvSymbol: String
    ): Flow<List<ChartDrawingObject>> = callbackFlow {
        val path = "users/$uid/chartDrawings"
        // Uses composite index `chartDrawings(tvSymbol ASC, updatedAt DESC)` for server-side sorting
        val reg = db.collection("users").document(uid).collection("chartDrawings")
            .whereEqualTo("tvSymbol", tvSymbol)
            .orderBy("updatedAt", Query.Direction.DESCENDING)
            .limit(DRAWINGS_QUERY_LIMIT)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    handleFirestoreError(err, OperationType.LIST, path)
                    trySend(localDrawingsFlow.value.filter { it.tvSymbol == tvSymbol })
                    return@addSnapshotListener
                }
                val parsed = snap?.documents?.mapNotNull { doc -> docToDrawing(doc, uid) }.orEmpty()
                if (snap != null && !(snap.metadata.isFromCache && parsed.isEmpty())) {
                    val others = loadLocalDrawings().filterNot { it.tvSymbol == tvSymbol }
                    saveLocalDrawings(parsed + others)
                }
                trySend(parsed)
            }
        awaitClose { reg.remove() }
    }

    suspend fun saveChartDrawing(
        asset: ResolvedAsset,
        timeframe: String,
        drawingType: ChartDrawingType,
        startTimeMillis: Long,
        startPrice: Double,
        endTimeMillis: Long,
        endPrice: Double,
        label: String? = null,
        colorHex: String? = null
    ): Result<ChartDrawingObject> = withContext(Dispatchers.IO) {
        val docId = PortfolioRepository.sanitizeDocId("draw_${UUID.randomUUID()}")
        var path = "local/chartDrawings/$docId"
        try {
            require(startPrice.isFinite() && startPrice > 0.0 && endPrice.isFinite() && endPrice > 0.0) {
                "Koordinat harga gambar tidak valid."
            }
            val uid = firebaseAuth?.currentUser?.uid
            val obj = ChartDrawingObject(
                id = docId,
                userId = uid ?: PortfolioRepository.LOCAL_USER_ID,
                symbol = asset.symbol.trim().take(20),
                tvSymbol = asset.tvSymbol.trim().take(40),
                timeframe = timeframe.trim().take(16).ifBlank { "6M" },
                drawingType = drawingType.name,
                startTimeMillis = startTimeMillis.coerceAtLeast(0L),
                startPrice = startPrice,
                endTimeMillis = endTimeMillis.coerceAtLeast(0L),
                endPrice = endPrice,
                label = label?.trim()?.take(60)?.takeIf { it.isNotEmpty() },
                colorHex = colorHex?.trim()?.take(16),
                createdAt = Timestamp.now(),
                updatedAt = Timestamp.now()
            )
            saveLocalDrawings(listOf(obj) + loadLocalDrawings().filterNot { it.id == docId })

            val db = firestore
            if (!uid.isNullOrBlank() && db != null) {
                path = "users/$uid/chartDrawings/$docId"
                db.collection("users").document(uid)
                    .collection("chartDrawings").document(docId)
                    .set(
                        buildCreateDrawingPayload(
                            uid = uid,
                            asset = asset,
                            timeframe = timeframe,
                            drawingType = drawingType,
                            startTimeMillis = startTimeMillis,
                            startPrice = startPrice,
                            endTimeMillis = endTimeMillis,
                            endPrice = endPrice,
                            label = label,
                            colorHex = colorHex
                        )
                    )
                    .await()
            }
            Result.success(obj)
        } catch (e: Exception) {
            val fsEx = unwrapFirestore(e)
            if (e is CancellationException && fsEx == null) throw e
            if (fsEx != null) handleFirestoreError(fsEx, OperationType.CREATE, path)
            Result.failure(fsEx ?: e)
        }
    }

    suspend fun deleteChartDrawing(drawingId: String): Result<Unit> = withContext(Dispatchers.IO) {
        val docId = PortfolioRepository.sanitizeDocId(drawingId)
        var path = "local/chartDrawings/$docId"
        try {
            saveLocalDrawings(loadLocalDrawings().filterNot { it.id == docId })
            val uid = firebaseAuth?.currentUser?.uid
            val db = firestore
            if (!uid.isNullOrBlank() && db != null) {
                path = "users/$uid/chartDrawings/$docId"
                db.collection("users").document(uid)
                    .collection("chartDrawings").document(docId)
                    .delete()
                    .await()
            }
            Result.success(Unit)
        } catch (e: Exception) {
            val fsEx = unwrapFirestore(e)
            if (e is CancellationException && fsEx == null) throw e
            if (fsEx != null) handleFirestoreError(fsEx, OperationType.DELETE, path)
            Result.failure(fsEx ?: e)
        }
    }

    suspend fun clearChartDrawingsForAsset(tvSymbol: String): Result<Unit> = withContext(Dispatchers.IO) {
        var path = "local/chartDrawings"
        try {
            val localIds = loadLocalDrawings()
                .filter { it.tvSymbol == tvSymbol }
                .mapNotNull { PortfolioRepository.sanitizeDocId(it.id).takeIf { id -> id.isNotBlank() } }
                .toMutableSet()
            saveLocalDrawings(loadLocalDrawings().filterNot { it.tvSymbol == tvSymbol })
            val uid = firebaseAuth?.currentUser?.uid
            val db = firestore
            if (!uid.isNullOrBlank() && db != null) {
                path = "users/$uid/chartDrawings"
                val col = db.collection("users").document(uid).collection("chartDrawings")
                // Bounded composite-index query ensures remote-only drawings for this symbol are also cleared in one batch
                val remoteSnap = runCatching {
                    col.whereEqualTo("tvSymbol", tvSymbol)
                        .orderBy("updatedAt", Query.Direction.DESCENDING)
                        .limit(DRAWINGS_QUERY_LIMIT)
                        .get()
                        .await()
                }.getOrNull()
                remoteSnap?.documents?.forEach { doc ->
                    if (doc.id.isNotBlank()) localIds.add(doc.id)
                }
                if (localIds.isNotEmpty()) {
                    val writer = FirestoreBatchWriter(db)
                    for (docId in localIds) {
                        writer.delete(col.document(docId))
                    }
                    writer.commitAll()
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            val fsEx = unwrapFirestore(e)
            if (e is CancellationException && fsEx == null) throw e
            if (fsEx != null) handleFirestoreError(fsEx, OperationType.DELETE, path)
            Result.failure(fsEx ?: e)
        }
    }

    // ==================== 3. TRADING JOURNAL ====================

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeJournalEntries(): Flow<List<TradingJournalEntry>> = flow {
        val (db, auth) = withContext(Dispatchers.IO) { firestore to firebaseAuth }
        if (db == null || auth == null) {
            emitAll(localJournalFlow)
            return@flow
        }
        emitAll(
            observeAuthUid().flatMapLatest { uid ->
                olderJournalPagesFlow.value = emptyList()
                lastJournalCursor = null
                journalPagesExhausted = false
                _hasMoreJournalEntries.value = false
                if (uid.isNullOrBlank()) {
                    localJournalFlow
                } else {
                    combine(
                        observeCloudJournalLatestPage(db, uid),
                        olderJournalPagesFlow
                    ) { livePage, olderPages ->
                        mergeUniqueJournalPages(livePage, olderPages)
                    }
                }
            }
        )
    }

    private fun mergeUniqueJournalPages(
        livePage: List<TradingJournalEntry>,
        olderPages: List<TradingJournalEntry>
    ): List<TradingJournalEntry> {
        if (olderPages.isEmpty()) return livePage
        val seen = HashSet<String>(livePage.size + olderPages.size)
        return buildList(livePage.size + olderPages.size) {
            livePage.forEach { if (seen.add(it.id)) add(it) }
            olderPages.forEach { if (seen.add(it.id)) add(it) }
        }
    }

    private fun observeCloudJournalLatestPage(db: FirebaseFirestore, uid: String): Flow<List<TradingJournalEntry>> = callbackFlow {
        val path = "users/$uid/journalEntries"
        val reg = db.collection("users").document(uid).collection("journalEntries")
            .orderBy("updatedAt", Query.Direction.DESCENDING)
            .limit(JOURNAL_PAGE_SIZE)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    handleFirestoreError(err, OperationType.LIST, path)
                    trySend(localJournalFlow.value)
                    return@addSnapshotListener
                }
                val docs = snap?.documents.orEmpty()
                val parsed = docs.mapNotNull { doc -> docToJournal(doc, uid) }
                if (olderJournalPagesFlow.value.isEmpty()) {
                    lastJournalCursor = docs.lastOrNull()
                    val fullPage = docs.size >= JOURNAL_PAGE_SIZE
                    journalPagesExhausted = !fullPage
                    _hasMoreJournalEntries.value = fullPage
                }
                if (snap != null && !(snap.metadata.isFromCache && parsed.isEmpty())) {
                    saveLocalJournal(mergeUniqueJournalPages(parsed, olderJournalPagesFlow.value))
                }
                trySend(parsed)
            }
        awaitClose { reg.remove() }
    }

    /**
     * Cursor-paginated loader (`startAfter(lastJournalCursor).limit(JOURNAL_PAGE_SIZE)`) for
     * fetching older Trading Journal history on demand without widening the realtime listener.
     */
    suspend fun loadMoreJournalEntries(): Result<Int> = withContext(Dispatchers.IO) {
        val uid = firebaseAuth?.currentUser?.uid
        val db = firestore
        val cursor = lastJournalCursor
        if (uid.isNullOrBlank() || db == null || cursor == null || journalPagesExhausted || _isLoadingMoreJournal.value) {
            return@withContext Result.success(0)
        }
        val path = "users/$uid/journalEntries"
        _isLoadingMoreJournal.value = true
        try {
            val snap = db.collection("users").document(uid).collection("journalEntries")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .startAfter(cursor)
                .limit(JOURNAL_PAGE_SIZE)
                .get()
                .await()
            val docs = snap.documents
            val parsed = docs.mapNotNull { docToJournal(it, uid) }
            if (docs.isNotEmpty()) {
                lastJournalCursor = docs.last()
                val combinedOlder = mergeUniqueJournalPages(olderJournalPagesFlow.value, parsed)
                olderJournalPagesFlow.value = combinedOlder
            }
            val hasMore = docs.size >= JOURNAL_PAGE_SIZE
            journalPagesExhausted = !hasMore
            _hasMoreJournalEntries.value = hasMore
            Result.success(parsed.size)
        } catch (e: Exception) {
            val fsEx = unwrapFirestore(e)
            if (e is CancellationException && fsEx == null) throw e
            if (fsEx != null) handleFirestoreError(fsEx, OperationType.LIST, path)
            Result.failure(fsEx ?: e)
        } finally {
            _isLoadingMoreJournal.value = false
        }
    }

    /**
     * Composite-index backed server-side filtered query (`journalEntries: status ASC, updatedAt DESC`)
     * with cursor pagination for fetching only OPEN or CLOSED trades.
     */
    suspend fun fetchJournalEntriesByStatus(
        status: String,
        pageSize: Long = JOURNAL_PAGE_SIZE,
        startAfterDoc: DocumentSnapshot? = null
    ): Pair<List<TradingJournalEntry>, DocumentSnapshot?> = withContext(Dispatchers.IO) {
        val normalized = status.trim().uppercase().takeIf { it in VALID_STATUSES } ?: "OPEN"
        val uid = firebaseAuth?.currentUser?.uid
        val db = firestore
        if (uid.isNullOrBlank() || db == null) {
            return@withContext localJournalFlow.value.filter { it.status == normalized } to null
        }
        val path = "users/$uid/journalEntries"
        val safeLimit = pageSize.coerceIn(1L, 100L)
        try {
            var query: Query = db.collection("users").document(uid).collection("journalEntries")
                .whereEqualTo("status", normalized)
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .limit(safeLimit)
            if (startAfterDoc != null) {
                query = query.startAfter(startAfterDoc)
            }
            val snap = query.get().await()
            snap.documents.mapNotNull { docToJournal(it, uid) } to snap.documents.lastOrNull()
        } catch (e: Exception) {
            val fsEx = unwrapFirestore(e)
            if (e is CancellationException && fsEx == null) throw e
            if (fsEx != null) handleFirestoreError(fsEx, OperationType.LIST, path)
            localJournalFlow.value.filter { it.status == normalized } to null
        }
    }

    suspend fun addJournalEntry(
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
    ): Result<TradingJournalEntry> = withContext(Dispatchers.IO) {
        val docId = PortfolioRepository.sanitizeDocId("jrn_${UUID.randomUUID()}")
        var path = "local/journalEntries/$docId"
        try {
            require(entryPrice.isFinite() && entryPrice > 0.0 && entryPrice <= 100_000_000_000.0) {
                "Harga entry harus lebih besar dari 0."
            }
            require(quantity.isFinite() && quantity > 0.0 && quantity <= 1_000_000_000.0) {
                "Ukuran posisi harus lebih besar dari 0."
            }
            require(entryReason.trim().isNotEmpty()) {
                "Alasan entry wajib diisi agar evaluasi jurnal akurat."
            }
            val dir = normalizeDirection(direction)
            val sig = normalizeSignal(appSignalAtEntry)
            val validExit = exitPrice?.takeIf { it.isFinite() && it > 0.0 && it <= 100_000_000_000.0 }
            val pnlPct = if (validExit != null) {
                TradingJournalAnalyticsEngine.computePnlPercent(dir, entryPrice, validExit)
            } else 0.0
            val uid = firebaseAuth?.currentUser?.uid
            val entry = TradingJournalEntry(
                id = docId,
                userId = uid ?: PortfolioRepository.LOCAL_USER_ID,
                symbol = asset.symbol.trim().take(20),
                tvSymbol = asset.tvSymbol.trim().take(40),
                direction = dir,
                entryPrice = entryPrice,
                exitPrice = validExit,
                quantity = quantity,
                pnlPercent = pnlPct,
                entryReason = entryReason.trim().take(300),
                exitReason = exitReason?.trim()?.take(300)?.takeIf { it.isNotEmpty() },
                psychologyTag = psychologyTag.name,
                appSignalAtEntry = sig,
                appScoreAtEntry = appScoreAtEntry.coerceIn(0, 100),
                followedAppSignal = TradingJournalAnalyticsEngine.checkSignalAlignment(dir, sig),
                status = if (validExit != null) "CLOSED" else "OPEN",
                createdAt = Timestamp.now(),
                updatedAt = Timestamp.now()
            )
            saveLocalJournal(listOf(entry) + loadLocalJournal().filterNot { it.id == docId })

            val db = firestore
            if (!uid.isNullOrBlank() && db != null) {
                path = "users/$uid/journalEntries/$docId"
                db.collection("users").document(uid)
                    .collection("journalEntries").document(docId)
                    .set(
                        buildCreateJournalPayload(
                            uid = uid,
                            asset = asset,
                            direction = dir,
                            entryPrice = entryPrice,
                            exitPrice = validExit,
                            quantity = quantity,
                            entryReason = entryReason,
                            exitReason = exitReason,
                            psychologyTag = psychologyTag,
                            appSignalAtEntry = sig,
                            appScoreAtEntry = appScoreAtEntry
                        )
                    )
                    .await()
            }
            Result.success(entry)
        } catch (e: Exception) {
            val fsEx = unwrapFirestore(e)
            if (e is CancellationException && fsEx == null) throw e
            if (fsEx != null) handleFirestoreError(fsEx, OperationType.CREATE, path)
            Result.failure(fsEx ?: e)
        }
    }

    suspend fun closeJournalEntry(
        entry: TradingJournalEntry,
        exitPrice: Double,
        exitReason: String,
        psychologyTag: TradePsychologyTag
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val docId = PortfolioRepository.sanitizeDocId(entry.id)
        var path = "local/journalEntries/$docId"
        try {
            require(exitPrice.isFinite() && exitPrice > 0.0 && exitPrice <= 100_000_000_000.0) {
                "Harga exit harus lebih besar dari 0."
            }
            val pnlPct = TradingJournalAnalyticsEngine.computePnlPercent(entry.direction, entry.entryPrice, exitPrice)
            val cleanExitReason = exitReason.trim().take(300).ifBlank { "Exit executed" }
            saveLocalJournal(
                loadLocalJournal().map { item ->
                    if (item.id == docId) {
                        item.copy(
                            exitPrice = exitPrice,
                            pnlPercent = pnlPct,
                            exitReason = cleanExitReason,
                            psychologyTag = psychologyTag.name,
                            status = "CLOSED",
                            updatedAt = Timestamp.now()
                        )
                    } else item
                }
            )
            val uid = firebaseAuth?.currentUser?.uid
            val db = firestore
            if (!uid.isNullOrBlank() && db != null) {
                path = "users/$uid/journalEntries/$docId"
                db.collection("users").document(uid)
                    .collection("journalEntries").document(docId)
                    .update(
                        mapOf(
                            "exitPrice" to exitPrice,
                            "pnlPercent" to pnlPct,
                            "exitReason" to cleanExitReason,
                            "psychologyTag" to psychologyTag.name,
                            "status" to "CLOSED",
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    .await()
            }
            Result.success(Unit)
        } catch (e: Exception) {
            val fsEx = unwrapFirestore(e)
            if (e is CancellationException && fsEx == null) throw e
            if (fsEx != null) handleFirestoreError(fsEx, OperationType.UPDATE, path)
            Result.failure(fsEx ?: e)
        }
    }

    suspend fun deleteJournalEntry(entryId: String): Result<Unit> = withContext(Dispatchers.IO) {
        val docId = PortfolioRepository.sanitizeDocId(entryId)
        var path = "local/journalEntries/$docId"
        try {
            saveLocalJournal(loadLocalJournal().filterNot { it.id == docId })
            val uid = firebaseAuth?.currentUser?.uid
            val db = firestore
            if (!uid.isNullOrBlank() && db != null) {
                path = "users/$uid/journalEntries/$docId"
                db.collection("users").document(uid)
                    .collection("journalEntries").document(docId)
                    .delete()
                    .await()
            }
            Result.success(Unit)
        } catch (e: Exception) {
            val fsEx = unwrapFirestore(e)
            if (e is CancellationException && fsEx == null) throw e
            if (fsEx != null) handleFirestoreError(fsEx, OperationType.DELETE, path)
            Result.failure(fsEx ?: e)
        }
    }

    // ==================== PARSING & LOCAL MIRROR ====================

    private fun docToAlert(doc: DocumentSnapshot, fallbackUid: String): PriceAlertRule? {
        if (!doc.exists()) return null
        val threshold = (doc.get("threshold") as? Number)?.toDouble()?.takeIf { it.isFinite() && it > 0.0 } ?: return null
        return PriceAlertRule(
            id = doc.id,
            userId = doc.getString("userId")?.takeIf { it.isNotBlank() } ?: fallbackUid,
            symbol = doc.getString("symbol").orEmpty(),
            tvSymbol = doc.getString("tvSymbol").orEmpty(),
            dataSymbol = doc.getString("dataSymbol").orEmpty(),
            displayName = doc.getString("displayName").orEmpty(),
            category = PortfolioRepository.normalizeValidCategory(doc.getString("category").orEmpty()),
            alertType = PriceAlertType.fromRaw(doc.getString("alertType")).name,
            threshold = threshold,
            enabled = doc.getBoolean("enabled") ?: true,
            triggeredCount = (doc.get("triggeredCount") as? Number)?.toInt() ?: 0,
            lastTriggeredAtMillis = (doc.get("lastTriggeredAtMillis") as? Number)?.toLong() ?: 0L,
            note = doc.getString("note")?.trim()?.takeIf { it.isNotEmpty() },
            createdAt = doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
            updatedAt = doc.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        )
    }

    private fun docToDrawing(doc: DocumentSnapshot, fallbackUid: String): ChartDrawingObject? {
        if (!doc.exists()) return null
        val sp = (doc.get("startPrice") as? Number)?.toDouble()?.takeIf { it.isFinite() && it > 0.0 } ?: return null
        val ep = (doc.get("endPrice") as? Number)?.toDouble()?.takeIf { it.isFinite() && it > 0.0 } ?: return null
        return ChartDrawingObject(
            id = doc.id,
            userId = doc.getString("userId")?.takeIf { it.isNotBlank() } ?: fallbackUid,
            symbol = doc.getString("symbol").orEmpty(),
            tvSymbol = doc.getString("tvSymbol").orEmpty(),
            timeframe = doc.getString("timeframe").orEmpty().ifBlank { "6M" },
            drawingType = ChartDrawingType.fromRaw(doc.getString("drawingType")).name,
            startTimeMillis = (doc.get("startTimeMillis") as? Number)?.toLong() ?: 0L,
            startPrice = sp,
            endTimeMillis = (doc.get("endTimeMillis") as? Number)?.toLong() ?: 0L,
            endPrice = ep,
            label = doc.getString("label")?.trim()?.takeIf { it.isNotEmpty() },
            colorHex = doc.getString("colorHex")?.trim()?.takeIf { it.isNotEmpty() },
            createdAt = doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
            updatedAt = doc.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        )
    }

    private fun docToJournal(doc: DocumentSnapshot, fallbackUid: String): TradingJournalEntry? {
        if (!doc.exists()) return null
        val ep = (doc.get("entryPrice") as? Number)?.toDouble()?.takeIf { it.isFinite() && it > 0.0 } ?: return null
        val qty = (doc.get("quantity") as? Number)?.toDouble()?.takeIf { it.isFinite() && it > 0.0 } ?: 1.0
        val rawStatus = doc.getString("status")?.uppercase()
        return TradingJournalEntry(
            id = doc.id,
            userId = doc.getString("userId")?.takeIf { it.isNotBlank() } ?: fallbackUid,
            symbol = doc.getString("symbol").orEmpty(),
            tvSymbol = doc.getString("tvSymbol").orEmpty(),
            direction = normalizeDirection(doc.getString("direction")),
            entryPrice = ep,
            exitPrice = (doc.get("exitPrice") as? Number)?.toDouble()?.takeIf { it.isFinite() && it > 0.0 },
            quantity = qty,
            pnlPercent = (doc.get("pnlPercent") as? Number)?.toDouble()?.takeIf { it.isFinite() } ?: 0.0,
            entryReason = doc.getString("entryReason").orEmpty(),
            exitReason = doc.getString("exitReason")?.trim()?.takeIf { it.isNotEmpty() },
            psychologyTag = TradePsychologyTag.fromRaw(doc.getString("psychologyTag")).name,
            appSignalAtEntry = normalizeSignal(doc.getString("appSignalAtEntry")),
            appScoreAtEntry = ((doc.get("appScoreAtEntry") as? Number)?.toInt() ?: 50).coerceIn(0, 100),
            followedAppSignal = doc.getBoolean("followedAppSignal") ?: false,
            status = rawStatus?.takeIf { it in VALID_STATUSES } ?: "OPEN",
            createdAt = doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
            updatedAt = doc.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        )
    }

    private fun saveLocalAlerts(items: List<PriceAlertRule>) {
        val arr = JSONArray()
        items.take(80).forEach { a ->
            arr.put(
                JSONObject().apply {
                    put("id", a.id)
                    put("userId", a.userId)
                    put("symbol", a.symbol)
                    put("tvSymbol", a.tvSymbol)
                    put("dataSymbol", a.dataSymbol)
                    put("displayName", a.displayName)
                    put("category", a.category)
                    put("alertType", a.alertType)
                    put("threshold", a.threshold)
                    put("enabled", a.enabled)
                    put("triggeredCount", a.triggeredCount)
                    put("lastTriggeredAtMillis", a.lastTriggeredAtMillis)
                    if (!a.note.isNullOrBlank()) put("note", a.note)
                }
            )
        }
        prefs.edit().putString(KEY_ALERTS_JSON, arr.toString()).apply()
        localAlertsFlow.value = items
    }

    private fun loadLocalAlerts(): List<PriceAlertRule> {
        val raw = prefs.getString(KEY_ALERTS_JSON, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val th = o.optDouble("threshold", 0.0)
                    if (!th.isFinite() || th <= 0.0) continue
                    add(
                        PriceAlertRule(
                            id = o.optString("id"),
                            userId = o.optString("userId", PortfolioRepository.LOCAL_USER_ID),
                            symbol = o.optString("symbol"),
                            tvSymbol = o.optString("tvSymbol"),
                            dataSymbol = o.optString("dataSymbol"),
                            displayName = o.optString("displayName"),
                            category = o.optString("category", AssetCategory.US_STOCK.name),
                            alertType = PriceAlertType.fromRaw(o.optString("alertType")).name,
                            threshold = th,
                            enabled = o.optBoolean("enabled", true),
                            triggeredCount = o.optInt("triggeredCount", 0),
                            lastTriggeredAtMillis = o.optLong("lastTriggeredAtMillis", 0L),
                            note = o.optString("note").takeIf { it.isNotBlank() }
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun saveLocalDrawings(items: List<ChartDrawingObject>) {
        val arr = JSONArray()
        items.take(150).forEach { d ->
            arr.put(
                JSONObject().apply {
                    put("id", d.id)
                    put("userId", d.userId)
                    put("symbol", d.symbol)
                    put("tvSymbol", d.tvSymbol)
                    put("timeframe", d.timeframe)
                    put("drawingType", d.drawingType)
                    put("startTimeMillis", d.startTimeMillis)
                    put("startPrice", d.startPrice)
                    put("endTimeMillis", d.endTimeMillis)
                    put("endPrice", d.endPrice)
                    if (!d.label.isNullOrBlank()) put("label", d.label)
                    if (!d.colorHex.isNullOrBlank()) put("colorHex", d.colorHex)
                }
            )
        }
        prefs.edit().putString(KEY_DRAWINGS_JSON, arr.toString()).apply()
        localDrawingsFlow.value = items
    }

    private fun loadLocalDrawings(): List<ChartDrawingObject> {
        val raw = prefs.getString(KEY_DRAWINGS_JSON, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val sp = o.optDouble("startPrice", 0.0)
                    val ep = o.optDouble("endPrice", 0.0)
                    if (!sp.isFinite() || sp <= 0.0 || !ep.isFinite() || ep <= 0.0) continue
                    add(
                        ChartDrawingObject(
                            id = o.optString("id"),
                            userId = o.optString("userId", PortfolioRepository.LOCAL_USER_ID),
                            symbol = o.optString("symbol"),
                            tvSymbol = o.optString("tvSymbol"),
                            timeframe = o.optString("timeframe", "6M"),
                            drawingType = ChartDrawingType.fromRaw(o.optString("drawingType")).name,
                            startTimeMillis = o.optLong("startTimeMillis", 0L),
                            startPrice = sp,
                            endTimeMillis = o.optLong("endTimeMillis", 0L),
                            endPrice = ep,
                            label = o.optString("label").takeIf { it.isNotBlank() },
                            colorHex = o.optString("colorHex").takeIf { it.isNotBlank() }
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun saveLocalJournal(items: List<TradingJournalEntry>) {
        val arr = JSONArray()
        items.take(200).forEach { j ->
            arr.put(
                JSONObject().apply {
                    put("id", j.id)
                    put("userId", j.userId)
                    put("symbol", j.symbol)
                    put("tvSymbol", j.tvSymbol)
                    put("direction", j.direction)
                    put("entryPrice", j.entryPrice)
                    if (j.exitPrice != null) put("exitPrice", j.exitPrice)
                    put("quantity", j.quantity)
                    put("pnlPercent", j.pnlPercent)
                    put("entryReason", j.entryReason)
                    if (!j.exitReason.isNullOrBlank()) put("exitReason", j.exitReason)
                    put("psychologyTag", j.psychologyTag)
                    put("appSignalAtEntry", j.appSignalAtEntry)
                    put("appScoreAtEntry", j.appScoreAtEntry)
                    put("followedAppSignal", j.followedAppSignal)
                    put("status", j.status)
                    put("createdAtMillis", j.createdAt?.toDate()?.time ?: System.currentTimeMillis())
                }
            )
        }
        prefs.edit().putString(KEY_JOURNAL_JSON, arr.toString()).apply()
        localJournalFlow.value = items
    }

    private fun loadLocalJournal(): List<TradingJournalEntry> {
        val raw = prefs.getString(KEY_JOURNAL_JSON, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val ep = o.optDouble("entryPrice", 0.0)
                    if (!ep.isFinite() || ep <= 0.0) continue
                    val exit = if (o.has("exitPrice")) o.optDouble("exitPrice").takeIf { it.isFinite() && it > 0.0 } else null
                    val createdMs = o.optLong("createdAtMillis", System.currentTimeMillis())
                    add(
                        TradingJournalEntry(
                            id = o.optString("id"),
                            userId = o.optString("userId", PortfolioRepository.LOCAL_USER_ID),
                            symbol = o.optString("symbol"),
                            tvSymbol = o.optString("tvSymbol"),
                            direction = normalizeDirection(o.optString("direction")),
                            entryPrice = ep,
                            exitPrice = exit,
                            quantity = o.optDouble("quantity", 1.0).coerceAtLeast(1e-6),
                            pnlPercent = o.optDouble("pnlPercent", 0.0),
                            entryReason = o.optString("entryReason"),
                            exitReason = o.optString("exitReason").takeIf { it.isNotBlank() },
                            psychologyTag = TradePsychologyTag.fromRaw(o.optString("psychologyTag")).name,
                            appSignalAtEntry = normalizeSignal(o.optString("appSignalAtEntry")),
                            appScoreAtEntry = o.optInt("appScoreAtEntry", 50).coerceIn(0, 100),
                            followedAppSignal = o.optBoolean("followedAppSignal", false),
                            status = o.optString("status", "OPEN"),
                            createdAt = Timestamp(java.util.Date(createdMs)),
                            updatedAt = Timestamp(java.util.Date(createdMs))
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    // ==================== 4. COGNITIVE PSYCHOLOGY & PREDICTION LAB ====================

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observePsychologyAnswers(): Flow<Map<String, String>> = flow {
        val (db, auth) = withContext(Dispatchers.IO) { firestore to firebaseAuth }
        if (db == null || auth == null) {
            emitAll(localPsychAnswersFlow)
            return@flow
        }
        emitAll(
            observeAuthUid().flatMapLatest { uid ->
                if (uid.isNullOrBlank()) {
                    localPsychAnswersFlow
                } else {
                    observeCloudPsychologyAnswers(db, uid)
                }
            }
        )
    }

    private fun observeCloudPsychologyAnswers(
        db: FirebaseFirestore,
        uid: String
    ): Flow<Map<String, String>> = callbackFlow {
        val path = "users/$uid/psychologyProfiles/$DEFAULT_PSYCH_PROFILE_DOC_ID"
        val reg = db.collection("users").document(uid)
            .collection("psychologyProfiles").document(DEFAULT_PSYCH_PROFILE_DOC_ID)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    handleFirestoreError(err, OperationType.GET, path)
                    trySend(localPsychAnswersFlow.value)
                    return@addSnapshotListener
                }
                if (snap != null && snap.exists()) {
                    val parsed = parsePsychAnswersJson(snap.getString("answersJson"))
                    if (!snap.metadata.isFromCache || parsed.isNotEmpty()) {
                        saveLocalPsychAnswers(parsed)
                    }
                    trySend(parsed)
                } else {
                    trySend(localPsychAnswersFlow.value)
                }
            }
        awaitClose { reg.remove() }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observePricePredictions(): Flow<List<PricePredictionRecord>> = flow {
        val (db, auth) = withContext(Dispatchers.IO) { firestore to firebaseAuth }
        if (db == null || auth == null) {
            emitAll(localPredictionsFlow)
            return@flow
        }
        emitAll(
            observeAuthUid().flatMapLatest { uid ->
                olderPredictionPagesFlow.value = emptyList()
                lastPredictionCursor = null
                predictionPagesExhausted = false
                _hasMorePredictions.value = false
                if (uid.isNullOrBlank()) {
                    localPredictionsFlow
                } else {
                    combine(
                        observeCloudPricePredictionsLatestPage(db, uid),
                        olderPredictionPagesFlow
                    ) { livePage, olderPages ->
                        mergeUniquePredictionPages(livePage, olderPages)
                    }
                }
            }
        )
    }

    private fun mergeUniquePredictionPages(
        livePage: List<PricePredictionRecord>,
        olderPages: List<PricePredictionRecord>
    ): List<PricePredictionRecord> {
        if (olderPages.isEmpty()) return livePage
        val seen = HashSet<String>(livePage.size + olderPages.size)
        return buildList(livePage.size + olderPages.size) {
            livePage.forEach { if (seen.add(it.id)) add(it) }
            olderPages.forEach { if (seen.add(it.id)) add(it) }
        }
    }

    private fun observeCloudPricePredictionsLatestPage(
        db: FirebaseFirestore,
        uid: String
    ): Flow<List<PricePredictionRecord>> = callbackFlow {
        val path = "users/$uid/pricePredictions"
        val reg = db.collection("users").document(uid).collection("pricePredictions")
            .orderBy("createdAtMillis", Query.Direction.DESCENDING)
            .limit(PREDICTIONS_PAGE_SIZE)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    handleFirestoreError(err, OperationType.LIST, path)
                    trySend(localPredictionsFlow.value)
                    return@addSnapshotListener
                }
                val docs = snap?.documents.orEmpty()
                val parsed = docs.mapNotNull { doc -> docToPrediction(doc) }
                if (olderPredictionPagesFlow.value.isEmpty()) {
                    lastPredictionCursor = docs.lastOrNull()
                    val fullPage = docs.size >= PREDICTIONS_PAGE_SIZE
                    predictionPagesExhausted = !fullPage
                    _hasMorePredictions.value = fullPage
                }
                if (snap != null && !(snap.metadata.isFromCache && parsed.isEmpty())) {
                    saveLocalPredictions(mergeUniquePredictionPages(parsed, olderPredictionPagesFlow.value))
                }
                trySend(parsed)
            }
        awaitClose { reg.remove() }
    }

    /**
     * Cursor-paginated loader (`startAfter(lastPredictionCursor).limit(PREDICTIONS_PAGE_SIZE)`)
     * for loading older price predictions on demand.
     */
    suspend fun loadMorePricePredictions(): Result<Int> = withContext(Dispatchers.IO) {
        val uid = firebaseAuth?.currentUser?.uid
        val db = firestore
        val cursor = lastPredictionCursor
        if (uid.isNullOrBlank() || db == null || cursor == null || predictionPagesExhausted || _isLoadingMorePredictions.value) {
            return@withContext Result.success(0)
        }
        val path = "users/$uid/pricePredictions"
        _isLoadingMorePredictions.value = true
        try {
            val snap = db.collection("users").document(uid).collection("pricePredictions")
                .orderBy("createdAtMillis", Query.Direction.DESCENDING)
                .startAfter(cursor)
                .limit(PREDICTIONS_PAGE_SIZE)
                .get()
                .await()
            val docs = snap.documents
            val parsed = docs.mapNotNull { docToPrediction(it) }
            if (docs.isNotEmpty()) {
                lastPredictionCursor = docs.last()
                olderPredictionPagesFlow.value = mergeUniquePredictionPages(olderPredictionPagesFlow.value, parsed)
            }
            val hasMore = docs.size >= PREDICTIONS_PAGE_SIZE
            predictionPagesExhausted = !hasMore
            _hasMorePredictions.value = hasMore
            Result.success(parsed.size)
        } catch (e: Exception) {
            val fsEx = unwrapFirestore(e)
            if (e is CancellationException && fsEx == null) throw e
            if (fsEx != null) handleFirestoreError(fsEx, OperationType.LIST, path)
            Result.failure(fsEx ?: e)
        } finally {
            _isLoadingMorePredictions.value = false
        }
    }

    /**
     * Composite-index backed query (`pricePredictions: tvSymbol ASC, createdAtMillis DESC`) for
     * fetching prediction history scoped to a single asset.
     */
    suspend fun fetchPredictionsForAsset(
        tvSymbol: String,
        limit: Long = PREDICTIONS_PAGE_SIZE
    ): List<PricePredictionRecord> = withContext(Dispatchers.IO) {
        val uid = firebaseAuth?.currentUser?.uid
        val db = firestore
        if (uid.isNullOrBlank() || db == null) {
            return@withContext localPredictionsFlow.value.filter { it.tvSymbol == tvSymbol }
        }
        val path = "users/$uid/pricePredictions"
        val safeLimit = limit.coerceIn(1L, 100L)
        try {
            val snap = db.collection("users").document(uid).collection("pricePredictions")
                .whereEqualTo("tvSymbol", tvSymbol)
                .orderBy("createdAtMillis", Query.Direction.DESCENDING)
                .limit(safeLimit)
                .get()
                .await()
            snap.documents.mapNotNull { docToPrediction(it) }
        } catch (e: Exception) {
            val fsEx = unwrapFirestore(e)
            if (e is CancellationException && fsEx == null) throw e
            if (fsEx != null) handleFirestoreError(fsEx, OperationType.LIST, path)
            localPredictionsFlow.value.filter { it.tvSymbol == tvSymbol }
        }
    }

    suspend fun savePsychologyAnswer(questionId: String, optionId: String): Map<String, String> = withContext(Dispatchers.IO) {
        val current = loadLocalPsychAnswers().toMutableMap()
        current[questionId] = optionId
        saveLocalPsychAnswers(current)
        val uid = firebaseAuth?.currentUser?.uid
        val db = firestore
        if (!uid.isNullOrBlank() && db != null) {
            upsertCloudPsychologyProfile(db, uid, current)
        }
        current
    }

    suspend fun resetPsychologyAnswers() = withContext(Dispatchers.IO) {
        saveLocalPsychAnswers(emptyMap())
        val uid = firebaseAuth?.currentUser?.uid
        val db = firestore
        if (!uid.isNullOrBlank() && db != null) {
            upsertCloudPsychologyProfile(db, uid, emptyMap())
        }
    }

    private suspend fun upsertCloudPsychologyProfile(
        db: FirebaseFirestore,
        uid: String,
        answers: Map<String, String>
    ) {
        val path = "users/$uid/psychologyProfiles/$DEFAULT_PSYCH_PROFILE_DOC_ID"
        val docRef = db.collection("users").document(uid)
            .collection("psychologyProfiles").document(DEFAULT_PSYCH_PROFILE_DOC_ID)
        try {
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(buildUpdatePsychologyProfilePayload(answers)).await()
            } else {
                docRef.set(buildCreatePsychologyProfilePayload(uid, answers)).await()
            }
        } catch (e: Exception) {
            val fsEx = unwrapFirestore(e)
            if (e is CancellationException && fsEx == null) throw e
            if (fsEx != null) handleFirestoreError(fsEx, OperationType.UPDATE, path)
        }
    }

    suspend fun addPricePrediction(
        asset: ResolvedAsset,
        startPrice: Double,
        direction: PredictionDirection,
        confidencePct: Int,
        rationale: String,
        appSignalAtPrediction: String
    ): PricePredictionRecord = withContext(Dispatchers.IO) {
        val docId = PortfolioRepository.sanitizeDocId("pred_${UUID.randomUUID()}")
        val record = PricePredictionRecord(
            id = docId,
            symbol = asset.symbol.trim().take(20).ifBlank { "ASSET" },
            tvSymbol = asset.tvSymbol.trim().take(40).ifBlank { asset.symbol.take(40).ifBlank { "ASSET" } },
            startPrice = startPrice,
            predictedDirection = direction,
            confidencePct = confidencePct.coerceIn(50, 95),
            rationale = rationale.trim().take(200),
            appSignalAtPrediction = normalizeSignal(appSignalAtPrediction),
            createdAtMillis = System.currentTimeMillis()
        )
        val updated = (listOf(record) + loadLocalPredictions()).take(60)
        saveLocalPredictions(updated)
        val uid = firebaseAuth?.currentUser?.uid
        val db = firestore
        if (!uid.isNullOrBlank() && db != null) {
            val path = "users/$uid/pricePredictions/$docId"
            try {
                db.collection("users").document(uid)
                    .collection("pricePredictions").document(docId)
                    .set(buildCreatePredictionPayload(uid, record))
                    .await()
            } catch (e: Exception) {
                val fsEx = unwrapFirestore(e)
                if (e is CancellationException && fsEx == null) throw e
                if (fsEx != null) handleFirestoreError(fsEx, OperationType.CREATE, path)
            }
        }
        record
    }

    suspend fun evaluatePredictionsWithSnapshots(snapshots: Map<String, MarketAssetSnapshot>) = withContext(Dispatchers.IO) {
        val current = loadLocalPredictions()
        if (current.isEmpty() || snapshots.isEmpty()) return@withContext
        val newlyEvaluated = mutableListOf<PricePredictionRecord>()
        val updated = current.map { pred ->
            if (pred.wasAccurate != null) return@map pred
            val live = snapshots[pred.tvSymbol]?.lastPrice ?: return@map pred
            val eval = CognitivePsychologyEngine.evaluatePredictionAgainstPrice(pred, live)
            if (eval != pred && eval.wasAccurate != null) {
                newlyEvaluated.add(eval)
            }
            eval
        }
        if (newlyEvaluated.isNotEmpty()) {
            saveLocalPredictions(updated)
            val uid = firebaseAuth?.currentUser?.uid
            val db = firestore
            if (!uid.isNullOrBlank() && db != null) {
                val path = "users/$uid/pricePredictions"
                try {
                    val col = db.collection("users").document(uid).collection("pricePredictions")
                    val writer = FirestoreBatchWriter(db)
                    for (evaluated in newlyEvaluated) {
                        val docId = PortfolioRepository.sanitizeDocId(evaluated.id)
                        if (docId.isBlank()) continue
                        writer.update(col.document(docId), buildEvaluatePredictionPayload(evaluated))
                    }
                    writer.commitAll()
                } catch (e: Exception) {
                    val fsEx = unwrapFirestore(e)
                    if (e is CancellationException && fsEx == null) throw e
                    if (fsEx != null) handleFirestoreError(fsEx, OperationType.UPDATE, path)
                }
            }
        }
    }

    suspend fun deletePrediction(predictionId: String) = withContext(Dispatchers.IO) {
        val docId = PortfolioRepository.sanitizeDocId(predictionId)
        saveLocalPredictions(loadLocalPredictions().filterNot { it.id == predictionId || it.id == docId })
        val uid = firebaseAuth?.currentUser?.uid
        val db = firestore
        if (!uid.isNullOrBlank() && db != null && docId.isNotBlank()) {
            val path = "users/$uid/pricePredictions/$docId"
            try {
                db.collection("users").document(uid)
                    .collection("pricePredictions").document(docId)
                    .delete()
                    .await()
            } catch (e: Exception) {
                val fsEx = unwrapFirestore(e)
                if (e is CancellationException && fsEx == null) throw e
                if (fsEx != null) handleFirestoreError(fsEx, OperationType.DELETE, path)
            }
        }
    }

    private fun docToPrediction(doc: DocumentSnapshot): PricePredictionRecord? {
        if (!doc.exists()) return null
        val startPrice = (doc.get("startPrice") as? Number)?.toDouble()?.takeIf { it.isFinite() && it > 0.0 }
            ?: return null
        val symbol = doc.getString("symbol")?.takeIf { it.isNotBlank() } ?: return null
        val tvSymbol = doc.getString("tvSymbol")?.takeIf { it.isNotBlank() } ?: symbol
        val evalPrice = (doc.get("evaluatedPrice") as? Number)?.toDouble()?.takeIf { it.isFinite() && it > 0.0 }
        val movePct = (doc.get("actualMovePct") as? Number)?.toDouble()?.takeIf { it.isFinite() }
        val wasAccurate = doc.getBoolean("wasAccurate")
        return PricePredictionRecord(
            id = doc.id,
            symbol = symbol,
            tvSymbol = tvSymbol,
            startPrice = startPrice,
            predictedDirection = PredictionDirection.fromRaw(doc.getString("predictedDirection")),
            confidencePct = ((doc.get("confidencePct") as? Number)?.toInt() ?: 65).coerceIn(50, 95),
            rationale = doc.getString("rationale").orEmpty(),
            appSignalAtPrediction = normalizeSignal(doc.getString("appSignalAtPrediction")),
            createdAtMillis = (doc.get("createdAtMillis") as? Number)?.toLong() ?: System.currentTimeMillis(),
            evaluatedPrice = evalPrice,
            actualMovePct = movePct,
            wasAccurate = wasAccurate
        )
    }

    private fun saveLocalPsychAnswers(answers: Map<String, String>) {
        prefs.edit().putString(KEY_PSYCH_ANSWERS_JSON, serializePsychAnswersJson(answers)).apply()
        localPsychAnswersFlow.value = answers
    }

    private fun loadLocalPsychAnswers(): Map<String, String> {
        return parsePsychAnswersJson(prefs.getString(KEY_PSYCH_ANSWERS_JSON, null))
    }

    private fun saveLocalPredictions(items: List<PricePredictionRecord>) {
        prefs.edit().putString(KEY_PSYCH_PREDICTIONS_JSON, serializePredictionsJson(items)).apply()
        localPredictionsFlow.value = items
    }

    private fun loadLocalPredictions(): List<PricePredictionRecord> {
        return parsePredictionsJson(prefs.getString(KEY_PSYCH_PREDICTIONS_JSON, null))
    }

    private fun unwrapFirestore(t: Throwable): FirebaseFirestoreException? {
        return generateSequence(t) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
    }
}
