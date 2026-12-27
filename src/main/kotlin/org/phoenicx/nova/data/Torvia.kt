package org.phoenicx.nova.data

import org.phoenicx.nova.i18n.tr
import org.json.JSONArray
import org.json.JSONObject

/*
 * "Search & Add" — talks to the Torvia plugin on the Jellyfin server (see SEARCH-API.md in the
 * Torvia-Jellyfin repo). The feature is only shown when the server has the plugin and the
 * signed-in user is allowed to use it.
 */

data class TorviaStatus(
    val enabled: Boolean,
    val isAdmin: Boolean,
    val tags: List<String>,
    val movieTag: String,
    val tvTag: String,
    val remainingToday: Int?,
    val dailyLimit: Int?,
    val buttonLabel: String,
    /** Torvia 1.15+: users may add their own magnet link or .torrent file */
    val ownTorrents: Boolean = false,
)

data class TorviaTitle(
    val type: String,          // "movie" or "tv"
    val tmdbId: Int,
    val title: String,
    val year: Int?,
    val overview: String,
    val poster: String?,
    val backdrop: String?,
    val rating: Double?,
) {
    val isTv get() = type == "tv"
}

data class TorviaSeason(val season: Int, val name: String, val episodes: Int, val year: Int?)

data class TorviaDetails(
    val title: TorviaTitle,
    val seasons: List<TorviaSeason>,
    val jellyfinItemId: String?,
)

data class TorviaRelease(
    val hash: String,
    val name: String,
    val fileName: String,
    val sizeBytes: Long,
    val size: String,
    val seeders: Int,
    val speed: String,
    val quality: String,
    val isCam: Boolean,
    val hdr: String,
    val bitDepth: Int,
    val languages: List<String>,
    val kind: String,
    val label: String,
    val playsLabel: String,
    val packSize: String,
    val summary: String,
    val source: String = "",
    val codec: String = "",
    val audio: String = "",
    val subtitles: String = "",
    val container: String = "",
    val isSeasonPack: Boolean = false,
) {
    val isHdr get() = hdr.isNotBlank() && !hdr.equals("SDR", true)
    val isTenBit get() = bitDepth >= 10
}

/** The release filters, worked the same way as the Torvia web page */
data class ReleaseFilter(
    val quality: String = "all",
    val kind: String = "all",            // all / episode / pack
    val tenBit: Boolean = false,
    val hdr: Boolean = false,
    val hideCam: Boolean = false,
    val langs: Set<String> = emptySet(),
    val sort: String = "best",           // best / smallest / largest / seeders
) {
    fun apply(all: List<TorviaRelease>): List<TorviaRelease> {
        val list = all.filter { r ->
            (quality == "all" || r.quality == quality) &&
                (!tenBit || r.isTenBit) &&
                (!hdr || r.isHdr) &&
                (!hideCam || !r.isCam) &&
                (kind != "episode" || !r.isSeasonPack) &&
                (kind != "pack" || r.isSeasonPack) &&
                (langs.isEmpty() || r.languages.any { it in langs })
        }
        val camLast = compareBy<TorviaRelease> { if (it.isCam) 1 else 0 }
        return when (sort) {
            "smallest" -> list.sortedWith(camLast.thenBy { if (it.sizeBytes > 0) it.sizeBytes else Long.MAX_VALUE })
            "largest" -> list.sortedWith(camLast.thenByDescending { it.sizeBytes })
            "seeders" -> list.sortedWith(camLast.thenByDescending { it.seeders })
            else -> list // "best" keeps the server's order
        }
    }

    companion object {
        val qualities = listOf("4K", "1080p", "720p", "480p")
        val sorts = listOf("best" to "Best", "smallest" to "Small file", "largest" to "Large file", "seeders" to "Most seeders")

        /** 1080p when there is any, otherwise every quality (and a note saying so) */
        fun start(all: List<TorviaRelease>): Pair<ReleaseFilter, String?> =
            if (all.any { it.quality == "1080p" }) ReleaseFilter(quality = "1080p") to null
            else ReleaseFilter() to tr("No 1080p releases, so all qualities are shown.")

        /** Languages with how many releases have each, most common first */
        fun languages(all: List<TorviaRelease>): List<Pair<String, Int>> =
            all.flatMap { it.languages }.groupingBy { it }.eachCount().entries
                .sortedByDescending { it.value }.map { it.key to it.value }
    }
}

