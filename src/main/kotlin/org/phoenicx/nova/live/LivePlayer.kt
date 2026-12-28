package org.phoenicx.nova.live

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.phoenicx.nova.NovaApp
import org.phoenicx.nova.data.Lang
import org.phoenicx.nova.i18n.I18n
import org.phoenicx.nova.i18n.tr
import org.phoenicx.nova.player.DeviceProfile
import org.phoenicx.nova.player.TRACK_AUDIO
import org.phoenicx.nova.player.WatchSaver
import uk.co.caprica.vlcj.player.base.MediaPlayer
import uk.co.caprica.vlcj.player.base.MediaPlayerEventAdapter
import uk.co.caprica.vlcj.player.embedded.EmbeddedMediaPlayer
import java.util.concurrent.TimeUnit

/**
 * Plays one live channel after another (with libVLC) and keeps it going by itself: a stream that drops, stalls or
 * whose picture freezes is opened again; a link that doesn't start is tried in the other ways it could be meant.
 */
class LivePlayer(val channels: List<Channel>, start: Int) {
    var index by mutableIntStateOf(start.coerceIn(0, (channels.size - 1).coerceAtLeast(0))); private set
    val channel: Channel get() = channels[index]

    /** Pause was pressed (not: loading) */
    var paused by mutableStateOf(false); private set
    var buffering by mutableStateOf(true); private set
    var reconnecting by mutableStateOf(false); private set
    /** The channel's picture (or its sound, for radio) is there */
    var started by mutableStateOf(false); private set
    var trouble by mutableStateOf<Trouble?>(null); private set
    /** A word to the viewer that goes away by itself */
    var hint by mutableStateOf<Pair<Long, String>?>(null); private set
    /** Goes up when the channel's sounds and subtitles have changed */
    var tracksTick by mutableIntStateOf(0); private set
    /** For "Info": what is really playing */
    var facts by mutableStateOf<List<String>>(emptyList()); private set

    private val prefs = NovaApp.instance.prefs
    var volume by mutableStateOf(prefs.volume.coerceIn(0, 100)); private set
    var muted by mutableStateOf(false); private set
    var fit by mutableIntStateOf(0); private set
    private var screenW = 16; private var screenH = 9

    class Trouble(val title: String, val text: String, val detail: String)

    private class Way(val url: String, val options: List<String> = emptyList())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var ways = ArrayDeque<Way>()
    private var way: Way? = null
    private var patient = false
    private var hasPlayed = false
    private var reconnects = 0
    private var stalls = 0
    // Chosen once, kept for the next channels
    private var audioLang: String? = null
    private var textLang: String? = null
    private var textOff = true
    private var chosen = false
    private var pausedAt = 0L
    private var told = false
    private var beginJob: Job? = null
    private var againJob: Job? = null
    private var checkJob: Job? = null

    private fun now() = System.nanoTime() / 1_000_000

