package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

/**
 * DAO interface for local offline portfolio holdings.
 */
@Dao
interface LocalPortfolioDao {

    @Query("SELECT * FROM local_portfolio_holdings WHERE userId = :userId ORDER BY updatedAtMillis DESC")
    fun observeHoldingsForUser(userId: String): Flow<List<LocalPortfolioHoldingEntity>>

    @Query("SELECT * FROM local_portfolio_holdings WHERE userId = :userId ORDER BY updatedAtMillis DESC")
    suspend fun getHoldingsForUser(userId: String): List<LocalPortfolioHoldingEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHolding(holding: LocalPortfolioHoldingEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAllHoldings(holdings: List<LocalPortfolioHoldingEntity>)

    @Query("SELECT * FROM local_portfolio_holdings WHERE id = :holdingId LIMIT 1")
    suspend fun getHoldingById(holdingId: String): LocalPortfolioHoldingEntity?

    @Query(
        "UPDATE local_portfolio_holdings " +
            "SET quantity = :quantity, averagePrice = :averagePrice, notes = :notes, updatedAtMillis = :updatedAtMillis " +
            "WHERE id = :holdingId"
    )
    suspend fun updateHoldingFields(
        holdingId: String,
        quantity: Double,
        averagePrice: Double,
        notes: String?,
        updatedAtMillis: Long
    )

    @Query("DELETE FROM local_portfolio_holdings WHERE id = :holdingId")
    suspend fun deleteHoldingById(holdingId: String)

    @Query("DELETE FROM local_portfolio_holdings WHERE userId = :userId")
    suspend fun clearHoldingsForUser(userId: String)

    @Transaction
    suspend fun replaceHoldingsForUser(userId: String, holdings: List<LocalPortfolioHoldingEntity>) {
        clearHoldingsForUser(userId)
        if (holdings.isNotEmpty()) {
            upsertAllHoldings(holdings)
        }
    }

    @Query("SELECT * FROM local_watchlist_items ORDER BY updatedAtMillis DESC")
    fun observeWatchlist(): Flow<List<LocalWatchlistEntity>>

    @Query("SELECT * FROM local_watchlist_items ORDER BY updatedAtMillis DESC")
    suspend fun getAllWatchlist(): List<LocalWatchlistEntity>

    @Query("DELETE FROM local_watchlist_items")
    suspend fun clearWatchlist()

    @Transaction
    suspend fun replaceWatchlist(items: List<LocalWatchlistEntity>) {
        clearWatchlist()
        if (items.isNotEmpty()) {
            upsertAllWatchlistItems(items)
        }
    }

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWatchlistItem(item: LocalWatchlistEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAllWatchlistItems(items: List<LocalWatchlistEntity>)

    @Transaction
    suspend fun updateWatchlistOrder(orderedItems: List<LocalWatchlistEntity>) {
        if (orderedItems.isNotEmpty()) {
            upsertAllWatchlistItems(orderedItems)
        }
    }

    @Query("DELETE FROM local_watchlist_items WHERE tvSymbol = :tvSymbol")
    suspend fun deleteWatchlistByTvSymbol(tvSymbol: String)
}

/**
 * DAO interface for offline market snapshots and historical OHLCV candles.
 */
@Dao
interface MarketCacheDao {

    @Query("SELECT * FROM cached_market_snapshots ORDER BY lastUpdatedMillis DESC")
    fun observeAllSnapshots(): Flow<List<CachedMarketSnapshotEntity>>

    @Query("SELECT * FROM cached_market_snapshots")
    suspend fun getAllSnapshots(): List<CachedMarketSnapshotEntity>

    @Query("SELECT COUNT(*) FROM cached_market_snapshots")
    suspend fun countSnapshots(): Int

    @Query("SELECT * FROM cached_market_snapshots WHERE tvSymbol = :tvSymbol LIMIT 1")
    suspend fun getSnapshotBySymbol(tvSymbol: String): CachedMarketSnapshotEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSnapshot(snapshot: CachedMarketSnapshotEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSnapshots(snapshots: List<CachedMarketSnapshotEntity>)

    @Query(
        "SELECT * FROM historical_candles " +
            "WHERE tvSymbol = :tvSymbol AND timeframe = :timeframe " +
            "ORDER BY timestampMillis ASC"
    )
    fun observeCandles(tvSymbol: String, timeframe: String): Flow<List<HistoricalCandleEntity>>

    @Query(
        "SELECT * FROM historical_candles " +
            "WHERE tvSymbol = :tvSymbol AND timeframe = :timeframe " +
            "ORDER BY timestampMillis ASC"
    )
    suspend fun getCandles(tvSymbol: String, timeframe: String): List<HistoricalCandleEntity>

    @Query(
        "SELECT * FROM historical_candles " +
            "WHERE timeframe = :timeframe " +
            "ORDER BY tvSymbol ASC, timestampMillis ASC"
    )
    suspend fun getAllCandlesForTimeframe(timeframe: String): List<HistoricalCandleEntity>

    @Query(
        "SELECT hc.* FROM historical_candles hc " +
            "INNER JOIN (" +
            "    SELECT tvSymbol, MAX(timestampMillis) AS maxTs " +
            "    FROM historical_candles GROUP BY tvSymbol" +
            ") latest ON hc.tvSymbol = latest.tvSymbol AND hc.timestampMillis = latest.maxTs " +
            "GROUP BY hc.tvSymbol"
    )
    fun observeLatestHistoricalPrices(): Flow<List<HistoricalCandleEntity>>

    @Query(
        "SELECT * FROM historical_candles " +
            "WHERE tvSymbol IN (:tvSymbols) " +
            "ORDER BY tvSymbol ASC, timestampMillis ASC"
    )
    fun observeHistoricalCandlesForSymbols(tvSymbols: List<String>): Flow<List<HistoricalCandleEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCandles(candles: List<HistoricalCandleEntity>)

    @Query("DELETE FROM historical_candles WHERE tvSymbol = :tvSymbol AND timeframe = :timeframe")
    suspend fun deleteCandles(tvSymbol: String, timeframe: String)

    @Transaction
    suspend fun replaceCandles(
        tvSymbol: String,
        timeframe: String,
        candles: List<HistoricalCandleEntity>
    ) {
        deleteCandles(tvSymbol, timeframe)
        if (candles.isNotEmpty()) {
            insertCandles(candles)
        }
    }

    @Query("SELECT COUNT(*) FROM historical_candles")
    suspend fun countCandles(): Int

    @Query(
        "SELECT * FROM historical_candles " +
            "ORDER BY timestampMillis ASC LIMIT :limit"
    )
    suspend fun getOldestCandlesForOffload(limit: Int): List<HistoricalCandleEntity>

    @Query(
        "DELETE FROM historical_candles WHERE timestampMillis < :cutoffMillis"
    )
    suspend fun pruneOldCandles(cutoffMillis: Long): Int

    @Query(
        "DELETE FROM historical_candles WHERE rowid IN (" +
            "SELECT rowid FROM historical_candles ORDER BY timestampMillis ASC LIMIT :deleteCount" +
            ")"
    )
    suspend fun pruneOldestCandlesByCount(deleteCount: Int): Int
}

@Dao
interface AdaptiveMlDao {

    @Query("SELECT * FROM ml_model_weights WHERE modelKey = :modelKey LIMIT 1")
    suspend fun getWeights(modelKey: String = "global_quant_v1"): MlModelWeightsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWeights(entity: MlModelWeightsEntity)

    @Query("SELECT * FROM ml_text_token_weights WHERE token IN (:tokens)")
    suspend fun getTokenWeights(tokens: List<String>): List<MlTextTokenWeightEntity>

    @Query("SELECT * FROM ml_text_token_weights ORDER BY updatedAtMillis DESC LIMIT 600")
    suspend fun getRecentTokenWeights(): List<MlTextTokenWeightEntity>

    @Query("SELECT COUNT(*) FROM ml_text_token_weights")
    suspend fun countTokenWeights(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTokenWeights(items: List<MlTextTokenWeightEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEpisode(episode: MlLearningEpisodeEntity)

    @Query("SELECT * FROM ml_learning_episodes WHERE episodeId = :episodeId LIMIT 1")
    suspend fun getEpisode(episodeId: String): MlLearningEpisodeEntity?

    @Query("SELECT * FROM ml_learning_episodes WHERE outcomeEvaluated = 0 AND entryPrice > 0.0 ORDER BY createdAtMillis ASC LIMIT 40")
    suspend fun getUnevaluatedSignalEpisodes(): List<MlLearningEpisodeEntity>

    @Query("SELECT * FROM ml_learning_episodes ORDER BY createdAtMillis DESC LIMIT :limit")
    suspend fun getRecentEpisodes(limit: Int = 50): List<MlLearningEpisodeEntity>

    @Query("SELECT COUNT(*) FROM ml_learning_episodes")
    suspend fun countEpisodes(): Int

    @Query(
        "SELECT * FROM ml_learning_episodes WHERE episodeId NOT IN (" +
            "SELECT episodeId FROM ml_learning_episodes ORDER BY createdAtMillis DESC LIMIT :keepLatest" +
            ") ORDER BY createdAtMillis ASC LIMIT :maxBatch"
    )
    suspend fun getExcessEpisodesForOffload(keepLatest: Int = 85, maxBatch: Int = 200): List<MlLearningEpisodeEntity>

    @Query(
        "DELETE FROM ml_learning_episodes WHERE episodeId NOT IN (" +
            "SELECT episodeId FROM ml_learning_episodes ORDER BY createdAtMillis DESC LIMIT :keepLatest" +
            ")"
    )
    suspend fun pruneOldEpisodes(keepLatest: Int = 120): Int

    @Query(
        "DELETE FROM ml_text_token_weights WHERE token || '|' || label NOT IN (" +
            "SELECT token || '|' || label FROM ml_text_token_weights ORDER BY ABS(weight) DESC, updatedAtMillis DESC LIMIT :keepTop" +
            ")"
    )
    suspend fun pruneLowWeightTokens(keepTop: Int = 450): Int
}

/**
 * DAO interface for persistent offline caching of computed 19-module technical analysis results.
 */
@Dao
interface TechnicalAnalysisCacheDao {

    @Query("SELECT * FROM cached_technical_analyses WHERE cacheKey = :cacheKey LIMIT 1")
    suspend fun getByKey(cacheKey: String): CachedTechnicalAnalysisEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: CachedTechnicalAnalysisEntity)

    @Query("DELETE FROM cached_technical_analyses")
    suspend fun deleteAll()

    @Query("DELETE FROM cached_technical_analyses WHERE computedAtMillis < :cutoffMillis")
    suspend fun pruneOlderThan(cutoffMillis: Long): Int

    @Query("SELECT COUNT(*) FROM cached_technical_analyses")
    suspend fun count(): Int
}

/**
 * DAO interface for persistent Room [UserHoldingEntity] records powering
 * reactive main-screen total asset valuation from historical price updates.
 */
@Dao
interface UserHoldingDao {

    @Query("SELECT * FROM user_holdings ORDER BY updatedAtMillis DESC")
    fun observeAllHoldings(): Flow<List<UserHoldingEntity>>

    @Query("SELECT * FROM user_holdings ORDER BY updatedAtMillis DESC")
    suspend fun getAllHoldings(): List<UserHoldingEntity>

    @Query("SELECT COUNT(*) FROM user_holdings")
    fun observeHoldingsCount(): Flow<Int>

    @Query("SELECT * FROM user_holdings WHERE externalId = :externalId LIMIT 1")
    suspend fun getByExternalId(externalId: String): UserHoldingEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHolding(holding: UserHoldingEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAllHoldings(holdings: List<UserHoldingEntity>)

    @Query(
        "UPDATE user_holdings " +
            "SET quantity = :quantity, averageCostPrice = :averageCostPrice, notes = :notes, updatedAtMillis = :updatedAtMillis " +
            "WHERE externalId = :externalId"
    )
    suspend fun updateByExternalId(
        externalId: String,
        quantity: Double,
        averageCostPrice: Double,
        notes: String?,
        updatedAtMillis: Long
    )

    @Query(
        "UPDATE user_holdings " +
            "SET lastKnownPrice = :price, lastPriceUpdatedMillis = :updatedMillis " +
            "WHERE tvSymbol = :tvSymbol"
    )
    suspend fun updateLastKnownPriceForSymbol(
        tvSymbol: String,
        price: Double,
        updatedMillis: Long
    )

    @Query("DELETE FROM user_holdings WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM user_holdings WHERE externalId = :externalId")
    suspend fun deleteByExternalId(externalId: String)

    @Query("DELETE FROM user_holdings")
    suspend fun clearAll()

    @Transaction
    suspend fun replaceAllHoldings(holdings: List<UserHoldingEntity>) {
        clearAll()
        if (holdings.isNotEmpty()) {
            upsertAllHoldings(holdings)
        }
    }
}

/**
 * DAO interface for persistent Room [GoldHoldingEntity] records (Multi-Platform Digital & Physical Gold).
 */
@Dao
interface GoldHoldingDao {

    @Query("SELECT * FROM gold_holdings ORDER BY updatedAtMillis DESC, id DESC")
    fun observeAllGoldHoldings(): Flow<List<GoldHoldingEntity>>

    @Query("SELECT * FROM gold_holdings ORDER BY updatedAtMillis DESC, id DESC")
    suspend fun getAllGoldHoldings(): List<GoldHoldingEntity>

    @Query("SELECT * FROM gold_holdings WHERE id = :id LIMIT 1")
    suspend fun getGoldHoldingById(id: Long): GoldHoldingEntity?

    @Query("SELECT * FROM gold_holdings WHERE externalId = :externalId LIMIT 1")
    suspend fun getGoldHoldingByExternalId(externalId: String): GoldHoldingEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGoldHolding(holding: GoldHoldingEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAllGoldHoldings(holdings: List<GoldHoldingEntity>)

    @Query("DELETE FROM gold_holdings WHERE id = :id")
    suspend fun deleteGoldHoldingById(id: Long)

    @Query("DELETE FROM gold_holdings")
    suspend fun clearAllGoldHoldings()

    @Transaction
    suspend fun replaceAllGoldHoldings(holdings: List<GoldHoldingEntity>) {
        clearAllGoldHoldings()
        if (holdings.isNotEmpty()) {
            upsertAllGoldHoldings(holdings)
        }
    }
}



