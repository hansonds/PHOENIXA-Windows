package org.phoenicx.nova.platform

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import org.json.JSONObject
import java.io.File

/*
 * The few things Android gave PHOENIXA that a Windows program has to bring itself:
 * saved settings, folders, the Back key, short messages (toasts), "app came back" events and links.
 */

/** Where PHOENIXA keeps its files on this computer */
object AppDirs {
    private val windows = System.getProperty("os.name").orEmpty().startsWith("Windows", true)
    private val home = File(System.getProperty("user.home"))

    /** Settings and sign-ins: %APPDATA%\PHOENIXA */
    val data: File by lazy {
        val base = System.getenv("APPDATA")?.takeIf { windows }?.let(::File) ?: File(home, ".config")
        File(base, if (windows) "PHOENIXA" else "phoenixa").apply { mkdirs() }
    }

    /** Cache and downloads: %LOCALAPPDATA%\PHOENIXA */
    val local: File by lazy {
        val base = System.getenv("LOCALAPPDATA")?.takeIf { windows }?.let(::File) ?: File(home, ".local/share")
        File(base, if (windows) "PHOENIXA" else "phoenixa").apply { mkdirs() }
    }

    val cache: File by lazy { File(local, "cache").apply { mkdirs() } }
}

/**
 * Saved settings, like Android's SharedPreferences: one small JSON file per name,
 * written straight away (and safely: a new file replaces the old one in one step).
 */
class Store(name: String) {
    private val file = File(AppDirs.data, "$name.json")
    private val lock = Any()
    private val values: JSONObject = runCatching { JSONObject(file.readText()) }.getOrElse { JSONObject() }

    fun getString(key: String, def: String?): String? = synchronized(lock) {
        if (values.has(key) && !values.isNull(key)) values.optString(key, def) else def
    }
    fun getInt(key: String, def: Int): Int = synchronized(lock) { if (values.has(key)) values.optInt(key, def) else def }
    fun getLong(key: String, def: Long): Long = synchronized(lock) { if (values.has(key)) values.optLong(key, def) else def }
    fun getFloat(key: String, def: Float): Float = synchronized(lock) { if (values.has(key)) values.optDouble(key, def.toDouble()).toFloat() else def }
    fun getBoolean(key: String, def: Boolean): Boolean = synchronized(lock) { if (values.has(key)) values.optBoolean(key, def) else def }
    fun contains(key: String): Boolean = synchronized(lock) { values.has(key) }
    fun keys(): Set<String> = synchronized(lock) { values.keySet().toSet() }

    fun edit() = Editor()

    inner class Editor {
        private val puts = LinkedHashMap<String, Any?>()
        private var clear = false
        fun putString(k: String, v: String?) = apply { puts[k] = v }
        fun putInt(k: String, v: Int) = apply { puts[k] = v }
        fun putLong(k: String, v: Long) = apply { puts[k] = v }
        fun putFloat(k: String, v: Float) = apply { puts[k] = v.toDouble() }
        fun putBoolean(k: String, v: Boolean) = apply { puts[k] = v }
        fun remove(k: String) = apply { puts[k] = REMOVE }
        fun clear() = apply { clear = true }
        fun commit(): Boolean { put(); write(); return true }
        /** Counts at once; the file is written a moment later in the background, so no button waits for the disk */
        fun apply() { put(); later() }
        private fun put() {
            synchronized(lock) {
                if (clear) values.keySet().toList().forEach { values.remove(it) }
                puts.forEach { (k, v) -> if (v === REMOVE || v == null) values.remove(k) else values.put(k, v) }
            }
        }
    }

    private val waiting = java.util.concurrent.atomic.AtomicBoolean(false)

    private fun later() {
        if (exiting) { write(); return }
        if (!waiting.compareAndSet(false, true)) return
        writer.schedule({ if (waiting.getAndSet(false)) write() }, 150, java.util.concurrent.TimeUnit.MILLISECONDS)
        // (PHOENIXA began to close in between)
        if (exiting && waiting.getAndSet(false)) write()
    }

    private val fileLock = Any()
    private fun write() = synchronized(fileLock) {
        val text = synchronized(lock) { values.toString() }
        runCatching {
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(text)
            runCatching {
                java.nio.file.Files.move(
                    tmp.toPath(), file.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE,
                )
            }.onFailure { tmp.copyTo(file, overwrite = true); tmp.delete() }
        }
        Unit
    }

    init { all += this }

