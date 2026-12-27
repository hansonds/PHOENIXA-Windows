package org.phoenicx.nova.i18n

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject
import org.phoenicx.nova.NovaApp
import java.util.Locale

/**
 * The words of the app in the chosen language. English texts are the keys; the others live in resources/lang.
 * A text that has no translation is shown in English.
 */
object I18n {
    class Lang(val code: String, val name: String)

    /** In Settings → Language, each under its own name */
    val languages = listOf(
        Lang("en", "English"), Lang("ml", "മലയാളം"), Lang("hi", "हिन्दी"), Lang("ta", "தமிழ்"), Lang("te", "తెలుగు"), Lang("kn", "ಕನ್ನಡ"),
        Lang("de", "Deutsch"), Lang("fr", "Français"), Lang("it", "Italiano"), Lang("es", "Español"), Lang("pt", "Português"),
        Lang("ar", "العربية"), Lang("zh", "中文"), Lang("ja", "日本語"),
    )
    private val codes = languages.map { it.code }

    private class Table(val code: String, val words: Map<String, String>)
    private val loaded = java.util.concurrent.ConcurrentHashMap<String, Map<String, String>>()
    private var now by mutableStateOf(Table("en", emptyMap()))

    /** The language on screen */
    val code: String get() = now.code

    /** For dates and names of languages */
    val locale: Locale get() = if (now.code == "en") Locale.getDefault().takeIf { it.language == "en" } ?: Locale.ENGLISH else Locale.forLanguageTag(now.code)

    /** Clock times: 24 hours where that is usual, AM and PM elsewhere */
    fun clock(): java.text.SimpleDateFormat = when (code) {
        "de", "fr", "it", "es", "pt", "zh", "ja" -> java.text.SimpleDateFormat("HH:mm", Locale.ENGLISH)
        "ar" -> java.text.SimpleDateFormat("h:mm a", locale)
        "en" -> java.text.SimpleDateFormat("h:mm a", Locale.getDefault())
        else -> java.text.SimpleDateFormat("h:mm a", Locale.ENGLISH)
    }

    private fun words(code: String): Map<String, String> = if (code == "en") emptyMap() else loaded.getOrPut(code) {
        runCatching {
            val o = JSONObject(org.phoenicx.nova.platform.asset("lang/$code.json"))
            // (What only the Windows app says is in a file of its own)
            runCatching { JSONObject(org.phoenicx.nova.platform.asset("lang/windows/$code.json")) }.getOrNull()?.let { w -> w.keys().forEach { k -> o.put(k, w.getString(k)) } }
            HashMap<String, String>(o.length() * 2).apply { o.keys().forEach { k -> o.optString(k).takeIf { it.isNotBlank() }?.let { put(k, it) } } }
        }.getOrDefault(emptyMap())
    }

    /** The device's language when PHOENIXA has it (in the order set on the device), or else English */
    fun system(): String = deviceLanguages.firstOrNull { it in codes } ?: "en"

    /** Windows' own display language, then the one of its region settings */
    val deviceLanguages: List<String> by lazy { listOf(Locale.getDefault(Locale.Category.DISPLAY).language, Locale.getDefault().language).distinct() }

    /** Uses what Settings says; called again whenever that, or the device's language, may have changed */
    fun refresh() {
        val c = NovaApp.instance.prefs.language.takeIf { it in codes } ?: system()
        if (c != now.code) now = Table(c, words(c))
    }

    fun choose(code: String) { NovaApp.instance.prefs.language = code; refresh() }

    /** [key] in the language on screen */
    fun text(key: String): String = now.words[key] ?: key

    /** [key] in the language [code] */
    fun text(code: String, key: String): String = if (code == now.code) text(key) else words(code)[key] ?: key

    /** The name of a spoken language, from its English one ("German" → "Deutsch") */
    fun spoken(english: String): String {
        if (now.code == "en") return english
        val c = org.phoenicx.nova.data.Lang.codeOf(english) ?: return text(english)
        return runCatching { Locale.forLanguageTag(c).getDisplayLanguage(locale) }.getOrNull()
            ?.takeIf { it.isNotBlank() && !it.equals(c, true) }?.replaceFirstChar { it.titlecase(locale) } ?: english
    }
}

/** [text] in the language on screen, with {0}, {1}… filled in */
fun tr(text: String, vararg args: Any?): String {
    var s = I18n.text(text)
    args.forEachIndexed { i, a -> s = s.replace("{$i}", a.toString()) }
    return s
}
