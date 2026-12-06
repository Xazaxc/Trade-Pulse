package com.example.domain

import com.example.data.MarketAssetSnapshot
import com.example.data.MarketHeadline
import com.example.data.NewsSentiment
import com.example.data.NewsTopic
import com.example.data.SymbolResolver
import com.example.util.AppLanguage
import java.util.Locale
import kotlin.math.abs

data class LiveResearchTopic(
    val id: String,
    val topic: NewsTopic,
    val title: String,
    val catalystSnippet: String,
    val algoSignalBadge: String,
    val isBullishSignal: Boolean?,
    val aiPrompt: String,
    val headlineSource: String = ""
)

data class LiveResearchOverview(
    val fearAndGreed: FearAndGreedResult,
    val advancingCount: Int,
    val trackedAssetCount: Int,
    val headlineCount: Int,
    val topGainerSymbol: String?,
    val topGainerPct: Double?,
    val topLoserSymbol: String?,
    val topLoserPct: Double?,
    val topics: List<LiveResearchTopic>
)

/**
 * Deterministic Live Research Topic & Quantitative Context Engine.
 * Synthesizes real-time market snapshots, Fear & Greed sub-scores, breadth,
 * cross-asset safe-haven/risk flows, and live news headlines into grounded AI-ready topics.
 */
object ResearchTopicEngine {

