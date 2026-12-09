package com.customwidgets.app.widgets.calculator

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.customwidgets.app.R
import com.google.android.material.button.MaterialButton
import com.google.android.material.materialswitch.MaterialSwitch

/**
 * Material 3 configuration dialog for Calculator (Material You) widget.
 */
class CalculatorConfigActivity : AppCompatActivity() {

    private var widgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(RESULT_CANCELED)
        setContentView(R.layout.activity_calculator_config)

        widgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        val switchHaptics = findViewById<MaterialSwitch>(R.id.switch_calc_haptics)
        val btnClear = findViewById<MaterialButton>(R.id.btn_calc_clear)
        val btnSave = findViewById<MaterialButton>(R.id.btn_calc_save)

        switchHaptics.isChecked = CalculatorWidgetProvider.isHapticsEnabled(this, widgetId)

        btnClear.setOnClickListener {
            CalculatorWidgetProvider.clearDisplay(this, widgetId)
            Toast.makeText(this, R.string.calc_display_cleared, Toast.LENGTH_SHORT).show()
        }

        btnSave.setOnClickListener {
            CalculatorWidgetProvider.setHapticsEnabled(this, widgetId, switchHaptics.isChecked)
            CalculatorWidgetProvider.updateWidget(
                this,
                AppWidgetManager.getInstance(this),
                widgetId
            )
            val resultIntent = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
            setResult(RESULT_OK, resultIntent)
            finish()
        }
    }
}
