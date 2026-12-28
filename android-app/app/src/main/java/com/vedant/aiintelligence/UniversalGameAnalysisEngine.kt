package com.vedant.aiintelligence

/** Offline cross-game history insight; never forecasts independent RNG outcomes or places bets. */
object UniversalGameAnalysisEngine {
    enum class Category(val displayName: String) {
        CARD("Card games"), WHEEL("Wheel / roulette"), CRASH("Crash / multiplier"),
        SPORTS("Sports / match odds"), NUMBER("Number / draw games"), OTHER("Other / custom"),
        ANDAR_BAHAR("Andar Bahar"), ROULETTE("Roulette"), BACCARAT("Baccarat"),
        BLACKJACK("Blackjack"), POKER("Poker"), TEEN_PATTI("Teen Patti"),
        DRAGON_TIGER("Dragon Tiger"), SLOTS("Slots"), DICE("Dice / Sic Bo"),
        KENO("Keno"), BINGO("Bingo"), VIDEO_POKER("Video Poker"),
        PAI_GOW("Pai Gow"), CRASH_GAME("Crash Games"), OTHER_CASINO("Other Casino Game")
    }
    data class Observation(val outcome: String, val decimalOdds: Double? = null)
    data class Report(
        val category: String, val sampleSize: Int, val counts: Map<String, Int>,
        val frequenciesPercent: Map<String, Double>, val latestOutcome: String,
        val latestStreak: Int, val oddsImpliedPercent: Map<String, Double>,
        val oddsOverroundPercent: Double?, val dataQuality: String,
        val decision: String, val limitations: String,
        val recentFrequenciesPercent: Map<String, Double>,
        val patternInsight: String, val predictionStatus: String
    )

    fun analyze(category: Category, observations: List<Observation>): Result<Report> = runCatching {
        require(observations.size >= 2) { "Kam se kam 2 verified historical results enter karein." }
        require(observations.size <= 100_000) { "Ek analysis mein maximum 100,000 records enter karein." }
        val clean = observations.map { item ->
            val outcome = item.outcome.trim().uppercase()
            require(outcome.isNotEmpty()) { "Blank result allowed nahi hai." }
            require(outcome.length <= 40) { "Outcome label 40 characters se chhota rakhein." }
            require(item.decimalOdds == null || (item.decimalOdds.isFinite() && item.decimalOdds > 1.0 && item.decimalOdds <= 1.0e150)) {
                "Decimal odds 1.0 se zyada aur 1e150 se chhoti honi chahiye."
            }
            Observation(outcome, item.decimalOdds)
        }
        val counts = clean.groupingBy { it.outcome }.eachCount().toSortedMap()
        val frequencies = counts.mapValues { (_, count) -> count * 100.0 / clean.size }
        val latest = clean.last().outcome
        val streak = clean.asReversed().takeWhile { it.outcome == latest }.size
        val recent = clean.takeLast(minOf(10, clean.size))
        val recentCounts = recent.groupingBy { it.outcome }.eachCount().toSortedMap()
        val recentFrequencies = recentCounts.mapValues { (_, count) -> count * 100.0 / recent.size }
        val prior = clean.dropLast(recent.size)
        val insight = when {
            clean.size < 10 -> "Sample bahut chhota hai. Abhi stable pattern ya trend ka claim nahi kiya ja sakta."
            prior.isEmpty() -> "Recent 10-result snapshot available hai; compare karne ke liye older sample nahi hai."
            else -> {
                val priorCounts = prior.groupingBy { it.outcome }.eachCount()
                val labels = (recentCounts.keys + priorCounts.keys).toSortedSet()
                val shifts = labels.map { label ->
                    val recentPct = (recentCounts[label] ?: 0) * 100.0 / recent.size
                    val priorPct = (priorCounts[label] ?: 0) * 100.0 / prior.size
                    label to (recentPct - priorPct)
                }.sortedByDescending { kotlin.math.abs(it.second) }
                val largest = shifts.firstOrNull()
                if (largest == null || kotlin.math.abs(largest.second) < 10.0) {
                    "Last 10 outcomes aur earlier history mein koi bada frequency shift nahi dikha. Yeh descriptive observation hai."
                } else {
                    val direction = if (largest.second > 0) "zyada" else "kam"
                    "Recent 10 mein ${largest.first} ka share earlier history ke mukable ${"%.1f".format(java.util.Locale.US, kotlin.math.abs(largest.second))} percentage points $direction hai. Isse next result predict nahi hota."
                }
            }
        }
        val oddsByOutcome = clean.filter { it.decimalOdds != null }
            .groupBy { it.outcome }
            .mapValues { (_, rows) -> rows.mapNotNull { it.decimalOdds }.average() }
        val rawImplied = oddsByOutcome.mapValues { (_, odds) -> 1.0 / odds }
        val impliedTotal = rawImplied.values.sum()
        val overround = if (rawImplied.size >= 2) (impliedTotal - 1.0) * 100.0 else null
        val normalized = if (rawImplied.isNotEmpty() && impliedTotal.isFinite() && impliedTotal > 0.0)
            rawImplied.mapValues { (_, probability) -> probability / impliedTotal * 100.0 } else emptyMap()
        val quality = when {
            clean.size < 10 -> "LOW: small sample; collect more verified rounds."
            clean.size < 30 -> "LIMITED: sample is still small and may be biased."
            else -> "DESCRIPTIVE ONLY: verify source, game rules and timestamps."
        }
        Report(category.displayName, clean.size, counts, frequencies, latest, streak,
            normalized, overround, quality,
            "WAIT / NO BET — no statistically validated predictive edge is established.",
            "Past results do not predict independent random events. Odds-derived probabilities are market-implied estimates, not true probabilities. For crash, wheel, card and number games, randomness, changing rules and incomplete records can invalidate patterns. No auto-betting.",
            recentFrequencies, insight,
            "WAIT — descriptive history only; no validated next-outcome model or verified live feed.")
    }
}
