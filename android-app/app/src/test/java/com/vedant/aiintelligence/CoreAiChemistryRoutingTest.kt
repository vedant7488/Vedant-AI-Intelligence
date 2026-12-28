package com.vedant.aiintelligence

import org.junit.Assert.assertTrue
import org.junit.Test

class CoreAiChemistryRoutingTest {
    @Test fun formulaCommandRoutesToChemistryEngine() {
        val answer = CoreAiEngine.respond("molar mass H2O").getOrThrow().answer
        assertTrue(answer.contains("18.015"))
        assertTrue(answer.contains("g/mol"))
    }
    @Test fun molarityCommandRoutesToChemistryEngine() {
        val answer = CoreAiEngine.respond("molarity 1 0.5").getOrThrow().answer
        assertTrue(answer.contains("2.0"))
        assertTrue(answer.contains("mol/L"))
    }
}
