package com.example.domain

import com.example.data.AssetCategory
import com.example.data.MarketAssetSnapshot
import com.example.data.ResolvedAsset
import com.example.util.AppLanguage
import com.example.util.PriceFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

enum class CognitiveArchetype(
    val titleId: String,
    val titleEn: String,
    val taglineId: String,
    val taglineEn: String,
    val howMindWorksId: String,
    val howMindWorksEn: String,
    val upgradePlanId: String,
    val upgradePlanEn: String
) {
    SYSTEMATIC_STRATEGIST(
        titleId = "Ahli Strategi Sistematis",
        titleEn = "Systematic Strategist",
        taglineId = "Tenang, patuh aturan & berbasis probabilitas",
        taglineEn = "Calm, rule-driven & probability-focused",
        howMindWorksId = "Pikiranmu bekerja dengan kerangka logika yang terstruktur: kamu menunggu bukti teknikal, menerima kerugian kecil sebagai biaya bisnis, dan jarang terpancing euforia sesaat.",
        howMindWorksEn = "Your mind operates through structured logic: you wait for technical confirmation, accept small losses as business costs, and rarely chase sudden euphoria.",
        upgradePlanId = "Pertahankan checklist pra-entry dan latih ketahanan profit agar posisi pemenang dibiarkan tumbuh ke TP2.",
        upgradePlanEn = "Keep using your pre-entry checklist and practice letting winning positions run toward TP2."
    ),
    BALANCED_ANALYST(
        titleId = "Analis Adaptif Seimbang",
        titleEn = "Balanced Adaptive Analyst",
        taglineId = "Rasional dengan sesekali keraguan atau bias emosional",
        taglineEn = "Rational with occasional hesitation or emotional drift",
        howMindWorksId = "Kamu mampu membaca arah pasar secara logis, namun di kondisi volatilitas tinggi atau setelah beberapa trade berturut-turut, pertimbangan emosional sesekali ikut menggeser rencana awal.",
        howMindWorksEn = "You read market direction logically, though during high volatility or streaks, emotions occasionally nudge your original plan.",
        upgradePlanId = "Kunci level Stop Loss & Target Profit di kalkulator sebelum menekan tombol beli agar emosi tidak ikut mengedit di tengah jalan.",
        upgradePlanEn = "Lock Stop Loss & Target levels in the calculator before entering so emotions cannot edit your plan mid-trade."
    ),
    MOMENTUM_CHASER(
        titleId = "Pemburu Momentum Agresif",
        titleEn = "Aggressive Momentum Chaser",
        taglineId = "Cepat bertindak saat harga ramai, rentan FOMO & overtrading",
        taglineEn = "Fast mover on hype, prone to FOMO & overtrading",
        howMindWorksId = "Otakmu sangat sensitif terhadap pergerakan cepat dan takut tertinggal peluang (FOMO). Kelebihanmu adalah keberanian eksekusi, tapi risikonya adalah membeli terlalu tinggi dan ukuran posisi kebesaran.",
        howMindWorksEn = "Your brain locks onto fast price spikes and fears missing out. Your edge is decisive action, but your risk is chasing extended tops with oversized lots.",
        upgradePlanId = "Terapkan aturan jeda 15 menit saat melihat candle hijau besar dan batasi risiko maksimal 1.0%–1.5% per transaksi.",
        upgradePlanEn = "Enforce a 15-minute cooldown rule on vertical green candles and cap risk at 1.0%–1.5% per trade."
    ),
    CAUTIOUS_HEDGER(
        titleId = "Pengamat Hati-Hati",
        titleEn = "Cautious Observer",
        taglineId = "Peka terhadap risiko rugi, sering ragu atau profit cepat dipotong",
        taglineEn = "Loss-sensitive, prone to hesitation & early exits",
        howMindWorksId = "Pikiranmu memprioritaskan rasa aman dan sangat menghindari rasa sakit akibat rugi (Loss Aversion). Akibatnya kamu sering telat entry atau buru-buru tutup profit kecil sebelum target tercapai.",
        howMindWorksEn = "Your mind prioritizes safety and strongly avoids the pain of loss. As a result, you may hesitate on valid setups or cut winners too early.",
        upgradePlanId = "Gunakan ukuran posisi lebih kecil agar fluktuasi normal tidak memicu cemas, lalu percayakan target pada zona Support/Resistance.",
        upgradePlanEn = "Size positions slightly smaller so normal pullbacks feel comfortable, and let Support/Resistance zones guide exits."
    ),
    IMPULSIVE_REACTOR(
        titleId = "Eksekutor Reaktif Emosional",
        titleEn = "Emotional Reactive Trader",
        taglineId = "Keputusan dipicu tekanan sesaat, rentan balas dendam & geser SL",
        taglineEn = "Driven by short-term stress, prone to revenge trades",
        howMindWorksId = "Saat pasar bergerak berlawanan atau setelah mengalami loss, sistem kewaspadaanmu langsung mengambil alih logika (Revenge/Panic loop). Tanpa rem otomatis, satu kesalahan kecil mudah membesar.",
        howMindWorksEn = "When price moves against you or after a loss, stress hijacks logic into revenge or panic loops. Without guardrails, small setbacks compound quickly.",
        upgradePlanId = "Wajib berhenti trading setelah 2 loss beruntun, ikuti sinyal skor tinggi saja, dan biarkan guardrail aplikasi membatasi risikomu <= 1%.",
        upgradePlanEn = "Mandate a full stop after 2 consecutive losses, stick strictly to high-score setups, and cap risk <= 1%."
    );
}

enum class PredictionDirection(val labelId: String, val labelEn: String) {
    BULLISH("Naik (Bullish)", "Bullish (Up)"),
    SIDEWAYS("Datar (Sideways)", "Sideways (Range)"),
    BEARISH("Turun (Bearish)", "Bearish (Down)");

    companion object {
        fun fromRaw(raw: String?): PredictionDirection =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: SIDEWAYS
    }
}

data class BiasDimensionScore(
    val id: String,
    val labelId: String,
    val labelEn: String,
    val score: Int, // 0..100 (higher = healthier mindset habit)
    val summaryId: String,
    val summaryEn: String
)

enum class PsychologyQuestionKind {
    SCENARIO,
    LIVE_PRICE_PREDICTION
}

data class PsychologyQuestionOption(
    val id: String,
    val labelId: String,
    val labelEn: String,
    val insightId: String,
    val insightEn: String,
    val disciplineDelta: Int = 0,
    val fomoDelta: Int = 0,
    val composureDelta: Int = 0,
    val confidenceDelta: Int = 0,
    val patienceDelta: Int = 0,
    val objectivityDelta: Int = 0,
    val impliedPrediction: PredictionDirection? = null,
    val impliedConfidencePct: Int = 65
)

data class LiveMarketQuizPrompt(
    val symbol: String,
    val tvSymbol: String,
    val displayName: String,
    val livePrice: Double,
    val priceFormatted: String,
    val changePercent: Double,
    val rsi14: Double,
    val appSignal: String,
    val appScore: Int,
    val sparklineCloses: List<Double>
)

