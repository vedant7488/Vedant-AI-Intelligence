package com.vedant.aiintelligence

/**
 * Chronological walk-forward evaluation for the A/B transition heuristic.
 *
 * Each round is predicted using only outcomes before that round. The model is
 * compared with a smoothed training-history base-rate baseline. This evaluator
 * reports retrospective evidence only; it never enables a production forecast.
 */
object AndarBaharWalkForwardEvaluator {
    data class Evaluation(
        val evaluatedRounds: Int,
        val minimumTrainingResults: Int,
        val modelBrierScore: Double,
        val baselineBrierScore: Double,
        val modelMeanPredictedAndarPercent: Double,
        val observedAndarPercent: Double,
        val calibrationGapPercentagePoints: Double,
        val modelBeatsBaseline: Boolean,
        val forecastValidated: Boolean,
        val status: String
    )

    /**
     * Uses expanding-window evaluation. A=1 (Andar), B=0 (Bahar).
     * Brier score is the mean squared error of the predicted A probability.
     */
    fun evaluate(rawSequence: String, minimumTrainingResults: Int = 10): Result<Evaluation> = runCatching {
        require(rawSequence.isNotBlank()) { "A/B history is empty." }
        val sequence = rawSequence.filterNot {
            it.isWhitespace() || it == ',' || it == ';' || it == '|'
        }.uppercase(java.util.Locale.ROOT)
        require(sequence.length <= 100_000) { "Maximum history size is 100,000 results." }
        require(sequence.all { it == 'A' || it == 'B' }) {
            "Invalid history. Use A=Andar and B=Bahar only."
        }
        require(minimumTrainingResults >= 2) { "Minimum training history must be at least 2." }
        require(sequence.length > minimumTrainingResults) {
            "History must contain at least one result after the training window."
        }

        var modelSquaredError = 0.0
        var baselineSquaredError = 0.0
        var predictedTotal = 0.0
        var observedTotal = 0.0
        var rounds = 0

        // Maintain prefix counts incrementally: O(n) total work, not O(n^2).
        var andarCount = 0
        for (i in 0 until minimumTrainingResults) {
            if (sequence[i] == 'A') andarCount++
        }
        var outgoingFromA = 0
        var nextAndarFromA = 0
        var outgoingFromB = 0
        var nextAndarFromB = 0
        for (i in 0 until minimumTrainingResults - 1) {
            if (sequence[i] == 'A') {
                outgoingFromA++
                if (sequence[i + 1] == 'A') nextAndarFromA++
            } else {
                outgoingFromB++
                if (sequence[i + 1] == 'A') nextAndarFromB++
            }
        }

        for (targetIndex in minimumTrainingResults until sequence.length) {
            // Every value below is derived only from sequence[0 until targetIndex].
            val latest = sequence[targetIndex - 1]
            val outgoing = if (latest == 'A') outgoingFromA else outgoingFromB
            val nextAndar = if (latest == 'A') nextAndarFromA else nextAndarFromB
            val modelProbability = if (outgoing == 0) {
                0.5
            } else {
                (nextAndar + 1.0) / (outgoing + 2.0)
            }
            val baselineProbability = (andarCount + 1.0) / (targetIndex + 2.0)
            val actual = if (sequence[targetIndex] == 'A') 1.0 else 0.0

            modelSquaredError += (modelProbability - actual) * (modelProbability - actual)
            baselineSquaredError += (baselineProbability - actual) * (baselineProbability - actual)
            predictedTotal += modelProbability
            observedTotal += actual
            rounds++

            // Add the newly observed transition only after scoring this round.
            if (sequence[targetIndex] == 'A') andarCount++
            if (latest == 'A') {
                outgoingFromA++
                if (sequence[targetIndex] == 'A') nextAndarFromA++
            } else {
                outgoingFromB++
                if (sequence[targetIndex] == 'A') nextAndarFromB++
            }
        }

        val modelBrier = modelSquaredError / rounds
        val baselineBrier = baselineSquaredError / rounds
        val meanPredicted = predictedTotal / rounds
        val observedRate = observedTotal / rounds

        Evaluation(
            evaluatedRounds = rounds,
            minimumTrainingResults = minimumTrainingResults,
            modelBrierScore = modelBrier,
            baselineBrierScore = baselineBrier,
            modelMeanPredictedAndarPercent = meanPredicted * 100.0,
            observedAndarPercent = observedRate * 100.0,
            calibrationGapPercentagePoints = kotlin.math.abs(meanPredicted - observedRate) * 100.0,
            modelBeatsBaseline = modelBrier < baselineBrier,
            forecastValidated = false,
            status = "WALK-FORWARD EVALUATION ONLY — not proof of a reliable next-round edge."
        )
    }
}
