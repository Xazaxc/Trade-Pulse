package com.example.domain

import android.content.Context
import com.example.data.MarketAssetSnapshot
import com.example.data.MarketHeadline
import com.example.util.AppLanguage
import com.example.util.TextSanitizer
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

data class PretrainedCheckpointMeta(
    val version: String,
    val epochs: Int,
    val marketEpisodesTrained: Int,
    val qaPairsCount: Int,
    val newsInsightsCount: Int,
    val intentSamplesCount: Int,
    val validationAccuracyPct: Int,
    val validationBrierScore: Double,
    val intentAccuracyPct: Int,
    val vocabSize: Int
)

data class PretrainedQaEntry(
    val id: String,
    val category: String,
    val symbols: List<String>,
    val tags: List<String>,
    val questionId: String,
    val questionEn: String,
    val answerId: String,
    val answerEn: String,
    val actionId: String,
    val actionEn: String,
    val vector24: DoubleArray
)

data class PretrainedNewsInsight(
    val id: String,
    val symbols: List<String>,
    val topic: String,
    val sentiment: String,
    val headlineId: String,
    val headlineEn: String,
    val impactId: String,
    val impactEn: String,
    val vector24: DoubleArray
)

data class RetrievedQaMatch(
    val entry: PretrainedQaEntry,
    val score: Double,
    val matchedSymbols: List<String>,
    val relatedNews: List<PretrainedNewsInsight>
)

/**
 * TradePulse Pre-Trained Local Language Model & Financial Knowledge Engine.
 *
 * Loads the multi-epoch offline-trained checkpoint (`assets/tradepulse_pretrained_lm.json`)
 * containing:
 * - Pre-trained 8D market direction weights & 8-expert Hedge bandit weights (2,400 episodes, 45 epochs)
 * - Pre-trained bilingual intent/depth/domain vocabulary token weights (35 epochs, 100% intent acc)
 * - 24D semantic retrieval index + IDF dictionary across curated financial Q&A and macro/news causal insights
 *
 * Bridges pre-trained intelligence seamlessly with LIVE in-app asset snapshots, live news headlines,
 * and continual online learning in [AdaptiveMlLearningEngine].
 */
object PretrainedLocalLmEngine {

    private const val ASSET_FILE_NAME = "tradepulse_pretrained_lm.json"
    private const val VECTOR_DIM = 24

    private val lock = Any()
    @Volatile private var loaded: Boolean = false
    @Volatile private var metadata: PretrainedCheckpointMeta? = null
    @Volatile private var qaEntries: List<PretrainedQaEntry> = emptyList()
    @Volatile private var newsEntries: List<PretrainedNewsInsight> = emptyList()
    @Volatile private var idfTable: Map<String, Double> = emptyMap()

    private val STOPWORDS = setOf(
        "yang", "dan", "di", "ke", "dari", "untuk", "pada", "dengan", "atau", "ini", "itu",
        "adalah", "akan", "bisa", "juga", "tidak", "ada", "dalam", "saat", "karena", "jika",
        "jadi", "apa", "bagaimana", "kenapa", "mengapa", "kapan", "siapa", "berapa", "mana",
        "the", "and", "for", "with", "that", "this", "from", "are", "was", "were", "have",
        "has", "had", "will", "would", "could", "should", "what", "when", "where", "why",
        "how", "into", "about", "than", "then", "them", "they", "their", "your", "our",
        "nya", "kah", "pun", "lah", "dong", "sih", "nih", "ya", "yg", "dg", "dgn", "utk",
        "hari", "sekarang", "terbaru", "tolong", "jelaskan", "kasih", "tahu", "coba", "gimana"
    )