data class PsychologyQuestion(
    val id: String,
    val number: Int,
    val kind: PsychologyQuestionKind,
    val categoryBadgeId: String,
    val categoryBadgeEn: String,
    val questionId: String,
    val questionEn: String,
    val marketPrompt: LiveMarketQuizPrompt? = null,
    val options: List<PsychologyQuestionOption>
)

data class PricePredictionRecord(
    val id: String,
    val symbol: String,
    val tvSymbol: String,
    val startPrice: Double,
    val predictedDirection: PredictionDirection,
    val confidencePct: Int,
    val rationale: String,
    val appSignalAtPrediction: String,
    val createdAtMillis: Long,
    val evaluatedPrice: Double? = null,
    val actualMovePct: Double? = null,
    val wasAccurate: Boolean? = null
)

data class AppPsychologyGuardrail(
    val severity: String, // "INFO", "CAUTION", "ALERT"
    val headlineId: String,
    val headlineEn: String,
    val messageId: String,
    val messageEn: String,
    val suggestedMaxRiskPct: Double
)

data class UserPsychologyProfile(
    val archetype: CognitiveArchetype = CognitiveArchetype.BALANCED_ANALYST,
    val readinessScore: Int = 55,
    val disciplineScore: Int = 55,
    val fomoResistanceScore: Int = 55,
    val lossComposureScore: Int = 55,
    val confidenceCalibrationScore: Int = 55,
    val patienceScore: Int = 55,
    val objectivityScore: Int = 55,
    val answeredCount: Int = 0,
    val totalQuestionsCount: Int = 8,
    val predictionCount: Int = 0,
    val evaluatedPredictionCount: Int = 0,
    val predictionAccuracyPct: Double = 0.0,
    val recommendedMaxRiskPct: Double = 1.5,
    val dominantBlindSpotId: String = "Belum cukup data — selesaikan 8 pertanyaan kuis untuk memetakan pola pikirmu.",
    val dominantBlindSpotEn: String = "Not enough data yet — complete the 8-question assessment to map your thinking pattern.",
    val activeGuardrailsId: List<String> = emptyList(),
    val activeGuardrailsEn: List<String> = emptyList(),
    val updatedAtMillis: Long = 0L
) {
    val isCalibrated: Boolean get() = answeredCount >= 4 || predictionCount >= 2

    fun biasDimensions(): List<BiasDimensionScore> = listOf(
        BiasDimensionScore(
            id = "discipline",
            labelId = "Disiplin Plan & Stop Loss",
            labelEn = "Plan & Stop-Loss Discipline",
            score = disciplineScore,
            summaryId = if (disciplineScore >= 70) "Konsisten patuh pada batas rugi & rencana awal." else "Sering tergoda menggeser atau menghapus batas rugi.",
            summaryEn = if (disciplineScore >= 70) "Consistent adherence to initial stops & plan." else "Tends to widen or override initial stop-loss rules."
        ),
        BiasDimensionScore(
            id = "fomo",
            labelId = "Kendali Anti-FOMO",
            labelEn = "FOMO Impulse Control",
            score = fomoResistanceScore,
            summaryId = if (fomoResistanceScore >= 70) "Tidak mudah tergiur mengejar reli harga yang sudah jauh." else "Rentan terpancing membeli saat harga sudah melonjak tinggi.",
            summaryEn = if (fomoResistanceScore >= 70) "Resists chasing extended parabolic moves." else "Prone to chasing sudden green spikes out of fear of missing out."
        ),
        BiasDimensionScore(
            id = "composure",
            labelId = "Ketenangan Pasca-Loss",
            labelEn = "Loss Composure",
            score = lossComposureScore,
            summaryId = if (lossComposureScore >= 70) "Mampu jeda & menjaga kepala dingin setelah rugi." else "Berisiko masuk mode balas dendam (revenge trading) usai rugi.",
            summaryEn = if (lossComposureScore >= 70) "Stays calm and takes structured breaks after losses." else "At risk of emotional revenge trading after consecutive losses."
        ),
        BiasDimensionScore(
            id = "calibration",
            labelId = "Kalibrasi Prediksi & Keyakinan",
            labelEn = "Prediction & Confidence Calibration",
            score = confidenceCalibrationScore,
            summaryId = if (confidenceCalibrationScore >= 70) "Tingkat yakin selaras dengan probabilitas nyata." else "Cenderung terlalu yakin tanpa validasi risiko dua arah.",
            summaryEn = if (confidenceCalibrationScore >= 70) "Confidence level matches realistic market probabilities." else "Tends toward overconfidence without two-sided scenario checks."
        ),
        BiasDimensionScore(
            id = "patience",
            labelId = "Kesabaran Menunggu Setup",
            labelEn = "Setup Patience & Profit Letting",
            score = patienceScore,
            summaryId = if (patienceScore >= 70) "Sabar menunggu zona terbaik dan membiarkan profit berkembang." else "Sering buru-buru entry atau memotong profit terlalu cepat.",
            summaryEn = if (patienceScore >= 70) "Waits for high-value zones and lets winners mature." else "Prone to premature entries or cutting winning trades too early."
        ),
        BiasDimensionScore(
            id = "objectivity",
            labelId = "Objektivitas Data vs Hype",
            labelEn = "Data Objectivity vs Hype",
            score = objectivityScore,
            summaryId = if (objectivityScore >= 70) "Keputusan berdasar data teknikal & struktur harga." else "Masih mudah dipengaruhi opini luar atau firasat spontan.",
            summaryEn = if (objectivityScore >= 70) "Bases entries on structure and technical evidence." else "Easily swayed by social hype or unverified gut feelings."
        )
    )
}

object CognitivePsychologyEngine {

    const val TOTAL_QUIZ_QUESTIONS = 8

