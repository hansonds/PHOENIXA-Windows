package org.phoenicx.nova.player

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.phoenicx.nova.NovaApp
import org.phoenicx.nova.data.Item
import org.phoenicx.nova.data.Lang
import org.phoenicx.nova.data.MediaStreamInfo
import org.phoenicx.nova.data.PlaySelection
import org.phoenicx.nova.data.PlaybackSource
import org.phoenicx.nova.syncplay.SyncPlay
import uk.co.caprica.vlcj.media.MediaSlaveType
import uk.co.caprica.vlcj.player.base.MediaPlayer
import uk.co.caprica.vlcj.player.base.MediaPlayerEventAdapter
import uk.co.caprica.vlcj.player.base.State
import uk.co.caprica.vlcj.player.embedded.EmbeddedMediaPlayer

/** Kinds of tracks (the numbers Android's player used) */
const val TRACK_AUDIO = 1
const val TRACK_TEXT = 3

data class TrackOption(
    val label: String,
    val detail: String,
    val selected: Boolean,
    /** libVLC's id for this track (null = "Off", or a track the server has to send again while transcoding) */
    val vlcId: Int?,
    val index: Int,
    val language: String? = null,
    /** Jellyfin's number for this audio / subtitle stream (used to keep the choice when the player reloads) */
    val streamIndex: Int? = null,
)

/** How the video reaches the PC, tried in this order until one works. */
enum class StreamMode(val label: String) { Direct("Direct play"), Hls("Transcoding"), Progressive("Transcoding (compat)") }

/**
 * Everything the player does, with libVLC underneath. The same logic as the Android player:
 * direct play first, reconnecting after network trouble, remembered audio / subtitle languages
 * (per series), progress sent to the server, auto-play of the next episode, SyncPlay, downloads.
 */
class PlayerController : org.phoenicx.nova.syncplay.SyncTarget {
    private val api = NovaApp.instance.api
    private val prefs = NovaApp.instance.prefs
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    /** The libVLC player (made by the player window, which owns the video surface) */
    var player: EmbeddedMediaPlayer? = null
        private set

    var item by mutableStateOf<Item?>(null); private set
    var nextEpisode by mutableStateOf<Item?>(null); private set
    var isPlaying by mutableStateOf(false); private set
    var buffering by mutableStateOf(true); private set
    var position by mutableLongStateOf(0L); private set
    var duration by mutableLongStateOf(0L); private set
    var error by mutableStateOf<String?>(null); private set
    var finished by mutableStateOf(false); private set
    var tracksVersion by mutableLongStateOf(0L); private set
    var transcoding by mutableStateOf(false); private set
    var mode by mutableStateOf(StreamMode.Direct); private set

    /** Whether the video should be playing (Android's playWhenReady) */
    var playWhenReady by mutableStateOf(true); private set

    private var source: PlaybackSource? = null
    private var progressJob: Job? = null

    /** Network trouble: tries again on its own a few times before showing an error */
    private var netRetries = 0
    var reconnecting by mutableStateOf(false); private set
    private var currentId: String? = null
    /** The item that is really in the player now (Android's currentMediaItem.mediaId) */
    private var loadedId: String? = null
    private var lastPos = 0L
    private var stallJob: Job? = null
    private val maxRetries = 3
    private val lastErrors = mutableListOf<String>()
    var speed by mutableStateOf(1f); private set

    /** 0..100 */
    var volume by mutableStateOf(prefs.volume.coerceIn(0, 100)); private set
    var muted by mutableStateOf(false); private set

    /** Picture size: 0 = Fit (whole picture), 1 = Zoom (fills the screen, edges cut), 2 = Stretch */
    /** Every video starts "Fit to screen"; a change lasts for this video only */
    var videoFit by mutableStateOf(0); private set
    val videoFitLabel: String get() = listOf("Fit to screen", "Zoom to fill", "Stretch")[videoFit]

    /** Size of the video window in pixels (for Zoom and Stretch) */
    var screenW = 16; var screenH = 9

    fun setFit(mode: Int) {
        videoFit = mode.coerceIn(0, 2)
        applyFit()
    }

    fun cycleFit() = setFit((videoFit + 1) % 3)

    fun applyFit() {
        val p = player ?: return
        val ratio = "${screenW.coerceAtLeast(1)}:${screenH.coerceAtLeast(1)}"
        runCatching {
            when (videoFit) {
                1 -> { p.video().setAspectRatio(null); p.video().setCropGeometry(ratio) }
                2 -> { p.video().setCropGeometry(null); p.video().setAspectRatio(ratio) }
                else -> { p.video().setCropGeometry(null); p.video().setAspectRatio(null) }
            }
        }
    }

