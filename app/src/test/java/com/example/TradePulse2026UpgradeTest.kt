package com.example

import com.example.domain.LocalEditorialPolishEngine
import com.example.domain.UnifiedPositionSizingService
import com.example.domain.UnifiedQuantFormulaEngine
import com.example.util.AppLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TradePulse2026UpgradeTest {

    @Test
    fun editorialPolishEngineCleansPunctuationAndPreservesAnchors() {
        val raw = "Momentum bullish  kuat..  RSI 64.2 , target +8.5%   ()  - "
        val polished = LocalEditorialPolishEngine.polishAndHumanize(
            draft = raw,
            regime = "BULL",
            sentiment = "Bullish",
            language = AppLanguage.ID,
            anchorNumbers = listOf("64.2", "+8.5%")
        )
        assertTrue(polished.contains("64.2"))
        assertTrue(polished.contains("+8.5%"))
        assertFalse(polished.contains(".."))
        assertFalse(polished.contains("()"))
        assertFalse(polished.contains("  "))
    }

    @Test
    fun regimeCvarSlTpAdaptsMultipliersAcrossBullBearAndSideways() {
        val bull = UnifiedQuantFormulaEngine.computeRegimeCvarSlTp(
            atrPct = 2.0,
            regime = "BULL",
            spotPrice = 100.0
        )
        val bear = UnifiedQuantFormulaEngine.computeRegimeCvarSlTp(
            atrPct = 2.0,
            regime = "BEAR",
            spotPrice = 100.0
        )
        val sideways = UnifiedQuantFormulaEngine.computeRegimeCvarSlTp(
            atrPct = 2.0,
            regime = "SIDEWAYS",
            spotPrice = 100.0
        )

        assertEquals("BULL", bull.regime)
        assertEquals("BEAR", bear.regime)
        assertEquals("SIDEWAYS", sideways.regime)
        assertTrue(bull.takeProfitPct > bear.takeProfitPct)
        assertTrue(bull.riskRewardRatio > bear.riskRewardRatio)
        assertTrue(bull.stopLossPrice < 100.0 && bull.stopLossPrice > 0.0)
        assertTrue(bull.takeProfitPrice > 100.0)
        assertTrue(sideways.stopLossPct < 0.0)
    }

    @Test
    fun multiHorizonConfluenceAppliesMacroStressPenaltyAndBadges() {
        val alignedBull = UnifiedQuantFormulaEngine.computeMultiHorizonConfluence(
            shortTermScore = 76,
            swingScore = 80,
            macroTrendScore = 74,
            macroRiskPct = 30
        )
        assertTrue(alignedBull.isMultiHorizonAligned)
        assertTrue(alignedBull.confluenceScore >= 66)
        assertTrue(alignedBull.badgeLabelId.startsWith("▲"))

        val stressedBull = UnifiedQuantFormulaEngine.computeMultiHorizonConfluence(
            shortTermScore = 76,
            swingScore = 80,
            macroTrendScore = 74,
            macroRiskPct = 88
        )
        assertTrue(stressedBull.confluenceScore < alignedBull.confluenceScore)

        val bearish = UnifiedQuantFormulaEngine.computeMultiHorizonConfluence(
            shortTermScore = 25,
            swingScore = 28,
            macroTrendScore = 30,
            macroRiskPct = 55
        )
        assertTrue(bearish.badgeLabelId.startsWith("▼"))
    }

    @Test
    fun unifiedPositionSizingReducesMultiplierUnderHighMacroAndTrapWarning() {
        val calm = UnifiedPositionSizingService.computeUnifiedKellyHaircut(
            macroRiskScorePct = 32,
            cloudTrapWarning = false
        )
        val stressed = UnifiedPositionSizingService.computeUnifiedKellyHaircut(
            macroRiskScorePct = 80,
            cloudTrapWarning = true
        )
        assertTrue(stressed.multiplier < calm.multiplier)
        assertTrue(stressed.isRiskReduced)
    }
}
