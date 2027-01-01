package org.phoenicx.nova.remote

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import org.phoenicx.nova.MainScreen
import org.phoenicx.nova.NovaApp
import org.phoenicx.nova.platform.BackDispatcher
import org.phoenicx.nova.platform.Os
import org.phoenicx.nova.player.PlayerActivity
import org.phoenicx.nova.player.PlayerHost
import org.phoenicx.nova.ui.components.InputMode
import java.awt.event.KeyEvent
import java.util.concurrent.TimeUnit

/**
 * For the phone's remote this PC is a TV: while PHOENIXA is on the screen it stays connected to the server, so a
 * phone signed in as the same person finds it ("Use as remote"). The phone's buttons come through the server and
 * are pressed here like those of a TV's own remote, only inside PHOENIXA. (The same as on Android TV.)
 */
object TvRemote {
    // (Everything here happens on the window's thread)
    private val main = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private var ws: WebSocket? = null
    /** Whose connection it is */
    private var who: String? = null
    private var tries = 0
    private var notBefore = 0L
    private var beat = 30_000L
    private var alive: Job? = null
    private var hiddenSince = 0L

    /** A button of the phone is being pressed at this moment (the player then listens like a TV, see PlayerScreen) */
    var pressing = false
        private set

    /** PHOENIXA is on the screen (not minimised) */
    private fun showing(): Boolean {
        val w = PlayerHost.mainWindow as? java.awt.Frame ?: return false
        return w.isVisible && (w.extendedState and java.awt.Frame.ICONIFIED) == 0
    }

    fun start() {
        main.launch { while (isActive) { runCatching { look() }; delay(3000) } }
    }

    fun stop() { close() }

    private fun close() {
        alive?.cancel()
        ws?.close(1000, null); ws = null; who = null
    }

    /** Connected as the person who is signed in now? Looked at every few seconds, as profiles can be switched */
    private fun look() {
        if (!showing()) {
            // (A moment later: windows come and go)
            if (hiddenSince == 0L) hiddenSince = System.currentTimeMillis()
            if (ws != null && System.currentTimeMillis() - hiddenSince > 2000) close()
            return
        }
        hiddenSince = 0L
        val app = NovaApp.instance
        val now = app.prefs.activeKey?.takeIf { app.api.isLoggedIn }?.let { it + app.prefs.token }
        if (now != who) { close(); who = now; tries = 0 }
        if (ws == null && now != null) open()
    }

