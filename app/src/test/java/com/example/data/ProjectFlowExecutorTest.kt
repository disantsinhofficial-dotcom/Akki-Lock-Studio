package com.example.data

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
        assertEquals(listOf(
            "global:state=ready", "global:count=3.5",
            "visibility:clock=false", "animation:clock"
        ), host.events)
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
    fun httpActionIsRejectedBeforeAnyLocalSideEffect() = runBlocking {
        val host = FakeHost()
        val flow = ProjectFlow(
            id = "mixed", name = "Mixed",
            actions = listOf(
                ProjectFlowAction("set", FlowActionType.SET_GLOBAL, "x", "1"),
                ProjectFlowAction("http", FlowActionType.HTTP_GET, value = "https://example.com")
            )
        )

        val report = ProjectFlowExecutor(host).execute(flow)

        assertFalse(report.succeeded)
        assertTrue(host.events.isEmpty())
        assertTrue(report.error.orEmpty().contains("HTTP_GET"))
    }
}
