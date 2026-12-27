package org.phoenicx.nova.ui.components

import org.phoenicx.nova.i18n.tr
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.phoenicx.nova.ui.theme.Nova

/**
 * Phones: long text (a story, a biography) shows [lines] lines with a small round arrow beside it.
 * Tap the arrow (or the text) and it opens in place to its full length; the arrow turns up, and
 * tapping again folds it back. Short text shows no arrow.
 */
@Composable
fun ExpandableText(
    text: String,
    style: TextStyle,
    color: Color,
    lines: Int,
    modifier: Modifier = Modifier,
) {
    var open by rememberSaveable(text) { mutableStateOf(false) }
    var overflows by remember(text) { mutableStateOf(false) }
    val canToggle = overflows || open
    val toggle = { open = !open }
    val quiet = remember { MutableInteractionSource() }
    Row(modifier.animateContentSize(tween(280)), verticalAlignment = Alignment.Bottom) {
        Text(
            text,
            style = style,
            color = color,
            maxLines = if (open) Int.MAX_VALUE else lines,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { if (!open) overflows = it.hasVisualOverflow },
            modifier = Modifier.weight(1f)
                .then(if (canToggle) Modifier.clickable(quiet, indication = null, onClick = toggle) else Modifier),
        )
        if (canToggle) {
            Spacer(Modifier.width(10.dp))
            val turn by animateFloatAsState(if (open) 180f else 0f, tween(280), label = "arrow")
            Box(
                Modifier.size(30.dp).clip(CircleShape)
                    .background(Color(0x1FFFFFFF))
                    .border(1.dp, Nova.Stroke, CircleShape)
                    .clickable(onClick = toggle),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.KeyboardArrowDown, if (open) tr("Show less") else tr("Show more"),
                    tint = Nova.Text, modifier = Modifier.size(22.dp).graphicsLayer { rotationZ = turn },
                )
            }
        }
    }
}
