package com.example.data

import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.local.AdaptiveMlDao
import com.example.data.local.AppPreferencesStore
import com.example.data.local.AppTelemetryStore
import com.example.data.local.CloudTrafficPhase
import com.example.data.local.CloudTrafficStatusBus
import com.example.data.local.GoldHoldingDao
import com.example.data.local.GoldHoldingEntity
import com.example.data.local.LocalPortfolioDao
import com.example.data.local.LocalPortfolioHoldingEntity
import com.example.data.local.LocalWatchlistEntity
import com.example.data.local.MlModelWeightsEntity
import com.example.data.local.TradePulseDatabase
import com.example.data.local.UserHoldingDao
import com.example.data.local.UserHoldingEntity
import com.example.domain.AdaptiveMlLearningEngine
import com.example.domain.AppExecutionLogBus
import com.example.domain.AppWideTrafficAndLagSelfHealer
import com.example.domain.AutonomousAlgorithmSynthesizerEngine
import com.example.domain.GoldPlatformProvider
import com.example.domain.GoldProductCategory
import com.example.domain.PredictionDirection
import com.example.domain.PricePredictionRecord
import com.example.domain.ProcessLogCategory
import com.example.domain.ProcessLogSeverity
import com.example.domain.StrategyMode
import com.example.ui.theme.AppThemeMode
import com.example.util.AppLanguage
import com.example.util.DisplayCurrency
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

enum class CloudOperationType {
    GET, LIST, CREATE, UPDATE, DELETE, WRITE
}

data class CloudAccountInfo(
    val uid: String,
    val email: String,
    val displayName: String
)

data class CloudBackupStatusSnapshot(
    val account: CloudAccountInfo? = null,
    val lastBackupEpochMs: Long = 0L,
    val backedUpHoldingsCount: Int = 0,
    val backedUpWatchlistCount: Int = 0,
    val backedUpMlUpdates: Int = 0,
    val isSyncing: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val backedUpGoldCount: Int = 0,
    val isSigningIn: Boolean = false
)

data class CloudBackupResult(
    val holdingsSynced: Int,
    val watchlistSynced: Int,
    val mlUpdatesBackedUp: Int,
    val syncedAtEpochMs: Long,
    val synthGeneration: Int = 19,
    val goldSynced: Int = 0
)

data class CloudRestoreResult(
    val holdingsRestored: Int,
    val watchlistRestored: Int,
    val mlWeightsRestored: Boolean,
    val preferencesRestored: Boolean,
    val backupTimestampMs: Long,
    val synthAlgoRestored: Boolean = false,
    val synthGeneration: Int = 19,
    val mergedLocalItemsPushed: Boolean = false,
    val goldRestored: Int = 0
)

/**
 * Genuine Firebase Firestore Cloud Backup & Restore repository gated strictly behind
 * Google Sign-In via Jetpack Credential Manager (`GoogleAuthHelper` + `FirebaseAuth`).
 *
 * Uses the provisioned named Firestore database (`R.string.firestore_database_id`) and
 * never fabricates backup states when unauthenticated or offline.
 */
