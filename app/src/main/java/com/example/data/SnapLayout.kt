package com.example.data

import kotlin.math.abs
import kotlin.math.round

data class SnapGuides(
    val vertical: List<Float> = emptyList(),
    val horizontal: List<Float> = emptyList()
)

data class SnapTranslation(
    val deltaX: Float,
    val deltaY: Float,
    val guides: SnapGuides
)

/** Deterministic group-aware snapping in the editor's 320x640 design coordinate space. */
object SnapLayout {
    private data class AxisMatch(val adjustment: Float, val guide: Float, val distance: Float)

    fun snapTranslation(
        moving: List<LayerModel>,
        deltaX: Float,
        deltaY: Float,
        others: List<LayerModel>,
        gridSize: Float = 10f,
        threshold: Float = 6f,
        snapToGrid: Boolean = true,
        snapToObjects: Boolean = true,
        canvasWidth: Float = 320f,
        canvasHeight: Float = 640f
    ): SnapTranslation {
        if (moving.isEmpty()) return SnapTranslation(deltaX, deltaY, SnapGuides())
        val left = moving.minOf { it.x }
        val top = moving.minOf { it.y }
        val right = moving.maxOf { it.x + it.width }
        val bottom = moving.maxOf { it.y + it.height }
        val xMatch = matchAxis(
            listOf(left + deltaX, (left + right) / 2f + deltaX, right + deltaX),
            if (snapToObjects) buildList {
                addAll(listOf(0f, canvasWidth / 2f, canvasWidth))
                others.filterNot { it.isHidden }.forEach {
                    addAll(listOf(it.x, it.x + it.width / 2f, it.x + it.width))
                }
            } else emptyList(),
            gridSize, threshold, snapToGrid
        )
        val yMatch = matchAxis(
            listOf(top + deltaY, (top + bottom) / 2f + deltaY, bottom + deltaY),
            if (snapToObjects) buildList {
                addAll(listOf(0f, canvasHeight / 2f, canvasHeight))
                others.filterNot { it.isHidden }.forEach {
                    addAll(listOf(it.y, it.y + it.height / 2f, it.y + it.height))
                }
            } else emptyList(),
            gridSize, threshold, snapToGrid
        )
        return SnapTranslation(
            deltaX + (xMatch?.adjustment ?: 0f),
            deltaY + (yMatch?.adjustment ?: 0f),
            SnapGuides(
                vertical = listOfNotNull(xMatch?.guide),
                horizontal = listOfNotNull(yMatch?.guide)
            )
        )
    }

    private fun matchAxis(
        anchors: List<Float>,
        objectLines: List<Float>,
        gridSize: Float,
        threshold: Float,
        snapToGrid: Boolean
    ): AxisMatch? {
        val candidates = mutableListOf<AxisMatch>()
        if (threshold < 0f) return null
        anchors.forEach { anchor ->
            if (snapToGrid && gridSize.isFinite() && gridSize > 0f) {
                val gridLine = round(anchor / gridSize) * gridSize
                val adjustment = gridLine - anchor
                if (abs(adjustment) <= threshold) {
                    candidates += AxisMatch(adjustment, gridLine, abs(adjustment))
                }
            }
            objectLines.forEach { line ->
                val adjustment = line - anchor
                if (line.isFinite() && abs(adjustment) <= threshold) {
                    candidates += AxisMatch(adjustment, line, abs(adjustment))
                }
            }
        }
        return candidates.minByOrNull { it.distance }
    }
}
