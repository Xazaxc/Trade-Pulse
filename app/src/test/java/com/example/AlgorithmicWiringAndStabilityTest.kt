package com.example

import com.example.data.AssetCategory
import com.example.data.GeminiAiService
import com.example.data.MarketAssetSnapshot
import com.example.data.MarketHeadline
import com.example.data.NewsSentiment
import com.example.data.NewsTopic
import com.example.data.ResolvedAsset
import com.example.domain.AdaptiveMlLearningEngine
import com.example.domain.Candle
import com.example.domain.ClassicalMlEnsemble
import com.example.domain.TradingViewScannerFundamentals
import com.example.domain.candlestick.CandlestickProjectionPipeline
import com.example.domain.candlestick.LiveCandlestickCalibrationEngine
import com.example.domain.candlestick.LiveSessionMode
import com.example.util.AppLanguage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

class AlgorithmicWiringAndStabilityTest {

    private val bbcaAsset = ResolvedAsset(
        symbol = "BBCA",
        tvSymbol = "IDX:BBCA",
        dataSymbol = "BBCA.JK",
        displayName = "Bank Central Asia",
        exchange = "IDX",
        category = AssetCategory.IDX_STOCK,
        benchmarkSymbol = "IDX:COMPOSITE"
    )

    private fun buildTrendCandles(
        count: Int = 50,
        startPrice: Double = 9_500.0,
        driftPerBar: Double = 22.0
    ): List<Candle> {
        var price = startPrice
        return List(count) { i ->
            val wave = sin(i * 0.42) * 14.0
            val open = price
            val close = max(100.0, price + driftPerBar + wave)
            val high = max(open, close) + 25.0
            val low = max(50.0, min(open, close) - 22.0)
            price = close
            Candle(
                timestampMillis = 1_760_000_000_000L + i * 86_400_000L,
                label = "D$i",
                open = open,
                high = high,
                low = low,
                close = close,
                volume = 45_000_000L + (i % 5) * 3_000_000L
            )
        }
    }

    @Before
    fun setUp() {
        AdaptiveMlLearningEngine.resetForTest()
        LiveCandlestickCalibrationEngine.clearOnlineMemoryForTests()
    }

    @After
    fun tearDown() {
        AdaptiveMlLearningEngine.resetForTest()
        LiveCandlestickCalibrationEngine.clearOnlineMemoryForTests()
    }

    @Test
    fun classicalMlEnsemble_canonicalModeIsOrderAndLearningInvariant_whileSnapshotRunsRealLstmAndTransformer() {
        val candles = buildTrendCandles(count = 48, startPrice = 9_200.0, driftPerBar = 28.0)
        val snapOrdered = MarketAssetSnapshot(
            asset = bbcaAsset,
            lastPrice = candles.last().close,
            previousClose = candles[candles.lastIndex - 1].close,
            changePercent = 1.6,
            sparklineCloses = candles.takeLast(8).map { it.close },
            dailyCandles = candles
        )
        val shuffledWithDup = (candles + candles.take(6)).reversed()
        val snapShuffled = snapOrdered.copy(dailyCandles = shuffledWithDup)

        val features = AdaptiveMlLearningEngine.buildMarketFeatureVector(
            kalmanVelPct = 1.9,
            hurstH = 0.64,
            ouZScore = -0.6,
            smartMoneyFlow = 0.55,
            vpinToxicity = 0.28,
            nlpPolarity = 0.45,
            hawkesIntensity = 0.55,
            rsi14 = 59.0,
            garchAnnVolPct = 19.0
        )

        val beforeTrain = AdaptiveMlLearningEngine.evaluateCanonicalSignal(
            rawScore = 62,
            features = features,
            maxAdjustmentPoints = 5,
            snapshot = snapOrdered
        )

        // Mutate online ML weights heavily via SGD + walk-forward
        repeat(15) {
            AdaptiveMlLearningEngine.updateMarketLogisticSgd(features, actualUpOutcome = 0.0, learningRate = 0.12)
        }

        // Canonical evaluation with shuffled/duplicated candles must remain 100% identical
        val afterTrainShuffled = AdaptiveMlLearningEngine.evaluateCanonicalSignal(
            rawScore = 62,
            features = features,
            maxAdjustmentPoints = 5,
            snapshot = snapShuffled
        )
        assertEquals(beforeTrain.calibratedScore, afterTrainShuffled.calibratedScore)
        assertEquals(beforeTrain.bullishProbPct, afterTrainShuffled.bullishProbPct)
        assertEquals(beforeTrain.falsePositiveRiskElevated, afterTrainShuffled.falsePositiveRiskElevated)

        // Verify snapshot path genuinely evaluates LSTM + Transformer (within strict bounds)
        val withSnapshot = ClassicalMlEnsemble.evaluate(features, snapshot = snapOrdered, useCanonicalWeights = true)
        val withoutSnapshot = ClassicalMlEnsemble.evaluate(features, snapshot = null, useCanonicalWeights = true)
        assertTrue(withSnapshot.lstmSequenceProbPct in 8..92)
        assertTrue(withSnapshot.transformerProbPct in 8..92)
        assertTrue(withSnapshot.blendedProbPct in 8..92)
        assertTrue(
            "Snapshot LSTM/Transformer branch should produce sequence-driven probabilities distinct from linear proxy",
            withSnapshot.lstmSequenceProbPct != withoutSnapshot.lstmSequenceProbPct ||
                withSnapshot.transformerProbPct != withoutSnapshot.transformerProbPct
        )
    }

