package com.example

import com.example.data.network.HarvestSourceType
import com.example.data.network.LinkHarvesterClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkHarvesterClientTest {

    @Test
    fun normalizeSeedUrl_addsHttpsAndRejectsInvalid() {
        assertEquals(
            "https://example.com/sitemap.xml",
            LinkHarvesterClient.normalizeSeedUrl("example.com/sitemap.xml")
        )
        assertEquals(
            "https://news.example.org/rss.xml",
            LinkHarvesterClient.normalizeSeedUrl("  https://news.example.org/rss.xml  ")
        )
        assertNull(LinkHarvesterClient.normalizeSeedUrl(""))
        assertNull(LinkHarvesterClient.normalizeSeedUrl("ftp://example.com/file"))
    }

    @Test
    fun detectSourceType_identifiesSitemapIndexSitemapFeedAndHtml() {
        assertEquals(
            HarvestSourceType.SITEMAP_INDEX,
            LinkHarvesterClient.detectSourceType(
                contentType = "application/xml",
                body = """<?xml version="1.0"?><sitemapindex><sitemap><loc>https://a.com/s1.xml</loc></sitemap></sitemapindex>""",
                url = "https://a.com/sitemap_index.xml"
            )
        )
        assertEquals(
            HarvestSourceType.XML_SITEMAP,
            LinkHarvesterClient.detectSourceType(
                contentType = "text/xml",
                body = """<urlset><url><loc>https://a.com/p1</loc></url></urlset>""",
                url = "https://a.com/sitemap.xml"
            )
        )
        assertEquals(
            HarvestSourceType.RSS_ATOM_FEED,
            LinkHarvesterClient.detectSourceType(
                contentType = "application/rss+xml",
                body = """<rss version="2.0"><channel><item><link>https://a.com/post-1</link></item></channel></rss>""",
                url = "https://a.com/feed"
            )
        )
        assertEquals(
            HarvestSourceType.HTML_PAGE,
            LinkHarvesterClient.detectSourceType(
                contentType = "text/html; charset=utf-8",
                body = """<!DOCTYPE html><html><body><a href="/blog/1">Post</a></body></html>""",
                url = "https://a.com/"
            )
        )
    }

    @Test
    fun extractXmlLocUrls_unescapesEntitiesAndCdata() {
        val xml = """
            <urlset>
              <url><loc>https://example.com/search?a=1&amp;b=2</loc></url>
              <url><loc><![CDATA[https://example.com/blog/post-9]]></loc></url>
            </urlset>
        """.trimIndent()

        val urls = LinkHarvesterClient.extractXmlLocUrls(xml)
        assertEquals(
            listOf(
                "https://example.com/search?a=1&b=2",
                "https://example.com/blog/post-9"
            ),
            urls
        )
    }

    @Test
    fun extractFeedUrls_parsesRssAndAtomWhileSkippingSelfLinks() {
        val feed = """
            <feed>
              <link rel="self" href="https://example.com/atom.xml"/>
              <entry><link rel="alternate" href="https://example.com/articles/alpha"/></entry>
              <item><link>https://example.com/articles/beta?x=1&amp;y=2</link></item>
            </feed>
        """.trimIndent()

        val urls = LinkHarvesterClient.extractFeedUrls(feed)
        assertEquals(2, urls.size)
        assertTrue(urls.contains("https://example.com/articles/alpha"))
        assertTrue(urls.contains("https://example.com/articles/beta?x=1&y=2"))
        assertFalse(urls.contains("https://example.com/atom.xml"))
    }

    @Test
    fun extractHtmlLinks_resolvesRelativeLinksAndSkipsNonHttpSchemes() {
        val html = """
            <html><body>
              <a href="/docs/start#intro">Docs</a>
              <a href="guide.html">Guide</a>
              <a href="mailto:test@example.com">Mail</a>
              <a href="javascript:void(0)">JS</a>
              <a href="#top">Top</a>
              <a href="https://other.org/page">External</a>
            </body></html>
        """.trimIndent()

        val urls = LinkHarvesterClient.extractHtmlLinks(html, "https://example.com/section/index.html")
        assertEquals(
            listOf(
                "https://example.com/docs/start",
                "https://example.com/section/guide.html",
                "https://other.org/page"
            ),
            urls
        )
    }

    @Test
    fun addIfMatching_enforcesSameDomainPathFilterAndAssetExclusion() {
        val results = LinkedHashSet<String>()
        val candidates = listOf(
            "https://www.example.com/blog/post-1#section",
            "https://sub.example.com/blog/post-2",
            "https://example.com/blog/banner.png",
            "https://example.com/about",
            "https://external.org/blog/post-3"
        )

        for (candidate in candidates) {
            LinkHarvesterClient.addIfMatching(
                target = results,
                rawUrl = candidate,
                baseUrl = "https://example.com/",
                seedHost = "example.com",
                sameDomainOnly = true,
                pathFilter = "/blog/"
            )
        }

        assertEquals(
            listOf(
                "https://www.example.com/blog/post-1",
                "https://sub.example.com/blog/post-2"
            ),
            results.toList()
        )
    }
}
