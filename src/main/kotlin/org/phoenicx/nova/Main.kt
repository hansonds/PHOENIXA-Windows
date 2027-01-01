package org.phoenicx.nova

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.launch
import okio.Path.Companion.toOkioPath
import org.phoenicx.nova.platform.AppDirs
import org.phoenicx.nova.platform.AppLifecycle
import org.phoenicx.nova.platform.BackDispatcher
import org.phoenicx.nova.platform.BackHandler
import org.phoenicx.nova.platform.Notifier
import org.phoenicx.nova.platform.RefreshDispatcher
import org.phoenicx.nova.platform.ToastHost
import org.phoenicx.nova.player.PlayerActivity
import org.phoenicx.nova.player.PlayerHost
import org.phoenicx.nova.ui.Navigator
import org.phoenicx.nova.ui.Screen
import org.phoenicx.nova.ui.components.GlassLayer
import org.phoenicx.nova.ui.components.InputMode
import org.phoenicx.nova.ui.screens.DetailScreen
import org.phoenicx.nova.ui.screens.FavoritesScreen
import org.phoenicx.nova.ui.screens.HomeScreen
import org.phoenicx.nova.ui.screens.HomeState
import org.phoenicx.nova.ui.screens.LibraryScreen
import org.phoenicx.nova.ui.screens.LoginScreen
import org.phoenicx.nova.ui.screens.PersonScreen
import org.phoenicx.nova.ui.screens.SearchScreen
import org.phoenicx.nova.ui.screens.SettingsScreen
import org.phoenicx.nova.ui.theme.Lay
import org.phoenicx.nova.ui.theme.LocalWindowSizePx
import org.phoenicx.nova.ui.theme.NovaTheme

/** What the Android app's main screen (MainActivity) shared with the rest of the app */
object MainScreen {
    /** A title to open as soon as the app is showing (from a notification) */
    val pendingOpen = mutableStateOf<String?>(null)
    /** pendingOpen value meaning "the Downloads page" */
    const val DOWNLOADS = "#downloads"
}

