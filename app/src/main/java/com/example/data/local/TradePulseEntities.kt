package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.data.AssetCategory
import com.example.data.MarketAssetSnapshot
import com.example.data.PortfolioHolding
import com.example.data.ResolvedAsset
import com.example.data.SymbolResolver
import com.example.data.WatchlistItem
import com.example.domain.Candle

/**
 * Local Room entity storing user portfolio assets on-device.
 */
@Entity(
    tableName = "local_portfolio_holdings",
    indices = [Index(value = ["userId"])]
)
data class LocalPortfolioHoldingEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val symbol: String,
    val tvSymbol: String,
    val dataSymbol: String,
    val displayName: String,
    val exchange: String,
    val category: String,
    val quantity: Double,
    val averagePrice: Double,
    val notes: String?,
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    fun toDomain(): PortfolioHolding = PortfolioHolding(
        id = id,
        userId = userId,
        symbol = symbol,
        tvSymbol = tvSymbol,
        dataSymbol = dataSymbol,
        displayName = displayName,
        exchange = exchange,
        category = category,
        quantity = quantity,
        averagePrice = averagePrice,
        notes = notes
    )

    companion object {
        fun fromDomain(holding: PortfolioHolding): LocalPortfolioHoldingEntity =
            LocalPortfolioHoldingEntity(
                id = holding.id,
                userId = holding.userId,
                symbol = holding.symbol,
                tvSymbol = holding.tvSymbol,
                dataSymbol = holding.dataSymbol,
                displayName = holding.displayName,
                exchange = holding.exchange,
                category = holding.category,
                quantity = holding.quantity,
                averagePrice = holding.averagePrice,
                notes = holding.notes,
                updatedAtMillis = holding.updatedAt?.toDate()?.time ?: System.currentTimeMillis()
            )
    }
}

/**
 * Local Room entity storing user watchlist items on-device without requiring login.
 */
@Entity(tableName = "local_watchlist_items")
data class LocalWatchlistEntity(
    @PrimaryKey val tvSymbol: String,
    val symbol: String,
    val dataSymbol: String,
    val displayName: String,
    val exchange: String,
    val category: String,
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    fun toDomain(): WatchlistItem = WatchlistItem(
        id = tvSymbol,
        userId = "local",
        symbol = symbol,
        tvSymbol = tvSymbol,
        dataSymbol = dataSymbol,
        displayName = displayName,
        exchange = exchange,
        category = category
    )
}

/**
 * Local Room entity caching latest market price snapshots & sparkline series for instant offline view.
 */
@Entity(tableName = "cached_market_snapshots")
data class CachedMarketSnapshotEntity(
    @PrimaryKey val tvSymbol: String,
    val symbol: String,
    val dataSymbol: String,
    val binanceSymbol: String?,
    val displayName: String,
    val exchange: String,
    val category: String,
    val benchmarkSymbol: String,
    val lastPrice: Double,
    val previousClose: Double,
    val changePercent: Double,
    val sparklineCsv: String,
    val dataSource: String,
    val lastUpdatedMillis: Long
) {
    fun toSnapshot(dailyCandles: List<Candle> = emptyList()): MarketAssetSnapshot {
        val known = SymbolResolver.POPULAR_ASSETS_INDEX.find { it.tvSymbol == tvSymbol }
        val resolved = known ?: ResolvedAsset(
            symbol = symbol,
            tvSymbol = tvSymbol,
            dataSymbol = dataSymbol,
            binanceSymbol = binanceSymbol,
            displayName = displayName,
            exchange = exchange,
            category = AssetCategory.entries.firstOrNull { it.name == category } ?: AssetCategory.US_STOCK,
            benchmarkSymbol = benchmarkSymbol
        )
        val spark = sparklineCsv
            .split(",")
            .mapNotNull { it.trim().toDoubleOrNull() }
            .filter { it.isFinite() && it > 0.0 }

        return MarketAssetSnapshot(
            asset = resolved,
            lastPrice = lastPrice,
            previousClose = previousClose,
            changePercent = changePercent,
            sparklineCloses = spark,
            dailyCandles = dailyCandles,
            lastUpdatedMillis = lastUpdatedMillis,
            isLoading = false,
            dataSource = "$dataSource (Offline Cache)"
        )
    }

    companion object {
        fun fromSnapshot(snapshot: MarketAssetSnapshot): CachedMarketSnapshotEntity =
            CachedMarketSnapshotEntity(
                tvSymbol = snapshot.asset.tvSymbol,
                symbol = snapshot.asset.symbol,
                dataSymbol = snapshot.asset.dataSymbol,
                binanceSymbol = snapshot.asset.binanceSymbol,
                displayName = snapshot.asset.displayName,
                exchange = snapshot.asset.exchange,
                category = snapshot.asset.category.name,
                benchmarkSymbol = snapshot.asset.benchmarkSymbol,
                lastPrice = snapshot.lastPrice,
                previousClose = snapshot.previousClose,
                changePercent = snapshot.changePercent,
                sparklineCsv = snapshot.sparklineCloses.joinToString(","),
                dataSource = snapshot.dataSource.removeSuffix(" (Offline Cache)"),
                lastUpdatedMillis = snapshot.lastUpdatedMillis
            )
    }
}

