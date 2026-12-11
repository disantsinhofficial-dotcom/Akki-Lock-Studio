package com.example.wallpaper

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.Locale

class CalendarEventRepositoryTest {
    @Test
    fun upcomingEventsAreSortedFilteredAndLimited() {
        val now = 1_000_000L
        val events = listOf(
            CalendarEvent("Later", now + 30_000L, now + 60_000L, false),
            CalendarEvent("Expired", now - 60_000L, now - 1L, false),
            CalendarEvent("Soon", now + 10_000L, now + 20_000L, false),
            CalendarEvent(" ", now + 5_000L, now + 9_000L, false)
        )
        val result = CalendarEventFormatter.upcoming(events, now, 1)
        assertEquals(1, result.size)
        assertEquals("Soon", result.single().title)
    }

    @Test
    fun allDayEventUsesAllDayLabelAndIncludesTitle() {
        val calendar = Calendar.getInstance().apply {
            set(2026, Calendar.JANUARY, 2, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val event = CalendarEvent("Birthday", calendar.timeInMillis, calendar.timeInMillis + 86_400_000L, true)
        val line = CalendarEventFormatter.line(event, Locale.US)
        assertTrue(line.contains("All day"))
        assertTrue(line.contains("Birthday"))
    }

    @Test
    fun timedEventShowsStartTimeAndTitle() {
        val calendar = Calendar.getInstance().apply {
            set(2026, Calendar.JANUARY, 2, 14, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val event = CalendarEvent("Meeting", calendar.timeInMillis, calendar.timeInMillis + 3_600_000L, false)
        val line = CalendarEventFormatter.line(event, Locale.US)
        assertTrue(line.contains("14:30"))
        assertTrue(line.contains("Meeting"))
    }
}
