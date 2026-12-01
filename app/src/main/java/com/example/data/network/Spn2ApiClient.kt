package com.example.data.network

import com.example.data.model.S3Credentials
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.CacheControl
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class Spn2SubmitResponse(
    @Json(name = "url") val url: String? = null,
    @Json(name = "job_id") val jobId: String? = null,
    @Json(name = "status") val status: String? = null,
    @Json(name = "status_ext") val statusExt: String? = null,
    @Json(name = "message") val message: String? = null
)

@JsonClass(generateAdapter = true)
data class Spn2Counters(
    @Json(name = "embeds") val embeds: Int? = null,
    @Json(name = "outlinks") val outlinks: Int? = null
)

@JsonClass(generateAdapter = true)
data class Spn2StatusResponse(
    @Json(name = "status") val status: String? = null,
    @Json(name = "job_id") val jobId: String? = null,
    @Json(name = "original_url") val originalUrl: String? = null,
    @Json(name = "timestamp") val timestamp: String? = null,
    @Json(name = "status_ext") val statusExt: String? = null,
    @Json(name = "message") val message: String? = null,
    @Json(name = "exception") val exception: String? = null,
    @Json(name = "http_status") val httpStatus: Int? = null,
    @Json(name = "duration_sec") val durationSec: Double? = null,
    @Json(name = "screenshot") val screenshot: String? = null,
    @Json(name = "counters") val counters: Spn2Counters? = null
)

@JsonClass(generateAdapter = true)
data class Spn2BatchJobsWrapper(
    @Json(name = "jobs") val jobs: List<Spn2StatusResponse>? = null
)

@JsonClass(generateAdapter = true)
data class Spn2UserStatusResponse(
    @Json(name = "available") val available: Int? = null,
    @Json(name = "processing") val processing: Int? = null,
    @Json(name = "daily_captures") val dailyCaptures: Int? = null,
    @Json(name = "daily_captures_limit") val dailyCapturesLimit: Int? = null,
    @Json(name = "status") val status: String? = null,
    @Json(name = "message") val message: String? = null
)

@JsonClass(generateAdapter = true)
data class Spn2SystemStatusResponse(
    @Json(name = "status") val status: String? = null,
    @Json(name = "recent_captures") val recentCaptures: Int? = null,
    @Json(name = "message") val message: String? = null
)

@JsonClass(generateAdapter = true)
data class WaybackAvailabilityResponse(
    @Json(name = "url") val url: String? = null,
    @Json(name = "archived_snapshots") val archivedSnapshots: WaybackArchivedSnapshots? = null
)

@JsonClass(generateAdapter = true)
data class WaybackArchivedSnapshots(
    @Json(name = "closest") val closest: WaybackClosestSnapshot? = null
)

@JsonClass(generateAdapter = true)
data class WaybackClosestSnapshot(
    @Json(name = "status") val status: String? = null,
    @Json(name = "available") val available: Boolean? = null,
    @Json(name = "url") val url: String? = null,
    @Json(name = "timestamp") val timestamp: String? = null
)

data class Spn2UserSlotStatus(
    val available: Int?,
    val processing: Int?,
    val dailyCaptures: Int?,
    val dailyCapturesLimit: Int?
)

data class Spn2SystemStatus(
    val status: String,
    val recentCaptures: Int?,
    val message: String?,
    val isHealthy: Boolean
)

data class ServerTaskSnapshot(
    val jobId: String,
    val originalUrl: String,
    val status: String,
    val snapshotUrl: String? = null,
    val screenshotUrl: String? = null,
    val timestamp: String? = null,
    val embedsCount: Int = 0,
    val outlinksCount: Int = 0,
    val durationSec: Double? = null,
    val errorDetail: String? = null
)

data class ServerLiveOverview(
    val userSlots: Spn2UserSlotStatus?,
    val systemStatus: Spn2SystemStatus?,
    val recentTasks: List<ServerTaskSnapshot>,
    val refreshedAtMs: Long,
    val errorMessage: String? = null
)

data class Spn2AvailabilitySnapshot(
    val snapshotUrl: String,
    val timestamp: String
)

sealed interface Spn2SubmitResult {
    data class Accepted(val jobId: String) : Spn2SubmitResult
    data class AlreadyCapturedRecently(val message: String) : Spn2SubmitResult
    data class SessionLimitReached(val message: String) : Spn2SubmitResult
    data class DailyLimitReached(val message: String) : Spn2SubmitResult
    data class RateLimited(val retryAfterSeconds: Int?, val message: String) : Spn2SubmitResult
    data class AuthError(val message: String) : Spn2SubmitResult
    data class TransientFailure(val message: String) : Spn2SubmitResult
    data class PermanentFailure(val message: String) : Spn2SubmitResult
}

sealed interface Spn2PollResult {
    data class Pending(val embedsCount: Int = 0, val outlinksCount: Int = 0) : Spn2PollResult
    data class Success(
        val snapshotUrl: String,
        val timestamp: String,
        val durationSec: Double? = null,
        val screenshotUrl: String? = null
    ) : Spn2PollResult
    data class RateLimited(val retryAfterSeconds: Int?) : Spn2PollResult
    data class TransientFailure(val message: String) : Spn2PollResult
    data class RetryableJobError(val message: String) : Spn2PollResult
    data class PermanentError(val message: String) : Spn2PollResult
}

sealed interface CredentialsVerifyResult {
    data class Valid(val summary: String) : CredentialsVerifyResult
    data class Invalid(val reason: String) : CredentialsVerifyResult
}

class Spn2ApiClient {

