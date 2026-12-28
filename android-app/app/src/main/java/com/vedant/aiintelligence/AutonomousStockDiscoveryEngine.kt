package com.vedant.aiintelligence

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Free/public-market discovery adapter.
 *
 * Fetches Yahoo Finance public screener lists (day gainers and losers)
 * explicitly for India (region=IN). This is a discovery shortlist, NOT a
 * trading signal. A BUY/SELL decision must wait for validated OHLC history,
 * liquidity checks, news checks and risk controls.
 *
 * Call from a background thread; this method performs blocking network I/O.
 * The public endpoint is unofficial and may change or rate-limit requests.
 */
object AutonomousStockDiscoveryEngine {
    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 12_000
    private const val MAX_RESULTS_PER_LIST = 20
    private const val BASE_URL =
        "https://query1.finance.yahoo.com/v1/finance/screener/predefined/saved"

    enum class ScanGroup { DAY_GAINERS, DAY_LOSERS }

    data class Candidate(
        val symbol: String,
        val name: String,
        val price: Double?,
        val changePercent: Double?,
        val volume: Long?,
        val marketCap: Long?,
        val marketTimeEpochSeconds: Long?,
        val group: ScanGroup,
        val source: String,
        val technicalSummary: String = "Not analysed: historical candles unavailable.",
        val decision: String = "WAIT",
        val decisionReason: String =
            "Discovery only. Validate current OHLC history, liquidity, news and risk before any BUY/SELL view."
    )

    data class ScanReport(
        val candidates: List<Candidate>,
        val scannedAtEpochMillis: Long,
        val sourceNote: String,
        val warnings: List<String>
    )

    fun discover(): Result<ScanReport> = runCatching {
        val warnings = mutableListOf<String>()
        val all = mutableListOf<Candidate>()
        listOf(
            "day_gainers" to ScanGroup.DAY_GAINERS,
            "day_losers" to ScanGroup.DAY_LOSERS
        ).forEach { (screenId, group) ->
            try {
                all += fetchScreen(screenId, group)
            } catch (error: Exception) {
                warnings += "$screenId unavailable: ${error.message ?: "request failed"}"
            }
        }
        if (all.isEmpty() && warnings.size == 2) {
            throw java.io.IOException("Both public stock discovery screens failed; retry may help.")
        }
        val unique = all.distinctBy { it.symbol.uppercase() }
        // Limit history requests to the first eight candidates.
        val analysed = unique.mapIndexed { index, candidate ->
            if (index < 8) enrichWithDailyHistory(candidate) else candidate
        }
        ScanReport(
            candidates = analysed,
            scannedAtEpochMillis = System.currentTimeMillis(),
            sourceNote = "Yahoo Finance predefined day_gainers/day_losers screens requested with region=IN and lang=en-IN. Results must still be checked for NSE/BSE exchange and symbol suffix. Endpoint is unofficial, may change or rate-limit; values are market snapshots, not guaranteed real-time.",
            warnings = warnings
        )
    }

    private fun enrichWithDailyHistory(candidate: Candidate): Candidate {
        val encoded = java.net.URLEncoder.encode(candidate.symbol, "UTF-8")
        val url = URL("https://query1.finance.yahoo.com/v8/finance/chart/$encoded?range=3mo&interval=1d")
        val connection = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "VedantAIIntelligence/1.0 (Android)")
        }
        return try {
            val status = connection.responseCode
            check(status in 200..299) { "History HTTP $status" }
            val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val chart = JSONObject(body).optJSONObject("chart")
            check(chart != null && chart.isNull("error")) { "History source returned an error" }
            val result = chart.optJSONArray("result")?.optJSONObject(0) ?: error("No daily history")
            val quote = result.optJSONObject("indicators")?.optJSONArray("quote")?.optJSONObject(0)
                ?: error("No OHLC series")
            val opens = quote.optJSONArray("open") ?: error("Open series missing")
            val highs = quote.optJSONArray("high") ?: error("High series missing")
            val lows = quote.optJSONArray("low") ?: error("Low series missing")
            val closes = quote.optJSONArray("close") ?: error("Close series missing")
            val volumes = quote.optJSONArray("volume")
            val candles = (0 until minOf(opens.length(), highs.length(), lows.length(), closes.length())).mapNotNull { i ->
                if (opens.isNull(i) || highs.isNull(i) || lows.isNull(i) || closes.isNull(i)) null
                else {
                    val o = opens.optDouble(i, Double.NaN)
                    val h = highs.optDouble(i, Double.NaN)
                    val l = lows.optDouble(i, Double.NaN)
                    val close = closes.optDouble(i, Double.NaN)
                    val volume = volumes?.optLong(i, 0L)?.toDouble() ?: 0.0
                    if (listOf(o, h, l, close).all { it.isFinite() && it > 0.0 }) StockOptionsAnalysisEngine.Candle(o, h, l, close, volume) else null
                }
            }
            val report = StockOptionsAnalysisEngine.analyze(candles).getOrThrow()
            candidate.copy(technicalSummary = "Daily candles: ${report.candlesUsed}; trend: ${report.trend}; RSI14: ${report.rsi14?.let { String.format(java.util.Locale.US, "%.1f", it) } ?: "n/a"}; SMA20: ${report.sma20?.let { String.format(java.util.Locale.US, "%.2f", it) } ?: "n/a"}; support/resistance: ${String.format(java.util.Locale.US, "%.2f / %.2f", report.supportEstimate, report.resistanceEstimate)}. ${report.riskNote}")
        } catch (error: Exception) {
            candidate.copy(technicalSummary = "Historical analysis unavailable: ${error.message ?: "source error"}")
        } finally {
            connection.disconnect()
        }
    }
    private fun fetchScreen(screenId: String, group: ScanGroup): List<Candidate> {
        val url = URL("$BASE_URL?formatted=false&region=IN&lang=en-IN&scrIds=$screenId&count=$MAX_RESULTS_PER_LIST")
        val connection = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "VedantAIIntelligence/1.0 (Android)")
        }
        try {
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            check(status in 200..299) { "HTTP $status" }
            val root = JSONObject(body)
            val results = root.optJSONObject("finance")
                ?.optJSONArray("result") ?: error("Screener response has no finance.result")
            if (results.length() == 0) return emptyList()
            val quotes = results.optJSONObject(0)?.optJSONArray("quotes")
                ?: error("Screener response has no quotes")
            val output = mutableListOf<Candidate>()
            for (index in 0 until minOf(quotes.length(), MAX_RESULTS_PER_LIST)) {
                val item = quotes.optJSONObject(index) ?: continue
                val symbol = item.optString("symbol").trim()
                if (symbol.isBlank()) continue
                output += Candidate(
                    symbol = symbol,
                    name = item.optString("shortName").ifBlank {
                        item.optString("longName").ifBlank { symbol }
                    },
                    price = item.optDouble("regularMarketPrice").takeIf { it.isFinite() && it > 0.0 },
                    changePercent = item.optDouble("regularMarketChangePercent")
                        .takeIf { it.isFinite() },
                    volume = item.optLong("regularMarketVolume").takeIf { it > 0L },
                    marketCap = item.optLong("marketCap").takeIf { it > 0L },
                    marketTimeEpochSeconds = item.optLong("regularMarketTime").takeIf { it > 0L },
                    group = group,
                    source = url.toString()
                )
            }
            return output
        } finally {
            connection.disconnect()
        }
    }
}
