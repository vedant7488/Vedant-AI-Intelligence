package com.vedant.aiintelligence

import org.junit.Assert.*
import org.junit.Test

class UniversalGameAnalysisEngineTest {
    @Test
    fun smallVerifiedHistoryProducesDescriptionAndWaitNotWinnerGuess() {
        val report = UniversalGameAnalysisEngine.analyze(
            UniversalGameAnalysisEngine.Category.CARD,
            listOf(
                UniversalGameAnalysisEngine.Observation("Andar"),
                UniversalGameAnalysisEngine.Observation("Bahar")
            )
        ).getOrThrow()

        assertEquals(2, report.sampleSize)
        assertEquals(mapOf("ANDAR" to 1, "BAHAR" to 1), report.counts)
        assertEquals("WAIT / NO BET — no statistically validated predictive edge is established.", report.decision)
        assertTrue(report.predictionStatus.startsWith("WAIT"))
        assertTrue(report.dataQuality.startsWith("LOW"))
    }

    @Test
    fun recentFrequencyInsightIsDescriptiveOnly() {
        val history = (1..10).map {
            UniversalGameAnalysisEngine.Observation(if (it <= 8) "RED" else "BLACK")
        }
        val report = UniversalGameAnalysisEngine.analyze(
            UniversalGameAnalysisEngine.Category.WHEEL, history
        ).getOrThrow()

        assertEquals(10, report.sampleSize)
        assertEquals(80.0, report.frequenciesPercent["RED"]!!, 0.0001)
        assertTrue(report.patternInsight.contains("Recent 10"))
        assertTrue(report.limitations.contains("Past results do not predict"))
        assertTrue(report.predictionStatus.startsWith("WAIT"))
    }

    @Test
    fun oddsAreReportedAsMarketImpliedAndOverroundNotTrueProbability() {
        val report = UniversalGameAnalysisEngine.analyze(
            UniversalGameAnalysisEngine.Category.SPORTS,
            listOf(
                UniversalGameAnalysisEngine.Observation("HOME", 1.8),
                UniversalGameAnalysisEngine.Observation("AWAY", 2.0),
                UniversalGameAnalysisEngine.Observation("HOME", 1.8),
                UniversalGameAnalysisEngine.Observation("AWAY", 2.0)
            )
        ).getOrThrow()

        assertTrue(report.oddsImpliedPercent.isNotEmpty())
        assertNotNull(report.oddsOverroundPercent)
        assertTrue(report.limitations.contains("market-implied estimates"))
    }

    @Test
    fun rejectsInsufficientBlankAndInvalidOddsInputs() {
        assertTrue(UniversalGameAnalysisEngine.analyze(
            UniversalGameAnalysisEngine.Category.OTHER,
            listOf(UniversalGameAnalysisEngine.Observation("RED"))
        ).isFailure)

        assertTrue(UniversalGameAnalysisEngine.analyze(
            UniversalGameAnalysisEngine.Category.OTHER,
            listOf(UniversalGameAnalysisEngine.Observation("RED"), UniversalGameAnalysisEngine.Observation(" "))
        ).isFailure)

        assertTrue(UniversalGameAnalysisEngine.analyze(
            UniversalGameAnalysisEngine.Category.OTHER,
            listOf(
                UniversalGameAnalysisEngine.Observation("RED", 1.0),
                UniversalGameAnalysisEngine.Observation("BLACK", 2.0)
            )
        ).isFailure)
    }

    @Test
    fun rejectsOversizedOutcomeLabels() {
        val result = UniversalGameAnalysisEngine.analyze(
            UniversalGameAnalysisEngine.Category.OTHER,
            listOf(
                UniversalGameAnalysisEngine.Observation("X".repeat(41)),
                UniversalGameAnalysisEngine.Observation("Y")
            )
        )
        assertTrue(result.isFailure)
    }
}
