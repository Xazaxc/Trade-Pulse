package com.example.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

enum class AssetCategory {
    US_STOCK,
    IDX_STOCK,
    INDEX,
    CRYPTO,
    FUTURES,
    FOREX
}

data class ResolvedAsset(
    val symbol: String,
    val tvSymbol: String,
    val dataSymbol: String,
    val binanceSymbol: String? = null,
    val displayName: String,
    val exchange: String,
    val category: AssetCategory,
    val benchmarkSymbol: String,
    val tvLogoId: String? = null
)

object SymbolResolver {
    val POPULAR_ASSETS_INDEX: List<ResolvedAsset> = listOf(
        // Saham AS (NYSE & NASDAQ) — mapped to official TradingView HD SVG logoid
        ResolvedAsset("NVDA", "NASDAQ:NVDA", "NVDA", null, "NVIDIA Corporation", "NASDAQ", AssetCategory.US_STOCK, "FOREXCOM:SPX500", "nvidia"),
        ResolvedAsset("LLY", "NYSE:LLY", "LLY", null, "Eli Lilly and Company", "NYSE", AssetCategory.US_STOCK, "FOREXCOM:SPX500", "eli-lilly"),
        ResolvedAsset("AAPL", "NASDAQ:AAPL", "AAPL", null, "Apple Inc.", "NASDAQ", AssetCategory.US_STOCK, "FOREXCOM:SPX500", "apple"),
        ResolvedAsset("MSFT", "NASDAQ:MSFT", "MSFT", null, "Microsoft Corporation", "NASDAQ", AssetCategory.US_STOCK, "FOREXCOM:SPX500", "microsoft"),
        ResolvedAsset("GOOGL", "NASDAQ:GOOGL", "GOOGL", null, "Alphabet Inc. (Google)", "NASDAQ", AssetCategory.US_STOCK, "FOREXCOM:SPX500", "alphabet"),
        ResolvedAsset("AMZN", "NASDAQ:AMZN", "AMZN", null, "Amazon.com, Inc.", "NASDAQ", AssetCategory.US_STOCK, "FOREXCOM:SPX500", "amazon"),
        ResolvedAsset("META", "NASDAQ:META", "META", null, "Meta Platforms, Inc.", "NASDAQ", AssetCategory.US_STOCK, "FOREXCOM:SPX500", "meta-platforms"),
        ResolvedAsset("TSLA", "NASDAQ:TSLA", "TSLA", null, "Tesla, Inc.", "NASDAQ", AssetCategory.US_STOCK, "FOREXCOM:SPX500", "tesla"),
        ResolvedAsset("AMD", "NASDAQ:AMD", "AMD", null, "Advanced Micro Devices", "NASDAQ", AssetCategory.US_STOCK, "FOREXCOM:SPX500", "advanced-micro-devices"),
        ResolvedAsset("AVGO", "NASDAQ:AVGO", "AVGO", null, "Broadcom Inc.", "NASDAQ", AssetCategory.US_STOCK, "FOREXCOM:SPX500", "broadcom"),
        ResolvedAsset("NFLX", "NASDAQ:NFLX", "NFLX", null, "Netflix, Inc.", "NASDAQ", AssetCategory.US_STOCK, "FOREXCOM:SPX500", "netflix"),
        ResolvedAsset("JPM", "NYSE:JPM", "JPM", null, "JPMorgan Chase & Co.", "NYSE", AssetCategory.US_STOCK, "FOREXCOM:SPX500", "jpmorgan-chase"),
        ResolvedAsset("V", "NYSE:V", "V", null, "Visa Inc.", "NYSE", AssetCategory.US_STOCK, "FOREXCOM:SPX500", "visa"),
        ResolvedAsset("MA", "NYSE:MA", "MA", null, "Mastercard Incorporated", "NYSE", AssetCategory.US_STOCK, "FOREXCOM:SPX500", "mastercard"),
        ResolvedAsset("WMT", "NYSE:WMT", "WMT", null, "Walmart Inc.", "NYSE", AssetCategory.US_STOCK, "FOREXCOM:SPX500", "walmart"),
        ResolvedAsset("UNH", "NYSE:UNH", "UNH", null, "UnitedHealth Group", "NYSE", AssetCategory.US_STOCK, "FOREXCOM:SPX500", "unitedhealth"),
        ResolvedAsset("TSM", "NYSE:TSM", "TSM", null, "Taiwan Semiconductor (TSMC)", "NYSE", AssetCategory.US_STOCK, "FOREXCOM:SPX500", "taiwan-semiconductor"),
        ResolvedAsset("BRK.B", "NYSE:BRK.B", "BRK-B", null, "Berkshire Hathaway Inc.", "NYSE", AssetCategory.US_STOCK, "FOREXCOM:SPX500", "berkshire-hathaway"),
        ResolvedAsset("UBER", "NYSE:UBER", "UBER", null, "Uber Technologies, Inc.", "NYSE", AssetCategory.US_STOCK, "FOREXCOM:SPX500", "uber"),
        ResolvedAsset("ORCL", "NYSE:ORCL", "ORCL", null, "Oracle Corporation", "NYSE", AssetCategory.US_STOCK, "FOREXCOM:SPX500", "oracle"),

        // Saham Indonesia (IDX / BEI) — mapped to official TradingView HD SVG logoid
        ResolvedAsset("BBCA", "IDX:BBCA", "BBCA.JK", null, "Bank Central Asia Tbk (BCA)", "IDX", AssetCategory.IDX_STOCK, "IDX:COMPOSITE", "bank-central-asia"),
        ResolvedAsset("BBRI", "IDX:BBRI", "BBRI.JK", null, "Bank Rakyat Indonesia Tbk (BRI)", "IDX", AssetCategory.IDX_STOCK, "IDX:COMPOSITE", "bank-rakyat-indonesia"),
        ResolvedAsset("BMRI", "IDX:BMRI", "BMRI.JK", null, "Bank Mandiri (Persero) Tbk", "IDX", AssetCategory.IDX_STOCK, "IDX:COMPOSITE", "bank-mandiri"),
        ResolvedAsset("BBNI", "IDX:BBNI", "BBNI.JK", null, "Bank Negara Indonesia Tbk (BNI)", "IDX", AssetCategory.IDX_STOCK, "IDX:COMPOSITE", "bank-negara-indonesia"),
        ResolvedAsset("TLKM", "IDX:TLKM", "TLKM.JK", null, "Telkom Indonesia (Persero) Tbk", "IDX", AssetCategory.IDX_STOCK, "IDX:COMPOSITE", "telekomunikasi-indonesia"),
        ResolvedAsset("ASII", "IDX:ASII", "ASII.JK", null, "Astra International Tbk", "IDX", AssetCategory.IDX_STOCK, "IDX:COMPOSITE", "astra-international"),
        ResolvedAsset("UNVR", "IDX:UNVR", "UNVR.JK", null, "Unilever Indonesia Tbk", "IDX", AssetCategory.IDX_STOCK, "IDX:COMPOSITE", "unilever"),
        ResolvedAsset("ADRO", "IDX:ADRO", "ADRO.JK", null, "Alamtri Resources / Adaro Energy", "IDX", AssetCategory.IDX_STOCK, "IDX:COMPOSITE", "adaro-energy"),
        ResolvedAsset("ANTM", "IDX:ANTM", "ANTM.JK", null, "Aneka Tambang Tbk (Antam)", "IDX", AssetCategory.IDX_STOCK, "IDX:COMPOSITE", "aneka-tambang"),
        ResolvedAsset("BREN", "IDX:BREN", "BREN.JK", null, "Barito Renewables Energy Tbk", "IDX", AssetCategory.IDX_STOCK, "IDX:COMPOSITE", "barito-renewables-energy"),
        ResolvedAsset("AMMN", "IDX:AMMN", "AMMN.JK", null, "Amman Mineral Internasional Tbk", "IDX", AssetCategory.IDX_STOCK, "IDX:COMPOSITE", "amman-mineral-internasional"),
        ResolvedAsset("GOTO", "IDX:GOTO", "GOTO.JK", null, "GoTo Gojek Tokopedia Tbk", "IDX", AssetCategory.IDX_STOCK, "IDX:COMPOSITE", "goto-gojek-tokopedia"),

        // ETF Populer AS & Indeks S&P 500 / Nasdaq / Dow
        ResolvedAsset("SPY", "AMEX:SPY", "SPY", null, "SPDR S&P 500 ETF Trust", "NYSE Arca", AssetCategory.US_STOCK, "FOREXCOM:SPX500", "spdr"),
        ResolvedAsset("QQQ", "NASDAQ:QQQ", "QQQ", null, "Invesco QQQ Trust (Nasdaq 100)", "NASDAQ", AssetCategory.US_STOCK, "FOREXCOM:SPX500", "invesco"),
        ResolvedAsset("VOO", "AMEX:VOO", "VOO", null, "Vanguard S&P 500 ETF", "NYSE Arca", AssetCategory.US_STOCK, "FOREXCOM:SPX500", "vanguard"),
        ResolvedAsset("IVV", "AMEX:IVV", "IVV", null, "iShares Core S&P 500 ETF", "NYSE Arca", AssetCategory.US_STOCK, "FOREXCOM:SPX500", "ishares"),
        ResolvedAsset("DIA", "AMEX:DIA", "DIA", null, "SPDR Dow Jones Industrial ETF", "NYSE Arca", AssetCategory.US_STOCK, "FOREXCOM:SPX500", "spdr"),
        ResolvedAsset("IWM", "AMEX:IWM", "IWM", null, "iShares Russell 2000 ETF", "NYSE Arca", AssetCategory.US_STOCK, "FOREXCOM:SPX500", "ishares"),

        // Emas Global, Komoditas Dunia, Indeks, Crypto & Forex — official TradingView HD SVG logoids
        ResolvedAsset("XAUUSD", "OANDA:XAUUSD", "GC=F", null, "Emas Global (XAU/USD)", "GLOBAL", AssetCategory.FUTURES, "OANDA:XAUUSD", "metal/gold"),
        ResolvedAsset("GOLD", "COMEX:GC1!", "GC=F", null, "Emas Berjangka COMEX (Gold)", "COMEX", AssetCategory.FUTURES, "COMEX:GC1!", "metal/gold"),
        ResolvedAsset("XAGUSD", "OANDA:XAGUSD", "SI=F", null, "Perak Global (XAG/USD)", "GLOBAL", AssetCategory.FUTURES, "OANDA:XAUUSD", "metal/silver"),
        ResolvedAsset("OIL", "NYMEX:CL1!", "CL=F", null, "Minyak Mentah WTI Global", "NYMEX", AssetCategory.FUTURES, "NYMEX:CL1!", "crude-oil"),
        ResolvedAsset("BRENT", "TVC:UKOIL", "BZ=F", null, "Minyak Brent Global", "ICE", AssetCategory.FUTURES, "TVC:UKOIL", "crude-oil"),
        ResolvedAsset("COPPER", "COMEX:HG1!", "HG=F", null, "Tembaga Global (Copper)", "COMEX", AssetCategory.FUTURES, "COMEX:HG1!", "metal/copper"),
        ResolvedAsset("NATGAS", "NYMEX:NG1!", "NG=F", null, "Gas Alam Global (NatGas)", "NYMEX", AssetCategory.FUTURES, "NYMEX:NG1!", "natural-gas"),
        ResolvedAsset("SPX", "FOREXCOM:SPX500", "^GSPC", null, "S&P 500 Index", "SP", AssetCategory.INDEX, "FOREXCOM:SPX500", "indices/s-and-p-500"),
        ResolvedAsset("NDX", "FOREXCOM:NSXUSD", "^NDX", null, "Nasdaq 100 Index", "NASDAQ", AssetCategory.INDEX, "FOREXCOM:SPX500", "indices/nasdaq-100"),
        ResolvedAsset("DJI", "DJ:DJI", "^DJI", null, "Dow Jones Industrial Average", "DJ", AssetCategory.INDEX, "FOREXCOM:SPX500", "indices/dow-30"),
        ResolvedAsset("IHSG", "IDX:COMPOSITE", "^JKSE", null, "IHSG / IDX Composite Index", "IDX", AssetCategory.INDEX, "IDX:COMPOSITE", "country/ID"),
        ResolvedAsset("BTC", "BINANCE:BTCUSDT", "BTC-USD", "BTCUSDT", "Bitcoin (BTC / USDT)", "BINANCE", AssetCategory.CRYPTO, "BINANCE:BTCUSDT", "crypto/XTVCBTC"),
        ResolvedAsset("ETH", "BINANCE:ETHUSDT", "ETH-USD", "ETHUSDT", "Ethereum (ETH / USDT)", "BINANCE", AssetCategory.CRYPTO, "BINANCE:BTCUSDT", "crypto/XTVCETH"),
        ResolvedAsset("SOL", "BINANCE:SOLUSDT", "SOL-USD", "SOLUSDT", "Solana (SOL / USDT)", "BINANCE", AssetCategory.CRYPTO, "BINANCE:BTCUSDT", "crypto/XTVCSOL"),
        ResolvedAsset("XRP", "BINANCE:XRPUSDT", "XRP-USD", "XRPUSDT", "Ripple (XRP / USDT)", "BINANCE", AssetCategory.CRYPTO, "BINANCE:BTCUSDT", "crypto/XTVCXRP"),
        ResolvedAsset("USDIDR", "FX_IDC:USDIDR", "IDR=X", null, "Dolar AS / Rupiah (USD/IDR)", "FX_IDC", AssetCategory.FOREX, "FX_IDC:USDIDR", "country/ID"),
        ResolvedAsset("EURUSD", "FX_IDC:EURUSD", "EURUSD=X", null, "Euro / Dolar AS (EUR/USD)", "FX_IDC", AssetCategory.FOREX, "FX_IDC:EURUSD", "country/EU")
    )

