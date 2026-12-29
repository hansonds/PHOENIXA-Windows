@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package org.phoenicx.nova.ui.screens

import org.phoenicx.nova.i18n.tr

import androidx.compose.ui.focus.onFocusChanged
import org.phoenicx.nova.platform.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AddAPhoto
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.ImageSearch
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Lan
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SpaceDashboard
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.ToggleOff
import androidx.compose.material.icons.outlined.ToggleOn
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.phoenicx.nova.NovaApp
import org.phoenicx.nova.data.ActivityEntry
import org.phoenicx.nova.data.AdminApi
import org.phoenicx.nova.data.DeviceEntry
import org.phoenicx.nova.data.LibProvider
import org.phoenicx.nova.data.LibraryForm
import org.phoenicx.nova.data.NowPlaying
import org.phoenicx.nova.data.ServerUser
import org.phoenicx.nova.data.TorviaAdminInfo
import org.phoenicx.nova.data.VirtualFolder
import org.phoenicx.nova.ui.Navigator
import org.phoenicx.nova.ui.Screen
import org.phoenicx.nova.ui.components.CenterMessage
import org.phoenicx.nova.ui.components.FocusSurface
import org.phoenicx.nova.ui.components.NovaButton
import org.phoenicx.nova.ui.components.NovaLoader
import org.phoenicx.nova.ui.components.NovaTextField
import org.phoenicx.nova.ui.components.ProgressBar
import org.phoenicx.nova.ui.components.TopNav
import org.phoenicx.nova.ui.components.formatTime
import org.phoenicx.nova.ui.theme.Lay
import org.phoenicx.nova.ui.theme.Nova
import org.phoenicx.nova.ui.theme.NovaType

private val admin get() = AdminApi(NovaApp.instance.api)

/** Which part of the dashboard was open, kept while you visit other pages */
internal object DashMemory {
    var tab by mutableIntStateOf(0)
    /** Which of Torvia's parts is open (the menu lists them under Torvia) */
    var torviaPart by mutableIntStateOf(0)
}

private val torviaParts get() = listOf(tr("Overview"), tr("Library & playback"), tr("Search & Add"), tr("Notifications"), tr("Live TV"), tr("Version"))

/** For the developer self-test only: pick a Torvia part, and change + save settings like the page does */
internal object TorviaHook {
    var setAndSave: ((Map<String, Any?>) -> Unit)? = null
}

/**
 * Dashboard (server admins only): everything the Jellyfin dashboard can do, arranged simply:
 * an overview, who's watching, users, libraries, playback, devices, activity, scheduled tasks,
 * plugins, server settings, networking, API keys, logs, backups and (when the server has it) Torvia.
 */
@Composable
fun DashboardScreen(nav: Navigator) {
    var tab by DashMemory::tab
    // Torvia only when the server has the plugin; Backups only on Jellyfin 10.11+
    var torvia by remember { mutableStateOf<TorviaAdminInfo?>(null) }
    var torviaReload by remember { mutableIntStateOf(0) }
    var hasBackups by remember { mutableStateOf(false) }
    LaunchedEffect(torviaReload) { torvia = runCatching { admin.torvia() }.getOrNull() }
    LaunchedEffect(Unit) { hasBackups = full.backups() != null }

    val sections = buildList {
        add(DashSection(0, tr("Overview"), Icons.Outlined.SpaceDashboard))
        // Torvia brings the titles in, so it comes first
        if (torvia != null) add(DashSection(14, "Torvia", Icons.Outlined.AutoAwesome))
        add(DashSection(1, tr("Watching now"), Icons.Outlined.PlayCircleOutline))
        add(DashSection(2, tr("Users"), Icons.Outlined.People))
        add(DashSection(3, tr("Libraries"), Icons.Outlined.VideoLibrary))
        add(DashSection(4, tr("Playback"), Icons.Outlined.Tune))
        add(DashSection(5, tr("Devices"), Icons.Outlined.Devices))
        add(DashSection(6, tr("Activity"), Icons.Outlined.History))
        add(DashSection(7, tr("Scheduled tasks"), Icons.Outlined.Schedule))
        add(DashSection(8, tr("Plugins"), Icons.Outlined.Extension))
        add(DashSection(9, tr("Server"), Icons.Outlined.Settings))
        add(DashSection(10, tr("Networking"), Icons.Outlined.Lan))
        add(DashSection(11, tr("API keys"), Icons.Outlined.Key))
        add(DashSection(12, tr("Logs"), Icons.Outlined.Description))
        if (hasBackups) add(DashSection(13, tr("Backups"), Icons.Outlined.Backup))
    }
    val shown = sections.firstOrNull { it.id == tab }?.id ?: 0

    // Dialogs are drawn over the whole page (not just the part they belong to)
    val pageScope = rememberCoroutineScope()
    val overlays = remember { OverlayHost(FocusRequester(), pageScope) }
    CompositionLocalProvider(LocalOverlays provides overlays) {
        Box(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().then(if (isTv) Modifier.onFocusChanged { overlays.pageHasFocus = it.hasFocus }.focusRequester(overlays.page).focusGroup() else Modifier)) {
                TopNav(nav, Screen.Dashboard)
                if (Lay.phone) {
                    PageHeader(tr("Dashboard"), null) {}
                    val chips = rememberLazyListState()
                    val at = sections.indexOfFirst { it.id == shown }
                    // Opened from the Overview: bring its name into view in the row
                    LaunchedEffect(at) { if (at >= 0) chips.animateScrollToItem((at - 1).coerceAtLeast(0)) }
                    LazyRow(state = chips, contentPadding = PaddingValues(horizontal = Lay.side), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(sections, key = { it.id }) { sec -> SortChip(sec.title, shown == sec.id) { tab = sec.id } }
                    }
                    Spacer(Modifier.height(12.dp))
                    Box(Modifier.weight(1f)) { DashContent(shown, torvia, { tab = it }) { torviaReload++ } }
                } else {
                    Row(Modifier.fillMaxSize()) {
                        // TV and tablets on their side: the side menu
                        Column(
                            Modifier.padding(start = Lay.side, top = 4.dp, bottom = 16.dp).width(216.dp).fillMaxHeight()
                                .clip(RoundedCornerShape(22.dp)).background(Color(0x14FFFFFF)).border(1.dp, Nova.Stroke, RoundedCornerShape(22.dp))
                                .verticalScroll(rememberScrollState()).padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(tr("DASHBOARD"), style = NovaType.Caption, color = Nova.TextFaint, modifier = Modifier.padding(start = 12.dp, top = 6.dp, bottom = 8.dp))
                            sections.forEach { sec ->
                                SideItem(sec, shown == sec.id) { tab = sec.id; if (sec.id == 14) DashMemory.torviaPart = 0 }
                                if (sec.id == 14) torviaParts.forEachIndexed { i, name ->
                                    if (i > 0) SideSubItem(name, shown == 14 && DashMemory.torviaPart == i) { DashMemory.torviaPart = i; tab = 14 }
                                }
                            }
                        }
                        Spacer(Modifier.width(16.dp))
                        Box(Modifier.weight(1f).fillMaxHeight()) { DashContent(shown, torvia, { tab = it }) { torviaReload++ } }
                    }
                }
            }
            overlays.list.forEach { o -> Box(Modifier.fillMaxSize().imePadding()) { o() } }
        }
    }
}

private class OverlayHost(val page: FocusRequester, val scope: kotlinx.coroutines.CoroutineScope) {
    var pageHasFocus = false
    val list = mutableStateListOf<@Composable () -> Unit>()
}
private val LocalOverlays = staticCompositionLocalOf<OverlayHost?> { null }

/** Shows a dialog over the whole Dashboard, above whatever part of it asked for it */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
private fun Overlay(content: @Composable () -> Unit) {
    val host = LocalOverlays.current ?: return
    val latest = rememberUpdatedState(content)
    DisposableEffect(host) {
        val shown: @Composable () -> Unit = { latest.value() }
        // Remote: remember what was highlighted, to go back to it when the dialog closes
        if (isTv) runCatching { host.page.saveFocusedChild() }
        host.list.add(shown)
        onDispose {
            host.list.remove(shown)
            if (isTv && host.list.isEmpty()) host.scope.launch {
                // Back to what was highlighted, else somewhere on the page. The closing box may hold on to the
                // highlight for a moment (slow sticks), so try until the page really has it.
                for (i in 0 until 15) {
                    delay(80)
                    if (host.pageHasFocus || host.list.isNotEmpty()) break
                    if (i < 8) runCatching { host.page.restoreFocusedChild() }
                    delay(20)
                    if (!host.pageHasFocus && i >= 3) runCatching { host.page.requestFocus() }
                }
            }
        }
    }
}

/** "Are you sure?" over the whole page */
@Composable
private fun Ask(
    title: String, body: String, confirmText: String, onConfirm: () -> Unit, onDismiss: () -> Unit, icon: ImageVector = Icons.Outlined.DeleteOutline,
) = Overlay { ConfirmDialog(title, body, confirmText, onConfirm, onDismiss, icon) }

/** Remote: the highlight starts on this when a page inside the Dashboard opens (or on what was opened, when coming back) */
@Composable
private fun startFocus(on: Boolean = true): FocusRequester {
    val req = remember { FocusRequester() }
    if (isTv && on) LaunchedEffect(Unit) { repeat(8) { delay(50); if (runCatching { req.requestFocus() }.isSuccess) return@LaunchedEffect } }
    return req
}

// ---------- This device ----------

private fun toast(text: String) = org.phoenicx.nova.platform.Toast.show(text)
private fun copyText(text: String) { org.phoenicx.nova.platform.Os.copy(text) }
private fun openUrl(url: String) { org.phoenicx.nova.platform.Os.openUrl(url) }

private val isTv get() = NovaApp.instance.isTv

/** Space at the left of a part's content: phones have no side menu there */
private val startPad get() = if (Lay.phone) Lay.side else 4.dp

/** How tall a list inside a dialog may get */
@Composable
private fun dialogListHeight() = with(androidx.compose.ui.platform.LocalDensity.current) {
    (org.phoenicx.nova.ui.theme.LocalWindowSizePx.current.height * 0.38f).toDp().coerceAtLeast(160.dp)
}

/** Buttons side by side; they continue on the next line when there isn't room */
@Composable
private fun Buttons(gap: androidx.compose.ui.unit.Dp = 10.dp, content: @Composable () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(gap), verticalArrangement = Arrangement.spacedBy(gap)) { content() }
}

/** A text box with its button beside it (below it on phones) */
@Composable
private fun FieldAndButton(field: @Composable () -> Unit, button: @Composable () -> Unit) {
    if (Lay.phone) Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { field(); button() }
    else Row(verticalAlignment = Alignment.Bottom) {
        Box(Modifier.weight(1f)) { field() }
        Spacer(Modifier.width(10.dp))
        button()
    }
}

/** Facts to read: on a TV the remote can land on it, so the page scrolls to it */
@Composable
private fun InfoPanel(content: @Composable ColumnScope.() -> Unit) { if (isTv) FocusCard(content) else Panel(content = content) }

private data class DashSection(val id: Int, val title: String, val icon: ImageVector)

@Composable
private fun SideItem(sec: DashSection, selected: Boolean, onClick: () -> Unit) {
    FocusSurface(onClick = onClick, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), focusedScale = 1.02f, borderWidth = 0.dp, glow = false) { focused ->
        Row(
            Modifier.fillMaxWidth()
                .background(
                    when {
                        selected -> Nova.Cyan.copy(alpha = 0.18f)
                        focused -> Color(0x1FFFFFFF)
                        else -> Color.Transparent
                    }
                )
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(sec.icon, null, tint = if (selected) Nova.Cyan else Nova.TextDim, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(12.dp))
            org.phoenicx.nova.ui.components.FitText(sec.title, NovaType.Button.copy(fontSize = 14.sp), if (selected) Nova.Text else Nova.TextDim)
        }
    }
}

/** One of Torvia's parts, under Torvia in the menu */
@Composable
private fun SideSubItem(name: String, selected: Boolean, onClick: () -> Unit) {
    FocusSurface(onClick = onClick, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), focusedScale = 1.02f, borderWidth = 0.dp, glow = false) { focused ->
        Text(
            name, style = NovaType.Label.copy(fontSize = 13.sp), color = if (selected) Nova.Cyan else Nova.TextDim, maxLines = 1,
            modifier = Modifier.fillMaxWidth().background(if (focused) Color(0x1FFFFFFF) else Color.Transparent).padding(start = 44.dp, end = 10.dp, top = 7.dp, bottom = 7.dp),
        )
    }
}

@Composable
private fun DashContent(id: Int, torvia: TorviaAdminInfo?, go: (Int) -> Unit, reloadTorvia: () -> Unit) {
    when (id) {
        1 -> NowPlayingTab()
        2 -> UsersSection()
        3 -> LibrariesSection()
        4 -> PlaybackSection()
        5 -> DevicesTab()
        6 -> ActivityTab()
        7 -> TasksSection()
        8 -> PluginsSection()
        9 -> ServerSettingsSection()
        10 -> NetworkSection()
        11 -> ApiKeysSection()
        12 -> LogsSection()
        13 -> BackupsSection()
        14 -> torvia?.let { TorviaTab(it, reloadTorvia) }
        else -> OverviewSection(go, torvia != null)
    }
}

// ---------- Shared bits ----------

@Composable
private fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0x1AFFFFFF))
            .border(1.dp, Nova.Stroke, RoundedCornerShape(18.dp)).padding(16.dp),
        content = content,
    )
}

/** A card that the TV remote can land on (so long lists scroll), but that does nothing when pressed */
@Composable
private fun FocusCard(content: @Composable ColumnScope.() -> Unit) {
    FocusSurface(onClick = {}, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), focusedScale = 1.01f, glow = false) { focused ->
        Column(
            Modifier.fillMaxWidth().background(if (focused) Color(0x26FFFFFF) else Color(0x1AFFFFFF)).padding(16.dp),
            content = content,
        )
    }
}

@Composable
private fun Label(text: String) {
    Text(text.uppercase(), style = NovaType.Caption, color = Nova.TextFaint, modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 2.dp))
}

@Composable
private fun Note(text: String?, ok: Boolean = true) {
    if (text.isNullOrBlank()) return
    Text(text, style = NovaType.Body, color = if (ok) Nova.Cyan else Nova.Rose, modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp))
}

private fun listPadding() = PaddingValues(start = startPad, end = Lay.side, top = 6.dp, bottom = Lay.listBottom(80.dp))

private fun deviceIcon(app: String, device: String): ImageVector {
    val t = (app + " " + device).lowercase()
    return when {
        listOf("tv", "fire", "shield", "chromecast", "roku", "kodi").any { it in t } -> Icons.Outlined.Tv
        listOf("android", "ios", "iphone", "phone", "mobile", "sm-", "pixel").any { it in t } -> Icons.Outlined.PhoneAndroid
        listOf("web", "chrome", "firefox", "edge", "safari", "windows", "mac", "desktop").any { it in t } -> Icons.Outlined.Computer
        else -> Icons.Outlined.Devices
    }
}

// ---------- Now playing ----------

@Composable
private fun NowPlayingTab() {
    var list by remember { mutableStateOf<List<NowPlaying>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    // Follows playback live: asks the server again every 5 seconds
    LaunchedEffect(Unit) {
        while (true) {
            runCatching { admin.nowPlaying() }
                .onSuccess { list = it; error = null }
                .onFailure { if (list == null) error = it.message }
            delay(5000)
        }
    }
    val l = list
    when {
        error != null -> CenterMessage(tr("Couldn't load"), error)
        l == null -> NovaLoader()
        l.isEmpty() -> CenterMessage(tr("Nobody is watching right now"), tr("When someone plays something, it shows here with its progress."))
        else -> LazyColumn(contentPadding = listPadding(), verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxSize()) {
            items(l, key = { it.sessionId }) { NowPlayingCard(it) }
        }
    }
}

@Composable
private fun NowPlayingCard(p: NowPlaying) {
    FocusCard {
        // Device and app (like the server's own dashboard)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(deviceIcon(p.client, p.deviceName), null, tint = Nova.Text, modifier = Modifier.size(30.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(p.deviceName.ifBlank { tr("Unknown device") }, style = NovaType.Section, color = Nova.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(listOf(p.client, p.version).filter { it.isNotBlank() }.joinToString(" "), style = NovaType.Label, color = Nova.TextDim, maxLines = 1)
            }
            Box(Modifier.clip(RoundedCornerShape(14.dp)).background(Nova.Cyan.copy(alpha = 0.16f)).padding(horizontal = 12.dp, vertical = 4.dp)) {
                Text(p.userName, style = NovaType.Button, color = Nova.Cyan, maxLines = 1)
            }
        }
        Spacer(Modifier.height(14.dp))
        // What's playing, and the time above the bar
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text(p.title, style = NovaType.Section, color = Nova.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (p.subtitle.isNotBlank()) Text(p.subtitle, style = NovaType.Label, color = Nova.TextDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(12.dp))
            Text(
                formatTime(p.positionMs) + (if (p.durationMs > 0) " / " + formatTime(p.durationMs) else ""),
                style = NovaType.Button, color = Nova.Text,
            )
        }
        Spacer(Modifier.height(8.dp))
        ProgressBar(if (p.durationMs > 0) (p.positionMs.toFloat() / p.durationMs).coerceIn(0f, 1f) else 0f, Modifier.fillMaxWidth(), height = 6)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(if (p.paused) Icons.Outlined.Pause else Icons.Outlined.PlayArrow, null, tint = Nova.TextDim, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(listOf(if (p.paused) tr("Paused") else tr("Playing"), p.method).filter { it.isNotBlank() }.joinToString(" · "),
                style = NovaType.Label, color = Nova.TextDim)
        }
    }
}

// ---------- Activity ----------

