package org.phoenicx.nova.ui.screens

import org.phoenicx.nova.i18n.tr
import androidx.compose.material.icons.outlined.DownloadForOffline
import org.phoenicx.nova.platform.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.layout
import androidx.compose.ui.zIndex
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Text
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.ui.graphics.Brush
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import org.phoenicx.nova.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.phoenicx.nova.platform.LifecycleResumeEffect
import coil3.compose.AsyncImage
import coil3.request.crossfade
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.phoenicx.nova.NovaApp
import org.phoenicx.nova.data.Item
import org.phoenicx.nova.player.Launcher
import org.phoenicx.nova.ui.Navigator
import org.phoenicx.nova.ui.Screen
import org.phoenicx.nova.ui.components.BackdropLayer
import org.phoenicx.nova.ui.components.CenterMessage
import org.phoenicx.nova.ui.components.EdgeScroll
import org.phoenicx.nova.ui.components.LandscapeCard
import org.phoenicx.nova.ui.components.MetaRow
import org.phoenicx.nova.ui.components.NovaButton
import org.phoenicx.nova.ui.components.PosterCard
import org.phoenicx.nova.ui.components.SectionTitle
import org.phoenicx.nova.ui.components.TopNav
import org.phoenicx.nova.ui.components.api
import org.phoenicx.nova.ui.theme.UiScale
import org.phoenicx.nova.ui.theme.Lay
import org.phoenicx.nova.ui.theme.Nova
import org.phoenicx.nova.ui.theme.NovaType

data class HomeRow(
    val key: String,
    /** "Recently Added": of which library */
    val library: String,
    val items: List<Item>,
    val landscape: Boolean,
    val playOnClick: Boolean,
) {
    /** Made when it's shown, so it follows the language of the app */
    val title: String get() = when (key) {
        "resume" -> tr("Continue Watching")
        "next" -> tr("Next Up")
        "fav" -> tr("My Favorites")
        else -> tr("Recently Added · {0}", library)
    }

    /** "Recently Added": the server sends a new episode or season as just that, so it's shown as its series */
    val latest get() = key.startsWith("latest-")
}

/** Lives for the whole session so Home keeps its place when you come back. */
class HomeState {
    var loaded by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var featured by mutableStateOf<List<Item>>(emptyList())
    var rows by mutableStateOf<List<HomeRow>>(emptyList())
    var heroIndex by mutableIntStateOf(0)
    var heroMode by mutableStateOf(true)
    var focusedRow by mutableIntStateOf(0)
    var lastFocusKey: String? = null
    /** TV: where the page was when a title was opened, for coming back to exactly that */
    var place: Pair<Int, Int>? = null
    val listState = LazyListState()
    val rowStates = mutableMapOf<String, LazyListState>()
    var lastRefresh = 0L

    fun rowState(key: String) = rowStates.getOrPut(key) { LazyListState() }

    /** One load at a time, so an older answer can't overwrite a newer one */
    private val loading = kotlinx.coroutines.sync.Mutex()
    /** The last "something new was added" that Home has loaded */
    var newsSeen = org.phoenicx.nova.notify.Push.news.intValue

    /** Show [new]; a row left at its start stays there, so a title added in front is seen */
    private fun show(new: List<HomeRow>) {
        for (r in new) {
            val st = rowStates[r.key] ?: continue
            val first = rows.firstOrNull { it.key == r.key }?.items?.firstOrNull()?.id
            if (first != r.items.firstOrNull()?.id && st.firstVisibleItemIndex == 0) st.requestScrollToItem(0)
        }
        rows = new
    }

    /** Titles were added or removed on the server: only the Recently Added rows change, everything else stays put */
    suspend fun loadNew() {
        val seen = org.phoenicx.nova.notify.Push.news.intValue
        if (!loaded) return
        loading.lock()
        try {
            coroutineScope {
                val libs = api.libraries()
                libsCache = libs
                val fresh = libs.filter { it.collectionType in setOf("movies", "tvshows", "homevideos", null) }
                    .map { lib -> lib to async { runCatching { api.latest(lib.id) }.getOrNull() } }
                    .mapNotNull { (lib, d) ->
                        val key = "latest-${lib.id}"
                        // (No answer for one library: keep the row it had)
                        val items = d.await() ?: rows.firstOrNull { it.key == key }?.items ?: return@mapNotNull null
                        HomeRow(key, lib.name, items, landscape = false, playOnClick = false)
                    }.filter { it.items.isNotEmpty() }
                show(rows.filter { it.key == "resume" || it.key == "next" } + fresh + rows.filter { it.key == "fav" })
            }
            newsSeen = seen
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
        } finally { loading.unlock() }
    }

