package com.example.data

import android.content.Context
import androidx.compose.runtime.Immutable
import com.example.data.local.CachedMarketSnapshotEntity
import com.example.data.local.HistoricalCandleEntity
import com.example.data.local.MarketCacheDao
import com.example.data.local.TradePulseDatabase
import com.example.data.local.UserHoldingDao
import com.example.data.local.UserHoldingEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.withContext
import java.util.UUID
import kotlin.math.abs

/**
 * Valuation breakdown for a single persisted [UserHoldingEntity], computed reactively from
 * Room historical candle price updates and latest live market snapshots.
 */
@Immutable
data class ValuedUserHolding(
    val entity: UserHoldingEntity,
    val resolvedPriceUsd: Double,
    val totalValueUsd: Double,
    val totalCostUsd: Double,
    val unrealizedPnlUsd: Double,
    val unrealizedPnlPct: Double,
    val usedHistoricalUpdate: Boolean,
    val priceTimestampMillis: Long
)

/**
 * Aggregated persistent portfolio summary calculated from Room [UserHoldingEntity] records
 * and historical price updates stored in `historical_candles` (plus live snapshot refinements).
 */
@Immutable
data class HoldingsHistoricalSummary(
    val holdings: List<ValuedUserHolding> = emptyList(),
    val holdingsCount: Int = 0,
    val totalAssetValueUsd: Double = 0.0,
    val totalCostBasisUsd: Double = 0.0,
    val totalUnrealizedPnlUsd: Double = 0.0,
    val totalUnrealizedPnlPct: Double = 0.0,
    val historicalChangeUsd: Double = 0.0,
    val historicalChangePct: Double = 0.0,
    val historicalValueTimeline: List<Double> = emptyList(),
    val historicalPriceUpdatesCount: Int = 0,
    val lastPriceUpdateMillis: Long = 0L
)

/**
 * Pure, deterministic valuation engine that computes total asset value, unrealized P&L,
 * period change, and a historical total-value timeline from persisted [UserHoldingEntity] rows
 * and historical price updates ([HistoricalCandleEntity]).
 *
 * Handles IDX stocks (priced in IDR) by normalizing into USD using [usdToIdrRate] so multi-currency
 * portfolios sum cleanly into one unified base value before display conversion.
 */
object HoldingsValuationCalculator {

    private fun toUsd(nativePrice: Double, category: String, usdToIdrRate: Double): Double {
        if (!nativePrice.isFinite() || nativePrice <= 0.0) return 0.0
        val safeRate = if (usdToIdrRate.isFinite() && usdToIdrRate > 1000.0) usdToIdrRate else 16_350.0
        return if (category.equals(AssetCategory.IDX_STOCK.name, ignoreCase = true)) {
            nativePrice / safeRate
        } else {
            nativePrice
        }
    }

