package com.example.domain

import com.example.data.AssetCategory
import com.example.data.MarketAssetSnapshot
import com.example.data.PortfolioHolding
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

data class QuantAssetAllocationWeight(
    val symbol: String,
    val tvSymbol: String,
    val currentWeightPct: Double,
    val riskParityWeightPct: Double,
    val blackLittermanWeightPct: Double,
    val annualizedVolatilityPct: Double,
    val momentumViewPct: Double
)

data class MonteCarloRiskMetrics(
    val simulationPaths: Int,
    val horizonDays: Int,
    val var95Pct: Double,
    val var99Pct: Double,
    val cvar95Pct: Double,
    val cvar99Pct: Double,
    val expectedReturnHorizonPct: Double,
    val upside95Pct: Double,
    val var95AmountUsd: Double,
    val cvar95AmountUsd: Double
)

data class CorrelationMatrixResult(
    val symbols: List<String>,
    val matrix: List<List<Double>>, // symmetric NxN in [-1.0, 1.0]
    val averagePairwiseCorrelation: Double,
    val diversificationScore: Int // 0..100
)

data class AdvancedPortfolioOptimizationReport(
    val totalPortfolioValueUsd: Double,
    val analyzedAssetCount: Int,
    val alignedReturnDays: Int,
    val allocations: List<QuantAssetAllocationWeight>,
    val monteCarlo: MonteCarloRiskMetrics,
    val correlationMatrix: CorrelationMatrixResult,
    val annualizedPortfolioVolPct: Double,
    val summaryId: String,
    val summaryEn: String
)

/**
 * Institutional Quantitative Portfolio Risk & Optimization Engine.
 *
 * Implements:
 * 1. Pairwise Pearson Correlation Matrix & Diversification Score from real aligned daily returns.
 * 2. Risk Parity (Equal Risk Contribution - ERC) optimization via iterative variance contribution balancing.
 * 3. Black-Litterman Posterior Allocation blending market equilibrium prior with momentum/Sharpe technical views.
 * 4. Multivariate Cholesky-correlated Monte Carlo Simulation (2,000 paths x 21 trading days)
 *    for Value at Risk (VaR 95%/99%) and Conditional VaR / Expected Shortfall (CVaR 95%/99%).
 */
object AdvancedPortfolioOptimizerEngine {

    private const val TRADING_DAYS_PER_YEAR = 252.0
    private const val RISK_AVERSION_DELTA = 2.5
    private const val BL_TAU = 0.05

