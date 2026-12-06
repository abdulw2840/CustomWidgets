package com.abdulw2840.customwidgets.root

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.IBinder
import com.abdulw2840.customwidgets.prefs.WidgetPrefs
import com.topjohnwu.superuser.Shell
import com.topjohnwu.superuser.ipc.RootService
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Manages cached UID-0 [RootRingerService] binding via libsu.
 * Never probes `su` implicitly in background; only checks/binds when user invokes a root action.
 */
class RootRingerManager private constructor(private val appContext: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var serviceDeferred: Deferred<IRootRingerService>? = null

    /** Non-intrusive check: returns null if root has not been probed yet. */
    fun getCachedRootState(): Boolean? = Shell.isAppGrantedRoot()

    suspend fun requestOrCheckRoot(): Boolean = withContext(Dispatchers.IO) {
        if (runCatching { Shell.getShell().isRoot }.getOrDefault(false)) {
            WidgetPrefs.setRootKnownGranted(appContext, true)
            return@withContext true
        }
        runCatching { Shell.getCachedShell()?.close() }
        if (runCatching { Shell.getShell().isRoot }.getOrDefault(false)) {
            WidgetPrefs.setRootKnownGranted(appContext, true)
            return@withContext true
        }
        val suOk = runCatching {
            val process = ProcessBuilder("su", "-c", "id").start()
            process.waitFor() == 0
        }.getOrDefault(false)
        WidgetPrefs.setRootKnownGranted(appContext, suOk)
        suOk
    }

    suspend fun setRingerModeInternal(mode: Int): Boolean = withContext(Dispatchers.IO) {
        if (!requestOrCheckRoot()) return@withContext false
        repeat(2) { attempt ->
            try {
                if (getService().setRingerModeInternal(mode)) {
                    return@withContext true
                }
            } catch (_: Throwable) {
                serviceDeferred = null
            }
            if (attempt == 0) {
                serviceDeferred = null
            }
        }
        false
    }

    suspend fun cleanJunkAndBoost(): Bundle? = withContext(Dispatchers.IO) {
        if (!requestOrCheckRoot()) return@withContext null
        repeat(2) { attempt ->
            try {
                val res = getService().cleanJunkAndBoost()
                if (res != null) return@withContext res
            } catch (_: Throwable) {
                serviceDeferred = null
            }
            if (attempt == 0) {
                serviceDeferred = null
            }
        }
        null
    }

    private suspend fun getService(): IRootRingerService {
        val existing = serviceDeferred
        val deferred = if (existing != null && !existing.isCancelled) {
            existing
        } else {
            scope.async {
                bindImpl { serviceDeferred = null }
            }.also { serviceDeferred = it }
        }
        return withTimeoutOrNull(5000L) {
            deferred.await()
        } ?: run {
            serviceDeferred = null
            throw IllegalStateException("Timed out binding RootRingerService")
        }
    }

    private suspend fun bindImpl(onDisconnected: () -> Unit): IRootRingerService {
        return withContext(Dispatchers.Main.immediate) {
            val intent = Intent(appContext, RootRingerService::class.java)
            suspendCancellableCoroutine { cont ->
                val connection = object : ServiceConnection {
                    override fun onServiceConnected(name: ComponentName, service: IBinder) {
                        if (cont.isActive) {
                            cont.resume(IRootRingerService.Stub.asInterface(service))
                        }
                    }

                    override fun onServiceDisconnected(name: ComponentName) {
                        onDisconnected()
                        if (cont.isActive) {
                            cont.resumeWithException(IllegalStateException("RootService disconnected"))
                        }
                    }
                }
                cont.invokeOnCancellation {
                    runCatching { RootService.unbind(connection) }
                    onDisconnected()
                }
                try {
                    RootService.bind(intent, connection)
                } catch (t: Throwable) {
                    onDisconnected()
                    if (cont.isActive) {
                        cont.resumeWithException(t)
                    }
                }
            }
        }
    }

    companion object {
        @Volatile
        private var instance: RootRingerManager? = null

        fun get(context: Context): RootRingerManager {
            return instance ?: synchronized(this) {
                instance ?: RootRingerManager(context.applicationContext).also { instance = it }
            }
        }
    }
}
