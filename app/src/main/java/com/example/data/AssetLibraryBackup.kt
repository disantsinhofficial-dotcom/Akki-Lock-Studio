package com.example.data

import java.io.File
import java.io.InputStream
import java.io.IOException
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Portable backup for the image/GIF files in the editor asset library.
 * Archive entries are flat filenames only; restore never extracts arbitrary paths.
 */
object AssetLibraryBackup {
    private const val MAX_RESTORE_ENTRY_BYTES = ImageAssetValidator.MAX_IMAGE_BYTES
    private const val MAX_RESTORE_TOTAL_BYTES = 128L * 1024L * 1024L

    data class RestoreResult(val restored: Int, val skipped: Int)

    fun writeBackup(directory: File, output: OutputStream): Int {
        require(directory.exists() || directory.mkdirs()) { "Asset folder is unavailable" }
        val files = directory.listFiles().orEmpty()
            .filter { it.isFile && ImageAssetValidator.detectFormat(it) != null }
            .sortedBy { it.name.lowercase() }
        ZipOutputStream(output).use { zip ->
            files.forEach { file ->
                zip.putNextEntry(ZipEntry(file.name))
                file.inputStream().use { input -> input.copyTo(zip) }
                zip.closeEntry()
            }
        }
        return files.size
    }

    /**
     * Exports only the supplied, validated image assets. ZIP names are flat,
     * collision-safe basenames; source files are streamed and never modified.
     */
    fun writeSelectedAssets(files: List<File>, output: OutputStream): Int {
        val seenPaths = mutableSetOf<String>()
        val usedNames = mutableSetOf<String>()
        val selected = files.filter { file ->
            val canonical = runCatching { file.canonicalPath }.getOrNull() ?: return@filter false
            file.isFile && seenPaths.add(canonical) && ImageAssetValidator.detectFormat(file) != null
        }
        var written = 0
        ZipOutputStream(output).use { zip ->
            selected.forEach { file ->
                val base = file.name.substringBeforeLast('.', file.name).ifBlank { "asset" }
                val extension = file.name.substringAfterLast('.', "").ifBlank {
                    ImageAssetValidator.detectFormat(file)?.extension ?: "img"
                }
                var candidate = "${base}.${extension}"
                var suffix = 2
                while (!usedNames.add(candidate.lowercase())) {
                    candidate = "${base}_${suffix++}.${extension}"
                }
                zip.putNextEntry(ZipEntry(candidate))
                file.inputStream().use { input -> input.copyTo(zip) }
                zip.closeEntry()
                written++
            }
        }
        return written
    }

    fun restoreBackup(input: InputStream, directory: File): RestoreResult {
        require(directory.exists() || directory.mkdirs()) { "Asset folder is unavailable" }
        val root = directory.canonicalFile
        var restored = 0
        var skipped = 0
        var totalUncompressedBytes = 0L
        ZipInputStream(input).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (entry.isDirectory || entry.name != File(entry.name).name ||
                    entry.name.isBlank() || entry.name.startsWith(".")
                ) {
                    skipped++
                    zip.closeEntry()
                    continue
                }
                val destination = File(root, entry.name)
                if (destination.canonicalFile.parentFile != root ||
                    destination.extension.lowercase() !in setOf("png", "jpg", "jpeg", "webp", "gif")
                ) {
                    skipped++
                    zip.closeEntry()
                    continue
                }
                val staging = File(root, ".restore_${System.nanoTime()}.part")
                try {
                    staging.outputStream().use { output ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                        var entryBytes = 0L
                        while (true) {
                            val count = zip.read(buffer)
                            if (count < 0) break
                            entryBytes += count
                            totalUncompressedBytes += count
                            if (entryBytes > MAX_RESTORE_ENTRY_BYTES ||
                                totalUncompressedBytes > MAX_RESTORE_TOTAL_BYTES
                            ) {
                                throw IOException("Asset backup exceeds the restore size limit")
                            }
                            output.write(buffer, 0, count)
                        }
                    }
                    if (ImageAssetValidator.detectFormat(staging) == null) {
                        skipped++
                        continue
                    }
                    val target = uniqueDestination(destination)
                    if (staging.renameTo(target)) restored++ else skipped++
                } catch (_: IOException) {
                    skipped++
                } finally {
                    staging.delete()
                    zip.closeEntry()
                }
            }
        }
        return RestoreResult(restored, skipped)
    }

    private fun uniqueDestination(original: File): File {
        if (!original.exists()) return original
        val base = original.nameWithoutExtension
        val extension = original.extension
        var index = 1
        while (true) {
            val candidate = File(original.parentFile, "${base}_restored_${index}.${extension}")
            if (!candidate.exists()) return candidate
            index++
        }
    }
}
