package org.phoenicx.nova.live

import org.phoenicx.nova.platform.gfx.Bitmap
import org.phoenicx.nova.platform.gfx.Canvas
import org.phoenicx.nova.platform.gfx.LinearGradient
import org.phoenicx.nova.platform.gfx.Paint
import org.phoenicx.nova.platform.gfx.RadialGradient
import org.phoenicx.nova.platform.gfx.RectF
import org.phoenicx.nova.platform.gfx.Shader
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Checkroom
import androidx.compose.material.icons.outlined.ChildCare
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.Flight
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Newspaper
import androidx.compose.material.icons.outlined.Pets
import androidx.compose.material.icons.outlined.Radio
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.SelfImprovement
import androidx.compose.material.icons.outlined.SentimentVerySatisfied
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.SportsCricket
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.SportsSoccer
import androidx.compose.material.icons.outlined.TheaterComedy
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material.icons.outlined.TrendingUp
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import org.phoenicx.nova.i18n.tr
import org.phoenicx.nova.ui.theme.Nova

/** What a group's tile shows: a letter of its language or a picture of its subject, in a colour of its own */
class GroupLook(val color: Color, val letter: String?, val icon: ImageVector)

/** One look for each group; groups about the same subject get neighbouring colours, so no two tiles are the same */
fun groupLooks(names: List<String>): List<GroupLook> {
    val seen = HashMap<Any, Int>()
    return names.map { n ->
        val base = lookOf(n)
        val again = seen.merge(base.letter ?: base.icon.name, 1, Int::plus)!! - 1
        if (again == 0) base else GroupLook(turned(base.color, 34f * again), base.letter, base.icon)
    }
}

private class Subject(val icon: ImageVector, val color: Long, vararg val words: String)

/** (The first that fits: "Malayalam News" is about news, "Malayalam" alone is a language) */
private val subjects by lazy {
    listOf(
        Subject(Icons.Outlined.Radio, 0xFFFF8F5A, "radio"),
        Subject(Icons.Outlined.Newspaper, 0xFF4FA3FF, "news", "nachrichten", "noticias"),
        Subject(Icons.Outlined.MusicNote, 0xFFFF5FA8, "music", "song", "musik"),
        Subject(Icons.Outlined.AutoAwesome, 0xFFB07CFF, "anime"),
        Subject(Icons.Outlined.ChildCare, 0xFFFFC93C, "kid", "cartoon", "child", "kinder"),
        Subject(Icons.Outlined.SportsCricket, 0xFF5BD96A, "cricket"),
        Subject(Icons.Outlined.SportsSoccer, 0xFF3FD67E, "sport", "football", "soccer"),
        Subject(Icons.Outlined.Movie, 0xFF9B7BFF, "movie", "cinema", "film", "vod"),
        Subject(Icons.Outlined.TravelExplore, 0xFF2FD0D8, "infotain", "document", "science", "knowledge", "discover", "culture", "history"),
        Subject(Icons.Outlined.Pets, 0xFF8BD450, "animal", "nature", "wild", "outdoor"),
        Subject(Icons.Outlined.Checkroom, 0xFFFF7BD0, "fashion", "lifestyle", "beauty"),
        Subject(Icons.Outlined.SelfImprovement, 0xFFFFB45A, "relig", "devotion", "spirit", "bhakti", "faith"),
        Subject(Icons.Outlined.Restaurant, 0xFFFF7D55, "food", "cook"),
        Subject(Icons.Outlined.SentimentVerySatisfied, 0xFFFFD24A, "comedy"),
        Subject(Icons.Outlined.TrendingUp, 0xFF46D3A0, "business", "finance"),
        Subject(Icons.Outlined.Flight, 0xFF56C2FF, "travel"),
        Subject(Icons.Outlined.WbSunny, 0xFFFFC04A, "weather"),
        Subject(Icons.Outlined.School, 0xFF6FA8FF, "educat", "learn"),
        Subject(Icons.Outlined.ShoppingBag, 0xFFFF8A8A, "shop"),
        Subject(Icons.Outlined.DirectionsCar, 0xFFFF6B5E, "auto", "motor"),
        Subject(Icons.Outlined.SportsEsports, 0xFF8C86FF, "game", "gaming"),
        Subject(Icons.Outlined.TheaterComedy, 0xFFFF6FA0, "entertain", "drama", "series", "classic"),
    )
}

