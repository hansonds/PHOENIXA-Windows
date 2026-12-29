package org.phoenicx.nova.data

import org.phoenicx.nova.i18n.tr
import org.phoenicx.nova.platform.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

class ApiException(message: String, val code: Int = 0) : IOException(message)

data class Library(val id: String, val name: String, val collectionType: String?, val primaryTag: String?)

data class PlaybackSource(
    val url: String,
    val mediaSourceId: String,
    val playSessionId: String?,
    val isTranscoding: Boolean,
    val externalSubs: List<ExternalSub>,
    /** Jellyfin indexes of audio tracks inside the file, in file order */
    val embeddedAudio: List<Int> = emptyList(),
    /** Jellyfin indexes of subtitle tracks inside the file, in file order */
    val embeddedSubs: List<Int> = emptyList(),
    /** All streams of the chosen version, with language/codec info */
    val streams: List<MediaStreamInfo> = emptyList(),
    val defaultAudioIndex: Int? = null,
    val defaultSubtitleIndex: Int? = null,
)

data class ExternalSub(val url: String, val language: String?, val title: String, val mime: String, val index: Int = -1)

class JellyfinApi(private val prefs: Prefs) {

    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private val json = "application/json".toMediaType()

    val server: String get() = prefs.server.trimEnd('/')
    val userId: String get() = prefs.userId ?: ""
    val token: String get() = prefs.token ?: ""
    val isLoggedIn: Boolean get() = !prefs.token.isNullOrEmpty() && !prefs.userId.isNullOrEmpty()

    fun authHeader(tok: String? = prefs.token): String {
        val base = "MediaBrowser Client=\"PHOENIXA\", Device=\"$deviceName\", DeviceId=\"${prefs.deviceId}\", Version=\"$clientVersion\""
        return if (tok.isNullOrEmpty()) base else "$base, Token=\"$tok\""
    }

    // ---------- Servers before Jellyfin 10.9 ----------
    // PHOENIXA uses the addresses Jellyfin has had since 10.9 (the ones before that disappear in newer
    // versions). For an older server they're turned back into what it knows.

    /** Known to be older than 10.9 (remembered, so pictures are right from the first moment) */
    private fun isOld(base: String) = prefs.oldServer == base.trimEnd('/')
    @Volatile private var newServer: String? = null

    /** Asks the server once which version it is */
    suspend fun findOutIfOld(): Boolean {
        val base = server
        if (isOld(base)) return true
        if (newServer == base) return false
        val v = JSONObject(request("GET", "/System/Info/Public")).optString("Version").split('.').map { it.toIntOrNull() ?: 0 }
        val old = v.size >= 2 && (v[0] < 10 || (v[0] == 10 && v[1] < 9))
        if (old) prefs.oldServer = base else newServer = base
        return old
    }

    /** The address an old server has for the same thing (null: it's the same) */
    private fun oldPath(path: String): String? {
        val route = path.substringBefore('?')
        val params = path.substringAfter('?', "").split('&').filter { it.isNotEmpty() }
        val u = params.firstOrNull { it.startsWith("userId=") }?.substringAfter('=') ?: return null
        val id = route.substringAfterLast('/')
        val r = when {
            route == "/UserViews" -> "/Users/$u/Views"
            route == "/UserItems/Resume" -> "/Users/$u/Items/Resume"
            route.startsWith("/UserItems/") -> "/Users/$u/Items/" + route.removePrefix("/UserItems/")
            route.startsWith("/UserFavoriteItems/") -> "/Users/$u/FavoriteItems/$id"
            route.startsWith("/UserPlayedItems/") -> "/Users/$u/PlayedItems/$id"
            route == "/Items" || (route.startsWith("/Items/") && (route.count { it == '/' } == 2 || id == "LocalTrailers" || id == "SpecialFeatures")) -> "/Users/$u$route"
            else -> return null
        }
        val rest = params.filterNot { it.startsWith("userId=") }
        return if (rest.isEmpty()) r else r + "?" + rest.joinToString("&")
    }

    private suspend fun call(
        method: String,
        path: String,
        body: JSONObject? = null,
        baseOverride: String? = null,
        tokenOverride: String? = prefs.token,
    ): String {
        val old = if (baseOverride == null) oldPath(path) else null
        if (old != null && isOld(server)) try {
            return request(method, old, body, null, tokenOverride)
        } catch (e: ApiException) {
            if (e.code != 404 && e.code != 405) throw e
            // Perhaps the server was updated since: the new address is tried below
            prefs.oldServer = null
        }
        return try {
            request(method, path, body, baseOverride, tokenOverride)
        } catch (e: ApiException) {
            if (old == null || e.code !in listOf(400, 404, 405) || !runCatching { findOutIfOld() }.getOrDefault(false)) throw e
            request(method, old, body, null, tokenOverride)
        }
    }

