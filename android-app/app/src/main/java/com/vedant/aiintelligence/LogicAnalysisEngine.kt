package com.vedant.aiintelligence

/** Transparent deterministic logic tools; sequence labels describe history, not future outcomes. */
object LogicAnalysisEngine {
    data class Comparison(val left: Double, val operator: String, val right: Double, val result: Boolean)
    data class SequenceReport(val count: Int, val classification: String, val differences: List<Double>)

    fun compare(left: Double, operator: String, right: Double): Result<Comparison> = runCatching {
        require(left.isFinite() && right.isFinite())
        val result = when (operator) {
            ">" -> left > right
            "<" -> left < right
            ">=" -> left >= right
            "<=" -> left <= right
            "==" -> left == right
            "!=" -> left != right
            else -> throw IllegalArgumentException("Supported operators: >, <, >=, <=, ==, !=")
        }
        Comparison(left, operator, right, result)
    }

    fun boolean(operation: String, first: Boolean, second: Boolean? = null): Result<Boolean> = runCatching {
        when (operation.lowercase()) {
            "not" -> { require(second == null); !first }
            "and" -> { require(second != null); first && second }
            "or" -> { require(second != null); first || second }
            "xor" -> { require(second != null); first xor second }
            "implies" -> { require(second != null); !first || second }
            else -> throw IllegalArgumentException("Supported logic: not, and, or, xor, implies")
        }
    }

    fun analyzeSequence(values: List<Double>): Result<SequenceReport> = runCatching {
        require(values.size >= 2 && values.size <= 1000)
        require(values.all { it.isFinite() })
        val differences = values.zipWithNext { a, b -> b - a }
        val classification = when {
            differences.all { it == 0.0 } -> "CONSTANT"
            differences.all { it > 0.0 } -> "STRICTLY_INCREASING"
            differences.all { it < 0.0 } -> "STRICTLY_DECREASING"
            differences.zipWithNext().all { (a, b) -> a * b < 0.0 } -> "ALTERNATING_DIRECTION"
            else -> "MIXED_OR_NO_SIMPLE_PATTERN"
        }
        SequenceReport(values.size, classification, differences)
    }
}
