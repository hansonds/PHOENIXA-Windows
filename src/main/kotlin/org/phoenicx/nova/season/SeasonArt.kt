package org.phoenicx.nova.season

import org.phoenicx.nova.platform.gfx.Bitmap
import org.phoenicx.nova.platform.gfx.Canvas
import org.phoenicx.nova.platform.gfx.Color
import org.phoenicx.nova.platform.gfx.Matrix
import org.phoenicx.nova.platform.gfx.Paint
import org.phoenicx.nova.platform.gfx.Path
import org.phoenicx.nova.platform.gfx.RadialGradient
import org.phoenicx.nova.platform.gfx.Shader
import org.phoenicx.nova.platform.gfx.asAndroidPath
import androidx.compose.ui.graphics.vector.PathParser
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Draws a festival's decoration (assets/seasons.json) for a moment [t] in seconds. Everything is worked out
 * from the time alone, so nothing has to be remembered between pictures. Each little picture is drawn once
 * into a bitmap and only moved after that, which keeps it light for Fire TV Sticks.
 */
class SeasonArt(private val id: String, private val density: Float, private val phone: Boolean, private val light: Boolean) {

    /** Onam: the flower carpet grows, one ring a day from Atham (1) to Thiruvonam (10) */
    var day = 10

    private class Shape(val path: Path?, val cx: Float, val cy: Float, val r: Float, val color: Int?, val alpha: Float, val stroke: Float)

    private val layers: List<JSONObject> = data.getJSONObject("scenes").getJSONArray(id).objects()
    private val d = density
    private val bitmaps = HashMap<String, Bitmap>()
    private val colors = HashMap<String, Int>()
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val pic = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val m = Matrix()
    private val path = Path()

    private fun col(s: String) = colors.getOrPut(s) { Color.parseColor(s) }
    private fun Paint.set(color: Int, a: Float) { this.color = color; alpha = (a.coerceIn(0f, 1f) * 255).toInt() }

    private fun rnd(i: Int, j: Int): Float {
        val s = sin(i * 127.1 + j * 311.7) * 43758.5453
        return (s - floor(s)).toFloat()
    }
    private fun wrap(a: Float, b: Float) = ((a % b) + b) % b

    private fun sprite(name: String, color: String, width: Float): Bitmap {
        val px = max(2, width.roundToInt())
        return bitmaps.getOrPut("$name$color$px") {
            val box = data.getJSONObject("box").optJSONArray(name)
            val bw = box?.getInt(0) ?: 100
            val bh = box?.getInt(1) ?: 100
            val z = px / bw.toFloat()
            val b = Bitmap.createBitmap(px + 2, kotlin.math.ceil(bh * z).toInt() + 2, Bitmap.Config.ARGB_8888)
            val c = Canvas(b)
            c.translate(1f, 1f); c.scale(z, z)
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
            for (s in shapes(name)) {
                p.set(s.color ?: col(color), s.alpha)
                p.style = if (s.stroke > 0f) Paint.Style.STROKE else Paint.Style.FILL
                p.strokeWidth = s.stroke
                if (s.path != null) c.drawPath(s.path, p) else c.drawCircle(s.cx, s.cy, s.r, p)
            }
            b
        }
    }

    private fun shapes(name: String): List<Shape> = data.getJSONObject("sprites").getJSONArray(name).objects().map { e ->
        val f = e.getString("f")
        val color = if (f == "$") null else col(f)
        val o = e.optDouble("o", 1.0).toFloat()
        val c = e.optJSONArray("c")
        if (c != null) Shape(null, c.f(0), c.f(1), c.f(2), color, o, 0f)
        else Shape(PathParser().parsePathString(e.getString("d")).toPath().asAndroidPath(), 0f, 0f, 0f, color, o, e.optDouble("s", 0.0).toFloat())
    }

    private fun img(
        g: Canvas, name: String, color: String, width: Float, x: Float, y: Float,
        o: Float = 1f, rot: Float = 0f, ax: Float = 0.5f, ay: Float = 0.5f, sx: Float = 1f, sy: Float = 1f,
    ) {
        val b = sprite(name, color, width)
        m.setTranslate(-b.width * ax, -b.height * ay)
        m.postScale(sx, sy)
        if (rot != 0f) m.postRotate(rot)
        m.postTranslate(x, y)
        pic.alpha = (o.coerceIn(0f, 1f) * 255).toInt()
        g.drawBitmap(b, m, pic)
    }

