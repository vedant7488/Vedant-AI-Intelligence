package com.vedant.aiintelligence

import org.junit.Assert.assertEquals
import org.junit.Test

class PredictionResultTrackerTest {
    @Test fun pendingForecastStaysPending() {
        val entry = PredictionResultTracker.Entry(
            id = 1L, category = "Andar Bahar", forecast = "ANDAR", createdAt = 10L
        )
        assertEquals("PENDING", PredictionResultTracker.outcomeLabel(entry))
    }

    @Test fun matchingActualIsWin() {
        val entries = PredictionResultTracker.add(emptyList(), "Andar Bahar", "ANDAR", 10L)
        val settled = PredictionResultTracker.settleById(entries, entries.single().id, "andar", 20L)
        assertEquals("WIN", PredictionResultTracker.outcomeLabel(settled.single()))
        assertEquals(100.0, PredictionResultTracker.summary(settled).accuracyPercent!!, 0.001)
    }

    @Test fun differentActualIsLoss() {
        val entries = PredictionResultTracker.add(emptyList(), "Andar Bahar", "ANDAR", 10L)
        val settled = PredictionResultTracker.settleById(entries, entries.single().id, "BAHAR", 20L)
        assertEquals("LOSS", PredictionResultTracker.outcomeLabel(settled.single()))
        assertEquals(0.0, PredictionResultTracker.summary(settled).accuracyPercent!!, 0.001)
    }

    @Test fun pendingForecastsAreExcludedFromAccuracy() {
        val entries = PredictionResultTracker.add(emptyList(), "Andar Bahar", "ANDAR", 10L)
        val summary = PredictionResultTracker.summary(entries)
        assertEquals(0, summary.settled)
        assertEquals(null, summary.accuracyPercent)
    }
    @Test fun andarBaharAliasesSettleAgainstCanonicalSideAndShowCanonicalResult() {
        val saved = PredictionResultTracker.add(emptyList(), "Andar Bahar", "Andar side wins", 1L)
        val settled = PredictionResultTracker.settleLatest(saved, "ANDAR SIDE WON", 2L)
        assertEquals("ANDAR", settled.single().actual)
        assertEquals("WIN", PredictionResultTracker.outcomeLabel(settled.single()))
    }

    @Test fun oppositeAndarBaharSideIsLossAndCanonicalResultIsDisplayed() {
        val saved = PredictionResultTracker.add(emptyList(), "Andar Bahar", "ANDAR", 1L)
        val settled = PredictionResultTracker.settleLatest(saved, "Bahar side won", 2L)
        assertEquals("BAHAR", settled.single().actual)
        assertEquals("LOSS", PredictionResultTracker.outcomeLabel(settled.single()))
    }

    @Test fun canonicalizesShortAliasesAndRejectsInvalidAndarBaharForecasts() {
        val a = PredictionResultTracker.add(emptyList(), "ANDAR BAHAR", "A", 100L)
        val b = PredictionResultTracker.add(a, "ANDAR_BAHAR", "bahar", 101L)
        assertEquals("ANDAR", a.single().forecast)
        assertEquals("BAHAR", b.last().forecast)
        try {
            PredictionResultTracker.add(emptyList(), "ANDAR BAHAR", "WIN", 102L)
            throw AssertionError("Invalid Andar-Bahar forecast must be rejected")
        } catch (_: IllegalArgumentException) { }
    }

    @Test fun rejectsInvalidActualAndLeavesForecastPending() {
        val pending = PredictionResultTracker.add(emptyList(), "ANDAR-BAHAR", "ANDAR", 100L)
        try {
            PredictionResultTracker.settleById(pending, pending.single().id, "PLAYER", 200L)
            throw AssertionError("Invalid actual must be rejected")
        } catch (_: IllegalArgumentException) { }
        assertEquals("PENDING", PredictionResultTracker.outcomeLabel(pending.single()))
    }

    @Test fun legacyInvalidAndarBaharLabelsAreUnverifiedAndExcludedFromAccuracy() {
        val legacy = PredictionResultTracker.Entry(
            id = 1L, category = "ANDAR BAHAR", forecast = "WIN", actual = "WIN",
            createdAt = 100L, settledAt = 200L
        )
        assertFalse(legacy.isCorrect)
        assertFalse(legacy.isVerifiable)
        assertEquals("UNVERIFIED", PredictionResultTracker.outcomeLabel(legacy))
        assertEquals(0, PredictionResultTracker.summary(listOf(legacy)).settled)
        assertEquals(null, PredictionResultTracker.summary(listOf(legacy)).accuracyPercent)
    }

    @Test fun unrelatedGameLabelsKeepExactComparisonBehavior() {
        val pending = PredictionResultTracker.add(emptyList(), "BACCARAT", "Player", 100L)
        val settled = PredictionResultTracker.settleById(pending, pending.single().id, "PLAYER", 200L)
        assertEquals("WIN", PredictionResultTracker.outcomeLabel(settled.single()))
    }

}
