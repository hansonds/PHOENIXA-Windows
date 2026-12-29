package org.phoenicx.nova.platform.gfx

import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.GradientStyle
import org.jetbrains.skia.Image
import org.jetbrains.skia.Matrix33
import org.jetbrains.skia.PaintMode
import org.jetbrains.skia.PaintStrokeCap
import org.jetbrains.skia.PaintStrokeJoin
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Surface
import androidx.compose.ui.graphics.asSkiaPath
import androidx.compose.ui.graphics.toComposeImageBitmap
import kotlin.math.cos
import kotlin.math.sin

// The few parts of Android's drawing that the festival decorations use, on Skia (which Android draws with too).
// So season/SeasonArt.kt stays the same file as in the Android app.

/** A picture that is drawn into once, then only shown */
class Bitmap private constructor(val width: Int, val height: Int) {
    enum class Config { ARGB_8888 }
    internal val surface: Surface = Surface.makeRasterN32Premul(width, height)
    internal val image: Image by lazy { surface.makeImageSnapshot() }
    fun asImageBitmap(): androidx.compose.ui.graphics.ImageBitmap = image.toComposeImageBitmap()
    companion object { @Suppress("UNUSED_PARAMETER") fun createBitmap(w: Int, h: Int, c: Config) = Bitmap(maxOf(1, w), maxOf(1, h)) }
}

object Color {
    fun parseColor(s: String): Int = s.removePrefix("#").let { h -> (if (h.length == 6) "ff$h" else h).toLong(16).toInt() }
}

class Matrix {
    private var a = 1f; private var b = 0f; private var c = 0f   // x = a·x + b·y + c
    private var d = 0f; private var e = 1f; private var f = 0f   // y = d·x + e·y + f
    fun setTranslate(x: Float, y: Float) { a = 1f; b = 0f; c = x; d = 0f; e = 1f; f = y }
    fun postTranslate(x: Float, y: Float) { c += x; f += y }
    fun postScale(x: Float, y: Float) { a *= x; b *= x; c *= x; d *= y; e *= y; f *= y }
    fun postRotate(degrees: Float) {
        val r = Math.toRadians(degrees.toDouble()); val s = sin(r).toFloat(); val k = cos(r).toFloat()
        val na = k * a - s * d; val nb = k * b - s * e; val nc = k * c - s * f
        d = s * a + k * d; e = s * b + k * e; f = s * c + k * f
        a = na; b = nb; c = nc
    }
    internal fun skia() = Matrix33(a, b, c, d, e, f, 0f, 0f, 1f)
}

open class Shader internal constructor(internal val skia: org.jetbrains.skia.Shader) { enum class TileMode { CLAMP } }
private val smooth = GradientStyle(FilterTileMode.CLAMP, true, null)
private fun even(n: Int) = FloatArray(n) { it / (n - 1f) }

@Suppress("UNUSED_PARAMETER")
class LinearGradient(x1: Float, y1: Float, x2: Float, y2: Float, colors: IntArray, at: FloatArray?, mode: TileMode) :
    Shader(org.jetbrains.skia.Shader.makeLinearGradient(x1, y1, x2, y2, colors, at ?: even(colors.size), smooth)) {
    constructor(x1: Float, y1: Float, x2: Float, y2: Float, from: Int, to: Int, mode: TileMode) : this(x1, y1, x2, y2, intArrayOf(from, to), null, mode)
}

class RectF(val left: Float, val top: Float, val right: Float, val bottom: Float)

/** Is there a font on this PC with this letter? */
fun hasGlyph(c: Char): Boolean =
    runCatching { org.jetbrains.skia.FontMgr.default.matchFamilyStyleCharacter(null, org.jetbrains.skia.FontStyle.NORMAL, null, c.code) != null }.getOrDefault(false)

