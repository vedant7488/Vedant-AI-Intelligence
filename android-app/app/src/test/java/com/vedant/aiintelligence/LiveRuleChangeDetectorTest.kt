package com.vedant.aiintelligence

import org.junit.Assert.*
import org.junit.Test

class LiveRuleChangeDetectorTest {
    private fun baseline() = LiveRuleChangeDetector.RuleSnapshot(
        gameId = "andar_bahar",
        provider = "provider_x",
        variant = "classic",
        ruleText = "First card matching Joker rank wins; suit ignored",
        dealingOrder = "Andar first, then Bahar alternately",
        winCondition = "First Joker-rank match wins",
        scoring = "Rank only; suit ignored",
        ocrConfidence = 0.98f
    )

    @Test
    fun firstScreenRequiresVerifiedBaseline() {
        val report = LiveRuleChangeDetector.compare(null, baseline())
        assertEquals(LiveRuleChangeDetector.State.BASELINE_REQUIRED, report.state)
        assertTrue(report.analysisLocked)
    }

    @Test
    fun changedWinningConditionLocksAnalysisImmediately() {
        val current = baseline().copy(winCondition = "Highest card total wins")
        val report = LiveRuleChangeDetector.compare(baseline(), current)
        assertEquals(LiveRuleChangeDetector.State.RULE_CHANGE_DETECTED, report.state)
        assertTrue(report.analysisLocked)
        assertTrue(report.changes.any { it.field == "Winning condition" })
    }

    @Test
    fun providerOrVariantChangeLocksPreviousRules() {
        val current = baseline().copy(variant = "alternate")
        val report = LiveRuleChangeDetector.compare(baseline(), current)
        assertEquals(LiveRuleChangeDetector.State.CONTEXT_CHANGED, report.state)
        assertTrue(report.analysisLocked)
    }

    @Test
    fun lowOcrConfidenceAndMissingFieldsNeverPassAsNoChange() {
        val low = baseline().copy(ocrConfidence = 0.40f)
        assertEquals(
            LiveRuleChangeDetector.State.LOW_CONFIDENCE_WAIT,
            LiveRuleChangeDetector.compare(baseline(), low).state
        )
        val missing = baseline().copy(dealingOrder = null)
        assertEquals(
            LiveRuleChangeDetector.State.INCOMPLETE_SCREEN,
            LiveRuleChangeDetector.compare(baseline(), missing).state
        )
        assertTrue(LiveRuleChangeDetector.compare(baseline(), missing).analysisLocked)
    }

    @Test
    fun sameVerifiedRulesCanContinue() {
        val report = LiveRuleChangeDetector.compare(baseline(), baseline().copy(ruleText = "First card matching Joker rank wins; suit ignored"))
        assertEquals(LiveRuleChangeDetector.State.NO_CHANGE, report.state)
        assertFalse(report.analysisLocked)
    }
}