    suspend fun load(full: Boolean) {
        loading.lock()
        try { loadRows(full) } finally { loading.unlock() }
    }

    private suspend fun loadRows(full: Boolean) = coroutineScope {
        try {
            error = null
            val resumeD = async { runCatching { api.resume() }.getOrDefault(emptyList()) }
            val nextD = async { runCatching { api.nextUp() }.getOrDefault(emptyList()) }
            if (full || featured.isEmpty()) {
                val featD = async { runCatching { api.featured(12) }.getOrDefault(emptyList()) }
                val libs = api.libraries()
                libsCache = libs
                val video = libs.filter { it.collectionType in setOf("movies", "tvshows", "homevideos", null) }
                val latestD = video.map { lib -> lib to async { runCatching { api.latest(lib.id) }.getOrDefault(emptyList()) } }
                val favD = async { runCatching { api.favorites() }.getOrDefault(emptyList()) }

                val list = mutableListOf<HomeRow>()
                list += HomeRow("resume", "", resumeD.await(), landscape = true, playOnClick = true)
                list += HomeRow("next", "", nextD.await(), landscape = true, playOnClick = true)
                latestD.forEach { (lib, d) ->
                    list += HomeRow("latest-${lib.id}", lib.name, d.await(), landscape = false, playOnClick = false)
                }
                list += HomeRow("fav", "", favD.await(), landscape = false, playOnClick = false)
                featured = featD.await()
                show(list.filter { it.items.isNotEmpty() })
                if (heroIndex >= featured.size) heroIndex = 0
            } else {
                val r = resumeD.await()
                val n = nextD.await()
                val updated = rows.toMutableList()
                fun upsert(key: String, items: List<Item>, pos: Int) {
                    val i = updated.indexOfFirst { it.key == key }
                    if (items.isEmpty()) { if (i >= 0) updated.removeAt(i); return }
                    val row = HomeRow(key, "", items, landscape = true, playOnClick = true)
                    if (i >= 0) updated[i] = row else updated.add(pos.coerceAtMost(updated.size), row)
                }
                upsert("resume", r, 0)
                upsert("next", n, if (updated.firstOrNull()?.key == "resume") 1 else 0)
                // The other rows: fresh watched ticks and progress, and the current favourites
                runCatching {
                    val others = updated.filter { it.key != "resume" && it.key != "next" && it.key != "fav" }
                    val fresh = api.itemsByIds(others.flatMap { row -> row.items.map { it.id } }.take(300)).associateBy { it.id }
                    for (i in updated.indices) {
                        val row = updated[i]
                        if (row.key == "resume" || row.key == "next" || row.key == "fav") continue
                        updated[i] = row.copy(items = row.items.map { fresh[it.id] ?: it })
                    }
                }
                runCatching { api.favorites() }.onSuccess { favs ->
                    val i = updated.indexOfFirst { it.key == "fav" }
                    when {
                        favs.isEmpty() -> if (i >= 0) updated.removeAt(i)
                        i >= 0 -> updated[i] = updated[i].copy(items = favs)
                        else -> updated.add(HomeRow("fav", "", favs, landscape = false, playOnClick = false))
                    }
                }
                show(updated)
            }
            loaded = true
            lastRefresh = System.currentTimeMillis()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e // (left Home while it was loading: not an error, it loads again on coming back)
        } catch (e: Exception) {
            if (!loaded) error = e.message ?: tr("Couldn't reach your server")
        }
        Unit
    }

    /** null: not answered yet */
    var libsCache: List<org.phoenicx.nova.data.Library>? = null
}


private const val HERO_INTERVAL_MS = 10000

