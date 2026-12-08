package com.example.data

import java.io.File
import java.util.Locale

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

enum class AssetLibraryFilter { ALL, IMAGES, GIFS, INVALID }

/**
 * Inventory and safe file operations for the editor's shared project_assets directory.
 * References are compared using canonical paths so aliases cannot bypass delete protection.
 */
object AssetLibraryRepository {
    fun list(
        directory: File,
        layers: List<LayerModel>,
        backgroundAssetPath: String,
        query: String = "",
        filter: AssetLibraryFilter = AssetLibraryFilter.ALL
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
        }.sortedWith(compareBy<LibraryAsset> { !it.isMissing }.thenBy { it.displayName.lowercase(Locale.ROOT) })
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
