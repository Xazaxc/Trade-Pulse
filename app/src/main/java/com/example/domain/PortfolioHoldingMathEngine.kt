package com.example.domain

import com.example.data.AssetCategory
import com.example.data.ResolvedAsset
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

enum class HoldingInputCurrency(val code: String, val symbol: String) {
    USD("USD", "$"),
    IDR("IDR", "Rp")
}

enum class HoldingInputBasis {
    AVG_PRICE_PER_UNIT,
    TOTAL_COST_BASIS
}

data class HoldingCalculationPreview(
    val isValid: Boolean,
    val quantity: Double,
    val averagePriceNative: Double,
    val totalCostNative: Double,
    val totalCostUsd: Double,
    val totalCostIdr: Double,
    val currentValueUsd: Double,
    val currentValueIdr: Double,
    val pnlUsd: Double,
    val pnlIdr: Double,
    val pnlPct: Double
)

enum class PositionSizingIssue {
    NONE,
    CAPITAL_INVALID,
    RISK_INVALID,
    PRICE_INVALID,
    STOP_NOT_BELOW_ENTRY,
    TARGET_NOT_ABOVE_ENTRY
}

data class PositionSizingCalculation(
    val isValid: Boolean,
    val issue: PositionSizingIssue,
    val riskAmountDisplay: Double,
    val units: Double,
    val positionValueDisplay: Double,
    val potentialProfitDisplay: Double,
    val rrr: Double,
    val exceedsCapital: Boolean
)

/**
 * Pure, locale-safe Portfolio Holding calculation & currency conversion engine.
 * Fixes fractional share precision (e.g. 0.049133694 SPY units), supports both
 * Indonesian (comma decimal) and US (dot decimal) inputs, converts cleanly between
 * USD & IDR, and computes both Avg-Price-per-Unit and Total-Cost-Basis modes accurately.
 */
object PortfolioHoldingMathEngine {

    /**
     * Parses numbers typed in either US ("0.049133694", "1,250.50") or Indonesian
     * ("0,049133694", "34,70", "11.197.624", "11.197.624,50") conventions.
     */
    fun parseLocaleNumber(raw: String): Double? {
        val cleaned = raw
            .replace("Rp", "", ignoreCase = true)
            .replace("IDR", "", ignoreCase = true)
            .replace("USD", "", ignoreCase = true)
            .replace("$", "")
            .replace("\\s+".toRegex(), "")
            .trim()
        if (cleaned.isEmpty()) return null

        val dotCount = cleaned.count { it == '.' }
        val commaCount = cleaned.count { it == ',' }

        val normalized = when {
            // Both dot and comma present: whichever appears last is the decimal separator
            dotCount > 0 && commaCount > 0 -> {
                val lastDot = cleaned.lastIndexOf('.')
                val lastComma = cleaned.lastIndexOf(',')
                if (lastComma > lastDot) {
                    // Indonesian style: 11.197.624,50
                    cleaned.replace(".", "").replace(',', '.')
                } else {
                    // US style: 1,234,567.89
                    cleaned.replace(",", "")
                }
            }
            // Multiple dots with no commas -> dot thousands grouping (e.g. "11.197.624")
            dotCount > 1 -> cleaned.replace(".", "")
            // Multiple commas with no dots -> comma thousands grouping (e.g. "1,234,567")
            commaCount > 1 -> cleaned.replace(",", "")
            // Single comma with no dots -> decimal comma (e.g. "0,049133694", "34,70", "684,81")
            commaCount == 1 -> cleaned.replace(',', '.')
            // Single dot or plain digits
            else -> cleaned
        }

        val parsed = normalized.toDoubleOrNull() ?: return null
        return parsed.takeIf { it.isFinite() }
    }

    /**
     * Formats fractional unit counts (up to 9 decimals) cleanly without scientific notation
     * or noisy trailing zeros (e.g., 0.049133694 -> "0.049133694", 10.0 -> "10").
     */
    fun formatUnitQuantity(qty: Double, maxDecimals: Int = 9): String {
        if (!qty.isFinite() || qty <= 0.0) return "0"
        return try {
            val bd = BigDecimal.valueOf(qty)
                .setScale(maxDecimals, RoundingMode.HALF_UP)
                .stripTrailingZeros()
            bd.toPlainString()
        } catch (_: Exception) {
            String.format(Locale.US, "%.6f", qty).trimEnd('0').trimEnd('.')
        }
    }