    fun changeSpeed(v: Float) {
        // SyncPlay: everyone has to move at the same pace
        if (SyncPlay.inGroup && v != 1f) { SyncPlay.notice.value = System.nanoTime() to "Speed stays at 1× in SyncPlay"; return }
        speed = v
        runCatching { player?.controls()?.setRate(v) }
    }

    fun changeVolume(v: Int) {
        volume = v.coerceIn(0, 100)
        prefs.volume = volume
        if (muted && volume > 0) muted = false
        runCatching { player?.audio()?.setVolume(volume) }
        runCatching { player?.audio()?.isMute = muted }
    }

    fun toggleMute() {
        muted = !muted
        runCatching { player?.audio()?.isMute = muted }
    }

    /** Called once by the player window, with the player drawing into its video area */
    fun attach(p: EmbeddedMediaPlayer) {
        player = p
        p.events().addMediaPlayerEventListener(object : MediaPlayerEventAdapter() {
            override fun playing(mediaPlayer: MediaPlayer) = ui { onPlaying() }
            override fun paused(mediaPlayer: MediaPlayer) = ui { isPlaying = false; buffering = false; report(paused = true); syncState() }
            override fun stopped(mediaPlayer: MediaPlayer) = ui { isPlaying = false }
            override fun finished(mediaPlayer: MediaPlayer) = ui { isPlaying = false; onEnded() }
            override fun error(mediaPlayer: MediaPlayer) = ui { onError() }
            override fun buffering(mediaPlayer: MediaPlayer, newCache: Float) = ui {
                val b = newCache < 100f
                if (b != buffering) { buffering = b; onBufferingChanged() }
            }
            override fun lengthChanged(mediaPlayer: MediaPlayer, newLength: Long) = ui { if (newLength > 0) duration = newLength }
            override fun elementaryStreamAdded(mediaPlayer: MediaPlayer, type: uk.co.caprica.vlcj.media.TrackType, id: Int) = ui { onTracksChanged() }
            override fun elementaryStreamDeleted(mediaPlayer: MediaPlayer, type: uk.co.caprica.vlcj.media.TrackType, id: Int) = ui { tracksVersion++ }
            override fun elementaryStreamSelected(mediaPlayer: MediaPlayer, type: uk.co.caprica.vlcj.media.TrackType, id: Int) = ui { tracksVersion++ }
        })
    }

    /** libVLC calls from its own thread: hand everything to the window's thread (never call libVLC back from its thread) */
    private fun ui(block: () -> Unit) { scope.launch { runCatching { block() } } }

    private fun onPlaying() {
        isPlaying = true
        buffering = false
        netRetries = 0
        reconnecting = false
        stallJob?.cancel()
        player?.status()?.length()?.takeIf { it > 0 }?.let { duration = it }
        report(paused = false)
        syncState()
        if (!pendingApplied) applySelection()
    }

    private fun onBufferingChanged() {
        syncState()
        // Stuck loading for a long time (slow or unreachable server): treat it like a dropped connection
        stallJob?.cancel()
        if (buffering) {
            stallJob = scope.launch {
                delay(if (transcoding) 90_000 else 45_000)
                if (buffering && playWhenReady && error == null) networkTrouble("The server is taking too long to respond.")
            }
        }
    }

    private fun syncState() {
        val p = player ?: return
        val st = runCatching { p.status().state() }.getOrNull()
        if (st == State.PLAYING || st == State.PAUSED || st == State.BUFFERING) SyncPlay.onPlayerState(this, buffering)
    }

    private fun onTracksChanged() {
        tracksVersion++
        // Wait for the item details (to know its series) unless a choice was passed in
        if (!pendingApplied && (selection != null || item?.id == loadingId) && audioTracks().isNotEmpty()) applySelection()
    }

