package com.vedant.aiintelligence

/**
 * Adapter for owner-entered Andar-Bahar history.
 * It deliberately returns historical estimates and retrospective metrics only;
 * it never marks a next-round forecast as validated.
 */
object AndarBaharHistoryAnalysis {
    data class Report(
        val sequence: String,
        val sequenceAnalysis: AndarBaharSequenceEngine.Analysis,
        val walkForwardEvaluation: AndarBaharWalkForwardEvaluator.Evaluation?
    )

    /** Strictly parses owner-attested history; one unknown token invalidates the full sequence. */
    fun parseOwnerVerifiedHistory(raw: String): List<String>? {
        if (raw.isBlank() || raw.length > 20_000) return null
        val tokens = raw.split(Regex("[,;|\\\\s]+"))
            .map { it.trim().uppercase(java.util.Locale.ROOT) }
            .filter { it.isNotBlank() }
        return tokens.takeIf { it.isNotEmpty() && it.all { value -> value == "ANDAR" || value == "BAHAR" } }
    }

    fun analyze(outcomesOldestFirst: List<String>): Result<Report> = runCatching {
        require(outcomesOldestFirst.size >= 2) {
            "At least 2 owner-entered Andar-Bahar outcomes are required."
        }
        val sequence = outcomesOldestFirst.joinToString("") { raw ->
            when (raw.trim().uppercase(java.util.Locale.ROOT)) {
                "A", "ANDAR" -> "A"
                "B", "BAHAR" -> "B"
                else -> error("Unknown Andar-Bahar outcome: $raw. Use ANDAR/A or BAHAR/B.")
            }
        }
        val analysis = AndarBaharSequenceEngine.analyze(sequence).getOrThrow()
        val evaluation = if (sequence.length > 10) {
            AndarBaharWalkForwardEvaluator.evaluate(sequence, minimumTrainingResults = 10).getOrThrow()
        } else null
        Report(sequence, analysis, evaluation)
    }
}