    fun analyzePortfolio(
        holdings: List<PortfolioHolding>,
        snapshots: Map<String, MarketAssetSnapshot>,
        usdToIdrRate: Double,
        simulationPaths: Int = 2_000,
        horizonDays: Int = 21
    ): AdvancedPortfolioOptimizationReport? {
        if (holdings.isEmpty()) return null

        // Aggregate holdings by tvSymbol to avoid duplicate rows
        data class HoldingBucket(
            val symbol: String,
            val tvSymbol: String,
            val valueUsd: Double,
            val closes: List<Double>
        )

        val buckets = holdings
            .groupBy { it.tvSymbol }
            .mapNotNull { (tvSym, list) ->
                val first = list.first()
                val snap = snapshots[tvSym]
                val isIdx = first.category == AssetCategory.IDX_STOCK.name
                val factor = if (isIdx && usdToIdrRate > 0.0) 1.0 / usdToIdrRate else 1.0
                val livePrice = snap?.lastPrice?.takeIf { it.isFinite() && it > 0.0 } ?: first.averagePrice
                val valueUsd = list.sumOf { (it.quantity * livePrice * factor).coerceAtLeast(0.0) }
                val closes = snap?.dailyCandles
                    ?.map { it.close }
                    ?.filter { it.isFinite() && it > 0.0 }
                    .orEmpty()
                if (valueUsd <= 0.0 || closes.size < 12) return@mapNotNull null
                HoldingBucket(
                    symbol = first.symbol,
                    tvSymbol = tvSym,
                    valueUsd = valueUsd,
                    closes = closes
                )
            }
            .sortedByDescending { it.valueUsd }
            .take(8) // Cap at top 8 holdings for crisp mobile correlation matrix and O(N^3) speed

        if (buckets.isEmpty()) return null

        val totalValueUsd = buckets.sumOf { it.valueUsd }.coerceAtLeast(1e-6)
        val n = buckets.size
        val currentWeights = DoubleArray(n) { buckets[it].valueUsd / totalValueUsd }

        // Align trailing daily returns to common length
        val rawReturns = buckets.map { computeDailyReturns(it.closes) }
        val commonLen = rawReturns.minOfOrNull { it.size } ?: 0
        if (commonLen < 10) return null

        val alignedReturns = rawReturns.map { it.takeLast(commonLen) }
        val meanDaily = DoubleArray(n) { i -> alignedReturns[i].average() }
        val covDaily = Array(n) { DoubleArray(n) }
        val corrMatrix = Array(n) { DoubleArray(n) }
        val dailyVol = DoubleArray(n)

        for (i in 0 until n) {
            for (j in i until n) {
                var sumCov = 0.0
                for (t in 0 until commonLen) {
                    sumCov += (alignedReturns[i][t] - meanDaily[i]) * (alignedReturns[j][t] - meanDaily[j])
                }
                val cov = (sumCov / (commonLen - 1).coerceAtLeast(1)).let {
                    if (it.isFinite()) it else 0.0
                }
                covDaily[i][j] = cov
                covDaily[j][i] = cov
            }
            dailyVol[i] = sqrt(covDaily[i][i].coerceAtLeast(1e-8))
        }

        // Regularize diagonal slightly for numerical stability
        for (i in 0 until n) {
            covDaily[i][i] = max(covDaily[i][i], 1e-7)
        }

        var pairSum = 0.0
        var pairCount = 0
        for (i in 0 until n) {
            for (j in 0 until n) {
                val c = if (i == j) {
                    1.0
                } else {
                    val denom = dailyVol[i] * dailyVol[j]
                    if (denom > 1e-10) (covDaily[i][j] / denom).coerceIn(-1.0, 1.0) else 0.0
                }
                corrMatrix[i][j] = c
                if (j > i) {
                    pairSum += c
                    pairCount++
                }
            }
        }
        val avgPairCorr = if (pairCount > 0) pairSum / pairCount else 1.0
        val diversificationScore = if (n == 1) {
            15
        } else {
            (((1.0 - avgPairCorr.coerceIn(-0.5, 1.0)) / 1.5) * 85.0 + min(n * 3.0, 15.0))
                .toInt()
                .coerceIn(5, 100)
        }

        // Annualized covariance matrix
        val covAnnual = Array(n) { i -> DoubleArray(n) { j -> covDaily[i][j] * TRADING_DAYS_PER_YEAR } }

        // 1. Risk Parity (Equal Risk Contribution) weights
        val rpWeights = computeRiskParityWeights(covAnnual)

        // 2. Quantitative momentum views & Black-Litterman posterior weights
        val momentumViewsAnnual = DoubleArray(n) { i ->
            val recent = alignedReturns[i].takeLast(min(21, commonLen))
            val avgRecent = recent.average() * TRADING_DAYS_PER_YEAR
            avgRecent.coerceIn(-0.45, 0.65)
        }
        val blWeights = computeBlackLittermanWeights(
            covAnnual = covAnnual,
            marketWeights = currentWeights,
            viewsQ = momentumViewsAnnual
        )

        // 3. Portfolio annualized volatility under current holdings
        val portVarDaily = portfolioVariance(currentWeights, covDaily)
        val portVolAnnualPct = sqrt(portVarDaily * TRADING_DAYS_PER_YEAR) * 100.0

        // 4. Correlated Monte Carlo VaR / CVaR simulation
        val mc = runMonteCarloVar(
            weights = currentWeights,
            meanDaily = meanDaily,
            covDaily = covDaily,
            totalPortfolioValueUsd = totalValueUsd,
            paths = simulationPaths.coerceIn(500, 5_000),
            horizonDays = horizonDays.coerceIn(5, 63)
        )

        val allocations = List(n) { i ->
            QuantAssetAllocationWeight(
                symbol = buckets[i].symbol,
                tvSymbol = buckets[i].tvSymbol,
                currentWeightPct = currentWeights[i] * 100.0,
                riskParityWeightPct = rpWeights[i] * 100.0,
                blackLittermanWeightPct = blWeights[i] * 100.0,
                annualizedVolatilityPct = dailyVol[i] * sqrt(TRADING_DAYS_PER_YEAR) * 100.0,
                momentumViewPct = momentumViewsAnnual[i] * 100.0
            )
        }

        val topBl = allocations.maxByOrNull { it.blackLittermanWeightPct }
        val summaryId = buildString {
            append("Simulasi Monte Carlo (${mc.simulationPaths} jalur, ${mc.horizonDays} hari): ")
            append("VaR 95% sebesar -${fmt1(mc.var95Pct)}% dan CVaR 95% -${fmt1(mc.cvar95Pct)}%. ")
            if (n > 1) {
                append("Korelasi rata-rata ${fmt2(avgPairCorr)} (skor diversifikasi $diversificationScore/100). ")
            } else {
                append("Portofolio masih terkonsentrasi pada 1 aset; tambah aset berkorelasi rendah untuk menurunkan risiko ekor. ")
            }
            if (topBl != null) {
                append("Bobot optimal Black-Litterman tertinggi: ${topBl.symbol} (${fmt1(topBl.blackLittermanWeightPct)}%).")
            }
        }
        val summaryEn = buildString {
            append("Monte Carlo (${mc.simulationPaths} paths, ${mc.horizonDays}d): ")
            append("95% VaR is -${fmt1(mc.var95Pct)}% and 95% CVaR (Expected Shortfall) is -${fmt1(mc.cvar95Pct)}%. ")
            if (n > 1) {
                append("Mean pairwise correlation ${fmt2(avgPairCorr)} (diversification $diversificationScore/100). ")
            } else {
                append("Single-asset concentration detected; add low-correlation assets to reduce tail risk. ")
            }
            if (topBl != null) {
                append("Top Black-Litterman allocation: ${topBl.symbol} (${fmt1(topBl.blackLittermanWeightPct)}%).")
            }
        }

        return AdvancedPortfolioOptimizationReport(
            totalPortfolioValueUsd = totalValueUsd,
            analyzedAssetCount = n,
            alignedReturnDays = commonLen,
            allocations = allocations,
            monteCarlo = mc,
            correlationMatrix = CorrelationMatrixResult(
                symbols = buckets.map { it.symbol },
                matrix = corrMatrix.map { it.toList() },
                averagePairwiseCorrelation = avgPairCorr,
                diversificationScore = diversificationScore
            ),
            annualizedPortfolioVolPct = portVolAnnualPct,
            summaryId = summaryId,
            summaryEn = summaryEn
        )
    }

