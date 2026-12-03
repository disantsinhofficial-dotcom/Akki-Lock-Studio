package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SnapLayoutTest {
    private fun layer(id: String, x: Float, y: Float, width: Float = 20f, height: Float = 20f) =
        LayerModel(id = id, name = id, type = LayerType.SHAPE_RECT, x = x, y = y, width = width, height = height)

    @Test
    fun snapsGroupToNearestGridLineWithinThreshold() {
        val result = SnapLayout.snapTranslation(
            moving = listOf(layer("a", 13f, 17f)),
            deltaX = 1f,
            deltaY = 1f,
            others = emptyList(),
            gridSize = 10f,
            threshold = 5f,
            snapToGrid = true,
            snapToObjects = false
        )
        assertEquals(-3f, result.deltaX, 0.001f)
        assertEquals(3f, result.deltaY, 0.001f)
        assertEquals(listOf(10f), result.guides.vertical)
        assertEquals(listOf(20f), result.guides.horizontal)
    }

    @Test
    fun snapsEdgesToOtherObjectsAndReturnsAlignmentGuides() {
        val moving = layer("moving", 31f, 40f, 20f, 20f)
        val target = layer("target", 60f, 100f, 30f, 40f)
        val result = SnapLayout.snapTranslation(
            listOf(moving), 8f, 0f, listOf(target),
            snapToGrid = false, snapToObjects = true
        )
        assertEquals(9f, result.deltaX, 0.001f)
        assertEquals(listOf(60f), result.guides.vertical)
    }

    @Test
    fun groupMembersKeepTheirRelativeSpacingWhenSnapped() {
        val a = layer("a", 12f, 12f)
        val b = layer("b", 40f, 12f)
        val result = SnapLayout.snapTranslation(
            listOf(a, b), 1f, 1f, emptyList(),
            gridSize = 10f, threshold = 5f, snapToGrid = true, snapToObjects = false
        )
        assertEquals(0f, result.deltaX, 0.001f)
        assertEquals(-2f, result.deltaY, 0.001f)
    }

    @Test
    fun disabledSnappingPreservesRequestedDelta() {
        val result = SnapLayout.snapTranslation(
            listOf(layer("a", 13f, 17f)), 3f, -2f, emptyList(),
            snapToGrid = false, snapToObjects = false
        )
        assertEquals(3f, result.deltaX, 0f)
        assertEquals(-2f, result.deltaY, 0f)
        assertTrue(result.guides.vertical.isEmpty())
        assertTrue(result.guides.horizontal.isEmpty())
    }

    @Test
    fun ignoresHiddenAlignmentTargets() {
        val result = SnapLayout.snapTranslation(
            listOf(layer("a", 31f, 40f)),
            8f, 0f,
            listOf(layer("hidden", 60f, 0f).copy(isHidden = true)),
            snapToGrid = false, snapToObjects = true
        )
        assertEquals(8f, result.deltaX, 0f)
    }
}