    private fun onError() {
        val pos = where()
        if (offline) {
            lastErrors += "Download: the file couldn't be played"
            error = lastErrors.joinToString("\n")
            return
        }
        // VLC doesn't say why: the network is the usual reason, so try the same way again a few times first
        if (netRetries < maxRetries) {
            networkTrouble("${mode.label}: playback error")
            return
        }
        val next = when (mode) {
            StreamMode.Direct -> if (prefs.directPlayOnly) null else StreamMode.Hls
            StreamMode.Hls -> StreamMode.Progressive
            StreamMode.Progressive -> null
        }
        val it = item
        if (next != null && it != null) {
            lastErrors += "${mode.label}: playback error"
            netRetries = 0
            load(it.id, pos * 10_000, next)
        } else {
            lastErrors += "${mode.label}: the video couldn't be played"
            reconnecting = false
            error = lastErrors.joinToString("\n")
        }
    }

    /**
     * Connection trouble: wait a moment and start again at the same spot, the same way (direct play stays
     * direct play). After a few tries, show the error with "Try again".
     */
    private fun networkTrouble(reason: String) {
        val id = currentId ?: return
        val pos = where()
        if (netRetries >= maxRetries) {
            reconnecting = false
            lastErrors += reason
            error = lastErrors.joinToString("\n")
            return
        }
        netRetries++
        reconnecting = true
        buffering = true
        scope.launch {
            delay(2_000L * netRetries)
            load(id, pos * 10_000, mode)
        }
    }

    /** "Try again" on the error box: same way as before, from where it stopped */
    fun retry() {
        val id = currentId ?: return
        if (offline) {
            org.phoenicx.nova.download.Downloads.playable(id)?.let { loadLocal(it, lastPos) }
            return
        }
        netRetries = 0
        lastErrors.clear()
        load(id, lastPos * 10_000, if (prefs.directPlayOnly) StreamMode.Direct else mode)
    }

    /** "Try with transcoding" (only offered when Direct play only is off) */
    fun retryTranscoding() {
        val id = currentId ?: return
        netRetries = 0
        load(id, lastPos * 10_000, StreamMode.Hls)
    }

    /** Version / audio / subtitle chosen on the details page (null = server defaults) */
    private var selection: PlaySelection? = null
    private var pendingApplied = true
    private var loadingId: String? = null

    /** Starts [mrl] in libVLC at [startMs], paused or playing */
    private fun startMedia(mrl: String, startMs: Long, paused: Boolean, subs: List<org.phoenicx.nova.data.ExternalSub>) {
        val p = player ?: run { error = Vlc.loadError ?: "The video player isn't ready"; return }
        val opts = buildList {
            if (startMs > 0) add(":start-time=${startMs / 1000.0}")
            if (paused) add(":start-paused")
            add(":http-user-agent=PHOENIXA/${org.phoenicx.nova.BuildInfo.VERSION} (Windows)")
        }.toTypedArray()
        playWhenReady = !paused
        isPlaying = false
        val ok = runCatching { p.media().play(mrl, *opts) }.getOrDefault(false)
        if (!ok) { error = "Couldn't open the video"; return }
        runCatching { p.controls().setRate(speed) }
        runCatching { p.audio().setVolume(volume); p.audio().isMute = muted }
        applyFit()
        // Subtitle files next to the video (and online subtitles), added one after another in a fixed order
        if (subs.isNotEmpty()) scope.launch {
            delay(400)
            subs.forEach { s -> runCatching { p.media().addSlave(MediaSlaveType.SUBTITLE, s.url, false) }; delay(150) }
            delay(600)
            tracksVersion++
            if (!pendingApplied || selection?.subtitleIndex != null) applySubtitle(selection ?: autoSelection())
        }
    }

