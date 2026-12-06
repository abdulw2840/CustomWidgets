package com.abdulw2840.customwidgets.widgets.ringer

import android.app.NotificationManager
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.RadioGroup
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import com.abdulw2840.customwidgets.R
import com.abdulw2840.customwidgets.prefs.WidgetPrefs
import com.abdulw2840.customwidgets.root.RootRingerManager
import com.abdulw2840.customwidgets.widgets.boost.BaseBoostWidgetProvider
import com.abdulw2840.customwidgets.widgets.weather.WeatherWidgetUpdater
import com.google.android.material.button.MaterialButton
import com.google.android.material.materialswitch.MaterialSwitch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Widget configuration screen reachable via launcher Widget Settings (not App Drawer). */
class RingerModeConfigActivity : AppCompatActivity() {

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

        setContentView(R.layout.activity_ringer_config)

        val rgTheme = findViewById<RadioGroup>(R.id.rg_ringer_theme)
        when (WidgetPrefs.getRingerTheme(this)) {
            WidgetPrefs.THEME_LIGHT -> rgTheme.check(R.id.rb_theme_light)
            WidgetPrefs.THEME_DARK -> rgTheme.check(R.id.rb_theme_dark)
            else -> rgTheme.check(R.id.rb_theme_auto)
        }

        val switchHaptics = findViewById<MaterialSwitch>(R.id.switch_ringer_haptics)
        switchHaptics.isChecked = WidgetPrefs.isRingerHapticsEnabled(this)

        val tvRootStatus = findViewById<TextView>(R.id.tv_root_status)
        fun updateStatusLabel() {
            val nm = getSystemService(NotificationManager::class.java)
            val dndGranted = nm?.isNotificationPolicyAccessGranted == true
            val rootKnown = WidgetPrefs.wasRootKnownGranted(this) ||
                RootRingerManager.get(this).getCachedRootState() == true
            val statusText = when {
                rootKnown -> getString(R.string.ringer_root_granted)
                dndGranted -> getString(R.string.ringer_dnd_granted_status)
                else -> getString(R.string.ringer_root_unavailable)
            }
            tvRootStatus.text = getString(R.string.ringer_config_root_status, statusText)
        }
        updateStatusLabel()

        findViewById<MaterialButton>(R.id.btn_verify_root).setOnClickListener {
            uiScope.launch {
                RootRingerManager.get(this@RingerModeConfigActivity).requestOrCheckRoot()
                if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                    updateStatusLabel()
                    BaseRingerModeWidgetProvider.updateAllActive(this@RingerModeConfigActivity)
                }
            }
        }

        findViewById<MaterialButton>(R.id.btn_dnd_access).setOnClickListener {
            runCatching {
                startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
            }
        }

        findViewById<MaterialButton>(R.id.btn_save_ringer).setOnClickListener {
            val mode = when (rgTheme.checkedRadioButtonId) {
                R.id.rb_theme_light -> WidgetPrefs.THEME_LIGHT
                R.id.rb_theme_dark -> WidgetPrefs.THEME_DARK
                else -> WidgetPrefs.THEME_AUTO
            }
            WidgetPrefs.setRingerTheme(this, mode)
            WidgetPrefs.setRingerHapticsEnabled(this, switchHaptics.isChecked)

            BaseRingerModeWidgetProvider.updateAllActive(this)
            WeatherWidgetUpdater.renderAllCached(this)
            BaseBoostWidgetProvider.updateAllActive(this)
            if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                setResult(
                    RESULT_OK,
                    Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId),
                )
            }
            finish()
        }
    }

    override fun onResume() {
        super.onResume()
        BaseRingerModeWidgetProvider.updateAllActive(this)
    }

    override fun onDestroy() {
        uiJob.cancel()
        super.onDestroy()
    }
}
