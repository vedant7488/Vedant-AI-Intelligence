package com.vedant.aiintelligence

import org.junit.Assert.*
import org.junit.Test

class GamePredictionLifecycleEngineTest {
    private fun request() = GameAnalysisPredictionEngine.Request(
        screenText = "ANDAR BAHAR PLACE YOUR BETS ROUND #42",
        provider = "Test Provider",
        exactVariant = "Standard Andar Bahar",
        rulesConfirmedByOwner = true,
        roundIsActive = true,
        requiredInputsPresent = setOf("joker_rank", "first_dealing_side", "ordered_andar_cards", "ordered_bahar_cards"),
        history = listOf(
            UniversalGameAnalysisEngine.Observation("ANDAR"),
            UniversalGameAnalysisEngine.Observation("BAHAR"),
            UniversalGameAnalysisEngine.Observation("ANDAR")
        ),
        candidateOutcome = "ANDAR",
        validationCases = 400,
        validationCorrect = 300,
        baselineAccuracyPercent = 50.0,
        ownerVerifiedHistory = true
    )

    @Test fun validatedLivePickIsAutomaticallySavedOncePerExplicitRound() {
        val first = GamePredictionLifecycleEngine.analyzeAndRecord(request(), emptyList(), 100L)
        assertEquals("PICK READY", first.analysis.prediction.status)
        assertEquals("ANDAR", first.forecasts.single().forecast)
        assertEquals("ANDAR BAHAR:Test Provider:Standard Andar Bahar:42", first.roundKey)
        assertNotNull(first.savedForecastId)

        val repeated = GamePredictionLifecycleEngine.analyzeAndRecord(request(), first.forecasts, 200L)
        assertTrue(repeated.duplicateRoundForecast)
        assertEquals(1, repeated.forecasts.size)
    }

    @Test fun noExplicitRoundNumberMeansNoAutomaticDuplicateProneSave() {
        val cycle = GamePredictionLifecycleEngine.analyzeAndRecord(
            request().copy(screenText = "ANDAR BAHAR PLACE YOUR BETS"),
            emptyList(),
            100L
        )
        assertTrue(cycle.forecasts.isEmpty())
        assertNull(cycle.savedForecastId)
    }

    @Test fun actualOcrCandidateIsNotAutoSettledAndOwnerConfirmationIsRequiredForAccuracy() {
        val cycle = GamePredictionLifecycleEngine.analyzeAndRecord(request(), emptyList(), 100L)
        val saved = cycle.forecasts.single()
        assertFalse(saved.isSettled)

        val unverified = GamePredictionLifecycleEngine.confirmActualResult(
            cycle.forecasts, saved.id, "ANDAR", false, "", 200L
        )
        assertEquals(0, PredictionLearningEngine.summary(unverified).verifiedSettled)
        assertEquals(1, PredictionLearningEngine.summary(unverified).unverifiedSettled)

        val verified = GamePredictionLifecycleEngine.confirmActualResult(
            cycle.forecasts, saved.id, "ANDAR", true, "", 300L
        )
        assertEquals(1, PredictionLearningEngine.summary(verified).verifiedSettled)
        assertEquals(1, PredictionLearningEngine.summary(verified).correct)
    }
    @Test fun ownerVerifiedChronologicalHistoryFeedsValidatedCandidateIntoLiveLedger() {
        val chronologicalHistory = (0 until 111).map { index ->
            if (index % 2 == 0) "ANDAR" else "BAHAR"
        }
        val liveRequest = request().copy(
            candidateOutcome = null,
            validationCases = 0,
            validationCorrect = 0,
            baselineAccuracyPercent = 0.0,
            transitionOutcomes = chronologicalHistory
        )

        val cycle = GamePredictionLifecycleEngine.analyzeAndRecord(liveRequest, emptyList(), 500L)

        assertEquals("PICK READY", cycle.analysis.prediction.status)
        assertEquals("BAHAR", cycle.forecasts.single().forecast)
        assertNotNull(cycle.savedForecastId)
    }

}
