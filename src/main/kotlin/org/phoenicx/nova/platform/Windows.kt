package org.phoenicx.nova.platform

import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Structure

/** Windows' own power information (GetSystemPowerStatus in kernel32) */
@Suppress("PropertyName")
@Structure.FieldOrder("ACLineStatus", "BatteryFlag", "BatteryLifePercent", "SystemStatusFlag", "BatteryLifeTime", "BatteryFullLifeTime")
class SystemPowerStatus : Structure() {
    @JvmField var ACLineStatus: Byte = 0
    @JvmField var BatteryFlag: Byte = 0
    @JvmField var BatteryLifePercent: Byte = 0
    @JvmField var SystemStatusFlag: Byte = 0
    @JvmField var BatteryLifeTime: Int = 0
    @JvmField var BatteryFullLifeTime: Int = 0
}

private interface Kernel32Power : Library {
    fun GetSystemPowerStatus(status: SystemPowerStatus): Boolean
    /** Keeps the screen on while a video plays (ES_CONTINUOUS | ES_DISPLAY_REQUIRED | ES_SYSTEM_REQUIRED) */
    fun SetThreadExecutionState(flags: Int): Int
}

private val kernel32: Kernel32Power? by lazy {
    if (!Os.isWindows) null else runCatching { Native.load("kernel32", Kernel32Power::class.java) }.getOrNull()
}

object Battery {
    /** (percent, charging), or null on a PC without a battery (or not on Windows) */
    fun read(): Pair<Int, Boolean>? {
        val k = kernel32 ?: return null
        val s = SystemPowerStatus()
        if (!runCatching { k.GetSystemPowerStatus(s) }.getOrDefault(false)) return null
        val flag = s.BatteryFlag.toInt() and 0xFF
        val pct = s.BatteryLifePercent.toInt() and 0xFF
        // 128 = no battery, 255 = unknown
        if (flag == 128 || flag == 255 || pct > 100) return null
        val charging = (flag and 8) != 0 || (s.ACLineStatus.toInt() and 0xFF) == 1
        return pct to charging
    }
}

private interface WinMm : Library {
    fun timeBeginPeriod(ms: Int): Int
    fun timeEndPeriod(ms: Int): Int
}

/**
 * Windows normally wakes programs only every few milliseconds, so pictures of a film can land a little
 * early or late and movement looks uneven. While the player is open, ask for exact timing (1 ms).
 */
object ExactTiming {
    private val winmm: WinMm? by lazy { if (!Os.isWindows) null else runCatching { Native.load("winmm", WinMm::class.java) }.getOrNull() }
    private var on = false
    @Synchronized fun set(exact: Boolean) {
        if (exact == on) return
        val w = winmm ?: return
        on = exact
        runCatching { if (exact) w.timeBeginPeriod(1) else w.timeEndPeriod(1) }
    }
}

/** Stops Windows from turning the screen off or going to sleep while a film plays */
object KeepAwake {
    private const val ES_CONTINUOUS = 0x80000000.toInt()
    private const val ES_SYSTEM_REQUIRED = 0x00000001
    private const val ES_DISPLAY_REQUIRED = 0x00000002
    private val worker = java.util.concurrent.Executors.newSingleThreadExecutor { r -> Thread(r, "keep-awake").apply { isDaemon = true } }

    // SetThreadExecutionState works per thread: always call it from the same one
    fun set(awake: Boolean) {
        val k = kernel32 ?: return
        worker.execute {
            runCatching {
                k.SetThreadExecutionState(if (awake) ES_CONTINUOUS or ES_SYSTEM_REQUIRED or ES_DISPLAY_REQUIRED else ES_CONTINUOUS)
            }
        }
    }
}

/**
 * Windows notifications (the little message at the bottom right), through the tray icon.
 * Clicking one brings PHOENIXA to the front and runs its action.
 */
object Notifier {
    private var icon: java.awt.TrayIcon? = null
    private var onClick: (() -> Unit)? = null
    var bringToFront: () -> Unit = {}

    private fun ensure(): java.awt.TrayIcon? {
        icon?.let { return it }
        if (!java.awt.SystemTray.isSupported()) return null
        return runCatching {
            val img = javax.imageio.ImageIO.read(Notifier::class.java.getResourceAsStream("/icons/app.png"))
            val t = java.awt.TrayIcon(img, "PHOENIXA").apply {
                isImageAutoSize = true
                addActionListener { bringToFront(); onClick?.invoke() }
                addMouseListener(object : java.awt.event.MouseAdapter() {
                    override fun mouseClicked(e: java.awt.event.MouseEvent) { if (e.clickCount >= 1) bringToFront() }
                })
            }
            java.awt.SystemTray.getSystemTray().add(t)
            icon = t
            t
        }.getOrNull()
    }

    fun show(title: String, text: String, action: (() -> Unit)? = null): Boolean {
        val t = ensure() ?: return false
        onClick = action
        t.displayMessage(title, text, java.awt.TrayIcon.MessageType.NONE)
        return true
    }

    fun remove() {
        icon?.let { runCatching { java.awt.SystemTray.getSystemTray().remove(it) } }
        icon = null
    }
}
