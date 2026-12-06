package com.example

import com.example.data.AssetCategory
import com.example.data.GeminiAiService
import com.example.data.MarketAssetSnapshot
import com.example.data.MarketHeadline
import com.example.data.NewsSentiment
import com.example.data.PortfolioHolding
import com.example.data.ResolvedAsset
import com.example.domain.AdaptiveMlLearningEngine
import com.example.domain.AlgorithmicNlgWriter
import com.example.domain.AutonomousQuantSwarmEngine
import com.example.domain.Candle
import com.example.domain.MlFeedbackCritique
import com.example.domain.PortfolioRebalancingEngine
import com.example.domain.ResearchNlpAndGroundingEngine
import com.example.domain.StrategyMode
import com.example.domain.SwarmExtendedAndReadabilityEngine
import com.example.domain.TechnicalEngine
import com.example.util.AppLanguage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Locale

class CrossDeviceDeterminismAndLmLearningTest {

    private val defaultLocale = Locale.getDefault()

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

    private fun buildTrendingCandles(basePrice: Double, count: Int, drift: Double): List<Candle> {
        return List(count) { idx ->
            val wave = kotlin.math.sin(idx * 0.45) * 1.4
            val p = (basePrice + idx * drift + wave).coerceAtLeast(5.0)
            Candle(
                timestampMillis = 1_700_000_000_000L + idx * 86_400_000L,
                label = "D$idx",
                open = p - 0.35,
                high = p + 1.35,
                low = p - 1.15,
                close = p + 0.45,
                volume = 35_000_000L + (idx % 7) * 1_200_000L
            )
        }
    }

    private fun sampleSnapshots(): Map<String, MarketAssetSnapshot> {
        val nvdaCandles = buildTrendingCandles(110.0, 90, 0.55)
        val goldCandles = buildTrendingCandles(2450.0, 90, 2.10)
        return linkedMapOf(
            nvdaAsset.tvSymbol to MarketAssetSnapshot(
                asset = nvdaAsset,
                lastPrice = nvdaCandles.last().close,
                previousClose = nvdaCandles[nvdaCandles.lastIndex - 1].close,
                changePercent = 2.15,
                sparklineCloses = nvdaCandles.map { it.close },
                dailyCandles = nvdaCandles
            ),
            goldAsset.tvSymbol to MarketAssetSnapshot(
                asset = goldAsset,
                lastPrice = goldCandles.last().close,
                previousClose = goldCandles[goldCandles.lastIndex - 1].close,
                changePercent = 0.85,
                sparklineCloses = goldCandles.map { it.close },
                dailyCandles = goldCandles
            )
        )
    }

    private fun sampleHeadlines(): List<MarketHeadline> = listOf(
        MarketHeadline(
            id = "h1",
            title = "NVIDIA posts record Blackwell datacenter demand and margin expansion",
            url = "https://example.com/nvda-blackwell",
            publishedTimeLabel = "1h ago",
            source = "Reuters",
            relatedSymbol = "NVDA",
            sentiment = NewsSentiment.BULLISH,
            excerpt = "Hyperscaler capex accelerates AI chip shipments across global cloud providers."
        ),
        MarketHeadline(
            id = "h2",
            title = "Gold holds firm as central bank reserves rise amid tariff uncertainty",
            url = "https://example.com/gold-cb",
            publishedTimeLabel = "2h ago",
            source = "Bloomberg",
            relatedSymbol = "XAUUSD",
            sentiment = NewsSentiment.BULLISH,
            excerpt = "Safe-haven inflows continue supporting bullion above key technical support."
        )
    )

    @Before
    fun setUp() {
        AdaptiveMlLearningEngine.resetForTest()
        ResearchNlpAndGroundingEngine.clearCacheForTest()
    }

    @After
    fun tearDown() {
        Locale.setDefault(defaultLocale)
        AdaptiveMlLearningEngine.resetForTest()
        ResearchNlpAndGroundingEngine.clearCacheForTest()
    }