    fun load(
        itemId: String, startTicks: Long, streamMode: StreamMode = StreamMode.Direct, sel: PlaySelection? = selection,
        /** SyncPlay: load and wait; the group starts together */
        startPaused: Boolean = false,
    ) {
        // While switching videos, don't save progress (it could land on the wrong episode)
        progressJob?.cancel()
        val leaving = loadedId?.takeIf { it != itemId && !offline }
        if (leaving != null && currentId == leaving) previousPos = where()
        val leavingSource = source
        pendingSeek = null
        offline = false   // streaming from the server (a download goes through loadLocal)
        currentId = itemId
        lastPos = startTicks / 10_000
        selection = sel
        loadingId = itemId
        pendingApplied = false
        if (streamMode == StreamMode.Direct) lastErrors.clear()
        mode = streamMode
        error = null
        finished = false
        buffering = true
        fresh = true
        scope.launch {
            try {
                if (leaving != null && leavingSource != null && loadedId == leaving) {
                    WatchSaver.stopped(leaving, leavingSource, previousPos)
                    loadedId = null; source = null
                }
                // Ask the server for the item and the stream at the same time (faster start)
                val itemD = scope.async { api.item(itemId) }
                val srcD = scope.async {
                    api.playbackInfo(
                        itemId, startTicks,
                        DeviceProfile.get(progressive = streamMode == StreamMode.Progressive),
                        allowDirect = streamMode == StreamMode.Direct,
                        forceDirect = streamMode == StreamMode.Direct && prefs.directPlayOnly,
                        sel = sel,
                    )
                }
                val src = srcD.await()
                // If the server can't direct play it, we're really transcoding (HLS)
                if (streamMode == StreamMode.Direct && src.isTranscoding) mode = StreamMode.Hls
                source = src
                transcoding = src.isTranscoding
                loadedId = itemId
                startMedia(src.url, startTicks / 10_000, startPaused, src.externalSubs)
                val it = itemD.await()
                item = it
                if (!pendingApplied && audioTracks().isNotEmpty()) applySelection()
                // Watching a finished title again: take the "watched" tick off first, so the new
                // progress is saved and it shows under Continue watching
                if (!offline && it.played) {
                    runCatching { api.setPlayed(itemId, false) }
                    item = it.copy(played = false)
                }
                WatchSaver.started(itemId, src, startTicks)
                startProgressLoop()
                nextEpisode = null
                if (it.isEpisode && it.seriesId != null) {
                    nextEpisode = runCatching {
                        val all = api.episodes(it.seriesId)
                        // Specials (season 0) aren't "next" after a normal episode
                        val eps = if (it.parentIndexNumber == 0) all else all.filter { e -> e.parentIndexNumber != 0 }
                        val i = eps.indexOfFirst { e -> e.id == it.id }
                        if (i >= 0) eps.getOrNull(i + 1) else null
                    }.getOrNull()
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                // Couldn't reach the server: try again a few times, then show the error
                if (e is java.io.IOException && netRetries < maxRetries) networkTrouble(e.message ?: "Network error")
                else error = (lastErrors + (e.message ?: "Couldn't start playback")).joinToString("\n")
            }
        }
    }

    /** Playing a downloaded file (no server needed) */
    var offline by mutableStateOf(false); private set

    /** Play a download from this PC */
    fun loadLocal(rec: org.phoenicx.nova.download.DownloadRec, startMs: Long) {
        val src = org.phoenicx.nova.download.Downloads.sourceFor(rec) ?: run { error = "This download is missing. Delete it and download it again."; return }
        progressJob?.cancel()
        offline = true
        currentId = rec.id
        loadedId = rec.id
        lastPos = startMs
        selection = PlaySelection(mediaSourceId = rec.mediaSourceId, audioIndex = rec.audioIndex, subtitleIndex = rec.subtitleIndex)
            .takeIf { rec.audioIndex != null || rec.subtitleIndex != null }
        loadingId = rec.id
        pendingApplied = false
        mode = StreamMode.Direct
        error = null; finished = false; buffering = true
        source = src
        transcoding = false
        pendingSeriesId = rec.seriesId
        item = Item(
            id = rec.id, name = rec.name, type = rec.type, overview = rec.overview, year = rec.year,
            runTimeTicks = rec.runTimeTicks, seriesId = rec.seriesId, seriesName = rec.seriesName,
            indexNumber = rec.episode, parentIndexNumber = rec.season,
        )
        startMedia(src.url, startMs, false, src.externalSubs)
        nextEpisode = null
        // Save where you are, now and then
        progressJob = scope.launch {
            while (isActive) {
                delay(10_000)
                if (loadedId == rec.id) org.phoenicx.nova.download.Downloads.saveResume(rec.id, player?.status()?.time() ?: 0L)
            }
        }
    }

    private fun startProgressLoop() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive) {
                delay(10_000)
                report(paused = !isPlaying)
            }
        }
    }

    /** The previous title's place, kept while the next one is being loaded */
    private var previousPos = 0L

    /**
     * Where the film really is. libVLC says 0 (or -1) while it's loading, reconnecting or at the end;
     * sending that to the server would wipe the place where you stopped.
     */
    private fun where(): Long {
        if (finished) return maxOf(duration, (item?.runTimeTicks ?: 0L) / 10_000, lastPos)
        pendingSeek?.let { return it }
        val t = runCatching { player?.status()?.time() }.getOrNull() ?: 0L
        return if (t > 0) t else lastPos
    }

    /** Hands the place to the server for the last time (leaving the player, or the app is closing) */
    fun saveStopped() {
        val src = source ?: return
        val id = loadedId ?: return
        if (offline) return
        WatchSaver.stopped(id, src, if (id == currentId) where() else previousPos)
    }

    private fun report(paused: Boolean) {
        if (offline) return
        val src = source ?: return
        val it = item ?: return
        // Only for the video that's really in the player (not the previous episode while the next one loads)
        if (loadedId != it.id) return
        val ticks = where().coerceAtLeast(0) * 10_000
        WatchSaver.progress(it.id, src, ticks, paused)
    }

    fun tick() {
        val p = player ?: return
        val t = runCatching { p.status().time() }.getOrDefault(0L).coerceAtLeast(0)
        // While a jump is on its way the bar stays at the new point instead of springing back
        val ps = pendingSeek
        if (ps != null) {
            val arrived = seekJob?.isActive != true && kotlin.math.abs(t - ps) < 2500
            if (arrived || System.currentTimeMillis() > pendingUntil) pendingSeek = null
        }
        if (t > 0) fresh = false
        // Just opened: libVLC says 0 for a moment, but the film starts where it was left
        position = pendingSeek ?: if (t > 0) t else lastPos
        // libVLC sometimes says "loading" while the film is plainly moving on: trust the clock
        if (buffering && isPlaying && pendingSeek == null && lastTick in 1 until t && t - lastTick < 5000) {
            buffering = false; onBufferingChanged()
        }
        // Frozen: says it's playing but the clock doesn't move. Nudge it after 8 s, reconnect after 20 s
        if (isPlaying && playWhenReady && !buffering && pendingSeek == null && t > 0 && t == lastTick && error == null) {
            frozenTicks++
            if (frozenTicks == 16) runCatching { p.controls().setTime(t + 200) }
            if (frozenTicks == 40) { frozenTicks = 0; networkTrouble("The video stopped moving.") }
        } else frozenTicks = 0
        lastTick = t
        if (position > 0 && !buffering) lastPos = position
        val d = runCatching { p.status().length() }.getOrDefault(0L)
        if (d > 0) duration = d
        else if (duration == 0L) duration = (item?.runTimeTicks ?: 0) / 10_000
    }

    /** Where the film stopped too early last time (the same place twice: that's really its end) */
    private var cutAt = -1L

    private fun onEnded() {
        // The connection dropped in the middle: VLC calls that "the end" too. Carry on from there instead of leaving
        val stoppedAt = lastPos
        val whole = maxOf(duration, (item?.runTimeTicks ?: 0L) / 10_000)
        if (!offline && whole > 0 && stoppedAt > 0 && whole - stoppedAt > maxOf(90_000L, whole / 20) && kotlin.math.abs(stoppedAt - cutAt) > 5_000) {
            cutAt = stoppedAt
            networkTrouble("The connection to the server was lost.")
            return
        }
        if (offline) {
            currentId?.let { id ->
                org.phoenicx.nova.download.Downloads.saveResume(id, 0)
                // Tell the server it's watched, if we're online (ignored when not)
                CoroutineScope(Dispatchers.IO).launch { runCatching { api.setPlayed(id, true) } }
            }
            finished = true
            return
        }
        if (SyncPlay.inGroup) {
            // The group moves on together (or stops at the end)
            if (!(prefs.autoPlayNext && SyncPlay.onEnded())) finished = true
            return
        }
        val next = nextEpisode
        if (next != null && prefs.autoPlayNext) playNext() else finished = true
    }

    /** Series of the episode being loaded (tracks can be ready before the item details arrive) */
    private var pendingSeriesId: String? = null

    fun playNext() {
        if (SyncPlay.inGroup) { SyncPlay.requestNext(); return }
        val next = nextEpisode ?: return
        pendingSeriesId = next.seriesId
        load(next.id, 0, StreamMode.Direct, sel = null)
    }

    private var pausedAt = 0L
    private fun play() {
        playWhenReady = true
        val p = player
        // After a long pause the server may have closed the connection: start reading again from the
        // same point (a clean picture, not blocks) instead of carrying on from a half-read stream
        if (p != null && !offline && pausedAt > 0 && System.currentTimeMillis() - pausedAt > 20_000) {
            val t = runCatching { p.status().time() }.getOrDefault(0L)
            if (t > 0) runCatching { p.controls().setTime(t) }
        }
        pausedAt = 0L
        runCatching { p?.controls()?.play() }
    }
    private fun pause() {
        playWhenReady = false
        pausedAt = System.currentTimeMillis()
        runCatching { player?.controls()?.setPause(true) }
    }

    fun togglePlay() {
        if (SyncPlay.inGroup) {
            // Ask the group; the server tells everyone (us too) when to pause or play
            if (playWhenReady) SyncPlay.requestPause() else SyncPlay.requestUnpause()
            return
        }
        val st = runCatching { player?.status()?.state() }.getOrNull()
        if (st == State.ENDED || st == State.STOPPED) {
            item?.let { load(it.id, 0, mode) }
            return
        }
        if (playWhenReady) pause() else play()
    }

    /** Jump to a point of the video (0 = start, 1 = end); used by the seek bar */
    fun seekTo(fraction: Float) {
        if (duration <= 0) return
        val target = (duration * fraction).toLong().coerceIn(0, (duration - 1000).coerceAtLeast(0))
        seekJob?.cancel()
        pendingSeek = target
        pendingUntil = System.currentTimeMillis() + 4000
        position = target
        if (SyncPlay.inGroup) { SyncPlay.requestSeek(target); return }
        runCatching { player?.controls()?.setTime(target) }
    }

    /** Where a jump is going while it's on its way (the time and seek bar show it at once) */
    private var pendingSeek: Long? = null
    private var lastTick = 0L
    /** Nothing of this film has played yet (shows the loading circle at once) */
    var fresh by mutableStateOf(true); private set
    private var frozenTicks = 0
    private var pendingUntil = 0L
    private var seekJob: kotlinx.coroutines.Job? = null
    private var lastSeekAt = 0L

    /** The jump shown on screen: how far in total (e.g. +30 s after three presses), and a counter to show it again */
    var seekBurst by mutableLongStateOf(0L); private set
    var seekBurstId by mutableIntStateOf(0); private set

    /**
     * Jumps back or forward. Quick presses add up (3 × → = 30 s) and the player makes one jump
     * when you stop pressing, instead of starting to load at every press.
     */
    fun seekBy(ms: Long) {
        val nowMs = System.currentTimeMillis()
        val from = where()
        val target = (from + ms).coerceIn(0, if (duration > 0) duration - 1000 else Long.MAX_VALUE)
        seekBurst = if (nowMs - lastSeekAt < 900 && seekBurst != 0L && (seekBurst > 0) == (ms > 0)) seekBurst + ms else ms
        lastSeekAt = nowMs
        seekBurstId++
        pendingSeek = target
        pendingUntil = nowMs + 5000
        position = target
        seekJob?.cancel()
        seekJob = scope.launch {
            delay(300)
            if (SyncPlay.inGroup) SyncPlay.requestSeek(target)
            else runCatching { player?.controls()?.setTime(target) }
            pendingUntil = System.currentTimeMillis() + 4000
        }
    }

    // ---------------------------------------------------------------- tracks

    /** libVLC's audio tracks in file order (without "Disable") */
    private fun audioTracks(): List<uk.co.caprica.vlcj.player.base.TrackDescription> =
        runCatching { player?.audio()?.trackDescriptions().orEmpty().filter { it.id() >= 0 } }.getOrDefault(emptyList())

    /** libVLC's subtitle tracks: the file's own first (in file order), then the added files */
    private fun subTracks(): List<uk.co.caprica.vlcj.player.base.TrackDescription> =
        runCatching { player?.subpictures()?.trackDescriptions().orEmpty().filter { it.id() >= 0 } }.getOrDefault(emptyList())

    /** Jellyfin stream index of libVLC subtitle track number [ordinal] */
    private fun subStreamIndex(src: PlaybackSource, ordinal: Int): Int? {
        val embedded = src.embeddedSubs.size
        return if (ordinal < embedded) src.embeddedSubs[ordinal] else src.externalSubs.getOrNull(ordinal - embedded)?.index
    }

    fun tracks(type: Int): List<TrackOption> {
        val src = source
        if (src != null && src.isTranscoding) return transcodeTracks(type, src)
        val p = player ?: return emptyList()
        val out = mutableListOf<TrackOption>()
        if (type == TRACK_AUDIO) {
            val cur = runCatching { p.audio().track() }.getOrDefault(-1)
            audioTracks().forEachIndexed { i, t ->
                val js = src?.let { s -> s.embeddedAudio.getOrNull(i)?.let { idx -> s.streams.firstOrNull { it.index == idx } } }
                val (label, detail) = if (js != null) Lang.label(js) else (t.description().ifBlank { "Track ${i + 1}" } to "")
                out += TrackOption(label, detail, t.id() == cur, t.id(), i, js?.language, js?.index)
            }
        } else {
            val cur = runCatching { p.subpictures().track() }.getOrDefault(-1)
            var anySelected = false
            subTracks().forEachIndexed { i, t ->
                val idx = src?.let { subStreamIndex(it, i) }
                val js = idx?.let { k -> src.streams.firstOrNull { it.index == k } }
                val ext = src?.externalSubs?.firstOrNull { it.index == idx }
                val (label, detail) = when {
                    js != null -> Lang.label(js)
                    ext != null -> (Lang.name(ext.language) ?: ext.title) to "External file"
                    else -> t.description().ifBlank { "Subtitle ${i + 1}" } to ""
                }
                val sel = t.id() == cur
                if (sel) anySelected = true
                out += TrackOption(label, detail, sel, t.id(), i, js?.language ?: ext?.language, idx)
            }
            out.add(0, TrackOption("Off", "", !anySelected, null, -1))
        }
        return out
    }

    /**
     * While transcoding the server sends one sound track (and burns picture subtitles into the video),
     * so list every track the file has; picking one asks the server again from the same spot.
     */
    private fun transcodeTracks(type: Int, src: PlaybackSource): List<TrackOption> {
        val kind = if (type == TRACK_AUDIO) "Audio" else "Subtitle"
        val streams = src.streams.filter { it.type == kind }
        val cur = selection
        val chosen: Int = if (type == TRACK_AUDIO) {
            cur?.audioIndex ?: src.defaultAudioIndex ?: streams.firstOrNull()?.index ?: -1
        } else {
            val shown = runCatching { player?.subpictures()?.track() }.getOrNull() ?: -1
            val shownExt = if (shown >= 0) subTracks().indexOfFirst { it.id() == shown }.takeIf { it >= 0 }
                ?.let { src.externalSubs.getOrNull(it)?.index } else null
            when {
                cur?.subtitleIndex != null && cur.subtitleIndex >= 0 &&
                    streams.any { it.index == cur.subtitleIndex && !it.isTextSubtitle } -> cur.subtitleIndex
                shownExt != null -> shownExt
                else -> -1
            }
        }
        val out = streams.map { st ->
            val (label, detail) = Lang.label(st)
            TrackOption(label, detail, st.index == chosen, null, -1, st.language, streamIndex = st.index)
        }.toMutableList()
        if (type == TRACK_TEXT) out.add(0, TrackOption("Off", "", chosen == -1, null, -1, streamIndex = -1))
        return out
    }

    /** Start again from the current spot with the current choices (transcoding track changes) */
    private fun reloadHere() {
        val it = item ?: return
        load(it.id, where().coerceAtLeast(0) * 10_000, mode, selection)
    }

    fun select(type: Int, opt: TrackOption) {
        // Keep the choice, so it survives any reload (switching to transcoding, retries…)
        val base = selection ?: PlaySelection(mediaSourceId = source?.mediaSourceId)
        val src = source
        val sid = item?.seriesId
        val p = player ?: return
        if (type == TRACK_AUDIO) {
            Lang.rememberAudio(opt.language, sid)
            selection = base.copy(audioIndex = opt.streamIndex ?: base.audioIndex)
            if (src?.isTranscoding == true) { reloadHere(); return }
            opt.vlcId?.let { runCatching { p.audio().setTrack(it) } }
        } else {
            val off = opt.vlcId == null && (opt.streamIndex == null || opt.streamIndex < 0)
            Lang.rememberSubtitle(opt.language, off = off, seriesId = sid)
            val newSub = if (off) -1 else opt.streamIndex
            val wasBurnedIn = src?.isTranscoding == true && (base.subtitleIndex ?: -1) >= 0 &&
                src.streams.any { it.index == base.subtitleIndex && !it.isTextSubtitle }
            selection = base.copy(subtitleIndex = newSub ?: base.subtitleIndex)
            if (src?.isTranscoding == true) {
                val picture = newSub != null && newSub >= 0 && src.streams.any { it.index == newSub && !it.isTextSubtitle }
                // Picture subtitles are drawn into the video by the server: ask it again
                if (picture || wasBurnedIn) { reloadHere(); return }
                applySubtitle(selection!!)
                return
            }
            runCatching { p.subpictures().setTrack(opt.vlcId ?: -1) }
        }
        tracksVersion++
    }

    /** No explicit choice (next episode, Continue Watching…): your remembered languages */
    private fun autoSelection(): PlaySelection {
        val src = source ?: return PlaySelection()
        val sid = item?.seriesId ?: pendingSeriesId
        return PlaySelection(
            audioIndex = Lang.pickAudio(src.streams, src.defaultAudioIndex, sid),
            subtitleIndex = Lang.pickSubtitle(src.streams, src.defaultSubtitleIndex, sid),
        )
    }

    /** Turns the details-page choice (or the remembered languages) into libVLC track picks once the file's tracks are known. */
    private fun applySelection() {
        pendingApplied = true
        val src = source ?: return
        val p = player ?: return
        val sel = selection ?: autoSelection()
        if (!src.isTranscoding) sel.audioIndex?.let { want ->
            val k = src.embeddedAudio.indexOf(want)
            audioTracks().getOrNull(k)?.let { runCatching { p.audio().setTrack(it.id()) } }
        }
        applySubtitle(sel)
        tracksVersion++
    }

    private fun applySubtitle(sel: PlaySelection) {
        val src = source ?: return
        val p = player ?: return
        when (val want = sel.subtitleIndex) {
            null -> {}
            -1 -> runCatching { p.subpictures().setTrack(-1) }
            else -> {
                val subs = subTracks()
                val k = subs.indices.firstOrNull { subStreamIndex(src, it) == want }
                if (k != null) runCatching { p.subpictures().setTrack(subs[k].id()) }
                else if (src.isTranscoding) runCatching { p.subpictures().setTrack(-1) }
            }
        }
    }

    // ---- Subtitles from the internet (the server's OpenSubtitles plugin) ----
    suspend fun searchSubtitles(lang3: String): Pair<List<org.phoenicx.nova.data.RemoteSubs.Result>, String?> {
        val it = item ?: return emptyList<org.phoenicx.nova.data.RemoteSubs.Result>() to "Still loading, try again in a moment"
        return org.phoenicx.nova.data.RemoteSubs.search(it.id, lang3)
    }

    /** Download it to the server, then switch to it right here. Returns an error message, or null. */
    suspend fun downloadSubtitle(sub: org.phoenicx.nova.data.RemoteSubs.Result): String? {
        val cur = item ?: return "Still loading"
        val (added, err) = org.phoenicx.nova.data.RemoteSubs.download(cur.id, source?.mediaSourceId, sub)
        if (added == null) return err
        Lang.rememberSubtitle(added.language, off = false, seriesId = cur.seriesId)
        selection = (selection ?: PlaySelection(mediaSourceId = source?.mediaSourceId)).copy(subtitleIndex = added.index)
        reloadHere()
        return null
    }

    // ---- SyncPlay: the server drives the player ----
    /** Called when the group wants us to stop (the window closes the player) */
    var onSyncStop: (() -> Unit)? = null

    override val syncItemId: String? get() = if (loadedId == currentId) currentId else null
    override val syncPositionMs: Long get() = (runCatching { player?.status()?.time() }.getOrNull() ?: 0L).coerceAtLeast(0)
    override val syncPlayWhenReady: Boolean get() = playWhenReady
    override val syncReady: Boolean get() {
        val st = runCatching { player?.status()?.state() }.getOrNull()
        // Paused at the right point counts as ready (libVLC may not finish "loading" while paused)
        return st == State.PAUSED || (st == State.PLAYING && !buffering)
    }
    override fun syncLoad(itemId: String, startMs: Long) {
        if (speed != 1f) { speed = 1f; runCatching { player?.controls()?.setRate(1f) } }
        load(itemId, startMs * 10_000, StreamMode.Direct, sel = null, startPaused = true)
    }
    override fun syncPlay() = play()
    override fun syncPause() = pause()
    override fun syncSeek(ms: Long) { runCatching { player?.controls()?.setTime(ms) }; position = ms }
    override fun syncStop() { pause(); onSyncStop?.invoke() }

    fun release() {
        stallJob?.cancel()
        val p = player
        val pos = where()
        if (offline) currentId?.let { id ->
            if (!finished && pos > 0) org.phoenicx.nova.download.Downloads.saveResume(id, pos)
        }
        progressJob?.cancel()
        saveStopped()
        runCatching { p?.controls()?.stop() }
        scope.cancel()
    }

    @Suppress("unused")
    private fun streamFor(index: Int?): MediaStreamInfo? = source?.streams?.firstOrNull { it.index == index }
}
