package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class ImageAssetValidatorTest {
    @Test
    fun detectsSupportedImageSignatures() {
        assertEquals(ImageAssetValidator.Format.PNG, ImageAssetValidator.detectFormat(
            byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        ))
        assertEquals(ImageAssetValidator.Format.JPEG, ImageAssetValidator.detectFormat(
            byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0x00)
        ))
        assertEquals(ImageAssetValidator.Format.WEBP, ImageAssetValidator.detectFormat(
            "RIFF0000WEBP".toByteArray()
        ))
        assertEquals(ImageAssetValidator.Format.GIF, ImageAssetValidator.detectFormat(
            "GIF89a".toByteArray()
        ))
    }

    @Test
    fun rejectsUnknownAndTruncatedSignatures() {
        assertNull(ImageAssetValidator.detectFormat("not an image".toByteArray()))
        assertNull(ImageAssetValidator.detectFormat(byteArrayOf(0x89.toByte(), 0x50, 0x4E)))
        assertNull(ImageAssetValidator.detectFormat("GIF8".toByteArray()))
    }

    @Test
    fun fileValidationChecksActualContentAndSize() {
        val directory = Files.createTempDirectory("akki-image-validator").toFile()
        try {
            val validGif = File(directory, "animation.gif").apply {
                writeBytes("GIF89a000000".toByteArray())
            }
            val renamedText = File(directory, "photo.png").apply {
                writeBytes("plain text data".toByteArray())
            }
            val empty = File(directory, "empty.webp").apply { writeBytes(byteArrayOf()) }

            assertTrue(ImageAssetValidator.isValid(validGif))
            assertEquals(ImageAssetValidator.Format.GIF, ImageAssetValidator.detectFormat(validGif))
            assertFalse(ImageAssetValidator.isValid(renamedText))
            assertFalse(ImageAssetValidator.isValid(empty))
        } finally {
            directory.deleteRecursively()
        }
    }
}