    fun buildLiveResearchOverview(
        snapshots: Map<String, MarketAssetSnapshot>,
        headlines: List<MarketHeadline>,
        usdToIdrRate: Double,
        strategyMode: StrategyMode,
        language: AppLanguage
    ): LiveResearchOverview {
        val isId = language == AppLanguage.ID
        val validSnaps = snapshots.values.filter { it.lastPrice > 0.0 && it.changePercent.isFinite() }
        val fearAndGreed = TechnicalEngine.computeFearAndGreedIndex(
            snapshots = snapshots,
            headlines = headlines,
            aiScore = null,
            isOfflineCached = false
        )

        val advancingCount = validSnaps.count { it.changePercent > 0.05 }
        val sortedByGain = validSnaps.sortedByDescending { it.changePercent }
        val topGainer = sortedByGain.firstOrNull()
        val topLoser = sortedByGain.lastOrNull()
        val topMomentum = validSnaps.maxByOrNull { abs(it.changePercent) }

        val spx = findSnap(snapshots, "SPX")
        val ndx = findSnap(snapshots, "NDX")
        val ihsg = findSnap(snapshots, "IHSG")
        val gold = findSnap(snapshots, "XAUUSD")
        val btc = findSnap(snapshots, "BTC")
        val nvda = findSnap(snapshots, "NVDA")

        val modeText = if (isId) {
            if (strategyMode == StrategyMode.TRADING) "Trading Jangka Pendek" else "Investasi Jangka Panjang"
        } else {
            if (strategyMode == StrategyMode.TRADING) "Short-Term Trading" else "Long-Term Investing"
        }

        val leadHeadlineShort = headlines.firstOrNull()?.title?.trim()?.take(90)

        val topics = mutableListOf<LiveResearchTopic>()

        // 1. Live Macro & Market Regime Topic (Fear & Greed + Breadth + Index Pulse + Today's Top News)
        val marketNews = headlines.firstOrNull { it.topic == NewsTopic.MARKET_ANALYSIS } ?: headlines.firstOrNull()
        val fgLabel = if (isId) fearAndGreed.zone.labelId else fearAndGreed.zone.labelEn
        val breadthPct = fearAndGreed.breadthScore
        val indexPulseParts = listOfNotNull(
            spx?.let { "S&P 500 ${fmtPct(it.changePercent)}" },
            ihsg?.let { "IHSG ${fmtPct(it.changePercent)}" },
            ndx?.let { "Nasdaq ${fmtPct(it.changePercent)}" }
        ).joinToString(" • ").ifBlank {
            if (isId) "${validSnaps.size} aset aktif terpantau" else "${validSnaps.size} live assets tracked"
        }
        val marketTitle = if (isId) {
            "Rezim Pasar: $fgLabel (${fearAndGreed.score}/100) & Arah Indeks"
        } else {
            "Market Regime: $fgLabel (${fearAndGreed.score}/100) & Index Pulse"
        }
        val marketSnippet = if (marketNews != null) {
            if (isId) {
                "Berdasarkan berita hari ini: ${marketNews.title}"
            } else {
                "Based on today's news: ${marketNews.title}"
            }
        } else {
            if (isId) "Berdasarkan berita hari ini • $indexPulseParts" else "Based on today's news • $indexPulseParts"
        }
        val marketBadge = "Breadth $breadthPct% • Momentum ${fearAndGreed.momentumScore}"
        val marketFocusHeadline = marketNews?.title?.take(85) ?: leadHeadlineShort
        val marketPrompt = if (isId) {
            val newsPart = marketFocusHeadline?.let { " & berita \"$it\"" } ?: ""
            "Ringkas kondisi pasar hari ini ($indexPulseParts, Fear & Greed ${fearAndGreed.score}/100$newsPart) beserta strategi $modeText."
        } else {
            val newsPart = marketFocusHeadline?.let { " & headline \"$it\"" } ?: ""
            "Summarize today's market regime ($indexPulseParts, Fear & Greed ${fearAndGreed.score}/100$newsPart) and $modeText positioning."
        }
        topics.add(
            LiveResearchTopic(
                id = "live_regime",
                topic = NewsTopic.MARKET_ANALYSIS,
                title = marketTitle,
                catalystSnippet = marketSnippet,
                algoSignalBadge = marketBadge,
                isBullishSignal = fearAndGreed.score >= 52,
                aiPrompt = marketPrompt,
                headlineSource = ""
            )
        )

        // 2. Tech Trends & Strongest Quantitative Mover
        val techNews = headlines.firstOrNull { it.topic == NewsTopic.TECH_TRENDS }
        val techLeader = nvda?.takeIf { abs(it.changePercent) >= 0.4 }
            ?: validSnaps.filter {
                it.asset.symbol in setOf("NVDA", "AAPL", "MSFT", "GOOGL", "META", "TSLA", "AMD", "AVGO")
            }.maxByOrNull { abs(it.changePercent) }
            ?: topMomentum
        val techTitle = when {
            techLeader != null -> if (isId) {
                "Sorotan Tren & Mover: ${techLeader.asset.symbol} (${fmtPct(techLeader.changePercent)})"
            } else {
                "Tech & Momentum Mover: ${techLeader.asset.symbol} (${fmtPct(techLeader.changePercent)})"
            }
            techNews != null -> techNews.title
            else -> if (isId) "Tren Sektor Teknologi, AI & Semikonduktor Hari Ini" else "AI, Semiconductors & Big Tech Trends Today"
        }
        val techSnippet = when {
            techNews != null -> if (isId) {
                "Berdasarkan berita hari ini: ${techNews.title}"
            } else {
                "Based on today's news: ${techNews.title}"
            }
            techLeader != null -> if (isId) {
                "Berdasarkan berita hari ini • ${techLeader.asset.displayName}: ${fmtPrice(techLeader.lastPrice)} (${fmtPct(techLeader.changePercent)})"
            } else {
                "Based on today's news • ${techLeader.asset.displayName}: ${fmtPrice(techLeader.lastPrice)} (${fmtPct(techLeader.changePercent)})"
            }
            else -> if (isId) "Berdasarkan berita hari ini di sektor teknologi dan AI" else "Based on today's news across tech and AI"
        }
        val techUp = (techLeader?.changePercent ?: 0.0) >= 0.0
        val techBadge = when {
            techLeader == null -> if (isId) "Tren Teknologi" else "Tech Trends"
            techLeader.changePercent >= 1.5 -> if (isId) "Breakout +${fmtPct(techLeader.changePercent).removePrefix("+")}" else "Momentum Breakout"
            techLeader.changePercent <= -1.5 -> if (isId) "Volatilitas Turun" else "Pullback Watch"
            techUp -> if (isId) "Akumulasi Positif" else "Positive Drift"
            else -> if (isId) "Konsolidasi" else "Consolidating"
        }
        val techSym = techLeader?.asset?.symbol ?: "NVDA"
        val techHeadlineShort = techNews?.title?.take(85)
        val techPrompt = if (isId) {
            val hNote = techHeadlineShort?.let { " terkait isu \"$it\"" } ?: ""
            "Ringkas analisis saham $techSym${techLeader?.let { " (${fmtPrice(it.lastPrice)}, ${fmtPct(it.changePercent)})" } ?: ""}$hNote untuk $modeText."
        } else {
            val hNote = techHeadlineShort?.let { " around \"$it\"" } ?: ""
            "Summarize $techSym${techLeader?.let { " (${fmtPrice(it.lastPrice)}, ${fmtPct(it.changePercent)})" } ?: ""}$hNote for $modeText."
        }
        topics.add(
            LiveResearchTopic(
                id = "live_tech_mover",
                topic = NewsTopic.TECH_TRENDS,
                title = techTitle,
                catalystSnippet = techSnippet,
                algoSignalBadge = techBadge,
                isBullishSignal = if (techLeader != null) techUp else null,
                aiPrompt = techPrompt,
                headlineSource = ""
            )
        )

        // 3. Global Economics, Central Banks & USD/IDR Currency Pulse
        val econNews = headlines.firstOrNull { it.topic == NewsTopic.GLOBAL_ECONOMICS }
        val idrFormatted = String.format(Locale.US, "Rp %,.0f", usdToIdrRate)
        val econTitle = econNews?.title?.takeIf { it.isNotBlank() } ?: if (isId) {
            "Ekonomi Global, Suku Bunga & Kurs USD/IDR ($idrFormatted)"
        } else {
            "Global Economics, Rates & USD/IDR Pulse ($idrFormatted)"
        }
        val econSnippet = if (isId) {
            "Berdasarkan berita hari ini • Kurs live $idrFormatted • Risk Appetite ${fearAndGreed.riskAppetiteScore}/100"
        } else {
            "Based on today's news • Live USD/IDR $idrFormatted • Risk Appetite ${fearAndGreed.riskAppetiteScore}/100"
        }
        val econSignalBullish = when {
            econNews?.sentiment == NewsSentiment.BULLISH -> true
            econNews?.sentiment == NewsSentiment.BEARISH -> false
            else -> fearAndGreed.riskAppetiteScore >= 50
        }
        val econBadge = when (econNews?.sentiment) {
            NewsSentiment.BULLISH -> if (isId) "Makro Mendukung" else "Macro Supportive"
            NewsSentiment.BEARISH -> if (isId) "Waspada Makro" else "Macro Caution"
            else -> if (isId) "USD/IDR $idrFormatted" else "FX Watch"
        }
        val econNewsShort = econNews?.title?.take(85)
        val econPrompt = if (isId) {
            val hNote = econNewsShort?.let { " & berita \"$it\"" } ?: ""
            "Ringkas dampak kurs USD/IDR ($idrFormatted)$hNote terhadap IHSG, perbankan (BBCA/BBRI), dan suku bunga."
        } else {
            val hNote = econNewsShort?.let { " & \"$it\"" } ?: ""
            "Summarize how live USD/IDR ($idrFormatted)$hNote impacts global equities, rates, and emerging markets."
        }
        topics.add(
            LiveResearchTopic(
                id = "live_global_econ",
                topic = NewsTopic.GLOBAL_ECONOMICS,
                title = econTitle,
                catalystSnippet = econSnippet,
                algoSignalBadge = econBadge,
                isBullishSignal = econSignalBullish,
                aiPrompt = econPrompt,
                headlineSource = ""
            )
        )

        // 4. Cross-Asset Rotation: Gold (Safe Haven) vs Bitcoin (Risk Liquidity)
        val goldNews = headlines.firstOrNull {
            it.topic == NewsTopic.COMMODITIES_GOLD || it.topic == NewsTopic.CRYPTO_DIGITAL
        }
        val goldPct = gold?.changePercent ?: 0.0
        val btcPct = btc?.changePercent ?: 0.0
        val isSafeHavenRotation = goldPct > 0.25 && (spx?.changePercent ?: 0.0) <= 0.1
        val rotationBadge = when {
            isSafeHavenRotation -> if (isId) "Rotasi Safe-Haven" else "Safe-Haven Bid"
            btcPct >= 1.5 && goldPct >= 0.0 -> if (isId) "Likuiditas Risk-On" else "Risk-On Flow"
            goldPct < -0.5 && btcPct < -0.5 -> if (isId) "Tekanan Likuiditas" else "Liquidity Pullback"
            else -> if (isId) "Korelasi Lintas Aset" else "Cross-Asset Flow"
        }
        val crossTitle = if (isId) {
            "Emas Dunia (${gold?.let { fmtPct(it.changePercent) } ?: "Live"}) vs Bitcoin (${btc?.let { fmtPct(it.changePercent) } ?: "Live"})"
        } else {
            "Global Gold (${gold?.let { fmtPct(it.changePercent) } ?: "Live"}) vs Bitcoin (${btc?.let { fmtPct(it.changePercent) } ?: "Live"})"
        }
        val crossSnippet = if (goldNews != null) {
            if (isId) {
                "Berdasarkan berita hari ini: ${goldNews.title}"
            } else {
                "Based on today's news: ${goldNews.title}"
            }
        } else {
            val pairPulse = listOfNotNull(
                gold?.let { "XAU/USD ${fmtPrice(it.lastPrice)}" },
                btc?.let { "BTC ${fmtPrice(it.lastPrice)}" }
            ).joinToString(" • ")
            if (pairPulse.isNotBlank()) {
                if (isId) "Berdasarkan berita hari ini • $pairPulse" else "Based on today's news • $pairPulse"
            } else {
                if (isId) "Berdasarkan berita hari ini: arus safe-haven emas dan kripto" else "Based on today's news: safe-haven gold vs digital asset flows"
            }
        }
        val crossPrompt = if (isId) {
            "Bandingkan Emas XAU/USD (${gold?.let { fmtPct(it.changePercent) } ?: "live"}) vs Bitcoin (${btc?.let { fmtPct(it.changePercent) } ?: "live"}) hari ini dan arah rotasi pasar ($rotationBadge)."
        } else {
            "Compare Gold XAU/USD (${gold?.let { fmtPct(it.changePercent) } ?: "live"}) vs Bitcoin (${btc?.let { fmtPct(it.changePercent) } ?: "live"}) today and capital rotation ($rotationBadge)."
        }
        topics.add(
            LiveResearchTopic(
                id = "live_gold_crypto",
                topic = if (abs(btcPct) > abs(goldPct) * 2.0) NewsTopic.CRYPTO_DIGITAL else NewsTopic.COMMODITIES_GOLD,
                title = crossTitle,
                catalystSnippet = crossSnippet,
                algoSignalBadge = rotationBadge,
                isBullishSignal = (goldPct + btcPct) >= 0.0,
                aiPrompt = crossPrompt,
                headlineSource = ""
            )
        )

        return LiveResearchOverview(
            fearAndGreed = fearAndGreed,
            advancingCount = advancingCount,
            trackedAssetCount = validSnaps.size,
            headlineCount = headlines.size,
            topGainerSymbol = topGainer?.asset?.symbol,
            topGainerPct = topGainer?.changePercent,
            topLoserSymbol = topLoser?.asset?.symbol,
            topLoserPct = topLoser?.changePercent,
            topics = topics
        )
    }

