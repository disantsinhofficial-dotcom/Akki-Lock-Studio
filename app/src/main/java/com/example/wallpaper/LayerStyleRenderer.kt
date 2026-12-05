package com.example.wallpaper

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/** Applies the shared visual style fields stored by the editor to wallpaper Paint. */
internal object LayerStyleRenderer {
    private val customTypefaceCache = ConcurrentHashMap<String, Typeface>()

    private fun resolveTypeface(layer: JSONObject, fontName: String, style: Int, weight: Int, italic: Boolean): Typeface {
        val customPath = layer.optString("fontAssetPath", "")
        if (customPath.isNotBlank()) {
            val custom = runCatching {
                customTypefaceCache[customPath] ?: Typeface.createFromFile(File(customPath)).also {
                    customTypefaceCache[customPath] = it
                }
            }.getOrNull()
            if (custom != null) {
                return if (android.os.Build.VERSION.SDK_INT >= 28) Typeface.create(custom, weight, italic)
                else Typeface.create(custom, style)
            }
        }
        return if (android.os.Build.VERSION.SDK_INT >= 28) {
            Typeface.create(Typeface.create(fontName, style), weight, italic)
        } else {
            Typeface.create(fontName, style)
        }
    }
    fun preparePaint(
        paint: Paint,
        layer: JSONObject,
        bounds: RectF,
        baseColor: Int,
        alpha: Int
    ) {
        paint.shader = null
        paint.clearShadowLayer()
        paint.color = baseColor
        paint.alpha = alpha.coerceIn(0, 255)

        val style = when (layer.optString("fontStyle", "NORMAL").uppercase()) {
            "BOLD" -> Typeface.BOLD
            "ITALIC" -> Typeface.ITALIC
            "BOLD_ITALIC" -> Typeface.BOLD_ITALIC
            else -> Typeface.NORMAL
        }
        val fontName = layer.optString("fontName", "sans-serif")
        val weight = layer.optInt("fontWeight", if (style == Typeface.BOLD || style == Typeface.BOLD_ITALIC) 700 else 400)
            .coerceIn(100, 900)
        val italic = style == Typeface.ITALIC || style == Typeface.BOLD_ITALIC
        paint.typeface = resolveTypeface(layer, fontName, style, weight, italic)
        paint.textAlign = when (layer.optString("textAlign", "LEFT").uppercase()) {
            "CENTER" -> Paint.Align.CENTER
            "RIGHT" -> Paint.Align.RIGHT
            else -> Paint.Align.LEFT
        }

        val start = parseColorOrNull(layer.optString("gradientStart", ""))
        val end = parseColorOrNull(layer.optString("gradientEnd", ""))
        if (start != null && end != null) {
            paint.shader = LinearGradient(
                bounds.left, bounds.top, bounds.right.coerceAtLeast(bounds.left + 1f), bounds.bottom,
                start, end, Shader.TileMode.CLAMP
            )
        }

        val shadowRadius = layer.optDouble("shadowRadius", 0.0).toFloat().coerceIn(0f, 100f)
        val shadowColor = parseColorOrNull(layer.optString("shadowColor", "")) ?: 0
        if (shadowRadius > 0f && shadowColor != 0) {
            paint.setShadowLayer(
                shadowRadius,
                layer.optDouble("shadowDx", 0.0).toFloat().coerceIn(-500f, 500f),
                layer.optDouble("shadowDy", 0.0).toFloat().coerceIn(-500f, 500f),
                shadowColor
            )
        }
    }

    fun drawShapeBorder(canvas: Canvas, bounds: RectF, layer: JSONObject, paint: Paint, oval: Boolean) {
        val width = layer.optDouble("borderWidth", 0.0).toFloat().coerceIn(0f, 100f)
        val color = parseColorOrNull(layer.optString("borderColor", "")) ?: return
        if (width <= 0f || color == 0) return
        val previousStyle = paint.style
        val previousColor = paint.color
        val previousAlpha = paint.alpha
        val previousShader = paint.shader
        paint.clearShadowLayer()
        paint.shader = null
        paint.style = Paint.Style.STROKE
        paint.color = color
        paint.alpha = previousAlpha
        paint.strokeWidth = width
        if (oval) {
            canvas.drawOval(bounds, paint)
        } else {
            val radius = layer.optDouble("cornerRadius", 0.0).toFloat().coerceIn(0f, minOf(bounds.width(), bounds.height()) / 2f)
            if (radius > 0f) canvas.drawRoundRect(bounds, radius, radius, paint)
            else canvas.drawRect(bounds, paint)
        }
        paint.style = previousStyle
        paint.color = previousColor
        paint.alpha = previousAlpha
        paint.shader = previousShader
    }

    fun drawRectangle(canvas: Canvas, bounds: RectF, layer: JSONObject, paint: Paint) {
        val radius = layer.optDouble("cornerRadius", 0.0).toFloat()
            .coerceIn(0f, minOf(bounds.width(), bounds.height()) / 2f)
        if (radius > 0f) canvas.drawRoundRect(bounds, radius, radius, paint)
        else canvas.drawRect(bounds, paint)
        drawShapeBorder(canvas, bounds, layer, paint, oval = false)
    }

    private fun parseColorOrNull(value: String): Int? =
        if (value.isBlank()) null else runCatching { android.graphics.Color.parseColor(value) }.getOrNull()
}
