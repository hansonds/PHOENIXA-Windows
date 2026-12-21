package org.phoenicx.nova.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.clipPath
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * TV: one pane of "glass" that glides from the highlighted card to the next one, like Apple TV.
 * Focusable things report where they are; the layer on top of the screen draws the glass there.
 */
class GlassState {
    var rect: Rect? = null; private set
    /** The highlighted card's centre: read only while drawing, so scrolling moves the glass without recomposing */
    var center by mutableStateOf(Offset.Zero); private set
    /** The highlighted card's size: changes only when the glass lands on a card of another size */
    var cardSize by mutableStateOf(androidx.compose.ui.geometry.Size.Zero); private set
    var placed by mutableStateOf(false); private set
    var shape by mutableStateOf<Shape>(RoundedCornerShape(14))
        private set
    var scale by mutableStateOf(1f); private set
    var visible by mutableStateOf(false); private set
    var moves by mutableStateOf(0); private set
    /** true right after a page change: disappear at once instead of fading where the old card was */
    var instant by mutableStateOf(false); private set
    /** the new card hasn't been laid out yet: draw nothing rather than a frame at the old card's spot */
    var pending by mutableStateOf(false); private set
    private var owner: Any? = null
    private var waitingForPlace = false
    // The card that was picked when we left a page: it keeps its highlight while the old page fades out,
    // so it must not pull the glass back onto the new page
    private var left: Any? = null

    /** [placed]: whether we already know where the new tile is (a tile that only just scrolled in may not be placed yet) */
    fun claim(token: Any, shape: Shape, scale: Float, placed: Boolean = true) {
        if (token === left) return
        left = null; instant = false
        val changed = owner !== token
        owner = token; this.shape = shape; this.scale = scale; visible = true
        if (!changed) return
        // Start the glide only once we know where to glide to, so it never just jumps
        if (placed) { pending = false; moves++ } else { waitingForPlace = true; pending = true }
    }

    fun update(token: Any, r: Rect) {
        if (owner !== token) return
        rect = r
        center = r.center
        cardSize = r.size
        placed = true
        if (waitingForPlace) { waitingForPlace = false; pending = false; moves++ }
    }

    /** A new page is opening: hide the glass right away; it comes back on the new page's highlighted card */
    fun leavePage() {
        left = owner; owner = null; waitingForPlace = false; pending = false
        instant = true; visible = false
    }

    /** [gone]: the card itself was removed (a closed menu, a reloaded list): vanish at once, no fading ghost */
    fun release(token: Any, gone: Boolean = false) {
        if (owner === token) { owner = null; waitingForPlace = false; pending = false; instant = gone; visible = false }
    }
}

val LocalGlass = staticCompositionLocalOf<GlassState?> { null }

/** The system's "remove animations" / animation scale 0: move with no bounce, done within 90 ms */
private fun reducedMotion(): Boolean = false

/**
 * "Liquid glass" highlight: ONE translucent pane above the screen that glides to the highlighted card.
 *  - Glass body = the card's size × its highlight scale (×1.10 for posters), centred on it; corners × the same.
 *  - Finish (drawn once and kept as a GPU layer; moving only changes its translation):
 *    1. outer glow: 12 thin rings in the 6 dp around it, white 19 % at the edge fading to ~0;
 *    2. body: white 24 % (top) → 7 % (bottom);  3. shine over the top 45 %: white 40 % → 0;
 *    4. rim: 1.5 dp, white 80 %.  No blur: the card stays sharp under it.
 *  - Movement: two independent springs (X and Y), stiffness 260, damping ratio 0.58, mass 1:
 *    ~0.2 s to arrive, ~10 % overshoot, settled in ~0.45 s. A new target mid-flight keeps the current
 *    speed (no stop, no restart), so holding an arrow key is one flowing motion. Scrolling moves it
 *    with the content at once; the spring runs on top of that.
 *  - First highlight: appears right on the card (fade in 180 ms). No highlight: fades out in 160 ms.
 */
