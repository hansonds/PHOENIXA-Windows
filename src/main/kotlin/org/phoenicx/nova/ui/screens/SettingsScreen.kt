package org.phoenicx.nova.ui.screens

import kotlinx.coroutines.launch
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.automirrored.outlined.Login
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.DownloadForOffline
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.draw.clip
import org.phoenicx.nova.NovaApp
import org.phoenicx.nova.ui.Navigator
import org.phoenicx.nova.ui.Screen
import org.phoenicx.nova.ui.components.FocusSurface
import org.phoenicx.nova.ui.components.NovaButton
import org.phoenicx.nova.ui.components.TopNav
import org.phoenicx.nova.ui.theme.Lay
import org.phoenicx.nova.ui.theme.Nova
import org.phoenicx.nova.ui.theme.NovaType
import org.phoenicx.nova.ui.theme.UiScale

@Composable
fun SettingsScreen(nav: Navigator, onSignOut: () -> Unit) {
    val prefs = NovaApp.instance.prefs
    val bitrates = listOf(0, 120, 60, 40, 20, 10, 4)
    var bitrateIdx by remember { mutableIntStateOf(bitrates.indexOf(prefs.maxBitrateMbps).coerceAtLeast(0)) }
    var autoNext by remember { mutableStateOf(prefs.autoPlayNext) }
    var heroRotate by remember { mutableStateOf(prefs.heroAutoRotate) }
    var directOnly by remember { mutableStateOf(prefs.directPlayOnly) }
    var showThemes by remember { mutableStateOf(false) }
    var pickSecond by remember { mutableStateOf(false) }
    val secondRowRequester = remember { androidx.compose.ui.focus.FocusRequester() }
    var refocusSecond by remember { mutableIntStateOf(0) }
    androidx.compose.runtime.LaunchedEffect(refocusSecond) {
        if (refocusSecond > 0) { kotlinx.coroutines.delay(80); runCatching { secondRowRequester.requestFocus() } }
    }
    var pickSaver by remember { mutableStateOf(false) }
    val saverRowRequester = remember { androidx.compose.ui.focus.FocusRequester() }
    var refocusSaver by remember { mutableIntStateOf(0) }
    androidx.compose.runtime.LaunchedEffect(refocusSaver) {
        if (refocusSaver > 0) { kotlinx.coroutines.delay(80); runCatching { saverRowRequester.requestFocus() } }
    }
    // Phones: a finger brushing a row while scrolling must not change how videos play, so ask first
    var pickQuality by remember { mutableStateOf(false) }
    var asking by remember { mutableStateOf<Ask?>(null) }
    val themeRowRequester = remember { androidx.compose.ui.focus.FocusRequester() }
    var refocusTheme by remember { mutableIntStateOf(0) }
    androidx.compose.runtime.LaunchedEffect(refocusTheme) {
        if (refocusTheme > 0) { kotlinx.coroutines.delay(80); runCatching { themeRowRequester.requestFocus() } }
    }
    val app = NovaApp.instance
    // The last crash, only if it happened in this version (a crash from before an update is already fixed)
    var crash by remember {
        mutableStateOf(runCatching {
            val f = app.crashFile()
            when {
                !f.exists() -> null
                !f.readText().contains("v${org.phoenicx.nova.BuildInfo.VERSION} ") -> { f.delete(); null }
                else -> f.readText()
            }
        }.getOrNull())
    }
    val version = org.phoenicx.nova.BuildInfo.VERSION
    val build = org.phoenicx.nova.BuildInfo.BUILD

    var quickConnect by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize()) {
        TopNav(nav, Screen.Settings)
        Column(
            Modifier.padding(horizontal = Lay.side).widthIn(max = 760.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Settings", style = NovaType.Title, color = Nova.Text)

            // Who's signed in, with a quick way to switch
            ProfileCard(prefs.userName ?: "—", prefs.server) { nav.push(Screen.Profiles) }

            // Server admins: who's watching, devices, library scan, restart, Torvia
            var isAdmin by remember { mutableStateOf(prefs.lastAdmin) }
            androidx.compose.runtime.LaunchedEffect(prefs.userId) {
                org.phoenicx.nova.data.AdminApi(app.api).isAdmin()?.let { isAdmin = it; prefs.lastAdmin = it; nav.isAdmin.value = it }
            }
            if (isAdmin) {
                SettingRow("Dashboard", "Everything on your server: who's watching, users, libraries, playback, plugins, tasks, logs and Torvia", "Open") {
                    nav.push(Screen.Dashboard)
                }
            }

            // Admins on phones / tablets: sign in a TV (or another device) by typing the code it shows
            if (isAdmin && !app.isTv) {
                SettingRow("Quick Connect", "Sign in another device: type the code it shows on its sign-in screen", "Enter code") {
                    quickConnect = true
                }
            }

            // Phones and tablets: what's downloaded for offline viewing (shown up top, it's used a lot)
            if (!app.isTv) {
                @Suppress("UNUSED_VARIABLE") val dlAll by org.phoenicx.nova.download.Downloads.all
                val mine = org.phoenicx.nova.download.Downloads.mine()
                DownloadsCard(
                    if (mine.isEmpty()) "Movies and episodes you download to watch without internet"
                    else "${mine.count { it.done && !org.phoenicx.nova.download.Downloads.removedByAndroid(it) }} ready to watch offline" +
                        (mine.count { !it.done }.takeIf { it > 0 }?.let { " · $it downloading" } ?: ""),
                    org.phoenicx.nova.download.formatSize(org.phoenicx.nova.download.Downloads.usedBytes()),
                ) { nav.push(Screen.Downloads) }
            }

            SectionLabel("Playback")
            SettingRow(
                "Direct play only",
                "Always play the original file. Turn off to let the server transcode if a file won't play",
                if (directOnly) "On" else "Off",
            ) {
                val change = { directOnly = !directOnly; prefs.directPlayOnly = directOnly }
                if (app.isTv) change() else asking = Ask(
                    if (directOnly) "Turn off Direct play only?" else "Turn on Direct play only?",
                    if (directOnly) "The server may then convert a video that won't play as it is." else "Videos will always play as the original file, never converted by the server.",
                    if (directOnly) "Turn off" else "Turn on", change,
                )
            }
            SettingRow(
                "Streaming quality",
                "Lower this if playback buffers on a slow connection",
                if (bitrates[bitrateIdx] == 0) "Maximum" else "${bitrates[bitrateIdx]} Mbps",
            ) {
                if (app.isTv) {
                    bitrateIdx = (bitrateIdx + 1) % bitrates.size
                    prefs.maxBitrateMbps = bitrates[bitrateIdx]
                } else pickQuality = true
            }
            var sharper by remember { mutableStateOf(prefs.sharperPicture) }
            SettingRow(
                "Sharper picture",
                "HD films on a bigger screen, with the graphics card's AI upscaling (RTX, newer AMD and Intel). Uses more power. 4K and HDR films stay as they are",
                if (sharper) "On" else "Off",
            ) { sharper = !sharper; prefs.sharperPicture = sharper }
            val secondLang = remember(refocusSecond) { prefs.secondSubLang }
            SettingRow(
                "Second subtitle",
                "Show a second language with every video that has it. You can also choose one while watching, under Subtitles",
                org.phoenicx.nova.data.Lang.name(secondLang) ?: "Off",
                requester = secondRowRequester,
            ) { pickSecond = true }
            SettingRow("Auto-play next episode", "Start the next episode when one ends", if (autoNext) "On" else "Off") {
                val change = { autoNext = !autoNext; prefs.autoPlayNext = autoNext }
                if (app.isTv) change() else asking = Ask(
                    if (autoNext) "Turn off Auto-play next episode?" else "Turn on Auto-play next episode?",
                    if (autoNext) "The next episode won't start on its own." else "The next episode will start when one ends.",
                    if (autoNext) "Turn off" else "Turn on", change,
                )
            }
            run {
                val seconds = remember(refocusSaver) { prefs.saverSeconds }
                SettingRow(
                    "Screensaver picture time",
                    "How long each picture stays. The screensaver starts when a video has been paused for a minute",
                    "$seconds seconds", requester = saverRowRequester,
                ) { pickSaver = true }
            }

            SectionLabel("Appearance")
            SettingRow(
                "Theme",
                "Change the colours of the whole app",
                org.phoenicx.nova.ui.theme.NovaThemes.current.name.substringBefore(" (default)"),
                requester = themeRowRequester,
            ) { showThemes = true }
            SettingRow(
                "Card size",
                "Make posters and thumbnails smaller or bigger",
                UiScale.labels[UiScale.cardSizeIndex],
            ) { UiScale.set((UiScale.cardSizeIndex + 1) % 3) }
            SettingRow(
                "Interface size",
                "Make everything on screen smaller or bigger (text, buttons and pictures)",
                UiScale.interfaceLabels[UiScale.interfaceIndex],
            ) { UiScale.setInterface((UiScale.interfaceIndex + 1) % 3) }
            SettingRow("Rotate featured carousel", "Cycle the home banner automatically", if (heroRotate) "On" else "Off") {
                heroRotate = !heroRotate; prefs.heroAutoRotate = heroRotate
            }

            // Windows: messages from the server owner (Torvia) appear at the top of PHOENIXA, like on a TV,
            // and also as a Windows notification
            run {
                var notify by remember { mutableStateOf(prefs.notifyNewTitles) }
                var testMsg by remember { mutableStateOf<String?>(null) }
                SectionLabel("Notifications")
                SettingRow(
                    "Messages from the server",
                    if (notify) "On: messages from your server owner show at the top of PHOENIXA (even during a film) and as a Windows notification"
                    else "Messages show at the top of PHOENIXA only. Turn on to also get a Windows notification",
                    if (notify) "On" else "Off",
                ) {
                    notify = !notify
                    prefs.notifyNewTitles = notify
                    testMsg = null
                }
                if (notify) {
                    SettingRow("Send a test notification", testMsg ?: "Check that Windows shows PHOENIXA's notifications", "Send") {
                        testMsg = if (org.phoenicx.nova.platform.Notifier.show("PHOENIXA", "Notifications work. Messages from your server will look like this."))
                            "Sent. It should appear at the bottom right of your screen."
                        else "Windows didn't allow it. Check Settings → System → Notifications."
                    }
                }
            }

            // Server admins only: the Torvia server plugin. Without it: what it adds, and where to get it.
            // With it: a small "installed" line.
            if (isAdmin) {
                var torviaVer by remember { mutableStateOf<String?>(null) }
                androidx.compose.runtime.LaunchedEffect(Unit) { torviaVer = org.phoenicx.nova.data.AdminApi(app.api).torviaVersion() }
                torviaVer?.let { v ->
                    SectionLabel("Server plugin")
                    TorviaCard(installed = v.ifEmpty { null }) { org.phoenicx.nova.platform.Os.openUrl(TORVIA_URL) }
                }
            }

            // About: always reachable with the remote (TV) and visible on phones
            SectionLabel("About")
            SettingRow(
                "PHOENIXA for Windows version",
                "Made with ❤️ by Hanson\n🌐 phoenicx.org",
                version.ifEmpty { "?" } + " ($build)",
                subCentered = true,
            ) { org.phoenicx.nova.platform.Os.openUrl("https://phoenicx.org") }

            SectionLabel("Account")
            NovaButton("Sign out", Icons.AutoMirrored.Outlined.Logout) { onSignOut() }

            // Only server admins see the crash report (to send it to the developer)
            if (isAdmin) crash?.let { report ->
                Spacer(Modifier.height(10.dp))
                Text("LAST CRASH REPORT", style = NovaType.Caption, color = Nova.Rose)
                Text(report.lines().take(14).joinToString("\n"), style = NovaType.Label, color = Nova.TextDim)
                NovaButton("Clear crash report") { runCatching { app.crashFile().delete() }; crash = null }
            }
            Spacer(Modifier.height(org.phoenicx.nova.ui.theme.Lay.listBottom(40.dp)))
        }
    }
    if (showThemes) {
        val themes = org.phoenicx.nova.ui.theme.NovaThemes
        org.phoenicx.nova.ui.components.OptionSheet(
            title = "Theme",
            options = themes.all.mapIndexed { i, t ->
                org.phoenicx.nova.ui.components.SheetOption(t.name, if (i == 1) "Default" else if (i == 0) "Original cyan & violet look" else "", i == themes.index)
            },
            onSelect = { i -> themes.set(i); showThemes = false; refocusTheme++ },
            onDismiss = { showThemes = false; refocusTheme++ },
        )
    }
    if (pickSecond) {
        val langs = org.phoenicx.nova.data.RemoteSubs.languages
        val now = prefs.secondSubLang
        org.phoenicx.nova.ui.components.OptionSheet(
            title = "Second subtitle",
            options = listOf(org.phoenicx.nova.ui.components.SheetOption("Off", "Only when you choose one while watching", now == null)) +
                langs.map { org.phoenicx.nova.ui.components.SheetOption(it.second, "", it.first == now) },
            onSelect = { i -> prefs.secondSubLang = if (i == 0) null else langs[i - 1].first; pickSecond = false; refocusSecond++ },
            onDismiss = { pickSecond = false; refocusSecond++ },
        )
    }
    if (pickSaver) {
        val times = prefs.saverTimes
        val now = prefs.saverSeconds
        org.phoenicx.nova.ui.components.OptionSheet(
            title = "Screensaver picture time",
            options = times.map { org.phoenicx.nova.ui.components.SheetOption("$it seconds", if (it == 5) "Default" else "", it == now) },
            onSelect = { i -> prefs.saverSeconds = times[i]; pickSaver = false; refocusSaver++ },
            onDismiss = { pickSaver = false; refocusSaver++ },
        )
    }
    if (pickQuality) {
        fun name(i: Int) = if (bitrates[i] == 0) "Maximum" else "${bitrates[i]} Mbps"
        org.phoenicx.nova.ui.components.OptionSheet(
            title = "Streaming quality",
            options = bitrates.indices.map { org.phoenicx.nova.ui.components.SheetOption(name(it), if (it == 0) "Default" else "", it == bitrateIdx) },
            onSelect = { i ->
                pickQuality = false
                if (i != bitrateIdx) asking = Ask("Change streaming quality?", "From ${name(bitrateIdx)} to ${name(i)}.", "Change") {
                    bitrateIdx = i; prefs.maxBitrateMbps = bitrates[i]
                }
            },
            onDismiss = { pickQuality = false },
        )
    }
    asking?.let { a ->
        ConfirmDialog(a.title, a.body, a.yes, onConfirm = { a.change(); asking = null }, onDismiss = { asking = null }, icon = Icons.Outlined.CheckCircle)
    }
    // Drawn over the whole page (not inside the scrolling list, where its user list couldn't be measured)
    if (quickConnect) QuickConnectDialog(onDismiss = { quickConnect = false })
    }
}

