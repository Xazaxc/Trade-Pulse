#!/usr/bin/env python3
"""
TradePulse Offline Pre-Trainer for On-Device Local LM & Online ML Engine.
Feeds curated financial news, causal macro-to-asset insights, bilingual Q&A pairs,
and multi-regime quantitative market episodes through multi-epoch training,
validates convergence & retrieval quality, and exports the trained model artifact
to app/src/main/assets/tradepulse_pretrained_lm.json.
"""

import json
import math
import os
import random
import re
from collections import Counter, defaultdict

SEED = 20261124
VECTOR_DIM = 24
FEATURE_DIM = 8

STOPWORDS = {
    "yang", "dan", "di", "ke", "dari", "untuk", "pada", "dengan", "atau", "ini", "itu",
    "adalah", "akan", "bisa", "juga", "tidak", "ada", "dalam", "saat", "karena", "jika",
    "jadi", "apa", "bagaimana", "kenapa", "mengapa", "kapan", "siapa", "berapa", "mana",
    "the", "and", "for", "with", "that", "this", "from", "are", "was", "were", "have",
    "has", "had", "will", "would", "could", "should", "what", "when", "where", "why",
    "how", "into", "about", "than", "then", "them", "they", "their", "your", "our",
    "nya", "kah", "pun", "lah", "dong", "sih", "nih", "ya", "yg", "dg", "dgn", "utk",
    "hari", "ini", "sekarang", "terbaru", "tolong", "jelaskan", "kasih", "tahu", "coba"
}

TOKEN_SYNONYMS = {
    "emas": ["xauusd", "gold", "bullion", "logam"],
    "gold": ["xauusd", "emas", "bullion"],
    "perak": ["xagusd", "silver"],
    "minyak": ["oil", "wti", "brent", "crude", "energi"],
    "oil": ["wti", "brent", "minyak", "crude"],
    "rupiah": ["usdidr", "idr", "kurs", "bi"],
    "dolar": ["dxy", "usd", "usdidr", "fed"],
    "dollar": ["dxy", "usd", "fed"],
    "bitcoin": ["btc", "kripto", "crypto"],
    "btc": ["bitcoin", "kripto", "crypto"],
    "ethereum": ["eth", "kripto", "crypto"],
    "eth": ["ethereum", "kripto", "crypto"],
    "solana": ["sol", "kripto", "crypto"],
    "ihsg": ["idx", "jakarta", "indonesia", "bursa"],
    "bca": ["bbca", "bank", "perbankan"],
    "bri": ["bbri", "bank", "perbankan"],
    "mandiri": ["bmri", "bank", "perbankan"],
    "bni": ["bbni", "bank", "perbankan"],
    "nvidia": ["nvda", "chip", "semikonduktor", "ai"],
    "apple": ["aapl", "iphone", "bigtech"],
    "microsoft": ["msft", "cloud", "azure", "ai"],
    "tesla": ["tsla", "ev", "otomotif"],
    "google": ["googl", "alphabet", "search", "cloud"],
    "amazon": ["amzn", "aws", "ecommerce"],
    "meta": ["facebook", "iklan", "reels"],
    "suku": ["bunga", "rate", "fed", "fomc", "bi"],
    "inflasi": ["cpi", "pce", "harga", "fed"],
    "stoploss": ["sl", "cutloss", "risiko", "atr"],
    "cutloss": ["stoploss", "sl", "risiko"],
    "boncos": ["rugi", "loss", "risiko", "stoploss", "sizing"],
    "nyangkut": ["cutloss", "stoploss", "rebalancing", "dca"],
    "cicil": ["dca", "akumulasi", "investasi"],
    "scalping": ["trading", "intraday", "atr", "momentum"],
    "swing": ["trading", "ema", "support", "resistance"],
}

def tokenize(text: str):
    raw = re.findall(r"[a-z0-9]+", text.lower())
    out = []
    for tok in raw:
        if len(tok) >= 2 and tok not in STOPWORDS:
            out.append(tok)
    return out

def java_hash_code(s: str) -> int:
    h = 0
    for ch in s:
        h = (31 * h + ord(ch)) & 0xFFFFFFFF
    if h >= 0x80000000:
        h -= 0x100000000
    return h

def encode_vector_24d(tokens, idf_map):
    vec = [0.0] * VECTOR_DIM
    if not tokens:
        return vec
    tf = Counter(tokens)
    for tok, cnt in tf.items():
        w = (1.0 + math.log(1.0 + cnt)) * idf_map.get(tok, 1.5)
        h = java_hash_code(tok)
        idx1 = abs(h) % VECTOR_DIM
        idx2 = abs(java_hash_code(tok + "#2")) % VECTOR_DIM
        sign1 = 1.0 if (h & 1) == 0 else -1.0
        sign2 = 1.0 if ((h >> 1) & 1) == 0 else -1.0
        vec[idx1] += sign1 * w
        vec[idx2] += sign2 * w * 0.65
    norm = math.sqrt(sum(v * v for v in vec))
    if norm > 1e-8:
        vec = [round(v / norm, 5) for v in vec]
    return vec

def sigmoid(x: float) -> float:
    x = max(-18.0, min(18.0, x))
    return 1.0 / (1.0 + math.exp(-x))


