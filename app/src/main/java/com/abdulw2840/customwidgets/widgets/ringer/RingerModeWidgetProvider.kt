package com.abdulw2840.customwidgets.widgets.ringer

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.RemoteViews
import com.abdulw2840.customwidgets.R
import com.abdulw2840.customwidgets.sync.WidgetSyncJobService
import com.abdulw2840.customwidgets.widgets.WidgetSizeUtils
import com.abdulw2840.customwidgets.widgets.WidgetThemeStyle

/** Base AppWidgetProvider for Color, Monochrome, and Material You Nothing Ringer Mode pills. */
abstract class BaseRingerModeWidgetProvider(
    private val themeStyle: WidgetThemeStyle,
) : AppWidgetProvider() {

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
            appWidgetManager.updateAppWidget(
                id,
                buildRemoteViews(context, id, themeStyle, options, index),
            )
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
            buildRemoteViews(context, appWidgetId, themeStyle, newOptions, index),
        )
    }

    companion object {
        const val ACTION_SET_SILENT = "com.abdulw2840.customwidgets.action.RINGER_SILENT"
        const val ACTION_SET_VIBRATE = "com.abdulw2840.customwidgets.action.RINGER_VIBRATE"
        const val ACTION_SET_SOUND = "com.abdulw2840.customwidgets.action.RINGER_SOUND"

        private val ALL_PROVIDERS = listOf(
            RingerModeWidgetProvider::class.java to WidgetThemeStyle.COLOR,
            RingerModeMonochromeWidgetProvider::class.java to WidgetThemeStyle.MONOCHROME,
            RingerModeMaterialYouWidgetProvider::class.java to WidgetThemeStyle.MATERIAL_YOU,
        )

        fun hasAnyActiveWidgets(context: Context): Boolean {
            val app = context.applicationContext
            val manager = AppWidgetManager.getInstance(app) ?: return false
            return ALL_PROVIDERS.any { (cls, _) ->
                manager.getAppWidgetIds(ComponentName(app, cls)).isNotEmpty()
            }
        }

        fun updateAllActive(context: Context, overrideIndex: Int? = null) {
            val app = context.applicationContext
            val manager = AppWidgetManager.getInstance(app) ?: return
            val index = overrideIndex ?: RingerModeController.getCurrentIndex(app)
            ALL_PROVIDERS.forEach { (cls, style) ->
                val ids = manager.getAppWidgetIds(ComponentName(app, cls))
                ids.forEach { id ->
                    val options = manager.getAppWidgetOptions(id)
                    manager.updateAppWidget(id, buildRemoteViews(app, id, style, options, index))
                }
            }
        }

        private fun buildRemoteViews(
            context: Context,
            widgetId: Int,
            themeStyle: WidgetThemeStyle,
            options: Bundle?,
            activeIndex: Int,
        ): RemoteViews {
            val (boxWidthDp, boxHeightDp) = WidgetSizeUtils.resolveBoxDp(
                context = context,
                options = options,
                defaultWidthDp = 156f,
                defaultHeightDp = 58f,
            )
            val rendered = RingerModePillRenderer.render(
                context = context,
                themeStyle = themeStyle,
                activeIndex = activeIndex,
                boxWidthDp = boxWidthDp,
                boxHeightDp = boxHeightDp,
            )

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

class RingerModeWidgetProvider : BaseRingerModeWidgetProvider(WidgetThemeStyle.COLOR)

class RingerModeMonochromeWidgetProvider :
    BaseRingerModeWidgetProvider(WidgetThemeStyle.MONOCHROME)

class RingerModeMaterialYouWidgetProvider :
    BaseRingerModeWidgetProvider(WidgetThemeStyle.MATERIAL_YOU)