    /**
     * Formats an editable monetary amount without rounding away cents needed by fractional positions.
     */
    fun formatEditableAmount(value: Double, currency: HoldingInputCurrency): String {
        if (!value.isFinite() || value <= 0.0) return ""
        return when (currency) {
            HoldingInputCurrency.IDR -> {
                val roundedWhole = value.roundToLong()
                if (abs(value - roundedWhole.toDouble()) < 0.05) {
                    roundedWhole.toString()
                } else {
                    BigDecimal.valueOf(value)
                        .setScale(2, RoundingMode.HALF_UP)
                        .stripTrailingZeros()
                        .toPlainString()
                }
            }
            HoldingInputCurrency.USD -> {
                val scale = if (value < 5.0) 6 else 6
                val bd = BigDecimal.valueOf(value)
                    .setScale(scale, RoundingMode.HALF_UP)
                    .stripTrailingZeros()
                val plain = bd.toPlainString()
                // Preserve clean 2 decimal minimum if fractional cents exist or whole dollars
                val dotIdx = plain.indexOf('.')
                when {
                    dotIdx == -1 -> plain
                    plain.length - dotIdx - 1 == 1 -> "${plain}0"
                    else -> plain
                }
            }
        }
    }

    /**
     * Converts the current typed monetary string cleanly when the user switches USD <-> IDR.
     */
    fun convertAmountInput(
        rawText: String,
        from: HoldingInputCurrency,
        to: HoldingInputCurrency,
        usdToIdrRate: Double
    ): String {
        if (from == to) return rawText
        val parsed = parseLocaleNumber(rawText) ?: return rawText
        if (parsed <= 0.0) return rawText
        val rate = usdToIdrRate.takeIf { it.isFinite() && it > 100.0 } ?: 16_350.0
        val converted = if (from == HoldingInputCurrency.USD && to == HoldingInputCurrency.IDR) {
            parsed * rate
        } else {
            parsed / rate
        }
        return formatEditableAmount(converted, to)
    }

    /**
     * Converts a price/total input when switching between Avg-Price-per-Unit <-> Total-Cost-Basis.
     */
    fun convertBasisInput(
        rawAmountText: String,
        rawQuantityText: String,
        from: HoldingInputBasis,
        to: HoldingInputBasis,
        currency: HoldingInputCurrency
    ): String {
        if (from == to) return rawAmountText
        val amount = parseLocaleNumber(rawAmountText) ?: return rawAmountText
        val qty = parseLocaleNumber(rawQuantityText) ?: return rawAmountText
        if (amount <= 0.0 || qty <= 0.0) return rawAmountText
        val converted = if (from == HoldingInputBasis.AVG_PRICE_PER_UNIT && to == HoldingInputBasis.TOTAL_COST_BASIS) {
            amount * qty
        } else {
            amount / qty
        }
        return formatEditableAmount(converted, currency)
    }

    /**
     * Converts an asset-native price (IDR for IDX stocks, USD for global/crypto/ETFs/commodities)
     * into the requested input currency.
     */
    fun nativeToInputCurrency(
        nativeAmount: Double,
        isIdxAsset: Boolean,
        targetCurrency: HoldingInputCurrency,
        usdToIdrRate: Double
    ): Double {
        val rate = usdToIdrRate.takeIf { it.isFinite() && it > 100.0 } ?: 16_350.0
        return when {
            isIdxAsset && targetCurrency == HoldingInputCurrency.USD -> nativeAmount / rate
            !isIdxAsset && targetCurrency == HoldingInputCurrency.IDR -> nativeAmount * rate
            else -> nativeAmount
        }
    }

