package com.example

import com.example.data.MarketAssetSnapshot
import com.example.data.MarketHeadline
import com.example.data.NewsSentiment
import com.example.data.NewsTopic
import com.example.data.SymbolResolver
import com.example.domain.AnalysisTaskType
import com.example.domain.AttentionMoEBlock
import com.example.domain.DeterministicEmbedder
import com.example.domain.HybridRetriever
import com.example.domain.MCTSReasoningEngine
import com.example.domain.MetaAlgorithmEngine
import com.example.domain.NucleusTextSynthesizer
import com.example.domain.OrchestratedModelSpec
import com.example.domain.PipelineStage
import com.example.util.AppLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MetaAlgorithmEngineTest {

    @Test
    fun `active supported orchestrated models are registered cleanly`() {
        assertEquals(3, OrchestratedModelSpec.entries.size)
        assertEquals("gemini-4-hydrogen", OrchestratedModelSpec.HYDROGEN_4.modelId)
        assertEquals("gemini-3.8-flash", OrchestratedModelSpec.FLASH_3_8.modelId)
        assertEquals("gemini-3.5-flash-lite", OrchestratedModelSpec.FLASH_3_5_LITE.modelId)
        assertTrue(OrchestratedModelSpec.HYDROGEN_4.supportsSamplingParams)
        assertTrue(OrchestratedModelSpec.FLASH_3_8.supportsSamplingParams)
        assertTrue(OrchestratedModelSpec.FLASH_3_5_LITE.supportsSamplingParams)
    }

    @Test
    fun `Stage 1 HybridRetriever ranks matching gold headlines above unrelated tech headlines`() {
        val retriever = HybridRetriever(embedder = DeterministicEmbedder(16), kRrf = 60)
        retriever.index(
            mapOf(
                "DOC-1" to "Gold XAUUSD surges past key resistance on central bank bullion demand",
                "DOC-2" to "NVDA announces next-generation AI datacenter GPU architecture",
                "DOC-3" to "Rupiah steadies ahead of Bank Indonesia policy meeting",
                "DOC-4" to "Bitcoin ETF inflows accelerate across institutional desks"
            )
        )

        val results = retriever.search("gold xauusd bullion resistance", topK = 2)
        assertEquals(2, results.size)
        assertEquals("DOC-1", results.first().docId)
        assertTrue(results.first().rrfScore > results[1].rrfScore)
    }

    @Test
    fun `Stage 2 AttentionMoEBlock routes top-2 experts with valid normalized probabilities`() {
        val embedder = DeterministicEmbedder(16)
        val inputs = listOf(
            embedder.embed("Analyze NVDA trend and catalysts"),
            embedder.embed("NVDA semiconductor demand rises 24 percent")
        )
        val block = AttentionMoEBlock(dModel = 16, dHidden = 24, topK = 2)
        val out = block.forward(inputs, AnalysisTaskType.SMART_SUMMARY)

        assertEquals(2, out.contextualReps.size)
        assertEquals(2, out.routedExperts.size)
        assertEquals(1.0, out.queryAttentionWeights.sum(), 1e-4)
        assertEquals(1.0, out.expertGateWeights.values.sum(), 1e-4)
    }

    @Test
    fun `Stage 3 MCTSReasoningEngine and Stage 4 NucleusTextSynthesizer produce verified chains in ID and EN`() {
        val headlines = listOf(
            MarketHeadline(
                id = "h1",
                title = "Gold bullion rises on safe-haven flows",
                url = "https://example.com/gold",
                publishedTimeLabel = "10m",
                source = "",
                sentiment = NewsSentiment.BULLISH,
                relatedSymbol = "XAUUSD",
                topic = NewsTopic.COMMODITIES_GOLD
            )
        )
        val goldAsset = SymbolResolver.POPULAR_ASSETS_INDEX.first { it.symbol == "XAUUSD" }
        val snapshots = mapOf(
            goldAsset.tvSymbol to MarketAssetSnapshot(
                asset = goldAsset,
                lastPrice = 2785.5,
                previousClose = 2750.0,
                changePercent = 1.29,
                sparklineCloses = listOf(2740.0, 2765.0, 2785.5),
                dailyCandles = emptyList()
            )
        )

        val enResult = MetaAlgorithmEngine.runPipeline(
            rawQuery = "uh check XAUUSD smart summary today",
            taskType = AnalysisTaskType.SMART_SUMMARY,
            headlines = headlines,
            snapshots = snapshots,
            language = AppLanguage.EN,
            targetAssetSymbol = "XAUUSD"
        )
        val idResult = MetaAlgorithmEngine.runPipeline(
            rawQuery = "tolong analisa emas XAUUSD hari ini",
            taskType = AnalysisTaskType.SMART_SUMMARY,
            headlines = headlines,
            snapshots = snapshots,
            language = AppLanguage.ID,
            targetAssetSymbol = "XAUUSD"
        )

        assertEquals("check XAUUSD smart summary today", enResult.cleanQuery)
        assertEquals("English", enResult.targetLanguageDirective)
        assertEquals("Indonesian", idResult.targetLanguageDirective)
        assertTrue(enResult.prmValidityScore in 0.01..1.0)
        assertTrue(enResult.reasoningPath.size >= 3)
        assertTrue(enResult.synthesizedAnchor.isNotBlank())
        assertTrue(idResult.synthesizedAnchor.isNotBlank())

        val enPromptBlock = MetaAlgorithmEngine.buildPromptContextBlock(enResult, AppLanguage.EN)
        val idPromptBlock = MetaAlgorithmEngine.buildPromptContextBlock(idResult, AppLanguage.ID)
        assertTrue(enPromptBlock.contains("TARGET_LANGUAGE: English"))
        assertTrue(idPromptBlock.contains("TARGET_LANGUAGE: Indonesian"))
        assertFalse(enPromptBlock.contains("RPM", ignoreCase = true))
        assertFalse(idPromptBlock.contains("RPM", ignoreCase = true))

        // Direct MCTS + Nucleus unit sanity check
        val embedder = DeterministicEmbedder(16)
        val mcts = MCTSReasoningEngine(embedder = embedder)
        val (path, qVal) = mcts.search(
            query = "Evaluate gold outlook",
            contextVec = embedder.embed("Evaluate gold outlook"),
            retrievedDocs = enResult.retrievedEvidence,
            language = AppLanguage.EN,
            budget = 12
        )
        assertTrue(path.size >= 3)
        assertTrue(qVal > 0.0)

        val synth = NucleusTextSynthesizer(embedder = embedder)
        val (synthText, diags) = synth.generate(
            query = "Evaluate gold outlook",
            memoryMatrix = listOf(embedder.embed("Gold demand strong")),
            language = AppLanguage.EN
        )
        assertTrue(synthText.isNotBlank())
        assertEquals(2, diags.size)
        assertTrue(diags.all { it.nucleusSize >= 1 })
    }

    @Test
    fun `compact prompt context shrinks token footprint and complexity router lightens simple tasks`() {
        val headlines = listOf(
            MarketHeadline(
                id = "h1",
                title = "Gold bullion rises on safe-haven demand",
                url = "https://example.com/gold",
                publishedTimeLabel = "5m",
                source = "",
                sentiment = NewsSentiment.BULLISH,
                relatedSymbol = "XAUUSD",
                topic = NewsTopic.COMMODITIES_GOLD
            )
        )
        val result = MetaAlgorithmEngine.runPipeline(
            rawQuery = "gold price today",
            taskType = AnalysisTaskType.SMART_SUMMARY,
            headlines = headlines,
            snapshots = emptyMap(),
            language = AppLanguage.ID,
            targetAssetSymbol = "XAUUSD"
        )

        val verbose = MetaAlgorithmEngine.buildPromptContextBlock(result, AppLanguage.ID)
        val compact = MetaAlgorithmEngine.buildCompactPromptContextBlock(result, AppLanguage.ID)
        assertTrue(compact.contains("TARGET_LANGUAGE: Indonesian"))
        assertTrue(compact.length < verbose.length)
        assertFalse(compact.contains("RPM", ignoreCase = true))

        val highConvictionSimple = MetaAlgorithmEngine.assessTaskComplexity(
            taskType = AnalysisTaskType.SMART_SUMMARY,
            headlineCount = 1,
            snapshotCount = 1,
            technicalScore = 82
        )
        val ambiguousHeavy = MetaAlgorithmEngine.assessTaskComplexity(
            taskType = AnalysisTaskType.SMART_SUMMARY,
            headlineCount = 6,
            snapshotCount = 5,
            technicalScore = 50
        )
        assertTrue(highConvictionSimple.preferLiteModel)
        assertFalse(ambiguousHeavy.preferLiteModel)
    }

    @Test
    fun `Stage 2 normalized RRF and PageRank prevents PageRank scale overpower on exact query match`() {
        val headlines = listOf(
            MarketHeadline(
                id = "h_fed_generic",
                title = "Federal Reserve FOMC macro liquidity CPI treasury yield update",
                url = "https://example.com/fed1",
                publishedTimeLabel = "5m",
                source = "Bloomberg",
                sentiment = NewsSentiment.NEUTRAL,
                relatedSymbol = "SPX",
                topic = NewsTopic.GLOBAL_ECONOMICS
            ),
            MarketHeadline(
                id = "h_fed_copy",
                title = "Federal Reserve FOMC macro treasury yield inflation briefing",
                url = "https://example.com/fed2",
                publishedTimeLabel = "10m",
                source = "Reuters",
                sentiment = NewsSentiment.NEUTRAL,
                relatedSymbol = "SPX",
                topic = NewsTopic.GLOBAL_ECONOMICS
            ),
            MarketHeadline(
                id = "h_bbca_exact",
                title = "BBCA laba bersih kuartal melonjak dan jadwal dividen final disetujui RUPS",
                url = "https://example.com/bbca",
                publishedTimeLabel = "15m",
                source = "IDX",
                sentiment = NewsSentiment.BULLISH,
                relatedSymbol = "BBCA",
                topic = NewsTopic.MARKET_ANALYSIS
            )
        )
        val result = MetaAlgorithmEngine.runPipeline(
            rawQuery = "BBCA dividen laba bersih RUPS",
            taskType = AnalysisTaskType.LIVE_TOPIC_RESEARCH,
            headlines = headlines,
            snapshots = emptyMap(),
            language = AppLanguage.ID,
            targetAssetSymbol = "BBCA"
        )
        assertTrue(result.retrievedEvidence.isNotEmpty())
        assertTrue(
            "Exact BBCA dividend match should rank first in retrievedEvidence",
            result.retrievedEvidence.first().text.contains("BBCA", ignoreCase = true)
        )
    }
}
