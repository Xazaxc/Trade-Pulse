package com.example

import com.example.data.GeminiAiService
import com.example.data.MarketAssetSnapshot
import com.example.data.MarketHeadline
import com.example.data.NewsSentiment
import com.example.data.NewsTopic
import com.example.data.SymbolResolver
import com.example.domain.AdaptiveMlLearningEngine
import com.example.domain.AlgorithmicNlgWriter
import com.example.domain.AnalysisTaskType
import com.example.domain.AutonomousQuantSwarmEngine
import com.example.domain.Candle
import com.example.domain.MetaAlgorithmEngine
import com.example.domain.MlFeedbackCritique
import com.example.domain.StrategyMode
import com.example.util.AppLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import kotlin.math.sin

class AdaptiveMlLearningEngineTest {

    @Before
    fun setUp() {
        AdaptiveMlLearningEngine.resetForTest()
    }

    private fun sampleCandles(base: Double = 100.0, count: Int = 40): List<Candle> {
        return List(count) { i ->
            val close = (base + i * 0.4 + sin(i * 0.5) * 1.1).coerceAtLeast(1.0)
            Candle(
                timestampMillis = 1_760_000_000_000L + i * 86_400_000L,
                label = "D$i",
                open = close * 0.996,
                high = close * 1.012,
                low = close * 0.988,
                close = close,
                volume = 1_200_000L + i * 15_000L
            )
        }
    }

    private fun sampleSnapshots(): Map<String, MarketAssetSnapshot> {
        val nvda = SymbolResolver.POPULAR_ASSETS_INDEX.first { it.symbol == "NVDA" }
        val spx = SymbolResolver.POPULAR_ASSETS_INDEX.first { it.symbol == "SPX" }
        val gold = SymbolResolver.POPULAR_ASSETS_INDEX.first { it.symbol == "XAUUSD" }
        return mapOf(
            nvda.tvSymbol to MarketAssetSnapshot(nvda, 145.0, 141.0, 2.84, listOf(141.0, 143.0, 145.0), sampleCandles(135.0)),
            spx.tvSymbol to MarketAssetSnapshot(spx, 5950.0, 5920.0, 0.51, listOf(5920.0, 5935.0, 5950.0), sampleCandles(5850.0)),
            gold.tvSymbol to MarketAssetSnapshot(gold, 2690.0, 2675.0, 0.56, listOf(2675.0, 2682.0, 2690.0), sampleCandles(2620.0))
        )
    }

    @Test
    fun onlineLogisticSgdAndBanditWeightsUpdateAndPersistAcrossHydration() {
        val features = AdaptiveMlLearningEngine.buildMarketFeatureVector(
            kalmanVelPct = 1.4,
            hurstH = 0.62,
            ouZScore = -0.8,
            smartMoneyFlow = 0.75,
            vpinToxicity = 0.25,
            nlpPolarity = 0.6,
            hawkesIntensity = 0.7,
            rsi14 = 61.0,
            garchAnnVolPct = 21.0
        )

        val initialProb = AdaptiveMlLearningEngine.predictMarketBullishProb(features)
        repeat(4) {
            AdaptiveMlLearningEngine.updateMarketLogisticSgd(features, actualUpOutcome = 1.0)
        }
        val boostedProb = AdaptiveMlLearningEngine.predictMarketBullishProb(features)
        assertTrue(boostedProb > initialProb)

        val initialVpinWeight = AdaptiveMlLearningEngine.getExpertWeight("MICRO_VPIN")
        AdaptiveMlLearningEngine.updateExpertBanditWeights(
            expertProbs = mapOf("MICRO_VPIN" to 0.90, "HURST_FRACTAL" to 0.10),
            realizedOutcome = 1.0
        )
        assertTrue(AdaptiveMlLearningEngine.getExpertWeight("MICRO_VPIN") > initialVpinWeight)
        assertTrue(AdaptiveMlLearningEngine.getExpertWeight("HURST_FRACTAL") < 1.0)

        val fCsv = AdaptiveMlLearningEngine.exportFeatureWeightsCsv()
        val eCsv = AdaptiveMlLearningEngine.exportExpertWeightsCsv()
        val snapBeforeReset = AdaptiveMlLearningEngine.getCalibrationSnapshot()
        assertEquals(4, snapBeforeReset.totalUpdates)

        AdaptiveMlLearningEngine.resetForTest()
        assertEquals(0, AdaptiveMlLearningEngine.getCalibrationSnapshot().totalUpdates)

        AdaptiveMlLearningEngine.hydrateFromStorage(
            featureWeightsCsv = fCsv,
            expertWeightsCsv = eCsv,
            tokenWeightList = emptyList(),
            storedTotalUpdates = snapBeforeReset.totalUpdates,
            storedBrierSum = 0.25,
            storedEvaluatedEpisodes = snapBeforeReset.evaluatedEpisodes,
            storedPositiveCount = 0,
            storedNegativeCount = 0,
            storedSyncMs = 1_000L,
            storedDailyMs = 2_000L,
            storedSummary = "Calibrated"
        )
        assertEquals(4, AdaptiveMlLearningEngine.getCalibrationSnapshot().totalUpdates)
        assertTrue(AdaptiveMlLearningEngine.getExpertWeight("MICRO_VPIN") > initialVpinWeight)
    }