    fun buildInteractiveQuestions(
        snapshots: Map<String, MarketAssetSnapshot>,
        usdToIdrRate: Double = 16_350.0,
        language: AppLanguage = AppLanguage.ID
    ): List<PsychologyQuestion> {
        val validSnaps = snapshots.values
            .filter { it.lastPrice > 0.0 && it.dailyCandles.size >= 12 }
            .sortedByDescending { abs(it.changePercent) }

        val firstSnap = validSnaps.firstOrNull { abs(it.changePercent) >= 0.4 } ?: validSnaps.firstOrNull()
        val secondSnap = validSnaps.firstOrNull { it.asset.tvSymbol != firstSnap?.asset?.tvSymbol }

        val prompt1 = firstSnap?.let { buildLivePrompt(it, usdToIdrRate, language) }
        val prompt2 = secondSnap?.let { buildLivePrompt(it, usdToIdrRate, language) }

        val q1HeadlineId = if (prompt1 != null) {
            "Lihat ${prompt1.symbol} saat ini (${prompt1.priceFormatted}, ${PriceFormatter.formatPercent(prompt1.changePercent)}). Bagaimana cara berpikirmu membaca pergerakan berikutnya?"
        } else {
            "Sebuah saham unggulan hari ini naik +4.2% menembus area ramai dengan RSI 69. Bagaimana analisamu?"
        }
        val q1HeadlineEn = if (prompt1 != null) {
            "Looking at ${prompt1.symbol} right now (${prompt1.priceFormatted}, ${PriceFormatter.formatPercent(prompt1.changePercent)}), how does your mind read the next move?"
        } else {
            "A leading stock is up +4.2% today pushing into an active zone with RSI 69. What is your read?"
        }

        val q4HeadlineId = if (prompt2 != null) {
            "Sekarang perhatikan ${prompt2.symbol} (${prompt2.priceFormatted}, ${PriceFormatter.formatPercent(prompt2.changePercent)}). Prediksi arahmu & seberapa yakin kamu?"
        } else {
            "Sebuah aset kripto utama konsolidasi datar setelah turun -5% minggu lalu. Apa prediksi dan langkahmu?"
        }
        val q4HeadlineEn = if (prompt2 != null) {
            "Now inspect ${prompt2.symbol} (${prompt2.priceFormatted}, ${PriceFormatter.formatPercent(prompt2.changePercent)}). What is your directional call & conviction?"
        } else {
            "A major crypto asset is consolidating sideways after dipping -5% last week. What is your call and next step?"
        }

        return listOf(
            PsychologyQuestion(
                id = "q1_live_pred_momentum",
                number = 1,
                kind = PsychologyQuestionKind.LIVE_PRICE_PREDICTION,
                categoryBadgeId = if (prompt1 != null) "Prediksi Live • ${prompt1.symbol}" else "Simulasi Prediksi Harga",
                categoryBadgeEn = if (prompt1 != null) "Live Call • ${prompt1.symbol}" else "Price Prediction Drill",
                questionId = q1HeadlineId,
                questionEn = q1HeadlineEn,
                marketPrompt = prompt1,
                options = listOf(
                    PsychologyQuestionOption(
                        id = "q1_wait_pullback",
                        labelId = "Lanjut naik, tapi saya tunggu koreksi sehat ke Support dulu",
                        labelEn = "Likely higher, wait for a healthy pullback to Support first",
                        insightId = "Bagus! Kamu memisahkan antara arah tren dan titik masuk yang aman agar tidak FOMO.",
                        insightEn = "Great discipline! You separate trend direction from entry timing to avoid FOMO.",
                        disciplineDelta = 12, fomoDelta = 14, composureDelta = 6, confidenceDelta = 10, patienceDelta = 14, objectivityDelta = 10,
                        impliedPrediction = PredictionDirection.BULLISH,
                        impliedConfidencePct = 68
                    ),
                    PsychologyQuestionOption(
                        id = "q1_buy_immediately",
                        labelId = "Pasti lanjut terbang — langsung beli sekarang sebelum ketinggalan!",
                        labelEn = "Definitely flying higher — buy right now before missing out!",
                        insightId = "Waspada sinyal FOMO: terburu-buru masuk tanpa menunggu harga koreksi sering memperbesar risiko terkena pucuk.",
                        insightEn = "FOMO watch: rushing in without pullback planning increases top-tick risk.",
                        disciplineDelta = -8, fomoDelta = -18, composureDelta = -6, confidenceDelta = -12, patienceDelta = -14, objectivityDelta = -8,
                        impliedPrediction = PredictionDirection.BULLISH,
                        impliedConfidencePct = 90
                    ),
                    PsychologyQuestionOption(
                        id = "q1_predict_reversal",
                        labelId = "Kemungkinan konsolidasi atau turun — cek RSI & Sinyal App dulu",
                        labelEn = "Likely consolidates or pulls back — inspect RSI & App Signal first",
                        insightId = "Pendekatan objektif: kamu mengutamakan verifikasi indikator sebelum mengambil posisi.",
                        insightEn = "Objective mindset: you verify indicators before committing capital.",
                        disciplineDelta = 10, fomoDelta = 12, composureDelta = 8, confidenceDelta = 12, patienceDelta = 10, objectivityDelta = 14,
                        impliedPrediction = PredictionDirection.SIDEWAYS,
                        impliedConfidencePct = 62
                    ),
                    PsychologyQuestionOption(
                        id = "q1_too_scared",
                        labelId = "Takut salah tebak — lebih baik tidak usah lihat dulu",
                        labelEn = "Afraid of guessing wrong — stay out completely",
                        insightId = "Hati-hati itu baik, tapi menghindari setiap setup meski data mendukung bisa membuatmu kehilangan peluang terukur.",
                        insightEn = "Caution helps, yet avoiding every valid setup can stall compounding.",
                        disciplineDelta = 2, fomoDelta = 8, composureDelta = -4, confidenceDelta = -6, patienceDelta = 2, objectivityDelta = 0,
                        impliedPrediction = PredictionDirection.SIDEWAYS,
                        impliedConfidencePct = 50
                    )
                )
            ),
            PsychologyQuestion(
                id = "q2_fomo_spike",
                number = 2,
                kind = PsychologyQuestionKind.SCENARIO,
                categoryBadgeId = "Psikologi Kejar Harga",
                categoryBadgeEn = "FOMO Stress Test",
                questionId = "Aset inceranmu tiba-tiba melesat +7% dalam 1 jam sebelum kamu sempat beli. Isi pikiranmu saat itu?",
                questionEn = "Your watchlist asset suddenly spikes +7% in 1 hour before you enter. What goes through your mind?",
                options = listOf(
                    PsychologyQuestionOption(
                        id = "q2_let_it_go",
                        labelId = "Relakan saja — masih banyak peluang lain sesuai rencana",
                        labelEn = "Let it go — plenty of other setups will match my plan",
                        insightId = "Pikiranmu stabil terhadap rasa takut ketinggalan. Ini ciri utama trader yang tahan lama.",
                        insightEn = "Strong FOMO immunity — a core trait of consistently profitable traders.",
                        disciplineDelta = 12, fomoDelta = 18, composureDelta = 10, patienceDelta = 12, objectivityDelta = 8
                    ),
                    PsychologyQuestionOption(
                        id = "q2_small_chase",
                        labelId = "Gatal ingin masuk, jadi masuk setengah porsi saja agar tetap ikut",
                        labelEn = "Tempted to jump in, so I enter half size just to participate",
                        insightId = "Membagi ukuran adalah kompromi lumayan, tapi tetap lebih baik menunggu retest agar rasio untung/rugi sehat.",
                        insightEn = "Half-sizing softens risk, though waiting for a retest protects your R:R even better.",
                        disciplineDelta = 2, fomoDelta = -4, composureDelta = 2, confidenceDelta = 4, patienceDelta = -4
                    ),
                    PsychologyQuestionOption(
                        id = "q2_full_fomo",
                        labelId = "Harus masuk sekarang juga atau saya akan menyesal seharian!",
                        labelEn = "Must get in right now or I'll regret it all day!",
                        insightId = "Terdeteksi dorongan FOMO kuat. Aturan jeda 15 menit akan sangat melindungi modalmu.",
                        insightEn = "Strong FOMO trigger detected. A mandatory 15-minute cooldown will protect your capital.",
                        disciplineDelta = -12, fomoDelta = -22, composureDelta = -10, confidenceDelta = -10, patienceDelta = -14
                    )
                )
            ),
            PsychologyQuestion(
                id = "q3_stoploss_pain",
                number = 3,
                kind = PsychologyQuestionKind.SCENARIO,
                categoryBadgeId = "Batas Risiko & Stop Loss",
                categoryBadgeEn = "Stop-Loss Integrity",
                questionId = "Posisi kamu turun menyentuh batas Stop Loss (-4%) yang sudah kamu tentukan di awal. Apa keputusanmu?",
                questionEn = "Your open trade drops to your pre-planned Stop Loss (-4%). What do you actually do?",
                options = listOf(
                    PsychologyQuestionOption(
                        id = "q3_honor_sl",
                        labelId = "Cut loss langsung sesuai rencana, modal utama harus terlindungi",
                        labelEn = "Cut loss immediately as planned — capital comes first",
                        insightId = "Disiplin eksekusi sangat tinggi. Memotong rugi kecil adalah perisai terbesar portofolio.",
                        insightEn = "Top-tier execution discipline. Taking planned small losses protects your equity curve.",
                        disciplineDelta = 18, composureDelta = 14, confidenceDelta = 8, objectivityDelta = 10
                    ),
                    PsychologyQuestionOption(
                        id = "q3_widen_sl",
                        labelId = "Geser Stop Loss sedikit lebih bawah, siapa tahu langsung mantul",
                        labelEn = "Widen the Stop Loss slightly lower hoping for a bounce",
                        insightId = "Hati-hati: menggeser SL saat sedang rugi adalah bias Loss Aversion yang sering mengubah rugi kecil jadi rugi besar.",
                        insightEn = "Watch out: widening stops mid-loss is classic Loss Aversion turning small cuts into deep drawdowns.",
                        disciplineDelta = -16, composureDelta = -10, confidenceDelta = -8, objectivityDelta = -10
                    ),
                    PsychologyQuestionOption(
                        id = "q3_remove_sl_dca",
                        labelId = "Hapus Stop Loss & tambah beli (average down) agar cepat impas",
                        labelEn = "Remove Stop Loss & average down aggressively to break even",
                        insightId = "Risiko kritis terdeteksi: menambah posisi yang sedang kalah tanpa konfirmasi bisa menguras portofolio.",
                        insightEn = "Critical bias alert: adding to an invalidated loser exposes your account to severe drawdown.",
                        disciplineDelta = -24, composureDelta = -18, confidenceDelta = -14, objectivityDelta = -16
                    )
                )
            ),
            PsychologyQuestion(
                id = "q4_live_pred_structure",
                number = 4,
                kind = PsychologyQuestionKind.LIVE_PRICE_PREDICTION,
                categoryBadgeId = if (prompt2 != null) "Kalibrasi Prediksi • ${prompt2.symbol}" else "Kalibrasi Keyakinan",
                categoryBadgeEn = if (prompt2 != null) "Calibration • ${prompt2.symbol}" else "Confidence Calibration",
                questionId = q4HeadlineId,
                questionEn = q4HeadlineEn,
                marketPrompt = prompt2,
                options = listOf(
                    PsychologyQuestionOption(
                        id = "q4_calm_data_bull",
                        labelId = "Cenderung Naik terukur (keyakinan 65%) berdasar struktur Support & RSI",
                        labelEn = "Measured Bullish (65% conviction) based on Support & RSI structure",
                        insightId = "Keyakinan 60–70% adalah kalibrasi sehat: cukup percaya diri untuk bertindak, tetap sadar pasar bisa berbalik.",
                        insightEn = "60–70% conviction is healthy probabilistic thinking: decisive yet risk-aware.",
                        disciplineDelta = 10, composureDelta = 8, confidenceDelta = 16, patienceDelta = 8, objectivityDelta = 14,
                        impliedPrediction = PredictionDirection.BULLISH,
                        impliedConfidencePct = 65
                    ),
                    PsychologyQuestionOption(
                        id = "q4_calm_data_bear",
                        labelId = "Ragu / Cenderung Turun (keyakinan 65%) — lebih aman defensif / Wait & See",
                        labelEn = "Sideways or Bearish (65% conviction) — stay defensive / Wait & See",
                        insightId = "Sikap defensif berbasis data mencegah pemaksaan entry saat kondisi belum jelas.",
                        insightEn = "Data-led caution prevents forced entries when market structure is unclear.",
                        disciplineDelta = 10, fomoDelta = 10, composureDelta = 10, confidenceDelta = 14, patienceDelta = 12, objectivityDelta = 12,
                        impliedPrediction = PredictionDirection.BEARISH,
                        impliedConfidencePct = 65
                    ),
                    PsychologyQuestionOption(
                        id = "q4_100_percent_sure",
                        labelId = "Saya yakin 95%+ arahnya pasti sesuai firasat saya, all-in saja!",
                        labelEn = "95%+ certain of my gut feeling — time to size up heavily!",
                        insightId = "Overconfidence terdeteksi: di pasar finansial tidak ada kepastian 95%, selalu siapkan skenario cadangan.",
                        insightEn = "Overconfidence warning: markets operate on probabilities, never 95% certainties.",
                        disciplineDelta = -10, fomoDelta = -8, composureDelta = -8, confidenceDelta = -22, patienceDelta = -8, objectivityDelta = -14,
                        impliedPrediction = PredictionDirection.BULLISH,
                        impliedConfidencePct = 95
                    )
                )
            ),
            PsychologyQuestion(
                id = "q5_profit_patience",
                number = 5,
                kind = PsychologyQuestionKind.SCENARIO,
                categoryBadgeId = "Menjaga Profit",
                categoryBadgeEn = "Winner Patience",
                questionId = "Trade kamu baru profit +3%, padahal target teknikal (TP1) masih di +10%. Bagaimana reaksimu?",
                questionEn = "Your trade is up +3%, while your technical target (TP1) sits at +10%. How do you handle it?",
                options = listOf(
                    PsychologyQuestionOption(
                        id = "q5_hold_or_trail",
                        labelId = "Tahan ke target & naikkan Stop Loss ke titik impas (breakeven)",
                        labelEn = "Hold for TP1 & trail Stop Loss to breakeven",
                        insightId = "Sempurna! Melindungi modal di breakeven sambil memberi ruang profit tumbuh memaksimalkan Risk-Reward.",
                        insightEn = "Smart execution: moving to breakeven removes downside while capturing asymmetric upside.",
                        disciplineDelta = 14, composureDelta = 10, confidenceDelta = 8, patienceDelta = 18, objectivityDelta = 8
                    ),
                    PsychologyQuestionOption(
                        id = "q5_take_early_fear",
                        labelId = "Langsung jual semua sekarang — takut profit +3% ini hilang lagi!",
                        labelEn = "Close everything immediately — afraid this +3% gain disappears!",
                        insightId = "Terlalu cepat memotong profit membuat kerugian -4% nanti butuh beberapa kali menang hanya untuk balik modal.",
                        insightEn = "Cutting winners too early breaks Risk/Reward math over the long run.",
                        disciplineDelta = -2, composureDelta = -6, confidenceDelta = -6, patienceDelta = -16
                    ),
                    PsychologyQuestionOption(
                        id = "q5_greedy_no_plan",
                        labelId = "Hapus batas TP dan berharap bisa naik +50% tanpa strategi keluar",
                        labelEn = "Remove take-profit completely hoping for a +50% moonshot",
                        insightId = "Euforia tanpa rencana exit sering berujung profit berubah menjadi rugi saat tren berbalik.",
                        insightEn = "Euphoria without an exit rule often turns paper gains into losses on reversals.",
                        disciplineDelta = -8, fomoDelta = -8, confidenceDelta = -10, patienceDelta = -4, objectivityDelta = -8
                    )
                )
            ),
            PsychologyQuestion(
                id = "q6_revenge_loop",
                number = 6,
                kind = PsychologyQuestionKind.SCENARIO,
                categoryBadgeId = "Pemulihan Mental",
                categoryBadgeEn = "Tilt & Revenge Recovery",
                questionId = "Kamu baru saja rugi 2 kali berturut-turut hari ini. Pikiran apa yang langsung terasa paling tepat?",
                questionEn = "You just took 2 losses in a row today. What feels like the right move next?",
                options = listOf(
                    PsychologyQuestionOption(
                        id = "q6_cool_off",
                        labelId = "Tutup layar & istirahat hari ini, lanjut evaluasi saat pikiran jernih",
                        labelEn = "Step away for today and review calmly with a clear head",
                        insightId = "Mental juara! Mengetahui kapan berhenti jauh lebih bernilai daripada memaksakan transaksi saat lelah.",
                        insightEn = "Pro mindset: knowing when to step back saves more money than any indicator.",
                        disciplineDelta = 14, fomoDelta = 10, composureDelta = 20, patienceDelta = 12, objectivityDelta = 10
                    ),
                    PsychologyQuestionOption(
                        id = "q6_half_risk_retry",
                        labelId = "Kurangi ukuran risiko 50% dan hanya masuk kalau ada skor sinyal > 75",
                        labelEn = "Cut risk size by 50% and only take A+ setups (score > 75)",
                        insightId = "Penyesuaian defensif yang cerdas untuk mengembalikan ritme tanpa membahayakan modal.",
                        insightEn = "Smart defensive throttle: shrinking risk rebuilds confidence safely.",
                        disciplineDelta = 10, fomoDelta = 6, composureDelta = 12, confidenceDelta = 6, patienceDelta = 8
                    ),
                    PsychologyQuestionOption(
                        id = "q6_double_lot",
                        labelId = "Gandakan ukuran lot di trade berikutnya supaya langsung balik modal!",
                        labelEn = "Double position size on the next trade to win everything back fast!",
                        insightId = "Peringatan Revenge Trading! Menggandakan risiko saat mental terguncang adalah penyebab utama akun terkuras.",
                        insightEn = "Revenge Trading alert! Doubling down under stress is the fastest path to account blowups.",
                        disciplineDelta = -18, fomoDelta = -14, composureDelta = -24, confidenceDelta = -14, objectivityDelta = -14
                    )
                )
            ),
            PsychologyQuestion(
                id = "q7_signal_vs_hype",
                number = 7,
                kind = PsychologyQuestionKind.SCENARIO,
                categoryBadgeId = "Data vs Opini Sosial",
                categoryBadgeEn = "Signal vs Crowd Hype",
                questionId = "Analisis Teknikal aplikasi memberi skor rendah (35/100 - Hindari), tapi media sosial ramai bilang 'pasti naik'. Pilihanmu?",
                questionEn = "The app's Technical Engine scores an asset 35/100 (Avoid), yet social feeds scream 'easy moonshot'. What do you do?",
                options = listOf(
                    PsychologyQuestionOption(
                        id = "q7_trust_data",
                        labelId = "Patuhi data teknikal & tunggu sampai struktur membaik di atas 65/100",
                        labelEn = "Respect technical structure & wait until score improves > 65/100",
                        insightId = "Objektivitas tinggi! Kamu tidak mudah disetir keramaian sosial saat probabilitas tidak mendukung.",
                        insightEn = "High objectivity: you filter out social noise when odds are weak.",
                        disciplineDelta = 12, fomoDelta = 12, patienceDelta = 10, objectivityDelta = 18
                    ),
                    PsychologyQuestionOption(
                        id = "q7_buy_hype_small",
                        labelId = "Ikut beli kecil-kecilan karena tidak mau ketinggalan kalau rumor benar",
                        labelEn = "Buy a small amount just in case the social rumor is right",
                        insightId = "Rumor tanpa konfirmasi grafik berisiko tinggi menjadi jebakan likuiditas bagi trader ritel.",
                        insightEn = "Acting on rumors over price structure often turns retail entries into exit liquidity.",
                        disciplineDelta = -6, fomoDelta = -10, confidenceDelta = -4, objectivityDelta = -10
                    ),
                    PsychologyQuestionOption(
                        id = "q7_ignore_data",
                        labelId = "Abaikan angka teknikal, yang penting ikut sentimen keramaian!",
                        labelEn = "Ignore technical data — crowd momentum is all that matters!",
                        insightId = "Mengabaikan peringatan teknikal membuatmu rentan membeli tepat saat pihak besar melakukan distribusi.",
                        insightEn = "Ignoring risk warnings leaves you vulnerable to buying right into institutional distribution.",
                        disciplineDelta = -14, fomoDelta = -16, composureDelta = -8, confidenceDelta = -12, objectivityDelta = -20
                    )
                )
            ),
            PsychologyQuestion(
                id = "q8_risk_comfort",
                number = 8,
                kind = PsychologyQuestionKind.SCENARIO,
                categoryBadgeId = "Kalibrasi Risiko Nyaman",
                categoryBadgeEn = "Risk Comfort Zone",
                questionId = "Berapa risiko rugi per transaksi yang membuatmu tetap tenang & jernih mengambil keputusan?",
                questionEn = "Which risk-per-trade limit keeps your mind calm and objective?",
                options = listOf(
                    PsychologyQuestionOption(
                        id = "q8_low_1pct",
                        labelId = "Konservatif: 0.5% – 1.0% dari total modal per transaksi",
                        labelEn = "Conservative: 0.5% – 1.0% of total capital per trade",
                        insightId = "Batas 1% membuatmu sanggup menahan 10x kesalahan tanpa stres — pondasi psikologi terbaik.",
                        insightEn = "1% sizing lets you survive 10 consecutive losses calmly — elite mental resilience.",
                        disciplineDelta = 12, composureDelta = 12, confidenceDelta = 8, objectivityDelta = 8
                    ),
                    PsychologyQuestionOption(
                        id = "q8_mid_2pct",
                        labelId = "Terukur: 1.5% – 2.0% dari modal jika skor sinyal kuat",
                        labelEn = "Measured: 1.5% – 2.0% of capital on high-conviction setups",
                        insightId = "Standar prop-desk modern: fleksibel namun tetap aman dari guncangan emosional.",
                        insightEn = "Modern prop-desk balance: solid growth while keeping drawdown stress low.",
                        disciplineDelta = 8, composureDelta = 6, confidenceDelta = 6, objectivityDelta = 6
                    ),
                    PsychologyQuestionOption(
                        id = "q8_high_5pct",
                        labelId = "Agresif: 4% – 10%+ per trade biar profit terasa cepat besar",
                        labelEn = "Aggressive: 4% – 10%+ per trade to grow profits fast",
                        insightId = "Ukuran besar otomatis memicu panik saat harga berbalik sedikit — kami sarankan pakai guardrail risiko rendah.",
                        insightEn = "Heavy sizing amplifies emotional panic on normal wicks — lower sizing protects focus.",
                        disciplineDelta = -12, fomoDelta = -8, composureDelta = -14, confidenceDelta = -10, objectivityDelta = -8
                    )
                )
            )
        )
    }

