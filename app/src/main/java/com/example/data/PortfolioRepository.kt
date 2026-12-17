package com.example.data

import android.content.Context
import androidx.annotation.Keep
import com.example.R
import com.example.data.local.LocalPortfolioDao
import com.example.data.local.LocalPortfolioHoldingEntity
import com.example.data.local.LocalWatchlistEntity
import com.example.data.local.TradePulseDatabase
import com.example.data.local.UserHoldingDao
import com.example.data.local.UserHoldingEntity
import com.google.firebase.FirebaseApp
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.UUID

@Keep
@IgnoreExtraProperties
data class PortfolioHolding(
    @DocumentId val id: String = "",
    val userId: String = "local",
    val symbol: String = "",
    val tvSymbol: String = "",
    val dataSymbol: String = "",
    val displayName: String = "",
    val exchange: String = "",
    val category: String = AssetCategory.US_STOCK.name,
    val quantity: Double = 0.0,
    val averagePrice: Double = 0.0,
    val notes: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toResolvedAsset(): ResolvedAsset {
        val cat = AssetCategory.entries.firstOrNull { it.name == category } ?: AssetCategory.US_STOCK
        val existing = SymbolResolver.POPULAR_ASSETS_INDEX.find { it.tvSymbol == tvSymbol || it.symbol == symbol }
        if (existing != null) return existing
        val benchmark = when (cat) {
            AssetCategory.IDX_STOCK -> "IDX:COMPOSITE"
            AssetCategory.CRYPTO -> "BINANCE:BTCUSDT"
            else -> "FOREXCOM:SPX500"
        }
        return ResolvedAsset(
            symbol = symbol,
            tvSymbol = tvSymbol,
            dataSymbol = dataSymbol,
            binanceSymbol = if (cat == AssetCategory.CRYPTO) "${symbol}USDT" else null,
            displayName = displayName,
            exchange = exchange,
            category = cat,
            benchmarkSymbol = benchmark
        )
    }
}

@Keep
@IgnoreExtraProperties
data class WatchlistItem(
    @DocumentId val id: String = "",
    val userId: String = "local",
    val symbol: String = "",
    val tvSymbol: String = "",
    val dataSymbol: String = "",
    val displayName: String = "",
    val exchange: String = "",
    val category: String = AssetCategory.US_STOCK.name,
    val sortOrder: Int? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toResolvedAsset(): ResolvedAsset {
        val existing = SymbolResolver.POPULAR_ASSETS_INDEX.find { it.tvSymbol == tvSymbol || it.symbol == symbol }
        if (existing != null) return existing
        return SymbolResolver.resolveAssetSymbol(tvSymbol.ifBlank { symbol })
    }
}

/**
 * Cloud-synced Portfolio & Watchlist repository powered by Firebase Firestore when the user
 * is authenticated via Google Sign-In (`FirebaseAuth`), with automatic offline Room SQLite mirroring.
 *
 * Unauthenticated sessions strictly remain device-local on Room and never attach Firestore
 * snapshot listeners or make anonymous network calls.
 */
