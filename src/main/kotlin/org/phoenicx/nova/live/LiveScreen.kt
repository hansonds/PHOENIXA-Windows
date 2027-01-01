package org.phoenicx.nova.live

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.Block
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
import androidx.compose.material.icons.outlined.WarningAmber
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.phoenicx.nova.NovaApp
import org.phoenicx.nova.data.Item
import org.phoenicx.nova.i18n.tr
import org.phoenicx.nova.platform.BackHandler
import org.phoenicx.nova.platform.Toast
import org.phoenicx.nova.player.Levels
import org.phoenicx.nova.player.PanelRow
import org.phoenicx.nova.player.PlayButton
import org.phoenicx.nova.player.PlayerHost
import org.phoenicx.nova.player.RoundIcon
import org.phoenicx.nova.player.SwipeIndicator
import org.phoenicx.nova.player.TRACK_AUDIO
import org.phoenicx.nova.player.TRACK_TEXT
import org.phoenicx.nova.player.hiddenPointer
import org.phoenicx.nova.player.hoverControls
import org.phoenicx.nova.ui.components.FocusSurface
import org.phoenicx.nova.ui.components.NovaButton
import org.phoenicx.nova.ui.components.NovaLoader
import org.phoenicx.nova.ui.components.formatTime
import org.phoenicx.nova.ui.screens.TitleOrLogo
import org.phoenicx.nova.ui.theme.Nova
import org.phoenicx.nova.ui.theme.NovaType

private enum class Side { None, Channels, Sound, Words }

/** (For the developer self-test: opens a side list) */
internal object LiveTest { var side by mutableStateOf<Int?>(null) }

/**
 * The player for live channels: the same look as PHOENIXA's film player, with buttons for the channels.
 *
 * Mouse: move to show the controls, click to pause / play, double-click for full screen, scroll for volume, right-click for the list.
 * Keyboard and the phone's remote: ▲ ▼ (Page up / down) the channel before / after, ◀ the channel list, ▶ or OK the buttons,
 * Space pause, M mute, + - volume, F / F11 full screen, A sound, S subtitles, I info, Esc back.
 */
