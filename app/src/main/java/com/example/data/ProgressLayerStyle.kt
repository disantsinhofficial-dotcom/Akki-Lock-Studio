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

    fun resolveValue(
        source: String,
        manualValue: Float,
        batteryLevel: Int?,
        maximum: Float,
        storageUsage: Int? = null,
        memoryUsage: Int? = null
    ): Float {
        val raw = when (source.uppercase()) {
            "BATTERY" -> batteryLevel?.coerceIn(0, 100)?.toFloat() ?: manualValue
            "STORAGE" -> storageUsage?.coerceIn(0, 100)?.toFloat() ?: manualValue
            "MEMORY" -> memoryUsage?.coerceIn(0, 100)?.toFloat() ?: manualValue
            else -> manualValue
        }
        return boundedValue(raw, maximum)
    }
}
