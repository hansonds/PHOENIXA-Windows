package org.phoenicx.nova.player

import org.phoenicx.nova.i18n.tr

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ClosedCaption
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Forward10
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Replay10
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.SurroundSound
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.phoenicx.nova.NovaApp
import org.phoenicx.nova.data.Item
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.WarningAmber
import org.phoenicx.nova.platform.BackHandler
import org.phoenicx.nova.platform.Toast
import org.phoenicx.nova.ui.components.FocusSurface
import org.phoenicx.nova.ui.components.NovaButton
import org.phoenicx.nova.ui.components.NovaLoader
import org.phoenicx.nova.ui.components.formatTime
import org.phoenicx.nova.ui.screens.TitleOrLogo
import org.phoenicx.nova.ui.theme.Nova
import org.phoenicx.nova.ui.theme.NovaType
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class Panel { None, Subtitles, Audio, Speed, Quick, SubSearch, SecondSub, SecondSearch, SubLook }

/** For the developer self-test only: opens a panel by its name, or "Adjust1" / "Adjust2" */
internal object PlayerTest { var open by mutableStateOf<String?>(null) }

/** An invisible mouse pointer, for while the controls are hidden during a film */
internal val hiddenPointer: PointerIcon by lazy {
    val img = java.awt.image.BufferedImage(16, 16, java.awt.image.BufferedImage.TYPE_INT_ARGB)
    PointerIcon(java.awt.Toolkit.getDefaultToolkit().createCustomCursor(img, java.awt.Point(0, 0), "none"))
}

/**
 * The player's screen: the same controls and panels as the Android app, for mouse and keyboard.
 *
 * Mouse: move to show the controls, click the picture to pause / play, double-click for full screen,
 * scroll for volume, right-click for quick options, hold the button down for 2× speed.
 * Keyboard: Space / K play-pause · ← → 10 s (hold for 30 s steps) · ↑ ↓ volume · M mute · F / F11 full screen ·
 * N next episode · S subtitles · A audio · I info · Q quick options · Esc back.
 */
