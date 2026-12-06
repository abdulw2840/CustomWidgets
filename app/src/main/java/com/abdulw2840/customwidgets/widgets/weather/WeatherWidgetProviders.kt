package com.abdulw2840.customwidgets.widgets.weather

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.RemoteViews
import android.widget.Toast
import com.abdulw2840.customwidgets.R
import com.abdulw2840.customwidgets.prefs.WidgetPrefs
import com.abdulw2840.customwidgets.sync.WidgetSyncJobService
import com.abdulw2840.customwidgets.widgets.WidgetHaptics
import com.abdulw2840.customwidgets.widgets.WidgetSizeUtils
import com.abdulw2840.customwidgets.widgets.WidgetThemeStyle
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Base AppWidgetProvider for the 6 Weather Pill & Square Forecast widget variants. */
abstract class BaseWeatherWidgetProvider(
    private val isSquare: Boolean,
    private val themeStyle: WidgetThemeStyle,
) : AppWidgetProvider() {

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
        appWidgetIds.forEach { id ->
            val options = appWidgetManager.getAppWidgetOptions(id)
            appWidgetManager.updateAppWidget(
                id,
                WeatherWidgetUpdater.buildRemoteViews(context, id, isSquare, themeStyle, options),
            )
        }
        val pendingResult = goAsync()
        scope.launch {
            WeatherWidgetUpdater.refreshAll(context.applicationContext, forceFetch = false)
            pendingResult.finish()
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        appWidgetManager.updateAppWidget(
            appWidgetId,
            WeatherWidgetUpdater.buildRemoteViews(context, appWidgetId, isSquare, themeStyle, newOptions),
        )
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == WeatherWidgetUpdater.ACTION_REFRESH_WEATHER) {
            WidgetHaptics.tap(context)
            val pendingResult = goAsync()
            scope.launch {
                WeatherWidgetUpdater.refreshAll(
                    context = context.applicationContext,
                    forceFetch = true,
                    showToastFeedback = true,
                )
                pendingResult.finish()
            }
        }
    }

    companion object {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    }
}

object WeatherWidgetUpdater {
    const val ACTION_REFRESH_WEATHER = "com.abdulw2840.customwidgets.action.REFRESH_WEATHER_WIDGET"

    private data class ProviderSpec(
        val cls: Class<out AppWidgetProvider>,
        val isSquare: Boolean,
        val themeStyle: WidgetThemeStyle,
    )

    private val ALL_PROVIDERS = listOf(
        ProviderSpec(WeatherPillWidgetProvider::class.java, isSquare = false, WidgetThemeStyle.COLOR),
        ProviderSpec(WeatherPillMonochromeWidgetProvider::class.java, isSquare = false, WidgetThemeStyle.MONOCHROME),
        ProviderSpec(WeatherPillMaterialYouWidgetProvider::class.java, isSquare = false, WidgetThemeStyle.MATERIAL_YOU),
        ProviderSpec(WeatherSquareWidgetProvider::class.java, isSquare = true, WidgetThemeStyle.COLOR),
        ProviderSpec(WeatherSquareMonochromeWidgetProvider::class.java, isSquare = true, WidgetThemeStyle.MONOCHROME),
        ProviderSpec(WeatherSquareMaterialYouWidgetProvider::class.java, isSquare = true, WidgetThemeStyle.MATERIAL_YOU),
    )

    private val refreshingFlag = AtomicBoolean(false)

    fun hasAnyActiveWidgets(context: Context): Boolean {
        val app = context.applicationContext
        val manager = AppWidgetManager.getInstance(app) ?: return false
        return ALL_PROVIDERS.any { spec ->
            manager.getAppWidgetIds(ComponentName(app, spec.cls)).isNotEmpty()
        }
    }

