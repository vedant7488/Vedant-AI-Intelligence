package com.vedant.aiintelligence

import org.junit.Assert.*
import org.junit.Test

class GameHistorySequenceExtractorTest {
    @Test
    fun readsAndarBaharHistoryWhenHeadingAndChipsAreOnSeparateRows() {
        val result = GameHistorySequenceExtractor.extract(
            "ANDAR BAHAR\nHISTORY\nA B A B\nBETTING OPEN",
            "ANDAR BAHAR"
        )
        assertNotNull(result)
        assertEquals(listOf("ANDAR", "BAHAR", "ANDAR", "BAHAR"), result!!.outcomes)
    }

    @Test
    fun readsBaccaratHistoryFromTheRowImmediatelyAfterItsLabel() {
        val result = GameHistorySequenceExtractor.extract(
            "BACCARAT\nLAST RESULTS:\nPLAYER BANKER TIE\nPLACE YOUR BETS",
            "BACCARAT"
        )
        assertNotNull(result)
        assertEquals(listOf("PLAYER", "BANKER", "TIE"), result!!.outcomes)
    }

    @Test
    fun keepsUnlabelledLettersOutOfGameHistory() {
        assertNull(
            GameHistorySequenceExtractor.extract(
                "ANDAR BAHAR\nA B A B\nBETTING OPEN",
                "ANDAR BAHAR"
            )
        )
    }

    @Test
    fun readsRouletteNumbersFromTheNextHistoryRow() {
        val result = GameHistorySequenceExtractor.extract(
            "LIVE ROULETTE\nHISTORY\n17 0 32 5\nPLACE BETS",
            "ROULETTE"
        )
        assertNotNull(result)
        assertEquals(
            listOf("NUMBER 17", "NUMBER 0", "NUMBER 32", "NUMBER 5"),
            result!!.outcomes
        )
    }
}
