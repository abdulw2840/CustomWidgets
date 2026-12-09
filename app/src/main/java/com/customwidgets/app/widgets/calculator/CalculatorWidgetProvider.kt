package com.customwidgets.app.widgets.calculator

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.customwidgets.app.R
import com.customwidgets.app.widgets.WidgetHaptics
import com.customwidgets.app.widgets.WidgetMaterialYouPalette

/**
 * Pure Material You 3 Expressive interactive Calculator widget.
 */
class CalculatorWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (widgetId in appWidgetIds) {
            updateWidget(context, appWidgetManager, widgetId)
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
        for (id in appWidgetIds) {
            prefs.remove(keyExpr(id))
                .remove(keyDisplay(id))
                .remove(keyEval(id))
                .remove(keyErr(id))
                .remove(keyHaptics(id))
        }
        prefs.apply()
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action != ACTION_PRESS_KEY) return

        val widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val key = intent.getStringExtra(EXTRA_KEY) ?: return
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getBoolean(keyHaptics(widgetId), true)) {
            WidgetHaptics.tap(context, strong = (key == "=" || key == "AC"))
        }

        val current = loadState(prefs, widgetId)
        val next = CalculatorEngine.pressKey(current, key)
        saveState(prefs, widgetId, next)

        updateWidget(context, AppWidgetManager.getInstance(context), widgetId)
    }

    companion object {
        private const val PREFS_NAME = "calculator_widget_prefs"
        const val ACTION_PRESS_KEY = "com.customwidgets.app.ACTION_CALC_KEY"
        private const val EXTRA_KEY = "calc_key"

        private val BUTTON_KEYS = listOf(
            R.id.calc_btn_ac to "AC",
            R.id.calc_btn_bksp to "BKSP",
            R.id.calc_btn_pct to "PCT",
            R.id.calc_btn_div to "/",
            R.id.calc_btn_7 to "7",
            R.id.calc_btn_8 to "8",
            R.id.calc_btn_9 to "9",
            R.id.calc_btn_mul to "*",
            R.id.calc_btn_4 to "4",
            R.id.calc_btn_5 to "5",
            R.id.calc_btn_6 to "6",
            R.id.calc_btn_sub to "-",
            R.id.calc_btn_1 to "1",
            R.id.calc_btn_2 to "2",
            R.id.calc_btn_3 to "3",
            R.id.calc_btn_add to "+",
            R.id.calc_btn_0 to "0",
            R.id.calc_btn_dot to ".",
            R.id.calc_btn_eq to "="
        )

        private fun keyExpr(id: Int) = "expr_$id"
        private fun keyDisplay(id: Int) = "disp_$id"
        private fun keyEval(id: Int) = "eval_$id"
        private fun keyErr(id: Int) = "err_$id"
        fun keyHaptics(id: Int) = "haptics_$id"

        fun loadState(prefs: android.content.SharedPreferences, id: Int): CalculatorEngine.State {
            return CalculatorEngine.State(
                expression = prefs.getString(keyExpr(id), "") ?: "",
                display = prefs.getString(keyDisplay(id), "0") ?: "0",
                justEvaluated = prefs.getBoolean(keyEval(id), false),
                isError = prefs.getBoolean(keyErr(id), false)
            )
        }

        fun saveState(prefs: android.content.SharedPreferences, id: Int, state: CalculatorEngine.State) {
            prefs.edit()
                .putString(keyExpr(id), state.expression)
                .putString(keyDisplay(id), state.display)
                .putBoolean(keyEval(id), state.justEvaluated)
                .putBoolean(keyErr(id), state.isError)
                .apply()
        }

        fun clearDisplay(context: Context, widgetId: Int) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            saveState(prefs, widgetId, CalculatorEngine.State())
        }

        fun isHapticsEnabled(context: Context, widgetId: Int): Boolean {
            return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(keyHaptics(widgetId), true)
        }

        fun setHapticsEnabled(context: Context, widgetId: Int, enabled: Boolean) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                .putBoolean(keyHaptics(widgetId), enabled)
                .apply()
        }

        fun updateAllActive(context: Context) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, CalculatorWidgetProvider::class.java))
            for (id in ids) {
                updateWidget(context, mgr, id)
            }
        }

        fun updateWidget(context: Context, appWidgetManager: AppWidgetManager, widgetId: Int) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val state = loadState(prefs, widgetId)
            val palette = WidgetMaterialYouPalette.resolve(context)

            val rv = RemoteViews(context.packageName, R.layout.calculator_widget)
            val exprShown = if (state.justEvaluated) "" else CalculatorEngine.formatDisplayExpr(state.expression)
            rv.setTextViewText(R.id.calc_expr, exprShown)
            rv.setTextViewText(R.id.calc_display, state.display)
            rv.setTextColor(R.id.calc_expr, palette.onSurfaceVariant)
            rv.setTextColor(R.id.calc_display, if (state.isError) palette.tertiary else palette.onSurface)

            BUTTON_KEYS.forEachIndexed { index, (viewId, key) ->
                val intent = Intent(context, CalculatorWidgetProvider::class.java).apply {
                    action = ACTION_PRESS_KEY
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                    putExtra(EXTRA_KEY, key)
                }
                val pi = PendingIntent.getBroadcast(
                    context,
                    widgetId * 32 + index,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                rv.setOnClickPendingIntent(viewId, pi)
            }

            appWidgetManager.updateAppWidget(widgetId, rv)
        }
    }
}
