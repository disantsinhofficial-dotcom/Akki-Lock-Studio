package com.example.data

import java.io.File

/** Results from scanning custom-font references in a project. */
data class MissingProjectFont(
    val fontKey: String,
    val fontName: String,
    val layerIds: List<String>,
    val assetPath: String
)

data class FontCompatibilityReport(
    val missingFonts: List<MissingProjectFont>,
    val invalidFonts: List<MissingProjectFont>
) {
    val isCompatible: Boolean get() = missingFonts.isEmpty() && invalidFonts.isEmpty()
}

/**
 * Shared font compatibility workflow for editor, project import and export.
 * A font is considered compatible only when its referenced file passes the
 * same TTF/OTF signature and size validation used by the font library.
 */
object FontCompatibilityManager {
    fun scan(layers: List<LayerModel>): FontCompatibilityReport {
        val custom = layers.filter { it.fontAssetPath.isNotBlank() }
            .groupBy { it.fontAssetId.ifBlank { it.fontAssetPath } }
        val missing = mutableListOf<MissingProjectFont>()
        val invalid = mutableListOf<MissingProjectFont>()
        custom.forEach { (key, uses) ->
            val first = uses.first()
            val file = File(first.fontAssetPath)
            val item = MissingProjectFont(
                fontKey = key,
                fontName = first.fontName.ifBlank { file.nameWithoutExtension },
                layerIds = uses.map { it.id },
                assetPath = first.fontAssetPath
            )
            when {
                !file.exists() || !file.isFile -> missing += item
                !FontAssetValidator.isValid(file) -> invalid += item
            }
        }
        return FontCompatibilityReport(missing, invalid)
    }

    /** Returns the layer list with every occurrence of a font key mapped to a verified fallback. */
    fun replaceMissingFont(
        layers: List<LayerModel>,
        fontKey: String,
        replacement: File
    ): List<LayerModel> {
        require(FontAssetValidator.isValid(replacement)) { "Replacement must be a valid TTF or OTF font" }
        val affected = layers.filter { it.fontAssetPath.isNotBlank() &&
            (it.fontAssetId.ifBlank { it.fontAssetPath }) == fontKey }
        require(affected.isNotEmpty()) { "No project layers use this font" }
        return layers.map { layer ->
            if (layer !in affected) layer else layer.copy(
                originalFontName = layer.originalFontName.ifBlank { layer.fontName },
                originalFontAssetId = layer.originalFontAssetId.ifBlank { layer.fontAssetId },
                originalFontAssetPath = layer.originalFontAssetPath.ifBlank { layer.fontAssetPath },
                fontName = replacement.nameWithoutExtension,
                fontAssetId = replacement.nameWithoutExtension,
                fontAssetPath = replacement.absolutePath
            )
        }
    }

    /** Maps multiple font keys in one pass; every key must reference at least one project layer. */
    fun mapFonts(layers: List<LayerModel>, mapping: Map<String, File>): List<LayerModel> {
        val usedKeys = layers.filter { it.fontAssetPath.isNotBlank() }
            .map { it.fontAssetId.ifBlank { it.fontAssetPath } }.toSet()
        mapping.keys.forEach { key ->
            require(key in usedKeys) { "No project layers use font key: $key" }
        }
        mapping.forEach { (_, file) ->
            require(FontAssetValidator.isValid(file)) { "Every mapped font must be a valid TTF or OTF font" }
        }
        return mapping.entries.fold(layers) { current, (key, file) ->
            replaceMissingFont(current, key, file)
        }
    }

    /** Restores the exact prior font reference after a temporary replacement. */
    fun restoreOriginalFont(layers: List<LayerModel>, layerId: String): List<LayerModel> =
        layers.map { layer ->
            if (layer.id != layerId || layer.originalFontAssetPath.isBlank()) layer
            else layer.copy(
                fontName = layer.originalFontName,
                fontAssetId = layer.originalFontAssetId,
                fontAssetPath = layer.originalFontAssetPath,
                originalFontName = "",
                originalFontAssetId = "",
                originalFontAssetPath = ""
            )
        }

    /** Import/export preflight. The caller decides whether to block or show a repair UI. */
    fun checkImportCompatibility(layers: List<LayerModel>): FontCompatibilityReport = scan(layers)
    fun checkExportCompatibility(layers: List<LayerModel>): FontCompatibilityReport = scan(layers)
}
