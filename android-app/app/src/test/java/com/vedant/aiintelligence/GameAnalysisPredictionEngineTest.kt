package com.vedant.aiintelligence

import org.junit.Assert.*
import org.junit.Test

class GameAnalysisPredictionEngineTest {
    private fun request(
        candidate: String? = "ANDAR",
        validationCases: Int = 400,
        validationCorrect: Int = 300
    ) = GameAnalysisPredictionEngine.Request(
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
        candidateOutcome = candidate,
        validationCases = validationCases,
        validationCorrect = validationCorrect,
        baselineAccuracyPercent = 50.0,
        ownerVerifiedHistory = true
    )

    @Test fun ownerHistoryParserRejectsMixedOrUnknownLabelsWithoutCompressingSequence() {
        assertNull(AndarBaharScreenParser.parseOwnerVerifiedHistory("ANDAR, UNKNOWN, BAHAR"))
        assertNull(AndarBaharScreenParser.parseOwnerVerifiedHistory("ANDAR, PLAYER, BAHAR"))
    }

    @Test fun ownerHistoryParserPreservesValidChronologicalSequence() {
        assertEquals(
            listOf("ANDAR", "BAHAR", "ANDAR"),
            AndarBaharScreenParser.parseOwnerVerifiedHistory("andar, bahar\\nANDAR")
        )
        assertNull(AndarBaharScreenParser.parseOwnerVerifiedHistory(" , ; "))
    }

    @Test fun identifiesAndAnalyzesGameAndAllowsValidatedCandidate() {
        val report = GameAnalysisPredictionEngine.analyze(request())
        assertEquals("ANDAR BAHAR", report.identifiedGame)
        assertEquals("READY_FOR_ANALYSIS", report.ruleState)
        assertNotNull(report.analysis)
        assertEquals("PICK READY", report.prediction.status)
        assertEquals("ANDAR", report.prediction.outcome)
    }

    @Test fun usesOnlyOwnerVerifiedChronologicalHistoryForTransitionCandidate() {
        val sequence = (0 until 140).map { if (it % 2 == 0) "ANDAR" else "BAHAR" }
        val report = GameAnalysisPredictionEngine.analyze(
            request(candidate = null).copy(
                ownerVerifiedHistory = true,
                transitionOutcomes = sequence
            )
        )
        assertEquals("PICK READY", report.prediction.status)
        assertNotNull(report.prediction.outcome)
    }

    @Test fun exposesChronologicalHoldoutMetricsForPredictionAudit() {
        val sequence = (0 until 140).map { if (it % 2 == 0) "ANDAR" else "BAHAR" }
        val report = GameAnalysisPredictionEngine.analyze(
            request(candidate = null).copy(transitionOutcomes = sequence)
        )
        assertEquals("VALIDATED HISTORICAL SIGNAL — CANDIDATE ONLY", report.transitionStatus)
        assertEquals(98, report.transitionTrainingRows)
        assertTrue(report.transitionTestedPredictions >= 30)
        assertNotNull(report.transitionAccuracyPercent)
        assertNotNull(report.transitionBaselineAccuracyPercent)
    }

    @Test fun failedChronologicalHoldoutCannotBeBypassedByFallbackCandidate() {
        val sequence = (0 until 2_000).map { if ((it / 2) % 2 == 0) "ANDAR" else "BAHAR" }
        val report = GameAnalysisPredictionEngine.analyze(
            request(candidate = "ANDAR").copy(transitionOutcomes = sequence)
        )
        assertEquals("WAIT", report.prediction.status)
        assertNull(report.prediction.outcome)
        assertTrue(report.transitionStatus!!.startsWith("WAIT"))
    }

    @Test fun refusesTransitionCandidateWhenHistoryIsNotOwnerVerified() {
        val sequence = (0 until 140).map { if (it % 2 == 0) "ANDAR" else "BAHAR" }
        val report = GameAnalysisPredictionEngine.analyze(
            request(candidate = null).copy(
                ownerVerifiedHistory = false,
                transitionOutcomes = sequence
            )
        )
        assertEquals("WAIT", report.prediction.status)
    }

    @Test fun refusesToConvertHistoryStreakIntoPredictionWithoutValidation() {
        val report = GameAnalysisPredictionEngine.analyze(request(validationCases = 20, validationCorrect = 18))
        assertEquals("WAIT", report.prediction.status)
        assertNull(report.prediction.outcome)
    }

    @Test fun blocksWhenRequiredLiveInputsAreMissing() {
        val report = GameAnalysisPredictionEngine.analyze(
            request().copy(requiredInputsPresent = setOf("joker_rank"))
        )
        assertEquals("WAIT_FOR_REQUIRED_INPUTS", report.ruleState)
        assertEquals("WAIT", report.prediction.status)
    }

    @Test fun parserLabelsForCrashAndLotteryResolveToRulePacks() {
        assertNotNull(GameRulesVerificationEngine.findPack("CRASH GAME"))
        assertNotNull(GameRulesVerificationEngine.findPack("LOTTERY / DRAW"))
    }

    @Test fun descriptiveHistoryIsBlockedWhenProviderRulesAreNotImplemented() {
        val report = GameAnalysisPredictionEngine.analyze(
            request().copy(
                screenText = "BACCARAT PLACE YOUR BETS ROUND #18",
                history = listOf(
                    UniversalGameAnalysisEngine.Observation("PLAYER"),
                    UniversalGameAnalysisEngine.Observation("BANKER")
                )
            )
        )
        assertNull(report.analysis)
        assertEquals("WAIT", report.prediction.status)
    }

    @Test fun blocksAmbiguousScreens() {
        val report = GameAnalysisPredictionEngine.analyze(
            request().copy(screenText = "ANDAR BAHAR BACCARAT PLACE YOUR BETS")
        )
        assertNull(report.identifiedGame)
        assertEquals("WAIT", report.prediction.status)
    }


    @Test fun refusesArbitraryOutcomeLabelsForAndarBahar() {
        val report = GameAnalysisPredictionEngine.analyze(request(candidate = "PLAYER"))
        assertEquals("WAIT", report.prediction.status)
        assertNull(report.prediction.outcome)
    }

    @Test fun refusesDescriptiveHistoryUnlessOwnerVerified() {
        val report = GameAnalysisPredictionEngine.analyze(
            request().copy(ownerVerifiedHistory = false)
        )
        assertNull(report.analysis)
        assertEquals("WAIT", report.prediction.status)
    }

    @Test fun refusesTransitionHistoryWithForeignOutcomeVocabulary() {
        val sequence = (0 until 140).map { if (it % 2 == 0) "ANDAR" else "PLAYER" }
        val report = GameAnalysisPredictionEngine.analyze(
            request(candidate = null).copy(ownerVerifiedHistory = true, transitionOutcomes = sequence)
        )
        assertEquals("WAIT", report.prediction.status)
        assertNull(report.prediction.outcome)
    }

    @Test fun rejectsCandidateWhoseValidatedLowerBoundDoesNotBeatBaseline() {
        val report = GameAnalysisPredictionEngine.analyze(
            request(validationCases = 400, validationCorrect = 210)
        )
        assertEquals("WAIT", report.prediction.status)
    }
}