    private val SYNONYMS = mapOf(
        "emas" to listOf("xauusd", "gold", "bullion", "logam"),
        "gold" to listOf("xauusd", "emas", "bullion"),
        "perak" to listOf("xagusd", "silver"),
        "minyak" to listOf("oil", "wti", "brent", "crude", "energi"),
        "oil" to listOf("wti", "brent", "minyak", "crude"),
        "rupiah" to listOf("usdidr", "idr", "kurs", "bi"),
        "dolar" to listOf("dxy", "usd", "usdidr", "fed"),
        "dollar" to listOf("dxy", "usd", "fed"),
        "bitcoin" to listOf("btc", "kripto", "crypto"),
        "btc" to listOf("bitcoin", "kripto", "crypto"),
        "ethereum" to listOf("eth", "kripto", "crypto"),
        "eth" to listOf("ethereum", "kripto", "crypto"),
        "solana" to listOf("sol", "kripto", "crypto"),
        "ihsg" to listOf("idx", "jakarta", "indonesia", "bursa"),
        "bca" to listOf("bbca", "bank", "perbankan"),
        "bri" to listOf("bbri", "bank", "perbankan"),
        "mandiri" to listOf("bmri", "bank", "perbankan"),
        "bni" to listOf("bbni", "bank", "perbankan"),
        "nvidia" to listOf("nvda", "chip", "semikonduktor", "ai"),
        "apple" to listOf("aapl", "iphone", "bigtech"),
        "microsoft" to listOf("msft", "cloud", "azure", "ai"),
        "tesla" to listOf("tsla", "ev", "otomotif"),
        "google" to listOf("googl", "alphabet", "search", "cloud"),
        "amazon" to listOf("amzn", "aws", "ecommerce"),
        "meta" to listOf("facebook", "iklan", "reels"),
        "suku" to listOf("bunga", "rate", "fed", "fomc", "bi"),
        "inflasi" to listOf("cpi", "pce", "harga", "fed"),
        "stoploss" to listOf("sl", "cutloss", "risiko", "atr", "stop", "loss"),
        "cutloss" to listOf("stoploss", "sl", "risiko", "stop", "loss"),
        "boncos" to listOf("rugi", "loss", "risiko", "stoploss", "sizing"),
        "nyangkut" to listOf("cutloss", "stoploss", "rebalancing", "dca", "crash"),
        "cicil" to listOf("dca", "akumulasi", "investasi"),
        "swing" to listOf("trading", "ema", "support", "resistance"),
        "jebakan" to listOf("bull", "trap", "false", "breakout")
    )

    private val CONCEPTUAL_TRIGGERS = listOf(
        "kenapa", "mengapa", "apa itu", "apa arti", "apa beda", "perbedaan", "bagaimana cara",
        "gimana cara", "cara baca", "cara pakai", "cara atur", "cara pasang", "cara hindari",
        "cara kerja", "faktor penggerak", "penggerak utama", "keunggulan", "dampak", "pengaruh",
        "kapan waktu", "lebih baik", "lebih menguntungkan", "untuk pemula", "apa yang harus dilakukan",
        "why does", "why is", "why do", "what is", "what are", "what drives", "how do", "how to",
        "difference between", "compare", "should i use", "when should", "avoid a", "what should you do"
    )

    fun isLoaded(): Boolean = loaded

    fun getMetadata(): PretrainedCheckpointMeta? = metadata

    fun getAllQaEntries(): List<PretrainedQaEntry> {
        ensureLoadedFromJvmIfNeeded()
        return qaEntries
    }

    fun getAllNewsInsights(): List<PretrainedNewsInsight> {
        ensureLoadedFromJvmIfNeeded()
        return newsEntries
    }

    fun ensureLoaded(context: Context? = null): Boolean {
        if (loaded) return true
        synchronized(lock) {
            if (loaded) return true
            val rawJson = readJsonFromContextOrJvm(context) ?: return false
            return runCatching {
                parseAndHydrateLocked(rawJson)
                loaded = true
                true
            }.getOrDefault(false)
        }
    }

    /**
     * Safe zero-context loader for domain services and JVM unit tests.
     * In Android runtime, [ensureLoaded(context)] should be called during startup.
     */
    fun ensureLoadedFromJvmIfNeeded(): Boolean {
        if (loaded) return true
        return ensureLoaded(null)
    }

    /**
     * Re-seeds [AdaptiveMlLearningEngine] from the already parsed in-memory checkpoint
     * (useful in unit tests after calling `AdaptiveMlLearningEngine.resetForTest()`).
     */
    fun reseedLearningEngine(context: Context? = null): Boolean {
        val rawJson = readJsonFromContextOrJvm(context) ?: return false
        return synchronized(lock) {
            runCatching {
                parseAndHydrateLocked(rawJson)
                loaded = true
                true
            }.getOrDefault(false)
        }
    }

