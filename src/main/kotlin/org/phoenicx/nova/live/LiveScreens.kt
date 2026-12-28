package org.phoenicx.nova.live

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import org.phoenicx.nova.platform.BackHandler
import org.phoenicx.nova.platform.Toast
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.phoenicx.nova.NovaApp
import org.phoenicx.nova.i18n.tr
import org.phoenicx.nova.ui.Navigator
import org.phoenicx.nova.ui.Screen
import org.phoenicx.nova.ui.components.CenterMessage
import org.phoenicx.nova.ui.components.FocusSurface
import org.phoenicx.nova.ui.components.GridFocusEffect
import org.phoenicx.nova.ui.components.NovaButton
import org.phoenicx.nova.ui.components.NovaLoader
import org.phoenicx.nova.ui.components.NovaTextField
import org.phoenicx.nova.ui.components.OptionSheet
import org.phoenicx.nova.ui.components.SheetOption
import org.phoenicx.nova.ui.components.TopNav
import org.phoenicx.nova.ui.components.rememberGridFocus
import org.phoenicx.nova.ui.components.wrapRowFocus
import org.phoenicx.nova.ui.screens.DialogFrame
import org.phoenicx.nova.ui.screens.PageHeader
import org.phoenicx.nova.ui.theme.Lay
import org.phoenicx.nova.ui.theme.Nova
import org.phoenicx.nova.ui.theme.NovaType
import org.phoenicx.nova.ui.theme.UiScale

