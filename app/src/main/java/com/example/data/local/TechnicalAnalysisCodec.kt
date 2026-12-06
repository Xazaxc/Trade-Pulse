package com.example.data.local

import com.example.data.AssetCategory
import com.example.domain.AssetFearAndGreedComponents
import com.example.domain.AssetFearAndGreedResult
import com.example.domain.CandlestickForecastDirection
import com.example.domain.CandlestickForwardForecast
import com.example.domain.FearAndGreedZone
import com.example.domain.FundamentalChecklist
import com.example.domain.KeyPriceLevels
import com.example.domain.MarketCyclePhase
import com.example.domain.MarketRegime
import com.example.domain.PatternBias
import com.example.domain.PatternCategory
import com.example.domain.PatternDetection
import com.example.domain.PillarScores
import com.example.domain.StrategyMode
import com.example.domain.TechnicalAnalysisResult
import com.example.domain.TechnicalIndicators
import com.example.domain.TradeDecision
import com.example.domain.TradingPlan
import com.example.domain.UnifiedBackgroundReport
import com.example.domain.candlestick.AdwinDriftReport
import com.example.domain.candlestick.AnomalyTickFlag
import com.example.domain.candlestick.BanditStrategyArm
import com.example.domain.candlestick.BanditStrategyArmReport
import com.example.domain.candlestick.DataGuardReport
import com.example.domain.candlestick.FeatureAttributionItem
import com.example.domain.candlestick.HistoricalTrapAlert
import com.example.domain.candlestick.HmmMarketRegime
import com.example.domain.candlestick.HmmRegimeReport
import com.example.domain.candlestick.KellyVolatilitySizing
import com.example.domain.candlestick.ProjectedGhostCandle
import com.example.domain.candlestick.TimeSeriesEnsembleSummary
import com.example.domain.candlestick.WalkForwardValidationStats
import org.json.JSONArray
import org.json.JSONObject

/**
 * Lossless JSON codec for persisting and hydrating full 19-module [TechnicalAnalysisResult]
 * snapshots in Room offline storage. Uses finite-number guards to guarantee zero org.json exceptions.
 */
object TechnicalAnalysisCodec {

    private const val CODEC_VERSION = 1

    private fun safeDouble(value: Double, fallback: Double = 0.0): Double =
        if (value.isFinite()) value else fallback

    private fun JSONObject.putSafeDouble(key: String, value: Double, fallback: Double = 0.0) {
        put(key, safeDouble(value, fallback))
    }

    private fun JSONObject.optSafeDouble(key: String, fallback: Double = 0.0): Double {
        if (!has(key) || isNull(key)) return fallback
        val v = optDouble(key, fallback)
        return if (v.isFinite()) v else fallback
    }

    fun toJson(result: TechnicalAnalysisResult): String {
        val root = JSONObject().apply {
            put("v", CODEC_VERSION)
            put("symbol", result.symbol)
            put("category", result.category.name)
            put("mode", result.mode.name)
            putSafeDouble("lastPrice", result.lastPrice)
            putSafeDouble("priceChangePercent", result.priceChangePercent)
            put("decision", result.decision.name)
            put("decisionLabel", result.decisionLabel)
            put("totalScore", result.totalScore)
            put("pillars", encodePillars(result.pillars))
            put("indicators", encodeIndicators(result.indicators))
            put("levels", encodeLevels(result.levels))
            put("tradingPlan", encodeTradingPlan(result.tradingPlan))
            put("fundamentalContext", encodeFundamentals(result.fundamentalContext))
            put("signals", JSONArray(result.signals))
            put("warnings", JSONArray(result.warnings))
            put("assetFearAndGreed", encodeFearGreed(result.assetFearAndGreed))
            put("report", encodeReport(result.report))
            result.candlestickForecast?.let { forecast ->
                put("candlestickForecast", encodeForecast(forecast))
            }
        }
        return root.toString()
    }