    private fun readJsonFromContextOrJvm(context: Context?): String? {
        if (context != null) {
            val fromAssets = runCatching {
                context.assets.open(ASSET_FILE_NAME).bufferedReader(Charsets.UTF_8).use { it.readText() }
            }.getOrNull()
            if (!fromAssets.isNullOrBlank()) return fromAssets
        }
        val candidates = listOf(
            File("app/src/main/assets/$ASSET_FILE_NAME"),
            File("src/main/assets/$ASSET_FILE_NAME"),
            File("../app/src/main/assets/$ASSET_FILE_NAME")
        )
        for (file in candidates) {
            if (file.exists() && file.isFile) {
                val txt = runCatching { file.readText(Charsets.UTF_8) }.getOrNull()
                if (!txt.isNullOrBlank()) return txt
            }
        }
        return runCatching {
            PretrainedLocalLmEngine::class.java.classLoader
                ?.getResourceAsStream(ASSET_FILE_NAME)
                ?.bufferedReader(Charsets.UTF_8)
                ?.use { it.readText() }
        }.getOrNull()
    }

    @Suppress("UNCHECKED_CAST")
    private fun parseAndHydrateLocked(rawJson: String) {
        val root = SimpleJsonParser(rawJson).parseValue() as Map<String, Any?>
        val metaObj = root["meta"] as Map<String, Any?>
        val meta = PretrainedCheckpointMeta(
            version = (metaObj["version"] as? String) ?: "tradepulse-lm-v1",
            epochs = (metaObj["epochs"] as? Number)?.toInt() ?: 45,
            marketEpisodesTrained = (metaObj["marketEpisodesTrained"] as? Number)?.toInt() ?: 0,
            qaPairsCount = (metaObj["qaPairsCount"] as? Number)?.toInt() ?: 0,
            newsInsightsCount = (metaObj["newsInsightsCount"] as? Number)?.toInt() ?: 0,
            intentSamplesCount = (metaObj["intentSamplesCount"] as? Number)?.toInt() ?: 0,
            validationAccuracyPct = (metaObj["validationAccuracyPct"] as? Number)?.toInt() ?: 72,
            validationBrierScore = (metaObj["validationBrierScore"] as? Number)?.toDouble() ?: 0.18,
            intentAccuracyPct = (metaObj["intentAccuracyPct"] as? Number)?.toInt() ?: 95,
            vocabSize = (metaObj["vocabSize"] as? Number)?.toInt() ?: 0
        )

        val featArr = root["featureWeights"] as List<Any?>
        val featureWeights = DoubleArray(featArr.size) { (featArr[it] as Number).toDouble() }

        val expObj = root["expertWeights"] as Map<String, Any?>
        val expertWeights = LinkedHashMap<String, Double>(expObj.size)
        expObj.forEach { (k, v) -> expertWeights[k] = (v as Number).toDouble() }

        val tokArr = root["tokenWeights"] as List<Any?>
        val tokenWeights = ArrayList<Triple<String, String, Double>>(tokArr.size)
        for (item in tokArr) {
            val o = item as Map<String, Any?>
            tokenWeights.add(
                Triple(
                    o["t"] as String,
                    o["l"] as String,
                    (o["w"] as Number).toDouble()
                )
            )
        }

        val idfObj = root["idf"] as Map<String, Any?>
        val idfMap = HashMap<String, Double>(idfObj.size)
        idfObj.forEach { (k, v) -> idfMap[k] = (v as Number).toDouble() }

        val qaArr = root["qa"] as List<Any?>
        val parsedQa = ArrayList<PretrainedQaEntry>(qaArr.size)
        for (item in qaArr) {
            val o = item as Map<String, Any?>
            parsedQa.add(
                PretrainedQaEntry(
                    id = o["id"] as String,
                    category = o["cat"] as String,
                    symbols = listToStrings(o["syms"] as List<Any?>),
                    tags = listToStrings(o["tags"] as List<Any?>),
                    questionId = o["q_id"] as String,
                    questionEn = o["q_en"] as String,
                    answerId = o["a_id"] as String,
                    answerEn = o["a_en"] as String,
                    actionId = o["act_id"] as String,
                    actionEn = o["act_en"] as String,
                    vector24 = listToDoubleArray(o["v"] as List<Any?>)
                )
            )
        }

        val newsArr = root["news"] as List<Any?>
        val parsedNews = ArrayList<PretrainedNewsInsight>(newsArr.size)
        for (item in newsArr) {
            val o = item as Map<String, Any?>
            parsedNews.add(
                PretrainedNewsInsight(
                    id = o["id"] as String,
                    symbols = listToStrings(o["syms"] as List<Any?>),
                    topic = o["topic"] as String,
                    sentiment = o["sent"] as String,
                    headlineId = o["h_id"] as String,
                    headlineEn = o["h_en"] as String,
                    impactId = o["imp_id"] as String,
                    impactEn = o["imp_en"] as String,
                    vector24 = listToDoubleArray(o["v"] as List<Any?>)
                )
            )
        }

        metadata = meta
        idfTable = idfMap
        qaEntries = parsedQa
        newsEntries = parsedNews

        AdaptiveMlLearningEngine.hydrateFromPretrainedCheckpoint(
            pretrainedFeatureWeights = featureWeights,
            pretrainedExpertWeights = expertWeights,
            pretrainedTokenWeights = tokenWeights,
            meta = meta
        )
    }

