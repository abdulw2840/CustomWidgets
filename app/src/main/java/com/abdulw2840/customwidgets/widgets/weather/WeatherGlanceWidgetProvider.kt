package com.abdulw2840.customwidgets.widgets.weather

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.widget.RemoteViews
import android.widget.Toast
import com.abdulw2840.customwidgets.R
import com.abdulw2840.customwidgets.prefs.WidgetPrefs
import com.abdulw2840.customwidgets.sync.WidgetSyncJobService
import java.util.Calendar
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** At a Glance Date + Open-Meteo Weather widget ported from Lawnchair-Root. */
class WeatherGlanceWidgetProvider : AppWidgetProvider() {

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetSyncJobService.syncWeatherSchedule(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        WidgetSyncJobService.syncWeatherSchedule(context)
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        WidgetSyncJobService.syncWeatherSchedule(context)
        val pendingResult = goAsync()
        providerScope.launch {
            refreshAll(context.applicationContext, forceFetch = false)
            pendingResult.finish()
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH_WEATHER) {
            Toast.makeText(context, R.string.weather_refreshing, Toast.LENGTH_SHORT).show()
            val pendingResult = goAsync()
            providerScope.launch {
                refreshAll(context.applicationContext, forceFetch = true)
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val ACTION_REFRESH_WEATHER = "com.abdulw2840.customwidgets.action.WEATHER_REFRESH"
        private val providerScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

        suspend fun refreshAll(context: Context, forceFetch: Boolean) {
            val app = context.applicationContext
            val city = WidgetPrefs.getWeatherCity(app)
            renderCached(app)

            if (city.isEmpty()) return

            val interval = WidgetPrefs.getWeatherRefreshMinutes(app)
            val cachedTemp = WidgetPrefs.getCachedWeatherTemp(app)
            if (!forceFetch && interval <= 0 && cachedTemp.isNotEmpty()) return

            val result = OpenMeteoClient.fetchWeather(city, WidgetPrefs.isWeatherFahrenheit(app))
            if (result != null) {
                WidgetPrefs.saveCachedWeather(
                    app,
                    temp = result.tempText,
                    desc = result.descText,
                    code = result.code,
                    isDay = result.isDay,
                )
                renderCached(app)
            }
        }

        fun renderCached(context: Context) {
            val app = context.applicationContext
            val manager = AppWidgetManager.getInstance(app) ?: return
            val ids = manager.getAppWidgetIds(
                ComponentName(app, WeatherGlanceWidgetProvider::class.java),
            )
            if (ids.isEmpty()) return

            val city = WidgetPrefs.getWeatherCity(app)
            val temp = WidgetPrefs.getCachedWeatherTemp(app)
            val desc = WidgetPrefs.getCachedWeatherDesc(app)
            val code = WidgetPrefs.getCachedWeatherCode(app)
            val isDay = if (temp.isEmpty()) {
                Calendar.getInstance().get(Calendar.HOUR_OF_DAY) in 6..17
            } else {
                WidgetPrefs.getCachedWeatherIsDay(app)
            }

            val subtitle = when {
                city.isEmpty() -> app.getString(R.string.weather_tap_to_set)
                temp.isNotEmpty() && desc.isNotEmpty() -> "$temp • $desc"
                else -> city
            }
            val iconRes = if (city.isEmpty()) {
                OpenMeteoClient.wmoToIconRes(0, isDay)
            } else {
                OpenMeteoClient.wmoToIconRes(code, isDay)
            }

            val darkText = WidgetPrefs.isWeatherDarkText(app)
            val primaryColor = if (darkText) Color.rgb(24, 25, 29) else Color.WHITE
            val secondaryColor = if (darkText) {
                Color.argb(220, 24, 25, 29)
            } else {
                Color.argb(230, 255, 255, 255)
            }

            val views = RemoteViews(app.packageName, R.layout.weather_glance_widget)
            views.setTextColor(R.id.weather_glance_date, primaryColor)
            views.setTextColor(R.id.weather_glance_text, secondaryColor)
            views.setTextViewText(R.id.weather_glance_text, subtitle)
            views.setImageViewResource(R.id.weather_glance_icon, iconRes)

            // Date row opens Calendar; weather row opens Config if city unset, else Google Weather or refreshes.
            val calendarIntent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_APP_CALENDAR)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val datePi = PendingIntent.getActivity(
                app,
                3001,
                calendarIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.weather_glance_date, datePi)

            val subtitlePi = if (city.isEmpty()) {
                val cfg = Intent(app, WeatherConfigActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                PendingIntent.getActivity(
                    app,
                    3002,
                    cfg,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
            } else {
                val googleWeather = Intent(Intent.ACTION_VIEW, Uri.parse("dynact://velour/weather/ProxyActivity")).apply {
                    setPackage("com.google.android.googlequicksearchbox")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (googleWeather.resolveActivity(app.packageManager) != null) {
                    PendingIntent.getActivity(
                        app,
                        3003,
                        googleWeather,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                    )
                } else {
                    val refreshIntent = Intent(app, WeatherGlanceWidgetProvider::class.java).apply {
                        action = ACTION_REFRESH_WEATHER
                    }
                    PendingIntent.getBroadcast(
                        app,
                        3004,
                        refreshIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                    )
                }
            }
            views.setOnClickPendingIntent(R.id.weather_glance_subtitle_row, subtitlePi)

            ids.forEach { id -> manager.updateAppWidget(id, views) }
        }
    }
}
