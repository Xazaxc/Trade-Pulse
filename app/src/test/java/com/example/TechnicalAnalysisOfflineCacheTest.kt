package com.example

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.AssetCategory
import com.example.data.local.TechnicalAnalysisCacheRepository
import com.example.data.local.TechnicalAnalysisCodec
import com.example.data.local.TradePulseDatabase
import com.example.domain.Candle
import com.example.domain.StrategyMode
import com.example.domain.TechnicalEngine
import com.example.util.AppLanguage
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.sin

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TechnicalAnalysisOfflineCacheTest {

    private fun buildSyntheticCandles(count: Int = 240, lastCloseOverride: Double? = null): List<Candle> {
        val baseTime = 1_700_000_000_000L
        val stepMs = 86_400_000L
        return (0 until count).map { i ->
            val trend = 100.0 + i * 0.25 + sin(i * 0.22) * 3.5
            val open = trend - 0.6
            val close = if (i == count - 1 && lastCloseOverride != null) lastCloseOverride else trend + 0.7
            val high = maxOf(open, close) + 1.4
            val low = minOf(open, close) - 1.2
            Candle(
                timestampMillis = baseTime + i * stepMs,
                label = "D$i",
                open = open,
                high = high,
                low = low,
                close = close,
                volume = 1_500_000L + (i % 15) * 120_000L
            )
        }
    }

    @Test
    fun `TechnicalAnalysisCodec performs lossless round trip of full 19-module result`() {
        val candles = buildSyntheticCandles()
        val analysis = TechnicalEngine.analyzeTechnicals(
            symbol = "NVDA",
            candles = candles,
            mode = StrategyMode.TRADING,
            category = AssetCategory.US_STOCK,
            language = AppLanguage.ID,
            newsSentimentScore = 0.42
        )
        assertNotNull(analysis)
        val original = analysis!!

        val json = TechnicalAnalysisCodec.toJson(original)
        assertTrue(json.isNotBlank())

        val decoded = TechnicalAnalysisCodec.fromJson(json)
        assertNotNull(decoded)
        val restored = decoded!!

        assertEquals(original.symbol, restored.symbol)
        assertEquals(original.category, restored.category)
        assertEquals(original.mode, restored.mode)
        assertEquals(original.lastPrice, restored.lastPrice, 1e-6)
        assertEquals(original.decision, restored.decision)
        assertEquals(original.totalScore, restored.totalScore)
        assertEquals(original.pillars.trend, restored.pillars.trend)
        assertEquals(original.indicators.rsi14, restored.indicators.rsi14, 1e-6)
        assertEquals(original.indicators.ema20, restored.indicators.ema20, 1e-6)
        assertEquals(original.indicators.candlestickPattern, restored.indicators.candlestickPattern)
        assertEquals(original.indicators.chartPattern, restored.indicators.chartPattern)
        assertEquals(original.levels.support, restored.levels.support, 1e-6)
        assertEquals(original.levels.resistance, restored.levels.resistance, 1e-6)
        assertEquals(original.tradingPlan.stopLoss, restored.tradingPlan.stopLoss, 1e-6)
        assertEquals(original.assetFearAndGreed.score, restored.assetFearAndGreed.score)
        assertEquals(original.report.cleanSummary, restored.report.cleanSummary)
        assertEquals(original.signals, restored.signals)

        assertEquals(
            original.candlestickForecast?.bullishProbabilityPct,
            restored.candlestickForecast?.bullishProbabilityPct
        )
        assertEquals(
            original.candlestickForecast?.ghostCandles?.size,
            restored.candlestickForecast?.ghostCandles?.size
        )
        assertEquals(
            original.candlestickForecast?.hmmRegime?.regime,
            restored.candlestickForecast?.hmmRegime?.regime
        )
        assertEquals(
            original.candlestickForecast?.timeSeriesEnsemble?.ensembleBullProb,
            restored.candlestickForecast?.timeSeriesEnsemble?.ensembleBullProb
        )
    }

    @Test
    fun `TechnicalAnalysisCodec safely handles invalid and non-finite inputs`() {
        assertNull(TechnicalAnalysisCodec.fromJson(""))
        assertNull(TechnicalAnalysisCodec.fromJson("{not valid json"))
        assertNull(TechnicalAnalysisCodec.fromJson("""{"symbol":""}"""))

        val candles = buildSyntheticCandles()
        val valid = TechnicalEngine.analyzeTechnicals("AAPL", candles)!!
        val withNaN = valid.copy(
            lastPrice = Double.NaN,
            priceChangePercent = Double.POSITIVE_INFINITY
        )
        val decoded = TechnicalAnalysisCodec.fromJson(TechnicalAnalysisCodec.toJson(withNaN))
        assertNotNull(decoded)
        assertTrue(decoded!!.lastPrice.isFinite())
        assertTrue(decoded.priceChangePercent.isFinite())
    }

    @Test
    fun `TechnicalAnalysisCacheRepository caches in L1 and Room L2 and invalidates on candle or sentiment change`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = TechnicalAnalysisCacheRepository(context)
        repo.clearAll()

        val candles = buildSyntheticCandles()
        val analysis = TechnicalEngine.analyzeTechnicals(
            symbol = "NVDA",
            candles = candles,
            mode = StrategyMode.TRADING,
            category = AssetCategory.US_STOCK,
            language = AppLanguage.ID,
            newsSentimentScore = 0.25
        )!!

        repo.put(
            tvSymbol = "NASDAQ:NVDA",
            mode = StrategyMode.TRADING,
            language = AppLanguage.ID,
            candles = candles,
            newsSentimentScore = 0.25,
            result = analysis,
            computedAtMillis = 1_750_000_000_000L
        )
        assertEquals(1, repo.countPersisted())

        // L1 hit with matching signature and long maxAgeMs
        val hit = repo.getCachedIfValid(
            tvSymbol = "NASDAQ:NVDA",
            mode = StrategyMode.TRADING,
            language = AppLanguage.ID,
            candles = candles,
            newsSentimentScore = 0.25,
            maxAgeMs = Long.MAX_VALUE / 2
        )
        assertNotNull(hit)
        assertEquals("NVDA", hit!!.second.symbol)
        assertEquals(analysis.totalScore, hit.second.totalScore)

        // Fresh repo instance skips L1 and reads directly from Room L2
        val freshRepo = TechnicalAnalysisCacheRepository(context)
        val l2Hit = freshRepo.getCachedIfValid(
            tvSymbol = "NASDAQ:NVDA",
            mode = StrategyMode.TRADING,
            language = AppLanguage.ID,
            candles = candles,
            newsSentimentScore = 0.25,
            maxAgeMs = Long.MAX_VALUE / 2
        )
        assertNotNull(l2Hit)
        assertEquals(analysis.indicators.rsi14, l2Hit!!.second.indicators.rsi14, 1e-6)

        // Changing last close price invalidates signature
        val updatedCandles = buildSyntheticCandles(lastCloseOverride = candles.last().close + 15.0)
        val missOnPrice = freshRepo.getCachedIfValid(
            tvSymbol = "NASDAQ:NVDA",
            mode = StrategyMode.TRADING,
            language = AppLanguage.ID,
            candles = updatedCandles,
            newsSentimentScore = 0.25,
            maxAgeMs = Long.MAX_VALUE / 2
        )
        assertNull(missOnPrice)

        // Changing news sentiment invalidates signature
        val missOnSentiment = freshRepo.getCachedIfValid(
            tvSymbol = "NASDAQ:NVDA",
            mode = StrategyMode.TRADING,
            language = AppLanguage.ID,
            candles = candles,
            newsSentimentScore = -0.80,
            maxAgeMs = Long.MAX_VALUE / 2
        )
        assertNull(missOnSentiment)

        // clearAll removes both L1 and L2 records
        freshRepo.clearAll()
        assertEquals(0, freshRepo.countPersisted())
        assertNull(
            freshRepo.getCachedIfValid(
                tvSymbol = "NASDAQ:NVDA",
                mode = StrategyMode.TRADING,
                language = AppLanguage.ID,
                candles = candles,
                newsSentimentScore = 0.25,
                maxAgeMs = Long.MAX_VALUE / 2
            )
        )
    }

    @Test
    fun `TradePulseDatabase MIGRATION_3_4 creates expected cached_technical_analyses table and indices`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_test_3_4.db"
        context.deleteDatabase(dbName)

        // Bootstrap an older v3 SQLite file manually, then run MIGRATION_3_4 and open Room at v4
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(3) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `local_portfolio_holdings` (
                                `id` TEXT NOT NULL PRIMARY KEY,
                                `userId` TEXT NOT NULL,
                                `symbol` TEXT NOT NULL,
                                `tvSymbol` TEXT NOT NULL,
                                `dataSymbol` TEXT NOT NULL,
                                `displayName` TEXT NOT NULL,
                                `exchange` TEXT NOT NULL,
                                `category` TEXT NOT NULL,
                                `quantity` REAL NOT NULL,
                                `averagePrice` REAL NOT NULL,
                                `notes` TEXT,
                                `updatedAtMillis` INTEGER NOT NULL
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            "CREATE INDEX IF NOT EXISTS `index_local_portfolio_holdings_userId` ON `local_portfolio_holdings` (`userId`)"
                        )
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `local_watchlist_items` (
                                `tvSymbol` TEXT NOT NULL PRIMARY KEY,
                                `symbol` TEXT NOT NULL,
                                `dataSymbol` TEXT NOT NULL,
                                `displayName` TEXT NOT NULL,
                                `exchange` TEXT NOT NULL,
                                `category` TEXT NOT NULL,
                                `updatedAtMillis` INTEGER NOT NULL
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `cached_market_snapshots` (
                                `tvSymbol` TEXT NOT NULL PRIMARY KEY,
                                `symbol` TEXT NOT NULL,
                                `dataSymbol` TEXT NOT NULL,
                                `binanceSymbol` TEXT,
                                `displayName` TEXT NOT NULL,
                                `exchange` TEXT NOT NULL,
                                `category` TEXT NOT NULL,
                                `benchmarkSymbol` TEXT NOT NULL,
                                `lastPrice` REAL NOT NULL,
                                `previousClose` REAL NOT NULL,
                                `changePercent` REAL NOT NULL,
                                `sparklineCsv` TEXT NOT NULL,
                                `dataSource` TEXT NOT NULL,
                                `lastUpdatedMillis` INTEGER NOT NULL
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `historical_candles` (
                                `tvSymbol` TEXT NOT NULL,
                                `timeframe` TEXT NOT NULL,
                                `timestampMillis` INTEGER NOT NULL,
                                `label` TEXT NOT NULL,
                                `open` REAL NOT NULL,
                                `high` REAL NOT NULL,
                                `low` REAL NOT NULL,
                                `close` REAL NOT NULL,
                                `volume` INTEGER NOT NULL,
                                PRIMARY KEY(`tvSymbol`, `timeframe`, `timestampMillis`)
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            "CREATE INDEX IF NOT EXISTS `index_historical_candles_tvSymbol_timeframe` ON `historical_candles` (`tvSymbol`, `timeframe`)"
                        )
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `ml_model_weights` (
                                `modelKey` TEXT NOT NULL PRIMARY KEY,
                                `featureWeightsCsv` TEXT NOT NULL,
                                `expertWeightsCsv` TEXT NOT NULL,
                                `totalUpdates` INTEGER NOT NULL,
                                `cumulativeBrierSum` REAL NOT NULL,
                                `evaluatedEpisodes` INTEGER NOT NULL,
                                `positiveFeedbackCount` INTEGER NOT NULL,
                                `negativeFeedbackCount` INTEGER NOT NULL,
                                `lastInternetSyncEpochMs` INTEGER NOT NULL,
                                `lastDailyLearnEpochMs` INTEGER NOT NULL,
                                `distilledKnowledgeSummary` TEXT NOT NULL,
                                `updatedAtMillis` INTEGER NOT NULL
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `ml_text_token_weights` (
                                `token` TEXT NOT NULL,
                                `label` TEXT NOT NULL,
                                `weight` REAL NOT NULL,
                                `hits` INTEGER NOT NULL,
                                `updatedAtMillis` INTEGER NOT NULL,
                                PRIMARY KEY(`token`, `label`)
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `ml_learning_episodes` (
                                `episodeId` TEXT NOT NULL PRIMARY KEY,
                                `sourceType` TEXT NOT NULL,
                                `targetSymbol` TEXT NOT NULL,
                                `intentLabel` TEXT NOT NULL,
                                `depthLabel` TEXT NOT NULL,
                                `queryText` TEXT NOT NULL,
                                `predictedBullishProb` REAL NOT NULL,
                                `entryPrice` REAL NOT NULL,
                                `featureVectorCsv` TEXT NOT NULL,
                                `userFeedbackScore` INTEGER NOT NULL,
                                `critiqueReason` TEXT,
                                `outcomeEvaluated` INTEGER NOT NULL,
                                `realizedReturnPct` REAL,
                                `brierError` REAL,
                                `createdAtMillis` INTEGER NOT NULL,
                                `updatedAtMillis` INTEGER NOT NULL
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            "CREATE INDEX IF NOT EXISTS `index_ml_learning_episodes_createdAtMillis` ON `ml_learning_episodes` (`createdAtMillis`)"
                        )
                        db.execSQL(
                            "CREATE INDEX IF NOT EXISTS `index_ml_learning_episodes_outcomeEvaluated` ON `ml_learning_episodes` (`outcomeEvaluated`)"
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        helper.writableDatabase.close()
        helper.close()

        // Now open with Room using MIGRATION_3_4 + MIGRATION_4_5 + MIGRATION_5_6 and NO fallbackToDestructiveMigration so Room validates exact schema!
        val migratedDb = Room.databaseBuilder(context, TradePulseDatabase::class.java, dbName)
            .addMigrations(
                TradePulseDatabase.MIGRATION_3_4,
                TradePulseDatabase.MIGRATION_4_5,
                TradePulseDatabase.MIGRATION_5_6,
                TradePulseDatabase.MIGRATION_6_7,
                TradePulseDatabase.MIGRATION_7_8
            )
            .allowMainThreadQueries()
            .build()

        try {
            runBlocking {
                assertEquals(0, migratedDb.technicalAnalysisCacheDao().count())
                assertEquals(0, migratedDb.userHoldingDao().getAllHoldings().size)
            }
        } finally {
            migratedDb.close()
            context.deleteDatabase(dbName)
        }
    }
}
