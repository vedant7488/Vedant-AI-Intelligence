package com.vedant.aiintelligence

import org.junit.Assert.assertEquals
import org.junit.Test

class StockTechnicalSignalEngineTest {
    private fun report(close: Double = 120.0, sma20: Double? = 110.0, sma50: Double? = 100.0,
        rsi: Double? = 60.0, candles: Int = 60, atr: Double? = 2.0) =
        StockOptionsAnalysisEngine.Report(candles, close, sma20, sma50, rsi, atr, 4.0,
            "test", 90.0, 130.0, "test", null, "test", "test")
    @Test fun bullishRulesReturnBuy() { assertEquals("BUY", StockTechnicalSignalEngine.evaluate(report()).label) }
    @Test fun bearishRulesReturnSell() { assertEquals("SELL", StockTechnicalSignalEngine.evaluate(report(80.0, 90.0, 100.0, 40.0)).label) }
    @Test fun mixedRulesReturnHold() { assertEquals("HOLD", StockTechnicalSignalEngine.evaluate(report(120.0, 110.0, 115.0, 60.0)).label) }
    @Test fun incompleteHistoryReturnsWait() { assertEquals("WAIT", StockTechnicalSignalEngine.evaluate(report(candles = 49)).label) }
    @Test fun missingRsiReturnsWait() { assertEquals("WAIT", StockTechnicalSignalEngine.evaluate(report(rsi = null)).label) }
}
