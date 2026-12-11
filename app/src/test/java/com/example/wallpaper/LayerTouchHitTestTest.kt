package com.example.wallpaper

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LayerTouchHitTestTest {
    @Test
    fun zeroRotationMatchesOriginalRectangle() {
        assertTrue(LayerTouchHitTest.contains(10f, 20f, 10f, 20f, 110f, 70f, 0f))
        assertTrue(LayerTouchHitTest.contains(60f, 45f, 10f, 20f, 110f, 70f, 360f))
        assertFalse(LayerTouchHitTest.contains(111f, 45f, 10f, 20f, 110f, 70f, 0f))
    }

    @Test
    fun ninetyDegreeRotationUsesRotatedRectangle() {
        // Original 100x40 rectangle centered at (50, 20); after 90 degrees it is 40x100.
        assertTrue(LayerTouchHitTest.contains(50f, 65f, 0f, 0f, 100f, 40f, 90f))
        assertFalse(LayerTouchHitTest.contains(95f, 20f, 0f, 0f, 100f, 40f, 90f))
    }

    @Test
    fun negativeRotationAndReversedBoundsAreSupported() {
        assertTrue(LayerTouchHitTest.contains(50f, -25f, 100f, 40f, 0f, 0f, -90f))
        assertFalse(LayerTouchHitTest.contains(50f, 60f, 100f, 40f, 0f, 0f, -90f))
    }
}