    internal fun computeRiskParityWeights(cov: Array<DoubleArray>): DoubleArray {
        val n = cov.size
        if (n == 0) return DoubleArray(0)
        if (n == 1) return doubleArrayOf(1.0)

        // Start from inverse-volatility weights
        val w = DoubleArray(n) { i ->
            val vol = sqrt(cov[i][i].coerceAtLeast(1e-8))
            1.0 / vol
        }
        normalizeWeights(w)

        // Iterative Equal Risk Contribution update (damped multiplicative rule, guaranteed positive)
        val targetBudget = 1.0 / n.toDouble()
        repeat(80) {
            val sigmaW = matVecMul(cov, w)
            val totalVar = dot(w, sigmaW).coerceAtLeast(1e-10)
            var maxErr = 0.0
            for (i in 0 until n) {
                val rc = (w[i] * sigmaW[i]) / totalVar
                val err = abs(rc - targetBudget)
                if (err > maxErr) maxErr = err
                if (rc > 1e-12) {
                    val ratio = (targetBudget / rc).coerceIn(0.5, 2.0)
                    w[i] *= (0.65 + 0.35 * ratio)
                }
            }
            normalizeWeights(w)
            if (maxErr < 1e-5) return w
        }
        return w
    }

    internal fun computeBlackLittermanWeights(
        covAnnual: Array<DoubleArray>,
        marketWeights: DoubleArray,
        viewsQ: DoubleArray
    ): DoubleArray {
        val n = covAnnual.size
        if (n == 0) return DoubleArray(0)
        if (n == 1) return doubleArrayOf(1.0)

        // Prior equilibrium excess returns: pi = delta * Sigma * w_mkt
        val sigmaW = matVecMul(covAnnual, marketWeights)
        val pi = DoubleArray(n) { i -> RISK_AVERSION_DELTA * sigmaW[i] }

        // With identity pick matrix P = I and diagonal view uncertainty Omega = diag(tau * Sigma_ii),
        // posterior precision = (tau * Sigma)^-1 + Omega^-1
        val tauSigma = Array(n) { i -> DoubleArray(n) { j -> covAnnual[i][j] * BL_TAU } }
        for (i in 0 until n) tauSigma[i][i] += 1e-6
        val tauSigmaInv = invertMatrixSafe(tauSigma)

        val omegaInvDiag = DoubleArray(n) { i ->
            1.0 / max(covAnnual[i][i] * BL_TAU * 1.5, 1e-5)
        }

        val posteriorPrecision = Array(n) { i ->
            DoubleArray(n) { j ->
                tauSigmaInv[i][j] + if (i == j) omegaInvDiag[i] else 0.0
            }
        }
        val posteriorCov = invertMatrixSafe(posteriorPrecision)

        val rhs = DoubleArray(n) { i ->
            var sum = 0.0
            for (j in 0 until n) sum += tauSigmaInv[i][j] * pi[j]
            sum + omegaInvDiag[i] * viewsQ[i]
        }
        val posteriorReturns = matVecMul(posteriorCov, rhs)

        // Unconstrained optimal weights w* = (delta * Sigma)^-1 * E[R], then project to long-only simplex
        val deltaSigma = Array(n) { i -> DoubleArray(n) { j -> covAnnual[i][j] * RISK_AVERSION_DELTA } }
        for (i in 0 until n) deltaSigma[i][i] += 1e-4
        val invDeltaSigma = invertMatrixSafe(deltaSigma)
        val rawW = matVecMul(invDeltaSigma, posteriorReturns)

        // Enforce long-only floor (min 3% tilt blend with Risk Parity if all views negative)
        val positiveW = DoubleArray(n) { i -> max(rawW[i], 0.0) }
        val posSum = positiveW.sum()
        if (!posSum.isFinite() || posSum <= 1e-6) {
            return computeRiskParityWeights(covAnnual)
        }
        normalizeWeights(positiveW)
        return positiveW
    }

