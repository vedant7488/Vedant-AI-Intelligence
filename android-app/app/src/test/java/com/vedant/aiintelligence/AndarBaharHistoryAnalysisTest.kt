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
    fun includesRetrospectiveEvaluationOnlyAfterTenTrainingResults() {
        val report = AndarBaharHistoryAnalysis.analyze(
            listOf("A", "B", "A", "B", "A", "B", "A", "B", "A", "B", "A", "B")
        ).getOrThrow()

        assertNotNull(report.walkForwardEvaluation)
        assertFalse(report.walkForwardEvaluation!!.forecastValidated)
    }

    @Test
    fun shortHistoryDoesNotClaimWalkForwardEvaluation() {
        val report = AndarBaharHistoryAnalysis.analyze(listOf("A", "B", "A", "B", "A", "B")).getOrThrow()

        assertNull(report.walkForwardEvaluation)
        assertFalse(report.sequenceAnalysis.forecastValidated)
    }

    @Test
    fun strictOwnerHistoryParserRejectsWholeSequenceWhenAnyTokenIsUnknown() {
        assertEquals(listOf("ANDAR", "BAHAR"), AndarBaharHistoryAnalysis.parseOwnerVerifiedHistory("ANDAR, BAHAR"))
        assertNull(AndarBaharHistoryAnalysis.parseOwnerVerifiedHistory("ANDAR, PLAYER, BAHAR"))
        assertNull(AndarBaharHistoryAnalysis.parseOwnerVerifiedHistory(""))
    }

    @Test
    fun rejectsUnknownOutcomeInsteadOfGuessing() {
        assertTrue(AndarBaharHistoryAnalysis.analyze(listOf("ANDAR", "PLAYER")).isFailure)
    }
}
