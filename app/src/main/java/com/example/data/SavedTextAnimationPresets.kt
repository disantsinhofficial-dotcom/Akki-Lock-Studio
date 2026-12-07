package com.example.data

import org.json.JSONArray
import org.json.JSONObject

/** Reusable entrance-animation settings; applying a preset never changes layer content or identity. */
data class SavedTextAnimationPreset(
    val name: String,
    val mode: String,
    val style: String,
    val direction: String,
    val staggerMs: Long,
    val durationMs: Long,
    val startDelayMs: Long
) {
    fun applyTo(layer: LayerModel): LayerModel = layer.copy(
        textAnimationMode = mode,
        textAnimationStyle = style,
        textAnimationDirection = direction,
        textAnimationStaggerMs = staggerMs,
        animationDuration = durationMs,
        animationDelay = startDelayMs
    )

    fun renamed(newName: String): SavedTextAnimationPreset {
        val clean = newName.trim()
        require(clean.isNotEmpty()) { "Preset name cannot be empty" }
        return copy(name = clean)
    }

    fun duplicate(newName: String): SavedTextAnimationPreset = renamed(newName)

    companion object {
        fun capture(name: String, layer: LayerModel): SavedTextAnimationPreset {
            val clean = name.trim()
            require(clean.isNotEmpty()) { "Preset name cannot be empty" }
            return SavedTextAnimationPreset(
                clean,
                layer.textAnimationMode,
                layer.textAnimationStyle,
                layer.textAnimationDirection,
                layer.textAnimationStaggerMs.coerceIn(0L, 2_000L),
                layer.animationDuration.coerceIn(1L, 60_000L),
                layer.animationDelay.coerceIn(0L, 60_000L)
            )
        }

        /** Built-in starting points are immutable templates and are not mixed with user presets. */
        val builtIns = listOf(
            SavedTextAnimationPreset("Cinematic", "WORD", "FADE", "UP", 90L, 1800L, 0L),
            SavedTextAnimationPreset("Smooth Fade", "CHARACTER", "FADE", "UP", 25L, 1200L, 0L),
            SavedTextAnimationPreset("Bounce", "CHARACTER", "BOUNCE", "UP", 45L, 1500L, 0L),
            SavedTextAnimationPreset("Typewriter", "TYPEWRITER", "FADE", "RIGHT", 20L, 2200L, 0L),
            SavedTextAnimationPreset("Slide", "WORD", "SLIDE", "LEFT", 70L, 1400L, 0L)
        )
    }
}

/** JSON persistence for the user's private animation preset library. */
object SavedTextAnimationPresetCodec {
    fun encode(presets: List<SavedTextAnimationPreset>): String = JSONArray().apply {
        presets.forEach { preset ->
            put(JSONObject().apply {
                put("name", preset.name)
                put("mode", preset.mode)
                put("style", preset.style)
                put("direction", preset.direction)
                put("staggerMs", preset.staggerMs)
                put("durationMs", preset.durationMs)
                put("startDelayMs", preset.startDelayMs)
            })
        }
    }.toString()

    fun decode(json: String): List<SavedTextAnimationPreset> = runCatching {
        val array = JSONArray(json)
        (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            val name = item.optString("name").trim()
            if (name.isEmpty()) return@mapNotNull null
            val mode = item.optString("mode", "NONE").uppercase()
            val style = item.optString("style", "FADE").uppercase()
            val direction = item.optString("direction", "UP").uppercase()
            if (mode !in setOf("NONE", "CHARACTER", "WORD", "TYPEWRITER", "STAGGER")) return@mapNotNull null
            if (style !in setOf("FADE", "BOUNCE", "SLIDE")) return@mapNotNull null
            if (direction !in setOf("UP", "DOWN", "LEFT", "RIGHT")) return@mapNotNull null
            SavedTextAnimationPreset(
                name, mode, style, direction,
                item.optLong("staggerMs", 35L).coerceIn(0L, 2_000L),
                item.optLong("durationMs", 2_000L).coerceIn(1L, 60_000L),
                item.optLong("startDelayMs", 0L).coerceIn(0L, 60_000L)
            )
        }
    }.getOrDefault(emptyList())
}