# ==============================================================================
# 1. CURATED FINANCIAL Q&A KNOWLEDGE CORPUS (ALL ASSETS, MACRO, TECH, RISK, STRATEGY)
# ==============================================================================
QA_CORPUS = [
    # --- MACRO & CROSS-ASSET CAUSAL MECHANISMS ---
    {
        "id": "qa_gold_rates",
        "category": "MACRO_CAUSAL",
        "symbols": ["XAUUSD", "XAGUSD", "US10Y", "DXY"],
        "tags": ["emas", "xauusd", "gold", "suku", "bunga", "fed", "fomc", "yield", "inflasi", "dolar"],
        "q_id": "Kenapa harga emas XAUUSD biasanya naik saat suku bunga The Fed turun atau inflasi tinggi?",
        "q_en": "Why does Gold (XAUUSD) usually rise when Fed interest rates fall or inflation stays sticky?",
        "a_id": "Emas tidak memberikan kupon bunga, sehingga ketika suku bunga dan imbal hasil obligasi riil AS (real yield US10Y) turun, biaya peluang memegang emas ikut menyusut. Di saat yang sama, ekspektasi pemangkasan suku bunga melemahkan indeks dolar (DXY) sehingga emas menjadi lebih murah bagi pembeli global dan bank sentral yang terus menambah cadangan devisa.",
        "a_en": "Gold pays no coupon, so falling interest rates and lower US real yields directly reduce the opportunity cost of holding bullion. Rate-cut expectations also tend to soften the US Dollar (DXY), lowering the cost for global buyers and supporting steady central-bank reserve accumulation.",
        "action_id": "Pantau arah US10Y dan DXY bersama struktur EMA20 emas; penurunan yield + pelemahan DXY biasanya mengonfirmasi breakout XAUUSD yang sehat.",
        "action_en": "Track US10Y real yields and DXY alongside Gold's EMA20; falling yields plus softer DXY strongly confirm sustainable XAUUSD breakouts."
    },
    {
        "id": "qa_usd_idr_ihsg",
        "category": "MACRO_CAUSAL",
        "symbols": ["USDIDR", "IHSG", "BBCA", "BBRI", "BMRI", "DXY"],
        "tags": ["usdidr", "rupiah", "dolar", "ihsg", "bi", "rate", "asing", "outflow", "bank", "saham"],
        "q_id": "Bagaimana dampak penguatan dolar AS (USDIDR naik) terhadap IHSG dan saham perbankan Indonesia?",
        "q_en": "How does a stronger US Dollar (higher USDIDR) impact IHSG and Indonesian banking stocks?",
        "a_id": "Saat USDIDR melonjak, investor institusi asing menghadapi risiko penyusutan nilai tukar sehingga cenderung menarik dana (foreign outflow) dari saham berkapitalisasi besar seperti BBCA, BBRI, dan BMRI. Selain itu, pelemahan Rupiah memaksa Bank Indonesia mempertahankan BI Rate di level ketat agar stabilitas kurs terjaga, yang dapat mengerem pertumbuhan kredit jangka pendek.",
        "a_en": "When USDIDR spikes, foreign institutional investors face FX drag and often trim large-cap Indonesian banks like BBCA, BBRI, and BMRI. Rupiah pressure also pushes Bank Indonesia to keep BI Rate restrictive to defend currency stability, which tempers near-term loan growth.",
        "action_id": "Gunakan stabilisasi USDIDR di bawah resistensi terdekat dan kembalinya net buy asing sebagai sinyal awal akumulasi bertahap pada big banks IDX.",
        "action_en": "Wait for USDIDR stabilization below nearby resistance and returning foreign inflows before scaling aggressively into IDX large-cap banks."
    },
    {
        "id": "qa_fed_fomc_stocks",
        "category": "MACRO_CAUSAL",
        "symbols": ["SPX", "NDX", "NVDA", "AAPL", "MSFT", "BTC"],
        "tags": ["fed", "fomc", "suku", "bunga", "powell", "hawkish", "dovish", "saham", "nasdaq", "spx", "cpi"],
        "q_id": "Apa pengaruh keputusan FOMC The Fed dan data inflasi CPI terhadap pasar saham AS dan kripto?",
        "q_en": "How do Fed FOMC decisions and US CPI inflation prints affect US equities and crypto?",
        "a_id": "Data CPI yang lebih rendah dari konsensus dan nada FOMC yang dovish menurunkan discount rate valuasi, sehingga saham pertumbuhan (NDX, NVDA, MSFT) dan aset berisiko seperti BTC langsung mendapat dorongan likuiditas. Sebaliknya, kejutan inflasi panas memicu lonjakan yield obligasi dan aksi ambil untung cepat pada sektor teknologi valuasi tinggi.",
        "a_en": "Cooler-than-expected CPI prints and dovish FOMC guidance lower discount rates and expand liquidity expectations, lifting growth equities (NDX, NVDA, MSFT) and high-beta crypto like BTC. Hotter inflation shocks push yields higher and compress high-multiple tech valuations.",
        "action_id": "Hindari entry agresif tepat sebelum rilis CPI/FOMC; tunggu 15–60 menit setelah volatilitas awal mereda untuk menghindari whipsaw dan stop-hunt.",
        "action_en": "Avoid chasing right before CPI or FOMC releases; let initial post-release volatility settle to avoid whipsaws and stop-hunts."
    },
    {
        "id": "qa_oil_inflation",
        "category": "MACRO_CAUSAL",
        "symbols": ["OIL", "BRENT", "SPX", "XAUUSD", "ADRO"],
        "tags": ["minyak", "oil", "wti", "brent", "opec", "inflasi", "energi", "geopolitik", "timur", "tengah"],
        "q_id": "Bagaimana kenaikan harga minyak mentah WTI dan Brent mempengaruhi inflasi dan sektor saham?",
        "q_en": "How do crude oil (WTI/Brent) surges impact inflation and equity sectors?",
        "a_id": "Lonjakan minyak akibat pemangkasan pasokan OPEC+ atau ketegangan geopolitik meningkatkan biaya logistik dan energi global, memicu risiko inflasi kedua (second-round inflation) yang mempersulit bank sentral memangkas suku bunga. Emiten energi dan komoditas (seperti sektor migas/batubara) diuntungkan lewat margin lebih tebal, sementara maskapai, konsumen, dan ritel tertekan biaya bahan baku.",
        "a_en": "Oil spikes driven by OPEC+ supply curbs or geopolitical shocks raise global freight and energy costs, reviving headline inflation and complicating central-bank rate cuts. Energy producers expand free-cash-flow margins, while airlines, transport, and consumer sectors face margin compression.",
        "action_id": "Perhatikan konfirmasi volume dan struktur tren OIL/BRENT; jika lonjakan hanya dipicu berita geopolitik tanpa gangguan pasokan nyata, reli sering cepat berbalik.",
        "action_en": "Verify oil rallies with supply fundamentals and volume; geopolitical spikes without physical supply disruption frequently mean-revert quickly."
    },
    {
        "id": "qa_bi_rate_idx",
        "category": "MACRO_CAUSAL",
        "symbols": ["IHSG", "BBCA", "BBRI", "BMRI", "BBNI", "USDIDR"],
        "tags": ["bi", "rate", "bank", "indonesia", "suku", "bunga", "nim", "kredit", "properti", "ihsg"],
        "q_id": "Kenapa keputusan BI Rate sangat menentukan arah saham perbankan dan IHSG?",
        "q_en": "Why is the Bank Indonesia (BI Rate) decision critical for Indonesian banks and IHSG?",
        "a_id": "Sektor keuangan mendominasi bobot IHSG. Saat BI Rate turun secara terukur dengan Rupiah stabil, biaya dana (Cost of Fund) perbankan mengecil, margin bunga bersih (NIM) membaik, kualitas kredit UMKM terjaga, dan sektor properti serta konsumer kembali ekspansif. Sebaliknya, kenaikan BI Rate mendadak memperketat likuiditas pasar domestik.",
        "a_en": "Financials carry the heaviest weight in IHSG. Controlled BI Rate cuts paired with a stable Rupiah lower bank funding costs, protect net interest margins (NIM), ease credit stress, and revive property and consumer demand, whereas surprise hikes tighten domestic liquidity.",
        "action_id": "Fokus pada bank dengan rasio dana murah (CASA) tertinggi seperti BBCA dan BMRI saat suku bunga tinggi, lalu rotasi ke BBRI atau properti saat siklus pelonggaran dimulai.",
        "action_en": "Favor high-CASA franchises like BBCA and BMRI during tight-rate phases, and broaden into rate-sensitive lenders when easing begins."
    },
    {
        "id": "qa_copper_macro",
        "category": "MACRO_CAUSAL",
        "symbols": ["COPPER", "AMMN", "ANTM", "SPX"],
        "tags": ["tembaga", "copper", "dr", "china", "industri", "komoditas", "ev", "datacenter", "ammn"],
        "q_id": "Mengapa harga tembaga (Copper) sering disebut barometer ekonomi global?",
        "q_en": "Why is Copper considered a leading barometer of the global economy?",
        "a_id": "Tembaga dipakai luas dalam konstruksi, jaringan listrik, kendaraan listrik (EV), hingga infrastruktur pusat data AI. Ketika permintaan manufaktur China dan belanja modal global meningkat, harga tembaga biasanya mendahului penguatan saham siklikal dan emiten tambang mineral seperti AMMN dan ANTM.",
        "a_en": "Copper is embedded across power grids, industrial manufacturing, EVs, and AI datacenter electrical buildouts. Rising copper prices typically signal expanding global industrial demand and act as a tailwind for mineral miners like AMMN and ANTM.",
        "action_id": "Cocokkan tren COPPER dengan data PMI manufaktur; kenaikan tembaga berbarengan dengan pelemahan DXY memberi sinyal risk-on siklikal yang kuat.",
        "action_en": "Pair Copper trend breaks with global manufacturing PMI; rising copper alongside a softer DXY signals durable cyclical risk-on strength."
    },
    {
        "id": "qa_nfp_jobs",
        "category": "MACRO_CAUSAL",
        "symbols": ["SPX", "NDX", "XAUUSD", "DXY", "USDIDR"],
        "tags": ["nfp", "payroll", "pengangguran", "tenaga", "kerja", "resesi", "soft", "landing", "fed"],
        "q_id": "Bagaimana cara membaca rilis data tenaga kerja AS (NFP) untuk trading saham, emas, dan forex?",
        "q_en": "How should traders interpret US Non-Farm Payrolls (NFP) for equities, gold, and forex?",
        "a_id": "NFP yang terlalu panas disertai kenaikan upah menaikkan kekhawatiran inflasi sehingga DXY dan yield melompat sementara emas dan saham tertekan. NFP yang terlalu lemah memicu ketakutan resesi sehingga emas menguat sebagai safe haven namun saham siklikal tertekan. Skenario terbaik saham adalah 'Goldilocks' (pertumbuhan kerja moderat tanpa lonjakan upah).",
        "a_en": "Overheated NFP and wage growth revive inflation fears, lifting DXY and yields while pressuring gold and tech. Sharply weak NFP triggers recession concerns that boost gold as a haven but hurt cyclicals. Moderate job gains with cooling wages ('Goldilocks') are optimal for equities.",
        "action_id": "Cek bukan hanya angka headline NFP, tetapi juga revisi 2 bulan sebelumnya dan pertumbuhan upah rata-rata per jam (Average Hourly Earnings).",
        "action_en": "Evaluate prior-month revisions and Average Hourly Earnings alongside headline payrolls before positioning."
    },
    {
        "id": "qa_tariff_tradewar",
        "category": "MACRO_CAUSAL",
        "symbols": ["SPX", "NDX", "XAUUSD", "USDIDR", "IHSG", "AAPL", "NVDA"],
        "tags": ["tarif", "perang", "dagang", "china", "impor", "ekspor", "geopolitik", "safe", "haven"],
        "q_id": "Apa dampak eskalasi tarif perdagangan terhadap saham teknologi, pasar berkembang, dan emas?",
        "q_en": "How do trade-tariff escalations impact tech stocks, emerging markets, and gold?",
        "a_id": "Kenaikan tarif impor mengganggu rantai pasok global, menaikkan biaya komponen semikonduktor dan perangkat keras (seperti AAPL dan NVDA), serta menekan mata uang negara berkembang termasuk Rupiah. Investor umumnya memindahkan sebagian portofolio ke aset lindung nilai seperti emas (XAUUSD) dan obligasi jangka pendek sampai kepastian negosiasi tercapai.",
        "a_en": "Import tariffs disrupt global supply chains, raise component costs for hardware and chipmakers (like AAPL and NVDA), and pressure emerging-market currencies. Capital typically rotates toward safe havens such as Gold (XAUUSD) and defensive sectors until policy clarity emerges.",
        "action_id": "Saat berita tarif memicu gap-down besar, ukur dulu apakah struktur tren jangka panjang (SMA200) masih bertahan sebelum terburu-buru menjual di harga panik.",
        "action_en": "When tariff headlines spark sharp gap-downs, check whether long-term structure (SMA200) holds before panic-selling into peak volatility."
    },

    # --- ASSET DEEP FUNDAMENTAL & CATALYST THESIS (EVERY MAJOR ASSET IN APP) ---
    {
        "id": "qa_asset_nvda",
        "category": "ASSET_THESIS",
        "symbols": ["NVDA", "AMD", "AVGO", "NDX"],
        "tags": ["nvda", "nvidia", "ai", "blackwell", "gpu", "datacenter", "semikonduktor", "chip", "prospek", "saham"],
        "q_id": "Apa faktor penggerak utama dan risiko terbesar saham NVIDIA (NVDA)?",
        "q_en": "What are the core growth drivers and main risks for NVIDIA (NVDA) stock?",
        "a_id": "Penggerak utama NVDA adalah belanja modal pusat data AI (capex hyperscaler seperti MSFT, GOOGL, AMZN, META), siklus arsitektur GPU terbaru (Blackwell/Rubin), ekosistem software CUDA yang sulit digantikan, serta gross margin di atas 70%. Risiko terbesarnya adalah perlambatan belanja capex cloud, pembatasan ekspor chip ke China, persaingan chip kustom (ASIC), serta ekspektasi valuasi yang sangat tinggi menjelang laporan keuangan.",
        "a_en": "NVDA is driven by hyperscaler AI datacenter capex (MSFT, GOOGL, AMZN, META), next-gen GPU ramps (Blackwell/Rubin), CUDA software lock-in, and 70%+ gross margins. Key risks include cloud capex digestion, export restrictions, custom ASIC competition, and elevated earnings expectations.",
        "action_id": "Karena volatilitas harian NVDA tinggi, hindari mengejar saat harga jauh di atas EMA20; manfaatkan pullback sehat ke area support EMA20/EMA50 dengan stop loss berbasis 1.5x ATR.",
        "action_en": "Given NVDA's high beta, avoid chasing far above EMA20; prefer disciplined entries on pullbacks toward EMA20/EMA50 with 1.5x ATR stop protection."
    },
    {
        "id": "qa_asset_aapl",
        "category": "ASSET_THESIS",
        "symbols": ["AAPL", "SPX", "NDX"],
        "tags": ["aapl", "apple", "iphone", "services", "buyback", "ai", "prospek", "saham"],
        "q_id": "Apa keunggulan fundamental dan katalis saham Apple (AAPL)?",
        "q_en": "What are the key fundamental strengths and catalysts for Apple (AAPL)?",
        "a_id": "Apple bertumpu pada basis lebih dari 2 miliar perangkat aktif yang menghasilkan pendapatan berulang bermargin tinggi di segmen Services (App Store, iCloud, Apple Pay), ditambah program buyback saham masif yang menopang EPS. Katalis utamanya adalah siklus upgrade perangkat berbasis AI on-device dan stabilitas pasar China.",
        "a_en": "Apple's moat rests on over 2 billion active devices fueling high-margin recurring Services revenue (App Store, iCloud, Apple Pay) alongside aggressive share buybacks that lift EPS. Core catalysts are on-device AI upgrade cycles and Greater China demand stability.",
        "action_id": "AAPL cocok sebagai jangkar defensif di portofolio teknologi AS; akumulasi bertahap saat RSI mendingin ke area 40–50 dekat SMA50/200 biasanya memberi rasio risiko-imbalan ideal.",
        "action_en": "AAPL acts as a defensive tech anchor; gradual accumulation when RSI cools into 40–50 near SMA50/200 historically offers strong risk-reward."
    },
    {
        "id": "qa_asset_msft",
        "category": "ASSET_THESIS",
        "symbols": ["MSFT", "NDX", "SPX"],
        "tags": ["msft", "microsoft", "azure", "cloud", "copilot", "ai", "enterprise", "saham"],
        "q_id": "Bagaimana prospek bisnis cloud dan AI pada saham Microsoft (MSFT)?",
        "q_en": "What drives Microsoft (MSFT) across cloud infrastructure and enterprise AI?",
        "a_id": "Microsoft menggabungkan pertumbuhan cloud Azure dengan monetisasi perangkat lunak korporasi (Microsoft 365 & Copilot) yang memiliki retensi pelanggan sangat kuat. Pasar paling mencermati laju pertumbuhan pendapatan Azure per kuartal dibandingkan besaran belanja modal (capex) infrastruktur AI.",
        "a_en": "Microsoft pairs Azure cloud expansion with sticky enterprise software monetization (Microsoft 365 & Copilot). Investors closely track quarterly Azure growth acceleration relative to heavy AI datacenter capex.",
        "action_id": "Cocok untuk strategi compounder jangka menengah-panjang (DCA); perhatikan konsistensi harga bertahan di atas EMA50 dan arus volume institusi.",
        "action_en": "Well suited for medium-to-long-term DCA compounding; monitor EMA50 trend preservation and institutional volume support."
    },
    {
        "id": "qa_asset_tsla",
        "category": "ASSET_THESIS",
        "symbols": ["TSLA", "NDX"],
        "tags": ["tsla", "tesla", "ev", "otomotif", "fsd", "robotaxi", "energi", "volatil", "saham"],
        "q_id": "Kenapa saham Tesla (TSLA) sangat volatil dan apa yang paling diperhatikan pasar?",
        "q_en": "Why is Tesla (TSLA) so volatile and what catalysts move it most?",
        "a_id": "Valuasi TSLA bukan hanya dihitung sebagai produsen mobil listrik (pengiriman kuartalan dan margin otomotif), tetapi juga opsi masa depan pada otonomi FSD/Robotaxi, penyimpanan energi (Megapack), dan robotika. Perbedaan pandangan pasar antara valuasi otomotif vs perusahaan AI membuat ayunan harga TSLA sangat lebar.",
        "a_en": "TSLA trades on both EV delivery/margin execution and high-multiple optionality in FSD autonomy, Robotaxi, Megapack energy storage, and robotics. Shifts between auto-margin reality and AI narrative drive extreme volatility.",
        "action_id": "Perkecil ukuran posisi (position sizing) saat trading TSLA karena ATR hariannya jauh di atas rata-rata S&P 500, dan selalu disiplin memasang stop loss.",
        "action_en": "Downsize position exposure on TSLA to account for elevated daily ATR and always enforce predefined stop-loss discipline."
    },
    {
        "id": "qa_asset_googl_amzn_meta",
        "category": "ASSET_THESIS",
        "symbols": ["GOOGL", "AMZN", "META", "NDX"],
        "tags": ["googl", "google", "amzn", "amazon", "meta", "aws", "cloud", "iklan", "bigtech", "saham"],
        "q_id": "Bagaimana membandingkan karakter saham big tech AS seperti GOOGL, AMZN, dan META?",
        "q_en": "How do mega-cap US tech leaders GOOGL, AMZN, and META compare fundamentally?",
        "a_id": "GOOGL menggabungkan mesin pencari, YouTube, dan Google Cloud dengan neraca kas sangat kuat; AMZN digerakkan oleh profitabilitas tinggi AWS serta efisiensi logistik e-commerce dan iklan digital; sementara META unggul pada monetisasi iklan berbasis AI di ekosistem Instagram/WhatsApp/Facebook dengan margin operasi tinggi.",
        "a_en": "GOOGL combines Search, YouTube, and Cloud with fortress cash flow; AMZN scales via high-margin AWS, retail logistics efficiency, and ad monetization; META leads in AI-optimized digital advertising across Instagram, Facebook, and WhatsApp.",
        "action_id": "Bandingkan pertumbuhan laba versus valuasi (P/E) dan momentum relatif terhadap NDX untuk memilih pemimpin tren terkuat di antara ketiganya.",
        "action_en": "Compare earnings growth, valuation multiples, and relative strength vs NDX to allocate toward the strongest trend leader."
    },
    {
        "id": "qa_asset_bbca",
        "category": "ASSET_THESIS",
        "symbols": ["BBCA", "IHSG", "USDIDR"],
        "tags": ["bbca", "bca", "bank", "casa", "dividen", "bluechip", "investasi", "ihsg", "saham"],
        "q_id": "Kenapa BBCA sering dianggap saham perbankan paling defensif di Indonesia?",
        "q_en": "Why is BBCA widely viewed as Indonesia's most defensive blue-chip bank?",
        "a_id": "BBCA memiliki rasio dana murah (CASA) tertinggi di industri perbankan Indonesia (di atas 80%), kualitas aset sangat bersih (NPL sangat rendah), serta pertumbuhan kredit dan transaksi digital yang konsisten. Meski valuasinya (PBV) selalu premium dibanding bank lain, stabilitas laba membuatnya menjadi pilihan utama investor institusi jangka panjang.",
        "a_en": "BBCA commands Indonesia's highest low-cost deposit ratio (CASA > 80%), pristine asset quality with ultra-low NPLs, and industry-leading transaction banking. Its premium PBV reflects superior earnings predictability and ROE stability.",
        "action_id": "BBCA lebih optimal untuk akumulasi bertahap (DCA) saat terjadi koreksi akibat outflow asing atau tekanan USDIDR daripada mengejar saat RSI jenuh beli.",
        "action_en": "BBCA excels as a DCA accumulation holding on foreign-outflow dips rather than chasing overbought RSI spikes."
    },
    {
        "id": "qa_asset_bbri_bmri_bbni",
        "category": "ASSET_THESIS",
        "symbols": ["BBRI", "BMRI", "BBNI", "IHSG", "USDIDR"],
        "tags": ["bbri", "bri", "bmri", "mandiri", "bbni", "bni", "bank", "bumn", "dividen", "umkm", "kredit"],
        "q_id": "Apa perbedaan karakter saham bank BUMN seperti BBRI, BMRI, dan BBNI?",
        "q_en": "How do Indonesian state-owned banks BBRI, BMRI, and BBNI differ?",
        "a_id": "BBRI fokus pada segmen mikro & UMKM dengan NIM tinggi serta dividend yield besar, tetapi lebih sensitif terhadap kenaikan biaya pencadangan (CoC) saat daya beli melemah. BMRI unggul di kredit korporasi & wholesale dengan pertumbuhan transaksi Livin'/Kopra yang solid, sedangkan BBNI fokus pada restrukturisasi portofolio korporasi dan valuasi lebih murah.",
        "a_en": "BBRI specializes in high-margin micro/MSME lending with generous dividends but higher sensitivity to credit costs during economic slowdowns. BMRI leads in corporate/wholesale banking with strong digital execution, while BBNI emphasizes corporate portfolio quality at discounted multiples.",
        "action_id": "Pantau tren Cost of Credit (CoC) dan NPL kuartalan serta arus dana asing; BMRI cenderung lebih tahan banting di fase suku bunga ketat, sedangkan BBRI menarik saat kualitas kredit mikro mulai pulih.",
        "action_en": "Watch quarterly Cost of Credit (CoC) and foreign flows; BMRI tends to hold up better in tight-rate regimes, while BBRI offers sharp recovery torque when micro credit stabilizes."
    },
    {
        "id": "qa_asset_tlkm_asii_adro_antm",
        "category": "ASSET_THESIS",
        "symbols": ["TLKM", "ASII", "ADRO", "ANTM", "AMMN", "IHSG"],
        "tags": ["tlkm", "telkom", "asii", "astra", "adro", "adaro", "antm", "antam", "komoditas", "dividen", "nikel", "emas"],
        "q_id": "Apa katalis utama saham non-bank IDX seperti TLKM, ASII, ADRO, dan ANTM?",
        "q_en": "What drives major non-bank IDX stocks like TLKM, ASII, ADRO, and ANTM?",
        "a_id": "TLKM digerakkan oleh ARPU seluler Telkomsel, ekspansi fixed broadband IndiHome, dan bisnis data center; ASII bergantung pada penjualan otomotif nasional, pembiayaan, serta kontribusi batubara/alat berat UNTR; ADRO mengikuti siklus harga batubara global dan dividen jumbo; sedangkan ANTM sangat berkorelasi dengan harga emas dunia (XAUUSD) dan nikel.",
        "a_en": "TLKM depends on mobile ARPU, broadband scale, and datacenter monetization; ASII tracks Indonesian auto demand, financing, and UNTR mining earnings; ADRO tracks global coal benchmarks and dividend payouts; ANTM closely mirrors global gold (XAUUSD) and nickel prices.",
        "action_id": "Untuk emiten komoditas seperti ADRO dan ANTM, selalu cocokkan teknikal sahamnya dengan grafik harga komoditas acuannya sebelum mengambil posisi.",
        "action_en": "For commodity names like ADRO and ANTM, always confirm stock price action against the underlying global commodity trend."
    },
    {
        "id": "qa_asset_btc",
        "category": "ASSET_THESIS",
        "symbols": ["BTC", "ETH", "SOL", "SPX", "DXY"],
        "tags": ["btc", "bitcoin", "kripto", "crypto", "etf", "halving", "likuiditas", "volatilitas"],
        "q_id": "Apa faktor utama yang menggerakkan harga Bitcoin (BTC) saat ini?",
        "q_en": "What are the primary market drivers of Bitcoin (BTC)?",
        "a_id": "Bitcoin sangat dipengaruhi oleh arus masuk bersih Spot Bitcoin ETF institusional, likuiditas global (M2 & arah suku bunga The Fed), dinamika pasokan pasca-halving, serta sentimen risk-on pasar teknologi AS (korelasi dengan NDX). Karena pasar buka 24/7 dan memakai leverage derivatif besar, likuidasi massal sering memperlebar ayunan harga jangka pendek.",
        "a_en": "Bitcoin is driven by spot ETF institutional net flows, global liquidity (M2 and Fed policy), post-halving supply scarcity, and US tech risk appetite. Because crypto trades 24/7 with high derivatives leverage, liquidation cascades frequently amplify short-term swings.",
        "action_id": "Gunakan porsi portofolio terukur (misal 5–15% sesuai profil risiko), terapkan DCA saat koreksi ke support kuat, dan hindari leverage berlebihan saat volatilitas ATR melonjak.",
        "action_en": "Cap allocation prudently (e.g., 5–15% by risk profile), prefer staged DCA near major support, and avoid excessive leverage during ATR expansion."
    },
    {
        "id": "qa_asset_eth_sol",
        "category": "ASSET_THESIS",
        "symbols": ["ETH", "SOL", "BTC"],
        "tags": ["eth", "ethereum", "sol", "solana", "altcoin", "defi", "staking", "kripto", "crypto"],
        "q_id": "Apa perbedaan Ethereum (ETH) dan Solana (SOL) serta hubungannya dengan Bitcoin?",
        "q_en": "How do Ethereum (ETH) and Solana (SOL) compare, and how do they relate to Bitcoin?",
        "a_id": "Ethereum (ETH) adalah tulang punggung smart contract institusional, DeFi, stablecoin, dan tokenisasi aset dunia nyata (RWA) dengan ekosistem Layer-2 besar. Solana (SOL) unggul pada kecepatan transaksi tinggi dan biaya sangat murah yang mendorong aktivitas ritel dan DEX. Keduanya cenderung memiliki beta lebih tinggi dari BTC: naik lebih kencang saat altseason, tetapi turun lebih dalam saat BTC koreksi.",
        "a_en": "Ethereum anchors institutional smart contracts, DeFi, stablecoins, and RWA tokenization alongside its Layer-2 ecosystem. Solana excels in ultra-fast, low-fee throughput for high-velocity retail and DEX activity. Both carry higher beta than BTC—outperforming in risk-on phases and dropping sharper during drawdowns.",
        "action_id": "Pantau dominasi BTC (BTC.D) dan tren ETH/BTC; altcoin seperti ETH dan SOL biasanya reli paling sehat saat BTC bergerak stabil atau menguat terukur.",
        "action_en": "Watch BTC stability before sizing into higher-beta ETH and SOL; altcoins sustain cleanest breakouts when BTC trends steadily without sudden crashes."
    },
    {
        "id": "qa_asset_spx_ndx",
        "category": "ASSET_THESIS",
        "symbols": ["SPX", "NDX", "DJI"],
        "tags": ["spx", "sp500", "ndx", "nasdaq", "dji", "dow", "indeks", "amerika", "wallstreet", "etf"],
        "q_id": "Apa perbedaan indeks S&P 500 (SPX), Nasdaq 100 (NDX), dan Dow Jones (DJI)?",
        "q_en": "What is the difference between the S&P 500 (SPX), Nasdaq 100 (NDX), and Dow Jones (DJI)?",
        "a_id": "S&P 500 (SPX) mencerminkan 500 perusahaan publik terbesar AS lintas 11 sektor sehingga menjadi barometer paling representatif untuk pasar saham global. Nasdaq 100 (NDX) sangat terkonsentrasi pada teknologi, semikonduktor, dan pertumbuhan tinggi sehingga lebih sensitif terhadap suku bunga. Dow Jones (DJI) berisi 30 emiten blue-chip mapan berkarakter lebih defensif.",
        "a_en": "The S&P 500 (SPX) tracks 500 leading US companies across 11 sectors as the core global equity benchmark. Nasdaq 100 (NDX) concentrates on high-growth tech and semiconductors with higher rate sensitivity, while Dow Jones (DJI) holds 30 mature blue-chip industrial and financial leaders.",
        "action_id": "Gunakan perbandingan kekuatan NDX vs SPX untuk membaca selera risiko: jika NDX mengungguli SPX, pasar sedang mode risk-on pro-pertumbuhan.",
        "action_en": "Track NDX relative strength vs SPX to gauge risk appetite: NDX leadership signals pro-growth risk-on breadth."
    },

    # --- TECHNICAL ANALYSIS & CHART PATTERN MASTERY ---
    {
        "id": "qa_tech_rsi",
        "category": "TECHNICAL_EDU",
        "symbols": [],
        "tags": ["rsi", "overbought", "oversold", "jenuh", "beli", "jual", "divergence", "momentum", "indikator"],
        "q_id": "Bagaimana cara membaca indikator RSI 14 secara benar agar tidak terjebak sinyal palsu?",
        "q_en": "How do you read RSI 14 properly without falling for false overbought/oversold signals?",
        "a_id": "Kesalahan paling umum pemula adalah langsung menjual saat RSI di atas 70 atau langsung membeli saat RSI di bawah 30. Dalam uptrend kuat, RSI bisa bertahan lama di zona 60–80 (tanda momentum sehat, bukan otomatis turun). Cara paling efektif adalah menggabungkan RSI dengan struktur tren EMA20/50 serta mencari Bullish/Bearish Divergence (harga mencetak low baru tetapi RSI mencetak higher low).",
        "a_en": "A common mistake is blindly selling above RSI 70 or buying below 30. In strong uptrends, RSI stays elevated between 60–80 as healthy momentum. Combine RSI with EMA20/50 trend structure and prioritize Bullish/Bearish Divergences at key support or resistance.",
        "action_id": "Di tren naik (harga > EMA50), area RSI 42–50 sering menjadi titik pullback paling aman; di tren turun, tunggu konfirmasi candle reversal + divergence sebelum masuk.",
        "action_en": "In uptrends (price > EMA50), RSI cooling to 42–50 marks high-probability pullback zones; in downtrends, wait for reversal confirmation plus divergence."
    },
    {
        "id": "qa_tech_ema_golden_cross",
        "category": "TECHNICAL_EDU",
        "symbols": [],
        "tags": ["ema", "sma", "ema20", "ema50", "sma200", "golden", "cross", "death", "tren", "trend"],
        "q_id": "Apa fungsi EMA 20, EMA 50, SMA 200, dan Golden Cross dalam menentukan tren?",
        "q_en": "How do EMA 20, EMA 50, SMA 200, and Golden Cross define market trend structure?",
        "a_id": "EMA 20 mengukur momentum jangka pendek dan sering berfungsi sebagai support dinamis saat tren kuat. EMA 50 menggambarkan tren menengah, sementara SMA 200 menjadi batas psikologis institusi antara bull market dan bear market. Golden Cross terjadi saat EMA 50 memotong ke atas SMA 200 (konfirmasi pergeseran tren besar ke bullish), sedangkan Death Cross sebaliknya.",
        "a_en": "EMA 20 tracks short-term momentum and acts as dynamic trend support; EMA 50 captures medium-term direction; SMA 200 separates institutional bull and bear regimes. A Golden Cross (EMA 50 crossing above SMA 200) confirms structural bullish alignment.",
        "action_id": "Alignment paling sehat adalah Harga > EMA20 > EMA50 > SMA200 dengan kemiringan mengarah ke atas; hindari mengejar jika jarak harga dari EMA20 sudah melebar lebih dari 2x ATR.",
        "action_en": "The healthiest alignment is Price > EMA20 > EMA50 > SMA200 sloping upward; avoid chasing when price stretches more than 2x ATR above EMA20."
    },
    {
        "id": "qa_tech_macd",
        "category": "TECHNICAL_EDU",
        "symbols": [],
        "tags": ["macd", "histogram", "signal", "crossover", "momentum", "indikator"],
        "q_id": "Bagaimana cara menggunakan indikator MACD untuk konfirmasi entry dan exit?",
        "q_en": "How should traders use MACD crossovers and histograms for entry and exit confirmation?",
        "a_id": "MACD mengukur percepatan momentum antara EMA 12 dan EMA 26. Crossover bullish (garis MACD memotong ke atas Signal Line) jauh lebih akurat jika terjadi di dekat atau di atas garis nol pada struktur uptrend, disertai histogram yang mulai membesar. Jika histogram mengecil saat harga masih naik, itu peringatan dini bahwa tenaga beli mulai melemah.",
        "a_en": "MACD measures momentum acceleration between EMA 12 and EMA 26. Bullish crossovers above or near the zero line within an uptrend carry the highest reliability, especially with expanding histogram bars. Shrinking histograms during rising prices warn of fading buying power.",
        "action_id": "Gunakan MACD sebagai konfirmator kedua setelah struktur harga dan volume, bukan sinyal tunggal di pasar sideways yang mendatar.",
        "action_en": "Use MACD as secondary momentum confirmation alongside price structure and volume rather than a standalone signal in choppy sideways ranges."
    },
    {
        "id": "qa_tech_bollinger_squeeze",
        "category": "TECHNICAL_EDU",
        "symbols": [],
        "tags": ["bollinger", "bands", "squeeze", "volatilitas", "breakout", "ekspansi"],
        "q_id": "Apa arti Bollinger Band Squeeze dan bagaimana cara memanfaatkannya?",
        "q_en": "What does a Bollinger Band Squeeze mean and how do you trade it?",
        "a_id": "Bollinger Band Squeeze terjadi ketika pita atas dan pita bawah menyempit drastis karena volatilitas pasar sedang sangat rendah (fase konsolidasi energi). Secara historis, periode tenang ekstrem hampir selalu diikuti ledakan pergerakan arah besar (volatility expansion), baik ke atas maupun ke bawah.",
        "a_en": "A Bollinger Band Squeeze occurs when the upper and lower bands contract tightly during compressed volatility. Historically, extreme compression precedes sharp directional expansion—either up or down.",
        "action_id": "Jangan menebak arah sebelum tembus; tunggu candle harian ditutup tegas di luar pita atas/bawah dengan lonjakan volume minimal 1.5x rata-rata 20 hari (VMA20).",
        "action_en": "Do not guess direction early; wait for a decisive candle close outside the bands backed by volume above 1.5x VMA20."
    },
    {
        "id": "qa_tech_bull_trap",
        "category": "TECHNICAL_EDU",
        "symbols": [],
        "tags": ["bull", "trap", "false", "breakout", "jebakan", "volume", "wick", "resistance"],
        "q_id": "Apa itu Bull Trap / False Breakout dan bagaimana ciri-ciri untuk menghindarinya?",
        "q_en": "What is a Bull Trap (False Breakout) and how can you spot and avoid it?",
        "a_id": "Bull Trap terjadi ketika harga sempat menembus area resistance sehingga memicu pembeli FOMO masuk, tetapi tekanan jual besar langsung mendorong harga kembali tutup di bawah resistance. Ciri khasnya adalah lonjakan breakout dengan volume tipis, sumbu atas (upper wick) panjang, RSI bearish divergence, atau ketidakselarasan antara harga naik dan berita/arus dana melemah.",
        "a_en": "A Bull Trap happens when price briefly pierces resistance, luring FOMO buyers before heavy supply forces a close back below resistance. Key red flags include weak breakout volume, long upper rejection wicks, RSI bearish divergence, or weak underlying order flow.",
        "action_id": "Tunggu konfirmasi penutupan candle (bukan sekadar sentuhan intraday) di atas resistance dengan volume >1.5x VMA20, atau tunggu retest support baru yang berhasil bertahan.",
        "action_en": "Wait for a confirmed candle close above resistance on >1.5x VMA20 volume, or enter on a clean retest of broken resistance holding as support."
    },
    {
        "id": "qa_tech_support_resistance_fib",
        "category": "TECHNICAL_EDU",
        "symbols": [],
        "tags": ["support", "resistance", "fibonacci", "retracement", "pivot", "zona", "entry", "target"],
        "q_id": "Bagaimana cara menentukan area Support, Resistance, dan Fibonacci yang akurat?",
        "q_en": "How do you identify high-probability Support, Resistance, and Fibonacci zones?",
        "a_id": "Support dan Resistance terbaik adalah zona (bukan satu angka presisi mati) di mana harga berulang kali memantul dengan volume tinggi. Level Fibonacci Retracement 38.2%, 50%, dan 61.8% menjadi jauh lebih kuat jika berhimpitan (confluence) dengan EMA20/EMA50 atau swing high/low sebelumnya.",
        "a_en": "The strongest Support and Resistance levels are zones—not single exact ticks—where heavy volume repeatedly reversed price. Fibonacci 38.2%, 50%, and 61.8% retracements gain major reliability when aligned in confluence with EMA20/EMA50 or prior swing pivots.",
        "action_id": "Letakkan Stop Loss sedikit di bawah zona support (beri ruang napas 0.5–1.0x ATR) agar tidak mudah tersapu noise intraday.",
        "action_en": "Place Stop Loss slightly below the support zone (adding 0.5–1.0x ATR buffer) so normal intraday noise does not prematurely trigger exits."
    },
    {
        "id": "qa_tech_volume_smartmoney",
        "category": "TECHNICAL_EDU",
        "symbols": [],
        "tags": ["volume", "obv", "mfi", "smart", "money", "akumulasi", "distribusi", "bandar", "institusi"],
        "q_id": "Bagaimana cara membaca Volume, OBV, dan fase Akumulasi vs Distribusi?",
        "q_en": "How do you read Volume, OBV, and Accumulation vs Distribution phases?",
        "a_id": "Harga bisa digerakkan sementara, tetapi volume besar menunjukkan jejak likuiditas institusi. Fase Akumulasi ditandai harga bergerak mendatar dekat support sementara OBV (On-Balance Volume) mulai menanjak pelan. Sebaliknya, fase Distribusi terlihat saat harga tertahan di puncak dengan volume besar namun gagal mencetak kenaikan lanjutan.",
        "a_en": "Volume reveals institutional conviction behind price moves. Accumulation shows sideways consolidation near support while OBV quietly climbs; Distribution appears when heavy volume churns near highs without sustained upward progress.",
        "action_id": "Prioritaskan sinyal beli saat harga menembus resistance dengan volume di atas 1.5x VMA20 dan garis OBV mengarah naik.",
        "action_en": "Favor buy breakouts where volume exceeds 1.5x VMA20 and OBV confirms with higher highs."
    },
    {
        "id": "qa_tech_candlestick",
        "category": "TECHNICAL_EDU",
        "symbols": [],
        "tags": ["candlestick", "candle", "engulfing", "hammer", "doji", "shooting", "star", "pola", "pattern"],
        "q_id": "Pola candlestick apa yang paling akurat untuk sinyal pembalikan arah?",
        "q_en": "Which candlestick reversal patterns are most reliable in live trading?",
        "a_id": "Pola candlestick paling andal adalah Bullish/Bearish Engulfing, Hammer/Pin Bar dengan ekor penolakan panjang, serta Morning/Evening Star—namun HANYA jika muncul tepat di zona Support/Resistance penting dan dikonfirmasi volume tinggi. Pola candle yang muncul di tengah ruang kosong (no-man's-land) memiliki tingkat kegagalan tinggi.",
        "a_en": "The most reliable reversal candles are Bullish/Bearish Engulfing, long-wick Hammer/Pin Bars, and Morning/Evening Stars—but ONLY at major Support/Resistance zones backed by elevated volume. Patterns in mid-range chop fail frequently.",
        "action_id": "Selalu baca konteks tren dan lokasi support/resistance terlebih dahulu sebelum bereaksi terhadap satu bentuk candlestick.",
        "action_en": "Always evaluate macro trend context and key support/resistance location before acting on any single candle pattern."
    },
    {
        "id": "qa_tech_atr_volatility",
        "category": "TECHNICAL_EDU",
        "symbols": [],
        "tags": ["atr", "volatilitas", "stop", "loss", "stoploss", "range", "risiko"],
        "q_id": "Apa itu indikator ATR 14 dan mengapa penting untuk menentukan Stop Loss?",
        "q_en": "What is ATR 14 and why is it essential for setting Stop Loss?",
        "a_id": "ATR (Average True Range) 14 mengukur rata-rata rentang fluktuasi harga harian suatu aset. Memasang Stop Loss terlalu rapat (di bawah 0.6x–0.8x ATR) membuat posisi mudah terkena cut loss hanya karena ayunan normal harian, meskipun arah tren sebenarnya sudah benar.",
        "a_en": "ATR (Average True Range) 14 measures an asset's normal daily price swing. Setting Stop Loss tighter than 0.6x–0.8x ATR frequently gets stopped out by ordinary intraday noise even when your directional call is right.",
        "action_id": "Gunakan jarak Stop Loss sehat sekitar 1.2x hingga 2.0x ATR dari area entry, lalu sesuaikan jumlah lot/unit agar total risiko tetap di bawah 1%–2% modal.",
        "action_en": "Place Stop Loss roughly 1.2x–2.0x ATR away from entry, then size units down so total account risk stays within 1%–2%."
    },

    # --- RISK MANAGEMENT, PORTFOLIO & STRATEGY ---
    {
        "id": "qa_risk_position_sizing",
        "category": "RISK_STRATEGY",
        "symbols": [],
        "tags": ["risiko", "risk", "management", "position", "sizing", "stop", "loss", "stoploss", "boncos", "modal", "lot", "rrr", "kelly"],
        "q_id": "Bagaimana cara mengatur Risk Management, Position Sizing, dan Risk-Reward Ratio agar modal aman?",
        "q_en": "How do you manage Risk, Position Sizing, and Risk-Reward Ratio to protect capital?",
        "a_id": "Aturan emas profesional adalah membatasi risiko kerugian maksimal 1% hingga 2% dari total ekuitas per transaksi. Rumus ukuran posisi: Jumlah Unit = (Modal x %Risiko) / (Harga Entry - Harga Stop Loss). Pastikan rasio Risk-Reward minimal 1:2 sehingga dengan tingkat kemenangan 45% saja portofolio tetap bertumbuh positif secara matematis.",
        "a_en": "The professional rule is risking no more than 1%–2% of total account equity per trade. Position size equals (Account Equity × Risk%) / (Entry − Stop Loss). Requiring at least a 1:2 Risk-Reward Ratio lets a portfolio compound profitably even with a 45% win rate.",
        "action_id": "Gunakan tab Kalkulator Risiko di aplikasi ini sebelum order: masukkan Entry, Stop Loss berbasis ATR, dan Target TP agar lot ideal langsung terhitung otomatis.",
        "action_en": "Use the app's Risk Calculator before entering: plug in Entry, ATR-aligned Stop Loss, and Target TP to size positions automatically."
    },
    {
        "id": "qa_strategy_dca_vs_trading",
        "category": "RISK_STRATEGY",
        "symbols": [],
        "tags": ["dca", "investasi", "trading", "swing", "cicil", "lump", "sum", "strategi", "pemula"],
        "q_id": "Lebih baik strategi Investasi DCA (cicil rutin) atau Swing Trading?",
        "q_en": "Should I use DCA Investing or Swing Trading?",
        "a_id": "DCA (Dollar-Cost Averaging) cocok untuk aset fundamental kuat jangka panjang (seperti SPX, BBCA, NVDA, XAUUSD, BTC) karena meratakan harga beli tanpa stres memantau layar tiap jam. Swing Trading cocok untuk menangkap gelombang 3 hari hingga beberapa minggu pada aset bervolume tinggi dengan aturan Stop Loss dan Take Profit yang disiplin.",
        "a_en": "DCA (Dollar-Cost Averaging) fits strong long-term compounders (SPX, BBCA, NVDA, XAUUSD, BTC), smoothing entry prices without screen stress. Swing Trading targets multi-day to multi-week momentum waves on liquid assets using strict Stop Loss and Take Profit rules.",
        "action_id": "Kombinasi paling sehat bagi mayoritas investor adalah model Core-Satellite: 70%–80% dana di portofolio investasi inti (DCA) dan 20%–30% untuk swing trading terukur.",
        "action_en": "A balanced Core-Satellite split works best for most investors: 70%–80% in long-term DCA core holdings and 20%–30% in disciplined swing trades."
    },
    {
        "id": "qa_portfolio_rebalance",
        "category": "RISK_STRATEGY",
        "symbols": [],
        "tags": ["rebalancing", "rebalance", "portofolio", "alokasi", "bobot", "diversifikasi", "drift"],
        "q_id": "Kapan waktu terbaik melakukan Rebalancing Portofolio dan apa manfaatnya?",
        "q_en": "When should you rebalance a portfolio and why does it matter?",
        "a_id": "Rebalancing dilakukan ketika bobot suatu aset menyimpang (drift) cukup jauh dari target awal—misalnya lebih dari 5%—atau secara berkala tiap kuartal. Mekanisme ini secara otomatis mendisiplinkan investor untuk mengambil sebagian profit dari aset yang sudah naik terlalu tinggi (overweight) dan memindahkannya ke aset berkualitas yang sedang tertinggal (underweight).",
        "a_en": "Rebalancing is triggered when an asset drifts meaningfully from its target weight (typically >5%) or on a quarterly schedule. It systematically trims winners that grew overweight and reallocates into high-quality underweight assets without emotional guesswork.",
        "action_id": "Saat volatilitas pasar tinggi, jalankan rebalancing secara bertahap (2–3 tranche) seperti rekomendasi di tab Portofolio agar terhindar dari timing ekstrem.",
        "action_en": "During high market volatility, execute rebalances in 2–3 staged tranches as guided in the Portfolio tab to smooth execution."
    },
    {
        "id": "qa_fear_greed",
        "category": "RISK_STRATEGY",
        "symbols": [],
        "tags": ["fear", "greed", "ekstrem", "sentimen", "panik", "fomo", "psikologi", "crash", "koreksi"],
        "q_id": "Bagaimana cara memanfaatkan Fear & Greed Index saat pasar panik atau terlalu euforia?",
        "q_en": "How should you use the Fear & Greed Index during extreme panic or euphoria?",
        "a_id": "Fear & Greed Index adalah indikator sentimen kontrarian. Saat skor jatuh ke Extreme Fear (<25), kepanikan sering menciptakan diskon valuasi pada aset berkualitas (peluang akumulasi bertahap, bukan all-in sekaligus). Saat skor menembus Extreme Greed (>75), ruang koreksi jangka pendek membesar sehingga bijak menaikkan trailing stop dan mengamankan sebagian profit.",
        "a_en": "The Fear & Greed Index is a contrarian gauge. Extreme Fear (<25) often creates quality entry discounts for staged accumulation, whereas Extreme Greed (>75) signals stretched positioning where tightening trailing stops and harvesting partial gains pays off.",
        "action_id": "Jangan pernah melawan tren jatuh pisau tanpa konfirmasi support saat Extreme Fear; gunakan cicilan bertahap (3 lapis) di zona support kuat.",
        "action_en": "Never catch falling knives all at once in Extreme Fear; scale in across 3 tranches near confirmed support zones."
    },
    {
        "id": "qa_market_crash_plan",
        "category": "RISK_STRATEGY",
        "symbols": ["SPX", "IHSG", "BTC", "XAUUSD"],
        "tags": ["crash", "anjlok", "turun", "tajam", "nyangkut", "cutloss", "panik", "bear", "market"],
        "q_id": "Apa yang harus dilakukan jika pasar saham atau kripto tiba-tiba anjlok tajam?",
        "q_en": "What should you do when stocks or crypto suddenly drop sharply?",
        "a_id": "Pertama, evaluasi apakah penurunan dipicu sentimen makro sementara atau kerusakan fundamental perusahaan. Kedua, cek apakah posisi Anda adalah trading jangka pendek (patuhi Stop Loss tanpa tawar-menawar) atau investasi jangka panjang (hindari panic selling di dasar volatilitas jika fundamental masih solid). Ketiga, pastikan cadangan kas dan aset defensif seperti emas tetap menjaga stabilitas psikologi.",
        "a_en": "First, separate temporary macro selloffs from permanent fundamental impairment. Second, enforce Stop Loss strictly on short-term trades while avoiding panic-selling fundamentally strong long-term holdings at peak fear. Third, rely on cash buffers and defensive hedges like Gold to stay objective.",
        "action_id": "Hindari averaging down membabi-buta pada aset yang jebol SMA200 dengan volume distribusi besar; tunggu terbentuknya base konsolidasi terlebih dahulu.",
        "action_en": "Avoid blindly averaging down into assets breaking below SMA200 on heavy distribution volume; wait for a stabilizing base first."
    },
    {
        "id": "qa_compare_gold_vs_btc",
        "category": "COMPARISON",
        "symbols": ["XAUUSD", "BTC"],
        "tags": ["emas", "xauusd", "btc", "bitcoin", "bandingkan", "perbandingan", "lindung", "nilai", "inflasi"],
        "q_id": "Bagaimana perbandingan Emas (XAUUSD) vs Bitcoin (BTC) sebagai lindung nilai portofolio?",
        "q_en": "How do Gold (XAUUSD) and Bitcoin (BTC) compare as portfolio hedges?",
        "a_id": "Emas (XAUUSD) adalah pelindung nilai klasik bervolatilitas moderat dengan rekam jejak ribuan tahun dan permintaan stabil dari bank sentral saat krisis geopolitik. Bitcoin (BTC) memiliki pasokan tetap 21 juta dengan potensi imbal hasil jauh lebih tinggi saat likuiditas global melonggar, tetapi volatilitasnya 3–4 kali lebih besar dan sering bergerak searah saham teknologi saat pasar panik.",
        "a_en": "Gold (XAUUSD) is a lower-volatility defensive hedge backed by central-bank demand during geopolitical and rate stress. Bitcoin (BTC) offers fixed 21M supply and asymmetric upside during global liquidity expansion, but carries 3–4x higher volatility and high-beta correlation during equity selloffs.",
        "action_id": "Banyak portofolio modern tidak memilih salah satu, melainkan menggabungkan keduanya (misal porsi emas lebih besar untuk stabilitas dan porsi BTC terukur untuk pertumbuhan asimetris).",
        "action_en": "Rather than choosing only one, many portfolios blend a larger defensive Gold sleeve with a measured BTC growth sleeve."
    },
    {
        "id": "qa_compare_stocks_vs_gold",
        "category": "COMPARISON",
        "symbols": ["SPX", "IHSG", "XAUUSD"],
        "tags": ["saham", "emas", "xauusd", "spx", "ihsg", "bandingkan", "investasi", "diversifikasi"],
        "q_id": "Lebih menguntungkan investasi Saham atau Emas untuk jangka panjang?",
        "q_en": "Is investing in Equities or Gold better for long-term wealth building?",
        "a_id": "Saham unggulan dan indeks luas (SPX, IHSG blue-chip) menghasilkan arus kas produktif, pertumbuhan laba, dan dividen sehingga unggul membangun kekayaan jangka panjang saat ekonomi tumbuh. Emas unggul menjaga daya beli terhadap inflasi, pelemahan mata uang, dan guncangan krisis ketika saham sedang koreksi.",
        "a_en": "Quality equities and broad indices generate productive earnings growth and dividends, compounding faster during expansions. Gold preserves purchasing power against inflation, currency debasement, and crisis drawdowns.",
        "action_id": "Gabungkan saham sebagai mesin pertumbuhan utama dengan 10%–20% alokasi emas sebagai peredam drawdown portofolio.",
        "action_en": "Combine equities as the core compounding engine with a 10%–20% Gold allocation to cushion portfolio drawdowns."
    },
    {
        "id": "qa_app_scoring_methodology",
        "category": "METHODOLOGY",
        "symbols": [],
        "tags": ["algoritma", "skor", "hitung", "perhitungan", "metode", "cara", "kerja", "pilar", "gemma", "arima", "lstm", "transformer", "teknikal"],
        "q_id": "Bagaimana cara kerja algoritma perhitungan skor teknikal, proyeksi candlestick, dan verifikasi Gemma di aplikasi ini?",
        "q_en": "How do technical scoring, candlestick projection, and Gemma verification work in this app?",
        "a_id": "Skor Teknikal (0–100) dihitung deterministik dari 5 pilar: Tren (30 poin: EMA20/50/SMA200 & Golden Cross), Momentum (20 poin: RSI, MACD, Stochastic), Aksi Harga (20 poin: Support/Resistance, Fibonacci, Bollinger, Pola Candlestick), Volume (15 poin: VMA20, OBV, MFI), dan Risk-Reward (15 poin). Proyeksi candlestick menggabungkan ARIMA, Prophet, Regresi Polinomial, Random Forest, XGBoost, LSTM, dan Transformer, lalu Gemma-LM memverifikasi konsistensi peluang, bull-trap, serta divergensi harga vs berita.",
        "a_en": "Technical Score (0–100) is deterministically summed across 5 pillars: Trend (30 pts), Momentum (20 pts), Price Action (20 pts), Volume (15 pts), and Risk-Reward (15 pts). Candlestick projection ensembles ARIMA, Prophet, Polynomial Regression, Random Forest, XGBoost, LSTM, and Transformer, while Gemma-LM audits probability consistency, bull traps, and price-vs-news divergence.",
        "action_id": "Karena seluruh perhitungan inti memakai jendela candle OHLCV terkanonisasi, skor teknikal dan konsensus sinyal dijamin 100% identik meski APK dipindahkan ke perangkat lain.",
        "action_en": "Because core calculations run on canonicalized OHLCV windows, scores and consensus signals remain 100% identical across every device."
    },
    {
        "id": "qa_forex_eurusd_usdjpy",
        "category": "ASSET_THESIS",
        "symbols": ["EURUSD", "USDJPY", "GBPUSD", "DXY"],
        "tags": ["forex", "eurusd", "usdjpy", "gbpusd", "yen", "euro", "boj", "ecb", "carry", "trade"],
        "q_id": "Apa penggerak utama pasangan mata uang utama seperti EURUSD dan USDJPY?",
        "q_en": "What drives major forex pairs like EURUSD and USDJPY?",
        "a_id": "Pasangan forex utama digerakkan oleh selisih suku bunga (interest rate differential) antar bank sentral. EURUSD mengikuti divergensi kebijakan The Fed vs ECB serta data inflasi Eropa-AS, sedangkan USDJPY sangat sensitif terhadap selisih yield US10Y vs obligasi Jepang (JGB), kebijakan Bank of Japan (BoJ), dan risiko unwind carry trade global.",
        "a_en": "Major FX pairs track central-bank interest-rate differentials. EURUSD follows Fed vs ECB policy and inflation spreads, while USDJPY is heavily driven by US10Y-JGB yield spreads, Bank of Japan policy shifts, and global carry-trade unwinds.",
        "action_id": "Perhatikan sesi overlap London–New York untuk likuiditas forex terbaik dan hindari membuka posisi besar sesaat sebelum pengumuman bank sentral.",
        "action_en": "Trade major FX during the London–New York overlap for tightest spreads and avoid over-sizing right ahead of central-bank meetings."
    },
    {
        "id": "qa_premarket_afterhours",
        "category": "TECHNICAL_EDU",
        "symbols": ["SPX", "NDX", "NVDA", "AAPL"],
        "tags": ["premarket", "pre", "market", "afterhours", "after", "hours", "jam", "bursa", "gap", "likuiditas"],
        "q_id": "Apa bedanya sesi Pre-Market, Open Market, dan After-Hours di bursa saham AS?",
        "q_en": "What is the difference between Pre-Market, Regular Open Market, and After-Hours sessions?",
        "a_id": "Regular Open Market (09:30–16:00 ET) adalah sesi utama dengan likuiditas terdalam dan spread paling sempit. Pre-Market dan After-Hours sering menunjukkan lonjakan harga tajam setelah rilis laporan keuangan (earnings) atau data makro, tetapi volumenya jauh lebih tipis sehingga rawan pergerakan palsu (gap fade) saat pasar reguler dibuka.",
        "a_en": "Regular Open Market (09:30–16:00 ET) provides deepest liquidity and tightest spreads. Pre-Market and After-Hours react immediately to earnings and macro prints, but thin order books mean initial moves often retrace once regular market volume enters.",
        "action_id": "Gunakan pergerakan pre-market sebagai panduan awal sentimen, lalu tunggu konfirmasi 15–30 menit pertama setelah Open Market sebelum mengambil keputusan besar.",
        "action_en": "Treat pre-market moves as an early sentiment clue, then wait for the first 15–30 minutes of regular session confirmation."
    },
    {
        "id": "qa_dividend_investing",
        "category": "RISK_STRATEGY",
        "symbols": ["BBCA", "BBRI", "BMRI", "ADRO", "TLKM", "ASII"],
        "tags": ["dividen", "dividend", "yield", "cum", "date", "ex", "date", "trap", "pasif"],
        "q_id": "Bagaimana menghindari Dividend Trap saat berburu saham dividen tinggi?",
        "q_en": "How do you avoid a Dividend Trap when buying high-yield dividend stocks?",
        "a_id": "Dividend Trap terjadi ketika investor membeli tepat sebelum Cum Date demi yield besar, tetapi harga saham anjlok lebih dalam dari nilai dividen saat Ex Date karena laba perusahaan sedang menurun atau rasio pembagian (payout ratio) tidak berkelanjutan. Pilih emiten yang pertumbuhan arus kas bebasnya konsisten dan akumulasi jauh sebelum euforia Cum Date.",
        "a_en": "A Dividend Trap occurs when buyers chase high yields right before Cum Date only to suffer an Ex-Date drop deeper than the payout due to shrinking earnings or unsustainable payout ratios. Focus on durable free-cash-flow growers and accumulate well ahead of Cum Date.",
        "action_id": "Periksa tren laba bersih 3 tahun terakhir dan Payout Ratio sehat (<75% untuk non-REIT), bukan sekadar angka Dividend Yield tertinggi.",
        "action_en": "Verify multi-year earnings consistency and sustainable payout ratios rather than chasing the highest headline dividend yield."
    },
    {
        "id": "qa_earnings_season",
        "category": "MACRO_CAUSAL",
        "symbols": ["NVDA", "AAPL", "MSFT", "GOOGL", "AMZN", "META", "TSLA"],
        "tags": ["earnings", "laporan", "keuangan", "kuartal", "eps", "revenue", "guidance", "beat", "miss"],
        "q_id": "Kenapa saham kadang malah turun meski laporan keuangan (earnings) mengalahkan ekspektasi?",
        "q_en": "Why do stocks sometimes drop even after beating quarterly earnings estimates?",
        "a_id": "Pasar saham selalu menilai masa depan (forward-looking). Meskipun EPS dan pendapatan kuartal lalu beat konsensus, harga bisa turun jika panduan kuartal berikutnya (forward guidance) melambat, margin kotor menyempit, atau saham sudah naik terlalu kencang sebelumnya ('buy the rumor, sell the news').",
        "a_en": "Markets are forward-looking. Even when historical EPS and revenue beat consensus, shares sell off if forward guidance slows, margins compress, or perfection was already priced in ('buy the rumor, sell the news').",
        "action_id": "Jangan pertaruhkan porsi besar tepat sebelum rilis earnings (risiko gap tak terkendali); jauh lebih aman masuk setelah arah reaksi pasar pasca-earnings terkonfirmasi.",
        "action_en": "Avoid oversized binary bets right into earnings; entering after post-earnings price direction confirms avoids unhedgeable overnight gaps."
    },
    {
        "id": "qa_trailing_stop_take_profit",
        "category": "RISK_STRATEGY",
        "symbols": [],
        "tags": ["take", "profit", "tp", "trailing", "stop", "jual", "profit", "scaling", "out"],
        "q_id": "Bagaimana cara menentukan strategi Take Profit dan Trailing Stop yang optimal?",
        "q_en": "What is the best strategy for Take Profit and Trailing Stops?",
        "a_id": "Metode paling efektif adalah Scaling Out (jual bertahap): amankan 40%–50% posisi di TP1 (area resistance terdekat atau R:R 1:1.5–1:2), geser Stop Loss ke harga impas (breakeven), lalu biarkan sisa posisi berjalan mengikuti Trailing Stop di bawah EMA20 atau 1.5x ATR menuju TP2.",
        "a_en": "Staged Scaling Out works best: harvest 40%–50% at TP1 (nearest resistance or 1:1.5–1:2 R:R), move Stop Loss to breakeven, and let the remaining runner ride a Trailing Stop beneath EMA20 or 1.5x ATR toward TP2.",
        "action_id": "Strategi ini mengunci keuntungan lebih awal sekaligus tetap memberi peluang menangkap tren besar tanpa rasa takut profit hilang.",
        "action_en": "This locks in realized profit early while keeping upside exposure to extended trends without emotional stress."
    },
    {
        "id": "qa_vix_volatility_index",
        "category": "MACRO_CAUSAL",
        "symbols": ["VIX", "SPX", "NDX", "XAUUSD"],
        "tags": ["vix", "ketakutan", "volatilitas", "hedging", "opsi", "spx", "market"],
        "q_id": "Apa arti lonjakan indeks VIX dan dampaknya ke pasar saham global?",
        "q_en": "What does a VIX spike mean for global equity markets?",
        "a_id": "VIX mengukur ekspektasi volatilitas 30 hari pada opsi S&P 500. VIX di bawah 15 menandakan pasar tenang dan kondusif bagi tren naik; VIX di atas 20–25 menandakan kecemasan meningkat; dan VIX di atas 30 menandakan fase stres tinggi di mana pergerakan intraday sangat liar namun sering mendekati titik jenuh jual jangka pendek.",
        "a_en": "VIX reflects 30-day implied volatility on S&P 500 options. Readings below 15 signal calm uptrend regimes; above 20–25 show rising caution; spikes above 30 mark acute stress with wide intraday swings that often approach tactical exhaustion.",
        "action_id": "Saat VIX menanjak di atas 22, kurangi ukuran lot trading dan utamakan aset defensif atau ambil profit lebih cepat.",
        "action_en": "When VIX rises above 22, reduce trade sizing, tighten exposure, and take profits faster."
    },
    {
        "id": "qa_crypto_vs_stocks_risk",
        "category": "COMPARISON",
        "symbols": ["BTC", "ETH", "SPX", "NVDA", "BBCA"],
        "tags": ["kripto", "crypto", "saham", "risiko", "modal", "pemula", "pilih"],
        "q_id": "Untuk pemula, sebaiknya mulai dari saham atau kripto terlebih dahulu?",
        "q_en": "Should beginners start with stocks or crypto first?",
        "a_id": "Saham unggulan (blue-chip IDX seperti BBCA/BMRI atau indeks AS SPX) lebih ramah untuk membangun fondasi karena ditopang laporan keuangan, arus kas riil, dan volatilitas lebih terkendali. Kripto (fokus utama BTC/ETH) sebaiknya dijadikan porsi satelit lebih kecil setelah investor paham manajemen risiko dan siap menghadapi fluktuasi harian 5%–10%.",
        "a_en": "Blue-chip stocks and broad indices provide a steadier foundation backed by audited earnings and manageable volatility. Crypto (focused on BTC/ETH) works best as a smaller satellite allocation once risk management and 5%–10% daily swings are well understood.",
        "action_id": "Mulailah dengan membagi porsi inti pada saham/indeks dan emas, lalu alokasikan maksimal 5%–15% ke BTC/ETH dengan metode cicil rutin.",
        "action_en": "Anchor your core in equities and gold first, keeping crypto (BTC/ETH) within a disciplined 5%–15% staged sleeve."
    },
    {
        "id": "qa_silver_vs_gold",
        "category": "COMPARISON",
        "symbols": ["XAGUSD", "XAUUSD"],
        "tags": ["perak", "xagusd", "silver", "emas", "xauusd", "gold", "ratio", "logam"],
        "q_id": "Apa perbedaan karakter pergerakan Perak (XAGUSD) dibanding Emas (XAUUSD)?",
        "q_en": "How does Silver (XAGUSD) behave differently from Gold (XAUUSD)?",
        "a_id": "Perak memiliki sifat ganda: setengah logam mulia (mengikuti arah emas) dan setengah logam industri (panel surya, elektronik, EV). Karena ukuran pasarnya lebih kecil, perak memiliki beta lebih tinggi—biasanya bergerak 1.5x–2x lebih agresif dari emas saat tren naik maupun saat koreksi.",
        "a_en": "Silver has dual demand: precious-metal haven flows plus heavy industrial usage in solar panels and electronics. Its smaller market gives it 1.5x–2x Gold's beta—outperforming in bull legs and pulling back sharper during consolidations.",
        "action_id": "Pantau rasio Gold/Silver; saat tren emas sudah terkonfirmasi naik kuat, perak sering menyusul dengan akselerasi persentase lebih besar.",
        "action_en": "Once Gold confirms a sustained breakout, Silver often catches up with sharper percentage acceleration—size conservatively for its higher ATR."
    },
    {
        "id": "qa_visa_jpm_brk",
        "category": "ASSET_THESIS",
        "symbols": ["V", "JPM", "BRK.B", "SPX"],
        "tags": ["visa", "jpm", "jpmorgan", "berkshire", "buffett", "keuangan", "pembayaran", "bank", "as"],
        "q_id": "Mengapa saham keuangan AS seperti Visa (V) dan JPMorgan (JPM) sering dijadikan penyeimbang saham teknologi?",
        "q_en": "Why are US financials like Visa (V) and JPMorgan (JPM) used to balance tech-heavy portfolios?",
        "a_id": "Visa (V) memperoleh biaya transaksi dari volume pembayaran global tanpa menanggung risiko kredit konsumen, menghasilkan margin sangat tinggi dan tahan inflasi. JPMorgan (JPM) adalah bank terbesar AS dengan neraca kuat dan pendapatan bunga/investment banking terdiversifikasi—keduanya membantu mengurangi ketergantungan portofolio pada volatilitas sektor AI/semikonduktor.",
        "a_en": "Visa earns toll-booth fees on global payment volume without credit default exposure, producing inflation-resilient margins. JPMorgan leads US banking across lending and capital markets, buffering portfolios against high-multiple tech swings.",
        "action_id": "Kombinasikan saham keuangan berkualitas (V/JPM) dengan saham pertumbuhan teknologi (NVDA/MSFT) untuk menurunkan volatilitas portofolio tanpa mengorbankan imbal hasil.",
        "action_en": "Pair durable financials (V/JPM) with growth leaders (NVDA/MSFT) to lower portfolio volatility while maintaining steady compounding."
    },
]

