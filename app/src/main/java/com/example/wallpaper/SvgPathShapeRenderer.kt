package com.example.wallpaper

import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.core.graphics.PathParser
import org.json.JSONObject

/**
 * SVG path shapes use KLCK's 100x100 coordinate viewport and the same
 * fill/gradient/shadow/border styling as the existing rectangle and circle shapes.
 */
internal object SvgPathShapeRenderer {
    fun parse(pathData: String): Path? {
        if (pathData.isBlank() || pathData.length > 32_768) return null
        return runCatching { PathParser.createPathFromPathData(pathData) }.getOrNull()
    }

    fun pathInBounds(pathData: String, bounds: RectF): Path? {
        if (bounds.width() <= 0f || bounds.height() <= 0f) return null
        val path = parse(pathData) ?: return null
        val matrix = Matrix().apply {
            setScale(bounds.width() / VIEWPORT_SIZE, bounds.height() / VIEWPORT_SIZE)
            postTranslate(bounds.left, bounds.top)
        }
        return Path(path).apply { transform(matrix) }
    }

    fun draw(canvas: Canvas, bounds: RectF, layer: JSONObject, paint: Paint) {
        val path = pathInBounds(layer.optString("svgPathData", ""), bounds) ?: return
        val oldStyle = paint.style
        val oldColor = paint.color
        val oldAlpha = paint.alpha
        val oldShader = paint.shader
        val oldStrokeWidth = paint.strokeWidth
        val oldJoin = paint.strokeJoin
        canvas.drawPath(path, paint.apply { style = Paint.Style.FILL })
        val borderWidth = layer.optDouble("borderWidth", 0.0).toFloat().coerceIn(0f, 100f)
        val borderColor = runCatching {
            android.graphics.Color.parseColor(layer.optString("borderColor", ""))
        }.getOrNull()
        if (borderWidth > 0f && borderColor != null) {
            paint.clearShadowLayer()
            paint.shader = null
            paint.style = Paint.Style.STROKE
            paint.color = borderColor
            paint.strokeWidth = borderWidth
            paint.strokeJoin = Paint.Join.ROUND
            canvas.drawPath(path, paint)
        }
        paint.style = oldStyle
        paint.color = oldColor
        paint.alpha = oldAlpha
        paint.shader = oldShader
        paint.strokeWidth = oldStrokeWidth
        paint.strokeJoin = oldJoin
    }

    private const val VIEWPORT_SIZE = 100f
}