/** A change waiting for your OK */
private class Ask(val title: String, val body: String, val yes: String, val change: () -> Unit)

@Composable
private fun SectionLabel(text: String) {
    Text(
        text.uppercase(), style = NovaType.Caption, color = Nova.TextFaint,
        modifier = Modifier.padding(start = 6.dp, top = 14.dp, bottom = 2.dp),
    )
}

private const val TORVIA_URL = "https://github.com/hansonds/Torvia-Jellyfin"

/**
 * Admins: the Torvia plugin for their Jellyfin server. [installed] = its version when the server has
 * it (a slim "active" card), null = not installed (what it unlocks, and the link to get it).
 */
@Composable
private fun TorviaCard(installed: String?, onClick: () -> Unit) {
    val accent = Nova.Cyan
    FocusSurface(onClick = onClick, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), focusedScale = 1.02f) { focused ->
        Column(
            Modifier.fillMaxWidth()
                .background(
                    androidx.compose.ui.graphics.Brush.linearGradient(
                        listOf(accent.copy(alpha = if (focused) 0.30f else 0.18f), Color(0x10FFFFFF), Nova.Gold.copy(alpha = 0.10f))
                    )
                )
                .border(1.dp, accent.copy(alpha = 0.40f), RoundedCornerShape(20.dp))
                .padding(horizontal = 18.dp, vertical = 16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(accent.copy(alpha = 0.22f)), contentAlignment = Alignment.Center) {
                    androidx.compose.material3.Icon(
                        if (installed != null) Icons.Outlined.CheckCircle else Icons.Outlined.Extension, null,
                        tint = accent, modifier = Modifier.size(26.dp),
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        if (installed != null) "Torvia is active" else "Unlock the full power of PHOENIXA",
                        style = NovaType.Section, color = Nova.Text,
                    )
                    Text(
                        if (installed != null) "Torvia server plugin · version $installed" else "with the free Torvia plugin for your Jellyfin server",
                        style = NovaType.Label, color = Nova.TextDim,
                    )
                }
            }
            if (installed == null) {
                Spacer(Modifier.height(12.dp))
                listOf(
                    "Search for movies and shows and add them to your server, right from the app",
                    "Your TorBox cloud library in Jellyfin, ready to play in seconds",
                    "Send notifications to everyone on your server",
                    "Open source, made for PHOENIXA",
                ).forEach { line ->
                    Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.Top) {
                        Text("✦", style = NovaType.Label, color = accent)
                        Spacer(Modifier.width(10.dp))
                        Text(line, style = NovaType.Label, color = Nova.Text)
                    }
                }
                Spacer(Modifier.height(14.dp))
            } else Spacer(Modifier.height(10.dp))
            // The link, a button, and a QR code to scan with a phone (handy on TV)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        if (installed == null) "Scan the code or tap to get it" else "Plugin page",
                        style = NovaType.Label, color = Nova.TextDim,
                    )
                    Text(
                        "github.com/hansonds/Torvia-Jellyfin",
                        style = NovaType.Label, color = Nova.TextFaint, maxLines = 2,
                    )
                    if (installed == null) {
                        Spacer(Modifier.height(10.dp))
                        Box(
                            Modifier.clip(RoundedCornerShape(18.dp)).background(if (focused) Nova.Focus else accent.copy(alpha = 0.85f))
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Text("Get Torvia", style = NovaType.Button, color = if (focused) Nova.OnFocus else Color(0xFF0B1418), maxLines = 1)
                        }
                    }
                }
                Spacer(Modifier.width(12.dp))
                Box(
                    Modifier.size(if (installed == null) 108.dp else 76.dp)
                        .clip(RoundedCornerShape(12.dp)).background(Color.White).padding(5.dp)
                ) {
                    androidx.compose.foundation.Image(
                        androidx.compose.ui.res.useResource("drawable/qr_torvia.png") { androidx.compose.ui.res.loadImageBitmap(it) },
                        "QR code: Torvia on GitHub",
                        modifier = Modifier.fillMaxSize(),
                        filterQuality = androidx.compose.ui.graphics.FilterQuality.None,
                    )
                }
            }
        }
    }
}

