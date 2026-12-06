package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import com.example.data.AssetCategory
import com.example.data.GeminiAiService
import com.example.data.MarketAssetSnapshot
import com.example.data.MarketDataRepository
import com.example.data.MarketHeadline
import com.example.data.NewsSentiment
import com.example.data.NewsTopic
import com.example.data.ResolvedAsset
import com.example.domain.AutonomousLearningBrainEngine
import com.example.domain.AutonomousQuantSwarmEngine
import com.example.domain.Candle
import com.example.util.AppLanguage
import com.example.worker.AutonomousLmTrainingScheduler
import com.example.worker.BackgroundBatteryMode
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AutonomousLearningAndBiweeklyWorkerTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        val config = Configuration.Builder().build()
        WorkManagerTestInitHelper.initializeTestWorkManager(context, config)
        context.getSharedPreferences("tradepulse_autonomous_lm_schedule", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        AutonomousLearningBrainEngine.latestPortfolioPlan = null
        AutonomousLearningBrainEngine.latestUsdIdrRate = 16_300.0
    }

    @After
    fun tearDown() {
        AutonomousLearningBrainEngine.latestPortfolioPlan = null
    }

    private fun buildBbcaSnapshot(candles: List<Candle>): MarketAssetSnapshot {
        val asset = ResolvedAsset(
            symbol = "BBCA",
            tvSymbol = "IDX:BBCA",
            dataSymbol = "BBCA.JK",
            displayName = "Bank Central Asia Tbk",
            exchange = "IDX",
            category = AssetCategory.IDX_STOCK,
            benchmarkSymbol = "^JKSE"
        )
        val last = candles.maxByOrNull { it.timestampMillis }?.close ?: 9_200.0
        val prev = candles.sortedBy { it.timestampMillis }.dropLast(1).lastOrNull()?.close ?: 9_150.0
        return MarketAssetSnapshot(
            asset = asset,
            lastPrice = last,
            previousClose = prev,
            changePercent = ((last - prev) / prev) * 100.0,
            sparklineCloses = candles.takeLast(20).map { it.close },
            dailyCandles = candles,
            lastUpdatedMillis = 1_765_000_000_000L,
            dataSource = "TRADINGVIEW"
        )
    }

    private fun buildSyntheticCandles(count: Int = 45, startPrice: Double = 8_800.0): List<Candle> {
        return List(count) { i ->
            val drift = i * 9.5 + kotlin.math.sin(i * 0.45) * 85.0
            val close = startPrice + drift
            val open = close - 20.0 + (i % 3) * 15.0
            val high = maxOf(open, close) + 45.0
            val low = minOf(open, close) - 40.0
            Candle(
                timestampMillis = 1_760_000_000_000L + i * 86_400_000L,
                label = "D$i",
                open = open,
                high = high,
                low = low,
                close = close,
                volume = 48_000_000L + (i % 5) * 6_500_000L
            )
        }
    }

    @Test
    fun evolvedFormulaIsValidAndDeterministicAcrossShuffledAndDuplicatedCandles() {
        val orderedCandles = buildSyntheticCandles(count = 48, startPrice = 8_900.0)
        val shuffledWithDups = (orderedCandles.reversed() + orderedCandles.take(6))

        val snapA = buildBbcaSnapshot(orderedCandles)
        val snapB = buildBbcaSnapshot(shuffledWithDups)
        val snapsA = mapOf(snapA.asset.tvSymbol to snapA)
        val snapsB = mapOf(snapB.asset.tvSymbol to snapB)

        val swarmA = AutonomousQuantSwarmEngine.evaluateSwarm("BBCA", snapsA, emptyList(), language = AppLanguage.ID)
        val swarmB = AutonomousQuantSwarmEngine.evaluateSwarm("BBCA", snapsB, emptyList(), language = AppLanguage.ID)

        val algoA = AutonomousLearningBrainEngine.evolveCustomAlgorithmForAsset("BBCA", snapA, swarmA, null)
        val algoB = AutonomousLearningBrainEngine.evolveCustomAlgorithmForAsset("BBCA", snapB, swarmB, null)

        assertTrue("Formula name must mention symbol", algoA.formulaName.contains("BBCA"))
        assertTrue("Equation must not be blank", algoA.mathematicalEquation.isNotBlank())
        assertTrue("Win rate must be bounded 52..89, got ${algoA.walkForwardWinRatePct}", algoA.walkForwardWinRatePct in 52..89)
        assertTrue("Profit factor must be >= 1.12", algoA.profitFactor >= 1.12)
        assertTrue("SL < Entry < TP1 < TP2", algoA.stopLossPrice < algoA.entryPrice && algoA.entryPrice < algoA.takeProfit1 && algoA.takeProfit1 < algoA.takeProfit2)

        // Track-1 parity: identical outputs despite shuffled & duplicated candles
        assertEquals(algoA.formulaName, algoB.formulaName)
        assertEquals(algoA.mathematicalEquation, algoB.mathematicalEquation)
        assertEquals(algoA.walkForwardWinRatePct, algoB.walkForwardWinRatePct)
        assertEquals(algoA.profitFactor, algoB.profitFactor, 1e-6)
        assertEquals(algoA.entryPrice, algoB.entryPrice, 1e-6)
        assertEquals(algoA.stopLossPrice, algoB.stopLossPrice, 1e-6)
        assertEquals(algoA.takeProfit1, algoB.takeProfit1, 1e-6)
    }

    @Test
    fun capitalAndIdxLotAndAverageDownMathComputesAccurately() {
        val bbcaAsset = ResolvedAsset(
            symbol = "BBCA",
            tvSymbol = "IDX:BBCA",
            dataSymbol = "BBCA.JK",
            displayName = "Bank Central Asia Tbk",
            exchange = "IDX",
            category = AssetCategory.IDX_STOCK,
            benchmarkSymbol = "^JKSE"
        )

        val dcaSection = AutonomousLearningBrainEngine.buildPortfolioAndCapitalMathSection(
            question = "Modal 10 juta beli BBCA dapat berapa lot?",
            targetAsset = bbcaAsset,
            livePrice = 9_200.0,
            language = AppLanguage.ID
        )
        assertTrue("Must compute 3-tranche plan: $dcaSection", dcaSection.contains("Tahap 1 (40%)"))
        assertTrue("10jt / (9200 * 100) = 10 Lot: $dcaSection", dcaSection.contains("10 Lot"))
        assertTrue("40% tranche = 4jt -> 4 Lot: $dcaSection", dcaSection.contains("4 Lot"))

        val avgDownSection = AutonomousLearningBrainEngine.buildPortfolioAndCapitalMathSection(
            question = "Nyangkut 20 lot BBCA di harga 9800 gimana average down?",
            targetAsset = bbcaAsset,
            livePrice = 9_000.0,
            language = AppLanguage.ID
        )
        assertTrue("Must detect floating loss: $avgDownSection", avgDownSection.contains("Floating Loss"))
        assertTrue("Must suggest average down with 10 lots: $avgDownSection", avgDownSection.contains("Menambah 10 Lot"))
    }

    @Test
    fun geminiAiServiceWeavesCapitalMathAndEvolvedFormulaBeforeFollowUpQuestion() {
        val candles = buildSyntheticCandles(count = 40, startPrice = 8_900.0)
        val bbcaSnap = buildBbcaSnapshot(candles).copy(lastPrice = 9_200.0)
        val snapshots = mapOf(bbcaSnap.asset.tvSymbol to bbcaSnap)
        val headlines = listOf(
            MarketHeadline(
                id = "h1",
                title = "BBCA catat pertumbuhan kredit kuat dan likuiditas solid di kuartal ini",
                url = "https://example.com/bbca",
                publishedTimeLabel = "1h",
                source = "Market News",
                publishedEpochSec = 1_765_000_000L,
                sentiment = NewsSentiment.BULLISH,
                relatedSymbol = "BBCA",
                topic = NewsTopic.MARKET_ANALYSIS
            )
        )
        val service = GeminiAiService()

        val lotAnswer = service.generateAlgorithmicResearchReport(
            question = "Modal 10 juta beli BBCA dapat berapa lot dan bagaimana strateginya?",
            liveMarketContext = "BBCA @ 9200",
            liveHeadlines = headlines,
            language = AppLanguage.ID,
            snapshots = snapshots
        )
        assertTrue("Research answer must include 10 Lot IDX math: $lotAnswer", lotAnswer.contains("10 Lot"))
        assertFalse("Must never leak raw ML jargon in normal finance Q&A", lotAnswer.contains("Machine Learning", ignoreCase = true))

        val formulaAnswer = service.generateAlgorithmicResearchReport(
            question = "Buatkan rumus algoritma sendiri yang akurat untuk BBCA",
            liveMarketContext = "BBCA @ 9200",
            liveHeadlines = headlines,
            language = AppLanguage.ID,
            snapshots = snapshots
        )
        assertTrue("Research answer must include walk-forward evolved formula: $formulaAnswer", formulaAnswer.contains("AutoAlgo-BBCA"))
        val nonBlankLines = formulaAnswer.lines().filter { it.isNotBlank() }
        val lastLine = nonBlankLines.lastOrNull().orEmpty().trim()
        assertTrue("If a follow-up question exists, it should remain at the end or cleanly formatted: $lastLine", !lastLine.startsWith("• Persamaan:"))
    }

    @Test
    fun biweeklySchedulerRegisters14DayPeriodicWorkAndHandlesOverdueCatchUp() {
        AutonomousLmTrainingScheduler.scheduleBiweeklySelfLearning(context)

        val workInfos = WorkManager.getInstance(context)
            .getWorkInfosForUniqueWork(AutonomousLmTrainingScheduler.UNIQUE_PERIODIC_WORK_NAME)
            .get()
        assertEquals("Biweekly periodic worker must be registered uniquely", 1, workInfos.size)
        assertEquals(WorkInfo.State.ENQUEUED, workInfos.first().state)

        val baseTimeMs = 1_760_000_000_000L
        // Before any cycle completes, catch-up is not considered overdue
        assertFalse(AutonomousLmTrainingScheduler.enqueueCatchUpIfOverdue(context, nowMs = baseTimeMs))

        AutonomousLmTrainingScheduler.recordCycleCompleted(
            context = context,
            summaryId = "Belajar mandiri selesai: 10 aset",
            summaryEn = "Autonomous study complete: 10 assets",
            completedAtMillis = baseTimeMs
        )

        val status = AutonomousLmTrainingScheduler.readScheduleStatus(context, nowMs = baseTimeMs + 1_000L)
        assertEquals(14, status.intervalDays)
        assertEquals(1, status.cyclesCompleted)
        assertEquals(baseTimeMs, status.lastTrainedEpochMs)
        assertEquals(baseTimeMs + TimeUnit.DAYS.toMillis(14L), status.nextScheduledEpochMs)
        assertEquals("Belajar mandiri selesai: 10 aset", status.lastSummaryId)

        // 7 days later -> not overdue yet
        val sevenDaysLater = baseTimeMs + TimeUnit.DAYS.toMillis(7L)
        assertFalse(AutonomousLmTrainingScheduler.enqueueCatchUpIfOverdue(context, nowMs = sevenDaysLater))

        // 15 days later -> overdue -> enqueues catch-up job
        val fifteenDaysLater = baseTimeMs + TimeUnit.DAYS.toMillis(15L)
        assertTrue(AutonomousLmTrainingScheduler.enqueueCatchUpIfOverdue(context, nowMs = fifteenDaysLater))

        val catchUpInfos = WorkManager.getInstance(context)
            .getWorkInfosForUniqueWork(AutonomousLmTrainingScheduler.UNIQUE_CATCHUP_WORK_NAME)
            .get()
        assertEquals("Overdue catch-up worker must be enqueued", 1, catchUpInfos.size)
    }

    @Test
    fun backgroundSchedulerRegistersChargingDeepWorkAndTriggersTwoHourCatchUp() {
        AutonomousLmTrainingScheduler.scheduleContinuousBackgroundLearning(context)
        AutonomousLmTrainingScheduler.scheduleChargingDeepLearning(context)

        val bgInfos = WorkManager.getInstance(context)
            .getWorkInfosForUniqueWork(AutonomousLmTrainingScheduler.UNIQUE_CONTINUOUS_BG_WORK_NAME)
            .get()
        assertEquals(1, bgInfos.size)
        assertEquals(WorkInfo.State.ENQUEUED, bgInfos.first().state)

        val chargeInfos = WorkManager.getInstance(context)
            .getWorkInfosForUniqueWork(AutonomousLmTrainingScheduler.UNIQUE_CHARGING_DEEP_WORK_NAME)
            .get()
        assertEquals("Charging deep study worker must be registered uniquely", 1, chargeInfos.size)
        assertEquals(WorkInfo.State.ENQUEUED, chargeInfos.first().state)

        val t0 = 1_760_100_000_000L
        AutonomousLmTrainingScheduler.recordCycleCompleted(
            context = context,
            summaryId = "Belajar Eco selesai",
            summaryEn = "Eco study complete",
            completedAtMillis = t0,
            batteryMode = BackgroundBatteryMode.ECO_POWER_SAVER
        )

        val healthSoon = AutonomousLmTrainingScheduler.readBackgroundLearningHealth(context, nowMs = t0 + TimeUnit.MINUTES.toMillis(30))
        assertEquals(BackgroundBatteryMode.ECO_POWER_SAVER, healthSoon.schedule.lastBatteryMode)
        assertFalse(AutonomousLmTrainingScheduler.enqueueBackgroundCatchUpIfNeeded(context, nowMs = t0 + TimeUnit.MINUTES.toMillis(30)))

        assertTrue(AutonomousLmTrainingScheduler.enqueueBackgroundCatchUpIfNeeded(context, nowMs = t0 + TimeUnit.HOURS.toMillis(2)))
        val catchUp = WorkManager.getInstance(context)
            .getWorkInfosForUniqueWork(AutonomousLmTrainingScheduler.UNIQUE_BG_CATCHUP_WORK_NAME)
            .get()
        assertEquals("2-hour overdue background catch-up must enqueue", 1, catchUp.size)
    }

    @Test
    fun marketDataRepositoryPersistsCurriculumSnapshotsAndDailyCandlesToRoom() = runBlocking {
        val baseTs = 1_760_000_000_000L
        val candles = (0 until 45).map { idx ->
            val close = 9_500.0 + idx * 18.0
            Candle(
                timestampMillis = baseTs + idx * 86_400_000L,
                label = "D$idx",
                open = close - 12.0,
                high = close + 25.0,
                low = close - 20.0,
                close = close,
                volume = 12_000_000L + idx * 100_000L
            )
        }
        val snapshot = buildBbcaSnapshot(candles)
        val repo = MarketDataRepository(context, GeminiAiService())
        repo.persistSnapshotsWithDailyHistory(listOf(snapshot))

        val loaded = repo.loadCachedSnapshots()
        val persisted = loaded[snapshot.asset.tvSymbol]
        assertTrue("Persisted curriculum snapshot must exist in Room", persisted != null)
        assertEquals(45, persisted!!.dailyCandles.size)
        assertEquals(snapshot.lastPrice, persisted.lastPrice, 0.01)
    }
}