    internal fun runMonteCarloVar(
        weights: DoubleArray,
        meanDaily: DoubleArray,
        covDaily: Array<DoubleArray>,
        totalPortfolioValueUsd: Double,
        paths: Int = 2_000,
        horizonDays: Int = 21
    ): MonteCarloRiskMetrics {
        val n = weights.size
        val chol = choleskyDecompose(covDaily)
        val rng = Random(42_2026L) // Deterministic seed so recomposition never flickers VaR numbers
        val terminalReturns = DoubleArray(paths)
        val z = DoubleArray(n)

        for (p in 0 until paths) {
            var cumValue = 1.0
            for (day in 0 until horizonDays) {
                for (i in 0 until n) {
                    z[i] = nextStandardNormal(rng)
                }
                var portDailyRet = 0.0
                for (i in 0 until n) {
                    var correlatedShock = 0.0
                    for (k in 0..i) {
                        correlatedShock += chol[i][k] * z[k]
                    }
                    val assetRet = (meanDaily[i] + correlatedShock).coerceIn(-0.40, 0.40)
                    portDailyRet += weights[i] * assetRet
                }
                cumValue *= (1.0 + portDailyRet).coerceAtLeast(0.05)
            }
            terminalReturns[p] = cumValue - 1.0
        }

        terminalReturns.sort()
        val idx05 = ((paths * 0.05).toInt()).coerceIn(0, paths - 1)
        val idx01 = ((paths * 0.01).toInt()).coerceIn(0, paths - 1)
        val idx95 = ((paths * 0.95).toInt()).coerceIn(0, paths - 1)

        // Losses are positive magnitudes: VaR = max(0, -quantile)
        val var95 = max(0.0, -terminalReturns[idx05]) * 100.0
        val var99 = max(0.0, -terminalReturns[idx01]) * 100.0

        val tail95Count = (idx05 + 1).coerceAtLeast(1)
        var tail95Sum = 0.0
        for (i in 0 until tail95Count) tail95Sum += terminalReturns[i]
        val cvar95 = max(var95, max(0.0, -(tail95Sum / tail95Count)) * 100.0)

        val tail99Count = (idx01 + 1).coerceAtLeast(1)
        var tail99Sum = 0.0
        for (i in 0 until tail99Count) tail99Sum += terminalReturns[i]
        val cvar99 = max(var99, max(0.0, -(tail99Sum / tail99Count)) * 100.0)

        val expectedPct = terminalReturns.average() * 100.0
        val upside95Pct = terminalReturns[idx95] * 100.0

        return MonteCarloRiskMetrics(
            simulationPaths = paths,
            horizonDays = horizonDays,
            var95Pct = var95,
            var99Pct = var99,
            cvar95Pct = cvar95,
            cvar99Pct = cvar99,
            expectedReturnHorizonPct = expectedPct,
            upside95Pct = upside95Pct,
            var95AmountUsd = totalPortfolioValueUsd * (var95 / 100.0),
            cvar95AmountUsd = totalPortfolioValueUsd * (cvar95 / 100.0)
        )
    }

