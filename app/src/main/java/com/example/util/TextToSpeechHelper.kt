package com.example.util

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import java.util.Locale
import java.util.UUID

/**
 * Lifecycle-safe Android TextToSpeech controller optimized for Indonesian & English financial
 * narratives, worked mathematical examples, and Smart Summary audio playback.
 */
@Stable
class TradePulseTtsController(context: Context) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var isShutdown = false
    private var activeSpeechId: String? = null

    var isReady by mutableStateOf(false)
        private set

    var isSpeaking by mutableStateOf(false)
        private set

    var isUnavailable by mutableStateOf(false)
        private set

    init {
        try {
            tts = TextToSpeech(appContext) { status ->
                mainHandler.post {
                    if (isShutdown) return@post
                    if (status == TextToSpeech.SUCCESS) {
                        isReady = true
                        isUnavailable = false
                        configureListener()
                    } else {
                        isReady = false
                        isUnavailable = true
                    }
                }
            }
        } catch (_: Exception) {
            isReady = false
            isUnavailable = true
        }
    }

    private fun configureListener() {
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                mainHandler.post {
                    if (!isShutdown && utteranceId != null && utteranceId.startsWith(activeSpeechId.orEmpty())) {
                        isSpeaking = true
                    }
                }
            }

            override fun onDone(utteranceId: String?) {
                mainHandler.post {
                    if (!isShutdown && utteranceId != null && utteranceId.endsWith("_last")) {
                        isSpeaking = false
                    }
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                mainHandler.post {
                    if (!isShutdown) {
                        isSpeaking = false
                    }
                }
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                mainHandler.post {
                    if (!isShutdown) {
                        isSpeaking = false
                    }
                }
            }
        })
    }

    fun speak(rawText: String, language: AppLanguage) {
        val engine = tts ?: return
        if (!isReady || isShutdown) return

        val spoken = formatForNaturalSpeech(rawText, language)
        if (spoken.isBlank()) return

        stop()

        val targetLocale = if (language == AppLanguage.ID) {
            Locale.Builder().setLanguage("id").setRegion("ID").build()
        } else {
            Locale.US
        }
        val langResult = runCatching { engine.setLanguage(targetLocale) }.getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
        if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
            runCatching { engine.setLanguage(Locale.US) }
        }
        runCatching {
            engine.setSpeechRate(if (language == AppLanguage.ID) 0.98f else 1.0f)
            engine.setPitch(1.0f)
        }

        val chunks = splitIntoSpeechChunks(spoken, maxLen = 1_400)
        if (chunks.isEmpty()) return

        val speechSessionId = UUID.randomUUID().toString().take(8)
        activeSpeechId = speechSessionId
        isSpeaking = true

        chunks.forEachIndexed { idx, chunk ->
            val queueMode = if (idx == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            val suffix = if (idx == chunks.lastIndex) "_last" else "_$idx"
            runCatching {
                engine.speak(chunk, queueMode, null, "${speechSessionId}$suffix")
            }.onFailure {
                isSpeaking = false
            }
        }
    }

    fun stop() {
        activeSpeechId = null
        runCatching { tts?.stop() }
        isSpeaking = false
    }

    fun release() {
        isShutdown = true
        activeSpeechId = null
        isSpeaking = false
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
    }

    companion object {
        /**
         * Normalizes financial symbols, formulas, and bullets into clear, pleasant spoken text.
         */
        fun formatForNaturalSpeech(raw: String, language: AppLanguage): String {
            val isId = language == AppLanguage.ID
            var text = TextSanitizer.clean(raw)
                .replace("•", ". ")
                .replace("—", ", ")
                .replace("–", if (isId) " sampai " else " to ")
                .replace("->", if (isId) " menjadi " else " to ")
                .replace(">=", if (isId) " minimal " else " at least ")
                .replace("<=", if (isId) " maksimal " else " at most ")
                .replace("+/-", if (isId) " kurang lebih " else " plus or minus ")
                .replace("±", if (isId) " kurang lebih " else " plus or minus ")
                .replace("×", if (isId) " kali " else " times ")
                .replace("÷", if (isId) " dibagi " else " divided by ")
                .replace("=", if (isId) " sama dengan " else " equals ")
                .replace("&", if (isId) " dan " else " and ")
                .replace(Regex("(?i)\\bF&G\\b"), if (isId) "indeks sentimen pasar Fear and Greed" else "Fear and Greed sentiment index")
                .replace(Regex("(?i)\\bTP1\\b"), if (isId) "target profit satu" else "take profit one")
                .replace(Regex("(?i)\\bTP2\\b"), if (isId) "target profit dua" else "take profit two")
                .replace(Regex("(?i)\\bSL\\b"), if (isId) "batas rugi Stop Loss" else "Stop Loss limit")
                .replace(Regex("(?i)\\bRRR\\b"), if (isId) "rasio potensi imbal hasil terhadap risiko" else "Risk to Reward Ratio")
                .replace(Regex("(?i)\\bATR[-]?14\\b"), if (isId) "volatilitas harian ATR 14" else "ATR 14 volatility")
                .replace(Regex("(?i)\\bRSI[-]?14\\b"), if (isId) "indikator momentum RSI 14" else "RSI 14 momentum indicator")
                .replace(Regex("(?i)\\bEMA[-]?20\\b"), if (isId) "rata-rata pergerakan eksponensial EMA 20" else "EMA 20 moving average")
                .replace(Regex("(?i)\\bEMA[-]?50\\b"), if (isId) "rata-rata pergerakan eksponensial EMA 50" else "EMA 50 moving average")
                .replace(Regex("(?i)\\bSMA[-]?200\\b"), if (isId) "tren jangka panjang SMA 200" else "long-term SMA 200 trend")
                .replace(Regex("(?i)\\bBBCA\\b"), if (isId) "Saham Bank BCA" else "Bank BCA stock")
                .replace(Regex("(?i)\\bNVDA\\b"), if (isId) "Saham Nvidia" else "Nvidia stock")
                .replace(Regex("(?i)\\bAAPL\\b"), if (isId) "Saham Apple" else "Apple stock")
                .replace(Regex("(?i)\\bAMZN\\b"), if (isId) "Saham Amazon" else "Amazon stock")
                .replace(Regex("(?i)\\bLLY\\b"), if (isId) "Saham Eli Lilly" else "Eli Lilly stock")
                .replace(Regex("(?i)\\bSPY\\b|\\bVOO\\b"), if (isId) "ETF S and P 500" else "S and P 500 ETF")
                .replace(Regex("(?i)\\bBTC\\b"), if (isId) "Aset Kripto Bitcoin" else "Bitcoin cryptocurrency")
                .replace(Regex("(?i)\\bXAUUSD\\b"), if (isId) "Logam Mulia Emas Spot" else "Spot Gold XAU")
                .replace(Regex("(?i)\\bUSDIDR\\b"), if (isId) "Kurs Dolar terhadap Rupiah" else "USD to IDR exchange rate")
                .replace(Regex("(?i)\\bIHSG\\b"), if (isId) "Indeks Harga Saham Gabungan" else "Jakarta Composite Index IHSG")
                .replace(Regex("(?i)\\bSPX\\b"), if (isId) "Indeks S and P 500" else "S and P 500 index")
                .replace(Regex("(?i)\\bNDX\\b"), if (isId) "Indeks Nasdaq 100" else "Nasdaq 100 index")
                .replace(Regex("(?i)\\bDXY\\b"), if (isId) "Indeks Kekuatan Dolar Amerika DXY" else "US Dollar Index DXY")
                .replace(Regex("(?i)\\bP&L\\b"), if (isId) "keuntungan dan kerugian" else "profit and loss")
                .replace(Regex("(?i)\\bDCA\\b"), if (isId) "strategi pembelian bertahap DCA" else "Dollar Cost Averaging strategy")
                .replace("sqrt(", if (isId) "akar kuadrat dari " else "square root of ")
                .replace("ln(", if (isId) "logaritma natural dari " else "natural log of ")
                .replace("f*", if (isId) "fraksi optimal Kelly" else "optimal Kelly fraction")
                .replace("%", if (isId) " persen" else " percent")
                .replace("Rp", if (isId) "Rupiah " else "Indonesian Rupiah ")
                .replace("$", if (isId) "Dolar AS " else "US Dollars ")

            // Turn numbered section headings into gentle natural pauses
            text = text
                .replace(Regex("""\n+"""), ". ")
                .replace(Regex("""\s{2,}"""), " ")
                .replace(Regex("""\.\s*\.+"""), ". ")
                .trim()
            return text
        }

        private fun splitIntoSpeechChunks(text: String, maxLen: Int): List<String> {
            if (text.length <= maxLen) return listOf(text)
            val result = mutableListOf<String>()
            var remaining = text
            while (remaining.length > maxLen) {
                var cut = remaining.lastIndexOf(". ", maxLen)
                if (cut < maxLen / 3) cut = remaining.lastIndexOf(", ", maxLen)
                if (cut < maxLen / 3) cut = remaining.lastIndexOf(' ', maxLen)
                if (cut <= 0) cut = maxLen
                result.add(remaining.substring(0, cut + 1).trim())
                remaining = remaining.substring(cut + 1).trim()
            }
            if (remaining.isNotBlank()) result.add(remaining)
            return result
        }
    }
}

@Composable
fun rememberTradePulseTts(): TradePulseTtsController {
    val context = LocalContext.current
    val controller = remember(context) { TradePulseTtsController(context) }
    DisposableEffect(controller) {
        onDispose { controller.release() }
    }
    return controller
}
