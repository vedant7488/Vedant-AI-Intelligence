package com.vedant.aiintelligence

import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale

/**
 * Persistent-ready ledger and evaluation layer for user-taught prediction rules.
 * This is not a model that invents winning signals: rules must be authored/tested,
 * and only owner-verified outcomes contribute to measured accuracy.
 */
object PredictionLearningEngine {
    data class Rule(
        val id: Long,
        val category: String,
        val condition: String,
        val action: String,
        val enabled: Boolean = true,
        val createdAt: Long,
        val testedCases: Int = 0,
        val correctCases: Int = 0
    ) {
        val testedAccuracyPercent: Double?
            get() = if (testedCases == 0) null else correctCases * 100.0 / testedCases
    }

    data class Forecast(
        val id: Long,
        val category: String,
        val inputSnapshot: String,
        val forecast: String,
        val confidencePercent: Double?,
        val source: String,
        val appliedRuleIds: String,
        val createdAt: Long,
        val actual: String = "",
        val settledAt: Long = 0L,
        val ownerVerified: Boolean = false,
        val errorReason: String = ""
    ) {
        val isSettled: Boolean get() = actual.isNotBlank()
        val isEvaluable: Boolean get() = isSettled && ownerVerified
        val isCorrect: Boolean get() = isEvaluable && forecast.equals(actual, ignoreCase = true)
    }

    data class CalibrationBucket(
        val label: String,
        val count: Int,
        val averageConfidencePercent: Double,
        val observedAccuracyPercent: Double
    )

    data class Summary(
        val totalForecasts: Int,
        val verifiedSettled: Int,
        val correct: Int,
        val accuracyPercent: Double?,
        val unverifiedSettled: Int,
        val pending: Int,
        val calibration: List<CalibrationBucket>
    )

    private const val MAX_FORECASTS = 500
    private const val MAX_INPUT_SNAPSHOT_CHARS = 2_000

    private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")
    private fun dec(value: String): String = URLDecoder.decode(value, "UTF-8")

    fun addRule(
        rules: List<Rule>,
        category: String,
        condition: String,
        action: String,
        now: Long
    ): List<Rule> {
        require(category.isNotBlank() && condition.isNotBlank() && action.isNotBlank()) {
            "Category, rule condition aur action required hain."
        }
        require(category.length <= 80 && condition.length <= 500 && action.length <= 300) {
            "Rule text limit se zyada lamba hai."
        }
        val id = maxOf(now, (rules.maxOfOrNull { it.id } ?: 0L) + 1L)
        return (rules + Rule(id, category.trim(), condition.trim(), action.trim(), createdAt = now)).takeLast(500)
    }

    /** Backtest metrics must be supplied by an actual test; live outcomes are not inferred here. */
    fun recordRuleTest(
        rules: List<Rule>,
        ruleId: Long,
        testedCases: Int,
        correctCases: Int
    ): List<Rule> {
        require(testedCases >= 0 && correctCases >= 0 && correctCases <= testedCases)
        val index = rules.indexOfFirst { it.id == ruleId }
        require(index >= 0) { "Rule nahi mila." }
        return rules.toMutableList().also { list ->
            list[index] = list[index].copy(testedCases = testedCases, correctCases = correctCases)
        }
    }

    fun recordForecast(
        forecasts: List<Forecast>,
        category: String,
        inputSnapshot: String,
        forecast: String,
        confidencePercent: Double?,
        source: String,
        appliedRuleIds: List<Long>,
        now: Long
    ): List<Forecast> {
        require(category.isNotBlank() && inputSnapshot.isNotBlank() && forecast.isNotBlank()) {
            "Category, input evidence aur forecast required hain."
        }
        require(category.length <= 80 && inputSnapshot.length <= MAX_INPUT_SNAPSHOT_CHARS &&
            forecast.length <= 160 && source.length <= 300) { "Forecast input limit se zyada hai." }
        require(confidencePercent == null || (confidencePercent.isFinite() && confidencePercent in 0.0..100.0)) {
            "Confidence 0 se 100 ke beech hona chahiye."
        }
        val id = maxOf(now, (forecasts.maxOfOrNull { it.id } ?: 0L) + 1L)
        val entry = Forecast(
            id = id,
            category = category.trim(),
            inputSnapshot = inputSnapshot.trim(),
            forecast = forecast.trim(),
            confidencePercent = confidencePercent,
            source = source.trim(),
            appliedRuleIds = appliedRuleIds.distinct().joinToString(","),
            createdAt = now
        )
        return (forecasts + entry).takeLast(MAX_FORECASTS)
    }

