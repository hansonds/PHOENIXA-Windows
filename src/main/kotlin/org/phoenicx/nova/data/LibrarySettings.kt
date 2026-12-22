package org.phoenicx.nova.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

/** One downloader / reader / saver the server offers for a library, and whether it's switched on */
data class LibProvider(val name: String, val on: Boolean)

/**
 * All of one library's settings while they're being changed (the same ones as Jellyfin's own
 * library page). [options] is the server's LibraryOptions object: whatever this app doesn't know
 * stays in it untouched. [available] is what the server offers for this kind of library.
 * [known]: the setting names this server version has (null = unknown, show everything).
 */
class LibraryForm(val options: JSONObject, val available: JSONObject, private val known: Set<String>?) {
    private var rev by mutableIntStateOf(0)
    private fun seen() = rev          // reading it makes the page follow every change
    private val original: JSONObject

    init {
        fillIn()
        original = JSONObject(options.toString())
    }

    val dirty: Boolean get() { seen(); return !options.similar(original) }
    fun has(key: String) = known == null || key in known

    fun bool(k: String): Boolean { seen(); return options.optBoolean(k) }
    fun int(k: String): Int { seen(); return options.optInt(k, 0) }
    fun str(k: String): String { seen(); return if (options.isNull(k)) "" else options.optString(k, "") }
    fun list(k: String): List<String> { seen(); return options.optJSONArray(k).texts() }
    fun set(k: String, v: Any) { options.put(k, if (v is List<*>) JSONArray(v) else v); rev++ }

    // ---- lists where the server keeps the names that are switched off (subtitles, lyrics, segments)

    fun offered(key: String): List<String> = available.optJSONArray(key).named().map { it.first }

    fun providers(key: String, disabledKey: String, orderKey: String): List<LibProvider> {
        val off = list(disabledKey)
        return ordered(offered(key), list(orderKey)).map { LibProvider(it, it !in off) }
    }

    fun toggle(name: String, disabledKey: String) {
        val off = list(disabledKey)
        set(disabledKey, if (name in off) off - name else off + name)
    }

    fun move(names: List<String>, name: String, by: Int, orderKey: String) = set(orderKey, moved(names, name, by))

    fun savers(): List<LibProvider> { val on = list("MetadataSavers"); return offered("MetadataSavers").map { LibProvider(it, it in on) } }
    fun toggleSaver(name: String) { val on = list("MetadataSavers"); set("MetadataSavers", if (name in on) on - name else on + name) }
    fun readers(): List<String> = ordered(offered("MetadataReaders"), list("LocalMetadataReaderOrder"))

    // ---- per kind of title (movies; or shows, seasons, episodes): where details and pictures come from

    val types: List<String> get() = available.optJSONArray("TypeOptions").items().map { it.optString("Type") }

    fun typeProviders(type: String, key: String, orderKey: String): List<LibProvider> {
        seen()
        val e = entry(type) ?: return emptyList()
        val on = e.optJSONArray(key).texts()
        return ordered(offer(type).optJSONArray(key).named().map { it.first }, e.optJSONArray(orderKey).texts()).map { LibProvider(it, it in on) }
    }

    fun toggleType(type: String, key: String, name: String) {
        val e = entry(type) ?: return
        val on = e.optJSONArray(key).texts()
        e.put(key, JSONArray(if (name in on) on - name else on + name)); rev++
    }

    fun moveType(type: String, orderKey: String, names: List<String>, name: String, by: Int) {
        entry(type)?.put(orderKey, JSONArray(moved(names, name, by))); rev++
    }

    fun pictureKinds(type: String): List<String> = offer(type).optJSONArray("SupportedImageTypes").texts()

    /** How many pictures of a kind to download, and the smallest width */
    fun picture(type: String, kind: String): Pair<Int, Int> {
        seen()
        val o = entry(type)?.optJSONArray("ImageOptions").items().firstOrNull { it.optString("Type") == kind }
            ?: offer(type).optJSONArray("DefaultImageOptions").items().firstOrNull { it.optString("Type") == kind }
        return if (o != null) o.optInt("Limit") to o.optInt("MinWidth") else (if (kind == "Primary") 1 else 0) to 0
    }

    fun setPicture(type: String, kind: String, limit: Int, minWidth: Int) {
        val e = entry(type) ?: return
        val kept = e.optJSONArray("ImageOptions").items().filter { it.optString("Type") !in pictureKinds(type) }
        val all = pictureKinds(type).map { k ->
            val (l, w) = if (k == kind) limit to minWidth else picture(type, k)
            JSONObject().put("Type", k).put("Limit", l).put("MinWidth", w)
        }
        e.put("ImageOptions", JSONArray(kept + all)); rev++
    }

