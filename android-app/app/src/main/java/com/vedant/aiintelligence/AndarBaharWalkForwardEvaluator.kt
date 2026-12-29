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

        for (targetIndex in minimumTrainingResults until sequence.length) {
            // Strictly use the prefix: targetIndex is not included in training.
            val training = sequence.substring(0, targetIndex)
            val latest = training.last()
            var outgoing = 0
            var nextAndar = 0
            for (i in 0 until training.lastIndex) {
                if (training[i] == latest) {
                    outgoing++
                    if (training[i + 1] == 'A') nextAndar++
                }
            }

            val modelProbability = if (outgoing == 0) {
                0.5
            } else {
                (nextAndar + 1.0) / (outgoing + 2.0)
            }
            val andarCount = training.count { it == 'A' }
            val baselineProbability = (andarCount + 1.0) / (training.length + 2.0)
            val actual = if (sequence[targetIndex] == 'A') 1.0 else 0.0

            modelSquaredError += (modelProbability - actual) * (modelProbability - actual)
            baselineSquaredError += (baselineProbability - actual) * (baselineProbability - actual)
            predictedTotal += modelProbability
            observedTotal += actual
            rounds++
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
