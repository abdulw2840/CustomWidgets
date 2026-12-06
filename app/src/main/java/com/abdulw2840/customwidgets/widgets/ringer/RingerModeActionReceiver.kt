package com.abdulw2840.customwidgets.widgets.ringer

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * Unexported receiver handling explicit PendingIntent clicks from the widget segments.
 */
class RingerModeActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val targetIndex = when (intent.action) {
            RingerModeWidgetProvider.ACTION_SET_SILENT -> RingerModeController.INDEX_SILENT
            RingerModeWidgetProvider.ACTION_SET_VIBRATE -> RingerModeController.INDEX_VIBRATE
            RingerModeWidgetProvider.ACTION_SET_SOUND -> RingerModeController.INDEX_SOUND
            else -> return
        }

        val currentIndex = RingerModeController.getCurrentIndex(context)
        RingerModeController.performTapHaptic(context, changed = targetIndex != currentIndex)

        // Optimistic immediate redraw for zero-lag tap responsiveness.
        RingerModeWidgetProvider.updateAll(context, overrideIndex = targetIndex)

        val pendingResult = goAsync()
        receiverScope.let { scope ->
            RingerModeController.setModeByIndex(context, targetIndex, scope) { actualIndex ->
                RingerModeWidgetProvider.updateAll(context, overrideIndex = actualIndex)
                pendingResult.finish()
            }
        }
    }

    companion object {
        private val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    }
}