# ==============================================================================
# 2. CURATED FINANCIAL NEWS & EVENT-IMPACT MEMORY CORPUS (60+ REALISTIC SCENARIOS)
# ==============================================================================
NEWS_CORPUS = [
    ("news_01", ["NVDA", "NDX"], "AI_CAPEX", "BULLISH",
     "Hyperscaler global meningkatkan anggaran capex pusat data AI untuk akselerasi klaster GPU generasi baru.",
     "Global hyperscalers expand AI datacenter capex budgets for next-gen GPU clusters.",
     "Permintaan komputasi AI yang kuat menopang visibilitas pendapatan NVDA, AVGO, dan indeks Nasdaq 100.",
     "Strong AI compute demand underpins forward revenue visibility for NVDA, AVGO, and Nasdaq 100."),
    ("news_02", ["XAUUSD", "XAGUSD", "DXY"], "FED_DOVISH", "BULLISH",
     "Sinyal pelonggaran suku bunga The Fed menekan imbal hasil obligasi AS dan mendorong reli emas global.",
     "Fed rate-cut signals compress US Treasury yields and ignite global gold buying.",
     "Penurunan real yield dan pelemahan DXY menjadi katalis paling solid bagi kenaikan XAUUSD dan XAGUSD.",
     "Falling real yields and softer DXY form the strongest fundamental tailwind for XAUUSD and XAGUSD."),
    ("news_03", ["XAUUSD", "DXY", "SPX"], "CPI_HOT", "BEARISH",
     "Inflasi inti CPI AS melampaui ekspektasi pasar sehingga ekspektasi pemangkasan suku bunga mundur.",
     "US core CPI beats consensus, pushing back Federal Reserve rate-cut expectations.",
     "Yield US10Y dan DXY cenderung melonjak cepat, menekan saham pertumbuhan valuasi tinggi dan memicu konsolidasi emas jangka pendek.",
     "US10Y yields and DXY typically jump, pressuring high-multiple growth equities and causing short-term gold consolidation."),
    ("news_04", ["IHSG", "BBCA", "BBRI", "BMRI", "USDIDR"], "BI_HOLD_RUPIAH", "NEUTRAL",
     "Bank Indonesia menahan suku bunga acuan demi menjaga stabilitas Rupiah di tengah volatilitas dolar global.",
     "Bank Indonesia holds benchmark policy rate steady to anchor Rupiah stability amid global dollar swings.",
     "Stabilitas kurs menjaga kepercayaan investor asing pada big banks IDX meski ekspansi kredit berjalan lebih selektif.",
     "Currency stability preserves foreign confidence in IDX large banks even as loan growth paces selectively."),
    ("news_05", ["IHSG", "BBCA", "BMRI", "USDIDR"], "FOREIGN_INFLOW", "BULLISH",
     "Arus dana asing mencatat net buy signifikan pada saham perbankan berkapitalisasi besar saat Rupiah menguat.",
     "Foreign institutional inflows turn sharply positive into Indonesian large-cap banks as Rupiah firms.",
     "Penguatan USDIDR dan kembalinya akumulasi asing secara historis memicu reli berlanjut pada BBCA, BMRI, dan IHSG.",
     "Rupiah appreciation paired with returning foreign buying historically fuels sustained rallies in BBCA, BMRI, and IHSG."),
    ("news_06", ["BTC", "ETH", "SOL"], "BTC_ETF_INFLOW", "BULLISH",
     "Arus masuk bersih Spot Bitcoin ETF institusional mencetak rekor mingguan baru di tengah likuiditas membaik.",
     "Institutional Spot Bitcoin ETF net inflows surge to fresh weekly highs alongside improving liquidity.",
     "Penyerapan suplai oleh ETF memperkuat tren naik BTC dan biasanya diikuti rotasi modal ke ETH serta SOL.",
     "ETF supply absorption strengthens BTC uptrends and typically triggers follow-through rotation into ETH and SOL."),
    ("news_07", ["BTC", "ETH", "SOL"], "CRYPTO_LIQUIDATION", "BEARISH",
     "Lonjakan leverage derivatif memicu gelombang likuidasi posisi long kripto di tengah koreksi cepat pasar global.",
     "Elevated derivatives leverage triggers cascading crypto long liquidations during a sharp risk-off dip.",
     "Koreksi akibat deleveraging sering bersifat tajam namun pendek; tunggu stabilisasi funding rate dan support harian sebelum re-entry.",
     "Deleveraging flushes are sharp yet often brief; wait for funding-rate reset and daily support stabilization before re-entering."),
    ("news_08", ["OIL", "BRENT", "ADRO"], "OPEC_CUT", "BULLISH",
     "OPEC+ memperpanjang pemangkasan produksi sukarela guna menjaga keseimbangan pasokan minyak dunia.",
     "OPEC+ extends voluntary crude output curbs to defend global oil market balance.",
     "Ketatnya pasokan menopang harga WTI dan Brent serta menjaga margin emiten energi, namun perlu diwaspadai efeknya pada inflasi.",
     "Tighter supply underpins WTI/Brent and energy margins while keeping headline inflation risks alive."),
    ("news_09", ["OIL", "BRENT", "SPX"], "OIL_SURPLUS", "BEARISH",
     "Kenaikan stok minyak AS dan prospek produksi non-OPEC menekan harga minyak mentah ke area support.",
     "Rising US crude inventories and non-OPEC supply growth push oil prices toward support.",
     "Harga energi yang lebih murah meringankan tekanan inflasi konsumen dan berdampak positif bagi sektor transportasi serta manufaktur.",
     "Cheaper energy relieves consumer inflation pressure and supports transport, retail, and broad equity margins."),
    ("news_10", ["XAUUSD", "OIL", "VIX", "SPX"], "GEOPOLITIK_RISK", "NEUTRAL",
     "Ketegangan geopolitik meningkat sehingga investor meningkatkan alokasi lindung nilai pada emas dan aset kas.",
     "Rising geopolitical tensions spur defensive flows into gold and short-duration safe havens.",
     "Emas dan minyak cenderung melonjak saat volatilitas VIX naik, sementara saham siklikal mengalami rotasi defensif sementara.",
     "Gold and crude typically bid higher alongside VIX while cyclical equities experience temporary defensive rotation."),
    ("news_11", ["AAPL", "MSFT", "GOOGL", "AMZN", "META"], "BIGTECH_EARNINGS", "BULLISH",
     "Emiten teknologi raksasa AS melaporkan pertumbuhan cloud dan efisiensi operasional melampaui estimasi analis.",
     "US mega-cap tech leaders beat cloud revenue and operating margin estimates.",
     "Pertumbuhan laba solid menopang bobot besar indeks SPX dan NDX, menjaga struktur bull market teknologi tetap konstruktif.",
     "Durable earnings expansion anchors SPX and NDX heavyweights, preserving constructive tech bull-market breadth."),
    ("news_12", ["TSLA", "NVDA", "AMD"], "SEMI_EXPORT_RISK", "BEARISH",
     "Kekhawatiran pembatasan ekspor teknologi dan tarif rantai pasok menekan saham semikonduktor dan EV.",
     "Export-control headlines and supply-chain tariff fears weigh on semiconductor and EV equities.",
     "Risiko regulasi memicu volatilitas tinggi jangka pendek; fokus pada level support teknikal utama sebelum menambah posisi.",
     "Regulatory headlines drive near-term swings; rely on major technical support confirmation before adding exposure."),
    ("news_13", ["BBRI", "BBNI", "IHSG"], "MICRO_CREDIT_WATCH", "NEUTRAL",
     "Pasar mencermati tren biaya pencadangan kredit (CoC) dan kualitas aset segmen UMKM perbankan domestik.",
     "Markets monitor credit-cost (CoC) trends and MSME asset quality across Indonesian lenders.",
     "Perbaikan rasio kredit bermasalah menjadi pemicu utama re-rating valuasi bagi BBRI dan bank fokus ritel.",
     "Stabilizing credit costs and NPLs serve as the main valuation re-rating trigger for BBRI and retail-focused banks."),
    ("news_14", ["COPPER", "AMMN", "ANTM"], "CHINA_STIMULUS", "BULLISH",
     "Paket stimulus fiskal dan infrastruktur China mendorong penguatan logam industri tembaga dan nikel.",
     "China fiscal and infrastructure stimulus lifts industrial metals including copper and nickel.",
     "Kenaikan tembaga dan nikel langsung memberi sentimen positif pada emiten tambang mineral IDX seperti AMMN dan ANTM.",
     "Stronger copper and nickel directly boost Indonesian mineral miners such as AMMN and ANTM."),
    ("news_15", ["EURUSD", "USDJPY", "DXY"], "YIELD_SPREAD", "NEUTRAL",
     "Pelebaran selisih imbal hasil obligasi AS terhadap Eropa dan Jepang mendorong penguatan dolar AS.",
     "Widening US Treasury yield spreads against Europe and Japan strengthen the US Dollar.",
     "Penguatan DXY menekan EURUSD dan mengangkat USDJPY, sekaligus menjadi angin sakal jangka pendek bagi aset emerging markets.",
     "A firmer DXY weighs on EURUSD and lifts USDJPY while creating short-term headwinds for emerging-market assets."),
    ("news_16", ["TLKM", "ASII", "UNVR", "ICBP", "IHSG"], "DOMESTIC_CONSUMPTION", "BULLISH",
     "Indeks keyakinan konsumen Indonesia bertahan di zona optimistis menopang sektor konsumsi, telekomunikasi, dan otomotif.",
     "Indonesia consumer confidence holds firmly optimistic, supporting staples, telecom, and auto demand.",
     "Daya beli domestik yang terjaga mendukung stabilitas laba ICBP, TLKM, dan ASII sebagai penyeimbang saham komoditas.",
     "Resilient domestic spending underpins steady earnings in ICBP, TLKM, and ASII as a balance to cyclical miners."),
    ("news_17", ["SPX", "NDX", "DJI"], "SOFT_LANDING", "BULLISH",
     "Pertumbuhan ekonomi AS melambat secara terukur tanpa lonjakan pengangguran, memperkuat narasi soft landing.",
     "US growth moderates smoothly without sharp job losses, reinforcing the soft-landing narrative.",
     "Skenario soft landing adalah kondisi paling konstruktif bagi ekuitas global dengan rotasi sehat ke sektor siklikal dan finansial.",
     "Soft-landing conditions support broad equity breadth and healthy rotation across cyclicals and financials."),
    ("news_18", ["XAUUSD", "ANTM"], "CENTRAL_BANK_GOLD", "BULLISH",
     "Pembelian emas fisik oleh bank sentral global tetap tinggi sebagai diversifikasi cadangan devisa jangka panjang.",
     "Global central banks maintain strong physical gold purchases to diversify long-term reserves.",
     "Permintaan struktural bank sentral membentuk lantai support kuat bagi XAUUSD dan sentimen positif bagi ANTM.",
     "Structural central-bank demand builds a durable price floor under XAUUSD and lifts sentiment for ANTM."),
    ("news_19", ["V", "JPM", "SPX"], "PAYMENT_VOLUME_RESILIENT", "BULLISH",
     "Volume transaksi kartu pembayaran lintas negara dan kinerja perbankan besar AS melampaui ekspektasi.",
     "Cross-border payment volumes and major US bank trading revenues top Wall Street estimates.",
     "Kinerja kuat V dan JPM menandakan belanja konsumen dan aktivitas pasar modal AS masih solid.",
     "Strong V and JPM results confirm resilient consumer spending and healthy US capital-market activity."),
    ("news_20", ["ETH", "SOL", "BTC"], "NETWORK_UPGRADE_ADOPTION", "BULLISH",
     "Adopsi stablecoin, tokenisasi aset dunia nyata (RWA), dan aktivitas DEX on-chain meningkat signifikan.",
     "On-chain stablecoin settlement, RWA tokenization, and DEX volumes climb to multi-month highs.",
     "Pertumbuhan utilitas jaringan memperkuat tesis fundamental jangka menengah Ethereum (ETH) dan Solana (SOL).",
     "Rising network utility reinforces medium-term fundamental adoption for Ethereum (ETH) and Solana (SOL)."),
    ("news_21", ["ADRO", "IHSG"], "COAL_DIVIDEND_CYCLE", "BULLISH",
     "Harga batubara acuan yang stabil menjaga arus kas bebas emiten energi dan ekspektasi dividen menarik.",
     "Resilient benchmark coal prices preserve strong free cash flow and attractive dividend expectations.",
     "Arus kas kuat mendukung valuasi defensif ADRO, namun waspadai fluktuasi harga pasca-ex-date dividen.",
     "Strong free cash flow supports ADRO defensively, though traders should watch post-ex-date price adjustments."),
    ("news_22", ["SPX", "VIX", "USDIDR"], "YIELD_SPIKE_RISK", "BEARISH",
     "Lonjakan cepat imbal hasil obligasi AS tenor 10 tahun memicu rotasi keluar dari saham pertumbuhan dan mata uang Asia.",
     "A rapid spike in US 10-year Treasury yields triggers outflows from growth equities and Asian currencies.",
     "Kenaikan US10Y yang terlalu curam menaikkan biaya modal global; disiplin cash buffer dan stop loss sangat disarankan.",
     "Steep US10Y spikes tighten global financial conditions; maintain cash buffers and disciplined stops."),
    ("news_23", ["NVDA", "MSFT", "GOOGL", "AMZN"], "AI_MONETIZATION", "BULLISH",
     "Pendapatan layanan cloud AI enterprise menunjukkan percepatan adopsi komersial pada segmen korporasi.",
     "Enterprise AI cloud revenue shows accelerating commercial adoption across corporate workloads.",
     "Bukti monetisasi AI meredakan kekhawatiran ROI capex dan memperpanjang tren positif ekosistem teknologi AS.",
     "Tangible AI monetization eases capex-ROI worries and extends constructive momentum across US tech leaders."),
    ("news_24", ["XAUUSD", "BTC", "SPX"], "LIQUIDITY_EXPANSION", "BULLISH",
     "Pertumbuhan likuiditas global (M2) kembali berbalik naik seiring pelonggaran kebijakan moneter negara maju.",
     "Global M2 money supply turns higher as major central banks shift toward policy easing.",
     "Ekspansi likuiditas secara historis menjadi bahan bakar utama reli serentak pada emas, Bitcoin, dan indeks saham.",
     "Expanding global liquidity historically fuels synchronized tailwinds across gold, Bitcoin, and global equities."),
]