    private companion object {
        val REMOVE = Any()
        val all = java.util.concurrent.CopyOnWriteArrayList<Store>()
        val writer = java.util.concurrent.Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "store-writer").apply { isDaemon = true } }
        @Volatile var exiting = false
        init {
            // PHOENIXA closes: what's still waiting is written now, and everything after it straight away
            Runtime.getRuntime().addShutdownHook(Thread { exiting = true; all.forEach { s -> if (s.waiting.getAndSet(false)) s.write() } })
        }
    }
}

/** Android code passed a "context" around; on Windows there is only the one app */
open class Context
object AppContext : Context()
val LocalContext = staticCompositionLocalOf<Context> { AppContext }

// ---------------- Back ----------------

/**
 * Back, the Windows way: Esc, the mouse's back button, Alt+Left and the on-screen back buttons all go
 * to the newest enabled BackHandler (like Android's Back button).
 */
/** Esc counts once however long it's held: full screen → window → the page behind are three presses */
object EscKey {
    private var last = 0L
    fun fresh(): Boolean { val now = System.nanoTime() / 1_000_000; val f = now - last > 700; last = now; return f }
    fun up() { last = 0L }
}

object BackDispatcher {
    class Entry { var enabled = true; var onBack: () -> Unit = {} }
    private val entries = mutableListOf<Entry>()

    fun add(e: Entry) = synchronized(entries) { entries.add(e) }
    fun remove(e: Entry) = synchronized(entries) { entries.remove(e) }

    /** Returns true when something handled Back */
    fun dispatch(): Boolean {
        val e = synchronized(entries) { entries.lastOrNull { it.enabled } } ?: return false
        e.onBack()
        return true
    }
}

@Composable
fun BackHandler(enabled: Boolean = true, onBack: () -> Unit) {
    val current by rememberUpdatedState(onBack)
    val entry = remember { BackDispatcher.Entry() }
    entry.enabled = enabled
    entry.onBack = { current() }
    DisposableEffect(entry) {
        BackDispatcher.add(entry)
        onDispose { BackDispatcher.remove(entry) }
    }
}

// ---------------- "App resumed" ----------------

/** Counts the moments Android would call "resumed": the player closed, or the window came back to the front */
object AppLifecycle {
    var resumes by mutableIntStateOf(0)
        private set
    fun resumed() { resumes++ }
}

class LifecycleResumePauseEffectScope {
    fun onPauseOrDispose(block: () -> Unit): PauseOrDisposeEffectResult = PauseOrDisposeEffectResult(block)
}
class PauseOrDisposeEffectResult(val run: () -> Unit)

/** Runs [effects] now and every time the app "resumes" (see [AppLifecycle]) */
@Composable
fun LifecycleResumeEffect(key1: Any?, effects: LifecycleResumePauseEffectScope.() -> PauseOrDisposeEffectResult) {
    val n = AppLifecycle.resumes
    DisposableEffect(key1, n) {
        val r = LifecycleResumePauseEffectScope().effects()
        onDispose { r.run() }
    }
}

// ---------------- Toasts ----------------

/** Short messages at the bottom of the window (Android's Toast) */
object Toast {
    data class Msg(val text: String, val long: Boolean, val id: Long = System.nanoTime())
    var current by mutableStateOf<Msg?>(null)
        private set
    fun show(text: String, long: Boolean = false) { current = Msg(text, long) }
}

@Composable
fun ToastHost() {
    val m = Toast.current
    var visible by remember { mutableStateOf(false) }
    var shown by remember { mutableStateOf<Toast.Msg?>(null) }
    LaunchedEffect(m?.id) {
        val msg = m ?: return@LaunchedEffect
        shown = msg; visible = true
        delay(if (msg.long) 3500 else 2000)
        visible = false
    }
    Box(Modifier.fillMaxSize().padding(bottom = 56.dp), contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(visible, enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut() + slideOutVertically { it / 2 }) {
            val msg = shown ?: return@AnimatedVisibility
            Text(
                msg.text,
                style = org.phoenicx.nova.ui.theme.NovaType.Label.copy(fontSize = androidx.compose.ui.unit.TextUnit(14f, androidx.compose.ui.unit.TextUnitType.Sp)),
                color = Color.White,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xE6202228))
                    .border(1.dp, Color(0x22FFFFFF), RoundedCornerShape(22.dp))
                    .padding(horizontal = 20.dp, vertical = 11.dp),
            )
        }
    }
}

// ---------------- Links, clipboard, files ----------------

object Os {
    val isWindows = System.getProperty("os.name").orEmpty().startsWith("Windows", true)

