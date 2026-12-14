package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TextEffectPresetMergeTest {
    private fun preset(name: String, color: String) = SavedTextEffectPreset(
        name = name,
        gradientStart = color,
        gradientEnd = "#FFFFFFFF",
        gradientAngle = 45f,
        textStrokeColor = "#FF000000",
        textStrokeWidth = 1f,
        glowColor = "",
        glowRadius = 0f,
        shadowColor = "#00000000",
        shadowRadius = 0f,
        shadowDx = 0f,
        shadowDy = 0f
    )

    @Test fun keepsExistingPresetWhenImportedNameDiffersOnlyByCase() {
        val existing = listOf(preset("Brand", "#FF0000FF"))
        val result = mergeTextEffectPresets(existing, listOf(preset(" brand ", "#FFFF0000")))
        assertEquals(existing, result)
    }

    @Test fun importsNewPresetsAndSkipsDuplicatesWithinImport() {
        val existing = listOf(preset("Brand", "#FF0000FF"))
        val imported = listOf(
            preset("Fresh", "#FF00FF00"),
            preset("fresh", "#FFFF0000"),
            preset("Another", "#FFFFFF00")
        )
        val result = mergeTextEffectPresets(existing, imported)
        assertEquals(listOf("Brand", "Fresh", "Another"), result.map { it.name })
        assertEquals("#FF00FF00", result[1].gradientStart)
    }

    @Test fun trimsImportedNamesAndDoesNotMutateInputs() {
        val existing = listOf(preset("Existing", "#FF0000FF"))
        val imported = listOf(preset("  New Style  ", "#FF00FF00"))
        val result = mergeTextEffectPresets(existing, imported)
        assertEquals("  New Style  ", imported.single().name)
        assertEquals("New Style", result.last().name)
        assertEquals(1, existing.size)
    }
}
