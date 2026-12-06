package com.example.data

import android.util.Log
import com.example.domain.Candle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.log10
import kotlin.math.roundToInt

data class TradingViewLiveQuote(
    val tvSymbol: String,
    val lastPrice: Double,
    val changePercent: Double,
    val changeAbs: Double,
    val previousClose: Double,
    val openPrice: Double?,
    val highPrice: Double?,
    val lowPrice: Double?,
    val volume: Long?,
    val priceScale: Int = 100,
    val isExtendedHours: Boolean = false,
    val timestampMillis: Long = System.currentTimeMillis()
) {
    /**
     * Builds a real session price trajectory from the live quote's reported OHLC figures
     * (previousClose -> open -> intraday extreme 1 -> intraday extreme 2 -> lastPrice)
     * so mini-charts reflect genuine session range instead of a 2-point straight line
     * while multi-bar intraday candles are loading or rate-limited.
     */
    fun buildRealSessionSparkline(): List<Double> {
        val prev = previousClose.takeIf { it.isFinite() && it > 0.0 }
        val last = lastPrice.takeIf { it.isFinite() && it > 0.0 } ?: return emptyList()
        val open = openPrice?.takeIf { it.isFinite() && it > 0.0 } ?: prev ?: last
        val high = highPrice?.takeIf { it.isFinite() && it > 0.0 }
        val low = lowPrice?.takeIf { it.isFinite() && it > 0.0 }

        val raw = buildList {
            if (prev != null) add(prev)
            add(open)
            if (high != null && low != null) {
                if (last >= open) {
                    add(low)
                    add(high)
                } else {
                    add(high)
                    add(low)
                }
            } else {
                if (low != null) add(low)
                if (high != null) add(high)
            }
            add(last)
        }

        val deduped = mutableListOf<Double>()
        for (p in raw) {
            if (deduped.isEmpty() || kotlin.math.abs(deduped.last() - p) > 1e-9) {
                deduped.add(p)
            }
        }
        return if (deduped.size >= 2) deduped else listOf(prev ?: last, last)
    }
}

/**
 * Direct Real-Time TradingView Connector:
 * 1. Connects to TradingView's live WebSocket (`wss://data.tradingview.com/socket.io/websocket`)
 *    for millisecond-level real-time quote (`qsd`) streaming — including extended-hours (`rtc`),
 *    bid/ask fallback for FX/Metals, and exact `pricescale` precision.
 * 2. Connects to TradingView's Global Scanner API (`https://scanner.tradingview.com/global/scan`)
 *    for ultra-fast batch synchronization across global exchanges (prioritizing primary exchange
 *    symbols so candidate brokers never overwrite each other).
 */
