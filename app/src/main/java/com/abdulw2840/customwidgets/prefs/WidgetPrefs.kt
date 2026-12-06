package com.abdulw2840.customwidgets.prefs

import android.content.Context
import android.content.SharedPreferences

/** Lightweight preferences backed by SharedPreferences across all CustomWidgets providers. */
object WidgetPrefs {

    private const val PREFS_NAME = "custom_widgets_prefs"

    const val THEME_AUTO = 0
    const val THEME_LIGHT = 1
    const val THEME_DARK = 2

    const val BOOST_SHAPE_AUTO = 0
    const val BOOST_SHAPE_CIRCLE = 1

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    // --- Root / Permission Cache ---

    fun wasRootKnownGranted(context: Context): Boolean =
        prefs(context).getBoolean("root_known_granted", false)

    fun setRootKnownGranted(context: Context, granted: Boolean) {
        prefs(context).edit().putBoolean("root_known_granted", granted).apply()
    }

    fun isBoostNonRootPromptDismissed(context: Context): Boolean =
        prefs(context).getBoolean("boost_non_root_prompt_dismissed", false)

    fun setBoostNonRootPromptDismissed(context: Context, dismissed: Boolean) {
        prefs(context).edit().putBoolean("boost_non_root_prompt_dismissed", dismissed).apply()
    }

    // --- Ringer Mode Widgets ---

    fun getRingerTheme(context: Context): Int =
        prefs(context).getInt("ringer_theme_mode", THEME_AUTO)

    fun setRingerTheme(context: Context, mode: Int) {
        prefs(context).edit().putInt("ringer_theme_mode", mode).apply()
    }

    fun isRingerHapticsEnabled(context: Context): Boolean =
        prefs(context).getBoolean("ringer_haptics", true)

    fun setRingerHapticsEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean("ringer_haptics", enabled).apply()
    }

    // --- Google Sans Clock Widget ---

    fun isClockShowDate(context: Context): Boolean =
        prefs(context).getBoolean("clock_show_date", true)

    fun setClockShowDate(context: Context, show: Boolean) {
        prefs(context).edit().putBoolean("clock_show_date", show).apply()
    }

    fun isClockDarkText(context: Context): Boolean =
        prefs(context).getBoolean("clock_dark_text", false)

    fun setClockDarkText(context: Context, dark: Boolean) {
        prefs(context).edit().putBoolean("clock_dark_text", dark).apply()
    }

    // --- Dynamic Weather Pill & Square Forecast Widgets ---

    fun getWeatherCity(context: Context): String =
        prefs(context).getString("weather_city", "")?.trim().orEmpty()

    fun setWeatherCity(context: Context, city: String) {
        prefs(context).edit().putString("weather_city", city.trim()).apply()
    }

    fun isWeatherFahrenheit(context: Context): Boolean =
        prefs(context).getBoolean("weather_fahrenheit", false)

    fun setWeatherFahrenheit(context: Context, fahrenheit: Boolean) {
        prefs(context).edit().putBoolean("weather_fahrenheit", fahrenheit).apply()
    }

    fun getWeatherRefreshMinutes(context: Context): Int =
        prefs(context).getInt("weather_refresh_minutes", 30)

    fun setWeatherRefreshMinutes(context: Context, minutes: Int) {
        prefs(context).edit().putInt("weather_refresh_minutes", minutes).apply()
    }

    fun getCachedTemp(context: Context): String =
        prefs(context).getString("weather_cached_temp", "").orEmpty()

    fun getCachedCondition(context: Context): String =
        prefs(context).getString("weather_cached_condition", "").orEmpty()

    fun getCachedResolvedCity(context: Context): String =
        prefs(context).getString("weather_cached_resolved_city", "").orEmpty()

    fun getCachedCode(context: Context): Int =
        prefs(context).getInt("weather_cached_code", 0)

    fun getCachedIsDay(context: Context): Boolean =
        prefs(context).getBoolean("weather_cached_is_day", true)

    fun getCachedHighTemp(context: Context): String =
        prefs(context).getString("weather_cached_high", "").orEmpty()

    fun getCachedLowTemp(context: Context): String =
        prefs(context).getString("weather_cached_low", "").orEmpty()

    fun getCachedFeelsLike(context: Context): String =
        prefs(context).getString("weather_cached_feels_like", "").orEmpty()

    fun getCachedHumidity(context: Context): String =
        prefs(context).getString("weather_cached_humidity", "").orEmpty()

    fun getCachedForecast(context: Context): String =
        prefs(context).getString("weather_cached_forecast", "").orEmpty()

    fun saveCachedWeather(
        context: Context,
        temp: String,
        condition: String,
        resolvedCity: String,
        code: Int,
        isDay: Boolean,
        highTemp: String,
        lowTemp: String,
        feelsLike: String,
        humidity: String,
        forecastEncoded: String,
    ) {
        prefs(context).edit()
            .putString("weather_cached_temp", temp)
            .putString("weather_cached_condition", condition)
            .putString("weather_cached_resolved_city", resolvedCity)
            .putInt("weather_cached_code", code)
            .putBoolean("weather_cached_is_day", isDay)
            .putString("weather_cached_high", highTemp)
            .putString("weather_cached_low", lowTemp)
            .putString("weather_cached_feels_like", feelsLike)
            .putString("weather_cached_humidity", humidity)
            .putString("weather_cached_forecast", forecastEncoded)
            .apply()
    }

    // --- Boost & Clean Widgets ---

    fun getBoostLastStatus(context: Context): String =
        prefs(context).getString("boost_last_status", "").orEmpty()

    fun getBoostLastTimestamp(context: Context): Long =
        prefs(context).getLong("boost_last_timestamp", 0L)

    fun saveBoostSummary(context: Context, summary: String, timestampMs: Long) {
        prefs(context).edit()
            .putString("boost_last_status", summary)
            .putLong("boost_last_timestamp", timestampMs)
            .apply()
    }

    fun getBoostShape(context: Context): Int =
        prefs(context).getInt("boost_shape_mode", BOOST_SHAPE_AUTO)

    fun setBoostShape(context: Context, shape: Int) {
        prefs(context).edit().putInt("boost_shape_mode", shape).apply()
    }
}