@Composable
fun LiveScreen(p: LivePlayer, onExit: () -> Unit, onToggleFullscreen: () -> Unit, isFullscreen: () -> Boolean) {
    var overlay by remember { mutableStateOf(true) }
    var side by remember { mutableStateOf(Side.None) }
    var info by remember { mutableStateOf(false) }
    var over by remember { mutableStateOf(false) }
    var lastInput by remember { mutableLongStateOf(0L) }
    var lastClick by remember { mutableLongStateOf(0L) }
    val root = remember { FocusRequester() }
    val play = remember { FocusRequester() }
    val retry = remember { FocusRequester() }
    var rootHas by remember { mutableStateOf(false) }
    var anyHas by remember { mutableStateOf(false) }
    val levels = remember { Levels() }
    val trouble = p.trouble
    val fullscreen = isFullscreen()
    LaunchedEffect(LiveTest.side) { LiveTest.side?.let { side = Side.entries[it] } }
    fun touched() { lastInput = System.currentTimeMillis() }
    fun focusNow() {
        val t = when { side != Side.None -> null; trouble != null -> retry; overlay -> play; else -> root } ?: return
        runCatching { t.requestFocus() }.onFailure { runCatching { root.requestFocus() } }
    }
    fun loud(v: Int) { p.changeVolume(v); levels.show("volume", p.volume / 100f) }
    fun mute() { p.toggleMute(); levels.show("volume", if (p.muted) 0f else p.volume / 100f) }
    fun size() { p.cycleFit(); Toast.show(p.fitLabel) }
    LaunchedEffect(p.paused, trouble) { PlayerHost.keepAwake(!p.paused && trouble == null) }
    LaunchedEffect(overlay, side, trouble) { delay(70); focusNow() }
    LaunchedEffect(anyHas) { if (!anyHas) { delay(150); if (!anyHas) focusNow() } }
    LaunchedEffect(overlay, lastInput, p.paused, side, info, over) { if (overlay && !p.paused && side == Side.None && !info && !over) { delay(4000); overlay = false } }
    // The channel's name for a moment, when it changes
    var card by remember { mutableStateOf(true) }
    LaunchedEffect(p.index, p.started) { card = true; delay(if (p.started) 3000 else 60_000); card = false }

    BackHandler {
        when {
            side != Side.None -> side = Side.None
            info -> info = false
            PlayerHost.escLeavesFullscreen() -> {}
            else -> onExit()
        }
    }

    // Every key goes through here: the player window hands them over whatever has the keyboard focus
    val keys: (androidx.compose.ui.input.key.KeyEvent) -> Boolean = keys@{ e ->
        if (e.type != KeyEventType.KeyDown) return@keys false
        touched()
        val ok = e.key == Key.DirectionCenter || e.key == Key.Enter || e.key == Key.NumPadEnter
        when (e.key) {
            Key.PageUp -> { p.step(-1); return@keys true }
            Key.PageDown -> { p.step(1); return@keys true }
            Key.MediaNext -> { p.step(1); return@keys true }
            Key.MediaPrevious -> { p.step(-1); return@keys true }
            Key.Spacebar, Key.K, Key.MediaPlayPause -> { p.toggle(); overlay = true; return@keys true }
            Key.M -> { mute(); return@keys true }
            Key.F -> { onToggleFullscreen(); return@keys true }
            Key.Z -> { size(); return@keys true }
            Key.Plus, Key.Equals, Key.NumPadAdd -> { loud(p.volume + 5); return@keys true }
            Key.Minus, Key.NumPadSubtract -> { loud(p.volume - 5); return@keys true }
            Key.I -> { info = !info; return@keys true }
            Key.S, Key.C -> { side = Side.Words; return@keys true }
            Key.A -> { side = Side.Sound; return@keys true }
            else -> {}
        }
        if (side != Side.None) return@keys false
        if (overlay && trouble == null) {
            if (rootHas) { focusNow(); return@keys true }
            return@keys false
        }
        when {
            e.key == Key.DirectionUp -> { p.step(-1); true }
            e.key == Key.DirectionDown -> { p.step(1); true }
            trouble != null -> false
            e.key == Key.DirectionLeft -> { side = Side.Channels; true }
            e.key == Key.DirectionRight || ok -> { overlay = true; true }
            else -> false
        }
    }
    PlayerHost.keyHandler = keys
    PlayerHost.mediaButton = { b ->
        touched()
        when (b) {
            "PlayPause" -> { p.toggle(); overlay = true }
            "Pause" -> { p.pause(); overlay = true }
            "Unpause" -> { p.resume(); overlay = true }
            "NextTrack", "FastForward" -> p.step(1)
            "PreviousTrack", "Rewind" -> p.step(-1)
        }
    }
    DisposableEffect(Unit) { onDispose { PlayerHost.keyHandler = null; PlayerHost.mediaButton = null; PlayerHost.keepAwake(false) } }

    Box(
        // Almost see-through: the video window below shows, but the mouse still lands here
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.004f))
            .pointerHoverIcon(if (!overlay && side == Side.None && trouble == null) hiddenPointer else PointerIcon.Default)
            .onPointerEvent(PointerEventType.Move) { touched(); if (!overlay) overlay = true }
            .onPointerEvent(PointerEventType.Scroll) { e ->
                val dy = e.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                if (dy != 0f && side == Side.None) loud(p.volume + if (dy < 0) 5 else -5)
            }
            .onPointerEvent(PointerEventType.Press) { e -> touched(); if (e.buttons.isSecondaryPressed && trouble == null) side = if (side == Side.Channels) Side.None else Side.Channels }
            .onFocusChanged { rootHas = it.isFocused; anyHas = it.hasFocus }.focusRequester(root).focusable(),
    ) {
        Box(Modifier.fillMaxSize().pointerInput(Unit) {
            detectTapGestures {
                touched()
                when {
                    side != Side.None -> side = Side.None
                    info -> info = false
                    p.trouble != null -> {}
                    // The second click of a double-click takes the pause back and changes full screen
                    System.currentTimeMillis() - lastClick < 320 -> { lastClick = 0L; p.toggle(); onToggleFullscreen() }
                    else -> { lastClick = System.currentTimeMillis(); p.toggle(); overlay = true }
                }
            }
        })
        SwipeIndicator(levels)

        // (Until the first picture nothing of the channel before may show)
        if (!p.started) Box(Modifier.fillMaxSize().background(Color.Black))
        var slow by remember { mutableStateOf(false) }
        val busy = p.buffering && trouble == null && !p.paused
        LaunchedEffect(busy, p.index) { slow = false; if (busy) { delay(400); slow = true } }
        if (slow) {
            Box(Modifier.align(Alignment.Center).size(90.dp)) { NovaLoader() }
            if (p.reconnecting) Pill(tr("Connection lost · reconnecting…"), Modifier.align(Alignment.Center).padding(top = 130.dp))
        }

        AnimatedVisibility(overlay && trouble == null, enter = fadeIn(tween(250)), exit = fadeOut(tween(400))) {
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
                0f to Nova.BgDeep.copy(alpha = 0.80f), 0.3f to Nova.BgDeep.copy(alpha = 0.15f), 0.55f to Nova.BgDeep.copy(alpha = 0.15f), 1f to Nova.BgDeep.copy(alpha = 0.95f)))) {
                Row(Modifier.padding(start = 48.dp, top = 32.dp).hoverControls { over = it }, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    RoundIcon(Icons.AutoMirrored.Outlined.ArrowBack, tr("Back") + " (Esc)") { onExit() }
                    Spacer(Modifier.width(6.dp))
                    RoundIcon(Icons.AutoMirrored.Outlined.FormatListBulleted, tr("Channels")) { side = Side.Channels }
                    RoundIcon(Icons.Outlined.ClosedCaption, tr("Subtitles")) { side = Side.Words }
                    RoundIcon(Icons.Outlined.SurroundSound, tr("Audio")) { side = Side.Sound }
                    RoundIcon(Icons.Outlined.AspectRatio, tr("Screen size"), active = p.fit != 0) { touched(); size() }
                    RoundIcon(Icons.Outlined.Info, tr("Info"), active = info) { info = !info }
                }
                Row(Modifier.align(Alignment.TopEnd).padding(top = 32.dp, end = 48.dp).hoverControls { over = it }, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    RoundIcon(if (p.muted || p.volume == 0) Icons.AutoMirrored.Outlined.VolumeOff else Icons.AutoMirrored.Outlined.VolumeUp, tr("Mute") + " (M)", active = p.muted) { mute() }
                    RoundIcon(if (fullscreen) Icons.Outlined.FullscreenExit else Icons.Outlined.Fullscreen, tr("Full screen") + " (F)") { onToggleFullscreen() }
                }
                Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = 48.dp, vertical = 28.dp)) {
                    ChannelCard(p)
                    Spacer(Modifier.height(16.dp))
                    Row(Modifier.fillMaxWidth().hoverControls { over = it }, horizontalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                        if (p.channels.size > 1) RoundIcon(Icons.Filled.SkipPrevious, tr("Previous channel"), size = 52) { touched(); p.step(-1) }
                        PlayButton(!p.paused, play) { touched(); p.toggle() }
                        if (p.channels.size > 1) RoundIcon(Icons.Filled.SkipNext, tr("Next channel"), size = 52) { touched(); p.step(1) }
                    }
                }
            }
        }
        // Changing channels without the buttons: only the name
        AnimatedVisibility(card && !overlay && trouble == null, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.BottomStart)) {
            Box(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Nova.BgDeep.copy(alpha = 0.9f)))).padding(start = 48.dp, end = 48.dp, top = 60.dp, bottom = 28.dp)) { ChannelCard(p) }
        }

        if (info && trouble == null) {
            Column(Modifier.align(Alignment.TopEnd).padding(top = 90.dp, end = 48.dp).background(Nova.BgDeep.copy(alpha = 0.8f), RoundedCornerShape(16.dp)).border(1.dp, Nova.Stroke, RoundedCornerShape(16.dp)).padding(16.dp)) {
                Text(p.channel.name, style = NovaType.Button, color = Nova.Text)
                (p.facts.ifEmpty { listOf(tr("Loading…")) }).forEach { Text(it, style = NovaType.Label, color = Nova.TextDim) }
            }
        }

        var hint by remember { mutableStateOf<String?>(null) }
        LaunchedEffect(p.hint, p.index) { hint = null; p.hint?.let { (at, s) -> if (System.nanoTime() / 1_000_000 - at < 1500) { hint = s; delay(9000); hint = null } } }
        hint?.let { Pill(it, Modifier.align(Alignment.TopCenter).padding(top = 40.dp)) }

        trouble?.let { t ->
            Column(
                Modifier.align(Alignment.Center).padding(24.dp).widthIn(max = 560.dp).background(Nova.Bg.copy(alpha = 0.92f), RoundedCornerShape(22.dp)).border(1.dp, Nova.Stroke, RoundedCornerShape(22.dp)).padding(26.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(p.channel.name, style = NovaType.Label, color = Nova.Cyan, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(t.title, style = NovaType.Title, color = Nova.Text, textAlign = TextAlign.Center)
                Spacer(Modifier.height(8.dp))
                Text(t.text, style = NovaType.Body, color = Nova.TextDim, textAlign = TextAlign.Center)
                if (t.detail.isNotEmpty()) Text(t.detail, style = NovaType.Label, color = Nova.TextFaint)
                Spacer(Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    NovaButton(tr("Try again"), primary = true, focusRequester = retry, compact = true) { p.retry() }
                    if (p.channels.size > 1) NovaButton(tr("Next channel"), Icons.Filled.SkipNext, compact = true) { p.step(1) }
                    NovaButton(tr("Go back"), compact = true) { onExit() }
                }
            }
        }

        AnimatedVisibility(side != Side.None, enter = slideInHorizontally { it } + fadeIn(), exit = slideOutHorizontally { it } + fadeOut(), modifier = Modifier.align(Alignment.CenterEnd)) {
            // (While it slides away it keeps what it showed)
            val shown = remember { side }
            @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
            Box(Modifier.focusProperties { exit = { if (side != Side.None) FocusRequester.Cancel else FocusRequester.Default } }.focusGroup()) {
                when (shown) {
                    Side.Channels -> ChannelPanel(p) { i -> side = Side.None; overlay = false; if (i != p.index) p.go(i) }
                    Side.Sound -> TrackSide(p, TRACK_AUDIO) { side = Side.None }
                    Side.Words -> TrackSide(p, TRACK_TEXT) { side = Side.None }
                    Side.None -> {}
                }
            }
        }
    }
}

