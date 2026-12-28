package com.vedant.aiintelligence

/** Transparent technical screening rules; not a forecast or personalized recommendation. */
object StockTechnicalSignalEngine {
    data class Signal(val label: String, val reason: String, val confidence: String = "Not statistically calibrated")
    fun evaluate(report: StockOptionsAnalysisEngine.Report): Signal {
        val fast = report.sma20 ?: return Signal("WAIT", "SMA20 unavailable.")
        val slow = report.sma50 ?: return Signal("WAIT", "SMA50 unavailable.")
        val rsi = report.rsi14 ?: return Signal("WAIT", "RSI14 unavailable.")
        val atr = report.averageTrueRange14
        if (report.candlesUsed < 50 || !report.lastClose.isFinite() || !fast.isFinite() ||
            !slow.isFinite() || !rsi.isFinite() || atr == null || !atr.isFinite()) {
            return Signal("WAIT", "At least 50 valid candles plus SMA20, SMA50, RSI14 and ATR14 are required.")
        }
        if (rsi !in 0.0..100.0 || report.lastClose <= 0.0 || fast <= 0.0 || slow <= 0.0) {
            return Signal("WAIT", "Technical inputs are outside valid ranges.")
        }
        return when {
            report.lastClose > fast && fast > slow && rsi in 52.0..68.0 ->
                Signal("BUY", "Price > SMA20 > SMA50 and RSI14 is 52–68. Check liquidity, event risk and position sizing.")
            report.lastClose < fast && fast < slow && rsi in 32.0..48.0 ->
                Signal("SELL", "Price < SMA20 < SMA50 and RSI14 is 32–48. Check short-selling availability and risk.")
            else -> Signal("HOLD", "No complete bullish or bearish rule match. Avoid forcing a trade.")
        }
    }
}
