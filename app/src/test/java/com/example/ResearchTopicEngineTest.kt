package com.example

import com.example.data.MarketAssetSnapshot
import com.example.data.MarketHeadline
import com.example.data.NewsSentiment
import com.example.data.NewsTopic
import com.example.data.SymbolResolver
import com.example.domain.ResearchTopicEngine
import com.example.domain.StrategyMode
import com.example.util.AppLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ResearchTopicEngineTest {

    private fun snap(symbol: String, price: Double, changePct: Double): Pair<String, MarketAssetSnapshot> {
        val asset = SymbolResolver.POPULAR_ASSETS_INDEX.first { it.symbol == symbol }
        return asset.tvSymbol to MarketAssetSnapshot(
            asset = asset,
            lastPrice = price,
            previousClose = price / (1.0 + changePct / 100.0),
            changePercent = changePct,
            sparklineCloses = listOf(price * 0.98, price * 0.99, price),
            dailyCandles = emptyList()
        )
    }

    @Test
    fun `buildLiveResearchOverview integrates live snapshots news and algo signals`() {
        val snapshots = mapOf(
            snap("SPX", 5840.25, 0.85),
            snap("NDX", 20450.50, 1.40),
            snap("IHSG", 7290.10, -0.35),
            snap("NVDA", 142.80, 3.60),
            snap("XAUUSD", 2745.40, 1.15),
            snap("BTC", 94200.00, 2.75),
            snap("BBCA", 10250.0, 0.50)
        )

        val headlines = listOf(
            MarketHeadline(
                id = "m1",
                title = "S&P 500 edges higher as breadth broadens across cyclicals",
                url = "https://example.com/m1",
                publishedTimeLabel = "15m",
                source = "Reuters",
                sentiment = NewsSentiment.BULLISH,
                topic = NewsTopic.MARKET_ANALYSIS
            ),
            MarketHeadline(
                id = "t1",
                title = "NVIDIA accelerates Blackwell AI server shipments",
                url = "https://example.com/t1",
                publishedTimeLabel = "25m",
                source = "Bloomberg",
                sentiment = NewsSentiment.BULLISH,
                topic = NewsTopic.TECH_TRENDS
            ),
            MarketHeadline(
                id = "e1",
                title = "Federal Reserve minutes weigh steady rate trajectory",
                url = "https://example.com/e1",
                publishedTimeLabel = "40m",
                source = "CNBC",
                sentiment = NewsSentiment.NEUTRAL,
                topic = NewsTopic.GLOBAL_ECONOMICS
            ),
            MarketHeadline(
                id = "g1",
                title = "Gold holds near record highs on central bank bullion buying",
                url = "https://example.com/g1",
                publishedTimeLabel = "50m",
                source = "Kitco",
                sentiment = NewsSentiment.BULLISH,
                topic = NewsTopic.COMMODITIES_GOLD
            )
        )

        val overview = ResearchTopicEngine.buildLiveResearchOverview(
            snapshots = snapshots,
            headlines = headlines,
            usdToIdrRate = 16_420.0,
            strategyMode = StrategyMode.TRADING,
            language = AppLanguage.ID
        )

        assertEquals(7, overview.trackedAssetCount)
        assertEquals(6, overview.advancingCount)
        assertEquals(4, overview.headlineCount)
        assertEquals(4, overview.topics.size)
        assertEquals("NVDA", overview.topGainerSymbol)
        assertEquals("IHSG", overview.topLoserSymbol)

        val regimeTopic = overview.topics[0]
        assertEquals(NewsTopic.MARKET_ANALYSIS, regimeTopic.topic)
        assertTrue(regimeTopic.title.contains("${overview.fearAndGreed.score}/100"))
        assertTrue(regimeTopic.aiPrompt.contains("S&P 500 +0.85%"))
        assertTrue(regimeTopic.aiPrompt.contains("breadth"))
        assertTrue(regimeTopic.catalystSnippet.startsWith("Berdasarkan berita hari ini"))
        assertEquals("", regimeTopic.headlineSource)

        val techTopic = overview.topics[1]
        assertEquals(NewsTopic.TECH_TRENDS, techTopic.topic)
        assertTrue(techTopic.title.contains("NVDA"))
        assertTrue(techTopic.algoSignalBadge.contains("Breakout"))
        assertTrue(techTopic.aiPrompt.contains("Blackwell AI"))
        assertTrue(techTopic.aiPrompt.length < 220)

        val econTopic = overview.topics[2]
        assertEquals(NewsTopic.GLOBAL_ECONOMICS, econTopic.topic)
        assertTrue(econTopic.title.contains("Federal Reserve"))
        assertTrue(econTopic.aiPrompt.contains("16,420"))
        assertTrue(!econTopic.catalystSnippet.contains("CNBC"))

        val crossTopic = overview.topics[3]
        assertTrue(crossTopic.title.contains("Emas Dunia"))
        assertTrue(crossTopic.title.contains("Bitcoin"))
        assertTrue(crossTopic.aiPrompt.contains("XAU/USD"))
        assertTrue(crossTopic.aiPrompt.contains("Bitcoin"))
        assertTrue(crossTopic.aiPrompt.length < 220)

        overview.topics.forEach { topic ->
            assertEquals("", topic.headlineSource)
            assertTrue(!topic.catalystSnippet.contains("Reuters"))
            assertTrue(!topic.catalystSnippet.contains("Bloomberg"))
            assertTrue(!topic.catalystSnippet.contains("CNBC"))
            assertTrue(!topic.catalystSnippet.contains("Kitco"))
        }
    }

    @Test
    fun `buildQuantitativeAiContext includes fear greed subscores breadth gainers and benchmarks`() {
        val snapshots = mapOf(
            snap("XAUUSD", 2710.0, 0.90),
            snap("SPX", 5800.0, -0.40),
            snap("BTC", 91500.0, 1.80),
            snap("NVDA", 139.5, 2.45),
            snap("OIL", 71.20, -1.10)
        )

        val contextEn = ResearchTopicEngine.buildQuantitativeAiContext(
            snapshots = snapshots,
            headlines = emptyList(),
            usdToIdrRate = 16_380.0,
            strategyMode = StrategyMode.INVESTING,
            language = AppLanguage.EN
        )

        assertTrue(contextEn.contains("Algorithmic Fear & Greed Index"))
        assertTrue(contextEn.contains("Momentum="))
        assertTrue(contextEn.contains("Breadth="))
        assertTrue(contextEn.contains("3 advancing / 2 declining"))
        assertTrue(contextEn.contains("Active Strategy Mode: INVESTING"))
        assertTrue(contextEn.contains("IDR 16380"))
        assertTrue(contextEn.contains("Live Top Gainers: NVDA +2.45%"))
        assertTrue(contextEn.contains("Live Top Losers: OIL -1.10%"))
        assertTrue(contextEn.contains("XAUUSD"))
        assertTrue(contextEn.contains("SPX"))

        val contextId = ResearchTopicEngine.buildQuantitativeAiContext(
            snapshots = snapshots,
            headlines = emptyList(),
            usdToIdrRate = 16_380.0,
            strategyMode = StrategyMode.INVESTING,
            language = AppLanguage.ID
        )

        assertTrue(contextId.contains("Indikator Fear & Greed Algoritmik"))
        assertTrue(contextId.contains("3 naik / 2 turun"))
        assertTrue(contextId.contains("Mode Strategi Aktif: INVESTING"))
        assertTrue(contextId.contains("Rp 16380"))
        assertTrue(contextId.contains("Top Gainers Live: NVDA +2.45%"))
        assertTrue(contextId.contains("Top Losers Live: OIL -1.10%"))
    }
}