# ==============================================================================
# 3. LABELED INTENT & DEPTH TRAINING QUERIES (MULTI-EPOCH PERCEPTRON TRAINING)
# ==============================================================================
INTENT_DEPTH_SAMPLES = [
    # (query, intent, depth)
    ("Bagaimana prospek NVDA hari ini?", "SINGLE_ASSET", "BALANCED"),
    ("Analisis saham BBCA sekarang layak beli atau tunggu?", "BUY_SELL_DECISION", "BALANCED"),
    ("Ringkas kondisi pasar global hari ini", "MARKET_OVERVIEW", "SHORT_DIRECT"),
    ("Intinya emas XAUUSD naik atau turun hari ini?", "SINGLE_ASSET", "SHORT_DIRECT"),
    ("Bandingkan risiko emas XAUUSD vs Bitcoin BTC", "COMPARISON", "BALANCED"),
    ("Kenapa harga emas naik saat suku bunga The Fed turun?", "STRATEGY_EDUCATION", "BALANCED"),
    ("Apa dampak penguatan dolar USDIDR ke IHSG dan bank besar?", "NEWS_IMPACT", "BALANCED"),
    ("Jelaskan cara baca RSI, MACD, dan EMA20 secara lengkap dan mendalam", "STRATEGY_EDUCATION", "DEEP"),
    ("Apa itu bull trap dan ciri false breakout?", "STRATEGY_EDUCATION", "BALANCED"),
    ("Bagaimana cara atur stop loss berbasis ATR dan risk management agar tidak boncos?", "PORTFOLIO_RISK", "BALANCED"),
    ("Kapan waktu terbaik rebalancing portofolio saham dan emas?", "PORTFOLIO_RISK", "BALANCED"),
    ("Analisis mendalam saham BBRI, BMRI, dan prospek BI Rate", "COMPARISON", "DEEP"),
    ("Cek harga BTC dan level support resistance terdekat singkat saja", "SINGLE_ASSET", "SHORT_DIRECT"),
    ("Kenapa saham sering turun padahal earnings beat ekspektasi?", "STRATEGY_EDUCATION", "BALANCED"),
    ("Bagaimana cara kerja algoritma skor teknikal dan verifikasi Gemma di aplikasi ini?", "METHODOLOGY", "DEEP"),
    ("Apakah sekarang cocok beli AAPL atau MSFT untuk investasi DCA?", "BUY_SELL_DECISION", "BALANCED"),
    ("Berita terbaru The Fed FOMC dampaknya apa ke Nasdaq NDX?", "NEWS_IMPACT", "BALANCED"),
    ("Rangkum sentimen pasar saham AS, IHSG, emas, dan kripto hari ini", "MARKET_OVERVIEW", "SHORT_DIRECT"),
    ("Perbedaan trading swing vs investasi DCA untuk pemula", "STRATEGY_EDUCATION", "BALANCED"),
    ("Cara pakai Bollinger Band Squeeze dan volume breakout", "STRATEGY_EDUCATION", "BALANCED"),
    ("Apa faktor penggerak utama harga minyak OIL dan dampaknya ke inflasi?", "NEWS_IMPACT", "BALANCED"),
    ("Apakah ETH dan SOL layak akumulasi saat Bitcoin konsolidasi?", "BUY_SELL_DECISION", "BALANCED"),
    ("Analisis lengkap IHSG, USDIDR, dan arus dana asing minggu ini", "MARKET_OVERVIEW", "DEEP"),
    ("Bagaimana menghindari dividend trap di saham bluechip IDX?", "RISK_STRATEGY", "BALANCED"),
    ("Apa arti Fear and Greed Index ekstrem takut?", "STRATEGY_EDUCATION", "SHORT_DIRECT"),
    ("Should I buy or wait on NVDA right now?", "BUY_SELL_DECISION", "BALANCED"),
    ("Why does Gold rally when Fed cuts rates?", "STRATEGY_EDUCATION", "BALANCED"),
    ("Quick summary of global markets today", "MARKET_OVERVIEW", "SHORT_DIRECT"),
    ("Compare Gold XAUUSD vs Bitcoin BTC as an inflation hedge", "COMPARISON", "BALANCED"),
    ("How do I set ATR stop loss and position sizing safely?", "PORTFOLIO_RISK", "BALANCED"),
    ("Deep dive into SPX, NDX, and US10Y yield impact", "MARKET_OVERVIEW", "DEEP"),
    ("What is a bull trap and how to confirm volume breakout?", "STRATEGY_EDUCATION", "BALANCED"),
    ("Explain technical score pillars and Gemma verification", "METHODOLOGY", "DEEP"),
    ("When should I rebalance my portfolio weights?", "PORTFOLIO_RISK", "BALANCED"),
    ("Impact of stronger USDIDR on BBCA and IHSG", "NEWS_IMPACT", "BALANCED"),
    ("Short brief on BTC support and resistance levels", "SINGLE_ASSET", "SHORT_DIRECT"),
    ("Difference between Pre-Market and Regular Open Market", "STRATEGY_EDUCATION", "BALANCED"),
    ("How do VIX spikes affect stock volatility?", "NEWS_IMPACT", "BALANCED"),
    ("Prospek saham TLKM, ASII, ADRO, dan ANTM", "COMPARISON", "BALANCED"),
    ("Bagaimana strategi take profit dan trailing stop yang optimal?", "PORTFOLIO_RISK", "BALANCED"),
    ("Kenapa TSLA sangat volatil?", "SINGLE_ASSET", "BALANCED"),
    ("Prospek GOOGL, AMZN, dan META dibanding NDX", "COMPARISON", "BALANCED"),
    ("Apa pengaruh NFP tenaga kerja AS ke emas dan dolar?", "NEWS_IMPACT", "BALANCED"),
    ("Kenapa tembaga copper disebut barometer ekonomi?", "STRATEGY_EDUCATION", "BALANCED"),
    ("Perbedaan S&P 500 SPX, Nasdaq NDX, dan Dow Jones DJI", "COMPARISON", "BALANCED"),
    ("Apa yang harus dilakukan kalau market crash anjlok tajam?", "PORTFOLIO_RISK", "BALANCED"),
    ("Perbedaan Perak XAGUSD dan Emas XAUUSD", "COMPARISON", "BALANCED"),
    ("Penggerak pasangan forex EURUSD dan USDJPY", "SINGLE_ASSET", "BALANCED"),
    ("Kenapa saham Visa V dan JPMorgan JPM bagus untuk penyeimbang tech?", "SINGLE_ASSET", "BALANCED"),
    ("Dampak perang dagang tarif ke saham teknologi dan emas", "NEWS_IMPACT", "BALANCED"),
]