@Composable
fun HomeScreen(nav: Navigator, state: HomeState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val fromNav = remember { nav.focusNavOnEnter }

    LaunchedEffect(Unit) {
        if (!state.loaded) {
            state.load(full = true)
            state.libsCache?.let { nav.showLibraries(it) }
        }
        // Search & Add: only when the server has the Torvia plugin and this user may use it
        nav.refreshTorvia()
        // Android TV: keep the TV home screen's "Continue watching" row up to date
        org.phoenicx.nova.tv.WatchNext.sync(context)
    }
    LifecycleResumeEffect(Unit) {
        val job = if (state.loaded && System.currentTimeMillis() - state.lastRefresh > 4000) {
            // Again a moment later, once the server has the position the player sent while closing
            scope.launch { state.load(full = false); delay(2500); state.load(full = false) }
        } else null
        onPauseOrDispose { job?.cancel() }
    }
    // A notification says something was added or removed: show it at once (also when Home was closed at that moment)
    val news = org.phoenicx.nova.notify.Push.news.intValue
    LaunchedEffect(news, state.loaded) {
        if (state.loaded && news != state.newsSeen) {
            state.loadNew()
            state.libsCache?.let { nav.showLibraries(it) }
        }
    }
    // The server has just got a newer position: show it in Continue watching
    val saved = org.phoenicx.nova.data.WatchPosition.version
    val savedAtOpen = remember { saved }
    LaunchedEffect(saved) { if (saved != savedAtOpen && state.loaded) state.load(full = false) }

    if (!state.loaded) {
        Column(Modifier.fillMaxSize()) {
            TopNav(nav, Screen.Home)
            if (state.error != null) {
                CenterMessage(tr("Can't reach the server"), state.error) {
                    NovaButton(tr("Try again"), primary = true, onClick = { scope.launch { state.load(true); state.libsCache?.let { nav.showLibraries(it) } } })
                    // No internet (travelling)? Your downloads still play
                    if (!NovaApp.instance.isTv && org.phoenicx.nova.download.Downloads.mine().any { it.done && !org.phoenicx.nova.download.Downloads.removedByAndroid(it) }) {
                        androidx.compose.foundation.layout.Spacer(Modifier.size(12.dp))
                        NovaButton(tr("Watch downloads"), Icons.Outlined.DownloadForOffline) { nav.push(Screen.Downloads) }
                    }
                }
            } else org.phoenicx.nova.ui.components.SkeletonHome()
        }
        return
    }

    val heroRequester = remember { FocusRequester() }
    val syncRequester = remember { FocusRequester() }
    val cardRequester = remember { FocusRequester() }
    val featured = state.featured
    val heroItem = featured.getOrNull(state.heroIndex)
    // true while focus is on the banner buttons or the top bar
    var heroArea by remember { mutableStateOf(state.heroMode) }

    fun goToHero() {
        scope.launch {
            state.listState.scrollToItem(0)
            delay(30)
            runCatching { heroRequester.requestFocus() }
        }
    }

    // Auto-rotate the banner, only while you're up in the banner area
    val slideProgress = remember { Animatable(0f) }
    var interactions by remember { mutableIntStateOf(0) }
    LaunchedEffect(state.heroIndex, heroArea, featured.size, interactions) {
        slideProgress.snapTo(0f)
        if (!heroArea || featured.size < 2 || !NovaApp.instance.prefs.heroAutoRotate) return@LaunchedEffect
        slideProgress.animateTo(1f, tween(HERO_INTERVAL_MS, easing = LinearEasing))
        state.heroIndex = (state.heroIndex + 1) % featured.size
    }

    BackHandler(enabled = !heroArea) {
        heroArea = true
        state.heroMode = true
        goToHero()
    }

    // Phones and tablets: Watch together (SyncPlay), small, top right of the banner (TV has it in the top bar)
    val WatchTogether: @Composable (Modifier) -> Unit = { at ->
        // (Windows, wide window: it's in the top bar, as on TV)
        if (!NovaApp.instance.isTv && (Lay.phone || !NovaApp.instance.isDesktop)) org.phoenicx.nova.syncplay.SyncPlayButton(
            item = null, compact = true, focusRequester = syncRequester,
            modifier = at
                .padding(top = if (Lay.phone) 10.dp else 14.dp, end = Lay.side)
                .onFocusChanged { if (it.hasFocus) { heroArea = true; state.heroMode = true } }
                .onPreviewKeyEvent { e ->
                    if (e.type == KeyEventType.KeyDown && e.key == Key.DirectionDown) {
                        runCatching { heroRequester.requestFocus() }; true
                    } else false
                },
        )
    }
    var navHeightPx by remember { mutableIntStateOf(0) }
    // Phones and tablets: pull down to reload everything
    org.phoenicx.nova.ui.components.TouchRefresh({ state.load(full = true); state.libsCache?.let { nav.showLibraries(it) }; nav.refreshTorvia() }, Modifier.fillMaxSize()) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val heroH: Dp = if (Lay.phone) (maxHeight * 0.56f - 90.dp).coerceAtLeast(340.dp)
        else (maxHeight - 90.dp - 128.dp).coerceAtLeast(300.dp)
        BackdropLayer(
            heroItem?.let { api.backdrop(it) },
            kenBurns = false,
            dim = if (heroArea) 0f else 0.5f,
            // Phone: the banner artwork scrolls away with the banner instead of staying behind the rows
            // Phone: the picture starts below the top menu (menu first, then the banner)
            modifier = if (!org.phoenicx.nova.NovaApp.instance.isTv) Modifier
                .then(if (Lay.phone) Modifier.padding(top = with(androidx.compose.ui.platform.LocalDensity.current) { navHeightPx.toDp() }) else Modifier)
                .graphicsLayer {
                val list = state.listState
                translationY = if (list.firstVisibleItemIndex == 0) -list.firstVisibleItemScrollOffset.toFloat() else -size.height
            }
                // The slightly enlarged picture must not peek out above the top bar once scrolled away
                .clipToBounds() else Modifier,
        )

        // Festival days: the decoration passes in front of the banner's words and logo (drawn below, after the top bar)
        val fest = org.phoenicx.nova.season.Season.showing()
        val tv = !Lay.phone
        LaunchedEffect(heroItem) { heroItem?.let { org.phoenicx.nova.season.Season.picture = api.backdrop(it) } }
        if (fest != null && heroItem != null) {
            val navH = with(androidx.compose.ui.platform.LocalDensity.current) { navHeightPx.toDp() }
            // The words have no panel now; a soft shade keeps them readable
            if (!tv) Box(
                Modifier.padding(top = navH).fillMaxWidth().height(heroH)
                    .graphicsLayer {
                        translationY = if (state.listState.firstVisibleItemIndex == 0) -state.listState.firstVisibleItemScrollOffset.toFloat() else -size.height
                    }
                    .background(Brush.verticalGradient(0.28f to Color.Transparent, 0.55f to Color.Black.copy(alpha = 0.5f), 1f to Color.Black.copy(alpha = 0.66f)))
            ) else {
                val shade by androidx.compose.animation.core.animateFloatAsState(if (heroArea) 1f else 0f, tween(300), label = "shade")
                Box(
                    Modifier.fillMaxWidth().height(navH + heroH).graphicsLayer { alpha = shade }.background(
                        Brush.horizontalGradient(0f to Color.Black.copy(alpha = 0.66f), 0.46f to Color.Black.copy(alpha = 0.58f), 0.66f to Color.Black.copy(alpha = 0.36f), 0.9f to Color.Transparent)
                    )
                )
            }
        }

        Column(Modifier.fillMaxSize()) {
            // Top bar stays put, always reachable with UP
            // Windows: once the page is scrolled, the top bar sits on a clean, solid strip
            val scrolled = NovaApp.instance.isDesktop && !Lay.phone &&
                (state.listState.firstVisibleItemIndex > 0 || state.listState.firstVisibleItemScrollOffset > 8)
            val barBg by androidx.compose.animation.animateColorAsState(
                if (scrolled) Nova.Bg else Color.Transparent, tween(220), label = "barBg",
            )
            Box(
                Modifier
                    // (In front of the festival decoration: the menu is always clear)
                    .zIndex(2f)
                    .background(barBg)
                    .onSizeChanged { navHeightPx = it.height }
                    .onFocusChanged { if (it.hasFocus) { heroArea = true; state.heroMode = true } }
            ) {
                TopNav(nav, Screen.Home)
            }

            // Takes no room here, and no touch or focus: it is only drawn, over the banner
            if (fest != null && heroItem != null) {
                val atTop by remember { androidx.compose.runtime.derivedStateOf { state.listState.firstVisibleItemIndex == 0 } }
                Box(
                    Modifier.zIndex(1f).layout { m, c ->
                        // TV and tablets: from the very top of the screen, behind the menu; phones: from under the menu
                        val up = if (tv) navHeightPx else 0
                        val p = m.measure(androidx.compose.ui.unit.Constraints.fixed(c.maxWidth, heroH.roundToPx() + up))
                        layout(0, 0) { p.place(0, -up) }
                    }.clipToBounds(),
                ) {
                    org.phoenicx.nova.season.SeasonLayer(
                        fest, on = if (NovaApp.instance.isTv) heroArea else atTop,
                        modifier = Modifier.fillMaxSize().graphicsLayer {
                            if (!NovaApp.instance.isTv) translationY =
                                if (state.listState.firstVisibleItemIndex == 0) -state.listState.firstVisibleItemScrollOffset.toFloat() else -size.height
                        },
                    )
                    // The greeting and "Watch together": in front of it all, moving with the banner
                    Box(
                        Modifier.fillMaxWidth().padding(top = if (tv) with(androidx.compose.ui.platform.LocalDensity.current) { navHeightPx.toDp() } else 0.dp).height(heroH).graphicsLayer {
                            translationY = if (state.listState.firstVisibleItemIndex == 0) -state.listState.firstVisibleItemScrollOffset.toFloat() else -2f * size.height
                        },
                    ) {
                        org.phoenicx.nova.season.SeasonGreeting(
                            fest, Modifier.align(if (Lay.phone) Alignment.TopStart else Alignment.TopEnd)
                                .padding(top = if (Lay.phone) 44.dp else if (NovaApp.instance.isTv) 10.dp else 66.dp, start = Lay.side, end = Lay.side),
                        )
                        WatchTogether(Modifier.align(Alignment.TopEnd))
                    }
                }
            }

            // (The end margin leaves room for the two lines under a poster)
            EdgeScroll(startMargin = 46.dp, endMargin = 60.dp) {
                LazyColumn(
                    state = state.listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .onPreviewKeyEvent { e ->
                            // From the first row, UP always lands cleanly on the banner buttons
                            if (e.type == KeyEventType.KeyDown && e.key == Key.DirectionUp && !heroArea && state.focusedRow == 0) {
                                heroArea = true
                                state.heroMode = true
                                goToHero()
                                true
                            } else false
                        },
                    contentPadding = PaddingValues(bottom = Lay.listBottom(120.dp)),
                ) {
                    item(key = "hero") {
                        if (heroItem != null) {
                          Box(Modifier.fillMaxWidth().height(heroH)) {
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .height(heroH)
                                    .onFocusChanged { if (it.hasFocus) { heroArea = true; state.heroMode = true } }
                                    // Touch: swipe the banner left / right to change the featured title
                                    .pointerInput(featured.size) {
                                        var drag = 0f
                                        detectHorizontalDragGestures(
                                            onDragStart = { drag = 0f },
                                            onHorizontalDrag = { _, dx -> drag += dx },
                                            onDragEnd = {
                                                if (featured.size > 1 && kotlin.math.abs(drag) > 60.dp.toPx()) {
                                                    state.heroIndex = if (drag < 0) (state.heroIndex + 1) % featured.size
                                                    else (state.heroIndex - 1 + featured.size) % featured.size
                                                    interactions++
                                                }
                                            },
                                        )
                                    }
                                    .padding(horizontal = Lay.side),
                                verticalArrangement = Arrangement.Bottom,
                            ) {
                                HeroInfo(heroItem)
                                Spacer(Modifier.height(18.dp))
                                Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                                    var focusedBtn by remember { mutableIntStateOf(0) }
                                    Row(
                                        Modifier.onPreviewKeyEvent { e ->
                                            if (e.type == KeyEventType.KeyDown && e.key == Key.DirectionUp && !NovaApp.instance.isTv) {
                                                // UP from the banner buttons: the Watch together button (then the top bar)
                                                return@onPreviewKeyEvent runCatching { syncRequester.requestFocus() }.isSuccess
                                            }
                                            if (e.type != KeyEventType.KeyDown || featured.size < 2) return@onPreviewKeyEvent false
                                            when {
                                                e.key == Key.DirectionLeft && focusedBtn == 0 -> {
                                                    state.heroIndex = (state.heroIndex - 1 + featured.size) % featured.size
                                                    interactions++; true
                                                }
                                                e.key == Key.DirectionRight && focusedBtn == 2 -> {
                                                    state.heroIndex = (state.heroIndex + 1) % featured.size
                                                    interactions++; true
                                                }
                                                else -> false
                                            }
                                        },
                                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                                    ) {
                                        val resume = heroItem.playbackPositionTicks > 0 && !heroItem.played
                                        NovaButton(
                                            if (resume) tr("Resume") else tr("Play"), Icons.Filled.PlayArrow, primary = true,
                                            focusRequester = heroRequester, onFocused = { focusedBtn = 0 },
                                        ) { Launcher.play(context, scope, heroItem) }
                                        NovaButton(tr("More Info"), Icons.Outlined.Info, onFocused = { focusedBtn = 1 }) {
                                            nav.push(Screen.Detail(heroItem.id))
                                        }
                                        var fav by remember(heroItem.id) { mutableStateOf(heroItem.isFavorite) }
                                        NovaButton("", if (fav) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, onFocused = { focusedBtn = 2 }) {
                                            fav = !fav
                                            scope.launch { runCatching { api.setFavorite(heroItem.id, fav) } }
                                        }
                                    }
                                    // Windows: ◀ ▶ buttons and clickable dots to change the featured title yourself
                                    val desk = NovaApp.instance.isDesktop && featured.size > 1
                                    val prev: () -> Unit = { state.heroIndex = (state.heroIndex - 1 + featured.size) % featured.size; interactions++ }
                                    val next: () -> Unit = { state.heroIndex = (state.heroIndex + 1) % featured.size; interactions++ }
                                    val pick: (Int) -> Unit = { i -> state.heroIndex = i; interactions++ }
                                    if (!Lay.phone) {
                                        Spacer(Modifier.weight(1f))
                                        if (desk) HeroArrow(false, prev)
                                        SlideIndicator(featured.size, state.heroIndex, slideProgress.value, if (desk) pick else null)
                                        if (desk) HeroArrow(true, next)
                                    }
                                }
                                if (Lay.phone) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        val desk = NovaApp.instance.isDesktop && featured.size > 1
                                        if (desk) HeroArrow(false) { state.heroIndex = (state.heroIndex - 1 + featured.size) % featured.size; interactions++ }
                                        SlideIndicator(featured.size, state.heroIndex, slideProgress.value,
                                            if (desk) ({ i -> state.heroIndex = i; interactions++ }) else null)
                                        if (desk) HeroArrow(true) { state.heroIndex = (state.heroIndex + 1) % featured.size; interactions++ }
                                    }
                                    Spacer(Modifier.height(8.dp))
                                }
                            }
                            // (On festival days it is drawn with the greeting, in front of the decoration)
                            if (fest == null) WatchTogether(Modifier.align(Alignment.TopEnd))
                          }
                        } else {
                            Spacer(Modifier.height(24.dp))
                        }
                    }
                    itemsIndexed(state.rows, key = { _, r -> r.key }) { rowIndex, row ->
                        ContentRow(
                            row = row,
                            rowIndex = rowIndex,
                            state = state,
                            cardRequester = cardRequester,
                            onRowFocused = { heroArea = false; state.heroMode = false },
                            onClick = { item ->
                                state.place = state.listState.run { firstVisibleItemIndex to firstVisibleItemScrollOffset }
                                if (row.playOnClick) Launcher.play(context, scope, item)
                                else nav.push(Screen.Detail(item.shownSeriesId?.takeIf { row.latest } ?: item.id))
                            },
                        )
                    }
                }
            }
        }
    }
    }

    // Restore focus when coming back to Home (the top bar handles it when opened from the top bar)
    LaunchedEffect(Unit) {
        if (fromNav) return@LaunchedEffect
        delay(80)
        if (state.heroMode || state.lastFocusKey == null) {
            runCatching { heroRequester.requestFocus() }
        } else if (runCatching { cardRequester.requestFocus() }.isFailure) {
            heroArea = true; state.heroMode = true; goToHero()
        } else if (NovaApp.instance.isTv) state.place?.let { (i, offset) ->
            // The highlight alone can leave its row half below the screen
            delay(60)
            state.listState.scrollToItem(i, offset)
        }
    }
}