data class TorviaReleases(
    val releases: List<TorviaRelease>,
    val jellyfinItemId: String?,
)

data class TorviaAdd(
    val id: String,
    val userName: String,
    val whenText: String,
    val type: String,
    val tmdbId: Int,
    val title: String,
    val year: Int?,
    val poster: String?,
    val label: String,
    val quality: String,
    val size: String,
    val tag: String,
    val canRemove: Boolean,
    val jellyfinItemId: String?,
    /** 0–100 while TorBox is still downloading it, otherwise null */
    val downloadPercent: Int? = null,
)

data class TorviaUser(val id: String, val name: String, val count: Int)

data class TorviaAdds(val isAdmin: Boolean, val items: List<TorviaAdd>, val users: List<TorviaUser>)

/** Result of an add or a remove: shown to the user as is */
data class TorviaResult(
    val ok: Boolean,
    val message: String,
    val remainingToday: Int? = null,
    val downloading: Boolean = false,
    /** It was already in TorBox / already added (Torvia's alreadyInTorBox): nothing new was added */
    val alreadyAdded: Boolean = false,
    val recordId: String? = null,
) {
    companion object {
        /** An add got no answer (timeout or the connection dropped). It's never sent again by itself. */
        fun failed(e: Throwable) = TorviaResult(
            false,
            if (e is java.io.InterruptedIOException || e is java.io.IOException)
                tr("No answer from the server. It may still have been added: check My adds before pressing Add again.")
            else e.message ?: tr("Couldn't add it."),
        )
    }
}

class TorviaException(message: String) : Exception(message)

class TorviaApi(private val api: JellyfinApi) {

    private fun JSONObject.str(k: String) = if (isNull(k)) "" else optString(k, "")
    private fun JSONObject.strOrNull(k: String) = if (isNull(k)) null else optString(k).takeIf { it.isNotBlank() }
    private fun JSONObject.intOrNull(k: String) = if (isNull(k) || !has(k)) null else optInt(k)
    private fun JSONArray?.objects(): List<JSONObject> =
        if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
    private fun JSONArray?.strings(): List<String> =
        if (this == null) emptyList() else (0 until length()).map { optString(it) }.filter { it.isNotBlank() }
    private fun enc(s: String) = java.net.URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    /** Turns an error answer into a readable message */
    private fun fail(code: Int, body: String): Nothing {
        val msg = runCatching { JSONObject(body).let { it.strOrNull("error") ?: it.strOrNull("message") } }.getOrNull()
        throw TorviaException(
            msg ?: when (code) {
                403 -> tr("You're not allowed to use Search & Add on this server.")
                404 -> tr("Not found.")
                502, 503, 504 -> tr("The server couldn't reach TorBox right now. Please try again.")
                else -> tr("Something went wrong (error {0}).", code)
            }
        )
    }

    private suspend fun get(path: String): JSONObject {
        val (code, body) = api.raw("GET", path)
        if (code !in 200..299) fail(code, body)
        return JSONObject(body)
    }

    /** null when the plugin isn't installed on this server */
    suspend fun status(): TorviaStatus? {
        val (code, body) = runCatching { api.raw("GET", "/TorviaSearch/Status") }.getOrNull() ?: return null
        if (code != 200) return null
        // Must be the plugin's own answer (a web page or an error from a proxy doesn't count)
        val o = runCatching { JSONObject(body) }.getOrNull() ?: return null
        if (!o.has("enabled")) return null
        return TorviaStatus(
            enabled = o.optBoolean("enabled"),
            isAdmin = o.optBoolean("isAdmin"),
            tags = o.optJSONArray("tags").strings(),
            movieTag = o.str("movieTag"),
            tvTag = o.str("tvTag"),
            remainingToday = o.intOrNull("remainingToday"),
            dailyLimit = o.intOrNull("dailyLimit"),
            buttonLabel = o.strOrNull("buttonLabel") ?: "Search & Add",
            ownTorrents = o.optBoolean("ownTorrents", false),
        )
    }

