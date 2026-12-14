package com.example.data

import org.json.JSONArray
import org.json.JSONObject

/** A reusable snapshot of typography effects, independent of a particular layer. */
data class SavedTextEffectPreset(
    val name: String,
    val gradientStart: String,
    val gradientEnd: String,
    val gradientAngle: Float,
    val textStrokeColor: String,
    val textStrokeWidth: Float,
    val glowColor: String,
    val glowRadius: Float,
    val shadowColor: String,
    val shadowRadius: Float,
    val shadowDx: Float,
    val shadowDy: Float
) {
    fun renamed(newName: String): SavedTextEffectPreset =
        copy(name = newName.trim().also { require(it.isNotEmpty()) })

    fun duplicate(newName: String): SavedTextEffectPreset = renamed(newName)

    fun applyTo(layer: LayerModel): LayerModel = layer.copy(
        gradientStart = gradientStart,
        gradientEnd = gradientEnd,
        gradientAngle = gradientAngle,
        textStrokeColor = textStrokeColor,
        textStrokeWidth = textStrokeWidth,
        glowColor = glowColor,
        glowRadius = glowRadius,
        shadowColor = shadowColor,
        shadowRadius = shadowRadius,
        shadowDx = shadowDx,
        shadowDy = shadowDy
    )

    companion object {
        fun capture(name: String, layer: LayerModel): SavedTextEffectPreset {
            val cleanName = name.trim()
            require(cleanName.isNotEmpty()) { "Preset name cannot be empty" }
            return SavedTextEffectPreset(
                cleanName, layer.gradientStart, layer.gradientEnd, layer.gradientAngle,
                layer.textStrokeColor, layer.textStrokeWidth, layer.glowColor, layer.glowRadius,
                layer.shadowColor, layer.shadowRadius, layer.shadowDx, layer.shadowDy
            )
        }
    }
}

/** JSON codec for storing user-created presets in app-private preferences. */
object SavedTextEffectPresetCodec {
    fun encode(presets: List<SavedTextEffectPreset>): String = JSONArray().apply {
        presets.forEach { preset ->
            put(JSONObject().apply {
                put("name", preset.name)
                put("gradientStart", preset.gradientStart)
                put("gradientEnd", preset.gradientEnd)
                put("gradientAngle", preset.gradientAngle.toDouble())
                put("textStrokeColor", preset.textStrokeColor)
                put("textStrokeWidth", preset.textStrokeWidth.toDouble())
                put("glowColor", preset.glowColor)
                put("glowRadius", preset.glowRadius.toDouble())
                put("shadowColor", preset.shadowColor)
                put("shadowRadius", preset.shadowRadius.toDouble())
                put("shadowDx", preset.shadowDx.toDouble())
                put("shadowDy", preset.shadowDy.toDouble())
            })
        }
    }.toString()

    fun decode(json: String): List<SavedTextEffectPreset> = runCatching {
        val array = JSONArray(json)
        (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            val name = item.optString("name").trim()
            if (name.isEmpty()) return@mapNotNull null
            SavedTextEffectPreset(
                name = name,
                gradientStart = item.optString("gradientStart"),
                gradientEnd = item.optString("gradientEnd"),
                gradientAngle = item.optDouble("gradientAngle", 45.0).toFloat(),
                textStrokeColor = item.optString("textStrokeColor"),
                textStrokeWidth = item.optDouble("textStrokeWidth", 0.0).toFloat(),
                glowColor = item.optString("glowColor"),
                glowRadius = item.optDouble("glowRadius", 0.0).toFloat(),
                shadowColor = item.optString("shadowColor", "#00000000"),
                shadowRadius = item.optDouble("shadowRadius", 0.0).toFloat(),
                shadowDx = item.optDouble("shadowDx", 0.0).toFloat(),
                shadowDy = item.optDouble("shadowDy", 0.0).toFloat()
            )
        }
    }.getOrDefault(emptyList())
}
