package com.vedant.aiintelligence

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PredictionResultTrackerTest {
    @Test fun acceptsAndCanonicalizesAndarBaharForecastAliases() {
        val a = PredictionResultTracker.add(emptyList(), "ANDAR BAHAR", "A", 100L)
        val b = PredictionResultTracker.add(a, "ANDAR_BAHAR", "bahar", 101L)
        assertEquals("ANDAR", a.single().forecast)
        assertEquals("BAHAR", b.last().forecast)
    }

    @Test fun rejectsNonAndarBaharForecastLabels() {
        try {
            PredictionResultTracker.add(emptyList(), "ANDAR BAHAR", "WIN", 100L)
            throw AssertionError("Expected invalid Andar-Bahar forecast to be rejected")
        } catch (_: IllegalArgumentException) {
            // expected
        }
    }

    @Test fun rejectsNonAndarBaharActualLabelsWithoutSettling() {
        val pending = PredictionResultTracker.add(emptyList(), "ANDAR-BAHAR", "ANDAR", 100L)
        try {
            PredictionResultTracker.settleById(pending, pending.single().id, "PLAYER", 200L)
            throw AssertionError("Expected invalid Andar-Bahar actual result to be rejected")
        } catch (_: IllegalArgumentException) {
            // expected
        }
        assertFalse(pending.single().isSettled)
    }

    @Test fun settlesAliasesUsingCanonicalGameOutcome() {
        val pending = PredictionResultTracker.add(emptyList(), "ANDAR BAHAR", "A", 100L)
        val settled = PredictionResultTracker.settleById(pending, pending.single().id, "Andar", 200L)
        assertEquals("ANDAR", settled.single().actual)
        assertTrue(settled.single().isCorrect)
    }

    @Test fun mismatchedAndarBaharOutcomesAreIncorrect() {
        val pending = PredictionResultTracker.add(emptyList(), "ANDAR BAHAR", "ANDAR", 100L)
        val settled = PredictionResultTracker.settleById(pending, pending.single().id, "B", 200L)
        assertFalse(settled.single().isCorrect)
    }

    @Test fun unrelatedGameLabelsKeepExistingExactComparisonBehavior() {
        val pending = PredictionResultTracker.add(emptyList(), "BACCARAT", "Player", 100L)
        val settled = PredictionResultTracker.settleById(pending, pending.single().id, "PLAYER", 200L)
        assertTrue(settled.single().isCorrect)
    }

    @Test fun legacyInvalidAndarBaharLabelsNeverCountAsCorrect() {
        val entry = PredictionResultTracker.Entry(
            id = 1L,
            category = "ANDAR BAHAR",
            forecast = "WIN",
            actual = "WIN",
            createdAt = 100L,
            settledAt = 200L
        )
        assertFalse(entry.isCorrect)
        assertFalse(entry.isVerifiable)
        assertEquals("UNVERIFIED", PredictionResultTracker.outcomeLabel(entry))
        val summary = PredictionResultTracker.summary(listOf(entry))
        assertEquals(0, summary.settled)
        assertEquals(null, summary.accuracyPercent)
    }
}
