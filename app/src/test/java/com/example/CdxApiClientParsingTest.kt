package com.example

import com.example.data.network.CdxApiClient
import com.example.data.network.CdxLookupResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CdxApiClientParsingTest {

    private val client = CdxApiClient()

    @Test
    fun parseCdx_archivedUrlReturnsLatestSnapshotAndPreservesUnicode() {
        val url = "https://www.prothomalo.com/bangladesh/খবর-১২৩"
        val body = """
            [
              ["timestamp","original","statuscode","mimetype"],
              ["20260415123000","$url","200","text/html"]
            ]
        """.trimIndent()

        val result = client.parseCdxJsonResponse(rawBody = body, queryUrl = url)
        assertTrue(result is CdxLookupResult.Archived)
        val archived = result as CdxLookupResult.Archived
        assertEquals("20260415123000", archived.latestTimestamp)
        assertEquals("200", archived.httpStatusCode)
        assertEquals("https://web.archive.org/web/20260415123000/$url", archived.snapshotUrl)
        assertTrue(archived.formattedDate.isNotBlank())
    }

    @Test
    fun parseCdx_emptyArrayClassifiedAsNotArchived() {
        val result = client.parseCdxJsonResponse(
            rawBody = "[]",
            queryUrl = "https://example.com/never-saved"
        )
        assertTrue(result is CdxLookupResult.NotArchived)
    }

    @Test
    fun parseCdx_headerOnlyClassifiedAsNotArchived() {
        val result = client.parseCdxJsonResponse(
            rawBody = """[["timestamp","original","statuscode","mimetype"]]""",
            queryUrl = "https://example.com/no-rows"
        )
        assertTrue(result is CdxLookupResult.NotArchived)
    }

    @Test
    fun parseCdx_invalidJsonReturnsError() {
        val result = client.parseCdxJsonResponse(
            rawBody = "<html>502 Bad Gateway</html>",
            queryUrl = "https://example.com/broken"
        )
        assertTrue(result is CdxLookupResult.Error)
    }
}