@Composable
private fun ContentRow(
    row: HomeRow,
    rowIndex: Int,
    state: HomeState,
    cardRequester: FocusRequester,
    onRowFocused: () -> Unit,
    onClick: (Item) -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 4.dp)
            .onFocusChanged { if (it.hasFocus) { state.focusedRow = rowIndex; onRowFocused() } }
    ) {
        SectionTitle(row.title, Modifier.padding(start = Lay.side))
        EdgeScroll(Lay.side, Lay.side) {
            val rowState1 = state.rowState(row.key)
            org.phoenicx.nova.ui.components.DesktopRow(rowState1) {
            LazyRow(
                state = rowState1,
                contentPadding = PaddingValues(horizontal = Lay.side, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(if (row.landscape) 18.dp else 16.dp),
            ) {
                itemsIndexed(row.items, key = { _, it -> it.id }) { _, item ->
                    val key = "${row.key}/${item.id}"
                    val req = if (state.lastFocusKey == key) cardRequester else null
                    val onFocused = {
                        state.lastFocusKey = key
                    }
                    if (row.landscape) {
                        LandscapeCard(item, onClick = { onClick(item) }, width = UiScale.landscapeWidth, focusRequester = req, onFocused = onFocused)
                    } else {
                        PosterCard(item, onClick = { onClick(item) }, width = UiScale.posterWidth, showTitle = true, focusRequester = req, onFocused = onFocused, asSeries = row.latest)
                    }
                }
            }
            }
        }
    }
}

