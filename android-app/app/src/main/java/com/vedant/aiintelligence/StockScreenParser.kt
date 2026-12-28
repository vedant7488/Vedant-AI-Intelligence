package com.vedant.aiintelligence

/**
 * Conservative parser for text captured from a stock/options screen.
 * It only accepts explicitly labelled values; OCR text is not treated as verified market data.
 */
object StockScreenParser {
    private const val MAX_OCR_CHARS = 20_000
    private const val MAX_PARSED_VALUE = 1.0e100

    data class Parsed(
        val candle: StockOptionsAnalysisEngine.Candle?,
        val option: StockOptionsAnalysisEngine.OptionSnapshot?,
        val notes: List<String>
    )

    fun parse(raw: String): Result<Parsed> = runCatching {
        require(raw.isNotBlank()) { "Pehle stock chart ya option-chain screen ka scan karein." }
        require(raw.length <= MAX_OCR_CHARS) { "OCR text bahut lamba hai. Screen dobara scan karein." }
        val text = raw.replace(",", "").replace("₹", "").replace("％", "%")

        fun value(label: String): Double? {
            val match = Regex("(?i)\\b" + Regex.escape(label) + "\\s*[:=]?\\s*(-?\\d+(?:\\.\\d+)?)").find(text)
            return match?.groupValues?.get(1)?.toDoubleOrNull()
        }
        fun validPrice(v: Double?): Boolean = v != null && v.isFinite() && v > 0.0 && v <= MAX_PARSED_VALUE
        fun validOi(v: Double?): Boolean = v != null && v.isFinite() && v >= 0.0 && v <= MAX_PARSED_VALUE

        val open = value("Open")
        val high = value("High")
        val low = value("Low")
        val close = value("Close") ?: value("LTP") ?: value("Last Price")
        val allPricesValid = listOf(open, high, low, close).all { validPrice(it) }
        val candle = if (allPricesValid) {
            val o = open!!
            val h = high!!
            val l = low!!
            val c = close!!
            if (h >= maxOf(o, c) && l <= minOf(o, c) && h >= l) {
                StockOptionsAnalysisEngine.Candle(o, h, l, c)
            } else null
        } else null

        val callOi = value("Call OI") ?: value("CE OI")
        val putOi = value("Put OI") ?: value("PE OI")
        val option = if (validOi(callOi) && validOi(putOi)) {
            StockOptionsAnalysisEngine.OptionSnapshot(callOpenInterest = callOi, putOpenInterest = putOi)
        } else null

        val notes = buildList {
            if (candle == null) add("OHLC values missing, invalid or inconsistent. Verify Open, High, Low and Close/LTP manually.")
            if (option == null) add("Call/Put OI not both detected as valid non-negative values. Option-chain metrics unavailable.")
            add("OCR extraction must be checked against the original screen before any decision.")
        }
        Parsed(candle, option, notes)
    }
}
