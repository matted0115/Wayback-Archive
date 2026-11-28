package com.example

import com.example.data.local.ArchiveItemEntity
import com.example.data.model.ArchiveStatus
import com.example.data.model.S3Credentials
import com.example.data.util.ExportFormatter
import com.example.data.util.UrlParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlParserAndExportTest {

    @Test
    fun extractUrls_preservesExactTrackingParamsByDefault() {
        val raw = "https://Example.COM/article?id=42&utm_source=twitter&fbclid=abc123"
        val extracted = UrlParser.extractUrls(raw, stripTrackingParams = false)
        assertEquals(
            listOf("https://example.com/article?id=42&utm_source=twitter&fbclid=abc123"),
            extracted
        )
    }

    @Test
    fun extractUrls_stripsTrackingParamsWhenOptionalToggleEnabled() {
        val raw = """
            https://example.com/article?id=42&utm_source=twitter&utm_medium=social&fbclid=xyz#section2
            https://youtu.be/dQw4w9WgXcQ?si=sharetoken123&t=45
            https://example.com/clean?gclid=999
        """.trimIndent()

        val result = UrlParser.extractUrlsDetailed(raw, stripTrackingParams = true)
        assertEquals(3, result.cleanedTrackingCount)
        assertEquals(
            listOf(
                "https://example.com/article?id=42#section2",
                "https://youtu.be/dQw4w9WgXcQ?t=45",
                "https://example.com/clean"
            ),
            result.urls
        )
    }

    @Test
    fun extractUrls_deduplicatesAndCleansPunctuation() {
        val raw = """
            Check https://Example.COM/article, and (https://archive.org/about).
            Duplicate: https://example.com/article
            Wiki: https://en.wikipedia.org/wiki/Internet_Archive_(organization)
            Invalid: javascript:alert(1) http://127.0.0.1/admin ftp://files.example.org/a
        """.trimIndent()

        val extracted = UrlParser.extractUrls(raw)
        assertEquals(
            listOf(
                "https://example.com/article",
                "https://archive.org/about",
                "https://en.wikipedia.org/wiki/Internet_Archive_(organization)"
            ),
            extracted
        )
    }

    @Test
    fun credentialsFormatValidation_enforcesSafeTokens() {
        assertTrue(S3Credentials("AbCd1234EfGh", "XyZ98765_mn-0").hasValidFormat)
        assertFalse(S3Credentials("short", "XyZ98765_mn-0").hasValidFormat)
        assertFalse(S3Credentials("has space 1234", "XyZ98765_mn-0").hasValidFormat)
        assertFalse(S3Credentials("", "").isConfigured)
    }

    @Test
    fun exportFormatter_escapesCsvAndNeutralizesFormulaPrefix() {
        val items = listOf(
            ArchiveItemEntity(
                id = 1,
                originalUrl = "https://example.com/page",
                status = ArchiveStatus.ARCHIVED,
                snapshotUrl = "https://web.archive.org/web/20261127120000/https://example.com/page",
                timestamp = "20261127120000"
            ),
            ArchiveItemEntity(
                id = 2,
                originalUrl = "https://example.org/fail",
                status = ArchiveStatus.FAILED,
                errorMessage = "=CMD() blocked"
            )
        )

        val csv = ExportFormatter.toCsv(items)
        assertTrue(csv.startsWith("status,original_url,snapshot_url,timestamp,error_message"))
        assertTrue(csv.contains("\"https://web.archive.org/web/20261127120000/https://example.com/page\""))
        assertTrue(csv.contains("\"'=CMD() blocked\""))

        val txt = ExportFormatter.toPlainText(items)
        assertTrue(txt.contains("[ARCHIVED] https://example.com/page"))
        assertTrue(txt.contains("[FAILED]   https://example.org/fail"))
    }
}
