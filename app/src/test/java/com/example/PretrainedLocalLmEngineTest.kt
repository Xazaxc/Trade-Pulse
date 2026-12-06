package com.example

import com.example.data.AssetCategory
import com.example.data.GeminiAiService
import com.example.data.MarketAssetSnapshot
import com.example.data.MarketHeadline
import com.example.data.NewsSentiment
import com.example.data.ResolvedAsset
import com.example.domain.AdaptiveMlLearningEngine
import com.example.domain.Candle
import com.example.domain.PretrainedLocalLmEngine
import com.example.domain.ResearchNlpAndGroundingEngine
import com.example.util.AppLanguage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class PretrainedLocalLmEngineTest {

    private val nvdaAsset = ResolvedAsset(
        symbol = "NVDA",
        tvSymbol = "NASDAQ:NVDA",
        dataSymbol = "NVDA",
        displayName = "NVIDIA Corp",
        exchange = "NASDAQ",
        category = AssetCategory.US_STOCK,
        benchmarkSymbol = "FOREXCOM:SPX500"
    )

    private val goldAsset = ResolvedAsset(
        symbol = "XAUUSD",
        tvSymbol = "OANDA:XAUUSD",
        dataSymbol = "GC=F",
        displayName = "Gold Spot",
        exchange = "OANDA",
        category = AssetCategory.FUTURES,
        benchmarkSymbol = "FOREXCOM:SPX500"
    )

    private val btcAsset = ResolvedAsset(
        symbol = "BTC",
        tvSymbol = "BINANCE:BTCUSDT",
        dataSymbol = "BTC-USD",
        displayName = "Bitcoin",
        exchange = "BINANCE",
        category = AssetCategory.CRYPTO,
        benchmarkSymbol = "FOREXCOM:SPX500"
    )

    private fun buildCandles(base: Double, drift: Double): List<Candle> = List(40) { idx ->
        val p = base + idx * drift
        Candle(
            timestampMillis = 1_700_000_000_000L + idx * 86_400_000L,
            label = "D$idx",
            open = p - 0.5,
            high = p + 1.8,
            low = p - 1.4,
            close = p + 0.6,
            volume = 25_000_000L + idx * 200_000L
        )
    }

    private fun sampleSnapshots(): Map<String, MarketAssetSnapshot> {
        val nvdaC = buildCandles(120.0, 0.7)
        val goldC = buildCandles(2550.0, 3.2)
        val btcC = buildCandles(88_000.0, 220.0)
        return linkedMapOf(
            nvdaAsset.tvSymbol to MarketAssetSnapshot(
                asset = nvdaAsset,
                lastPrice = nvdaC.last().close,
                previousClose = nvdaC[nvdaC.lastIndex - 1].close,
                changePercent = 2.35,
                sparklineCloses = nvdaC.map { it.close },
                dailyCandles = nvdaC
            ),
            goldAsset.tvSymbol to MarketAssetSnapshot(
                asset = goldAsset,
                lastPrice = goldC.last().close,
                previousClose = goldC[goldC.lastIndex - 1].close,
                changePercent = 1.12,
                sparklineCloses = goldC.map { it.close },
                dailyCandles = goldC
            ),
            btcAsset.tvSymbol to MarketAssetSnapshot(
                asset = btcAsset,
                lastPrice = btcC.last().close,
                previousClose = btcC[btcC.lastIndex - 1].close,
                changePercent = 3.10,
                sparklineCloses = btcC.map { it.close },
                dailyCandles = btcC
            )
        )
    }

    private fun sampleHeadlines(): List<MarketHeadline> = listOf(
        MarketHeadline(
            id = "h_gold",
            title = "Gold XAUUSD climbs as US Treasury yields soften on dovish Fed remarks",
            url = "https://example.com/gold-fed",
            publishedTimeLabel = "30m ago",
            source = "Reuters",
            relatedSymbol = "XAUUSD",
            sentiment = NewsSentiment.BULLISH,
            excerpt = "Lower real yields boost bullion demand alongside central bank purchases."
        ),
        MarketHeadline(
            id = "h_nvda",
            title = "NVIDIA accelerates Blackwell datacenter shipments across cloud hyperscalers",
            url = "https://example.com/nvda-ai",
            publishedTimeLabel = "1h ago",
            source = "Bloomberg",
            relatedSymbol = "NVDA",
            sentiment = NewsSentiment.BULLISH,
            excerpt = "Strong AI infrastructure capex drives elevated forward guidance."
        )
    )

    @Before
    fun setUp() {
        AdaptiveMlLearningEngine.resetForTest()
        ResearchNlpAndGroundingEngine.clearCacheForTest()
        assertTrue(
            "Bundled pre-trained Local LM checkpoint must load cleanly",
            PretrainedLocalLmEngine.reseedLearningEngine()
        )
    }

    @After
    fun tearDown() {
        AdaptiveMlLearningEngine.resetForTest()
        ResearchNlpAndGroundingEngine.clearCacheForTest()
    }

    @Test
    fun bundledPretrainedCheckpoint_hydratesLocalLmAndMlEngineImmediately() {
        val meta = PretrainedLocalLmEngine.getMetadata()
        assertNotNull(meta)
        assertEquals(45, meta!!.epochs)
        assertEquals(2400, meta.marketEpisodesTrained)
        assertTrue("Expected >= 30 curated Q&A pairs, got ${meta.qaPairsCount}", meta.qaPairsCount >= 30)
        assertTrue("Expected >= 20 curated news-impact insights, got ${meta.newsInsightsCount}", meta.newsInsightsCount >= 20)
        assertTrue("Expected high intent accuracy, got ${meta.intentAccuracyPct}", meta.intentAccuracyPct >= 95)

        val snap = AdaptiveMlLearningEngine.getCalibrationSnapshot()
        assertEquals(2400, snap.pretrainedMarketEpisodes)
        assertTrue(snap.pretrainedKnowledgeCount >= 50)
        assertTrue("Expected pre-trained vocabulary tokens loaded, got ${snap.learnedVocabularyCount}", snap.learnedVocabularyCount >= 100)
        assertTrue("Pre-trained accuracy should be >= 70%", snap.estimatedAccuracyPct >= 70)

        val badge = AdaptiveMlLearningEngine.formatCompactStatusBadge(AppLanguage.ID, snap)
        assertTrue(badge.contains("Kalibrasi"))
        assertTrue(badge.contains("data"))
        assertFalse(badge.contains("ML", ignoreCase = true))
    }

    @Test
    fun pretrainedLocalLm_answersDiverseFinancialQuestionsWithHighPrecisionAndLiveGrounding() {
        val snapshots = sampleSnapshots()
        val headlines = sampleHeadlines()
        val service = GeminiAiService()

        // 1. Macro causal Q&A grounded with LIVE XAUUSD price & live headline
        val goldMatch = PretrainedLocalLmEngine.retrieveBestQaMatch(
            "Kenapa harga emas XAUUSD naik saat suku bunga The Fed turun?",
            "XAUUSD",
            AppLanguage.ID
        )
        assertNotNull(goldMatch)
        assertEquals("qa_gold_rates", goldMatch!!.entry.id)
        assertTrue("Expected high retrieval confidence, got ${goldMatch.score}", goldMatch.score >= 0.55)

        val directGrounded = PretrainedLocalLmEngine.composeGroundedKnowledgeAnswer(
            question = "Kenapa harga emas XAUUSD naik saat suku bunga The Fed turun?",
            match = goldMatch,
            snapshots = snapshots,
            liveHeadlines = headlines,
            language = AppLanguage.ID
        )
        assertTrue("Should explain real yield / opportunity cost mechanism", directGrounded.contains("kupon", ignoreCase = true) || directGrounded.contains("yield", ignoreCase = true))
        assertTrue("Should ground answer with live XAUUSD snapshot", directGrounded.contains("XAUUSD (Live)"))

        val goldAnswer = service.generateAlgorithmicResearchReport(
            question = "Kenapa harga emas XAUUSD naik saat suku bunga The Fed turun?",
            liveMarketContext = "XAUUSD +1.12%",
            liveHeadlines = headlines,
            language = AppLanguage.ID,
            snapshots = snapshots
        )
        assertTrue("Should ground answer with live XAUUSD data", goldAnswer.contains("XAUUSD"))
        assertTrue("Should include 10-Algorithm Quantitative Consensus", goldAnswer.contains("Konsensus 10-Algoritma Kuantitatif"))
        assertFalse("Should not echo the raw question back", goldAnswer.contains("Menjawab \"Kenapa harga emas"))
        assertTrue("Should end cleanly on follow-up question", goldAnswer.trim().endsWith("?"))
        assertFalse(goldAnswer.contains("**"))
        assertFalse(goldAnswer.contains("Machine Learning", ignoreCase = true))

        // 2. Technical education Q&A (Bull Trap)
        val trapMatch = PretrainedLocalLmEngine.retrieveBestQaMatch(
            "Apa itu bull trap dan gimana cara menghindarinya?",
            null,
            AppLanguage.ID
        )
        assertNotNull(trapMatch)
        assertEquals("qa_tech_bull_trap", trapMatch!!.entry.id)
        assertTrue("Expected strong score for bull trap, got ${trapMatch.score}", trapMatch.score >= 0.45)

        // 3. Comparison Q&A (Gold vs Bitcoin) grounded with BOTH live XAUUSD and live BTC
        val cmpAnswer = service.generateAlgorithmicResearchReport(
            question = "Bandingkan risiko emas XAUUSD vs Bitcoin BTC sebagai lindung nilai",
            liveMarketContext = "XAUUSD +1.12% | BTC +3.10%",
            liveHeadlines = headlines,
            language = AppLanguage.ID,
            snapshots = snapshots
        )
        assertTrue(cmpAnswer.contains("XAUUSD"))
        assertTrue(cmpAnswer.contains("BTC"))
        assertFalse(cmpAnswer.contains("Menjawab \"Bandingkan"))
        assertTrue(cmpAnswer.trim().endsWith("?"))

        // 4. Asset thesis Q&A (NVDA) grounded with live NVDA data
        val nvdaMatch = PretrainedLocalLmEngine.retrieveBestQaMatch(
            "Apa faktor penggerak utama saham NVDA?",
            "NVDA",
            AppLanguage.ID
        )
        assertNotNull(nvdaMatch)
        assertEquals("qa_asset_nvda", nvdaMatch!!.entry.id)
        assertTrue("Expected strong score for NVDA thesis, got ${nvdaMatch.score}", nvdaMatch.score >= 0.45)

        // 5. Continual adaptation on top of pre-trained baseline still works cleanly
        val wf = AdaptiveMlLearningEngine.trainWalkForwardFromHistoricalCandles(snapshots, headlines)
        assertTrue("Local LM should keep learning live candles on top of pre-trained checkpoint", wf.trainedBars > 0)
    }
}
