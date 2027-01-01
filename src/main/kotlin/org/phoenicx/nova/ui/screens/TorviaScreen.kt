package org.phoenicx.nova.ui.screens

import org.phoenicx.nova.i18n.tr
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.ime
import org.phoenicx.nova.data.attempt
import org.phoenicx.nova.ui.components.wrapRowFocus

import org.phoenicx.nova.platform.BackHandler
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Link
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.phoenicx.nova.data.ReleaseFilter
import org.phoenicx.nova.data.TorviaAdd
import org.phoenicx.nova.data.TorviaAdds
import org.phoenicx.nova.data.TorviaApi
import org.phoenicx.nova.data.TorviaDetails
import org.phoenicx.nova.data.TorviaRelease
import org.phoenicx.nova.data.TorviaTitle
import org.phoenicx.nova.ui.Navigator
import org.phoenicx.nova.ui.Screen
import org.phoenicx.nova.ui.components.CenterMessage
import org.phoenicx.nova.ui.components.FocusSurface
import org.phoenicx.nova.ui.components.backStillWorks
import org.phoenicx.nova.ui.components.GlassChip
import org.phoenicx.nova.ui.components.NovaButton
import org.phoenicx.nova.ui.components.NovaLoader
import org.phoenicx.nova.ui.components.NovaTextField
import org.phoenicx.nova.ui.components.SectionTitle
import org.phoenicx.nova.ui.components.TopNav
import org.phoenicx.nova.ui.components.api
import org.phoenicx.nova.ui.theme.Lay
import org.phoenicx.nova.ui.theme.Nova
import org.phoenicx.nova.ui.theme.NovaType
import org.phoenicx.nova.ui.theme.UiScale

private val torvia get() = TorviaApi(api)

/** Keeps the last search while you open a title and come back */
private object TorviaMemory {
    var query = ""
    var lastSearched = ""
    var results: List<TorviaTitle> = emptyList()
    var tab = 0
    var ownPicked: TorviaTitle? = null
}

/** "8 of 10 left today" (nothing when there is no limit) */
private fun allowanceText(nav: Navigator): String? {
    val s = nav.torvia.value ?: return null
    val left = s.remainingToday ?: return null
    return if (s.dailyLimit != null) tr("{0} of {1} adds left today", left, s.dailyLimit) else tr("{0} adds left today", left)
}

// ============================================================================ Search & My adds

@Composable
fun TorviaScreen(nav: Navigator) {
    var tab by rememberSaveable { mutableIntStateOf(TorviaMemory.tab) }
    LaunchedEffect(tab) { TorviaMemory.tab = tab }
    val label = tr("Add")
    // "Add a link" is for phones, tablets and computers (typing a magnet link with a TV remote is no fun)
    val ownLinks = nav.torvia.value?.ownTorrents == true && !org.phoenicx.nova.NovaApp.instance.isTv
    val shown = if (tab == 2 && !ownLinks) 0 else tab

    Column(Modifier.fillMaxSize()) {
        TopNav(nav, Screen.Torvia)
        PageHeader(label, allowanceText(nav)) {
            SortChip(tr("Search"), shown == 0) { tab = 0 }
            if (ownLinks) SortChip(tr("Add a link"), shown == 2) { tab = 2 }
            SortChip(tr("My adds"), shown == 1) { tab = 1 }
        }
        Spacer(Modifier.height(8.dp))
        when (shown) {
            1 -> TorviaAddsTab(nav)
            2 -> TorviaAddLinkTab(nav) { tab = 1 }
            else -> TorviaSearchTab(nav)
        }
    }
}

