package com.vedant.aiintelligence

/**
 * Conservative extraction of visible match names and decimal-odds candidates.
 * OCR output is untrusted: values must be checked and corrected by the owner.
 */
object BettingScreenParser {
    data class ParsedScreen(
        val matchCandidates: List<String>,
        val decimalOddsCandidates: List<Double>,
        val notes: List<String>
    )

    fun parse(ocrText: String): Result<ParsedScreen> = runCatching {
        require(ocrText.isNotBlank()) { "No OCR text available. Start the manual screen scan first." }
        require(ocrText.length <= 20_000) { "OCR text is too long to review safely." }
        val matchRegex = Regex("""(?i)([A-Z][A-Z0-9 .&'_-]{1,35}?)\s+(?:VS?\.?|VERSUS)\s+([A-Z][A-Z0-9 .&'_-]{1,35})""")
        val matches = matchRegex.findAll(ocrText)
            .map { "${it.groupValues[1].trim()} vs ${it.groupValues[2].trim()}" }
            .distinct().take(5).toList()
        val oddsRegex = Regex("""(?<![\w.])([1-9]\d{0,2}\.\d{1,3})(?![\w.])""")
        val odds = oddsRegex.findAll(ocrText)
            .mapNotNull { it.groupValues[1].toDoubleOrNull() }
            .filter { it > 1.0 && it <= 1000.0 }
            .distinct().take(12).toList()
        ParsedScreen(
            matchCandidates = matches,
            decimalOddsCandidates = odds,
            notes = listOf(
                "OCR candidates are not verified facts. Check team names and every decimal odd against Chrome.",
                "Odds may belong to different markets or selections; do not assume their order identifies a team.",
                "No bet is placed. No winning outcome is predicted from screen text."
            )
        )
    }
}
