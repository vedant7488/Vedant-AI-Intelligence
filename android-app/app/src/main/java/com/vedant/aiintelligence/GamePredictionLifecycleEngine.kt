package com.vedant.aiintelligence

/**
 * One live lifecycle joining the existing game-analysis coordinator to the
 * persistent learning/result ledger. OCR result candidates remain unverified;
 * only an owner-confirmed settlement contributes to accuracy.
 */
object GamePredictionLifecycleEngine {
    data class Cycle(
        val analysis: GameAnalysisPredictionEngine.Report,
        val actualResultCandidate: String?,
        val forecasts: List<PredictionLearningEngine.Forecast>,
        val savedForecastId: Long?,
        val duplicateRoundForecast: Boolean,
        val roundKey: String?
    )

    fun analyzeAndRecord(
        request: GameAnalysisPredictionEngine.Request,
        existingForecasts: List<PredictionLearningEngine.Forecast>,
        now: Long
    ): Cycle {
        val analysis = GameAnalysisPredictionEngine.analyze(request)
        val snapshot = GameRoundScreenParser.parse(request.screenText)
        val roundNumber = Regex("""\bROUND\s*#?\s*(\d+)\b""", RegexOption.IGNORE_CASE)
            .find(request.screenText)?.groupValues?.getOrNull(1)
        val roundKey = if (snapshot != null && snapshot.nextRoundDetected && roundNumber != null) {
            "${snapshot.game}:${request.provider.orEmpty().trim()}:${request.exactVariant.orEmpty().trim()}:$roundNumber"
        } else null

        val candidate = analysis.prediction.outcome
            ?.takeIf { analysis.prediction.status == "PICK READY" }
        if (candidate == null || roundKey == null || snapshot == null) {
            return Cycle(analysis, snapshot?.resultCandidate, existingForecasts, null, false, roundKey)
        }

        val marker = "ROUND_KEY=$roundKey"
        val alreadyRecorded = existingForecasts.any {
            it.category.equals(snapshot.game, ignoreCase = true) &&
                it.inputSnapshot.lineSequence().firstOrNull() == marker
        }
        if (alreadyRecorded) {
            return Cycle(analysis, snapshot.resultCandidate, existingForecasts, null, true, roundKey)
        }

        val evidence = "$marker\n${request.screenText}".take(2_000)
        val updated = PredictionLearningEngine.recordForecast(
            forecasts = existingForecasts,
            category = snapshot.game,
            inputSnapshot = evidence,
            forecast = candidate,
            confidencePercent = null,
            source = "Live Vedant AI engine: verified game/rules + validated candidate",
            appliedRuleIds = emptyList(),
            now = now
        )
        return Cycle(analysis, snapshot.resultCandidate, updated, updated.lastOrNull()?.id, false, roundKey)
    }

    fun confirmActualResult(
        forecasts: List<PredictionLearningEngine.Forecast>,
        forecastId: Long,
        actualOutcome: String,
        ownerVerified: Boolean,
        errorReason: String,
        now: Long
    ): List<PredictionLearningEngine.Forecast> =
        PredictionLearningEngine.settle(
            forecasts, forecastId, actualOutcome, ownerVerified, errorReason, now
        )
}