    /** Unverified OCR/result candidates are retained but excluded from accuracy. */
    fun settle(
        forecasts: List<Forecast>,
        id: Long,
        actual: String,
        ownerVerified: Boolean,
        errorReason: String,
        now: Long
    ): List<Forecast> {
        require(actual.isNotBlank()) { "Actual result required hai." }
        require(actual.length <= 160 && errorReason.length <= 500) { "Result/error reason bahut lamba hai." }
        val index = forecasts.indexOfFirst { it.id == id && !it.isSettled }
        require(index >= 0) { "Selected forecast pending nahi hai." }
        return forecasts.toMutableList().also { list ->
            list[index] = list[index].copy(
                actual = actual.trim(),
                settledAt = now,
                ownerVerified = ownerVerified,
                errorReason = if (ownerVerified && !list[index].forecast.equals(actual.trim(), true)) {
                    errorReason.trim().ifBlank { "Owner ne mismatch verify kiya; reason abhi specify nahi." }
                } else ""
            )
        }
    }

    fun summary(forecasts: List<Forecast>): Summary {
        val verified = forecasts.filter { it.isEvaluable }
        val correct = verified.count { it.isCorrect }
        val withConfidence = verified.filter { it.confidencePercent != null }
        val ranges = listOf(0.0..49.999, 50.0..69.999, 70.0..84.999, 85.0..100.0)
        val labels = listOf("0–49%", "50–69%", "70–84%", "85–100%")
        val calibration = ranges.mapIndexedNotNull { index, range ->
            val group = withConfidence.filter { it.confidencePercent!! in range }
            if (group.isEmpty()) null else {
                val hits = group.count { it.isCorrect }
                CalibrationBucket(
                    label = labels[index],
                    count = group.size,
                    averageConfidencePercent = group.map { it.confidencePercent!! }.average(),
                    observedAccuracyPercent = hits * 100.0 / group.size
                )
            }
        }
        return Summary(
            totalForecasts = forecasts.size,
            verifiedSettled = verified.size,
            correct = correct,
            accuracyPercent = if (verified.isEmpty()) null else correct * 100.0 / verified.size,
            unverifiedSettled = forecasts.count { it.isSettled && !it.ownerVerified },
            pending = forecasts.count { !it.isSettled },
            calibration = calibration
        )
    }

    fun encodeForecasts(items: List<Forecast>): String = items.joinToString("\n") { item ->
        listOf(
            item.id.toString(), enc(item.category), enc(item.inputSnapshot), enc(item.forecast),
            item.confidencePercent?.toString().orEmpty(), enc(item.source), enc(item.appliedRuleIds),
            item.createdAt.toString(), enc(item.actual), item.settledAt.toString(),
            item.ownerVerified.toString(), enc(item.errorReason)
        ).joinToString("|")
    }

    fun decodeForecasts(raw: String): List<Forecast> = raw.lineSequence()
        .filter { it.isNotBlank() }
        .mapNotNull { line ->
            runCatching {
                val p = line.split("|")
                require(p.size == 12)
                Forecast(
                    id = p[0].toLong(), category = dec(p[1]), inputSnapshot = dec(p[2]),
                    forecast = dec(p[3]), confidencePercent = p[4].takeIf { it.isNotBlank() }?.toDouble(),
                    source = dec(p[5]), appliedRuleIds = dec(p[6]), createdAt = p[7].toLong(),
                    actual = dec(p[8]), settledAt = p[9].toLong(), ownerVerified = p[10].toBooleanStrict(),
                    errorReason = dec(p[11])
                )
            }.getOrNull()
        }.toList()

    fun encodeRules(items: List<Rule>): String = items.joinToString("\n") { item ->
        listOf(
            item.id.toString(), enc(item.category), enc(item.condition), enc(item.action),
            item.enabled.toString(), item.createdAt.toString(), item.testedCases.toString(),
            item.correctCases.toString()
        ).joinToString("|")
    }

    fun decodeRules(raw: String): List<Rule> = raw.lineSequence()
        .filter { it.isNotBlank() }
        .mapNotNull { line ->
            runCatching {
                val p = line.split("|")
                require(p.size == 8)
                Rule(
                    id = p[0].toLong(), category = dec(p[1]), condition = dec(p[2]),
                    action = dec(p[3]), enabled = p[4].toBooleanStrict(),
                    createdAt = p[5].toLong(), testedCases = p[6].toInt(), correctCases = p[7].toInt()
                ).also { require(it.testedCases >= 0 && it.correctCases in 0..it.testedCases) }
            }.getOrNull()
        }.toList()
}
