package org.phoenicx.nova.data

import org.json.JSONArray
import org.json.JSONObject

/*
 * Dashboard for server admins: who is watching now, recent activity, signed-in devices,
 * scanning libraries, restart / shut down, and (when the server has it) Torvia.
 * Uses the normal Jellyfin admin API plus Torvia's own admin calls.
 */

data class NowPlaying(
    val sessionId: String,
    val userName: String,
    val deviceName: String,
    val client: String,
    val version: String,
    val title: String,
    val subtitle: String,
    val positionMs: Long,
    val durationMs: Long,
    val paused: Boolean,
    val method: String,
)

data class ActivityEntry(val name: String, val overview: String, val date: String, val severity: String, val type: String)

data class DeviceEntry(
    val id: String,
    val name: String,
    val customName: String,
    val app: String,
    val appVersion: String,
    val userName: String,
    val lastActive: String,
)

data class ServerUser(val id: String, val name: String)

data class TorviaAdminInfo(
    val installedVersion: String?,
    val latestVersion: String?,
    val updateFrom: String?,
    val packageName: String = "Torvia",
    val lastSync: String?,
    val pushEnabled: Boolean,
    val pushReady: Boolean,
    val pushDevices: Int,
)

class AdminException(message: String) : Exception(message)

class AdminApi(private val api: JellyfinApi) {

    private fun JSONObject.s(k: String) = if (isNull(k)) "" else optString(k, "")
    private fun JSONArray?.objects(): List<JSONObject> =
        if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
    private fun enc(s: String) = java.net.URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    private fun fail(code: Int, body: String): Nothing {
        val msg = runCatching { JSONObject(body).let { it.optString("message").ifBlank { it.optString("error") } } }.getOrNull()
        throw AdminException(
            msg?.takeIf { it.isNotBlank() } ?: when (code) {
                401, 403 -> "Only server admins can do this."
                404 -> "The server doesn't have this."
                else -> "The server answered with error $code."
            }
        )
    }

    private suspend fun get(path: String): String {
        val (code, body) = api.raw("GET", path)
        if (code !in 200..299) fail(code, body)
        return body
    }

    private suspend fun send(method: String, path: String, body: JSONObject? = null): String {
        val (code, text) = api.raw(method, path, body, once = true)
        if (code !in 200..299) fail(code, text)
        return text
    }

    /** True when the signed-in user is an administrator of this server */
    /** null when the server couldn't be asked (no internet): then the last known answer is kept */
    suspend fun isAdmin(): Boolean? = runCatching {
        JSONObject(get("/Users/Me")).optJSONObject("Policy")?.optBoolean("IsAdministrator") == true
    }.getOrNull()

    // ---------- Now playing ----------

    suspend fun nowPlaying(): List<NowPlaying> =
        JSONArray(get("/Sessions?activeWithinSeconds=960")).objects().mapNotNull { s ->
            val item = s.optJSONObject("NowPlayingItem") ?: return@mapNotNull null
            val ps = s.optJSONObject("PlayState") ?: JSONObject()
            val series = item.s("SeriesName")
            val title = if (series.isNotBlank()) series else item.s("Name")
            val sub = when {
                series.isNotBlank() -> {
                    val se = if (!item.isNull("ParentIndexNumber") && !item.isNull("IndexNumber"))
                        "S${item.optInt("ParentIndexNumber")}:E${item.optInt("IndexNumber")} · " else ""
                    se + item.s("Name")
                }
                item.optInt("ProductionYear") > 0 -> item.optInt("ProductionYear").toString()
                else -> ""
            }
            NowPlaying(
                sessionId = s.s("Id"),
                userName = s.s("UserName").ifBlank { "Someone" },
                deviceName = s.s("DeviceName"),
                client = s.s("Client"),
                version = s.s("ApplicationVersion"),
                title = title,
                subtitle = sub,
                positionMs = ps.optLong("PositionTicks") / 10_000,
                durationMs = item.optLong("RunTimeTicks") / 10_000,
                paused = ps.optBoolean("IsPaused"),
                method = when (ps.s("PlayMethod")) {
                    "DirectPlay" -> "Direct play"
                    "DirectStream" -> "Direct stream"
                    "Transcode" -> "Transcoding"
                    else -> ""
                },
            )
        }

    // ---------- Activity ----------

    suspend fun activity(limit: Int = 60): List<ActivityEntry> =
        JSONObject(get("/System/ActivityLog/Entries?startIndex=0&limit=$limit")).optJSONArray("Items").objects().map {
            ActivityEntry(it.s("Name"), it.s("ShortOverview").ifBlank { it.s("Overview") }, it.s("Date"), it.s("Severity"), it.s("Type"))
        }

    // ---------- Devices ----------

