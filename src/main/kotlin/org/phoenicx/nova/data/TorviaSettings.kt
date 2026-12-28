package org.phoenicx.nova.data

import org.phoenicx.nova.i18n.tr

import org.json.JSONArray
import org.json.JSONObject

/**
 * Everything Torvia's own settings page on the server can read and change, for the Dashboard's
 * Torvia section: its settings (all three tabs), the sync, the TorBox key test, the playback check,
 * library folders, bandwidth saved, Search & Add (status, users, recent adds), and push
 * notifications (setup files, test, sent messages). Only uses Torvia's existing server API.
 */
class TorviaSettingsApi(private val api: JellyfinApi) {

    private fun fail(code: Int, body: String): Nothing {
        val msg = runCatching { JSONObject(body).let { it.optString("message").ifBlank { it.optString("Message") } } }.getOrNull()
        throw AdminException(
            msg?.takeIf { it.isNotBlank() } ?: when (code) {
                401, 403 -> tr("Only server admins can do this.")
                404 -> tr("The server doesn't have this (is Torvia up to date?).")
                else -> tr("The server answered with error {0}.", code)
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

    private fun obj(s: String) = runCatching { JSONObject(s) }.getOrDefault(JSONObject())

    /** All of Torvia's settings, as the server keeps them (names like TorBoxApiKey) */
    suspend fun config(): JSONObject = obj(get("/Plugins/$PLUGIN_ID/Configuration"))

    /** Saves the settings. Always starts from the server's latest copy, so nothing else is lost. */
    suspend fun save(changes: Map<String, Any?>) {
        val c = config()
        changes.forEach { (k, v) -> c.put(k, v ?: JSONObject.NULL) }
        // Saving the whole settings again is harmless, so a dropped connection is tried once more
        try { send("POST", "/Plugins/$PLUGIN_ID/Configuration", c) }
        catch (e: java.io.IOException) { send("POST", "/Plugins/$PLUGIN_ID/Configuration", c) }
    }

    suspend fun status(): JSONObject = obj(get("/PhoenicxTorBox/Status"))
    suspend fun sync() { send("POST", "/PhoenicxTorBox/Sync") }
    suspend fun testKey(): JSONObject = obj(get("/PhoenicxTorBox/Test"))
    suspend fun checkPlayback(): JSONObject = obj(get("/PhoenicxTorBox/CheckPlayback"))

    suspend fun searchStatus(): JSONObject = obj(get("/TorviaSearch/Status"))
    suspend fun adds(limit: Int = 30): JSONObject = obj(get("/TorviaSearch/Adds?all=true&limit=$limit"))
    /** Removes an add; Torvia also deletes it from TorBox when nobody else needs it */
    suspend fun removeAdd(id: String): String {
        val (code, text) = api.raw("DELETE", "/TorviaSearch/Adds/" + java.net.URLEncoder.encode(id, "UTF-8"), once = true)
        val o = obj(text)
        if (code !in 200..299) throw AdminException(o.str("message").ifBlank { tr("Couldn't remove it (error {0}).", code) })
        return o.str("message").ifBlank { if (o.optBoolean("deletedFromTorBox")) tr("Removed, and deleted from TorBox.") else tr("Removed.") }
    }

    /** Can the server read this playlist? { ok, channels } or { ok: false, error } */
    suspend fun checkPlaylist(url: String): JSONObject = obj(send("POST", "/TorviaLive/Admin/Check", JSONObject().put("url", url)))

    suspend fun pushStatus(): JSONObject = obj(get("/TorviaPush/Admin/Status"))
    /** true = sent to your devices; false = you have no registered devices */
    suspend fun pushTest(): Boolean {
        val (code, text) = api.raw("POST", "/TorviaPush/Test", once = true)
        if (code == 404) return false
        if (code !in 200..299) fail(code, text)
        return true
    }
    suspend fun messages(): List<JSONObject> = obj(get("/TorviaPush/Admin/Messages")).optJSONArray("messages").objects()
    suspend fun deleteMessage(id: String) { send("POST", "/TorviaPush/Admin/DeleteMessage", JSONObject().put("id", id)) }
    suspend fun saveGoogleServices(json: String) { send("POST", "/TorviaPush/Admin/GoogleServices", JSONObject().put("json", json)) }
    suspend fun saveServiceAccount(json: String) { send("POST", "/TorviaPush/Admin/ServiceAccount", JSONObject().put("json", json)) }

    /** The address links are made with: Torvia's public address when set, else this app's server address */
    fun base(publicUrl: String) = publicUrl.trim().trimEnd('/').ifBlank { api.server }

    companion object {
        const val PLUGIN_ID = "d793e3f9-364f-4640-9ebb-7c807bfcb90e"

        fun JSONArray?.objects(): List<JSONObject> =
            if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }

        /** A value whatever way the server spells the name (Movies / movies) */
        fun JSONObject.any(k: String): Any? {
            val alt = listOf(k, k.replaceFirstChar { it.lowercase() }, k.replaceFirstChar { it.uppercase() })
            return alt.firstOrNull { has(it) && !isNull(it) }?.let { opt(it) }
        }
        fun JSONObject.str(k: String) = any(k)?.toString() ?: ""
        fun JSONObject.int(k: String) = (any(k) as? Number)?.toInt() ?: any(k)?.toString()?.toIntOrNull()
        fun JSONObject.long(k: String) = (any(k) as? Number)?.toLong() ?: 0L
        fun JSONObject.bool(k: String) = any(k) == true
        fun JSONObject.objOf(k: String) = any(k) as? JSONObject
        fun JSONObject.arr(k: String) = any(k) as? JSONArray

        fun size(bytes: Long): String {
            var b = bytes.toDouble()
            val u = listOf("B", "KB", "MB", "GB", "TB")
            var i = 0
            while (b >= 1024 && i < u.size - 1) { b /= 1024; i++ }
            return (if (i >= 3) String.format(java.util.Locale.US, "%.1f", b) else Math.round(b).toString()) + " " + u[i]
        }

        fun sameId(a: String, b: String) = a.replace("-", "").equals(b.replace("-", ""), true)
    }
}