    fun draw(g: Canvas, w: Float, h: Float, t: Float) {
        val dens = min(1.7f, (w * h) / (d * d) / (390f * 380f)) * (if (light) 0.6f else 1f)
        layers.forEachIndexed { li, l ->
            when (l.getString("k")) {
                "fall" -> fall(g, l, li, w, h, t, dens)
                "gar" -> garland(g, l, w, t)
                "hang" -> hang(g, l, w, t)
                "fix" -> {
                    val flip = l.has("flip")
                    img(g, l.getString("s"), l.getString("c"), l.f(if (phone) "sp" else "size") * d, l.f(if (phone) "xp" else "x") * w, l.f(if (phone) "yp" else "y") * h,
                        o = l.f("o", 1f), ax = l.f("ax", 0.5f), ay = l.f("ay", 0.5f), sx = if (flip) -1f else 1f,
                        rot = l.f("rot", 0f) * (if (flip) -1 else 1) + sin(t * 0.8f + li) * l.f("swing", 0f))
                }
                "bob" -> l.getJSONArray("items").objects().forEachIndexed { i, e ->
                    img(g, e.getString("s"), e.getString("c"), e.f("size") * d * (if (phone) 0.9f else 1f), e.f(if (phone) "xp" else "x") * w,
                        e.f("y") * h * (if (phone) 0.8f else 1f) + sin(t * 2.1f + i * 1.2f) * l.f("amp") * d, ay = 0f, rot = sin(t * 1.1f + i) * 2)
                }
                "fly" -> fly(g, l, li, w, h, t, dens)
                "rain" -> rain(g, l, w, h, t, dens)
                "tw" -> twinkle(g, l, w, h, t, dens)
                "fw" -> fireworks(g, l, w, h, t)
                "pook" -> pookkalam(g, l, w, h, t)
                "band" -> kasavu(g, w)
            }
        }
    }

    private fun fall(g: Canvas, l: JSONObject, li: Int, w: Float, h: Float, t: Float, dens: Float) {
        val c = l.getJSONArray("c"); val s = l.getJSONArray("s"); val size = l.getJSONArray("size"); val v = l.getJSONArray("v")
        val spin = l.f("spin"); val sway = l.f("sway") * d; val o = l.f("o", 1f)
        for (i in 0 until (l.getInt("n") * dens).roundToInt()) {
            val z = (size.f(0) + (size.f(1) - size.f(0)) * rnd(i, li + 1)) * d
            val sp = (v.f(0) + (v.f(1) - v.f(0)) * rnd(i, li + 2)) * d
            val len = h + 2 * z
            val y = wrap(rnd(i, li + 3) * len + sp * t, len) - z
            val x = rnd(i, li + 4) * w + sin(t * (0.5f + rnd(i, li + 5)) + i) * sway
            val rot = when {
                spin == 0f -> 0f
                spin > 20 -> rnd(i, li + 6) * 360 + spin * t * (if (i % 2 == 0) -1 else 1)
                else -> rnd(i, li + 6) * 29 + sin(t + i) * spin
            }
            img(g, s.getString(i % s.length()), c.getString(i % c.length()), z, x, y, o = o * min(1f, (h - y) / (h * 0.25f)), rot = rot % 360)
        }
    }

    private fun garland(g: Canvas, l: JSONObject, w: Float, t: Float) {
        val drop = l.f("drop") * d
        val n = max(1, (w / (l.f("swag") * d)).roundToInt())
        val sw = w / n
        path.rewind()
        for (s in 0 until n) { path.moveTo(s * sw, 0f); path.quadTo((s + 0.5f) * sw, 2 * drop, (s + 1) * sw, 0f) }
        line.set(col(l.getString("wire")), 1f); line.strokeWidth = 1.4f * d
        g.drawPath(path, line)
        val per = l.getInt("n"); val c = l.getJSONArray("c"); val name = l.getString("s"); val size = l.f("size") * d
        val lights = l.has("tw"); val top = name == "flag" || name == "heart"; val leaf = l.has("leaf")
        var q = 0
        for (s in 0 until n) for (k in 0 until per) {
            val u = (k + 0.5f) / per
            val x = (s + u) * sw
            val y = 4 * u * (1 - u) * drop
            val color = c.getString(q++ % c.length())
            val a = if (lights) 0.45f + 0.55f * (0.5f + 0.5f * sin(t * 2.6f + q * 2.1f)) else 1f
            if (lights) { fill.set(col(color), a * 0.28f); g.drawCircle(x, y + 3 * d, size * 1.3f, fill) }
            img(g, name, color, size, x, y + (if (lights) 3 * d else 0f), o = a, ay = if (top) 0f else 0.5f,
                rot = if (top) atan(4 * (1 - 2 * u) * drop / sw) * 34f + sin(t * 1.4f + q) * 4 else 0f)
            if (leaf && k % 3 == 1) img(g, "leafbud", "#ffffff", 7 * d, x + sw / per / 2, y, ay = 0f, rot = sin(t + q) * 5, sy = 2.2f)
        }
    }

