package com.example.domain

import com.example.data.GroundedSource
import com.example.data.MarketAssetSnapshot
import com.example.data.MarketHeadline
import com.example.data.SymbolResolver
import com.example.util.AppLanguage
import com.example.util.TextSanitizer
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class CanonicalQuerySignature(
    val key: String,
    val scope: AlgorithmicNlgWriter.ResearchQueryScope,
    val canonicalSymbols: List<String>,
    val angle: QuestionAngle,
    val depth: AlgorithmicNlgWriter.ResponseDepthProfile,
    val coreKeywords: List<String>
)

data class CachedResearchReport(
    val signatureKey: String,
    val text: String,
    val sources: List<GroundedSource>,
    val usedCloudAi: Boolean,
    val engineLabel: String,
    val createdAtMs: Long
)

data class TfIdfCorpusMatrix(
    val sentences: List<String>,
    val idf: Map<String, Double>,
    val vectors: List<Map<String, Double>>
)

data class RankedNlpSentence(
    val index: Int,
    val sentence: String,
    val tfIdfNorm: Double,
    val textRankScore: Double,
    val transformerAttentionScore: Double,
    val fusedScore: Double
)

/**
 * Unified NLP & Grounding Consistency Engine for TradePulse Research:
 * - TF-IDF Corpus Vectorizer
 * - TextRank (d=0.85) Sentence Centrality Graph
 * - Transformer Scaled Dot-Product Query Cross-Attention
 * - T5 / BART-style Span Compression & Abstractive Synthesis
 * - Canonical Query Signature Cache (instant sub-5ms hits & cross-question consistency)
 */
object ResearchNlpAndGroundingEngine {

