package com.abdulw2840.customwidgets

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import androidx.core.content.ContextCompat
import com.abdulw2840.customwidgets.sync.WidgetSyncJobService
import com.abdulw2840.customwidgets.widgets.boost.BaseBoostWidgetProvider
import com.abdulw2840.customwidgets.widgets.ringer.BaseRingerModeWidgetProvider
import com.abdulw2840.customwidgets.widgets.weather.WeatherWidgetUpdater

/**
 * Registers runtime listeners for live ringer, light/dark, and Monet wallpaper color updates
 * whenever the process is active, and keeps JobScheduler triggers armed.
 */
class CustomWidgetsApp : Application() {

    private val systemChangeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                AudioManager.RINGER_MODE_CHANGED_ACTION -> {
                    BaseRingerModeWidgetProvider.updateAllActive(context)
                }

                Intent.ACTION_CONFIGURATION_CHANGED -> {
                    BaseRingerModeWidgetProvider.updateAllActive(context)
                    WeatherWidgetUpdater.renderAllCached(context)
                    BaseBoostWidgetProvider.updateAllActive(context)
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        val filter = IntentFilter().apply {
            addAction(AudioManager.RINGER_MODE_CHANGED_ACTION)
            addAction(Intent.ACTION_CONFIGURATION_CHANGED)
        }
        ContextCompat.registerReceiver(
            this,
            systemChangeReceiver,
            filter,
            ContextCompat.RECEIVER_EXPORTED,
        )
        WidgetSyncJobService.ensureRingerSyncScheduled(this)
    }
}
