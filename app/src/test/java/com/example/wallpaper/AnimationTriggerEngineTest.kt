package com.example.wallpaper

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AnimationTriggerEngineTest {
    @Test fun alwaysAndLoopStartWithWallpaperSession() {
        assertEquals(100L, AnimationTriggerEngine.startTime(AnimationTriggerEngine.Mode.ALWAYS, 100L, null, 900L))
        assertEquals(100L, AnimationTriggerEngine.startTime(AnimationTriggerEngine.Mode.LOOP, 100L, null, 900L))
    }

    @Test fun tapAndUnlockWaitForTheirEvents() {
        assertNull(AnimationTriggerEngine.startTime(AnimationTriggerEngine.Mode.TAP, 100L, null, 900L))
        assertEquals(700L, AnimationTriggerEngine.startTime(AnimationTriggerEngine.Mode.TAP, 100L, 700L, 900L))
        assertEquals(800L, AnimationTriggerEngine.startTime(AnimationTriggerEngine.Mode.UNLOCK, 100L, 800L, 900L))
    }

    @Test fun timedStartsOnIntervalBoundaries() {
        assertNull(AnimationTriggerEngine.startTime(AnimationTriggerEngine.Mode.TIMED, 100L, null, 1099L, 1000L))
        assertEquals(1100L, AnimationTriggerEngine.startTime(AnimationTriggerEngine.Mode.TIMED, 100L, null, 1150L, 1000L))
        assertEquals(2100L, AnimationTriggerEngine.startTime(AnimationTriggerEngine.Mode.TIMED, 100L, null, 2200L, 1000L))
    }

    @Test fun finiteAndLoopingAnimationsScheduleFramesCorrectly() {
        assertTrue(AnimationTriggerEngine.shouldContinueFrames(AnimationTriggerEngine.Mode.TAP, 100L, 500L, 1000L, false))
        assertFalse(AnimationTriggerEngine.shouldContinueFrames(AnimationTriggerEngine.Mode.TAP, 100L, 1200L, 1000L, false))
        assertTrue(AnimationTriggerEngine.shouldContinueFrames(AnimationTriggerEngine.Mode.TAP, 100L, 1200L, 1000L, true))
        assertTrue(AnimationTriggerEngine.shouldContinueFrames(AnimationTriggerEngine.Mode.TIMED, 100L, 1200L, 1000L, false))
    }
}