    val TICKER_TAPE_SYMBOLS = listOf("XAUUSD", "BTC", "USDIDR", "SPY", "NVDA", "AAPL", "BBCA", "IHSG", "SPX", "OIL")

    val DEFAULT_MARKET_LIST_SYMBOLS = listOf(
        "XAUUSD", "SPY", "QQQ", "VOO", "NVDA", "AAPL", "MSFT", "GOOGL", "LLY", "TSLA",
        "BBCA", "BBRI", "BMRI", "TLKM", "ANTM",
        "BTC", "ETH", "SOL",
        "XAGUSD", "COPPER", "OIL", "BRENT", "SPX", "NDX", "DJI", "IHSG", "USDIDR"
    )

    // Extended TradingView HD SVG logoid registry for symbols searched or held outside POPULAR_ASSETS_INDEX
    private val TRADINGVIEW_LOGOID_MAP: Map<String, String> = mapOf(
        // Popular US Stocks
        "NVDA" to "nvidia",
        "LLY" to "eli-lilly",
        "AAPL" to "apple",
        "MSFT" to "microsoft",
        "GOOGL" to "alphabet",
        "GOOG" to "alphabet",
        "AMZN" to "amazon",
        "META" to "meta-platforms",
        "TSLA" to "tesla",
        "AMD" to "advanced-micro-devices",
        "AVGO" to "broadcom",
        "NFLX" to "netflix",
        "JPM" to "jpmorgan-chase",
        "V" to "visa",
        "MA" to "mastercard",
        "WMT" to "walmart",
        "UNH" to "unitedhealth",
        "TSM" to "taiwan-semiconductor",
        "BRK.B" to "berkshire-hathaway",
        "UBER" to "uber",
        "ORCL" to "oracle",
        "INTC" to "intel",
        "DIS" to "walt-disney",
        "KO" to "coca-cola",
        "PEP" to "pepsico",
        "NKE" to "nike",
        "SBUX" to "starbucks",
        "SPOT" to "spotify-technology",
        "PLTR" to "palantir",
        "COIN" to "coinbase",
        "ARM" to "arm-holdings",
        "ASML" to "asml",
        "CRM" to "salesforce",
        "ADBE" to "adobe",
        "PYPL" to "paypal",
        "SHOP" to "shopify",
        "SONY" to "sony",
        "BABA" to "alibaba",
        "PDD" to "pdd-holdings",
        // Popular IDX Stocks
        "BBCA" to "bank-central-asia",
        "BBRI" to "bank-rakyat-indonesia",
        "BMRI" to "bank-mandiri",
        "BBNI" to "bank-negara-indonesia",
        "TLKM" to "telekomunikasi-indonesia",
        "ASII" to "astra-international",
        "UNVR" to "unilever",
        "ADRO" to "adaro-energy",
        "ANTM" to "aneka-tambang",
        "BREN" to "barito-renewables-energy",
        "AMMN" to "amman-mineral-internasional",
        "GOTO" to "goto-gojek-tokopedia",
        "ICBP" to "indofood-cbp-sukses-makmur",
        "INDF" to "indofood-sukses-makmur",
        "KLBF" to "kalbe-farma",
        "MDKA" to "merdeka-copper-gold",
        "PGAS" to "perusahaan-gas-negara",
        "PTBA" to "bukit-asam",
        "BRIS" to "bank-syariah-indonesia",
        "INCO" to "vale-indonesia",
        "CPIN" to "charoen-pokphand-indonesia",
        "EXCL" to "xl-axiata",
        "ISAT" to "indosat",
        "TPIA" to "chandra-asri-pacific",
        "CUAN" to "petrindo-jaya-kreasi",
        // Global ETFs, Commodities, Indices & Crypto
        "SPY" to "spdr",
        "QQQ" to "invesco",
        "VOO" to "vanguard",
        "IVV" to "ishares",
        "DIA" to "spdr",
        "IWM" to "ishares",
        "GLD" to "metal/gold",
        "SLV" to "metal/silver",
        "XAUUSD" to "metal/gold",
        "GOLD" to "metal/gold",
        "XAGUSD" to "metal/silver",
        "OIL" to "crude-oil",
        "BRENT" to "crude-oil",
        "COPPER" to "metal/copper",
        "NATGAS" to "natural-gas",
        "SPX" to "indices/s-and-p-500",
        "NDX" to "indices/nasdaq-100",
        "DJI" to "indices/dow-30",
        "IHSG" to "country/ID",
        "BTC" to "crypto/XTVCBTC",
        "ETH" to "crypto/XTVCETH",
        "SOL" to "crypto/XTVCSOL",
        "XRP" to "crypto/XTVCXRP",
        "BNB" to "crypto/XTVCBNB",
        "ADA" to "crypto/XTVCADA",
        "DOGE" to "crypto/XTVCDOGE",
        "AVAX" to "crypto/XTVCAVAX",
        "LINK" to "crypto/XTVCLINK",
        "DOT" to "crypto/XTVCDOT",
        "TON" to "crypto/XTVCTON",
        "SUI" to "crypto/XTVCSUI",
        "USDIDR" to "country/ID",
        "EURUSD" to "country/EU"
    )