fun main() {
    // Smooth, sharp drawing on high-DPI screens
    System.setProperty("sun.java2d.uiScale.enabled", "true")
    val app = NovaApp.create()
    app.startUp()
    SelfTest.signIn()
    // A phone can be the remote of this PC, like of a TV
    org.phoenicx.nova.remote.TvRemote.start()

    // Pictures: shared memory cache, and up to 250 MB on disk (oldest removed first)
    SingletonImageLoader.setSafe { ctx ->
        ImageLoader.Builder(ctx)
            .components { add(OkHttpNetworkFetcherFactory(callFactory = { app.api.http })) }
            .memoryCache { MemoryCache.Builder().maxSizePercent(ctx, 0.20).build() }
            .diskCache {
                org.phoenicx.nova.data.DailyCleanup.pictures(AppDirs.cache.resolve("images"))
                DiskCache.Builder().directory(AppDirs.cache.resolve("images").toOkioPath()).maxSizeBytes(250L * 1024 * 1024).build()
            }
            .crossfade(250)
            .build()
    }

    // The mouse's Back button, and which of mouse / keyboard was used last (for the highlight)
    java.awt.Toolkit.getDefaultToolkit().addAWTEventListener({ e ->
        when (e) {
            is java.awt.event.MouseEvent -> {
                if (e.id == java.awt.event.MouseEvent.MOUSE_MOVED) InputMode.moved(e.locationOnScreen)
                if (e.id == java.awt.event.MouseEvent.MOUSE_PRESSED) InputMode.keyboard = false
                if (e.id == java.awt.event.MouseEvent.MOUSE_RELEASED && e.button == 4) BackDispatcher.dispatch()
            }
        }
    }, java.awt.AWTEvent.MOUSE_EVENT_MASK or java.awt.AWTEvent.MOUSE_MOTION_EVENT_MASK)

    application {
        val prefs = app.prefs
        // Where the window was last time
        val saved = prefs.windowBounds?.split(',')?.mapNotNull { it.toIntOrNull() }?.takeIf { it.size == 5 }
        val state = rememberWindowState(
            placement = if (saved == null || saved[4] == 1) WindowPlacement.Maximized else WindowPlacement.Floating,
            position = if (saved != null && saved[4] == 0) WindowPosition(saved[0].dp, saved[1].dp) else WindowPosition(Alignment.Center),
            size = if (saved != null && saved[4] == 0) DpSize(saved[2].dp, saved[3].dp) else DpSize(1440.dp, 900.dp),
        )
        fun saveBounds() {
            val max = if (state.placement == WindowPlacement.Floating) 0 else 1
            val p = state.position
            prefs.windowBounds = listOf(
                if (p is WindowPosition.Absolute) p.x.value.toInt() else 100,
                if (p is WindowPosition.Absolute) p.y.value.toInt() else 100,
                state.size.width.value.toInt(), state.size.height.value.toInt(), max,
            ).joinToString(",")
        }
        val arrows = remember { org.phoenicx.nova.ui.components.ArrowKeys() }
        Window(
            onCloseRequest = {
                saveBounds()
                PlayerHost.shutdown()
                org.phoenicx.nova.remote.TvRemote.stop()
                Notifier.remove()
                exitApplication()
            },
            state = state,
            title = "PHOENIXA",
            onKeyEvent = { arrows.handle(it) },
            onPreviewKeyEvent = { e ->
                if (e.type == KeyEventType.KeyDown) when (e.key) {
                    Key.DirectionUp, Key.DirectionDown, Key.DirectionLeft, Key.DirectionRight, Key.Tab -> InputMode.keyboard = true
                    else -> {}
                }
                if (e.key == Key.Escape) { if (e.type == KeyEventType.KeyUp) org.phoenicx.nova.platform.EscKey.up() else if (!org.phoenicx.nova.platform.EscKey.fresh()) return@Window true }
                if (e.type != KeyEventType.KeyDown) return@Window false
                when {
                    // Esc (and Alt+←): Back, like the remote's Back button. Full screen and nothing to go back to: leave full screen
                    e.key == Key.Escape || (e.key == Key.DirectionLeft && e.isAltPressed) -> {
                        if (BackDispatcher.dispatch()) true
                        else if (state.placement == WindowPlacement.Fullscreen) { state.placement = WindowPlacement.Maximized; true }
                        else false
                    }
                    e.key == Key.F11 -> {
                        state.placement = if (state.placement == WindowPlacement.Fullscreen) WindowPlacement.Maximized else WindowPlacement.Fullscreen
                        true
                    }
                    e.key == Key.F5 -> RefreshDispatcher.dispatch()
                    // Ctrl+F: PHOENIXA's Search, from anywhere (like the remote's Search key)
                    e.key == Key.F && e.isCtrlPressed -> { org.phoenicx.nova.search.VoiceSearch.open(); true }
                    else -> false
                }
            },
        ) {
            remember {
                PlayerHost.mainWindow = window
                PlayerHost.blacken(window)
                window.minimumSize = java.awt.Dimension(480, 560)
                Notifier.bringToFront = {
                    javax.swing.SwingUtilities.invokeLater {
                        if (state.isMinimized) state.isMinimized = false
                        window.toFront(); window.requestFocus()
                    }
                }
                // Coming back to PHOENIXA after a while: Home and title pages refresh (Android's onResume)
                var leftAt = 0L
                window.addWindowFocusListener(object : java.awt.event.WindowFocusListener {
                    override fun windowGainedFocus(e: java.awt.event.WindowEvent) {
                        if (leftAt > 0 && System.currentTimeMillis() - leftAt > 30_000 && !PlayerHost.isOpen) AppLifecycle.resumed()
                        org.phoenicx.nova.season.Season.lookAgain() // (perhaps in another country now)
                    }
                    override fun windowLostFocus(e: java.awt.event.WindowEvent) { leftAt = System.currentTimeMillis() }
                })
                0
            }
            // The title bar belongs to the app: its colour follows the chosen theme; the player makes it black around a film
            val nova = org.phoenicx.nova.ui.theme.Nova
            // A clear tint of the theme's highlight colour, so each theme has its own bar
            val barColor = lerp(nova.Bg, nova.Cyan, 0.28f)
            val barText = nova.Text.compositeOver(barColor)
            LaunchedEffect(barColor, barText) {
                org.phoenicx.nova.platform.WindowLook.pageColours(window, barColor.toArgb() and 0xFFFFFF, barText.toArgb() and 0xFFFFFF)
            }
            LaunchedEffect(Unit) { org.phoenicx.nova.platform.WindowLook.icons(window) }
            arrows.Here()
            PlayerHost.pageFullscreen = { state.placement == WindowPlacement.Fullscreen }
            PlayerHost.leavePageFullscreen = { state.placement = WindowPlacement.Maximized }
            var sizePx by remember { mutableStateOf(IntSize.Zero) }
            Box(Modifier.fillMaxSize().onSizeChanged { sizePx = it; Lay.update(it.width, it.height) }) {
                CompositionLocalProvider(LocalWindowSizePx provides sizePx) {
                    NovaTheme {
                        Box {
                            NovaRoot()
                            // SyncPlay: its menu, its short messages, and opening the player when the group starts something
                            org.phoenicx.nova.syncplay.SyncPlaySheet()
                            org.phoenicx.nova.syncplay.SyncPlayNotice(
                                Alignment.BottomCenter,
                                Modifier.padding(bottom = if (Lay.phone) 96.dp else 40.dp),
                            )
                            val pending = org.phoenicx.nova.syncplay.SyncPlay.pendingStart.value
                            LaunchedEffect(pending) {
                                if (pending != null) {
                                    org.phoenicx.nova.syncplay.SyncPlay.pendingStart.value = null
                                    PlayerActivity.start(null, pending.first, pending.second, sync = true)
                                }
                            }
                            // Messages from the server owner (checked every minute while PHOENIXA is open)
                            org.phoenicx.nova.tv.ServerMessageBanner()
                            ToastHost()
                        }
                    }
                }
            }
            val scope = rememberCoroutineScope()
            LaunchedEffect(Unit) { org.phoenicx.nova.tv.ServerMessages.watch(scope) }
        }
    }
}

