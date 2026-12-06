package com.example

import com.example.data.AssetCategory
import com.example.data.MarketAssetSnapshot
import com.example.data.ResolvedAsset
import com.example.domain.AdaptiveMlLearningEngine
import com.example.domain.AutonomousLearningBrainEngine
import com.example.domain.Candle
import com.example.domain.candlestick.CandlestickPatternAndGhostEngine
import com.example.domain.candlestick.CandlestickProjectionPipeline
import com.example.domain.candlestick.HmmMarketRegime
import com.example.domain.candlestick.LiveCandlestickCalibrationEngine
import com.example.domain.candlestick.LiveSessionMode
import com.example.domain.candlestick.TimeSeriesForecastEnsemble
import com.example.util.AppLanguage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import kotlin.math.abs

class CandlestickAndSelfLearningUpgradeTest {

    @Before
    fun setUp() {
        AdaptiveMlLearningEngine.resetForTest()
        AutonomousLearningBrainEngine.clearPriorityRegistryForTests()
        LiveCandlestickCalibrationEngine.clearOnlineMemoryForTests()
    }

    @After
    fun tearDown() {
        AdaptiveMlLearningEngine.resetForTest()
        AutonomousLearningBrainEngine.clearPriorityRegistryForTests()
        LiveCandlestickCalibrationEngine.clearOnlineMemoryForTests()
    }

    private fun buildTrendingCandles(count: Int = 45, startPrice: Double = 100.0, step: Double = 1.2): List<Candle> {
        val baseTs = 1_700_000_000_000L
        return (0 until count).map { i ->
            val open = startPrice + i * step
            val close = open + step * 0.85
            val high = maxOf(open, close) + abs(step) * 0.40
            val low = minOf(open, close) - abs(step) * 0.35
            Candle(
                timestampMillis = baseTs + i * 86_400_000L,
                label = "D$i",
                open = open,
                high = high,
                low = low,
                close = close,
                volume = 120_000L + i * 1_500L
            )
        }
    }

    @Test
    fun timeSeriesEnsembleForecastsStrictlyForwardHorizonAndReflectsTrend() {
        val uptrend = buildTrendingCandles(count = 40, startPrice = 100.0, step = 1.5)
        val lastClose = uptrend.last().close
        val atr = 2.2
        val summary = TimeSeriesForecastEnsemble.forecast(
            candles = uptrend,
            atr14 = atr,
            horizon = 5,
            language = AppLanguage.ID
        )

        // Fixing the 0-indexed horizon bug ensures Prophet, Linear, and Polynomial project strictly forward (h = 1 > lastClose in uptrend)
        assertTrue(
            "Prophet next close (${summary.prophetNextClose}) must project forward above lastClose ($lastClose) on clean uptrend",
            summary.prophetNextClose > lastClose
        )
        assertTrue(
            "Linear Regression next close (${summary.linearNextClose}) must project forward above lastClose ($lastClose) on clean uptrend",
            summary.linearNextClose > lastClose
        )
        assertTrue(
            "Polynomial Regression next close (${summary.polynomialNextClose}) must project forward above lastClose ($lastClose) on clean uptrend",
            summary.polynomialNextClose > lastClose
        )
        assertEquals(5, summary.ensembleStepCloses.size)
        assertTrue(
            "Ensemble step +1 (${summary.ensembleStepCloses.first()}) must be bullish on clean uptrend",
            summary.ensembleStepCloses.first() > lastClose
        )
        assertTrue("Ensemble bull prob must favor bullish on clean uptrend", summary.ensembleBullProb > 0.52)
    }

    @Test
    fun ghostCandlesMaintainStrictOhlcInvariantsAndSupportResistanceAwareness() {
        val uptrend = buildTrendingCandles(count = 40, startPrice = 100.0, step = 1.0)
        val lastClose = uptrend.last().close
        val forecast = CandlestickProjectionPipeline.run(
            rawCandles = uptrend,
            support = lastClose - 8.0,
            resistance = lastClose + 1.2, // Close overhead resistance
            decimals = 2,
            language = AppLanguage.ID,
            ghostHorizon = 5
        )

        assertEquals(5, forecast.ghostCandles.size)
        for (g in forecast.ghostCandles) {
            val bodyHi = maxOf(g.open, g.close)
            val bodyLo = minOf(g.open, g.close)
            assertTrue("Ghost high >= max(open,close)", g.high >= bodyHi)
            assertTrue("Ghost low <= min(open,close)", g.low <= bodyLo)
            assertTrue("Ghost upperBound >= high", g.upperBound >= g.high)
            assertTrue("Ghost lowerBound <= low", g.lowerBound <= g.low)
            if (g.close > g.open) {
                assertTrue("Bullish ghost must have bullProbabilityPct >= 51", g.bullProbabilityPct >= 51)
            } else if (g.close < g.open) {
                assertTrue("Bearish ghost must have bullProbabilityPct <= 49", g.bullProbabilityPct <= 49)
            }
        }
        val nearLow = forecast.ghostCandles.take(3).minOf { it.low }
        val nearHigh = forecast.ghostCandles.take(3).maxOf { it.high }
        assertTrue("projectedLow (${forecast.projectedLow}) aligns with near ghost lows ($nearLow)", abs(forecast.projectedLow - nearLow) <= 0.05)
        assertTrue("projectedHigh (${forecast.projectedHigh}) aligns with near ghost highs ($nearHigh)", abs(forecast.projectedHigh - nearHigh) <= 0.05)
    }