@Composable
fun PlayerScreen(
    c: PlayerController,
    onExit: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onDragWindow: (Int, Int) -> Unit,
    isFullscreen: () -> Boolean,
) {
    var overlay by remember { mutableStateOf(true) }
    var holdSpeedFrom by remember { mutableStateOf<Float?>(null) }
    var showInfo by remember { mutableStateOf(false) }
    var panel by remember { mutableStateOf(Panel.None) }
    // Moving and resizing the subtitles
    val adjust = remember { SubAdjust() }
    DisposableEffect(Unit) { onDispose { adjust.stop() } }
    LaunchedEffect(c.error, c.item?.id) { adjust.stop() }
    LaunchedEffect(PlayerTest.open) {
        val o = PlayerTest.open ?: return@LaunchedEffect
        adjust.stop()
        if (o.startsWith("Adjust")) { panel = Panel.None; overlay = false; adjust.start(o.last().digitToInt()) } else panel = Panel.valueOf(o)
    }
    // Another look needs the subtitle's text
    LaunchedEffect(SubLook.changed, adjust.on) { c.refreshSubs(force = adjust.on) }
    var lastInput by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var seekFlash by remember { mutableIntStateOf(0) }
    val fullscreen = isFullscreen()
    val rootRequester = remember { FocusRequester() }
    val playRequester = remember { FocusRequester() }
    val seekRequester = remember { FocusRequester() }
    val goBackRequester = remember { FocusRequester() }
    val item = c.item
    val levels = remember { Levels() }
    // Key held down: 10 s steps at first, 30 s steps after a moment (like holding a remote's arrow)
    var repeatKey by remember { mutableStateOf<Key?>(null) }
    var repeatCount by remember { mutableIntStateOf(0) }
    val sheetOpen = org.phoenicx.nova.syncplay.SyncPlay.sheet.value != null

    fun refocus() {
        if (org.phoenicx.nova.syncplay.SyncPlay.sheet.value != null) return
        if (c.error != null) { runCatching { goBackRequester.requestFocus() }; return }
        if (panel == Panel.None) runCatching { rootRequester.requestFocus() }
    }

    // Keep Windows awake while a video plays or loads (no screen-off, no sleep)
    LaunchedEffect(c.isPlaying, c.buffering) { PlayerHost.keepAwake(c.isPlaying || (c.buffering && c.playWhenReady)) }

    // Paused for a minute: a screensaver of pictures from the library (any key or mouse move closes it)
    var saverOn by remember { mutableStateOf(false) }
    LaunchedEffect(c.isPlaying, c.buffering, lastInput, saverOn) {
        if (saverOn || c.isPlaying || c.buffering) return@LaunchedEffect
        delay(60_000)
        if (!c.isPlaying && c.error == null && !c.buffering) saverOn = true
    }
    LaunchedEffect(c.isPlaying) { if (c.isPlaying) saverOn = false }
    LaunchedEffect(saverOn) {
        if (saverOn) { PlayerHost.keepAwake(true); delay(30 * 60_000L); if (!c.isPlaying) PlayerHost.keepAwake(false) }
    }

    LaunchedEffect(sheetOpen) { if (!sheetOpen) { delay(80); refocus() } }
    LaunchedEffect(panel) { if (panel == Panel.None) { delay(60); refocus() } }
    LaunchedEffect(item?.id) { delay(80); refocus() }
    LaunchedEffect(c.error) { if (c.error != null) { overlay = true; delay(80); refocus() } }
    LaunchedEffect(Unit) { delay(150); refocus() }

    var lastClick by remember { mutableStateOf(0L) }
    var clickJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val clicks = rememberCoroutineScope()

    // Position ticker
    LaunchedEffect(Unit) {
        while (true) { c.tick(); delay(500) }
    }
    // Auto-hide the controls while playing (not while the mouse is over them)
    var overControls by remember { mutableStateOf(false) }
    LaunchedEffect(overlay, lastInput, c.isPlaying, panel, showInfo, overControls) {
        if (overlay && c.isPlaying && panel == Panel.None && !showInfo && !overControls) {
            delay(3500)
            overlay = false
        }
    }
    LaunchedEffect(c.finished) { if (c.finished) onExit() }

    BackHandler {
        when {
            saverOn -> saverOn = false
            adjust.on -> adjust.stop()
            panel != Panel.None -> panel = Panel.None
            showInfo -> showInfo = false
            PlayerHost.escLeavesFullscreen() -> {}
            overlay && c.isPlaying && !PlayerHost.isEsc -> overlay = false
            else -> onExit()
        }
    }

    fun wake() { lastInput = System.currentTimeMillis(); if (saverOn) saverOn = false }
    fun fullscreenToggle() = onToggleFullscreen()

    var anyFocus by remember { mutableStateOf(false) }
    var rootFocused by remember { mutableStateOf(false) }
    // Every key goes through here: the player window hands them over whatever has the keyboard focus
    val keys: (androidx.compose.ui.input.key.KeyEvent) -> Boolean = keys@{ e ->
                wake()
                if (e.type == KeyEventType.KeyUp) {
                    if (e.key == repeatKey) { repeatKey = null; repeatCount = 0 }
                    return@keys false
                }
                if (e.type != KeyEventType.KeyDown) return@keys false
                if (e.key == repeatKey) repeatCount++ else { repeatKey = e.key; repeatCount = 0 }

                if (c.error != null) return@keys false
                // A side panel is open: its list gets the arrows and Enter
                if (panel != Panel.None || sheetOpen) return@keys false
                // Subtitles being placed: the arrows move and resize them, Enter ends it
                if (adjust.on) {
                    when (e.key) {
                        Key.DirectionUp -> adjust.step(up = true)
                        Key.DirectionDown -> adjust.step(up = false)
                        Key.DirectionLeft -> adjust.resize(1 / 1.05f)
                        Key.DirectionRight -> adjust.resize(1.05f)
                        Key.Enter, Key.NumPadEnter -> adjust.stop()
                        else -> return@keys false
                    }
                    return@keys true
                }
                // The phone's remote works like on a TV: with the controls showing, the arrows go from button to button
                if (org.phoenicx.nova.remote.TvRemote.pressing) {
                    val arrow = e.key == Key.DirectionUp || e.key == Key.DirectionDown || e.key == Key.DirectionLeft || e.key == Key.DirectionRight
                    if (overlay && (arrow || e.key == Key.Enter)) {
                        // (The highlight sits on the background: first onto the controls)
                        if (rootFocused || !anyFocus) { runCatching { playRequester.requestFocus() }; return@keys true }
                        return@keys false
                    }
                    if (e.key == Key.DirectionUp || e.key == Key.DirectionDown) { overlay = true; return@keys true }
                }
                val step = if (repeatCount > 6) 30_000L else 10_000L
                when (e.key) {
                    Key.Spacebar, Key.K, Key.MediaPlayPause, Key.Enter, Key.NumPadEnter -> { c.togglePlay(); overlay = true; true }
                    Key.DirectionLeft, Key.J -> { c.seekBy(-step); seekFlash++; true }
                    Key.DirectionRight, Key.L -> { c.seekBy(step); seekFlash++; true }
                    Key.DirectionUp -> { c.changeVolume(c.volume + 5); levels.show("volume", c.volume / 100f); true }
                    Key.DirectionDown -> { c.changeVolume(c.volume - 5); levels.show("volume", c.volume / 100f); true }
                    Key.M -> { c.toggleMute(); levels.show("volume", if (c.muted) 0f else c.volume / 100f); true }
                    Key.F -> { fullscreenToggle(); true }
                    Key.N, Key.MediaNext -> { if (repeatCount == 0) c.playNext(); true }
                    Key.S, Key.C -> { panel = Panel.Subtitles; true }
                    Key.A -> { panel = Panel.Audio; true }
                    Key.I -> { showInfo = !showInfo; overlay = true; true }
                    Key.Q, Key.Menu -> { panel = Panel.Quick; true }
                    Key.Home -> { c.seekTo(0f); seekFlash++; true }
                    Key.Comma -> if (e.isCtrlPressed) false else { c.changeSpeed(((c.speed * 100 - 25) / 100).coerceAtLeast(0.5f)); Toast.show(tr("Speed") + " " + speedLabel(c.speed)); true }
                    Key.Period -> { c.changeSpeed(((c.speed * 100 + 25) / 100).coerceAtMost(2f)); Toast.show(tr("Speed") + " " + speedLabel(c.speed)); true }
                    Key.Z -> { c.cycleFit(); Toast.show(c.videoFitLabel); true }
                    else -> false
                }
                }
    DisposableEffect(Unit) {
        PlayerHost.keyHandler = keys
        onDispose { if (PlayerHost.keyHandler === keys) PlayerHost.keyHandler = null; PlayerHost.mediaButton = null }
    }
    PlayerHost.keyHandler = keys
    PlayerHost.mediaButton = { b ->
        wake()
        when (b) {
            "PlayPause" -> { c.togglePlay(); overlay = true }
            "Pause" -> { if (c.playWhenReady) c.togglePlay(); overlay = true }
            "Unpause" -> { if (!c.playWhenReady) c.togglePlay(); overlay = true }
            "Rewind" -> { c.seekBy(-10_000); seekFlash++ }
            "FastForward" -> { c.seekBy(10_000); seekFlash++ }
            "NextTrack" -> c.playNext()
            "PreviousTrack" -> { c.seekTo(0f); seekFlash++ }
        }
    }
    // Watchdog: if nothing on screen has the keyboard focus (a panel closed), take it back
    LaunchedEffect(anyFocus, sheetOpen, panel) {
        if (!anyFocus && !sheetOpen && panel == Panel.None) { delay(120); if (!anyFocus) refocus() }
    }

    Box(
        Modifier
            .fillMaxSize()
            // Almost see-through: the video window below shows, but the mouse still lands here
            .background(Color.Black.copy(alpha = 0.004f))
            .pointerHoverIcon(if (!overlay && c.isPlaying && panel == Panel.None && !adjust.on) hiddenPointer else PointerIcon.Default)
            .onPointerEvent(PointerEventType.Move) { wake(); if (!overlay && !adjust.on) overlay = true }
            .onPointerEvent(PointerEventType.Scroll) { e ->
                wake()
                val dy = e.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                if (adjust.on) { if (dy != 0f) adjust.resize(if (dy < 0) 1.05f else 1 / 1.05f) }
                else if (dy != 0f) { c.changeVolume(c.volume + if (dy < 0) 5 else -5); levels.show("volume", c.volume / 100f) }
            }
            .onPointerEvent(PointerEventType.Press) { e ->
                wake()
                if (e.buttons.isSecondaryPressed && c.error == null && !adjust.on) panel = if (panel == Panel.Quick) Panel.None else Panel.Quick
            }
            .onFocusChanged { anyFocus = it.hasFocus; rootFocused = it.isFocused }
            .focusRequester(rootRequester)
            .focusable()
    ) {
        WatchBars(c)
        SubtitleLayer(c, adjust)

        // Mouse on the picture: click = pause / play, double-click = full screen, hold = 2× speed,
        // drag = move the player window (when it isn't full screen)
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures(
                        onPress = {
                            tryAwaitRelease()
                            // Let go after "hold for 2x": back to the normal speed
                            holdSpeedFrom?.let { c.changeSpeed(it); holdSpeedFrom = null }
                        },
                        onLongPress = {
                            if (c.error == null && c.isPlaying && !org.phoenicx.nova.syncplay.SyncPlay.inGroup) {
                                holdSpeedFrom = c.speed
                                c.changeSpeed(2f)
                                overlay = false
                            }
                        },
                        onTap = {
                            wake()
                            when {
                                panel != Panel.None -> panel = Panel.None
                                showInfo -> showInfo = false
                                // In a watch party each click pauses everyone: there, first see whether it's a double-click
                                org.phoenicx.nova.syncplay.SyncPlay.inGroup -> {
                                    if (clickJob?.isActive == true) { clickJob?.cancel(); fullscreenToggle() }
                                    else clickJob = clicks.launch { delay(300); c.togglePlay(); overlay = true }
                                }
                                // Pause / play at once. The second click of a double-click takes that back and changes full screen
                                System.currentTimeMillis() - lastClick < 320 -> { lastClick = 0L; c.togglePlay(); fullscreenToggle() }
                                else -> { lastClick = System.currentTimeMillis(); c.togglePlay(); overlay = true }
                            }
                        },
                    )
                }
                .pointerInput(Unit) {
                    detectDragGestures { change, drag ->
                        if (!isFullscreen()) { change.consume(); onDragWindow(drag.x.toInt(), drag.y.toInt()) }
                    }
                }
        )

        SwipeIndicator(levels)

        if (holdSpeedFrom != null) {
            Row(
                Modifier.align(Alignment.TopCenter).padding(top = 36.dp)
                    .background(Nova.BgDeep.copy(alpha = 0.7f), RoundedCornerShape(20.dp))
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("2x", style = NovaType.Button, color = Color.White)
                Spacer(Modifier.width(6.dp))
                Icon(Icons.Filled.FastForward, null, tint = Color.White, modifier = Modifier.size(20.dp))
            }
        }

        // The loading circle only for real waits, not for the short load after a jump
        var spin by remember { mutableStateOf(false) }
        LaunchedEffect(c.buffering) { spin = false; if (c.buffering) { delay(900); spin = true } }
        if (c.error == null && (c.fresh || (c.buffering && spin))) {
            Box(Modifier.align(Alignment.Center).size(90.dp)) { NovaLoader() }
            if (c.reconnecting) {
                Text(
                    tr("Connection lost · reconnecting…"), style = NovaType.Label, color = Color.White,
                    modifier = Modifier.align(Alignment.Center).padding(top = 130.dp)
                        .background(Nova.BgDeep.copy(alpha = 0.75f), RoundedCornerShape(16.dp))
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }

        // Seek feedback when the controls are hidden
        if (!overlay && seekFlash > 0) {
            SeekToast(c, seekFlash)
        }
        // The jump itself: a round "10 seconds »" on that side, adding up with each press
        if (c.seekBurstId > 0) SeekBubble(c.seekBurst, c.seekBurstId)

        AnimatedVisibility(overlay, enter = fadeIn(tween(250)), exit = fadeOut(tween(400))) {
            Overlay(
                c = c, item = item, showInfo = showInfo,
                playRequester = playRequester, seekRequester = seekRequester,
                fullscreen = fullscreen,
                onInfo = { showInfo = !showInfo },
                onPanel = { panel = it },
                onBack = onExit,
                onFullscreen = { fullscreenToggle() },
                onHoverControls = { overControls = it },
                onVolume = { levels.show("volume", it) },
            )
        }

        AnimatedVisibility(
            panel != Panel.None,
            enter = slideInHorizontally { it } + fadeIn(),
            exit = slideOutHorizontally { it } + fadeOut(),
            modifier = Modifier.align(Alignment.CenterEnd),
        ) {
            if (panel == Panel.Quick) {
                QuickPanel(c, showInfo,
                    onPick = { next -> panel = next },
                    onInfo = { panel = Panel.None; overlay = true; showInfo = !showInfo },
                    onDone = { panel = Panel.None })
            } else if (panel == Panel.Speed) {
                SpeedPanel(c, onDone = { panel = Panel.None })
            } else if (panel == Panel.SubSearch || panel == Panel.SecondSearch) {
                SubSearchPanel(c, second = panel == Panel.SecondSearch, onDone = { panel = Panel.None })
            } else if (panel == Panel.SecondSub) {
                SecondSubPanel(c, onFindOnline = if (!c.offline) ({ panel = Panel.SecondSearch }) else null, onDone = { panel = Panel.None },
                    onFirst = { panel = Panel.Subtitles })
            } else if (panel == Panel.SubLook) {
                SubLookPanel(c) { which -> panel = Panel.None; showInfo = false; overlay = false; adjust.start(which) }
            } else {
                TrackPanel(c, if (panel == Panel.Audio) TRACK_AUDIO else TRACK_TEXT,
                    title = if (panel == Panel.Audio) tr("Audio") else tr("Subtitles"),
                    onDone = { panel = Panel.None },
                    onFindOnline = if (panel == Panel.Subtitles && !c.offline) ({ panel = Panel.SubSearch }) else null,
                    onPanel = { panel = it })
            }
        }

        if (adjust.on) SubAdjustControls(c, adjust)

        // A download near its end (or finished): offer to delete it and free the space
        if (c.offline) {
            var asked by remember { mutableStateOf(false) }
            var showAsk by remember { mutableStateOf(false) }
            val nearEnd = c.finished || (c.duration > 60_000 && c.position >= c.duration * 0.93)
            LaunchedEffect(nearEnd) { if (nearEnd && !asked) { asked = true; showAsk = true } }
            if (showAsk) {
                val item0 = c.item
                val rec = item0?.let { org.phoenicx.nova.download.Downloads.get(it.id) }
                val keepReq = remember { FocusRequester() }
                LaunchedEffect(Unit) { delay(120); runCatching { keepReq.requestFocus() } }
                Box(Modifier.fillMaxSize().background(Color(0x99000000)), contentAlignment = Alignment.Center) {
                    Column(
                        Modifier.widthIn(max = 460.dp).background(Nova.Bg.copy(alpha = 0.97f), RoundedCornerShape(22.dp))
                            .border(1.dp, Nova.Stroke, RoundedCornerShape(22.dp)).padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(Icons.Outlined.DeleteOutline, null, tint = Nova.Cyan, modifier = Modifier.size(36.dp))
                        Spacer(Modifier.height(12.dp))
                        Text(tr("Finished watching?"), style = NovaType.Title, color = Nova.Text)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            (item0?.name ?: "").let { n -> rec?.let { tr("Delete {0} from your downloads to free {1}?", n, org.phoenicx.nova.download.formatSize(it.doneBytes)) } ?: tr("Delete {0} from your downloads?", n) },
                            style = NovaType.Body, color = Nova.TextDim, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                        Spacer(Modifier.height(20.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            NovaButton(tr("Delete download"), Icons.Outlined.DeleteOutline, primary = true) {
                                item0?.let { org.phoenicx.nova.download.Downloads.delete(it.id) }
                                showAsk = false
                                onExit()
                            }
                            NovaButton(tr("Keep it"), focusRequester = keepReq) { showAsk = false }
                        }
                    }
                }
            }
        }

        c.error?.let { err ->
            Column(
                Modifier.align(Alignment.Center).background(Nova.Bg.copy(alpha = 0.90f), RoundedCornerShape(22.dp)).padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(tr("Can't play this"), style = NovaType.Title, color = Nova.Text)
                Spacer(Modifier.height(8.dp))
                Text(err, style = NovaType.Body, color = Nova.TextDim)
                Spacer(Modifier.height(20.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    // Try again the same way (with "Direct play only" on, it stays direct play)
                    NovaButton(tr("Try again"), primary = true, focusRequester = goBackRequester) { c.retry() }
                    if (!NovaApp.instance.prefs.directPlayOnly && c.mode == StreamMode.Direct) {
                        NovaButton(tr("Try with transcoding")) { c.retryTranscoding() }
                    }
                    NovaButton(tr("Go back")) { onExit() }
                }
            }
        }

        // Paused for a minute: library pictures as a screensaver
        if (saverOn) Box(
            Modifier.fillMaxSize()
                .pointerInput(Unit) { detectTapGestures { saverOn = false; wake() } }
                .onPointerEvent(PointerEventType.Move) { }
        ) { PauseScreensaver() }
    }

    DisposableEffect(Unit) { onDispose { PlayerHost.keepAwake(false) } }
}

/** Volume shown at the side while it changes (scroll wheel, ↑ ↓, M) */
internal class Levels {
    var kind by mutableStateOf<String?>(null)
    var level by mutableStateOf(0f)
    var changedAt by mutableStateOf(0L)
    fun show(k: String, v: Float) { kind = k; level = v.coerceIn(0f, 1f); changedAt = System.currentTimeMillis() }
}

@Composable
private fun Overlay(
    c: PlayerController,
    item: Item?,
    showInfo: Boolean,
    playRequester: FocusRequester,
    seekRequester: FocusRequester,
    fullscreen: Boolean,
    onInfo: () -> Unit,
    onPanel: (Panel) -> Unit,
    onBack: () -> Unit,
    onFullscreen: () -> Unit,
    onHoverControls: (Boolean) -> Unit,
    onVolume: (Float) -> Unit,
) {
    val api = NovaApp.instance.api
    Box(Modifier.fillMaxSize()) {
        // Scrims
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Nova.BgDeep.copy(alpha = 0.80f), 0.25f to Nova.BgDeep.copy(alpha = 0.20f),
                    0.55f to Nova.BgDeep.copy(alpha = 0.20f), 1f to Nova.BgDeep.copy(alpha = 0.95f),
                )
            )
        )
        if (showInfo) Box(Modifier.fillMaxSize().background(Nova.BgDeep.copy(alpha = 0.60f)))

        // Top bar icons (Back first: Windows has no remote Back button)
        Row(
            Modifier.padding(start = 48.dp, top = 32.dp).hoverControls(onHoverControls),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            RoundIcon(Icons.AutoMirrored.Outlined.ArrowBack, tr("Back") + " (Esc)") { onBack() }
            Spacer(Modifier.width(6.dp))
            RoundIcon(Icons.Outlined.ClosedCaption, tr("Subtitles")) { onPanel(Panel.Subtitles) }
            RoundIcon(Icons.Outlined.SurroundSound, tr("Audio")) { onPanel(Panel.Audio) }
            RoundIcon(Icons.Outlined.Speed, tr("Speed"), active = c.speed != 1f) { onPanel(Panel.Speed) }
            RoundIcon(Icons.Outlined.AspectRatio, tr("Screen size"), active = c.videoFit != 0) {
                c.cycleFit()
                Toast.show(c.videoFitLabel)
            }
            if (c.nextEpisode != null) RoundIcon(Icons.Filled.SkipNext, tr("Next episode")) { c.playNext() }
            RoundIcon(Icons.Outlined.Groups, tr("Watch together"), active = org.phoenicx.nova.syncplay.SyncPlay.group.value != null) {
                org.phoenicx.nova.syncplay.SyncPlay.sheet.value = org.phoenicx.nova.syncplay.SyncPlay.SheetRequest(item)
            }
            RoundIcon(Icons.Outlined.Info, tr("Info"), active = showInfo) { onInfo() }
        }
        // Top right: transcoding note, volume and full screen
        Row(
            Modifier.align(Alignment.TopEnd).padding(top = 32.dp, end = 48.dp).hoverControls(onHoverControls),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (c.mode != StreamMode.Direct) {
                Text(tr(c.mode.label).uppercase(), style = NovaType.Caption, color = Nova.Gold)
                Spacer(Modifier.width(6.dp))
            }
            RoundIcon(
                if (c.muted || c.volume == 0) Icons.AutoMirrored.Outlined.VolumeOff else Icons.AutoMirrored.Outlined.VolumeUp,
                tr("Mute") + " (M)", active = c.muted,
            ) { c.toggleMute(); onVolume(if (c.muted) 0f else c.volume / 100f) }
            RoundIcon(if (fullscreen) Icons.Outlined.FullscreenExit else Icons.Outlined.Fullscreen, tr("Full screen") + " (F)") { onFullscreen() }
        }

        // Info: synopsis + cast
        if (showInfo && item != null) {
            Row(Modifier.fillMaxWidth().padding(start = 48.dp, end = 48.dp, top = 104.dp)) {
                Column(Modifier.weight(1f).padding(end = 48.dp)) {
                    Text(tr("SYNOPSIS"), style = NovaType.Caption, color = Nova.TextFaint)
                    Spacer(Modifier.height(12.dp))
                    Text(item.overview, style = NovaType.Body.copy(fontSize = 17.sp, lineHeight = 27.sp), color = Nova.Text,
                        maxLines = 7, overflow = TextOverflow.Ellipsis)
                }
                Column(Modifier.width(340.dp)) {
                    Text(tr("CAST & CREW"), style = NovaType.Caption, color = Nova.TextFaint)
                    Spacer(Modifier.height(10.dp))
                    LazyColumn(Modifier.height(270.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(item.people.take(20)) { p ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(48.dp).clip(CircleShape).background(Nova.SurfaceHi), contentAlignment = Alignment.Center) {
                                    Text(p.name.take(1), style = NovaType.Section, color = Nova.TextDim)
                                    AsyncImage(api.personImage(p, 120), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                }
                                Spacer(Modifier.width(14.dp))
                                Column {
                                    Text(p.name, style = NovaType.Label.copy(fontSize = 15.sp), color = Nova.Text)
                                    Text(p.role.ifEmpty { p.type }, style = NovaType.Label.copy(fontSize = 12.sp), color = Nova.TextFaint, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Bottom block
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().hoverControls(onHoverControls).padding(horizontal = 48.dp, vertical = 28.dp)) {
            if (item != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TitleOrLogo(item, maxLogoH = 44.dp, maxLogoW = 200.dp, big = false)
                    val bits = listOfNotNull(
                        item.year?.toString(),
                        item.communityRating?.let { "★ " + String.format("%.1f", it) },
                        item.episodeLabel,
                        if (item.isEpisode) item.name else null,
                    )
                    bits.forEach { b ->
                        Text("  •  ", style = NovaType.Section, color = Nova.TextFaint)
                        Text(b, style = NovaType.Section, color = if (b == item.episodeLabel) Nova.Cyan else Nova.Text, maxLines = 1)
                    }
                }
                Spacer(Modifier.height(18.dp))
            }
            SeekBar(c, seekRequester)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth()) {
                Text(formatTime(c.position), style = NovaType.Label, color = Nova.TextDim)
                Spacer(Modifier.weight(1f))
                if (c.duration > 0) {
                    val ends = org.phoenicx.nova.i18n.I18n.clock()
                        .format(Date(System.currentTimeMillis() + (c.duration - c.position)))
                    Text(tr("Ends at {0}   ·", ends) + "   ", style = NovaType.Label, color = Nova.TextFaint)
                }
                Text("-" + formatTime(c.duration - c.position), style = NovaType.Label, color = Nova.TextDim)
            }
            Spacer(Modifier.height(14.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RoundIcon(Icons.Outlined.Replay10, null, size = 52) { c.seekBy(-10_000) }
                PlayButton(c.playWhenReady, playRequester) { c.togglePlay() }
                RoundIcon(Icons.Outlined.Forward10, null, size = 52) { c.seekBy(10_000) }
                if (c.nextEpisode != null) RoundIcon(Icons.Filled.SkipNext, null, size = 52) { c.playNext() }
            }
        }
    }
}

@Composable
private fun SeekBar(c: PlayerController, requester: FocusRequester) {
    val interaction = remember { MutableInteractionSource() }
    val focused0 by interaction.collectIsFocusedAsState()
    val hovered by interaction.collectIsHoveredAsState()
    val focused = focused0 || hovered
    val frac = if (c.duration > 0) (c.position.toFloat() / c.duration).coerceIn(0f, 1f) else 0f
    val buffered = frac
    var widthPx by remember { mutableIntStateOf(1) }
    var dragFrac by remember { mutableStateOf<Float?>(null) }
    val shown = dragFrac ?: frac
    Box(
        Modifier
            .fillMaxWidth()
            .height(36.dp)
            .onSizeChanged { widthPx = it.width.coerceAtLeast(1) }
            // Touch: tap a spot or drag the bar to jump there
            .pointerInput(c) {
                detectTapGestures { o -> c.seekTo((o.x / widthPx).coerceIn(0f, 1f)) }
            }
            .pointerInput(c) {
                detectHorizontalDragGestures(
                    onDragStart = { o -> dragFrac = (o.x / widthPx).coerceIn(0f, 1f) },
                    onDragEnd = { dragFrac?.let { c.seekTo(it) }; dragFrac = null },
                    onDragCancel = { dragFrac = null },
                    onHorizontalDrag = { change, _ -> dragFrac = (change.position.x / widthPx).coerceIn(0f, 1f) },
                )
            }
            .focusRequester(requester)
            .hoverable(interaction)
            .pointerHoverIcon(PointerIcon.Hand)
            .focusable(interactionSource = interaction),
        contentAlignment = Alignment.CenterStart,
    ) {
        val active = focused || dragFrac != null
        val h = if (active) 8.dp else 4.dp
        Box(Modifier.fillMaxWidth().height(h).clip(RoundedCornerShape(4.dp)).background(Color(0x33FFFFFF)))
        Box(Modifier.fillMaxWidth(buffered).height(h).clip(RoundedCornerShape(4.dp)).background(Color(0x40FFFFFF)))
        Box(Modifier.fillMaxWidth(shown).height(h).clip(RoundedCornerShape(4.dp)).background(Nova.AccentBrushH))
        if (active) {
            Row(Modifier.fillMaxWidth(shown.coerceAtLeast(0.001f)), horizontalArrangement = Arrangement.End) {
                Box(
                    Modifier.offset(x = 9.dp).size(18.dp).clip(CircleShape).background(Color.White)
                        .border(3.dp, Nova.Cyan, CircleShape)
                )
            }
        }
    }
}

@Composable
internal fun PlayButton(playing: Boolean, requester: FocusRequester, onClick: () -> Unit) {
    FocusSurface(onClick = onClick, shape = CircleShape, focusedScale = 1.1f, borderWidth = 0.dp, focusRequester = requester) { focused ->
        Box(
            Modifier.size(76.dp)
                .background(if (focused) Color.White else Color(0x1FFFFFFF), CircleShape)
                .border(2.dp, if (focused) Color.Transparent else Color(0xCCFFFFFF), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, null,
                tint = if (focused) Nova.OnFocus else Color.White, modifier = Modifier.size(38.dp))
        }
    }
}

@Composable
internal fun RoundIcon(icon: ImageVector, label: String?, size: Int = 46, active: Boolean = false, onClick: () -> Unit) {
    FocusSurface(onClick = onClick, shape = CircleShape, focusedScale = 1.12f, borderWidth = 0.dp, glow = false) { focused ->
        Box(
            Modifier.size(size.dp).background(
                when {
                    focused -> Color.White
                    active -> Nova.Cyan.copy(alpha = 0.33f)
                    else -> Color(0x1AFFFFFF)
                }, CircleShape
            ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, label, tint = if (focused) Nova.OnFocus else Color.White, modifier = Modifier.size((size * 0.5f).dp))
        }
    }
}

/** "« 10 seconds" on the left or "30 seconds »" on the right, with a soft ripple, like a streaming app */
@Composable
private fun SeekBubble(ms: Long, trigger: Int) {
    var visible by remember { mutableStateOf(false) }
    val pulse = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(trigger) {
        visible = true
        pulse.snapTo(0f)
        pulse.animateTo(1f, tween(450))
        delay(650)
        visible = false
    }
    val forward = ms >= 0
    val secs = kotlin.math.abs(ms) / 1000
    val label = if (secs >= 60 && secs % 60 == 0L) "${secs / 60} min" else if (secs >= 60) "${secs / 60} min ${secs % 60} s" else tr("{0} seconds", secs)
    AnimatedVisibility(visible, enter = fadeIn(tween(120)), exit = fadeOut(tween(350))) {
        Box(Modifier.fillMaxSize()) {
            Box(
                Modifier.align(if (forward) Alignment.CenterEnd else Alignment.CenterStart)
                    .padding(horizontal = 90.dp).size(170.dp),
                contentAlignment = Alignment.Center,
            ) {
                // Ripple ring
                Box(
                    Modifier.fillMaxSize().graphicsLayer {
                        val k = 0.7f + 0.3f * pulse.value
                        scaleX = k; scaleY = k; alpha = 1f - pulse.value
                    }.border(3.dp, Color.White.copy(alpha = 0.7f), CircleShape)
                )
                Column(
                    Modifier.size(140.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f)),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (!forward) Text("−", style = NovaType.Button, color = Color.White)
                        Icon(
                            if (forward) Icons.Filled.FastForward else Icons.Filled.FastRewind, null, tint = Color.White,
                            modifier = Modifier.size(44.dp).graphicsLayer { translationX = (if (forward) 8f else -8f) * pulse.value },
                        )
                        if (forward) Text("+", style = NovaType.Button, color = Color.White)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(label, style = NovaType.Button, color = Color.White)
                }
            }
        }
    }
}

@Composable
private fun SeekToast(c: PlayerController, trigger: Int) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(trigger) { visible = true; delay(1600); visible = false }
    AnimatedVisibility(visible, enter = fadeIn(), exit = fadeOut()) {
        Box(Modifier.fillMaxSize()) {
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Nova.BgDeep.copy(alpha = 0.80f))))
                    .padding(horizontal = 48.dp, vertical = 30.dp)
            ) {
                val frac = if (c.duration > 0) (c.position.toFloat() / c.duration).coerceIn(0f, 1f) else 0f
                Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(Color(0x33FFFFFF))) {
                    Box(Modifier.fillMaxWidth(frac).fillMaxHeight().background(Nova.AccentBrushH))
                }
                Spacer(Modifier.height(8.dp))
                Text("${formatTime(c.position)} / ${formatTime(c.duration)}", style = NovaType.Label, color = Nova.Text)
            }
        }
    }
}