    @Test
    fun coreScoresAndSignals_are100PercentIdenticalAcrossDevicesLocalesOrderAndLocalMlHistory() {
        val snapshotsA = sampleSnapshots()
        val headlinesA = sampleHeadlines()
        val fixedNow = 1_760_000_000_000L
        val holdings = listOf(
            PortfolioHolding(
                id = "h1",
                symbol = nvdaAsset.symbol,
                tvSymbol = nvdaAsset.tvSymbol,
                dataSymbol = nvdaAsset.dataSymbol,
                displayName = nvdaAsset.displayName,
                exchange = nvdaAsset.exchange,
                category = nvdaAsset.category.name,
                quantity = 10.0,
                averagePrice = 120.0
            ),
            PortfolioHolding(
                id = "h2",
                symbol = goldAsset.symbol,
                tvSymbol = goldAsset.tvSymbol,
                dataSymbol = goldAsset.dataSymbol,
                displayName = goldAsset.displayName,
                exchange = goldAsset.exchange,
                category = goldAsset.category.name,
                quantity = 1.0,
                averagePrice = 2400.0
            )
        )
        val customTargets = mapOf(nvdaAsset.tvSymbol to 60.0, goldAsset.tvSymbol to 40.0)

        // Device A: Fresh install, US Locale, natural map & candle order
        Locale.setDefault(Locale.US)
        val nvdaSnapA = snapshotsA.getValue(nvdaAsset.tvSymbol)
        val techA = TechnicalEngine.analyzeTechnicals(
            symbol = "NVDA",
            candles = nvdaSnapA.dailyCandles,
            mode = StrategyMode.TRADING,
            category = nvdaAsset.category,
            language = AppLanguage.ID
        )
        assertNotNull(techA)
        val fgA = TechnicalEngine.computeFearAndGreedIndex(snapshotsA, headlinesA)
        val swarmA = AutonomousQuantSwarmEngine.evaluateSwarm("NVDA", snapshotsA, headlinesA, language = AppLanguage.ID)
        val extA = SwarmExtendedAndReadabilityEngine.evaluateExtendedSignals("NVDA", swarmA, snapshotsA, nowEpochMs = fixedNow)
        val rebalA = PortfolioRebalancingEngine.buildRebalancePlan(holdings, snapshotsA, customTargets, 16_300.0, headlinesA, AppLanguage.ID)

        // Device B: Indonesian Locale, reversed snapshot & headline order, shuffled + duplicated candles,
        // and heavy local ML walk-forward + corpus mutations
        Locale.setDefault(Locale("in", "ID"))
        AdaptiveMlLearningEngine.trainWalkForwardFromHistoricalCandles(snapshotsA, headlinesA)
        AdaptiveMlLearningEngine.learnFromMarketCorpus(headlinesA, snapshotsA, "blackwell datacenter capex")

        val shuffledWithDupCandles = (nvdaSnapA.dailyCandles + nvdaSnapA.dailyCandles.take(5)).reversed()
        val nvdaSnapB = nvdaSnapA.copy(dailyCandles = shuffledWithDupCandles)
        val snapshotsB = linkedMapOf(
            goldAsset.tvSymbol to snapshotsA.getValue(goldAsset.tvSymbol),
            nvdaAsset.tvSymbol to nvdaSnapB
        )
        val headlinesB = headlinesA.reversed()

        val techB = TechnicalEngine.analyzeTechnicals(
            symbol = "NVDA",
            candles = nvdaSnapB.dailyCandles,
            mode = StrategyMode.TRADING,
            category = nvdaAsset.category,
            language = AppLanguage.ID
        )
        assertNotNull(techB)
        val fgB = TechnicalEngine.computeFearAndGreedIndex(snapshotsB, headlinesB)
        val swarmB = AutonomousQuantSwarmEngine.evaluateSwarm("NVDA", snapshotsB, headlinesB, language = AppLanguage.ID)
        val extB = SwarmExtendedAndReadabilityEngine.evaluateExtendedSignals("NVDA", swarmB, snapshotsB, nowEpochMs = fixedNow)
        val rebalB = PortfolioRebalancingEngine.buildRebalancePlan(holdings, snapshotsB, customTargets, 16_300.0, headlinesB, AppLanguage.ID)

        // Exact pillar equality & 100% cross-device score equality
        assertEquals(techA!!.pillars, techB!!.pillars)
        assertEquals(techA.totalScore, techB.totalScore)
        assertEquals(techA.decision, techB.decision)
        assertEquals(techA.indicators.rsi14, techB.indicators.rsi14, 1e-6)
        assertEquals(fgA.score, fgB.score)
        assertEquals(swarmA.swarmBullishPosteriorPct, swarmB.swarmBullishPosteriorPct)
        assertEquals(swarmA.interAgentAgreementPct, swarmB.interAgentAgreementPct)
        assertEquals(extA.calibratedBullishPct, extB.calibratedBullishPct)
        assertEquals(rebalA.marketVolatilityScore, rebalB.marketVolatilityScore)
        assertEquals(rebalA.recommendations.map { it.priorityScore }, rebalB.recommendations.map { it.priorityScore })
    }