@Composable
private fun ActivityTab() {
    var list by remember { mutableStateOf<List<ActivityEntry>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        while (true) {
            runCatching { admin.activity() }
                .onSuccess { list = it; error = null }
                .onFailure { if (list == null) error = it.message }
            delay(30_000)
        }
    }
    val l = list
    when {
        error != null -> CenterMessage(tr("Couldn't load"), error)
        l == null -> NovaLoader()
        l.isEmpty() -> CenterMessage(tr("No activity yet"))
        else -> LazyColumn(contentPadding = listPadding(), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxSize()) {
            items(l.size) { i ->
                val a = l[i]
                FocusCard {
                    Row(verticalAlignment = Alignment.Top) {
                        Box(
                            Modifier.padding(top = 6.dp).size(10.dp).clip(RoundedCornerShape(5.dp)).background(
                                when (a.severity) { "Error", "Critical" -> Nova.Rose; "Warning" -> Nova.Gold; else -> Nova.Cyan }
                            )
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(org.phoenicx.nova.i18n.ServerWords.show(a.name), style = NovaType.Body, color = Nova.Text, maxLines = 3, overflow = TextOverflow.Ellipsis)
                            if (a.overview.isNotBlank()) Text(org.phoenicx.nova.i18n.ServerWords.show(a.overview), style = NovaType.Label, color = Nova.TextDim, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(AdminApi.exact(a.date), style = NovaType.Label.copy(fontSize = 12.sp), color = Nova.TextFaint, maxLines = 1)
                    }
                }
            }
        }
    }
}

// ---------- Devices ----------

@Composable
private fun DevicesTab() {
    val scope = rememberCoroutineScope()
    val myId = NovaApp.instance.prefs.deviceId
    var list by remember { mutableStateOf<List<DeviceEntry>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var removing by remember { mutableStateOf<DeviceEntry?>(null) }
    var renaming by remember { mutableStateOf<DeviceEntry?>(null) }
    LaunchedEffect(reload) {
        runCatching { admin.devices() }.onSuccess { list = it; error = null }.onFailure { error = it.message }
    }

    Box(Modifier.fillMaxSize()) {
        val l = list
        when {
            error != null && l == null -> CenterMessage(tr("Couldn't load"), error)
            l == null -> NovaLoader()
            else -> LazyColumn(contentPadding = listPadding(), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxSize()) {
                item { Note(notice?.first, notice?.second ?: true) }
                // (One device can be listed once for each person who used it)
                items(l.size, key = { i -> l[i].id + "|" + i }) { i ->
                    val d = l[i]
                    DeviceRow(d, mine = d.id == myId, onRename = { renaming = d }, onRemove = { removing = d })
                }
            }
        }

        removing?.let { d ->
            Ask(
                title = tr("Remove {0}?", d.customName.ifBlank { d.name }),
                body = tr("This signs {0} out on that device. They can sign in again later.", d.userName.ifBlank { tr("the user") }),
                confirmText = tr("Remove"),
                onConfirm = {
                    removing = null
                    scope.launch {
                        notice = runCatching { admin.deleteDevice(d.id) }
                            .fold({ tr("Removed {0}.", d.customName.ifBlank { d.name }) to true }, { (it.message ?: tr("Couldn't remove it.")) to false })
                        reload++
                    }
                },
                onDismiss = { removing = null },
            )
        }
        renaming?.let { d ->
            RenameDialog(d.customName.ifBlank { d.name }, onDismiss = { renaming = null }, title = tr("Rename device"),
                hint = tr("The name shown on the server's dashboard. Leave it empty to use the device's own name.")) { name ->
                renaming = null
                scope.launch {
                    notice = runCatching { admin.renameDevice(d.id, name) }
                        .fold({ tr("Renamed to {0}.", name.ifBlank { d.name }) to true }, { (it.message ?: tr("Couldn't rename it.")) to false })
                    reload++
                }
            }
        }
    }
}

/** One device in a slim row: icon, name, app and who used it when, with small Rename / Remove buttons */
@Composable
private fun DeviceRow(d: DeviceEntry, mine: Boolean, onRename: () -> Unit, onRemove: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .background(if (mine) Nova.Cyan.copy(alpha = 0.10f) else Color(0x14FFFFFF))
            .border(1.dp, if (mine) Nova.Cyan.copy(alpha = 0.35f) else Nova.Stroke, RoundedCornerShape(14.dp))
            .padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(Color(0x1FFFFFFF)), contentAlignment = Alignment.Center) {
            Icon(deviceIcon(d.app, d.name), null, tint = if (mine) Nova.Cyan else Nova.Text, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(d.customName.ifBlank { d.name }, style = NovaType.Button, color = Nova.Text, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (mine) {
                    Spacer(Modifier.width(6.dp))
                    Text(tr("THIS DEVICE"), style = NovaType.Caption.copy(fontSize = 10.sp), color = Nova.Cyan)
                }
            }
            Text(
                listOf(d.app, d.appVersion).filter { it.isNotBlank() }.joinToString(" "),
                style = NovaType.Label.copy(fontSize = 12.sp), color = Nova.TextDim, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            // Who used it and when, on its own line so it's never cut off
            Text(
                listOf(d.userName, AdminApi.exact(d.lastActive)).filter { it.isNotBlank() }.joinToString("  ·  "),
                style = NovaType.Label.copy(fontSize = 12.sp), color = Nova.TextFaint, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        SmallIconButton(Icons.Outlined.Edit, onRename)
        // Signing out the device you're using would sign you out of PHOENIXA
        if (!mine) SmallIconButton(Icons.Outlined.DeleteOutline, onRemove)
    }
}

@Composable
private fun SmallIconButton(icon: ImageVector, onClick: () -> Unit) {
    FocusSurface(onClick = onClick, shape = RoundedCornerShape(12.dp), focusedScale = 1.1f, borderWidth = 0.dp, glow = false) { focused ->
        Box(Modifier.size(40.dp).background(if (focused) Nova.Focus else Color.Transparent), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = if (focused) Nova.OnFocus else Nova.TextDim, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun RenameDialog(
    current: String, onDismiss: () -> Unit, title: String = tr("Rename"),
    hint: String = "", onSave: (String) -> Unit,
)= Overlay {
    var name by remember { mutableStateOf(current) }
    val req = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(100); runCatching { req.requestFocus() } }
    BackHandler { onDismiss() }
    DialogFrame(onDismiss) {
        Text(title, style = NovaType.Title, color = Nova.Text)
        if (hint.isNotBlank()) { Spacer(Modifier.height(6.dp)); Text(hint, style = NovaType.Label, color = Nova.TextDim) }
        Spacer(Modifier.height(14.dp))
        NovaTextField(name, { name = it.take(60) }, tr("Name"), focusRequester = req, imeAction = ImeAction.Done, onDone = { onSave(name) })
        Spacer(Modifier.height(18.dp))
        Buttons(12.dp) {
            NovaButton(tr("Save"), Icons.Outlined.Edit, primary = true) { onSave(name) }
            NovaButton(tr("Cancel"), onClick = onDismiss)
        }
    }
}

// ---------- Torvia ----------

@Composable
private fun TorviaTab(t: TorviaAdminInfo, reload: () -> Unit) {
    // The same four parts as Torvia's own settings page on the server, plus its version and updates
    var part by DashMemory::torviaPart
    val st = remember { TorviaEdit() }
    LaunchedEffect(Unit) { st.load() }
    DisposableEffect(st) {
        TorviaHook.setAndSave = { m -> m.forEach { (k, v) -> st.set(k, v) }; st.save() }
        onDispose { TorviaHook.setAndSave = null }
    }
    Column(Modifier.fillMaxSize()) {
        SectionTop(if (part == 0 || Lay.phone) "Torvia" else "Torvia · ${torviaParts[part]}", tr("Version {0} · every Torvia setting, in one place", t.installedVersion ?: "?")) {
            if (st.dirty) {
                Text(tr("Unsaved changes"), style = NovaType.Label, color = Nova.Gold)
                NovaButton(tr("Save settings"), Icons.Outlined.Save, primary = true) { st.save() }
            }
        }
        // On a wide window the side menu lists these under Torvia
        if (Lay.phone) Row(Modifier.horizontalScroll(rememberScrollState()).padding(start = startPad, end = Lay.side, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            torviaParts.forEachIndexed { i, n ->
                SortChip(n, part == i) { part = i }
            }
        }
        Box(Modifier.padding(start = startPad)) { StatusLine(st.status) }
        if (st.cfg == null) {
            if (st.loadError != null) Box(Modifier.padding(start = startPad)) { Note(st.loadError, false) }
            else Box(Modifier.size(56.dp)) { NovaLoader() }
            return@Column
        }
        Box(Modifier.weight(1f)) {
            when (part) {
                0 -> TorviaOverview(st)
                1 -> TorviaLibrary(st)
                2 -> TorviaSearchPart(st)
                3 -> TorviaPushPart(st, t)
                4 -> TorviaLivePart(st)
                else -> SectionBody { TorviaVersion(t, reload) }
            }
        }
    }
}

/** Torvia's settings while you change them: what the server has, and what you changed */
private class TorviaEdit {
    val api = org.phoenicx.nova.data.TorviaSettingsApi(NovaApp.instance.api)
    var cfg by mutableStateOf<org.json.JSONObject?>(null)
    var loadError by mutableStateOf<String?>(null)
    val changes = androidx.compose.runtime.mutableStateMapOf<String, Any?>()
    val status = Status()
    var saved by mutableIntStateOf(0)
    val dirty get() = changes.isNotEmpty()
    private val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main + kotlinx.coroutines.SupervisorJob())

    suspend fun load() {
        runCatching { api.config() }.onSuccess { cfg = it; loadError = null }
            .onFailure { loadError = it.message ?: tr("Couldn't read Torvia's settings.") }
    }

    fun raw(k: String): Any? = if (changes.containsKey(k)) changes[k] else cfg?.opt(k)?.takeIf { it != org.json.JSONObject.NULL }
    fun s(k: String) = raw(k)?.toString() ?: ""
    fun b(k: String) = raw(k) == true
    fun i(k: String, def: Int) = (raw(k) as? Number)?.toInt() ?: raw(k)?.toString()?.toIntOrNull() ?: def
    fun ids(k: String): List<String> = when (val v = raw(k)) {
        is org.json.JSONArray -> (0 until v.length()).map { v.optString(it) }
        is List<*> -> v.map { it.toString() }
        else -> emptyList()
    }
    fun set(k: String, v: Any?) {
        val orig = cfg?.opt(k)?.takeIf { it != org.json.JSONObject.NULL }
            ?.let { o -> if (o is org.json.JSONArray) (0 until o.length()).map { o.optString(it) } else o }
        if (orig?.toString() == v?.toString() || (orig == null && v == "")) changes.remove(k) else changes[k] = v
    }

    fun save(after: () -> Unit = {}) {
        if (!dirty) return
        val send = changes.mapValues { (_, v) -> if (v is List<*>) org.json.JSONArray(v) else v }
        scope.act(status, tr("Saved. Torvia uses the new settings right away."), after = { changes.clear(); load(); saved++; after() }) { api.save(send) }
    }
}

@Composable
private fun SaveBar(st: TorviaEdit) {
    if (!st.dirty) return
    Buttons(12.dp) {
        NovaButton(tr("Save settings"), Icons.Outlined.Save, primary = true) { st.save() }
        NovaButton(tr("Undo changes"), Icons.AutoMirrored.Outlined.Undo) { st.changes.clear() }
    }
}

/** A small copy button for a folder or a link */
@Composable
private fun CopyButton(text: String, label: String = tr("Copy")) {
    var done by remember { mutableStateOf(false) }
    LaunchedEffect(done) { if (done) { delay(1500); done = false } }
    NovaButton(if (done) tr("Copied ✓") else label, Icons.Outlined.ContentCopy, compact = true) {
        copyText(text); done = true
    }
}

@Composable
private fun KeyValue(k: String, v: String, color: Color = Nova.Text) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(k, style = NovaType.Label, color = Nova.TextDim, modifier = Modifier.weight(1f))
        Text(v, style = NovaType.Button, color = color)
    }
}

// ---------- Overview: sync, numbers, folders, bandwidth saved ----------

@Composable
private fun TorviaOverview(st: TorviaEdit) {
    with(org.phoenicx.nova.data.TorviaSettingsApi) {
        val scope = rememberCoroutineScope()
        var s by remember { mutableStateOf<org.json.JSONObject?>(null) }
        var err by remember { mutableStateOf<String?>(null) }
        var tick by remember { mutableIntStateOf(0) }
        var syncing by remember { mutableIntStateOf(0) }
        LaunchedEffect(tick) {
            runCatching { st.api.status() }.onSuccess { s = it; err = null }.onFailure { err = it.message }
        }
        // After "Sync now": look again every 5 seconds for a minute, like Torvia's page
        LaunchedEffect(syncing) { if (syncing > 0) repeat(12) { delay(5000); tick++ } }
        val syncStatus = rememberStatus()

        SectionBody {
            if (err != null) Note(tr("Couldn't read Torvia's status: {0}", err), false)
            val last = s?.objOf("last")
            val finished = last?.str("FinishedUtc")?.ifBlank { null }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                listOf("Movies", "Shows", "Episodes").forEach { k ->
                    Panel(Modifier.weight(1f)) {
                        Text(if (finished != null) "%,d".format(last?.int(k) ?: 0) else "—", style = NovaType.Title.copy(fontSize = if (Lay.phone) 19.sp else 26.sp), color = Nova.Text, maxLines = 1)
                        Text(when (k) { "Shows" -> tr("Series"); "Movies" -> tr("Movies"); else -> tr("Episodes") }, style = NovaType.Label, color = Nova.TextDim)
                    }
                }
            }
            Label(tr("Sync with TorBox"))
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Sync, null, tint = Nova.Cyan, modifier = Modifier.size(26.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (finished == null) tr("Not synced yet") else (if ((last?.bool("Ok") == true)) "● " else "✕ ") + tr("Last sync") + " " + AdminApi.ago(finished),
                            style = NovaType.Section, color = if (finished != null && !(last?.bool("Ok") == true)) Nova.Rose else Nova.Text,
                        )
                        val msg = last?.str("Message").orEmpty()
                        if (msg.isNotBlank()) Text(msg, style = NovaType.Label, color = if (finished != null && !(last?.bool("Ok") == true)) Nova.Rose else Nova.TextDim)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Buttons(12.dp) {
                    NovaButton(tr("Sync now"), Icons.Outlined.Sync, primary = true) {
                        scope.act(syncStatus, tr("Sync started. New titles show up when it's done."), after = { syncing++ }) { st.api.sync() }
                    }
                    val key = s?.str("refreshKey").orEmpty()
                    if (key.isNotBlank()) CopyButton(st.api.base(st.s("PublicServerUrl")) + "/PhoenicxTorBox/Refresh?key=" + key, tr("Copy refresh link"))
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    tr("The refresh link starts a sync when it's opened in any browser, without signing in. Keep it private."),
                    style = NovaType.Label.copy(fontSize = 12.sp), color = Nova.TextFaint,
                )
                StatusLine(syncStatus)
            }

            // Bandwidth saved this month
            s?.objOf("stats")?.let { stt ->
                val month = stt.long("MonthBytes")
                val hours = Math.round(stt.long("MonthSeconds") / 360.0) / 10.0
                val loc = org.phoenicx.nova.i18n.I18n.locale
                val monthName = java.text.SimpleDateFormat("LLLL yyyy", loc).format(java.util.Date())
                val nextMonth = java.text.SimpleDateFormat("d MMMM", loc).format(
                    java.util.Calendar.getInstance().apply { set(java.util.Calendar.DAY_OF_MONTH, 1); add(java.util.Calendar.MONTH, 1) }.time
                )
                Label(tr("Bandwidth saved · {0}", monthName))
                InfoPanel {
                    Text(size(month * 2), style = NovaType.Title.copy(fontSize = 32.sp), color = Nova.Cyan)
                    Text(tr("Server traffic avoided by streaming straight from TorBox"), style = NovaType.Label, color = Nova.TextDim)
                    Spacer(Modifier.height(10.dp))
                    KeyValue(tr("TorBox → server (download)"), size(month))
                    KeyValue(tr("Server → apps (upload)"), size(month))
                    KeyValue(tr("Total"), size(month * 2), Nova.Cyan)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        tr("{0} plays · {1} h watched · starts from zero on {2}", stt.int("MonthPlays") ?: 0, hours, nextMonth),
                        style = NovaType.Label.copy(fontSize = 12.sp), color = Nova.TextFaint,
                    )
                }
            }

            // Library folders to add in Libraries
            if (s != null) {
                Label(tr("Library folders"))
                Panel {
                    Text(
                        tr("Add each folder as its own library (Dashboard → Libraries → Add): type Movies for movie folders and Shows for series. Don't add the parent folder."),
                        style = NovaType.Label, color = Nova.TextDim,
                    )
                    Spacer(Modifier.height(10.dp))
                    val byTag = s!!.bool("byTag")
                    val rows = mutableListOf<Triple<String, String, String>>()
                    if (byTag) last?.arr("Tags").let { arr ->
                        org.phoenicx.nova.data.TorviaSettingsApi.run { arr.objects() }.forEach { tg ->
                            rows += Triple(tr("Tag"), tg.str("Tag") + " " + tr("· {0} titles", tg.int("Titles") ?: 0), tg.str("Path"))
                        }
                    }
                    rows += Triple(tr("Movies"), if (byTag) tr("Untagged movies") else tr("Movies"), s!!.str("moviesPath"))
                    rows += Triple(tr("Shows"), if (byTag) tr("Untagged shows") else tr("Shows"), s!!.str("showsPath"))
                    if (byTag && rows.size == 2) Text(tr("Tag folders appear here after a sync, once downloads on TorBox have tags."), style = NovaType.Label, color = Nova.TextFaint)
                    rows.forEach { (type, name, path) ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Badge(type, Nova.Cyan)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(name, style = NovaType.Button, color = Nova.Text)
                                Text(path, style = NovaType.Label.copy(fontSize = 12.sp, fontFamily = FontFamily.Monospace), color = Nova.TextDim)
                            }
                            CopyButton(path)
                        }
                    }
                    val skipped = last?.arr("Skipped")?.let { a -> (0 until a.length()).map { a.optString(it) } }.orEmpty()
                    if (skipped.isNotEmpty()) {
                        var open by remember { mutableStateOf(false) }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            (if (open) "▾ " else "▸ ") + tr("{0} file name(s) could not be read. Fix them with Name fixes (Library & playback).", skipped.size),
                            style = NovaType.Label, color = Nova.Gold,
                            modifier = Modifier.clip(RoundedCornerShape(8.dp)).then(Modifier.padding(2.dp)),
                        )
                        NovaButton(if (open) tr("Hide") else tr("Show them"), compact = true) { open = !open }
                        if (open) Text(skipped.joinToString("\n"), style = NovaType.Label.copy(fontSize = 12.sp, fontFamily = FontFamily.Monospace), color = Nova.TextDim)
                    }
                }
            }
            NovaButton(tr("Refresh"), Icons.Outlined.Refresh) { tick++ }
        }
    }
}

// ---------- Live TV: up to five playlists, and who gets them ----------

