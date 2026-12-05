package com.example.data

import java.io.File

/**
 * Lightweight SFNT signature validation for imported project fonts.
 * This rejects renamed images/archives and empty files before Typeface loads them.
 */
object FontAssetValidator {
    const val MAX_FONT_BYTES = 32L * 1024L * 1024L
    private val acceptedSignatures = listOf(
        byteArrayOf(0x00, 0x01, 0x00, 0x00),
        byteArrayOf(0x4F, 0x54, 0x54, 0x4F), // OpenType/CFF (OTTO)
        byteArrayOf(0x74, 0x72, 0x75, 0x65)  // legacy TrueType
    )

    fun isValid(file: File): Boolean {
        if (!file.isFile || file.length() !in 12L..MAX_FONT_BYTES) return false
        val header = ByteArray(4)
        return runCatching {
            file.inputStream().use { input ->
                if (input.read(header) != header.size) return@runCatching false
            }
            hasAcceptedSignature(header)
        }.getOrDefault(false)
    }

    fun hasAcceptedSignature(header: ByteArray): Boolean =
        header.size >= 4 && acceptedSignatures.any { signature ->
            signature.indices.all { index -> header[index] == signature[index] }
        }
}
