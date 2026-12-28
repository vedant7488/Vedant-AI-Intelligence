package com.vedant.aiintelligence

/**
 * Transparent, offline, rule-based inspection of OCR text.
 * This is not a predictive model and never recommends a trade or bet.
 */
object OfflineScreenAnalysisEngine {
    data class Report(
        val category: String,
        val wordCount: Int,
        val numericValues: List<String>,
        val findings: List<String>,
        val caution: String
    )

    private val marketTerms = listOf(
        "stock", "share", "nifty", "sensex", "banknifty", "price", "volume",
        "market", "trading", "buy", "sell", "portfolio", "candlestick", "equity"
    )
    private val gameTerms = listOf(
        "bet", "betting", "odds", "wager", "casino", "aviator", "crash game",
        "roulette", "blackjack", "over", "under", "stake", "payout"
    )
    private val numberPattern = Regex("""(?<![A-Za-z])(?:₹|\$)?\d[\d,]*(?:\.\d+)?%?""")

    fun analyze(rawText: String): Result<Report> = runCatching {
        val clean = rawText.replace(Regex("\\s+"), " ").trim()
        require(clean.isNotBlank()) { "पहले स्क्रीन स्कैन करके टेक्स्ट प्राप्त करें।" }
        val lower = clean.lowercase()
        val marketHits = marketTerms.filter { lower.contains(it) }
        val gameHits = gameTerms.filter { lower.contains(it) }
        val category = when {
            marketHits.size > gameHits.size && marketHits.isNotEmpty() -> "Market / Trading-related text"
            gameHits.size > marketHits.size && gameHits.isNotEmpty() -> "Betting / Game-related text"
            marketHits.isNotEmpty() && gameHits.isNotEmpty() -> "Mixed financial / game-related text"
            else -> "General information"
        }
        val numbers = numberPattern.findAll(clean).map { it.value }.distinct().take(30).toList()
        val findings = mutableListOf<String>()
        findings += "OCR text length: ${clean.length} characters"
        findings += "Approximate word count: ${clean.split(Regex("\\s+")).size}"
        if (marketHits.isNotEmpty()) findings += "Market keywords found: ${marketHits.joinToString(", ")}"
        if (gameHits.isNotEmpty()) findings += "Game/betting keywords found: ${gameHits.joinToString(", ")}"
        findings += if (numbers.isEmpty()) "No clear numeric values detected." else "Numeric values detected: ${numbers.joinToString(", ")}"
        Report(
            category = category,
            wordCount = clean.split(Regex("\\s+")).size,
            numericValues = numbers,
            findings = findings,
            caution = "यह केवल OCR text पर आधारित offline keyword/number inspection है। यह live price verification, probability calculation, financial advice या जीत/मुनाफे की prediction नहीं करता।"
        )
    }
}
