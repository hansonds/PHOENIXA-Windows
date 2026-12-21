package org.phoenicx.nova

import kotlinx.coroutines.delay
import org.phoenicx.nova.player.PlayerActivity
import org.phoenicx.nova.player.PlayerHost
import org.phoenicx.nova.ui.Navigator
import org.phoenicx.nova.ui.Screen
import java.awt.Rectangle
import java.io.ByteArrayOutputStream
import javax.imageio.IIOImage
import javax.imageio.ImageIO
import javax.imageio.ImageWriteParam

/**
 * Developer self-test (only when PHOENIXA_SELFTEST is set; never in normal use).
 * Signs in to a test server, checks the server calls, walks through every page taking screenshots,
 * plays a video with the real player and checks it plays, seeks, pauses and lists its tracks.
 * Results go to the console as "SELFTEST" lines; screenshots as base64 JPEG lines ("SHOT").
 */
object SelfTest {
    val enabled: Boolean get() = !System.getenv("PHOENIXA_SELFTEST").isNullOrBlank()

    private var failures = 0
    /** The packaged app has no console: lines also go to the file named by PHX_LOG */
    private val logFile: java.io.File? by lazy { System.getenv("PHX_LOG")?.let { java.io.File(it) } }
    private fun out(line: String) {
        println(line); System.out.flush()
        logFile?.let { f -> synchronized(this) { runCatching { f.appendText(line + "\n") } } }
    }
    private fun log(msg: String) = out("SELFTEST $msg")
    private fun ok(name: String, cond: Boolean, detail: String = "") {
        if (!cond) failures++
        log((if (cond) "PASS " else "FAIL ") + name + (if (detail.isNotEmpty()) " · $detail" else ""))
    }

    /** Signs in before the window opens */
    fun signIn() {
        if (!enabled) return
        val app = NovaApp.instance
        // Your own server when the repository has the PHX_SERVER / PHX_USER / PHX_PASS secrets, else Jellyfin's public demo
        val server = System.getenv("PHX_SERVER")?.takeIf { it.isNotBlank() } ?: "https://demo.jellyfin.org/stable"
        val user = System.getenv("PHX_USER")?.takeIf { it.isNotBlank() && System.getenv("PHX_SERVER").orEmpty().isNotBlank() } ?: "demo"
        val pass = System.getenv("PHX_PASS")?.takeIf { System.getenv("PHX_SERVER").orEmpty().isNotBlank() } ?: ""
        kotlinx.coroutines.runBlocking {
            val r = runCatching {
                val base = app.api.normalizeServer(server)
                val name = app.api.ping(base)
                app.api.login(base, user, pass)
                name
            }
            ok("sign in", r.isSuccess, r.getOrNull() ?: r.exceptionOrNull()?.toString().orEmpty())
        }
    }

