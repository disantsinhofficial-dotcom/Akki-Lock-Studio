package com.example.data

/** Deterministic timing helpers for character-, word-, typewriter- and stagger-style entrances. */
object TextAnimationRuntime {
    data class Frame(
        val visibleUnits: Int,
        val totalUnits: Int,
        val unitProgress: List<Float>,
        val showCursor: Boolean,
        val isFinished: Boolean
    )

    /**
     * CHARACTER/TYPEWRITER/STAGGER count Unicode code points; WORD counts whitespace-delimited
     * words. The full duration is divided into sequential unit slots. staggerMs adds a pause
     * between slots; each unit animates during its own slot.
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
            "WORD" -> Regex("\\S+").findAll(text).count()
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
        val slotDuration = perUnitDuration + stagger
        val progress = (0 until units).map { index ->
            val local = elapsed - index.toLong() * slotDuration
            (local.toFloat() / perUnitDuration.toFloat()).coerceIn(0f, 1f)
        }
        val visible = progress.count { it > 0f }
        val finishedAt = (units - 1L) * slotDuration + perUnitDuration
        val finished = elapsed >= finishedAt
        return Frame(
            visibleUnits = visible,
            totalUnits = units,
            unitProgress = progress,
            showCursor = normalized == "TYPEWRITER" && showTypewriterCursor && !finished,
            isFinished = finished
        )
    }

    data class SourceGlyphOffset(val codePointOffset: Int, val nextCharOffset: Int)

    /**
     * Wrapping collapses runs of whitespace and may move words to a new line. Resolve each
     * rendered glyph back to its source position so animation timing remains tied to the
     * original text (including emoji, explicit newlines and wrapped spaces).
     */
    fun findSourceGlyphOffset(text: String, glyph: String, searchFromCharOffset: Int): SourceGlyphOffset {
        val start = searchFromCharOffset.coerceIn(0, text.length)
        val found = if (glyph == " ") {
            var cursor = start
            var whitespace = -1
            while (cursor < text.length) {
                val cp = text.codePointAt(cursor)
                if (Character.isWhitespace(cp)) {
                    whitespace = cursor
                    break
                }
                cursor += Character.charCount(cp)
            }
            whitespace
        } else {
            text.indexOf(glyph, start)
        }
        val safeIndex = if (found >= 0) found else start
        val next = if (safeIndex < text.length) {
            safeIndex + Character.charCount(text.codePointAt(safeIndex))
        } else text.length
        return SourceGlyphOffset(text.codePointCount(0, safeIndex), next)
    }

    /** Returns the animation-unit index for a Unicode code-point offset. */
    fun unitIndexForCodePoint(text: String, mode: String, codePointOffset: Int): Int {
        val offset = codePointOffset.coerceAtLeast(0)
        return when (mode.uppercase()) {
            "WORD" -> {
                val safeOffset = offset.coerceAtMost(text.codePointCount(0, text.length))
                val prefix = text.substring(0, text.offsetByCodePoints(0, safeOffset))
                val count = Regex("\\S+").findAll(prefix).count()
                if (prefix.lastOrNull()?.isWhitespace() == true) count
                else (count - 1).coerceAtLeast(0)
            }
            "CHARACTER", "TYPEWRITER", "STAGGER" -> offset
            else -> 0
        }
    }

    fun unitOffsetMs(unitIndex: Int, staggerMs: Long): Long =
        unitIndex.coerceAtLeast(0).toLong() * staggerMs.coerceIn(0L, 2_000L)
}