@Suppress("UNUSED_PARAMETER")
class RadialGradient(x: Float, y: Float, r: Float, colors: IntArray, at: FloatArray?, mode: TileMode) :
    Shader(org.jetbrains.skia.Shader.makeRadialGradient(x, y, r, colors, at ?: even(colors.size), smooth)) {
    constructor(x: Float, y: Float, r: Float, from: Int, to: Int, mode: TileMode) : this(x, y, r, intArrayOf(from, to), null, mode)
}

class Paint(flags: Int = 0) {
    enum class Style { FILL, STROKE }
    enum class Cap { ROUND }
    enum class Join { ROUND }
    internal val skia = org.jetbrains.skia.Paint().apply { isAntiAlias = flags and ANTI_ALIAS_FLAG != 0; isDither = flags and DITHER_FLAG != 0 }
    var color: Int by skia::color
    var alpha: Int by skia::alpha
    var strokeWidth: Float by skia::strokeWidth
    var style: Style = Style.FILL
        set(v) { field = v; skia.mode = if (v == Style.STROKE) PaintMode.STROKE else PaintMode.FILL }
    var strokeCap: Cap? = null
        set(v) { field = v; skia.strokeCap = PaintStrokeCap.ROUND }
    var strokeJoin: Join? = null
        set(v) { field = v; skia.strokeJoin = PaintStrokeJoin.ROUND }
    var shader: Shader? = null
        set(v) { field = v; skia.shader = v?.skia }
    companion object { const val ANTI_ALIAS_FLAG = 1; const val FILTER_BITMAP_FLAG = 2; const val DITHER_FLAG = 4 }
}

class Path(internal val skia: org.jetbrains.skia.Path = org.jetbrains.skia.Path()) {
    fun rewind() { skia.rewind() }
    fun moveTo(x: Float, y: Float) { skia.moveTo(x, y) }
    fun lineTo(x: Float, y: Float) { skia.lineTo(x, y) }
    fun quadTo(x1: Float, y1: Float, x2: Float, y2: Float) { skia.quadTo(x1, y1, x2, y2) }
    fun close() { skia.closePath() }
}

fun androidx.compose.ui.graphics.Path.asAndroidPath() = Path(asSkiaPath())

class Canvas(private val g: org.jetbrains.skia.Canvas) {
    constructor(b: Bitmap) : this(b.surface.canvas)
    fun save() { g.save() }
    fun restore() { g.restore() }
    fun translate(x: Float, y: Float) { g.translate(x, y) }
    fun scale(x: Float, y: Float) { g.scale(x, y) }
    fun rotate(degrees: Float) { g.rotate(degrees) }
    fun drawPath(p: Path, paint: Paint) { g.drawPath(p.skia, paint.skia) }
    fun drawCircle(x: Float, y: Float, r: Float, paint: Paint) { g.drawCircle(x, y, r, paint.skia) }
    fun drawLine(x1: Float, y1: Float, x2: Float, y2: Float, paint: Paint) { g.drawLine(x1, y1, x2, y2, paint.skia) }
    fun drawRect(l: Float, t: Float, r: Float, b: Float, paint: Paint) { g.drawRect(Rect.makeLTRB(l, t, r, b), paint.skia) }
    fun drawArc(r: RectF, from: Float, sweep: Float, center: Boolean, paint: Paint) { g.drawArc(r.left, r.top, r.right, r.bottom, from, sweep, center, paint.skia) }
    fun drawBitmap(b: Bitmap, x: Float, y: Float, paint: Paint) { image(b, x, y, paint) }
    fun drawBitmap(b: Bitmap, m: Matrix, paint: Paint) { g.save(); g.concat(m.skia()); image(b, 0f, 0f, paint); g.restore() }
    private fun image(b: Bitmap, x: Float, y: Float, paint: Paint) {
        val w = b.width.toFloat(); val h = b.height.toFloat()
        g.drawImageRect(b.image, Rect.makeWH(w, h), Rect.makeXYWH(x, y, w, h), SamplingMode.LINEAR, paint.skia, true)
    }
}
