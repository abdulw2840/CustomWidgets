package com.customwidgets.app.prefs

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.SharedPreferences
import com.customwidgets.app.widgets.WidgetThemeStyle

/** Lightweight preferences backed by SharedPreferences across all CustomWidgets providers. */
object WidgetPrefs {

    private const val PREFS_NAME = "custom_widgets_prefs"

    const val THEME_AUTO = 0
    const val THEME_LIGHT = 1
    const val THEME_DARK = 2

    const val SHAPE_AUTO = 0
    const val SHAPE_CIRCLE = 1

    const val BOOST_SHAPE_AUTO = SHAPE_AUTO
    const val BOOST_SHAPE_CIRCLE = SHAPE_CIRCLE

    const val SURFACE_MODE_DEFAULT = 0
    const val SURFACE_MODE_SOLID = 1
    const val SURFACE_MODE_TRANSLUCENT = 2
    const val SURFACE_MODE_LIQUID_GLASS = 3

    const val TEXT_CONTRAST_AUTO = 0
    const val TEXT_CONTRAST_LIGHT = 1
    const val TEXT_CONTRAST_DARK = 2

    private const val KEY_SURFACE_MODE_GLOBAL = "surface_mode_global"
    private const val KEY_SURFACE_OPACITY_GLOBAL = "surface_opacity_global"
    private const val KEY_TEXT_CONTRAST_GLOBAL = "text_contrast_global"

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

    fun isTogglesWritePromptDismissed(context: Context): Boolean =
        prefs(context).getBoolean("toggles_write_prompt_dismissed", false)

    fun setTogglesWritePromptDismissed(context: Context, dismissed: Boolean) {
        prefs(context).edit().putBoolean("toggles_write_prompt_dismissed", dismissed).apply()
    }

    // --- Global Appearance & Haptics ---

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

    /** Resolves provider theme variant for [widgetId] when configured from launcher Settings. */
    fun resolveWidgetThemeStyle(context: Context, widgetId: Int): WidgetThemeStyle {
        if (widgetId <= 0) return WidgetThemeStyle.COLOR
        val providerCls = runCatching {
            AppWidgetManager.getInstance(context.applicationContext)
                ?.getAppWidgetInfo(widgetId)
                ?.provider
                ?.className
        }.getOrNull().orEmpty()
        return when {
            providerCls.contains("LiquidGlass") -> WidgetThemeStyle.LIQUID_GLASS
            providerCls.contains("MaterialYou") -> WidgetThemeStyle.MATERIAL_YOU
            providerCls.contains("Monochrome") -> WidgetThemeStyle.MONOCHROME
            else -> WidgetThemeStyle.COLOR
        }
    }

    fun getRawSurfaceModeOverride(context: Context, widgetId: Int = -1): Int {
        val sp = prefs(context)
        val global = sp.getInt(KEY_SURFACE_MODE_GLOBAL, SURFACE_MODE_DEFAULT)
        return if (widgetId > 0) sp.getInt("surface_mode_id_$widgetId", global) else global
    }

    fun getEffectiveSurfaceMode(
        context: Context,
        widgetId: Int,
        themeStyle: WidgetThemeStyle,
    ): Int {
        val raw = getRawSurfaceModeOverride(context, widgetId)
        if (raw != SURFACE_MODE_DEFAULT) return raw
        return if (themeStyle == WidgetThemeStyle.LIQUID_GLASS) {
            SURFACE_MODE_LIQUID_GLASS
        } else {
            SURFACE_MODE_SOLID
        }
    }

    fun getDefaultOpacityPct(effectiveMode: Int): Int = when (effectiveMode) {
        SURFACE_MODE_LIQUID_GLASS -> 38
        SURFACE_MODE_TRANSLUCENT -> 50
        else -> 100
    }

    fun getSurfaceOpacityPct(
        context: Context,
        widgetId: Int,
        effectiveMode: Int,
    ): Int {
        val sp = prefs(context)
        val perWidget = if (widgetId > 0) sp.getInt("surface_opacity_id_$widgetId", -1) else -1
        if (perWidget in 0..100) return perWidget
        val rawOverride = getRawSurfaceModeOverride(context, widgetId)
        val globalOpacity = sp.getInt(KEY_SURFACE_OPACITY_GLOBAL, -1)
        if (rawOverride != SURFACE_MODE_DEFAULT && globalOpacity in 0..100) {
            return globalOpacity
        }
        return getDefaultOpacityPct(effectiveMode)
    }

