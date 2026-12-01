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

    @Test
    fun parseBatchStatus_handlesMixedPendingSuccessAndErrorInSinglePayload() {
        val body = """
            [
              {
                "status": "pending",
                "job_id": "spn2-job-1",
                "counters": {"embeds": 12, "outlinks": 4}
              },
              {
                "status": "success",
                "job_id": "spn2-job-2",
                "original_url": "https://example.org/article",
                "timestamp": "20260412101112",
                "duration_sec": 7.4
              },
              {
                "status": "error",
                "job_id": "spn2-job-3",
                "status_ext": "error:blocked-site",
                "message": "Excluded by robots"
              }
            ]
        """.trimIndent()

        val resultMap = client.parseBatchStatusResponse(
            rawBody = body,
            jobIdsToOriginalUrl = mapOf(
                "spn2-job-1" to "https://example.org/one",
                "spn2-job-2" to "https://example.org/article",
                "spn2-job-3" to "https://example.org/blocked"
            )
        )

        assertEquals(3, resultMap.size)
        val pending = resultMap["spn2-job-1"] as? Spn2PollResult.Pending
        assertNotNull(pending)
        assertEquals(12, pending!!.embedsCount)
        assertEquals(4, pending.outlinksCount)

        val success = resultMap["spn2-job-2"] as? Spn2PollResult.Success
        assertNotNull(success)
        assertEquals(
            "https://web.archive.org/web/20260412101112/https://example.org/article",
            success!!.snapshotUrl
        )
        assertEquals(7.4, success.durationSec!!, 0.01)

        assertTrue(resultMap["spn2-job-3"] is Spn2PollResult.PermanentError)
    }

    @Test
    fun parseSystemStatus_detectsHealthyAndDegradedCluster() {
        val healthy = client.parseSystemStatusResponse(
            httpCode = 200,
            rawBody = """{"status":"ok","recent_captures":420}"""
        )
        assertTrue(healthy.isHealthy)
        assertEquals(420, healthy.recentCaptures)

        val degraded = client.parseSystemStatusResponse(
            httpCode = 503,
            rawBody = "Service Unavailable"
        )
        assertTrue(!degraded.isHealthy)
    }

    @Test
    fun parseBatchStatus_handlesWrappedJobsObjectAndKeyedMap() {
        val wrappedBody = """
            {
              "jobs": [
                {
                  "job_id": "spn2-w1",
                  "status": "success",
                  "original_url": "https://example.com/a",
                  "timestamp": "20261128070000"
                },
                {
                  "job_id": "spn2-w2",
                  "status": "pending"
                }
              ]
            }
        """.trimIndent()
        val wrapped = client.parseBatchStatusResponse(
            rawBody = wrappedBody,
            jobIdsToOriginalUrl = mapOf(
                "spn2-w1" to "https://example.com/a",
                "spn2-w2" to "https://example.com/b"
            )
        )
        assertEquals(2, wrapped.size)
        assertTrue(wrapped["spn2-w1"] is Spn2PollResult.Success)
        assertTrue(wrapped["spn2-w2"] is Spn2PollResult.Pending)

        val keyedBody = """
            {
              "spn2-k1": {
                "status": "success",
                "original_url": "https://example.com/k1",
                "timestamp": "20261128070500"
              }
            }
        """.trimIndent()
        val keyed = client.parseBatchStatusResponse(
            rawBody = keyedBody,
            jobIdsToOriginalUrl = mapOf("spn2-k1" to "https://example.com/k1")
        )
        assertEquals(1, keyed.size)
        assertTrue(keyed["spn2-k1"] is Spn2PollResult.Success)
    }

    @Test
    fun parseBatchStatus_broadcastsTopLevelRateLimitToAllJobs() {
        val body = """
            {
              "status": "error",
              "status_ext": "error:too-many-requests",
              "message": "Too many requests"
            }
        """.trimIndent()
        val map = client.parseBatchStatusResponse(
            rawBody = body,
            jobIdsToOriginalUrl = mapOf(
                "spn2-1" to "https://example.com/1",
                "spn2-2" to "https://example.com/2"
            ),
            retryAfterHeader = 20
        )
        assertEquals(2, map.size)
        assertTrue(map["spn2-1"] is Spn2PollResult.RateLimited)
        assertEquals(20, (map["spn2-2"] as Spn2PollResult.RateLimited).retryAfterSeconds)
    }

    @Test
    fun parsePoll_emptyOrUnknownStatusIsTransientNotInfinitePending() {
        val emptyObj = client.parsePollResponse(200, "{}", "https://example.com")
        val unknown = client.parsePollResponse(200, """{"status":"not_found"}""", "https://example.com")
        assertTrue(emptyObj is Spn2PollResult.TransientFailure)
        assertTrue(unknown is Spn2PollResult.TransientFailure)
    }

    @Test
    fun parsePoll_extractsAndNormalizesScreenshotUrl() {
        val body = """
            {
              "status": "success",
              "original_url": "https://example.com/article",
              "timestamp": "20261130120000",
              "screenshot": "http://web.archive.org/web/20261130120000if_/http://web.archive.org/screenshot/https://example.com/article"
            }
        """.trimIndent()
        val result = client.parsePollResponse(200, body, "https://example.com/article")
        assertTrue(result is Spn2PollResult.Success)
        val success = result as Spn2PollResult.Success
        assertEquals(
            "https://web.archive.org/web/20261130120000im_/http://web.archive.org/screenshot/https://example.com/article",
            success.screenshotUrl
        )
        assertEquals(
            "https://web.archive.org/web/20261130120000if_/shot.png",
            client.normalizeWaybackAssetUrl("/web/20261130120000if_/shot.png")
        )
    }

    @Test
    fun parsePoll_wrapsRawSpn2ScreenshotWarcUriIntoPlayableImUrl() {
        val body = """
            {
              "status": "success",
              "original_url": "https://example.com/news",
              "timestamp": "20261201120000",
              "screenshot": "http://web.archive.org/screenshot/https://example.com/news"
            }
        """.trimIndent()
        val result = client.parsePollResponse(200, body, "https://example.com/news")
        assertTrue(result is Spn2PollResult.Success)
        val success = result as Spn2PollResult.Success
        assertEquals(
            "https://web.archive.org/web/20261201120000im_/http://web.archive.org/screenshot/https://example.com/news",
            success.screenshotUrl
        )
    }

    @Test
    fun resolveScreenshotUrl_healsBrokenLegacyAndEdgeCases() {
        // Legacy broken https://web.archive.org/screenshot/... stored in Room before fix
        assertEquals(
            "https://web.archive.org/web/20261201120000im_/http://web.archive.org/screenshot/https://example.com/news",
            Spn2ApiClient.resolveScreenshotUrl(
                rawScreenshot = "https://web.archive.org/screenshot/https://example.com/news",
                timestamp = "20261201120000",
                originalUrl = "https://example.com/news"
            )
        )

        // Relative /screenshot/... with missing timestamp uses Wayback wildcard '2im_'
        assertEquals(
            "https://web.archive.org/web/2im_/http://web.archive.org/screenshot/https://example.com/news",
            Spn2ApiClient.resolveScreenshotUrl(
                rawScreenshot = "/screenshot/https://example.com/news",
                timestamp = null,
                originalUrl = "https://example.com/news"
            )
        )

        // Unmodified /web/{ts}/... upgraded to raw image 'im_' modifier
        assertEquals(
            "https://web.archive.org/web/20261201120000im_/http://web.archive.org/screenshot/https://example.com/news",
            Spn2ApiClient.resolveScreenshotUrl(
                rawScreenshot = "http://web.archive.org/web/20261201120000/http://web.archive.org/screenshot/https://example.com/news",
                timestamp = "20261201120000"
            )
        )

        // Sentinel and blank strings return null
        assertNull(Spn2ApiClient.resolveScreenshotUrl(null))
        assertNull(Spn2ApiClient.resolveScreenshotUrl(""))
        assertNull(Spn2ApiClient.resolveScreenshotUrl("null"))
        assertNull(Spn2ApiClient.resolveScreenshotUrl("false"))
        assertNull(Spn2ApiClient.resolveScreenshotUrl("none"))
    }
}
