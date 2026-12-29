package org.phoenicx.nova.data

import org.phoenicx.nova.i18n.tr

import org.json.JSONArray
import org.json.JSONObject

/*
 * The full Jellyfin admin side, for the Dashboard: server info and settings, users and their rights,
 * libraries and their folders, playback and transcoding, scheduled tasks, plugins and catalogue,
 * repositories, networking, API keys, logs, backups and the people watching right now.
 * Settings are always read whole, changed, and sent back whole (nothing else on the server is touched).
 */

data class ServerInfo(
    val name: String, val version: String, val os: String, val id: String,
    val pendingRestart: Boolean, val canRestart: Boolean, val localAddress: String,
    val programData: String, val cachePath: String, val logPath: String,
)

data class AdminUser(
    val id: String, val name: String, val imageTag: String?, val lastActive: String,
    val isAdmin: Boolean, val isDisabled: Boolean, val hasPassword: Boolean, val raw: JSONObject,
) { val policy: JSONObject get() = raw.optJSONObject("Policy") ?: JSONObject() }

data class VirtualFolder(val name: String, val itemId: String, val type: String?, val paths: List<String>, val refreshing: Boolean, val progress: Double, val options: JSONObject = JSONObject())

data class ServerLanguage(val name: String, val two: String, val three: String)

data class SchedTask(
    val id: String, val name: String, val category: String, val description: String, val state: String,
    val progress: Double, val lastStatus: String?, val lastEnd: String?,
)

data class InstalledPlugin(val id: String, val name: String, val version: String, val status: String, val description: String, val canUninstall: Boolean)

data class CatalogPackage(val name: String, val guid: String, val description: String, val category: String, val latest: String?, val repoUrl: String?)

data class PluginRepo(val name: String, val url: String, val enabled: Boolean)

data class ApiKey(val token: String, val app: String, val created: String)

data class LogFile(val name: String, val size: Long, val modified: String)

data class LiveSession(val id: String, val user: String, val device: String, val client: String, val playing: String?, val lastActive: String, val supportsMessages: Boolean)

data class DirEntry(val name: String, val path: String)

class ServerAdmin(private val api: JellyfinApi) {

    private fun JSONObject.s(k: String) = if (isNull(k)) "" else optString(k, "")
    private fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
    private fun JSONArray?.strings(): List<String> = if (this == null) emptyList() else (0 until length()).mapNotNull { optString(it).takeIf { s -> s.isNotBlank() } }
    private fun enc(s: String) = java.net.URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    private fun fail(code: Int, body: String): Nothing {
        val msg = runCatching { JSONObject(body).let { it.optString("message").ifBlank { it.optString("title") } } }.getOrNull()
            ?: body.trim().trim('"').takeIf { it.isNotBlank() && it.length < 200 && !it.startsWith("<") }
        throw AdminException(
            msg?.takeIf { it.isNotBlank() } ?: when (code) {
                401, 403 -> tr("Only server admins can do this.")
                404 -> tr("Your server doesn't have this (it may be an older Jellyfin).")
                else -> tr("The server answered with error {0}.", code)
            }
        )
    }

    suspend fun get(path: String): String {
        val (code, body) = api.raw("GET", path)
        if (code !in 200..299) fail(code, body)
        return body
    }

    suspend fun send(method: String, path: String, body: Any? = null): String {
        val (code, text) = when (body) {
            is JSONObject -> api.raw(method, path, body, once = true)
            is JSONArray -> api.rawArray(method, path, body)
            else -> api.raw(method, path, null, once = true)
        }
        if (code !in 200..299) fail(code, text)
        return text
    }

    // ---------------------------------------------------------------- server

    suspend fun info(): ServerInfo {
        val o = JSONObject(get("/System/Info"))
        return ServerInfo(
            name = o.s("ServerName"), version = o.s("Version"),
            os = o.s("OperatingSystemDisplayName").ifBlank { o.s("OperatingSystem") },
            id = o.s("Id"), pendingRestart = o.optBoolean("HasPendingRestart"), canRestart = o.optBoolean("CanSelfRestart", true),
            localAddress = o.s("LocalAddress"), programData = o.s("ProgramDataPath"), cachePath = o.s("CachePath"), logPath = o.s("LogPath"),
        )
    }

    /** A settings page of the server: "" = main settings, or "encoding", "network", "branding" … */
    suspend fun config(name: String = ""): JSONObject =
        JSONObject(get(if (name.isEmpty()) "/System/Configuration" else "/System/Configuration/$name"))

    suspend fun saveConfig(name: String, o: JSONObject) {
        send("POST", if (name.isEmpty()) "/System/Configuration" else "/System/Configuration/$name", o)
    }

    // ---------------------------------------------------------------- sessions

