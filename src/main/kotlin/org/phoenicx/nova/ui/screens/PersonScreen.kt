package org.phoenicx.nova.ui.screens

import org.phoenicx.nova.i18n.tr
import org.phoenicx.nova.ui.components.tvReadMoreKeys
import org.phoenicx.nova.ui.components.toggle
import org.phoenicx.nova.ui.theme.Lay
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Place
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.key
import kotlinx.coroutines.launch
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import org.phoenicx.nova.data.Item
import org.phoenicx.nova.ui.Navigator
import org.phoenicx.nova.ui.Screen
import org.phoenicx.nova.ui.components.CenterMessage
import org.phoenicx.nova.ui.components.GlassChip
import org.phoenicx.nova.ui.components.NovaLoader
import org.phoenicx.nova.ui.components.PosterCard
import org.phoenicx.nova.ui.components.SectionTitle
import org.phoenicx.nova.ui.components.api
import org.phoenicx.nova.ui.theme.Nova
import org.phoenicx.nova.ui.theme.NovaType
import org.phoenicx.nova.ui.theme.UiScale
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

private fun parseDate(s: String?): Calendar? {
    if (s.isNullOrBlank() || s.length < 10) return null
    return runCatching {
        val d = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(s.substring(0, 10)) ?: return null
        Calendar.getInstance().apply { time = d }
    }.getOrNull()
}

private fun prettyDate(c: Calendar): String = SimpleDateFormat(if (org.phoenicx.nova.i18n.I18n.code in setOf("zh", "ja")) "yyyy年M月d日" else "d MMMM yyyy", org.phoenicx.nova.i18n.I18n.locale).format(c.time)

private fun ageBetween(birth: Calendar, end: Calendar): Int {
    var age = end.get(Calendar.YEAR) - birth.get(Calendar.YEAR)
    // By month and day (the day's number in the year shifts in leap years)
    fun day(c: Calendar) = c.get(Calendar.MONTH) * 100 + c.get(Calendar.DAY_OF_MONTH)
    if (day(end) < day(birth)) age--
    return age
}

