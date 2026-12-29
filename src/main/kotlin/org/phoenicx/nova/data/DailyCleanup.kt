package org.phoenicx.nova.data

import org.phoenicx.nova.platform.AppDirs
import org.phoenicx.nova.platform.Store
import org.json.JSONArray
import java.io.File

/**
 * Once a day, when PHOENIXA is opened: files it no longer needs are removed. Downloaded films and episodes are
 * never touched, nor are settings, sign-ins and playlists. The pictures seen last stay, so pages still open at once.
 */
object DailyCleanup {
    private const val KEEP_PICTURES = 100L * 1024 * 1024
    private const val DAY = 24 * 3600_000L

    private val sp by lazy { Store("cleanup") }
    private fun today() = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())

    /** True the first time it's asked on a day, for this [part] */
    private fun due(part: String): Boolean {
        val now = today()
        if (sp.getString(part, null) == now) return false
        sp.edit().putString(part, now).apply()
        return true
    }

    /** PHOENIXA was opened */
    fun opened() {
        if (!due("files")) return
        Thread {
            // (Not while the first page is loading)
            Thread.sleep(8_000)
            runCatching { leftovers() }
            runCatching { downloads() }
            runCatching { channels() }
        }.apply { isDaemon = true; priority = Thread.MIN_PRIORITY }.start()
    }

    /** Everything temporary that isn't the pictures or the downloads, when it's more than a day old */
    internal fun leftovers() {
        AppDirs.cache.listFiles()?.filter { it.name != "images" }?.forEach { top ->
            top.walkBottomUp().forEach { f ->
                if (f.isFile && old(f, DAY)) f.delete()
                else if (f.isDirectory && f != top && f.list()?.isEmpty() == true && old(f, DAY)) f.delete()
            }
        }
    }

    /** Folders of downloads that aren't in the list any more (nothing is touched when the list can't be read) */
    private fun downloads() {
        val list = File(AppDirs.local, "downloads/index.json").takeIf { it.exists() } ?: return
        val a = JSONArray(list.readText())
        val known = (0 until a.length()).map { a.getJSONObject(it).getString("id") }.toSet()
        // (An empty list next to films could also be a list that got lost: then nothing is touched)
        if (known.isEmpty()) return
        File(AppDirs.local, "downloads").listFiles()?.forEach { d ->
            if (d.isDirectory && d.name !in known && old(d, 2 * DAY)) d.deleteRecursively()
        }
    }

    /** Saved channel lists nobody has opened for a month (they're read again when needed) */
    private fun channels() {
        val own = org.phoenicx.nova.live.LiveTv.playlists.map { it.id + ".json" }.toSet()
        File(AppDirs.data, "live").listFiles()?.forEach { f -> if (f.isFile && f.name !in own && old(f, 30 * DAY)) f.delete() }
    }

    private fun old(f: File, age: Long) = f.lastModified().let { it in 1 until System.currentTimeMillis() - age }

    /**
     * The pictures that weren't shown for the longest time go, until 100 MB are left. Called just before the
     * picture cache is opened: its own list says which were used last, and is told what was removed.
     */
    fun pictures(dir: File) { if (due("pictures")) trim(dir) }

    internal fun trim(dir: File) = runCatching {
        val list = File(dir, "journal")
        if (!list.exists()) return@runCatching
        val text = list.readText()
        // (Cut off in the middle of a line: the cache puts that right itself, so not today)
        if (!text.endsWith("\n")) return@runCatching
        val lines = text.split('\n')
        if (lines[0] != "libcore.io.DiskLruCache" || lines[1] != "1") return@runCatching
        val used = LinkedHashMap<String, Long>(0, 0.75f, true)
        lines.drop(5).forEach { l ->
            val p = l.split(' ')
            when (p[0]) {
                "CLEAN" -> used[p[1]] = p.drop(2).sumOf { it.toLong() }
                "READ" -> used[p[1]]
                "REMOVE" -> used.remove(p[1])
            }
        }
        var size = used.values.sum()
        val gone = StringBuilder()
        for ((key, bytes) in used.entries.toList()) {
            if (size <= KEEP_PICTURES) break
            File(dir, "$key.0").delete(); File(dir, "$key.1").delete()
            gone.append("REMOVE ").append(key).append('\n')
            size -= bytes
        }
        if (gone.isNotEmpty()) list.appendText(gone.toString())
        // Files the list doesn't know (left behind when the app was closed while saving one)
        val known = used.keys
        dir.listFiles()?.forEach { f -> if (!f.name.startsWith("journal") && f.name.substringBefore('.') !in known && old(f, DAY)) f.delete() }
    }
}
