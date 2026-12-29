package com.vedant.aiintelligence

import org.junit.Assert.*
import org.junit.Test

class AndarBaharScreenParserTest {
    @Test
    fun explicitAndarFirstRoundReturnsOnlyTheFirstJokerRankMatch() {
        val text = """
            JOKER: 7 OF HEARTS
            FIRST DEALING SIDE: ANDAR
            ANDAR CARDS: 2, 7, K
            BAHAR CARDS: 3, 4
        """.trimIndent()

        val candidate = AndarBaharScreenParser.parseExplicitRoundCandidate(text).getOrThrow()

        assertNotNull(candidate)
        assertEquals("ANDAR", candidate?.winnerSide)
        assertEquals("7", candidate?.matchingCard)
        assertEquals(3, candidate?.cardsDealtBeforeMatch)
    }

    @Test
    fun explicitBaharFirstRoundUsesConfirmedOpeningSide() {
        val text = """
            JOKER CARD: K
            DEALING FIRST: BAHAR
            ANDAR CARDS: A, 2
            BAHAR CARDS: Q, K
        """.trimIndent()

        val candidate = AndarBaharScreenParser.parseExplicitRoundCandidate(text).getOrThrow()

        assertEquals("BAHAR", candidate?.winnerSide)
        assertEquals(3, candidate?.cardsDealtBeforeMatch)
    }

    @Test
    fun missingExplicitFieldFailsClosed() {
        val text = """
            JOKER: 7
            FIRST DEALING SIDE: ANDAR
            ANDAR CARDS: 2, 7
        """.trimIndent()

        assertTrue(AndarBaharScreenParser.parseExplicitRoundCandidate(text).isFailure)
    }

    @Test
    fun duplicateJokerLabelsFailClosedAsAmbiguous() {
        val text = """
            JOKER: 7
            JOKER: 8
            FIRST DEALING SIDE: ANDAR
            ANDAR CARDS: 2, 7
            BAHAR CARDS: 3
        """.trimIndent()

        assertTrue(AndarBaharScreenParser.parseExplicitRoundCandidate(text).isFailure)
    }

    @Test
    fun noJokerMatchReturnsNoCandidateInsteadOfGuessing() {
        val text = """
            JOKER: 7
            FIRST DEALING SIDE: ANDAR
            ANDAR CARDS: 2, 3
            BAHAR CARDS: 4, 5
        """.trimIndent()

        assertNull(AndarBaharScreenParser.parseExplicitRoundCandidate(text).getOrThrow())
    }

    @Test
    fun malformedCardTokenFailsClosed() {
        val text = """
            JOKER: 7
            FIRST DEALING SIDE: ANDAR
            ANDAR CARDS: 2, UNKNOWN
            BAHAR CARDS: 3
        """.trimIndent()

        assertTrue(AndarBaharScreenParser.parseExplicitRoundCandidate(text).isFailure)
    }
}
