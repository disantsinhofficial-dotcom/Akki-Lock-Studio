package com.example.data

import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors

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
    fun manualTriggerRunsOnlyEnabledManualFlowsWhenRequested() {
        val manual = ProjectFlow("manual", "Manual")
        val disabled = ProjectFlow("disabled", "Disabled", enabled = false)
        val touch = ProjectFlow("touch", "Touch", trigger = FlowTriggerType.TOUCH, triggerValue = "*")
        assertEquals(
            listOf(manual),
            ProjectFlowRuntime.matchingFlows(
                listOf(manual, disabled, touch),
                ProjectFlowRuntime.Event(manual = true, now = now)
            )
        )
        assertTrue(ProjectFlowRuntime.matchingFlows(listOf(manual), ProjectFlowRuntime.Event(now = now)).isEmpty())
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
    fun intervalTriggerRejectsNonpositiveAndOverflowingIntervals() {
        val zero = ProjectFlow("zero", "Zero", trigger = FlowTriggerType.INTERVAL, triggerValue = "0")
        val negative = ProjectFlow("negative", "Negative", trigger = FlowTriggerType.INTERVAL, triggerValue = "-1000")
        val tooShort = ProjectFlow("short", "Too short", trigger = FlowTriggerType.INTERVAL, triggerValue = "1")
        val validMinimum = ProjectFlow("minimum", "Minimum", trigger = FlowTriggerType.INTERVAL, triggerValue = "1000")
        val huge = ProjectFlow("huge", "Huge", trigger = FlowTriggerType.INTERVAL, triggerValue = Long.MAX_VALUE.toString())
        val nowMs = now.toInstant().toEpochMilli()
        val previous = nowMs - 1L

        assertTrue(ProjectFlowRuntime.matchingFlows(listOf(zero, negative, tooShort), ProjectFlowRuntime.Event(now = now)).isEmpty())
        assertEquals(
            listOf(validMinimum),
            ProjectFlowRuntime.matchingFlows(
                listOf(validMinimum),
                ProjectFlowRuntime.Event(now = now, lastTriggeredAtMs = mapOf("minimum" to nowMs - 1_000L))
            )
        )
        assertTrue(
            ProjectFlowRuntime.matchingFlows(
                listOf(huge),
                ProjectFlowRuntime.Event(now = now, lastTriggeredAtMs = mapOf("huge" to previous))
            ).isEmpty()
        )
    }

    @Test
    fun cronAcceptsBothSundayRepresentations() {
        val sunday = now.with(java.time.DayOfWeek.SUNDAY).withHour(7).withMinute(0)
        assertTrue(ProjectFlowRuntime.isValidCron("0 7 * * 0"))
        assertTrue(ProjectFlowRuntime.isValidCron("0 7 * * 7"))
        assertTrue(ProjectFlowRuntime.matchesCron("0 7 * * 0", sunday))
        assertTrue(ProjectFlowRuntime.matchesCron("0 7 * * 7", sunday))
    }

    @Test
    fun cronSupportsListsRangesAndStepsInProvidedTimezone() {
        assertTrue(ProjectFlowRuntime.matchesCron("0 7 * * *", now))
        assertTrue(ProjectFlowRuntime.matchesCron("0,15,30,45 7 * 12 *", now))
        assertTrue(ProjectFlowRuntime.matchesCron("*/15 7 1-20 12 6", now))
        assertFalse(ProjectFlowRuntime.matchesCron("1 7 * * *", now))
        assertFalse(ProjectFlowRuntime.matchesCron("*/0 7 * * *", now))
        assertFalse(ProjectFlowRuntime.matchesCron("0,,15 7 * * *", now))
        assertFalse(ProjectFlowRuntime.matchesCron("0, 7 * * *", now))
        assertFalse(ProjectFlowRuntime.matchesCron("0- 7 * * *", now))
        assertFalse(ProjectFlowRuntime.matchesCron("* * *", now))
    }

    @Test
    fun scheduledMatchingIncludesOnlyDueIntervalAndCronFlowsOncePerMinute() {
        val interval = ProjectFlow("interval", "Every minute", trigger = FlowTriggerType.INTERVAL, triggerValue = "60000")
        val cron = ProjectFlow("cron", "At seven", trigger = FlowTriggerType.CRON, triggerValue = "0 7 * * *")
        val manual = ProjectFlow("manual", "Manual")
        val nowMs = now.toInstant().toEpochMilli()
        val flows = listOf(interval, cron, manual)

        val firstTick = ProjectFlowRuntime.matchingScheduledFlows(flows, ProjectFlowRuntime.Event(now = now))
        assertEquals(listOf(interval, cron), firstTick)

        val sameMinute = ProjectFlowRuntime.matchingScheduledFlows(
            flows,
            ProjectFlowRuntime.Event(
                now = now.plusSeconds(20),
                lastTriggeredAtMs = mapOf("interval" to nowMs, "cron" to nowMs)
            )
        )
        assertTrue(sameMinute.isEmpty())

        val nextInterval = ProjectFlowRuntime.matchingScheduledFlows(
            listOf(interval),
            ProjectFlowRuntime.Event(
                now = now.plusSeconds(60),
                lastTriggeredAtMs = mapOf("interval" to nowMs)
            )
        )
        assertEquals(listOf(interval), nextInterval)
    }

    @Test
    fun cronSupportsStepFromExplicitStartingValue() {
        val atMinuteFive = now.withMinute(5)
        val atMinuteTen = now.withMinute(10)
        assertTrue(ProjectFlowRuntime.matchesCron("5/15 7 * * *", atMinuteFive))
        assertFalse(ProjectFlowRuntime.matchesCron("5/15 7 * * *", atMinuteTen))
    }

    @Test
    fun cronDoesNotRefireWhenWallClockMovesBackwards() {
        val cron = ProjectFlow("cron", "At seven", trigger = FlowTriggerType.CRON, triggerValue = "0 7 * * *")
        val nowMs = now.toInstant().toEpochMilli()
        val clockMovedBack = ProjectFlowRuntime.matchingScheduledFlows(
            listOf(cron),
            ProjectFlowRuntime.Event(
                now = now,
                lastTriggeredAtMs = mapOf("cron" to nowMs + 60_000L)
            )
        )
        assertTrue(clockMovedBack.isEmpty())
    }

    @Test
    fun validatesFlowTriggerConfigurationBeforeSave() {
        assertTrue(ProjectFlowRuntime.validateFlow(ProjectFlow("manual", "Manual")))
        assertTrue(ProjectFlowRuntime.validateFlow(ProjectFlow("touch", "Touch", trigger = FlowTriggerType.TOUCH, triggerValue = "*")))
        assertFalse(ProjectFlowRuntime.validateFlow(ProjectFlow("touch-bad", "Touch", trigger = FlowTriggerType.TOUCH)))
        assertTrue(ProjectFlowRuntime.validateFlow(ProjectFlow("interval", "Interval", trigger = FlowTriggerType.INTERVAL, triggerValue = "1000")))
        assertFalse(ProjectFlowRuntime.validateFlow(ProjectFlow("interval-bad", "Interval", trigger = FlowTriggerType.INTERVAL, triggerValue = "999")))
        assertTrue(ProjectFlowRuntime.validateFlow(ProjectFlow("cron", "Cron", trigger = FlowTriggerType.CRON, triggerValue = "*/5 7 * 1-12 1,3,5")))
        assertFalse(ProjectFlowRuntime.validateFlow(ProjectFlow("cron-bad", "Cron", trigger = FlowTriggerType.CRON, triggerValue = "70 7 * * *")))
        assertFalse(ProjectFlowRuntime.validateFlow(ProjectFlow("formula-bad", "Formula", trigger = FlowTriggerType.FORMULA)))
    }

    @Test
    fun validatesAllFlowsAndRejectsDuplicateFlowIds() {
        val flow = ProjectFlow("same", "Valid")
        assertTrue(ProjectFlowRuntime.validateFlows(listOf(flow)))
        assertFalse(ProjectFlowRuntime.validateFlows(listOf(flow, flow.copy(name = "Duplicate"))))
    }

    @Test
    fun rejectsDuplicateActionIdsBeforeExecution() {
        assertFalse(ProjectFlowRuntime.validateActions(listOf(
            ProjectFlowAction("same", FlowActionType.SET_GLOBAL, target = "first", value = "1"),
            ProjectFlowAction("same", FlowActionType.SET_GLOBAL, target = "second", value = "2")
        )))
    }

    @Test
    fun validatesActionsWithoutExecutingSideEffects() {
        assertTrue(ProjectFlowRuntime.validateActions(listOf(
            ProjectFlowAction("a", FlowActionType.SET_GLOBAL, target = "status", value = "ready"),
            ProjectFlowAction("b", FlowActionType.INCREMENT_GLOBAL, target = "count", value = "1.5"),
            ProjectFlowAction("c", FlowActionType.DELAY, delayMs = 1000),
            ProjectFlowAction("d", FlowActionType.HTTP_GET, target = "status", value = "https://example.com/status"),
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
    @Test
    fun scheduledOccurrenceGateClaimsEachOccurrenceOnlyOnceAcrossEngines() {
        val flowId = "interval-" + java.util.UUID.randomUUID()
        assertTrue(ProjectFlowRuntime.claimScheduledOccurrence(flowId, "interval:60000"))
        assertFalse(ProjectFlowRuntime.claimScheduledOccurrence(flowId, "interval:60000"))
        assertTrue(ProjectFlowRuntime.claimScheduledOccurrence(flowId, "interval:120000"))
        assertFalse(ProjectFlowRuntime.claimScheduledOccurrence("", "interval:180000"))
    }

    @Test
    fun scheduledOccurrenceKeyTracksIntervalDeadlineAndCronMinute() {
        val interval = ProjectFlow(
            "interval-key-" + java.util.UUID.randomUUID(),
            "Interval",
            trigger = FlowTriggerType.INTERVAL,
            triggerValue = "60000"
        )
        assertEquals("interval:first", ProjectFlowRuntime.scheduledOccurrenceKey(interval, null, now))
        assertEquals(
            "interval:61000",
            ProjectFlowRuntime.scheduledOccurrenceKey(interval, 1000L, now)
        )
        val cron = ProjectFlow(
            "cron-key-" + java.util.UUID.randomUUID(),
            "Cron",
            trigger = FlowTriggerType.CRON,
            triggerValue = "* * * * *"
        )
        assertEquals(
            "cron:" + (now.toInstant().toEpochMilli() / 60_000L),
            ProjectFlowRuntime.scheduledOccurrenceKey(cron, null, now)
        )
    }

    @Test
    fun scheduledOccurrenceGateAllowsOnlyOneConcurrentEngineToClaimOccurrence() {
        val flowId = "concurrent-scheduled-" + java.util.UUID.randomUUID()
        val workers = 12
        val ready = CountDownLatch(workers)
        val start = CountDownLatch(1)
        val executor = Executors.newFixedThreadPool(workers)
        try {
            val attempts = (0 until workers).map {
                executor.submit<Boolean> {
                    ready.countDown()
                    start.await()
                    ProjectFlowRuntime.claimScheduledOccurrence(flowId, "cron:minute-123")
                }
            }
            ready.await()
            start.countDown()
            assertEquals(1, attempts.count { it.get() })
        } finally {
            executor.shutdownNow()
        }
    }

    @Test
    fun manualRequestGateClaimsEachRequestOnlyOnceAcrossEngines() {
        val requestId = "manual-request-${java.util.UUID.randomUUID()}"
        assertTrue(ProjectFlowRuntime.claimManualRequest(requestId))
        assertFalse(ProjectFlowRuntime.claimManualRequest(requestId))
        assertTrue(ProjectFlowRuntime.claimManualRequest("$requestId-next"))
        assertFalse(ProjectFlowRuntime.claimManualRequest(""))
    }

    @Test
    fun manualRequestGateAllowsOnlyOneConcurrentEngineToClaimRequest() {
        val requestId = "concurrent-manual-request-${java.util.UUID.randomUUID()}"
        val workers = 12
        val ready = CountDownLatch(workers)
        val start = CountDownLatch(1)
        val executor = Executors.newFixedThreadPool(workers)
        try {
            val attempts = (0 until workers).map {
                executor.submit<Boolean> {
                    ready.countDown()
                    start.await()
                    ProjectFlowRuntime.claimManualRequest(requestId)
                }
            }
            ready.await()
            start.countDown()
            assertEquals(1, attempts.count { it.get() })
        } finally {
            executor.shutdownNow()
        }
    }

}
