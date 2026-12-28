package com.vedant.aiintelligence

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArithmeticExpressionEngineTest {
    @Test fun respectsOperatorPrecedence() {
        assertEquals(14.0, ArithmeticExpressionEngine.evaluate("2 + 3 * 4").getOrThrow(), 0.000001)
    }

    @Test fun supportsParenthesesAndUnarySigns() {
        assertEquals(-9.0, ArithmeticExpressionEngine.evaluate("-(2 + 7)").getOrThrow(), 0.000001)
    }

    @Test fun supportsDivisionAndModulo() {
        assertEquals(5.0, ArithmeticExpressionEngine.evaluate("17 % 7 + 2").getOrThrow(), 0.000001)
    }

    @Test fun rejectsDivisionByZero() {
        assertTrue(ArithmeticExpressionEngine.evaluate("9 / (3 - 3)").isFailure)
    }

    @Test fun rejectsTrailingTokensAndCodeLikeInput() {
        assertTrue(ArithmeticExpressionEngine.evaluate("2 + 3 xyz").isFailure)
        assertTrue(ArithmeticExpressionEngine.evaluate("2 + 3; alert(1)").isFailure)
    }

    @Test fun coreAssistantRoutesPlainArithmetic() {
        val reply = CoreAiEngine.respond("calculate (12 + 8) * 3").getOrThrow()
        assertTrue(reply.answer.contains("60.0"))
        assertEquals("Mathematics • Arithmetic", reply.intent)
    }
}