/**
 * Local Room entity storing historical OHLCV market candles per asset & timeframe for offline charts and technical analysis.
 */
@Entity(
    tableName = "historical_candles",
    primaryKeys = ["tvSymbol", "timeframe", "timestampMillis"],
    indices = [Index(value = ["tvSymbol", "timeframe"])]
)
data class HistoricalCandleEntity(
    val tvSymbol: String,
    val timeframe: String,
    val timestampMillis: Long,
    val label: String,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Long
) {
    fun toCandle(): Candle = Candle(
        timestampMillis = timestampMillis,
        label = label,
        open = open,
        high = high,
        low = low,
        close = close,
        volume = volume
    )

    companion object {
        fun fromCandle(tvSymbol: String, timeframe: String, candle: Candle): HistoricalCandleEntity =
            HistoricalCandleEntity(
                tvSymbol = tvSymbol,
                timeframe = timeframe,
                timestampMillis = candle.timestampMillis,
                label = candle.label,
                open = candle.open,
                high = candle.high,
                low = candle.low,
                close = candle.close,
                volume = candle.volume
            )
    }
}

/**
 * Persistent online logistic/SGD feature weights + multiplicative expert pool weights.
 */
@Entity(tableName = "ml_model_weights")
data class MlModelWeightsEntity(
    @PrimaryKey val modelKey: String,
    val featureWeightsCsv: String,
    val expertWeightsCsv: String,
    val totalUpdates: Int,
    val cumulativeBrierSum: Double,
    val evaluatedEpisodes: Int,
    val positiveFeedbackCount: Int,
    val negativeFeedbackCount: Int,
    val lastInternetSyncEpochMs: Long,
    val lastDailyLearnEpochMs: Long,
    val distilledKnowledgeSummary: String,
    val updatedAtMillis: Long
)

/**
 * Online Multinomial Naive Bayes / Perceptron text token weights for question intent & depth prediction.
 */
@Entity(
    tableName = "ml_text_token_weights",
    primaryKeys = ["token", "label"]
)
data class MlTextTokenWeightEntity(
    val token: String,
    val label: String,
    val weight: Double,
    val hits: Int,
    val updatedAtMillis: Long
)

/**
 * Recorded ML learning episodes (both user Q&A feedback and autonomous live market outcome checks).
 */
@Entity(
    tableName = "ml_learning_episodes",
    indices = [Index(value = ["createdAtMillis"]), Index(value = ["outcomeEvaluated"])]
)
data class MlLearningEpisodeEntity(
    @PrimaryKey val episodeId: String,
    val sourceType: String, // "RESEARCH_QA" | "MARKET_SIGNAL" | "DAILY_INTERNET"
    val targetSymbol: String,
    val intentLabel: String,
    val depthLabel: String,
    val queryText: String,
    val predictedBullishProb: Double,
    val entryPrice: Double,
    val featureVectorCsv: String,
    val userFeedbackScore: Int, // 0 = pending/none, 1 = positive, -1 = negative/redevelop
    val critiqueReason: String?,
    val outcomeEvaluated: Boolean,
    val realizedReturnPct: Double?,
    val brierError: Double?,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
)

