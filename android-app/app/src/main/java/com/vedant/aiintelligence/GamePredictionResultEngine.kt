package com.vedant.aiintelligence

/**
 * Shared display/settlement contract for every game-specific prediction module.
 * This class formats a supplied forecast; it does not invent winners or probabilities.
 * A forecast is shown only when game context, rules and live inputs are verified.
 */
object GamePredictionResultEngine {
    data class Verification(
        val gameIdentified: Boolean,
        val providerAndVariantVerified: Boolean,
        val rulesOwnerConfirmed: Boolean,
        val liveInputsVerified: Boolean
    ) {
        val ready: Boolean
            get() = gameIdentified && providerAndVariantVerified &&
                rulesOwnerConfirmed && liveInputsVerified
    }

    data class ResultDisplay(
        val headline: String,
        val outcome: String?,
        val status: String,
        val detail: String
    )

    fun display(predictedOutcome: String?, verification: Verification): ResultDisplay {
        val outcome = predictedOutcome?.trim()?.replace(Regex("\\s+"), " ")
        if (!verification.ready || outcome.isNullOrBlank()) {
            return ResultDisplay(
                headline = "NEXT GAME PICK",
                outcome = null,
                status = "WAIT",
                detail = "Game, provider/variant, owner-confirmed rules and live inputs must be verified. No winner is being guessed."
            )
        }
        require(outcome.length <= 80) { "Winner label must be 80 characters or fewer." }
        return ResultDisplay(
            headline = "PREDICTION RESULT",
            outcome = outcome.uppercase(java.util.Locale.ROOT),
            status = "PICK READY",
            detail = "Game-specific outcome label. Verify against the actual result after the round."
        )
    }

    /**
     * Validates that a forecast is eligible for display and then compares it with
     * the settled result. A blocked forecast can never be reported as a WIN/LOSS.
     */
    fun verifiedSettlement(
        predictedOutcome: String?,
        actualOutcome: String?,
        verification: Verification
    ): String {
        if (!verification.ready || predictedOutcome.isNullOrBlank() || actualOutcome.isNullOrBlank()) {
            return "PENDING"
        }
        return settle(predictedOutcome, actualOutcome)
    }

    /** Exact normalized outcome match; unresolved or blank actual results remain pending. */
    fun settle(predictedOutcome: String?, actualOutcome: String?): String {
        val predicted = normalize(predictedOutcome)
        val actual = normalize(actualOutcome)
        if (predicted.isBlank() || actual.isBlank()) return "PENDING"
        return if (predicted == actual) "MATCH: $actual" else "MISMATCH: $actual"
    }

    private fun normalize(value: String?): String =
        value?.trim()?.replace(Regex("\\s+"), " ")?.uppercase(java.util.Locale.ROOT).orEmpty()
}