    suspend fun refreshAll(
        context: Context,
        forceFetch: Boolean,
        showToastFeedback: Boolean = false,
    ) {
        val app = context.applicationContext
        val city = WidgetPrefs.getWeatherCity(app)
        renderAllCached(app, isRefreshing = false)
        if (city.isEmpty()) return

        val interval = WidgetPrefs.getWeatherRefreshMinutes(app)
        val cachedTemp = WidgetPrefs.getCachedTemp(app)
        if (!forceFetch && interval <= 0 && cachedTemp.isNotEmpty()) return

        if (!refreshingFlag.compareAndSet(false, true)) return

        var success = false
        try {
            val useFahrenheit = WidgetPrefs.isWeatherFahrenheit(app)
            val result = kotlinx.coroutines.coroutineScope {
                val fetchDeferred = async(Dispatchers.IO) {
                    OpenMeteoClient.fetchWeather(city, useFahrenheit)
                }

                // Animate refresh arrow & press pulse while fetching (only for manual user-triggered refreshes)
                if (showToastFeedback) {
                    var angle = 0f
                    var step = 0
                    while (!fetchDeferred.isCompleted && step < 12) {
                        angle = (angle + 90f) % 360f
                        val scale = if (step == 0) 0.965f else 1f
                        renderAllCached(
                            app,
                            isRefreshing = true,
                            animT = (step % 4) / 4f,
                            refreshAngle = angle,
                            pressScale = scale,
                            maxDimPx = 760,
                        )
                        step++
                        delay(85L)
                    }
                } else {
                    renderAllCached(app, isRefreshing = true)
                }

                fetchDeferred.await()
            }

            if (result != null) {
                WidgetPrefs.saveCachedWeather(
                    context = app,
                    temp = result.tempText,
                    condition = result.conditionLabel,
                    resolvedCity = result.resolvedCity,
                    code = result.code,
                    isDay = result.isDay,
                    highTemp = result.highTemp,
                    lowTemp = result.lowTemp,
                    feelsLike = result.feelsLike,
                    humidity = result.humidity,
                    forecastEncoded = result.forecastEncoded,
                )
                success = true
            }
        } finally {
            refreshingFlag.set(false)
        }

        // Smooth glyph reveal settle animation when new data lands
        if (showToastFeedback && success) {
            WidgetHaptics.complete(app)
            val animFrames = floatArrayOf(0.25f, 0.62f, 1.0f)
            for (t in animFrames) {
                renderAllCached(
                    app,
                    isRefreshing = false,
                    animT = t,
                    refreshAngle = 0f,
                    pressScale = 1f,
                    maxDimPx = if (t < 1f) 760 else 1100,
                )
                if (t < 1f) delay(55L)
            }
        } else {
            renderAllCached(app, isRefreshing = false)
        }

        if (showToastFeedback) {
            Toast.makeText(
                app,
                if (success) R.string.weather_widget_updated else R.string.weather_widget_refresh_failed,
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    fun renderAllCached(
        context: Context,
        isRefreshing: Boolean = false,
        animT: Float = 1f,
        refreshAngle: Float = 0f,
        pressScale: Float = 1f,
        maxDimPx: Int = 1100,
    ) {
        val app = context.applicationContext
        val manager = AppWidgetManager.getInstance(app) ?: return
        ALL_PROVIDERS.forEach { spec ->
            val ids = manager.getAppWidgetIds(ComponentName(app, spec.cls))
            ids.forEach { id ->
                val options = manager.getAppWidgetOptions(id)
                manager.updateAppWidget(
                    id,
                    buildRemoteViews(
                        context = app,
                        widgetId = id,
                        isSquare = spec.isSquare,
                        themeStyle = spec.themeStyle,
                        options = options,
                        isRefreshing = isRefreshing,
                        animT = animT,
                        refreshAngle = refreshAngle,
                        pressScale = pressScale,
                        maxDimPx = maxDimPx,
                    ),
                )
            }
        }
    }

    fun buildRemoteViews(
        context: Context,
        widgetId: Int,
        isSquare: Boolean,
        themeStyle: WidgetThemeStyle,
        options: Bundle?,
        isRefreshing: Boolean = false,
        animT: Float = 1f,
        refreshAngle: Float = 0f,
        pressScale: Float = 1f,
        maxDimPx: Int = 1100,
    ): RemoteViews {
        val citySet = WidgetPrefs.getWeatherCity(context).isNotEmpty()
        val (boxW, boxH) = WidgetSizeUtils.resolveBoxDp(
            context = context,
            options = options,
            defaultWidthDp = if (isSquare) 168f else 156f,
            defaultHeightDp = if (isSquare) 168f else 58f,
        )

        val configPi = PendingIntent.getActivity(
            context,
            widgetId + 700,
            Intent(context, WeatherConfigActivity::class.java).apply {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val refreshPi = PendingIntent.getBroadcast(
            context,
            widgetId + 800,
            Intent(context, WeatherPillWidgetProvider::class.java).apply {
                action = ACTION_REFRESH_WEATHER
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        return if (isSquare) {
            val bitmap = WeatherSquareRenderer.render(
                context = context,
                themeStyle = themeStyle,
                boxWidthDp = boxW,
                boxHeightDp = boxH,
                isRefreshing = isRefreshing,
                animT = animT,
                refreshAngle = refreshAngle,
                pressScale = pressScale,
                maxDimPx = maxDimPx,
            )
            RemoteViews(context.packageName, R.layout.weather_square_canvas_widget).apply {
                setImageViewBitmap(R.id.weather_canvas_image, bitmap)
                setOnClickPendingIntent(R.id.btn_weather_city, configPi)
                val bodyPi = if (citySet) refreshPi else configPi
                setOnClickPendingIntent(R.id.btn_weather_refresh_top, bodyPi)
                setOnClickPendingIntent(R.id.btn_weather_body, bodyPi)
            }
        } else {
            val bitmap = WeatherPillRenderer.render(
                context = context,
                themeStyle = themeStyle,
                boxWidthDp = boxW,
                boxHeightDp = boxH,
                isRefreshing = isRefreshing,
                animT = animT,
                refreshSweep = refreshAngle,
                pressScale = pressScale,
                maxDimPx = maxDimPx,
            )
            RemoteViews(context.packageName, R.layout.weather_pill_canvas_widget).apply {
                setImageViewBitmap(R.id.weather_canvas_image, bitmap)
                setOnClickPendingIntent(R.id.weather_canvas_root, if (citySet) refreshPi else configPi)
            }
        }
    }
}

class WeatherPillWidgetProvider :
    BaseWeatherWidgetProvider(isSquare = false, themeStyle = WidgetThemeStyle.COLOR)

class WeatherPillMonochromeWidgetProvider :
    BaseWeatherWidgetProvider(isSquare = false, themeStyle = WidgetThemeStyle.MONOCHROME)

class WeatherPillMaterialYouWidgetProvider :
    BaseWeatherWidgetProvider(isSquare = false, themeStyle = WidgetThemeStyle.MATERIAL_YOU)

class WeatherSquareWidgetProvider :
    BaseWeatherWidgetProvider(isSquare = true, themeStyle = WidgetThemeStyle.COLOR)

class WeatherSquareMonochromeWidgetProvider :
    BaseWeatherWidgetProvider(isSquare = true, themeStyle = WidgetThemeStyle.MONOCHROME)

class WeatherSquareMaterialYouWidgetProvider :
    BaseWeatherWidgetProvider(isSquare = true, themeStyle = WidgetThemeStyle.MATERIAL_YOU)
