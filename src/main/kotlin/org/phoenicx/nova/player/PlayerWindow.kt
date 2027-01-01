package org.phoenicx.nova.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposeDialog
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.isAltPressed
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.phoenicx.nova.NovaApp
import org.phoenicx.nova.data.PlaySelection
import org.phoenicx.nova.platform.AppLifecycle
import org.phoenicx.nova.platform.Context
import org.phoenicx.nova.platform.KeepAwake
import org.phoenicx.nova.platform.ExactTiming
import org.phoenicx.nova.ui.theme.LocalWindowSizePx
import org.phoenicx.nova.ui.theme.NovaTheme
import java.awt.Canvas
import java.awt.Color
import java.awt.Dialog
import java.awt.Rectangle
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import javax.swing.JFrame
import javax.swing.SwingUtilities

/**
 * Starting the player, the way the Android app started its player screen. Every caller (Play buttons,
 * Continue watching, SyncPlay, downloads) uses these, so they work the same as on Android.
 */
object PlayerActivity {
    /** Play a download (startTicks -1 = where you left it) */
    @Suppress("UNUSED_PARAMETER")
    fun startLocal(context: Context?, itemId: String, startTicks: Long = -1L) =
        PlayerHost.open(PlayerHost.Request(itemId, startTicks, null, sync = false, local = true))

    @Suppress("UNUSED_PARAMETER")
    fun start(context: Context?, itemId: String, startTicks: Long, sel: PlaySelection? = null, sync: Boolean = false) =
        PlayerHost.open(PlayerHost.Request(itemId, startTicks, sel, sync, local = false))
}

/**
 * The player's windows. The video is drawn by libVLC straight onto the graphics card in a black
 * full-screen window (so HDR and 4K play smoothly); PHOENIXA's controls float above it in a
 * see-through window that moves and resizes with it.
 */
object PlayerHost {
    data class Request(val itemId: String, val startTicks: Long, val sel: PlaySelection?, val sync: Boolean, val local: Boolean)

    /** The main window (the player opens on the same screen, and it comes back to the front afterwards) */
    var mainWindow: java.awt.Window? = null

    /** Whether a player is open right now */
    var isOpen by mutableStateOf(false)
        private set

    private var frame: JFrame? = null
    private var overlay: ComposeDialog? = null
    private var controller: PlayerController? = null
    /** …or a live channel instead of a film */
    private var live: org.phoenicx.nova.live.LivePlayer? = null
    val liveForTest: org.phoenicx.nova.live.LivePlayer? get() = live
    /** For the developer self-test only */
    val controllerForTest: PlayerController? get() = controller
    /** Full screen or a window (a state, so the controls' button follows F11 too) */
    var fullscreen by mutableStateOf(false)
        private set
    private var windowedBounds: Rectangle? = null
    private var mediaPlayer: uk.co.caprica.vlcj.player.embedded.EmbeddedMediaPlayer? = null

    /** The player screen's keyboard shortcuts (set by the screen) */
    var keyHandler: ((androidx.compose.ui.input.key.KeyEvent) -> Boolean)? = null

    /** Play, pause, next… pressed on the phone's remote (set by the screen) */
    var mediaButton: ((String) -> Unit)? = null

    /** The window that gets the remote's buttons: the player's controls, or the pages */
    val topWindow: java.awt.Window? get() = if (isOpen) overlay ?: mainWindow else mainWindow

    /** Window size in pixels, for the controls' layout */
    private var overlaySize by mutableStateOf(IntSize.Zero)

    fun open(r: Request) {
        if (!SwingUtilities.isEventDispatchThread()) { SwingUtilities.invokeLater { open(r) }; return }
        val existing = controller
        if (existing != null && frame != null) {
            // Already playing: play the new title in the same player
            frame?.toFront(); overlay?.toFront()
            if (waiting != null) { waiting = r; return }
            startIn(existing, r)
            return
        }
        if (live != null) close()   // (a channel was on)
        create(r, null)
    }

