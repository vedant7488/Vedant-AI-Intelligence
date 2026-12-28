package com.vedant.aiintelligence

import java.net.URLEncoder

/**
 * Safe search URL builder. Actual web results are provided by the selected
 * search provider in the user's browser; this app does not crawl or index the web.
 */
object UniversalSearchEngine {
    enum class Provider { GOOGLE, BING, DUCKDUCKGO }
    enum class Category { WEB, NEWS, STOCKS, COMPANY }

    fun buildUrl(query: String, provider: Provider, category: Category): String {
        require(query.isNotBlank()) { "Search query cannot be empty." }
        val refined = when (category) {
            Category.WEB -> query.trim()
            Category.NEWS -> "${query.trim()} latest news"
            Category.STOCKS -> "${query.trim()} stock share price market"
            Category.COMPANY -> "${query.trim()} company profile financials"
        }
        val encoded = URLEncoder.encode(refined, "UTF-8")
        return when (provider) {
            Provider.GOOGLE -> when (category) {
                Category.NEWS -> "https://www.google.com/search?tbm=nws&q=$encoded"
                else -> "https://www.google.com/search?q=$encoded"
            }
            Provider.BING -> when (category) {
                Category.NEWS -> "https://www.bing.com/news/search?q=$encoded"
                else -> "https://www.bing.com/search?q=$encoded"
            }
            Provider.DUCKDUCKGO -> "https://duckduckgo.com/?q=$encoded"
        }
    }
}
