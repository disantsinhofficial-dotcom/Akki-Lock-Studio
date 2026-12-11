package com.example.wallpaper

import android.graphics.RectF
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SvgPathShapeRendererTest {
    @Test
    fun parsesClosedSvgPathCommands() {
        val path = SvgPathShapeRenderer.parse("M 10 10 L 90 10 L 50 90 Z")
        assertNotNull(path)
        val bounds = RectF()
        path!!.computeBounds(bounds, true)
        assertEquals(10f, bounds.left, 0.01f)
        assertEquals(10f, bounds.top, 0.01f)
        assertEquals(90f, bounds.right, 0.01f)
        assertEquals(90f, bounds.bottom, 0.01f)
    }

    @Test
    fun scalesViewportPathIntoLayerBounds() {
        val path = SvgPathShapeRenderer.pathInBounds(
            "M 0 0 L 100 0 L 100 100 Z",
            RectF(20f, 30f, 220f, 130f)
        )
        assertNotNull(path)
        val bounds = RectF()
        path!!.computeBounds(bounds, true)
        assertEquals(20f, bounds.left, 0.01f)
        assertEquals(30f, bounds.top, 0.01f)
        assertEquals(220f, bounds.right, 0.01f)
        assertEquals(130f, bounds.bottom, 0.01f)
    }

    @Test
    fun rejectsBlankOversizedAndMalformedPathDataSafely() {
        assertNull(SvgPathShapeRenderer.parse(""))
        assertNull(SvgPathShapeRenderer.parse("M".repeat(32_769)))
        assertNull(SvgPathShapeRenderer.parse("not-a-valid-path"))
    }

    @Test
    fun rejectsEmptyDestinationBounds() {
        assertNull(SvgPathShapeRenderer.pathInBounds("M 0 0 L 100 100", RectF(0f, 0f, 0f, 100f)))
    }
}
