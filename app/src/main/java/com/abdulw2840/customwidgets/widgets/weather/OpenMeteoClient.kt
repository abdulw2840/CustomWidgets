package com.abdulw2840.customwidgets.widgets.weather

import com.abdulw2840.customwidgets.R
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** Open-Meteo geocoding + forecast client matching Lawnchair-Root's WeatherProvider. */
object OpenMeteoClient {

    data class WeatherResult(
        val tempText: String,
        val descText: String,
        val code: Int,
        val isDay: Boolean,
    )

    suspend fun fetchWeather(city: String, useFahrenheit: Boolean): WeatherResult? =
        withContext(Dispatchers.IO) {
            runCatching {
                val encoded = URLEncoder.encode(city.trim(), "UTF-8")
                val geoJson = httpGet(
                    "https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=1&language=en&format=json",
                )
                val results = JSONObject(geoJson).optJSONArray("results") ?: return@withContext null
                if (results.length() == 0) return@withContext null

                val first = results.getJSONObject(0)
                val lat = first.getDouble("latitude")
                val lon = first.getDouble("longitude")
                val resolvedName = first.optString("name", city.trim())

                val unitParam = if (useFahrenheit) "&temperature_unit=fahrenheit" else ""
                val weatherJson = httpGet(
                    "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,weather_code,is_day$unitParam&timezone=auto",
                )
                val current = JSONObject(weatherJson).getJSONObject("current")
                val temp = current.getDouble("temperature_2m").roundToInt()
                val code = current.optInt("weather_code", 0)
                val isDay = current.optInt("is_day", 1) == 1
                val unitSymbol = if (useFahrenheit) "°F" else "°C"

                WeatherResult(
                    tempText = "$temp$unitSymbol",
                    descText = "$resolvedName • ${wmoToLabel(code)}",
                    code = code,
                    isDay = isDay,
                )
            }.getOrNull()
        }

    private fun httpGet(urlStr: String): String {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8000
            readTimeout = 8000
            requestMethod = "GET"
        }
        return try {
            conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    fun wmoToLabel(code: Int): String = when (code) {
        0 -> "Clear"
        1, 2 -> "Partly Cloudy"
        3 -> "Overcast"
        45, 48 -> "Fog"
        51, 53, 55, 56, 57 -> "Drizzle"
        61, 63, 65, 66, 67 -> "Rain"
        71, 73, 75, 77 -> "Snow"
        80, 81, 82 -> "Showers"
        85, 86 -> "Snow Showers"
        95, 96, 99 -> "Thunderstorm"
        else -> "Fair"
    }

    fun wmoToIconRes(code: Int, isDay: Boolean): Int = when (code) {
        0 -> if (isDay) R.drawable.ic_weather_sun else R.drawable.ic_weather_moon
        1, 2 -> if (isDay) {
            R.drawable.ic_weather_partly_cloudy
        } else {
            R.drawable.ic_weather_partly_cloudy_night
        }
        3, 45, 48 -> R.drawable.ic_weather_cloud
        51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82 -> R.drawable.ic_weather_rain
        71, 73, 75, 77, 85, 86 -> R.drawable.ic_weather_snow
        95, 96, 99 -> R.drawable.ic_weather_storm
        else -> if (isDay) R.drawable.ic_weather_sun else R.drawable.ic_weather_moon
    }
}
