package com.abdulw2840.customwidgets.sync

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.provider.Settings
import com.abdulw2840.customwidgets.prefs.WidgetPrefs
import com.abdulw2840.customwidgets.widgets.ringer.BaseRingerModeWidgetProvider
import com.abdulw2840.customwidgets.widgets.weather.WeatherWidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Notification-free background sync:
 * - Job [JOB_RINGER_URI]: wakes on Settings mode_ringer/zen_mode changes so hardware volume
 *   keys & Quick Settings keep all 3 Ringer widgets synced even after process death.
 * - Job [JOB_WEATHER_PERIODIC]: periodically refreshes Open-Meteo weather when active.
 */
class WidgetSyncJobService : JobService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onStartJob(params: JobParameters): Boolean {
        return when (params.jobId) {
            JOB_RINGER_URI -> {
                BaseRingerModeWidgetProvider.updateAllActive(applicationContext)
                ensureRingerSyncScheduled(applicationContext)
                false
            }

            JOB_WEATHER_PERIODIC -> {
                serviceScope.launch {
                    WeatherWidgetUpdater.refreshAll(applicationContext, forceFetch = true)
                    jobFinished(params, false)
                }
                true
            }

            else -> false
        }
    }

    override fun onStopJob(params: JobParameters): Boolean = true

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val JOB_RINGER_URI = 1001
        private const val JOB_WEATHER_PERIODIC = 1002

        fun ensureRingerSyncScheduled(context: Context) {
            val app = context.applicationContext
            val scheduler = app.getSystemService(JobScheduler::class.java) ?: return
            if (!BaseRingerModeWidgetProvider.hasAnyActiveWidgets(app)) {
                scheduler.cancel(JOB_RINGER_URI)
                return
            }

            val builder = JobInfo.Builder(
                JOB_RINGER_URI,
                ComponentName(app, WidgetSyncJobService::class.java),
            )
                .addTriggerContentUri(
                    JobInfo.TriggerContentUri(
                        Settings.Global.getUriFor("mode_ringer"),
                        JobInfo.TriggerContentUri.FLAG_NOTIFY_FOR_DESCENDANTS,
                    ),
                )
                .addTriggerContentUri(
                    JobInfo.TriggerContentUri(
                        Settings.System.getUriFor("mode_ringer"),
                        JobInfo.TriggerContentUri.FLAG_NOTIFY_FOR_DESCENDANTS,
                    ),
                )
                .addTriggerContentUri(
                    JobInfo.TriggerContentUri(
                        Uri.withAppendedPath(Settings.Global.CONTENT_URI, "zen_mode"),
                        0,
                    ),
                )
                .setTriggerContentUpdateDelay(50L)
                .setTriggerContentMaxDelay(300L)

            scheduler.schedule(builder.build())
        }

        fun syncWeatherSchedule(context: Context) {
            val app = context.applicationContext
            val scheduler = app.getSystemService(JobScheduler::class.java) ?: return
            val intervalMinutes = WidgetPrefs.getWeatherRefreshMinutes(app)
            val city = WidgetPrefs.getWeatherCity(app)
            if (!WeatherWidgetUpdater.hasAnyActiveWidgets(app) || intervalMinutes <= 0 || city.isEmpty()) {
                scheduler.cancel(JOB_WEATHER_PERIODIC)
                return
            }

            val intervalMs = (intervalMinutes * 60_000L).coerceAtLeast(15 * 60_000L)
            val job = JobInfo.Builder(
                JOB_WEATHER_PERIODIC,
                ComponentName(app, WidgetSyncJobService::class.java),
            )
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(intervalMs)
                .setPersisted(true)
                .build()
            scheduler.schedule(job)
        }
    }
}
