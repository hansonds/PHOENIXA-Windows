package org.phoenicx.nova.search

import org.phoenicx.nova.i18n.tr
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.launch
import androidx.compose.material.icons.outlined.Mic

/**
 * Search shortcuts on Windows.
 *
 * - Ctrl+F or / anywhere in PHOENIXA opens PHOENIXA's own Search (like the remote's Search key on a TV).
 * - The mic button on the Search page starts Windows' own voice typing (Win+H), which types what you
 *   say straight into the search box.
 */
object VoiceSearch {
    data class Ask(val query: String?, val listen: Boolean)

    /** A search waiting to be shown (picked up by the Search page) */
    val pending = mutableStateOf<Ask?>(null)

    /** Windows 10 and 11 have voice typing built in */
    fun canListen(@Suppress("UNUSED_PARAMETER") ctx: Any? = null): Boolean = org.phoenicx.nova.platform.Os.isWindows

    /** Opens PHOENIXA's Search */
    fun open(query: String? = null, listen: Boolean = false) {
        pending.value = if (org.phoenicx.nova.NovaApp.instance.api.isLoggedIn)
            Ask(query?.trim()?.takeIf { it.isNotEmpty() }, listen) else null
    }

    /** Starts Windows voice typing (Win+H) for the text box that has the cursor */
    fun startWindowsVoiceTyping() {
        Thread {
            runCatching {
                val r = java.awt.Robot()
                r.keyPress(java.awt.event.KeyEvent.VK_WINDOWS)
                r.keyPress(java.awt.event.KeyEvent.VK_H)
                r.keyRelease(java.awt.event.KeyEvent.VK_H)
                r.keyRelease(java.awt.event.KeyEvent.VK_WINDOWS)
            }
        }.start()
    }
}

/**
 * A mic button for a search box. On Windows it starts voice typing into the box that has the cursor,
 * so [focusBox] is asked to put the cursor in the box first. (Not shown where voice typing isn't available.)
 */
@androidx.compose.runtime.Composable
fun VoiceMicButton(label: String = "", focusBox: () -> Unit = {}, @Suppress("UNUSED_PARAMETER") onHeard: (String) -> Unit = {}) {
    if (!VoiceSearch.canListen()) return
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    org.phoenicx.nova.ui.components.NovaButton(label, androidx.compose.material.icons.Icons.Outlined.Mic) {
        focusBox()
        scope.launch { kotlinx.coroutines.delay(180); VoiceSearch.startWindowsVoiceTyping() }
    }
}

