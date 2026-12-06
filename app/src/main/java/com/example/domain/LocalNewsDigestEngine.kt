package com.example.domain

import com.example.data.MarketHeadline
import com.example.data.NewsSentiment
import com.example.util.TextSanitizer
import java.util.Locale

enum class NewsEventType {
    EARNINGS_PROFIT,
    DIVIDEND_CORP_ACTION,
    MONETARY_POLICY_RATES,
    CURRENCY_FX,
    GEOPOLITICS_COMMODITY,
    FLOW_RATING,
    PRICE_RALLY,
    PRICE_DROP,
    GENERAL
}

enum class QuestionAngle {
    LIVE_PRICE_CHECK,
    NEWS_AND_REASON,
    BUY_SELL_DECISION,
    OUTLOOK_FORECAST,
    COMPARISON,
    GENERAL_OVERVIEW
}

data class NewsArticleDigest(
    val headline: MarketHeadline,
    val cleanTitle: String,
    val extraDetail: String,
    val eventType: NewsEventType,
    val effectiveSentiment: NewsSentiment,
    val keyNumbers: List<String>,
    val timeLabel: String
)

/**
 * Deterministic news-reading & question-angle engine for the Local Model (Non-AI Cloud).
 * Actually parses headline titles, article excerpts, numeric figures, event themes, and
 * directional sentiment so local responses never recycle one generic template sentence.
 */
object LocalNewsDigestEngine {

    private val PUBLISHER_SUFFIX_REGEX = Regex(
        """\s+[-–—|]\s+[A-Za-z0-9.&'\s]{2,42}$"""
    )

    private val NUMBER_FACT_REGEX = Regex(
        """(?:Rp\s?\d[\d.,]*|\$\s?\d[\d.,]*|[+-]?\d+(?:[.,]\d+)?\s?%|\d+(?:[.,]\d+)?\s?(?:bps|triliun|miliar|billion|million))""",
        RegexOption.IGNORE_CASE
    )

    private val CAUSAL_HINTS = listOf(
        "karena", "dipicu", "didorong", "akibat", "setelah", "usai", "seiring", "menyusul", "di tengah",
        "tertekan", "menguat", "melemah", "naik", "turun", "tumbuh", "melambat", "mencapai", "tembus",
        "because", "driven by", "amid", "after", "following", "as ", "due to", "surged", "dropped",
        "fell", "rose", "gained", "jumped", "slipped", "reached", "reported", "forecast"
    )

    fun detectQuestionAngle(question: String): QuestionAngle {
        val q = TextSanitizer.clean(question).lowercase(Locale.US)
        val hasCompare = listOf(
            " vs ", " versus ", "bandingkan", "perbandingan", "dibanding", "mana lebih",
            "pilih mana", "compare", "better than", " or "
        ).any { q.contains(it) } ||
            (q.contains(" atau ") && (q.contains("bagus") || q.contains("pilih") || q.contains("lebih")))
        if (hasCompare) return QuestionAngle.COMPARISON

        val hasBuySell = listOf(
            "boleh beli", "layak beli", "bagus beli", "beli sekarang", "waktunya beli", "waktu beli",
            "entry", "masuk sekarang", "jual", "hold", "cut loss", "cicil", "dca", "serok",
            "should i buy", "worth buying", "buy now", "sell now", "good buy", "good entry"
        ).any { q.contains(it) }
        if (hasBuySell) return QuestionAngle.BUY_SELL_DECISION

        val hasWhyOrNews = listOf(
            "kenapa", "mengapa", "penyebab", "alasan", "faktor", "katalis", "sentimen",
            "berita", "kabar", "isu ", "update berita", "ada apa", "apa yang terjadi",
            "why ", "reason", "catalyst", "news", "headline", "what happened", "driving"
        ).any { q.contains(it) }
        if (hasWhyOrNews) return QuestionAngle.NEWS_AND_REASON

        val hasPriceCheck = listOf(
            "berapa", "harga sekarang", "harga saat ini", "kurs sekarang", "kurs saat ini",
            "posisi sekarang", "nilai tukar sekarang", "rate now", "current price",
            "how much", "what is the price", "current rate", "today's rate", "kurs hari ini"
        ).any { q.contains(it) }
        if (hasPriceCheck) return QuestionAngle.LIVE_PRICE_CHECK

        val hasOutlook = listOf(
            "prospek", "prediksi", "arah ", "ke depan", "kedepan", "besok", "minggu depan",
            "bulan depan", "target harga", "potensi", "peluang", "bakal naik", "bakal turun",
            "outlook", "forecast", "prediction", "next week", "target", "will it"
        ).any { q.contains(it) }
        if (hasOutlook) return QuestionAngle.OUTLOOK_FORECAST

        return QuestionAngle.GENERAL_OVERVIEW
    }

