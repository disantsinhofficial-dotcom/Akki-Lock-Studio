package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AddItemCatalogTest {
    @Test
    fun catalogProvidesDistinctShapeAndSystemComponentChoices() {
        val definitions = AddItemCatalog.definitions
        assertTrue(definitions.any { it.title == "Rectangle" && it.type == LayerType.SHAPE_RECT })
        assertTrue(definitions.any { it.title == "Circle" && it.type == LayerType.SHAPE_CIRCLE })
        assertTrue(definitions.any { it.title == "Path" && it.type == LayerType.SHAPE_PATH })
        assertTrue(definitions.any { it.title == "Clock Component" && it.componentKind == "CLOCK" })
        assertTrue(definitions.any { it.title == "Battery Component" && it.componentKind == "BATTERY" })
        assertTrue(definitions.any { it.title == "Music Component" && it.componentKind == "MUSIC" })
        assertTrue(definitions.any { it.title == "Weather" && it.type == LayerType.WEATHER })
    }

    @Test
    fun itemDefinitionsCreateLayersWithTheirOwnDefaults() {
        val circle = AddItemCatalog.definitions.first { it.title == "Circle" }.createLayer("circle-id")
        val clock = AddItemCatalog.definitions.first { it.title == "Clock Component" }.createLayer("clock-id")
        val path = AddItemCatalog.definitions.first { it.title == "Path" }.createLayer("path-id")
        assertEquals(LayerType.SHAPE_CIRCLE, circle.type)
        assertEquals(100f, circle.width)
        assertEquals(100f, circle.height)
        assertEquals("CLOCK", clock.componentKind)
        assertEquals("clock-id", clock.id)
        assertEquals(LayerType.SHAPE_PATH, path.type)
        assertEquals(160f, path.width)
        assertEquals("", path.svgPathData)
    }

    @Test
    fun onlyImageItemsRequireAssetPicker() {
        val images = AddItemCatalog.definitions.filter { it.requiresAssetPicker }
        assertEquals(setOf("Image", "Animated Image"), images.map { it.title }.toSet())
        assertFalse(AddItemCatalog.definitions.first { it.title == "Circle" }.requiresAssetPicker)
    }
}