    fun fromJson(rawJson: String): TechnicalAnalysisResult? {
        if (rawJson.isBlank()) return null
        return runCatching {
            val root = JSONObject(rawJson)
            val symbol = root.optString("symbol", "")
            if (symbol.isBlank()) return null

            val category = runCatching { AssetCategory.valueOf(root.optString("category")) }
                .getOrDefault(AssetCategory.US_STOCK)
            val mode = runCatching { StrategyMode.valueOf(root.optString("mode")) }
                .getOrDefault(StrategyMode.TRADING)
            val decision = runCatching { TradeDecision.valueOf(root.optString("decision")) }
                .getOrDefault(TradeDecision.WAIT_AND_SEE)

            val pillars = decodePillars(root.optJSONObject("pillars") ?: return null)
            val indicators = decodeIndicators(root.optJSONObject("indicators") ?: return null)
            val levels = decodeLevels(root.optJSONObject("levels") ?: return null)
            val tradingPlan = decodeTradingPlan(root.optJSONObject("tradingPlan") ?: return null)
            val fundamentalContext = decodeFundamentals(root.optJSONObject("fundamentalContext"))
            val signals = decodeStringList(root.optJSONArray("signals"))
            val warnings = decodeStringList(root.optJSONArray("warnings"))
            val fearAndGreed = decodeFearGreed(root.optJSONObject("assetFearAndGreed"))
            val decisionLabel = root.optString("decisionLabel", "")
            val report = decodeReport(
                obj = root.optJSONObject("report"),
                fallbackHeadline = decisionLabel,
                fallbackFibNote = tradingPlan.fibonacciUsageNote
            )
            val forecast = root.optJSONObject("candlestickForecast")?.let { decodeForecast(it) }

            TechnicalAnalysisResult(
                symbol = symbol,
                category = category,
                mode = mode,
                lastPrice = root.optSafeDouble("lastPrice"),
                priceChangePercent = root.optSafeDouble("priceChangePercent"),
                decision = decision,
                decisionLabel = decisionLabel,
                totalScore = root.optInt("totalScore", 50),
                pillars = pillars,
                indicators = indicators,
                levels = levels,
                tradingPlan = tradingPlan,
                fundamentalContext = fundamentalContext,
                signals = signals,
                warnings = warnings,
                assetFearAndGreed = fearAndGreed,
                report = report,
                candlestickForecast = forecast
            )
        }.getOrNull()
    }

    private fun encodePillars(p: PillarScores) = JSONObject().apply {
        put("trend", p.trend)
        put("momentum", p.momentum)
        put("priceAction", p.priceAction)
        put("volume", p.volume)
        put("riskReward", p.riskReward)
    }

    private fun decodePillars(o: JSONObject) = PillarScores(
        trend = o.optInt("trend"),
        momentum = o.optInt("momentum"),
        priceAction = o.optInt("priceAction"),
        volume = o.optInt("volume"),
        riskReward = o.optInt("riskReward")
    )

    private fun encodePatternDetection(d: PatternDetection) = JSONObject().apply {
        put("name", d.name)
        put("category", d.category.name)
        put("bias", d.bias.name)
        put("description", d.description)
    }

    private fun decodePatternDetection(
        o: JSONObject?,
        defaultName: String,
        defaultCategory: PatternCategory,
        defaultBias: PatternBias
    ): PatternDetection {
        if (o == null) {
            return PatternDetection(
                name = defaultName,
                category = defaultCategory,
                bias = defaultBias,
                description = ""
            )
        }
        return PatternDetection(
            name = o.optString("name", defaultName),
            category = runCatching { PatternCategory.valueOf(o.optString("category")) }
                .getOrDefault(defaultCategory),
            bias = runCatching { PatternBias.valueOf(o.optString("bias")) }
                .getOrDefault(defaultBias),
            description = o.optString("description", "")
        )
    }

    private fun encodeIndicators(i: TechnicalIndicators) = JSONObject().apply {
        putSafeDouble("ema20", i.ema20)
        putSafeDouble("ema50", i.ema50)
        putSafeDouble("sma200", i.sma200)
        putSafeDouble("rsi14", i.rsi14, 50.0)
        putSafeDouble("macdLine", i.macdLine)
        putSafeDouble("macdSignal", i.macdSignal)
        putSafeDouble("macdHistogram", i.macdHistogram)
        putSafeDouble("bbUpper", i.bbUpper)
        putSafeDouble("bbMiddle", i.bbMiddle)
        putSafeDouble("bbLower", i.bbLower)
        put("bbSqueeze", i.bbSqueeze)
        putSafeDouble("stochK", i.stochK, 50.0)
        putSafeDouble("stochD", i.stochD, 50.0)
        putSafeDouble("adx14", i.adx14, 20.0)
        putSafeDouble("atr14", i.atr14)
        put("vma20", i.vma20)
        put("lastVolume", i.lastVolume)
        put("obvRising", i.obvRising)
        put("validBreakout", i.validBreakout)
        put("marketRegime", i.marketRegime.name)
        put("marketCyclePhase", i.marketCyclePhase.name)
        put("goldenCross", i.goldenCross)
        put("deathCross", i.deathCross)
        put("bullishDivergence", i.bullishDivergence)
        put("candlestickPattern", i.candlestickPattern)
        put("chartPattern", i.chartPattern)
        put("patternCategory", i.patternCategory.name)
        put("patternBias", i.patternBias.name)
        putSafeDouble("ema9", i.ema9, i.ema20)
        putSafeDouble("ema12", i.ema12, i.ema20)
        putSafeDouble("ema26", i.ema26, i.ema50)
        putSafeDouble("sma125", i.sma125, i.sma200)
        putSafeDouble("cci20", i.cci20)
        putSafeDouble("williamsR14", i.williamsR14, -50.0)
        putSafeDouble("mfi14", i.mfi14, 50.0)
        putSafeDouble("vwap", i.vwap, i.ema20)
        putSafeDouble("bbPercentB", i.bbPercentB, 0.5)
        putSafeDouble("plusDI", i.plusDI, 20.0)
        putSafeDouble("minusDI", i.minusDI, 20.0)
        put("bearishDivergence", i.bearishDivergence)
        put("candlestickPatternDetail", encodePatternDetection(i.candlestickPatternDetail))
        put("chartPatternDetail", encodePatternDetection(i.chartPatternDetail))
    }