class CloudBackupRepository(
    private val context: Context,
    private val preferencesStore: AppPreferencesStore
) {
    companion object {
        private const val TAG = "CloudBackupRepo"
        private const val LOCAL_USER_ID = "local_device_user"
        private const val MODEL_KEY = "global_quant_v1"
        private const val BACKUP_DOC_ID = "app_state"
        private const val MAX_SYNTH_JSON_LEN = 16_000
        private const val MAX_REBALANCE_JSON_LEN = 4_000
        private const val KEY_EMBEDDED_GEMMA_BG = "__gemma_bg__"
        const val COLLECTION_PAGE_SIZE = 200L
        const val PREDICTIONS_BACKUP_LIMIT = 60L

        private val reconciledUids = ConcurrentHashMap.newKeySet<String>()

        fun hasHoldingChanged(
            quantity: Double,
            averagePrice: Double,
            notes: String?,
            remoteQty: Double?,
            remoteAvg: Double?,
            remoteNotes: String?
        ): Boolean {
            val cleanLocalNotes = notes?.trim()?.take(200)?.takeIf { it.isNotEmpty() }
            val cleanRemoteNotes = remoteNotes?.trim()?.take(200)?.takeIf { it.isNotEmpty() }
            val qtyDiff = remoteQty == null || kotlin.math.abs(quantity - remoteQty) > 1e-9
            val avgDiff = remoteAvg == null || kotlin.math.abs(averagePrice - remoteAvg) > 1e-9
            return qtyDiff || avgDiff || cleanLocalNotes != cleanRemoteNotes
        }

        fun hasWatchlistChanged(
            displayName: String,
            sortOrder: Int,
            remoteDisplayName: String?,
            remoteSortOrder: Int?
        ): Boolean {
            return remoteDisplayName != displayName || remoteSortOrder != sortOrder
        }

        fun hasGoldHoldingChanged(
            providerId: String,
            label: String,
            grams: Double,
            avgBuyPricePerGramIdr: Double,
            notes: String?,
            remoteProviderId: String?,
            remoteLabel: String?,
            remoteGrams: Double?,
            remoteAvgBuy: Double?,
            remoteNotes: String?
        ): Boolean {
            val cleanLocalNotes = notes?.trim()?.take(200)?.takeIf { it.isNotEmpty() }
            val cleanRemoteNotes = remoteNotes?.trim()?.take(200)?.takeIf { it.isNotEmpty() }
            val gramsDiff = remoteGrams == null || kotlin.math.abs(grams - remoteGrams) > 1e-9
            val priceDiff = remoteAvgBuy == null || kotlin.math.abs(avgBuyPricePerGramIdr - remoteAvgBuy) > 1e-6
            return remoteProviderId != providerId ||
                remoteLabel != label ||
                gramsDiff ||
                priceDiff ||
                cleanLocalNotes != cleanRemoteNotes
        }

        fun normalizeGoldProductType(raw: String): String {
            return if (raw == "ANTAM_FISIK") "ANTAM_FISIK" else "DIGITAL_PLUANG"
        }

        fun buildCreateGoldHoldingPayload(
            uid: String,
            holding: GoldHoldingEntity
        ): Map<String, Any> {
            val safeExternalId = holding.externalId.trim()
                .replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
                .take(128)
                .ifBlank { "gold_${System.currentTimeMillis()}" }
            val safeType = normalizeGoldProductType(holding.productType)
            val resolvedCategory = GoldProductCategory.fromStorageKey(safeType)
            val resolvedProvider = GoldPlatformProvider.fromKey(holding.providerId, resolvedCategory)
            val safeLabel = holding.label.trim().take(80).ifBlank { resolvedProvider.displayNameId }
            val safeGrams = holding.grams.takeIf { it.isFinite() }?.coerceIn(0.0001, 1_000_000.0) ?: 0.0001
            val safeAvg = holding.avgBuyPricePerGramIdr.takeIf { it.isFinite() }?.coerceIn(10_000.0, 100_000_000.0) ?: 10_000.0
            val safeNotes = holding.notes?.trim()?.take(200)?.takeIf { it.isNotEmpty() }
            val payload = mutableMapOf<String, Any>(
                "userId" to uid,
                "externalId" to safeExternalId,
                "productType" to safeType,
                "providerId" to resolvedProvider.providerKey.take(48),
                "label" to safeLabel,
                "grams" to safeGrams,
                "avgBuyPricePerGramIdr" to safeAvg,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (safeNotes != null) {
                payload["notes"] = safeNotes
            }
            return payload
        }

        fun buildUpdateGoldHoldingPayload(
            holding: GoldHoldingEntity,
            deleteNotesIfBlank: Boolean
        ): Map<String, Any> {
            val safeType = normalizeGoldProductType(holding.productType)
            val resolvedCategory = GoldProductCategory.fromStorageKey(safeType)
            val resolvedProvider = GoldPlatformProvider.fromKey(holding.providerId, resolvedCategory)
            val safeLabel = holding.label.trim().take(80).ifBlank { resolvedProvider.displayNameId }
            val safeGrams = holding.grams.takeIf { it.isFinite() }?.coerceIn(0.0001, 1_000_000.0) ?: 0.0001
            val safeAvg = holding.avgBuyPricePerGramIdr.takeIf { it.isFinite() }?.coerceIn(10_000.0, 100_000_000.0) ?: 10_000.0
            val safeNotes = holding.notes?.trim()?.take(200)?.takeIf { it.isNotEmpty() }
            val payload = mutableMapOf<String, Any>(
                "providerId" to resolvedProvider.providerKey.take(48),
                "label" to safeLabel,
                "grams" to safeGrams,
                "avgBuyPricePerGramIdr" to safeAvg,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (safeNotes != null) {
                payload["notes"] = safeNotes
            } else if (deleteNotesIfBlank) {
                payload["notes"] = FieldValue.delete()
            }
            return payload
        }
    }

    private val appContext: Context = context.applicationContext
    private val auth: FirebaseAuth?
        get() {
            if (com.google.firebase.FirebaseApp.getApps(appContext).isEmpty()) return null
            return runCatching { FirebaseAuth.getInstance() }.getOrNull()
        }
    private val firestore: FirebaseFirestore?
        get() {
            if (com.google.firebase.FirebaseApp.getApps(appContext).isEmpty()) return null
            return runCatching {
                FirebaseFirestore.getInstance(appContext.getString(R.string.firestore_database_id))
            }.getOrNull()
        }
    private val db: TradePulseDatabase by lazy { TradePulseDatabase.getInstance(appContext) }
    private val portfolioDao: LocalPortfolioDao by lazy { db.localPortfolioDao() }
    private val userHoldingDao: UserHoldingDao by lazy { db.userHoldingDao() }
    private val goldHoldingDao: GoldHoldingDao by lazy { db.goldHoldingDao() }
    private val mlDao: AdaptiveMlDao by lazy { db.adaptiveMlDao() }

    fun addAuthStateListener(listener: FirebaseAuth.AuthStateListener): Boolean {
        val firebaseAuth = auth ?: return false
        firebaseAuth.addAuthStateListener(listener)
        return true
    }

    fun removeAuthStateListener(listener: FirebaseAuth.AuthStateListener) {
        runCatching { auth?.removeAuthStateListener(listener) }
    }

    fun getSignedInAccount(): CloudAccountInfo? {
        val user = auth?.currentUser ?: return null
        return CloudAccountInfo(
            uid = user.uid,
            email = user.email.orEmpty(),
            displayName = user.displayName?.takeIf { it.isNotBlank() }
                ?: user.email?.substringBefore("@")
                ?: "Akun Google"
        )
    }

    fun isInitialReconcileCompleted(uid: String? = auth?.currentUser?.uid): Boolean {
        val id = uid ?: return true
        return reconciledUids.contains(id)
    }

    fun markSessionReconciled(uid: String) {
        if (uid.isNotBlank()) {
            reconciledUids.add(uid)
        }
    }

    suspend fun fetchRemoteBackupStatus(): CloudBackupStatusSnapshot = withContext(Dispatchers.IO) {
        val account = getSignedInAccount()
        if (account == null) {
            return@withContext CloudBackupStatusSnapshot(
                account = null,
                lastBackupEpochMs = 0L
            )
        }
        val dbFirestore = firestore ?: return@withContext CloudBackupStatusSnapshot(
            account = account,
            lastBackupEpochMs = AppTelemetryStore.getLastRealCloudBackupEpochMs(appContext),
            errorMessage = "Firebase Cloud belum dikonfigurasi pada build ini."
        )

        val path = "users/${account.uid}/backups/$BACKUP_DOC_ID"
        try {
            val doc = dbFirestore
                .collection("users").document(account.uid)
                .collection("backups").document(BACKUP_DOC_ID)
                .get()
                .await()

            AppTelemetryStore.recordCloudOrAiExchange(approxBytes = 900L)

            if (!doc.exists()) {
                return@withContext CloudBackupStatusSnapshot(
                    account = account,
                    lastBackupEpochMs = 0L,
                    backedUpHoldingsCount = 0,
                    backedUpWatchlistCount = 0,
                    backedUpMlUpdates = 0
                )
            }

            val updatedTs = doc.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val updatedMs = updatedTs?.toDate()?.time
                ?: AppTelemetryStore.getLastRealCloudBackupEpochMs(appContext)
            val holdingsCount = (doc.get("holdingsCount") as? Number)?.toInt() ?: 0
            val goldCount = (doc.get("goldHoldingsCount") as? Number)?.toInt() ?: 0
            val watchlistCount = (doc.get("watchlistCount") as? Number)?.toInt() ?: 0
            val mlUpdates = (doc.get("mlTotalUpdates") as? Number)?.toInt() ?: 0

            if (updatedMs > 0L) {
                AppTelemetryStore.recordRealCloudBackupSuccess(
                    context = appContext,
                    holdingsCount = holdingsCount,
                    watchlistCount = watchlistCount,
                    timestampMs = updatedMs
                )
            }

            CloudBackupStatusSnapshot(
                account = account,
                lastBackupEpochMs = updatedMs,
                backedUpHoldingsCount = holdingsCount,
                backedUpWatchlistCount = watchlistCount,
                backedUpMlUpdates = mlUpdates,
                backedUpGoldCount = goldCount
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logStructuredFirestoreError(e, CloudOperationType.GET, path)
            val cachedMs = AppTelemetryStore.getLastRealCloudBackupEpochMs(appContext)
            val (hCount, wCount) = AppTelemetryStore.getLastRealCloudBackupCounts(appContext)
            CloudBackupStatusSnapshot(
                account = account,
                lastBackupEpochMs = cachedMs,
                backedUpHoldingsCount = hCount,
                backedUpWatchlistCount = wCount,
                errorMessage = friendlyError(e)
            )
        }
    }

    /**
     * Performs a real authenticated backup of local Portfolio Holdings, Watchlist items,
     * ML calibration weights, and user preferences to Firebase Firestore.
     */
    suspend fun backupAllToCloud(
        silent: Boolean = false,
        includePortfolioCollections: Boolean = true
    ): Result<CloudBackupResult> = withContext(Dispatchers.IO) {
        val firebaseAuth = auth
        val dbFirestore = firestore
        if (firebaseAuth == null || dbFirestore == null) {
            return@withContext Result.failure(
                IllegalStateException("Firebase Cloud belum dikonfigurasi pada build ini.")
            )
        }
        val uid = firebaseAuth.currentUser?.uid
            ?: return@withContext Result.failure(IllegalStateException("Masuk dengan akun Google terlebih dahulu untuk mencadangkan ke Cloud."))

        val basePath = "users/$uid"
        try {
            if (!silent) {
                CloudTrafficStatusBus.emit(
                    phase = CloudTrafficPhase.PREPARING_TRANSFER,
                    progress = 0.15f,
                    titleId = "Menyiapkan Cadangan Cloud",
                    titleEn = "Preparing Cloud Backup",
                    detailId = "Mengumpulkan portofolio, watchlist & bobot ML...",
                    detailEn = "Collecting portfolio, watchlist & ML weights...",
                    cacheMb = 0.0
                )
            }
            val localHoldings = portfolioDao.getHoldingsForUser(LOCAL_USER_ID)
            val localGoldHoldings = goldHoldingDao.getAllGoldHoldings()
            val localWatchlist = portfolioDao.getAllWatchlist()
            val mlWeights = mlDao.getWeights(MODEL_KEY)
            val prefs = preferencesStore.load()

            val userRef = dbFirestore.collection("users").document(uid)
            val holdingsCol = userRef.collection("holdings")
            val goldHoldingsCol = userRef.collection("goldHoldings")
            val watchlistCol = userRef.collection("watchlist")
            val backupRef = userRef.collection("backups").document(BACKUP_DOC_ID)

            if (!silent) {
                CloudTrafficStatusBus.emit(
                    phase = CloudTrafficPhase.OFFLOADING_TO_CLOUD,
                    progress = 0.45f,
                    titleId = "Menyiarkan ke Firebase Cloud",
                    titleEn = "Syncing to Firebase Cloud",
                    detailId = "Mengunggah ${localHoldings.size} aset, ${localGoldHoldings.size} emas & ${localWatchlist.size} pantauan...",
                    detailEn = "Uploading ${localHoldings.size} holdings, ${localGoldHoldings.size} gold & ${localWatchlist.size} watchlist...",
                    cacheMb = 0.0,
                    offloadedCount = localHoldings.size + localGoldHoldings.size + localWatchlist.size
                )
            }

            // 1. Sync Holdings, Watchlist, Gold, Psychology & Predictions via parallel bounded reads + diff-skipped WriteBatch
            val localHoldingIds = mutableSetOf<String>()
            val localGoldIds = mutableSetOf<String>()
            val localWatchIds = mutableSetOf<String>()
            var approxBytes = 0L
            val writer = FirestoreBatchWriter(dbFirestore)

            val existingBackup: DocumentSnapshot
            if (includePortfolioCollections) {
                val featuresPrefs = appContext.getSharedPreferences(TradingFeaturesRepository.PREFS_NAME, Context.MODE_PRIVATE)
                val psychDocRef = userRef.collection("psychologyProfiles")
                    .document(TradingFeaturesRepository.DEFAULT_PSYCH_PROFILE_DOC_ID)
                val predictionsCol = userRef.collection("pricePredictions")

                val (existingHoldingDocs, existingWatchDocs, existingGoldDocs, existingPsychDoc, existingPredDocs, fetchedBackup) = coroutineScope {
                    val hDef = async {
                        FirestoreBatchWriter.fetchCollectionPaginated(holdingsCol, COLLECTION_PAGE_SIZE, 500)
                            .associateBy { it.id }
                    }
                    val wDef = async {
                        FirestoreBatchWriter.fetchCollectionPaginated(watchlistCol, COLLECTION_PAGE_SIZE, 500)
                            .associateBy { it.id }
                    }
                    val gDef = async {
                        FirestoreBatchWriter.fetchCollectionPaginated(goldHoldingsCol, COLLECTION_PAGE_SIZE, 500)
                            .associateBy { it.id }
                    }
                    val pDef = async { psychDocRef.get().await() }
                    val prDef = async {
                        predictionsCol
                            .orderBy("createdAtMillis", Query.Direction.DESCENDING)
                            .limit(PREDICTIONS_BACKUP_LIMIT)
                            .get()
                            .await()
                            .documents
                            .associateBy { it.id }
                    }
                    val bDef = async { backupRef.get().await() }
                    CloudBackupFetchBundle(
                        holdings = hDef.await(),
                        watchlist = wDef.await(),
                        gold = gDef.await(),
                        psych = pDef.await(),
                        predictions = prDef.await(),
                        backup = bDef.await()
                    )
                }
                existingBackup = fetchedBackup

                for (holding in localHoldings.take(500)) {
                    val docId = sanitizeDocId(holding.id)
                    if (docId.isBlank()) continue
                    localHoldingIds.add(docId)
                    val safeQty = holding.quantity.takeIf { it.isFinite() }?.coerceIn(0.000001, 1_000_000_000.0) ?: 0.000001
                    val safeAvg = holding.averagePrice.takeIf { it.isFinite() }?.coerceIn(0.000001, 100_000_000_000.0) ?: 0.000001
                    val safeNotes = holding.notes?.trim()?.take(200)?.takeIf { it.isNotEmpty() }

                    val existingDoc = existingHoldingDocs[docId]
                    if (existingDoc != null && existingDoc.exists()) {
                        val changed = hasHoldingChanged(
                            quantity = safeQty,
                            averagePrice = safeAvg,
                            notes = safeNotes,
                            remoteQty = (existingDoc.get("quantity") as? Number)?.toDouble(),
                            remoteAvg = (existingDoc.get("averagePrice") as? Number)?.toDouble(),
                            remoteNotes = existingDoc.getString("notes")
                        )
                        if (changed) {
                            val updateMap = mutableMapOf<String, Any>(
                                "quantity" to safeQty,
                                "averagePrice" to safeAvg,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                            if (safeNotes != null) {
                                updateMap["notes"] = safeNotes
                            } else if (existingDoc.contains("notes")) {
                                updateMap["notes"] = FieldValue.delete()
                            }
                            writer.update(holdingsCol.document(docId), updateMap)
                            approxBytes += 420L
                        }
                    } else {
                        val createMap = mutableMapOf<String, Any>(
                            "userId" to uid,
                            "symbol" to holding.symbol.trim().take(20).ifBlank { "ASSET" },
                            "tvSymbol" to holding.tvSymbol.trim().take(40).ifBlank { holding.symbol.take(40) },
                            "dataSymbol" to holding.dataSymbol.trim().take(30).ifBlank { holding.symbol.take(30) },
                            "displayName" to holding.displayName.trim().take(100).ifBlank { holding.symbol.take(100) },
                            "exchange" to holding.exchange.trim().take(24).ifBlank { "GLOBAL" },
                            "category" to normalizeValidCategory(holding.category),
                            "quantity" to safeQty,
                            "averagePrice" to safeAvg,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                        if (safeNotes != null) {
                            createMap["notes"] = safeNotes
                        }
                        writer.set(holdingsCol.document(docId), createMap)
                        approxBytes += 420L
                    }
                }
                for ((remoteId, _) in existingHoldingDocs) {
                    if (remoteId !in localHoldingIds) {
                        writer.delete(holdingsCol.document(remoteId))
                        approxBytes += 120L
                    }
                }

                // 2. Sync Watchlist (with sortOrder & diff-skipping)
                localWatchlist.take(500).forEachIndexed { index, item ->
                    val docId = sanitizeDocId(item.tvSymbol)
                    if (docId.isBlank()) return@forEachIndexed
                    localWatchIds.add(docId)
                    val safeName = item.displayName.trim().take(100).ifBlank { item.symbol.take(100) }
                    val safeOrder = index.coerceIn(0, 10_000)

                    val existingDoc = existingWatchDocs[docId]
                    if (existingDoc != null && existingDoc.exists()) {
                        val changed = hasWatchlistChanged(
                            displayName = safeName,
                            sortOrder = safeOrder,
                            remoteDisplayName = existingDoc.getString("displayName"),
                            remoteSortOrder = (existingDoc.get("sortOrder") as? Number)?.toInt()
                        )
                        if (changed) {
                            writer.update(
                                watchlistCol.document(docId),
                                mapOf(
                                    "displayName" to safeName,
                                    "sortOrder" to safeOrder,
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                            approxBytes += 320L
                        }
                    } else {
                        writer.set(
                            watchlistCol.document(docId),
                            mapOf(
                                "userId" to uid,
                                "symbol" to item.symbol.trim().take(20).ifBlank { "ASSET" },
                                "tvSymbol" to item.tvSymbol.trim().take(40).ifBlank { item.symbol.take(40) },
                                "dataSymbol" to item.dataSymbol.trim().take(30).ifBlank { item.symbol.take(30) },
                                "displayName" to safeName,
                                "exchange" to item.exchange.trim().take(24).ifBlank { "GLOBAL" },
                                "category" to normalizeValidCategory(item.category),
                                "sortOrder" to safeOrder,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        approxBytes += 320L
                    }
                }
                for ((remoteId, _) in existingWatchDocs) {
                    if (remoteId !in localWatchIds) {
                        writer.delete(watchlistCol.document(remoteId))
                        approxBytes += 120L
                    }
                }

                // 2b. Sync Gold Holdings (Multi-Platform Digital & Physical Gold, diff-skipped)
                for (gold in localGoldHoldings.take(500)) {
                    val docId = sanitizeDocId(gold.externalId)
                    if (docId.isBlank()) continue
                    localGoldIds.add(docId)

                    val existingDoc = existingGoldDocs[docId]
                    val normalizedType = normalizeGoldProductType(gold.productType)
                    val sameImmutableKeys = existingDoc != null &&
                        existingDoc.exists() &&
                        existingDoc.getString("productType") == normalizedType &&
                        existingDoc.getString("externalId") == docId

                    if (sameImmutableKeys && existingDoc != null) {
                        val safeGrams = gold.grams.takeIf { it.isFinite() }?.coerceIn(0.0001, 1_000_000.0) ?: 0.01
                        val safeAvg = gold.avgBuyPricePerGramIdr.takeIf { it.isFinite() }?.coerceIn(10_000.0, 100_000_000.0) ?: 10_000.0
                        val safeLabel = gold.label.trim().take(80).ifBlank { "Emas" }
                        val safeProvider = gold.providerId.trim().take(48).ifBlank { "PLUANG" }
                        val changed = hasGoldHoldingChanged(
                            providerId = safeProvider,
                            label = safeLabel,
                            grams = safeGrams,
                            avgBuyPricePerGramIdr = safeAvg,
                            notes = gold.notes,
                            remoteProviderId = existingDoc.getString("providerId"),
                            remoteLabel = existingDoc.getString("label"),
                            remoteGrams = (existingDoc.get("grams") as? Number)?.toDouble(),
                            remoteAvgBuy = (existingDoc.get("avgBuyPricePerGramIdr") as? Number)?.toDouble(),
                            remoteNotes = existingDoc.getString("notes")
                        )
                        if (changed) {
                            val updateMap = buildUpdateGoldHoldingPayload(
                                holding = gold,
                                deleteNotesIfBlank = existingDoc.contains("notes")
                            )
                            writer.update(goldHoldingsCol.document(docId), updateMap)
                            approxBytes += 360L
                        }
                    } else {
                        val createMap = buildCreateGoldHoldingPayload(uid, gold.copy(externalId = docId))
                        writer.set(goldHoldingsCol.document(docId), createMap)
                        approxBytes += 360L
                    }
                }
                for ((remoteId, _) in existingGoldDocs) {
                    if (remoteId !in localGoldIds) {
                        writer.delete(goldHoldingsCol.document(remoteId))
                        approxBytes += 120L
                    }
                }

                // 2c. Sync Cognitive Psychology Quiz Profile (`psychologyProfiles/default`, diff-skipped)
                val localPsychAnswers = TradingFeaturesRepository.parsePsychAnswersJson(
                    featuresPrefs.getString(TradingFeaturesRepository.KEY_PSYCH_ANSWERS_JSON, null)
                )
                val serializedPsych = TradingFeaturesRepository.serializePsychAnswersJson(localPsychAnswers)
                if (existingPsychDoc.exists()) {
                    val remoteAnswers = existingPsychDoc.getString("answersJson")
                    val remoteCount = (existingPsychDoc.get("answeredCount") as? Number)?.toInt()
                    if (remoteAnswers != serializedPsych || remoteCount != localPsychAnswers.size) {
                        writer.update(
                            psychDocRef,
                            TradingFeaturesRepository.buildUpdatePsychologyProfilePayload(localPsychAnswers)
                        )
                        approxBytes += 280L
                    }
                } else if (localPsychAnswers.isNotEmpty()) {
                    writer.set(
                        psychDocRef,
                        TradingFeaturesRepository.buildCreatePsychologyProfilePayload(uid, localPsychAnswers)
                    )
                    approxBytes += 320L
                }

                // 2d. Sync Live Price Prediction Quiz History (`pricePredictions/*`, batched)
                val localPredictions = TradingFeaturesRepository.parsePredictionsJson(
                    featuresPrefs.getString(TradingFeaturesRepository.KEY_PSYCH_PREDICTIONS_JSON, null)
                )
                val localPredIds = mutableSetOf<String>()
                for (pred in localPredictions.take(PREDICTIONS_BACKUP_LIMIT.toInt())) {
                    val docId = sanitizeDocId(pred.id)
                    if (docId.isBlank()) continue
                    localPredIds.add(docId)
                    val existingDoc = existingPredDocs[docId]
                    if (existingDoc != null && existingDoc.exists()) {
                        if (pred.wasAccurate != null && existingDoc.getBoolean("wasAccurate") == null) {
                            writer.update(
                                predictionsCol.document(docId),
                                TradingFeaturesRepository.buildEvaluatePredictionPayload(pred)
                            )
                            approxBytes += 300L
                        }
                    } else {
                        writer.set(
                            predictionsCol.document(docId),
                            TradingFeaturesRepository.buildCreatePredictionPayload(uid, pred)
                        )
                        approxBytes += 300L
                    }
                }
                for ((remoteId, _) in existingPredDocs) {
                    if (remoteId !in localPredIds) {
                        writer.delete(predictionsCol.document(remoteId))
                        approxBytes += 100L
                    }
                }
            } else {
                for (holding in localHoldings.take(500)) {
                    val docId = sanitizeDocId(holding.id)
                    if (docId.isNotBlank()) localHoldingIds.add(docId)
                }
                for (gold in localGoldHoldings.take(500)) {
                    val docId = sanitizeDocId(gold.externalId)
                    if (docId.isNotBlank()) localGoldIds.add(docId)
                }
                for (item in localWatchlist.take(500)) {
                    val docId = sanitizeDocId(item.tvSymbol)
                    if (docId.isNotBlank()) localWatchIds.add(docId)
                }
                existingBackup = backupRef.get().await()
            }

            // 3. Sync ML Calibration + Preferences Backup Document (`backups/app_state`) in the same WriteBatch
            if (!silent) {
                CloudTrafficStatusBus.emit(
                    phase = CloudTrafficPhase.CLOUD_PROCESSING,
                    progress = 0.80f,
                    titleId = "Menyimpan Bobot & Preferensi",
                    titleEn = "Saving Weights & Preferences",
                    detailId = "Memverifikasi status pembelajaran & preferensi...",
                    detailEn = "Saving ML calibration & user preferences...",
                    cacheMb = 0.0,
                    offloadedCount = localHoldingIds.size + localWatchIds.size
                )
            }
            AutonomousAlgorithmSynthesizerEngine.initPersistence(appContext)
            if (existingBackup.exists()) {
                val remoteSynthGen = (existingBackup.get("synthGeneration") as? Number)?.toInt() ?: 19
                val remoteSynthJson = existingBackup.getString("synthAlgoJson").orEmpty()
                val localGen = AutonomousAlgorithmSynthesizerEngine.activeAlgorithmFlow.value.generation
                if (remoteSynthJson.isNotBlank() && remoteSynthGen > localGen) {
                    AutonomousAlgorithmSynthesizerEngine.importStateJson(
                        json = remoteSynthJson,
                        keepHigherLocalGen = true
                    )
                }
            }

            val mlSnap = AdaptiveMlLearningEngine.getCalibrationSnapshot()
            val liveExpertCsv = AdaptiveMlLearningEngine.exportPersistedExpertAndConfusionCsv()
            val rawExpertCsv = if (mlSnap.totalUpdates >= (mlWeights?.totalUpdates ?: 0) || liveExpertCsv.contains("__DIAG__:")) {
                liveExpertCsv
            } else {
                mlWeights?.expertWeightsCsv?.takeIf { it.isNotBlank() } ?: liveExpertCsv
            }
            val featureCsv = (if (mlSnap.totalUpdates >= (mlWeights?.totalUpdates ?: 0)) {
                AdaptiveMlLearningEngine.exportFeatureWeightsCsv()
            } else {
                mlWeights?.featureWeightsCsv?.takeIf { it.isNotBlank() } ?: AdaptiveMlLearningEngine.exportFeatureWeightsCsv()
            }).take(1024)
            val expertCsv = trimSemicolonCsvToLimit(rawExpertCsv, 1024)
            val totalMlUpdates = maxOf(mlWeights?.totalUpdates ?: 0, mlSnap.totalUpdates).coerceIn(0, 10_000_000)
            val totalMlEpisodes = maxOf(mlWeights?.evaluatedEpisodes ?: 0, mlSnap.evaluatedEpisodes).coerceIn(0, 10_000_000)
            val activeSynth = AutonomousAlgorithmSynthesizerEngine.activeAlgorithmFlow.value
            val synthGen = activeSynth.generation.coerceIn(19, 1_000_000)
            val rawSynthJson = AutonomousAlgorithmSynthesizerEngine.exportStateJson()
            val safeSynthJson = rawSynthJson.takeIf { it.length <= MAX_SYNTH_JSON_LEN }
            val safeRebalanceJson = serializeRebalanceTargetsJson(prefs.rebalanceTargets)

            if (existingBackup.exists()) {
                val updatePayload = mutableMapOf<String, Any>(
                    "holdingsCount" to localHoldingIds.size,
                    "goldHoldingsCount" to localGoldIds.size,
                    "watchlistCount" to localWatchIds.size,
                    "mlTotalUpdates" to totalMlUpdates,
                    "mlEvaluatedEpisodes" to totalMlEpisodes,
                    "featureWeightsCsv" to featureCsv,
                    "expertWeightsCsv" to expertCsv,
                    "languageCode" to prefs.language.name,
                    "currencyCode" to prefs.currency.name,
                    "strategyMode" to prefs.strategyMode.name,
                    "themeMode" to prefs.themeMode.name,
                    "synthGeneration" to synthGen,
                    "rebalanceTargetsJson" to safeRebalanceJson,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (safeSynthJson != null) {
                    updatePayload["synthAlgoJson"] = safeSynthJson
                }
                writer.update(backupRef, updatePayload)
            } else {
                val createPayload = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "holdingsCount" to localHoldingIds.size,
                    "goldHoldingsCount" to localGoldIds.size,
                    "watchlistCount" to localWatchIds.size,
                    "mlTotalUpdates" to totalMlUpdates,
                    "mlEvaluatedEpisodes" to totalMlEpisodes,
                    "featureWeightsCsv" to featureCsv,
                    "expertWeightsCsv" to expertCsv,
                    "languageCode" to prefs.language.name,
                    "currencyCode" to prefs.currency.name,
                    "strategyMode" to prefs.strategyMode.name,
                    "themeMode" to prefs.themeMode.name,
                    "synthGeneration" to synthGen,
                    "rebalanceTargetsJson" to safeRebalanceJson,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (safeSynthJson != null) {
                    createPayload["synthAlgoJson"] = safeSynthJson
                }
                writer.set(backupRef, createPayload)
            }
            writer.commitAll()
            approxBytes += 1_200L + (safeSynthJson?.length ?: 0)
            reconciledUids.add(uid)

            val now = System.currentTimeMillis()
            AppTelemetryStore.recordCloudOrAiExchange(approxBytes = approxBytes.coerceAtLeast(1_200L))
            AppTelemetryStore.recordRealCloudBackupSuccess(
                context = appContext,
                holdingsCount = localHoldingIds.size,
                watchlistCount = localWatchIds.size,
                timestampMs = now
            )

            if (!silent) {
                CloudTrafficStatusBus.emit(
                    phase = CloudTrafficPhase.COMPLETED,
                    progress = 1f,
                    titleId = "Cadangan Cloud Selesai",
                    titleEn = "Cloud Backup Complete",
                    detailId = "${localHoldingIds.size} aset, ${localGoldIds.size} emas, ${localWatchIds.size} watchlist disiarkan.",
                    detailEn = "${localHoldingIds.size} holdings, ${localGoldIds.size} gold, ${localWatchIds.size} watchlist synced.",
                    cacheMb = 0.0,
                    offloadedCount = localHoldingIds.size + localGoldIds.size + localWatchIds.size
                )
                CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
                    CloudTrafficStatusBus.clearAfterDelay(1_800L)
                }
            }

            AppWideTrafficAndLagSelfHealer.recordCloudBackupOutcome(succeeded = true)
            Result.success(
                CloudBackupResult(
                    holdingsSynced = localHoldingIds.size,
                    watchlistSynced = localWatchIds.size,
                    mlUpdatesBackedUp = totalMlUpdates,
                    syncedAtEpochMs = now,
                    synthGeneration = synthGen,
                    goldSynced = localGoldIds.size
                )
            )
        } catch (e: CancellationException) {
            if (!silent) CloudTrafficStatusBus.clearImmediately()
            throw e
        } catch (e: Exception) {
            if (!silent) CloudTrafficStatusBus.clearImmediately()
            logStructuredFirestoreError(e, CloudOperationType.WRITE, basePath)
            val errMsg = friendlyError(e)
            AppWideTrafficAndLagSelfHealer.recordCloudBackupOutcome(succeeded = false, errorDetail = errMsg)
            Result.failure(Exception(errMsg, e))
        }
    }

    /**
     * Automatically reconciles Cloud state on Google sign-in or app launch BEFORE any background
     * auto-backup runs, guaranteeing that signing into an existing account restores portfolio,
     * watchlist, preferences, ML calibration, and synthesized AI generations automatically with
     * zero manual taps and zero empty-device overwrites.
     */
    suspend fun reconcileCloudOnSessionStart(): Result<CloudRestoreResult> = withContext(Dispatchers.IO) {
        val firebaseAuth = auth
        val dbFirestore = firestore
        if (firebaseAuth == null || dbFirestore == null) {
            return@withContext Result.failure(
                IllegalStateException("Firebase Cloud belum dikonfigurasi pada build ini.")
            )
        }
        val uid = firebaseAuth.currentUser?.uid
            ?: return@withContext Result.failure(IllegalStateException("Belum masuk akun Google."))

        val basePath = "users/$uid"
        try {
            AutonomousAlgorithmSynthesizerEngine.initPersistence(appContext)
            val userRef = dbFirestore.collection("users").document(uid)
            val fetched = fetchUserCloudStateParallel(userRef)
            val holdingsDocs = fetched.holdingsDocs
            val goldHoldingsDocs = fetched.goldDocs
            val watchlistDocs = fetched.watchlistDocs
            val psychProfileDoc = fetched.psychDoc
            val predictionsDocs = fetched.predictionDocs
            val backupDoc = fetched.backupDoc

            AppTelemetryStore.recordCloudOrAiExchange(
                approxBytes = (600L + holdingsDocs.size * 380L + goldHoldingsDocs.size * 340L + watchlistDocs.size * 280L + predictionsDocs.size * 280L).coerceAtLeast(600L)
            )

            if (holdingsDocs.isEmpty() && goldHoldingsDocs.isEmpty() && watchlistDocs.isEmpty() && !psychProfileDoc.exists() && predictionsDocs.isEmpty() && !backupDoc.exists()) {
                reconciledUids.add(uid)
                val backupRes = backupAllToCloud(silent = true)
                val synced = backupRes.getOrNull()
                return@withContext Result.success(
                    CloudRestoreResult(
                        holdingsRestored = synced?.holdingsSynced ?: 0,
                        watchlistRestored = synced?.watchlistSynced ?: 0,
                        mlWeightsRestored = false,
                        preferencesRestored = false,
                        backupTimestampMs = synced?.syncedAtEpochMs ?: System.currentTimeMillis(),
                        synthAlgoRestored = false,
                        synthGeneration = synced?.synthGeneration ?: AutonomousAlgorithmSynthesizerEngine.activeAlgorithmFlow.value.generation,
                        mergedLocalItemsPushed = synced != null,
                        goldRestored = synced?.goldSynced ?: 0
                    )
                )
            }

            val now = System.currentTimeMillis()
            val remoteHoldings = parseHoldingsSnapshot(holdingsDocs, now)
            val remoteGoldHoldings = parseGoldHoldingsSnapshot(goldHoldingsDocs, now)
            val remoteWatchlist = parseWatchlistSnapshot(watchlistDocs, now)

            val localHoldings = portfolioDao.getHoldingsForUser(LOCAL_USER_ID)
            val localGoldHoldings = goldHoldingDao.getAllGoldHoldings()
            val localWatchlist = portfolioDao.getAllWatchlist()
            val lastSyncedBefore = AppTelemetryStore.getLastRealCloudBackupEpochMs(appContext)

            // Merge pre-login offline holdings only when connecting an unsynced local cache,
            // while preferring authoritative remote holdings for shared symbols or returning sessions.
            val remoteHoldingSyms = remoteHoldings.map { it.tvSymbol.uppercase(Locale.US) }.toSet()
            val uniqueLocalHoldings = if (lastSyncedBefore == 0L) {
                localHoldings.filter { it.tvSymbol.uppercase(Locale.US) !in remoteHoldingSyms }
            } else {
                emptyList()
            }
            val mergedHoldings = remoteHoldings + uniqueLocalHoldings
            if (remoteHoldings.isNotEmpty() || backupDoc.exists()) {
                portfolioDao.replaceHoldingsForUser(LOCAL_USER_ID, mergedHoldings)
                val existingByExt = userHoldingDao.getAllHoldings().associateBy { it.externalId }
                userHoldingDao.replaceAllHoldings(
                    mergedHoldings.map { entity ->
                        val prev = existingByExt[entity.id]
                        UserHoldingEntity.fromPortfolioHolding(
                            holding = entity.toDomain(),
                            lastKnownPrice = prev?.lastKnownPrice ?: 0.0,
                            lastPriceUpdatedMillis = prev?.lastPriceUpdatedMillis ?: 0L
                        )
                    }
                )
            }

            val remoteGoldIds = remoteGoldHoldings.map { it.externalId }.toSet()
            val cloudHasGoldSchema = goldHoldingsDocs.isNotEmpty() || (backupDoc.exists() && backupDoc.contains("goldHoldingsCount"))
            val uniqueLocalGoldHoldings = if (lastSyncedBefore == 0L || !cloudHasGoldSchema) {
                localGoldHoldings.filter { it.externalId !in remoteGoldIds }
            } else {
                emptyList()
            }
            val mergedGoldHoldings = remoteGoldHoldings + uniqueLocalGoldHoldings
            if (remoteGoldHoldings.isNotEmpty() || cloudHasGoldSchema) {
                goldHoldingDao.replaceAllGoldHoldings(mergedGoldHoldings)
            }

            val remoteWatchSyms = remoteWatchlist.map { it.tvSymbol.uppercase(Locale.US) }.toSet()
            val uniqueLocalWatchlist = if (lastSyncedBefore == 0L) {
                localWatchlist.filter { it.tvSymbol.uppercase(Locale.US) !in remoteWatchSyms }
            } else {
                emptyList()
            }
            val mergedWatchlist = remoteWatchlist + uniqueLocalWatchlist
            if (remoteWatchlist.isNotEmpty() || backupDoc.exists()) {
                portfolioDao.replaceWatchlist(mergedWatchlist)
            }

            val applied = if (backupDoc.exists()) {
                applyBackupDocState(
                    backupDoc = backupDoc,
                    holdingsCount = mergedHoldings.size,
                    watchlistCount = mergedWatchlist.size,
                    keepHigherLocalMlAndSynth = true,
                    now = now
                )
            } else {
                AppliedBackupOutcome()
            }

            reconciledUids.add(uid)

            val featuresPrefs = appContext.getSharedPreferences(TradingFeaturesRepository.PREFS_NAME, Context.MODE_PRIVATE)
            val localPsychAnswers = TradingFeaturesRepository.parsePsychAnswersJson(
                featuresPrefs.getString(TradingFeaturesRepository.KEY_PSYCH_ANSWERS_JSON, null)
            )
            val remotePsychAnswers = if (psychProfileDoc.exists()) {
                TradingFeaturesRepository.parsePsychAnswersJson(psychProfileDoc.getString("answersJson"))
            } else {
                emptyMap()
            }
            val uniqueLocalPsych = if (lastSyncedBefore == 0L || !psychProfileDoc.exists()) {
                localPsychAnswers.filterKeys { it !in remotePsychAnswers }
            } else {
                emptyMap()
            }
            val mergedPsychAnswers = remotePsychAnswers + uniqueLocalPsych
            if (psychProfileDoc.exists() || uniqueLocalPsych.isNotEmpty()) {
                featuresPrefs.edit().putString(
                    TradingFeaturesRepository.KEY_PSYCH_ANSWERS_JSON,
                    TradingFeaturesRepository.serializePsychAnswersJson(mergedPsychAnswers)
                ).apply()
            }

            val remotePredictions = parsePredictionsSnapshot(predictionsDocs)
            val localPredictions = TradingFeaturesRepository.parsePredictionsJson(
                featuresPrefs.getString(TradingFeaturesRepository.KEY_PSYCH_PREDICTIONS_JSON, null)
            )
            val remotePredIds = remotePredictions.map { it.id }.toSet()
            val uniqueLocalPredictions = if (lastSyncedBefore == 0L || predictionsDocs.isEmpty()) {
                localPredictions.filter { sanitizeDocId(it.id) !in remotePredIds && it.id !in remotePredIds }
            } else {
                emptyList()
            }
            val mergedPredictions = (remotePredictions + uniqueLocalPredictions)
                .sortedByDescending { it.createdAtMillis }
                .take(60)
            if (predictionsDocs.isNotEmpty() || uniqueLocalPredictions.isNotEmpty()) {
                featuresPrefs.edit().putString(
                    TradingFeaturesRepository.KEY_PSYCH_PREDICTIONS_JSON,
                    TradingFeaturesRepository.serializePredictionsJson(mergedPredictions)
                ).apply()
            }

            val remoteSynthGen = if (backupDoc.exists()) {
                (backupDoc.get("synthGeneration") as? Number)?.toInt() ?: 19
            } else 19
            val localSynthGen = AutonomousAlgorithmSynthesizerEngine.activeAlgorithmFlow.value.generation
            val needsPushBack = uniqueLocalHoldings.isNotEmpty() ||
                uniqueLocalGoldHoldings.isNotEmpty() ||
                uniqueLocalWatchlist.isNotEmpty() ||
                uniqueLocalPsych.isNotEmpty() ||
                uniqueLocalPredictions.isNotEmpty() ||
                localSynthGen > remoteSynthGen ||
                applied.localHadNewerMl

            if (needsPushBack) {
                backupAllToCloud(silent = true)
            }

            AppExecutionLogBus.log(
                category = ProcessLogCategory.CLOUD_CACHE,
                severity = ProcessLogSeverity.INFO,
                algorithmName = "CloudAutoReconcile",
                stageFlow = "Firestore -> AutoRestore & Parity",
                message = "Sinkronisasi akun otomatis selesai (${mergedHoldings.size} portofolio, ${mergedGoldHoldings.size} emas, ${mergedWatchlist.size} watchlist, Gen-${AutonomousAlgorithmSynthesizerEngine.activeAlgorithmFlow.value.generation})."
            )

            Result.success(
                CloudRestoreResult(
                    holdingsRestored = mergedHoldings.size,
                    watchlistRestored = mergedWatchlist.size,
                    mlWeightsRestored = applied.mlRestored,
                    preferencesRestored = applied.prefsRestored,
                    backupTimestampMs = applied.backupTs.takeIf { it > 0L } ?: now,
                    synthAlgoRestored = applied.synthRestored,
                    synthGeneration = AutonomousAlgorithmSynthesizerEngine.activeAlgorithmFlow.value.generation,
                    mergedLocalItemsPushed = needsPushBack,
                    goldRestored = mergedGoldHoldings.size
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logStructuredFirestoreError(e, CloudOperationType.GET, basePath)
            Result.failure(Exception(friendlyError(e), e))
        }
    }

    /**
     * Restores authenticated user's real Portfolio Holdings, Watchlist, ML calibration weights,
     * synthesized AI generations, and app preferences from Firebase Firestore into local storage.
     */
    suspend fun restoreFromCloud(): Result<CloudRestoreResult> = withContext(Dispatchers.IO) {
        val firebaseAuth = auth
        val dbFirestore = firestore
        if (firebaseAuth == null || dbFirestore == null) {
            return@withContext Result.failure(
                IllegalStateException("Firebase Cloud belum dikonfigurasi pada build ini.")
            )
        }
        val uid = firebaseAuth.currentUser?.uid
            ?: return@withContext Result.failure(IllegalStateException("Masuk dengan akun Google terlebih dahulu untuk memulihkan data."))

        val basePath = "users/$uid"
        try {
            AutonomousAlgorithmSynthesizerEngine.initPersistence(appContext)
            CloudTrafficStatusBus.emit(
                phase = CloudTrafficPhase.PREPARING_TRANSFER,
                progress = 0.20f,
                titleId = "Mengambil Data Cloud",
                titleEn = "Fetching Cloud Backup",
                detailId = "Menghubungkan ke cadangan Firebase Firestore...",
                detailEn = "Connecting to Firebase Firestore backup...",
                cacheMb = 0.0
            )
            val userRef = dbFirestore.collection("users").document(uid)
            val fetched = fetchUserCloudStateParallel(userRef)
            val holdingsDocs = fetched.holdingsDocs
            val goldHoldingsDocs = fetched.goldDocs
            val watchlistDocs = fetched.watchlistDocs
            val psychProfileDoc = fetched.psychDoc
            val predictionsDocs = fetched.predictionDocs
            val backupDoc = fetched.backupDoc

            val approxBytes = 600L + (holdingsDocs.size * 380L) + (goldHoldingsDocs.size * 340L) + (watchlistDocs.size * 280L) + (predictionsDocs.size * 280L)
            AppTelemetryStore.recordCloudOrAiExchange(approxBytes = approxBytes.coerceAtLeast(600L))

            if (holdingsDocs.isEmpty() && goldHoldingsDocs.isEmpty() && watchlistDocs.isEmpty() && !psychProfileDoc.exists() && predictionsDocs.isEmpty() && !backupDoc.exists()) {
                CloudTrafficStatusBus.clearImmediately()
                return@withContext Result.failure(IllegalStateException("Belum ada cadangan Cloud ditemukan untuk akun ini."))
            }

            CloudTrafficStatusBus.emit(
                phase = CloudTrafficPhase.CLOUD_PROCESSING,
                progress = 0.68f,
                titleId = "Memulihkan Database Lokal",
                titleEn = "Restoring Local Database",
                detailId = "Memulihkan ${holdingsDocs.size} portofolio, ${goldHoldingsDocs.size} emas & ${watchlistDocs.size} watchlist...",
                detailEn = "Restoring ${holdingsDocs.size} holdings, ${goldHoldingsDocs.size} gold & ${watchlistDocs.size} watchlist...",
                cacheMb = 0.0,
                offloadedCount = holdingsDocs.size + goldHoldingsDocs.size + watchlistDocs.size
            )

            val now = System.currentTimeMillis()
            val restoredHoldings = parseHoldingsSnapshot(holdingsDocs, now)
            if (restoredHoldings.isNotEmpty() || backupDoc.exists()) {
                portfolioDao.replaceHoldingsForUser(LOCAL_USER_ID, restoredHoldings)
                val existingByExt = userHoldingDao.getAllHoldings().associateBy { it.externalId }
                userHoldingDao.replaceAllHoldings(
                    restoredHoldings.map { entity ->
                        val prev = existingByExt[entity.id]
                        UserHoldingEntity.fromPortfolioHolding(
                            holding = entity.toDomain(),
                            lastKnownPrice = prev?.lastKnownPrice ?: 0.0,
                            lastPriceUpdatedMillis = prev?.lastPriceUpdatedMillis ?: 0L
                        )
                    }
                )
            }

            val restoredGoldHoldings = parseGoldHoldingsSnapshot(goldHoldingsDocs, now)
            if (restoredGoldHoldings.isNotEmpty() || (backupDoc.exists() && backupDoc.contains("goldHoldingsCount"))) {
                goldHoldingDao.replaceAllGoldHoldings(restoredGoldHoldings)
            }

            val restoredWatchlist = parseWatchlistSnapshot(watchlistDocs, now)
            if (restoredWatchlist.isNotEmpty() || backupDoc.exists()) {
                portfolioDao.replaceWatchlist(restoredWatchlist)
            }

            val applied = if (backupDoc.exists()) {
                applyBackupDocState(
                    backupDoc = backupDoc,
                    holdingsCount = restoredHoldings.size,
                    watchlistCount = restoredWatchlist.size,
                    keepHigherLocalMlAndSynth = true,
                    now = now
                )
            } else {
                AppliedBackupOutcome(backupTs = now)
            }

            reconciledUids.add(uid)

            val featuresPrefs = appContext.getSharedPreferences(TradingFeaturesRepository.PREFS_NAME, Context.MODE_PRIVATE)
            if (psychProfileDoc.exists()) {
                val restoredPsych = TradingFeaturesRepository.parsePsychAnswersJson(psychProfileDoc.getString("answersJson"))
                featuresPrefs.edit().putString(
                    TradingFeaturesRepository.KEY_PSYCH_ANSWERS_JSON,
                    TradingFeaturesRepository.serializePsychAnswersJson(restoredPsych)
                ).apply()
            }
            if (predictionsDocs.isNotEmpty()) {
                val restoredPreds = parsePredictionsSnapshot(predictionsDocs)
                featuresPrefs.edit().putString(
                    TradingFeaturesRepository.KEY_PSYCH_PREDICTIONS_JSON,
                    TradingFeaturesRepository.serializePredictionsJson(restoredPreds)
                ).apply()
            }

            CloudTrafficStatusBus.emit(
                phase = CloudTrafficPhase.COMPLETED,
                progress = 1f,
                titleId = "Pemulihan Cloud Selesai",
                titleEn = "Cloud Restore Complete",
                detailId = "${restoredHoldings.size} portofolio, ${restoredGoldHoldings.size} emas, ${restoredWatchlist.size} watchlist dipulihkan.",
                detailEn = "${restoredHoldings.size} holdings, ${restoredGoldHoldings.size} gold, ${restoredWatchlist.size} watchlist restored.",
                cacheMb = 0.0,
                offloadedCount = restoredHoldings.size + restoredGoldHoldings.size + restoredWatchlist.size
            )
            CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
                CloudTrafficStatusBus.clearAfterDelay(1_800L)
            }

            Result.success(
                CloudRestoreResult(
                    holdingsRestored = restoredHoldings.size,
                    watchlistRestored = restoredWatchlist.size,
                    mlWeightsRestored = applied.mlRestored,
                    preferencesRestored = applied.prefsRestored,
                    backupTimestampMs = applied.backupTs.takeIf { it > 0L } ?: now,
                    synthAlgoRestored = applied.synthRestored,
                    synthGeneration = AutonomousAlgorithmSynthesizerEngine.activeAlgorithmFlow.value.generation,
                    goldRestored = restoredGoldHoldings.size
                )
            )
        } catch (e: CancellationException) {
            CloudTrafficStatusBus.clearImmediately()
            throw e
        } catch (e: Exception) {
            CloudTrafficStatusBus.clearImmediately()
            logStructuredFirestoreError(e, CloudOperationType.GET, basePath)
            Result.failure(Exception(friendlyError(e), e))
        }
    }

    private data class CloudBackupFetchBundle(
        val holdings: Map<String, DocumentSnapshot>,
        val watchlist: Map<String, DocumentSnapshot>,
        val gold: Map<String, DocumentSnapshot>,
        val psych: DocumentSnapshot,
        val predictions: Map<String, DocumentSnapshot>,
        val backup: DocumentSnapshot
    )

    private data class CloudUserStateBundle(
        val holdingsDocs: List<DocumentSnapshot>,
        val goldDocs: List<DocumentSnapshot>,
        val watchlistDocs: List<DocumentSnapshot>,
        val psychDoc: DocumentSnapshot,
        val predictionDocs: List<DocumentSnapshot>,
        val backupDoc: DocumentSnapshot
    )

    private suspend fun fetchUserCloudStateParallel(
        userRef: com.google.firebase.firestore.DocumentReference
    ): CloudUserStateBundle = coroutineScope {
        val holdingsDef = async {
            FirestoreBatchWriter.fetchCollectionPaginated(
                collection = userRef.collection("holdings"),
                pageSize = COLLECTION_PAGE_SIZE,
                maxTotalDocs = 500
            )
        }
        val goldDef = async {
            FirestoreBatchWriter.fetchCollectionPaginated(
                collection = userRef.collection("goldHoldings"),
                pageSize = COLLECTION_PAGE_SIZE,
                maxTotalDocs = 500
            )
        }
        val watchlistDef = async {
            FirestoreBatchWriter.fetchCollectionPaginated(
                collection = userRef.collection("watchlist"),
                pageSize = COLLECTION_PAGE_SIZE,
                maxTotalDocs = 500
            )
        }
        val psychDef = async {
            userRef.collection("psychologyProfiles")
                .document(TradingFeaturesRepository.DEFAULT_PSYCH_PROFILE_DOC_ID)
                .get()
                .await()
        }
        val predDef = async {
            userRef.collection("pricePredictions")
                .orderBy("createdAtMillis", Query.Direction.DESCENDING)
                .limit(PREDICTIONS_BACKUP_LIMIT)
                .get()
                .await()
                .documents
        }
        val backupDef = async {
            userRef.collection("backups").document(BACKUP_DOC_ID).get().await()
        }
        CloudUserStateBundle(
            holdingsDocs = holdingsDef.await(),
            goldDocs = goldDef.await(),
            watchlistDocs = watchlistDef.await(),
            psychDoc = psychDef.await(),
            predictionDocs = predDef.await(),
            backupDoc = backupDef.await()
        )
    }

    private data class AppliedBackupOutcome(
        val mlRestored: Boolean = false,
        val prefsRestored: Boolean = false,
        val synthRestored: Boolean = false,
        val backupTs: Long = 0L,
        val localHadNewerMl: Boolean = false
    )

    private fun parseHoldingsSnapshot(
        holdingDocs: List<DocumentSnapshot>,
        now: Long
    ): List<LocalPortfolioHoldingEntity> = holdingDocs.mapNotNull { doc ->
        val symbol = doc.getString("symbol")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val tvSymbol = doc.getString("tvSymbol")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val dataSymbol = doc.getString("dataSymbol")?.takeIf { it.isNotBlank() } ?: symbol
        val displayName = doc.getString("displayName")?.takeIf { it.isNotBlank() } ?: symbol
        val exchange = doc.getString("exchange")?.takeIf { it.isNotBlank() } ?: "GLOBAL"
        val category = normalizeValidCategory(doc.getString("category").orEmpty())
        val qty = (doc.get("quantity") as? Number)?.toDouble()?.takeIf { it.isFinite() && it > 0.0 } ?: return@mapNotNull null
        val avg = (doc.get("averagePrice") as? Number)?.toDouble()?.takeIf { it.isFinite() && it > 0.0 } ?: return@mapNotNull null
        val notes = doc.getString("notes")?.takeIf { it.isNotBlank() }
        val updatedAt = doc.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            ?.toDate()?.time ?: now

        LocalPortfolioHoldingEntity(
            id = doc.id,
            userId = LOCAL_USER_ID,
            symbol = symbol,
            tvSymbol = tvSymbol,
            dataSymbol = dataSymbol,
            displayName = displayName,
            exchange = exchange,
            category = category,
            quantity = qty,
            averagePrice = avg,
            notes = notes,
            updatedAtMillis = updatedAt
        )
    }

    private fun parseWatchlistSnapshot(
        watchlistDocs: List<DocumentSnapshot>,
        now: Long
    ): List<LocalWatchlistEntity> {
        val parsed = watchlistDocs.mapNotNull { doc ->
            val symbol = doc.getString("symbol")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val tvSymbol = doc.getString("tvSymbol")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val dataSymbol = doc.getString("dataSymbol")?.takeIf { it.isNotBlank() } ?: symbol
            val displayName = doc.getString("displayName")?.takeIf { it.isNotBlank() } ?: symbol
            val exchange = doc.getString("exchange")?.takeIf { it.isNotBlank() } ?: "GLOBAL"
            val category = normalizeValidCategory(doc.getString("category").orEmpty())
            val sortOrder = (doc.get("sortOrder") as? Number)?.toInt()?.takeIf { it in 0..10_000 }
            val updatedAt = doc.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?.toDate()?.time ?: now
            Triple(
                sortOrder,
                updatedAt,
                LocalWatchlistEntity(
                    tvSymbol = tvSymbol,
                    symbol = symbol,
                    dataSymbol = dataSymbol,
                    displayName = displayName,
                    exchange = exchange,
                    category = category,
                    updatedAtMillis = updatedAt
                )
            )
        }.sortedWith(
            compareBy<Triple<Int?, Long, LocalWatchlistEntity>> { it.first ?: Int.MAX_VALUE }
                .thenByDescending { it.second }
        )
        return parsed.mapIndexed { idx, (sortOrder, _, entity) ->
            if (sortOrder != null) entity.copy(updatedAtMillis = now - idx * 1_000L) else entity
        }
    }

    private fun parseGoldHoldingsSnapshot(
        goldDocs: List<DocumentSnapshot>,
        now: Long
    ): List<GoldHoldingEntity> = goldDocs.mapNotNull { doc ->
        val productType = normalizeGoldProductType(doc.getString("productType").orEmpty())
        val category = GoldProductCategory.fromStorageKey(productType)
        val rawProvider = doc.getString("providerId")?.trim().orEmpty().take(48)
        val resolvedProvider = GoldPlatformProvider.fromKey(rawProvider, category)
        val label = doc.getString("label")?.trim()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val grams = (doc.get("grams") as? Number)?.toDouble()?.takeIf { it.isFinite() && it > 0.0 } ?: return@mapNotNull null
        val avgBuy = (doc.get("avgBuyPricePerGramIdr") as? Number)?.toDouble()?.takeIf { it.isFinite() && it >= 10_000.0 }
            ?: return@mapNotNull null
        val externalId = doc.getString("externalId")?.takeIf { it.isNotBlank() } ?: doc.id
        val notes = doc.getString("notes")?.trim()?.takeIf { it.isNotBlank() }
        val updatedAt = doc.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            ?.toDate()?.time ?: now

        GoldHoldingEntity(
            id = 0L,
            externalId = sanitizeDocId(externalId),
            productType = productType,
            providerId = resolvedProvider.providerKey,
            label = label,
            grams = grams,
            avgBuyPricePerGramIdr = avgBuy,
            notes = notes,
            updatedAtMillis = updatedAt
        )
    }

    private fun parsePredictionsSnapshot(
        predictionDocs: List<DocumentSnapshot>
    ): List<PricePredictionRecord> = predictionDocs.mapNotNull { doc ->
        val startPrice = (doc.get("startPrice") as? Number)?.toDouble()?.takeIf { it.isFinite() && it > 0.0 }
            ?: return@mapNotNull null
        val symbol = doc.getString("symbol")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val tvSymbol = doc.getString("tvSymbol")?.takeIf { it.isNotBlank() } ?: symbol
        PricePredictionRecord(
            id = doc.id,
            symbol = symbol,
            tvSymbol = tvSymbol,
            startPrice = startPrice,
            predictedDirection = PredictionDirection.fromRaw(doc.getString("predictedDirection")),
            confidencePct = ((doc.get("confidencePct") as? Number)?.toInt() ?: 65).coerceIn(50, 95),
            rationale = doc.getString("rationale").orEmpty(),
            appSignalAtPrediction = TradingFeaturesRepository.normalizeSignal(doc.getString("appSignalAtPrediction")),
            createdAtMillis = (doc.get("createdAtMillis") as? Number)?.toLong() ?: System.currentTimeMillis(),
            evaluatedPrice = (doc.get("evaluatedPrice") as? Number)?.toDouble()?.takeIf { it.isFinite() && it > 0.0 },
            actualMovePct = (doc.get("actualMovePct") as? Number)?.toDouble()?.takeIf { it.isFinite() },
            wasAccurate = doc.getBoolean("wasAccurate")
        )
    }.sortedByDescending { it.createdAtMillis }

    private suspend fun applyBackupDocState(
        backupDoc: DocumentSnapshot,
        holdingsCount: Int,
        watchlistCount: Int,
        keepHigherLocalMlAndSynth: Boolean,
        now: Long
    ): AppliedBackupOutcome {
        val backupTs = backupDoc.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            ?.toDate()?.time ?: now

        val featureCsv = backupDoc.getString("featureWeightsCsv").orEmpty()
        val expertCsv = backupDoc.getString("expertWeightsCsv").orEmpty()
        val mlUpdates = (backupDoc.get("mlTotalUpdates") as? Number)?.toInt() ?: 0
        val mlEpisodes = (backupDoc.get("mlEvaluatedEpisodes") as? Number)?.toInt() ?: 0

        val existingLocal = mlDao.getWeights(MODEL_KEY)
        val currentLiveUpdates = AdaptiveMlLearningEngine.getCalibrationSnapshot().totalUpdates
        val localTotalUpdates = maxOf(existingLocal?.totalUpdates ?: 0, currentLiveUpdates)
        val localHadNewerMl = keepHigherLocalMlAndSynth && localTotalUpdates > mlUpdates && mlUpdates > 0

        var mlRestored = false
        if (featureCsv.isNotBlank() && expertCsv.isNotBlank() && (!keepHigherLocalMlAndSynth || mlUpdates >= localTotalUpdates)) {
            val existingBrier = existingLocal?.cumulativeBrierSum
                ?.takeIf { it.isFinite() && it >= 0.0 && existingLocal.evaluatedEpisodes == mlEpisodes }
                ?: (mlEpisodes * 0.19)
            AdaptiveMlLearningEngine.hydrateFromStorage(
                featureWeightsCsv = featureCsv,
                expertWeightsCsv = expertCsv,
                tokenWeightList = emptyList(),
                storedTotalUpdates = mlUpdates,
                storedBrierSum = existingBrier,
                storedEvaluatedEpisodes = mlEpisodes,
                storedPositiveCount = existingLocal?.positiveFeedbackCount ?: 0,
                storedNegativeCount = existingLocal?.negativeFeedbackCount ?: 0,
                storedSyncMs = backupTs,
                storedDailyMs = backupTs,
                storedSummary = existingLocal?.distilledKnowledgeSummary.orEmpty()
            )
            val mergedFeatureCsv = AdaptiveMlLearningEngine.exportFeatureWeightsCsv().take(1024)
            val mergedExpertCsv = trimSemicolonCsvToLimit(
                AdaptiveMlLearningEngine.exportPersistedExpertAndConfusionCsv(),
                1024
            )
            mlDao.upsertWeights(
                MlModelWeightsEntity(
                    modelKey = MODEL_KEY,
                    featureWeightsCsv = mergedFeatureCsv,
                    expertWeightsCsv = mergedExpertCsv,
                    totalUpdates = maxOf(mlUpdates, existingLocal?.totalUpdates ?: 0),
                    cumulativeBrierSum = maxOf(existingBrier, existingLocal?.cumulativeBrierSum ?: 0.0),
                    evaluatedEpisodes = maxOf(mlEpisodes, existingLocal?.evaluatedEpisodes ?: 0),
                    positiveFeedbackCount = existingLocal?.positiveFeedbackCount ?: 0,
                    negativeFeedbackCount = existingLocal?.negativeFeedbackCount ?: 0,
                    lastInternetSyncEpochMs = backupTs,
                    lastDailyLearnEpochMs = backupTs,
                    distilledKnowledgeSummary = existingLocal?.distilledKnowledgeSummary.orEmpty(),
                    updatedAtMillis = now
                )
            )
            mlRestored = true
        }

        val synthJson = backupDoc.getString("synthAlgoJson").orEmpty()
        val synthRestored = if (synthJson.isNotBlank()) {
            AutonomousAlgorithmSynthesizerEngine.importStateJson(
                json = synthJson,
                keepHigherLocalGen = keepHigherLocalMlAndSynth
            )
        } else false

        var prefsRestored = false
        backupDoc.getString("languageCode")?.let { code ->
            AppLanguage.entries.firstOrNull { it.name == code }?.let {
                preferencesStore.saveLanguage(it)
                prefsRestored = true
            }
        }
        backupDoc.getString("currencyCode")?.let { code ->
            DisplayCurrency.entries.firstOrNull { it.name == code }?.let {
                preferencesStore.saveCurrency(it)
                prefsRestored = true
            }
        }
        backupDoc.getString("strategyMode")?.let { code ->
            StrategyMode.entries.firstOrNull { it.name == code }?.let {
                preferencesStore.saveStrategyMode(it)
                prefsRestored = true
            }
        }
        backupDoc.getString("themeMode")?.let { code ->
            AppThemeMode.entries.firstOrNull { it.name == code }?.let {
                preferencesStore.saveThemeMode(it)
                prefsRestored = true
            }
        }
        backupDoc.getString("rebalanceTargetsJson")?.let { json ->
            val parsedTargets = parseRebalanceTargetsJson(json)
            if (parsedTargets.isNotEmpty()) {
                preferencesStore.saveRebalanceTargets(parsedTargets)
                prefsRestored = true
            }
            val gemmaJson = extractGemmaSnapshotFromRebalanceJson(json)
            if (!gemmaJson.isNullOrBlank()) {
                val restoredGemma = com.example.domain.GemmaBackgroundEngine.restorePersistedSnapshotJson(
                    rawJson = gemmaJson,
                    keepNewerLocal = keepHigherLocalMlAndSynth
                )
                if (restoredGemma) {
                    val curGemma = com.example.domain.GemmaBackgroundEngine.stateFlow.value
                    preferencesStore.saveGemmaBgEnabled(curGemma.enabled)
                    preferencesStore.saveGemmaBgRolesMask(
                        com.example.domain.GemmaBackgroundRole.encodeMask(curGemma.enabledRoles)
                    )
                    preferencesStore.saveGemmaBgSnapshotJson(
                        com.example.domain.GemmaBackgroundEngine.exportPersistedSnapshotJson()
                    )
                    prefsRestored = true
                }
            }
        }

        AppTelemetryStore.recordRealCloudBackupSuccess(
            context = appContext,
            holdingsCount = holdingsCount,
            watchlistCount = watchlistCount,
            timestampMs = backupTs
        )
        return AppliedBackupOutcome(
            mlRestored = mlRestored,
            prefsRestored = prefsRestored,
            synthRestored = synthRestored,
            backupTs = backupTs,
            localHadNewerMl = localHadNewerMl
        )
    }

    private fun serializeRebalanceTargetsJson(targets: Map<String, Double>): String {
        val obj = JSONObject()
        val gemmaRaw = com.example.domain.GemmaBackgroundEngine.exportPersistedSnapshotJson(maxChars = 1400)
        runCatching {
            val gemmaObj = JSONObject(gemmaRaw)
            obj.put(KEY_EMBEDDED_GEMMA_BG, gemmaObj)
        }
        targets.entries
            .sortedBy { it.key.uppercase(Locale.US) }
            .forEach { (sym, pct) ->
                if (sym.isNotBlank() && sym != KEY_EMBEDDED_GEMMA_BG && pct.isFinite() && pct >= 0.0 && obj.toString().length < MAX_REBALANCE_JSON_LEN - 64) {
                    obj.put(sym, pct)
                }
            }
        val full = obj.toString()
        if (full.length <= MAX_REBALANCE_JSON_LEN) return full
        // Fallback if very large rebalance map: keep targets + compact gemma config
        val compact = JSONObject()
        runCatching {
            val s = com.example.domain.GemmaBackgroundEngine.stateFlow.value
            compact.put(
                KEY_EMBEDDED_GEMMA_BG,
                JSONObject().apply {
                    put("v", 1)
                    put("enabled", s.enabled)
                    put("rolesMask", com.example.domain.GemmaBackgroundRole.encodeMask(s.enabledRoles))
                    put("cycles", s.cyclesCompleted)
                    put("riskPct", s.macroRiskScorePct)
                    put("updatedAt", s.lastUpdatedEpochMs)
                }
            )
        }
        targets.entries
            .sortedBy { it.key.uppercase(Locale.US) }
            .forEach { (sym, pct) ->
                if (sym.isNotBlank() && sym != KEY_EMBEDDED_GEMMA_BG && pct.isFinite() && pct >= 0.0 && compact.toString().length < MAX_REBALANCE_JSON_LEN - 64) {
                    compact.put(sym, pct)
                }
            }
        return compact.toString().take(MAX_REBALANCE_JSON_LEN)
    }

    private fun parseRebalanceTargetsJson(raw: String): Map<String, Double> {
        if (raw.isBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            buildMap {
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    if (k == KEY_EMBEDDED_GEMMA_BG) continue
                    val v = obj.optDouble(k, Double.NaN)
                    if (k.isNotBlank() && v.isFinite() && v >= 0.0) {
                        put(k, v)
                    }
                }
            }
        }.getOrDefault(emptyMap())
    }

    private fun extractGemmaSnapshotFromRebalanceJson(raw: String): String? {
        if (raw.isBlank()) return null
        return runCatching {
            val obj = JSONObject(raw)
            obj.optJSONObject(KEY_EMBEDDED_GEMMA_BG)?.toString()
        }.getOrNull()
    }

    suspend fun signOut() {
        val currentUid = auth?.currentUser?.uid
        withContext(NonCancellable + Dispatchers.IO) {
            if (currentUid != null) {
                reconciledUids.remove(currentUid)
            }
            runCatching {
                val cm = androidx.credentials.CredentialManager.create(appContext)
                cm.clearCredentialState(androidx.credentials.ClearCredentialStateRequest())
            }
            runCatching { auth?.signOut() }
        }
    }

    private fun sanitizeDocId(raw: String): String {
        val cleaned = raw.trim().replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
        return cleaned.take(128).ifBlank { "item_${System.currentTimeMillis()}" }
    }

    private fun normalizeValidCategory(raw: String): String {
        val valid = setOf("US_STOCK", "IDX_STOCK", "INDEX", "CRYPTO", "FUTURES", "FOREX")
        return if (raw in valid) raw else "US_STOCK"
    }

    private fun friendlyError(e: Exception): String {
        val fsEx = generateSequence<Throwable>(e) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        return when (fsEx?.code) {
            FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                "Izin akses Cloud ditolak. Pastikan akun Google sudah masuk."
            FirebaseFirestoreException.Code.UNAVAILABLE ->
                "Koneksi ke server Cloud sedang tidak tersedia. Coba lagi saat online."
            FirebaseFirestoreException.Code.DEADLINE_EXCEEDED ->
                "Waktu koneksi Cloud habis. Periksa jaringan internet Anda."
            else -> e.localizedMessage?.take(140) ?: "Gagal terhubung ke Cloud Backup."
        }
    }

    private fun trimSemicolonCsvToLimit(raw: String, maxLen: Int): String {
        if (raw.length <= maxLen) return raw
        val builder = StringBuilder()
        for (token in raw.split(";")) {
            if (token.isBlank()) continue
            val nextLen = if (builder.isEmpty()) token.length else builder.length + 1 + token.length
            if (nextLen > maxLen) break
            if (builder.isNotEmpty()) builder.append(';')
            builder.append(token)
        }
        return builder.toString()
    }

    private fun logStructuredFirestoreError(
        error: Exception,
        operationType: CloudOperationType,
        path: String
    ) {
        val user = auth?.currentUser
        val payload = JSONObject().apply {
            put("error", error.message ?: "Unknown Firestore error")
            put("operationType", operationType.name)
            put("path", path)
            put("uid", user?.uid ?: "unauthenticated")
            put("email", user?.email ?: "")
        }
        Log.e(TAG, "FirestoreError: $payload", error)
    }
}
