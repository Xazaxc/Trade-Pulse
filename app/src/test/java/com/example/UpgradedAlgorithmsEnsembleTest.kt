package com.example

import com.example.data.GroundedSource
import com.example.data.MarketAssetSnapshot
import com.example.data.MarketHeadline
import com.example.data.NewsSentiment
import com.example.data.NewsTopic
import com.example.data.PortfolioHolding
import com.example.data.SymbolResolver
import com.example.domain.AdaptiveMlLearningEngine
import com.example.domain.AlgorithmicNlgWriter
import com.example.domain.Candle
import com.example.domain.ClassicalMlEnsemble
import com.example.domain.PortfolioPatternAndCollabEngine
import com.example.domain.PortfolioRebalancingEngine
import com.example.domain.ResearchNlpAndGroundingEngine
import com.example.domain.candlestick.CandlestickProjectionPipeline
import com.example.domain.candlestick.TimeSeriesForecastEnsemble
import com.example.util.AppLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

class UpgradedAlgorithmsEnsembleTest {

    @Before
    fun setUp() {
        ResearchNlpAndGroundingEngine.clearCacheForTest()
    }

    private fun buildTrendCandles(
        count: Int = 60,
        startPrice: Double = 100.0,
        driftPerBar: Double = 0.65,
        noiseAmp: Double = 0.35
    ): List<Candle> {
        var price = startPrice
        return List(count) { i ->
            val wave = sin(i * 0.4) * noiseAmp
            val open = price
            val close = max(2.0, price + driftPerBar + wave)
            val high = max(open, close) + 0.45
            val low = max(1.0, min(open, close) - 0.45)
            price = close
            Candle(
                timestampMillis = 1_760_000_000_000L + i * 86_400_000L,
                label = "D$i",
                open = open,
                high = high,
                low = low,
                close = close,
                volume = 1_200_000L + i * 15_000L
            )
        }
    }

    private fun holdingFor(symbol: String, qty: Double, avgPrice: Double): PortfolioHolding {
        val asset = SymbolResolver.POPULAR_ASSETS_INDEX.first { it.symbol == symbol }
        return PortfolioHolding(
            id = "h_$symbol",
            symbol = asset.symbol,
            tvSymbol = asset.tvSymbol,
            dataSymbol = asset.dataSymbol,
            displayName = asset.displayName,
            exchange = asset.exchange,
            category = asset.category.name,
            quantity = qty,
            averagePrice = avgPrice,
            notes = null
        )
    }

    private fun snapshotFor(symbol: String, price: Double, changePct: Double, candles: List<Candle>): Pair<String, MarketAssetSnapshot> {
        val asset = SymbolResolver.POPULAR_ASSETS_INDEX.first { it.symbol == symbol }
        return asset.tvSymbol to MarketAssetSnapshot(
            asset = asset,
            lastPrice = price,
            previousClose = price / (1.0 + changePct / 100.0),
            changePercent = changePct,
            sparklineCloses = candles.takeLast(6).map { it.close },
            dailyCandles = candles
        )
    }

    @Test
    fun `time series ensemble runs ARIMA Prophet Linear Polynomial LSTM and Transformer cleanly`() {
        val bullCandles = buildTrendCandles(count = 64, startPrice = 100.0, driftPerBar = 0.75)
        val bearCandles = buildTrendCandles(count = 64, startPrice = 160.0, driftPerBar = -0.65)

        val bullSummary = TimeSeriesForecastEnsemble.forecast(
            candles = bullCandles,
            atr14 = 1.4,
            horizon = 5,
            language = AppLanguage.ID
        )
        val bearSummary = TimeSeriesForecastEnsemble.forecast(
            candles = bearCandles,
            atr14 = 1.4,
            horizon = 5,
            language = AppLanguage.ID
        )

        assertEquals(5, bullSummary.ensembleStepCloses.size)
        assertTrue(bullSummary.arimaNextClose.isFinite() && bullSummary.arimaNextClose > 0.0)
        assertTrue(bullSummary.prophetNextClose.isFinite() && bullSummary.prophetNextClose > 0.0)
        assertTrue(bullSummary.linearNextClose.isFinite() && bullSummary.linearNextClose > 0.0)
        assertTrue(bullSummary.polynomialNextClose.isFinite() && bullSummary.polynomialNextClose > 0.0)
        assertTrue(bullSummary.lstmNextClose.isFinite() && bullSummary.lstmNextClose > 0.0)
        assertTrue(bullSummary.transformerNextClose.isFinite() && bullSummary.transformerNextClose > 0.0)

        assertTrue(
            "Expected bullish ensemble (${bullSummary.ensembleBullProb}) > bearish ensemble (${bearSummary.ensembleBullProb})",
            bullSummary.ensembleBullProb > bearSummary.ensembleBullProb
        )
        assertTrue(bullSummary.summaryId.contains("ARIMA"))
        assertTrue(bullSummary.summaryId.contains("Prophet"))
        assertTrue(bullSummary.summaryId.contains("Transformer"))

        val forecast = CandlestickProjectionPipeline.run(
            rawCandles = bullCandles,
            support = bullCandles.takeLast(20).minOf { it.low },
            resistance = bullCandles.takeLast(20).maxOf { it.high },
            decimals = 2,
            language = AppLanguage.ID
        )
        assertNotNull(forecast.timeSeriesEnsemble)
        assertTrue(forecast.ghostCandles.size == 5)
    }