    suspend fun devices(): List<DeviceEntry> =
        JSONObject(get("/Devices")).optJSONArray("Items").objects().map {
            DeviceEntry(
                id = it.s("Id"), name = it.s("Name"), customName = it.s("CustomName"),
                app = it.s("AppName"), appVersion = it.s("AppVersion"),
                userName = it.s("LastUserName"), lastActive = it.s("DateLastActivity"),
            )
        }.sortedByDescending { it.lastActive }

    /** Signs that device out (it has to sign in again) */
    suspend fun deleteDevice(id: String) { send("DELETE", "/Devices?id=${enc(id)}") }

    /** Gives a device its own name on the server; blank = back to its own name */
    suspend fun renameDevice(id: String, name: String) {
        // (The body's "Id" is a number on the server, so only DeviceId and CustomName are sent)
        send("POST", "/Devices/Options?id=${enc(id)}", JSONObject().put("DeviceId", id).put("CustomName", name.trim()))
    }

    // ---------- Quick Connect ----------

    /** Signs in the device showing [code] as [userId] (yourself when null) */
    suspend fun authorizeQuickConnect(code: String, userId: String?) {
        val q = "/QuickConnect/Authorize?code=${enc(code)}" + (userId?.takeIf { it.isNotBlank() }?.let { "&userId=${enc(it)}" } ?: "")
        val (c, body) = api.raw("POST", q, null, once = true)
        when {
            c in 200..299 && body.trim() != "false" -> return
            c in 200..299 || c == 404 || c == 400 -> throw AdminException("That code wasn't found or has expired. Check the code on the other device and try again.")
            c == 401 -> throw AdminException("Quick Connect is turned off on the server (Dashboard → General → Quick Connect).")
            c == 403 -> throw AdminException("You can't sign in as that user.")
            else -> fail(c, body)
        }
    }

    // ---------- Server ----------

    suspend fun scanAllLibraries() { send("POST", "/Library/Refresh") }
    suspend fun restart() { send("POST", "/System/Restart") }
    suspend fun shutdown() { send("POST", "/System/Shutdown") }

    suspend fun users(): List<ServerUser> =
        JSONArray(get("/Users")).objects().map { ServerUser(it.s("Id"), it.s("Name")) }.sortedBy { it.name.lowercase() }

    // ---------- Torvia ----------

    private val torviaId = "d793e3f9-364f-4640-9ebb-7c807bfcb90e"
    private fun sameId(a: String, b: String) = a.replace("-", "").equals(b.replace("-", ""), true)

    /** null when the server doesn't have Torvia */
    /** Is the Torvia plugin on the server? Version when it is, "" when not; null = couldn't check */
    suspend fun torviaVersion(): String? = runCatching {
        val plugins = JSONArray(get("/Plugins")).objects()
        val p = plugins.firstOrNull { sameId(it.s("Id"), torviaId) || it.s("Name").equals("Torvia", true) }
        p?.s("Version")?.ifBlank { "?" } ?: ""
    }.getOrNull()

    suspend fun torvia(): TorviaAdminInfo? {
        val plugins = runCatching { JSONArray(get("/Plugins")).objects() }.getOrNull() ?: return null
        val p = plugins.firstOrNull { sameId(it.s("Id"), torviaId) || it.s("Name").equals("Torvia", true) } ?: return null
        val installed = p.s("Version").ifBlank { null }

        // Newest version offered by the plugin repositories
        var latest: String? = null
        var repo: String? = null
        var pkgName = p.s("Name").ifBlank { "Torvia" }
        runCatching {
            val pkg = JSONObject(get("/Packages/${enc(pkgName)}?assemblyGuid=$torviaId"))
            pkg.optString("name").takeIf { it.isNotBlank() }?.let { pkgName = it }
            pkg.optJSONArray("versions").objects().maxWithOrNull { a, b -> compareVersions(a.s("version"), b.s("version")) }?.let {
                latest = it.s("version").ifBlank { null }
                repo = it.s("repositoryUrl").ifBlank { null }
            }
        }

        val last = runCatching {
            JSONObject(get("/PhoenicxTorBox/Status")).optJSONObject("last")?.let { l ->
                // The server may name these "message" or "Message"
                fun k(n: String) = l.s(n).ifBlank { l.s(n.replaceFirstChar { it.uppercase() }) }
                fun n(x: String) = if (l.has(x)) l.optInt(x) else l.optInt(x.replaceFirstChar { it.uppercase() })
                val has = l.has("movies") || l.has("Movies")
                listOfNotNull(
                    k("message").ifBlank { null },
                    if (has) "${n("movies")} movies · ${n("shows")} series" else null,
                    k("finishedUtc").ifBlank { null }?.let { "finished ${ago(it)}" },
                ).joinToString(" · ")
            }
        }.getOrNull()

        val push = runCatching { JSONObject(get("/TorviaPush/Admin/Status")) }.getOrNull()
        return TorviaAdminInfo(
            installedVersion = installed,
            latestVersion = latest,
            updateFrom = repo,
            packageName = pkgName,
            lastSync = last,
            pushEnabled = push?.optBoolean("enabled") == true,
            pushReady = push?.optBoolean("ready") == true,
            pushDevices = push?.optInt("devices") ?: 0,
        )
    }