    @Test
    fun feedbackTrainingAdaptsDepthRecommendationAndTextClassifier() {
        val query = "Analisis NVDA hari ini lengkap"
        AdaptiveMlLearningEngine.applyUserFeedbackUpdate(
            query = query,
            predictedIntent = "SINGLE_ASSET",
            chosenDepth = "DEEP",
            isHelpful = false,
            critiqueCode = MlFeedbackCritique.TOO_LONG.code
        )
        val predAfterTooLong = AdaptiveMlLearningEngine.predictIntentAndDepth(query)
        assertEquals("SHORT_DIRECT", predAfterTooLong.predictedDepth)

        val nextDepth = AdaptiveMlLearningEngine.recommendDepthAfterCritique(
            currentDepth = AlgorithmicNlgWriter.ResponseDepthProfile.BALANCED,
            critiqueCode = MlFeedbackCritique.NEED_DETAIL.code
        )
        assertEquals(AlgorithmicNlgWriter.ResponseDepthProfile.DEEP, nextDepth)
    }

    @Test
    fun newsSummaryAndSwarmConsensusContainCleanPlainTextWithoutNodeOrStageNumbering() {
        val snapshots = sampleSnapshots()
        val headline = MarketHeadline(
            id = "nvda_news_1",
            title = "NVIDIA accelerates AI data center deliveries on hyperscaler orders",
            source = "Reuters",
            publishedTimeLabel = "25m ago",
            sentiment = NewsSentiment.BULLISH,
            topic = NewsTopic.TECH_TRENDS,
            url = "https://example.com/nvda-ai",
            excerpt = "Cloud providers expanded Blackwell GPU cluster purchases this quarter.",
            relatedSymbol = "NVDA"
        )

        val pipeline = MetaAlgorithmEngine.runPipeline(
            rawQuery = "Ringkas berita NVDA ini",
            taskType = AnalysisTaskType.LIVE_TOPIC_RESEARCH,
            headlines = listOf(headline),
            snapshots = snapshots,
            language = AppLanguage.ID,
            targetAssetSymbol = "NVDA"
        )

        val swarm = AutonomousQuantSwarmEngine.evaluateSwarm(
            targetSymbol = "NVDA",
            snapshots = snapshots,
            headlines = listOf(headline),
            kalmanStates = pipeline.kalmanStates,
            baseBullishPosteriorPct = pipeline.bayesianBullishPosteriorPct,
            language = AppLanguage.ID
        )
        val badge = AutonomousQuantSwarmEngine.engineBadge(AppLanguage.ID)
        assertFalse(badge.contains("Node-"))
        assertFalse(swarm.consensusHeadlineId.contains("Tahap "))
        assertFalse(swarm.dialogueNarrativeId.contains("Node-"))
        assertFalse(swarm.dialogueNarrativeId.contains("Tahap "))

        val service = GeminiAiService()
        val report = service.generateAlgorithmicResearchReport(
            question = "Ringkas inti berita ini dan dampaknya ke NVDA",
            liveMarketContext = "NVDA 145.00 (+2.84%)",
            liveHeadlines = listOf(headline),
            language = AppLanguage.ID,
            snapshots = snapshots,
            focusedHeadline = headline
        )
        assertTrue(report.contains("NVDA"))
        assertTrue(report.contains("?"))
        assertFalse(report.contains("Node-"))
        assertFalse(report.contains("Tahap "))
        assertFalse(report.contains("21-Algoritma"))
        assertFalse(report.contains("**"))
        assertFalse(report.contains("Machine Learning", ignoreCase = true))
        assertFalse(report.contains("& ML"))
        assertFalse(report.contains("ML Online"))
    }