@Composable
private fun TorviaSearchTab(nav: Navigator) {
    var query by rememberSaveable { mutableStateOf(TorviaMemory.query) }
    var results by remember { mutableStateOf(TorviaMemory.results) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var runs by remember { mutableIntStateOf(0) }
    val fieldRequester = remember { FocusRequester() }
    val fromNav = remember { nav.focusNavOnEnter }
    // Back from a title: that poster gets the highlight again
    val gf = org.phoenicx.nova.ui.components.rememberGridFocus(nav, "torvia-search", firstOnOpen = false)
    val grid = androidx.compose.foundation.lazy.grid.rememberLazyGridState()

    LaunchedEffect(Unit) { if (!fromNav && results.isEmpty()) { delay(150); runCatching { fieldRequester.requestFocus() } } }
    LaunchedEffect(query, runs) {
        TorviaMemory.query = query
        val q = query.trim()
        if (q.length < 2) { loading = false; results = emptyList(); error = null; return@LaunchedEffect }
        if (q == TorviaMemory.lastSearched && results.isNotEmpty() && runs == 0) { loading = false; return@LaunchedEffect }
        delay(600)
        loading = true
        error = null
        attempt { torvia.search(q) }
            .onSuccess { results = it; TorviaMemory.results = it; TorviaMemory.lastSearched = q; error = null }
            .onFailure { error = it.message }
        loading = false
    }

    Row(Modifier.padding(horizontal = Lay.side), verticalAlignment = Alignment.CenterVertically) {
        NovaTextField(
            query, { query = it }, label = "",
            placeholder = tr("Movie or show name, TMDB or IMDb link…"),
            icon = Icons.Outlined.Search,
            imeAction = ImeAction.Search,
            focusRequester = fieldRequester,
            onDone = { runs++ },
            modifier = if (Lay.phone) Modifier.weight(1f) else Modifier.width(620.dp),
        )
        // Say the name instead of typing it
        Spacer(Modifier.width(12.dp))
        org.phoenicx.nova.search.VoiceMicButton("", focusBox = { runCatching { fieldRequester.requestFocus() } }) { said -> query = said; runs++ }
    }
    when {
        loading && results.isEmpty() -> org.phoenicx.nova.ui.components.SkeletonGrid()
        error != null -> CenterMessage(tr("Couldn't search"), error)
        query.trim().length >= 2 && results.isEmpty() && !loading -> CenterMessage(tr("Nothing found"), tr("Try another name, or paste a TMDB or IMDb link"))
        results.isEmpty() -> CenterMessage(tr("Find a movie or show to add"), tr("Search by name, or paste a TMDB or IMDb link"))
        else -> LazyVerticalGrid(
            state = grid,
            columns = GridCells.Adaptive(UiScale.posterWidth.dp),
            contentPadding = PaddingValues(start = Lay.side, end = Lay.side, top = 24.dp, bottom = Lay.listBottom(60.dp)),
            horizontalArrangement = Arrangement.spacedBy(if (Lay.phone) 12.dp else 20.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp),
            modifier = Modifier.fillMaxSize().wrapRowFocus(),
        ) {
            val shown = results // (fewer than before: old tiles must not look in the new list)
            items(shown.size, key = { "${shown[it].type}-${shown[it].tmdbId}" }) { i ->
                val t = shown[i]
                TmdbPosterCard(t.title, t.year, t.poster, if (t.isTv) tr("Series") else tr("Movie"), gf.req(i), { gf.focused(i) }) {
                    nav.push(Screen.TorviaTitle(t.type, t.tmdbId, t.title))
                }
            }
        }
    }
    org.phoenicx.nova.ui.components.GridFocusEffect(gf, results.isNotEmpty()) { grid.scrollToItem(it.coerceAtMost(results.size - 1)) }
}

// ============================================================================ Add a link (phones & tablets)

private const val MAX_TORRENT_BYTES = 5 * 1024 * 1024

@Composable
private fun TorviaAddLinkTab(nav: Navigator, openMyAdds: () -> Unit) {
    val context = org.phoenicx.nova.platform.LocalContext.current
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val status = nav.torvia.value

    // 1. The link or the file (only one is used)
    var magnet by rememberSaveable { mutableStateOf("") }
    var fileName by remember { mutableStateOf<String?>(null) }
    var fileB64 by remember { mutableStateOf<String?>(null) }
    var fileError by remember { mutableStateOf<String?>(null) }

    // 2. Which movie or show
    var picked by remember { mutableStateOf(TorviaMemory.ownPicked) }
    var query by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf<List<TorviaTitle>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var searchError by remember { mutableStateOf<String?>(null) }

    // 3. Tag
    val tags = status?.tags.orEmpty()
    var tag by remember { mutableStateOf("") }
    LaunchedEffect(picked) {
        TorviaMemory.ownPicked = picked
        val p = picked ?: return@LaunchedEffect
        val def = if (p.isTv) status?.tvTag else status?.movieTag
        tag = def?.takeIf { it.isNotBlank() } ?: tags.firstOrNull().orEmpty()
    }

    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<org.phoenicx.nova.data.TorviaResult?>(null) }
    var waiting by remember { mutableStateOf<TorviaTitle?>(null) }
    var openId by remember { mutableStateOf<String?>(null) }

    // Windows' file picker, for a .torrent file
    fun pickTorrent() {
        scope.launch {
            fileError = null
            val f = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                org.phoenicx.nova.platform.Os.pickFile("Choose a .torrent file", "torrent")
            } ?: return@launch
            val read = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching {
                    if (f.length() > MAX_TORRENT_BYTES) error("big")
                    f.name to f.readBytes()
                }
            }
            read.onSuccess { (name, bytes) ->
                if (bytes.isEmpty()) { fileError = tr("That file is empty."); return@onSuccess }
                fileName = name
                fileB64 = java.util.Base64.getEncoder().encodeToString(bytes)
                magnet = ""          // choosing a file clears the text box
                result = null
            }.onFailure {
                fileName = null; fileB64 = null
                fileError = if (it.message == "big") tr("That file is bigger than 5 MB.") else tr("Couldn't read that file.")
            }
        }
    }

    // Search for the title (same search as the Search tab)
    LaunchedEffect(query) {
        val q = query.trim()
        if (q.length < 2) { searching = false; results = emptyList(); searchError = null; return@LaunchedEffect }
        delay(600)
        searching = true; searchError = null
        attempt { torvia.search(q) }
            .onSuccess { results = it }
            .onFailure { searchError = it.message }
        searching = false
    }

    // A cached add: watch for it in Jellyfin (every 10 s, up to 3 min)
    LaunchedEffect(waiting) {
        val w = waiting ?: return@LaunchedEffect
        repeat(18) {
            delay(10_000)
            torvia.inLibrary(w.type, w.tmdbId)?.let { openId = it; waiting = null; return@LaunchedEffect }
        }
        waiting = null
    }

    val hasSource = magnet.isNotBlank() || fileB64 != null
    val canAdd = hasSource && picked != null && !busy

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(start = Lay.side, end = Lay.side, bottom = Lay.listBottom(60.dp))
            .widthIn(max = 760.dp),
    ) {
        Text(tr("Add your own magnet link or .torrent file to TorBox."), style = NovaType.Body, color = Nova.TextDim)
        allowanceText(nav)?.let { Text(it, style = NovaType.Label, color = Nova.Cyan) }

        // ---- 1. Link or file
        StepTitle("1", tr("The link or file"))
        NovaTextField(
            magnet,
            { magnet = it; if (it.isNotEmpty()) { fileName = null; fileB64 = null; fileError = null }; result = null },
            label = "",
            placeholder = "magnet:?xt=urn:btih:…",
            icon = Icons.Outlined.Link,
            imeAction = ImeAction.Done,
            keyboardType = androidx.compose.ui.text.input.KeyboardType.Uri,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            NovaButton(tr("Paste"), Icons.Outlined.ContentPaste) {
                val t = clipboard.getText()?.text?.trim().orEmpty()
                if (t.isNotEmpty()) { magnet = t; fileName = null; fileB64 = null; fileError = null; result = null }
            }
            NovaButton(tr("Choose a .torrent file"), Icons.Outlined.AttachFile) {
                pickTorrent()
            }
        }
        fileName?.let {
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                GlassChip("📄 $it", accent = Nova.Cyan)
                Spacer(Modifier.width(10.dp))
                NovaButton(tr("Clear")) { fileName = null; fileB64 = null }
            }
        }
        fileError?.let { Text(it, style = NovaType.Label, color = Nova.Rose, modifier = Modifier.padding(top = 6.dp)) }

        // ---- 2. Which title
        StepTitle("2", tr("Which movie or show is it?"))
        val p = picked
        if (p != null) {
            Row(
                Modifier.fillMaxWidth()
                    .background(Color(0x12FFFFFF), RoundedCornerShape(16.dp))
                    .border(1.dp, Nova.Stroke, RoundedCornerShape(16.dp))
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(56.dp, 84.dp).background(Nova.Surface, RoundedCornerShape(8.dp))) {
                    if (p.poster != null) AsyncImage(p.poster, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(p.title, style = NovaType.Section, color = Nova.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(listOfNotNull(p.year?.toString(), if (p.isTv) tr("TV show") else tr("Movie")).joinToString(" · "),
                        style = NovaType.Label, color = Nova.TextDim)
                }
                NovaButton(tr("Change")) { picked = null; openId = null; waiting = null }
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                NovaTextField(
                    query, { query = it }, label = "",
                    placeholder = tr("Name, TMDB or IMDb link…"),
                    icon = Icons.Outlined.Search,
                    imeAction = ImeAction.Search,
                    modifier = Modifier.weight(1f),
                )
                // Say the name instead of typing it
                Spacer(Modifier.width(12.dp))
                org.phoenicx.nova.search.VoiceMicButton { said -> query = said }
            }
            Spacer(Modifier.height(10.dp))
            when {
                searching && results.isEmpty() -> Box(Modifier.fillMaxWidth().height(90.dp)) { NovaLoader() }
                searchError != null -> Text(searchError!!, style = NovaType.Label, color = Nova.Rose)
                query.trim().length >= 2 && results.isEmpty() && !searching ->
                    Text(tr("Nothing found. Try another name, or paste a TMDB or IMDb link."), style = NovaType.Label, color = Nova.TextDim)
                results.isNotEmpty() -> androidx.compose.foundation.lazy.LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(results, key = { "${it.type}-${it.tmdbId}" }) { t ->
                        TmdbPosterCard(t.title, t.year, t.poster, if (t.isTv) tr("Series") else tr("Movie")) {
                            picked = t; query = ""; results = emptyList()
                        }
                    }
                }
            }
            if (picked == null && hasSource) Text(tr("Pick the title so it lands in the right place in Jellyfin."),
                style = NovaType.Label, color = Nova.TextFaint, modifier = Modifier.padding(top = 6.dp))
        }

        // ---- 3. Tag
        if (tags.isNotEmpty()) {
            StepTitle("3", tr("Tag"))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                tags.forEach { t -> SortChip(t, t == tag) { tag = t } }
            }
        }

        // ---- Add
        Spacer(Modifier.height(22.dp))
        if (busy) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(56.dp)) { NovaLoader() }
                Spacer(Modifier.width(8.dp))
                Text(tr("Adding to TorBox… this can take up to 20 seconds"), style = NovaType.Label, color = Nova.TextDim)
            }
        } else {
            Box(Modifier.then(if (canAdd) Modifier else Modifier.graphicsLayer { alpha = 0.4f })) {
                NovaButton(tr("Add to TorBox"), Icons.Outlined.Add, primary = true) {
                    // Reads the live state, so a double tap / second OK press can't send it twice
                    if (busy) return@NovaButton
                    val title = picked ?: return@NovaButton
                    if (magnet.isBlank() && fileB64 == null) return@NovaButton
                    busy = true; result = null; openId = null; waiting = null
                    val link = magnet.takeIf { it.isNotBlank() }
                    val file = if (link == null) fileB64 else null
                    scope.launch {
                        val res = runCatching { torvia.addOwn(link, file, title.type, title.tmdbId, tag.ifBlank { null }) }
                            .getOrElse { org.phoenicx.nova.data.TorviaResult.failed(it) }
                        busy = false
                        result = res
                        if (res.ok && !res.alreadyAdded) {
                            magnet = ""; fileName = null; fileB64 = null   // ready for another one; keep the title
                            nav.refreshTorvia()
                            if (!res.downloading) waiting = title
                        }
                    }
                }
            }
        }

        result?.let { r ->
            Spacer(Modifier.height(14.dp))
            Text(r.message, style = NovaType.Body, color = if (r.ok) Nova.Cyan else Nova.Rose)
            if (r.ok && r.downloading) {
                Spacer(Modifier.height(6.dp))
                Text(tr("TorBox is downloading it. You can follow the progress under My adds, and it appears in Jellyfin by itself when it's done."),
                    style = NovaType.Label, color = Nova.TextDim)
                Spacer(Modifier.height(10.dp))
                NovaButton(tr("Go to My adds"), onClick = openMyAdds)
            }
        }
        when {
            openId != null -> { Spacer(Modifier.height(10.dp)); NovaButton(tr("Open"), Icons.Outlined.PlayArrow, primary = true) { nav.push(Screen.Detail(openId!!)) } }
            waiting != null -> Text(tr("Waiting for it to appear in Jellyfin…"), style = NovaType.Label, color = Nova.TextDim, modifier = Modifier.padding(top = 8.dp))
        }
    }
}