    /**
     * Builds rich quantitative + live market context injected into every Gemini Research prompt.
     */
    fun buildQuantitativeAiContext(
        snapshots: Map<String, MarketAssetSnapshot>,
        headlines: List<MarketHeadline>,
        usdToIdrRate: Double,
        strategyMode: StrategyMode,
        language: AppLanguage,
        includeHeadlines: Boolean = true
    ): String {
        val fg = TechnicalEngine.computeFearAndGreedIndex(snapshots, headlines)
        val validSnaps = snapshots.values.filter { it.lastPrice > 0.0 && it.changePercent.isFinite() }
        val advancing = validSnaps.count { it.changePercent > 0.05 }
        val declining = validSnaps.count { it.changePercent < -0.05 }

        val keySymbols = listOf("XAUUSD", "SPX", "NDX", "IHSG", "BTC", "NVDA", "AAPL", "BBCA", "OIL", "USDIDR")
        val benchmarkLines = keySymbols.mapNotNull { sym ->
            val asset = SymbolResolver.POPULAR_ASSETS_INDEX.firstOrNull { it.symbol == sym } ?: return@mapNotNull null
            val snap = snapshots[asset.tvSymbol] ?: return@mapNotNull null
            "• ${asset.symbol}: ${fmtPrice(snap.lastPrice)} (${fmtPct(snap.changePercent)})"
        }

        val sorted = validSnaps.sortedByDescending { it.changePercent }
        val gainers = sorted.take(3).joinToString(", ") { "${it.asset.symbol} ${fmtPct(it.changePercent)}" }
        val losers = sorted.takeLast(3).reversed().joinToString(", ") { "${it.asset.symbol} ${fmtPct(it.changePercent)}" }

        val isId = language == AppLanguage.ID
        val topNewsLines = if (includeHeadlines) {
            headlines
                .map { it.title.trim() }
                .filter { it.isNotBlank() }
                .distinctBy { it.lowercase() }
                .take(4)
                .mapIndexed { idx, title ->
                    if (isId) "• Berita #${idx + 1}: $title" else "• News #${idx + 1}: $title"
                }
        } else {
            emptyList()
        }

        val regimeLabel = if (isId) fg.zone.labelId else fg.zone.labelEn
        val headerLines = if (isId) {
            listOfNotNull(
                "• Indikator Fear & Greed Algoritmik: ${fg.score}/100 ($regimeLabel) | Momentum=${fg.momentumScore}, Breadth=${fg.breadthScore}, RiskAppetite=${fg.riskAppetiteScore} ($advancing naik / $declining turun)",
                "• Mode Strategi Aktif: ${strategyMode.name} | Kurs USD/IDR: Rp ${String.format(Locale.US, "%.0f", usdToIdrRate)}",
                if (gainers.isNotBlank()) "• Top Gainers Live: $gainers" else null,
                if (losers.isNotBlank()) "• Top Losers Live: $losers" else null
            )
        } else {
            listOfNotNull(
                "• Algorithmic Fear & Greed Index: ${fg.score}/100 ($regimeLabel) | Momentum=${fg.momentumScore}, Breadth=${fg.breadthScore}, RiskAppetite=${fg.riskAppetiteScore} ($advancing advancing / $declining declining)",
                "• Active Strategy Mode: ${strategyMode.name} | Live USD/IDR: IDR ${String.format(Locale.US, "%.0f", usdToIdrRate)}",
                if (gainers.isNotBlank()) "• Live Top Gainers: $gainers" else null,
                if (losers.isNotBlank()) "• Live Top Losers: $losers" else null
            )
        }

        return (headerLines + benchmarkLines + topNewsLines).joinToString("\n")
    }

    private fun findSnap(snapshots: Map<String, MarketAssetSnapshot>, symbol: String): MarketAssetSnapshot? {
        val asset = SymbolResolver.POPULAR_ASSETS_INDEX.firstOrNull { it.symbol == symbol }
        return if (asset != null) {
            snapshots[asset.tvSymbol] ?: snapshots.values.firstOrNull { it.asset.symbol.equals(symbol, ignoreCase = true) }
        } else {
            snapshots.values.firstOrNull { it.asset.symbol.equals(symbol, ignoreCase = true) }
        }
    }

    private fun fmtPct(pct: Double): String {
        val sign = if (pct >= 0.0) "+" else ""
        return "$sign${String.format(Locale.US, "%.2f", pct)}%"
    }

    private fun fmtPrice(price: Double): String {
        return when {
            price >= 1000.0 -> String.format(Locale.US, "%,.2f", price)
            price >= 0.10 -> String.format(Locale.US, "%.2f", price)
            price >= 0.01 -> String.format(Locale.US, "%.3f", price)
            price >= 0.001 -> String.format(Locale.US, "%.4f", price)
            else -> String.format(Locale.US, "%.6f", price)
        }
    }
}
