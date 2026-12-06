package com.abdulw2840.customwidgets.widgets.boost

import android.app.ActivityManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.widget.Toast
import com.abdulw2840.customwidgets.R
import com.abdulw2840.customwidgets.prefs.WidgetPrefs
import com.abdulw2840.customwidgets.root.RootRingerManager
import com.abdulw2840.customwidgets.root.RootRingerService
import com.abdulw2840.customwidgets.widgets.PermissionPromptActivity
import com.abdulw2840.customwidgets.widgets.WidgetHaptics
import java.io.File
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Executes cache & memory cleanup across Root and Non-Root modes while driving smooth
 * progress/RAM gauge animations across all active Boost & Clean widgets.
 */
object BoostController {

    data class MemorySnapshot(
        val totalBytes: Long,
        val availBytes: Long,
        val usedPct: Int,
    )

    data class CleanSummary(
        val freedBytes: Long,
        val killedApps: Int,
        val beforePct: Int,
        val afterPct: Int,
        val usedRoot: Boolean,
        val headline: String,
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val runningFlag = AtomicBoolean(false)

    fun readMemory(context: Context): MemorySnapshot {
        val am = context.getSystemService(ActivityManager::class.java)
        val info = ActivityManager.MemoryInfo()
        if (am != null) {
            am.getMemoryInfo(info)
        }
        val total = info.totalMem.coerceAtLeast(1L)
        val avail = info.availMem.coerceIn(0L, total)
        val usedPct = (((total - avail).toFloat() / total.toFloat()) * 100f)
            .roundToInt()
            .coerceIn(1, 99)
        return MemorySnapshot(totalBytes = total, availBytes = avail, usedPct = usedPct)
    }

    fun formatSizeShort(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L)
        val gb = safe / (1024f * 1024f * 1024f)
        if (gb >= 1f) return String.format(Locale.US, "%.1f GB", gb)
        val mb = safe / (1024f * 1024f)
        if (mb >= 1f) return String.format(Locale.US, "%.0f MB", mb)
        val kb = (safe / 1024f).roundToInt()
        return "$kb KB"
    }

    fun runBoostWithAnimation(context: Context, onFinished: (() -> Unit)? = null) {
        val app = context.applicationContext
        if (!runningFlag.compareAndSet(false, true)) {
            onFinished?.invoke()
            return
        }

        WidgetHaptics.tap(app, strong = true)
        val before = readMemory(app)

        scope.launch {
            try {
                val cleanDeferred = async(Dispatchers.IO) {
                    performCleanAndBoost(app, before)
                }

                // Animate spinning sweep + Nothing dot pulse while clean runs
                var sweep = 0f
                var step = 0
                while (!cleanDeferred.isCompleted && step < 16) {
                    sweep = (sweep + 64f) % 360f
                    val pulse = (step % 5) / 5f
                    BaseBoostWidgetProvider.updateAllActive(
                        context = app,
                        displayPct = before.usedPct,
                        isCleaning = true,
                        sweepAngle = sweep,
                        haloProgress = pulse,
                        pressScale = if (step == 0) 0.96f else 1f,
                        headlineOverride = app.getString(R.string.boost_cleaning),
                        maxDimPx = 760,
                    )
                    step++
                    delay(70L)
                }

                // Ensure at least a brief visual clean burst even when very fast
                if (step < 4) {
                    for (i in step until 4) {
                        sweep = (sweep + 72f) % 360f
                        BaseBoostWidgetProvider.updateAllActive(
                            context = app,
                            displayPct = before.usedPct,
                            isCleaning = true,
                            sweepAngle = sweep,
                            haloProgress = i / 4f,
                            pressScale = if (i == 0) 0.96f else 1f,
                            headlineOverride = app.getString(R.string.boost_cleaning),
                            maxDimPx = 760,
                        )
                        delay(65L)
                    }
                }

                val summary = cleanDeferred.await()
                WidgetPrefs.saveBoostSummary(app, summary.headline, System.currentTimeMillis())
                WidgetHaptics.complete(app)

                // Smoothly drop RAM percentage ring from beforePct -> afterPct
                val settleSteps = floatArrayOf(0.25f, 0.55f, 0.82f, 1.0f)
                for (t in settleSteps) {
                    val interpPct = (summary.beforePct + (summary.afterPct - summary.beforePct) * t)
                        .roundToInt()
                    BaseBoostWidgetProvider.updateAllActive(
                        context = app,
                        displayPct = interpPct,
                        isCleaning = false,
                        sweepAngle = 0f,
                        haloProgress = t,
                        pressScale = 1f,
                        headlineOverride = summary.headline,
                        maxDimPx = if (t < 1f) 760 else 1100,
                    )
                    if (t < 1f) delay(55L)
                }

                val toastMsg = if (summary.freedBytes > 0L) {
                    app.getString(R.string.boost_toast_freed, summary.headline)
                } else {
                    summary.headline
                }
                Toast.makeText(app, toastMsg, Toast.LENGTH_SHORT).show()

                // Return to calm live RAM view after showing the freed badge cleanly
                delay(3200L)
                BaseBoostWidgetProvider.updateAllActive(app)
            } finally {
                runningFlag.set(false)
                onFinished?.invoke()
            }
        }
    }

