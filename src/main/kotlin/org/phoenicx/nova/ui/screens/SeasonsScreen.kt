package org.phoenicx.nova.ui.screens

import org.phoenicx.nova.i18n.tr
import org.phoenicx.nova.platform.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import org.phoenicx.nova.season.Fest
import org.phoenicx.nova.season.Region
import org.phoenicx.nova.season.Season
import org.phoenicx.nova.season.SeasonGreeting
import org.phoenicx.nova.season.SeasonLayer
import org.phoenicx.nova.ui.Navigator
import org.phoenicx.nova.ui.Screen
import org.phoenicx.nova.ui.components.FocusSurface
import org.phoenicx.nova.ui.components.NovaButton
import org.phoenicx.nova.ui.components.TopNav
import org.phoenicx.nova.ui.theme.Lay
import org.phoenicx.nova.ui.theme.Nova
import org.phoenicx.nova.ui.theme.NovaType

/** Settings → Seasonal themes: whose festivals Home dresses up for, with a preview of each */
@Composable
fun SeasonsScreen(nav: Navigator) {
    val region = Season.region
    var pick by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf<Fest?>(null) }
    var lastOpen by rememberSaveable { mutableStateOf<String?>(null) }
    val chosen = remember { FocusRequester() }
    val row = remember { FocusRequester() }
    var landed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { repeat(15) { delay(100); if (landed) return@LaunchedEffect; runCatching { chosen.requestFocus() } } }
    var back by remember { mutableStateOf(0) }
    LaunchedEffect(back) { if (back > 0) { delay(80); runCatching { chosen.requestFocus() } } }
    // The box closed: the highlight goes back to the festival it was opened from
    LaunchedEffect(open) { if (open == null && lastOpen != null) { delay(80); runCatching { row.requestFocus() } } }
    val list = remember(region) {
        (if (region == Region.Off) Season.here.fests else region.fests).filter { Season.next(it) != null }.sortedBy { Season.next(it)!!.first }
    }

    Column(Modifier.fillMaxSize()) {
        TopNav(nav, Screen.Settings)
        PageHeader(tr("Seasonal themes"), null) {}
        LazyColumn(
            contentPadding = PaddingValues(start = Lay.side, end = Lay.side, top = 4.dp, bottom = Lay.listBottom(120.dp)),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Text(
                    tr("Decorates the Home banner on festival days, then goes away by itself. Your own theme and colours stay as they are, and nothing shows over a film."),
                    style = NovaType.Body, color = Nova.TextDim, modifier = Modifier.padding(bottom = 6.dp),
                )
                FocusSurface(
                    onClick = { pick = true }, modifier = Modifier.fillMaxWidth(), focusRequester = chosen,
                    shape = RoundedCornerShape(18.dp), focusedScale = 1.02f, onFocused = { landed = true },
                ) { focused ->
                    Row(
                        Modifier.fillMaxWidth().background(if (focused) Color(0x26FFFFFF) else Color(0x1AFFFFFF)).padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(tr("Whose festivals"), style = NovaType.Section, color = Nova.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(
                                when {
                                    Season.auto -> tr("Chosen by the place this device is in")
                                    region == Region.Off -> tr("Home stays plain on every day")
                                    else -> tr("Chosen by you. It stays like this wherever you are")
                                },
                                style = NovaType.Label, color = Nova.TextDim,
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(if (Season.auto) tr("Automatic · {0}", tr(region.title)) else tr(region.title), style = NovaType.Button, color = Nova.Cyan, maxLines = 3,
                            textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.widthIn(max = if (Lay.phone) 120.dp else 420.dp))
                    }
                }
                Text(
                    if (region == Region.Off) tr("Select a festival to see how it would look.") else tr("Its own festivals and the worldwide ones. Select one to see how it looks."),
                    style = NovaType.Label, color = Nova.TextDim, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                )
            }
            items(list, key = { it.name }) { f ->
                FocusSurface(
                    onClick = { lastOpen = f.name; open = f }, modifier = Modifier.fillMaxWidth(),
                    focusRequester = if (f.name == lastOpen) row else null, shape = RoundedCornerShape(18.dp), focusedScale = 1.02f,
                ) { focused ->
                    Row(
                        Modifier.fillMaxWidth().background(if (focused) Color(0x26FFFFFF) else Color(0x1AFFFFFF)).padding(horizontal = 18.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(tr(f.title), style = NovaType.Section, color = Nova.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            val local = f.localIn(region)
                            if (local != tr(f.title)) Text(local, style = NovaType.Label, color = Nova.TextDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Spacer(Modifier.width(12.dp))
                        val now = region != Region.Off && Season.now(region) == f
                        Text(if (now) tr("Now") else Season.dates(f), style = NovaType.Label, color = if (now) Nova.Cyan else Nova.TextDim, maxLines = 1)
                    }
                }
            }
        }
    }

    if (pick) {
        val all = listOf(null) + Region.entries.filter { it != Region.Off } + Region.Off
        org.phoenicx.nova.ui.components.OptionSheet(
            title = tr("Whose festivals"),
            options = all.map { r ->
                if (r == null) org.phoenicx.nova.ui.components.SheetOption(tr("Automatic"), tr("By the country this device is in: {0}", tr(Season.here.title)), Season.auto)
                else org.phoenicx.nova.ui.components.SheetOption(tr(r.title), "", !Season.auto && r == region)
            },
            onSelect = { i -> Season.choose(all[i]); lastOpen = null; pick = false; back++ },
            onDismiss = { pick = false; back++ },
        )
    }

    open?.let { f ->
        val tryIt = remember(f) { FocusRequester() }
        var got by remember(f) { mutableStateOf(false) }
        LaunchedEffect(f) { repeat(15) { delay(100); if (got) return@LaunchedEffect; runCatching { tryIt.requestFocus() } } }
        BackHandler { open = null }
        DialogFrame({ open = null }) {
            Text(tr(f.title), style = NovaType.Title, color = Nova.Text)
            Text(listOf(f.localIn(region), Season.dates(f)).filter { it != tr(f.title) }.joinToString(" · "), style = NovaType.Label, color = Nova.TextDim)
            Spacer(Modifier.height(12.dp))
            val shape = RoundedCornerShape(16.dp)
            Box(Modifier.fillMaxWidth().aspectRatio(if (Lay.phone) 1.05f else 2.05f).clip(shape).border(1.dp, Nova.Stroke, shape).background(Nova.Bg)) {
                AsyncImage(Season.picture, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Nova.Bg.copy(alpha = 0.25f), Nova.Bg.copy(alpha = 0.7f)))))
                SeasonLayer(f, on = true, modifier = Modifier.fillMaxSize(), day = 10)
                SeasonGreeting(f, Modifier.align(Alignment.BottomStart).padding(12.dp))
            }
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                NovaButton(tr("Try for 20 seconds"), Icons.Outlined.PlayArrow, primary = true, focusRequester = tryIt, onFocused = { got = true }) { open = null; Season.startTrial(f, nav) }
                NovaButton(tr("Close"), onFocused = { got = true }) { open = null }
            }
        }
    }
}
