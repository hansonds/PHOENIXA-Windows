package org.phoenicx.nova.player

import org.phoenicx.nova.i18n.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.json.JSONObject
import org.phoenicx.nova.NovaApp
import org.phoenicx.nova.ui.components.NovaButton
import org.phoenicx.nova.ui.theme.Nova
import org.phoenicx.nova.ui.theme.NovaType

/** How subtitles look on this device: size, place and colour of the first and the second one */
object SubLook {
    val colours = listOf("White" to Color.White, "Yellow" to Color(0xFFFFD54F), "Blue" to Color(0xFF81D4FA), "Green" to Color(0xFFA5D6A7), "Pink" to Color(0xFFF8A5C2))
    private const val SECOND_SIZE = 0.88f
    /** "One at the top": just under the edge */
    const val TOP = 0.02f

    private val prefs get() = NovaApp.instance.prefs
    private val saved = runCatching { JSONObject(prefs.subLook ?: "{}") }.getOrDefault(JSONObject())
    private fun place(k: String): Float? = saved.optDouble(k).takeIf { !it.isNaN() }?.toFloat()?.coerceIn(0f, 1f)

    /** 1 = the normal size */
    var size1 by mutableFloatStateOf(saved.optDouble("size1", 1.0).toFloat().coerceIn(0.5f, 2.5f))
    var size2 by mutableFloatStateOf(saved.optDouble("size2", SECOND_SIZE.toDouble()).toFloat().coerceIn(0.5f, 2.5f))
    /** 0 = top of the screen, 1 = bottom. null = the usual place (the second one: right above the first) */
    var place1 by mutableStateOf(place("place1"))
    var place2 by mutableStateOf(place("place2"))
    var colour1 by mutableIntStateOf(saved.optInt("colour1", 0).coerceIn(colours.indices))
    var colour2 by mutableIntStateOf(saved.optInt("colour2", 1).coerceIn(colours.indices))

    val together get() = place2 == null
    fun toggleTogether() { place2 = if (together) TOP else null; save() }
    fun nextColour(second: Boolean) {
        if (second) colour2 = (colour2 + 1) % colours.size else colour1 = (colour1 + 1) % colours.size
        save()
    }
    fun resize(second: Boolean, by: Float) {
        if (second) size2 = (size2 * by).coerceIn(0.5f, 2.5f) else size1 = (size1 * by).coerceIn(0.5f, 2.5f)
    }
    fun reset() {
        size1 = 1f; size2 = SECOND_SIZE; place1 = null; place2 = null; colour1 = 0; colour2 = 1
        save()
    }
    /** Not the usual look any more (libVLC draws only that) */
    val changed get() = size1 != 1f || place1 != null || colour1 != 0
    fun save() {
        prefs.subLook = JSONObject().put("size1", size1.toDouble()).put("size2", size2.toDouble())
            .put("colour1", colour1).put("colour2", colour2)
            .apply { place1?.let { put("place1", it.toDouble()) }; place2?.let { put("place2", it.toDouble()) } }.toString()
    }
}

private fun textOf(cues: List<SubCue>): AnnotatedString? {
    if (cues.isEmpty()) return null
    return AnnotatedString.Builder().apply { cues.forEachIndexed { n, c -> if (n > 0) append("\n"); append(c.text) } }.toAnnotatedString()
}

/** Which subtitle is being moved and resized (0 = none), and where each one is on the screen now */
class SubAdjust {
    var which by mutableIntStateOf(0)
    val on get() = which != 0
    /** The part of the screen subtitles can be in: its height and where it starts */
    internal var area = 1f
    internal var areaTop = 0f
    internal var bounds1: Rect? = null
    internal var bounds2: Rect? = null
    /** Both together, when they stand on top of each other */
    internal var boundsAll: Rect? = null

    fun start(n: Int) { which = n }
    fun stop() { if (on) { which = 0; SubLook.save() } }

    /** Moves the chosen one ([dy] in pixels), from wherever it is now */
    fun move(dy: Float) {
        // (Together they move as one block; moving the second alone takes it apart from the first)
        val b = (if (which == 2) bounds2 else if (SubLook.together) boundsAll else bounds1) ?: return
        val room = area - b.height
        if (room <= 1f) return
        val now = (if (which == 2) SubLook.place2 else SubLook.place1) ?: ((b.top - areaTop) / room)
        val to = (now + dy / room).coerceIn(0f, 1f)
        if (which == 2) SubLook.place2 = to else SubLook.place1 = to
    }
    fun step(up: Boolean) = move(area * if (up) -0.02f else 0.02f)
    fun resize(by: Float) = SubLook.resize(which == 2, by)
}

