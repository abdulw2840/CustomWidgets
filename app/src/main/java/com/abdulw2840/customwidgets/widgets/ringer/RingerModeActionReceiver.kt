package com.abdulw2840.customwidgets.widgets.ringer

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * Unexported receiver handling explicit PendingIntent clicks from all 3 Ringer widget variants.
 */
class RingerModeActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val targetIndex = when (intent.action) {
            BaseRingerModeWidgetProvider.ACTION_SET_SILENT -> RingerModeController.INDEX_SILENT
            BaseRingerModeWidgetProvider.ACTION_SET_VIBRATE -> RingerModeController.INDEX_VIBRATE
            BaseRingerModeWidgetProvider.ACTION_SET_SOUND -> RingerModeController.INDEX_SOUND
            else -> return
        }

        val currentIndex = RingerModeController.getCurrentIndex(context)
        RingerModeController.performTapHaptic(context, changed = targetIndex != currentIndex)

        // Optimistic immediate redraw across Color, Monochrome, and Material You instances.
        BaseRingerModeWidgetProvider.updateAllActive(context, overrideIndex = targetIndex)

        val pendingResult = goAsync()
        RingerModeController.setModeByIndex(context, targetIndex, receiverScope) { actualIndex ->
            BaseRingerModeWidgetProvider.updateAllActive(context, overrideIndex = actualIndex)
            pendingResult.finish()
        }
    }

    companion object {
        private val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    }
}