    /**
     * Hybrid semantic + BM25 recall + bigram phrase + symbol affinity retrieval across the
     * pre-trained Q&A knowledge base and news-impact memory, boosted by live user-learned tokens.
     */
    fun retrieveBestQaMatch(
        query: String,
        targetSymbol: String? = null,
        language: AppLanguage = AppLanguage.ID
    ): RetrievedQaMatch? {
        ensureLoadedFromJvmIfNeeded()
        val entries = qaEntries
        if (entries.isEmpty()) return null

        val cleanLower = TextSanitizer.clean(query).lowercase(Locale.US)
        val rawTokens = tokenize(cleanLower)
        if (rawTokens.isEmpty()) return null

        val expanded = expandTokens(rawTokens)
        val qSet = expanded.toSet()
        val qVec = encodeVector24d(expanded)
        val normalizedTargetSym = targetSymbol?.trim()?.uppercase(Locale.US)?.takeIf { it.isNotBlank() }

        // Detect all symbols explicitly mentioned in the query
        val mentionedSyms = LinkedHashSet<String>()
        if (normalizedTargetSym != null) mentionedSyms.add(normalizedTargetSym)
        for (e in entries) {
            for (s in e.symbols) {
                val sl = s.lowercase(Locale.US)
                if (rawTokens.contains(sl) || qSet.contains(sl)) {
                    mentionedSyms.add(s.uppercase(Locale.US))
                }
            }
        }

        var bestEntry: PretrainedQaEntry? = null
        var bestScore = 0.0
        var bestMatchedSyms: List<String> = emptyList()

        for (entry in entries) {
            val cos = cosineSim(qVec, entry.vector24).coerceAtLeast(0.0)
            val entryTags = HashSet<String>(entry.tags.size + entry.symbols.size + 8)
            entry.tags.forEach { entryTags.add(it.lowercase(Locale.US)) }
            entry.symbols.forEach { entryTags.add(it.lowercase(Locale.US)) }
            tokenize(entry.questionId + " " + entry.questionEn).forEach { entryTags.add(it) }

            // IDF-weighted recall over the user's query tokens (with live learned LM boost!)
            var matchedWeight = 0.0
            var totalQueryWeight = 0.0
            for (t in rawTokens.distinct()) {
                val idf = idfTable[t] ?: 1.6
                val learnedBoost = 1.0 + AdaptiveMlLearningEngine.getLearnedTermBoost(t) * 0.45
                val w = idf * learnedBoost
                totalQueryWeight += w
                val syns = SYNONYMS[t].orEmpty()
                if (entryTags.contains(t) || syns.any { entryTags.contains(it) }) {
                    matchedWeight += w
                }
            }
            val lexicalRecall = if (totalQueryWeight > 1e-6) (matchedWeight / totalQueryWeight).coerceIn(0.0, 1.0) else 0.0

            // High-precision phrase & bigram bonuses (e.g., "bull trap", "stop loss", "bi rate", "suku bunga")
            var phraseBonus = 0.0
            val entryTagList = entry.tags
            for (i in 0 until entryTagList.size - 1) {
                val bigram = "${entryTagList[i]} ${entryTagList[i + 1]}"
                if (cleanLower.contains(bigram)) {
                    phraseBonus += 0.16
                }
            }
            phraseBonus = phraseBonus.coerceAtMost(0.32)

            // Exact asset symbol affinity
            val entrySymSet = entry.symbols.map { it.uppercase(Locale.US) }.toSet()
            val symHits = mentionedSyms.filter { it in entrySymSet }
            val symBonus = when {
                symHits.size >= 2 -> 0.28 // comparison query matching both assets!
                symHits.size == 1 -> if (entry.category == "ASSET_THESIS" || entry.category == "MACRO_CAUSAL") 0.18 else 0.12
                else -> 0.0
            }

            // Comparison bonus when user asks to compare two things
            val isComparisonQuery = cleanLower.contains("banding") || cleanLower.contains(" vs ") ||
                cleanLower.contains("perbedaan") || cleanLower.contains("lebih baik") ||
                cleanLower.contains("compare") || cleanLower.contains("difference")
            val compBonus = if (isComparisonQuery && entry.category == "COMPARISON") 0.14 else 0.0

            val score = (0.34 * cos + 0.48 * lexicalRecall + phraseBonus + symBonus + compBonus).coerceIn(0.0, 1.0)
            if (score > bestScore) {
                bestScore = score
                bestEntry = entry
                bestMatchedSyms = symHits
            }
        }

        val winner = bestEntry ?: return null
        val relatedNews = retrieveRelatedNewsInsights(query, winner.symbols + mentionedSyms, topK = 2)
        return RetrievedQaMatch(
            entry = winner,
            score = bestScore,
            matchedSymbols = bestMatchedSyms,
            relatedNews = relatedNews
        )
    }

