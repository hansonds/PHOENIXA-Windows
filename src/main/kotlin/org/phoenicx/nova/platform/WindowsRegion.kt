package org.phoenicx.nova.platform

/** A text file packed with the app (Android's "assets") */
fun asset(path: String): String =
    (NovaResources::class.java.getResourceAsStream("/$path") ?: throw java.io.FileNotFoundException(path)).use { it.readBytes().decodeToString() }
private object NovaResources

/** What Windows' settings say about the place this PC is in */
object WindowsRegion {
    private interface Kernel32 : com.sun.jna.Library { fun GetUserDefaultGeoName(name: CharArray, size: Int): Int }

    /** "IN" */
    val country: String get() {
        if (Os.isWindows) runCatching {
            val b = CharArray(16)
            val n = com.sun.jna.Native.load("kernel32", Kernel32::class.java).GetUserDefaultGeoName(b, b.size)
            if (n > 1) String(b, 0, n - 1).takeIf { it.length == 2 }?.let { return it }
        }
        return java.util.Locale.getDefault().country
    }

    private interface User32 : com.sun.jna.Library { fun SystemParametersInfoW(what: Int, p: Int, out: com.sun.jna.ptr.IntByReference, how: Int): Boolean }

    /** Settings → Accessibility → Visual effects → Animation effects */
    val animations: Boolean by lazy {
        if (!Os.isWindows) true else runCatching {
            val r = com.sun.jna.ptr.IntByReference(1)
            !com.sun.jna.Native.load("user32", User32::class.java).SystemParametersInfoW(0x1042, 0, r, 0) || r.value != 0
        }.getOrDefault(true)
    }
}
