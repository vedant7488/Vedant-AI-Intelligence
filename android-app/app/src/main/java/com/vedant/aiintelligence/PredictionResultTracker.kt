package com.vedant.aiintelligence

import java.net.URLDecoder
import java.net.URLEncoder

/**
 * Local forecast/result ledger. A forecast is only a recorded estimate;
 * it is not a prediction model and does not verify external game results.
 */
object PredictionResultTracker {
    data class Entry(
        val id: Long,
        val category: String,
        val forecast: String,
        val actual: String = "",
        val createdAt: Long,
        val settledAt: Long = 0L
    ) {
        val isSettled: Boolean get() = actual.isNotBlank()
        val isVerifiable: Boolean get() = isSettled && (!PredictionResultTracker.isAndarBahar(category) ||
            (PredictionResultTracker.comparableOutcome(category, forecast) in setOf("ANDAR", "BAHAR") &&
                PredictionResultTracker.comparableOutcome(category, actual) in setOf("ANDAR", "BAHAR")))
        val isCorrect: Boolean get() = isVerifiable && if (PredictionResultTracker.isAndarBahar(category)) {
            PredictionResultTracker.comparableOutcome(category, forecast) in setOf("ANDAR", "BAHAR") &&
                PredictionResultTracker.comparableOutcome(category, actual) in setOf("ANDAR", "BAHAR") &&
                PredictionResultTracker.comparableOutcome(category, forecast) == PredictionResultTracker.comparableOutcome(category, actual)
        } else {
            PredictionResultTracker.comparableOutcome(category, forecast) == PredictionResultTracker.comparableOutcome(category, actual)
        }
    }

    data class Summary(val total: Int, val settled: Int, val correct: Int, val accuracyPercent: Double?)
    data class CategorySummary(
        val category: String,
        val total: Int,
        val settled: Int,
        val correct: Int,
        val accuracyPercent: Double?
    )

    /** Exact label comparison only; pending records are never counted as correct or incorrect. */
    fun outcomeLabel(entry: Entry): String = when {
        !entry.isSettled -> "PENDING"
        !entry.isVerifiable -> "UNVERIFIED"
        entry.isCorrect -> "CORRECT"
        else -> "INCORRECT"
    }

    /** Group categories case-insensitively while retaining a readable category label. */
    fun categorySummaries(entries: List<Entry>): List<CategorySummary> =
        entries.groupBy { it.category.trim().lowercase(java.util.Locale.ROOT) }
            .map { (_, group) ->
                val settled = group.filter { it.isVerifiable }
                val correct = settled.count { it.isCorrect }
                CategorySummary(
                    category = group.first().category.trim(),
                    total = group.size,
                    settled = settled.size,
                    correct = correct,
                    accuracyPercent = if (settled.isEmpty()) null else correct * 100.0 / settled.size
                )
            }
            .sortedBy { it.category.lowercase(java.util.Locale.ROOT) }

    private fun isAndarBahar(category: String): Boolean =
        category.trim().replace(Regex("[ _-]"), "").equals("ANDARBAHAR", ignoreCase = true)

    /** Canonicalize this game's two valid outcomes; never let unrelated labels settle it. */
    private fun comparableOutcome(category: String, value: String): String =
        if (!isAndarBahar(category)) value.trim().uppercase(java.util.Locale.ROOT)
        else when (value.trim().uppercase(java.util.Locale.ROOT)) {
            "A", "ANDAR" -> "ANDAR"
            "B", "BAHAR" -> "BAHAR"
            else -> "INVALID"
        }

    private fun validatedOutcome(category: String, value: String, message: String): String {
        val trimmed = value.trim()
        require(trimmed.isNotBlank()) { message }
        if (isAndarBahar(category)) {
            return when (trimmed.uppercase(java.util.Locale.ROOT)) {
                "A", "ANDAR" -> "ANDAR"
                "B", "BAHAR" -> "BAHAR"
                else -> throw IllegalArgumentException("Andar-Bahar result sirf ANDAR ya BAHAR ho sakta hai.")
            }
        }
        return trimmed
    }

    private fun enc(value: String): String =
        URLEncoder.encode(value, "UTF-8")

    private fun dec(value: String): String =
        URLDecoder.decode(value, "UTF-8")

    fun decode(raw: String): List<Entry> = raw.lineSequence().filter { it.isNotBlank() }.mapNotNull { line ->
        runCatching {
            val p = line.split("|")
            require(p.size == 6)
            Entry(p[0].toLong(), dec(p[1]), dec(p[2]), dec(p[3]), p[4].toLong(), p[5].toLong())
        }.getOrNull()
    }.toList()

    fun encode(entries: List<Entry>): String = entries.joinToString("\n") {
        listOf(it.id, enc(it.category), enc(it.forecast), enc(it.actual), it.createdAt, it.settledAt).joinToString("|")
    }

    fun add(entries: List<Entry>, category: String, forecast: String, now: Long): List<Entry> {
        require(category.isNotBlank() && forecast.isNotBlank()) { "Game category aur forecast dono required hain." }
        require(category.length <= 80 && forecast.length <= 120) { "Input bahut lamba hai." }
        val safeForecast = validatedOutcome(category, forecast, "Forecast required hai.")
        val nextId = maxOf(now, (entries.maxOfOrNull { it.id } ?: 0L) + 1L)
        return (entries + Entry(nextId, category.trim(), safeForecast, createdAt = now)).takeLast(500)
    }

    fun settleById(entries: List<Entry>, id: Long, actual: String, now: Long): List<Entry> {
        require(actual.isNotBlank()) { "Actual result enter karein." }
        require(actual.length <= 120) { "Result bahut lamba hai." }
        val index = entries.indexOfFirst { it.id == id && !it.isSettled }
        require(index >= 0) { "Selected forecast pending nahi hai. List refresh karke dobara try karein." }
        val safeActual = validatedOutcome(entries[index].category, actual, "Actual result enter karein.")
        return entries.toMutableList().also {
            it[index] = it[index].copy(actual = safeActual, settledAt = now)
        }
    }

    fun settleLatest(entries: List<Entry>, actual: String, now: Long): List<Entry> {
        val latest = entries.lastOrNull { !it.isSettled }
            ?: throw IllegalArgumentException("Koi pending forecast nahi hai. Pehle forecast save karein.")
        return settleById(entries, latest.id, actual, now)
    }

    fun summary(entries: List<Entry>): Summary {
        val settled = entries.filter { it.isVerifiable }
        val correct = settled.count { it.isCorrect }
        return Summary(entries.size, settled.size, correct,
            if (settled.isEmpty()) null else correct * 100.0 / settled.size)
    }
}
