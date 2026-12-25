package org.phoenicx.nova.data

/**
 * What a file's own name says about it: "Killer (2026) [tmdbid-1688459] - 1080p 8bit H.264 WEB-DL Hin+Mal+Kan".
 * For titles whose file the server hasn't looked into yet (TorBox / Torvia), this is all that's known.
 */
class FileTags(val quality: List<String>, val languages: List<String>) {
    companion object {
        val NONE = FileTags(emptyList(), emptyList())

        private val langs = mapOf(
            "mal" to "Malayalam", "malayalam" to "Malayalam", "tam" to "Tamil", "tamil" to "Tamil",
            "tel" to "Telugu", "telugu" to "Telugu", "hin" to "Hindi", "hindi" to "Hindi",
            "kan" to "Kannada", "kannada" to "Kannada", "eng" to "English", "english" to "English",
            "ben" to "Bengali", "bengali" to "Bengali", "mar" to "Marathi", "marathi" to "Marathi",
            "guj" to "Gujarati", "gujarati" to "Gujarati", "pun" to "Punjabi", "punjabi" to "Punjabi",
            "urd" to "Urdu", "urdu" to "Urdu", "ger" to "German", "deu" to "German", "german" to "German",
            "fre" to "French", "fra" to "French", "french" to "French", "spa" to "Spanish", "spanish" to "Spanish",
            "ita" to "Italian", "italian" to "Italian", "jpn" to "Japanese", "jap" to "Japanese", "japanese" to "Japanese",
            "kor" to "Korean", "korean" to "Korean", "chi" to "Chinese", "chinese" to "Chinese",
            "ara" to "Arabic", "arabic" to "Arabic", "rus" to "Russian", "russian" to "Russian",
        )

        private fun rx(p: String) = Regex("(?<![a-z0-9])(?:$p)(?![a-z0-9])", RegexOption.IGNORE_CASE)
        private val year = rx("(?:19|20)\\d\\d")
        private val ids = Regex("[\\[{](?:tmdb|imdb|tvdb)(?:id)?[-=][^\\]}]*[\\]}]", RegexOption.IGNORE_CASE)
        private val start = rx("2160p|1080[pi]|720p|576p|480p|360p|4k|uhd|web[ ._-]?dl|web[ ._-]?rip|blu[ ._-]?ray|b[rd][ ._-]?rip|hd[ ._-]?rip|hdtv|dvd[ ._-]?rip|x26[45]|h[ ._]?26[45]|hevc|av1")
        private val episode = rx("s\\d{1,2}[ ._-]?e\\d{1,3}")

        private val pictures = listOf(
            "2160p|4k|uhd" to "4K", "1080[pi]" to "1080p", "720p" to "720p", "576p" to "576p", "480p" to "480p", "360p" to "360p",
        ).map { rx(it.first) to it.second }
        private val dynamic = listOf(
            "dv|dovi|dolby[ ._-]?vision" to "Dolby Vision", "hdr10(?:\\+|plus)" to "HDR10+", "hdr10(?!\\+)" to "HDR10", "hdr(?!10)" to "HDR", "hlg" to "HLG",
        ).map { Regex("(?<![a-z0-9])(?:${it.first})(?![a-z0-9])", RegexOption.IGNORE_CASE) to it.second }
        private val sources = listOf(
            "remux" to "Remux", "blu[ ._-]?ray|b[rd][ ._-]?rip" to "BluRay", "web[ ._-]?dl" to "WEB-DL", "web[ ._-]?rip" to "WEBRip", "hd[ ._-]?rip" to "HDRip",
            "hdtv(?:rip)?" to "HDTV", "dvd[ ._-]?rip" to "DVDRip", "hdcam|cam(?:rip)?|hdts|telesync|predvd(?:rip)?|hdtc" to "CAM",
        ).map { rx(it.first) to it.second }
        private val codecs = listOf("hevc|[hx][ ._]?265" to "HEVC", "avc|[hx][ ._]?264" to "H.264", "av1" to "AV1").map { rx(it.first) to it.second }
        private val depth = rx("10[ ._-]?bit")
        private val sounds = listOf("atmos" to "Atmos", "true[ ._-]?hd" to "TrueHD", "dts(?:[ ._-]?hd)?(?:[ ._-]?ma)?" to "DTS").map { rx(it.first) to it.second }
        private val channels = listOf("7[ .]1", "5[ .]1").map { Regex("(?<!\\d)$it(?!\\d)") to it.replace("[ .]", ".") }

        fun of(name: String?): FileTags {
            var n = name?.substringAfterLast('/')?.substringAfterLast('\\')?.replace(ids, " ") ?: return NONE
            n = n.replace(Regex("\\.(strm|mkv|mp4|avi|ts|m2ts|webm|mov)$", RegexOption.IGNORE_CASE), "")
            // Only what comes after the title: a film can be called "English Vinglish" or "Tamil Padam"
            val q = start.find(n)
            val after = listOfNotNull(
                year.findAll(n).lastOrNull { q == null || it.range.first < q.range.first }?.range?.last,
                episode.find(n)?.range?.last,
            ).maxOrNull()
            n = when {
                after != null -> n.substring(after + 1)
                q != null -> n.substring(q.range.first)
                else -> return NONE
            }
            fun first(l: List<Pair<Regex, String>>) = l.firstOrNull { it.first.containsMatchIn(n) }?.second
            val quality = buildList {
                first(pictures)?.let { add(it) }
                dynamic.filter { it.first.containsMatchIn(n) }.map { it.second }.take(2).forEach { add(it) }
                first(sources)?.let { add(it) }
                first(codecs)?.let { add(it) }
                if (depth.containsMatchIn(n)) add("10-bit")
                first(sounds)?.let { add(it) }
                first(channels)?.let { add(it) }
            }
            // "Eng Subs" names a subtitle, not the sound
            val words = n.split(Regex("[^A-Za-z0-9]+")).filter { it.isNotEmpty() }.map { it.lowercase() }
            val spoken = words.mapIndexedNotNull { i, w ->
                langs[w]?.takeIf { words.getOrNull(i + 1)?.let { x -> x.startsWith("sub") || x.startsWith("esub") } != true }
            }.distinct()
            return FileTags(quality, spoken)
        }
    }
}
