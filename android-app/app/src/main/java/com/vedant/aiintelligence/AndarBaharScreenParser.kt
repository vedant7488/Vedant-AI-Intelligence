package com.vedant.aiintelligence

/**
 * Andar Bahar rule evaluator.
 * The Joker is a normal rank reference card; suits are ignored.
 * A round ends at the first matching rank dealt to either side.
 * The opening side is an explicit input because providers can use different
 * dealing variants (fixed opening side or Joker-colour-based opening side).
 */
object AndarBaharScreenParser {
    data class ParsedScreen(
        val sideLabels: List<String>,
        val cardTokens: List<String>,
        val notes: List<String>
    )

    data class RoundResult(
        val winnerSide: String,
        val matchingCard: String,
        val cardsDealtBeforeMatch: Int,
        val ruleApplied: String
    )

    fun parse(ocrText: String): Result<ParsedScreen> = runCatching {
        require(ocrText.isNotBlank()) { "No OCR screen text is available. Start screen scan first." }
        val sideRegex = Regex("""\b(ANDAR|BAHAR)\b""", RegexOption.IGNORE_CASE)
        val cardRegex = Regex("""\b(10|[2-9]|A|J|Q|K)\s*(?:OF\s*)?(?:HEARTS?|DIAMONDS?|CLUBS?|SPADES?)?\b""", RegexOption.IGNORE_CASE)
        val sides = sideRegex.findAll(ocrText).map { it.value.uppercase() }.toList()
        val cards = cardRegex.findAll(ocrText).map { it.value.trim().uppercase() }.toList()
        ParsedScreen(
            sideLabels = sides,
            cardTokens = cards,
            notes = listOf(
                "OCR card tokens are candidates only; confirm Joker rank, side assignment and dealing order.",
                "The winning side is the side receiving the FIRST card with the same rank as the Joker; suit is ignored.",
                "Opening-side order varies by table/provider and must be read from the table rules or visible first deal."
            )
        )
    }

    /**
     * Detects only explicitly labelled OCR fields. Generic card-like text is not
     * enough to satisfy the live-analysis gate because it may belong to bets,
     * history, or another panel on the same screen.
     */
    fun explicitlyDetectedInputKeys(ocrText: String): Set<String> {
        if (ocrText.isBlank() || ocrText.length > 20_000) return emptySet()
        val found = linkedSetOf<String>()
        val jokerLine = Regex(
            """(?im)^\s*JOKER(?:\s+CARD)?\s*[:=-]\s*(10|[2-9]|A|J|Q|K)(?:\s+OF\s+(?:HEARTS?|DIAMONDS?|CLUBS?|SPADES?))?\s*$"""
        )
        val firstSideLine = Regex(
            """(?im)^\s*(?:FIRST\s+(?:DEAL(?:ING)?\s+)?SIDE|DEALING\s+FIRST)\s*[:=-]\s*(ANDAR|BAHAR)\s*$"""
        )
        val andarLine = Regex("""(?im)^\s*ANDAR\s+CARDS\s*[:=-]\s*(.+?)\s*$""")
        val baharLine = Regex("""(?im)^\s*BAHAR\s+CARDS\s*[:=-]\s*(.+?)\s*$""")
        if (jokerLine.containsMatchIn(ocrText)) found.add("joker_rank")
        if (firstSideLine.containsMatchIn(ocrText)) found.add("first_dealing_side")
        fun hasOrderedCards(regex: Regex): Boolean {
            val value = regex.find(ocrText)?.groupValues?.getOrNull(1) ?: return false
            val tokens = value.split(Regex("""[,;|]""")).map { it.trim() }.filter { it.isNotEmpty() }
            return tokens.isNotEmpty() && tokens.all { normalizeRank(it) != null }
        }
        if (hasOrderedCards(andarLine)) found.add("ordered_andar_cards")
        if (hasOrderedCards(baharLine)) found.add("ordered_bahar_cards")
        return found
    }


