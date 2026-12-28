package org.phoenicx.nova.ui

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import org.phoenicx.nova.data.Library

sealed class Screen {
    data object Login : Screen()
    /** "Who's watching?" */
    data object Profiles : Screen()
    data object Home : Screen()
    data class Lib(val library: Library) : Screen()
    data object Search : Screen()
    data object Favorites : Screen()
    /** Phones: all libraries on one page */
    data object Libraries : Screen()
    data object Settings : Screen()
    /** Phones: downloads for offline viewing */
    data object Downloads : Screen()
    /** Phones: a remote for the TV */
    data object Remote : Screen()
    /** Settings → IPTV M3U */
    data object Playlists : Screen()
    /** Live TV: the active playlist's groups, and one of them */
    data object LiveTv : Screen()
    data class LiveGroup(val name: String) : Screen()
    /** Settings → Seasonal themes */
    data object Seasons : Screen()
    /** Settings → Dashboard (server admins) */
    data object Dashboard : Screen()
    data class Detail(val itemId: String) : Screen()
    data class Person(val id: String, val name: String) : Screen()

    /** Search & Add (Torvia plugin): search page and "My adds" */
    data object Torvia : Screen()

    /** Search & Add: one movie or show, with its releases */
    data class TorviaTitle(val type: String, val tmdbId: Int, val name: String) : Screen()
}

class Navigator(start: Screen) {
    val stack = mutableStateListOf(start)
    val libraries = mutableStateOf<List<Library>>(emptyList())

    /** The list of libraries has been answered by the server for this person */
    val librariesKnown = mutableStateOf(false)

    fun showLibraries(l: List<Library>) { libraries.value = l; librariesKnown.value = true }

    /** Search & Add status from the server's Torvia plugin; null = not available (button hidden) */
    val torvia = mutableStateOf<org.phoenicx.nova.data.TorviaStatus?>(null)

    /** Server admins get the Dashboard (top bar and Settings); remembered from last time so it shows at once */
    val isAdmin = mutableStateOf(org.phoenicx.nova.NovaApp.instance.prefs.lastAdmin)

    /** Re-reads Search & Add status (after sign-in, and to refresh the daily allowance), and whether you're an admin */
    suspend fun refreshTorvia() {
        org.phoenicx.nova.data.AdminApi(org.phoenicx.nova.NovaApp.instance.api).isAdmin()?.let {
            isAdmin.value = it
            org.phoenicx.nova.NovaApp.instance.prefs.lastAdmin = it
        }
        torvia.value = runCatching { org.phoenicx.nova.data.TorviaApi(org.phoenicx.nova.NovaApp.instance.api).status() }
            .getOrNull()?.takeIf { it.enabled }
    }

    val current: Screen get() = stack.last()

    /** Set when a screen was opened from the top bar, so it keeps focus on the top bar. */
    var focusNavOnEnter = false

    /** Remembers where you were in each library grid: libraryId -> (sortIndex, itemIndex) */
    val libraryPos = mutableMapOf<String, Pair<Int, Int>>()

    /** Last highlighted tile of other grids (Library page, Favorites, Search…), for coming Back */
    val gridPos = mutableMapOf<String, Int>()

    /** Movie / series page: the row and tile you opened (similar, cast, collection), for coming Back */
    val detailPos = mutableMapOf<String, Pair<String, Int>>()

    /** Search and Favorites remember what was on screen while you open a title and come back */
    var searchQuery = ""
    var searchResults: List<org.phoenicx.nova.data.Item> = emptyList()
    var favFilter = 0

    fun push(s: Screen) { stack.add(s) }

    /** The same page for another title, without a step for Back */
    fun replace(old: Screen, new: Screen) {
        val i = stack.lastIndexOf(old)
        if (i >= 0) stack[i] = new
    }

    /** Top-level tabs replace everything above Home. */
    fun tab(s: Screen) {
        focusNavOnEnter = true
        while (stack.size > 1) stack.removeAt(stack.lastIndex)
        if (s != Screen.Home) stack.add(s)
    }

    fun reset(s: Screen) {
        stack.clear(); stack.add(s)
    }

    fun back(): Boolean {
        if (stack.size <= 1) return false
        stack.removeAt(stack.lastIndex)
        return true
    }
}
