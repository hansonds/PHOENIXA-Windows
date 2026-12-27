package org.phoenicx.nova

import org.phoenicx.nova.data.JellyfinApi
import org.phoenicx.nova.data.Prefs
import org.phoenicx.nova.platform.AppDirs

/** The app itself: settings, the server connection, and what kind of device this is. */
class NovaApp private constructor() {

    val prefs: Prefs = Prefs()
    val api: JellyfinApi = JellyfinApi(prefs)

    /** Windows: never a TV remote. */
    val isTv: Boolean = false

    /**
     * Windows behaves like a big tablet: the wide TV-style layout when the window is wider than tall,
     * the phone layout when it is narrow, mouse and touch everywhere, plus the keyboard.
     */
    val isTablet: Boolean = true

    /** A computer: mouse pointer and keyboard (hover highlights, the gliding glass, Esc for Back) */
    val isDesktop: Boolean = true

    init {
        instance = this
        installCrashLog()
    }

    /** Things that take a moment, done once at start in the background */
    fun startUp() {
        org.phoenicx.nova.i18n.I18n.refresh()
        Thread { runCatching { org.phoenicx.nova.player.DeviceProfile.get(false) } }.start()
        // Get the video player ready in the background, so the first film starts quicker
        Thread({ runCatching { org.phoenicx.nova.player.Vlc.factory() } }, "vlc-warm-up").apply { isDaemon = true; priority = Thread.MIN_PRIORITY }.start()
        org.phoenicx.nova.player.WatchSaver.installAtExit()
        // Positions that couldn't be sent last time (app closed, no internet)
        runCatching { org.phoenicx.nova.data.WatchPosition.sync() }
        // Carry on with downloads that were waiting
        runCatching { org.phoenicx.nova.download.Downloads.resumePending() }
    }

    /** Saves the reason for a crash so it can be read in Settings (helps fixing it). */
    private fun installCrashLog() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching {
                val sw = java.io.StringWriter()
                e.printStackTrace(java.io.PrintWriter(sw))
                val when_ = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US).format(java.util.Date())
                val mem = Runtime.getRuntime().maxMemory() / (1024 * 1024)
                crashFile().writeText("$when_ · v${BuildInfo.VERSION} · thread ${t.name} · heap ${mem} MB\n" + sw.toString().take(6000))
            }
            previous?.uncaughtException(t, e)
        }
    }

    fun crashFile() = AppDirs.data.resolve("last_crash.txt")

    companion object {
        lateinit var instance: NovaApp
            private set

        fun create(): NovaApp = if (::instance.isInitialized) instance else NovaApp()
    }
}
