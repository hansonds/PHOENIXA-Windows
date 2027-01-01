package org.phoenicx.nova.ui.screens

import org.phoenicx.nova.i18n.tr
import org.phoenicx.nova.ui.components.wrapRowFocus

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import org.phoenicx.nova.data.Item
import org.phoenicx.nova.data.Library
import org.phoenicx.nova.ui.Navigator
import org.phoenicx.nova.ui.Screen
import org.phoenicx.nova.ui.components.CenterMessage
import org.phoenicx.nova.ui.components.FocusSurface
import org.phoenicx.nova.ui.components.PosterCard
import org.phoenicx.nova.ui.components.TopNav
import org.phoenicx.nova.ui.components.api
import org.phoenicx.nova.ui.theme.Lay
import org.phoenicx.nova.ui.theme.Nova
import org.phoenicx.nova.ui.theme.NovaType
import org.phoenicx.nova.ui.theme.UiScale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class SortOpt(val label: String, val by: String, val order: String)

private val sorts = listOf(
    SortOpt("Recently Added", "DateCreated,SortName", "Descending"),
    SortOpt("A – Z", "SortName", "Ascending"),
    SortOpt("Top Rated", "CommunityRating,SortName", "Descending"),
    SortOpt("Release Year", "ProductionYear,SortName", "Descending"),
    SortOpt("Random", "Random", "Ascending"),
)

/** The last posters shown for each library, kept while the app runs */
private object LibCache {
    class Entry(val sortIdx: Int, val items: List<Item>, val total: Int, val first: Int, val offset: Int,
                val at: Long = System.currentTimeMillis())
    val map = mutableMapOf<String, Entry>()
}

