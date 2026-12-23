package com.example.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProjectFlowExecutorTest {
    private class FakeHost : ProjectFlowActionHost {
        val globals = linkedMapOf<String, String>()
        val visibility = linkedMapOf<String, Boolean>()
        val animations = mutableListOf<String>()
        val events = mutableListOf<String>()
        override suspend fun readGlobal(name: String): String? = globals[name]
        override suspend fun writeGlobal(name: String, value: String) {
            globals[name] = value
            events += "global:$name=$value"
        }
        override suspend fun setLayerVisibility(layerId: String, visible: Boolean) {
            visibility[layerId] = visible
            events += "visibility:$layerId=$visible"
        }
        override suspend fun startAnimation(layerId: String) {
            animations += layerId
            events += "animation:$layerId"
        }
    }

    @Test
    fun executesLocalActionsInAuthoredOrder() = runBlocking {
        val host = FakeHost().apply { globals["count"] = "2" }
        val waits = mutableListOf<Long>()
        val executor = ProjectFlowExecutor(host) { waits += it }
        val flow = ProjectFlow(
            id = "flow", name = "Local actions",
            actions = listOf(
                ProjectFlowAction("set", FlowActionType.SET_GLOBAL, "state", "ready"),
                ProjectFlowAction("inc", FlowActionType.INCREMENT_GLOBAL, "count", "1.5"),
                ProjectFlowAction("wait", FlowActionType.DELAY, delayMs = 250),
                ProjectFlowAction("hide", FlowActionType.SET_LAYER_VISIBILITY, "clock", "false"),
                ProjectFlowAction("animate", FlowActionType.START_ANIMATION, "clock")
            )
        )
        val report = executor.execute(flow)
        assertTrue(report.succeeded)
        assertEquals(listOf("set", "inc", "wait", "hide", "animate"), report.completedActionIds)
        assertEquals("ready", host.globals["state"])
        assertEquals("3.5", host.globals["count"])
        assertEquals(listOf(250L), waits)
        assertEquals(false, host.visibility["clock"])
        assertEquals(listOf("clock"), host.animations)
    }

    @Test
    fun disabledFlowDoesNotRunActions() = runBlocking {
        val host = FakeHost()
        val flow = ProjectFlow(
            id = "off", name = "Disabled", enabled = false,
            actions = listOf(ProjectFlowAction("set", FlowActionType.SET_GLOBAL, "x", "1"))
        )
        val report = ProjectFlowExecutor(host).execute(flow)
        assertFalse(report.succeeded)
        assertTrue(host.events.isEmpty())
    }

    @Test
    fun invalidIncrementStopsWithoutApplyingThatAction() = runBlocking {
        val host = FakeHost().apply { globals["count"] = "not-a-number" }
        val flow = ProjectFlow(
            id = "bad", name = "Bad increment",
            actions = listOf(ProjectFlowAction("inc", FlowActionType.INCREMENT_GLOBAL, "count", "1"))
        )
        val report = ProjectFlowExecutor(host).execute(flow)
        assertFalse(report.succeeded)
        assertEquals("inc", report.failedActionId)
        assertTrue(host.events.isEmpty())
    }

    @Test
    fun cancellationDuringDelayPropagatesAndSkipsRemainingActions() = runBlocking {
        val host = FakeHost()
        val executor = ProjectFlowExecutor(host) { throw CancellationException("Flow cancelled") }
        val flow = ProjectFlow(
            id = "cancel", name = "Cancel during wait",
            actions = listOf(
                ProjectFlowAction("wait", FlowActionType.DELAY, delayMs = 1000),
                ProjectFlowAction("after", FlowActionType.SET_GLOBAL, "state", "done")
            )
        )
        val failure = runCatching { executor.execute(flow) }.exceptionOrNull()
        assertTrue(failure is CancellationException)
        assertTrue(host.events.isEmpty())
        assertTrue(host.globals.isEmpty())
    }

    @Test
    fun hostFailureStopsFlowAndReportsCompletedActions() = runBlocking {
        val host = object : ProjectFlowActionHost {
            val writes = mutableListOf<String>()
            override suspend fun readGlobal(name: String): String? = null
            override suspend fun writeGlobal(name: String, value: String) {
                if (name == "broken") error("Storage unavailable")
                writes += "$name=$value"
            }
            override suspend fun setLayerVisibility(layerId: String, visible: Boolean) = Unit
            override suspend fun startAnimation(layerId: String) = Unit
        }
        val flow = ProjectFlow(
            id = "failure", name = "Stop on host failure",
            actions = listOf(
                ProjectFlowAction("first", FlowActionType.SET_GLOBAL, "ready", "yes"),
                ProjectFlowAction("second", FlowActionType.SET_GLOBAL, "broken", "no"),
                ProjectFlowAction("third", FlowActionType.SET_GLOBAL, "later", "no")
            )
        )
        val report = ProjectFlowExecutor(host).execute(flow)
        assertFalse(report.succeeded)
        assertEquals(listOf("first"), report.completedActionIds)
        assertEquals("second", report.failedActionId)
        assertEquals("Storage unavailable", report.error)
        assertEquals(listOf("ready=yes"), host.writes)
    }

    @Test
    fun httpGetStoresResponseInTargetGlobalInActionOrder() = runBlocking {
        val host = FakeHost()
        val fetched = mutableListOf<String>()
        val fetcher = object : HttpGetFetcher {
            override suspend fun get(url: String): String {
                fetched += url
                return """{"temperature":24}"""
            }
        }
        val flow = ProjectFlow(
            id = "http", name = "Fetch dynamic data",
            actions = listOf(
                ProjectFlowAction("fetch", FlowActionType.HTTP_GET, "weather_json", "https://example.com/data"),
                ProjectFlowAction("after", FlowActionType.SET_GLOBAL, "loaded", "true")
            )
        )
        val report = ProjectFlowExecutor(host, httpGet = fetcher).execute(flow)
        assertTrue(report.succeeded)
        assertEquals(listOf("fetch", "after"), report.completedActionIds)
        assertEquals(listOf("https://example.com/data"), fetched)
        assertEquals("""{"temperature":24}""", host.globals["weather_json"])
        assertEquals("true", host.globals["loaded"])
    }

    @Test
    fun httpGetFailureStopsFlowAndDoesNotWriteGlobal() = runBlocking {
        val host = FakeHost()
        val fetcher = object : HttpGetFetcher {
            override suspend fun get(url: String): String = error("Network unavailable")
        }
        val flow = ProjectFlow(
            id = "http-fail", name = "Network failure",
            actions = listOf(
                ProjectFlowAction("fetch", FlowActionType.HTTP_GET, "payload", "https://example.com/data"),
                ProjectFlowAction("after", FlowActionType.SET_GLOBAL, "later", "yes")
            )
        )
        val report = ProjectFlowExecutor(host, httpGet = fetcher).execute(flow)
        assertFalse(report.succeeded)
        assertEquals("fetch", report.failedActionId)
        assertEquals("Network unavailable", report.error)
        assertTrue(host.globals.isEmpty())
    }

    @Test
    fun httpGetRequiresHttpsAndValidGlobalTarget() {
        assertFalse(ProjectFlowRuntime.validateActions(listOf(
            ProjectFlowAction("fetch", FlowActionType.HTTP_GET, "bad-name", "https://example.com/data")
        )))
        assertFalse(ProjectFlowRuntime.validateActions(listOf(
            ProjectFlowAction("fetch", FlowActionType.HTTP_GET, "payload", "http://example.com/data")
        )))
        assertTrue(ProjectFlowRuntime.validateActions(listOf(
            ProjectFlowAction("fetch", FlowActionType.HTTP_GET, "payload", "https://example.com/data")
        )))
    }

    @Test
    fun httpGetInMixedFlowIsExecutedAtItsAuthoredPosition() = runBlocking {
        val host = FakeHost()
        val fetcher = object : HttpGetFetcher {
            override suspend fun get(url: String): String = "remote"
        }
        val flow = ProjectFlow(
            id = "mixed", name = "Mixed actions",
            actions = listOf(
                ProjectFlowAction("before", FlowActionType.SET_GLOBAL, "state", "starting"),
                ProjectFlowAction("http", FlowActionType.HTTP_GET, "remote_data", "https://example.com"),
                ProjectFlowAction("after", FlowActionType.SET_GLOBAL, "state", "finished")
            )
        )
        val report = ProjectFlowExecutor(host, httpGet = fetcher).execute(flow)
        assertTrue(report.succeeded)
        assertEquals(listOf("before", "http", "after"), report.completedActionIds)
        assertEquals("remote", host.globals["remote_data"])
        assertEquals("finished", host.globals["state"])
    }

    @Test
    fun rssGetFetchesFeedAndStoresEscapedItemsAsJsonGlobal() = runBlocking {
        val host = FakeHost()
        val urls = mutableListOf<String>()
        val fetcher = object : HttpGetFetcher {
            override suspend fun get(url: String): String {
                urls += url
                return """<rss><channel><item><title>News &amp; Updates</title><description>Quote: "hello"</description><link>https://example.com/story</link></item></channel></rss>"""
            }
        }
        val flow = ProjectFlow(
            id = "rss", name = "RSS feed",
            actions = listOf(ProjectFlowAction("rss", FlowActionType.RSS_GET, "feed_items", "https://example.com/feed.xml"))
        )
        val report = ProjectFlowExecutor(host, httpGet = fetcher).execute(flow)
        assertTrue(report.succeeded)
        assertEquals(listOf("https://example.com/feed.xml"), urls)
        assertEquals(
            """[{"title":"News & Updates","description":"Quote: \\"hello\\"","link":"https://example.com/story"}]""",
            host.globals["feed_items"]
        )
    }

    @Test
    fun xmlXPathFetchesDocumentAndStoresSelectedText() = runBlocking {
        val host = FakeHost()
        val fetcher = object : HttpGetFetcher {
            override suspend fun get(url: String): String =
                """<weather><current><temperature>24</temperature></current></weather>"""
        }
        val flow = ProjectFlow(
            id = "xml", name = "XML value",
            actions = listOf(ProjectFlowAction(
                "xpath", FlowActionType.XML_XPATH, "temperature",
                "https://example.com/weather.xml", selector = "/weather/current/temperature"
            ))
        )
        val report = ProjectFlowExecutor(host, httpGet = fetcher).execute(flow)
        assertTrue(report.succeeded)
        assertEquals("24", host.globals["temperature"])
    }

    @Test
    fun rssNetworkFailureDoesNotWriteTargetGlobal() = runBlocking {
        val host = FakeHost()
        val fetcher = object : HttpGetFetcher {
            override suspend fun get(url: String): String = error("Feed unavailable")
        }
        val flow = ProjectFlow(
            id = "rss-fail", name = "RSS failure",
            actions = listOf(ProjectFlowAction("rss", FlowActionType.RSS_GET, "feed", "https://example.com/feed.xml"))
        )
        val report = ProjectFlowExecutor(host, httpGet = fetcher).execute(flow)
        assertFalse(report.succeeded)
        assertEquals("rss", report.failedActionId)
        assertTrue(host.globals.isEmpty())
    }
}
