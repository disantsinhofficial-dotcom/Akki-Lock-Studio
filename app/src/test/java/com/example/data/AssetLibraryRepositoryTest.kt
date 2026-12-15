package com.example.data

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.file.Files

class AssetLibraryRepositoryTest {
    private fun pngFile(directory: File, name: String): File {
        return File(directory, name).apply {
            writeBytes(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0))
        }
    }

    @Test fun storageStatsCountsValidGifInvalidAndTotalBytes() {
        val directory = Files.createTempDirectory("asset-storage-stats").toFile()
        try {
            val png = pngFile(directory, "photo.png")
            val gif = File(directory, "motion.gif").apply { writeBytes("GIF89a123456".toByteArray()) }
            val invalid = File(directory, "broken.png").apply { writeText("not an image") }

            val stats = AssetLibraryRepository.storageStats(directory)

            assertEquals(3, stats.totalFiles)
            assertEquals(2, stats.validImages)
            assertEquals(1, stats.animatedGifs)
            assertEquals(1, stats.invalidFiles)
            assertEquals(png.length() + gif.length() + invalid.length(), stats.totalBytes)
            assertTrue(stats.formattedSize.isNotBlank())
        } finally { directory.deleteRecursively() }
    }

    @Test fun storageStatsFormatsKilobytesMegabytesAndGigabytes() {
        assertEquals("1.0 KB", AssetStorageStats(1, 0, 0, 1, 1024L).formattedSize)
        assertEquals("1.0 MB", AssetStorageStats(1, 0, 0, 1, 1024L * 1024L).formattedSize)
        assertEquals("1.00 GB", AssetStorageStats(1, 0, 0, 1, 1024L * 1024L * 1024L).formattedSize)
        assertEquals("0.0 KB", AssetStorageStats(0, 0, 0, 0, 0L).formattedSize)
    }

    @Test fun inventoryCountsLayerAndBackgroundReferences() {
        val directory = Files.createTempDirectory("asset-library").toFile()
        try {
            val image = pngFile(directory, "wall.png")
            val layers = listOf(
                LayerModel(id = "1", name = "Image", type = LayerType.IMAGE, assetPath = image.absolutePath),
                LayerModel(id = "2", name = "Image copy", type = LayerType.IMAGE, assetPath = image.absolutePath)
            )
            val item = AssetLibraryRepository.list(directory, layers, image.absolutePath).single()
            assertEquals(3, item.usageCount)
            assertFalse(AssetLibraryRepository.canDelete(image, layers, image.absolutePath))
        } finally { directory.deleteRecursively() }
    }

    @Test fun deleteIsBlockedForUsedAssetAndAllowedForUnusedAsset() {
        val directory = Files.createTempDirectory("asset-library").toFile()
        try {
            val used = pngFile(directory, "used.png")
            val unused = pngFile(directory, "unused.png")
            val layers = listOf(LayerModel(id = "1", name = "Image", type = LayerType.IMAGE, assetPath = used.absolutePath))
            assertThrows(IllegalArgumentException::class.java) { AssetLibraryRepository.deleteUnused(used, layers, "") }
            assertTrue(AssetLibraryRepository.deleteUnused(unused, layers, ""))
            assertFalse(unused.exists())
        } finally { directory.deleteRecursively() }
    }

    @Test fun renameUpdatesEveryLayerAndBackgroundReference() {
        val directory = Files.createTempDirectory("asset-library").toFile()
        try {
            val original = pngFile(directory, "old.png")
            val layers = listOf(
                LayerModel(id = "1", name = "One", type = LayerType.IMAGE, assetPath = original.absolutePath),
                LayerModel(id = "2", name = "Two", type = LayerType.IMAGE, assetPath = original.absolutePath)
            )
            val result = AssetLibraryRepository.rename(original, "renamed image", layers, original.absolutePath)
            assertTrue(result.file.exists())
            assertEquals(2, result.layers.count { it.assetPath == result.file.canonicalPath })
            assertEquals(result.file.canonicalPath, result.backgroundAssetPath)
            assertFalse(original.exists())
        } finally { directory.deleteRecursively() }
    }

    @Test fun replacePreservesReferencesAndUpdatesImageTypeForGif() {
        val directory = Files.createTempDirectory("asset-library").toFile()
        try {
            val original = pngFile(directory, "picture.png")
            val replacement = File(directory, "incoming.gif").apply {
                writeBytes("GIF89a123456".toByteArray())
            }
            val layers = listOf(
                LayerModel(id = "1", name = "Image", type = LayerType.IMAGE, assetPath = original.absolutePath),
                LayerModel(id = "2", name = "Image copy", type = LayerType.IMAGE, assetPath = original.absolutePath)
            )
            val result = AssetLibraryRepository.replace(original, replacement, layers, original.absolutePath)
            assertTrue(result.file.name.endsWith(".gif"))
            assertEquals(2, result.layers.count { it.assetPath == result.file.canonicalPath && it.type == LayerType.GIF })
            assertEquals(result.file.canonicalPath, result.backgroundAssetPath)
            assertFalse(original.exists())
            assertFalse(replacement.exists())
        } finally { directory.deleteRecursively() }
    }

    @Test fun filtersGifAndInvalidFilesAndFindsMissingReferences() {
        val directory = Files.createTempDirectory("asset-library").toFile()
        try {
            pngFile(directory, "photo.png")
            File(directory, "motion.gif").writeBytes("GIF89a123456".toByteArray())
            File(directory, "broken.png").writeText("not an image")
            val missing = File(directory, "gone.gif")
            val layers = listOf(LayerModel(id = "1", name = "Missing", type = LayerType.GIF, assetPath = missing.absolutePath))
            assertEquals("motion", AssetLibraryRepository.list(directory, emptyList(), "", filter = AssetLibraryFilter.GIFS).single().displayName)
            assertEquals("broken", AssetLibraryRepository.list(directory, emptyList(), "", filter = AssetLibraryFilter.INVALID).single().displayName)
            assertTrue(AssetLibraryRepository.list(directory, layers, "").any { it.isMissing && it.usageCount == 1 })
        } finally { directory.deleteRecursively() }
    }
    @Test fun repairMissingRelinksAllLayerAndBackgroundReferencesAndUpdatesGifType() {
        val directory = Files.createTempDirectory("asset-library-repair").toFile()
        try {
            val missing = File(directory, "lost.png")
            val replacement = File(directory, "recovered.gif").apply {
                writeBytes("GIF89a123456".toByteArray())
            }
            val layers = listOf(
                LayerModel(id = "1", name = "Image", type = LayerType.IMAGE, assetPath = missing.absolutePath),
                LayerModel(id = "2", name = "Image copy", type = LayerType.IMAGE, assetPath = missing.absolutePath),
                LayerModel(id = "3", name = "Unrelated", type = LayerType.IMAGE, assetPath = "")
            )

            val result = AssetLibraryRepository.repairMissing(missing, replacement, layers, missing.absolutePath)

            assertEquals(2, result.layers.count { it.assetPath == replacement.canonicalPath && it.type == LayerType.GIF })
            assertEquals("", result.layers.last().assetPath)
            assertEquals(replacement.canonicalPath, result.backgroundAssetPath)
            assertTrue(replacement.isFile)
            assertFalse(missing.exists())
        } finally { directory.deleteRecursively() }
    }

    @Test fun replaceRejectsUsingTheCurrentAssetAsItsOwnReplacement() {
        val directory = Files.createTempDirectory("asset-library-self-replace").toFile()
        try {
            val original = pngFile(directory, "picture.png")
            val originalBytes = original.readBytes()
            assertThrows(IllegalArgumentException::class.java) {
                AssetLibraryRepository.replace(original, original, emptyList(), "")
            }
            assertTrue(original.isFile)
            assertTrue(original.readBytes().contentEquals(originalBytes))
            assertTrue(directory.listFiles().orEmpty().none { it.name.startsWith(".backup_") || it.name.startsWith(".replace_") })
        } finally { directory.deleteRecursively() }
    }

}
