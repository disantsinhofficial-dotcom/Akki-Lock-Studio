package com.example.data

import java.io.File
import java.util.Locale
import java.security.MessageDigest

/** A read-only inventory item for an imported raster asset in app-private storage. */
data class LibraryAsset(
    val file: File,
    val displayName: String,
    val format: ImageAssetValidator.Format?,
    val sizeBytes: Long,
    val modifiedAt: Long,
    val usageCount: Int,
    val isMissing: Boolean = false
) {
    val isAnimated: Boolean get() = format?.animated == true
    val extension: String get() = file.extension.lowercase(Locale.ROOT)
}

data class AssetStorageStats(
    val totalFiles: Int,
    val validImages: Int,
    val animatedGifs: Int,
    val invalidFiles: Int,
    val totalBytes: Long
) {
    val formattedSize: String
        get() = when {
            totalBytes >= 1024L * 1024L * 1024L -> String.format(Locale.ROOT, "%.2f GB", totalBytes / (1024.0 * 1024.0 * 1024.0))
            totalBytes >= 1024L * 1024L -> String.format(Locale.ROOT, "%.1f MB", totalBytes / (1024.0 * 1024.0))
            else -> String.format(Locale.ROOT, "%.1f KB", totalBytes / 1024.0)
        }
}

enum class AssetLibraryFilter { ALL, IMAGES, GIFS, INVALID }
enum class AssetLibrarySort { NAME, RECENT, LARGEST, MOST_USED }

/**
 * Inventory and safe file operations for the editor's shared project_assets directory.
 * References are compared using canonical paths so aliases cannot bypass delete protection.
 */
object AssetLibraryRepository {
    /** Calculates project asset storage without decoding image pixel data. */
    fun storageStats(directory: File): AssetStorageStats {
        val files = directory.listFiles()?.filter { it.isFile }.orEmpty()
        var valid = 0
        var gifs = 0
        var invalid = 0
        var bytes = 0L
        files.forEach { file ->
            bytes += file.length()
            val format = ImageAssetValidator.detectFormat(file)
            if (format == null) invalid++ else {
                valid++
                if (format.animated) gifs++
            }
        }
        return AssetStorageStats(files.size, valid, gifs, invalid, bytes)
    }

