package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class SeriesValueFormatterTest {
    @Test fun dateAndTimeSourcesUseTheirSelectedFormats() {
        val timestamp = 0L
        assertEquals("01 Jan 1970", SeriesValueFormatter.format("DATE", "dd MMM yyyy", timestamp, locale = Locale.US))
        assertEquals("00:00", SeriesValueFormatter.format("TIME", "HH:mm", timestamp, locale = Locale.US))
    }

    @Test fun batterySourceClampsPercentageAndHandlesUnavailableReading() {
        assertEquals("100%", SeriesValueFormatter.format("BATTERY", "", 0L, 145))
        assertEquals("0%", SeriesValueFormatter.format("BATTERY", "", 0L, -12))
        assertEquals("--%", SeriesValueFormatter.format("BATTERY", "", 0L, null))
    }

    @Test fun invalidDatePatternFallsBackAndSourceIsCaseInsensitive() {
        assertEquals("01 Jan 1970", SeriesValueFormatter.format("date", "yyyy-MM-dd '", 0L, locale = Locale.US))
        assertEquals("12:00 AM", SeriesValueFormatter.format("time", "hh:mm a", 0L, locale = Locale.US))
    }

    @Test fun knownSourcesAndFormatsAreAvailableForEditor() {
        assertEquals(listOf("DATE", "TIME", "BATTERY"), SeriesValueFormatter.sources)
        assertEquals("HH:mm", SeriesValueFormatter.timeFormats.first())
        assertEquals("dd MMM yyyy", SeriesValueFormatter.dateFormats.first())
    }
}
