package org.phoenicx.nova.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SpaceDashboard
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.ui.focus.focusProperties
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.layout
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import org.phoenicx.nova.data.Library
import org.phoenicx.nova.ui.Navigator
import org.phoenicx.nova.ui.Screen
import org.phoenicx.nova.ui.theme.Nova
import org.phoenicx.nova.ui.theme.NovaType
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun NovaWordmark() {
    // Stacked PHOENIXA logo (phoenix above the name), transparent background
    androidx.compose.foundation.Image(
        painter = androidx.compose.ui.res.painterResource("drawable/logo_stacked.png"),
        contentDescription = "PHOENIXA",
        modifier = Modifier.size(64.dp),
    )
}

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
fun TopNav(nav: Navigator, selected: Screen, modifier: Modifier = Modifier) {
    val selReq = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        if (nav.focusNavOnEnter) {
            delay(90)
            runCatching { selReq.requestFocus() }
            nav.focusNavOnEnter = false
        }
    }
    val libs = nav.libraries.value.filter { it.collectionType in setOf("movies", "tvshows", "boxsets", null, "homevideos") }
    val phone = org.phoenicx.nova.ui.theme.Lay.phone

    if (phone) {
        // Phone (portrait): a slim line in the space beside the camera: PHOENIXA letters on the left, the time on the right
        val cut = androidx.compose.foundation.layout.WindowInsets.displayCutout.asPaddingValues().calculateTopPadding()
        Row(
            modifier.fillMaxWidth().height(maxOf(cut, 28.dp) + 4.dp).padding(start = 18.dp, end = 18.dp, top = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            androidx.compose.foundation.Image(
                // The phoenix together with the name (one logo)
                painter = androidx.compose.ui.res.painterResource("drawable/logo_horizontal.png"),
                contentDescription = "PHOENIXA",
                contentScale = ContentScale.Fit,
                modifier = Modifier.height(24.dp),
            )
            Spacer(Modifier.weight(1f))
            // Small and neat: time, then the battery
            Clock()
            Spacer(Modifier.width(8.dp))
            BatteryBadge()
        }
        return
    }

    // TV / tablet: the same five places as the phone's bottom bar, always in the same spot (no scrolling)
    val inLibrary = selected == Screen.Libraries || selected is Screen.Lib || selected == Screen.Favorites
    val inProfile = selected == Screen.Settings || selected == Screen.Profiles || selected == Screen.Downloads
    val inAdd = selected == Screen.Torvia || selected is Screen.TorviaTitle
    data class NavItem(val label: String, val icon: ImageVector?, val avatar: Boolean, val sel: Boolean, val go: () -> Unit)
    val items = buildList {
        add(NavItem("Home", Icons.Outlined.Home, false, selected == Screen.Home) { if (selected != Screen.Home) nav.tab(Screen.Home) })
        add(NavItem("Library", Icons.Outlined.VideoLibrary, false, inLibrary) { if (selected != Screen.Libraries) nav.tab(Screen.Libraries) })
        add(NavItem("Search", Icons.Outlined.Search, false, selected == Screen.Search) { if (selected != Screen.Search) nav.tab(Screen.Search) })
        // Only on servers with the Torvia plugin
        if (nav.torvia.value != null) add(NavItem("Add", Icons.Outlined.AddCircleOutline, false, inAdd) { if (selected != Screen.Torvia) nav.tab(Screen.Torvia) })
        // Windows: server admins also get the Dashboard here (everyone else never sees it)
        if (nav.isAdmin.value) add(NavItem("Dashboard", Icons.Outlined.SpaceDashboard, false, selected == Screen.Dashboard) {
            if (selected != Screen.Dashboard) nav.tab(Screen.Dashboard)
        })
        add(NavItem("Profile", null, true, inProfile) { if (selected != Screen.Settings) nav.tab(Screen.Settings) })
    }
    val selIndex = items.indexOfFirst { it.sel }

    // Where each item sits, and which one has the remote's highlight
    val bounds = remember { androidx.compose.runtime.mutableStateMapOf<Int, Pair<Float, Float>>() }
    var focusIndex by remember { mutableStateOf(-1) }
    var barFocused by remember { mutableStateOf(false) }
    val target = if (barFocused && focusIndex >= 0) focusIndex else selIndex
    val tb = bounds[target]
    val d = androidx.compose.ui.platform.LocalDensity.current
    val spring = androidx.compose.animation.core.spring<androidx.compose.ui.unit.Dp>(dampingRatio = 0.78f, stiffness = 380f)
    val gx by androidx.compose.animation.core.animateDpAsState(with(d) { (tb?.first ?: 0f).toDp() }, spring, label = "gx")
    val gw by androidx.compose.animation.core.animateDpAsState(with(d) { (tb?.second ?: 0f).toDp() }, spring, label = "gw")
    val glassAlpha by androidx.compose.animation.core.animateFloatAsState(if (barFocused) 1f else 0f, label = "ga")

    Box(modifier.fillMaxWidth()) {
        // Logo on the left, the menu in the middle, the clock on the right: all on one line
        Box(
            Modifier
                .fillMaxWidth()
                .padding(start = 44.dp, end = 48.dp, top = 18.dp, bottom = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.align(Alignment.CenterStart)) { NovaWordmark() }
            Row(Modifier.align(Alignment.CenterEnd), verticalAlignment = Alignment.CenterVertically) {
                // Home: Watch together (SyncPlay) as its own round button, between the menu and the clock
                if (selected == org.phoenicx.nova.ui.Screen.Home) {
                    org.phoenicx.nova.syncplay.SyncPlayButton(null, iconOnly = true)
                    Spacer(Modifier.width(22.dp))
                }
                Clock(big = true)
            }
            Box(
                Modifier
                    .clip(RoundedCornerShape(26.dp))
                    .background(Nova.Surface.copy(alpha = 0.36f))
                    .border(1.dp, Nova.Stroke, RoundedCornerShape(26.dp))
                    // Coming up from the page, the highlight lands on the current page's item
                    .focusProperties { enter = { if (selIndex >= 0) selReq else FocusRequester.Default } }
                    .focusGroup()
                    .onFocusChanged { barFocused = it.hasFocus }
                    .padding(5.dp),
            ) {
                // The glass highlight: slides to whichever item is highlighted (or rests on the current page)
                if (tb != null) {
                    Box(
                        Modifier
                            .offset(x = gx)
                            .width(gw)
                            .height(40.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        androidx.compose.ui.graphics.lerp(Nova.Cyan.copy(alpha = 0.22f), Color.White.copy(alpha = 0.30f), glassAlpha),
                                        androidx.compose.ui.graphics.lerp(Nova.Violet.copy(alpha = 0.18f), Color.White.copy(alpha = 0.10f), glassAlpha),
                                    )
                                )
                            )
                            .border(
                                1.dp,
                                Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.15f + 0.55f * glassAlpha), Color.White.copy(alpha = 0.05f + 0.15f * glassAlpha))),
                                RoundedCornerShape(22.dp),
                            )
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    items.forEachIndexed { i, it ->
                        Box(Modifier.onGloballyPositioned { c ->
                            bounds[i] = c.positionInParent().x to c.size.width.toFloat()
                        }) {
                            NavPill(
                                it.label, it.sel, if (it.sel) selReq else null, it.icon, avatar = it.avatar,
                                onFocus = { focusIndex = i },
                                onClick = it.go,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NavPill(
    text: String, selected: Boolean, req: FocusRequester?, icon: ImageVector? = null,
    avatar: Boolean = false, onFocus: () -> Unit = {}, onClick: () -> Unit,
) {
    // The sliding glass highlight behind the pills shows where you are; the pill itself just brightens
    FocusSurface(
        onClick = onClick, shape = RoundedCornerShape(22.dp), focusedScale = 1.06f, borderWidth = 0.dp,
        glow = false, focusRequester = req, onFocused = onFocus, decorate = false,
    ) { focused ->
        val tint = if (focused) Color.White else if (selected) Nova.Text else Nova.TextDim
        Row(Modifier.height(40.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            if (avatar) {
                Box(Modifier.size(26.dp).clip(CircleShape).background(Nova.AccentBrush), contentAlignment = Alignment.Center) {
                    Text((org.phoenicx.nova.NovaApp.instance.prefs.userName ?: "?").take(1).uppercase(), style = NovaType.Label, color = Nova.OnFocus)
                    AsyncImage(api.userImage(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
                Spacer(Modifier.width(8.dp))
            } else if (icon != null) {
                Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
            }
            Text(text, style = NovaType.Button, maxLines = 1, softWrap = false, color = tint,
                fontWeight = if (focused || selected) FontWeight.SemiBold else FontWeight.Normal)
        }
    }
}

@Composable
private fun NavIcon(icon: ImageVector, selected: Boolean, req: FocusRequester?, onClick: () -> Unit) {
    FocusSurface(onClick = onClick, shape = CircleShape, focusedScale = 1.06f, borderWidth = 0.dp, glow = false, focusRequester = req) { focused ->
        Box(
            Modifier.size(40.dp).background(
                when {
                    focused -> Nova.Focus
                    selected -> Nova.Cyan.copy(alpha = 0.25f)
                    else -> Color.Transparent
                }
            ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, tint = if (focused) Nova.OnFocus else Nova.Text, modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
fun Clock(big: Boolean = false) {
    var now by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) {
        while (true) { now = Date(); delay(15_000) }
    }
    val fmt = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }
    Text(
        fmt.format(now),
        style = NovaType.Label.copy(fontSize = if (big) 17.sp else 13.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.5.sp),
        color = Nova.TextDim, maxLines = 1, softWrap = false,
    )
}

@Suppress("unused")
private fun Library.isVideo() = collectionType in setOf("movies", "tvshows")

/**
 * Phones: battery level after the clock, with the percentage inside it.
 * Green, orange below 15%, red below 10%, with a small bolt while charging. (Read from the phone; no permission needed.)
 */
@Composable
fun BatteryBadge() {
    var level by remember { mutableStateOf(-1) }
    var charging by remember { mutableStateOf(false) }
    // Windows laptops: read from the system every 30 s (a desktop PC with no battery shows nothing)
    LaunchedEffect(Unit) {
        while (true) {
            org.phoenicx.nova.platform.Battery.read()?.let { (l, c) -> level = l; charging = c } ?: run { level = -1 }
            delay(30_000)
        }
    }
    if (level < 0) return
    // Green normally, orange below 15%, red below 10%
    val fillColor = when {
        level < 10 -> Color(0xFFFF3B30)
        level < 15 -> Color(0xFFFF9F0A)
        else -> Color(0xFF34C759)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        // Battery shape with the percentage written inside it, and a small tip on the right
        Box(
            Modifier.size(31.dp, 14.dp)
                .border(1.dp, Nova.TextDim, RoundedCornerShape(4.dp))
                .padding(1.5.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                Modifier.fillMaxHeight().fillMaxWidth((level / 100f).coerceIn(0.08f, 1f))
                    .clip(RoundedCornerShape(2.5.dp))
                    .background(fillColor)
            )
            Row(Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically) {
                if (charging) Icon(Icons.Filled.Bolt, null, tint = Color.White, modifier = Modifier.size(8.dp))
                Text(
                    "$level",
                    style = NovaType.Label.copy(
                        fontSize = 8.5.sp, lineHeight = 9.sp, fontWeight = FontWeight.Bold,
                        shadow = androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = 0.6f), blurRadius = 3f),
                    ),
                    color = Color.White,
                    maxLines = 1,
                )
                Text("%", style = NovaType.Label.copy(fontSize = 6.5.sp, lineHeight = 9.sp, fontWeight = FontWeight.Bold), color = Color.White, maxLines = 1)
            }
        }
        Box(Modifier.padding(start = 1.dp).size(2.dp, 5.dp).clip(RoundedCornerShape(1.dp)).background(Nova.TextDim))
    }
}