    fun retrieveRelatedNewsInsights(
        query: String,
        symbols: Collection<String> = emptyList(),
        topK: Int = 2
    ): List<PretrainedNewsInsight> {
        ensureLoadedFromJvmIfNeeded()
        val list = newsEntries
        if (list.isEmpty()) return emptyList()

        val rawTokens = tokenize(TextSanitizer.clean(query).lowercase(Locale.US))
        val expanded = expandTokens(rawTokens)
        val qVec = encodeVector24d(expanded)
        val symSet = symbols.map { it.uppercase(Locale.US) }.toSet()

        return list.map { item ->
            val cos = cosineSim(qVec, item.vector24).coerceAtLeast(0.0)
            val symOverlap = item.symbols.count { it.uppercase(Locale.US) in symSet }
            val symScore = if (symOverlap > 0) (0.25 + min(0.20, symOverlap * 0.10)) else 0.0
            item to (0.65 * cos + symScore)
        }
            .filter { it.second >= 0.24 }
            .sortedByDescending { it.second }
            .take(topK)
            .map { it.first }
    }

    /**
     * Decides when a user's question is best answered directly by the pre-trained financial brain
     * (fused with live app asset snapshots & live headlines), versus live single-asset technical
     * reports where the pre-trained insight serves as supplementary fundamental context.
     */
    fun shouldAnswerDirectlyWithKnowledge(
        query: String,
        match: RetrievedQaMatch?,
        focusedHeadline: MarketHeadline?,
        scope: AlgorithmicNlgWriter.ResearchQueryScope,
        critiqueCode: String? = null,
        customNote: String? = null
    ): Boolean {
        if (match == null || focusedHeadline != null) return false
        if (!critiqueCode.isNullOrBlank() || !customNote.isNullOrBlank()) {
            return false
        }
        if (scope == AlgorithmicNlgWriter.ResearchQueryScope.DISALLOWED_UNSAFE ||
            scope == AlgorithmicNlgWriter.ResearchQueryScope.OUT_OF_SCOPE_GENERAL
        ) {
            return false
        }

        val clean = TextSanitizer.clean(query).lowercase(Locale.US)
        val isConceptual = CONCEPTUAL_TRIGGERS.any { clean.contains(it) }
        val isPureLivePrice = (clean.contains("harga sekarang") || clean.contains("berapa harga") ||
            clean.contains("price right now") || clean.contains("current price")) && !isConceptual
        if (isPureLivePrice) return false

        val isBuySellPrompt = (clean.contains("layak beli") || clean.contains("beli atau jual") ||
            clean.contains("buy or sell") || clean.contains("should i buy")) && !isConceptual
        if (isBuySellPrompt && match.entry.category == "ASSET_THESIS") return false

        return when (match.entry.category) {
            "TECHNICAL_EDU", "RISK_STRATEGY", "MACRO_CAUSAL", "COMPARISON" ->
                match.score >= if (isConceptual) 0.42 else 0.56
            "METHODOLOGY" -> match.score >= 0.46
            "ASSET_THESIS" -> isConceptual && match.score >= 0.46
            else -> false
        }
    }

