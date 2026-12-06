package com.abdulw2840.customwidgets.widgets.weather

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import android.widget.RadioGroup
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.abdulw2840.customwidgets.R
import com.abdulw2840.customwidgets.prefs.WidgetPrefs
import com.abdulw2840.customwidgets.sync.WidgetSyncJobService
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Configuration dialog reachable via Launcher Widget Settings or tapping "Set city". */
class WeatherConfigActivity : AppCompatActivity() {

    private var appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID
    private val uiJob = Job()
    private val uiScope = CoroutineScope(uiJob + Dispatchers.Main.immediate)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(RESULT_CANCELED)
        appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID,
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        setContentView(R.layout.activity_weather_config)

        val etCity = findViewById<TextInputEditText>(R.id.et_weather_city)
        val rgUnit = findViewById<RadioGroup>(R.id.rg_weather_unit)
        val rgInterval = findViewById<RadioGroup>(R.id.rg_weather_interval)

        etCity.setText(WidgetPrefs.getWeatherCity(this))
        rgUnit.check(
            if (WidgetPrefs.isWeatherFahrenheit(this)) R.id.rb_unit_f else R.id.rb_unit_c,
        )
        when (WidgetPrefs.getWeatherRefreshMinutes(this)) {
            0 -> rgInterval.check(R.id.rb_int_manual)
            60 -> rgInterval.check(R.id.rb_int_60)
            180 -> rgInterval.check(R.id.rb_int_180)
            else -> rgInterval.check(R.id.rb_int_30)
        }

        fun persistInputs() {
            val oldCity = WidgetPrefs.getWeatherCity(this)
            val newCity = etCity.text?.toString()?.trim().orEmpty()
            val oldUnit = WidgetPrefs.isWeatherFahrenheit(this)
            val newUnit = rgUnit.checkedRadioButtonId == R.id.rb_unit_f

            WidgetPrefs.setWeatherCity(this, newCity)
            WidgetPrefs.setWeatherFahrenheit(this, newUnit)
            val interval = when (rgInterval.checkedRadioButtonId) {
                R.id.rb_int_manual -> 0
                R.id.rb_int_60 -> 60
                R.id.rb_int_180 -> 180
                else -> 30
            }
            WidgetPrefs.setWeatherRefreshMinutes(this, interval)

            if (oldCity != newCity || oldUnit != newUnit) {
                WidgetPrefs.saveCachedWeather(
                    context = this,
                    temp = "",
                    condition = "",
                    resolvedCity = "",
                    code = 0,
                    isDay = true,
                    highTemp = "",
                    lowTemp = "",
                    feelsLike = "",
                    humidity = "",
                    forecastEncoded = "",
                )
            }
            WidgetSyncJobService.syncWeatherSchedule(this)
        }

        findViewById<MaterialButton>(R.id.btn_refresh_weather).setOnClickListener {
            persistInputs()
            Toast.makeText(this, R.string.weather_widget_updating, Toast.LENGTH_SHORT).show()
            uiScope.launch {
                WeatherWidgetUpdater.refreshAll(
                    context = this@WeatherConfigActivity,
                    forceFetch = true,
                    showToastFeedback = true,
                )
            }
        }

        findViewById<MaterialButton>(R.id.btn_save_weather).setOnClickListener {
            persistInputs()
            uiScope.launch {
                WeatherWidgetUpdater.refreshAll(this@WeatherConfigActivity, forceFetch = true)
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

    override fun onDestroy() {
        uiJob.cancel()
        super.onDestroy()
    }
}
