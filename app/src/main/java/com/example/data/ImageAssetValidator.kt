package com.example.data

import java.io.File

/**
 * Content-based validation for raster assets imported into a project.
 * File extensions and provider MIME types are not trusted on their own.
 */
object ImageAssetValidator {
    const val MAX_IMAGE_BYTES = 32L * 1024L * 1024L

    enum class Format(val extension: String, val mimeType: String, val animated: Boolean = false) {
        JPEG("jpg", "image/jpeg"),
        PNG("png", "image/png"),
        WEBP("webp", "image/webp"),
        GIF("gif", "image/gif", animated = true)
    }

    fun detectFormat(header: ByteArray): Format? {
        if (header.size >= 8 &&
            header[0] == 0x89.toByte() &&
            header.copyOfRange(1, 4).contentEquals("PNG".toByteArray()) &&
            header[4] == 0x0D.toByte() && header[5] == 0x0A.toByte() &&
            header[6] == 0x1A.toByte() && header[7] == 0x0A.toByte()
        ) return Format.PNG

        if (header.size >= 3 &&
            header[0] == 0xFF.toByte() && header[1] == 0xD8.toByte() &&
            header[2] == 0xFF.toByte()
        ) return Format.JPEG

        if (header.size >= 12 &&
            header.copyOfRange(0, 4).contentEquals("RIFF".toByteArray()) &&
            header.copyOfRange(8, 12).contentEquals("WEBP".toByteArray())
        ) return Format.WEBP

        if (header.size >= 6) {
            val signature = header.copyOfRange(0, 6).toString(Charsets.US_ASCII)
            if (signature == "GIF87a" || signature == "GIF89a") return Format.GIF
        }
        return null
    }

    fun detectFormat(file: File): Format? {
        if (!file.isFile || file.length() !in 12L..MAX_IMAGE_BYTES) return null
        return runCatching {
            val header = ByteArray(12)
            val count = file.inputStream().use { it.read(header) }
            if (count < 6) null else detectFormat(header.copyOf(count))
        }.getOrNull()
    }

    fun isValid(file: File): Boolean = detectFormat(file) != null
}