    @Test
    fun explainMarketPrediction_matchesPlattCalibratedPredictMarketBullishProb() {
        val bullFeatures = AdaptiveMlLearningEngine.buildMarketFeatureVector(
            kalmanVelPct = 2.1,
            hurstH = 0.66,
            ouZScore = -0.8,
            smartMoneyFlow = 0.62,
            vpinToxicity = 0.25,
            nlpPolarity = 0.50,
            hawkesIntensity = 0.60,
            rsi14 = 57.0,
            garchAnnVolPct = 18.0
        )
        val bearFeatures = AdaptiveMlLearningEngine.buildMarketFeatureVector(
            kalmanVelPct = -2.2,
            hurstH = 0.65,
            ouZScore = 1.2,
            smartMoneyFlow = -0.58,
            vpinToxicity = 0.72,
            nlpPolarity = -0.55,
            hawkesIntensity = 0.65,
            rsi14 = 72.0,
            garchAnnVolPct = 46.0
        )

        // Train online SGD + Platt scaling so plattScaleA / plattBiasB move away from (1.0, 0.0)
        repeat(18) {
            AdaptiveMlLearningEngine.updateMarketLogisticSgd(bullFeatures, 1.0)
            AdaptiveMlLearningEngine.updateMarketLogisticSgd(bearFeatures, 0.0)
        }

        val predictedPct = (AdaptiveMlLearningEngine.predictMarketBullishProb(bullFeatures).coerceIn(0.08, 0.92) * 100.0)
            .roundToInt()
            .coerceIn(8, 92)
        val explained = AdaptiveMlLearningEngine.explainMarketPrediction(bullFeatures)
        assertTrue(
            "Explained bullish % (${explained.bullishProbPct}) must stay synchronized with Platt-calibrated prediction ($predictedPct)",
            abs(explained.bullishProbPct - predictedPct) <= 1
        )
    }

    @Test
    fun liveCandlestickCalibration_integratesRealMlEnsembleCleanlyWithinAntiOverconfidenceBounds() {
        val candles = buildTrendCandles(count = 55, startPrice = 9_400.0, driftPerBar = 18.0)
        val lastClose = candles.last().close
        val baseForecast = CandlestickProjectionPipeline.run(
            rawCandles = candles,
            support = lastClose - 180.0,
            resistance = lastClose + 180.0,
            decimals = 0,
            language = AppLanguage.ID
        )
        val news = listOf(
            MarketHeadline(
                id = "bbca-1",
                title = "Bank BCA catat kenaikan laba bersih dan kredit korporasi solid",
                url = "https://example.com/bbca",
                publishedTimeLabel = "15m",
                source = "Kontan",
                publishedEpochSec = 1_765_000_000L,
                sentiment = NewsSentiment.BULLISH,
                relatedSymbol = "BBCA",
                topic = NewsTopic.MARKET_ANALYSIS
            )
        )

        val upReport = LiveCandlestickCalibrationEngine.calibrateLiveProjection(
            symbol = "BBCA",
            rawCandles = candles,
            baseForecast = baseForecast,
            livePrice = lastClose + 120.0,
            sessionMode = LiveSessionMode.MARKET_OPEN_LIVE,
            language = AppLanguage.ID,
            assetNews = news,
            recordOnlineTelemetry = false
        )
        val downReport = LiveCandlestickCalibrationEngine.calibrateLiveProjection(
            symbol = "BBCA",
            rawCandles = candles,
            baseForecast = baseForecast,
            livePrice = lastClose - 140.0,
            sessionMode = LiveSessionMode.MARKET_OPEN_LIVE,
            language = AppLanguage.ID,
            assetNews = emptyList(),
            recordOnlineTelemetry = false
        )

        assertTrue(upReport.calibratedForecast.bullishProbabilityPct in 18..82)
        assertTrue(downReport.calibratedForecast.bullishProbabilityPct in 18..82)
        assertTrue(
            "Upward live tick + bullish news (${upReport.calibratedForecast.bullishProbabilityPct}%) must score higher than drop (${downReport.calibratedForecast.bullishProbabilityPct}%)",
            upReport.calibratedForecast.bullishProbabilityPct > downReport.calibratedForecast.bullishProbabilityPct
        )
    }

