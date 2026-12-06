package com.abdulw2840.customwidgets.widgets.ringer

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.widget.RemoteViews
import com.abdulw2840.customwidgets.R
import com.abdulw2840.customwidgets.sync.WidgetSyncJobService

/** Nothing OS Ringer Mode Pill AppWidgetProvider. */
class RingerModeWidgetProvider : AppWidgetProvider() {

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetSyncJobService.ensureRingerSyncScheduled(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        WidgetSyncJobService.ensureRingerSyncScheduled(context)
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        WidgetSyncJobService.ensureRingerSyncScheduled(context)
        val index = RingerModeController.getCurrentIndex(context)
        appWidgetIds.forEach { id ->
            val options = appWidgetManager.getAppWidgetOptions(id)
            appWidgetManager.updateAppWidget(id, buildRemoteViews(context, id, options, index))
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        val index = RingerModeController.getCurrentIndex(context)
        appWidgetManager.updateAppWidget(
            appWidgetId,
            buildRemoteViews(context, appWidgetId, newOptions, index),
        )
    }

    companion object {
        const val ACTION_SET_SILENT = "com.abdulw2840.customwidgets.action.RINGER_SILENT"
        const val ACTION_SET_VIBRATE = "com.abdulw2840.customwidgets.action.RINGER_VIBRATE"
        const val ACTION_SET_SOUND = "com.abdulw2840.customwidgets.action.RINGER_SOUND"

        fun updateAll(context: Context, overrideIndex: Int? = null) {
            val app = context.applicationContext
            val manager = AppWidgetManager.getInstance(app) ?: return
            val ids = manager.getAppWidgetIds(
                ComponentName(app, RingerModeWidgetProvider::class.java),
            )
            if (ids.isEmpty()) return
            val index = overrideIndex ?: RingerModeController.getCurrentIndex(app)
            ids.forEach { id ->
                val options = manager.getAppWidgetOptions(id)
                manager.updateAppWidget(id, buildRemoteViews(app, id, options, index))
            }
        }

        fun buildRemoteViews(
            context: Context,
            widgetId: Int,
            options: Bundle?,
            activeIndex: Int,
        ): RemoteViews {
            val (boxWidthDp, boxHeightDp) = resolveWidgetBoxDp(context, options)
            val rendered = RingerModePillRenderer.render(context, activeIndex, boxWidthDp, boxHeightDp)

            val views = RemoteViews(context.packageName, R.layout.ringer_mode_widget)
            views.setImageViewBitmap(R.id.ringer_pill_canvas, rendered.bitmap)
            views.setViewPadding(
                R.id.ringer_touch_overlay,
                rendered.pillLeftPx,
                rendered.pillTopPx,
                rendered.pillRightPadPx,
                rendered.pillBottomPadPx,
            )

            views.setOnClickPendingIntent(
                R.id.btn_ringer_silent,
                clickIntent(context, ACTION_SET_SILENT, widgetId * 10 + 1),
            )
            views.setOnClickPendingIntent(
                R.id.btn_ringer_vibrate,
                clickIntent(context, ACTION_SET_VIBRATE, widgetId * 10 + 2),
            )
            views.setOnClickPendingIntent(
                R.id.btn_ringer_sound,
                clickIntent(context, ACTION_SET_SOUND, widgetId * 10 + 3),
            )
            return views
        }

        private fun resolveWidgetBoxDp(context: Context, options: Bundle?): Pair<Float, Float> {
            val isLandscape = context.resources.configuration.orientation ==
                Configuration.ORIENTATION_LANDSCAPE
            val minW = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0) ?: 0
            val maxW = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0) ?: 0
            val minH = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0) ?: 0
            val maxH = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0) ?: 0

            val widthDp = (if (isLandscape && maxW > 0) maxW else minW).takeIf { it > 0 } ?: 196
            val heightDp = (if (isLandscape && minH > 0) minH else maxH).takeIf { it > 0 } ?: 64
            return widthDp.toFloat() to heightDp.toFloat()
        }

        private fun clickIntent(
            context: Context,
            action: String,
            requestCode: Int,
        ): PendingIntent {
            val intent = Intent(context, RingerModeActionReceiver::class.java).apply {
                this.action = action
            }
            return PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
    }
}
