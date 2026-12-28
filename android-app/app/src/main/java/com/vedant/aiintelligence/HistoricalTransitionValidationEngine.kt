package com.vedant.aiintelligence

import kotlin.math.ln
import kotlin.math.sqrt

/**
 * Chronological out-of-sample transition test.
 * It only emits a named candidate when the owner attests the history and all
 * game/provider/rules/live-input checks pass. Random independent games should
 * normally remain WAIT because transition signals do not beat the baseline.
 */
object HistoricalTransitionValidationEngine {
    data class Result(
        val status: String,
        val candidateOutcome: String?,
        val trainingRows: Int,
        val testedPredictions: Int,
        val correctPredictions: Int,
        val accuracyPercent: Double?,
        val baselineAccuracyPercent: Double?,
        val accuracyLowerBoundPercent: Double?,
        val baselineUpperBoundPercent: Double?,
        val detail: String
    )

    private const val MIN_TRAINING_ROWS = 80
    private const val MIN_TRANSITION_SUPPORT = 12
    private const val MIN_TEST_PREDICTIONS = 30
    private const val MIN_LIFT_PERCENT = 10.0

    fun analyze(
        outcomes: List<String>,
        ownerVerifiedHistory: Boolean,
        verification: GamePredictionResultEngine.Verification
    ): Result {
        val clean = outcomes.map { it.trim().uppercase(java.util.Locale.ROOT) }
        if (!ownerVerifiedHistory || !verification.ready) return waitResult(
            0, 0, "WAIT: owner-verified history and verified game/provider/variant/rules/live inputs are required."
        )
        if (clean.size < MIN_TRAINING_ROWS + MIN_TEST_PREDICTIONS + 1 ||
            clean.any { it.isBlank() || it.length > 40 }) return waitResult(
            0, 0, "WAIT: at least 111 valid, owner-verified sequential outcomes are required for a chronological holdout test."
        )

        val split = (clean.size * 0.70).toInt().coerceAtLeast(MIN_TRAINING_ROWS)
        if (clean.size - split < MIN_TEST_PREDICTIONS) return waitResult(
            split, 0, "WAIT: holdout sample is too small."
        )
        val training = clean.take(split)
        val transitions = training.zipWithNext().groupBy({ it.first }, { it.second })
        val transitionModel = transitions.mapNotNull { (previous, next) ->
            val counts = next.groupingBy { it }.eachCount()
            val winner = counts.maxByOrNull { it.value } ?: return@mapNotNull null
            val support = next.size
            if (support < MIN_TRANSITION_SUPPORT || winner.value.toDouble() / support < 0.65) null
            else previous to winner.key
        }.toMap()
        val baseline = training.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
            ?: return waitResult(split, 0, "WAIT: training history is empty.")

        var tested = 0
        var correct = 0
        var baselineCorrect = 0
        for (index in split until clean.size) {
            val predicted = transitionModel[clean[index - 1]] ?: continue
            tested++
            if (predicted == clean[index]) correct++
            if (baseline == clean[index]) baselineCorrect++
        }
        if (tested < MIN_TEST_PREDICTIONS) return waitResult(
            split, tested, "WAIT: only $tested holdout rows had a sufficiently supported transition; need $MIN_TEST_PREDICTIONS."
        )

        val accuracy = correct * 100.0 / tested
        val baselineAccuracy = baselineCorrect * 100.0 / tested
        val lower = wilson(correct, tested, false) * 100.0
        val baselineUpper = wilson(baselineCorrect, tested, true) * 100.0
        val latestCandidate = transitionModel[clean.last()]
        val passed = latestCandidate != null &&
            accuracy - baselineAccuracy >= MIN_LIFT_PERCENT &&
            lower > baselineUpper
        return if (passed) Result(
            status = "VALIDATED HISTORICAL SIGNAL — CANDIDATE ONLY",
            candidateOutcome = latestCandidate,
            trainingRows = split,
            testedPredictions = tested,
            correctPredictions = correct,
            accuracyPercent = accuracy,
            baselineAccuracyPercent = baselineAccuracy,
            accuracyLowerBoundPercent = lower,
            baselineUpperBoundPercent = baselineUpper,
            detail = "Chronological holdout passed: candidate is $latestCandidate. This is not a guarantee; verify the live round and re-test continuously."
        ) else Result(
            status = "WAIT — NO DEFENSIBLE SIGNAL",
            candidateOutcome = null,
            trainingRows = split,
            testedPredictions = tested,
            correctPredictions = correct,
            accuracyPercent = accuracy,
            baselineAccuracyPercent = baselineAccuracy,
            accuracyLowerBoundPercent = lower,
            baselineUpperBoundPercent = baselineUpper,
            detail = "Signal failed validation or has no supported next transition. Holdout accuracy must beat the baseline by at least 10 points and its Wilson lower bound must exceed the baseline upper bound."
        )
    }

    private fun waitResult(training: Int, tested: Int, detail: String) = Result(
        "WAIT", null, training, tested, 0, null, null, null, null, detail
    )

    /** Wilson score interval, z=1.96. */
    private fun wilson(successes: Int, total: Int, upper: Boolean): Double {
        if (total <= 0) return 0.0
        val z = 1.96
        val p = successes.toDouble() / total
        val z2 = z * z
        val denominator = 1.0 + z2 / total
        val center = (p + z2 / (2.0 * total)) / denominator
        val margin = z * sqrt((p * (1.0 - p) / total) + z2 / (4.0 * total * total)) / denominator
        return (center + (if (upper) margin else -margin)).coerceIn(0.0, 1.0)
    }
}
