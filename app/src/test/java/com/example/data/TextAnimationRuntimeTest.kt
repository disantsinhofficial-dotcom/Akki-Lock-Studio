package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TextAnimationRuntimeTest {
    @Test fun characterModeCountsUnicodeCodePoints() {
        val frame = TextAnimationRuntime.evaluate("A😀B", "CHARACTER", 100L, 300L, 0L)
        assertEquals(3, frame.totalUnits)
        assertEquals(1, frame.visibleUnits)
    }

    @Test fun wordModeCountsWordsAndAppliesStagger() {
        val frame = TextAnimationRuntime.evaluate("Hello beautiful world", "WORD", 150L, 300L, 50L)
        assertEquals(3, frame.totalUnits)
        assertEquals(2, frame.visibleUnits)
        assertEquals(1, TextAnimationRuntime.unitIndexForCodePoint("Hello beautiful world", "WORD", 7))
    }

    @Test fun typewriterShowsCursorUntilFinished() {
        val active = TextAnimationRuntime.evaluate("Akki", "TYPEWRITER", 100L, 400L, 0L)
        val done = TextAnimationRuntime.evaluate("Akki", "TYPEWRITER", 400L, 400L, 0L)
        assertTrue(active.showCursor)
        assertFalse(done.showCursor)
        assertTrue(done.isFinished)
    }

    @Test fun staggerOffsetsSuccessiveUnitsAndClampsTime() {
        val frame = TextAnimationRuntime.evaluate("ABCD", "STAGGER", 100L, 400L, 50L)
        assertEquals(listOf(1f, 0.5f, 0f, 0f), frame.unitProgress)
        assertEquals(0L, TextAnimationRuntime.unitOffsetMs(-1, 50L))
    }
}
