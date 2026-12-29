package org.phoenicx.nova.ui.screens

import org.phoenicx.nova.i18n.tr
import org.phoenicx.nova.ui.components.sharedPoster
import androidx.compose.material.icons.outlined.DownloadDone
import androidx.compose.material.icons.outlined.Download
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material.icons.outlined.Theaters
import androidx.compose.material3.Text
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import org.phoenicx.nova.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.phoenicx.nova.platform.LifecycleResumeEffect
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.phoenicx.nova.data.Item
import org.phoenicx.nova.player.Launcher
import org.phoenicx.nova.ui.Navigator
import org.phoenicx.nova.ui.Screen
import org.phoenicx.nova.ui.components.BackdropLayer
import org.phoenicx.nova.ui.components.CenterMessage
import org.phoenicx.nova.ui.components.FocusSurface
import org.phoenicx.nova.ui.components.tvReadMoreKeys
import org.phoenicx.nova.ui.components.toggle
import org.phoenicx.nova.ui.components.OptionSheet
import org.phoenicx.nova.ui.components.SheetOption
import org.phoenicx.nova.data.PlaySelection
import org.phoenicx.nova.data.Lang
import org.phoenicx.nova.ui.components.GlassChip
import org.phoenicx.nova.ui.components.LandscapeCard
import org.phoenicx.nova.ui.components.MetaRow
import org.phoenicx.nova.ui.components.NovaButton
import org.phoenicx.nova.ui.components.PersonCard
import org.phoenicx.nova.ui.components.EdgeScroll
import androidx.compose.foundation.lazy.rememberLazyListState
import org.phoenicx.nova.ui.components.PosterCard
import org.phoenicx.nova.ui.components.ProgressBar
import org.phoenicx.nova.ui.components.SectionTitle
import org.phoenicx.nova.ui.components.api
import org.phoenicx.nova.ui.components.formatRuntime
import org.phoenicx.nova.ui.theme.Lay
import org.phoenicx.nova.ui.theme.Nova
import org.phoenicx.nova.ui.theme.NovaType
import org.phoenicx.nova.ui.theme.UiScale
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DetailScreen(nav: Navigator, itemId: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // Opened by tapping a poster just now: the poster grows into this page (and shrinks back on Back)
    val sharedSlot = remember(itemId) { org.phoenicx.nova.ui.components.SharedPoster.claim(itemId) }
    val storyReq = remember { FocusRequester() }
    var item by remember { mutableStateOf<Item?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    // The notification was for someone else on this phone
    var otherUser by remember { mutableStateOf<String?>(null) }
    var missing by remember { mutableStateOf(false) }
    var opening by remember { mutableStateOf(true) }
    var seasons by remember { mutableStateOf<List<Item>>(emptyList()) }
    var selectedSeason by remember { mutableStateOf<Item?>(null) }
    var episodes by remember { mutableStateOf<List<Item>>(emptyList()) }
    // Goes up on every reload, so the episode list is fetched again too (fresh ticks and progress)
    var refreshTick by remember { mutableIntStateOf(0) }
    var similar by remember { mutableStateOf<List<Item>>(emptyList()) }
    var children by remember { mutableStateOf<List<Item>>(emptyList()) }
    var extras by remember { mutableStateOf<List<Item>>(emptyList()) }
    var nextUp by remember { mutableStateOf<Item?>(null) }
    val playRequester = remember { FocusRequester() }
    val listState = rememberLazyListState()
    // Version / audio / subtitle choices for movies & episodes
    var srcIdx by remember { mutableStateOf(0) }
    var audioSel by remember { mutableStateOf<Int?>(null) }
    var subSel by remember { mutableStateOf<Int?>(null) }
    var sheet by remember { mutableStateOf<String?>(null) }
    var lastSheet by remember { mutableStateOf<String?>(null) }
    val chipRequesters = remember { mapOf("version" to FocusRequester(), "audio" to FocusRequester(), "subs" to FocusRequester()) }
    LaunchedEffect(sheet) {
        if (sheet == null && lastSheet != null) {
            delay(60); runCatching { lastSheet?.let { k -> chipRequesters[k]?.requestFocus() } }
        }
    }
    var focusedOnce by remember { mutableStateOf(false) }
    // Coming Back from a title / person opened on this page: highlight that tile again
    val back = remember { nav.detailPos.remove(itemId) }
    val backReq = remember { FocusRequester() }
    fun backReqFor(row: String, i: Int) = if (back?.first == row && back.second == i) backReq else null
    fun rememberSpot(row: String, i: Int) { nav.detailPos[itemId] = row to i }

    suspend fun load() = coroutineScope {
        try {
            val it = api.item(itemId)
            // A subtitle file added meanwhile gives every track a new number: keep what was chosen
            val old = item?.mediaSources?.getOrNull(srcIdx)?.streams
            val now = it.mediaSources.getOrNull(srcIdx)?.streams
            if (old != null && now != null && old != now) {
                audioSel = org.phoenicx.nova.data.RemoteSubs.renumber(audioSel, old, now)
                subSel = org.phoenicx.nova.data.RemoteSubs.renumber(subSel, old, now)
            }
            // Several versions: start on one this device can play
            if (item == null && it.mediaSources.size > 1) {
                fun heavy(m: org.phoenicx.nova.data.MediaSourceInfo) =
                    m.video?.let { v -> org.phoenicx.nova.player.DeviceProfile.tooHeavy(v.codec, v.width, v.height) } == true
                srcIdx = it.mediaSources.indexOfFirst { m -> !heavy(m) }.coerceAtLeast(0)
            }
            item = it
            error = null
            val simD = async { runCatching { api.similar(itemId) }.getOrDefault(emptyList()) }
            val extD = async { if (it.isCollection) emptyList() else runCatching { api.extras(itemId) }.getOrDefault(emptyList()) }
            if (it.isSeries) {
                val s = runCatching { api.seasons(it.id) }.getOrDefault(emptyList())
                seasons = s
                nextUp = runCatching { api.nextUpForSeries(it.id) }.getOrNull()
                if (selectedSeason == null) {
                    selectedSeason = s.firstOrNull { se -> se.id == nextUp?.seasonId }
                        ?: s.firstOrNull { se -> (se.unplayedCount ?: 0) > 0 } ?: s.firstOrNull()
                }
            }
            if (it.isCollection) children = runCatching { api.children(it.id) }.getOrDefault(emptyList())
            refreshTick++
            similar = if (it.isCollection) emptyList() else simD.await()
            extras = extD.await()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e // the page was left: not an error
        } catch (e: Exception) {
            missing = (e as? org.phoenicx.nova.data.ApiException)?.code in listOf(400, 404)
            error = e.message ?: tr("Couldn't load")
        }
        Unit
    }

    /** Tries again by itself when the connection is still waking up, and finds a title whose id has changed */
    suspend fun open() {
        opening = true
        for (wait in listOf(0L, 1000L, 2500L)) {
            delay(wait)
            load()
            if (item != null || missing) break
        }
        if (item == null && missing) {
            val hint = org.phoenicx.nova.notify.NewTitles.hints[itemId]
            val now = hint?.let { h -> runCatching { api.findTitle(h.name, h.year, h.series) }.getOrNull() }
            if (now != null && now.id != itemId) { nav.replace(Screen.Detail(itemId), Screen.Detail(now.id)); return }
            val me = org.phoenicx.nova.NovaApp.instance.prefs.userName
            otherUser = hint?.forUser?.takeIf { u ->
                u != me && org.phoenicx.nova.NovaApp.instance.prefs.profiles.any { it.userName == u }
            }
            error = otherUser?.let { tr("This notification was for {0}. {1} can't see this title.", it, me) }
                ?: tr("This title isn't on the server any more, or this profile can't see it.")
        }
        opening = false
    }

    LaunchedEffect(itemId) { open() }
    // The server has just got a newer position: show it on the Resume button
    val saved = org.phoenicx.nova.data.WatchPosition.version
    val savedAtOpen = remember { saved }
    LaunchedEffect(saved) { if (saved != savedAtOpen) load() }
    LifecycleResumeEffect(itemId) {
        // refresh progress after returning from the player
        // (again a moment later: the player tells the server its last position while closing)
        val job = if (item != null) scope.launch { load(); delay(2500); load() } else null
        onPauseOrDispose { job?.cancel() }
    }
    LaunchedEffect(selectedSeason?.id, refreshTick) {
        val s = selectedSeason ?: return@LaunchedEffect
        val seriesId = item?.id ?: return@LaunchedEffect
        // Keeps the current list on screen if the reload fails (no flicker, no empty row)
        runCatching { api.episodes(seriesId, s.id) }.onSuccess { episodes = it }
    }
    LaunchedEffect(item != null, similar.size, children.size, extras.size) {
        val cur = item ?: return@LaunchedEffect
        if (focusedOnce) return@LaunchedEffect
        if (back != null) {
            // Wait until that row has loaded, scroll to it, then highlight the tile
            val castOk = cur.people.any { p -> p.type == "Actor" || p.type == "GuestStar" }
            val rows = buildList {
                add("header")
                if (cur.isCollection && children.isNotEmpty()) add("children")
                if (cur.isSeries && seasons.isNotEmpty()) add("seasons")
                if (extras.isNotEmpty()) add("extras")
                if (castOk) add("cast")
                if (similar.isNotEmpty()) add("similar")
            }
            val row = rows.indexOf(back.first)
            if (row < 0) {
                // Not there yet ("More like this" loads a moment later); give up after the page is complete
                if (back.first == "similar" && similar.isEmpty()) { delay(1500); if (similar.isNotEmpty() || focusedOnce) return@LaunchedEffect }
                if (back.first == "extras" && extras.isEmpty()) { delay(1500); if (extras.isNotEmpty() || focusedOnce) return@LaunchedEffect }
            } else {
                runCatching { listState.scrollToItem(row) }
                repeat(6) {
                    delay(80)
                    if (runCatching { backReq.requestFocus() }.isSuccess) { focusedOnce = true; return@LaunchedEffect }
                }
            }
        }
        delay(80); runCatching { playRequester.requestFocus() }; focusedOnce = true
    }

    val it = item
    if (it == null) {
        if (error != null && !opening) CenterMessage(if (missing) tr("Title not found") else tr("Something went wrong"), error) {
            if (otherUser != null) NovaButton(tr("Switch profile"), primary = true, onClick = {
                // Opens again once someone is chosen
                org.phoenicx.nova.MainScreen.pendingOpen.value = itemId
                nav.push(Screen.Profiles)
            })
            else if (missing) NovaButton(tr("Home"), primary = true, onClick = { nav.tab(Screen.Home) })
            else NovaButton(tr("Try again"), primary = true, onClick = { scope.launch { open() } })
        } else org.phoenicx.nova.ui.components.SkeletonDetail()
        return
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val headerH = maxHeight - 96.dp
        BackdropLayer(
            api.backdrop(it) ?: api.landscape(it, 1280), kenBurns = true, dim = 0f,
            // Phone: the picture scrolls up together with the text (and the dark shade under it),
            // so the text never slides over the picture and stays readable
            modifier = if (Lay.phone) Modifier.graphicsLayer {
                translationY = if (listState.firstVisibleItemIndex == 0) -listState.firstVisibleItemScrollOffset.toFloat() else -size.height
            } else Modifier,
            // The tapped poster grows into this picture
            pictureModifier = sharedSlot?.let { slot -> Modifier.sharedPoster(itemId, slot) } ?: Modifier,
        )

        val density = LocalDensity.current
        EdgeScroll(70.dp, 40.dp) {
            LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(bottom = Lay.listBottom(80.dp))) {
                item("header") {
                    // TV: the header fills the screen above the rows. Phone: it starts below the artwork and grows with its content.
                    // (TV: at least the screen height, but it grows if the text is long, so nothing at the bottom gets squashed)
                    Box(Modifier.fillMaxWidth().then(if (Lay.phone) Modifier.padding(top = maxHeight * 0.27f) else Modifier.heightIn(min = headerH))) {
                        Column(
                            Modifier.align(Alignment.BottomStart)
                                .padding(start = Lay.side, end = Lay.side, bottom = 24.dp, top = if (Lay.phone) 0.dp else 32.dp)
                                .widthIn(max = 720.dp)
                        ) {
                            if (it.isEpisode && it.seriesName != null) {
                                Text(it.seriesName.uppercase(), style = NovaType.Caption, color = Nova.Cyan)
                                Spacer(Modifier.height(10.dp))
                            }
                            TitleOrLogo(it, maxLogoH = if (Lay.phone) 66.dp else 110.dp, maxLogoW = if (Lay.phone) 240.dp else 420.dp, big = true)
                            if (it.isEpisode) {
                                Spacer(Modifier.height(8.dp))
                                Text(listOfNotNull(it.episodeLabel, it.name).joinToString("  ·  "), style = NovaType.Section, color = Nova.Text)
                            }
                            Spacer(Modifier.height(16.dp))
                            MetaRow(it, showEpisode = false, showQuality = false)
                            Spacer(Modifier.height(10.dp))
                            org.phoenicx.nova.ui.components.QualityChips(it, source = it.mediaSources.getOrNull(srcIdx))
                            if (it.genres.isNotEmpty()) {
                                Spacer(Modifier.height(12.dp))
                                Row(Modifier.phoneScroll(), horizontalArrangement = Arrangement.spacedBy(8.dp)) { it.genres.take(5).forEach { g -> GlassChip(g) } }
                            }
                            if (Lay.phone) {
                                it.taglines.firstOrNull()?.let { tag ->
                                    Spacer(Modifier.height(14.dp))
                                    Text("“$tag”", style = NovaType.Body.copy(fontSize = 16.sp), color = Nova.Text)
                                }
                                Spacer(Modifier.height(12.dp))
                                // Phone: a small arrow opens the whole story in place (and folds it back)
                                if (Lay.phone) org.phoenicx.nova.ui.components.ExpandableText(it.overview, NovaType.Body, Nova.TextDim, lines = 4)
                                else Text(it.overview, style = NovaType.Body, color = Nova.TextDim, maxLines = 3, overflow = TextOverflow.Ellipsis)

                                val credits = buildList {
                                    it.people.filter { p -> p.type == "Director" }.take(2).map { p -> p.name }.takeIf { l -> l.isNotEmpty() }
                                        ?.let { l -> add(tr("Directed by {0}", l.joinToString(", "))) }
                                    it.studios.firstOrNull()?.let { s -> add(s) }
                                    if (it.runtimeMinutes > 0 && !it.isSeries) {
                                        val remainingMs = (it.runTimeTicks - it.playbackPositionTicks) / 10_000
                                        val ends = org.phoenicx.nova.i18n.I18n.clock().format(Date(System.currentTimeMillis() + remainingMs))
                                        add(tr("Ends at {0}", ends))
                                    }
                                }
                                if (credits.isNotEmpty()) {
                                    Spacer(Modifier.height(12.dp))
                                    Text(credits.joinToString("   ·   "), style = NovaType.Label, color = Nova.TextFaint)
                                }
                            } else {
                                // TV: tagline, story and credits on a dark glass card (readable on any picture).
                                // A long story: the card takes the remote's highlight and OK opens it all.
                                Spacer(Modifier.height(16.dp))
                                StoryCard(it, storyReq)
                            }
                            Spacer(Modifier.height(24.dp))
                            ActionRow(it, nextUp, playRequester,
                                // Watched pressed: show it on the episodes at once, then reload everything from the server
                                onPlayedSet = { v ->
                                    if (it.isSeries) episodes = episodes.map { e -> e.copy(played = v, playbackPositionTicks = 0, playedPercentage = null) }
                                },
                                onReload = { scope.launch { load() } },
                                seasonEpisodes = episodes, seasonName = selectedSeason?.name,
                                // No trailer on the server but one on the web (YouTube): open it there
                                onTrailer = if (extras.none { e -> e.extraType == "Trailer" } && it.remoteTrailers.isNotEmpty()) ({
                                    val url = it.remoteTrailers.first()
                                    if (!org.phoenicx.nova.platform.Os.openUrl(url)) {
                                        org.phoenicx.nova.platform.Toast.show(tr("No app here can open the trailer"))
                                    }
                                }) else null,
                                onFocusRow = { scope.launch { delay(170); listState.animateScrollToItem(0) } }, onPlay = { fromStart ->
                                    val src = it.mediaSources.getOrNull(srcIdx)
                                    val sel = if (!it.isSeries && src != null) PlaySelection(
                                        mediaSourceId = src.id,
                                        audioIndex = audioSel ?: Lang.pickAudio(src.streams, src.defaultAudioIndex, it.seriesId),
                                        subtitleIndex = subSel ?: Lang.pickSubtitle(src.streams, src.defaultSubtitleIndex, it.seriesId),
                                    ) else null
                                    val target = if (it.isCollection) (children.firstOrNull { c -> !c.played } ?: children.firstOrNull()) else (nextUp ?: it)
                                    if (target != null) Launcher.play(context, scope, target, fromStart, if (it.isCollection) null else sel)
                                },
                                onGoSeries = { sid -> nav.push(Screen.Detail(sid)) },
                                onChanged = { changed -> item = changed })
                            val src = it.mediaSources.getOrNull(srcIdx)
                            if (!it.isSeries && src != null) {
                                Spacer(Modifier.height(16.dp))
                                Row(Modifier.phoneScroll(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    if (it.mediaSources.size > 1) {
                                        SelectorChip(tr("VERSION"), src.label, chipRequesters.getValue("version")) {
                                            lastSheet = "version"; sheet = "version"
                                        }
                                    }
                                    val aIdx = audioSel ?: Lang.pickAudio(src.streams, src.defaultAudioIndex, it.seriesId)
                                    val aStream = src.audioStreams.firstOrNull { a -> a.index == aIdx } ?: src.audioStreams.firstOrNull()
                                    if (src.audioStreams.isNotEmpty()) {
                                        SelectorChip(tr("AUDIO"), aStream?.let { a -> Lang.label(a).let { (m, d) -> if (d.isEmpty()) m else "$m · ${d.substringBefore(" · " + tr("Default"))}" } } ?: tr("Default"), chipRequesters.getValue("audio")) {
                                            lastSheet = "audio"; sheet = "audio"
                                        }
                                    }
                                    val sIdx = subSel ?: Lang.pickSubtitle(src.streams, src.defaultSubtitleIndex, it.seriesId)
                                    val sStream = src.subtitleStreams.firstOrNull { x -> x.index == sIdx }
                                    SelectorChip(tr("SUBTITLES"), sStream?.let { x -> Lang.label(x).first } ?: tr("Off"), chipRequesters.getValue("subs")) {
                                        lastSheet = "subs"; sheet = "subs"
                                    }
                                }
                            }
                            if (it.progress > 0f && !it.played && !it.isSeries) {
                                Spacer(Modifier.height(14.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    ProgressBar(it.progress, Modifier.width(240.dp))
                                    Spacer(Modifier.width(12.dp))
                                    val left = ((it.runTimeTicks - it.playbackPositionTicks) / 600_000_000L).toInt()
                                    Text(tr("{0} left", formatRuntime(left)), style = NovaType.Label, color = Nova.TextDim)
                                }
                            }
                        }
                    }
                }

                if (it.isCollection && children.isNotEmpty()) {
                    item("children") {
                        Column(Modifier.padding(top = 8.dp)) {
                            SectionTitle(tr("In this collection · {0}", children.size), Modifier.padding(start = Lay.side))
                            EdgeScroll(Lay.side, Lay.side) {
                                val rowState1 = rememberLazyListState(if (back?.first == "children") (back.second - 1).coerceAtLeast(0) else 0)
                                org.phoenicx.nova.ui.components.DesktopRow(rowState1) {
                                LazyRow(
                                    state = rowState1,
                                    contentPadding = PaddingValues(horizontal = Lay.side, vertical = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                                ) {
                                    val row = children
                                    items(row.size, key = { i -> row[i].id }) { i ->
                                        val c = row[i]
                                        PosterCard(c, onClick = { rememberSpot("children", i); nav.push(Screen.Detail(c.id)) }, width = UiScale.posterWidth, showTitle = true,
                                            focusRequester = backReqFor("children", i))
                                    }
                                }
                                }
                            }
                        }
                    }
                }

                if (it.isSeries && seasons.isNotEmpty()) {
                    item("seasons") {
                        Column {
                            SectionTitle(tr("Episodes"), Modifier.padding(start = Lay.side, top = 8.dp))
                            val rowState2 = androidx.compose.foundation.lazy.rememberLazyListState()
                            org.phoenicx.nova.ui.components.DesktopRow(rowState2) {
                            LazyRow(
                                state = rowState2,
                                contentPadding = PaddingValues(horizontal = Lay.side, vertical = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                items(seasons, key = { s -> s.id }) { s ->
                                    SeasonTab(s.name, s.id == selectedSeason?.id) { selectedSeason = s }
                                }
                            }
                            }
                            EdgeScroll(Lay.side, Lay.side) {
                                val rowState3 = androidx.compose.foundation.lazy.rememberLazyListState()
                                org.phoenicx.nova.ui.components.DesktopRow(rowState3) {
                                LazyRow(
                                    state = rowState3,
                                    contentPadding = PaddingValues(horizontal = Lay.side, vertical = 14.dp),
                                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                                ) {
                                    items(episodes, key = { e -> e.id }) { e ->
                                        Column(Modifier.width((UiScale.landscapeWidth * 1.15f).toInt().dp)) {
                                            LandscapeCard(
                                                e, width = (UiScale.landscapeWidth * 1.15f).toInt(),
                                                subtitle = listOfNotNull(
                                                    e.indexNumber?.let { n -> tr("Episode {0}", n) },
                                                    e.runtimeMinutes.takeIf { m -> m > 0 }?.let(::formatRuntime),
                                                ).joinToString(" · "),
                                                onClick = { Launcher.play(context, scope, e) },
                                            )
                                            Spacer(Modifier.height(10.dp))
                                            Text(e.name, style = NovaType.Label, color = Nova.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(e.overview, style = NovaType.Label.copy(fontSize = 12.sp), color = Nova.TextFaint,
                                                maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                                }
                            }
                        }
                    }
                }

                // Extras: trailers, behind the scenes, deleted scenes… (play right here)
                if (extras.isNotEmpty()) {
                    item("extras") {
                        Column(Modifier.padding(top = 12.dp)) {
                            SectionTitle(tr("Extras · {0}", extras.size), Modifier.padding(start = Lay.side))
                            EdgeScroll(Lay.side, Lay.side) {
                                val rowState4 = rememberLazyListState(if (back?.first == "extras") (back.second - 1).coerceAtLeast(0) else 0)
                                org.phoenicx.nova.ui.components.DesktopRow(rowState4) {
                                LazyRow(
                                    state = rowState4,
                                    contentPadding = PaddingValues(horizontal = Lay.side, vertical = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                                ) {
                                    val row = extras
                                    items(row.size, key = { i -> row[i].id }) { i ->
                                        val e = row[i]
                                        Column(Modifier.width(UiScale.landscapeWidth.dp)) {
                                            LandscapeCard(
                                                e,
                                                onClick = {
                                                    rememberSpot("extras", i)
                                                    org.phoenicx.nova.player.PlayerActivity.start(context, e.id, 0L)
                                                },
                                                focusRequester = backReqFor("extras", i),
                                            )
                                            Spacer(Modifier.height(8.dp))
                                            Text(e.name, style = NovaType.Label.copy(fontSize = 14.sp), color = Nova.Text,
                                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(extraLabel(e.extraType) + (if (e.runTimeTicks > 0) " · " + formatRuntime((e.runTimeTicks / 600_000_000L).toInt().coerceAtLeast(1)) else ""),
                                                style = NovaType.Label.copy(fontSize = 12.sp), color = Nova.TextFaint, maxLines = 1)
                                        }
                                    }
                                }
                                }
                            }
                        }
                    }
                }

                val cast = it.people.filter { p -> p.type == "Actor" || p.type == "GuestStar" }
                if (cast.isNotEmpty()) {
                    item("cast") {
                        Column(Modifier.padding(top = 12.dp)) {
                            SectionTitle(tr("Cast & Crew"), Modifier.padding(start = Lay.side))
                            EdgeScroll(Lay.side, Lay.side) {
                                val people = cast.distinctBy { p -> p.id + p.role }.take(30)
                                val rowState5 = rememberLazyListState(if (back?.first == "cast") (back.second - 1).coerceAtLeast(0) else 0)
                                org.phoenicx.nova.ui.components.DesktopRow(rowState5) {
                                LazyRow(
                                    state = rowState5,
                                    contentPadding = PaddingValues(horizontal = Lay.side, vertical = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                                ) {
                                    items(people.size, key = { i -> people[i].id + people[i].role }) { i ->
                                        val p = people[i]
                                        PersonCard(p, backReqFor("cast", i)) { rememberSpot("cast", i); nav.push(Screen.Person(p.id, p.name)) }
                                    }
                                }
                                }
                            }
                        }
                    }
                }

                if (similar.isNotEmpty()) {
                    item("similar") {
                        Column(Modifier.padding(top = 12.dp)) {
                            SectionTitle(tr("More Like This"), Modifier.padding(start = Lay.side))
                            EdgeScroll(Lay.side, Lay.side) {
                                val rowState6 = rememberLazyListState(if (back?.first == "similar") (back.second - 1).coerceAtLeast(0) else 0)
                                org.phoenicx.nova.ui.components.DesktopRow(rowState6) {
                                LazyRow(
                                    state = rowState6,
                                    contentPadding = PaddingValues(horizontal = Lay.side, vertical = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                                ) {
                                    val row = similar
                                    items(row.size, key = { i -> row[i].id }) { i ->
                                        val s = row[i]
                                        PosterCard(s, onClick = { rememberSpot("similar", i); nav.push(Screen.Detail(s.id)) }, width = UiScale.posterWidth, showTitle = true,
                                            focusRequester = backReqFor("similar", i))
                                    }
                                }
                                }
                            }
                        }
                    }
                }
            }
        }
        // Download menu (phones)
        dlSheet.value?.invoke()
        androidx.compose.runtime.DisposableEffect(Unit) { onDispose { dlSheet.value = null } }
        val cur = item
        val curSrc = cur?.mediaSources?.getOrNull(srcIdx)
        if (sheet != null && cur != null && curSrc != null) {
            when (sheet) {
                "version" -> OptionSheet(
                    tr("Version"),
                    cur.mediaSources.mapIndexed { i, m -> SheetOption(m.label, m.detail, i == srcIdx) },
                    onSelect = { i -> srcIdx = i; audioSel = null; subSel = null; sheet = null },
                    onDismiss = { sheet = null },
                )
                "audio" -> {
                    val list = curSrc.audioStreams
                    val current = audioSel ?: Lang.pickAudio(curSrc.streams, curSrc.defaultAudioIndex, cur.seriesId)
                    OptionSheet(
                        tr("Audio"),
                        list.map { a -> Lang.label(a).let { (m, d) -> SheetOption(m, d, a.index == current) } },
                        onSelect = { i -> audioSel = list[i].index; Lang.rememberAudio(list[i].language, cur.seriesId); sheet = null },
                        onDismiss = { sheet = null },
                    )
                }
                "subs" -> {
                    val list = curSrc.subtitleStreams
                    val current = subSel ?: Lang.pickSubtitle(curSrc.streams, curSrc.defaultSubtitleIndex, cur.seriesId)
                    OptionSheet(
                        tr("Subtitles"),
                        // First: missing your language? Search the internet (server's OpenSubtitles plugin)
                        listOf(SheetOption(tr("🔍  Find subtitles online"), tr("Malayalam, English and more"), false)) +
                            listOf(SheetOption(tr("Off"), "", current == -1)) +
                            list.map { x -> Lang.label(x).let { (m, d) -> SheetOption(m, d, x.index == current) } },
                        onSelect = { i ->
                            if (i == 0) { sheet = "subsearch"; return@OptionSheet }
                            val k = i - 1
                            subSel = if (k == 0) -1 else list[k - 1].index
                            Lang.rememberSubtitle(if (k == 0) null else list[k - 1].language, off = k == 0, seriesId = cur.seriesId)
                            sheet = null
                        },
                        onDismiss = { sheet = null },
                    )
                }
                "subsearch" -> org.phoenicx.nova.ui.components.SubtitleSearchSheet(
                    itemId = cur.id,
                    mediaSourceId = curSrc.id,
                    onAdded = { added ->
                        // Show it in the list and choose it for playback
                        scope.launch { load(); subSel = added.index }
                        Lang.rememberSubtitle(added.language, off = false, seriesId = cur.seriesId)
                        sheet = null
                        org.phoenicx.nova.platform.Toast.show(tr("Subtitles added"))
                    },
                    onDismiss = { sheet = "subs" },
                )
            }
        }
    }
}

/** TV: tagline, story and credits on a dark glass card. A story too long for it makes the card
 *  selectable: OK opens the whole story. */
@Composable
private fun StoryCard(it: Item, requester: FocusRequester) {
    val credits = buildList {
        it.people.filter { p -> p.type == "Director" }.take(2).map { p -> p.name }.takeIf { l -> l.isNotEmpty() }
            ?.let { l -> add(tr("Directed by {0}", l.joinToString(", "))) }
        it.studios.firstOrNull()?.let { s -> add(s) }
        if (it.runtimeMinutes > 0 && !it.isSeries) {
            val remainingMs = (it.runTimeTicks - it.playbackPositionTicks) / 10_000
            val ends = org.phoenicx.nova.i18n.I18n.clock().format(Date(System.currentTimeMillis() + remainingMs))
            add(tr("Ends at {0}", ends))
        }
    }
    val st = org.phoenicx.nova.ui.components.rememberTvReadMore(it.id)
    val scope = rememberCoroutineScope()
    val body: @Composable (Boolean) -> Unit = { focused ->
        Column(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = if (focused) 0.66f else 0.52f), Color.Black.copy(alpha = if (focused) 0.72f else 0.60f))))
                .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(18.dp))
                .padding(horizontal = 18.dp, vertical = 14.dp)
        ) {
            it.taglines.firstOrNull()?.let { tag ->
                Text("“$tag”", style = NovaType.Body.copy(fontSize = 16.sp), color = Color.White)
                Spacer(Modifier.height(8.dp))
            }
            // The story opens right here: OK unfolds it, ▲ ▼ scroll it, OK folds it again
            if (it.overview.isNotBlank()) org.phoenicx.nova.ui.components.TvReadMoreText(
                st, it.overview, NovaType.Body, Color.White.copy(alpha = 0.90f), lines = 4,
                maxOpenHeight = (org.phoenicx.nova.platform.screenHeightDp() * 0.42f).dp, focused = focused,
            )
            if (credits.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Text(credits.joinToString("   ·   "), style = NovaType.Label, color = Color.White.copy(alpha = 0.60f))
            }
        }
    }
    if (it.overview.isBlank() && it.taglines.isEmpty() && credits.isEmpty()) return
    if (st.overflows || st.open) org.phoenicx.nova.ui.components.FocusSurface(
        onClick = { scope.launch { st.toggle() } },
        modifier = Modifier.fillMaxWidth().tvReadMoreKeys(st),
        shape = RoundedCornerShape(18.dp), focusedScale = 1.02f, focusRequester = requester,
    ) { focused -> body(focused) }
    else body(false)
}

@Composable
private fun SelectorChip(caption: String, value: String, requester: FocusRequester, onClick: () -> Unit) {
    FocusSurface(onClick = onClick, shape = RoundedCornerShape(14.dp), focusedScale = 1.04f, borderWidth = 0.dp, glow = false, focusRequester = requester) { focused ->
        Column(
            Modifier
                .widthIn(min = 150.dp, max = 300.dp)
                .background(if (focused) Nova.Focus else Color(0x1FFFFFFF))
                .border(1.dp, if (focused) Color.Transparent else Nova.Stroke, RoundedCornerShape(14.dp))
                .padding(horizontal = 16.dp, vertical = 9.dp)
        ) {
            Text(caption, style = NovaType.Caption.copy(fontSize = 10.sp), color = if (focused) Color(0xFF4A5068) else Nova.TextFaint)
            Text(
                "$value  ▾", style = NovaType.Label.copy(fontSize = 14.sp), maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = if (focused) Nova.OnFocus else Nova.Text,
            )
        }
    }
}

@Composable
private fun ActionRow(
    item: Item,
    nextUp: Item?,
    playRequester: FocusRequester,
    onPlay: (fromStart: Boolean) -> Unit,
    onGoSeries: (String) -> Unit,
    onChanged: (Item) -> Unit,
    onFocusRow: () -> Unit = {},
    onTrailer: (() -> Unit)? = null,
    seasonEpisodes: List<Item> = emptyList(),
    seasonName: String? = null,
    onPlayedSet: (Boolean) -> Unit = {},
    onReload: () -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    // Windows (wide window): named buttons in a wrapping row, like the TV
    val tv = org.phoenicx.nova.NovaApp.instance.isTv || (org.phoenicx.nova.NovaApp.instance.isDesktop && !Lay.phone)
    // TV: the buttons stay inside the page and move to a second line if they don't fit (never cut or squeezed)
    // Phones: one line that slides sideways
    val rowMod = Modifier.onFocusChanged { f -> if (f.hasFocus) onFocusRow() }
    @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
    val container: @Composable (@Composable () -> Unit) -> Unit = { content ->
        if (tv) androidx.compose.foundation.layout.FlowRow(
            rowMod,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) { content() }
        else Row(rowMod.phoneScroll(), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) { content() }
    }
    container {
        val label = when {
            item.isSeries && nextUp != null -> {
                val resume = nextUp.playbackPositionTicks > 0
                (if (resume) tr("Resume") + " " else tr("Play") + " ") + (nextUp.episodeLabel ?: "")
            }
            item.isSeries -> tr("Play")
            item.playbackPositionTicks > 0 && !item.played -> tr("Resume")
            else -> tr("Play")
        }
        NovaButton(label.trim(), Icons.Filled.PlayArrow, primary = true, focusRequester = playRequester, compact = tv) { onPlay(false) }
        if (!item.isSeries && item.playbackPositionTicks > 0 && !item.played) {
            NovaButton(tr("From Start"), Icons.Outlined.Replay, compact = tv) { onPlay(true) }
        }
        // TV: every button has its name; phones: icons only (except Play) to fit the screen
        if (onTrailer != null) NovaButton(if (tv) tr("Trailer") else "", Icons.Outlined.Theaters, compact = tv) { onTrailer() }
        // SyncPlay: watch this with other people on the server, in sync
        org.phoenicx.nova.syncplay.SyncPlayButton(item, iconOnly = true, showLabel = tv)
        // Phones and tablets: save it to watch without internet
        if (!org.phoenicx.nova.NovaApp.instance.isTv && !item.isCollection) DownloadButton(item, nextUp, seasonEpisodes, seasonName)
        if (item.isEpisode && item.seriesId != null) {
            NovaButton(tr("Go to Series"), Icons.Outlined.Tv, compact = tv) { onGoSeries(item.seriesId) }
        }
        NovaButton(if (tv) tr("Watched") else "", if (item.played) Icons.Filled.CheckCircle else Icons.Outlined.CheckCircle, compact = tv) {
            val v = !item.played
            onChanged(item.copy(played = v, playbackPositionTicks = if (v) 0 else item.playbackPositionTicks, playedPercentage = null))
            onPlayedSet(v)
            scope.launch { runCatching { api.setPlayed(item.id, v) }; onReload() }
        }
        NovaButton(if (tv) tr("Favourite") else "", if (item.isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, compact = tv) {
            val v = !item.isFavorite
            onChanged(item.copy(isFavorite = v))
            scope.launch { runCatching { api.setFavorite(item.id, v) } }
        }
    }
}

@Composable
private fun SeasonTab(name: String, selected: Boolean, onClick: () -> Unit) {
    FocusSurface(onClick = onClick, shape = RoundedCornerShape(20.dp), focusedScale = 1.05f, borderWidth = 0.dp, glow = false,
        onFocused = onClick) { focused ->
        val bg = when {
            focused -> Brush.horizontalGradient(listOf(Nova.Focus, Nova.Focus))
            selected -> Brush.horizontalGradient(listOf(Nova.Cyan.copy(alpha = 0.33f), Nova.Violet.copy(alpha = 0.33f)))
            else -> Brush.horizontalGradient(listOf(Color(0x1FFFFFFF), Color(0x14FFFFFF)))
        }
        Box(
            Modifier.background(bg).border(1.dp, if (selected && !focused) Nova.Cyan.copy(alpha = 0.5f) else Nova.Stroke, RoundedCornerShape(20.dp))
                .padding(horizontal = 18.dp, vertical = 9.dp)
        ) {
            Text(name, style = NovaType.Button, color = if (focused) Nova.OnFocus else Nova.Text)
        }
    }
}

/** Phones: rows of buttons / chips that don't fit slide sideways */
@Composable
private fun Modifier.phoneScroll(): Modifier =
    if (Lay.phone) this.horizontalScroll(androidx.compose.foundation.rememberScrollState()) else this

/** Friendly name for a kind of extra */
private fun extraLabel(type: String?) = when (type) {
    "Trailer" -> tr("Trailer")
    "BehindTheScenes" -> tr("Behind the scenes")
    "DeletedScene" -> tr("Deleted scene")
    "Featurette" -> tr("Featurette")
    "Interview" -> tr("Interview")
    "Scene" -> tr("Scene")
    "Sample" -> tr("Sample")
    "Short" -> tr("Short")
    "Clip" -> tr("Clip")
    else -> tr("Extra")
}

/** The Download menu is drawn over the whole page (not inside the button row) */
private val dlSheet = mutableStateOf<(@Composable () -> Unit)?>(null)

/** Download for offline viewing: shows progress, "Downloaded", or offers the next episode / the season for a show */
@Composable
private fun DownloadButton(item: Item, nextUp: Item?, seasonEpisodes: List<Item>, seasonName: String?) {
    val context = LocalContext.current
    @Suppress("UNUSED_VARIABLE") val all by org.phoenicx.nova.download.Downloads.all
    var busy by remember { mutableStateOf(false) }
    fun toast(msg: String) = org.phoenicx.nova.platform.Toast.show(msg, long = true)
    fun start(list: List<Item>) {
        busy = true
        // Goes on when this page is closed, so a whole season is really queued
        org.phoenicx.nova.download.Downloads.scope.launch {
            for (e in list) {
                val err = org.phoenicx.nova.download.Downloads.start(e, null)
                if (err != null) { toast(err); break }
            }
            busy = false
        }
    }
    val close = { dlSheet.value = null }

    if (item.isSeries) {
        NovaButton(if (busy) "…" else "", Icons.Outlined.Download) {
            if (busy) return@NovaButton
            val todo = seasonEpisodes.filter { e -> org.phoenicx.nova.download.Downloads.get(e.id) == null }
            val opts = buildList {
                if (nextUp != null && org.phoenicx.nova.download.Downloads.get(nextUp.id) == null) {
                    add(SheetOption(tr("Next episode"), listOfNotNull(nextUp.episodeLabel, nextUp.name).joinToString(" · "), false) to listOf(nextUp))
                }
                if (todo.isNotEmpty()) {
                    add(SheetOption(tr("All of {0}", seasonName ?: tr("this season")), tr("{0} episodes, one after another", todo.size), false) to todo)
                }
                if (isEmpty()) add(SheetOption(tr("Already downloaded"), tr("See them in Settings → Downloads"), false) to emptyList())
            }
            dlSheet.value = {
                OptionSheet(
                    title = tr("Download"),
                    options = opts.map { it.first },
                    onSelect = { i -> close(); opts[i].second.takeIf { it.isNotEmpty() }?.let { start(it) } },
                    onDismiss = close,
                )
            }
        }
        return
    }

    val rec = org.phoenicx.nova.download.Downloads.get(item.id)
    // Just the icon; the percentage while it downloads
    val label = when {
        busy -> "…"
        rec == null || rec.done -> ""
        rec.state == "failed" -> "!"
        rec.state == "downloading" -> "${rec.percent}%"
        else -> "…"
    }
    NovaButton(label, if (rec?.done == true && !org.phoenicx.nova.download.Downloads.removedByAndroid(rec)) Icons.Outlined.DownloadDone else Icons.Outlined.Download) {
        if (busy) return@NovaButton
        if (rec == null) { start(listOf(item)); return@NovaButton }
        val removed = org.phoenicx.nova.download.Downloads.removedByAndroid(rec)
        val opts = buildList {
            if (removed) add(tr("Download again") to "retry")
            else if (rec.done) add(tr("Play offline") to "play")
            if (rec.state == "failed") add(tr("Try again") to "retry")
            add((if (rec.done) tr("Delete download") else tr("Stop and delete")) to "delete")
        }
        dlSheet.value = {
            OptionSheet(
                title = rec.name,
                options = opts.map { (l, k) ->
                    SheetOption(l, when (k) {
                        "delete" -> if (rec.doneBytes > 0 && !removed) tr("Frees {0}", org.phoenicx.nova.download.formatSize(rec.doneBytes)) else ""
                        "retry" -> if (removed) tr("The downloaded file is missing from this PC") else rec.error?.let { org.phoenicx.nova.i18n.ServerWords.show(it) } ?: ""
                        else -> tr("No internet needed")
                    }, false)
                },
                onSelect = { i ->
                    close()
                    when (opts[i].second) {
                        "play" -> org.phoenicx.nova.player.PlayerActivity.startLocal(context, rec.id)
                        "retry" -> org.phoenicx.nova.download.Downloads.retry(rec.id)
                        "delete" -> org.phoenicx.nova.download.Downloads.delete(rec.id)
                    }
                },
                onDismiss = close,
            )
        }
    }
}
