package com.example.data.network

import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.CacheControl
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

sealed interface CdxLookupResult {
    val queryUrl: String

    data class Archived(
        override val queryUrl: String,
        val latestTimestamp: String,
        val snapshotUrl: String,
        val httpStatusCode: String,
        val mimeType: String,
        val formattedDate: String
    ) : CdxLookupResult

    data class NotArchived(
        override val queryUrl: String
    ) : CdxLookupResult

    data class Error(
        override val queryUrl: String,
        val message: String
    ) : CdxLookupResult
}

/**
 * Queries the official Internet Archive Wayback CDX Server API
 * (`https://web.archive.org/cdx/search/cdx`) to verify whether one or many URLs
 * have ever been archived before, returning the latest snapshot timestamp & link.
 */
class CdxApiClient {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .dispatcher(
            Dispatcher().apply {
                maxRequests = 12
                maxRequestsPerHost = 6
            }
        )
        .connectionPool(ConnectionPool(8, 60, TimeUnit.SECONDS))
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val moshi: Moshi = Moshi.Builder().build()
    private val rowListType = Types.newParameterizedType(
        List::class.java,
        Types.newParameterizedType(List::class.java, String::class.java)
    )
    private val cdxAdapter = moshi.adapter<List<List<String>>>(rowListType)

    suspend fun lookupSingle(url: String): CdxLookupResult = withContext(Dispatchers.IO) {
        val requestUrl = CDX_ENDPOINT.toHttpUrl()
            .newBuilder()
            .addQueryParameter("url", url)
            .addQueryParameter("output", "json")
            .addQueryParameter("limit", "-1")
            .addQueryParameter("fastLatest", "true")
            .addQueryParameter("fl", "timestamp,original,statuscode,mimetype")
            .build()

        val request = Request.Builder()
            .url(requestUrl)
            .get()
            .cacheControl(CacheControl.FORCE_NETWORK)
            .header("Accept", "application/json")
            .header("User-Agent", USER_AGENT)
            .build()

        var attempt = 0
        while (attempt < 2) {
            attempt++
            try {
                client.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (response.code == 429 && attempt < 2) {
                        val waitSec = response.header("Retry-After")?.trim()?.toLongOrNull()?.coerceIn(2L, 12L) ?: 4L
                        delay(waitSec * 1_000L)
                        return@use
                    }
                    if (!response.isSuccessful) {
                        return@withContext CdxLookupResult.Error(
                            queryUrl = url,
                            message = "CDX server returned HTTP ${response.code}"
                        )
                    }
                    return@withContext parseCdxJsonResponse(rawBody = body, queryUrl = url)
                }
            } catch (e: IOException) {
                if (attempt >= 2) {
                    return@withContext CdxLookupResult.Error(
                        queryUrl = url,
                        message = "Network error: ${e.localizedMessage ?: "unable to reach CDX server"}"
                    )
                }
                delay(1_500L)
            }
        }
        CdxLookupResult.Error(queryUrl = url, message = "CDX lookup interrupted")
    }

    suspend fun lookupBatch(
        urls: List<String>,
        maxConcurrency: Int = 4,
        onProgress: suspend (completed: Int, total: Int, latestResult: CdxLookupResult) -> Unit
    ): List<CdxLookupResult> = coroutineScope {
        if (urls.isEmpty()) return@coroutineScope emptyList()
        val semaphore = Semaphore(maxConcurrency.coerceIn(1, 6))
        var completedCount = 0
        val lock = Any()

        urls.map { url ->
            async(Dispatchers.IO) {
                val result = semaphore.withPermit {
                    lookupSingle(url)
                }
                val doneNow = synchronized(lock) {
                    completedCount++
                    completedCount
                }
                onProgress(doneNow, urls.size, result)
                result
            }
        }.awaitAll()
    }

    internal fun parseCdxJsonResponse(rawBody: String, queryUrl: String): CdxLookupResult {
        val trimmed = rawBody.trim()
        if (trimmed.isEmpty() || trimmed == "[]") {
            return CdxLookupResult.NotArchived(queryUrl)
        }

        val rows = runCatching { cdxAdapter.fromJson(trimmed) }.getOrNull()
            ?: return CdxLookupResult.Error(queryUrl, "Unexpected CDX response format")

        // CDX JSON format: row[0] = header ["timestamp","original","statuscode","mimetype"], row[1..] = records
        if (rows.size < 2) {
            return CdxLookupResult.NotArchived(queryUrl)
        }

        val header = rows[0]
        val record = rows.last()
        val tsIdx = header.indexOf("timestamp").takeIf { it >= 0 } ?: 0
        val origIdx = header.indexOf("original").takeIf { it >= 0 } ?: 1
        val codeIdx = header.indexOf("statuscode").takeIf { it >= 0 } ?: 2
        val mimeIdx = header.indexOf("mimetype").takeIf { it >= 0 } ?: 3

        val timestamp = record.getOrNull(tsIdx)?.trim().orEmpty()
        if (timestamp.isEmpty()) {
            return CdxLookupResult.NotArchived(queryUrl)
        }
        val original = record.getOrNull(origIdx)?.trim().takeUnless { it.isNullOrEmpty() } ?: queryUrl
        val statusCode = record.getOrNull(codeIdx)?.trim().orEmpty().ifEmpty { "200" }
        val mimeType = record.getOrNull(mimeIdx)?.trim().orEmpty()

        return CdxLookupResult.Archived(
            queryUrl = queryUrl,
            latestTimestamp = timestamp,
            snapshotUrl = "$WAYBACK_WEB_BASE_URL/$timestamp/$original",
            httpStatusCode = statusCode,
            mimeType = mimeType,
            formattedDate = formatWaybackTimestamp(timestamp)
        )
    }

    internal fun formatWaybackTimestamp(timestamp: String): String {
        if (timestamp.length < 14) return timestamp
        return runCatching {
            val parser = SimpleDateFormat("yyyyMMddHHmmss", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
                isLenient = false
            }
            val parsed = parser.parse(timestamp.take(14)) ?: return timestamp
            val out = SimpleDateFormat("MMM d, yyyy · HH:mm", Locale.getDefault())
            out.format(parsed)
        }.getOrDefault(timestamp)
    }

    companion object {
        private const val CDX_ENDPOINT = "https://web.archive.org/cdx/search/cdx"
        private const val WAYBACK_WEB_BASE_URL = "https://web.archive.org/web"
        private const val USER_AGENT = "WaybackBatch-Android/1.0 (CDX)"
    }
}
