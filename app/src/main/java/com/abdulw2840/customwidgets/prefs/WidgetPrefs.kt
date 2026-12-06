package com.abdulw2840.customwidgets.prefs

import android.content.Context
import android.content.SharedPreferences

/** Lightweight per-widget and global preferences backed by SharedPreferences. */
object WidgetPrefs {

    private const val PREFS_NAME = "custom_widgets_prefs"

    const val THEME_AUTO = 0
    const val THEME_LIGHT = 1
    const val THEME_DARK = 2

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    // --- Ringer Mode Widget ---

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

    fun isClockShowShadow(context: Context): Boolean =
        prefs(context).getBoolean("clock_show_shadow", true)

    fun setClockShowShadow(context: Context, show: Boolean) {
        prefs(context).edit().putBoolean("clock_show_shadow", show).apply()
    }

    fun isClockDarkText(context: Context): Boolean =
        prefs(context).getBoolean("clock_dark_text", false)

    fun setClockDarkText(context: Context, dark: Boolean) {
        prefs(context).edit().putBoolean("clock_dark_text", dark).apply()
    }

    // --- At a Glance Weather Widget ---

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

    fun isWeatherDarkText(context: Context): Boolean =
        prefs(context).getBoolean("weather_dark_text", false)

    fun setWeatherDarkText(context: Context, dark: Boolean) {
        prefs(context).edit().putBoolean("weather_dark_text", dark).apply()
    }

    fun getCachedWeatherTemp(context: Context): String =
        prefs(context).getString("weather_cached_temp", "").orEmpty()

    fun getCachedWeatherDesc(context: Context): String =
        prefs(context).getString("weather_cached_desc", "").orEmpty()

    fun getCachedWeatherCode(context: Context): Int =
        prefs(context).getInt("weather_cached_code", 0)

    fun getCachedWeatherIsDay(context: Context): Boolean =
        prefs(context).getBoolean("weather_cached_is_day", true)

    fun saveCachedWeather(
        context: Context,
        temp: String,
        desc: String,
        code: Int,
        isDay: Boolean,
    ) {
        prefs(context).edit()
            .putString("weather_cached_temp", temp)
            .putString("weather_cached_desc", desc)
            .putInt("weather_cached_code", code)
            .putBoolean("weather_cached_is_day", isDay)
            .apply()
    }
}
