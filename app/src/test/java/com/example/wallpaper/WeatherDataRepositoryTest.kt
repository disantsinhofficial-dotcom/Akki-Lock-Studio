package com.example.wallpaper

import org.junit.Assert.assertEquals
import org.junit.Test

class WeatherDataRepositoryTest {
    @Test
    fun weatherCodesMapToReadableConditions() {
        assertEquals("Clear", WeatherSnapshot.conditionFor(0))
        assertEquals("Partly cloudy", WeatherSnapshot.conditionFor(2))
        assertEquals("Overcast", WeatherSnapshot.conditionFor(3))
        assertEquals("Fog", WeatherSnapshot.conditionFor(45))
        assertEquals("Drizzle", WeatherSnapshot.conditionFor(53))
        assertEquals("Rain", WeatherSnapshot.conditionFor(63))
        assertEquals("Snow", WeatherSnapshot.conditionFor(75))
        assertEquals("Thunderstorm", WeatherSnapshot.conditionFor(95))
        assertEquals("Weather unavailable", WeatherSnapshot.conditionFor(-1))
    }
}