    private fun hang(g: Canvas, l: JSONObject, w: Float, t: Float) {
        val items = l.getJSONArray("items").objects()
        val wire = l.optString("wire")
        items.forEachIndexed { i, e ->
            if (phone && items.size > 7 && i % 2 == 1) return@forEachIndexed
            val x = (if (phone && items.size < 6) (e.f("x") - 0.5f) * 1.8f + 0.05f else e.f("x")) * w
            val raw = e.f("len") * d
            val len = max(raw, 0f)
            val a = sin(t * (0.7f + rnd(i, 3) * 0.5f) + i * 1.7f) * l.f("swing")
            val z = e.f("size") * d * (if (phone) 0.86f else 1f)
            g.save()
            g.translate(x, min(raw, 0f)); g.rotate(a)
            if (wire.isNotEmpty() && len > 0) {
                line.set(col(wire), 1f); line.strokeWidth = 1.3f * d
                g.drawLine(0f, 0f, 0f, len, line)
                if (l.has("flame")) {
                    g.drawLine(0f, len - 14 * d, -z * 0.46f, len + z * 0.5f, line)
                    g.drawLine(0f, len - 14 * d, z * 0.46f, len + z * 0.5f, line)
                }
            }
            if (l.has("flame")) {
                val f = 0.85f + 0.15f * sin(t * 9 + i * 3) * sin(t * 5.3f + i)
                val glow = glow(z * 1.1f)
                pic.alpha = (f * 255).toInt()
                g.drawBitmap(glow, -glow.width / 2f, len + z * 0.3f - glow.height / 2f, pic)
                img(g, "flame", "#ffffff", z * 0.42f, 0f, len + z * 0.52f, ay = 1f, sy = f * 1.25f)
            }
            img(g, e.getString("s"), e.getString("c"), z, 0f, len, ay = 0f)
            g.restore()
        }
    }