    /** Live TV: this channel, and ▲ ▼ go through the others */
    fun openLive(list: List<org.phoenicx.nova.live.Channel>, index: Int) {
        if (!SwingUtilities.isEventDispatchThread()) { SwingUtilities.invokeLater { openLive(list, index) }; return }
        if (list.isEmpty()) return
        if (isOpen) close()
        org.phoenicx.nova.live.LiveTv.playing = list; org.phoenicx.nova.live.LiveTv.playingIndex = index
        create(null, org.phoenicx.nova.live.LivePlayer(list, index))
    }

    // ---- The phone as this PC's remote ----
    fun goTo(ms: Long) { controller?.goTo(ms) }
    fun tellPlace() { controller?.tellPlace() }

    private fun screenBounds(): Rectangle {
        val gc = mainWindow?.graphicsConfiguration
            ?: java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().defaultScreenDevice.defaultConfiguration
        return gc.bounds
    }

    private fun create(r: Request?, l: org.phoenicx.nova.live.LivePlayer?) {
        val c = if (l == null) PlayerController() else null
        controller = c
        live = l
        fullscreen = pagesWide
        isOpen = true   // first, so the controls are laid out for the big screen from the start

        val canvas = Canvas().apply { background = Color.BLACK }
        // The film plays inside PHOENIXA's own window (one window, one taskbar button): the pages are
        // hidden and the video fills the window under its normal title bar
        val f = (mainWindow as? JFrame) ?: JFrame("PHOENIXA").also { it.bounds = screenBounds(); it.isVisible = true }
        blacken(f)
        org.phoenicx.nova.platform.WindowLook.film(f, true)
        hiddenPages = f.contentPane.components.filter { it.isVisible }
        // First the black screen on top, then the pages below it go away
        canvas.bounds = f.contentPane.bounds
        f.layeredPane.add(canvas, javax.swing.JLayeredPane.DRAG_LAYER as Any)
        hiddenPages.forEach { it.isVisible = false }
        f.layeredPane.revalidate()
        videoCanvas = canvas
        frame = f
        if ((f.extendedState and java.awt.Frame.ICONIFIED) != 0) f.extendedState = f.extendedState and java.awt.Frame.ICONIFIED.inv()
        f.toFront()

        // The controls: a see-through window on top of the video
        val d = ComposeDialog(f, Dialog.ModalityType.MODELESS).apply {
            isUndecorated = true
            isTransparent = true
            title = "PHOENIXA"
            defaultCloseOperation = javax.swing.WindowConstants.DO_NOTHING_ON_CLOSE
        }
        val arrows = org.phoenicx.nova.ui.components.ArrowKeys()
        d.setContent(
            onKeyEvent = { arrows.handle(it) },
            onPreviewKeyEvent = { e ->
                // Esc / Backspace / Alt+←: Back (closes a panel or the Watch together menu, hides the controls, then leaves)
                if (e.key == androidx.compose.ui.input.key.Key.DirectionUp || e.key == androidx.compose.ui.input.key.Key.DirectionDown ||
                    e.key == androidx.compose.ui.input.key.Key.DirectionLeft || e.key == androidx.compose.ui.input.key.Key.DirectionRight ||
                    e.key == androidx.compose.ui.input.key.Key.Tab) org.phoenicx.nova.ui.components.InputMode.keyboard = true
                val back = e.key == androidx.compose.ui.input.key.Key.Escape || e.key == androidx.compose.ui.input.key.Key.Backspace ||
                    (e.key == androidx.compose.ui.input.key.Key.DirectionLeft && e.isAltPressed)
                val esc = e.key == androidx.compose.ui.input.key.Key.Escape
                if (back && e.type == androidx.compose.ui.input.key.KeyEventType.KeyDown) {
                    if (!esc) org.phoenicx.nova.platform.BackDispatcher.dispatch()
                    else if (org.phoenicx.nova.platform.EscKey.fresh()) { escaping = true; try { org.phoenicx.nova.platform.BackDispatcher.dispatch() } finally { escaping = false } }
                    true
                } else if (esc) {
                    org.phoenicx.nova.platform.EscKey.up(); true
                } else if (e.key == androidx.compose.ui.input.key.Key.F11 && e.type == androidx.compose.ui.input.key.KeyEventType.KeyDown) {
                    toggleFullscreen(); true
                } else back || (keyHandler?.invoke(e) ?: false)
            },
        ) {
            arrows.Here()
            CompositionLocalProvider(LocalWindowSizePx provides overlaySize) {
                androidx.compose.runtime.LaunchedEffect(Unit) {
                    repeat(3) { androidx.compose.runtime.withFrameNanos { } }
                    kotlinx.coroutines.delay(60)
                    showControls?.invoke(); showControls = null
                }
                NovaTheme(transparent = true) {
                    Box {
                        if (l != null) org.phoenicx.nova.live.LiveScreen(l, onExit = { close() }, onToggleFullscreen = { toggleFullscreen() }, isFullscreen = { wide })
                        else if (c != null) PlayerScreen(
                            c,
                            onExit = { close() },
                            onToggleFullscreen = { toggleFullscreen() },
                            onDragWindow = { dx, dy -> moveBy(dx, dy) },
                            isFullscreen = { wide },
                        )
                        org.phoenicx.nova.syncplay.SyncPlaySheet()
                        org.phoenicx.nova.syncplay.SyncPlayNotice(Alignment.TopCenter, Modifier.padding(top = 96.dp))
                        // Messages from the server owner appear over the film without pausing it
                        org.phoenicx.nova.tv.ServerMessageBanner()
                        org.phoenicx.nova.platform.ToastHost()
                    }
                }
            }
        }
        overlay = d
        // The controls cover just the picture (never the window's title bar and its buttons)
        fun follow() {
            if (frame !== f) return
            canvas.bounds = f.contentPane.bounds
            if (!canvas.isShowing) return
            val p = canvas.locationOnScreen
            d.bounds = Rectangle(p.x, p.y, canvas.width, canvas.height)
            overlaySize = IntSize(d.width, d.height)
            c?.let { it.screenW = canvas.width; it.screenH = canvas.height; it.applyFit() }
            l?.sized(canvas.width, canvas.height)
        }
        val follower = object : ComponentAdapter() {
            override fun componentResized(e: ComponentEvent) = follow()
            override fun componentMoved(e: ComponentEvent) = follow()
        }
        val stateL = java.awt.event.WindowStateListener { follow() }
        // Clicking the window (e.g. from the taskbar) gives the keyboard back to the controls
        val winL = object : WindowAdapter() {
            override fun windowActivated(e: WindowEvent) { d.toFront(); d.requestFocus() }
            override fun windowIconified(e: WindowEvent) { d.isVisible = false }
            override fun windowDeiconified(e: WindowEvent) { d.isVisible = true; d.toFront(); follow() }
        }
        f.addComponentListener(follower)
        canvas.addComponentListener(follower)
        f.addWindowStateListener(stateL)
        f.addWindowListener(winL)
        detach = {
            f.removeComponentListener(follower)
            f.removeWindowStateListener(stateL)
            f.removeWindowListener(winL)
        }
        follow()
        // A new window can be white until its first picture is drawn: Windows shows it only after that
        cloak(d, true)
        showControls = { if (overlay === d) cloak(d, false) }
        javax.swing.Timer(1500) { showControls?.invoke(); showControls = null }.apply { isRepeats = false; start() }
        d.isVisible = true
        d.toFront()
        d.requestFocus()

        if (c != null) {
            org.phoenicx.nova.syncplay.SyncPlay.attach(c)
            c.onSyncStop = { close() }
        }
        isOpen = true
        ExactTiming.set(true)
        // The black screen, the controls and the loading circle are showing now. Starting libVLC can take a
        // moment (the first time), so that happens in the background and the film starts when it's ready.
        waiting = r
        Thread({
            val factory = Vlc.factory(sharper = r != null && canSharpen(r))
            SwingUtilities.invokeLater {
                val req = waiting
                if (controller !== c || live !== l || (c != null && req == null)) return@invokeLater   // left again already
                waiting = null
                if (factory == null) {
                    // libVLC missing: show the error over the black window
                    if (l != null) l.noEngine(Vlc.loadError)
                    else if (c != null && req != null) c.load(req.itemId, req.startTicks, StreamMode.Direct, req.sel, startPaused = true)
                    return@invokeLater
                }
                val mp = factory.mediaPlayers().newEmbeddedMediaPlayer()
                mp.videoSurface().set(factory.videoSurfaces().newVideoSurface(canvas))
                mp.input().enableMouseInputHandling(false)
                mp.input().enableKeyInputHandling(false)
                mediaPlayer = mp
                if (l != null) l.attach(mp)
                else if (c != null && req != null) { c.attach(mp); startIn(c, req) }
            }
        }, "start-player").start()
    }

