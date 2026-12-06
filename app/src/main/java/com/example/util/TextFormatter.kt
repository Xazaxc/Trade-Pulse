package com.example.util

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.abs

enum class AppLanguage(val code: String) {
    ID("ID"),
    EN("EN")
}

enum class DisplayCurrency(val code: String) {
    USD("USD"),
    IDR("IDR")
}

/**
 * Anti-Markdown & Anti-LaTeX Sanitizer.
 * Strictly strips raw Markdown formatting tokens (**, *, #, `, _, ~~) and LaTeX markers
 * so AI responses render as clean, readable Apple-style typography.
 */
object TextSanitizer {
    private val latexBlockRegex = Regex("""\$\$[\s\S]*?\$\$""")
    private val latexInlineRegex = Regex("""\$([^$]+)\$""")
    private val htmlTagRegex = Regex("""</?[a-zA-Z][^>]*>""")
    private val markdownLinkRegex = Regex("""\[([^\]]+)\]\((?:https?://|www\.)[^)]+\)""", RegexOption.IGNORE_CASE)
    private val parenUrlRegex = Regex("""\(\s*(?:https?://|www\.|news\.google\.com|google\.com/search|vertexaisearch\.cloud\.google\.com)\S*?\s*\)""", RegexOption.IGNORE_CASE)
    private val bracketUrlRegex = Regex("""\[\s*(?:https?://|www\.|news\.google\.com|google\.com/search|vertexaisearch\.cloud\.google\.com)\S*?\s*\]""", RegexOption.IGNORE_CASE)
    private val bareUrlRegex = Regex("""(?:https?://|www\.|news\.google\.com/|google\.com/search|vertexaisearch\.cloud\.google\.com)\S*""", RegexOption.IGNORE_CASE)
    private val headingPrefixRegex = Regex("""(?m)^\s*#{1,6}\s*""")
    private val bulletPrefixRegex = Regex("""(?m)^\s*[-*•]\s+""")
    private val codeFenceRegex = Regex("""```[a-zA-Z]*""")
    private val multiSpacesRegex = Regex("""[ \t]{2,}""")
    private val multiNewlinesRegex = Regex("""\n{3,}""")

    fun clean(raw: String): String {
        if (raw.isBlank()) return ""
        var text = raw
        text = codeFenceRegex.replace(text, "")
        text = htmlTagRegex.replace(text, " ")
        text = text.replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&nbsp;", " ")
        text = latexBlockRegex.replace(text) { it.value.replace("$", "") }
        text = latexInlineRegex.replace(text) { it.groupValues[1] }
        text = markdownLinkRegex.replace(text) { it.groupValues[1] }
        text = parenUrlRegex.replace(text, "")
        text = bracketUrlRegex.replace(text, "")
        text = bareUrlRegex.replace(text, "")
        text = headingPrefixRegex.replace(text, "")
        text = text.replace("**", "")
            .replace("__", "")
            .replace("~~", "")
            .replace("`", "")
            .replace("*", "")
            .replace("#", "")
            .replace("\\(", "")
            .replace("\\)", "")
            .replace("\\[", "")
            .replace("\\]", "")
        text = bulletPrefixRegex.replace(text, "• ")
        text = multiSpacesRegex.replace(text, " ")
        text = Regex("""(?m)^[ \t]+""").replace(text, "")
        text = multiNewlinesRegex.replace(text, "\n\n")
        return text.trim()
    }
}

object PriceFormatter {
    private const val TROY_OUNCE_IN_GRAMS = 31.1034768

    private val idSymbols = DecimalFormatSymbols(Locale.forLanguageTag("id-ID")).apply {
        groupingSeparator = '.'
        decimalSeparator = ','
    }
    private val usSymbols = DecimalFormatSymbols(Locale.US).apply {
        groupingSeparator = ','
        decimalSeparator = '.'
    }

    /**
     * Resolves clean, institutional USD decimal places (Apple Stocks / Bloomberg style):
     * - >= $0.10 & Gold Spot: always crisp 2 decimals (`$0.58`, `$1.25`, `$189.45`, `$2,645.12`, `$97,420.50`)
     * - $0.01 .. < $0.10: 3 decimals (`$0.048`)
     * - $0.001 .. < $0.01: 4 decimals (`$0.0048`)
     * - < $0.001: 6 decimals for ultra-micro tokens (`$0.000012`)
     */
    @Suppress("UNUSED_PARAMETER")
    fun resolveUsdDecimals(
        value: Double,
        priceScale: Int = 100,
        isGoldSpot: Boolean = false
    ): Int {
        val absVal = abs(value)
        return when {
            isGoldSpot -> 2
            absVal == 0.0 -> 2
            absVal >= 0.10 -> 2
            absVal >= 0.01 -> 3
            absVal >= 0.001 -> 4
            else -> 6
        }
    }

    private fun buildUsPattern(decimals: Int, useGrouping: Boolean = true): String {
        val intPart = if (useGrouping) "#,##0" else "0"
        return if (decimals <= 0) intPart else "$intPart.${"0".repeat(decimals)}"
    }

