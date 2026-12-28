package com.vedant.aiintelligence

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Offline technical-analysis calculator. It only analyses prices supplied by the user/data provider. */
object StockOptionsAnalysisEngine {
    private const val MAX_CANDLES = 500
    private const val MAX_INPUT_VALUE = 1.0e100

    data class Candle(val open: Double, val high: Double, val low: Double, val close: Double, val volume: Double = 0.0)
    data class OptionSnapshot(
        val callOpenInterest: Double? = null,
        val putOpenInterest: Double? = null,
        val callChangeInOi: Double? = null,
        val putChangeInOi: Double? = null,
        val impliedVolatilityPercent: Double? = null,
        val strike: Double? = null,
        val optionType: String? = null
    )
    data class Report(
        val candlesUsed: Int,
        val lastClose: Double,
        val sma20: Double?,
        val sma50: Double?,
        val rsi14: Double?,
        val averageTrueRange14: Double?,
        val returnPercent: Double?,
        val trend: String,
        val supportEstimate: Double,
        val resistanceEstimate: Double,
        val riskNote: String,
        val optionChainPcr: Double?,
        val optionOiNote: String,
        val dataWarning: String
    )

    fun analyze(candles: List<Candle>, option: OptionSnapshot? = null): Result<Report> = runCatching {
        require(candles.size in 2..MAX_CANDLES) {
            "Enter between 2 and $MAX_CANDLES candles. Reduce the history size and try again."
        }
        candles.forEach {
            val prices = listOf(it.open, it.high, it.low, it.close)
            require(prices.all { v -> v.isFinite() && v > 0.0 && v <= MAX_INPUT_VALUE } &&
                it.volume.isFinite() && it.volume >= 0.0 && it.volume <= MAX_INPUT_VALUE) {
                "OHLC prices must be positive finite numbers; volume must be non-negative. Each value must be at most 1e100."
            }
            require(it.high >= max(it.open, it.close) && it.low <= min(it.open, it.close) && it.high >= it.low) {
                "Invalid OHLC candle: high/low do not contain open and close."
            }
        }
        option?.let {
            listOf(it.callOpenInterest, it.putOpenInterest, it.callChangeInOi, it.putChangeInOi, it.impliedVolatilityPercent, it.strike)
                .filterNotNull().forEach { v ->
                    require(v.isFinite() && v >= 0.0 && v <= MAX_INPUT_VALUE) {
                        "Option values must be finite, non-negative and at most 1e100."
                    }
                }
            require(it.optionType == null || it.optionType.uppercase() in setOf("CE", "PE")) {
                "Option type must be CE or PE."
            }
        }

        val closes = candles.map { it.close }
        fun sma(n: Int): Double? = if (closes.size >= n) closes.takeLast(n).average() else null
        val rsi = if (closes.size >= 15) {
            val changes = closes.zipWithNext { a, b -> b - a }.takeLast(14)
            val gains = changes.filter { it > 0 }.sum() / 14.0
            val losses = -changes.filter { it < 0 }.sum() / 14.0
            when {
                losses == 0.0 && gains == 0.0 -> 50.0
                losses == 0.0 -> 100.0
                else -> 100.0 - (100.0 / (1.0 + gains / losses))
            }
        } else null
        val trueRanges = candles.zipWithNext().map { (prev, cur) ->
            max(cur.high - cur.low, max(abs(cur.high - prev.close), abs(cur.low - prev.close)))
        }
        val atr = if (trueRanges.size >= 14) trueRanges.takeLast(14).average() else null
        val last = closes.last()
        val first = closes.first()
        val returnPct = ((last - first) / first * 100.0).takeIf { it.isFinite() }
        val s20 = sma(20)
        val s50 = sma(50)
        val trend = when {
            s20 != null && s50 != null && last > s20 && s20 > s50 -> "Uptrend bias"
            s20 != null && s50 != null && last < s20 && s20 < s50 -> "Downtrend bias"
            s20 != null && last > s20 -> "Above 20-period average"
            s20 != null && last < s20 -> "Below 20-period average"
            else -> "Insufficient candles for trend confirmation"
        }
        val recent = candles.takeLast(min(20, candles.size))
        val pcr = option?.let { o ->
            val call = o.callOpenInterest ?: return@let null
            val put = o.putOpenInterest ?: return@let null
            if (call > 0.0) (put / call).takeIf { it.isFinite() } else null
        }
        val oiNote = when {
            option == null -> "No option-chain snapshot supplied."
            pcr == null -> "PCR unavailable: provide positive call OI and put OI with a finite ratio."
            else -> "OI PCR calculated from supplied snapshot only; PCR alone is not a trade signal."
        }
        Report(
            candlesUsed = candles.size, lastClose = last, sma20 = s20, sma50 = s50, rsi14 = rsi,
            averageTrueRange14 = atr, returnPercent = returnPct, trend = trend,
            supportEstimate = recent.minOf { it.low }, resistanceEstimate = recent.maxOf { it.high },
            riskNote = if (atr == null) "ATR unavailable; provide at least 15 candles. Do not infer a stop-loss from incomplete data."
                else "ATR(14) is a volatility measure, not a guaranteed stop level. Confirm liquidity, slippage, timeframe and position size.",
            optionChainPcr = pcr, optionOiNote = oiNote,
            dataWarning = "Calculations use only supplied OHLC/option data. No live feed, future price prediction, CE/PE recommendation or guaranteed return is provided."
        )
    }
}
