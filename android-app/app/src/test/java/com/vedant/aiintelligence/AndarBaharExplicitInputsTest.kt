package com.vedant.aiintelligence

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AndarBaharExplicitInputsTest {
    @Test
    fun onlyExplicitlyLabelledFieldsSatisfyLiveInputGate() {
        val text = """
            JOKER: K OF HEARTS
            FIRST DEALING SIDE: ANDAR
            ANDAR CARDS: 2, 7, Q
            BAHAR CARDS: 3, K, 9
        """.trimIndent()

        assertEquals(
            setOf("joker_rank", "first_dealing_side", "ordered_andar_cards", "ordered_bahar_cards"),
            AndarBaharScreenParser.explicitlyDetectedInputKeys(text)
        )
    }

    @Test
    fun genericCardTokensAndUnlabelledSideNamesDoNotSatisfyGate() {
        val text = "ANDAR BAHAR K Q A 10"
        assertTrue(AndarBaharScreenParser.explicitlyDetectedInputKeys(text).isEmpty())
    }

    @Test
    fun malformedOrPartiallyReadCardListsAreRejected() {
        val text = """
            JOKER: K
            FIRST SIDE: BAHAR
            ANDAR CARDS: 2, ?, Q
            BAHAR CARDS: 3, 8
        """.trimIndent()
        assertEquals(
            setOf("joker_rank", "first_dealing_side", "ordered_bahar_cards"),
            AndarBaharScreenParser.explicitlyDetectedInputKeys(text)
        )
    }

    @Test
    fun oversizedOcrTextCannotOpenGate() {
        assertTrue(AndarBaharScreenParser.explicitlyDetectedInputKeys("JOKER: K\n" + "x".repeat(20_001)).isEmpty())
    }
    @Test
    fun evaluatorDoesNotSkipMissingExpectedCardInDealOrder() {
        val result = AndarBaharScreenParser.evaluateRound(
            jokerRank = "K",
            andarCards = emptyList(),
            baharCards = listOf("K"),
            firstSide = "ANDAR"
        ).getOrThrow()
        assertEquals(null, result)
    }

    @Test
    fun evaluatorFindsFirstMatchingCardWhenSequenceIsComplete() {
        val result = AndarBaharScreenParser.evaluateRound(
            jokerRank = "K",
            andarCards = listOf("2", "K"),
            baharCards = listOf("A", "7"),
            firstSide = "ANDAR"
        ).getOrThrow()
        assertEquals("ANDAR", result?.winnerSide)
        assertEquals(3, result?.cardsDealtBeforeMatch)
    }

}
