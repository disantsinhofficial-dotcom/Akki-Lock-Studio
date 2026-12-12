package com.example.data

import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProjectFlowRuntimeTest {
    private val now = ZonedDateTime.of(2026, 12, 12, 7, 0, 0, 0, ZoneId.of("Asia/Kolkata"))

    @Test
    fun matchesManualAndTouchTriggersOnlyForMatchingEvents() {
        val manual = ProjectFlow("m", "Manual")
        val touch = ProjectFlow("t", "Touch", trigger = FlowTriggerType.TOUCH, triggerValue = "clock")
        val flows = listOf(manual, touch)
        assertEquals(listOf(manual), ProjectFlowRuntime.matchingFlows(flows, ProjectFlowRuntime.Event(manual = true, now = now)))
        assertEquals(listOf(touch), ProjectFlowRuntime.matchingFlows(flows, ProjectFlowRuntime.Event(touchedLayerId = "clock", now = now)))
        assertTrue(ProjectFlowRuntime.matchingFlows(flows, ProjectFlowRuntime.Event(now = now)).isEmpty())
    }

    @Test
    fun intervalTriggerHonorsLastRunAndFormulaTriggerUsesGlobals() {
        val interval = ProjectFlow("i", "Every minute", trigger = FlowTriggerType.INTERVAL, triggerValue = "60000")
        val formula = ProjectFlow("f", "Battery", trigger = FlowTriggerType.FORMULA, triggerValue = "battery < 20")
        val nowMs = now.toInstant().toEpochMilli()
        val event = ProjectFlowRuntime.Event(
            now = now, lastTriggeredAtMs = mapOf("i" to nowMs - 60_000L),
            globals = mapOf("battery" to 10.0)
        )
        assertEquals(listOf(interval, formula), ProjectFlowRuntime.matchingFlows(listOf(interval, formula), event))
        assertTrue(ProjectFlowRuntime.matchingFlows(listOf(interval), event.copy(lastTriggeredAtMs = mapOf("i" to nowMs))).isEmpty())
    }

    @Test
    fun cronSupportsListsRangesAndStepsInProvidedTimezone() {
        assertTrue(ProjectFlowRuntime.matchesCron("0 7 * * *", now))
        assertTrue(ProjectFlowRuntime.matchesCron("0,15,30,45 7 * 12 *", now))
        assertTrue(ProjectFlowRuntime.matchesCron("*/15 7 1-20 12 5", now))
        assertFalse(ProjectFlowRuntime.matchesCron("1 7 * * *", now))
        assertFalse(ProjectFlowRuntime.matchesCron("*/0 7 * * *", now))
        assertFalse(ProjectFlowRuntime.matchesCron("* * *", now))
    }

    @Test
    fun validatesActionsWithoutExecutingSideEffects() {
        assertTrue(ProjectFlowRuntime.validateActions(listOf(
            ProjectFlowAction("a", FlowActionType.SET_GLOBAL, target = "status", value = "ready"),
            ProjectFlowAction("b", FlowActionType.INCREMENT_GLOBAL, target = "count", value = "1.5"),
            ProjectFlowAction("c", FlowActionType.DELAY, delayMs = 1000),
            ProjectFlowAction("d", FlowActionType.HTTP_GET, value = "https://example.com/status"),
            ProjectFlowAction("e", FlowActionType.SET_LAYER_VISIBILITY, target = "clock", value = "false"),
            ProjectFlowAction("f", FlowActionType.START_ANIMATION, target = "clock")
        )))
        assertFalse(ProjectFlowRuntime.validateActions(listOf(
            ProjectFlowAction("bad", FlowActionType.HTTP_GET, value = "http://example.com")
        )))
        assertFalse(ProjectFlowRuntime.validateActions(listOf(
            ProjectFlowAction("bad", FlowActionType.DELAY, delayMs = 600_000)
        )))
    }
}