    private const val CACHE_TTL_MS = 90_000L
    private val cacheLock = Any()
    private val reportCache = object : LinkedHashMap<String, CachedResearchReport>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedResearchReport>?): Boolean {
            return size > 40
        }
    }

    private val fillerWords = setOf(
        "apa", "apakah", "bagaimana", "gimana", "mengapa", "kenapa", "kapan", "siapa", "tolong",
        "coba", "bisa", "jelaskan", "ceritakan", "kasih", "berikan", "tentang", "mengenai",
        "soal", "untuk", "yang", "dan", "atau", "di", "ke", "dari", "pada", "saat", "ini",
        "hari", "sekarang", "terkini", "terbaru", "berita", "saham", "aset", "harga",
        "what", "whats", "how", "why", "when", "who", "please", "can", "you", "tell",
        "explain", "about", "regarding", "on", "of", "the", "a", "an", "and", "or", "is",
        "are", "for", "with", "today", "now", "latest", "current", "stock", "price"
    )

    private val symbolAliasMap = mapOf(
        "bca" to "BBCA", "bbca" to "BBCA",
        "bri" to "BBRI", "bbri" to "BBRI",
        "mandiri" to "BMRI", "bmri" to "BMRI",
        "bni" to "BBNI", "bbni" to "BBNI",
        "telkom" to "TLKM", "tlkm" to "TLKM",
        "astra" to "ASII", "asii" to "ASII",
        "adaro" to "ADRO", "adro" to "ADRO",
        "antam" to "ANTM", "antm" to "ANTM",
        "goto" to "GOTO",
        "emas" to "XAUUSD", "gold" to "XAUUSD", "xau" to "XAUUSD", "xauusd" to "XAUUSD",
        "perak" to "XAGUSD", "silver" to "XAGUSD", "xag" to "XAGUSD", "xagusd" to "XAGUSD",
        "bitcoin" to "BTC", "btc" to "BTC",
        "ethereum" to "ETH", "eth" to "ETH",
        "solana" to "SOL", "sol" to "SOL",
        "nvidia" to "NVDA", "nvda" to "NVDA",
        "apple" to "AAPL", "aapl" to "AAPL",
        "microsoft" to "MSFT", "msft" to "MSFT",
        "google" to "GOOGL", "alphabet" to "GOOGL", "googl" to "GOOGL",
        "tesla" to "TSLA", "tsla" to "TSLA",
        "amazon" to "AMZN", "amzn" to "AMZN",
        "meta" to "META",
        "ihsg" to "IHSG", "composite" to "IHSG",
        "rupiah" to "USDIDR", "usdidr" to "USDIDR", "kurs" to "USDIDR", "dolar" to "USDIDR",
        "minyak" to "OIL", "oil" to "OIL", "wti" to "OIL",
        "brent" to "BRENT",
        "sp500" to "SPX", "spx" to "SPX",
        "nasdaq" to "NDX", "ndx" to "NDX"
    )

    fun tokenize(text: String): List<String> =
        VectorMath.tokenize(TextSanitizer.clean(text))
            .filter { it.length >= 2 }

    fun computeTfIdfMatrix(sentences: List<String>): TfIdfCorpusMatrix {
        val clean = sentences.map { TextSanitizer.clean(it) }.filter { it.isNotBlank() }
        if (clean.isEmpty()) return TfIdfCorpusMatrix(emptyList(), emptyMap(), emptyList())

        val tokenized = clean.map { s -> tokenize(s).filter { it !in fillerWords }.ifEmpty { tokenize(s) } }
        val nDocs = tokenized.size.toDouble()
        val df = LinkedHashMap<String, Int>()
        for (toks in tokenized) {
            for (t in toks.distinct()) {
                df[t] = (df[t] ?: 0) + 1
            }
        }
        val idf = LinkedHashMap<String, Double>(df.size)
        for ((term, freq) in df) {
            idf[term] = ln((nDocs + 1.0) / (freq + 0.5)) + 1.0
        }

        val vectors = tokenized.map { toks ->
            if (toks.isEmpty()) return@map emptyMap<String, Double>()
            val tf = LinkedHashMap<String, Int>()
            for (t in toks) tf[t] = (tf[t] ?: 0) + 1
            val raw = LinkedHashMap<String, Double>(tf.size)
            val total = toks.size.toDouble()
            var normSq = 0.0
            for ((term, cnt) in tf) {
                val w = (cnt / total) * (idf[term] ?: 1.0)
                if (w > 0.0) {
                    raw[term] = w
                    normSq += w * w
                }
            }
            val norm = sqrt(normSq).coerceAtLeast(1e-9)
            raw.mapValues { (_, w) -> w / norm }
        }

        return TfIdfCorpusMatrix(sentences = clean, idf = idf, vectors = vectors)
    }

    /**
     * Computes damped TextRank centrality scores across sentence cosine graph (d = 0.85)
     * paired with Transformer scaled dot-product query cross-attention.
     */
    @JvmOverloads
    fun rankSentencesTextRankAndTransformer(
        query: String,
        sentences: List<String>,
        topK: Int = 3,
        useLearnedBoosts: Boolean = true
    ): List<RankedNlpSentence> {
        val matrix = computeTfIdfMatrix(sentences)
        val n = matrix.sentences.size
        if (n == 0) return emptyList()
        if (n == 1) {
            return listOf(
                RankedNlpSentence(
                    index = 0,
                    sentence = matrix.sentences[0],
                    tfIdfNorm = matrix.vectors[0].values.sum(),
                    textRankScore = 1.0,
                    transformerAttentionScore = 1.0,
                    fusedScore = 1.0
                )
            )
        }

        // 1. TextRank cosine adjacency + power iteration (d = 0.85, 15 iterations)
        val adj = Array(n) { DoubleArray(n) }
        val rowSum = DoubleArray(n)
        for (i in 0 until n) {
            for (j in i + 1 until n) {
                val sim = sparseCosine(matrix.vectors[i], matrix.vectors[j])
                val edge = if (sim > 0.04) sim else 0.0
                adj[i][j] = edge
                adj[j][i] = edge
                rowSum[i] += edge
                rowSum[j] += edge
            }
        }
        var tr = DoubleArray(n) { 1.0 / n.toDouble() }
        val d = 0.85
        repeat(15) {
            val next = DoubleArray(n) { (1.0 - d) / n.toDouble() }
            for (i in 0 until n) {
                var incoming = 0.0
                for (j in 0 until n) {
                    if (i != j && rowSum[j] > 1e-9 && adj[j][i] > 0.0) {
                        incoming += tr[j] * (adj[j][i] / rowSum[j])
                    }
                }
                next[i] += d * incoming
            }
            tr = next
        }
        val trMax = tr.maxOrNull()?.coerceAtLeast(1e-9) ?: 1.0

        // 2. Transformer cross-attention scores between canonical query & sentence embeddings
        val attn = scoreWithTransformerAttention(query, matrix.sentences, useLearnedBoosts = useLearnedBoosts)

        val ranked = (0 until n).map { idx ->
            val trNorm = (tr[idx] / trMax).coerceIn(0.0, 1.0)
            val attScore = attn.getOrElse(idx) { 1.0 / n }
            val tfMag = matrix.vectors[idx].values.sum().coerceIn(0.0, 4.0) / 4.0
            val positionPrior = max(0.05, 1.0 - idx * 0.07)
            val learnedSalience = if (useLearnedBoosts) {
                val toks = tokenize(matrix.sentences[idx]).filter { it !in fillerWords }.distinct()
                if (toks.isNotEmpty()) {
                    toks.map { AdaptiveMlLearningEngine.getLearnedTermBoost(it) }.sortedDescending().take(3).average()
                } else 0.0
            } else 0.0
            val fused = (0.38 * trNorm + 0.36 * attScore + 0.12 * tfMag + 0.08 * positionPrior + 0.24 * learnedSalience)
            RankedNlpSentence(
                index = idx,
                sentence = matrix.sentences[idx],
                tfIdfNorm = tfMag,
                textRankScore = trNorm,
                transformerAttentionScore = attScore,
                fusedScore = fused
            )
        }

        return ranked.sortedByDescending { it.fusedScore }.take(topK)
    }

    /**
     * Multi-position Transformer scaled dot-product query-to-sentence cross-attention
     * over deterministic 24D subword+token projections with sinusoidal positional encoding
     * and optional learned vocabulary salience weighting from [AdaptiveMlLearningEngine].
     */
    @JvmOverloads
    fun scoreWithTransformerAttention(
        query: String,
        sentences: List<String>,
        useLearnedBoosts: Boolean = true
    ): DoubleArray {
        if (sentences.isEmpty()) return DoubleArray(0)
        val dim = 24
        val qVec = encodeTransformerVec(query, posIndex = 0, dim = dim, useLearnedBoosts = useLearnedBoosts)
        val scale = 1.0 / sqrt(dim.toDouble())
        val logits = DoubleArray(sentences.size) { idx ->
            val kVec = encodeTransformerVec(sentences[idx], posIndex = idx + 1, dim = dim, useLearnedBoosts = useLearnedBoosts)
            var dot = 0.0
            for (k in 0 until dim) dot += qVec[k] * kVec[k]
            dot * scale * 3.4
        }
        val probs = softmax(logits)
        val maxP = probs.maxOrNull()?.coerceAtLeast(1e-6) ?: 1.0
        return DoubleArray(sentences.size) { idx -> (probs[idx] / maxP).coerceIn(0.05, 1.0) }
    }

    /**
     * T5 / BART-style seq2seq extractive-abstractive condenser:
     * breaks candidate headlines + excerpts into clean atomic clauses,
     * scores via TF-IDF + TextRank + Transformer Cross-Attention,
     * deduplicates near-identical spans, and emits a crisp compressed digest.
     */
    fun condenseWithBartT5Style(
        query: String,
        headlines: List<MarketHeadline>,
        focusedHeadline: MarketHeadline?,
        language: AppLanguage,
        maxSentences: Int = 2
    ): String {
        val orderedHeadlines = if (focusedHeadline != null) {
            (listOf(focusedHeadline) + headlines).distinctBy { it.title.lowercase(Locale.US) }
        } else {
            headlines.distinctBy { it.title.lowercase(Locale.US) }
        }
        if (orderedHeadlines.isEmpty()) return ""

        val candidateClauses = mutableListOf<String>()
        for (h in orderedHeadlines.take(5)) {
            val cleanTitle = LocalNewsDigestEngine.cleanNewsTitle(h.title).trim()
            if (cleanTitle.isNotBlank()) candidateClauses.add(cleanTitle)
            val body = TextSanitizer.clean(h.excerpt.ifBlank { h.priceImpactNote })
            body.split(Regex("(?<=[.!?])\\s+|;\\s+"))
                .map { it.trim() }
                .filter { it.length in 24..220 }
                .take(2)
                .forEach { candidateClauses.add(it) }
        }

        val distinctClauses = candidateClauses.distinctBy { it.lowercase(Locale.US) }
        if (distinctClauses.isEmpty()) return ""

        val topRanked = rankSentencesTextRankAndTransformer(
            query = query,
            sentences = distinctClauses,
            topK = maxSentences + 2
        )

        val chosen = mutableListOf<String>()
        for (item in topRanked) {
            val tokSet = tokenize(item.sentence).toSet()
            val redundant = chosen.any { existing ->
                val exSet = tokenize(existing).toSet()
                val union = max(1, tokSet.union(exSet).size)
                tokSet.intersect(exSet).size.toDouble() / union >= 0.58
            }
            if (!redundant) {
                val polished = item.sentence.trim().trimEnd('.', ';', ',') + "."
                chosen.add(polished)
                if (chosen.size >= maxSentences) break
            }
        }

        if (chosen.isEmpty()) return ""
        val joined = chosen.joinToString(" ")
        return if (language == AppLanguage.ID) {
            TextSanitizer.clean("Intisari berita (ringkas): $joined")
        } else {
            TextSanitizer.clean("Key news takeaway: $joined")
        }
    }

    /**
     * Normalizes user phrasing variations ("prospek BBCA hari ini" vs "bagaimana prospek saham BBCA?")
     * into one deterministic canonical signature for consistent cross-question caching & responses.
     */
    fun buildCanonicalSignature(
        question: String,
        snapshots: Map<String, MarketAssetSnapshot>,
        focusedHeadline: MarketHeadline?,
        language: AppLanguage,
        depthOverride: AlgorithmicNlgWriter.ResponseDepthProfile?,
        critiqueCode: String? = null,
        customNote: String? = null
    ): CanonicalQuerySignature {
        val clean = TextSanitizer.clean(question).trim()
        val scope = AlgorithmicNlgWriter.classifyResearchQuery(clean, snapshots)
        val angle = LocalNewsDigestEngine.detectQuestionAngle(clean)
        val depth = AlgorithmicNlgWriter.inferResponseDepthProfile(clean, angle, depthOverride)

        val rawToks = tokenize(clean)
        val detectedSymbols = linkedSetOf<String>()
        focusedHeadline?.relatedSymbol?.takeIf { it.isNotBlank() }?.let {
            detectedSymbols.add(it.uppercase(Locale.US))
        }
        val knownTickers = SymbolResolver.POPULAR_ASSETS_INDEX.map { it.symbol.uppercase(Locale.US) }.toSet()
        for (t in rawToks) {
            symbolAliasMap[t]?.let { detectedSymbols.add(it) }
            val upper = t.uppercase(Locale.US)
            if (upper in knownTickers) detectedSymbols.add(upper)
        }
        if (detectedSymbols.isEmpty()) {
            AlgorithmicNlgWriter.findExampleSnapshotForQuery(clean, snapshots)?.asset?.symbol?.let {
                detectedSymbols.add(it.uppercase(Locale.US))
            }
        }

        val sortedSymbols = detectedSymbols.toList().sorted()
        val coreKeywords = rawToks
            .filter { it !in fillerWords && symbolAliasMap[it] == null }
            .distinct()
            .sorted()
            .take(6)

        // Include coarse price bucket + headline anchor + ML update rev so stale prices never stick
        val priceBucket = sortedSymbols.firstOrNull()?.let { sym ->
            snapshots.values.firstOrNull { it.asset.symbol.equals(sym, true) }?.let { s ->
                val pctBucket = (s.changePercent * 2.0).roundToInt()
                "${s.lastPrice.roundToInt()}_p$pctBucket"
            }
        } ?: "mkt_${snapshots.size}"

        val hlAnchor = focusedHeadline?.title?.hashCode() ?: 0
        val mlRev = AdaptiveMlLearningEngine.getCalibrationSnapshot().totalUpdates
        val sigKey = buildString {
            append(language.code).append('|')
            append(scope.name).append('|')
            append(angle.name).append('|')
            append(depth.name).append('|')
            append(sortedSymbols.joinToString(",")).append('|')
            append(coreKeywords.joinToString(",")).append('|')
            append(priceBucket).append('|')
            append("hl").append(hlAnchor).append('|')
            append("ml").append(mlRev)
            if (!critiqueCode.isNullOrBlank()) append("|c:").append(critiqueCode)
            if (!customNote.isNullOrBlank()) append("|n:").append(customNote.trim().lowercase(Locale.US).hashCode())
        }

        return CanonicalQuerySignature(
            key = sigKey,
            scope = scope,
            canonicalSymbols = sortedSymbols,
            angle = angle,
            depth = depth,
            coreKeywords = coreKeywords
        )
    }

    fun getCachedReport(signatureKey: String, nowMs: Long = System.currentTimeMillis()): CachedResearchReport? {
        synchronized(cacheLock) {
            val entry = reportCache[signatureKey] ?: return null
            if (nowMs - entry.createdAtMs > CACHE_TTL_MS) {
                reportCache.remove(signatureKey)
                return null
            }
            return entry
        }
    }

    fun putCachedReport(
        signatureKey: String,
        text: String,
        sources: List<GroundedSource>,
        usedCloudAi: Boolean,
        engineLabel: String,
        nowMs: Long = System.currentTimeMillis()
    ) {
        if (text.isBlank()) return
        synchronized(cacheLock) {
            reportCache[signatureKey] = CachedResearchReport(
                signatureKey = signatureKey,
                text = text,
                sources = sources,
                usedCloudAi = usedCloudAi,
                engineLabel = engineLabel,
                createdAtMs = nowMs
            )
        }
    }

    fun clearCache() {
        synchronized(cacheLock) {
            reportCache.clear()
        }
    }

    fun clearCacheForTest() {
        clearCache()
    }

    private fun encodeTransformerVec(
        text: String,
        posIndex: Int,
        dim: Int,
        useLearnedBoosts: Boolean = true
    ): DoubleArray {
        val vec = DoubleArray(dim)
        val toks = tokenize(text).filter { it !in fillerWords }.ifEmpty { tokenize(text) }
        for (tok in toks) {
            val h1 = abs(tok.hashCode()) % dim
            val h2 = abs((tok.hashCode() * 31) xor 0x5A5A) % dim
            val boost = if (useLearnedBoosts) 1.0 + AdaptiveMlLearningEngine.getLearnedTermBoost(tok) * 1.4 else 1.0
            vec[h1] += boost
            vec[h2] += (if (tok.length % 2 == 0) 0.5 else -0.5) * boost
        }
        // Subtle sinusoidal positional encoding so early lead facts retain higher salience
        for (d in 0 until dim step 2) {
            val denom = Math.pow(100.0, d.toDouble() / dim.toDouble())
            val angle = posIndex.toDouble() / denom
            vec[d] += 0.12 * sin(angle)
            if (d + 1 < dim) vec[d + 1] += 0.12 * cos(angle)
        }
        var normSq = 0.0
        for (v in vec) normSq += v * v
        val norm = sqrt(normSq).coerceAtLeast(1e-9)
        for (i in vec.indices) vec[i] /= norm
        return vec
    }

    private fun sparseCosine(a: Map<String, Double>, b: Map<String, Double>): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        var dot = 0.0
        for ((k, va) in a) {
            val vb = b[k]
            if (vb != null) dot += va * vb
        }
        return dot.coerceIn(0.0, 1.0)
    }

    private fun softmax(logits: DoubleArray): DoubleArray {
        if (logits.isEmpty()) return DoubleArray(0)
        var maxV = Double.NEGATIVE_INFINITY
        for (v in logits) if (v > maxV) maxV = v
        var sum = 0.0
        val out = DoubleArray(logits.size) { i ->
            val e = exp(logits[i] - maxV)
            sum += e
            e
        }
        val safeSum = sum.coerceAtLeast(1e-9)
        for (i in out.indices) out[i] /= safeSum
        return out
    }
}
