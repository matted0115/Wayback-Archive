package com.example.data.network

import com.example.data.model.S3Credentials
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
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
data class Spn2StatusResponse(
    @Json(name = "status") val status: String? = null,
    @Json(name = "job_id") val jobId: String? = null,
    @Json(name = "original_url") val originalUrl: String? = null,
    @Json(name = "timestamp") val timestamp: String? = null,
    @Json(name = "status_ext") val statusExt: String? = null,
    @Json(name = "message") val message: String? = null,
    @Json(name = "exception") val exception: String? = null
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

sealed interface Spn2SubmitResult {
    data class Accepted(val jobId: String) : Spn2SubmitResult
    data class RateLimited(val retryAfterSeconds: Int?, val message: String) : Spn2SubmitResult
    data class AuthError(val message: String) : Spn2SubmitResult
    data class Failed(val message: String, val isTransient: Boolean = false) : Spn2SubmitResult
}

sealed interface Spn2PollResult {
    data object Pending : Spn2PollResult
    data class Success(val snapshotUrl: String, val timestamp: String) : Spn2PollResult
    data class RateLimited(val retryAfterSeconds: Int?) : Spn2PollResult
    data class Error(val message: String) : Spn2PollResult
}

sealed interface CredentialsVerifyResult {
    data class Valid(val summary: String) : CredentialsVerifyResult
    data class Invalid(val reason: String) : CredentialsVerifyResult
}

class Spn2ApiClient {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val moshi: Moshi = Moshi.Builder().build()
    private val submitAdapter = moshi.adapter(Spn2SubmitResponse::class.java)
    private val statusAdapter = moshi.adapter(Spn2StatusResponse::class.java)
    private val userStatusAdapter = moshi.adapter(Spn2UserStatusResponse::class.java)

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
                .url(SPN2_USER_STATUS_URL)
                .get()
                .header(HEADER_AUTHORIZATION, credentials.toAuthorizationHeader())
                .header(HEADER_ACCEPT, MIME_JSON)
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
                                val summary = if (slots != null) {
                                    "Connected to SPN2 · $slots concurrent slots available"
                                } else {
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

    suspend fun submitUrl(
        url: String,
        credentials: S3Credentials,
        captureOutlinks: Boolean,
        skipFirstArchive: Boolean
    ): Spn2SubmitResult = withContext(Dispatchers.IO) {
        if (!credentials.isConfigured) {
            return@withContext Spn2SubmitResult.AuthError("Missing Archive.org S3 credentials.")
        }

        val formBuilder = FormBody.Builder()
            .add("url", url)
            .add("capture_all", "1")

        if (captureOutlinks) {
            formBuilder.add("capture_outlinks", "1")
        }
        if (skipFirstArchive) {
            formBuilder.add("skip_first_archive", "1")
        }

        val request = Request.Builder()
            .url(SPN2_SAVE_URL)
            .post(formBuilder.build())
            .header(HEADER_AUTHORIZATION, credentials.toAuthorizationHeader())
            .header(HEADER_ACCEPT, MIME_JSON)
            .header(HEADER_USER_AGENT, USER_AGENT)
            .build()

        try {
            client.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                val parsed = runCatching { submitAdapter.fromJson(rawBody) }.getOrNull()

                when {
                    response.code == 429 -> {
                        val retryAfter = response.header("Retry-After")?.trim()?.toIntOrNull()
                        val msg = parsed?.message ?: "HTTP 429 Too Many Requests"
                        Spn2SubmitResult.RateLimited(retryAfter, msg)
                    }
                    response.code == 401 || response.code == 403 -> {
                        Spn2SubmitResult.AuthError(
                            parsed?.message ?: "Invalid S3 credentials (HTTP ${response.code})"
                        )
                    }
                    response.isSuccessful -> {
                        val jobId = parsed?.jobId?.takeIf { it.isNotBlank() }
                        if (jobId != null) {
                            Spn2SubmitResult.Accepted(jobId)
                        } else {
                            val reason = buildErrorReason(
                                statusExt = parsed?.statusExt,
                                message = parsed?.message,
                                fallback = "SPN2 did not return a job_id"
                            )
                            Spn2SubmitResult.Failed(reason)
                        }
                    }
                    response.code in 500..599 -> {
                        Spn2SubmitResult.Failed(
                            message = parsed?.message ?: "SPN2 server error (HTTP ${response.code})",
                            isTransient = true
                        )
                    }
                    else -> {
                        val reason = buildErrorReason(
                            statusExt = parsed?.statusExt,
                            message = parsed?.message,
                            fallback = "Submission rejected (HTTP ${response.code})"
                        )
                        Spn2SubmitResult.Failed(reason)
                    }
                }
            }
        } catch (e: IOException) {
            Spn2SubmitResult.Failed(
                message = "Network error: ${e.localizedMessage ?: "connection interrupted"}",
                isTransient = true
            )
        }
    }

    suspend fun pollJobStatus(
        jobId: String,
        originalUrl: String,
        credentials: S3Credentials
    ): Spn2PollResult = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("$SPN2_STATUS_BASE_URL/$jobId")
            .get()
            .header(HEADER_AUTHORIZATION, credentials.toAuthorizationHeader())
            .header(HEADER_ACCEPT, MIME_JSON)
            .header(HEADER_USER_AGENT, USER_AGENT)
            .build()

        try {
            client.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (response.code == 429) {
                    val retryAfter = response.header("Retry-After")?.trim()?.toIntOrNull()
                    return@withContext Spn2PollResult.RateLimited(retryAfter)
                }
                if (!response.isSuccessful) {
                    return@withContext Spn2PollResult.Error("Status check failed (HTTP ${response.code})")
                }

                val parsed = runCatching { statusAdapter.fromJson(rawBody) }.getOrNull()
                    ?: return@withContext Spn2PollResult.Error("Malformed SPN2 status response")

                when (parsed.status?.lowercase()) {
                    "pending" -> Spn2PollResult.Pending
                    "success" -> {
                        val timestamp = parsed.timestamp?.takeIf { it.isNotBlank() }
                        val resolvedUrl = parsed.originalUrl?.takeIf { it.isNotBlank() } ?: originalUrl
                        if (timestamp != null) {
                            val snapshotUrl = "$WAYBACK_WEB_BASE_URL/$timestamp/$resolvedUrl"
                            Spn2PollResult.Success(snapshotUrl = snapshotUrl, timestamp = timestamp)
                        } else {
                            Spn2PollResult.Success(
                                snapshotUrl = "$WAYBACK_WEB_BASE_URL/$resolvedUrl",
                                timestamp = ""
                            )
                        }
                    }
                    "error" -> {
                        val reason = buildErrorReason(
                            statusExt = parsed.statusExt,
                            message = parsed.message ?: parsed.exception,
                            fallback = "Capture failed on Wayback Machine"
                        )
                        Spn2PollResult.Error(reason)
                    }
                    else -> Spn2PollResult.Pending
                }
            }
        } catch (e: IOException) {
            Spn2PollResult.Error("Polling network error: ${e.localizedMessage ?: "disconnected"}")
        }
    }

    private fun buildErrorReason(statusExt: String?, message: String?, fallback: String): String {
        val cleanMsg = message?.trim().orEmpty()
        val cleanExt = statusExt?.trim().orEmpty()
        return when {
            cleanMsg.isNotEmpty() && cleanExt.isNotEmpty() && !cleanMsg.contains(cleanExt) ->
                "$cleanMsg ($cleanExt)"
            cleanMsg.isNotEmpty() -> cleanMsg
            cleanExt.isNotEmpty() -> cleanExt
            else -> fallback
        }
    }

    companion object {
        private const val SPN2_SAVE_URL = "https://web.archive.org/save"
        private const val SPN2_STATUS_BASE_URL = "https://web.archive.org/save/status"
        private const val SPN2_USER_STATUS_URL = "https://web.archive.org/save/status/user"
        private const val WAYBACK_WEB_BASE_URL = "https://web.archive.org/web"

        private const val HEADER_AUTHORIZATION = "Authorization"
        private const val HEADER_ACCEPT = "Accept"
        private const val HEADER_USER_AGENT = "User-Agent"
        private const val MIME_JSON = "application/json"
        private const val USER_AGENT = "WaybackBatch-Android/1.0 (SPN2)"
    }
}