/** Settings → IPTV M3U: this device's playlists, and which one Live TV shows */
@Composable
fun PlaylistsScreen(nav: Navigator) {
    val tv = NovaApp.instance.isTv
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf<Playlist?>(null) }
    var editing by remember { mutableStateOf<Playlist?>(null) }
    var adding by remember { mutableStateOf(false) }
    // The highlight comes back to where a box was opened from
    val home = remember { FocusRequester() }
    var at by remember { mutableStateOf<String?>(null) }
    var back by remember { mutableIntStateOf(0) }
    LaunchedEffect(back) { repeat(8) { delay(90); if (runCatching { home.requestFocus() }.isSuccess) return@LaunchedEffect } }
    val list = LiveTv.playlists
    val here = at?.takeIf { a -> list.any { it.id == a } }

    Column(Modifier.fillMaxSize()) {
        TopNav(nav, Screen.Settings)
        PageHeader(tr("IPTV M3U"), null) {}
        LazyColumn(
            contentPadding = PaddingValues(start = Lay.side, end = Lay.side, top = 4.dp, bottom = Lay.listBottom(60.dp)),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "add") {
                Text(
                    tr("Paste the link of an M3U playlist you have. Its channels show under Live TV. PHOENIXA has no channels of its own.") +
                        " " + tr("Easier than typing here: add it on your phone, then choose Send to TV."),
                    style = NovaType.Body, color = Nova.TextDim, modifier = Modifier.padding(bottom = 12.dp),
                )
                FocusSurface(
                    onClick = { at = null; adding = true }, modifier = Modifier.fillMaxWidth(), focusRequester = if (here == null) home else null,
                    shape = RoundedCornerShape(18.dp), focusedScale = 1.02f,
                ) { focused ->
                    Row(
                        Modifier.fillMaxWidth().background(if (focused) Color(0x26FFFFFF) else Color(0x1AFFFFFF)).padding(horizontal = 18.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Outlined.Add, null, tint = Nova.Cyan, modifier = Modifier.size(24.dp))
                        Spacer(Modifier.width(12.dp))
                        Text(tr("Add a playlist"), style = NovaType.Section, color = Nova.Text)
                    }
                }
            }
            // Shared by the server owner (Torvia): there by themselves, nothing to set up
            if (LiveTv.shared.isNotEmpty()) item(key = "shared") {
                Column(Modifier.fillMaxWidth().background(Nova.Cyan.copy(alpha = 0.12f), RoundedCornerShape(18.dp)).border(1.dp, Nova.Stroke, RoundedCornerShape(18.dp)).padding(horizontal = 18.dp, vertical = 12.dp)) {
                    Text(tr("From your server"), style = NovaType.Label, color = Nova.Cyan)
                    LiveTv.shared.forEach { Text(it.name, style = NovaType.Section, color = Nova.Text, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    Text(tr("Always under Live TV. A playlist you add shows beside it"), style = NovaType.Label, color = Nova.TextDim)
                }
            }
            items(list, key = { it.id }) { p ->
                val active = p.id == LiveTv.activeId
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FocusSurface(
                        onClick = { at = p.id; open = p }, modifier = Modifier.weight(1f), focusRequester = if (here == p.id) home else null,
                        shape = RoundedCornerShape(18.dp), focusedScale = 1.02f,
                    ) { focused ->
                        Column(Modifier.fillMaxWidth().background(if (focused) Color(0x26FFFFFF) else Color(0x1AFFFFFF)).padding(horizontal = 18.dp, vertical = 12.dp)) {
                            Text(p.name, style = NovaType.Section, color = Nova.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            // (Only the server: some links have a password in them)
                            Text(
                                p.url.substringAfter("://").substringBefore('/').substringAfter('@') + if (active && LiveTv.source?.key == p.id) LiveTv.groups?.let { g -> " · " + channelCount(g.sumOf { it.channels.size }) } ?: "" else "",
                                style = NovaType.Label, color = Nova.TextDim, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    FocusSurface(
                        onClick = { LiveTv.activate(if (active) null else p.id) }, shape = RoundedCornerShape(18.dp), focusedScale = 1.04f,
                    ) { focused ->
                        Row(
                            Modifier.height(62.dp).background(if (active) Nova.Cyan.copy(alpha = 0.26f) else if (focused) Color(0x26FFFFFF) else Color(0x1AFFFFFF)).padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (active) { Icon(Icons.Outlined.Check, null, tint = Nova.Cyan, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)) }
                            Text(if (active) tr("Active") else tr("Make active"), style = NovaType.Button, color = if (active) Nova.Cyan else Nova.Text, maxLines = 1)
                        }
                    }
                }
            }
        }
    }

    open?.let { p ->
        val active = p.id == LiveTv.activeId
        val acts = buildList<Pair<SheetOption, () -> Unit>> {
            add(SheetOption(if (active) tr("Turn off") else tr("Make active"), if (active) tr("Live TV goes away until a playlist is active") else tr("Live TV shows this one"), false) to { LiveTv.activate(if (active) null else p.id) })
            add(SheetOption(tr("Change"), tr("Its name or its link"), false) to { editing = p })
            add(SheetOption(tr("Remove"), tr("From this device only"), false) to { LiveTv.remove(p.id) })
        }
        OptionSheet(p.name, acts.map { it.first }, onSelect = { i -> open = null; acts[i].second(); if (editing == null) back++ }, onDismiss = { open = null; back++ })
    }
    if (adding || editing != null) AddBox(editing) { adding = false; editing = null; back++ }
}

/** The link (and a name, if wanted). It's only kept when its channels could be read. */
@Composable
private fun AddBox(old: Playlist?, onClose: () -> Unit) {
    val tv = NovaApp.instance.isTv
    val scope = rememberCoroutineScope()
    var link by remember { mutableStateOf(old?.url ?: "") }
    var name by remember { mutableStateOf(old?.name ?: "") }
    var busy by remember { mutableStateOf(false) }
    var wrong by remember { mutableStateOf<String?>(null) }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { repeat(8) { delay(90); if (runCatching { first.requestFocus() }.isSuccess) return@LaunchedEffect } }
    fun save() {
        if (busy || link.isBlank()) return
        busy = true; wrong = null
        scope.launch {
            wrong = LiveTv.add(link, name, old)
            busy = false
            if (wrong == null) {
                Toast.show(tr("{0} channels. They're under Live TV", LiveTv.groups?.sumOf { it.channels.size } ?: 0), long = true)
                onClose()
            }
        }
    }
    BackHandler { onClose() }
    DialogFrame(onClose) {
        Text(if (old == null) tr("Add a playlist") else tr("Change"), style = NovaType.Title, color = Nova.Text)
        Spacer(Modifier.height(14.dp))
        NovaTextField(link, { link = it; wrong = null }, tr("M3U link"), Modifier.fillMaxWidth(), placeholder = "https://…/playlist.m3u", icon = Icons.Outlined.Link,
            keyboardType = KeyboardType.Uri, focusRequester = first)
        Spacer(Modifier.height(12.dp))
        NovaTextField(name, { name = it }, tr("Name (if you like)"), Modifier.fillMaxWidth(), imeAction = ImeAction.Done, onDone = { save() })
        wrong?.let { Spacer(Modifier.height(10.dp)); Text(it, style = NovaType.Label, color = Nova.Rose) }
        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            NovaButton(if (busy) tr("Checking…") else tr("Save"), primary = true) { save() }
            if (!tv) NovaButton(tr("Paste"), Icons.Outlined.ContentPaste) {
                runCatching { java.awt.Toolkit.getDefaultToolkit().systemClipboard.getData(java.awt.datatransfer.DataFlavor.stringFlavor) as? String }.getOrNull()
                    ?.trim()?.takeIf { it.isNotEmpty() }?.let { link = it; wrong = null }
            }
            NovaButton(tr("Cancel")) { onClose() }
        }
    }
}

/** Live TV: the playlist's groups (Malayalam, Tamil, Sports…) in its own order */
@Composable
fun LiveTvScreen(nav: Navigator) {
    LaunchedEffect(LiveTv.source?.key) { LiveTv.open() }
    LaunchedEffect(Unit) { LiveTv.askServer() }
    val groups = LiveTv.groups
    val gf = rememberGridFocus(nav, "live")
    val grid = rememberLazyGridState()
    GridFocusEffect(gf, !groups.isNullOrEmpty()) { grid.scrollToItem(it.coerceIn(0, (groups?.size ?: 1) - 1)) }
    Column(Modifier.fillMaxSize()) {
        TopNav(nav, Screen.LiveTv)
        val sources = LiveTv.sources
        PageHeader(tr("Live TV"), LiveTv.source?.let { p -> p.name + (groups?.let { g -> " · " + channelCount(g.distinctBy { it.name }.flatMap { it.channels }.distinctBy { it.url }.size) } ?: "") }) {
            if (Lay.phone && sources.size > 1) sources.forEach { s -> org.phoenicx.nova.ui.screens.SortChip(s.name, s.key == LiveTv.source?.key) { nav.gridPos.remove("live"); LiveTv.show(s) } }
        }
        // From more than one place: a chip for each. On a TV above the first tiles, where "up" finds them
        if (!Lay.phone && sources.size > 1) androidx.compose.foundation.layout.Row(Modifier.padding(start = Lay.side, end = Lay.side, bottom = 8.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
            sources.forEach { s -> org.phoenicx.nova.ui.screens.SortChip(s.name, s.key == LiveTv.source?.key) { nav.gridPos.remove("live"); LiveTv.show(s) } }
        }
        when {
            LiveTv.source == null -> CenterMessage(tr("No playlist is active"), tr("Choose or add one under Settings → IPTV M3U")) {
                NovaButton(tr("IPTV M3U"), primary = true) { nav.push(Screen.Playlists) }
            }
            groups == null && LiveTv.error != null -> CenterMessage(tr("Couldn't load the channels"), LiveTv.error) {
                NovaButton(tr("Try again"), Icons.Outlined.Refresh, primary = true) { LiveTv.open(now = true) }
            }
            groups == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Box(Modifier.size(90.dp)) { NovaLoader() } }
            else -> LazyVerticalGrid(
                state = grid,
                columns = if (Lay.phone) GridCells.Adaptive(160.dp) else GridCells.FixedSize((UiScale.landscapeWidth * 0.8f).dp),
                contentPadding = PaddingValues(start = Lay.side, end = Lay.side, top = 14.dp, bottom = Lay.listBottom(40.dp)),
                horizontalArrangement = Arrangement.spacedBy(if (Lay.phone) 12.dp else 20.dp),
                verticalArrangement = Arrangement.spacedBy(if (Lay.phone) 12.dp else 20.dp),
                modifier = Modifier.fillMaxSize().wrapRowFocus(),
            ) {
                items(groups.size, key = { groups[it].name }) { i ->
                    val g = groups[i]
                    FocusSurface(
                        onClick = { nav.gridPos.remove("live:" + g.name); nav.push(Screen.LiveGroup(g.name)) }, modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
                        shape = RoundedCornerShape(16.dp), focusRequester = gf.req(i), onFocused = { gf.focused(i) },
                    ) { focused ->
                        // PHOENIXA's own colours, a little different from tile to tile
                        val turn = listOf(0.42f to 0.16f, 0.30f to 0.30f, 0.18f to 0.42f)[i % 3]
                        Box(
                            Modifier.fillMaxSize().background(Nova.Surface)
                                .background(Brush.linearGradient(listOf(Nova.Cyan.copy(alpha = turn.first + if (focused) 0.25f else 0f), Nova.Violet.copy(alpha = turn.second + if (focused) 0.25f else 0f))))
                                .border(1.dp, Nova.Stroke, RoundedCornerShape(16.dp)).padding(12.dp),
                        ) {
                            Icon(Icons.Outlined.LiveTv, null, tint = Color.White.copy(alpha = 0.55f), modifier = Modifier.align(Alignment.TopEnd).size(20.dp))
                            Column(Modifier.align(Alignment.BottomStart)) {
                                Text(g.name, style = NovaType.Section, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(channelCount(g.channels.size), style = NovaType.Label, color = Color.White.copy(alpha = 0.75f), maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** One group's channels with their logos */
@Composable
fun LiveGroupScreen(nav: Navigator, name: String) {
    // (The list stays as it was opened, also when the playlist is being read again meanwhile)
    LaunchedEffect(Unit) { if (LiveTv.groups == null) LiveTv.open() }
    val list = LiveTv.groups?.firstOrNull { it.name == name }?.channels
    val gf = rememberGridFocus(nav, "live:$name")
    val grid = rememberLazyGridState()
    GridFocusEffect(gf, !list.isNullOrEmpty()) { grid.scrollToItem(it.coerceIn(0, (list?.size ?: 1) - 1)) }
    // Back from the player: at the channel that was on last (it can have been changed there)
    val back = remember { FocusRequester() }
    var land by remember { mutableIntStateOf(-1) }
    val watching = org.phoenicx.nova.player.PlayerHost.isOpen
    LaunchedEffect(watching) {
        if (watching) return@LaunchedEffect
        val i = LiveTv.playingIndex
        if (i >= 0 && list != null && LiveTv.playing.getOrNull(i)?.group == name) land = list.indexOf(LiveTv.playing[i])
        LiveTv.playingIndex = -1
    }
    LaunchedEffect(land) {
        if (land < 0) return@LaunchedEffect
        if (grid.layoutInfo.visibleItemsInfo.none { it.index == land }) runCatching { grid.scrollToItem(land) }
        repeat(6) { delay(80); if (runCatching { back.requestFocus() }.isSuccess) { land = -1; return@LaunchedEffect } }
        land = -1
    }
    Column(Modifier.fillMaxSize()) {
        TopNav(nav, Screen.LiveTv)
        PageHeader(name, list?.let { channelCount(it.size) }) {}
        if (list == null) {
            if (LiveTv.groups != null) CenterMessage(tr("This group isn't in the playlist any more"), null) { NovaButton(tr("Live TV"), primary = true) { nav.back() } }
            return@Column
        }
        LazyVerticalGrid(
            state = grid,
            columns = if (Lay.phone) GridCells.Adaptive(104.dp) else GridCells.Adaptive((UiScale.landscapeWidth * 0.56f).dp),
            contentPadding = PaddingValues(start = Lay.side, end = Lay.side, top = 14.dp, bottom = Lay.listBottom(40.dp)),
            horizontalArrangement = Arrangement.spacedBy(if (Lay.phone) 10.dp else 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxSize().wrapRowFocus(),
        ) {
            items(list.size) { i ->
                val c = list[i]
                // Phones: a tap on the name counts too
                val named = if (NovaApp.instance.isTv) Modifier else Modifier.clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null) { org.phoenicx.nova.player.PlayerHost.openLive(list, i) }
                Column(Modifier.fillMaxWidth().then(named), horizontalAlignment = Alignment.CenterHorizontally) {
                    FocusSurface(
                        onClick = { org.phoenicx.nova.player.PlayerHost.openLive(list, i) }, modifier = Modifier.fillMaxWidth().aspectRatio(1.5f),
                        shape = RoundedCornerShape(14.dp), focusRequester = if (land == i) back else gf.req(i), onFocused = { gf.focused(i) },
                    ) { focused -> ChannelLogo(c, Modifier.fillMaxSize().background(if (focused) Color(0x38FFFFFF) else Color(0x1AFFFFFF)).border(1.dp, Nova.Stroke, RoundedCornerShape(14.dp)).padding(12.dp)) }
                    Spacer(Modifier.height(7.dp))
                    Text(c.name, style = NovaType.Label, color = Nova.Text, maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                    // The server's Live TV knows what's on
                    if (c.now != null) Text(c.now, style = NovaType.Label.copy(fontSize = androidx.compose.ui.unit.TextUnit(11f, androidx.compose.ui.unit.TextUnitType.Sp)), color = Nova.TextFaint, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

/** The channel's logo; without one (or while it loads) the first letters of its name */
@Composable
fun ChannelLogo(c: Channel, modifier: Modifier = Modifier) {
    var there by remember(c.logo) { mutableStateOf(false) }
    Box(modifier, contentAlignment = Alignment.Center) {
        if (!there) Text(
            c.name.split(' ', '-').filter { it.isNotEmpty() && it[0].isLetterOrDigit() }.take(2).joinToString("") { it.take(1) }.uppercase().ifEmpty { "TV" },
            style = NovaType.Title, color = Nova.Cyan, maxLines = 1,
        )
        if (c.logo != null) AsyncImage(c.logo, null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize(), onSuccess = { there = true })
    }
}

fun channelCount(n: Int): String = if (n == 1) tr("1 channel") else tr("{0} channels", n)