    private fun entry(type: String) = options.optJSONArray("TypeOptions").items().firstOrNull { it.optString("Type").equals(type, true) }
    private fun offer(type: String) = available.optJSONArray("TypeOptions").items().firstOrNull { it.optString("Type") == type } ?: JSONObject()

    /** What the server uses when nothing was chosen yet, written out, so switching one thing never switches off the rest */
    private fun fillIn() {
        if (options.optJSONArray("TypeOptions") == null) options.put("TypeOptions", JSONArray())
        if (options.optJSONArray("MetadataSavers") == null)
            options.put("MetadataSavers", JSONArray(available.optJSONArray("MetadataSavers").named().filter { it.second }.map { it.first }))
        available.optJSONArray("TypeOptions").items().forEach { t ->
            val type = t.optString("Type")
            val e = entry(type) ?: JSONObject().put("Type", type).also { options.getJSONArray("TypeOptions").put(it) }
            listOf("MetadataFetchers" to "MetadataFetcherOrder", "ImageFetchers" to "ImageFetcherOrder", "SimilarItemProviders" to "SimilarItemProviderOrder").forEach { (key, orderKey) ->
                val offered = t.optJSONArray(key).named()
                if (offered.isEmpty()) return@forEach
                if (e.optJSONArray(key) == null) e.put(key, JSONArray(offered.filter { it.second }.map { it.first }))
                if (e.optJSONArray(orderKey) == null) e.put(orderKey, JSONArray(offered.map { it.first }))
            }
        }
    }

    companion object {
        private fun JSONArray?.items(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
        private fun JSONArray?.texts(): List<String> = if (this == null) emptyList() else (0 until length()).map { optString(it) }
        private fun JSONArray?.named(): List<Pair<String, Boolean>> = items().map { it.optString("Name") to it.optBoolean("DefaultEnabled") }

        fun ordered(names: List<String>, order: List<String>): List<String> =
            names.sortedBy { n -> order.indexOf(n).let { if (it < 0) Int.MAX_VALUE else it } }

        fun moved(names: List<String>, name: String, by: Int): List<String> {
            val from = names.indexOf(name)
            val to = from + by
            if (from < 0 || to !in names.indices) return names
            return names.toMutableList().apply { add(to, removeAt(from)) }
        }

        /** A new library starts with the same settings as in Jellyfin's own "Add library" */
        fun startNew(from: JSONObject?): JSONObject {
            val o = JSONObject()
                .put("Enabled", true).put("EnablePhotos", true).put("EnableRealtimeMonitor", true).put("EnableLUFSScan", true)
                .put("EnableInternetProviders", true).put("SeasonZeroDisplayName", "Specials").put("AllowEmbeddedSubtitles", "AllowAll")
                .put("RequirePerfectSubtitleMatch", true).put("PreferredMetadataLanguage", "").put("MetadataCountryCode", "")
                .put("AutomaticRefreshIntervalDays", 0).put("CustomTagDelimiters", JSONArray(listOf("/", "|", ";", "\\")))
            listOf(
                "SaveLocalMetadata", "EnableAutomaticSeriesGrouping", "EnableEmbeddedTitles", "EnableEmbeddedExtrasTitles", "EnableEmbeddedEpisodeInfos",
                "EnableTrickplayImageExtraction", "ExtractTrickplayImagesDuringLibraryScan", "SaveTrickplayWithMedia",
                "EnableChapterImageExtraction", "ExtractChapterImagesDuringLibraryScan", "SkipSubtitlesIfAudioTrackMatches",
                "SkipSubtitlesIfEmbeddedSubtitlesPresent", "SaveSubtitlesWithMedia", "SaveLyricsWithMedia", "AutomaticallyAddToCollection",
                "PreferNonstandardArtistsTag", "UseCustomTagDelimiters",
            ).forEach { o.put(it, false) }
            listOf(
                "PathInfos", "DisabledLocalMetadataReaders", "DisabledSubtitleFetchers", "SubtitleFetcherOrder", "DisabledMediaSegmentProviders",
                "MediaSegmentProviderOrder", "DisabledLyricFetchers", "LyricFetcherOrder", "SubtitleDownloadLanguages", "DelimiterWhitelist", "TypeOptions",
            ).forEach { o.put(it, JSONArray()) }
            // Changing the kind of library keeps the general choices already made
            if (from != null) listOf("Enabled", "EnableRealtimeMonitor", "PreferredMetadataLanguage", "MetadataCountryCode", "AutomaticRefreshIntervalDays")
                .forEach { k -> if (!from.isNull(k)) o.put(k, from.get(k)) }
            return o
        }
    }
}
