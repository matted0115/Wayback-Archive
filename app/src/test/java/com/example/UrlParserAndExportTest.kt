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
    fun extractUrls_handlesLineByLineAndCommaSeparatedFormats() {
        val raw = "\uFEFF" + """
            https://example.com/one
            https://example.com/two, https://example.com/three
            https://example.com/four,https://example.com/five
            "https://example.com/six", "https://example.com/seven"
            https://example.com/eight;https://example.com/nine
        """.trimIndent()

        val extracted = UrlParser.extractUrls(raw, stripTrackingParams = false)
        assertEquals(
            listOf(
                "https://example.com/one",
                "https://example.com/two",
                "https://example.com/three",
                "https://example.com/four",
                "https://example.com/five",
                "https://example.com/six",
                "https://example.com/seven",
                "https://example.com/eight",
                "https://example.com/nine"
            ),
            extracted
        )
    }

    @Test
    fun extractUrls_preservesBengaliUnicodeAndPercentEncodedLongNumericUrlsIntact() {
        val bengaliPercentEncoded =
            "https://www.prothomalo.com/bangladesh/%E0%A6%AC%E0%A6%BE%E0%A6%82%E0%A6%B2%E0%A6%BE%E0%A6%A6%E0%A7%87%E0%A6%B6-20261127-9847123?p=12345&cat=99&s=%E0%A6%96%E0%A6%AC%E0%A6%B0"
        val bengaliUnicodeWithTracking =
            "https://bn.wikipedia.org/wiki/বাংলাদেশ_১৯৭১?oldid=987654321&fbclid=IwAR0FakeToken123&utm_source=fb#ইতিহাস"
        val githubRefUrl =
            "https://github.com/internetarchive/wayback?ref=main&tab=readme-ov-file"

        // With tracking cleaner OFF: every character preserved untouched
        val rawText = "$bengaliPercentEncoded, $bengaliUnicodeWithTracking\n$githubRefUrl"
        val exact = UrlParser.extractUrls(rawText, stripTrackingParams = false)
        assertEquals(
            listOf(bengaliPercentEncoded, bengaliUnicodeWithTracking, githubRefUrl),
            exact
        )

        // With tracking cleaner ON: ONLY fbclid & utm_source removed; Bengali paths,
        // percent-encoded bytes, numeric IDs (p, cat, oldid), and GitHub ref=main remain 100% intact!
        val cleaned = UrlParser.extractUrlsDetailed(rawText, stripTrackingParams = true)
        assertEquals(1, cleaned.cleanedTrackingCount)
        assertEquals(
            listOf(
                bengaliPercentEncoded,
                "https://bn.wikipedia.org/wiki/বাংলাদেশ_১৯৭১?oldid=987654321#ইতিহাস",
                githubRefUrl
            ),
            cleaned.urls
        )
    }

    @Test
    fun extractUrls_stripsOnlyUnambiguousTrackingParams() {
        val raw = """
            https://example.com/article?id=42&utm_source=twitter&utm_medium=social&fbclid=xyz#section2
            https://youtu.be/dQw4w9WgXcQ?si=sharetoken123&t=45
            https://example.org/search?si=custom_site_param&q=12345
            https://example.com/clean?gclid=999
        """.trimIndent()

        val result = UrlParser.extractUrlsDetailed(raw, stripTrackingParams = true)
        assertEquals(3, result.cleanedTrackingCount)
        assertEquals(
            listOf(
                "https://example.com/article?id=42#section2",
                "https://youtu.be/dQw4w9WgXcQ?t=45",
                "https://example.org/search?si=custom_site_param&q=12345",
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
                screenshotUrl = "http://web.archive.org/screenshot/https://example.com/page",
                timestamp = "20261127120000"
            ),
            ArchiveItemEntity(
                id = 2,
                originalUrl = "https://example.org/fail",
                status = ArchiveStatus.FAILED,
                errorMessage = "=CMD() blocked"
            )
        )

        val expectedShot = "https://web.archive.org/web/20261127120000im_/http://web.archive.org/screenshot/https://example.com/page"
        val csv = ExportFormatter.toCsv(items)
        assertTrue(csv.startsWith("status,original_url,snapshot_url,screenshot_url,timestamp,error_message"))
        assertTrue(csv.contains("\"https://web.archive.org/web/20261127120000/https://example.com/page\""))
        assertTrue(csv.contains("\"$expectedShot\""))
        assertTrue(csv.contains("\"'=CMD() blocked\""))

        val txt = ExportFormatter.toPlainText(items)
        assertTrue(txt.contains("[ARCHIVED] https://example.com/page"))
        assertTrue(txt.contains("Screenshot: $expectedShot"))
        assertTrue(txt.contains("[FAILED]   https://example.org/fail"))
    }
}