    private fun open() {
        // After failures: less and less often, at most every minute
        if (tries > 0 && System.currentTimeMillis() < notBefore) return
        val app = NovaApp.instance
        val token = app.prefs.token ?: return
        val url = app.prefs.server.trimEnd('/').replaceFirst("https://", "wss://").replaceFirst("http://", "ws://") +
            "/socket?ApiKey=$token&api_key=$token&deviceId=${app.prefs.deviceId}"
        val req = runCatching { Request.Builder().url(url).header("Authorization", app.api.authHeader()).build() }.getOrNull() ?: return
        val client = app.api.http.newBuilder().pingInterval(25, TimeUnit.SECONDS).readTimeout(0, TimeUnit.MILLISECONDS).build()
        ws = client.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) { main.launch { if (ws === webSocket) { tries = 0; introduce() } } }
            override fun onMessage(webSocket: WebSocket, text: String) {
                main.launch { if (ws === webSocket) runCatching { heard(JSONObject(text), text) } }
            }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) { main.launch { lost(webSocket) } }
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) { main.launch { lost(webSocket) } }
        })
    }

    private fun lost(w: WebSocket) {
        if (ws !== w) return
        ws = null; alive?.cancel()
        tries++
        notBefore = System.currentTimeMillis() + (3000L * tries * tries).coerceAtMost(60_000L)
    }

    private val saying = kotlinx.coroutines.sync.Mutex()
    private var newest = 0

    /** Tells the server which buttons this PC understands ("MoveUp" is what makes the phone show its remote), and which text box is chosen */
    private fun introduce() {
        val w = ws; val mine = ++newest
        main.launch {
            // One after another, and only the newest counts
            saying.withLock {
                // (Without it the phone doesn't find this PC, so it's worth trying again)
                for (n in 1..5) {
                    if (ws !== w || mine != newest) return@launch
                    val code = runCatching { NovaApp.instance.api.raw("POST", "/Sessions/Capabilities/Full", about()).first }.getOrDefault(-1)
                    if (code in 200..299) return@launch
                    delay(3000L * n)
                }
            }
        }
    }

    private fun about(): JSONObject {
        val can = mutableListOf("MoveUp", "MoveDown", "MoveLeft", "MoveRight", "Select", "Back", "GoHome", "GoToSearch", "SendString", "DisplayContent")
        if (Os.isWindows) can += listOf("VolumeUp", "VolumeDown", "ToggleMute")
        return JSONObject().put("PlayableMediaTypes", JSONArray(listOf("Video"))).put("SupportedCommands", JSONArray(can)).put("SupportsMediaControl", true)
            // (The one free text of a device that others see: which text box is chosen here, never what's in it)
            .put("AppStoreUrl", field?.let { "phoenixa-typing|" + (if (it.editing) "1" else "0") + "|" + (if (it.password) "1" else "0") + "|" + it.label } ?: "")
    }

    // ---- Typing with the phone's keyboard ----

    /** A text box the highlight is on; [editing]: OK was pressed on the phone, so its keyboard should open */
    class Field(val label: String, val password: Boolean, val editing: Boolean, val set: (String) -> Unit, val done: () -> Unit)
    private var field: Field? = null
    val fieldForTest: Field? get() = this@TvRemote.field
    private var telling: Job? = null
    private fun tellField(wait: Long) { telling?.cancel(); telling = main.launch { delay(wait); if (ws != null) introduce() } }

    fun chosen(f: Field) { field = f; tellField(150) }
    fun left(f: Field) { if (field === f) { field = null; tellField(250) } }

    private fun heard(m: JSONObject, text: String) {
        when (m.optString("MessageType")) {
            "ForceKeepAlive" -> {
                beat = (m.optLong("Data", 60).coerceAtLeast(10) * 1000) / 2
                alive?.cancel()
                alive = main.launch { while (ws?.send("{\"MessageType\":\"KeepAlive\"}") == true) delay(beat) }
            }
            // (The server uses only one of a PC's connections: a watch party's messages can come here)
            "SyncPlayGroupUpdate", "SyncPlayCommand" -> org.phoenicx.nova.syncplay.SyncPlay.heardElsewhere(text)
            else -> command(m)
        }
    }

    /** A button of the phone (or "Play on" of another Jellyfin app); true when it was one */
    fun command(m: JSONObject): Boolean {
        if (!showing()) return false
        val d = m.optJSONObject("Data") ?: return false
        val type = m.optString("MessageType")
        if (type != "GeneralCommand" && type != "Playstate" && type != "Play") return false
        val volume = d.optString("Name").let { it.startsWith("Volume") || it == "ToggleMute" }
        // One after another, in the order they were pressed
        main.launch { turn.withLock { if (!volume) toFront(); runCatching { act(type, d) } } }
        return true
    }

    private val turn = kotlinx.coroutines.sync.Mutex()

    private fun active() = PlayerHost.topWindow?.isFocused == true

    /**
     * Someone presses the remote: PHOENIXA comes in front of other programs, as only the window in front has a
     * highlight that can move. (Windows lets a program do that only just after a key press, so an empty one is sent.)
     */
    private suspend fun toFront() {
        if (active()) return
        val w = PlayerHost.topWindow ?: return
        val u = user32
        if (Os.isWindows && u != null) runCatching {
            u.keybd_event(0, 0, 2, null)
            val h = com.sun.jna.Native.getWindowPointer(w)
            val here = kernel32?.GetCurrentThreadId() ?: 0
            val front = u.GetForegroundWindow()?.let { u.GetWindowThreadProcessId(it, null) } ?: 0
            val join = here != 0 && front != 0 && front != here && u.AttachThreadInput(here, front, true)
            u.BringWindowToTop(h); u.SetForegroundWindow(h)
            if (join) u.AttachThreadInput(here, front, false)
        }
        w.toFront(); w.requestFocus()
        for (n in 1..25) { if (active()) return; delay(20) }
    }

    private fun act(type: String, d: JSONObject) {
        when (type) {
            "GeneralCommand" -> general(d.optString("Name"), d.optJSONObject("Arguments") ?: JSONObject())
            "Playstate" -> {
                when (val c = d.optString("Command")) {
                    "Stop" -> PlayerHost.close()
                    "Seek" -> PlayerHost.goTo(d.optLong("SeekPositionTicks", 0) / 10_000)
                    else -> PlayerHost.mediaButton?.invoke(c)
                }
                // The phone sees at once where the film is now
                tell?.cancel(); tell = main.launch { delay(900); PlayerHost.tellPlace() }
            }
            "Play" -> {
                val id = d.optJSONArray("ItemIds")?.let { it.optString(d.optInt("StartIndex", 0)) }?.takeIf { it.isNotBlank() } ?: return
                if (d.optString("PlayCommand", "PlayNow") == "PlayNow") startHere(id, d)
            }
        }
    }

    private var tell: Job? = null

    private fun startHere(id: String, d: JSONObject) {
        fun index(k: String) = if (d.isNull(k)) null else d.optInt(k)
        val sel = org.phoenicx.nova.data.PlaySelection(
            mediaSourceId = if (d.isNull("MediaSourceId")) null else d.optString("MediaSourceId").takeIf { it.isNotBlank() },
            audioIndex = index("AudioStreamIndex"), subtitleIndex = index("SubtitleStreamIndex"),
        ).takeIf { it.mediaSourceId != null || it.audioIndex != null || it.subtitleIndex != null }
        val ticks = if (d.isNull("StartPositionTicks")) 0 else d.optLong("StartPositionTicks", 0)
        // This PC is in a watch party: it starts for the whole group
        if (org.phoenicx.nova.syncplay.SyncPlay.inGroup) org.phoenicx.nova.syncplay.SyncPlay.startFromPhone(id)
        else PlayerActivity.start(null, id, ticks, sel)
    }

    private fun general(name: String, args: JSONObject) {
        when (name) {
            "MoveUp" -> press(KeyEvent.VK_UP)
            "MoveDown" -> press(KeyEvent.VK_DOWN)
            "MoveLeft" -> press(KeyEvent.VK_LEFT)
            "MoveRight" -> press(KeyEvent.VK_RIGHT)
            "Select" -> press(KeyEvent.VK_ENTER)
            // (On the first page nothing happens, like on the TV)
            "Back" -> { InputMode.keyboard = true; BackDispatcher.dispatch() }
            "VolumeUp" -> volume(0xAF)
            "VolumeDown" -> volume(0xAE)
            "ToggleMute" -> volume(0xAD)
            "GoHome" -> { PlayerHost.close(); home.intValue++ }
            "GoToSearch" -> { PlayerHost.close(); org.phoenicx.nova.search.VoiceSearch.open() }
            // A playlist sent from the phone (Settings → IPTV M3U)
            "SendString" -> if (args.optString("PhoenixaPlaylist").isNotBlank()) org.phoenicx.nova.live.LiveTv.fromPhone(args.optString("PhoenixaPlaylist"), args.optString("PhoenixaPlaylistName"))
            // Typed on the phone: into the text box that's chosen here
            else if (args.has("PhoenixaText") || args.has("PhoenixaDone")) field?.let { f ->
                if (args.has("PhoenixaText")) f.set(args.optString("PhoenixaText").take(4000))
                if (args.optString("PhoenixaDone") == "true") f.done()
            }
            else args.optString("String").trim().take(120).takeIf { it.isNotEmpty() }?.let { q ->
                PlayerHost.close(); org.phoenicx.nova.search.VoiceSearch.open(q)
            }
            "DisplayContent" -> args.optString("ItemId").takeIf { it.isNotBlank() }?.let { PlayerHost.close(); MainScreen.pendingOpen.value = it }
        }
    }

    /** Counts up when the phone asks for Home (NovaRoot goes there) */
    val home = androidx.compose.runtime.mutableIntStateOf(0)

    private interface User32 : com.sun.jna.Library {
        fun keybd_event(key: Byte, scan: Byte, flags: Int, extra: com.sun.jna.Pointer?)
        fun GetForegroundWindow(): com.sun.jna.Pointer?
        fun SetForegroundWindow(h: com.sun.jna.Pointer): Boolean
        fun BringWindowToTop(h: com.sun.jna.Pointer): Boolean
        fun GetWindowThreadProcessId(h: com.sun.jna.Pointer, process: com.sun.jna.ptr.IntByReference?): Int
        fun AttachThreadInput(from: Int, to: Int, on: Boolean): Boolean
    }
    private interface Kernel32 : com.sun.jna.Library { fun GetCurrentThreadId(): Int }
    private val kernel32 by lazy { runCatching { com.sun.jna.Native.load("kernel32", Kernel32::class.java) }.getOrNull() }
    private val user32 by lazy { runCatching { com.sun.jna.Native.load("user32", User32::class.java) }.getOrNull() }

    /** Windows' own volume, with its display on the screen, like the volume keys of a keyboard */
    private fun volume(key: Int) {
        if (!Os.isWindows) return
        user32?.keybd_event(key.toByte(), 0, 1, null)
        user32?.keybd_event(key.toByte(), 0, 1 or 2, null)
    }

    /** A press of a key in PHOENIXA's own window, never in another program */
    private fun press(code: Int) {
        val target = keysOf(PlayerHost.topWindow ?: return) ?: return
        InputMode.keyboard = true
        pressing = true
        try {
            val now = System.currentTimeMillis()
            for (id in listOf(KeyEvent.KEY_PRESSED, KeyEvent.KEY_RELEASED)) {
                val e = KeyEvent(target, id, now, 0, code, if (code == KeyEvent.VK_ENTER) '\n' else KeyEvent.CHAR_UNDEFINED)
                target.keyListeners.forEach { l -> if (e.isConsumed) return@forEach; if (id == KeyEvent.KEY_PRESSED) l.keyPressed(e) else l.keyReleased(e) }
            }
        } finally { pressing = false }
    }

    /** The part of a window that Compose hears its keys through */
    internal fun keysOf(c: java.awt.Component): java.awt.Component? {
        if (c.keyListeners.any { it.javaClass.name.startsWith("androidx.compose") }) return c
        return (c as? java.awt.Container)?.components?.firstNotNullOfOrNull { keysOf(it) }
    }
}