    suspend fun sessions(): List<LiveSession> =
        JSONArray(get("/Sessions?activeWithinSeconds=960")).objects().map { s ->
            val item = s.optJSONObject("NowPlayingItem")
            LiveSession(
                id = s.s("Id"), user = s.s("UserName"), device = s.s("DeviceName"), client = s.s("Client"),
                playing = item?.let { i -> listOf(i.s("SeriesName"), i.s("Name")).filter { it.isNotBlank() }.joinToString(" · ") },
                lastActive = s.s("LastActivityDate"), supportsMessages = s.optBoolean("SupportsRemoteControl") || s.optJSONArray("SupportedCommands")?.toString()?.contains("DisplayMessage") == true,
            )
        }

    suspend fun messageSession(id: String, header: String, text: String) {
        send("POST", "/Sessions/${enc(id)}/Message", JSONObject().put("Header", header).put("Text", text).put("TimeoutMs", 15000))
    }

    suspend fun stopSession(id: String) { send("POST", "/Sessions/${enc(id)}/Playing/Stop") }

    // ---------------------------------------------------------------- users

    suspend fun users(): List<AdminUser> =
        JSONArray(get("/Users")).objects().map { u ->
            val p = u.optJSONObject("Policy") ?: JSONObject()
            AdminUser(
                id = u.s("Id"), name = u.s("Name"), imageTag = u.s("PrimaryImageTag").ifBlank { null },
                lastActive = u.s("LastActivityDate"), isAdmin = p.optBoolean("IsAdministrator"),
                isDisabled = p.optBoolean("IsDisabled"), hasPassword = u.optBoolean("HasPassword"), raw = u,
            )
        }.sortedWith(compareBy({ !it.isAdmin }, { it.name.lowercase() }))

    suspend fun createUser(name: String, password: String): String {
        val o = JSONObject(send("POST", "/Users/New", JSONObject().put("Name", name.trim()).put("Password", password)))
        return o.s("Id")
    }

    suspend fun deleteUser(id: String) { send("DELETE", "/Users/${enc(id)}") }

    suspend fun savePolicy(id: String, policy: JSONObject) { send("POST", "/Users/${enc(id)}/Policy", policy) }

    suspend fun renameUser(u: AdminUser, name: String) {
        val o = JSONObject(u.raw.toString()).put("Name", name.trim())
        sendUser("/Users?userId=${enc(u.id)}", "/Users/${enc(u.id)}", o)
    }

    /** A change to a user, at the address since Jellyfin 10.9 or else the one before */
    private suspend fun sendUser(path: String, oldPath: String, body: JSONObject) {
        send("POST", if (api.findOutIfOld()) oldPath else path, body)
    }

    /**
     * New password ("" = no password; not possible for an admin). For your own account Jellyfin
     * wants the current one too, for other people's it doesn't.
     */
    suspend fun setPassword(id: String, password: String, current: String = "") = sendUser(
        "/Users/Password?userId=${enc(id)}", "/Users/${enc(id)}/Password",
        if (password.isEmpty()) JSONObject().put("ResetPassword", true)
        else JSONObject().put("CurrentPw", current).put("NewPw", password).put("ResetPassword", false),
    )

    /** Sets someone's profile picture (PNG). Jellyfin takes it as base64 text. */
    suspend fun setUserPicture(id: String, png: ByteArray) {
        val b64 = java.util.Base64.getEncoder().encode(png)
        var (code, text) = api.rawBytes("POST", "/UserImage?userId=${enc(id)}", "image/png", b64)
        // Jellyfin 10.8 and older has it at the old address
        if (code == 404 || code == 405) api.rawBytes("POST", "/Users/${enc(id)}/Images/Primary", "image/png", b64).let { code = it.first; text = it.second }
        if (code !in 200..299) fail(code, text)
    }

    suspend fun removeUserPicture(id: String) {
        var (code, text) = api.raw("DELETE", "/UserImage?userId=${enc(id)}", once = true)
        if (code == 404 || code == 405) api.raw("DELETE", "/Users/${enc(id)}/Images/Primary", once = true).let { code = it.first; text = it.second }
        if (code !in 200..299) fail(code, text)
    }

    // ---------------------------------------------------------------- libraries

    suspend fun libraries(): List<VirtualFolder> =
        JSONArray(get("/Library/VirtualFolders")).objects().map { v ->
            VirtualFolder(
                name = v.s("Name"), itemId = v.s("ItemId"), type = v.s("CollectionType").ifBlank { null },
                paths = v.optJSONArray("Locations").strings(),
                refreshing = v.s("RefreshStatus").equals("Active", true), progress = v.optDouble("RefreshProgress", 0.0).let { if (it.isNaN()) 0.0 else it },
                options = v.optJSONObject("LibraryOptions") ?: JSONObject(),
            )
        }.sortedBy { it.name.lowercase() }