class TradingViewRealtimeClient(
    private val httpClient: OkHttpClient
) {
    companion object {
        private const val TAG = "TradingViewRealtime"
        private const val SCANNER_URL = "https://scanner.tradingview.com/global/scan"
        private const val WS_URL = "wss://data.tradingview.com/socket.io/websocket?from=chart%2F&type=chart"
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 15; Pixel 9) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Mobile Safari/537.36"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private const val WS_STALE_FALLBACK_MS = 3_500L

        /**
         * Returns candidate TradingView ticker identifiers in strict priority order.
         * Index 0 is always the canonical primary ticker (matching TradingView web/mobile defaults).
         */
        fun candidateTradingViewTickers(asset: ResolvedAsset): List<String> {
            val primary = asset.tvSymbol.uppercase().trim()
            val sym = asset.symbol.uppercase().trim()
            val extras = when (sym) {
                "OIL" -> listOf("NYMEX:CL1!", "TVC:USOIL", "WTI", "USOIL")
                "BRENT" -> listOf("TVC:UKOIL", "ICEENDEX:BRN1!", "ICEEUR:BRN1!")
                "XAUUSD" -> listOf("OANDA:XAUUSD", "FOREXCOM:XAUUSD", "TVC:GOLD")
                "GOLD" -> listOf("COMEX:GC1!", "OANDA:XAUUSD", "TVC:GOLD")
                "XAGUSD" -> listOf("OANDA:XAGUSD", "FOREXCOM:XAGUSD", "TVC:SILVER")
                "COPPER" -> listOf("COMEX:HG1!", "CAPITALCOM:COPPER")
                "NATGAS" -> listOf("NYMEX:NG1!", "CAPITALCOM:NATURALGAS")
                "SPX" -> listOf("SP:SPX", "FOREXCOM:SPX500", "TVC:SPX", "CBOE:SPX")
                "NDX" -> listOf("NASDAQ:NDX", "FOREXCOM:NSXUSD", "TVC:NDX")
                "DJI" -> listOf("DJ:DJI", "TVC:DJI", "FOREXCOM:DJI")
                "IHSG" -> listOf("IDX:COMPOSITE", "TVC:COMPOSITE")
                "USDIDR" -> listOf("FX_IDC:USDIDR", "OANDA:USDIDR")
                "EURUSD" -> listOf("FX_IDC:EURUSD", "OANDA:EURUSD", "FX:EURUSD")
                else -> emptyList()
            }
            return (listOf(primary) + extras).distinct()
        }

        /**
         * Converts TradingView's `pricescale` (e.g., 100 -> 2, 1000 -> 3, 100000 -> 5) into decimal count.
         */
        fun decimalsFromPriceScale(priceScale: Int): Int {
            if (priceScale <= 1) return 0
            return log10(priceScale.toDouble()).roundToInt().coerceIn(0, 6)
        }

        /**
         * Determines whether incoming candidate ticker [incomingPriority] should be accepted
         * over the currently locked ticker priority [currentLockedPriority].
         * Lower index = higher priority. Prevents broker A & broker B from fighting over ticks.
         */
        fun shouldAcceptCandidatePriority(
            currentLockedPriority: Int,
            incomingPriority: Int
        ): Boolean {
            if (incomingPriority < 0) return false
            if (currentLockedPriority < 0) return true
            return incomingPriority <= currentLockedPriority
        }
    }

    private data class MutableSymbolQuoteState(
        var lastPrice: Double = 0.0,
        var changePercent: Double = 0.0,
        var changeAbs: Double = 0.0,
        var previousClose: Double = 0.0,
        var openPrice: Double? = null,
        var highPrice: Double? = null,
        var lowPrice: Double? = null,
        var volume: Long? = null,
        var priceScale: Int = 100,
        var currentSession: String = "",
        var isExtendedHours: Boolean = false
    )

    private val wsClient: OkHttpClient = httpClient.newBuilder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS) // Keep WebSocket stream open continuously
        .pingInterval(15, TimeUnit.SECONDS)
        .build()

    private val fastScanClient: OkHttpClient = httpClient.newBuilder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .build()

    private val latestQuoteMemory = ConcurrentHashMap<String, TradingViewLiveQuote>()

    fun getCachedQuote(tvSymbol: String): TradingViewLiveQuote? = latestQuoteMemory[tvSymbol.uppercase()]

    /**
     * Fetches real-time quotes directly from TradingView's Global Scanner endpoint in a single batch HTTP POST.
     * Supports extended-hours (`premarket_close` / `postmarket_close`) and `pricescale`, and enforces
     * strict candidate priority so lower-priority brokers never overwrite primary tickers.
     */
    suspend fun fetchLiveQuotesBatch(assets: List<ResolvedAsset>): Map<String, TradingViewLiveQuote> =
        withContext(Dispatchers.IO) {
            if (assets.isEmpty()) return@withContext emptyMap()
            val uniqueAssets = assets.distinctBy { it.tvSymbol.uppercase() }
            val tickerToCanonical = LinkedHashMap<String, Pair<String, Int>>() // ticker -> (canonical, priorityIdx)
            val allTickers = JSONArray()

            for (asset in uniqueAssets) {
                val canonical = asset.tvSymbol.uppercase()
                val candidates = candidateTradingViewTickers(asset)
                candidates.forEachIndexed { idx, candidate ->
                    val upper = candidate.uppercase()
                    if (!tickerToCanonical.containsKey(upper)) {
                        tickerToCanonical[upper] = canonical to idx
                        allTickers.put(upper)
                    }
                }
            }

            val payload = JSONObject().apply {
                put(
                    "symbols",
                    JSONObject().apply {
                        put("tickers", allTickers)
                        put("query", JSONObject().apply { put("types", JSONArray()) })
                    }
                )
                put(
                    "columns",
                    JSONArray().apply {
                        put("close")            // 0
                        put("change")           // 1
                        put("change_abs")       // 2
                        put("open")             // 3
                        put("high")             // 4
                        put("low")              // 5
                        put("volume")           // 6
                        put("pricescale")       // 7
                        put("premarket_close")  // 8
                        put("premarket_change") // 9
                        put("postmarket_close") // 10
                        put("postmarket_change")// 11
                    }
                )
            }

            try {
                val req = Request.Builder()
                    .url(SCANNER_URL)
                    .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .header("User-Agent", USER_AGENT)
                    .header("Origin", "https://www.tradingview.com")
                    .header("Referer", "https://www.tradingview.com/")
                    .header("Accept", "application/json")
                    .build()

                fastScanClient.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@withContext emptyMap()
                    val bodyStr = res.body?.string().orEmpty()
                    if (bodyStr.isBlank()) return@withContext emptyMap()

                    val root = JSONObject(bodyStr)
                    val dataArr = root.optJSONArray("data") ?: return@withContext emptyMap()
                    val results = LinkedHashMap<String, TradingViewLiveQuote>()
                    val winningPriority = HashMap<String, Int>()

                    for (i in 0 until dataArr.length()) {
                        val item = dataArr.optJSONObject(i) ?: continue
                        val rawTicker = item.optString("s").uppercase()
                        val (canonical, priority) = tickerToCanonical[rawTicker] ?: continue
                        val d = item.optJSONArray("d") ?: continue

                        val close = d.optDouble(0, Double.NaN)
                        if (!close.isFinite() || close <= 0.0) continue

                        val changePct = d.optDouble(1, 0.0).let { if (it.isFinite()) it else 0.0 }
                        val changeAbs = d.optDouble(2, 0.0).let { if (it.isFinite()) it else 0.0 }
                        val open = d.optDouble(3, Double.NaN).takeIf { it.isFinite() && it > 0.0 }
                        val high = d.optDouble(4, Double.NaN).takeIf { it.isFinite() && it > 0.0 }
                        val low = d.optDouble(5, Double.NaN).takeIf { it.isFinite() && it > 0.0 }
                        val vol = d.optDouble(6, Double.NaN).takeIf { it.isFinite() && it >= 0.0 }?.toLong()
                        val priceScale = d.optInt(7, 100).takeIf { it in 1..1_000_000 } ?: 100
                        val preClose = d.optDouble(8, Double.NaN).takeIf { it.isFinite() && it > 0.0 }
                        val preChange = d.optDouble(9, Double.NaN).takeIf { it.isFinite() }
                        val postClose = d.optDouble(10, Double.NaN).takeIf { it.isFinite() && it > 0.0 }
                        val postChange = d.optDouble(11, Double.NaN).takeIf { it.isFinite() }

                        val prevClose = when {
                            changeAbs != 0.0 && (close - changeAbs) > 0.0 -> close - changeAbs
                            changePct != 0.0 && (1.0 + changePct / 100.0) > 0.0 -> close / (1.0 + changePct / 100.0)
                            else -> close
                        }

                        // Keep canonical regular close from TradingView Scanner so prices strictly match
                        // TradingView's main candlestick chart and never bounce against stale pre/post quotes.
                        val effectivePrice = close
                        val effectivePct = changePct
                        val effectiveAbs = changeAbs
                        val extended = false

                        val currentBest = winningPriority[canonical] ?: Int.MAX_VALUE
                        if (priority < currentBest) {
                            val quote = TradingViewLiveQuote(
                                tvSymbol = canonical,
                                lastPrice = effectivePrice,
                                changePercent = effectivePct,
                                changeAbs = effectiveAbs,
                                previousClose = prevClose,
                                openPrice = open,
                                highPrice = high,
                                lowPrice = low,
                                volume = vol,
                                priceScale = priceScale,
                                isExtendedHours = extended
                            )
                            winningPriority[canonical] = priority
                            results[canonical] = quote
                            latestQuoteMemory[canonical] = quote
                        }
                    }
                    results
                }
            } catch (e: Exception) {
                Log.w(TAG, "TradingView global scanner batch failed: ${e.message}")
                emptyMap()
            }
        }

    /**
     * Patches the latest candle in [candles] with TradingView's live price so the chart's rightmost
     * candlestick / line endpoint and dashed price line always match TradingView in real time.
     */
    fun patchCandlesWithLiveQuote(
        candles: List<Candle>,
        quote: TradingViewLiveQuote?,
        bucketDurationMs: Long = 0L,
        newBarLabel: String = "Live"
    ): List<Candle> {
        if (candles.isEmpty() || quote == null || !quote.lastPrice.isFinite() || quote.lastPrice <= 0.0) {
            return candles
        }
        val lastIdx = candles.lastIndex
        val last = candles[lastIdx]
        val livePrice = quote.lastPrice
        val hasLiveActivity = kotlin.math.abs(livePrice - last.close) > last.close * 1e-9 ||
            (quote.volume != null && quote.volume > last.volume)
        val shouldRolloverBar = bucketDurationMs > 0L &&
            last.timestampMillis > 0L &&
            quote.timestampMillis >= last.timestampMillis + bucketDurationMs &&
            hasLiveActivity

        if (shouldRolloverBar) {
            val openPrice = last.close.takeIf { it.isFinite() && it > 0.0 } ?: livePrice
            val rolled = Candle(
                timestampMillis = quote.timestampMillis,
                label = newBarLabel,
                open = openPrice,
                high = maxOf(openPrice, livePrice),
                low = minOf(openPrice, livePrice).coerceAtLeast(1e-6),
                close = livePrice,
                volume = quote.volume?.takeIf { it > 0L } ?: 0L
            )
            return if (candles.size >= 420) {
                candles.drop(1) + rolled
            } else {
                candles + rolled
            }
        }

        // Only expand the forming candle's high/low using the exact livePrice so daily quote high/low
        // never artificially stretches an intraday (5m/15m/1H) candle's wicks.
        val updatedHigh = maxOf(last.high, last.open, livePrice)
        val baseLow = if (last.low > 0.0) minOf(last.low, last.open, livePrice) else minOf(last.open, livePrice)
        val updatedLow = baseLow.coerceAtLeast(1e-6)
        val updatedVolume = quote.volume?.takeIf { it > 0L }?.let { maxOf(last.volume, it) } ?: last.volume
        if (last.close == livePrice &&
            last.high == updatedHigh &&
            last.low == updatedLow &&
            last.volume == updatedVolume
        ) {
            return candles
        }
        val mutable = candles.toMutableList()
        mutable[lastIdx] = last.copy(
            close = livePrice,
            high = updatedHigh,
            low = updatedLow,
            volume = updatedVolume
        )
        return mutable
    }

    /**
     * Streams millisecond-latency live price updates for a single [asset] directly from TradingView:
     * - Locks onto the highest-priority responding ticker so multi-broker candidates NEVER collide.
     * - Subscribes to extended-hours (`rtc`, `rch`, `rchp`, `current_session`), `bid`/`ask`, and `pricescale`.
     * - Only falls back to HTTP scanner polling when WebSocket has been silent > 3.5s, preventing
     *   stale scanner closes from ever overwriting fresh live WebSocket ticks!
     */
    fun streamRealtimeAssetTicks(asset: ResolvedAsset): Flow<TradingViewLiveQuote> = callbackFlow {
        val canonical = asset.tvSymbol.uppercase()
        val candidates = candidateTradingViewTickers(asset)
        val candidatePriority = candidates.mapIndexed { idx, ticker -> ticker.uppercase() to idx }.toMap()
        val closed = AtomicBoolean(false)
        val lastWsTickMillis = AtomicLong(0L)

        val stateLock = Any()
        var lockedPriority = -1
        val perTickerState = HashMap<String, MutableSymbolQuoteState>()

        fun seedState(ticker: String): MutableSymbolQuoteState {
            return perTickerState.getOrPut(ticker) {
                val cached = latestQuoteMemory[canonical]
                MutableSymbolQuoteState(
                    lastPrice = cached?.lastPrice ?: 0.0,
                    changePercent = cached?.changePercent ?: 0.0,
                    changeAbs = cached?.changeAbs ?: 0.0,
                    previousClose = cached?.previousClose ?: 0.0,
                    openPrice = cached?.openPrice,
                    highPrice = cached?.highPrice,
                    lowPrice = cached?.lowPrice,
                    volume = cached?.volume,
                    priceScale = cached?.priceScale ?: 100,
                    isExtendedHours = cached?.isExtendedHours ?: false
                )
            }
        }

        fun applyAndEmit(
            tickerKey: String,
            priority: Int,
            vObj: JSONObject?,
            scannerQuote: TradingViewLiveQuote? = null
        ) {
            if (closed.get()) return
            val quote = synchronized(stateLock) {
                if (scannerQuote == null) {
                    if (!shouldAcceptCandidatePriority(lockedPriority, priority)) return
                    if (lockedPriority < 0 || priority < lockedPriority) {
                        lockedPriority = priority
                    }
                }
                val st = seedState(tickerKey)
                if (scannerQuote != null) {
                    st.lastPrice = scannerQuote.lastPrice
                    st.changePercent = scannerQuote.changePercent
                    st.changeAbs = scannerQuote.changeAbs
                    if (scannerQuote.previousClose > 0.0) st.previousClose = scannerQuote.previousClose
                    if (scannerQuote.openPrice != null) st.openPrice = scannerQuote.openPrice
                    if (scannerQuote.highPrice != null) st.highPrice = scannerQuote.highPrice
                    if (scannerQuote.lowPrice != null) st.lowPrice = scannerQuote.lowPrice
                    if (scannerQuote.volume != null) st.volume = scannerQuote.volume
                    if (scannerQuote.priceScale > 1) st.priceScale = scannerQuote.priceScale
                    st.isExtendedHours = scannerQuote.isExtendedHours
                } else if (vObj != null) {
                    if (!mergeWsFields(st, vObj)) return
                }
                if (st.lastPrice <= 0.0) return
                TradingViewLiveQuote(
                    tvSymbol = canonical,
                    lastPrice = st.lastPrice,
                    changePercent = st.changePercent,
                    changeAbs = st.changeAbs,
                    previousClose = if (st.previousClose > 0.0) st.previousClose else st.lastPrice,
                    openPrice = st.openPrice,
                    highPrice = st.highPrice?.let { maxOf(it, st.lastPrice) } ?: st.lastPrice,
                    lowPrice = st.lowPrice?.let { minOf(it, st.lastPrice) } ?: st.lastPrice,
                    volume = st.volume,
                    priceScale = st.priceScale,
                    isExtendedHours = st.isExtendedHours,
                    timestampMillis = System.currentTimeMillis()
                )
            }
            latestQuoteMemory[canonical] = quote
            trySend(quote)
        }

        val quoteSessionId = "qs_" + UUID.randomUUID().toString().replace("-", "").take(12)
        val wsRequest = Request.Builder()
            .url(WS_URL)
            .header("User-Agent", USER_AGENT)
            .header("Origin", "https://www.tradingview.com")
            .build()

        val webSocket = runCatching {
            wsClient.newWebSocket(
                wsRequest,
                object : WebSocketListener() {
                    override fun onOpen(webSocket: WebSocket, response: Response) {
                        subscribeQuoteSession(webSocket, quoteSessionId, candidates)
                    }

                    override fun onMessage(webSocket: WebSocket, text: String) {
                        if (closed.get() || text.isBlank()) return
                        parseTradingViewFrames(
                            rawText = text,
                            onHeartbeat = { heartbeatFrame ->
                                runCatching { webSocket.send(heartbeatFrame) }
                            },
                            onJsonPacket = { packet ->
                                if (packet.optString("m") == "qsd") {
                                    val pArr = packet.optJSONArray("p") ?: return@parseTradingViewFrames
                                    val dataObj = pArr.optJSONObject(1) ?: return@parseTradingViewFrames
                                    val status = dataObj.optString("s")
                                    if (status.equals("error", ignoreCase = true)) return@parseTradingViewFrames
                                    val rawTicker = dataObj.optString("n").uppercase().trim()
                                    val priority = candidatePriority[rawTicker] ?: return@parseTradingViewFrames
                                    val vObj = dataObj.optJSONObject("v") ?: return@parseTradingViewFrames
                                    if (hasAnyQuotePriceField(vObj)) {
                                        lastWsTickMillis.set(System.currentTimeMillis())
                                        applyAndEmit(rawTicker, priority, vObj)
                                    }
                                }
                            }
                        )
                    }
                }
            )
        }.getOrNull()

        latestQuoteMemory[canonical]?.takeIf { it.lastPrice.isFinite() && it.lastPrice > 0.0 }?.let { cached ->
            trySend(cached)
        }

        // Immediate scanner bootstrap + standby fallback poller so charts respond rapidly
        // even before the WebSocket trade stream delivers its first tick.
        val pollerJob = CoroutineScope(Dispatchers.IO).launch {
            val initialCached = latestQuoteMemory[canonical]
            if (initialCached == null || (System.currentTimeMillis() - initialCached.timestampMillis) > 2_000L) {
                val initialBatch = fetchLiveQuotesBatch(listOf(asset))
                initialBatch[canonical]?.let { fresh ->
                    if (lastWsTickMillis.get() == 0L) {
                        applyAndEmit(canonical, 0, null, scannerQuote = fresh)
                    }
                }
            }
            delay(1_400L)
            while (isActive && !closed.get()) {
                val silentMs = System.currentTimeMillis() - lastWsTickMillis.get()
                if (silentMs >= WS_STALE_FALLBACK_MS) {
                    val batch = fetchLiveQuotesBatch(listOf(asset))
                    val fresh = batch[canonical]
                    if (fresh != null) {
                        applyAndEmit(canonical, 0, null, scannerQuote = fresh)
                    }
                }
                delay(2_000L)
            }
        }

        awaitClose {
            closed.set(true)
            pollerJob.cancel()
            runCatching { webSocket?.close(1000, "closed") }
        }
    }

    /**
     * Multi-symbol real-time TradingView WebSocket stream for Global Markets, Indices, Gold,
     * Commodities, and Watchlist mini-charts. Keeps every visible tile and mini-chart synchronized
     * live with millisecond TradingView ticks on a single lightweight socket connection!
     */
    fun streamRealtimeMarketBatch(assets: List<ResolvedAsset>): Flow<TradingViewLiveQuote> = callbackFlow {
        val uniqueAssets = assets.distinctBy { it.tvSymbol.uppercase() }.take(40)
        if (uniqueAssets.isEmpty()) {
            close()
            return@callbackFlow
        }

        val closed = AtomicBoolean(false)
        // Subscribe up to 2 top candidates for special symbols (gold/indices/commodities), 1 for equities/crypto
        val tickerToCanonical = LinkedHashMap<String, Pair<String, Int>>()
        val subscribedTickers = ArrayList<String>()
        for (asset in uniqueAssets) {
            val canonical = asset.tvSymbol.uppercase()
            val cands = candidateTradingViewTickers(asset).take(
                if (asset.category in setOf(AssetCategory.FUTURES, AssetCategory.INDEX, AssetCategory.FOREX)) 2 else 1
            )
            cands.forEachIndexed { idx, ticker ->
                val upper = ticker.uppercase()
                if (!tickerToCanonical.containsKey(upper)) {
                    tickerToCanonical[upper] = canonical to idx
                    subscribedTickers.add(upper)
                }
            }
        }

        val stateLock = Any()
        val lockedPriorityByCanonical = HashMap<String, Int>()
        val stateByTicker = HashMap<String, MutableSymbolQuoteState>()
        var activeSocket: WebSocket? = null

        fun connectSocket() {
            if (closed.get()) return
            val quoteSessionId = "qs_" + UUID.randomUUID().toString().replace("-", "").take(12)
            val wsRequest = Request.Builder()
                .url(WS_URL)
                .header("User-Agent", USER_AGENT)
                .header("Origin", "https://www.tradingview.com")
                .build()

            activeSocket = runCatching {
                wsClient.newWebSocket(
                    wsRequest,
                    object : WebSocketListener() {
                        override fun onOpen(webSocket: WebSocket, response: Response) {
                            subscribeQuoteSession(webSocket, quoteSessionId, subscribedTickers)
                        }

                        override fun onMessage(webSocket: WebSocket, text: String) {
                            if (closed.get() || text.isBlank()) return
                            parseTradingViewFrames(
                                rawText = text,
                                onHeartbeat = { heartbeatFrame ->
                                    runCatching { webSocket.send(heartbeatFrame) }
                                },
                                onJsonPacket = { packet ->
                                    if (packet.optString("m") == "qsd") {
                                        val pArr = packet.optJSONArray("p") ?: return@parseTradingViewFrames
                                        val dataObj = pArr.optJSONObject(1) ?: return@parseTradingViewFrames
                                        if (dataObj.optString("s").equals("error", ignoreCase = true)) {
                                            return@parseTradingViewFrames
                                        }
                                        val rawTicker = dataObj.optString("n").uppercase().trim()
                                        val (canonical, priority) = tickerToCanonical[rawTicker]
                                            ?: return@parseTradingViewFrames
                                        val vObj = dataObj.optJSONObject("v") ?: return@parseTradingViewFrames
                                        if (!hasAnyQuotePriceField(vObj)) return@parseTradingViewFrames

                                        val emitted = synchronized(stateLock) {
                                            val currentBest = lockedPriorityByCanonical[canonical] ?: -1
                                            if (!shouldAcceptCandidatePriority(currentBest, priority)) {
                                                return@synchronized null
                                            }
                                            if (currentBest < 0 || priority < currentBest) {
                                                lockedPriorityByCanonical[canonical] = priority
                                            }
                                            val st = stateByTicker.getOrPut(rawTicker) {
                                                val cached = latestQuoteMemory[canonical]
                                                MutableSymbolQuoteState(
                                                    lastPrice = cached?.lastPrice ?: 0.0,
                                                    changePercent = cached?.changePercent ?: 0.0,
                                                    changeAbs = cached?.changeAbs ?: 0.0,
                                                    previousClose = cached?.previousClose ?: 0.0,
                                                    openPrice = cached?.openPrice,
                                                    highPrice = cached?.highPrice,
                                                    lowPrice = cached?.lowPrice,
                                                    volume = cached?.volume,
                                                    priceScale = cached?.priceScale ?: 100,
                                                    isExtendedHours = cached?.isExtendedHours ?: false
                                                )
                                            }
                                            if (!mergeWsFields(st, vObj) || st.lastPrice <= 0.0) {
                                                return@synchronized null
                                            }
                                            TradingViewLiveQuote(
                                                tvSymbol = canonical,
                                                lastPrice = st.lastPrice,
                                                changePercent = st.changePercent,
                                                changeAbs = st.changeAbs,
                                                previousClose = if (st.previousClose > 0.0) st.previousClose else st.lastPrice,
                                                openPrice = st.openPrice,
                                                highPrice = st.highPrice?.let { maxOf(it, st.lastPrice) } ?: st.lastPrice,
                                                lowPrice = st.lowPrice?.let { minOf(it, st.lastPrice) } ?: st.lastPrice,
                                                volume = st.volume,
                                                priceScale = st.priceScale,
                                                isExtendedHours = st.isExtendedHours,
                                                timestampMillis = System.currentTimeMillis()
                                            )
                                        }
                                        if (emitted != null) {
                                            latestQuoteMemory[canonical] = emitted
                                            trySend(emitted)
                                        }
                                    }
                                }
                            )
                        }

                        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                            if (closed.get()) return
                            Log.w(TAG, "Batch WebSocket dropped (${t.message}), scheduling reconnect")
                            CoroutineScope(Dispatchers.IO).launch {
                                delay(3_000L)
                                if (!closed.get()) connectSocket()
                            }
                        }

                        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                            if (closed.get()) return
                            CoroutineScope(Dispatchers.IO).launch {
                                delay(2_500L)
                                if (!closed.get()) connectSocket()
                            }
                        }
                    }
                )
            }.getOrNull()
        }

        connectSocket()

        awaitClose {
            closed.set(true)
            runCatching { activeSocket?.close(1000, "closed") }
        }
    }

    private fun subscribeQuoteSession(
        webSocket: WebSocket,
        quoteSessionId: String,
        tickers: List<String>
    ) {
        sendTvPacket(webSocket, "set_auth_token", JSONArray().put("unauthorized_user_token"))
        sendTvPacket(webSocket, "quote_create_session", JSONArray().put(quoteSessionId))
        sendTvPacket(
            webSocket,
            "quote_set_fields",
            JSONArray()
                .put(quoteSessionId)
                .put("lp")
                .put("ch")
                .put("chp")
                .put("prev_close_price")
                .put("open_price")
                .put("high_price")
                .put("low_price")
                .put("volume")
                .put("pricescale")
                .put("minmov")
                .put("bid")
                .put("ask")
                .put("rtc")
                .put("rch")
                .put("rchp")
                .put("current_session")
        )
        val addSymbolsParams = JSONArray().put(quoteSessionId)
        tickers.forEach { ticker -> addSymbolsParams.put(ticker) }
        sendTvPacket(webSocket, "quote_add_symbols", addSymbolsParams)

        val fastSymbolsParams = JSONArray().put(quoteSessionId)
        tickers.forEach { ticker -> fastSymbolsParams.put(ticker) }
        sendTvPacket(webSocket, "quote_fast_symbols", fastSymbolsParams)
    }

    private fun hasAnyQuotePriceField(vObj: JSONObject): Boolean {
        return vObj.has("lp") || vObj.has("rtc") || vObj.has("bid") ||
            vObj.has("ask") || vObj.has("chp") || vObj.has("ch") ||
            vObj.has("pricescale")
    }

    /**
     * Merges a TradingView delta `v` object into [st].
     * Returns true when a valid live price is available for emission.
     */
    private fun mergeWsFields(st: MutableSymbolQuoteState, vObj: JSONObject): Boolean {
        val ps = vObj.optInt("pricescale", -1)
        if (ps in 1..1_000_000) st.priceScale = ps

        val session = vObj.optString("current_session", "").lowercase().trim()
        if (session.isNotEmpty()) st.currentSession = session

        val prev = vObj.optDouble("prev_close_price", Double.NaN).takeIf { it.isFinite() && it > 0.0 }
        val open = vObj.optDouble("open_price", Double.NaN).takeIf { it.isFinite() && it > 0.0 }
        val high = vObj.optDouble("high_price", Double.NaN).takeIf { it.isFinite() && it > 0.0 }
        val low = vObj.optDouble("low_price", Double.NaN).takeIf { it.isFinite() && it > 0.0 }
        val vol = vObj.optDouble("volume", Double.NaN).takeIf { it.isFinite() && it >= 0.0 }?.toLong()

        if (prev != null) st.previousClose = prev
        if (open != null) st.openPrice = open
        if (high != null) st.highPrice = high
        if (low != null) st.lowPrice = low
        if (vol != null) st.volume = vol

        val lp = vObj.optDouble("lp", Double.NaN).takeIf { it.isFinite() && it > 0.0 }
        val chp = vObj.optDouble("chp", Double.NaN).takeIf { it.isFinite() }
        val ch = vObj.optDouble("ch", Double.NaN).takeIf { it.isFinite() }

        val rtc = vObj.optDouble("rtc", Double.NaN).takeIf { it.isFinite() && it > 0.0 }
        val rchp = vObj.optDouble("rchp", Double.NaN).takeIf { it.isFinite() }
        val rch = vObj.optDouble("rch", Double.NaN).takeIf { it.isFinite() }

        val bid = vObj.optDouble("bid", Double.NaN).takeIf { it.isFinite() && it > 0.0 }
        val ask = vObj.optDouble("ask", Double.NaN).takeIf { it.isFinite() && it > 0.0 }

        val prevPriceBefore = st.lastPrice
        val prevPctBefore = st.changePercent
        val inExtendedSession = st.currentSession == "pre_market" || st.currentSession == "post_market"
        var priceUpdated = false

        // Prioritize canonical regular trade price (`lp`) so prices never ping-pong between `lp` and `rtc`.
        // Only fall back to `rtc` if `lp` has never been received yet during an active extended session.
        if (lp != null) {
            st.lastPrice = lp
            st.isExtendedHours = false
            priceUpdated = true
            if (chp != null) st.changePercent = chp
            if (ch != null) st.changeAbs = ch
        } else if (rtc != null && inExtendedSession && st.lastPrice <= 0.0) {
            st.lastPrice = rtc
            st.isExtendedHours = true
            priceUpdated = true
            if (rchp != null) {
                st.changePercent = rchp
            } else if (st.previousClose > 0.0) {
                st.changeAbs = rtc - st.previousClose
                st.changePercent = (st.changeAbs / st.previousClose) * 100.0
            }
            if (rch != null) {
                st.changeAbs = rch
            } else if (st.previousClose > 0.0) {
                st.changeAbs = rtc - st.previousClose
            }
        } else if (bid != null && st.lastPrice <= 0.0) {
            st.lastPrice = if (ask != null && ask >= bid) (bid + ask) / 2.0 else bid
            priceUpdated = true
        } else {
            if (chp != null) st.changePercent = chp
            if (ch != null) st.changeAbs = ch
        }

        if (st.previousClose <= 0.0 && st.lastPrice > 0.0) {
            if (st.changeAbs != 0.0 && (st.lastPrice - st.changeAbs) > 0.0) {
                st.previousClose = st.lastPrice - st.changeAbs
            } else if (st.changePercent != 0.0 && (1.0 + st.changePercent / 100.0) > 0.0) {
                st.previousClose = st.lastPrice / (1.0 + st.changePercent / 100.0)
            }
        }

        if (priceUpdated && chp == null && rchp == null && st.previousClose > 0.0) {
            st.changeAbs = st.lastPrice - st.previousClose
            st.changePercent = (st.changeAbs / st.previousClose) * 100.0
        }

        if (st.lastPrice <= 0.0) return false
        val isFirstTick = prevPriceBefore <= 0.0
        val changed = kotlin.math.abs(st.lastPrice - prevPriceBefore) > st.lastPrice * 1e-8 ||
            kotlin.math.abs(st.changePercent - prevPctBefore) > 1e-5
        return isFirstTick || changed
    }

    private fun sendTvPacket(webSocket: WebSocket, method: String, params: JSONArray) {
        val json = JSONObject().apply {
            put("m", method)
            put("p", params)
        }.toString()
        val framed = "~m~${json.length}~m~$json"
        runCatching { webSocket.send(framed) }
    }

    private fun parseTradingViewFrames(
        rawText: String,
        onHeartbeat: (String) -> Unit,
        onJsonPacket: (JSONObject) -> Unit
    ) {
        var idx = 0
        val len = rawText.length
        while (idx < len) {
            if (!rawText.startsWith("~m~", idx)) break
            val firstSepEnd = idx + 3
            val secondSepStart = rawText.indexOf("~m~", firstSepEnd)
            if (secondSepStart < 0) break
            val payloadLength = rawText.substring(firstSepEnd, secondSepStart).toIntOrNull() ?: break
            val payloadStart = secondSepStart + 3
            val payloadEnd = (payloadStart + payloadLength).coerceAtMost(len)
            val payload = rawText.substring(payloadStart, payloadEnd)

            if (payload.startsWith("~h~")) {
                val frame = "~m~${payload.length}~m~$payload"
                onHeartbeat(frame)
            } else if (payload.startsWith("{")) {
                runCatching { JSONObject(payload) }.getOrNull()?.let(onJsonPacket)
            }
            idx = payloadEnd
        }
    }
}
