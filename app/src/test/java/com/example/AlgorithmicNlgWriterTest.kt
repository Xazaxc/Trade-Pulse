package com.example

import com.example.data.MarketAssetSnapshot
import com.example.data.MarketHeadline
import com.example.data.MarketSentimentBias
import com.example.data.NewsSentiment
import com.example.data.NewsTopic
import com.example.data.PortfolioHolding
import com.example.data.SymbolResolver
import com.example.domain.AlgorithmicNlgWriter
import com.example.domain.AnalysisTaskType
import com.example.domain.Candle
import com.example.domain.MetaAlgorithmEngine
import com.example.domain.StrategyMode
import com.example.domain.UnifiedQuantFormulaEngine
import com.example.util.AppLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sin

class AlgorithmicNlgWriterTest {

    private fun sampleCandles(base: Double = 100.0, count: Int = 40): List<Candle> {
        return List(count) { i ->
            val trend = i * 0.45 + sin(i * 0.5) * 1.4
            val close = (base + trend).coerceAtLeast(1.0)
            Candle(
                timestampMillis = 1_760_000_000_000L + i * 86_400_000L,
                label = "D$i",
                open = close * 0.995,
                high = close * 1.015,
                low = close * 0.985,
                close = close,
                volume = 1_500_000L + i * 25_000L
            )
        }
    }

    private fun sampleSnapshots(): Map<String, MarketAssetSnapshot> {
        val spx = SymbolResolver.POPULAR_ASSETS_INDEX.first { it.symbol == "SPX" }
        val ndx = SymbolResolver.POPULAR_ASSETS_INDEX.first { it.symbol == "NDX" }
        val ihsg = SymbolResolver.POPULAR_ASSETS_INDEX.first { it.symbol == "IHSG" }
        val gold = SymbolResolver.POPULAR_ASSETS_INDEX.first { it.symbol == "XAUUSD" }
        val btc = SymbolResolver.POPULAR_ASSETS_INDEX.first { it.symbol == "BTC" }
        val nvda = SymbolResolver.POPULAR_ASSETS_INDEX.first { it.symbol == "NVDA" }

        return mapOf(
            spx.tvSymbol to MarketAssetSnapshot(spx, 5980.0, 5935.0, 0.76, sparklineCloses = listOf(5935.0, 5955.0, 5980.0), dailyCandles = sampleCandles(5850.0)),
            ndx.tvSymbol to MarketAssetSnapshot(ndx, 20940.0, 20700.0, 1.16, sparklineCloses = listOf(20700.0, 20810.0, 20940.0), dailyCandles = sampleCandles(20400.0)),
            ihsg.tvSymbol to MarketAssetSnapshot(ihsg, 7265.0, 7280.0, -0.21, sparklineCloses = listOf(7280.0, 7272.0, 7265.0), dailyCandles = sampleCandles(7200.0)),
            gold.tvSymbol to MarketAssetSnapshot(gold, 2678.0, 2662.0, 0.60, sparklineCloses = listOf(2662.0, 2670.0, 2678.0), dailyCandles = sampleCandles(2610.0)),
            btc.tvSymbol to MarketAssetSnapshot(btc, 96400.0, 94800.0, 1.69, sparklineCloses = listOf(94800.0, 95600.0, 96400.0), dailyCandles = sampleCandles(92000.0)),
            nvda.tvSymbol to MarketAssetSnapshot(nvda, 146.5, 142.0, 3.17, sparklineCloses = listOf(142.0, 144.2, 146.5), dailyCandles = sampleCandles(135.0))
        )
    }

    private fun sampleHeadlines(): List<MarketHeadline> = listOf(
        MarketHeadline(
            id = "h1",
            title = "Federal Reserve officials weigh steady rate path ahead of December FOMC",
            source = "Reuters",
            publishedTimeLabel = "1h ago",
            sentiment = NewsSentiment.NEUTRAL,
            topic = NewsTopic.GLOBAL_ECONOMICS,
            url = "https://example.com/fed-fomc"
        ),
        MarketHeadline(
            id = "h2",
            title = "AI chip demand pushes semiconductor stocks higher led by NVDA rally",
            source = "Bloomberg",
            publishedTimeLabel = "2h ago",
            sentiment = NewsSentiment.BULLISH,
            topic = NewsTopic.TECH_TRENDS,
            url = "https://example.com/nvda-chips"
        ),
        MarketHeadline(
            id = "h3",
            title = "AI chip demand lifts NVDA and semiconductor sector gains",
            source = "CNBC",
            publishedTimeLabel = "2h ago",
            sentiment = NewsSentiment.BULLISH,
            topic = NewsTopic.TECH_TRENDS,
            url = "https://example.com/nvda-dup"
        ),
        MarketHeadline(
            id = "h4",
            title = "Gold holds near 2678 on central bank reserve buying and dollar pause",
            source = "MarketWatch",
            publishedTimeLabel = "3h ago",
            sentiment = NewsSentiment.BULLISH,
            topic = NewsTopic.MARKET_ANALYSIS,
            url = "https://example.com/gold-hold"
        )
    )