    private val COMPANY_DOMAINS: Map<String, String> = mapOf(
        "NVDA" to "nvidia.com",
        "LLY" to "lilly.com",
        "AAPL" to "apple.com",
        "MSFT" to "microsoft.com",
        "GOOGL" to "abc.xyz",
        "GOOG" to "abc.xyz",
        "AMZN" to "amazon.com",
        "META" to "meta.com",
        "TSLA" to "tesla.com",
        "AMD" to "amd.com",
        "AVGO" to "broadcom.com",
        "NFLX" to "netflix.com",
        "JPM" to "jpmorganchase.com",
        "V" to "visa.com",
        "MA" to "mastercard.com",
        "WMT" to "walmart.com",
        "UNH" to "unitedhealthgroup.com",
        "TSM" to "tsmc.com",
        "BRK.B" to "berkshirehathaway.com",
        "UBER" to "uber.com",
        "ORCL" to "oracle.com",
        "INTC" to "intel.com",
        "DIS" to "disney.com",
        "KO" to "coca-colacompany.com",
        "PEP" to "pepsico.com",
        "NKE" to "nike.com",
        "SBUX" to "starbucks.com",
        "SPOT" to "spotify.com",
        "PLTR" to "palantir.com",
        "COIN" to "coinbase.com",
        "ARM" to "arm.com",
        "ASML" to "asml.com",
        "CRM" to "salesforce.com",
        "ADBE" to "adobe.com",
        "PYPL" to "paypal.com",
        "SHOP" to "shopify.com",
        "SONY" to "sony.com",
        "BABA" to "alibabagroup.com",
        "PDD" to "pddholdings.com",
        "BBCA" to "bca.co.id",
        "BBRI" to "bri.co.id",
        "BMRI" to "bankmandiri.co.id",
        "BBNI" to "bni.co.id",
        "TLKM" to "telkom.co.id",
        "ASII" to "astra.co.id",
        "UNVR" to "unilever.co.id",
        "ADRO" to "adaro.com",
        "ANTM" to "antam.com",
        "BREN" to "baritorenewables.co.id",
        "AMMN" to "amman.co.id",
        "GOTO" to "gotocompany.com",
        "ICBP" to "indofoodcbp.com",
        "INDF" to "indofood.com",
        "KLBF" to "kalbe.co.id",
        "MDKA" to "merdekacoppergold.com",
        "PGAS" to "pgn.co.id",
        "PTBA" to "ptba.co.id",
        "BRIS" to "bankbsi.co.id",
        "INCO" to "vale.com",
        "ACES" to "ruparupa.com",
        "CPIN" to "cp.co.id",
        "EXCL" to "xlaxiata.co.id",
        "ISAT" to "ioh.co.id",
        "TPIA" to "chandra-asri.com",
        "CUAN" to "petrindo.co.id",
        "SPY" to "ssga.com",
        "QQQ" to "invesco.com",
        "VOO" to "vanguard.com",
        "IVV" to "ishares.com",
        "DIA" to "ssga.com",
        "IWM" to "ishares.com",
        "SPX" to "spglobal.com",
        "NDX" to "nasdaq.com",
        "DJI" to "spglobal.com"
    )

