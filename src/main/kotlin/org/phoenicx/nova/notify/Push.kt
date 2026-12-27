package org.phoenicx.nova.notify

import androidx.compose.runtime.mutableIntStateOf
import org.phoenicx.nova.NovaApp

/** Windows gets no pushes (like a TV): PHOENIXA asks the server itself whether something was added */
object Push {
    /** Goes up when titles were added or removed on the server: Home and the library pages then load them */
    val news = mutableIntStateOf(0)

    private var markFor: String? = null
    private var mark: String? = null

    /** Ask the server whether titles were added or removed since the last look */
    suspend fun look() {
        val app = NovaApp.instance
        val who = app.prefs.activeKey ?: return
        val now = runCatching { app.api.libraryMark() }.getOrNull() ?: return // no answer: next time
        if (who != app.prefs.activeKey) return
        val changed = who == markFor && now != mark
        markFor = who; mark = now
        if (changed) news.intValue++
    }
}

/** Kept for the title page: what a notification was about (Windows gets no pushes, so there is never one) */
object NewTitles {
    class Hint(val name: String, val year: Int?, val series: Boolean, val forUser: String? = null)
    val hints = java.util.concurrent.ConcurrentHashMap<String, Hint>()
}
