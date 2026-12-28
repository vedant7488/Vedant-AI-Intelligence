package com.vedant.aiintelligence

import org.junit.Assert.*
import org.junit.Test

class VedantAnalysisEngineTest {
    @Test fun mathsProducesEvidenceLabelledReport() {
        val report = VedantAnalysisEngine.mathematics("(10 + 5) * 2").getOrThrow()
        assertEquals(30.0, ArithmeticExpressionEngine.evaluate("(10 + 5) * 2").getOrThrow(), 0.000001)
        assertEquals("CALCULATION COMPLETE", report.overallStatus)
    }

    @Test fun screenOcrIsClearlyLimitedToTextInspection() {
        val report = VedantAnalysisEngine.screenOcr("NIFTY 50 price 22400 volume 1000").getOrThrow()
        assertEquals("Screen Analysis", report.title.substringAfter("• ").trim())
        assertTrue(report.asText().contains("TEXT INSPECTION ONLY"))
    }

    @Test fun gameHistoryNeverClaimsValidatedPrediction() {
        val rows = listOf("RED", "BLACK", "RED", "RED", "BLACK", "RED", "BLACK", "RED", "BLACK", "RED")
            .map { UniversalGameAnalysisEngine.Observation(it) }
        val report = VedantAnalysisEngine.gameHistory(UniversalGameAnalysisEngine.Category.WHEEL, rows).getOrThrow()
        assertTrue(report.overallStatus.contains("NO DEFENSIBLE"))
        assertTrue(report.asText().contains("WAIT"))
    }

    @Test fun stockAnalysisUsesExistingTechnicalCalculator() {
        val candles = (1..20).map { n ->
            val p = 100.0 + n
            StockOptionsAnalysisEngine.Candle(p, p + 1, p - 1, p, 1000.0)
        }
        val report = VedantAnalysisEngine.stockTechnical(candles).getOrThrow()
        assertEquals(VedantAnalysisEngine.Domain.STOCK_TECHNICAL, report.sections.single().domain)
        assertTrue(report.asText().contains("RSI14"))
    }

    @Test fun combinesDifferentDomainsWithoutDroppingSections() {
        val math = VedantAnalysisEngine.mathematics("2 + 2").getOrThrow()
        val screen = VedantAnalysisEngine.screenOcr("Bet odds 2.1 stake 100").getOrThrow()
        val combined = VedantAnalysisEngine.combine(math, screen)
        assertEquals(2, combined.sections.size)
    }

    @Test fun unverifiedGameOutcomeRemainsWait() {
        val gate = GamePredictionResultEngine.Verification(false, false, false, false)
        assertEquals("WAIT", VedantAnalysisEngine.verifiedGameOutcome("RED", gate).status)
    }
}