    fun analyzeHeadlines(headlines: List<MarketHeadline>): List<NewsArticleDigest> {
        return headlines
            .filter { it.title.isNotBlank() }
            .distinctBy { cleanNewsTitle(it.title).lowercase(Locale.US) }
            .map { analyzeHeadline(it) }
    }

    fun analyzeHeadline(headline: MarketHeadline): NewsArticleDigest {
        val cleanTitle = cleanNewsTitle(headline.title)
        val extraDetail = extractDistinctExcerptDetail(cleanTitle, headline.excerpt)
        val combinedLower = "$cleanTitle $extraDetail ${headline.priceImpactNote}".lowercase(Locale.US)
        val eventType = classifyNewsEvent(combinedLower)
        val sentiment = refineSentiment(headline.sentiment, combinedLower, eventType)
        val numbers = NUMBER_FACT_REGEX.findAll("$cleanTitle $extraDetail")
            .map { it.value.trim() }
            .distinct()
            .take(3)
            .toList()
        return NewsArticleDigest(
            headline = headline,
            cleanTitle = cleanTitle,
            extraDetail = extraDetail,
            eventType = eventType,
            effectiveSentiment = sentiment,
            keyNumbers = numbers,
            timeLabel = TextSanitizer.clean(headline.publishedTimeLabel).trim()
        )
    }

    fun cleanNewsTitle(raw: String): String {
        val cleaned = TextSanitizer.clean(raw).trim()
        val stripped = PUBLISHER_SUFFIX_REGEX.replace(cleaned, "").trim()
        return if (stripped.length >= 14) stripped else cleaned
    }

    private fun extractDistinctExcerptDetail(cleanTitle: String, rawExcerpt: String): String {
        val cleaned = TextSanitizer.clean(rawExcerpt)
            .replace(Regex("""\s+"""), " ")
            .trim()
        if (cleaned.length < 24) return ""

        // Remove repeated headline prefix if RSS pasted title at the start of description
        val withoutTitlePrefix = if (cleaned.lowercase(Locale.US).startsWith(cleanTitle.lowercase(Locale.US))) {
            cleaned.drop(cleanTitle.length).trimStart(' ', '-', ':', '.', '|', '–', '—')
        } else {
            cleaned
        }
        if (withoutTitlePrefix.length < 20) return ""

        val titleTokens = VectorMath.tokenize(cleanTitle).toSet()
        val candidates = withoutTitlePrefix
            .split(Regex("""(?<=[.!?])\s+"""))
            .map { it.trim() }
            .filter { it.length >= 18 }
            .ifEmpty { listOf(withoutTitlePrefix) }

        val bestSentence = candidates.maxByOrNull { sent ->
            val sentTokens = VectorMath.tokenize(sent)
            if (sentTokens.isEmpty()) return@maxByOrNull -100.0
            val overlapRatio = sentTokens.count { it in titleTokens }.toDouble() / sentTokens.size
            if (overlapRatio > 0.72) return@maxByOrNull -50.0
            var score = (1.0 - overlapRatio) * 30.0
            if (NUMBER_FACT_REGEX.containsMatchIn(sent)) score += 24.0
            val low = sent.lowercase(Locale.US)
            if (CAUSAL_HINTS.any { low.contains(it) }) score += 18.0
            if (sent.length in 45..175) score += 10.0
            score
        } ?: return ""

        val bestTokens = VectorMath.tokenize(bestSentence)
        if (bestTokens.isEmpty()) return ""
        val finalOverlap = bestTokens.count { it in titleTokens }.toDouble() / bestTokens.size
        if (finalOverlap > 0.72) return ""

        return trimToSentenceCap(bestSentence, 168)
    }