    private fun decodeIndicators(o: JSONObject): TechnicalIndicators {
        val ema20 = o.optSafeDouble("ema20")
        val ema50 = o.optSafeDouble("ema50")
        val sma200 = o.optSafeDouble("sma200")
        val candlePat = o.optString("candlestickPattern", "Neutral")
        val chartPat = o.optString("chartPattern", "None")
        val patCat = runCatching { PatternCategory.valueOf(o.optString("patternCategory")) }
            .getOrDefault(PatternCategory.NEUTRAL)
        val patBias = runCatching { PatternBias.valueOf(o.optString("patternBias")) }
            .getOrDefault(PatternBias.NEUTRAL)

        return TechnicalIndicators(
            ema20 = ema20,
            ema50 = ema50,
            sma200 = sma200,
            rsi14 = o.optSafeDouble("rsi14", 50.0),
            macdLine = o.optSafeDouble("macdLine"),
            macdSignal = o.optSafeDouble("macdSignal"),
            macdHistogram = o.optSafeDouble("macdHistogram"),
            bbUpper = o.optSafeDouble("bbUpper"),
            bbMiddle = o.optSafeDouble("bbMiddle"),
            bbLower = o.optSafeDouble("bbLower"),
            bbSqueeze = o.optBoolean("bbSqueeze", false),
            stochK = o.optSafeDouble("stochK", 50.0),
            stochD = o.optSafeDouble("stochD", 50.0),
            adx14 = o.optSafeDouble("adx14", 20.0),
            atr14 = o.optSafeDouble("atr14"),
            vma20 = o.optLong("vma20", 0L),
            lastVolume = o.optLong("lastVolume", 0L),
            obvRising = o.optBoolean("obvRising", false),
            validBreakout = o.optBoolean("validBreakout", false),
            marketRegime = runCatching { MarketRegime.valueOf(o.optString("marketRegime")) }
                .getOrDefault(MarketRegime.SIDEWAYS),
            marketCyclePhase = runCatching { MarketCyclePhase.valueOf(o.optString("marketCyclePhase")) }
                .getOrDefault(MarketCyclePhase.ACCUMULATION),
            goldenCross = o.optBoolean("goldenCross", false),
            deathCross = o.optBoolean("deathCross", false),
            bullishDivergence = o.optBoolean("bullishDivergence", false),
            candlestickPattern = candlePat,
            chartPattern = chartPat,
            patternCategory = patCat,
            patternBias = patBias,
            ema9 = o.optSafeDouble("ema9", ema20),
            ema12 = o.optSafeDouble("ema12", ema20),
            ema26 = o.optSafeDouble("ema26", ema50),
            sma125 = o.optSafeDouble("sma125", sma200),
            cci20 = o.optSafeDouble("cci20"),
            williamsR14 = o.optSafeDouble("williamsR14", -50.0),
            mfi14 = o.optSafeDouble("mfi14", 50.0),
            vwap = o.optSafeDouble("vwap", ema20),
            bbPercentB = o.optSafeDouble("bbPercentB", 0.5),
            plusDI = o.optSafeDouble("plusDI", 20.0),
            minusDI = o.optSafeDouble("minusDI", 20.0),
            bearishDivergence = o.optBoolean("bearishDivergence", false),
            candlestickPatternDetail = decodePatternDetection(
                o.optJSONObject("candlestickPatternDetail"),
                candlePat,
                PatternCategory.CANDLESTICK,
                patBias
            ),
            chartPatternDetail = decodePatternDetection(
                o.optJSONObject("chartPatternDetail"),
                chartPat,
                patCat,
                patBias
            )
        )
    }

    private fun encodeLevels(l: KeyPriceLevels) = JSONObject().apply {
        putSafeDouble("support", l.support)
        putSafeDouble("resistance", l.resistance)
        putSafeDouble("fib236", l.fib236)
        putSafeDouble("fib382", l.fib382)
        putSafeDouble("fib500", l.fib500)
        putSafeDouble("fib618", l.fib618)
        putSafeDouble("fib786", l.fib786)
        putSafeDouble("fibExt1618", l.fibExt1618)
        putSafeDouble("pivotP", l.pivotP)
        putSafeDouble("pivotR1", l.pivotR1)
        putSafeDouble("pivotR2", l.pivotR2)
        putSafeDouble("pivotS1", l.pivotS1)
        putSafeDouble("pivotS2", l.pivotS2)
        putSafeDouble("fibPivotR1", l.fibPivotR1)
        putSafeDouble("fibPivotS1", l.fibPivotS1)
        putSafeDouble("fibExt1272", l.fibExt1272)
        put("isFibUptrend", l.isFibUptrend)
        putSafeDouble("swingLow", l.swingLow)
        putSafeDouble("swingHigh", l.swingHigh)
    }

