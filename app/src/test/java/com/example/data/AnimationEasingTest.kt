package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AnimationEasingTest {
    @Test
    fun repeatCountLimitsCyclesAndKeepsFinalEndpoint() {
        assertEquals(50L, ProjectRuntime.animationTimeMs(250L, 100L, true, 2, false))
        assertEquals(100L, ProjectRuntime.animationTimeMs(300L, 100L, true, 2, false))
        assertTrue(ProjectRuntime.isAnimationActive(299L, 100L, true, 2))
        assertTrue(!ProjectRuntime.isAnimationActive(300L, 100L, true, 2))
    }

    @Test
    fun autoReverseAlternatesDirectionAndEndsAtCorrectEndpoint() {
        assertEquals(25L, ProjectRuntime.animationTimeMs(25L, 100L, true, 2, true))
        assertEquals(75L, ProjectRuntime.animationTimeMs(125L, 100L, true, 2, true))
        assertEquals(0L, ProjectRuntime.animationTimeMs(200L, 100L, true, 2, true))
    }

    @Test
    fun zeroRepeatCountLoopsOnlyWhenLoopIsEnabled() {
        assertEquals(25L, ProjectRuntime.animationTimeMs(125L, 100L, true, 0, false))
        assertEquals(100L, ProjectRuntime.animationTimeMs(125L, 100L, false, 0, false))
        assertTrue(ProjectRuntime.isAnimationActive(100_000L, 100L, true, 0))
        assertTrue(!ProjectRuntime.isAnimationActive(100L, 100L, false, 0))
    }

    @Test
    fun repeatCountIsIgnoredWhenLoopIsDisabled() {
        assertEquals(100L, ProjectRuntime.animationTimeMs(125L, 100L, false, 5, false))
        assertTrue(!ProjectRuntime.isAnimationActive(100L, 100L, false, 5))
    }

    @Test
    fun easingSamplesAreOrderedNormalizedAndMatchRuntimeCurve() {
        val samples = ProjectRuntime.easingSamples("EASE_IN_OUT", 5)
        assertEquals(5, samples.size)
        assertEquals(0f, samples.first().first, 0f)
        assertEquals(1f, samples.last().first, 0f)
        samples.forEachIndexed { index, sample ->
            assertEquals(index / 4f, sample.first, 0.0001f)
            assertEquals(ProjectRuntime.applyEasing(sample.first, "EASE_IN_OUT"), sample.second, 0.0001f)
        }
    }

    @Test
    fun easingSampleCountIsSafelyClamped() {
        assertEquals(2, ProjectRuntime.easingSamples("LINEAR", 0).size)
        assertEquals(501, ProjectRuntime.easingSamples("LINEAR", 900).size)
    }

    @Test
    fun customBezierHonorsControlPointsAndEndpoints() {
        assertEquals(0f, ProjectRuntime.applyEasing(0f, "CUBIC_BEZIER", 0.1f, 0.8f, 0.9f, 0.2f), 0.0001f)
        assertEquals(1f, ProjectRuntime.applyEasing(1f, "CUBIC_BEZIER", 0.1f, 0.8f, 0.9f, 0.2f), 0.0001f)
        val easeOut = ProjectRuntime.applyEasing(0.25f, "CUBIC_BEZIER", 0.1f, 0.8f, 0.9f, 1f)
        val easeIn = ProjectRuntime.applyEasing(0.25f, "CUBIC_BEZIER", 0.1f, 0f, 0.9f, 0.2f)
        assertTrue("control points should change the curve", easeOut > easeIn)
    }

    @Test
    fun customBezierKeyframeInterpolationUsesStoredControlPoints() {
        val frames = listOf(
            AnimationKeyframe(0L, "x", 0f),
            AnimationKeyframe(1000L, "x", 100f, "CUBIC_BEZIER", 0.1f, 0.9f, 0.9f, 1f)
        )
        val expected = ProjectRuntime.applyEasing(0.5f, "CUBIC_BEZIER", 0.1f, 0.9f, 0.9f, 1f) * 100f
        assertEquals(expected, ProjectRuntime.keyframeValue(frames, "x", 500L)!!, 0.001f)
    }

    @Test
    fun standardCurvesKeepEndpointsAndExpectedMidpoints() {
        assertEquals(0f, ProjectRuntime.applyEasing(0f, "LINEAR"), 0.0001f)
        assertEquals(1f, ProjectRuntime.applyEasing(1f, "EASE_IN_OUT"), 0.0001f)
        assertEquals(
            ProjectRuntime.applyEasing(0.5f, "CUBIC_BEZIER", 0.25f, 0.1f, 0.25f, 1f),
            ProjectRuntime.applyEasing(0.5f, "CUBIC_BEZIER"),
            0.0001f
        )
        assertEquals(0.25f, ProjectRuntime.applyEasing(0.5f, "EASE_IN"), 0.0001f)
        assertEquals(0.75f, ProjectRuntime.applyEasing(0.5f, "EASE_OUT"), 0.0001f)
    }

    @Test
    fun bounceAndElasticCurvesRemainFiniteAndReachEndpoints() {
        listOf("BOUNCE", "ELASTIC").forEach { curve ->
            assertEquals(0f, ProjectRuntime.applyEasing(0f, curve), 0.0001f)
            assertEquals(1f, ProjectRuntime.applyEasing(1f, curve), 0.0001f)
            for (step in 0..100) {
                val value = ProjectRuntime.applyEasing(step / 100f, curve)
                assertTrue("$curve produced non-finite value", value.isFinite())
            }
        }
    }

    @Test
    fun easingProgressIsClampedToUnitInterval() {
        assertEquals(0f, ProjectRuntime.applyEasing(-2f, "LINEAR"), 0f)
        assertEquals(1f, ProjectRuntime.applyEasing(2f, "LINEAR"), 0f)
    }

    @Test
    fun keyframeInterpolationUsesAdvancedEasingOnDestinationFrame() {
        val frames = listOf(
            AnimationKeyframe(0L, "x", 0f),
            AnimationKeyframe(1000L, "x", 100f, "BOUNCE")
        )
        assertEquals(
            ProjectRuntime.applyEasing(0.5f, "BOUNCE") * 100f,
            ProjectRuntime.keyframeValue(frames, "x", 500L)!!,
            0.001f
        )
    }
}
