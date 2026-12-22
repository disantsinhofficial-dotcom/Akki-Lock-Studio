package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedXmlParserTest {
    @Test
    fun parsesRssItemsAndKeepsTextContent() {
        val xml = """<?xml version="1.0"?>
            <rss version="2.0"><channel>
              <item><title>News &amp; Updates</title><description>First story</description><link>https://example.com/1</link></item>
              <item><title>Second</title><description>More</description><link>https://example.com/2</link></item>
            </channel></rss>"""
        val items = FeedXmlParser.parseRssItems(xml)
        assertEquals(2, items.size)
        assertEquals("News & Updates", items[0].title)
        assertEquals("First story", items[0].description)
        assertEquals("https://example.com/1", items[0].link)
    }

    @Test
    fun evaluatesXPathStringValue() {
        val xml = """<root><weather><temperature>24</temperature></weather></root>"""
        assertEquals("24", FeedXmlParser.evaluateXPath(xml, "/root/weather/temperature"))
    }

    @Test
    fun rejectsMalformedOversizedAndEmptyXml() {
        assertFalse(runCatching { FeedXmlParser.parseRssItems("<rss><item>") }.isSuccess)
        assertFalse(runCatching { FeedXmlParser.parseRssItems("") }.isSuccess)
        assertFalse(runCatching { FeedXmlParser.parseRssItems("<root>" + "x".repeat(65 * 1024) + "</root>") }.isSuccess)
    }

    @Test
    fun rejectsDoctypeAndExternalEntityPayloads() {
        val xml = """<!DOCTYPE root [<!ENTITY xxe SYSTEM "file:///etc/passwd">]><root>&xxe;</root>"""
        assertFalse(runCatching { FeedXmlParser.evaluateXPath(xml, "/root") }.isSuccess)
    }

    @Test
    fun validatesRssAndXPathActionConfiguration() {
        assertTrue(ProjectFlowRuntime.validateActions(listOf(
            ProjectFlowAction("rss", FlowActionType.RSS_GET, "feed_items", "https://example.com/feed.xml"),
            ProjectFlowAction("xpath", FlowActionType.XML_XPATH, "temperature", "https://example.com/weather.xml", selector = "/root/temp")
        )))
        assertFalse(ProjectFlowRuntime.validateActions(listOf(
            ProjectFlowAction("xpath", FlowActionType.XML_XPATH, "temperature", "https://example.com/weather.xml")
        )))
        assertFalse(ProjectFlowRuntime.validateActions(listOf(
            ProjectFlowAction("rss", FlowActionType.RSS_GET, "bad-target!", "https://example.com/feed.xml")
        )))
    }
}
