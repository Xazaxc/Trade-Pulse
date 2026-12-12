package com.example.domain.candlestick

import com.example.domain.AppUpdateCheckerEngine
import com.example.domain.Candle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sqrt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

enum class TimesFmSignal {
    BULLISH,
    BEARISH
}

data class TimesFmHistoryPoint(
    val date: String,
    val close: Double,
    val volume: Long
)

data class TimesFmForecastRequest(
    val ticker: String,
    val contextLength: Int = 30,
    val horizon: Int = 7,
    val history: List<TimesFmHistoryPoint>
)

data class TimesFmQuantilePoint(
    val day: Int,
    val q10: Double,
    val q25: Double,
    val q50: Double,
    val q75: Double,
    val q90: Double
)

data class TimesFmForecastSummary(
    val targetPrice: Double,
    val expectedReturnPct: Double,
    val volatilityPct: Double,
    val downsideRiskQ10: Double,
    val upsideTargetQ90: Double,
    val signal: TimesFmSignal
)

data class TimesFmForecastResponse(
    val ticker: String,
    val engine: String,
    val latestPrice: Double,
    val horizonDays: Int,
    val forecast: List<TimesFmQuantilePoint>,
    val summary: TimesFmForecastSummary,
    val historyCloses: List<Double> = emptyList(),
    val usedRemoteBackend: Boolean = false
)

/**
 * Multi-Mode TimesFM Quantile Forecast Engine (inspired by google-research/timesfm & RayCodes_TimesFM3.0).
 *
 * - Mode B (Optional Remote Backend): Calls an external HTTPS TimesFM 3.0 `/api/forecast` microservice
 *   when [backendEndpointUrl] is configured and valid.
 * - Mode A (On-Device Quantile Volatility & Momentum Fallback): Executes offline/immediately using
 *   exact log-return volatility, 5-bar price momentum, volume-weighted drift, and standard normal
 *   quantile z-scores (`z = 0.674` for q25/q75, `z = 1.645` for q10/q90) scaled by `sqrt(day / horizon)`.
 */
object TimesFmQuantileForecastEngine {

    const val ENGINE_TIMESFM_REMOTE = "timesfm-3.0"
    const val ENGINE_LOCAL_FALLBACK = "momentum-quantile-fallback"
    const val DEFAULT_CONTEXT_LENGTH = 30
    const val DEFAULT_HORIZON_DAYS = 7