    /** Installs the newest Torvia; the server needs a restart afterwards */
    suspend fun updateTorvia(version: String, repositoryUrl: String?, packageName: String = "Torvia") {
        val q = StringBuilder("/Packages/Installed/${enc(packageName)}?assemblyGuid=$torviaId&version=${enc(version)}")
        if (!repositoryUrl.isNullOrBlank()) q.append("&repositoryUrl=${enc(repositoryUrl)}")
        send("POST", q.toString())
    }

    suspend fun syncTorvia() { send("POST", "/PhoenicxTorBox/Sync") }

    /** Sends the owner's message (everyone when userIds is empty). Returns what the server says happened. */
    suspend fun sendMessage(title: String, message: String, userIds: List<String>): String {
        val body = JSONObject().put("title", title.trim()).put("message", message.trim())
        if (userIds.isNotEmpty()) body.put("userIds", JSONArray(userIds))
        val (code, text) = api.raw("POST", "/TorviaPush/Admin/Send", body, once = true)
        val o = runCatching { JSONObject(text) }.getOrNull()
        if (code !in 200..299) throw AdminException(o?.optString("message")?.takeIf { it.isNotBlank() } ?: "Couldn't send it (error $code).")
        return if (o?.optBoolean("pushed") == true)
            "Sent to ${o.optInt("ok")} phone(s)" + (o.optInt("failed").takeIf { it > 0 }?.let { ", $it failed" } ?: "") + ". TVs show it when PHOENIXA is open."
        else "Saved. TVs show it when PHOENIXA is open (phone notifications aren't set up in Torvia)."
    }

    companion object {
        fun compareVersions(a: String, b: String): Int {
            val x = a.split('.').map { it.toIntOrNull() ?: 0 }
            val y = b.split('.').map { it.toIntOrNull() ?: 0 }
            for (i in 0 until maxOf(x.size, y.size)) {
                val c = (x.getOrElse(i) { 0 }).compareTo(y.getOrElse(i) { 0 })
                if (c != 0) return c
            }
            return 0
        }

        /** "5 min ago" from a server time (UTC, ISO 8601) */
        fun ago(iso: String): String {
            val t = parseUtc(iso) ?: return ""
            val s = (System.currentTimeMillis() - t) / 1000
            return when {
                s < 60 -> "just now"
                s < 3600 -> "${s / 60} min ago"
                s < 86_400 -> "${s / 3600} h ago"
                s < 86_400 * 30 -> "${s / 86_400} days ago".replace("1 days", "1 day")
                else -> java.text.SimpleDateFormat("d MMM yyyy", java.util.Locale.getDefault()).format(java.util.Date(t))
            }
        }

        /** The exact time in this phone's time zone: "Today, 10:42 AM", "Yesterday, 9:05 PM", "8 Dec, 7:30 PM" */
        fun exact(iso: String): String {
            val t = parseUtc(iso) ?: return ""
            val loc = java.util.Locale.getDefault()
            val time = java.text.SimpleDateFormat("h:mm a", loc).format(java.util.Date(t))
            fun dayStart(ms: Long) = java.util.Calendar.getInstance().apply {
                timeInMillis = ms; set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0)
                set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
            }.timeInMillis
            val today = dayStart(System.currentTimeMillis())
            val day = dayStart(t)
            val thisYear = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)
            val year = java.util.Calendar.getInstance().apply { timeInMillis = t }.get(java.util.Calendar.YEAR)
            return when {
                day == today -> "Today, $time"
                today - day in 1L..(26 * 3_600_000L) -> "Yesterday, $time"
                year == thisYear -> java.text.SimpleDateFormat("d MMM", loc).format(java.util.Date(t)) + ", $time"
                else -> java.text.SimpleDateFormat("d MMM yyyy", loc).format(java.util.Date(t)) + ", $time"
            }
        }

        fun parseUtc(iso: String): Long? = runCatching {
            val base = iso.substringBefore('.').substringBefore('Z').substringBefore('+').take(19)
            val f = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", java.util.Locale.US)
            f.timeZone = java.util.TimeZone.getTimeZone("UTC")
            f.parse(base)?.time
        }.getOrNull()
    }
}
