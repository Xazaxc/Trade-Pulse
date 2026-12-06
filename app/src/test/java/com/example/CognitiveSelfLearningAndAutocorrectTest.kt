package com.example

import com.example.data.MarketAssetSnapshot
import com.example.data.MarketHeadline
import com.example.data.NewsSentiment
import com.example.data.NewsTopic
import com.example.data.SymbolResolver
import com.example.domain.AdaptiveMlLearningEngine
import com.example.domain.Candle
import com.example.domain.CognitiveSelfLearningAndAutocorrectEngine
import com.example.util.AppLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import kotlin.math.sin

class CognitiveSelfLearningAndAutocorrectTest {

    @Before
    fun setUp() {
        AdaptiveMlLearningEngine.resetForTest()
        CognitiveSelfLearningAndAutocorrectEngine.resetForTest()
    }

    private fun buildStructuredTrendCandles(
        startPrice: Double,
        count: Int = 80,
        drift: Double = 0.0045
    ): List<Candle> {
        val baseTs = 1_755_000_000_000L
        val list = ArrayList<Candle>(count)
        var price = startPrice
        for (i in 0 until count) {
            // Smooth trend regime with predictable momentum cycles so walk-forward learns genuine signal
            val regimeWave = sin(i * 0.22) * 0.0085
            val stepRet = drift + regimeWave
            val open = price
            val close = (open * (1.0 + stepRet)).coerceAtLeast(1.0)
            val spread = open * 0.0065
            val high = maxOf(open, close) + spread
            val low = (minOf(open, close) - spread).coerceAtLeast(0.5)
            list.add(
                Candle(
                    timestampMillis = baseTs + i * 86_400_000L,
                    label = "D$i",
                    open = open,
                    high = high,
                    low = low,
                    close = close,
                    volume = 1_500_000L + (if (close >= open) 420_000L else 120_000L) + i * 10_000L
                )
            )
            price = close
        }
        return list
    }

    private fun buildSampleSnapshots(): Map<String, MarketAssetSnapshot> {
        val ihsg = SymbolResolver.POPULAR_ASSETS_INDEX.first { it.symbol == "IHSG" }
        val bbca = SymbolResolver.POPULAR_ASSETS_INDEX.first { it.symbol == "BBCA" }
        val spx = SymbolResolver.POPULAR_ASSETS_INDEX.first { it.symbol == "SPX" }
        val nvda = SymbolResolver.POPULAR_ASSETS_INDEX.first { it.symbol == "NVDA" }

        val ihsgCandles = buildStructuredTrendCandles(7150.0, 80, 0.0025)
        val bbcaCandles = buildStructuredTrendCandles(9400.0, 80, 0.0032)
        val spxCandles = buildStructuredTrendCandles(5650.0, 80, 0.0038)
        val nvdaCandles = buildStructuredTrendCandles(118.0, 80, 0.0052)

        return mapOf(
            ihsg.tvSymbol to MarketAssetSnapshot(
                asset = ihsg,
                lastPrice = ihsgCandles.last().close,
                previousClose = ihsgCandles[ihsgCandles.lastIndex - 1].close,
                changePercent = 0.86,
                sparklineCloses = ihsgCandles.takeLast(8).map { it.close },
                dailyCandles = ihsgCandles
            ),
            bbca.tvSymbol to MarketAssetSnapshot(
                asset = bbca,
                lastPrice = bbcaCandles.last().close,
                previousClose = bbcaCandles[bbcaCandles.lastIndex - 1].close,
                changePercent = 1.24,
                sparklineCloses = bbcaCandles.takeLast(8).map { it.close },
                dailyCandles = bbcaCandles
            ),
            spx.tvSymbol to MarketAssetSnapshot(
                asset = spx,
                lastPrice = spxCandles.last().close,
                previousClose = spxCandles[spxCandles.lastIndex - 1].close,
                changePercent = 0.92,
                sparklineCloses = spxCandles.takeLast(8).map { it.close },
                dailyCandles = spxCandles
            ),
            nvda.tvSymbol to MarketAssetSnapshot(
                asset = nvda,
                lastPrice = nvdaCandles.last().close,
                previousClose = nvdaCandles[nvdaCandles.lastIndex - 1].close,
                changePercent = 2.15,
                sparklineCloses = nvdaCandles.takeLast(8).map { it.close },
                dailyCandles = nvdaCandles
            )
        )
    }