    @Test
    fun learnedFeatureAttributionsAndCritiqueRestructuringAdaptAnswersWithoutOvertMlJargon() {
        val snapshots = sampleSnapshots()
        val features = AdaptiveMlLearningEngine.buildMarketFeatureVector(
            kalmanVelPct = 1.6,
            hurstH = 0.64,
            ouZScore = -0.6,
            smartMoneyFlow = 0.8,
            vpinToxicity = 0.22,
            nlpPolarity = 0.55,
            hawkesIntensity = 0.75,
            rsi14 = 62.0,
            garchAnnVolPct = 42.0
        )
        val explanation = AdaptiveMlLearningEngine.explainMarketPrediction(features)
        assertTrue(explanation.bullishProbPct in 55..92)
        assertTrue(explanation.topPositiveDrivers.isNotEmpty())
        assertTrue(explanation.primarySignalSentenceId.isNotBlank())
        assertFalse(explanation.primarySignalSentenceId.contains("Machine Learning", ignoreCase = true))
        assertFalse(explanation.primarySignalSentenceId.contains(" ML"))

        val badgeText = AdaptiveMlLearningEngine.formatCompactStatusBadge(AppLanguage.ID)
        assertFalse(badgeText.contains("ML", ignoreCase = true))
        assertTrue(badgeText.contains("Kalibrasi"))

        val service = GeminiAiService()
        val shortReport = service.generateAlgorithmicResearchReport(
            question = "Analisis saham NVDA hari ini",
            liveMarketContext = "NVDA 145.00 (+2.84%)",
            liveHeadlines = emptyList(),
            language = AppLanguage.ID,
            snapshots = snapshots,
            depthOverride = AlgorithmicNlgWriter.ResponseDepthProfile.SHORT_DIRECT,
            critiqueCode = MlFeedbackCritique.TOO_LONG.code
        )
        val actionableReport = service.generateAlgorithmicResearchReport(
            question = "Analisis saham NVDA hari ini",
            liveMarketContext = "NVDA 145.00 (+2.84%)",
            liveHeadlines = emptyList(),
            language = AppLanguage.ID,
            snapshots = snapshots,
            depthOverride = AlgorithmicNlgWriter.ResponseDepthProfile.BALANCED,
            critiqueCode = MlFeedbackCritique.NEED_ACTIONABLE.code
        )
        val customNoteReport = service.generateAlgorithmicResearchReport(
            question = "Analisis saham NVDA hari ini",
            liveMarketContext = "NVDA 145.00 (+2.84%)",
            liveHeadlines = emptyList(),
            language = AppLanguage.ID,
            snapshots = snapshots,
            critiqueCode = MlFeedbackCritique.WRONG_FOCUS.code,
            customNote = "bandingkan risikonya dengan emas XAUUSD"
        )

        assertTrue(shortReport.contains("Inti Singkat"))
        assertTrue(shortReport.length < actionableReport.length)
        assertTrue(actionableReport.contains("Zona Beli Bertahap") && actionableReport.contains("TP1"))
        assertTrue(customNoteReport.contains("emas XAUUSD", ignoreCase = true))

        listOf(shortReport, actionableReport, customNoteReport).forEach { r ->
            assertFalse("Should not shout Machine Learning: $r", r.contains("Machine Learning", ignoreCase = true))
            assertFalse("Should not shout & ML: $r", r.contains("& ML"))
            assertFalse("Should not leak markdown: $r", r.contains("**"))
            assertTrue("Should include follow-up question: $r", r.contains("?"))
        }
    }

    @Test
    fun falsePositiveTrainingTightensBullishThresholdAndPreventsRunawayWeights() {
        val bullishTrapFeatures = AdaptiveMlLearningEngine.buildMarketFeatureVector(
            kalmanVelPct = 1.8,
            hurstH = 0.65,
            ouZScore = -0.5,
            smartMoneyFlow = 0.72,
            vpinToxicity = 0.20,
            nlpPolarity = 0.60,
            hawkesIntensity = 0.75,
            rsi14 = 64.0,
            garchAnnVolPct = 20.0
        )

        val initialProb = AdaptiveMlLearningEngine.predictMarketBullishProb(bullishTrapFeatures)
        val initialThreshold = AdaptiveMlLearningEngine.getCalibratedBullishThreshold()
        assertTrue(initialProb >= initialThreshold)

        // Feed repeated false positives (model predicted bullish, market actually dropped)
        repeat(8) {
            AdaptiveMlLearningEngine.updateMarketLogisticSgd(
                features = bullishTrapFeatures,
                actualUpOutcome = 0.0
            )
        }

        val afterProb = AdaptiveMlLearningEngine.predictMarketBullishProb(bullishTrapFeatures)
        val afterThreshold = AdaptiveMlLearningEngine.getCalibratedBullishThreshold()
        val snap = AdaptiveMlLearningEngine.getCalibrationSnapshot()

        assertTrue("Probability must drop after false positives", afterProb < initialProb)
        assertTrue("Bullish threshold must tighten upward after false positives", afterThreshold > initialThreshold)
        assertTrue("False positive count must be recorded", snap.falsePositiveCount >= 3)
        assertTrue("False positive rate must be positive", snap.falsePositiveRatePct > 0)
        assertTrue("All learned weights must remain finite & bounded", snap.featureWeights.all { it.isFinite() && it in -2.2..2.2 })
    }

