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
}
