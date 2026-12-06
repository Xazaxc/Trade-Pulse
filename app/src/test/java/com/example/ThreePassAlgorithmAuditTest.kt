package com.example

import com.example.data.AssetCategory
import com.example.data.MarketAssetSnapshot
import com.example.data.PortfolioHolding
import com.example.data.ResolvedAsset
import com.example.data.SymbolResolver
import com.example.domain.AdaptiveMlLearningEngine
import com.example.domain.AlgorithmSelfHealingSupervisor
import com.example.domain.AppExecutionLogBus
import com.example.domain.AutonomousQuantSwarmEngine
import com.example.domain.Candle
import com.example.domain.CognitiveSelfLearningAndAutocorrectEngine
import com.example.domain.HybridRetriever
import com.example.domain.MonitorStatus
import com.example.domain.PerformanceTimePeriod
import com.example.domain.PortfolioPerformanceEngine
import com.example.domain.PortfolioRebalancingEngine
import com.example.domain.ProcessLogCategory
import com.example.domain.ProcessLogSeverity
import com.example.domain.StrategyMode
import com.example.domain.TechnicalEngine
import com.example.domain.VectorMath
import com.example.domain.candlestick.CandlestickProjectionPipeline
import com.example.domain.candlestick.DecisionRiskAndErrorEngine
import com.example.domain.candlestick.LiveCandlestickCalibrationEngine
import com.example.domain.candlestick.MicroTickSample
import com.example.domain.candlestick.OhlcvDataGuard
import com.example.domain.candlestick.PerSecondCandlestickEngine
import com.example.util.AppLanguage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ThreePassAlgorithmAuditTest {

    @Before
    fun setUp() {
        AdaptiveMlLearningEngine.resetForTest()
        AlgorithmSelfHealingSupervisor.resetForTest()
        AppExecutionLogBus.clear()
    }

    @After
    fun tearDown() {
        AlgorithmSelfHealingSupervisor.resetForTest()
        AdaptiveMlLearningEngine.resetForTest()
        AppExecutionLogBus.clear()
    }

    private fun sampleCandles(base: Double = 100.0, count: Int = 35): List<Candle> {
        val baseTs = 1_760_000_000_000L
        var price = base
        return List(count) { i ->
            val delta = if (i % 3 == 0) 2.4 else -0.9 + kotlin.math.sin(i * 0.5) * 1.1
            val open = price
            val close = (price + delta).coerceAtLeast(1.0)
            val high = maxOf(open, close) + 0.6
            val low = minOf(open, close) - 0.5
            price = close
            Candle(
                timestampMillis = baseTs + i * 86_400_000L,
                label = "D$i",
                open = open,
                high = high,
                low = low,
                close = close,
                volume = 1_000_000L + i * 10_000L
            )
        }
    }

    private fun sampleSnapshot(symbol: String = "NVDA"): MarketAssetSnapshot {
        val asset = SymbolResolver.POPULAR_ASSETS_INDEX.firstOrNull { it.symbol == symbol }
            ?: ResolvedAsset(
                symbol = symbol,
                tvSymbol = "NASDAQ:$symbol",
                dataSymbol = symbol,
                displayName = symbol,
                exchange = "NASDAQ",
                category = AssetCategory.US_STOCK,
                benchmarkSymbol = "^GSPC"
            )
        val candles = sampleCandles(130.0, 40)
        val last = candles.last().close
        val prev = candles[candles.lastIndex - 1].close
        return MarketAssetSnapshot(
            asset = asset,
            lastPrice = last,
            previousClose = prev,
            changePercent = ((last - prev) / prev) * 100.0,
            sparklineCloses = candles.map { it.close },
            dailyCandles = candles,
            lastUpdatedMillis = candles.last().timestampMillis,
            dataSource = "TEST"
        )
    }

    // ==================== PASS 1: TECHNICAL & CANDLESTICK AUDIT ====================

    @Test
    fun pass1_ohlcvGuardPreservesUntimestampedLiveBarAndCanonicalizesDuplicates() {
        val baseTs = 1_760_000_000_000L
        val raw = listOf(
            Candle(baseTs + 86_400_000L, "D1", 101.0, 103.0, 100.0, 102.0, 100L),
            Candle(baseTs, "D0", 100.0, 101.0, 99.0, 100.5, 90L),
            Candle(baseTs + 86_400_000L, "D1_DUP", 101.0, 104.0, 100.0, 103.0, 120L),
            Candle(0L, "LIVE", 103.0, 105.0, 102.5, 104.5, 50L)
        )
        val window = OhlcvDataGuard.canonicalizeWindow(raw)
        assertEquals(3, window.size)
        assertEquals("D0", window[0].label)
        assertEquals("D1_DUP", window[1].label)
        assertEquals("LIVE", window[2].label)
        assertEquals(104.5, window[2].close, 1e-6)
    }

    @Test
    fun pass1_projectionPipelineSurvivesEmptySingleAndCorruptNanCandles() {
        val emptyForecast = CandlestickProjectionPipeline.run(
            rawCandles = emptyList(),
            support = 95.0,
            resistance = 105.0,
            decimals = 2,
            language = AppLanguage.ID
        )
        assertTrue(emptyForecast.projectedLow.isFinite())
        assertTrue(emptyForecast.projectedHigh.isFinite())
        assertTrue(emptyForecast.projectedHigh >= emptyForecast.projectedLow)
        assertTrue(emptyForecast.ghostCandles.all { it.close.isFinite() && it.high.isFinite() && it.low.isFinite() })

        val corruptCandles = listOf(
            Candle(1_760_000_000_000L, "BAD1", Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, 100.0, -50L),
            Candle(1_760_086_400_000L, "BAD2", 100.0, 102.0, Double.NaN, Double.NaN, 10L)
        )
        val corruptForecast = CandlestickProjectionPipeline.run(
            rawCandles = corruptCandles,
            support = Double.NaN,
            resistance = Double.POSITIVE_INFINITY,
            decimals = 2,
            language = AppLanguage.EN
        )
        assertTrue(corruptForecast.projectedLow.isFinite())
        assertTrue(corruptForecast.projectedHigh.isFinite())
        assertTrue(corruptForecast.bullishProbabilityPct in 0..100)
    }

    @Test
    fun pass1_technicalAndCausalIndicatorsReturnNeutral50RsiOnFlatPricesAndStrongCacheKey() {
        val baseTs = 1_760_000_000_000L
        val flatCandles = List(30) { i ->
            Candle(
                timestampMillis = baseTs + i * 86_400_000L,
                label = "F$i",
                open = 50.0,
                high = 50.0,
                low = 50.0,
                close = 50.0,
                volume = 1_000_000L
            )
        }
        val techFlat = TechnicalEngine.analyzeTechnicals(
            symbol = "FLAT",
            candles = flatCandles,
            mode = StrategyMode.TRADING,
            category = AssetCategory.US_STOCK,
            language = AppLanguage.ID
        )
        assertNotNull(techFlat)
        assertEquals("Flat price series must yield neutral RSI=50.0", 50.0, techFlat!!.indicators.rsi14, 1e-6)

        val causalFlat = DecisionRiskAndErrorEngine.computeCausalIndicators(flatCandles)
        assertEquals(50.0, causalFlat.rsi14.last(), 1e-6)

        val kellyNan = DecisionRiskAndErrorEngine.computeKellyVolatilitySizing(
            winProbability = Double.NaN,
            entryPrice = 100.0,
            stopLossPrice = Double.NaN,
            targetPrice = Double.POSITIVE_INFINITY,
            atr14 = Double.NaN,
            realizedAnnualVol = Double.NaN,
            isDriftOrTrapActive = false
        )
        assertTrue(kellyNan.recommendedPositionPct.isFinite())

        val syncBadHigh = LiveCandlestickCalibrationEngine.syncCandlesWithLivePrice(
            candles = listOf(
                Candle(baseTs, "D0", 100.0, Double.NaN, 98.0, 100.0, 10L)
            ),
            livePrice = 102.0
        )
        assertEquals(1, syncBadHigh.size)
        assertTrue(syncBadHigh.last().high.isFinite() && syncBadHigh.last().high >= 102.0)

        val now = 1_760_000_010_000L
        val oneSec = PerSecondCandlestickEngine.buildOneSecondCandles(
            baseCandles = flatCandles,
            ticks = listOf(
                MicroTickSample(now - 500L, Double.NaN),
                MicroTickSample(now - 1_200L, 51.0),
                MicroTickSample(-10L, 52.0)
            ),
            currentPrice = 51.5,
            nowMillis = now
        )
        assertEquals(6, oneSec.size)
        assertTrue(oneSec.all { it.open.isFinite() && it.high.isFinite() && it.low.isFinite() && it.close.isFinite() })
    }

    // ==================== PASS 2: ML, META, COGNITIVE & PORTFOLIO AUDIT ====================

    @Test
    fun pass2_adaptiveMlGuardsNonFiniteFeaturesSgdAndCsvHydration() {
        val feat = AdaptiveMlLearningEngine.buildMarketFeatureVector(
            kalmanVelPct = Double.NaN,
            hurstH = Double.POSITIVE_INFINITY,
            ouZScore = Double.NEGATIVE_INFINITY,
            smartMoneyFlow = Double.NaN,
            vpinToxicity = Double.NaN,
            nlpPolarity = Double.NaN,
            hawkesIntensity = Double.NaN,
            rsi14 = Double.NaN,
            garchAnnVolPct = Double.NaN
        )
        assertTrue(feat.all { it.isFinite() })

        val probBefore = AdaptiveMlLearningEngine.predictMarketBullishProb(feat)
        assertTrue(probBefore.isFinite() && probBefore in 0.0..1.0)

        val brier = AdaptiveMlLearningEngine.updateMarketLogisticSgd(
            features = doubleArrayOf(Double.NaN, Double.POSITIVE_INFINITY, 1.0),
            actualUpOutcome = Double.NaN
        )
        assertTrue(brier.isFinite())
        assertTrue(AdaptiveMlLearningEngine.inspectParameterHealth().isHealthy)

        AdaptiveMlLearningEngine.hydrateFromStorage(
            featureWeightsCsv = "0.1,NaN,0.2,0.1,0.1,0.1,0.1,0.1",
            expertWeightsCsv = "BAD_KEY=NaN;__CONF__:-5,1,2,3,-1;__PLATT__:NaN,Infinity,0,0,0,NaN,NaN",
            tokenWeightList = emptyList(),
            storedTotalUpdates = -10,
            storedBrierSum = Double.NaN,
            storedEvaluatedEpisodes = -3,
            storedPositiveCount = -1,
            storedNegativeCount = -1,
            storedSyncMs = -1L,
            storedDailyMs = -1L,
            storedSummary = ""
        )
        assertTrue(AdaptiveMlLearningEngine.inspectParameterHealth().isHealthy)
    }

    @Test
    fun pass2_metaEngineVectorMathAndHybridRetrieverReindexAreDeterministic() {
        val probs = VectorMath.softmax(doubleArrayOf(Double.NaN, Double.POSITIVE_INFINITY, 1.0))
        assertEquals(3, probs.size)
        assertTrue(probs.all { it.isFinite() && it > 0.0 })
        assertEquals(1.0, probs.sum(), 1e-6)

        val retriever = HybridRetriever()
        retriever.index(mapOf("old" to "stale copper commodity futures market"))
        retriever.index(mapOf("fresh" to "nvidia ai gpu datacenter earnings growth"))
        val top0 = retriever.search("nvidia", topK = 0)
        assertTrue(top0.isEmpty())
        val top1 = retriever.search("copper", topK = 5)
        assertTrue(top1.none { it.docId == "old" })
        assertTrue(top1.any { it.docId == "fresh" })
    }

    @Test
    fun pass2_cognitiveAutocorrectAndCalibrationMetricsHandleShortDraftsAndNans() {
        val repaired = CognitiveSelfLearningAndAutocorrectEngine.selfCorrectDraftAnswer(
            draft = "NVDA naik.",
            question = "Bagaimana prospek NVDA hari ini?",
            expectedSymbol = "NVDA",
            targetSnapshot = null,
            language = AppLanguage.ID,
            isFinanceScope = true
        )
        assertTrue(repaired.fullyRepaired)
        assertTrue(repaired.correctedText.length >= 70)

        val cal = CognitiveSelfLearningAndAutocorrectEngine.computeCalibrationMetrics(
            predictions = doubleArrayOf(0.8, Double.NaN, 0.3),
            outcomes = doubleArrayOf(1.0, 0.0, Double.NaN),
            baselinePredictions = doubleArrayOf(0.5, Double.POSITIVE_INFINITY, 0.5)
        )
        assertTrue(cal.modelBrierScore.isFinite())
        assertTrue(cal.ecePct.isFinite())
        assertTrue(cal.mcc.isFinite())
    }

    @Test
    fun pass2_portfolioPerformanceRebalanceAndSwarmHandleMultiLotAndNans() {
        val nvdaSnap = sampleSnapshot("NVDA")
        val btcAsset = SymbolResolver.POPULAR_ASSETS_INDEX.first { it.symbol == "BTC" }
        val btcCandles = sampleCandles(80_000.0, 35)
        val btcSnap = MarketAssetSnapshot(
            asset = btcAsset,
            lastPrice = 80_000.0,
            previousClose = 79_000.0,
            changePercent = 1.25,
            sparklineCloses = listOf(Double.NaN, 79_000.0, 80_000.0),
            dailyCandles = btcCandles
        )
        val holdings = listOf(
            PortfolioHolding(id = "lot1", symbol = "NVDA", tvSymbol = nvdaSnap.asset.tvSymbol, dataSymbol = "NVDA", displayName = "NVIDIA", exchange = "NASDAQ", category = AssetCategory.US_STOCK.name, quantity = 10.0, averagePrice = 100.0),
            PortfolioHolding(id = "lot2", symbol = "NVDA", tvSymbol = nvdaSnap.asset.tvSymbol, dataSymbol = "NVDA", displayName = "NVIDIA", exchange = "NASDAQ", category = AssetCategory.US_STOCK.name, quantity = 10.0, averagePrice = 120.0),
            PortfolioHolding(id = "lot3", symbol = "BTC", tvSymbol = btcAsset.tvSymbol, dataSymbol = "BTC", displayName = "Bitcoin", exchange = "BINANCE", category = AssetCategory.CRYPTO.name, quantity = 0.05, averagePrice = 70_000.0),
            PortfolioHolding(id = "lot_bad", symbol = "ETH", tvSymbol = "BINANCE:ETHUSDT", dataSymbol = "ETH", displayName = "Ethereum", exchange = "BINANCE", category = AssetCategory.CRYPTO.name, quantity = Double.NaN, averagePrice = Double.NaN)
        )
        val snaps = mapOf(nvdaSnap.asset.tvSymbol to nvdaSnap, btcAsset.tvSymbol to btcSnap)
        val perf = PortfolioPerformanceEngine.computeSummary(
            holdings = holdings,
            snapshots = snaps,
            usdToIdrRate = 16_200.0,
            period = PerformanceTimePeriod.M1
        )
        assertNotNull(perf)
        assertTrue(perf!!.endValueUsd.isFinite() && perf.endValueUsd > 0.0)

        val plan = PortfolioRebalancingEngine.buildRebalancePlan(
            holdings = holdings.take(3),
            snapshots = snaps,
            customTargets = mapOf(nvdaSnap.asset.tvSymbol to 60.0, btcAsset.tvSymbol to Double.NaN),
            usdToIdrRate = 16_200.0,
            language = AppLanguage.ID
        )
        val targetSum = plan.recommendations.sumOf { it.targetWeightPct }
        assertEquals("Multi-lot target weights must sum cleanly to 100%", 100.0, targetSum, 0.5)

        val badSwarmSnap = nvdaSnap.copy(
            lastPrice = nvdaSnap.lastPrice,
            dailyCandles = nvdaSnap.dailyCandles + Candle(1_769_999_999_000L, "INF", Double.POSITIVE_INFINITY, 200.0, 100.0, 150.0, 100L)
        )
        val swarm = AutonomousQuantSwarmEngine.evaluateSwarm(
            targetSymbol = "NVDA",
            snapshots = mapOf(nvdaSnap.asset.tvSymbol to badSwarmSnap),
            headlines = emptyList(),
            language = AppLanguage.ID
        )
        assertTrue(swarm.ouEquilibriumPrice.isFinite())
        assertTrue(swarm.swarmBullishPosteriorPct in 5..95)
    }

    // ==================== PASS 3: META SELF-HEALING FAULT INJECTION & LOGGING ====================

    @Test
    fun pass3_controlledFaultInjectionLogsBothErrorsAndSelfRepairsSelfAndOtherAlgorithms() {
        val nvdaSnap = sampleSnapshot("NVDA")
        val snaps = mapOf(nvdaSnap.asset.tvSymbol to nvdaSnap)

        // Bring baseline algorithms cleanly active before injecting fault
        AdaptiveMlLearningEngine.trainWalkForwardFromHistoricalCandles(
            snapshots = snaps,
            headlines = emptyList(),
            forceContinuousRefinement = true
        )
        CognitiveSelfLearningAndAutocorrectEngine.runCognitiveSelfAudit(
            snapshots = snaps,
            headlines = emptyList(),
            language = AppLanguage.ID
        )

        val probeVec = AdaptiveMlLearningEngine.buildMarketFeatureVector(
            kalmanVelPct = 0.85,
            hurstH = 0.61,
            ouZScore = -0.45,
            smartMoneyFlow = 0.38,
            vpinToxicity = 0.28,
            nlpPolarity = 0.32,
            hawkesIntensity = 0.45,
            rsi14 = 58.5,
            garchAnnVolPct = 22.0
        )
        val snapBeforeFault = AdaptiveMlLearningEngine.getCalibrationSnapshot()
        val probBeforeFault = AdaptiveMlLearningEngine.predictMarketBullishProb(probeVec)

        val faultReport = AlgorithmSelfHealingSupervisor.runControlledFaultInjectionSelfTest(
            snapshots = snaps,
            headlines = emptyList(),
            language = AppLanguage.ID
        )

        // Must detect ALL 5 real faults:
        // 1) AdaptiveML parameter corruption (S3:AdaptiveML)
        // 2) Device Frame-Lag + Traffic Burst + Cloud Backup pending fault (S6:AppTrafficAndBackup)
        // 3) Corrupted Live OHLCV + 19-Module TechnicalEngine series (S7:OhlcvTechProbe)
        // 4) Synthesized Algorithm weight/temperature corruption (S8:AlgoSynthesizer)
        // 5) Stochastic Jump-Diffusion / RoughVol / PathSignature / TransferEntropy corruption (S9:StochasticSignature)
        assertTrue("Expected >= 5 anomalies detected, got ${faultReport.anomaliesDetected}", faultReport.anomaliesDetected >= 5)
        assertTrue("Expected >= 5 repairs applied, got ${faultReport.repairsApplied}", faultReport.repairsApplied >= 5)
        assertEquals(100, faultReport.healthScorePct)
        assertTrue(faultReport.flowchartTrace.contains("S3:AdaptiveML[FIX]"))
        assertTrue(faultReport.flowchartTrace.contains("S6:AppTrafficAndBackup[FIX]"))
        assertTrue(faultReport.flowchartTrace.contains("S7:OhlcvTechProbe[FIX]"))
        assertTrue(faultReport.flowchartTrace.contains("S8:AlgoSynthesizer[FIX]"))
        assertTrue(faultReport.flowchartTrace.contains("S9:StochasticSignature[FIX]"))

        val mlOutcome = faultReport.outcomes.first { it.monitorId == "MON_ADAPTIVE_ML" }
        assertEquals(MonitorStatus.REPAIRED, mlOutcome.status)
        assertTrue(mlOutcome.anomalyFound && mlOutcome.repaired)

        val trafficOutcome = faultReport.outcomes.first { it.monitorId == "MON_APP_TRAFFIC_AND_FEATURES" }
        assertEquals(MonitorStatus.REPAIRED, trafficOutcome.status)
        assertTrue(trafficOutcome.anomalyFound && trafficOutcome.repaired)

        val synthOutcome = faultReport.outcomes.first { it.monitorId == com.example.domain.AutonomousAlgorithmSynthesizerEngine.MONITOR_ID }
        assertEquals(MonitorStatus.REPAIRED, synthOutcome.status)
        assertTrue(synthOutcome.anomalyFound && synthOutcome.repaired)

        val stochOutcome = faultReport.outcomes.first { it.monitorId == com.example.domain.candlestick.AdvancedStochasticSignatureEngine.MONITOR_ID }
        assertEquals(MonitorStatus.REPAIRED, stochOutcome.status)
        assertTrue(stochOutcome.anomalyFound && stochOutcome.repaired)

        val probeOutcome = faultReport.outcomes.first { it.monitorId == "MON_CONTROLLED_FAULT_PROBE" }
        assertEquals(MonitorStatus.REPAIRED, probeOutcome.status)
        assertTrue(probeOutcome.anomalyFound && probeOutcome.repaired)

        // Post-heal ML parameters must be 100% healthy AND mathematically identical to pre-fault learned state
        assertTrue(AdaptiveMlLearningEngine.inspectParameterHealth().isHealthy)
        val probAfterHeal = AdaptiveMlLearningEngine.predictMarketBullishProb(probeVec)
        val snapAfterHeal = AdaptiveMlLearningEngine.getCalibrationSnapshot()
        assertEquals("Self-healing must restore 100% exact pre-fault ML prediction without drift", probBeforeFault, probAfterHeal, 1e-9)
        for (i in snapBeforeFault.featureWeights.indices) {
            assertEquals("Feature weight [$i] must be restored to exact verified checkpoint", snapBeforeFault.featureWeights[i], snapAfterHeal.featureWeights[i], 1e-9)
        }
        snapBeforeFault.expertWeights.forEach { (k, v) ->
            assertEquals("Expert weight [$k] must be restored to exact verified checkpoint", v, snapAfterHeal.expertWeights[k] ?: 0.0, 1e-9)
        }

        // Verify AppExecutionLogBus explicitly recorded BOTH Error ("what was wrong") AND Healed ("what was fixed")
        val logs = AppExecutionLogBus.getSnapshot().filter { it.category == ProcessLogCategory.SELF_HEAL }
        val errorLogs = logs.filter { it.severity == ProcessLogSeverity.ERROR }
        val healedLogs = logs.filter { it.severity == ProcessLogSeverity.HEALED }

        assertTrue("Error logs must record ML fault details", errorLogs.any { it.message.contains("ML fault", ignoreCase = true) || it.message.contains("HURST", ignoreCase = true) })
        assertTrue("Error logs must record AppTraffic/CloudBackup fault", errorLogs.any { it.message.contains("frameLag", ignoreCase = true) || it.message.contains("cloudBackup", ignoreCase = true) })
        assertTrue("Error logs must record OHLCV/Technical fault", errorLogs.any { it.message.contains("Corrupted OHLCV", ignoreCase = true) })
        assertTrue("Healed logs must record ML repair action", healedLogs.any { it.algorithmName.contains("AdaptiveML") && !it.actionTaken.isNullOrBlank() })
        assertTrue("Healed logs must record AppTraffic & CloudBackup repair action", healedLogs.any { it.algorithmName.contains("AppTraffic") && !it.actionTaken.isNullOrBlank() })
        assertTrue("Healed logs must record OHLCV/Technical repair action", healedLogs.any { it.algorithmName.contains("LiveOhlcvTechPipeline") && !it.actionTaken.isNullOrBlank() })

        // Verify subsequent regular audit runs cleanly with 0 residual faults and no probe leftovers
        val cleanFollowUp = AlgorithmSelfHealingSupervisor.runFullSystemWatchdogAndSelfHeal(
            snapshots = snaps,
            headlines = emptyList(),
            language = AppLanguage.ID
        )
        val flaggedAfter = cleanFollowUp.outcomes.filter { it.anomalyFound }
        assertEquals("Unexpected residual anomalies: $flaggedAfter", 0, cleanFollowUp.anomaliesDetected)
        assertEquals(0, cleanFollowUp.repairsApplied)
        assertEquals(100, cleanFollowUp.healthScorePct)
        assertFalse(cleanFollowUp.outcomes.any { it.monitorId == "MON_CONTROLLED_FAULT_PROBE" })
    }

    @Test
    fun pass3_deviceLagTrafficShaperAndCloudBackupSelfHealerAdaptAutomatically() {
        com.example.domain.AppWideTrafficAndLagSelfHealer.resetForTest()
        var directiveReceived: com.example.domain.AppWideTrafficAndLagSelfHealer.AppWideHealDirective? = null
        com.example.domain.AppWideTrafficAndLagSelfHealer.registerAppWideHealExecutor { dir ->
            directiveReceived = dir
        }

        // Simulate a failed Cloud Backup followed by severe UI frame lag on the user's phone
        com.example.domain.AppWideTrafficAndLagSelfHealer.recordCloudBackupOutcome(
            succeeded = false,
            errorDetail = "Transient socket reset"
        )
        assertTrue(com.example.domain.AppWideTrafficAndLagSelfHealer.profileFlow.value.pendingCloudBackupHeal)

        // Feed real frame-lag spikes (> 64ms)
        com.example.domain.AppWideTrafficAndLagSelfHealer.recordObservedFrameDurationMs(88L, autoHealOnSpike = false)
        com.example.domain.AppWideTrafficAndLagSelfHealer.recordObservedFrameDurationMs(96L, autoHealOnSpike = false)
        com.example.domain.AppWideTrafficAndLagSelfHealer.recordObservedFrameDurationMs(74L, autoHealOnSpike = false)

        val outcome = com.example.domain.AppWideTrafficAndLagSelfHealer.verifyAndSelfHealAppWideSystems(AppLanguage.ID)
        assertTrue(outcome.anomalyFound)
        assertTrue(outcome.repaired)
        assertEquals(MonitorStatus.REPAIRED, outcome.status)
        val received = directiveReceived
        assertNotNull(received)
        assertTrue(received!!.retryPendingCloudBackup)
        assertTrue(received.applyAntiLagTrafficShaping)

        val postProfile = com.example.domain.AppWideTrafficAndLagSelfHealer.profileFlow.value
        assertFalse(postProfile.isLagDetected)
        assertFalse(postProfile.pendingCloudBackupHeal)
        assertTrue(postProfile.wsCoalesceWindowMs >= 1_650L)
        assertTrue(postProfile.maxConcurrentStreamFeeds <= 20)
    }

    @Test
    fun pass3_autonomousAlgorithmSynthesizerCreatesAndBacktestsCustomRegimeAlgorithms() {
        com.example.domain.AutonomousAlgorithmSynthesizerEngine.resetForTest()
        val nvdaSnap = sampleSnapshot("NVDA")
        val aaplSnap = sampleSnapshot("AAPL")
        val snaps = mapOf(
            nvdaSnap.asset.tvSymbol to nvdaSnap,
            aaplSnap.asset.tvSymbol to aaplSnap
        )

        val synthesized = com.example.domain.AutonomousAlgorithmSynthesizerEngine.synthesizeOptimalAlgorithmForCurrentRegime(
            snapshots = snaps,
            headlines = emptyList(),
            language = AppLanguage.ID,
            forceResynthesize = true
        )
        assertTrue(synthesized.isMathematicallyHealthy())
        assertTrue("Synthesizer must operate at Gen-19+", synthesized.generation >= 19)
        assertTrue("Synthesizer must coin its own non-template Gen name", synthesized.displayNameId.contains("Gen-${synthesized.generation}"))
        assertTrue("Synthesizer must describe what it built", synthesized.synthesisNarrativeId.length > 40)
        assertTrue("Synthesizer must provide dynamic regime baseline description", synthesized.baselineDescriptionId.isNotBlank())
        assertTrue("Synthesizer must track contributing symbols", synthesized.activeAssetSymbols.isNotEmpty())
        assertTrue(synthesized.symbolicFormula.contains("σ("))
        assertTrue(synthesized.walkForwardWinRatePct in 50..96)
        assertTrue(synthesized.walkForwardBrierScore in 0.04..0.50)

        // Verify next-generation evolution produces a distinct generation, name, and dynamic evaluation
        val nextGen = com.example.domain.AutonomousAlgorithmSynthesizerEngine.synthesizeNextGenerationNow(AppLanguage.ID)
        assertEquals(synthesized.generation + 1, nextGen.generation)
        assertTrue("Consecutive generations must coin distinct algorithm names", synthesized.displayNameId != nextGen.displayNameId)
        assertTrue("Consecutive generations must have distinct algorithm IDs", synthesized.algorithmId != nextGen.algorithmId)
        assertTrue(nextGen.isMathematicallyHealthy())

        val probeVec = AdaptiveMlLearningEngine.buildMarketFeatureVector(
            kalmanVelPct = 1.10,
            hurstH = 0.64,
            ouZScore = -0.35,
            smartMoneyFlow = 0.42,
            vpinToxicity = 0.25,
            nlpPolarity = 0.35,
            hawkesIntensity = 0.40,
            rsi14 = 60.0,
            garchAnnVolPct = 20.0
        )
        val probBefore = com.example.domain.AutonomousAlgorithmSynthesizerEngine.evaluateActiveSynthesizedAlgorithm(probeVec)
        assertTrue(probBefore.isFinite() && probBefore in 0.03..0.97)

        // Repeat Latih cycles (forceResynthesize = false, bypassCooldown = true) on stationary regime
        // must evaluate OOS and retain the Champion instead of blindly renaming/incrementing every click
        val repeatCycle = com.example.domain.AutonomousAlgorithmSynthesizerEngine.synthesizeOptimalAlgorithmForCurrentRegime(
            snapshots = snaps,
            headlines = emptyList(),
            language = AppLanguage.ID,
            forceResynthesize = false,
            bypassCooldown = true
        )
        assertEquals(
            "Repeat training cycle without better OOS challenger must retain Champion generation",
            nextGen.generation,
            repeatCycle.generation
        )
        assertEquals(
            "Repeat training cycle without better OOS challenger must keep Champion name unchanged",
            nextGen.displayNameId,
            repeatCycle.displayNameId
        )

        // Verify trainWalkForwardFromHistoricalCandles emits genuine increasing epoch progress updates
        val recordedSteps = mutableListOf<Triple<Int, Int, Double>>()
        val wfSummary = AdaptiveMlLearningEngine.trainWalkForwardFromHistoricalCandles(
            snapshots = snaps,
            headlines = emptyList(),
            forceContinuousRefinement = true,
            onEpochProgress = { step, total, loss ->
                recordedSteps.add(Triple(step, total, loss))
            }
        )
        assertTrue("Walk-forward must train on positive bar count", wfSummary.trainedBars > 0)
        assertTrue("Adam+Platt+OOS must report multiple real sub-steps", recordedSteps.size >= 5)
        assertTrue("All epoch losses must be finite", recordedSteps.all { it.third.isFinite() && it.third >= 0.0 })
        assertEquals(recordedSteps.last().second, recordedSteps.last().first)

        // Inject fault and verify self-healing restores exact pre-fault synthesized algorithm output
        com.example.domain.AutonomousAlgorithmSynthesizerEngine.injectRecoverableFaultForSelfTest()
        val outcome = com.example.domain.AutonomousAlgorithmSynthesizerEngine.verifyAndSelfHealSynthesizedAlgorithm(
            snapshots = snaps,
            headlines = emptyList(),
            language = AppLanguage.ID
        )
        assertTrue(outcome.anomalyFound && outcome.repaired)
        val probAfter = com.example.domain.AutonomousAlgorithmSynthesizerEngine.evaluateActiveSynthesizedAlgorithm(probeVec)
        assertEquals(probBefore, probAfter, 1e-9)
    }

    @Test
    fun pass3_perSecondCandlestickEngineUpgradedMathematicsAndDualScalePatterns() {
        val nvdaSnap = sampleSnapshot("NVDA")
        val candles = nvdaSnap.dailyCandles
        val baseForecast = CandlestickProjectionPipeline.run(
            rawCandles = candles,
            support = candles.minOf { it.low },
            resistance = candles.maxOf { it.high },
            decimals = 2,
            language = AppLanguage.ID
        )
        val nowMs = 1_765_000_010_000L
        val lastPrice = candles.last().close

        // 1) Accelerating bullish tick sequence across the last 6 seconds
        val acceleratingBullTicks = (0..14).map { i ->
            val tSec = i * 0.4
            // Quadratic acceleration: P(t) = P0 + 0.04*t + 0.015*t^2
            val p = lastPrice + 0.04 * tSec + 0.015 * tSec * tSec
            MicroTickSample(
                timestampMillis = nowMs - ((14 - i) * 400L),
                price = p
            )
        }

        val bullSnap = PerSecondCandlestickEngine.computePerSecondProjection(
            baseCandles = candles,
            baseForecast = baseForecast,
            ticks = acceleratingBullTicks,
            livePrice = acceleratingBullTicks.last().price,
            sessionMode = com.example.domain.candlestick.LiveSessionMode.MARKET_OPEN_LIVE,
            language = AppLanguage.ID,
            nowMillis = nowMs,
            selectedDuration = com.example.domain.candlestick.TradeWindowDuration.SEC_15
        )

        assertTrue("Accelerating bullish ticks must produce positive velocity", bullSnap.tickVelocityBps > 0.0)
        assertTrue("Quadratic tick path must produce positive 2nd-order acceleration", bullSnap.tickAccelerationBpsPerSec2 > 0.0)
        assertTrue("Order-flow imbalance must be strongly positive", bullSnap.orderFlowImbalancePct > 30)
        assertTrue("Hawkes cluster intensity must be active (> 0)", bullSnap.hawkesClusterIntensity > 0.0)
        assertTrue("Online Brier score must be calibrated and finite", bullSnap.onlineCalibrationBrierScore in 0.05..0.45)
        assertTrue("Conformal cone scale must be bounded and finite", bullSnap.conformalConeScale in 0.80..1.55)
        assertTrue("Native 1s pattern must be evaluated", bullSnap.nativeMicroPatternNameId.isNotBlank())

        val sig = bullSnap.stochasticSignature
        assertNotNull("Stochastic signature telemetry must be populated", sig)
        assertTrue("Stochastic signature must be mathematically healthy", sig!!.isMathematicallyHealthy())
        assertTrue("Rough volatility Hurst exponent must be in rough fractal regime [0.08..0.38]", sig.roughVolHurstH in 0.08..0.38)
        assertTrue("Transfer entropy OFI->Price must be non-negative", sig.transferEntropyFlowToPrice >= 0.0)

        val board1 = bullSnap.liveScoreboard
        assertNotNull("Live projection scoreboard must be populated", board1)
        assertTrue("Live scoreboard hit-rate must be bounded 50..98%", board1!!.hitRatePct in 50..98)

        // Advance time by 6 seconds with higher realized price to verify live auto-verification scoreboard update
        val maturedSnap = PerSecondCandlestickEngine.computePerSecondProjection(
            baseCandles = candles,
            baseForecast = baseForecast,
            ticks = acceleratingBullTicks.map { it.copy(timestampMillis = it.timestampMillis + 6_000L, price = it.price + 0.35) },
            livePrice = acceleratingBullTicks.last().price + 0.35,
            sessionMode = com.example.domain.candlestick.LiveSessionMode.MARKET_OPEN_LIVE,
            language = AppLanguage.ID,
            nowMillis = nowMs + 6_000L,
            selectedDuration = com.example.domain.candlestick.TradeWindowDuration.SEC_15
        )
        assertTrue(
            "Matured prediction must increment evaluatedPredictions counter",
            maturedSnap.liveScoreboard!!.evaluatedPredictions >= board1.evaluatedPredictions + 1
        )

        // Verify strict OHLC & probability invariants on all 3 projected candles
        for (g in bullSnap.secondForecast.ghostCandles) {
            assertTrue(g.low <= minOf(g.open, g.close) + 1e-6)
            assertTrue(g.high >= maxOf(g.open, g.close) - 1e-6)
            assertTrue(g.upperBound >= g.high - 1e-6)
            assertTrue(g.lowerBound <= g.low + 1e-6)
            if (g.close > g.open) assertTrue(g.bullProbabilityPct > 50)
            if (g.close < g.open) assertTrue(g.bullProbabilityPct < 50)
        }

        // 2) Bid-Ask Bounce sequence: alternating +0.15 / -0.15 ticks should trigger Roll bounce filter
        val bounceTicks = (0..12).map { i ->
            val bounce = if (i % 2 == 0) 0.12 else -0.12
            MicroTickSample(
                timestampMillis = nowMs - ((12 - i) * 350L),
                price = lastPrice + bounce
            )
        }
        val bounceSnap = PerSecondCandlestickEngine.computePerSecondProjection(
            baseCandles = candles,
            baseForecast = baseForecast,
            ticks = bounceTicks,
            livePrice = lastPrice,
            sessionMode = com.example.domain.candlestick.LiveSessionMode.MARKET_OPEN_LIVE,
            language = AppLanguage.ID,
            nowMillis = nowMs,
            selectedDuration = com.example.domain.candlestick.TradeWindowDuration.SEC_3
        )
        assertTrue(
            "Alternating bid-ask bounce ticks must be detected by Roll lag-1 autocovariance filter (> 0 bps)",
            bounceSnap.rollSpreadBounceBps > 0.0
        )
    }

    @Test
    fun pass3_synthesizerPersistenceVerificationGateAndCrossDeviceDeterministicParity() {
        val engine = com.example.domain.AutonomousAlgorithmSynthesizerEngine
        engine.resetForTest()

        val nvdaSnap = sampleSnapshot("NVDA")
        val aaplSnap = sampleSnapshot("AAPL")
        val btcAsset = SymbolResolver.POPULAR_ASSETS_INDEX.first { it.symbol == "BTC" }
        val btcCandles = sampleCandles(82_000.0, 40)
        val btcSnap = MarketAssetSnapshot(
            asset = btcAsset,
            lastPrice = btcCandles.last().close,
            previousClose = btcCandles[btcCandles.lastIndex - 1].close,
            changePercent = 1.4,
            sparklineCloses = btcCandles.map { it.close },
            dailyCandles = btcCandles,
            lastUpdatedMillis = btcCandles.last().timestampMillis,
            dataSource = "TEST"
        )

        val orderedMap = linkedMapOf(
            nvdaSnap.asset.tvSymbol to nvdaSnap,
            aaplSnap.asset.tvSymbol to aaplSnap,
            btcAsset.tvSymbol to btcSnap
        )
        val reversedMap = linkedMapOf(
            btcAsset.tvSymbol to btcSnap,
            aaplSnap.asset.tvSymbol to aaplSnap,
            nvdaSnap.asset.tvSymbol to nvdaSnap
        )

        // 1. Evolve Gen-20+ and verify JSON export/import preserves highest generation without downgrading
        val genA = engine.synthesizeOptimalAlgorithmForCurrentRegime(
            snapshots = orderedMap,
            headlines = emptyList(),
            language = AppLanguage.ID,
            forceResynthesize = true
        )
        val genB = engine.synthesizeNextGenerationNow(AppLanguage.ID)
        assertTrue("Synthesizer must stay >= Gen-20", genB.generation >= 20)

        val exportedHigher = engine.exportStateJson()
        // Construct a stale lower-gen JSON payload (Gen-19) and verify keepHigherLocalGen rejects downgrade
        val staleLowerJson = exportedHigher
            .replace("\"gen\":${genB.generation}", "\"gen\":19")
            .replace("\"generation\":${genB.generation}", "\"generation\":19")
        assertFalse(
            "keepHigherLocalGen=true must refuse downgrading local higher AI generation",
            engine.importStateJson(staleLowerJson, keepHigherLocalGen = true)
        )
        assertEquals(genB.generation, engine.activeAlgorithmFlow.value.generation)

        // Simulate clean app restart / upgrade where in-memory resets to Gen-18/19 and restores from exported JSON
        engine.resetForTest()
        assertTrue(engine.importStateJson(exportedHigher, keepHigherLocalGen = true))
        val restored = engine.activeAlgorithmFlow.value
        assertEquals(genB.generation, restored.generation)
        assertEquals(genB.algorithmId, restored.algorithmId)
        assertEquals(genB.displayNameId, restored.displayNameId)

        // 2. Rigorous 6-check verification gate rejects synthetic corpus & insufficient samples
        val probeVec = AdaptiveMlLearningEngine.buildMarketFeatureVector(
            kalmanVelPct = 0.9,
            hurstH = 0.62,
            ouZScore = -0.3,
            smartMoneyFlow = 0.35,
            vpinToxicity = 0.25,
            nlpPolarity = 0.20,
            hawkesIntensity = 0.40,
            rsi14 = 59.0,
            garchAnnVolPct = 18.0
        )
        val syntheticSamples = List(12) { idx ->
            com.example.domain.AutonomousAlgorithmSynthesizerEngine.WalkForwardSample(
                symbol = "SYNTH",
                features = DoubleArray(AdaptiveMlLearningEngine.FEATURE_DIM) { fIdx ->
                    if (fIdx == 0) 1.0 else if (idx % 2 == 0) 0.8 else -0.8
                },
                outcomeUp = if (idx % 2 == 0) 1.0 else 0.0,
                absRetPct = 1.2,
                hurstH = 0.6,
                ouZ = 0.1,
                annVolPct = 18.0,
                isValidation = true
            )
        }
        val rejectedSynthetic = engine.verifyCandidateRigorous(
            candidate = restored,
            valSamples = syntheticSamples,
            trainCount = 30,
            baselineBrier = 0.25,
            isSyntheticCorpus = true
        )
        assertFalse("Synthetic corpus must fail rigorous verification gate", rejectedSynthetic.isFullyVerified)
        assertFalse(rejectedSynthetic.dataSufficient)

        val rejectedInsufficient = engine.verifyCandidateRigorous(
            candidate = restored,
            valSamples = syntheticSamples.take(3),
            trainCount = 30,
            baselineBrier = 0.25,
            isSyntheticCorpus = false
        )
        assertFalse("Insufficient OOS bars (< 6) must fail verification gate", rejectedInsufficient.isFullyVerified)

        // 3. Cross-device deterministic parity: reversed map insertion order must produce identical outputs
        engine.resetForTest()
        val device1Spec = engine.synthesizeOptimalAlgorithmForCurrentRegime(
            snapshots = orderedMap,
            headlines = emptyList(),
            language = AppLanguage.ID,
            forceResynthesize = true
        )
        val device1Prob = engine.evaluateActiveSynthesizedAlgorithm(probeVec)
        val device1Score = AdaptiveMlLearningEngine.evaluateCanonicalSignal(68, probeVec).calibratedScore

        engine.resetForTest()
        val device2Spec = engine.synthesizeOptimalAlgorithmForCurrentRegime(
            snapshots = reversedMap,
            headlines = emptyList(),
            language = AppLanguage.ID,
            forceResynthesize = true
        )
        val device2Prob = engine.evaluateActiveSynthesizedAlgorithm(probeVec)
        val device2Score = AdaptiveMlLearningEngine.evaluateCanonicalSignal(68, probeVec).calibratedScore

        assertEquals(device1Spec.symbolicFormula, device2Spec.symbolicFormula)
        assertEquals(device1Prob, device2Prob, 1e-9)
        assertEquals(device1Score, device2Score)
    }

    @Test
    fun pass3_autonomousUiLayoutSolverAndSupremeGovernorConsensus() {
        val uiSolver = com.example.domain.AutonomousUiLayoutSolverEngine
        val governor = com.example.domain.SupremeGoverningOrchestrator
        val supervisor = com.example.domain.AlgorithmSelfHealingSupervisor
        val synth = com.example.domain.AutonomousAlgorithmSynthesizerEngine

        supervisor.resetForTest()

        // 1. Verify 7/7 invariants across phone narrow, standard phone, and tablets
        val phoneNarrow = uiSolver.solveAndVerifyUiLayout(screenWidthDp = 320f, screenHeightDp = 690f, fontScale = 1.35f)
        assertTrue(phoneNarrow.isFiniteAndBounded())
        assertEquals(7, phoneNarrow.verifiedInvariantsPassed)
        assertTrue(phoneNarrow.brandLineHeightSp >= phoneNarrow.brandTitleFontSp * 1.24f)

        val tablet1024 = uiSolver.solveAndVerifyUiLayout(screenWidthDp = 1024f, screenHeightDp = 720f, fontScale = 1.0f)
        assertTrue(tablet1024.isTabletLayout)
        assertTrue(tablet1024.fullLayerEdgeToEdge)
        assertFalse(tablet1024.useUnifiedFloatingHeaderCapsule)
        assertFalse(tablet1024.useSideRail)
        assertEquals(7, tablet1024.verifiedInvariantsPassed)
        // Compact bottom dock capsule parity ("membulat & tidak kebesaran di tablet")
        assertTrue(tablet1024.headerCornerRadiusDp >= tablet1024.headerPillHeightDp * 0.48f)
        assertTrue(tablet1024.bottomDockCornerRadiusDp >= tablet1024.bottomDockHeightDp * 0.48f)
        assertTrue(tablet1024.bottomDockHeightDp <= 64f)

        // 2. Verify autonomous UI self-repair fixes oversized dock, unwanted side rail, clipped title, & boxy corners
        val brokenSpec = tablet1024.copy(
            headerCornerRadiusDp = 4f,
            bottomDockHeightDp = 96f,
            bottomDockCornerRadiusDp = 6f,
            brandLineHeightSp = 8f,
            fullLayerEdgeToEdge = false,
            useSideRail = true,
            useUnifiedFloatingHeaderCapsule = true
        )
        val brokenReport = uiSolver.verifyUiLayoutInvariants(brokenSpec)
        assertFalse(brokenReport.isAllPassed)
        val (repairedSpec, repairedReport, repairPasses) = uiSolver.verifyAndRepairUiSpec(brokenSpec)
        assertTrue("Repair loop should execute at least 1 pass", repairPasses >= 1)
        assertTrue("All 7 UI invariants must pass after auto-repair", repairedReport.isAllPassed)
        assertTrue(repairedSpec.fullLayerEdgeToEdge)
        assertFalse(repairedSpec.useUnifiedFloatingHeaderCapsule)
        assertFalse(repairedSpec.useSideRail)
        assertTrue(repairedSpec.bottomDockHeightDp in 54f..64f)
        assertTrue(repairedSpec.bottomDockCornerRadiusDp >= repairedSpec.bottomDockHeightDp * 0.48f)

        // 3. Supreme Governor enforces 10/10 council consensus & pre-test gate BEFORE deploying any algorithm
        val snaps = linkedMapOf(
            sampleSnapshot("NVDA").asset.tvSymbol to sampleSnapshot("NVDA"),
            sampleSnapshot("AAPL").asset.tvSymbol to sampleSnapshot("AAPL")
        )
        val ratified = synth.synthesizeOptimalAlgorithmForCurrentRegime(
            snapshots = snaps,
            headlines = emptyList(),
            language = AppLanguage.ID,
            forceResynthesize = true
        )
        assertTrue(ratified.generation >= 20)
        val govState = governor.governanceStateFlow.value
        assertEquals(10, govState.councilTotalCount)
        assertEquals(10, govState.councilApprovedCount)
        assertTrue(govState.unanimousConsensus)

        // Attempt to ratify a mathematically broken candidate -> MUST be vetoed BEFORE deployment
        val corruptCandidate = ratified.copy(
            generation = ratified.generation + 1,
            linearWeights = List(AdaptiveMlLearningEngine.FEATURE_DIM) { if (it == 1) Double.NaN else 0.0 }
        )
        val dummyReport = com.example.domain.AlgorithmVerificationReport(
            dataSufficient = false,
            oosBrierBeatsBaseline = false,
            logLossReductionPositive = false,
            calibrationBounded = false,
            subFoldStable = false,
            counterfactualSensitive = false,
            passedChecks = 0,
            totalChecks = 6,
            oosBrier = 0.5,
            baselineBrier = 0.25,
            logLossReductionPct = -10.0,
            ecePct = 40.0,
            mcc = 0.0,
            firstHalfHitPct = 40,
            secondHalfHitPct = 40,
            counterfactualDelta = 0.0
        )
        val vetoResult = governor.ratifyAlgorithmCreationBeforeDeploy(
            candidate = corruptCandidate,
            verificationReport = dummyReport,
            isColdStartRepair = false,
            language = AppLanguage.ID
        )
        assertFalse("Broken candidate must be blocked by Supreme Governor", vetoResult.approved)
        assertTrue("Active champion generation must remain untouched on veto", synth.activeAlgorithmFlow.value.generation == ratified.generation)

        // 4. Controlled fault-injection self-test must heal S10:UiSelfDesigner and S11:SupremeGovernor to 100% health
        val faultReport = supervisor.runControlledFaultInjectionSelfTest(
            snapshots = snaps,
            headlines = emptyList(),
            language = AppLanguage.ID
        )
        assertEquals(100, faultReport.healthScorePct)
        assertTrue(faultReport.flowchartTrace.contains("S10:UiSelfDesigner[FIX]"))
        assertTrue(faultReport.flowchartTrace.contains("S11:SupremeGovernor"))
        assertEquals(10, governor.governanceStateFlow.value.councilApprovedCount)
    }
}


