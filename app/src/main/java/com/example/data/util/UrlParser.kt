package com.example.data.util

import java.net.URI

data class ParsedUrlResult(
    val urls: List<String>,
    val cleanedTrackingCount: Int
)

object UrlParser {

    private val URL_CANDIDATE_REGEX = Regex(
        pattern = """https?://[^\s<>"'`]+""",
        option = RegexOption.IGNORE_CASE
    )

    private val TRAILING_NOISE_CHARS = setOf(',', ';', '.', ')', ']', '}', '>', '"', '\'', '!', '?')

    private val TRACKING_EXACT_KEYS = setOf(
        "fbclid",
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
        "si",
        "ref",
        "ref_src",
        "ref_url",
        "spm",
        "vero_id",
        "hsctatracking",
        "_hsenc",
        "_hsmi",
        "mkt_tok",
        "oly_enc_id",
        "oly_anon_id",
        "rb_clickid",
        "wickedid",
        "epik",
        "share_id",
        "share_url",
        "tt_from",
        "is_from_webapp",
        "sender_device",
        "rdid",
        "guccounter",
        "guce_referrer",
        "guce_referrer_sig",
        "ocid",
        "ncid",
        "cmpid",
        "icid",
        "s_cid",
        "zanpid",
        "irclickid",
        "awc",
        "tracking_id",
        "trk",
        "trkcampaign"
    )

    private val TRACKING_KEY_PREFIXES = listOf(
        "utm_",
        "ga_",
        "hsa_",
        "pk_",
        "mtm_",
        "matomo_",
        "icid_",
        "_ga",
        "_gl",
        "sc_",
        "wt."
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

        val seen = LinkedHashSet<String>()
        var cleanedCount = 0

        URL_CANDIDATE_REGEX.findAll(rawText).forEach { match ->
            val cleaned = cleanTrailingPunctuation(match.value)
            val normalized = normalizeIfValid(cleaned)
            if (normalized != null) {
                val finalUrl = if (stripTrackingParams) {
                    val stripped = stripTrackingParameters(normalized)
                    if (stripped != normalized) cleanedCount++
                    stripped
                } else {
                    normalized
                }
                seen.add(finalUrl)
            }
        }
        return ParsedUrlResult(
            urls = seen.toList(),
            cleanedTrackingCount = cleanedCount
        )
    }

    fun stripTrackingParameters(url: String): String {
        val fragmentSplitIndex = url.indexOf('#')
        val baseWithoutFragment = if (fragmentSplitIndex >= 0) url.substring(0, fragmentSplitIndex) else url
        val fragment = if (fragmentSplitIndex >= 0) url.substring(fragmentSplitIndex) else ""

        val querySplitIndex = baseWithoutFragment.indexOf('?')
        if (querySplitIndex < 0) return url

        val basePath = baseWithoutFragment.substring(0, querySplitIndex)
        val rawQuery = baseWithoutFragment.substring(querySplitIndex + 1)
        if (rawQuery.isBlank()) return basePath + fragment

        val keptParams = rawQuery
            .split('&')
            .filter { pair ->
                if (pair.isBlank()) return@filter false
                val key = pair.substringBefore('=').lowercase()
                !isTrackingParamKey(key)
            }

        return if (keptParams.isEmpty()) {
            basePath + fragment
        } else {
            "$basePath?${keptParams.joinToString("&")}$fragment"
        }
    }

    private fun isTrackingParamKey(lowerKey: String): Boolean {
        if (lowerKey in TRACKING_EXACT_KEYS) return true
        return TRACKING_KEY_PREFIXES.any { prefix -> lowerKey.startsWith(prefix) }
    }

    private fun cleanTrailingPunctuation(candidate: String): String {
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

    private fun normalizeIfValid(candidate: String): String? {
        return try {
            val uri = URI(candidate)
            val scheme = uri.scheme?.lowercase() ?: return null
            if (scheme != "http" && scheme != "https") return null
            val host = uri.host?.lowercase() ?: return null
            if (host.isBlank() || !host.contains('.')) return null
            if (host == "localhost" || host == "127.0.0.1" || host == "169.254.169.254") return null

            val normalizedPrefix = "$scheme://$host"
            val rawAfterScheme = candidate.substringAfter("://")
            val hostEndIdx = rawAfterScheme.indexOfFirst { it == '/' || it == '?' || it == '#' || it == ':' }
            if (hostEndIdx == -1) {
                normalizedPrefix
            } else {
                normalizedPrefix + rawAfterScheme.substring(hostEndIdx)
            }
        } catch (_: Exception) {
            null
        }
    }
}
