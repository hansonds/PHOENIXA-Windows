package org.phoenicx.nova.live

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.phoenicx.nova.NovaApp
import org.phoenicx.nova.i18n.tr
import java.io.BufferedReader
import java.io.File
import java.util.concurrent.TimeUnit

/** An M3U link the owner of this device added */
data class Playlist(val id: String, val name: String, val url: String)

data class Channel(
    val name: String, val url: String, val logo: String?, val group: String,
    /** What some servers insist on */
    val userAgent: String? = null, val referer: String? = null,
    /** A channel of the server's own Live TV: the server is asked for its stream when it's opened */
    val itemId: String? = null,
    /** …and what's on there now */
    val now: String? = null,
)

/** Where Live TV's channels come from: this device's own playlist, one the server owner shares (Torvia), or the server's Live TV */
data class LiveSource(val key: String, val name: String, val kind: Kind, val url: String = "") { enum class Kind { Own, Shared, Server } }

data class ChannelGroup(val name: String, val channels: List<Channel>)

/**
 * Live TV from the person's own M3U playlists. They belong to this device, not to a profile: everyone who
 * uses PHOENIXA here sees the same one. PHOENIXA itself brings no playlist and no channels.
 */
object LiveTv {
    private val sp by lazy { org.phoenicx.nova.platform.Store("live") }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    var playlists by mutableStateOf(readList()); private set
    var activeId by mutableStateOf(sp.getString("active", null)); private set
    val active: Playlist? get() = playlists.firstOrNull { it.id == activeId }

    /** What the server has for the person who is signed in; it was the same the last time until it answers */
    private data class FromServer(val profile: String?, val shared: List<LiveSource>, val tv: Boolean)
    private var fromServer by mutableStateOf(FromServer(null, emptyList(), false))
    val shared: List<LiveSource> get() = fromServer.shared

    val sources: List<LiveSource> get() = fromServer.shared +
        listOfNotNull(active?.let { LiveSource(it.id, it.name, LiveSource.Kind.Own, it.url) }) +
        (if (fromServer.tv) listOf(LiveSource("jf|" + fromServer.profile, tr("Server's Live TV"), LiveSource.Kind.Server)) else emptyList())
    private var chosen by mutableStateOf(sp.getString("source", null))
    val source: LiveSource? get() = sources.let { l -> l.firstOrNull { it.key == chosen } ?: l.firstOrNull() }
    fun show(s: LiveSource) { chosen = s.key; sp.edit().putString("source", s.key).apply(); open() }

    /** Another person signed in: at once what the server had for them last time */
    fun person(profile: String?) {
        if (fromServer.profile == profile) return
        val o = runCatching { JSONObject(sp.getString("srv_$profile", null) ?: "{}") }.getOrDefault(JSONObject())
        fromServer = FromServer(profile, sharedFrom(o.optJSONArray("playlists"), profile), o.optBoolean("tv"))
        if (shownId != source?.key) { groups = null; error = null; shownId = null }
    }

    /** Signed out or removed here: nothing the server gave them stays on this device */
    fun forget(profile: String) {
        val o = runCatching { JSONObject(sp.getString("srv_$profile", null) ?: "{}") }.getOrDefault(JSONObject())
        sharedFrom(o.optJSONArray("playlists"), profile).forEach { file(it.key).delete() }
        file("jf|$profile").delete()
        sp.edit().remove("srv_$profile").apply()
    }

    private fun sharedFrom(a: JSONArray?, profile: String?): List<LiveSource> = if (a == null) emptyList() else (0 until a.length()).mapNotNull { a.optJSONObject(it) }
        .filter { it.optString("id").isNotBlank() }
        .map { LiveSource("sh|$profile|" + it.optString("id"), it.optString("name").ifBlank { tr("Live TV") }, LiveSource.Kind.Shared, it.optString("id")) }