    /** "Sharper picture" is on and helps this film: HD or smaller, and not HDR (its colours must stay as they are) */
    private fun canSharpen(r: Request): Boolean {
        if (!NovaApp.instance.prefs.sharperPicture || r.local) return false
        return runCatching {
            kotlinx.coroutines.runBlocking {
                kotlinx.coroutines.withTimeoutOrNull(3_000) {
                    val v = NovaApp.instance.api.item(r.itemId).streams.firstOrNull { it.type == "Video" }
                    v != null && v.height in 1..1200 && v.width <= 2000 && v.hdrLabel == null
                }
            } ?: false
        }.getOrDefault(false)
    }

    /** What to play as soon as libVLC is ready */
    private var waiting: Request? = null

    /** Everything behind the pages and the film is black, so no white shows while they change places */
    fun blacken(w: java.awt.Window) {
        runCatching { w.background = Color.BLACK }
        (w as? javax.swing.RootPaneContainer)?.let { r ->
            listOf(r.rootPane, r.layeredPane, r.contentPane).forEach { c -> runCatching { c.background = Color.BLACK; (c as? javax.swing.JComponent)?.isOpaque = true } }
        }
    }

    private fun startIn(c: PlayerController, r: Request) {
        val local = if (r.local) org.phoenicx.nova.download.Downloads.playable(r.itemId) else null
        if (local != null) {
            // A download on this PC: plays from its folder, no internet needed
            c.loadLocal(local, if (r.startTicks >= 0) r.startTicks / 10_000 else local.resumeMs)
        } else {
            c.load(r.itemId, r.startTicks.coerceAtLeast(0), StreamMode.Direct, r.sel, startPaused = r.sync)
        }
    }