/** Language → a letter of its own alphabet, and a colour */
private val languages = listOf(
    Triple("malayalam", "മ", 0xFF2FD28F), Triple("tamil", "த", 0xFFFF5D5D), Triple("telugu", "తె", 0xFF35C6E8),
    Triple("kannada", "ಕ", 0xFFFFB52E), Triple("hindi", "हि", 0xFFFF7F3F), Triple("bengali", "অ", 0xFF56CF7C),
    Triple("bangla", "অ", 0xFF56CF7C), Triple("marathi", "म", 0xFFFF9340), Triple("gujarati", "ગ", 0xFFE96BFF),
    Triple("punjabi", "ਪ", 0xFFFFCF3F), Triple("odia", "ଓ", 0xFF5AB4FF), Triple("oriya", "ଓ", 0xFF5AB4FF),
    Triple("urdu", "ع", 0xFF36CFA0), Triple("arabic", "ع", 0xFF36CFA0), Triple("english", "En", 0xFF5C9DFF),
    Triple("german", "De", 0xFFFFC23F), Triple("deutsch", "De", 0xFFFFC23F), Triple("french", "Fr", 0xFF6F9BFF),
    Triple("spanish", "Es", 0xFFFF8656), Triple("italian", "It", 0xFF58CF7F), Triple("portuguese", "Pt", 0xFF4FCB8B),
    Triple("russian", "Я", 0xFF7FA6FF), Triple("chinese", "中", 0xFFFF6464), Triple("japanese", "あ", 0xFFFF7FA5),
    Triple("korean", "한", 0xFF6FB2FF),
)

private fun lookOf(name: String): GroupLook {
    if (name == tr("Favorites")) return GroupLook(Color(0xFFFF5F86), null, Icons.Outlined.Favorite)
    if (name == tr("Radio")) return GroupLook(Color(0xFFFF8F5A), null, Icons.Outlined.Radio)
    val words = name.lowercase().split(Regex("[^\\p{L}\\p{M}]+")).filter { it.isNotEmpty() }
    subjects.firstOrNull { s -> s.words.any { w -> words.any { it.startsWith(w) } } }?.let { return GroupLook(Color(it.color), null, it.icon) }
    // (Only a letter this device has a font for)
    languages.firstOrNull { it.first in words }?.takeIf { l -> l.second.all { org.phoenicx.nova.platform.gfx.hasGlyph(it) } }
        ?.let { return GroupLook(Color(it.third), it.second, Icons.Outlined.LiveTv) }
    // Anything else: a colour that always belongs to this name
    return GroupLook(turned(Color(0xFFFF6F6F), (name.hashCode() and 0xFFFF) % 360f), null, Icons.Outlined.LiveTv)
}

private fun turned(c: Color, degrees: Float): Color {
    val hsb = java.awt.Color.RGBtoHSB((c.red * 255).toInt(), (c.green * 255).toInt(), (c.blue * 255).toInt(), null)
    return Color(java.awt.Color.HSBtoRGB((hsb[0] + degrees / 360f) % 1f, hsb[1], hsb[2]))
}

/**
 * The tile behind a group's name: coloured light on the theme's own dark, rings and a glass shine, painted once into
 * a small picture. Over it the letter or picture, with its reflection on the floor.
 */
@Composable
fun BoxScope.GroupArt(look: GroupLook, focused: Boolean, index: Int) {
    // The group's colour, with a little of the theme in it
    val c = lerp(look.color, Nova.Cyan, 0.14f)
    val surface = Nova.Surface; val deep = Nova.BgDeep; val second = Nova.Violet
    val art = remember(c, surface, deep, second, index % 3) { paint(c, surface, deep, second, index % 3).asImageBitmap() }
    Image(art, null, contentScale = ContentScale.FillBounds, modifier = Modifier.matchParentSize())
    if (focused) Box(Modifier.matchParentSize().background(c.copy(alpha = 0.22f)))
    val ink = lerp(Color.White, c, 0.12f)
    // (The emblem stands in the middle of the rings: 0.33 of the height from the right, 0.34 from the top)
    BoxWithConstraints(Modifier.matchParentSize()) {
        val h = maxHeight; val mark = h * 0.40f
        Emblem(look, ink, mark, Modifier.align(Alignment.TopEnd).offset(x = -(h * 0.13f), y = h * 0.51f).graphicsLayer { scaleY = -0.8f; alpha = 0.13f })
        Emblem(look, ink, mark, Modifier.align(Alignment.TopEnd).offset(x = -(h * 0.13f), y = h * 0.14f))
    }
}