class PortfolioRepository private constructor(
    localPortfolioDaoInstance: LocalPortfolioDao?,
    private val appContext: Context?,
    firestoreInstance: FirebaseFirestore?,
    firebaseAuthInstance: FirebaseAuth?,
    private val useDefaultFirebaseProviders: Boolean,
    private val roomMirrorScope: CoroutineScope,
    userHoldingDaoInstance: UserHoldingDao?
) {
    constructor(
        localPortfolioDao: LocalPortfolioDao,
        firestore: FirebaseFirestore? = null,
        firebaseAuth: FirebaseAuth? = null,
        roomMirrorScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
        userHoldingDao: UserHoldingDao? = null
    ) : this(
        localPortfolioDaoInstance = localPortfolioDao,
        appContext = null,
        firestoreInstance = firestore,
        firebaseAuthInstance = firebaseAuth,
        useDefaultFirebaseProviders = false,
        roomMirrorScope = roomMirrorScope,
        userHoldingDaoInstance = userHoldingDao
    )

    private val localPortfolioDaoLazy: Lazy<LocalPortfolioDao> = lazy {
        localPortfolioDaoInstance
            ?: TradePulseDatabase.getInstance(requireNotNull(appContext)).localPortfolioDao()
    }
    private val userHoldingDaoLazy: Lazy<UserHoldingDao?> = lazy {
        userHoldingDaoInstance
            ?: appContext?.let { TradePulseDatabase.getInstance(it).userHoldingDao() }
    }
    private val firestoreLazy: Lazy<FirebaseFirestore?> = lazy {
        val ctx = appContext
        firestoreInstance ?: if (useDefaultFirebaseProviders && ctx != null) {
            runCatching {
                if (FirebaseApp.getApps(ctx).isEmpty()) {
                    FirebaseApp.initializeApp(ctx)
                }
                FirebaseFirestore.getInstance(ctx.getString(R.string.firestore_database_id))
            }.getOrNull()
        } else null
    }
    private val firebaseAuthLazy: Lazy<FirebaseAuth?> = lazy {
        val ctx = appContext
        firebaseAuthInstance ?: if (useDefaultFirebaseProviders && ctx != null) {
            runCatching {
                if (FirebaseApp.getApps(ctx).isEmpty()) {
                    FirebaseApp.initializeApp(ctx)
                }
                FirebaseAuth.getInstance()
            }.getOrNull()
        } else null
    }

    private val localPortfolioDao: LocalPortfolioDao get() = localPortfolioDaoLazy.value
    private val userHoldingDao: UserHoldingDao? get() = userHoldingDaoLazy.value
    private val firestore: FirebaseFirestore? get() = firestoreLazy.value
    private val firebaseAuth: FirebaseAuth? get() = firebaseAuthLazy.value
    private val _cloudSyncError = MutableStateFlow<String?>(null)
    val cloudSyncError: StateFlow<String?> = _cloudSyncError.asStateFlow()

    fun clearCloudSyncError() {
        _cloudSyncError.value = null
    }

    companion object {
        const val LOCAL_USER_ID = "local_device_user"
        const val HOLDINGS_QUERY_LIMIT = 200L
        const val WATCHLIST_QUERY_LIMIT = 200L
        private val VALID_RULE_CATEGORIES = setOf(
            "US_STOCK", "IDX_STOCK", "INDEX", "CRYPTO", "FUTURES", "FOREX"
        )
        private val DOC_ID_SANITIZER = Regex("[^a-zA-Z0-9_\\-]")

        fun sanitizeDocId(raw: String): String {
            return raw.trim()
                .replace(DOC_ID_SANITIZER, "_")
                .take(128)
        }

        fun normalizeValidCategory(raw: String): String {
            val upper = raw.trim().uppercase()
            return if (upper in VALID_RULE_CATEGORIES) upper else AssetCategory.US_STOCK.name
        }

        fun buildCreateHoldingPayload(
            uid: String,
            asset: ResolvedAsset,
            quantity: Double,
            averagePrice: Double,
            notes: String?
        ): Map<String, Any> {
            val cleanNotes = notes?.trim()?.take(200)?.takeIf { it.isNotEmpty() }
            return buildMap {
                put("userId", uid)
                put("symbol", asset.symbol.trim().take(20).ifBlank { "ASSET" })
                put("tvSymbol", asset.tvSymbol.trim().take(40).ifBlank { asset.symbol.take(40) })
                put("dataSymbol", asset.dataSymbol.trim().take(30).ifBlank { asset.symbol.take(30) })
                put("displayName", asset.displayName.trim().take(100).ifBlank { asset.symbol.take(100) })
                put("exchange", asset.exchange.trim().take(24).ifBlank { "GLOBAL" })
                put("category", normalizeValidCategory(asset.category.name))
                put("quantity", quantity)
                put("averagePrice", averagePrice)
                if (cleanNotes != null) {
                    put("notes", cleanNotes)
                }
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
        }

        fun buildUpdateHoldingPayload(
            quantity: Double,
            averagePrice: Double,
            notes: String?,
            includeDeleteNotesIfBlank: Boolean = true
        ): Map<String, Any> {
            val cleanNotes = notes?.trim()?.take(200)?.takeIf { it.isNotEmpty() }
            return buildMap {
                put("quantity", quantity)
                put("averagePrice", averagePrice)
                if (cleanNotes != null) {
                    put("notes", cleanNotes)
                } else if (includeDeleteNotesIfBlank) {
                    put("notes", FieldValue.delete())
                }
                put("updatedAt", FieldValue.serverTimestamp())
            }
        }

        fun buildCreateWatchlistPayload(
            uid: String,
            asset: ResolvedAsset,
            sortOrder: Int? = null
        ): Map<String, Any> = buildMap {
            put("userId", uid)
            put("symbol", asset.symbol.trim().take(20).ifBlank { "ASSET" })
            put("tvSymbol", asset.tvSymbol.trim().take(40).ifBlank { asset.symbol.take(40) })
            put("dataSymbol", asset.dataSymbol.trim().take(30).ifBlank { asset.symbol.take(30) })
            put("displayName", asset.displayName.trim().take(100).ifBlank { asset.symbol.take(100) })
            put("exchange", asset.exchange.trim().take(24).ifBlank { "GLOBAL" })
            put("category", normalizeValidCategory(asset.category.name))
            if (sortOrder != null) {
                put("sortOrder", sortOrder.coerceIn(0, 10_000))
            }
            put("createdAt", FieldValue.serverTimestamp())
            put("updatedAt", FieldValue.serverTimestamp())
        }

        fun documentToHolding(doc: DocumentSnapshot, fallbackUid: String): PortfolioHolding? {
            if (!doc.exists()) return null
            val symbol = doc.getString("symbol").orEmpty().trim()
            val tvSymbol = doc.getString("tvSymbol").orEmpty().trim().ifBlank { symbol }
            if (symbol.isBlank() && tvSymbol.isBlank()) return null
            val qty = (doc.get("quantity") as? Number)?.toDouble()?.takeIf { it.isFinite() && it > 0.0 } ?: return null
            val avg = (doc.get("averagePrice") as? Number)?.toDouble()?.takeIf { it.isFinite() && it > 0.0 } ?: return null
            return PortfolioHolding(
                id = doc.id,
                userId = doc.getString("userId")?.takeIf { it.isNotBlank() } ?: fallbackUid,
                symbol = symbol.ifBlank { tvSymbol },
                tvSymbol = tvSymbol,
                dataSymbol = doc.getString("dataSymbol")?.takeIf { it.isNotBlank() } ?: symbol,
                displayName = doc.getString("displayName")?.takeIf { it.isNotBlank() } ?: symbol,
                exchange = doc.getString("exchange")?.takeIf { it.isNotBlank() } ?: "GLOBAL",
                category = normalizeValidCategory(doc.getString("category").orEmpty()),
                quantity = qty,
                averagePrice = avg,
                notes = doc.getString("notes")?.trim()?.takeIf { it.isNotEmpty() },
                createdAt = doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
                updatedAt = doc.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            )
        }

        fun documentToWatchlistItem(doc: DocumentSnapshot, fallbackUid: String): WatchlistItem? {
            if (!doc.exists()) return null
            val symbol = doc.getString("symbol").orEmpty().trim()
            val tvSymbol = doc.getString("tvSymbol").orEmpty().trim().ifBlank { symbol }
            if (symbol.isBlank() && tvSymbol.isBlank()) return null
            return WatchlistItem(
                id = doc.id,
                userId = doc.getString("userId")?.takeIf { it.isNotBlank() } ?: fallbackUid,
                symbol = symbol.ifBlank { tvSymbol },
                tvSymbol = tvSymbol,
                dataSymbol = doc.getString("dataSymbol")?.takeIf { it.isNotBlank() } ?: symbol,
                displayName = doc.getString("displayName")?.takeIf { it.isNotBlank() } ?: symbol,
                exchange = doc.getString("exchange")?.takeIf { it.isNotBlank() } ?: "GLOBAL",
                category = normalizeValidCategory(doc.getString("category").orEmpty()),
                sortOrder = (doc.get("sortOrder") as? Number)?.toInt()?.takeIf { it in 0..10_000 },
                createdAt = doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
                updatedAt = doc.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            )
        }
    }

    constructor(context: Context) : this(
        localPortfolioDaoInstance = null,
        appContext = context.applicationContext,
        firestoreInstance = null,
        firebaseAuthInstance = null,
        useDefaultFirebaseProviders = true,
        roomMirrorScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
        userHoldingDaoInstance = null
    )

    fun observeAuthUserId(): Flow<String?> = flow {
        val auth = withContext(Dispatchers.IO) { firebaseAuth }
        if (auth == null) {
            emit(null)
            return@flow
        }
        emitAll(
            callbackFlow {
                val listener = FirebaseAuth.AuthStateListener { instance ->
                    trySend(instance.currentUser?.uid)
                }
                auth.addAuthStateListener(listener)
                trySend(auth.currentUser?.uid)
                awaitClose {
                    auth.removeAuthStateListener(listener)
                }
            }
        )
    }

    fun getCurrentAccountInfo(): CloudAccountInfo? {
        val user = firebaseAuth?.currentUser ?: return null
        return CloudAccountInfo(
            uid = user.uid,
            email = user.email.orEmpty(),
            displayName = user.displayName?.takeIf { it.isNotBlank() }
                ?: user.email?.substringBefore("@")
                ?: "Google User"
        )
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeHoldings(): Flow<List<PortfolioHolding>> = flow {
        val (dao, db, auth) = withContext(Dispatchers.IO) {
            Triple(localPortfolioDao, firestore, firebaseAuth)
        }
        if (db == null || auth == null) {
            emitAll(
                dao.observeHoldingsForUser(LOCAL_USER_ID).map { list ->
                    list.map { it.toDomain() }
                }
            )
            return@flow
        }
        emitAll(
            observeAuthUserId().flatMapLatest { uid ->
                if (uid.isNullOrBlank()) {
                    dao.observeHoldingsForUser(LOCAL_USER_ID).map { list ->
                        list.map { it.toDomain() }
                    }
                } else {
                    observeCloudHoldings(db, uid)
                }
            }
        )
    }

    private fun observeCloudHoldings(db: FirebaseFirestore, uid: String): Flow<List<PortfolioHolding>> = callbackFlow {
        val path = "users/$uid/holdings"
        var fallbackJob: Job? = null
        val registration = db.collection("users").document(uid).collection("holdings")
            .orderBy("updatedAt", Query.Direction.DESCENDING)
            .limit(HOLDINGS_QUERY_LIMIT)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.LIST, path)
                    _cloudSyncError.value = error.localizedMessage
                        ?: "Sinkronisasi Cloud tertunda — menampilkan data lokal Room SQLite."
                    if (fallbackJob == null) {
                        fallbackJob = launch(Dispatchers.IO) {
                            localPortfolioDao.observeHoldingsForUser(LOCAL_USER_ID).collect { localList ->
                                trySend(localList.map { it.toDomain() })
                            }
                        }
                    }
                    return@addSnapshotListener
                }
                fallbackJob?.cancel()
                fallbackJob = null
                _cloudSyncError.value = null

                val parsed = snapshot?.documents?.mapNotNull { doc ->
                    documentToHolding(doc, uid)
                }.orEmpty()

                if (snapshot != null && !(snapshot.metadata.isFromCache && parsed.isEmpty())) {
                    roomMirrorScope.launch {
                        runCatching {
                            val mirrored = parsed.map { holding ->
                                LocalPortfolioHoldingEntity.fromDomain(
                                    holding.copy(userId = LOCAL_USER_ID)
                                )
                            }
                            localPortfolioDao.replaceHoldingsForUser(LOCAL_USER_ID, mirrored)
                            userHoldingDao?.let { dao ->
                                val existingByExt = dao.getAllHoldings().associateBy { it.externalId }
                                val userEntities = parsed.map { holding ->
                                    val prev = existingByExt[holding.id]
                                    UserHoldingEntity.fromPortfolioHolding(
                                        holding = holding,
                                        lastKnownPrice = prev?.lastKnownPrice ?: 0.0,
                                        lastPriceUpdatedMillis = prev?.lastPriceUpdatedMillis ?: 0L
                                    )
                                }
                                dao.replaceAllHoldings(userEntities)
                            }
                        }
                    }
                }
                trySend(parsed)
            }
        awaitClose {
            fallbackJob?.cancel()
            registration.remove()
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeWatchlist(): Flow<List<WatchlistItem>> = flow {
        val (dao, db, auth) = withContext(Dispatchers.IO) {
            Triple(localPortfolioDao, firestore, firebaseAuth)
        }
        if (db == null || auth == null) {
            emitAll(
                dao.observeWatchlist().map { list ->
                    list.map { it.toDomain() }
                }
            )
            return@flow
        }
        emitAll(
            observeAuthUserId().flatMapLatest { uid ->
                if (uid.isNullOrBlank()) {
                    dao.observeWatchlist().map { list ->
                        list.map { it.toDomain() }
                    }
                } else {
                    observeCloudWatchlist(db, uid)
                }
            }
        )
    }

    private fun observeCloudWatchlist(db: FirebaseFirestore, uid: String): Flow<List<WatchlistItem>> = callbackFlow {
        val path = "users/$uid/watchlist"
        var fallbackJob: Job? = null
        val registration = db.collection("users").document(uid).collection("watchlist")
            .orderBy("updatedAt", Query.Direction.DESCENDING)
            .limit(WATCHLIST_QUERY_LIMIT)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.LIST, path)
                    _cloudSyncError.value = error.localizedMessage
                        ?: "Sinkronisasi Watchlist Cloud tertunda — menampilkan data lokal Room SQLite."
                    if (fallbackJob == null) {
                        fallbackJob = launch(Dispatchers.IO) {
                            localPortfolioDao.observeWatchlist().collect { localList ->
                                trySend(localList.map { it.toDomain() })
                            }
                        }
                    }
                    return@addSnapshotListener
                }
                fallbackJob?.cancel()
                fallbackJob = null
                _cloudSyncError.value = null

                val parsed = snapshot?.documents?.mapNotNull { doc ->
                    documentToWatchlistItem(doc, uid)
                }?.sortedWith(
                    compareBy<WatchlistItem> { it.sortOrder ?: Int.MAX_VALUE }
                        .thenByDescending { it.updatedAt?.seconds ?: 0L }
                        .thenByDescending { it.updatedAt?.nanoseconds ?: 0 }
                ).orEmpty()

                if (snapshot != null && !(snapshot.metadata.isFromCache && parsed.isEmpty())) {
                    roomMirrorScope.launch {
                        runCatching {
                            val baseNow = System.currentTimeMillis()
                            val mirrored = parsed.mapIndexed { idx, item ->
                                val ts = if (item.sortOrder != null) {
                                    baseNow - idx * 1_000L
                                } else {
                                    item.updatedAt?.toDate()?.time ?: (baseNow - idx * 1_000L)
                                }
                                LocalWatchlistEntity(
                                    tvSymbol = item.tvSymbol.take(40),
                                    symbol = item.symbol.take(20),
                                    dataSymbol = item.dataSymbol.take(30),
                                    displayName = item.displayName.take(100),
                                    exchange = item.exchange.take(24),
                                    category = item.category,
                                    updatedAtMillis = ts
                                )
                            }
                            localPortfolioDao.replaceWatchlist(mirrored)
                        }
                    }
                }
                trySend(parsed)
            }
        awaitClose {
            fallbackJob?.cancel()
            registration.remove()
        }
    }

    suspend fun addHolding(
        asset: ResolvedAsset,
        quantity: Double,
        averagePrice: Double,
        notes: String?
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val docId = sanitizeDocId(UUID.randomUUID().toString())
        var path = "local/holdings/$docId"
        try {
            require(quantity.isFinite() && quantity > 0.0 && quantity <= 1_000_000_000.0) {
                "Jumlah unit harus lebih besar dari 0."
            }
            require(averagePrice.isFinite() && averagePrice > 0.0 && averagePrice <= 100_000_000_000.0) {
                "Harga beli harus lebih besar dari 0."
            }

            val cleanNotes = notes?.trim()?.take(200)?.takeIf { it.isNotEmpty() }
            val nowMs = System.currentTimeMillis()
            localPortfolioDao.upsertHolding(
                LocalPortfolioHoldingEntity(
                    id = docId,
                    userId = LOCAL_USER_ID,
                    symbol = asset.symbol.take(20),
                    tvSymbol = asset.tvSymbol.take(40),
                    dataSymbol = asset.dataSymbol.take(30),
                    displayName = asset.displayName.take(100),
                    exchange = asset.exchange.take(24),
                    category = normalizeValidCategory(asset.category.name),
                    quantity = quantity,
                    averagePrice = averagePrice,
                    notes = cleanNotes,
                    updatedAtMillis = nowMs
                )
            )
            userHoldingDao?.upsertHolding(
                UserHoldingEntity(
                    externalId = docId,
                    symbol = asset.symbol.take(20),
                    tvSymbol = asset.tvSymbol.take(40),
                    dataSymbol = asset.dataSymbol.take(30),
                    displayName = asset.displayName.take(100),
                    exchange = asset.exchange.take(24),
                    category = normalizeValidCategory(asset.category.name),
                    quantity = quantity,
                    averageCostPrice = averagePrice,
                    notes = cleanNotes,
                    updatedAtMillis = nowMs
                )
            )

            val uid = firebaseAuth?.currentUser?.uid
            val db = firestore
            if (!uid.isNullOrBlank() && db != null) {
                path = "users/$uid/holdings/$docId"
                val payload = buildCreateHoldingPayload(
                    uid = uid,
                    asset = asset,
                    quantity = quantity,
                    averagePrice = averagePrice,
                    notes = cleanNotes
                )
                db.collection("users").document(uid)
                    .collection("holdings").document(docId)
                    .set(payload)
                    .await()
            }
            Result.success(Unit)
        } catch (e: Exception) {
            val fsEx = unwrapFirestoreException(e)
            if (e is CancellationException && fsEx == null) throw e
            if (fsEx != null) {
                handleFirestoreError(fsEx, OperationType.CREATE, path)
            }
            Result.failure(fsEx ?: e)
        }
    }

    suspend fun updateHolding(
        holdingId: String,
        quantity: Double,
        averagePrice: Double,
        notes: String?
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val docId = sanitizeDocId(holdingId)
        var path = "local/holdings/$docId"
        try {
            require(docId.isNotBlank()) { "ID posisi tidak valid." }
            require(quantity.isFinite() && quantity > 0.0 && quantity <= 1_000_000_000.0) {
                "Jumlah unit harus lebih besar dari 0."
            }
            require(averagePrice.isFinite() && averagePrice > 0.0 && averagePrice <= 100_000_000_000.0) {
                "Harga beli harus lebih besar dari 0."
            }

            val cleanNotes = notes?.trim()?.take(200)?.takeIf { it.isNotEmpty() }
            val nowMs = System.currentTimeMillis()
            localPortfolioDao.updateHoldingFields(
                holdingId = holdingId,
                quantity = quantity,
                averagePrice = averagePrice,
                notes = cleanNotes,
                updatedAtMillis = nowMs
            )
            userHoldingDao?.let { dao ->
                val existingUserRow = dao.getByExternalId(holdingId) ?: dao.getByExternalId(docId)
                if (existingUserRow != null) {
                    dao.updateByExternalId(
                        externalId = existingUserRow.externalId,
                        quantity = quantity,
                        averageCostPrice = averagePrice,
                        notes = cleanNotes,
                        updatedAtMillis = nowMs
                    )
                } else {
                    localPortfolioDao.getHoldingById(holdingId)?.let { localEntity ->
                        dao.upsertHolding(
                            UserHoldingEntity.fromPortfolioHolding(
                                localEntity.toDomain().copy(
                                    quantity = quantity,
                                    averagePrice = averagePrice,
                                    notes = cleanNotes
                                )
                            )
                        )
                    }
                }
            }

            val uid = firebaseAuth?.currentUser?.uid
            val db = firestore
            if (!uid.isNullOrBlank() && db != null) {
                path = "users/$uid/holdings/$docId"
                val ref = db.collection("users").document(uid)
                    .collection("holdings").document(docId)
                val payload = buildUpdateHoldingPayload(
                    quantity = quantity,
                    averagePrice = averagePrice,
                    notes = cleanNotes,
                    includeDeleteNotesIfBlank = true
                )
                try {
                    ref.update(payload).await()
                } catch (updateErr: Exception) {
                    val fsErr = unwrapFirestoreException(updateErr)
                    if (fsErr?.code == FirebaseFirestoreException.Code.NOT_FOUND) {
                        val localEntity = localPortfolioDao.getHoldingById(holdingId)
                            ?: localPortfolioDao.getHoldingById(docId)
                        if (localEntity != null) {
                            val asset = localEntity.toDomain().toResolvedAsset()
                            ref.set(
                                buildCreateHoldingPayload(
                                    uid = uid,
                                    asset = asset,
                                    quantity = quantity,
                                    averagePrice = averagePrice,
                                    notes = cleanNotes
                                )
                            ).await()
                        } else {
                            throw updateErr
                        }
                    } else {
                        throw updateErr
                    }
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            val fsEx = unwrapFirestoreException(e)
            if (e is CancellationException && fsEx == null) throw e
            if (fsEx != null) {
                handleFirestoreError(fsEx, OperationType.UPDATE, path)
            }
            Result.failure(fsEx ?: e)
        }
    }

    suspend fun deleteHolding(holdingId: String): Result<Unit> = withContext(Dispatchers.IO) {
        val docId = sanitizeDocId(holdingId)
        var path = "local/holdings/$docId"
        try {
            require(docId.isNotBlank()) { "ID posisi tidak valid." }
            localPortfolioDao.deleteHoldingById(holdingId)
            userHoldingDao?.deleteByExternalId(holdingId)
            if (docId != holdingId) {
                localPortfolioDao.deleteHoldingById(docId)
                userHoldingDao?.deleteByExternalId(docId)
            }

            val uid = firebaseAuth?.currentUser?.uid
            val db = firestore
            if (!uid.isNullOrBlank() && db != null) {
                path = "users/$uid/holdings/$docId"
                db.collection("users").document(uid)
                    .collection("holdings").document(docId)
                    .delete()
                    .await()
            }
            Result.success(Unit)
        } catch (e: Exception) {
            val fsEx = unwrapFirestoreException(e)
            if (e is CancellationException && fsEx == null) throw e
            if (fsEx != null) {
                handleFirestoreError(fsEx, OperationType.DELETE, path)
            }
            Result.failure(fsEx ?: e)
        }
    }

    suspend fun toggleWatchlist(asset: ResolvedAsset, currentlySaved: Boolean): Result<Unit> =
        withContext(Dispatchers.IO) {
            val docId = sanitizeDocId(asset.tvSymbol.ifBlank { asset.symbol })
            var path = "local/watchlist/$docId"
            try {
                require(docId.isNotBlank()) { "Simbol watchlist tidak valid." }
                if (currentlySaved) {
                    localPortfolioDao.deleteWatchlistByTvSymbol(asset.tvSymbol)
                } else {
                    localPortfolioDao.upsertWatchlistItem(
                        LocalWatchlistEntity(
                            tvSymbol = asset.tvSymbol.take(40),
                            symbol = asset.symbol.take(20),
                            dataSymbol = asset.dataSymbol.take(30),
                            displayName = asset.displayName.take(100),
                            exchange = asset.exchange.take(24),
                            category = normalizeValidCategory(asset.category.name),
                            updatedAtMillis = System.currentTimeMillis()
                        )
                    )
                }

                val uid = firebaseAuth?.currentUser?.uid
                val db = firestore
                if (!uid.isNullOrBlank() && db != null) {
                    path = "users/$uid/watchlist/$docId"
                    val ref = db.collection("users").document(uid)
                        .collection("watchlist").document(docId)
                    if (currentlySaved) {
                        ref.delete().await()
                    } else {
                        ref.set(buildCreateWatchlistPayload(uid, asset)).await()
                    }
                }
                Result.success(Unit)
            } catch (e: Exception) {
                val fsEx = unwrapFirestoreException(e)
                if (e is CancellationException && fsEx == null) throw e
                if (fsEx != null) {
                    handleFirestoreError(
                        fsEx,
                        if (currentlySaved) OperationType.DELETE else OperationType.CREATE,
                        path
                    )
                }
                Result.failure(fsEx ?: e)
            }
        }

    suspend fun replaceHoldingAsset(
        oldHoldingId: String,
        newAsset: ResolvedAsset,
        quantity: Double,
        averagePrice: Double,
        notes: String?
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val newDocId = sanitizeDocId(UUID.randomUUID().toString())
        val safeOldId = sanitizeDocId(oldHoldingId)
        var path = "local/holdings/$newDocId"
        try {
            require(quantity.isFinite() && quantity > 0.0 && quantity <= 1_000_000_000.0) {
                "Jumlah unit harus lebih besar dari 0."
            }
            require(averagePrice.isFinite() && averagePrice > 0.0 && averagePrice <= 100_000_000_000.0) {
                "Harga beli harus lebih besar dari 0."
            }
            val cleanNotes = notes?.trim()?.take(200)?.takeIf { it.isNotEmpty() }
            val nowMs = System.currentTimeMillis()
            val newEntity = LocalPortfolioHoldingEntity(
                id = newDocId,
                userId = LOCAL_USER_ID,
                symbol = newAsset.symbol.take(20),
                tvSymbol = newAsset.tvSymbol.take(40),
                dataSymbol = newAsset.dataSymbol.take(30),
                displayName = newAsset.displayName.take(100),
                exchange = newAsset.exchange.take(24),
                category = normalizeValidCategory(newAsset.category.name),
                quantity = quantity,
                averagePrice = averagePrice,
                notes = cleanNotes,
                updatedAtMillis = nowMs
            )
            localPortfolioDao.upsertHolding(newEntity)
            if (safeOldId.isNotBlank()) {
                localPortfolioDao.deleteHoldingById(safeOldId)
            }
            userHoldingDao?.let { dao ->
                runCatching {
                    dao.upsertHolding(
                        UserHoldingEntity.fromPortfolioHolding(newEntity.toDomain())
                    )
                    if (safeOldId.isNotBlank()) {
                        dao.deleteByExternalId(safeOldId)
                    }
                }
            }

            val uid = firebaseAuth?.currentUser?.uid
            val db = firestore
            if (!uid.isNullOrBlank() && db != null) {
                path = "users/$uid/holdings"
                val col = db.collection("users").document(uid).collection("holdings")
                val writer = FirestoreBatchWriter(db)
                writer.set(
                    col.document(newDocId),
                    buildCreateHoldingPayload(uid, newAsset, quantity, averagePrice, notes)
                )
                if (safeOldId.isNotBlank()) {
                    writer.delete(col.document(safeOldId))
                }
                writer.commitAll()
            }
            Result.success(Unit)
        } catch (e: Exception) {
            val fsEx = unwrapFirestoreException(e)
            if (e is CancellationException && fsEx == null) throw e
            if (fsEx != null) {
                handleFirestoreError(fsEx, OperationType.WRITE, path)
            }
            Result.failure(fsEx ?: e)
        }
    }

    suspend fun reorderWatchlist(orderedItems: List<WatchlistItem>): Result<Unit> =
        withContext(Dispatchers.IO) {
            var path = "local/watchlist"
            try {
                if (orderedItems.isEmpty()) return@withContext Result.success(Unit)
                val baseMillis = System.currentTimeMillis()
                val entities = orderedItems.mapIndexed { index, item ->
                    val resolved = item.toResolvedAsset()
                    LocalWatchlistEntity(
                        tvSymbol = (item.tvSymbol.ifBlank { resolved.tvSymbol }).take(40),
                        symbol = (item.symbol.ifBlank { resolved.symbol }).take(20),
                        dataSymbol = (item.dataSymbol.ifBlank { resolved.dataSymbol }).take(30),
                        displayName = (item.displayName.ifBlank { resolved.displayName }).take(100),
                        exchange = (item.exchange.ifBlank { resolved.exchange }).take(24),
                        category = normalizeValidCategory(item.category.ifBlank { resolved.category.name }),
                        updatedAtMillis = baseMillis - index * 1_000L
                    )
                }
                localPortfolioDao.updateWatchlistOrder(entities)

                val uid = firebaseAuth?.currentUser?.uid
                val db = firestore
                if (!uid.isNullOrBlank() && db != null) {
                    path = "users/$uid/watchlist"
                    val col = db.collection("users").document(uid).collection("watchlist")
                    val existingDocs = FirestoreBatchWriter.fetchCollectionPaginated(
                        collection = col,
                        pageSize = WATCHLIST_QUERY_LIMIT,
                        maxTotalDocs = 500
                    ).associateBy { it.id }

                    val writer = FirestoreBatchWriter(db)
                    orderedItems.forEachIndexed { index, item ->
                        val docId = sanitizeDocId(item.tvSymbol.ifBlank { item.symbol })
                        if (docId.isBlank()) return@forEachIndexed
                        val displayName = item.displayName.trim().take(100).ifBlank { item.symbol.take(100) }
                        val safeOrder = index.coerceIn(0, 10_000)
                        val existingDoc = existingDocs[docId]
                        if (existingDoc != null && existingDoc.exists()) {
                            val remoteOrder = (existingDoc.get("sortOrder") as? Number)?.toInt()
                            val remoteName = existingDoc.getString("displayName")
                            if (remoteOrder != safeOrder || remoteName != displayName) {
                                writer.update(
                                    col.document(docId),
                                    mapOf(
                                        "displayName" to displayName,
                                        "sortOrder" to safeOrder,
                                        "updatedAt" to FieldValue.serverTimestamp()
                                    )
                                )
                            }
                        } else {
                            writer.set(
                                col.document(docId),
                                buildCreateWatchlistPayload(
                                    uid = uid,
                                    asset = item.toResolvedAsset(),
                                    sortOrder = safeOrder
                                )
                            )
                        }
                    }
                    writer.commitAll()
                }
                Result.success(Unit)
            } catch (e: Exception) {
                val fsEx = unwrapFirestoreException(e)
                if (e is CancellationException && fsEx == null) throw e
                if (fsEx != null) {
                    handleFirestoreError(fsEx, OperationType.UPDATE, path)
                }
                Result.failure(fsEx ?: e)
            }
        }

    private fun unwrapFirestoreException(throwable: Throwable): FirebaseFirestoreException? {
        return generateSequence(throwable) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
    }
}
