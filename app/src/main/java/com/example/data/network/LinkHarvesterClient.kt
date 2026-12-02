package com.example.data.network

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

enum class HarvestSourceType(val label: String) {
    SITEMAP_INDEX("Sitemap Index"),
    XML_SITEMAP("XML Sitemap"),
    RSS_ATOM_FEED("RSS / Atom Feed"),
    HTML_PAGE("Webpage Links"),
    PLAIN_TEXT("Text List")
}

data class HarvestResult(
    val seedUrl: String,
    val sourceType: HarvestSourceType,
    val urls: List<String>,
    val childSitemapsScanned: Int = 0,
    val truncated: Boolean = false
)

sealed interface HarvestOutcome {
    data class Success(val result: HarvestResult) : HarvestOutcome
    data class Error(val message: String) : HarvestOutcome
}

/**
 * High-speed URL Harvester Engine.
 * Discovers and extracts archivable URLs from XML Sitemaps, nested Sitemap Indexes,
 * RSS/Atom feeds, plain-text link lists, or live HTML webpages with domain/path filtering.
 */
class LinkHarvesterClient(
    private val httpClient: OkHttpClient = defaultHttpClient()
) {

    suspend fun harvest(
        rawSeedUrl: String,
        sameDomainOnly: Boolean = true,
        pathFilter: String = "",
        maxUrls: Int = DEFAULT_MAX_URLS,
        onProgress: ((String) -> Unit)? = null
    ): HarvestOutcome = withContext(Dispatchers.IO) {
        val normalizedSeed = normalizeSeedUrl(rawSeedUrl)
            ?: return@withContext HarvestOutcome.Error("Enter a valid website, sitemap.xml, or RSS feed URL.")

        val seedHost = normalizedSeed.toHttpUrlOrNull()?.host?.lowercase()
        val effectiveLimit = maxUrls.coerceIn(10, ABSOLUTE_MAX_URLS)

        try {
            onProgress?.invoke("Fetching $normalizedSeed…")
            val primary = fetchDocument(normalizedSeed)
                ?: return@withContext HarvestOutcome.Error("Empty response from $normalizedSeed")

            val discovered = LinkedHashSet<String>()
            var childCount = 0
            var truncated = false
            val detectedType = detectSourceType(primary.contentType, primary.body, primary.finalUrl)

            when (detectedType) {
                HarvestSourceType.SITEMAP_INDEX -> {
                    val childSitemaps = extractXmlLocUrls(primary.body)
                        .filter { it.startsWith("http://", true) || it.startsWith("https://", true) }
                        .take(MAX_CHILD_SITEMAPS)

                    for ((idx, childUrl) in childSitemaps.withIndex()) {
                        if (discovered.size >= effectiveLimit) {
                            truncated = true
                            break
                        }
                        onProgress?.invoke("Scanning child sitemap ${idx + 1}/${childSitemaps.size}…")
                        val childDoc = runCatching { fetchDocument(childUrl) }.getOrNull() ?: continue
                        childCount++
                        val childUrls = extractXmlLocUrls(childDoc.body)
                        for (candidate in childUrls) {
                            if (discovered.size >= effectiveLimit) {
                                truncated = true
                                break
                            }
                            addIfMatching(
                                target = discovered,
                                rawUrl = candidate,
                                baseUrl = childDoc.finalUrl,
                                seedHost = seedHost,
                                sameDomainOnly = sameDomainOnly,
                                pathFilter = pathFilter
                            )
                        }
                    }
                }

                HarvestSourceType.XML_SITEMAP -> {
                    val xmlUrls = extractXmlLocUrls(primary.body)
                    for (candidate in xmlUrls) {
                        if (discovered.size >= effectiveLimit) {
                            truncated = true
                            break
                        }
                        addIfMatching(
                            target = discovered,
                            rawUrl = candidate,
                            baseUrl = primary.finalUrl,
                            seedHost = seedHost,
                            sameDomainOnly = sameDomainOnly,
                            pathFilter = pathFilter
                        )
                    }
                }

                HarvestSourceType.RSS_ATOM_FEED -> {
                    val feedUrls = extractFeedUrls(primary.body)
                    for (candidate in feedUrls) {
                        if (discovered.size >= effectiveLimit) {
                            truncated = true
                            break
                        }
                        addIfMatching(
                            target = discovered,
                            rawUrl = candidate,
                            baseUrl = primary.finalUrl,
                            seedHost = seedHost,
                            sameDomainOnly = sameDomainOnly,
                            pathFilter = pathFilter
                        )
                    }
                }

                HarvestSourceType.HTML_PAGE -> {
                    val htmlUrls = extractHtmlLinks(primary.body, primary.finalUrl)
                    for (candidate in htmlUrls) {
                        if (discovered.size >= effectiveLimit) {
                            truncated = true
                            break
                        }
                        addIfMatching(
                            target = discovered,
                            rawUrl = candidate,
                            baseUrl = primary.finalUrl,
                            seedHost = seedHost,
                            sameDomainOnly = sameDomainOnly,
                            pathFilter = pathFilter
                        )
                    }
                }

                HarvestSourceType.PLAIN_TEXT -> {
                    val plainUrls = PLAIN_URL_REGEX.findAll(primary.body).map { it.value }.toList()
                    for (candidate in plainUrls) {
                        if (discovered.size >= effectiveLimit) {
                            truncated = true
                            break
                        }
                        addIfMatching(
                            target = discovered,
                            rawUrl = candidate,
                            baseUrl = primary.finalUrl,
                            seedHost = seedHost,
                            sameDomainOnly = sameDomainOnly,
                            pathFilter = pathFilter
                        )
                    }
                }
            }

            HarvestOutcome.Success(
                HarvestResult(
                    seedUrl = primary.finalUrl,
                    sourceType = detectedType,
                    urls = discovered.toList(),
                    childSitemapsScanned = childCount,
                    truncated = truncated
                )
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (ioe: IOException) {
            HarvestOutcome.Error(ioe.message ?: "Network error while fetching URL.")
        } catch (e: Exception) {
            HarvestOutcome.Error(e.message ?: "Unable to parse links from target URL.")
        }
    }

    private data class FetchedDoc(
        val finalUrl: String,
        val contentType: String,
        val body: String
    )

    private fun fetchDocument(url: String): FetchedDoc? {
        val request = Request.Builder()
            .url(url)
            .get()
            .header("Accept", "application/xml, text/xml, application/rss+xml, text/html, text/plain, */*;q=0.8")
            .header("User-Agent", USER_AGENT)
            .build()

        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code} from ${response.request.url.host}")
            }
            val bodySource = response.body ?: return null
            val contentType = response.header("Content-Type").orEmpty()
            // Cap read size to 4 MB to avoid OOM on massive uncompressed sitemaps
            val limitedBytes = bodySource.source().let { src ->
                src.request(MAX_BODY_BYTES)
                val buffer = src.buffer
                val takeCount = minOf(buffer.size, MAX_BODY_BYTES)
                buffer.clone().readByteArray(takeCount)
            }
            return FetchedDoc(
                finalUrl = response.request.url.toString(),
                contentType = contentType,
                body = limitedBytes.toString(Charsets.UTF_8)
            )
        }
    }

    companion object {
        private const val USER_AGENT = "WaybackBatch-Android/2.0 (LinkHarvester)"
        private const val DEFAULT_MAX_URLS = 2_500
        private const val ABSOLUTE_MAX_URLS = 5_000
        private const val MAX_CHILD_SITEMAPS = 8
        private const val MAX_BODY_BYTES = 4L * 1024L * 1024L

        private val XML_LOC_REGEX = Regex(
            pattern = "<loc[^>]*>\\s*(?:<!\\[CDATA\\[)?\\s*([^<\\]]+?)\\s*(?:]]>)?\\s*</loc>",
            options = setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        private val RSS_LINK_TAG_REGEX = Regex(
            pattern = "<link[^>]*>\\s*(?:<!\\[CDATA\\[)?\\s*(https?://[^<\\]\\s]+)\\s*(?:]]>)?\\s*</link>",
            options = setOf(RegexOption.IGNORE_CASE)
        )
        private val ATOM_LINK_HREF_REGEX = Regex(
            pattern = "<link[^>]*\\bhref\\s*=\\s*[\"'](https?://[^\"']+)[\"'][^>]*>",
            options = setOf(RegexOption.IGNORE_CASE)
        )
        private val HTML_HREF_REGEX = Regex(
            pattern = "<a\\b[^>]*?\\bhref\\s*=\\s*(?:\"([^\"]+)\"|'([^']+)'|([^\\s>\"']+))",
            options = setOf(RegexOption.IGNORE_CASE)
        )
        private val PLAIN_URL_REGEX = Regex(
            pattern = "https?://[^\\s<>\"'\\])]+",
            options = setOf(RegexOption.IGNORE_CASE)
        )
        private val IGNORED_EXTENSIONS = setOf(
            ".jpg", ".jpeg", ".png", ".gif", ".webp", ".svg", ".ico",
            ".css", ".js", ".woff", ".woff2", ".ttf", ".eot", ".mp4", ".mp3", ".webm"
        )

        fun normalizeSeedUrl(raw: String): String? {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return null
            val candidate = if (trimmed.contains("://")) trimmed else "https://$trimmed"
            val parsed = candidate.toHttpUrlOrNull() ?: return null
            if (parsed.scheme != "https" && parsed.scheme != "http") return null
            return parsed.toString()
        }

        fun detectSourceType(contentType: String, body: String, url: String): HarvestSourceType {
            val sample = body.take(4096).lowercase()
            val ct = contentType.lowercase()
            val lowerUrl = url.lowercase()

            if (sample.contains("<sitemapindex")) return HarvestSourceType.SITEMAP_INDEX
            if (sample.contains("<urlset") && sample.contains("<loc")) return HarvestSourceType.XML_SITEMAP
            if (sample.contains("<rss") || sample.contains("<feed") || ct.contains("rss") || ct.contains("atom")) {
                return HarvestSourceType.RSS_ATOM_FEED
            }
            if ((ct.contains("xml") || lowerUrl.endsWith(".xml")) && sample.contains("<loc")) {
                return HarvestSourceType.XML_SITEMAP
            }
            if (ct.contains("html") || sample.contains("<html") || sample.contains("<a ") || sample.contains("<!doctype html")) {
                return HarvestSourceType.HTML_PAGE
            }
            return HarvestSourceType.PLAIN_TEXT
        }

        fun extractXmlLocUrls(xml: String): List<String> {
            return XML_LOC_REGEX.findAll(xml)
                .map { unescapeXmlEntities(it.groupValues[1].trim()) }
                .filter { it.isNotBlank() }
                .toList()
        }

        fun extractFeedUrls(xml: String): List<String> {
            val out = LinkedHashSet<String>()
            RSS_LINK_TAG_REGEX.findAll(xml).forEach {
                out.add(unescapeXmlEntities(it.groupValues[1].trim()))
            }
            ATOM_LINK_HREF_REGEX.findAll(xml).forEach {
                val tag = it.value.lowercase()
                if (!tag.contains("rel=\"self\"") && !tag.contains("rel='self'")) {
                    out.add(unescapeXmlEntities(it.groupValues[1].trim()))
                }
            }
            return out.toList()
        }

        fun extractHtmlLinks(html: String, baseUrl: String): List<String> {
            val baseHttpUrl = baseUrl.toHttpUrlOrNull()
            val out = LinkedHashSet<String>()
            HTML_HREF_REGEX.findAll(html).forEach { match ->
                val rawHref = (match.groupValues[1].ifEmpty {
                    match.groupValues[2].ifEmpty { match.groupValues[3] }
                }).trim()
                if (rawHref.isEmpty() ||
                    rawHref.startsWith("#") ||
                    rawHref.startsWith("javascript:", true) ||
                    rawHref.startsWith("mailto:", true) ||
                    rawHref.startsWith("tel:", true) ||
                    rawHref.startsWith("data:", true)
                ) {
                    return@forEach
                }
                val resolved = baseHttpUrl?.resolve(unescapeXmlEntities(rawHref))?.newBuilder()
                    ?.fragment(null)
                    ?.build()
                    ?.toString()
                    ?: rawHref
                if (resolved.startsWith("http://", true) || resolved.startsWith("https://", true)) {
                    out.add(resolved)
                }
            }
            return out.toList()
        }

        internal fun addIfMatching(
            target: MutableSet<String>,
            rawUrl: String,
            baseUrl: String,
            seedHost: String?,
            sameDomainOnly: Boolean,
            pathFilter: String
        ) {
            val cleaned = unescapeXmlEntities(rawUrl.trim())
            val parsed = cleaned.toHttpUrlOrNull()
                ?: baseUrl.toHttpUrlOrNull()?.resolve(cleaned)
                ?: return
            if (parsed.scheme != "http" && parsed.scheme != "https") return

            val withoutFragment = parsed.newBuilder().fragment(null).build()
            val urlString = withoutFragment.toString()
            val pathLower = withoutFragment.encodedPath.lowercase()
            if (IGNORED_EXTENSIONS.any { pathLower.endsWith(it) }) return

            if (sameDomainOnly && !seedHost.isNullOrBlank()) {
                val host = withoutFragment.host.lowercase()
                val rootSeed = seedHost.removePrefix("www.")
                val rootHost = host.removePrefix("www.")
                if (rootHost != rootSeed && !rootHost.endsWith(".$rootSeed")) {
                    return
                }
            }

            val filter = pathFilter.trim()
            if (filter.isNotEmpty() && !urlString.contains(filter, ignoreCase = true)) {
                return
            }

            target.add(urlString)
        }

        private fun unescapeXmlEntities(input: String): String = input
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")

        private fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .retryOnConnectionFailure(true)
            .build()
    }
}
