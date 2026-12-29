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
     * Parse manually entered, owner-attested history without silently dropping
     * unknown labels. A single invalid token invalidates the whole sequence.
     */
    fun parseOwnerVerifiedHistory(raw: String): List<String>? {
        if (raw.isBlank() || raw.length > 20_000) return null
        val tokens = raw.split(Regex("[,;\\s]+"))
            .map { it.trim().uppercase(java.util.Locale.ROOT) }
            .filter { it.isNotBlank() }
        return tokens.takeIf { it.isNotEmpty() && it.all { outcome -> outcome == "ANDAR" || outcome == "BAHAR" } }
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
     * Derive a winner only from four explicitly labelled, ordered OCR fields.
     * Unlabelled card-like text is never treated as a result.
     */
    fun parseExplicitRoundResult(ocrText: String): String? {
        if (ocrText.isBlank() || ocrText.length > 20_000) return null
        val joker = Regex("(?im)^\\s*JOKER(?:\\s+CARD)?\\s*[:=-]\\s*(10|[2-9]|A|J|Q|K)(?:\\s+OF\\s+(?:HEARTS?|DIAMONDS?|CLUBS?|SPADES?))?\\s*$")
            .find(ocrText)?.groupValues?.get(1) ?: return null
        val firstSide = Regex("(?im)^\\s*(?:FIRST\\s+(?:DEAL(?:ING)?\\s+)?SIDE|DEALING\\s+FIRST)\\s*[:=-]\\s*(ANDAR|BAHAR)\\s*$")
            .find(ocrText)?.groupValues?.get(1) ?: return null
        fun readCards(label: String): List<String>? {
            val raw = Regex("(?im)^\\s*" + label + "\\s+CARDS\\s*[:=-]\\s*(.+?)\\s*$")
                .find(ocrText)?.groupValues?.get(1) ?: return null
            val cards = raw.split(Regex("[,;|]")).map { it.trim() }
            return cards.takeIf { it.isNotEmpty() && it.all { card -> normalizeRank(card) != null } }
        }
        val andar = readCards("ANDAR") ?: return null
        val bahar = readCards("BAHAR") ?: return null
        return evaluateRound(joker, andar, bahar, firstSide).getOrNull()?.winnerSide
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
