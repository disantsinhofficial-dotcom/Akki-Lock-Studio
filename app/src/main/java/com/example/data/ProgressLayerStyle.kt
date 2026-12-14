package com.example.data

import java.util.Locale

/** Shared, bounded progress calculations and display formatting for editor and wallpaper. */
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

    /**
     * Formats either a percentage or the bounded source value. Prefix/suffix are applied
     * identically by the editor preview and the live wallpaper renderer.
     */
    fun displayLabel(
        value: Float,
        maximum: Float,
        mode: String = "PERCENT",
        prefix: String = "",
        suffix: String = "",
        precision: Int = 0
    ): String {
        val safeMaximum = maximum.takeIf { it.isFinite() && it > 0f } ?: 1f
        val safeValue = boundedValue(value, safeMaximum)
        val body = if (mode.equals("VALUE", ignoreCase = true)) {
            String.format(Locale.ROOT, "%.${precision.coerceIn(0, 3)}f", safeValue)
        } else {
            percentageLabel(safeValue, safeMaximum)
        }
        return prefix + body + suffix
    }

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
