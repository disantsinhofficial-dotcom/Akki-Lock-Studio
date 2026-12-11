package com.example.wallpaper

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

data class WeatherSnapshot(
    val temperature: Double,
    val apparentTemperature: Double,
    val humidity: Int,
    val windSpeed: Double,
    val weatherCode: Int,
    val isDay: Boolean
) {
    val condition: String get() = conditionFor(weatherCode)
    val summary: String get() = summaryFor("C")
    val details: String get() = detailsFor("C", "KMH")

    fun summaryFor(temperatureUnit: String): String {
        val value = displayTemperature(temperature, temperatureUnit)
        val symbol = if (temperatureUnit.equals("F", ignoreCase = true)) "°F" else "°C"
        return String.format(Locale.getDefault(), "%.0f%s  %s", value, symbol, condition)
    }

    fun detailsFor(temperatureUnit: String, windUnit: String): String {
        val feelsLike = displayTemperature(apparentTemperature, temperatureUnit)
        val useMph = windUnit.equals("MPH", ignoreCase = true)
        val speed = if (useMph) windSpeed * 0.621371 else windSpeed
        val speedUnit = if (useMph) "mph" else "km/h"
        return String.format(Locale.getDefault(), "Feels %.0f°  ·  Humidity %d%%  ·  Wind %.0f %s", feelsLike, humidity, speed, speedUnit)
    }

    private fun displayTemperature(celsius: Double, unit: String): Double =
        if (unit.equals("F", ignoreCase = true)) celsius * 9.0 / 5.0 + 32.0 else celsius

    companion object {
        fun conditionFor(code: Int): String = when (code) {
            0 -> "Clear"
            1 -> "Mostly clear"
            2 -> "Partly cloudy"
            3 -> "Overcast"
            45, 48 -> "Fog"
            51, 53, 55 -> "Drizzle"
            56, 57 -> "Freezing drizzle"
            61, 63, 65 -> "Rain"
            66, 67 -> "Freezing rain"
            71, 73, 75, 77 -> "Snow"
            80, 81, 82 -> "Rain showers"
            85, 86 -> "Snow showers"
            95 -> "Thunderstorm"
            96, 99 -> "Thunderstorm with hail"
            else -> "Weather unavailable"
        }
    }
}

/** Open-Meteo current conditions cached locally; wallpaper rendering never performs network I/O. */
object WeatherDataRepository {
    private const val PREFS = "akki_weather_cache"
    private const val REFRESH_INTERVAL_MS = 30L * 60L * 1000L
    private const val RETRY_INTERVAL_MS = 5L * 60L * 1000L
    private val inFlight = mutableSetOf<String>()

    private fun key(latitude: Float, longitude: Float): String =
        String.format(Locale.US, "%.3f_%.3f", latitude, longitude)
            .replace("-", "m").replace(".", "p")

    fun read(context: Context, latitude: Float, longitude: Float): WeatherSnapshot? {
        if (latitude !in -90f..90f || longitude !in -180f..180f ||
            (latitude == 0f && longitude == 0f)
        ) return null
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val prefix = key(latitude, longitude)
        if (!prefs.contains("${prefix}_temperature")) return null
        return WeatherSnapshot(
            temperature = prefs.getFloat("${prefix}_temperature", Float.NaN).toDouble(),
            apparentTemperature = prefs.getFloat("${prefix}_apparent", Float.NaN).toDouble(),
            humidity = prefs.getInt("${prefix}_humidity", 0),
            windSpeed = prefs.getFloat("${prefix}_wind", 0f).toDouble(),
            weatherCode = prefs.getInt("${prefix}_code", -1),
            isDay = prefs.getBoolean("${prefix}_day", true)
        ).takeIf { it.temperature.isFinite() && it.apparentTemperature.isFinite() }
    }

    fun refresh(context: Context, latitude: Float, longitude: Float, onUpdated: () -> Unit = {}) {
        if (latitude !in -90f..90f || longitude !in -180f..180f ||
            (latitude == 0f && longitude == 0f)
        ) return
        val appContext = context.applicationContext
        val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val prefix = key(latitude, longitude)
        val now = System.currentTimeMillis()
        val lastAttempt = prefs.getLong("${prefix}_attempt", 0L)
        val lastUpdated = prefs.getLong("${prefix}_updated", 0L)
        if (now - lastAttempt < RETRY_INTERVAL_MS) return
        if (prefs.contains("${prefix}_temperature") && now - lastUpdated < REFRESH_INTERVAL_MS) return
        synchronized(inFlight) {
            if (!inFlight.add(prefix)) return
        }
        Thread {
            var connection: HttpURLConnection? = null
            try {
                prefs.edit().putLong("${prefix}_attempt", now).apply()
                val endpoint = "https://api.open-meteo.com/v1/forecast?latitude=$latitude&longitude=$longitude&current=temperature_2m,relative_humidity_2m,apparent_temperature,is_day,weather_code,wind_speed_10m&timezone=auto"
                connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 10000
                    readTimeout = 10000
                    requestMethod = "GET"
                }
                check(connection.responseCode in 200..299) { "Weather service returned HTTP ${connection.responseCode}" }
                val payload = connection.inputStream.bufferedReader().use { it.readText() }
                val current = JSONObject(payload).getJSONObject("current")
                val editor = prefs.edit()
                    .putFloat("${prefix}_temperature", current.getDouble("temperature_2m").toFloat())
                    .putFloat("${prefix}_apparent", current.getDouble("apparent_temperature").toFloat())
                    .putInt("${prefix}_humidity", current.getInt("relative_humidity_2m"))
                    .putFloat("${prefix}_wind", current.getDouble("wind_speed_10m").toFloat())
                    .putInt("${prefix}_code", current.getInt("weather_code"))
                    .putBoolean("${prefix}_day", current.getInt("is_day") == 1)
                    .putLong("${prefix}_updated", System.currentTimeMillis())
                editor.apply()
                onUpdated()
            } catch (_: Exception) {
                // Keep the last known good snapshot; retry after a short backoff.
            } finally {
                connection?.disconnect()
                synchronized(inFlight) { inFlight.remove(prefix) }
            }
        }.start()
    }
}
