package org.phoenicx.nova.data

import org.phoenicx.nova.i18n.tr
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.phoenicx.nova.NovaApp

/**
 * Subtitles from the internet, through the server's subtitle plugin (OpenSubtitles).
 * Used by the player and by the movie / episode page.
 */
object RemoteSubs {
    data class Result(val id: String, val name: String, val detail: String)

    /** Languages offered (ISO 639-2 codes, as Jellyfin wants them) */
    val languages = listOf(
        "mal" to "Malayalam", "eng" to "English", "tam" to "Tamil", "hin" to "Hindi", "tel" to "Telugu",
        "kan" to "Kannada", "ara" to "Arabic", "ger" to "German", "fre" to "French", "spa" to "Spanish",
    )

    val NOT_ALLOWED: String get() =
        tr("Your account isn't allowed to download subtitles. The server owner can turn on \"Allow subtitle management\" for you (Dashboard → Users).")

    /** All sound and subtitle tracks after the last download, with their new numbers */
    var streamsNow: List<MediaStreamInfo> = emptyList()
        private set

    private fun same(s: MediaStreamInfo) = listOf(s.type, s.isExternal, s.language, s.title, s.displayTitle, s.codec)

    /** The number track [index] of [old] has in [now] (Jellyfin gives new numbers when a subtitle file is added) */
    fun renumber(index: Int?, old: List<MediaStreamInfo>, now: List<MediaStreamInfo>): Int? {
        if (index == null || index < 0) return index
        val s = old.firstOrNull { it.index == index } ?: return index
        // Tracks inside the file keep their order; files next to it are found by what they are
        val was = old.filter { it.type == s.type && it.isExternal == s.isExternal && (!s.isExternal || same(it) == same(s)) }.indexOf(s)
        return now.filter { it.type == s.type && it.isExternal == s.isExternal && (!s.isExternal || same(it) == same(s)) }.getOrNull(was)?.index ?: index
    }

    /** Results (best first), or an error message */
    suspend fun search(itemId: String, lang3: String): Pair<List<Result>, String?> {
        val api = NovaApp.instance.api
        val (code, body) = runCatching {
            api.raw("GET", "/Items/$itemId/RemoteSearch/Subtitles/$lang3?isPerfectMatch=false")
        }.getOrElse { e -> return emptyList<Result>() to (e.message ?: tr("Couldn't reach the server")) }
        if (code == 401 || code == 403) return emptyList<Result>() to NOT_ALLOWED
        if (code !in 200..299) return emptyList<Result>() to tr("The server couldn't search (error {0})", code)
        val a = runCatching { JSONArray(body) }.getOrNull() ?: return emptyList<Result>() to null
        val list = (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optString("Id").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val hash = o.optBoolean("IsHashMatch", false)
            val detail = listOfNotNull(
                o.optString("ProviderName").takeIf { it.isNotBlank() },
                o.optString("Format").takeIf { it.isNotBlank() }?.uppercase(),
                o.optInt("DownloadCount", 0).takeIf { it > 0 }?.let { "⬇ $it" },
                if (hash) tr("Exact match for this file") else null,
                if (o.optBoolean("HearingImpaired", false)) "SDH" else null,
            ).joinToString(" · ")
            Result(id, o.optString("Name").ifBlank { tr("Subtitle") }, detail) to (if (hash) 1_000_000 else 0) + o.optInt("DownloadCount", 0)
        }.sortedByDescending { it.second }.map { it.first }
        return list to null
    }

    /**
     * Has the server download it and waits until it's part of the video.
     * Returns (the new subtitle's stream index, null) or (null, error message).
     */
    suspend fun download(itemId: String, mediaSourceId: String?, sub: Result): Pair<MediaStreamInfo?, String?> {
        val api = NovaApp.instance.api
        val old = runCatching { api.item(itemId) }.getOrNull()?.mediaSources
            ?.let { l -> l.firstOrNull { it.id == mediaSourceId } ?: l.firstOrNull() }?.streams ?: emptyList()
        val before = old.filter { it.type == "Subtitle" && it.isExternal }.groupingBy(::same).eachCount()
        val (code, _) = runCatching {
            api.raw("POST", "/Items/$itemId/RemoteSearch/Subtitles/${org.phoenicx.nova.platform.Uri.encode(sub.id)}")
        }.getOrElse { e -> return null to (e.message ?: tr("Couldn't reach the server")) }
        if (code == 401 || code == 403) return null to NOT_ALLOWED
        if (code !in 200..299) return null to tr("The server couldn't download it (error {0})", code)
        // The server adds it to the video in the background: wait for it to show up (up to ~20 s)
        repeat(20) {
            delay(1000)
            val fresh = runCatching { api.item(itemId) }.getOrNull() ?: return@repeat
            val src = fresh.mediaSources.firstOrNull { it.id == mediaSourceId } ?: fresh.mediaSources.firstOrNull()
            // (Not by number: a new file gets the first number and moves all the others up)
            val now = src?.subtitleStreams?.filter { it.isExternal } ?: emptyList()
            val added = now.groupBy(::same).entries.firstOrNull { (k, l) -> l.size > (before[k] ?: 0) }?.value?.last()
            if (added != null) { streamsNow = src!!.streams; return added to null }
        }
        return null to tr("Downloaded, but the server is still adding it. Try again in a minute.")
    }
}
