package com.abdulw2840.customwidgets

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import androidx.core.content.ContextCompat
import com.abdulw2840.customwidgets.sync.WidgetSyncJobService
import com.abdulw2840.customwidgets.widgets.ringer.RingerModeWidgetProvider

/**
 * Registers runtime listeners for live ringer and light/dark configuration changes
 * whenever the process is active, and keeps JobScheduler triggers armed.
 */
class CustomWidgetsApp : Application() {

    private val systemChangeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                AudioManager.RINGER_MODE_CHANGED_ACTION,
                Intent.ACTION_CONFIGURATION_CHANGED -> {
                    RingerModeWidgetProvider.updateAll(context)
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
