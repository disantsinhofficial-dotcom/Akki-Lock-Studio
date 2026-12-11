package com.example.wallpaper

import kotlin.math.cos
import kotlin.math.sin

/** Hit testing for a rectangle rotated around its center, matching the wallpaper canvas pivot. */
object LayerTouchHitTest {
    fun contains(
        x: Float,
        y: Float,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        rotationDegrees: Float
    ): Boolean {
        val minX = minOf(left, right)
        val maxX = maxOf(left, right)
        val minY = minOf(top, bottom)
        val maxY = maxOf(top, bottom)
        if (rotationDegrees % 360f == 0f) {
            return x >= minX && x <= maxX && y >= minY && y <= maxY
        }
        val centerX = (minX + maxX) / 2f
        val centerY = (minY + maxY) / 2f
        val radians = Math.toRadians(rotationDegrees.toDouble())
        val cosAngle = cos(radians).toFloat()
        val sinAngle = sin(radians).toFloat()
        val dx = x - centerX
        val dy = y - centerY
        // Apply the inverse of the canvas rotation to map the touch into local layer space.
        val localX = dx * cosAngle + dy * sinAngle + centerX
        val localY = -dx * sinAngle + dy * cosAngle + centerY
        return localX >= minX && localX <= maxX && localY >= minY && localY <= maxY
    }
}
