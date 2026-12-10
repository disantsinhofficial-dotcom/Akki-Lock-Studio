package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ComponentDraftTest {
    private fun component() = SavedComponent.capture("Header", listOf(
        LayerModel(id = "title", name = "Title", type = LayerType.TEXT, textContent = "Original",
            colorHex = "#FFFFFFFF", fontSize = 24f, width = 180f, height = 60f),
        LayerModel(id = "back", name = "Backdrop", type = LayerType.SHAPE_RECT, colorHex = "#FF000000")
    ))

    @Test fun previewSummaryDescribesLayersAndFootprint() {
        val summary = ComponentPreviewSummary.from(component())
        assertEquals(2, summary.layerCount)
        assertEquals(listOf("Original"), summary.textSamples)
        assertEquals(2, summary.colorSamples.size)
        assertEquals(280f, summary.canvasFootprint.first)
        assertEquals(160f, summary.canvasFootprint.second)
    }

    @Test fun overridesApplyToCloneAndLeaveSavedComponentUnchanged() {
        val source = component()
        val edited = ComponentDraftOverrides(
            textContent = "Edited title",
            colorHex = "#FFFF00FF",
            fontSize = 42f,
            width = 240f
        ).applyTo(source)

        assertEquals("Original", source.layers[0].textContent)
        assertEquals("#FFFFFFFF", source.layers[0].colorHex)
        assertEquals("Edited title", edited.layers[0].textContent)
        assertEquals(42f, edited.layers[0].fontSize)
        assertEquals(240f, edited.layers[0].width)
        assertEquals("#FFFF00FF", edited.layers[0].colorHex)
        assertEquals("#FFFF00FF", edited.layers[1].colorHex)
    }

    @Test fun invalidDraftValuesAreRejected() {
        assertTrue(runCatching { ComponentDraftOverrides(fontSize = 0f) }.isFailure)
        assertTrue(runCatching { ComponentDraftOverrides(colorHex = "magenta") }.isFailure)
    }
}
