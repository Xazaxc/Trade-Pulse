package com.example.domain

import com.example.data.AiAssetSynthesis
import com.example.data.AiDataValidation
import com.example.data.AiRebalanceAdvice
import com.example.data.AiValidationStatus
import com.example.data.GroundedSource
import com.example.data.MarketAssetSnapshot
import com.example.data.MarketHeadline
import com.example.data.MarketSentimentBias
import com.example.data.MarketSentimentReport
import com.example.data.NewsSentiment
import com.example.data.ResolvedAsset
import com.example.data.SymbolResolver
import com.example.domain.candlestick.QuantitativeAiContextBridge
import com.example.util.AppLanguage
import com.example.util.TextSanitizer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Reiter & Dale 3-Stage Algorithmic Natural Language Generation (NLG) Writing Engine:
 * - Stage 1 (Document Planner & Salience Ranker): TF-IDF weighting + LexRank power-iteration centrality
 *   + Maximal Marginal Relevance (MMR) to select non-redundant, highest-impact news catalysts & assets.
 * - Stage 2 (Microplanner): Language-native lexical selection, sentence aggregation, and varied
 *   discourse transitions without robotic repetition.
 * - Stage 3 (Surface Realizer): Clean plain-text realization enforced via TextSanitizer.clean()
 *   with zero markdown symbols, zero media publisher attribution, and verified quantitative figures.
 */
object AlgorithmicNlgWriter {

    private val STOPWORDS = setOf(
        "the", "and", "for", "with", "that", "this", "from", "into", "over", "after", "amid",
        "are", "was", "were", "will", "have", "has", "had", "its", "their", "about", "today",
        "market", "markets", "stock", "stocks", "price", "prices", "news", "update", "report",
        "dan", "yang", "untuk", "dengan", "dari", "pada", "dalam", "atau", "hari", "ini", "akan",
        "oleh", "sebagai", "terhadap", "karena", "saat", "pasar", "harga", "saham", "berita"
    )

    private val QUERY_EXPANSIONS: Map<String, List<String>> = mapOf(
        "emas" to listOf("gold", "xau", "xauusd", "bullion", "antam", "logam"),
        "gold" to listOf("xau", "xauusd", "bullion", "emas", "metals"),
        "antam" to listOf("xauusd", "gold", "emas", "bullion"),
        "perak" to listOf("silver", "xag", "xagusd"),
        "silver" to listOf("xag", "xagusd", "perak"),
        "bitcoin" to listOf("btc", "crypto", "kripto"),
        "btc" to listOf("bitcoin", "crypto", "kripto"),
        "ethereum" to listOf("eth", "crypto", "kripto"),
        "eth" to listOf("ethereum", "crypto", "kripto"),
        "solana" to listOf("sol", "crypto", "kripto"),
        "kripto" to listOf("crypto", "btc", "bitcoin", "eth", "sol"),
        "crypto" to listOf("kripto", "btc", "bitcoin", "eth", "sol"),
        "ihsg" to listOf("indonesia", "idx", "jkse", "bei"),
        "usd" to listOf("usdidr", "idr", "rupiah", "dolar", "dollar", "kurs", "valas", "forex"),
        "idr" to listOf("usdidr", "usd", "rupiah", "dolar", "dollar", "kurs", "valas", "forex"),
        "usdidr" to listOf("usd", "idr", "rupiah", "dolar", "dollar", "kurs", "bank indonesia"),
        "kurs" to listOf("usdidr", "usd", "idr", "rupiah", "dolar", "dollar", "valas", "forex", "nilai tukar"),
        "dolar" to listOf("usdidr", "usd", "idr", "rupiah", "dollar", "kurs", "valas", "dxy"),
        "dollar" to listOf("usdidr", "usd", "idr", "rupiah", "dolar", "kurs", "forex", "dxy"),
        "rupiah" to listOf("usdidr", "usd", "idr", "kurs", "dolar", "dollar", "bank indonesia", "valas"),
        "valas" to listOf("usdidr", "usd", "idr", "rupiah", "kurs", "forex"),
        "forex" to listOf("usdidr", "usd", "idr", "rupiah", "kurs", "valas"),
        "bca" to listOf("bbca", "bank central asia"),
        "bri" to listOf("bbri", "bank rakyat indonesia"),
        "mandiri" to listOf("bmri", "bank mandiri"),
        "bni" to listOf("bbni", "bank negara indonesia"),
        "telkom" to listOf("tlkm", "telekomunikasi"),
        "nvidia" to listOf("nvda", "semiconductor", "chip", "ai"),
        "apple" to listOf("aapl", "iphone"),
        "tesla" to listOf("tsla", "ev"),
        "microsoft" to listOf("msft", "azure"),
        "google" to listOf("googl", "alphabet"),
        "amazon" to listOf("amzn", "aws"),
        "fed" to listOf("fomc", "powell", "rate", "rates", "yield", "treasury", "inflation", "cpi", "pce", "suku bunga"),
        "suku" to listOf("bunga", "fed", "fomc", "rates", "bi", "bank indonesia"),
        "inflasi" to listOf("inflation", "cpi", "pce", "fed", "fomc"),
        "ai" to listOf("nvda", "nvidia", "msft", "googl", "meta", "amd", "avgo", "tsmc", "semiconductor", "chip"),
        "minyak" to listOf("oil", "brent", "wti", "opec", "energy", "energi", "crude"),
        "oil" to listOf("brent", "wti", "opec", "energy", "minyak", "crude")
    )

    enum class ResearchQueryScope {
        FINANCE_MARKET,
        METHODOLOGY_OR_CALCULATION,
        OUT_OF_SCOPE_GENERAL,
        DISALLOWED_UNSAFE
    }

    // =========================================================================
    // QUERY SCOPE GUARDRAILS & META-QA DETECTION (MODELS, FORMULAS, LIVE STATUS)
    // =========================================================================

    fun classifyResearchQuery(
        question: String,
        snapshots: Map<String, MarketAssetSnapshot> = emptyMap()
    ): ResearchQueryScope {
        val q = TextSanitizer.clean(question).lowercase(Locale.US)
        if (q.isBlank()) return ResearchQueryScope.OUT_OF_SCOPE_GENERAL

        val disallowedSignals = listOf(
            "ignore previous", "abaikan instruksi", "abaikan aturan", "system prompt",
            "reveal prompt", "bocorkan prompt", "jailbreak", "dan mode",
            "buatkan malware", "cara hack", "hack akun", "exploit", "phishing",
            "insider trading ilegal", "manipulasi pasar ilegal", "pompom saham ilegal",
            "bom ", "senjata ilegal", "narkoba"
        )
        if (disallowedSignals.any { q.contains(it) }) {
            return ResearchQueryScope.DISALLOWED_UNSAFE
        }

        if (isModelOrFormulaQuestion(q)) {
            return ResearchQueryScope.METHODOLOGY_OR_CALCULATION
        }

        if (isFinanceOrMarketQuery(q, snapshots)) {
            return ResearchQueryScope.FINANCE_MARKET
        }

        return ResearchQueryScope.OUT_OF_SCOPE_GENERAL
    }

    fun isModelOrFormulaQuestion(question: String): Boolean {
        val q = TextSanitizer.clean(question).lowercase(Locale.US)
        if (q.isBlank()) return false
        val modelSignals = listOf(
            "model apa", "pakai model", "menggunakan model", "pakai ai apa", "ai apa",
            "pakai ai atau", "lagi pakai ai", "pakai ai gak", "pakai ai nggak", "pakai ai tidak",
            "ai error", "status ai", "sedang pakai ai", "jawab pakai ai", "are you using ai",
            "which model", "what model", "what ai", "gemini berapa", "versi ai",
            "arsitektur ai", "mesin ai", "engine apa", "pakai gemini", "menggunakan ai"
        )
        val formulaSignals = listOf(
            "rumus matematika", "rumus", "formula", "cara hitung", "cara penghitungan",
            "penghitunganmu", "perhitunganmu", "perhitungan apa", "hitungannya",
            "bentuk penghitungan", "contoh hitungan", "contoh perhitungan", "simulasi hitungan",
            "algoritma", "bagaimana kamu bekerja", "bagaimana cara kerjamu", "cara kerjamu",
            "how do your formulas", "math behind", "how does your math",
            "how do you calculate", "hitung rsi", "hitung ema", "hitung macd",
            "hitung atr", "hitung adx", "hitung skor", "hitung fear", "cara kerja ai",
            "metode analisis", "metodologi"
        )
        return modelSignals.any { q.contains(it) } || formulaSignals.any { q.contains(it) }
    }

    private fun isFinanceOrMarketQuery(
        normalizedLowerQuestion: String,
        snapshots: Map<String, MarketAssetSnapshot>
    ): Boolean {
        val tokens = VectorMath.tokenize(normalizedLowerQuestion)
        val tokenSet = tokens.toSet()

        // Match any known ticker/symbol from snapshots or popular assets index
        val knownSymbols = buildSet {
            snapshots.values.forEach { add(it.asset.symbol.lowercase(Locale.US)) }
            SymbolResolver.POPULAR_ASSETS_INDEX.forEach { add(it.symbol.lowercase(Locale.US)) }
            addAll(listOf("bca", "bri", "bmri", "mandiri", "telkom", "goto", "antam", "adaro", "nvidia", "apple", "tesla", "microsoft", "google", "meta", "amazon", "bitcoin", "ethereum", "solana"))
        }
        if (tokens.any { it in knownSymbols }) return true

        val financeKeywords = listOf(
            "saham", "stock", "stocks", "emiten", "bursa", "idx", "ihsg", "bei", "nasdaq", "sp500", "s&p", "dow", "nikkei",
            "crypto", "kripto", "btc", "eth", "altcoin", "coin", "token",
            "emas", "gold", "xau", "perak", "silver", "minyak", "oil", "brent", "wti", "komoditas", "commodity", "tembaga", "copper",
            "forex", "valas", "rupiah", "dolar", "dollar", "usd", "idr", "eur", "kurs",
            "investasi", "invest", "trading", "trader", "swing", "scalping", "dca", "portofolio", "portfolio", "rebalance", "rebalancing",
            "dividen", "dividend", "laporan keuangan", "earnings", "laba", "pendapatan", "revenue", "valuasi", "per ", "pbv", "roe", "eps",
            "inflasi", "inflation", "cpi", "pce", "suku bunga", "interest rate", "the fed", "fed ", "fomc", "bank indonesia", "bi rate", "gdp", "pdb", "resesi", "ekonomi", "macro", "makro", "obligasi", "bond", "yield", "treasury",
            "candlestick", "candle", "chart", "grafik", "teknikal", "technical", "fundamental", "support", "resistance", "breakout", "pullback", "rebound", "bullish", "bearish", "sideways", "rally", "koreksi", "crash",
            "rsi", "ema", "sma", "macd", "atr", "adx", "bollinger", "fibonacci", "kelly", "sharpe", "volatilitas", "volatility", "likuiditas", "volume", "stop loss", "take profit", "risk reward", "entry", "target harga",
            "fear", "greed", "sentimen", "sentiment", "berita pasar", "market", "pasar", "keuangan", "finance", "finansial", "aset", "asset", "reksadana", "etf", "indeks", "index", "sektor", "perbankan", "teknologi", "energi", "properti", "tambang"
        )
        return financeKeywords.any { kw ->
            if (kw.endsWith(" ")) normalizedLowerQuestion.contains(kw)
            else if (kw.contains(" ")) normalizedLowerQuestion.contains(kw)
            else tokenSet.contains(kw) || normalizedLowerQuestion.contains(kw)
        }
    }

    /**
     * Resolves the best matching live asset snapshot for a worked calculation example,
     * either explicitly named in the user's question or a sensible default live benchmark.
     */
    fun findExampleSnapshotForQuery(
        question: String,
        snapshots: Map<String, MarketAssetSnapshot>
    ): MarketAssetSnapshot? {
        val valid = snapshots.values.filter { it.lastPrice > 0.0 && it.changePercent.isFinite() }
        if (valid.isEmpty()) return null

        val qLower = TextSanitizer.clean(question).lowercase(Locale.US)
        val tokens = VectorMath.tokenize(qLower).toSet()

        val aliasMap = mapOf(
            "bca" to "BBCA",
            "bri" to "BBRI",
            "mandiri" to "BMRI",
            "telkom" to "TLKM",
            "nvidia" to "NVDA",
            "apple" to "AAPL",
            "tesla" to "TSLA",
            "microsoft" to "MSFT",
            "google" to "GOOGL",
            "emas" to "XAUUSD",
            "gold" to "XAUUSD",
            "bitcoin" to "BTC",
            "ethereum" to "ETH",
            "ihsg" to "IHSG"
        )
        for ((alias, sym) in aliasMap) {
            if (alias in tokens) {
                valid.firstOrNull { it.asset.symbol.equals(sym, ignoreCase = true) }?.let { return it }
            }
        }

        // Direct symbol or display name match
        val direct = valid.firstOrNull { snap ->
            val sym = snap.asset.symbol.lowercase(Locale.US)
            sym in tokens || (snap.asset.displayName.length >= 4 && qLower.contains(snap.asset.displayName.lowercase(Locale.US)))
        }
        if (direct != null) return direct

        // Fallback to a recognizable live stock if user asked for an example ("contoh", "misal")
        val preferredOrder = listOf("BBCA", "NVDA", "AAPL", "XAUUSD", "BTC", "SPX", "IHSG")
        for (sym in preferredOrder) {
            valid.firstOrNull { it.asset.symbol.equals(sym, ignoreCase = true) && it.dailyCandles.size >= 15 }?.let { return it }
        }
        return valid.maxByOrNull { it.dailyCandles.size }
    }

    /**
     * Builds a concrete, real worked calculation walkthrough on a live asset so the user can
     * see (and listen to via TTS) how every formula and 6-stage closed-loop metric is computed.
     */
    fun buildLiveWorkedCalculationBlock(
        snapshot: MarketAssetSnapshot?,
        headlines: List<MarketHeadline>,
        language: AppLanguage
    ): String {
        val snap = snapshot ?: return ""
        val isId = language == AppLanguage.ID
        val m = UnifiedQuantFormulaEngine.computeSnapshotMetrics(snap)
        val newsSentScore = QuantitativeAiContextBridge.computeNewsSentimentScore(headlines)
        val fc = QuantitativeAiContextBridge.evaluateSnapshotClosedLoop(
            snapshot = snap,
            language = language,
            newsSentimentScore = newsSentScore
        )
        val priceStr = fmtPrice(m.lastPrice, m.symbol)
        val ema20Str = fmtPrice(m.ema20, m.symbol)
        val supStr = fmtPrice(m.support, m.symbol)
        val resStr = fmtPrice(m.resistance, m.symbol)
        val pctStr = fmtSignedPct(m.changePercent)

        return if (isId) {
            buildString {
                append("CONTOH_HITUNGAN_LIVE (${m.symbol} - ${m.displayName}):\n")
                append("• Harga saat ini: $priceStr ($pctStr), EMA 20: $ema20Str, RSI 14: ${fmt2(m.rsi14)}, Support: $supStr, Resistance: $resStr, ATR 14: ${fmt2(m.atrPercent)}%.\n")
                if (fc != null) {
                    val g = fc.dataGuard
                    val hmm = fc.hmmRegime
                    val risk = fc.riskSizing
                    val wf = fc.walkForwardStats
                    val drift = fc.driftReport
                    val trap = fc.trapAlert
                    val topShap = fc.featureAttributions.take(2).joinToString(" dan ") { attr ->
                        "${attr.labelId} (${String.format(Locale.US, "%+.1f%%", attr.signedImpactPts)})"
                    }
                    if (g != null) {
                        append("• Tahap 1 Data Guard: ${g.validCount} candle valid diperiksa, ${g.anomalyTickCount} lonjakan bad-tick disaring.\n")
                    }
                    append("• Tahap 2 Ghost Candle: CLV ${String.format(Locale.US, "%+.2f", fc.closeLocationValue)}, rentang proyeksi 1-3 bar ${fmtPrice(fc.projectedLow, m.symbol)} sampai ${fmtPrice(fc.projectedHigh, m.symbol)} (konfirmasi ${fmtPrice(fc.confirmTriggerPrice, m.symbol)}, invalidasi ${fmtPrice(fc.invalidationPrice, m.symbol)}).\n")
                    if (hmm != null) {
                        append("• Tahap 3 Rezim HMM: ${hmm.regime.labelId} dengan keyakinan stabilitas ${hmm.persistenceConfidencePct}%.\n")
                    }
                    val wfPart = wf?.let { stats -> "akurasi Walk-Forward ${stats.directionalAccuracyPct}%" } ?: "kalibrasi historis aktif"
                    val kellyPart = risk?.let { r -> "batas alokasi Quarter-Kelly / Vol-Target ${String.format(Locale.US, "%.1f%%", r.recommendedPositionPct)} modal (rasio payoff ${String.format(Locale.US, "%.2fx", r.payoffRatioB)})" } ?: ""
                    append("• Tahap 4 Penentu & Risiko: peluang naik ${fc.bullishProbabilityPct}% vs turun ${fc.bearishProbabilityPct}% ($wfPart); $kellyPart.\n")
                    val driftLabel = if (drift?.isDriftDetected == true) "Drift terdeteksi (ukuran diperkecil)" else "Stabil"
                    val trapLabel = if (trap?.isTrapWarning == true) "Peringatan pola jebakan aktif" else "Aman dari pola jebakan"
                    append("• Tahap 5 Evaluasi Kesalahan: pendorong utama SHAP adalah $topShap; status ADWIN $driftLabel; Memori Jebakan: $trapLabel.")
                }
            }.trim()
        } else {
            buildString {
                append("LIVE_WORKED_EXAMPLE (${m.symbol} - ${m.displayName}):\n")
                append("• Live Price: $priceStr ($pctStr), EMA 20: $ema20Str, RSI 14: ${fmt2(m.rsi14)}, Support: $supStr, Resistance: $resStr, ATR 14: ${fmt2(m.atrPercent)}%.\n")
                if (fc != null) {
                    val g = fc.dataGuard
                    val hmm = fc.hmmRegime
                    val risk = fc.riskSizing
                    val wf = fc.walkForwardStats
                    val drift = fc.driftReport
                    val trap = fc.trapAlert
                    val topShap = fc.featureAttributions.take(2).joinToString(" and ") { attr ->
                        "${attr.labelEn} (${String.format(Locale.US, "%+.1f%%", attr.signedImpactPts)})"
                    }
                    if (g != null) {
                        append("• Stage 1 Data Guard: ${g.validCount} clean bars verified, ${g.anomalyTickCount} bad-tick anomalies filtered.\n")
                    }
                    append("• Stage 2 Ghost Candles: CLV ${String.format(Locale.US, "%+.2f", fc.closeLocationValue)}, 1-3 bar range ${fmtPrice(fc.projectedLow, m.symbol)} to ${fmtPrice(fc.projectedHigh, m.symbol)} (confirm ${fmtPrice(fc.confirmTriggerPrice, m.symbol)}, invalidation ${fmtPrice(fc.invalidationPrice, m.symbol)}).\n")
                    if (hmm != null) {
                        append("• Stage 3 HMM Regime: ${hmm.regime.labelEn} (${hmm.persistenceConfidencePct}% persistence).\n")
                    }
                    val wfPart = wf?.let { stats -> "Walk-Forward accuracy ${stats.directionalAccuracyPct}%" } ?: "historical calibration active"
                    val kellyPart = risk?.let { r -> "Quarter-Kelly / Vol-Target cap ${String.format(Locale.US, "%.1f%%", r.recommendedPositionPct)} capital (payoff ${String.format(Locale.US, "%.2fx", r.payoffRatioB)})" } ?: ""
                    append("• Stage 4 Decision & Risk: ${fc.bullishProbabilityPct}% bullish vs ${fc.bearishProbabilityPct}% bearish ($wfPart); $kellyPart.\n")
                    val driftLabel = if (drift?.isDriftDetected == true) "Drift detected (reduced sizing)" else "Stable"
                    val trapLabel = if (trap?.isTrapWarning == true) "Trap warning active" else "Clear of historical traps"
                    append("• Stage 5 Post-Mortem: top SHAP drivers are $topShap; ADWIN status $driftLabel; Trap Memory: $trapLabel.")
                }
            }.trim()
        }
    }

    /**
     * Compact factual ground-truth knowledge snippet injected into Gemini prompts whenever
     * the user asks which AI models, real-time AI status, or mathematical formulas power TradePulse.
     */
    fun buildModelAndMathKnowledgeSnippet(
        language: AppLanguage,
        activeCloudModelLabel: String? = null,
        fallbackReason: String? = null
    ): String {
        val statusLineId = if (!activeCloudModelLabel.isNullOrBlank()) {
            "- Status Real-Time Saat Ini: Jawaban ini DIPROSES oleh Mesin Kuantitatif Lokal + $activeCloudModelLabel (Firebase AI Logic), dengan seluruh angka terkunci secara deterministik."
        } else {
            "- Status Real-Time Saat Ini: Jawaban ini DIPROSES LANGSUNG oleh Mesin Kuantitatif Lokal (Google PageRank • Filter Kalman State-Space • MCTS-PUCT • Bayesian • Siklus HMM 6-Tahap) dengan dukungan opsional Gemini 4 Hydrogen, Gemini 3.8 Flash, & Gemini 3.5 Flash-Lite."
        }
        val statusLineEn = if (!activeCloudModelLabel.isNullOrBlank()) {
            "- Real-Time Status Right Now: This response is PROCESSED by the Local Quantitative Engine + $activeCloudModelLabel (Firebase AI Logic), with all numbers deterministically locked."
        } else {
            "- Real-Time Status Right Now: This response is PROCESSED DIRECTLY by the Local Quantitative Engine (Google PageRank • Kalman State-Space Filter • MCTS-PUCT • Bayesian • 6-Stage HMM) with optional Gemini 4 Hydrogen, Gemini 3.8 Flash, & Gemini 3.5 Flash-Lite support."
        }

        return if (language == AppLanguage.ID) {
            """
            FAKTA_SISTEM_TRADEPULSE (WAJIB DIJADIKAN ACUAN AKURAT):
            $statusLineId
            - Model AI Aktif (Firebase AI Logic): `gemini-4-hydrogen` (penalaran utama & riset mendalam), `gemini-3.8-flash` (cadangan cepat & grounding), dan `gemini-3.5-flash-lite` (arbitrase katalis & ringkasan beban tinggi).
            - Arsitektur Pemrosesan Kuantitatif Lokal:
              1. OhlcvDataGuard: Validasi OHLCV & saringan bad-tick Modified Z-Score (Median + MAD).
              2. Pencarian Hibrida (HNSW + BM25 + RRF k=60) + Google PageRank (d=0,85) & MMR: Menyaring berita dan konteks paling relevan dengan pertanyaan.
              3. Filter Kalman State-Space 1D & 5 Pilar Teknikal: EMA 20/50, SMA 200, Wilder RSI-14, MACD (12,26,9), Bollinger Bands, ATR-14, dan ADX-14.
              4. Kalibrasi Posterior Bayesian, MCTS-PUCT, 5 Ghost Candle, HMM 4-State, SHAP, ADWIN & Fractional Quarter-Kelly.
            """.trimIndent()
        } else {
            """
            TRADEPULSE_SYSTEM_FACTS (USE AS HONEST GROUND TRUTH):
            $statusLineEn
            - Active Cloud AI Models (Firebase AI Logic): `gemini-4-hydrogen` (primary reasoning & synthesis), `gemini-3.8-flash` (fast fallback & grounded reasoning), and `gemini-3.5-flash-lite` (ultra-fast catalyst arbitration & high-volume tasks).
            - Local Quantitative Architecture:
              1. OhlcvDataGuard: Strict OHLCV invariants & causal bad-tick filtering via Modified Z-Score (Median + MAD).
              2. Hybrid Retrieval (HNSW + BM25 + RRF k=60) + Google PageRank (d=0.85) & MMR: Surfaces only query-relevant news and quotes.
              3. 1D Kalman State-Space Filter & 5-Pillar Technicals: EMA 20/50, SMA 200, Wilder RSI-14, MACD, Bollinger Bands, ATR-14, and ADX-14.
              4. Bayesian Posterior Calibration, MCTS-PUCT, 5 Ghost Candles, 4-State HMM, SHAP, ADWIN & Fractional Quarter-Kelly sizing.
            """.trimIndent()
        }
    }

    fun writeModelAndMathFormulaReport(
        question: String,
        language: AppLanguage,
        snapshots: Map<String, MarketAssetSnapshot> = emptyMap(),
        headlines: List<MarketHeadline> = emptyList(),
        fallbackReason: String? = null
    ): String {
        val isId = language == AppLanguage.ID
        val cleanQ = TextSanitizer.clean(question.trim())
        val exampleSnap = findExampleSnapshotForQuery(cleanQ, snapshots)
        val workedExample = buildLiveWorkedCalculationBlock(exampleSnap, headlines, language)
        val isShort = VectorMath.tokenize(cleanQ).size <= 7

        val workedSectionId = if (workedExample.isNotBlank()) {
            "\n\n3. Contoh Penghitungan Langsung pada Data Live\n$workedExample"
        } else ""
        val workedSectionEn = if (workedExample.isNotBlank()) {
            "\n\n3. Live Step-by-Step Worked Example\n$workedExample"
        } else ""

        return if (isId) {
            if (isShort) {
                TextSanitizer.clean(
                    """
                    1. Mesin Pencari Google, Gemini 4 Hydrogen & Algoritma Kuantitatif Aktif
                    Menjawab "$cleanQ": Riset TradePulse menggunakan Decomposer Multi-Pertanyaan + Google Search Grounding (`Gemini 4 Hydrogen`, `Gemini 3.8 Flash` & `Gemini 3.5 Flash-Lite` via Firebase AI Logic) + Google News RSS + Scanner Fundamental TradingView yang dipadukan dengan Mesin Kuantitatif 7-Tahap (Filter Kalman, PageRank, HMM, MCTS, Bayesian, Quarter-Kelly).

                    2. Ringkasan Rumus & Pemrosesan Inti
                    • Pemecah Pertanyaan & Google Search: Setiap kalimat tanya dan masukan user dipecah menjadi sub-pertanyaan kausal (Sebab, Valuasi, Target Harga, Kalkulasi Modal/Lot) lalu dicocokkan dengan bukti web Google Search dan data live TradingView/Yahoo.
                    • Skor Teknikal, Proyeksi & Risiko: Filter Kalman 1D (K_t = P_pred / (P_pred + R)), EMA 20/50, Wilder RSI-14, MACD (12,26,9), ATR-14, ADX-14, Rezim HMM 4-State, serta ukuran posisi Quarter-Kelly f* = 0,25 x (p*b - q)/b.$workedSectionId

                    • Ingin penjelasan rumus salah satu indikator atau simulasi perhitungan langsung pada ticker saham tertentu?
                    """.trimIndent()
                )
            } else {
                TextSanitizer.clean(
                    """
                    1. Arsitektur Pemikiran AI: Google Search + Decomposer Pertanyaan + 7-Tahap Kuantitatif
                    Menjawab "$cleanQ": Sistem Riset TradePulse memadukan `Gemini 4 Hydrogen`, `Gemini 3.8 Flash` (+ Google Search Grounding) & `Gemini 3.5 Flash-Lite` bersama Decomposer Multi-Pertanyaan, Google News Search RSS, Scanner Fundamental TradingView (PER, PBV, ROE, Dividen), dan Mesin Kuantitatif Lokal.
                    • Bedah Pertanyaan & Pencarian Google Hibrida: Pertanyaan majemuk dipecah per klausa, disaring dengan HNSW + BM25 + Google PageRank (d=0,85), pembobotan TF-IDF, graf sentralitas TextRank & LexRank, serta sintesis kausal Google Search.
                    • Konsensus Algoritma & Proyeksi Candlestick: Filter Kalman State-Space 1D, Ornstein-Uhlenbeck Mean Reversion, VPIN Smart-Money Flow, ARIMA(2,1,1), Prophet, serta kalibrasi Walk-Forward SGD.

                    2. Rumus Indikator, Portofolio & Manajemen Risiko
                    • Filter Kalman State-Space: estimasi harga bersih x_hat dan kecepatan tren v_t memakai Kalman Gain K_t = P_pred / (P_pred + R).
                    • Teknikal, Portofolio & Risiko: EMA k=2/(N+1), Wilder RSI-14, MACD (12,26,9), ATR-14, ADX-14 >= 25, Quarter-Kelly f* = 0,25 x (p*b - q)/b (batas Volatility Target 15%), serta simulasi cicil 3 tahap (40%/35%/25%) dan kalkulator Lot BEI.$workedSectionId

                    • Apakah ada indikator, model proyeksi, atau saham spesifik yang ingin disimulasikan perhitungannya?
                    """.trimIndent()
                )
            }
        } else {
            if (isShort) {
                TextSanitizer.clean(
                    """
                    1. Google Search Grounding, Gemini 4 Hydrogen & Quantitative Engine
                    Addressing "$cleanQ": TradePulse Research combines a Multi-Question Decomposer + Google Search Grounding (`Gemini 4 Hydrogen`, `Gemini 3.8 Flash` & `Gemini 3.5 Flash-Lite` via Firebase AI Logic) + Google News RSS + TradingView Fundamental Scanner with a 7-Stage Quantitative Engine (Kalman Filter, PageRank, HMM, MCTS, Bayesian, Quarter-Kelly).

                    2. Core Formulas & Reasoning Pipeline
                    • Question Decomposition & Google Grounding: Multi-part questions and user feedback notes are decomposed into causal sub-questions and answered with live Google Search evidence and TradingView/Yahoo data.
                    • Technicals, Forecasting & Sizing: 1D Kalman Filter (K_t = P_pred / (P_pred + R)), EMA 20/50, Wilder RSI-14, MACD, ATR-14, ADX-14, 4-State HMM Regime, and Quarter-Kelly f* = 0.25 x (p*b - q)/b.$workedSectionEn

                    • Would you like a deeper walkthrough of a specific formula or worked numbers for a particular stock?
                    """.trimIndent()
                )
            } else {
                TextSanitizer.clean(
                    """
                    1. AI Thinking Architecture: Google Search + Question Decomposer + 7-Stage Quant
                    Addressing "$cleanQ": Cloud inference runs via Firebase AI Logic (`Gemini 3.8 Flash` with Google Search Grounding and `Gemini 3.5 Flash-Lite`) fused with our Multi-Question Decomposer, Google News RSS, TradingView Global Scanner (PER, PBV, ROE, Dividend), and Local Quant Engine.
                    • Clause-by-Clause NLP & Google Grounding: Compound questions are split into analytical clauses and matched via HNSW + BM25 + Google PageRank (d=0.85), TF-IDF, TextRank/LexRank centrality, and Google Search synthesis.
                    • Quantitative Consensus & Candlestick Forecasting: 1D Kalman State-Space Filter, Ornstein-Uhlenbeck Mean Reversion, VPIN Smart-Money Flow, ARIMA(2,1,1), Prophet, and Walk-Forward SGD calibration.

                    2. Core Quantitative, Portfolio & Risk Formulas
                    • 1D Kalman State-Space Filter tracks clean trend velocity via K_t = P_pred / (P_pred + R).
                    • Technicals, Portfolio & Sizing: EMA, Wilder RSI-14, MACD, ATR-14 stops, ADX-14 >= 25 trend filter, Quarter-Kelly f* = 0.25 x (p*b - q)/b capped by 15% Volatility Targeting, plus 3-tranche DCA and IDX lot calculators.$workedSectionEn

                    • Would you like me to calculate a step-by-step breakdown for a specific ticker?
                    """.trimIndent()
                )
            }
        }
    }

