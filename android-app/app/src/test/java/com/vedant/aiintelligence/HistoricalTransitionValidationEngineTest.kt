package com.vedant.aiintelligence

import org.junit.Assert.*
import org.junit.Test

class HistoricalTransitionValidationEngineTest {
    private val verified = GamePredictionResultEngine.Verification(true, true, true, true)

    @Test fun alternatingSequenceCanPassStrictChronologicalHoldout() {
        val rows = (0 until 200).map { if (it % 2 == 0) "ANDAR" else "BAHAR" }
        val result = HistoricalTransitionValidationEngine.analyze(rows, true, verified)
        assertEquals("VALIDATED HISTORICAL SIGNAL — CANDIDATE ONLY", result.status)
        assertEquals("ANDAR", result.candidateOutcome)
        assertTrue(result.accuracyPercent!! > result.baselineAccuracyPercent!!)
    }

    @Test fun balancedTransitionsDoNotInventWinner() {
        // Each prior outcome is followed equally often by RED and BLACK.
        // This deterministic sequence tests the no-signal case without relying
        // on a particular pseudo-random generator distribution.
        val rows = (0 until 2000).map { if ((it / 2) % 2 == 0) "RED" else "BLACK" }
        val result = HistoricalTransitionValidationEngine.analyze(rows, true, verified)
        assertNull(result.candidateOutcome)
        assertTrue(result.status.startsWith("WAIT"))
    }

    @Test fun unverifiedHistoryOrRulesAlwaysWait() {
        val rows = (0 until 200).map { if (it % 2 == 0) "PLAYER" else "BANKER" }
        assertEquals("WAIT", HistoricalTransitionValidationEngine.analyze(rows, false, verified).status)
        val unverified = GamePredictionResultEngine.Verification(true, true, false, true)
        assertEquals("WAIT", HistoricalTransitionValidationEngine.analyze(rows, true, unverified).status)
    }

    @Test fun insufficientHistoryAlwaysWaits() {
        val rows = (0 until 50).map { if (it % 2 == 0) "A" else "B" }
        assertEquals("WAIT", HistoricalTransitionValidationEngine.analyze(rows, true, verified).status)
    }
}
