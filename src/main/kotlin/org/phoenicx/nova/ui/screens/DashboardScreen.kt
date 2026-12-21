package org.phoenicx.nova.ui.screens

import org.phoenicx.nova.platform.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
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
import org.phoenicx.nova.data.NowPlaying
import org.phoenicx.nova.data.ServerUser
import org.phoenicx.nova.data.TorviaAdminInfo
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
private object DashMemory { var tab = 0 }

/**
 * Settings → Dashboard (server admins only): who's watching, activity, devices,
 * library scan, restart / shut down, and Torvia when the server has it.
 */
@Composable
fun DashboardScreen(nav: Navigator) {
    var tab by rememberSaveable { mutableIntStateOf(DashMemory.tab) }
    LaunchedEffect(tab) { DashMemory.tab = tab }
    // Torvia tab only when the server has the plugin
    var torvia by remember { mutableStateOf<TorviaAdminInfo?>(null) }
    var torviaChecked by remember { mutableStateOf(false) }
    var torviaReload by remember { mutableIntStateOf(0) }
    LaunchedEffect(torviaReload) {
        torvia = runCatching { admin.torvia() }.getOrNull()
        torviaChecked = true
    }
    val shown = if (tab == 4 && torviaChecked && torvia == null) 0 else tab

    Column(Modifier.fillMaxSize()) {
        TopNav(nav, Screen.Dashboard)
        PageHeader("Dashboard", "Server admin") {
            SortChip("Now playing", shown == 0) { tab = 0 }
            SortChip("Activity", shown == 1) { tab = 1 }
            SortChip("Devices", shown == 2) { tab = 2 }
            SortChip("Server", shown == 3) { tab = 3 }
            if (torvia != null) SortChip("Torvia", shown == 4) { tab = 4 }
        }
        Spacer(Modifier.height(8.dp))
        when (shown) {
            1 -> ActivityTab()
            2 -> DevicesTab()
            3 -> ServerTab()
            4 -> torvia?.let { TorviaTab(it) { torviaReload++ } }
            else -> NowPlayingTab()
        }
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

private fun listPadding() = PaddingValues(start = Lay.side, end = Lay.side, top = 6.dp, bottom = Lay.listBottom(80.dp))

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
        error != null -> CenterMessage("Couldn't load", error)
        l == null -> NovaLoader()
        l.isEmpty() -> CenterMessage("Nobody is watching right now", "When someone plays something, it shows here with its progress.")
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
                Text(p.deviceName.ifBlank { "Unknown device" }, style = NovaType.Section, color = Nova.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
            Text(listOf(if (p.paused) "Paused" else "Playing", p.method).filter { it.isNotBlank() }.joinToString(" · "),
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
        error != null -> CenterMessage("Couldn't load", error)
        l == null -> NovaLoader()
        l.isEmpty() -> CenterMessage("No activity yet")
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
                            Text(a.name, style = NovaType.Body, color = Nova.Text, maxLines = 3, overflow = TextOverflow.Ellipsis)
                            if (a.overview.isNotBlank()) Text(a.overview, style = NovaType.Label, color = Nova.TextDim, maxLines = 2, overflow = TextOverflow.Ellipsis)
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
            error != null && l == null -> CenterMessage("Couldn't load", error)
            l == null -> NovaLoader()
            else -> LazyColumn(contentPadding = listPadding(), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxSize()) {
                item { Note(notice?.first, notice?.second ?: true) }
                items(l, key = { it.id }) { d ->
                    DeviceRow(d, mine = d.id == myId, onRename = { renaming = d }, onRemove = { removing = d })
                }
            }
        }

        removing?.let { d ->
            ConfirmDialog(
                title = "Remove ${d.customName.ifBlank { d.name }}?",
                body = "This signs ${d.userName.ifBlank { "the user" }} out on that device. They can sign in again later.",
                confirmText = "Remove",
                onConfirm = {
                    removing = null
                    scope.launch {
                        notice = runCatching { admin.deleteDevice(d.id) }
                            .fold({ "Removed ${d.customName.ifBlank { d.name }}." to true }, { (it.message ?: "Couldn't remove it.") to false })
                        reload++
                    }
                },
                onDismiss = { removing = null },
            )
        }
        renaming?.let { d ->
            RenameDialog(d.customName.ifBlank { d.name }, onDismiss = { renaming = null }) { name ->
                renaming = null
                scope.launch {
                    notice = runCatching { admin.renameDevice(d.id, name) }
                        .fold({ "Renamed to ${name.ifBlank { d.name }}." to true }, { (it.message ?: "Couldn't rename it.") to false })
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
                    Text("THIS DEVICE", style = NovaType.Caption.copy(fontSize = 10.sp), color = Nova.Cyan)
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
private fun RenameDialog(current: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by remember { mutableStateOf(current) }
    val req = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(100); runCatching { req.requestFocus() } }
    BackHandler { onDismiss() }
    DialogFrame(onDismiss) {
        Text("Rename device", style = NovaType.Title, color = Nova.Text)
        Spacer(Modifier.height(6.dp))
        Text("The name shown on the server's dashboard. Leave it empty to use the device's own name.", style = NovaType.Label, color = Nova.TextDim)
        Spacer(Modifier.height(14.dp))
        NovaTextField(name, { name = it.take(60) }, "Name", focusRequester = req, imeAction = ImeAction.Done, onDone = { onSave(name) })
        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            NovaButton("Save", Icons.Outlined.Edit, primary = true) { onSave(name) }
            NovaButton("Cancel", onClick = onDismiss)
        }
    }
}

// ---------- Server ----------

@Composable
private fun ServerTab() {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var confirm by remember { mutableStateOf<String?>(null) }   // "restart" or "shutdown"

    fun run(okText: String, block: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            notice = runCatching { block() }.fold({ okText to true }, { (it.message ?: "It didn't work.") to false })
            busy = false
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.padding(horizontal = Lay.side).widthIn(max = 760.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Label("Libraries")
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.VideoLibrary, null, tint = Nova.Cyan, modifier = Modifier.size(26.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Scan all libraries", style = NovaType.Section, color = Nova.Text)
                        Text("Finds new, changed and removed files in every library", style = NovaType.Label, color = Nova.TextDim)
                    }
                }
                Spacer(Modifier.height(12.dp))
                NovaButton("Scan now", Icons.Outlined.Refresh, primary = true) {
                    run("Scanning started. New titles show up in a few minutes.") { admin.scanAllLibraries() }
                }
            }

            Label("Power")
            Panel {
                Text("Restart or shut down the server", style = NovaType.Section, color = Nova.Text)
                Text("Everyone watching right now is stopped. After shutting down, the server has to be started again on the machine it runs on.",
                    style = NovaType.Label, color = Nova.TextDim)
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    NovaButton("Restart", Icons.Outlined.RestartAlt) { confirm = "restart" }
                    NovaButton("Shut down", Icons.Outlined.PowerSettingsNew) { confirm = "shutdown" }
                }
            }
            if (busy) Box(Modifier.size(56.dp)) { NovaLoader() }
            Note(notice?.first, notice?.second ?: true)
            Spacer(Modifier.height(Lay.listBottom(60.dp)))
        }

        when (confirm) {
            "restart" -> ConfirmDialog(
                "Restart the server?", "Playback stops for everyone for about a minute while the server restarts.", "Restart",
                onConfirm = { confirm = null; run("The server is restarting. It's back in about a minute.") { admin.restart() } },
                onDismiss = { confirm = null }, icon = Icons.Outlined.RestartAlt,
            )
            "shutdown" -> ConfirmDialog(
                "Shut down the server?", "Nobody can watch until the server is started again on the machine it runs on.", "Shut down",
                onConfirm = { confirm = null; run("The server is shutting down.") { admin.shutdown() } },
                onDismiss = { confirm = null }, icon = Icons.Outlined.PowerSettingsNew,
            )
        }
    }
}

// ---------- Torvia ----------

@Composable
private fun TorviaTab(t: TorviaAdminInfo, reload: () -> Unit) {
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
            notice = r.fold({ okText to true }, { (it.message ?: "It didn't work.") to false })
            if (r.isSuccess) after()
            busy = false
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.padding(horizontal = Lay.side).widthIn(max = 760.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Label("Torvia")
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Sync, null, tint = Nova.Cyan, modifier = Modifier.size(26.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Sync with TorBox", style = NovaType.Section, color = Nova.Text)
                        Text(t.lastSync?.let { "Last sync: $it" } ?: "Brings in what's new in your TorBox", style = NovaType.Label, color = Nova.TextDim)
                    }
                }
                Spacer(Modifier.height(12.dp))
                NovaButton("Sync now", Icons.Outlined.Sync, primary = true) {
                    run("Sync started. It runs on the server; new titles show up when it's done.") { admin.syncTorvia() }
                }
            }

            if (busy) Box(Modifier.size(56.dp)) { NovaLoader() }
            Note(notice?.first, notice?.second ?: true)

            if (t.pushEnabled) {
                Label("Send a message")
                MessageComposer(t)
            }
            Label("Version")
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.SystemUpdate, null, tint = Nova.Cyan, modifier = Modifier.size(26.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Version ${t.installedVersion ?: "?"}", style = NovaType.Section, color = Nova.Text)
                        Text(
                            when {
                                needsRestart -> "Update installed. Restart the server to finish."
                                newer -> "Version ${t.latestVersion} is available"
                                t.latestVersion != null -> "Up to date"
                                else -> "Couldn't check for updates (is the Torvia repository added in Plugins → Repositories?)"
                            },
                            style = NovaType.Label, color = if (newer || needsRestart) Nova.Gold else Nova.TextDim,
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    when {
                        needsRestart -> NovaButton("Restart server", Icons.Outlined.RestartAlt, primary = true) { confirmRestart = true }
                        newer -> NovaButton("Update to ${t.latestVersion}", Icons.Outlined.SystemUpdate, primary = true) {
                            run("Torvia ${t.latestVersion} is installed. Restart the server to finish.", after = { needsRestart = true }) {
                                admin.updateTorvia(t.latestVersion!!, t.updateFrom, t.packageName)
                            }
                        }
                        else -> NovaButton("Check again", Icons.Outlined.Refresh) { notice = null; reload() }
                    }
                }
            }

            Spacer(Modifier.height(Lay.listBottom(60.dp)))
        }

        if (confirmRestart) ConfirmDialog(
            "Restart the server?", "Playback stops for everyone for about a minute while the server restarts.", "Restart",
            onConfirm = {
                confirmRestart = false
                run("The server is restarting. It's back in about a minute.", after = { needsRestart = false }) { admin.restart() }
            },
            onDismiss = { confirmRestart = false }, icon = Icons.Outlined.RestartAlt,
        )
    }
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
            if (t.pushReady) "Phones get a notification (${t.pushDevices} registered). TVs show it the next time PHOENIXA is open."
            else "Phone notifications aren't set up in Torvia yet, so only TVs will show it.",
            style = NovaType.Label, color = Nova.TextDim,
        )
        Spacer(Modifier.height(12.dp))
        NovaTextField(title, { title = it.take(80) }, "Title", placeholder = "PHOENIXA")
        Spacer(Modifier.height(10.dp))
        NovaTextField(message, { message = it.take(500) }, "Message", placeholder = "Write your message", imeAction = ImeAction.Done)
        Spacer(Modifier.height(12.dp))
        Text("SEND TO", style = NovaType.Caption, color = Nova.TextFaint)
        Spacer(Modifier.height(6.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SortChip("Everyone", to.isEmpty()) { to = emptySet() }
            // Pick as many people as you like; press a name again to take it off
            users.forEach { u -> SortChip((if (u.id in to) "✓ " else "") + u.name, u.id in to) { to = if (u.id in to) to - u.id else to + u.id } }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            if (to.isEmpty()) "Goes to everyone" else "Goes to " + users.filter { it.id in to }.joinToString(", ") { it.name },
            style = NovaType.Label, color = Nova.TextDim,
        )
        Spacer(Modifier.height(14.dp))
        if (sending) Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp)) { NovaLoader() }
            Spacer(Modifier.width(10.dp))
            Text("Sending…", style = NovaType.Label, color = Nova.TextDim)
        } else NovaButton("Send", Icons.AutoMirrored.Outlined.Send, primary = true) {
            if (sending) return@NovaButton
            if (message.isBlank()) { result = "Write a message first." to false; return@NovaButton }
            sending = true; result = null
            scope.launch {
                result = runCatching { admin.sendMessage(title, message, to.toList()) }
                    .fold({ it to true }, { (it.message ?: "Couldn't send it.") to false })
                if (result?.second == true) { title = ""; message = "" }
                sending = false
            }
        }
        result?.let { Spacer(Modifier.height(8.dp)); Text(it.first, style = NovaType.Body, color = if (it.second) Nova.Cyan else Nova.Rose) }
    }
}
