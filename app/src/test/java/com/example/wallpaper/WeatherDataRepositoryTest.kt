package com.example.wallpaper

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WeatherDataRepositoryTest {
    @Test
    fun weatherDetailsIncludeWindSpeed() {
        val snapshot = WeatherSnapshot(temperature = 24.0, apparentTemperature = 26.0, humidity = 60, windSpeed = 12.0, weatherCode = 2, isDay = true)
        assertTrue(snapshot.details.contains("Wind 12 km/h"))
    }

    @Test
    fun weatherUnitsConvertTemperatureAndWindForDisplay() {
        val snapshot = WeatherSnapshot(temperature = 0.0, apparentTemperature = 10.0, humidity = 60, windSpeed = 10.0, weatherCode = 0, isDay = true)
        assertTrue(snapshot.summaryFor("F").contains("32°F"))
        assertTrue(snapshot.detailsFor("F", "MPH").contains("Feels 50°"))
        assertTrue(snapshot.detailsFor("C", "MPH").contains("Wind 6 mph"))
        assertTrue(snapshot.summaryFor("C").contains("0°C"))
    }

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