/** A line in a player panel: a title, what it's set to, and a tick */
@Composable
internal fun PanelRow(label: String, detail: String = "", icon: ImageVector? = null, selected: Boolean = false, requester: FocusRequester? = null, onClick: () -> Unit) {
    FocusSurface(
        onClick = onClick, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
        focusedScale = 1.02f, focusRequester = requester,
    ) { focused ->
        Row(
            Modifier.fillMaxWidth()
                .background(if (focused) Nova.Cyan.copy(alpha = 0.20f) else Color(0x14FFFFFF))
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) { Icon(icon, null, tint = Nova.Cyan, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(12.dp)) }
            Column(Modifier.weight(1f)) {
                Text(label, style = NovaType.Button, color = Nova.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (detail.isNotEmpty()) Text(detail, style = NovaType.Label.copy(fontSize = 12.sp), color = Nova.TextDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (selected) Icon(Icons.Outlined.Check, null, tint = Nova.Cyan)
        }
    }
}

@Composable
private fun PanelFrame(title: String, detail: String = "", content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxHeight()
            .width(400.dp)
            .background(Brush.horizontalGradient(listOf(Nova.Bg.copy(alpha = 0.90f), Nova.Bg.copy(alpha = 0.98f))))
            .border(1.dp, Nova.Stroke)
            .padding(28.dp)
    ) {
        Text(title, style = NovaType.Title, color = Nova.Text)
        if (detail.isNotEmpty()) { Spacer(Modifier.height(6.dp)); Text(detail, style = NovaType.Label, color = Nova.TextDim) }
        Spacer(Modifier.height(18.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

/** Another language shown together with the first subtitle */
@Composable
private fun SecondSubPanel(c: PlayerController, onFindOnline: (() -> Unit)?, onDone: () -> Unit, onFirst: () -> Unit) {
    if (!remember(c.tracksVersion) { c.firstSubOn() }) {
        val go = remember { FocusRequester() }
        LaunchedEffect(Unit) { delay(80); runCatching { go.requestFocus() } }
        PanelFrame(tr("Second subtitle"), tr("Shown together with the first one")) {
            item { Text(tr("Subtitles are off. Turn on the first one, then come back here for the second."), style = NovaType.Body, color = Nova.TextDim) }
            item { PanelRow(tr("Choose the first subtitle"), requester = go) { onFirst() } }
        }
        return
    }
    val options = remember(c.tracksVersion) { c.secondTracks() }
    val pictures = remember(c.tracksVersion) { c.secondPictures() }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(80); runCatching { first.requestFocus() } }
    val none = options.none { it.selected }
    PanelFrame(tr("Second subtitle"), tr("Shown together with the first one")) {
        // (First, so it's seen: on a phone the end of the list is below the screen)
        if (pictures.isNotEmpty() || options.isEmpty()) item {
            val why = if (pictures.isNotEmpty()) tr("Some subtitles of this video can't be added as the second one: they are pictures, not text.")
            else tr("This video has no other subtitle to add.")
            val warning: @Composable () -> Unit = {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.Top) {
                    Icon(Icons.Outlined.WarningAmber, null, tint = Nova.Gold, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(why, style = NovaType.Label, color = Nova.Text)
                        if (onFindOnline != null) {
                            Spacer(Modifier.height(6.dp))
                            Text(tr("To add another one, search online  ›"), style = NovaType.Button, color = Nova.Gold)
                        } else {
                            Spacer(Modifier.height(6.dp))
                            Text(tr("To search online, play it from the server instead of the download."), style = NovaType.Label.copy(fontSize = 12.sp), color = Nova.TextDim)
                        }
                    }
                }
            }
            if (onFindOnline != null) FocusSurface(onClick = onFindOnline, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), focusedScale = 1.02f) { focused ->
                Box(Modifier.background(Nova.Gold.copy(alpha = if (focused) 0.28f else 0.12f)).border(1.dp, Nova.Gold.copy(alpha = 0.4f), RoundedCornerShape(14.dp))) { warning() }
            } else Box(Modifier.background(Nova.Gold.copy(alpha = 0.12f), RoundedCornerShape(14.dp))) { warning() }
        }
        item { PanelRow(tr("Off"), selected = none, requester = if (none) first else null) { c.selectSecond(null); onDone() } }
        items(options.size) { i ->
            val o = options[i]
            PanelRow(o.label, o.detail, selected = o.selected, requester = if (o.selected) first else null) { c.selectSecond(o); onDone() }
        }
        // Picture subtitles: shown, so it's clear they were seen, but they can't be chosen
        items(pictures.size) { i ->
            Row(
                Modifier.fillMaxWidth().background(Color(0x0AFFFFFF), RoundedCornerShape(14.dp)).padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(pictures[i].first, style = NovaType.Button, color = Nova.TextFaint, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(listOf(pictures[i].second, tr("Can't be added")).filter { it.isNotEmpty() }.joinToString(" · "),
                        style = NovaType.Label.copy(fontSize = 12.sp), color = Nova.TextFaint, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Icon(Icons.Outlined.Block, null, tint = Nova.TextFaint, modifier = Modifier.size(18.dp))
            }
        }
        if (pictures.isEmpty() && options.isNotEmpty() && onFindOnline != null) item { PanelRow(tr("Find another online"), tr("Malayalam, English and more"), Icons.Outlined.Search) { onFindOnline() } }
    }
}

/** Size, place and colour */
@Composable
private fun SubLookPanel(c: PlayerController, onAdjust: (Int) -> Unit) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(80); runCatching { first.requestFocus() } }
    val two = c.secondOn
    val how = tr("With the mouse or the arrow keys")
    val picture = remember(c.tracksVersion) { c.firstIsPicture() }
    PanelFrame(tr("Subtitle look"), tr("For every video on this device")) {
        if (picture) item { Text(tr("The first subtitle is made of pictures, so its look can't be changed."), style = NovaType.Label, color = Nova.Gold) }
        item { PanelRow(if (two) tr("Move and resize the first") else tr("Move and resize"), how, requester = first) { onAdjust(1) } }
        if (two) {
            item { PanelRow(tr("Move and resize the second"), how) { onAdjust(2) } }
            item { PanelRow(tr("Place"), if (SubLook.together) tr("Both together") else tr("Apart, one at the top")) { SubLook.toggleTogether() } }
        }
        item { PanelRow(if (two) tr("Colour of the first") else tr("Colour"), tr(SubLook.colours[SubLook.colour1].first)) { SubLook.nextColour(false) } }
        if (two) item { PanelRow(tr("Colour of the second"), tr(SubLook.colours[SubLook.colour2].first)) { SubLook.nextColour(true) } }
        item { PanelRow(tr("Back to normal"), tr("Size, place and colour")) { SubLook.reset() } }
    }
}

@Composable
private fun TrackPanel(
    c: PlayerController, type: Int, title: String, onDone: () -> Unit, onFindOnline: (() -> Unit)? = null,
    onPanel: (Panel) -> Unit = {},
) {
    val options = remember(c.tracksVersion, type) { c.tracks(type) }
    val first = remember { FocusRequester() }
    LaunchedEffect(type) { delay(80); runCatching { first.requestFocus() } }
    Column(
        Modifier
            .fillMaxHeight()
            .width(400.dp)
            .background(Brush.horizontalGradient(listOf(Nova.Bg.copy(alpha = 0.90f), Nova.Bg.copy(alpha = 0.98f))))
            .border(1.dp, Nova.Stroke)
            .padding(28.dp)
    ) {
        Text(title, style = NovaType.Title, color = Nova.Text)
        Spacer(Modifier.height(18.dp))
        if (options.isEmpty()) {
            Text(tr("No tracks available"), style = NovaType.Body, color = Nova.TextDim)
        }
        // A second one next to the first, and how they look: always there, so they can be found
        val subsOn = type == TRACK_TEXT && options.size > 1
        // (Above the list, so they're there however long it is)
        if (subsOn) {
            val now = remember(c.tracksVersion) { c.secondTracks().firstOrNull { it.selected }?.label }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f)) { PanelRow(tr("Second subtitle"), now ?: tr("Off")) { onPanel(Panel.SecondSub) } }
                Box(Modifier.weight(1f)) { PanelRow(tr("Appearance"), tr("Size, place, colour")) { onPanel(Panel.SubLook) } }
            }
            Spacer(Modifier.height(14.dp))
        }
        // Start at the chosen track, so the remote can land on it in a long list
        val listAt = androidx.compose.foundation.lazy.rememberLazyListState((options.indexOfFirst { it.selected } - 1).coerceAtLeast(0))
        LazyColumn(state = listAt, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // Missing your language? Search the internet (the server's OpenSubtitles plugin)
            if (onFindOnline != null) item {
                FocusSurface(
                    onClick = onFindOnline,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    focusedScale = 1.02f,
                    focusRequester = if (options.isEmpty()) first else null,
                ) { focused ->
                    Row(
                        Modifier.fillMaxWidth()
                            .background(if (focused) Nova.Cyan.copy(alpha = 0.20f) else Nova.Cyan.copy(alpha = 0.08f))
                            .border(1.dp, Nova.Cyan.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Outlined.Search, null, tint = Nova.Cyan, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(tr("Find subtitles online"), style = NovaType.Button, color = Nova.Text, maxLines = 1)
                            Text(tr("Malayalam, English and more"), style = NovaType.Label.copy(fontSize = 12.sp), color = Nova.TextDim, maxLines = 1)
                        }
                    }
                }
            }
            items(options.size) { i ->
                val o = options[i]
                FocusSurface(
                    onClick = { c.select(type, o); onDone() },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    focusedScale = 1.02f,
                    focusRequester = if (o.selected || (i == 0 && options.none { it.selected })) first else null,
                ) { focused ->
                    Row(
                        Modifier.fillMaxWidth()
                            .background(if (focused) Nova.Cyan.copy(alpha = 0.20f) else Color(0x14FFFFFF))
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f).widthIn(max = 300.dp)) {
                            Text(o.label, style = NovaType.Button, color = Nova.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (o.detail.isNotEmpty()) Text(o.detail, style = NovaType.Label.copy(fontSize = 12.sp), color = Nova.TextDim, maxLines = 1)
                        }
                        if (o.selected) Icon(Icons.Outlined.Check, null, tint = Nova.Cyan)
                    }
                }
            }
        }
    }
}

