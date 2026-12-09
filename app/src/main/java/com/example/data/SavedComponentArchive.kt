package com.example.data

import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Safe ZIP interchange for the user's reusable component library. */
object SavedComponentArchive {
    private const val ENTRY_NAME = "akki-components.json"
    private const val MAX_ARCHIVE_BYTES = 5 * 1024 * 1024

    fun export(components: List<SavedComponent>, output: OutputStream): Int {
        require(components.size <= 500) { "A component archive can contain at most 500 components" }
        val payload = SavedComponentCodec.encode(components).toByteArray(Charsets.UTF_8)
        require(payload.size <= MAX_ARCHIVE_BYTES) { "Component archive is too large" }
        ZipOutputStream(output).use { zip ->
            zip.putNextEntry(ZipEntry(ENTRY_NAME))
            zip.write(payload)
            zip.closeEntry()
        }
        return components.size
    }

    fun import(input: InputStream): List<SavedComponent> {
        var payload: ByteArray? = null
        ZipInputStream(input).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (!entry.isDirectory && entry.name == ENTRY_NAME) {
                    require(payload == null) { "Archive contains duplicate component data" }
                    val out = java.io.ByteArrayOutputStream()
                    val buffer = ByteArray(8192)
                    var total = 0
                    while (true) {
                        val count = zip.read(buffer)
                        if (count < 0) break
                        total += count
                        require(total <= MAX_ARCHIVE_BYTES) { "Component archive is too large" }
                        out.write(buffer, 0, count)
                    }
                    payload = out.toByteArray()
                }
                zip.closeEntry()
            }
        }
        val json = payload?.toString(Charsets.UTF_8) ?: error("No Akki component data found in ZIP")
        val decoded = SavedComponentCodec.decode(json)
        require(decoded.isNotEmpty()) { "The ZIP contains no valid components" }
        require(decoded.size <= 500) { "A component archive can contain at most 500 components" }
        return decoded
    }
}
