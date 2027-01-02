package com.vedant.aiintelligence

/**
 * Conservative visible-screen classifier for supported casino games, sports,
 * lottery/draw games and common crash games.
 *
 * It identifies only a uniquely signalled game family. OCR text is untrusted:
 * resultCandidate remains null unless an existing game-specific explicit-result
 * rule can safely read it. Unknown or mixed lobby screens are not guessed.
 */
object GameRoundScreenParser {
    data class Snapshot(
        val game: String,
        val resultCandidate: String?,
        val nextRoundDetected: Boolean,
        val nextRoundEvidence: String?
    )

    private data class GameRule(val label: String, val pattern: Regex)

    private val games = listOf(
        GameRule("ANDAR BAHAR", Regex("""\bANDAR\s*[-/]?\s*BAHAR\b|\bANDARBAHAR\b""", RegexOption.IGNORE_CASE)),
        GameRule("ROULETTE", Regex("""\b(?:EUROPEAN|AMERICAN)?\s*ROULETTE\b""", RegexOption.IGNORE_CASE)),
        GameRule("BACCARAT", Regex("""\bBACCARAT\b""", RegexOption.IGNORE_CASE)),
        GameRule("DRAGON TIGER", Regex("""\bDRAGON\s*(?:[-/]|VS\.?\s*)?\s*TIGER\b""", RegexOption.IGNORE_CASE)),
        GameRule("TEEN PATTI", Regex("""\bTEEN\s*[-/]?\s*PATTI\b|\b3\s*[-/]?\s*PATTI\b""", RegexOption.IGNORE_CASE)),
        GameRule("BLACKJACK", Regex("""\bBLACK\s*JACK\b|\bTWENTY\s*ONE\b|\b21\s+BLACKJACK\b""", RegexOption.IGNORE_CASE)),

        // Sports are classified only when a sport name appears with match/live evidence.
        GameRule("CRICKET", Regex("""\bCRICKET\b(?=[\s\S]{0,180}\b(?:LIVE|MATCH|SCORE|OVERS?|INNINGS?|WICKETS?|RUN RATE|VS\.?|ODDS)\b)|\b(?:LIVE|MATCH)\s+CRICKET\b""", RegexOption.IGNORE_CASE)),
        GameRule("FOOTBALL", Regex("""\b(?:FOOTBALL|SOCCER)\b(?=[\s\S]{0,180}\b(?:LIVE|MATCH|SCORE|VS\.?|POSSESSION|GOALS?|ODDS|1X2)\b)|\b(?:LIVE|MATCH)\s+(?:FOOTBALL|SOCCER)\b""", RegexOption.IGNORE_CASE)),
        GameRule("TENNIS", Regex("""\bTENNIS\b(?=[\s\S]{0,180}\b(?:LIVE|MATCH|SETS?|SERVE|GAMES?|VS\.?|ODDS)\b)|\b(?:LIVE|MATCH)\s+TENNIS\b""", RegexOption.IGNORE_CASE)),
        GameRule("BASKETBALL", Regex("""\bBASKETBALL\b(?=[\s\S]{0,180}\b(?:LIVE|MATCH|SCORE|QUARTERS?|VS\.?|ODDS)\b)|\b(?:LIVE|MATCH)\s+BASKETBALL\b""", RegexOption.IGNORE_CASE)),
        GameRule("BADMINTON", Regex("""\bBADMINTON\b(?=[\s\S]{0,180}\b(?:LIVE|MATCH|SETS?|GAMES?|VS\.?|ODDS)\b)|\b(?:LIVE|MATCH)\s+BADMINTON\b""", RegexOption.IGNORE_CASE)),
        GameRule("VOLLEYBALL", Regex("""\bVOLLEYBALL\b(?=[\s\S]{0,180}\b(?:LIVE|MATCH|SETS?|SCORE|VS\.?|ODDS)\b)|\b(?:LIVE|MATCH)\s+VOLLEYBALL\b""", RegexOption.IGNORE_CASE)),
        GameRule("TABLE TENNIS", Regex("""\bTABLE\s+TENNIS\b(?=[\s\S]{0,180}\b(?:LIVE|MATCH|SETS?|GAMES?|VS\.?|ODDS)\b)|\b(?:LIVE|MATCH)\s+TABLE\s+TENNIS\b""", RegexOption.IGNORE_CASE)),
        GameRule("RUGBY", Regex("""\bRUGBY\b(?=[\s\S]{0,180}\b(?:LIVE|MATCH|SCORE|VS\.?|ODDS)\b)|\b(?:LIVE|MATCH)\s+RUGBY\b""", RegexOption.IGNORE_CASE)),
        GameRule("BASEBALL", Regex("""\bBASEBALL\b(?=[\s\S]{0,180}\b(?:LIVE|MATCH|SCORE|INNINGS?|VS\.?|ODDS)\b)|\b(?:LIVE|MATCH)\s+BASEBALL\b""", RegexOption.IGNORE_CASE)),
        GameRule("ICE HOCKEY", Regex("""\bICE\s+HOCKEY\b(?=[\s\S]{0,180}\b(?:LIVE|MATCH|SCORE|PERIODS?|VS\.?|ODDS)\b)|\b(?:LIVE|MATCH)\s+ICE\s+HOCKEY\b""", RegexOption.IGNORE_CASE)),
        GameRule("ESPORTS", Regex("""\bESPORTS?\b(?=[\s\S]{0,180}\b(?:LIVE|MATCH|MAP|ROUND|VS\.?|ODDS)\b)|\b(?:LIVE|MATCH)\s+ESPORTS?\b""", RegexOption.IGNORE_CASE)),

        // Draw/number games are kept distinct from casino and sports histories.
        GameRule("LOTTERY / DRAW", Regex("""\b(?:LOTTERY|LOTTO|POWERBALL|MEGA MILLIONS|DAILY DRAW|NUMBER DRAW)\b""", RegexOption.IGNORE_CASE)),
        GameRule("KENO", Regex("""\bKENO\b""", RegexOption.IGNORE_CASE)),
        GameRule("BINGO", Regex("""\bBINGO\b""", RegexOption.IGNORE_CASE)),
        GameRule("CRASH GAME", Regex("""\b(?:AVIATOR|CRASH GAME|CRASH)\b(?=[\s\S]{0,120}\b(?:MULTIPLIER|ROUND|BET|CASH OUT|CASHOUT|LIVE)\b)|\bAVIATOR\b""", RegexOption.IGNORE_CASE)),
        GameRule("SLOTS", Regex("""\b(?:SLOT GAME|SLOTS)\b""", RegexOption.IGNORE_CASE))
    )