    @Test
    fun researchReport_usesForwardedTradingViewFundamentalsAndExpandedSymbolAliases() {
        val candles = buildTrendCandles(count = 40, startPrice = 9_600.0, driftPerBar = 15.0)
        val snap = MarketAssetSnapshot(
            asset = bbcaAsset,
            lastPrice = candles.last().close,
            previousClose = candles[candles.lastIndex - 1].close,
            changePercent = 1.2,
            sparklineCloses = candles.takeLast(6).map { it.close },
            dailyCandles = candles
        )
        val tv = TradingViewScannerFundamentals(
            tvSymbol = "IDX:BBCA",
            close = snap.lastPrice,
            changePct = 1.2,
            volume = 48_000_000.0,
            tvRatingScore = 0.65,
            rsi14 = 58.0,
            macd = 12.0,
            ema20 = snap.lastPrice * 0.99,
            ema50 = snap.lastPrice * 0.97,
            sma200 = snap.lastPrice * 0.94,
            peRatio = 19.8,
            pbRatio = 4.2,
            roePct = 21.4,
            dividendYieldPct = 3.1
        )

        val service = GeminiAiService()
        val report = service.generateAlgorithmicResearchReport(
            question = "Bagaimana prospek BBCA dan buatkan rumus valuasi?",
            liveMarketContext = "BBCA +1.20%",
            liveHeadlines = emptyList(),
            language = AppLanguage.ID,
            snapshots = mapOf(bbcaAsset.tvSymbol to snap),
            tvBySymbol = mapOf("BBCA" to tv)
        )
        assertTrue("Report must remain valid and non-empty", report.length >= 120)
        assertTrue("Report must still end cleanly on follow-up question", report.trim().endsWith("?"))

        // Expanded symbol alias quality check (e.g., "Bank Central Asia" or "BCA" without literal "BBCA")
        val aliasCheck = AdaptiveMlLearningEngine.validateResearchAnswerQuality(
            question = "Bagaimana prospek Bank Central Asia hari ini?",
            answer = "Bank Central Asia menjaga pertumbuhan kredit korporasi dengan rasio dana murah yang stabil di atas rata-rata industri perbankan. Apakah Anda ingin melihat level support dan resistance utamanya?",
            expectedSymbol = "BBCA",
            isFinanceScope = true
        )
        assertTrue("Expanded BBCA alias should pass quality validation cleanly: ${aliasCheck.issues}", aliasCheck.isValid)
    }