@Composable
private fun TorviaLivePart(st: TorviaEdit) {
    with(org.phoenicx.nova.data.TorviaSettingsApi) {
        val scope = rememberCoroutineScope()
        var users by remember { mutableStateOf<List<org.phoenicx.nova.data.AdminUser>>(emptyList()) }
        val checks = remember { List(5) { Status() } }
        LaunchedEffect(Unit) { users = runCatching { full.users() }.getOrDefault(emptyList()) }
        // Saved: your own Live TV shows it right away
        LaunchedEffect(st.saved) { if (st.saved > 0) org.phoenicx.nova.live.LiveTv.askServer() }

        SectionBody {
            if (st.cfg?.has("LivePlaylists") != true) { Note(tr("Live TV playlists need Torvia 2.0.0.6 or newer. Update Torvia first."), false); return@SectionBody }
            // Each playlist keeps its place: an empty one in the middle stays empty
            val slots = st.ids("LivePlaylists").map { runCatching { org.json.JSONObject(it) }.getOrDefault(org.json.JSONObject()) }.let { l -> List(5) { i -> l.getOrNull(i) ?: org.json.JSONObject() } }
            fun set(i: Int, name: String? = null, url: String? = null, on: Boolean? = null) {
                val l = slots.mapIndexed { n, o ->
                    val me = n == i
                    org.json.JSONObject().put("Name", if (me && name != null) name else o.optString("Name")).put("Url", if (me && url != null) url else o.optString("Url"))
                        .put("Enabled", if (me && on != null) on else o.optBoolean("Enabled"))
                }
                st.set("LivePlaylists", l.dropLastWhile { it.optString("Name").isEmpty() && it.optString("Url").isEmpty() && !it.optBoolean("Enabled") })
            }
            Text(tr("M3U playlists you add here show as Live TV for the people you choose, on all their devices. The links stay on the server."), style = NovaType.Label, color = Nova.TextDim, modifier = Modifier.padding(start = 4.dp))
            slots.forEachIndexed { i, o ->
                Label(tr("Playlist {0}", i + 1) + (o.optString("Name").trim().ifEmpty { null }?.let { " · $it" } ?: ""))
                Panel {
                    val url = o.optString("Url")
                    NovaTextField(o.optString("Name"), { set(i, name = it) }, tr("Name"), imeAction = ImeAction.Next)
                    Spacer(Modifier.height(8.dp))
                    // A new link is meant to be used: switched on with it
                    NovaTextField(url, { val u = it.trim(); set(i, url = u, on = if (url.isEmpty() && u.isNotEmpty()) true else if (u.isEmpty()) false else null) }, tr("M3U link"), placeholder = "https://…", imeAction = ImeAction.Done)
                    if (url.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        ToggleRow(tr("Switched on"), "", o.optBoolean("Enabled")) { set(i, on = it) }
                        Spacer(Modifier.height(10.dp))
                        Buttons(10.dp) {
                            NovaButton(tr("Check"), Icons.Outlined.Search, compact = true) {
                                val s = checks[i]
                                scope.launch {
                                    s.note = null; s.busy = true
                                    val r = runCatching { st.api.checkPlaylist(url) }
                                    s.busy = false
                                    s.note = r.fold({ if (it.bool("ok")) "✓ " + org.phoenicx.nova.live.channelCount(it.int("channels") ?: 0) to true else "✕ " + it.str("error") to false }, { "✕ " + (it.message ?: "") to false })
                                }
                            }
                            NovaButton(tr("Remove"), Icons.Outlined.DeleteOutline, compact = true) { checks[i].note = null; set(i, "", "", false) }
                        }
                        StatusLine(checks[i])
                    }
                }
            }
            Label(tr("Who gets them"))
            ToggleRow(tr("Every user on this server"), "", st.b("LiveAllowAllUsers")) { st.set("LiveAllowAllUsers", it) }
            if (!st.b("LiveAllowAllUsers")) {
                val allowed = st.ids("LiveAllowedUserIds")
                Text(tr("Admins aren't included by themselves: choose them too."), style = NovaType.Label, color = Nova.TextDim, modifier = Modifier.padding(start = 4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    users.forEach { u ->
                        val on = allowed.any { sameId(it, u.id) }
                        SortChip((if (on) "✓ " else "") + u.name + if (u.isAdmin) " " + tr("· admin") else "", on) {
                            val now = allowed.filterNot { sameId(it, u.id) }
                            st.set("LiveAllowedUserIds", if (on) now else now + u.id)
                        }
                    }
                }
            }
            SaveBar(st)
        }
    }
}

// ---------- Library & playback ----------

@Composable
private fun TorviaLibrary(st: TorviaEdit) {
    with(org.phoenicx.nova.data.TorviaSettingsApi) {
        val scope = rememberCoroutineScope()
        var plan by remember { mutableStateOf<org.json.JSONObject?>(null) }
        val keySt = rememberStatus()
        val checkSt = rememberStatus()
        val missSt = rememberStatus()
        var steps by remember { mutableStateOf<List<org.json.JSONObject>>(emptyList()) }
        LaunchedEffect(st.saved) { plan = runCatching { st.api.testKey() }.getOrNull() }

        SectionBody {
            Label(tr("TorBox connection"))
            Panel {
                Text(tr("The key stays on the server. Apps never see it. Find it at torbox.app → Settings → API key."), style = NovaType.Label, color = Nova.TextDim)
                Spacer(Modifier.height(10.dp))
                NovaTextField(st.s("TorBoxApiKey"), { st.set("TorBoxApiKey", it.trim()) }, tr("TorBox API key"), password = true, imeAction = ImeAction.Done)
                plan?.takeIf { it.bool("ok") && it.str("plan").isNotBlank() }?.let { p ->
                    Spacer(Modifier.height(10.dp))
                    KeyValue(tr("Plan"), p.str("plan"))
                    val exp = p.str("expiresUtc").ifBlank { null }
                    if (exp != null && p.str("plan") != "Free") {
                        val ms = AdminApi.parseUtc(exp)
                        if (ms != null) {
                            val days = Math.ceil((ms - System.currentTimeMillis()) / 86_400_000.0).toInt()
                            val left = when { days < 0 -> ""; days == 0 -> " " + tr("(today)"); days == 1 -> " " + tr("(1 day left)"); else -> " " + tr("({0} days left)", days) }
                            val date = java.text.SimpleDateFormat("d MMM yyyy", org.phoenicx.nova.i18n.I18n.locale).format(java.util.Date(ms))
                            KeyValue(
                                if (days < 0) tr("Expired") else if (p.bool("autoRenews")) tr("Renews") else tr("Expires"), date + left,
                                if (days < 0) Nova.Rose else if (days <= 7) Nova.Gold else Nova.Text,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                NovaButton(tr("Test key"), Icons.Outlined.Key, compact = true) {
                    if (st.changes.containsKey("TorBoxApiKey")) { keySt.note = tr("Save the new key first, then test it.") to false; return@NovaButton }
                    scope.launch {
                        keySt.busy = true
                        val r = runCatching { st.api.testKey() }.getOrNull()
                        keySt.busy = false
                        keySt.note = if (r == null) tr("Couldn't check the key.") to false else (if (r.bool("ok")) "✓ " else "✕ ") + r.str("message") to r.bool("ok")
                        if (r != null) plan = r
                    }
                }
                StatusLine(keySt)
            }

            Label(tr("Sync"))
            Panel {
                ChoiceRow(
                    tr("How often Torvia checks TorBox"), tr("For new and removed titles."),
                    listOf(30 to tr("Every 30 minutes"), 60 to tr("Every hour"), 120 to tr("Every 2 hours"), 180 to tr("Every 3 hours"), 360 to tr("Every 6 hours"),
                        720 to tr("Every 12 hours"), 1440 to tr("Once a day"), 0 to tr("Only at startup and with Sync now"))
                        .let { l -> if (l.none { it.first == st.i("SyncIntervalMinutes", 180) }) l + (st.i("SyncIntervalMinutes", 180) to tr("Every {0} minutes", st.i("SyncIntervalMinutes", 180))) else l }
                        .map { it.first.toString() to it.second },
                    st.i("SyncIntervalMinutes", 180).toString(),
                ) { st.set("SyncIntervalMinutes", it.toInt()) }
                Spacer(Modifier.height(10.dp))
                NovaTextField(st.s("TimeZone"), { st.set("TimeZone", it.trim()) }, tr("Time zone"), placeholder = tr("e.g. Asia/Kolkata or +05:30 (empty = the server's clock)"), imeAction = ImeAction.Done)
                Spacer(Modifier.height(6.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(tr("Used for the daily add limit and the monthly counter."), style = NovaType.Label.copy(fontSize = 12.sp), color = Nova.TextFaint)
                    NovaButton(tr("Use my time zone ({0})", java.util.TimeZone.getDefault().id), compact = true) { st.set("TimeZone", java.util.TimeZone.getDefault().id) }
                }
                Spacer(Modifier.height(10.dp))
                NovaTextField(st.s("LibraryPath"), { st.set("LibraryPath", it.trim()) }, tr("Library folder"), placeholder = tr("Empty = the default folder"), imeAction = ImeAction.Done)
                Text(tr("The folder on the server the titles are written to. Leave empty to use the default folder."), style = NovaType.Label.copy(fontSize = 12.sp), color = Nova.TextFaint)
            }

            Label(tr("Playback"))
            Text(tr("Video goes from TorBox to the app, not through the server."), style = NovaType.Label, color = Nova.TextDim, modifier = Modifier.padding(start = 4.dp))
            ToggleRow(tr("Play straight from TorBox"), tr("Apps open the TorBox link themselves."), st.b("DirectToClients")) { st.set("DirectToClients", it) }
            ToggleRow(
                tr("Convert when an app can't play the file"),
                tr("If a browser or app can't play a file's format (for example HEVC or DTS in a browser), Jellyfin converts it, through the server, instead of the app loading forever. Off = always send the file straight from TorBox."),
                st.b("ConvertWhenNeeded"),
            ) { st.set("ConvertWhenNeeded", it) }
            ToggleRow(tr("Nearest TorBox server for each viewer"), tr("Your TorBox CDN setting must be on Auto."), st.b("NearestServerPerViewer")) { st.set("NearestServerPerViewer", it) }
            NovaTextField(st.s("PublicServerUrl"), { st.set("PublicServerUrl", it.trim()) }, tr("Public server address"), placeholder = tr("e.g. https://jellyfin.example.com (leave empty unless videos don't start behind a reverse proxy)"), imeAction = ImeAction.Done)
            Panel {
                Text(tr("Check playback"), style = NovaType.Section, color = Nova.Text)
                Text(tr("Tests each step with one title. Can take up to a minute."), style = NovaType.Label, color = Nova.TextDim)
                Spacer(Modifier.height(10.dp))
                NovaButton(tr("Check playback"), Icons.Outlined.PlayCircleOutline, compact = true) {
                    steps = emptyList()
                    scope.act(checkSt, null) { steps = st.api.checkPlayback().arr("steps").objects() }
                }
                StatusLine(checkSt)
                steps.forEach { x ->
                    Row(Modifier.padding(top = 6.dp)) {
                        Text(if (x.bool("ok")) "✓ " else "✕ ", style = NovaType.Button, color = if (x.bool("ok")) Nova.Cyan else Nova.Rose)
                        Text(x.str("name") + ": " + x.str("detail"), style = NovaType.Label, color = Nova.Text)
                    }
                }
                if (steps.isNotEmpty() && steps.all { it.bool("ok") }) Text(
                    tr("The server side works. If an app still loads forever, the app can't play that file's format or can't reach TorBox."),
                    style = NovaType.Label.copy(fontSize = 12.sp), color = Nova.TextFaint, modifier = Modifier.padding(top = 6.dp),
                )
            }

            Label(tr("What to include"))
            Text(tr("Which TorBox downloads become library items."), style = NovaType.Label, color = Nova.TextDim, modifier = Modifier.padding(start = 4.dp))
            ToggleRow(tr("A folder for each TorBox tag"), tr("Each tag (e.g. movies, cinema, tv-shows) can be its own library. Keep movies and series in different tags."), st.b("FoldersByTag")) { st.set("FoldersByTag", it) }
            ToggleRow(tr("Usenet downloads"), "", st.b("IncludeUsenet")) { st.set("IncludeUsenet", it) }
            ToggleRow(tr("Web downloads"), "", st.b("IncludeWebDownloads")) { st.set("IncludeWebDownloads", it) }

            // (Torvia 3.0.0 and later)
            if (st.cfg?.has("FillTrailers") == true) {
                Label(tr("Missing details"))
                Text(tr("When Jellyfin finds none, Torvia looks on TMDB in the title's own language, English and other languages. For all your movie and TV libraries."), style = NovaType.Label, color = Nova.TextDim, modifier = Modifier.padding(start = 4.dp))
                ToggleRow(tr("Trailers"), "", st.b("FillTrailers")) { st.set("FillTrailers", it) }
                ToggleRow(tr("Posters"), "", st.b("FillPosters")) { st.set("FillPosters", it) }
                ToggleRow(tr("Backdrops"), "", st.b("FillBackdrops")) { st.set("FillBackdrops", it) }
                ToggleRow(tr("Logos"), "", st.b("FillLogos")) { st.set("FillLogos", it) }
                // (Torvia 3.0.1 and later)
                if (st.cfg?.has("FillBestRated") == true) ToggleRow(
                    tr("Indian movies and series: best rated picture in any language"),
                    tr("For movies and series made in Malayalam, Tamil, Hindi, Telugu or Kannada, and the pictures switched on above. Other titles use English. New titles get it by themselves; for the ones you have, use Dashboard → Libraries → {0}.", tr("Refresh all details & pictures")),
                    st.b("FillBestRated"),
                ) { st.set("FillBestRated", it) }
                if (st.s("TmdbApiKey").isBlank()) Note(tr("Needs the TMDB API key under Search & Add."), false)
                Text(tr("Nothing you already have is replaced. New titles are done by themselves."), style = NovaType.Label.copy(fontSize = 12.sp), color = Nova.TextFaint, modifier = Modifier.padding(start = 4.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // (Above the button: below it the phone's bar can cover the answer)
                    StatusLine(missSt)
                    NovaButton(tr("Look for the titles you have"), Icons.Outlined.ImageSearch, compact = true) {
                        val mine = listOf("FillTrailers", "FillPosters", "FillBackdrops", "FillLogos", "FillBestRated", "TmdbApiKey")
                        if (mine.any { st.changes.containsKey(it) }) { missSt.note = tr("Save your changes first.") to false; return@NovaButton }
                        scope.act(missSt, tr("Started. With many titles it can take a while.")) {
                            full.libraries().filter { it.type in setOf(null, "movies", "tvshows", "mixed") }.forEach { full.findMissing(it.itemId) }
                        }
                    }
                }
            }

            Label(tr("Name fixes"))
            Text(tr("Only needed when a title comes out wrong. One per line:  text in the TorBox name = Title (Year)"), style = NovaType.Label, color = Nova.TextDim, modifier = Modifier.padding(start = 4.dp))
            LongTextRow(tr("Name fixes"), st.s("NameFixes"), mono = true) { st.set("NameFixes", it) }

            SaveBar(st)
        }
    }
}

// ---------- Search & Add ----------

@Composable
private fun TorviaSearchPart(st: TorviaEdit) {
    with(org.phoenicx.nova.data.TorviaSettingsApi) {
        val scope = rememberCoroutineScope()
        var status by remember { mutableStateOf<org.json.JSONObject?>(null) }
        var users by remember { mutableStateOf<List<org.phoenicx.nova.data.AdminUser>>(emptyList()) }
        var adds by remember { mutableStateOf<List<org.json.JSONObject>>(emptyList()) }
        var addsTick by remember { mutableIntStateOf(0) }
        var removeAsk by remember { mutableStateOf<org.json.JSONObject?>(null) }
        val addSt = rememberStatus()
        LaunchedEffect(st.saved) {
            status = runCatching { st.api.searchStatus() }.getOrNull()
            users = runCatching { full.users() }.getOrDefault(emptyList())
        }
        LaunchedEffect(addsTick) { adds = runCatching { st.api.adds(30).arr("items").objects() }.getOrDefault(emptyList()) }

        Box(Modifier.fillMaxSize()) {
            SectionBody {
                Panel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Search, null, tint = Nova.Cyan, modifier = Modifier.size(26.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            val ready = status?.bool("ready") == true
                            Text(
                                when { status == null -> tr("Search & Add"); ready -> tr("● Ready"); else -> tr("Needs a TMDB key below and the TorBox key (Library & playback)") },
                                style = NovaType.Section, color = if (status != null && !ready) Nova.Rose else Nova.Text,
                            )
                            Text(
                                tr("Allowed users search a title, pick a release TorBox already has, and it's added to TorBox with a tag. Torvia then brings it into the library."),
                                style = NovaType.Label, color = Nova.TextDim,
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    val web = st.api.base(st.s("PublicServerUrl")) + "/TorviaSearch/Web"
                    Text(web, style = NovaType.Label.copy(fontFamily = FontFamily.Monospace, fontSize = 12.sp), color = Nova.TextDim)
                    Spacer(Modifier.height(8.dp))
                    Buttons(10.dp) {
                        NovaButton(tr("Open the web page"), Icons.Outlined.Search, compact = true) { openUrl(web) }
                        CopyButton(web, tr("Copy link"))
                    }
                }

                Label(tr("Keys & sources"))
                NovaTextField(st.s("TmdbApiKey"), { st.set("TmdbApiKey", it.trim()) }, tr("TMDB API key"), password = true, placeholder = tr("themoviedb.org → Settings → API (v3 key or v4 token)"), imeAction = ImeAction.Done)
                NovaTextField(st.s("TorrentioUrl"), { st.set("TorrentioUrl", it.trim()) }, tr("Torrentio address"), placeholder = "https://torrentio.strem.fun", imeAction = ImeAction.Done)
                Text(tr("Default https://torrentio.strem.fun. A configured Torrentio link works too."), style = NovaType.Label.copy(fontSize = 12.sp), color = Nova.TextFaint, modifier = Modifier.padding(start = 4.dp))
                NovaTextField(st.s("TorrentioUrl2"), { st.set("TorrentioUrl2", it.trim()) }, tr("Second source (optional)"), placeholder = tr("Install or manifest link"), imeAction = ImeAction.Done)
                Text(
                    tr("Searched together with the first, and the results are joined. Use it for a Torrentio link set up for other languages or sites, or another Torrentio-style source."),
                    style = NovaType.Label.copy(fontSize = 12.sp), color = Nova.TextFaint, modifier = Modifier.padding(start = 4.dp),
                )

                Label(tr("Tags"))
                Text(tr("Use the same tags as your library folders."), style = NovaType.Label, color = Nova.TextDim, modifier = Modifier.padding(start = 4.dp))
                NovaTextField(st.s("Tags"), { st.set("Tags", it) }, tr("Tags users can pick"), placeholder = tr("Comma separated, e.g. movies, tv-shows, cinema"), imeAction = ImeAction.Done)
                val tagList = st.s("Tags").split(',').map { it.trim() }.filter { it.isNotEmpty() }
                if (tagList.isNotEmpty()) {
                    ChoiceRow(tr("Default tag for movies"), "", tagList.map { it to it }.let { l -> if (st.s("MovieTag") in tagList || st.s("MovieTag").isBlank()) l else l + (st.s("MovieTag") to st.s("MovieTag")) }, st.s("MovieTag")) { st.set("MovieTag", it) }
                    ChoiceRow(tr("Default tag for TV shows"), "", tagList.map { it to it }.let { l -> if (st.s("TvTag") in tagList || st.s("TvTag").isBlank()) l else l + (st.s("TvTag") to st.s("TvTag")) }, st.s("TvTag")) { st.set("TvTag", it) }
                }

                Label(tr("Who can use it"))
                Text(tr("Admins can always use it, with no daily limit."), style = NovaType.Label, color = Nova.TextDim, modifier = Modifier.padding(start = 4.dp))
                ToggleRow(tr("Every user on this server"), "", st.b("AllowAllUsers")) { st.set("AllowAllUsers", it) }
                if (!st.b("AllowAllUsers")) {
                    val allowed = st.ids("AllowedUserIds")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        users.forEach { u ->
                            val on = u.isAdmin || allowed.any { sameId(it, u.id) }
                            SortChip((if (on) "✓ " else "") + u.name + if (u.isAdmin) " " + tr("· admin") else "", on) {
                                if (u.isAdmin) return@SortChip
                                val now = allowed.filterNot { sameId(it, u.id) }
                                st.set("AllowedUserIds", if (on) now else now + u.id)
                            }
                        }
                    }
                }
                NumberRow(
                    tr("Daily limit per user"), tr("Titles one user may add per day. Resets at midnight in the time zone set in Library & playback."),
                    st.i("DailyLimitPerUser", 10), 1, 0, 500, show = { if (it == 0) tr("No limit") else it.toString() },
                ) { st.set("DailyLimitPerUser", it) }

                Label(tr("Options"))
                ToggleRow(
                    tr("Users can add their own magnet link or torrent file"),
                    tr("They pick the movie or show and a tag for it. If TorBox doesn't have it cached, TorBox downloads it, which uses one of your download slots. Admins can always do this."),
                    st.b("AllowOwnTorrents"),
                ) { st.set("AllowOwnTorrents", it) }
                ToggleRow(tr("Show CAM/TS releases"), tr("Marked ⚠️ and always listed last."), st.b("ShowCam")) { st.set("ShowCam", it) }
                ToggleRow(tr("Stream link for apps after adding"), tr("Apps can offer \"Play now\" before the library has the title."), st.b("ReturnStreamLink")) { st.set("ReturnStreamLink", it) }
                SaveBar(st)

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { Label(tr("Recent adds")) }
                    NovaButton(tr("Refresh"), Icons.Outlined.Refresh, compact = true) { addsTick++ }
                }
                StatusLine(addSt)
                Panel {
                    if (adds.isEmpty()) Text(tr("Nothing added yet."), style = NovaType.Label, color = Nova.TextDim)
                    adds.forEach { a ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(a.str("name").ifBlank { a.str("title") }, style = NovaType.Button, color = Nova.Text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                                    Spacer(Modifier.width(8.dp))
                                    if (a.str("tag").isNotBlank()) Badge(a.str("tag"), Nova.Cyan)
                                }
                                val pct = a.int("downloadPercent")
                                Text(
                                    listOfNotNull(
                                        a.str("userName"),
                                        a.str("when").ifBlank { null }?.let { AdminApi.ago(it) },
                                        a.str("quality").ifBlank { null },
                                        a.long("size").takeIf { it > 0 }?.let { size(it) },
                                        pct?.takeIf { it in 0..99 }?.let { tr("downloading {0}%", it) },
                                        if (a.str("jellyfinItemId").isNotBlank()) tr("in the library") else null,
                                    ).joinToString(" · "),
                                    style = NovaType.Label.copy(fontSize = 12.sp), color = Nova.TextDim,
                                )
                            }
                            if (a.bool("canRemove")) SmallIconButton(Icons.Outlined.DeleteOutline) { removeAsk = a }
                        }
                    }
                }
            }
            removeAsk?.let { a ->
                Ask(
                    tr("Remove this add?"), tr("\"{0}\" is removed, and deleted from TorBox when nobody else needs it.", a.str("name").ifBlank { a.str("title") }), tr("Remove"),
                    onConfirm = {
                        removeAsk = null
                        scope.launch {
                            addSt.busy = true
                            addSt.note = runCatching { st.api.removeAdd(a.str("id")) }.fold({ it to true }, { (it.message ?: tr("Couldn't remove it.")) to false })
                            addSt.busy = false
                            addsTick++
                        }
                    },
                    onDismiss = { removeAsk = null },
                )
            }
        }
    }
}

// ---------- Notifications (push) and messages ----------

@Composable
private fun TorviaPushPart(st: TorviaEdit, t: TorviaAdminInfo) {
    with(org.phoenicx.nova.data.TorviaSettingsApi) {
        val scope = rememberCoroutineScope()
        var ps by remember { mutableStateOf<org.json.JSONObject?>(null) }
        var tick by remember { mutableIntStateOf(0) }
        var sent by remember { mutableStateOf<List<org.json.JSONObject>>(emptyList()) }
        var users by remember { mutableStateOf<List<org.phoenicx.nova.data.AdminUser>>(emptyList()) }
        var gs by remember { mutableStateOf("") }
        var sa by remember { mutableStateOf("") }
        var gsReplace by remember { mutableStateOf(false) }
        var saReplace by remember { mutableStateOf(false) }
        var showSetup by remember { mutableStateOf(false) }
        val testSt = rememberStatus()
        val fileSt = rememberStatus()
        val sentSt = rememberStatus()
        LaunchedEffect(tick, st.saved) {
            ps = runCatching { st.api.pushStatus() }.getOrNull()
            sent = runCatching { st.api.messages() }.getOrDefault(emptyList())
            if (users.isEmpty()) users = runCatching { full.users() }.getOrDefault(emptyList())
        }

        SectionBody {
            Panel {
                val p = ps
                Text(
                    when { p == null -> tr("Push notifications"); p.bool("ready") -> tr("● On"); p.bool("enabled") -> tr("● Switched on, but not set up yet: add both files below"); else -> tr("○ Off") },
                    style = NovaType.Section, color = when { p == null -> Nova.Text; p.bool("ready") -> Nova.Cyan; p.bool("enabled") -> Nova.Rose; else -> Nova.TextDim },
                )
                Text(
                    tr("PHOENIXA shows \"New on PHOENIXA\" on your users' phones as soon as a new movie, series or episode is added. Each user only hears about titles they can see. Sent through Firebase Cloud Messaging (free)."),
                    style = NovaType.Label, color = Nova.TextDim,
                )
                if (p != null) {
                    Spacer(Modifier.height(8.dp))
                    KeyValue(tr("Registered devices"), (p.int("devices") ?: 0).toString() + (p.int("users")?.takeIf { it > 0 }?.let { " " + (if (it == 1) tr("(1 user)") else tr("({0} users)", it)) } ?: ""))
                    KeyValue(tr("Yours"), (p.int("myDevices") ?: 0).toString())
                    p.str("warning").ifBlank { null }?.let { Note(it, false) }
                }
                Spacer(Modifier.height(10.dp))
                NovaButton(tr("Send test to my devices"), Icons.AutoMirrored.Outlined.Send, compact = true) {
                    scope.launch {
                        testSt.busy = true
                        testSt.note = runCatching { st.api.pushTest() }.fold(
                            { if (it) tr("✓ Sent. It should arrive on your phone in a few seconds.") to true else tr("None of your phones are registered yet: open PHOENIXA on your phone and allow notifications.") to false },
                            { (it.message ?: tr("Couldn't send the test.")) to false },
                        )
                        testSt.busy = false
                    }
                }
                StatusLine(testSt)
            }

            Label(tr("Send a message to your users"))
            MessageComposer(t)

            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { Label(tr("Sent messages")) }
                NovaButton(tr("Refresh"), Icons.Outlined.Refresh, compact = true) { tick++ }
            }
            StatusLine(sentSt)
            Panel {
                if (sent.isEmpty()) Text(tr("No messages sent yet."), style = NovaType.Label, color = Nova.TextDim)
                sent.forEach { m ->
                    val ids = m.arr("userIds")?.let { a -> (0 until a.length()).map { a.optString(it) } }.orEmpty()
                    val who = if (ids.isEmpty()) tr("Everyone") else ids.joinToString(", ") { id -> users.firstOrNull { sameId(it.id, id) }?.name ?: tr("removed user") }
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(m.str("title").ifBlank { "PHOENIXA" }, style = NovaType.Button, color = Nova.Text)
                            Text(m.str("body"), style = NovaType.Label, color = Nova.TextDim, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(
                                listOfNotNull(m.str("sentAt").ifBlank { null }?.let { AdminApi.exact(it) }, tr("To: {0}", who)).joinToString(" · "),
                                style = NovaType.Label.copy(fontSize = 12.sp), color = Nova.TextFaint,
                            )
                        }
                        SmallIconButton(Icons.Outlined.DeleteOutline) {
                            scope.act(sentSt, tr("Deleted. TVs won't show it any more."), after = { tick++ }) { st.api.deleteMessage(m.str("id")) }
                        }
                    }
                }
            }

            Label(tr("Notifications"))
            Text(tr("Phones sign up by themselves when PHOENIXA is opened."), style = NovaType.Label, color = Nova.TextDim, modifier = Modifier.padding(start = 4.dp))
            ToggleRow(
                tr("Send push notifications to PHOENIXA"),
                tr("Several titles added together arrive as one notification. A full library scan (more than 50 new items at once) sends nothing."),
                st.b("PushEnabled"),
            ) { st.set("PushEnabled", it) }
            ToggleRow(
                tr("Also when a movie or series is removed"),
                tr("\"Removed a movie / Removed a show: Name (Year) removed\". Not sent when Torvia only renames or moves a title, or another copy is still there."),
                st.raw("PushRemovals") != false,
            ) { st.set("PushRemovals", it) }
            SaveBar(st)

            Label(tr("Setup (once, about 10 minutes, free)"))
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("You only need a Google account. No coding."), style = NovaType.Label, color = Nova.TextDim, modifier = Modifier.weight(1f))
                    NovaButton(if (showSetup) tr("Hide the steps") else tr("Show the steps"), compact = true) { showSetup = !showSetup }
                }
                if (showSetup) {
                    val stepsText = listOf(
                        tr("Create a Firebase project. Open console.firebase.google.com and sign in. Press Create a project (or Add project). Any name works, e.g. PHOENIXA. Switch Google Analytics off, then press Create project."),
                        tr("Add the Android app. On the project page press the Android icon (or Add app → Android). Package name: org.phoenicx.nova (copy it with the button below). Leave the SHA-1 empty. Press Register app."),
                        tr("Download google-services.json. Skip the code screens with Next and finish with Continue to console."),
                        tr("Download the service account key: ⚙️ next to Project Overview → Project settings → Service accounts → Generate new private key → Generate key. Keep this file private."),
                        tr("Add both files below with Choose file… (or paste their text)."),
                        tr("Switch on \"Send push notifications to PHOENIXA\" above and press Save settings. The status at the top turns On. You can then delete the downloaded key file."),
                        tr("Test it: open PHOENIXA on your phone and allow notifications. \"Yours\" shows 1 or more; press Send test to my devices."),
                    )
                    Spacer(Modifier.height(8.dp))
                    stepsText.forEachIndexed { i, x ->
                        Row(Modifier.padding(vertical = 4.dp)) {
                            Text("${i + 1}", style = NovaType.Button, color = Nova.Cyan, modifier = Modifier.width(24.dp))
                            Text(x, style = NovaType.Label, color = Nova.Text)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Buttons(10.dp) {
                        CopyButton("org.phoenicx.nova", tr("Copy package name"))
                        NovaButton(tr("Open Firebase console"), compact = true) { openUrl("https://console.firebase.google.com") }
                    }
                    Text(
                        tr("Each server owner makes their own free Firebase project; PHOENIXA picks up the settings from the server it's signed in to. Phones need Google Play services (Fire TV doesn't have them)."),
                        style = NovaType.Label.copy(fontSize = 12.sp), color = Nova.TextFaint, modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }

            val p = ps
            FileBox(
                "google-services.json", tr("The Firebase settings of the PHOENIXA app. Not secret."),
                if (p?.bool("hasGoogleServices") == true) tr("Saved (project {0})", p.str("projectId")) else null, gsReplace, { gsReplace = true }, gs,
            ) { gs = it }
            FileBox(
                tr("Service account key"), tr("Lets the server send the messages. Kept secret on the server and never shown again."),
                p?.str("serviceAccountEmail")?.ifBlank { null }?.let { tr("Service account saved ({0})", it) }, saReplace, { saReplace = true }, sa,
            ) { sa = it }
            if (gs.isNotBlank() || sa.isNotBlank()) NovaButton(tr("Save files"), Icons.Outlined.Save, primary = true) {
                scope.act(fileSt, tr("Saved."), after = { gs = ""; sa = ""; gsReplace = false; saReplace = false; tick++ }) {
                    if (gs.isNotBlank()) st.api.saveGoogleServices(gs.trim())
                    if (sa.isNotBlank()) st.api.saveServiceAccount(sa.trim())
                }
            }
            StatusLine(fileSt)
        }
    }
}

/** One of the two Firebase files: saved, or choose / paste it */
@Composable
private fun FileBox(title: String, desc: String, saved: String?, replace: Boolean, onReplace: () -> Unit, text: String, onText: (String) -> Unit) {
    Panel {
        Text(title, style = NovaType.Section, color = Nova.Text)
        Text(desc, style = NovaType.Label, color = Nova.TextDim)
        Spacer(Modifier.height(10.dp))
        if (saved != null && !replace) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("✓ $saved", style = NovaType.Label, color = Nova.Cyan, modifier = Modifier.weight(1f))
                NovaButton(tr("Replace"), compact = true) { onReplace() }
            }
        } else {
            NovaButton(tr("Choose file…"), Icons.Outlined.FolderOpen, compact = true) {
                org.phoenicx.nova.platform.Os.pickFile(title, "json")?.let { f -> runCatching { onText(f.readText()) } }
            }
            Spacer(Modifier.height(8.dp))
            LongTextRow(tr("Or paste it here"), text, mono = true, onChange = onText)
        }
    }
}

// ---------- Version and updates ----------

@Composable
private fun TorviaVersion(t: TorviaAdminInfo, reload: () -> Unit) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var needsRestart by remember { mutableStateOf(false) }
    var confirmRestart by remember { mutableStateOf(false) }
    val newer = t.latestVersion != null && t.installedVersion != null &&
        AdminApi.compareVersions(t.latestVersion, t.installedVersion) > 0

    fun run(okText: String, after: () -> Unit = {}, block: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            val r = runCatching { block() }
            notice = r.fold({ okText to true }, { (it.message ?: tr("It didn't work.")) to false })
            if (r.isSuccess) after()
            busy = false
        }
    }

    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.SystemUpdate, null, tint = Nova.Cyan, modifier = Modifier.size(26.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(tr("Version {0}", t.installedVersion ?: "?"), style = NovaType.Section, color = Nova.Text)
                Text(
                    when {
                        needsRestart -> tr("Update installed. Restart the server to finish.")
                        newer -> tr("Version {0} is available", t.latestVersion)
                        t.latestVersion != null -> tr("Up to date")
                        else -> tr("Couldn't check for updates (is the Torvia repository added in Plugins → Repositories?)")
                    },
                    style = NovaType.Label, color = if (newer || needsRestart) Nova.Gold else Nova.TextDim,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Buttons(12.dp) {
            when {
                needsRestart -> NovaButton(tr("Restart server"), Icons.Outlined.RestartAlt, primary = true) { confirmRestart = true }
                newer -> NovaButton(tr("Update to {0}", t.latestVersion), Icons.Outlined.SystemUpdate, primary = true) {
                    run(tr("Torvia {0} is installed. Restart the server to finish.", t.latestVersion), after = { needsRestart = true }) {
                        admin.updateTorvia(t.latestVersion!!, t.updateFrom, t.packageName)
                    }
                }
                else -> NovaButton(tr("Check again"), Icons.Outlined.Refresh) { notice = null; reload() }
            }
        }
    }
    if (busy) Box(Modifier.size(56.dp)) { NovaLoader() }
    Note(notice?.first, notice?.second ?: true)
    Text(tr("Torvia: made by Hanson D · phoenicx.org"), style = NovaType.Label.copy(fontSize = 12.sp), color = Nova.TextFaint, modifier = Modifier.padding(start = 4.dp))

    if (confirmRestart) Ask(
        tr("Restart the server?"), tr("Playback stops for everyone for about a minute while the server restarts."), tr("Restart"),
        onConfirm = {
            confirmRestart = false
            run(tr("The server is restarting. It's back in about a minute."), after = { needsRestart = false }) { admin.restart() }
        },
        onDismiss = { confirmRestart = false }, icon = Icons.Outlined.RestartAlt,
    )
}

