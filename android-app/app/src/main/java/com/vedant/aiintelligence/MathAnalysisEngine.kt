package com.vedant.aiintelligence

import kotlin.math.sqrt

/**
 * Offline descriptive statistics for numbers explicitly entered by the owner.
 * This module does not make trading or betting predictions.
 */
object MathAnalysisEngine {
    data class Summary(
        val count: Int,
        val sum: Double,
        val mean: Double,
        val median: Double,
        val minimum: Double,
        val maximum: Double,
        val range: Double,
        val populationStdDev: Double
    )

    fun analyze(raw: String): Result<Summary> = runCatching {
        val tokens = raw.trim().split(Regex("[,;\\s]+")).filter { it.isNotBlank() }
        require(tokens.isNotEmpty()) { "कम से कम एक संख्या लिखें।" }
        val values = tokens.map { token ->
            token.toDoubleOrNull()?.takeIf { it.isFinite() }
                ?: throw IllegalArgumentException("गलत संख्या: $token")
        }
        // Keep intermediate squares and totals inside a safe finite range.
        require(values.all { kotlin.math.abs(it) <= 1.0e150 }) {
            "Number bahut bada hai. कृपया 1e150 से छोटी संख्या enter करें।"
        }
        val sorted = values.sorted()
        val sum = values.sum()
        require(sum.isFinite()) { "Numbers ka total bahut bada hai; smaller values enter karein." }
        val mean = sum / values.size
        val median = if (sorted.size % 2 == 1) {
            sorted[sorted.size / 2]
        } else {
            // Halving before addition avoids overflow for two large same-sign values.
            sorted[sorted.size / 2 - 1] / 2.0 + sorted[sorted.size / 2] / 2.0
        }
        val variance = values.sumOf { (it - mean) * (it - mean) } / values.size
        require(variance.isFinite()) { "Standard deviation calculate nahi ho saka; smaller values enter karein." }
        val range = sorted.last() - sorted.first()
        require(range.isFinite()) { "Input range bahut bada hai; smaller values enter karein." }
        Summary(
            count = values.size,
            sum = sum,
            mean = mean,
            median = median,
            minimum = sorted.first(),
            maximum = sorted.last(),
            range = range,
            populationStdDev = sqrt(variance)
        )
    }
}