    @Test
    fun localLmAndOnlineMl_genuinelyLearnFromCandlesCorpusAndFeedback() {
        val snapshots = sampleSnapshots()
        val headlines = sampleHeadlines()

        val beforeSnap = AdaptiveMlLearningEngine.getCalibrationSnapshot()
        assertEquals(0, beforeSnap.walkForwardBarsTrained)
        assertEquals(0, beforeSnap.learnedVocabularyCount)

        // 1. Causal walk-forward training on real OHLCV history
        val wf = AdaptiveMlLearningEngine.trainWalkForwardFromHistoricalCandles(snapshots, headlines)
        assertTrue("Expected walk-forward training on >=20 historical bars, got ${wf.trainedBars}", wf.trainedBars >= 20)

        // Running again on the exact same candle set must be idempotent (deduplicated)
        val wfSecond = AdaptiveMlLearningEngine.trainWalkForwardFromHistoricalCandles(snapshots, headlines)
        assertEquals(0, wfSecond.trainedBars)

        // 2. Domain corpus & query vocabulary learning directly boosts Local LM Transformer retrieval
        val learnedTokens = AdaptiveMlLearningEngine.learnFromMarketCorpus(
            headlines = headlines,
            snapshots = snapshots,
            queryText = "Bagaimana dampak blackwell hyperscaler capex ke NVDA?"
        )
        assertTrue(learnedTokens.isNotEmpty())
        assertTrue(AdaptiveMlLearningEngine.getLearnedTermBoost("blackwell") > 0.0)

        val candidates = listOf(
            "Blackwell hyperscaler capex drives record datacenter revenue growth for NVIDIA.",
            "General market trading volume remained flat across utility equities today."
        )
        val rankedWithoutBoost = ResearchNlpAndGroundingEngine.rankSentencesTextRankAndTransformer(
            query = "outlook NVDA",
            sentences = candidates,
            useLearnedBoosts = false
        )
        val rankedWithBoost = ResearchNlpAndGroundingEngine.rankSentencesTextRankAndTransformer(
            query = "outlook NVDA",
            sentences = candidates,
            useLearnedBoosts = true
        )
        val scoreBefore = rankedWithoutBoost.first { it.sentence.contains("Blackwell") }.fusedScore
        val scoreAfter = rankedWithBoost.first { it.sentence.contains("Blackwell") }.fusedScore
        assertTrue("Learned Local LM boost should lift Blackwell sentence score ($scoreBefore -> $scoreAfter)", scoreAfter > scoreBefore)

        // 3. User feedback trains global response style preference in AlgorithmicNlgWriter
        repeat(3) {
            AdaptiveMlLearningEngine.applyUserFeedbackUpdate(
                query = "analisis saham nvda",
                predictedIntent = "SINGLE_ASSET",
                chosenDepth = AlgorithmicNlgWriter.ResponseDepthProfile.BALANCED.name,
                isHelpful = false,
                critiqueCode = MlFeedbackCritique.TOO_LONG.code
            )
        }
        val inferredProfile = AlgorithmicNlgWriter.inferResponseDepthProfile(
            question = "prospek emas hari ini",
            angle = com.example.domain.QuestionAngle.OUTLOOK_FORECAST
        )
        assertEquals(AlgorithmicNlgWriter.ResponseDepthProfile.SHORT_DIRECT, inferredProfile)

        val afterSnap = AdaptiveMlLearningEngine.getCalibrationSnapshot()
        assertTrue(afterSnap.evaluatedEpisodes >= wf.trainedBars)
        assertTrue(afterSnap.learnedVocabularyCount > 0)
        val badge = AdaptiveMlLearningEngine.formatCompactStatusBadge(AppLanguage.ID, afterSnap)
        assertTrue(badge.contains("Kalibrasi"))
        assertTrue(badge.contains("data"))
        assertFalse(badge.contains("ML", ignoreCase = true))
    }

    @Test
    fun researchReport_hasCleanGemmaVerificationWithoutStackedRoboticTails() {
        val snapshots = sampleSnapshots()
        val headlines = sampleHeadlines()
        val service = GeminiAiService()

        val report = service.generateAlgorithmicResearchReport(
            question = "Bagaimana prospek NVDA minggu ini?",
            liveMarketContext = "NVDA +2.15%",
            liveHeadlines = headlines,
            language = AppLanguage.ID,
            snapshots = snapshots
        )

        assertTrue(report.contains("NVDA"))
        assertFalse("Should not append old Konsensus Kuantitatif tail", report.contains("Konsensus Kuantitatif"))
        assertFalse("Should not append old Fusi Gemma-LM boilerplate tail", report.contains("Fusi Gemma-LM:"))
        assertFalse("Should not leak Node- jargon", report.contains("Node-"))
        assertFalse("Should not leak Tahap jargon", report.contains("Tahap "))
        assertFalse("Should not leak Machine Learning jargon", report.contains("Machine Learning", ignoreCase = true))

        // Must end cleanly on the follow-up question rather than dangling blocks after '?'
        val trimmed = report.trim()
        assertTrue("Research answer should finish cleanly on the closing follow-up question: $trimmed", trimmed.endsWith("?"))
    }
}
