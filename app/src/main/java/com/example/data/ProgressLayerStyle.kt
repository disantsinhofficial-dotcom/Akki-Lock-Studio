package com.example.data

/** Shared, bounded progress calculations for editor previews and wallpaper rendering. */
object ProgressLayerStyle {
    fun fraction(value: Float, maximum: Float): Float {
        if (!maximum.isFinite() || maximum <= 0f) return 0f
        val safeValue = value.takeIf { it.isFinite() } ?: 0f
        return (safeValue / maximum).coerceIn(0f, 1f)
    }

    fun boundedValue(value: Float, maximum: Float): Float =
        fraction(value, maximum) * (maximum.takeIf { it.isFinite() && it > 0f } ?: 1f)

    fun percentageLabel(value: Float, maximum: Float): String =
        "${(fraction(value, maximum) * 100f).toInt()}%"
}
