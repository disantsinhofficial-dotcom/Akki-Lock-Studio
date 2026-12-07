package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SavedTextAnimationPresetsTest {
    private fun sampleLayer() = LayerModel(
        id = "title", name = "Title", type = LayerType.TEXT,
        textContent = "Hello world",
        textAnimationMode = "WORD",
        textAnimationStyle = "SLIDE",
        textAnimationDirection = "LEFT",
        textAnimationStaggerMs = 85L,
        animationDuration = 2400L,
        animationDelay = 500L
    )

    @Test fun captureApplyAndRenamePreserveTargetLayerIdentityAndContent() {
        val preset = SavedTextAnimationPreset.capture("  Cinematic custom  ", sampleLayer())
        val target = sampleLayer().copy(id = "subtitle", name = "Subtitle", textContent = "Different words")
            .copy(textAnimationMode = "NONE", animationDelay = 0L)

        val applied = preset.applyTo(target)

        assertEquals("Cinematic custom", preset.name)
        assertEquals("subtitle", applied.id)
        assertEquals("Subtitle", applied.name)
        assertEquals("Different words", applied.textContent)
        assertEquals("WORD", applied.textAnimationMode)
        assertEquals("SLIDE", applied.textAnimationStyle)
        assertEquals("LEFT", applied.textAnimationDirection)
        assertEquals(85L, applied.textAnimationStaggerMs)
        assertEquals(2400L, applied.animationDuration)
        assertEquals(500L, applied.animationDelay)
        assertEquals("Renamed", preset.renamed(" Renamed ").name)
        assertEquals("Copy", preset.duplicate("Copy").name)
    }

    @Test fun codecRoundTripsAndRejectsInvalidAnimationValues() {
        val presets = listOf(
            SavedTextAnimationPreset.capture("My preset", sampleLayer()),
            SavedTextAnimationPreset.builtIns.first()
        )
        assertEquals(presets, SavedTextAnimationPresetCodec.decode(SavedTextAnimationPresetCodec.encode(presets)))
        val invalid = """[{"name":"bad","mode":"EXPLODE","style":"FADE","direction":"UP"}]"""
        assertTrue(SavedTextAnimationPresetCodec.decode(invalid).isEmpty())
        assertTrue(SavedTextAnimationPresetCodec.decode("not-json").isEmpty())
    }

    @Test fun builtInGalleryContainsExpectedStarterStyles() {
        assertEquals(
            listOf("Cinematic", "Smooth Fade", "Bounce", "Typewriter", "Slide"),
            SavedTextAnimationPreset.builtIns.map { it.name }
        )
        assertTrue(SavedTextAnimationPreset.builtIns.all { it.durationMs > 0L })
    }
    @Test fun captureClampsTimingAndRejectsBlankRename() {
        val source = sampleLayer().copy(
            textAnimationStaggerMs = 99_999L,
            animationDuration = 0L,
            animationDelay = -10L
        )
        val captured = SavedTextAnimationPreset.capture("Bounded", source)
        assertEquals(2_000L, captured.staggerMs)
        assertEquals(1L, captured.durationMs)
        assertEquals(0L, captured.startDelayMs)
        try {
            captured.renamed("   ")
            throw AssertionError("Expected blank rename to be rejected")
        } catch (_: IllegalArgumentException) {
            // Expected.
        }
    }

    @Test fun codecKeepsValidUnicodeEntriesAndSkipsMalformedRows() {
        val json = """[
            {"name":"心 • Neon","mode":"character","style":"bounce","direction":"down","staggerMs":99999,"durationMs":0,"startDelayMs":70000},
            {"name":" ","mode":"WORD","style":"FADE","direction":"UP"},
            {"name":"Broken","mode":"UNKNOWN","style":"FADE","direction":"UP"},
            null
        ]"""
        val decoded = SavedTextAnimationPresetCodec.decode(json)
        assertEquals(1, decoded.size)
        assertEquals("心 • Neon", decoded.single().name)
        assertEquals("CHARACTER", decoded.single().mode)
        assertEquals("BOUNCE", decoded.single().style)
        assertEquals("DOWN", decoded.single().direction)
        assertEquals(2_000L, decoded.single().staggerMs)
        assertEquals(1L, decoded.single().durationMs)
        assertEquals(60_000L, decoded.single().startDelayMs)
    }

    @Test fun everyBuiltInPresetCanBeAppliedWithoutChangingLayerIdentity() {
        SavedTextAnimationPreset.builtIns.forEach { preset ->
            val target = sampleLayer().copy(id = "keep-id", textContent = "Keep this")
            val applied = preset.applyTo(target)
            assertEquals("keep-id", applied.id)
            assertEquals("Keep this", applied.textContent)
            assertEquals(preset.mode, applied.textAnimationMode)
            assertEquals(preset.style, applied.textAnimationStyle)
            assertEquals(preset.direction, applied.textAnimationDirection)
        }
    }

}