private val subLanguages = org.phoenicx.nova.data.RemoteSubs.languages

/** Search the server's subtitle providers, pick one, and it's downloaded and switched on */
@Composable
private fun SubSearchPanel(c: PlayerController, second: Boolean = false, onDone: () -> Unit) {
    var lang by remember { mutableStateOf<Pair<String, String>?>(null) }
    var results by remember { mutableStateOf<List<org.phoenicx.nova.data.RemoteSubs.Result>?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val first = remember { FocusRequester() }
    LaunchedEffect(lang, results) { delay(100); runCatching { first.requestFocus() } }
    BackHandler {
        if (lang != null && !busy) { lang = null; results = null; message = null } else if (!busy) onDone()
    }
    Column(
        Modifier
            .fillMaxHeight()
            .width(440.dp)
            .background(Brush.horizontalGradient(listOf(Nova.Bg.copy(alpha = 0.92f), Nova.Bg.copy(alpha = 0.99f))))
            .border(1.dp, Nova.Stroke)
            .padding(28.dp)
    ) {
        Text(if (lang == null) tr("Find subtitles") else tr("{0} subtitles", org.phoenicx.nova.i18n.I18n.spoken(lang!!.second)), style = NovaType.Title, color = Nova.Text)
        Spacer(Modifier.height(6.dp))
        Text(
            if (lang == null) tr("Pick a language") else tr("Best matches first"),
            style = NovaType.Label, color = Nova.TextDim,
        )
        Spacer(Modifier.height(16.dp))
        message?.let {
            Text(it, style = NovaType.Body, color = Nova.Gold)
            Spacer(Modifier.height(12.dp))
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (lang == null) {
                items(subLanguages.size) { i ->
                    val l = subLanguages[i]
                    SubRow(org.phoenicx.nova.i18n.I18n.spoken(l.second), "", if (i == 0) first else null) {
                        lang = l; results = null; message = null
                        scope.launch {
                            val (list, err) = c.searchSubtitles(l.first)
                            results = list
                            message = err ?: if (list.isEmpty()) tr("No {0} subtitles found for this video. (Your server needs the OpenSubtitles plugin.)", org.phoenicx.nova.i18n.I18n.spoken(l.second)) else null
                        }
                    }
                }
            } else if (results == null) {
                item { Text(tr("Searching…"), style = NovaType.Body, color = Nova.TextDim) }
            } else {
                val list = results!!
                items(list.size) { i ->
                    val r = list[i]
                    SubRow(r.name, r.detail, if (i == 0) first else null) {
                        if (busy) return@SubRow
                        busy = true; message = tr("Downloading to your server…")
                        scope.launch {
                            val err = c.downloadSubtitle(r, asSecond = second)
                            busy = false
                            if (err == null) onDone() else message = err
                        }
                    }
                }
                item {
                    SubRow(tr("Other language"), "", if (list.isEmpty()) first else null) { lang = null; results = null; message = null }
                }
            }
        }
    }
}

@Composable
private fun SubRow(title: String, detail: String, requester: FocusRequester?, onClick: () -> Unit) {
    FocusSurface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        focusedScale = 1.02f,
        focusRequester = requester,
    ) { focused ->
        Column(
            Modifier.fillMaxWidth()
                .background(if (focused) Nova.Cyan.copy(alpha = 0.20f) else Color(0x14FFFFFF))
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Text(title, style = NovaType.Button, color = Nova.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (detail.isNotEmpty()) Text(detail, style = NovaType.Label.copy(fontSize = 12.sp), color = Nova.TextDim, maxLines = 1)
        }
    }
}

private val speeds = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)

