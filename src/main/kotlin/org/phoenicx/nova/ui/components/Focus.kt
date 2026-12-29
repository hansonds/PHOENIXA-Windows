package org.phoenicx.nova.ui.components

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.hoverable
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.composed
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.phoenicx.nova.ui.theme.Nova

/** Android's OvershootInterpolator(1.6) as a Compose easing */
private val OvershootEasing = androidx.compose.animation.core.Easing { t ->
    val u = t - 1f
    u * u * ((1.6f + 1f) * u + 1.6f) + 1f
}

/**
 * A remote-friendly focusable surface. When focused it lifts up smoothly (a gentle spring) and gets a
 * glassy look: a soft frosted sheen, a thin bright edge and a light glare that sweeps across once,
 * a bit like Apple TV. DPAD-center / Enter triggers onClick.
 * decorate = false: only the lift (for things that draw their own highlight, like the top bar).
 */
@Composable
fun FocusSurface(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(14.dp),
    focusedScale: Float = 1.10f,
    borderWidth: Dp = 2.5.dp,
    glow: Boolean = true,
    focusRequester: FocusRequester? = null,
    onFocused: (() -> Unit)? = null,
    decorate: Boolean = true,
    content: @Composable BoxScope.(focused: Boolean) -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val keyFocused by interaction.collectIsFocusedAsState()
    val pressed by interaction.collectIsPressedAsState()
    val hovered by interaction.collectIsHoveredAsState()
    // TV: highlight follows the remote's focus. Phone: highlight while the finger is down.
    // Windows: the card under the mouse pointer, or (after an arrow key) the keyboard's highlight.
    val desktop = org.phoenicx.nova.NovaApp.instance.isDesktop
    val tv = org.phoenicx.nova.NovaApp.instance.isTv || desktop
    val isFocused = if (desktop) (if (InputMode.keyboard) keyFocused else hovered) else keyFocused
    val focused = if (tv) isFocused else pressed
    // Highlighted: grows in 260 ms with a small overshoot (tension 1.6); back to normal in 180 ms, no overshoot
    val scale by animateFloatAsState(
        if (focused) focusedScale else 1f,
        if (focused) tween(260, easing = OvershootEasing) else tween(180, easing = FastOutSlowInEasing), label = "scale",
    )
    // 0..1: how much of the glass effect is showing (fades in and out)
    val glass by animateFloatAsState(if (focused) 1f else 0f, tween(220, easing = FastOutSlowInEasing), label = "glass")
    // The glare that sweeps across once each time it gets focus
    val glare = remember { androidx.compose.animation.core.Animatable(-1f) }
    // TV main screens: one shared glass pane glides to whatever is highlighted (drawn on top of the screen)
    val shared = LocalGlass.current
    val useShared = tv && decorate && shared != null
    val token = remember { Any() }
    // Where this card is on screen (kept up to date, so the glass knows where to go the moment it's highlighted)
    val lastBounds = remember { arrayOfNulls<androidx.compose.ui.geometry.Rect>(1) }
    LaunchedEffect(isFocused) {
        if (isFocused) {
            InputMode.lit = token
            onFocused?.invoke()
            if (useShared) {
                val known = lastBounds[0]
                shared!!.claim(token, shape, focusedScale, placed = known != null)
                known?.let { shared.update(token, it) }
            }
            else if (tv && decorate) { glare.snapTo(-0.6f); glare.animateTo(1.6f, tween(750, easing = FastOutSlowInEasing)) }
        } else { if (InputMode.lit === token) InputMode.lit = null; if (useShared) shared!!.release(token) }
    }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { if (InputMode.lit === token) InputMode.lit = null; shared?.release(token, gone = true) } }

    Box(
        modifier
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .then(
                if (useShared) Modifier.onGloballyPositioned { c ->
                    val b = c.boundsInRoot()
                    lastBounds[0] = b
                    if (isFocused) shared!!.update(token, b)
                }
                else Modifier
            )
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(shape)
            .then(if (desktop) Modifier.hoverable(interaction).pointerHoverIcon(androidx.compose.ui.input.pointer.PointerIcon.Hand) else Modifier)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .then(
                if (!decorate || useShared) Modifier else Modifier.drawWithContent {
                    drawContent()
                    if (glass > 0f) {
                        // Frosted sheen: brighter at the top, fading down
                        drawRect(
                            androidx.compose.ui.graphics.Brush.verticalGradient(
                                0f to Color.White.copy(alpha = 0.16f * glass),
                                0.5f to Color.White.copy(alpha = 0.05f * glass),
                                1f to Color.White.copy(alpha = 0.02f * glass),
                            )
                        )
                        // Light glare passing across
                        val w = size.width
                        val x = glare.value * w
                        drawRect(
                            androidx.compose.ui.graphics.Brush.linearGradient(
                                listOf(Color.Transparent, Color.White.copy(alpha = 0.16f * glass), Color.Transparent),
                                start = androidx.compose.ui.geometry.Offset(x - w * 0.35f, 0f),
                                end = androidx.compose.ui.geometry.Offset(x + w * 0.05f, size.height),
                            )
                        )
                    }
                }
            )
            .then(
                // Thin bright glass edge
                if (decorate && !useShared && borderWidth > 0.dp && glass > 0.01f)
                    Modifier.border(
                        (borderWidth.value.coerceAtMost(2f)).dp,
                        androidx.compose.ui.graphics.Brush.verticalGradient(
                            listOf(Color.White.copy(alpha = 0.85f * glass), Nova.Cyan.copy(alpha = 0.55f * glass), Color.White.copy(alpha = 0.25f * glass))
                        ),
                        shape,
                    )
                else Modifier
            )
    ) {
        content(focused)
    }
}

