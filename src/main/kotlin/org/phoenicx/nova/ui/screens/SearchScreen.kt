package org.phoenicx.nova.ui.screens

import org.phoenicx.nova.i18n.tr
import org.phoenicx.nova.ui.components.wrapRowFocus

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.phoenicx.nova.ui.Navigator
import org.phoenicx.nova.ui.Screen
import org.phoenicx.nova.ui.components.CenterMessage
import org.phoenicx.nova.ui.components.NovaTextField
import org.phoenicx.nova.ui.components.PosterCard
import org.phoenicx.nova.ui.components.TopNav
import org.phoenicx.nova.ui.components.api
import org.phoenicx.nova.ui.theme.Lay
import org.phoenicx.nova.ui.theme.UiScale

@Composable
fun SearchScreen(nav: Navigator) {
    var query by remember { mutableStateOf(nav.searchQuery) }
    var results by remember { mutableStateOf(nav.searchResults) }
    var searched by remember { mutableStateOf(nav.searchQuery) }
    var loading by remember { mutableStateOf(false) }
    val fieldRequester = remember { FocusRequester() }
    val gf = org.phoenicx.nova.ui.components.rememberGridFocus(nav, "search", firstOnOpen = false)
    val grid = androidx.compose.foundation.lazy.grid.rememberLazyGridState()

    // Voice: Windows' own voice typing (Win+H) types what you say into the search box
    val canListen = remember { org.phoenicx.nova.search.VoiceSearch.canListen() }
    val listening = false
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    fun startListening() {
        runCatching { fieldRequester.requestFocus() }
        if (!canListen) return
        scope.launch { delay(180); org.phoenicx.nova.search.VoiceSearch.startWindowsVoiceTyping() }
    }
    // Asked by the remote's mic key or the TV assistant
    val ask = org.phoenicx.nova.search.VoiceSearch.pending.value
    val asks = androidx.compose.runtime.rememberCoroutineScope()
    LaunchedEffect(ask) {
        val a = ask ?: return@LaunchedEffect
        // (Taking it changes [ask] and ends this effect: what needs a moment runs beside it)
        org.phoenicx.nova.search.VoiceSearch.pending.value = null
        if (a.query != null) query = a.query
        if (a.listen) asks.launch { delay(150); startListening() }
        // The remote's Search button: to the box, also from among the results
        else if (a.query == null) asks.launch { repeat(4) { delay(150); if (runCatching { fieldRequester.requestFocus() }.isSuccess) return@launch } }
    }

    val fromNav = remember { nav.focusNavOnEnter }
    // Opened fresh: the search box. Back from a title: that result (see GridFocusEffect below).
    LaunchedEffect(Unit) { if (!fromNav && gf.target < 0) { delay(120); runCatching { fieldRequester.requestFocus() } } }
    LaunchedEffect(query) {
        nav.searchQuery = query
        // (A search given up half way doesn't count as one still going on)
        if (query == searched && results.isNotEmpty()) { loading = false; return@LaunchedEffect }   // already showing these
        if (query.trim().length < 2) { loading = false; results = emptyList(); nav.searchResults = emptyList(); return@LaunchedEffect }
        delay(450)
        loading = true
        results = org.phoenicx.nova.data.attempt { api.search(query.trim()) }.getOrDefault(emptyList())
        nav.searchResults = results
        searched = query
        loading = false
    }

    Column(Modifier.fillMaxSize()) {
        TopNav(nav, Screen.Search)
        androidx.compose.foundation.layout.Row(
            Modifier.padding(horizontal = Lay.side),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        ) {
            org.phoenicx.nova.ui.components.PageBack()
            NovaTextField(
                query, { query = it }, label = "",
                placeholder = if (canListen) tr("Search or press the mic…") else tr("Search movies, shows, episodes…"),
                icon = Icons.Outlined.Search,
                imeAction = ImeAction.Search,
                focusRequester = fieldRequester,
                modifier = if (Lay.phone) Modifier.weight(1f) else Modifier.width(620.dp),
            )
            // Voice search button
            if (canListen) {
                androidx.compose.foundation.layout.Spacer(Modifier.width(12.dp))
                org.phoenicx.nova.ui.components.NovaButton(
                    "",
                    androidx.compose.material.icons.Icons.Outlined.Mic, primary = listening,
                ) { startListening() }
            }
        }
        when {
            loading && results.isEmpty() -> org.phoenicx.nova.ui.components.SkeletonGrid()
            query.trim().length >= 2 && results.isEmpty() && !loading && searched == query -> CenterMessage(tr("No results"), tr("Try a different title"))
            results.isEmpty() -> CenterMessage(tr("Find something to watch"), tr("Start typing a title, actor or genre"))
            else -> { val shown = results // (fewer results than before: the old tiles must not look for theirs in the new list)
            LazyVerticalGrid(
                state = grid,
                columns = GridCells.Adaptive(UiScale.posterWidth.dp),
                contentPadding = PaddingValues(start = Lay.side, end = Lay.side, top = 24.dp, bottom = Lay.listBottom(60.dp)),
                horizontalArrangement = Arrangement.spacedBy(if (Lay.phone) 12.dp else 20.dp),
                verticalArrangement = Arrangement.spacedBy(22.dp),
                modifier = Modifier.fillMaxSize().wrapRowFocus(),
            ) {
                items(shown.size, key = { shown[it].id }) { i ->
                    val item = shown[i]
                    PosterCard(item, onClick = { nav.push(Screen.Detail(item.id)) }, width = UiScale.posterWidth, showTitle = true,
                        focusRequester = gf.req(i), onFocused = { gf.focused(i) })
                }
            } }
        }
        org.phoenicx.nova.ui.components.GridFocusEffect(gf, results.isNotEmpty()) { grid.scrollToItem(it.coerceAtMost(results.size - 1)) }
    }
}