    /** Asks the server again: a playlist switched on, off or changed in Torvia shows by itself */
    suspend fun askServer() {
        val app = NovaApp.instance
        val profile = app.prefs.activeKey ?: return
        if (!app.api.isLoggedIn) return
        person(profile)
        suspend fun ask(path: String): Pair<Int, String>? = try { app.api.raw("GET", path) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { null }
        val a = ask("/TorviaLive/Playlists")
        val b = ask("/LiveTv/Channels?userId=${app.api.userId}&limit=1&enableUserData=false")
        if (app.prefs.activeKey != profile) return
        val list: JSONArray? = when (a?.first) {
            200 -> runCatching { JSONObject(a.second).optJSONArray("playlists") }.getOrNull()
            // (Not this person any more, or a server without it)
            401, 403, 404 -> JSONArray()
            else -> null
        }
        val tv: Boolean? = when (b?.first) { 200 -> runCatching { JSONObject(b.second).optInt("TotalRecordCount") > 0 }.getOrNull(); 401, 403, 404 -> false; else -> null }
        val next = FromServer(profile, if (list != null) sharedFrom(list, profile) else fromServer.shared, tv ?: fromServer.tv)
        if (next == fromServer) return
        // Playlists taken away or changed: their saved channels go too
        (fromServer.shared - next.shared.toSet()).filter { o -> next.shared.none { it.key == o.key } }.forEach { file(it.key).delete() }
        fromServer = next
        sp.edit().putString("srv_$profile", JSONObject().put("tv", next.tv).put("playlists", JSONArray().apply {
            next.shared.forEach { put(JSONObject().put("id", it.url).put("name", it.name)) }
        }).toString()).apply()
        if (shownId != null && shownId != source?.key) { groups = null; shownId = null; open() }
    }

    /** The active playlist's channels by group, in the playlist's own order; null = not read yet */
    var groups by mutableStateOf<List<ChannelGroup>?>(null); private set
    var loading by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null); private set
    /** Whose [groups] these are */
    private var shownId: String? = null

    /** The channels the player goes through, and the one it's on (the list shows that one when it's back) */
    var playing: List<Channel> = emptyList()
    var playingIndex by mutableStateOf(-1)

    private fun readList(): List<Playlist> = runCatching {
        val a = JSONArray(sp.getString("list", "[]"))
        (0 until a.length()).map { a.getJSONObject(it).let { o -> Playlist(o.getString("id"), o.getString("name"), o.getString("url")) } }
    }.getOrDefault(emptyList())

    private fun keep(l: List<Playlist>) {
        playlists = l
        sp.edit().putString("list", JSONArray().apply { l.forEach { put(JSONObject().put("id", it.id).put("name", it.name).put("url", it.url)) } }.toString()).apply()
    }

    fun activate(id: String?) {
        activeId = id
        sp.edit().putString("active", id).apply()
        if (id != null) { chosen = id; sp.edit().putString("source", id).apply() }
        if (shownId != source?.key) { groups = null; error = null; shownId = null }
        if (source != null) open()
    }

    fun remove(id: String) {
        keep(playlists.filter { it.id != id })
        file(id).delete()
        if (activeId == id) activate(null)
    }

    /** What was typed or pasted, as a link that can be opened; null = that isn't a link */
    fun tidy(text: String): String? {
        var t = text.trim().trim('"', '<', '>').trim()
        if (t.isEmpty() || t.any { it.isWhitespace() }) return null
        if (!t.contains("://")) t = "https://$t"
        if (!t.startsWith("http://", true) && !t.startsWith("https://", true)) return null
        // The page of a file on GitHub: the file itself
        Regex("^https?://(?:www\\.)?github\\.com/([^/]+)/([^/]+)/(?:blob|raw)/(.+)$", RegexOption.IGNORE_CASE).find(t)?.let { m ->
            t = "https://raw.githubusercontent.com/${m.groupValues[1]}/${m.groupValues[2]}/${m.groupValues[3].substringBefore('?').removePrefix("refs/heads/")}"
        }
        val host = runCatching { java.net.URI(t.substringBefore('|')).host }.getOrNull() ?: return null
        return t.takeIf { host.contains('.') || host.equals("localhost", true) || host.contains(':') }
    }

    private fun nameFrom(url: String): String =
        java.net.URLDecoder.decode(url.substringBefore('?').trimEnd('/').substringAfterLast('/').ifBlank { url.substringAfter("://") }, "UTF-8")
            .replace(Regex("\\.m3u8?$", RegexOption.IGNORE_CASE), "").take(40).ifBlank { "M3U" }