    @Test
    fun antiBlunderQualityGateRejectsAnomaliesAndApprovesCleanCalibratedReport() {
        val badNaN = AdaptiveMlLearningEngine.validateResearchAnswerQuality(
            answer = "Harga BBCA hari ini NaN karena error perhitungan. Apakah ingin cek lagi?",
            question = "Analisis BBCA hari ini",
            expectedSymbol = "BBCA",
            isFinanceScope = true
        )
        assertFalse(badNaN.isValid)
        assertTrue(badNaN.issues.contains("numeric_nan"))

        val badSymbolDrift = AdaptiveMlLearningEngine.validateResearchAnswerQuality(
            answer = "Saham AAPL saat ini sedang bergerak konsolidasi dengan support kuat di area 220 USD dan momentum moderat. Ingin melihat skenario teknikal lanjutan?",
            question = "Bagaimana prospek BBCA hari ini?",
            expectedSymbol = "BBCA",
            isFinanceScope = true
        )
        assertFalse(badSymbolDrift.isValid)
        assertTrue(badSymbolDrift.issues.any { it.startsWith("missing_expected_symbol") })

        val badOvertMlAndMarkdown = AdaptiveMlLearningEngine.validateResearchAnswerQuality(
            answer = "**BBCA** sedang menguat menurut Machine Learning & ML Online Node-1 Tahap 2. Mau cek lagi?",
            question = "Analisis BBCA",
            expectedSymbol = "BBCA",
            isFinanceScope = true
        )
        assertFalse(badOvertMlAndMarkdown.isValid)
        assertTrue(badOvertMlAndMarkdown.issues.contains("markdown_or_json_leak"))
        assertTrue(badOvertMlAndMarkdown.issues.contains("overt_ml_jargon"))
        assertTrue(badOvertMlAndMarkdown.issues.contains("internal_node_numbering"))

        val badRefusal = AdaptiveMlLearningEngine.validateResearchAnswerQuality(
            answer = "Sebagai model bahasa AI, saya tidak memiliki akses data real-time untuk BBCA saat ini. Ada pertanyaan lain?",
            question = "Analisis BBCA",
            expectedSymbol = "BBCA",
            isFinanceScope = true
        )
        assertFalse(badRefusal.isValid)
        assertTrue(badRefusal.issues.contains("refusal_boilerplate"))

        val cleanAnswer = AdaptiveMlLearningEngine.validateResearchAnswerQuality(
            answer = "Saham BBCA bergerak konstruktif di atas rata-rata 20 hari dengan dukungan arus dana sehat dan volatilitas terjaga. Area pantau beli bertahap berada dekat support mayor dengan batas risiko terukur. Apakah Anda ingin melihat perbandingan rasio risikonya dengan BMRI?",
            question = "Analisis BBCA hari ini",
            expectedSymbol = "BBCA",
            isFinanceScope = true
        )
        assertTrue("Clean grounded answer must pass: ${cleanAnswer.issues}", cleanAnswer.isValid)
    }

    @Test
    fun appWideSignalCalibrationDampsFalsePositiveRiskWithinBoundedRange() {
        val trapFeatures = AdaptiveMlLearningEngine.buildMarketFeatureVector(
            kalmanVelPct = 1.5,
            hurstH = 0.60,
            ouZScore = -0.3,
            smartMoneyFlow = 0.65,
            vpinToxicity = 0.25,
            nlpPolarity = 0.50,
            hawkesIntensity = 0.70,
            rsi14 = 62.0,
            garchAnnVolPct = 22.0
        )
        repeat(6) {
            AdaptiveMlLearningEngine.updateMarketLogisticSgd(trapFeatures, actualUpOutcome = 0.0)
        }
        val cal = AdaptiveMlLearningEngine.calibrateAppSignalScore(
            rawScore = 74,
            features = trapFeatures,
            maxAdjustmentPoints = 5
        )
        assertTrue("Score must stay within +/-5 bounds", cal.calibratedScore in 69..79)
        assertTrue("False positive risk must be flagged after false positives", cal.falsePositiveRiskElevated)
    }

