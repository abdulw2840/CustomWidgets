package com.abdulw2840.customwidgets.widgets.clock

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.provider.AlarmClock
import android.view.View
import android.widget.RemoteViews
import com.abdulw2840.customwidgets.R
import com.abdulw2840.customwidgets.prefs.WidgetPrefs

/** Google Sans Flex clock & date widget ported from Lawnchair-Root (commit b87a0dd). */
class ClockWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        appWidgetIds.forEach { appWidgetId ->
            appWidgetManager.updateAppWidget(appWidgetId, buildRemoteViews(context))
        }
    }

    companion object {
        fun updateAll(context: Context) {
            val app = context.applicationContext
            val manager = AppWidgetManager.getInstance(app) ?: return
            val ids = manager.getAppWidgetIds(
                ComponentName(app, ClockWidgetProvider::class.java),
            )
            if (ids.isEmpty()) return
            val views = buildRemoteViews(app)
            ids.forEach { id -> manager.updateAppWidget(id, views) }
        }

        private fun buildRemoteViews(context: Context): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.clock_widget)
            val showDate = WidgetPrefs.isClockShowDate(context)
            val darkText = WidgetPrefs.isClockDarkText(context)

            views.setViewVisibility(
                R.id.clock_widget_date,
                if (showDate) View.VISIBLE else View.GONE,
            )
            val primaryColor = if (darkText) Color.rgb(24, 25, 29) else Color.WHITE
            val secondaryColor = if (darkText) Color.argb(220, 24, 25, 29) else Color.argb(230, 255, 255, 255)
            views.setTextColor(R.id.clock_widget_time, primaryColor)
            views.setTextColor(R.id.clock_widget_date, secondaryColor)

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