    fun parse(text: String): Snapshot? {
        if (text.isBlank()) return null
        val normalized = text.uppercase()
        val matches = games.filter { it.pattern.containsMatchIn(normalized) }
        // Require one unique game family. A multi-game lobby or ambiguous OCR
        // must not be assigned to the wrong game's saved history.
        if (matches.size != 1) return null
        val game = matches.single().label
        val result = when (game) {
            // Andar Bahar winner must come from the first Joker-rank card dealt to either side,
            // never from a generic WINNER label or player/person name.
            // Accept only an explicitly labelled Andar/Bahar actual winner.
            "ANDAR BAHAR" -> {
                // A generic WINNER label is not authoritative for Andar/Bahar:
                // OCR may attach it to a player/person panel. Reject this screen
                // as an actual result rather than interpreting the side name.
                val genericWinnerLabel = Regex("""\bWINNER\s*[:\-]""").containsMatchIn(normalized)
                if (genericWinnerLabel) null
                else explicitWinner(normalized, listOf("ANDAR", "BAHAR"), allowGenericWinner = false)
                    ?: explicitAndarBaharResult(normalized)
            }
            "BACCARAT" -> explicitWinner(normalized, listOf("PLAYER", "BANKER", "TIE"))
            "DRAGON TIGER" -> explicitWinner(normalized, listOf("DRAGON", "TIGER", "TIE"))
            "TEEN PATTI" -> explicitWinner(normalized, listOf("PLAYER", "DEALER"))
            "BLACKJACK" -> explicitWinner(normalized, listOf("PLAYER", "DEALER"))
            "ROULETTE" -> rouletteResult(normalized)
            // Sports and draw-game result formats vary by provider. Do not
            // guess team names, scores, lottery numbers or winners from OCR.
            else -> null
        }
        val roundEvidence = Regex(
            """\b(PLACE YOUR BETS|BETTING OPEN|NEW ROUND|NEXT ROUND|ROUND\s*#?\s*\d+|BETS OPEN|IN PLAY|LIVE NOW)\b"""
        ).find(normalized)?.value
        return Snapshot(game, result, roundEvidence != null, roundEvidence)
    }

