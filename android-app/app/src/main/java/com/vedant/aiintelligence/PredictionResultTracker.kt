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
        val isCorrect: Boolean get() = isSettled &&
            PredictionResultTracker.canonicalOutcome(category, forecast).equals(PredictionResultTracker.canonicalOutcome(category, actual), ignoreCase = true)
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
        entry.isCorrect -> "WIN"
        else -> "LOSS"
    }

    /** Group categories case-insensitively while retaining a readable category label. */
    fun categorySummaries(entries: List<Entry>): List<CategorySummary> =
        entries.groupBy { it.category.trim().lowercase(java.util.Locale.ROOT) }
            .map { (_, group) ->
                val settled = group.filter { it.isSettled }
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
        val normalizedForecast = canonicalOutcome(category, forecast)
        val nextId = maxOf(now, (entries.maxOfOrNull { it.id } ?: 0L) + 1L)
        return (entries + Entry(nextId, category.trim(), normalizedForecast, createdAt = now)).takeLast(500)
    }

    fun settleById(entries: List<Entry>, id: Long, actual: String, now: Long): List<Entry> {
        require(actual.isNotBlank()) { "Actual result enter karein." }
        require(actual.length <= 120) { "Result bahut lamba hai." }
        val index = entries.indexOfFirst { it.id == id && !it.isSettled }
        require(index >= 0) { "Selected forecast pending nahi hai. List refresh karke dobara try karein." }
        val normalizedActual = canonicalOutcome(entries[index].category, actual)
        return entries.toMutableList().also {
            it[index] = it[index].copy(actual = normalizedActual, settledAt = now)
        }
    }

    fun settleLatest(entries: List<Entry>, actual: String, now: Long): List<Entry> {
        val latest = entries.lastOrNull { !it.isSettled }
            ?: throw IllegalArgumentException("Koi pending forecast nahi hai. Pehle forecast save karein.")
        return settleById(entries, latest.id, actual, now)
    }

    /** Normalize only known Andar Bahar side aliases; never guess other games' vocabularies. */
    private fun canonicalOutcome(category: String, value: String): String {
        val normalizedCategory = category.trim().uppercase(java.util.Locale.ROOT)
        val normalizedValue = value.trim().uppercase(java.util.Locale.ROOT)
            .replace(Regex("[^A-Z0-9]+"), " ").trim()
        if (!normalizedCategory.contains("ANDAR") && !normalizedCategory.contains("BAHAR")) return normalizedValue
        return when (normalizedValue) {
            "ANDAR", "ANDAR SIDE", "ANDAR WINS", "ANDAR SIDE WON", "ANDAR SIDE WINS" -> "ANDAR"
            "BAHAR", "BAHAR SIDE", "BAHAR WINS", "BAHAR SIDE WON", "BAHAR SIDE WINS" -> "BAHAR"
            else -> value.trim()
        }
    }

    fun summary(entries: List<Entry>): Summary {
        val settled = entries.filter { it.isSettled }
        val correct = settled.count { it.isCorrect }
        return Summary(entries.size, settled.size, correct,
            if (settled.isEmpty()) null else correct * 100.0 / settled.size)
    }
}