/** The owner's own message to everyone (or to one user): a phone notification, and a banner on TVs */
@Composable
private fun MessageComposer(t: TorviaAdminInfo) {
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var users by remember { mutableStateOf<List<ServerUser>>(emptyList()) }
    var to by remember { mutableStateOf<Set<String>>(emptySet()) }   // empty = everyone
    var sending by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    LaunchedEffect(Unit) { users = runCatching { admin.users() }.getOrDefault(emptyList()) }

    Panel {
        Text(
            if (t.pushReady) tr("Phones get a notification ({0} registered). TVs show it the next time PHOENIXA is open.", t.pushDevices)
            else tr("Phone notifications aren't set up in Torvia yet, so only TVs will show it."),
            style = NovaType.Label, color = Nova.TextDim,
        )
        Spacer(Modifier.height(12.dp))
        NovaTextField(title, { title = it.take(80) }, tr("Title"), placeholder = "PHOENIXA")
        Spacer(Modifier.height(10.dp))
        NovaTextField(message, { message = it.take(500) }, tr("Message"), placeholder = tr("Write your message"), imeAction = ImeAction.Done)
        Spacer(Modifier.height(12.dp))
        Text(tr("SEND TO"), style = NovaType.Caption, color = Nova.TextFaint)
        Spacer(Modifier.height(6.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SortChip(tr("Everyone"), to.isEmpty()) { to = emptySet() }
            // Pick as many people as you like; press a name again to take it off
            users.forEach { u -> SortChip((if (u.id in to) "✓ " else "") + u.name, u.id in to) { to = if (u.id in to) to - u.id else to + u.id } }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            if (to.isEmpty()) tr("Goes to everyone") else tr("Goes to") + " " + users.filter { it.id in to }.joinToString(", ") { it.name },
            style = NovaType.Label, color = Nova.TextDim,
        )
        Spacer(Modifier.height(14.dp))
        if (sending) Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp)) { NovaLoader() }
            Spacer(Modifier.width(10.dp))
            Text(tr("Sending…"), style = NovaType.Label, color = Nova.TextDim)
        } else NovaButton(tr("Send"), Icons.AutoMirrored.Outlined.Send, primary = true) {
            if (sending) return@NovaButton
            if (message.isBlank()) { result = tr("Write a message first.") to false; return@NovaButton }
            sending = true; result = null
            scope.launch {
                result = runCatching { admin.sendMessage(title, message, to.toList()) }
                    .fold({ it to true }, { (it.message ?: tr("Couldn't send it.")) to false })
                if (result?.second == true) { title = ""; message = "" }
                sending = false
            }
        }
        result?.let { Spacer(Modifier.height(8.dp)); Text(it.first, style = NovaType.Body, color = if (it.second) Nova.Cyan else Nova.Rose) }
    }
}

// =====================================================================================
// The full admin dashboard
// =====================================================================================

private val full get() = org.phoenicx.nova.data.ServerAdmin(NovaApp.instance.api)

/** A section's title, a short line about it, and its buttons (on the right; below on phones) */
@Composable
private fun SectionTop(title: String, sub: String, actions: (@Composable () -> Unit)? = null) {
    if (Lay.phone) Column(Modifier.fillMaxWidth().padding(start = startPad, end = Lay.side, bottom = 12.dp)) {
        Text(title, style = NovaType.Title.copy(fontSize = 20.sp), color = Nova.Text)
        Text(sub, style = NovaType.Label, color = Nova.TextDim)
        if (actions != null) { Spacer(Modifier.height(10.dp)); Buttons { actions() } }
    }
    // (The buttons go below when their names need the room)
    else FlowRow(
        Modifier.fillMaxWidth().padding(start = startPad, end = Lay.side, bottom = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween, verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.widthIn(max = if (actions == null) androidx.compose.ui.unit.Dp.Infinity else 400.dp).padding(end = 12.dp)) {
            Text(title, style = NovaType.Title.copy(fontSize = 22.sp), color = Nova.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub, style = NovaType.Label, color = Nova.TextDim, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (actions != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) { actions() }
        }
    }
}

/** A scrolling column for a section's content */
@Composable
private fun SectionBody(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState())
            .padding(start = startPad, top = 2.dp, end = Lay.side, bottom = Lay.listBottom(60.dp)),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

/** Shows what an action did: a running spinner, then a green or red line */
private class Status {
    var busy by mutableStateOf(false)
    var note by mutableStateOf<Pair<String, Boolean>?>(null)
}

@Composable
private fun rememberStatus() = remember { Status() }

private fun kotlinx.coroutines.CoroutineScope.act(st: Status, okText: String?, after: suspend () -> Unit = {}, block: suspend () -> Unit) {
    if (st.busy) return
    st.busy = true
    launch {
        val r = runCatching { block() }
        st.note = r.fold({ okText?.let { it to true } }, { (it.message ?: tr("It didn't work.")) to false })
        st.busy = false
        if (r.isSuccess) runCatching { after() }
    }
}

@Composable
private fun StatusLine(st: Status) {
    if (st.busy) Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(40.dp)) { NovaLoader() }
        Text(tr("Working…"), style = NovaType.Label, color = Nova.TextDim)
    }
    Note(st.note?.first, st.note?.second ?: true)
}

/** A setting with a switch */
@Composable
private fun ToggleRow(title: String, desc: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    FocusSurface(onClick = { onChange(!checked) }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), focusedScale = 1.01f, borderWidth = 0.dp, glow = false) { focused ->
        Row(
            Modifier.fillMaxWidth().background(if (focused) Color(0x22FFFFFF) else Color(0x0FFFFFFF)).padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = NovaType.Button, color = Nova.Text)
                if (desc.isNotBlank()) Text(desc, style = NovaType.Label.copy(fontSize = 12.sp), color = Nova.TextDim)
            }
            Spacer(Modifier.width(12.dp))
            Switch(checked)
        }
    }
}

@Composable
private fun Switch(on: Boolean) {
    val x by androidx.compose.animation.core.animateDpAsState(if (on) 20.dp else 2.dp, label = "sw")
    Box(
        Modifier.size(44.dp, 26.dp).clip(RoundedCornerShape(13.dp))
            .background(if (on) Nova.Cyan else Color(0x40FFFFFF))
    ) {
        Box(Modifier.padding(start = x, top = 3.dp).size(20.dp).clip(androidx.compose.foundation.shape.CircleShape).background(Color.White))
    }
}

/** A setting with a few choices (chips) */
@Composable
private fun ChoiceRow(title: String, desc: String, options: List<Pair<String, String>>, value: String, onChange: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0x0FFFFFFF)).padding(horizontal = 14.dp, vertical = 11.dp)) {
        Text(title, style = NovaType.Button, color = Nova.Text)
        if (desc.isNotBlank()) Text(desc, style = NovaType.Label.copy(fontSize = 12.sp), color = Nova.TextDim)
        Spacer(Modifier.height(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { (k, label) -> SortChip(label, k == value) { onChange(k) } }
        }
    }
}

/** A number setting with − and + */
@Composable
private fun NumberRow(title: String, desc: String, value: Int, step: Int, min: Int, max: Int, show: (Int) -> String = { it.toString() }, onChange: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0x0FFFFFFF)).padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = NovaType.Button, color = Nova.Text)
            if (desc.isNotBlank()) Text(desc, style = NovaType.Label.copy(fontSize = 12.sp), color = Nova.TextDim)
        }
        SmallIconButton(Icons.Outlined.Remove) { onChange((value - step).coerceIn(min, max)) }
        Text(show(value), style = NovaType.Button, color = Nova.Cyan, modifier = Modifier.widthIn(min = 70.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        SmallIconButton(Icons.Outlined.Add) { onChange((value + step).coerceIn(min, max)) }
    }
}

/** A text setting */
@Composable
private fun TextRow(title: String, value: String, placeholder: String = "", onChange: (String) -> Unit) {
    NovaTextField(value, onChange, title, placeholder = placeholder, imeAction = ImeAction.Done)
}

/**
 * A big text box (custom CSS, the login message). On a TV it's a card to land on first: OK starts typing,
 * Back stops, so the remote never gets stuck in it.
 */
@Composable
private fun LongTextRow(title: String, value: String, mono: Boolean, onChange: (String) -> Unit) {
    val style = (if (mono) NovaType.Label.copy(fontFamily = FontFamily.Monospace, fontSize = 13.sp) else NovaType.Body).copy(color = Nova.Text)
    var typing by remember { mutableStateOf(false) }
    val req = remember { FocusRequester() }
    val back = remember { FocusRequester() }
    var typed by remember { mutableStateOf(false) }
    if (isTv) LaunchedEffect(typing) {
        delay(60)
        if (typing) { typed = true; runCatching { req.requestFocus() } } else if (typed) runCatching { back.requestFocus() }
    }
    Column {
        Text(title.uppercase(), style = NovaType.Caption, color = Nova.TextFaint)
        Spacer(Modifier.height(8.dp))
        if (isTv && !typing) FocusSurface(onClick = { typing = true }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), focusedScale = 1.01f, glow = false, focusRequester = back) { focused ->
            Column(Modifier.fillMaxWidth().background(if (focused) Color(0x26FFFFFF) else Color(0x1AFFFFFF)).padding(14.dp)) {
                Text(value.ifBlank { tr("Empty") }, style = style, color = if (value.isBlank()) Nova.TextFaint else Nova.Text, maxLines = 6, overflow = TextOverflow.Ellipsis)
                if (focused) Text(tr("OK to type"), style = NovaType.Label, color = Nova.TextFaint, modifier = Modifier.padding(top = 6.dp))
            }
        }
        else {
            if (isTv) BackHandler { typing = false }
            BasicTextField(
                value, onChange, textStyle = style, cursorBrush = SolidColor(Nova.Cyan),
                modifier = Modifier.fillMaxWidth().focusRequester(req).heightIn(min = 120.dp, max = 300.dp)
                    .clip(RoundedCornerShape(14.dp)).background(Color(0x1AFFFFFF)).border(1.dp, Nova.Stroke, RoundedCornerShape(14.dp)).padding(14.dp),
            )
        }
    }
}

/**
 * A page of server settings: loads them, lets the rows change a copy, and saves it with one button.
 * [name]: "" = main settings, or "encoding", "network", "branding".
 */
@Composable
private fun ConfigPanel(name: String, title: String, sub: String, note: String? = null, rows: @Composable ColumnScope.(Cfg) -> Unit) {
    val scope = rememberCoroutineScope()
    val st = rememberStatus()
    var cfg by remember { mutableStateOf<org.json.JSONObject?>(null) }
    var original by remember { mutableStateOf("") }
    var version by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(reload) {
        runCatching { full.config(name) }
            .onSuccess { cfg = it; original = it.toString(); error = null; version++ }
            .onFailure { error = it.message }
    }
    Panel {
        Text(title, style = NovaType.Section, color = Nova.Text)
        if (sub.isNotBlank()) Text(sub, style = NovaType.Label, color = Nova.TextDim)
        if (note != null) Text(note, style = NovaType.Label, color = Nova.Gold, modifier = Modifier.padding(top = 4.dp))
        Spacer(Modifier.height(12.dp))
        val c = cfg
        when {
            error != null && c == null -> Note(error, false)
            c == null -> Box(Modifier.size(48.dp)) { NovaLoader() }
            else -> {
                @Suppress("UNUSED_EXPRESSION") version
                val edit = remember(c, version) { Cfg(c) { version++ } }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { rows(edit) }
                val dirty = c.toString() != original
                Spacer(Modifier.height(14.dp))
                Buttons(12.dp) {
                    NovaButton(if (dirty) tr("Save changes") else tr("Saved"), Icons.Outlined.Save, primary = dirty) {
                        if (!dirty) return@NovaButton
                        scope.act(st, tr("Saved."), after = { reload++ }) { full.saveConfig(name, c) }
                    }
                    if (dirty) NovaButton(tr("Undo changes"), Icons.AutoMirrored.Outlined.Undo) { reload++; st.note = null }
                }
                StatusLine(st)
            }
        }
    }
}

/** Reading and changing one settings page (changes are kept until Save) */
private class Cfg(val o: org.json.JSONObject, val changed: () -> Unit) {
    fun has(k: String) = o.has(k)
    fun bool(k: String) = o.optBoolean(k)
    fun int(k: String, d: Int = 0) = o.optInt(k, d)
    fun str(k: String) = if (o.isNull(k)) "" else o.optString(k, "")
    fun list(k: String): String = o.optJSONArray(k)?.let { a -> (0 until a.length()).joinToString(", ") { a.optString(it) } } ?: ""
    fun set(k: String, v: Any) { o.put(k, v); changed() }
    fun setList(k: String, text: String) {
        val a = org.json.JSONArray(); text.split(',').map { it.trim() }.filter { it.isNotEmpty() }.forEach { a.put(it) }
        o.put(k, a); changed()
    }
}

