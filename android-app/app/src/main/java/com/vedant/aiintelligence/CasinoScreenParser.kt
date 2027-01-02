package com.vedant.aiintelligence

/**
 * Conservative casino-screen recognizer for OCR text from an owner-started screen capture.
 * It identifies visible game clues only; it never infers a winning outcome or places a bet.
 */
object CasinoScreenParser {
    enum class Game(val label: String, val pattern: Regex) {
        ROULETTE("Roulette", Regex("\\b(ROULETTE|EUROPEAN\\s+ROULETTE|AMERICAN\\s+ROULETTE)\\b", RegexOption.IGNORE_CASE)),
        BACCARAT("Baccarat", Regex("\\b(BACCARAT|PLAYER\\s+PAIR|BANKER\\s+PAIR)\\b", RegexOption.IGNORE_CASE)),
        BLACKJACK("Blackjack", Regex("\\b(BLACKJACK|21\\s+GAME|HIT|STAND|DOUBLE\\s+DOWN)\\b", RegexOption.IGNORE_CASE)),
        POKER("Poker", Regex("\\b(POKER|TEXAS\\s+HOLD.?EM|OMAHA|FLOP|TURN|RIVER)\\b", RegexOption.IGNORE_CASE)),
        TEEN_PATTI("Teen Patti", Regex("\\b(TEEN\\s+PATTI|3\\s+PATT[IY]|TRAIL|SEQUENCE)\\b", RegexOption.IGNORE_CASE)),
        DRAGON_TIGER("Dragon Tiger", Regex("\\b(DRAGON\\s*[-/]?\\s*TIGER|DRAGON|TIGER)\\b", RegexOption.IGNORE_CASE)),
        SLOTS("Slots", Regex("\\b(SLOTS?|SPIN|PAYLINES?|JACKPOT|REELS?)\\b", RegexOption.IGNORE_CASE)),
        CRASH("Crash game", Regex("\\b(CRASH|CASH\\s*OUT|MULTIPLIER|AUTO\\s*COLLECT)\\b", RegexOption.IGNORE_CASE)),
        DICE("Dice / Sic Bo", Regex("\\b(SIC\\s*BO|DICE|ROLL\\s+DICE|TRIPLE)\\b", RegexOption.IGNORE_CASE)),
        KENO("Keno", Regex("\\bKENO\\b", RegexOption.IGNORE_CASE)),
        BINGO("Bingo", Regex("\\bBINGO\\b", RegexOption.IGNORE_CASE)),
        PAI_GOW("Pai Gow", Regex("\\bPAI\\s*GOW\\b", RegexOption.IGNORE_CASE)),
        LOTTERY("Lottery / number draw", Regex("\\b(LOTTERY|LOTTO|POWERBALL|MEGA\\s+MILLIONS|PICK\\s*[34]|DAILY\\s+DRAW|NUMBER\\s+DRAW)\\b", RegexOption.IGNORE_CASE)),
        LIVE_CASINO("Live casino", Regex("\\b(LIVE\\s+CASINO|LIVE\\s+DEALER|LIVE\\s+TABLE\\s+GAMES?)\\b", RegexOption.IGNORE_CASE)),
        LIVE_GAME_SHOW("Live game show", Regex("\\b(CRAZY\\s+TIME|MONOPOLY\\s+LIVE|DEAL\\s+OR\\s+NO\\s+DEAL|DREAM\\s+CATCHER|MEGA\\s+BALL|WHEEL\\s+OF\\s+FORTUNE)\\b", RegexOption.IGNORE_CASE)),
        ANDAR_BAHAR("Andar Bahar", Regex("\\bANDAR\\s*[-/]?\\s*BAHAR\\b", RegexOption.IGNORE_CASE))
    }

    data class ParsedScreen(
        val gameCandidates: List<String>,
        val decimalOddsCandidates: List<Double>,
        val notes: List<String>
    )

    fun parse(ocrText: String): Result<ParsedScreen> = runCatching {
        require(ocrText.isNotBlank()) { "No OCR text available. Start the manual screen scan first." }
        require(ocrText.length <= 20_000) { "OCR text is too long to review safely." }
        val games = Game.values().filter { it.pattern.containsMatchIn(ocrText) }.map { it.label }
        val odds = Regex("""(?<![\w.])([1-9]\d{0,2}\.\d{1,3})(?![\w.])""")
            .findAll(ocrText)
            .mapNotNull { it.groupValues[1].toDoubleOrNull() }
            .filter { it.isFinite() && it > 1.0 && it <= 1000.0 }
            .distinct().take(20).toList()
        ParsedScreen(
            gameCandidates = games,
            decimalOddsCandidates = odds,
            notes = listOf(
                "Game names and odds are OCR candidates only; confirm them on the original app screen.",
                "A detected casino game name does not reveal the current or next winning outcome.",
                "For independent RNG games, historical streaks cannot establish a predictive edge. No automatic betting."
            )
        )
    }
}
