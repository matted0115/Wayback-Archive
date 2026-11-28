package com.example

import com.example.data.network.Spn2ApiClient
import com.example.data.network.Spn2PollResult
import com.example.data.network.Spn2SubmitResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Spn2ApiClientParsingTest {

    private val client = Spn2ApiClient()

    @Test
    fun parseSubmit_acceptedWithJobId() {
        val body = """{"url":"https://example.com/news","job_id":"spn2-abc12345"}"""
        val result = client.parseSubmitResponse(httpCode = 200, rawBody = body)
        assertTrue(result is Spn2SubmitResult.Accepted)
        assertEquals("spn2-abc12345", (result as Spn2SubmitResult.Accepted).jobId)
    }

    @Test
    fun parseSubmit_sessionLimitClassifiedAsSessionLimitNotPermanentFailure() {
        val body = """
            {
              "status": "error",
              "status_ext": "error:user-session-limit",
              "message": "You have already reached the limit of active sessions."
            }
        """.trimIndent()
        val result = client.parseSubmitResponse(httpCode = 200, rawBody = body)
        assertTrue(result is Spn2SubmitResult.SessionLimitReached)
    }

    @Test
    fun parseSubmit_sameSnapshotRecentlyDetected() {
        val body = """
            {
              "url": "https://example.com/",
              "message": "The same snapshot had been made 12 minutes ago. You can make new capture of this URL after 1 hour."
            }
        """.trimIndent()
        val result = client.parseSubmitResponse(httpCode = 200, rawBody = body)
        assertTrue(result is Spn2SubmitResult.AlreadyCapturedRecently)
    }

    @Test
    fun parseSubmit_dailyLimitPausesCleanly() {
        val body = """
            {
              "status": "error",
              "status_ext": "error:daily-captures-limit",
              "message": "You have reached your daily captures limit."
            }
        """.trimIndent()
        val result = client.parseSubmitResponse(httpCode = 200, rawBody = body)
        assertTrue(result is Spn2SubmitResult.DailyLimitReached)
    }

    @Test
    fun parseSubmit_http502HtmlIsTransient() {
        val result = client.parseSubmitResponse(
            httpCode = 502,
            rawBody = "<html><body>502 Bad Gateway</body></html>"
        )
        assertTrue(result is Spn2SubmitResult.TransientFailure)
    }

    @Test
    fun parseSubmit_http429RespectsRetryAfter() {
        val result = client.parseSubmitResponse(
            httpCode = 429,
            rawBody = """{"message":"Too many requests"}""",
            retryAfterHeader = 45
        )
        assertTrue(result is Spn2SubmitResult.RateLimited)
        assertEquals(45, (result as Spn2SubmitResult.RateLimited).retryAfterSeconds)
    }

    @Test
    fun parsePoll_pendingExtractsResourceCounters() {
        val body = """
            {
              "status": "pending",
              "job_id": "spn2-xyz",
              "counters": {"embeds": 19, "outlinks": 6}
            }
        """.trimIndent()
        val result = client.parsePollResponse(200, body, "https://example.com")
        assertTrue(result is Spn2PollResult.Pending)
        val pending = result as Spn2PollResult.Pending
        assertEquals(19, pending.embedsCount)
        assertEquals(6, pending.outlinksCount)
    }

    @Test
    fun parsePoll_http404And503AreTransientNotFatal() {
        val notFound = client.parsePollResponse(404, "Not Found", "https://example.com")
        val serviceUnavailable = client.parsePollResponse(503, "<html>503</html>", "https://example.com")
        assertTrue(notFound is Spn2PollResult.TransientFailure)
        assertTrue(serviceUnavailable is Spn2PollResult.TransientFailure)
    }

    @Test
    fun parsePoll_softTimeLimitIsRetryable() {
        val body = """
            {
              "status": "error",
              "status_ext": "error:soft-time-limit-exceeded",
              "message": "Capture exceeded time limit"
            }
        """.trimIndent()
        val result = client.parsePollResponse(200, body, "https://example.com")
        assertTrue(result is Spn2PollResult.RetryableJobError)
    }

    @Test
    fun parsePoll_blockedSiteIsPermanentError() {
        val body = """
            {
              "status": "error",
              "status_ext": "error:blocked-site",
              "message": "This URL is excluded from the Wayback Machine."
            }
        """.trimIndent()
        val result = client.parsePollResponse(200, body, "https://example.com")
        assertTrue(result is Spn2PollResult.PermanentError)
    }

    @Test
    fun parsePoll_successConstructsHttpsWaybackUrl() {
        val body = """
            {
              "status": "success",
              "original_url": "https://www.prothomalo.com/bangladesh/12345",
              "timestamp": "20260410153045"
            }
        """.trimIndent()
        val result = client.parsePollResponse(200, body, "https://www.prothomalo.com/bangladesh/12345")
        assertTrue(result is Spn2PollResult.Success)
        val success = result as Spn2PollResult.Success
        assertEquals(
            "https://web.archive.org/web/20260410153045/https://www.prothomalo.com/bangladesh/12345",
            success.snapshotUrl
        )
        assertEquals("20260410153045", success.timestamp)
    }

    @Test
    fun parseAvailability_upgradesHttpToHttpsAndEnforcesRecency() {
        val body = """
            {
              "url": "https://example.com/",
              "archived_snapshots": {
                "closest": {
                  "status": "200",
                  "available": true,
                  "url": "http://web.archive.org/web/20260410153045/https://example.com/",
                  "timestamp": "20260410153045"
                }
              }
            }
        """.trimIndent()

        val snapMs = client.parseWaybackTimestampUtcMs("20260410153045")!!
        val fresh = client.parseAvailabilityResponse(body, minTimestampUtcMs = snapMs - 60_000L)
        assertNotNull(fresh)
        assertEquals(
            "https://web.archive.org/web/20260410153045/https://example.com/",
            fresh!!.snapshotUrl
        )

        val staleRejected = client.parseAvailabilityResponse(body, minTimestampUtcMs = snapMs + 60_000L)
        assertNull(staleRejected)
    }
}
