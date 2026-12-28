package com.vedant.aiintelligence

import org.junit.Assert.assertTrue
import org.junit.Test

class CoreAiMathematicsRoutingTest {
    @Test fun factorialCommandUsesMathEngine() {
        val answer = CoreAiEngine.respond("factorial 5").getOrThrow().answer
        assertTrue(answer.contains("120"))
    }

    @Test fun combinationCommandUsesGameMathEngine() {
        val answer = CoreAiEngine.respond("combination 5 choose 2").getOrThrow().answer
        assertTrue(answer.contains("10"))
    }

    @Test fun probabilityCommandExplainsBaseline() {
        val answer = CoreAiEngine.respond("probability 1 out of 4").getOrThrow().answer
        assertTrue(answer.contains("25.0000%"))
        assertTrue(answer.contains("not a prediction"))
    }

    @Test fun expectedValueCommandShowsBreakEvenAndLimitations() {
        val answer = CoreAiEngine.respond("expected value 0.5 2 100").getOrThrow().answer
        assertTrue(answer.contains("Break-even probability"))
        assertTrue(answer.contains("does not predict"))
    }
}
