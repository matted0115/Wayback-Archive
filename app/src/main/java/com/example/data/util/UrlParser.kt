package com.example.data.util

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

data class ParsedUrlResult(
    val urls: List<String>,
    val cleanedTrackingCount: Int
)

object UrlParser {

    /**
     * Matches every http:// or https:// candidate without crossing into a subsequent
     * http:// or https:// scheme (handles comma-joined, semicolon-joined, newline-separated,
     * comma-space-separated, quoted CSV, and mixed free-form text seamlessly).
     */
    private val URL_CANDIDATE_REGEX = Regex(
        pattern = """https?://(?:(?!https?://)[^\s<>"'`])+""",
        option = RegexOption.IGNORE_CASE
    )

    private val TRAILING_NOISE_CHARS = setOf(',', ';', '.', ')', ']', '}', '>', '"', '\'', '!', '?')

    /**
     * Strictly unambiguous ad/analytics tracking parameter keys.
     * Generic keys (id, p, q, s, t, v, page, cat, ref, etc.) and path segments
     * (including Bengali/Unicode and long percent-encoded %E0%A6%... sequences)
     * are NEVER modified.
     */
    private val TRACKING_EXACT_KEYS = setOf(
        "fbclid",
        "fb_action_ids",
        "fb_action_types",
        "fb_source",
        "fb_ref",
        "gclid",
        "gbraid",
        "wbraid",
        "dclid",
        "msclkid",
        "twclid",
        "yclid",
        "mc_cid",
        "mc_eid",
        "igshid",
        "igsh",
        "hsctatracking",
        "_hsenc",
        "_hsmi",
        "mkt_tok",
        "oly_enc_id",
        "oly_anon_id",
        "rb_clickid",
        "wickedid",
        "epik",
        "tt_from",
        "is_from_webapp",
        "sender_device",
        "guccounter",
        "guce_referrer",
        "guce_referrer_sig",
        "zanpid",
        "irclickid",
        "vero_id",
        "ref_src",
        "ref_url",
        "ga_source",
        "ga_medium",
        "ga_term",
        "ga_content",
        "ga_campaign",
        "ga_place"
    )

    private val TRACKING_KEY_PREFIXES = listOf(
        "utm_",
        "hsa_",
        "pk_",
        "mtm_",
        "matomo_",
        "_ga",
        "_gl"
    )

    /**
     * Hosts where the `si` query parameter is strictly a share-tracking identifier.
     */
    private val SHARE_SI_HOSTS = setOf(
        "youtube.com",
        "www.youtube.com",
        "m.youtube.com",
        "youtu.be",
        "music.youtube.com",
        "open.spotify.com"
    )

    fun extractUrls(
        rawText: String,
        stripTrackingParams: Boolean = false
    ): List<String> = extractUrlsDetailed(rawText, stripTrackingParams).urls

    fun extractUrlsDetailed(
        rawText: String,
        stripTrackingParams: Boolean = false
    ): ParsedUrlResult {
        if (rawText.isBlank()) return ParsedUrlResult(emptyList(), 0)

        // Remove UTF-8/UTF-16 BOM and normalize line breaks cleanly
        val sanitizedInput = rawText
            .removePrefix("\uFEFF")
            .replace("\r\n", "\n")
            .replace('\r', '\n')

        val seen = LinkedHashSet<String>()
        var cleanedCount = 0

        URL_CANDIDATE_REGEX.findAll(sanitizedInput).forEach { match ->
            val cleanedCandidate = cleanTrailingDelimiters(match.value)
            val validated = validateAndPreserveUrl(cleanedCandidate) ?: return@forEach

            val finalUrl = if (stripTrackingParams) {
                val stripped = stripTrackingParametersSafely(validated)
                if (stripped != validated) cleanedCount++
                stripped
            } else {
                validated
            }

            seen.add(finalUrl)
        }

        return ParsedUrlResult(
            urls = seen.toList(),
            cleanedTrackingCount = cleanedCount
        )
    }