    /**
     * Adds a playlist (or changes [old]) once its channels could really be read, and makes it the active one.
     * Returns what went wrong, or null.
     */
    suspend fun add(link: String, name: String, old: Playlist? = null): String? {
        var url = tidy(link) ?: return tr("That isn't a link")
        val list = try { read(url) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) {
            // Typed without http(s): perhaps the server only knows the plain one
            val plain = if (!link.contains("://")) url.replaceFirst("https://", "http://") else null
            val second = plain?.let { p -> try { read(p) } catch (c: kotlinx.coroutines.CancellationException) { throw c } catch (_: Exception) { null } }
                ?: return why(e)
            url = plain!!; second
        }
        if (list.isEmpty()) return tr("No channels found in this link")
        // The same link again: that one is used, not a second copy
        val same = old ?: playlists.firstOrNull { it.url == url }
        val p = Playlist(same?.id ?: "p${System.currentTimeMillis()}", name.trim().take(60).ifBlank { same?.name?.takeIf { old == null } ?: nameFrom(url) }, url)
        withContext(Dispatchers.IO) { store(p.id, list) }
        keep(if (same != null) playlists.map { if (it.id == p.id) p else it } else playlists + p)
        shownId = p.id; error = null
        groups = byGroup(list)
        activate(p.id)
        return null
    }

    private fun why(e: Exception): String = when (e) {
        is java.net.UnknownHostException -> tr("Can't find that address")
        is Status -> if (e.code == 404) tr("There is no file at that link") else tr("The server answered {0}", e.code)
        else -> tr("Couldn't open that link")
    }

    /** Live TV is opened: what was saved shows at once, and it's looked at for changes now and then */
    fun open(now: Boolean = false) {
        val p = source ?: return
        scope.launch {
            if (shownId != p.key || groups == null) {
                if (shownId != p.key) { groups = null; error = null }
                val saved = withContext(Dispatchers.IO) { restore(p.key) }
                if (source?.key != p.key) return@launch
                if (saved != null) { groups = byGroup(saved); shownId = p.key }
            }
            // (The server's own Live TV: what's on now is always asked)
            val age = if (p.kind == LiveSource.Kind.Server) Long.MAX_VALUE else System.currentTimeMillis() - file(p.key).lastModified()
            if (now || groups == null || age > 30 * 60_000L || age < 0) refresh(p)
        }
    }