    private var showControls: (() -> Unit)? = null

    /** Hides a window from the screen while it goes on drawing (DWMWA_CLOAK), or shows it */
    private fun cloak(w: java.awt.Window, hidden: Boolean) {
        org.phoenicx.nova.platform.WindowLook.set(w, 13, if (hidden) 1 else 0)
    }

    private var videoCanvas: Canvas? = null
    private var hiddenPages: List<java.awt.Component> = emptyList()
    private var detach: (() -> Unit)? = null
    private var savedStyle = 0
    private var wasMaximized = true

    private interface User32 : com.sun.jna.Library {
        fun GetWindowLongW(hwnd: com.sun.jna.Pointer, index: Int): Int
        fun SetWindowLongW(hwnd: com.sun.jna.Pointer, index: Int, value: Int): Int
        fun SetWindowPos(hwnd: com.sun.jna.Pointer, after: com.sun.jna.Pointer?, x: Int, y: Int, cx: Int, cy: Int, flags: Int): Boolean
    }
    private val user32: User32? by lazy {
        if (!org.phoenicx.nova.platform.Os.isWindows) null else runCatching { com.sun.jna.Native.load("user32", User32::class.java) }.getOrNull()
    }
    private const val GWL_STYLE = -16
    private const val WS_CAPTION = 0x00C00000
    private const val WS_THICKFRAME = 0x00040000
    private const val WS_SYSMENU = 0x00080000
    private const val WS_MINIMIZEBOX = 0x00020000
    private const val WS_MAXIMIZEBOX = 0x00010000
    // SWP_NOSIZE | SWP_NOMOVE | SWP_NOZORDER | SWP_FRAMECHANGED | SWP_NOACTIVATE
    private const val SWP_REFRAME = 0x0001 or 0x0002 or 0x0004 or 0x0020 or 0x0010