    private fun buildLivePrompt(
        snapshot: MarketAssetSnapshot,
        usdToIdrRate: Double,
        language: AppLanguage
    ): LiveMarketQuizPrompt {
        val analysis = if (snapshot.dailyCandles.size >= 14) {
            TechnicalEngine.analyzeTechnicals(
                symbol = snapshot.asset.symbol,
                candles = snapshot.dailyCandles,
                mode = StrategyMode.TRADING,
                category = snapshot.asset.category,
                language = language
            )
        } else null
        val isGold = snapshot.asset.symbol == "XAUUSD"
        val priceText = PriceFormatter.formatPriceDisplay(
            price = snapshot.lastPrice,
            isIdxStock = snapshot.asset.category == AssetCategory.IDX_STOCK,
            isIndex = snapshot.asset.category == AssetCategory.INDEX,
            isUsdIdr = snapshot.asset.symbol == "USDIDR",
            currency = com.example.util.DisplayCurrency.USD,
            usdToIdrRate = usdToIdrRate,
            compact = false,
            priceScale = snapshot.priceScale,
            isGoldSpot = isGold
        )
        return LiveMarketQuizPrompt(
            symbol = snapshot.asset.symbol,
            tvSymbol = snapshot.asset.tvSymbol,
            displayName = snapshot.asset.displayName,
            livePrice = snapshot.lastPrice,
            priceFormatted = priceText,
            changePercent = snapshot.changePercent,
            rsi14 = analysis?.indicators?.rsi14 ?: 50.0,
            appSignal = analysis?.decision?.name ?: "WAIT_AND_SEE",
            appScore = analysis?.totalScore ?: 55,
            sparklineCloses = snapshot.dailyCandles.takeLast(18).map { it.close }
                .ifEmpty { snapshot.sparklineCloses.takeLast(18) }
        )
    }