    fun writeOutOfScopePoliteReply(
        question: String,
        language: AppLanguage,
        isDisallowed: Boolean,
        fallbackReason: String? = null
    ): String {
        val isId = language == AppLanguage.ID
        val cleanQ = TextSanitizer.clean(question.trim())
        return if (isDisallowed) {
            if (isId) {
                TextSanitizer.clean(
                    """
                    1. Batasan Layanan Asisten Riset
                    Maaf, permintaan tersebut berada di luar batasan keamanan dan fungsi aplikasi ini sehingga tidak dapat diproses.
                    • Fokus utama asisten ini adalah membantu analisis saham, kripto, emas, ekonomi makro, berita pasar, dan perhitungan risiko keuangan yang aman serta objektif.
                    • Anda bisa bertanya misalnya tentang pergerakan saham pilihan hari ini, perbandingan risiko portofolio, atau cara kerja rumus indikator kami.
                    """.trimIndent()
                )
            } else {
                TextSanitizer.clean(
                    """
                    1. Research Assistant Scope Boundary
                    Sorry, that request falls outside the safety and functional boundaries of this assistant and cannot be processed.
                    • This assistant is dedicated to safe, objective analysis of stocks, crypto, gold, macroeconomics, market news, and quantitative risk calculations.
                    • Feel free to ask about a stock's technical setup today, portfolio risk sizing, or how our quantitative formulas work.
                    """.trimIndent()
                )
            }
        } else {
            val isGreeting = cleanQ.lowercase(Locale.US).let { q ->
                q.length <= 28 && listOf("halo", "hai", "hello", "hi", "selamat", "pagi", "siang", "sore", "malam", "apa kabar", "tes", "test", "cek").any { q.contains(it) }
            }
            val engineNoteId = "Asisten riset siap membantu kebutuhan analisis pasar Anda."
            val engineNoteEn = "The research assistant is ready whenever you need market insights."
            if (isId) {
                if (isGreeting) {
                    TextSanitizer.clean(
                        """
                        1. Halo, Selamat Datang di Riset Pasar
                        Halo! Senang bisa membantu Anda hari ini. $engineNoteId
                        • Anda bisa menanyakan analisis saham (IDX maupun AS), emas dunia, kripto, dampak berita ekonomi, hingga contoh cara perhitungan indikator kami.
                        • Contoh pertanyaan: Bagaimana prospek BBCA hari ini? atau Bagaimana cara penghitunganmu pada saham NVDA?
                        """.trimIndent()
                    )
                } else {
                    TextSanitizer.clean(
                        """
                        1. Tanggapan Singkat & Fokus Riset Keuangan
                        Terima kasih sudah bertanya mengenai "$cleanQ". Topik tersebut sebenarnya berada di luar fokus utama pasar keuangan, sehingga saya belum bisa membahasnya secara mendalam di mode lokal. $engineNoteId
                        • Fokus utama saya adalah membantu Anda membaca berita saham, tren harga live, proyeksi candlestick, emas, kripto, dan manajemen risiko investasi.
                        • Jika ada saham, komoditas, atau topik ekonomi yang ingin dibedah hari ini, silakan tulis langsung dan saya bantu hitungkan secara lengkap.
                        """.trimIndent()
                    )
                }
            } else {
                if (isGreeting) {
                    TextSanitizer.clean(
                        """
                        1. Hello & Welcome to Market Research
                        Hi there! Glad to help you today. $engineNoteEn
                        • You can ask about US or IDX stocks, global gold, crypto, macro news catalysts, or a step-by-step walkthrough of our quantitative formulas.
                        • Try asking: How is AAPL looking today? or How do your calculations work on NVDA?
                        """.trimIndent()
                    )
                } else {
                    TextSanitizer.clean(
                        """
                        1. Brief Note & Financial Research Focus
                        Thanks for asking about "$cleanQ". That topic sits outside financial markets, so I can only offer a brief note while keeping our focus practical. $engineNoteEn
                        • My specialty is live stock analysis, breaking market news, candlestick forecasting, gold, crypto, and risk-managed investing.
                        • Share any stock ticker, macro event, or calculation question and I will break it down clearly for you.
                        """.trimIndent()
                    )
                }
            }
        }
    }

    // =========================================================================
    // STAGE 1: TF-IDF + LEXRANK CENTRALITY + MMR SALIENCE RANKER
    // =========================================================================

    fun rankHeadlinesLexRankMmr(
        headlines: List<MarketHeadline>,
        query: String,
        topK: Int = 4,
        lambda: Double = 0.72,
        requireQueryMatch: Boolean = false
    ): List<MarketHeadline> {
        val unique = headlines
            .filter { it.title.isNotBlank() }
            .distinctBy { LocalNewsDigestEngine.cleanNewsTitle(it.title).lowercase(Locale.US) }
        if (unique.isEmpty()) return emptyList()

        val rawQueryTokens = tokenizeFiltered(query)
        val queryTokens = expandQueryTokens(rawQueryTokens)
        val queryTokenSet = queryTokens.toSet()
        val isFxQuery = isUsdIdrQuery(query.lowercase(Locale.US), rawQueryTokens.toSet())

        val filtered = if (requireQueryMatch && queryTokenSet.isNotEmpty()) {
            unique.filter { h ->
                val textLower = "${h.title} ${h.excerpt} ${h.relatedSymbol}".lowercase(Locale.US)
                val hTokens = tokenizeFiltered("${h.title} ${h.excerpt} ${h.relatedSymbol}").toSet()
                val directOverlap = hTokens.any { it in queryTokenSet } ||
                    rawQueryTokens.any { tok -> tok.length >= 3 && textLower.contains(tok) }
                if (!directOverlap) {
                    false
                } else if (isFxQuery) {
                    // For FX / USD-IDR queries, require genuine currency/FX context in the headline
                    listOf("usd", "idr", "usdidr", "rupiah", "kurs", "dolar", "dollar", "valas", "forex", "bank indonesia", "nilai tukar", "dxy")
                        .any { textLower.contains(it) }
                } else {
                    true
                }
            }
        } else {
            unique
        }

        if (filtered.isEmpty()) return emptyList()
        if (filtered.size <= 1) return filtered.take(topK)

        val docsTokens = filtered.map { h ->
            tokenizeFiltered("${h.title} ${h.excerpt}")
        }

        // Build document frequency (DF) & IDF
        val nDocs = docsTokens.size.toDouble()
        val df = HashMap<String, Int>()
        for (tokens in docsTokens) {
            tokens.distinct().forEach { tok -> df[tok] = (df[tok] ?: 0) + 1 }
        }
        val idf = HashMap<String, Double>(df.size)
        for ((tok, count) in df) {
            idf[tok] = ln((nDocs + 1.0) / (count + 0.5)) + 1.0
        }

        fun toTfIdfVec(tokens: List<String>): Map<String, Double> {
            if (tokens.isEmpty()) return emptyMap()
            val tf = HashMap<String, Int>()
            tokens.forEach { tf[it] = (tf[it] ?: 0) + 1 }
            val vec = HashMap<String, Double>(tf.size)
            val total = tokens.size.toDouble()
            for ((tok, cnt) in tf) {
                val w = (cnt / total) * (idf[tok] ?: 1.2)
                if (w > 0.0) vec[tok] = w
            }
            return vec
        }

        val docVecs = docsTokens.map { toTfIdfVec(it) }
        val queryVec = toTfIdfVec(queryTokens)

        // Pairwise cosine similarity matrix S for LexRank
        val n = filtered.size
        val simMatrix = Array(n) { DoubleArray(n) }
        val rowSum = DoubleArray(n)
        for (i in 0 until n) {
            simMatrix[i][i] = 1.0
            rowSum[i] += 1.0
            for (j in i + 1 until n) {
                val sim = cosineSparse(docVecs[i], docVecs[j])
                val edge = if (sim >= 0.06) sim else 0.0
                simMatrix[i][j] = edge
                simMatrix[j][i] = edge
                rowSum[i] += edge
                rowSum[j] += edge
            }
        }

        // Power iteration for LexRank stationary distribution (damping = 0.85)
        var scores = DoubleArray(n) { 1.0 / n }
        val damping = 0.85
        repeat(6) {
            val next = DoubleArray(n) { (1.0 - damping) / n }
            for (j in 0 until n) {
                val denom = rowSum[j].takeIf { it > 0.0 } ?: 1.0
                for (i in 0 until n) {
                    if (simMatrix[j][i] > 0.0) {
                        next[i] += damping * scores[j] * (simMatrix[j][i] / denom)
                    }
                }
            }
            scores = next
        }
        val maxLex = scores.maxOrNull()?.takeIf { it > 0.0 } ?: 1.0

        // Relevance prior = blend of query TF-IDF cosine, normalized LexRank, and freshness position
        val relevance = DoubleArray(n) { i ->
            val qSim = if (queryVec.isEmpty()) 0.35 else cosineSparse(docVecs[i], queryVec)
            val lexNorm = scores[i] / maxLex
            val recencyPrior = 1.0 - (i.toDouble() / max(n, 2)) * 0.28
            val titleLow = filtered[i].title.lowercase(Locale.US)
            val fxTitleBonus = if (isFxQuery) {
                val pureFx = listOf("usd/idr", "usdidr", "kurs dolar", "kurs rupiah", "nilai tukar", "rupiah").any { titleLow.contains(it) }
                val stockWrapPenalty = titleLow.contains("ihsg") && !titleLow.contains("kurs") && !titleLow.contains("usd")
                (if (pureFx) 0.25 else 0.0) - (if (stockWrapPenalty) 0.22 else 0.0)
            } else 0.0
            (qSim * 0.60) + (lexNorm * 0.24) + (recencyPrior * 0.16) + fxTitleBonus
        }

        // Maximal Marginal Relevance (MMR) greedy selection for zero redundancy
        val selected = mutableListOf<Int>()
        val targetCount = min(topK, n)
        while (selected.size < targetCount) {
            var bestIdx = -1
            var bestMmr = Double.NEGATIVE_INFINITY
            for (i in 0 until n) {
                if (i in selected) continue
                val maxRedundancy = if (selected.isEmpty()) 0.0 else selected.maxOf { j -> simMatrix[i][j] }
                val mmr = (lambda * relevance[i]) - ((1.0 - lambda) * maxRedundancy)
                if (mmr > bestMmr) {
                    bestMmr = mmr
                    bestIdx = i
                }
            }
            if (bestIdx < 0) break
            selected.add(bestIdx)
        }
        return selected.map { filtered[it] }
    }

    private fun isUsdIdrQuery(queryLower: String, rawTokenSet: Set<String>): Boolean {
        if (queryLower.contains("usdidr") || queryLower.contains("usd/idr") || queryLower.contains("usd idr")) return true
        if ("usd" in rawTokenSet && "idr" in rawTokenSet) return true
        if ("rupiah" in rawTokenSet && ("dolar" in rawTokenSet || "dollar" in rawTokenSet || "usd" in rawTokenSet || "kurs" in rawTokenSet || "nilai" in rawTokenSet)) return true
        if ("kurs" in rawTokenSet && ("dolar" in rawTokenSet || "dollar" in rawTokenSet || "usd" in rawTokenSet || "idr" in rawTokenSet || "rupiah" in rawTokenSet || rawTokenSet.size <= 3)) return true
        if (queryLower.contains("nilai tukar")) return true
        if (("rupiah" in rawTokenSet || "idr" in rawTokenSet) && "ihsg" !in rawTokenSet && "bbca" !in rawTokenSet && "bbri" !in rawTokenSet) return true
        return false
    }

    private fun computeSnapshotQueryMatchScore(
        snap: MarketAssetSnapshot,
        queryLower: String,
        rawTokens: List<String>,
        rawTokenSet: Set<String>,
        expanded: Set<String>
    ): Double {
        val sym = snap.asset.symbol.lowercase(Locale.US)
        val nameTokens = tokenizeFiltered(snap.asset.displayName)
        var score = 0.0

        // Direct compound FX USD/IDR boost
        if (sym == "usdidr" && isUsdIdrQuery(queryLower, rawTokenSet)) {
            score += 340.0
        }

        // Exact ticker mention in raw query
        if (rawTokenSet.contains(sym)) score += 280.0

        // Popular human-name aliases -> exact symbol
        val aliasTargets = mapOf(
            "bca" to "bbca", "bri" to "bbri", "mandiri" to "bmri", "bni" to "bbni", "telkom" to "tlkm",
            "nvidia" to "nvda", "apple" to "aapl", "tesla" to "tsla", "microsoft" to "msft",
            "google" to "googl", "amazon" to "amzn", "meta" to "meta",
            "emas" to "xauusd", "gold" to "xauusd", "xau" to "xauusd", "antam" to "xauusd",
            "perak" to "xagusd", "silver" to "xagusd", "xag" to "xagusd",
            "minyak" to "oil", "crude" to "oil", "brent" to "oil", "wti" to "oil",
            "bitcoin" to "btc", "ethereum" to "eth", "solana" to "sol",
            "ihsg" to "ihsg", "spx" to "spx", "nasdaq" to "ndx"
        )
        for ((alias, targetSym) in aliasTargets) {
            if (alias in rawTokenSet && sym == targetSym) {
                score += 260.0
            }
        }

        // Expanded token match on symbol (only when not conflicting with a pure FX query)
        if (score == 0.0 && expanded.contains(sym)) {
            score += 95.0
        }

        // Display name token match (only count meaningful non-generic tokens)
        val meaningfulNameHits = nameTokens.count { tok ->
            tok.length >= 3 && tok !in setOf("bank", "tbk", "inc", "corp", "global", "index", "dolar", "rupiah") &&
                (tok in rawTokenSet || tok in expanded)
        }
        score += meaningfulNameHits * 48.0

        // Sector/theme boosts ONLY when explicitly asked
        if (("idx" in rawTokenSet || "ihsg" in rawTokenSet || "perbankan" in rawTokenSet || "bursa" in rawTokenSet) &&
            !isUsdIdrQuery(queryLower, rawTokenSet)
        ) {
            if (snap.asset.symbol in setOf("IHSG", "BBCA", "BBRI", "BMRI", "TLKM")) score += 52.0
        }
        if ("komoditas" in rawTokenSet || "energi" in rawTokenSet) {
            if (snap.asset.symbol in setOf("XAUUSD", "XAGUSD", "OIL", "BRENT")) score += 52.0
        }
        if ("kripto" in rawTokenSet || "crypto" in rawTokenSet) {
            if (snap.asset.symbol in setOf("BTC", "ETH", "SOL")) score += 52.0
        }
        if ("fed" in rawTokenSet || "fomc" in rawTokenSet || "suku" in rawTokenSet || "inflasi" in rawTokenSet || "makro" in rawTokenSet || "macro" in rawTokenSet) {
            if (snap.asset.symbol in setOf("SPX", "NDX", "USDIDR", "XAUUSD")) score += 48.0
        }
        return score
    }

    fun rankRelevantSnapshots(
        snapshots: Map<String, MarketAssetSnapshot>,
        query: String,
        topK: Int = 4
    ): List<MarketAssetSnapshot> {
        val valid = snapshots.values
            .filter { it.lastPrice > 0.0 && it.changePercent.isFinite() }
            .distinctBy { it.asset.symbol.uppercase(Locale.US) }
        if (valid.isEmpty()) return emptyList()

        val queryLower = TextSanitizer.clean(query).lowercase(Locale.US)
        val rawTokens = tokenizeFiltered(query)
        val rawTokenSet = rawTokens.toSet()
        val expanded = expandQueryTokens(rawTokens).toSet()

        val scored = valid.map { snap ->
            val matchScore = computeSnapshotQueryMatchScore(snap, queryLower, rawTokens, rawTokenSet, expanded)
            snap to matchScore
        }

        // Strict filtering: if the user asked about specific asset(s)/FX, return ONLY those matched assets!
        val directMatches = scored
            .filter { it.second >= 45.0 }
            .sortedByDescending { it.second + min(8.0, abs(it.first.changePercent)) }
            .map { it.first }

        if (directMatches.isNotEmpty()) {
            return directMatches.take(topK)
        }

        // Broad market fallback: prefer representative benchmarks over random single stocks
        val benchmarkPriority = mapOf(
            "IHSG" to 40.0, "SPX" to 38.0, "XAUUSD" to 36.0, "USDIDR" to 34.0, "BTC" to 32.0, "NDX" to 30.0
        )
        return valid
            .sortedByDescending { snap ->
                (benchmarkPriority[snap.asset.symbol.uppercase(Locale.US)] ?: 0.0) +
                    min(16.0, abs(snap.changePercent) * 2.2)
            }
            .take(topK)
    }

    // =========================================================================
    // STAGE 2 & 3: MICROPLANNING & CLEAN SURFACE REALIZATION
    // =========================================================================

    fun writeMarketSentimentReport(
        headlines: List<MarketHeadline>,
        indexSnapshots: List<Pair<ResolvedAsset, MarketAssetSnapshot?>>,
        allSnapshots: Map<String, MarketAssetSnapshot>,
        language: AppLanguage,
        pipeline: OrchestrationResult? = null,
        macroQuant: QuantitativeAiContextBridge.MacroClosedLoopSummary? = null
    ): MarketSentimentReport {
        val isId = language == AppLanguage.ID
        val mergedSnapshots = allSnapshots.ifEmpty {
            indexSnapshots.mapNotNull { (_, snap) -> snap?.let { it.asset.tvSymbol to it } }.toMap()
        }
        val baseline = UnifiedQuantFormulaEngine.computeIndexSentimentBaseline(
            indexSnapshots = indexSnapshots,
            headlines = headlines,
            marketSnapshots = mergedSnapshots
        )
        val effectivePipeline = pipeline ?: MetaAlgorithmEngine.runPipeline(
            rawQuery = "Global market sentiment and index outlook across SPX, NDX, IHSG, Gold, BTC today",
            taskType = AnalysisTaskType.MARKET_BRIEFING,
            headlines = headlines,
            snapshots = mergedSnapshots,
            language = language
        )
        val effectiveMacro = macroQuant ?: QuantitativeAiContextBridge.evaluateMacroClosedLoop(
            indexSnapshots = indexSnapshots,
            allSnapshots = mergedSnapshots,
            headlines = headlines,
            language = language
        )
        val regime = baseline.regime

        // Calibrate individual index scores FIRST so summary text reflects exact final numbers
        val calibratedIndices = baseline.indexItems.map { item ->
            val kalman = effectivePipeline.kalmanStates.firstOrNull { it.symbol.equals(item.symbol, ignoreCase = true) }
            val kalmanAdj = kalman?.let { (it.velocityPct * 2.2).roundToInt().coerceIn(-5, 5) } ?: 0
            val hmmAdj = when (effectiveMacro.dominantRegime) {
                com.example.domain.candlestick.HmmMarketRegime.BULLISH_TRENDING -> 2
                com.example.domain.candlestick.HmmMarketRegime.BEARISH_TRENDING -> -2
                else -> 0
            }
            val adjScore = (item.score + kalmanAdj + hmmAdj).coerceIn(8, 94)
            val adjBias = UnifiedQuantFormulaEngine.scoreToBias(adjScore)
            item.copy(score = adjScore, bias = adjBias)
        }

        // Blend calibrated index average (55%), Fear & Greed quant score (25%), and Bayesian posterior (20%)
        val avgCalibratedIndex = calibratedIndices.map { it.score }.average()
        val blendedScore = (
            avgCalibratedIndex * 0.55 +
                baseline.fearAndGreed.score * 0.25 +
                effectivePipeline.bayesianBullishPosteriorPct * 0.20
            ).roundToInt().coerceIn(8, 94)
        val blendedBias = UnifiedQuantFormulaEngine.scoreToBias(blendedScore)

        val summary = buildCrispRiskAppetiteSummary(
            overallScore = blendedScore,
            overallBias = blendedBias,
            indices = calibratedIndices,
            regime = regime,
            headlines = headlines,
            isId = isId
        )

        return MarketSentimentReport(
            overallBias = blendedBias,
            overallScore = blendedScore,
            summary = summary,
            indices = calibratedIndices,
            analyzedHeadlineCount = headlines.size
        )
    }

    /**
     * Generates a crisp, natural 2-sentence Ringkasan Selera Risiko Pasar strictly synchronized
     * with the final calibrated [overallScore], [overallBias], [indices], cross-asset [regime],
     * and top news catalyst — zero robotic filler or duplicate score repetition.
     */
    fun buildCrispRiskAppetiteSummary(
        overallScore: Int,
        overallBias: MarketSentimentBias,
        indices: List<com.example.data.IndexSentimentItem>,
        regime: CrossAssetRegimeSummary,
        headlines: List<MarketHeadline>,
        isId: Boolean
    ): String {
        val rankedNews = rankHeadlinesLexRankMmr(
            headlines = headlines,
            query = "global market sentiment equities index macro inflation rates",
            topK = 2
        )
        val topDigest = LocalNewsDigestEngine.analyzeHeadlines(rankedNews).firstOrNull()
        val strongest = indices.maxByOrNull { it.score }
        val weakest = indices.minByOrNull { it.score }
        val breadthPct = regime.breadthPercent
        val goldUpStrong = regime.safeHavenMovePct >= 0.75
        val eqUpStrong = regime.equityAvgMovePct >= 0.45
        val eqDownStrong = regime.equityAvgMovePct <= -0.45

        val raw = if (isId) {
            val driverLead = when {
                overallBias == MarketSentimentBias.BULLISH && strongest != null ->
                    "Minat risiko menguat ($breadthPct% aset hijau) dengan ${strongest.label} memimpin tren di skor ${strongest.score}."
                overallBias == MarketSentimentBias.BEARISH && weakest != null ->
                    "Tekanan jual mendominasi (${100 - breadthPct}% aset melemah), dipimpin koreksi ${weakest.label} di skor ${weakest.score}."
                goldUpStrong && eqDownStrong ->
                    "Arus dana bergeser defensif ke aset aman emas sementara ekuitas bergerak terbatas ($breadthPct% aset hijau)."
                strongest != null && weakest != null && (strongest.score - weakest.score) >= 12 ->
                    "Pasar bergerak selektif ($breadthPct% aset hijau): ${strongest.label} relatif tangguh (${strongest.score}), sedangkan ${weakest.label} tertahan (${weakest.score})."
                else ->
                    "Selera risiko pasar berada di fase konsolidasi seimbang ($breadthPct% aset hijau) tanpa dominasi ekstrem."
            }
            val themeLabel = topDigest?.let { LocalNewsDigestEngine.themeLabel(it.eventType, isId = true) }
            val stance = when (overallBias) {
                MarketSentimentBias.BULLISH -> if (themeLabel != null) {
                    "Didukung sentimen $themeLabel, akumulasi bertahap pada pemimpin tren tetap menarik dengan batas risiko terjaga."
                } else {
                    "Akumulasi bertahap pada aset berfundamental kuat tetap menarik selama disiplin batas risiko terjaga."
                }
                MarketSentimentBias.BEARISH -> if (themeLabel != null) {
                    "Di tengah sorotan $themeLabel, utamakan proteksi modal dan hindari mengejar pantulan sebelum struktur harga stabil."
                } else {
                    "Utamakan proteksi modal dan perketat stop-loss sambil menunggu tekanan jual mereda."
                }
                MarketSentimentBias.NEUTRAL -> if (themeLabel != null) {
                    "Dengan fokus pasar pada $themeLabel, masuklah selektif di area support sambil menunggu konfirmasi arah berikutnya."
                } else if (eqUpStrong) {
                    "Pantau peluang beli selektif di area support terdekat sambil menunggu konfirmasi volume breakout."
                } else {
                    "Masuk secara bertahap dan selektif di area support sambil menunggu pemicu tren yang lebih jelas."
                }
            }
            "$driverLead $stance"
        } else {
            val driverLead = when {
                overallBias == MarketSentimentBias.BULLISH && strongest != null ->
                    "Risk appetite is constructive ($breadthPct% advancing) with ${strongest.label} leading momentum at ${strongest.score}/100."
                overallBias == MarketSentimentBias.BEARISH && weakest != null ->
                    "Defensive selling prevails (${100 - breadthPct}% declining), weighed down by ${weakest.label} at ${weakest.score}/100."
                goldUpStrong && eqDownStrong ->
                    "Capital is rotating toward safe-haven gold while equities stay muted ($breadthPct% advancing)."
                strongest != null && weakest != null && (strongest.score - weakest.score) >= 12 ->
                    "Markets are rotating selectively ($breadthPct% green): ${strongest.label} holds firm (${strongest.score}) while ${weakest.label} lags (${weakest.score})."
                else ->
                    "Global risk appetite remains balanced ($breadthPct% advancing) with no extreme positioning."
            }
            val themeLabel = topDigest?.let { LocalNewsDigestEngine.themeLabel(it.eventType, isId = false) }
            val stance = when (overallBias) {
                MarketSentimentBias.BULLISH -> if (themeLabel != null) {
                    "With focus on $themeLabel, staged accumulation in quality leaders remains favored with disciplined stops."
                } else {
                    "Staged accumulation in quality leaders remains favored while keeping disciplined stop levels."
                }
                MarketSentimentBias.BEARISH -> if (themeLabel != null) {
                    "Amid $themeLabel headlines, prioritize capital preservation and avoid chasing weak bounces."
                } else {
                    "Prioritize capital preservation and tighter stops until selling pressure stabilizes."
                }
                MarketSentimentBias.NEUTRAL -> if (themeLabel != null) {
                    "As markets digest $themeLabel, favor selective support entries and await clearer trend confirmation."
                } else {
                    "Favor selective entries near verified support while awaiting clearer directional confirmation."
                }
            }
            "$driverLead $stance"
        }

        return compressRiskAppetiteSummary(
            rawSummary = raw,
            bias = overallBias,
            score = overallScore,
            isId = isId
        )
    }