    /**
     * Returns an ordered logo URL waterfall backed by live website & financial CDN sources:
     * 1. TradingView official HD vector logo (`--big.svg` and `.svg`)
     * 2. Live stock & ETF website CDNs (`assets.parqet.com`, `financialmodelingprep.com`)
     * 3. Official company website domain icon (`google.com/s2/favicons` / `gstatic.com/faviconV2` @ 128px)
     * 4. Verified circular Crypto icon CDNs (`coincap.io`, `cryptocurrency-icons`)
     */
    fun resolveLogoUrls(asset: ResolvedAsset): List<String> {
        val sym = asset.symbol.uppercase()
        val urls = LinkedHashSet<String>()

        val knownLogoId = asset.tvLogoId?.takeIf { it.isNotBlank() }
            ?: TRADINGVIEW_LOGOID_MAP[sym]
            ?: POPULAR_ASSETS_INDEX.firstOrNull { it.symbol.equals(sym, ignoreCase = true) }?.tvLogoId
            ?: if (asset.category == AssetCategory.CRYPTO) {
                val baseCoin = sym.replace(Regex("(USDT|USD)$"), "")
                if (baseCoin.length in 2..6) "crypto/XTVC$baseCoin" else null
            } else null

        if (!knownLogoId.isNullOrBlank()) {
            // TradingView's official --big.svg CDN delivers crisp infinite-resolution vector icons
            urls.add("https://s3-symbol-logo.tradingview.com/$knownLogoId--big.svg")
            urls.add("https://s3-symbol-logo.tradingview.com/$knownLogoId.svg")
        }

        when (asset.category) {
            AssetCategory.US_STOCK -> {
                val fmpSym = sym.replace(".", "-")
                urls.add("https://assets.parqet.com/logos/symbol/$sym?format=png")
                urls.add("https://financialmodelingprep.com/image-stock/$fmpSym.png")
            }
            AssetCategory.IDX_STOCK -> {
                val idxSym = sym.removeSuffix(".JK")
                urls.add("https://assets.parqet.com/logos/symbol/$idxSym.JK?format=png")
                urls.add("https://financialmodelingprep.com/image-stock/$idxSym.JK.png")
            }
            AssetCategory.CRYPTO -> {
                val coin = sym.replace(Regex("(USDT|USD)$"), "").lowercase()
                if (coin.isNotBlank()) {
                    urls.add("https://assets.coincap.io/assets/icons/${coin}@2x.png")
                    urls.add("https://cdn.jsdelivr.net/gh/spothq/cryptocurrency-icons@master/128/color/${coin}.png")
                }
            }
            else -> Unit
        }

        val domain = COMPANY_DOMAINS[sym]
        if (!domain.isNullOrBlank()) {
            urls.add("https://www.google.com/s2/favicons?domain=$domain&sz=128")
            urls.add("https://t2.gstatic.com/faviconV2?client=SOCIAL&type=FAVICON&fallback_opts=TYPE,SIZE,URL&url=https://$domain&size=128")
        }
        return urls.toList()
    }

