package com.example.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class FontAssetValidatorTest {
    @Test
    fun acceptsTrueTypeAndOpenTypeSignatures() {
        assertTrue(FontAssetValidator.hasAcceptedSignature(byteArrayOf(0, 1, 0, 0, 0, 0)))
        assertTrue(FontAssetValidator.hasAcceptedSignature("OTTO".toByteArray()))
        assertTrue(FontAssetValidator.hasAcceptedSignature("true".toByteArray()))
    }

    @Test
    fun rejectsUnsupportedAndShortSignatures() {
        assertFalse(FontAssetValidator.hasAcceptedSignature("PK\u0003\u0004".toByteArray()))
        assertFalse(FontAssetValidator.hasAcceptedSignature(byteArrayOf(0, 1, 0)))
    }

    @Test
    fun validatesFileSizeAndHeader() {
        val directory = Files.createTempDirectory("akki-font-validator").toFile()
        try {
            val valid = File(directory, "valid.ttf").apply {
                writeBytes(byteArrayOf(0, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0))
            }
            val renamedImage = File(directory, "image.ttf").apply {
                writeBytes("PNG image data".toByteArray())
            }
            val empty = File(directory, "empty.otf").apply { writeBytes(byteArrayOf()) }

            assertTrue(FontAssetValidator.isValid(valid))
            assertFalse(FontAssetValidator.isValid(renamedImage))
            assertFalse(FontAssetValidator.isValid(empty))
        } finally {
            directory.deleteRecursively()
        }
    }
}
