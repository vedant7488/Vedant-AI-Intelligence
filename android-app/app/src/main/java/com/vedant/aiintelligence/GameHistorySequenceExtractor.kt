package com.vedant.aiintelligence

/**
 * Reads only explicitly labelled visible result-history rows.
 * It never treats arbitrary letters/numbers elsewhere on screen as game outcomes.
 * Extracted items remain OCR_UNVERIFIED until separately checked by the owner.
 */
object GameHistorySequenceExtractor {
    data class Extracted(val game: String, val outcomes: List<String>, val evidenceLabel: String)

    private val historyHeader = Regex(
        """(?i)\b(?:RESULT\s+)?(?:HISTORY|LAST\s+RESULTS|RECENT\s+RESULTS|PREVIOUS\s+RESULTS)\b\s*[:：\-]?"""
    )

    fun extract(ocrText: String, game: String): Extracted? {
        if (ocrText.isBlank()) return null
        val canonical = game.trim().uppercase()
        val rule = when (canonical) {
            "ANDAR BAHAR" -> mapOf("ANDAR" to "ANDAR", "BAHAR" to "BAHAR", "A" to "ANDAR", "B" to "BAHAR")
            "BACCARAT" -> mapOf("PLAYER" to "PLAYER", "BANKER" to "BANKER", "TIE" to "TIE", "P" to "PLAYER", "B" to "BANKER", "T" to "TIE")
            "DRAGON TIGER" -> mapOf("DRAGON" to "DRAGON", "TIGER" to "TIGER", "TIE" to "TIE" , "D" to "DRAGON")
            "TEEN PATTI" -> mapOf("PLAYER" to "PLAYER", "DEALER" to "DEALER", "P" to "PLAYER", "D" to "DEALER")
            "BLACKJACK" -> mapOf("PLAYER" to "PLAYER", "DEALER" to "DEALER")
            "ROULETTE" -> emptyMap()
            else -> return null
        }
        val outcomes = mutableListOf<String>()
        var foundLabel: String? = null
        val lines = ocrText.lines()
        for (index in lines.indices) {
            val line = lines[index]
            val header = historyHeader.find(line) ?: continue
            foundLabel = header.value.trim()
            val inlineTail = line.substring(header.range.last + 1).trim()
            // Many game screens render the HISTORY heading and result chips on
            // separate rows. Read only the immediately following OCR row when
            // the heading has no inline values; never scan the rest of the screen.
            val tail = inlineTail.ifBlank { lines.getOrNull(index + 1).orEmpty() }
            if (canonical == "ROULETTE") {
                Regex("""(?<!\d)(?:[0-9]|[12]\d|3[0-6])(?!\d)""").findAll(tail)
                    .forEach { outcomes += "NUMBER ${it.value}" }
            } else {
                val tokens = Regex("""[A-Za-z]+""").findAll(tail.uppercase()).map { it.value }
                tokens.forEach { token -> rule[token]?.let { outcomes += it } }
            }
        }

        if (outcomes.isEmpty() || foundLabel == null) return null
        return Extracted(canonical, outcomes.takeLast(300), foundLabel)
    }
}