    private suspend fun request(
        method: String,
        path: String,
        body: JSONObject? = null,
        baseOverride: String? = null,
        tokenOverride: String? = prefs.token,
    ): String = withContext(Dispatchers.IO) {
        val url = (baseOverride ?: server) + path
        val rb = when {
            body != null -> body.toString().toRequestBody(json)
            method == "POST" || method == "DELETE" -> "".toRequestBody(json)
            else -> null
        }
        val req = Request.Builder()
            .url(url)
            .header("Authorization", authHeader(tokenOverride))
            .header("X-Emby-Authorization", authHeader(tokenOverride))
            .header("Accept", "application/json")
            .method(method, if (method == "GET") null else rb)
            .build()
        http.newCall(req).execute().use { resp ->
            val text = resp.body?.string() ?: ""
            if (!resp.isSuccessful) {
                val msg = when (resp.code) {
                    401 -> if (tokenOverride.isNullOrEmpty()) tr("Wrong username or password")
                        else tr("This sign-in is no longer valid. Sign out and sign in again.")
                    404 -> tr("Not found")
                    502, 503, 504 -> tr("The server is temporarily unavailable ({0}). Please try again later.", resp.code)
                    else -> tr("Server error {0}", resp.code)
                }
                throw ApiException(msg, resp.code)
            }
            text
        }
    }

