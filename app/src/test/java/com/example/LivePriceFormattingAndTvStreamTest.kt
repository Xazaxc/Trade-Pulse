package com.example

import com.example.data.TradingViewRealtimeClient
import com.example.domain.AiProcessingTemplates
import com.example.util.AppLanguage
import com.example.util.DisplayCurrency
import com.example.util.PriceFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LivePriceFormattingAndTvStreamTest {

    @Test
    fun formatUsd_rendersCleanTwoDecimalsForNormalPricesAndTieredPrecisionForMicroTokens() {
        assertEquals("$42.59", PriceFormatter.formatUsd(42.59350, priceScale = 100000))
        assertEquals("$42.60", PriceFormatter.formatUsd(42.59800, priceScale = 100000))
        assertEquals("$0.58", PriceFormatter.formatUsd(9500.0 / 16350.0))
        assertEquals("$189.45", PriceFormatter.formatUsd(189.452381))
        assertEquals("$0.048", PriceFormatter.formatUsd(0.048123))
        assertEquals("$0.0048", PriceFormatter.formatUsd(0.004812))
        assertEquals("$0.000012", PriceFormatter.formatUsd(0.0000123))
    }

    @Test
    fun formatPriceDisplay_goldSpotXauUsdIsCleanlyReadableInUsdAndIdrModes() {
        val inIdrMode = PriceFormatter.formatPriceDisplay(
            price = 2654.38,
            isIdxStock = false,
            isIndex = false,
            isUsdIdr = false,
            currency = DisplayCurrency.IDR,
            usdToIdrRate = 16_500.0,
            compact = true,
            priceScale = 100,
            isGoldSpot = true
        )
        assertEquals("$2,654.38", inIdrMode)
        assertFalse("Gold spot must not collapse into confusing Rp XX Jt/oz", inIdrMode.contains("Jt"))

        val withSubCent = PriceFormatter.formatGoldSpotUsd(2654.385, priceScale = 1000)
        assertEquals("$2,654.39", withSubCent)

        val idrPerGram = PriceFormatter.formatGoldIdrPerGram(2654.38, 16_500.0)
        assertTrue(idrPerGram.startsWith("Rp "))
        assertTrue(idrPerGram.endsWith("/ gr"))
    }

    @Test
    fun tradingViewCandidatePriority_locksOntoPrimaryBrokerAndRejectsLowerPriorityCollision() {
        assertTrue(TradingViewRealtimeClient.shouldAcceptCandidatePriority(-1, 1))
        assertTrue("Higher priority index 0 can upgrade locked index 1", TradingViewRealtimeClient.shouldAcceptCandidatePriority(1, 0))
        assertTrue("Same locked priority continues updating", TradingViewRealtimeClient.shouldAcceptCandidatePriority(0, 0))
        assertFalse("Lower priority broker index 1 must NOT overwrite primary index 0", TradingViewRealtimeClient.shouldAcceptCandidatePriority(0, 1))
        assertFalse("Lower priority broker index 2 must NOT overwrite index 1", TradingViewRealtimeClient.shouldAcceptCandidatePriority(1, 2))
    }

    @Test
    fun decimalsFromPriceScale_mapsTradingViewScalesAccurately() {
        assertEquals(2, TradingViewRealtimeClient.decimalsFromPriceScale(100))
        assertEquals(3, TradingViewRealtimeClient.decimalsFromPriceScale(1000))
        assertEquals(4, TradingViewRealtimeClient.decimalsFromPriceScale(10000))
        assertEquals(5, TradingViewRealtimeClient.decimalsFromPriceScale(100000))
    }

    @Test
    fun aiProcessingSteps_usesRefinedIndonesianWordingWithoutMikir() {
        val stepsId = AiProcessingTemplates.liveResearchSteps(AppLanguage.ID)
        assertEquals(listOf("Berita", "Pasar", "Analisis", "Susun"), stepsId.map { it.shortLabel })
        assertTrue(stepsId.none { it.shortLabel.equals("Mikir", ignoreCase = true) })
        assertTrue(stepsId.any { it.dataSource.contains("Google Search") })
    }

    @Test
    fun multiQuestionDecomposer_splitsAndClassifiesSubQuestionsAndCustomNotes() {
        val clauses = com.example.domain.AutonomousLearningBrainEngine.decomposeUserQuestionIntoClauses(
            question = "Kenapa saham BBCA hari ini turun? Apakah sekarang layak beli dan berapa target harga serta stop loss-nya?",
            customNote = "Tolong hitung juga untuk modal 20 juta",
            knownSymbols = setOf("BBCA", "BBRI")
        )
        assertTrue("Should decompose into at least 3 clauses", clauses.size >= 3)
        assertTrue(clauses.any { it.dimension == com.example.domain.SubQuestionDimension.CAUSAL_WHY })
        assertTrue(
            clauses.any {
                it.dimension == com.example.domain.SubQuestionDimension.ACTION_DECISION ||
                    it.dimension == com.example.domain.SubQuestionDimension.PRICE_TARGET_RISK
            }
        )
        assertTrue(clauses.any { it.dimension == com.example.domain.SubQuestionDimension.CAPITAL_LOT_MATH })
        assertTrue(clauses.all { it.detectedSymbols.contains("BBCA") })
    }
}