@Composable
private fun HeroInfo(item: Item) {
    AnimatedContent(
        targetState = item,
        transitionSpec = { fadeIn(tween(450)) togetherWith fadeOut(tween(200)) },
        label = "hero",
    ) { it ->
        // The text sits on a dark glass panel (phones, tablets and TVs), so it stays readable on bright pictures
        // (Festival days: no panel, so the decoration passing behind the words is seen)
        val glass = org.phoenicx.nova.season.Season.showing() == null
        val soft = if (glass) null else androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = 0.9f), androidx.compose.ui.geometry.Offset(0f, 1f), 8f)
        Column(Modifier.widthIn(max = 620.dp)) {
            Text(
                if (it.isSeries) tr("✦  FEATURED SERIES") else tr("✦  FEATURED FILM"),
                style = NovaType.Caption, color = Nova.Cyan,
                modifier = if (glass) Modifier.clip(RoundedCornerShape(10.dp)).background(Color.Black.copy(alpha = 0.45f))
                    .padding(horizontal = 10.dp, vertical = 4.dp) else Modifier,
            )
            Spacer(Modifier.height(10.dp))
            TitleOrLogo(it, maxLogoH = if (Lay.phone) 58.dp else 88.dp, maxLogoW = if (Lay.phone) 210.dp else 340.dp, big = true)
            Spacer(Modifier.height(if (glass) 10.dp else 14.dp))
            Column(
                if (glass) Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                    .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.55f), Color.Black.copy(alpha = 0.62f))))
                    .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(16.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                else Modifier
            ) {
                MetaRow(it)
                Spacer(Modifier.height(if (glass) 6.dp else 10.dp))
                Text(
                    it.genres.take(3).joinToString(" • "),
                    style = NovaType.Label.copy(shadow = soft), color = Nova.Text,
                )
                Spacer(Modifier.height(if (glass) 4.dp else 8.dp))
                Text(
                    it.overview, style = NovaType.Body.copy(shadow = soft), color = Color.White.copy(alpha = if (glass) 0.88f else 0.94f),
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun TitleOrLogo(item: Item, maxLogoH: Dp, maxLogoW: Dp, big: Boolean) {
    val logo = api.logo(item)
    var failed by remember(item.id) { mutableStateOf(logo == null) }
    if (!failed) {
        // Every logo is fitted inside the same frame (wide ones shrink, tall ones too), sitting on its bottom-left,
        // so the title never spills over the text around it. A soft shadow keeps light logos readable.
        Box(Modifier.width(maxLogoW).height(maxLogoH), contentAlignment = Alignment.BottomStart) {
        AsyncImage(
            model = coil3.request.ImageRequest.Builder(coil3.compose.LocalPlatformContext.current)
                .data(logo).crossfade(350).build(),
            contentDescription = item.name,
            contentScale = ContentScale.Fit,
            alignment = Alignment.BottomStart,
            onError = { failed = true },
            modifier = Modifier.fillMaxSize()
                .drawWithContent {
                    // Draw a dark, slightly offset copy first: a gentle drop shadow behind the logo
                    translate(left = 0f, top = 2.dp.toPx()) {
                        drawContext.canvas.saveLayer(androidx.compose.ui.geometry.Rect(androidx.compose.ui.geometry.Offset.Zero, size),
                            androidx.compose.ui.graphics.Paint().apply {
                                colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(Color.Black.copy(alpha = 0.45f))
                            })
                        this@drawWithContent.drawContent()
                        drawContext.canvas.restore()
                    }
                    drawContent()
                },
        )
        }
    } else {
        Text(
            if (item.isEpisode) item.seriesName ?: item.name else item.name,
            style = if (big && !Lay.phone) NovaType.Display else NovaType.Title,
            color = Nova.Text, maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SlideIndicator(count: Int, index: Int, progress: Float, onPick: ((Int) -> Unit)? = null) {
    Row(horizontalArrangement = Arrangement.spacedBy(if (onPick != null) 2.dp else 6.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(count.coerceAtMost(12)) { i ->
            val active = i == index
            Box(
                // Windows: a bigger invisible area around each dot, so it's easy to click
                if (onPick != null) Modifier
                    .pointerHoverIcon(androidx.compose.ui.input.pointer.PointerIcon.Hand)
                    .clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null) { onPick(i) }
                    .padding(horizontal = 2.dp, vertical = 10.dp)
                else Modifier
            ) {
            Box(
                Modifier
                    .size(width = if (active) 42.dp else 10.dp, height = 4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color(0x40FFFFFF))
            ) {
                if (active) {
                    Box(
                        Modifier
                            .fillMaxWidth(progress.coerceIn(0.02f, 1f))
                            .height(4.dp)
                            .background(Nova.AccentBrushH)
                    )
                }
            }
            }
        }
    }
}


/** Windows: ◀ / ▶ beside the banner's dots, to go to the previous or next featured title */
@Composable
private fun HeroArrow(right: Boolean, onClick: () -> Unit) {
    org.phoenicx.nova.ui.components.FocusSurface(
        onClick = onClick, shape = androidx.compose.foundation.shape.CircleShape, focusedScale = 1.1f,
        borderWidth = 0.dp, glow = false, modifier = Modifier.padding(horizontal = 8.dp),
    ) { focused ->
        Box(
            Modifier.size(40.dp)
                .background(if (focused) Nova.Focus else Color.Black.copy(alpha = 0.40f), androidx.compose.foundation.shape.CircleShape)
                .border(1.dp, Color.White.copy(alpha = 0.22f), androidx.compose.foundation.shape.CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            androidx.compose.material3.Icon(
                if (right) Icons.AutoMirrored.Filled.KeyboardArrowRight else Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                if (right) "Next" else "Previous", tint = if (focused) Nova.OnFocus else Color.White, modifier = Modifier.size(26.dp),
            )
        }
    }
}
