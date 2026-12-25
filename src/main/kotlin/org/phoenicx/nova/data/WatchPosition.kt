package org.phoenicx.nova.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import org.phoenicx.nova.NovaApp
import kotlin.math.abs

/**
 * Where each title was left, kept on this device first and then made sure of on the server.
 *
 * The server alone isn't enough: the last message can get lost (app closed, no internet), Jellyfin
 * forgets the first 5 % of a film, and it calls a title "watched" at once when it doesn't know how long
 * it is (new TorBox titles). So the position is written here every few seconds while playing, and after
 * playback the server is asked what it saved and corrected if needed. What couldn't be sent waits and
 * goes out as soon as there's a connection, or when PHOENIXA is opened next.
 */
object WatchPosition {
    data class Mark(
        val id: String, val seriesId: String?, val positionMs: Long, val durationMs: Long,
        val ended: Boolean, val at: Long, val sent: Boolean,
    ) {
        /** In the credits: the server's own rule decides whether that counts as watched */
        val nearEnd: Boolean get() = durationMs > 0 && positionMs >= durationMs * 0.90
    }

    private val sp by lazy { org.phoenicx.nova.platform.Store("positions") }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()
    private fun profile() = NovaApp.instance.prefs.activeKey ?: ""
    private fun key(id: String) = profile() + "|" + id.replace("-", "").lowercase()

    /** Goes up when the server has a new position, so open pages can show it */
    var version by mutableIntStateOf(0); private set

    private fun read(key: String): Mark? = sp.getString(key, null)?.let { t ->
        runCatching {
            val o = JSONObject(t)
            Mark(o.getString("id"), o.optString("series").ifEmpty { null }, o.optLong("pos"), o.optLong("dur"),
                o.optBoolean("ended"), o.optLong("at"), o.optBoolean("sent"))
        }.getOrNull()
    }

    private fun write(key: String, m: Mark, now: Boolean) {
        val o = JSONObject().put("id", m.id).put("series", m.seriesId ?: "").put("pos", m.positionMs).put("dur", m.durationMs)
            .put("ended", m.ended).put("at", m.at).put("sent", m.sent)
        // [now]: on disk before going on, because the app may be closed any moment
        sp.edit().putString(key, o.toString()).let { if (now) it.commit() else it.apply() }
    }

    fun save(item: Item, positionMs: Long, durationMs: Long, ended: Boolean = false, now: Boolean = false) {
        val dur = if (durationMs > 0) durationMs else item.runTimeTicks / 10_000
        write(key(item.id), Mark(item.id, item.seriesId, positionMs.coerceAtLeast(0), dur, ended, System.currentTimeMillis(), sent = false), now)
    }

    /** The place to go on from, when this device knows better than the page that was tapped: ms, or null */
    fun resumeMs(id: String): Long? {
        val m = read(key(id)) ?: return null
        // Once the server has it, the page may still show the older position for a moment
        if (m.sent && (m.nearEnd || System.currentTimeMillis() - m.at > 60_000L)) return null
        return if (m.ended) 0L else m.positionMs
    }

    /** Where this title was last left on this device, whatever the server says: ms, or null */
    fun lastMs(id: String): Long? = read(key(id))?.let { if (it.ended) 0L else it.positionMs }

    /** The episode of this show that was left half-way and couldn't be sent to the server yet */
    fun unsentEpisode(seriesId: String): String? =
        mine().filter { it.seriesId == seriesId && !it.sent }.maxByOrNull { it.at }?.takeIf { !it.ended }?.id

    /** Marked as watched / not watched by hand: that counts now, not the old position */
    fun forget(id: String) {
        val e = sp.edit()
        mine().filter { it.id == id || it.seriesId == id }.forEach { e.remove(key(it.id)) }
        e.apply()
    }

    private fun mine(): List<Mark> {
        val p = profile() + "|"
        return sp.keys().filter { it.startsWith(p) }.mapNotNull { read(it) }
    }

    /** Sends what's waiting, now; what fails is tried again when there's a connection */
    fun sync() { scope.launch { if (!syncNow()) later() } }

    /** True when nothing is left waiting */
    suspend fun syncNow(): Boolean = lock.withLock {
        if (!NovaApp.instance.api.isLoggedIn) return true
        var all = true
        var changed = false
        val p = profile()
        mine().filter { !it.sent }.sortedBy { it.at }.forEach { m ->
            val k = key(m.id)
            val r = runCatching { settle(m) }
            if (profile() != p) return true
            when {
                r.isSuccess || (r.exceptionOrNull() as? ApiException)?.code in listOf(400, 404) -> {
                    changed = true
                    // Unless it moved on meanwhile (it's playing again)
                    if (read(k)?.at == m.at) write(k, m.copy(sent = true), now = false)
                }
                else -> all = false
            }
        }
        // Old, finished business
        val old = System.currentTimeMillis() - 24 * 3600_000L
        mine().filter { it.sent && it.at < old }.takeIf { it.isNotEmpty() }?.let { l ->
            sp.edit().also { e -> l.forEach { e.remove(key(it.id)) } }.apply()
        }
        if (changed) version++
        all
    }

    /** Compares the server's position with ours and corrects it */
    private suspend fun settle(m: Mark) {
        val api = NovaApp.instance.api
        val s = api.watchState(m.id)
        // Watched further on another device since then: that one counts
        if (System.currentTimeMillis() - m.at > 2 * 60_000L && s.lastPlayedAt > m.at + 2 * 60_000L) return
        if (m.ended) {
            if (!s.played || s.positionTicks > 0) api.setPlayed(m.id, true, byHand = false)
            return
        }
        if (m.nearEnd && s.played) return
        // Only just opened: nothing worth going back to
        if (m.positionMs < 15_000) return
        if (s.played || abs(s.positionTicks / 10_000 - m.positionMs) > 2_000) api.setPosition(m.id, m.positionMs * 10_000, m.at)
    }

    private var retry: kotlinx.coroutines.Job? = null

    /** Tries again by itself until there's internet (and at the next start, when PHOENIXA was closed meanwhile) */
    @Synchronized
    fun later() {
        if (retry?.isActive == true) return
        retry = scope.launch {
            var wait = 20_000L
            while (true) {
                delay(wait)
                if (syncNow()) break
                wait = (wait * 2).coerceAtMost(5 * 60_000L)
            }
        }
    }
}
