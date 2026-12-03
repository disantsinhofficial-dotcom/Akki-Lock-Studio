package com.example

import com.example.data.AnimationKeyframe
import com.example.data.ProjectRuntime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProjectRuntimeTest {
    @Test
    fun evaluatesArithmeticAndNamedGlobals() {
        assertEquals(25.0, ProjectRuntime.evaluateFormula("(battery + 10) / 2", mapOf("battery" to 40.0))!!, 0.0001)
    }

    @Test
    fun rejectsUnknownNamesAndDivisionByZero() {
        assertNull(ProjectRuntime.evaluateFormula("missing + 1", emptyMap()))
        assertNull(ProjectRuntime.evaluateFormula("10 / 0", emptyMap()))
    }

    @Test
    fun repeatCountAllowsAdditionalCyclesAndZeroLoopsForever() {
        assertEquals(false, ProjectRuntime.shouldStopAnimation(true, 1, 1))
        assertEquals(true, ProjectRuntime.shouldStopAnimation(true, 1, 2))
        assertEquals(false, ProjectRuntime.shouldStopAnimation(true, 0, 100))
        assertEquals(true, ProjectRuntime.shouldStopAnimation(false, 0, 0))
    }

    @Test
    fun interpolatesKeyframesWithEasing() {
        val frames = listOf(
            AnimationKeyframe(0L, "alpha", 0f, "LINEAR"),
            AnimationKeyframe(1000L, "alpha", 1f, "EASE_IN")
        )
        assertEquals(0.25f, ProjectRuntime.keyframeValue(frames, "alpha", 500L)!!, 0.0001f)
    }

    @Test
    fun ignoresInvalidAndDuplicateKeyframeTimesSafely() {
        val frames = listOf(
            AnimationKeyframe(0L, "x", 10f),
            AnimationKeyframe(100L, "x", 20f),
            AnimationKeyframe(100L, "x", 30f),
            AnimationKeyframe(-1L, "x", 999f)
        )
        assertEquals(20f, ProjectRuntime.keyframeValue(frames, "x", 100L)!!, 0.0001f)
        assertNull(ProjectRuntime.keyframeValue(emptyList(), "x", 10L))
    }
}
