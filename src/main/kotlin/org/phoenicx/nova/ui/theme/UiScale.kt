package org.phoenicx.nova.ui.theme

import androidx.compose.ui.unit.dp

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import org.phoenicx.nova.NovaApp

/** Live UI options that change instantly from Settings. */
object UiScale {
    val labels = listOf("Small", "Medium", "Large")
    private val factors = listOf(0.82f, 1f, 1.18f)

    var cardSizeIndex by mutableIntStateOf(NovaApp.instance.prefs.cardSize.coerceIn(0, 2))
        private set

    val factor: Float get() = factors[cardSizeIndex]

    /** Base sizes at Medium (dp) */
    val posterWidth: Int get() = ((if (Lay.phone && !Lay.tablet) 108 else 128) * factor).toInt()
    val landscapeWidth: Int get() = (232 * factor).toInt()

    fun set(i: Int) {
        cardSizeIndex = i.coerceIn(0, 2)
        NovaApp.instance.prefs.cardSize = cardSizeIndex
    }

    /** Windows: size of everything on screen (Settings → Interface size): 0 = Smaller, 1 = Normal, 2 = Bigger */
    val interfaceLabels = listOf("Smaller", "Normal", "Bigger")
    var interfaceIndex by mutableIntStateOf(NovaApp.instance.prefs.interfaceSize.coerceIn(0, 2))
        private set

    fun setInterface(i: Int) {
        interfaceIndex = i.coerceIn(0, 2)
        NovaApp.instance.prefs.interfaceSize = interfaceIndex
    }
}

/** Layout values that differ between TV / landscape (wide) and phone / portrait (narrow, touch). */
object Lay {
    /**
     * Narrow portrait layout. Phones always use it; tablets use it when held upright and the
     * wide TV-style layout when turned sideways. Updated by MainActivity when the screen rotates.
     */
    private var narrowWindow: Boolean by androidx.compose.runtime.mutableStateOf(false)

    /** Windows: while the player is open, everything uses the big-screen (TV) layout, whatever the main window's size */
    val phone: Boolean get() = narrowWindow && !org.phoenicx.nova.player.PlayerHost.isOpen

    val tablet: Boolean get() = NovaApp.instance.isTablet

    /** Windows: the phone layout when the window is narrower than it is tall (like a tablet held upright) */
    fun update(widthPx: Int, heightPx: Int) {
        if (widthPx <= 0 || heightPx <= 0) return
        narrowWindow = widthPx < heightPx * 0.9f
    }

    /** Space to leave at the end of a list: phones keep it clear of the floating glass menu bar */
    fun listBottom(tv: androidx.compose.ui.unit.Dp): androidx.compose.ui.unit.Dp =
        if (phone) androidx.compose.ui.unit.max(tv, 124.dp) else tv

    /** Space between the screen edge and the content */
    val side: androidx.compose.ui.unit.Dp get() = when {
        !phone -> androidx.compose.ui.unit.Dp(56f)
        tablet -> androidx.compose.ui.unit.Dp(28f)
        else -> androidx.compose.ui.unit.Dp(16f)
    }
}
