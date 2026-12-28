package com.vedant.aiintelligence

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

/**
 * Free/public Yahoo Finance research adapter for Indian NSE/BSE equities.
 * This supplies a sourced snapshot and historical technical calculations;
 * it is research, not a validated BUY/SELL prediction.
 */
object StockSymbolResearchEngine {
    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 12_000
    private const val MAX_RESPONSE_CHARS = 2_000_000

    data class Report(
        val requestedQuery: String,
        val symbol: String,
        val companyName: String,
        val exchange: String,
        val currency: String,
        val currentPrice: Double?,
        val previousClose: Double?,
        val dayChangePercent: Double?,
        val marketTimeEpochSeconds: Long?,
        val technical: StockOptionsAnalysisEngine.Report,
        val source: String,
        val dataNote: String
    )

    fun research(query: String): Result<Report> = runCatching {
        val clean = query.trim()
        require(clean.isNotEmpty() && clean.length <= 80) { "Stock name ya NSE/BSE symbol enter karein." }
        val match = resolveIndianSymbol(clean)
        val symbol = match.first
        val company = match.second
        val exchange = match.third
        val source = "Yahoo Finance public chart endpoint"
        val encoded = URLEncoder.encode(symbol, "UTF-8")
        val url = URL("https://query1.finance.yahoo.com/v8/finance/chart/$encoded?range=6mo&interval=1d")
        val json = getJson(url)
        val chart = json.optJSONObject("chart") ?: error("Market source response invalid.")
        if (!chart.isNull("error")) error(chart.optJSONObject("error")?.optString("description") ?: "Market data unavailable.")
        val result = chart.optJSONArray("result")?.optJSONObject(0) ?: error("Is symbol ke liye market history nahi mili.")
        val meta = result.optJSONObject("meta") ?: JSONObject()
        val quote = result.optJSONObject("indicators")?.optJSONArray("quote")?.optJSONObject(0)
            ?: error("OHLC history unavailable.")
        val opens = quote.optJSONArray("open") ?: error("Open prices unavailable.")
        val highs = quote.optJSONArray("high") ?: error("High prices unavailable.")
        val lows = quote.optJSONArray("low") ?: error("Low prices unavailable.")
        val closes = quote.optJSONArray("close") ?: error("Close prices unavailable.")
        val volumes = quote.optJSONArray("volume")
        val candles = (0 until minOf(opens.length(), highs.length(), lows.length(), closes.length())).mapNotNull { i ->
            if (opens.isNull(i) || highs.isNull(i) || lows.isNull(i) || closes.isNull(i)) null
            else {
                val o = opens.optDouble(i, Double.NaN)
                val h = highs.optDouble(i, Double.NaN)
                val l = lows.optDouble(i, Double.NaN)
                val c = closes.optDouble(i, Double.NaN)
                val v = volumes?.optDouble(i, 0.0) ?: 0.0
                if (listOf(o, h, l, c, v).all { it.isFinite() } && o > 0 && h > 0 && l > 0 && c > 0 && v >= 0)
                    StockOptionsAnalysisEngine.Candle(o, h, l, c, v) else null
            }
        }
        val technical = StockOptionsAnalysisEngine.analyze(candles).getOrThrow()
        val current = meta.optDouble("regularMarketPrice", Double.NaN).takeIf { it.isFinite() && it > 0 }
            ?: technical.lastClose
        val previous = meta.optDouble("chartPreviousClose", Double.NaN).takeIf { it.isFinite() && it > 0 }
            ?: meta.optDouble("previousClose", Double.NaN).takeIf { it.isFinite() && it > 0 }
        val change = if (previous != null && previous > 0) ((current - previous) / previous) * 100.0 else null
        Report(
            requestedQuery = clean,
            symbol = meta.optString("symbol").ifBlank { symbol },
            companyName = meta.optString("longName").ifBlank { meta.optString("shortName").ifBlank { company } },
            exchange = meta.optString("fullExchangeName").ifBlank { exchange },
            currency = meta.optString("currency").ifBlank { "Currency unavailable" },
            currentPrice = current,
            previousClose = previous,
            dayChangePercent = change,
            marketTimeEpochSeconds = meta.optLong("regularMarketTime").takeIf { it > 0 },
            technical = technical,
            source = source,
            dataNote = "Public-source snapshot; may be delayed, incomplete or rate-limited. Verify exchange quote before decisions. Indicators describe historical data and do not forecast guaranteed future prices."
        )
    }

    private fun resolveIndianSymbol(query: String): Triple<String, String, String> {
        val normalized = query.uppercase(Locale.US).replace(" ", "")
        if (normalized.endsWith(".NS") || normalized.endsWith(".BO")) {
            return Triple(normalized, normalized.substringBefore('.'), if (normalized.endsWith(".NS")) "NSE" else "BSE")
        }
        val searchUrl = URL("https://query1.finance.yahoo.com/v1/finance/search?q=${URLEncoder.encode(query, "UTF-8")}&quotesCount=12&newsCount=0")
        val root = getJson(searchUrl)
        val quotes = root.optJSONArray("quotes") ?: error("Stock/company search result nahi mila.")
        for (i in 0 until quotes.length()) {
            val item = quotes.optJSONObject(i) ?: continue
            if (!item.optString("quoteType").equals("EQUITY", true)) continue
            val symbol = item.optString("symbol").uppercase(Locale.US)
            val exchange = item.optString("exchange")
            if (symbol.endsWith(".NS") || exchange == "NSI") {
                return Triple(if (symbol.endsWith(".NS")) symbol else "$symbol.NS",
                    item.optString("longname").ifBlank { item.optString("shortname").ifBlank { query } }, "NSE")
            }
            if (symbol.endsWith(".BO") || exchange == "BSE") {
                return Triple(if (symbol.endsWith(".BO")) symbol else "$symbol.BO",
                    item.optString("longname").ifBlank { item.optString("shortname").ifBlank { query } }, "BSE")
            }
        }
        val ticker = normalized
        require(ticker.matches(Regex("[A-Z0-9&_-]{1,30}"))) {
            "Indian NSE/BSE listing match nahi mila. Company name ya ticker dobara check karein."
        }
        return Triple("$ticker.NS", ticker, "NSE (default lookup)")
    }

    private fun getJson(url: URL): JSONObject {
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
            if (status !in 200..299) throw java.io.IOException("Public market source HTTP $status")
            require(body.length <= MAX_RESPONSE_CHARS) { "Market response exceeded safe size limit." }
            return JSONObject(body)
        } finally {
            connection.disconnect()
        }
    }
}
