package com.vedant.aiintelligence

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class GameRoundScreenParserTest {
    @Test fun readsExplicitAndarBaharWinnerAsActualResult() {
        val result = GameRoundScreenParser.parse("ANDAR BAHAR\nROUND RESULT: ANDAR")
        assertEquals("ANDAR", result?.resultCandidate)
    }

    @Test fun readsExplicitBaharSideWonAsActualResult() {
        val result = GameRoundScreenParser.parse("ANDAR BAHAR\nBAHAR SIDE WON")
        assertEquals("BAHAR", result?.resultCandidate)
    }

    @Test fun doesNotTreatPredictionOrBetLabelAsActualResult() {
        val result = GameRoundScreenParser.parse("ANDAR BAHAR\nNEXT PICK: ANDAR\nBET ON BAHAR")
        assertNull(result?.resultCandidate)
    }

    @Test fun refusesAmbiguousWinnerText() {
        val result = GameRoundScreenParser.parse("ANDAR BAHAR\nWINNER: ANDAR\nRESULT: BAHAR")
        assertNull(result?.resultCandidate)
    }

    @Test fun recognizesAdditionalCasinoGameFamiliesWithoutGuessingResults() {
        val cases = listOf(
            "VIDEO POKER" to "VIDEO POKER",
            "TEXAS HOLD'EM" to "POKER",
            "CARIBBEAN STUD" to "CARIBBEAN STUD",
            "CASINO HOLD EM" to "CASINO HOLD EM",
            "THREE CARD POKER" to "THREE CARD POKER",
            "ULTIMATE TEXAS HOLD EM" to "ULTIMATE TEXAS HOLD EM",
            "PAI GOW" to "PAI GOW",
            "SIC BO" to "SIC BO",
            "HIGH LOW DICE" to "DICE",
            "PLINKO" to "PLINKO",
            "CRAZY TIME" to "LIVE GAME SHOW"
        )
        cases.forEach { (screen, expected) ->
            val parsed = GameRoundScreenParser.parse("$screen PLACE YOUR BETS ROUND #12")
            assertEquals("Wrong game for $screen", expected, parsed?.game)
            assertNotNull("Missing rules catalog entry for $screen", GameRulesVerificationEngine.findPack(expected))
            assertNull("No game-specific actual result is implemented for $screen", parsed?.resultCandidate)
        }
    }

    @Test fun gameLobbyWithTwoCasinoGamesRemainsAmbiguous() {
        assertNull(GameRoundScreenParser.parse("BACCARAT PAI GOW PLACE YOUR BETS"))
    }
}