    fun evaluateProfile(
        answers: Map<String, String>,
        questions: List<PsychologyQuestion>,
        predictions: List<PricePredictionRecord>,
        journalAnalytics: TradingJournalAnalyticsReport,
        nowMillis: Long = System.currentTimeMillis()
    ): UserPsychologyProfile {
        var discipline = 55
        var fomo = 55
        var composure = 55
        var confidence = 55
        var patience = 55
        var objectivity = 55

        val optionLookup = questions.associateBy { it.id }
        var matchedAnswers = 0
        answers.forEach { (qId, optId) ->
            val opt = optionLookup[qId]?.options?.firstOrNull { it.id == optId } ?: return@forEach
            matchedAnswers++
            discipline += opt.disciplineDelta
            fomo += opt.fomoDelta
            composure += opt.composureDelta
            confidence += opt.confidenceDelta
            patience += opt.patienceDelta
            objectivity += opt.objectivityDelta
        }

        // Blend real Trading Journal emotional outcomes into Cognitive Bias scores
        if (journalAnalytics.totalTrades > 0) {
            val fomoTrades = journalAnalytics.psychologyBreakdown
                .firstOrNull { it.tag == TradePsychologyTag.FOMO }?.tradeCount ?: 0
            val revengeTrades = journalAnalytics.psychologyBreakdown
                .firstOrNull { it.tag == TradePsychologyTag.REVENGE }?.tradeCount ?: 0
            val fearTrades = journalAnalytics.psychologyBreakdown
                .firstOrNull { it.tag == TradePsychologyTag.FEAR }?.tradeCount ?: 0
            val disciplinedTrades = journalAnalytics.psychologyBreakdown
                .firstOrNull { it.tag == TradePsychologyTag.DISCIPLINED || it.tag == TradePsychologyTag.CONFIDENT }
                ?.tradeCount ?: 0

            discipline = ((discipline * 0.72) + (journalAnalytics.disciplineScore * 0.28)).roundToInt()
            fomo -= (fomoTrades * 7).coerceAtMost(24)
            composure -= ((revengeTrades * 9) + (fearTrades * 4)).coerceAtMost(28)
            patience += (disciplinedTrades * 3).coerceAtMost(12)
            if (journalAnalytics.followedSignalCount > journalAnalytics.overrideSignalCount) {
                objectivity += 6
            } else if (journalAnalytics.overrideSignalCount >= 2 &&
                journalAnalytics.overrideSignalAvgPnlPct < journalAnalytics.followedSignalAvgPnlPct
            ) {
                objectivity -= 10
            }
        }

        // Blend Price Prediction accuracy & overconfidence calibration
        val evaluatedPreds = predictions.filter { it.wasAccurate != null }
        val predAccuracyPct = if (evaluatedPreds.isNotEmpty()) {
            (evaluatedPreds.count { it.wasAccurate == true }.toDouble() / evaluatedPreds.size) * 100.0
        } else 0.0
        if (evaluatedPreds.isNotEmpty()) {
            val avgConfidence = evaluatedPreds.map { it.confidencePct }.average()
            val calibrationError = abs(avgConfidence - predAccuracyPct)
            confidence = when {
                calibrationError <= 12.0 && predAccuracyPct >= 55.0 -> confidence + 12
                calibrationError >= 30.0 -> confidence - 14
                else -> confidence
            }
            if (predAccuracyPct >= 60.0) {
                objectivity += 8
            }
        }

        val finalDiscipline = discipline.coerceIn(15, 98)
        val finalFomo = fomo.coerceIn(15, 98)
        val finalComposure = composure.coerceIn(15, 98)
        val finalConfidence = confidence.coerceIn(15, 98)
        val finalPatience = patience.coerceIn(15, 98)
        val finalObjectivity = objectivity.coerceIn(15, 98)

        val readiness = ((finalDiscipline * 0.24) +
            (finalFomo * 0.18) +
            (finalComposure * 0.18) +
            (finalConfidence * 0.14) +
            (finalPatience * 0.14) +
            (finalObjectivity * 0.12)).roundToInt().coerceIn(15, 98)

        val archetype = when {
            finalDiscipline >= 72 && finalFomo >= 70 && finalComposure >= 70 && finalObjectivity >= 70 ->
                CognitiveArchetype.SYSTEMATIC_STRATEGIST
            finalComposure < 45 || finalDiscipline < 45 ->
                CognitiveArchetype.IMPULSIVE_REACTOR
            finalFomo <= 50 && finalFomo <= finalPatience ->
                CognitiveArchetype.MOMENTUM_CHASER
            finalPatience <= 52 || (finalFomo >= 68 && finalConfidence <= 52) ->
                CognitiveArchetype.CAUTIOUS_HEDGER
            else ->
                CognitiveArchetype.BALANCED_ANALYST
        }

        val recommendedMaxRisk = when {
            finalComposure < 48 || finalDiscipline < 48 -> 0.8
            finalFomo < 52 || finalConfidence < 52 -> 1.0
            readiness >= 78 -> 2.0
            else -> 1.5
        }

        val lowestMetric = listOf(
            "discipline" to finalDiscipline,
            "fomo" to finalFomo,
            "composure" to finalComposure,
            "confidence" to finalConfidence,
            "patience" to finalPatience,
            "objectivity" to finalObjectivity
        ).minByOrNull { it.second }?.first ?: "discipline"

        val (blindId, blindEn) = when (lowestMetric) {
            "fomo" -> "Cenderung terburu-buru mengejar harga yang sudah naik tinggi (FOMO)." to
                "Tends to chase extended rallies out of fear of missing out (FOMO)."
            "composure" -> "Rentan melakukan transaksi emosional setelah mengalami rugi (Tilt/Revenge)." to
                "Vulnerable to emotional over-sizing or revenge trades after a loss."
            "confidence" -> "Keyakinan prediksi sering lebih tinggi daripada konfirmasi data (Overconfidence)." to
                "Forecast conviction sometimes exceeds actual technical confirmation."
            "patience" -> "Sering tergesa masuk sebelum pullback atau memotong profit terlalu cepat." to
                "Prone to early entries or taking small profits before target levels."
            "objectivity" -> "Keputusan masih mudah dipengaruhi keramaian/rumor dibanding struktur grafik." to
                "Social noise occasionally overrides objective chart signals."
            else -> "Konsistensi Stop Loss & aturan entry masih perlu dikunci sebelum eksekusi." to
                "Stop-Loss & pre-entry rule consistency needs tighter locking before execution."
        }

        val guardrailsId = buildList {
            if (finalFomo < 65) add("Blokir entry kejar candle jika RSI > 70 — tunggu retest Support.")
            if (finalDiscipline < 65) add("Kunci batas Stop Loss di Kalkulator sebelum membuka posisi.")
            if (finalComposure < 65) add("Jeda wajib 1 hari setelah 2 loss beruntun.")
            if (finalObjectivity < 65) add("Prioritaskan setup dengan Skor Teknikal >= 65/100.")
            add("Batas risiko ideal per transaksi untuk profilmu: ${String.format(Locale.US, "%.1f", recommendedMaxRisk)}% modal.")
        }
        val guardrailsEn = buildList {
            if (finalFomo < 65) add("Pause breakout chases when RSI > 70 — wait for Support retests.")
            if (finalDiscipline < 65) add("Lock your Stop Loss in the Calculator before placing any order.")
            if (finalComposure < 65) add("Enforce a cooldown break after 2 consecutive losses.")
            if (finalObjectivity < 65) add("Prioritize setups scoring >= 65/100 on the Technical Engine.")
            add("Ideal risk per trade for your mindset: ${String.format(Locale.US, "%.1f", recommendedMaxRisk)}% of capital.")
        }

        return UserPsychologyProfile(
            archetype = archetype,
            readinessScore = readiness,
            disciplineScore = finalDiscipline,
            fomoResistanceScore = finalFomo,
            lossComposureScore = finalComposure,
            confidenceCalibrationScore = finalConfidence,
            patienceScore = finalPatience,
            objectivityScore = finalObjectivity,
            answeredCount = matchedAnswers,
            totalQuestionsCount = TOTAL_QUIZ_QUESTIONS,
            predictionCount = predictions.size,
            evaluatedPredictionCount = evaluatedPreds.size,
            predictionAccuracyPct = predAccuracyPct,
            recommendedMaxRiskPct = recommendedMaxRisk,
            dominantBlindSpotId = if (matchedAnswers == 0 && predictions.isEmpty() && journalAnalytics.totalTrades == 0) {
                "Selesaikan 8 pertanyaan kuis di tab Psikologi untuk memetakan pola pikirmu."
            } else blindId,
            dominantBlindSpotEn = if (matchedAnswers == 0 && predictions.isEmpty() && journalAnalytics.totalTrades == 0) {
                "Complete the 8-question assessment in Psychology to map your thinking style."
            } else blindEn,
            activeGuardrailsId = guardrailsId,
            activeGuardrailsEn = guardrailsEn,
            updatedAtMillis = nowMillis
        )
    }