    /** Opens a web page in the default browser */
    fun openUrl(url: String): Boolean = runCatching {
        if (java.awt.Desktop.isDesktopSupported() && java.awt.Desktop.getDesktop().isSupported(java.awt.Desktop.Action.BROWSE)) {
            java.awt.Desktop.getDesktop().browse(java.net.URI(url)); true
        } else if (isWindows) {
            ProcessBuilder("rundll32", "url.dll,FileProtocolHandler", url).start(); true
        } else {
            ProcessBuilder("xdg-open", url).start(); true
        }
    }.getOrDefault(false)

    /** Opens a folder in File Explorer */
    fun openFolder(dir: File) = runCatching { java.awt.Desktop.getDesktop().open(dir) }

    fun clipboardText(): String? = runCatching {
        java.awt.Toolkit.getDefaultToolkit().systemClipboard.getData(java.awt.datatransfer.DataFlavor.stringFlavor) as? String
    }.getOrNull()

    fun copy(text: String) = runCatching {
        java.awt.Toolkit.getDefaultToolkit().systemClipboard.setContents(java.awt.datatransfer.StringSelection(text), null)
    }

    /** The Windows file picker; returns the chosen file or null */
    fun pickFile(title: String, extension: String? = null): File? {
        val d = java.awt.FileDialog(null as java.awt.Frame?, title, java.awt.FileDialog.LOAD)
        if (extension != null) {
            d.file = "*.$extension"
            d.setFilenameFilter { _, name -> name.endsWith(".$extension", true) }
        }
        d.isVisible = true
        val f = d.file ?: return null
        return File(d.directory, f)
    }

    /** Choose a picture from this PC */
    fun pickImage(title: String): File? {
        val d = java.awt.FileDialog(null as java.awt.Frame?, title, java.awt.FileDialog.LOAD)
        d.file = "*.jpg;*.jpeg;*.png;*.webp;*.bmp;*.gif"
        d.isVisible = true
        val f = d.file ?: return null
        return File(d.directory, f)
    }

    /** This computer's name ("HANSON-OMEN"), shown on the server's Devices page */
    val computerName: String by lazy {
        System.getenv("COMPUTERNAME")?.takeIf { it.isNotBlank() }
            ?: runCatching { java.net.InetAddress.getLocalHost().hostName }.getOrNull()
            ?: "Windows PC"
    }
}

object Uri {
    fun encode(s: String): String = java.net.URLEncoder.encode(s, "UTF-8").replace("+", "%20")
}

/** Milliseconds since some fixed moment (Android's SystemClock.uptimeMillis) */
fun uptimeMillis(): Long = System.nanoTime() / 1_000_000

// ---------------- F5 ----------------

/** F5 reloads the page on screen (the newest registered handler), like pulling down on a phone */
object RefreshDispatcher {
    class Entry { var onRefresh: () -> Unit = {} }
    private val entries = mutableListOf<Entry>()
    fun add(e: Entry) = synchronized(entries) { entries.add(e) }
    fun remove(e: Entry) = synchronized(entries) { entries.remove(e) }
    fun dispatch(): Boolean {
        val e = synchronized(entries) { entries.lastOrNull() } ?: return false
        e.onRefresh(); return true
    }
}

@Composable
fun RefreshHandler(onRefresh: () -> Unit) {
    val current by rememberUpdatedState(onRefresh)
    val entry = remember { RefreshDispatcher.Entry() }
    entry.onRefresh = { current() }
    DisposableEffect(entry) {
        RefreshDispatcher.add(entry)
        onDispose { RefreshDispatcher.remove(entry) }
    }
}

/** Height of the window in dp (Android's screenHeightDp) */
@Composable
fun screenHeightDp(): Float {
    val px = org.phoenicx.nova.ui.theme.LocalWindowSizePx.current.height
    val d = androidx.compose.ui.platform.LocalDensity.current.density
    return if (px > 0) px / d else 720f
}

/** Android's main-thread Handler: runs code on the window's thread, now or after a delay */
class Handler {
    private val timers = HashMap<Runnable, javax.swing.Timer>()

    fun post(r: Runnable) { javax.swing.SwingUtilities.invokeLater(r) }

    fun postDelayed(r: Runnable, delayMs: Long) {
        val t = javax.swing.Timer(delayMs.coerceIn(0, Int.MAX_VALUE.toLong()).toInt()) {
            synchronized(timers) { timers.remove(r) }
            r.run()
        }
        t.isRepeats = false
        synchronized(timers) { timers.put(r, t)?.stop() }
        t.start()
    }

    fun removeCallbacks(r: Runnable) { synchronized(timers) { timers.remove(r) }?.stop() }
}
