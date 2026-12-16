package com.example.data

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Shared, defensive value formatter for the KLCK-style Series layer. */
object SeriesValueFormatter {
    val sources = listOf("DATE", "TIME", "BATTERY")
    val dateFormats = listOf("dd MMM yyyy", "d MMM", "EEEE, d MMM")
    val timeFormats = listOf("HH:mm", "hh:mm a", "HH:mm:ss")

    fun format(
        source: String,
        pattern: String,
        timestampMillis: Long,
        batteryPercentage: Int? = null,
        locale: Locale = Locale.getDefault()
    ): String = when (source.uppercase(Locale.ROOT)) {
        "BATTERY" -> batteryPercentage?.coerceIn(0, 100)?.let { "$it%" } ?: "--%"
        "TIME" -> formatDate(pattern, timeFormats.first(), timestampMillis, locale)
        else -> formatDate(pattern, dateFormats.first(), timestampMillis, locale)
    }

    private fun formatDate(pattern: String, fallback: String, timestampMillis: Long, locale: Locale): String {
        val safePattern = pattern.takeIf { it.isNotBlank() && it.length <= 64 } ?: fallback
        return runCatching { SimpleDateFormat(safePattern, locale).format(Date(timestampMillis)) }
            .getOrElse { SimpleDateFormat(fallback, locale).format(Date(timestampMillis)) }
    }
}