    /**
     * Converts a user-entered value in [inputCurrency] back to canonical asset-native currency
     * (IDR for IDX stocks, USD for US stocks / ETFs / Crypto / Commodities / Indices / Forex).
     */
    fun inputCurrencyToNative(
        amountInInputCurrency: Double,
        isIdxAsset: Boolean,
        inputCurrency: HoldingInputCurrency,
        usdToIdrRate: Double
    ): Double {
        val rate = usdToIdrRate.takeIf { it.isFinite() && it > 100.0 } ?: 16_350.0
        return when {
            isIdxAsset && inputCurrency == HoldingInputCurrency.USD -> amountInInputCurrency * rate
            !isIdxAsset && inputCurrency == HoldingInputCurrency.IDR -> amountInInputCurrency / rate
            else -> amountInInputCurrency
        }
    }

    /**
     * Computes exact canonical cost basis, live valuation, and unrealized P&L preview.
     */
    fun computeHoldingPreview(
        asset: ResolvedAsset,
        quantity: Double?,
        amountInput: Double?,
        inputCurrency: HoldingInputCurrency,
        inputBasis: HoldingInputBasis,
        livePriceNative: Double?,
        usdToIdrRate: Double
    ): HoldingCalculationPreview {
        val rate = usdToIdrRate.takeIf { it.isFinite() && it > 100.0 } ?: 16_350.0
        val isIdx = asset.category == AssetCategory.IDX_STOCK

        val validQty = quantity?.takeIf { it.isFinite() && it > 0.0 } ?: 0.0
        val validAmount = amountInput?.takeIf { it.isFinite() && it > 0.0 } ?: 0.0

        if (validQty <= 0.0 || validAmount <= 0.0) {
            return HoldingCalculationPreview(
                isValid = false,
                quantity = validQty,
                averagePriceNative = 0.0,
                totalCostNative = 0.0,
                totalCostUsd = 0.0,
                totalCostIdr = 0.0,
                currentValueUsd = 0.0,
                currentValueIdr = 0.0,
                pnlUsd = 0.0,
                pnlIdr = 0.0,
                pnlPct = 0.0
            )
        }

        val amountNative = inputCurrencyToNative(validAmount, isIdx, inputCurrency, rate)
        val averagePriceNative = when (inputBasis) {
            HoldingInputBasis.AVG_PRICE_PER_UNIT -> amountNative
            HoldingInputBasis.TOTAL_COST_BASIS -> amountNative / validQty
        }
        val totalCostNative = averagePriceNative * validQty
        val effectiveLiveNative = livePriceNative?.takeIf { it.isFinite() && it > 0.0 } ?: averagePriceNative
        val currentValueNative = effectiveLiveNative * validQty

        val factorToUsd = if (isIdx) 1.0 / rate else 1.0
        val totalCostUsd = totalCostNative * factorToUsd
        val totalCostIdr = totalCostUsd * rate
        val currentValueUsd = currentValueNative * factorToUsd
        val currentValueIdr = currentValueUsd * rate
        val pnlUsd = currentValueUsd - totalCostUsd
        val pnlIdr = currentValueIdr - totalCostIdr
        val pnlPct = if (totalCostUsd > 0.0) (pnlUsd / totalCostUsd) * 100.0 else 0.0

        return HoldingCalculationPreview(
            isValid = averagePriceNative.isFinite() && averagePriceNative > 0.0,
            quantity = validQty,
            averagePriceNative = averagePriceNative,
            totalCostNative = totalCostNative,
            totalCostUsd = totalCostUsd,
            totalCostIdr = totalCostIdr,
            currentValueUsd = currentValueUsd,
            currentValueIdr = currentValueIdr,
            pnlUsd = pnlUsd,
            pnlIdr = pnlIdr,
            pnlPct = pnlPct
        )
    }

    /**
     * Formats positive or zero finite numbers in plain decimal notation without scientific notation
     * (e.g. avoids "1.5E-5" or noisy IEEE rounding tails in editable text fields).
     */
    fun formatPlainDecimal(value: Double, maxDecimals: Int = 6): String {
        if (!value.isFinite() || value <= 0.0) return "0"
        return try {
            BigDecimal.valueOf(value)
                .setScale(maxDecimals.coerceIn(0, 10), RoundingMode.HALF_UP)
                .stripTrailingZeros()
                .toPlainString()
        } catch (_: Exception) {
            String.format(Locale.US, "%.${maxDecimals.coerceIn(0, 6)}f", value)
                .trimEnd('0')
                .trimEnd('.')
                .ifEmpty { "0" }
        }
    }

