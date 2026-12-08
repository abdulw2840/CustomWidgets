package com.customwidgets.app.widgets.clock

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RectF
import android.os.Bundle
import android.provider.AlarmClock
import android.view.View
import android.widget.RemoteViews
import com.customwidgets.app.R
import com.customwidgets.app.prefs.WidgetPrefs
import com.customwidgets.app.widgets.WidgetCanvasUtils
import com.customwidgets.app.widgets.WidgetSizeUtils
import com.customwidgets.app.widgets.WidgetThemeStyle
import kotlin.math.min

/** Google Sans Flex clock & date widget with optional Translucent / Liquid Glass lens backdrop. */
class ClockWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        appWidgetIds.forEach { id ->
            val options = appWidgetManager.getAppWidgetOptions(id)
            appWidgetManager.updateAppWidget(id, buildRemoteViews(context, id, options))
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        appWidgetManager.updateAppWidget(appWidgetId, buildRemoteViews(context, appWidgetId, newOptions))
    }

    companion object {
        fun updateAll(context: Context) {
            val app = context.applicationContext
            val manager = AppWidgetManager.getInstance(app) ?: return
            val ids = manager.getAppWidgetIds(
                ComponentName(app, ClockWidgetProvider::class.java),
            )
            if (ids.isEmpty()) return
            ids.forEach { id ->
                val options = manager.getAppWidgetOptions(id)
                manager.updateAppWidget(id, buildRemoteViews(app, id, options))
            }
        }

        private fun buildRemoteViews(
            context: Context,
            widgetId: Int,
            options: Bundle?,
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.clock_widget)
            val showDate = WidgetPrefs.isClockShowDate(context)
            val darkText = WidgetPrefs.isClockDarkText(context)

            views.setViewVisibility(
                R.id.clock_widget_date,
                if (showDate) View.VISIBLE else View.GONE,
            )

            val surfaceMode = WidgetPrefs.getRawSurfaceModeOverride(context, widgetId)
            val hasGlassCard =
                surfaceMode == WidgetPrefs.SURFACE_MODE_TRANSLUCENT ||
                    surfaceMode == WidgetPrefs.SURFACE_MODE_LIQUID_GLASS ||
                    surfaceMode == WidgetPrefs.SURFACE_MODE_SOLID
            if (hasGlassCard) {
                val (boxW, boxH) = WidgetSizeUtils.resolveBoxDp(context, options, 220f, 110f)
                val bounds = WidgetSizeUtils.computeCanvasBounds(context, boxW, boxH, 110f, 70f, 960)
                val bmp = Bitmap.createBitmap(bounds.widthPx, bounds.heightPx, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bmp)
                val d = bounds.density
                val pad = 5f * d
                val rect = RectF(pad, pad, bounds.widthPx - pad, bounds.heightPx - pad)
                val colors = WidgetCanvasUtils.resolveSurfaceColors(context, WidgetThemeStyle.COLOR, widgetId)
                WidgetCanvasUtils.drawRoundedSurface(
                    canvas = canvas,
                    rect = rect,
                    cornerRadius = min(rect.width(), rect.height()) * 0.22f,
                    colors = colors,
                    density = d,
                )
                views.setViewVisibility(R.id.clock_backdrop_image, View.VISIBLE)
                views.setImageViewBitmap(R.id.clock_backdrop_image, bmp)
                val (primaryColor, secondaryColor) = WidgetCanvasUtils.resolveWallpaperAdaptiveTextColors(
                    context = context,
                    widgetId = widgetId,
                    fallbackDarkText = darkText,
                )
                views.setTextColor(R.id.clock_widget_time, primaryColor)
                views.setTextColor(R.id.clock_widget_date, secondaryColor)
            } else {
                views.setViewVisibility(R.id.clock_backdrop_image, View.GONE)
                val (primaryColor, secondaryColor) = WidgetCanvasUtils.resolveWallpaperAdaptiveTextColors(
                    context = context,
                    widgetId = widgetId,
                    fallbackDarkText = darkText,
                )
                views.setTextColor(R.id.clock_widget_time, primaryColor)
                views.setTextColor(R.id.clock_widget_date, secondaryColor)
            }

            val alarmIntent = Intent(AlarmClock.ACTION_SHOW_ALARMS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val launchIntent = if (alarmIntent.resolveActivity(context.packageManager) != null) {
                alarmIntent
            } else {
                Intent(AlarmClock.ACTION_SET_ALARM).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                2001,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.clock_widget_root, pendingIntent)
            return views
        }
    }
}