@Composable
private fun Emblem(look: GroupLook, ink: Color, size: Dp, modifier: Modifier) {
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        if (look.letter == null) Icon(look.icon, null, tint = ink, modifier = Modifier.size(size))
        else {
            val sp = with(LocalDensity.current) { (size * if (look.letter.length > 1) 0.8f else 0.96f).toSp() }
            Text(look.letter, style = TextStyle(fontSize = sp, lineHeight = sp * 1.3f, fontWeight = FontWeight.Bold), color = ink, maxLines = 1, softWrap = false,
                modifier = Modifier.wrapContentSize(unbounded = true))
        }
    }
}

private fun paint(c: Color, surface: Color, deep: Color, second: Color, turn: Int): Bitmap {
    val w = 384f; val h = 216f
    val b = Bitmap.createBitmap(w.toInt(), h.toInt(), Bitmap.Config.ARGB_8888)
    val canvas = Canvas(b)
    val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    val x = w - h * 0.33f; val y = h * 0.34f
    val clear = 0
    fun fill(s: Shader) { p.style = Paint.Style.FILL; p.shader = s; canvas.drawRect(0f, 0f, w, h, p) }
    fill(LinearGradient(w, 0f, 0f, h, lerp(surface, c, 0.52f).toArgb(), lerp(deep, c, 0.20f).toArgb(), Shader.TileMode.CLAMP))
    fill(RadialGradient(0f, h * 1.05f, h * 0.9f, lerp(c, second, 0.3f).copy(alpha = 0.26f).toArgb(), clear, Shader.TileMode.CLAMP))
    fill(RadialGradient(x, y, h * 0.95f, intArrayOf(c.copy(alpha = 0.62f).toArgb(), c.copy(alpha = 0.20f).toArgb(), c.copy(alpha = 0f).toArgb()), null, Shader.TileMode.CLAMP))
    // The light on the floor
    canvas.save(); canvas.translate(x, y + h * 0.224f); canvas.scale(1f, 0.22f)
    p.shader = RadialGradient(0f, 0f, h * 0.34f, c.copy(alpha = 0.55f).toArgb(), c.copy(alpha = 0f).toArgb(), Shader.TileMode.CLAMP)
    canvas.drawCircle(0f, 0f, h * 0.34f, p); canvas.restore()
    // Rings, as on the library's covers
    p.shader = null; p.style = Paint.Style.STROKE; p.strokeWidth = 2f
    val r = h * 0.36f; val ring = RectF(x - r, y - r, x + r, y + r)
    p.color = Color.White.copy(alpha = 0.10f).toArgb(); canvas.drawCircle(x, y, r, p)
    p.color = Color.White.copy(alpha = 0.05f).toArgb(); canvas.drawCircle(x, y, h * 0.5f, p)
    p.strokeWidth = 3f; p.strokeCap = Paint.Cap.ROUND
    p.color = Color.White.copy(alpha = 0.55f).toArgb(); canvas.drawArc(ring, 195f, 62f, false, p)
    p.color = Color.White.copy(alpha = 0.30f).toArgb(); canvas.drawArc(ring, 20f, 34f, false, p)
    // Glass: a slanted shine, in another place on each of three neighbours
    val m = w * (0.18f + 0.2f * turn)
    fill(LinearGradient(m - h * 0.55f, 0f, m + h * 0.55f, h * 0.5f,
        intArrayOf(0x00FFFFFF, 0x08FFFFFF, 0x26FFFFFF, 0x0DFFFFFF, 0x00FFFFFF), floatArrayOf(0f, 0.42f, 0.5f, 0.53f, 1f), Shader.TileMode.CLAMP))
    return b
}
