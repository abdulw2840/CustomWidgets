package com.abdulw2840.customwidgets.widgets.ringer

import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.widget.Toast
import com.abdulw2840.customwidgets.R
import com.abdulw2840.customwidgets.prefs.WidgetPrefs
import com.abdulw2840.customwidgets.root.RootRingerManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Switches the system ringer mode cleanly between Silent (0), Vibrate (1), and Sound (2)
 * without triggering Do Not Disturb (zen_mode) on rooted devices.
 */
object RingerModeController {

    const val INDEX_SILENT = 0
    const val INDEX_VIBRATE = 1
    const val INDEX_SOUND = 2

    fun indexToRingerMode(index: Int): Int = when (index.coerceIn(0, 2)) {
        INDEX_SILENT -> AudioManager.RINGER_MODE_SILENT
        INDEX_VIBRATE -> AudioManager.RINGER_MODE_VIBRATE
        else -> AudioManager.RINGER_MODE_NORMAL
    }

    fun ringerModeToIndex(ringerMode: Int): Int = when (ringerMode) {
        AudioManager.RINGER_MODE_SILENT -> INDEX_SILENT
        AudioManager.RINGER_MODE_VIBRATE -> INDEX_VIBRATE
        else -> INDEX_SOUND
    }

    fun getCurrentIndex(context: Context): Int {
        val am = context.getSystemService(AudioManager::class.java) ?: return INDEX_SOUND
        return ringerModeToIndex(am.ringerMode)
    }

    fun performTapHaptic(context: Context, changed: Boolean) {
        if (!WidgetPrefs.isRingerHapticsEnabled(context)) return
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Vibrator::class.java)
            } ?: return
            if (!vibrator.hasVibrator()) return
            val effect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                VibrationEffect.createPredefined(
                    if (changed) VibrationEffect.EFFECT_CLICK else VibrationEffect.EFFECT_TICK,
                )
            } else {
                VibrationEffect.createOneShot(if (changed) 14L else 8L, VibrationEffect.DEFAULT_AMPLITUDE)
            }
            vibrator.vibrate(effect)
        }
    }

    fun setModeByIndex(
        context: Context,
        targetIndex: Int,
        scope: CoroutineScope,
        onApplied: (actualIndex: Int) -> Unit,
    ) {
        val appContext = context.applicationContext
        val targetMode = indexToRingerMode(targetIndex)
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                applyRingerModeWithoutDnd(appContext, targetMode)
            }
            if (!result.succeeded && result.showNeedsRootOrAccessToast) {
                Toast.makeText(
                    appContext,
                    R.string.ringer_mode_dnd_permission_needed,
                    Toast.LENGTH_SHORT,
                ).show()
            }
            onApplied(ringerModeToIndex(result.actualMode))
        }
    }

    private data class ApplyResult(
        val succeeded: Boolean,
        val actualMode: Int,
        val showNeedsRootOrAccessToast: Boolean,
    )

    private suspend fun applyRingerModeWithoutDnd(context: Context, targetMode: Int): ApplyResult {
        val am = context.getSystemService(AudioManager::class.java)
            ?: return ApplyResult(false, AudioManager.RINGER_MODE_NORMAL, false)

        if (am.ringerMode == targetMode) {
            return ApplyResult(true, targetMode, false)
        }

        // Primary path: UID-0 RootService calls setRingerModeInternal without triggering zen_mode.
        val rootManager = RootRingerManager.get(context)
        if (rootManager.isAvailable()) {
            val applied = rootManager.setRingerModeInternal(targetMode)
            if (applied) {
                if (am.ringerMode != targetMode) {
                    delay(35L)
                }
                return ApplyResult(true, am.ringerMode, false)
            }
            if (am.ringerMode == targetMode) {
                return ApplyResult(true, targetMode, false)
            }
        }

        // Non-root safe path for Vibrate & Sound (neither enables DND).
        if (targetMode != AudioManager.RINGER_MODE_SILENT) {
            runCatching { am.ringerMode = targetMode }
            return ApplyResult(am.ringerMode == targetMode, am.ringerMode, false)
        }

        // Non-root Silent attempt via in-process reflective internal call.
        val silentAppliedInternally = tryInProcessInternalMode(am, AudioManager.RINGER_MODE_SILENT) &&
            !isZenModeEnabled(context) &&
            am.ringerMode == AudioManager.RINGER_MODE_SILENT
        if (silentAppliedInternally) {
            return ApplyResult(true, am.ringerMode, false)
        }

        // Fallback if Notification Policy access was granted manually by the user.
        val nm = context.getSystemService(NotificationManager::class.java)
        if (nm != null && nm.isNotificationPolicyAccessGranted) {
            val wasZen = isZenModeEnabled(context)
            runCatching { am.ringerMode = AudioManager.RINGER_MODE_SILENT }
            if (am.ringerMode == AudioManager.RINGER_MODE_SILENT && (!isZenModeEnabled(context) || wasZen)) {
                return ApplyResult(true, am.ringerMode, false)
            }
        }

        return ApplyResult(
            succeeded = false,
            actualMode = am.ringerMode,
            showNeedsRootOrAccessToast = true,
        )
    }

    private fun tryInProcessInternalMode(am: AudioManager, mode: Int): Boolean {
        return try {
            val method = AudioManager::class.java.getMethod(
                "setRingerModeInternal",
                Int::class.javaPrimitiveType,
            )
            method.invoke(am, mode)
            am.ringerMode == mode
        } catch (_: Throwable) {
            false
        }
    }

    private fun isZenModeEnabled(context: Context): Boolean {
        return try {
            Settings.Global.getInt(context.contentResolver, "zen_mode", 0) != 0
        } catch (_: Throwable) {
            false
        }
    }
}
