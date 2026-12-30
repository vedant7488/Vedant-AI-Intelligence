package com.vedant.aiintelligence

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CasinoScreenParserTest {
    @Test
    fun recognizesLotteryAndNumberDrawScreens() {
        val cases = listOf(
            "POWERBALL official number draw",
            "DAILY DRAW results",
            "LOTTO PICK 3"
        )
        cases.forEach { text ->
            val parsed = CasinoScreenParser.parse(text).getOrThrow()
            assertTrue(text, "Lottery / number draw" in parsed.gameCandidates)
        }
    }

    @Test
    fun recognizesLiveCasinoAndNamedGameShows() {
        val cases = listOf(
            "LIVE CASINO table lobby",
            "LIVE DEALER baccarat table",
            "CRAZY TIME live show",
            "MONOPOLY LIVE"
        )
        cases.forEach { text ->
            val parsed = CasinoScreenParser.parse(text).getOrThrow()
            assertTrue(text, parsed.gameCandidates.isNotEmpty())
        }
    }

    @Test
    fun preservesMultipleCandidatesInsteadOfGuessingOneGame() {
        val parsed = CasinoScreenParser.parse("POWERBALL and LIVE CASINO").getOrThrow()
        assertEquals(
            setOf("Lottery / number draw", "Live casino"),
            parsed.gameCandidates.toSet()
        )
    }

    @Test
    fun recognitionDoesNotClaimAnOutcomeOrPrediction() {
        val parsed = CasinoScreenParser.parse("POWERBALL winning numbers pending").getOrThrow()
        assertTrue(parsed.gameCandidates.contains("Lottery / number draw"))
        assertTrue(parsed.notes.any { it.contains("does not reveal") })
    }
}