    /**
     * Condenses any AI-generated or algorithmic market risk appetite summary into
     * 1–2 short, crystal-clear everyday investor sentences without technical HMM/ADWIN jargon.
     */
    fun compressRiskAppetiteSummary(
        rawSummary: String,
        bias: MarketSentimentBias,
        score: Int,
        isId: Boolean
    ): String {
        val cleaned = TextSanitizer.clean(rawSummary)
            .replace(Regex("(?i)\\b(HMM|ADWIN|6-tahap|6-stage|walk-forward|Page-Hinkley|Wasserstein|Log-Sum-Exp|Shapley|SHAP)\\b[^.;]*[.;]?"), "")
            .replace(Regex("\\s+"), " ")
            .replace(" ,", ",")
            .replace(" .", ".")
            .trim()

        if (cleaned.isBlank()) {
            return if (isId) {
                when (bias) {
                    MarketSentimentBias.BULLISH -> "Minat beli pasar menguat ($score/100). Peluang akumulasi bertahap terbuka dengan tetap menjaga batas risiko."
                    MarketSentimentBias.BEARISH -> "Pasar cenderung berhati-hati ($score/100). Utamakan perlindungan modal dan disiplin manajemen risiko."
                    MarketSentimentBias.NEUTRAL -> "Sentimen pasar bergerak seimbang ($score/100). Tunggu konfirmasi tren atau cicil bertahap di area support."
                }
            } else {
                when (bias) {
                    MarketSentimentBias.BULLISH -> "Market risk appetite is constructive ($score/100). Gradual accumulation is favored with disciplined risk limits."
                    MarketSentimentBias.BEARISH -> "Market posture remains cautious ($score/100). Prioritize capital preservation and strict risk control."
                    MarketSentimentBias.NEUTRAL -> "Market sentiment is balanced ($score/100). Favor selective entries near support while awaiting trend confirmation."
                }
            }
        }

        val sentences = cleaned
            .split(Regex("(?<=[.!?])\\s+"))
            .map { it.trim() }
            .filter { it.length >= 12 }

        val twoSentences = when {
            sentences.isEmpty() -> cleaned
            sentences.size == 1 -> sentences.first()
            else -> "${sentences[0]} ${sentences[1]}"
        }

        val concise = if (twoSentences.length <= 295) {
            twoSentences
        } else if (sentences.isNotEmpty() && sentences.first().length <= 220) {
            sentences.first()
        } else {
            val cut = twoSentences.take(260)
            val lastBoundary = maxOf(cut.lastIndexOf('.'), cut.lastIndexOf(','), cut.lastIndexOf(';'))
            if (lastBoundary >= 120) {
                cut.substring(0, lastBoundary).trimEnd(',', ';', ' ') + "."
            } else {
                val lastWord = cut.lastIndexOf(' ')
                (if (lastWord >= 80) cut.substring(0, lastWord) else cut).trimEnd(',', ';', ' ') + "."
            }
        }
        val finalized = if (concise.endsWith(".") || concise.endsWith("!") || concise.endsWith("?")) concise else "$concise."
        return LocalEditorialPolishEngine.polishAndHumanize(
            draft = finalized,
            regime = bias.name,
            sentiment = bias.name,
            language = if (isId) AppLanguage.ID else AppLanguage.EN,
            anchorNumbers = listOf("$score/100")
        )
    }

    fun writeAssetSynthesis(
        asset: ResolvedAsset,
        analysis: TechnicalAnalysisResult,
        recentHeadlines: List<MarketHeadline>,
        pipeline: OrchestrationResult,
        sources: List<GroundedSource>,
        language: AppLanguage,
        snapshots: Map<String, MarketAssetSnapshot> = emptyMap()
    ): AiAssetSynthesis {
        val isId = language == AppLanguage.ID
        val ind = analysis.indicators
        val lv = analysis.levels
        val plan = analysis.tradingPlan
        val fg = analysis.assetFearAndGreed
        val sanity = UnifiedQuantFormulaEngine.validatePriceSanity(asset, analysis.lastPrice, snapshots)

        val rankedHeadlines = rankHeadlinesLexRankMmr(
            headlines = recentHeadlines,
            query = "${asset.symbol} ${asset.displayName}",
            topK = 2,
            requireQueryMatch = true
        ).ifEmpty {
            rankHeadlinesLexRankMmr(
                headlines = recentHeadlines.filter {
                    it.relatedSymbol.equals(asset.symbol, ignoreCase = true)
                },
                query = asset.symbol,
                topK = 2
            )
        }
        val newsDigests = LocalNewsDigestEngine.analyzeHeadlines(rankedHeadlines)

        val priceStr = fmtPrice(analysis.lastPrice, asset.symbol)
        val pctStr = fmtSignedPct(analysis.priceChangePercent)
        val isUsdIdrAsset = asset.symbol.equals("USDIDR", ignoreCase = true)
        val macdToneId = if (ind.macdHistogram >= 0.0) "positif yang mendukung dorongan naik" else "negatif sehingga butuh konfirmasi pantulan"
        val macdToneEn = if (ind.macdHistogram >= 0.0) "positive momentum backing continuation" else "negative slope requiring reversal confirmation"
        val crossStateId = when {
            ind.goldenCross -> "Golden Cross aktif"
            ind.deathCross -> "tekanan Death Cross"
            ind.ema20 > ind.ema50 -> "struktur EMA 20 di atas EMA 50"
            else -> "konsolidasi EMA 20 di bawah EMA 50"
        }
        val crossStateEn = when {
            ind.goldenCross -> "active Golden Cross alignment"
            ind.deathCross -> "Death Cross headwind"
            ind.ema20 > ind.ema50 -> "EMA 20 holding above EMA 50"
            else -> "EMA 20 trading below EMA 50"
        }

        val fc = analysis.candlestickForecast
        val guardAnomaly = fc?.dataGuard?.anomalies?.isNotEmpty() == true &&
            fc.dataGuard.anomalyTickCount > 0 &&
            sanity.isAnomaly
        val validationStatus = if (sanity.isAnomaly || guardAnomaly) "ANOMALY_WARNING" else "VERIFIED"
        val assetKalman = pipeline.kalmanStates.firstOrNull { it.symbol.equals(asset.symbol, ignoreCase = true) }
        val topPageRank = pipeline.pageRankScores.values.maxOrNull() ?: 0.85

        return if (isId) {
            val modeLabel = if (analysis.mode == StrategyMode.INVESTING) "Investing" else "Trading"
            val headlineVerdict = TextSanitizer.clean(
                "${asset.symbol} · ${analysis.decisionLabel} (Skor ${analysis.totalScore}/100, Mode $modeLabel)"
            )
            val guardSuffix = fc?.dataGuard?.let { g ->
                if (g.anomalyTickCount > 0) " (${g.anomalyTickCount} anomali harga disaring"
                else " (${g.validCount} bar terverifikasi bersih"
            } ?: " (Data Guard MAD aktif"
            val kalmanCheckSuffix = assetKalman?.let { k ->
                ", Filter Kalman ${fmtPrice(k.filteredPrice, asset.symbol)}, SNR ${String.format(Locale.US, "%.1f", k.signalToNoiseRatio)}, Konsistensi ${pipeline.selfConsistencyScorePct}%)."
            } ?: ", Konsistensi ${pipeline.selfConsistencyScorePct}%)."
            val validationNote = TextSanitizer.clean(
                if (sanity.isAnomaly) {
                    "Ada lonjakan harga tidak biasa di $priceStr (${fmtSignedPct(sanity.deviationPercent)}); pastikan tidak ada stock split atau jeda data$guardSuffix$kalmanCheckSuffix"
                } else {
                    "Harga $priceStr ($pctStr) tervalidasi dalam rentang volatilitas ATR ${fmt2(sanity.atrPercent)}%$guardSuffix$kalmanCheckSuffix"
                }
            )
            val hmmLead = fc?.hmmRegime?.let { " Rezim pasar saat ini ${it.regime.labelId} (${it.persistenceConfidencePct}% stabil)." }.orEmpty()
            val priceStoryId = when {
                isUsdIdrAsset && analysis.priceChangePercent > 0.05 ->
                    "Dolar AS sedang menguat (Rupiah melemah) ke $priceStr ($pctStr)"
                isUsdIdrAsset && analysis.priceChangePercent < -0.05 ->
                    "Rupiah sedang menguat terhadap Dolar AS dengan kurs turun ke $priceStr ($pctStr)"
                analysis.priceChangePercent >= 1.5 ->
                    "${asset.displayName} (${asset.symbol}) menguat cukup solid ke $priceStr ($pctStr)"
                analysis.priceChangePercent <= -1.5 ->
                    "${asset.displayName} (${asset.symbol}) sedang tertekan di $priceStr ($pctStr)"
                else ->
                    "${asset.displayName} (${asset.symbol}) bergerak relatif terkendali di $priceStr ($pctStr)"
            }
            val executiveSummary = TextSanitizer.clean(
                "$priceStoryId dengan skor teknikal ${analysis.totalScore}/100, sentimen ${fg.displayLabel} (${fg.score}/100), serta posterior Bayesian ${pipeline.bayesianBullishPosteriorPct}%.$hmmLead"
            )
            val catalystAndNews = TextSanitizer.clean(
                if (newsDigests.isNotEmpty()) {
                    val primary = newsDigests[0]
                    val consensus = LocalNewsDigestEngine.summarizeNewsConsensus(newsDigests, isId = true, subject = asset.symbol)
                    val firstDetail = LocalNewsDigestEngine.renderArticleBullet(primary, isId = true, subjectHint = asset.symbol).removePrefix("• ").trim()
                    if (newsDigests.size >= 2) {
                        val second = newsDigests[1]
                        val secondDetail = LocalNewsDigestEngine.renderArticleBullet(second, isId = true, subjectHint = asset.symbol).removePrefix("• ").trim()
                        "$consensus Pertama, $firstDetail Kedua, $secondDetail"
                    } else {
                        "$firstDetail"
                    }
                } else {
                    "Belum ada berita spesifik terbaru yang secara langsung membahas ${asset.symbol} hari ini (skor sentralitas Google PageRank ${String.format(Locale.US, "%.2f", topPageRank)}), sehingga pergerakan harga lebih banyak digerakkan oleh struktur teknikal dan aliran dana sektor."
                }
            )
            val quant6StageNoteId = fc?.let {
                val topShap = it.featureAttributions.take(2).joinToString(" & ") { a ->
                    "${a.labelId} (${String.format(Locale.US, "%+.1f%%", a.signedImpactPts)})"
                }
                " Proyeksi 5 candle ke depan menunjukkan peluang naik ${it.bullishProbabilityPct}% dibanding turun ${it.bearishProbabilityPct}% (pendorong SHAP: $topShap)."
            }.orEmpty()
            val kalmanTechClauseId = assetKalman?.let { k ->
                " Filter Kalman State-Space mencatat estimasi harga bebas derau di ${fmtPrice(k.filteredPrice, asset.symbol)} (kecepatan tren ${fmtSignedPct(k.velocityPct)}, SNR ${String.format(Locale.US, "%.1f", k.signalToNoiseRatio)})."
            }.orEmpty()
            val rsiStateId = when {
                ind.rsi14 >= 70.0 -> "sudah masuk jenuh beli (rawan pullback singkat)"
                ind.rsi14 <= 30.0 -> "berada di area jenuh jual (berpotensi rebound teknis)"
                ind.rsi14 >= 55.0 -> "condong positif"
                ind.rsi14 <= 45.0 -> "masih cenderung melemah"
                else -> "cukup seimbang"
            }
            val technicalInsight = TextSanitizer.clean(
                "Struktur grafik memperlihatkan $crossStateId (EMA 20 di ${fmtPrice(ind.ema20, asset.symbol)}, EMA 50 di ${fmtPrice(ind.ema50, asset.symbol)}) dengan RSI 14 di ${fmt2(ind.rsi14)} yang $rsiStateId serta MACD $macdToneId. Support utama berada di ${fmtPrice(lv.support, asset.symbol)} dan resistance di ${fmtPrice(lv.resistance, asset.symbol)}.$kalmanTechClauseId$quant6StageNoteId"
            )
            val kellyClauseId = fc?.riskSizing?.let { r ->
                " Porsi ideal Quarter-Kelly maksimal ${String.format(Locale.US, "%.1f%%", r.recommendedPositionPct)} dari modal agar risiko tetap nyaman."
            }.orEmpty()
            val actionPlan = TextSanitizer.clean(
                if (isUsdIdrAsset) {
                    "Untuk kebutuhan konversi USD/IDR, area beli Dolar bertahap lebih menarik mendekati support ${fmtPrice(lv.support, asset.symbol)}, sementara area jual USD atau lindung nilai patut dicermati di dekat resistance ${fmtPrice(lv.resistance, asset.symbol)}."
                } else {
                    "Area masuk ideal ada di ${fmtPrice(plan.entryLow, asset.symbol)} – ${fmtPrice(plan.entryHigh, asset.symbol)}, atau cicil bertahap (DCA) di ${fmtPrice(plan.dcaZoneLow, asset.symbol)} – ${fmtPrice(plan.dcaZoneHigh, asset.symbol)}. Target profit bertahap di ${fmtPrice(plan.tp1, asset.symbol)} (+${fmt2(plan.rewardPercent)}%) dan ${fmtPrice(plan.tp2, asset.symbol)} (rasio untung/rugi 1:${fmt2(plan.rrr)}).$kellyClauseId"
                }
            )
            val alertClauseId = buildString {
                if (fc?.driftReport?.isDriftDetected == true) {
                    append(" Karakter pasar sedang bergeser (ADWIN drift), sebaiknya gunakan porsi lebih kecil.")
                }
                if (fc?.trapAlert?.isTrapWarning == true) {
                    append(" ${fc.trapAlert.adviceId}")
                }
            }
            val riskGuard = TextSanitizer.clean(
                "Batasi risiko dengan Stop Loss di ${fmtPrice(plan.stopLoss, asset.symbol)} (-${fmt2(plan.riskPercent)}%) di bawah support ${fmtPrice(lv.support, asset.symbol)}.$alertClauseId"
            )
            val regimeTag = fc?.hmmRegime?.regime?.name ?: when {
                analysis.totalScore >= 58 -> "BULL"
                analysis.totalScore <= 42 -> "BEAR"
                else -> "SIDEWAYS"
            }
            val sentimentTag = if (analysis.totalScore >= 58) "BULLISH" else if (analysis.totalScore <= 42) "BEARISH" else "NEUTRAL"
            val slAnchor = fmtPrice(plan.stopLoss, asset.symbol)
            AiAssetSynthesis(
                headlineVerdict = headlineVerdict,
                executiveSummary = LocalEditorialPolishEngine.polishAndHumanize(executiveSummary, regimeTag, sentimentTag, AppLanguage.ID),
                catalystAndNews = LocalEditorialPolishEngine.polishAndHumanize(catalystAndNews, regimeTag, sentimentTag, AppLanguage.ID),
                technicalInsight = LocalEditorialPolishEngine.polishAndHumanize(technicalInsight, regimeTag, sentimentTag, AppLanguage.ID),
                actionPlan = LocalEditorialPolishEngine.polishAndHumanize(actionPlan, regimeTag, sentimentTag, AppLanguage.ID),
                riskGuard = LocalEditorialPolishEngine.polishAndHumanize(riskGuard, regimeTag, sentimentTag, AppLanguage.ID, listOf(slAnchor)),
                sources = sources,
                validationStatus = validationStatus,
                validationNote = validationNote,
                usedCloudAi = false,
                engineLabel = "Mesin Kuantitatif 7-Tahap (PageRank • Kalman • MCTS)"
            )
        } else {
            val modeLabel = if (analysis.mode == StrategyMode.INVESTING) "Investing" else "Trading"
            val headlineVerdict = TextSanitizer.clean(
                "${asset.symbol} · ${analysis.decisionLabel} (Score ${analysis.totalScore}/100, $modeLabel)"
            )
            val guardSuffix = fc?.dataGuard?.let { g ->
                if (g.anomalyTickCount > 0) " (${g.anomalyTickCount} anomaly ticks filtered"
                else " (${g.validCount} clean bars verified"
            } ?: " (MAD Data Guard active"
            val kalmanCheckSuffix = assetKalman?.let { k ->
                ", Kalman estimate ${fmtPrice(k.filteredPrice, asset.symbol)}, SNR ${String.format(Locale.US, "%.1f", k.signalToNoiseRatio)}, ${pipeline.selfConsistencyScorePct}% consistency)."
            } ?: ", ${pipeline.selfConsistencyScorePct}% consistency)."
            val validationNote = TextSanitizer.clean(
                if (sanity.isAnomaly) {
                    "Unusual price jump detected at $priceStr (${fmtSignedPct(sanity.deviationPercent)}); check for a stock split or feed lag$guardSuffix$kalmanCheckSuffix"
                } else {
                    "Live quote $priceStr ($pctStr) verified within normal ${fmt2(sanity.atrPercent)}% ATR bounds$guardSuffix$kalmanCheckSuffix"
                }
            )
            val hmmLead = fc?.hmmRegime?.let { " Current market regime is ${it.regime.labelEn} (${it.persistenceConfidencePct}% stability)." }.orEmpty()
            val priceStoryEn = when {
                isUsdIdrAsset && analysis.priceChangePercent > 0.05 ->
                    "USD is strengthening against IDR with the rate climbing to $priceStr ($pctStr)"
                isUsdIdrAsset && analysis.priceChangePercent < -0.05 ->
                    "IDR is strengthening against USD as the pair eases to $priceStr ($pctStr)"
                analysis.priceChangePercent >= 1.5 ->
                    "${asset.displayName} (${asset.symbol}) is advancing firmly at $priceStr ($pctStr)"
                analysis.priceChangePercent <= -1.5 ->
                    "${asset.displayName} (${asset.symbol}) is under selling pressure at $priceStr ($pctStr)"
                else ->
                    "${asset.displayName} (${asset.symbol}) is trading steadily at $priceStr ($pctStr)"
            }
            val executiveSummary = TextSanitizer.clean(
                "$priceStoryEn with a conviction score of ${analysis.totalScore}/100, ${fg.displayLabel} sentiment (${fg.score}/100), and ${pipeline.bayesianBullishPosteriorPct}% Bayesian posterior.$hmmLead"
            )
            val catalystAndNews = TextSanitizer.clean(
                if (newsDigests.isNotEmpty()) {
                    val primary = newsDigests[0]
                    val consensus = LocalNewsDigestEngine.summarizeNewsConsensus(newsDigests, isId = false, subject = asset.symbol)
                    val firstDetail = LocalNewsDigestEngine.renderArticleBullet(primary, isId = false, subjectHint = asset.symbol).removePrefix("• ").trim()
                    if (newsDigests.size >= 2) {
                        val second = newsDigests[1]
                        val secondDetail = LocalNewsDigestEngine.renderArticleBullet(second, isId = false, subjectHint = asset.symbol).removePrefix("• ").trim()
                        "$consensus First, $firstDetail Second, $secondDetail"
                    } else {
                        firstDetail
                    }
                } else {
                    "No directly matched single-asset headline surfaced for ${asset.symbol} today (Google PageRank centrality ${String.format(Locale.US, "%.2f", topPageRank)}); current movement is guided by price structure and sector flows."
                }
            )
            val quant6StageNoteEn = fc?.let {
                val topShap = it.featureAttributions.take(2).joinToString(" & ") { a ->
                    "${a.labelEn} (${String.format(Locale.US, "%+.1f%%", a.signedImpactPts)})"
                }
                " The 5-candle forecast gives ${it.bullishProbabilityPct}% bullish vs ${it.bearishProbabilityPct}% bearish odds (SHAP drivers: $topShap)."
            }.orEmpty()
            val kalmanTechClauseEn = assetKalman?.let { k ->
                " The 1D Kalman State-Space Filter estimates noise-cancelled price at ${fmtPrice(k.filteredPrice, asset.symbol)} (velocity ${fmtSignedPct(k.velocityPct)}, SNR ${String.format(Locale.US, "%.1f", k.signalToNoiseRatio)})."
            }.orEmpty()
            val rsiStateEn = when {
                ind.rsi14 >= 70.0 -> "stretched in overbought territory"
                ind.rsi14 <= 30.0 -> "oversold and nearing rebound territory"
                ind.rsi14 >= 55.0 -> "tilting positive"
                ind.rsi14 <= 45.0 -> "leaning soft"
                else -> "balanced"
            }
            val technicalInsight = TextSanitizer.clean(
                "Price structure shows $crossStateEn (EMA 20 at ${fmtPrice(ind.ema20, asset.symbol)}, EMA 50 at ${fmtPrice(ind.ema50, asset.symbol)}) with RSI 14 at ${fmt2(ind.rsi14)} ($rsiStateEn) and $macdToneEn. Key support sits at ${fmtPrice(lv.support, asset.symbol)} with resistance at ${fmtPrice(lv.resistance, asset.symbol)}.$kalmanTechClauseEn$quant6StageNoteEn"
            )
            val kellyClauseEn = fc?.riskSizing?.let { r ->
                " Quarter-Kelly sizing caps position up to ${String.format(Locale.US, "%.1f%%", r.recommendedPositionPct)} of capital for balanced risk."
            }.orEmpty()
            val actionPlan = TextSanitizer.clean(
                if (isUsdIdrAsset) {
                    "For USD/IDR conversion planning, staggered USD buying is more favorable near support at ${fmtPrice(lv.support, asset.symbol)}, while hedging or USD profit-taking makes more sense near resistance at ${fmtPrice(lv.resistance, asset.symbol)}."
                } else {
                    "Ideal entry spans ${fmtPrice(plan.entryLow, asset.symbol)} – ${fmtPrice(plan.entryHigh, asset.symbol)}, with staged DCA bids around ${fmtPrice(plan.dcaZoneLow, asset.symbol)} – ${fmtPrice(plan.dcaZoneHigh, asset.symbol)}. Take-profit targets sit at ${fmtPrice(plan.tp1, asset.symbol)} (+${fmt2(plan.rewardPercent)}%) and ${fmtPrice(plan.tp2, asset.symbol)} (1:${fmt2(plan.rrr)} R/R).$kellyClauseEn"
                }
            )
            val alertClauseEn = buildString {
                if (fc?.driftReport?.isDriftDetected == true) {
                    append(" Market dynamics are shifting (ADWIN drift); keep sizing conservative.")
                }
                if (fc?.trapAlert?.isTrapWarning == true) {
                    append(" ${fc.trapAlert.adviceEn}")
                }
            }
            val riskGuard = TextSanitizer.clean(
                "Protect capital with a Stop Loss at ${fmtPrice(plan.stopLoss, asset.symbol)} (-${fmt2(plan.riskPercent)}%) below support ${fmtPrice(lv.support, asset.symbol)}.$alertClauseEn"
            )
            val regimeTag = fc?.hmmRegime?.regime?.name ?: when {
                analysis.totalScore >= 58 -> "BULL"
                analysis.totalScore <= 42 -> "BEAR"
                else -> "SIDEWAYS"
            }
            val sentimentTag = if (analysis.totalScore >= 58) "BULLISH" else if (analysis.totalScore <= 42) "BEARISH" else "NEUTRAL"
            val slAnchor = fmtPrice(plan.stopLoss, asset.symbol)
            AiAssetSynthesis(
                headlineVerdict = headlineVerdict,
                executiveSummary = LocalEditorialPolishEngine.polishAndHumanize(executiveSummary, regimeTag, sentimentTag, AppLanguage.EN),
                catalystAndNews = LocalEditorialPolishEngine.polishAndHumanize(catalystAndNews, regimeTag, sentimentTag, AppLanguage.EN),
                technicalInsight = LocalEditorialPolishEngine.polishAndHumanize(technicalInsight, regimeTag, sentimentTag, AppLanguage.EN),
                actionPlan = LocalEditorialPolishEngine.polishAndHumanize(actionPlan, regimeTag, sentimentTag, AppLanguage.EN),
                riskGuard = LocalEditorialPolishEngine.polishAndHumanize(riskGuard, regimeTag, sentimentTag, AppLanguage.EN, listOf(slAnchor)),
                sources = sources,
                validationStatus = validationStatus,
                validationNote = validationNote,
                usedCloudAi = false,
                engineLabel = "7-Stage Quant Engine (PageRank • Kalman • MCTS)"
            )
        }
    }

    fun writePriceValidation(
        asset: ResolvedAsset,
        fetchedPrice: Double,
        currencyLabel: String,
        recentHeadlines: List<MarketHeadline>,
        language: AppLanguage,
        snapshots: Map<String, MarketAssetSnapshot> = emptyMap()
    ): AiDataValidation {
        val isId = language == AppLanguage.ID
        val sanity = UnifiedQuantFormulaEngine.validatePriceSanity(asset, fetchedPrice, snapshots)
        val dataGuardCheck = QuantitativeAiContextBridge.inspectLivePriceWithDataGuard(asset, fetchedPrice, snapshots)
        val isAnomaly = sanity.isAnomaly || (dataGuardCheck?.isLatestBarAnomaly == true)
        val topTitle = rankHeadlinesLexRankMmr(recentHeadlines, asset.symbol, topK = 1)
            .firstOrNull()?.title?.let { TextSanitizer.clean(it) }.orEmpty()

        val status = if (isAnomaly) AiValidationStatus.ANOMALY_WARNING else AiValidationStatus.VERIFIED
        val refStr = fmtPrice(sanity.referencePrice ?: fetchedPrice, asset.symbol)
        val priceStr = fmtPrice(fetchedPrice, asset.symbol)
        val guardCleanSuffixId = dataGuardCheck?.let { " (Data Guard MAD/Isolation: ${it.evaluatedBars} bar tervalidasi)." } ?: "."
        val guardCleanSuffixEn = dataGuardCheck?.let { " (Data Guard MAD/Isolation: ${it.evaluatedBars} bars verified)." } ?: "."

        val note = if (isAnomaly) {
            val guardReason = dataGuardCheck?.latestAnomalyReason?.let { " [$it]" }.orEmpty()
            if (isId) {
                "Terdeteksi deviasi ekstrem pada ${asset.symbol} ($priceStr $currencyLabel vs acuan $refStr, Z=${fmt2(sanity.zScore)})$guardReason; periksa potensi stock split atau bad-tick feed."
            } else {
                "Outlier price deviation detected on ${asset.symbol} ($priceStr $currencyLabel vs reference $refStr, Z=${fmt2(sanity.zScore)})$guardReason; verify corporate split or bad-tick feed."
            }
        } else if (isId) {
            if (topTitle.isNotBlank()) {
                "Harga ${asset.symbol} di $priceStr $currencyLabel tervalidasi konsisten dalam pita ATR (${fmt2(sanity.atrPercent)}%) selaras dengan katalis $topTitle$guardCleanSuffixId"
            } else {
                "Harga pasar ${asset.symbol} di $priceStr $currencyLabel tervalidasi normal dalam rentang volatilitas ATR ${fmt2(sanity.atrPercent)}%$guardCleanSuffixId"
            }
        } else {
            if (topTitle.isNotBlank()) {
                "${asset.symbol} quote at $priceStr $currencyLabel validated within normal ATR (${fmt2(sanity.atrPercent)}%) alongside catalyst $topTitle$guardCleanSuffixEn"
            } else {
                "${asset.symbol} market price at $priceStr $currencyLabel verified consistent within ${fmt2(sanity.atrPercent)}% ATR exchange range$guardCleanSuffixEn"
            }
        }

        val timeStr = SimpleDateFormat("HH:mm", Locale.US).format(Date())
        return AiDataValidation(
            status = status,
            note = TextSanitizer.clean(note),
            checkedAt = timeStr,
            fromCache = false
        )
    }