    private fun buildSampleHeadlines(): List<MarketHeadline> = listOf(
        MarketHeadline(
            id = "h_ihsg_1",
            title = "IHSG menguat dipimpin arus beli asing pada saham perbankan besar BBCA",
            source = "CNBC ID",
            publishedTimeLabel = "15m",
            sentiment = NewsSentiment.BULLISH,
            url = "",
            excerpt = "Investor institusi mencatat net buy pada sektor perbankan IDX.",
            relatedSymbol = "IHSG"
        ),
        MarketHeadline(
            id = "h_spx_1",
            title = "Wall Street S&P 500 climbs as NVDA leads AI chip demand",
            source = "Reuters",
            publishedTimeLabel = "20m",
            sentiment = NewsSentiment.BULLISH,
            topic = NewsTopic.TECH_TRENDS,
            url = "",
            excerpt = "Strong earnings momentum boosts global risk appetite.",
            relatedSymbol = "SPX"
        )
    )

    @Test
    fun damerauLevenshteinAndBilingualAutocorrect_repairsTyposWhilePreservingNumbers() {
        assertEquals(1, CognitiveSelfLearningAndAutocorrectEngine.damerauLevenshteinDistance("ihgs", "ihsg"))
        assertEquals(1, CognitiveSelfLearningAndAutocorrectEngine.damerauLevenshteinDistance("bitocin", "bitcoin"))

        val snaps = buildSampleSnapshots()
        val r1 = CognitiveSelfLearningAndAutocorrectEngine.autocorrectQuery("gimna shama bbca hri ni modal 10jt", snaps)
        assertTrue(r1.wasCorrected)
        assertTrue(r1.correctedQuery.contains("gimana", ignoreCase = true))
        assertTrue(r1.correctedQuery.contains("saham", ignoreCase = true))
        assertTrue(r1.correctedQuery.contains("hari", ignoreCase = true))
        assertTrue("Alphanumeric amount must stay intact: ${r1.correctedQuery}", r1.correctedQuery.contains("10jt"))

        val r2 = CognitiveSelfLearningAndAutocorrectEngine.autocorrectQuery("preidksi ihgs dan bitocin gloabl", snaps)
        assertTrue(r2.wasCorrected)
        assertTrue(r2.correctedQuery.contains("prediksi", ignoreCase = true))
        assertTrue(r2.correctedQuery.contains("ihsg", ignoreCase = true))
        assertTrue(r2.correctedQuery.contains("bitcoin", ignoreCase = true))
        assertTrue(r2.correctedQuery.contains("global", ignoreCase = true))

        val r3 = CognitiveSelfLearningAndAutocorrectEngine.autocorrectQuery("analsis suport resisten nvdia", snaps)
        assertTrue(r3.wasCorrected)
        assertTrue(r3.correctedQuery.contains("analisis", ignoreCase = true))
        assertTrue(r3.correctedQuery.contains("support", ignoreCase = true))
        assertTrue(r3.correctedQuery.contains("resistance", ignoreCase = true))
        assertTrue(r3.correctedQuery.contains("nvidia", ignoreCase = true))
    }

    @Test
    fun selfCorrectDraftAnswer_repairsLinksMarkdownDuplicatesMissingSymbolAndQuestion() {
        val snaps = buildSampleSnapshots()
        val bbcaSnap = snaps.values.first { it.asset.symbol == "BBCA" }
        val brokenDraft = """
            **Analisa Cepat** (https://news.google.com/articles/xyz999)
            Pergerakan harga masih mengikuti arus dana institusi perbankan domestik dan likuiditas global.
            Pergerakan harga masih mengikuti arus dana institusi perbankan domestik dan likuiditas global.
            Node-1: Machine learning melihat volatilitas wajar tanpa NaN.
        """.trimIndent()

        val repaired = CognitiveSelfLearningAndAutocorrectEngine.selfCorrectDraftAnswer(
            draft = brokenDraft,
            question = "Bagaimana prospek BBCA hari ini?",
            expectedSymbol = "BBCA",
            targetSnapshot = bbcaSnap,
            language = AppLanguage.ID,
            isFinanceScope = true,
            allowAlgorithmicTerms = false
        )

        assertTrue("Repaired draft must pass quality gate: ${repaired.issuesAfter}", repaired.fullyRepaired)
        assertTrue("Fixes list must record applied repairs", repaired.fixesApplied.isNotEmpty())
        assertFalse("Must strip raw URLs", repaired.correctedText.contains("https://"))
        assertFalse("Must strip markdown bold", repaired.correctedText.contains("**"))
        assertFalse("Must strip Node-1 tag", repaired.correctedText.contains("Node-1"))
        assertFalse("Must strip NaN artifact", repaired.correctedText.contains("NaN"))
        assertTrue("Must restore expected symbol BBCA", repaired.correctedText.contains("BBCA", ignoreCase = true))
        assertTrue("Must append closing follow-up question", repaired.correctedText.contains("?"))
    }

