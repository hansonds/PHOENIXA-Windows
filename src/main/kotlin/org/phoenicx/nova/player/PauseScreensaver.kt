package org.phoenicx.nova.player

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.SingletonImageLoader
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import org.phoenicx.nova.NovaApp
import org.phoenicx.nova.data.Item
import org.phoenicx.nova.ui.theme.NovaType

/** How long one picture fades into the next */
private const val FADE_MS = 900

/**
 * TV, video paused for a minute: a screensaver of wide pictures (backdrops) from the library, one
 * fading into the next every few seconds, each drifting slowly closer. The title's logo sits at the
 * bottom left, PHOENIXA's logo at the top right. Any button on the remote closes it (the activity
 * takes care of that), back to the paused video.
 */
@Composable
fun PauseScreensaver() {
    val app = NovaApp.instance
    val ctx = LocalPlatformContext.current
    var items by remember { mutableStateOf<List<Item>>(emptyList()) }
    var idx by remember { mutableIntStateOf(0) }
    val show = remember { Animatable(0f) }
    val hold = remember { app.prefs.saverSeconds * 1000L } // chosen in Settings
    LaunchedEffect(Unit) { show.animateTo(1f, tween(800)) }

    // Smaller pictures on low-memory sticks (Fire TV Stick 3rd gen…), where the video already uses most of it
    val width = 1920
    LaunchedEffect(Unit) {
        // Load a picture fully before showing it, so it never pops in half-drawn
        suspend fun ready(item: Item) {
            val url = app.api.backdrop(item, width) ?: return
            withTimeoutOrNull(6000) { SingletonImageLoader.get(ctx).execute(ImageRequest.Builder(ctx).data(url).build()) }
        }
        val list = runCatching { app.api.featured(40) }.getOrDefault(emptyList())
            .filter { app.api.backdrop(it) != null }
            .distinctBy { it.id }
            .shuffled()
        if (list.isEmpty()) return@LaunchedEffect
        ready(list[0])
        items = list
        var i = 0
        while (list.size > 1) {
            val next = (i + 1) % list.size
            val started = System.currentTimeMillis()
            ready(list[next])
            delay((hold - (System.currentTimeMillis() - started)).coerceAtLeast(0L))
            i = next; idx = next
        }
    }

    Box(
        Modifier.fillMaxSize()
            .graphicsLayer { alpha = show.value }
            .background(Color.Black)
    ) {
        if (items.isNotEmpty()) {
            Crossfade(targetState = idx, animationSpec = tween(FADE_MS), label = "saver") { k ->
                Slide(items[k], width, hold)
            }
        }
        // PHOENIXA's logo (bird above the name), straight on the picture: no shade behind it
        Image(
            painterResource("drawable/logo_saver.png"), "PHOENIXA",
            contentScale = ContentScale.Fit,
            modifier = Modifier.align(Alignment.TopEnd).padding(top = 14.dp, end = 26.dp).height(90.dp),
        )
    }
}

@Composable
private fun Slide(item: Item, width: Int, hold: Long) {
    val app = NovaApp.instance
    // A slow drift closer (gentle "Ken Burns" motion) for as long as the picture shows
    val zoom = remember { Animatable(1f) }
    LaunchedEffect(Unit) { zoom.animateTo(1.08f, tween((hold + FADE_MS * 2).toInt(), easing = LinearEasing)) }
    Box(Modifier.fillMaxSize()) {
        AsyncImage(
            model = app.api.backdrop(item, width), contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = zoom.value; scaleY = zoom.value },
        )
        // Darker towards the bottom left, so the logo always stands out
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(0.55f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.75f))
            )
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.horizontalGradient(0f to Color.Black.copy(alpha = 0.55f), 0.45f to Color.Transparent)
            )
        )
        val logo = app.api.logo(item, 800)
        Box(Modifier.align(Alignment.BottomStart).padding(start = 64.dp, bottom = 56.dp)) {
            if (logo != null) {
                AsyncImage(
                    model = logo, contentDescription = item.name,
                    contentScale = ContentScale.Fit, alignment = Alignment.BottomStart,
                    modifier = Modifier.widthIn(max = 460.dp).heightIn(max = 150.dp),
                )
            } else {
                Text(
                    item.name, style = NovaType.Display.copy(fontSize = 44.sp), color = Color.White,
                    maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 620.dp),
                )
            }
        }
    }
}
