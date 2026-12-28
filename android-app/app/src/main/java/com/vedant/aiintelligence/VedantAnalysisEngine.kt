package com.vedant.aiintelligence

/**
 * Single entry point for the app's analysis modules.
 * Reports are evidence-labelled: historical descriptions are not forecasts.
 */
object VedantAnalysisEngine {
    enum class Domain { MATHEMATICS, SCREEN_OCR, GAME_HISTORY, STOCK_TECHNICAL }

    data class Section(val domain: Domain, val title: String, val status: String, val findings: List<String>, val limitations: List<String>)
    data class FullReport(val title: String, val sections: List<Section>, val overallStatus: String) {
        fun asText(): String = buildString {
            appendLine(title)
            appendLine("Overall: $overallStatus")
            sections.forEach { section ->
                appendLine()
                appendLine("[${section.domain}] ${section.title} — ${section.status}")
                section.findings.forEach { appendLine("• $it") }
                section.limitations.forEach { appendLine("! $it") }
            }
        }
    }

    fun mathematics(expression: String): Result<FullReport> = runCatching {
        val value = ArithmeticExpressionEngine.evaluate(expression).getOrThrow()
        FullReport("Vedant AI • Mathematics Analysis", listOf(
            Section(Domain.MATHEMATICS, "Offline arithmetic", "CALCULATED",
                listOf("Expression: ${expression.trim()}", "Result: $value"),
                listOf("Calculation only; units and input meaning must be checked by the owner."))
        ), "CALCULATION COMPLETE")
    }

    fun screenOcr(text: String): Result<FullReport> = runCatching {
        val report = OfflineScreenAnalysisEngine.analyze(text).getOrThrow()
        FullReport("Vedant AI • Screen Analysis", listOf(
            Section(Domain.SCREEN_OCR, report.category, "OCR TEXT INSPECTED",
                report.findings,
                listOf(report.caution))
        ), "TEXT INSPECTION ONLY")
    }

    fun gameHistory(category: UniversalGameAnalysisEngine.Category,
                    observations: List<UniversalGameAnalysisEngine.Observation>,
                    ownerVerifiedHistory: Boolean = false,
                    verification: GamePredictionResultEngine.Verification =
                        GamePredictionResultEngine.Verification(false, false, false, false)): Result<FullReport> = runCatching {
        val report = UniversalGameAnalysisEngine.analyze(category, observations).getOrThrow()
        val signal = HistoricalTransitionValidationEngine.analyze(
            observations.map { it.outcome }, ownerVerifiedHistory, verification
        )
        val findings = mutableListOf(
            "Verified records supplied: ${report.sampleSize}",
            "Latest recorded outcome: ${report.latestOutcome}",
            "Current latest streak: ${report.latestStreak}",
            "Historical frequencies: " + report.frequenciesPercent.entries.joinToString { "${it.key} ${"%.2f".format(java.util.Locale.US, it.value)}%" },
            "Recent pattern: ${report.patternInsight}",
            "Decision: ${report.decision}",
            "Chronological validation: ${signal.status}",
            "Holdout predictions: ${signal.testedPredictions}; correct: ${signal.correctPredictions}",
            "Holdout accuracy: ${signal.accuracyPercent?.let { "%.2f".format(java.util.Locale.US, it) + "%" } ?: "N/A"}",
            "Baseline accuracy: ${signal.baselineAccuracyPercent?.let { "%.2f".format(java.util.Locale.US, it) + "%" } ?: "N/A"}",
            "Validation detail: ${signal.detail}"
        )
        if (signal.candidateOutcome != null) findings += "Candidate next outcome: ${signal.candidateOutcome}"
        if (report.oddsImpliedPercent.isNotEmpty()) findings += "Normalized market-implied odds: " + report.oddsImpliedPercent.entries.joinToString { "${it.key} ${"%.2f".format(java.util.Locale.US, it.value)}%" }
        FullReport("Vedant AI • Game Analysis", listOf(
            Section(Domain.GAME_HISTORY, report.category, signal.status, findings,
                listOf(report.dataQuality, report.limitations,
                    "Historical holdout performance is not a guarantee; independent random outcomes should remain WAIT."))
        ), if (signal.candidateOutcome != null) "HISTORICAL SIGNAL PASSED; LIVE OUTCOME STILL UNCONFIRMED"
           else "WAIT — NO DEFENSIBLE NEXT-RESULT SIGNAL")
    }

    fun stockTechnical(candles: List<StockOptionsAnalysisEngine.Candle>,
                       option: StockOptionsAnalysisEngine.OptionSnapshot? = null): Result<FullReport> = runCatching {
        val report = StockOptionsAnalysisEngine.analyze(candles, option).getOrThrow()
        val findings = mutableListOf(
            "Candles analyzed: ${report.candlesUsed}",
            "Last close: ${report.lastClose}",
            "Trend: ${report.trend}",
            "SMA20: ${report.sma20 ?: "N/A"}; SMA50: ${report.sma50 ?: "N/A"}",
            "RSI14: ${report.rsi14 ?: "N/A"}",
            "ATR14: ${report.averageTrueRange14 ?: "N/A"}",
            "Observed return over supplied sample: ${report.returnPercent ?: "N/A"}%",
            "Support estimate: ${report.supportEstimate}; resistance estimate: ${report.resistanceEstimate}"
        )
        report.optionChainPcr?.let { findings += "Supplied option-chain OI PCR: $it" }
        FullReport("Vedant AI • Stock Analysis", listOf(
            Section(Domain.STOCK_TECHNICAL, "OHLC technical analysis", "INDICATORS CALCULATED",
                findings, listOf(report.riskNote, report.optionOiNote, report.dataWarning))
        ), "HISTORICAL TECHNICAL ANALYSIS; NOT A BUY/SELL SIGNAL")
    }

    fun combine(vararg reports: FullReport): FullReport {
        require(reports.isNotEmpty()) { "At least one analysis report is required." }
        val sections = reports.flatMap { it.sections }
        return FullReport("Vedant AI • Combined Analysis", sections,
            if (sections.any { it.status == "WAIT" }) "REVIEW REQUIRED" else "SEE DOMAIN LIMITATIONS")
    }

    /** Winner labels are only displayed when the existing four-part verification gate is ready. */
    fun verifiedGameOutcome(outcome: String?, verification: GamePredictionResultEngine.Verification): GamePredictionResultEngine.ResultDisplay =
        GamePredictionResultEngine.display(outcome, verification)
}