@Composable
fun BoxScope.GlassLayer(state: GlassState) {
    if (!state.placed) return
    val d = LocalDensity.current
    val reduced = remember { reducedMotion() }
    val alpha by animateFloatAsState(
        if (state.visible) 1f else 0f,
        tween(if (state.visible) 180 else if (state.instant) 0 else 160),
        label = "glassAlpha",
    )

    // Glass body: the card × its highlight scale, centred on the card's layout position (not its animated size)
    val s = state.scale.coerceAtLeast(1f)
    val bw = state.cardSize.width * s
    val bh = state.cardSize.height * s

    // Offset of the glass from the card's centre, animated back to zero. The card's own position is applied
    // straight away (so scrolling carries the glass with the content), the spring runs on top of it.
    val ox = remember { Animatable(0f) }
    val oy = remember { Animatable(0f) }
    // A soft light that sweeps once across the glass each time it lands on a card (-1 = not showing)
    val glare = remember { Animatable(-1f) }
    LaunchedEffect(state.moves) {
        if (reduced) return@LaunchedEffect
        glare.snapTo(-0.5f)
        glare.animateTo(1.5f, tween(750, delayMillis = 90, easing = FastOutSlowInEasing))
        glare.snapTo(-1f)
    }
    val drawnCenter = remember { arrayOfNulls<Offset>(1) }

    LaunchedEffect(state.moves) {
        val prev = drawnCenter[0]
        val now = state.center
        if (prev == null || !state.visible) {
            ox.snapTo(0f); oy.snapTo(0f)
            return@LaunchedEffect
        }
        // Keep the speed it has right now: retarget, never restart
        val vx = ox.velocity
        val vy = oy.velocity
        ox.snapTo(prev.x - now.x)
        oy.snapTo(prev.y - now.y)
        coroutineScope {
            if (reduced) {
                launch { ox.animateTo(0f, tween(90)) }
                launch { oy.animateTo(0f, tween(90)) }
            } else {
                val glide = spring<Float>(dampingRatio = 0.58f, stiffness = 260f)
                launch { ox.animateTo(0f, glide, initialVelocity = vx) }
                launch { oy.animateTo(0f, glide, initialVelocity = vy) }
            }
        }
    }
    LaunchedEffect(state.visible) { if (!state.visible) drawnCenter[0] = null }

    if (alpha <= 0.01f || state.pending) return
    val glow = with(d) { 6.dp.toPx() }
    val shape = state.shape
    Box(
        Modifier
            .size(with(d) { (bw + glow * 2).toDp() }, with(d) { (bh + glow * 2).toDp() })
            .graphicsLayer {
                // Only translation and opacity change while it moves: the drawing itself is cached
                val c = state.center
                val gx = c.x + ox.value
                val gy = c.y + oy.value
                if (state.visible) drawnCenter[0] = Offset(gx, gy)
                translationX = gx - bw / 2 - glow
                translationY = gy - bh / 2 - glow
                this.alpha = alpha
            }
            .drawWithCache {
                // Corner radius = the card's radius × the same scale
                val base = shape.createOutline(
                    androidx.compose.ui.geometry.Size(bw / s, bh / s), layoutDirection, this,
                )
                val r = if (base is androidx.compose.ui.graphics.Outline.Rounded)
                    (base.roundRect.topLeftCornerRadius.x * s).coerceAtMost(minOf(bw, bh) / 2) else 0f
                fun rr(inset: Float) = androidx.compose.ui.geometry.RoundRect(
                    glow + inset, glow + inset, glow + bw - inset, glow + bh - inset,
                    androidx.compose.ui.geometry.CornerRadius((r - inset).coerceAtLeast(0f)),
                )
                val body = androidx.compose.ui.graphics.Path().apply { addRoundRect(rr(0f)) }
                // 12 rings across the 6 dp outside the edge: 19 % at the edge, evenly down to ~0
                val ringW = glow / 12f
                val rings = (0 until 12).map { i ->
                    val out = ringW * (i + 0.5f)
                    androidx.compose.ui.graphics.Path().apply { addRoundRect(rr(-out)) } to (0.19f * (1f - i / 12f))
                }
                val shineH = bh * 0.45f
                val bodyBrush = Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.24f), Color.White.copy(alpha = 0.07f)),
                    startY = glow, endY = glow + bh,
                )
                val shineBrush = Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.40f), Color.White.copy(alpha = 0f)),
                    startY = glow, endY = glow + shineH,
                )
                val rimW = 1.5.dp.toPx()
                val rim = androidx.compose.ui.graphics.Path().apply { addRoundRect(rr(rimW / 2)) }
                onDrawBehind {
                    // 1. outer glow
                    rings.forEach { (p, a) ->
                        drawPath(p, Color.White.copy(alpha = a), style = androidx.compose.ui.graphics.drawscope.Stroke(ringW))
                    }
                    // 2. body
                    drawPath(body, bodyBrush)
                    // 3. top shine, top 45 % only
                    clipRect(0f, glow, size.width, glow + shineH) {
                        drawPath(body, shineBrush)
                    }
                    // 4. rim
                    drawPath(rim, Color.White.copy(alpha = 0.80f), style = androidx.compose.ui.graphics.drawscope.Stroke(rimW))
                }
            }
    ) {
        // The sweeping light, in its own layer so the glass underneath is never redrawn
        Box(
            Modifier
                .matchParentSize()
                .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
                .drawWithCache {
                    val base = shape.createOutline(androidx.compose.ui.geometry.Size(bw / s, bh / s), layoutDirection, this)
                    val r = if (base is androidx.compose.ui.graphics.Outline.Rounded)
                        (base.roundRect.topLeftCornerRadius.x * s).coerceAtMost(minOf(bw, bh) / 2) else 0f
                    val body = androidx.compose.ui.graphics.Path().apply {
                        addRoundRect(androidx.compose.ui.geometry.RoundRect(glow, glow, glow + bw, glow + bh, androidx.compose.ui.geometry.CornerRadius(r)))
                    }
                    onDrawBehind {
                        val g = glare.value
                        if (g <= -0.99f) return@onDrawBehind
                        val x = glow + g * bw
                        clipPath(body) {
                            drawRect(
                                Brush.linearGradient(
                                    listOf(Color.Transparent, Color.White.copy(alpha = 0.26f), Color.Transparent),
                                    start = Offset(x - bw * 0.45f, glow),
                                    end = Offset(x + bw * 0.05f, glow + bh),
                                )
                            )
                        }
                    }
                }
        )
    }
}