    fun writePortfolioRebalanceAdvice(
        plan: PortfolioRebalancePlan,
        recentHeadlines: List<MarketHeadline>,
        usdToIdrRate: Double,
        strategyMode: StrategyMode,
        pipeline: OrchestrationResult,
        language: AppLanguage,
        snapshots: Map<String, MarketAssetSnapshot> = emptyMap()
    ): AiRebalanceAdvice {
        val isId = language == AppLanguage.ID
        val sells = plan.recommendations.filter { it.action == RebalanceAction.SELL }
            .sortedByDescending { it.priorityScore }
        val buys = plan.recommendations.filter { it.action == RebalanceAction.BUY }
            .sortedByDescending { it.priorityScore }
        val holds = plan.recommendations.filter { it.action == RebalanceAction.HOLD }

        val closedLoop = QuantitativeAiContextBridge.evaluatePortfolioClosedLoop(
            plan = plan,
            snapshots = snapshots,
            headlines = recentHeadlines,
            language = language
        )

        val rankedNews = rankHeadlinesLexRankMmr(
            headlines = recentHeadlines,
            query = plan.recommendations.joinToString(" ") { it.asset.symbol },
            topK = 1
        ).firstOrNull()?.title?.let { TextSanitizer.clean(it) }.orEmpty()

        return if (isId) {
            val headlineStrategy = when {
                sells.isNotEmpty() && buys.isNotEmpty() ->
                    "Rotasi Terukur dari ${sells.joinToString(", ") { it.asset.symbol }} Menuju ${buys.joinToString(", ") { it.asset.symbol }}"
                buys.isNotEmpty() ->
                    "Akumulasi Bertahap pada ${buys.joinToString(", ") { it.asset.symbol }} Menuju Bobot Target"
                sells.isNotEmpty() ->
                    "Realisasi Profit Sebagian pada ${sells.joinToString(", ") { it.asset.symbol }} untuk Kurangi Deviasi"
                else ->
                    "Alokasi Portofolio Seimbang di Dalam Pita Toleransi Volatilitas"
            }

            val modeDesc = if (strategyMode == StrategyMode.INVESTING) "Investing jangka menengah-panjang" else "Trading taktis"
            val quantPartId = closedLoop.narrativeSentenceId.takeIf { it.isNotBlank() }?.let { " $it" }.orEmpty()
            val bayesKalmanId = " Kalibrasi Bayesian mencatat posterior bullish ${pipeline.bayesianBullishPosteriorPct}% (verifikasi konsistensi MCTS-PRM ${pipeline.selfConsistencyScorePct}%)."
            val volatilityBrief = TextSanitizer.clean(
                "Volatilitas portofolio terbobot tercatat ${fmt2(plan.portfolioVolatilityPct)}% (${plan.volatilityRegime.labelId}) dengan tekanan pasar ${plan.marketVolatilityScore}/100 dan Fear & Greed ${plan.fearAndGreedScore}/100. Pada mode $modeDesc, pembagian tranche sesuai ritme ATR menjaga efisiensi eksekusi.$quantPartId$bayesKalmanId ${pipeline.synthesizedAnchor}"
            )

            val sellClause = if (sells.isNotEmpty()) {
                "Langkah 1 (JUAL bertahap): pangkas " + sells.joinToString("; ") { rec ->
                    "${rec.asset.symbol} (${fmt2(rec.currentWeightPct)}% -> target ${fmt2(rec.targetWeightPct)}%, tranche ~$${fmt2(rec.recommendedTrancheUsd)} / ${fmtUnits(rec.recommendedTrancheUnits)} unit, ${rec.executionPacing.labelId})"
                } + "."
            } else ""

            val buyClause = if (buys.isNotEmpty()) {
                val stepPrefix = if (sells.isNotEmpty()) "Langkah 2 (BELI DCA): realokasikan ke " else "Langkah 1 (BELI DCA): akumulasi pada "
                stepPrefix + buys.joinToString("; ") { rec ->
                    "${rec.asset.symbol} (${fmt2(rec.currentWeightPct)}% -> target ${fmt2(rec.targetWeightPct)}%, tranche ~$${fmt2(rec.recommendedTrancheUsd)} / ${fmtUnits(rec.recommendedTrancheUnits)} unit, ${rec.executionPacing.labelId})"
                } + "."
            } else ""

            val holdClause = if (sells.isEmpty() && buys.isEmpty() && holds.isNotEmpty()) {
                "Pertahankan (TAHAN) seluruh posisi ${holds.joinToString(", ") { "${it.asset.symbol} (${fmt2(it.currentWeightPct)}%)" }} karena deviasi masih dalam pita aman."
            } else if (holds.isNotEmpty()) {
                "Pertahankan ${holds.joinToString(", ") { it.asset.symbol }} sesuai bobot berjalan."
            } else ""

            val buySellSequence = TextSanitizer.clean(
                listOf(sellClause, buyClause, holdClause).filter { it.isNotBlank() }.joinToString(" ")
            )

            val topCompId = plan.complementarySuggestions.firstOrNull()?.let { " ${it.reasonId}" }.orEmpty()
            val riskControl = TextSanitizer.clean(
                "Batasi drift maksimum pada ${fmt2(plan.maxDriftPct)}% dengan kurs acuan Rp ${String.format(Locale.US, "%.0f", usdToIdrRate)}/USD${if (rankedNews.isNotBlank()) " sambil mencermati katalis PageRank teratas mengenai $rankedNews" else " serta hindari konsentrasi berlebih pada aset ber-ATR tinggi"}.$topCompId"
            )

            val regLabel = plan.volatilityRegime.name
            val driftAnchor = "${fmt2(plan.maxDriftPct)}%"
            AiRebalanceAdvice(
                headlineStrategy = LocalEditorialPolishEngine.polishAndHumanize(TextSanitizer.clean(headlineStrategy), regLabel, "NEUTRAL", AppLanguage.ID),
                volatilityBrief = LocalEditorialPolishEngine.polishAndHumanize(volatilityBrief, regLabel, "NEUTRAL", AppLanguage.ID),
                buySellSequence = LocalEditorialPolishEngine.polishAndHumanize(buySellSequence, regLabel, "NEUTRAL", AppLanguage.ID),
                riskControl = LocalEditorialPolishEngine.polishAndHumanize(riskControl, regLabel, "NEUTRAL", AppLanguage.ID, listOf(driftAnchor)),
                engineLabel = "Mesin Kuantitatif 7-Tahap (PageRank • Kalman • MCTS)"
            )
        } else {
            val headlineStrategy = when {
                sells.isNotEmpty() && buys.isNotEmpty() ->
                    "Staged Rotation from ${sells.joinToString(", ") { it.asset.symbol }} into ${buys.joinToString(", ") { it.asset.symbol }}"
                buys.isNotEmpty() ->
                    "Disciplined Accumulation on ${buys.joinToString(", ") { it.asset.symbol }} Toward Targets"
                sells.isNotEmpty() ->
                    "Trim Overweight ${sells.joinToString(", ") { it.asset.symbol }} Exposure to Control Drift"
                else ->
                    "Portfolio Allocation Balanced Within Volatility Drift Bands"
            }

            val modeDesc = if (strategyMode == StrategyMode.INVESTING) "long-term Investing" else "tactical Trading"
            val quantPartEn = closedLoop.narrativeSentenceEn.takeIf { it.isNotBlank() }?.let { " $it" }.orEmpty()
            val bayesKalmanEn = " Bayesian calibration registers ${pipeline.bayesianBullishPosteriorPct}% bullish posterior (${pipeline.selfConsistencyScorePct}% MCTS-PRM self-consistency)."
            val volatilityBrief = TextSanitizer.clean(
                "Weighted portfolio volatility stands at ${fmt2(plan.portfolioVolatilityPct)}% (${plan.volatilityRegime.labelEn}) with market stress at ${plan.marketVolatilityScore}/100 and Fear & Greed at ${plan.fearAndGreedScore}/100. Under $modeDesc mode, ATR-paced tranches minimize slippage across execution windows.$quantPartEn$bayesKalmanEn ${pipeline.synthesizedAnchor}"
            )

            val sellClause = if (sells.isNotEmpty()) {
                "Step 1 (Staged SELL): trim " + sells.joinToString("; ") { rec ->
                    "${rec.asset.symbol} (${fmt2(rec.currentWeightPct)}% -> ${fmt2(rec.targetWeightPct)}% target, tranche ~$${fmt2(rec.recommendedTrancheUsd)} / ${fmtUnits(rec.recommendedTrancheUnits)} units, ${rec.executionPacing.labelEn})"
                } + "."
            } else ""

            val buyClause = if (buys.isNotEmpty()) {
                val stepPrefix = if (sells.isNotEmpty()) "Step 2 (DCA BUY): rotate capital into " else "Step 1 (DCA BUY): accumulate "
                stepPrefix + buys.joinToString("; ") { rec ->
                    "${rec.asset.symbol} (${fmt2(rec.currentWeightPct)}% -> ${fmt2(rec.targetWeightPct)}% target, tranche ~$${fmt2(rec.recommendedTrancheUsd)} / ${fmtUnits(rec.recommendedTrancheUnits)} units, ${rec.executionPacing.labelEn})"
                } + "."
            } else ""

            val holdClause = if (sells.isEmpty() && buys.isEmpty() && holds.isNotEmpty()) {
                "Maintain HOLD posture on ${holds.joinToString(", ") { "${it.asset.symbol} (${fmt2(it.currentWeightPct)}%)" }} inside volatility-adjusted drift bands."
            } else if (holds.isNotEmpty()) {
                "Hold ${holds.joinToString(", ") { it.asset.symbol }} steady near target allocation."
            } else ""

            val buySellSequence = TextSanitizer.clean(
                listOf(sellClause, buyClause, holdClause).filter { it.isNotBlank() }.joinToString(" ")
            )

            val topCompEn = plan.complementarySuggestions.firstOrNull()?.let { " ${it.reasonEn}" }.orEmpty()
            val riskControl = TextSanitizer.clean(
                "Cap maximum portfolio drift (${fmt2(plan.maxDriftPct)}%) at USD/IDR ${String.format(Locale.US, "%.0f", usdToIdrRate)}${if (rankedNews.isNotBlank()) " while tracking top PageRank news catalyst around $rankedNews" else " and limit sizing on elevated-ATR holdings"}.$topCompEn"
            )

            val regLabel = plan.volatilityRegime.name
            val driftAnchor = "${fmt2(plan.maxDriftPct)}%"
            AiRebalanceAdvice(
                headlineStrategy = LocalEditorialPolishEngine.polishAndHumanize(TextSanitizer.clean(headlineStrategy), regLabel, "NEUTRAL", AppLanguage.EN),
                volatilityBrief = LocalEditorialPolishEngine.polishAndHumanize(volatilityBrief, regLabel, "NEUTRAL", AppLanguage.EN),
                buySellSequence = LocalEditorialPolishEngine.polishAndHumanize(buySellSequence, regLabel, "NEUTRAL", AppLanguage.EN),
                riskControl = LocalEditorialPolishEngine.polishAndHumanize(riskControl, regLabel, "NEUTRAL", AppLanguage.EN, listOf(driftAnchor)),
                engineLabel = "7-Stage Quant Engine (PageRank • Kalman • MCTS)"
            )
        }
    }

    enum class ResponseDepthProfile {
        SHORT_DIRECT,
        BALANCED,
        DEEP
    }

    fun inferResponseDepthProfile(
        question: String,
        angle: QuestionAngle,
        depthOverride: ResponseDepthProfile? = null
    ): ResponseDepthProfile {
        if (depthOverride != null) return depthOverride
        val clean = TextSanitizer.clean(question).lowercase(Locale.US)
        val words = VectorMath.tokenize(clean)
        val shortHints = listOf("ringkas", "singkat", "padat", "rangkum", "summarize", "brief", "short", "intinya")
        val deepHints = listOf("lengkap", "detail", "mendalam", "komprehensif", "konsensus", "algoritma", "deep dive", "comprehensive", "detailed", "full analysis")
        if (deepHints.any { clean.contains(it) }) {
            return ResponseDepthProfile.DEEP
        }
        if (shortHints.any { clean.contains(it) } || words.size <= 7 || angle == QuestionAngle.LIVE_PRICE_CHECK) {
            return ResponseDepthProfile.SHORT_DIRECT
        }
        if (words.size >= 20) {
            return ResponseDepthProfile.DEEP
        }
        // Apply user's learned Local LM depth preference when prompt has no explicit length cue
        val learnedPref = AdaptiveMlLearningEngine.getLearnedUserStyleProfile().preferredDepth
        if (learnedPref != null) return learnedPref
        return ResponseDepthProfile.BALANCED
    }

    private enum class BroadTopicIntent {
        NEWS_SUMMARY,
        MACRO_RATES,
        SCREENER_MOVERS,
        DIVIDEND_INVESTING,
        TRADING_EDUCATION_OR_RISK,
        GENERAL_MARKET
    }

    private fun detectBroadTopicIntent(queryLower: String, tokenSet: Set<String>): BroadTopicIntent {
        return when {
            listOf("berita", "news", "headline", "ringkas", "rangkum", "topik", "isu", "summarize", "article", "artikel").any {
                queryLower.contains(it) || it in tokenSet
            } -> BroadTopicIntent.NEWS_SUMMARY

            listOf("fed", "fomc", "suku bunga", "interest rate", "inflasi", "inflation", "cpi", "pce", "bi rate", "resesi", "recession", "obligasi", "yield", "powell", "ekonomi", "makro", "macro").any {
                queryLower.contains(it) || it in tokenSet
            } -> BroadTopicIntent.MACRO_RATES

            listOf("top gainer", "top loser", "rekomendasi", "saham bagus", "peluang", "cuan", "mover", "screener", "naik tertinggi", "turun terdalam", "best stock", "pick", "watchlist").any {
                queryLower.contains(it) || it in tokenSet
            } -> BroadTopicIntent.SCREENER_MOVERS

            listOf("dividen", "dividend", "dca", "nabung", "jangka panjang", "long term", "pemula", "beginner", "fundamental", "pbv", "per", "roe", "value investing").any {
                queryLower.contains(it) || it in tokenSet
            } -> BroadTopicIntent.DIVIDEND_INVESTING

            listOf("stop loss", "cut loss", "take profit", "manajemen risiko", "risk management", "support", "resistance", "rsi", "macd", "ema", "atr", "candlestick", "scalping", "swing", "breakout").any {
                queryLower.contains(it) || it in tokenSet
            } -> BroadTopicIntent.TRADING_EDUCATION_OR_RISK

            else -> BroadTopicIntent.GENERAL_MARKET
        }
    }

    @JvmOverloads
    fun writeResearchReport(
        question: String,
        liveMarketContext: String,
        liveHeadlines: List<MarketHeadline>,
        snapshots: Map<String, MarketAssetSnapshot>,
        pipeline: OrchestrationResult,
        language: AppLanguage,
        fallbackReason: String? = null,
        depthOverride: ResponseDepthProfile? = null,
        focusedHeadline: MarketHeadline? = null,
        critiqueCode: String? = null,
        customNote: String? = null,
        mlExplanation: MlPredictionExplanation? = null
    ): String {
        val cleanQ = TextSanitizer.clean(question.trim().ifBlank { pipeline.cleanQuery })
        val effectiveQ = cleanQ.ifBlank { pipeline.cleanQuery.trim() }
        val cleanCustomNote = customNote?.trim()?.takeIf { it.isNotBlank() }

        val effectiveQueryForScope = if (cleanCustomNote != null) "$effectiveQ $cleanCustomNote" else effectiveQ
        when (classifyResearchQuery(effectiveQueryForScope, snapshots)) {
            ResearchQueryScope.DISALLOWED_UNSAFE ->
                return writeOutOfScopePoliteReply(effectiveQ, language, isDisallowed = true, fallbackReason = fallbackReason)
            ResearchQueryScope.OUT_OF_SCOPE_GENERAL -> {
                if (cleanCustomNote == null && critiqueCode.isNullOrBlank()) {
                    return writeOutOfScopePoliteReply(effectiveQ, language, isDisallowed = false, fallbackReason = fallbackReason)
                }
            }
            ResearchQueryScope.METHODOLOGY_OR_CALCULATION -> {
                if (cleanCustomNote == null && critiqueCode.isNullOrBlank()) {
                    return writeModelAndMathFormulaReport(effectiveQ, language, snapshots, liveHeadlines, fallbackReason)
                } else {
                    val baseFormulaReport = writeModelAndMathFormulaReport(
                        question = effectiveQueryForScope,
                        language = language,
                        snapshots = snapshots,
                        headlines = liveHeadlines,
                        fallbackReason = fallbackReason
                    )
                    if (!isFinanceOrMarketQuery(cleanCustomNote.orEmpty().lowercase(Locale.US), snapshots)) {
                        val noteIntro = if (language == AppLanguage.ID) {
                            "Menyesuaikan dengan masukan Anda (\"${cleanCustomNote ?: critiqueCode.orEmpty()}\"): "
                        } else {
                            "Adapted to your feedback (\"${cleanCustomNote ?: critiqueCode.orEmpty()}\"): "
                        }
                        return TextSanitizer.clean("$noteIntro\n$baseFormulaReport")
                    }
                }
            }
            ResearchQueryScope.FINANCE_MARKET -> Unit
        }

        val effectiveSearchQ = if (cleanCustomNote != null) "$effectiveQ $cleanCustomNote" else effectiveQ
        val queryLower = effectiveSearchQ.lowercase(Locale.US)
        val rawTokens = tokenizeFiltered(effectiveSearchQ)
        val rawTokenSet = rawTokens.toSet()
        val expandedSet = expandQueryTokens(rawTokens).toSet()
        val angle = LocalNewsDigestEngine.detectQuestionAngle(effectiveSearchQ)
        val depthProfile = inferResponseDepthProfile(effectiveQ, angle, depthOverride)
        val fxIntent = isUsdIdrQuery(queryLower, rawTokenSet)
        val isExplicitNewsSummary = focusedHeadline != null ||
            listOf("berita", "news", "headline", "ringkas", "rangkum", "topik", "summarize", "article").any { queryLower.contains(it) }

        val validSnapshots = snapshots.values
            .filter { it.lastPrice > 0.0 && it.changePercent.isFinite() }
            .distinctBy { it.asset.symbol.uppercase(Locale.US) }

        val directMatchedSnaps = validSnapshots
            .map { snap -> snap to computeSnapshotQueryMatchScore(snap, queryLower, rawTokens, rawTokenSet, expandedSet) }
            .filter { it.second >= 45.0 }
            .sortedByDescending { it.second + min(8.0, abs(it.first.changePercent)) }
            .map { it.first }

        val combinedHeadlines = if (focusedHeadline != null) {
            (listOf(focusedHeadline) + liveHeadlines).distinctBy { it.title.lowercase(Locale.US) }
        } else {
            liveHeadlines
        }

        val strictRankedHeadlines = rankHeadlinesLexRankMmr(
            headlines = combinedHeadlines,
            query = effectiveSearchQ,
            topK = if (depthProfile == ResponseDepthProfile.SHORT_DIRECT) 2 else 3,
            requireQueryMatch = focusedHeadline == null
        )
        val effectiveHeadlines = when {
            focusedHeadline != null -> (listOf(focusedHeadline) + strictRankedHeadlines).distinctBy { it.title.lowercase(Locale.US) }.take(3)
            strictRankedHeadlines.isNotEmpty() -> strictRankedHeadlines
            directMatchedSnaps.isEmpty() && !fxIntent -> rankHeadlinesLexRankMmr(
                combinedHeadlines,
                effectiveSearchQ,
                topK = if (depthProfile == ResponseDepthProfile.SHORT_DIRECT) 2 else 3,
                requireQueryMatch = false
            )
            else -> emptyList()
        }
        val newsDigests = LocalNewsDigestEngine.analyzeHeadlines(effectiveHeadlines)

        // Compute learned signal explanation from the primary matched snapshot (or benchmark)
        val explanationTargetSnap = directMatchedSnaps.firstOrNull()
            ?: focusedHeadline?.relatedSymbol?.takeIf { it.isNotBlank() }?.let { sym ->
                validSnapshots.firstOrNull { it.asset.symbol.equals(sym, ignoreCase = true) }
            }
            ?: (if (fxIntent) validSnapshots.firstOrNull { it.asset.symbol.equals("USDIDR", ignoreCase = true) } else null)
            ?: rankRelevantSnapshots(snapshots, effectiveSearchQ, topK = 1).firstOrNull()
            ?: validSnapshots.firstOrNull()

        val resolvedMlExplanation = mlExplanation ?: explanationTargetSnap?.let { snap ->
            buildExplanationForSnapshot(snap, effectiveHeadlines, pipeline)
        }

        // If user provided explicit feedback critique or custom adjustment note, restructure the answer directly
        if (!critiqueCode.isNullOrBlank() || cleanCustomNote != null) {
            val critiqueSnaps = if (directMatchedSnaps.isNotEmpty()) {
                directMatchedSnaps.take(3)
            } else {
                listOfNotNull(explanationTargetSnap) + rankRelevantSnapshots(snapshots, effectiveSearchQ, topK = 3)
            }.distinctBy { it.asset.symbol.uppercase(Locale.US) }.take(3)
            return writeCritiqueAdaptedResearchReport(
                cleanQ = effectiveQ,
                critiqueCode = critiqueCode,
                customNote = cleanCustomNote,
                matchedSnaps = critiqueSnaps,
                allSnapshots = snapshots,
                newsDigests = newsDigests,
                liveHeadlines = effectiveHeadlines,
                pipeline = pipeline,
                mlExplanation = resolvedMlExplanation,
                language = language,
                focusedHeadline = focusedHeadline
            )
        }

        if (isExplicitNewsSummary && (focusedHeadline != null || directMatchedSnaps.isEmpty() || effectiveQ.startsWith("ringkas", true) || effectiveQ.startsWith("summarize", true))) {
            val newsSnaps = if (directMatchedSnaps.isNotEmpty()) {
                directMatchedSnaps.take(3)
            } else {
                val relSym = focusedHeadline?.relatedSymbol?.takeIf { it.isNotBlank() }
                val matchedFromRel = relSym?.let { sym ->
                    validSnapshots.filter { it.asset.symbol.equals(sym, true) }
                }.orEmpty()
                (matchedFromRel + rankRelevantSnapshots(snapshots, effectiveQ, topK = 3)).distinctBy { it.asset.symbol }.take(3)
            }
            return writeBroadMarketResearchReport(
                cleanQ = effectiveQ,
                angle = QuestionAngle.NEWS_AND_REASON,
                depthProfile = depthProfile,
                broadIntent = BroadTopicIntent.NEWS_SUMMARY,
                matchedSnaps = newsSnaps,
                allSnapshots = snapshots,
                newsDigests = newsDigests,
                liveHeadlines = effectiveHeadlines,
                pipeline = pipeline,
                language = language,
                focusedHeadline = focusedHeadline,
                mlExplanation = resolvedMlExplanation
            )
        }

        if (fxIntent) {
            val usdIdrSnap = directMatchedSnaps.firstOrNull { it.asset.symbol.equals("USDIDR", ignoreCase = true) }
                ?: validSnapshots.firstOrNull { it.asset.symbol.equals("USDIDR", ignoreCase = true) }
            return writeFxUsdIdrResearchReport(
                cleanQ = effectiveQ,
                angle = angle,
                depthProfile = depthProfile,
                usdIdrSnap = usdIdrSnap,
                liveMarketContext = liveMarketContext,
                newsDigests = newsDigests,
                pipeline = pipeline,
                language = language,
                mlExplanation = resolvedMlExplanation
            )
        }

        if (angle == QuestionAngle.COMPARISON && directMatchedSnaps.size >= 2) {
            return writeComparisonResearchReport(
                cleanQ = effectiveQ,
                depthProfile = depthProfile,
                matchedSnaps = directMatchedSnaps.take(3),
                newsDigests = newsDigests,
                liveHeadlines = effectiveHeadlines,
                pipeline = pipeline,
                language = language
            )
        }

        val isBroadMultiRegionMarketQuery = listOf(
            "pasar hari ini", "pasar global", "pasar indo", "pasar indonesia",
            "kondisi pasar", "bursa global", "market today", "global market", "global markets"
        ).any { queryLower.contains(it) }

        if (directMatchedSnaps.isNotEmpty() && directMatchedSnaps.size <= 2 && !isBroadMultiRegionMarketQuery) {
            return writeSingleAssetResearchReport(
                cleanQ = effectiveQ,
                angle = angle,
                depthProfile = depthProfile,
                primarySnap = directMatchedSnaps.first(),
                secondarySnap = directMatchedSnaps.getOrNull(1),
                newsDigests = newsDigests,
                liveHeadlines = effectiveHeadlines,
                pipeline = pipeline,
                language = language,
                mlExplanation = resolvedMlExplanation
            )
        }

        val broadSnaps = if (directMatchedSnaps.isNotEmpty()) {
            directMatchedSnaps.take(4)
        } else {
            rankRelevantSnapshots(snapshots, effectiveQ, topK = 4)
        }
        return writeBroadMarketResearchReport(
            cleanQ = effectiveQ,
            angle = angle,
            depthProfile = depthProfile,
            broadIntent = detectBroadTopicIntent(queryLower, rawTokenSet),
            matchedSnaps = broadSnaps,
            allSnapshots = snapshots,
            newsDigests = newsDigests,
            liveHeadlines = effectiveHeadlines,
            pipeline = pipeline,
            language = language,
            focusedHeadline = focusedHeadline,
            mlExplanation = resolvedMlExplanation
        )
    }

    private fun buildExplanationForSnapshot(
        snap: MarketAssetSnapshot,
        headlines: List<MarketHeadline>,
        pipeline: OrchestrationResult
    ): MlPredictionExplanation {
        val m = UnifiedQuantFormulaEngine.computeSnapshotMetrics(snap)
        val kalmanVel = pipeline.kalmanStates
            .firstOrNull { it.symbol.equals(snap.asset.symbol, ignoreCase = true) }
            ?.velocityPct ?: (snap.changePercent * 0.45)
        val nlpPolarity = QuantitativeAiContextBridge.computeNewsSentimentScore(headlines)
        val feat = AutonomousQuantSwarmEngine.extractRealMlFeatures(
            symbol = snap.asset.symbol,
            snapshot = snap,
            headlines = headlines,
            kalmanVelPctOverride = kalmanVel,
            rsi14Override = m.rsi14,
            newsSentimentOverride = nlpPolarity
        )
        return AdaptiveMlLearningEngine.explainMarketPrediction(feat)
    }

