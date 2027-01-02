package com.vedant.aiintelligence

import org.junit.Assert.*
import org.junit.Test

class AndarBaharHistoryAnalysisTest {
    @Test
    fun mapsOwnerEnteredOutcomeLabelsIntoAbSequence() {
        val report = AndarBaharHistoryAnalysis.analyze(
            listOf("ANDAR", "B", "A", "BAHAR")
        ).getOrThrow()

        assertEquals("ABAB", report.sequence)
        assertEquals(2, report.sequenceAnalysis.andarCount)
        assertEquals(2, report.sequenceAnalysis.baharCount)
        assertFalse(report.sequenceAnalysis.forecastValidated)
    }

    @Test
    fun includesRetrospectiveEvaluationWhenAtLeastThreeResultsExist() {
        val report = AndarBaharHistoryAnalysis.analyze(
            listOf("A", "B", "A", "B", "A", "B")
        ).getOrThrow()

        assertNotNull(report.walkForwardEvaluation)
        assertFalse(report.walkForwardEvaluation!!.forecastValidated)
    }

    @Test
    fun twoResultsDoNotClaimWalkForwardValidation() {
        val report = AndarBaharHistoryAnalysis.analyze(listOf("ANDAR", "BAHAR")).getOrThrow()

        assertNull(report.walkForwardEvaluation)
        assertFalse(report.sequenceAnalysis.forecastValidated)
    }

    @Test
    fun rejectsUnknownOutcomeInsteadOfGuessing() {
        assertTrue(AndarBaharHistoryAnalysis.analyze(listOf("ANDAR", "PLAYER")).isFailure)
    }
}