    @Test
    fun cognitiveSelfAudit_verifies100PercentAcrossDescribeExplainReasonAndAutocorrect() {
        val snaps = buildSampleSnapshots()
        val headlines = buildSampleHeadlines()

        val audit = CognitiveSelfLearningAndAutocorrectEngine.runCognitiveSelfAudit(
            snapshots = snaps,
            headlines = headlines,
            language = AppLanguage.ID
        )

        assertEquals("Describe pillar should reach 100%", 100, audit.describeScorePct)
        assertEquals("Explain pillar should reach 100%", 100, audit.explainScorePct)
        assertEquals("Reasoning pillar should reach 100%", 100, audit.reasoningScorePct)
        assertEquals("Autocorrect pillar should reach 100%", 100, audit.autocorrectScorePct)
        assertEquals("Overall cognitive mastery must be 100%", 100, audit.cognitiveMasteryPct)
        assertEquals(audit.checksTotal, audit.checksPassed)
        assertTrue(audit.checksTotal >= 13)
    }

    @Test
    fun mathematicalCalibrationMetrics_computeExactNonFabricatedScores() {
        // Perfect well-calibrated classifier
        val perfectPreds = doubleArrayOf(0.95, 0.92, 0.90, 0.88, 0.08, 0.10, 0.12, 0.05)
        val perfectOutcomes = doubleArrayOf(1.0, 1.0, 1.0, 1.0, 0.0, 0.0, 0.0, 0.0)
        val perfectDiag = CognitiveSelfLearningAndAutocorrectEngine.computeCalibrationMetrics(
            predictions = perfectPreds,
            outcomes = perfectOutcomes
        )
        assertEquals(100, perfectDiag.oosDirectionalAccuracyPct)
        assertEquals(100, perfectDiag.highConvictionAccuracyPct)
        assertTrue("Perfect classifier MCC must be ~1.0, got ${perfectDiag.mcc}", perfectDiag.mcc > 0.99)
        assertTrue("Perfect classifier BSS must be > 80%, got ${perfectDiag.brierSkillScorePct}", perfectDiag.brierSkillScorePct > 80.0)
        assertTrue("Perfect classifier ECE should be low (< 12%), got ${perfectDiag.ecePct}", perfectDiag.ecePct < 12.0)

        // Pure 50/50 coin-flip model must NOT yield positive skill
        val coinPreds = DoubleArray(10) { 0.50 }
        val coinOutcomes = doubleArrayOf(1.0, 0.0, 1.0, 0.0, 1.0, 0.0, 1.0, 0.0, 1.0, 0.0)
        val coinDiag = CognitiveSelfLearningAndAutocorrectEngine.computeCalibrationMetrics(
            predictions = coinPreds,
            outcomes = coinOutcomes
        )
        assertEquals(50, coinDiag.oosDirectionalAccuracyPct)
        assertTrue("Coin flip BSS must be <= 0, got ${coinDiag.brierSkillScorePct}", coinDiag.brierSkillScorePct <= 0.01)
    }

    @Test
    fun continuousAdamPlattWalkForwardLearning_learnsRealOosAccuracyBeyond55Floor() {
        val snaps = buildSampleSnapshots()
        val headlines = buildSampleHeadlines()

        val result = AdaptiveMlLearningEngine.runContinuousMathematicalLearningAndAudit(
            snapshots = snaps,
            headlines = headlines,
            language = AppLanguage.ID,
            forceContinuousRefinement = true
        )

        assertTrue("Must execute multi-epoch Adam + Platt training", result.trainingEpochsCompleted > 0)
        assertTrue("Must train across historical OHLCV bars", result.walkForwardBarsTrained > 40)
        assertEquals("Cognitive mastery must verify at 100%", 100, result.cognitiveMasteryPct)
        assertTrue(
            "Real OOS directional accuracy on structured trend data must not be stuck at 55% floor (got ${result.walkForwardDirectionalAccuracyPct}%, hc=${result.highConvictionAccuracyPct}%)",
            result.walkForwardDirectionalAccuracyPct > 55 || result.highConvictionAccuracyPct > 55
        )
        assertTrue("ECE must be bounded and finite", result.ecePct.isFinite() && result.ecePct in 0.0..100.0)
        assertTrue("MCC must be bounded and finite", result.mccScore.isFinite() && result.mccScore in -1.0..1.0)
        assertTrue("Math audit summary must be populated", result.mathAuditSummaryId.isNotBlank())
        assertTrue("Feature weights must remain finite", result.featureWeights.all { it.isFinite() })
    }
}
