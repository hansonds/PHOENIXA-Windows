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
 * DTS / DTS-HD, TrueHD, E-AC3, PGS and ASS subtitles…, using the graphics card to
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

    /** Normal, and with "Sharper picture" (each made once) */
    private val factories = java.util.concurrent.ConcurrentHashMap<String, MediaPlayerFactory>()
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
        "--avcodec-hw=any",
        // Start, and go on after a jump, once this much film is loaded. (Exact jumps, not key-frame jumps: watch parties need them.)
        "--network-caching=1200",
        // While playing, keep loading ahead (up to 96 MB), so a slow moment of the internet doesn't interrupt the film
        "--prefetch-buffer-size=98304",
        // Never show broken (blocky) pictures after a pause or a jump: wait for the next whole frame
        "--no-avcodec-corrupted",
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

    /** Options that need a part of libVLC which may be missing (libVLC refuses to start with an unknown option) */
    private fun extraOptions(sharper: Boolean): List<String> = buildList {
        val plugins = bundledDir?.let { File(it, "plugins") } ?: return@buildList
        // Sound with another sample rate than Windows uses (44.1 kHz songs): convert it with the best quality
        if (File(plugins, "audio_filter/libsamplerate_plugin.dll").exists()) add("--src-converter-type=0")
        // The graphics card's own AI upscaling (NVIDIA RTX, AMD, Intel); libVLC goes back to normal where it isn't available
        if (sharper && File(plugins, "video_output/libdirect3d11_plugin.dll").exists()) add("--d3d11-upscale-mode=super")
    }

    /**
     * The libVLC instance (made once); null when libVLC couldn't be loaded.
     * [test]: more options, for the self-test.
     */
    @Synchronized
    fun factory(sharper: Boolean = false, test: List<String> = emptyList()): MediaPlayerFactory? {
        val key = "$sharper $test"
        factories[key]?.let { return it }
        return runCatching {
            val dir = bundledDir
            val all = (options.toList() + extraOptions(sharper) + test).toTypedArray()
            val f = if (dir != null) MediaPlayerFactory(NativeDiscovery(BundledStrategy(dir)), *all)
            else MediaPlayerFactory(*all)   // a VLC installed on this PC
            factories[key] = f
            loadError = null
            f
        }.onFailure {
            loadError = "The video player (libVLC) couldn't be started: ${it.message ?: it.javaClass.simpleName}"
        }.getOrNull()
    }
}
