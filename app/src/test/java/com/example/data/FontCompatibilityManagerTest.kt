package com.example.data

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.file.Files

class FontCompatibilityManagerTest {
    private fun validFont(directory: File, name: String): File =
        File(directory, name).apply { writeBytes(byteArrayOf(0, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0)) }

    private fun layer(id: String, key: String, path: String) = LayerModel(
        id = id, name = id, type = LayerType.TEXT,
        fontName = key, fontAssetId = key, fontAssetPath = path
    )

    @Test fun scannerGroupsMissingFontReferencesAcrossLayers() {
        val missing = File("/not-present/ghost.ttf").absolutePath
        val report = FontCompatibilityManager.scan(listOf(layer("a", "ghost", missing), layer("b", "ghost", missing)))
        assertEquals(1, report.missingFonts.size)
        assertEquals(listOf("a", "b"), report.missingFonts.single().layerIds)
        assertFalse(report.isCompatible)
    }

    @Test fun replacementIsAppliedToEveryLayerAndCanBeRestored() {
        val dir = Files.createTempDirectory("font-map").toFile()
        try {
            val replacement = validFont(dir, "fallback.ttf")
            val missing = File(dir, "lost.ttf").absolutePath
            val layers = listOf(layer("a", "lost", missing), layer("b", "lost", missing))
            val replaced = FontCompatibilityManager.replaceMissingFont(layers, "lost", replacement)
            assertTrue(replaced.all { it.fontAssetPath == replacement.absolutePath })
            assertTrue(replaced.all { it.originalFontAssetPath == missing })
            val restored = FontCompatibilityManager.restoreOriginalFont(replaced, "a")
            assertEquals(missing, restored.first().fontAssetPath)
            assertEquals(replacement.absolutePath, restored.last().fontAssetPath)
        } finally { dir.deleteRecursively() }
    }

    @Test fun bulkMappingValidatesAllReplacementFonts() {
        val dir = Files.createTempDirectory("font-bulk").toFile()
        try {
            val first = validFont(dir, "one.ttf")
            val second = validFont(dir, "two.otf")
            val missingOne = File(dir, "gone-one.ttf").absolutePath
            val missingTwo = File(dir, "gone-two.otf").absolutePath
            val result = FontCompatibilityManager.mapFonts(
                listOf(layer("a", "one", missingOne), layer("b", "two", missingTwo)),
                mapOf("one" to first, "two" to second)
            )
            assertEquals(first.absolutePath, result[0].fontAssetPath)
            assertEquals(second.absolutePath, result[1].fontAssetPath)
        } finally { dir.deleteRecursively() }
    }

    @Test fun importAndExportPreflightUseSameScanner() {
        val missing = layer("a", "ghost", File("/not-present/ghost.ttf").absolutePath)
        assertFalse(FontCompatibilityManager.checkImportCompatibility(listOf(missing)).isCompatible)
        assertFalse(FontCompatibilityManager.checkExportCompatibility(listOf(missing)).isCompatible)
    }

    @Test fun bulkMappingRejectsUnknownFontKeys() {
        val dir = Files.createTempDirectory("font-unknown-key").toFile()
        try {
            val replacement = validFont(dir, "replacement.ttf")
            val missing = File(dir, "gone.ttf").absolutePath
            val layers = listOf(layer("a", "known", missing))
            val error = runCatching {
                FontCompatibilityManager.mapFonts(layers, mapOf("not-in-project" to replacement))
            }.exceptionOrNull()
            assertNotNull(error)
            assertTrue(error?.message.orEmpty().contains("No project layers use font key"))
        } finally { dir.deleteRecursively() }
    }

    @Test fun bulkMappingValidatesEveryReplacementBeforeChangingLayers() {
        val dir = Files.createTempDirectory("font-invalid-bulk").toFile()
        try {
            val valid = validFont(dir, "valid.ttf")
            val invalid = File(dir, "broken.ttf").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }
            val missingOne = File(dir, "gone-one.ttf").absolutePath
            val missingTwo = File(dir, "gone-two.ttf").absolutePath
            val layers = listOf(layer("a", "one", missingOne), layer("b", "two", missingTwo))
            val error = runCatching {
                FontCompatibilityManager.mapFonts(layers, mapOf("one" to valid, "two" to invalid))
            }.exceptionOrNull()
            assertNotNull(error)
            assertEquals(missingOne, layers[0].fontAssetPath)
            assertEquals(missingTwo, layers[1].fontAssetPath)
        } finally { dir.deleteRecursively() }
    }

}