    private const val Z_SCORE_25_75 = 0.674
    private const val Z_SCORE_10_90 = 1.645

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(3_500L, TimeUnit.MILLISECONDS)
            .readTimeout(4_500L, TimeUnit.MILLISECONDS)
            .writeTimeout(3_500L, TimeUnit.MILLISECONDS)
            .build()
    }

    /**
     * Converts OHLCV [Candle] bars into the trailing [contextLength] [TimesFmHistoryPoint] records
     * matching the TimesFM backend request contract.
     */
    fun buildHistoryPoints(
        candles: List<Candle>,
        contextLength: Int = DEFAULT_CONTEXT_LENGTH
    ): List<TimesFmHistoryPoint> {
        val safeContext = contextLength.coerceIn(5, 512)
        val valid = candles.filter { it.close.isFinite() && it.close > 0.0 }.takeLast(safeContext)
        if (valid.isEmpty()) return emptyList()
        val isoFormatter = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return valid.mapIndexed { idx, candle ->
            val dateStr = if (candle.timestampMillis > 0L) {
                isoFormatter.format(Date(candle.timestampMillis))
            } else {
                candle.label.ifBlank { "T-${valid.size - idx}" }
            }
            TimesFmHistoryPoint(
                date = dateStr,
                close = candle.close,
                volume = candle.volume.coerceAtLeast(0L)
            )
        }
    }

    /**
     * Mode A: On-Device Quantile Volatility & Momentum Fallback.
     * Always deterministic, offline-safe, and guaranteed monotonic (`q10 <= q25 <= q50 <= q75 <= q90`).
     */
    fun computeLocalQuantileFallback(
        ticker: String,
        candles: List<Candle>,
        contextLength: Int = DEFAULT_CONTEXT_LENGTH,
        horizon: Int = DEFAULT_HORIZON_DAYS,
        livePriceOverride: Double? = null
    ): TimesFmForecastResponse? {
        val safeHorizon = horizon.coerceIn(1, 30)
        val history = buildHistoryPoints(candles, contextLength)
        if (history.isEmpty()) return null

        val prices = history.map { it.close }.toMutableList()
        val validOverride = livePriceOverride?.takeIf { it.isFinite() && it > 0.0 }
        if (validOverride != null) {
            prices[prices.lastIndex] = validOverride
        }

        val n = prices.size
        val latestPrice = prices.last()
        if (!latestPrice.isFinite() || latestPrice <= 0.0) return null

        val volumes = history.map { it.volume.toDouble() }
        val logReturns = ArrayList<Double>(maxOf(0, n - 1))
        for (i in 1 until n) {
            val prev = prices[i - 1]
            val curr = prices[i]
            if (prev > 0.0 && curr > 0.0) {
                val r = ln(curr / prev)
                if (r.isFinite()) logReturns.add(r)
            }
        }

        val volatility = if (logReturns.isEmpty()) {
            0.015
        } else {
            val meanReturn = logReturns.average()
            val variance = logReturns.sumOf { (it - meanReturn).pow(2) } / logReturns.size.toDouble()
            sqrt(variance).takeIf { it.isFinite() } ?: 0.015
        }

        val recentMomentum = if (n >= 5 && prices[n - 5] > 0.0) {
            (prices[n - 1] - prices[n - 5]) / prices[n - 5]
        } else {
            0.01
        }
        val meanVol = if (volumes.isNotEmpty()) volumes.average() else 0.0
        val volumeMomentum = if (meanVol > 0.0) (volumes[n - 1] - meanVol) / meanVol else 0.0
        val rawTrendDrift = (recentMomentum / 5.0) + (volumeMomentum * 0.002)
        val trendDrift = if (rawTrendDrift.isFinite()) rawTrendDrift.coerceIn(-0.45, 0.45) else 0.0

        val forecastPoints = (1..safeHorizon).map { day ->
            val dayRatio = day.toDouble() / safeHorizon.toDouble()
            val q50 = (latestPrice * (1.0 + trendDrift * dayRatio)).coerceAtLeast(latestPrice * 0.05)
            val scale = volatility * sqrt(dayRatio)
            val q10 = (q50 * (1.0 - Z_SCORE_10_90 * scale)).coerceAtLeast(0.0001)
            val q25 = (q50 * (1.0 - Z_SCORE_25_75 * scale)).coerceAtLeast(q10)
            val q75 = (q50 * (1.0 + Z_SCORE_25_75 * scale)).coerceAtLeast(q50)
            val q90 = (q50 * (1.0 + Z_SCORE_10_90 * scale)).coerceAtLeast(q75)
            TimesFmQuantilePoint(
                day = day,
                q10 = q10,
                q25 = q25.coerceIn(q10, q50),
                q50 = q50,
                q75 = q75.coerceIn(q50, q90),
                q90 = q90
            )
        }

        val terminal = forecastPoints.last()
        val targetPrice = terminal.q50
        val expectedReturnPct = ((targetPrice - latestPrice) / latestPrice) * 100.0
        val volatilityPct = volatility * 100.0
        val signal = if (expectedReturnPct > 0.0) TimesFmSignal.BULLISH else TimesFmSignal.BEARISH

        return TimesFmForecastResponse(
            ticker = ticker.uppercase(Locale.US),
            engine = ENGINE_LOCAL_FALLBACK,
            latestPrice = latestPrice,
            horizonDays = safeHorizon,
            forecast = forecastPoints,
            summary = TimesFmForecastSummary(
                targetPrice = targetPrice,
                expectedReturnPct = expectedReturnPct,
                volatilityPct = volatilityPct,
                downsideRiskQ10 = terminal.q10,
                upsideTargetQ90 = terminal.q90,
                signal = signal
            ),
            historyCloses = prices,
            usedRemoteBackend = false
        )
    }

    /**
     * Multi-mode forecast entry point: tries Mode B remote TimesFM `/api/forecast` when
     * [backendEndpointUrl] is configured with a safe public HTTPS URL, and automatically falls back
     * to Mode A ([computeLocalQuantileFallback]) on any failure or unconfigured endpoint.
     */
    suspend fun forecastWithBackendFallback(
        ticker: String,
        candles: List<Candle>,
        contextLength: Int = DEFAULT_CONTEXT_LENGTH,
        horizon: Int = DEFAULT_HORIZON_DAYS,
        livePriceOverride: Double? = null,
        backendEndpointUrl: String? = null
    ): TimesFmForecastResponse? {
        val localFallback = computeLocalQuantileFallback(
            ticker = ticker,
            candles = candles,
            contextLength = contextLength,
            horizon = horizon,
            livePriceOverride = livePriceOverride
        )
        val endpoint = backendEndpointUrl?.trim().orEmpty()
        if (endpoint.isEmpty() || !AppUpdateCheckerEngine.isSafeExternalHttpsUrl(endpoint)) {
            return localFallback
        }

        val history = buildHistoryPoints(candles, contextLength)
        if (history.isEmpty()) return localFallback
        val requestPayload = TimesFmForecastRequest(
            ticker = ticker.uppercase(Locale.US),
            contextLength = history.size,
            horizon = horizon.coerceIn(1, 30),
            history = history
        )

        return withContext(Dispatchers.IO) {
            try {
                val requestBody = toRequestJson(requestPayload).toRequestBody(jsonMediaType)
                val req = Request.Builder()
                    .url(endpoint)
                    .post(requestBody)
                    .header("Accept", "application/json")
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@withContext localFallback
                    val bodyStr = resp.body?.string().orEmpty()
                    if (bodyStr.isBlank()) return@withContext localFallback
                    val parsed = parseResponseJson(
                        rawJson = bodyStr,
                        fallbackHistoryCloses = localFallback?.historyCloses.orEmpty()
                    )
                    if (parsed != null && parsed.forecast.isNotEmpty()) {
                        parsed.copy(usedRemoteBackend = true)
                    } else {
                        localFallback
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                localFallback
            }
        }
    }

    fun toRequestJson(request: TimesFmForecastRequest): String {
        val historyArr = JSONArray()
        for (point in request.history) {
            historyArr.put(
                JSONObject().apply {
                    put("date", point.date)
                    put("close", point.close)
                    put("volume", point.volume)
                }
            )
        }
        return JSONObject().apply {
            put("ticker", request.ticker)
            put("contextLength", request.contextLength)
            put("horizon", request.horizon)
            put("history", historyArr)
        }.toString()
    }

    fun toResponseJson(response: TimesFmForecastResponse): String {
        val forecastArr = JSONArray()
        for (pt in response.forecast) {
            forecastArr.put(
                JSONObject().apply {
                    put("day", pt.day)
                    put("q10", pt.q10)
                    put("q25", pt.q25)
                    put("q50", pt.q50)
                    put("q75", pt.q75)
                    put("q90", pt.q90)
                }
            )
        }
        val summaryObj = JSONObject().apply {
            put("targetPrice", response.summary.targetPrice)
            put("expectedReturnPct", response.summary.expectedReturnPct)
            put("volatilityPct", response.summary.volatilityPct)
            put("downsideRiskQ10", response.summary.downsideRiskQ10)
            put("upsideTargetQ90", response.summary.upsideTargetQ90)
            put("signal", response.summary.signal.name)
        }
        return JSONObject().apply {
            put("ticker", response.ticker)
            put("engine", response.engine)
            put("latestPrice", response.latestPrice)
            put("horizonDays", response.horizonDays)
            put("forecast", forecastArr)
            put("summary", summaryObj)
        }.toString()
    }

    fun parseResponseJson(
        rawJson: String,
        fallbackHistoryCloses: List<Double> = emptyList()
    ): TimesFmForecastResponse? {
        return runCatching {
            val obj = JSONObject(rawJson)
            val ticker = obj.optString("ticker", "").ifBlank { return@runCatching null }
            val engine = obj.optString("engine", ENGINE_TIMESFM_REMOTE).ifBlank { ENGINE_TIMESFM_REMOTE }
            val latestPrice = obj.optDouble("latestPrice", Double.NaN)
            if (!latestPrice.isFinite() || latestPrice <= 0.0) return@runCatching null

            val forecastArr = obj.optJSONArray("forecast") ?: return@runCatching null
            if (forecastArr.length() == 0) return@runCatching null
            val points = ArrayList<TimesFmQuantilePoint>(forecastArr.length())
            for (i in 0 until forecastArr.length()) {
                val p = forecastArr.getJSONObject(i)
                val q10 = p.optDouble("q10")
                val q25 = p.optDouble("q25")
                val q50 = p.optDouble("q50")
                val q75 = p.optDouble("q75")
                val q90 = p.optDouble("q90")
                if (!q10.isFinite() || !q25.isFinite() || !q50.isFinite() || !q75.isFinite() || !q90.isFinite()) {
                    return@runCatching null
                }
                val orderedQ10 = minOf(q10, q25, q50, q75, q90)
                val orderedQ90 = maxOf(q10, q25, q50, q75, q90)
                points.add(
                    TimesFmQuantilePoint(
                        day = p.optInt("day", i + 1),
                        q10 = orderedQ10,
                        q25 = q25.coerceIn(orderedQ10, q50.coerceAtLeast(orderedQ10)),
                        q50 = q50.coerceIn(orderedQ10, orderedQ90),
                        q75 = q75.coerceIn(q50.coerceAtMost(orderedQ90), orderedQ90),
                        q90 = orderedQ90
                    )
                )
            }

            val sumObj = obj.optJSONObject("summary")
            val last = points.last()
            val targetPrice = sumObj?.optDouble("targetPrice")?.takeIf { it.isFinite() && it > 0.0 } ?: last.q50
            val expectedRet = sumObj?.optDouble("expectedReturnPct")?.takeIf { it.isFinite() }
                ?: (((targetPrice - latestPrice) / latestPrice) * 100.0)
            val volPct = sumObj?.optDouble("volatilityPct")?.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
            val downsideQ10 = sumObj?.optDouble("downsideRiskQ10")?.takeIf { it.isFinite() && it > 0.0 } ?: last.q10
            val upsideQ90 = sumObj?.optDouble("upsideTargetQ90")?.takeIf { it.isFinite() && it > 0.0 } ?: last.q90
            val signalStr = sumObj?.optString("signal", "")?.uppercase(Locale.US)
            val signal = when (signalStr) {
                "BULLISH" -> TimesFmSignal.BULLISH
                "BEARISH" -> TimesFmSignal.BEARISH
                else -> if (expectedRet > 0.0) TimesFmSignal.BULLISH else TimesFmSignal.BEARISH
            }
            val horizonDays = obj.optInt("horizonDays", points.size).coerceAtLeast(points.size)

            TimesFmForecastResponse(
                ticker = ticker,
                engine = engine,
                latestPrice = latestPrice,
                horizonDays = horizonDays,
                forecast = points,
                summary = TimesFmForecastSummary(
                    targetPrice = targetPrice,
                    expectedReturnPct = expectedRet,
                    volatilityPct = volPct,
                    downsideRiskQ10 = downsideQ10,
                    upsideTargetQ90 = upsideQ90,
                    signal = signal
                ),
                historyCloses = fallbackHistoryCloses,
                usedRemoteBackend = engine.equals(ENGINE_TIMESFM_REMOTE, ignoreCase = true)
            )
        }.getOrNull()
    }
}