    /**
     * Extracts a provisional round-result candidate only from four explicitly
     * labelled OCR fields. OCR is fallible: callers MUST display this as
     * UNVERIFIED and require owner confirmation before saving/settling it.
     * Duplicate labels, missing fields, malformed cards or an incomplete deal
     * fail closed rather than guessing a winner.
     */
    fun parseExplicitRoundCandidate(ocrText: String): Result<RoundResult?> = runCatching {
        require(ocrText.isNotBlank() && ocrText.length <= 20_000) {
            "OCR text is missing or too long for safe round parsing."
        }
        val jokerPattern = Regex(
            """(?im)^\\s*JOKER(?:\\s+CARD)?\\s*[:=-]\\s*(10|[2-9]|A|J|Q|K)(?:\\s+OF\\s+(?:HEARTS?|DIAMONDS?|CLUBS?|SPADES?))?\\s*$"""
        )
        val firstSidePattern = Regex(
            """(?im)^\\s*(?:FIRST\\s+(?:DEAL(?:ING)?\\s+)?SIDE|DEALING\\s+FIRST)\\s*[:=-]\\s*(ANDAR|BAHAR)\\s*$"""
        )
        val andarPattern = Regex("""(?im)^\\s*ANDAR\\s+CARDS\\s*[:=-]\\s*(.+?)\\s*$""")
        val baharPattern = Regex("""(?im)^\\s*BAHAR\\s+CARDS\\s*[:=-]\\s*(.+?)\\s*$""")
        fun oneValue(pattern: Regex, label: String): String {
            val matches = pattern.findAll(ocrText).toList()
            require(matches.size == 1) { "Expected exactly one clearly labelled $label field." }
            return matches.single().groupValues[1].trim()
        }
        fun cards(value: String, label: String): List<String> {
            val parsed = value.split(Regex("""[,;|]""")).map { it.trim() }.filter { it.isNotEmpty() }
            require(parsed.isNotEmpty() && parsed.all { normalizeRank(it) != null }) {
                "$label cards are incomplete or unclear; use comma-separated card ranks."
            }
            return parsed
        }
        val joker = oneValue(jokerPattern, "Joker")
        val firstSide = oneValue(firstSidePattern, "first dealing side")
        val andarCards = cards(oneValue(andarPattern, "Andar cards"), "Andar")
        val baharCards = cards(oneValue(baharPattern, "Bahar cards"), "Bahar")
        evaluateRound(joker, andarCards, baharCards, firstSide).getOrThrow()
    }

    /**
     * andarCards and baharCards must each be in the order dealt to that side.
     * firstSide must be the side that received the first card after the Joker.
     * Returns null when no matching rank appears in the supplied sequence.
     */
    fun evaluateRound(
        jokerRank: String,
        andarCards: List<String>,
        baharCards: List<String>,
        firstSide: String
    ): Result<RoundResult?> = runCatching {
        val joker = normalizeRank(jokerRank)
            ?: error("Joker rank is unclear; verify the card before analysis.")
        val opening = firstSide.trim().uppercase()
        require(opening == "ANDAR" || opening == "BAHAR") {
            "First dealing side must be confirmed as ANDAR or BAHAR."
        }
        val andar = andarCards.map { normalizeRank(it) ?: error("Unclear Andar card: $it") }
        val bahar = baharCards.map { normalizeRank(it) ?: error("Unclear Bahar card: $it") }
        val maxTurns = andar.size + bahar.size
        for (turn in 0 until maxTurns) {
            val side = if (turn % 2 == 0) opening else if (opening == "ANDAR") "BAHAR" else "ANDAR"
            val sideIndex = turn / 2
            val rank = if (side == "ANDAR") andar.getOrNull(sideIndex) else bahar.getOrNull(sideIndex)
            // A missing expected card breaks the observed deal sequence. Do not
            // skip it and accidentally treat a later card as the next dealt card.
            if (rank == null) return@runCatching null
            if (rank == joker) {
                return@runCatching RoundResult(
                    winnerSide = side,
                    matchingCard = rank,
                    cardsDealtBeforeMatch = turn + 1,
                    ruleApplied = "First matching Joker rank wins; suit ignored."
                )
            }
        }
        null
    }

    private fun normalizeRank(value: String): String? {
        // Extract the rank at the beginning of a card label; ignore its suit.
        val token = Regex("""^\s*(10|[2-9]|ACE|A|JACK|J|QUEEN|Q|KING|K)(?:\b|\s|$)""")
            .find(value.uppercase())?.groupValues?.get(1) ?: return null
        return when (token) {
            "A", "ACE" -> "A"
            "J", "JACK" -> "J"
            "Q", "QUEEN" -> "Q"
            "K", "KING" -> "K"
            else -> token
        }
    }
}
