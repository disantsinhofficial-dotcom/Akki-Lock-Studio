package com.example.data

/** Reusable one-tap text effect looks. Presets change effect fields only. */
enum class TextEffectPreset(val title: String) {
    NEON("Neon"),
    SOFT_SHADOW("Soft shadow"),
    OUTLINE_POP("Outline pop"),
    SUNSET_GRADIENT("Sunset"),
    NONE("No effects")
}

object TextEffectPresets {
    fun apply(layer: LayerModel, preset: TextEffectPreset): LayerModel = when (preset) {
        TextEffectPreset.NEON -> layer.copy(
            gradientStart = "", gradientEnd = "",
            textStrokeColor = "", textStrokeWidth = 0f,
            glowColor = "#FF00E5FF", glowRadius = 18f,
            shadowColor = "#FF00B8D4", shadowRadius = 8f,
            shadowDx = 0f, shadowDy = 0f
        )
        TextEffectPreset.SOFT_SHADOW -> layer.copy(
            gradientStart = "", gradientEnd = "",
            textStrokeColor = "", textStrokeWidth = 0f,
            glowColor = "", glowRadius = 0f,
            shadowColor = "#99000000", shadowRadius = 12f,
            shadowDx = 2f, shadowDy = 4f
        )
        TextEffectPreset.OUTLINE_POP -> layer.copy(
            gradientStart = "", gradientEnd = "",
            textStrokeColor = "#FF00BCD4", textStrokeWidth = 3f,
            glowColor = "", glowRadius = 0f,
            shadowColor = "#00000000", shadowRadius = 0f,
            shadowDx = 0f, shadowDy = 0f
        )
        TextEffectPreset.SUNSET_GRADIENT -> layer.copy(
            gradientStart = "#FFFF6B6B", gradientEnd = "#FFFFD166",
            gradientAngle = 30f,
            textStrokeColor = "", textStrokeWidth = 0f,
            glowColor = "", glowRadius = 0f,
            shadowColor = "#00000000", shadowRadius = 0f,
            shadowDx = 0f, shadowDy = 0f
        )
        TextEffectPreset.NONE -> layer.copy(
            gradientStart = "", gradientEnd = "",
            textStrokeColor = "", textStrokeWidth = 0f,
            glowColor = "", glowRadius = 0f,
            shadowColor = "#00000000", shadowRadius = 0f,
            shadowDx = 0f, shadowDy = 0f
        )
    }
}