    /** Takes the title bar and borders off the window (full screen), or puts them back */
    private fun setFrameless(f: JFrame, frameless: Boolean): Boolean {
        val u = user32 ?: return false
        val hwnd = runCatching { com.sun.jna.Native.getWindowPointer(f) }.getOrNull() ?: return false
        return runCatching {
            if (frameless) {
                savedStyle = u.GetWindowLongW(hwnd, GWL_STYLE)
                val bits = WS_CAPTION or WS_THICKFRAME or WS_SYSMENU or WS_MINIMIZEBOX or WS_MAXIMIZEBOX
                u.SetWindowLongW(hwnd, GWL_STYLE, savedStyle and bits.inv())
            } else if (savedStyle != 0) {
                u.SetWindowLongW(hwnd, GWL_STYLE, savedStyle)
            }
            u.SetWindowPos(hwnd, null, 0, 0, 0, 0, SWP_REFRAME)
            true
        }.getOrDefault(false)
    }

    /**
     * F / F11 / double-click / the button: full screen (no title bar, covering the taskbar) ↔ back to the window
     * as it was (maximised or its own size, with minimise, maximise and close).
     */
    fun toggleFullscreen() {
        val f = frame ?: return
        cover(f, !fullscreen)
        javax.swing.Timer(250) { overlay?.toFront(); overlay?.requestFocus() }.apply { isRepeats = false; start() }
    }

    /** PHOENIXA's pages are in full screen (F11). A film started then is in full screen too, and comes back to it */
    var pagesWide by mutableStateOf(false)
        private set

    fun togglePages() {
        val f = mainWindow as? JFrame ?: return
        if (isOpen) return
        pagesWide = !pagesWide
        cover(f, pagesWide)
    }

    /** The window as it was before full screen: its place, and whether it was maximised. Null when not in full screen */
    val beforeFullscreen: Pair<Rectangle?, Boolean>? get() = if (fullscreen) windowedBounds to wasMaximized else null

    /** The window without its frame over the whole screen (Windows minimises a real "full screen" window when the film opens over it) */
    private fun cover(f: JFrame, on: Boolean) {
        if (on) {
            wasMaximized = (f.extendedState and java.awt.Frame.MAXIMIZED_BOTH) == java.awt.Frame.MAXIMIZED_BOTH
            if (!wasMaximized) windowedBounds = f.bounds
            fullscreen = true
            f.extendedState = java.awt.Frame.NORMAL
            if (!setFrameless(f, true)) runCatching { f.graphicsConfiguration.device.fullScreenWindow = f }
            f.bounds = f.graphicsConfiguration?.bounds ?: screenBounds()
        } else {
            fullscreen = false
            pagesWide = false
            if (f.graphicsConfiguration?.device?.fullScreenWindow === f) runCatching { f.graphicsConfiguration.device.fullScreenWindow = null }
            setFrameless(f, false)
            val s = screenBounds()
            f.bounds = windowedBounds ?: Rectangle(s.x + s.width / 10, s.y + s.height / 10, s.width * 4 / 5, s.height * 4 / 5)
            if (wasMaximized) f.extendedState = java.awt.Frame.MAXIMIZED_BOTH
        }
    }