    /**
     * Composes a high-clarity, live-data-grounded answer using the pre-trained Local LM brain,
     * automatically adapting to the LIVE prices, RSI/EMA structure, Fear & Greed, and live news
     * currently loaded inside the app.
     */
    fun composeGroundedKnowledgeAnswer(
        question: String,
        match: RetrievedQaMatch,
        snapshots: Map<String, MarketAssetSnapshot>,
        liveHeadlines: List<MarketHeadline>,
        language: AppLanguage
    ): String {
        val isId = language == AppLanguage.ID
        val entry = match.entry
        val coreAnswer = if (isId) entry.answerId else entry.answerEn
        val actionRule = if (isId) entry.actionId else entry.actionEn

        // Ground pre-trained knowledge with LIVE market snapshots from the app
        val targetSyms = (match.matchedSymbols + entry.symbols).distinct().take(3)
        val liveSnapshots = targetSyms.mapNotNull { sym ->
            snapshots.values
                .sortedBy { it.asset.tvSymbol.uppercase(Locale.US) }
                .firstOrNull { it.asset.symbol.equals(sym, ignoreCase = true) && it.lastPrice > 0.0 }
        }

        val liveLines = liveSnapshots.map { snap ->
            val q = UnifiedQuantFormulaEngine.computeSnapshotMetrics(snap)
            val priceStr = UnifiedQuantFormulaEngine.fmtPriceCompact(q.lastPrice, snap.asset.symbol)
            val sign = if (q.changePercent >= 0) "+" else ""
            val chgStr = String.format(Locale.US, "%s%.2f%%", sign, q.changePercent)
            val trendTxt = if (q.lastPrice >= q.ema20) {
                if (isId) "di atas EMA20" else "above EMA20"
            } else {
                if (isId) "di bawah EMA20" else "below EMA20"
            }
            val supStr = UnifiedQuantFormulaEngine.fmtPriceCompact(q.support, snap.asset.symbol)
            val resStr = UnifiedQuantFormulaEngine.fmtPriceCompact(q.resistance, snap.asset.symbol)
            if (isId) {
                "• ${snap.asset.symbol} (Live): $priceStr ($chgStr), posisi $trendTxt, RSI ${String.format(Locale.US, "%.1f", q.rsi14)}, support $supStr / resistensi $resStr."
            } else {
                "• ${snap.asset.symbol} (Live): $priceStr ($chgStr), trading $trendTxt, RSI ${String.format(Locale.US, "%.1f", q.rsi14)}, support $supStr / resistance $resStr."
            }
        }

        // Match LIVE app headlines first; otherwise use pre-trained macro/news causal memory
        val relevantLiveNews = liveHeadlines.filter { h ->
            targetSyms.any { s ->
                h.relatedSymbol.equals(s, ignoreCase = true) ||
                    h.title.contains(s, ignoreCase = true)
            }
        }.take(1)

        val newsInsightLine = when {
            relevantLiveNews.isNotEmpty() -> {
                val h = relevantLiveNews.first()
                val tone = when (h.sentiment) {
                    com.example.data.NewsSentiment.BULLISH -> if (isId) "positif" else "bullish"
                    com.example.data.NewsSentiment.BEARISH -> if (isId) "negatif" else "bearish"
                    else -> if (isId) "netral" else "neutral"
                }
                if (isId) {
                    "• Katalis Berita Live: \"${h.title.take(110)}\" (${h.source}, nada $tone)."
                } else {
                    "• Live News Catalyst: \"${h.title.take(110)}\" (${h.source}, $tone tone)."
                }
            }
            match.relatedNews.isNotEmpty() -> {
                val ni = match.relatedNews.first()
                if (isId) "• Konteks Pasar & Katalis: ${ni.impactId}"
                else "• Market & Catalyst Context: ${ni.impactEn}"
            }
            else -> null
        }

        val followUp = buildFollowUpQuestion(entry, targetSyms.firstOrNull(), isId)

        return buildString {
            append(coreAnswer)
            if (liveLines.isNotEmpty()) {
                append("\n\n")
                append(if (isId) "Konteks Data Live di Aplikasi Saat Ini:" else "Live In-App Market Context:")
                liveLines.forEach {
                    append("\n")
                    append(it)
                }
            } else if (snapshots.isNotEmpty()) {
                val fg = TechnicalEngine.computeFearAndGreedIndex(snapshots, liveHeadlines)
                append("\n\n")
                append(
                    if (isId) {
                        "• Kondisi Pasar Live: Fear & Greed berada di skor ${fg.score} (${fg.zone.labelId}) dari ${snapshots.size} aset terpantau."
                    } else {
                        "• Live Market Pulse: Fear & Greed sits at ${fg.score} (${fg.zone.labelEn}) across ${snapshots.size} tracked assets."
                    }
                )
            }
            append("\n\n")
            append(if (isId) "Penerapan Praktis:" else "Practical Application:")
            append("\n• ")
            append(actionRule)
            if (!newsInsightLine.isNullOrBlank()) {
                append("\n")
                append(newsInsightLine)
            }
            append("\n\n")
            append(followUp)
        }.trim()
    }