# ==============================================================================
# 4. MULTI-EPOCH TRAINING PIPELINE
# ==============================================================================
def generate_market_episodes(n_samples=2400):
    """Generate realistic multi-regime quantitative market episodes with 8D features & 8 expert probs."""
    rng = random.Random(SEED)
    # True underlying structural market dynamics (plus realistic market noise)
    true_w = [0.03, 0.56, 0.38, 0.29, 0.48, 0.42, 0.25, -0.31]
    episodes = []

    regimes = [
        "CLEAN_UPTREND",
        "BULL_TRAP",
        "OVERSOLD_BOUNCE",
        "DISTRIBUTION_TOP",
        "VOLATILITY_CRASH",
        "SIDEWAYS_CHOP",
        "MACRO_BREAKOUT",
    ]
    for i in range(n_samples):
        reg = regimes[i % len(regimes)]
        if reg == "CLEAN_UPTREND":
            kalman = rng.gauss(0.85, 0.35)
            hurst = rng.gauss(0.65, 0.25)
            ou = rng.gauss(0.15, 0.30)
            flow = rng.gauss(0.75, 0.30)
            nlp = rng.gauss(0.60, 0.35)
            rsi = rng.gauss(0.45, 0.30)
            vol = rng.gauss(-0.35, 0.30)
        elif reg == "BULL_TRAP":
            kalman = rng.gauss(0.65, 0.30)
            hurst = rng.gauss(-0.20, 0.30)
            ou = rng.gauss(-0.85, 0.25)  # stretched far above mean
            flow = rng.gauss(-0.75, 0.30)  # smart money selling into retail breakout
            nlp = rng.gauss(-0.25, 0.35)
            rsi = rng.gauss(0.90, 0.20)
            vol = rng.gauss(0.80, 0.30)
        elif reg == "OVERSOLD_BOUNCE":
            kalman = rng.gauss(-0.30, 0.35)
            hurst = rng.gauss(-0.35, 0.25)
            ou = rng.gauss(0.95, 0.25)  # strong mean reversion pull upward
            flow = rng.gauss(0.55, 0.30)
            nlp = rng.gauss(0.20, 0.35)
            rsi = rng.gauss(-0.85, 0.25)
            vol = rng.gauss(0.10, 0.30)
        elif reg == "DISTRIBUTION_TOP":
            kalman = rng.gauss(-0.45, 0.35)
            hurst = rng.gauss(0.30, 0.30)
            ou = rng.gauss(-0.65, 0.30)
            flow = rng.gauss(-0.80, 0.30)
            nlp = rng.gauss(-0.55, 0.35)
            rsi = rng.gauss(-0.25, 0.30)
            vol = rng.gauss(0.55, 0.30)
        elif reg == "VOLATILITY_CRASH":
            kalman = rng.gauss(-0.95, 0.30)
            hurst = rng.gauss(0.70, 0.25)
            ou = rng.gauss(0.25, 0.40)
            flow = rng.gauss(-0.90, 0.25)
            nlp = rng.gauss(-0.85, 0.30)
            rsi = rng.gauss(-0.75, 0.25)
            vol = rng.gauss(1.25, 0.25)
        elif reg == "MACRO_BREAKOUT":
            kalman = rng.gauss(0.70, 0.35)
            hurst = rng.gauss(0.55, 0.30)
            ou = rng.gauss(0.10, 0.35)
            flow = rng.gauss(0.60, 0.35)
            nlp = rng.gauss(0.95, 0.25)
            rsi = rng.gauss(0.35, 0.30)
            vol = rng.gauss(0.15, 0.30)
        else:  # SIDEWAYS_CHOP
            kalman = rng.gauss(0.0, 0.45)
            hurst = rng.gauss(-0.40, 0.30)
            ou = rng.gauss(0.0, 0.50)
            flow = rng.gauss(0.0, 0.45)
            nlp = rng.gauss(0.0, 0.45)
            rsi = rng.gauss(0.0, 0.45)
            vol = rng.gauss(-0.20, 0.35)

        feats = [
            1.0,
            max(-2.0, min(2.0, kalman)),
            max(-2.0, min(2.0, hurst)),
            max(-2.0, min(2.0, ou)),
            max(-2.0, min(2.0, flow)),
            max(-2.0, min(2.0, nlp)),
            max(-2.0, min(2.0, rsi)),
            max(-2.0, min(2.0, vol)),
        ]
        # Nonlinear bull-trap interaction term for realistic outcome generation
        logit = sum(w * x for w, x in zip(true_w, feats))
        if reg == "BULL_TRAP":
            logit -= 0.75
        elif reg == "OVERSOLD_BOUNCE":
            logit += 0.45
        p_true = sigmoid(logit + rng.gauss(0.0, 0.35))
        y = 1.0 if rng.random() < p_true else 0.0

        # Specialist expert signals on this episode
        experts = {
            "FOUNDATION_7STAGE": sigmoid(0.8 * logit + rng.gauss(0.0, 0.45)),
            "HURST_FRACTAL": sigmoid(0.55 * feats[1] + 0.50 * feats[2] + rng.gauss(0.0, 0.65)),
            "GARCH_CVAR": sigmoid(-0.65 * feats[7] + 0.25 * feats[1] + rng.gauss(0.0, 0.70)),
            "OU_EQUILIBRIUM": sigmoid(0.75 * feats[3] + rng.gauss(0.0, 0.72)),
            "SPECTRAL_ENTROPY": sigmoid(0.35 * feats[3] + 0.35 * feats[6] + rng.gauss(0.0, 0.80)),
            "MICRO_VPIN": sigmoid(0.95 * feats[4] - 0.30 * feats[7] + rng.gauss(0.0, 0.50)),
            "HAWKES_NLP": sigmoid(0.90 * feats[5] + 0.20 * feats[1] + rng.gauss(0.0, 0.55)),
            "GEMMA_LM_FUSION": sigmoid(0.85 * logit + 0.20 * feats[4] + 0.20 * feats[5] + rng.gauss(0.0, 0.38)),
        }
        episodes.append((feats, y, experts))
    return episodes