    @Test
    fun lexRankMmr_picksRelevantNonRedundantHeadlines() {
        val ranked = AlgorithmicNlgWriter.rankHeadlinesLexRankMmr(
            headlines = sampleHeadlines(),
            query = "NVDA AI chip rally & Fed rate decision",
            topK = 2
        )
        assertEquals(2, ranked.size)
        // Ensures near-duplicate AI chip titles don't occupy both top slots
        val titlesJoined = ranked.joinToString(" | ") { it.title }
        assertTrue(titlesJoined.contains("Fed", ignoreCase = true) || titlesJoined.contains("Gold", ignoreCase = true))
    }

    @Test
    fun unifiedPriceValidation_flagsOutlierButPassesNormalMove() {
        val snapshots = sampleSnapshots()
        val nvda = SymbolResolver.POPULAR_ASSETS_INDEX.first { it.symbol == "NVDA" }

        val normal = UnifiedQuantFormulaEngine.validatePriceSanity(nvda, 146.5, snapshots)
        assertFalse(normal.isAnomaly)

        val splitSpike = UnifiedQuantFormulaEngine.validatePriceSanity(nvda, 290.0, snapshots)
        assertTrue(splitSpike.isAnomaly)
    }

    @Test
    fun algorithmicNlgWriter_producesCleanCompleteIndonesianAndEnglishOutputs() {
        val snapshots = sampleSnapshots()
        val headlines = sampleHeadlines()
        val nvda = SymbolResolver.POPULAR_ASSETS_INDEX.first { it.symbol == "NVDA" }
        val gold = SymbolResolver.POPULAR_ASSETS_INDEX.first { it.symbol == "XAUUSD" }
        val spx = SymbolResolver.POPULAR_ASSETS_INDEX.first { it.symbol == "SPX" }
        val ndx = SymbolResolver.POPULAR_ASSETS_INDEX.first { it.symbol == "NDX" }
        val ihsg = SymbolResolver.POPULAR_ASSETS_INDEX.first { it.symbol == "IHSG" }

        // 1. Dashboard Market Sentiment
        val sentimentId = AlgorithmicNlgWriter.writeMarketSentimentReport(
            headlines = headlines,
            indexSnapshots = listOf(spx to snapshots[spx.tvSymbol], ndx to snapshots[ndx.tvSymbol], ihsg to snapshots[ihsg.tvSymbol]),
            allSnapshots = snapshots,
            language = AppLanguage.ID
        )
        assertTrue(sentimentId.overallScore in 10..94)
        assertTrue(sentimentId.summary.isNotBlank())
        assertFalse(sentimentId.summary.contains("**"))
        assertFalse(sentimentId.summary.contains("Reuters"))

        // 2. Asset Smart Summary Synthesis (ID & EN)
        val analysisId = UnifiedQuantFormulaEngine.computeTechnicalAnalysis(
            symbol = nvda.symbol,
            candles = sampleCandles(135.0),
            mode = StrategyMode.TRADING,
            category = nvda.category,
            language = AppLanguage.ID
        )!!
        val pipeline = MetaAlgorithmEngine.runPipeline(
            rawQuery = "NVDA smart summary",
            taskType = AnalysisTaskType.SMART_SUMMARY,
            headlines = headlines,
            snapshots = snapshots,
            language = AppLanguage.ID,
            targetAssetSymbol = "NVDA"
        )
        val synthesisId = AlgorithmicNlgWriter.writeAssetSynthesis(
            asset = nvda,
            analysis = analysisId,
            recentHeadlines = headlines,
            pipeline = pipeline,
            sources = emptyList(),
            language = AppLanguage.ID,
            snapshots = snapshots
        )
        val expectedPrice = String.format(java.util.Locale.US, "%.2f", analysisId.lastPrice)
        assertTrue(synthesisId.headlineVerdict.contains("NVDA"))
        assertTrue(synthesisId.executiveSummary.contains(expectedPrice))
        assertTrue(synthesisId.technicalInsight.isNotBlank())
        assertTrue(synthesisId.actionPlan.isNotBlank())
        assertTrue(synthesisId.riskGuard.isNotBlank())
        assertFalse(synthesisId.catalystAndNews.contains("**"))

        // 3. Portfolio Rebalancing NLG
        val holdings = listOf(
            PortfolioHolding(id = "h1", symbol = nvda.symbol, displayName = nvda.displayName, tvSymbol = nvda.tvSymbol, category = nvda.category.name, quantity = 20.0, averagePrice = 120.0),
            PortfolioHolding(id = "h2", symbol = gold.symbol, displayName = gold.displayName, tvSymbol = gold.tvSymbol, category = gold.category.name, quantity = 1.0, averagePrice = 2400.0)
        )
        val rebalancePlan = UnifiedQuantFormulaEngine.computeRebalancePlan(
            holdings = holdings,
            snapshots = snapshots,
            customTargets = mapOf(nvda.tvSymbol to 35.0, gold.tvSymbol to 65.0),
            usdToIdrRate = 16_350.0,
            headlines = headlines,
            language = AppLanguage.EN
        )
        val adviceEn = AlgorithmicNlgWriter.writePortfolioRebalanceAdvice(
            plan = rebalancePlan,
            recentHeadlines = headlines,
            usdToIdrRate = 16_350.0,
            strategyMode = StrategyMode.INVESTING,
            pipeline = pipeline,
            language = AppLanguage.EN
        )
        assertTrue(adviceEn.headlineStrategy.isNotBlank())
        assertTrue(adviceEn.buySellSequence.contains("NVDA"))
        assertTrue(adviceEn.buySellSequence.contains("XAUUSD"))

        // 4. Live Research 4-Section Q&A Report
        val researchId = AlgorithmicNlgWriter.writeResearchReport(
            question = "Bagaimana prospek NVDA dan emas saat Fed menahan suku bunga?",
            liveMarketContext = "SPX 5980 (+0.76%), NVDA 146.50 (+3.17%)",
            liveHeadlines = headlines,
            snapshots = snapshots,
            pipeline = pipeline,
            language = AppLanguage.ID
        )
        assertTrue(Regex("(?m)^1\\. .+").containsMatchIn(researchId))
        assertTrue(Regex("(?m)^2\\. .+").containsMatchIn(researchId))
        assertTrue(Regex("(?m)^3\\. .+").containsMatchIn(researchId))
        assertTrue(Regex("(?m)^4\\. .+").containsMatchIn(researchId))
        assertTrue(researchId.contains("?"))
        assertTrue(researchId.contains("NVDA"))
        assertFalse(researchId.contains("Bloomberg"))
        assertFalse(researchId.contains("**"))
    }