    fun evaluatePredictionAgainstPrice(
        record: PricePredictionRecord,
        latestPrice: Double
    ): PricePredictionRecord {
        if (!latestPrice.isFinite() || latestPrice <= 0.0 || record.startPrice <= 0.0) return record
        val movePct = ((latestPrice - record.startPrice) / record.startPrice) * 100.0
        // Consider move meaningful once >= 0.35% or after 30 minutes
        val elapsedMs = System.currentTimeMillis() - record.createdAtMillis
        if (abs(movePct) < 0.35 && elapsedMs < 30 * 60_000L) return record
        val accurate = when (record.predictedDirection) {
            PredictionDirection.BULLISH -> movePct >= 0.25
            PredictionDirection.BEARISH -> movePct <= -0.25
            PredictionDirection.SIDEWAYS -> abs(movePct) <= 1.25
        }
        return record.copy(
            evaluatedPrice = latestPrice,
            actualMovePct = movePct,
            wasAccurate = accurate
        )
    }

    fun buildAssetGuardrail(
        profile: UserPsychologyProfile,
        symbol: String,
        analysis: TechnicalAnalysisResult?,
        language: AppLanguage
    ): AppPsychologyGuardrail {
        val rsi = analysis?.indicators?.rsi14 ?: 50.0
        val decision = analysis?.decision ?: TradeDecision.WAIT_AND_SEE
        val score = analysis?.totalScore ?: 50
        val archTitle = if (language == AppLanguage.ID) profile.archetype.titleId else profile.archetype.titleEn
        val riskStr = String.format(Locale.US, "%.1f", profile.recommendedMaxRiskPct)

        return when {
            profile.fomoResistanceScore < 60 && (rsi >= 68.0 || (analysis?.priceChangePercent ?: 0.0) >= 3.5) -> {
                AppPsychologyGuardrail(
                    severity = "ALERT",
                    headlineId = "Peringatan FOMO ($archTitle)",
                    headlineEn = "FOMO Guardrail ($archTitle)",
                    messageId = "$symbol sedang panas (RSI ${rsi.roundToInt()}). Profil pikirmu rentan mengejar lonjakan — tunggu pullback ke area Support atau batasi risiko maksimal $riskStr%.",
                    messageEn = "$symbol is extended (RSI ${rsi.roundToInt()}). Your profile is prone to chasing spikes — wait for a Support pullback or cap risk at $riskStr%.",
                    suggestedMaxRiskPct = profile.recommendedMaxRiskPct
                )
            }
            decision == TradeDecision.AVOID || score < 48 -> {
                AppPsychologyGuardrail(
                    severity = "CAUTION",
                    headlineId = "Filter Objektivitas Data ($archTitle)",
                    headlineEn = "Objectivity Filter ($archTitle)",
                    messageId = "Skor teknikal $symbol rendah ($score/100). Jaga agar tidak memaksakan entry berdasarkan firasat atau ikut-ikutan.",
                    messageEn = "$symbol technical score is weak ($score/100). Avoid forcing an entry on gut feel or social hype.",
                    suggestedMaxRiskPct = minOf(profile.recommendedMaxRiskPct, 1.0)
                )
            }
            profile.patienceScore < 60 && decision == TradeDecision.STRONG_BUY -> {
                AppPsychologyGuardrail(
                    severity = "INFO",
                    headlineId = "Panduan Kesabaran ($archTitle)",
                    headlineEn = "Patience Coach ($archTitle)",
                    messageId = "Setup $symbol kuat ($score/100). Pasang Stop Loss sesuai rencana dan hindari menutup profit terlalu dini sebelum TP1 dengan risiko $riskStr%.",
                    messageEn = "$symbol setup is strong ($score/100). Honor your Stop Loss and resist cutting winners before TP1 with $riskStr% risk.",
                    suggestedMaxRiskPct = profile.recommendedMaxRiskPct
                )
            }
            else -> {
                AppPsychologyGuardrail(
                    severity = "INFO",
                    headlineId = "Mindset Sinkron • $archTitle (${profile.readinessScore}/100)",
                    headlineEn = "Mindset Synced • $archTitle (${profile.readinessScore}/100)",
                    messageId = "Skor kesiapan mental ${profile.readinessScore}/100. Batas risiko ideal untukmu pada $symbol adalah $riskStr% per posisi.",
                    messageEn = "Mental readiness score ${profile.readinessScore}/100. Recommended max risk on $symbol is $riskStr% per position.",
                    suggestedMaxRiskPct = profile.recommendedMaxRiskPct
                )
            }
        }
    }