@Composable
fun LibraryScreen(nav: Navigator, lib: Library) {
    val fromNav = remember { nav.focusNavOnEnter }
    val saved = remember { if (fromNav) null else nav.libraryPos[lib.id] }
    var sortIdx by remember { mutableIntStateOf(saved?.first ?: 0) }
    val restoreRequester = remember { androidx.compose.ui.focus.FocusRequester() }
    // Back: the poster you opened. Opened from the Library page: the first poster. From the top bar: stay up there.
    val restoreTarget = remember { saved?.second ?: if (fromNav) -1 else 0 }
    var restoreIndex by remember { mutableIntStateOf(restoreTarget) }
    // Back from a title: the same posters, at once and in the same place (no reload), so the
    // title page can shrink back into its poster
    val cached = remember { if (saved != null) LibCache.map[lib.id]?.takeIf { it.sortIdx == saved.first && System.currentTimeMillis() - it.at < 30 * 60_000L } else null }
    val useCache = remember { booleanArrayOf(cached != null) }
    var items by remember { mutableStateOf(cached?.items ?: emptyList()) }
    var total by remember { mutableIntStateOf(cached?.total ?: -1) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val grid = rememberLazyGridState(cached?.first ?: 0, cached?.offset ?: 0)
    androidx.compose.runtime.DisposableEffect(lib.id) {
        onDispose {
            if (items.isNotEmpty()) LibCache.map[lib.id] =
                LibCache.Entry(sortIdx, items, total, grid.firstVisibleItemIndex, grid.firstVisibleItemScrollOffset)
        }
    }
    val scope2 = androidx.compose.runtime.rememberCoroutineScope()

    // Each full reload gets a number; answers of an older one (another sort order) are thrown away
    val gen = remember { intArrayOf(0) }
    // How many titles the server has sent so far
    val fetched = remember { intArrayOf(cached?.items?.size ?: 0) }
    suspend fun loadMore(reset: Boolean) {
        if (!reset && (loading || (total >= 0 && fetched[0] >= total))) return
        if (reset) gen[0]++
        val mine = gen[0]
        loading = true
        try {
            val s = sorts[sortIdx]
            val (page, t) = api.libraryItems(lib, s.by, s.order, if (reset) 0 else fetched[0], 60)
            if (mine != gen[0]) return
            fetched[0] = if (reset) page.size else fetched[0] + page.size
            // (Pages can overlap, in random order or when something was just added: show each title once)
            items = (if (reset) page else items + page).distinctBy { it.id }
            total = if (page.isEmpty()) fetched[0] else t
            error = null
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            if (mine == gen[0]) error = e.message
        } finally {
            if (mine == gen[0]) loading = false
        }
    }

    LaunchedEffect(lib.id, sortIdx) {
        if (useCache[0]) {
            useCache[0] = false
            if (restoreIndex >= 0) {
                delay(80)
                runCatching { restoreRequester.requestFocus() }
                restoreIndex = -1
            }
            // Titles added or removed since: load the library again, at the same place
            val st = sorts[sortIdx]
            val nowTotal = runCatching { api.libraryItems(lib, st.by, st.order, 0, 1).second }.getOrNull()
            if (nowTotal != null && nowTotal != total) {
                val keep = grid.firstVisibleItemIndex
                items = emptyList(); total = -1
                loadMore(reset = true)
                while (items.size <= keep && (total < 0 || items.size < total)) {
                    val before = items.size
                    loadMore(reset = false)
                    if (items.size == before) break
                }
                grid.scrollToItem(keep.coerceIn(0, (items.size - 1).coerceAtLeast(0)))
                return@LaunchedEffect
            }
            // Fresh watched ticks and progress, quietly
            runCatching { api.itemsByIds(items.map { it.id }.take(400)) }.onSuccess { list ->
                val fresh = list.associateBy { it.id }
                items = items.map { fresh[it.id] ?: it }
            }
            return@LaunchedEffect
        }
        items = emptyList(); total = -1
        loadMore(reset = true)
        val target = restoreIndex
        if (target > 0) {
            while (items.size <= target && (total < 0 || items.size < total)) {
                val before = items.size
                loadMore(reset = false)
                if (items.size == before) break
            }
        }
        grid.scrollToItem(target.coerceIn(0, (items.size - 1).coerceAtLeast(0)))
        if (target >= 0) {
            delay(80)
            runCatching { restoreRequester.requestFocus() }
            restoreIndex = -1
        }
    }
    // A notification says something was added or removed: show it at once, without losing your place
    val news = org.phoenicx.nova.notify.Push.news.intValue
    val newsAtOpen = remember { news }
    LaunchedEffect(news) {
        val s = sorts[sortIdx]
        if (news == newsAtOpen || s.by == "Random") return@LaunchedEffect // (random order would reshuffle the page)
        repeat(50) { if (loading) delay(100) }
        val mine = ++gen[0]
        loading = true
        try {
            val (page, t) = api.libraryItems(lib, s.by, s.order, 0, fetched[0].coerceAtLeast(60))
            if (mine != gen[0]) return@LaunchedEffect
            val atTop = grid.firstVisibleItemIndex == 0
            fetched[0] = page.size
            items = page.distinctBy { it.id }
            total = t
            error = null
            if (atTop) grid.requestScrollToItem(0)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) { // stays as it was; pulling down tries again
        } finally {
            if (mine == gen[0]) loading = false
        }
    }
    // Coming back to this page (from the player or another app): fresh watched ticks and progress, same place
    var resumedOnce by remember { mutableStateOf(false) }
    org.phoenicx.nova.platform.LifecycleResumeEffect(lib.id) {
        val job = if (resumedOnce && items.isNotEmpty()) scope2.launch {
            runCatching { api.itemsByIds(items.map { it.id }.take(400)) }.onSuccess { list ->
                val fresh = list.associateBy { it.id }
                items = items.map { fresh[it.id] ?: it }
            }
        } else null
        resumedOnce = true
        onPauseOrDispose { job?.cancel() }
    }
    LaunchedEffect(grid) {
        snapshotFlow { grid.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
            .collect { last -> if (last > items.size - 21) loadMore(reset = false) }
    }

    Column(Modifier.fillMaxSize()) {
        TopNav(nav, Screen.Lib(lib))
        PageHeader(lib.name, if (total >= 0) tr("{0} titles", total) else null) {
            sorts.forEachIndexed { i, s ->
                SortChip(tr(s.label), i == sortIdx) { sortIdx = i }
            }
        }
        when {
            items.isEmpty() && error != null -> CenterMessage(tr("Couldn't load library"), error)
            items.isEmpty() && (loading || total < 0) -> org.phoenicx.nova.ui.components.SkeletonGrid()
            items.isEmpty() -> CenterMessage(tr("Nothing here yet"))
            else -> org.phoenicx.nova.ui.components.TouchRefresh({ loadMore(reset = true) }, Modifier.fillMaxSize()) { LazyVerticalGrid(
                state = grid,
                columns = GridCells.Adaptive(UiScale.posterWidth.dp),
                contentPadding = PaddingValues(start = Lay.side, end = Lay.side, top = 18.dp, bottom = Lay.listBottom(60.dp)),
                horizontalArrangement = Arrangement.spacedBy(if (Lay.phone) 12.dp else 20.dp),
                verticalArrangement = Arrangement.spacedBy(22.dp),
                modifier = Modifier.fillMaxSize().wrapRowFocus(),
            ) {
                itemsIndexed(items, key = { _, it -> it.id }) { index, item ->
                    PosterCard(
                        item,
                        onClick = {
                            nav.libraryPos[lib.id] = sortIdx to index
                            nav.push(Screen.Detail(item.id))
                        },
                        width = UiScale.posterWidth,
                        showTitle = true,
                        focusRequester = if (index == restoreTarget) restoreRequester else null,
                    )
                }
            } }
        }
    }
}

/** Page title with filter chips: beside it on TV, below it (scrolling sideways) on phones */
@Composable
fun PageHeader(title: String, subtitle: String?, chips: @Composable () -> Unit) {
    if (Lay.phone) {
        Column(Modifier.padding(bottom = 4.dp)) {
            Row(Modifier.padding(horizontal = Lay.side), verticalAlignment = Alignment.CenterVertically) {
                org.phoenicx.nova.ui.components.PageBack()
                Column {
                    Text(title, style = NovaType.Title, color = Nova.Text)
                    if (subtitle != null) Text(subtitle, style = NovaType.Label, color = Nova.TextFaint)
                }
            }
            Spacer(Modifier.height(10.dp))
            // Scrolls from screen edge to screen edge, so the last chip isn't cut off
            Row(
                Modifier.fillMaxWidth().horizontalScroll(androidx.compose.foundation.rememberScrollState()).padding(horizontal = Lay.side),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) { chips() }
        }
    } else {
        Row(Modifier.padding(start = Lay.side, end = Lay.side, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            org.phoenicx.nova.ui.components.PageBack()
            Column {
                Text(title, style = NovaType.Title, color = Nova.Text)
                if (subtitle != null) Text(subtitle, style = NovaType.Label, color = Nova.TextFaint)
            }
            Spacer(Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { chips() }
        }
    }
}

@Composable
fun SortChip(text: String, selected: Boolean, onClick: () -> Unit) {
    FocusSurface(onClick = onClick, shape = RoundedCornerShape(18.dp), focusedScale = 1.05f, borderWidth = 0.dp, glow = false) { focused ->
        val bg = when {
            focused -> Brush.horizontalGradient(listOf(Nova.Focus, Nova.Focus))
            selected -> Brush.horizontalGradient(listOf(Nova.Cyan.copy(alpha = 0.33f), Nova.Violet.copy(alpha = 0.33f)))
            else -> Brush.horizontalGradient(listOf(Color(0x1FFFFFFF), Color(0x14FFFFFF)))
        }
        Box(
            Modifier.background(bg).border(1.dp, Nova.Stroke, RoundedCornerShape(18.dp))
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Text(text, style = NovaType.Label, color = if (focused) Nova.OnFocus else Nova.Text)
        }
    }
}

