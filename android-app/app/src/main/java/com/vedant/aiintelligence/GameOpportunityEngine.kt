package com.vedant.aiintelligence

import kotlin.math.sqrt

/**
 * Offline, data-driven game analysis.
 * This engine describes historical frequencies and risk; it never claims to predict RNG outcomes.
 */
object GameOpportunityEngine {
    data class GameRecord(
        val outcome: String,
        val decimalOdds: Double? = null
    )

    data class Report(
        val sampleSize: Int,
        val outcomeCounts: Map<String, Int>,
        val historicalFrequenciesPercent: Map<String, Double>,
        val longestCurrentStreak: Int,
        val observedOutcomeVolatility: Double,
        val impliedProbabilityPercent: Double?,
        val bookmakerMarginPercent: Double?,
        val assessment: String,
        val limitations: String
    )

    fun analyze(records: List<GameRecord>): Result<Report> = runCatching {
        require(records.size >= 2) { "At least 2 historical outcomes are required." }
        require(records.size <= 100_000) { "A maximum of 100,000 historical outcomes can be analyzed at once." }
        val clean = records.map {
            val outcome = it.outcome.trim()
            require(outcome.isNotEmpty()) { "An outcome cannot be blank." }
            require(outcome.length <= 80) { "Outcome labels must be 80 characters or fewer." }
            require(it.decimalOdds == null || (it.decimalOdds.isFinite() && it.decimalOdds > 1.0 && it.decimalOdds <= 1.0e150)) {
                "Decimal odds must be finite, greater than 1.0 and no larger than 1e150."
            }
            it.copy(outcome = outcome)
        }
        val counts = clean.groupingBy { it.outcome }.eachCount().toSortedMap()
        val total = clean.size.toDouble()
        val frequencies = counts.mapValues { (_, count) -> count * 100.0 / total }
        val last = clean.last().outcome
        val streak = clean.asReversed().takeWhile { it.outcome == last }.size

        val numeric = clean.mapNotNull { it.outcome.toDoubleOrNull() }
        require(numeric.all { it.isFinite() && kotlin.math.abs(it) <= 1.0e150 }) {
            "Numeric outcomes must be finite and no larger than 1e150 in absolute value."
        }
        val volatility = if (numeric.size >= 2) {
            val mean = numeric.average()
            val variance = numeric.sumOf { value ->
                val delta = value - mean
                delta * delta
            } / numeric.size
            require(variance.isFinite()) { "Outcome values are too large to calculate volatility safely." }
            sqrt(variance)
        } else 0.0

        val odds = clean.mapNotNull { it.decimalOdds }
        val implied = if (odds.isNotEmpty()) odds.map { 1.0 / it }.average() * 100.0 else null
        val margin = if (odds.size >= 2) odds.sumOf { 1.0 / it } * 100.0 - 100.0 else null
        val assessment = when {
            counts.size == 1 -> "Only one outcome appears in this sample; no reliable comparison is possible."
            numeric.size < 2 -> "Historical outcome frequencies calculated. More verified records are needed for a meaningful comparison."
            else -> "Historical frequencies and numeric variation calculated. A frequent past outcome is not evidence that it is more likely next."
        }
        Report(
            sampleSize = clean.size,
            outcomeCounts = counts,
            historicalFrequenciesPercent = frequencies,
            longestCurrentStreak = streak,
            observedOutcomeVolatility = volatility,
            impliedProbabilityPercent = implied,
            bookmakerMarginPercent = margin,
            assessment = assessment,
            limitations = "Past results do not predict independent random events. Odds and records must be current and verified. This is analysis, not a betting instruction."
        )
    }
}
