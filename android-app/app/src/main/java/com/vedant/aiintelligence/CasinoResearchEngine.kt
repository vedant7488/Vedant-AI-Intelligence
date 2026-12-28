package com.vedant.aiintelligence

import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/**
 * Evidence-first casino research foundation.
 *
 * This module does not predict outcomes or treat search snippets as proof.
 * It accepts source-linked claims, checks source-domain eligibility, detects
 * conflicting values, and returns WAIT whenever required evidence is missing.
 * Network fetches are restricted to a small official-source allowlist.
 */
object CasinoResearchEngine {
    enum class SourceKind { PROVIDER_RULEBOOK, REGULATOR, TESTING_LAB, SECONDARY }
    enum class ResearchStatus { SOURCE_SUPPORTED, CONFLICT, INCOMPLETE }

    data class Evidence(
        val claimKey: String,
        val claimValue: String,
        val sourceUrl: String,
        val sourceTitle: String,
        val excerpt: String,
        val sourceKind: SourceKind
    )

    data class ClaimAssessment(
        val key: String,
        val values: List<String>,
        val sourceCount: Int,
        val conflict: Boolean
    )

    data class ResearchReport(
        val game: String,
        val provider: String,
        val variant: String,
        val status: ResearchStatus,
        val claims: List<ClaimAssessment>,
        val missingClaims: List<String>,
        val unsupportedEvidenceCount: Int,
        val decision: String,
        val explanation: String
    )

    data class RetrievedSource(
        val url: String,
        val host: String,
        val title: String,
        val text: String
    )

    private val approvedHosts = mapOf(
        SourceKind.PROVIDER_RULEBOOK to setOf(
            "evolution.com", "playtech.com", "pragmaticplay.com",
            "ezugi.com", "gamesglobal.com"
        ),
        SourceKind.REGULATOR to setOf(
            "gamblingcommission.gov.uk", "mga.org.mt",
            "agco.ca", "gibraltar.gov.gi"
        ),
        SourceKind.TESTING_LAB to setOf(
            "gaminglabs.com", "bmm.com", "eclipsecompliance.com"
        ),
        SourceKind.SECONDARY to emptySet()
    )

    fun isEligibleSource(sourceUrl: String, kind: SourceKind): Boolean {
        val uri = runCatching { URL(sourceUrl) }.getOrNull() ?: return false
        if (!uri.protocol.equals("https", ignoreCase = true)) return false
        val host = uri.host.lowercase(Locale.ROOT).removePrefix("www.")
        return approvedHosts[kind].orEmpty().any { host == it || host.endsWith(".$it") }
    }

    /**
     * Fetches a page only from a pre-approved official host.
     * Call from a background thread. Redirects are disabled so a trusted
     * domain cannot silently forward the request to an untrusted host.
     */
    fun fetchOfficialSource(sourceUrl: String, kind: SourceKind): Result<RetrievedSource> =
        runCatching {
            require(kind != SourceKind.SECONDARY) { "Secondary sources are not eligible for official fetch." }
            require(isEligibleSource(sourceUrl, kind)) { "Source is not on the approved HTTPS allowlist." }
            val url = URL(sourceUrl)
            val connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8_000
                readTimeout = 10_000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "VedantAI-Research/1.0")
                setRequestProperty("Accept", "text/html,text/plain,application/pdf")
            }
            try {
                val code = connection.responseCode
                require(code in 200..299) { "Source returned HTTP $code; redirects and error pages are not accepted." }
                val length = connection.contentLengthLong
                require(length <= MAX_SOURCE_BYTES) { "Source is larger than the 1 MB research limit." }
                val bytes = connection.inputStream.use { input ->
                    val out = java.io.ByteArrayOutputStream()
                    val buffer = ByteArray(8192)
                    var total = 0
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        require(total <= MAX_SOURCE_BYTES) { "Source exceeded the 1 MB research limit." }
                        out.write(buffer, 0, count)
                    }
                    out.toByteArray()
                }
                val raw = bytes.toString(Charsets.UTF_8)
                val title = Regex("(?is)<title[^>]*>(.*?)</title>").find(raw)
                    ?.groupValues?.get(1)?.let(::stripMarkup)?.take(200).orEmpty()
                    .ifBlank { url.host }
                val text = stripMarkup(raw).take(MAX_EXTRACTED_CHARS)
                require(text.isNotBlank()) { "No readable text was extracted from this source." }
                RetrievedSource(sourceUrl, url.host, title, text)
            } finally {
                connection.disconnect()
            }
        }

    fun assess(
        game: String,
        provider: String,
        variant: String,
        requiredClaimKeys: Set<String>,
        evidence: List<Evidence>
    ): ResearchReport {
        require(game.isNotBlank() && provider.isNotBlank() && variant.isNotBlank())
        require(requiredClaimKeys.isNotEmpty())
        val eligible = evidence.filter { item ->
            item.claimKey.isNotBlank() && item.claimValue.isNotBlank() &&
                item.sourceTitle.isNotBlank() && item.excerpt.isNotBlank() &&
                isEligibleSource(item.sourceUrl, item.sourceKind)
        }
        val unsupported = evidence.size - eligible.size
        val claims = requiredClaimKeys.sorted().map { key ->
            val matching = eligible.filter { it.claimKey == key }
            val values = matching.map { it.claimValue.trim() }.distinct()
            ClaimAssessment(
                key = key,
                values = values,
                sourceCount = matching.map { URL(it.sourceUrl).host.lowercase(Locale.ROOT) }.distinct().size,
                conflict = values.size > 1
            )
        }
        val missing = claims.filter { it.values.isEmpty() }.map { it.key }
        val conflict = claims.any { it.conflict }
        val status = when {
            conflict -> ResearchStatus.CONFLICT
            missing.isNotEmpty() -> ResearchStatus.INCOMPLETE
            else -> ResearchStatus.SOURCE_SUPPORTED
        }
        val explanation = when (status) {
            ResearchStatus.CONFLICT -> "Trusted sources disagree. Resolve the exact provider/variant rule before using this research."
            ResearchStatus.INCOMPLETE -> "Required claims are missing. Collect provider rulebook and relevant regulator/testing evidence."
            ResearchStatus.SOURCE_SUPPORTED -> "Every required claim has at least one eligible source. This is source support, not proof of a predictive edge."
        }
        return ResearchReport(
            game, provider, variant, status, claims, missing, unsupported,
            decision = "WAIT",
            explanation = explanation
        )
    }

    private fun stripMarkup(value: String): String =
        value.replace(Regex("(?is)<script[^>]*>.*?</script>"), " ")
            .replace(Regex("(?is)<style[^>]*>.*?</style>"), " ")
            .replace(Regex("(?i)<br\\s*/?>|</p>|</div>|</li>|</tr>"), "\n")
            .replace(Regex("(?is)<[^>]+>"), " ")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace(Regex("[\\t ]+"), " ")
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()

    private const val MAX_SOURCE_BYTES = 1_048_576
    private const val MAX_EXTRACTED_CHARS = 80_000
}
