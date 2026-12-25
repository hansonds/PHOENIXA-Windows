package org.phoenicx.nova.player

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextDecoration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.phoenicx.nova.NovaApp
import java.util.concurrent.TimeUnit

/** One subtitle line. [place]: it has its own place in the picture (0 = top, 1 = bottom), like a translated sign */
class SubCue(val startMs: Long, val endMs: Long, val text: AnnotatedString, val place: Float? = null)

/**
 * A subtitle as text, so PHOENIXA can draw it itself: any size, place and colour, and two at the same time
 * (libVLC shows one, always the same way). The server hands it over as WebVTT, also when it's inside the film.
 */
object SubText {
    private val http by lazy {
        NovaApp.instance.api.http.newBuilder().readTimeout(5, TimeUnit.MINUTES).callTimeout(15, TimeUnit.MINUTES).build()
    }

    /** The lines, or null when it couldn't be had. The first time the server may need a while to take it out of a big film. */
    suspend fun load(url: String): List<SubCue>? = withContext(Dispatchers.IO) {
        if (url.startsWith("file:")) return@withContext runCatching { parse(java.io.File(java.net.URI(url)).readText()) }.getOrNull()?.ifEmpty { null }
        for (n in 1..8) {
            val (code, text) = runCatching {
                http.newCall(Request.Builder().url(url).header("Authorization", NovaApp.instance.api.authHeader()).build()).execute()
                    .use { it.code to (it.body?.string() ?: "") }
            }.getOrElse { 0 to "" }
            if (code == 200) return@withContext parse(text).ifEmpty { null }
            // Still busy (a proxy gave up waiting): ask again. Anything else won't change.
            if (code !in setOf(0, 408, 429, 502, 503, 504, 520, 522, 524)) return@withContext null
            delay(4_000)
        }
        null
    }

    private val times = Regex("((?:\\d+:)?\\d{1,2}:\\d{2}[.,]\\d{1,3})\\s*-->\\s*((?:\\d+:)?\\d{1,2}:\\d{2}[.,]\\d{1,3})(.*)")
    private val linePart = Regex("line:(-?[\\d.]+)(%?)")

    private fun ms(t: String): Long {
        val p = t.replace(',', '.').split(':')
        val sec = p.last().substringBefore('.').toLong()
        val frac = p.last().substringAfter('.', "0").padEnd(3, '0').take(3).toLong()
        val min = p[p.size - 2].toLong()
        val h = if (p.size > 2) p[0].toLong() else 0L
        return ((h * 60 + min) * 60 + sec) * 1000 + frac
    }

    /** WebVTT and SRT */
    fun parse(vtt: String): List<SubCue> {
        val out = ArrayList<SubCue>()
        val lines = vtt.removePrefix("\uFEFF").replace("\r\n", "\n").replace('\r', '\n').split('\n')
        var i = 0
        while (i < lines.size) {
            val m = times.find(lines[i])
            i++
            if (m == null) continue
            val body = ArrayList<String>()
            while (i < lines.size && lines[i].isNotBlank() && times.find(lines[i]) == null) { body += lines[i]; i++ }
            val raw = body.joinToString("\n")
            // (Jellyfin writes "line:90%" on every line it converts: that's the usual place)
            var place = linePart.find(m.groupValues[3])?.let { l ->
                if (l.groupValues[2] == "%") l.groupValues[1].toFloatOrNull()?.div(100f)?.takeIf { it < 0.8f } else if (l.groupValues[1].startsWith("-")) null else 0f
            }
            Regex("\\{[^}]*\\\\an?([1-9])[^}]*\\}").find(raw)?.let { a -> place = when (a.groupValues[1].toInt()) { in 7..9 -> 0f; in 4..6 -> 0.5f; else -> place } }
            val text = styled(raw)
            val start = ms(m.groupValues[1]); val end = ms(m.groupValues[2])
            if (text.text.isNotBlank() && end > start) out += SubCue(start, end, text, place)
        }
        return out.sortedBy { it.startMs }
    }

    private val colours = mapOf("yellow" to 0xFFFFFF00, "red" to 0xFFFF5252, "lime" to 0xFF76FF03, "green" to 0xFF76FF03, "cyan" to 0xFF18FFFF, "blue" to 0xFF82B1FF, "magenta" to 0xFFFF80FF)

    /** <i>, <u> and colours count; every other tag is left out */
    private fun styled(raw: String): AnnotatedString {
        val s = raw.replace(Regex("\\{\\\\[^}]*\\}"), "").replace("\\N", "\n").replace("\\h", " ")
        val b = AnnotatedString.Builder()
        val open = ArrayList<Pair<String, Int>>()
        fun close(name: String) {
            val k = open.indexOfLast { it.first.substringBefore('|') == name }
            if (k < 0) return
            val (tag, at) = open.removeAt(k)
            val style = when (name) {
                "i" -> SpanStyle(fontStyle = FontStyle.Italic)
                "u" -> SpanStyle(textDecoration = TextDecoration.Underline)
                else -> tag.substringAfter('|', "").let { c ->
                    (colours[c.lowercase()] ?: c.removePrefix("#").takeIf { it.length == 6 }?.toLongOrNull(16)?.or(0xFF000000))
                        ?.let { SpanStyle(color = androidx.compose.ui.graphics.Color(it)) }
                }
            }
            if (style != null && b.length > at) b.addStyle(style, at, b.length)
        }
        var p = 0
        for (t in Regex("<(/?)([a-zA-Z]+)([^>]*)>|<[\\d:.]+>").findAll(s)) {
            b.append(plain(s.substring(p, t.range.first)))
            p = t.range.last + 1
            val name = t.groupValues[2].lowercase()
            if (name.isEmpty()) continue
            if (t.groupValues[1] == "/") close(name)
            else open += (name + "|" + when (name) {
                "font" -> Regex("color=[\"']?([#\\w]+)").find(t.groupValues[3])?.groupValues?.get(1) ?: ""
                "c" -> t.groupValues[3].split('.').firstOrNull { it.lowercase() in colours } ?: ""
                else -> ""
            }) to b.length
        }
        b.append(plain(s.substring(p)))
        open.toList().reversed().forEach { close(it.first.substringBefore('|')) }
        return b.toAnnotatedString()
    }

    private fun plain(t: String) = t.replace("&lt;", "<").replace("&gt;", ">").replace("&nbsp;", " ").replace("&lrm;", "").replace("&rlm;", "").replace("&#39;", "'").replace("&quot;", "\"").replace("&amp;", "&")
}