    fun getTextContrastMode(context: Context, widgetId: Int = -1): Int {
        val sp = prefs(context)
        val global = sp.getInt(KEY_TEXT_CONTRAST_GLOBAL, TEXT_CONTRAST_AUTO)
        return if (widgetId > 0) sp.getInt("text_contrast_id_$widgetId", global) else global
    }

    fun saveSurfaceAppearance(
        context: Context,
        widgetId: Int,
        surfaceMode: Int,
        opacityPct: Int,
        textContrastMode: Int,
        applyToAll: Boolean,
    ) {
        val sp = prefs(context)
        val clampedOpacity = opacityPct.coerceIn(0, 100)
        val editor = sp.edit()
        if (widgetId > 0) {
            editor.putInt("surface_mode_id_$widgetId", surfaceMode)
            editor.putInt("surface_opacity_id_$widgetId", clampedOpacity)
            editor.putInt("text_contrast_id_$widgetId", textContrastMode)
        }
        if (applyToAll || widgetId <= 0) {
            sp.all.keys.forEach { key ->
                if (
                    key.startsWith("surface_mode_id_") ||
                    key.startsWith("surface_opacity_id_") ||
                    key.startsWith("text_contrast_id_")
                ) {
                    editor.remove(key)
                }
            }
            editor.putInt(KEY_SURFACE_MODE_GLOBAL, surfaceMode)
            if (surfaceMode == SURFACE_MODE_DEFAULT) {
                editor.remove(KEY_SURFACE_OPACITY_GLOBAL)
            } else {
                editor.putInt(KEY_SURFACE_OPACITY_GLOBAL, clampedOpacity)
            }
            editor.putInt(KEY_TEXT_CONTRAST_GLOBAL, textContrastMode)
        }
        editor.apply()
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

    fun getBoostCelebrationUntil(context: Context): Long =
        prefs(context).getLong("boost_celebration_until", 0L)

    fun saveBoostSummary(
        context: Context,
        summary: String,
        timestampMs: Long,
        celebrationDurationMs: Long = 4200L,
    ) {
        prefs(context).edit()
            .putString("boost_last_status", summary)
            .putLong("boost_last_timestamp", timestampMs)
            .putLong("boost_celebration_until", timestampMs + celebrationDurationMs)
            .apply()
    }

    fun clearBoostCelebration(context: Context) {
        prefs(context).edit().putLong("boost_celebration_until", 0L).apply()
    }

    fun getBoostShape(context: Context, widgetId: Int = -1): Int {
        val sp = prefs(context)
        val fallback = sp.getInt("boost_shape_mode", BOOST_SHAPE_AUTO)
        if (widgetId > 0) {
            return sp.getInt("boost_shape_mode_$widgetId", fallback)
        }
        return fallback
    }

    fun setBoostShape(context: Context, shape: Int, widgetId: Int = -1) {
        val editor = prefs(context).edit().putInt("boost_shape_mode", shape)
        if (widgetId > 0) {
            editor.putInt("boost_shape_mode_$widgetId", shape)
        }
        editor.apply()
    }

    // --- System Vitals Telemetry Widgets ---

    fun isVitalsFahrenheit(context: Context): Boolean =
        prefs(context).getBoolean("vitals_fahrenheit", false)

    fun setVitalsFahrenheit(context: Context, fahrenheit: Boolean) {
        prefs(context).edit().putBoolean("vitals_fahrenheit", fahrenheit).apply()
    }

    fun isVitalsShowPower(context: Context): Boolean =
        prefs(context).getBoolean("vitals_show_power", true)

    fun setVitalsShowPower(context: Context, show: Boolean) {
        prefs(context).edit().putBoolean("vitals_show_power", show).apply()
    }

    fun isVitalsShowBattery(context: Context): Boolean =
        prefs(context).getBoolean("vitals_show_battery", true)

    fun isVitalsShowCpu(context: Context): Boolean =
        prefs(context).getBoolean("vitals_show_cpu", true)

    fun isVitalsShowRam(context: Context): Boolean =
        prefs(context).getBoolean("vitals_show_ram", true)

    fun isVitalsShowStorage(context: Context): Boolean =
        prefs(context).getBoolean("vitals_show_storage", true)

    fun setVitalsVisibleItems(
        context: Context,
        showBattery: Boolean,
        showCpu: Boolean,
        showRam: Boolean,
        showStorage: Boolean,
    ) {
        val safeBattery = if (!showBattery && !showCpu && !showRam && !showStorage) true else showBattery
        prefs(context).edit()
            .putBoolean("vitals_show_battery", safeBattery)
            .putBoolean("vitals_show_cpu", showCpu)
            .putBoolean("vitals_show_ram", showRam)
            .putBoolean("vitals_show_storage", showStorage)
            .apply()
    }

    fun getCachedCpuMaxMhz(context: Context): Int =
        prefs(context).getInt("vitals_cpu_max_mhz", 0)

    fun getCachedSocTempC(context: Context): Float =
        prefs(context).getFloat("vitals_soc_temp_c", Float.NaN)

    fun saveCachedVitalsCpu(context: Context, cpuMaxMhz: Int, socTempC: Float) {
        prefs(context).edit()
            .putInt("vitals_cpu_max_mhz", cpuMaxMhz)
            .putFloat("vitals_soc_temp_c", socTempC)
            .apply()
    }

    // --- Quick Toggles Capsule Widgets ---

    fun isTorchCachedOn(context: Context): Boolean =
        prefs(context).getBoolean("toggles_torch_on", false)

    fun setTorchCachedOn(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean("toggles_torch_on", on).apply()
    }

    fun getSavedScreenTimeoutMs(context: Context): Int =
        prefs(context).getInt("toggles_saved_timeout_ms", 60_000)

    fun setSavedScreenTimeoutMs(context: Context, timeoutMs: Int) {
        prefs(context).edit().putInt("toggles_saved_timeout_ms", timeoutMs).apply()
    }

    fun isCaffeineActive(context: Context): Boolean =
        prefs(context).getBoolean("toggles_caffeine_active", false)

    fun setCaffeineActive(context: Context, active: Boolean) {
        prefs(context).edit().putBoolean("toggles_caffeine_active", active).apply()
    }

    // --- Focus Pomodoro Timer Widgets ---

    fun getFocusPresetMinutes(context: Context): Int =
        prefs(context).getInt("focus_preset_minutes", 25).coerceIn(1, 90)

    fun setFocusPresetMinutes(context: Context, minutes: Int) {
        prefs(context).edit().putInt("focus_preset_minutes", minutes.coerceIn(1, 90)).apply()
    }

    fun isFocusRunning(context: Context): Boolean =
        prefs(context).getBoolean("focus_running", false)

    fun getFocusEndElapsedMs(context: Context): Long =
        prefs(context).getLong("focus_end_elapsed_ms", 0L)

    fun getFocusRemainingMs(context: Context): Long =
        prefs(context).getLong("focus_remaining_ms", getFocusPresetMinutes(context) * 60_000L)

    fun isFocusBreakPhase(context: Context): Boolean =
        prefs(context).getBoolean("focus_break_phase", false)

    fun getFocusCompletedSessions(context: Context): Int =
        prefs(context).getInt("focus_completed_sessions", 0)

    fun getFocusShape(context: Context, widgetId: Int = -1): Int {
        val sp = prefs(context)
        val fallback = sp.getInt("focus_shape_mode", SHAPE_AUTO)
        return if (widgetId > 0) sp.getInt("focus_shape_mode_$widgetId", fallback) else fallback
    }

    fun setFocusShape(context: Context, shape: Int, widgetId: Int = -1) {
        val editor = prefs(context).edit().putInt("focus_shape_mode", shape)
        if (widgetId > 0) {
            editor.putInt("focus_shape_mode_$widgetId", shape)
        }
        editor.apply()
    }

    fun saveFocusState(
        context: Context,
        running: Boolean,
        endElapsedMs: Long,
        remainingMs: Long,
        isBreakPhase: Boolean,
        completedSessions: Int = getFocusCompletedSessions(context),
    ) {
        prefs(context).edit()
            .putBoolean("focus_running", running)
            .putLong("focus_end_elapsed_ms", endElapsedMs)
            .putLong("focus_remaining_ms", remainingMs.coerceAtLeast(0L))
            .putBoolean("focus_break_phase", isBreakPhase)
            .putInt("focus_completed_sessions", completedSessions.coerceAtLeast(0))
            .apply()
    }

    // --- Designer Clock (Digital / Analog / World Clock) Widgets ---

    const val DC_MODE_DIGITAL = 0
    const val DC_MODE_ANALOG = 1
    const val DC_MODE_WORLD = 2

    const val DC_LAYOUT_AUTO = 0
    const val DC_LAYOUT_STACKED = 1
    const val DC_LAYOUT_SPLIT = 2

    const val DC_TIME_FORMAT_AUTO = 0
    const val DC_TIME_FORMAT_12H = 1
    const val DC_TIME_FORMAT_24H = 2

    private fun dcKey(base: String, widgetId: Int): String =
        if (widgetId > 0) "${base}_$widgetId" else base

    fun getDesignerClockMode(context: Context, widgetId: Int = -1): Int {
        val sp = prefs(context)
        val def = sp.getInt("dc_mode", DC_MODE_DIGITAL)
        return if (widgetId > 0) sp.getInt(dcKey("dc_mode", widgetId), def) else def
    }

    fun getDesignerClockShape(context: Context, widgetId: Int = -1): Int {
        val sp = prefs(context)
        val def = sp.getInt("dc_shape", SHAPE_AUTO)
        return if (widgetId > 0) sp.getInt(dcKey("dc_shape", widgetId), def) else def
    }

    fun getDesignerClockLayoutStyle(context: Context, widgetId: Int = -1): Int {
        val sp = prefs(context)
        val def = sp.getInt("dc_layout_style", DC_LAYOUT_AUTO)
        return if (widgetId > 0) sp.getInt(dcKey("dc_layout_style", widgetId), def) else def
    }

    fun getDesignerClockFont(context: Context, widgetId: Int = -1): Int {
        val sp = prefs(context)
        val def = sp.getInt("dc_font", 0)
        return if (widgetId > 0) sp.getInt(dcKey("dc_font", widgetId), def) else def
    }

    fun getDesignerClockTimeFormat(context: Context, widgetId: Int = -1): Int {
        val sp = prefs(context)
        val def = sp.getInt("dc_time_format", DC_TIME_FORMAT_AUTO)
        return if (widgetId > 0) sp.getInt(dcKey("dc_time_format", widgetId), def) else def
    }

    fun isDesignerClockShowAmPm(context: Context, widgetId: Int = -1): Boolean {
        val sp = prefs(context)
        val def = sp.getBoolean("dc_show_ampm", true)
        return if (widgetId > 0) sp.getBoolean(dcKey("dc_show_ampm", widgetId), def) else def
    }

    fun isDesignerClockShowDay(context: Context, widgetId: Int = -1): Boolean {
        val sp = prefs(context)
        val def = sp.getBoolean("dc_show_day", true)
        return if (widgetId > 0) sp.getBoolean(dcKey("dc_show_day", widgetId), def) else def
    }

    fun isDesignerClockShowMonth(context: Context, widgetId: Int = -1): Boolean {
        val sp = prefs(context)
        val def = sp.getBoolean("dc_show_month", true)
        return if (widgetId > 0) sp.getBoolean(dcKey("dc_show_month", widgetId), def) else def
    }

    fun isDesignerClockShowSeconds(context: Context, widgetId: Int = -1): Boolean {
        val sp = prefs(context)
        val def = sp.getBoolean("dc_show_seconds", true)
        return if (widgetId > 0) sp.getBoolean(dcKey("dc_show_seconds", widgetId), def) else def
    }

    fun getDesignerClockContentPaddingDp(context: Context, widgetId: Int = -1): Int {
        val sp = prefs(context)
        val def = sp.getInt("dc_content_padding_dp", 8).coerceIn(2, 24)
        return if (widgetId > 0) sp.getInt(dcKey("dc_content_padding_dp", widgetId), def).coerceIn(2, 24) else def
    }

    fun isDesignerClockShowCity(context: Context, widgetId: Int = -1): Boolean {
        val sp = prefs(context)
        val def = sp.getBoolean("dc_show_city", true)
        return if (widgetId > 0) sp.getBoolean(dcKey("dc_show_city", widgetId), def) else def
    }

    fun getDesignerClockWorldCities(context: Context, widgetId: Int = -1): List<String> {
        val sp = prefs(context)
        val def = sp.getString("dc_world_cities", "LOCAL|America/New_York|Europe/London|Asia/Tokyo")
            ?: "LOCAL|America/New_York|Europe/London|Asia/Tokyo"
        val raw = if (widgetId > 0) sp.getString(dcKey("dc_world_cities", widgetId), def) ?: def else def
        return raw.split('|').map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(4)
            .ifEmpty { listOf("LOCAL", "America/New_York") }
    }

    fun getDesignerClockCircleZone(context: Context, widgetId: Int = -1): String {
        val sp = prefs(context)
        val def = sp.getString("dc_circle_zone", "America/New_York").orEmpty().ifBlank { "America/New_York" }
        val raw = if (widgetId > 0) sp.getString(dcKey("dc_circle_zone", widgetId), def).orEmpty() else def
        return raw.ifBlank { def }
    }

    fun getDesignerClockBgOpacityPct(context: Context, widgetId: Int = -1): Int {
        val sp = prefs(context)
        if (widgetId > 0) {
            val perId = sp.getInt("surface_opacity_id_$widgetId", -1)
            if (perId in 0..100) return perId
        }
        return sp.getInt("dc_default_opacity", 100).coerceIn(0, 100)
    }

    fun saveDesignerClockConfig(
        context: Context,
        widgetId: Int,
        mode: Int,
        shape: Int,
        layoutStyle: Int,
        fontId: Int,
        timeFormat: Int,
        showAmPm: Boolean,
        showDay: Boolean,
        showMonth: Boolean,
        showSeconds: Boolean,
        showCity: Boolean,
        contentPaddingDp: Int,
        worldCities: List<String>,
        circleZone: String,
        bgOpacityPct: Int,
        textContrast: Int,
    ) {
        val clampedOpacity = bgOpacityPct.coerceIn(0, 100)
        val clampedPad = contentPaddingDp.coerceIn(2, 24)
        val cleanCities = worldCities.distinct().take(4).ifEmpty { listOf("LOCAL", "America/New_York") }
            .joinToString("|")
        val cleanCircleZone = circleZone.ifBlank { "America/New_York" }
        prefs(context).edit().apply {
            putInt("dc_mode", mode)
            putInt("dc_shape", shape)
            putInt("dc_layout_style", layoutStyle)
            putInt("dc_font", fontId)
            putInt("dc_time_format", timeFormat)
            putBoolean("dc_show_ampm", showAmPm)
            putBoolean("dc_show_day", showDay)
            putBoolean("dc_show_month", showMonth)
            putBoolean("dc_show_seconds", showSeconds)
            putBoolean("dc_show_city", showCity)
            putInt("dc_content_padding_dp", clampedPad)
            putString("dc_world_cities", cleanCities)
            putString("dc_circle_zone", cleanCircleZone)
            putInt("dc_default_opacity", clampedOpacity)

            if (widgetId > 0) {
                putInt(dcKey("dc_mode", widgetId), mode)
                putInt(dcKey("dc_shape", widgetId), shape)
                putInt(dcKey("dc_layout_style", widgetId), layoutStyle)
                putInt(dcKey("dc_font", widgetId), fontId)
                putInt(dcKey("dc_time_format", widgetId), timeFormat)
                putBoolean(dcKey("dc_show_ampm", widgetId), showAmPm)
                putBoolean(dcKey("dc_show_day", widgetId), showDay)
                putBoolean(dcKey("dc_show_month", widgetId), showMonth)
                putBoolean(dcKey("dc_show_seconds", widgetId), showSeconds)
                putBoolean(dcKey("dc_show_city", widgetId), showCity)
                putInt(dcKey("dc_content_padding_dp", widgetId), clampedPad)
                putString(dcKey("dc_world_cities", widgetId), cleanCities)
                putString(dcKey("dc_circle_zone", widgetId), cleanCircleZone)
            }
            apply()
        }
        val surfaceMode = if (clampedOpacity >= 100) SURFACE_MODE_SOLID else SURFACE_MODE_TRANSLUCENT
        saveSurfaceAppearance(
            context = context,
            widgetId = widgetId,
            surfaceMode = surfaceMode,
            opacityPct = clampedOpacity,
            textContrastMode = textContrast,
            applyToAll = false,
        )
    }

    fun clearDesignerClockWidget(context: Context, widgetId: Int) {
        if (widgetId <= 0) return
        prefs(context).edit()
            .remove(dcKey("dc_mode", widgetId))
            .remove(dcKey("dc_shape", widgetId))
            .remove(dcKey("dc_layout_style", widgetId))
            .remove(dcKey("dc_font", widgetId))
            .remove(dcKey("dc_time_format", widgetId))
            .remove(dcKey("dc_show_ampm", widgetId))
            .remove(dcKey("dc_show_day", widgetId))
            .remove(dcKey("dc_show_month", widgetId))
            .remove(dcKey("dc_show_seconds", widgetId))
            .remove(dcKey("dc_show_city", widgetId))
            .remove(dcKey("dc_content_padding_dp", widgetId))
            .remove(dcKey("dc_world_cities", widgetId))
            .remove(dcKey("dc_circle_zone", widgetId))
            .remove("surface_mode_id_$widgetId")
            .remove("surface_opacity_id_$widgetId")
            .remove("text_contrast_id_$widgetId")
            .apply()
    }
}
