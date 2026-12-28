package com.vedant.aiintelligence

import org.junit.Assert.*
import org.junit.Test

class GameRulesVerificationEngineTest {
    @Test
    fun unknownGameMustNotStartAnalysis() {
        val report = GameRulesVerificationEngine.verify(
            GameRulesVerificationEngine.VerificationRequest(
                detectedGame = "UNKNOWN GAME",
                provider = "Provider",
                exactVariant = "Table A",
                rulesConfirmedByOwner = true,
                roundIsActive = true,
                requiredInputsPresent = emptySet()
            )
        )
        assertEquals(GameRulesVerificationEngine.AnalysisState.VERIFY_GAME, report.state)
        assertFalse(report.mayStartAnalysis)
    }

    @Test
    fun andarBaharRequiresProviderAndExactVariant() {
        val report = GameRulesVerificationEngine.verify(
            GameRulesVerificationEngine.VerificationRequest(
                detectedGame = "ANDAR BAHAR",
                provider = null,
                exactVariant = null,
                rulesConfirmedByOwner = false,
                roundIsActive = true,
                requiredInputsPresent = emptySet()
            )
        )
        assertEquals(GameRulesVerificationEngine.AnalysisState.VERIFY_RULES, report.state)
        assertFalse(report.mayStartAnalysis)
    }

    @Test
    fun andarBaharRequiresAllRoundInputsBeforeAnalysis() {
        val report = GameRulesVerificationEngine.verify(
            GameRulesVerificationEngine.VerificationRequest(
                detectedGame = "ANDAR BAHAR",
                provider = "Example Provider",
                exactVariant = "Andar-first table",
                rulesConfirmedByOwner = true,
                roundIsActive = true,
                requiredInputsPresent = setOf("joker_rank", "first_dealing_side")
            )
        )
        assertEquals(GameRulesVerificationEngine.AnalysisState.WAIT_FOR_REQUIRED_INPUTS, report.state)
        assertTrue(report.missingItems.contains("ordered_andar_cards"))
        assertTrue(report.missingItems.contains("ordered_bahar_cards"))
        assertFalse(report.mayStartAnalysis)
    }

    @Test
    fun nonImplementedProviderVariantMustRemainBlocked() {
        val report = GameRulesVerificationEngine.verify(
            GameRulesVerificationEngine.VerificationRequest(
                detectedGame = "ROULETTE",
                provider = "Example Provider",
                exactVariant = "European Roulette",
                rulesConfirmedByOwner = true,
                roundIsActive = true,
                requiredInputsPresent = setOf("provider_specific_round_data", "verified_outcome_history")
            )
        )
        assertEquals(GameRulesVerificationEngine.AnalysisState.VERIFY_RULES, report.state)
        assertFalse(report.mayStartAnalysis)
    }

    @Test
    fun andarBaharCanPassOnlyWhenEveryRequiredInputIsPresent() {
        val report = GameRulesVerificationEngine.verify(
            GameRulesVerificationEngine.VerificationRequest(
                detectedGame = "ANDAR BAHAR",
                provider = "Example Provider",
                exactVariant = "Andar-first table",
                rulesConfirmedByOwner = true,
                roundIsActive = true,
                requiredInputsPresent = setOf(
                    "joker_rank", "first_dealing_side",
                    "ordered_andar_cards", "ordered_bahar_cards"
                )
            )
        )
        assertEquals(GameRulesVerificationEngine.AnalysisState.READY_FOR_ANALYSIS, report.state)
        assertTrue(report.mayStartAnalysis)
    }
    @Test
    fun broadGameDirectoryRecognizesMultipleIndependentGameFamilies() {
        val expected = listOf(
            "BACCARAT", "ROULETTE", "BLACKJACK", "POKER",
            "CARIBBEAN STUD", "CASINO HOLD'EM", "THREE CARD POKER",
            "ULTIMATE TEXAS HOLD'EM", "PONTOON", "SPANISH 21",
            "RED DOG", "CASINO WAR", "TEEN PATTI", "DRAGON TIGER",
            "SIC BO", "KENO", "BINGO", "VIDEO POKER", "PAI GOW",
            "AVIATOR", "MINES", "PLINKO", "LOTTERY", "CRAZY TIME"
        )
        expected.forEach { game ->
            assertNotNull("Missing game directory entry: $game", GameRulesVerificationEngine.findPack(game))
        }
    }

    @Test
    fun allNonCoreGameVariantsStayBlockedUntilProviderRulesAreImplemented() {
        val games = listOf("BACCARAT", "ROULETTE", "BLACKJACK", "POKER", "SIC BO", "MINES", "PLINKO")
        games.forEach { game ->
            val report = GameRulesVerificationEngine.verify(
                GameRulesVerificationEngine.VerificationRequest(
                    detectedGame = game,
                    provider = "Owner-confirmed provider",
                    exactVariant = "Owner-confirmed variant",
                    rulesConfirmedByOwner = true,
                    roundIsActive = true,
                    requiredInputsPresent = setOf("provider_specific_round_data", "verified_outcome_history")
                )
            )
            assertEquals(game, GameRulesVerificationEngine.AnalysisState.VERIFY_RULES, report.state)
            assertFalse("$game must not pass without its own implemented rule module", report.mayStartAnalysis)
        }
    }

}