    // High-throughput OkHttp pool & dispatcher so parallel burst submits + batched polls
    // never queue behind client-side host limits while reusing keep-alive TLS sockets.
    private val client: OkHttpClient = OkHttpClient.Builder()
        .dispatcher(
            Dispatcher().apply {
                maxRequests = 40
                maxRequestsPerHost = 20
            }
        )
        .connectionPool(ConnectionPool(20, 90, TimeUnit.SECONDS))
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(55, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val moshi: Moshi = Moshi.Builder().build()
    private val submitAdapter = moshi.adapter(Spn2SubmitResponse::class.java)
    private val statusAdapter = moshi.adapter(Spn2StatusResponse::class.java)
    private val statusListAdapter = moshi.adapter<List<Spn2StatusResponse>>(
        Types.newParameterizedType(List::class.java, Spn2StatusResponse::class.java)
    )
    private val batchJobsWrapperAdapter = moshi.adapter(Spn2BatchJobsWrapper::class.java)
    private val statusMapAdapter = moshi.adapter<Map<String, Spn2StatusResponse>>(
        Types.newParameterizedType(Map::class.java, String::class.java, Spn2StatusResponse::class.java)
    )
    private val userStatusAdapter = moshi.adapter(Spn2UserStatusResponse::class.java)
    private val systemStatusAdapter = moshi.adapter(Spn2SystemStatusResponse::class.java)
    private val availabilityAdapter = moshi.adapter(WaybackAvailabilityResponse::class.java)

    suspend fun verifyCredentials(credentials: S3Credentials): CredentialsVerifyResult =
        withContext(Dispatchers.IO) {
            if (!credentials.isConfigured) {
                return@withContext CredentialsVerifyResult.Invalid(
                    "Enter both S3 Access Key and S3 Secret Key."
                )
            }
            if (!credentials.hasValidFormat) {
                return@withContext CredentialsVerifyResult.Invalid(
                    "Invalid key format. Keys must be 8–128 alphanumeric characters (letters, digits, '-', '_')."
                )
            }

            val request = Request.Builder()
                .url("$SPN2_USER_STATUS_URL?_t=${System.currentTimeMillis()}")
                .get()
                .cacheControl(CacheControl.FORCE_NETWORK)
                .header(HEADER_AUTHORIZATION, credentials.toAuthorizationHeader())
                .header(HEADER_ACCEPT, MIME_JSON)
                .header(HEADER_CACHE_CONTROL, NO_CACHE_VALUE)
                .header(HEADER_USER_AGENT, USER_AGENT)
                .build()

            try {
                client.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    when (response.code) {
                        in 200..299 -> {
                            val parsed = runCatching { userStatusAdapter.fromJson(body) }.getOrNull()
                            if (parsed?.status.equals("error", ignoreCase = true)) {
                                CredentialsVerifyResult.Invalid(
                                    parsed?.message ?: "Archive.org rejected the S3 credentials."
                                )
                            } else {
                                val slots = parsed?.available
                                val dailyLeft = if (parsed?.dailyCaptures != null && parsed.dailyCapturesLimit != null) {
                                    (parsed.dailyCapturesLimit - parsed.dailyCaptures).coerceAtLeast(0)
                                } else {
                                    null
                                }
                                val summary = when {
                                    slots != null && dailyLeft != null ->
                                        "Connected · $slots active slots · $dailyLeft daily captures left"
                                    slots != null ->
                                        "Connected to SPN2 · $slots concurrent slots available"
                                    else ->
                                        "Connected to web.archive.org SPN2 API"
                                }
                                CredentialsVerifyResult.Valid(summary)
                            }
                        }
                        401, 403 -> CredentialsVerifyResult.Invalid(
                            "Authentication failed (HTTP ${response.code}). Verify your keys at archive.org/account/s3.php."
                        )
                        429 -> CredentialsVerifyResult.Invalid(
                            "Archive.org rate limit active (HTTP 429). Key format is valid; try verifying again shortly."
                        )
                        else -> CredentialsVerifyResult.Invalid(
                            "SPN2 returned HTTP ${response.code}. Please try again."
                        )
                    }
                }
            } catch (e: IOException) {
                CredentialsVerifyResult.Invalid(
                    "Unable to reach web.archive.org: ${e.localizedMessage ?: "Network error"}"
                )
            }
        }