    private fun trimToSentenceCap(text: String, maxChars: Int): String {
        val clean = text.trim()
        if (clean.length <= maxChars) return clean.trimEnd(',', ';', ':')
        val cut = clean.take(maxChars)
        val lastSpace = cut.lastIndexOf(' ')
        return (if (lastSpace > 40) cut.take(lastSpace) else cut).trimEnd(',', ';', ':', '.') + "."
    }

    private fun classifyNewsEvent(textLower: String): NewsEventType {
        return when {
            containsAny(textLower, "kurs", "rupiah", "usdidr", "usd/idr", "dolar", "dollar", "valas", "forex", "nilai tukar", "dxy", "devisa") ->
                NewsEventType.CURRENCY_FX
            containsAny(textLower, "the fed", "fomc", "powell", "suku bunga", "bi rate", "bank indonesia", "inflasi", "inflation", "cpi", "pce", "interest rate", "treasury", "yield", "obligasi") ->
                NewsEventType.MONETARY_POLICY_RATES
            containsAny(textLower, "laba", "profit", "pendapatan", "revenue", "earnings", "kuartal", "quarter", "eps", "margin", "kinerja keuangan", "penjualan", "sales") ->
                NewsEventType.EARNINGS_PROFIT
            containsAny(textLower, "dividen", "dividend", "buyback", "stock split", "rights issue", "akuisisi", "merger", "ekspansi", "capex", "investasi baru", "ipo") ->
                NewsEventType.DIVIDEND_CORP_ACTION
            containsAny(textLower, "net buy", "net sell", "asing", "foreign flow", "inflow", "outflow", "etf", "target harga", "rekomendasi", "upgrade", "downgrade", "analyst", "institusi") ->
                NewsEventType.FLOW_RATING
            containsAny(textLower, "opec", "geopolitik", "geopolitical", "konflik", "perang", "tarif", "tariff", "sanksi", "sanction", "pasokan", "supply", "minyak", "crude", "brent", "emas", "gold", "bullion") ->
                NewsEventType.GEOPOLITICS_COMMODITY
            containsAny(textLower, "menguat", "melesat", "melonjak", "rekor", "rally", "rebound", "tembus", "surge", "jump", "soar", "all-time high", "naik") ->
                NewsEventType.PRICE_RALLY
            containsAny(textLower, "melemah", "anjlok", "koreksi", "tertekan", "terseret", "jatuh", "merosot", "slump", "drop", "tumble", "selloff", "plunge", "turun") ->
                NewsEventType.PRICE_DROP
            else -> NewsEventType.GENERAL
        }
    }

    private fun refineSentiment(
        base: NewsSentiment,
        textLower: String,
        eventType: NewsEventType
    ): NewsSentiment {
        if (eventType == NewsEventType.CURRENCY_FX) {
            val rupiahWeak = containsAny(textLower, "rupiah melemah", "rupiah tertekan", "rupiah jatuh", "rupiah anjlok", "dolar menguat", "dolar perkasa", "usd menguat", "rupiah weakens", "dollar strengthens")
            val rupiahStrong = containsAny(textLower, "rupiah menguat", "rupiah perkasa", "rupiah rebound", "dolar melemah", "usd melemah", "rupiah strengthens", "dollar weakens")
            if (rupiahWeak && !rupiahStrong) return NewsSentiment.BEARISH
            if (rupiahStrong && !rupiahWeak) return NewsSentiment.BULLISH
        }
        if (base != NewsSentiment.NEUTRAL) return base

        val posHits = listOf(
            "menguat", "naik", "tumbuh", "melonjak", "melesat", "rebound", "laba naik", "net buy", "surplus",
            "rekor", "optimis", "positif", "bullish", "surge", "gain", "rally", "beat", "upgrade", "growth"
        ).count { textLower.contains(it) }
        val negHits = listOf(
            "melemah", "turun", "anjlok", "koreksi", "tertekan", "jatuh", "rugi", "net sell", "defisit",
            "waspada", "risiko", "negatif", "bearish", "drop", "fall", "slump", "miss", "downgrade", "cut"
        ).count { textLower.contains(it) }
        return when {
            posHits > negHits -> NewsSentiment.BULLISH
            negHits > posHits -> NewsSentiment.BEARISH
            else -> NewsSentiment.NEUTRAL
        }
    }