    private fun decodeLevels(o: JSONObject): KeyPriceLevels {
        val support = o.optSafeDouble("support")
        val resistance = o.optSafeDouble("resistance")
        val fibExt1618 = o.optSafeDouble("fibExt1618")
        return KeyPriceLevels(
            support = support,
            resistance = resistance,
            fib236 = o.optSafeDouble("fib236"),
            fib382 = o.optSafeDouble("fib382"),
            fib500 = o.optSafeDouble("fib500"),
            fib618 = o.optSafeDouble("fib618"),
            fib786 = o.optSafeDouble("fib786"),
            fibExt1618 = fibExt1618,
            pivotP = o.optSafeDouble("pivotP", (support + resistance) / 2.0),
            pivotR1 = o.optSafeDouble("pivotR1", resistance),
            pivotR2 = o.optSafeDouble("pivotR2", resistance),
            pivotS1 = o.optSafeDouble("pivotS1", support),
            pivotS2 = o.optSafeDouble("pivotS2", support),
            fibPivotR1 = o.optSafeDouble("fibPivotR1", resistance),
            fibPivotS1 = o.optSafeDouble("fibPivotS1", support),
            fibExt1272 = o.optSafeDouble("fibExt1272", fibExt1618),
            isFibUptrend = o.optBoolean("isFibUptrend", true),
            swingLow = o.optSafeDouble("swingLow", support),
            swingHigh = o.optSafeDouble("swingHigh", resistance)
        )
    }

    private fun encodeTradingPlan(tp: TradingPlan) = JSONObject().apply {
        putSafeDouble("entryLow", tp.entryLow)
        putSafeDouble("entryHigh", tp.entryHigh)
        putSafeDouble("stopLoss", tp.stopLoss)
        putSafeDouble("tp1", tp.tp1)
        putSafeDouble("tp2", tp.tp2)
        putSafeDouble("rrr", tp.rrr)
        putSafeDouble("riskPercent", tp.riskPercent)
        putSafeDouble("rewardPercent", tp.rewardPercent)
        putSafeDouble("dcaZoneLow", tp.dcaZoneLow)
        putSafeDouble("dcaZoneHigh", tp.dcaZoneHigh)
        put("fibonacciUsageNote", tp.fibonacciUsageNote)
    }

    private fun decodeTradingPlan(o: JSONObject) = TradingPlan(
        entryLow = o.optSafeDouble("entryLow"),
        entryHigh = o.optSafeDouble("entryHigh"),
        stopLoss = o.optSafeDouble("stopLoss"),
        tp1 = o.optSafeDouble("tp1"),
        tp2 = o.optSafeDouble("tp2"),
        rrr = o.optSafeDouble("rrr"),
        riskPercent = o.optSafeDouble("riskPercent"),
        rewardPercent = o.optSafeDouble("rewardPercent"),
        dcaZoneLow = o.optSafeDouble("dcaZoneLow"),
        dcaZoneHigh = o.optSafeDouble("dcaZoneHigh"),
        fibonacciUsageNote = o.optString("fibonacciUsageNote", "")
    )

    private fun encodeFundamentals(f: FundamentalChecklist) = JSONObject().apply {
        put("benchmarkAsset", f.benchmarkAsset)
        put("keyFocus", JSONArray(f.keyFocus))
        put("sentimentGuard", f.sentimentGuard)
    }

    private fun decodeFundamentals(o: JSONObject?): FundamentalChecklist {
        if (o == null) return FundamentalChecklist("", emptyList(), "")
        return FundamentalChecklist(
            benchmarkAsset = o.optString("benchmarkAsset", ""),
            keyFocus = decodeStringList(o.optJSONArray("keyFocus")),
            sentimentGuard = o.optString("sentimentGuard", "")
        )
    }

    private fun encodeFearGreed(fg: AssetFearAndGreedResult) = JSONObject().apply {
        put("score", fg.score)
        put("zone", fg.zone.name)
        put("displayLabel", fg.displayLabel)
        put("guidance", fg.guidance)
        put("components", JSONObject().apply {
            put("momentum", fg.components.momentum)
            put("priceStrength", fg.components.priceStrength)
            put("rsiMomentum", fg.components.rsiMomentum)
            put("volatilityStability", fg.components.volatilityStability)
            put("volumeDemand", fg.components.volumeDemand)
        })
    }

