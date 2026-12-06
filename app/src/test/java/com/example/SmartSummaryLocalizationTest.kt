package com.example

import com.example.data.AssetCategory
import com.example.data.SymbolResolver
import com.example.domain.Candle
import com.example.domain.StrategyMode
import com.example.domain.TechnicalEngine
import com.example.util.AppLanguage
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartSummaryLocalizationTest {

    private fun sampleCandles(): List<Candle> {
        return (0 until 90).map { i ->
            val base = 100.0 + i * 0.45 + kotlin.math.sin(i * 0.3) * 2.5
            Candle(
                timestampMillis = 1_700_000_000_000L + i * 86_400_000L,
                label = "D$i",
                open = base - 0.5,
                high = base + 1.8,
                low = base - 1.5,
                close = base + 0.6,
                volume = 1_000_000L + i * 12_000L
            )
        }
    }

    @Test
    fun `analyzeTechnicals translates Smart Summary completely into English and isolates cache by language`() {
        val candles = sampleCandles()

        val idResult = TechnicalEngine.analyzeTechnicals(
            symbol = "NVDA",
            candles = candles,
            mode = StrategyMode.INVESTING,
            category = AssetCategory.US_STOCK,
            language = AppLanguage.ID
        )
        val enResult = TechnicalEngine.analyzeTechnicals(
            symbol = "NVDA",
            candles = candles,
            mode = StrategyMode.INVESTING,
            category = AssetCategory.US_STOCK,
            language = AppLanguage.EN
        )

        assertNotNull(idResult)
        assertNotNull(enResult)
        requireNotNull(idResult)
        requireNotNull(enResult)

        // Ensure cache key did not collide between ID and EN
        assertNotEquals(idResult.decisionLabel, enResult.decisionLabel)
        assertNotEquals(idResult.report.cleanSummary, enResult.report.cleanSummary)
        assertNotEquals(idResult.report.actionGuidance, enResult.report.actionGuidance)
        assertNotEquals(idResult.tradingPlan.fibonacciUsageNote, enResult.tradingPlan.fibonacciUsageNote)
        assertNotEquals(idResult.assetFearAndGreed.guidance, enResult.assetFearAndGreed.guidance)

        // Ensure English Smart Summary contains zero Indonesian phrases
        val combinedEn = listOf(
            enResult.decisionLabel,
            enResult.assetFearAndGreed.displayLabel,
            enResult.assetFearAndGreed.guidance,
            enResult.report.cleanSummary,
            enResult.report.actionGuidance,
            enResult.tradingPlan.fibonacciUsageNote,
            enResult.fundamentalContext.sentimentGuard,
            enResult.signals.joinToString(" "),
            enResult.warnings.joinToString(" ")
        ).joinToString(" ").lowercase()

        val forbiddenIndonesianTokens = listOf(
            "saat ini",
            "tunggu konfirmasi",
            "area beli",
            "harga jenuh",
            "pertahankan batas",
            "ketakutan",
            "seimbang",
            "waspada",
            "akumulasi bertahap",
            "cicil sabar",
            "risiko tinggi"
        )
        forbiddenIndonesianTokens.forEach { token ->
            assertFalse("Unexpected Indonesian phrase '$token' in English Smart Summary: $combinedEn", combinedEn.contains(token))
        }

        // Ensure Indonesian Smart Summary contains Indonesian wording
        assertTrue(idResult.report.cleanSummary.contains("saat ini"))
    }

    @Test
    fun `SymbolResolver provides vector and website logo URL waterfall for stocks and crypto`() {
        val nvda = SymbolResolver.resolveAssetSymbol("NVDA")
        val bbca = SymbolResolver.resolveAssetSymbol("BBCA")
        val btc = SymbolResolver.resolveAssetSymbol("BTC")
        val customStock = SymbolResolver.resolveAssetSymbol("PLTR")

        val nvdaUrls = SymbolResolver.resolveLogoUrls(nvda)
        val bbcaUrls = SymbolResolver.resolveLogoUrls(bbca)
        val btcUrls = SymbolResolver.resolveLogoUrls(btc)
        val customUrls = SymbolResolver.resolveLogoUrls(customStock)

        assertTrue(nvdaUrls.size >= 4)
        assertTrue(nvdaUrls.any { it.contains("tradingview.com") && it.endsWith(".svg") })
        assertTrue(nvdaUrls.any { it.contains("parqet.com/logos/symbol") })
        assertTrue(nvdaUrls.any { it.contains("google.com/s2/favicons") })

        assertTrue(bbcaUrls.size >= 4)
        assertTrue(bbcaUrls.any { it.contains("tradingview.com") && it.endsWith(".svg") })
        assertTrue(bbcaUrls.any { it.contains("parqet.com/logos/symbol/BBCA.JK") })

        assertTrue(customUrls.any { it.contains("parqet.com/logos/symbol/PLTR") })
        assertTrue(customUrls.any { it.contains("financialmodelingprep.com") })

        assertTrue(btcUrls.size >= 4)
        assertTrue(btcUrls.any { it.contains("coincap.io") })
        assertTrue(btcUrls.any { it.contains("cryptocurrency-icons") })
    }
}