    /**
     * Returns a concise 1-sentence domain catalyst/causal insight from the pre-trained model
     * to enrich live single-asset/market reports and Gemma-LM verification fact-sheets.
     */
    fun extractSupplementaryInsight(
        query: String,
        targetSymbol: String?,
        language: AppLanguage
    ): String? {
        ensureLoadedFromJvmIfNeeded()
        val match = retrieveBestQaMatch(query, targetSymbol, language) ?: return null
        if (match.score < 0.34) return null
        val isId = language == AppLanguage.ID
        val firstSentence = (if (isId) match.entry.answerId else match.entry.answerEn)
            .substringBefore(". ")
            .trim()
            .trimEnd('.')
        if (firstSentence.length < 24) return null
        return if (isId) {
            "Wawasan Fundamental LM: $firstSentence."
        } else {
            "Local LM Fundamental Context: $firstSentence."
        }
    }

    private fun buildFollowUpQuestion(
        entry: PretrainedQaEntry,
        primarySym: String?,
        isId: Boolean
    ): String {
        return when {
            !primarySym.isNullOrBlank() && isId ->
                "Apakah Anda ingin saya hitung rencana entry, Target Profit, dan Stop Loss ATR untuk $primarySym berdasarkan harga live sekarang?"
            !primarySym.isNullOrBlank() ->
                "Would you like me to map out an ATR-calibrated entry, Take Profit, and Stop Loss plan for $primarySym using live prices?"
            entry.category == "TECHNICAL_EDU" && isId ->
                "Apakah Anda ingin saya terapkan indikator ini langsung ke salah satu saham, emas, atau kripto di watchlist Anda?"
            entry.category == "TECHNICAL_EDU" ->
                "Would you like me to apply this indicator directly to one of the stocks, gold, or crypto assets in your watchlist?"
            isId ->
                "Apakah Anda ingin saya bantu menyusun simulasi alokasi atau membandingkan aset spesifik dari data pasar live?"
            else ->
                "Would you like to run an allocation check or compare specific assets using live market data?"
        }
    }

    private fun tokenize(text: String): List<String> {
        return Regex("[a-z0-9]+")
            .findAll(text.lowercase(Locale.US))
            .map { it.value }
            .filter { it.length >= 2 && it !in STOPWORDS }
            .toList()
    }

    private fun expandTokens(tokens: List<String>): List<String> {
        val out = ArrayList<String>(tokens.size * 2)
        for (t in tokens) {
            out.add(t)
            SYNONYMS[t]?.let { out.addAll(it) }
        }
        return out
    }

