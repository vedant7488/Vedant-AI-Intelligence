package com.vedant.aiintelligence

import org.junit.Assert.assertTrue
import org.junit.Test

class CoreAiAndarBaharRoutingTest {
    @Test fun andarBaharProbabilityCommandUsesExactMathBaseline() {
        val answer = CoreAiEngine.respond("Andar Bahar probability baseline").getOrThrow().answer
        assertTrue(answer.contains("51.5006%"))
        assertTrue(answer.contains("48.4994%"))
        assertTrue(answer.contains("not a next-round prediction"))
    }
}