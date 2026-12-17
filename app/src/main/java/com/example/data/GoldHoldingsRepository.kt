package com.example.data

import android.content.Context
import com.example.data.local.GoldHoldingDao
import com.example.data.local.GoldHoldingEntity
import com.example.data.local.TradePulseDatabase
import com.example.domain.AntamGoldPriceQuote
import com.example.domain.GoldPlatformProvider
import com.example.domain.GoldPortfolioEngine
import com.example.domain.GoldPortfolioSummary
import com.example.domain.GoldProductCategory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Offline-first Room + SharedPreferences repository for Multi-Platform Digital Gold
 * (Pegadaian Digital, Lakuemas, IndoGold, Pluang, Treasury, Spot XAU/IDR) &
 * Physical Gold (Antam Logam Mulia, Galeri 24, UBS).
 */
class GoldHoldingsRepository(
    context: Context,
    goldDaoParam: GoldHoldingDao? = null
) {
    private val appContext = context.applicationContext
    private val goldDaoLazy: Lazy<GoldHoldingDao> = lazy {
        goldDaoParam ?: TradePulseDatabase.getInstance(appContext).goldHoldingDao()
    }
    private val goldDao: GoldHoldingDao get() = goldDaoLazy.value

    private val prefs by lazy {
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private val _antamQuoteFlow = MutableStateFlow<AntamGoldPriceQuote?>(null)
    val antamQuoteFlow: StateFlow<AntamGoldPriceQuote?> = _antamQuoteFlow.asStateFlow()

    init {
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            val loaded = loadPersistedAntamQuote()
            if (loaded != null && _antamQuoteFlow.value == null) {
                _antamQuoteFlow.value = loaded
            }
        }
    }

    val allGoldHoldings: Flow<List<GoldHoldingEntity>> = flow {
        val dao = withContext(Dispatchers.IO) { goldDao }
        emitAll(dao.observeAllGoldHoldings())
    }.distinctUntilChanged()

    /**
     * Reactive stream computing the full [GoldPortfolioSummary] whenever user Gold holdings,
     * live XAU/USD & USD/IDR snapshots, or Logam Mulia Antam retail/buyback quotes change.
     */
    fun observeGoldPortfolioSummary(
        liveSnapshotsFlow: Flow<Map<String, MarketAssetSnapshot>>,
        usdToIdrRateFlow: Flow<Double>
    ): Flow<GoldPortfolioSummary> {
        return combine(
            allGoldHoldings,
            liveSnapshotsFlow,
            usdToIdrRateFlow,
            _antamQuoteFlow
        ) { holdings, snapshots, usdIdr, antamQuote ->
            GoldPortfolioEngine.evaluatePortfolio(
                holdings = holdings,
                snapshots = snapshots,
                usdToIdrRate = usdIdr,
                antamQuote = antamQuote
            )
        }.flowOn(Dispatchers.Default)
    }

    suspend fun upsertGoldHolding(
        id: Long = 0L,
        category: GoldProductCategory,
        label: String,
        grams: Double,
        avgBuyPricePerGramIdr: Double,
        notes: String? = null,
        providerId: String = ""
    ): Long = withContext(Dispatchers.IO) {
        val safeGrams = grams.coerceAtLeast(0.0001)
        val safeAvg = avgBuyPricePerGramIdr.coerceAtLeast(1.0)
        val resolvedProvider = GoldPlatformProvider.fromKey(providerId, category)
        val cleanLabel = label.trim().ifBlank { resolvedProvider.displayNameId }
        val safeId = id.coerceAtLeast(0L)
        val existing = if (safeId > 0L) goldDao.getGoldHoldingById(safeId) else null
        val externalId = existing?.externalId?.takeIf { it.isNotBlank() }
            ?: "gold_${category.storageKey}_${java.util.UUID.randomUUID().toString().replace("-", "").take(12)}"
        val entity = GoldHoldingEntity(
            id = safeId,
            externalId = externalId,
            productType = category.storageKey,
            providerId = resolvedProvider.providerKey,
            label = cleanLabel,
            grams = safeGrams,
            avgBuyPricePerGramIdr = safeAvg,
            notes = notes?.trim()?.takeIf { it.isNotEmpty() },
            updatedAtMillis = System.currentTimeMillis()
        )
        goldDao.upsertGoldHolding(entity)
    }

    suspend fun deleteGoldHolding(id: Long) = withContext(Dispatchers.IO) {
        goldDao.deleteGoldHoldingById(id)
    }

    suspend fun getAllGoldHoldings(): List<GoldHoldingEntity> = withContext(Dispatchers.IO) {
        goldDao.getAllGoldHoldings()
    }

    suspend fun replaceAllGoldHoldings(holdings: List<GoldHoldingEntity>) = withContext(Dispatchers.IO) {
        goldDao.replaceAllGoldHoldings(holdings)
    }

    /**
     * Updates the cached Logam Mulia Antam retail/buyback quote from network fetch,
     * unless the user has explicitly locked a manual calibration override or a fresh
     * official feed quote is already cached and the incoming quote is an offline estimate.
     */
    fun updateLiveAntamQuote(quote: AntamGoldPriceQuote) {
        val current = _antamQuoteFlow.value
        if (current != null && current.isManualOverride) return
        val hasRecentOfficial = current != null &&
            current.isOfficialLiveFeed &&
            (System.currentTimeMillis() - current.fetchedAtMillis) < 24 * 60 * 60 * 1000L
        if (!quote.isOfficialLiveFeed && hasRecentOfficial) return
        _antamQuoteFlow.value = quote
        persistAntamQuote(quote)
    }

    /**
     * Allows user to manually calibrate or override the Logam Mulia Antam 1-gram retail & buyback
     * reference prices (or pass `null, null` to return to automatic feed).
     */
    fun setManualAntamOverride(
        retailPerGramIdr: Double?,
        buybackPerGramIdr: Double?
    ) {
        if (retailPerGramIdr == null || buybackPerGramIdr == null ||
            retailPerGramIdr <= 100_000.0 || buybackPerGramIdr <= 100_000.0
        ) {
            prefs.edit()
                .remove(KEY_ANTAM_MANUAL)
                .remove(KEY_ANTAM_RETAIL)
                .remove(KEY_ANTAM_BUYBACK)
                .remove(KEY_ANTAM_SOURCE)
                .apply()
            _antamQuoteFlow.value = null
            return
        }
        val safeRetail = retailPerGramIdr.coerceAtLeast(100_000.0)
        val safeBuyback = buybackPerGramIdr.coerceIn(100_000.0, safeRetail)
        val manualQuote = AntamGoldPriceQuote(
            retailPricePerGramIdr = safeRetail,
            buybackPricePerGramIdr = safeBuyback,
            sourceLabel = "LOGAM_MULIA_ANTAM_CALIBRATED",
            isOfficialLiveFeed = true,
            isManualOverride = true,
            fetchedAtMillis = System.currentTimeMillis()
        )
        _antamQuoteFlow.value = manualQuote
        persistAntamQuote(manualQuote)
    }

    private fun loadPersistedAntamQuote(): AntamGoldPriceQuote? {
        val retail = prefs.getFloat(KEY_ANTAM_RETAIL, 0f).toDouble()
        val buyback = prefs.getFloat(KEY_ANTAM_BUYBACK, 0f).toDouble()
        if (retail <= 200_000.0 || buyback <= 150_000.0) return null
        val isManual = prefs.getBoolean(KEY_ANTAM_MANUAL, false)
        val isOfficial = prefs.getBoolean(KEY_ANTAM_OFFICIAL, false)
        val source = prefs.getString(KEY_ANTAM_SOURCE, "LOGAM_MULIA_ANTAM") ?: "LOGAM_MULIA_ANTAM"
        val ts = prefs.getLong(KEY_ANTAM_TS, System.currentTimeMillis())
        return AntamGoldPriceQuote(
            retailPricePerGramIdr = retail,
            buybackPricePerGramIdr = buyback,
            sourceLabel = source,
            isOfficialLiveFeed = isOfficial,
            isManualOverride = isManual,
            fetchedAtMillis = ts
        )
    }

    private fun persistAntamQuote(quote: AntamGoldPriceQuote) {
        prefs.edit()
            .putFloat(KEY_ANTAM_RETAIL, quote.retailPricePerGramIdr.toFloat())
            .putFloat(KEY_ANTAM_BUYBACK, quote.buybackPricePerGramIdr.toFloat())
            .putBoolean(KEY_ANTAM_MANUAL, quote.isManualOverride)
            .putBoolean(KEY_ANTAM_OFFICIAL, quote.isOfficialLiveFeed)
            .putString(KEY_ANTAM_SOURCE, quote.sourceLabel)
            .putLong(KEY_ANTAM_TS, quote.fetchedAtMillis)
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "tradepulse_gold_antam_prefs"
        private const val KEY_ANTAM_RETAIL = "antam_retail_idr"
        private const val KEY_ANTAM_BUYBACK = "antam_buyback_idr"
        private const val KEY_ANTAM_MANUAL = "antam_is_manual_override"
        private const val KEY_ANTAM_OFFICIAL = "antam_is_official_live"
        private const val KEY_ANTAM_SOURCE = "antam_source_label"
        private const val KEY_ANTAM_TS = "antam_fetched_ts"
    }
}