    /**
     * Formats asset price with clean institutional readability:
     * - IDX stocks & IHSG are natively priced in IDR (or index points for IHSG).
     * - XAU/USD (Global Gold Spot) always formats clearly in `$X,XXX.XX` (USD/troy oz);
     *   Indonesian Rupiah per gram conversion is provided cleanly via [formatGoldIdrPerGram].
     * - US/Global/Crypto/Commodities use crisp 2-decimal USD formatting with thousand separators.
     */
    fun formatPriceDisplay(
        price: Double,
        isIdxStock: Boolean,
        isIndex: Boolean,
        isUsdIdr: Boolean,
        currency: DisplayCurrency,
        usdToIdrRate: Double,
        compact: Boolean = false,
        priceScale: Int = 100,
        isGoldSpot: Boolean = false
    ): String {
        if (!price.isFinite() || price <= 0.0) return "—"

        if (isUsdIdr) {
            return "Rp ${DecimalFormat("#,##0", idSymbols).format(price)}"
        }

        if (isIndex) {
            return DecimalFormat("#,##0.00", usSymbols).format(price)
        }

        if (isGoldSpot) {
            return formatGoldSpotUsd(price, priceScale)
        }

        if (isIdxStock) {
            return if (currency == DisplayCurrency.USD && usdToIdrRate > 0.0) {
                val usd = price / usdToIdrRate
                formatUsd(usd, compact = compact)
            } else {
                formatIdr(price, compact)
            }
        }

        return if (currency == DisplayCurrency.IDR && usdToIdrRate > 0.0) {
            formatIdr(price * usdToIdrRate, compact)
        } else {
            formatUsd(price, priceScale = priceScale, compact = compact)
        }
    }

    fun formatGoldSpotUsd(value: Double, priceScale: Int = 100): String {
        if (!value.isFinite() || value <= 0.0) return "—"
        val absVal = abs(value)
        val sign = if (value < 0) "-" else ""
        val decimals = resolveUsdDecimals(absVal, priceScale = priceScale, isGoldSpot = true)
        return "$sign$${DecimalFormat(buildUsPattern(decimals), usSymbols).format(absVal)}"
    }

    fun formatGoldIdrPerGram(usdPerOz: Double, usdToIdrRate: Double): String {
        if (!usdPerOz.isFinite() || usdPerOz <= 0.0 || !usdToIdrRate.isFinite() || usdToIdrRate <= 0.0) {
            return "—"
        }
        val idrPerGram = (usdPerOz / TROY_OUNCE_IN_GRAMS) * usdToIdrRate
        return "Rp ${DecimalFormat("#,##0", idSymbols).format(idrPerGram)} / gr"
    }

    fun formatUsd(value: Double, priceScale: Int = 100, compact: Boolean = false): String {
        if (!value.isFinite()) return "—"
        val absVal = abs(value)
        val sign = if (value < 0) "-" else ""
        if (compact) {
            when {
                absVal >= 1_000_000_000.0 ->
                    return "$sign$${DecimalFormat("#,##0.00", usSymbols).format(absVal / 1_000_000_000.0)}B"
                absVal >= 1_000_000.0 ->
                    return "$sign$${DecimalFormat("#,##0.00", usSymbols).format(absVal / 1_000_000.0)}M"
            }
        }
        val decimals = resolveUsdDecimals(absVal, priceScale = priceScale, isGoldSpot = false)
        val pattern = buildUsPattern(decimals, useGrouping = absVal >= 1_000.0)
        return "$sign$${DecimalFormat(pattern, usSymbols).format(absVal)}"
    }

    fun formatIdr(value: Double, compact: Boolean): String {
        val absVal = abs(value)
        val sign = if (value < 0) "-" else ""
        if (compact) {
            return when {
                absVal >= 1_000_000_000.0 -> "${sign}Rp ${DecimalFormat("#,##0.00", idSymbols).format(absVal / 1_000_000_000.0)} M"
                absVal >= 1_000_000.0 -> "${sign}Rp ${DecimalFormat("#,##0.00", idSymbols).format(absVal / 1_000_000.0)} Jt"
                else -> "${sign}Rp ${DecimalFormat("#,##0", idSymbols).format(absVal)}"
            }
        }
        return "${sign}Rp ${DecimalFormat("#,##0", idSymbols).format(absVal)}"
    }

    fun formatPercent(value: Double): String {
        if (!value.isFinite()) return "0.00%"
        val prefix = if (value >= 0) "+" else ""
        return "$prefix${DecimalFormat("0.00", usSymbols).format(value)}%"
    }

    fun formatVolume(volume: Long): String {
        val v = abs(volume.toDouble())
        return when {
            v >= 1_000_000_000.0 -> "${DecimalFormat("0.00", usSymbols).format(v / 1_000_000_000.0)}B"
            v >= 1_000_000.0 -> "${DecimalFormat("0.00", usSymbols).format(v / 1_000_000.0)}M"
            v >= 1_000.0 -> "${DecimalFormat("0.0", usSymbols).format(v / 1_000.0)}K"
            else -> volume.toString()
        }
    }
}