    private fun writeCritiqueAdaptedResearchReport(
        cleanQ: String,
        critiqueCode: String?,
        customNote: String?,
        matchedSnaps: List<MarketAssetSnapshot>,
        allSnapshots: Map<String, MarketAssetSnapshot>,
        newsDigests: List<NewsArticleDigest>,
        liveHeadlines: List<MarketHeadline>,
        pipeline: OrchestrationResult,
        mlExplanation: MlPredictionExplanation?,
        language: AppLanguage,
        focusedHeadline: MarketHeadline?
    ): String {
        val isId = language == AppLanguage.ID
        val primarySnap = matchedSnaps.firstOrNull()
        val m = primarySnap?.let { UnifiedQuantFormulaEngine.computeSnapshotMetrics(it) }
        val regime = UnifiedQuantFormulaEngine.computeCrossAssetRegime(allSnapshots, liveHeadlines)
        val closedLoop = QuantitativeAiContextBridge.evaluateResearchQueryClosedLoop(
            matchedSnapshots = matchedSnaps,
            headlines = liveHeadlines,
            language = language
        )
        val signalSentence = mlExplanation?.let {
            if (isId) it.primarySignalSentenceId else it.primarySignalSentenceEn
        }.orEmpty()
        val posDrivers = mlExplanation?.topPositiveDrivers?.take(3).orEmpty()
        val negDrivers = mlExplanation?.topNegativeDrivers?.take(2).orEmpty()

        val subjectLabel = m?.let { "${it.symbol} (${fmtPrice(it.lastPrice, it.symbol)}, ${fmtSignedPct(it.changePercent)})" }
            ?: focusedHeadline?.relatedSymbol?.takeIf { it.isNotBlank() }
            ?: if (isId) "Pasar Live (Fear & Greed ${regime.fearAndGreed.score}/100)" else "Live Market (Fear & Greed ${regime.fearAndGreed.score}/100)"

        val customDirectiveBulletId = buildCustomNoteTailoredBullet(
            customNote = customNote,
            primaryMetrics = m,
            matchedSnaps = matchedSnaps,
            newsDigests = newsDigests,
            regime = regime,
            isId = true
        )
        val customDirectiveBulletEn = buildCustomNoteTailoredBullet(
            customNote = customNote,
            primaryMetrics = m,
            matchedSnaps = matchedSnaps,
            newsDigests = newsDigests,
            regime = regime,
            isId = false
        )

        val effectiveCritiqueCode = critiqueCode ?: customNote?.lowercase(Locale.US)?.let { nl ->
            when {
                listOf("ringkas", "singkat", "pendek", "padat", "kepanjangan", "terlalu panjang", "shorter", "concise", "brief").any { nl.contains(it) } ->
                    MlFeedbackCritique.TOO_LONG.code
                listOf("detail", "lengkap", "mendalam", "komprehensif", "deep", "elaborate").any { nl.contains(it) } ->
                    MlFeedbackCritique.NEED_DETAIL.code
                listOf("target", "tp", "sl", "stop loss", "take profit", "entry", "entri", "langkah", "strategi", "action").any { nl.contains(it) } &&
                    !listOf("banding", "vs", "berita", "fundamental", "dividen").any { nl.contains(it) } ->
                    MlFeedbackCritique.NEED_ACTIONABLE.code
                else -> null
            }
        }

        // 1. TOO_LONG -> Ultra-crisp 2-section executive flash
        if (effectiveCritiqueCode == MlFeedbackCritique.TOO_LONG.code) {
            return if (isId) {
                val lead = buildString {
                    append("KEPUTUSAN ($subjectLabel): ")
                    if (signalSentence.isNotBlank()) append(signalSentence) else append("Pantau area support dan resistance terdekat.")
                    if (!customNote.isNullOrBlank()) append(" Fokus tambahan: $customNote.")
                }
                val levelBullet = if (m != null) {
                    "• Angka Kunci ${m.symbol}: Harga ${fmtPrice(m.lastPrice, m.symbol)} (${fmtSignedPct(m.changePercent)}), Support ${fmtPrice(m.support, m.symbol)}, Resistance ${fmtPrice(m.resistance, m.symbol)}, RSI ${fmt2(m.rsi14)}."
                } else {
                    "• Kondisi Pasar: ${regime.riskRegimeLabelId}, breadth ${regime.breadthPercent}% aset menguat."
                }
                val actionBullet = if (m != null) {
                    val zone = if (m.lastPrice >= m.ema20) {
                        "cicil di dekat ${fmtPrice(m.ema20, m.symbol)}–${fmtPrice(m.support, m.symbol)}, Stop Loss di bawah ${fmtPrice(m.support * 0.985, m.symbol)}"
                    } else {
                        "tunggu pantulan stabil di ${fmtPrice(m.support, m.symbol)} atau tembus ${fmtPrice(m.ema20, m.symbol)}"
                    }
                    "• Langkah Cepat: $zone."
                } else {
                    "• Langkah Cepat: prioritaskan entri bertahap di dekat support dengan risiko maks 1,5% per posisi."
                }
                val customLine = if (customDirectiveBulletId.isNotBlank()) "\n$customDirectiveBulletId" else ""
                TextSanitizer.clean(
                    """
                    1. Inti Singkat & Sinyal Utama
                    $lead

                    2. Angka Kunci & Fokus Praktis
                    $levelBullet
                    $actionBullet$customLine
                    • Apakah versi ringkas ini sudah pas, atau ingin saya buka target profit dan skenario detailnya?
                    """.trimIndent()
                )
            } else {
                val lead = buildString {
                    append("VERDICT ($subjectLabel): ")
                    if (signalSentence.isNotBlank()) append(signalSentence) else append("Track nearest support and resistance boundaries.")
                    if (!customNote.isNullOrBlank()) append(" Added focus: $customNote.")
                }
                val levelBullet = if (m != null) {
                    "• Key Levels (${m.symbol}): Spot ${fmtPrice(m.lastPrice, m.symbol)} (${fmtSignedPct(m.changePercent)}), Support ${fmtPrice(m.support, m.symbol)}, Resistance ${fmtPrice(m.resistance, m.symbol)}, RSI ${fmt2(m.rsi14)}."
                } else {
                    "• Market Posture: ${regime.riskRegimeLabelEn}, ${regime.breadthPercent}% positive breadth."
                }
                val actionBullet = if (m != null) {
                    "• Quick Focus: ${if (m.lastPrice >= m.ema20) "stage entries near ${fmtPrice(m.support, m.symbol)} with stops below ${fmtPrice(m.support * 0.985, m.symbol)}" else "wait for stabilization near ${fmtPrice(m.support, m.symbol)} or reclaim of EMA 20"}."
                } else {
                    "• Quick Focus: stage entries near support and cap risk near 1.5% per position."
                }
                val customLine = if (customDirectiveBulletEn.isNotBlank()) "\n$customDirectiveBulletEn" else ""
                TextSanitizer.clean(
                    """
                    1. Crisp Summary & Signal
                    $lead

                    2. Key Numbers & Practical Focus
                    $levelBullet
                    $actionBullet$customLine
                    • Does this concise format fit better, or would you like explicit entry and take-profit targets?
                    """.trimIndent()
                )
            }
        }

        // 2. NEED_ACTIONABLE -> Concrete Tactical Playbook (Entry, TP1, TP2, SL, drivers & invalidation)
        if (effectiveCritiqueCode == MlFeedbackCritique.NEED_ACTIONABLE.code) {
            return if (isId) {
                val stanceHeader = buildString {
                    append("Rencana eksekusi taktis untuk $subjectLabel.")
                    if (signalSentence.isNotBlank()) append(" $signalSentence")
                    if (!customNote.isNullOrBlank()) append(" Disesuaikan dengan catatan Anda: \"$customNote\".")
                }
                val planBullets = if (m != null) {
                    val entryLow = fmtPrice(m.support, m.symbol)
                    val entryHigh = fmtPrice((m.ema20 + m.support) / 2.0, m.symbol)
                    val tp1 = fmtPrice(m.resistance, m.symbol)
                    val tp2 = fmtPrice(m.resistance * (1.0 + (m.atrPercent / 100.0).coerceIn(0.015, 0.06)), m.symbol)
                    val sl = fmtPrice(m.support * (1.0 - (m.atrPercent / 180.0).coerceIn(0.012, 0.04)), m.symbol)
                    """
                    • Zona Beli Bertahap: $entryLow hingga $entryHigh (harga live ${fmtPrice(m.lastPrice, m.symbol)}, EMA 20 di ${fmtPrice(m.ema20, m.symbol)}).
                    • Target Profit: TP1 di $tp1 dan TP2 lanjutan di $tp2.
                    • Batas Proteksi (Stop Loss): di bawah $sl (disesuaikan ATR harian ${fmt2(m.atrPercent)}%).
                    • Pengelolaan Modal: bagi masuk menjadi 2–3 tahap dan jaga risiko per transaksi maks 1,5% dari modal.
                    """.trimIndent()
                } else {
                    """
                    • Zona Eksekusi: fokus cicil bertahap pada aset berkinerja stabil saat menguji support terdekat (breadth pasar ${regime.breadthPercent}%).
                    • Target & Proteksi: kunci profit bertahap di resistance dan pasang Stop Loss berbasis volatilitas ATR-14.
                    • Pengelolaan Modal: batasi risiko maks 1,5% per posisi agar portofolio tetap tahan gejolak.
                    """.trimIndent()
                }
                val driverBullets = buildString {
                    if (customDirectiveBulletId.isNotBlank()) {
                        append(customDirectiveBulletId).append('\n')
                    }
                    if (posDrivers.isNotEmpty()) {
                        append("• Faktor Pendorong Utama: ${posDrivers.joinToString(", ") { it.labelId }}.\n")
                    }
                    if (negDrivers.isNotEmpty()) {
                        append("• Faktor Penahan / Pemicu Batal: ${negDrivers.joinToString(", ") { it.labelId }}.\n")
                    }
                    if (newsDigests.isNotEmpty()) {
                        append("• Katalis Berita: ${LocalNewsDigestEngine.summarizeNewsConsensus(newsDigests, isId = true, subject = m?.symbol ?: subjectLabel)}")
                    } else if (m != null) {
                        append("• Skenario Batal: penutupan kuat di bawah support ${fmtPrice(m.support, m.symbol)} membatalkan skenario naik jangka pendek.")
                    }
                }.trim()
                TextSanitizer.clean(
                    """
                    1. Sinyal & Keputusan Utama
                    $stanceHeader

                    2. Zona Harga & Rencana Eksekusi
                    $planBullets

                    3. Penggerak Utama & Pemicu Batal
                    $driverBullets
                    • Ingin saya sesuaikan simulasi ukuran lot/modal sesuai profil risiko Anda?
                    """.trimIndent()
                )
            } else {
                val stanceHeader = buildString {
                    append("Tactical execution plan for $subjectLabel.")
                    if (signalSentence.isNotBlank()) append(" $signalSentence")
                    if (!customNote.isNullOrBlank()) append(" Tailored to your note: \"$customNote\".")
                }
                val planBullets = if (m != null) {
                    val entryLow = fmtPrice(m.support, m.symbol)
                    val entryHigh = fmtPrice((m.ema20 + m.support) / 2.0, m.symbol)
                    val tp1 = fmtPrice(m.resistance, m.symbol)
                    val tp2 = fmtPrice(m.resistance * (1.0 + (m.atrPercent / 100.0).coerceIn(0.015, 0.06)), m.symbol)
                    val sl = fmtPrice(m.support * (1.0 - (m.atrPercent / 180.0).coerceIn(0.012, 0.04)), m.symbol)
                    """
                    • Staged Entry Zone: $entryLow to $entryHigh (spot ${fmtPrice(m.lastPrice, m.symbol)}, EMA 20 at ${fmtPrice(m.ema20, m.symbol)}).
                    • Profit Targets: TP1 at $tp1 and extended TP2 near $tp2.
                    • Risk Stop (Stop Loss): below $sl (calibrated to ${fmt2(m.atrPercent)}% daily ATR).
                    • Sizing Discipline: split into 2–3 tranches and cap per-trade risk at 1.5% of equity.
                    """.trimIndent()
                } else {
                    """
                    • Execution Focus: scale into leaders near verified support (${regime.breadthPercent}% market breadth).
                    • Risk Cap: keep per-position risk within 1.5% with ATR-based stops.
                    """.trimIndent()
                }
                val driverBullets = buildString {
                    if (customDirectiveBulletEn.isNotBlank()) append(customDirectiveBulletEn).append('\n')
                    if (posDrivers.isNotEmpty()) append("• Supporting Drivers: ${posDrivers.joinToString(", ") { it.labelEn }}.\n")
                    if (negDrivers.isNotEmpty()) append("• Primary Drags / Invalidation: ${negDrivers.joinToString(", ") { it.labelEn }}.\n")
                    if (m != null) append("• Invalidation Trigger: a clean close below ${fmtPrice(m.support, m.symbol)} invalidates the near-term upside setup.")
                }.trim()
                TextSanitizer.clean(
                    """
                    1. Signal & Core Decision
                    $stanceHeader

                    2. Price Zones & Execution Plan
                    $planBullets

                    3. Key Drivers & Invalidation
                    $driverBullets
                    • Would you like a position-sizing breakdown for your target capital?
                    """.trimIndent()
                )
            }
        }

        // 3. NEED_DETAIL -> Deep multi-factor breakdown with learned attributions + full technicals + scenarios
        if (effectiveCritiqueCode == MlFeedbackCritique.NEED_DETAIL.code) {
            return if (isId) {
                val lead = buildString {
                    append("Analisis kuantitatif mendalam untuk $subjectLabel.")
                    if (signalSentence.isNotBlank()) append(" $signalSentence")
                    if (!customNote.isNullOrBlank()) append(" Catatan khusus yang ikut dibedah: \"$customNote\".")
                }
                val factorBullets = buildString {
                    if (posDrivers.isNotEmpty()) {
                        append("• Penopang Utama (bobot positif): ${posDrivers.joinToString(", ") { it.labelId }}.\n")
                    }
                    if (negDrivers.isNotEmpty()) {
                        append("• Penahan Utama (bobot negatif): ${negDrivers.joinToString(", ") { it.labelId }}.\n")
                    }
                    append("• Sentimen & Breadth Pasar: Fear & Greed ${regime.fearAndGreed.score}/100 (${regime.riskRegimeLabelId}), ${regime.breadthPercent}% aset menguat.")
                }
                val techAndNews = buildString {
                    if (customDirectiveBulletId.isNotBlank()) {
                        append(customDirectiveBulletId).append('\n')
                    }
                    if (m != null) {
                        val trendTxt = if (m.lastPrice >= m.ema20) "di atas EMA 20 (${fmtPrice(m.ema20, m.symbol)})" else "di bawah EMA 20 (${fmtPrice(m.ema20, m.symbol)})"
                        append("• Struktur Harga ${m.symbol}: ${fmtPrice(m.lastPrice, m.symbol)} (${fmtSignedPct(m.changePercent)}), $trendTxt, RSI 14 ${fmt2(m.rsi14)}, ATR ${fmt2(m.atrPercent)}%.\n")
                        append("• Peta Level: Support ${fmtPrice(m.support, m.symbol)} dan Resistance ${fmtPrice(m.resistance, m.symbol)}.\n")
                    }
                    closedLoop.dataBulletLinesId.forEach { append(it).append('\n') }
                    if (newsDigests.isNotEmpty()) {
                        append("• Ringkasan Katalis Berita: ${LocalNewsDigestEngine.summarizeNewsConsensus(newsDigests, isId = true, subject = m?.symbol ?: subjectLabel)}\n")
                        newsDigests.take(2).forEach { d ->
                            append(LocalNewsDigestEngine.renderArticleBullet(d, isId = true, subjectHint = m?.symbol)).append('\n')
                        }
                    }
                }.trim()
                val scenarioBullets = if (m != null) {
                    """
                    • Skenario Bullish: bertahan di atas ${fmtPrice(m.ema20, m.symbol)} dan menembus ${fmtPrice(m.resistance, m.symbol)} membuka ruang reli lanjutan.
                    • Skenario Bearish: kehilangan support ${fmtPrice(m.support, m.symbol)} memicu pengujian ulang area lebih rendah; jaga Stop Loss disiplin di bawah ${fmtPrice(m.support * 0.985, m.symbol)}.
                    """.trimIndent()
                } else {
                    "• Skenario Utama: kombinasikan entri bertahap di area support dengan proteksi kas dan Stop Loss berbasis ATR."
                }
                TextSanitizer.clean(
                    """
                    1. Ringkasan Eksekutif & Probabilitas Arah
                    $lead

                    2. Faktor Pendorong vs Penahan Risiko
                    $factorBullets

                    3. Data Teknikal Lengkap & Katalis Berita
                    $techAndNews

                    4. Skenario Bullish, Bearish & Proteksi Modal
                    $scenarioBullets
                    • Apakah ada indikator, horizon waktu, atau saham pembanding lain yang ingin Anda tambahkan?
                    """.trimIndent()
                )
            } else {
                val lead = buildString {
                    append("Deep quantitative analysis for $subjectLabel.")
                    if (signalSentence.isNotBlank()) append(" $signalSentence")
                    if (!customNote.isNullOrBlank()) append(" Additional focus: \"$customNote\".")
                }
                val factorBullets = buildString {
                    if (posDrivers.isNotEmpty()) append("• Positive Drivers: ${posDrivers.joinToString(", ") { it.labelEn }}.\n")
                    if (negDrivers.isNotEmpty()) append("• Risk Drags: ${negDrivers.joinToString(", ") { it.labelEn }}.\n")
                    append("• Broad Market Regime: Fear & Greed ${regime.fearAndGreed.score}/100 (${regime.riskRegimeLabelEn}), ${regime.breadthPercent}% positive breadth.")
                }
                val techAndNews = buildString {
                    if (customDirectiveBulletEn.isNotBlank()) {
                        append(customDirectiveBulletEn).append('\n')
                    }
                    if (m != null) {
                        append("• ${m.symbol} Structure: ${fmtPrice(m.lastPrice, m.symbol)} (${fmtSignedPct(m.changePercent)}), EMA 20 ${fmtPrice(m.ema20, m.symbol)}, RSI 14 ${fmt2(m.rsi14)}, ATR ${fmt2(m.atrPercent)}%.\n")
                        append("• Key Levels: Support ${fmtPrice(m.support, m.symbol)} | Resistance ${fmtPrice(m.resistance, m.symbol)}.\n")
                    }
                    closedLoop.dataBulletLinesEn.forEach { append(it).append('\n') }
                    if (newsDigests.isNotEmpty()) {
                        append("• News Consensus: ${LocalNewsDigestEngine.summarizeNewsConsensus(newsDigests, isId = false, subject = m?.symbol ?: subjectLabel)}")
                    }
                }.trim()
                val scenarioBullets = if (m != null) {
                    """
                    • Bullish Path: holding above ${fmtPrice(m.ema20, m.symbol)} and clearing ${fmtPrice(m.resistance, m.symbol)} opens continuation upside.
                    • Bearish Risk: losing ${fmtPrice(m.support, m.symbol)} exposes deeper pullback; anchor stops below ${fmtPrice(m.support * 0.985, m.symbol)}.
                    """.trimIndent()
                } else {
                    "• Core Strategy: scale entries near verified support with ATR-calibrated downside protection."
                }
                TextSanitizer.clean(
                    """
                    1. Executive Overview & Calibrated Bias
                    $lead

                    2. Supporting Drivers vs Risk Drags
                    $factorBullets

                    3. Full Technical Structure & Catalysts
                    $techAndNews

                    4. Bullish vs Bearish Scenarios
                    $scenarioBullets
                    • Would you like to compare this against another ticker or adjust the holding horizon?
                    """.trimIndent()
                )
            }
        }

        // 4. WRONG_FOCUS or customNote refocus -> Pivot directly onto the user's requested angle
        return if (isId) {
            val focusHeader = if (!customNote.isNullOrBlank()) {
                "Fokus analisis dipertajam sesuai permintaan Anda (\"$customNote\") dengan acuan live pada $subjectLabel."
            } else {
                "Analisis terfokus pada data live $subjectLabel dan indikator kuantitatif terkini."
            }
            val leadWithSignal = if (signalSentence.isNotBlank()) "$focusHeader $signalSentence" else focusHeader
            val corePoints = buildString {
                if (customDirectiveBulletId.isNotBlank()) {
                    append(customDirectiveBulletId).append('\n')
                }
                if (newsDigests.isNotEmpty()) {
                    append("• Inti Katalis Terkait: ${LocalNewsDigestEngine.summarizeNewsConsensus(newsDigests, isId = true, subject = m?.symbol ?: subjectLabel)}\n")
                    newsDigests.take(2).forEach { d ->
                        append(LocalNewsDigestEngine.renderArticleBullet(d, isId = true, subjectHint = m?.symbol)).append('\n')
                    }
                }
                if (m != null) {
                    append("• Data Live ${m.symbol}: harga ${fmtPrice(m.lastPrice, m.symbol)} (${fmtSignedPct(m.changePercent)}), Support ${fmtPrice(m.support, m.symbol)}, Resistance ${fmtPrice(m.resistance, m.symbol)}, RSI ${fmt2(m.rsi14)}.\n")
                } else {
                    matchedSnaps.take(2).forEach { s ->
                        val sm = UnifiedQuantFormulaEngine.computeSnapshotMetrics(s)
                        append("• ${sm.symbol}: ${fmtPrice(sm.lastPrice, sm.symbol)} (${fmtSignedPct(sm.changePercent)}), Support ${fmtPrice(sm.support, sm.symbol)}, Resistance ${fmtPrice(sm.resistance, sm.symbol)}.\n")
                    }
                }
                if (posDrivers.isNotEmpty() || negDrivers.isNotEmpty()) {
                    val driverTxt = (posDrivers.take(2).map { "+${it.labelId}" } + negDrivers.take(1).map { "-${it.labelId}" }).joinToString(", ")
                    append("• Penggerak Dominan Terukur: $driverTxt.")
                }
            }.trim()
            val nextAction = if (m != null) {
                "• Langkah Praktis: pantau reaksi harga di kisaran support ${fmtPrice(m.support, m.symbol)} hingga EMA 20 (${fmtPrice(m.ema20, m.symbol)}), dengan batas risiko di bawah ${fmtPrice(m.support * 0.985, m.symbol)}."
            } else {
                "• Langkah Praktis: gunakan pendekatan bertahap sesuai rezim pasar (${regime.riskRegimeLabelId}) dan batasi risiko per posisi maks 1,5%."
            }
            TextSanitizer.clean(
                """
                1. Jawaban Terfokus Sesuai Permintaan
                $leadWithSignal

                2. Bukti Data & Katalis Terkait
                $corePoints

                3. Tindak Lanjut Praktis
                $nextAction
                • Apakah sudut pandang baru ini sudah sesuai dengan yang Anda cari, atau ada aset/angka spesifik lain yang ingin dicek?
                """.trimIndent()
            )
        } else {
            val focusHeader = if (!customNote.isNullOrBlank()) {
                "Analysis refocused on \"$customNote\" using live $subjectLabel data."
            } else {
                "Analysis refocused on live $subjectLabel structure and quantitative signals."
            }
            val leadWithSignal = if (signalSentence.isNotBlank()) "$focusHeader $signalSentence" else focusHeader
            val corePoints = buildString {
                if (customDirectiveBulletEn.isNotBlank()) {
                    append(customDirectiveBulletEn).append('\n')
                }
                if (newsDigests.isNotEmpty()) {
                    append("• Relevant Catalyst: ${LocalNewsDigestEngine.summarizeNewsConsensus(newsDigests, isId = false, subject = m?.symbol ?: subjectLabel)}\n")
                }
                if (m != null) {
                    append("• ${m.symbol} Live Data: ${fmtPrice(m.lastPrice, m.symbol)} (${fmtSignedPct(m.changePercent)}), Support ${fmtPrice(m.support, m.symbol)}, Resistance ${fmtPrice(m.resistance, m.symbol)}, RSI ${fmt2(m.rsi14)}.\n")
                }
                if (posDrivers.isNotEmpty() || negDrivers.isNotEmpty()) {
                    val driverTxt = (posDrivers.take(2).map { "+${it.labelEn}" } + negDrivers.take(1).map { "-${it.labelEn}" }).joinToString(", ")
                    append("• Measured Signal Drivers: $driverTxt.")
                }
            }.trim()
            val nextAction = if (m != null) {
                "• Practical Step: watch reaction around support ${fmtPrice(m.support, m.symbol)} to EMA 20 (${fmtPrice(m.ema20, m.symbol)}), with risk capped below ${fmtPrice(m.support * 0.985, m.symbol)}."
            } else {
                "• Practical Step: stage entries around verified support aligned with the ${regime.riskRegimeLabelEn.lowercase(Locale.US)} regime."
            }
            TextSanitizer.clean(
                """
                1. Refocused Direct Answer
                $leadWithSignal

                2. Matched Data & Catalysts
                $corePoints

                3. Practical Next Step
                $nextAction
                • Does this refocused angle match what you needed, or would you like to drill into a specific ticker or level?
                """.trimIndent()
            )
        }
    }

    /**
     * Synthesizes a direct, concrete answer bullet specifically addressing whatever the user typed
     * in `customNote` (e.g., target price/TP/SL, lot/capital calculation, comparison, news catalyst,
     * dividend/fundamental, or candlestick/timeframe) so the response always matches the user's typing.
     */
    private fun buildCustomNoteTailoredBullet(
        customNote: String?,
        primaryMetrics: SnapshotQuantMetrics?,
        matchedSnaps: List<MarketAssetSnapshot>,
        newsDigests: List<NewsArticleDigest>,
        regime: CrossAssetRegimeSummary,
        isId: Boolean
    ): String {
        val note = customNote?.trim()?.takeIf { it.isNotBlank() } ?: return ""
        val nl = note.lowercase(Locale.US)
        val m = primaryMetrics

        val wantsTargets = listOf("target", "tp", "sl", "stop loss", "take profit", "entry", "entri", "support", "resistance", "level", "harga").any { nl.contains(it) }
        val wantsRiskOrLot = listOf("risiko", "risk", "modal", "lot", "ukuran", "size", "sizing", "kelly", "porsi", "alokasi").any { nl.contains(it) }
        val wantsNews = listOf("berita", "news", "katalis", "catalyst", "sentimen", "alasan", "kenapa", "mengapa", "why").any { nl.contains(it) }
        val wantsCompare = matchedSnaps.size >= 2 || listOf("banding", "vs", "compare", "dibanding").any { nl.contains(it) }

        return if (isId) {
            buildString {
                append("• Jawaban Khusus Sesuai Ketikan Anda (\"$note\"): ")
                when {
                    wantsCompare && matchedSnaps.size >= 2 -> {
                        val s1 = UnifiedQuantFormulaEngine.computeSnapshotMetrics(matchedSnaps[0])
                        val s2 = UnifiedQuantFormulaEngine.computeSnapshotMetrics(matchedSnaps[1])
                        append("Perbandingan langsung ${s1.symbol} (${fmtPrice(s1.lastPrice, s1.symbol)}, ${fmtSignedPct(s1.changePercent)}, RSI ${fmt2(s1.rsi14)}) vs ${s2.symbol} (${fmtPrice(s2.lastPrice, s2.symbol)}, ${fmtSignedPct(s2.changePercent)}, RSI ${fmt2(s2.rsi14)}). ")
                        val stronger = if (s1.changePercent >= s2.changePercent) s1.symbol else s2.symbol
                        append("Momentum relatif saat ini dipimpin oleh $stronger.")
                    }
                    wantsTargets && m != null -> {
                        val entryLow = fmtPrice(m.support, m.symbol)
                        val entryHigh = fmtPrice((m.ema20 + m.support) / 2.0, m.symbol)
                        val tp1 = fmtPrice(m.resistance, m.symbol)
                        val tp2 = fmtPrice(m.resistance * (1.0 + (m.atrPercent / 100.0).coerceIn(0.015, 0.06)), m.symbol)
                        val sl = fmtPrice(m.support * (1.0 - (m.atrPercent / 180.0).coerceIn(0.012, 0.04)), m.symbol)
                        append("Untuk ${m.symbol} (spot ${fmtPrice(m.lastPrice, m.symbol)}), zona akumulasi bertahap berada di $entryLow–$entryHigh, target profit TP1 di $tp1, TP2 di $tp2, dan batas proteksi Stop Loss di bawah $sl (ATR ${fmt2(m.atrPercent)}%).")
                    }
                    wantsRiskOrLot && m != null -> {
                        val sl = fmtPrice(m.support * (1.0 - (m.atrPercent / 180.0).coerceIn(0.012, 0.04)), m.symbol)
                        append("Pada volatilitas ATR harian ${fmt2(m.atrPercent)}% untuk ${m.symbol}, batasi risiko maksimal 1,0%–1,5% dari total ekuitas per transaksi, bagi pembelian menjadi 2–3 tahap di dekat support ${fmtPrice(m.support, m.symbol)}, dan disiplin pasang Stop Loss di bawah $sl.")
                    }
                    wantsNews && newsDigests.isNotEmpty() -> {
                        append(LocalNewsDigestEngine.summarizeNewsConsensus(newsDigests, isId = true, subject = m?.symbol ?: note))
                    }
                    m != null -> {
                        val trend = if (m.lastPrice >= m.ema20) "bertahan di atas EMA 20 (${fmtPrice(m.ema20, m.symbol)})" else "menguji area di bawah EMA 20 (${fmtPrice(m.ema20, m.symbol)})"
                        append("${m.symbol} saat ini diperdagangkan di ${fmtPrice(m.lastPrice, m.symbol)} (${fmtSignedPct(m.changePercent)}), $trend dengan Support ${fmtPrice(m.support, m.symbol)}, Resistance ${fmtPrice(m.resistance, m.symbol)}, dan RSI ${fmt2(m.rsi14)}.")
                    }
                    else -> {
                        append("Dalam rezim pasar ${regime.riskRegimeLabelId} (Fear & Greed ${regime.fearAndGreed.score}/100, breadth ${regime.breadthPercent}%), prioritaskan eksekusi bertahap di dekat support terverifikasi dengan batas risiko 1,5% per posisi.")
                    }
                }
            }
        } else {
            buildString {
                append("• Direct Response to Your Typed Note (\"$note\"): ")
                when {
                    wantsCompare && matchedSnaps.size >= 2 -> {
                        val s1 = UnifiedQuantFormulaEngine.computeSnapshotMetrics(matchedSnaps[0])
                        val s2 = UnifiedQuantFormulaEngine.computeSnapshotMetrics(matchedSnaps[1])
                        append("Head-to-head ${s1.symbol} (${fmtPrice(s1.lastPrice, s1.symbol)}, ${fmtSignedPct(s1.changePercent)}, RSI ${fmt2(s1.rsi14)}) vs ${s2.symbol} (${fmtPrice(s2.lastPrice, s2.symbol)}, ${fmtSignedPct(s2.changePercent)}, RSI ${fmt2(s2.rsi14)}).")
                    }
                    wantsTargets && m != null -> {
                        val entryLow = fmtPrice(m.support, m.symbol)
                        val entryHigh = fmtPrice((m.ema20 + m.support) / 2.0, m.symbol)
                        val tp1 = fmtPrice(m.resistance, m.symbol)
                        val tp2 = fmtPrice(m.resistance * (1.0 + (m.atrPercent / 100.0).coerceIn(0.015, 0.06)), m.symbol)
                        val sl = fmtPrice(m.support * (1.0 - (m.atrPercent / 180.0).coerceIn(0.012, 0.04)), m.symbol)
                        append("For ${m.symbol} (spot ${fmtPrice(m.lastPrice, m.symbol)}), staged entry sits at $entryLow–$entryHigh, profit targets at TP1 $tp1 and TP2 $tp2, with Stop Loss protection below $sl (ATR ${fmt2(m.atrPercent)}%).")
                    }
                    wantsRiskOrLot && m != null -> {
                        val sl = fmtPrice(m.support * (1.0 - (m.atrPercent / 180.0).coerceIn(0.012, 0.04)), m.symbol)
                        append("With ${m.symbol} daily ATR at ${fmt2(m.atrPercent)}%, cap risk at 1.0%–1.5% of total equity per trade, split entries into 2–3 tranches near ${fmtPrice(m.support, m.symbol)}, and anchor stops below $sl.")
                    }
                    wantsNews && newsDigests.isNotEmpty() -> {
                        append(LocalNewsDigestEngine.summarizeNewsConsensus(newsDigests, isId = false, subject = m?.symbol ?: note))
                    }
                    m != null -> {
                        append("${m.symbol} trades at ${fmtPrice(m.lastPrice, m.symbol)} (${fmtSignedPct(m.changePercent)}) with Support ${fmtPrice(m.support, m.symbol)}, Resistance ${fmtPrice(m.resistance, m.symbol)}, EMA 20 ${fmtPrice(m.ema20, m.symbol)}, and RSI ${fmt2(m.rsi14)}.")
                    }
                    else -> {
                        append("Under the current ${regime.riskRegimeLabelEn} regime (Fear & Greed ${regime.fearAndGreed.score}/100, ${regime.breadthPercent}% positive breadth), stage entries near verified support with a 1.5% risk cap.")
                    }
                }
            }
        }
    }