    /** Adds a library with all its settings ([type] "" = mixed movies and shows) */
    suspend fun addLibrary(name: String, type: String, paths: List<String>, options: JSONObject) {
        val q = "/Library/VirtualFolders?name=${enc(name.trim())}&refreshLibrary=true" + (if (type.isBlank()) "" else "&collectionType=${enc(type)}")
        val o = JSONObject(options.toString()).put("PathInfos", JSONArray(paths.map { JSONObject().put("Path", it) }))
        send("POST", q, JSONObject().put("LibraryOptions", o))
    }

    /** What the server offers for this kind of library: downloaders, readers, savers, picture kinds */
    suspend fun libraryChoices(type: String, isNew: Boolean): JSONObject =
        JSONObject(get("/Libraries/AvailableOptions?isNewLibrary=$isNew" + (if (type.isBlank()) "" else "&libraryContentType=${enc(type)}")))

    /** Saves a library's settings. Its folders are taken from the server as they are right now. */
    suspend fun saveLibraryOptions(itemId: String, options: JSONObject) {
        val now = libraries().firstOrNull { it.itemId == itemId } ?: throw AdminException(tr("This library isn't on the server any more."))
        val o = JSONObject(options.toString()).put("PathInfos", now.options.optJSONArray("PathInfos") ?: JSONArray(now.paths.map { JSONObject().put("Path", it) }))
        send("POST", "/Library/VirtualFolders/LibraryOptions", JSONObject().put("Id", itemId).put("LibraryOptions", o))
    }

    suspend fun languages(): List<ServerLanguage> =
        JSONArray(get("/Localization/Cultures")).objects().map {
            ServerLanguage(it.s("DisplayName"), it.s("TwoLetterISOLanguageName"), it.s("ThreeLetterISOLanguageName").lowercase())
        }

    /** Country code to name */
    suspend fun countries(): List<Pair<String, String>> =
        JSONArray(get("/Localization/Countries")).objects().map { it.s("TwoLetterISORegionName") to it.s("DisplayName") }.distinctBy { it.first }

    suspend fun removeLibrary(name: String) { send("DELETE", "/Library/VirtualFolders?name=${enc(name)}&refreshLibrary=true") }

    suspend fun renameLibrary(name: String, newName: String) {
        send("POST", "/Library/VirtualFolders/Name?name=${enc(name)}&newName=${enc(newName.trim())}&refreshLibrary=true")
    }

    suspend fun addLibraryPath(name: String, path: String) {
        send("POST", "/Library/VirtualFolders/Paths?refreshLibrary=true",
            JSONObject().put("Name", name).put("PathInfo", JSONObject().put("Path", path)))
    }

    suspend fun removeLibraryPath(name: String, path: String) {
        send("DELETE", "/Library/VirtualFolders/Paths?name=${enc(name)}&path=${enc(path)}&refreshLibrary=true")
    }

    /** Scan one library (new and changed files) */
    suspend fun scanLibrary(itemId: String, fullMetadata: Boolean = false) {
        val mode = if (fullMetadata) "FullRefresh" else "Default"
        send("POST", "/Items/${enc(itemId)}/Refresh?Recursive=true&MetadataRefreshMode=$mode&ImageRefreshMode=$mode" +
            "&ReplaceAllMetadata=$fullMetadata&ReplaceAllImages=$fullMetadata")
    }

    /** Looks again for what titles don't have yet; what they have stays (Jellyfin's "Search for missing metadata") */
    suspend fun findMissing(itemId: String) {
        send("POST", "/Items/${enc(itemId)}/Refresh?Recursive=true&MetadataRefreshMode=FullRefresh&ImageRefreshMode=FullRefresh&ReplaceAllMetadata=false&ReplaceAllImages=false")
    }

    suspend fun scanAll() { send("POST", "/Library/Refresh") }

    /** Folders on the server's disk, to pick a library folder */
    suspend fun browse(path: String?): List<DirEntry> =
        if (path.isNullOrBlank()) JSONArray(get("/Environment/Drives")).objects().map { DirEntry(it.s("Name").ifBlank { it.s("Path") }, it.s("Path")) }
        else JSONArray(get("/Environment/DirectoryContents?path=${enc(path)}&includeFiles=false&includeDirectories=true"))
            .objects().map { DirEntry(it.s("Name"), it.s("Path")) }.sortedBy { it.name.lowercase() }

    suspend fun parentPath(path: String): String? = runCatching {
        get("/Environment/ParentPath?path=${enc(path)}").trim().trim('"').ifBlank { null }
    }.getOrNull()

    // ---------------------------------------------------------------- tasks