    private val one = Mutex()
    private suspend fun refresh(p: LiveSource) = one.withLock {
        if (source?.key != p.key) return@withLock
        loading = true
        try {
            val list = when (p.kind) {
                LiveSource.Kind.Own -> read(p.url)
                LiveSource.Kind.Shared -> {
                    val (code, body) = NovaApp.instance.api.raw("GET", "/TorviaLive/Playlists/" + java.net.URLEncoder.encode(p.url, "UTF-8") + "/m3u")
                    if (code != 200) throw Status(code)
                    withContext(Dispatchers.IO) { parse(body.reader().buffered()) }
                }
                LiveSource.Kind.Server -> NovaApp.instance.api.liveChannels()
            }
            if (list.isEmpty()) { if (groups == null) error = tr("No channels found in this link") }
            else {
                withContext(Dispatchers.IO) { store(p.key, list) }
                if (source?.key == p.key) {
                    val fresh = byGroup(list)
                    if (fresh != groups) groups = fresh
                    shownId = p.key; error = null
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) { throw e
        } catch (e: Exception) { if (groups == null && source?.key == p.key) error = why(e) // (no internet: the saved ones stay)
        } finally { loading = false }
    }

    private fun byGroup(l: List<Channel>) = l.groupBy { it.group }.map { ChannelGroup(it.key, it.value) }

    // ---- Kept on the device, so it opens at once ----
    private fun file(id: String) = File(org.phoenicx.nova.platform.AppDirs.data, "live/" + (if (id.contains('|')) "s" + id.hashCode().toUInt().toString(16) else id) + ".json")

    private fun store(id: String, l: List<Channel>) {
        val a = JSONArray()
        l.forEach { c -> a.put(JSONObject().put("n", c.name).put("u", c.url).put("g", c.group).put("l", c.logo).put("a", c.userAgent).put("r", c.referer).put("i", c.itemId)) }
        val f = file(id); f.parentFile?.mkdirs()
        val t = File(f.path + ".tmp"); t.writeText(a.toString())
        if (!t.renameTo(f)) { f.delete(); t.renameTo(f) }
    }

    private fun restore(id: String): List<Channel>? = runCatching {
        val a = JSONArray(file(id).readText())
        fun JSONObject.text(k: String) = if (has(k)) getString(k) else null
        (0 until a.length()).map { a.getJSONObject(it).let { o -> Channel(o.getString("n"), o.getString("u"), o.text("l"), o.getString("g"), o.text("a"), o.text("r"), o.text("i")) } }
    }.getOrNull()?.takeIf { it.isNotEmpty() }

    // ---- Reading the M3U ----
    private class Status(val code: Int) : Exception("HTTP $code")
    private val http by lazy {
        OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(40, TimeUnit.SECONDS).build()
    }

    private suspend fun read(url: String): List<Channel> = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(url).header("User-Agent", "PHOENIXA").header("Cache-Control", "no-cache").build()
        http.newCall(req).execute().use { r ->
            if (!r.isSuccessful) throw Status(r.code)
            r.body?.charStream()?.buffered()?.let { parse(it) } ?: emptyList()
        }
    }

    /** At most this many (a list of a whole provider can be endless, a TV stick's memory isn't) */
    private const val MOST = 20_000

    fun parse(r: BufferedReader): List<Channel> {
        val out = ArrayList<Channel>()
        var name: String? = null; var logo: String? = null; var group = ""; var ua: String? = null; var ref: String? = null
        var first = true
        while (out.size < MOST) {
            var line = (r.readLine() ?: break).trim()
            if (first) { line = line.removePrefix("\uFEFF"); first = false }
            when {
                line.isEmpty() -> {}
                line.startsWith("#EXTINF", true) -> {
                    // The name comes after the first comma that isn't inside quotes (links to pictures can have commas too)
                    var comma = -1; var quoted = false
                    for (i in line.indices) { if (line[i] == '"') quoted = !quoted else if (line[i] == ',' && !quoted) { comma = i; break } }
                    val head = if (comma >= 0) line.substring(0, comma) else line
                    name = (if (comma >= 0) line.substring(comma + 1).trim() else "").ifEmpty { attr(head, "tvg-name") ?: "?" }
                    logo = attr(head, "tvg-logo")?.takeIf { it.startsWith("http", true) }
                    group = attr(head, "group-title") ?: ""
                    ua = attr(head, "http-user-agent"); ref = attr(head, "http-referrer") ?: attr(head, "http-referer")
                }
                line.startsWith("#EXTGRP:", true) -> group = line.substring(8).trim()
                line.startsWith("#EXTVLCOPT:", true) -> {
                    val k = line.substring(11).substringBefore('=').trim().lowercase(); val v = line.substringAfter('=', "").trim()
                    if (v.isNotEmpty()) { if (k == "http-user-agent") ua = v; if (k == "http-referrer" || k == "http-referer") ref = v }
                }
                line.startsWith("#") -> {}
                name != null -> {
                    // "link|User-Agent=…&Referer=…", as Kodi writes it
                    line.substringAfter('|', "").split('&').forEach { p ->
                        val v = runCatching { java.net.URLDecoder.decode(p.substringAfter('=', "").trim(), "UTF-8") }.getOrDefault("")
                        if (v.isNotEmpty()) when (p.substringBefore('=').trim().lowercase()) { "user-agent" -> ua = v; "referer", "referrer" -> ref = v }
                    }
                    val url = line.substringBefore('|').trim()
                    if (url.contains("://")) out += Channel(name!!, url, logo, group.ifBlank { tr("Other") }, clean(ua), clean(ref))
                    name = null; logo = null; ua = null; ref = null
                }
            }
        }
        return out
    }

    // (A header may only have plain characters: anything else would stop the player)
    private fun clean(h: String?) = h?.filter { it in ' '..'~' }?.trim()?.takeIf { it.isNotEmpty() }

    private fun attr(line: String, key: String): String? {
        val i = line.indexOf("$key=\"", ignoreCase = true); if (i < 0) return null
        val from = i + key.length + 2; val to = line.indexOf('"', from)
        return if (to < 0) null else line.substring(from, to).trim().ifEmpty { null }
    }

    // ---- From the phone to the TV ----
    /** (TV) a playlist sent from the phone: saved, and used right away */
    fun fromPhone(link: String, name: String) {
        scope.launch {
            val e = add(link, name)
            org.phoenicx.nova.platform.Toast.show(e ?: tr("{0} was added from your phone. It's under Live TV", active?.name ?: name), long = true)
        }
    }
}
