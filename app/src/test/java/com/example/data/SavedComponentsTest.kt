package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SavedComponentsTest {
    private fun sampleLayers() = listOf(
        LayerModel(id = "one", name = "Title", type = LayerType.TEXT, x = 40f, y = 60f,
            textContent = "Hello", fontSize = 32f, groupId = "brand", groupOrientation = "HORIZONTAL"),
        LayerModel(id = "two", name = "Glow", type = LayerType.SHAPE_RECT, x = 50f, y = 80f,
            colorHex = "#FF00FFFF", groupId = "brand", groupOrientation = "HORIZONTAL")
    )

    @Test fun captureTrimsNameAndRejectsEmptySelectionOrName() {
        assertEquals("Header", SavedComponent.capture(" Header ", sampleLayers()).name)
        assertTrue(runCatching { SavedComponent.capture("  ", sampleLayers()) }.isFailure)
        assertTrue(runCatching { SavedComponent.capture("Empty", emptyList()) }.isFailure)
    }

    @Test fun codecRoundTripsLayerContentAndGroupStructure() {
        val expected = listOf(SavedComponent.capture("Neon Header", sampleLayers()))
        val actual = SavedComponentCodec.decode(SavedComponentCodec.encode(expected))
        assertEquals(expected, actual)
    }

    @Test fun instantiateCreatesFreshIdsAndRemapsInternalGroups() {
        val source = sampleLayers()
        val component = SavedComponent.capture("Header", source)
        val clones = component.instantiate(emptyList())
        assertEquals(2, clones.size)
        assertTrue(clones.none { it.id == "one" || it.id == "two" })
        assertEquals(2, clones.map { it.id }.distinct().size)
        assertEquals(1, clones.map { it.groupId }.distinct().size)
        assertNotEquals("brand", clones.first().groupId)
        assertEquals("Hello", clones.first().textContent)
        assertEquals(64f, clones.first().x)
        assertEquals(84f, clones.first().y)
        assertEquals(source, component.layers)
    }

    @Test fun malformedLibraryPayloadReturnsEmptyList() {
        assertTrue(SavedComponentCodec.decode("not-json").isEmpty())
    }
}