    suspend fun tasks(): List<SchedTask> =
        JSONArray(get("/ScheduledTasks?isHidden=false")).objects().map { t ->
            val last = t.optJSONObject("LastExecutionResult")
            SchedTask(
                id = t.s("Id"), name = t.s("Name"), category = t.s("Category").ifBlank { tr("Other") }, description = t.s("Description"),
                state = t.s("State"), progress = t.optDouble("CurrentProgressPercentage", 0.0).let { if (it.isNaN()) 0.0 else it },
                lastStatus = last?.s("Status")?.ifBlank { null }, lastEnd = last?.s("EndTimeUtc")?.ifBlank { null },
            )
        }

    suspend fun runTask(id: String) { send("POST", "/ScheduledTasks/Running/${enc(id)}") }
    suspend fun stopTask(id: String) { send("DELETE", "/ScheduledTasks/Running/${enc(id)}") }

    // ---------------------------------------------------------------- plugins

    suspend fun plugins(): List<InstalledPlugin> =
        JSONArray(get("/Plugins")).objects().map {
            InstalledPlugin(it.s("Id"), it.s("Name"), it.s("Version"), it.s("Status"), it.s("Description"), it.optBoolean("CanUninstall", true))
        }.sortedBy { it.name.lowercase() }

    suspend fun setPluginEnabled(p: InstalledPlugin, on: Boolean) { send("POST", "/Plugins/${enc(p.id)}/${enc(p.version)}/${if (on) "Enable" else "Disable"}") }
    suspend fun uninstallPlugin(p: InstalledPlugin) { send("DELETE", "/Plugins/${enc(p.id)}/${enc(p.version)}") }

    suspend fun catalog(): List<CatalogPackage> =
        JSONArray(get("/Packages")).objects().map { p ->
            val newest = p.optJSONArray("versions").objects().maxWithOrNull { a, b -> AdminApi.compareVersions(a.s("version"), b.s("version")) }
            CatalogPackage(
                name = p.s("name"), guid = p.s("guid"), description = p.s("description").ifBlank { p.s("overview") },
                category = p.s("category").ifBlank { tr("Other") }, latest = newest?.s("version")?.ifBlank { null }, repoUrl = newest?.s("repositoryUrl")?.ifBlank { null },
            )
        }.sortedBy { it.name.lowercase() }

    suspend fun install(p: CatalogPackage) {
        val q = StringBuilder("/Packages/Installed/${enc(p.name)}?assemblyGuid=${enc(p.guid)}")
        p.latest?.let { q.append("&version=${enc(it)}") }
        p.repoUrl?.let { q.append("&repositoryUrl=${enc(it)}") }
        send("POST", q.toString())
    }

    suspend fun repositories(): List<PluginRepo> =
        JSONArray(get("/Repositories")).objects().map { PluginRepo(it.s("Name"), it.s("Url"), it.optBoolean("Enabled", true)) }

    suspend fun saveRepositories(list: List<PluginRepo>) {
        val a = JSONArray()
        list.forEach { a.put(JSONObject().put("Name", it.name).put("Url", it.url).put("Enabled", it.enabled)) }
        send("POST", "/Repositories", a)
    }

    // ---------------------------------------------------------------- API keys

    suspend fun apiKeys(): List<ApiKey> =
        JSONObject(get("/Auth/Keys")).optJSONArray("Items").objects().map { ApiKey(it.s("AccessToken"), it.s("AppName"), it.s("DateCreated")) }

    suspend fun createApiKey(app: String) { send("POST", "/Auth/Keys?app=${enc(app.trim())}") }
    suspend fun revokeApiKey(token: String) { send("DELETE", "/Auth/Keys/${enc(token)}") }

    // ---------------------------------------------------------------- logs

    suspend fun logs(): List<LogFile> =
        JSONArray(get("/System/Logs")).objects().map { LogFile(it.s("Name"), it.optLong("Size"), it.s("DateModified")) }
            .sortedByDescending { it.modified }

    /** The end of a log file (the newest lines) */
    suspend fun logTail(name: String, maxChars: Int = 60_000): String {
        val (code, t, cut) = api.tail("/System/Logs/Log?name=${enc(name)}", maxChars)
        if (code !in 200..299) fail(code, t)
        return if (cut) "…\n$t" else t
    }

    // ---------------------------------------------------------------- backups (Jellyfin 10.11+)

    suspend fun backups(): List<Pair<String, String>>? = runCatching {
        JSONArray(get("/Backup")).objects().map { it.s("Path") to it.s("DateCreated") }.sortedByDescending { it.second }
    }.getOrNull()

    suspend fun createBackup() {
        send("POST", "/Backup/Create", JSONObject().put("Metadata", false).put("Trickplay", false).put("Subtitles", true).put("Database", true))
    }
}