    fun renderArticleBullet(
        digest: NewsArticleDigest,
        isId: Boolean,
        subjectHint: String? = null
    ): String {
        val timeTag = if (digest.timeLabel.isNotBlank()) " (${digest.timeLabel})" else ""
        val toneLabel = when (digest.effectiveSentiment) {
            NewsSentiment.BULLISH -> if (isId) "sentimen positif" else "positive tone"
            NewsSentiment.BEARISH -> if (isId) "tekanan negatif" else "cautious/negative tone"
            NewsSentiment.NEUTRAL -> if (isId) "nada netral" else "neutral tone"
        }
        val implication = eventImplicationPhrase(digest.eventType, digest.effectiveSentiment, isId, subjectHint)

        return if (digest.extraDetail.isNotBlank()) {
            if (isId) {
                "• ${digest.cleanTitle}$timeTag — ${digest.extraDetail} Intinya ($toneLabel): $implication"
            } else {
                "• ${digest.cleanTitle}$timeTag — ${digest.extraDetail} Takeaway ($toneLabel): $implication"
            }
        } else {
            if (isId) {
                "• ${digest.cleanTitle}$timeTag — $toneLabel; $implication"
            } else {
                "• ${digest.cleanTitle}$timeTag — $toneLabel; $implication"
            }
        }
    }

    fun summarizeNewsConsensus(
        digests: List<NewsArticleDigest>,
        isId: Boolean,
        subject: String
    ): String {
        if (digests.isEmpty()) return ""
        val bull = digests.count { it.effectiveSentiment == NewsSentiment.BULLISH }
        val bear = digests.count { it.effectiveSentiment == NewsSentiment.BEARISH }
        val topThemes = digests.map { themeLabel(it.eventType, isId) }.distinct().take(2).joinToString(if (isId) " dan " else " and ")

        return if (isId) {
            val balanceText = when {
                bull > bear -> "condong positif ($bull berita mendukung vs $bear berhati-hati)"
                bear > bull -> "condong tertekan ($bear berita bernada risiko vs $bull positif)"
                else -> "terbagi seimbang ($bull positif, $bear berhati-hati)"
            }
            "Dari ${digests.size} berita terkait $subject yang dibaca, sorotan utama tertuju pada $topThemes dengan arah sentimen $balanceText."
        } else {
            val balanceText = when {
                bull > bear -> "leaning constructive ($bull supportive vs $bear cautious)"
                bear > bull -> "leaning cautious ($bear risk-heavy vs $bull supportive)"
                else -> "evenly split ($bull positive, $bear cautious)"
            }
            "Across ${digests.size} matched headlines on $subject, coverage focuses on $topThemes with sentiment $balanceText."
        }
    }

    fun themeLabel(type: NewsEventType, isId: Boolean): String = when (type) {
        NewsEventType.EARNINGS_PROFIT -> if (isId) "kinerja laba dan fundamental" else "earnings and fundamentals"
        NewsEventType.DIVIDEND_CORP_ACTION -> if (isId) "dividen dan aksi korporasi" else "dividends and corporate actions"
        NewsEventType.MONETARY_POLICY_RATES -> if (isId) "kebijakan suku bunga dan inflasi" else "rates and inflation policy"
        NewsEventType.CURRENCY_FX -> if (isId) "pergerakan kurs dan nilai tukar" else "currency and FX flows"
        NewsEventType.GEOPOLITICS_COMMODITY -> if (isId) "komoditas global dan geopolitik" else "commodities and geopolitics"
        NewsEventType.FLOW_RATING -> if (isId) "arus dana institusi/asing" else "institutional fund flows"
        NewsEventType.PRICE_RALLY -> if (isId) "momentum kenaikan harga" else "upward price momentum"
        NewsEventType.PRICE_DROP -> if (isId) "tekanan jual dan koreksi" else "pullback and selling pressure"
        NewsEventType.GENERAL -> if (isId) "dinamika pasar terkini" else "current market developments"
    }