    /** The last part of a (possibly huge) text file, without holding all of it in memory */
    suspend fun tail(path: String, maxBytes: Int): Triple<Int, String, Boolean> = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(server + path).header("Authorization", authHeader()).header("X-Emby-Authorization", authHeader()).build()
        slowHttp.newCall(req).execute().use { resp ->
            val ring = ByteArray(maxBytes)
            var total = 0L
            resp.body?.byteStream()?.let { input ->
                val buf = ByteArray(32 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    for (i in 0 until n) ring[((total + i) % maxBytes).toInt()] = buf[i]
                    total += n
                }
            }
            val text = if (total <= maxBytes) String(ring, 0, total.toInt(), Charsets.UTF_8) else {
                val at = (total % maxBytes).toInt()
                String(ring.copyOfRange(at, maxBytes) + ring.copyOfRange(0, at), Charsets.UTF_8).substringAfter('\n')
            }
            Triple(resp.code, text, total > maxBytes)
        }
    }

    /** Raw call for plugin APIs: returns the HTTP status and body instead of throwing on errors */
    suspend fun raw(method: String, path: String, body: JSONObject? = null, once: Boolean = false): Pair<Int, String> = withContext(Dispatchers.IO) {
        val rb = when {
            body != null -> body.toString().toRequestBody(json)
            method == "POST" || method == "DELETE" -> "".toRequestBody(json)
            else -> null
        }
        val req = Request.Builder()
            .url(server + path)
            .header("Authorization", authHeader())
            .header("X-Emby-Authorization", authHeader())
            .header("Accept", "application/json")
            .method(method, if (method == "GET") null else rb)
            .build()
        (if (once) onceHttp else slowHttp).newCall(req).execute().use { resp -> resp.code to (resp.body?.string() ?: "") }
    }

    /** Like [raw], with a JSON list as the body (plugin repositories) */
    suspend fun rawArray(method: String, path: String, body: JSONArray): Pair<Int, String> = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url(server + path)
            .header("Authorization", authHeader())
            .header("X-Emby-Authorization", authHeader())
            .header("Accept", "application/json")
            .method(method, body.toString().toRequestBody(json))
            .build()
        onceHttp.newCall(req).execute().use { resp -> resp.code to (resp.body?.string() ?: "") }
    }

    /** Sends a body that isn't JSON (a profile picture) */
    suspend fun rawBytes(method: String, path: String, contentType: String, body: ByteArray): Pair<Int, String> = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url(server + path)
            .header("Authorization", authHeader())
            .header("X-Emby-Authorization", authHeader())
            .method(method, body.toRequestBody(contentType.toMediaType()))
            .build()
        onceHttp.newCall(req).execute().use { resp -> resp.code to (resp.body?.string() ?: "") }
    }

    /**
     * For calls that must reach the server exactly once (Torvia "Add"): long waits allowed,
     * and OkHttp never sends the request a second time by itself.
     */
    private val onceHttp by lazy {
        http.newBuilder()
            .retryOnConnectionFailure(false)
            .readTimeout(90, java.util.concurrent.TimeUnit.SECONDS)
            .writeTimeout(60, java.util.concurrent.TimeUnit.SECONDS)
            .callTimeout(120, java.util.concurrent.TimeUnit.SECONDS)
            .build()
    }

    /** Plugin calls can take up to ~25 s (adding waits for TorBox) */
    private val slowHttp by lazy {
        http.newBuilder().readTimeout(60, java.util.concurrent.TimeUnit.SECONDS).callTimeout(75, java.util.concurrent.TimeUnit.SECONDS).build()
    }

    private suspend fun getObj(path: String) = JSONObject(call("GET", path))
    private suspend fun getItems(path: String): List<Item> {
        val txt = call("GET", path).trim()
        val list = if (txt.startsWith("[")) JSONArray(txt).items() else JSONObject(txt).optJSONArray("Items").items()
        return list.distinctBy { it.id } // a title sent twice would crash the row that shows it
    }

    private fun JSONArray?.items(): List<Item> =
        if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it)?.let(Item::parse) }

    private fun enc(s: String) = Uri.encode(s)

    // ---------- Auth ----------

    fun normalizeServer(input: String): String {
        var s = input.trim().trimEnd('/')
        if (!s.startsWith("http://") && !s.startsWith("https://")) s = "https://$s"
        return s
    }

    suspend fun ping(base: String): String {
        val o = JSONObject(call("GET", "/System/Info/Public", baseOverride = base, tokenOverride = null))
        return o.optString("ServerName", "Jellyfin")
    }

    suspend fun login(base: String, user: String, pass: String) {
        val body = JSONObject().put("Username", user).put("Pw", pass)
        val o = JSONObject(call("POST", "/Users/AuthenticateByName", body, base, null))
        saveAuth(base, o)
    }

    private fun saveAuth(base: String, o: JSONObject) {
        prefs.server = base
        prefs.token = o.optString("AccessToken")
        val u = o.optJSONObject("User")
        prefs.userId = u?.optString("Id")
        prefs.userName = u?.optString("Name")
        prefs.userImageTag = u?.optString("PrimaryImageTag")?.takeIf { it.isNotBlank() && it != "null" }
        prefs.saveCurrentAsProfile()
    }

    /** Where a user's own picture is */
    fun userImageUrl(base: String, id: String, tag: String): String =
        if (isOld(base)) "$base/Users/$id/Images/Primary?tag=$tag" else "$base/UserImage?userId=$id&tag=$tag"

    /** A person's profile picture (null when they have none) */
    fun userImage(p: Profile): String? =
        p.imageTag?.let { userImageUrl(p.server.trimEnd('/'), p.userId, it) }

    /** Returns (secret, code) */
    suspend fun quickConnectInitiate(base: String): Pair<String, String> {
        val o = JSONObject(call("POST", "/QuickConnect/Initiate", null, base, null))
        return o.optString("Secret") to o.optString("Code")
    }

    suspend fun quickConnectCheck(base: String, secret: String): Boolean {
        val o = JSONObject(call("GET", "/QuickConnect/Connect?Secret=${enc(secret)}", null, base, null))
        return o.optBoolean("Authenticated")
    }

    suspend fun quickConnectFinish(base: String, secret: String) {
        val o = JSONObject(call("POST", "/Users/AuthenticateWithQuickConnect", JSONObject().put("Secret", secret), base, null))
        saveAuth(base, o)
    }

    /** Ends this device's session on the server, so the saved sign-in token stops working. */
    suspend fun logout(tok: String?) {
        if (tok.isNullOrEmpty()) return
        runCatching { call("POST", "/Sessions/Logout", tokenOverride = tok) }
    }

    // ---------- Images ----------

    fun image(itemId: String?, type: String, tag: String?, maxWidth: Int): String? {
        if (itemId == null) return null
        val t = if (tag != null) "&tag=$tag" else ""
        return "$server/Items/$itemId/Images/$type?maxWidth=$maxWidth&quality=90$t"
    }

    fun poster(item: Item, w: Int = 400): String? = when {
        item.primaryTag != null && !item.isEpisode -> image(item.id, "Primary", item.primaryTag, w)
        item.isEpisode && item.seriesPrimaryTag != null -> image(item.seriesId, "Primary", item.seriesPrimaryTag, w)
        item.primaryTag != null -> image(item.id, "Primary", item.primaryTag, w)
        else -> null
    }

    fun backdrop(item: Item, w: Int = 1920): String? = when {
        item.backdropTag != null -> image(item.backdropItemId ?: item.id, "Backdrop", item.backdropTag, w)
        else -> null
    }

    /** Landscape still: episode screenshot, else thumb, else backdrop */
    fun landscape(item: Item, w: Int = 640): String? = when {
        item.isEpisode && item.primaryTag != null -> image(item.id, "Primary", item.primaryTag, w)
        item.thumbTag != null -> image(item.thumbItemId ?: item.id, "Thumb", item.thumbTag, w)
        item.backdropTag != null -> backdrop(item, w)
        else -> poster(item, w)
    }

    fun logo(item: Item, w: Int = 800): String? = when {
        item.logoTag != null -> image(item.logoItemId ?: item.id, "Logo", item.logoTag, w)
        // Some lists leave out the series logo for episodes: ask for it anyway (falls back to text if there is none)
        item.isEpisode && item.seriesId != null -> image(item.seriesId, "Logo", null, w)
        else -> null
    }

    /** Try the photo even when the server didn't send a tag — many people still have one. */
    fun personImage(p: Person, w: Int = 240): String? = image(p.id, "Primary", p.imageTag, w)

    suspend fun person(id: String): Item = Item.parse(getObj("/Items/$id?userId=$userId"))

    /**
     * Person details with biography. Tries the item endpoint, then the /Persons endpoint, and once more
     * after a short wait (the server may fetch the biography on demand the first time).
     */
    suspend fun personWithBio(id: String, name: String): Item? {
        suspend fun byName(): Item? = runCatching {
            Item.parse(getObj("/Persons/${enc(name)}?userId=$userId"))
        }.getOrNull()
        var best: Item? = runCatching { person(id) }.getOrNull()
        if (best?.overview.isNullOrBlank()) byName()?.let { if (best == null || it.overview.isNotBlank()) best = it }
        if (best?.overview.isNullOrBlank()) {
            kotlinx.coroutines.delay(1500)
            val again = runCatching { person(id) }.getOrNull() ?: byName()
            if (again != null && (best == null || again.overview.isNotBlank())) best = again
        }
        return best
    }

    /** Movies and shows a person appears in */
    suspend fun filmography(personId: String): List<Item> = getItems(
        "/Items?userId=$userId&PersonIds=$personId&Recursive=true&IncludeItemTypes=Movie,Series" +
            "&SortBy=ProductionYear,PremiereDate,SortName&SortOrder=Descending&Fields=$fields$imgParams"
    )

    /** Goes up when your own picture changes, so every place that shows it loads the new one */
    private val ownPicture = androidx.compose.runtime.mutableIntStateOf(0)

    fun ownPictureChanged(tag: String?) {
        prefs.userImageTag = tag
        prefs.saveCurrentAsProfile()
        ownPicture.intValue++
    }

    fun userImage(): String {
        ownPicture.intValue
        return userImageUrl(server, userId, prefs.userImageTag ?: "none")
    }

    // ---------- Browse ----------

    private val fields = "Overview,Genres,PrimaryImageAspectRatio,ChildCount,MediaStreams"
    private val imgParams = "&EnableImageTypes=Primary,Backdrop,Logo,Thumb&ImageTypeLimit=1"

    // A small note in the person's own account: the region their phone found
    private val noteAt get() = "/DisplayPreferences/phoenixa?userId=$userId&client=PHOENIXA"

    suspend fun sharedRegion(): String? = getObj(noteAt).optJSONObject("CustomPrefs")?.optStringOrNull("region")

    suspend fun setSharedRegion(region: String) {
        val o = getObj(noteAt)
        val c = o.optJSONObject("CustomPrefs") ?: JSONObject().also { o.put("CustomPrefs", it) }
        if (c.optString("region") == region) return
        c.put("region", region)
        call("POST", noteAt, o)
    }

    suspend fun libraries(): List<Library> {
        val o = getObj("/UserViews?userId=$userId")
        val arr = o.optJSONArray("Items") ?: return emptyList()
        return (0 until arr.length()).mapNotNull {
            val x = arr.optJSONObject(it) ?: return@mapNotNull null
            Library(x.optString("Id"), x.optString("Name"), x.optStringOrNull("CollectionType"),
                x.optJSONObject("ImageTags")?.optStringOrNull("Primary"))
        }
    }

    suspend fun featured(limit: Int = 10): List<Item> = getItems(
        "/Items?userId=$userId&IncludeItemTypes=Movie,Series&Recursive=true&SortBy=Random&Limit=$limit" +
            "&ImageTypes=Backdrop&HasOverview=true&Fields=$fields$imgParams&IsPlayed=false"
    ).ifEmpty {
        getItems("/Items?userId=$userId&IncludeItemTypes=Movie,Series&Recursive=true&SortBy=Random&Limit=$limit" +
            "&ImageTypes=Backdrop&Fields=$fields$imgParams")
    }

    suspend fun resume(): List<Item> = getItems(
        "/UserItems/Resume?userId=$userId&Limit=20&MediaTypes=Video&Fields=$fields$imgParams"
    )

    suspend fun nextUp(): List<Item> = getItems(
        "/Shows/NextUp?UserId=$userId&Limit=20&Fields=$fields$imgParams&EnableResumable=false"
    )

    suspend fun nextUpForSeries(seriesId: String): Item? = getItems(
        "/Shows/NextUp?UserId=$userId&SeriesId=$seriesId&Limit=1&Fields=$fields$imgParams&EnableResumable=true"
    ).firstOrNull()

    suspend fun latest(parentId: String): List<Item> = getItems(
        "/Items/Latest?userId=$userId&ParentId=$parentId&Limit=24&Fields=$fields$imgParams"
    )

    /** Changes whenever a movie or episode is added or removed: how many there are, and the newest one */
    suspend fun libraryMark(): String {
        val o = getObj("/Items?userId=$userId&Recursive=true&IncludeItemTypes=Movie,Episode&SortBy=DateCreated,SortName" +
            "&SortOrder=Descending&Limit=1&EnableImages=false&EnableUserData=false")
        return "${o.optInt("TotalRecordCount")}/${o.optJSONArray("Items")?.optJSONObject(0)?.optString("Id").orEmpty()}"
    }

    suspend fun favorites(types: String = "Movie,Series", limit: Int = 40): List<Item> = getItems(
        "/Items?userId=$userId&Filters=IsFavorite&IncludeItemTypes=$types&Recursive=true&SortBy=SortName&Limit=$limit&Fields=$fields$imgParams"
    )

    /** Fresh copies of these titles (watched tick, progress, favourite), for updating lists in place */
    suspend fun itemsByIds(ids: List<String>): List<Item> = ids.distinct().chunked(60).flatMap { part ->
        getItems("/Items?userId=$userId&Ids=${part.joinToString(",")}&Fields=$fields$imgParams")
    }

    suspend fun item(id: String): Item = Item.parse(
        getObj("/Items/$id?userId=$userId")
    )

    /** A movie or show by its name (and year, when known) */
    suspend fun findTitle(name: String, year: Int?, series: Boolean): Item? {
        val hits = getItems("/Items?userId=$userId&Recursive=true&IncludeItemTypes=${if (series) "Series" else "Movie"}" +
            "&SearchTerm=${java.net.URLEncoder.encode(name, "UTF-8")}&Limit=30&Fields=$fields$imgParams")
            .filter { it.name.equals(name, ignoreCase = true) }
        return if (year == null) hits.firstOrNull() else hits.firstOrNull { it.year == year } ?: hits.singleOrNull()
    }

    /** Trailers, behind the scenes, deleted scenes… stored with the movie or show (not theme songs) */
    suspend fun extras(id: String): List<Item> {
        suspend fun get(kind: String): List<Item> =
            runCatching { getItems("/Items/$id/$kind?userId=$userId") }.getOrDefault(emptyList())
        val trailers = get("LocalTrailers").map { if (it.extraType == null) it.copy(extraType = "Trailer") else it }
        val features = get("SpecialFeatures").filter { it.extraType !in setOf("ThemeSong", "ThemeVideo") }
        return (trailers + features).distinctBy { it.id }
    }

    suspend fun seasons(seriesId: String): List<Item> = getItems(
        "/Shows/$seriesId/Seasons?UserId=$userId&Fields=$fields$imgParams"
    )

    suspend fun episodes(seriesId: String, seasonId: String? = null): List<Item> = getItems(
        "/Shows/$seriesId/Episodes?UserId=$userId&Fields=$fields$imgParams" + (seasonId?.let { "&SeasonId=$it" } ?: "")
    )

    /** Items inside a collection (BoxSet) or folder */
    suspend fun children(parentId: String): List<Item> = getItems(
        "/Items?userId=$userId&ParentId=$parentId&SortBy=ProductionYear,PremiereDate,SortName&SortOrder=Ascending&Fields=$fields$imgParams"
    )

    suspend fun similar(id: String): List<Item> = getItems(
        "/Items/$id/Similar?UserId=$userId&Limit=16&Fields=$fields$imgParams"
    )

    suspend fun libraryItems(lib: Library, sortBy: String, sortOrder: String, start: Int, limit: Int): Pair<List<Item>, Int> {
        val types = when (lib.collectionType) {
            "movies" -> "&IncludeItemTypes=Movie"
            "tvshows" -> "&IncludeItemTypes=Series"
            "boxsets" -> "&IncludeItemTypes=BoxSet"
            else -> ""
        }
        val o = getObj("/Items?userId=$userId&ParentId=${lib.id}&Recursive=true$types&SortBy=$sortBy&SortOrder=$sortOrder" +
            "&StartIndex=$start&Limit=$limit&Fields=$fields$imgParams")
        val arr = o.optJSONArray("Items")
        val list = if (arr == null) emptyList() else (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.let(Item::parse) }
        return list to o.optInt("TotalRecordCount", list.size)
    }

    suspend fun search(term: String): List<Item> = getItems(
        "/Items?userId=$userId&SearchTerm=${enc(term)}&Recursive=true&IncludeItemTypes=Movie,Series,Episode&Limit=60&Fields=$fields$imgParams"
    ).distinctBy { it.id } // (the same title twice would stop the page)

    suspend fun setFavorite(id: String, fav: Boolean) {
        call(if (fav) "POST" else "DELETE", "/UserFavoriteItems/$id?userId=$userId")
    }

    /** [byHand]: the user marked it, so a position remembered on this device no longer counts */
    suspend fun setPlayed(id: String, played: Boolean, byHand: Boolean = true) {
        if (byHand) WatchPosition.forget(id)
        call(if (played) "POST" else "DELETE", "/UserPlayedItems/$id?userId=$userId")
    }

    /** What the server saved about a title for this user */
    data class WatchState(val positionTicks: Long, val played: Boolean, val lastPlayedAt: Long)

    suspend fun watchState(id: String): WatchState {
        val u = getObj("/Items/$id?userId=$userId").optJSONObject("UserData") ?: JSONObject()
        val at = u.optStringOrNull("LastPlayedDate")?.let { d ->
            runCatching {
                java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", java.util.Locale.US)
                    .apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }.parse(d.take(19))?.time
            }.getOrNull()
        } ?: 0L
        return WatchState(u.optLong("PlaybackPositionTicks"), u.optBoolean("Played"), at)
    }

    /** Writes the resume position itself (Jellyfin's own rules can throw a reported position away) */
    suspend fun setPosition(id: String, ticks: Long, watchedAt: Long) {
        val date = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", java.util.Locale.US)
            .apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }.format(java.util.Date(watchedAt))
        val body = JSONObject().put("PlaybackPositionTicks", ticks).put("Played", false).put("LastPlayedDate", date)
        call("POST", "/UserItems/$id/UserData?userId=$userId", body)
    }

    // ---------- Playback ----------

    /** Whether the server lets this user have videos converted (when it can't be told: yes, so it's tried) */
    suspend fun mayConvert(): Boolean = runCatching {
        getObj("/Users/Me").optJSONObject("Policy")?.optBoolean("EnableVideoPlaybackTranscoding", true) ?: true
    }.getOrDefault(true)

    suspend fun playbackInfo(itemId: String, startTicks: Long, profile: JSONObject, allowDirect: Boolean, forceDirect: Boolean = false, sel: PlaySelection? = null): PlaybackSource {
        val maxBitrate = if (prefs.maxBitrateMbps > 0) prefs.maxBitrateMbps * 1_000_000 else 200_000_000
        val body = JSONObject()
            .put("UserId", userId)
            .put("StartTimeTicks", startTicks)
            .put("MaxStreamingBitrate", maxBitrate)
            .put("EnableDirectPlay", allowDirect)
            .put("EnableDirectStream", allowDirect)
            .put("EnableTranscoding", !forceDirect)
            .put("AutoOpenLiveStream", true)
            .put("DeviceProfile", profile)
            .apply {
                sel?.mediaSourceId?.let { put("MediaSourceId", it) }
                sel?.audioIndex?.let { put("AudioStreamIndex", it) }
                sel?.subtitleIndex?.let { if (it >= 0) put("SubtitleStreamIndex", it) }
            }
        val o = JSONObject(call("POST", "/Items/$itemId/PlaybackInfo?UserId=$userId", body))
        val playSessionId = o.optStringOrNull("PlaySessionId")
        val sources = o.optJSONArray("MediaSources") ?: throw ApiException(tr("No playable media"))
        val ms = (0 until sources.length()).mapNotNull { sources.optJSONObject(it) }
            .let { all ->
                all.firstOrNull { it.optString("Id") == sel?.mediaSourceId }
                    ?: all.firstOrNull()
            }
            ?: throw ApiException(tr("No playable media"))
        val msId = ms.optString("Id")
        val container = ms.optString("Container")

        val directOk = forceDirect || allowDirect && (ms.optBoolean("SupportsDirectPlay") || ms.optBoolean("SupportsDirectStream"))
        val transcodeUrl = ms.optStringOrNull("TranscodingUrl")

        val url: String
        val transcoding: Boolean
        if (directOk || transcodeUrl == null) {
            url = "$server/Videos/$itemId/stream?static=true&MediaSourceId=$msId&ApiKey=$token&api_key=$token" +
                (if (playSessionId != null) "&PlaySessionId=$playSessionId" else "") +
                (if (container.isNotEmpty()) "&Container=$container" else "")
            transcoding = false
        } else {
            val sep = if (transcodeUrl.contains("?")) "&" else "?"
            url = server + transcodeUrl + (if (transcodeUrl.contains("ApiKey", ignoreCase = true) || transcodeUrl.contains("api_key")) "" else "${sep}ApiKey=$token")
            transcoding = true
        }

        val subs = mutableListOf<ExternalSub>()
        val streams = ms.optJSONArray("MediaStreams")
        if (streams != null) {
            for (i in 0 until streams.length()) {
                val s = streams.optJSONObject(i) ?: continue
                if (s.optString("Type") != "Subtitle") continue
                val isExternal = s.optBoolean("IsExternal")
                val textBased = s.optBoolean("IsTextSubtitleStream")
                // Embedded subs travel inside the file when direct playing; otherwise fetch as WebVTT
                if (!textBased) continue
                if (!isExternal && !transcoding) continue
                val idx = s.optInt("Index")
                subs += ExternalSub(
                    url = "$server/Videos/$itemId/$msId/Subtitles/$idx/0/Stream.vtt?ApiKey=$token&api_key=$token",
                    language = s.optStringOrNull("Language"),
                    title = s.optString("DisplayTitle", "Subtitle $idx"),
                    mime = "text/vtt",
                    index = idx,
                )
            }
        }
        val embeddedAudio = mutableListOf<Int>()
        val embeddedSubs = mutableListOf<Int>()
        if (streams != null) {
            for (i in 0 until streams.length()) {
                val st = streams.optJSONObject(i) ?: continue
                if (st.optBoolean("IsExternal")) continue
                when (st.optString("Type")) {
                    "Audio" -> embeddedAudio += st.optInt("Index")
                    "Subtitle" -> embeddedSubs += st.optInt("Index")
                }
            }
        }
        val allStreams = if (streams == null) emptyList() else (0 until streams.length()).mapNotNull { streams.optJSONObject(it)?.let(MediaStreamInfo::parse) }
        val defA = if (ms.has("DefaultAudioStreamIndex") && !ms.isNull("DefaultAudioStreamIndex")) ms.optInt("DefaultAudioStreamIndex") else null
        val defS = if (ms.has("DefaultSubtitleStreamIndex") && !ms.isNull("DefaultSubtitleStreamIndex")) ms.optInt("DefaultSubtitleStreamIndex") else null
        return PlaybackSource(url, msId, playSessionId, transcoding, subs, embeddedAudio, embeddedSubs, allStreams, defA, defS)
    }

    // ---------- The server's own Live TV ----------

    /** Its channels with what's on now: favourites first, then all of them, radio by itself */
    suspend fun liveChannels(): List<org.phoenicx.nova.live.Channel> {
        val o = JSONObject(call("GET", "/LiveTv/Channels?userId=$userId&addCurrentProgram=true&enableImages=true&enableUserData=true&limit=5000"))
        val a = o.optJSONArray("Items") ?: return emptyList()
        val all = (0 until a.length()).mapNotNull { a.optJSONObject(it) }.map { c ->
            val id = c.optString("Id")
            val tag = c.optJSONObject("ImageTags")?.optStringOrNull("Primary")
            val number = c.optStringOrNull("ChannelNumber") ?: c.optStringOrNull("Number")
            val radio = c.optString("ChannelType").equals("Radio", true)
            org.phoenicx.nova.live.Channel(
                (if (number != null) "$number  " else "") + c.optString("Name"), "jellyfin://$id", tag?.let { image(id, "Primary", it, 300) },
                if (radio) tr("Radio") else tr("All channels"), itemId = id, now = c.optJSONObject("CurrentProgram")?.optStringOrNull("Name"),
            ) to (c.optJSONObject("UserData")?.optBoolean("IsFavorite") == true)
        }
        return all.filter { it.second }.map { it.first.copy(group = tr("Favorites")) } + all.map { it.first }.sortedBy { it.group == tr("Radio") }
    }

    class LiveStream(val url: String, val hls: Boolean, val liveStreamId: String?, val playSessionId: String?, val mediaSourceId: String)

    /** Opens a channel: the server tunes in and hands it on as a stream (as it is, when this device can play it) */
    suspend fun openChannel(id: String, profile: JSONObject): LiveStream {
        val body = JSONObject().put("UserId", userId).put("AutoOpenLiveStream", true).put("EnableDirectPlay", false).put("EnableDirectStream", true)
            .put("EnableTranscoding", true).put("AllowVideoStreamCopy", true).put("AllowAudioStreamCopy", true).put("DeviceProfile", profile)
            .put("MaxStreamingBitrate", if (prefs.maxBitrateMbps > 0) prefs.maxBitrateMbps * 1_000_000 else 120_000_000)
        val o = JSONObject(call("POST", "/Items/$id/PlaybackInfo?UserId=$userId", body))
        val ms = o.optJSONArray("MediaSources")?.optJSONObject(0) ?: throw ApiException(tr("No playable media"))
        val live = ms.optStringOrNull("LiveStreamId")
        val session = o.optStringOrNull("PlaySessionId")
        val sent = ms.optStringOrNull("TranscodingUrl")
        val url = if (sent != null) server + sent + (if (sent.contains("ApiKey", ignoreCase = true) || sent.contains("api_key")) "" else (if (sent.contains("?")) "&" else "?") + "ApiKey=$token")
            else "$server/Videos/$id/stream?static=true&MediaSourceId=${ms.optString("Id")}&ApiKey=$token&api_key=$token" + (live?.let { "&LiveStreamId=" + java.net.URLEncoder.encode(it, "UTF-8") } ?: "")
        return LiveStream(url, sent?.contains(".m3u8") == true, live, session, ms.optString("Id"))
    }

    /** Tells the server a channel is being watched ("" = now, "/Progress", "/Stopped": it lets go of the channel) */
    suspend fun reportLive(what: String, id: String, s: LiveStream, paused: Boolean = false) = runCatching {
        call("POST", "/Sessions/Playing$what", JSONObject().put("ItemId", id).put("MediaSourceId", s.mediaSourceId).put("PlaySessionId", s.playSessionId ?: JSONObject.NULL)
            .put("LiveStreamId", s.liveStreamId ?: JSONObject.NULL).put("CanSeek", false).put("IsPaused", paused).put("PlayMethod", "DirectStream"))
        // ("/Stopped" closes the channel's stream too. Closing it once more would take it away from others who watch it)
    }

    private fun progressBody(itemId: String, src: PlaybackSource, ticks: Long?, paused: Boolean) = JSONObject()
        .put("ItemId", itemId)
        .put("MediaSourceId", src.mediaSourceId)
        .put("PlaySessionId", src.playSessionId ?: JSONObject.NULL)
        .put("PositionTicks", ticks ?: JSONObject.NULL)
        .put("IsPaused", paused)
        .put("CanSeek", true)
        .put("PlayMethod", if (src.isTranscoding) "Transcode" else "DirectPlay")

    suspend fun reportStart(itemId: String, src: PlaybackSource, ticks: Long) =
        runCatching { call("POST", "/Sessions/Playing", progressBody(itemId, src, ticks, false)) }

    /** [ticks] null: still playing, but without a position (see PlayerController.report) */
    suspend fun reportProgress(itemId: String, src: PlaybackSource, ticks: Long?, paused: Boolean, sel: PlaySelection? = null) =
        runCatching {
            // The sound and subtitles chosen: the server remembers them for this title on your other devices
            call("POST", "/Sessions/Playing/Progress", progressBody(itemId, src, ticks, paused).apply {
                sel?.audioIndex?.let { put("AudioStreamIndex", it) }
                sel?.subtitleIndex?.let { put("SubtitleStreamIndex", it) }
            })
        }

    suspend fun reportStopped(itemId: String, src: PlaybackSource, ticks: Long) =
        runCatching { call("POST", "/Sessions/Playing/Stopped", progressBody(itemId, src, ticks, false)) }
}

/**
 * Like runCatching, for work a newer request can replace (typing on, another filter): work that was
 * replaced simply ends, instead of coming back as an "error" or an empty list over the newer answer.
 */
suspend inline fun <T> attempt(block: () -> T): Result<T> {
    val r = runCatching(block)
    if (r.isFailure) kotlinx.coroutines.currentCoroutineContext().ensureActive()
    return r
}

/** The app's real version (e.g. 1.0.0), so the server's Devices page shows which PHOENIXA each device runs */
val clientVersion: String get() = org.phoenicx.nova.BuildInfo.VERSION

/** This computer's name ("HANSON-OMEN"); kept to plain characters for the header */
val deviceName: String by lazy {
    fun clean(v: String?) = v?.filter { it in ' '..'~' && it != '"' && it != ',' }?.trim()?.takeIf { it.isNotEmpty() }
    clean(org.phoenicx.nova.platform.Os.computerName) ?: "Windows PC"
}
