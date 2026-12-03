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
    fun horizontalDistributionKeepsAnchorsAndEvenlySpacesInteriorItems() {
        val layers = listOf(
            LayerModel(id = "a", name = "A", type = LayerType.TEXT, x = 0f, y = 5f, width = 10f),
            LayerModel(id = "b", name = "B", type = LayerType.TEXT, x = 20f, y = 8f, width = 10f),
            LayerModel(id = "c", name = "C", type = LayerType.TEXT, x = 60f, y = 9f, width = 10f),
            LayerModel(id = "d", name = "D", type = LayerType.TEXT, x = 100f, y = 5f, width = 10f)
        )

        val positions = GroupLayout.distributePositions(layers, true)
        assertEquals(33.333f, positions.getValue("b").first, 0.01f)
        assertEquals(8f, positions.getValue("b").second)
        assertEquals(66.667f, positions.getValue("c").first, 0.01f)
        assertEquals(9f, positions.getValue("c").second)
    }

    @Test
    fun verticalDistributionPreservesLockedInteriorItems() {
        val layers = listOf(
            LayerModel(id = "a", name = "A", type = LayerType.TEXT, x = 4f, y = 0f, height = 10f),
            LayerModel(id = "b", name = "B", type = LayerType.TEXT, x = 7f, y = 20f, height = 10f, isLocked = true),
            LayerModel(id = "c", name = "C", type = LayerType.TEXT, x = 9f, y = 50f, height = 10f),
            LayerModel(id = "d", name = "D", type = LayerType.TEXT, x = 4f, y = 100f, height = 10f)
        )

        val positions = GroupLayout.distributePositions(layers, false)
        assertEquals(9f, positions.getValue("c").first)
        assertEquals(66.667f, positions.getValue("c").second, 0.01f)
    }

    @Test
    fun distributionRequiresAtLeastThreeItems() {
        val layers = listOf(
            LayerModel(id = "a", name = "A", type = LayerType.TEXT, x = 0f),
            LayerModel(id = "b", name = "B", type = LayerType.TEXT, x = 20f)
        )
        assertTrue(GroupLayout.distributePositions(layers, true).isEmpty())
    }

    @Test
    fun negativeSpacingIsClampedToZero() {
        val first = LayerModel(id = "a", name = "A", type = LayerType.TEXT, x = 0f, y = 0f, width = 10f, groupId = "g", groupOrientation = "HORIZONTAL", groupSpacing = -8f)
        val second = first.copy(id = "b", width = 5f)

        assertEquals(10f to 0f, GroupLayout.stackPositions(listOf(first, second))["b"])
    }
}
