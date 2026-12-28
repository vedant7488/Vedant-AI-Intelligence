package com.vedant.aiintelligence

/**
 * Bounded arithmetic expression evaluator for offline calculations.
 * Supports +, -, *, /, %, unary signs and parentheses. No scripting or eval.
 */
object ArithmeticExpressionEngine {
    fun evaluate(expression: String): Result<Double> = runCatching {
        require(expression.isNotBlank() && expression.length <= 256) { "Expression 1–256 characters ka hona chahiye." }
        val parser = Parser(expression)
        val value = parser.parse()
        require(value.isFinite()) { "Result finite range ke bahar hai." }
        value
    }

    private class Parser(private val input: String) {
        private var index = 0
        private var operations = 0

        fun parse(): Double {
            val value = expression()
            whitespace()
            require(index == input.length) { "Expression mein invalid character ya extra value hai." }
            return value
        }

        private fun expression(): Double {
            var value = term()
            while (true) {
                whitespace()
                when (peek()) {
                    '+' -> { index++; value = checked(value + term()) }
                    '-' -> { index++; value = checked(value - term()) }
                    else -> return value
                }
                countOperation()
            }
        }

        private fun term(): Double {
            var value = factor()
            while (true) {
                whitespace()
                when (peek()) {
                    '*' -> { index++; value = checked(value * factor()) }
                    '/' -> {
                        index++
                        val divisor = factor()
                        require(divisor != 0.0) { "Zero se divide nahi kar sakte." }
                        value = checked(value / divisor)
                    }
                    '%' -> {
                        index++
                        val divisor = factor()
                        require(divisor != 0.0) { "Zero se modulo nahi kar sakte." }
                        value = checked(value % divisor)
                    }
                    else -> return value
                }
                countOperation()
            }
        }

        private fun factor(): Double {
            whitespace()
            if (peek() == '+') { index++; return factor() }
            if (peek() == '-') { index++; return checked(-factor()) }
            if (peek() == '(') {
                index++
                val value = expression()
                whitespace()
                require(peek() == ')') { "Closing bracket ')' missing hai." }
                index++
                return value
            }
            val start = index
            var dots = 0
            while (index < input.length && (input[index].isDigit() || input[index] == '.')) {
                if (input[index] == '.') dots++
                index++
            }
            require(index > start && dots <= 1) { "Valid number expected." }
            return input.substring(start, index).toDoubleOrNull()
                ?.takeIf { it.isFinite() && kotlin.math.abs(it) <= 1.0e150 }
                ?: throw IllegalArgumentException("Number invalid ya bahut bada hai.")
        }

        private fun checked(value: Double): Double {
            require(value.isFinite() && kotlin.math.abs(value) <= 1.0e150) { "Intermediate result bahut bada hai." }
            return value
        }

        private fun countOperation() {
            operations++
            require(operations <= 128) { "Expression bahut complex hai." }
        }

        private fun whitespace() { while (index < input.length && input[index].isWhitespace()) index++ }
        private fun peek(): Char? = input.getOrNull(index)
    }
}
