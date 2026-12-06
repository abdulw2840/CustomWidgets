package com.abdulw2840.customwidgets.root

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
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

/** Manages cached UID-0 [RootRingerService] binding via libsu. */
class RootRingerManager private constructor(private val appContext: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var serviceDeferred: Deferred<IRootRingerService>? = null

    suspend fun isAvailable(): Boolean = withContext(Dispatchers.IO) {
        if (runCatching { Shell.getShell().isRoot }.getOrDefault(false)) return@withContext true
        runCatching { Shell.getCachedShell()?.close() }
        if (runCatching { Shell.getShell().isRoot }.getOrDefault(false)) return@withContext true
        runCatching {
            val process = ProcessBuilder("su", "-c", "id").start()
            process.waitFor() == 0
        }.getOrDefault(false)
    }

    suspend fun setRingerModeInternal(mode: Int): Boolean = withContext(Dispatchers.IO) {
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

    private suspend fun getService(): IRootRingerService {
        if (!isAvailable()) throw IllegalStateException("Root unavailable")

        val existing = serviceDeferred
        val deferred = if (existing != null && !existing.isCancelled) {
            existing
        } else {
            scope.async {
                bindImpl { serviceDeferred = null }
            }.also { serviceDeferred = it }
        }
        return withTimeoutOrNull(4500L) {
            deferred.await()
        } ?: run {
            serviceDeferred = null
            throw IllegalStateException("Timed out binding RootRingerService")
        }
    }

    private suspend fun bindImpl(onDisconnected: () -> Unit): IRootRingerService {
        // libsu requires RootService.bind() on the main thread.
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
