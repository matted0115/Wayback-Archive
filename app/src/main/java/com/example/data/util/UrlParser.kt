package com.example.data.util

import java.net.URI

object UrlParser {

    private val URL_CANDIDATE_REGEX = Regex(
        pattern = """https?://[^\s<>"'`]+""",
        option = RegexOption.IGNORE_CASE
    )

    private val TRAILING_NOISE_CHARS = setOf(',', ';', '.', ')', ']', '}', '>', '"', '\'', '!', '?')

    fun extractUrls(rawText: String): List<String> {
        if (rawText.isBlank()) return emptyList()

        val seen = LinkedHashSet<String>()
        URL_CANDIDATE_REGEX.findAll(rawText).forEach { match ->
            val cleaned = cleanTrailingPunctuation(match.value)
            val normalized = normalizeIfValid(cleaned)
            if (normalized != null) {
                seen.add(normalized)
            }
        }
        return seen.toList()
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
            if (host.isBlank() || !host.contains('.') && host != "localhost") return null
            // Block local loopback / link-local targets to keep SPN2 queue strictly public web URLs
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
