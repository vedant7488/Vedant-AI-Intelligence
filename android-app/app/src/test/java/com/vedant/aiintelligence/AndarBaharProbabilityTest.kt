package com.vedant.aiintelligence

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AndarBaharProbabilityTest {
    @Test fun standardDeckBaselineUsesExactArrangementCounts() {
        val report = GameMathematicsEngine.andarBaharBaseline().getOrThrow()
        assertEquals(10_725L, report.firstSideFavourableArrangements)
        assertEquals(20_825L, report.totalArrangements)
        assertEquals(51.50060024009604, report.firstDealingSideWinPercent, 0.000000001)
        assertEquals(48.49939975990396, report.secondDealingSideWinPercent, 0.000000001)
        assertTrue(report.assumptions.contains("three remaining cards"))
    }
}