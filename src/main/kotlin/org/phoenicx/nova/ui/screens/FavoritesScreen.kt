package org.phoenicx.nova.ui.screens

import org.phoenicx.nova.i18n.tr
import org.phoenicx.nova.ui.components.wrapRowFocus

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.phoenicx.nova.data.Item
import org.phoenicx.nova.ui.Navigator
import org.phoenicx.nova.ui.Screen
import org.phoenicx.nova.ui.components.CenterMessage
import org.phoenicx.nova.ui.components.PosterCard
import org.phoenicx.nova.ui.components.TopNav
import org.phoenicx.nova.ui.components.api
import org.phoenicx.nova.ui.theme.Lay
import org.phoenicx.nova.ui.theme.UiScale

private val filters = listOf(
    "All" to "Movie,Series,Episode",
    "Movies" to "Movie",
    "Shows" to "Series",
    "Episodes" to "Episode",
)

@Composable
fun FavoritesScreen(nav: Navigator) {
    var filter by remember { mutableIntStateOf(nav.favFilter) }
    LaunchedEffect(filter) { nav.favFilter = filter }
    val gf = org.phoenicx.nova.ui.components.rememberGridFocus(nav, "fav")
    val grid = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    var items by remember { mutableStateOf<List<Item>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(filter) {
        items = null
        org.phoenicx.nova.data.attempt { api.favorites(filters[filter].second, 300) }
            .onSuccess { items = it; error = null }
            .onFailure { error = it.message; items = emptyList() }
    }

    Column(Modifier.fillMaxSize()) {
        TopNav(nav, Screen.Favorites)
        PageHeader(tr("Favorites"), items?.let { tr("{0} titles", it.size) }) {
            filters.forEachIndexed { i, f -> SortChip(tr(f.first), i == filter) { filter = i } }
        }
        val list = items
        when {
            list == null -> org.phoenicx.nova.ui.components.SkeletonGrid()
            error != null -> CenterMessage(tr("Couldn't load favorites"), error)
            list.isEmpty() -> CenterMessage(tr("No favorites yet"), tr("Press ♥ on any movie or show to save it here"))
            else -> LazyVerticalGrid(
                state = grid,
                columns = GridCells.Adaptive(UiScale.posterWidth.dp),
                contentPadding = PaddingValues(start = Lay.side, end = Lay.side, top = 18.dp, bottom = Lay.listBottom(60.dp)),
                horizontalArrangement = Arrangement.spacedBy(if (Lay.phone) 12.dp else 20.dp),
                verticalArrangement = Arrangement.spacedBy(22.dp),
                modifier = Modifier.fillMaxSize().wrapRowFocus(),
            ) {
                items(list.size, key = { list[it].id }) { i ->
                    val item = list[i]
                    PosterCard(item, onClick = { nav.push(Screen.Detail(item.id)) }, width = UiScale.posterWidth, showTitle = true,
                        focusRequester = gf.req(i), onFocused = { gf.focused(i) })
                }
            }
        }
        org.phoenicx.nova.ui.components.GridFocusEffect(gf, !list.isNullOrEmpty()) { grid.scrollToItem(it.coerceAtMost((list?.size ?: 1) - 1)) }
    }
}
