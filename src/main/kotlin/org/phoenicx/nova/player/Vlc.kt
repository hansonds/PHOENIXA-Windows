package org.phoenicx.nova.player

import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.NativeLibrary
import uk.co.caprica.vlcj.factory.MediaPlayerFactory
import uk.co.caprica.vlcj.factory.discovery.NativeDiscovery
import uk.co.caprica.vlcj.factory.discovery.strategy.NativeDiscoveryStrategy
import java.io.File

/**
 * libVLC, the engine of the VLC player, bundled inside PHOENIXA (in its "vlc" folder), so nothing
 * else has to be installed. It plays every format straight from the server: HEVC 10-bit, AV1, HDR,
 * Dolby Vision, DTS / DTS-HD, TrueHD, E-AC3, PGS and ASS subtitles…, using the graphics card to
 * decode where it can.
 */
object Vlc {
    /** Where the bundled libVLC is (null when running from a development build without it) */
    val bundledDir: File? by lazy {
        val res = System.getProperty("compose.application.resources.dir")
        listOfNotNull(
            res?.let { File(it, "vlc") },
            File(System.getProperty("user.dir"), "appResources/windows/vlc"),
        ).firstOrNull { File(it, "libvlc.dll").exists() || File(it, "libvlc.so").exists() }
    }

    @Volatile private var factory: MediaPlayerFactory? = null
    @Volatile var loadError: String? = null
        private set

    private interface MsvcRt : Library { fun _putenv(s: String): Int }

    private class BundledStrategy(private val dir: File) : NativeDiscoveryStrategy {
        override fun supported() = true
        override fun discover(): String = dir.absolutePath
        override fun onFound(path: String): Boolean {
            // libvlc.dll needs libvlccore.dll from the same folder
            NativeLibrary.addSearchPath("libvlccore", path)
            NativeLibrary.addSearchPath("libvlc", path)
            return true
        }
        override fun onSetPluginPath(path: String): Boolean {
            val plugins = File(path, "plugins").absolutePath
            if (org.phoenicx.nova.platform.Os.isWindows) runCatching {
                Native.load("msvcrt", MsvcRt::class.java)._putenv("VLC_PLUGIN_PATH=$plugins")
            }
            return true
        }
    }

    /** The libVLC options: no title on the video, hardware decoding, and PHOENIXA's subtitle look */
    private val options = arrayOf(
        "--no-video-title-show",
        "--no-snapshot-preview",
        "--no-osd",
        "--quiet",
        "--no-stats",
        "--avcodec-hw=any",
        // Smaller start-up buffer: a jump plays again sooner. (Exact jumps, not key-frame jumps: watch parties need them.)
        "--network-caching=2500",
        // Never show broken (blocky) pictures after a pause or a jump: wait for the next whole frame
        "--no-avcodec-corrupted",
        // Don't skip decoding work when running late (that's what makes the picture go blocky)
        "--no-avcodec-hurry-up",
        "--file-caching=1000",
        "--http-reconnect",
        "--no-sub-autodetect-file",
        // Subtitles: white, bold, with a soft dark shadow, about 5 % of the picture's height (like the Android app)
        "--freetype-rel-fontsize=20",
        "--freetype-bold",
        "--freetype-color=16777215",
        "--freetype-outline-thickness=2",
        "--freetype-outline-opacity=150",
        "--freetype-shadow-opacity=200",
        "--freetype-shadow-distance=0.04",
        "--freetype-background-opacity=0",
        "--sub-margin=40",
        "--audio-time-stretch",
    )

    /** The libVLC instance (made once); null when libVLC couldn't be loaded */
    @Synchronized
    fun factory(): MediaPlayerFactory? {
        factory?.let { return it }
        return runCatching {
            val dir = bundledDir
            val f = if (dir != null) MediaPlayerFactory(NativeDiscovery(BundledStrategy(dir)), *options)
            else MediaPlayerFactory(*options)   // a VLC installed on this PC
            factory = f
            loadError = null
            f
        }.onFailure {
            loadError = "The video player (libVLC) couldn't be started: ${it.message ?: it.javaClass.simpleName}"
        }.getOrNull()
    }
}