// ---------------------------------------------------------------- Overview

@Composable
private fun OverviewSection(go: (Int) -> Unit, hasTorvia: Boolean) {
    val scope = rememberCoroutineScope()
    val st = rememberStatus()
    var info by remember { mutableStateOf<org.phoenicx.nova.data.ServerInfo?>(null) }
    var counts by remember { mutableStateOf<Triple<Int, Int, Int>?>(null) }   // users, libraries, watching
    var running by remember { mutableStateOf<List<org.phoenicx.nova.data.SchedTask>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirm by remember { mutableStateOf<String?>(null) }
    var quickConnect by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(reload) {
        while (true) {
            runCatching {
                val i = full.info()
                val u = runCatching { full.users().size }.getOrDefault(0)
                val l = runCatching { full.libraries().size }.getOrDefault(0)
                val w = runCatching { admin.nowPlaying().size }.getOrDefault(0)
                info = i; counts = Triple(u, l, w)
                running = runCatching { full.tasks().filter { it.state == "Running" } }.getOrDefault(emptyList())
            }.onFailure { if (info == null) error = it.message }
            delay(10_000)
        }
    }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            SectionTop(tr("Overview"), tr("Your server at a glance"))
            SectionBody {
                val i = info
                if (i == null) { if (error != null) Note(error, false) else Box(Modifier.size(56.dp)) { NovaLoader() } }
                else {
                    Panel {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(54.dp).clip(RoundedCornerShape(16.dp)).background(Nova.AccentBrush), contentAlignment = Alignment.Center) {
                                Icon(Icons.Outlined.Dns, null, tint = Nova.OnFocus, modifier = Modifier.size(28.dp))
                            }
                            Spacer(Modifier.width(16.dp))
                            Column(Modifier.weight(1f)) {
                                Text(i.name.ifBlank { tr("Jellyfin server") }, style = NovaType.Title.copy(fontSize = 24.sp), color = Nova.Text)
                                Text("Jellyfin ${i.version}" + (if (i.os.isNotBlank()) " · ${i.os}" else ""), style = NovaType.Label, color = Nova.TextDim)
                                Text(NovaApp.instance.api.server.substringAfter("://"), style = NovaType.Label, color = Nova.TextFaint)
                            }
                        }
                        if (i.pendingRestart) {
                            Spacer(Modifier.height(12.dp))
                            RestartNote(tr("The server needs a restart to finish an update or a change.")) { confirm = "restart" }
                        }
                    }
                    counts?.let { (u, l, w) ->
                        Row(Modifier.height(androidx.compose.foundation.layout.IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            StatTile(tr("Watching now"), "$w", Icons.Outlined.PlayCircleOutline, Modifier.weight(1f).fillMaxHeight()) { go(1) }
                            StatTile(tr("Users"), "$u", Icons.Outlined.People, Modifier.weight(1f).fillMaxHeight()) { go(2) }
                            StatTile(tr("Libraries"), "$l", Icons.Outlined.VideoLibrary, Modifier.weight(1f).fillMaxHeight()) { go(3) }
                        }
                    }
                    if (hasTorvia) TorviaCard { DashMemory.torviaPart = it; go(14) }
                    Label(tr("Quick actions"))
                    Buttons {
                        NovaButton(tr("Scan all libraries"), Icons.Outlined.Refresh, primary = true) {
                            scope.act(st, tr("Scanning started. New titles show up in a few minutes.")) { full.scanAll() }
                        }
                        NovaButton(tr("Sign in a device (Quick Connect)"), Icons.Outlined.QrCode2) { quickConnect = true }
                        NovaButton(tr("Restart server"), Icons.Outlined.RestartAlt) { confirm = "restart" }
                        NovaButton(tr("Shut down server"), Icons.Outlined.PowerSettingsNew) { confirm = "shutdown" }
                    }
                    StatusLine(st)
                    if (running.isNotEmpty()) {
                        Label(tr("Running now"))
                        Panel {
                            running.forEach { t ->
                                Text(org.phoenicx.nova.i18n.ServerWords.show(t.name), style = NovaType.Button, color = Nova.Text)
                                Spacer(Modifier.height(6.dp))
                                ProgressBar((t.progress / 100.0).toFloat(), Modifier.fillMaxWidth(), height = 5)
                                Spacer(Modifier.height(10.dp))
                            }
                        }
                    }
                    Label(tr("Where things are on the server"))
                    InfoPanel {
                        listOf(tr("Program data") to i.programData, tr("Cache") to i.cachePath, tr("Logs") to i.logPath, tr("Local address") to i.localAddress)
                            .filter { it.second.isNotBlank() }.forEach { (k, v) ->
                                Row(Modifier.padding(vertical = 3.dp)) {
                                    Text(k, style = NovaType.Label, color = Nova.TextFaint, modifier = Modifier.width(118.dp).padding(end = 8.dp))
                                    Text(v, style = NovaType.Label, color = Nova.Text)
                                }
                            }
                    }
                }
            }
        }
        when (confirm) {
            "restart" -> Ask(
                tr("Restart the server?"), tr("Playback stops for everyone for about a minute while the server restarts."), tr("Restart"),
                onConfirm = { confirm = null; scope.act(st, tr("The server is restarting. It's back in about a minute.")) { admin.restart() } },
                onDismiss = { confirm = null }, icon = Icons.Outlined.RestartAlt,
            )
            "shutdown" -> Ask(
                tr("Shut down the server?"), tr("Nobody can watch until the server is started again on the machine it runs on."), tr("Shut down"),
                onConfirm = { confirm = null; scope.act(st, tr("The server is shutting down.")) { admin.shutdown() } },
                onDismiss = { confirm = null }, icon = Icons.Outlined.PowerSettingsNew,
            )
        }
        if (quickConnect) Overlay { QuickConnectDialog(onDismiss = { quickConnect = false }) }
    }
}

/** "The server needs a restart", with the button for it */
@Composable
private fun RestartNote(text: String, onRestart: () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Nova.Gold.copy(alpha = 0.14f)).padding(12.dp)) {
        Text(text, style = NovaType.Label, color = Nova.Gold)
        Spacer(Modifier.height(10.dp))
        NovaButton(tr("Restart now"), Icons.Outlined.RestartAlt, compact = true, onClick = onRestart)
    }
}

/** Torvia on the Overview: the last sync, what it brought in, and the things used most */
@Composable
private fun TorviaCard(open: (Int) -> Unit) {
    val api = remember { org.phoenicx.nova.data.TorviaSettingsApi(NovaApp.instance.api) }
    val scope = rememberCoroutineScope()
    val st = rememberStatus()
    var s by remember { mutableStateOf<org.json.JSONObject?>(null) }
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(tick) { while (true) { runCatching { api.status() }.onSuccess { s = it }; delay(if (tick > 0) 6000 else 30_000) } }
    with(org.phoenicx.nova.data.TorviaSettingsApi) {
        val last = s?.objOf("last")
        val finished = last?.str("FinishedUtc")?.ifBlank { null }
        val good = last?.bool("Ok") == true
        Label("Torvia")
        Panel {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.AutoAwesome, null, tint = Nova.Cyan, modifier = Modifier.size(28.dp))
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        if (finished == null) tr("TorBox library") else tr("%,d movies · %,d shows · %,d episodes").format(last?.int("Movies") ?: 0, last?.int("Shows") ?: 0, last?.int("Episodes") ?: 0),
                        style = NovaType.Section, color = Nova.Text,
                    )
                    Text(
                        if (finished == null) tr("Not synced yet") else (if (good) tr("Last sync") + " " else tr("The last sync had a problem ·") + " ") + AdminApi.ago(finished) + last?.str("Message").orEmpty().let { if (it.isBlank()) "" else " · $it" },
                        style = NovaType.Label, color = if (finished != null && !good) Nova.Rose else Nova.TextDim, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Buttons {
                NovaButton(tr("Sync now"), Icons.Outlined.Sync, primary = true, compact = true) {
                    scope.act(st, tr("Sync started. New titles show up when it's done."), after = { tick++ }) { api.sync() }
                }
                torviaParts.forEachIndexed { i, n -> NovaButton(if (i == 0) tr("Open Torvia") else n, compact = true) { open(i) } }
            }
            StatusLine(st)
        }
    }
}

@Composable
private fun StatTile(label: String, value: String, icon: ImageVector, modifier: Modifier, onClick: () -> Unit) {
    FocusSurface(onClick = onClick, modifier = modifier, shape = RoundedCornerShape(18.dp), focusedScale = 1.03f, glow = false) { focused ->
        // The number under its icon, so three fit side by side on a phone
        Column(Modifier.fillMaxSize().background(if (focused) Color(0x26FFFFFF) else Color(0x1AFFFFFF)).padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, tint = Nova.Cyan, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(10.dp))
                Text(value, style = NovaType.Title.copy(fontSize = 24.sp), color = Nova.Text, maxLines = 1)
            }
            // (One long word gets smaller instead of being broken)
            if (' ' in label) Text(label, style = NovaType.Label, color = Nova.TextDim, maxLines = 2, overflow = TextOverflow.Ellipsis)
            else org.phoenicx.nova.ui.components.FitText(label, NovaType.Label, Nova.TextDim)
        }
    }
}

// ---------------------------------------------------------------- Users

@Composable
private fun UsersSection() {
    val scope = rememberCoroutineScope()
    val st = rememberStatus()
    var users by remember { mutableStateOf<List<org.phoenicx.nova.data.AdminUser>?>(null) }
    var libs by remember { mutableStateOf<List<org.phoenicx.nova.data.VirtualFolder>>(emptyList()) }
    var editing by remember { mutableStateOf<String?>(null) }
    var last by remember { mutableStateOf<String?>(null) }
    var adding by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(reload) {
        runCatching { full.users() }.onSuccess { users = it; error = null }.onFailure { error = it.message }
        libs = runCatching { full.libraries() }.getOrDefault(libs)
    }
    LaunchedEffect(DashTest.open) { DashTest.open?.let { if (it.startsWith("user:")) editing = it.removePrefix("user:") } }
    val u = editing?.let { id -> users?.firstOrNull { it.id == id } }
    if (u != null) {
        BackHandler { editing = null }
        UserEditor(u, libs, onClose = { editing = null }, onChanged = { reload++ })
        return
    }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            SectionTop(tr("Users"), tr("Who can sign in, and what each person may do")) {
                NovaButton(tr("Add user"), Icons.Outlined.PersonAdd, primary = true) { adding = true }
            }
            SectionBody {
                StatusLine(st)
                val list = users
                when {
                    list == null && error != null -> Note(error, false)
                    list == null -> Box(Modifier.size(56.dp)) { NovaLoader() }
                    else -> list.forEach { user ->
                        FocusSurface(onClick = { editing = user.id; last = user.id }, focusRequester = startFocus(user.id == last), modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), focusedScale = 1.01f, glow = false) { focused ->
                            Row(
                                Modifier.fillMaxWidth().background(if (focused) Color(0x26FFFFFF) else Color(0x14FFFFFF)).padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                UserAvatar(user, 44.dp)
                                Spacer(Modifier.width(14.dp))
                                Column(Modifier.weight(1f)) {
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(user.name, style = NovaType.Section, color = Nova.Text)
                                        if (user.isAdmin) Badge(tr("Admin"), Nova.Gold)
                                        if (user.isDisabled) Badge(tr("Disabled"), Nova.Rose)
                                        if (!user.hasPassword) Badge(tr("No password"), Nova.TextDim)
                                    }
                                    Text(
                                        if (user.lastActive.isNotBlank()) tr("Last seen {0}", AdminApi.exact(user.lastActive)) else tr("Never signed in"),
                                        style = NovaType.Label, color = Nova.TextDim,
                                    )
                                }
                                Icon(Icons.Outlined.ChevronRight, null, tint = Nova.TextDim)
                            }
                        }
                    }
                }
            }
        }
        if (adding) AddUserDialog(onDismiss = { adding = false }) { name, pass ->
            adding = false
            scope.act(st, tr("Added {0}. Open them to choose what they may do.", name), after = { reload++ }) { full.createUser(name, pass) }
        }
    }
}

