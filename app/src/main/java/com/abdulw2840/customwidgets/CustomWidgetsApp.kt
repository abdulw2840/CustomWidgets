package com.abdulw2840.customwidgets

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import com.abdulw2840.customwidgets.prefs.WidgetPrefs
import com.abdulw2840.customwidgets.sync.WidgetSyncJobService
import com.abdulw2840.customwidgets.widgets.WidgetRenderExecutor
import com.abdulw2840.customwidgets.widgets.boost.BaseBoostWidgetProvider
import com.abdulw2840.customwidgets.widgets.focus.BaseFocusTimerWidgetProvider
import com.abdulw2840.customwidgets.widgets.ringer.BaseRingerModeWidgetProvider
import com.abdulw2840.customwidgets.widgets.toggles.BaseQuickTogglesWidgetProvider
import com.abdulw2840.customwidgets.widgets.vitals.BaseVitalsWidgetProvider
import com.abdulw2840.customwidgets.widgets.weather.WeatherWidgetUpdater

/**
 * Registers runtime listeners for live ringer, torch, power, light/dark, and Monet wallpaper
 * updates while the process is active, and keeps JobScheduler triggers armed.
 */
class CustomWidgetsApp : Application() {

    private val mainHandler = Handler(Looper.getMainLooper())

    private val systemChangeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                AudioManager.RINGER_MODE_CHANGED_ACTION -> {
                    WidgetRenderExecutor.launchRender {
                        BaseRingerModeWidgetProvider.updateAllActive(applicationContext)
                    }
                }

                Intent.ACTION_POWER_CONNECTED,
                Intent.ACTION_POWER_DISCONNECTED,
                Intent.ACTION_USER_PRESENT -> {
                    WidgetRenderExecutor.launchRender {
                        BaseVitalsWidgetProvider.updateAllActive(applicationContext)
                    }
                }

                Intent.ACTION_CONFIGURATION_CHANGED -> {
                    WidgetRenderExecutor.launchRender {
                        BaseRingerModeWidgetProvider.updateAllActive(applicationContext)
                        WeatherWidgetUpdater.renderAllCached(applicationContext)
                        BaseBoostWidgetProvider.updateAllActive(applicationContext)
                        BaseVitalsWidgetProvider.updateAllActive(applicationContext)
                        BaseQuickTogglesWidgetProvider.updateAllActive(applicationContext)
                        BaseFocusTimerWidgetProvider.updateAllActive(applicationContext)
                    }
                }
            }
        }
    }

    private val torchCallback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            if (WidgetPrefs.isTorchCachedOn(applicationContext) != enabled) {
                WidgetPrefs.setTorchCachedOn(applicationContext, enabled)
                if (BaseQuickTogglesWidgetProvider.hasAnyActiveWidgets(applicationContext)) {
                    WidgetRenderExecutor.launchRender {
                        BaseQuickTogglesWidgetProvider.updateAllActive(applicationContext)
                    }
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        val filter = IntentFilter().apply {
            addAction(AudioManager.RINGER_MODE_CHANGED_ACTION)
            addAction(Intent.ACTION_CONFIGURATION_CHANGED)
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        ContextCompat.registerReceiver(
            this,
            systemChangeReceiver,
            filter,
            ContextCompat.RECEIVER_EXPORTED,
        )
        runCatching {
            getSystemService(CameraManager::class.java)
                ?.registerTorchCallback(torchCallback, mainHandler)
        }
        WidgetSyncJobService.ensureRingerSyncScheduled(this)
        WidgetSyncJobService.syncTogglesSchedule(this)
    }
}
