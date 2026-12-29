package com.vedant.aiintelligence

import kotlin.math.sqrt

/**
 * Coordinates screen identification, rule verification, descriptive analysis and
 * evidence-gated next-outcome forecasts. It never turns streaks into RNG predictions.
 */
object GameAnalysisPredictionEngine {
    data class Request(
        val screenText: String,
        val provider: String?,
        val exactVariant: String?,
        val rulesConfirmedByOwner: Boolean,
        val roundIsActive: Boolean,
        val requiredInputsPresent: Set<String>,
        val history: List<UniversalGameAnalysisEngine.Observation>,
        val candidateOutcome: String?,
        val validationCases: Int,
        val validationCorrect: Int,
        val baselineAccuracyPercent: Double,
        val ownerVerifiedHistory: Boolean = false,
        val transitionOutcomes: List<String> = emptyList()
    )

    data class Report(
        val identifiedGame: String?,
        val roundDetected: Boolean,
        val ruleState: String,
        val analysis: UniversalGameAnalysisEngine.Report?,
        val prediction: GamePredictionResultEngine.ResultDisplay,
        val validationLowerBoundPercent: Double?,
        val message: String,
        val transitionStatus: String? = null,
        val transitionTrainingRows: Int = 0,
        val transitionTestedPredictions: Int = 0,
        val transitionAccuracyPercent: Double? = null,
        val transitionBaselineAccuracyPercent: Double? = null
    )

    fun analyze(request: Request): Report {
        val snapshot = GameRoundScreenParser.parse(request.screenText)
        if (snapshot == null) return blocked("Game screen unique nahi hai; OCR ambiguous ya unsupported hai.")
        val pack = GameRulesVerificationEngine.findPack(snapshot.game)
            ?: return blocked("Game family catalog mein nahi mili.")
        val verification = GameRulesVerificationEngine.verify(
            GameRulesVerificationEngine.VerificationRequest(
                detectedGame = snapshot.game,
                provider = request.provider,
                exactVariant = request.exactVariant,
                rulesConfirmedByOwner = request.rulesConfirmedByOwner,
                roundIsActive = request.roundIsActive && snapshot.nextRoundDetected,
                requiredInputsPresent = request.requiredInputsPresent
            )
        )
        val gameVerification = GamePredictionResultEngine.Verification(
            gameIdentified = true,
            providerAndVariantVerified = !request.provider.isNullOrBlank() && !request.exactVariant.isNullOrBlank(),
            rulesOwnerConfirmed = request.rulesConfirmedByOwner && pack.ruleStatus == GameRulesVerificationEngine.RuleStatus.CORE_RULE_AVAILABLE,
            liveInputsVerified = verification.mayStartAnalysis
        )
        val category = categoryFor(snapshot.game)
        // History statistics are shown only after the same live verification gate passes.
        // A screen label or unverified OCR history must never unlock analysis.
        val historyReport = if (verification.mayStartAnalysis && request.ownerVerifiedHistory && request.history.size >= 2) {
            UniversalGameAnalysisEngine.analyze(category, request.history).getOrNull()
        } else null
        val validTransitionHistory = request.transitionOutcomes.isNotEmpty() &&
            request.transitionOutcomes.all { normalizeAndarBaharOutcome(it) != null }
        val transitionValidation = if (request.ownerVerifiedHistory && validTransitionHistory &&
            snapshot.game == "ANDAR BAHAR") {
            HistoricalTransitionValidationEngine.analyze(
                request.transitionOutcomes, ownerVerifiedHistory = true, verification = gameVerification
            )
        } else null
        val lowerBound = wilsonLowerBound(request.validationCorrect, request.validationCases)
        val validationPass = request.validationCases >= MIN_VALIDATION_CASES &&
            request.validationCorrect in 0..request.validationCases &&
            request.baselineAccuracyPercent.isFinite() &&
            request.baselineAccuracyPercent in 0.0..100.0 &&
            lowerBound != null && lowerBound > request.baselineAccuracyPercent
        // If chronological history was evaluated, its result is authoritative:
        // a failed/insufficient holdout must not be bypassed by a second candidate.
        // A separately supplied candidate is allowed only when no transition
        // evaluation was possible and it passes the independent validation gate.
        val candidate = if (transitionValidation != null) {
            normalizeAndarBaharOutcome(transitionValidation.candidateOutcome)
        } else {
            normalizeAndarBaharOutcome(request.candidateOutcome)
                ?.takeIf { request.ownerVerifiedHistory && validationPass &&
                    verification.mayStartAnalysis && snapshot.game == "ANDAR BAHAR" }
        }
        val prediction = GamePredictionResultEngine.display(candidate, gameVerification)
        val reason = when {
            !verification.mayStartAnalysis -> verification.message
            historyReport == null -> "History kam hai; descriptive analysis ke liye kam se kam 2 verified outcomes chahiye."
            transitionValidation?.candidateOutcome != null -> transitionValidation.detail
            !validationPass -> transitionValidation?.detail
                ?: "Candidate model out-of-sample validation gate pass nahi karta; WAIT."
            else -> "Candidate forecast validation gate pass karta hai. Actual result ke baad settlement karein."
        }
        return Report(
            identifiedGame = snapshot.game,
            roundDetected = snapshot.nextRoundDetected,
            ruleState = verification.state.name,
            analysis = historyReport,
            prediction = prediction,
            validationLowerBoundPercent = lowerBound,
            message = reason,
            transitionStatus = transitionValidation?.status,
            transitionTrainingRows = transitionValidation?.trainingRows ?: 0,
            transitionTestedPredictions = transitionValidation?.testedPredictions ?: 0,
            transitionAccuracyPercent = transitionValidation?.accuracyPercent,
            transitionBaselineAccuracyPercent = transitionValidation?.baselineAccuracyPercent
        )
    }

