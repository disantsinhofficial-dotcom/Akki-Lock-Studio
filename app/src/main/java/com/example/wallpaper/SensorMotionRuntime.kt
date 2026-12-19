package com.example.wallpaper

import kotlin.math.abs

/**
 * Converts gravity and angular-rate sensor samples into a bounded, smoothed
 * parallax offset. Call reset() whenever the wallpaper becomes invisible.
 */
internal class SensorMotionRuntime {
    private var gravityX = 0f
    private var gravityY = 0f
    private var gyroX = 0f
    private var gyroY = 0f
    private var lastGyroTimestampNs = 0L
    private var initialized = false
    private var hasGyroscopeSample = false

    fun updateAccelerometer(x: Float, y: Float) {
        if (!x.isFinite() || !y.isFinite()) return
        if (!initialized) {
            gravityX = x
            gravityY = y
            initialized = true
        } else {
            gravityX = gravityX * 0.82f + x * 0.18f
            gravityY = gravityY * 0.82f + y * 0.18f
        }
    }

    fun updateGyroscope(x: Float, y: Float, timestampNs: Long) {
        if (!x.isFinite() || !y.isFinite()) return
        val previous = lastGyroTimestampNs
        lastGyroTimestampNs = timestampNs
        if (previous == 0L || timestampNs <= previous) return
        hasGyroscopeSample = true
        val dt = ((timestampNs - previous) / 1_000_000_000f).coerceIn(0f, 0.05f)
        gyroX = (gyroX + x * dt).coerceIn(-0.45f, 0.45f)
        gyroY = (gyroY + y * dt).coerceIn(-0.45f, 0.45f)
    }

    fun offsetX(sensitivity: Float): Float = offset((if (initialized) gravityY / 9.81f else 0f) + gyroY, sensitivity)
    fun offsetY(sensitivity: Float): Float = offset((if (initialized) -gravityX / 9.81f else 0f) - gyroX, sensitivity)
    fun hasUsableSensorSample(): Boolean = initialized || hasGyroscopeSample

    fun reset() {
        gravityX = 0f
        gravityY = 0f
        gyroX = 0f
        gyroY = 0f
        lastGyroTimestampNs = 0L
        hasGyroscopeSample = false
        initialized = false
    }

    private fun offset(value: Float, sensitivity: Float): Float {
        val strength = if (sensitivity.isFinite()) sensitivity.coerceIn(0f, 40f) else 0f
        val normalized = if (abs(value) < 0.025f) 0f else value.coerceIn(-1f, 1f)
        return (normalized * strength).coerceIn(-40f, 40f)
    }
}