    /** Warm light around a lamp */
    private fun glow(r: Float): Bitmap = bitmaps.getOrPut("glow${r.toInt()}") {
        val b = Bitmap.createBitmap(max(2, (2 * r).toInt()), max(2, (2 * r).toInt()), Bitmap.Config.ARGB_8888)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = RadialGradient(r, r, r, 0x80FFBE5A.toInt(), 0x00FFBE5A, Shader.TileMode.CLAMP) }
        Canvas(b).drawCircle(r, r, r, p)
        b
    }

    private fun fly(g: Canvas, l: JSONObject, li: Int, w: Float, h: Float, t: Float, dens: Float) {
        val c = l.getJSONArray("c"); val size = l.getJSONArray("size"); val v = l.getJSONArray("v"); val ys = l.getJSONArray("y")
        val flap = l.has("flap"); val rock = l.has("rock"); val of = l.getInt("n")
        val n = max(1, (of * (if (of > 1) min(1.2f, dens) else 1f)).roundToInt())
        for (i in 0 until n) {
            val z = (size.f(0) + (size.f(1) - size.f(0)) * rnd(i, li + 1)) * d
            val sp = (v.f(0) + (v.f(1) - v.f(0)) * rnd(i, li + 2)) * d
            val len = w + 2 * z
            val x = wrap((if (n == 1) 0.45f else (i + rnd(i, li + 3) * 0.7f) / n) * len + sp * t, len) - z
            val y0 = if (phone && l.has("yp")) l.f("yp") else ys.f(0) + (ys.f(1) - ys.f(0)) * rnd(i, li + 4)
            val y = y0 * h + sin(t * (0.9f + rnd(i, 5) * 0.5f) + i * 2) * (if (flap) 14f else if (rock) 4f else 0f) * d
            img(g, l.getString("s"), c.getString(i % c.length()), z, x, y, o = l.f("o", 1f),
                sy = if (flap) 0.55f + 0.45f * sin(t * (9 + 3 * rnd(i, 6)) + i) else 1f,
                rot = if (rock) sin(t * 1.3f + i) * (if (of > 1) 8f else 1.2f) else 0f)
        }
    }

    private fun rain(g: Canvas, l: JSONObject, w: Float, h: Float, t: Float, dens: Float) {
        val c = col(l.getString("c"))
        for (i in 0 until (l.getInt("n") * dens).roundToInt()) {
            val v = (330 + 220 * rnd(i, 1)) * d
            val len = (12 + 14 * rnd(i, 2)) * d
            val full = h + 60 * d
            val y = wrap(rnd(i, 3) * full + v * t, full) - 30 * d
            val x = wrap(rnd(i, 4) * (w + 80 * d) - y * 0.12f, w + 80 * d) - 20 * d
            line.set(c, 0.25f + 0.45f * rnd(i, 5)); line.strokeWidth = (1 + rnd(i, 6) * 0.9f) * d
            g.drawLine(x, y, x - len * 0.12f, y + len, line)
        }
    }

    private fun twinkle(g: Canvas, l: JSONObject, w: Float, h: Float, t: Float, dens: Float) {
        val c = l.getJSONArray("c")
        for (i in 0 until (l.getInt("n") * dens).roundToInt()) {
            val x = rnd(i, 1) * w
            val y = rnd(i, 2) * h * 0.75f
            val a = (0.5f + 0.5f * sin(t * (0.8f + rnd(i, 3)) + i * 2.3f)).pow(2)
            val r = l.f("size") * (0.5f + 0.6f * rnd(i, 4)) * d * (0.6f + 0.4f * a)
            val q = r * 0.13f
            path.rewind()
            path.moveTo(x, y - r); path.quadTo(x + q, y - q, x + r, y); path.quadTo(x + q, y + q, x, y + r)
            path.quadTo(x - q, y + q, x - r, y); path.quadTo(x - q, y - q, x, y - r)
            fill.set(col(c.getString(i % c.length())), a * 0.95f)
            g.drawPath(path, fill)
        }
    }

    private fun fireworks(g: Canvas, l: JSONObject, w: Float, h: Float, t: Float) {
        val c = l.getJSONArray("c"); val o0 = l.f("o", 1f)
        val n = l.getInt("n") + (if (phone) 0 else 1)
        val period = 4.8f
        for (i in 0 until n) {
            val at = t + 20 - i * period / n
            val cyc = floor(at / period).toInt()
            val a = wrap(at, period)
            val lo = if (phone) 0.08f else 0.42f
            val x = (lo + (0.94f - lo) * rnd(i + cyc * 7, 1)) * w
            val y = (0.16f + 0.3f * rnd(i + cyc * 7, 2)) * h
            val big = (54 + 42 * rnd(i + cyc * 7, 3)) * d
            val color = col(c.getString((i + cyc) % c.length()))
            if (a < 0.6f) { // on its way up
                val k = a / 0.6f
                val yy = h * 0.8f - (h * 0.8f - y) * (1 - (1 - k) * (1 - k))
                line.set(color, (0.8f - 0.4f * k) * o0); line.strokeWidth = 1.6f * d
                g.drawLine(x, yy + 20 * (1 - k) * d, x, yy, line)
                continue
            }
            val b = a - 0.6f
            if (b > 2.6f) continue
            fun far(s: Float) = 1 - exp(-2.6f * s)
            val sparks = if (light) 28 else 44
            val b0 = max(0f, b - 0.32f)
            path.rewind()
            for (j in 0 until sparks) {
                val an = j / sparks.toFloat() * 2 * PI.toFloat() + (j % 3) * 0.05f
                val reach = big * (if (j % 2 == 1) 1f else 0.62f) * (0.9f + ((j * 7) % 5) * 0.04f)
                path.moveTo(x + cos(an) * far(b0) * reach, y + sin(an) * far(b0) * reach + 15 * b0 * b0 * d)
                path.lineTo(x + cos(an) * far(b) * reach, y + sin(an) * far(b) * reach + 15 * b * b * d)
            }
            line.set(color, (1 - b / 2.6f).pow(0.9f) * o0); line.strokeWidth = 1.9f * d
            g.drawPath(path, line)
        }
    }

    /** Drawn once, then only turned */
    private fun pookkalam(g: Canvas, l: JSONObject, w: Float, h: Float, t: Float) {
        val r0 = l.f(if (phone) "rp" else "r") * d
        val b = bitmaps.getOrPut("pook$day") {
            val side = (2.1f * r0).toInt() + 2
            Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888).also { bmp ->
                val c = Canvas(bmp)
                c.translate(side / 2f, side / 2f)
                val tones = listOf("#fff8e6", "#d9304f", "#ffd21f", "#ff8a00", "#7a3fb0", "#fff4d6", "#3f9a4a", "#ff5c86", "#ffb800", "#c22a3a")
                for (q in max(2, day) downTo 1) {
                    val r = r0 * q / 10
                    val pr = r0 / 10 * (if (q % 2 == 1) 0.92f else 0.8f)
                    fill.set(col(tones[(q - 1) % 10]), 1f)
                    c.drawCircle(0f, 0f, r - pr * 0.35f, fill)
                    val k = 6 + q * 3
                    for (i in 0 until k) {
                        val a = i / k.toFloat() * 2 * PI.toFloat() + q * 0.3f
                        c.drawCircle(cos(a) * (r - pr * 0.35f), sin(a) * (r - pr * 0.35f), pr * 0.62f, fill)
                    }
                }
                if (day >= 5) {
                    val r = r0 * min(day, 10) / 10
                    for (i in 0 until 8) {
                        path.rewind()
                        path.moveTo(0f, -r * 0.28f); path.quadTo(r * 0.13f, -r * 0.45f, 0f, -r * 0.68f); path.quadTo(-r * 0.13f, -r * 0.45f, 0f, -r * 0.28f)
                        fill.set(col("#fff8e6"), 1f)
                        c.save(); c.rotate(i * 45f); c.drawPath(path, fill); c.restore()
                    }
                    fill.set(col("#d9304f"), 1f); c.drawCircle(0f, 0f, r0 * 0.13f, fill)
                    fill.set(col("#ffd21f"), 1f); c.drawCircle(0f, 0f, r0 * 0.08f, fill)
                }
            }
        }
        m.setTranslate(-b.width / 2f, -b.height / 2f)
        m.postRotate((t * 2.9f) % 360)
        m.postTranslate(l.f(if (phone) "xp" else "x") * w, l.f(if (phone) "yp" else "y") * h)
        pic.alpha = 255
        g.drawBitmap(b, m, pic)
    }

    /** The gold border of a Kerala saree along the top */
    private fun kasavu(g: Canvas, w: Float) {
        val h = 15 * d
        fill.set(col("#f6edd8"), 1f); g.drawRect(0f, 0f, w, h, fill)
        fill.set(col("#d8a62c"), 1f); g.drawRect(0f, h - 5 * d, w, h, fill); g.drawRect(0f, 2 * d, w, 3.4f * d, fill)
        val st = 14 * d
        path.rewind()
        var x = 0f
        while (x < w) { path.moveTo(x, h); path.lineTo(x + st / 2, h + 6 * d); path.lineTo(x + st, h); x += st }
        g.drawPath(path, fill)
        path.rewind()
        x = st / 2
        while (x < w) {
            path.moveTo(x, h - 4.4f * d); path.lineTo(x + 2.4f * d, h - 2.5f * d); path.lineTo(x, h - 0.6f * d); path.lineTo(x - 2.4f * d, h - 2.5f * d); path.close()
            x += st
        }
        fill.set(col("#f6e2a0"), 1f); g.drawPath(path, fill)
    }

    private companion object {
        val data: JSONObject by lazy { JSONObject(org.phoenicx.nova.platform.asset("seasons.json")) }
        fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }
        fun JSONArray.f(i: Int) = getDouble(i).toFloat()
        fun JSONObject.f(k: String) = getDouble(k).toFloat()
        fun JSONObject.f(k: String, other: Float) = if (has(k)) getDouble(k).toFloat() else other
    }
}