    fun calculate(
        holdings: List<UserHoldingEntity>,
        historicalCandles: List<HistoricalCandleEntity>,
        cachedSnapshots: List<CachedMarketSnapshotEntity> = emptyList(),
        liveSnapshots: Map<String, MarketAssetSnapshot> = emptyMap(),
        usdToIdrRate: Double = 16_350.0
    ): HoldingsHistoricalSummary {
        if (holdings.isEmpty()) {
            return HoldingsHistoricalSummary()
        }

        val candlesBySymbol: Map<String, List<HistoricalCandleEntity>> = historicalCandles
            .filter { it.close.isFinite() && it.close > 0.0 }
            .groupBy { it.tvSymbol.uppercase() }
            .mapValues { (_, list) ->
                list.distinctBy { it.timestampMillis }.sortedBy { it.timestampMillis }
            }

        val cachedBySymbol: Map<String, CachedMarketSnapshotEntity> = cachedSnapshots
            .associateBy { it.tvSymbol.uppercase() }

        val liveBySymbol: Map<String, MarketAssetSnapshot> = liveSnapshots.entries
            .associate { (k, v) -> k.uppercase() to v }

        val valuedHoldings = ArrayList<ValuedUserHolding>(holdings.size)
        var totalValueUsd = 0.0
        var totalCostUsd = 0.0
        var latestUpdateTs = 0L
        var historicalCount = 0

        for (holding in holdings) {
            if (!holding.quantity.isFinite() || holding.quantity <= 0.0) continue
            val key = holding.tvSymbol.uppercase()
            val histSeries = candlesBySymbol[key].orEmpty()
            val latestCandle = histSeries.lastOrNull()
            val liveSnap = liveBySymbol[key]
            val cachedSnap = cachedBySymbol[key]

            // Prioritize freshest positive price across historical candle updates, live ticks, cached snapshots, and last known
            val liveCandidatePrice = liveSnap?.lastPrice?.takeIf { it.isFinite() && it > 0.0 }
            val liveCandidateTs = liveSnap?.lastUpdatedMillis ?: 0L
            val histCandidatePrice = latestCandle?.close?.takeIf { it.isFinite() && it > 0.0 }
            val histCandidateTs = latestCandle?.timestampMillis ?: 0L
            val cachedCandidatePrice = cachedSnap?.lastPrice?.takeIf { it.isFinite() && it > 0.0 }
            val cachedCandidateTs = cachedSnap?.lastUpdatedMillis ?: 0L
            val knownCandidatePrice = holding.lastKnownPrice.takeIf { it.isFinite() && it > 0.0 }

            val (nativePrice, priceTs, fromHistorical) = when {
                histCandidatePrice != null && liveCandidatePrice != null -> {
                    if (liveCandidateTs >= histCandidateTs) {
                        Triple(liveCandidatePrice, liveCandidateTs, true)
                    } else {
                        Triple(histCandidatePrice, histCandidateTs, true)
                    }
                }
                histCandidatePrice != null -> Triple(histCandidatePrice, histCandidateTs, true)
                liveCandidatePrice != null -> Triple(liveCandidatePrice, liveCandidateTs, false)
                cachedCandidatePrice != null -> Triple(cachedCandidatePrice, cachedCandidateTs, false)
                knownCandidatePrice != null -> Triple(knownCandidatePrice, holding.lastPriceUpdatedMillis, false)
                else -> Triple(holding.averageCostPrice.coerceAtLeast(0.0), holding.updatedAtMillis, false)
            }

            if (histSeries.isNotEmpty()) {
                historicalCount += histSeries.size
            }
            if (priceTs > latestUpdateTs) {
                latestUpdateTs = priceTs
            }

            val unitPriceUsd = toUsd(nativePrice, holding.category, usdToIdrRate)
            val unitCostUsd = toUsd(holding.averageCostPrice, holding.category, usdToIdrRate)
            val positionValueUsd = unitPriceUsd * holding.quantity
            val positionCostUsd = unitCostUsd * holding.quantity
            val pnlUsd = positionValueUsd - positionCostUsd
            val pnlPct = if (positionCostUsd > 1e-8) (pnlUsd / positionCostUsd) * 100.0 else 0.0

            totalValueUsd += positionValueUsd
            totalCostUsd += positionCostUsd

            valuedHoldings.add(
                ValuedUserHolding(
                    entity = holding,
                    resolvedPriceUsd = unitPriceUsd,
                    totalValueUsd = positionValueUsd,
                    totalCostUsd = positionCostUsd,
                    unrealizedPnlUsd = pnlUsd,
                    unrealizedPnlPct = pnlPct,
                    usedHistoricalUpdate = fromHistorical,
                    priceTimestampMillis = priceTs
                )
            )
        }

        // Build unified historical total asset value timeline across all timestamps present in historical_candles
        val timeline = buildHistoricalPortfolioValueTimeline(
            holdings = holdings,
            candlesBySymbol = candlesBySymbol,
            fallbackPriceUsdByHolding = valuedHoldings.associate { it.entity.externalId to it.resolvedPriceUsd },
            currentTotalValueUsd = totalValueUsd,
            usdToIdrRate = usdToIdrRate
        )

        val firstHistVal = timeline.firstOrNull()?.takeIf { it.isFinite() && it > 0.0 }
        val lastHistVal = timeline.lastOrNull()?.takeIf { it.isFinite() && it > 0.0 }
        val histChangeUsd = if (firstHistVal != null && lastHistVal != null && timeline.size >= 2) {
            lastHistVal - firstHistVal
        } else {
            0.0
        }
        val histChangePct = if (firstHistVal != null && abs(firstHistVal) > 1e-8 && timeline.size >= 2) {
            (histChangeUsd / firstHistVal) * 100.0
        } else {
            0.0
        }

        val totalPnlUsd = totalValueUsd - totalCostUsd
        val totalPnlPct = if (totalCostUsd > 1e-8) (totalPnlUsd / totalCostUsd) * 100.0 else 0.0

        return HoldingsHistoricalSummary(
            holdings = valuedHoldings.sortedByDescending { it.totalValueUsd },
            holdingsCount = valuedHoldings.size,
            totalAssetValueUsd = totalValueUsd,
            totalCostBasisUsd = totalCostUsd,
            totalUnrealizedPnlUsd = totalPnlUsd,
            totalUnrealizedPnlPct = totalPnlPct,
            historicalChangeUsd = histChangeUsd,
            historicalChangePct = histChangePct,
            historicalValueTimeline = timeline,
            historicalPriceUpdatesCount = historicalCount,
            lastPriceUpdateMillis = latestUpdateTs
        )
    }