    // ---- libVLC gets its orders on a thread of its own: it can take a moment, and the buttons never wait for it ----
    private val engine = java.util.concurrent.Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "live-engine").apply { isDaemon = true } }
    private var player: EmbeddedMediaPlayer? = null
    /** Goes up with each stream that is opened: what libVLC says about the one before doesn't count */
    private var round = 0
    @Volatile private var engineRound = -1

    private fun cmd(block: (EmbeddedMediaPlayer) -> Unit) {
        val p = player ?: return
        runCatching { engine.execute { runCatching { block(p) } } }
    }
    private fun ui(block: () -> Unit) { val r = engineRound; scope.launch { if (r == round) block() } }

    /** Called once by the player window, with the player drawing into its video area */
    fun attach(p: EmbeddedMediaPlayer) {
        player = p
        p.events().addMediaPlayerEventListener(object : MediaPlayerEventAdapter() {
            override fun buffering(mediaPlayer: MediaPlayer, newCache: Float) = ui { cache(newCache) }
            override fun finished(mediaPlayer: MediaPlayer) = ui { ended() }
            override fun error(mediaPlayer: MediaPlayer) = ui { ended() }
            override fun elementaryStreamAdded(mediaPlayer: MediaPlayer, type: uk.co.caprica.vlcj.media.TrackType, id: Int) = ui { tracks() }
            override fun elementaryStreamDeleted(mediaPlayer: MediaPlayer, type: uk.co.caprica.vlcj.media.TrackType, id: Int) = ui { tracksTick++ }
            override fun elementaryStreamSelected(mediaPlayer: MediaPlayer, type: uk.co.caprica.vlcj.media.TrackType, id: Int) = ui { tracksTick++ }
        })
        play()
        runCatching { engine.scheduleWithFixedDelay({ runCatching { measure(p) } }, 500, 500, TimeUnit.MILLISECONDS) }
    }

    fun noEngine(why: String?) { buffering = false; trouble = Trouble(tr("This device can't play this channel"), why ?: "", "") }

    /** Leaving the player (libVLC itself is stopped in [closeEngine]) */
    fun release() { round++; letGo(); scope.cancel() }
    fun closeEngine(last: () -> Unit) { runCatching { engine.execute { runCatching(last) } }; engine.shutdown() }

    /** The name changes at once; the stream only starts when the button has been still for a moment */
    fun go(to: Int) {
        if (channels.isEmpty()) return
        index = ((to % channels.size) + channels.size) % channels.size
        LiveTv.playingIndex = index
        patient = false; reopened = false
        stopNow()
        paused = false; started = false; trouble = null; reconnecting = false; buffering = true; facts = emptyList()
        beginJob = scope.launch { delay(350); play() }
    }
    fun step(by: Int) { if (channels.size > 1) go(index + by) }
    fun retry() { patient = true; reopened = false; play() }

    private fun stopNow() {
        beginJob?.cancel(); againJob?.cancel(); checkJob?.cancel()
        way = null; round++
        letGo()
        cmd { it.controls().stop() }
    }

    fun toggle() { if (paused) resume() else pause() }
    fun pause() { if (paused || trouble != null) return; paused = true; pausedAt = now(); cmd { it.controls().setPause(true) } }
    fun resume() {
        if (trouble != null) { retry(); return }
        if (!paused) return
        paused = false
        // After a longer pause: on with what's on now
        if (now() - pausedAt > 15_000) { again() } else cmd { it.controls().setPause(false) }
    }

    private fun play() {
        stopNow()
        val c = channel
        LiveTv.playingIndex = index
        trouble = null; reconnecting = false; started = false; paused = false; buffering = true
        hasPlayed = false; reconnects = 0; told = false; stalls = weak[c.url] ?: 0; pictureFrozen = 0
        c.itemId?.let { return fromServer(it) }
        // As it is; as a stream list (links that don't say so); with the other ending
        val low = c.url.lowercase(); val bare = low.substringBefore('?')
        ways = ArrayDeque<Way>().apply {
            add(Way(c.url))
            if (!low.contains(".m3u8") && !low.contains(".mpd") && low.startsWith("http")) add(Way(c.url, listOf(":demux=adaptive")))
            if (low.endsWith(".ts")) add(Way(c.url.dropLast(3) + ".m3u8"))
            else if (bare.endsWith(".m3u8") && bare.length == low.length) add(Way(c.url.dropLast(5) + ".ts"))
        }
        next()
    }

    // ---- A channel of the server's own Live TV ----
    private var opening: Job? = null
    private var held: Pair<String, org.phoenicx.nova.data.JellyfinApi.LiveStream>? = null
    private val api get() = NovaApp.instance.api

    private fun fromServer(id: String) {
        opening = scope.launch {
            try {
                val profile = withContext(Dispatchers.IO) { DeviceProfile.get() }
                val me = coroutineContext[Job]
                // Left while the server is still tuning in: it's told as soon as it has the channel, or it would keep it
                val s = withContext(kotlinx.coroutines.NonCancellable) {
                    api.openChannel(id, profile).also { if (me?.isActive == false) api.reportLive("/Stopped", id, it) }
                }
                if (me?.isActive == false) throw kotlinx.coroutines.CancellationException()
                held = id to s
                ways = ArrayDeque<Way>().apply { add(Way(s.url)) }
                next()
                api.reportLive("", id, s)
                while (isActive) { delay(30_000); api.reportLive("/Progress", id, s, paused) }
            } catch (e: kotlinx.coroutines.CancellationException) { throw e
            } catch (e: Exception) {
                buffering = false
                trouble = Trouble(tr("Channel unavailable"), tr("Your server couldn't open this channel."), e.message ?: "")
            }
        }
    }

    /** The server can free the channel (also when PHOENIXA is closing) */
    private fun letGo() {
        opening?.cancel(); opening = null
        val (id, s) = held ?: return
        held = null
        WatchSaver.also { api.reportLive("/Stopped", id, s) }
    }

    private fun next() { ways.removeFirst().let { way = it; load(it) } }

    private fun load(w: Way) {
        val c = channel
        val r = ++round
        buffering = true; chosen = false
        now().let { openedAt = it; movedAt = it; pictureAt = it }
        lastMoved = -1L; lastPictures = -1; dryAt = 0L
        // On a connection that is only just fast enough, more is collected before it goes on
        val cache = longArrayOf(1_500, 3_000, 6_000, 10_000)[stalls.coerceIn(0, 3)]
        val opts = (w.options + listOfNotNull(
            ":network-caching=$cache", ":live-caching=$cache", ":http-reconnect",
            ":http-user-agent=" + (c.userAgent ?: BROWSER), c.referer?.let { ":http-referrer=$it" },
        )).toTypedArray()
        val vol = volume; val mute = muted
        cmd { p ->
            engineRound = r
            if (!p.media().play(w.url, *opts)) { scope.launch { if (r == round) ended() }; return@cmd }
            p.audio().setVolume(vol); p.audio().isMute = mute
        }
        applyFit()
    }

    // ---- What the look twice a second goes by ----
    private var openedAt = 0L
    private var lastMoved = -1L
    private var movedAt = 0L
    private var lastPictures = -1
    private var pictureAt = 0L
    private var pictureFrozen = 0
    private var dryAt = 0L

    private fun measure(p: EmbeddedMediaPlayer) {
        val r = engineRound
        val info = p.media().info() ?: return
        val s = info.statistics() ?: return
        val shown = s.picturesDisplayed(); val lost = s.picturesLost(); val sound = s.decodedAudio()
        val v = info.videoTracks().orEmpty().firstOrNull(); val a = info.audioTracks().orEmpty()
        val at = runCatching { p.audio().track() }.getOrDefault(-1)
        val now = a.firstOrNull { it.id() == at } ?: a.firstOrNull()
        fun mbit(x: Float) = String.format(java.util.Locale.US, "%.1f", x * 8)
        val lines = listOfNotNull(
            v?.takeIf { it.width() > 0 }?.let {
                listOfNotNull("${it.width()}×${it.height()}", if (it.frameRateBase() > 0 && it.frameRate() > 0) "${Math.round(it.frameRate().toDouble() / it.frameRateBase())} fps" else null, codec(it.codecName())).joinToString(" · ")
            },
            now?.let { listOfNotNull(codec(it.codecName()), sound(it.channels()), it.rate().takeIf { x -> x > 0 }?.let { x -> "${x / 1000} kHz" }).joinToString(" · ") },
            tr("Pictures shown: {0}, lost: {1}", shown, lost),
            maxOf(s.demuxBitrate(), s.inputBitrate()).takeIf { it > 0 }?.let { tr("Connection: {0} Mbps", mbit(it)) },
        )
        scope.launch { if (r == round) look(shown, sound, v != null, lines) }
    }

    private fun look(pictures: Int, sound: Int, video: Boolean, lines: List<String>) {
        val t = now()
        facts = lines
        if (way == null || paused) { movedAt = t; pictureAt = t; return }
        val moved = pictures.toLong() + sound
        if (moved != lastMoved) {
            if (lastMoved >= 0 && moved > lastMoved && (pictures > 0 || (!video && sound > 0) || t - openedAt > 6_000 && sound > 0)) {
                if (!hasPlayed) { hasPlayed = true; tracks() }
                started = true; reconnects = 0; reconnecting = false; buffering = false; reopened = false
            }
            lastMoved = moved; movedAt = t
        }
        if (!hasPlayed) {
            if (t - openedAt > (if (patient) 40_000 else 18_000)) { openedAt = t; nextOr(slow = true) }
            return
        }
        // Nothing arrives any more: open it again
        if (t - movedAt > 9_000) { movedAt = t; again(); return }
        // The sound goes on but the picture stands still: a new start helps
        if (video && pictures > 0) {
            if (pictures != lastPictures) { lastPictures = pictures; pictureAt = t }
            else if (t - pictureAt > 7_000) {
                pictureAt = t; pictureFrozen++
                if (pictureFrozen <= 3) again() else if (pictureFrozen == 4) hint = t to tr("This channel's video is too heavy for this device")
            }
        } else pictureAt = t
    }

    /** It ran dry while playing: from the second time on more is collected the next time it's opened */
    private fun cache(percent: Float) {
        val dry = percent < 100f
        if (dry && started && !buffering && !reconnecting && !paused) {
            buffering = true
            val t = now()
            if (t - dryAt > 3_000 && t - openedAt > 8_000) {
                dryAt = t; stalls = (stalls + 1).coerceAtMost(3); weak[channel.url] = stalls
                if (stalls >= 2) again()
            }
        } else if (!dry && started) buffering = false
    }

    /** Something live doesn't end: the connection was cut, or it couldn't be opened at all */
    private fun ended() {
        if (way == null) return
        if (hasPlayed) {
            if (reconnects >= 12) { giveUp(false); return }
            reconnecting = true; buffering = true
            againJob?.cancel()
            againJob = scope.launch { delay(if (reconnects < 5) 1000L else 3000L); again() }
        } else nextOr(slow = false)
    }

    private fun again() {
        val w = way ?: return
        if (reconnects >= 12) { giveUp(false); return }
        reconnects++
        reconnecting = started
        load(w)
    }

    private fun nextOr(slow: Boolean) { if (ways.isNotEmpty()) next() else giveUp(slow) }

    /** The server's own channel was opened a second time already */
    private var reopened = false

    private fun giveUp(slow: Boolean) {
        // The server ended its stream meanwhile (restarted, or somebody stopped it): asked once for a new one
        if (channel.itemId != null && !reopened) { reopened = true; play(); return }
        way = null; round++
        againJob?.cancel()
        cmd { it.controls().stop() }
        reconnecting = false
        val c = channel
        checkJob?.cancel()
        // libVLC doesn't say why: ask the channel's address itself
        checkJob = scope.launch {
            val t = withContext(Dispatchers.IO) { explain(c, slow) }
            buffering = false
            trouble = t
        }
    }

    private fun explain(c: Channel, slow: Boolean): Trouble {
        var code = 0; var lost = false; var late = slow; var detail = ""; var locked = false
        if (c.url.startsWith("http", true) && c.itemId == null) try {
            val req = Request.Builder().url(c.url).header("User-Agent", c.userAgent ?: BROWSER).apply { c.referer?.let { header("Referer", it) } }.build()
            http.newCall(req).execute().use { r ->
                code = r.code
                if (r.isSuccessful && c.url.contains(".m3u8", true)) {
                    val text = r.peekBody(200_000).string()
                    locked = Regex("#EXT-X-(SESSION-)?KEY:[^\n]*(SAMPLE-AES|widevine|playready|com\\.apple)", RegexOption.IGNORE_CASE).containsMatchIn(text)
                }
            }
            if (code !in 200..299) detail = "HTTP $code"
        } catch (_: java.net.SocketTimeoutException) { late = true
        } catch (_: java.net.UnknownHostException) { lost = true
        } catch (_: java.net.ConnectException) { lost = true
        } catch (_: Exception) {}
        val (a, b) = when {
            locked -> tr("Protected channel") to tr("It only plays in the broadcaster's own app.")
            code in listOf(401, 403, 451, 458) -> tr("Channel unavailable") to tr("Its server doesn't allow it here. Some channels only work in certain countries.")
            code in listOf(404, 410) -> tr("Channel offline") to tr("Its link doesn't work any more, or it isn't broadcasting now.")
            code >= 500 -> tr("The channel's server has a problem") to tr("Try again a little later.")
            lost -> tr("Can't reach the channel") to tr("Its server is switched off, or there is no internet.")
            late -> tr("The channel doesn't answer") to tr("Its server is very slow or off. Try again waits longer.")
            else -> tr("Channel unavailable") to tr("What its server sent can't be played.")
        }
        return Trouble(a, b, detail)
    }

    // ---- Picture and sound ----
    fun sized(w: Int, h: Int) { screenW = w.coerceAtLeast(1); screenH = h.coerceAtLeast(1); applyFit() }
    val fitLabel: String get() = listOf(tr("Fit to screen"), tr("Zoom to fill"), tr("Stretch"))[fit]
    fun cycleFit() { fit = (fit + 1) % 3; applyFit() }
    private fun applyFit() {
        val ratio = "$screenW:$screenH"; val f = fit
        cmd { p ->
            p.video().setCropGeometry(if (f == 1) ratio else null)
            p.video().setAspectRatio(if (f == 2) ratio else null)
        }
    }

    fun changeVolume(v: Int) {
        volume = v.coerceIn(0, 100); prefs.volume = volume
        if (volume > 0) muted = false
        val x = volume; val m = muted
        cmd { it.audio().setVolume(x); it.audio().isMute = m }
    }
    fun toggleMute() { muted = !muted; val m = muted; cmd { it.audio().isMute = m } }

    // ---- Sounds and subtitles ----
    class Option(val name: String, val detail: String, val selected: Boolean, internal val id: Int, internal val lang: String?)

    private fun tracks() {
        tracksTick++
        val sounds = options(TRACK_AUDIO)
        if (sounds.isEmpty()) return
        if (hasPlayed && !chosen) {
            chosen = true
            audioLang?.let { l -> sounds.firstOrNull { it.lang == l && !it.selected }?.let { o -> cmd { it.audio().setTrack(o.id) } } }
            val sub = if (textOff) -1 else options(org.phoenicx.nova.player.TRACK_TEXT).firstOrNull { it.id >= 0 && it.lang == textLang }?.id ?: -1
            cmd { if (it.subpictures().track() != sub) it.subpictures().setTrack(sub) }
        }
        // Once per channel: there is something to choose
        if (hasPlayed && !told && sounds.size > 1) { told = true; hint = now() to tr("This channel has more than one language: press the Audio button") }
    }

    fun options(type: Int): List<Option> {
        val p = player ?: return emptyList()
        return runCatching {
            val audio = type == TRACK_AUDIO
            val list = (if (audio) p.audio().trackDescriptions() else p.subpictures().trackDescriptions()).orEmpty().filter { it.id() >= 0 }
            val on = if (audio) p.audio().track() else p.subpictures().track()
            val info = p.media().info()
            val more = if (audio) info?.audioTracks().orEmpty() else info?.textTracks().orEmpty()
            val out = list.mapIndexedTo(ArrayList()) { i, t ->
                val m = more.firstOrNull { it.id() == t.id() }
                val code = m?.language()?.trim()?.takeIf { it.isNotEmpty() && it != "und" }
                val name = code?.let { Lang.name(it) }?.let { I18n.spoken(it) } ?: m?.description()?.takeIf { it.isNotBlank() } ?: ((if (audio) tr("Audio") else tr("Subtitles")) + " ${i + 1}")
                val detail = listOfNotNull(m?.description()?.takeIf { it.isNotBlank() && it != name }, (m as? uk.co.caprica.vlcj.media.AudioTrackInfo)?.let { sound(it.channels()) })
                Option(name, detail.joinToString(" · "), t.id() == on, t.id(), code)
            }
            if (!audio) out.add(0, Option(tr("Off"), "", out.none { it.selected }, -1, null))
            out
        }.getOrDefault(emptyList())
    }

    fun choose(type: Int, o: Option) {
        if (type == TRACK_AUDIO) { audioLang = o.lang; cmd { it.audio().setTrack(o.id) } }
        else { textOff = o.id < 0; textLang = o.lang; cmd { it.subpictures().setTrack(o.id) } }
        scope.launch { delay(300); tracksTick++ }
    }

    private fun sound(n: Int): String? = when (n) { 1 -> "Mono"; 2 -> "Stereo"; 6 -> "5.1"; 8 -> "7.1"; else -> null }

    private fun codec(m: String?) = when (m?.trim()?.lowercase()) {
        "mpgv", "mp2v" -> "MPEG-2"; "h264", "avc1" -> "H.264"; "hevc", "hvc1", "hev1" -> "HEVC"; "av01" -> "AV1"
        "mp4a" -> "AAC"; "a52" -> "AC-3"; "eac3" -> "E-AC-3"; "mpga" -> "MPEG"; "mp3" -> "MP3"
        else -> m?.trim()?.uppercase()?.ifEmpty { null } ?: "?"
    }

    private companion object {
        /** Channels that ran dry since PHOENIXA was opened: they start with more in hand */
        val weak = HashMap<String, Int>()
        // Some servers turn away players they don't know
        const val BROWSER = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Safari/537.36"
        val http by lazy { OkHttpClient.Builder().connectTimeout(8, TimeUnit.SECONDS).readTimeout(10, TimeUnit.SECONDS).build() }
    }
}
