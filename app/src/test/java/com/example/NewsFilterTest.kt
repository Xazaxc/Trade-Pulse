package com.example

import com.example.data.AssetCategory
import com.example.data.MarketDataRepository
import com.example.data.MarketHeadline
import com.example.data.NewsSentiment
import com.example.data.NewsSortOrder
import com.example.data.NewsTopic
import com.example.data.SymbolResolver
import com.example.data.classifyNewsTopic
import com.example.data.extractResearchSearchPlan
import com.example.data.filterAndSortHeadlines
import com.example.data.inferRelatedSymbolFromHeadline
import com.example.data.isDirectArticleUrl
import com.example.data.scoreHeadlineForQuery
import com.example.util.AppLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NewsFilterTest {

    @Test
    fun `classifyNewsTopic accurately categorizes Market Analysis Tech Trends and Global Economics`() {
        assertEquals(
            NewsTopic.TECH_TRENDS,
            classifyNewsTopic(
                title = "Nvidia AI chip demand surges as semiconductor data center spending accelerates",
                excerpt = "GPU supply and artificial intelligence software growth lead tech trends."
            )
        )
        assertEquals(
            NewsTopic.GLOBAL_ECONOMICS,
            classifyNewsTopic(
                title = "Federal Reserve signals cautious interest rate path amid sticky CPI inflation",
                excerpt = "Treasury yields and central bank policy shape global economy outlook."
            )
        )
        assertEquals(
            NewsTopic.MARKET_ANALYSIS,
            classifyNewsTopic(
                title = "S&P 500 earnings season beats analyst valuation targets after Wall Street rally",
                excerpt = "Stock dividend growth and technical breakout lift market outlook."
            )
        )
        assertEquals(
            NewsTopic.COMMODITIES_GOLD,
            classifyNewsTopic(
                title = "Gold price hits fresh high on bullion demand while crude oil holds steady",
                excerpt = "XAU/USD and silver rally in commodities trading."
            )
        )
        assertEquals(
            NewsTopic.CRYPTO_DIGITAL,
            classifyNewsTopic(
                title = "Bitcoin and Ethereum gain momentum on institutional blockchain ETF inflows",
                relatedSymbol = "BTC",
                relatedCategory = AssetCategory.CRYPTO
            )
        )
    }

    @Test
    fun `filterAndSortHeadlines filters by topic and sorts by Latest Bullish First and Bearish First`() {
        val sample = listOf(
            MarketHeadline(
                id = "1",
                title = "Tech AI chip rally",
                url = "https://example.com/1",
                publishedTimeLabel = "1h",
                publishedEpochSec = 1000L,
                sentiment = NewsSentiment.BULLISH,
                topic = NewsTopic.TECH_TRENDS
            ),
            MarketHeadline(
                id = "2",
                title = "Tech software slump warning",
                url = "https://example.com/2",
                publishedTimeLabel = "10m",
                publishedEpochSec = 2000L,
                sentiment = NewsSentiment.BEARISH,
                topic = NewsTopic.TECH_TRENDS
            ),
            MarketHeadline(
                id = "3",
                title = "Fed inflation report",
                url = "https://example.com/3",
                publishedTimeLabel = "5m",
                publishedEpochSec = 3000L,
                sentiment = NewsSentiment.NEUTRAL,
                topic = NewsTopic.GLOBAL_ECONOMICS
            )
        )

        val techLatest = filterAndSortHeadlines(sample, NewsTopic.TECH_TRENDS, NewsSortOrder.LATEST)
        assertEquals(listOf("2", "1"), techLatest.map { it.id })

        val techBullishFirst = filterAndSortHeadlines(sample, NewsTopic.TECH_TRENDS, NewsSortOrder.BULLISH_FIRST)
        assertEquals(listOf("1", "2"), techBullishFirst.map { it.id })

        val allBearishFirst = filterAndSortHeadlines(sample, NewsTopic.ALL, NewsSortOrder.BEARISH_FIRST)
        assertEquals(listOf("2", "3", "1"), allBearishFirst.map { it.id })
    }

    @Test
    fun `inferRelatedSymbolFromHeadline matches assets for news logo fallback`() {
        assertEquals("NVDA", inferRelatedSymbolFromHeadline("Nvidia melesat berkat chip AI Blackwell"))
        assertEquals("BTC", inferRelatedSymbolFromHeadline("Bitcoin rally nears record high after ETF inflows"))
        assertEquals("XAUUSD", inferRelatedSymbolFromHeadline("Harga emas Antam dan XAU/USD menguat hari ini"))
        assertEquals("BBCA", inferRelatedSymbolFromHeadline("Saham Bank Central Asia catat rekor laba kuartalan"))
        assertEquals("OIL", inferRelatedSymbolFromHeadline("Harga minyak mentah Brent turun menjelang rapat OPEC"))
    }

    @Test
    fun `decodeGoogleNewsRssUrl extracts direct publisher URL without routing through RSS`() {
        val sampleRss = "https://news.google.com/rss/articles/CBMiKmh0dHBzOi8vd3d3LmNuYmNpbmRvbmVzaWEuY29tL21hcmtldC90ZXN00gEA?oc=5"
        val decoded = MarketDataRepository.GoogleNewsUrlDecoder.decodeGoogleNewsRssUrl(sampleRss)
        assertEquals("https://www.cnbcindonesia.com/market/test", decoded)

        assertNull(
            MarketDataRepository.GoogleNewsUrlDecoder.decodeGoogleNewsRssUrl("https://www.reuters.com/markets/test")
        )
    }

    @Test
    fun `SymbolResolver resolveLogoUrls provides TradingView and website fallback URLs for stocks and ETFs`() {
        SymbolResolver.POPULAR_ASSETS_INDEX.forEach { asset ->
            val urls = SymbolResolver.resolveLogoUrls(asset)
            if (asset.tvLogoId != null) {
                assertTrue("Expected TradingView SVG URL for ${asset.symbol}", urls.any { it.contains("s3-symbol-logo.tradingview.com") })
            }
            if (asset.category == AssetCategory.US_STOCK || asset.category == AssetCategory.IDX_STOCK) {
                assertTrue("Expected Parqet/FMP website fallback for ${asset.symbol}", urls.any { it.contains("assets.parqet.com/logos/symbol") })
            }
        }

        val spy = SymbolResolver.resolveAssetSymbol("SPY")
        assertEquals("SPY", spy.symbol)
        assertTrue(SymbolResolver.resolveLogoUrls(spy).any { it.contains("ssga.com") || it.contains("parqet.com") })

        val spxAlias = SymbolResolver.resolveAssetSymbol("S&P 500")
        assertEquals("SPX", spxAlias.symbol)
        assertTrue(SymbolResolver.DEFAULT_MARKET_LIST_SYMBOLS.containsAll(listOf("SPY", "QQQ", "VOO", "SPX", "DJI")))
    }

    @Test
    fun `extractResearchSearchPlan and scoreHeadlineForQuery prioritize relevant articles and exclude unrelated news`() {
        val goldPlan = extractResearchSearchPlan("Bagaimana prospek harga emas dunia minggu ini?", AppLanguage.ID)
        assertTrue(goldPlan.targetAssets.any { it.symbol == "XAUUSD" })
        assertTrue(goldPlan.yahooQuery.contains("gold", ignoreCase = true))

        val goldHeadline = MarketHeadline(
            id = "g1",
            title = "Harga emas dunia XAU/USD menguat jelang rilis data inflasi AS",
            url = "https://www.reuters.com/markets/commodities/gold-edges-higher-2026",
            publishedTimeLabel = "15m",
            relatedSymbol = "XAUUSD",
            topic = NewsTopic.COMMODITIES_GOLD
        )
        val unrelatedCryptoHeadline = MarketHeadline(
            id = "c1",
            title = "Dogecoin and Solana memes spike in overnight crypto volume",
            url = "https://www.coindesk.com/markets/meme-volume",
            publishedTimeLabel = "10m",
            relatedSymbol = "SOL",
            topic = NewsTopic.CRYPTO_DIGITAL
        )

        assertTrue(scoreHeadlineForQuery(goldHeadline, goldPlan) >= 8)
        assertEquals(0, scoreHeadlineForQuery(unrelatedCryptoHeadline, goldPlan))

        assertTrue(isDirectArticleUrl("https://www.reuters.com/markets/commodities/gold-edges-higher-2026"))
        assertFalse(isDirectArticleUrl("https://news.google.com/rss/articles/CBMiTest"))
        assertFalse(isDirectArticleUrl("https://www.cnbcindonesia.com"))
        assertFalse(isDirectArticleUrl("https://www.cnbcindonesia.com/news"))
        assertFalse(isDirectArticleUrl("https://www.reuters.com/markets/"))
        assertFalse(isDirectArticleUrl("https://consent.google.com/m?continue=https://example.com"))
        assertTrue(isDirectArticleUrl("https://www.cnbcindonesia.com/market/20261205-gold-rally"))
    }
}
