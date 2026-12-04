package com.example.wallpaper

import com.example.data.AnimationType
import kotlin.math.PI
import kotlin.math.sin

/** Time-based, deterministic transforms shared by the live wallpaper renderer. */
object LayerAnimationEngine {
    data class Transform(val scale: Float, val alpha: Float, val rotation: Float, val offsetY: Float)

    fun evaluate(type: AnimationType, elapsedMs: Long, durationMs: Long, loop: Boolean, repeatCount: Int = 0, autoReverse: Boolean = false): Transform {
        if (type == AnimationType.NONE) return Transform(1f, 1f, 0f, 0f)
        val duration = durationMs.coerceAtLeast(250L)
        val time = com.example.data.ProjectRuntime.animationTimeMs(elapsedMs, duration, loop, repeatCount, autoReverse)
        val phase = time.toFloat() / duration.toFloat()
        val wave = sin(phase * 2f * PI.toFloat())
        return when (type) {
            AnimationType.PULSE -> Transform(1f + 0.12f * wave, 1f, 0f, 0f)
            AnimationType.ROTATE -> Transform(1f, 1f, 360f * phase, 0f)
            AnimationType.FLOAT -> Transform(1f, 1f, 0f, 12f * wave)
            AnimationType.FADE -> Transform(1f, 0.25f + 0.75f * (wave + 1f) / 2f, 0f, 0f)
            AnimationType.GLOW -> Transform(1f + 0.025f * wave, 0.65f + 0.35f * (wave + 1f) / 2f, 0f, 0f)
            AnimationType.NONE -> Transform(1f, 1f, 0f, 0f)
        }
    }
}
