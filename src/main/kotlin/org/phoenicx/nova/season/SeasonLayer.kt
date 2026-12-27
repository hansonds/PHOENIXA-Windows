package org.phoenicx.nova.season

import org.phoenicx.nova.i18n.tr
import org.phoenicx.nova.platform.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import org.phoenicx.nova.ui.Navigator
import org.phoenicx.nova.ui.theme.Lay
import org.phoenicx.nova.ui.theme.Nova
import org.phoenicx.nova.ui.theme.NovaType

/**
 * A festival's decoration. It has no touch or focus of its own: everything around it works as always.
 * [on] false: it fades away and stands still, using nothing.
 */
@Composable
fun SeasonLayer(fest: Fest, on: Boolean, modifier: Modifier = Modifier, day: Int = Season.dayOf(fest), narrow: Boolean = Lay.phone) {
    val density = LocalDensity.current.density
    val light = false
    // "Animation effects" switched off in Windows: a still picture
    val still = remember { !org.phoenicx.nova.platform.WindowsRegion.animations }
    val art = remember(fest, density, narrow, day) { SeasonArt(Season.scene(fest), density, narrow, light).also { it.day = day } }
    var time by remember { mutableFloatStateOf(3.3f) }
    val alpha by animateFloatAsState(if (on) 1f else 0f, tween(500), label = "season")
    LaunchedEffect(art, on, still) {
        if (!on || still) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            // Fast screens (144, 165 Hz): 60 pictures a second are enough
            if (now - last < 14_000_000L) continue
            time += ((now - last) / 1e9f).coerceAtMost(0.1f)
            last = now
        }
    }
    Canvas(modifier.graphicsLayer { this.alpha = alpha }.clipToBounds()) {
        if (alpha > 0f) drawIntoCanvas { art.draw(org.phoenicx.nova.platform.gfx.Canvas(it.nativeCanvas), size.width, size.height, time) }
    }
}

/** "ഓണാശംസകൾ" */
@Composable
fun SeasonGreeting(fest: Fest, modifier: Modifier = Modifier) {
    val y = if (fest == Fest.NewYear) java.util.Calendar.getInstance().let { it.get(java.util.Calendar.YEAR) + if (it.get(java.util.Calendar.MONTH) == 11) 1 else 0 }.let { " $it" } else ""
    Text(
        fest.greetingIn(Season.region) + y, style = NovaType.Button, color = Color(0xFFFFE3A0), maxLines = 1,
        modifier = modifier.background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
            .border(1.dp, Color(0x66FFD479), RoundedCornerShape(16.dp)).padding(horizontal = 14.dp, vertical = 6.dp),
    )
}

/** While trying a festival on Home: says when it goes back, and ends it */
@Composable
fun SeasonTrialNotice(nav: Navigator, modifier: Modifier = Modifier) {
    val trial = Season.trial.value ?: return
    var left by remember(trial) { mutableIntStateOf((Season.TRIAL_MS / 1000).toInt()) }
    LaunchedEffect(trial) {
        while (true) {
            val ms = trial.endsAt - (System.nanoTime() / 1_000_000)
            if (ms <= 0) break
            left = ((ms + 999) / 1000).toInt()
            delay(200)
        }
        Season.endTrial(nav)
    }
    BackHandler { Season.endTrial(nav) }
    Text(
        tr("Only a preview: {0} goes away in {1} s", tr(trial.fest.title), left),
        style = NovaType.Button, color = Nova.Text, maxLines = 2,
        modifier = modifier.background(Nova.Surface.copy(alpha = 0.96f), RoundedCornerShape(22.dp))
            .border(1.dp, Nova.Cyan.copy(alpha = 0.6f), RoundedCornerShape(22.dp)).padding(horizontal = 20.dp, vertical = 11.dp),
    )
}