/**
 * Local Room entity caching serialized 19-module [com.example.domain.TechnicalAnalysisResult]
 * snapshots keyed by symbol/strategy/language and verified via candle + sentiment signature.
 */
@Entity(
    tableName = "cached_technical_analyses",
    indices = [
        Index(value = ["tvSymbol"]),
        Index(value = ["computedAtMillis"])
    ]
)
data class CachedTechnicalAnalysisEntity(
    @PrimaryKey val cacheKey: String,
    val tvSymbol: String,
    val strategyMode: String,
    val languageCode: String,
    val candleSignature: String,
    val payloadJson: String,
    val computedAtMillis: Long
)

/**
 * Dedicated Room entity storing persistent user asset holdings on-device,
 * paired with historical price update tracking for reactive total asset valuation.
 */
@Entity(
    tableName = "user_holdings",
    indices = [
        Index(value = ["externalId"], unique = true),
        Index(value = ["tvSymbol"])
    ]
)
data class UserHoldingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val externalId: String,
    val symbol: String,
    val tvSymbol: String,
    val dataSymbol: String,
    val displayName: String,
    val exchange: String,
    val category: String,
    val quantity: Double,
    val averageCostPrice: Double,
    val lastKnownPrice: Double = 0.0,
    val lastPriceUpdatedMillis: Long = 0L,
    val notes: String? = null,
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    fun toPortfolioHolding(userId: String = "local_device_user"): PortfolioHolding = PortfolioHolding(
        id = externalId,
        userId = userId,
        symbol = symbol,
        tvSymbol = tvSymbol,
        dataSymbol = dataSymbol,
        displayName = displayName,
        exchange = exchange,
        category = category,
        quantity = quantity,
        averagePrice = averageCostPrice,
        notes = notes
    )

    companion object {
        fun fromPortfolioHolding(
            holding: PortfolioHolding,
            lastKnownPrice: Double = 0.0,
            lastPriceUpdatedMillis: Long = 0L
        ): UserHoldingEntity = UserHoldingEntity(
            externalId = holding.id.ifBlank { "${holding.tvSymbol}_${System.currentTimeMillis()}" },
            symbol = holding.symbol,
            tvSymbol = holding.tvSymbol,
            dataSymbol = holding.dataSymbol,
            displayName = holding.displayName,
            exchange = holding.exchange,
            category = holding.category,
            quantity = holding.quantity,
            averageCostPrice = holding.averagePrice,
            lastKnownPrice = lastKnownPrice,
            lastPriceUpdatedMillis = lastPriceUpdatedMillis,
            notes = holding.notes,
            updatedAtMillis = holding.updatedAt?.toDate()?.time ?: System.currentTimeMillis()
        )
    }
}

/**
 * Dedicated Room entity storing user Gold holdings for Digital & Physical Gold categories:
 * - DIGITAL_PLUANG (Digital Gold synced across apps such as Pegadaian Digital, Treasury, Tokopedia Emas, Lakuemas, IndoGold, or Spot XAU/IDR)
 * - ANTAM_FISIK (Physical Gold bars synced across issuers such as Antam Logam Mulia, Galeri 24, and UBS)
 */
@Entity(
    tableName = "gold_holdings",
    indices = [
        Index(value = ["productType"]),
        Index(value = ["externalId"], unique = true)
    ]
)
data class GoldHoldingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val externalId: String = "gold_${java.util.UUID.randomUUID().toString().replace("-", "").take(16)}",
    val productType: String, // "DIGITAL_PLUANG" | "ANTAM_FISIK"
    val providerId: String = "", // Platform/issuer ID (e.g., "PEGADAIAN_DIGITAL", "TREASURY", "ANTAM_LM", "GALERI_24", "UBS_GOLD")
    val label: String,
    val grams: Double,
    val avgBuyPricePerGramIdr: Double,
    val notes: String? = null,
    val updatedAtMillis: Long = System.currentTimeMillis()
)



