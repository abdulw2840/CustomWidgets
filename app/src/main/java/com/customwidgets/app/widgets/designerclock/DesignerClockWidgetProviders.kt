package com.customwidgets.app.widgets.designerclock

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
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
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_LOCALE_CHANGED,
            -> updateAllActive(context)
        }
    }

    companion object {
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
        }
    }
}

class DesignerClockWidgetProvider :
    BaseDesignerClockWidgetProvider(WidgetThemeStyle.COLOR)

class DesignerClockMonochromeWidgetProvider :
    BaseDesignerClockWidgetProvider(WidgetThemeStyle.MONOCHROME)

class DesignerClockMaterialYouWidgetProvider :
    BaseDesignerClockWidgetProvider(WidgetThemeStyle.MATERIAL_YOU)
