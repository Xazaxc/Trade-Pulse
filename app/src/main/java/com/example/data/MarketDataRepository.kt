package com.example.data

import android.content.Context
import android.util.Log
import com.example.data.local.CachedMarketSnapshotEntity
import com.example.data.local.HistoricalCandleEntity
import com.example.data.local.MarketCacheDao
import com.example.data.local.TradePulseDatabase
import com.example.data.local.UserHoldingDao
import com.example.domain.Candle
import com.example.util.AppLanguage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

enum class ChartTimeframe(
    val label: String,
    val yahooRange: String,
    val yahooInterval: String,
    val binanceInterval: String,
    val binanceLimit: Int,
    val bucketDurationMs: Long,
    val isIntraday: Boolean
) {
    D1("1D", "1d", "5m", "15m", 96, 15L * 60_000L, true),
    W1("1W", "5d", "30m", "1h", 168, 60L * 60_000L, true),
    M1("1M", "1mo", "1h", "4h", 180, 4L * 3_600_000L, true),
    M6("6M", "6mo", "1d", "1d", 180, 86_400_000L, false),
    Y1("1Y", "1y", "1d", "1d", 365, 86_400_000L, false),
    ALL("ALL", "5y", "1wk", "1w", 260, 7L * 86_400_000L, false)
}

data class MarketAssetSnapshot(
    val asset: ResolvedAsset,
    val lastPrice: Double,
    val previousClose: Double,
    val changePercent: Double,
    val sparklineCloses: List<Double>,
    val dailyCandles: List<Candle>,
    val lastUpdatedMillis: Long = System.currentTimeMillis(),
    val isLoading: Boolean = false,
    val dataSource: String = "LIVE",
    val priceScale: Int = 100
) {
    /**
     * Returns a rich multi-point series for mini-chart sparklines:
     * prefers real intraday closes (>= 4 points with movement), falling back to recent
     * daily candle closes anchored to [lastPrice] so mini-charts never degenerate into a straight 2-point line.
     */
    fun effectiveSparklinePrices(): List<Double> {
        val spark = sparklineCloses.filter { it.isFinite() && it > 0.0 }
        if (spark.size >= 4 && spark.distinct().size >= 2) return spark
        val daily = dailyCandles.takeLast(24).map { it.close }.filter { it.isFinite() && it > 0.0 }
        if (daily.size >= 4 && daily.distinct().size >= 2) {
            return if (lastPrice.isFinite() && lastPrice > 0.0) daily.dropLast(1) + lastPrice else daily
        }
        return when {
            spark.size >= daily.size && spark.size >= 2 -> spark
            daily.size >= 2 -> daily
            else -> spark
        }
    }
}

enum class NewsSentiment {
    BULLISH,
    BEARISH,
    NEUTRAL
}

enum class NewsTopic(val labelId: String, val labelEn: String) {
    ALL("Semua Topik", "All Topics"),
    MARKET_ANALYSIS("Analisis Pasar", "Market Analysis"),
    TECH_TRENDS("Tren Teknologi", "Tech Trends"),
    GLOBAL_ECONOMICS("Ekonomi Global", "Global Economics"),
    COMMODITIES_GOLD("Emas & Komoditas", "Gold & Commodities"),
    CRYPTO_DIGITAL("Kripto", "Crypto")
}

enum class NewsSortOrder(val labelId: String, val labelEn: String) {
    LATEST("Terbaru", "Latest"),
    BULLISH_FIRST("Bullish Dulu", "Bullish First"),
    BEARISH_FIRST("Bearish Dulu", "Bearish First")
}

data class MarketHeadline(
    val id: String,
    val title: String,
    val url: String,
    val publishedTimeLabel: String,
    val source: String = "",
    val publishedEpochSec: Long = 0L,
    val excerpt: String = "",
    val priceImpactNote: String = "",
    val sentiment: NewsSentiment = NewsSentiment.NEUTRAL,
    val relatedSymbol: String = "",
    val topic: NewsTopic = NewsTopic.MARKET_ANALYSIS,
    val imageUrl: String = ""
)

/**
 * Infers the primary matching asset ticker from a headline's title and excerpt so
 * missing article thumbnails can display the matching company/commodity/crypto logo.
 */
fun inferRelatedSymbolFromHeadline(title: String, excerpt: String = ""): String {
    val text = " $title $excerpt ".lowercase()
    val rules: List<Pair<String, List<String>>> = listOf(
        "NVDA" to listOf("nvidia", " nvda "),
        "AAPL" to listOf("apple", " aapl ", "iphone", "ios "),
        "MSFT" to listOf("microsoft", " msft ", "azure"),
        "GOOGL" to listOf("google", "alphabet", " googl ", " goog "),
        "AMZN" to listOf("amazon", " amzn ", " aws "),
        "META" to listOf("meta platforms", "facebook", " instagram", " meta "),
        "TSLA" to listOf("tesla", " tsla "),
        "AMD" to listOf(" amd ", "advanced micro devices"),
        "AVGO" to listOf("broadcom", " avgo "),
        "TSM" to listOf("tsmc", "taiwan semiconductor", " tsm "),
        "NFLX" to listOf("netflix", " nflx "),
        "JPM" to listOf("jpmorgan", "jp morgan", " jpm "),
        "LLY" to listOf("eli lilly", " lly "),
        "ORCL" to listOf("oracle", " orcl "),
        "BTC" to listOf("bitcoin", " btc "),
        "ETH" to listOf("ethereum", " eth ", "ether "),
        "SOL" to listOf("solana", " sol "),
        "XRP" to listOf("ripple", " xrp "),
        "XAUUSD" to listOf("emas", "gold", "xauusd", "xau/usd", "bullion", "logam mulia"),
        "XAGUSD" to listOf("perak", "silver", "xagusd"),
        "OIL" to listOf("minyak mentah", "crude oil", " wti ", "brent", "opec", "harga minyak"),
        "COPPER" to listOf("tembaga", "copper"),
        "NATGAS" to listOf("natural gas", "gas alam"),
        "BBCA" to listOf("bbca", "bank central asia", "bca "),
        "BBRI" to listOf("bbri", "bank rakyat indonesia", "bri "),
        "BMRI" to listOf("bmri", "bank mandiri", "mandiri"),
        "BBNI" to listOf("bbni", "bank negara indonesia", "bni "),
        "TLKM" to listOf("tlkm", "telkom"),
        "ASII" to listOf("asii", "astra international"),
        "ANTM" to listOf("antm", "antam", "aneka tambang"),
        "ADRO" to listOf("adro", "adaro", "alamtri"),
        "BREN" to listOf("bren", "barito renewables"),
        "GOTO" to listOf("goto", "gojek tokopedia"),
        "IHSG" to listOf("ihsg", "idx composite", "bursa efek indonesia"),
        "USDIDR" to listOf("rupiah", "usd/idr", "usdidr", "kurs dolar", "bank indonesia"),
        "NDX" to listOf("nasdaq", " ndx "),
        "SPX" to listOf("s&p 500", "s&p500", "wall street", "dow jones")
    )
    for ((symbol, keywords) in rules) {
        if (keywords.any { text.contains(it) }) return symbol
    }
    return ""
}

/**
 * Pure deterministic topic classifier for market articles across Market Analysis,
 * Tech Trends, Global Economics, Gold & Commodities, and Crypto.
 */
fun classifyNewsTopic(
    title: String,
    excerpt: String = "",
    relatedSymbol: String = "",
    relatedCategory: AssetCategory? = null
): NewsTopic {
    val haystack = "$title $excerpt".lowercase()
    val sym = relatedSymbol.uppercase()

    // 1. Crypto & Digital Assets
    val cryptoScore = countKeywordHits(
        haystack,
        listOf(
            "bitcoin", "btc", "ethereum", "eth", "solana", "sol", "crypto", "kripto",
            "blockchain", "defi", "altcoin", "stablecoin", "binance", "xrp", "dogecoin", "web3"
        )
    ) + if (relatedCategory == AssetCategory.CRYPTO || sym in setOf("BTC", "ETH", "SOL", "BNB", "XRP", "DOGE")) 2 else 0

    // 2. Gold & Global Commodities
    val commoditiesScore = countKeywordHits(
        haystack,
        listOf(
            "gold", "emas", "antam", "xau", "silver", "perak", "xag", "copper", "tembaga",
            "crude oil", "minyak", "brent", "wti", "opec", "commodity", "komoditas",
            "bullion", "logam mulia", "nickel", "nikel", "coal", "batubara", "natural gas"
        )
    ) + if (relatedCategory == AssetCategory.FUTURES || sym in setOf("XAUUSD", "XAGUSD", "COPPER", "OIL", "BRENT", "GOLD")) 2 else 0

    // 3. Tech Trends (AI, Chips, Big Tech, Cloud)
    val techScore = countKeywordHits(
        haystack,
        listOf(
            "ai ", " ai", "artificial intelligence", "kecerdasan buatan", "generative ai", "llm",
            "semiconductor", "semikonduktor", "chip", "gpu", "nvidia", "nvda", "amd",
            "tsmc", "broadcom", "avgo", "apple", "aapl", "microsoft", "msft", "google",
            "alphabet", "meta ", "tesla", "tsla", "cloud", "software", "cybersecurity",
            "robotics", "quantum", "data center", "teknologi", "tech trend", "big tech", "startup"
        )
    ) + if (sym in setOf("NVDA", "AAPL", "MSFT", "GOOGL", "AMZN", "META", "TSLA", "AMD", "AVGO")) 1 else 0

    // 4. Global Economics (Central Banks, Macro, Inflation, FX, Trade Policy)
    val econScore = countKeywordHits(
        haystack,
        listOf(
            "federal reserve", "the fed", "fomc", "interest rate", "suku bunga", "bank indonesia",
            "bi rate", "inflation", "inflasi", "cpi", "pce", "gdp", "pdb", "central bank",
            "bank sentral", "ecb", "boj", "imf", "world bank", "recession", "resesi",
            "tariff", "tarif", "geopolitic", "geopolitik", "treasury", "yield", "bond",
            "obligasi", "unemployment", "payroll", "macro", "makro", "ekonomi", "economy",
            "rupiah", "usd/idr", "usdidr", "kurs", "exchange rate", "forex", "mata uang"
        )
    ) + if (relatedCategory == AssetCategory.FOREX || sym in setOf("USDIDR", "EURUSD")) 2 else 0

    // 5. Market Analysis (Equities, Earnings, Valuation, Technicals, Indices)
    val marketScore = countKeywordHits(
        haystack,
        listOf(
            "stock", "saham", "ihsg", "idx", "s&p", "nasdaq", "dow jones", "earnings",
            "laba", "revenue", "dividend", "dividen", "valuation", "valuasi", "analyst",
            "analis", "target price", "upgrade", "downgrade", "outlook", "rally", "breakout",
            "technical", "teknikal", "bursa", "wall street", "ipo", "buyback", "market"
        )
    )

    val maxScore = maxOf(cryptoScore, commoditiesScore, techScore, econScore, marketScore)
    if (maxScore == 0) return NewsTopic.MARKET_ANALYSIS

    return when (maxScore) {
        techScore -> NewsTopic.TECH_TRENDS
        econScore -> NewsTopic.GLOBAL_ECONOMICS
        commoditiesScore -> NewsTopic.COMMODITIES_GOLD
        cryptoScore -> NewsTopic.CRYPTO_DIGITAL
        else -> NewsTopic.MARKET_ANALYSIS
    }
}

private fun countKeywordHits(text: String, keywords: List<String>): Int {
    var hits = 0
    for (kw in keywords) {
        if (text.contains(kw)) hits++
    }
    return hits
}

/**
 * Pure filter & sort pipeline for MarketHeadline news feed.
 */
fun filterAndSortHeadlines(
    headlines: List<MarketHeadline>,
    topic: NewsTopic,
    sortOrder: NewsSortOrder,
    sentimentFilter: NewsSentiment? = null
): List<MarketHeadline> {
    val topicFiltered = if (topic == NewsTopic.ALL) {
        headlines
    } else {
        headlines.filter { it.topic == topic }
    }
    val sentimentFiltered = if (sentimentFilter == null) {
        topicFiltered
    } else {
        topicFiltered.filter { it.sentiment == sentimentFilter }
    }
    return when (sortOrder) {
        NewsSortOrder.LATEST -> sentimentFiltered.sortedByDescending { it.publishedEpochSec }
        NewsSortOrder.BULLISH_FIRST -> sentimentFiltered.sortedWith(
            compareBy<MarketHeadline> {
                when (it.sentiment) {
                    NewsSentiment.BULLISH -> 0
                    NewsSentiment.NEUTRAL -> 1
                    NewsSentiment.BEARISH -> 2
                }
            }.thenByDescending { it.publishedEpochSec }
        )
        NewsSortOrder.BEARISH_FIRST -> sentimentFiltered.sortedWith(
            compareBy<MarketHeadline> {
                when (it.sentiment) {
                    NewsSentiment.BEARISH -> 0
                    NewsSentiment.NEUTRAL -> 1
                    NewsSentiment.BULLISH -> 2
                }
            }.thenByDescending { it.publishedEpochSec }
        )
    }
}

/**
 * Real-Time Market Data Pipeline backed by Room offline cache.
 * STRICT RULE: Never uses Math.random() or fabricated prices.
 * Sources:
 *  1. Crypto -> Binance Public API (api.binance.com + data-api.binance.vision mirror)
 *  2. USD/IDR -> open.er-api.com + Yahoo Finance IDR=X
 *  3. Global/US/IDX/Gold/Commodities/Indices/Forex -> Yahoo Finance Chart API v8
 *  4. Exotic fallback -> Gemini + Google Search Grounding
 *  5. Offline fallback -> Room local SQLite cache (MarketCacheDao)
 */