    /**
     * Derive an Andar/Bahar round result only from four explicitly labelled,
     * ordered OCR fields. This is a deterministic rules calculation, not a
     * forecast. Missing or malformed deal data remains unresolved.
     */
    private fun explicitAndarBaharResult(text: String): String? {
        fun field(pattern: Regex): String? =
            pattern.find(text)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }

        val joker = field(Regex(
            """(?im)^\s*JOKER(?:\s+CARD)?\s*[:=-]\s*(10|[2-9]|ACE|A|JACK|J|QUEEN|Q|KING|K)(?:\s+OF\s+(?:HEARTS?|DIAMONDS?|CLUBS?|SPADES?))?\s*$"""
        )) ?: return null
        val firstSide = field(Regex(
            """(?im)^\s*(?:FIRST\s+(?:DEAL(?:ING)?\s+)?SIDE|DEALING\s+FIRST)\s*[:=-]\s*(ANDAR|BAHAR)\s*$"""
        )) ?: return null
        fun cards(label: String): List<String>? {
            val value = field(Regex("""(?im)^\s*${label}\s+CARDS\s*[:=-]\s*(.+?)\s*$""")) ?: return null
            val tokens = value.split(Regex("""[,;|]""")).map { it.trim() }
            if (tokens.isEmpty() || tokens.any {
                !Regex("""^\\s*(?:10|[2-9]|ACE|A|JACK|J|QUEEN|Q|KING|K)(?:\\b|\\s|$)""")
                    .containsMatchIn(it.uppercase(java.util.Locale.ROOT))
            }) return null
            return tokens
        }
        val andar = cards("ANDAR") ?: return null
        val bahar = cards("BAHAR") ?: return null
        return AndarBaharScreenParser.evaluateRound(joker, andar, bahar, firstSide)
            .getOrNull()?.winnerSide
    }

    private fun explicitWinner(
        text: String,
        outcomes: List<String>,
        allowGenericWinner: Boolean = true
    ): String? {
        // A generic WINNER label is not accepted as an Andar/Bahar result,
        // but it still invalidates a conflicting explicit RESULT label.
        val allLabelled = outcomes.filter { outcome ->
            val escaped = Regex.escape(outcome)
            Regex("""\b(?:WINNER|WON BY|RESULT|ROUND RESULT|WINNING SIDE)\s*[:\-]?\s*$escaped\b""")
                .containsMatchIn(text)
        }
        if (allLabelled.distinct().size > 1) return null

        val acceptedLabels = if (allowGenericWinner) {
            "WINNER|WON BY|RESULT|ROUND RESULT|WINNING SIDE"
        } else {
            "WON BY|RESULT|ROUND RESULT|WINNING SIDE"
        }
        val accepted = outcomes.filter { outcome ->
            val escaped = Regex.escape(outcome)
            val patterns = listOf(
                Regex("""\b(?:$acceptedLabels)\s*[:\-]?\s*$escaped\b"""),
                Regex("""\b$escaped\s+(?:WINS|WINNER|SIDE\s+WINS|SIDE\s+WON)\b"""),
                Regex("""\b(?:SIDE\s+WON|WON)\s+BY\s+$escaped\b""")
            )
            patterns.any { it.containsMatchIn(text) }
        }
        return accepted.singleOrNull()
    }

    private fun rouletteResult(text: String): String? {
        val match = Regex(
            """\b(?:WINNING NUMBER|LAST NUMBER|RESULT)\s*[:#\-]?\s*(36|3[0-5]|[12]?[0-9])\b"""
        ).find(text) ?: return null
        return "NUMBER ${match.groupValues[1]}"
    }
}