private fun speedLabel(v: Float): String =
    if (v == 1f) tr("Normal (1x)") else (if (v % 1f == 0f) "${v.toInt()}x" else "${v}x")

@Composable
private fun SpeedPanel(c: PlayerController, onDone: () -> Unit) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(80); runCatching { first.requestFocus() } }
    Column(
        Modifier
            .fillMaxHeight()
            .width(360.dp)
            .background(Brush.horizontalGradient(listOf(Nova.Bg.copy(alpha = 0.90f), Nova.Bg.copy(alpha = 0.98f))))
            .border(1.dp, Nova.Stroke)
            .padding(28.dp)
    ) {
        Text(tr("Playback speed"), style = NovaType.Title, color = Nova.Text)
        Spacer(Modifier.height(18.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(speeds.size) { i ->
                val v = speeds[i]
                val selected = v == c.speed
                FocusSurface(
                    onClick = { c.changeSpeed(v); onDone() },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    focusedScale = 1.02f,
                    focusRequester = if (selected) first else null,
                ) { focused ->
                    Row(
                        Modifier.fillMaxWidth()
                            .background(if (focused) Nova.Cyan.copy(alpha = 0.20f) else Color(0x14FFFFFF))
                            .padding(horizontal = 16.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(speedLabel(v), style = NovaType.Button, color = Nova.Text, modifier = Modifier.weight(1f))
                        if (selected) Icon(Icons.Outlined.Check, null, tint = Nova.Cyan)
                    }
                }
            }
        }
    }
}

@Composable
internal fun BoxScope.SwipeIndicator(g: Levels) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(g.changedAt) {
        if (g.changedAt == 0L) return@LaunchedEffect
        visible = true
        delay(900)
        visible = false
    }
    val kind = g.kind ?: return
    androidx.compose.animation.AnimatedVisibility(
        visible,
        modifier = Modifier.align(if (kind == "volume") Alignment.CenterEnd else Alignment.CenterStart).padding(horizontal = 56.dp),
        enter = fadeIn(), exit = fadeOut(),
    ) {
        Column(
            Modifier.background(Nova.BgDeep.copy(alpha = 0.75f), RoundedCornerShape(24.dp)).padding(horizontal = 14.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                if (kind == "volume") (if (g.level <= 0f) Icons.AutoMirrored.Outlined.VolumeOff else Icons.AutoMirrored.Outlined.VolumeUp) else Icons.Outlined.LightMode,
                null, tint = Color.White, modifier = Modifier.size(26.dp),
            )
            Spacer(Modifier.height(10.dp))
            Box(Modifier.width(8.dp).height(140.dp).clip(RoundedCornerShape(4.dp)).background(Color(0x40FFFFFF)), contentAlignment = Alignment.BottomCenter) {
                Box(Modifier.fillMaxWidth().fillMaxHeight(g.level.coerceIn(0f, 1f)).background(Nova.AccentBrush))
            }
            Spacer(Modifier.height(10.dp))
            Text("${(g.level * 100).toInt()}", style = NovaType.Label, color = Color.White)
        }
    }
}