    fun buildCalculatorGuardrail(
        profile: UserPsychologyProfile,
        currentRiskPct: Double,
        rrr: Double,
        language: AppLanguage
    ): AppPsychologyGuardrail {
        val ideal = profile.recommendedMaxRiskPct
        val idealStr = String.format(Locale.US, "%.1f", ideal)
        val curStr = String.format(Locale.US, "%.1f", currentRiskPct)
        val archTitle = if (language == AppLanguage.ID) profile.archetype.titleId else profile.archetype.titleEn

        return when {
            currentRiskPct > ideal + 0.6 -> AppPsychologyGuardrail(
                severity = "ALERT",
                headlineId = "Risiko Melebihi Batas Tenang ($archTitle)",
                headlineEn = "Risk Exceeds Calm Zone ($archTitle)",
                messageId = "Risiko $curStr% melebihi batas psikologi idealmu ($idealStr%). Turunkan ke $idealStr% agar emosi tidak terganggu saat terjadi pullback.",
                messageEn = "$curStr% risk exceeds your calm threshold ($idealStr%). Lowering to $idealStr% keeps decision-making objective during drawdowns.",
                suggestedMaxRiskPct = ideal
            )
            rrr > 0.0 && rrr < 1.5 -> AppPsychologyGuardrail(
                severity = "CAUTION",
                headlineId = "Rasio R:R Rendah (${String.format(Locale.US, "%.2f", rrr)}:1)",
                headlineEn = "Low Risk/Reward (${String.format(Locale.US, "%.2f", rrr)}:1)",
                messageId = "Untuk profil $archTitle, R:R di bawah 1.5:1 mudah memicu stres & overtrading. Pertimbangkan target TP lebih jauh atau tunggu harga entry lebih rendah.",
                messageEn = "For $archTitle, R:R below 1.5:1 increases drawdown stress. Consider waiting for a cleaner entry.",
                suggestedMaxRiskPct = ideal
            )
            else -> AppPsychologyGuardrail(
                severity = "INFO",
                headlineId = "Ukuran Posisi Selaras Psikologi ($idealStr% maks)",
                headlineEn = "Position Size Matches Mindset ($idealStr% max)",
                messageId = "Risiko $curStr% berada dalam zona nyaman untuk $archTitle (${profile.readinessScore}/100).",
                messageEn = "$curStr% risk fits comfortably inside the calm zone for $archTitle (${profile.readinessScore}/100).",
                suggestedMaxRiskPct = ideal
            )
        }
    }