    @Test
    fun `classical ML ensemble separates bullish and bearish multi-feature states`() {
        val bullFeatures = AdaptiveMlLearningEngine.buildMarketFeatureVector(
            kalmanVelPct = 2.4,
            hurstH = 0.68,
            ouZScore = -1.2,
            smartMoneyFlow = 0.65,
            vpinToxicity = 0.22,
            nlpPolarity = 0.72,
            hawkesIntensity = 0.70,
            rsi14 = 58.0,
            garchAnnVolPct = 18.0
        )
        val bearFeatures = AdaptiveMlLearningEngine.buildMarketFeatureVector(
            kalmanVelPct = -2.8,
            hurstH = 0.66,
            ouZScore = 1.6,
            smartMoneyFlow = -0.68,
            vpinToxicity = 0.82,
            nlpPolarity = -0.70,
            hawkesIntensity = 0.75,
            rsi14 = 74.0,
            garchAnnVolPct = 55.0
        )

        val bullSnap = snapshotFor("NVDA", 142.0, 2.4, buildTrendCandles(40, 115.0, 0.7)).second
        val bearSnap = snapshotFor("NVDA", 112.0, -2.5, buildTrendCandles(40, 145.0, -0.7)).second

        val bullReport = ClassicalMlEnsemble.evaluate(bullFeatures, bullSnap)
        val bearReport = ClassicalMlEnsemble.evaluate(bearFeatures, bearSnap)

        assertTrue(bullReport.logisticRegressionProbPct in 8..92)
        assertTrue(bullReport.randomForestProbPct in 8..92)
        assertTrue(bullReport.xgboostProbPct in 8..92)
        assertTrue(bullReport.lstmSequenceProbPct in 8..92)
        assertTrue(bullReport.transformerProbPct in 8..92)
        assertTrue(bullReport.agreementPct in 55..98)
        assertTrue(
            "Expected bullish blended prob (${bullReport.blendedProbPct}) > bearish (${bearReport.blendedProbPct})",
            bullReport.blendedProbPct > bearReport.blendedProbPct
        )
    }

    @Test
    fun `portfolio Apriori FP-Growth and Collaborative Filtering suggest unheld complements`() {
        val nvdaCandles = buildTrendCandles(30, 120.0, 0.4)
        val bbcaCandles = buildTrendCandles(30, 9500.0, 25.0)
        val snapshots = mapOf(
            snapshotFor("NVDA", 132.0, 1.8, nvdaCandles),
            snapshotFor("BBCA", 10250.0, 0.9, bbcaCandles)
        )
        val holdings = listOf(
            holdingFor("NVDA", 15.0, 118.0),
            holdingFor("BBCA", 1000.0, 9800.0)
        )

        val suggestions = PortfolioPatternAndCollabEngine.recommendComplements(
            holdings = holdings,
            snapshots = snapshots,
            currentWeightsBySymbol = mapOf("NVDA" to 0.65, "BBCA" to 0.35),
            maxSuggestions = 3
        )
        assertTrue("Expected Apriori + Collab suggestions", suggestions.isNotEmpty())
        val heldSet = setOf("NVDA", "BBCA")
        suggestions.forEach { item ->
            assertFalse("Should not suggest already held ${item.asset.symbol}", item.asset.symbol in heldSet)
            assertTrue(item.aprioriConfidencePct in 0..99)
            assertTrue(item.collabSimilarityPct in 0..99)
            assertTrue(item.combinedScore in 1..99)
            assertTrue(item.reasonId.isNotBlank() && item.reasonEn.isNotBlank())
        }

        val plan = PortfolioRebalancingEngine.buildRebalancePlan(
            holdings = holdings,
            snapshots = snapshots,
            customTargets = mapOf("NVDA" to 0.55, "BBCA" to 0.45),
            usdToIdrRate = 16_300.0,
            language = AppLanguage.ID
        )
        assertTrue(plan.complementarySuggestions.isNotEmpty())
    }