@Composable
private fun UserAvatar(u: org.phoenicx.nova.data.AdminUser, size: androidx.compose.ui.unit.Dp) {
    Box(Modifier.size(size).clip(androidx.compose.foundation.shape.CircleShape).background(Nova.AccentBrush), contentAlignment = Alignment.Center) {
        Text(u.name.take(1).uppercase(), style = if (size > 60.dp) NovaType.Title else NovaType.Section, color = Nova.OnFocus)
        if (u.imageTag != null) coil3.compose.AsyncImage(
            NovaApp.instance.api.run { userImageUrl(server, u.id, u.imageTag) }, null,
            contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun Badge(text: String, color: Color) {
    Text(
        text.uppercase(), style = NovaType.Caption.copy(fontSize = 10.sp), color = color,
        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(color.copy(alpha = 0.14f)).padding(horizontal = 7.dp, vertical = 2.dp),
    )
}

@Composable
private fun AddUserDialog(onDismiss: () -> Unit, onAdd: (String, String) -> Unit)= Overlay {
    var name by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    val req = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(100); runCatching { req.requestFocus() } }
    BackHandler { onDismiss() }
    DialogFrame(onDismiss) {
        Text(tr("Add a user"), style = NovaType.Title, color = Nova.Text)
        Spacer(Modifier.height(14.dp))
        NovaTextField(name, { name = it.take(60) }, tr("Name"), focusRequester = req)
        Spacer(Modifier.height(10.dp))
        NovaTextField(pass, { pass = it }, tr("Password (optional)"), password = true, imeAction = ImeAction.Done, onDone = { if (name.isNotBlank()) onAdd(name, pass) })
        Spacer(Modifier.height(18.dp))
        Buttons(12.dp) {
            NovaButton(tr("Add"), Icons.Outlined.PersonAdd, primary = true) { if (name.isNotBlank()) onAdd(name, pass) }
            NovaButton(tr("Cancel"), onClick = onDismiss)
        }
    }
}

/** One person's rights, password and libraries */
@Composable
private fun UserEditor(u: org.phoenicx.nova.data.AdminUser, libs: List<org.phoenicx.nova.data.VirtualFolder>, onClose: () -> Unit, onChanged: () -> Unit) {
    val scope = rememberCoroutineScope()
    val st = rememberStatus()
    // (Name, picture and password: the answer is shown right there, not at the end of the page)
    val pst = rememberStatus()
    val me = u.id.replace("-", "").equals(NovaApp.instance.api.userId.replace("-", ""), true)
    var policy by remember(u.id) { mutableStateOf(org.json.JSONObject(u.policy.toString())) }
    var v by remember { mutableIntStateOf(0) }
    var original by remember(u.id) { mutableStateOf(u.policy.toString()) }
    fun b(k: String, d: Boolean = false) = policy.optBoolean(k, d)
    fun set(k: String, value: Any) { policy.put(k, value); v++ }
    var name by remember(u.id) { mutableStateOf(u.name) }
    var newPass by remember { mutableStateOf("") }
    var oldPass by remember { mutableStateOf("") }
    var confirmDelete by remember { mutableStateOf(false) }
    var clearPass by remember { mutableStateOf(false) }

    /** After a new or removed picture: show it here, in the list and (for yourself) at the top of the app */
    suspend fun pictureChanged() {
        if (me) runCatching { full.users().firstOrNull { it.id == u.id } }.getOrNull()?.let { NovaApp.instance.api.ownPictureChanged(it.imageTag) }
        onChanged()
    }


    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            SectionTop(u.name, if (me) tr("This is you") else tr("Rights and settings for this person")) {
                NovaButton(tr("Back to users"), Icons.AutoMirrored.Outlined.ArrowBack, focusRequester = startFocus()) { onClose() }
            }
            SectionBody {
                @Suppress("UNUSED_EXPRESSION") v
                Label(tr("Profile"))
                Panel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        UserAvatar(u, if (Lay.phone) 72.dp else 88.dp)
                        Spacer(Modifier.width(18.dp))
                        Column(Modifier.weight(1f)) {
                            Text(tr("Profile picture"), style = NovaType.Section, color = Nova.Text)
                            Text(if (isTv) tr("To choose a new picture, open the Dashboard on your phone.") else tr("A JPG, PNG or WebP from this PC. The middle of the photo is used."), style = NovaType.Label, color = Nova.TextDim)
                            Spacer(Modifier.height(10.dp))
                            Buttons(10.dp) {
                                NovaButton(if (u.imageTag == null) tr("Choose picture") else tr("Change picture"), Icons.Outlined.AddAPhoto, primary = u.imageTag == null, compact = true) {
                                    val file = org.phoenicx.nova.platform.Os.pickImage(tr("Choose picture") + " · " + u.name) ?: return@NovaButton
                                    scope.act(pst, tr("Picture saved."), after = { pictureChanged() }) {
                                        val png = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { org.phoenicx.nova.platform.UserPicture.prepare(file) }
                                        full.setUserPicture(u.id, png)
                                    }
                                }
                                if (u.imageTag != null) NovaButton(tr("Remove picture"), Icons.Outlined.DeleteOutline, compact = true) {
                                    scope.act(pst, tr("Picture removed."), after = { pictureChanged() }) { full.removeUserPicture(u.id) }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    FieldAndButton({ TextRow(tr("Name"), name) { name = it.take(60) } }) {
                        NovaButton(tr("Rename"), Icons.Outlined.Edit) {
                            if (name.isNotBlank() && name != u.name) scope.act(pst, tr("Renamed to {0}.", name), after = onChanged) { full.renameUser(u, name) }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    // (Jellyfin asks for the current one when it's your own, and an admin must have a password)
                    if (me) {
                        NovaTextField(oldPass, { oldPass = it }, tr("Your current password"), password = true)
                        Spacer(Modifier.height(10.dp))
                    }
                    FieldAndButton({
                        NovaTextField(newPass, { newPass = it }, tr("New password"), password = true, placeholder = if (u.isAdmin) "" else tr("Empty = no password"), imeAction = ImeAction.Done)
                    }) {
                        NovaButton(if (newPass.isEmpty() && !u.isAdmin) tr("Remove password") else tr("Set password"), Icons.Outlined.Lock) {
                            if (newPass.isNotEmpty()) {
                                val p = newPass; val cur = oldPass
                                scope.act(pst, if (me) tr("Password changed. Your other devices have to sign in again.") else tr("Password changed. Their other devices have to sign in again."), after = { newPass = ""; oldPass = ""; onChanged() }) { full.setPassword(u.id, p, cur) }
                            } else if (u.isAdmin) pst.note = tr("Type the new password first.") to false
                            else clearPass = true
                        }
                    }
                    StatusLine(pst)
                }

                Label(tr("What they may do"))
                Panel {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        ToggleRow(tr("Administrator"), tr("Can manage the server and open this Dashboard"), b("IsAdministrator")) { if (!me) set("IsAdministrator", it) }
                        ToggleRow(tr("Account turned off"), tr("They can't sign in until you turn it back on"), b("IsDisabled")) { if (!me) set("IsDisabled", it) }
                        ToggleRow(tr("Hidden on the sign-in screen"), tr("Their name isn't listed on sign-in pages"), b("IsHidden")) { set("IsHidden", it) }
                        ToggleRow(tr("Watch"), tr("Play movies and shows"), b("EnableMediaPlayback", true)) { set("EnableMediaPlayback", it) }
                        ToggleRow(tr("Download"), tr("Save titles to watch offline (PHOENIXA downloads)"), b("EnableContentDownloading", true)) { set("EnableContentDownloading", it) }
                        ToggleRow(tr("Watch from outside home"), tr("Use the server over the internet"), b("EnableRemoteAccess", true)) { set("EnableRemoteAccess", it) }
                        ToggleRow(tr("Video transcoding"), tr("Let the server convert videos their device can't play"), b("EnableVideoPlaybackTranscoding", true)) { set("EnableVideoPlaybackTranscoding", it) }
                        ToggleRow(tr("Audio transcoding"), tr("Let the server convert sound their device can't play"), b("EnableAudioPlaybackTranscoding", true)) { set("EnableAudioPlaybackTranscoding", it) }
                        ToggleRow(tr("Remuxing"), tr("Repackage a file without converting it"), b("EnablePlaybackRemuxing", true)) { set("EnablePlaybackRemuxing", it) }
                        ToggleRow(tr("Find subtitles online"), tr("Download subtitles (OpenSubtitles plugin)"), b("EnableSubtitleManagement")) { set("EnableSubtitleManagement", it) }
                        ToggleRow(tr("Delete media"), tr("Delete movies and episodes from the server"), b("EnableContentDeletion")) { set("EnableContentDeletion", it) }
                        ToggleRow(tr("Live TV"), tr("Watch Live TV"), b("EnableLiveTvAccess", true)) { set("EnableLiveTvAccess", it) }
                        ChoiceRow(tr("Watch together (SyncPlay)"), tr("Start and join watch parties"),
                            listOf("CreateAndJoinGroups" to tr("Start and join"), "JoinGroups" to tr("Join only"), "None" to tr("Not allowed")),
                            policy.optString("SyncPlayAccess", "CreateAndJoinGroups")) { set("SyncPlayAccess", it) }
                        ChoiceRow(tr("Streaming quality limit (outside home)"), tr("Caps the quality when they watch over the internet"),
                            listOf("0" to tr("No limit"), "40000000" to "40 Mbps", "20000000" to "20 Mbps", "10000000" to "10 Mbps", "4000000" to "4 Mbps"),
                            policy.optLong("RemoteClientBitrateLimit", 0).toString()) { set("RemoteClientBitrateLimit", it.toLong()) }
                        NumberRow(tr("Devices at the same time"), tr("How many devices can watch at once (0 = no limit)"), policy.optInt("MaxActiveSessions", 0), 1, 0, 20,
                            show = { if (it == 0) tr("No limit") else "$it" }) { set("MaxActiveSessions", it) }
                    }
                }

                Label(tr("Libraries they can see"))
                Panel {
                    ToggleRow(tr("Every library"), tr("Including libraries you add later"), b("EnableAllFolders", true)) { set("EnableAllFolders", it) }
                    if (!b("EnableAllFolders", true)) {
                        Spacer(Modifier.height(6.dp))
                        val chosen = (0 until (policy.optJSONArray("EnabledFolders")?.length() ?: 0)).map { policy.getJSONArray("EnabledFolders").optString(it).replace("-", "").lowercase() }.toSet()
                        libs.forEach { l ->
                            val on = l.itemId.replace("-", "").lowercase() in chosen
                            ToggleRow(l.name, libraryType(l.type), on) { now ->
                                val a = org.json.JSONArray()
                                val next = if (now) chosen + l.itemId.replace("-", "").lowercase() else chosen - l.itemId.replace("-", "").lowercase()
                                libs.filter { it.itemId.replace("-", "").lowercase() in next }.forEach { a.put(it.itemId) }
                                set("EnabledFolders", a)
                            }
                        }
                    }
                }

                val dirty = policy.toString() != original
                Buttons(12.dp) {
                    NovaButton(if (dirty) tr("Save changes") else tr("Saved"), Icons.Outlined.Save, primary = dirty) {
                        if (dirty) scope.act(st, tr("Saved."), after = { original = policy.toString(); onChanged() }) { full.savePolicy(u.id, policy) }
                    }
                    if (dirty) NovaButton(tr("Undo changes"), Icons.AutoMirrored.Outlined.Undo) { policy = org.json.JSONObject(original); v++ }
                    if (!me) NovaButton(tr("Delete user"), Icons.Outlined.DeleteOutline) { confirmDelete = true }
                }
                StatusLine(st)
            }
        }
        if (clearPass) Ask(
            tr("Remove {0}'s password?", u.name), tr("Anyone who can reach the server can then sign in as {0} without a password.", u.name), tr("Remove"),
            onConfirm = { clearPass = false; scope.act(pst, tr("Password removed."), after = onChanged) { full.setPassword(u.id, "") } },
            onDismiss = { clearPass = false }, icon = Icons.Outlined.Lock,
        )
        if (confirmDelete) Ask(
            tr("Delete {0}?", u.name), tr("Their account, watch history and favourites are removed from the server. This can't be undone."), tr("Delete"),
            onConfirm = { confirmDelete = false; scope.act(st, null, after = { onChanged(); onClose() }) { full.deleteUser(u.id) } },
            onDismiss = { confirmDelete = false },
        )
    }
}

private fun libraryType(t: String?) = when (t) {
    "movies" -> tr("Movies")
    "tvshows" -> tr("Shows")
    "music" -> tr("Music")
    "musicvideos" -> tr("Music videos")
    "homevideos" -> tr("Home videos and photos")
    "boxsets" -> tr("Collections")
    "books" -> tr("Books")
    "playlists" -> tr("Playlists")
    "livetv" -> tr("Live TV")
    null, "" -> tr("Mixed movies and shows")
    else -> t.replaceFirstChar { it.uppercase() }
}

// ---------------------------------------------------------------- Libraries

@Composable
private fun LibrariesSection() {
    val scope = rememberCoroutineScope()
    val st = rememberStatus()
    var libs by remember { mutableStateOf<List<org.phoenicx.nova.data.VirtualFolder>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var adding by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<String?>(null) }
    var last by remember { mutableStateOf<String?>(null) }
    var addPathTo by remember { mutableStateOf<String?>(null) }
    var renaming by remember { mutableStateOf<String?>(null) }
    var removing by remember { mutableStateOf<String?>(null) }
    var removePath by remember { mutableStateOf<Pair<String, String>?>(null) }
    LaunchedEffect(reload) {
        while (true) {
            runCatching { full.libraries() }.onSuccess { libs = it; error = null }.onFailure { if (libs == null) error = it.message }
            delay(if (libs?.any { it.refreshing } == true) 3000 else 15000)
        }
    }
    LaunchedEffect(DashTest.open, libs == null) {
        val o = DashTest.open ?: return@LaunchedEffect
        if (o == "lib+") { editing = null; adding = true } else if (o.startsWith("lib:")) { adding = false; editing = libs?.firstOrNull { it.name == o.removePrefix("lib:") }?.itemId }
    }
    val editLib = editing?.let { id -> libs?.firstOrNull { it.itemId == id } }
    if (adding || editLib != null) {
        BackHandler { adding = false; editing = null }
        // Which settings this Jellyfin version has, seen from the libraries already there
        val known = libs?.map { l -> l.options.keys().asSequence().toSet() }?.filter { it.isNotEmpty() }?.maxByOrNull { it.size }
        androidx.compose.runtime.key(editLib?.itemId) {
            LibraryEditor(if (adding) null else editLib, known, onClose = { adding = false; editing = null; reload++ }) { msg ->
                adding = false; editing = null; st.note = msg to true; reload++
            }
        }
        return
    }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            SectionTop(tr("Libraries"), tr("Your movie and show folders, and scanning them")) {
                NovaButton(tr("Scan all"), Icons.Outlined.Refresh) { scope.act(st, tr("Scanning every library…")) { full.scanAll() } }
                NovaButton(tr("Add library"), Icons.Outlined.Add, primary = true) { adding = true }
            }
            SectionBody {
                StatusLine(st)
                val list = libs
                when {
                    list == null && error != null -> Note(error, false)
                    list == null -> Box(Modifier.size(56.dp)) { NovaLoader() }
                    list.isEmpty() -> Note(tr("No libraries yet. Add one to start."), true)
                    else -> list.forEach { l ->
                        Panel {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(Nova.Cyan.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                                    Icon(if (l.type == "tvshows") Icons.Outlined.Tv else Icons.Outlined.Movie, null, tint = Nova.Cyan)
                                }
                                Spacer(Modifier.width(14.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(l.name, style = NovaType.Section, color = Nova.Text)
                                    Text(libraryType(l.type), style = NovaType.Label, color = Nova.TextDim)
                                }
                                SmallIconButton(Icons.Outlined.Edit) { renaming = l.name }
                                SmallIconButton(Icons.Outlined.DeleteOutline) { removing = l.name }
                            }
                            if (l.refreshing) {
                                Spacer(Modifier.height(10.dp))
                                Text(tr("Scanning… {0}%", l.progress.toInt()), style = NovaType.Label, color = Nova.Cyan)
                                Spacer(Modifier.height(4.dp))
                                ProgressBar((l.progress / 100).toFloat(), Modifier.fillMaxWidth(), height = 5)
                            }
                            Spacer(Modifier.height(10.dp))
                            Text(tr("FOLDERS"), style = NovaType.Caption, color = Nova.TextFaint)
                            l.paths.forEach { p ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Outlined.Folder, null, tint = Nova.TextDim, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(p, style = NovaType.Label, color = Nova.Text, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    SmallIconButton(Icons.Outlined.Close) { removePath = l.name to p }
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Buttons {
                                NovaButton(tr("Settings"), Icons.Outlined.Tune, primary = true, compact = true, focusRequester = startFocus(l.itemId == last)) { editing = l.itemId; last = l.itemId }
                                NovaButton(tr("Scan"), Icons.Outlined.Refresh, compact = true) {
                                    scope.act(st, tr("Scanning {0}…", l.name), after = { reload++ }) { full.scanLibrary(l.itemId) }
                                }
                                NovaButton(tr("Refresh all details & pictures"), Icons.Outlined.ImageSearch, compact = true) {
                                    scope.act(st, tr("Refreshing every title in {0}. This can take a while.", l.name), after = { reload++ }) { full.scanLibrary(l.itemId, fullMetadata = true) }
                                }
                                NovaButton(tr("Add a folder"), Icons.Outlined.CreateNewFolder, compact = true) { addPathTo = l.name }
                            }
                        }
                    }
                }
            }
        }
        addPathTo?.let { name ->
            FolderPicker(tr("Add a folder to {0}", name), onDismiss = { addPathTo = null }) { path ->
                addPathTo = null
                scope.act(st, tr("Added the folder to {0}.", name), after = { reload++ }) { full.addLibraryPath(name, path) }
            }
        }
        renaming?.let { name ->
            RenameDialog(name, onDismiss = { renaming = null }) { nn ->
                renaming = null
                if (nn.isNotBlank() && nn != name) scope.act(st, tr("Renamed to {0}.", nn), after = { reload++ }) { full.renameLibrary(name, nn) }
            }
        }
        removing?.let { name ->
            Ask(tr("Remove the library {0}?", name), tr("The library is removed from the server. Your files on the disk are not deleted."), tr("Remove"),
                onConfirm = { removing = null; scope.act(st, tr("Removed {0}.", name), after = { reload++ }) { full.removeLibrary(name) } },
                onDismiss = { removing = null })
        }
        removePath?.let { (name, path) ->
            Ask(tr("Remove this folder from {0}?", name), tr("{0}\n\nThe files stay on the disk; they just won't be in the library.", path), tr("Remove"),
                onConfirm = { removePath = null; scope.act(st, tr("Folder removed."), after = { reload++ }) { full.removeLibraryPath(name, path) } },
                onDismiss = { removePath = null })
        }
    }
}

private data class PickRequest(val title: String, val options: List<Pair<String, String>>, val chosen: List<String>, val many: Boolean, val onPick: (List<String>) -> Unit)

/** Opens parts of the Dashboard for the developer self-test only */
internal object DashTest {
    var open by mutableStateOf<String?>(null)
    var part by mutableIntStateOf(-1)
}

/** A long list to choose from (languages, countries), with a search box */
@Composable
private fun PickDialog(r: PickRequest, onDismiss: () -> Unit)= Overlay {
    var query by remember { mutableStateOf("") }
    var chosen by remember { mutableStateOf(r.chosen) }
    val req = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(100); runCatching { req.requestFocus() } }
    BackHandler { onDismiss() }
    val list = remember(query) {
        r.options.filter { it.second.contains(query.trim(), true) || it.first.equals(query.trim(), true) }
            .sortedByDescending { it.first in r.chosen }
    }
    DialogFrame(onDismiss) {
        Text(r.title, style = NovaType.Title, color = Nova.Text)
        Spacer(Modifier.height(12.dp))
        NovaTextField(query, { query = it }, tr("Search"), focusRequester = req, imeAction = ImeAction.Done)
        Spacer(Modifier.height(10.dp))
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = dialogListHeight()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            items(list) { (value, label) ->
                val on = value in chosen
                FocusSurface(
                    onClick = {
                        if (r.many) chosen = if (on) chosen - value else chosen + value
                        else { r.onPick(listOf(value)); onDismiss() }
                    },
                    modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp), focusedScale = 1f, borderWidth = 0.dp, glow = false,
                ) { f ->
                    Row(Modifier.fillMaxWidth().background(if (f) Color(0x22FFFFFF) else Color(0x0FFFFFFF)).padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(label, style = NovaType.Label, color = if (on) Nova.Cyan else Nova.Text, modifier = Modifier.weight(1f), maxLines = 1)
                        if (on) Icon(Icons.Outlined.Check, null, tint = Nova.Cyan, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Buttons(12.dp) {
            if (r.many) NovaButton(tr("Use these ({0})", chosen.size), Icons.Outlined.Check, primary = true) { r.onPick(chosen); onDismiss() }
            NovaButton(tr("Cancel"), onClick = onDismiss)
        }
    }
}

/** A setting that opens a list to choose from */
@Composable
private fun PickRow(title: String, desc: String, value: String, onClick: () -> Unit) {
    FocusSurface(onClick = onClick, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), focusedScale = 1.01f, borderWidth = 0.dp, glow = false) { focused ->
        Row(Modifier.fillMaxWidth().background(if (focused) Color(0x22FFFFFF) else Color(0x0FFFFFFF)).padding(horizontal = 14.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = NovaType.Button, color = Nova.Text)
                if (desc.isNotBlank()) Text(desc, style = NovaType.Label.copy(fontSize = 12.sp), color = Nova.TextDim)
            }
            Spacer(Modifier.width(12.dp))
            Text(value, style = NovaType.Button, color = Nova.Cyan, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = if (Lay.phone) 130.dp else 220.dp))
            Icon(Icons.Outlined.ChevronRight, null, tint = Nova.TextDim)
        }
    }
}

/** Sources in order of priority: a switch for each, and arrows to move one up or down */
@Composable
private fun ProviderList(title: String, desc: String, list: List<LibProvider>, onToggle: ((String) -> Unit)?, onMove: ((String, Int) -> Unit)?) {
    if (list.isEmpty()) return
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0x0FFFFFFF)).padding(horizontal = 14.dp, vertical = 11.dp)) {
        Text(title, style = NovaType.Button, color = Nova.Text)
        if (desc.isNotBlank()) Text(desc, style = NovaType.Label.copy(fontSize = 12.sp), color = Nova.TextDim)
        Spacer(Modifier.height(6.dp))
        list.forEachIndexed { i, p ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (onMove != null && list.size > 1) Text("${i + 1}", style = NovaType.Label, color = Nova.TextFaint, modifier = Modifier.width(22.dp))
                Text(p.name, style = NovaType.Label, color = if (p.on) Nova.Text else Nova.TextFaint, modifier = Modifier.weight(1f).padding(vertical = 9.dp))
                if (onMove != null && list.size > 1) {
                    if (i > 0) SmallIconButton(Icons.Outlined.ArrowUpward) { onMove(p.name, -1) }
                    if (i < list.lastIndex) SmallIconButton(Icons.Outlined.ArrowDownward) { onMove(p.name, 1) }
                    Spacer(Modifier.width(8.dp))
                }
                if (onToggle != null) FocusSurface(onClick = { onToggle(p.name) }, shape = RoundedCornerShape(13.dp), focusedScale = 1.06f, borderWidth = 0.dp, glow = false) { Switch(p.on) }
            }
        }
    }
}

private fun titleKind(t: String) = when (t) {
    "Movie" -> tr("Movies"); "Series" -> tr("Shows"); "Season" -> tr("Seasons"); "Episode" -> tr("Episodes")
    "MusicArtist" -> tr("Artists"); "MusicAlbum" -> tr("Albums"); "Audio" -> tr("Songs"); "MusicVideo" -> tr("Music videos")
    "Book" -> tr("Books"); "AudioBook" -> tr("Audiobooks"); "BoxSet" -> tr("Collections"); "Video" -> tr("Videos"); "Photo" -> tr("Photos"); "PhotoAlbum" -> tr("Photo albums")
    else -> t
}

private fun pictureKind(k: String) = when (k) {
    "Primary" -> tr("Poster"); "Art" -> tr("Clear art"); "Thumb" -> tr("Thumbnail"); "BoxRear" -> tr("Back of the box"); "Disc" -> tr("Disc")
    else -> k
}

/**
 * One library with every setting Jellyfin has for it, arranged in a few parts.
 * [existing] null = adding a new one (name, kind and folders first).
 */
@Composable
private fun LibraryEditor(existing: VirtualFolder?, known: Set<String>?, onClose: () -> Unit, onSaved: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val st = rememberStatus()
    var name by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(if (existing == null) "movies" else existing.type.orEmpty()) }
    var folders by remember { mutableStateOf<List<String>>(emptyList()) }
    var picking by remember { mutableStateOf(false) }
    var form by remember { mutableStateOf<LibraryForm?>(null) }
    var choicesError by remember { mutableStateOf<String?>(null) }
    var languages by remember { mutableStateOf<List<org.phoenicx.nova.data.ServerLanguage>>(emptyList()) }
    var countries by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var pick by remember { mutableStateOf<PickRequest?>(null) }
    var part by remember { mutableIntStateOf(0) }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(DashTest.part) { if (DashTest.part >= 0) part = DashTest.part }
    LaunchedEffect(Unit) {
        languages = runCatching { full.languages() }.getOrDefault(emptyList())
        countries = runCatching { full.countries() }.getOrDefault(emptyList())
    }
    LaunchedEffect(type, reload) {
        val offered = runCatching { full.libraryChoices(type, existing == null) }
        choicesError = offered.exceptionOrNull()?.message
        val now = if (existing == null) LibraryForm.startNew(form?.options)
        else org.json.JSONObject((runCatching { full.libraries().firstOrNull { it.itemId == existing.itemId } }.getOrNull() ?: existing).options.toString())
        form = LibraryForm(now, offered.getOrDefault(org.json.JSONObject()), known)
    }

    val video = type in listOf("", "movies", "tvshows", "musicvideos", "homevideos")
    val subs = type in listOf("", "movies", "tvshows", "musicvideos")
    val parts = buildList {
        add(0 to tr("General")); add(1 to tr("Details")); add(2 to tr("Pictures"))
        if (subs) add(3 to tr("Subtitles"))
        if (video) add(4 to tr("Previews & intros"))
        if (type == "music") add(5 to tr("Music"))
    }
    val shown = parts.firstOrNull { it.first == part }?.first ?: 0

    fun save() {
        val f = form ?: return
        if (existing == null) {
            when {
                name.isBlank() -> { st.note = tr("Give the library a name first.") to false; part = 0 }
                folders.isEmpty() -> { st.note = tr("Add at least one folder first.") to false; part = 0 }
                else -> scope.act(st, null, after = { onSaved(tr("Added {0}. The first scan has started.", name)) }) { full.addLibrary(name, type, folders, f.options) }
            }
        } else if (f.dirty) scope.act(st, tr("Saved. New titles use these settings; for titles already there, use \"Refresh all details & pictures\"."), after = { reload++ }) {
            full.saveLibraryOptions(existing.itemId, f.options)
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            SectionTop(existing?.name ?: tr("Add a library"), if (existing == null) tr("Name, kind and folder are enough. Everything else is optional.") else tr("{0} · every setting of this library", libraryType(existing.type))) {
                NovaButton(tr("Back to libraries"), Icons.AutoMirrored.Outlined.ArrowBack, focusRequester = startFocus()) { onClose() }
                if (existing == null) NovaButton(tr("Add library"), Icons.Outlined.Add, primary = true) { save() }
                else if (form?.dirty == true) NovaButton(tr("Save changes"), Icons.Outlined.Save, primary = true) { save() }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(start = startPad, end = Lay.side, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                parts.forEach { (id, label) -> SortChip(label, shown == id) { part = id } }
            }
            Box(Modifier.padding(start = startPad)) { StatusLine(st) }
            val f = form
            if (f == null) { Box(Modifier.size(56.dp)) { NovaLoader() }; return@Column }
            androidx.compose.runtime.key(shown) {
                SectionBody {
                    if (choicesError != null && shown != 0) Note(tr("Couldn't read which downloaders the server has: {0}", choicesError), false)
                    when (shown) {
                        0 -> {
                            if (existing == null) {
                                Label(tr("The library"))
                                Panel {
                                    NovaTextField(name, { name = it.take(60) }, tr("Name"), placeholder = tr("Movies"), imeAction = ImeAction.Done)
                                    Spacer(Modifier.height(12.dp))
                                    ChoiceRow(tr("Kind"), "", listOf("movies", "tvshows", "music", "musicvideos", "homevideos", "books", "").map { it to libraryType(it) }, type) { type = it }
                                    Spacer(Modifier.height(12.dp))
                                    Text(tr("FOLDERS ON THE SERVER"), style = NovaType.Caption, color = Nova.TextFaint)
                                    folders.forEach { p ->
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Outlined.Folder, null, tint = Nova.Cyan, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(8.dp))
                                            Text(p, style = NovaType.Label, color = Nova.Text, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            SmallIconButton(Icons.Outlined.Close) { folders = folders - p }
                                        }
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    NovaButton(if (folders.isEmpty()) tr("Choose a folder") else tr("Add another folder"), Icons.Outlined.CreateNewFolder, compact = true) { picking = true }
                                }
                            }
                            Label(tr("General"))
                            LibraryGeneral(f, type, languages, countries) { pick = it }
                        }
                        1 -> LibraryDetails(f)
                        2 -> LibraryPictures(f)
                        3 -> LibrarySubtitles(f, languages) { pick = it }
                        4 -> LibraryPreviews(f)
                        5 -> LibraryMusic(f)
                    }
                    if (existing != null && f.dirty) Buttons(12.dp) {
                        NovaButton(tr("Save changes"), Icons.Outlined.Save, primary = true) { save() }
                        NovaButton(tr("Undo changes"), Icons.AutoMirrored.Outlined.Undo) { st.note = null; reload++ }
                    }
                }
            }
        }
        if (picking) FolderPicker(tr("Choose the folder"), onDismiss = { picking = false }) { p -> picking = false; if (p !in folders) folders = folders + p }
        pick?.let { r -> PickDialog(r) { pick = null } }
    }
}

