package com.example

import com.example.data.AssetCategory
import com.example.data.MarketAssetSnapshot
import com.example.data.MarketHeadline
import com.example.data.NewsSentiment
import com.example.data.ResolvedAsset
import com.example.domain.AnalysisCacheVersion
import com.example.domain.AnalysisTaskType
import com.example.domain.AssetMarketProfile
import com.example.domain.AutonomousQuantSwarmEngine
import com.example.domain.Candle
import com.example.domain.CandlestickForecastDirection
import com.example.domain.CatalystSeverity
import com.example.domain.CircuitBreakerStatus
import com.example.domain.CloudCatalystAssessment
import com.example.domain.CloudCatalystType
import com.example.domain.GemmaBackgroundEngine
import com.example.domain.MacroStressLevel
import com.example.domain.MetaAlgorithmEngine
import com.example.domain.SwarmExtendedAndReadabilityEngine
import com.example.domain.TradePsychologyTag
import com.example.domain.TradingJournalAnalyticsReport
import com.example.domain.PsychologyBreakdownItem
import com.example.domain.UnifiedCircuitBreakerAndTelemetry
import com.example.domain.UnifiedPositionSizingService
import com.example.domain.UnifiedRegimeAndTrapState
import com.example.domain.UserPsychologyProfile
import com.example.domain.WalkForwardBacktestEngine
import com.example.domain.candlestick.CandlestickProjectionPipeline
import com.example.domain.candlestick.DecisionRiskAndErrorEngine
import com.example.domain.candlestick.LiveSessionMode
import com.example.domain.candlestick.MicroTickSample
import com.example.domain.candlestick.PerSecondCandlestickEngine
import com.example.domain.candlestick.QuantitativeAiContextBridge
import com.example.domain.candlestick.TradeWindowDuration
import com.example.util.AppLanguage
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.cos
import kotlin.math.sin

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CoreRefactorVerificationTest {

    private val bbcaAsset = ResolvedAsset(
        symbol = "BBCA",
        tvSymbol = "IDX:BBCA",
        dataSymbol = "BBCA.JK",
        displayName = "Bank Central Asia Tbk",
        exchange = "IDX",
        category = AssetCategory.IDX_STOCK,
        benchmarkSymbol = "IDX:COMPOSITE"
    )

    private val antamGoldAsset = ResolvedAsset(
        symbol = "ANTAM",
        tvSymbol = "GOLD:ANTAM",
        dataSymbol = "ANTAM",
        displayName = "Emas Antam Logam Mulia",
        exchange = "LM",
        category = AssetCategory.FUTURES,
        benchmarkSymbol = "OANDA:XAUUSD"
    )

    private fun buildMultiRegimeCandles(count: Int = 260, basePrice: Double = 9_000.0): List<Candle> {
        val list = ArrayList<Candle>(count)
        var price = basePrice
        for (i in 0 until count) {
            val regimeDrift = when {
                i < 65 -> 0.0038 + 0.0022 * sin(i * 0.25)        // Constructive uptrend
                i < 120 -> -0.0005 + 0.0075 * sin(i * 0.55)      // Sideways oscillation
                i < 175 -> -0.0042 + 0.0040 * cos(i * 0.42)      // Bearish pullback with traps
                i < 210 -> 0.0052 + 0.0030 * sin(i * 0.31)       // Breakout rally
                else -> 0.0018 + 0.0055 * sin(i * 0.47)          // Mixed late cycle
            }
            val open = price
            val close = (open * (1.0 + regimeDrift)).coerceAtLeast(100.0)
            val range = kotlin.math.max(kotlin.math.abs(close - open) * 1.45, open * 0.009)
            val high = kotlin.math.max(open, close) + range * 0.45
            val low = (kotlin.math.min(open, close) - range * 0.45).coerceAtLeast(50.0)
            val volSpike = if (i % 17 == 0) 2.2 else 1.0
            list.add(
                Candle(
                    timestampMillis = 1_710_000_000_000L + i * 86_400_000L,
                    label = "D$i",
                    open = open,
                    high = high,
                    low = low,
                    close = close,
                    volume = (25_000_000L * volSpike).toLong() + (i % 9) * 1_100_000L
                )
            )
            price = close
        }
        return list
    }

    @Before
    fun setUp() {
        GemmaBackgroundEngine.resetForTest()
        UnifiedCircuitBreakerAndTelemetry.resetForTest()
        QuantitativeAiContextBridge.updateBehavioralContext(null, null)
    }

    @After
    fun tearDown() {
        GemmaBackgroundEngine.resetForTest()
        UnifiedCircuitBreakerAndTelemetry.resetForTest()
        QuantitativeAiContextBridge.updateBehavioralContext(null, null)
    }

    @Test
    fun pillar1And2_swarmDeterminismZeroDoubleCountingAndAlignedGhostCandles() = runBlocking {
        val candles = buildMultiRegimeCandles(90, 9_200.0)
        val snap = MarketAssetSnapshot(
            asset = bbcaAsset,
            lastPrice = candles.last().close,
            previousClose = candles[candles.lastIndex - 1].close,
            changePercent = 2.1,
            sparklineCloses = candles.takeLast(24).map { it.close },
            dailyCandles = candles
        )
        val snapshots = mapOf(bbcaAsset.tvSymbol to snap)
        val headlines = listOf(
            MarketHeadline(
                id = "h1",
                title = "BBCA credit growth beats forecast with strong CASA inflow",
                url = "https://example.com/bbca-q",
                publishedTimeLabel = "1h",
                source = "Bloomberg",
                relatedSymbol = "BBCA",
                sentiment = NewsSentiment.BULLISH
            )
        )

        // 1. Evaluate Swarm with cyclesCompleted == 0
        val swarm0 = AutonomousQuantSwarmEngine.evaluateSwarm(
            targetSymbol = "BBCA",
            snapshots = snapshots,
            headlines = headlines,
            language = AppLanguage.ID
        )

        // 2. Run GemmaBackgroundEngine cycle (cyclesCompleted > 0)
        val bgState = GemmaBackgroundEngine.runBackgroundCycle(
            snapshots = snapshots,
            headlines = headlines,
            language = AppLanguage.ID,
            forceRun = true
        )
        assertTrue(bgState.cyclesCompleted > 0)
        assertEquals(0.0 to null, GemmaBackgroundEngine.getSwarmCalibrationAdjustment("BBCA", 0.55))
        assertEquals(0, GemmaBackgroundEngine.getPosteriorNudgePct("BBCA"))

        // 3. Re-evaluate Swarm — MUST be bit-for-bit identical
        val swarm1 = AutonomousQuantSwarmEngine.evaluateSwarm(
            targetSymbol = "BBCA",
            snapshots = snapshots,
            headlines = headlines,
            language = AppLanguage.ID
        )
        assertEquals(swarm0.swarmBullishPosteriorPct, swarm1.swarmBullishPosteriorPct)
        assertEquals(swarm0.interAgentAgreementPct, swarm1.interAgentAgreementPct)
        assertEquals(swarm0.recommendedKellyCapPct, swarm1.recommendedKellyCapPct, 1e-12)
        assertEquals(swarm0.nodeVerdicts.map { it.postDebateBullishProb }, swarm1.nodeVerdicts.map { it.postDebateBullishProb })

        // 4. Pillar 1: MetaAlgorithmEngine & CandlestickProjectionPipeline share Single Source of Truth
        val pipeline = MetaAlgorithmEngine.runPipeline(
            rawQuery = "Analisis BBCA",
            taskType = AnalysisTaskType.LIVE_TOPIC_RESEARCH,
            headlines = headlines,
            snapshots = snapshots,
            language = AppLanguage.ID,
            targetAssetSymbol = "BBCA"
        )
        val alignedForecast = CandlestickProjectionPipeline.run(
            rawCandles = candles,
            support = candles.takeLast(20).minOf { it.low },
            resistance = candles.takeLast(20).maxOf { it.high },
            decimals = 0,
            language = AppLanguage.ID,
            consensusBullishProb = pipeline.bayesianBullishPosteriorPct / 100.0,
            marketProfile = AssetMarketProfile.EQUITY_SESSION
        )
        assertEquals(
            pipeline.bayesianBullishPosteriorPct.coerceIn(15, 85),
            alignedForecast.bullishProbabilityPct
        )
        if (alignedForecast.direction == CandlestickForecastDirection.BULLISH) {
            assertTrue(alignedForecast.ghostCandles.last().close >= candles.last().close * 0.99)
        } else if (alignedForecast.direction == CandlestickForecastDirection.BEARISH) {
            assertTrue(alignedForecast.ghostCandles.last().close <= candles.last().close * 1.01)
        }
    }

    @Test
    fun pillar3And4_unifiedKellyHaircutIsBoundedAndUnifiedRegimeTrapIntegratesCloudVeto() {
        // Test extreme simultaneous stress — MUST NOT compound below safe 0.50 floor
        val cloudTrap = CloudCatalystAssessment.parseStrictJson(
            symbol = "NVDA",
            rawJson = """{"catalystType":"REGULATION_LEGAL","severity":"HIGH","trapWarning":true,"rationale":"Investigasi regulator menekan sentimen fundamental."}"""
        )
        assertNotNull(cloudTrap)
        assertEquals(CloudCatalystType.REGULATION_LEGAL, cloudTrap!!.catalystType)
        assertEquals(CatalystSeverity.HIGH, cloudTrap.severity)
        assertTrue(cloudTrap.trapWarning)

        // Malformed JSON safely returns null (triggers deterministic fallback)
        assertNull(CloudCatalystAssessment.parseStrictJson("NVDA", "{invalid_json"))

        val fallback = CloudCatalystAssessment.buildDeterministicFallback(
            symbol = "NVDA",
            headlineTexts = listOf("Fed hawkish rate hike triggers tech selloff"),
            bocpdProb = 0.72,
            vpinHawkesDivergence = true
        )
        assertEquals(CloudCatalystType.CENTRAL_BANK, fallback.catalystType)
        assertTrue(fallback.trapWarning)

        val state = UnifiedRegimeAndTrapState.evaluate(
            adwinDriftDetected = true,
            bocpdProb = 0.78,
            fomcShieldActive = true,
            historicalTrapWarning = true,
            vpinHawkesDivergence = true,
            macroRiskScorePct = 85,
            catalystAssessment = cloudTrap
        )
        assertTrue(state.isRegimeShift)
        assertTrue(state.isTrapDetected)
        assertEquals(MacroStressLevel.CRITICAL, state.macroStressLevel)

        val haircut = UnifiedPositionSizingService.computeUnifiedKellyHaircut(
            regimeAndTrap = state,
            cvar95DailyPct = 6.5,
            vpinToxicity = 0.80,
            falsePositiveRatePct = 35
        )
        assertTrue(
            "Haircut multiplier must never collapse below 0.50 floor, got ${haircut.multiplier}",
            haircut.multiplier >= UnifiedPositionSizingService.MIN_HAIRCUT_FLOOR - 1e-9
        )
        assertTrue("Haircut must be < 1.0 under severe stress", haircut.multiplier < 0.70)

        // DecisionRiskAndErrorEngine delegates cleanly to UnifiedPositionSizingService
        val sizingNormal = DecisionRiskAndErrorEngine.computeKellyVolatilitySizing(
            winProbability = 0.65,
            entryPrice = 100.0,
            stopLossPrice = 95.0,
            targetPrice = 112.0,
            atr14 = 3.0,
            realizedAnnualVol = 0.22,
            isDriftOrTrapActive = false
        )
        val sizingAlert = DecisionRiskAndErrorEngine.computeKellyVolatilitySizing(
            winProbability = 0.65,
            entryPrice = 100.0,
            stopLossPrice = 95.0,
            targetPrice = 112.0,
            atr14 = 3.0,
            realizedAnnualVol = 0.22,
            isDriftOrTrapActive = true
        )
        assertTrue(sizingAlert.recommendedPositionPct < sizingNormal.recommendedPositionPct)
        assertTrue(sizingAlert.recommendedPositionPct >= sizingNormal.recommendedPositionPct * 0.49)
    }

    @Test
    fun pillar5_assetMarketProfileDisablesGoldMicrostructureAndHysteresisPreventsWhipsaw() {
        val goldProfile = AssetMarketProfile.resolve(antamGoldAsset.category, antamGoldAsset.symbol, isSessionOpen = true)
        assertEquals(AssetMarketProfile.GOLD_DAILY_SPREAD, goldProfile)
        assertFalse(AssetMarketProfile.isMicrostructureActive(goldProfile, isSessionOpen = true))
        assertFalse(goldProfile.allowsIntradayVpin)
        assertFalse(goldProfile.allowsIntradayBocpd)

        val candles = buildMultiRegimeCandles(60, 1_450_000.0)
        val baseForecast = CandlestickProjectionPipeline.run(
            rawCandles = candles,
            support = candles.takeLast(20).minOf { it.low },
            resistance = candles.takeLast(20).maxOf { it.high },
            decimals = 0,
            language = AppLanguage.ID,
            marketProfile = goldProfile
        )
        val goldPerSec = PerSecondCandlestickEngine.computePerSecondProjection(
            baseCandles = candles,
            baseForecast = baseForecast,
            ticks = listOf(
                MicroTickSample(1_760_000_001_000L, candles.last().close),
                MicroTickSample(1_760_000_002_000L, candles.last().close + 1_500.0)
            ),
            livePrice = candles.last().close + 1_500.0,
            sessionMode = LiveSessionMode.MARKET_OPEN_LIVE,
            language = AppLanguage.ID,
            nowMillis = 1_760_000_003_000L,
            selectedDuration = TradeWindowDuration.SEC_15,
            symbol = "ANTAM",
            marketProfile = goldProfile
        )
        assertFalse(goldPerSec.entryPlan.shouldEnterNow)
        assertTrue(goldPerSec.entryPlan.entryDecisionBadgeId.contains("EMAS SPREAD HARIAN"))

        // Equity hysteresis deadband preserves previous BULLISH direction on tiny neutral tick wobble
        val eqCandles = buildMultiRegimeCandles(60, 100.0)
        val neutralBase = baseForecast.copy(
            direction = CandlestickForecastDirection.BULLISH,
            bullishProbabilityPct = 52,
            bearishProbabilityPct = 48,
            invalidationPrice = 90.0
        )
        val eqSnap = PerSecondCandlestickEngine.computePerSecondProjection(
            baseCandles = eqCandles,
            baseForecast = neutralBase,
            ticks = listOf(
                MicroTickSample(1_760_000_001_000L, eqCandles.last().close),
                MicroTickSample(1_760_000_002_000L, eqCandles.last().close - 0.02)
            ),
            livePrice = eqCandles.last().close - 0.02,
            sessionMode = LiveSessionMode.MARKET_OPEN_LIVE,
            language = AppLanguage.ID,
            nowMillis = 1_760_000_003_000L,
            symbol = "BBCA",
            marketProfile = AssetMarketProfile.EQUITY_SESSION,
            previousDirection = CandlestickForecastDirection.BULLISH,
            structuralAtr = 2.0
        )
        assertEquals(CandlestickForecastDirection.BULLISH, eqSnap.secondForecast.direction)
    }

    @Test
    fun pillar6And7_structuredAiContextBridgeCircuitBreakerAndGlobalCacheVersion() {
        val v0 = AnalysisCacheVersion.current()
        val v1 = AnalysisCacheVersion.bump()
        assertTrue(v1 > v0)

        // Circuit breaker opens after 3 failures
        assertTrue(UnifiedCircuitBreakerAndTelemetry.canExecute("TEST_MOD"))
        repeat(3) {
            UnifiedCircuitBreakerAndTelemetry.recordFailure("TEST_MOD", RuntimeException("timeout"), 12L)
        }
        assertEquals(CircuitBreakerStatus.OPEN, UnifiedCircuitBreakerAndTelemetry.snapshot("TEST_MOD").status)
        assertFalse(UnifiedCircuitBreakerAndTelemetry.canExecute("TEST_MOD"))

        // Structured Quant AI JSON includes behavioral bias warnings, RAG evidence, and locked invalidation
        val candles = buildMultiRegimeCandles(65, 9_200.0)
        val snap = MarketAssetSnapshot(
            asset = bbcaAsset,
            lastPrice = candles.last().close,
            previousClose = candles[candles.lastIndex - 1].close,
            changePercent = 1.4,
            sparklineCloses = candles.takeLast(20).map { it.close },
            dailyCandles = candles
        )
        val swarm = AutonomousQuantSwarmEngine.evaluateSwarm("BBCA", mapOf(bbcaAsset.tvSymbol to snap), emptyList(), language = AppLanguage.ID)
        val ext = SwarmExtendedAndReadabilityEngine.evaluateExtendedSignals("BBCA", swarm, mapOf(bbcaAsset.tvSymbol to snap))

        val psych = UserPsychologyProfile(
            answeredCount = 8,
            fomoResistanceScore = 38,
            lossComposureScore = 40,
            disciplineScore = 42
        )
        val journal = TradingJournalAnalyticsReport(
            totalTrades = 6,
            openTrades = 1,
            closedTrades = 5,
            overallWinRatePct = 40.0,
            avgPnlPct = -1.2,
            profitFactor = 0.85,
            followedSignalWinRatePct = 66.0,
            followedSignalAvgPnlPct = 2.1,
            followedSignalCount = 3,
            overrideSignalWinRatePct = 0.0,
            overrideSignalAvgPnlPct = -4.5,
            overrideSignalCount = 2,
            disciplineScore = 44,
            psychologyBreakdown = listOf(
                PsychologyBreakdownItem(TradePsychologyTag.FOMO, 2, 0.0, -3.5),
                PsychologyBreakdownItem(TradePsychologyTag.REVENGE, 1, 0.0, -5.0)
            ),
            coachingInsightId = "Kurangi FOMO",
            coachingInsightEn = "Reduce FOMO"
        )
        val jsonStr = QuantitativeAiContextBridge.buildStructuredQuantAiJson(
            symbol = "BBCA",
            analysis = null,
            swarm = swarm,
            ext = ext,
            snapshots = mapOf(bbcaAsset.tvSymbol to snap),
            headlines = emptyList(),
            language = AppLanguage.ID,
            psychologyProfile = psych,
            journalReport = journal
        )
        val obj = JSONObject(jsonStr)
        assertEquals("BBCA", obj.getString("symbol"))
        assertTrue(obj.has("unifiedRegimeAndTrap"))
        assertTrue(obj.has("lockedExecutionPlan"))
        assertTrue(obj.getJSONArray("behavioralBiasWarnings").length() >= 3)
        assertTrue(obj.getJSONArray("ragEvidence").length() >= 1)
    }

    @Test
    fun pillar9_purgedWalkForwardTripleBarrierAblationB0ToB5() {
        val candles = buildMultiRegimeCandles(count = 260, basePrice = 9_000.0)
        val report = WalkForwardBacktestEngine.runPurgedTripleBarrierAblation(
            symbol = "BBCA_COMPOSITE_260D",
            rawCandles = candles,
            horizonBars = 5,
            embargoBars = 3,
            tpAtrMult = 1.6,
            slAtrMult = 1.2,
            foldCount = 4
        )
        assertEquals(6, report.rows.size)
        val byStage = report.rows.associateBy { it.stage }
        val b0 = byStage.getValue(WalkForwardBacktestEngine.AblationStage.B0_BASE_50)
        val b4 = byStage.getValue(WalkForwardBacktestEngine.AblationStage.B4_OLD_DOUBLE_COUNT)
        val b5 = byStage.getValue(WalkForwardBacktestEngine.AblationStage.B5_CLEAN_ORTHOGONAL)

        println("=== PILLAR 9 PURGED WALK-FORWARD TRIPLE-BARRIER ABLATION (B0..B5) ===")
        println(report.formatMarkdownTable())

        assertTrue("Must evaluate meaningful OOS samples", b5.evaluatedSamples >= 100)
        assertEquals(0.0, b0.brierSkillScore, 1e-6)
        assertTrue(
            "Clean Orthogonal B5 Brier (${b5.brierScore}) must beat Old Double-Count B4 (${b4.brierScore})",
            b5.brierScore <= b4.brierScore
        )
        assertTrue(
            "Clean Orthogonal B5 LogLoss (${b5.logLoss}) must beat Old Double-Count B4 (${b4.logLoss})",
            b5.logLoss <= b4.logLoss
        )
        assertTrue(
            "Clean Orthogonal B5 ECE (${b5.ecePct}%) must beat Old Double-Count B4 (${b4.ecePct}%)",
            b5.ecePct <= b4.ecePct
        )
        assertTrue(
            "Clean Orthogonal B5 MaxDD (${b5.maxDrawdownPct}%) must be lower or equal than Old Double-Count B4 (${b4.maxDrawdownPct}%)",
            b5.maxDrawdownPct <= b4.maxDrawdownPct + 0.05
        )
    }
}
