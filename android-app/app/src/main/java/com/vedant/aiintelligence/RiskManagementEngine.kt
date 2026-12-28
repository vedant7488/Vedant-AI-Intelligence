package com.vedant.aiintelligence

/**
 * Pure offline risk arithmetic for paper analysis.
 * No orders are placed and no outcome is predicted.
 */
object RiskManagementEngine {
    data class TradingRisk(
        val quantity: Long,
        val exposure: Double,
        val plannedLoss: Double,
        val grossReward: Double,
        val rewardRiskRatio: Double,
        val capitalRiskLimit: Double
    )

    data class BettingRisk(
        val breakEvenProbabilityPercent: Double,
        val probabilityEdgePercent: Double,
        val netWin: Double,
        val lossIfLose: Double,
        val expectedValue: Double,
        val bankrollExposurePercent: Double
    )

    fun trading(
        capital: Double,
        riskPercent: Double,
        entry: Double,
        stop: Double,
        target: Double,
        isLong: Boolean
    ): Result<TradingRisk> = runCatching {
        require(listOf(capital, riskPercent, entry, stop, target).all { it.isFinite() })
        require(capital > 0.0 && capital <= 1.0e15)
        require(riskPercent in 0.1..5.0)
        require(entry > 0.0 && stop > 0.0 && target > 0.0)
        require(if (isLong) stop < entry && target > entry else stop > entry && target < entry)
        val unitRisk = kotlin.math.abs(entry - stop)
        val unitReward = kotlin.math.abs(target - entry)
        val riskLimit = capital * riskPercent / 100.0
        val rawQuantity = kotlin.math.floor(riskLimit / unitRisk)
        require(rawQuantity.isFinite() && rawQuantity in 1.0..Long.MAX_VALUE.toDouble())
        val quantity = rawQuantity.toLong()
        val plannedLoss = quantity.toDouble() * unitRisk
        val exposure = quantity.toDouble() * entry
        val reward = quantity.toDouble() * unitReward
        val ratio = unitReward / unitRisk
        require(listOf(plannedLoss, exposure, reward, ratio).all { it.isFinite() })
        TradingRisk(quantity, exposure, plannedLoss, reward, ratio, riskLimit)
    }

    fun betting(
        bankroll: Double,
        stake: Double,
        decimalOdds: Double,
        estimatedWinProbabilityPercent: Double
    ): Result<BettingRisk> = runCatching {
        require(listOf(bankroll, stake, decimalOdds, estimatedWinProbabilityPercent).all { it.isFinite() })
        require(bankroll > 0.0 && bankroll <= 1.0e15)
        require(stake > 0.0 && stake <= bankroll)
        require(decimalOdds > 1.0 && decimalOdds <= 1.0e6)
        require(estimatedWinProbabilityPercent in 0.0..100.0)
        val probability = estimatedWinProbabilityPercent / 100.0
        val breakEven = 1.0 / decimalOdds
        val netWin = stake * (decimalOdds - 1.0)
        val expected = stake * (probability * decimalOdds - 1.0)
        val exposure = stake / bankroll * 100.0
        require(listOf(breakEven, netWin, expected, exposure).all { it.isFinite() })
        BettingRisk(
            breakEvenProbabilityPercent = breakEven * 100.0,
            probabilityEdgePercent = (probability - breakEven) * 100.0,
            netWin = netWin,
            lossIfLose = stake,
            expectedValue = expected,
            bankrollExposurePercent = exposure
        )
    }
}
