package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GroupLayoutTest {
    @Test
    fun verticalStackUsesAnchorAndCumulativeHeights() {
        val layers = listOf(
            LayerModel(id = "a", name = "A", type = LayerType.TEXT, x = 12f, y = 20f, width = 30f, height = 10f, groupId = "g", groupOrientation = "VERTICAL", groupSpacing = 5f),
            LayerModel(id = "b", name = "B", type = LayerType.TEXT, width = 40f, height = 15f, groupId = "g", groupOrientation = "VERTICAL"),
            LayerModel(id = "c", name = "C", type = LayerType.TEXT, width = 20f, height = 8f, groupId = "g", groupOrientation = "VERTICAL")
        )

        assertEquals(mapOf("a" to (12f to 20f), "b" to (12f to 35f), "c" to (12f to 55f)), GroupLayout.stackPositions(layers))
    }

    @Test
    fun horizontalStackUsesCumulativeWidths() {
        val layers = listOf(
            LayerModel(id = "a", name = "A", type = LayerType.TEXT, x = 7f, y = 9f, width = 11f, groupId = "g", groupOrientation = "HORIZONTAL", groupSpacing = 4f),
            LayerModel(id = "b", name = "B", type = LayerType.TEXT, width = 20f, groupId = "g", groupOrientation = "HORIZONTAL"),
            LayerModel(id = "c", name = "C", type = LayerType.TEXT, width = 5f, groupId = "g", groupOrientation = "HORIZONTAL")
        )

        assertEquals(mapOf("a" to (7f to 9f), "b" to (22f to 9f), "c" to (46f to 9f)), GroupLayout.stackPositions(layers))
    }

    @Test
    fun overlapAndSingleMemberGroupsKeepAuthoredPositions() {
        val overlap = LayerModel(id = "a", name = "A", type = LayerType.TEXT, groupId = "g", groupOrientation = "OVERLAP")
        val overlap2 = overlap.copy(id = "b", x = 40f)
        val singleton = LayerModel(id = "solo", name = "Solo", type = LayerType.TEXT, groupId = "single", groupOrientation = "VERTICAL")

        val positions = GroupLayout.stackPositions(listOf(overlap, overlap2, singleton))

        assertTrue(positions.isEmpty())
    }

    @Test
    fun negativeSpacingIsClampedToZero() {
        val first = LayerModel(id = "a", name = "A", type = LayerType.TEXT, x = 0f, y = 0f, width = 10f, groupId = "g", groupOrientation = "HORIZONTAL", groupSpacing = -8f)
        val second = first.copy(id = "b", width = 5f)

        assertEquals(10f to 0f, GroupLayout.stackPositions(listOf(first, second))["b"])
    }
}
