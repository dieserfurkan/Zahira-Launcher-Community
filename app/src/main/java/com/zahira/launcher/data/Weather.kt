package com.zahira.launcher.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlin.math.abs

data class WeatherReport(
    val temperature: Double,
    val code: Int,
    val isDay: Boolean,
    val min: Double,
    val max: Double,
    val fetchedAt: Long,
    val location: WeatherLocation,
) {
    fun belongsTo(other: WeatherLocation): Boolean =
        location.name == other.name &&
            abs(location.latitude - other.latitude) < 0.0001 &&
            abs(location.longitude - other.longitude) < 0.0001

    fun toJson(): String = JSONObject()
        .put("t", temperature)
        .put("c", code)
        .put("d", isDay)
        .put("min", min)
        .put("max", max)
        .put("at", fetchedAt)
        .put("name", location.name)
        .put("lat", location.latitude)
        .put("lon", location.longitude)
        .toString()

    companion object {
        fun fromJson(raw: String): WeatherReport? = try {
            val o = JSONObject(raw)
            WeatherReport(
                temperature = o.getDouble("t"),
                code = o.getInt("c"),
                isDay = o.getBoolean("d"),
                min = o.getDouble("min"),
                max = o.getDouble("max"),
                fetchedAt = o.getLong("at"),
                location = WeatherLocation(o.getString("name"), o.getDouble("lat"), o.getDouble("lon")),
            )
        } catch (e: JSONException) {
            null
        }
    }
}

data class CitySearchResult(val location: WeatherLocation, val detail: String)

data class WeatherDescription(val symbol: String, val text: String)

fun describeWeather(code: Int, isDay: Boolean): WeatherDescription = when (code) {
    0 -> WeatherDescription(if (isDay) "☀️" else "🌙", "Klar")
    1 -> WeatherDescription(if (isDay) "🌤️" else "🌙", "Überwiegend klar")
    2 -> WeatherDescription("⛅", "Teilweise bewölkt")
    3 -> WeatherDescription("☁️", "Bedeckt")
    45, 48 -> WeatherDescription("🌫️", "Nebel")
    51, 53, 55 -> WeatherDescription("🌦️", "Nieselregen")
    56, 57 -> WeatherDescription("🌧️", "Gefrierender Nieselregen")
    61 -> WeatherDescription("🌧️", "Leichter Regen")
    63 -> WeatherDescription("🌧️", "Regen")
    65 -> WeatherDescription("🌧️", "Starker Regen")
    66, 67 -> WeatherDescription("🌧️", "Gefrierender Regen")
    71 -> WeatherDescription("🌨️", "Leichter Schneefall")
    73 -> WeatherDescription("🌨️", "Schneefall")
    75 -> WeatherDescription("❄️", "Starker Schneefall")
    77 -> WeatherDescription("🌨️", "Schneegriesel")
    80, 81 -> WeatherDescription("🌦️", "Regenschauer")
    82 -> WeatherDescription("⛈️", "Heftige Regenschauer")
    85, 86 -> WeatherDescription("🌨️", "Schneeschauer")
    95 -> WeatherDescription("⛈️", "Gewitter")
    96, 99 -> WeatherDescription("⛈️", "Gewitter mit Hagel")
    else -> WeatherDescription("🌡️", "Wetter")
}

/** Open-Meteo: kostenlos, ohne API-Schlüssel. */
class WeatherRepository {

    suspend fun searchCity(query: String): List<CitySearchResult> = withContext(Dispatchers.IO) {
        val url = "https://geocoding-api.open-meteo.com/v1/search?name=" +
            URLEncoder.encode(query.trim(), "UTF-8") + "&count=8&language=de&format=json"
        val results = JSONObject(httpGet(url)).optJSONArray("results") ?: return@withContext emptyList()
        (0 until results.length()).map { i ->
            val o = results.getJSONObject(i)
            val detail = listOf(o.optString("admin1"), o.optString("country"))
                .filter { it.isNotBlank() }
                .joinToString(", ")
            CitySearchResult(
                location = WeatherLocation(o.getString("name"), o.getDouble("latitude"), o.getDouble("longitude")),
                detail = detail,
            )
        }
    }

    suspend fun fetch(location: WeatherLocation): WeatherReport = withContext(Dispatchers.IO) {
        val url = String.format(
            Locale.US,
            "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f" +
                "&current=temperature_2m,weather_code,is_day" +
                "&daily=temperature_2m_max,temperature_2m_min&timezone=auto&forecast_days=1",
            location.latitude,
            location.longitude,
        )
        val root = JSONObject(httpGet(url))
        val current = root.getJSONObject("current")
        val daily = root.getJSONObject("daily")
        WeatherReport(
            temperature = current.getDouble("temperature_2m"),
            code = current.getInt("weather_code"),
            isDay = current.getInt("is_day") == 1,
            min = daily.getJSONArray("temperature_2m_min").getDouble(0),
            max = daily.getJSONArray("temperature_2m_max").getDouble(0),
            fetchedAt = System.currentTimeMillis(),
            location = location,
        )
    }

    private fun httpGet(url: String): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.setRequestProperty("User-Agent", "ZahiraLauncher/1.0 (Fire TV)")
            val status = connection.responseCode
            if (status !in 200..299) throw IOException("HTTP $status")
            return connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    private companion object {
        const val TIMEOUT_MS = 10_000
    }
}
