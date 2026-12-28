package com.vedant.aiintelligence

/** Deterministic game mathematics; calculates baselines, never predicts independent RNG. */
object GameMathematicsEngine {
    data class ExpectedValue(
        val winProbability: Double, val decimalOdds: Double, val stake: Double,
        val expectedNet: Double, val expectedNetPercent: Double, val breakEvenProbability: Double
    )

    data class AndarBaharBaseline(
        val firstDealingSideWinPercent: Double,
        val secondDealingSideWinPercent: Double,
        val firstSideFavourableArrangements: Long,
        val totalArrangements: Long,
        val assumptions: String
    )

    /**
     * Exact baseline for a standard 52-card pack where one Joker is the
     * reference card, leaving 51 cards with exactly three cards of its rank.
     * Cards are dealt alternately, starting with the stated first side.
     * This is not a provider-specific forecast or a betting recommendation.
     */
    fun andarBaharBaseline(): Result<AndarBaharBaseline> = runCatching {
        val total = combinations(51, 3).getOrThrow().toLong()
        var firstSideWins = 0L
        // The first matching-rank card wins. Its position is the minimum of
        // three uniformly selected positions; odd positions belong to side 1.
        for (position in 1..49 step 2) {
            firstSideWins += combinations(51 - position, 2).getOrThrow().toLong()
        }
        val secondSideWins = total - firstSideWins
        require(total == 20_825L && firstSideWins == 10_725L) {
            "Unexpected standard-deck arrangement count."
        }
        AndarBaharBaseline(
            firstDealingSideWinPercent = firstSideWins * 100.0 / total,
            secondDealingSideWinPercent = secondSideWins * 100.0 / total,
            firstSideFavourableArrangements = firstSideWins,
            totalArrangements = total,
            assumptions = "Standard 52-card deck, one Joker as reference, three remaining cards of that rank, 51 cards dealt alternately without replacement."
        )
    }

    fun factorial(n: Int): Result<Double> = runCatching {
        require(n in 0..170) { "Factorial input must be between 0 and 170." }
        var value = 1.0
        for (i in 2..n) value *= i.toDouble()
        value
    }

    fun permutations(n: Int, r: Int): Result<Double> = runCatching {
        require(n >= 0 && r >= 0 && r <= n) { "Require 0 <= r <= n." }
        var result = 1.0
        for (i in 0 until r) result *= (n - i).toDouble()
        require(result.isFinite()) { "Permutation result is too large." }
        result
    }

    fun combinations(n: Int, r: Int): Result<Double> = runCatching {
        require(n >= 0 && r >= 0 && r <= n) { "Require 0 <= r <= n." }
        val k = minOf(r, n - r)
        var result = 1.0
        for (i in 1..k) {
            result *= (n - k + i).toDouble() / i.toDouble()
            require(result.isFinite()) { "Combination result is too large." }
        }
        result
    }

    fun probabilityPercent(favourable: Double, total: Double): Result<Double> = runCatching {
        require(favourable.isFinite() && total.isFinite() && total > 0.0)
        require(favourable >= 0.0 && favourable <= total)
        favourable / total * 100.0
    }

    fun decimalOddsToProbabilityPercent(decimalOdds: Double): Result<Double> = runCatching {
        require(decimalOdds.isFinite() && decimalOdds > 1.0)
        100.0 / decimalOdds
    }

    /** Expected net profit/loss per opportunity; the full stake is lost on a loss. */
    fun expectedValue(winProbability: Double, decimalOdds: Double, stake: Double): Result<ExpectedValue> = runCatching {
        require(winProbability.isFinite() && winProbability in 0.0..1.0)
        require(decimalOdds.isFinite() && decimalOdds > 1.0)
        require(stake.isFinite() && stake > 0.0)
        val netIfWin = stake * (decimalOdds - 1.0)
        val expectedNet = winProbability * netIfWin - (1.0 - winProbability) * stake
        require(netIfWin.isFinite() && expectedNet.isFinite()) { "Expected value is outside the supported numeric range." }
        ExpectedValue(winProbability, decimalOdds, stake, expectedNet, expectedNet / stake * 100.0, 1.0 / decimalOdds)
    }
}