    /**
     * Validates long-spot position parameters strictly and computes risk, units, exposure,
     * potential profit, and R:R without fabricating misleading results when SL >= Entry or TP <= Entry.
     */
    fun computePositionSizing(
        capital: Double,
        riskPct: Double,
        entry: Double,
        stop: Double,
        target: Double,
        capitalInIdr: Boolean,
        assetPriceInIdr: Boolean,
        usdToIdrRate: Double
    ): PositionSizingCalculation {
        val safeCap = capital.takeIf { it.isFinite() } ?: 0.0
        val safeRisk = riskPct.takeIf { it.isFinite() } ?: 0.0
        val safeEntry = entry.takeIf { it.isFinite() } ?: 0.0
        val safeStop = stop.takeIf { it.isFinite() } ?: 0.0
        val safeTarget = target.takeIf { it.isFinite() } ?: 0.0
        val rate = usdToIdrRate.takeIf { it.isFinite() && it > 100.0 } ?: 16_350.0

        val issue = when {
            safeCap <= 0.0 -> PositionSizingIssue.CAPITAL_INVALID
            safeRisk <= 0.0 || safeRisk > 100.0 -> PositionSizingIssue.RISK_INVALID
            safeEntry <= 0.0 || safeStop <= 0.0 || safeTarget <= 0.0 -> PositionSizingIssue.PRICE_INVALID
            safeStop >= safeEntry -> PositionSizingIssue.STOP_NOT_BELOW_ENTRY
            safeTarget <= safeEntry -> PositionSizingIssue.TARGET_NOT_ABOVE_ENTRY
            else -> PositionSizingIssue.NONE
        }

        val riskAmountDisplay = if (safeCap > 0.0 && safeRisk > 0.0) {
            safeCap * (safeRisk.coerceIn(0.0, 100.0) / 100.0)
        } else 0.0

        if (issue != PositionSizingIssue.NONE) {
            return PositionSizingCalculation(
                isValid = false,
                issue = issue,
                riskAmountDisplay = riskAmountDisplay,
                units = 0.0,
                positionValueDisplay = 0.0,
                potentialProfitDisplay = 0.0,
                rrr = 0.0,
                exceedsCapital = false
            )
        }

        val riskAmountAsset = when {
            capitalInIdr && !assetPriceInIdr -> riskAmountDisplay / rate
            !capitalInIdr && assetPriceInIdr -> riskAmountDisplay * rate
            else -> riskAmountDisplay
        }
        val riskPerUnit = safeEntry - safeStop
        val rewardPerUnit = safeTarget - safeEntry
        val units = (riskAmountAsset / riskPerUnit).takeIf { it.isFinite() && it > 0.0 } ?: 0.0
        val positionValueAsset = units * safeEntry
        val potentialProfitAsset = units * rewardPerUnit
        val rrr = (rewardPerUnit / riskPerUnit).takeIf { it.isFinite() && it > 0.0 } ?: 0.0

        val positionValueDisplay = when {
            capitalInIdr && !assetPriceInIdr -> positionValueAsset * rate
            !capitalInIdr && assetPriceInIdr -> positionValueAsset / rate
            else -> positionValueAsset
        }
        val potentialProfitDisplay = when {
            capitalInIdr && !assetPriceInIdr -> potentialProfitAsset * rate
            !capitalInIdr && assetPriceInIdr -> potentialProfitAsset / rate
            else -> potentialProfitAsset
        }

        return PositionSizingCalculation(
            isValid = true,
            issue = PositionSizingIssue.NONE,
            riskAmountDisplay = riskAmountDisplay,
            units = units,
            positionValueDisplay = positionValueDisplay,
            potentialProfitDisplay = potentialProfitDisplay,
            rrr = rrr,
            exceedsCapital = positionValueDisplay > safeCap * 1.0001
        )
    }
}

