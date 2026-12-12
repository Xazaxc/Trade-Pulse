package com.example

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.data.AssetCategory
import com.example.data.MarketAssetSnapshot
import com.example.data.ResolvedAsset
import com.example.domain.Candle
import com.example.domain.TechnicalEngine
import com.example.domain.candlestick.QuantitativeAiContextBridge
import com.example.domain.candlestick.TimesFmForecastRequest
import com.example.domain.candlestick.TimesFmForecastResponse
import com.example.domain.candlestick.TimesFmQuantileForecastEngine
import com.example.domain.candlestick.TimesFmSignal
import com.example.ui.components.TimesFmAiRiskUiState
import com.example.ui.components.TimesFmQuantileForecastCard
import com.example.ui.theme.TradePulseTheme
import com.example.util.AppLanguage
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sqrt
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class TimesFmQuantileForecastTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun buildBullishCandles(count: Int = 40): List<Candle> {
        return List(count) { i ->
            val close = 150.0 + i * 1.4
            val open = close - 0.6
            Candle(
                timestampMillis = 1_760_000_000_000L + i * 86_400_000L,
                label = "D$i",
                open = open,
                high = close + 1.2,
                low = open - 0.9,
                close = close,
                volume = 1_000_000L + i * 25_000L
            )
        }
    }

    private fun buildBearishCandles(count: Int = 40): List<Candle> {
        return List(count) { i ->
            val close = 240.0 - i * 1.8
            val open = close + 0.7
            Candle(
                timestampMillis = 1_760_000_000_000L + i * 86_400_000L,
                label = "D$i",
                open = open,
                high = open + 1.0,
                low = close - 1.1,
                close = close,
                volume = 1_200_000L + (count - i) * 15_000L
            )
        }
    }

    @Test
    fun localQuantileFallback_matchesSpecEquationsAndOrdering() {
        val candles = buildBullishCandles(40)
        val result = TimesFmQuantileForecastEngine.computeLocalQuantileFallback(
            ticker = "AAPL",
            candles = candles,
            contextLength = 30,
            horizon = 7
        )
        assertNotNull(result)
        val fc = result!!
        assertEquals("AAPL", fc.ticker)
        assertEquals(TimesFmQuantileForecastEngine.ENGINE_LOCAL_FALLBACK, fc.engine)
        assertEquals(7, fc.horizonDays)
        assertEquals(7, fc.forecast.size)
        assertEquals(30, fc.historyCloses.size)
        assertEquals(TimesFmSignal.BULLISH, fc.summary.signal)
        assertTrue(fc.summary.expectedReturnPct > 0.0)

        // Check independent calculation on trailing 30 bars
        val prices = candles.takeLast(30).map { it.close }
        val vols = candles.takeLast(30).map { it.volume.toDouble() }
        val logReturns = (1 until prices.size).map { ln(prices[it] / prices[it - 1]) }
        val meanRet = logReturns.average()
        val expectedVol = sqrt(logReturns.sumOf { (it - meanRet).pow(2) } / logReturns.size.toDouble())
        val recentMom = (prices[prices.lastIndex] - prices[prices.size - 5]) / prices[prices.size - 5]
        val volMom = (vols.last() - vols.average()) / vols.average()
        val drift = (recentMom / 5.0) + (volMom * 0.002)

        assertEquals(expectedVol * 100.0, fc.summary.volatilityPct, 1e-6)

        var prevSpread = -1.0
        fc.forecast.forEachIndexed { idx, pt ->
            val day = idx + 1
            assertEquals(day, pt.day)
            assertTrue(pt.q10 <= pt.q25)
            assertTrue(pt.q25 <= pt.q50)
            assertTrue(pt.q50 <= pt.q75)
            assertTrue(pt.q75 <= pt.q90)

            val expectedQ50 = prices.last() * (1.0 + drift * (day.toDouble() / 7.0))
            assertEquals(expectedQ50, pt.q50, 1e-6)

            val spread = pt.q90 - pt.q10
            assertTrue("Spread should monotonically widen with horizon", spread >= prevSpread)
            prevSpread = spread
        }
        assertEquals(fc.forecast.last().q50, fc.summary.targetPrice, 1e-6)
        assertEquals(fc.forecast.last().q10, fc.summary.downsideRiskQ10, 1e-6)
        assertEquals(fc.forecast.last().q90, fc.summary.upsideTargetQ90, 1e-6)
    }

    @Test
    fun localQuantileFallback_bearishDowntrendEmitsBearishSignal() {
        val candles = buildBearishCandles(35)
        val result = TimesFmQuantileForecastEngine.computeLocalQuantileFallback(
            ticker = "TSLA",
            candles = candles,
            contextLength = 30,
            horizon = 7
        )!!
        assertEquals(TimesFmSignal.BEARISH, result.summary.signal)
        assertTrue(result.summary.expectedReturnPct <= 0.0)
        assertTrue(result.summary.downsideRiskQ10 < result.summary.targetPrice)
        assertTrue(result.summary.upsideTargetQ90 > result.summary.targetPrice)
    }

    @Test
    fun jsonContract_roundTripsCleanlyAndFallbackHandlesUnsetBackend() = runBlocking {
        val candles = buildBullishCandles(32)
        val history = TimesFmQuantileForecastEngine.buildHistoryPoints(candles, contextLength = 30)
        assertEquals(30, history.size)
        val reqJson = TimesFmQuantileForecastEngine.toRequestJson(
            TimesFmForecastRequest(
                ticker = "NVDA",
                contextLength = 30,
                horizon = 7,
                history = history
            )
        )
        val reqObj = JSONObject(reqJson)
        assertEquals("NVDA", reqObj.getString("ticker"))
        assertEquals(30, reqObj.getInt("contextLength"))
        assertEquals(7, reqObj.getInt("horizon"))
        assertEquals(30, reqObj.getJSONArray("history").length())

        val fallback = TimesFmQuantileForecastEngine.forecastWithBackendFallback(
            ticker = "NVDA",
            candles = candles,
            contextLength = 30,
            horizon = 7,
            backendEndpointUrl = "http://insecure.example.com/api/forecast"
        )!!
        assertFalse(fallback.usedRemoteBackend)
        assertEquals(TimesFmQuantileForecastEngine.ENGINE_LOCAL_FALLBACK, fallback.engine)

        val serialized = TimesFmQuantileForecastEngine.toResponseJson(fallback)
        val parsed = TimesFmQuantileForecastEngine.parseResponseJson(serialized)
        assertNotNull(parsed)
        assertEquals(fallback.ticker, parsed!!.ticker)
        assertEquals(fallback.forecast.size, parsed.forecast.size)
        assertEquals(fallback.summary.signal, parsed.summary.signal)
        assertTrue(abs(fallback.summary.downsideRiskQ10 - parsed.summary.downsideRiskQ10) < 1e-6)
    }

    @Test
    fun quantitativeAiContextBridge_embedsTimesFmQuantileForecastJson() {
        val candles = buildBullishCandles(40)
        val asset = ResolvedAsset(
            symbol = "NVDA",
            tvSymbol = "NASDAQ:NVDA",
            dataSymbol = "NVDA",
            binanceSymbol = null,
            displayName = "NVIDIA",
            exchange = "NASDAQ",
            category = AssetCategory.US_STOCK,
            benchmarkSymbol = "NASDAQ:NDX"
        )
        val snapshot = MarketAssetSnapshot(
            asset = asset,
            lastPrice = candles.last().close,
            previousClose = candles[candles.lastIndex - 1].close,
            changePercent = 1.1,
            sparklineCloses = candles.takeLast(12).map { it.close },
            dailyCandles = candles
        )
        val jsonStr = QuantitativeAiContextBridge.buildStructuredQuantAiJson(
            symbol = "NVDA",
            analysis = null,
            swarm = null,
            ext = null,
            snapshots = mapOf(asset.tvSymbol to snapshot),
            headlines = emptyList(),
            language = AppLanguage.EN
        )
        val root = JSONObject(jsonStr)
        assertTrue("Expected timesfmQuantileForecast JSON field", root.has("timesfmQuantileForecast"))
        val tf = root.getJSONObject("timesfmQuantileForecast")
        assertEquals(TimesFmQuantileForecastEngine.ENGINE_LOCAL_FALLBACK, tf.getString("engine"))
        assertEquals(7, tf.getInt("horizonDays"))
        assertEquals("BULLISH", tf.getString("signal"))
        assertTrue(tf.getDouble("downsideRiskQ10") < tf.getDouble("targetPriceQ50"))
        assertTrue(tf.getDouble("upsideTargetQ90") > tf.getDouble("targetPriceQ50"))
    }

    @Test
    fun timesFmCard_rendersFanChartRiskCardsDisclaimerAndAiTrigger() {
        val candles = buildBullishCandles(40)
        var aiState by mutableStateOf<TimesFmAiRiskUiState>(TimesFmAiRiskUiState.Idle)
        var triggeredForecast: TimesFmForecastResponse? = null

        composeRule.setContent {
            TradePulseTheme(darkTheme = true) {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    TimesFmQuantileForecastCard(
                        symbol = "AAPL",
                        candles = candles,
                        language = AppLanguage.ID,
                        formatPrice = { "$${String.format(Locale.US, "%.2f", it)}" },
                        livePrice = candles.last().close,
                        aiRiskUiState = aiState,
                        onAnalyzeRiskWithAi = { fc ->
                            triggeredForecast = fc
                            aiState = TimesFmAiRiskUiState.Success(
                                horizonDays = fc.horizonDays,
                                narrative = "Skenario bullish terjaga di atas q10 dan mengarah ke q90.",
                                engineLabel = "Gemini AI",
                                usedCloudAi = true
                            )
                        }
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("timesfm_forecast_card").assertIsDisplayed()
        composeRule.onNodeWithTag("timesfm_signal_badge").assertIsDisplayed()
        composeRule.onNodeWithText("BULLISH").assertIsDisplayed()
        composeRule.onNodeWithText("3 Hari").assertIsDisplayed()
        composeRule.onNodeWithText("7 Hari").assertIsDisplayed()
        composeRule.onNodeWithText("14 Hari").assertIsDisplayed()
        composeRule.onNodeWithTag("timesfm_fan_chart")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(180.dp)
        composeRule.onNodeWithTag("timesfm_downside_q10_tile").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Batas Risiko (q10)").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("timesfm_upside_q90_tile").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Target Atas (q90)").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Probabilistic AI Forecast — Not Financial Advice").performScrollTo().assertIsDisplayed()

        // Switch horizon to 14
        composeRule.onNodeWithTag("timesfm_horizon_14").performScrollTo().performClick()
        composeRule.waitForIdle()

        // Trigger AI analysis
        composeRule.onNodeWithTag("timesfm_ai_scenario_btn").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertNotNull(triggeredForecast)
        assertEquals(14, triggeredForecast!!.horizonDays)
        composeRule.onNodeWithTag("timesfm_ai_scenario_narrative").performScrollTo().assertIsDisplayed()
    }
}