@Composable
fun NovaRoot() {
    val app = NovaApp.instance
    val prefs = app.prefs
    val nav = remember {
        val profiles = prefs.profiles
        val start = when {
            // More than one person on this PC: ask who's watching
            profiles.size > 1 -> Screen.Profiles
            app.api.isLoggedIn -> Screen.Home
            profiles.size == 1 -> { prefs.switchTo(profiles[0]); Screen.Home }
            else -> Screen.Login
        }
        Navigator(start)
    }
    var homeState by remember { mutableStateOf(HomeState()) }

    // Everything that belongs to the signed-in person starts fresh
    fun freshSession() {
        // A different person now: leave any watch party the previous one was in
        if (org.phoenicx.nova.syncplay.SyncPlay.inGroup) org.phoenicx.nova.syncplay.SyncPlay.leave()
        // Downloads and watch positions this person left waiting
        runCatching { org.phoenicx.nova.download.Downloads.resumePending() }
        org.phoenicx.nova.data.WatchPosition.sync()
        homeState = HomeState()
        nav.libraries.value = emptyList()
        nav.librariesKnown.value = false
        nav.torvia.value = null
        nav.libraryPos.clear()
    }

    BackHandler(enabled = nav.stack.size > 1) { nav.back() }
    org.phoenicx.nova.ui.components.PageBackState.shown = nav.stack.size > 1
    if (SelfTest.enabled) LaunchedEffect(Unit) { SelfTest.run(nav) }

    // Opened from a notification: show that title (or the Downloads page)
    val toOpen = MainScreen.pendingOpen.value
    LaunchedEffect(toOpen, nav.current) {
        val id = toOpen ?: return@LaunchedEffect
        if (nav.current == Screen.Login || nav.current == Screen.Profiles) return@LaunchedEffect
        MainScreen.pendingOpen.value = null
        nav.push(if (id == MainScreen.DOWNLOADS) Screen.Downloads else Screen.Detail(id))
    }

    // Search & Add (Torvia) status as soon as someone is signed in, whatever page opens first
    val onAppPage = nav.current != Screen.Login && nav.current != Screen.Profiles
    // While Home or a library is on the screen, look every minute for newly added titles
    val browsing = nav.current.let { it == Screen.Home || it == Screen.Libraries || it is Screen.Lib }
    LaunchedEffect(prefs.activeKey, browsing) {
        if (!browsing || !app.api.isLoggedIn) return@LaunchedEffect
        while (true) {
            // (Not while a film plays or the window is minimised)
            val min = ((PlayerHost.mainWindow as? java.awt.Frame)?.extendedState ?: 0) and java.awt.Frame.ICONIFIED != 0
            if (!PlayerHost.isOpen && !min) org.phoenicx.nova.notify.Push.look()
            kotlinx.coroutines.delay(60_000)
        }
    }
    LaunchedEffect(prefs.activeKey, onAppPage) {
        if (onAppPage && app.api.isLoggedIn && nav.torvia.value == null) nav.refreshTorvia()
    }

    // The person's libraries, whatever page opens first (a notification opens a title before Home has loaded);
    // asked again until the server answers
    LaunchedEffect(prefs.activeKey, onAppPage, nav.librariesKnown.value) {
        if (!onAppPage || nav.librariesKnown.value) return@LaunchedEffect
        // (Home asks for them itself: only step in when it hasn't got them)
        if (nav.current == Screen.Home) kotlinx.coroutines.delay(1500)
        var wait = 1500L
        while (app.api.isLoggedIn) {
            val got = try { app.api.libraries() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { null }
            if (got != null) { nav.showLibraries(got); break }
            kotlinx.coroutines.delay(wait)
            wait = (wait * 2).coerceAtMost(15_000)
        }
    }
    LaunchedEffect(prefs.activeKey, onAppPage) {
        if (onAppPage && app.api.isLoggedIn) org.phoenicx.nova.season.Season.share()
    }

    LaunchedEffect(Unit) { while (true) { org.phoenicx.nova.data.DailyCleanup.opened(); kotlinx.coroutines.delay(3_600_000) } }

    // Live TV the server has for this person: at once as last time, then asked now and every few minutes
    remember(prefs.activeKey) { org.phoenicx.nova.live.LiveTv.person(prefs.activeKey); 0 }
    LaunchedEffect(prefs.activeKey, onAppPage) {
        if (!onAppPage || !app.api.isLoggedIn) return@LaunchedEffect
        while (true) { org.phoenicx.nova.live.LiveTv.askServer(); kotlinx.coroutines.delay(180_000) }
    }

    // TV: "Home" on the phone
    val goHome = org.phoenicx.nova.remote.TvRemote.home.intValue
    val homeSeen = remember { intArrayOf(goHome) }
    LaunchedEffect(goHome) {
        if (goHome == homeSeen[0]) return@LaunchedEffect
        homeSeen[0] = goHome
        if (nav.current != Screen.Login && nav.current != Screen.Profiles) nav.tab(Screen.Home)
    }

    // Ctrl+F (or the Search key): go to the Search page
    val voiceAsk = org.phoenicx.nova.search.VoiceSearch.pending.value
    LaunchedEffect(voiceAsk, nav.current) {
        val ask = voiceAsk ?: return@LaunchedEffect
        if (nav.current == Screen.Login || nav.current == Screen.Profiles) return@LaunchedEffect
        ask.query?.let { nav.searchQuery = it }
        if (nav.current != Screen.Search) nav.push(Screen.Search)
    }

    // Narrow window (phone layout): a bottom bar (Home · Library · Search · Add · Profile) on the main pages
    val showBottom = Lay.phone && nav.current != Screen.Login && nav.current != Screen.Profiles
    // The shared glass pane that glides between highlighted cards (mouse pointer or keyboard)
    val glass = remember { org.phoenicx.nova.ui.components.GlassState() }
    // Opening another page: the glass must not stay on the picked card while the old page fades away
    remember(nav.current) { glass.leavePage(); 0 }
    CompositionLocalProvider(
        org.phoenicx.nova.ui.components.LocalGlass provides (if (app.isTv || app.isDesktop) glass else null)
    ) {
    // Every list and grid scrolls calmly: only when the next tile would be off-screen, and just enough.
    org.phoenicx.nova.ui.components.EdgeScroll(48.dp, 48.dp) {
    // Narrow window: the menu bar floats over the page as frosted glass (the page shows through, blurred)
    val haze = remember { dev.chrisbanes.haze.HazeState() }
    Box(Modifier.fillMaxSize()) {
    androidx.compose.animation.SharedTransitionLayout(Modifier.fillMaxSize()) {
    CompositionLocalProvider(org.phoenicx.nova.ui.components.LocalSharedScope provides this) {
    AnimatedContent(
        targetState = nav.current,
        transitionSpec = {
            // Phone layout: a little longer, so a clicked poster can grow smoothly into its page
            if (Lay.phone) fadeIn(tween(320)) togetherWith fadeOut(tween(260))
            else fadeIn(tween(180)) togetherWith fadeOut(tween(120))
        },
        label = "screens",
        modifier = Modifier.fillMaxSize().then(if (showBottom) Modifier.hazeSource(haze) else Modifier),
    ) { screen ->
        CompositionLocalProvider(org.phoenicx.nova.ui.components.LocalAnimScope provides this) {
        when (screen) {
            Screen.Login -> LoginScreen(
                onLoggedIn = { freshSession(); nav.reset(Screen.Home) },
                // Adding a profile: Back returns to "Who's watching?" (and keeps the previous sign-in)
                onCancel = if (prefs.profiles.isNotEmpty()) ({
                    prefs.profiles.firstOrNull { it.key == prefs.activeKey }?.let { prefs.switchTo(it) }
                        ?: prefs.profiles.firstOrNull()?.let { prefs.switchTo(it) }
                    nav.reset(Screen.Profiles)
                }) else null,
            )
            Screen.Profiles -> org.phoenicx.nova.ui.screens.ProfilesScreen(
                onChoose = { p ->
                    val same = p.key == prefs.activeKey && app.api.isLoggedIn
                    prefs.switchTo(p)
                    if (!same) freshSession()
                    if (same && nav.stack.size > 1) nav.back() else nav.reset(Screen.Home)
                },
                onAdd = { prefs.prepareNewSignIn(); nav.reset(Screen.Login) },
                onBack = if (nav.stack.size > 1) ({ if (app.api.isLoggedIn) nav.back() }) else null,
            )
            Screen.Home -> HomeScreen(nav, homeState)
            is Screen.Lib -> LibraryScreen(nav, screen.library)
            Screen.Search -> SearchScreen(nav)
            Screen.Favorites -> FavoritesScreen(nav)
            Screen.Libraries -> org.phoenicx.nova.ui.screens.LibrariesScreen(nav)
            Screen.Settings -> SettingsScreen(nav, onSignOut = {
                val tok = prefs.token
                val me = prefs.profiles.firstOrNull { it.key == prefs.activeKey }
                kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch { app.api.logout(tok) }
                if (me != null) prefs.removeProfile(me) else prefs.signOut()
                freshSession()
                nav.reset(if (prefs.profiles.isNotEmpty()) Screen.Profiles else Screen.Login)
            })
            is Screen.Detail -> DetailScreen(nav, screen.itemId)
            Screen.Downloads -> org.phoenicx.nova.ui.screens.DownloadsScreen(nav)
            Screen.Playlists -> org.phoenicx.nova.live.PlaylistsScreen(nav)
            Screen.LiveTv -> org.phoenicx.nova.live.LiveTvScreen(nav)
            is Screen.LiveGroup -> org.phoenicx.nova.live.LiveGroupScreen(nav, screen.name)
            Screen.Seasons -> org.phoenicx.nova.ui.screens.SeasonsScreen(nav)
            Screen.Remote -> {} // (that page is the phone's)
            Screen.Dashboard -> org.phoenicx.nova.ui.screens.DashboardScreen(nav)
            is Screen.Person -> PersonScreen(nav, screen.id, screen.name)
            Screen.Torvia -> org.phoenicx.nova.ui.screens.TorviaScreen(nav)
            is Screen.TorviaTitle -> org.phoenicx.nova.ui.screens.TorviaTitleScreen(nav, screen.type, screen.tmdbId, screen.name)
        }
        }
    }
    }
    }
    if (showBottom) org.phoenicx.nova.ui.components.BottomNav(nav, haze, Modifier.align(Alignment.BottomCenter))
    // Pages without the top bar (title, actor; the others have it beside their name, see PageBack): a Back button for the mouse (Esc works too)
    val cur = nav.current
    if (nav.stack.size > 1 && (cur is Screen.Detail || cur is Screen.Person)) {
        org.phoenicx.nova.ui.components.BackPill({ nav.back() }, Modifier.align(Alignment.TopStart).padding(14.dp))
    }
    if (app.isTv || app.isDesktop) GlassLayer(glass)
    org.phoenicx.nova.season.SeasonTrialNotice(nav, Modifier.align(Alignment.BottomCenter)
        .padding(start = 16.dp, end = 16.dp, bottom = if (showBottom) 128.dp else 28.dp))
    }
    }
    }
}
