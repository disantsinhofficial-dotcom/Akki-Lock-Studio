package com.example.wallpaper

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SensorMotionRuntimeTest {
    @Test
    fun accelerometerOffsetsStayWithinConfiguredSensitivity() {
        val runtime = SensorMotionRuntime()
        runtime.updateAccelerometer(9.81f, -9.81f)
        assertTrue(kotlin.math.abs(runtime.offsetX(18f)) <= 18f)
        assertTrue(kotlin.math.abs(runtime.offsetY(18f)) <= 18f)
    }

    @Test
    fun gyroscopeIgnoresFirstAndNonIncreasingTimestamps() {
        val runtime = SensorMotionRuntime()
        runtime.updateGyroscope(1f, 1f, 1_000_000_000L)
        val first = runtime.offsetX(20f)
        runtime.updateGyroscope(1f, 1f, 900_000_000L)
        assertEquals(first, runtime.offsetX(20f), 0.0001f)
    }

    @Test
    fun invalidSamplesAndSensitivityCannotProduceNonFiniteOffsets() {
        val runtime = SensorMotionRuntime()
        runtime.updateAccelerometer(Float.NaN, Float.POSITIVE_INFINITY)
        runtime.updateGyroscope(Float.NaN, Float.NEGATIVE_INFINITY, 1L)
        assertTrue(runtime.offsetX(Float.NaN).isFinite())
        assertTrue(runtime.offsetY(Float.POSITIVE_INFINITY).isFinite())
    }

    @Test
    fun resetClearsAccumulatedMotion() {
        val runtime = SensorMotionRuntime()
        runtime.updateAccelerometer(0f, -9.81f)
        runtime.updateGyroscope(1f, 1f, 1_000_000_000L)
        runtime.updateGyroscope(1f, 1f, 1_020_000_000L)
        runtime.reset()
        assertEquals(0f, runtime.offsetX(20f), 0.0001f)
        assertEquals(0f, runtime.offsetY(20f), 0.0001f)
    }

    @Test
    fun zeroSensitivityDisablesParallax() {
        val runtime = SensorMotionRuntime()
        runtime.updateAccelerometer(9.81f, -9.81f)
        assertEquals(0f, runtime.offsetX(0f), 0.0001f)
        assertEquals(0f, runtime.offsetY(0f), 0.0001f)
    }
}
