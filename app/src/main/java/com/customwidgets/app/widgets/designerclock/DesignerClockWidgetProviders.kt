package com.customwidgets.app.widgets.designerclock

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import com.customwidgets.app.prefs.WidgetPrefs
import com.customwidgets.app.widgets.WidgetThemeStyle

/**
 * Base AppWidgetProvider for the unified Designer Clock family
 * (Color, Monochrome, and pure Material You 3 Expressive).
 */
abstract class BaseDesignerClockWidgetProvider(
    private val themeStyle: WidgetThemeStyle,
) : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        appWidgetIds.forEach { id ->
            val options = appWidgetManager.getAppWidgetOptions(id)
            appWidgetManager.updateAppWidget(
                id,
                DesignerClockRenderer.render(context, themeStyle, id, options),
            )
        }
        syncMinuteTickSchedule(context)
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
            DesignerClockRenderer.render(context, themeStyle, appWidgetId, newOptions),
        )
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        appWidgetIds.forEach { WidgetPrefs.clearDesignerClockWidget(context, it) }
        syncMinuteTickSchedule(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_CLOCK_TICK -> {
                updateCanvasClocks(context)
                syncMinuteTickSchedule(context)
            }

            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_LOCALE_CHANGED,
            -> {
                updateAllActive(context)
                syncMinuteTickSchedule(context)
            }
        }
    }

    companion object {
        const val ACTION_CLOCK_TICK = "com.customwidgets.app.action.DESIGNER_CLOCK_TICK"

        private val ALL_PROVIDERS = listOf(
            DesignerClockWidgetProvider::class.java to WidgetThemeStyle.COLOR,
            DesignerClockMonochromeWidgetProvider::class.java to WidgetThemeStyle.MONOCHROME,
            DesignerClockMaterialYouWidgetProvider::class.java to WidgetThemeStyle.MATERIAL_YOU,
        )

        fun updateAllActive(context: Context) {
            val app = context.applicationContext
            val manager = AppWidgetManager.getInstance(app) ?: return
            ALL_PROVIDERS.forEach { (cls, style) ->
                val ids = manager.getAppWidgetIds(ComponentName(app, cls))
                ids.forEach { id ->
                    val options = manager.getAppWidgetOptions(id)
                    manager.updateAppWidget(
                        id,
                        DesignerClockRenderer.render(app, style, id, options),
                    )
                }
            }
            syncMinuteTickSchedule(app)
        }

        /** Updates Canvas-rendered Digital / World clocks on minute rollovers without disturbing AnalogClock. */
        fun updateCanvasClocks(context: Context) {
            val app = context.applicationContext
            val manager = AppWidgetManager.getInstance(app) ?: return
            ALL_PROVIDERS.forEach { (cls, style) ->
                val ids = manager.getAppWidgetIds(ComponentName(app, cls))
                ids.forEach { id ->
                    val mode = WidgetPrefs.getDesignerClockMode(app, id)
                    val isAnalogNative = mode == WidgetPrefs.DC_MODE_ANALOG && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                    if (!isAnalogNative) {
                        val options = manager.getAppWidgetOptions(id)
                        manager.updateAppWidget(
                            id,
                            DesignerClockRenderer.render(app, style, id, options),
                        )
                    }
                }
            }
        }

        fun hasCanvasClockWidgets(context: Context): Boolean {
            val app = context.applicationContext
            val manager = AppWidgetManager.getInstance(app) ?: return false
            return ALL_PROVIDERS.any { (cls, _) ->
                manager.getAppWidgetIds(ComponentName(app, cls)).any { id ->
                    val mode = WidgetPrefs.getDesignerClockMode(app, id)
                    mode != WidgetPrefs.DC_MODE_ANALOG || Build.VERSION.SDK_INT < Build.VERSION_CODES.S
                }
            }
        }

        fun syncMinuteTickSchedule(context: Context) {
            val app = context.applicationContext
            val am = app.getSystemService(AlarmManager::class.java) ?: return
            val pi = tickPendingIntent(app)
            if (!hasCanvasClockWidgets(app)) {
                runCatching { am.cancel(pi) }
                return
            }
            val nowMs = System.currentTimeMillis()
            val nextMinMs = ((nowMs / 60_000L) + 1L) * 60_000L + 80L
            runCatching {
                am.setWindow(AlarmManager.RTC, nextMinMs, 1_000L, pi)
            }
        }

        private fun tickPendingIntent(context: Context): PendingIntent {
            return PendingIntent.getBroadcast(
                context,
                2043,
                Intent(context, DesignerClockWidgetProvider::class.java).apply {
                    action = ACTION_CLOCK_TICK
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
    }
}

class DesignerClockWidgetProvider :
    BaseDesignerClockWidgetProvider(WidgetThemeStyle.COLOR)

class DesignerClockMonochromeWidgetProvider :
    BaseDesignerClockWidgetProvider(WidgetThemeStyle.MONOCHROME)

class DesignerClockMaterialYouWidgetProvider :
    BaseDesignerClockWidgetProvider(WidgetThemeStyle.MATERIAL_YOU)
