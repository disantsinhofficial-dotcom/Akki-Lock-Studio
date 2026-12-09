package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class AssetDuplicateScanTest {
    private fun image(directory: File, name: String, marker: Byte): File =
        File(directory, name).apply {
            writeBytes(byteArrayOf(
                0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
                0, 0, 0, marker
            ))
        }

    @Test fun streamingDuplicateScanGroupsIdenticalFilesAndIgnoresInvalidFiles() {
        val directory = Files.createTempDirectory("asset-duplicate-stream").toFile()
        try {
            image(directory, "copy-a.png", 1)
            image(directory, "copy-b.png", 1)
            image(directory, "different.png", 2)
            File(directory, "invalid.png").writeText("not an image")

            val groups = AssetLibraryRepository.findDuplicates(directory)

            assertEquals(1, groups.size)
            assertEquals(listOf("copy-a.png", "copy-b.png"), groups.single().map { it.name })
            assertTrue(groups.flatten().none { it.name == "different.png" || it.name == "invalid.png" })
        } finally {
            directory.deleteRecursively()
        }
    }
}
