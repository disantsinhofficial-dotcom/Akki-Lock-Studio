package com.example.wallpaper

import android.graphics.Canvas
import android.graphics.BlurMaskFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import com.example.data.TextAnimationRuntime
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
        paint.maskFilter = null
        val blurRadius = layer.optDouble("blurRadius", 0.0).toFloat().coerceIn(0f, 100f)
        if (blurRadius > 0f) {
            paint.maskFilter = BlurMaskFilter(blurRadius, BlurMaskFilter.Blur.NORMAL)
        }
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
        val decoration = layer.optString("textDecoration", "NONE").uppercase()
        paint.isUnderlineText = decoration == "UNDERLINE" || decoration == "UNDERLINE_STRIKETHROUGH"
        paint.isStrikeThruText = decoration == "STRIKETHROUGH" || decoration == "UNDERLINE_STRIKETHROUGH"
        paint.textAlign = when (layer.optString("textAlign", "LEFT").uppercase()) {
            "CENTER" -> Paint.Align.CENTER
            "RIGHT" -> Paint.Align.RIGHT
            else -> Paint.Align.LEFT
        }

        val start = parseColorOrNull(layer.optString("gradientStart", ""))
        val end = parseColorOrNull(layer.optString("gradientEnd", ""))
        if (start != null && end != null) {
            val angle = Math.toRadians(layer.optDouble("gradientAngle", 45.0).coerceIn(0.0, 360.0))
            val dx = kotlin.math.cos(angle).toFloat()
            val dy = kotlin.math.sin(angle).toFloat()
            val halfLength = (kotlin.math.abs(dx) * bounds.width() + kotlin.math.abs(dy) * bounds.height())
                .coerceAtLeast(1f) / 2f
            val centerX = bounds.centerX()
            val centerY = bounds.centerY()
            paint.shader = LinearGradient(
                centerX - dx * halfLength, centerY - dy * halfLength,
                centerX + dx * halfLength, centerY + dy * halfLength,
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

    /** Draws glow, outline and fill in a stable order while restoring caller Paint state. */
    fun drawStyledText(canvas: Canvas, text: String, x: Float, y: Float, paint: Paint, layer: JSONObject) {
        val originalColor = paint.color
        val originalShader = paint.shader
        val originalStyle = paint.style
        val originalStrokeWidth = paint.strokeWidth
        val originalJoin = paint.strokeJoin
        val alpha = paint.alpha
        val glowRadius = layer.optDouble("glowRadius", 0.0).toFloat().coerceIn(0f, 100f)
        val glowColor = parseColorOrNull(layer.optString("glowColor", "")) ?: 0
        val shadowRadius = layer.optDouble("shadowRadius", 0.0).toFloat().coerceIn(0f, 100f)
        val shadowColor = parseColorOrNull(layer.optString("shadowColor", "")) ?: 0
        val shadowDx = layer.optDouble("shadowDx", 0.0).toFloat().coerceIn(-500f, 500f)
        val shadowDy = layer.optDouble("shadowDy", 0.0).toFloat().coerceIn(-500f, 500f)

        if (glowRadius > 0f && glowColor != 0) {
            paint.style = Paint.Style.FILL
            paint.color = originalColor
            paint.shader = originalShader
            paint.setShadowLayer(glowRadius, 0f, 0f, glowColor)
            canvas.drawText(text, x, y, paint)
        }

        val outlineWidth = layer.optDouble("textStrokeWidth", 0.0).toFloat().coerceIn(0f, 40f)
        val outlineColor = parseColorOrNull(layer.optString("textStrokeColor", "")) ?: 0
        if (outlineWidth > 0f && outlineColor != 0) {
            paint.clearShadowLayer()
            paint.shader = null
            paint.style = Paint.Style.STROKE
            paint.strokeJoin = Paint.Join.ROUND
            paint.strokeWidth = outlineWidth
            paint.color = outlineColor
            paint.alpha = alpha
            canvas.drawText(text, x, y, paint)
        }

        paint.style = Paint.Style.FILL
        paint.strokeWidth = originalStrokeWidth
        paint.strokeJoin = originalJoin
        paint.color = originalColor
        paint.shader = originalShader
        if (shadowRadius > 0f && shadowColor != 0) {
            paint.setShadowLayer(shadowRadius, shadowDx, shadowDy, shadowColor)
        } else {
            paint.clearShadowLayer()
        }
        paint.alpha = alpha
        canvas.drawText(text, x, y, paint)

        paint.clearShadowLayer()
        paint.style = originalStyle
        paint.strokeWidth = originalStrokeWidth
        paint.strokeJoin = originalJoin
        paint.color = originalColor
        paint.shader = originalShader
        paint.alpha = alpha
    }

    /** Build the same font, style and spacing metrics used by the editor preview. */
    fun applyTextMetrics(paint: Paint, layer: JSONObject, density: Float = 1f) {
        paint.textSize = layer.optDouble("fontSize", 24.0).toFloat().coerceIn(1f, 240f) * density
        paint.letterSpacing = 0f
    }
    /** Draw text along a path while applying the exact same glow, outline and shadow stack. */
    fun drawStyledTextOnPath(canvas: Canvas, text: String, path: android.graphics.Path,
        hOffset: Float, vOffset: Float, paint: Paint, layer: JSONObject) {
        val originalColor = paint.color
        val originalShader = paint.shader
        val originalStyle = paint.style
        val originalStrokeWidth = paint.strokeWidth
        val originalJoin = paint.strokeJoin
        val alpha = paint.alpha
        val glowRadius = layer.optDouble("glowRadius", 0.0).toFloat().coerceIn(0f, 100f)
        val glowColor = parseColorOrNull(layer.optString("glowColor", "")) ?: 0
        val shadowRadius = layer.optDouble("shadowRadius", 0.0).toFloat().coerceIn(0f, 100f)
        val shadowColor = parseColorOrNull(layer.optString("shadowColor", "")) ?: 0
        val shadowDx = layer.optDouble("shadowDx", 0.0).toFloat().coerceIn(-500f, 500f)
        val shadowDy = layer.optDouble("shadowDy", 0.0).toFloat().coerceIn(-500f, 500f)
        if (glowRadius > 0f && glowColor != 0) {
            paint.style = Paint.Style.FILL; paint.color = originalColor; paint.shader = originalShader
            paint.setShadowLayer(glowRadius, 0f, 0f, glowColor)
            canvas.drawTextOnPath(text, path, hOffset, vOffset, paint)
        }
        val outlineWidth = layer.optDouble("textStrokeWidth", 0.0).toFloat().coerceIn(0f, 40f)
        val outlineColor = parseColorOrNull(layer.optString("textStrokeColor", "")) ?: 0
        if (outlineWidth > 0f && outlineColor != 0) {
            paint.clearShadowLayer(); paint.shader = null; paint.style = Paint.Style.STROKE
            paint.strokeJoin = Paint.Join.ROUND; paint.strokeWidth = outlineWidth
            paint.color = outlineColor; paint.alpha = alpha
            canvas.drawTextOnPath(text, path, hOffset, vOffset, paint)
        }
        paint.style = Paint.Style.FILL; paint.strokeWidth = originalStrokeWidth
        paint.strokeJoin = originalJoin; paint.color = originalColor; paint.shader = originalShader
        if (shadowRadius > 0f && shadowColor != 0) paint.setShadowLayer(shadowRadius, shadowDx, shadowDy, shadowColor)
        else paint.clearShadowLayer()
        paint.alpha = alpha
        canvas.drawTextOnPath(text, path, hOffset, vOffset, paint)
        paint.clearShadowLayer(); paint.style = originalStyle; paint.strokeWidth = originalStrokeWidth
        paint.strokeJoin = originalJoin; paint.color = originalColor; paint.shader = originalShader; paint.alpha = alpha
    }
    /** Per-glyph entrance renderer for curved/morphing text; preserves the path baseline. */
    fun drawAnimatedTextOnPath(
        canvas: Canvas, text: String, path: android.graphics.Path, paint: Paint, layer: JSONObject,
        mode: String, style: String, direction: String, elapsedMs: Long, durationMs: Long, staggerMs: Long
    ) {
        val normalizedMode = mode.uppercase()
        if (normalizedMode !in setOf("CHARACTER", "WORD", "TYPEWRITER", "STAGGER")) {
            drawStyledTextOnPath(canvas, text, path, 0f, 0f, paint, layer)
            return
        }
        val frame = TextAnimationRuntime.evaluate(text, normalizedMode, elapsedMs, durationMs, staggerMs)
        var offset = 0f
        var codePointOffset = 0
        val total = text.codePointCount(0, text.length)
        while (codePointOffset < total) {
            val charOffset = text.offsetByCodePoints(0, codePointOffset)
            val glyph = String(Character.toChars(text.codePointAt(charOffset)))
            val unit = TextAnimationRuntime.unitIndexForCodePoint(text, normalizedMode, codePointOffset)
            val progress = frame.unitProgress.getOrElse(unit) { 0f }
            if (progress > 0f) {
                val eased = when (style.uppercase()) {
                    "BOUNCE" -> (1f - kotlin.math.cos(progress * Math.PI).toFloat()) / 2f
                    else -> progress
                }.coerceIn(0f, 1f)
                val distance = paint.textSize * (1f - eased) * 0.65f
                val dx = when (direction.uppercase()) { "LEFT" -> -distance; "RIGHT" -> distance; else -> 0f }
                val dy = when (direction.uppercase()) { "DOWN" -> distance; "UP" -> -distance; else -> 0f }
                val oldAlpha = paint.alpha
                val save = canvas.save()
                canvas.translate(dx, dy)
                if (style.uppercase() == "FADE") paint.alpha = (oldAlpha * progress).toInt().coerceIn(0, 255)
                drawStyledTextOnPath(canvas, glyph, path, offset, 0f, paint, layer)
                paint.alpha = oldAlpha
                canvas.restoreToCount(save)
            }
            offset += paint.measureText(glyph)
            codePointOffset++
        }
    }

    /** Shared wrapping, clipping and shrink-to-fit layout used by editor and wallpaper. */
    fun drawStyledTextBlock(
        canvas: Canvas, text: String, bounds: RectF, paint: Paint, layer: JSONObject,
        letterSpacingPx: Float = 0f, lineSpacing: Float = 1f, verticalGravity: String = "CENTER",
        paragraphSpacingPx: Float = 0f, overflowMode: String = "WRAP",
        maxLines: Int = 0, minFontSize: Float = 8f,
        textAnimationMode: String = "NONE",
        textAnimationStyle: String = "FADE",
        textAnimationDirection: String = "UP",
        textAnimationElapsedMs: Long = 0L,
        textAnimationDurationMs: Long = 2000L,
        textAnimationStaggerMs: Long = 35L
    ) {
        val originalAlign = paint.textAlign
        val padding = layer.optDouble("padding", 0.0).toFloat().coerceIn(0f, 500f)
        val contentBounds = RectF(bounds).apply {
            val centerX = centerX()
            val centerY = centerY()
            inset(padding, padding)
            if (isEmpty) set(centerX, centerY, centerX, centerY)
        }
        val originalSize = paint.textSize
        val mode = overflowMode.uppercase()
        val limit = maxLines.coerceIn(0, 100)
        fun measure(value: String): Float =
            if (letterSpacingPx == 0f || value.length < 2) paint.measureText(value)
            else value.sumOf { paint.measureText(it.toString()).toDouble() }.toFloat() + letterSpacingPx * (value.length - 1)
        fun wrapParagraph(value: String): List<String> {
            if (mode == "CLIP") return listOf(value)
            val result = mutableListOf<String>()
            var line = ""
            value.split(Regex("\\s+")).forEach { word ->
                if (word.isEmpty()) return@forEach
                val candidate = if (line.isEmpty()) word else "$line $word"
                if (line.isNotEmpty() && measure(candidate) > contentBounds.width()) {
                    result += line
                    line = word
                } else line = candidate
                if (measure(line) > contentBounds.width() && line.length > 1) {
                    var fragment = ""
                    line.forEach { ch ->
                        if (fragment.isNotEmpty() && measure(fragment + ch) > contentBounds.width()) {
                            result += fragment
                            fragment = ch.toString()
                        } else fragment += ch
                    }
                    line = fragment
                }
            }
            result += line
            return result
        }
        fun layoutLines(): List<String> = text.split('\n').flatMap { paragraph ->
            if (paragraph.isBlank()) listOf("") else wrapParagraph(paragraph)
        }
        var lines = layoutLines()
        if (limit > 0 && lines.size > limit) lines = lines.take(limit)
        if (mode == "SHRINK") {
            val floor = minFontSize.coerceIn(1f, originalSize)
            val spacing = lineSpacing.coerceIn(0.8f, 2.5f)
            while (paint.textSize > floor) {
                val metrics = paint.fontMetrics
                val height = (metrics.descent - metrics.ascent) * spacing * lines.size +
                    paragraphSpacingPx.coerceIn(0f, 200f) * lines.count { it.isBlank() }
                if (lines.all { measure(it) <= contentBounds.width() } && height <= contentBounds.height()) break
                paint.textSize = (paint.textSize - 1f).coerceAtLeast(floor)
            }
            lines = layoutLines()
            if (limit > 0 && lines.size > limit) lines = lines.take(limit)
        }
        val metrics = paint.fontMetrics
        val lineHeight = (metrics.descent - metrics.ascent) * lineSpacing.coerceIn(0.8f, 2.5f)
        val paragraphGap = paragraphSpacingPx.coerceIn(0f, 200f)
        val totalHeight = lineHeight * lines.size + paragraphGap * lines.count { it.isBlank() }
        val firstBaseline = when (verticalGravity.uppercase()) {
            "TOP" -> contentBounds.top - metrics.ascent
            "BOTTOM" -> contentBounds.bottom - totalHeight + lineHeight - metrics.ascent
            else -> contentBounds.centerY() - totalHeight / 2f - metrics.ascent
        }
        val animationMode = textAnimationMode.uppercase()
        val animationStyle = textAnimationStyle.uppercase()
        val animationFrame = TextAnimationRuntime.evaluate(
            text, animationMode, textAnimationElapsedMs, textAnimationDurationMs, textAnimationStaggerMs
        )
        val animated = animationMode in setOf("CHARACTER", "WORD", "TYPEWRITER", "STAGGER")
        val save = canvas.save()
        canvas.clipRect(contentBounds)
        var verticalOffset = 0f
        var sourceCharOffset = 0
        var cursorBaseline = firstBaseline
        var cursorX = contentBounds.left
        lines.forEachIndexed { lineIndex, line ->
            val measured = measure(line)
            val justify = layer.optString("textAlign", "LEFT").equals("JUSTIFY", ignoreCase = true) &&
                lineIndex < lines.lastIndex && line.count { it == ' ' } > 0
            val justifyGap = if (justify) {
                ((contentBounds.width() - measured).coerceAtLeast(0f) / line.count { it == ' ' })
            } else 0f
            val x = when (originalAlign) {
                Paint.Align.CENTER -> contentBounds.centerX() - measured / 2f
                Paint.Align.RIGHT -> contentBounds.right - measured
                else -> contentBounds.left
            }
            paint.textAlign = Paint.Align.LEFT
            var cursor = x
            var lineCodePointOffset = 0
            while (lineCodePointOffset < line.codePointCount(0, line.length)) {
                val charOffset = line.offsetByCodePoints(0, lineCodePointOffset)
                val glyph = String(Character.toChars(line.codePointAt(charOffset)))
                val sourceOffset = TextAnimationRuntime.findSourceGlyphOffset(text, glyph, sourceCharOffset)
                sourceCharOffset = sourceOffset.nextCharOffset
                val unitIndex = TextAnimationRuntime.unitIndexForCodePoint(text, animationMode, sourceOffset.codePointOffset)
                val progress = if (animated) animationFrame.unitProgress.getOrElse(unitIndex) { 0f } else 1f
                val baseline = firstBaseline + verticalOffset
                if (!animated || progress > 0f) {
                    if (animationMode == "TYPEWRITER" && progress < 1f) {
                        cursorX = cursor
                        cursorBaseline = baseline
                    } else {
                        val eased = when (animationStyle) {
                            "BOUNCE" -> (1f - kotlin.math.cos(progress * Math.PI).toFloat()) / 2f
                            else -> progress
                        }.coerceIn(0f, 1f)
                        val distance = paint.textSize * (1f - eased) * 0.65f
                        val dx = when (textAnimationDirection.uppercase()) {
                            "LEFT" -> -distance
                            "RIGHT" -> distance
                            else -> 0f
                        }
                        val dy = when (textAnimationDirection.uppercase()) {
                            "DOWN" -> distance
                            "LEFT", "RIGHT" -> 0f
                            else -> -distance
                        }
                        val alpha = if (animated && animationStyle == "FADE") (paint.alpha * progress).toInt().coerceIn(0, 255) else paint.alpha
                        val previousAlpha = paint.alpha
                        val glyphSave = canvas.save()
                        canvas.translate(dx, dy)
                        paint.alpha = alpha
                        drawStyledText(canvas, glyph, cursor, baseline, paint, layer)
                        paint.alpha = previousAlpha
                        canvas.restoreToCount(glyphSave)
                    }
                } else if (animationMode == "TYPEWRITER") {
                    cursorX = cursor
                    cursorBaseline = baseline
                }
                cursor += paint.measureText(glyph) +
                    if (lineCodePointOffset < line.codePointCount(0, line.length) - 1) letterSpacingPx else 0f
                if (justify && glyph == " ") cursor += justifyGap
                lineCodePointOffset++
            }
            verticalOffset += lineHeight + if (line.isBlank()) paragraphGap else 0f
        }
        if (animated && animationMode == "TYPEWRITER" && animationFrame.showCursor) {
            val previousColor = paint.color
            val previousAlpha = paint.alpha
            val previousStyle = paint.style
            paint.shader = null
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = (paint.textSize * 0.045f).coerceAtLeast(1f)
            paint.color = previousColor
            paint.alpha = previousAlpha
            canvas.drawLine(cursorX, cursorBaseline - paint.textSize * 0.8f, cursorX, cursorBaseline + paint.textSize * 0.15f, paint)
            paint.style = previousStyle
        }
        canvas.restoreToCount(save)
        paint.textAlign = originalAlign
        paint.textSize = originalSize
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