/** Your picture, name and server, with a Switch button */
/** Downloads, highlighted: a card with an icon, under the profile card */
@Composable
private fun DownloadsCard(sub: String, size: String, onClick: () -> Unit) {
    FocusSurface(onClick = onClick, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), focusedScale = 1.02f) { focused ->
        Row(
            Modifier.fillMaxWidth()
                .background(
                    androidx.compose.ui.graphics.Brush.horizontalGradient(
                        listOf(Nova.Gold.copy(alpha = if (focused) 0.32f else 0.20f), Color(0x14FFFFFF))
                    )
                )
                .border(1.dp, Nova.Gold.copy(alpha = 0.35f), RoundedCornerShape(20.dp))
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(Nova.Gold.copy(alpha = 0.22f)), contentAlignment = Alignment.Center) {
                androidx.compose.material3.Icon(
                    Icons.Outlined.DownloadForOffline, null,
                    tint = Nova.Gold, modifier = Modifier.size(28.dp),
                )
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text("Downloads", style = NovaType.Section, color = Nova.Text)
                Text(sub, style = NovaType.Label, color = Nova.TextDim, maxLines = 2)
            }
            Spacer(Modifier.width(12.dp))
            Box(
                Modifier.clip(RoundedCornerShape(18.dp)).background(if (focused) Nova.Focus else Color(0x22FFFFFF))
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Text(size, style = NovaType.Button, color = if (focused) Nova.OnFocus else Nova.Text, maxLines = 1)
            }
        }
    }
}