    @Test
    fun `research NLP engine normalizes equivalent phrasings and caches consistently`() {
        val bbcaCandles = buildTrendCandles(30, 9500.0, 30.0)
        val snapshots = mapOf(snapshotFor("BBCA", 10_400.0, 1.4, bbcaCandles))

        val sigA = ResearchNlpAndGroundingEngine.buildCanonicalSignature(
            question = "prospek BBCA hari ini",
            snapshots = snapshots,
            focusedHeadline = null,
            language = AppLanguage.ID,
            depthOverride = AlgorithmicNlgWriter.ResponseDepthProfile.BALANCED
        )
        val sigB = ResearchNlpAndGroundingEngine.buildCanonicalSignature(
            question = "bagaimana prospek saham BBCA sekarang?",
            snapshots = snapshots,
            focusedHeadline = null,
            language = AppLanguage.ID,
            depthOverride = AlgorithmicNlgWriter.ResponseDepthProfile.BALANCED
        )
        assertEquals(sigA.key, sigB.key)

        ResearchNlpAndGroundingEngine.putCachedReport(
            signatureKey = sigA.key,
            text = "1. Ringkasan BBCA\nMomentum terjaga di atas EMA20.",
            sources = listOf(GroundedSource("CNBC Indonesia", "https://example.com/bbca")),
            usedCloudAi = true,
            engineLabel = "Gemini 3.8 Flash + Search Grounding"
        )
        val hit = ResearchNlpAndGroundingEngine.getCachedReport(sigB.key)
        assertNotNull(hit)
        assertEquals("Gemini 3.8 Flash + Search Grounding", hit?.engineLabel)

        val headlines = listOf(
            MarketHeadline(
                id = "1",
                title = "Bank BCA catat kenaikan laba kuartalan ditopang ekspansi kredit korporasi",
                url = "https://example.com/bbca-1",
                publishedTimeLabel = "1j lalu",
                source = "Kontan",
                sentiment = NewsSentiment.BULLISH,
                topic = NewsTopic.MARKET_ANALYSIS,
                relatedSymbol = "BBCA",
                excerpt = "Kredit korporasi tumbuh dua digit dengan rasio dana murah CASA tetap kuat."
            ),
            MarketHeadline(
                id = "2",
                title = "Margin bunga bersih perbankan besar tetap stabil di tengah likuiditas ketat",
                url = "https://example.com/bbca-2",
                publishedTimeLabel = "2j lalu",
                source = "Bisnis",
                sentiment = NewsSentiment.NEUTRAL,
                topic = NewsTopic.MARKET_ANALYSIS,
                relatedSymbol = "BBCA",
                excerpt = "Investor mencermati kualitas aset dan pertumbuhan fee-based income."
            )
        )
        val digest = ResearchNlpAndGroundingEngine.condenseWithBartT5Style(
            query = "prospek BBCA",
            headlines = headlines,
            focusedHeadline = headlines.first(),
            language = AppLanguage.ID,
            maxSentences = 2
        )
        assertTrue(digest.isNotBlank())
        assertTrue(digest.endsWith("."))
    }

    @Test
    fun `market risk appetite grammar finishes sentences without mid-word truncation`() {
        val snapshots = mapOf(
            snapshotFor("SPX", 5980.0, 0.8, buildTrendCandles(30, 5800.0, 4.0)),
            snapshotFor("NDX", 20950.0, 1.2, buildTrendCandles(30, 20200.0, 20.0)),
            snapshotFor("BBCA", 10200.0, 0.6, buildTrendCandles(30, 9900.0, 10.0)),
            snapshotFor("XAUUSD", 2680.0, -0.3, buildTrendCandles(30, 2650.0, 0.5))
        )
        val headlines = listOf(
            MarketHeadline(
                id = "m1",
                title = "Wall Street menguat setelah imbal hasil obligasi AS melandai",
                url = "https://example.com/wallstreet-1",
                publishedTimeLabel = "30m ago",
                source = "Reuters",
                sentiment = NewsSentiment.BULLISH,
                topic = NewsTopic.GLOBAL_ECONOMICS
            )
        )
        val indexSnapshots = listOf("SPX", "NDX", "XAUUSD").map { sym ->
            val asset = SymbolResolver.POPULAR_ASSETS_INDEX.first { it.symbol == sym }
            asset to snapshots[asset.tvSymbol]
        }

        val reportId = AlgorithmicNlgWriter.writeMarketSentimentReport(
            headlines = headlines,
            indexSnapshots = indexSnapshots,
            allSnapshots = snapshots,
            language = AppLanguage.ID
        )
        assertFalse(
            "Indonesian risk appetite summary must not end with ellipsis truncation: ${reportId.summary}",
            reportId.summary.contains("...")
        )
        assertTrue(reportId.summary.trim().endsWith("."))
        assertTrue(reportId.indices.isNotEmpty())

        val reportEn = AlgorithmicNlgWriter.writeMarketSentimentReport(
            headlines = headlines,
            indexSnapshots = indexSnapshots,
            allSnapshots = snapshots,
            language = AppLanguage.EN
        )
        assertFalse(
            "English risk appetite summary must not end with ellipsis truncation: ${reportEn.summary}",
            reportEn.summary.contains("...")
        )
        assertTrue(reportEn.summary.trim().endsWith("."))
    }
}