    private fun decodeFearGreed(o: JSONObject?): AssetFearAndGreedResult {
        if (o == null) {
            return AssetFearAndGreedResult(
                score = 50,
                zone = FearAndGreedZone.NEUTRAL,
                displayLabel = "Netral (Seimbang)",
                components = AssetFearAndGreedComponents(50, 50, 50, 50, 50),
                guidance = ""
            )
        }
        val compObj = o.optJSONObject("components")
        val comps = AssetFearAndGreedComponents(
            momentum = compObj?.optInt("momentum", 50) ?: 50,
            priceStrength = compObj?.optInt("priceStrength", 50) ?: 50,
            rsiMomentum = compObj?.optInt("rsiMomentum", 50) ?: 50,
            volatilityStability = compObj?.optInt("volatilityStability", 50) ?: 50,
            volumeDemand = compObj?.optInt("volumeDemand", 50) ?: 50
        )
        return AssetFearAndGreedResult(
            score = o.optInt("score", 50),
            zone = runCatching { FearAndGreedZone.valueOf(o.optString("zone")) }
                .getOrDefault(FearAndGreedZone.NEUTRAL),
            displayLabel = o.optString("displayLabel", "Netral (Seimbang)"),
            components = comps,
            guidance = o.optString("guidance", "")
        )
    }

    private fun encodeReport(r: UnifiedBackgroundReport) = JSONObject().apply {
        put("headline", r.headline)
        put("cleanSummary", r.cleanSummary)
        put("actionGuidance", r.actionGuidance)
        put("fibonacciStrategy", r.fibonacciStrategy)
    }

    private fun decodeReport(
        obj: JSONObject?,
        fallbackHeadline: String,
        fallbackFibNote: String
    ): UnifiedBackgroundReport {
        if (obj == null) {
            return UnifiedBackgroundReport(
                headline = fallbackHeadline,
                cleanSummary = "",
                actionGuidance = "",
                fibonacciStrategy = fallbackFibNote
            )
        }
        return UnifiedBackgroundReport(
            headline = obj.optString("headline", fallbackHeadline),
            cleanSummary = obj.optString("cleanSummary", ""),
            actionGuidance = obj.optString("actionGuidance", ""),
            fibonacciStrategy = obj.optString("fibonacciStrategy", fallbackFibNote)
        )
    }