    private fun buildHistoricalPortfolioValueTimeline(
        holdings: List<UserHoldingEntity>,
        candlesBySymbol: Map<String, List<HistoricalCandleEntity>>,
        fallbackPriceUsdByHolding: Map<String, Double>,
        currentTotalValueUsd: Double,
        usdToIdrRate: Double
    ): List<Double> {
        val allTimestamps = candlesBySymbol.values
            .flatten()
            .map { it.timestampMillis }
            .distinct()
            .sorted()
            .takeLast(32)

        if (allTimestamps.size < 2) {
            return if (currentTotalValueUsd > 0.0) listOf(currentTotalValueUsd) else emptyList()
        }

        val series = ArrayList<Double>(allTimestamps.size)
        for (ts in allTimestamps) {
            var sumUsd = 0.0
            for (h in holdings) {
                if (!h.quantity.isFinite() || h.quantity <= 0.0) continue
                val key = h.tvSymbol.uppercase()
                val candles = candlesBySymbol[key].orEmpty()
                val priceAtTsNative = candles.lastOrNull { it.timestampMillis <= ts }?.close
                    ?: candles.firstOrNull()?.close
                val unitUsd = if (priceAtTsNative != null && priceAtTsNative.isFinite() && priceAtTsNative > 0.0) {
                    toUsd(priceAtTsNative, h.category, usdToIdrRate)
                } else {
                    fallbackPriceUsdByHolding[h.externalId]
                        ?: toUsd(h.averageCostPrice, h.category, usdToIdrRate)
                }
                sumUsd += unitUsd * h.quantity
            }
            if (sumUsd.isFinite() && sumUsd > 0.0) {
                series.add(sumUsd)
            }
        }

        // Anchor tail to freshest live/historical total value when valid
        if (series.isNotEmpty() && currentTotalValueUsd.isFinite() && currentTotalValueUsd > 0.0) {
            series[series.lastIndex] = currentTotalValueUsd
        }
        return series
    }
}

/**
 * Room-backed Repository abstracting [UserHoldingDao] and [MarketCacheDao] historical candle updates.
 * Strictly obeys Repository Pattern — never accesses DAOs from Composables or blocks the main thread.
 */