    /**
     * Removes ONLY unambiguous tracking query parameters strictly between `?` and `#`.
     * - Scheme, host, port, path (including Bengali Unicode or long %E0%A6%... sequences),
     *   and `#fragment` are preserved byte-for-byte.
     * - Surviving query parameters are preserved verbatim without re-encoding or altering values.
     * - If the cleaned result fails URL validation for any reason, returns the untouched original URL.
     */
    fun stripTrackingParametersSafely(url: String): String {
        val fragmentIndex = url.indexOf('#')
        val beforeFragment = if (fragmentIndex >= 0) url.substring(0, fragmentIndex) else url
        val fragment = if (fragmentIndex >= 0) url.substring(fragmentIndex) else ""

        val queryIndex = beforeFragment.indexOf('?')
        if (queryIndex < 0) return url

        val basePart = beforeFragment.substring(0, queryIndex)
        val rawQuery = beforeFragment.substring(queryIndex + 1)
        if (rawQuery.isBlank()) return url

        val host = url.toHttpUrlOrNull()?.host?.lowercase().orEmpty()
        val pairs = rawQuery.split('&')
        var removedAny = false

        val keptPairs = ArrayList<String>(pairs.size)
        for (pair in pairs) {
            if (pair.isEmpty()) continue
            val rawKey = pair.substringBefore('=')
            val keyLower = rawKey.lowercase()
            if (isUnambiguousTrackingParam(keyLower, host)) {
                removedAny = true
            } else {
                keptPairs.add(pair)
            }
        }

        if (!removedAny) return url

        val candidate = if (keptPairs.isEmpty()) {
            basePart + fragment
        } else {
            "$basePart?${keptPairs.joinToString("&")}$fragment"
        }

        // Safety net: never emit a corrupted URL
        return if (candidate.toHttpUrlOrNull() != null) candidate else url
    }

    private fun isUnambiguousTrackingParam(lowerKey: String, lowerHost: String): Boolean {
        if (lowerKey.isEmpty()) return false
        // Never treat purely numeric or percent-encoded keys as tracking params
        if (lowerKey.all { it.isDigit() } || lowerKey.contains('%')) return false
        if (lowerKey in TRACKING_EXACT_KEYS) return true
        if (TRACKING_KEY_PREFIXES.any { prefix -> lowerKey.startsWith(prefix) }) return true
        if (lowerKey == "si" && lowerHost in SHARE_SI_HOSTS) return true
        return false
    }

    private fun cleanTrailingDelimiters(candidate: String): String {
        var result = candidate.trim()
        while (result.isNotEmpty()) {
            val last = result.last()
            if (last == ')' && hasBalancedParentheses(result)) break
            if (last in TRAILING_NOISE_CHARS) {
                result = result.dropLast(1)
            } else {
                break
            }
        }
        return result
    }

    private fun hasBalancedParentheses(url: String): Boolean {
        val openCount = url.count { it == '(' }
        val closeCount = url.count { it == ')' }
        return openCount >= closeCount
    }

    /**
     * Validates URL with WHATWG-compatible OkHttp HttpUrl parser (fully supporting
     * Bengali / Unicode / long percent-encoded paths) while preserving the user's exact URL
     * string (only normalizing scheme & host case for clean deduplication).
     */
    private fun validateAndPreserveUrl(candidate: String): String? {
        val parsed = candidate.toHttpUrlOrNull() ?: return null
        val scheme = parsed.scheme.lowercase()
        if (scheme != "http" && scheme != "https") return null

        val host = parsed.host.lowercase()
        if (host.isBlank() || !host.contains('.')) return null
        if (host == "localhost" || host == "127.0.0.1" || host == "169.254.169.254") return null

        val rawAfterScheme = candidate.substringAfter("://", missingDelimiterValue = "")
        if (rawAfterScheme.isEmpty()) return null
        val authorityEndIdx = rawAfterScheme.indexOfFirst { it == '/' || it == '?' || it == '#' }
        val rawAuthority = if (authorityEndIdx == -1) rawAfterScheme else rawAfterScheme.substring(0, authorityEndIdx)
        val rawTail = if (authorityEndIdx == -1) "" else rawAfterScheme.substring(authorityEndIdx)

        val normalizedAuthority = rawAuthority.lowercase()
        return "$scheme://$normalizedAuthority$rawTail"
    }
}
