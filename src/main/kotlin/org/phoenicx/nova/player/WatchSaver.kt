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
import org.phoenicx.nova.data.PlaySelection
import org.phoenicx.nova.data.PlaybackSource
import org.phoenicx.nova.data.WatchPosition
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Tells the server where you stopped watching, whichever way the player was left: Back, the window's ✕,
 * or signing out of Windows. The save goes on after the player is gone, is tried again if the internet
 * hiccups, and PHOENIXA doesn't quit before it's done (a few seconds at most).
 */
object WatchSaver {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobs = CopyOnWriteArrayList<Job>()

    /** The last thing asked to be sent: the next one waits for it */
    private var last: Job? = null
    @Volatile private var newest = 0

    /**
     * One after another, in the order they happened. A "still watching" that arrives after "stopped" makes the
     * server think the film is still playing; minutes later it would put that old place back.
     */
    @Synchronized
    private fun inOrder(block: suspend () -> Unit): Job {
        val before = last
        val job = scope.launch { before?.join(); runCatching { block() } }
        last = job
        jobs += job
        job.invokeOnCompletion { jobs -= job }
        return job
    }

    fun started(itemId: String, src: PlaybackSource, ticks: Long) { inOrder { NovaApp.instance.api.reportStart(itemId, src, ticks) } }

    /**
     * [unknownLength]: the server doesn't know how long this title is (new TorBox titles). Given a position it would
     * mark it "watched" straight away, so only say it's playing, and write the position itself.
     */
    @Synchronized
    fun progress(itemId: String, src: PlaybackSource, ticks: Long, paused: Boolean, sel: PlaySelection? = null, unknownLength: Boolean = false) {
        // Slow internet: only the newest waiting one matters
        val mine = ++newest
        inOrder {
            if (mine != newest) return@inOrder
            val api = NovaApp.instance.api
            api.reportProgress(itemId, src, if (unknownLength) null else ticks, paused, sel)
            if (unknownLength && ticks > 150_000_000L) api.setPosition(itemId, ticks, System.currentTimeMillis())
        }
    }

    /** Tells the server it stopped, then makes sure the place is really there ([src] null: a download, only the place) */
    fun stopped(itemId: String, src: PlaybackSource?, ms: Long) {
        inOrder {
            if (src != null) for (n in 1..3) {
                if (NovaApp.instance.api.reportStopped(itemId, src, ms.coerceAtLeast(0) * 10_000).isSuccess) break
                delay(700L * n)
            }
            if (!WatchPosition.syncNow()) WatchPosition.later()
        }
    }

    /** Something else the server should hear before PHOENIXA closes (a live channel is let go) */
    fun also(block: suspend () -> Unit) { inOrder(block) }

    suspend fun await(maxMs: Long) { withTimeoutOrNull(maxMs) { jobs.toList().joinAll() } }

    /** PHOENIXA (or Windows) is closing: save a film that's still open, and wait for the server to have it */
    fun installAtExit() {
        Runtime.getRuntime().addShutdownHook(Thread({
            runCatching { PlayerHost.saveAtExit() }
            runCatching { runBlocking { await(5_000) } }
        }, "save-position"))
    }
}