    @Test
    fun legacyGemmaPurge_removesOrphanedModelFilesWhilePreservingUserData() {
        val tempRoot = java.nio.file.Files.createTempDirectory("tp_gemma_purge_test").toFile()
        try {
            val datastoreDir = java.io.File(tempRoot, "datastore").apply { mkdirs() }
            val prefsFile = java.io.File(datastoreDir, "app_prefs.preferences_pb").apply { writeText("keep-prefs") }
            val archivesDir = java.io.File(tempRoot, "cache_archives").apply { mkdirs() }
            val archiveFile = java.io.File(archivesDir, "archive.json.gz").apply { writeText("keep-archive") }

            val legacyModel = java.io.File(tempRoot, "gemma-3n-e2b-it-int4.litertlm").apply { writeBytes(ByteArray(4096)) }
            val legacyDir = java.io.File(tempRoot, "llm_models").apply { mkdirs() }
            val legacyTask = java.io.File(legacyDir, "model.task").apply { writeBytes(ByteArray(2048)) }

            val reclaimed = com.example.data.local.AppTelemetryStore.purgeLegacyGemmaInDirectory(tempRoot)
            assertTrue("Expected >= 6144 bytes reclaimed, got $reclaimed", reclaimed >= 6144L)
            assertTrue("Legacy .litertlm file must be removed", !legacyModel.exists())
            assertTrue("Legacy llm_models directory must be removed", !legacyDir.exists() && !legacyTask.exists())
            assertTrue("Protected datastore preferences must remain intact", prefsFile.exists())
            assertTrue("Protected cache_archives must remain intact", archiveFile.exists())
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun tradingPlanInvariants_holdStrictlyAcrossExtremeRegimesAndModes() {
        val scenarios = listOf(
            "uptrend" to buildTrendCandles(count = 65, startPrice = 100.0, driftPerBar = 1.8),
            "downtrend" to buildTrendCandles(count = 65, startPrice = 240.0, driftPerBar = -2.1),
            "flat" to buildTrendCandles(count = 65, startPrice = 135.0, driftPerBar = 0.0),
            // Deep drop then sharp overbought bounce (stress-tests resistance vs fibExt1618 & entry bounds)
            "drop_then_spike" to (buildTrendCandles(count = 50, startPrice = 300.0, driftPerBar = -2.6) +
                buildTrendCandles(count = 15, startPrice = 175.0, driftPerBar = 4.2))
        )
        for ((name, candles) in scenarios) {
            for (mode in listOf(com.example.domain.StrategyMode.TRADING, com.example.domain.StrategyMode.INVESTING)) {
                val res = com.example.domain.TechnicalEngine.analyzeTechnicals(
                    symbol = "NVDA",
                    candles = candles,
                    mode = mode,
                    category = AssetCategory.US_STOCK,
                    language = AppLanguage.ID
                )!!
                val p = res.tradingPlan
                assertTrue("[$name/$mode] stopLoss (${p.stopLoss}) must be < entryLow (${p.entryLow})", p.stopLoss < p.entryLow)
                assertTrue("[$name/$mode] entryLow (${p.entryLow}) must be <= entryHigh (${p.entryHigh})", p.entryLow <= p.entryHigh)
                assertTrue("[$name/$mode] tp1 (${p.tp1}) must be > entryHigh (${p.entryHigh})", p.tp1 > p.entryHigh)
                assertTrue("[$name/$mode] tp2 (${p.tp2}) must be > tp1 (${p.tp1})", p.tp2 > p.tp1)
                assertTrue("[$name/$mode] dcaZoneLow (${p.dcaZoneLow}) must be <= dcaZoneHigh (${p.dcaZoneHigh})", p.dcaZoneLow <= p.dcaZoneHigh)
                assertTrue("[$name/$mode] rrr (${p.rrr}) must be positive", p.rrr > 0.0)
            }
        }
    }

    @Test
    fun validateQualityGate_acceptsDeclarativeSummariesWithoutFalseBlunderWhenFollowUpNotRequired() {
        val declarativeSummary =
            "Saham NVDA bertahan di atas EMA 20 dengan momentum beli solid di tengah rotasi sektor semikonduktor global. Disiplin risiko tetap diarahkan pada area support dinamis."
        val summaryCheck = AdaptiveMlLearningEngine.validateResearchAnswerQuality(
            answer = declarativeSummary,
            question = "Synthesis for NVDA",
            expectedSymbol = "NVDA",
            isFinanceScope = true,
            requireFollowUpQuestion = false
        )
        assertTrue(
            "Declarative synthesis without '?' must pass when requireFollowUpQuestion=false: ${summaryCheck.issues}",
            summaryCheck.isValid
        )

        val qaCheck = AdaptiveMlLearningEngine.validateResearchAnswerQuality(
            answer = declarativeSummary,
            question = "Bagaimana prospek NVDA hari ini?",
            expectedSymbol = "NVDA",
            isFinanceScope = true,
            requireFollowUpQuestion = true
        )
        assertTrue(
            "Interactive Q&A check must still flag missing follow-up question when requireFollowUpQuestion=true",
            !qaCheck.isValid && qaCheck.issues.contains("missing_followup_question")
        )
    }

    @Test
    fun deduplicatedSentimentReport_producesBoundedScoresAndCleanSummary() {
        val spxAsset = ResolvedAsset(
            symbol = "SPX",
            tvSymbol = "SP:SPX",
            dataSymbol = "^GSPC",
            displayName = "S&P 500",
            exchange = "INDEX",
            category = AssetCategory.INDEX,
            benchmarkSymbol = "SP:SPX"
        )
        val spxCandles = buildTrendCandles(count = 40, startPrice = 5_600.0, driftPerBar = 6.5)
        val spxSnap = MarketAssetSnapshot(
            asset = spxAsset,
            lastPrice = spxCandles.last().close,
            previousClose = spxCandles[spxCandles.lastIndex - 1].close,
            changePercent = 0.85,
            sparklineCloses = spxCandles.takeLast(6).map { it.close },
            dailyCandles = spxCandles
        )
        val service = GeminiAiService()
        val report = service.generateAlgorithmicSentimentReport(
            headlines = emptyList(),
            indexSnapshots = listOf(spxAsset to spxSnap),
            language = AppLanguage.ID,
            allSnapshots = mapOf(spxAsset.tvSymbol to spxSnap)
        )
        assertTrue("Overall score must stay bounded 8..94, got ${report.overallScore}", report.overallScore in 8..94)
        assertTrue("Summary must be readable and non-blank", report.summary.length >= 25)
    }
}