    private suspend fun performCleanAndBoost(
        context: Context,
        before: MemorySnapshot,
    ): CleanSummary {
        val rootManager = RootRingerManager.get(context)
        val tryRoot = WidgetPrefs.wasRootKnownGranted(context) ||
            rootManager.getCachedRootState() == true ||
            !WidgetPrefs.isBoostNonRootPromptDismissed(context)

        if (tryRoot) {
            val bundle = rootManager.cleanJunkAndBoost()
            if (bundle != null) {
                val freedCache = bundle.getLong(RootRingerService.KEY_FREED_CACHE_BYTES, 0L)
                val freedRamBytes = bundle.getLong(RootRingerService.KEY_FREED_RAM_KB, 0L) * 1024L
                val totalFreed = freedCache + freedRamBytes
                val after = readMemory(context)
                val headline = if (totalFreed >= 512 * 1024L) {
                    context.getString(R.string.boost_freed_label, formatSizeShort(totalFreed))
                } else {
                    context.getString(R.string.boost_optimized)
                }
                return CleanSummary(
                    freedBytes = totalFreed,
                    killedApps = bundle.getInt(RootRingerService.KEY_KILLED_PROCESSES, 0),
                    beforePct = before.usedPct,
                    afterPct = after.usedPct,
                    usedRoot = true,
                    headline = headline,
                )
            }
        }

        // Non-root fallback: clear own caches, kill background processes, suggest GC
        var freedLocal = deleteDirContents(context.cacheDir) + deleteDirContents(context.codeCacheDir)
        context.externalCacheDir?.let { freedLocal += deleteDirContents(it) }

        val killed = killSafeBackgroundProcesses(context)
        runCatching { Runtime.getRuntime().gc() }
        val after = readMemory(context)
        val freedRam = (after.availBytes - before.availBytes).coerceAtLeast(0L)
        val totalFreed = freedLocal + freedRam

        val headline = when {
            totalFreed >= 1024 * 1024L ->
                context.getString(R.string.boost_freed_label, formatSizeShort(totalFreed))
            killed > 0 ->
                context.getString(R.string.boost_trimmed_apps, killed)
            else ->
                context.getString(R.string.boost_optimized)
        }
        return CleanSummary(
            freedBytes = totalFreed,
            killedApps = killed,
            beforePct = before.usedPct,
            afterPct = after.usedPct,
            usedRoot = false,
            headline = headline,
        )
    }

    private fun killSafeBackgroundProcesses(context: Context): Int {
        val am = context.getSystemService(ActivityManager::class.java) ?: return 0
        val ownPkg = context.packageName
        val targets = linkedSetOf<String>()

        if (PermissionPromptActivity.hasUsageStatsPermission(context)) {
            val usm = context.getSystemService(UsageStatsManager::class.java)
            val now = System.currentTimeMillis()
            val stats = usm?.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, now - 6 * 3600_000L, now)
            stats?.forEach { stat ->
                val pkg = stat.packageName
                if (pkg != ownPkg && !pkg.startsWith("com.android.systemui")) {
                    targets.add(pkg)
                }
            }
        }

        if (targets.isEmpty()) {
            val pm = context.packageManager
            val apps = runCatching {
                pm.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0))
            }.getOrElse {
                @Suppress("DEPRECATION")
                pm.getInstalledApplications(0)
            }
            apps.forEach { info ->
                val isSystem = (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                if (!isSystem && info.packageName != ownPkg && !info.packageName.startsWith("ai.antigem")) {
                    targets.add(info.packageName)
                }
            }
        }

        var count = 0
        targets.take(40).forEach { pkg ->
            runCatching {
                am.killBackgroundProcesses(pkg)
                count++
            }
        }
        return count
    }

    private fun deleteDirContents(dir: File?): Long {
        if (dir == null || !dir.isDirectory) return 0L
        var freed = 0L
        dir.listFiles()?.forEach { f ->
            if (f.isDirectory) {
                freed += deleteDirContents(f)
                f.delete()
            } else {
                val len = f.length()
                if (f.delete()) freed += len
            }
        }
        return freed
    }
}