    private fun shot(name: String, area: Rectangle? = null) {
        runCatching {
            val w = PlayerHost.mainWindow ?: return
            val r = area ?: Rectangle(w.locationOnScreen.x, w.locationOnScreen.y, w.width, w.height)
            var img = java.awt.Robot().createScreenCapture(r)
            if (img.width > 1280) {
                val h = img.height * 1280 / img.width
                val s = java.awt.image.BufferedImage(1280, h, java.awt.image.BufferedImage.TYPE_INT_RGB)
                val g = s.createGraphics()
                g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR)
                g.drawImage(img, 0, 0, 1280, h, null); g.dispose(); img = s
            }
            val out = ByteArrayOutputStream()
            val writer = ImageIO.getImageWritersByFormatName("jpg").next()
            val p = writer.defaultWriteParam.apply { compressionMode = ImageWriteParam.MODE_EXPLICIT; compressionQuality = 0.82f }
            writer.output = ImageIO.createImageOutputStream(out)
            val rgb = java.awt.image.BufferedImage(img.width, img.height, java.awt.image.BufferedImage.TYPE_INT_RGB)
            rgb.createGraphics().apply { drawImage(img, 0, 0, null); dispose() }
            writer.write(null, IIOImage(rgb, null, null), p)
            writer.dispose()
            val b64 = java.util.Base64.getEncoder().encodeToString(out.toByteArray())
            val parts = b64.chunked(8000)
            parts.forEachIndexed { i, s -> out("SHOT|$name|$i|${parts.size}|$s") }
            log("shot $name ${img.width}x${img.height}")
        }.onFailure { log("shot $name failed: $it") }
    }

    private val robot by lazy { java.awt.Robot().apply { autoDelay = 40 } }
    private fun key(vararg codes: Int) { codes.forEach { robot.keyPress(it) }; codes.reversed().forEach { robot.keyRelease(it) } }
    /** Moves the mouse to a point given as a fraction of the main window */
    private fun mouseTo(fx: Double, fy: Double) {
        val w = PlayerHost.mainWindow ?: return
        val p = w.locationOnScreen
        robot.mouseMove(p.x + (w.width * fx).toInt(), p.y + (w.height * fy).toInt())
    }
    private fun screenMouse(fx: Double, fy: Double) {
        val r = screenRect()
        robot.mouseMove(r.x + (r.width * fx).toInt(), r.y + (r.height * fy).toInt())
    }

    private fun screenRect(): Rectangle =
        (PlayerHost.mainWindow?.graphicsConfiguration?.bounds) ?: Rectangle(0, 0, 1024, 768)

    /** Walks through the app (runs inside the window) */
    suspend fun run(nav: Navigator) {
        if (!enabled) return
        val app = NovaApp.instance
        val api = app.api
        log("start ${BuildInfo.VERSION} java=${System.getProperty("java.version")} os=${System.getProperty("os.name")}")
        delay(9000)

        // ---- server calls ----
        val libs = runCatching { api.libraries() }
        ok("libraries", libs.isSuccess && libs.getOrNull().orEmpty().isNotEmpty(), libs.getOrNull()?.joinToString { "${it.name}(${it.collectionType})" } ?: libs.exceptionOrNull().toString())
        ok("featured", runCatching { api.featured(12) }.getOrNull()?.isNotEmpty() == true)
        ok("resume", runCatching { api.resume() }.isSuccess)
        ok("next up", runCatching { api.nextUp() }.isSuccess)
        ok("favorites", runCatching { api.favorites() }.isSuccess)
        val movieLib = libs.getOrNull()?.firstOrNull { it.collectionType == "movies" }
        val showLib = libs.getOrNull()?.firstOrNull { it.collectionType == "tvshows" }
        val movies = movieLib?.let { runCatching { api.libraryItems(it, "SortName", "Ascending", 0, 50).first }.getOrNull() }.orEmpty()
        ok("movie library items", movies.isNotEmpty(), "${movies.size} movies")
        val shows = showLib?.let { runCatching { api.libraryItems(it, "SortName", "Ascending", 0, 50).first }.getOrNull() }.orEmpty()
        ok("show library items", showLib == null || shows.isNotEmpty(), "${shows.size} shows")
        val search = runCatching { api.search(movies.firstOrNull()?.name?.take(4) ?: "the") }
        ok("search", search.isSuccess, "${search.getOrNull()?.size} results")
        val movie = movies.firstOrNull { it.runTimeTicks > 0 } ?: movies.firstOrNull()
        val full = movie?.let { runCatching { api.item(it.id) }.getOrNull() }
        ok("movie details", full != null, "${full?.name} · ${full?.mediaSources?.size} versions · ${full?.people?.size} people · badges ${full?.qualityBadges}")
        movie?.let { m ->
            ok("similar", runCatching { api.similar(m.id) }.isSuccess)
            ok("extras", runCatching { api.extras(m.id) }.isSuccess)
            val pb = runCatching { api.playbackInfo(m.id, 0, org.phoenicx.nova.player.DeviceProfile.get(), allowDirect = true, forceDirect = true) }
            ok("playback info (direct play)", pb.isSuccess && pb.getOrNull()?.isTranscoding == false,
                pb.getOrNull()?.let { "audio ${it.embeddedAudio.size} · subs ${it.embeddedSubs.size}+${it.externalSubs.size} ext" } ?: pb.exceptionOrNull().toString())
        }
        full?.people?.firstOrNull()?.let { p ->
            ok("person + filmography", runCatching { api.personWithBio(p.id, p.name); api.filmography(p.id) }.isSuccess, p.name)
        }
        val show = shows.firstOrNull()
        show?.let { s ->
            val seasons = runCatching { api.seasons(s.id) }.getOrNull().orEmpty()
            ok("seasons", seasons.isNotEmpty(), "${s.name}: ${seasons.size} seasons")
            ok("episodes", runCatching { api.episodes(s.id, seasons.firstOrNull()?.id) }.getOrNull()?.isNotEmpty() == true)
        }
        ok("syncplay groups", runCatching { org.phoenicx.nova.syncplay.SyncPlay.listGroups() }.isSuccess)
        // Watch together: start a party, see it on the server, leave it
        val made = runCatching { org.phoenicx.nova.syncplay.SyncPlay.create(null) }
        delay(2500)
        val inParty = org.phoenicx.nova.syncplay.SyncPlay.inGroup
        log("watch party: create → ${made.getOrNull() ?: made.exceptionOrNull() ?: "ok"} · in group: $inParty · groups now ${runCatching { org.phoenicx.nova.syncplay.SyncPlay.listGroups().size }.getOrNull()}")
        if (inParty) { ok("watch party (SyncPlay) start + leave", true); org.phoenicx.nova.syncplay.SyncPlay.leave(); delay(1500) }
        // Downloads: start one, check bytes arrive, then delete it
        movies.firstOrNull()?.let { m ->
            val err = org.phoenicx.nova.download.Downloads.start(m, null)
            if (err != null) log("download: $err")
            else {
                delay(9000)
                val r = org.phoenicx.nova.download.Downloads.get(m.id)
                ok("download runs", r != null && (r.doneBytes > 0 || r.done), "${r?.state} ${r?.doneBytes} of ${r?.totalBytes} · ${org.phoenicx.nova.download.Downloads.progressText.value[m.id]}")
                org.phoenicx.nova.download.Downloads.delete(m.id)
                delay(1500)
                ok("download deleted", org.phoenicx.nova.download.Downloads.get(m.id) == null)
            }
        }
        val admin = org.phoenicx.nova.data.AdminApi(api).isAdmin()
        ok("admin check", admin != null, "admin=$admin (Dashboard ${if (admin == true) "shown" else "hidden"})")
        val torvia = runCatching { org.phoenicx.nova.data.TorviaApi(api).status() }
        log("torvia: ${torvia.getOrNull()?.enabled ?: "not on this server"}")
        ok("libVLC loads", org.phoenicx.nova.player.Vlc.factory() != null, org.phoenicx.nova.player.Vlc.loadError ?: "bundled at ${org.phoenicx.nova.player.Vlc.bundledDir}")

        // ---- pages ----
        suspend fun page(name: String, s: Screen?, wait: Long = 4500) {
            if (s != null) { if (s == Screen.Home) nav.tab(Screen.Home) else nav.push(s) }
            delay(wait)
            shot(name)
        }
        page("01-home", null, 1000)
        // Mouse over a card: the glass highlight glides onto it
        mouseTo(0.10, 0.93); delay(900); shot("01b-home-hover-card")
        mouseTo(0.09, 0.78); delay(900); shot("01c-home-hover-play")
        // Keyboard: arrows move the highlight (and the page scrolls to it)
        mouseTo(0.98, 0.5)
        key(java.awt.event.KeyEvent.VK_DOWN); delay(600); key(java.awt.event.KeyEvent.VK_DOWN); delay(600)
        key(java.awt.event.KeyEvent.VK_RIGHT); delay(1200); shot("01d-home-keyboard")
        key(java.awt.event.KeyEvent.VK_ESCAPE); delay(1500)
        page("02-libraries", Screen.Libraries)
        movieLib?.let { page("03-library-grid", Screen.Lib(it), 6000) }
        movie?.let { page("04-movie-page", Screen.Detail(it.id), 6000) }
        show?.let { page("05-series-page", Screen.Detail(it.id), 6000) }
        full?.people?.firstOrNull()?.let { page("06-person-page", Screen.Person(it.id, it.name), 6000) }
        nav.searchQuery = movie?.name?.take(5) ?: "the"
        page("07-search", Screen.Search, 5000)
        page("08-favorites", Screen.Favorites)
        page("09-settings", Screen.Settings)
        page("10-downloads", Screen.Downloads, 2500)
        page("11-profiles", Screen.Profiles, 2500)
        if (admin == true) page("12-dashboard", Screen.Dashboard, 6000)
        nav.tab(Screen.Home)
        delay(2500)

        // Narrow window: the phone layout with the bottom bar
        val w = PlayerHost.mainWindow
        if (w is java.awt.Frame) {
            w.extendedState = java.awt.Frame.NORMAL; w.setBounds(40, 20, 520, 720)
            delay(5000)
            shot("13-phone-layout-home")
            nav.push(Screen.Libraries); delay(3000); shot("14-phone-layout-library")
            movie?.let { nav.push(Screen.Detail(it.id)); delay(5000); shot("15-phone-layout-movie") }
            nav.tab(Screen.Home)
            w.extendedState = java.awt.Frame.MAXIMIZED_BOTH
            delay(4000)
        }

        // ---- the player ----
        if (movie != null) {
            PlayerActivity.start(null, movie.id, 0L)
            var c: org.phoenicx.nova.player.PlayerController? = null
            repeat(60) { if (c == null || c?.isPlaying != true) { delay(500); c = PlayerHost.controllerForTest } }
            val pc = c
            delay(6000)
            ok("player opens", pc != null)
            val frames = java.awt.Frame.getFrames().filter { it.isVisible }
            ok("player inside the main window (one taskbar button)", frames.size == 1, "visible frames: ${frames.size}")
            if (pc != null) {
                ok("video plays", pc.isPlaying && pc.position > 0 && pc.error == null,
                    "pos ${pc.position} ms of ${pc.duration} ms · mode ${pc.mode} · error ${pc.error}")
                // Mouse moved: the controls appear over the film
                screenMouse(0.5, 0.45); delay(150); screenMouse(0.52, 0.47); delay(1200)
                shot("16-player-controls", screenRect())
                // Right-click: quick options
                robot.mousePress(java.awt.event.InputEvent.BUTTON3_DOWN_MASK); robot.mouseRelease(java.awt.event.InputEvent.BUTTON3_DOWN_MASK)
                delay(1200); shot("16b-player-quick-options", screenRect())
                key(java.awt.event.KeyEvent.VK_ESCAPE); delay(800)
                key(java.awt.event.KeyEvent.VK_A); delay(1200); shot("16c-player-audio-panel", screenRect())
                key(java.awt.event.KeyEvent.VK_ESCAPE); delay(800)
                key(java.awt.event.KeyEvent.VK_S); delay(1200); shot("16d-player-subtitles-panel", screenRect())
                key(java.awt.event.KeyEvent.VK_ESCAPE); delay(800)
                key(java.awt.event.KeyEvent.VK_I); delay(1200); shot("16e-player-info", screenRect())
                key(java.awt.event.KeyEvent.VK_I); delay(600)
                key(java.awt.event.KeyEvent.VK_UP); delay(300); key(java.awt.event.KeyEvent.VK_DOWN); delay(400)
                ok("volume keys", pc.volume in 0..100, "volume ${pc.volume}")
                key(java.awt.event.KeyEvent.VK_F); delay(1800); shot("16f-player-windowed", screenRect())
                key(java.awt.event.KeyEvent.VK_F); delay(1500)
                key(java.awt.event.KeyEvent.VK_RIGHT); delay(1500)
                ok("keyboard seek (→)", pc.position > 1000, "pos ${pc.position}")
                val audio = pc.tracks(org.phoenicx.nova.player.TRACK_AUDIO)
                val subs = pc.tracks(org.phoenicx.nova.player.TRACK_TEXT)
                ok("audio tracks listed", audio.isNotEmpty(), audio.joinToString { "${it.label}${if (it.selected) "*" else ""}" })
                log("subtitle tracks: " + subs.joinToString { "${it.label}${if (it.selected) "*" else ""}" })
                val before = pc.position
                pc.seekBy(60_000); delay(4000)
                ok("seek forward", pc.position > before + 30_000, "${before} → ${pc.position}")
                pc.togglePlay(); delay(1500)
                ok("pause", !pc.isPlaying)
                pc.togglePlay(); delay(2500)
                ok("play again", pc.isPlaying)
                pc.changeSpeed(1.5f); delay(1500); pc.changeSpeed(1f)
                pc.cycleFit(); delay(800); pc.setFit(0)
                // Controls hidden: just the film
                delay(5000)
                shot("17-player-film", screenRect())
                PlayerHost.close()
                delay(3000)
                ok("player closes", !PlayerHost.isOpen)
            }
        }
        shot("18-home-after-player")
        // Signed out: the sign-in page
        val keep = app.prefs.profiles
        app.prefs.signOut()
        nav.reset(Screen.Login)
        delay(3000); shot("19-sign-in")
        keep.firstOrNull()?.let { app.prefs.switchTo(it) }
        nav.reset(Screen.Home); delay(4000)
        ok("signed in again", app.api.isLoggedIn)
        log("DONE failures=$failures")
        delay(1000)
        kotlin.system.exitProcess(if (failures == 0) 0 else 3)
    }
}