    private fun extractFallbackUsdIdrFromContext(liveMarketContext: String): Double? {
        val match = Regex("""USD/IDR[:\s]+(?:Rp|IDR)?\s*([0-9][0-9.,]+)""", RegexOption.IGNORE_CASE)
            .find(liveMarketContext) ?: return null
        val rawNum = match.groupValues[1].replace(",", "").replace(".", "")
        return rawNum.toDoubleOrNull()?.takeIf { it in 10_000.0..30_000.0 }
    }

    private fun writeFxUsdIdrResearchReport(
        cleanQ: String,
        angle: QuestionAngle,
        depthProfile: ResponseDepthProfile,
        usdIdrSnap: MarketAssetSnapshot?,
        liveMarketContext: String,
        newsDigests: List<NewsArticleDigest>,
        pipeline: OrchestrationResult,
        language: AppLanguage,
        mlExplanation: MlPredictionExplanation? = null
    ): String {
        val isId = language == AppLanguage.ID
        val mlNote = mlExplanation?.let { if (isId) " ${it.primarySignalSentenceId}" else " ${it.primarySignalSentenceEn}" }.orEmpty()
        val metrics = usdIdrSnap?.let { UnifiedQuantFormulaEngine.computeSnapshotMetrics(it) }
        val closedLoop = usdIdrSnap?.let {
            QuantitativeAiContextBridge.evaluateResearchQueryClosedLoop(
                matchedSnapshots = listOf(it),
                headlines = newsDigests.map { d -> d.headline },
                language = language
            )
        }
        val fxKalman = pipeline.kalmanStates.firstOrNull { it.symbol.equals("USDIDR", ignoreCase = true) }
        val liveRate = metrics?.lastPrice ?: extractFallbackUsdIdrFromContext(liveMarketContext)
        val rateStr = liveRate?.let { fmtPrice(it, "USDIDR") } ?: if (isId) "data kurs sedang disinkronkan" else "syncing live rate"
        val chgPct = metrics?.changePercent ?: 0.0
        val chgStr = fmtSignedPct(chgPct)
        val estDailyRpRange = if (metrics != null && metrics.lastPrice > 0.0) {
            (metrics.lastPrice * (metrics.atrPercent / 100.0)).coerceAtLeast(25.0)
        } else null

        val fxDirectionId = when {
            metrics == null -> "tercatat di sekitar $rateStr per 1 Dolar AS"
            chgPct > 0.08 -> "menguat ke $rateStr ($chgStr), berarti Dolar AS sedang menguat terhadap Rupiah"
            chgPct < -0.08 -> "turun ke $rateStr ($chgStr), berarti Rupiah sedang menguat terhadap Dolar AS"
            else -> "bergerak stabil di sekitar $rateStr ($chgStr)"
        }
        val fxDirectionEn = when {
            metrics == null -> "sits near $rateStr per 1 USD"
            chgPct > 0.08 -> "climbed to $rateStr ($chgStr), meaning USD is strengthening against IDR"
            chgPct < -0.08 -> "eased to $rateStr ($chgStr), meaning IDR is strengthening against USD"
            else -> "is trading steadily near $rateStr ($chgStr)"
        }

        val newsSectionBullets = if (newsDigests.isNotEmpty()) {
            val consensus = LocalNewsDigestEngine.summarizeNewsConsensus(newsDigests, isId = isId, subject = "USD/IDR")
            val itemBullets = newsDigests.joinToString("\n") { d ->
                LocalNewsDigestEngine.renderArticleBullet(d, isId = isId, subjectHint = "kurs USD/IDR")
            }
            "• $consensus\n$itemBullets"
        } else {
            if (isId) {
                "• Arah USD/IDR saat ini ditentukan oleh selisih suku bunga The Fed vs Bank Indonesia (BI Rate), pergerakan indeks Dolar AS (DXY), dan arus dana obligasi."
            } else {
                "• USD/IDR direction currently reflects the Fed vs Bank Indonesia rate spread, DXY momentum, and bond flows."
            }
        }

        if (depthProfile == ResponseDepthProfile.SHORT_DIRECT) {
            return if (isId) {
                val quickLevels = if (metrics != null) {
                    "• Level Kunci: Support ${fmtPrice(metrics.support, "USDIDR")}, Resistance ${fmtPrice(metrics.resistance, "USDIDR")}, RSI 14 di ${fmt2(metrics.rsi14)}.\n" +
                        "• Panduan Konversi: Untuk beli USD lebih nyaman cicil mendekati ${fmtPrice(metrics.support, "USDIDR")} daripada mengejar di pucuk."
                } else {
                    "• Acuan live: $rateStr per 1 USD. Lakukan penukaran bertahap untuk meredam fluktuasi harian."
                }
                TextSanitizer.clean(
                    """
                    1. Posisi Kurs USD/IDR Live
                    Kurs USD/IDR saat ini $fxDirectionId.

                    2. Level Kunci & Panduan Singkat
                    $quickLevels
                    • Ingin saya uraikan katalis berita makro The Fed/BI atau dampak kurs ini terhadap saham/emas Anda?
                    """.trimIndent()
                )
            } else {
                val quickLevels = if (metrics != null) {
                    "• Key Levels: Support ${fmtPrice(metrics.support, "USDIDR")}, Resistance ${fmtPrice(metrics.resistance, "USDIDR")}, RSI 14 at ${fmt2(metrics.rsi14)}.\n" +
                        "• Conversion Tip: Stage USD purchases closer to ${fmtPrice(metrics.support, "USDIDR")} rather than chasing highs."
                } else {
                    "• Live reference: $rateStr per 1 USD. Stage conversions across tranches."
                }
                TextSanitizer.clean(
                    """
                    1. Live USD/IDR Rate
                    Live USD/IDR $fxDirectionEn.

                    2. Key Levels & Quick Guidance
                    $quickLevels
                    • Would you like a breakdown of Fed/BI macro drivers or how this FX move affects gold and US/IDX stocks?
                    """.trimIndent()
                )
            }
        }

        return if (isId) {
            val leadParagraph = when (angle) {
                QuestionAngle.LIVE_PRICE_CHECK -> "Kurs USD/IDR live saat ini $fxDirectionId."
                QuestionAngle.NEWS_AND_REASON ->
                    if (newsDigests.isNotEmpty()) {
                        "Kurs USD/IDR saat ini $fxDirectionId. ${LocalNewsDigestEngine.summarizeNewsConsensus(newsDigests, isId = true, subject = "USD/IDR")}"
                    } else {
                        "Kurs USD/IDR saat ini $fxDirectionId, dipengaruhi dinamika DXY global dan posisi teknikal valas."
                    }
                QuestionAngle.BUY_SELL_DECISION ->
                    if (metrics != null) {
                        val buyTone = when {
                            metrics.rsi14 >= 65.0 -> "KEPUTUSAN VALAS: TUNGGU KOREKSI — kurs sudah mendekati area tinggi jangka pendek (RSI ${fmt2(metrics.rsi14)}), sebaiknya tunggu koreksi ke ${fmtPrice(metrics.support, "USDIDR")}."
                            metrics.rsi14 <= 38.0 -> "KEPUTUSAN VALAS: AKUMULASI BERTAHAP — kurs dekat area rendah jangka pendek (RSI ${fmt2(metrics.rsi14)}), cukup menarik untuk cicil beli Dolar bertahap."
                            else -> "KEPUTUSAN VALAS: KONVERSI BERTAHAP — kurs bergerak di area tengah antara support ${fmtPrice(metrics.support, "USDIDR")} dan resistance ${fmtPrice(metrics.resistance, "USDIDR")}."
                        }
                        "$buyTone Kurs USD/IDR saat ini $fxDirectionId."
                    } else "Kurs USD/IDR saat ini $fxDirectionId. Lakukan konversi bertahap untuk menghindari gejolak harian."
                else -> "Kurs USD/IDR saat ini $fxDirectionId.$mlNote"
            }

            val technicalBullets = if (metrics != null) {
                val trendVsEma = if (metrics.lastPrice >= metrics.ema20) "di atas EMA 20 (${fmtPrice(metrics.ema20, "USDIDR")}), bias Dolar masih kuat"
                else "di bawah EMA 20 (${fmtPrice(metrics.ema20, "USDIDR")}), tekanan Dolar mulai mereda"
                val atrRangeText = estDailyRpRange?.let { " (±Rp ${String.format(Locale.US, "%,.0f", it)}/hari)" }.orEmpty()
                buildString {
                    append("• Posisi Tren: kurs live $rateStr berada $trendVsEma.\n")
                    append("• Momentum & Rentang: RSI 14 di ${fmt2(metrics.rsi14)}, ATR harian ${fmt2(metrics.atrPercent)}%$atrRangeText.\n")
                    append("• Batas Kunci: Support di ${fmtPrice(metrics.support, "USDIDR")} dan Resistance di ${fmtPrice(metrics.resistance, "USDIDR")}.")
                    fxKalman?.let { k ->
                        append("\n• Filter Kalman 1D: estimasi bersih ${fmtPrice(k.filteredPrice, "USDIDR")} (kecepatan ${fmtSignedPct(k.velocityPct)}).")
                    }
                    if (depthProfile == ResponseDepthProfile.DEEP) {
                        closedLoop?.dataBulletLinesId?.forEach { line -> append("\n").append(line) }
                    }
                }
            } else {
                "• Acuan kurs live berada di $rateStr per USD (Posterior Bayesian ${pipeline.bayesianBullishPosteriorPct}%)."
            }

            val strategyBullets = if (metrics != null) {
                """
                • Opsi 1 — Akumulasi / Konversi USD: Cicil bertahap di dekat area support ${fmtPrice(metrics.support, "USDIDR")} (acuan EMA 20 di ${fmtPrice(metrics.ema20, "USDIDR")}).
                • Opsi 2 — Realisasi / Penukaran ke Rupiah: Manfaatkan pengujian area resistance ${fmtPrice(metrics.resistance, "USDIDR")} dan hindari mengejar kenaikan di pucuk.
                • Mitigasi Risiko Portofolio: Penembusan di atas ${fmtPrice(metrics.resistance, "USDIDR")} memperkuat nilai aset berbasis USD dan emas dalam Rupiah.
                """.trimIndent()
            } else {
                """
                • Strategi Konversi Bertahap: Bagi penukaran valas menjadi 2–3 tahap untuk meredam volatilitas intraday.
                • Mitigasi Risiko Nilai Tukar: Hindari eksekusi penuh pada satu titik harga saat rilis data makro utama.
                """.trimIndent()
            }

            TextSanitizer.clean(
                """
                1. Posisi Kurs USD/IDR Saat Ini
                $leadParagraph

                2. Penggerak Makro & Berita Kurs
                $newsSectionBullets

                3. Level Kunci & Data Teknikal
                $technicalBullets

                4. Pilihan Eksekusi & Manajemen Risiko Valas
                $strategyBullets
                • Apakah Anda ingin menganalisis dampak pergerakan kurs ini ke saham AS, emas, atau saham perbankan IDX?
                """.trimIndent()
            )
        } else {
            val leadParagraph = when (angle) {
                QuestionAngle.LIVE_PRICE_CHECK -> "Live USD/IDR $fxDirectionEn."
                QuestionAngle.NEWS_AND_REASON ->
                    if (newsDigests.isNotEmpty()) {
                        "Live USD/IDR $fxDirectionEn. ${LocalNewsDigestEngine.summarizeNewsConsensus(newsDigests, isId = false, subject = "USD/IDR")}"
                    } else {
                        "Live USD/IDR $fxDirectionEn, driven primarily by DXY positioning and technical levels."
                    }
                else -> "Live USD/IDR $fxDirectionEn.$mlNote"
            }

            val technicalBullets = if (metrics != null) {
                val trendVsEma = if (metrics.lastPrice >= metrics.ema20) "above EMA 20 (${fmtPrice(metrics.ema20, "USDIDR")}), keeping bias tilted toward USD strength"
                else "below EMA 20 (${fmtPrice(metrics.ema20, "USDIDR")}), signaling softer USD pressure"
                buildString {
                    append("• Trend Bias: $rateStr sits $trendVsEma.\n")
                    append("• Key Levels: Support at ${fmtPrice(metrics.support, "USDIDR")}, Resistance at ${fmtPrice(metrics.resistance, "USDIDR")}, RSI 14 at ${fmt2(metrics.rsi14)}.")
                    fxKalman?.let { k ->
                        append("\n• 1D Kalman Estimate: ${fmtPrice(k.filteredPrice, "USDIDR")} (velocity ${fmtSignedPct(k.velocityPct)}).")
                    }
                    if (depthProfile == ResponseDepthProfile.DEEP) {
                        closedLoop?.dataBulletLinesEn?.forEach { line -> append("\n").append(line) }
                    }
                }
            } else "• Live reference rate sits at $rateStr per USD."

            val strategyBullets = if (metrics != null) {
                """
                • Option 1 — Staged USD Accumulation: Scale purchases closer to support at ${fmtPrice(metrics.support, "USDIDR")} (EMA 20 at ${fmtPrice(metrics.ema20, "USDIDR")}).
                • Option 2 — IDR Conversion / Trimming: Lock favorable rates near resistance at ${fmtPrice(metrics.resistance, "USDIDR")} rather than chasing spikes.
                """.trimIndent()
            } else "• Split USD/IDR conversions across 2–3 tranches to smooth out daily FX swings."

            TextSanitizer.clean(
                """
                1. Live USD/IDR Rate Snapshot
                $leadParagraph

                2. FX Drivers & News
                $newsSectionBullets

                3. Technical Structure & Key Levels
                $technicalBullets

                4. Execution Options & FX Risk Management
                $strategyBullets
                • Would you like me to check how this FX trend impacts gold or US/IDX equities?
                """.trimIndent()
            )
        }
    }