    private fun encodeForecast(f: CandlestickForwardForecast) = JSONObject().apply {
        put("direction", f.direction.name)
        put("bullishProbabilityPct", f.bullishProbabilityPct)
        put("bearishProbabilityPct", f.bearishProbabilityPct)
        put("expectedPatternTitle", f.expectedPatternTitle)
        put("scenarioHeadline", f.scenarioHeadline)
        put("reasoning", f.reasoning)
        putSafeDouble("confirmTriggerPrice", f.confirmTriggerPrice)
        putSafeDouble("invalidationPrice", f.invalidationPrice)
        putSafeDouble("projectedLow", f.projectedLow)
        putSafeDouble("projectedHigh", f.projectedHigh)
        putSafeDouble("closeLocationValue", f.closeLocationValue)
        put("isLiveBarNote", f.isLiveBarNote)
        put("auditSummaryJson", f.auditSummaryJson)

        val ghostsArr = JSONArray()
        f.ghostCandles.forEach { g ->
            ghostsArr.put(JSONObject().apply {
                put("stepIndex", g.stepIndex)
                putSafeDouble("open", g.open)
                putSafeDouble("high", g.high)
                putSafeDouble("low", g.low)
                putSafeDouble("close", g.close)
                putSafeDouble("upperBound", g.upperBound)
                putSafeDouble("lowerBound", g.lowerBound)
                put("bullProbabilityPct", g.bullProbabilityPct)
            })
        }
        put("ghostCandles", ghostsArr)

        f.dataGuard?.let { dg ->
            put("dataGuard", JSONObject().apply {
                put("inputCount", dg.inputCount)
                put("validCount", dg.validCount)
                put("droppedInvalidCount", dg.droppedInvalidCount)
                put("repairedOhlcInvariantsCount", dg.repairedOhlcInvariantsCount)
                put("anomalyTickCount", dg.anomalyTickCount)
                put("isDataHealthy", dg.isDataHealthy)
                val anomArr = JSONArray()
                dg.anomalies.forEach { a ->
                    anomArr.put(JSONObject().apply {
                        put("index", a.index)
                        put("label", a.label)
                        putSafeDouble("modifiedZScore", a.modifiedZScore)
                        putSafeDouble("isolationScore", a.isolationScore)
                        put("reason", a.reason)
                    })
                }
                put("anomalies", anomArr)
            })
        }

        f.hmmRegime?.let { hmm ->
            put("hmmRegime", JSONObject().apply {
                put("regime", hmm.regime.name)
                putSafeDouble("bullishPosterior", hmm.bullishPosterior)
                putSafeDouble("bearishPosterior", hmm.bearishPosterior)
                putSafeDouble("sidewaysPosterior", hmm.sidewaysPosterior)
                putSafeDouble("highVolatilityPosterior", hmm.highVolatilityPosterior)
                put("persistenceConfidencePct", hmm.persistenceConfidencePct)
                hmm.newsSentimentScore?.let { putSafeDouble("newsSentimentScore", it) }
            })
        }

        f.banditArm?.let { ba ->
            put("banditArm", JSONObject().apply {
                put("recommendedArm", ba.recommendedArm.name)
                put("activeCandleArm", ba.activeCandleArm.name)
                putSafeDouble("ucbScore", ba.ucbScore)
                put("winRatePct", ba.winRatePct)
                put("trials", ba.trials)
            })
        }

        f.riskSizing?.let { rs ->
            put("riskSizing", JSONObject().apply {
                putSafeDouble("fullKellyFraction", rs.fullKellyFraction)
                putSafeDouble("fractionalKellyFraction", rs.fractionalKellyFraction)
                putSafeDouble("volatilityTargetFraction", rs.volatilityTargetFraction)
                putSafeDouble("recommendedPositionPct", rs.recommendedPositionPct)
                putSafeDouble("payoffRatioB", rs.payoffRatioB)
                putSafeDouble("realizedAnnualVolPct", rs.realizedAnnualVolPct)
                putSafeDouble("atrStopLossPrice", rs.atrStopLossPrice)
                put("riskReducedByAlert", rs.riskReducedByAlert)
            })
        }

        val attrArr = JSONArray()
        f.featureAttributions.forEach { fa ->
            attrArr.put(JSONObject().apply {
                put("key", fa.key)
                put("labelId", fa.labelId)
                put("labelEn", fa.labelEn)
                putSafeDouble("signedImpactPts", fa.signedImpactPts)
                put("featureValueLabel", fa.featureValueLabel)
            })
        }
        put("featureAttributions", attrArr)

        f.driftReport?.let { dr ->
            put("driftReport", JSONObject().apply {
                put("isDriftDetected", dr.isDriftDetected)
                put("recentAccuracyPct", dr.recentAccuracyPct)
                put("baselineAccuracyPct", dr.baselineAccuracyPct)
                put("accuracyDeltaPct", dr.accuracyDeltaPct)
                putSafeDouble("hoeffdingBoundPct", dr.hoeffdingBoundPct)
                put("evaluatedSamples", dr.evaluatedSamples)
            })
        }

        f.trapAlert?.let { ta ->
            put("trapAlert", JSONObject().apply {
                put("isTrapWarning", ta.isTrapWarning)
                put("maxSimilarityPct", ta.maxSimilarityPct)
                put("matchedPatternLabel", ta.matchedPatternLabel)
                putSafeDouble("historicalFailReturnPct", ta.historicalFailReturnPct)
                put("trapCasesTracked", ta.trapCasesTracked)
                put("adviceId", ta.adviceId)
                put("adviceEn", ta.adviceEn)
            })
        }

        f.walkForwardStats?.let { wf ->
            put("walkForwardStats", JSONObject().apply {
                put("evaluatedBars", wf.evaluatedBars)
                put("directionalAccuracyPct", wf.directionalAccuracyPct)
                putSafeDouble("brierScore", wf.brierScore)
                put("rawBullProbabilityPct", wf.rawBullProbabilityPct)
                put("calibratedBullProbabilityPct", wf.calibratedBullProbabilityPct)
            })
        }

        f.timeSeriesEnsemble?.let { ts ->
            put("timeSeriesEnsemble", JSONObject().apply {
                putSafeDouble("arimaNextClose", ts.arimaNextClose)
                put("arimaBullProbPct", ts.arimaBullProbPct)
                putSafeDouble("prophetNextClose", ts.prophetNextClose)
                put("prophetBullProbPct", ts.prophetBullProbPct)
                putSafeDouble("linearNextClose", ts.linearNextClose)
                putSafeDouble("polynomialNextClose", ts.polynomialNextClose)
                put("regressionBullProbPct", ts.regressionBullProbPct)
                putSafeDouble("lstmNextClose", ts.lstmNextClose)
                put("lstmBullProbPct", ts.lstmBullProbPct)
                putSafeDouble("transformerNextClose", ts.transformerNextClose)
                put("transformerBullProbPct", ts.transformerBullProbPct)
                putSafeDouble("ensembleBullProb", ts.ensembleBullProb)
                put("summaryId", ts.summaryId)
                put("summaryEn", ts.summaryEn)
                val stepArr = JSONArray()
                ts.ensembleStepCloses.forEach { stepArr.put(safeDouble(it)) }
                put("ensembleStepCloses", stepArr)
            })
        }
    }

