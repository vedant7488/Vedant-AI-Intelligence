package com.vedant.aiintelligence

import org.junit.Assert.assertTrue
import org.junit.Test

class StockSymbolResearchEngineTest {
    @Test
    fun blankStockQueryFailsWithoutNetworkLookup() {
        val result = StockSymbolResearchEngine.research("   ")
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message.orEmpty().contains("Stock name"))
    }

    @Test
    fun excessivelyLongStockQueryFailsWithoutNetworkLookup() {
        val result = StockSymbolResearchEngine.research("A".repeat(81))
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message.orEmpty().contains("Stock name"))
    }
}