    fun buildJournalPreTradeHint(
        profile: UserPsychologyProfile,
        symbol: String,
        appSignal: String,
        direction: String,
        language: AppLanguage
    ): String {
        val aligns = TradingJournalAnalyticsEngine.checkSignalAlignment(direction, appSignal)
        return if (language == AppLanguage.ID) {
            when {
                !aligns && profile.objectivityScore < 65 ->
                    "Cek Psikologi: Arah $direction berbeda dari Sinyal App ($appSignal). Pastikan entry $symbol ini memakai rencana tertulis, bukan FOMO."
                profile.fomoResistanceScore < 60 ->
                    "Pengingat Profil (${profile.archetype.titleId}): Cek apakah entry $symbol ini sudah di zona Support atau mengejar kenaikan."
                else ->
                    "Mindset ${profile.archetype.titleId} (${profile.readinessScore}/100) • Batas risiko ideal ${String.format(Locale.US, "%.1f", profile.recommendedMaxRiskPct)}%."
            }
        } else {
            when {
                !aligns && profile.objectivityScore < 65 ->
                    "Mindset Check: $direction overrides App Signal ($appSignal). Confirm this $symbol trade follows rules, not impulse."
                profile.fomoResistanceScore < 60 ->
                    "Profile Reminder (${profile.archetype.titleEn}): Verify this $symbol entry is near Support rather than chasing."
                else ->
                    "${profile.archetype.titleEn} (${profile.readinessScore}/100) • Ideal max risk ${String.format(Locale.US, "%.1f", profile.recommendedMaxRiskPct)}%."
            }
        }
    }
}