/** Actor / director page: photo, birth details, biography and everything they're in on your server. */
@Composable
fun PersonScreen(nav: Navigator, personId: String, name: String) {
    var person by remember { mutableStateOf<Item?>(null) }
    var works by remember { mutableStateOf<List<Item>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val firstCard = remember { FocusRequester() }
    val readMoreReq = remember { FocusRequester() }
    val bioScope = rememberCoroutineScope()

    LaunchedEffect(personId) {
        try {
            coroutineScope {
                val p = async { api.personWithBio(personId, name) }
                val w = async { api.filmography(personId) }
                works = w.await()
                person = p.await()
            }
        } catch (e: kotlinx.coroutines.CancellationException) { throw e
        } catch (e: Exception) {
            error = e.message ?: tr("Couldn't load")
            works = emptyList()
        }
    }
    LaunchedEffect(works) {
        if (!works.isNullOrEmpty()) { delay(120); runCatching { firstCard.requestFocus() } }
    }

    val list = works
    if (list == null) { NovaLoader(); return }
    if (error != null && list.isEmpty()) { CenterMessage(tr("Couldn't load {0}", name), error); return }

    val p = person
    val birth = parseDate(p?.premiereDate)
    val death = parseDate(p?.endDate)
    val nShows = list.count { it.isSeries }
    val nMovies = list.size - nShows
    val years = list.mapNotNull { it.year }.filter { it > 1880 }
    val span = if (years.isEmpty()) null else if (years.min() == years.max()) "${years.min()}" else "${years.min()}–${years.max()}"
    val bio = p?.overview?.takeIf { it.isNotBlank() }
    val photo = api.image(personId, "Primary", p?.primaryTag, 500)
    var filter by remember { mutableStateOf(0) } // 0 all · 1 movies · 2 shows
    val shown = when (filter) { 1 -> list.filter { !it.isSeries }; 2 -> list.filter { it.isSeries }; else -> list }

    Box(Modifier.fillMaxSize()) {
    // Fixed info panel on the left (never scrolls away) + movies grid on the right
    // Photo, dates and biography (TV: fixed panel on the left; phone: on top of the list)
    // TV: a compact top (photo beside name, dates and numbers) so the biography gets the room.
    // The biography sits on a glass card; the whole card takes the remote's highlight and OK opens
    // it in full.
    // TV biography, open or folded (opened: the photo and numbers fold away so the text gets the whole
    // height of the screen, with the name kept at the top)
    val bioSt = org.phoenicx.nova.ui.components.rememberTvReadMore(bio)
    val infoPanel: @Composable (androidx.compose.ui.unit.Dp) -> Unit = { panelH ->
        androidx.compose.animation.AnimatedVisibility(
            visible = bioSt.open,
            enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(220)) +
                androidx.compose.animation.expandVertically(androidx.compose.animation.core.tween(280)),
            exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(160)) +
                androidx.compose.animation.shrinkVertically(androidx.compose.animation.core.tween(280)),
        ) {
            Text(p?.name ?: name, style = NovaType.Title.copy(fontSize = 24.sp), color = Nova.Text, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(bottom = 12.dp))
        }
        androidx.compose.animation.AnimatedVisibility(
            visible = !bioSt.open,
            enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(220)) +
                androidx.compose.animation.expandVertically(androidx.compose.animation.core.tween(280)),
            exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(160)) +
                androidx.compose.animation.shrinkVertically(androidx.compose.animation.core.tween(280)),
        ) {
        Column {
        Row(verticalAlignment = Alignment.Top) {
            Box(
                Modifier
                    .size(width = 124.dp, height = 164.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Nova.SurfaceHi)
                    .border(1.dp, Nova.Stroke, RoundedCornerShape(18.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Text(name.take(1), style = NovaType.Display, color = Nova.TextDim)
                AsyncImage(
                    model = photo, contentDescription = name, contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter, modifier = Modifier.fillMaxSize(),
                )
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(p?.name ?: name, style = NovaType.Title.copy(fontSize = 24.sp), color = Nova.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(8.dp))
                if (birth != null) {
                    Text(tr("Born {0}", prettyDate(birth)), style = NovaType.Label, color = Nova.Text, maxLines = 1)
                    if (death == null) Text(tr("Age {0}", ageBetween(birth, Calendar.getInstance())), style = NovaType.Label, color = Nova.Cyan, maxLines = 1)
                }
                if (death != null) Text(tr("Died {0}", prettyDate(death)) + (birth?.let { " · ${ageBetween(it, death)}" } ?: ""),
                    style = NovaType.Label, color = Nova.Text, maxLines = 1)
                p?.locations?.firstOrNull()?.let { place ->
                    Spacer(Modifier.height(4.dp))
                    Text(place, style = NovaType.Label, color = Nova.TextDim, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Stats(nMovies, nShows, span, center = true)
        Spacer(Modifier.height(14.dp))
        }
        }
        if (bio == null) {
            Text(tr("No biography available."), style = NovaType.Label, color = Nova.TextFaint)
        } else {
            // Opens right here: OK unfolds it, ▲ ▼ scroll it, OK folds it again
            val st = bioSt
            org.phoenicx.nova.ui.components.FocusSurface(
                onClick = { bioScope.launch { st.toggle() } },
                modifier = Modifier.fillMaxWidth().tvReadMoreKeys(st),
                shape = RoundedCornerShape(18.dp), focusedScale = 1.02f, focusRequester = readMoreReq,
            ) { focused ->
                Column(
                    Modifier.fillMaxWidth()
                        .background(Color.Black.copy(alpha = if (focused) 0.62f else 0.50f))
                        .border(1.dp, Color.White.copy(alpha = if (focused) 0.0f else 0.10f), RoundedCornerShape(18.dp))
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Text(tr("BIOGRAPHY"), style = NovaType.Caption, color = Nova.Cyan)
                    Spacer(Modifier.height(6.dp))
                    org.phoenicx.nova.ui.components.TvReadMoreText(
                        st, bio, NovaType.Body.copy(fontSize = 14.sp, lineHeight = 21.sp), Color.White.copy(alpha = 0.90f),
                        lines = 9,
                        // name (~48) + card padding, caption and arrow line (~110) + a margin at the bottom
                        maxOpenHeight = (panelH - 190.dp).coerceAtLeast(140.dp), focused = focused,
                    )
                }
            }
        }
    }

    if (org.phoenicx.nova.ui.theme.Lay.phone) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(UiScale.posterWidth.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = Lay.listBottom(60.dp)),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
            modifier = Modifier.fillMaxSize().windowInsetsPadding(androidx.compose.foundation.layout.WindowInsets.displayCutout),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                PhoneHeader(p?.name ?: name, photo, birth, death, p?.locations?.firstOrNull(), nMovies, nShows, span)
            }
            if (bio != null) item(span = { GridItemSpan(maxLineSpan) }) {
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                        .background(Color(0x12FFFFFF))
                        .border(1.dp, Nova.Stroke, RoundedCornerShape(20.dp))
                        .padding(16.dp)
                ) {
                    Text(tr("BIOGRAPHY"), style = NovaType.Caption, color = Nova.Cyan)
                    Spacer(Modifier.height(8.dp))
                    org.phoenicx.nova.ui.components.ExpandableText(
                        bio, NovaType.Body.copy(fontSize = 14.sp, lineHeight = 22.sp), Nova.TextDim, lines = 5,
                    )
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    SectionTitle(tr("Movies & Shows · {0}", list.size))
                    if (nMovies > 0 && nShows > 0) {
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterPill(tr("All"), list.size, filter == 0) { filter = 0 }
                            FilterPill(tr("Movies"), nMovies, filter == 1) { filter = 1 }
                            FilterPill(tr("Shows"), nShows, filter == 2) { filter = 2 }
                        }
                    }
                    if (list.isEmpty()) {
                        Spacer(Modifier.height(16.dp))
                        Text(tr("Nothing on your server with this person yet."), style = NovaType.Body, color = Nova.TextDim)
                    }
                }
            }
            items(shown.size, key = { shown[it].id }) { i ->
                val item = shown[i]
                PosterCard(item, onClick = { nav.push(Screen.Detail(item.id)) }, width = UiScale.posterWidth, showTitle = true)
            }
        }
    } else {
    Row(Modifier.fillMaxSize().padding(start = 56.dp, top = 36.dp)) {
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.width(380.dp).fillMaxHeight()) {
            val panelH = maxHeight
            Column(Modifier.fillMaxSize().padding(end = 28.dp).verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
                infoPanel(panelH)
            }
        }

        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 56.dp)) {
                SectionTitle(tr("Movies & Shows"))
                Spacer(Modifier.weight(1f))
                GlassChip(tr("{0} titles on your server", list.size), accent = Nova.Violet)
            }
            if (list.isEmpty()) {
                Spacer(Modifier.height(20.dp))
                Text(tr("Nothing on your server with this person yet."), style = NovaType.Body, color = Nova.TextDim)
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(UiScale.posterWidth.dp),
                    contentPadding = PaddingValues(start = 4.dp, end = 56.dp, top = 16.dp, bottom = Lay.listBottom(60.dp)),
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                    verticalArrangement = Arrangement.spacedBy(22.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(list.size, key = { list[it].id }) { i ->
                        val item = list[i]
                        PosterCard(
                            item,
                            onClick = { nav.push(Screen.Detail(item.id)) },
                            width = UiScale.posterWidth,
                            showTitle = true,
                            focusRequester = if (i == 0) firstCard else null,
                        )
                    }
                }
            }
        }
    }
    }
    }
}

