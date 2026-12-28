package com.vedant.aiintelligence

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LogicAnalysisEngineTest {
    @Test fun evaluatesComparisonsAndBooleanOperations() {
        assertTrue(LogicAnalysisEngine.compare(10.0, ">", 5.0).getOrThrow().result)
        assertFalse(LogicAnalysisEngine.compare(2.0, ">=", 3.0).getOrThrow().result)
        assertTrue(LogicAnalysisEngine.boolean("and", true, true).getOrThrow())
        assertFalse(LogicAnalysisEngine.boolean("xor", true, true).getOrThrow())
        assertTrue(LogicAnalysisEngine.boolean("not", false).getOrThrow())
    }
    @Test fun describesSequencesWithoutPredictingNextValue() {
        assertEquals("STRICTLY_INCREASING", LogicAnalysisEngine.analyzeSequence(listOf(1.0, 2.0, 3.0)).getOrThrow().classification)
        assertEquals("ALTERNATING_DIRECTION", LogicAnalysisEngine.analyzeSequence(listOf(1.0, 3.0, 2.0, 4.0)).getOrThrow().classification)
        assertEquals("CONSTANT", LogicAnalysisEngine.analyzeSequence(listOf(2.0, 2.0, 2.0)).getOrThrow().classification)
    }
}
