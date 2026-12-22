package org.phoenicx.nova.player

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.phoenicx.nova.NovaApp
import org.phoenicx.nova.data.PlaybackSource
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Tells the server where you stopped watching, whichever way the player was left: Back, the window's ✕,
 * or signing out of Windows. The save goes on after the player is gone, is tried again if the internet
 * hiccups, and PHOENIXA doesn't quit before it's done (a few seconds at most).
 */
object WatchSaver {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobs = CopyOnWriteArrayList<Job>()

    fun stopped(itemId: String, src: PlaybackSource, ms: Long) {
        val job = scope.launch {
            repeat(3) { n ->
                if (NovaApp.instance.api.reportStopped(itemId, src, ms.coerceAtLeast(0) * 10_000).isSuccess) return@launch
                delay(700L * (n + 1))
            }
        }
        jobs += job
        job.invokeOnCompletion { jobs -= job }
    }

    suspend fun await(maxMs: Long) { withTimeoutOrNull(maxMs) { jobs.toList().joinAll() } }

    /** PHOENIXA (or Windows) is closing: save a film that's still open, and wait for the server to have it */
    fun installAtExit() {
        Runtime.getRuntime().addShutdownHook(Thread({
            runCatching { PlayerHost.saveAtExit() }
            runCatching { runBlocking { await(5_000) } }
        }, "save-position"))
    }
}
