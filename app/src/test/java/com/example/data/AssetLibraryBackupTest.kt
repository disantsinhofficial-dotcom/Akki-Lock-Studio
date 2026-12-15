package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import java.util.zip.ZipInputStream

class AssetLibraryBackupTest {
    private fun pngFile(directory: File, name: String): File =
        File(directory, name).apply {
            writeBytes(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0))
        }

    @Test fun backupIncludesOnlyValidatedImageAssetsAndRestoresThem() {
        val source = Files.createTempDirectory("asset-backup-source").toFile()
        val target = Files.createTempDirectory("asset-backup-target").toFile()
        try {
            val image = pngFile(source, "wall.png")
            File(source, "invalid.png").writeText("not an image")
            File(source, "notes.txt").writeText("not an asset")
            val archive = ByteArrayOutputStream()

            assertEquals(1, AssetLibraryBackup.writeBackup(source, archive))
            val result = AssetLibraryBackup.restoreBackup(ByteArrayInputStream(archive.toByteArray()), target)

            assertEquals(1, result.restored)
            assertEquals(0, result.skipped)
            assertTrue(File(target, "wall.png").readBytes().contentEquals(image.readBytes()))
            assertFalse(File(target, "invalid.png").exists())
        } finally {
            source.deleteRecursively()
            target.deleteRecursively()
        }
    }

    @Test fun restoreNeverOverwritesExistingAssetsAndUsesUniqueNames() {
        val target = Files.createTempDirectory("asset-backup-collision").toFile()
        try {
            pngFile(target, "wall.png").writeBytes("GIF89a123456".toByteArray())
            val archive = ByteArrayOutputStream()
            ZipOutputStream(archive).use { zip ->
                zip.putNextEntry(ZipEntry("wall.png"))
                zip.write("GIF89a654321".toByteArray())
                zip.closeEntry()
            }

            val result = AssetLibraryBackup.restoreBackup(ByteArrayInputStream(archive.toByteArray()), target)

            assertEquals(1, result.restored)
            assertEquals("GIF89a123456", File(target, "wall.png").readText())
            assertEquals("GIF89a654321", File(target, "wall_restored_1.png").readText())
        } finally {
            target.deleteRecursively()
        }
    }

    @Test fun restoreSkipsTraversalHiddenAndInvalidEntries() {
        val target = Files.createTempDirectory("asset-backup-safe").toFile()
        try {
            val archive = ByteArrayOutputStream()
            ZipOutputStream(archive).use { zip ->
                listOf("../escape.png", ".hidden.png", "bad.png").forEach { name ->
                    zip.putNextEntry(ZipEntry(name))
                    zip.write("not-a-valid-image".toByteArray())
                    zip.closeEntry()
                }
                zip.putNextEntry(ZipEntry("valid.gif"))
                zip.write("GIF89a123456".toByteArray())
                zip.closeEntry()
            }

            val result = AssetLibraryBackup.restoreBackup(ByteArrayInputStream(archive.toByteArray()), target)

            assertEquals(1, result.restored)
            assertEquals(3, result.skipped)
            assertTrue(File(target, "valid.gif").isFile)
            assertFalse(File(target.parentFile, "escape.png").exists())
            assertFalse(File(target, ".hidden.png").exists())
        } finally {
            target.deleteRecursively()
        }
    }

    @Test fun selectedExportContainsOnlySelectedValidFilesAndPreservesOriginals() {
        val source = Files.createTempDirectory("asset-selected-export").toFile()
        try {
            val selected = pngFile(source, "selected.png")
            val originalBytes = selected.readBytes()
            val notSelected = pngFile(source, "not-selected.png")
            File(source, "invalid.png").writeText("not an image")
            val archive = ByteArrayOutputStream()

            assertEquals(1, AssetLibraryBackup.writeSelectedAssets(listOf(selected, selected, File(source, "invalid.png")), archive))

            val entries = linkedMapOf<String, ByteArray>()
            ZipInputStream(ByteArrayInputStream(archive.toByteArray())).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    entries[entry.name] = zip.readBytes()
                }
            }
            assertEquals(setOf("selected.png"), entries.keys)
            assertTrue(entries.getValue("selected.png").contentEquals(originalBytes))
            assertTrue(selected.readBytes().contentEquals(originalBytes))
            assertTrue(notSelected.isFile)
        } finally {
            source.deleteRecursively()
        }
    }

    @Test fun selectedExportRenamesDuplicateBasenamesWithoutOverwriting() {
        val firstDir = Files.createTempDirectory("asset-export-one").toFile()
        val secondDir = Files.createTempDirectory("asset-export-two").toFile()
        try {
            val first = pngFile(firstDir, "same.png")
            val second = pngFile(secondDir, "same.png").apply { writeBytes(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3, 4)) }
            val archive = ByteArrayOutputStream()
            assertEquals(2, AssetLibraryBackup.writeSelectedAssets(listOf(first, second), archive))
            val names = mutableListOf<String>()
            ZipInputStream(ByteArrayInputStream(archive.toByteArray())).use { zip ->
                while (true) names += (zip.nextEntry?.name ?: break)
            }
            assertEquals(listOf("same.png", "same_2.png"), names)
            assertTrue(first.isFile && second.isFile)
        } finally {
            firstDir.deleteRecursively()
            secondDir.deleteRecursively()
        }
    }

    @Test fun restoreRejectsOversizedExpandedAssetWithoutLeavingPartialFile() {
        val target = Files.createTempDirectory("asset-backup-oversized").toFile()
        try {
            val archive = ByteArrayOutputStream()
            ZipOutputStream(archive).use { zip ->
                zip.putNextEntry(ZipEntry("oversized.png"))
                val chunk = ByteArray(64 * 1024)
                repeat((32 * 1024 * 1024 / chunk.size) + 1) { zip.write(chunk) }
                zip.closeEntry()
            }

            org.junit.Assert.assertThrows(java.io.IOException::class.java) {
                AssetLibraryBackup.restoreBackup(ByteArrayInputStream(archive.toByteArray()), target)
            }
            assertFalse(File(target, "oversized.png").exists())
            assertTrue(target.listFiles().orEmpty().none { it.name.startsWith(".restore_") })
        } finally {
            target.deleteRecursively()
        }
    }

}