/** Quick Connect: type the 6-character code another device shows, pick who it signs in as */
@Composable
internal fun QuickConnectDialog(onDismiss: () -> Unit) {
    val app = NovaApp.instance
    val admin = remember { org.phoenicx.nova.data.AdminApi(app.api) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var code by remember { mutableStateOf("") }
    var users by remember { mutableStateOf<List<org.phoenicx.nova.data.ServerUser>>(emptyList()) }
    var who by remember { mutableStateOf(app.prefs.userId) }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var pickUser by remember { mutableStateOf(false) }
    val req = remember { androidx.compose.ui.focus.FocusRequester() }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        // (Tried a few times: on a slow stick the box may not be ready at once)
        for (i in 0 until 6) { kotlinx.coroutines.delay(100); if (runCatching { req.requestFocus() }.isSuccess) break }
        users = runCatching { admin.users() }.getOrDefault(emptyList())
    }
    fun go() {
        if (busy) return
        val c = code.trim()
        if (c.length < 4) { result = "Type the code shown on the other device." to false; return }
        busy = true; result = null
        scope.launch {
            result = runCatching { admin.authorizeQuickConnect(c, who) }
                .fold({ "Done. The other device is signing in now." to true }, { (it.message ?: "It didn't work.") to false })
            if (result?.second == true) code = ""
            busy = false
        }
    }
    // Remote: back on the drop-down after choosing
    val pickReq = remember { androidx.compose.ui.focus.FocusRequester() }
    var picked by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(pickUser) {
        if (pickUser) picked = true
        else if (picked && app.isTv) { kotlinx.coroutines.delay(80); runCatching { pickReq.requestFocus() } }
    }
    org.phoenicx.nova.platform.BackHandler { onDismiss() }
    DialogFrame(onDismiss, keepFocus = !pickUser) {
        Text("Quick Connect", style = NovaType.Title, color = Nova.Text)
        Spacer(Modifier.height(6.dp))
        Text("On the TV or other device, choose Quick Connect on the sign-in screen. Type the code it shows here.",
            style = NovaType.Label, color = Nova.TextDim)
        Spacer(Modifier.height(14.dp))
        org.phoenicx.nova.ui.components.NovaTextField(
            code, { v -> code = v.filter { it.isLetterOrDigit() }.take(10).uppercase() }, "Code",
            placeholder = "123456", focusRequester = req,
            keyboardType = androidx.compose.ui.text.input.KeyboardType.Number,
            imeAction = androidx.compose.ui.text.input.ImeAction.Done, onDone = { go() },
        )
        if (users.size > 1) {
            Spacer(Modifier.height(12.dp))
            Text("SIGN IN AS", style = NovaType.Caption, color = Nova.TextFaint)
            Spacer(Modifier.height(6.dp))
            // A drop-down: shows who's chosen, tap to pick another user
            FocusSurface(onClick = { pickUser = true }, focusRequester = pickReq, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), focusedScale = 1.02f) { focused ->
                Row(
                    Modifier.fillMaxWidth().background(if (focused) Color(0x33FFFFFF) else Color(0x1FFFFFFF))
                        .border(1.dp, Nova.Stroke, RoundedCornerShape(14.dp)).padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(users.firstOrNull { it.id == who }?.name ?: "Me", style = NovaType.Button, color = Nova.Text, modifier = Modifier.weight(1f))
                    androidx.compose.material3.Icon(Icons.Outlined.ArrowDropDown, null, tint = Nova.TextDim)
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        if (busy) Box(Modifier.size(48.dp)) { org.phoenicx.nova.ui.components.NovaLoader() }
        else Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            NovaButton("Sign in", Icons.AutoMirrored.Outlined.Login, primary = true) { go() }
            NovaButton("Close", onClick = onDismiss)
        }
        result?.let {
            Spacer(Modifier.height(10.dp))
            Text(it.first, style = NovaType.Body, color = if (it.second) Nova.Cyan else Nova.Rose)
        }
    }
    if (pickUser) org.phoenicx.nova.ui.components.OptionSheet(
        "Sign in as",
        users.map { u -> org.phoenicx.nova.ui.components.SheetOption(u.name, if (u.id == app.prefs.userId) "You" else "", u.id == who) },
        onSelect = { n -> users.getOrNull(n)?.let { who = it.id }; pickUser = false },
        onDismiss = { pickUser = false },
    )
}

@Composable
private fun ProfileCard(name: String, server: String, onSwitch: () -> Unit) {
    val api = NovaApp.instance.api
    FocusSurface(onClick = onSwitch, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), focusedScale = 1.02f) { focused ->
        Row(
            Modifier.fillMaxWidth()
                .background(
                    androidx.compose.ui.graphics.Brush.horizontalGradient(
                        listOf(Nova.Cyan.copy(alpha = if (focused) 0.30f else 0.16f), Color(0x14FFFFFF))
                    )
                )
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(56.dp).clip(CircleShape).background(Nova.AccentBrush), contentAlignment = Alignment.Center) {
                Text(name.take(1).uppercase(), style = NovaType.Title, color = Nova.OnFocus)
                coil3.compose.AsyncImage(api.userImage(), null, contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text("SIGNED IN AS", style = NovaType.Caption, color = Nova.TextFaint)
                Text(name, style = NovaType.Section, color = Nova.Text, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                Text(server.substringAfter("://"), style = NovaType.Label, color = Nova.TextDim, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(12.dp))
            Box(
                Modifier.clip(RoundedCornerShape(18.dp)).background(if (focused) Nova.Focus else Color(0x22FFFFFF))
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Text("Switch", style = NovaType.Button, color = if (focused) Nova.OnFocus else Nova.Text)
            }
        }
    }
}

/** One setting: title and value on the first line, the explanation below (lines up on every screen size) */
@Composable
private fun SettingRow(
    title: String, sub: String, value: String,
    requester: androidx.compose.ui.focus.FocusRequester? = null,
    /** The small text under the title, centred (About) */
    subCentered: Boolean = false,
    onClick: () -> Unit,
) {
    FocusSurface(onClick = onClick, modifier = Modifier.fillMaxWidth(), focusRequester = requester, shape = RoundedCornerShape(18.dp), focusedScale = 1.02f) { focused ->
        Column(
            Modifier.fillMaxWidth()
                .background(if (focused) Color(0x26FFFFFF) else Color(0x1AFFFFFF))
                .padding(horizontal = 20.dp, vertical = 14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = NovaType.Section, color = Nova.Text, modifier = Modifier.weight(1f), maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                Spacer(Modifier.width(12.dp))
                Box(
                    Modifier.clip(RoundedCornerShape(14.dp)).background(Nova.Cyan.copy(alpha = 0.16f))
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                ) {
                    Text(value, style = NovaType.Button, color = Nova.Cyan, maxLines = 1)
                }
            }
            Spacer(Modifier.height(if (subCentered) 10.dp else 4.dp))
            if (subCentered) Text(
                sub, style = NovaType.Label, color = Nova.TextDim,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.fillMaxWidth(),
            ) else Text(sub, style = NovaType.Label, color = Nova.TextDim)
        }
    }
}
