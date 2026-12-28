package org.phoenicx.nova.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.phoenicx.nova.platform.Store
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Black bars that are part of the film's file: such a film looks small, with black all around, although the
 * player shows it as large as it can. [x]: left and right each, [y]: top and bottom each, as parts of the
 * picture's width and height; [shape]: the whole picture's width / height; [w], [h]: its size in dots.
 */
data class Bars(val x: Float, val y: Float, val shape: Float, val w: Int, val h: Int)

/** How much larger the film gets without its bars */
private fun gain(x: Float, y: Float, shape: Float, sw: Float, sh: Float): Float =
    min(sw / (shape * (1 - 2 * x)), sh / (1 - 2 * y)) / min(sw / shape, sh)

private val sp by lazy { Store("bars") }

/**
 * Looks at the playing picture now and then, and tells the player when the film has bars of its own. Careful in both
 * directions: several scenes must show the same straight edges (a dark scene or a title on black proves nothing), and
 * whatever appears in a bar (a subtitle written into the film, a scene in another shape) is on the screen again at once.
 * Costs nothing for ordinary films: one picture that reaches the edges ends it.
 */
@Composable
fun WatchBars(c: PlayerController) {
    val id = c.item?.id
    LaunchedEffect(id, c.player) {
        c.showBars(null)
        if (id == null || c.player == null) return@LaunchedEffect
        var key = ""; var shape = 0f; var w = 0; var h = 0
        var ux = 1f; var uy = 1f          // The smallest bars seen: the film's own
        var hits = 0; var firstHit = 0L; var fails = 0
        var shown = false; var sure = false
        while (true) {
            delay(if (shown) 2500 else 1200)
            if (!c.isPlaying || c.buffering || c.error != null || c.fresh) continue
            val size = withContext(Dispatchers.IO) { c.pictureSize() } ?: continue
            val k = "$id:${size.first}x${size.second}"
            if (k != key) {
                key = k; w = size.first; h = size.second; shape = size.third
                ux = 1f; uy = 1f; hits = 0; shown = false; sure = false; c.showBars(null)
                val known = sp.getString(k, null)?.split(',')?.mapNotNull { it.toFloatOrNull() }
                if (known?.size == 2) {
                    if (known[0] < LEAST && known[1] < LEAST) return@LaunchedEffect
                    ux = known[0]; uy = known[1]; shown = true; c.showBars(Bars(ux, uy, shape, w, h)); continue
                }
            }
            val sw = c.screenW.toFloat(); val sh = c.screenH.toFloat()
            // Known by now, and the film wouldn't get larger in this window: look again later (it can be resized)
            if (ux < 1f && gain(ux, uy, shape, sw, sh) < 1.02f) { delay(4000); if (!shown) continue }
            val f = withContext(Dispatchers.IO) { c.glimpse(W, H)?.let { it to look(it) } }
            if (f == null) { if (++fails >= 5) return@LaunchedEffect; continue }
            fails = 0
            val seen = f.second ?: continue
            // With the bars taken off, libVLC's picture can come without them too: then there is nothing more to learn from it
            if (shown && !sure) { if (abs(seen.x - ux) > 3f / W || abs(seen.y - uy) > 3f / H) { if (seen.x < LEAST && seen.y < LEAST) return@LaunchedEffect } else sure = true }
            val wasX = ux; val wasY = uy
            ux = min(ux, seen.x); uy = min(uy, seen.y)
            if (ux < LEAST && uy < LEAST) { c.showBars(null); sp.edit().putString(key, "0,0").apply(); return@LaunchedEffect }
            if (abs(wasX - ux) > 2.5f / W || abs(wasY - uy) > 2.5f / H) hits = 0
            if (shown) {
                if (wasX != ux || wasY != uy) { c.showBars(Bars(ux, uy, shape, w, h)); sp.edit().putString(key, "$ux,$uy").apply() }
                continue
            }
            if (!seen.straight || seen.x - ux > 2.5f / W || seen.y - uy > 2.5f / H) continue
            if (hits++ == 0) firstHit = System.currentTimeMillis()
            if (hits >= 5 && System.currentTimeMillis() - firstHit > 5000 && gain(ux, uy, shape, sw, sh) >= 1.02f) {
                shown = true; c.showBars(Bars(ux, uy, shape, w, h))
                if (sp.keys().size > 600) sp.edit().clear().apply()
                sp.edit().putString(key, "$ux,$uy").apply()
            }
        }
    }
}

private const val W = 480
private const val H = 270
/** Thinner than this isn't worth a change */
private const val LEAST = 0.008f

private class Seen(val x: Float, val y: Float, val straight: Boolean)

/** The bars in one picture; null when it's (nearly) black */
private fun look(img: java.awt.image.BufferedImage): Seen? {
    val iw = img.width; val ih = img.height
    val px = img.getRGB(0, 0, iw, ih, null, 0, iw)
    val cols = IntArray(iw); val rows = IntArray(ih); var bright = 0
    for (y in 0 until ih) for (x in 0 until iw) {
        val c = px[y * iw + x]
        val m = max((c shr 16) and 255, max((c shr 8) and 255, c and 255))
        if (m > 26) { cols[x]++; rows[y]++; if (m > 48) bright++ }
    }
    val l = cols.indexOfFirst { it > 3 }; val r = iw - 1 - cols.indexOfLast { it > 3 }
    val t = rows.indexOfFirst { it > 3 }; val b = ih - 1 - rows.indexOfLast { it > 3 }
    if (l < 0 || t < 0) return null
    val x = min(l, r); val y = min(t, b)
    val w = iw - l - r; val h = ih - t - b
    // A bar ends in a straight line: right beside it most of the picture's height (or width) is lit, on both sides
    fun side(n: IntArray, at: Int, step: Int, of: Int) = (0..2).maxOf { n[(at + it * step).coerceIn(n.indices)] } >= of * 0.45f
    val okX = x < iw * LEAST || abs(l - r) <= 3 && side(cols, l, 1, h) && side(cols, iw - 1 - r, -1, h)
    val okY = y < ih * LEAST || abs(t - b) <= 3 && side(rows, t, 1, w) && side(rows, ih - 1 - b, -1, w)
    // (Never more than a real film leaves black)
    val sane = w > iw * 0.45f && h > ih * 0.45f
    return Seen(x.toFloat() / iw, y.toFloat() / ih, okX && okY && sane && bright > iw * ih / 12)
}