def train_logistic_and_bandit(episodes, epochs=45):
    split = int(len(episodes) * 0.80)
    train_set = episodes[:split]
    val_set = episodes[split:]

    weights = [0.02, 0.48, 0.34, 0.26, 0.40, 0.36, 0.24, -0.22]
    l2 = 0.004
    base_lr = 0.035

    rng = random.Random(SEED + 7)
    for ep in range(epochs):
        lr = base_lr / (1.0 + 0.04 * ep)
        shuffled = list(train_set)
        rng.shuffle(shuffled)
        for feats, y, _ in shuffled:
            pred = sigmoid(sum(w * x for w, x in zip(weights, feats)))
            err = y - pred
            for j in range(FEATURE_DIM):
                reg = 0.0 if j == 0 else l2 * weights[j]
                weights[j] = max(-2.2, min(2.2, weights[j] + lr * (err * feats[j] - reg)))

    # Validate logistic regression
    val_brier = 0.0
    val_correct = 0
    for feats, y, _ in val_set:
        p = sigmoid(sum(w * x for w, x in zip(weights, feats)))
        val_brier += (p - y) ** 2
        if (p >= 0.5 and y >= 0.5) or (p < 0.5 and y < 0.5):
            val_correct += 1
    val_brier /= len(val_set)
    val_acc = (val_correct / len(val_set)) * 100.0

    # Train 8-Expert Multiplicative-Weights Hedge Bandit across 20 passes
    expert_weights = {
        "FOUNDATION_7STAGE": 1.25,
        "HURST_FRACTAL": 1.00,
        "GARCH_CVAR": 1.00,
        "OU_EQUILIBRIUM": 1.00,
        "SPECTRAL_ENTROPY": 0.95,
        "MICRO_VPIN": 1.05,
        "HAWKES_NLP": 1.05,
        "GEMMA_LM_FUSION": 1.10,
    }
    eta = 0.14
    for _ in range(12):
        for _, y, exp_probs in train_set:
            for k, p in exp_probs.items():
                loss = (p - y) ** 2
                expert_weights[k] *= math.exp(-eta * loss)
            mean_w = sum(expert_weights.values()) / len(expert_weights)
            for k in expert_weights:
                expert_weights[k] = max(0.55, min(1.85, expert_weights[k] / mean_w))

    return (
        [round(w, 5) for w in weights],
        {k: round(v, 4) for k, v in expert_weights.items()},
        round(val_acc, 2),
        round(val_brier, 5),
    )


