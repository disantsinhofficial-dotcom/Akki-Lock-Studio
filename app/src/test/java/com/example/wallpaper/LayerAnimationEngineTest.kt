package com.example.wallpaper

import com.example.data.AnimationType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LayerAnimationEngineTest {
    @Test
    fun finitePulseStopsAtItsFinalCycle() {
        val mid = LayerAnimationEngine.evaluate(AnimationType.PULSE, 62L, 250L, true, 1, false)
        val ended = LayerAnimationEngine.evaluate(AnimationType.PULSE, 500L, 250L, true, 1, false)
        assertTrue(mid.scale > 1f)
        assertEquals(1f, ended.scale, 0.0001f)
    }

    @Test
    fun autoReverseReturnsToStartAtEndOfSecondCycle() {
        val firstEnd = LayerAnimationEngine.evaluate(AnimationType.ROTATE, 250L, 250L, true, 1, true)
        val secondEnd = LayerAnimationEngine.evaluate(AnimationType.ROTATE, 500L, 250L, true, 1, true)
        assertEquals(360f, firstEnd.rotation, 0.001f)
        assertEquals(0f, secondEnd.rotation, 0.001f)
    }

    @Test
    fun infiniteLoopContinuesAfterManyCycles() {
        val transform = LayerAnimationEngine.evaluate(AnimationType.FLOAT, 10_025L, 250L, true, 0, true)
        assertTrue(transform.offsetY.isFinite())
        assertTrue(transform.offsetY > 0f)
    }
}
