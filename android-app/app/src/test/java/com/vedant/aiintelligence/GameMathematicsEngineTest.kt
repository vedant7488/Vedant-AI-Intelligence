package com.vedant.aiintelligence

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class GameMathematicsEngineTest {
    @Test fun factorialAndCombinationsAreCalculated() {
        assertEquals(120.0, GameMathematicsEngine.factorial(5).getOrThrow(), 1e-9)
        assertEquals(10.0, GameMathematicsEngine.combinations(5, 2).getOrThrow(), 1e-9)
        assertEquals(20.0, GameMathematicsEngine.permutations(5, 2).getOrThrow(), 1e-9)
    }
    @Test fun probabilityAndOddsConversionAreCorrect() {
        assertEquals(25.0, GameMathematicsEngine.probabilityPercent(1.0, 4.0).getOrThrow(), 1e-9)
        assertEquals(50.0, GameMathematicsEngine.decimalOddsToProbabilityPercent(2.0).getOrThrow(), 1e-9)
    }
    @Test fun expectedValueIncludesWinAndLossAndBreakEven() {
        val report = GameMathematicsEngine.expectedValue(0.5, 2.0, 100.0).getOrThrow()
        assertEquals(0.0, report.expectedNet, 1e-9)
        assertEquals(50.0, report.breakEvenProbability * 100.0, 1e-9)
    }
    @Test fun invalidInputsAreRejected() {
        assertFalse(GameMathematicsEngine.combinations(4, 5).isSuccess)
        assertFalse(GameMathematicsEngine.probabilityPercent(5.0, 4.0).isSuccess)
        assertFalse(GameMathematicsEngine.expectedValue(1.2, 2.0, 100.0).isSuccess)
        assertEquals(1.0, GameMathematicsEngine.factorial(0).getOrThrow(), 1e-9)
    }
}