    private fun encodeVector24d(tokens: List<String>): DoubleArray {
        val vec = DoubleArray(VECTOR_DIM)
        if (tokens.isEmpty()) return vec
        val tf = HashMap<String, Int>()
        for (t in tokens) tf[t] = (tf[t] ?: 0) + 1
        for ((tok, cnt) in tf) {
            val idf = idfTable[tok] ?: 1.5
            val learnedBoost = 1.0 + AdaptiveMlLearningEngine.getLearnedTermBoost(tok) * 0.35
            val w = (1.0 + ln(1.0 + cnt.toDouble())) * idf * learnedBoost
            val h = tok.hashCode()
            val idx1 = abs(h) % VECTOR_DIM
            val idx2 = abs((tok + "#2").hashCode()) % VECTOR_DIM
            val sign1 = if ((h and 1) == 0) 1.0 else -1.0
            val sign2 = if (((h ushr 1) and 1) == 0) 1.0 else -1.0
            vec[idx1] += sign1 * w
            vec[idx2] += sign2 * w * 0.65
        }
        var sumSq = 0.0
        for (v in vec) sumSq += v * v
        val norm = sqrt(sumSq)
        if (norm > 1e-8) {
            for (i in vec.indices) vec[i] /= norm
        }
        return vec
    }

    private fun cosineSim(a: DoubleArray, b: DoubleArray): Double {
        if (a.size != b.size || a.isEmpty()) return 0.0
        var dot = 0.0
        for (i in a.indices) dot += a[i] * b[i]
        return dot
    }

    private fun listToStrings(list: List<Any?>): List<String> = list.map { it.toString() }

    private fun listToDoubleArray(list: List<Any?>): DoubleArray =
        DoubleArray(list.size) { (list[it] as Number).toDouble() }

    private class SimpleJsonParser(private val s: String) {
        private var pos = 0

        fun parseValue(): Any? {
            skipWs()
            if (pos >= s.length) return null
            return when (s[pos]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> parseString()
                't' -> { pos += 4; true }
                'f' -> { pos += 5; false }
                'n' -> { pos += 4; null }
                else -> parseNumber()
            }
        }

        private fun parseObject(): Map<String, Any?> {
            pos++ // '{'
            val map = LinkedHashMap<String, Any?>()
            skipWs()
            if (pos < s.length && s[pos] == '}') { pos++; return map }
            while (pos < s.length) {
                skipWs()
                val key = parseString()
                skipWs()
                if (pos < s.length && s[pos] == ':') pos++
                map[key] = parseValue()
                skipWs()
                if (pos < s.length && s[pos] == ',') { pos++; continue }
                if (pos < s.length && s[pos] == '}') { pos++; break }
                break
            }
            return map
        }

        private fun parseArray(): List<Any?> {
            pos++ // '['
            val list = ArrayList<Any?>()
            skipWs()
            if (pos < s.length && s[pos] == ']') { pos++; return list }
            while (pos < s.length) {
                list.add(parseValue())
                skipWs()
                if (pos < s.length && s[pos] == ',') { pos++; continue }
                if (pos < s.length && s[pos] == ']') { pos++; break }
                break
            }
            return list
        }

        private fun parseString(): String {
            pos++ // '"'
            val sb = StringBuilder()
            while (pos < s.length) {
                val c = s[pos++]
                if (c == '"') break
                if (c == '\\' && pos < s.length) {
                    when (val esc = s[pos++]) {
                        '"', '\\', '/' -> sb.append(esc)
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            val hex = s.substring(pos, min(pos + 4, s.length))
                            sb.append(hex.toInt(16).toChar())
                            pos += 4
                        }
                        else -> sb.append(esc)
                    }
                } else {
                    sb.append(c)
                }
            }
            return sb.toString()
        }

        private fun parseNumber(): Number {
            val start = pos
            while (pos < s.length && s[pos] in "-0123456789.eE+") pos++
            val raw = s.substring(start, pos)
            return if (raw.contains('.') || raw.contains('e') || raw.contains('E')) {
                raw.toDouble()
            } else {
                raw.toLong()
            }
        }

        private fun skipWs() {
            while (pos < s.length && s[pos] <= ' ') pos++
        }
    }
}