    @Test
    fun verifiedLiveCandlestickOutcomeLearnsSmartlyFiltersBurstsAndPreservesTrack1Determinism() {
        val features = AdaptiveMlLearningEngine.buildMarketFeatureVector(
            kalmanVelPct = 1.4,
            hurstH = 0.62,
            ouZScore = -0.3,
            smartMoneyFlow = 0.55,
            vpinToxicity = 0.28,
            nlpPolarity = 0.4,
            hawkesIntensity = 0.5,
            rsi14 = 58.0,
            garchAnnVolPct = 18.0
        )
        val canonicalBefore = AdaptiveMlLearningEngine.predictCanonicalBullishProb(features)

        val acceptedFirst = AdaptiveMlLearningEngine.recordVerifiedLiveCandlestickOutcome(
            symbol = "BBCA",
            features = features,
            predictedProb = 0.72,
            realizedUp = 0.0, // High-surprise outcome!
            nowMillis = 1_000_000L,
            minIntervalMs = 20_000L
        )
        assertTrue("First verified live outcome must be learned", acceptedFirst)

        // Burst duplicate 5 seconds later must be cleanly filtered out
        val acceptedBurst = AdaptiveMlLearningEngine.recordVerifiedLiveCandlestickOutcome(
            symbol = "BBCA",
            features = features,
            predictedProb = 0.72,
            realizedUp = 0.0,
            nowMillis = 1_005_000L,
            minIntervalMs = 20_000L
        )
        assertFalse("Rapid burst tick within cooldown must be filtered as duplicate noise", acceptedBurst)

        val telemetry = AdaptiveMlLearningEngine.getSmartDataCollectionTelemetry()
        assertEquals(1, telemetry.totalVerifiedLiveOutcomes)
        assertEquals(1, telemetry.highSurpriseSamplesPrioritized)
        assertEquals(1, telemetry.filteredNoiseOrDuplicateSamples)

        // Track-1 cross-device determinism MUST remain 100% invariant
        val canonicalAfter = AdaptiveMlLearningEngine.predictCanonicalBullishProb(features)
        assertEquals(canonicalBefore, canonicalAfter, 1e-12)
    }

    @Test
    fun liveCalibrationFeedsVerifiedOutcomesIntoSelfLearningLoop() {
        val candles = buildTrendingCandles(count = 36, startPrice = 5000.0, step = 45.0)
        val baseForecast = CandlestickProjectionPipeline.run(
            rawCandles = candles,
            support = 6100.0,
            resistance = 7000.0,
            decimals = 0,
            language = AppLanguage.ID
        )
        val t0 = 1_750_000_000_000L
        val firstClose = candles.last().close
        LiveCandlestickCalibrationEngine.calibrateLiveProjection(
            symbol = "BBRI",
            rawCandles = candles,
            baseForecast = baseForecast,
            livePrice = firstClose,
            sessionMode = LiveSessionMode.MARKET_OPEN_LIVE,
            language = AppLanguage.ID,
            nowMillis = t0,
            recordOnlineTelemetry = true
        )

        // Subsequent meaningful live move 30 seconds later verifies prior prediction & feeds online learner
        LiveCandlestickCalibrationEngine.calibrateLiveProjection(
            symbol = "BBRI",
            rawCandles = candles,
            baseForecast = baseForecast,
            livePrice = firstClose - 180.0, // Strong surprise move against uptrend
            sessionMode = LiveSessionMode.MARKET_OPEN_LIVE,
            language = AppLanguage.ID,
            nowMillis = t0 + 30_000L,
            recordOnlineTelemetry = true
        )

        val telemetry = AdaptiveMlLearningEngine.getSmartDataCollectionTelemetry()
        assertTrue(
            "Verified live candlestick move must automatically train online self-learning engine",
            telemetry.totalVerifiedLiveOutcomes >= 1
        )
    }

    @Test
    fun smartPrioritySelectorPrioritizesHighSurpriseAndUserWatchedAssets() {
        AutonomousLearningBrainEngine.recordObservedAssetPriority(
            symbol = "ANTM",
            surpriseScore = 1.6,
            volatilityPct = 42.0,
            userEngaged = true,
            nowMillis = 2_000_000L
        )
        AutonomousLearningBrainEngine.recordObservedAssetPriority(
            symbol = "TLKM",
            surpriseScore = 0.0,
            volatilityPct = 18.0,
            userEngaged = true,
            nowMillis = 2_000_000L
        )
        val antmAsset = com.example.data.SymbolResolver.resolveAssetSymbol("ANTM")
        val snap = MarketAssetSnapshot(
            asset = antmAsset,
            lastPrice = 1620.0,
            previousClose = 1520.0,
            changePercent = 6.58,
            sparklineCloses = listOf(1520.0, 1570.0, 1620.0),
            dailyCandles = buildTrendingCandles(count = 20, startPrice = 1400.0, step = 11.0),
            lastUpdatedMillis = 1_000_000L
        )

        val ecoSelection = AutonomousLearningBrainEngine.selectSmartStudySymbols(
            existingSnapshots = mapOf(antmAsset.tvSymbol to snap),
            ecoMode = true,
            nowMillis = 2_000_000L
        )
        assertEquals("Highest-surprise user-watched mover ANTM must be #1 study priority", "ANTM", ecoSelection.first())
        assertTrue("Smart eco selection should include user-watched TLKM", "TLKM" in ecoSelection)

        val smartTopics = AutonomousLearningBrainEngine.buildSmartNewsTopics(
            studySnapshots = mapOf(antmAsset.tvSymbol to snap),
            prioritizedSymbols = ecoSelection,
            ecoMode = false
        )
        assertTrue(
            "Dynamic news query must target highest-priority mover ANTM",
            smartTopics.first().contains("ANTM", ignoreCase = true)
        )
    }
}