    @Test
    fun multiRegionMarketQuery_neverEchoesQuestionAndAnswersIndoGlobalDirectly() {
        val snapshots = sampleSnapshots()
        val headlines = sampleHeadlines()
        val userQuestion = "gimana sih pasar hari ini, pasar global, pasar Indo, dan IHSG?"
        val service = com.example.data.GeminiAiService()

        val report = service.generateAlgorithmicResearchReport(
            question = userQuestion,
            liveMarketContext = "IHSG 7265 (-0.21%), SPX 5980 (+0.76%), NDX 20940 (+1.16%)",
            liveHeadlines = headlines,
            language = AppLanguage.ID,
            snapshots = snapshots
        )

        // Must never repeat/echo the user's question text back to them
        assertFalse("Should NEVER echo 'Menjawab ...'", report.contains("Menjawab \"", ignoreCase = true))
        assertFalse("Should NEVER echo 'Terkait ...'", report.contains("Terkait \"", ignoreCase = true))
        assertFalse("Should NEVER echo the raw question string", report.contains("gimana sih pasar hari ini", ignoreCase = true))

        // Must directly answer with explicit market verdict, Indonesian market (IHSG), and Global market (S&P 500 / Nasdaq)
        assertTrue("Should lead with explicit KEPUTUSAN verdict", report.contains("KEPUTUSAN"))
        assertTrue("Should analyze IHSG / Pasar Indonesia", report.contains("IHSG") && report.contains("Pasar Indonesia"))
        assertTrue("Should analyze Global / US Market", report.contains("S&P 500") || report.contains("Pasar Global"))
        assertTrue("Should include 10-Algorithm Quantitative Consensus", report.contains("Konsensus 10-Algoritma Kuantitatif"))
        assertTrue("Should include RAG Vector Store Knowledge Synthesis", report.contains("Sintesis Basis Pengetahuan RAG"))

        val ragRes = com.example.domain.LocalVectorRagEngine.retrieveAndSynthesizeRagContext(
            question = userQuestion,
            snapshots = snapshots,
            headlines = headlines,
            language = AppLanguage.ID,
            topK = 4
        )
        assertTrue("Expected > 50 total indexed vector chunks, got ${ragRes.totalVectorStoreSize}", ragRes.totalVectorStoreSize >= 50)
        assertEquals(4, ragRes.retrievedChunks.size)
        assertTrue(ragRes.causalReasoningParagraphId.isNotBlank())

        // Verify Section 4 (Pilihan Eksekusi & Manajemen Risiko) is cleanly structured and contains zero Google links or misplaced RAG/Formula bullets
        assertTrue("Should include clean Pilihan Eksekusi section", report.contains("4. Pilihan Eksekusi & Manajemen Risiko"))
        assertFalse("Should never contain http/https links", report.contains("http://") || report.contains("https://") || report.contains("news.google.com"))
        val section4Text = report.substringAfter("4. Pilihan Eksekusi & Manajemen Risiko")
        assertTrue("Section 4 should have structured execution options", section4Text.contains("Opsi 1") && section4Text.contains("Batas Proteksi & Porsi Modal"))
        assertFalse("Section 4 should not be cluttered with RAG or 10-Algorithm bullets", section4Text.contains("Sintesis Basis Pengetahuan RAG") || section4Text.contains("Konsensus 10-Algoritma Kuantitatif"))
    }
}