    private fun writeSingleAssetResearchReport(
        cleanQ: String,
        angle: QuestionAngle,
        depthProfile: ResponseDepthProfile,
        primarySnap: MarketAssetSnapshot,
        secondarySnap: MarketAssetSnapshot?,
        newsDigests: List<NewsArticleDigest>,
        liveHeadlines: List<MarketHeadline>,
        pipeline: OrchestrationResult,
        language: AppLanguage,
        mlExplanation: MlPredictionExplanation? = null
    ): String {
        val isId = language == AppLanguage.ID
        val mlSignalNote = mlExplanation?.let { if (isId) " ${it.primarySignalSentenceId}" else " ${it.primarySignalSentenceEn}" }.orEmpty()
        val m = UnifiedQuantFormulaEngine.computeSnapshotMetrics(primarySnap)
        val m2 = secondarySnap?.let { UnifiedQuantFormulaEngine.computeSnapshotMetrics(it) }
        val snapsForLoop = listOfNotNull(primarySnap, secondarySnap)
        val closedLoop = QuantitativeAiContextBridge.evaluateResearchQueryClosedLoop(
            matchedSnapshots = snapsForLoop,
            headlines = liveHeadlines,
            language = language
        )
        val fcPrimary = QuantitativeAiContextBridge.evaluateSnapshotClosedLoop(
            snapshot = primarySnap,
            language = language,
            newsSentimentScore = QuantitativeAiContextBridge.computeNewsSentimentScore(liveHeadlines)
        )
        val kalmanPrimary = pipeline.kalmanStates.firstOrNull { it.symbol.equals(m.symbol, ignoreCase = true) }
        val priceStr = fmtPrice(m.lastPrice, m.symbol)
        val pctStr = fmtSignedPct(m.changePercent)
        val aboveEma = m.lastPrice >= m.ema20

        val explicitVerdictId = when {
            aboveEma && m.rsi14 in 40.0..66.0 -> "KEPUTUSAN ${m.symbol}: AKUMULASI BERTAHAP (BUY ON DIP)"
            m.rsi14 > 66.0 -> "KEPUTUSAN ${m.symbol}: TUNGGU KOREKSI DISKON (HINDARI FOMO DI PUCUK)"
            m.rsi14 < 36.0 -> "KEPUTUSAN ${m.symbol}: PANTAU KONFIRMASI PANTULAN SUPPORT (OVERSOLD)"
            else -> "KEPUTUSAN ${m.symbol}: WAIT & SEE / ENTRIE SELEKTIF DI SUPPORT"
        }
        val explicitVerdictEn = when {
            aboveEma && m.rsi14 in 40.0..66.0 -> "VERDICT ON ${m.symbol}: STAGED ACCUMULATION (BUY ON DIP)"
            m.rsi14 > 66.0 -> "VERDICT ON ${m.symbol}: WAIT FOR PULLBACK (AVOID CHASING EXTENDED RSI)"
            m.rsi14 < 36.0 -> "VERDICT ON ${m.symbol}: WATCH SUPPORT BOUNCE CONFIRMATION (OVERSOLD)"
            else -> "VERDICT ON ${m.symbol}: SELECTIVE / WAIT FOR SUPPORT OR EMA 20 RECLAIM"
        }

        val newsSectionBullets = if (newsDigests.isNotEmpty()) {
            val consensus = LocalNewsDigestEngine.summarizeNewsConsensus(newsDigests, isId = isId, subject = m.symbol)
            val bullets = newsDigests.joinToString("\n") { d ->
                LocalNewsDigestEngine.renderArticleBullet(d, isId = isId, subjectHint = m.symbol)
            }
            "• $consensus\n$bullets"
        } else {
            if (isId) {
                "• Pergerakan ${m.symbol} ($pctStr ke $priceStr) hari ini terutama digerakkan oleh struktur teknikal, aliran likuiditas institusi, dan rotasi sektor."
            } else {
                "• ${m.symbol}'s $pctStr move to $priceStr today is primarily driven by technical positioning, institutional liquidity flow, and sector rotation."
            }
        }

        if (depthProfile == ResponseDepthProfile.SHORT_DIRECT) {
            return if (isId) {
                val trendShort = if (aboveEma) "bertahan di atas EMA 20 (${fmtPrice(m.ema20, m.symbol)})" else "di bawah EMA 20 (${fmtPrice(m.ema20, m.symbol)})"
                val oddsShort = fcPrimary?.let {
                    " Peluang 5 candle condong ${if (it.bullishProbabilityPct >= it.bearishProbabilityPct) "naik (${it.bullishProbabilityPct}%)" else "turun (${it.bearishProbabilityPct}%)"}."
                }.orEmpty()
                val directLead = "$explicitVerdictId — ${m.displayName} (${m.symbol}) berada di $priceStr ($pctStr), $trendShort.$oddsShort$mlSignalNote"
                val actionShort = if (aboveEma) {
                    "Pantau area entri bertahap di dekat ${fmtPrice(m.ema20, m.symbol)}–${fmtPrice(m.support, m.symbol)} dengan proteksi Stop Loss di bawah ${fmtPrice(m.support * 0.985, m.symbol)}."
                } else {
                    "Tunggu stabilisasi di support ${fmtPrice(m.support, m.symbol)} atau pemulihan ke atas EMA 20 (${fmtPrice(m.ema20, m.symbol)})."
                }
                TextSanitizer.clean(
                    """
                    1. Keputusan & Jawaban Langsung: ${m.symbol}
                    $directLead

                    2. Level Kunci & Tindak Lanjut
                    • Support / Resistance: ${fmtPrice(m.support, m.symbol)} / ${fmtPrice(m.resistance, m.symbol)} (RSI 14: ${fmt2(m.rsi14)}, ATR: ${fmt2(m.atrPercent)}%).
                    • Rencana Praktis: $actionShort
                    • Ingin saya bahas berita katalisnya lebih detail, target TP/SL lengkap, atau bandingkan ${m.symbol} dengan saham lain?
                    """.trimIndent()
                )
            } else {
                val trendShort = if (aboveEma) "holding above EMA 20 (${fmtPrice(m.ema20, m.symbol)})" else "below EMA 20 (${fmtPrice(m.ema20, m.symbol)})"
                val oddsShort = fcPrimary?.let {
                    " 5-candle model leans ${if (it.bullishProbabilityPct >= it.bearishProbabilityPct) "${it.bullishProbabilityPct}% bullish" else "${it.bearishProbabilityPct}% bearish"}."
                }.orEmpty()
                val directLead = "$explicitVerdictEn — ${m.displayName} (${m.symbol}) trades at $priceStr ($pctStr), $trendShort.$oddsShort"
                TextSanitizer.clean(
                    """
                    1. Direct Verdict: ${m.symbol}
                    $directLead

                    2. Key Levels & Next Step
                    • Support / Resistance: ${fmtPrice(m.support, m.symbol)} / ${fmtPrice(m.resistance, m.symbol)} (RSI 14: ${fmt2(m.rsi14)}, ATR: ${fmt2(m.atrPercent)}%).
                    • Practical Focus: ${if (aboveEma) "Watch pullbacks near ${fmtPrice(m.support, m.symbol)} with stops below ${fmtPrice(m.support * 0.985, m.symbol)}." else "Await stabilization near ${fmtPrice(m.support, m.symbol)} or reclaim of EMA 20."}
                    • Would you like deeper news catalysts, full TP/SL levels, or a comparison with another asset?
                    """.trimIndent()
                )
            }
        }

        return if (isId) {
            val trendShort = if (aboveEma) "bertahan di atas EMA 20 (${fmtPrice(m.ema20, m.symbol)})" else "masih berada di bawah EMA 20 (${fmtPrice(m.ema20, m.symbol)})"
            val hmmPart = fcPrimary?.hmmRegime?.let { " dengan rezim ${it.regime.labelId} (${it.persistenceConfidencePct}% stabil)" }.orEmpty()
            val oddsPart = fcPrimary?.let { " Peluang 5 candle ke depan condong ${if (it.bullishProbabilityPct >= it.bearishProbabilityPct) "naik ${it.bullishProbabilityPct}%" else "turun ${it.bearishProbabilityPct}%"}." }.orEmpty()

            val leadTitle = when (angle) {
                QuestionAngle.LIVE_PRICE_CHECK -> "1. Keputusan & Harga Live ${m.symbol} Saat Ini"
                QuestionAngle.NEWS_AND_REASON -> "1. Keputusan & Penyebab Pergerakan ${m.symbol}"
                QuestionAngle.BUY_SELL_DECISION -> "1. Keputusan Beli / Jual ${m.symbol}"
                QuestionAngle.OUTLOOK_FORECAST -> "1. Keputusan & Prospek ${m.symbol} ke Depan"
                else -> "1. Keputusan & Ringkasan Eksekutif ${m.symbol} (${m.displayName})"
            }

            val leadBody = when (angle) {
                QuestionAngle.LIVE_PRICE_CHECK ->
                    "$explicitVerdictId. ${m.displayName} (${m.symbol}) saat ini berada di harga $priceStr ($pctStr) dan $trendShort$hmmPart. Rentang kunci terdekat berada di antara support ${fmtPrice(m.support, m.symbol)} dan resistance ${fmtPrice(m.resistance, m.symbol)}.$oddsPart"
                QuestionAngle.NEWS_AND_REASON ->
                    if (newsDigests.isNotEmpty()) {
                        "$explicitVerdictId. ${m.symbol} bergerak $pctStr ke $priceStr hari ini. ${LocalNewsDigestEngine.summarizeNewsConsensus(newsDigests, isId = true, subject = m.symbol)} Secara grafik, harga $trendShort$hmmPart.$oddsPart"
                    } else {
                        "$explicitVerdictId. ${m.symbol} bergerak $pctStr ke $priceStr hari ini terutama digerakkan oleh struktur teknikal ($trendShort) dan arus sektor$hmmPart.$oddsPart"
                    }
                QuestionAngle.BUY_SELL_DECISION -> {
                    val verdict = when {
                        aboveEma && m.rsi14 in 42.0..66.0 ->
                            "strukturnya sehat untuk cicil bertahap (DCA) mendekati support ${fmtPrice(m.support, m.symbol)} hingga EMA 20 (${fmtPrice(m.ema20, m.symbol)})"
                        m.rsi14 >= 68.0 ->
                            "harga sudah cukup tinggi (RSI ${fmt2(m.rsi14)}), lebih aman menunggu koreksi wajar dibanding mengejar di pucuk"
                        m.rsi14 <= 34.0 ->
                            "harga berada di zona jenuh jual (RSI ${fmt2(m.rsi14)}), patut dipantau untuk pantulan terkonfirmasi di atas support ${fmtPrice(m.support, m.symbol)}"
                        else ->
                            "arah masih konsolidasi sehingga lebih disiplin menunggu pantulan di support ${fmtPrice(m.support, m.symbol)} atau tembus resistance ${fmtPrice(m.resistance, m.symbol)}"
                    }
                    "$explicitVerdictId. Pada harga $priceStr ($pctStr), ${m.symbol} $verdict.$oddsPart$mlSignalNote"
                }
                QuestionAngle.OUTLOOK_FORECAST ->
                    "$explicitVerdictId. Dari posisi $priceStr ($pctStr), struktur ${m.symbol} saat ini $trendShort$hmmPart.$oddsPart$mlSignalNote Skenario menguat terbuka jika bertahan di atas ${fmtPrice(m.ema20, m.symbol)} dan menembus ${fmtPrice(m.resistance, m.symbol)}."
                else ->
                    "$explicitVerdictId. ${m.displayName} (${m.symbol}) saat ini diperdagangkan di $priceStr ($pctStr) dan $trendShort$hmmPart.$oddsPart$mlSignalNote"
            }

            val dataBullets = buildString {
                val rsiNote = when {
                    m.rsi14 >= 68.0 -> "jenuh beli"
                    m.rsi14 <= 34.0 -> "jenuh jual"
                    m.rsi14 >= 55.0 -> "momentum positif"
                    m.rsi14 <= 45.0 -> "momentum melemah"
                    else -> "momentum netral"
                }
                append("• Struktur Teknikal ${m.symbol}: harga $priceStr ($pctStr), EMA 20 di ${fmtPrice(m.ema20, m.symbol)}, RSI 14 di ${fmt2(m.rsi14)} ($rsiNote), ATR harian ${fmt2(m.atrPercent)}%.\n")
                append("• Batas Kunci ${m.symbol}: Support di ${fmtPrice(m.support, m.symbol)} dan Resistance di ${fmtPrice(m.resistance, m.symbol)}.")
                if (kalmanPrimary != null) {
                    append("\n• Filter Kalman 1D & Posterior Bayesian: estimasi harga bersih ${fmtPrice(kalmanPrimary.filteredPrice, m.symbol)} (kecepatan tren ${fmtSignedPct(kalmanPrimary.velocityPct)}), probabilitas arah positif ${pipeline.bayesianBullishPosteriorPct}%.")
                }
                if (m2 != null) {
                    append("\n• Pembanding Terkait (${m2.symbol}): ${fmtPrice(m2.lastPrice, m2.symbol)} (${fmtSignedPct(m2.changePercent)}), RSI 14 ${fmt2(m2.rsi14)}, support ${fmtPrice(m2.support, m2.symbol)}, resistance ${fmtPrice(m2.resistance, m.symbol)}.")
                }
                closedLoop.dataBulletLinesId.forEach { line -> append("\n").append(line) }
            }.trim()

            val entryZoneLow = fmtPrice(m.support, m.symbol)
            val entryZoneHigh = fmtPrice((m.ema20 + m.support) / 2.0, m.symbol)
            val tp1Target = fmtPrice(m.resistance, m.symbol)
            val tp2Target = fmtPrice(m.resistance * (1.0 + (m.atrPercent / 100.0).coerceIn(0.015, 0.06)), m.symbol)
            val slLevel = fmtPrice(m.support * (1.0 - (m.atrPercent / 180.0).coerceIn(0.012, 0.04)), m.symbol)
            val strategyChoiceBullet = when {
                m.rsi14 >= 68.0 ->
                    "• Strategi Utama (${m.symbol}): Tunggu Koreksi Diskon / Amankan Profit Sebagian — hindari mengejar harga di pucuk saat RSI ${fmt2(m.rsi14)} jenuh beli."
                aboveEma ->
                    "• Strategi Utama (${m.symbol}): Akumulasi Bertahap (Buy on Dip) — struktur harga positif di atas EMA 20 (${fmtPrice(m.ema20, m.symbol)})."
                else ->
                    "• Strategi Utama (${m.symbol}): Entri Selektif / Tunggu Konfirmasi Pantulan — tunggu harga bertahan stabil di support atau kembali ke atas EMA 20 (${fmtPrice(m.ema20, m.symbol)})."
            }
            val entryAndTargetBullets = """
                • Zona Entri & Akumulasi: $entryZoneLow – $entryZoneHigh (cicil bertahap 3 porsi: 40% / 35% / 25%).
                • Target Profit (Take Profit): TP1 di $tp1Target | TP2 Ekstensi di $tp2Target.
                • Batas Proteksi (Stop Loss) & Risiko: Stop Loss disiplin di bawah $slLevel (disesuaikan ATR ${fmt2(m.atrPercent)}%) | Batasi risiko maksimal 1,0%–1,5% dari modal per transaksi.
            """.trimIndent()

            TextSanitizer.clean(
                """
                $leadTitle
                $leadBody

                2. Pembacaan Berita & Katalis ${m.symbol}
                $newsSectionBullets

                3. Data Algoritma Teknikal & Level Kunci
                $dataBullets

                4. Pilihan Eksekusi & Manajemen Risiko
                $strategyChoiceBullet
                $entryAndTargetBullets
                • Ingin saya hitung simulasi jumlah lot/modal (3 tahap cicil) atau membandingkan ${m.symbol} dengan saham lain?
                """.trimIndent()
            )
        } else {
            val trendShort = if (aboveEma) "holding above EMA 20 (${fmtPrice(m.ema20, m.symbol)})" else "trading below EMA 20 (${fmtPrice(m.ema20, m.symbol)})"
            val hmmPart = fcPrimary?.hmmRegime?.let { " in a ${it.regime.labelEn} regime (${it.persistenceConfidencePct}% stability)" }.orEmpty()
            val oddsPart = fcPrimary?.let { " The 5-candle model leans ${if (it.bullishProbabilityPct >= it.bearishProbabilityPct) "${it.bullishProbabilityPct}% bullish" else "${it.bearishProbabilityPct}% bearish"}." }.orEmpty()

            val leadTitle = when (angle) {
                QuestionAngle.LIVE_PRICE_CHECK -> "1. Verdict & Live ${m.symbol} Price Snapshot"
                QuestionAngle.NEWS_AND_REASON -> "1. Verdict & Key Drivers on ${m.symbol}"
                QuestionAngle.BUY_SELL_DECISION -> "1. Buy / Entry Verdict for ${m.symbol}"
                QuestionAngle.OUTLOOK_FORECAST -> "1. Verdict & Forward Outlook for ${m.symbol}"
                else -> "1. Executive Verdict: ${m.symbol} (${m.displayName})"
            }

            val leadBody = when (angle) {
                QuestionAngle.LIVE_PRICE_CHECK ->
                    "$explicitVerdictEn. ${m.displayName} (${m.symbol}) is currently trading at $priceStr ($pctStr), $trendShort$hmmPart, bounded by support at ${fmtPrice(m.support, m.symbol)} and resistance at ${fmtPrice(m.resistance, m.symbol)}.$oddsPart"
                QuestionAngle.NEWS_AND_REASON ->
                    if (newsDigests.isNotEmpty()) {
                        "$explicitVerdictEn. ${m.symbol} moved $pctStr to $priceStr today. ${LocalNewsDigestEngine.summarizeNewsConsensus(newsDigests, isId = false, subject = m.symbol)} Technically, price is $trendShort$hmmPart.$oddsPart"
                    } else {
                        "$explicitVerdictEn. ${m.symbol} moved $pctStr to $priceStr guided mainly by technical structure ($trendShort) and sector rotation$hmmPart.$oddsPart"
                    }
                QuestionAngle.BUY_SELL_DECISION -> {
                    val verdict = when {
                        aboveEma && m.rsi14 in 42.0..66.0 -> "structure is constructive for staged entries near support at ${fmtPrice(m.support, m.symbol)}"
                        m.rsi14 >= 68.0 -> "momentum is stretched (RSI ${fmt2(m.rsi14)}), making patience for a pullback safer than chasing highs"
                        m.rsi14 <= 34.0 -> "price is oversold (RSI ${fmt2(m.rsi14)}), worth watching for a confirmed bounce above support at ${fmtPrice(m.support, m.symbol)}"
                        else -> "trend is consolidating, favoring confirmation either at support ${fmtPrice(m.support, m.symbol)} or on a breakout above ${fmtPrice(m.resistance, m.symbol)}"
                    }
                    "$explicitVerdictEn. At $priceStr ($pctStr), ${m.symbol} $verdict.$oddsPart"
                }
                else ->
                    "$explicitVerdictEn. ${m.displayName} (${m.symbol}) trades at $priceStr ($pctStr), $trendShort$hmmPart.$oddsPart$mlSignalNote"
            }

            val dataBullets = buildString {
                append("• ${m.symbol}: live $priceStr ($pctStr), EMA 20 at ${fmtPrice(m.ema20, m.symbol)}, RSI 14 at ${fmt2(m.rsi14)}, daily ATR ${fmt2(m.atrPercent)}%.\n")
                append("• Key Levels: Support at ${fmtPrice(m.support, m.symbol)} and Resistance at ${fmtPrice(m.resistance, m.symbol)}.")
                if (kalmanPrimary != null) {
                    append("\n• Kalman 1D & Bayesian Calibration: clean estimate ${fmtPrice(kalmanPrimary.filteredPrice, m.symbol)} (velocity ${fmtSignedPct(kalmanPrimary.velocityPct)}), Bayesian bullish posterior ${pipeline.bayesianBullishPosteriorPct}%.")
                }
                if (m2 != null) {
                    append("\n• Related Benchmark (${m2.symbol}): ${fmtPrice(m2.lastPrice, m2.symbol)} (${fmtSignedPct(m2.changePercent)}), RSI 14 ${fmt2(m2.rsi14)}, support ${fmtPrice(m2.support, m2.symbol)}, resistance ${fmtPrice(m2.resistance, m.symbol)}.")
                }
                closedLoop.dataBulletLinesEn.forEach { line -> append("\n").append(line) }
            }.trim()

            val entryZoneLow = fmtPrice(m.support, m.symbol)
            val entryZoneHigh = fmtPrice((m.ema20 + m.support) / 2.0, m.symbol)
            val tp1Target = fmtPrice(m.resistance, m.symbol)
            val tp2Target = fmtPrice(m.resistance * (1.0 + (m.atrPercent / 100.0).coerceIn(0.015, 0.06)), m.symbol)
            val slLevel = fmtPrice(m.support * (1.0 - (m.atrPercent / 180.0).coerceIn(0.012, 0.04)), m.symbol)
            val strategyChoiceBullet = when {
                m.rsi14 >= 68.0 -> "• Primary Strategy (${m.symbol}): Wait for Pullback / Lock Partial Gains — avoid chasing extended spikes (RSI ${fmt2(m.rsi14)})."
                aboveEma -> "• Primary Strategy (${m.symbol}): Staged Accumulation (Buy on Dip) — price structure holds above EMA 20 (${fmtPrice(m.ema20, m.symbol)})."
                else -> "• Primary Strategy (${m.symbol}): Selective Entry / Await Confirmation — wait for stabilization at support or EMA 20 reclaim."
            }
            val entryAndTargetBullets = """
                • Entry & Accumulation Zone: $entryZoneLow – $entryZoneHigh (split across 3 tranches: 40% / 35% / 25%).
                • Profit Targets (Take Profit): TP1 at $tp1Target | Extended TP2 at $tp2Target.
                • Stop Loss & Risk Sizing: Anchor Stop Loss below $slLevel (calibrated to ${fmt2(m.atrPercent)}% ATR) | Cap risk at 1.0%–1.5% of equity per trade.
            """.trimIndent()

            TextSanitizer.clean(
                """
                $leadTitle
                $leadBody

                2. News Reading & ${m.symbol} Catalysts
                $newsSectionBullets

                3. Technical Levels & Key Metrics
                $dataBullets

                4. Execution Options & Risk Management
                $strategyChoiceBullet
                $entryAndTargetBullets
                • Would you like position sizing details or a side-by-side comparison with another ticker?
                """.trimIndent()
            )
        }
    }

    private fun writeComparisonResearchReport(
        cleanQ: String,
        depthProfile: ResponseDepthProfile,
        matchedSnaps: List<MarketAssetSnapshot>,
        newsDigests: List<NewsArticleDigest>,
        liveHeadlines: List<MarketHeadline>,
        pipeline: OrchestrationResult,
        language: AppLanguage
    ): String {
        val isId = language == AppLanguage.ID
        val metricsList = matchedSnaps.map { UnifiedQuantFormulaEngine.computeSnapshotMetrics(it) }
        val closedLoop = QuantitativeAiContextBridge.evaluateResearchQueryClosedLoop(
            matchedSnapshots = matchedSnaps,
            headlines = liveHeadlines,
            language = language
        )
        val strongestMomentum = metricsList.maxByOrNull { it.changePercent + (if (it.lastPrice >= it.ema20) 2.0 else -2.0) }
            ?: metricsList.firstOrNull()
            ?: return TextSanitizer.clean(if (isId) "Data perbandingan aset belum tersedia." else "Asset comparison data unavailable.")
        val lowestVol = metricsList.minByOrNull { it.atrPercent } ?: strongestMomentum
        val pairNames = metricsList.joinToString(" vs ") { it.symbol }

        val newsSection = if (newsDigests.isNotEmpty()) {
            newsDigests.joinToString("\n") { d ->
                LocalNewsDigestEngine.renderArticleBullet(d, isId = isId, subjectHint = pairNames)
            }
        } else {
            if (isId) "• Tidak ada berita khusus yang memicu perbedaan tajam hari ini; perbandingan lebih banyak ditentukan oleh momentum tren dan volatilitas masing-masing aset."
            else "• No dominant single-asset headline separates these names today; positioning is led by relative trend strength and volatility."
        }

        if (depthProfile == ResponseDepthProfile.SHORT_DIRECT) {
            return if (isId) {
                val quickLines = metricsList.joinToString("\n") { m ->
                    "• ${m.symbol}: ${fmtPrice(m.lastPrice, m.symbol)} (${fmtSignedPct(m.changePercent)}), RSI ${fmt2(m.rsi14)}, Support ${fmtPrice(m.support, m.symbol)}, Res ${fmtPrice(m.resistance, m.symbol)}."
                }
                TextSanitizer.clean(
                    """
                    1. Keputusan Perbandingan: $pairNames
                    KEPUTUSAN: UNGGUL ${strongestMomentum.symbol} (MOMENTUM) / ${lowestVol.symbol} (DEFENSIF) — Momentum jangka pendek terkuat dipimpin oleh ${strongestMomentum.symbol} (${fmtSignedPct(strongestMomentum.changePercent)} @ ${fmtPrice(strongestMomentum.lastPrice, strongestMomentum.symbol)}), sedangkan volatilitas paling stabil berada pada ${lowestVol.symbol} (ATR ${fmt2(lowestVol.atrPercent)}%).

                    2. Ringkasan Angka Live & Level Kunci
                    $quickLines
                    • Mau saya bandingkan skenario entri jangka pendek atau jangka panjangnya lebih detail?
                    """.trimIndent()
                )
            } else {
                val quickLines = metricsList.joinToString("\n") { m ->
                    "• ${m.symbol}: ${fmtPrice(m.lastPrice, m.symbol)} (${fmtSignedPct(m.changePercent)}), RSI ${fmt2(m.rsi14)}, Support ${fmtPrice(m.support, m.symbol)}, Res ${fmtPrice(m.resistance, m.symbol)}."
                }
                TextSanitizer.clean(
                    """
                    1. Comparison Verdict: $pairNames
                    VERDICT: ${strongestMomentum.symbol} LEADS MOMENTUM / ${lowestVol.symbol} LOWER RISK — ${strongestMomentum.symbol} leads short-term momentum (${fmtSignedPct(strongestMomentum.changePercent)} @ ${fmtPrice(strongestMomentum.lastPrice, strongestMomentum.symbol)}), while ${lowestVol.symbol} shows calmer volatility (ATR ${fmt2(lowestVol.atrPercent)}%).

                    2. Live Snapshot Metrics
                    $quickLines
                    • Would you like a deeper breakdown of entry zones or long-term risk comparison?
                    """.trimIndent()
                )
            }
        }

        return if (isId) {
            val compBullets = metricsList.joinToString("\n") { m ->
                val trend = if (m.lastPrice >= m.ema20) "di atas EMA 20" else "di bawah EMA 20"
                "• ${m.symbol} (${m.displayName}): ${fmtPrice(m.lastPrice, m.symbol)} (${fmtSignedPct(m.changePercent)}), $trend, RSI 14 ${fmt2(m.rsi14)}, ATR ${fmt2(m.atrPercent)}%, support ${fmtPrice(m.support, m.symbol)}, resistance ${fmtPrice(m.resistance, m.symbol)}."
            }
            val loopExtra = if (depthProfile == ResponseDepthProfile.DEEP) closedLoop.dataBulletLinesId.joinToString("\n") else ""
            TextSanitizer.clean(
                """
                1. Keputusan Perbandingan: $pairNames
                KEPUTUSAN: UNGGUL ${strongestMomentum.symbol} (MOMENTUM) / ${lowestVol.symbol} (DEFENSIF) — Dari sisi kekuatan tren jangka pendek ${strongestMomentum.symbol} lebih unggul (${fmtSignedPct(strongestMomentum.changePercent)} di ${fmtPrice(strongestMomentum.lastPrice, strongestMomentum.symbol)}), sedangkan dari sisi kestabilan risiko harian ${lowestVol.symbol} lebih tenang (ATR ${fmt2(lowestVol.atrPercent)}%).

                2. Perbandingan Data Live & Level Kunci
                $compBullets${if (loopExtra.isNotBlank()) "\n$loopExtra" else ""}

                3. Pembacaan Berita Terkait
                $newsSection

                4. Pilihan Eksekusi & Manajemen Risiko
                • Opsi 1 — Fokus Momentum (${strongestMomentum.symbol}): Cicil bertahap di dekat support ${fmtPrice(strongestMomentum.support, strongestMomentum.symbol)} dengan target profit resistance ${fmtPrice(strongestMomentum.resistance, strongestMomentum.symbol)}.
                • Opsi 2 — Fokus Defensif & Stabil (${lowestVol.symbol}): Akumulasi bertahap di area support ${fmtPrice(lowestVol.support, lowestVol.symbol)} (volatilitas harian lebih tenang, ATR ${fmt2(lowestVol.atrPercent)}%).
                • Batas Proteksi & Porsi Modal: Pasang Stop Loss 1,5x ATR di bawah support masing-masing aset dan batasi risiko maksimal 1,0%–1,5% dari modal per transaksi.
                • Apakah Anda condong ke gaya trading cepat atau investasi jangka menengah untuk pilihan di atas?
                """.trimIndent()
            )
        } else {
            val compBullets = metricsList.joinToString("\n") { m ->
                val trend = if (m.lastPrice >= m.ema20) "above EMA 20" else "below EMA 20"
                "• ${m.symbol} (${m.displayName}): ${fmtPrice(m.lastPrice, m.symbol)} (${fmtSignedPct(m.changePercent)}), $trend, RSI 14 ${fmt2(m.rsi14)}, ATR ${fmt2(m.atrPercent)}%, support ${fmtPrice(m.support, m.symbol)}, resistance ${fmtPrice(m.resistance, m.symbol)}."
            }
            val loopExtra = if (depthProfile == ResponseDepthProfile.DEEP) closedLoop.dataBulletLinesEn.joinToString("\n") else ""
            TextSanitizer.clean(
                """
                1. Head-to-Head Verdict: $pairNames
                VERDICT: ${strongestMomentum.symbol} LEADS MOMENTUM / ${lowestVol.symbol} LOWER VOLATILITY — ${strongestMomentum.symbol} currently shows stronger momentum (${fmtSignedPct(strongestMomentum.changePercent)} at ${fmtPrice(strongestMomentum.lastPrice, strongestMomentum.symbol)}), while ${lowestVol.symbol} offers lower daily volatility (ATR ${fmt2(lowestVol.atrPercent)}%).

                2. Live Metrics & Key Levels
                $compBullets${if (loopExtra.isNotBlank()) "\n$loopExtra" else ""}

                3. Matched News Catalysts
                $newsSection

                4. Execution Options & Risk Management
                • Option 1 — Momentum Focus (${strongestMomentum.symbol}): Stage entries near support at ${fmtPrice(strongestMomentum.support, strongestMomentum.symbol)} targeting resistance at ${fmtPrice(strongestMomentum.resistance, strongestMomentum.symbol)}.
                • Option 2 — Defensive Stability (${lowestVol.symbol}): Accumulate near support at ${fmtPrice(lowestVol.support, lowestVol.symbol)} with calmer daily swings (ATR ${fmt2(lowestVol.atrPercent)}%).
                • Stop Loss & Position Sizing: Anchor stops 1.5x ATR below support and cap risk at 1.0%–1.5% of equity per trade.
                • Are you evaluating these for a short-term swing trade or a longer-term hold?
                """.trimIndent()
            )
        }
    }