    private fun title(o: JSONObject) = TorviaTitle(
        type = o.str("type"),
        tmdbId = o.optInt("tmdbId"),
        title = o.str("title"),
        year = o.intOrNull("year")?.takeIf { it > 0 },
        overview = o.str("overview"),
        poster = o.strOrNull("poster"),
        backdrop = o.strOrNull("backdrop"),
        rating = if (o.isNull("rating") || !o.has("rating")) null else o.optDouble("rating").takeIf { it > 0 },
    )

    suspend fun search(query: String): List<TorviaTitle> =
        get("/TorviaSearch/Search?query=${enc(query)}").optJSONArray("results").objects().map(::title).distinctBy { it.type + it.tmdbId }

    suspend fun details(type: String, tmdbId: Int): TorviaDetails {
        val o = get("/TorviaSearch/Title/$type/$tmdbId")
        return TorviaDetails(
            title = title(o.optJSONObject("title") ?: JSONObject()),
            seasons = o.optJSONArray("seasons").objects().map {
                TorviaSeason(it.optInt("season"), it.str("name"), it.optInt("episodes"), it.intOrNull("year"))
            },
            jellyfinItemId = o.strOrNull("jellyfinItemId"),
        )
    }

    /** All cached releases (filters are applied on the device, like the web page does) */
    suspend fun releases(type: String, tmdbId: Int, season: Int? = null, episode: Int? = null, wholeSeason: Boolean = false): TorviaReleases {
        val q = StringBuilder("/TorviaSearch/Releases?type=$type&tmdbId=$tmdbId&quality=all")
        if (season != null) q.append("&season=$season")
        if (wholeSeason) q.append("&wholeSeason=true") else if (episode != null) q.append("&episode=$episode")
        val o = get(q.toString())
        return TorviaReleases(
            releases = o.optJSONArray("releases").objects().map {
                TorviaRelease(
                    hash = it.str("hash"), name = it.str("name"), fileName = it.str("fileName"),
                    sizeBytes = it.optLong("sizeBytes"), size = it.str("size"),
                    seeders = it.optInt("seeders"), speed = it.str("speed"), quality = it.str("quality"),
                    isCam = it.optBoolean("isCam"), hdr = it.str("hdr"), bitDepth = it.optInt("bitDepth"),
                    languages = it.optJSONArray("languages").strings(),
                    kind = it.str("kind"), label = it.str("label"), playsLabel = it.str("playsLabel"),
                    packSize = it.str("packSize"), summary = it.str("summary"),
                    source = it.str("source"), codec = it.str("codec"), audio = it.str("audio"),
                    subtitles = it.str("subtitles"), container = it.str("container"),
                    isSeasonPack = it.optBoolean("isSeasonPack"),
                )
            }.distinctBy { it.hash + it.fileName },   // two sources can offer the very same file
            jellyfinItemId = o.strOrNull("jellyfinItemId"),
        )
    }

    suspend fun add(hash: String, tag: String?): TorviaResult {
        val body = JSONObject().put("hash", hash)
        if (!tag.isNullOrBlank()) body.put("tag", tag)
        // Sent once only: no automatic retry (a retry would add it twice)
        val (code, text) = api.raw("POST", "/TorviaSearch/Add", body, once = true)
        val o = runCatching { JSONObject(text) }.getOrNull()
        if (code in 200..299) {
            return TorviaResult(
                ok = o?.optBoolean("ok", true) ?: true,
                message = o?.strOrNull("message") ?: tr("Added."),
                remainingToday = o?.intOrNull("remainingToday"),
                downloading = o?.optBoolean("downloading") ?: false,
                alreadyAdded = o?.optBoolean("alreadyInTorBox") ?: false,
                recordId = o?.strOrNull("recordId"),
            )
        }
        if (code == 400 && o != null) return TorviaResult(false, o.strOrNull("message") ?: o.strOrNull("error") ?: tr("Couldn't add it."))
        fail(code, text)
    }