class MarketDataRepository(
    context: Context,
    private val geminiAiService: GeminiAiService
) {
    companion object {
        private const val TAG = "MarketDataRepo"
        private const val DAILY_TIMEFRAME_KEY = "DAILY_6M"
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 15; Pixel 9) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Mobile Safari/537.36"
    }

    private val appContext: Context = context.applicationContext

    private val marketCacheDao: MarketCacheDao by lazy {
        TradePulseDatabase.getInstance(appContext).marketCacheDao()
    }

    private val userHoldingDao: UserHoldingDao by lazy {
        TradePulseDatabase.getInstance(appContext).userHoldingDao()
    }

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val request = chain.request()
                val response = chain.proceed(request)
                val contentLen = response.body?.contentLength()?.takeIf { it > 0L } ?: 1_200L
                com.example.data.local.AppTelemetryStore.recordHttpExchange(
                    url = request.url.toString(),
                    approxBytes = contentLen
                )
                response
            }
            .build()
    }

    val tradingViewClient: TradingViewRealtimeClient by lazy {
        TradingViewRealtimeClient(client)
    }

    private val batchSemaphore = Semaphore(permits = 8)
    @Volatile private var lastScheduleSyncMillis: Long = 0L

    private val timeFormatIntraday = ThreadLocal.withInitial { SimpleDateFormat("HH:mm", Locale.US) }
    private val timeFormatIntradayDateTime = ThreadLocal.withInitial { SimpleDateFormat("dd MMM HH:mm", Locale.US) }
    private val timeFormatDate = ThreadLocal.withInitial { SimpleDateFormat("dd MMM", Locale.US) }
    private val timeFormatMonthYear = ThreadLocal.withInitial { SimpleDateFormat("MMM ''yy", Locale.US) }
    private val rssDateFormat = ThreadLocal.withInitial { SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", Locale.US) }

    /**
     * Streams millisecond-latency live price ticks directly from TradingView WebSocket + Global Scanner.
     */
    fun streamRealtimeTradingViewAsset(asset: ResolvedAsset): Flow<TradingViewLiveQuote> =
        tradingViewClient.streamRealtimeAssetTicks(asset)

    /**
     * Streams live TradingView ticks for multiple Global Markets, Indices, Gold & Watchlist assets
     * on a single shared WebSocket session.
     */
    fun streamRealtimeMarketBatch(assets: List<ResolvedAsset>): Flow<TradingViewLiveQuote> =
        tradingViewClient.streamRealtimeMarketBatch(assets)

    /**
     * Fetches real-time quotes directly from TradingView's Global Scanner in a single ~100ms batch request.
     */
    suspend fun fetchTradingViewLiveQuotes(assets: List<ResolvedAsset>): Map<String, TradingViewLiveQuote> =
        tradingViewClient.fetchLiveQuotesBatch(assets)

    fun patchCandlesWithTradingViewQuote(
        candles: List<Candle>,
        quote: TradingViewLiveQuote?,
        bucketDurationMs: Long = 0L,
        newBarLabel: String = "Live"
    ): List<Candle> = tradingViewClient.patchCandlesWithLiveQuote(
        candles = candles,
        quote = quote,
        bucketDurationMs = bucketDurationMs,
        newBarLabel = newBarLabel
    )

    /**
     * Reactive Room Flow of cached market snapshots for instant offline-capable dashboard display.
     */
    fun observeCachedSnapshots(): Flow<Map<String, MarketAssetSnapshot>> = flow {
        val dao = withContext(Dispatchers.IO) { marketCacheDao }
        emitAll(
            dao.observeAllSnapshots().map { entities ->
                entities.associate { entity ->
                    entity.tvSymbol to entity.toSnapshot(dailyCandles = emptyList())
                }
            }
        )
    }

    /**
     * Hydrates cached market snapshots from Room immediately for instant offline / cold-start display.
     */
    suspend fun loadCachedSnapshots(): Map<String, MarketAssetSnapshot> = withContext(Dispatchers.IO) {
        try {
            val entities = marketCacheDao.getAllSnapshots()
            if (entities.isEmpty()) return@withContext emptyMap()
            val candlesBySymbol = marketCacheDao.getAllCandlesForTimeframe(DAILY_TIMEFRAME_KEY)
                .groupBy { it.tvSymbol }
            entities.associate { entity ->
                val daily = candlesBySymbol[entity.tvSymbol]?.map { it.toCandle() }.orEmpty()
                entity.tvSymbol to entity.toSnapshot(dailyCandles = daily)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to load cached snapshots from Room: ${e.message}")
            emptyMap()
        }
    }

    /**
     * Reads previously persisted candles from Room without triggering any network request.
     * Used when reopening an already-analyzed stock so cached technicals load instantaneously.
     */
    suspend fun getCachedCandles(
        tvSymbol: String,
        timeframe: ChartTimeframe? = null
    ): List<Candle> = withContext(Dispatchers.IO) {
        try {
            val tfKey = timeframe?.name ?: DAILY_TIMEFRAME_KEY
            val primary = marketCacheDao.getCandles(tvSymbol, tfKey).map { it.toCandle() }
            if (primary.isNotEmpty()) return@withContext primary
            if (timeframe == null || !timeframe.isIntraday) {
                return@withContext marketCacheDao.getCandles(tvSymbol, DAILY_TIMEFRAME_KEY).map { it.toCandle() }
            }
            emptyList()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to read cached candles for $tvSymbol: ${e.message}")
            emptyList()
        }
    }

    suspend fun fetchUsdToIdrRate(): Double? = withContext(Dispatchers.IO) {
        val usdIdrAsset = SymbolResolver.POPULAR_ASSETS_INDEX.firstOrNull { it.symbol == "USDIDR" }
        if (usdIdrAsset != null) {
            val tvRate = tradingViewClient.fetchLiveQuotesBatch(listOf(usdIdrAsset))[usdIdrAsset.tvSymbol.uppercase()]?.lastPrice
            if (tvRate != null && tvRate.isFinite() && tvRate > 1000.0) {
                return@withContext tvRate
            }
        }
        try {
            val req = Request.Builder()
                .url("https://open.er-api.com/v6/latest/USD")
                .header("User-Agent", USER_AGENT)
                .build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@withContext null
                val json = JSONObject(res.body?.string().orEmpty())
                val rate = json.optJSONObject("rates")?.optDouble("IDR", 0.0) ?: 0.0
                if (rate.isFinite() && rate > 1000.0) rate else null
            }
        } catch (e: Exception) {
            Log.w(TAG, "open.er-api.com USD/IDR fetch failed: ${e.message}")
            null
        }
    }

    suspend fun fetchAssetSnapshot(
        asset: ResolvedAsset,
        includeDailyHistory: Boolean = false,
        preloadedTvQuote: TradingViewLiveQuote? = null
    ): MarketAssetSnapshot? =
        withContext(Dispatchers.IO) {
            var liveSnapshot: MarketAssetSnapshot? = null
            val canonicalTv = asset.tvSymbol.uppercase()

            // Query TradingView directly in parallel with historical candle series
            val tvQuoteDeferred = async(Dispatchers.IO) {
                preloadedTvQuote ?: tradingViewClient.fetchLiveQuotesBatch(listOf(asset))[canonicalTv]
            }

            // 1. Crypto -> Binance Public API (parallel intraday + daily for low latency)
            if (asset.category == AssetCategory.CRYPTO && !asset.binanceSymbol.isNullOrBlank()) {
                val (intraday, daily) = coroutineScope {
                    val intradayDef = async(Dispatchers.IO) { fetchBinanceCandles(asset.binanceSymbol, "15m", 32) }
                    val dailyDef = async(Dispatchers.IO) {
                        fetchBinanceCandles(asset.binanceSymbol, "1d", if (includeDailyHistory) 120 else 3)
                    }
                    intradayDef.await() to dailyDef.await()
                }
                val resolvedDaily = if (daily.isEmpty() && !includeDailyHistory) {
                    fetchBinanceCandles(asset.binanceSymbol, "1d", 120)
                } else daily
                val activeList = if (resolvedDaily.isNotEmpty()) resolvedDaily else intraday
                val lastPrice = intraday.lastOrNull()?.close ?: resolvedDaily.lastOrNull()?.close ?: 0.0
                if (activeList.isNotEmpty() && lastPrice > 0.0) {
                    val prevClose = when {
                        resolvedDaily.size >= 2 -> resolvedDaily[resolvedDaily.lastIndex - 1].close
                        else -> intraday.firstOrNull()?.open ?: lastPrice
                    }
                    val pct = if (prevClose > 0) ((lastPrice - prevClose) / prevClose) * 100.0 else 0.0
                    val spark = (if (intraday.size >= 2) intraday else activeList.takeLast(24)).map { it.close }
                    liveSnapshot = MarketAssetSnapshot(
                        asset = asset,
                        lastPrice = lastPrice,
                        previousClose = prevClose,
                        changePercent = pct,
                        sparklineCloses = spark,
                        dailyCandles = resolvedDaily,
                        dataSource = "BINANCE"
                    )
                }
            }

            // 2. Yahoo Finance Chart API v8 (parallel intraday + daily when history is requested)
            if (liveSnapshot == null) {
                val (yahooIntraday, yahooDailyInitial) = if (includeDailyHistory) {
                    coroutineScope {
                        val intraDef = async(Dispatchers.IO) { fetchYahooChart(asset.dataSymbol, "1d", "15m") }
                        val dailyDef = async(Dispatchers.IO) { fetchYahooChart(asset.dataSymbol, "6mo", "1d") }
                        intraDef.await() to dailyDef.await()
                    }
                } else {
                    val intra = fetchYahooChart(asset.dataSymbol, "1d", "15m")
                    val intraCloses = intra?.candles?.map { it.close }?.filter { it.isFinite() && it > 0.0 }.orEmpty()
                    val needsRicherSpark = intra == null || intraCloses.size < 5 || intraCloses.distinct().size < 2
                    val fallbackSeries = if (needsRicherSpark) {
                        fetchYahooChart(asset.dataSymbol, "5d", "30m")
                            ?: fetchYahooChart(asset.dataSymbol, "1mo", "1d")
                    } else null
                    intra to fallbackSeries
                }
                val yahooDaily = yahooDailyInitial

                val chosenPrice = yahooIntraday?.regularMarketPrice
                    ?: yahooDaily?.regularMarketPrice
                    ?: yahooIntraday?.candles?.lastOrNull()?.close
                    ?: yahooDaily?.candles?.lastOrNull()?.close

                if (chosenPrice != null && chosenPrice > 0.0) {
                    val prevClose = yahooIntraday?.previousClose
                        ?: yahooDaily?.previousClose
                        ?: yahooDaily?.candles?.let { if (it.size >= 2) it[it.lastIndex - 1].close else null }
                        ?: yahooIntraday?.candles?.firstOrNull()?.open
                        ?: chosenPrice

                    val pct = if (prevClose > 0.0) ((chosenPrice - prevClose) / prevClose) * 100.0 else 0.0
                    val intraSpark = yahooIntraday?.candles?.map { it.close }?.filter { it.isFinite() && it > 0.0 }.orEmpty()
                    val dailySpark = yahooDaily?.candles?.takeLast(32)?.map { it.close }?.filter { it.isFinite() && it > 0.0 }.orEmpty()
                    val sparkCloses = when {
                        intraSpark.size >= 5 && intraSpark.distinct().size >= 2 -> intraSpark
                        dailySpark.size >= 4 && dailySpark.distinct().size >= 2 -> dailySpark
                        intraSpark.size >= 2 -> intraSpark
                        dailySpark.size >= 2 -> dailySpark
                        else -> listOf(prevClose, chosenPrice)
                    }

                    liveSnapshot = MarketAssetSnapshot(
                        asset = asset,
                        lastPrice = chosenPrice,
                        previousClose = prevClose,
                        changePercent = pct,
                        sparklineCloses = sparkCloses,
                        dailyCandles = yahooDaily?.candles ?: yahooIntraday?.candles.orEmpty(),
                        dataSource = "YAHOO"
                    )
                }
            }

            // 3. Overlay exact real-time TradingView quote so price, % change, and latest candle match TradingView 1:1
            val tvQuote = tvQuoteDeferred.await()
            if (tvQuote != null && tvQuote.lastPrice > 0.0) {
                val baseSnap = liveSnapshot
                if (baseSnap != null) {
                    val syncedCandles = tradingViewClient.patchCandlesWithLiveQuote(baseSnap.dailyCandles, tvQuote)
                    val baseSpark = baseSnap.effectiveSparklinePrices()
                    val syncedSpark = if (baseSpark.size >= 2) {
                        baseSpark.dropLast(1) + tvQuote.lastPrice
                    } else {
                        listOf(tvQuote.previousClose, tvQuote.lastPrice)
                    }
                    liveSnapshot = baseSnap.copy(
                        lastPrice = tvQuote.lastPrice,
                        previousClose = if (tvQuote.previousClose > 0.0) tvQuote.previousClose else baseSnap.previousClose,
                        changePercent = tvQuote.changePercent,
                        sparklineCloses = syncedSpark,
                        dailyCandles = syncedCandles,
                        lastUpdatedMillis = tvQuote.timestampMillis,
                        dataSource = "TRADINGVIEW",
                        priceScale = tvQuote.priceScale
                    )
                } else {
                    val now = tvQuote.timestampMillis
                    val open = tvQuote.openPrice ?: tvQuote.previousClose
                    val high = tvQuote.highPrice ?: maxOf(open, tvQuote.lastPrice)
                    val low = tvQuote.lowPrice ?: minOf(open, tvQuote.lastPrice)
                    val vol = tvQuote.volume ?: 1L
                    val cachedRoomSnap = runCatching { marketCacheDao.getSnapshotBySymbol(asset.tvSymbol) }.getOrNull()
                    val cachedRoomDaily = runCatching {
                        marketCacheDao.getCandles(asset.tvSymbol, DAILY_TIMEFRAME_KEY).map { it.toCandle() }
                    }.getOrNull().orEmpty()
                    val cachedRoomSpark = cachedRoomSnap?.toSnapshot(dailyCandles = cachedRoomDaily)
                        ?.effectiveSparklinePrices()
                        .orEmpty()
                    val resolvedSpark = if (cachedRoomSpark.size >= 4 && cachedRoomSpark.distinct().size >= 2) {
                        cachedRoomSpark.dropLast(1) + tvQuote.lastPrice
                    } else {
                        tvQuote.buildRealSessionSparkline()
                    }
                    val resolvedDaily = if (cachedRoomDaily.size >= 2) {
                        tradingViewClient.patchCandlesWithLiveQuote(cachedRoomDaily, tvQuote)
                    } else {
                        listOf(Candle(now, "Live", open, high, low, tvQuote.lastPrice, vol))
                    }
                    liveSnapshot = MarketAssetSnapshot(
                        asset = asset,
                        lastPrice = tvQuote.lastPrice,
                        previousClose = tvQuote.previousClose,
                        changePercent = tvQuote.changePercent,
                        sparklineCloses = resolvedSpark,
                        dailyCandles = resolvedDaily,
                        lastUpdatedMillis = now,
                        dataSource = "TRADINGVIEW",
                        priceScale = tvQuote.priceScale
                    )
                }
            }

            // 4. Forex USD/IDR fallback via open.er-api.com if both TradingView & Yahoo failed
            if (liveSnapshot == null && asset.symbol == "USDIDR") {
                val rate = fetchUsdToIdrRate()
                if (rate != null) {
                    val now = System.currentTimeMillis()
                    liveSnapshot = MarketAssetSnapshot(
                        asset = asset,
                        lastPrice = rate,
                        previousClose = rate,
                        changePercent = 0.0,
                        sparklineCloses = listOf(rate, rate),
                        dailyCandles = listOf(Candle(now, "Now", rate, rate, rate, rate, 1L)),
                        dataSource = "ER_API"
                    )
                }
            }

            // Persist real live snapshot & daily historical candles to Room for offline access
            if (liveSnapshot != null) {
                cacheSnapshotInRoom(liveSnapshot, saveDailyHistory = includeDailyHistory)
                return@withContext liveSnapshot
            }

            // 5. Offline Fallback: Return cached snapshot & historical candles from Room if available
            try {
                val cached = marketCacheDao.getSnapshotBySymbol(asset.tvSymbol)
                if (cached != null) {
                    val daily = marketCacheDao.getCandles(asset.tvSymbol, DAILY_TIMEFRAME_KEY).map { it.toCandle() }
                    return@withContext cached.toSnapshot(dailyCandles = daily)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Room offline fallback lookup failed: ${e.message}")
            }

            null
        }

    suspend fun fetchChartCandles(asset: ResolvedAsset, timeframe: ChartTimeframe): List<Candle> =
        withContext(Dispatchers.IO) {
            val canonicalTv = asset.tvSymbol.uppercase()
            val tvQuoteDef = async(Dispatchers.IO) {
                tradingViewClient.fetchLiveQuotesBatch(listOf(asset))[canonicalTv]
                    ?: tradingViewClient.getCachedQuote(canonicalTv)
            }

            var liveCandles: List<Candle> = emptyList()
            val multiDayIntraday = timeframe == ChartTimeframe.W1 || timeframe == ChartTimeframe.M1
            if (asset.category == AssetCategory.CRYPTO && !asset.binanceSymbol.isNullOrBlank()) {
                liveCandles = fetchBinanceCandles(
                    symbol = asset.binanceSymbol,
                    interval = timeframe.binanceInterval,
                    limit = timeframe.binanceLimit,
                    includeDateInIntradayLabel = multiDayIntraday
                )
            }
            if (liveCandles.isEmpty()) {
                val yahoo = fetchYahooChart(
                    dataSymbol = asset.dataSymbol,
                    range = timeframe.yahooRange,
                    interval = timeframe.yahooInterval,
                    includeDateInIntradayLabel = multiDayIntraday
                )
                val primaryCandles = yahoo?.candles.orEmpty()
                liveCandles = when (timeframe) {
                    ChartTimeframe.D1 -> if (primaryCandles.size >= 6) primaryCandles else {
                        fetchYahooChart(asset.dataSymbol, "2d", "15m", includeDateInIntradayLabel = false)?.candles
                            ?.takeIf { it.isNotEmpty() }
                            ?: fetchYahooChart(asset.dataSymbol, "5d", "15m", includeDateInIntradayLabel = true)?.candles
                            ?: primaryCandles
                    }
                    ChartTimeframe.W1 -> if (primaryCandles.size >= 6) primaryCandles else {
                        fetchYahooChart(asset.dataSymbol, "5d", "1h", includeDateInIntradayLabel = true)?.candles
                            ?.takeIf { it.isNotEmpty() }
                            ?: primaryCandles
                    }
                    ChartTimeframe.M1 -> if (primaryCandles.size >= 10) primaryCandles else {
                        fetchYahooChart(asset.dataSymbol, "1mo", "1d", includeDateInIntradayLabel = false)?.candles
                            ?.takeIf { it.isNotEmpty() }
                            ?: primaryCandles
                    }
                    ChartTimeframe.ALL -> primaryCandles.ifEmpty {
                        fetchYahooChart(asset.dataSymbol, "max", "1mo", includeDateInIntradayLabel = false)?.candles.orEmpty()
                    }
                    else -> primaryCandles
                }
            }

            val tvQuote = tvQuoteDef.await()
            if (liveCandles.isNotEmpty()) {
                val syncedCandles = tradingViewClient.patchCandlesWithLiveQuote(
                    candles = liveCandles,
                    quote = tvQuote,
                    bucketDurationMs = timeframe.bucketDurationMs,
                    newBarLabel = "Live"
                )
                cacheCandlesInRoom(asset.tvSymbol, timeframe.name, syncedCandles)
                if (timeframe == ChartTimeframe.M6) {
                    cacheCandlesInRoom(asset.tvSymbol, DAILY_TIMEFRAME_KEY, syncedCandles)
                }
                return@withContext syncedCandles
            }

            // Offline fallback from Room historical candles
            try {
                val cached = marketCacheDao.getCandles(asset.tvSymbol, timeframe.name).map { it.toCandle() }
                    .ifEmpty {
                        marketCacheDao.getCandles(asset.tvSymbol, DAILY_TIMEFRAME_KEY).map { it.toCandle() }
                    }
                tradingViewClient.patchCandlesWithLiveQuote(
                    candles = cached,
                    quote = tvQuote,
                    bucketDurationMs = timeframe.bucketDurationMs,
                    newBarLabel = "Live"
                )
            } catch (_: Exception) {
                emptyList()
            }
        }

    suspend fun fetchMarketBatch(
        assets: List<ResolvedAsset>,
        includeDailyHistory: Boolean = false
    ): Map<String, MarketAssetSnapshot> =
        coroutineScope {
            val uniqueAssets = assets.distinctBy { it.tvSymbol }
            val tvBatchMap = tradingViewClient.fetchLiveQuotesBatch(uniqueAssets)
            val deferred = uniqueAssets.map { asset ->
                async(Dispatchers.IO) {
                    batchSemaphore.withPermit {
                        val preloaded = tvBatchMap[asset.tvSymbol.uppercase()]
                        val snap = fetchAssetSnapshot(
                            asset = asset,
                            includeDailyHistory = includeDailyHistory,
                            preloadedTvQuote = preloaded
                        )
                        if (snap != null) asset.tvSymbol to snap else null
                    }
                }
            }
            deferred.awaitAll().filterNotNull().toMap()
        }

    /**
     * Fetches clean global today's headlines across Market Analysis, Tech Trends, Global Economics,
     * Gold/Commodities, and Crypto in parallel so every topic filter has fresh real articles.
     */
    suspend fun fetchLatestHeadlines(language: AppLanguage = AppLanguage.ID): List<MarketHeadline> =
        withContext(Dispatchers.IO) {
            coroutineScope {
                val marketYahoo = async {
                    fetchYahooNews("stock market earnings S&P 500 IHSG analysis", limit = 6, language = language)
                }
                val techYahoo = async {
                    fetchYahooNews("AI semiconductor Nvidia Apple tech trends", limit = 5, language = language)
                }
                val econYahoo = async {
                    fetchYahooNews("Federal Reserve inflation interest rates global economy", limit = 5, language = language)
                }
                val commoditiesCryptoYahoo = async {
                    fetchYahooNews("gold price XAUUSD oil bitcoin crypto", limit = 5, language = language)
                }
                val rssQuery = if (language == AppLanguage.ID) {
                    "pasar saham IHSG ekonomi global teknologi AI harga emas when:3d"
                } else {
                    "stock market AI tech trends global economy gold crypto today when:3d"
                }
                val rssList = async {
                    fetchGoogleNewsRss(rssQuery, language, limit = 8)
                }
                val directPublisherRss = async {
                    fetchDirectPublisherRssFeeds(language = language, limitPerFeed = 5)
                }

                val combined = directPublisherRss.await() +
                    marketYahoo.await() +
                    techYahoo.await() +
                    econYahoo.await() +
                    commoditiesCryptoYahoo.await() +
                    rssList.await()

                val seen = LinkedHashSet<String>()
                val top = combined
                    .filter { it.title.isNotBlank() && seen.add(it.title.lowercase()) }
                    .sortedByDescending { it.publishedEpochSec }
                    .take(24)
                LiveMarketScheduleTracker.inspectHeadlinesFor235Schedule(top)
                resolveDirectUrlsBatch(top)
            }
        }

    /**
     * Fetches fresh live articles targeted at a specific NewsTopic (for on-demand topic refresh).
     */
    suspend fun fetchHeadlinesForTopic(
        topic: NewsTopic,
        language: AppLanguage
    ): List<MarketHeadline> = withContext(Dispatchers.IO) {
        if (topic == NewsTopic.ALL) return@withContext fetchLatestHeadlines(language)
        val yahooQuery = when (topic) {
            NewsTopic.ALL -> "stock market finance today"
            NewsTopic.MARKET_ANALYSIS -> "stock market earnings outlook analyst S&P 500"
            NewsTopic.TECH_TRENDS -> "artificial intelligence semiconductor chip tech stocks trends"
            NewsTopic.GLOBAL_ECONOMICS -> "Federal Reserve inflation central bank GDP global economy"
            NewsTopic.COMMODITIES_GOLD -> "gold price silver copper crude oil commodities"
            NewsTopic.CRYPTO_DIGITAL -> "bitcoin ethereum crypto blockchain market"
        }
        val rssQuery = when (topic) {
            NewsTopic.ALL -> if (language == AppLanguage.ID) "pasar saham emas ekonomi when:3d" else "stock market economy today when:3d"
            NewsTopic.MARKET_ANALYSIS -> if (language == AppLanguage.ID) "analisis pasar saham IHSG hari ini when:5d" else "stock market analysis outlook today when:5d"
            NewsTopic.TECH_TRENDS -> if (language == AppLanguage.ID) "tren teknologi AI semikonduktor saham teknologi when:5d" else "AI semiconductor tech trends stocks when:5d"
            NewsTopic.GLOBAL_ECONOMICS -> if (language == AppLanguage.ID) "ekonomi global inflasi suku bunga The Fed Bank Indonesia when:5d" else "global economy inflation Federal Reserve interest rates when:5d"
            NewsTopic.COMMODITIES_GOLD -> if (language == AppLanguage.ID) "harga emas dunia minyak tembaga komoditas when:5d" else "gold price oil copper commodities market when:5d"
            NewsTopic.CRYPTO_DIGITAL -> if (language == AppLanguage.ID) "harga bitcoin ethereum kripto hari ini when:5d" else "bitcoin ethereum crypto market news when:5d"
        }
        coroutineScope {
            val yahooDeferred = async { fetchYahooNews(yahooQuery, limit = 6, language = language) }
            val rssDeferred = async { fetchGoogleNewsRss(rssQuery, language, limit = 6) }
            val directDeferred = async { fetchDirectPublisherRssFeeds(language = language, limitPerFeed = 5) }
            val seen = LinkedHashSet<String>()
            val top = (directDeferred.await() + yahooDeferred.await() + rssDeferred.await())
                .map { item ->
                    if (item.topic != topic && topic != NewsTopic.ALL) {
                        val classified = classifyNewsTopic(item.title, item.excerpt, item.relatedSymbol)
                        item.copy(topic = if (classified == NewsTopic.MARKET_ANALYSIS && topic != NewsTopic.MARKET_ANALYSIS) topic else classified)
                    } else item
                }
                .filter { it.title.isNotBlank() && seen.add(it.title.lowercase()) }
                .sortedByDescending { it.publishedEpochSec }
                .take(10)
            resolveDirectUrlsBatch(top)
        }
    }

    /**
     * Fetches live news headlines strictly matching an open-ended user research question.
     */
    suspend fun fetchNewsForQuery(question: String, language: AppLanguage): List<MarketHeadline> =
        withContext(Dispatchers.IO) {
            val plan = extractResearchSearchPlan(question, language)
            coroutineScope {
                val tickerRssJobs = plan.targetAssets.take(2).map { asset ->
                    async {
                        fetchYahooTickerRss(asset.dataSymbol, limit = 8, relatedAsset = asset, language = language)
                    }
                }
                val yahooJob = async {
                    fetchYahooNews(plan.yahooQuery, limit = 10, relatedAsset = plan.targetAssets.firstOrNull(), language = language)
                }
                val rssJob = async {
                    fetchGoogleNewsRss("${plan.rssQuery} when:7d", language, limit = 10, relatedAsset = plan.targetAssets.firstOrNull())
                }

                val combined = tickerRssJobs.awaitAll().flatten() + yahooJob.await() + rssJob.await()
                val seen = LinkedHashSet<String>()
                val deduped = combined
                    .filter { it.title.isNotBlank() && seen.add(it.title.lowercase()) }

                val scored = deduped
                    .map { item -> item to scoreHeadlineForQuery(item, plan) }
                    .sortedWith(
                        compareByDescending<Pair<MarketHeadline, Int>> { it.second }
                            .thenByDescending { it.first.publishedEpochSec }
                    )

                val strictlyRelevant = scored.filter { it.second > 0 }.map { it.first }
                val isSpecificQuery = plan.targetAssets.isNotEmpty() || plan.relevanceKeywords.isNotEmpty()
                val candidates = when {
                    strictlyRelevant.isNotEmpty() -> strictlyRelevant.take(8)
                    !isSpecificQuery -> scored.map { it.first }.take(6)
                    else -> emptyList()
                }

                val resolved = resolveDirectUrlsBatch(candidates)
                // Prefer direct publisher article pages ahead of fallback domains
                val sortedDirectFirst = resolved.sortedByDescending { item ->
                    val score = scoreHeadlineForQuery(item, plan)
                    val directBonus = if (isDirectArticleUrl(item.url)) 3 else 0
                    score + directBonus
                }
                sortedDirectFirst.take(6)
            }
        }

    /**
     * Fetches dedicated, daily-updated news strictly relevant to an individual stock, global gold, commodity, or crypto,
     * complete with article excerpt previews, sentiment classification, and stock-specific price impact context.
     */
    suspend fun fetchAssetNews(asset: ResolvedAsset, language: AppLanguage): List<MarketHeadline> =
        withContext(Dispatchers.IO) {
            val sym = asset.symbol.uppercase()
            val cleanCompany = asset.displayName
                .substringBefore("(")
                .replace(Regex("\\b(Tbk|Persero|Inc\\.?|Corp\\.?|Corporation|Company|Ltd\\.?|PLC|NV|SA)\\b", RegexOption.IGNORE_CASE), "")
                .replace(",", "")
                .trim()

            val yahooQuery = when {
                sym == "XAUUSD" || sym == "GOLD" -> "gold price XAUUSD bullion"
                sym == "XAGUSD" -> "silver price XAGUSD commodity"
                sym == "OIL" || sym == "BRENT" -> "crude oil price energy"
                sym == "USDIDR" -> "USD IDR rupiah exchange rate"
                asset.category == AssetCategory.IDX_STOCK -> "${asset.symbol} $cleanCompany"
                else -> asset.dataSymbol
            }
            val rssQuery = when {
                sym == "XAUUSD" || sym == "GOLD" ->
                    if (language == AppLanguage.ID) "harga emas dunia XAUUSD hari ini when:7d" else "gold price XAUUSD today when:7d"
                sym == "XAGUSD" ->
                    if (language == AppLanguage.ID) "harga perak dunia hari ini when:7d" else "silver price today when:7d"
                sym == "OIL" || sym == "BRENT" ->
                    if (language == AppLanguage.ID) "harga minyak mentah dunia hari ini when:7d" else "crude oil price today when:7d"
                sym == "USDIDR" ->
                    if (language == AppLanguage.ID) "kurs rupiah dolar USD IDR hari ini when:7d" else "USD IDR rupiah today when:7d"
                asset.category == AssetCategory.IDX_STOCK ->
                    if (language == AppLanguage.ID) "saham ${asset.symbol} \"$cleanCompany\" when:14d" else "${asset.symbol} \"$cleanCompany\" Indonesia stock when:14d"
                asset.category == AssetCategory.CRYPTO ->
                    if (language == AppLanguage.ID) "harga ${asset.symbol} $cleanCompany crypto when:7d" else "${asset.symbol} $cleanCompany crypto news when:7d"
                else ->
                    if (language == AppLanguage.ID) "saham ${asset.symbol} $cleanCompany when:7d" else "${asset.symbol} $cleanCompany stock news when:7d"
            }

            val yahooTickerRss = fetchYahooTickerRss(asset.dataSymbol, limit = 8, relatedAsset = asset, language = language)
            val yahooSearchNews = fetchYahooNews(yahooQuery, limit = 6, relatedAsset = asset, language = language)
            val googleRssNews = fetchGoogleNewsRss(rssQuery, language, limit = 8, relatedAsset = asset)

            val combined = if (asset.category == AssetCategory.IDX_STOCK || sym == "XAUUSD" || sym == "GOLD" || sym == "USDIDR") {
                googleRssNews + yahooTickerRss + yahooSearchNews
            } else {
                yahooTickerRss + yahooSearchNews + googleRssNews
            }

            val relevanceTokens = buildAssetRelevanceTokens(asset, cleanCompany)
            val seen = LinkedHashSet<String>()
            val deduped = combined
                .filter { it.title.isNotBlank() && seen.add(it.title.lowercase()) }
                .sortedByDescending { it.publishedEpochSec }

            // Strictly prefer headlines whose title or excerpt specifically mentions this stock/asset
            val strictlyRelevant = deduped.filter { item ->
                val haystack = "${item.title} ${item.excerpt}".lowercase()
                relevanceTokens.any { token -> haystack.contains(token) }
            }

            val chosen = if (strictlyRelevant.size >= 3) strictlyRelevant else (strictlyRelevant + deduped).distinctBy { it.id }
            resolveDirectUrlsBatch(chosen.take(9))
        }

    private val directUrlCache = ConcurrentHashMap<String, String>()

    private suspend fun resolveDirectUrlsBatch(items: List<MarketHeadline>): List<MarketHeadline> = coroutineScope {
        items.map { item ->
            async {
                if (item.url.contains("news.google.com", ignoreCase = true)) {
                    val direct = resolveDirectArticleUrl(item.url, item.source, item.title)
                    item.copy(url = direct)
                } else {
                    item
                }
            }
        }.awaitAll()
    }

    /**
     * Resolves Google News wrapper URLs (`news.google.com/rss/articles/...`) straight to the actual
     * deep publisher article URL. Never overwrites an article link with a bare publisher homepage.
     */
    suspend fun resolveDirectArticleUrl(
        rawUrl: String,
        sourceName: String = "",
        headlineTitle: String = ""
    ): String = withContext(Dispatchers.IO) {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) {
            val q = listOf(headlineTitle, sourceName).filter { it.isNotBlank() }.joinToString(" ").trim()
            return@withContext if (q.isNotBlank()) {
                "https://news.google.com/search?q=" + URLEncoder.encode(q, "UTF-8")
            } else ""
        }
        if (!trimmed.contains("news.google.com", ignoreCase = true)) return@withContext trimmed
        directUrlCache[trimmed]?.let { cached ->
            if (isDirectArticleUrl(cached)) return@withContext cached
        }

        // 1. Offline decode for protobuf-encoded Google News CBMi... URLs
        GoogleNewsUrlDecoder.decodeGoogleNewsRssUrl(trimmed)?.let { decoded ->
            if (isDirectArticleUrl(decoded)) {
                directUrlCache[trimmed] = decoded
                return@withContext decoded
            }
        }

        // 2. Network redirect + Google News DotsSplashUi / canonical meta extraction
        val resolvedFromWeb = runCatching {
            val fastClient = client.newBuilder()
                .connectTimeout(3, TimeUnit.SECONDS)
                .readTimeout(4, TimeUnit.SECONDS)
                .followRedirects(true)
                .followSslRedirects(true)
                .build()
            val req = Request.Builder()
                .url(trimmed)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "text/html,application/xhtml+xml")
                .build()
            fastClient.newCall(req).execute().use { res ->
                val finalUrl = res.request.url.toString()
                if (isDirectArticleUrl(finalUrl)) {
                    return@use finalUrl
                }
                val html = res.body?.string()?.take(64_000).orEmpty()
                extractNonGooglePublisherUrl(html)?.let { return@use it }

                // Modern Google News AU_yqL tokens: exchange timestamp + signature via batchexecute Fbv4je
                val articleId = trimmed.substringAfter("/articles/").substringBefore("?").substringBefore("/")
                val tsMatch = Regex("""data-n-a-ts=["'](\d+)["']""").find(html)?.groupValues?.getOrNull(1)
                val sgMatch = Regex("""data-n-a-sg=["']([^"']+)["']""").find(html)?.groupValues?.getOrNull(1)
                if (articleId.isNotBlank() && tsMatch != null && sgMatch != null) {
                    resolveViaGoogleBatchExecute(fastClient, articleId, tsMatch, sgMatch)?.let { return@use it }
                }

                // Fallback probe on /articles/<id> (non-RSS endpoint often carries DotsSplashUi tokens directly)
                if (articleId.isNotBlank() && trimmed.contains("/rss/articles/", ignoreCase = true)) {
                    val webReq = Request.Builder()
                        .url("https://news.google.com/articles/$articleId")
                        .header("User-Agent", USER_AGENT)
                        .header("Accept", "text/html,application/xhtml+xml")
                        .build()
                    runCatching {
                        fastClient.newCall(webReq).execute().use { webRes ->
                            val webFinal = webRes.request.url.toString()
                            if (isDirectArticleUrl(webFinal)) return@use webFinal
                            val webHtml = webRes.body?.string()?.take(64_000).orEmpty()
                            extractNonGooglePublisherUrl(webHtml)?.let { return@use it }
                            val wTs = Regex("""data-n-a-ts=["'](\d+)["']""").find(webHtml)?.groupValues?.getOrNull(1)
                            val wSg = Regex("""data-n-a-sg=["']([^"']+)["']""").find(webHtml)?.groupValues?.getOrNull(1)
                            if (wTs != null && wSg != null) {
                                resolveViaGoogleBatchExecute(fastClient, articleId, wTs, wSg)?.let { return@use it }
                            }
                            null
                        }
                    }.getOrNull()?.let { return@use it }
                }
                null
            }
        }.getOrNull()

        if (!resolvedFromWeb.isNullOrBlank() && isDirectArticleUrl(resolvedFromWeb)) {
            directUrlCache[trimmed] = resolvedFromWeb
            return@withContext resolvedFromWeb
        }

        // Preserve exact Google News article link (browser/CustomTab follows client JS redirect directly to article)
        // NEVER replace a specific article link with a bare publisher homepage.
        if (trimmed.contains("/rss/articles/", ignoreCase = true)) {
            trimmed.replace("/rss/articles/", "/articles/")
        } else {
            trimmed
        }
    }

    private fun resolveViaGoogleBatchExecute(
        httpClient: OkHttpClient,
        articleId: String,
        timestamp: String,
        signature: String
    ): String? {
        return try {
            val innerPayload = """["garturlreq",[["X","X",["X","X"],null,null,1,1,"US:en",null,1,null,null,null,null,null,0,1],"X","X",1,[1,1,1],1,1,null,0,0,null,0],"$articleId",$timestamp,"$signature"]"""
            val escapedInner = innerPayload.replace("\\", "\\\\").replace("\"", "\\\"")
            val formBody = "f.req=" + URLEncoder.encode("""[[["Fbv4je","$escapedInner",null,"generic"]]]""", "UTF-8")
            val req = Request.Builder()
                .url("https://news.google.com/_/DotsSplashUi/data/batchexecute")
                .post(formBody.toRequestBody("application/x-www-form-urlencoded;charset=UTF-8".toMediaType()))
                .header("User-Agent", USER_AGENT)
                .header("Referer", "https://news.google.com/")
                .header("Origin", "https://news.google.com")
                .build()
            httpClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return null
                val body = res.body?.string().orEmpty()
                val decodedBody = body
                    .replace("\\\"", "\"")
                    .replace("\\\\/", "/")
                    .replace("\\/", "/")
                    .replace("\\u003d", "=")
                    .replace("\\u0026", "&")
                    .replace("\\u002f", "/")
                    .replace("\\u003D", "=")
                    .replace("\\u002F", "/")
                val gartResMatch = Regex("""\["garturlres","(https?://[^"]+)"""").find(decodedBody)?.groupValues?.getOrNull(1)
                if (gartResMatch != null && isDirectArticleUrl(gartResMatch)) {
                    return@use gartResMatch
                }
                Regex("""https?://[^"\\\s\]]+""").findAll(decodedBody)
                    .map { it.value.trim() }
                    .firstOrNull { isDirectArticleUrl(it) }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun extractNonGooglePublisherUrl(html: String): String? {
        if (html.isBlank()) return null
        val patterns = listOf(
            Regex("""<link[^>]+rel=["']canonical["'][^>]+href=["'](https?://[^"']+)["']""", RegexOption.IGNORE_CASE),
            Regex("""<meta[^>]+property=["']og:url["'][^>]+content=["'](https?://[^"']+)["']""", RegexOption.IGNORE_CASE),
            Regex("""data-n-au=["'](https?://[^"']+)["']""", RegexOption.IGNORE_CASE),
            Regex("""<a[^>]+href=["'](https?://[^"']+)["']""", RegexOption.IGNORE_CASE)
        )
        for (p in patterns) {
            val candidate = p.findAll(html)
                .map { it.groupValues[1].trim() }
                .firstOrNull { url -> isDirectArticleUrl(url) }
            if (!candidate.isNullOrBlank()) return candidate
        }
        return null
    }

    /**
     * Fetches a clean live article excerpt directly from the linked URL (og:description / meta description /
     * opening paragraphs) so tapping a news card displays genuine quoted text from the article before opening the browser.
     */
    suspend fun fetchArticlePreviewExcerpt(
        headline: MarketHeadline,
        assetSymbol: String
    ): String = withContext(Dispatchers.IO) {
        val fallback = headline.excerpt
        if (!headline.url.startsWith("http")) return@withContext fallback

        val targetUrl = if (headline.url.contains("news.google.com", ignoreCase = true)) {
            resolveDirectArticleUrl(headline.url, headline.source, headline.title)
        } else headline.url

        try {
            val previewClient = client.newBuilder()
                .connectTimeout(4, TimeUnit.SECONDS)
                .readTimeout(5, TimeUnit.SECONDS)
                .followRedirects(true)
                .build()
            val req = Request.Builder()
                .url(targetUrl)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "text/html,application/xhtml+xml")
                .build()

            previewClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@withContext fallback
                val rawHtml = res.body?.string()?.take(90_000).orEmpty()
                if (rawHtml.isBlank()) return@withContext fallback

                val metaDesc = extractMetaContent(rawHtml, "og:description")
                    ?: extractMetaContent(rawHtml, "twitter:description")
                    ?: extractMetaContent(rawHtml, "description")

                val paragraphs = extractLeadParagraphs(rawHtml, assetSymbol)

                val parts = mutableListOf<String>()
                if (!metaDesc.isNullOrBlank() && metaDesc.length >= 45 && !metaDesc.equals(headline.title, ignoreCase = true)) {
                    parts.add(metaDesc)
                }
                paragraphs.forEach { p ->
                    val normalizedP = p.lowercase()
                    val alreadyIncluded = parts.any { existing ->
                        existing.lowercase().contains(normalizedP.take(40)) ||
                            normalizedP.contains(existing.lowercase().take(40))
                    }
                    if (!alreadyIncluded && parts.size < 2) {
                        parts.add(p)
                    }
                }

                val combined = parts.joinToString("\n\n").trim()
                if (combined.length > fallback.length) combined.take(650) else fallback
            }
        } catch (e: Exception) {
            Log.w(TAG, "Article preview scrape skipped: ${e.message}")
            fallback
        }
    }

    private fun extractMetaContent(html: String, key: String): String? {
        val patterns = listOf(
            Regex("""<meta[^>]+(?:property|name)=["']$key["'][^>]+content=["']([^"']{30,600})["']""", RegexOption.IGNORE_CASE),
            Regex("""<meta[^>]+content=["']([^"']{30,600})["'][^>]+(?:property|name)=["']$key["']""", RegexOption.IGNORE_CASE)
        )
        for (pattern in patterns) {
            val m = pattern.find(html)
            if (m != null) {
                val cleaned = cleanHtmlText(m.groupValues[1])
                if (cleaned.length >= 35 && !cleaned.contains("Google News", ignoreCase = true)) {
                    return cleaned
                }
            }
        }
        return null
    }

    private fun extractLeadParagraphs(html: String, assetSymbol: String): List<String> {
        val noScripts = html
            .replace(Regex("<script[\\s\\S]*?</script>", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("<style[\\s\\S]*?</style>", RegexOption.IGNORE_CASE), " ")
        val pRegex = Regex("<p[^>]*>([\\s\\S]{45,600}?)</p>", RegexOption.IGNORE_CASE)
        val candidates = pRegex.findAll(noScripts)
            .map { cleanHtmlText(it.groupValues[1]) }
            .filter { text ->
                text.length in 55..420 &&
                    !text.contains("cookie", ignoreCase = true) &&
                    !text.contains("subscribe", ignoreCase = true) &&
                    !text.contains("sign in", ignoreCase = true) &&
                    !text.contains("all rights reserved", ignoreCase = true) &&
                    !text.contains("javascript", ignoreCase = true)
            }
            .take(8)
            .toList()

        if (candidates.isEmpty()) return emptyList()
        val symLower = assetSymbol.lowercase()
        val prioritized = if (symLower.length >= 2) {
            candidates.sortedByDescending { it.lowercase().contains(symLower) }
        } else candidates
        return prioritized.take(2)
    }

    private fun buildAssetRelevanceTokens(asset: ResolvedAsset, cleanCompany: String): List<String> {
        val tokens = mutableListOf<String>()
        val sym = asset.symbol.lowercase()
        when (sym) {
            "xauusd", "gold" -> tokens.addAll(listOf("gold", "emas", "xau", "bullion", "logam mulia"))
            "xagusd", "silver" -> tokens.addAll(listOf("silver", "perak", "xag"))
            "oil", "brent" -> tokens.addAll(listOf("oil", "minyak", "brent", "wti", "crude"))
            "usdidr" -> tokens.addAll(listOf("rupiah", "idr", "usd/idr", "dolar"))
            "ihsg" -> tokens.addAll(listOf("ihsg", "idx", "bei", "jakarta"))
            "spx" -> tokens.addAll(listOf("s&p", "sp500", "wall street"))
            "ndx" -> tokens.addAll(listOf("nasdaq", "tech"))
            else -> {
                tokens.add(sym)
                if (cleanCompany.length >= 3) {
                    tokens.add(cleanCompany.lowercase())
                    val firstWord = cleanCompany.split(" ").firstOrNull { it.length >= 4 }?.lowercase()
                    if (firstWord != null && firstWord != "bank") {
                        tokens.add(firstWord)
                    }
                    // For Indonesian banks like "Bank Mandiri", "Bank Central Asia", "Bank Rakyat Indonesia"
                    cleanCompany.split(" ")
                        .filter { it.length >= 4 && !it.equals("bank", ignoreCase = true) && !it.equals("indonesia", ignoreCase = true) }
                        .forEach { tokens.add(it.lowercase()) }
                }
            }
        }
        return tokens.distinct()
    }

    /**
     * Persists a batch of enriched snapshots (including daily historical OHLCV candles when available)
     * into Room so background workers and cold launches share full candle history across devices.
     */
    suspend fun persistSnapshotsWithDailyHistory(
        snapshots: Collection<MarketAssetSnapshot>
    ) = withContext(Dispatchers.IO) {
        for (snapshot in snapshots) {
            if (snapshot.lastPrice > 0.0 && snapshot.changePercent.isFinite()) {
                cacheSnapshotInRoom(
                    snapshot = snapshot,
                    saveDailyHistory = snapshot.dailyCandles.size >= 5
                )
            }
        }
    }

    private suspend fun cacheSnapshotInRoom(snapshot: MarketAssetSnapshot, saveDailyHistory: Boolean) {
        try {
            val effectiveIncoming = snapshot.effectiveSparklinePrices()
            val snapshotToPersist = if (effectiveIncoming.size < 4 || effectiveIncoming.distinct().size < 2) {
                val existingCached = marketCacheDao.getSnapshotBySymbol(snapshot.asset.tvSymbol)
                val existingSpark = existingCached?.toSnapshot()?.sparklineCloses
                    ?.filter { it.isFinite() && it > 0.0 }
                    .orEmpty()
                if (existingSpark.size >= 4 && existingSpark.distinct().size >= 2 && snapshot.lastPrice > 0.0) {
                    snapshot.copy(sparklineCloses = existingSpark.dropLast(1) + snapshot.lastPrice)
                } else {
                    snapshot.copy(sparklineCloses = effectiveIncoming.ifEmpty { snapshot.sparklineCloses })
                }
            } else {
                snapshot.copy(sparklineCloses = effectiveIncoming)
            }
            marketCacheDao.upsertSnapshot(CachedMarketSnapshotEntity.fromSnapshot(snapshotToPersist))
            if (snapshotToPersist.lastPrice.isFinite() && snapshotToPersist.lastPrice > 0.0) {
                runCatching {
                    userHoldingDao.updateLastKnownPriceForSymbol(
                        tvSymbol = snapshotToPersist.asset.tvSymbol,
                        price = snapshotToPersist.lastPrice,
                        updatedMillis = snapshotToPersist.lastUpdatedMillis.takeIf { it > 0L }
                            ?: System.currentTimeMillis()
                    )
                }
            }
            if (saveDailyHistory && snapshot.dailyCandles.size >= 5) {
                cacheCandlesInRoom(snapshot.asset.tvSymbol, DAILY_TIMEFRAME_KEY, snapshot.dailyCandles)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to persist snapshot to Room: ${e.message}")
        }
    }

    private suspend fun cacheCandlesInRoom(tvSymbol: String, timeframeKey: String, candles: List<Candle>) {
        try {
            val entities = candles
                .filter { it.timestampMillis > 0L && it.close.isFinite() }
                .distinctBy { it.timestampMillis }
                .map { HistoricalCandleEntity.fromCandle(tvSymbol, timeframeKey, it) }
            if (entities.isNotEmpty()) {
                marketCacheDao.replaceCandles(tvSymbol, timeframeKey, entities)
                val latest = entities.maxByOrNull { it.timestampMillis }
                if (latest != null && latest.close.isFinite() && latest.close > 0.0) {
                    runCatching {
                        userHoldingDao.updateLastKnownPriceForSymbol(
                            tvSymbol = tvSymbol,
                            price = latest.close,
                            updatedMillis = latest.timestampMillis
                        )
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to persist candles to Room: ${e.message}")
        }
    }

    private fun fetchYahooTickerRss(
        dataSymbol: String,
        limit: Int,
        relatedAsset: ResolvedAsset? = null,
        language: AppLanguage = AppLanguage.ID
    ): List<MarketHeadline> {
        return try {
            val encoded = URLEncoder.encode(dataSymbol, "UTF-8")
            val url = "https://feeds.finance.yahoo.com/rss/2.0/headline?s=$encoded&region=US&lang=en-US"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return emptyList()
                val xml = res.body?.string().orEmpty()
                parseRssHeadlines(
                    xml = xml,
                    limit = limit,
                    defaultSource = "Yahoo Finance",
                    relatedAsset = relatedAsset,
                    language = language
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "Yahoo ticker RSS fetch failed: ${e.message}")
            emptyList()
        }
    }

    private fun fetchYahooNews(
        query: String,
        limit: Int,
        relatedAsset: ResolvedAsset? = null,
        language: AppLanguage = AppLanguage.ID
    ): List<MarketHeadline> {
        return try {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val url = "https://query1.finance.yahoo.com/v1/finance/search?q=$encoded&quotesCount=0&newsCount=$limit"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return emptyList()
                val newsArr = JSONObject(res.body?.string().orEmpty()).optJSONArray("news")
                    ?: return emptyList()
                val list = mutableListOf<MarketHeadline>()
                val nowSec = System.currentTimeMillis() / 1000L
                for (i in 0 until newsArr.length()) {
                    val obj = newsArr.optJSONObject(i) ?: continue
                    val rawTitle = obj.optString("title")
                    val title = cleanHeadlineTitle(rawTitle)
                    val link = obj.optString("link").trim()
                    val publisher = obj.optString("publisher").trim().ifBlank { "Yahoo Finance" }
                    val uuid = obj.optString("uuid").ifBlank { "yn_${query.hashCode()}_$i" }
                    val pubTime = obj.optLong("providerPublishTime", 0L)
                    val resolutions = obj.optJSONObject("thumbnail")?.optJSONArray("resolutions")
                    val thumbUrl = pickBestThumbnailUrl(resolutions)
                    if (title.isNotBlank()) {
                        val sentiment = classifyNewsSentiment(title, "")
                        val symLabel = relatedAsset?.symbol?.ifBlank { null }
                            ?: inferRelatedSymbolFromHeadline(title, "")
                        val resolvedCat = relatedAsset?.category
                            ?: SymbolResolver.POPULAR_ASSETS_INDEX.firstOrNull { it.symbol.equals(symLabel, ignoreCase = true) }?.category
                        val topic = classifyNewsTopic(title, "", symLabel, resolvedCat)
                        val impact = buildPriceImpactNote(
                            sentiment = sentiment,
                            source = publisher,
                            symbol = symLabel,
                            displayName = relatedAsset?.displayName.orEmpty(),
                            language = language
                        )
                        list.add(
                            MarketHeadline(
                                id = uuid,
                                title = title,
                                url = link,
                                source = publisher,
                                publishedEpochSec = pubTime,
                                publishedTimeLabel = if (pubTime > 0L) formatRelativeTime(nowSec - pubTime, language) else "",
                                excerpt = "",
                                priceImpactNote = impact,
                                sentiment = sentiment,
                                relatedSymbol = symLabel,
                                topic = topic,
                                imageUrl = thumbUrl
                            )
                        )
                    }
                }
                list
            }
        } catch (e: Exception) {
            Log.w(TAG, "Yahoo news fetch failed: ${e.message}")
            emptyList()
        }
    }

    private fun fetchGoogleNewsRss(
        query: String,
        language: AppLanguage,
        limit: Int,
        relatedAsset: ResolvedAsset? = null
    ): List<MarketHeadline> {
        return try {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val localeParams = if (language == AppLanguage.ID) {
                "hl=id&gl=ID&ceid=ID:id"
            } else {
                "hl=en-US&gl=US&ceid=US:en"
            }
            val url = "https://news.google.com/rss/search?q=$encoded&$localeParams"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return emptyList()
                val xml = res.body?.string().orEmpty()
                parseRssHeadlines(
                    xml = xml,
                    limit = limit,
                    defaultSource = "Google News",
                    relatedAsset = relatedAsset,
                    language = language
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "Google News RSS fetch failed: ${e.message}")
            emptyList()
        }
    }

    private fun fetchDirectPublisherRssFeeds(
        language: AppLanguage,
        limitPerFeed: Int = 5
    ): List<MarketHeadline> {
        val feeds = if (language == AppLanguage.ID) {
            listOf(
                "CNBC Indonesia" to "https://www.cnbcindonesia.com/market/rss",
                "Antara Ekonomi" to "https://www.antaranews.com/rss/ekonomi.xml",
                "CNBC Markets" to "https://search.cnbc.com/rs/search/combinedcms/view.xml?partnerId=wrss01&id=10000664"
            )
        } else {
            listOf(
                "CNBC Markets" to "https://search.cnbc.com/rs/search/combinedcms/view.xml?partnerId=wrss01&id=10000664",
                "CNBC Tech" to "https://search.cnbc.com/rs/search/combinedcms/view.xml?partnerId=wrss01&id=19854910"
            )
        }
        val out = mutableListOf<MarketHeadline>()
        for ((sourceLabel, feedUrl) in feeds) {
            runCatching {
                val req = Request.Builder()
                    .url(feedUrl)
                    .header("User-Agent", USER_AGENT)
                    .build()
                client.newCall(req).execute().use { res ->
                    if (res.isSuccessful) {
                        val xml = res.body?.string().orEmpty()
                        out += parseRssHeadlines(
                            xml = xml,
                            limit = limitPerFeed,
                            defaultSource = sourceLabel,
                            relatedAsset = null,
                            language = language
                        )
                    }
                }
            }
        }
        return out
    }

    private fun parseRssHeadlines(
        xml: String,
        limit: Int,
        defaultSource: String = "",
        relatedAsset: ResolvedAsset? = null,
        language: AppLanguage = AppLanguage.ID
    ): List<MarketHeadline> {
        if (xml.isBlank()) return emptyList()
        val results = mutableListOf<MarketHeadline>()
        val nowSec = System.currentTimeMillis() / 1000L
        try {
            val factory = XmlPullParserFactory.newInstance()
            val parser = factory.newPullParser()
            parser.setInput(StringReader(xml))

            var eventType = parser.eventType
            var insideItem = false
            var currentTag = ""
            var title = ""
            var link = ""
            var pubDate = ""
            var description = ""
            var sourceTag = ""
            var sourceUrlAttr = ""
            var mediaUrl = ""

            while (eventType != XmlPullParser.END_DOCUMENT && results.size < limit) {
                when (eventType) {
                    XmlPullParser.START_TAG -> {
                        currentTag = parser.name.orEmpty()
                        if (currentTag.equals("item", ignoreCase = true)) {
                            insideItem = true
                            title = ""
                            link = ""
                            pubDate = ""
                            description = ""
                            sourceTag = ""
                            sourceUrlAttr = ""
                            mediaUrl = ""
                        } else if (insideItem) {
                            val lowerTag = currentTag.lowercase()
                            if (lowerTag == "source") {
                                val srcHref = parser.getAttributeValue(null, "url").orEmpty().trim()
                                if (srcHref.startsWith("http")) sourceUrlAttr = srcHref
                            } else if (mediaUrl.isBlank()) {
                                if (lowerTag == "media:content" || lowerTag == "media:thumbnail" || lowerTag == "content" || lowerTag == "thumbnail") {
                                    val attrUrl = parser.getAttributeValue(null, "url").orEmpty()
                                    val sanitized = sanitizeNewsImageUrl(attrUrl)
                                    if (sanitized.isNotBlank()) mediaUrl = sanitized
                                } else if (lowerTag == "enclosure") {
                                    val attrType = parser.getAttributeValue(null, "type").orEmpty()
                                    val attrUrl = parser.getAttributeValue(null, "url").orEmpty()
                                    if (attrType.isBlank() || attrType.startsWith("image", ignoreCase = true)) {
                                        val sanitized = sanitizeNewsImageUrl(attrUrl)
                                        if (sanitized.isNotBlank()) mediaUrl = sanitized
                                    }
                                }
                            }
                        }
                    }
                    XmlPullParser.TEXT -> {
                        if (insideItem) {
                            val text = parser.text.orEmpty()
                            when (currentTag.lowercase()) {
                                "title" -> title += text
                                "link" -> link += text
                                "pubdate" -> pubDate += text
                                "description" -> description += text
                                "source" -> sourceTag += text
                            }
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        if (parser.name.equals("item", ignoreCase = true) && insideItem) {
                            insideItem = false
                            val rawTitle = title.trim()
                            val extractedSource = sourceTag.trim().ifBlank {
                                extractTrailingPublisher(rawTitle).ifBlank { defaultSource }
                            }
                            if (extractedSource.isNotBlank() && sourceUrlAttr.startsWith("http") && !sourceUrlAttr.contains("google.com", ignoreCase = true)) {
                                // Only preserve source name; never cache homepage URLs as article links
                            }
                            val cleanedTitle = cleanHeadlineTitle(rawTitle)
                            val rawLink = link.trim()
                            val directFromDesc = extractDirectAnchorFromHtml(description)
                            val decodedGoogle = GoogleNewsUrlDecoder.decodeGoogleNewsRssUrl(rawLink)
                            val cleanedLink = when {
                                directFromDesc != null && isDirectArticleUrl(directFromDesc) -> directFromDesc
                                decodedGoogle != null && isDirectArticleUrl(decodedGoogle) -> decodedGoogle
                                else -> rawLink
                            }
                            val cleanedExcerpt = extractCleanExcerpt(description, cleanedTitle, extractedSource)
                            val resolvedImage = mediaUrl.ifBlank { extractImgSrcFromHtml(description) }
                            if (cleanedTitle.isNotBlank()) {
                                val epochSec = parseRssEpochSeconds(pubDate.trim())
                                val relTime = if (epochSec > 0L) formatRelativeTime(nowSec - epochSec, language) else ""
                                val sentiment = classifyNewsSentiment(cleanedTitle, cleanedExcerpt)
                                val symLabel = relatedAsset?.symbol?.ifBlank { null }
                                    ?: inferRelatedSymbolFromHeadline(cleanedTitle, cleanedExcerpt)
                                val resolvedCat = relatedAsset?.category
                                    ?: SymbolResolver.POPULAR_ASSETS_INDEX.firstOrNull { it.symbol.equals(symLabel, ignoreCase = true) }?.category
                                val topic = classifyNewsTopic(cleanedTitle, cleanedExcerpt, symLabel, resolvedCat)
                                val impact = buildPriceImpactNote(
                                    sentiment = sentiment,
                                    source = extractedSource,
                                    symbol = symLabel,
                                    displayName = relatedAsset?.displayName.orEmpty(),
                                    language = language
                                )
                                results.add(
                                    MarketHeadline(
                                        id = "rss_${cleanedTitle.hashCode()}_${results.size}",
                                        title = cleanedTitle,
                                        url = cleanedLink,
                                        source = extractedSource,
                                        publishedEpochSec = epochSec,
                                        publishedTimeLabel = relTime,
                                        excerpt = cleanedExcerpt,
                                        priceImpactNote = impact,
                                        sentiment = sentiment,
                                        relatedSymbol = symLabel,
                                        topic = topic,
                                        imageUrl = resolvedImage
                                    )
                                )
                            }
                        }
                        currentTag = ""
                    }
                }
                eventType = parser.next()
            }
        } catch (e: Exception) {
            Log.w(TAG, "RSS XML parse error: ${e.message}")
        }
        return results
    }

    private fun extractDirectAnchorFromHtml(html: String): String? {
        if (html.isBlank()) return null
        return Regex("""href=["'](https?://[^"']+)["']""", RegexOption.IGNORE_CASE)
            .findAll(html)
            .map { it.groupValues[1].trim() }
            .firstOrNull { url -> isDirectArticleUrl(url) }
    }

    object GoogleNewsUrlDecoder {
        /**
         * Decodes older Google News RSS `CBMi...` protobuf-encoded article URLs offline into direct
         * publisher URLs without hitting news.google.com.
         */
        fun decodeGoogleNewsRssUrl(rawUrl: String): String? {
            if (!rawUrl.contains("news.google.com", ignoreCase = true)) return null
            val token = rawUrl
                .substringAfter("/articles/", "")
                .substringBefore("?")
                .substringBefore("/")
                .trim()
            if (token.length < 16 || !token.startsWith("CBM", ignoreCase = false)) return null
            val decodedBytes = decodeBase64Url(token) ?: return null
            val ascii = decodedBytes.toString(Charsets.ISO_8859_1)
            val start = ascii.indexOf("http")
            if (start < 0) return null
            val sb = StringBuilder()
            for (i in start until ascii.length) {
                val ch = ascii[i]
                if (ch.code in 0x21..0x7E && ch != '"' && ch != '<' && ch != '>') {
                    sb.append(ch)
                } else {
                    break
                }
            }
            val extracted = sb.toString()
            return if (extracted.startsWith("http") && !extracted.contains("google.com", ignoreCase = true)) {
                extracted
            } else null
        }

        private fun decodeBase64Url(input: String): ByteArray? {
            val clean = input.replace('-', '+').replace('_', '/')
            val padded = when (clean.length % 4) {
                2 -> "$clean=="
                3 -> "$clean="
                1 -> return null
                else -> clean
            }
            val table = IntArray(256) { -1 }
            "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/".forEachIndexed { idx, c ->
                table[c.code] = idx
            }
            val out = ArrayList<Byte>((padded.length * 3) / 4)
            var i = 0
            while (i + 3 < padded.length) {
                val c0 = table.getOrElse(padded[i].code) { -1 }
                val c1 = table.getOrElse(padded[i + 1].code) { -1 }
                val c2 = if (padded[i + 2] == '=') 0 else table.getOrElse(padded[i + 2].code) { -1 }
                val c3 = if (padded[i + 3] == '=') 0 else table.getOrElse(padded[i + 3].code) { -1 }
                if (c0 < 0 || c1 < 0 || c2 < 0 || c3 < 0) return null
                val block = (c0 shl 18) or (c1 shl 12) or (c2 shl 6) or c3
                out.add(((block ushr 16) and 0xFF).toByte())
                if (padded[i + 2] != '=') out.add(((block ushr 8) and 0xFF).toByte())
                if (padded[i + 3] != '=') out.add((block and 0xFF).toByte())
                i += 4
            }
            return out.toByteArray()
        }
    }

    private fun pickBestThumbnailUrl(resolutions: JSONArray?): String {
        if (resolutions == null || resolutions.length() == 0) return ""
        var bestUrl = ""
        var bestScore = Int.MIN_VALUE
        for (i in 0 until resolutions.length()) {
            val item = resolutions.optJSONObject(i) ?: continue
            val candidate = sanitizeNewsImageUrl(item.optString("url"))
            if (candidate.isBlank()) continue
            val width = item.optInt("width", 0)
            val score = when {
                width in 200..640 -> 1000 + width
                width > 640 -> 700
                width in 120..199 -> 500 + width
                else -> 100
            }
            if (score > bestScore) {
                bestScore = score
                bestUrl = candidate
            }
        }
        return bestUrl
    }

    private fun extractImgSrcFromHtml(html: String): String {
        if (html.isBlank()) return ""
        val match = Regex("""<img[^>]+src=["']([^"']+)["']""", RegexOption.IGNORE_CASE).find(html)
            ?: return ""
        return sanitizeNewsImageUrl(match.groupValues[1])
    }

    private fun sanitizeNewsImageUrl(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return ""
        val normalized = when {
            trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            trimmed.startsWith("http://", ignoreCase = true) -> "https://" + trimmed.substring(7)
            trimmed.startsWith("//") -> "https:$trimmed"
            else -> return ""
        }
        val lower = normalized.lowercase()
        if (lower.contains("1x1") || lower.contains("pixel.") || lower.contains("doubleclick")) return ""
        return normalized
    }

    private fun extractTrailingPublisher(raw: String): String {
        val trimmed = raw.trim()
        val dashIdx = trimmed.lastIndexOf(" - ")
        return if (dashIdx > 20 && dashIdx + 3 < trimmed.length) {
            trimmed.substring(dashIdx + 3).trim()
        } else ""
    }

    /**
     * Strips trailing publisher names (e.g. " - CNBC Indonesia", " - Yahoo Finance") to keep headlines clean.
     */
    private fun cleanHeadlineTitle(raw: String): String {
        val trimmed = cleanHtmlText(raw)
        val dashIdx = trimmed.lastIndexOf(" - ")
        return if (dashIdx > 20) trimmed.substring(0, dashIdx).trim() else trimmed
    }

    private fun extractCleanExcerpt(rawDescription: String, headlineTitle: String, source: String): String {
        val cleaned = cleanHtmlText(rawDescription)
            .replace(source, "", ignoreCase = true)
            .trim()
        if (cleaned.length < 30) return ""
        val normTitle = headlineTitle.lowercase().take(48)
        if (cleaned.lowercase().startsWith(normTitle) && cleaned.length < headlineTitle.length + 25) {
            return ""
        }
        return cleaned.take(360)
    }

    private fun cleanHtmlText(raw: String): String {
        return raw
            .replace(Regex("<[^>]+>"), " ")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&nbsp;", " ")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&#x27;", "'")
            .replace("&mdash;", "—")
            .replace("&ndash;", "–")
            .replace("&rsquo;", "'")
            .replace("&lsquo;", "'")
            .replace("&rdquo;", "\"")
            .replace("&ldquo;", "\"")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun classifyNewsSentiment(title: String, excerpt: String): NewsSentiment {
        val text = "$title $excerpt".lowercase()
        val bullishKeywords = listOf(
            "surge", "rally", "soar", "jump", "gain", "rise", "rising", "beat", "record", "growth",
            "upgrade", "buy", "outperform", "bullish", "profit", "strong", "boost", "breakout", "higher",
            "naik", "menguat", "melonjak", "rekor", "laba", "tumbuh", "positif", "beli", "dividen",
            "ekspansi", "cuan", "rebound", "melejit", "prospek cerah"
        )
        val bearishKeywords = listOf(
            "drop", "fall", "plunge", "slump", "crash", "down", "decline", "miss", "loss", "cut",
            "downgrade", "sell", "bearish", "weak", "warning", "risk", "correction", "tumble", "pressure",
            "turun", "melemah", "anjlok", "rugi", "koreksi", "tekanan", "negatif", "jual", "merosot",
            "terkoreksi", "ambles", "risiko"
        )
        var score = 0
        bullishKeywords.forEach { if (text.contains(it)) score += 1 }
        bearishKeywords.forEach { if (text.contains(it)) score -= 1 }
        return when {
            score >= 1 -> NewsSentiment.BULLISH
            score <= -1 -> NewsSentiment.BEARISH
            else -> NewsSentiment.NEUTRAL
        }
    }

    private fun buildPriceImpactNote(
        sentiment: NewsSentiment,
        source: String,
        symbol: String,
        displayName: String,
        language: AppLanguage
    ): String {
        val src = source.ifBlank { if (language == AppLanguage.ID) "sumber pasar" else "market sources" }
        val target = symbol.ifBlank { displayName.ifBlank { if (language == AppLanguage.ID) "pasar" else "the market" } }
        return if (language == AppLanguage.ID) {
            when (sentiment) {
                NewsSentiment.BULLISH -> "Katalis positif dari $src berpotensi mendukung momentum beli dan sentimen penguatan $target."
                NewsSentiment.BEARISH -> "Sentimen kehati-hatian dari $src perlu dicermati sebagai potensi tekanan jangka pendek pada $target."
                NewsSentiment.NEUTRAL -> "Pembaruan pasar terkini dari $src untuk memantau arah pergerakan $target."
            }
        } else {
            when (sentiment) {
                NewsSentiment.BULLISH -> "Positive catalyst reported by $src may support upward momentum and buyer sentiment in $target."
                NewsSentiment.BEARISH -> "Cautious developments from $src warrant monitoring for potential short-term pressure on $target."
                NewsSentiment.NEUTRAL -> "Latest market update from $src to track near-term direction for $target."
            }
        }
    }

    private fun parseRssEpochSeconds(rawDate: String): Long {
        if (rawDate.isBlank()) return 0L
        return try {
            val parsed = rssDateFormat.get()?.parse(rawDate) ?: return 0L
            parsed.time / 1000L
        } catch (_: Exception) {
            0L
        }
    }

    private fun fetchBinanceCandles(
        symbol: String,
        interval: String,
        limit: Int,
        includeDateInIntradayLabel: Boolean = false
    ): List<Candle> {
        val hosts = listOf("https://data-api.binance.vision", "https://api.binance.com")
        val isIntraday = interval.endsWith("m") || interval.endsWith("h")
        val isMultiYear = interval == "1w" || interval == "1M"
        for (host in hosts) {
            try {
                val url = "$host/api/v3/klines?symbol=$symbol&interval=$interval&limit=$limit"
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", USER_AGENT)
                    .build()
                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) continue
                    val arr = JSONArray(res.body?.string().orEmpty())
                    val candles = ArrayList<Candle>(arr.length())
                    for (i in 0 until arr.length()) {
                        val row = arr.optJSONArray(i) ?: continue
                        val ts = row.optLong(0, 0L)
                        val open = row.optString(1).toDoubleOrNull() ?: continue
                        val high = row.optString(2).toDoubleOrNull() ?: continue
                        val low = row.optString(3).toDoubleOrNull() ?: continue
                        val close = row.optString(4).toDoubleOrNull() ?: continue
                        val vol = row.optString(5).toDoubleOrNull()?.toLong() ?: 0L
                        val label = formatCandleTime(ts, isIntraday, isMultiYear, includeDateInIntradayLabel)
                        candles.add(Candle(ts, label, open, high, low, close, vol))
                    }
                    if (candles.isNotEmpty()) return candles
                }
            } catch (_: Exception) {
                // Try next Binance host
            }
        }
        return emptyList()
    }

    private data class YahooChartPayload(
        val regularMarketPrice: Double?,
        val previousClose: Double?,
        val candles: List<Candle>
    )

    private fun fetchYahooChart(
        dataSymbol: String,
        range: String,
        interval: String,
        includeDateInIntradayLabel: Boolean = false
    ): YahooChartPayload? {
        val hosts = listOf("https://query1.finance.yahoo.com", "https://query2.finance.yahoo.com")
        val encodedSym = URLEncoder.encode(dataSymbol, "UTF-8")
        val isIntraday = interval.endsWith("m") || interval.endsWith("h")
        val isMultiYear = range == "1y" || range == "5y" || range == "max" || interval == "1wk" || interval == "1mo"

        for (host in hosts) {
            try {
                val url = "$host/v8/finance/chart/$encodedSym?range=$range&interval=$interval&includePrePost=false"
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", USER_AGENT)
                    .header("Accept", "application/json")
                    .build()
                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) continue
                    val root = JSONObject(res.body?.string().orEmpty())
                    val result = root.optJSONObject("chart")
                        ?.optJSONArray("result")
                        ?.optJSONObject(0) ?: continue

                    val meta = result.optJSONObject("meta")
                    parseAndRecordYahooTradingPeriod(dataSymbol, meta)

                    val regPrice = meta?.optDouble("regularMarketPrice", Double.NaN)
                        ?.takeIf { it.isFinite() && it > 0.0 }
                    val prevClose = meta?.optDouble("chartPreviousClose", Double.NaN)
                        ?.takeIf { it.isFinite() && it > 0.0 }
                        ?: meta?.optDouble("previousClose", Double.NaN)?.takeIf { it.isFinite() && it > 0.0 }

                    val timestamps = result.optJSONArray("timestamp")
                    val quote = result.optJSONObject("indicators")
                        ?.optJSONArray("quote")
                        ?.optJSONObject(0)

                    val candles = mutableListOf<Candle>()
                    if (timestamps != null && quote != null) {
                        val opens = quote.optJSONArray("open")
                        val highs = quote.optJSONArray("high")
                        val lows = quote.optJSONArray("low")
                        val closes = quote.optJSONArray("close")
                        val volumes = quote.optJSONArray("volume")

                        for (i in 0 until timestamps.length()) {
                            val c = closes?.optDouble(i, Double.NaN) ?: Double.NaN
                            if (!c.isFinite() || c <= 0.0) continue
                            val o = opens?.optDouble(i, Double.NaN)?.takeIf { it.isFinite() && it > 0.0 } ?: c
                            val h = highs?.optDouble(i, Double.NaN)?.takeIf { it.isFinite() && it > 0.0 } ?: maxOf(o, c)
                            val l = lows?.optDouble(i, Double.NaN)?.takeIf { it.isFinite() && it > 0.0 } ?: minOf(o, c)
                            val v = volumes?.optLong(i, 0L)?.coerceAtLeast(0L) ?: 0L
                            val tsMs = timestamps.optLong(i, 0L) * 1000L
                            candles.add(
                                Candle(
                                    timestampMillis = tsMs,
                                    label = formatCandleTime(tsMs, isIntraday, isMultiYear, includeDateInIntradayLabel),
                                    open = o,
                                    high = h,
                                    low = l,
                                    close = c,
                                    volume = v
                                )
                            )
                        }
                    }

                    if (candles.isNotEmpty() || regPrice != null) {
                        return YahooChartPayload(regPrice, prevClose, candles)
                    }
                }
            } catch (_: Exception) {
                // Try next Yahoo host
            }
        }
        return null
    }

    /**
     * Parses `meta.currentTradingPeriod` returned by Yahoo Finance v8 chart API so any real-time
     * NYSE/NASDAQ/IDX schedule modification (holiday, unexpected halt, 13:00 ET early close, DST)
     * automatically updates the live session clock & timeline bar.
     */
    private fun parseAndRecordYahooTradingPeriod(dataSymbol: String, meta: JSONObject?) {
        if (meta == null) return
        val period = meta.optJSONObject("currentTradingPeriod") ?: return
        val tzName = meta.optString("exchangeTimezoneName").trim()
        val upperSym = dataSymbol.uppercase()

        val exchangeKey = when {
            upperSym.endsWith(".JK") || upperSym == "^JKSE" || tzName.equals("Asia/Jakarta", ignoreCase = true) -> "IDX"
            tzName.equals("America/New_York", ignoreCase = true) ||
                upperSym in setOf("^GSPC", "^NDX", "^DJI") -> "US"
            else -> return
        }

        val tzId = if (exchangeKey == "IDX") "Asia/Jakarta" else "America/New_York"
        val tz = TimeZone.getTimeZone(tzId)

        val regObj = period.optJSONObject("regular") ?: return
        val regStartSec = regObj.optLong("start", 0L)
        val regEndSec = regObj.optLong("end", 0L)
        if (regStartSec <= 0L || regEndSec <= 0L) return

        val preObj = period.optJSONObject("pre")
        val postObj = period.optJSONObject("post")
        val preStartSec = preObj?.optLong("start", 0L) ?: 0L
        val postEndSec = postObj?.optLong("end", 0L) ?: 0L

        fun toMinuteAndYmd(epochSec: Long): Pair<Int, Int> {
            val cal = Calendar.getInstance(tz).apply { timeInMillis = epochSec * 1000L }
            val ymd = cal.get(Calendar.YEAR) * 10_000 +
                (cal.get(Calendar.MONTH) + 1) * 100 +
                cal.get(Calendar.DAY_OF_MONTH)
            val min = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
            return ymd to min
        }

        val (dateKey, openStartMin) = toMinuteAndYmd(regStartSec)
        val (_, rawRegCloseMin) = toMinuteAndYmd(regEndSec)
        val regCloseMin = rawRegCloseMin.coerceAtLeast(openStartMin)

        val defaultPre = if (exchangeKey == "IDX") 525 else 240
        val defaultPostEnd = if (exchangeKey == "IDX") 975 else 1200

        val preStartMin = if (preStartSec > 0L) {
            val (preYmd, m) = toMinuteAndYmd(preStartSec)
            if (preYmd == dateKey && m in 0..openStartMin) m else defaultPre
        } else defaultPre

        val postEndMin = if (postEndSec > 0L) {
            val (postYmd, m) = toMinuteAndYmd(postEndSec)
            if (postYmd == dateKey && m >= regCloseMin) m else defaultPostEnd
        } else defaultPostEnd

        LiveMarketScheduleTracker.recordExchangeOverride(
            LiveExchangePeriodOverride(
                exchangeKey = exchangeKey,
                exchangeDateKey = dateKey,
                timezoneId = tzId,
                preStartMinute = preStartMin,
                openStartMinute = openStartMin,
                regularCloseMinute = regCloseMin,
                postEndMinute = postEndMin,
                hasMarketClosedOverride = regEndSec <= regStartSec,
                sourceLabel = "Exchange Live ($dataSymbol)",
                updatedAtMillis = System.currentTimeMillis()
            )
        )
    }

    /**
     * Synchronizes live Federal Reserve press releases (FOMC / emergency actions / rate decisions)
     * and exchange schedule advisories (early closes, trading halts, holiday adjustments).
     * Rate-limited to once every 10 minutes on silent background loops unless `force = true`.
     */
    suspend fun syncFedAndExchangeSchedules(force: Boolean = false): MarketScheduleSnapshot =
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            if (!force && (now - lastScheduleSyncMillis) < 10 * 60_000L && LiveMarketScheduleTracker.current.lastSyncedMillis > 0L) {
                return@withContext LiveMarketScheduleTracker.current
            }
            lastScheduleSyncMillis = now

            try {
                coroutineScope {
                    val usPeriodJob = async(Dispatchers.IO) {
                        val curUs = LiveMarketScheduleTracker.current.usOverride
                        if (force || curUs == null || (now - curUs.updatedAtMillis) > 10 * 60_000L) {
                            fetchYahooChart("^GSPC", "1d", "15m")
                        }
                    }
                    val fedPressDef = async(Dispatchers.IO) {
                        fetchDirectRssAdvisories(
                            url = "https://www.federalreserve.gov/feeds/press_monetary.xml",
                            defaultSource = "Federal Reserve"
                        ).ifEmpty {
                            fetchDirectRssAdvisories(
                                url = "https://www.federalreserve.gov/feeds/press_all.xml",
                                defaultSource = "Federal Reserve"
                            )
                        }
                    }
                    val exchangeNewsDef = async(Dispatchers.IO) {
                        fetchGoogleNewsRss(
                            query = "(\"NYSE\" \"23/5\" OR \"Nasdaq\" \"24/5\" OR \"23-hour trading\" OR \"overnight trading\" stocks OR \"FOMC\" OR \"NYSE\" early close OR bursa libur)",
                            language = AppLanguage.EN,
                            limit = 10
                        )
                    }

                    usPeriodJob.await()
                    val fedItems = fedPressDef.await()
                    val newsItems = exchangeNewsDef.await()
                    LiveMarketScheduleTracker.inspectHeadlinesFor235Schedule(newsItems)
                    val merged = classifyScheduleAnnouncements(fedItems + newsItems)
                    LiveMarketScheduleTracker.updateLiveAdvisories(
                        advisories = merged,
                        syncedAtMillis = System.currentTimeMillis()
                    )
                }
            } catch (e: Exception) {
                Log.w(TAG, "Fed/Exchange schedule sync partial failure: ${e.message}")
            }
            LiveMarketScheduleTracker.current
        }

    private fun fetchDirectRssAdvisories(
        url: String,
        defaultSource: String
    ): List<MarketHeadline> {
        return try {
            val shortClient = client.newBuilder()
                .connectTimeout(4, TimeUnit.SECONDS)
                .readTimeout(5, TimeUnit.SECONDS)
                .build()
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .build()
            shortClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return emptyList()
                val xml = res.body?.string().orEmpty()
                parseRssHeadlines(
                    xml = xml,
                    limit = 8,
                    defaultSource = defaultSource,
                    language = AppLanguage.EN
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun classifyScheduleAnnouncements(raw: List<MarketHeadline>): List<FedScheduleAnnouncement> {
        val nowMs = System.currentTimeMillis()
        val fourteenDaysMs = 14L * 24L * 3600L * 1000L
        val seenTitles = LinkedHashSet<String>()
        val results = mutableListOf<FedScheduleAnnouncement>()

        for (item in raw.sortedByDescending { it.publishedEpochSec }) {
            val title = item.title.trim()
            if (title.isBlank()) continue
            val lower = title.lowercase()
            val isUs235Extended = LiveMarketScheduleTracker.is235ScheduleHeadline(title)
            val isExchangeSchedule = isUs235Extended || listOf(
                "early close", "market closed", "market holiday", "trading halt",
                "nyse close", "nasdaq close", "schedule change", "hours", "tutup awal", "libur bursa"
            ).any { lower.contains(it) }
            val isFomcOrFed = listOf(
                "fomc", "federal reserve", "interest rate", "rate decision",
                "monetary policy", "emergency", "powell", "fed ", "suku bunga"
            ).any { lower.contains(it) }

            if (!isExchangeSchedule && !isFomcOrFed) continue

            val key = title.lowercase().take(70)
            if (!seenTitles.add(key)) continue

            val pubMs = if (item.publishedEpochSec > 0L) item.publishedEpochSec * 1000L else nowMs
            if (nowMs - pubMs > fourteenDaysMs) continue

            val isUrgent = isUs235Extended ||
                lower.contains("emergency") ||
                lower.contains("early close") ||
                lower.contains("trading halt") ||
                lower.contains("market closed") ||
                lower.contains("schedule change") ||
                lower.contains("fomc statement") ||
                lower.contains("federal reserve issues fomc")

            val cat = when {
                isUs235Extended -> FedNoticeCategory.US_23_5_EXTENDED
                isExchangeSchedule -> FedNoticeCategory.EXCHANGE_SCHEDULE
                lower.contains("emergency") || item.source.contains("Federal Reserve", ignoreCase = true) ->
                    FedNoticeCategory.FED_EMERGENCY
                lower.contains("fomc") -> FedNoticeCategory.FOMC_DECISION
                else -> FedNoticeCategory.RATE_POLICY
            }

            results.add(
                FedScheduleAnnouncement(
                    id = item.id,
                    title = title,
                    publishedEpochMillis = pubMs,
                    source = item.source.ifBlank { "Market Notice" },
                    url = item.url,
                    category = cat,
                    isUrgentScheduleChange = isUrgent
                )
            )
            if (results.size >= 5) break
        }
        return results
    }

    private fun formatCandleTime(
        millis: Long,
        isIntraday: Boolean,
        isMultiYear: Boolean = false,
        includeDateInIntradayLabel: Boolean = false
    ): String {
        if (millis <= 0L) return ""
        val date = Date(millis)
        val formatter = when {
            isIntraday && includeDateInIntradayLabel -> timeFormatIntradayDateTime.get()
            isIntraday -> timeFormatIntraday.get()
            isMultiYear -> timeFormatMonthYear.get()
            else -> timeFormatDate.get()
        }
        return formatter?.format(date).orEmpty()
    }

    private fun formatRelativeTime(diffSec: Long, language: AppLanguage = AppLanguage.ID): String {
        if (diffSec <= 60L) return if (language == AppLanguage.ID) "Baru saja" else "Just now"
        val mins = diffSec / 60L
        val hours = mins / 60L
        val days = hours / 24L
        return if (language == AppLanguage.ID) {
            when {
                mins < 60L -> "${mins.coerceAtLeast(1)} mnt lalu"
                hours < 24L -> "$hours jam lalu"
                else -> "$days hari lalu"
            }
        } else {
            when {
                mins < 60L -> "${mins.coerceAtLeast(1)}m ago"
                hours < 24L -> "${hours}h ago"
                else -> "${days}d ago"
            }
        }
    }

    /**
     * Fetches official 1-gram Logam Mulia Antam retail & buyback prices (Rp/gram) from Logam Mulia
     * when reachable, falling back cleanly to a spot-calibrated XAU/IDR Antam quote when offline.
     */
    suspend fun fetchAntamGoldPrices(
        spotXauUsd: Double?,
        usdToIdrRate: Double
    ): com.example.domain.AntamGoldPriceQuote = withContext(Dispatchers.IO) {
        val resolvedLiveSpot = spotXauUsd?.takeIf { it.isFinite() && it > 500.0 }
            ?: runCatching {
                fetchYahooChart("GC=F", "5d", "1d")?.regularMarketPrice
                    ?: fetchYahooChart("XAUUSD=X", "5d", "1d")?.regularMarketPrice
            }.getOrNull()?.takeIf { it.isFinite() && it > 500.0 }
        val safeSpot = resolvedLiveSpot ?: 4_150.0
        val safeFx = if (usdToIdrRate.isFinite() && usdToIdrRate > 1_000.0) usdToIdrRate else 16_350.0
        val fallbackQuote = com.example.domain.GoldPortfolioEngine.deriveAntamFromSpot(safeSpot, safeFx)

        try {
            val retailHtml = fetchHtmlText("https://www.logammulia.com/id/harga-emas-hari-ini")
            val buybackHtml = fetchHtmlText("https://www.logammulia.com/id/sell-gold")
            val parsedRetail = parseAntam1GramRetailFromHtml(retailHtml)
            val parsedBuyback = parseAntamBuybackFromHtml(buybackHtml, retailHtml, parsedRetail)
            val galeriHtml = runCatching { fetchHtmlText("https://galeri24.co.id/harga-emas") }.getOrNull()
            val galeriRetail = parseIssuer1GramRetailFromHtml(galeriHtml, listOf("galeri\\s*24", "galeri24"))
            val ubsRetail = parseIssuer1GramRetailFromHtml(galeriHtml, listOf("ubs"))
            val pegadaianPair = parsePegadaianDigitalRatesFromHtml(galeriHtml)

            if (parsedRetail != null && parsedRetail in 500_000.0..25_000_000.0) {
                val resolvedBuyback = parsedBuyback?.takeIf {
                    it in 400_000.0..parsedRetail && it >= parsedRetail * 0.78
                } ?: (kotlin.math.round((parsedRetail * 0.932) / 1000.0) * 1000.0)
                return@withContext com.example.domain.AntamGoldPriceQuote(
                    retailPricePerGramIdr = parsedRetail,
                    buybackPricePerGramIdr = resolvedBuyback,
                    sourceLabel = "LOGAM_MULIA_ANTAM",
                    isOfficialLiveFeed = true,
                    isManualOverride = false,
                    fetchedAtMillis = System.currentTimeMillis(),
                    pegadaianBuyPerGramIdr = pegadaianPair?.first,
                    pegadaianBuybackPerGramIdr = pegadaianPair?.second,
                    galeri24RetailPerGramIdr = galeriRetail,
                    galeri24BuybackPerGramIdr = galeriRetail?.let { kotlin.math.round((it * 0.94) / 1000.0) * 1000.0 },
                    ubsRetailPerGramIdr = ubsRetail,
                    ubsBuybackPerGramIdr = ubsRetail?.let { kotlin.math.round((it * 0.938) / 1000.0) * 1000.0 }
                )
            }

            // Secondary Indonesian official bullion aggregator fallback if Logam Mulia HTML blocked
            val hargaEmasHtml = fetchHtmlText("https://www.harga-emas.org/")
            val secondaryRetail = parseAntam1GramRetailFromHtml(hargaEmasHtml)
            val secondaryBuyback = parseAntamBuybackFromHtml(hargaEmasHtml, retailHtml, secondaryRetail)
            val secondaryGaleri = galeriRetail ?: parseIssuer1GramRetailFromHtml(hargaEmasHtml, listOf("galeri\\s*24", "galeri24"))
            val secondaryUbs = ubsRetail ?: parseIssuer1GramRetailFromHtml(hargaEmasHtml, listOf("ubs"))
            val secondaryPegadaian = pegadaianPair ?: parsePegadaianDigitalRatesFromHtml(hargaEmasHtml)
            if (secondaryRetail != null && secondaryRetail in 500_000.0..25_000_000.0) {
                val resolvedBuyback = secondaryBuyback?.takeIf {
                    it in 400_000.0..secondaryRetail && it >= secondaryRetail * 0.78
                } ?: (kotlin.math.round((secondaryRetail * 0.932) / 1000.0) * 1000.0)
                return@withContext com.example.domain.AntamGoldPriceQuote(
                    retailPricePerGramIdr = secondaryRetail,
                    buybackPricePerGramIdr = resolvedBuyback,
                    sourceLabel = "HARGA_EMAS_ANTAM",
                    isOfficialLiveFeed = true,
                    isManualOverride = false,
                    fetchedAtMillis = System.currentTimeMillis(),
                    pegadaianBuyPerGramIdr = secondaryPegadaian?.first,
                    pegadaianBuybackPerGramIdr = secondaryPegadaian?.second,
                    galeri24RetailPerGramIdr = secondaryGaleri,
                    galeri24BuybackPerGramIdr = secondaryGaleri?.let { kotlin.math.round((it * 0.94) / 1000.0) * 1000.0 },
                    ubsRetailPerGramIdr = secondaryUbs,
                    ubsBuybackPerGramIdr = secondaryUbs?.let { kotlin.math.round((it * 0.938) / 1000.0) * 1000.0 }
                )
            }

            // Tertiary Pegadaian/Galeri24 Antam reference page
            val tertiaryRetail = parseAntam1GramRetailFromHtml(galeriHtml) ?: galeriRetail
            val tertiaryBuyback = parseAntamBuybackFromHtml(galeriHtml, retailHtml, tertiaryRetail)
            if (tertiaryRetail != null && tertiaryRetail in 500_000.0..25_000_000.0) {
                val resolvedBuyback = tertiaryBuyback?.takeIf {
                    it in 400_000.0..tertiaryRetail && it >= tertiaryRetail * 0.78
                } ?: (kotlin.math.round((tertiaryRetail * 0.932) / 1000.0) * 1000.0)
                return@withContext com.example.domain.AntamGoldPriceQuote(
                    retailPricePerGramIdr = tertiaryRetail,
                    buybackPricePerGramIdr = resolvedBuyback,
                    sourceLabel = "GALERI24_ANTAM",
                    isOfficialLiveFeed = true,
                    isManualOverride = false,
                    fetchedAtMillis = System.currentTimeMillis(),
                    pegadaianBuyPerGramIdr = pegadaianPair?.first,
                    pegadaianBuybackPerGramIdr = pegadaianPair?.second,
                    galeri24RetailPerGramIdr = galeriRetail,
                    galeri24BuybackPerGramIdr = galeriRetail?.let { kotlin.math.round((it * 0.94) / 1000.0) * 1000.0 },
                    ubsRetailPerGramIdr = ubsRetail,
                    ubsBuybackPerGramIdr = ubsRetail?.let { kotlin.math.round((it * 0.938) / 1000.0) * 1000.0 }
                )
            }
        } catch (_: Exception) {
            // Fall through to spot-calibrated XAU/IDR reference
        }
        fallbackQuote
    }

    private fun fetchHtmlText(url: String): String? {
        return try {
            val req = Request.Builder()
                .url(url)
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
                )
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                resp.body?.string()
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun stripHtmlToCleanText(html: String?): String {
        if (html.isNullOrBlank()) return ""
        return html
            .replace(Regex("(?is)<script[^>]*>.*?</script>"), " ")
            .replace(Regex("(?is)<style[^>]*>.*?</style>"), " ")
            .replace(Regex("<[^>]+>"), " ")
            .replace("&nbsp;", " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    internal fun parseIssuer1GramRetailFromHtml(html: String?, issuerPatterns: List<String>): Double? {
        val clean = stripHtmlToCleanText(html)
        if (clean.isBlank()) return null
        val issuerGroup = issuerPatterns.joinToString("|")
        val regex = Regex(
            """(?:$issuerGroup)[\s\S]{0,180}?(?:1(?:[.,]0+)?\s*(?:gr(?:am)?|g)\b[\s\S]{0,120}?)?(?:Rp\.?\s*)?([1-9]\d?\.\d{3}\.\d{3}|[1-9]\d?,\d{3},\d{3})""",
            RegexOption.IGNORE_CASE
        )
        val rawNum = regex.find(clean)?.groupValues?.getOrNull(1) ?: return null
        val parsed = rawNum.replace(".", "").replace(",", "").toDoubleOrNull() ?: return null
        return parsed.takeIf { it in 500_000.0..25_000_000.0 }
    }

    internal fun parsePegadaianDigitalRatesFromHtml(html: String?): Pair<Double, Double>? {
        val clean = stripHtmlToCleanText(html)
        if (clean.isBlank()) return null
        val buyRegex = Regex(
            """(?:tabungan\s*emas|pegadaian)[\s\S]{0,160}?(?:beli|jual\s*pegadaian)[\s\S]{0,80}?(?:Rp\.?\s*)?(\d{1,3}(?:[.,]\d{3})+|\d{6,8})""",
            RegexOption.IGNORE_CASE
        )
        val sellRegex = Regex(
            """(?:tabungan\s*emas|pegadaian)[\s\S]{0,180}?(?:jual|buyback)[\s\S]{0,80}?(?:Rp\.?\s*)?(\d{1,3}(?:[.,]\d{3})+|\d{6,8})""",
            RegexOption.IGNORE_CASE
        )
        val rawBuy = buyRegex.find(clean)?.groupValues?.getOrNull(1)?.replace(".", "")?.replace(",", "")?.toDoubleOrNull()
        val rawSell = sellRegex.find(clean)?.groupValues?.getOrNull(1)?.replace(".", "")?.replace(",", "")?.toDoubleOrNull()
        if (rawBuy == null) return null
        // Pegadaian sometimes quotes per 0.01 gram (e.g., Rp 17.500 -> multiply by 100 for 1g)
        val buyPerGram = if (rawBuy in 5_000.0..200_000.0) rawBuy * 100.0 else rawBuy
        val sellPerGram = rawSell?.let { if (it in 5_000.0..200_000.0) it * 100.0 else it }
            ?: (kotlin.math.round((buyPerGram * 0.97) / 100.0) * 100.0)
        return if (buyPerGram in 500_000.0..25_000_000.0 && sellPerGram in 400_000.0..buyPerGram) {
            buyPerGram to sellPerGram
        } else null
    }

    internal fun parseAntam1GramRetailFromHtml(html: String?): Double? {
        val clean = stripHtmlToCleanText(html)
        if (clean.isBlank()) return null
        // Strict match for 1 gram / 1.0 gr row (avoiding 0.5 gr or 100 gr rows)
        val rowRegex = Regex(
            """(?<!\d|\.)1(?:[.,]0+)?\s*(?:gr(?:am)?|g)\b[\s\S]{0,160}?(?:Rp\.?\s*)?([1-9]\d?\.\d{3}\.\d{3}|[1-9]\d?,\d{3},\d{3})""",
            RegexOption.IGNORE_CASE
        )
        val hargaDasarRegex = Regex(
            """(?:harga\s*dasar|antam\s*1\s*gr(?:am)?)[\s\S]{0,120}?(?:Rp\.?\s*)?([1-9]\d?\.\d{3}\.\d{3}|[1-9]\d?,\d{3},\d{3})""",
            RegexOption.IGNORE_CASE
        )
        val rawNum = rowRegex.find(clean)?.groupValues?.getOrNull(1)
            ?: hargaDasarRegex.find(clean)?.groupValues?.getOrNull(1)
            ?: return null
        return rawNum.replace(".", "").replace(",", "").toDoubleOrNull()
    }

    internal fun parseAntamBuybackFromHtml(
        buybackHtml: String?,
        retailHtml: String?,
        retailPrice: Double?
    ): Double? {
        val combined = listOfNotNull(stripHtmlToCleanText(buybackHtml), stripHtmlToCleanText(retailHtml))
            .filter { it.isNotBlank() }
            .joinToString("\n")
        if (combined.isBlank()) return null
        val buybackRegex = Regex(
            """(?:buyback|harga\s*buyback|jual\s*kembali)[\s\S]{0,220}?(?:Rp\.?\s*)?([1-9]\d?\.\d{3}\.\d{3}|[1-9]\d?,\d{3},\d{3})""",
            RegexOption.IGNORE_CASE
        )
        val raw = buybackRegex.find(combined)?.groupValues?.getOrNull(1) ?: return null
        val parsed = raw.replace(".", "").replace(",", "").toDoubleOrNull() ?: return null
        if (retailPrice != null && (parsed > retailPrice || parsed < retailPrice * 0.72)) return null
        return parsed
    }
}

data class ResearchNewsPlan(
    val yahooQuery: String,
    val rssQuery: String,
    val targetAssets: List<ResolvedAsset>,
    val relevanceKeywords: List<String>
)

private data class FinancialConceptAlias(
    val triggers: List<String>,
    val yahooTerms: String,
    val rssTermsId: String,
    val rssTermsEn: String,
    val matchTokens: List<String>,
    val assetSymbol: String? = null
)

private val RESEARCH_STOPWORDS = setOf(
    "bagaimana", "gimana", "mengapa", "kenapa", "apakah", "berapa", "kapan", "tolong",
    "jelaskan", "analisis", "analisa", "prospek", "prediksi", "menurut", "saya", "kami",
    "kamu", "anda", "untuk", "dengan", "dari", "yang", "dan", "atau", "pada", "dalam",
    "tentang", "soal", "terkait", "berdasarkan", "berita", "hari", "ini", "minggu", "bulan",
    "tahun", "saat", "sekarang", "terkini", "terbaru", "akan", "bisa", "harus", "bagus",
    "naik", "turun", "beli", "jual", "kondisi", "arah", "dampak", "pengaruh", "strategi",
    "what", "how", "why", "when", "where", "which", "should", "could", "would", "please",
    "explain", "analyze", "analysis", "outlook", "forecast", "today", "week", "month", "year",
    "now", "latest", "current", "news", "about", "with", "from", "that", "this", "the",
    "and", "for", "into", "over", "market", "pasar", "harga", "price", "saham", "stock", "stocks"
)

private val FINANCIAL_CONCEPT_ALIASES = listOf(
    FinancialConceptAlias(
        triggers = listOf("emas", "gold", "xau", "xauusd", "antam", "logam mulia", "bullion"),
        yahooTerms = "gold price XAUUSD bullion",
        rssTermsId = "harga emas dunia XAUUSD",
        rssTermsEn = "gold price XAUUSD",
        matchTokens = listOf("gold", "emas", "xau", "bullion", "antam"),
        assetSymbol = "XAUUSD"
    ),
    FinancialConceptAlias(
        triggers = listOf("perak", "silver", "xag", "xagusd"),
        yahooTerms = "silver price XAGUSD",
        rssTermsId = "harga perak dunia",
        rssTermsEn = "silver price XAGUSD",
        matchTokens = listOf("silver", "perak", "xag"),
        assetSymbol = "XAGUSD"
    ),
    FinancialConceptAlias(
        triggers = listOf("minyak", "oil", "crude", "brent", "wti", "opec"),
        yahooTerms = "crude oil price Brent WTI OPEC",
        rssTermsId = "harga minyak mentah Brent WTI",
        rssTermsEn = "crude oil price Brent WTI",
        matchTokens = listOf("oil", "minyak", "brent", "wti", "crude", "opec"),
        assetSymbol = "OIL"
    ),
    FinancialConceptAlias(
        triggers = listOf(
            "rupiah", "usdidr", "usd/idr", "usd idr", "idr", "usd",
            "kurs", "dolar", "dollar", "valas", "forex", "nilai tukar", "bank indonesia"
        ),
        yahooTerms = "USD IDR rupiah exchange rate Bank Indonesia currency",
        rssTermsId = "kurs rupiah dolar USD IDR Bank Indonesia",
        rssTermsEn = "USD IDR rupiah exchange rate Bank Indonesia",
        matchTokens = listOf("rupiah", "idr", "usd", "usdidr", "usd/idr", "bank indonesia", "kurs", "dolar", "dollar", "valas", "forex", "nilai tukar"),
        assetSymbol = "USDIDR"
    ),
    FinancialConceptAlias(
        triggers = listOf("s&p", "s&p 500", "spx", "spy", "wall street", "dow", "nasdaq", "qqq", "ndx"),
        yahooTerms = "S&P 500 SPY Nasdaq Wall Street stocks",
        rssTermsId = "S&P 500 Nasdaq Wall Street saham AS",
        rssTermsEn = "S&P 500 SPY Nasdaq Wall Street",
        matchTokens = listOf("s&p", "spx", "spy", "nasdaq", "qqq", "ndx", "wall street", "dow"),
        assetSymbol = "SPY"
    ),
    FinancialConceptAlias(
        triggers = listOf("fed", "the fed", "suku bunga", "interest rate", "fomc", "powell", "inflasi", "inflation", "cpi", "yield"),
        yahooTerms = "Federal Reserve FOMC interest rates CPI inflation treasury yield",
        rssTermsId = "suku bunga The Fed inflasi obligasi",
        rssTermsEn = "Federal Reserve interest rates inflation",
        matchTokens = listOf("fed", "fomc", "powell", "rate", "rates", "suku bunga", "inflasi", "inflation", "cpi", "yield")
    ),
    FinancialConceptAlias(
        triggers = listOf("bitcoin", "btc", "kripto", "crypto", "ethereum", "eth", "solana", "sol"),
        yahooTerms = "Bitcoin BTC Ethereum crypto ETF market",
        rssTermsId = "Bitcoin kripto Ethereum harga crypto",
        rssTermsEn = "Bitcoin BTC Ethereum crypto news",
        matchTokens = listOf("bitcoin", "btc", "crypto", "kripto", "ethereum", "eth", "solana", "sol", "blockchain"),
        assetSymbol = "BTC"
    ),
    FinancialConceptAlias(
        triggers = listOf("ihsg", "idx", "bei", "bursa efek indonesia", "bank central asia", "bbca", "bbri", "bmri", "tlkm"),
        yahooTerms = "Indonesia IHSG IDX stocks banking",
        rssTermsId = "saham IHSG Bursa Efek Indonesia",
        rssTermsEn = "Indonesia IDX IHSG stock market",
        matchTokens = listOf("ihsg", "idx", "bei", "indonesia", "bbca", "bbri", "bmri", "tlkm", "bca", "bri", "mandiri"),
        assetSymbol = "IHSG"
    ),
    FinancialConceptAlias(
        triggers = listOf("semikonduktor", "semiconductor", "chip", "gpu", "nvidia", "nvda", "amd", "apple", "aapl", "microsoft", "msft", "google", "googl", "tesla", "tsla"),
        yahooTerms = "AI semiconductor Nvidia tech stocks",
        rssTermsId = "saham teknologi AI semikonduktor Nvidia",
        rssTermsEn = "AI semiconductor Nvidia tech stocks",
        matchTokens = listOf("ai", "chip", "semiconductor", "semikonduktor", "gpu", "nvidia", "nvda", "amd", "apple", "aapl", "microsoft", "msft", "google", "googl", "tesla", "tsla")
    )
)

private fun containsTokenOrPhrase(haystackLower: String, termLower: String): Boolean {
    if (termLower.isBlank()) return false
    return if (termLower.length <= 4 && termLower.all { it.isLetterOrDigit() }) {
        Regex("""\b${Regex.escape(termLower)}\b""").containsMatchIn(haystackLower)
    } else {
        haystackLower.contains(termLower)
    }
}

fun extractResearchSearchPlan(question: String, language: AppLanguage): ResearchNewsPlan {
    val normalized = question.lowercase()
    val matchedAssets = LinkedHashMap<String, ResolvedAsset>()
    val relevanceKeywords = LinkedHashSet<String>()
    val yahooSegments = LinkedHashSet<String>()
    val rssSegments = LinkedHashSet<String>()

    // 1. Detect specific tickers / names from POPULAR_ASSETS_INDEX
    SymbolResolver.POPULAR_ASSETS_INDEX.forEach { asset ->
        val symLower = asset.symbol.lowercase()
        val companyWords = asset.displayName
            .substringBefore("(")
            .replace(Regex("\\b(Tbk|Persero|Inc\\.?|Corp\\.?|Corporation|Company|Ltd\\.?|PLC)\\b", RegexOption.IGNORE_CASE), "")
            .trim()
            .lowercase()
        val firstCompanyToken = companyWords.split(" ").firstOrNull { it.length >= 4 }.orEmpty()
        val matched = containsTokenOrPhrase(normalized, symLower) ||
            (companyWords.length >= 4 && normalized.contains(companyWords)) ||
            (firstCompanyToken.isNotBlank() && firstCompanyToken != "bank" && containsTokenOrPhrase(normalized, firstCompanyToken))
        if (matched) {
            matchedAssets[asset.symbol] = asset
            relevanceKeywords.add(symLower)
            if (companyWords.isNotBlank()) relevanceKeywords.add(companyWords.substringBefore(" "))
            yahooSegments.add("${asset.symbol} $companyWords".trim())
            rssSegments.add(if (language == AppLanguage.ID) "${asset.symbol} $companyWords" else "${asset.symbol} $companyWords")
        }
    }

    // 2. Detect semantic financial themes (gold, oil, rupiah, fed, crypto, IHSG, S&P 500, tech)
    FINANCIAL_CONCEPT_ALIASES.forEach { alias ->
        if (alias.triggers.any { trig -> containsTokenOrPhrase(normalized, trig) }) {
            yahooSegments.add(alias.yahooTerms)
            rssSegments.add(if (language == AppLanguage.ID) alias.rssTermsId else alias.rssTermsEn)
            relevanceKeywords.addAll(alias.matchTokens)
            alias.assetSymbol?.let { sym ->
                SymbolResolver.POPULAR_ASSETS_INDEX.firstOrNull { it.symbol.equals(sym, ignoreCase = true) }?.let { asset ->
                    matchedAssets.putIfAbsent(asset.symbol, asset)
                }
            }
        }
    }

    // 3. Extract remaining meaningful non-stopword content tokens
    val rawTokens = normalized
        .replace(Regex("[^\\p{L}\\p{N}\\s&.-]"), " ")
        .split(Regex("\\s+"))
        .map { it.trim('.', '-') }
        .filter { it.length >= 2 && it !in RESEARCH_STOPWORDS }
        .distinct()

    if (rawTokens.isNotEmpty()) {
        relevanceKeywords.addAll(rawTokens.filter { it.length >= 3 })
    }

    val yahooQuery = when {
        yahooSegments.isNotEmpty() -> (yahooSegments + rawTokens.take(3)).joinToString(" ").take(95)
        rawTokens.isNotEmpty() -> rawTokens.take(6).joinToString(" ").take(95)
        else -> "stock market gold economy today"
    }

    val rssQuery = when {
        rssSegments.isNotEmpty() -> (rssSegments.take(2) + rawTokens.take(3)).distinct().joinToString(" ").take(95)
        rawTokens.isNotEmpty() -> rawTokens.take(6).joinToString(" ").take(95)
        else -> if (language == AppLanguage.ID) "pasar saham IHSG harga emas ekonomi hari ini" else "stock market gold economy news today"
    }

    return ResearchNewsPlan(
        yahooQuery = yahooQuery.trim(),
        rssQuery = rssQuery.trim(),
        targetAssets = matchedAssets.values.toList(),
        relevanceKeywords = relevanceKeywords.toList()
    )
}

fun isDirectArticleUrl(url: String): Boolean {
    val trimmed = url.trim().substringBefore("#")
    if (!trimmed.startsWith("http://", ignoreCase = true) &&
        !trimmed.startsWith("https://", ignoreCase = true)
    ) return false
    val lower = trimmed.lowercase()
    val blockedHosts = listOf(
        "news.google.com",
        "google.com",
        "consent.google.",
        "accounts.google.",
        "gstatic.com",
        "schema.org",
        "w3.org",
        "doubleclick.net",
        "googletagmanager.com"
    )
    if (blockedHosts.any { lower.contains(it) }) return false
    val noScheme = trimmed.substringAfter("://", "")
    val rawPathWithQuery = noScheme.substringAfter("/", "")
    val rawPath = rawPathWithQuery.substringBefore("?").trim('/')
    val query = rawPathWithQuery.substringAfter("?", "")
    val hasArticleQuery = query.contains("id=", ignoreCase = true) ||
        query.contains("p=", ignoreCase = true) ||
        query.contains("article", ignoreCase = true) ||
        query.contains("story", ignoreCase = true)
    if (hasArticleQuery && query.length >= 4) return true
    if (rawPath.isBlank()) return false
    val segments = rawPath.split('/').filter { it.isNotBlank() }
    val genericLandingSegments = setOf(
        "home", "index", "index.html", "index.php", "news", "berita",
        "market", "markets", "pasar", "finance", "economy", "ekonomi",
        "tech", "technology", "crypto", "commodities", "id", "en"
    )
    if (segments.size == 1) {
        val single = segments.first().lowercase()
        if (single in genericLandingSegments) return false
        return single.length >= 12 && (single.contains('-') || single.any { it.isDigit() } || single.endsWith(".html"))
    }
    return rawPath.length >= 6
}

fun scoreHeadlineForQuery(headline: MarketHeadline, plan: ResearchNewsPlan): Int {
    val titleLower = headline.title.lowercase()
    val excerptLower = headline.excerpt.lowercase()
    val relLower = headline.relatedSymbol.lowercase()
    var score = 0

    for (asset in plan.targetAssets) {
        if (relLower.isNotBlank() && relLower == asset.symbol.lowercase()) {
            score += 6
        }
    }
    for (kw in plan.relevanceKeywords) {
        if (containsTokenOrPhrase(titleLower, kw)) {
            score += 4
        } else if (excerptLower.isNotBlank() && containsTokenOrPhrase(excerptLower, kw)) {
            score += 2
        }
    }
    return score
}

