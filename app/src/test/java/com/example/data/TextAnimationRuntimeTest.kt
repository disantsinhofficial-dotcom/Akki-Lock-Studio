package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TextAnimationRuntimeTest {
    @Test fun characterModeCountsUnicodeCodePointsAndRevealsSequentially() {
        val frame = TextAnimationRuntime.evaluate("A😀B", "CHARACTER", 50L, 300L, 0L)
        assertEquals(3, frame.totalUnits)
        assertEquals(1, frame.visibleUnits)
        assertEquals(listOf(0.5f, 0f, 0f), frame.unitProgress)
    }

    @Test fun wordModeCountsWordsAndAppliesStagger() {
        val frame = TextAnimationRuntime.evaluate("Hello beautiful world", "WORD", 175L, 300L, 50L)
        assertEquals(3, frame.totalUnits)
        assertEquals(2, frame.visibleUnits)
        assertEquals(1, TextAnimationRuntime.unitIndexForCodePoint("Hello beautiful world", "WORD", 7))
    }

    @Test fun typewriterShowsCursorUntilFinished() {
        val active = TextAnimationRuntime.evaluate("Akki", "TYPEWRITER", 100L, 400L, 0L)
        val done = TextAnimationRuntime.evaluate("Akki", "TYPEWRITER", 400L, 400L, 0L)
        assertTrue(active.showCursor)
        assertFalse(active.isFinished)
        assertFalse(done.showCursor)
        assertTrue(done.isFinished)
    }

    @Test fun staggerOffsetsSuccessiveUnitsAndClampsTime() {
        val frame = TextAnimationRuntime.evaluate("ABCD", "STAGGER", 100L, 400L, 50L)
        assertEquals(listOf(1f, 0f, 0f, 0f), frame.unitProgress)
        assertEquals(0L, TextAnimationRuntime.unitOffsetMs(-1, 50L))
    }

    @Test fun negativeElapsedTimeDoesNotRevealText() {
        val frame = TextAnimationRuntime.evaluate("Hello", "TYPEWRITER", -10L, 500L, 0L)
        assertEquals(0, frame.visibleUnits)
        assertTrue(frame.showCursor)
    }
    @Test fun sourceGlyphOffsetsHandleRepeatedGlyphsEmojiAndWhitespace() {
        val source = "Hello   😀 world"
        val firstL = TextAnimationRuntime.findSourceGlyphOffset(source, "l", 0)
        val secondL = TextAnimationRuntime.findSourceGlyphOffset(source, "l", firstL.nextCharOffset)
        val emoji = TextAnimationRuntime.findSourceGlyphOffset(source, "😀", secondL.nextCharOffset)
        val space = TextAnimationRuntime.findSourceGlyphOffset(source, " ", emoji.nextCharOffset)
        val world = TextAnimationRuntime.findSourceGlyphOffset(source, "w", space.nextCharOffset)

        assertEquals(2, firstL.codePointOffset)
        assertEquals(3, secondL.codePointOffset)
        assertEquals(8, emoji.codePointOffset)
        assertEquals(9, space.codePointOffset)
        assertEquals(11, world.codePointOffset)
    }

    @Test fun sourceGlyphOffsetsContinueAfterExplicitLineBreak() {
        val source = "First\\nSecond"
        val second = TextAnimationRuntime.findSourceGlyphOffset(source, "S", 0)
        assertEquals(6, second.codePointOffset)
        assertEquals(7, second.nextCharOffset)
    }

}
