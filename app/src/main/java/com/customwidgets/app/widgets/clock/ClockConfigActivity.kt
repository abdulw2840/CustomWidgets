package com.customwidgets.app.widgets.clock

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.customwidgets.app.R
import com.customwidgets.app.prefs.WidgetPrefs
import com.customwidgets.app.widgets.WidgetAppearanceHelper
import com.customwidgets.app.widgets.WidgetRenderExecutor
import com.google.android.material.button.MaterialButton
import com.google.android.material.materialswitch.MaterialSwitch

/** Widget configuration screen for Google Sans Clock reachable via launcher Widget Settings. */
class ClockConfigActivity : AppCompatActivity() {

    private var appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(RESULT_CANCELED)
        appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID,
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        setContentView(R.layout.activity_clock_config)

        val switchDate = findViewById<MaterialSwitch>(R.id.switch_clock_date)
        val switchDark = findViewById<MaterialSwitch>(R.id.switch_clock_dark_text)
        switchDate.isChecked = WidgetPrefs.isClockShowDate(this)
        switchDark.isChecked = WidgetPrefs.isClockDarkText(this)
        val appearance = WidgetAppearanceHelper.bind(this, appWidgetId)

        findViewById<MaterialButton>(R.id.btn_save_clock).setOnClickListener {
            WidgetPrefs.setClockShowDate(this, switchDate.isChecked)
            WidgetPrefs.setClockDarkText(this, switchDark.isChecked)
            WidgetAppearanceHelper.save(this, appearance)
            if (appearance.switchApplyAll.isChecked) {
                WidgetRenderExecutor.launchRender {
                    WidgetAppearanceHelper.refreshAllWidgets(applicationContext)
                }
            } else {
                ClockWidgetProvider.updateAll(this)
            }
            if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                setResult(
                    RESULT_OK,
                    Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId),
                )
            }
            finish()
        }
    }
}
