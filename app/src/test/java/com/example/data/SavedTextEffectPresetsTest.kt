package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SavedTextEffectPresetsTest {
    private fun layer() = LayerModel(
        id = "text-1",
        name = "Title",
        type = LayerType.TEXT,
        gradientStart = "#FFFF0000",
        gradientEnd = "#FF00FF00",
        gradientAngle = 123f,
        textStrokeColor = "#FF112233",
        textStrokeWidth = 4f,
        glowColor = "#FF00FFFF",
        glowRadius = 15f,
        shadowColor = "#88000000",
        shadowRadius = 9f,
        shadowDx = 2f,
        shadowDy = 3f
    )

    @Test fun captureAndApplyCopiesEffectsButPreservesTargetLayerContent() {
        val source = layer()
        val preset = SavedTextEffectPreset.capture("  Brand glow  ", source)
        val target = layer().copy(
            id = "text-2",
            name = "Subtitle",
            textContent = "Different text",
            gradientStart = "",
            gradientEnd = "",
            glowRadius = 0f
        )

        val applied = preset.applyTo(target)

        assertEquals("Brand glow", preset.name)
        assertEquals("text-2", applied.id)
        assertEquals("Subtitle", applied.name)
        assertEquals("Different text", applied.textContent)
        assertEquals(source.gradientStart, applied.gradientStart)
        assertEquals(source.gradientEnd, applied.gradientEnd)
        assertEquals(source.gradientAngle, applied.gradientAngle)
        assertEquals(source.textStrokeColor, applied.textStrokeColor)
        assertEquals(source.textStrokeWidth, applied.textStrokeWidth)
        assertEquals(source.glowColor, applied.glowColor)
        assertEquals(source.glowRadius, applied.glowRadius)
        assertEquals(source.shadowColor, applied.shadowColor)
        assertEquals(source.shadowRadius, applied.shadowRadius)
        assertEquals(source.shadowDx, applied.shadowDx)
        assertEquals(source.shadowDy, applied.shadowDy)
    }

    @Test fun codecRoundTripsMultiplePresets() {
        val expected = listOf(
            SavedTextEffectPreset.capture("Neon", layer()),
            SavedTextEffectPreset.capture("Minimal", layer().copy(
                gradientStart = "", gradientEnd = "", textStrokeColor = "",
                textStrokeWidth = 0f, glowColor = "", glowRadius = 0f
            ))
        )

        val actual = SavedTextEffectPresetCodec.decode(SavedTextEffectPresetCodec.encode(expected))

        assertEquals(expected, actual)
    }

    @Test fun renameAndDuplicateKeepAllEffectValues() {
        val original = SavedTextEffectPreset.capture("Original", layer())
        val renamed = original.renamed("  Updated  ")
        val duplicated = original.duplicate("Copy")

        assertEquals("Updated", renamed.name)
        assertEquals("Copy", duplicated.name)
        assertEquals(original.copy(name = "Updated"), renamed)
        assertEquals(original.copy(name = "Copy"), duplicated)
    }

    @Test fun codecIgnoresMalformedPayloadAndCaptureRejectsBlankName() {
        assertTrue(SavedTextEffectPresetCodec.decode("not-json").isEmpty())
        try {
            SavedTextEffectPreset.capture("   ", layer())
            throw AssertionError("Expected blank name to be rejected")
        } catch (_: IllegalArgumentException) {
            // Expected.
        }
    }
}
