package org.phoenicx.nova.i18n

/**
 * Sentences the Jellyfin server writes itself, in English (activity, names of tasks). Known ones are shown in
 * the app's language; anything else stays as the server wrote it.
 */
object ServerWords {
    /** (Also listed in the translation tool) */
    private val forms = listOf(
        "{0} is online from {1}", "{0} has disconnected from {1}", "{0} is playing {1} on {2}", "{0} has finished playing {1} on {2}",
        "{0} is downloading {1}", "{0} successfully authenticated", "Failed login attempt from {0}", "Password has been changed for user {0}",
        "User {0} has been created", "User {0} has been deleted", "{0} was installed", "{0} was updated", "{0} was uninstalled",
        "Subtitles failed to download from {0} for {1}", "IP address: {0}", "{0} failed", "The server answered {0}",
    )
    private val rules by lazy {
        forms.map { f ->
            val parts = f.split(Regex("""\{\d\}"""))
            Regex("^" + parts.joinToString("(.+)") { Regex.escape(it) } + "$", RegexOption.DOT_MATCHES_ALL) to f
        }
    }

    fun show(text: String): String {
        if (I18n.code == "en" || text.isBlank()) return text
        val whole = tr(text)
        if (whole != text) return whole
        for ((r, f) in rules) r.find(text)?.let { m -> return tr(f, *m.groupValues.drop(1).map { tr(it) }.toTypedArray()) }
        return text
    }

    fun country(code: String, name: String): String =
        if (I18n.code == "en" || code.length != 2) name else java.util.Locale("", code).getDisplayCountry(I18n.locale).ifBlank { name }
}
