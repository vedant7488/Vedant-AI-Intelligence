package com.vedant.aiintelligence

import org.junit.Assert.*
import org.junit.Test

class AndarBaharSequenceEngineTest {
    @Test
    fun parsesCompactSequenceAndReportsCountsAndFrequencies() {
        val result = AndarBaharSequenceEngine.analyze("AAABBABABABAABBAA").getOrThrow()
        assertEquals(17, result.sampleSize)
        assertEquals(10, result.andarCount)
        assertEquals(7, result.baharCount)
        assertEquals(10.0 * 100.0 / 17.0, result.andarFrequencyPercent, 0.0001)
        assertEquals(7.0 * 100.0 / 17.0, result.baharFrequencyPercent, 0.0001)
        assertEquals(100.0, result.estimatedNextAndarPercent + result.estimatedNextBaharPercent, 0.0001)
    }

    @Test
    fun parsesSeparatedSequenceAndFindsLatestStreak() {
        val result = AndarBaharSequenceEngine.analyze("A, B, A, A, A").getOrThrow()
        assertEquals(5, result.sampleSize)
        assertEquals('A', result.latestSide)
        assertEquals(3, result.latestStreak)
    }

    @Test
    fun transitionEstimateUsesOnlyTransitionsFromLatestSide() {
        val result = AndarBaharSequenceEngine.analyze("AABAA").getOrThrow()
        // A->A occurs twice and A->B occurs once.
        assertEquals(3, result.transitionsFromLatest)
        assertEquals(60.0, result.estimatedNextAndarPercent, 0.0001)
        assertEquals(40.0, result.estimatedNextBaharPercent, 0.0001)
    }

    @Test
    fun neverClaimsForecastIsValidated() {
        val result = AndarBaharSequenceEngine.analyze("AAABBABABABAABBAA").getOrThrow()
        assertFalse(result.forecastValidated)
        assertTrue(result.status.contains("not validated"))
    }

    @Test
    fun rejectsBlankShortInvalidAndOversizedHistories() {
        assertTrue(AndarBaharSequenceEngine.analyze("").isFailure)
        assertTrue(AndarBaharSequenceEngine.analyze("A").isFailure)
        assertTrue(AndarBaharSequenceEngine.analyze("AAX").isFailure)
        assertTrue(AndarBaharSequenceEngine.analyze("A".repeat(100_001)).isFailure)
    }
}