/** Remote: hold OK (or press Menu) for these */
@Composable
private fun QuickPanel(c: PlayerController, showInfo: Boolean, onPick: (Panel) -> Unit, onInfo: () -> Unit, onDone: () -> Unit) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(80); runCatching { first.requestFocus() } }
    val rows = buildList<Triple<ImageVector, String, () -> Unit>> {
        add(Triple(Icons.Outlined.ClosedCaption, tr("Subtitles")) { onPick(Panel.Subtitles) })
        add(Triple(Icons.Outlined.SurroundSound, tr("Audio")) { onPick(Panel.Audio) })
        add(Triple(Icons.Outlined.Speed, tr("Speed ·") + " " + speedLabel(c.speed)) { onPick(Panel.Speed) })
        add(Triple(Icons.Outlined.AspectRatio, tr("Screen size ·") + " " + c.videoFitLabel) { c.cycleFit() })
        if (c.nextEpisode != null) add(Triple(Icons.Filled.SkipNext, tr("Next episode")) { onDone(); c.playNext() })
        add(Triple(Icons.Outlined.Groups, if (org.phoenicx.nova.syncplay.SyncPlay.group.value != null) tr("Watch together · in a group") else tr("Watch together")) {
            onDone()
            org.phoenicx.nova.syncplay.SyncPlay.sheet.value = org.phoenicx.nova.syncplay.SyncPlay.SheetRequest(c.item)
        })
        add(Triple(Icons.Outlined.Info, if (showInfo) tr("Hide info") else tr("Info")) { onInfo() })
    }
    Column(
        Modifier
            .fillMaxHeight()
            .width(360.dp)
            .background(Brush.horizontalGradient(listOf(Nova.Bg.copy(alpha = 0.90f), Nova.Bg.copy(alpha = 0.98f))))
            .border(1.dp, Nova.Stroke)
            .padding(28.dp)
    ) {
        Text(tr("Quick options"), style = NovaType.Title, color = Nova.Text)
        Spacer(Modifier.height(18.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(rows.size) { i ->
                val (icon, label, action) = rows[i]
                FocusSurface(
                    onClick = action,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    focusedScale = 1.02f,
                    focusRequester = if (i == 0) first else null,
                ) { focused ->
                    Row(
                        Modifier.fillMaxWidth()
                            .background(if (focused) Nova.Cyan.copy(alpha = 0.20f) else Color(0x14FFFFFF))
                            .padding(horizontal = 16.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(icon, null, tint = Color.White, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(14.dp))
                        Text(label, style = NovaType.Button, color = Nova.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

/** The mouse is over the controls: keep them showing */
internal fun Modifier.hoverControls(on: (Boolean) -> Unit): Modifier = this
    .onPointerEvent(PointerEventType.Enter) { on(true) }
    .onPointerEvent(PointerEventType.Exit) { on(false) }