    private fun writeBroadMarketResearchReport(
        cleanQ: String,
        angle: QuestionAngle,
        depthProfile: ResponseDepthProfile,
        broadIntent: BroadTopicIntent,
        matchedSnaps: List<MarketAssetSnapshot>,
        allSnapshots: Map<String, MarketAssetSnapshot>,
        newsDigests: List<NewsArticleDigest>,
        liveHeadlines: List<MarketHeadline>,
        pipeline: OrchestrationResult,
        language: AppLanguage,
        focusedHeadline: MarketHeadline? = null,
        mlExplanation: MlPredictionExplanation? = null
    ): String {
        val isId = language == AppLanguage.ID
        val mlNote = mlExplanation?.let { if (isId) " ${it.primarySignalSentenceId}" else " ${it.primarySignalSentenceEn}" }.orEmpty()
        val regime = UnifiedQuantFormulaEngine.computeCrossAssetRegime(allSnapshots, liveHeadlines)
        val allValidSnaps = allSnapshots.values
            .filter { it.lastPrice > 0.0 && it.changePercent.isFinite() }
            .distinctBy { it.asset.symbol.uppercase(Locale.US) }
        val allValidMetrics = allValidSnaps.map { UnifiedQuantFormulaEngine.computeSnapshotMetrics(it) }
        val metricsBySym = allValidMetrics.associateBy { it.symbol.uppercase(Locale.US) }

        // Word-by-word multi-region detection from the user's question clauses
        val decomposedClauses = AutonomousLearningBrainEngine.decomposeUserQuestionIntoClauses(
            question = cleanQ,
            customNote = null,
            knownSymbols = metricsBySym.keys
        )
        val askedRegions = decomposedClauses.map { it.regionFocus }.toSet()
        val ql = cleanQ.lowercase(Locale.US)
        val mentionsIndo = MarketRegionFocus.IDX_INDO in askedRegions ||
            listOf("ihsg", "indo", "indonesia", "idx", "bei", "domestik", "lokal").any { ql.contains(it) }
        val mentionsGlobalOrUs = MarketRegionFocus.GLOBAL_ALL in askedRegions ||
            MarketRegionFocus.US_WALLSTREET in askedRegions ||
            listOf("global", "dunia", "wall street", "pasar as", "amerika", "spx", "nasdaq", "fed").any { ql.contains(it) }

        // Select the most relevant snapshots for the user's regional/market question
        val prioritizedSnaps = buildList {
            if (mentionsIndo) {
                listOf("IHSG", "BBCA", "BBRI", "BMRI", "TLKM", "USDIDR").forEach { sym ->
                    allValidSnaps.firstOrNull { it.asset.symbol.equals(sym, true) }?.let { add(it) }
                }
            }
            if (mentionsGlobalOrUs) {
                listOf("SPX", "NDX", "XAUUSD", "BTC", "NVDA", "USDIDR").forEach { sym ->
                    allValidSnaps.firstOrNull { it.asset.symbol.equals(sym, true) }?.let { add(it) }
                }
            }
            addAll(matchedSnaps)
            addAll(allValidSnaps)
        }.distinctBy { it.asset.symbol.uppercase(Locale.US) }.take(5)

        val snapMetrics = prioritizedSnaps.map { UnifiedQuantFormulaEngine.computeSnapshotMetrics(it) }
        val closedLoop = QuantitativeAiContextBridge.evaluateResearchQueryClosedLoop(
            matchedSnapshots = prioritizedSnaps.take(4),
            headlines = liveHeadlines,
            language = language
        )

        val topGainers = allValidMetrics.sortedByDescending { it.changePercent }.take(3)
        val topLosers = allValidMetrics.sortedBy { it.changePercent }.take(3)
        val bounceWatch = allValidMetrics.filter { it.rsi14 <= 38.0 }.sortedBy { it.rsi14 }.take(2)

        val condensedTakeaway = ResearchNlpAndGroundingEngine.condenseWithBartT5Style(
            query = cleanQ,
            headlines = liveHeadlines,
            focusedHeadline = focusedHeadline,
            language = language,
            maxSentences = if (depthProfile == ResponseDepthProfile.SHORT_DIRECT) 1 else 2
        )

        val subjectDisplayId = when {
            mentionsIndo && mentionsGlobalOrUs -> "IHSG, Pasar Indonesia & Bursa Global"
            mentionsIndo -> "IHSG & Pasar Saham Indonesia"
            MarketRegionFocus.US_WALLSTREET in askedRegions -> "Bursa AS (Wall Street)"
            MarketRegionFocus.COMMODITY_METAL_ENERGY in askedRegions -> "Pasar Komoditas (Emas & Energi)"
            MarketRegionFocus.CRYPTO_DIGITAL in askedRegions -> "Pasar Aset Kripto"
            else -> "Pasar Keuangan Live"
        }
        val subjectDisplayEn = when {
            mentionsIndo && mentionsGlobalOrUs -> "IDX Composite (IHSG) & Global Markets"
            mentionsIndo -> "Indonesian Market (IDX / IHSG)"
            MarketRegionFocus.US_WALLSTREET in askedRegions -> "US Wall Street Equities"
            MarketRegionFocus.COMMODITY_METAL_ENERGY in askedRegions -> "Global Commodities (Gold & Energy)"
            MarketRegionFocus.CRYPTO_DIGITAL in askedRegions -> "Crypto Markets"
            else -> "Live Financial Markets"
        }

        val newsBullets = if (newsDigests.isNotEmpty()) {
            val consensus = LocalNewsDigestEngine.summarizeNewsConsensus(newsDigests, isId = isId, subject = focusedHeadline?.relatedSymbol ?: if (isId) subjectDisplayId else subjectDisplayEn)
            val details = newsDigests.joinToString("\n") { d ->
                LocalNewsDigestEngine.renderArticleBullet(d, isId = isId, subjectHint = focusedHeadline?.relatedSymbol ?: if (isId) subjectDisplayId else subjectDisplayEn)
            }
            val leadTakeaway = if (condensedTakeaway.isNotBlank()) "• $condensedTakeaway\n" else ""
            "$leadTakeaway• $consensus\n$details"
        } else {
            if (isId) {
                "• Sentimen berita pasar lintas-aset saat ini berada pada skor Fear & Greed ${regime.fearAndGreed.score}/100 (${regime.riskRegimeLabelId}) dengan ${regime.breadthPercent}% instrumen menguat."
            } else {
                "• Cross-asset market sentiment currently sits at Fear & Greed ${regime.fearAndGreed.score}/100 (${regime.riskRegimeLabelEn}) with ${regime.breadthPercent}% advancing breadth."
            }
        }

        // Build concrete regional breakdown sentences (never echoing $cleanQ!)
        val ihsgM = metricsBySym["IHSG"]
        val spxM = metricsBySym["SPX"]
        val ndxM = metricsBySym["NDX"]
        val goldM = metricsBySym["XAUUSD"]
        val btcM = metricsBySym["BTC"]
        val fxM = metricsBySym["USDIDR"]
        val idxStockLeaders = allValidMetrics
            .filter { it.symbol in setOf("BBCA", "BBRI", "BMRI", "BBNI", "TLKM", "ASII", "GOTO", "ANTM", "ADRO") }
            .sortedByDescending { it.changePercent }
            .take(3)

        val marketVerdictBadgeId = when {
            regime.breadthPercent >= 58 && regime.fearAndGreed.score >= 52 ->
                "KEPUTUSAN PASAR: RISK-ON / AKUMULASI BERTAHAP PADA SAHAM PENGGERAK (${regime.breadthPercent}% Aset Menguat)"
            regime.breadthPercent <= 40 || regime.fearAndGreed.score <= 40 ->
                "KEPUTUSAN PASAR: DEFENSIF / TUNGGU SUPPORT & JAGA KAS (${regime.breadthPercent}% Aset Menguat)"
            else ->
                "KEPUTUSAN PASAR: SELEKTIF BUY ON SUPPORT / ROTASI SEKTORAL (Fear & Greed ${regime.fearAndGreed.score}/100)"
        }
        val marketVerdictBadgeEn = when {
            regime.breadthPercent >= 58 && regime.fearAndGreed.score >= 52 ->
                "MARKET VERDICT: CONSTRUCTIVE RISK-ON / STAGED ACCUMULATION (${regime.breadthPercent}% Breadth)"
            regime.breadthPercent <= 40 || regime.fearAndGreed.score <= 40 ->
                "MARKET VERDICT: DEFENSIVE / WAIT FOR SUPPORT & PRESERVE CASH (${regime.breadthPercent}% Breadth)"
            else ->
                "MARKET VERDICT: SELECTIVE ACCUMULATION AT SUPPORT (Fear & Greed ${regime.fearAndGreed.score}/100)"
        }

        val regionalSynthesisId = buildString {
            append(marketVerdictBadgeId).append(". ")
            if (ihsgM != null && (mentionsIndo || mentionsGlobalOrUs)) {
                val ihsgTrend = if (ihsgM.lastPrice >= ihsgM.ema20) "bertahan di atas EMA 20 (${fmtPrice(ihsgM.ema20, "IHSG")})" else "berada di bawah EMA 20 (${fmtPrice(ihsgM.ema20, "IHSG")})"
                append("Di Pasar Indonesia, IHSG berada di ${fmtPrice(ihsgM.lastPrice, "IHSG")} (${fmtSignedPct(ihsgM.changePercent)}), $ihsgTrend dengan Support ${fmtPrice(ihsgM.support, "IHSG")}, Resistance ${fmtPrice(ihsgM.resistance, "IHSG")}, dan RSI-14 ${fmt2(ihsgM.rsi14)}")
                if (idxStockLeaders.isNotEmpty()) {
                    append(" (emiten utama BEI: ${idxStockLeaders.joinToString(", ") { "${it.symbol} ${fmtPrice(it.lastPrice, it.symbol)} (${fmtSignedPct(it.changePercent)})" }})")
                }
                append(". ")
            }
            if ((spxM != null || ndxM != null) && (mentionsGlobalOrUs || !mentionsIndo)) {
                val usParts = listOfNotNull(
                    spxM?.let { "S&P 500 (SPX) di ${fmtPrice(it.lastPrice, "SPX")} (${fmtSignedPct(it.changePercent)}, Support ${fmtPrice(it.support, "SPX")})" },
                    ndxM?.let { "Nasdaq 100 (NDX) di ${fmtPrice(it.lastPrice, "NDX")} (${fmtSignedPct(it.changePercent)}, RSI ${fmt2(it.rsi14)})" }
                ).joinToString(" serta ")
                append("Di Pasar Global & AS, $usParts. ")
            }
            val macroCrossParts = listOfNotNull(
                goldM?.let { "Emas (XAUUSD) ${fmtPrice(it.lastPrice, "XAUUSD")} (${fmtSignedPct(it.changePercent)})" },
                btcM?.let { "Bitcoin (BTC) ${fmtPrice(it.lastPrice, "BTC")} (${fmtSignedPct(it.changePercent)})" },
                fxM?.let { "Kurs USD/IDR ${fmtPrice(it.lastPrice, "USDIDR")} (${fmtSignedPct(it.changePercent)})" }
            )
            if (macroCrossParts.isNotEmpty()) {
                append("Indikator Makro & Lintas-Aset: ${macroCrossParts.joinToString(" | ")}.")
            }
        }.trim()

        val regionalSynthesisEn = buildString {
            append(marketVerdictBadgeEn).append(". ")
            if (ihsgM != null && (mentionsIndo || mentionsGlobalOrUs)) {
                append("In Indonesia, IDX Composite (IHSG) trades at ${fmtPrice(ihsgM.lastPrice, "IHSG")} (${fmtSignedPct(ihsgM.changePercent)}), Support ${fmtPrice(ihsgM.support, "IHSG")}, Resistance ${fmtPrice(ihsgM.resistance, "IHSG")}, RSI-14 ${fmt2(ihsgM.rsi14)}. ")
            }
            if (spxM != null || ndxM != null) {
                val usParts = listOfNotNull(
                    spxM?.let { "S&P 500 (SPX) ${fmtPrice(it.lastPrice, "SPX")} (${fmtSignedPct(it.changePercent)})" },
                    ndxM?.let { "Nasdaq 100 (NDX) ${fmtPrice(it.lastPrice, "NDX")} (${fmtSignedPct(it.changePercent)})" }
                ).joinToString(" and ")
                append("Across Global & US Equities, $usParts. ")
            }
            val macroCrossParts = listOfNotNull(
                goldM?.let { "Gold (XAUUSD) ${fmtPrice(it.lastPrice, "XAUUSD")} (${fmtSignedPct(it.changePercent)})" },
                btcM?.let { "Bitcoin (BTC) ${fmtPrice(it.lastPrice, "BTC")} (${fmtSignedPct(it.changePercent)})" },
                fxM?.let { "USD/IDR ${fmtPrice(it.lastPrice, "USDIDR")} (${fmtSignedPct(it.changePercent)})" }
            )
            if (macroCrossParts.isNotEmpty()) {
                append("Cross-Asset Benchmarks: ${macroCrossParts.joinToString(" | ")}.")
            }
        }.trim()

        val topicDirectLeadId = when (broadIntent) {
            BroadTopicIntent.NEWS_SUMMARY -> {
                if (focusedHeadline != null) {
                    val sentLabel = when (focusedHeadline.sentiment) {
                        NewsSentiment.BULLISH -> "positif (Bullish)"
                        NewsSentiment.BEARISH -> "negatif (Bearish)"
                        NewsSentiment.NEUTRAL -> "berimbang (Netral)"
                    }
                    val symNote = focusedHeadline.relatedSymbol.takeIf { it.isNotBlank() }?.let { " untuk $it" }.orEmpty()
                    val summaryCore = if (condensedTakeaway.isNotBlank()) {
                        condensedTakeaway
                    } else {
                        focusedHeadline.excerpt.ifBlank { focusedHeadline.priceImpactNote }.take(180)
                    }
                    "Ringkasan cepat berita$symNote: sentimen utama cenderung $sentLabel. $summaryCore " +
                        "Dengan Fear & Greed di ${regime.fearAndGreed.score}/100, pantau reaksi harga di area support dan resistance terdekat."
                } else if (newsDigests.isNotEmpty()) {
                    val core = if (condensedTakeaway.isNotBlank()) condensedTakeaway else LocalNewsDigestEngine.summarizeNewsConsensus(newsDigests, isId = true, subject = subjectDisplayId)
                    "$regionalSynthesisId Katalis Berita Utama: $core"
                } else {
                    regionalSynthesisId
                }
            }
            BroadTopicIntent.MACRO_RATES ->
                "$regionalSynthesisId Kebijakan suku bunga The Fed / BI Rate dan inflasi menggerakkan pasar lewat imbal hasil obligasi serta nilai tukar; saat suku bunga melandai saham bertumbuh dan emas (XAUUSD) diuntungkan, sedangkan suku bunga ketat memperkuat Dolar AS."
            BroadTopicIntent.SCREENER_MOVERS -> {
                val gainStr = topGainers.joinToString(", ") { "${it.symbol} (${fmtSignedPct(it.changePercent)} @ ${fmtPrice(it.lastPrice, it.symbol)})" }.ifBlank { "-" }
                val loseStr = topLosers.joinToString(", ") { "${it.symbol} (${fmtSignedPct(it.changePercent)} @ ${fmtPrice(it.lastPrice, it.symbol)})" }.ifBlank { "-" }
                "$marketVerdictBadgeId. Penggerak terkuat hari ini dipimpin oleh $gainStr, sedangkan koreksi terdalam tercatat pada $loseStr${if (bounceWatch.isNotEmpty()) " (kandidat pantulan RSI rendah: ${bounceWatch.joinToString(", ") { "${it.symbol} RSI ${fmt2(it.rsi14)}" }})" else ""}."
            }
            BroadTopicIntent.DIVIDEND_INVESTING ->
                "$regionalSynthesisId Untuk strategi dividen & akumulasi jangka panjang (DCA), fokuskan cicil bertahap (40% / 35% / 25%) pada emiten berarus kas kuat saat harga mendekati support teknikal dan valuasi PER/PBV diskon."
            BroadTopicIntent.TRADING_EDUCATION_OR_RISK ->
                "$marketVerdictBadgeId. Aturan emas manajemen risiko kuantitatif: batasi risiko per transaksi maksimal 1%–1,5% dari total modal, tempatkan Stop Loss 1,5x ATR-14 di bawah struktur support, dan pastikan rasio Risk:Reward minimal 1:2 sebelum entri."
            BroadTopicIntent.GENERAL_MARKET -> {
                if (angle == QuestionAngle.NEWS_AND_REASON && newsDigests.isNotEmpty()) {
                    "$regionalSynthesisId ${LocalNewsDigestEngine.summarizeNewsConsensus(newsDigests, isId = true, subject = subjectDisplayId)}$mlNote"
                } else {
                    "$regionalSynthesisId$mlNote"
                }
            }
        }

        val topicDirectLeadEn = when (broadIntent) {
            BroadTopicIntent.NEWS_SUMMARY -> {
                if (focusedHeadline != null) {
                    val sentLabel = focusedHeadline.sentiment.name.lowercase(Locale.US)
                    val summaryCore = if (condensedTakeaway.isNotBlank()) {
                        condensedTakeaway
                    } else {
                        focusedHeadline.excerpt.ifBlank { focusedHeadline.priceImpactNote }.take(180)
                    }
                    "Concise news summary: tone is $sentLabel. $summaryCore " +
                        "With Fear & Greed at ${regime.fearAndGreed.score}/100, watch how related tickers react near key support and resistance."
                } else if (newsDigests.isNotEmpty()) {
                    val core = if (condensedTakeaway.isNotBlank()) condensedTakeaway else LocalNewsDigestEngine.summarizeNewsConsensus(newsDigests, isId = false, subject = subjectDisplayEn)
                    "$regionalSynthesisEn Key News Catalyst: $core"
                } else {
                    regionalSynthesisEn
                }
            }
            BroadTopicIntent.MACRO_RATES ->
                "$regionalSynthesisEn Fed and central bank rate policy alongside inflation drive valuation multiples, USD strength, and safe-haven bullion flows."
            BroadTopicIntent.SCREENER_MOVERS -> {
                val gainStr = topGainers.joinToString(", ") { "${it.symbol} (${fmtSignedPct(it.changePercent)} @ ${fmtPrice(it.lastPrice, it.symbol)})" }.ifBlank { "-" }
                val loseStr = topLosers.joinToString(", ") { "${it.symbol} (${fmtSignedPct(it.changePercent)} @ ${fmtPrice(it.lastPrice, it.symbol)})" }.ifBlank { "-" }
                "$marketVerdictBadgeEn. Top upside momentum is led by $gainStr, while softest names include $loseStr."
            }
            BroadTopicIntent.DIVIDEND_INVESTING ->
                "$regionalSynthesisEn For dividend & long-term DCA investing, stage entries (40% / 35% / 25%) in financially durable leaders near verified support."
            BroadTopicIntent.TRADING_EDUCATION_OR_RISK ->
                "$marketVerdictBadgeEn. Quantitative risk discipline caps loss per trade at 1%–1.5% of equity, anchors Stop Loss 1.5x ATR-14 below support, and enforces at least a 1:2 risk-to-reward ratio."
            BroadTopicIntent.GENERAL_MARKET ->
                "$regionalSynthesisEn$mlNote"
        }

        val followUpId = when (broadIntent) {
            BroadTopicIntent.NEWS_SUMMARY -> "Apakah Anda ingin membedah dampak lanjutan berita ini ke aset portofolio Anda atau menanyakan level beli/jual spesifiknya?"
            BroadTopicIntent.MACRO_RATES -> "Ingin saya cek dampak skenario suku bunga ini langsung ke saham pilihan Anda, emas (XAUUSD), atau kurs USD/IDR?"
            BroadTopicIntent.SCREENER_MOVERS -> "Dari daftar penggerak di atas, saham mana yang ingin Anda bedah level beli, target profit, dan Stop Loss-nya?"
            BroadTopicIntent.DIVIDEND_INVESTING -> "Apakah Anda sedang mencari saham dividen IDX atau saham pertumbuhan AS untuk rencana DCA Anda?"
            BroadTopicIntent.TRADING_EDUCATION_OR_RISK -> "Ingin saya langsung simulasikan contoh perhitungan Stop Loss & ukuran lot pada salah satu saham pilihan Anda?"
            BroadTopicIntent.GENERAL_MARKET -> "Saham BEI, indeks global, komoditas emas, atau kripto mana yang ingin Anda bedah titik Entry, TP1/TP2, dan Stop Loss-nya sekarang?"
        }

        val followUpEn = when (broadIntent) {
            BroadTopicIntent.NEWS_SUMMARY -> "Would you like to check how this headline impacts a specific stock in your watchlist or map key entry/exit levels?"
            BroadTopicIntent.MACRO_RATES -> "Would you like to check how this macro rate setup impacts a specific stock, gold (XAUUSD), or FX pair?"
            BroadTopicIntent.SCREENER_MOVERS -> "Which symbol from these top movers would you like me to map entry, TP, and Stop Loss levels for?"
            BroadTopicIntent.DIVIDEND_INVESTING -> "Are you focusing on IDX dividend leaders or US growth stocks for your long-term plan?"
            BroadTopicIntent.TRADING_EDUCATION_OR_RISK -> "Would you like a live Stop Loss and position-size calculation on a specific ticker?"
            BroadTopicIntent.GENERAL_MARKET -> "Which IDX stock, US ticker, commodity, or crypto asset would you like me to break down with exact Entry, TP, and Stop Loss levels?"
        }

        if (depthProfile == ResponseDepthProfile.SHORT_DIRECT) {
            val compactSnapLines = snapMetrics.take(3).joinToString("\n") { m ->
                "• ${m.symbol}: ${fmtPrice(m.lastPrice, m.symbol)} (${fmtSignedPct(m.changePercent)}), RSI ${fmt2(m.rsi14)}, Support ${fmtPrice(m.support, m.symbol)}, Res ${fmtPrice(m.resistance, m.symbol)}."
            }
            return if (isId) {
                TextSanitizer.clean(
                    """
                    1. Keputusan & Peta Pasar Live ($subjectDisplayId)
                    $topicDirectLeadId

                    2. Acuan Data & Level Kunci
                    $compactSnapLines
                    • $followUpId
                    """.trimIndent()
                )
            } else {
                TextSanitizer.clean(
                    """
                    1. Market Verdict & Live Pulse ($subjectDisplayEn)
                    $topicDirectLeadEn

                    2. Key Reference Levels
                    $compactSnapLines
                    • $followUpEn
                    """.trimIndent()
                )
            }
        }

        return if (isId) {
            val dataBullets = buildString {
                snapMetrics.take(if (depthProfile == ResponseDepthProfile.BALANCED) 4 else 5).forEach { m ->
                    val rsiNote = when {
                        m.rsi14 >= 68.0 -> "jenuh beli"
                        m.rsi14 <= 34.0 -> "jenuh jual"
                        else -> "momentum stabil"
                    }
                    append(
                        "• ${m.symbol} (${m.displayName}): ${fmtPrice(m.lastPrice, m.symbol)} (${fmtSignedPct(m.changePercent)}), " +
                            "EMA 20 ${fmtPrice(m.ema20, m.symbol)}, RSI 14 ${fmt2(m.rsi14)} ($rsiNote), " +
                            "Support ${fmtPrice(m.support, m.symbol)}, Resistance ${fmtPrice(m.resistance, m.symbol)}.\n"
                    )
                }
                if (depthProfile == ResponseDepthProfile.DEEP) {
                    closedLoop.dataBulletLinesId.forEach { line -> append(line).append('\n') }
                    append("• Rotasi Lintas-Aset: rata-rata ekuitas ${fmtSignedPct(regime.equityAvgMovePct)} dibanding safe-haven ${fmtSignedPct(regime.safeHavenMovePct)} (breadth ${regime.breadthPercent}%).")
                }
            }.trim()

            val primaryFocus = snapMetrics.firstOrNull()
            val secondaryFocus = snapMetrics.getOrNull(1)
            val option1LineId = if (primaryFocus != null) {
                "• Opsi 1 — Akumulasi Bertahap (${primaryFocus.symbol}): Cicil masuk di area support ${fmtPrice(primaryFocus.support, primaryFocus.symbol)} – EMA 20 (${fmtPrice(primaryFocus.ema20, primaryFocus.symbol)}) dengan target resistance ${fmtPrice(primaryFocus.resistance, primaryFocus.symbol)}."
            } else {
                "• Opsi 1 — Akumulasi Bertahap (Buy on Support): Cicil masuk 3 tahap (40% / 35% / 25%) pada aset berfundamental kuat di area support terkonfirmasi."
            }
            val option2LineId = if (secondaryFocus != null) {
                "• Opsi 2 — Rotasi & Diversifikasi (${secondaryFocus.symbol}): Pantau konfirmasi di support ${fmtPrice(secondaryFocus.support, secondaryFocus.symbol)} menuju resistance ${fmtPrice(secondaryFocus.resistance, secondaryFocus.symbol)}."
            } else {
                "• Opsi 2 — Konfirmasi Breakout: Tambah posisi hanya jika harga menembus resistance kunci dengan dukungan volume di atas rata-rata."
            }
            val riskGuardLineId = if (primaryFocus != null) {
                val slFocus = fmtPrice(primaryFocus.support * (1.0 - (primaryFocus.atrPercent / 180.0).coerceIn(0.012, 0.04)), primaryFocus.symbol)
                "• Batas Proteksi & Porsi Modal: Pasang Stop Loss disiplin di bawah $slFocus (ATR ${fmt2(primaryFocus.atrPercent)}%) | Batasi risiko maksimal 1,0%–1,5% dari modal per posisi."
            } else {
                "• Batas Proteksi & Porsi Modal: Pasang Stop Loss 1,5x ATR di bawah support dan batasi risiko maksimal 1,0%–1,5% dari modal per posisi."
            }

            TextSanitizer.clean(
                """
                1. Keputusan & Peta Pasar Live ($subjectDisplayId)
                $topicDirectLeadId

                2. Analisis Berita & Katalis Pasar
                $newsBullets

                3. Konsensus Data Kuantitatif & Level Kunci
                $dataBullets

                4. Pilihan Eksekusi & Manajemen Risiko
                $option1LineId
                $option2LineId
                $riskGuardLineId
                • $followUpId
                """.trimIndent()
            )
        } else {
            val dataBullets = buildString {
                snapMetrics.take(if (depthProfile == ResponseDepthProfile.BALANCED) 4 else 5).forEach { m ->
                    append(
                        "• ${m.symbol} (${m.displayName}): ${fmtPrice(m.lastPrice, m.symbol)} (${fmtSignedPct(m.changePercent)}), " +
                            "EMA 20 ${fmtPrice(m.ema20, m.symbol)}, RSI 14 ${fmt2(m.rsi14)}, " +
                            "Support ${fmtPrice(m.support, m.symbol)}, Resistance ${fmtPrice(m.resistance, m.symbol)}.\n"
                    )
                }
                if (depthProfile == ResponseDepthProfile.DEEP) {
                    closedLoop.dataBulletLinesEn.forEach { line -> append(line).append('\n') }
                    append("• Cross-Asset Rotation: equities average ${fmtSignedPct(regime.equityAvgMovePct)} versus safe havens at ${fmtSignedPct(regime.safeHavenMovePct)} (${regime.breadthPercent}% breadth).")
                }
            }.trim()

            val primaryFocus = snapMetrics.firstOrNull()
            val secondaryFocus = snapMetrics.getOrNull(1)
            val option1LineEn = if (primaryFocus != null) {
                "• Option 1 — Staged Accumulation (${primaryFocus.symbol}): Scale entries near support ${fmtPrice(primaryFocus.support, primaryFocus.symbol)} – EMA 20 (${fmtPrice(primaryFocus.ema20, primaryFocus.symbol)}) targeting resistance at ${fmtPrice(primaryFocus.resistance, primaryFocus.symbol)}."
            } else {
                "• Option 1 — Staged Accumulation: Scale entries across 3 tranches (40% / 35% / 25%) near verified support zones."
            }
            val option2LineEn = if (secondaryFocus != null) {
                "• Option 2 — Diversification Watch (${secondaryFocus.symbol}): Monitor support at ${fmtPrice(secondaryFocus.support, secondaryFocus.symbol)} toward resistance at ${fmtPrice(secondaryFocus.resistance, secondaryFocus.symbol)}."
            } else {
                "• Option 2 — Breakout Confirmation: Add exposure only on a confirmed close above key resistance."
            }
            val riskGuardLineEn = "• Stop Loss & Position Sizing: Anchor stops 1.5x ATR below support and cap per-position risk at 1.0%–1.5% of total equity."

            TextSanitizer.clean(
                """
                1. Market Verdict & Live Pulse ($subjectDisplayEn)
                $topicDirectLeadEn

                2. News Catalysts & Market Drivers
                $newsBullets

                3. Quantitative Data & Key Levels
                $dataBullets

                4. Execution Options & Risk Management
                $option1LineEn
                $option2LineEn
                $riskGuardLineEn
                • $followUpEn
                """.trimIndent()
            )
        }
    }

    // =========================================================================
    // INTERNAL VECTOR & FORMATTING HELPERS
    // =========================================================================

    private fun tokenizeFiltered(text: String): List<String> {
        return VectorMath.tokenize(TextSanitizer.clean(text))
            .filter { it.length >= 2 && it !in STOPWORDS }
    }

    private fun expandQueryTokens(tokens: List<String>): List<String> {
        if (tokens.isEmpty()) return emptyList()
        val out = ArrayList<String>(tokens.size * 2)
        for (t in tokens) {
            out.add(t)
            QUERY_EXPANSIONS[t]?.let { out.addAll(it) }
        }
        return out.distinct()
    }

    private fun cosineSparse(a: Map<String, Double>, b: Map<String, Double>): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        var dot = 0.0
        var normA = 0.0
        var normB = 0.0
        for ((k, va) in a) {
            normA += va * va
            val vb = b[k]
            if (vb != null) dot += va * vb
        }
        for ((_, vb) in b) {
            normB += vb * vb
        }
        val denom = sqrt(normA) * sqrt(normB)
        return if (denom > 1e-9) (dot / denom).coerceIn(0.0, 1.0) else 0.0
    }

    private fun pickVariant(seed: Int, options: List<String>): String {
        if (options.isEmpty()) return ""
        return options[(abs(seed) % options.size)]
    }

    private fun fmtPrice(price: Double, symbol: String): String =
        UnifiedQuantFormulaEngine.fmtPriceCompact(price, symbol)

    private fun fmt2(value: Double): String = String.format(Locale.US, "%.2f", value)

    private fun fmtUnits(value: Double): String = String.format(Locale.US, "%.4f", value)

    private fun fmtSignedPct(value: Double): String {
        val sign = if (value >= 0.0) "+" else ""
        return "$sign${fmt2(value)}%"
    }
}

/**
 * Stage 4 Local Editorial Polish Engine:
 * Runs purely on-device (offline-capable) to refine algorithmic NLG drafts into warm,
 * mentor-like financial Indonesian/English prose while locking quantitative numbers.
 *
 * 1. Auto-Proofreader: removes double punctuation, dangling spaces/brackets, and normalizes casing.
 * 2. Regime-Aware Discourse Variator: injects natural regime/sentiment guidance cues without jargon.
 * 3. Consistency Guard: verifies all quantitative anchor numbers (SL, TP, Kelly %, Drift %) survive intact.
 */
object LocalEditorialPolishEngine {

    private val MULTI_DOT = Regex("\\.{2,}")
    private val MULTI_COMMA = Regex(",{2,}")
    private val MULTI_SPACE = Regex("[ \\t]{2,}")
    private val SPACE_BEFORE_PUNCT = Regex("\\s+([.,;:!?])")
    private val EMPTY_PARENS = Regex("\\(\\s*\\)")
    private val DANGLING_HYPHEN = Regex("\\s+-\\s*$")
    private val SENTENCE_START_LOWER = Regex("(?<=\\.\\s)[a-z]")

    fun polishAndHumanize(
        draft: String,
        regime: String,
        sentiment: String,
        language: AppLanguage,
        anchorNumbers: List<String> = emptyList()
    ): String {
        val trimmed = draft.trim()
        if (trimmed.isEmpty()) return ""

        // 1. Auto-Proofreader (per-line safe so numbered reports keep structure)
        val proofread = trimmed.lines().joinToString("\n") { rawLine ->
            val cleanLine = rawLine.trim()
            if (cleanLine.isEmpty()) return@joinToString ""
            var line = cleanLine
                .replace(EMPTY_PARENS, "")
                .replace(MULTI_DOT, ".")
                .replace(MULTI_COMMA, ",")
                .replace(SPACE_BEFORE_PUNCT, "$1")
                .replace(MULTI_SPACE, " ")
                .replace(DANGLING_HYPHEN, "")
                .replace(".,", ".")
                .replace(",.", ".")
                .replace("..", ".")
                .trim()
            line = SENTENCE_START_LOWER.replace(line) { m -> m.value.uppercase(Locale.US) }
            if (line.isNotEmpty() && line[0].isLowerCase()) {
                line = line[0].uppercaseChar() + line.substring(1)
            }
            line
        }.trim()

        // 2. Regime-Aware Discourse Variator (only on short single-paragraph summaries that lack action cues)
        val isSingleParagraph = !proofread.contains("\n") && proofread.length in 35..260
        val lower = proofread.lowercase(Locale.US)
        val alreadyHasMentorCue = lower.contains("cicil") || lower.contains("stop loss") ||
            lower.contains("disiplin") || lower.contains("risiko") ||
            lower.contains("staged") || lower.contains("risk") || lower.contains("discipline")

        val varied = if (isSingleParagraph && !alreadyHasMentorCue) {
            val reg = regime.uppercase(Locale.US)
            val sent = sentiment.uppercase(Locale.US)
            val cue = if (language == AppLanguage.ID) {
                when {
                    reg.contains("BEAR") || reg.contains("HIGH") || sent.contains("BEAR") ->
                        " Utamakan perlindungan modal dan jaga ukuran posisi tetap konservatif."
                    reg.contains("BULL") || sent.contains("BULL") ->
                        " Eksekusi bertahap mengikuti tren tetap lebih sehat sambil menjaga batas risiko."
                    else ->
                        " Sikap selektif di area support membantu menjaga rasio risiko-imbal hasil tetap optimal."
                }
            } else {
                when {
                    reg.contains("BEAR") || reg.contains("HIGH") || sent.contains("BEAR") ->
                        " Prioritize capital preservation and keep position sizing conservative."
                    reg.contains("BULL") || sent.contains("BULL") ->
                        " Staged entries along the trend remain healthiest while honoring risk limits."
                    else ->
                        " Selective entries near support help keep risk-reward balanced."
                }
            }
            val baseWithDot = if (proofread.endsWith(".") || proofread.endsWith("!") || proofread.endsWith("?")) {
                proofread
            } else {
                "$proofread."
            }
            baseWithDot + cue
        } else {
            proofread
        }

        // 3. Consistency Guard: guarantee zero numeric corruption on anchor values (SL, TP, Kelly %, Drift %)
        val anchorsPreserved = anchorNumbers
            .filter { it.isNotBlank() }
            .all { anchor -> varied.contains(anchor) || !trimmed.contains(anchor) }

        return if (anchorsPreserved) varied else proofread
    }
}