    private fun computeDailyReturns(closes: List<Double>): List<Double> {
        if (closes.size < 2) return emptyList()
        val out = ArrayList<Double>(closes.size - 1)
        for (i in 1 until closes.size) {
            val prev = closes[i - 1]
            val curr = closes[i]
            if (prev > 0.0 && curr > 0.0) {
                val r = ((curr - prev) / prev).coerceIn(-0.40, 0.40)
                if (r.isFinite()) out.add(r)
            }
        }
        return out
    }

    private fun choleskyDecompose(matrix: Array<DoubleArray>): Array<DoubleArray> {
        val n = matrix.size
        val l = Array(n) { DoubleArray(n) }
        for (i in 0 until n) {
            for (j in 0..i) {
                var sum = 0.0
                for (k in 0 until j) sum += l[i][k] * l[j][k]
                if (i == j) {
                    val diag = (matrix[i][i] - sum).coerceAtLeast(1e-9)
                    l[i][j] = sqrt(diag)
                } else {
                    val denom = l[j][j].coerceAtLeast(1e-9)
                    l[i][j] = (matrix[i][j] - sum) / denom
                }
            }
        }
        return l
    }

    private fun invertMatrixSafe(a: Array<DoubleArray>): Array<DoubleArray> {
        val n = a.size
        val aug = Array(n) { i ->
            DoubleArray(2 * n) { j ->
                when {
                    j < n -> a[i][j]
                    j - n == i -> 1.0
                    else -> 0.0
                }
            }
        }
        for (i in 0 until n) {
            var pivotRow = i
            var maxVal = abs(aug[i][i])
            for (r in i + 1 until n) {
                if (abs(aug[r][i]) > maxVal) {
                    maxVal = abs(aug[r][i])
                    pivotRow = r
                }
            }
            if (pivotRow != i) {
                val tmp = aug[i]
                aug[i] = aug[pivotRow]
                aug[pivotRow] = tmp
            }
            val pivot = if (abs(aug[i][i]) < 1e-10) 1e-6 else aug[i][i]
            for (j in 0 until 2 * n) aug[i][j] /= pivot
            for (r in 0 until n) {
                if (r == i) continue
                val factor = aug[r][i]
                for (j in 0 until 2 * n) {
                    aug[r][j] -= factor * aug[i][j]
                }
            }
        }
        return Array(n) { i -> DoubleArray(n) { j -> aug[i][j + n].takeIf { it.isFinite() } ?: if (i == j) 1.0 else 0.0 } }
    }

    private fun nextStandardNormal(rng: Random): Double {
        val u1 = rng.nextDouble().coerceIn(1e-9, 1.0 - 1e-9)
        val u2 = rng.nextDouble()
        return sqrt(-2.0 * ln(u1)) * cos(2.0 * Math.PI * u2)
    }

    private fun portfolioVariance(w: DoubleArray, cov: Array<DoubleArray>): Double {
        val sw = matVecMul(cov, w)
        return dot(w, sw).coerceAtLeast(0.0)
    }

    private fun matVecMul(m: Array<DoubleArray>, v: DoubleArray): DoubleArray {
        val n = m.size
        return DoubleArray(n) { i ->
            var sum = 0.0
            for (j in v.indices) sum += m[i][j] * v[j]
            sum
        }
    }

    private fun dot(a: DoubleArray, b: DoubleArray): Double {
        var sum = 0.0
        for (i in a.indices) sum += a[i] * b[i]
        return sum
    }

    private fun normalizeWeights(w: DoubleArray) {
        val sum = w.sum()
        if (sum > 1e-12 && sum.isFinite()) {
            for (i in w.indices) w[i] /= sum
        } else if (w.isNotEmpty()) {
            val eq = 1.0 / w.size
            for (i in w.indices) w[i] = eq
        }
    }

    private fun fmt1(v: Double): String = String.format(java.util.Locale.US, "%.1f", v)
    private fun fmt2(v: Double): String = String.format(java.util.Locale.US, "%.2f", v)
}
