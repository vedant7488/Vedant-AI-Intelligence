package com.vedant.aiintelligence

import org.junit.Assert.assertTrue
import org.junit.Test

class CoreAiLogicRoutingTest {
    @Test fun comparisonCommandRoutesToLogicEngine() {
        val answer = CoreAiEngine.respond("compare 10 > 5").getOrThrow().answer
        assertTrue(answer.contains("true"))
    }
    @Test fun booleanCommandRoutesToLogicEngine() {
        val answer = CoreAiEngine.respond("and true false").getOrThrow().answer
        assertTrue(answer.contains("false"))
    }
    @Test fun trendCommandDescribesSequence() {
        val answer = CoreAiEngine.respond("trend 1 2 3").getOrThrow().answer
        assertTrue(answer.contains("STRICTLY_INCREASING"))
        assertTrue(answer.contains("does not predict"))
    }
}
