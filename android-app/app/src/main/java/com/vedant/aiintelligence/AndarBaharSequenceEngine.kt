package com.vedant.aiintelligence

/**
 * Sequence statistics for Andar-Bahar shorthand history.
 *
 * A/B observations are treated as historical data, not as proof of a next-round
 * edge. The smoothed transition split is a descriptive estimate only. A
 * production forecast must remain disabled until walk-forward validation and
 * probability calibration are implemented and pass against a baseline.
 */
object AndarBaharSequenceEngine {
    data class Analysis(
        val sampleSize: Int,
        val andarCount: Int,
        val baharCount: Int,
        val andarFrequencyPercent: Double,
        val baharFrequencyPercent: Double,
        val latestSide: Char,
        val latestStreak: Int,
        val transitionsFromLatest: Int,
        val estimatedNextAndarPercent: Double,
        val estimatedNextBaharPercent: Double,
        val forecastValidated: Boolean,
        val status: String
    )

    /**
     * Accepts compact strings (AAABB) or separated values (A B A, A,B,A).
     * Only A=Andar and B=Bahar are accepted; no OCR guessing is performed here.
     */
    fun analyze(rawSequence: String): Result<Analysis> = runCatching {
        require(rawSequence.isNotBlank()) { "A/B history is empty." }
        val compact = rawSequence.filterNot { it.isWhitespace() || it == ',' || it == ';' || it == '|' }
            .uppercase(java.util.Locale.ROOT)
        require(compact.length >= 2) { "At least 2 verified A/B results are required." }
        require(compact.length <= 100_000) { "Maximum history size is 100,000 results." }
        require(compact.all { it == 'A' || it == 'B' }) {
            "Invalid history. Use A=Andar and B=Bahar only."
        }

        val andar = compact.count { it == 'A' }
        val bahar = compact.length - andar
        val latest = compact.last()
        val streak = compact.reversed().takeWhile { it == latest }.length

        var fromLatest = 0
        var nextAndar = 0
        var nextBahar = 0
        for (i in 0 until compact.lastIndex) {
            if (compact[i] == latest) {
                fromLatest++
                if (compact[i + 1] == 'A') nextAndar++ else nextBahar++
            }
        }

        // Laplace-smoothed conditional transition frequencies. These are
        // descriptive historical estimates, not calibrated win probabilities.
        val denominator = fromLatest + 2.0
        val andarEstimate = (nextAndar + 1.0) / denominator * 100.0
        val baharEstimate = (nextBahar + 1.0) / denominator * 100.0

        Analysis(
            sampleSize = compact.length,
            andarCount = andar,
            baharCount = bahar,
            andarFrequencyPercent = andar * 100.0 / compact.length,
            baharFrequencyPercent = bahar * 100.0 / compact.length,
            latestSide = latest,
            latestStreak = streak,
            transitionsFromLatest = fromLatest,
            estimatedNextAndarPercent = andarEstimate,
            estimatedNextBaharPercent = baharEstimate,
            forecastValidated = false,
            status = "HISTORICAL ESTIMATE ONLY — next-round forecast is not validated."
        )
    }
}