    private val searchClient = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .build()

    private val htmlTagRegex = Regex("<[^>]*>")

    fun mapExchangeItemToAsset(
        symbol: String,
        exchange: String,
        description: String,
        type: String,
        tvLogoId: String? = null
    ): ResolvedAsset {
        val cleanSym = symbol.trim().uppercase()
        val cleanEx = exchange.trim().uppercase()
        val cleanType = type.trim().lowercase()

        var category = AssetCategory.US_STOCK
        var dataSymbol = cleanSym
        var binanceSymbol: String? = null
        var benchmarkSymbol = "FOREXCOM:SPX500"

        when {
            cleanEx == "IDX" -> {
                category = AssetCategory.IDX_STOCK
                dataSymbol = if (cleanSym == "COMPOSITE") "^JKSE" else "$cleanSym.JK"
                benchmarkSymbol = "IDX:COMPOSITE"
            }
            cleanType.contains("crypto") || cleanEx == "BINANCE" || cleanEx == "COINBASE" -> {
                category = AssetCategory.CRYPTO
                val baseCoin = cleanSym.replace(Regex("(USDT|USD)$"), "")
                dataSymbol = "$baseCoin-USD"
                binanceSymbol = "${baseCoin}USDT"
                benchmarkSymbol = "BINANCE:BTCUSDT"
            }
            cleanType.contains("index") -> {
                category = AssetCategory.INDEX
                dataSymbol = if (cleanSym.startsWith("^")) cleanSym else "^$cleanSym"
            }
            cleanType.contains("futures") || cleanEx == "COMEX" || cleanEx == "NYMEX" -> {
                category = AssetCategory.FUTURES
                dataSymbol = if (cleanSym.contains("1!")) "${cleanSym.replace("1!", "")}=F" else cleanSym
            }
            cleanType.contains("forex") || cleanEx == "FX_IDC" -> {
                category = AssetCategory.FOREX
                dataSymbol = if (cleanSym == "USDIDR") "IDR=X" else "$cleanSym=X"
            }
            else -> {
                dataSymbol = cleanSym.replace(".", "-")
            }
        }

        val resolvedLogoId = tvLogoId?.takeIf { it.isNotBlank() } ?: TRADINGVIEW_LOGOID_MAP[cleanSym]

        return ResolvedAsset(
            symbol = cleanSym,
            tvSymbol = if (cleanEx.isNotEmpty()) "$cleanEx:$cleanSym" else cleanSym,
            dataSymbol = dataSymbol,
            binanceSymbol = binanceSymbol,
            displayName = description.ifBlank { cleanSym },
            exchange = cleanEx.ifEmpty { "GLOBAL" },
            category = category,
            benchmarkSymbol = benchmarkSymbol,
            tvLogoId = resolvedLogoId
        )
    }