/** Phone: the person's photo large and soft behind them, a clear portrait, name, dates and numbers */
@Composable
private fun PhoneHeader(
    name: String, photo: String?, birth: Calendar?, death: Calendar?, place: String?,
    nMovies: Int, nShows: Int, span: String?,
) {
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp))) {
        // The photo again, big, blurred and faded into the page (blur on Android 12+)
        AsyncImage(
            model = photo, contentDescription = null, contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize().blur(28.dp).graphicsLayer { alpha = 0.55f },
        )
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Nova.Bg.copy(alpha = 0.25f), Nova.Bg.copy(alpha = 0.75f), Nova.Bg))))
        Column(
            Modifier.fillMaxWidth().padding(top = 26.dp, bottom = 8.dp, start = 16.dp, end = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier.size(width = 150.dp, height = 200.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Nova.SurfaceHi)
                    .border(1.5.dp, Color(0x40FFFFFF), RoundedCornerShape(22.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Text(name.take(1), style = NovaType.Display, color = Nova.TextDim)
                AsyncImage(photo, name, contentScale = ContentScale.Crop, alignment = Alignment.TopCenter, modifier = Modifier.fillMaxSize())
            }
            Spacer(Modifier.height(16.dp))
            Text(name, style = NovaType.Title.copy(fontSize = 26.sp), color = Nova.Text, maxLines = 2,
                overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            if (place != null) {
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.Icon(Icons.Outlined.Place, null, tint = Nova.TextFaint, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(place, style = NovaType.Label, color = Nova.TextDim, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                }
            }
            if (birth != null || death != null) {
                Spacer(Modifier.height(12.dp))
                @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
                androidx.compose.foundation.layout.FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (birth != null) GlassChip(tr("Born {0}", prettyDate(birth)))
                    if (birth != null && death == null) GlassChip(tr("Age {0}", ageBetween(birth, Calendar.getInstance())), accent = Nova.Cyan)
                    if (death != null) GlassChip(tr("Died {0}", prettyDate(death)) + (birth?.let { " · ${ageBetween(it, death)}" } ?: ""))
                }
            }
            Spacer(Modifier.height(18.dp))
            Stats(nMovies, nShows, span, center = true)
        }
    }
}

/** Movies · Shows · Years active, as three small numbers */
@Composable
private fun Stats(nMovies: Int, nShows: Int, span: String?, center: Boolean = false) {
    val cells = buildList {
        if (nMovies > 0) add("$nMovies" to if (nMovies == 1) tr("Movie") else tr("Movies"))
        if (nShows > 0) add("$nShows" to if (nShows == 1) tr("Show") else tr("Shows"))
        if (span != null) add(span to tr("Years"))
    }
    if (cells.isEmpty()) return
    Row(
        Modifier.then(if (center) Modifier.fillMaxWidth() else Modifier)
            .clip(RoundedCornerShape(16.dp)).background(Color(0x14FFFFFF))
            .border(1.dp, Nova.Stroke, RoundedCornerShape(16.dp))
            .padding(vertical = 10.dp, horizontal = 6.dp),
        horizontalArrangement = if (center) Arrangement.SpaceEvenly else Arrangement.spacedBy(18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        cells.forEach { (v, l) ->
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 8.dp)) {
                Text(v, style = NovaType.Title.copy(fontSize = 18.sp), color = Nova.Text, maxLines = 1)
                Text(l.uppercase(), style = NovaType.Caption.copy(fontSize = 10.sp), color = Nova.TextFaint, maxLines = 1)
            }
        }
    }
}

@Composable
private fun FilterPill(label: String, count: Int, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(18.dp))
            .background(if (on) Nova.Cyan.copy(alpha = 0.18f) else Color(0x14FFFFFF))
            .border(1.dp, if (on) Nova.Cyan.copy(alpha = 0.6f) else Nova.Stroke, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp)
    ) {
        Text("$label  $count", style = NovaType.Label, color = if (on) Nova.Text else Nova.TextDim, maxLines = 1)
    }
}