@Composable
private fun Pill(text: String, modifier: Modifier) = Text(
    text, style = NovaType.Label, color = Color.White, textAlign = TextAlign.Center,
    modifier = modifier.background(Nova.BgDeep.copy(alpha = 0.78f), RoundedCornerShape(16.dp)).padding(horizontal = 16.dp, vertical = 8.dp),
)

/** Logo, name, group and "LIVE" */
@Composable
private fun ChannelCard(p: LivePlayer) {
    val c = p.channel
    Row(verticalAlignment = Alignment.CenterVertically) {
        ChannelLogo(c, Modifier.width(84.dp).height(56.dp).clip(RoundedCornerShape(12.dp)).background(Color(0x26FFFFFF)).padding(6.dp))
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(c.name, style = NovaType.Title, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(if (p.paused || !p.started) Nova.TextFaint else Color(0xFFFF4D4D)))
                Spacer(Modifier.width(7.dp))
                Text(listOfNotNull(tr("LIVE"), c.now, c.group, "${p.index + 1} / ${p.channels.size}").joinToString("  ·  "), style = NovaType.Label, color = Nova.TextDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun SideFrame(title: String, detail: String, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxHeight().width(400.dp).background(Brush.horizontalGradient(listOf(Nova.Bg.copy(alpha = 0.90f), Nova.Bg.copy(alpha = 0.98f)))).border(1.dp, Nova.Stroke)
            // (A tap between two lines mustn't reach the film behind)
            .pointerInput(Unit) { detectTapGestures { } }.padding(horizontal = 24.dp, vertical = 22.dp),
    ) {
        Text(title, style = NovaType.Title, color = Nova.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (detail.isNotEmpty()) Text(detail, style = NovaType.Label, color = Nova.TextDim)
        Spacer(Modifier.height(14.dp))
        content()
    }
}

@Composable
private fun ChannelPanel(p: LivePlayer, onPick: (Int) -> Unit) {
    val list = rememberLazyListState((p.index - 2).coerceAtLeast(0))
    val here = remember { FocusRequester() }
    val start = remember { p.index }
    LaunchedEffect(Unit) { repeat(6) { delay(80); if (runCatching { here.requestFocus() }.isSuccess) return@LaunchedEffect } }
    SideFrame(p.channel.group, channelCount(p.channels.size)) {
        LazyColumn(state = list, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(p.channels.size) { i ->
                val c = p.channels[i]
                FocusSurface(onClick = { onPick(i) }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), focusedScale = 1.02f, focusRequester = if (i == start) here else null) { focused ->
                    Row(Modifier.fillMaxWidth().background(if (focused) Nova.Cyan.copy(alpha = 0.20f) else Color(0x14FFFFFF)).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        ChannelLogo(c, Modifier.width(54.dp).height(36.dp))
                        Spacer(Modifier.width(12.dp))
                        Text(c.name, style = NovaType.Button, color = if (i == p.index) Nova.Cyan else Nova.Text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        if (i == p.index) Icon(Icons.Outlined.Check, null, tint = Nova.Cyan)
                    }
                }
            }
        }
    }
}

@Composable
private fun TrackSide(p: LivePlayer, type: Int, onDone: () -> Unit) {
    val options = remember(p.tracksTick, p.index) { p.options(type) }
    val here = remember { FocusRequester() }
    LaunchedEffect(options.size) { repeat(6) { delay(80); if (runCatching { here.requestFocus() }.isSuccess) return@LaunchedEffect } }
    val at = options.indexOfFirst { it.selected }.coerceAtLeast(0)
    SideFrame(if (type == TRACK_AUDIO) tr("Audio") else tr("Subtitles"), "") {
        if (type == TRACK_TEXT && options.size == 1) Text(tr("This channel has no subtitles"), style = NovaType.Label, color = Nova.TextDim, modifier = Modifier.padding(bottom = 12.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (options.isEmpty()) item { PanelRow(tr("Loading…"), requester = here) { onDone() } }
            items(options.size) { i -> val o = options[i]; PanelRow(o.name, o.detail, selected = o.selected, requester = if (i == at) here else null) { p.choose(type, o); onDone() } }
        }
    }
}