    @Test
    fun confusionMatrixCountersPersistViaExportAndUnchippedNegativeFeedbackUpdatesTokens() {
        val trapFeatures = AdaptiveMlLearningEngine.buildMarketFeatureVector(
            kalmanVelPct = 1.6,
            hurstH = 0.62,
            ouZScore = -0.4,
            smartMoneyFlow = 0.70,
            vpinToxicity = 0.22,
            nlpPolarity = 0.55,
            hawkesIntensity = 0.75,
            rsi14 = 63.0,
            garchAnnVolPct = 20.0
        )
        repeat(4) {
            AdaptiveMlLearningEngine.updateMarketLogisticSgd(trapFeatures, actualUpOutcome = 0.0)
        }
        AdaptiveMlLearningEngine.recordBlunderPrevented()
        val untouchedTouched = AdaptiveMlLearningEngine.applyUserFeedbackUpdate(
            query = "Ringkas arah BBCA dan IHSG",
            predictedIntent = "SINGLE_ASSET",
            chosenDepth = "DEEP",
            isHelpful = false,
            critiqueCode = null
        )
        assertTrue("Unchipped negative feedback should still update token weights", untouchedTouched.isNotEmpty())

        val beforeReset = AdaptiveMlLearningEngine.getCalibrationSnapshot()
        assertTrue(beforeReset.falsePositiveCount >= 1)
        assertEquals(1, beforeReset.blunderPreventedCount)

        val fCsv = AdaptiveMlLearningEngine.exportFeatureWeightsCsv()
        val persistedExpertConfCsv = AdaptiveMlLearningEngine.exportPersistedExpertAndConfusionCsv()

        AdaptiveMlLearningEngine.resetForTest()
        assertEquals(0, AdaptiveMlLearningEngine.getCalibrationSnapshot().falsePositiveCount)
        assertEquals(0, AdaptiveMlLearningEngine.getCalibrationSnapshot().blunderPreventedCount)

        AdaptiveMlLearningEngine.hydrateFromStorage(
            featureWeightsCsv = fCsv,
            expertWeightsCsv = persistedExpertConfCsv,
            tokenWeightList = untouchedTouched,
            storedTotalUpdates = beforeReset.totalUpdates,
            storedBrierSum = 0.4,
            storedEvaluatedEpisodes = beforeReset.evaluatedEpisodes,
            storedPositiveCount = beforeReset.positiveFeedbackCount,
            storedNegativeCount = beforeReset.negativeFeedbackCount,
            storedSyncMs = 5_000L,
            storedDailyMs = 6_000L,
            storedSummary = "Synced"
        )
        val afterHydrate = AdaptiveMlLearningEngine.getCalibrationSnapshot()
        assertEquals(beforeReset.falsePositiveCount, afterHydrate.falsePositiveCount)
        assertEquals(beforeReset.blunderPreventedCount, afterHydrate.blunderPreventedCount)
        assertEquals(beforeReset.bullishThresholdPct, afterHydrate.bullishThresholdPct)
    }

    @Test
    fun extractRealMlFeaturesDifferentiatesSnapshotsWithoutHardcodedProxies() {
        val snapshots = sampleSnapshots()
        val nvda = snapshots.values.first { it.asset.symbol == "NVDA" }
        val spx = snapshots.values.first { it.asset.symbol == "SPX" }
        val headline = MarketHeadline(
            id = "h_nvda",
            title = "NVIDIA surge hits record data center profit guidance",
            source = "Reuters",
            publishedTimeLabel = "10m",
            sentiment = NewsSentiment.BULLISH,
            topic = NewsTopic.TECH_TRENDS,
            url = "https://example.com/nvda",
            excerpt = "Strong demand across hyperscalers",
            relatedSymbol = "NVDA"
        )

        val featNvda = AutonomousQuantSwarmEngine.extractRealMlFeatures("NVDA", nvda, listOf(headline))
        val featSpx = AutonomousQuantSwarmEngine.extractRealMlFeatures("SPX", spx, emptyList())

        assertEquals(AdaptiveMlLearningEngine.FEATURE_DIM, featNvda.size)
        assertEquals(AdaptiveMlLearningEngine.FEATURE_DIM, featSpx.size)
        assertTrue(featNvda.all { it.isFinite() })
        assertTrue(featSpx.all { it.isFinite() })
        assertTrue(featNvda.indices.any { kotlin.math.abs(featNvda[it] - featSpx[it]) > 0.05 })
    }
}
