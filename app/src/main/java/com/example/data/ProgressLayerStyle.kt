package com.example.data

/** Shared, bounded progress calculations for editor previews and wallpaper rendering. */
object ProgressLayerStyle {
    fun fraction(value: Float, maximum: Float): Float {
        val safeMaximum = maximum.takeIf { it.isFinite() && it > 0f } ?: 1f
        val safeValue = value.takeIf { it.isFinite() } ?: 0f
        return (safeValue / safeMaximum).coerceIn(0f, 1f)
    }

    fun boundedValue(value: Float, maximum: Float): Float =
        fraction(value, maximum) * (maximum.takeIf { it.isFinite() && it > 0f } ?: 1f)

    fun percentageLabel(value: Float, maximum: Float): String =
        "${(fraction(value, maximum) * 100f).toInt()}%"
}
