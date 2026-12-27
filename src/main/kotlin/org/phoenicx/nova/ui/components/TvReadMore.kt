package org.phoenicx.nova.ui.components

import org.phoenicx.nova.i18n.tr
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.phoenicx.nova.ui.theme.Nova
import org.phoenicx.nova.ui.theme.NovaType

/**
 * TV: a story or biography that opens in place, like on phones. Folded: a few lines and "▾ Read more".
 * OK opens it right there (the arrow turns up); while open, ▲ ▼ scroll the text; OK again folds it back.
 */
class TvReadMoreState {
    var open by mutableStateOf(false)
    var overflows by mutableStateOf(false)
    val scroll = ScrollState(0)
}

@Composable
fun rememberTvReadMore(key: Any?): TvReadMoreState = remember(key) { TvReadMoreState() }

/** Put on the card: OK opens / folds; while open, ▲ ▼ scroll the text (at the ends they move the highlight on as usual) */
@Composable
fun Modifier.tvReadMoreKeys(st: TvReadMoreState): Modifier {
    val scope = rememberCoroutineScope()
    val step = with(LocalDensity.current) { 96.dp.toPx() }
    return this.onPreviewKeyEvent { e ->
        if (!st.open || e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
        when (e.key) {
            Key.DirectionDown -> if (st.scroll.value < st.scroll.maxValue) {
                scope.launch { st.scroll.animateScrollBy(step, spring(dampingRatio = 1f, stiffness = 300f)) }; true
            } else false
            Key.DirectionUp -> if (st.scroll.value > 0) {
                scope.launch { st.scroll.animateScrollBy(-step, spring(dampingRatio = 1f, stiffness = 300f)) }; true
            } else false
            else -> false
        }
    }
}

/** Open or fold (folding goes back to the top of the text) */
suspend fun TvReadMoreState.toggle() {
    open = !open
    if (!open) scroll.scrollTo(0)
}

@Composable
fun TvReadMoreText(
    st: TvReadMoreState,
    text: String,
    style: TextStyle,
    color: Color,
    lines: Int,
    maxOpenHeight: Dp,
    focused: Boolean,
) {
    Column(Modifier.fillMaxWidth().animateContentSize(tween(280))) {
        if (st.open) {
            Box(Modifier.fillMaxWidth().heightIn(max = maxOpenHeight).verticalScroll(st.scroll)) {
                Text(text, style = style, color = color)
            }
        } else {
            Text(
                text, style = style, color = color, maxLines = lines, overflow = TextOverflow.Ellipsis,
                onTextLayout = { st.overflows = it.hasVisualOverflow },
            )
        }
        if (st.overflows || st.open) {
            Spacer(Modifier.height(8.dp))
            val turn by animateFloatAsState(if (st.open) 180f else 0f, tween(280), label = "arrow")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.KeyboardArrowDown, null,
                    tint = if (focused) Nova.Cyan else Color.White.copy(alpha = 0.6f),
                    modifier = Modifier.size(22.dp).graphicsLayer { rotationZ = turn },
                )
                Spacer(Modifier.width(4.dp))
                val canScroll = st.scroll.maxValue > 0
                Text(
                    when {
                        st.open && canScroll -> tr("▲ ▼ scroll · OK to close")
                        st.open -> tr("OK to close")
                        focused -> tr("Press OK to read more")
                        else -> tr("Read more")
                    },
                    style = NovaType.Label, color = if (focused) Color.White else Color.White.copy(alpha = 0.6f),
                )
            }
        }
    }
}
