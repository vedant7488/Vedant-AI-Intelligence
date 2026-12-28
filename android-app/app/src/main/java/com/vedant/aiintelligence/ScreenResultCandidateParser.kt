package com.vedant.aiintelligence

/**
 * Extracts only explicitly labelled result text from OCR.
 * It never infers a winner from cards, odds, streaks or screen layout.
 */
object ScreenResultCandidateParser {
    data class ParsedResult(val candidates: List<String>, val notes: List<String>)

    private val resultLine = Regex(
        """(?im)^\s*(?:winning\s+side|winning\s+team|winner|match\s+result|round\s+result|result|outcome|won)\s*[:=-]\s*([A-Z][A-Z0-9 _-]{0,35})\s*$"""
    )

    fun parse(ocrText: String): Result<ParsedResult> = runCatching {
        require(ocrText.isNotBlank()) { "No OCR text available. Capture the result screen first." }
        require(ocrText.length <= 20_000) { "OCR text is too long to review safely." }
        val candidates = resultLine.findAll(ocrText)
            .map { it.groupValues[1].trim().trimEnd('.', ':', ';', ',').replace(Regex("\\s+"), " ").uppercase() }
            .filter { it.isNotBlank() && it.length <= 36 }
            .distinct()
            .take(10)
            .toList()
        ParsedResult(
            candidates = candidates,
            notes = listOf(
                "Only explicitly labelled Result/Winner text is extracted.",
                "OCR can misread text. Compare the candidate with the original game page before saving.",
                "No winner is inferred from cards, odds, history or visual patterns."
            )
        )
    }
}