    fun resolveAssetSymbol(rawInput: String): ResolvedAsset {
        val cleaned = rawInput.trim().uppercase()
        if (cleaned.isEmpty()) return POPULAR_ASSETS_INDEX.first()

        val canonicalAlias = when (cleaned) {
            "S&P 500", "S&P500", "SP500", "SPX500", "S&P 500 INDEX", "US500", "FOREXCOM:SPX500", "^GSPC" -> "SPX"
            "SPDR S&P 500", "SPDR S&P 500 ETF", "AMEX:SPY", "ARCA:SPY", "NYSE:SPY" -> "SPY"
            "NASDAQ 100", "NASDAQ100", "NAS100", "US100", "^NDX" -> "NDX"
            "DOW JONES", "DOW30", "US30", "^DJI" -> "DJI"
            "JAKARTA COMPOSITE", "COMPOSITE", "^JKSE" -> "IHSG"
            else -> cleaned
        }

        val exactMatch = POPULAR_ASSETS_INDEX.find {
            it.symbol == canonicalAlias ||
                it.tvSymbol == canonicalAlias ||
                it.dataSymbol.uppercase() == canonicalAlias ||
                it.displayName.uppercase() == canonicalAlias
        }
        if (exactMatch != null) return exactMatch

        if (cleaned.contains(":")) {
            val parts = cleaned.split(":", limit = 2)
            val exPart = parts.getOrNull(0)?.trim().orEmpty()
            val symPart = parts.getOrNull(1)?.trim().orEmpty()
            if (symPart.isNotEmpty()) {
                return mapExchangeItemToAsset(symPart, exPart.ifBlank { "GLOBAL" }, symPart, "")
            }
        }

        if (cleaned.endsWith(".JK")) {
            val base = cleaned.removeSuffix(".JK")
            return mapExchangeItemToAsset(base, "IDX", base, "stock")
        }

        return ResolvedAsset(
            symbol = cleaned,
            tvSymbol = cleaned,
            dataSymbol = cleaned.replace(".", "-"),
            binanceSymbol = null,
            displayName = cleaned,
            exchange = "GLOBAL",
            category = AssetCategory.US_STOCK,
            benchmarkSymbol = "FOREXCOM:SPX500",
            tvLogoId = TRADINGVIEW_LOGOID_MAP[cleaned]
        )
    }

