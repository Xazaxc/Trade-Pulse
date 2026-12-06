package com.example.domain

import com.example.util.AppLanguage

enum class AiProcessingTaskKind {
    MARKET_SENTIMENT, ASSET_SYNTHESIS, LIVE_RESEARCH, PORTFOLIO_REBALANCE, TECHNICAL_CALCULATION
}

data class AiProcessingStepItem(
    val id: String,
    val shortLabel: String,
    val title: String,
    val dataSource: String,
    val calculation: String
)

data class AiProcessingProgress(
    val taskKind: AiProcessingTaskKind,
    val currentStepIndex: Int,
    val totalSteps: Int,
    val currentAction: String,
    val dataSourceLabel: String,
    val calculationDetail: String,
    val activeEngineLabel: String,
    val steps: List<AiProcessingStepItem> = emptyList(),
    val startedAtMillis: Long = System.currentTimeMillis()
) {
    val progressFraction: Float
        get() {
            if (totalSteps <= 0) return 0.25f
            return ((currentStepIndex.coerceIn(0, totalSteps - 1) + 0.65f) / totalSteps).coerceIn(0.18f, 0.94f)
        }
}

object AiProcessingTemplates {
    fun assetSynthesisSteps(symbol: String, language: AppLanguage): List<AiProcessingStepItem> {
        val sym = symbol.ifBlank { if (language == AppLanguage.ID) "Aset" else "Asset" }
        return if (language == AppLanguage.ID) {
            listOf(
                AiProcessingStepItem("collect", "Verifikasi", "Verifikasi Harga Live, PageRank Berita & Filter Kalman $sym", "DataGuard, PageRank & Kalman", "Saringan bad-tick, bobot berita & harga terkalibrasi"),
                AiProcessingStepItem("quant", "Nilai Wajar", "Menghitung Nilai Wajar OU, Volatilitas GARCH & Arus Dana $sym", "Analisis Kuantitatif Adaptif", "Estimasi nilai wajar, arus dana & pita harga aman"),
                AiProcessingStepItem("macro", "Kalibrasi", "Mengevaluasi Efek Pasar Global, FOMC & Sinyal Adaptif", "Contagion, BOCPD & Kalibrasi Sinyal", "Deteksi efek domino global & penyesuaian bobot sinyal"),
                AiProcessingStepItem("finalize", "Sintesis", "Menyusun Ringkasan & Konsensus Kuantitatif", "Hybrid Smart-Gate + Konsensus", "Menyatukan sinyal menjadi jawaban terstruktur yang mudah dibaca")
            )
        } else {
            listOf(
                AiProcessingStepItem("collect", "Verify", "Live Price Guard, PageRank News & Kalman Filter for $sym", "DataGuard, PageRank & Kalman", "Outlier guard, news ranking & noise-cancelled price"),
                AiProcessingStepItem("quant", "Fair Value", "Computing OU Fair Value, GARCH & Order Flow for $sym", "Adaptive Quantitative Engine", "Fair value equilibrium, smart-money flow & 90% Conformal band"),
                AiProcessingStepItem("macro", "Calibrate", "Evaluating Global Spillover, Fed FOMC & Adaptive Signals", "Contagion, BOCPD & Signal Calibration", "Cross-market spillover & adaptive signal weighting"),
                AiProcessingStepItem("finalize", "Synthesis", "Finalizing Quantitative Consensus Summary", "Hybrid Smart-Gate + Consensus", "Consolidating signals into a clear, readable answer")
            )
        }
    }

    fun liveResearchSteps(language: AppLanguage): List<AiProcessingStepItem> {
        return if (language == AppLanguage.ID) {
            listOf(
                AiProcessingStepItem("news", "Berita", "Memindai Google Search Grounding & berita pasar terkini", "Google Search + Google News RSS", "Ekstraksi katalis sebab-akibat, sentimen & fakta web terbaru"),
                AiProcessingStepItem("market", "Pasar", "Mengambil data live TradingView Scanner & Yahoo OHLCV", "TradingView Live & Yahoo Finance", "Sinkronisasi harga, PER/PBV/ROE, EMA, RSI & ATR"),
                AiProcessingStepItem("analyze", "Analisis", "Membedah sub-pertanyaan & konsensus algoritma 7-tahap", "Decomposer Pertanyaan • Kalman • HMM", "Pemisahan klausa tanya, kalkulasi modal/lot & probabilitas arah"),
                AiProcessingStepItem("draft", "Susun", "Menyusun jawaban kausal Google Search + Gemini 3.8 Flash", "Google Search + Gemini 3.8 Flash", "Merangkum bukti Google, angka kuantitatif & rencana eksekusi")
            )
        } else {
            listOf(
                AiProcessingStepItem("news", "News", "Querying Google Search Grounding & live market news", "Google Search + Google News RSS", "Causal catalyst extraction, web sentiment & fresh facts"),
                AiProcessingStepItem("market", "Market", "Reading live TradingView Scanner & Yahoo OHLCV quotes", "TradingView Live & Yahoo Finance", "Live price, PER/PBV/ROE, EMA, RSI, ATR & breadth alignment"),
                AiProcessingStepItem("analyze", "Analyze", "Decomposing sub-questions & 7-stage Quant consensus", "Question Decomposer • Kalman • HMM", "Multi-clause splitting, capital/lot math & directional odds"),
                AiProcessingStepItem("draft", "Draft", "Composing causal Google Search + Gemini 3.8 Flash analysis", "Google Search + Gemini 3.8 Flash", "Unifying Google evidence, verified quant numbers & action plan")
            )
        }
    }

    fun marketSentimentSteps(language: AppLanguage): List<AiProcessingStepItem> =
        assetSynthesisSteps("SPX/NDX/IHSG", language).take(3)

    fun portfolioRebalanceSteps(language: AppLanguage): List<AiProcessingStepItem> =
        assetSynthesisSteps(if (language == AppLanguage.ID) "Portofolio" else "Portfolio", language).take(3)

    fun technicalCalculationSteps(symbol: String, language: AppLanguage): List<AiProcessingStepItem> =
        assetSynthesisSteps(symbol, language).take(3)

    @JvmOverloads
    fun build(
        taskKind: AiProcessingTaskKind,
        steps: List<AiProcessingStepItem>,
        stepIndex: Int,
        activeEngineLabel: String,
        actionOverride: String? = null,
        dataSourceOverride: String? = null,
        calculationOverride: String? = null,
        startedAtMillis: Long = System.currentTimeMillis()
    ): AiProcessingProgress {
        val safeIdx = stepIndex.coerceIn(0, (steps.size - 1).coerceAtLeast(0))
        val active = steps.getOrNull(safeIdx)
        return AiProcessingProgress(
            taskKind = taskKind,
            currentStepIndex = safeIdx,
            totalSteps = steps.size.coerceAtLeast(1),
            currentAction = actionOverride ?: active?.title.orEmpty(),
            dataSourceLabel = dataSourceOverride ?: active?.dataSource.orEmpty(),
            calculationDetail = calculationOverride ?: active?.calculation.orEmpty(),
            activeEngineLabel = activeEngineLabel,
            steps = steps,
            startedAtMillis = startedAtMillis
        )
    }
}