    /**
     * Pre-flight query with cache-busting `?_t=` timestamp to inspect real-time SPN2 slots.
     */
    suspend fun getUserSlotStatus(credentials: S3Credentials): Spn2UserSlotStatus? =
        withContext(Dispatchers.IO) {
            if (!credentials.isConfigured) return@withContext null

            val request = Request.Builder()
                .url("$SPN2_USER_STATUS_URL?_t=${System.currentTimeMillis()}")
                .get()
                .cacheControl(CacheControl.FORCE_NETWORK)
                .header(HEADER_AUTHORIZATION, credentials.toAuthorizationHeader())
                .header(HEADER_ACCEPT, MIME_JSON)
                .header(HEADER_CACHE_CONTROL, NO_CACHE_VALUE)
                .header(HEADER_USER_AGENT, USER_AGENT)
                .build()

            try {
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@withContext null
                    val body = response.body?.string().orEmpty()
                    val parsed = runCatching { userStatusAdapter.fromJson(body) }.getOrNull()
                        ?: return@withContext null
                    if (parsed.status.equals("error", ignoreCase = true)) return@withContext null
                    Spn2UserSlotStatus(
                        available = parsed.available,
                        processing = parsed.processing,
                        dailyCaptures = parsed.dailyCaptures,
                        dailyCapturesLimit = parsed.dailyCapturesLimit
                    )
                }
            } catch (_: IOException) {
                null
            }
        }

    /**
     * Checks Internet Archive SPN2 global cluster status (`GET /save/status/system`).
     */
    suspend fun getSystemStatus(credentials: S3Credentials): Spn2SystemStatus? =
        withContext(Dispatchers.IO) {
            val builder = Request.Builder()
                .url("$SPN2_SYSTEM_STATUS_URL?_t=${System.currentTimeMillis()}")
                .get()
                .cacheControl(CacheControl.FORCE_NETWORK)
                .header(HEADER_ACCEPT, MIME_JSON)
                .header(HEADER_CACHE_CONTROL, NO_CACHE_VALUE)
                .header(HEADER_USER_AGENT, USER_AGENT)

            if (credentials.isConfigured) {
                builder.header(HEADER_AUTHORIZATION, credentials.toAuthorizationHeader())
            }

            try {
                client.newCall(builder.build()).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    parseSystemStatusResponse(response.code, body)
                }
            } catch (_: IOException) {
                null
            }
        }

    suspend fun submitUrl(
        url: String,
        credentials: S3Credentials,
        captureOutlinks: Boolean,
        skipFirstArchive: Boolean,
        skipRecentlyArchived: Boolean = false,
        captureScreenshot: Boolean = false,
        delayWbAvailability: Boolean = true,
        captureErrorPages: Boolean = true
    ): Spn2SubmitResult = withContext(Dispatchers.IO) {
        if (!credentials.isConfigured) {
            return@withContext Spn2SubmitResult.AuthError("Missing Archive.org S3 credentials.")
        }

        val formBuilder = FormBody.Builder()
            .add("url", url)

        if (captureErrorPages) {
            formBuilder.add("capture_all", "1")
        }
        if (captureScreenshot) {
            // Official SPN2 option: captures a full-page PNG screenshot returned in job status
            formBuilder.add("capture_screenshot", "1")
        }
        if (delayWbAvailability && !captureScreenshot) {
            // Official SPN2 batch optimization: avoids blocking on immediate CDX index publication
            // so server capture slots turn over significantly faster.
            // Automatically bypassed when captureScreenshot is enabled so the PNG indexes immediately
            // and never returns HTTP 404 when previewed or opened right after capture.
            formBuilder.add("delay_wb_availability", "1")
        }
        if (captureOutlinks) {
            formBuilder.add("capture_outlinks", "1")
        } else if (!captureScreenshot) {
            // Prevents slow third-party JS analytics from holding SPN2 slots open for 30+ seconds
            formBuilder.add("js_behavior_timeout", "5")
        }
        if (skipFirstArchive) {
            formBuilder.add("skip_first_archive", "1")
        }
        if (skipRecentlyArchived) {
            // Official SPN2 option: skips full re-capture if an archive already exists within 24h
            formBuilder.add("if_not_archived_within", "1d")
        }

        val request = Request.Builder()
            .url(SPN2_SAVE_URL)
            .post(formBuilder.build())
            .cacheControl(CacheControl.FORCE_NETWORK)
            .header(HEADER_AUTHORIZATION, credentials.toAuthorizationHeader())
            .header(HEADER_ACCEPT, MIME_JSON)
            .header(HEADER_CACHE_CONTROL, NO_CACHE_VALUE)
            .header(HEADER_USER_AGENT, USER_AGENT)
            .build()

        try {
            client.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                val retryAfter = response.header("Retry-After")?.trim()?.toIntOrNull()
                parseSubmitResponse(
                    httpCode = response.code,
                    rawBody = rawBody,
                    retryAfterHeader = retryAfter
                )
            }
        } catch (e: IOException) {
            Spn2SubmitResult.TransientFailure(
                "Network interrupted: ${e.localizedMessage ?: "connection lost"}"
            )
        }
    }

    /**
     * Polls multiple active SPN2 jobs in ONE single HTTP POST request (`POST /save/status`
     * with `job_ids=id1,id2,...`), saving massive network overhead and mobile radio battery.
     * Falls back cleanly if a single job is queried or if the batch endpoint returns partial data.
     */
    suspend fun pollJobStatusesBatch(
        jobIdsToOriginalUrl: Map<String, String>,
        credentials: S3Credentials
    ): Map<String, Spn2PollResult> = withContext(Dispatchers.IO) {
        if (jobIdsToOriginalUrl.isEmpty()) return@withContext emptyMap()
        if (jobIdsToOriginalUrl.size == 1) {
            val (jobId, url) = jobIdsToOriginalUrl.entries.first()
            return@withContext mapOf(jobId to pollJobStatus(jobId, url, credentials))
        }

        val formBody = FormBody.Builder()
            .add("job_ids", jobIdsToOriginalUrl.keys.joinToString(","))
            .build()

        val request = Request.Builder()
            .url(SPN2_STATUS_BASE_URL)
            .post(formBody)
            .cacheControl(CacheControl.FORCE_NETWORK)
            .header(HEADER_AUTHORIZATION, credentials.toAuthorizationHeader())
            .header(HEADER_ACCEPT, MIME_JSON)
            .header(HEADER_CACHE_CONTROL, NO_CACHE_VALUE)
            .header(HEADER_USER_AGENT, USER_AGENT)
            .build()

        try {
            client.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                val retryAfter = response.header("Retry-After")?.trim()?.toIntOrNull()
                if (response.code == 429) {
                    return@withContext jobIdsToOriginalUrl.keys.associateWith {
                        Spn2PollResult.RateLimited(retryAfter)
                    }
                }
                if (response.code in 500..599 || response.code == 408) {
                    return@withContext jobIdsToOriginalUrl.keys.associateWith {
                        Spn2PollResult.TransientFailure("Temporary SPN2 batch status error (HTTP ${response.code})")
                    }
                }
                if (!response.isSuccessful) {
                    // Fallback to individual polling if batch POST isn't accepted, stopping on 429
                    return@withContext pollIndividuallyWithRateGuard(jobIdsToOriginalUrl, credentials)
                }

                val parsedMap = parseBatchStatusResponse(rawBody, jobIdsToOriginalUrl, retryAfter)
                val completeMap = LinkedHashMap<String, Spn2PollResult>(jobIdsToOriginalUrl.size)
                completeMap.putAll(parsedMap)

                // If batch POST omitted any requested job IDs, poll ONLY the missing ones individually
                // so no active job is ever skipped in a tight polling loop!
                val missing = jobIdsToOriginalUrl.filterKeys { it !in completeMap }
                if (missing.isNotEmpty()) {
                    completeMap.putAll(pollIndividuallyWithRateGuard(missing, credentials))
                }
                completeMap
            }
        } catch (e: IOException) {
            val transient = Spn2PollResult.TransientFailure(
                "Batch status interrupted: ${e.localizedMessage ?: "network hiccup"}"
            )
            jobIdsToOriginalUrl.keys.associateWith { transient }
        }
    }

    private suspend fun pollIndividuallyWithRateGuard(
        jobs: Map<String, String>,
        credentials: S3Credentials
    ): Map<String, Spn2PollResult> {
        val results = LinkedHashMap<String, Spn2PollResult>(jobs.size)
        var rateLimitedResult: Spn2PollResult.RateLimited? = null
        for ((jobId, url) in jobs) {
            val activeRl = rateLimitedResult
            if (activeRl != null) {
                results[jobId] = activeRl
                continue
            }
            val single = pollJobStatus(jobId, url, credentials)
            results[jobId] = single
            if (single is Spn2PollResult.RateLimited) {
                rateLimitedResult = single
            }
        }
        return results
    }

    suspend fun pollJobStatus(
        jobId: String,
        originalUrl: String,
        credentials: S3Credentials
    ): Spn2PollResult = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("$SPN2_STATUS_BASE_URL/$jobId?_t=${System.currentTimeMillis()}")
            .get()
            .cacheControl(CacheControl.FORCE_NETWORK)
            .header(HEADER_AUTHORIZATION, credentials.toAuthorizationHeader())
            .header(HEADER_ACCEPT, MIME_JSON)
            .header(HEADER_CACHE_CONTROL, NO_CACHE_VALUE)
            .header(HEADER_USER_AGENT, USER_AGENT)
            .build()

        try {
            client.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                val retryAfter = response.header("Retry-After")?.trim()?.toIntOrNull()
                parsePollResponse(
                    httpCode = response.code,
                    rawBody = rawBody,
                    originalUrl = originalUrl,
                    retryAfterHeader = retryAfter
                )
            }
        } catch (e: IOException) {
            Spn2PollResult.TransientFailure(
                "Status check interrupted: ${e.localizedMessage ?: "network hiccup"}"
            )
        }
    }

    /**
     * Live Server Monitor snapshot: queries user slots, cluster health, and live server state
     * of pending/recent SPN2 jobs concurrently using the user's S3 credentials.
     */
    suspend fun fetchLiveServerOverview(
        recentJobIdsToUrl: Map<String, String>,
        credentials: S3Credentials
    ): ServerLiveOverview = coroutineScope {
        if (!credentials.isConfigured) {
            return@coroutineScope ServerLiveOverview(
                userSlots = null,
                systemStatus = null,
                recentTasks = emptyList(),
                refreshedAtMs = System.currentTimeMillis(),
                errorMessage = "Configure your Archive.org S3 keys to query live SPN2 server status."
            )
        }

        val slotsDeferred = async { getUserSlotStatus(credentials) }
        val systemDeferred = async { getSystemStatus(credentials) }
        val tasksDeferred = async {
            if (recentJobIdsToUrl.isEmpty()) {
                emptyList()
            } else {
                fetchServerTaskSnapshots(recentJobIdsToUrl, credentials)
            }
        }

        val slots = slotsDeferred.await()
        val system = systemDeferred.await()
        val tasks = tasksDeferred.await()

        val errorMsg = if (slots == null && system == null) {
            "Could not reach web.archive.org SPN2 server. Check internet connection or S3 keys."
        } else {
            null
        }

        ServerLiveOverview(
            userSlots = slots,
            systemStatus = system,
            recentTasks = tasks,
            refreshedAtMs = System.currentTimeMillis(),
            errorMessage = errorMsg
        )
    }

    suspend fun lookupSingleServerJob(
        jobId: String,
        credentials: S3Credentials
    ): ServerTaskSnapshot? = withContext(Dispatchers.IO) {
        val cleanId = jobId.trim()
        if (cleanId.isEmpty() || !credentials.isConfigured) return@withContext null

        val request = Request.Builder()
            .url("$SPN2_STATUS_BASE_URL/$cleanId?_t=${System.currentTimeMillis()}")
            .get()
            .cacheControl(CacheControl.FORCE_NETWORK)
            .header(HEADER_AUTHORIZATION, credentials.toAuthorizationHeader())
            .header(HEADER_ACCEPT, MIME_JSON)
            .header(HEADER_CACHE_CONTROL, NO_CACHE_VALUE)
            .header(HEADER_USER_AGENT, USER_AGENT)
            .build()

        try {
            client.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext ServerTaskSnapshot(
                        jobId = cleanId,
                        originalUrl = "",
                        status = "error",
                        errorDetail = "Server returned HTTP ${response.code}"
                    )
                }
                val parsed = runCatching { statusAdapter.fromJson(rawBody) }.getOrNull()
                    ?: return@withContext null
                toServerTaskSnapshot(parsed, fallbackJobId = cleanId, fallbackUrl = "")
            }
        } catch (e: IOException) {
            ServerTaskSnapshot(
                jobId = cleanId,
                originalUrl = "",
                status = "error",
                errorDetail = e.localizedMessage ?: "Network error"
            )
        }
    }

    private suspend fun fetchServerTaskSnapshots(
        jobIdsToUrl: Map<String, String>,
        credentials: S3Credentials
    ): List<ServerTaskSnapshot> = withContext(Dispatchers.IO) {
        val results = mutableListOf<ServerTaskSnapshot>()
        // Batch query up to 25 job IDs at a time via POST /save/status
        jobIdsToUrl.entries.chunked(25).forEach { chunk ->
            val chunkMap = chunk.associate { it.key to it.value }
            val formBody = FormBody.Builder()
                .add("job_ids", chunkMap.keys.joinToString(","))
                .build()

            val request = Request.Builder()
                .url(SPN2_STATUS_BASE_URL)
                .post(formBody)
                .cacheControl(CacheControl.FORCE_NETWORK)
                .header(HEADER_AUTHORIZATION, credentials.toAuthorizationHeader())
                .header(HEADER_ACCEPT, MIME_JSON)
                .header(HEADER_CACHE_CONTROL, NO_CACHE_VALUE)
                .header(HEADER_USER_AGENT, USER_AGENT)
                .build()

            try {
                client.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (response.isSuccessful) {
                        val parsedItems = extractBatchStatusItems(body)
                        parsedItems.forEach { (resolvedId, item) ->
                            val fallbackUrl = chunkMap[resolvedId].orEmpty()
                            results.add(toServerTaskSnapshot(item, resolvedId, fallbackUrl))
                        }
                    }
                }
            } catch (_: IOException) {
                // Skip chunk on transient network error
            }
        }
        results
    }

    private fun toServerTaskSnapshot(
        parsed: Spn2StatusResponse,
        fallbackJobId: String,
        fallbackUrl: String
    ): ServerTaskSnapshot {
        val resolvedJobId = parsed.jobId?.takeIf { it.isNotBlank() } ?: fallbackJobId
        val resolvedUrl = parsed.originalUrl?.takeIf { it.isNotBlank() } ?: fallbackUrl
        val rawStatus = parsed.status?.lowercase(Locale.ROOT)?.ifBlank { "pending" } ?: "pending"
        val ts = parsed.timestamp?.takeIf { it.isNotBlank() }
        val snapUrl = if (rawStatus == "success" && resolvedUrl.isNotBlank()) {
            if (ts != null) "$WAYBACK_WEB_BASE_URL/$ts/$resolvedUrl" else "$WAYBACK_WEB_BASE_URL/$resolvedUrl"
        } else {
            null
        }
        val err = if (rawStatus == "error") {
            friendlyErrorReason(parsed.statusExt, parsed.message ?: parsed.exception, "Server reported failure")
        } else {
            null
        }
        return ServerTaskSnapshot(
            jobId = resolvedJobId,
            originalUrl = resolvedUrl,
            status = rawStatus,
            snapshotUrl = snapUrl,
            screenshotUrl = resolveScreenshotUrl(
                rawScreenshot = parsed.screenshot,
                timestamp = ts,
                originalUrl = resolvedUrl
            ),
            timestamp = ts,
            embedsCount = parsed.counters?.embeds ?: 0,
            outlinksCount = parsed.counters?.outlinks ?: 0,
            durationSec = parsed.durationSec,
            errorDetail = err
        )
    }

    /**
     * Checks the official Wayback Availability API to recover a fresh snapshot when
     * SPN2 reports "same snapshot had been made recently" or when status polling times out
     * despite the capture completing on Archive.org's servers.
     */
    suspend fun checkRecentWaybackSnapshot(
        url: String,
        minTimestampUtcMs: Long
    ): Spn2AvailabilitySnapshot? = withContext(Dispatchers.IO) {
        val requestUrl = WAYBACK_AVAILABILITY_URL.toHttpUrl()
            .newBuilder()
            .addQueryParameter("url", url)
            .build()

        val request = Request.Builder()
            .url(requestUrl)
            .get()
            .cacheControl(CacheControl.FORCE_NETWORK)
            .header(HEADER_ACCEPT, MIME_JSON)
            .header(HEADER_CACHE_CONTROL, NO_CACHE_VALUE)
            .header(HEADER_USER_AGENT, USER_AGENT)
            .build()

        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                val body = response.body?.string().orEmpty()
                parseAvailabilityResponse(body, minTimestampUtcMs)
            }
        } catch (_: IOException) {
            null
        }
    }

    internal fun parseSystemStatusResponse(httpCode: Int, rawBody: String): Spn2SystemStatus {
        if (httpCode !in 200..299) {
            return Spn2SystemStatus(
                status = "degraded",
                recentCaptures = null,
                message = "SPN2 cluster returned HTTP $httpCode",
                isHealthy = false
            )
        }
        val parsed = runCatching { systemStatusAdapter.fromJson(rawBody) }.getOrNull()
        val statusStr = parsed?.status?.trim().orEmpty().ifEmpty { "ok" }
        val healthy = statusStr.equals("ok", ignoreCase = true) ||
            statusStr.equals("up", ignoreCase = true) ||
            statusStr.equals("healthy", ignoreCase = true)
        return Spn2SystemStatus(
            status = statusStr,
            recentCaptures = parsed?.recentCaptures,
            message = parsed?.message?.takeIf { it.isNotBlank() },
            isHealthy = healthy
        )
    }

    private fun extractBatchStatusItems(rawBody: String): List<Pair<String, Spn2StatusResponse>> {
        val trimmed = rawBody.trim()
        if (trimmed.isEmpty()) return emptyList()

        // Shape 1: Bare JSON array `[{"job_id":"...", "status":"..."}, ...]`
        if (trimmed.startsWith("[")) {
            val list = runCatching { statusListAdapter.fromJson(trimmed) }.getOrNull().orEmpty()
            return list.mapNotNull { item ->
                val id = item.jobId?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                id to item
            }
        }

        // Shape 2: Wrapped object `{"jobs": [{"job_id":"...", ...}]}`
        val wrapped = runCatching { batchJobsWrapperAdapter.fromJson(trimmed) }.getOrNull()?.jobs
        if (!wrapped.isNullOrEmpty()) {
            return wrapped.mapNotNull { item ->
                val id = item.jobId?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                id to item
            }
        }

        // Shape 3: Keyed dictionary `{"spn2-abc": {"status":"..."}, ...}`
        val keyedMap = runCatching { statusMapAdapter.fromJson(trimmed) }.getOrNull()
        if (!keyedMap.isNullOrEmpty()) {
            val pairs = keyedMap.entries.mapNotNull { (key, value) ->
                val id = value.jobId?.takeIf { it.isNotBlank() } ?: key.takeIf { it.isNotBlank() }
                    ?: return@mapNotNull null
                if (value.status.isNullOrBlank() && value.timestamp.isNullOrBlank() && value.statusExt.isNullOrBlank()) {
                    return@mapNotNull null
                }
                id to value
            }
            if (pairs.isNotEmpty()) return pairs
        }

        return emptyList()
    }

    internal fun parseBatchStatusResponse(
        rawBody: String,
        jobIdsToOriginalUrl: Map<String, String>,
        retryAfterHeader: Int? = null
    ): Map<String, Spn2PollResult> {
        val trimmed = rawBody.trim()
        if (trimmed.isEmpty()) return emptyMap()

        val extracted = extractBatchStatusItems(trimmed)
        if (extracted.isNotEmpty()) {
            val map = LinkedHashMap<String, Spn2PollResult>(extracted.size)
            for ((jobId, item) in extracted) {
                val origUrl = jobIdsToOriginalUrl[jobId] ?: item.originalUrl.orEmpty()
                map[jobId] = classifyParsedStatus(item, origUrl, retryAfterHeader)
            }
            return map
        }

        // Shape 4: Top-level error object (e.g. `{"status":"error","status_ext":"error:too-many-requests"}`)
        // Return the error for every job in the batch instead of falling back to N individual GETs!
        if (trimmed.startsWith("{")) {
            val topLevel = runCatching { statusAdapter.fromJson(trimmed) }.getOrNull()
            if (topLevel != null && topLevel.status.equals("error", ignoreCase = true)) {
                val ext = topLevel.statusExt?.trim().orEmpty()
                val msg = (topLevel.message ?: topLevel.exception)?.trim().orEmpty()
                val broadcast = if (ext.equals("error:too-many-requests", ignoreCase = true) ||
                    msg.contains("too many requests", ignoreCase = true)
                ) {
                    Spn2PollResult.RateLimited(retryAfterHeader)
                } else {
                    Spn2PollResult.TransientFailure(
                        friendlyErrorReason(ext, msg, "Temporary SPN2 batch status error")
                    )
                }
                return jobIdsToOriginalUrl.keys.associateWith { broadcast }
            }
        }

        return emptyMap()
    }

    internal fun parseSubmitResponse(
        httpCode: Int,
        rawBody: String,
        retryAfterHeader: Int? = null
    ): Spn2SubmitResult {
        val parsed = runCatching { submitAdapter.fromJson(rawBody) }.getOrNull()
        val ext = parsed?.statusExt?.trim().orEmpty()
        val msg = parsed?.message?.trim().orEmpty()
        val combinedLower = "$ext $msg".lowercase(Locale.ROOT)

        if (httpCode == 429 || ext.equals("error:too-many-requests", ignoreCase = true)) {
            return Spn2SubmitResult.RateLimited(
                retryAfterSeconds = retryAfterHeader,
                message = msg.ifEmpty { "HTTP 429 Too Many Requests" }
            )
        }

        if (httpCode == 401 || httpCode == 403 ||
            ext.contains("unauthorized", ignoreCase = true) ||
            ext.contains("invalid-credentials", ignoreCase = true)
        ) {
            return Spn2SubmitResult.AuthError(
                msg.ifEmpty { "Invalid S3 credentials (HTTP $httpCode)" }
            )
        }

        if (ext.equals("error:user-session-limit", ignoreCase = true) ||
            combinedLower.contains("limit of active sessions") ||
            combinedLower.contains("user-session-limit")
        ) {
            return Spn2SubmitResult.SessionLimitReached(
                msg.ifEmpty { "SPN2 concurrent session limit reached. Waiting for free slot…" }
            )
        }

        if (ext.equals("error:daily-captures-limit", ignoreCase = true) ||
            combinedLower.contains("daily captures")
        ) {
            return Spn2SubmitResult.DailyLimitReached(
                msg.ifEmpty { "Archive.org daily capture limit reached for this S3 account." }
            )
        }

        if (httpCode in 200..299) {
            val jobId = parsed?.jobId?.takeIf { it.isNotBlank() }
            if (jobId != null) {
                return Spn2SubmitResult.Accepted(jobId)
            }
            if (combinedLower.contains("same snapshot") ||
                combinedLower.contains("already been made") ||
                combinedLower.contains("snapshot had been made") ||
                combinedLower.contains("already archived")
            ) {
                return Spn2SubmitResult.AlreadyCapturedRecently(
                    msg.ifEmpty { "A recent Wayback snapshot already exists for this URL." }
                )
            }
            if (parsed == null) {
                return Spn2SubmitResult.TransientFailure(
                    "SPN2 returned an unexpected non-JSON response (HTTP $httpCode)"
                )
            }
            if (isRetryableStatusExt(ext, msg)) {
                return Spn2SubmitResult.TransientFailure(
                    friendlyErrorReason(ext, msg, "Temporary SPN2 server error")
                )
            }
            return Spn2SubmitResult.PermanentFailure(
                friendlyErrorReason(ext, msg, "SPN2 did not return a capture job ID")
            )
        }

        if (httpCode == 408 || httpCode in 500..599 || isRetryableStatusExt(ext, msg)) {
            return Spn2SubmitResult.TransientFailure(
                friendlyErrorReason(ext, msg, "SPN2 temporary server error (HTTP $httpCode)")
            )
        }

        return Spn2SubmitResult.PermanentFailure(
            friendlyErrorReason(ext, msg, "Submission rejected (HTTP $httpCode)")
        )
    }

    internal fun parsePollResponse(
        httpCode: Int,
        rawBody: String,
        originalUrl: String,
        retryAfterHeader: Int? = null
    ): Spn2PollResult {
        if (httpCode == 429) {
            return Spn2PollResult.RateLimited(retryAfterHeader)
        }
        if (httpCode == 404 || httpCode == 408 || httpCode in 500..599) {
            return Spn2PollResult.TransientFailure("Temporary SPN2 status error (HTTP $httpCode)")
        }
        if (httpCode !in 200..299) {
            return Spn2PollResult.PermanentError("Status check rejected (HTTP $httpCode)")
        }

        val parsed = runCatching { statusAdapter.fromJson(rawBody) }.getOrNull()
            ?: return Spn2PollResult.TransientFailure("SPN2 returned temporary non-JSON status payload")

        return classifyParsedStatus(parsed, originalUrl, retryAfterHeader)
    }

    private fun classifyParsedStatus(
        parsed: Spn2StatusResponse,
        originalUrl: String,
        retryAfterHeader: Int?
    ): Spn2PollResult {
        return when (parsed.status?.trim()?.lowercase(Locale.ROOT)) {
            "pending", "queued", "in_progress", "running" -> Spn2PollResult.Pending(
                embedsCount = parsed.counters?.embeds ?: 0,
                outlinksCount = parsed.counters?.outlinks ?: 0
            )
            "success" -> {
                val timestamp = parsed.timestamp?.takeIf { it.isNotBlank() }
                val resolvedUrl = parsed.originalUrl?.takeIf { it.isNotBlank() } ?: originalUrl
                val screenshotUrl = resolveScreenshotUrl(
                    rawScreenshot = parsed.screenshot,
                    timestamp = timestamp,
                    originalUrl = resolvedUrl
                )
                if (timestamp != null) {
                    val snapshotUrl = "$WAYBACK_WEB_BASE_URL/$timestamp/$resolvedUrl"
                    Spn2PollResult.Success(
                        snapshotUrl = snapshotUrl,
                        timestamp = timestamp,
                        durationSec = parsed.durationSec,
                        screenshotUrl = screenshotUrl
                    )
                } else {
                    Spn2PollResult.Success(
                        snapshotUrl = "$WAYBACK_WEB_BASE_URL/$resolvedUrl",
                        timestamp = "",
                        durationSec = parsed.durationSec,
                        screenshotUrl = screenshotUrl
                    )
                }
            }
            "error", "failed", "cancelled" -> {
                val ext = parsed.statusExt?.trim().orEmpty()
                val msg = (parsed.message ?: parsed.exception)?.trim().orEmpty()
                val friendly = friendlyErrorReason(
                    statusExt = ext,
                    message = msg,
                    fallback = "Capture failed on Wayback Machine"
                )
                if (ext.equals("error:too-many-requests", ignoreCase = true)) {
                    Spn2PollResult.RateLimited(retryAfterHeader)
                } else if (isRetryableStatusExt(ext, msg)) {
                    Spn2PollResult.RetryableJobError(friendly)
                } else {
                    Spn2PollResult.PermanentError(friendly)
                }
            }
            else -> {
                val unknownStatus = parsed.status?.trim().orEmpty().ifEmpty { "empty" }
                Spn2PollResult.TransientFailure(
                    "SPN2 returned unrecognized job status ($unknownStatus)"
                )
            }
        }
    }

    internal fun parseAvailabilityResponse(
        rawBody: String,
        minTimestampUtcMs: Long
    ): Spn2AvailabilitySnapshot? {
        val parsed = runCatching { availabilityAdapter.fromJson(rawBody) }.getOrNull() ?: return null
        val closest = parsed.archivedSnapshots?.closest ?: return null
        if (closest.available != true) return null
        val rawUrl = closest.url?.trim().orEmpty()
        val timestamp = closest.timestamp?.trim().orEmpty()
        if (rawUrl.isEmpty() || timestamp.isEmpty()) return null

        val snapshotMs = parseWaybackTimestampUtcMs(timestamp) ?: return null
        if (snapshotMs < minTimestampUtcMs) return null

        val httpsUrl = normalizeWaybackAssetUrl(rawUrl) ?: rawUrl
        return Spn2AvailabilitySnapshot(snapshotUrl = httpsUrl, timestamp = timestamp)
    }

    internal fun normalizeWaybackAssetUrl(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        return when {
            trimmed.startsWith("https://") -> trimmed
            trimmed.startsWith("http://web.archive.org/") ->
                trimmed.replaceFirst("http://", "https://")
            trimmed.startsWith("http://") -> trimmed
            trimmed.startsWith("/") -> "https://web.archive.org$trimmed"
            else -> null
        }
    }

    internal fun parseWaybackTimestampUtcMs(timestamp: String): Long? {
        if (timestamp.length < 14) return null
        val normalized = timestamp.take(14)
        return runCatching {
            val fmt = SimpleDateFormat("yyyyMMddHHmmss", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
                isLenient = false
            }
            fmt.parse(normalized)?.time
        }.getOrNull()
    }

    internal fun isRetryableStatusExt(statusExt: String?, message: String?): Boolean {
        val ext = statusExt?.trim()?.lowercase(Locale.ROOT).orEmpty()
        val msg = message?.trim()?.lowercase(Locale.ROOT).orEmpty()

        if (ext in RETRYABLE_STATUS_EXT_CODES) return true
        return msg.contains("timeout") ||
            msg.contains("timed out") ||
            msg.contains("temporarily unavailable") ||
            msg.contains("bad gateway") ||
            msg.contains("service unavailable") ||
            msg.contains("internal server error") ||
            msg.contains("active sessions") ||
            msg.contains("too many requests") ||
            msg.contains("try again later")
    }

    private fun friendlyErrorReason(statusExt: String?, message: String?, fallback: String): String {
        val cleanMsg = message?.trim().orEmpty()
        val cleanExt = statusExt?.trim().orEmpty()

        val readableHint = when (cleanExt.lowercase(Locale.ROOT)) {
            "error:blocked-url", "error:blocked-site" ->
                "Blocked by Wayback Machine policy or robots.txt"
            "error:invalid-url-syntax" ->
                "Invalid URL syntax rejected by Wayback Machine"
            "error:invalid-host-resolution" ->
                "Website domain could not be resolved (DNS error)"
            "error:not-found" ->
                "Target webpage returned HTTP 404 Not Found"
            "error:forbidden" ->
                "Target website blocked Archive.org crawler (HTTP 403)"
            "error:soft-time-limit-exceeded", "error:gateway-timeout" ->
                "Target website took too long to respond to Archive.org"
            "error:user-session-limit" ->
                "SPN2 concurrent session limit reached"
            "error:too-many-requests" ->
                "Archive.org rate limit reached"
            else -> null
        }

        return when {
            cleanMsg.isNotEmpty() && cleanExt.isNotEmpty() && !cleanMsg.contains(cleanExt) ->
                "$cleanMsg ($cleanExt)"
            cleanMsg.isNotEmpty() -> cleanMsg
            readableHint != null -> "$readableHint ($cleanExt)"
            cleanExt.isNotEmpty() -> cleanExt
            else -> fallback
        }
    }

    companion object {
        private const val SPN2_SAVE_URL = "https://web.archive.org/save"
        private const val SPN2_STATUS_BASE_URL = "https://web.archive.org/save/status"
        private const val SPN2_USER_STATUS_URL = "https://web.archive.org/save/status/user"
        private const val SPN2_SYSTEM_STATUS_URL = "https://web.archive.org/save/status/system"
        private const val WAYBACK_WEB_BASE_URL = "https://web.archive.org/web"
        private const val WAYBACK_AVAILABILITY_URL = "https://archive.org/wayback/available"

        private const val HEADER_AUTHORIZATION = "Authorization"
        private const val HEADER_ACCEPT = "Accept"
        private const val HEADER_CACHE_CONTROL = "Cache-Control"
        private const val HEADER_USER_AGENT = "User-Agent"
        private const val MIME_JSON = "application/json"
        private const val NO_CACHE_VALUE = "no-cache, no-store"
        private const val USER_AGENT = "WaybackBatch-Android/1.0 (SPN2)"

        private val WAYBACK_WEB_PLAYBACK_REGEX = Regex(
            "^(?:https?://web\\.archive\\.org)?/web/(\\d{1,14}|\\*)([a-z]{2}_)?/(.+)$",
            RegexOption.IGNORE_CASE
        )

        /**
         * Resolves any Wayback SPN2 `screenshot` value into a directly playable HTTPS raw PNG URL.
         *
         * SPN2 `/save/status` returns the synthetic WARC record URI:
         *   `http://web.archive.org/screenshot/https://example.com/page`
         * Requesting that URI directly on `web.archive.org` returns HTTP 404 ("Not Found").
         * Wrapping it in Wayback's `/web/{timestamp}im_/` image-playback route serves the real PNG
         * cleanly for both in-app Coil rendering and external browser viewing.
         */
        fun resolveScreenshotUrl(
            rawScreenshot: String?,
            timestamp: String? = null,
            originalUrl: String? = null
        ): String? {
            val trimmed = rawScreenshot?.trim().orEmpty()
            if (trimmed.isEmpty()) return null
            val lower = trimmed.lowercase(Locale.ROOT)
            if (lower == "null" || lower == "false" || lower == "none" || lower == "undefined") {
                return null
            }

            val cleanTs = timestamp?.trim()?.filter { it.isDigit() }?.take(14)?.takeIf { it.length >= 8 }
            val playbackTs = cleanTs ?: "2"

            // Case 1: Already a Wayback /web/{ts}[mod]/... playback URL (full or relative)
            val webMatch = WAYBACK_WEB_PLAYBACK_REGEX.matchEntire(trimmed)
            if (webMatch != null) {
                val tsPart = webMatch.groupValues[1].ifBlank { playbackTs }
                val modPart = webMatch.groupValues[2].lowercase(Locale.ROOT)
                var targetPart = webMatch.groupValues[3]
                if (targetPart.startsWith("https://web.archive.org/screenshot/", ignoreCase = true)) {
                    targetPart = "http://web.archive.org/screenshot/" +
                        targetPart.substring("https://web.archive.org/screenshot/".length)
                }
                val effectiveMod = if (modPart == "im_" || modPart == "id_") modPart else "im_"
                return "https://web.archive.org/web/${tsPart}${effectiveMod}/$targetPart"
            }

            // Case 2: Raw SPN2 synthetic WARC screenshot URI (`http(s)://web.archive.org/screenshot/...` or `/screenshot/...`)
            val screenshotBody = when {
                trimmed.startsWith("http://web.archive.org/screenshot/", ignoreCase = true) ->
                    trimmed.substring("http://web.archive.org/screenshot/".length).trim()
                trimmed.startsWith("https://web.archive.org/screenshot/", ignoreCase = true) ->
                    trimmed.substring("https://web.archive.org/screenshot/".length).trim()
                trimmed.startsWith("/screenshot/", ignoreCase = true) ->
                    trimmed.substring("/screenshot/".length).trim()
                else -> null
            }
            if (screenshotBody != null) {
                val resolvedTarget = screenshotBody.ifEmpty { originalUrl?.trim().orEmpty() }
                if (resolvedTarget.isEmpty()) return null
                return "https://web.archive.org/web/${playbackTs}im_/http://web.archive.org/screenshot/$resolvedTarget"
            }

            // Case 3: Any other direct HTTPS/HTTP or relative web.archive.org asset URL
            return when {
                trimmed.startsWith("https://") -> trimmed
                trimmed.startsWith("http://web.archive.org/") ->
                    trimmed.replaceFirst("http://", "https://")
                trimmed.startsWith("http://") -> trimmed
                trimmed.startsWith("/") -> "https://web.archive.org$trimmed"
                else -> null
            }
        }

        private val RETRYABLE_STATUS_EXT_CODES = setOf(
            "error:user-session-limit",
            "error:too-many-requests",
            "error:gateway-timeout",
            "error:bad-gateway",
            "error:internal-server-error",
            "error:service-unavailable",
            "error:soft-time-limit-exceeded",
            "error:celery",
            "error:job-failed",
            "error:network-error",
            "error:proxy-error"
        )
    }
}