@Composable
private fun StepTitle(n: String, text: String) {
    Spacer(Modifier.height(22.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(26.dp).background(Nova.Cyan.copy(alpha = 0.22f), RoundedCornerShape(13.dp)), contentAlignment = Alignment.Center) {
            Text(n, style = NovaType.Label, color = Nova.Cyan, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(10.dp))
        Text(text, style = NovaType.Section, color = Nova.Text)
    }
    Spacer(Modifier.height(10.dp))
}

@Composable
private fun TmdbPosterCard(
    title: String, year: Int?, poster: String?, badge: String?,
    requester: FocusRequester? = null, onFocus: (() -> Unit)? = null, onClick: () -> Unit,
) {
    val w = UiScale.posterWidth
    Column(Modifier.width(w.dp)) {
        FocusSurface(onClick = onClick, modifier = Modifier.size(w.dp, (w * 1.5f).dp), focusRequester = requester, onFocused = onFocus) { _ ->
            Box(Modifier.fillMaxSize().background(Nova.Surface))
            if (poster != null) {
                AsyncImage(poster, title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Text(title, style = NovaType.Section, color = Nova.Text, textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.Center).padding(12.dp))
            }
            if (badge != null) {
                Box(
                    Modifier.align(Alignment.TopStart).padding(8.dp)
                        .background(Nova.BgDeep.copy(alpha = 0.75f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                ) { Text(badge, style = NovaType.Label, color = Nova.Text) }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(title, style = NovaType.Label, color = Nova.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(year?.toString() ?: "", style = NovaType.Label, color = Nova.TextFaint, maxLines = 1)
    }
}

@Composable
private fun TorviaAddsTab(nav: Navigator) {
    val scope = rememberCoroutineScope()
    val isAdmin = nav.torvia.value?.isAdmin == true
    var everyone by rememberSaveable { mutableStateOf(false) }
    var userFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var data by remember { mutableStateOf<TorviaAdds?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var confirm by remember { mutableStateOf<TorviaAdd?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    // After the "Remove?" box closes, put the highlight back on that row (or the one that took its place)
    var rowFocus by remember { mutableIntStateOf(-1) }
    val rowReq = remember { FocusRequester() }
    LaunchedEffect(rowFocus, data) {
        if (rowFocus < 0 || confirm != null) return@LaunchedEffect
        repeat(5) {
            delay(80)
            if (runCatching { rowReq.requestFocus() }.isSuccess) { rowFocus = -1; return@LaunchedEffect }
        }
    }

    LaunchedEffect(everyone, userFilter, reload) {
        error = null
        attempt { torvia.adds(everyone, if (everyone) userFilter else null) }
            .onSuccess { data = it }
            .onFailure { error = it.message }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            if (isAdmin) {
                Row(
                    Modifier.padding(horizontal = Lay.side).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SortChip(tr("Mine"), !everyone) { everyone = false; userFilter = null }
                    SortChip(tr("Everyone"), everyone && userFilter == null) { everyone = true; userFilter = null }
                    if (everyone) data?.users?.forEach { u ->
                        SortChip("${u.name} (${u.count})", userFilter == u.id) { userFilter = u.id }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
            notice?.let {
                Text(it, style = NovaType.Body, color = Nova.Cyan, modifier = Modifier.padding(horizontal = Lay.side, vertical = 6.dp))
            }
            val d = data
            when {
                error != null -> CenterMessage(tr("Couldn't load your adds"), error)
                d == null -> NovaLoader()
                d.items.isEmpty() -> CenterMessage(tr("Nothing added yet"), tr("Titles you add from Search appear here"))
                else -> LazyColumn(
                    contentPadding = PaddingValues(start = Lay.side, end = Lay.side, top = 6.dp, bottom = Lay.listBottom(60.dp)),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(d.items.size, key = { d.items[it].id }) { i ->
                        val a = d.items[i]
                        AddRow(a, showUser = everyone,
                            onOpen = a.jellyfinItemId?.let { id -> { nav.push(Screen.Detail(id)) } },
                            onRemove = if (a.canRemove) ({ rowFocus = -1; confirm = a }) else null,
                            focusRequester = if (i == rowFocus.coerceAtMost(d.items.lastIndex)) rowReq else null,
                        )
                    }
                }
            }
        }
        confirm?.let { a ->
            ConfirmDialog(
                title = tr("Remove {0}?", a.title),
                body = tr("This deletes it from TorBox and it leaves Jellyfin. If it was already in TorBox before, or someone else added it too, it stays in TorBox."),
                confirmText = tr("Remove"),
                onConfirm = {
                    val idx = data?.items?.indexOfFirst { it.id == a.id } ?: -1
                    confirm = null
                    scope.launch {
                        notice = runCatching { torvia.remove(a.id).message }.getOrElse { it.message ?: tr("Couldn't remove it.") }
                        reload++
                        nav.refreshTorvia()
                        rowFocus = idx.coerceAtLeast(0)
                    }
                },
                onDismiss = {
                    rowFocus = data?.items?.indexOfFirst { it.id == a.id } ?: -1
                    confirm = null
                },
            )
        }
    }
}

@Composable
private fun AddRow(a: TorviaAdd, showUser: Boolean, onOpen: (() -> Unit)?, onRemove: (() -> Unit)?, focusRequester: FocusRequester? = null) {
    Row(
        Modifier.fillMaxWidth()
            .background(Color(0x12FFFFFF), RoundedCornerShape(16.dp))
            .border(1.dp, Nova.Stroke, RoundedCornerShape(16.dp))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(56.dp, 84.dp).background(Nova.Surface, RoundedCornerShape(8.dp))) {
            if (a.poster != null) AsyncImage(a.poster, null, contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().background(Nova.Surface, RoundedCornerShape(8.dp)))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(listOfNotNull(a.title, a.year?.let { "($it)" }).joinToString(" "), style = NovaType.Section, color = Nova.Text,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            val line = listOf(a.label, a.quality, a.size).filter { it.isNotBlank() }.joinToString(" · ")
            if (line.isNotBlank()) Text(line, style = NovaType.Label, color = Nova.TextDim, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val meta = listOfNotNull(
                if (showUser && a.userName.isNotBlank()) tr("by {0}", a.userName) else null,
                a.whenText.take(10).takeIf { it.isNotBlank() },
                when {
                    a.jellyfinItemId != null -> tr("In Jellyfin")
                    a.downloadPercent != null -> null
                    else -> tr("Not in Jellyfin yet")
                },
            ).joinToString(" · ")
            Text(meta, style = NovaType.Label, color = Nova.TextFaint, maxLines = 1)
            a.downloadPercent?.let { pct ->
                Spacer(Modifier.height(6.dp))
                GlassChip(tr("TorBox is downloading · {0}%", pct), accent = Nova.Cyan)
            }
            if (Lay.phone && (onOpen != null || onRemove != null)) {
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (onOpen != null) NovaButton(tr("Open"), Icons.Outlined.PlayArrow, onClick = onOpen)
                    if (onRemove != null) NovaButton(tr("Remove"), Icons.Outlined.Delete, onClick = onRemove)
                }
            }
        }
        if (!Lay.phone) {
            Spacer(Modifier.width(12.dp))
            if (onOpen != null) NovaButton(tr("Open"), Icons.Outlined.PlayArrow, focusRequester = focusRequester, onClick = onOpen)
            if (onOpen != null && onRemove != null) Spacer(Modifier.width(10.dp))
            if (onRemove != null) NovaButton(tr("Remove"), Icons.Outlined.Delete, focusRequester = if (onOpen == null) focusRequester else null, onClick = onRemove)
        }
    }
}

// ============================================================================ One title: releases & add


@Composable
fun TorviaTitleScreen(nav: Navigator, type: String, tmdbId: Int, name: String) {
    val scope = rememberCoroutineScope()
    var details by remember { mutableStateOf<TorviaDetails?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    // TV shows: chosen season and episode (0 = whole season)
    var season by rememberSaveable { mutableIntStateOf(-1) }
    var episode by rememberSaveable { mutableIntStateOf(0) }

    var releases by remember { mutableStateOf<List<TorviaRelease>?>(null) }
    var relError by remember { mutableStateOf<String?>(null) }
    var inLibraryId by remember { mutableStateOf<String?>(null) }

    // Filters (applied on the device)
    var f by remember { mutableStateOf(ReleaseFilter()) }
    var note by remember { mutableStateOf<String?>(null) }

    var picked by remember { mutableStateOf<TorviaRelease?>(null) }
    var adding by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    var waiting by remember { mutableStateOf(false) }   // waiting for Torvia to sync the new title
    var focusAfterAdd by remember { mutableIntStateOf(0) }   // bumped to move the TV highlight after adding

    LaunchedEffect(type, tmdbId) {
        runCatching { torvia.details(type, tmdbId) }
            .onSuccess { d ->
                details = d
                inLibraryId = d.jellyfinItemId
                if (d.title.isTv && season < 0) season = d.seasons.firstOrNull()?.season ?: 1
            }
            .onFailure { error = it.message }
    }
    LaunchedEffect(details, season, episode) {
        val d = details ?: return@LaunchedEffect
        if (d.title.isTv && season < 0) return@LaunchedEffect
        releases = null; relError = null
        attempt {
            if (d.title.isTv) torvia.releases(type, tmdbId, season, if (episode > 0) episode else null, wholeSeason = episode == 0)
            else torvia.releases(type, tmdbId)
        }.onSuccess { r ->
            releases = r.releases
            if (r.jellyfinItemId != null) inLibraryId = r.jellyfinItemId
            // Default 1080p; if there's none, show every quality (like the web page)
            ReleaseFilter.start(r.releases).let { (start, n) -> f = start; note = n }
        }.onFailure { relError = it.message }
    }
    // After adding: check every 10 s (up to 3 min) until Torvia has put it in Jellyfin
    LaunchedEffect(waiting) {
        if (!waiting) return@LaunchedEffect
        repeat(18) {
            delay(10_000)
            torvia.inLibrary(type, tmdbId)?.let { inLibraryId = it; waiting = false; focusAfterAdd++; return@LaunchedEffect }
        }
        waiting = false
    }

    val all = releases.orEmpty()
    val shown = f.apply(all)
    fun set(n: ReleaseFilter) { f = n; note = null }

    BackHandler(enabled = picked != null && !adding) { picked = null }

    // TV highlight: the first release when the page opens; after adding, "Open in library" (or the same release)
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val firstReq = remember { FocusRequester() }
    val openReq = remember { FocusRequester() }
    var lastPickedKey by remember { mutableStateOf<String?>(null) }
    val pickedReq = remember { FocusRequester() }
    var focusedFirst by remember { mutableStateOf(false) }
    val d0 = details
    // Rows in the list: header, (season/episode), (filters), "Releases" title, then the releases
    val releasesStart = if (d0 == null) 0 else 1 +
        (if (d0.title.isTv && d0.seasons.isNotEmpty()) 1 else 0) + (if (all.isNotEmpty()) 1 else 0) + 1
    LaunchedEffect(details, releases) {
        if (focusedFirst || details == null || releases == null) return@LaunchedEffect
        focusedFirst = true
        delay(120)
        if (shown.isNotEmpty()) {
            // Show the filters above the first release too
            runCatching { listState.scrollToItem((releasesStart - 2).coerceAtLeast(0)) }
            repeat(5) { delay(80); if (runCatching { firstReq.requestFocus() }.isSuccess) return@LaunchedEffect }
        }
        runCatching { listState.scrollToItem(0) }
        delay(80)
        runCatching { openReq.requestFocus() }
    }
    LaunchedEffect(focusAfterAdd) {
        if (focusAfterAdd == 0) return@LaunchedEffect
        delay(120)
        if (inLibraryId != null) {
            runCatching { listState.scrollToItem(0) }
            repeat(5) { delay(80); if (runCatching { openReq.requestFocus() }.isSuccess) return@LaunchedEffect }
        }
        repeat(5) { delay(80); if (runCatching { pickedReq.requestFocus() }.isSuccess) return@LaunchedEffect }
    }

    Column(Modifier.fillMaxSize()) {
    // The top bar stays put while the list scrolls (like every other page)
    TopNav(nav, Screen.Torvia)
    org.phoenicx.nova.ui.components.PageBack(Modifier.padding(start = Lay.side, bottom = 8.dp))
    Box(Modifier.fillMaxSize()) {
        val d = details
        LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(bottom = Lay.listBottom(60.dp))) {
            if (d == null) {
                item { if (error != null) CenterMessage(tr("Couldn't open {0}", name), error) else NovaLoader() }
                return@LazyColumn
            }
            item { TitleHeader(d.title, inLibraryId, waiting, result, nav, openReq) }

            if (d.title.isTv && d.seasons.isNotEmpty()) {
                item {
                    ChipRow(tr("Season")) {
                        d.seasons.forEach { s -> SortChip(s.name.ifBlank { tr("Season {0}", s.season) }, s.season == season) { season = s.season; episode = 0 } }
                    }
                    val count = d.seasons.firstOrNull { it.season == season }?.episodes ?: 0
                    ChipRow(tr("Episode")) {
                        SortChip(tr("Whole season"), episode == 0) { episode = 0 }
                        (1..count).forEach { e -> SortChip("E$e", episode == e) { episode = e } }
                    }
                }
            }

            if (all.isNotEmpty()) item {
                FilterPanel(all, f, note, ::set)
            }
            item {
                Spacer(Modifier.height(10.dp))
                SectionTitle(
                    when {
                        releases == null -> tr("Releases")
                        else -> tr("Releases · {0} of {1}", shown.size, all.size)
                    },
                    Modifier.padding(horizontal = Lay.side),
                )
                Spacer(Modifier.height(10.dp))
            }
            when {
                relError != null -> item { Text(relError!!, style = NovaType.Body, color = Nova.Rose, modifier = Modifier.padding(horizontal = Lay.side)) }
                releases == null -> item {
                    Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(70.dp)) { NovaLoader() }
                        Text(tr("Looking for cached releases… this can take a few seconds"), style = NovaType.Label, color = Nova.TextDim)
                    }
                }
                all.isEmpty() -> item { Text(if (d.title.isTv && episode == 0) tr("No whole-season packs cached on TorBox right now. Pick an episode above to see single episodes.") else tr("No cached releases found on TorBox for this."), style = NovaType.Body, color = Nova.TextDim, modifier = Modifier.padding(horizontal = Lay.side)) }
                shown.isEmpty() -> item { Text(tr("No releases match these filters."), style = NovaType.Body, color = Nova.TextDim, modifier = Modifier.padding(horizontal = Lay.side)) }
                else -> items(shown, key = { it.hash + it.fileName }) { r ->
                    val key = r.hash + r.fileName
                    ReleaseRow(
                        r, best = f.sort == "best" && !r.isCam && r === shown.first(),
                        focusRequester = when {
                            key == lastPickedKey -> pickedReq
                            r === shown.first() -> firstReq
                            else -> null
                        },
                    ) { lastPickedKey = key; picked = r }
                }
            }
        }

        picked?.let { r ->
            AddDialog(
                release = r,
                tags = nav.torvia.value?.tags.orEmpty(),
                defaultTag = if (type == "tv") nav.torvia.value?.tvTag.orEmpty() else nav.torvia.value?.movieTag.orEmpty(),
                allowance = allowanceText(nav),
                busy = adding,
                onAdd = { tag ->
                    // Reads the live state, so a double tap / second OK press can't send it twice
                    if (adding) return@AddDialog
                    adding = true
                    scope.launch {
                        val res = runCatching { torvia.add(r.hash, tag) }.getOrElse { org.phoenicx.nova.data.TorviaResult.failed(it) }
                        adding = false
                        picked = null
                        result = res.message
                        if (res.ok && !res.alreadyAdded) {
                            nav.refreshTorvia()
                            if (inLibraryId == null) waiting = true
                        }
                        focusAfterAdd++
                    }
                },
                onDismiss = { if (!adding) { picked = null; focusAfterAdd++ } },
            )
        }
    }
    }
}

@Composable
private fun TitleHeader(t: TorviaTitle, inLibraryId: String?, waiting: Boolean, result: String?, nav: Navigator, openReq: FocusRequester) {
    Box(Modifier.fillMaxWidth()) {
        if (t.backdrop != null) {
            AsyncImage(t.backdrop, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().height(if (Lay.phone) 200.dp else 260.dp))
            Box(
                Modifier.fillMaxWidth().height(if (Lay.phone) 200.dp else 260.dp).background(
                    androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Nova.Bg.copy(alpha = 0.3f), Nova.Bg))
                )
            )
        }
        Row(Modifier.padding(start = Lay.side, end = Lay.side, top = if (t.backdrop != null) 90.dp else 10.dp)) {
            Box(Modifier.size(if (Lay.phone) 100.dp else 130.dp, if (Lay.phone) 150.dp else 195.dp).background(Nova.Surface, RoundedCornerShape(12.dp))) {
                if (t.poster != null) AsyncImage(t.poster, t.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
            Spacer(Modifier.width(18.dp))
            Column(Modifier.weight(1f).padding(top = if (t.backdrop != null) 40.dp else 0.dp)) {
                Text(t.title, style = NovaType.Title, color = Nova.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val meta = listOfNotNull(
                    if (t.isTv) tr("Series") else tr("Movie"),
                    t.year?.toString(),
                    t.rating?.let { "★ " + String.format("%.1f", it) },
                ).joinToString(" · ")
                Text(meta, style = NovaType.Label, color = Nova.TextDim)
                Spacer(Modifier.height(8.dp))
                if (t.overview.isNotBlank()) Text(t.overview, style = NovaType.Body, color = Nova.TextDim, maxLines = if (Lay.phone) 4 else 3, overflow = TextOverflow.Ellipsis)
            }
        }
    }
    Column(Modifier.padding(horizontal = Lay.side, vertical = 12.dp)) {
        if (result != null) {
            Text(result, style = NovaType.Body, color = Nova.Cyan)
            Spacer(Modifier.height(8.dp))
        }
        when {
            inLibraryId != null -> NovaButton(tr("Open in library"), Icons.Outlined.PlayArrow, primary = true, focusRequester = openReq) { nav.push(Screen.Detail(inLibraryId)) }
            waiting -> Text(tr("Waiting for it to appear in Jellyfin…"), style = NovaType.Label, color = Nova.TextDim)
        }
    }
}

/** The same filter box as the Torvia web page: Quality, Type, Video, Language, Sort and Reset */
@Composable
private fun FilterPanel(all: List<TorviaRelease>, f: ReleaseFilter, note: String?, set: (ReleaseFilter) -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = Lay.side, vertical = 6.dp)
            .background(Color(0x0FFFFFFF), RoundedCornerShape(14.dp))
            .border(1.dp, Nova.Stroke, RoundedCornerShape(14.dp))
            .padding(vertical = 8.dp),
    ) {
        FilterLine(tr("Quality")) {
            FilterChip(tr("All"), all.size, f.quality == "all") { set(f.copy(quality = "all")) }
            ReleaseFilter.qualities.filter { q -> all.any { it.quality == q } }.forEach { q ->
                FilterChip(q, all.count { it.quality == q }, f.quality == q) { set(f.copy(quality = q)) }
            }
        }
        val eps = all.count { !it.isSeasonPack && it.kind.isNotBlank() }
        val packs = all.count { it.isSeasonPack }
        if (eps > 0 && packs > 0) FilterLine(tr("Type")) {
            FilterChip(tr("All"), all.size, f.kind == "all") { set(f.copy(kind = "all")) }
            FilterChip(tr("This episode only"), eps, f.kind == "episode") { set(f.copy(kind = "episode")) }
            FilterChip(tr("Packs"), packs, f.kind == "pack") { set(f.copy(kind = "pack")) }
        }
        val nTen = all.count { it.isTenBit }
        val nHdr = all.count { it.isHdr }
        val anyCam = all.any { it.isCam }
        if (nTen > 0 || nHdr > 0 || anyCam) FilterLine(tr("Video")) {
            if (nTen > 0) FilterChip("10-bit", nTen, f.tenBit) { set(f.copy(tenBit = !f.tenBit)) }
            if (nHdr > 0) FilterChip(tr("HDR / DV"), nHdr, f.hdr) { set(f.copy(hdr = !f.hdr)) }
            if (anyCam) FilterChip(tr("Hide CAM/TS"), null, f.hideCam) { set(f.copy(hideCam = !f.hideCam)) }
        }
        val langs = ReleaseFilter.languages(all)
        if (langs.isNotEmpty()) FilterLine(tr("Language")) {
            langs.forEach { (l, n) ->
                FilterChip(l, n, l in f.langs) { set(f.copy(langs = if (l in f.langs) f.langs - l else f.langs + l)) }
            }
        }
        FilterLine(tr("Sort")) {
            ReleaseFilter.sorts.forEach { (k, label) -> FilterChip(tr(label), null, f.sort == k) { set(f.copy(sort = k)) } }
            Spacer(Modifier.width(10.dp))
            FilterChip(tr("Reset"), null, false, outlined = true) { set(ReleaseFilter()) }
        }
        if (note != null) Text(note, style = NovaType.Caption, color = Nova.TextFaint, modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp))
    }
}

@Composable
private fun FilterLine(label: String, chips: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = NovaType.Label, color = Nova.TextDim, modifier = Modifier.width(if (Lay.phone) 76.dp else 110.dp))
        chips()
    }
}

/** A filter pill with a small count after the name, like "1080p 4" on the web page */
@Composable
private fun FilterChip(text: String, count: Int?, selected: Boolean, outlined: Boolean = false, onClick: () -> Unit) {
    FocusSurface(onClick = onClick, shape = RoundedCornerShape(18.dp), focusedScale = 1.05f, borderWidth = 0.dp, glow = false) { focused ->
        val bg = when {
            focused -> Nova.Focus
            selected -> Nova.Cyan.copy(alpha = 0.22f)
            outlined -> Color.Transparent
            else -> Color(0x14FFFFFF)
        }
        Row(
            Modifier.background(bg)
                .border(1.dp, if (selected && !focused) Nova.Cyan else Nova.Stroke, RoundedCornerShape(18.dp))
                .padding(horizontal = 14.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val main = when { focused -> Nova.OnFocus; selected -> Nova.Cyan; else -> Nova.Text }
            Text(text, style = NovaType.Label, color = main, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
            if (count != null) {
                Spacer(Modifier.width(6.dp))
                Text(count.toString(), style = NovaType.Caption, color = if (focused) Nova.OnFocus.copy(alpha = 0.7f) else Nova.TextFaint, maxLines = 1)
            }
        }
    }
}

@Composable
private fun ChipRow(label: String, chips: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 5.dp).horizontalScroll(rememberScrollState()).padding(horizontal = Lay.side),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label.uppercase(), style = NovaType.Caption, color = Nova.TextFaint, modifier = Modifier.width(78.dp))
        chips()
    }
}

@Composable
private fun ReleaseRow(r: TorviaRelease, best: Boolean, focusRequester: FocusRequester? = null, onClick: () -> Unit) {
    FocusSurface(
        onClick = onClick,
        focusRequester = focusRequester,
        modifier = Modifier.fillMaxWidth().padding(horizontal = Lay.side, vertical = 5.dp),
        shape = RoundedCornerShape(16.dp),
        focusedScale = 1.01f,
    ) { focused ->
        Row(
            Modifier.fillMaxWidth()
                .background(if (focused) Nova.SurfaceHi else Color(0x12FFFFFF))
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (best) GlassChip(tr("Best"), accent = Nova.Cyan)
                    if (r.label.isNotBlank()) GlassChip(r.label)
                    if (r.isCam) GlassChip(tr("⚠ CAM/TS"), accent = Nova.Rose) else if (r.source.isNotBlank()) GlassChip(r.source)
                    if (r.quality.isNotBlank() && r.quality != "?") GlassChip(r.quality, accent = Nova.Cyan)
                    listOf(
                        r.codec, r.hdr, if (r.bitDepth > 0) "${r.bitDepth}-bit" else "",
                        r.audio, r.languages.joinToString(" / "), r.subtitles, r.container,
                    ).filter { it.isNotBlank() }.forEach { GlassChip(it) }
                }
                Spacer(Modifier.height(6.dp))
                Text(r.name, style = NovaType.Label, color = Nova.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (r.source.isBlank() && r.codec.isBlank()) Text(r.summary, style = NovaType.Label, color = Nova.TextDim, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (r.playsLabel.isNotBlank()) {
                    Text(tr("Plays {0}", r.playsLabel) + if (r.fileName.isNotBlank()) " · ${r.fileName}" else "",
                        style = NovaType.Label, color = Nova.TextFaint, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(if (r.isSeasonPack && r.playsLabel.isNotBlank()) tr("Episode {0}", r.size) else r.size, style = NovaType.Section, color = Nova.Text, fontWeight = FontWeight.Bold)
                if (r.packSize.isNotBlank()) Text(tr("pack {0}", r.packSize), style = NovaType.Label, color = Nova.TextFaint)
                Text(listOf(r.speed, tr("{0} seeds", r.seeders)).filter { it.isNotBlank() }.joinToString(" · "), style = NovaType.Label, color = Nova.TextDim)
            }
        }
    }
}

@Composable
private fun AddDialog(
    release: TorviaRelease,
    tags: List<String>,
    defaultTag: String,
    allowance: String?,
    busy: Boolean,
    onAdd: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    var tag by remember { mutableStateOf(defaultTag.ifBlank { tags.firstOrNull() ?: "" }) }
    val addReq = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(100); runCatching { addReq.requestFocus() } }
    DialogFrame(onDismiss) {
        Text(tr("Add this release?"), style = NovaType.Title, color = Nova.Text)
        Spacer(Modifier.height(10.dp))
        Text(release.name, style = NovaType.Body, color = Nova.Text, maxLines = 3, overflow = TextOverflow.Ellipsis)
        Text(release.summary, style = NovaType.Label, color = Nova.TextDim)
        if (allowance != null) {
            Spacer(Modifier.height(8.dp))
            Text(allowance, style = NovaType.Label, color = Nova.Cyan)
        }
        if (tags.size > 1) {
            Spacer(Modifier.height(14.dp))
            Text(tr("ADD TO"), style = NovaType.Caption, color = Nova.TextFaint)
            Spacer(Modifier.height(6.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                tags.forEach { t -> SortChip(t, t == tag) { tag = t } }
            }
        }
        Spacer(Modifier.height(20.dp))
        if (busy) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(48.dp)) { NovaLoader() }
                Spacer(Modifier.width(10.dp))
                Text(tr("Adding to TorBox… this can take up to half a minute"), style = NovaType.Label, color = Nova.TextDim)
            }
            Spacer(Modifier.height(12.dp))
        }
        // The Add button stays in place while it works, so the highlight doesn't fall off the box
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            NovaButton(if (busy) tr("Adding…") else tr("Add"), Icons.Outlined.Add, primary = true, focusRequester = addReq) {
                if (!busy) onAdd(tag.ifBlank { null })
            }
            if (!busy) NovaButton(tr("Cancel"), onClick = onDismiss)
        }
    }
}

@Composable
internal fun ConfirmDialog(
    title: String, body: String, confirmText: String, onConfirm: () -> Unit, onDismiss: () -> Unit,
    icon: androidx.compose.ui.graphics.vector.ImageVector = Icons.Outlined.Delete,
    cancelText: String = tr("Cancel"),
) {
    val cancelReq = remember { FocusRequester() }
    // Keeps trying for a moment: a busy TV may not have drawn the buttons yet
    var got by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { repeat(15) { delay(100); if (got) return@LaunchedEffect; runCatching { cancelReq.requestFocus() } } }
    BackHandler { onDismiss() }
    DialogFrame(onDismiss) {
        Text(title, style = NovaType.Title, color = Nova.Text)
        Spacer(Modifier.height(10.dp))
        Text(body, style = NovaType.Body, color = Nova.TextDim)
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            NovaButton(cancelText, focusRequester = cancelReq, onFocused = { got = true }, onClick = onDismiss)
            NovaButton(confirmText, icon, primary = true, onFocused = { got = true }, onClick = onConfirm)
        }
    }
}

