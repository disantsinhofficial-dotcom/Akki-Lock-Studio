package com.example.wallpaper

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.Executors

data class CalendarEvent(
    val title: String,
    val beginMillis: Long,
    val endMillis: Long,
    val allDay: Boolean
)

object CalendarEventFormatter {
    fun upcoming(events: List<CalendarEvent>, nowMillis: Long, maxEvents: Int): List<CalendarEvent> =
        events.asSequence()
            .filter { it.title.isNotBlank() && it.endMillis >= nowMillis }
            .sortedBy { it.beginMillis }
            .take(maxEvents.coerceIn(1, 20))
            .toList()

    fun line(event: CalendarEvent, locale: Locale = Locale.getDefault(), includeTime: Boolean = true, nowMillis: Long = System.currentTimeMillis()): String {
        val start = Date(event.beginMillis)
        val today = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val eventDay = Calendar.getInstance().apply {
            timeInMillis = event.beginMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val tomorrow = (today.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 1) }
        val date = when {
            eventDay.get(Calendar.YEAR) == today.get(Calendar.YEAR) &&
                eventDay.get(Calendar.DAY_OF_YEAR) == today.get(Calendar.DAY_OF_YEAR) -> "Today"
            eventDay.get(Calendar.YEAR) == tomorrow.get(Calendar.YEAR) &&
                eventDay.get(Calendar.DAY_OF_YEAR) == tomorrow.get(Calendar.DAY_OF_YEAR) -> "Tomorrow"
            else -> SimpleDateFormat("EEE, d MMM", locale).format(start)
        }
        val time = if (!includeTime) "" else if (event.allDay) " · All day" else " · " + SimpleDateFormat("HH:mm", locale).format(start)
        return date + time + "  " + event.title
    }
}

/** Read-only calendar access shared by the editor and live wallpaper. */
object CalendarEventRepository {
    private val executor = Executors.newSingleThreadExecutor()
    private const val CACHE_TTL_MS = 60_000L
    private var cachedAt = 0L
    private var cachedDaysAhead = -1
    private var cachedMaxEvents = -1
    private var cachedEvents: List<CalendarEvent> = emptyList()
    private var lastAsyncRefreshAt = 0L

    @Synchronized
    fun peek(): List<CalendarEvent> = cachedEvents

    fun refreshAsync(context: Context, daysAhead: Int, maxEvents: Int, onComplete: () -> Unit) {
        val now = System.currentTimeMillis()
        synchronized(this) {
            if (now - lastAsyncRefreshAt < CACHE_TTL_MS) return
            lastAsyncRefreshAt = now
        }
        executor.execute {
            try {
                read(context, daysAhead, maxEvents, forceRefresh = true)
            } finally {
                // Always release the wallpaper refresh callback, even if a calendar
                // provider throws unexpectedly.
                runCatching(onComplete)
            }
        }
    }

    fun hasReadPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) ==
            PackageManager.PERMISSION_GRANTED

    @Synchronized
    fun read(context: Context, daysAhead: Int = 30, maxEvents: Int = 5, forceRefresh: Boolean = false): List<CalendarEvent> {
        if (!hasReadPermission(context)) {
            cachedAt = 0L
            cachedDaysAhead = -1
            cachedMaxEvents = -1
            cachedEvents = emptyList()
            return emptyList()
        }
        val days = daysAhead.coerceIn(1, 365)
        val limit = maxEvents.coerceIn(1, 20)
        val now = System.currentTimeMillis()
        if (!forceRefresh && cachedDaysAhead == days && cachedMaxEvents == limit &&
            now - cachedAt < CACHE_TTL_MS
        ) return cachedEvents

        val end = now + days * 24L * 60L * 60L * 1000L
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon()
            .appendPath(now.toString())
            .appendPath(end.toString())
            .build()
        val projection = arrayOf(
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY
        )
        val result = ArrayList<CalendarEvent>()
        try {
            context.contentResolver.query(
                uri, projection, null, null, CalendarContract.Instances.BEGIN + " ASC"
            )?.use { cursor ->
                val titleIndex = cursor.getColumnIndex(CalendarContract.Instances.TITLE)
                val beginIndex = cursor.getColumnIndex(CalendarContract.Instances.BEGIN)
                val endIndex = cursor.getColumnIndex(CalendarContract.Instances.END)
                val allDayIndex = cursor.getColumnIndex(CalendarContract.Instances.ALL_DAY)
                if (titleIndex >= 0 && beginIndex >= 0 && endIndex >= 0 && allDayIndex >= 0) {
                    while (cursor.moveToNext() && result.size < limit) {
                        val title = cursor.getString(titleIndex).orEmpty().trim()
                        val begin = cursor.getLong(beginIndex)
                        val eventEnd = cursor.getLong(endIndex)
                        // Do not let blank or expired provider rows consume the visible limit.
                        if (title.isNotEmpty() && eventEnd >= now) {
                            result += CalendarEvent(
                                title,
                                begin,
                                eventEnd,
                                cursor.getInt(allDayIndex) != 0
                            )
                        }
                    }
                }
            }
        } catch (_: SecurityException) {
            return emptyList()
        } catch (_: IllegalArgumentException) {
            return emptyList()
        } catch (_: RuntimeException) {
            return emptyList()
        }

        val upcoming = CalendarEventFormatter.upcoming(result, now, limit)
        cachedAt = now
        cachedDaysAhead = days
        cachedMaxEvents = limit
        cachedEvents = upcoming
        return upcoming
    }

    @Synchronized
    fun invalidate() {
        cachedAt = 0L
        cachedDaysAhead = -1
        cachedMaxEvents = -1
        cachedEvents = emptyList()
        lastAsyncRefreshAt = 0L
    }
}