    private fun blocked(message: String) = Report(
        identifiedGame = null, roundDetected = false, ruleState = "VERIFY_GAME",
        analysis = null,
        prediction = GamePredictionResultEngine.display(null,
            GamePredictionResultEngine.Verification(false, false, false, false)),
        validationLowerBoundPercent = null, message = message
    )

    /** 95% Wilson lower confidence bound, used to avoid promoting noisy accuracy. */
    private fun wilsonLowerBound(correct: Int, total: Int): Double? {
        if (total <= 0 || correct !in 0..total) return null
        val z = 1.96
        val n = total.toDouble()
        val p = correct / n
        val denominator = 1.0 + z * z / n
        val center = p + z * z / (2.0 * n)
        val margin = z * sqrt((p * (1.0 - p) + z * z / (4.0 * n)) / n)
        return ((center - margin) / denominator * 100.0).coerceIn(0.0, 100.0)
    }

    /**
     * This release has a verified outcome vocabulary only for Andar Bahar.
     * Never allow arbitrary OCR/model labels to become a game prediction.
     */
    private fun normalizeAndarBaharOutcome(value: String?): String? =
        when (value?.trim()?.uppercase(java.util.Locale.ROOT)
            ?.replace(Regex("[^A-Z0-9]+"), " ")?.trim()) {
            "ANDAR", "ANDAR SIDE", "ANDAR WINS", "ANDAR SIDE WON", "ANDAR SIDE WINS" -> "ANDAR"
            "BAHAR", "BAHAR SIDE", "BAHAR WINS", "BAHAR SIDE WON", "BAHAR SIDE WINS" -> "BAHAR"
            else -> null
        }

    private fun categoryFor(game: String): UniversalGameAnalysisEngine.Category = when (game) {
        "ANDAR BAHAR" -> UniversalGameAnalysisEngine.Category.ANDAR_BAHAR
        "ROULETTE" -> UniversalGameAnalysisEngine.Category.ROULETTE
        "BACCARAT" -> UniversalGameAnalysisEngine.Category.BACCARAT
        "DRAGON TIGER" -> UniversalGameAnalysisEngine.Category.DRAGON_TIGER
        "TEEN PATTI" -> UniversalGameAnalysisEngine.Category.TEEN_PATTI
        "BLACKJACK" -> UniversalGameAnalysisEngine.Category.BLACKJACK
        "CRASH GAME" -> UniversalGameAnalysisEngine.Category.CRASH_GAME
        "SLOTS" -> UniversalGameAnalysisEngine.Category.SLOTS
        "LOTTERY / DRAW" -> UniversalGameAnalysisEngine.Category.NUMBER
        else -> UniversalGameAnalysisEngine.Category.OTHER
    }

    private const val MIN_VALIDATION_CASES = 100
}
