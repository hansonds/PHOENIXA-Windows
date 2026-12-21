package org.phoenicx.nova.ui.components

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.currentCompositeKeyHash
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.phoenicx.nova.ui.theme.Lay

/**
 * Phones: the poster you tap grows into the title page's picture, and shrinks back into its
 * place when you go back. Only the tapped title takes part (the same title can be in several rows).
 */
object SharedPoster {
    /** "itemId#slot": the title, and which card on the page was tapped */
    var key by mutableStateOf<String?>(null)
    /** When a card was last tapped: a title page opened some other way (banner, notification) must not grow out of an old card */
    var tappedAt = 0L

    fun tap(slot: String) { key = slot; tappedAt = org.phoenicx.nova.platform.uptimeMillis() }

    /** For a title page that is just opening: the tapped card's slot, if it was this title, tapped just now */
    fun claim(id: String): String? = key?.takeIf {
        it.startsWith("$id#") && org.phoenicx.nova.platform.uptimeMillis() - tappedAt < 1500
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
val LocalSharedScope = compositionLocalOf<SharedTransitionScope?> { null }
val LocalAnimScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

/** A card's place on its page: the same on the way back, so the page shrinks into the very card tapped */
@Composable
fun posterSlot(id: String): String = "$id#${currentCompositeKeyHash}"

/**
 * [slot] = the card's [posterSlot]; null for the title page's picture (it matches whichever card of
 * that title was tapped). The same title can be on a page more than once (Continue watching and
 * Latest): only the tapped card takes part, or the animation has two places to go and does nothing.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.sharedPoster(id: String, slot: String? = null): Modifier {
    val shared = LocalSharedScope.current ?: return this
    val anim = LocalAnimScope.current ?: return this
    val key = SharedPoster.key ?: return this
    if (!Lay.phone || (if (slot != null) key != slot else !key.startsWith("$id#"))) return this
    return with(shared) {
        this@sharedPoster.sharedBounds(
            rememberSharedContentState("poster-$id"),
            anim,
            resizeMode = SharedTransitionScope.ResizeMode.RemeasureToBounds,
            clipInOverlayDuringTransition = OverlayClip(RoundedCornerShape(12.dp)),
        )
    }
}
