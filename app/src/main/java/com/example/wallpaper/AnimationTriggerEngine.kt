package com.example.wallpaper

/** Resolves when a layer animation is allowed to begin for each trigger mode. */
object AnimationTriggerEngine {
    enum class Mode { ALWAYS, TAP, UNLOCK, LOOP, TIMED }

    fun parse(value: String?): Mode =
        runCatching { Mode.valueOf(value.orEmpty().trim().uppercase()) }.getOrDefault(Mode.ALWAYS)

    fun startTime(
        mode: Mode,
        projectStartedAt: Long,
        eventStartedAt: Long?,
        now: Long,
        intervalMs: Long = 60_000L
    ): Long? = when (mode) {
        Mode.ALWAYS, Mode.LOOP -> projectStartedAt
        Mode.TAP, Mode.UNLOCK -> eventStartedAt
        Mode.TIMED -> {
            val interval = intervalMs.coerceAtLeast(1_000L)
            val elapsed = now - projectStartedAt
            if (elapsed < interval) null
            else projectStartedAt + (elapsed / interval) * interval
        }
    }

    fun shouldContinueFrames(
        mode: Mode,
        startTime: Long?,
        now: Long,
        durationMs: Long,
        looping: Boolean
    ): Boolean {
        if (startTime == null) return false
        if (mode == Mode.TIMED || mode == Mode.LOOP || looping) return true
        return now - startTime < durationMs.coerceAtLeast(1L)
    }
}
