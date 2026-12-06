package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        LocalPortfolioHoldingEntity::class,
        LocalWatchlistEntity::class,
        CachedMarketSnapshotEntity::class,
        HistoricalCandleEntity::class,
        MlModelWeightsEntity::class,
        MlTextTokenWeightEntity::class,
        MlLearningEpisodeEntity::class,
        CachedTechnicalAnalysisEntity::class,
        UserHoldingEntity::class,
        GoldHoldingEntity::class
    ],
    version = 8,
    exportSchema = false
)
abstract class TradePulseDatabase : RoomDatabase() {

    abstract fun localPortfolioDao(): LocalPortfolioDao
    abstract fun marketCacheDao(): MarketCacheDao
    abstract fun adaptiveMlDao(): AdaptiveMlDao
    abstract fun technicalAnalysisCacheDao(): TechnicalAnalysisCacheDao
    abstract fun userHoldingDao(): UserHoldingDao
    abstract fun goldHoldingDao(): GoldHoldingDao

    companion object {
        private const val DB_NAME = "trade_pulse_offline.db"

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `cached_technical_analyses` (
                        `cacheKey` TEXT NOT NULL,
                        `tvSymbol` TEXT NOT NULL,
                        `strategyMode` TEXT NOT NULL,
                        `languageCode` TEXT NOT NULL,
                        `candleSignature` TEXT NOT NULL,
                        `payloadJson` TEXT NOT NULL,
                        `computedAtMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`cacheKey`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_cached_technical_analyses_tvSymbol` " +
                        "ON `cached_technical_analyses` (`tvSymbol`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_cached_technical_analyses_computedAtMillis` " +
                        "ON `cached_technical_analyses` (`computedAtMillis`)"
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `user_holdings` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `externalId` TEXT NOT NULL,
                        `symbol` TEXT NOT NULL,
                        `tvSymbol` TEXT NOT NULL,
                        `dataSymbol` TEXT NOT NULL,
                        `displayName` TEXT NOT NULL,
                        `exchange` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `quantity` REAL NOT NULL,
                        `averageCostPrice` REAL NOT NULL,
                        `lastKnownPrice` REAL NOT NULL,
                        `lastPriceUpdatedMillis` INTEGER NOT NULL,
                        `notes` TEXT,
                        `updatedAtMillis` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_user_holdings_externalId` " +
                        "ON `user_holdings` (`externalId`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_user_holdings_tvSymbol` " +
                        "ON `user_holdings` (`tvSymbol`)"
                )
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO `user_holdings` (
                        `externalId`, `symbol`, `tvSymbol`, `dataSymbol`, `displayName`,
                        `exchange`, `category`, `quantity`, `averageCostPrice`,
                        `lastKnownPrice`, `lastPriceUpdatedMillis`, `notes`, `updatedAtMillis`
                    )
                    SELECT
                        `id`, `symbol`, `tvSymbol`, `dataSymbol`, `displayName`,
                        `exchange`, `category`, `quantity`, `averagePrice`,
                        0.0, 0, `notes`, `updatedAtMillis`
                    FROM `local_portfolio_holdings`
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `gold_holdings` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `productType` TEXT NOT NULL,
                        `label` TEXT NOT NULL,
                        `grams` REAL NOT NULL,
                        `avgBuyPricePerGramIdr` REAL NOT NULL,
                        `notes` TEXT,
                        `updatedAtMillis` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_gold_holdings_productType` " +
                        "ON `gold_holdings` (`productType`)"
                )
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `gold_holdings` ADD COLUMN `externalId` TEXT NOT NULL DEFAULT ''")
                db.execSQL(
                    "UPDATE `gold_holdings` SET `externalId` = 'gold_' || `productType` || '_' || `id` " +
                        "WHERE `externalId` = ''"
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_gold_holdings_externalId` " +
                        "ON `gold_holdings` (`externalId`)"
                )
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `gold_holdings` ADD COLUMN `providerId` TEXT NOT NULL DEFAULT ''")
            }
        }

        @Volatile
        private var INSTANCE: TradePulseDatabase? = null

        fun getInstance(context: Context): TradePulseDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    TradePulseDatabase::class.java,
                    DB_NAME
                )
                    .addMigrations(MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

