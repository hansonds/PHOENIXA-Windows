package org.phoenicx.nova.player

import org.phoenicx.nova.i18n.tr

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
import org.phoenicx.nova.data.RemoteSubs
import org.phoenicx.nova.data.WatchPosition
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
    val videoFitLabel: String get() = listOf(tr("Fit to screen"), tr("Zoom to fill"), tr("Stretch"), tr("With its black bars"))[videoFit]

    /** Black bars found in the film itself: they're left off the screen, unless you choose "With its black bars" (3) */
    var bars by mutableStateOf<Bars?>(null); private set
    fun showBars(b: Bars?) { if (bars == b) return; bars = b; if (b == null && videoFit == 3) videoFit = 0; applyFit() }
    val barsOff: Bars? get() = bars.takeIf { videoFit != 3 }

    /** Size of the video window in pixels (for Zoom and Stretch) */
    var screenW = 16; var screenH = 9

    fun setFit(mode: Int) {
        videoFit = mode.coerceIn(0, 3)
        applyFit()
    }

    fun cycleFit() = setFit((videoFit + 1) % (if (bars != null) 4 else 3))

    fun applyFit() {
        val ratio = "${screenW.coerceAtLeast(1)}:${screenH.coerceAtLeast(1)}"
        val fit = videoFit
        val b = barsOff
        if (b != null) {
            // The film without the black bars in its file: whole, filling the window, or stretched to it
            val l = (b.x * b.w).toInt(); val t = (b.y * b.h).toInt()
            val cw = b.w - 2 * l; val ch = b.h - 2 * t
            val screen = screenW.coerceAtLeast(1).toDouble() / screenH.coerceAtLeast(1)
            val dot = b.shape.toDouble() * b.h / b.w   // (a dot of the film that isn't square)
            var gx = 0; var gy = 0
            if (fit == 1) {
                if (cw * dot / ch > screen) gx = ((cw - ch * screen / dot) / 2).toInt() else gy = ((ch - cw * dot / screen) / 2).toInt()
            }
            val crop = "${l + gx}+${t + gy}+${l + gx}+${t + gy}"
            val whole = screen * ch / b.h * b.w / cw * 1000
            cmd { p ->
                p.video().setAspectRatio(if (fit == 2) "${Math.round(whole)}:1000" else null)
                p.video().setCropGeometry(crop)
            }
            return
        }
        cmd { p ->
            when (fit) {
                1 -> { p.video().setAspectRatio(null); p.video().setCropGeometry(ratio) }
                2 -> { p.video().setCropGeometry(null); p.video().setAspectRatio(ratio) }
                else -> { p.video().setCropGeometry(null); p.video().setAspectRatio(null) }
            }
        }
    }

    fun changeSpeed(v: Float) {
        // SyncPlay: everyone has to move at the same pace
        if (SyncPlay.inGroup && v != 1f) { SyncPlay.notice.value = System.nanoTime() to tr("Speed stays at 1× in SyncPlay"); return }
        speed = v
        cmd { it.controls().setRate(v) }
    }

    fun changeVolume(v: Int) {
        volume = v.coerceIn(0, 100)
        prefs.volume = volume
        if (muted && volume > 0) muted = false
        val v2 = volume; cmd { it.audio().setVolume(v2) }
        val m = muted; cmd { it.audio().isMute = m }
    }

    fun toggleMute() {
        muted = !muted
        val m = muted; cmd { it.audio().isMute = m }
    }

    /** A small picture of what the film shows now (for [WatchBars]); null when there is none */
    fun glimpse(w: Int, h: Int): java.awt.image.BufferedImage? {
        val p = player ?: return null
        val f = java.io.File.createTempFile("phoenixa", ".png")
        return try { if (p.snapshots().save(f, w, h)) javax.imageio.ImageIO.read(f) else null } catch (_: Exception) { null } finally { f.delete() }
    }

    /** The picture's own size and shape: width, height, width / height as seen */
    fun pictureSize(): Triple<Int, Int, Float>? = runCatching {
        val v = player?.media()?.info()?.videoTracks()?.firstOrNull() ?: return null
        val dot = if (v.sampleAspectRatio() > 0 && v.sampleAspectRatioBase() > 0) v.sampleAspectRatio().toFloat() / v.sampleAspectRatioBase() else 1f
        if (v.width() <= 0 || v.height() <= 0) null else Triple(v.width(), v.height(), v.width() * dot / v.height())
    }.getOrNull()

    // ---- libVLC gets its orders, and is asked where it is, on a thread of its own: on a slow line it can take
    // a moment to answer, and the buttons must never wait for that ----
    private val engine = java.util.concurrent.Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "player-engine").apply { isDaemon = true } }
    /** What libVLC said last (asked ten times a second) */
    @Volatile private var vlcTime = 0L
    @Volatile private var vlcLength = 0L
    @Volatile private var vlcState: State? = null
    /** Goes up with each new video: an answer about the one before doesn't count */
    @Volatile private var vlcRound = 0

    private fun cmd(block: (EmbeddedMediaPlayer) -> Unit) {
        val p = player ?: return
        runCatching { engine.execute { runCatching { block(p) } } }
    }

    private fun ask(p: EmbeddedMediaPlayer) {
        val round = vlcRound
        val t = p.status().time(); val l = p.status().length(); val s = p.status().state()
        if (round == vlcRound) { vlcTime = t; vlcLength = l; vlcState = s }
    }

    /** The last thing on libVLC's thread, once every order before it is done (stopping can take long on a slow line) */
    fun closeEngine(last: () -> Unit) {
        runCatching { engine.execute { runCatching(last) } }
        engine.shutdown()
    }

    /** Called once by the player window, with the player drawing into its video area */
    fun attach(p: EmbeddedMediaPlayer) {
        player = p
        engine.scheduleWithFixedDelay({ runCatching { ask(p) } }, 100, 100, java.util.concurrent.TimeUnit.MILLISECONDS)
        p.events().addMediaPlayerEventListener(object : MediaPlayerEventAdapter() {
            override fun playing(mediaPlayer: MediaPlayer) = ui { vlcState = State.PLAYING; onPlaying() }
            override fun paused(mediaPlayer: MediaPlayer) = ui { vlcState = State.PAUSED; isPlaying = false; buffering = false; report(paused = true); syncState() }
            override fun stopped(mediaPlayer: MediaPlayer) = ui { isPlaying = false }
            override fun finished(mediaPlayer: MediaPlayer) = ui { vlcState = State.ENDED; isPlaying = false; onEnded() }
            override fun error(mediaPlayer: MediaPlayer) = ui { onError() }
            override fun buffering(mediaPlayer: MediaPlayer, newCache: Float) = ui {
                val b = newCache < 100f
                if (b != buffering) { buffering = b; onBufferingChanged() }
            }
            override fun lengthChanged(mediaPlayer: MediaPlayer, newLength: Long) = ui { if (newLength > 0) duration = newLength }
            override fun elementaryStreamAdded(mediaPlayer: MediaPlayer, type: uk.co.caprica.vlcj.media.TrackType, id: Int) = ui { onTracksChanged() }
            override fun elementaryStreamDeleted(mediaPlayer: MediaPlayer, type: uk.co.caprica.vlcj.media.TrackType, id: Int) = ui { tracksVersion++ }
            override fun elementaryStreamSelected(mediaPlayer: MediaPlayer, type: uk.co.caprica.vlcj.media.TrackType, id: Int) = ui { tracksVersion++; quietVlc(); refreshSubs() }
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
        vlcLength.takeIf { it > 0 }?.let { duration = it }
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
                if (buffering && playWhenReady && error == null) networkTrouble(tr("The server is taking too long to respond."))
            }
        }
    }

    private fun syncState() {
        val st = vlcState
        if (st == State.PLAYING || st == State.PAUSED || st == State.BUFFERING) SyncPlay.onPlayerState(this, buffering)
    }

    private fun onTracksChanged() {
        tracksVersion++
        // Wait for the item details (to know its series) unless a choice was passed in
        if (!pendingApplied && (selection != null || item?.id == loadingId) && audioTracks().isNotEmpty()) applySelection()
        quietVlc()
        refreshSubs()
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
            load(it.id, pos * 10_000, next, startPaused = staysPaused(it.id))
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
        retryJob?.cancel()
        retryJob = scope.launch {
            delay(2_000L * netRetries)
            // (Unless another video was picked meanwhile)
            if (currentId == id) load(id, pos * 10_000, mode, startPaused = staysPaused(id))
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

    private var loadJob: Job? = null
    private var retryJob: Job? = null
    /** The current video was asked to wait before starting (SyncPlay) */
    private var pausedStart = false

    /** When a video has to be set up again: was it paused? Then it stays paused. */
    private fun staysPaused(id: String?): Boolean = if (loadedId == id) !playWhenReady else pausedStart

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
        vlcRound++; vlcTime = 0; vlcLength = 0; vlcState = State.OPENING
        val rate = speed; val vol = volume; val mute = muted; val id = currentId
        cmd {
            if (!runCatching { p.media().play(mrl, *opts) }.getOrDefault(false)) { ui { if (currentId == id) error = "Couldn't open the video" }; return@cmd }
            // (Questions asked while the video before was still closing don't count either)
            vlcRound++
            runCatching { p.controls().setRate(rate) }
            runCatching { p.audio().setVolume(vol); p.audio().isMute = mute }
        }
        applyFit()
        // Subtitle files next to the video (and online subtitles), added one after another in a fixed order
        if (subs.isNotEmpty()) scope.launch {
            delay(400)
            subs.forEach { s -> cmd { it.media().addSlave(MediaSlaveType.SUBTITLE, s.url, false) }; delay(150) }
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
        // Only the newest request counts: a slow answer for the video before must not replace this one
        loadJob?.cancel()
        retryJob?.cancel()
        pausedStart = startPaused
        clearSubs()
        val leaving = loadedId?.takeIf { it != itemId && !offline }
        if (leaving != null && currentId == leaving) previousPos = where()
        val leavingSource = source
        // The episode before: keep where it was left (or that it's finished), on this PC first
        item?.takeIf { leaving != null && currentId == leaving && it.id == leaving }?.let {
            WatchPosition.save(it, previousPos, duration, ended = finished || atEnd(), now = true)
        }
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
        loadJob = scope.launch {
            try {
                if (leaving != null && leavingSource != null && loadedId == leaving) {
                    WatchSaver.stopped(leaving, leavingSource, previousPos)
                    loadedId = null; source = null
                }
                // Ask the server for the item and the stream at the same time (faster start)
                val itemD = scope.async { api.item(itemId) }
                val srcD = scope.async {
                    val direct = streamMode == StreamMode.Direct
                    val progressive = streamMode == StreamMode.Progressive
                    api.playbackInfo(
                        itemId, startTicks,
                        if (direct) DeviceProfile.get() else DeviceProfile.converting(progressive),
                        allowDirect = direct,
                        forceDirect = direct && prefs.directPlayOnly,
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
                refreshSubs()
                // Watching a finished title again: take the "watched" tick off first, so the new
                // progress is saved and it shows under Continue watching
                if (!offline && it.played) {
                    runCatching { api.setPlayed(itemId, false, byHand = false) }
                    if (!isActive) return@launch
                    item = it.copy(played = false)
                }
                WatchSaver.started(itemId, src, startTicks)
                startProgressLoop()
                nextEpisode = null
                if (it.isEpisode && it.seriesId != null) {
                    val next = runCatching {
                        val all = api.episodes(it.seriesId)
                        // Specials (season 0) aren't "next" after a normal episode
                        val eps = if (it.parentIndexNumber == 0) all else all.filter { e -> e.parentIndexNumber != 0 }
                        val i = eps.indexOfFirst { e -> e.id == it.id }
                        if (i >= 0) eps.getOrNull(i + 1) else null
                    }.getOrNull()
                    if (isActive) nextEpisode = next
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                // Couldn't reach the server: try again a few times, then show the error
                if (e is java.io.IOException && netRetries < maxRetries) networkTrouble(e.message ?: tr("Network error"))
                else error = (lastErrors + (e.message ?: tr("Couldn't start playback"))).joinToString("\n")
            }
        }
    }

    /** Playing a downloaded file (no server needed) */
    var offline by mutableStateOf(false); private set

    /** Play a download from this PC */
    fun loadLocal(rec: org.phoenicx.nova.download.DownloadRec, startMs: Long) {
        val src = org.phoenicx.nova.download.Downloads.sourceFor(rec) ?: run { error = tr("This download is missing. Delete it and download it again."); return }
        progressJob?.cancel()
        loadJob?.cancel()
        retryJob?.cancel()
        clearSubs()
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
            var n = 0
            while (isActive) {
                delay(5_000)
                if (loadedId == rec.id && !finished) {
                    // (The whole downloads list is written each time, so not too often)
                    if (++n % 4 == 0) org.phoenicx.nova.download.Downloads.saveResume(rec.id, where())
                    keepPosition()
                }
            }
        }
    }

    private fun startProgressLoop() {
        progressJob?.cancel()
        progressJob = scope.launch {
            var n = 0
            while (isActive) {
                delay(5_000)
                keepPosition()
                if (++n % 2 == 0) report(paused = !isPlaying)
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
        val t = vlcTime
        return if (t > 0) t else lastPos
    }

    // ---- The phone as this PC's remote ----
    fun goTo(ms: Long) {
        val target = ms.coerceIn(0, if (duration > 0) (duration - 1000).coerceAtLeast(0) else Long.MAX_VALUE)
        seekJob?.cancel()
        pendingSeek = target
        pendingUntil = System.currentTimeMillis() + 4000
        position = target
        if (SyncPlay.inGroup) SyncPlay.requestSeek(target) else cmd { it.controls().setTime(target) }
    }

    fun tellPlace() = report(paused = !playWhenReady)

    private fun atEnd() = vlcState == State.ENDED

    /** Remember the place on this PC ([now]: PHOENIXA may be closing) */
    private fun keepPosition(now: Boolean = false) {
        val it = item ?: return
        if (finished || loadedId != it.id || currentId != it.id) return
        WatchPosition.save(it, where(), duration, now = now)
    }

    /** Hands the place to the server for the last time (leaving the player, or the app is closing) */
    fun saveStopped() {
        val id = loadedId ?: return
        // (A finished download has already been closed)
        if (offline && finished) return
        val pos = if (id == currentId) where() else previousPos
        if (id == currentId) item?.takeIf { it.id == id }?.let { WatchPosition.save(it, pos, duration, ended = finished || atEnd(), now = true) }
        WatchSaver.stopped(id, source.takeIf { !offline }, pos)
    }

    private fun report(paused: Boolean) {
        if (offline) return
        val src = source ?: return
        val it = item ?: return
        // Only for the video that's really in the player (not the previous episode while the next one loads)
        if (loadedId != it.id) return
        val ticks = where().coerceAtLeast(0) * 10_000
        val chosen = selection?.takeIf { s -> s.mediaSourceId == null || s.mediaSourceId == src.mediaSourceId }
        WatchSaver.progress(it.id, src, ticks, paused, chosen, unknownLength = it.runTimeTicks <= 0)
    }

    fun tick() {
        if (player == null) return
        val t = vlcTime.coerceAtLeast(0)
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
            if (frozenTicks == 16) cmd { it.controls().setTime(t + 200) }
            if (frozenTicks == 40) { frozenTicks = 0; networkTrouble("The video stopped moving.") }
        } else frozenTicks = 0
        lastTick = t
        if (position > 0 && !buffering) lastPos = position
        val d = vlcLength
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
                // Tell the server it's watched (later, when there's no internet now)
                item?.let { WatchPosition.save(it, duration, duration, ended = true, now = true) }
                WatchPosition.sync()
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
        // After a long pause the server may have closed the connection: start reading again from the
        // same point (a clean picture, not blocks) instead of carrying on from a half-read stream
        if (!offline && pausedAt > 0 && System.currentTimeMillis() - pausedAt > 90_000) {
            val t = vlcTime
            if (t > 0) cmd { it.controls().setTime(t) }
        }
        pausedAt = 0L
        cmd { it.controls().play() }
    }
    private fun pause() {
        playWhenReady = false
        pausedAt = System.currentTimeMillis()
        cmd { it.controls().setPause(true) }
    }

    fun togglePlay() {
        if (SyncPlay.inGroup) {
            // Ask the group; the server tells everyone (us too) when to pause or play
            if (playWhenReady) SyncPlay.requestPause() else SyncPlay.requestUnpause()
            return
        }
        val st = vlcState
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
        cmd { it.controls().setTime(target) }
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
        val target = (from + ms).coerceIn(0, if (duration > 0) (duration - 1000).coerceAtLeast(0) else Long.MAX_VALUE)
        val more = nowMs - lastSeekAt < 900
        seekBurst = if (nowMs - lastSeekAt < 900 && seekBurst != 0L && (seekBurst > 0) == (ms > 0)) seekBurst + ms else ms
        lastSeekAt = nowMs
        seekBurstId++
        pendingSeek = target
        pendingUntil = nowMs + 5000
        position = target
        seekJob?.cancel()
        seekJob = scope.launch {
            // One press: at once. Several quickly: wait for the last one, so it loads only once
            delay(if (more) 250 else 90)
            if (SyncPlay.inGroup) SyncPlay.requestSeek(target)
            else cmd { it.controls().setTime(target) }
            pendingUntil = System.currentTimeMillis() + 4000
        }
    }

    // ---------------------------------------------------------------- tracks

    private fun setSound(id: Int) = cmd { it.audio().setTrack(id); ui { tracksVersion++ } }
    private fun setSub(id: Int) = cmd { it.subpictures().setTrack(id); ui { tracksVersion++ } }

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
            val drawn = ownFirst   // PHOENIXA draws this one itself
            var anySelected = false
            subTracks().forEachIndexed { i, t ->
                val idx = src?.let { subStreamIndex(it, i) }
                val js = idx?.let { k -> src.streams.firstOrNull { it.index == k } }
                val ext = src?.externalSubs?.firstOrNull { it.index == idx }
                val (label, detail) = when {
                    js != null -> Lang.label(js)
                    ext != null -> (Lang.name(ext.language)?.let { org.phoenicx.nova.i18n.I18n.spoken(it) } ?: ext.title) to tr("External file")
                    else -> t.description().ifBlank { "Subtitle ${i + 1}" } to ""
                }
                val sel = if (drawn != null) idx == drawn else t.id() == cur
                if (sel) anySelected = true
                out += TrackOption(label, detail, sel, t.id(), i, js?.language ?: ext?.language, idx)
            }
            out.add(0, TrackOption(tr("Off"), "", !anySelected, null, -1))
        }
        return out
    }

    /**
     * While transcoding the server sends one sound track (and burns picture subtitles into the video),
     * so list every track the file has; picking one asks the server again from the same spot.
     */
    private fun transcodeTracks(type: Int, src: PlaybackSource): List<TrackOption> {
        // (The server's own words, not to be translated)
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
                ownFirst != null -> ownFirst!!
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
        if (type == TRACK_TEXT) out.add(0, TrackOption(tr("Off"), "", chosen == -1, null, -1, streamIndex = -1))
        return out
    }

    /** Start again from the current spot with the current choices (transcoding track changes) */
    private fun reloadHere() {
        val it = item ?: return
        load(it.id, where().coerceAtLeast(0) * 10_000, mode, selection, startPaused = staysPaused(it.id))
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
            opt.vlcId?.let { setSound(it) }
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
            wantFirst = newSub
            leaveOwn(newSub)
            if (ownFirst == null) setSub(opt.vlcId ?: -1)
            refreshSubs()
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
            audioTracks().getOrNull(k)?.let { setSound(it.id()) }
        }
        applySubtitle(sel)
        tracksVersion++
    }

    private fun applySubtitle(sel: PlaySelection) {
        val src = source ?: return
        val p = player ?: return
        val want = sel.subtitleIndex
        if (want != null) { wantFirst = want; leaveOwn(want) }
        when {
            want == null -> {}
            want == -1 -> setSub(-1)
            ownFirst == want -> quietVlc()
            else -> {
                val subs = subTracks()
                val k = subs.indices.firstOrNull { subStreamIndex(src, it) == want }
                if (k != null) setSub(subs[k].id())
                else if (src.isTranscoding) setSub(-1)
            }
        }
        refreshSubs()
    }

    // ---- Subtitles PHOENIXA draws itself (SubtitleLayer): another look, or two at the same time ----

    /** What the first and the second subtitle say right now */
    var cues by mutableStateOf<List<SubCue>>(emptyList()); private set
    var secondCues by mutableStateOf<List<SubCue>>(emptyList()); private set
    /** The first subtitle's number when PHOENIXA draws it (null: libVLC does, or it's off) */
    private var ownFirst by mutableStateOf<Int?>(null)
    val drawsFirst: Boolean get() = ownFirst != null
    /** The second subtitle's number (null = off) */
    private var secondIndex by mutableStateOf<Int?>(null)
    /** One is chosen and shown together with the first */
    val secondOn: Boolean get() = secondIndex != null
    /** libVLC draws the first one, at its fixed place at the bottom */
    val firstElsewhere: Boolean get() = ownFirst == null
    private var firstLines: List<SubCue> = emptyList()
    private var secondLines: List<SubCue> = emptyList()
    /** The first subtitle that was asked for (-1 = off, null = whatever libVLC shows) */
    private var wantFirst: Int? = null
    private var firstJob: Job? = null
    private var secondJob: Job? = null
    /** Subtitles already fetched for this title, and those that couldn't be */
    private val texts = HashMap<String, List<SubCue>>()
    private val noText = HashSet<String>()
    private fun textKey(index: Int) = "${currentId}|${source?.mediaSourceId}|$index"

    private fun clearSubs() {
        firstJob?.cancel(); secondJob?.cancel()
        cues = emptyList(); secondCues = emptyList(); firstLines = emptyList(); secondLines = emptyList()
        ownFirst = null; secondIndex = null; wantFirst = null; noText.clear()
    }

    /** Another first subtitle (or none) is wanted now: stop drawing the old one */
    private fun leaveOwn(index: Int?) {
        if (ownFirst == index) return
        firstJob?.cancel(); firstJob = null
        ownFirst = null; firstLines = emptyList(); cues = emptyList()
    }

    /** libVLC switches a film's own subtitle on by itself: not while PHOENIXA draws the lines */
    private fun quietVlc() {
        if (ownFirst != null) cmd { if (it.subpictures().track() >= 0) it.subpictures().setTrack(-1) }
    }

    /** The first subtitle's number (-1 = off) */
    private fun firstIndex(): Int = ownFirst ?: wantFirst ?: tracks(TRACK_TEXT).firstOrNull { it.selected }?.streamIndex ?: -1

    private fun subStream(index: Int) = source?.streams?.firstOrNull { it.type == "Subtitle" && it.index == index }

    /** A first subtitle is on (the second one is shown next to it) */
    fun firstSubOn(): Boolean = firstIndex() >= 0
    /** The first one is made of pictures (Blu-ray, DVD): those can't be moved */
    fun firstIsPicture(): Boolean = subStream(firstIndex())?.isTextSubtitle == false

    private suspend fun textOf(index: Int): List<SubCue>? {
        val src = source ?: return null
        val id = currentId ?: return null
        val key = textKey(index)
        texts[key]?.let { return it }
        val url = src.externalSubs.firstOrNull { it.index == index }?.url
            ?: "${api.server}/Videos/$id/${src.mediaSourceId}/Subtitles/$index/0/Stream.vtt?ApiKey=${prefs.token}&api_key=${prefs.token}"
        val got = SubText.load(url)
        if (got != null) texts[key] = got else noText += key
        return got
    }

    /**
     * Decides who draws what. libVLC goes on showing a film's own subtitle in the usual look (it needs nothing from the
     * server); with another look, or a second subtitle, PHOENIXA fetches the text and takes over when it's there.
     */
    fun refreshSubs(force: Boolean = false) {
        if (source == null || currentId == null || !pendingApplied) return
        chooseSecond()
        val first = firstIndex()
        val st = subStream(first)
        val own = first >= 0 && st?.isTextSubtitle == true && textKey(first) !in noText && (st.isExternal || secondOn || SubLook.changed || force)
        if (!own || ownFirst == first || firstJob?.isActive == true) return
        val id = currentId
        firstJob = scope.launch {
            val lines = textOf(first)
            if (currentId != id || firstIndex() != first) return@launch
            if (lines == null) {
                if (!st!!.isExternal) org.phoenicx.nova.platform.Toast.show(tr("The server couldn't hand over this subtitle's text, so its look can't be changed."), long = true)
                return@launch
            }
            firstLines = lines
            ownFirst = first
            quietVlc()
            tracksVersion++
        }
    }

    // ---- The second subtitle ----
    /** A film remembers its own choice, a series one for all its episodes */
    private fun secondKey(): String? = item?.takeIf { it.id == currentId }?.let { it.seriesId ?: it.id }

    /** Subtitles that can be shown as the second one: text ones, except the one already shown first */
    fun secondTracks(): List<TrackOption> {
        val src = source ?: return emptyList()
        val first = firstIndex()
        if (first < 0) return emptyList()
        return src.streams.filter { it.type == "Subtitle" && it.isTextSubtitle && it.index != first && textKey(it.index) !in noText }.map { s ->
            val (label, detail) = Lang.label(s)
            TrackOption(label, detail, s.index == secondIndex, null, -1, s.language, s.index)
        }
    }

    /** Subtitles this video has that can't be the second one, because they're pictures (PGS, DVD) */
    fun secondPictures(): List<Pair<String, String>> {
        val first = firstIndex()
        return source?.streams.orEmpty().filter { it.type == "Subtitle" && !it.isTextSubtitle && it.index != first }.map { Lang.label(it) }
    }

    /** The very track picked (a language can be there more than once); the language counts for the next episode */
    private var secondPick: Int? = null
    private var secondFor: Pair<String, String>? = null

    /** Picked in the player: null = off */
    fun selectSecond(opt: TrackOption?) {
        secondPick = opt?.streamIndex
        val choice = if (opt == null) "off" else opt.language ?: "?"
        secondKey()?.let { prefs.setSecondSubFor(it, choice); secondFor = it to choice }
        refreshSubs()
        tracksVersion++
    }

    /** The second subtitle that belongs to this title */
    private fun chooseSecond() {
        val key = secondKey() ?: return
        val want = secondFor?.takeIf { it.first == key }?.second ?: prefs.secondSubFor(key) ?: prefs.secondSubLang ?: "off"
        val list = if (want == "off") emptyList() else secondTracks()
        val same = list.filter { if (want == "?") it.language == null else Lang.same(it.language, want) }
        val pick = same.firstOrNull { it.streamIndex != null && it.streamIndex == secondPick }
            ?: same.firstOrNull { o -> subStream(o.streamIndex ?: -1)?.isForced != true } ?: same.firstOrNull()
        val index = pick?.streamIndex
        if (index == secondIndex) return
        secondJob?.cancel()
        secondIndex = index; secondLines = emptyList(); secondCues = emptyList()
        if (index == null) return
        val id = currentId
        secondJob = scope.launch {
            val slow = launch { delay(4_000); org.phoenicx.nova.platform.Toast.show(tr("The server is getting the second subtitle ready. It appears by itself (a big film can take a few minutes)."), long = true) }
            val lines = textOf(index)
            slow.cancel()
            if (currentId != id || secondIndex != index) return@launch
            if (lines == null) {
                org.phoenicx.nova.platform.Toast.show(tr("The server couldn't hand over the second subtitle ({0}).", pick.label), long = true)
                secondIndex = null
            } else secondLines = lines
            tracksVersion++
        }
    }

    private var clockAt = 0L
    private var clockMs = -1L

    /** The film's time, exact enough for subtitles (libVLC's own clock moves in steps of a quarter second) */
    private fun exactTime(): Long {
        pendingSeek?.let { return it }
        val t = vlcTime
        val now = System.nanoTime()
        if (t != clockMs) { clockMs = t; clockAt = now }
        if (!isPlaying || buffering) return t
        return t + (((now - clockAt) / 1_000_000).coerceAtMost(600) * speed).toLong()
    }

    /** Which lines are on now (called many times a second while there are any) */
    fun subTick() {
        val t = exactTime()
        fun at(l: List<SubCue>) = if (t < 0 || l.isEmpty()) emptyList() else l.filter { t >= it.startMs && t < it.endMs }
        val a = if (ownFirst != null) at(firstLines) else emptyList()
        val b = if (secondIndex != null) at(secondLines) else emptyList()
        if (a != cues) cues = a
        if (b != secondCues) secondCues = b
    }

    // ---- Subtitles from the internet (the server's OpenSubtitles plugin) ----
    suspend fun searchSubtitles(lang3: String): Pair<List<org.phoenicx.nova.data.RemoteSubs.Result>, String?> {
        val it = item ?: return emptyList<org.phoenicx.nova.data.RemoteSubs.Result>() to tr("Still loading, try again in a moment")
        return org.phoenicx.nova.data.RemoteSubs.search(it.id, lang3)
    }

    /** Download it to the server, then switch to it right here. Returns an error message, or null. */
    suspend fun downloadSubtitle(sub: RemoteSubs.Result, asSecond: Boolean = false): String? {
        val cur = item ?: return tr("Still loading")
        val (added, err) = RemoteSubs.download(cur.id, source?.mediaSourceId, sub)
        if (added == null) return err
        // Every track may have a new number now: keep the sound and the first subtitle on the same ones
        source?.streams?.let { old ->
            val now = RemoteSubs.streamsNow
            val base = selection ?: PlaySelection(mediaSourceId = source?.mediaSourceId)
            val sound = base.audioIndex ?: tracks(TRACK_AUDIO).firstOrNull { it.selected }?.streamIndex
            val first = base.subtitleIndex ?: firstIndex()
            selection = base.copy(audioIndex = RemoteSubs.renumber(sound, old, now), subtitleIndex = RemoteSubs.renumber(first, old, now))
        }
        texts.clear(); noText.clear()
        if (asSecond) {
            val lang = added.language ?: "?"
            secondPick = added.index
            secondKey()?.let { prefs.setSecondSubFor(it, lang); secondFor = it to lang }
            reloadHere()
            return null
        }
        Lang.rememberSubtitle(added.language, off = false, seriesId = cur.seriesId)
        selection = (selection ?: PlaySelection(mediaSourceId = source?.mediaSourceId)).copy(subtitleIndex = added.index)
        reloadHere()
        return null
    }

    // ---- SyncPlay: the server drives the player ----
    /** Called when the group wants us to stop (the window closes the player) */
    var onSyncStop: (() -> Unit)? = null

    override val syncItemId: String? get() = if (loadedId == currentId) currentId else null
    override val syncPositionMs: Long get() = vlcTime.coerceAtLeast(0)
    override val syncPlayWhenReady: Boolean get() = playWhenReady
    override val syncReady: Boolean get() {
        val st = vlcState
        // Paused at the right point counts as ready (libVLC may not finish "loading" while paused)
        return st == State.PAUSED || (st == State.PLAYING && !buffering)
    }
    override fun syncLoad(itemId: String, startMs: Long) {
        if (speed != 1f) { speed = 1f; cmd { it.controls().setRate(1f) } }
        load(itemId, startMs * 10_000, StreamMode.Direct, sel = null, startPaused = true)
    }
    override fun syncPlay() = play()
    override fun syncPause() = pause()
    override fun syncSeek(ms: Long) { cmd { it.controls().setTime(ms) }; position = ms }
    override fun syncStop() { pause(); onSyncStop?.invoke() }

    fun release() {
        stallJob?.cancel()
        val pos = where()
        if (offline) currentId?.let { id ->
            if (!finished && pos > 0) org.phoenicx.nova.download.Downloads.saveResume(id, pos)
        }
        progressJob?.cancel()
        saveStopped()
        // (libVLC itself is stopped on its own thread, see PlayerHost.close)
        scope.cancel()
    }

    @Suppress("unused")
    private fun streamFor(index: Int?): MediaStreamInfo? = source?.streams?.firstOrNull { it.index == index }
}
