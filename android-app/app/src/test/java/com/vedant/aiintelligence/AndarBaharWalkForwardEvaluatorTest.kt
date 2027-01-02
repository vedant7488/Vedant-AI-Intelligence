package com.vedant.aiintelligence

import org.junit.Assert.*
import org.junit.Test

class AndarBaharWalkForwardEvaluatorTest {
    @Test
    fun evaluatesOnlyRoundsAfterMinimumTrainingWindow() {
        val result = AndarBaharWalkForwardEvaluator.evaluate("ABABABABABABAB", 4).getOrThrow()
        assertEquals(10, result.evaluatedRounds)
        assertEquals(4, result.minimumTrainingResults)
        assertFalse(result.forecastValidated)
        assertTrue(result.status.contains("not proof"))
    }

    @Test
    fun comparesTransitionModelAgainstTrainingOnlyBaseRate() {
        val result = AndarBaharWalkForwardEvaluator.evaluate("ABABABABABABAB", 4).getOrThrow()
        assertTrue(result.modelBrierScore >= 0.0)
        assertTrue(result.modelBrierScore <= 1.0)
        assertTrue(result.baselineBrierScore >= 0.0)
        assertTrue(result.baselineBrierScore <= 1.0)
        assertTrue(result.modelBeatsBaseline)
    }

    @Test
    fun reportsCalibrationGapWithoutClaimingValidation() {
        val result = AndarBaharWalkForwardEvaluator.evaluate("ABABABABABABAB", 4).getOrThrow()
        assertTrue(result.modelMeanPredictedAndarPercent in 0.0..100.0)
        assertTrue(result.observedAndarPercent in 0.0..100.0)
        assertTrue(result.calibrationGapPercentagePoints >= 0.0)
        assertFalse(result.forecastValidated)
    }

    @Test
    fun rejectsInvalidAndInsufficientHistories() {
        assertTrue(AndarBaharWalkForwardEvaluator.evaluate("", 4).isFailure)
        assertTrue(AndarBaharWalkForwardEvaluator.evaluate("AAXBA", 2).isFailure)
        assertTrue(AndarBaharWalkForwardEvaluator.evaluate("ABAB", 4).isFailure)
        assertTrue(AndarBaharWalkForwardEvaluator.evaluate("ABABAB", 1).isFailure)
    }
}