    /**
     * Adds the user's own magnet link or .torrent file (base64) under the picked title.
     * Only this server ever sees the link or file.
     */
    suspend fun addOwn(magnet: String?, fileBase64: String?, type: String, tmdbId: Int, tag: String?): TorviaResult {
        val body = JSONObject().put("type", type).put("tmdbId", tmdbId)
        if (!magnet.isNullOrBlank()) body.put("magnet", magnet.trim()) else body.put("file", fileBase64 ?: "")
        if (!tag.isNullOrBlank()) body.put("tag", tag)
        // Sent once only: no automatic retry (a retry would add it twice)
        val (code, text) = api.raw("POST", "/TorviaSearch/AddOwn", body, once = true)
        val o = runCatching { JSONObject(text) }.getOrNull()
        if (code in 200..299 && o != null) {
            return TorviaResult(
                ok = o.optBoolean("ok", true),
                message = o.strOrNull("message") ?: tr("Added."),
                remainingToday = o.intOrNull("remainingToday"),
                downloading = o.optBoolean("downloading"),
                alreadyAdded = o.optBoolean("alreadyInTorBox"),
                recordId = o.strOrNull("recordId"),
            )
        }
        if (code == 400 && o != null) return TorviaResult(false, o.strOrNull("message") ?: o.strOrNull("error") ?: tr("Couldn't add it."))
        fail(code, text)
    }

    /** The Jellyfin item id once Torvia has synced the title, otherwise null */
    suspend fun inLibrary(type: String, tmdbId: Int): String? {
        val (code, text) = runCatching { api.raw("GET", "/TorviaSearch/InLibrary/$type/$tmdbId") }.getOrNull() ?: return null
        if (code != 200) return null
        return runCatching { JSONObject(text).strOrNull("itemId") }.getOrNull()
    }

    suspend fun adds(all: Boolean, userId: String? = null): TorviaAdds {
        val path = buildString {
            append("/TorviaSearch/Adds")
            if (all) { append("?all=true"); if (userId != null) append("&user=${enc(userId)}") }
        }
        val o = get(path)
        return TorviaAdds(
            isAdmin = o.optBoolean("isAdmin"),
            items = o.optJSONArray("items").objects().map {
                TorviaAdd(
                    id = it.str("id"), userName = it.str("userName"), whenText = it.str("when"),
                    type = it.str("type"), tmdbId = it.optInt("tmdbId"), title = it.str("title"),
                    year = it.intOrNull("year")?.takeIf { y -> y > 0 }, poster = it.strOrNull("poster"),
                    label = it.str("label"), quality = it.str("quality"), size = it.str("size"),
                    tag = it.str("tag"), canRemove = it.optBoolean("canRemove"),
                    jellyfinItemId = it.strOrNull("jellyfinItemId"),
                    downloadPercent = if (it.isNull("downloadPercent") || !it.has("downloadPercent")) null
                        else it.optDouble("downloadPercent").takeIf { p -> !p.isNaN() }?.toInt()?.coerceIn(0, 100),
                )
            }.filter { it.id.isNotBlank() }.distinctBy { it.id },   // the same add never shows twice
            users = o.optJSONArray("users").objects().map { TorviaUser(it.str("id"), it.str("name"), it.optInt("count")) },
        )
    }

    suspend fun remove(id: String): TorviaResult {
        val (code, text) = api.raw("DELETE", "/TorviaSearch/Adds/${enc(id)}")
        val o = runCatching { JSONObject(text) }.getOrNull()
        if (code in 200..299) return TorviaResult(true, o?.strOrNull("message") ?: tr("Removed."))
        fail(code, text)
    }
}
