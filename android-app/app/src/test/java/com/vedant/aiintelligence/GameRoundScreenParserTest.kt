package com.vedant.aiintelligence

import org.junit.Assert.assertEquals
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

    @Test fun derivesActualSideFromExplicitJokerAndOrderedDealFields() {
        val text = """ANDAR BAHAR
JOKER: A
FIRST DEALING SIDE: ANDAR
ANDAR CARDS: K, A
BAHAR CARDS: Q, 7"""
        val result = GameRoundScreenParser.parse(text)
        assertEquals("ANDAR", result?.resultCandidate)
    }

    @Test fun doesNotDeriveResultWhenOrderedDealHasMissingExpectedCard() {
        val text = """ANDAR BAHAR
JOKER: A
FIRST DEALING SIDE: ANDAR
ANDAR CARDS: K
BAHAR CARDS: Q, 7"""
        val result = GameRoundScreenParser.parse(text)
        assertNull(result?.resultCandidate)
    }

    @Test fun refusesAmbiguousWinnerText() {
        val result = GameRoundScreenParser.parse("ANDAR BAHAR\nWINNER: ANDAR\nRESULT: BAHAR")
        assertNull(result?.resultCandidate)
    }
}
