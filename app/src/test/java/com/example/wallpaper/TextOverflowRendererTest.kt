package com.example.wallpaper

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TextOverflowRendererTest {
    private fun render(mode: String, maxLines: Int = 0, minSize: Float = 8f): Pair<Bitmap, Paint> {
        val bitmap = Bitmap.createBitmap(120, 90, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = 28f
            textAlign = Paint.Align.LEFT
        }
        LayerStyleRenderer.drawStyledTextBlock(
            canvas = canvas,
            text = "A LONG TEXT SAMPLE",
            bounds = RectF(10f, 10f, 65f, 80f),
            paint = paint,
            layer = JSONObject(),
            overflowMode = mode,
            maxLines = maxLines,
            minFontSize = minSize
        )
        return bitmap to paint
    }

    @Test
    fun configuredBlurIsAppliedAndZeroBlurClearsMaskFilter() {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val bounds = RectF(0f, 0f, 100f, 100f)
        LayerStyleRenderer.preparePaint(paint, JSONObject().put("blurRadius", 8.0), bounds, android.graphics.Color.WHITE, 255)
        assertTrue("Positive blur radius should install a mask filter", paint.maskFilter != null)

        LayerStyleRenderer.preparePaint(paint, JSONObject().put("blurRadius", 0.0), bounds, android.graphics.Color.WHITE, 255)
        assertEquals(null, paint.maskFilter)
    }

    @Test
    fun textPaddingRestrictsRenderedContentToInsetBounds() {
        val bitmap = Bitmap.createBitmap(120, 90, Bitmap.Config.ARGB_8888)
        try {
            LayerStyleRenderer.drawStyledTextBlock(
                Canvas(bitmap), "PAD",
                RectF(10f, 10f, 110f, 80f),
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE; textSize = 24f },
                JSONObject().put("padding", 18.0),
                overflowMode = "CLIP"
            )
            var minX = bitmap.width
            var maxX = -1
            var minY = bitmap.height
            var maxY = -1
            for (y in 0 until bitmap.height) for (x in 0 until bitmap.width) {
                if (bitmap.getPixel(x, y) != android.graphics.Color.TRANSPARENT) {
                    minX = minOf(minX, x); maxX = maxOf(maxX, x)
                    minY = minOf(minY, y); maxY = maxOf(maxY, y)
                }
            }
            assertTrue("Padding should move text inside the left inset", minX >= 28)
            assertTrue("Padding should keep text inside the right inset", maxX < 92)
            assertTrue("Padding should move text inside the top inset", minY >= 28)
            assertTrue("Padding should keep text inside the bottom inset", maxY < 62)
        } finally {
            bitmap.recycle()
        }
    }

    @Test
    fun wrapModePlacesTextOnMultipleLinesAndRestoresPaintSize() {
        val (bitmap, paint) = render("WRAP")
        try {
            val occupiedRows = (0 until bitmap.height).count { y ->
                (0 until bitmap.width).any { x -> bitmap.getPixel(x, y) != android.graphics.Color.TRANSPARENT }
            }
            assertTrue("Wrapped text should occupy more than one glyph row", occupiedRows > 15)
            assertEquals(28f, paint.textSize, 0.001f)
        } finally {
            bitmap.recycle()
        }
    }

    @Test
    fun shrinkModeRespectsMinimumFontSizeAndRestoresCallerPaint() {
        val (bitmap, paint) = render("SHRINK", minSize = 12f)
        try {
            assertEquals(28f, paint.textSize, 0.001f)
            assertEquals(Paint.Align.LEFT, paint.textAlign)
            assertTrue((0 until bitmap.height).any { y ->
                (0 until bitmap.width).any { x -> bitmap.getPixel(x, y) != android.graphics.Color.TRANSPARENT }
            })
        } finally {
            bitmap.recycle()
        }
    }

    @Test
    fun clipModeAndMaximumLinesStayInsideTheTextBounds() {
        val bitmap = Bitmap.createBitmap(120, 90, Bitmap.Config.ARGB_8888)
        try {
            LayerStyleRenderer.drawStyledTextBlock(
                Canvas(bitmap), "FIRST LINE\nSECOND LINE\nTHIRD LINE",
                RectF(10f, 10f, 65f, 80f),
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE; textSize = 24f },
                JSONObject(), overflowMode = "CLIP", maxLines = 1
            )
            for (y in 0 until bitmap.height) for (x in 0 until bitmap.width) {
                if (bitmap.getPixel(x, y) != android.graphics.Color.TRANSPARENT) {
                    assertTrue("Text escaped left bound", x >= 10)
                    assertTrue("Text escaped right bound", x < 65)
                    assertTrue("Text escaped top bound", y >= 10)
                    assertTrue("Text escaped bottom bound", y < 80)
                }
            }
        } finally {
            bitmap.recycle()
        }
    }
}