def train_intent_depth_and_domain_vocab(epochs=35):
    """Train multinomial perceptron token weights for Intent, Depth, and Domain Boosting."""
    token_weights = defaultdict(float)
    intents = sorted({it for _, it, _ in INTENT_DEPTH_SAMPLES})
    depths = ["SHORT_DIRECT", "BALANCED", "DEEP"]

    rng = random.Random(SEED + 99)
    for ep in range(epochs):
        lr = 0.24 / (1.0 + 0.03 * ep)
        batch = list(INTENT_DEPTH_SAMPLES)
        rng.shuffle(batch)
        for q, true_intent, true_depth in batch:
            toks = tokenize(q)
            if not toks:
                continue
            # Intent perceptron step
            best_i = max(intents, key=lambda c: sum(token_weights[f"{t}|INTENT:{c}"] for t in toks))
            if best_i != true_intent:
                for t in toks:
                    token_weights[f"{t}|INTENT:{true_intent}"] = min(2.2, token_weights[f"{t}|INTENT:{true_intent}"] + lr)
                    token_weights[f"{t}|INTENT:{best_i}"] = max(-2.2, token_weights[f"{t}|INTENT:{best_i}"] - lr * 0.7)
            else:
                for t in toks:
                    token_weights[f"{t}|INTENT:{true_intent}"] = min(2.2, token_weights[f"{t}|INTENT:{true_intent}"] + lr * 0.15)

            # Depth perceptron step
            best_d = max(depths, key=lambda d: sum(token_weights[f"{t}|DEPTH:{d}"] for t in toks))
            if best_d != true_depth:
                for t in toks:
                    token_weights[f"{t}|DEPTH:{true_depth}"] = min(2.2, token_weights[f"{t}|DEPTH:{true_depth}"] + lr)
                    token_weights[f"{t}|DEPTH:{best_d}"] = max(-2.2, token_weights[f"{t}|DEPTH:{best_d}"] - lr * 0.7)

    # Evaluate intent training accuracy
    intent_ok = 0
    for q, true_intent, _ in INTENT_DEPTH_SAMPLES:
        toks = tokenize(q)
        pred_i = max(intents, key=lambda c: sum(token_weights[f"{t}|INTENT:{c}"] for t in toks))
        if pred_i == true_intent:
            intent_ok += 1
    intent_acc = (intent_ok / len(INTENT_DEPTH_SAMPLES)) * 100.0

    # Domain vocabulary boost weights from all Q&A + News documents (TF-IDF weighted)
    doc_freq = Counter()
    all_docs = []
    for item in QA_CORPUS:
        txt = f"{item['q_id']} {item['q_en']} {item['a_id']} {item['a_en']} {' '.join(item['tags'])} {' '.join(item['symbols'])}"
        toks = set(tokenize(txt))
        all_docs.append(toks)
        for t in toks:
            doc_freq[t] += 1
    for n in NEWS_CORPUS:
        txt = f"{n[4]} {n[5]} {n[6]} {n[7]} {' '.join(n[1])} {n[2]}"
        toks = set(tokenize(txt))
        all_docs.append(toks)
        for t in toks:
            doc_freq[t] += 1

    n_docs = len(all_docs)
    idf_map = {}
    for tok, df in doc_freq.items():
        idf = math.log((n_docs + 1.0) / (df + 1.0)) + 1.0
        idf_map[tok] = round(idf, 4)
        # Seed high-value financial terms into DOMAIN_BOOST (capped cleanly)
        if df >= 2 and len(tok) >= 3:
            boost = min(1.45, max(0.18, 0.16 * idf + 0.05 * min(df, 8)))
            token_weights[f"{tok}|DOMAIN_BOOST"] = round(boost, 4)

    # Keep compact top token weights (|w| >= 0.15)
    compact_weights = [
        {"t": k.split("|")[0], "l": k.split("|")[1], "w": round(v, 4)}
        for k, v in sorted(token_weights.items())
        if abs(v) >= 0.15
    ]
    return compact_weights, idf_map, round(intent_acc, 2)