/**
 * Calm, remote-friendly scrolling: the list only moves when the focused item would be
 * off-screen, and then just far enough to show it with a margin. Short and snappy.
 */
@OptIn(ExperimentalFoundationApi::class)
fun edgeSpec(startMarginPx: Float, endMarginPx: Float) = object : BringIntoViewSpec {
    // A soft, flowing glide (no bounce) instead of a quick 0.16 s jump. A spring also keeps its speed when
    // the next press arrives mid-way, so holding an arrow key slides the row in one smooth motion.
    override val scrollAnimationSpec: AnimationSpec<Float> = androidx.compose.animation.core.spring(
        dampingRatio = 1f, stiffness = 150f,
    )
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
        val start = startMarginPx
        val end = containerSize - endMarginPx
        return when {
            offset < start -> offset - start
            offset + size > end -> (offset + size) - end
            else -> 0f
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun EdgeScroll(startMargin: Dp, endMargin: Dp, content: @Composable () -> Unit) {
    val d = androidx.compose.ui.platform.LocalDensity.current
    val sPx = with(d) { startMargin.toPx() }
    val ePx = with(d) { endMargin.toPx() }
    val spec = remember(sPx, ePx) { edgeSpec(sPx, ePx) }
    CompositionLocalProvider(LocalBringIntoViewSpec provides spec) { content() }
}

/**
 * Grids on TV: pressing ▶ on the last tile of a row goes on to the first tile of the next row,
 * and ◀ on the first tile goes back to the end of the row above (like reading a page).
 */
fun Modifier.wrapRowFocus(): Modifier = this.composed {
    val fm = androidx.compose.ui.platform.LocalFocusManager.current
    // Whether the highlight is still on one of this grid's tiles
    val inside = remember { booleanArrayOf(false) }
    Modifier.onFocusChanged { inside[0] = it.hasFocus }.onPreviewKeyEvent { e ->
        if (e.type != androidx.compose.ui.input.key.KeyEventType.KeyDown) return@onPreviewKeyEvent false
        when (e.key) {
            // Always the next tile in reading order (looking "to the right" could jump up to the sort buttons).
            // On the very last tile, stay there instead of jumping back up to the top bar.
            androidx.compose.ui.input.key.Key.DirectionRight -> {
                if (fm.moveFocus(androidx.compose.ui.focus.FocusDirection.Next) && !inside[0]) {
                    fm.moveFocus(androidx.compose.ui.focus.FocusDirection.Previous)
                }
                true
            }
            androidx.compose.ui.input.key.Key.DirectionLeft ->
                if (fm.moveFocus(androidx.compose.ui.focus.FocusDirection.Left)) true
                else fm.moveFocus(androidx.compose.ui.focus.FocusDirection.Previous)
            else -> false
        }
    }
}

/**
 * For a box that keeps the remote's highlight inside: Compose counts Back as "leave this box" and the
 * box would swallow it. Here Back goes straight to whatever handles Back on this page.
 */
fun Modifier.backStillWorks(): Modifier = this   // (Windows: Esc goes to the newest BackHandler before any box sees it)

/**
 * TV: which tile of a grid gets the highlight when a page opens (the first one) or when you come
 * Back to it (the one you opened). Pages opened from the top bar keep the highlight on the top bar.
 */
class GridFocus(private val save: (Int) -> Unit, val target: Int) {
    val requester = FocusRequester()
    /** The requester for tile [i] (only the tile to highlight gets one) */
    fun req(i: Int): FocusRequester? = if (i == target) requester else null
    /** Call when tile [i] gets the highlight, so Back can return to it */
    fun focused(i: Int) = save(i)
}

@Composable
fun rememberGridFocus(nav: org.phoenicx.nova.ui.Navigator, key: String, firstOnOpen: Boolean = true): GridFocus {
    val fromNav = remember { nav.focusNavOnEnter }
    return remember(key) {
        if (fromNav) nav.gridPos.remove(key)
        val saved = nav.gridPos[key]
        GridFocus({ nav.gridPos[key] = it }, when {
            fromNav -> -1
            saved != null -> saved
            firstOnOpen -> 0
            else -> -1
        })
    }
}

/** Highlights the chosen tile once the grid has its items ([scrollTo] brings it on screen first) */
@Composable
fun GridFocusEffect(gf: GridFocus, ready: Boolean, scrollTo: suspend (Int) -> Unit = {}) {
    var done by remember { mutableStateOf(false) }
    LaunchedEffect(ready) {
        if (!ready || done || gf.target < 0) return@LaunchedEffect
        done = true
        runCatching { scrollTo(gf.target) }
        repeat(5) {
            delay(80)
            if (runCatching { gf.requester.requestFocus() }.isSuccess) return@LaunchedEffect
        }
    }
}


/**
 * Windows: whether the keyboard (arrow keys, Tab) or the mouse was used last. The highlight follows
 * whichever it was, so the mouse and the keyboard never show two highlights at once.
 */
object InputMode {
    private var lastAt: java.awt.Point? = null
    /** The mouse was really moved (Windows also reports a move when only the window or the page under it has changed) */
    fun moved(at: java.awt.Point) {
        val l = lastAt
        if (l != null && l.distance(at) < 2.0) return
        lastAt = at; keyboard = false
    }

    /** What is highlighted now (for the developer self-test) */
    var lit: Any? = null
    var keyboard by mutableStateOf(false)
}

/**
 * Windows: a sideways row that follows the mouse. Near the right or left edge it glides on by itself
 * (faster the closer to the edge), and round ◀ ▶ buttons appear at its ends on hover. Shift + wheel
 * scrolls it too.
 */
@Composable
fun DesktopRow(state: androidx.compose.foundation.lazy.LazyListState, content: @Composable () -> Unit) {
    if (!org.phoenicx.nova.NovaApp.instance.isDesktop) { content(); return }
    var hover by remember { mutableStateOf(false) }
    var zone by remember { mutableStateOf(0f) }   // -1..1: how far into the left / right edge zone
    var width by remember { mutableStateOf(1) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val d = androidx.compose.ui.platform.LocalDensity.current
    val edge = with(d) { 110.dp.toPx() }
    // Edge gliding: a smooth, frame-by-frame scroll while the pointer rests near an edge
    // (Only while the mouse is what's being used: a mouse that lies still must not carry the highlight of the arrow keys away)
    LaunchedEffect(zone != 0f, InputMode.keyboard) {
        if (zone == 0f || InputMode.keyboard) return@LaunchedEffect
        var last = 0L
        var speed = 0f
        while (zone != 0f) {
            androidx.compose.runtime.withFrameNanos { t ->
                val dt = if (last == 0L) 0f else (t - last) / 1_000_000_000f
                last = t
                // ease the speed in, up to ~1200 px/s at the very edge
                val target = zone * 1200f
                speed += (target - speed) * (dt * 6f).coerceAtMost(1f)
                if (dt > 0f) state.dispatchRawDelta(speed * dt)
            }
        }
    }
    Box(
        Modifier
            .onGloballyPositioned { width = it.size.width }
            .onPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Enter) { hover = true }
            .onPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Exit) { hover = false; zone = 0f }
            .onPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Move) { e ->
                val x = e.changes.firstOrNull()?.position?.x ?: return@onPointerEvent
                zone = when {
                    x > width - edge && state.canScrollForward -> ((x - (width - edge)) / edge).coerceIn(0.15f, 1f)
                    x < edge && state.canScrollBackward -> -((edge - x) / edge).coerceIn(0.15f, 1f)
                    else -> 0f
                }
            }
    ) {
        content()
        @Composable
        fun Arrow(right: Boolean, show: Boolean) {
            val a by animateFloatAsState(if (show) 1f else 0f, tween(180), label = "arrow")
            if (a <= 0.01f) return
            Box(
                Modifier.align(if (right) androidx.compose.ui.Alignment.CenterEnd else androidx.compose.ui.Alignment.CenterStart)
                    .padding(horizontal = 10.dp)
                    .graphicsLayer { alpha = a }
                    .size(46.dp)
                    .clip(androidx.compose.foundation.shape.CircleShape)
                    .background(Nova.BgDeep.copy(alpha = 0.78f))
                    .border(1.dp, Color.White.copy(alpha = 0.22f), androidx.compose.foundation.shape.CircleShape)
                    .pointerHoverIcon(androidx.compose.ui.input.pointer.PointerIcon.Hand)
                    .clickable {
                        scope.launch {
                            state.animateScrollBy(
                                (if (right) 1 else -1) * width * 0.75f,
                                androidx.compose.animation.core.spring(dampingRatio = 1f, stiffness = 120f),
                            )
                        }
                    },
                contentAlignment = androidx.compose.ui.Alignment.Center,
            ) {
                androidx.compose.material3.Icon(
                    if (right) androidx.compose.material.icons.Icons.AutoMirrored.Filled.KeyboardArrowRight
                    else androidx.compose.material.icons.Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    null, tint = Color.White, modifier = Modifier.size(30.dp),
                )
            }
        }
        Arrow(false, hover && state.canScrollBackward)
        Arrow(true, hover && state.canScrollForward)
    }
}

/**
 * Arrow keys move the highlight. Android does this by itself, Compose on Windows doesn't (only Tab): an arrow that
 * nothing on the page wanted comes here. One for each window, as each has its own highlight.
 */
class ArrowKeys {
    private var focus: androidx.compose.ui.focus.FocusManager? = null

    /** Inside the window's content */
    @Composable
    fun Here() { focus = androidx.compose.ui.platform.LocalFocusManager.current }

    /** The window's onKeyEvent */
    fun handle(e: androidx.compose.ui.input.key.KeyEvent): Boolean {
        if (e.type != androidx.compose.ui.input.key.KeyEventType.KeyDown) return false
        val way = when (e.key) {
            androidx.compose.ui.input.key.Key.DirectionUp -> androidx.compose.ui.focus.FocusDirection.Up
            androidx.compose.ui.input.key.Key.DirectionDown -> androidx.compose.ui.focus.FocusDirection.Down
            androidx.compose.ui.input.key.Key.DirectionLeft -> androidx.compose.ui.focus.FocusDirection.Left
            androidx.compose.ui.input.key.Key.DirectionRight -> androidx.compose.ui.focus.FocusDirection.Right
            else -> return false
        }
        return focus?.moveFocus(way) ?: false
    }
}