    /** Finds byte-identical valid image assets; no files are modified. */
    fun findDuplicates(directory: File): List<List<File>> {
        val digest = MessageDigest.getInstance("SHA-256")
        return directory.listFiles()?.asSequence()
            ?.filter { it.isFile && ImageAssetValidator.detectFormat(it) != null }
            ?.groupBy { file ->
                digest.reset()
                file.inputStream().buffered().use { input ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        digest.update(buffer, 0, count)
                    }
                }
                digest.digest().joinToString("") { byte -> "%02x".format(byte) }
            }
            ?.values
            ?.filter { it.size > 1 }
            ?.map { group -> group.sortedBy { it.name.lowercase(Locale.ROOT) } }
            ?.sortedBy { it.first().name.lowercase(Locale.ROOT) }
            .orEmpty()
    }
    fun list(
        directory: File,
        layers: List<LayerModel>,
        backgroundAssetPath: String,
        query: String = "",
        filter: AssetLibraryFilter = AssetLibraryFilter.ALL,
        sort: AssetLibrarySort = AssetLibrarySort.NAME
    ): List<LibraryAsset> {
        val root = directory.canonicalFile
        val referenced = referenceCounts(layers, backgroundAssetPath)
        val files = root.listFiles()?.filter { file ->
            file.isFile && file.extension.lowercase(Locale.ROOT) in setOf("png", "jpg", "jpeg", "webp", "gif")
        }.orEmpty()
        val entries = files.map { file ->
            val canonical = runCatching { file.canonicalPath }.getOrDefault(file.absolutePath)
            LibraryAsset(
                file = file,
                displayName = file.nameWithoutExtension,
                format = ImageAssetValidator.detectFormat(file),
                sizeBytes = file.length(),
                modifiedAt = file.lastModified(),
                usageCount = referenced[canonical] ?: 0
            )
        }.toMutableList()

        // Keep references to removed files visible so the user can diagnose broken projects.
        referenced.forEach { (path, count) ->
            val file = File(path)
            if (count > 0 && !file.exists()) {
                entries += LibraryAsset(file, file.nameWithoutExtension, null, 0L, 0L, count, isMissing = true)
            }
        }

        val normalizedQuery = query.trim().lowercase(Locale.ROOT)
        return entries.filter { asset ->
            val matchesQuery = normalizedQuery.isEmpty() ||
                asset.displayName.lowercase(Locale.ROOT).contains(normalizedQuery) ||
                asset.file.name.lowercase(Locale.ROOT).contains(normalizedQuery)
            val matchesFilter = when (filter) {
                AssetLibraryFilter.ALL -> true
                AssetLibraryFilter.IMAGES -> asset.format != null && !asset.isAnimated
                AssetLibraryFilter.GIFS -> asset.isAnimated
                AssetLibraryFilter.INVALID -> asset.format == null
            }
            matchesQuery && matchesFilter
        }.sortedWith(
            compareBy<LibraryAsset> { !it.isMissing }.thenComparator { left, right ->
                when (sort) {
                    AssetLibrarySort.NAME -> left.displayName.compareTo(right.displayName, ignoreCase = true)
                    AssetLibrarySort.RECENT -> right.modifiedAt.compareTo(left.modifiedAt)
                    AssetLibrarySort.LARGEST -> right.sizeBytes.compareTo(left.sizeBytes)
                    AssetLibrarySort.MOST_USED -> right.usageCount.compareTo(left.usageCount)
                }
            }.thenBy { it.displayName.lowercase(Locale.ROOT) }
        )
    }

    fun canDelete(file: File, layers: List<LayerModel>, backgroundAssetPath: String): Boolean {
        val target = runCatching { file.canonicalPath }.getOrDefault(file.absolutePath)
        return referenceCounts(layers, backgroundAssetPath)[target].orZero() == 0
    }

    fun deleteUnused(file: File, layers: List<LayerModel>, backgroundAssetPath: String): Boolean {
        require(canDelete(file, layers, backgroundAssetPath)) {
            "This asset is currently used by a layer or the background"
        }
        require(file.isFile) { "Asset file no longer exists" }
        return file.delete()
    }

    /** Rename an asset and return all updated project references as one immutable result. */
    fun rename(
        file: File,
        newDisplayName: String,
        layers: List<LayerModel>,
        backgroundAssetPath: String
    ): RenameResult {
        require(file.isFile) { "Asset file no longer exists" }
        val safeName = newDisplayName.trim().replace(Regex("[^A-Za-z0-9._ -]"), "_")
            .trim('.', ' ')
        require(safeName.isNotBlank()) { "Enter a valid asset name" }
        val extension = file.extension
        val destination = File(file.parentFile, "$safeName.$extension")
        require(destination.canonicalFile != file.canonicalFile) { "Choose a different asset name" }
        require(!destination.exists()) { "An asset with that name already exists" }
        val oldPath = file.canonicalPath
        check(file.renameTo(destination)) { "Unable to rename asset" }
        val newPath = destination.canonicalPath
        val updatedLayers = layers.map { layer ->
            if (layer.assetPath.isNotBlank() && canonicalOrOriginal(layer.assetPath) == oldPath) {
                layer.copy(assetPath = newPath)
            } else layer
        }
        val updatedBackground = if (backgroundAssetPath.isNotBlank() &&
            canonicalOrOriginal(backgroundAssetPath) == oldPath
        ) newPath else backgroundAssetPath
        return RenameResult(destination, updatedLayers, updatedBackground)
    }

    /** Replace an asset's bytes while preserving its identity for every referencing layer/background. */
    fun replace(
        currentFile: File,
        replacementFile: File,
        layers: List<LayerModel>,
        backgroundAssetPath: String
    ): RenameResult {
        require(currentFile.isFile) { "Asset to replace no longer exists" }
        require(replacementFile.isFile) { "Replacement image does not exist" }
        require(currentFile.canonicalFile != replacementFile.canonicalFile) {
            "Choose a different file to replace this asset"
        }
        val format = ImageAssetValidator.detectFormat(replacementFile)
            ?: error("Replacement must be a valid PNG, JPEG, WEBP, or GIF")
        val oldPath = currentFile.canonicalPath
        val directory = currentFile.parentFile ?: error("Asset folder is unavailable")
        require(replacementFile.canonicalFile.parentFile == directory.canonicalFile) {
            "Replacement must be imported into the app asset folder"
        }
        val destination = File(directory, "${currentFile.nameWithoutExtension}.${format.extension}")
        val staging = File(directory, ".replace_${System.nanoTime()}.part")
        val backup = File(directory, ".backup_${System.nanoTime()}.part")
        require(destination.canonicalFile == currentFile.canonicalFile || !destination.exists()) {
            "An asset with the replacement format already exists"
        }
        var backupContainsOriginal = false
        try {
            replacementFile.copyTo(staging, overwrite = false)
            require(ImageAssetValidator.detectFormat(staging) == format) { "Replacement validation failed" }
            if (destination.canonicalFile == currentFile.canonicalFile) {
                check(currentFile.renameTo(backup)) { "Unable to stage the original asset" }
                backupContainsOriginal = true
                if (!staging.renameTo(destination)) {
                    if (backup.renameTo(currentFile)) backupContainsOriginal = false
                    error(
                        if (backupContainsOriginal) {
                            "Unable to install replacement; original asset preserved at ${backup.name}"
                        } else {
                            "Unable to install replacement; original asset was restored"
                        }
                    )
                }
                // If cleanup fails, retain the backup rather than risking loss of the original.
                if (backup.delete()) backupContainsOriginal = false
            } else {
                check(staging.renameTo(destination)) { "Unable to install replacement asset" }
                check(currentFile.delete()) {
                    destination.delete()
                    error("Unable to remove the previous asset")
                }
            }
        } finally {
            staging.delete()
            if (!backupContainsOriginal) backup.delete()
            if (replacementFile.exists()) replacementFile.delete()
        }
        val newPath = destination.canonicalPath
        val updatedLayers = layers.map { layer ->
            if (layer.assetPath.isNotBlank() && canonicalOrOriginal(layer.assetPath) == oldPath) {
                layer.copy(assetPath = newPath, type = if (format.animated) LayerType.GIF else LayerType.IMAGE)
            } else layer
        }
        val updatedBackground = if (backgroundAssetPath.isNotBlank() &&
            canonicalOrOriginal(backgroundAssetPath) == oldPath
        ) newPath else backgroundAssetPath
        return RenameResult(destination, updatedLayers, updatedBackground)
    }

    /** Relink every layer/background reference to a missing asset using a validated imported replacement. */
    fun repairMissing(
        missingFile: File,
        replacementFile: File,
        layers: List<LayerModel>,
        backgroundAssetPath: String
    ): RenameResult {
        require(!missingFile.exists()) { "This asset is no longer missing" }
        require(replacementFile.isFile) { "Replacement image does not exist" }
        val format = ImageAssetValidator.detectFormat(replacementFile)
            ?: error("Replacement must be a valid PNG, JPEG, WEBP, or GIF")
        val directory = replacementFile.parentFile?.canonicalFile
            ?: error("Replacement asset folder is unavailable")
        require(missingFile.parentFile?.canonicalFile == directory) {
            "Replacement must be imported into the app asset folder"
        }
        val oldPath = canonicalOrOriginal(missingFile.path)
        require(referenceCounts(layers, backgroundAssetPath)[oldPath].orZero() > 0) {
            "This missing asset is no longer referenced by the project"
        }
        val newPath = replacementFile.canonicalPath
        val updatedLayers = layers.map { layer ->
            if (layer.assetPath.isNotBlank() && canonicalOrOriginal(layer.assetPath) == oldPath) {
                layer.copy(assetPath = newPath, type = if (format.animated) LayerType.GIF else LayerType.IMAGE)
            } else layer
        }
        val updatedBackground = if (backgroundAssetPath.isNotBlank() &&
            canonicalOrOriginal(backgroundAssetPath) == oldPath
        ) newPath else backgroundAssetPath
        return RenameResult(replacementFile, updatedLayers, updatedBackground)
    }

    private fun referenceCounts(layers: List<LayerModel>, backgroundAssetPath: String): Map<String, Int> {
        val counts = mutableMapOf<String, Int>()
        layers.mapNotNull { it.assetPath.takeIf(String::isNotBlank) }.forEach { path ->
            val key = canonicalOrOriginal(path)
            counts[key] = (counts[key] ?: 0) + 1
        }
        if (backgroundAssetPath.isNotBlank()) {
            val key = canonicalOrOriginal(backgroundAssetPath)
            counts[key] = (counts[key] ?: 0) + 1
        }
        return counts
    }

    private fun canonicalOrOriginal(path: String): String =
        runCatching { File(path).canonicalPath }.getOrDefault(path)

    private fun Int?.orZero(): Int = this ?: 0
}

data class RenameResult(
    val file: File,
    val layers: List<LayerModel>,
    val backgroundAssetPath: String
)