/** A centred panel over a dimmed screen; tap outside (touch) closes it */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
/** [keepFocus] false: a list opened from the box may take the remote's highlight */
@Composable
internal fun DialogFrame(onDismiss: () -> Unit, keepFocus: Boolean = true, content: @Composable () -> Unit) {
    // Phones: stay above the floating bottom bar, or above the keyboard while typing
    val typing = androidx.compose.foundation.layout.WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current) > 0
    Box(
        Modifier.fillMaxSize()
            .background(Nova.BgDeep.copy(alpha = 0.78f))
            .pointerInputTapOutside(onDismiss)
            .imePadding()
            .padding(bottom = if (Lay.phone && !typing) 90.dp else 0.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                // Remote: ▲ ▼ ◀ ▶ can't leave the box for the page behind it
                .backStillWorks()
                .focusProperties { exit = { if (keepFocus) FocusRequester.Cancel else FocusRequester.Default } }
                .focusGroup()
                .padding(20.dp)
                .widthIn(max = 620.dp)
                .fillMaxWidth()
                .background(Nova.Surface, RoundedCornerShape(24.dp))
                .border(1.dp, Nova.Stroke, RoundedCornerShape(24.dp))
                .pointerInputTapOutside {} // taps inside the panel don't close it
                .verticalScroll(rememberScrollState()) // small screens: every button stays reachable
                .padding(24.dp)
        ) { content() }
    }
}

internal fun Modifier.pointerInputTapOutside(onTap: () -> Unit): Modifier =
    this.pointerInput(onTap) { detectTapGestures { onTap() } }
