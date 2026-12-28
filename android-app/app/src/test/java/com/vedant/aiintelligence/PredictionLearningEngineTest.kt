package com.vedant.aiintelligence

import org.junit.Assert.*
import org.junit.Test

class PredictionLearningEngineTest {
    @Test
    fun rulesAndForecastsRoundTripWithoutLosingUserEvidence() {
        val rules = PredictionLearningEngine.addRule(
            emptyList(), "Baccarat", "OCR shows round complete", "Record PLAYER/BANKER", 100L
        )
        val tested = PredictionLearningEngine.recordRuleTest(rules, rules.first().id, 20, 12)
        val restoredRules = PredictionLearningEngine.decodeRules(PredictionLearningEngine.encodeRules(tested))
        assertEquals("OCR shows round complete", restoredRules.first().condition)
        assertEquals(60.0, restoredRules.first().testedAccuracyPercent!!, 0.000001)

        val forecasts = PredictionLearningEngine.recordForecast(
            emptyList(), "Baccarat", "PLAYER 1.90 / BANKER 2.00", "PLAYER",
            65.0, "Owner-approved screen OCR", listOf(rules.first().id), 200L
        )
        val restored = PredictionLearningEngine.decodeForecasts(
            PredictionLearningEngine.encodeForecasts(forecasts)
        )
        assertEquals("PLAYER 1.90 / BANKER 2.00", restored.first().inputSnapshot)
        assertEquals("Owner-approved screen OCR", restored.first().source)
        assertEquals(rules.first().id.toString(), restored.first().appliedRuleIds)
    }

    @Test
    fun onlyOwnerVerifiedActualResultsCountTowardAccuracy() {
        var entries = PredictionLearningEngine.recordForecast(
            emptyList(), "Roulette", "wheel screen data", "RED", 80.0, "OCR", emptyList(), 100L
        )
        entries = PredictionLearningEngine.settle(entries, entries.first().id, "BLACK", false, "", 200L)
        var summary = PredictionLearningEngine.summary(entries)
        assertEquals(0, summary.verifiedSettled)
        assertEquals(1, summary.unverifiedSettled)
        assertNull(summary.accuracyPercent)

        entries = PredictionLearningEngine.recordForecast(
            entries, "Roulette", "second wheel screen", "BLACK", 80.0, "OCR", emptyList(), 300L
        )
        entries = PredictionLearningEngine.settle(entries, entries.last().id, "BLACK", true, "", 400L)
        summary = PredictionLearningEngine.summary(entries)
        assertEquals(1, summary.verifiedSettled)
        assertEquals(1, summary.correct)
        assertEquals(100.0, summary.accuracyPercent!!, 0.000001)
        assertEquals(1, summary.unverifiedSettled)
        assertEquals(1, summary.calibration.first().count)
        assertEquals(80.0, summary.calibration.first().averageConfidencePercent, 0.000001)
    }

    @Test
    fun incorrectVerifiedForecastRequiresAnErrorReasonFallback() {
        var entries = PredictionLearningEngine.recordForecast(
            emptyList(), "Sports", "match evidence", "HOME", 55.0, "Manual input", emptyList(), 10L
        )
        entries = PredictionLearningEngine.settle(entries, entries.first().id, "AWAY", true, "Lineup changed", 20L)
        assertEquals("Lineup changed", entries.first().errorReason)
        assertFalse(entries.first().isCorrect)
    }

    @Test
    fun rejectsInvalidConfidenceAndInvalidRuleTestMetrics() {
        assertTrue(runCatching {
            PredictionLearningEngine.recordForecast(emptyList(), "X", "data", "Y", 120.0, "", emptyList(), 1L)
        }.isFailure)
        val rule = PredictionLearningEngine.addRule(emptyList(), "X", "when", "then", 1L).first()
        assertTrue(runCatching {
            PredictionLearningEngine.recordRuleTest(listOf(rule), rule.id, 3, 4)
        }.isFailure)
    }
}