/** The subtitles themselves, over the video and under the controls */
@Composable
fun SubtitleLayer(c: PlayerController, adjust: SubAdjust) {
    // libVLC's clock is only looked at twice a second elsewhere: too coarse for subtitles
    val drawing = c.drawsFirst || c.secondOn
    androidx.compose.runtime.LaunchedEffect(drawing) { while (drawing) { c.subTick(); kotlinx.coroutines.delay(50) } }
    c.cues.filter { it.place != null }.forEach { Sign(it) }
    val two = c.secondOn
    // While adjusting there's always something to see
    val first = textOf(c.cues.filter { it.place == null }) ?: if (adjust.on) AnnotatedString(tr("First subtitle")) else null
    val second = if (two) textOf(c.secondCues.filter { it.place == null }) ?: if (adjust.on) AnnotatedString(tr("Second subtitle")) else null else null
    if (first == null) adjust.bounds1 = null
    if (second == null) adjust.bounds2 = null
    if (first == null && second == null) return

    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Measured by the screen, not by the film: the same size and place in every film, wide or not
        // (an upright phone: a 16:9 frame in its middle, where the film is)
        val frame = minOf(maxHeight, maxWidth * 9f / 16f)
        val outside = (maxHeight - frame) / 2
        val edge = outside + frame * 0.02f
        val usual = outside + frame * 0.07f
        val base = frame * 0.052f
        val density = LocalDensity.current
        val areaPx = with(density) { (maxHeight - edge * 2).toPx() }
        adjust.area = areaPx
        adjust.areaTop = with(density) { edge.toPx() }
        val width = maxWidth * 0.92f
        // Subtitles libVLC draws (pictures) have a fixed place at the bottom: the second one goes to the top then, not over them
        val together = SubLook.together && !c.firstElsewhere

        val one: @Composable () -> Unit = {
            if (first != null) Line(first, base * SubLook.size1, SubLook.colours[SubLook.colour1].second, false, adjust.which == 1, width) { adjust.bounds1 = it }
        }
        val other: @Composable () -> Unit = {
            if (second != null) Line(second, base * SubLook.size2, SubLook.colours[SubLook.colour2].second, true, adjust.which == 2, width) { adjust.bounds2 = it }
        }
        Place(SubLook.place1, usual, edge) {
            Column(Modifier.onGloballyPositioned { adjust.boundsAll = it.boundsInRoot() }, horizontalAlignment = Alignment.CenterHorizontally) {
                if (together) other()
                one()
            }
        }
        if (!together) Place(SubLook.place2 ?: SubLook.TOP, usual, edge) { other() }
    }
}

/** At [place] (0 = top, 1 = bottom), or at the usual spot. Text of any length stays on the screen. */
@Composable
private fun Place(place: Float?, usual: Dp, edge: Dp, content: @Composable () -> Unit) {
    Box(
        Modifier.fillMaxSize().padding(top = edge, bottom = if (place == null) usual else edge),
        contentAlignment = if (place == null) Alignment.BottomCenter else BiasAlignment(0f, place * 2 - 1),
    ) { content() }
}

@Composable
private fun Line(text: AnnotatedString, size: Dp, colour: Color, plain: Boolean, chosen: Boolean, width: Dp, onPlaced: (Rect) -> Unit) {
    val sp = with(LocalDensity.current) { size.toSp() }
    val shadow = with(LocalDensity.current) { Shadow(Color(0xE6000000), Offset(size.toPx() * 0.05f, size.toPx() * 0.05f), size.toPx() * 0.12f) }
    val placed by rememberUpdatedState(onPlaced)
    Text(
        // The second one keeps its own colour throughout, to tell the two apart
        if (plain) AnnotatedString(text.text) else text,
        style = TextStyle(color = colour, fontSize = sp, lineHeight = sp * 1.25f, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, shadow = shadow),
        modifier = Modifier.widthIn(max = width)
            .onGloballyPositioned { placed(it.boundsInRoot()) }
            .then(if (chosen) Modifier.border(1.dp, Nova.Cyan, RoundedCornerShape(6.dp)) else Modifier)
            .padding(horizontal = 8.dp),
    )
}

/** A line with its own place in the picture (a translated sign) */
@Composable
private fun Sign(cue: SubCue) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val frame = minOf(maxHeight, maxWidth * 9f / 16f)
    val edge = (maxHeight - frame) / 2 + frame * 0.03f
    Place(cue.place, edge, edge) { Line(cue.text, frame * 0.052f * SubLook.size1, SubLook.colours[SubLook.colour1].second, false, false, maxWidth * 0.92f) {} }
}

/** Moving and resizing: drag with the mouse, turn its wheel, or use the arrow keys (the player screen handles wheel and keys) */
@Composable
fun SubAdjustControls(c: PlayerController, adjust: SubAdjust) {
    Box(
        Modifier.fillMaxSize().pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown()
                // Pressing on the other one chooses it
                val slack = 24.dp.toPx()
                fun hit(r: Rect?) = r != null && down.position.y in (r.top - slack)..(r.bottom + slack)
                val now = if (adjust.which == 2) adjust.bounds2 else adjust.bounds1
                if (!hit(now)) {
                    if (adjust.which == 1 && c.secondOn && hit(adjust.bounds2)) adjust.which = 2
                    else if (adjust.which == 2 && hit(adjust.bounds1)) adjust.which = 1
                }
                do {
                    val ev = awaitPointerEvent()
                    ev.changes.firstOrNull { it.pressed }?.let { adjust.move(it.position.y - it.previousPosition.y) }
                    ev.changes.forEach { it.consume() }
                } while (ev.changes.any { it.pressed })
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.background(Nova.BgDeep.copy(alpha = 0.80f), RoundedCornerShape(18.dp)).padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val name = if (!c.secondOn) tr("Subtitle") else if (adjust.which == 2) tr("Second subtitle") else tr("First subtitle")
            val size = Math.round((if (adjust.which == 2) SubLook.size2 else SubLook.size1) * 100)
            Text("$name · $size%", style = NovaType.Button, color = Nova.Text)
            Spacer(Modifier.height(4.dp))
            Text(tr("Drag or ▲ ▼ to move · Mouse wheel or ◀ ▶ to resize"), style = NovaType.Label, color = Nova.TextDim)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (c.secondOn) NovaButton(if (adjust.which == 2) tr("First") else tr("Second"), compact = true) { adjust.which = 3 - adjust.which }
                NovaButton("A −", compact = true) { adjust.resize(1 / 1.1f) }
                NovaButton("A +", compact = true) { adjust.resize(1.1f) }
                NovaButton(tr("Done"), compact = true, primary = true) { adjust.stop() }
            }
        }
    }
}
