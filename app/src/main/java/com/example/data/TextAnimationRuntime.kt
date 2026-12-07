package com.example.data

import kotlin.math.floor

/** Pure, deterministic timing helpers for character-, word- and typewriter-style text entrances. */
object TextAnimationRuntime {
    data class Frame(
        val visibleUnits: Int,
        val totalUnits: Int,
        val unitProgress: List<Float>,
        val showCursor: Boolean,
        val isFinished: Boolean
    )

    /**
     * Units are Unicode code points (not UTF-16 chars) for CHARACTER/TYPEWRITER/STAGGER,
     * and whitespace-delimited words for WORD. Each unit enters over durationMs / unitCount;
     * staggerMs offsets successive units. The existing layer animation loop/repeat policy applies.
     */
    fun evaluate(
        text: String,
        mode: String,
        elapsedMs: Long,
        durationMs: Long,
        staggerMs: Long = 35L,
        showTypewriterCursor: Boolean = true
    ): Frame {
        val normalized = mode.uppercase()
        val units = when (normalized) {
            "WORD" -> text.trim().split(Regex("\\s+")).filter(String::isNotEmpty).size
            "CHARACTER", "TYPEWRITER", "STAGGER" -> text.codePointCount(0, text.length)
            else -> 0
        }
        if (units == 0 || normalized == "NONE") {
            return Frame(units, units, emptyList(), false, true)
        }
        val safeDuration = durationMs.coerceAtLeast(1L)
        val perUnitDuration = (safeDuration / units).coerceAtLeast(1L)
        val stagger = staggerMs.coerceIn(0L, 2_000L)
        val elapsed = elapsedMs.coerceAtLeast(0L)
        val progress = (0 until units).map { index ->
            val local = elapsed - index.toLong() * stagger
            (local.toFloat() / perUnitDuration.toFloat()).coerceIn(0f, 1f)
        }
        val visible = progress.count { it > 0f }
        val finishedAt = (units - 1L) * stagger + perUnitDuration
        val finished = elapsed >= finishedAt
        return Frame(
            visibleUnits = visible,
            totalUnits = units,
            unitProgress = progress,
            showCursor = normalized == "TYPEWRITER" && showTypewriterCursor && !finished,
            isFinished = finished
        )
    }

    /** Returns the animation-unit index for a Unicode code-point offset. */
    fun unitIndexForCodePoint(text: String, mode: String, codePointOffset: Int): Int {
        val offset = codePointOffset.coerceAtLeast(0)
        return when (mode.uppercase()) {
            "WORD" -> {
                val safeOffset = offset.coerceAtMost(text.codePointCount(0, text.length))
                val prefix = text.substring(0, text.offsetByCodePoints(0, safeOffset))
                Regex("\\S+").findAll(prefix).count().let { count ->
                    if (prefix.lastOrNull()?.isWhitespace() == true) count else (count - 1).coerceAtLeast(0)
                }
            }
            "CHARACTER", "TYPEWRITER", "STAGGER" -> offset
            else -> 0
        }
    }

    fun unitOffsetMs(unitIndex: Int, staggerMs: Long): Long =
        unitIndex.coerceAtLeast(0).toLong() * staggerMs.coerceIn(0L, 2_000L)
}