    /** The film covers the whole screen */
    val wide: Boolean get() = fullscreen

    /** True while Esc is being handled (not the Back button, nor the phone's Back) */
    private var escaping = false

    /**
     * Esc with nothing open over the film. In full screen it only brings the window back and the film goes on; true then.
     * In the window it leaves the film, back to the page it was started from.
     */
    fun escLeavesFullscreen(): Boolean { if (!escaping || !wide) return false; toggleFullscreen(); return true }
    val isEsc: Boolean get() = escaping

    private fun moveBy(dx: Int, dy: Int) {
        // The window has its own title bar to drag now
        if (true) return
        val f = frame ?: return
        f.setLocation(f.x + dx, f.y + dy)
    }

    /** Keeps Windows awake while a film plays or loads */
    fun keepAwake(on: Boolean) = KeepAwake.set(on)

    fun close() {
        if (!SwingUtilities.isEventDispatchThread()) { SwingUtilities.invokeLater { close() }; return }
        val c = controller; val l = live
        if (c == null && l == null) return
        controller = null; live = null
        if (c != null) { org.phoenicx.nova.syncplay.SyncPlay.detach(c); c.release() }
        l?.release()
        KeepAwake.set(false)
        ExactTiming.set(false)
        waiting = null
        val mp = mediaPlayer
        mediaPlayer = null
        if (fullscreen && !pagesWide) toggleFullscreen()
        overlay?.isVisible = false
        detach?.invoke(); detach = null
        val f = frame
        val cv = videoCanvas
        f?.let { org.phoenicx.nova.platform.WindowLook.film(it, false) }
        // The pages come back at once; libVLC may need a moment to stop (slow internet), then its picture area goes
        val pages = hiddenPages
        hiddenPages = emptyList()
        cv?.isVisible = false
        pages.forEach { it.isVisible = true }
        f?.validate(); f?.repaint()
        val last = {
            runCatching { mp?.controls()?.stop() }
            runCatching { mp?.release() }
            SwingUtilities.invokeLater {
                if (f != null && cv != null) { f.layeredPane.remove(cv); f.layeredPane.revalidate() }
                if (f != null && f !== mainWindow) f.dispose()
            }
        }
        if (c != null) c.closeEngine(last) else l?.closeEngine(last)
        overlay?.dispose(); overlay = null
        frame = null
        videoCanvas = null
        fullscreen = pagesWide
        isOpen = false
        mainWindow?.toFront()
        // The pages were hidden and Windows forgot which part of the window gets the keys: Esc and the arrows work at once again
        var tries = 0
        javax.swing.Timer(60) { e ->
            val w = mainWindow
            val keys = w?.let { org.phoenicx.nova.remote.TvRemote.keysOf(it) }
            if (isOpen || keys == null || keys.isFocusOwner || ++tries > 15) (e.source as javax.swing.Timer).stop()
            else { if (!w.isFocused) w.requestFocus(); keys.requestFocusInWindow() }
        }.start()
        // Home and the title page refresh (like coming back from Android's player screen)
        // (once the server knows where the film was left, so Continue watching is right)
        pagesScope.launch {
            delay(300)
            WatchSaver.await(4_000)
            if (!isOpen) AppLifecycle.resumed()
        }
    }

    private val pagesScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main + kotlinx.coroutines.SupervisorJob())

    /** Windows is signing out or shutting down with a film still open */
    fun saveAtExit() { controller?.saveStopped() }

    /** Asked to close everything (PHOENIXA is quitting) */
    fun shutdown() {
        if (isOpen) close()
        runCatching { NovaApp.instance }
    }
}