    suspend fun searchAvailableAssets(query: String): List<ResolvedAsset> = withContext(Dispatchers.IO) {
        val q = query.trim()
        if (q.isEmpty()) return@withContext POPULAR_ASSETS_INDEX.take(12)

        val upperQ = q.uppercase()
        val lowerQ = q.lowercase()

        val localMatches = POPULAR_ASSETS_INDEX.filter { item ->
            item.symbol.contains(upperQ) ||
                item.displayName.lowercase().contains(lowerQ) ||
                item.tvSymbol.contains(upperQ) ||
                item.exchange.contains(upperQ)
        }

        val liveMatches = mutableListOf<ResolvedAsset>()

        // 1. Live TradingView Symbol Search v3 (captures live HD logoid!)
        try {
            val encoded = URLEncoder.encode(q, "UTF-8")
            val url = "https://symbol-search.tradingview.com/symbol_search/v3/?text=$encoded&hl=1&exchange=&lang=en&search_type=&domain=production"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 Chrome/130.0.0.0 Mobile Safari/537.36")
                .header("Origin", "https://www.tradingview.com")
                .build()
            searchClient.newCall(req).execute().use { res ->
                if (res.isSuccessful) {
                    val body = res.body?.string().orEmpty()
                    val arr: JSONArray? = when {
                        body.trim().startsWith("[") -> JSONArray(body)
                        body.trim().startsWith("{") -> JSONObject(body).optJSONArray("symbols")
                        else -> null
                    }
                    if (arr != null) {
                        val limit = minOf(arr.length(), 24)
                        for (i in 0 until limit) {
                            val obj = arr.optJSONObject(i) ?: continue
                            val sym = obj.optString("symbol").replace(htmlTagRegex, "").trim()
                            val desc = obj.optString("description").replace(htmlTagRegex, "").trim()
                            val ex = obj.optString("exchange").trim()
                            val type = obj.optString("type").trim()
                            val logoId = obj.optString("logoid").trim()
                                .ifBlank { obj.optString("base-currency-logoid").trim() }
                                .ifBlank { obj.optString("country").trim().takeIf { it.length == 2 }?.let { "country/$it" }.orEmpty() }
                            if (sym.isNotBlank()) {
                                liveMatches.add(mapExchangeItemToAsset(sym, ex, desc, type, logoId.ifBlank { null }))
                            }
                        }
                    }
                }
            }
        } catch (_: Exception) {
            // Fall through to Yahoo Search fallback
        }

        // 2. Yahoo Finance Autocomplete fallback if TradingView returned nothing
        if (liveMatches.isEmpty()) {
            try {
                val encoded = URLEncoder.encode(q, "UTF-8")
                val url = "https://query1.finance.yahoo.com/v1/finance/search?q=$encoded&quotesCount=20&newsCount=0"
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36")
                    .build()
                searchClient.newCall(req).execute().use { res ->
                    if (res.isSuccessful) {
                        val quotes = JSONObject(res.body?.string().orEmpty()).optJSONArray("quotes")
                        if (quotes != null) {
                            for (i in 0 until minOf(quotes.length(), 20)) {
                                val obj = quotes.optJSONObject(i) ?: continue
                                val rawSym = obj.optString("symbol").trim()
                                val name = obj.optString("shortname").ifBlank { obj.optString("longname") }
                                val exch = obj.optString("exchDisp").ifBlank { obj.optString("exchange") }
                                val qType = obj.optString("quoteType")
                                if (rawSym.isNotBlank()) {
                                    val mapped = if (rawSym.endsWith(".JK", ignoreCase = true)) {
                                        mapExchangeItemToAsset(rawSym.removeSuffix(".JK"), "IDX", name, "stock")
                                    } else {
                                        mapExchangeItemToAsset(rawSym, exch, name, qType)
                                    }
                                    liveMatches.add(mapped)
                                }
                            }
                        }
                    }
                }
            } catch (_: Exception) {
                // Local matches fallback
            }
        }

        if (liveMatches.isNotEmpty() || localMatches.isNotEmpty()) {
            val seen = LinkedHashSet<String>()
            val merged = (localMatches + liveMatches).filter { seen.add(it.tvSymbol) }
            return@withContext merged.take(24)
        }

        listOf(resolveAssetSymbol(q))
    }
}