class UserHoldingsRepository private constructor(
    userHoldingDaoInstance: UserHoldingDao?,
    marketCacheDaoInstance: MarketCacheDao?,
    private val appContext: Context?
) {
    constructor(
        userHoldingDao: UserHoldingDao,
        marketCacheDao: MarketCacheDao
    ) : this(
        userHoldingDaoInstance = userHoldingDao,
        marketCacheDaoInstance = marketCacheDao,
        appContext = null
    )

    constructor(context: Context) : this(
        userHoldingDaoInstance = null,
        marketCacheDaoInstance = null,
        appContext = context.applicationContext
    )

    private val userHoldingDaoLazy: Lazy<UserHoldingDao> = lazy {
        userHoldingDaoInstance
            ?: TradePulseDatabase.getInstance(requireNotNull(appContext)).userHoldingDao()
    }
    private val marketCacheDaoLazy: Lazy<MarketCacheDao> = lazy {
        marketCacheDaoInstance
            ?: TradePulseDatabase.getInstance(requireNotNull(appContext)).marketCacheDao()
    }

    private val userHoldingDao: UserHoldingDao get() = userHoldingDaoLazy.value
    private val marketCacheDao: MarketCacheDao get() = marketCacheDaoLazy.value

    val allHoldings: Flow<List<UserHoldingEntity>> = flow {
        val dao = withContext(Dispatchers.IO) { userHoldingDao }
        emitAll(dao.observeAllHoldings())
    }

    /**
     * Reactively observes persisted [UserHoldingEntity] rows combined with Room `historical_candles`
     * and `cached_market_snapshots` updates, automatically recalculating total asset value whenever
     * either holdings or historical price updates change in SQLite.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeHistoricalValuation(
        liveSnapshotsFlow: Flow<Map<String, MarketAssetSnapshot>>,
        usdToIdrRateFlow: Flow<Double>
    ): Flow<HoldingsHistoricalSummary> = flow {
        val (uDao, mDao) = withContext(Dispatchers.IO) { userHoldingDao to marketCacheDao }
        emitAll(
            uDao.observeAllHoldings().flatMapLatest { holdings ->
                if (holdings.isEmpty()) {
                    flowOf(HoldingsHistoricalSummary())
                } else {
                    val tvSymbols = holdings.map { it.tvSymbol }.distinct()
                    combine(
                        mDao.observeHistoricalCandlesForSymbols(tvSymbols),
                        mDao.observeAllSnapshots(),
                        liveSnapshotsFlow,
                        usdToIdrRateFlow
                    ) { candles, cachedSnaps, liveSnaps, fxRate ->
                        HoldingsValuationCalculator.calculate(
                            holdings = holdings,
                            historicalCandles = candles,
                            cachedSnapshots = cachedSnaps,
                            liveSnapshots = liveSnaps,
                            usdToIdrRate = fxRate
                        )
                    }
                }
            }
        )
    }

    suspend fun upsertHolding(
        asset: ResolvedAsset,
        quantity: Double,
        averageCostPrice: Double,
        notes: String? = null,
        externalId: String = UUID.randomUUID().toString(),
        lastKnownPrice: Double = 0.0
    ): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            require(quantity.isFinite() && quantity > 0.0) { "Quantity must be greater than zero." }
            require(averageCostPrice.isFinite() && averageCostPrice > 0.0) { "Average cost must be greater than zero." }
            val now = System.currentTimeMillis()
            userHoldingDao.upsertHolding(
                UserHoldingEntity(
                    externalId = externalId,
                    symbol = asset.symbol.take(20),
                    tvSymbol = asset.tvSymbol.take(40),
                    dataSymbol = asset.dataSymbol.take(30),
                    displayName = asset.displayName.take(100),
                    exchange = asset.exchange.take(24),
                    category = asset.category.name,
                    quantity = quantity,
                    averageCostPrice = averageCostPrice,
                    lastKnownPrice = lastKnownPrice.takeIf { it.isFinite() && it > 0.0 } ?: 0.0,
                    lastPriceUpdatedMillis = if (lastKnownPrice > 0.0) now else 0L,
                    notes = notes?.trim()?.take(200)?.takeIf { it.isNotEmpty() },
                    updatedAtMillis = now
                )
            )
        }
    }

    suspend fun deleteHoldingById(id: Long): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching { userHoldingDao.deleteById(id) }
    }

    suspend fun deleteHoldingByExternalId(externalId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching { userHoldingDao.deleteByExternalId(externalId) }
    }

    suspend fun recordLatestPriceUpdate(tvSymbol: String, price: Double, updatedMillis: Long = System.currentTimeMillis()) =
        withContext(Dispatchers.IO) {
            if (price.isFinite() && price > 0.0) {
                userHoldingDao.updateLastKnownPriceForSymbol(tvSymbol, price, updatedMillis)
            }
        }
}
