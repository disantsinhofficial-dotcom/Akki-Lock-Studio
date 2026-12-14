package com.example.data

/**
 * Merges imported text-effect presets without replacing user-owned presets.
 * Names are compared case-insensitively after trimming whitespace.
 */
fun mergeTextEffectPresets(
    existing: List<SavedTextEffectPreset>,
    imported: List<SavedTextEffectPreset>
): List<SavedTextEffectPreset> {
    val seenNames = existing.mapTo(mutableSetOf()) { it.name.trim().lowercase() }
    val merged = existing.toMutableList()
    imported.forEach { preset ->
        val cleanName = preset.name.trim()
        if (cleanName.isNotEmpty() && seenNames.add(cleanName.lowercase())) {
            merged += preset.copy(name = cleanName)
        }
    }
    return merged
}
