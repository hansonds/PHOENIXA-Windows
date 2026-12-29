package org.phoenicx.nova.ui.components

import org.phoenicx.nova.i18n.tr
import dev.chrisbanes.haze.hazeEffect
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import org.phoenicx.nova.NovaApp
import org.phoenicx.nova.ui.Navigator
import org.phoenicx.nova.ui.Screen
import org.phoenicx.nova.ui.theme.Nova
import org.phoenicx.nova.ui.theme.NovaType

/** Phones (portrait): Home · Library · Search · Add · Profile at the bottom, easy to reach with a thumb */
@Composable
fun BottomNav(nav: Navigator, haze: dev.chrisbanes.haze.HazeState? = null, modifier: Modifier = Modifier) {
    val current = nav.current
    val torvia = nav.torvia.value
    val inLibrary = current == Screen.Libraries || current is Screen.Lib || current == Screen.Favorites
    val inLive = current == Screen.LiveTv || current is Screen.LiveGroup
    val inAdd = current == Screen.Torvia || current is Screen.TorviaTitle

    // A floating bar of frosted glass: the page shows through it, blurred (Android 12+; older phones get a tinted bar)
    val shape = RoundedCornerShape(26.dp)
    Box(modifier.fillMaxWidth()) {
    // A layer under the bar (not around it): taps beside or below the bar stop here and never reach
    // the page behind; taps on the bar go to its buttons as usual. Nothing is consumed, so the
    // buttons' own taps are never cancelled.
    Box(Modifier.matchParentSize().pointerInput(Unit) {
        awaitPointerEventScope { while (true) awaitPointerEvent() }
    })
    androidx.compose.foundation.layout.BoxWithConstraints(
        Modifier
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(start = 12.dp, end = 12.dp, bottom = 10.dp)
            .fillMaxWidth()
            .height(66.dp)
            .clip(shape)
            .then(
                if (haze != null) Modifier.hazeEffect(haze, style = dev.chrisbanes.haze.HazeStyle(
                    backgroundColor = Nova.BgDeep,
                    tint = dev.chrisbanes.haze.HazeTint(Nova.BgDeep.copy(alpha = 0.55f)),
                    blurRadius = 24.dp,
                    noiseFactor = 0f,
                )) else Modifier.background(Nova.BgDeep.copy(alpha = 0.97f))
            )
            .border(1.dp, Color(0x1FFFFFFF), shape)
            .padding(horizontal = 6.dp),
    ) {
        // Every place in the bar has the same width, and every name the same size: the one at which the longest fits
        val names = listOfNotNull(tr("Home"), tr("Library"), tr("Live TV").takeIf { org.phoenicx.nova.live.LiveTv.source != null }, tr("Search"), tr("Add").takeIf { torvia != null }, tr("Profile"))
        val scale = remember(names, maxWidth) { androidx.compose.runtime.mutableFloatStateOf(1f) }
        val now = scale.floatValue
        val style = TabText.copy(fontSize = (if (names.size > 5) 10.5.sp else 11.sp) * now)
        // (A name that doesn't fit makes all of them a little smaller: one step at a time, however many don't fit)
        val fit: (androidx.compose.ui.text.TextLayoutResult) -> Unit = { if (scale.floatValue == now && now > 0.66f && (it.hasVisualOverflow || it.isLineEllipsized(0))) scale.floatValue = now - 0.05f }
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        Tab(tr("Home"), Icons.Filled.Home, Icons.Outlined.Home, current == Screen.Home, style, fit) { nav.tab(Screen.Home) }
        // Every library (and Favorites) on one page
        Tab(tr("Library"), Icons.Filled.VideoLibrary, Icons.Outlined.VideoLibrary, inLibrary, style, fit) {
            if (current != Screen.Libraries) nav.tab(Screen.Libraries)
        }
        // Live TV, only when there are channels (as in the TV's menu)
        if (org.phoenicx.nova.live.LiveTv.source != null) {
            Tab(tr("Live TV"), Icons.Filled.LiveTv, Icons.Outlined.LiveTv, inLive, style, fit) { if (current != Screen.LiveTv) nav.tab(Screen.LiveTv) }
        }
        Tab(tr("Search"), Icons.Filled.Search, Icons.Outlined.Search, current == Screen.Search, style, fit) { if (current != Screen.Search) nav.tab(Screen.Search) }
        // "Add", right after Search: only on servers with the Torvia plugin
        if (torvia != null) {
            Tab(tr("Add"), Icons.Filled.AddCircle, Icons.Outlined.AddCircleOutline, inAdd, style, fit) { if (current != Screen.Torvia) nav.tab(Screen.Torvia) }
        }
        ProfileTab(current == Screen.Settings || current == Screen.Profiles, style, fit) { if (current != Screen.Settings) nav.tab(Screen.Settings) }
        }
    }
    }
}

/** (Exactly as high as its letters, so icon and name together stand in the middle of the bar) */
private val TabText = NovaType.Label.copy(
    letterSpacing = 0.sp, lineHeight = 14.sp,
    lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center, androidx.compose.ui.text.style.LineHeightStyle.Trim.None),
)

@Composable
private fun TabName(label: String, style: androidx.compose.ui.text.TextStyle, color: Color, fit: (androidx.compose.ui.text.TextLayoutResult) -> Unit) =
    Text(label, style = style, color = color, maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, onTextLayout = fit,
        // (A little air between two names)
        modifier = Modifier.padding(horizontal = 1.5.dp))

@Composable
private fun androidx.compose.foundation.layout.RowScope.Tab(
    label: String, on: ImageVector, off: ImageVector, selected: Boolean, style: androidx.compose.ui.text.TextStyle, fit: (androidx.compose.ui.text.TextLayoutResult) -> Unit, onClick: () -> Unit,
) {
    val tint by animateColorAsState(if (selected) Nova.Cyan else Nova.TextDim, label = "tab")
    Column(
        Modifier.weight(1f).fillMaxSize()
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            // (Six of them on a narrow phone: a little closer together)
            Modifier.padding(horizontal = 1.dp).widthIn(max = 52.dp).fillMaxWidth().height(30.dp).clip(RoundedCornerShape(15.dp))
                .background(if (selected) Nova.Cyan.copy(alpha = 0.16f) else Color.Transparent),
            contentAlignment = Alignment.Center,
        ) {
            Icon(if (selected) on else off, label, tint = tint, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.height(3.dp))
        TabName(label, style, tint, fit)
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.ProfileTab(selected: Boolean, style: androidx.compose.ui.text.TextStyle, fit: (androidx.compose.ui.text.TextLayoutResult) -> Unit, onClick: () -> Unit) {
    val prefs = NovaApp.instance.prefs
    val tint by animateColorAsState(if (selected) Nova.Cyan else Nova.TextDim, label = "tab")
    Column(
        Modifier.weight(1f).fillMaxSize()
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.height(30.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier.size(23.dp).clip(CircleShape).background(Nova.AccentBrush)
                    .border(if (selected) 2.dp else 0.dp, Nova.Cyan, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text((prefs.userName ?: "?").take(1).uppercase(), style = NovaType.Label.copy(fontSize = 11.sp), color = Nova.OnFocus)
                AsyncImage(NovaApp.instance.api.userImage(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
        }
        Spacer(Modifier.height(3.dp))
        TabName(tr("Profile"), style, tint, fit)
    }
}