@Composable
private fun OptionToggle(f: LibraryForm, key: String, title: String, desc: String) {
    if (f.has(key)) ToggleRow(title, desc, f.bool(key)) { f.set(key, it) }
}

@Composable
private fun LibraryGeneral(
    f: LibraryForm, type: String, languages: List<org.phoenicx.nova.data.ServerLanguage>, countries: List<Pair<String, String>>, ask: (PickRequest) -> Unit,
) {
    val lang = f.str("PreferredMetadataLanguage")
    val country = f.str("MetadataCountryCode")
    PickRow(tr("Language for titles and descriptions"), tr("Which language details are downloaded in"), if (lang.isBlank()) tr("Server default") else languages.firstOrNull { it.two == lang }?.name?.let { org.phoenicx.nova.i18n.I18n.spoken(it) } ?: lang) {
        ask(PickRequest(tr("Language"), listOf("" to tr("Server default")) + languages.filter { it.two.isNotBlank() }.map { it.two to org.phoenicx.nova.i18n.I18n.spoken(it.name) }, listOf(lang), false) { f.set("PreferredMetadataLanguage", it.first()) })
    }
    PickRow(tr("Country"), tr("Used for age ratings and release dates"), if (country.isBlank()) tr("Server default") else org.phoenicx.nova.i18n.ServerWords.country(country, countries.firstOrNull { it.first == country }?.second ?: country)) {
        ask(PickRequest(tr("Country"), listOf("" to tr("Server default")) + countries.map { (c, n) -> c to org.phoenicx.nova.i18n.ServerWords.country(c, n) }, listOf(country), false) { f.set("MetadataCountryCode", it.first()) })
    }
    val days = f.int("AutomaticRefreshIntervalDays")
    ChoiceRow(
        tr("Refresh details from the internet"), tr("How often titles already in the library are looked up again"),
        (listOf(0, 30, 60, 90) + days).distinct().sorted().map { "$it" to if (it == 0) tr("Never") else tr("Every {0} days", it) }, "$days",
    ) { f.set("AutomaticRefreshIntervalDays", it.toInt()) }
    OptionToggle(f, "Enabled", tr("Library on"), tr("Off hides this library from everyone without removing it"))
    OptionToggle(f, "EnableRealtimeMonitor", tr("Notice new files right away"), tr("Changes in the folders are picked up at once, on drives that support it"))
    if (type == "movies" || type == "") OptionToggle(f, "AutomaticallyAddToCollection", tr("Make collections by itself"), tr("When at least 2 movies belong to the same collection, they're put together"))
    if (type == "tvshows") {
        OptionToggle(f, "EnableAutomaticSeriesGrouping", tr("Join a show spread over several folders"), tr("It then appears as one show"))
        NovaTextField(f.str("SeasonZeroDisplayName"), { f.set("SeasonZeroDisplayName", it) }, tr("Name for season 0"), placeholder = tr("Specials"), imeAction = ImeAction.Done)
    }
    if (type == "homevideos") OptionToggle(f, "EnablePhotos", tr("Show photos"), tr("Pictures are shown next to the videos"))
    if (type != "books" && type != "music" && type != "boxsets" && type != "playlists") {
        OptionToggle(f, "EnableEmbeddedTitles", tr("Use the title inside the file"), tr("Instead of the file name, when nothing is found online"))
        if (f.bool("EnableEmbeddedTitles")) OptionToggle(f, "EnableEmbeddedExtrasTitles", tr("Also for extras"), tr("Trailers and extras often carry the movie's own title"))
    }
    if (type == "tvshows") OptionToggle(f, "EnableEmbeddedEpisodeInfos", tr("Use the episode numbers inside the file"), tr("Instead of the file name, when the file has them"))
}

@Composable
private fun LibraryDetails(f: LibraryForm) {
    Text(tr("Switch sources on or off, and put the best one first. The ones below only fill in what's missing."), style = NovaType.Label, color = Nova.TextDim, modifier = Modifier.padding(start = 4.dp))
    f.types.forEach { t ->
        val l = f.typeProviders(t, "MetadataFetchers", "MetadataFetcherOrder")
        ProviderList(tr("{0}: where details come from", titleKind(t)), "", l, { f.toggleType(t, "MetadataFetchers", it) }) { n, by -> f.moveType(t, "MetadataFetcherOrder", l.map { it.name }, n, by) }
    }
    val readers = f.readers()
    if (readers.size > 1) ProviderList(tr("Details saved next to the files"), tr("Which kind of file is read first"), readers.map { LibProvider(it, true) }, null) { n, by -> f.move(readers, n, by, "LocalMetadataReaderOrder") }
    ProviderList(tr("Save details next to the files"), tr("The file formats to write (for example NFO for Kodi)"), f.savers(), { f.toggleSaver(it) }, null)
    f.types.forEach { t ->
        val l = f.typeProviders(t, "SimilarItemProviders", "SimilarItemProviderOrder")
        ProviderList(tr("{0}: where \"More like this\" comes from", titleKind(t)), "", l, { f.toggleType(t, "SimilarItemProviders", it) }) { n, by -> f.moveType(t, "SimilarItemProviderOrder", l.map { it.name }, n, by) }
    }
}

@Composable
private fun LibraryPictures(f: LibraryForm) {
    OptionToggle(f, "SaveLocalMetadata", tr("Save pictures next to the files"), tr("Posters and backgrounds are kept in your media folders"))
    f.types.forEach { t ->
        val l = f.typeProviders(t, "ImageFetchers", "ImageFetcherOrder")
        if (l.isEmpty()) return@forEach
        ProviderList(tr("{0}: where pictures come from", titleKind(t)), tr("The first one is tried first"), l, { f.toggleType(t, "ImageFetchers", it) }) { n, by -> f.moveType(t, "ImageFetcherOrder", l.map { it.name }, n, by) }
        val kinds = f.pictureKinds(t)
        if (kinds.size > 1 || (kinds.size == 1 && kinds[0] != "Primary")) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0x0FFFFFFF)).padding(horizontal = 14.dp, vertical = 11.dp)) {
                Text(tr("{0}: which pictures to download", titleKind(t)), style = NovaType.Button, color = Nova.Text)
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    kinds.filter { it != "Backdrop" }.forEach { k ->
                        val on = f.picture(t, k).first > 0
                        SortChip((if (on) "✓ " else "") + pictureKind(k), on) { f.setPicture(t, k, if (on) 0 else 1, 0) }
                    }
                }
                if ("Backdrop" in kinds) {
                    val (count, width) = f.picture(t, "Backdrop")
                    Spacer(Modifier.height(8.dp))
                    NumberRow(tr("Background pictures"), tr("How many for each title"), count, 1, 0, 30, show = { if (it == 0) tr("None") else "$it" }) { f.setPicture(t, "Backdrop", it, width) }
                    if (count > 0) { Spacer(Modifier.height(6.dp)); NumberRow(tr("Smallest background width"), tr("Smaller ones are skipped"), width, 160, 0, 3840, show = { if (it == 0) tr("Any") else "$it px" }) { f.setPicture(t, "Backdrop", count, it) } }
                }
            }
        }
    }
}

@Composable
private fun LibrarySubtitles(f: LibraryForm, languages: List<org.phoenicx.nova.data.ServerLanguage>, ask: (PickRequest) -> Unit) {
    if (f.has("AllowEmbeddedSubtitles")) ChoiceRow(
        tr("Subtitles inside the video file"), tr("Which kinds may be used. A change needs a full refresh of the library."),
        listOf("AllowAll" to tr("All"), "AllowText" to tr("Text only"), "AllowImage" to tr("Pictures only"), "AllowNone" to tr("None")),
        f.str("AllowEmbeddedSubtitles").ifBlank { "AllowAll" },
    ) { f.set("AllowEmbeddedSubtitles", it) }
    val subs = f.providers("SubtitleFetchers", "DisabledSubtitleFetchers", "SubtitleFetcherOrder")
    Label(tr("Download subtitles by itself"))
    if (subs.isEmpty()) {
        Note(tr("The server has no subtitle downloader. Install one (for example Open Subtitles) under Plugins, then come back here."), true)
        return
    }
    val chosen = f.list("SubtitleDownloadLanguages")
    PickRow(tr("Languages to download"), tr("Nothing is downloaded until you choose one"), if (chosen.isEmpty()) tr("None") else chosen.joinToString(", ") { c -> languages.firstOrNull { it.three == c }?.name?.let { org.phoenicx.nova.i18n.I18n.spoken(it) } ?: c }) {
        ask(PickRequest(tr("Subtitle languages"), languages.filter { it.three.isNotBlank() }.map { it.three to org.phoenicx.nova.i18n.I18n.spoken(it.name) }, chosen, true) { f.set("SubtitleDownloadLanguages", it) })
    }
    ProviderList(tr("Where subtitles come from"), tr("The first one is tried first"), subs, { f.toggle(it, "DisabledSubtitleFetchers") }) { n, by -> f.move(subs.map { it.name }, n, by, "SubtitleFetcherOrder") }
    OptionToggle(f, "RequirePerfectSubtitleMatch", tr("Only a perfect match"), tr("Subtitles made for exactly this file. Off finds more, but some may be out of time."))
    OptionToggle(f, "SkipSubtitlesIfAudioTrackMatches", tr("Skip when the sound is already in that language"), tr("Off = every video gets subtitles"))
    OptionToggle(f, "SkipSubtitlesIfEmbeddedSubtitlesPresent", tr("Skip when the file already has subtitles"), "")
    OptionToggle(f, "SaveSubtitlesWithMedia", tr("Save subtitles next to the files"), tr("Off = kept in the server's own folder"))
}

@Composable
private fun LibraryPreviews(f: LibraryForm) {
    if (f.has("EnableTrickplayImageExtraction")) {
        Label(tr("Preview pictures on the seek bar (trickplay)"))
        OptionToggle(f, "EnableTrickplayImageExtraction", tr("Make preview pictures"), tr("Small pictures while you drag the seek bar. Making them takes the server time and space."))
        if (f.bool("EnableTrickplayImageExtraction")) OptionToggle(f, "ExtractTrickplayImagesDuringLibraryScan", tr("Make them during the scan"), tr("Off = made later by the scheduled task"))
        OptionToggle(f, "SaveTrickplayWithMedia", tr("Save them next to the files"), tr("Easier when you move your media"))
    }
    Label(tr("Chapter pictures"))
    OptionToggle(f, "EnableChapterImageExtraction", tr("Make a picture for each chapter"), tr("For choosing a scene. Can be slow and take several GB."))
    if (f.bool("EnableChapterImageExtraction")) OptionToggle(f, "ExtractChapterImagesDuringLibraryScan", tr("Make them during the scan"), tr("Off = made at night by the scheduled task"))
    val seg = f.providers("MediaSegmentProviders", "DisabledMediaSegmentProviders", "MediaSegmentProviderOrder")
    if (seg.isNotEmpty()) {
        Label(tr("Intros and credits"))
        ProviderList(tr("Where intro and credits times come from"), tr("For the Skip intro button"), seg, { f.toggle(it, "DisabledMediaSegmentProviders") }) { n, by -> f.move(seg.map { it.name }, n, by, "MediaSegmentProviderOrder") }
    }
}

@Composable
private fun LibraryMusic(f: LibraryForm) {
    OptionToggle(f, "EnableLUFSScan", tr("Measure loudness"), tr("So songs play equally loud. Makes scans longer."))
    val lyr = f.providers("LyricFetchers", "DisabledLyricFetchers", "LyricFetcherOrder")
    ProviderList(tr("Where lyrics come from"), tr("The first one is tried first"), lyr, { f.toggle(it, "DisabledLyricFetchers") }) { n, by -> f.move(lyr.map { it.name }, n, by, "LyricFetcherOrder") }
    OptionToggle(f, "SaveLyricsWithMedia", tr("Save lyrics next to the songs"), "")
    OptionToggle(f, "PreferNonstandardArtistsTag", tr("Prefer the ARTISTS tag"), tr("Instead of ARTIST, when a file has both"))
    OptionToggle(f, "UseCustomTagDelimiters", tr("Split artists and genres at your own characters"), "")
    if (f.has("UseCustomTagDelimiters") && f.bool("UseCustomTagDelimiters")) {
        NovaTextField(f.list("CustomTagDelimiters").joinToString(""), { t -> f.set("CustomTagDelimiters", t.map { it.toString() }.distinct()) }, tr("Characters to split at"), imeAction = ImeAction.Done)
        LongTextRow(tr("Never split these (one on each line)"), f.list("DelimiterWhitelist").joinToString("\n"), mono = false) { t -> f.set("DelimiterWhitelist", t.split('\n')) }
    }
}