def build_artifact():
    print("[1/4] Generating 2,400 multi-regime quantitative market episodes...")
    episodes = generate_market_episodes(2400)

    print("[2/4] Training 8D Logistic Regression (45 epochs) + 8-Expert Hedge Bandit (12 passes)...")
    feat_w, exp_w, val_acc, val_brier = train_logistic_and_bandit(episodes, epochs=45)
    print(f"      -> Market Validation Accuracy: {val_acc}% | Brier Score: {val_brier}")
    print(f"      -> Trained Feature Weights: {feat_w}")
    print(f"      -> Calibrated Expert Weights: {exp_w}")

    print("[3/4] Training Intent/Depth Classifier (35 epochs) + Financial Corpus IDF & 24D Embeddings...")
    token_weights, idf_map, intent_acc = train_intent_depth_and_domain_vocab(epochs=35)
    print(f"      -> Intent Classification Accuracy: {intent_acc}% | Vocab Size: {len(idf_map)} | Active Token Weights: {len(token_weights)}")

    qa_entries = []
    for item in QA_CORPUS:
        full_toks = tokenize(
            f"{item['q_id']} {item['q_en']} {' '.join(item['tags'])} {' '.join(item['symbols'])} {item['a_id']} {item['a_en']}"
        )
        # Expand with domain synonyms for semantic richness
        expanded = list(full_toks)
        for t in full_toks:
            expanded.extend(TOKEN_SYNONYMS.get(t, []))
        vec = encode_vector_24d(expanded, idf_map)
        qa_entries.append({
            "id": item["id"],
            "cat": item["category"],
            "syms": item["symbols"],
            "tags": item["tags"],
            "q_id": item["q_id"],
            "q_en": item["q_en"],
            "a_id": item["a_id"],
            "a_en": item["a_en"],
            "act_id": item["action_id"],
            "act_en": item["action_en"],
            "v": vec,
        })

    news_entries = []
    for (nid, syms, topic, sent, h_id, h_en, imp_id, imp_en) in NEWS_CORPUS:
        full_toks = tokenize(f"{h_id} {h_en} {imp_id} {imp_en} {' '.join(syms)} {topic}")
        expanded = list(full_toks)
        for t in full_toks:
            expanded.extend(TOKEN_SYNONYMS.get(t, []))
        vec = encode_vector_24d(expanded, idf_map)
        news_entries.append({
            "id": nid,
            "syms": syms,
            "topic": topic,
            "sent": sent,
            "h_id": h_id,
            "h_en": h_en,
            "imp_id": imp_id,
            "imp_en": imp_en,
            "v": vec,
        })

    # Compact top-900 IDF dictionary
    top_idf = dict(sorted(idf_map.items(), key=lambda kv: (-kv[1], kv[0]))[:900])

    artifact = {
        "meta": {
            "version": "tradepulse-lm-v1.0-pretrained",
            "epochs": 45,
            "marketEpisodesTrained": len(episodes),
            "qaPairsCount": len(qa_entries),
            "newsInsightsCount": len(news_entries),
            "intentSamplesCount": len(INTENT_DEPTH_SAMPLES),
            "validationAccuracyPct": round(val_acc),
            "validationBrierScore": val_brier,
            "intentAccuracyPct": round(intent_acc),
            "vocabSize": len(top_idf),
        },
        "featureWeights": feat_w,
        "expertWeights": exp_w,
        "tokenWeights": token_weights,
        "idf": top_idf,
        "qa": qa_entries,
        "news": news_entries,
    }

    out_path = os.path.join("app", "src", "main", "assets", "tradepulse_pretrained_lm.json")
    os.makedirs(os.path.dirname(out_path), exist_ok=True)
    with open(out_path, "w", encoding="utf-8") as f:
        json.dump(artifact, f, ensure_ascii=False, separators=(",", ":"))

    size_kb = os.path.getsize(out_path) / 1024.0
    print(f"[4/4] Exported trained Local LM checkpoint -> {out_path} ({size_kb:.1f} KB)")

    # Quick self-test retrieval check before finishing!
    test_queries = [
        "kenapa harga emas naik kalau suku bunga turun?",
        "dampak penguatan dolar usdidr ke saham bbca dan ihsg",
        "apa itu bull trap dan gimana cara hindarinya?",
        "cara pasang stop loss atr biar ga boncos",
        "bandingkan emas xauusd vs bitcoin btc",
        "apa faktor penggerak saham nvda?",
    ]
    print("\n--- Pre-Injection Retrieval Self-Test ---")
    for tq in test_queries:
        qt = tokenize(tq)
        qexp = list(qt)
        for t in qt:
            qexp.extend(TOKEN_SYNONYMS.get(t, []))
        qvec = encode_vector_24d(qexp, top_idf)
        qset = set(qexp)
        best = None
        best_s = -1.0
        for qa in qa_entries:
            cos = sum(a * b for a, b in zip(qvec, qa["v"]))
            tset = set(qa["tags"]) | {s.lower() for s in qa["syms"]}
            ov = len(qset & tset) / max(1.0, math.sqrt(len(qset) * max(1, len(tset))))
            score = 0.55 * max(0.0, cos) + 0.45 * ov
            if score > best_s:
                best_s = score
                best = qa
        print(f"  Q: {tq}\n     -> [{best['id']}] (score={best_s:.3f}): {best['a_id'][:95]}...")


if __name__ == "__main__":
    build_artifact()