    private fun eventImplicationPhrase(
        type: NewsEventType,
        sentiment: NewsSentiment,
        isId: Boolean,
        subjectHint: String?
    ): String {
        val subj = subjectHint?.takeIf { it.isNotBlank() } ?: if (isId) "aset terkait" else "the asset"
        return if (isId) {
            when (type) {
                NewsEventType.CURRENCY_FX -> when (sentiment) {
                    NewsSentiment.BEARISH -> "tekanan penguatan Dolar AS terhadap Rupiah ini berpotensi membuat kurs uji resistance dan memicu kewaspadaan intervensi Bank Indonesia."
                    NewsSentiment.BULLISH -> "penguatan Rupiah ini meredakan tekanan kurs USD/IDR serta membantu sentimen aset domestik."
                    NewsSentiment.NEUTRAL -> "pergerakan kurs masih menunggu katalis lanjutan dari indeks Dolar (DXY) dan arah suku bunga."
                }
                NewsEventType.MONETARY_POLICY_RATES -> when (sentiment) {
                    NewsSentiment.BEARISH -> "ekspektasi suku bunga ketat cenderung menekan selera risiko dan menahan laju kenaikan jangka pendek."
                    NewsSentiment.BULLISH -> "prospek pelonggaran suku bunga atau inflasi yang melandai memberi ruang napas positif bagi valuasi pasar."
                    NewsSentiment.NEUTRAL -> "pelaku pasar masih mencermati sinyal kebijakan bank sentral sebelum mengambil posisi besar."
                }
                NewsEventType.EARNINGS_PROFIT -> when (sentiment) {
                    NewsSentiment.BULLISH -> "pertumbuhan kinerja/laba ini memberi penopang fundamental yang solid bagi $subj."
                    NewsSentiment.BEARISH -> "realisasi kinerja yang lebih lemah memicu penyesuaian ekspektasi valuasi pada $subj."
                    NewsSentiment.NEUTRAL -> "pembaruan laporan keuangan ini menjadi bahan evaluasi pasar terhadap ketahanan margin $subj."
                }
                NewsEventType.DIVIDEND_CORP_ACTION -> when (sentiment) {
                    NewsSentiment.BEARISH -> "aksi korporasi tersebut perlu dicermati dampaknya terhadap dilusi maupun struktur kas $subj."
                    else -> "katalis aksi korporasi/dividen ini menjadi daya tarik bagi investor yang mengincar nilai jangka menengah pada $subj."
                }
                NewsEventType.FLOW_RATING -> when (sentiment) {
                    NewsSentiment.BULLISH -> "dukungan aliran dana institusi atau proyeksi analis memperkuat peluang kelanjutan tren $subj."
                    NewsSentiment.BEARISH -> "keluarnya arus dana atau revisi hati-hati menandakan perlunya menunggu stabilisasi harga di area support."
                    NewsSentiment.NEUTRAL -> "pergeseran posisi investor besar masih berlangsung selektif tanpa dominasi satu arah."
                }
                NewsEventType.GEOPOLITICS_COMMODITY -> when (sentiment) {
                    NewsSentiment.BULLISH -> "ketegangan pasokan atau permintaan aset lindung nilai ikut mengangkat minat pada komoditas terkait."
                    NewsSentiment.BEARISH -> "meredanya ketegangan atau kekhawatiran permintaan global menahan dorongan naik harga komoditas."
                    NewsSentiment.NEUTRAL -> "perkembangan geopolitik dan pasokan global terus dipantau karena dapat memicu lonjakan volatilitas mendadak."
                }
                NewsEventType.PRICE_RALLY ->
                    "dorongan beli aktif sedang berlangsung, namun tetap perlu disiplin agar tidak mengejar harga terlalu jauh dari support."
                NewsEventType.PRICE_DROP ->
                    "tekanan jual/ambil untung masih terasa, sehingga konfirmasi pantulan di area support jauh lebih aman sebelum masuk."
                NewsEventType.GENERAL -> when (sentiment) {
                    NewsSentiment.BULLISH -> "perkembangan ini turut menopang kepercayaan pasar terhadap $subj dalam jangka pendek."
                    NewsSentiment.BEARISH -> "kabar ini menambah kehati-hatian pelaku pasar dan memperbesar risiko fluktuasi pada $subj."
                    NewsSentiment.NEUTRAL -> "kabar ini menjadi konteks tambahan sementara arah utama $subj masih ditentukan pergerakan harga dan volume."
                }
            }
        } else {
            when (type) {
                NewsEventType.CURRENCY_FX -> when (sentiment) {
                    NewsSentiment.BEARISH -> "USD strength against IDR adds pressure toward upper FX resistance and keeps Bank Indonesia intervention in focus."
                    NewsSentiment.BULLISH -> "Rupiah resilience eases USD/IDR upward pressure and supports domestic risk appetite."
                    NewsSentiment.NEUTRAL -> "FX pricing remains range-bound while traders watch DXY and central bank rate differentials."
                }
                NewsEventType.MONETARY_POLICY_RATES -> when (sentiment) {
                    NewsSentiment.BEARISH -> "higher-for-longer rate expectations keep bond yields firm and weigh on risk valuations."
                    NewsSentiment.BULLISH -> "cooling inflation or softer rate expectations provide a constructive tailwind for valuations."
                    NewsSentiment.NEUTRAL -> "markets are awaiting clearer central bank guidance before committing to a directional breakout."
                }
                NewsEventType.EARNINGS_PROFIT -> when (sentiment) {
                    NewsSentiment.BULLISH -> "solid profit/revenue delivery strengthens the fundamental cushion under $subj."
                    NewsSentiment.BEARISH -> "softer earnings or margin pressure invites near-term valuation repricing in $subj."
                    NewsSentiment.NEUTRAL -> "investors are digesting the earnings update to judge margin durability in $subj."
                }
                NewsEventType.DIVIDEND_CORP_ACTION -> when (sentiment) {
                    NewsSentiment.BEARISH -> "the corporate action warrants monitoring for potential dilution or balance-sheet impact on $subj."
                    else -> "this corporate action or dividend catalyst adds medium-term appeal for $subj holders."
                }
                NewsEventType.FLOW_RATING -> when (sentiment) {
                    NewsSentiment.BULLISH -> "institutional inflows or constructive analyst calls back trend continuation in $subj."
                    NewsSentiment.BEARISH -> "outflows or cautious revisions argue for patience until support stabilizes."
                    NewsSentiment.NEUTRAL -> "positioning remains selective with no decisive institutional tilt yet."
                }
                NewsEventType.GEOPOLITICS_COMMODITY -> when (sentiment) {
                    NewsSentiment.BULLISH -> "supply risks or safe-haven demand reinforce buying interest across linked commodities."
                    NewsSentiment.BEARISH -> "easing supply worries or softer global demand caps near-term commodity upside."
                    NewsSentiment.NEUTRAL -> "geopolitical and supply headlines remain key volatility triggers to monitor."
                }
                NewsEventType.PRICE_RALLY ->
                    "active buying momentum is underway, though disciplined entries near support remain safer than chasing spikes."
                NewsEventType.PRICE_DROP ->
                    "selling pressure is still being absorbed, favoring patience until buyers defend key support."
                NewsEventType.GENERAL -> when (sentiment) {
                    NewsSentiment.BULLISH -> "this development lends near-term confidence to $subj."
                    NewsSentiment.BEARISH -> "this headline adds caution and keeps short-term volatility elevated for $subj."
                    NewsSentiment.NEUTRAL -> "this update serves as background context while price structure and volume lead direction."
                }
            }
        }
    }

    private fun containsAny(text: String, vararg terms: String): Boolean =
        terms.any { text.contains(it) }
}