/** Browse the server's own disks to choose a folder */
@Composable
private fun FolderPicker(title: String, onDismiss: () -> Unit, onPick: (String) -> Unit)= Overlay {
    var path by remember { mutableStateOf<String?>(null) }
    var entries by remember { mutableStateOf<List<org.phoenicx.nova.data.DirEntry>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var typed by remember { mutableStateOf("") }
    LaunchedEffect(path) {
        entries = null; error = null
        runCatching { full.browse(path) }.onSuccess { entries = it }.onFailure { error = it.message }
        typed = path ?: ""
    }
    val scope = rememberCoroutineScope()
    BackHandler { onDismiss() }
    DialogFrame(onDismiss) {
        Text(title, style = NovaType.Title, color = Nova.Text)
        Text(tr("Folders on the server's own disk"), style = NovaType.Label, color = Nova.TextDim)
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Box(Modifier.weight(1f)) { NovaTextField(typed, { typed = it }, tr("Path"), imeAction = ImeAction.Done, onDone = { path = typed.ifBlank { null } }) }
            Spacer(Modifier.width(10.dp))
            NovaButton(tr("Up"), Icons.Outlined.ArrowUpward) {
                val p = path ?: return@NovaButton
                scope.launch { path = full.parentPath(p) }
            }
        }
        Spacer(Modifier.height(10.dp))
        Column(Modifier.fillMaxWidth().heightIn(max = dialogListHeight()).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val e = entries
            when {
                error != null -> Note(error, false)
                e == null -> Box(Modifier.size(44.dp)) { NovaLoader() }
                e.isEmpty() -> Text(tr("No folders inside"), style = NovaType.Label, color = Nova.TextDim)
                else -> e.forEach { d ->
                    FocusSurface(onClick = { path = d.path }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp), focusedScale = 1.01f, borderWidth = 0.dp, glow = false) { f ->
                        Row(Modifier.fillMaxWidth().background(if (f) Color(0x22FFFFFF) else Color(0x0FFFFFFF)).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Folder, null, tint = Nova.Cyan, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(10.dp))
                            Text(d.name, style = NovaType.Label, color = Nova.Text, maxLines = 1)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Buttons(12.dp) {
            NovaButton(tr("Use this folder"), Icons.Outlined.Check, primary = true) { val p = typed.trim(); if (p.isNotEmpty()) onPick(p) }
            NovaButton(tr("Cancel"), onClick = onDismiss)
        }
    }
}

// ---------------------------------------------------------------- Playback

@Composable
private fun PlaybackSection() {
    Column(Modifier.fillMaxSize()) {
        SectionTop(tr("Playback"), tr("Transcoding, resuming and streaming limits"))
        SectionBody {
            ConfigPanel("encoding", tr("Transcoding"), tr("Used only when a device can't play a file as it is (PHOENIXA always tries direct play first)")) { c ->
                ChoiceRow(tr("Hardware acceleration"), tr("Let the server's graphics chip convert videos (much faster, if the server has one)"),
                    listOf("none" to tr("Off"), "nvenc" to "NVIDIA", "qsv" to "Intel QuickSync", "vaapi" to "VA-API", "amf" to "AMD",
                        "videotoolbox" to "Apple", "v4l2m2m" to "V4L2", "rkmpp" to "Rockchip"),
                    c.str("HardwareAccelerationType").ifBlank { "none" }) { c.set("HardwareAccelerationType", it) }
                ToggleRow(tr("Hardware encoding"), tr("Also use the graphics chip to encode"), c.bool("EnableHardwareEncoding")) { c.set("EnableHardwareEncoding", it) }
                ToggleRow(tr("Tone mapping"), tr("Keep HDR colours right when converting to SDR"), c.bool("EnableTonemapping")) { c.set("EnableTonemapping", it) }
                ToggleRow(tr("Allow HEVC encoding"), tr("Smaller files for devices that play HEVC"), c.bool("AllowHevcEncoding")) { c.set("AllowHevcEncoding", it) }
                ToggleRow(tr("Allow AV1 encoding"), "", c.bool("AllowAv1Encoding")) { c.set("AllowAv1Encoding", it) }
                ToggleRow(tr("Throttle transcodes"), tr("Pause converting when far enough ahead (saves CPU)"), c.bool("EnableThrottling")) { c.set("EnableThrottling", it) }
                ToggleRow(tr("Delete old segments"), tr("Free disk space while transcoding"), c.bool("EnableSegmentDeletion")) { c.set("EnableSegmentDeletion", it) }
                NumberRow(tr("Encoding threads"), tr("0 = automatic"), c.int("EncodingThreadCount", -1).coerceAtLeast(0), 1, 0, 64,
                    show = { if (it == 0) tr("Auto") else "$it" }) { c.set("EncodingThreadCount", if (it == 0) -1 else it) }
                ChoiceRow(tr("Quality / speed"), tr("Slower gives better quality at the same size"),
                    // ("auto" since Jellyfin 10.10, empty before)
                        listOf((if (c.str("EncoderPreset").isEmpty()) "" else "auto") to tr("Auto"), "ultrafast" to tr("Ultra fast"), "superfast" to tr("Super fast"), "veryfast" to tr("Very fast"),
                            "faster" to tr("Faster"), "fast" to tr("Fast"), "medium" to tr("Medium"), "slow" to tr("Slow"), "slower" to tr("Slower"), "veryslow" to tr("Very slow")),
                        c.str("EncoderPreset")) { c.set("EncoderPreset", it) }
                TextRow(tr("Transcoding folder"), c.str("TranscodingTempPath"), tr("Default")) { c.set("TranscodingTempPath", it) }
            }
            ConfigPanel("", tr("Resume and streaming"), tr("When a title counts as started or watched, and the quality limit for watching away from home")) { c ->
                NumberRow(tr("Start resuming after"), tr("Stopping before this point doesn't save your place"), c.int("MinResumePct", 5), 1, 0, 50, show = { "$it %" }) { c.set("MinResumePct", it) }
                NumberRow(tr("Counts as watched after"), tr("Stopping after this point marks it watched"), c.int("MaxResumePct", 90), 1, 50, 100, show = { "$it %" }) { c.set("MaxResumePct", it) }
                NumberRow(tr("Shortest title to resume"), tr("Shorter videos always start from the beginning"), c.int("MinResumeDurationSeconds", 300), 30, 0, 3600,
                    show = { tr("{0} min {1} s", it / 60, it % 60) }) { c.set("MinResumeDurationSeconds", it) }
                ChoiceRow(tr("Streaming limit away from home"), tr("For everyone watching over the internet"),
                    listOf("0" to tr("No limit"), "40000000" to "40 Mbps", "20000000" to "20 Mbps", "10000000" to "10 Mbps", "4000000" to "4 Mbps"),
                    c.int("RemoteClientBitrateLimit", 0).toString()) { c.set("RemoteClientBitrateLimit", it.toInt()) }
            }
        }
    }
}

// ---------------------------------------------------------------- Scheduled tasks

@Composable
private fun TasksSection() {
    val scope = rememberCoroutineScope()
    val st = rememberStatus()
    var tasks by remember { mutableStateOf<List<org.phoenicx.nova.data.SchedTask>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var poke by remember { mutableIntStateOf(0) }
    LaunchedEffect(poke) {
        while (true) {
            runCatching { full.tasks() }.onSuccess { tasks = it; error = null }.onFailure { if (tasks == null) error = it.message }
            delay(if (tasks?.any { it.state == "Running" } == true) 2000 else 10000)
        }
    }
    Column(Modifier.fillMaxSize()) {
        SectionTop(tr("Scheduled tasks"), tr("Jobs the server runs by itself; start or stop any of them here"))
        SectionBody {
            StatusLine(st)
            val list = tasks
            when {
                list == null && error != null -> Note(error, false)
                list == null -> Box(Modifier.size(56.dp)) { NovaLoader() }
                else -> list.groupBy { it.category }.toSortedMap().forEach { (cat, items) ->
                    Label(tr(cat))
                    Panel {
                        items.forEachIndexed { i, t ->
                            if (i > 0) Spacer(Modifier.height(10.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(org.phoenicx.nova.i18n.ServerWords.show(t.name), style = NovaType.Button, color = Nova.Text)
                                    Text(
                                        when {
                                            t.state == "Running" -> tr("Running · {0}%", t.progress.toInt())
                                            t.state == "Cancelling" -> tr("Stopping…")
                                            t.lastEnd != null -> (if (t.lastStatus == "Completed") tr("Done") + " " else (t.lastStatus?.let { tr(it) } ?: tr("Ran")) + " ") + AdminApi.ago(t.lastEnd)
                                            else -> t.description.ifBlank { tr("Hasn't run yet") }
                                        },
                                        style = NovaType.Label.copy(fontSize = 12.sp),
                                        color = if (t.lastStatus == "Failed") Nova.Rose else Nova.TextDim, maxLines = 2,
                                    )
                                }
                                if (t.state == "Running") NovaButton(tr("Stop"), Icons.Outlined.Stop, compact = true) {
                                    scope.act(st, null, after = { poke++ }) { full.stopTask(t.id) }
                                } else NovaButton(tr("Run"), Icons.Outlined.PlayArrow, compact = true) {
                                    scope.act(st, tr("{0} started.", org.phoenicx.nova.i18n.ServerWords.show(t.name)), after = { poke++ }) { full.runTask(t.id) }
                                }
                            }
                            if (t.state == "Running") { Spacer(Modifier.height(6.dp)); ProgressBar((t.progress / 100).toFloat(), Modifier.fillMaxWidth(), height = 5) }
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Plugins

@Composable
private fun PluginsSection() {
    val scope = rememberCoroutineScope()
    val st = rememberStatus()
    var view by remember { mutableIntStateOf(0) }  // 0 installed, 1 catalogue, 2 repositories
    var installed by remember { mutableStateOf<List<org.phoenicx.nova.data.InstalledPlugin>?>(null) }
    var catalog by remember { mutableStateOf<List<org.phoenicx.nova.data.CatalogPackage>?>(null) }
    var repos by remember { mutableStateOf<List<org.phoenicx.nova.data.PluginRepo>?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var removing by remember { mutableStateOf<org.phoenicx.nova.data.InstalledPlugin?>(null) }
    var newRepoName by remember { mutableStateOf("") }
    var newRepoUrl by remember { mutableStateOf("") }
    var restartNeeded by remember { mutableStateOf(false) }
    LaunchedEffect(reload) {
        installed = runCatching { full.plugins() }.getOrNull() ?: installed
        catalog = runCatching { full.catalog() }.getOrNull() ?: catalog
        repos = runCatching { full.repositories() }.getOrNull() ?: repos
    }
    fun newer(p: org.phoenicx.nova.data.InstalledPlugin) = catalog?.firstOrNull { it.guid.replace("-", "").equals(p.id.replace("-", ""), true) }
        ?.takeIf { it.latest != null && AdminApi.compareVersions(it.latest, p.version) > 0 }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            SectionTop(tr("Plugins"), tr("Add-ons for your server")) {
                SortChip(tr("Installed"), view == 0) { view = 0 }
                SortChip(tr("Catalogue"), view == 1) { view = 1 }
                SortChip(tr("Repositories"), view == 2) { view = 2 }
            }
            SectionBody {
                if (restartNeeded) RestartNote(tr("Restart the server to finish installing or removing plugins.")) {
                    scope.act(st, tr("The server is restarting. It's back in about a minute."), after = { restartNeeded = false }) { admin.restart() }
                }
                StatusLine(st)
                when (view) {
                    0 -> {
                        val list = installed
                        if (list == null) Box(Modifier.size(56.dp)) { NovaLoader() }
                        else list.forEach { p ->
                            Panel {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Outlined.Extension, null, tint = if (p.status == "Active") Nova.Cyan else Nova.TextDim, modifier = Modifier.size(26.dp))
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text(p.name, style = NovaType.Section, color = Nova.Text)
                                            Badge(when (p.status) { "Active" -> tr("Active"); "Disabled" -> tr("Off"); "Restart" -> tr("Restart needed"); "Malfunctioned" -> tr("Not working"); else -> p.status },
                                                if (p.status == "Active") Nova.Green else Nova.Gold)
                                        }
                                        Text(tr("Version {0}", p.version) + (p.description.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""),
                                            style = NovaType.Label, color = Nova.TextDim, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                Spacer(Modifier.height(10.dp))
                                Buttons(10.dp) {
                                    newer(p)?.let { c ->
                                        NovaButton(tr("Update to {0}", c.latest), Icons.Outlined.SystemUpdate, primary = true, compact = true) {
                                            scope.act(st, tr("{0} installed.", "${p.name} ${c.latest}"), after = { restartNeeded = true; reload++ }) { full.install(c) }
                                        }
                                    }
                                    if (p.status == "Active" || p.status == "Disabled") NovaButton(if (p.status == "Active") tr("Turn off") else tr("Turn on"),
                                        if (p.status == "Active") Icons.Outlined.ToggleOff else Icons.Outlined.ToggleOn, compact = true) {
                                        scope.act(st, null, after = { restartNeeded = true; reload++ }) { full.setPluginEnabled(p, p.status != "Active") }
                                    }
                                    if (p.canUninstall) NovaButton(tr("Uninstall"), Icons.Outlined.DeleteOutline, compact = true) { removing = p }
                                }
                            }
                        }
                    }
                    1 -> {
                        NovaTextField(query, { query = it }, "", placeholder = tr("Search the catalogue"), icon = Icons.Outlined.Search, imeAction = ImeAction.Search)
                        val list = catalog
                        if (list == null) Box(Modifier.size(56.dp)) { NovaLoader() }
                        else {
                            val have = installed.orEmpty().map { it.id.replace("-", "").lowercase() }.toSet()
                            list.filter { query.isBlank() || it.name.contains(query, true) || it.description.contains(query, true) }
                                .groupBy { it.category }.toSortedMap().forEach { (cat, items) ->
                                    Label(cat)
                                    items.forEach { c ->
                                        Row(
                                            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0x14FFFFFF)).padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Column(Modifier.weight(1f)) {
                                                Text(c.name, style = NovaType.Button, color = Nova.Text)
                                                Text(c.description, style = NovaType.Label.copy(fontSize = 12.sp), color = Nova.TextDim, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                            }
                                            Spacer(Modifier.width(10.dp))
                                            if (c.guid.replace("-", "").lowercase() in have) Badge(tr("Installed"), Nova.Green)
                                            else NovaButton(tr("Install"), Icons.Outlined.Download, compact = true) {
                                                scope.act(st, tr("{0} installed.", c.name), after = { restartNeeded = true; reload++ }) { full.install(c) }
                                            }
                                        }
                                    }
                                }
                        }
                    }
                    else -> {
                        val list = repos
                        if (list == null) Box(Modifier.size(56.dp)) { NovaLoader() }
                        else {
                            list.forEach { r ->
                                Row(
                                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0x14FFFFFF)).padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(r.name, style = NovaType.Button, color = Nova.Text)
                                        Text(r.url, style = NovaType.Label.copy(fontSize = 12.sp), color = Nova.TextDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    SmallIconButton(Icons.Outlined.DeleteOutline) {
                                        scope.act(st, tr("Removed {0}.", r.name), after = { reload++ }) { full.saveRepositories(list - r) }
                                    }
                                }
                            }
                            Label(tr("Add a repository"))
                            Panel {
                                NovaTextField(newRepoName, { newRepoName = it }, tr("Name"), placeholder = "Torvia")
                                Spacer(Modifier.height(8.dp))
                                NovaTextField(newRepoUrl, { newRepoUrl = it }, tr("Address (manifest.json)"), placeholder = "https://…/manifest.json", imeAction = ImeAction.Done)
                                Spacer(Modifier.height(10.dp))
                                NovaButton(tr("Add"), Icons.Outlined.Add, primary = true) {
                                    if (newRepoName.isBlank() || !newRepoUrl.startsWith("http")) { st.note = tr("Enter a name and an address starting with http.") to false; return@NovaButton }
                                    val r = org.phoenicx.nova.data.PluginRepo(newRepoName.trim(), newRepoUrl.trim(), true)
                                    scope.act(st, tr("Added {0}.", r.name), after = { newRepoName = ""; newRepoUrl = ""; reload++ }) { full.saveRepositories(list + r) }
                                }
                            }
                        }
                    }
                }
            }
        }
        removing?.let { p ->
            Ask(tr("Uninstall {0}?", p.name), tr("It's removed when the server restarts."), tr("Uninstall"),
                onConfirm = { removing = null; scope.act(st, tr("{0} will be removed at the next restart.", p.name), after = { restartNeeded = true; reload++ }) { full.uninstallPlugin(p) } },
                onDismiss = { removing = null })
        }
    }
}

// ---------------------------------------------------------------- Server settings

@Composable
private fun ServerSettingsSection() {
    Column(Modifier.fillMaxSize()) {
        SectionTop(tr("Server"), tr("Name, languages, sign-in and look of the server"))
        SectionBody {
            ConfigPanel("", tr("General"), "") { c ->
                TextRow(tr("Server name"), c.str("ServerName"), "Jellyfin") { c.set("ServerName", it) }
                TextRow(tr("Language for titles and stories"), c.str("PreferredMetadataLanguage"), "en") { c.set("PreferredMetadataLanguage", it.trim()) }
                TextRow(tr("Country (for ratings)"), c.str("MetadataCountryCode"), "IN") { c.set("MetadataCountryCode", it.trim().uppercase()) }
                ToggleRow(tr("Quick Connect"), tr("Sign in TVs and other devices with a 6-digit code"), c.bool("QuickConnectAvailable")) { c.set("QuickConnectAvailable", it) }
                // (Two settings since Jellyfin 10.11, one before)
                if (c.has("EnableGroupingIntoCollections")) ToggleRow(tr("Group movies into collections"), tr("Show box sets instead of each movie in the library"), c.bool("EnableGroupingIntoCollections")) { c.set("EnableGroupingIntoCollections", it) }
                if (c.has("EnableGroupingMoviesIntoCollections")) ToggleRow(tr("Group movies into collections"), tr("Show box sets instead of each movie in the library"), c.bool("EnableGroupingMoviesIntoCollections")) { c.set("EnableGroupingMoviesIntoCollections", it) }
                if (c.has("EnableGroupingShowsIntoCollections")) ToggleRow(tr("Group shows into collections"), tr("Show box sets instead of each show in the library"), c.bool("EnableGroupingShowsIntoCollections")) { c.set("EnableGroupingShowsIntoCollections", it) }
                ToggleRow(tr("Specials inside their seasons"), tr("Show special episodes where they aired"), c.bool("DisplaySpecialsWithinSeasons")) { c.set("DisplaySpecialsWithinSeasons", it) }
                ToggleRow(tr("Folder view"), tr("Let people browse plain folders as well"), c.bool("EnableFolderView")) { c.set("EnableFolderView", it) }
                NumberRow(tr("Wait before scanning a changed folder"), tr("Seconds after a file changes"), c.int("LibraryMonitorDelay", 60), 10, 0, 600, show = { "$it s" }) { c.set("LibraryMonitorDelay", it) }
                NumberRow(tr("Keep the activity log"), tr("Days"), c.int("ActivityLogRetentionDays", 30), 5, 0, 365, show = { if (it == 0) tr("Forever") else tr("{0} days", it) }) { c.set("ActivityLogRetentionDays", it) }
                NumberRow(tr("Keep log files"), tr("Days"), c.int("LogFileRetentionDays", 3), 1, 1, 60, show = { tr("{0} days", it) }) { c.set("LogFileRetentionDays", it) }
            }
            ConfigPanel("branding", tr("Sign-in page and look"), tr("What people see on the Jellyfin web page")) { c ->
                ToggleRow(tr("Splash screen"), tr("Show the splash picture while the web page loads"), c.bool("SplashscreenEnabled")) { c.set("SplashscreenEnabled", it) }
                LongTextRow(tr("Message on the sign-in page"), c.str("LoginDisclaimer"), mono = false) { c.set("LoginDisclaimer", it) }
                LongTextRow(tr("Custom CSS (web theme)"), c.str("CustomCss"), mono = true) { c.set("CustomCss", it) }
            }
        }
    }
}

// ---------------------------------------------------------------- Networking

/** A port number, typed (one step at a time would take thousands of presses) */
@Composable
private fun PortRow(title: String, value: Int, onChange: (Int) -> Unit) {
    var text by remember { mutableStateOf(value.toString()) }
    fun port(t: String) = t.toIntOrNull()?.takeIf { it in 1..65535 }
    LaunchedEffect(value) { if (port(text) != null && port(text) != value) text = value.toString() }
    TextRow(title, text) { t -> text = t.filter { it.isDigit() }.take(5); port(text)?.let(onChange) }
}

@Composable
private fun NetworkSection() {
    Column(Modifier.fillMaxSize()) {
        SectionTop(tr("Networking"), tr("Ports, addresses and remote access"))
        SectionBody {
            ConfigPanel("network", tr("Network"), tr("Changes take effect after a restart."),
                note = tr("Careful: wrong values here can make the server unreachable.")) { c ->
                ToggleRow(tr("Remote access"), tr("Allow connections from outside your home network"), c.bool("EnableRemoteAccess")) { c.set("EnableRemoteAccess", it) }
                TextRow(tr("Base URL"), c.str("BaseUrl"), tr("(none)")) { c.set("BaseUrl", it.trim()) }
                PortRow(tr("HTTP port (local)"), c.int("InternalHttpPort", 8096)) { c.set("InternalHttpPort", it) }
                PortRow(tr("HTTP port (public)"), c.int("PublicHttpPort", 8096)) { c.set("PublicHttpPort", it) }
                ToggleRow("HTTPS", tr("Needs a certificate set on the server"), c.bool("EnableHttps")) { c.set("EnableHttps", it) }
                ToggleRow(tr("Require HTTPS"), tr("Refuse plain HTTP from outside"), c.bool("RequireHttps")) { c.set("RequireHttps", it) }
                PortRow(tr("HTTPS port (local)"), c.int("InternalHttpsPort", 8920)) { c.set("InternalHttpsPort", it) }
                PortRow(tr("HTTPS port (public)"), c.int("PublicHttpsPort", 8920)) { c.set("PublicHttpsPort", it) }
                ToggleRow("IPv6", "", c.bool("EnableIPv6")) { c.set("EnableIPv6", it) }
                TextRow(tr("Local networks (comma separated)"), c.list("LocalNetworkSubnets"), "192.168.1.0/24") { c.setList("LocalNetworkSubnets", it) }
                TextRow(tr("Known proxies (comma separated)"), c.list("KnownProxies"), "127.0.0.1") { c.setList("KnownProxies", it) }
            }
        }
    }
}

// ---------------------------------------------------------------- API keys

@Composable
private fun ApiKeysSection() {
    val scope = rememberCoroutineScope()
    val st = rememberStatus()
    var keys by remember { mutableStateOf<List<org.phoenicx.nova.data.ApiKey>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var adding by remember { mutableStateOf(false) }
    var revoking by remember { mutableStateOf<org.phoenicx.nova.data.ApiKey?>(null) }
    LaunchedEffect(reload) { runCatching { full.apiKeys() }.onSuccess { keys = it; error = null }.onFailure { error = it.message } }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            SectionTop(tr("API keys"), tr("Keys for other programs (bots, Sonarr, Radarr…) to use the server")) {
                NovaButton(tr("New key"), Icons.Outlined.Add, primary = true) { adding = true }
            }
            SectionBody {
                StatusLine(st)
                val list = keys
                when {
                    list == null && error != null -> Note(error, false)
                    list == null -> Box(Modifier.size(56.dp)) { NovaLoader() }
                    list.isEmpty() -> Note(tr("No API keys yet."), true)
                    else -> list.forEach { k ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0x14FFFFFF)).padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Outlined.Key, null, tint = Nova.Cyan, modifier = Modifier.size(22.dp))
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(k.app.ifBlank { tr("Key") }, style = NovaType.Button, color = Nova.Text)
                                Text(k.token.take(6) + "••••••••" + k.token.takeLast(4) + "  ·  " + AdminApi.exact(k.created),
                                    style = NovaType.Label.copy(fontSize = 12.sp), color = Nova.TextDim)
                            }
                            NovaButton(tr("Copy"), Icons.Outlined.ContentCopy, compact = true) {
                                copyText(k.token); toast(tr("Key copied"))
                            }
                            SmallIconButton(Icons.Outlined.DeleteOutline) { revoking = k }
                        }
                    }
                }
            }
        }
        if (adding) RenameDialog("", onDismiss = { adding = false }, title = tr("New API key"),
            hint = tr("Name the program that will use it (for example: Telegram bot).")) { name ->
            adding = false
            if (name.isNotBlank()) scope.act(st, tr("Key made for {0}. Copy it from the list.", name), after = { reload++ }) { full.createApiKey(name) }
        }
        revoking?.let { k ->
            Ask(tr("Revoke the key for {0}?", k.app), tr("Programs using this key stop working."), tr("Revoke"),
                onConfirm = { revoking = null; scope.act(st, tr("Key revoked."), after = { reload++ }) { full.revokeApiKey(k.token) } },
                onDismiss = { revoking = null })
        }
    }
}

// ---------------------------------------------------------------- Logs

@Composable
private fun LogsSection() {
    var logs by remember { mutableStateOf<List<org.phoenicx.nova.data.LogFile>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var open by remember { mutableStateOf<String?>(null) }
    var last by remember { mutableStateOf<String?>(null) }
    var text by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { runCatching { full.logs() }.onSuccess { logs = it }.onFailure { error = it.message } }
    LaunchedEffect(open) {
        val n = open ?: return@LaunchedEffect
        text = null
        text = runCatching { full.logTail(n) }.getOrElse { tr("Couldn't read it: {0}", it.message) }
    }
    val o = open
    if (o != null) {
        BackHandler { open = null }
        Column(Modifier.fillMaxSize()) {
            SectionTop(o, tr("The newest lines are at the bottom")) {
                NovaButton(tr("Copy"), Icons.Outlined.ContentCopy) { text?.let { copyText(it); toast(tr("Log copied")) } }
                NovaButton(tr("Back to logs"), Icons.AutoMirrored.Outlined.ArrowBack) { open = null }
            }
            val t = text
            if (t == null) Box(Modifier.size(56.dp)) { NovaLoader() }
            else {
                // One item per line keeps long logs smooth
                val lines = remember(t) { t.trimEnd().lines() }
                val state = rememberLazyListState()
                val req = remember { FocusRequester() }
                val scope = rememberCoroutineScope()
                LaunchedEffect(t) { state.scrollToItem(lines.lastIndex.coerceAtLeast(0)); if (isTv) runCatching { req.requestFocus() } }
                // (Lines can be marked with the mouse and copied)
                androidx.compose.foundation.text.selection.SelectionContainer {
                LazyColumn(
                    state = state,
                    contentPadding = PaddingValues(14.dp),
                    modifier = Modifier.padding(start = startPad, end = Lay.side, bottom = if (Lay.phone) Lay.listBottom(20.dp) - 14.dp else 20.dp).fillMaxSize()
                        .clip(RoundedCornerShape(14.dp)).background(Color(0x33000000))
                        // TV: ▲ ▼ scroll the log; at the top ▲ goes back to the buttons
                        .then(if (isTv) Modifier.focusRequester(req).onPreviewKeyEvent { e ->
                            val by = when (e.key) { Key.DirectionUp -> -320f; Key.DirectionDown -> 320f; else -> return@onPreviewKeyEvent false }
                            val can = if (by < 0) state.canScrollBackward else state.canScrollForward
                            if (can && e.type == KeyEventType.KeyDown) scope.launch { state.animateScrollBy(by) }
                            can
                        }.focusable() else Modifier),
                ) {
                    items(lines.size) { n ->
                        Text(lines[n], style = NovaType.Label.copy(fontFamily = FontFamily.Monospace, fontSize = 11.sp, lineHeight = 15.sp), color = Nova.Text)
                    }
                }
                }
            }
        }
        return
    }
    Column(Modifier.fillMaxSize()) {
        SectionTop(tr("Logs"), tr("The server's log files, newest first"))
        SectionBody {
            val list = logs
            when {
                list == null && error != null -> Note(error, false)
                list == null -> Box(Modifier.size(56.dp)) { NovaLoader() }
                else -> list.forEach { l ->
                    FocusSurface(onClick = { open = l.name; last = l.name }, focusRequester = startFocus(l.name == last), modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), focusedScale = 1.01f, glow = false) { f ->
                        Row(Modifier.fillMaxWidth().background(if (f) Color(0x26FFFFFF) else Color(0x14FFFFFF)).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Description, null, tint = Nova.TextDim, modifier = Modifier.size(22.dp))
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(l.name, style = NovaType.Button, color = Nova.Text)
                                Text(org.phoenicx.nova.download.formatSize(l.size) + "  ·  " + AdminApi.exact(l.modified), style = NovaType.Label.copy(fontSize = 12.sp), color = Nova.TextDim)
                            }
                            Icon(Icons.Outlined.ChevronRight, null, tint = Nova.TextDim)
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Backups

@Composable
private fun BackupsSection() {
    val scope = rememberCoroutineScope()
    val st = rememberStatus()
    var list by remember { mutableStateOf<List<Pair<String, String>>?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(reload) { list = full.backups() ?: emptyList() }
    Column(Modifier.fillMaxSize()) {
        SectionTop(tr("Backups"), tr("A copy of the server's database and settings")) {
            NovaButton(tr("Make a backup"), Icons.Outlined.Backup, primary = true) {
                scope.act(st, tr("Backup made."), after = { reload++ }) { full.createBackup() }
            }
        }
        SectionBody {
            StatusLine(st)
            val l = list
            when {
                l == null -> Box(Modifier.size(56.dp)) { NovaLoader() }
                l.isEmpty() -> Note(tr("No backups yet."), true)
                else -> l.forEach { (path, date) ->
                    InfoPanel { Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Backup, null, tint = Nova.Cyan, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(AdminApi.exact(date).ifBlank { date }, style = NovaType.Button, color = Nova.Text)
                            Text(path, style = NovaType.Label.copy(fontSize = 12.sp), color = Nova.TextDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    } }
                }
            }
            Note(tr("To restore a backup, use the Jellyfin web dashboard on the server (the server restarts while restoring)."), true)
        }
    }
}
