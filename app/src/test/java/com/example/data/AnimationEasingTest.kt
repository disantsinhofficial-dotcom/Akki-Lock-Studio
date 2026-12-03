package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AnimationEasingTest {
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
    fun standardCurvesKeepEndpointsAndExpectedMidpoints() {
        assertEquals(0f, ProjectRuntime.applyEasing(0f, "LINEAR"), 0.0001f)
        assertEquals(1f, ProjectRuntime.applyEasing(1f, "EASE_IN_OUT"), 0.0001f)
        assertEquals(0.5f, ProjectRuntime.applyEasing(0.5f, "CUBIC_BEZIER"), 0.0001f)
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