    private fun decodeForecast(o: JSONObject): CandlestickForwardForecast {
        val ghosts = mutableListOf<ProjectedGhostCandle>()
        o.optJSONArray("ghostCandles")?.let { arr ->
            for (idx in 0 until arr.length()) {
                val g = arr.optJSONObject(idx) ?: continue
                ghosts.add(
                    ProjectedGhostCandle(
                        stepIndex = g.optInt("stepIndex", idx + 1),
                        open = g.optSafeDouble("open"),
                        high = g.optSafeDouble("high"),
                        low = g.optSafeDouble("low"),
                        close = g.optSafeDouble("close"),
                        upperBound = g.optSafeDouble("upperBound"),
                        lowerBound = g.optSafeDouble("lowerBound"),
                        bullProbabilityPct = g.optInt("bullProbabilityPct", 50)
                    )
                )
            }
        }

        val dataGuard = o.optJSONObject("dataGuard")?.let { dg ->
            val anomalies = mutableListOf<AnomalyTickFlag>()
            dg.optJSONArray("anomalies")?.let { arr ->
                for (idx in 0 until arr.length()) {
                    val a = arr.optJSONObject(idx) ?: continue
                    anomalies.add(
                        AnomalyTickFlag(
                            index = a.optInt("index"),
                            label = a.optString("label", ""),
                            modifiedZScore = a.optSafeDouble("modifiedZScore"),
                            isolationScore = a.optSafeDouble("isolationScore"),
                            reason = a.optString("reason", "")
                        )
                    )
                }
            }
            DataGuardReport(
                inputCount = dg.optInt("inputCount"),
                validCount = dg.optInt("validCount"),
                droppedInvalidCount = dg.optInt("droppedInvalidCount"),
                repairedOhlcInvariantsCount = dg.optInt("repairedOhlcInvariantsCount"),
                anomalyTickCount = dg.optInt("anomalyTickCount"),
                anomalies = anomalies,
                isDataHealthy = dg.optBoolean("isDataHealthy", true)
            )
        }

        val hmmRegime = o.optJSONObject("hmmRegime")?.let { hmm ->
            HmmRegimeReport(
                regime = runCatching { HmmMarketRegime.valueOf(hmm.optString("regime")) }
                    .getOrDefault(HmmMarketRegime.SIDEWAYS),
                bullishPosterior = hmm.optSafeDouble("bullishPosterior"),
                bearishPosterior = hmm.optSafeDouble("bearishPosterior"),
                sidewaysPosterior = hmm.optSafeDouble("sidewaysPosterior"),
                highVolatilityPosterior = hmm.optSafeDouble("highVolatilityPosterior"),
                persistenceConfidencePct = hmm.optInt("persistenceConfidencePct", 50),
                newsSentimentScore = if (hmm.has("newsSentimentScore") && !hmm.isNull("newsSentimentScore")) {
                    hmm.optSafeDouble("newsSentimentScore")
                } else null
            )
        }

        val banditArm = o.optJSONObject("banditArm")?.let { ba ->
            BanditStrategyArmReport(
                recommendedArm = runCatching { BanditStrategyArm.valueOf(ba.optString("recommendedArm")) }
                    .getOrDefault(BanditStrategyArm.TREND_CONTINUATION),
                activeCandleArm = runCatching { BanditStrategyArm.valueOf(ba.optString("activeCandleArm")) }
                    .getOrDefault(BanditStrategyArm.TREND_CONTINUATION),
                ucbScore = ba.optSafeDouble("ucbScore"),
                winRatePct = ba.optInt("winRatePct", 50),
                trials = ba.optInt("trials", 0)
            )
        }

        val riskSizing = o.optJSONObject("riskSizing")?.let { rs ->
            KellyVolatilitySizing(
                fullKellyFraction = rs.optSafeDouble("fullKellyFraction"),
                fractionalKellyFraction = rs.optSafeDouble("fractionalKellyFraction"),
                volatilityTargetFraction = rs.optSafeDouble("volatilityTargetFraction"),
                recommendedPositionPct = rs.optSafeDouble("recommendedPositionPct"),
                payoffRatioB = rs.optSafeDouble("payoffRatioB"),
                realizedAnnualVolPct = rs.optSafeDouble("realizedAnnualVolPct"),
                atrStopLossPrice = rs.optSafeDouble("atrStopLossPrice"),
                riskReducedByAlert = rs.optBoolean("riskReducedByAlert", false)
            )
        }

        val attributions = mutableListOf<FeatureAttributionItem>()
        o.optJSONArray("featureAttributions")?.let { arr ->
            for (idx in 0 until arr.length()) {
                val fa = arr.optJSONObject(idx) ?: continue
                attributions.add(
                    FeatureAttributionItem(
                        key = fa.optString("key", ""),
                        labelId = fa.optString("labelId", ""),
                        labelEn = fa.optString("labelEn", ""),
                        signedImpactPts = fa.optSafeDouble("signedImpactPts"),
                        featureValueLabel = fa.optString("featureValueLabel", "")
                    )
                )
            }
        }

        val driftReport = o.optJSONObject("driftReport")?.let { dr ->
            AdwinDriftReport(
                isDriftDetected = dr.optBoolean("isDriftDetected", false),
                recentAccuracyPct = dr.optInt("recentAccuracyPct", 50),
                baselineAccuracyPct = dr.optInt("baselineAccuracyPct", 50),
                accuracyDeltaPct = dr.optInt("accuracyDeltaPct", 0),
                hoeffdingBoundPct = dr.optSafeDouble("hoeffdingBoundPct"),
                evaluatedSamples = dr.optInt("evaluatedSamples", 0)
            )
        }

        val trapAlert = o.optJSONObject("trapAlert")?.let { ta ->
            HistoricalTrapAlert(
                isTrapWarning = ta.optBoolean("isTrapWarning", false),
                maxSimilarityPct = ta.optInt("maxSimilarityPct", 0),
                matchedPatternLabel = ta.optString("matchedPatternLabel", ""),
                historicalFailReturnPct = ta.optSafeDouble("historicalFailReturnPct"),
                trapCasesTracked = ta.optInt("trapCasesTracked", 0),
                adviceId = ta.optString("adviceId", ""),
                adviceEn = ta.optString("adviceEn", "")
            )
        }

        val walkForwardStats = o.optJSONObject("walkForwardStats")?.let { wf ->
            WalkForwardValidationStats(
                evaluatedBars = wf.optInt("evaluatedBars", 0),
                directionalAccuracyPct = wf.optInt("directionalAccuracyPct", 50),
                brierScore = wf.optSafeDouble("brierScore", 0.25),
                rawBullProbabilityPct = wf.optInt("rawBullProbabilityPct", 50),
                calibratedBullProbabilityPct = wf.optInt("calibratedBullProbabilityPct", 50)
            )
        }

        val timeSeriesEnsemble = o.optJSONObject("timeSeriesEnsemble")?.let { ts ->
            val stepsArr = ts.optJSONArray("ensembleStepCloses")
            val stepCloses = if (stepsArr != null) {
                DoubleArray(stepsArr.length()) { idx ->
                    val v = stepsArr.optDouble(idx, 0.0)
                    if (v.isFinite()) v else 0.0
                }
            } else DoubleArray(0)
            TimeSeriesEnsembleSummary(
                arimaNextClose = ts.optSafeDouble("arimaNextClose"),
                arimaBullProbPct = ts.optInt("arimaBullProbPct", 50),
                prophetNextClose = ts.optSafeDouble("prophetNextClose"),
                prophetBullProbPct = ts.optInt("prophetBullProbPct", 50),
                linearNextClose = ts.optSafeDouble("linearNextClose"),
                polynomialNextClose = ts.optSafeDouble("polynomialNextClose"),
                regressionBullProbPct = ts.optInt("regressionBullProbPct", 50),
                lstmNextClose = ts.optSafeDouble("lstmNextClose"),
                lstmBullProbPct = ts.optInt("lstmBullProbPct", 50),
                transformerNextClose = ts.optSafeDouble("transformerNextClose"),
                transformerBullProbPct = ts.optInt("transformerBullProbPct", 50),
                ensembleStepCloses = stepCloses,
                ensembleBullProb = ts.optSafeDouble("ensembleBullProb", 0.5),
                summaryId = ts.optString("summaryId", ""),
                summaryEn = ts.optString("summaryEn", "")
            )
        }

        return CandlestickForwardForecast(
            direction = runCatching {
                CandlestickForecastDirection.valueOf(o.optString("direction"))
            }.getOrDefault(CandlestickForecastDirection.CONSOLIDATION),
            bullishProbabilityPct = o.optInt("bullishProbabilityPct", 50),
            bearishProbabilityPct = o.optInt("bearishProbabilityPct", 50),
            expectedPatternTitle = o.optString("expectedPatternTitle", ""),
            scenarioHeadline = o.optString("scenarioHeadline", ""),
            reasoning = o.optString("reasoning", ""),
            confirmTriggerPrice = o.optSafeDouble("confirmTriggerPrice"),
            invalidationPrice = o.optSafeDouble("invalidationPrice"),
            projectedLow = o.optSafeDouble("projectedLow"),
            projectedHigh = o.optSafeDouble("projectedHigh"),
            closeLocationValue = o.optSafeDouble("closeLocationValue"),
            isLiveBarNote = o.optString("isLiveBarNote", ""),
            ghostCandles = ghosts,
            dataGuard = dataGuard,
            hmmRegime = hmmRegime,
            banditArm = banditArm,
            riskSizing = riskSizing,
            featureAttributions = attributions,
            driftReport = driftReport,
            trapAlert = trapAlert,
            walkForwardStats = walkForwardStats,
            auditSummaryJson = o.optString("auditSummaryJson", ""),
            timeSeriesEnsemble = timeSeriesEnsemble
        )
    }

    private fun decodeStringList(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        val list = ArrayList<String>(arr.length())
        for (idx in 0 until arr.length()) {
            val s = arr.optString(idx, "")
            if (s.isNotEmpty()) list.add(s)
        }
        return list
    }
}
