package org.phoenicx.nova.ui.screens

import org.phoenicx.nova.i18n.tr
import org.phoenicx.nova.ui.components.wrapRowFocus

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import org.phoenicx.nova.data.Library
import org.phoenicx.nova.ui.Navigator
import org.phoenicx.nova.ui.Screen
import org.phoenicx.nova.ui.components.FocusSurface
import org.phoenicx.nova.ui.components.ShimmerBox
import org.phoenicx.nova.ui.components.TopNav
import org.phoenicx.nova.ui.components.api
import org.phoenicx.nova.ui.theme.Lay
import org.phoenicx.nova.ui.theme.Nova
import org.phoenicx.nova.ui.theme.NovaType

/** Phones: every library on one page (the bottom bar's "Library" tab), plus Favorites */
@Composable
fun LibrariesScreen(nav: Navigator) {
    // Something was added on the server: a new library or changed picture shows too
    val news = org.phoenicx.nova.notify.Push.news.intValue
    val newsAtOpen = androidx.compose.runtime.remember { news }
    LaunchedEffect(news) {
        if (news != newsAtOpen) runCatching { api.libraries() }.onSuccess { nav.showLibraries(it) }
    }
    val libs = nav.libraries.value.filter { it.collectionType in setOf("movies", "tvshows", "boxsets", null, "homevideos") }
    // Back from a library: the tile you opened gets the highlight again
    val gf = org.phoenicx.nova.ui.components.rememberGridFocus(nav, "libs", firstOnOpen = true)
    org.phoenicx.nova.ui.components.GridFocusEffect(gf, libs.isNotEmpty())

    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize()) {
        TopNav(nav, Screen.Libraries)
        PageHeader(tr("Library"), if (libs.isNotEmpty()) tr("{0} libraries", libs.size) else null) {}
        LazyVerticalGrid(
            // TV: the same size as the Continue Watching cards (follows the Card size setting); phone: two per row
            columns = if (Lay.phone) GridCells.Adaptive(160.dp) else GridCells.Adaptive((org.phoenicx.nova.ui.theme.UiScale.landscapeWidth * 0.8f).dp),
            contentPadding = PaddingValues(start = Lay.side, end = Lay.side, top = 14.dp, bottom = Lay.listBottom(40.dp) + if (Lay.phone) 60.dp else 0.dp),
            horizontalArrangement = Arrangement.spacedBy(if (Lay.phone) 12.dp else 20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            modifier = Modifier.fillMaxSize().wrapRowFocus(),
        ) {
            item(key = "fav") {
                Tile(tr("Favorites"), null, Icons.Filled.Favorite, gf.req(0), { gf.focused(0) }) { nav.push(Screen.Favorites) }
            }
            // Still on their way (NovaRoot asks until the server answers): empty tiles in their place
            if (!nav.librariesKnown.value) items(3, key = { "wait$it" }) {
                Column(Modifier.fillMaxWidth()) {
                    ShimmerBox(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(14.dp)))
                    Spacer(Modifier.height(26.dp))
                }
            }
            items(libs.size, key = { libs[it].id }) { i ->
                val lib = libs[i]
                Tile(lib.name, lib.primaryTag?.let { api.image(lib.id, "Primary", it, 640) }, iconFor(lib), gf.req(i + 1), { gf.focused(i + 1) }) {
                    nav.push(Screen.Lib(lib))
                }
            }
        }
    }
    // Phones: Search, just above the bottom bar, where the thumb is
    if (Lay.phone) Box(
        Modifier.align(Alignment.BottomEnd).windowInsetsPadding(WindowInsets.navigationBars).padding(end = Lay.side, bottom = 90.dp)
            .shadow(10.dp, CircleShape).size(56.dp).clip(CircleShape).background(Nova.AccentBrush).clickable { nav.push(Screen.Search) },
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.Outlined.Search, tr("Search"), tint = Nova.OnFocus, modifier = Modifier.size(26.dp)) }
    }
}

private fun iconFor(lib: Library): ImageVector = when (lib.collectionType) {
    "movies" -> Icons.Outlined.Movie
    "tvshows" -> Icons.Outlined.Tv
    "boxsets" -> Icons.Outlined.CollectionsBookmark
    else -> Icons.Outlined.VideoLibrary
}

/** Library picture on top, its name in small neat letters just below (nothing covers the picture) */
@Composable
private fun Tile(
    name: String, image: String?, icon: ImageVector,
    requester: androidx.compose.ui.focus.FocusRequester?, onFocus: () -> Unit, onClick: () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        FocusSurface(
            onClick = onClick, modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f), shape = RoundedCornerShape(14.dp),
            focusRequester = requester, onFocused = onFocus,
        ) { _ ->
            if (image != null) {
                ShimmerBox(Modifier.fillMaxSize())
                AsyncImage(image, name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else if (name == tr("Favorites")) {
                // Favorites: PHOENIXA's own picture (glowing heart), in the same style as library pictures
                androidx.compose.foundation.Image(
                    androidx.compose.ui.res.painterResource("drawable/lib_favorites.png"), name,
                    contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
                )
            } else {
                // No picture: a soft gradient with the icon in the middle
                Box(
                    Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Nova.Cyan.copy(alpha = 0.45f), Nova.Violet.copy(alpha = 0.35f)))),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(icon, null, tint = Color.White, modifier = Modifier.size(40.dp))
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = Nova.TextDim, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(6.dp))
            Text(name, style = NovaType.Label, color = Nova.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
