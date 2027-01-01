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
    /** The Torvia part of the Dashboard, against the stand-in server ci/mock_torvia.py */
    private val torviaMode: Boolean get() = System.getenv("PHOENIXA_SELFTEST") == "torvia"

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
        if (torviaMode) {
            kotlinx.coroutines.runBlocking {
                val r = runCatching { app.api.ping("http://127.0.0.1:8096"); app.api.login("http://127.0.0.1:8096", "admin", "x") }
                ok("sign in (Torvia stand-in server)", r.isSuccess, r.exceptionOrNull()?.toString().orEmpty())
            }
            return
        }
        val server = System.getenv("PHX_SERVER")?.takeIf { it.isNotBlank() } ?: "https://demo.jellyfin.org/stable"
        val user = System.getenv("PHX_USER")?.takeIf { it.isNotBlank() && System.getenv("PHX_SERVER").orEmpty().isNotBlank() } ?: "demo"
        val pass = System.getenv("PHX_PASS")?.takeIf { System.getenv("PHX_SERVER").orEmpty().isNotBlank() } ?: ""
        kotlinx.coroutines.runBlocking {
            suspend fun into(server: String) = runCatching {
                val base = app.api.normalizeServer(server)
                val name = app.api.ping(base)
                app.api.login(base, user, pass)
                name
            }
            var r = into(server)
            // (The demo server is started afresh now and then: wait a little, then its sister)
            for (n in 1..6) if (r.isFailure) { log("sign in: ${r.exceptionOrNull()?.message}"); delay(20_000); r = into(if (n < 5 || "demo.jellyfin" !in server) server else server.replace("/stable", "/unstable")) }
            ok("sign in", r.isSuccess, r.getOrNull() ?: r.exceptionOrNull()?.toString().orEmpty())
        }
    }

    private fun shot(name: String, area: Rectangle? = null) {
        runCatching {
            val w = PlayerHost.mainWindow ?: return
            val r = area ?: Rectangle(w.locationOnScreen.x, w.locationOnScreen.y, w.width, w.height)
            shotOf(name, java.awt.Robot().createScreenCapture(r))
        }.onFailure { log("shot $name failed: $it") }
    }

    private fun shotOf(name: String, picture: java.awt.image.BufferedImage) {
        runCatching {
            var img = picture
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

    /** Watches the middle of the window for a white flash while pages and the player change places */
    private class FlashWatch {
        @Volatile private var on = false
        private var thread: Thread? = null
        private var worst = 0.0
        private var worstAt = 0L
        private var pictures = 0
        private var image: java.awt.image.BufferedImage? = null
        private var what = ""
        fun start(name: String) {
            what = name; on = true
            val w = PlayerHost.mainWindow ?: return
            val p = w.locationOnScreen
            val area = Rectangle(p.x + 20, p.y + 60, w.width - 40, w.height - 120)
            val r = java.awt.Robot()
            val t0 = System.currentTimeMillis()
            thread = Thread {
                while (on) runCatching {
                    val img = r.createScreenCapture(area)
                    var white = 0; var all = 0
                    for (y in 0 until img.height step 12) for (x in 0 until img.width step 12) {
                        val c = img.getRGB(x, y); all++
                        if ((c shr 16 and 255) > 215 && (c shr 8 and 255) > 215 && (c and 255) > 215) white++
                    }
                    pictures++
                    if (white.toDouble() / all > worst) { worst = white.toDouble() / all; worstAt = System.currentTimeMillis() - t0; image = img }
                }
            }.apply { start() }
        }
        fun stop() { on = false; thread?.join(2000) }
        fun report(name: String) {
            ok("no white flash: $what", worst < 0.25, "whitest ${(worst * 100).toInt()} % after $worstAt ms, $pictures pictures looked at")
            val img = image
            if (worst >= 0.25 && img != null) shotOf(name, img)
        }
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
        if (torviaMode) { torvia(nav); return }
        if (System.getenv("PHOENIXA_SELFTEST") == "after-close") { afterClose(); return }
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
        val lit0 = org.phoenicx.nova.ui.components.InputMode.lit
        key(java.awt.event.KeyEvent.VK_RIGHT); delay(1200); shot("01d-home-keyboard")
        ok("keyboard: arrows move the highlight", org.phoenicx.nova.ui.components.InputMode.let { it.lit != null && it.lit !== lit0 })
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
            val film = FlashWatch()
            film.start("opening the player")
            val t0 = System.currentTimeMillis()
            PlayerActivity.start(null, movie.id, 0L)
            log("play button took ${System.currentTimeMillis() - t0} ms of the window's time")
            delay(1500); film.stop(); film.report("16a-worst-while-opening")
            shot("16b-while-loading")
            var c: org.phoenicx.nova.player.PlayerController? = null
            repeat(60) { if (c == null || c?.isPlaying != true) { delay(500); c = PlayerHost.controllerForTest } }
            val pc = c
            val opened = System.currentTimeMillis()
            var waited = 0
            while ((pc?.position ?: 1L) <= 0L && waited < 40) { delay(500); waited++ }
            log("first picture ${System.currentTimeMillis() - opened} ms after libVLC started")
            delay(5000)
            ok("player opens", pc != null)
            val frames = java.awt.Frame.getFrames().filter { it.isVisible }
            ok("player inside the main window (one taskbar button)", frames.size == 1, "visible frames: ${frames.size}")
            if (pc != null) {
                ok("video plays", pc.isPlaying && pc.position > 0 && pc.error == null,
                    "pos ${pc.position} ms of ${pc.duration} ms · mode ${pc.mode} · error ${pc.error}")
                // Smooth: pictures shown and lost over 15 s of plain playing
                val s1 = pc.player?.media()?.info()?.statistics(); val pos1 = pc.position
                delay(15_000)
                val s2 = pc.player?.media()?.info()?.statistics(); val pos2 = pc.position
                if (s1 != null && s2 != null) {
                    val shown = s2.picturesDisplayed() - s1.picturesDisplayed(); val lost = s2.picturesLost() - s1.picturesLost()
                    ok("plays smoothly", shown > 200 && lost <= shown / 50, "$shown pictures shown, $lost lost, ${pos2 - pos1} ms of film in 15 s")
                }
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
                // Three quick jumps add up to one: the bubble shows "+30 seconds", then one load
                pc.seekBy(10_000); delay(150); pc.seekBy(10_000); delay(150); pc.seekBy(10_000); delay(200)
                shot("16s-seek-bubble", screenRect())
                ok("quick jumps add up", pc.seekBurst == 30_000L, "burst ${pc.seekBurst}")
                delay(2500)
                pc.seekBy(60_000); delay(4000)
                ok("seek forward", pc.position > before + 30_000, "${before} → ${pc.position}")
                pc.togglePlay(); delay(1500)
                ok("pause", !pc.isPlaying)
                pc.togglePlay(); delay(2500)
                ok("play again", pc.isPlaying)
                // A long pause, then play: it reads again from the same point and keeps playing
                pc.togglePlay(); delay(25_000)
                val atPause = pc.position
                pc.togglePlay(); delay(6000)
                shot("16p-after-long-pause", screenRect())
                ok("plays on after a long pause", pc.isPlaying && pc.position - atPause in 2_000..9_000, "$atPause → ${pc.position}")
                pc.changeSpeed(1.5f); delay(1500); pc.changeSpeed(1f)
                pc.cycleFit(); delay(800); pc.setFit(0)
                // Controls hidden: just the film
                delay(5000)
                shot("17-player-film", screenRect())
                val back = FlashWatch(); back.start("leaving the player")
                PlayerHost.close()
                delay(1500); back.stop(); back.report("17z-worst-while-leaving")
                delay(1500)
                ok("player closes", !PlayerHost.isOpen)
            }
        }
        // ---- a watch party that plays: it must keep playing, and a jump must play on ----
        if (movie != null) {
            val sp = org.phoenicx.nova.syncplay.SyncPlay
            val made = runCatching { sp.create(movie) }
            var c: org.phoenicx.nova.player.PlayerController? = null
            repeat(60) { if (c?.isPlaying != true) { delay(500); c = PlayerHost.controllerForTest } }
            val pc = c
            ok("watch party starts the film", pc?.isPlaying == true, "create → ${made.getOrNull() ?: made.exceptionOrNull() ?: "ok"} · in group ${sp.inGroup}")
            if (pc != null) {
                delay(6000)
                val p1 = pc.position; delay(15_000); val p2 = pc.position
                shot("17w-watch-party", screenRect())
                ok("watch party keeps playing (15 s)", pc.isPlaying && p2 - p1 in 12_000..18_000, "$p1 → $p2 · waits reported ${sp.bufferingReports}")
                val before = pc.position
                pc.seekBy(60_000); delay(10_000)
                ok("watch party jump plays on", pc.isPlaying && pc.position > before + 60_000, "$before → ${pc.position} · playing ${pc.isPlaying} · waits reported ${sp.bufferingReports}")
                // Again and again, forwards and back: the group must never stay waiting
                var stuck = 0
                val jumps = listOf(30_000L, -20_000L, 90_000L, 10_000L, -60_000L, 120_000L)
                for (j in jumps) {
                    val from = pc.position
                    pc.seekBy(j); delay(9000)
                    val to = pc.position; delay(1500)
                    if (!pc.isPlaying || pc.position <= to || kotlin.math.abs(to - (from + j)) > 11_000) { stuck++; log("jump $j: $from → $to → ${pc.position} playing ${pc.isPlaying}") }
                }
                ok("watch party: ${jumps.size} jumps in a row", stuck == 0, "$stuck stuck · waits reported ${sp.bufferingReports}")
                val p3 = pc.position; delay(8000)
                ok("watch party keeps playing after the jump", pc.isPlaying && pc.position - p3 in 6_000..10_000, "$p3 → ${pc.position}")
            }
            sp.leave(); delay(1500)
            PlayerHost.close(); delay(3000)
        }
        shot("18-home-after-player")
        themeBars()
        movie?.let { phoneRemote(nav, it.id, it.name) }
        festivalsAndLanguages(nav)
        formats()
        // (a rarely watched one: other people use this demo account too)
        (movies.filter { it.runTimeTicks > 30 * 600_000_000L }.getOrNull(2) ?: movie)?.let { positions(it); escape(nav, it) }
        // Signed out: the sign-in page
        val keep = app.prefs.profiles
        app.prefs.signOut()
        nav.reset(Screen.Login)
        delay(3000); shot("19-sign-in")
        keep.firstOrNull()?.let { app.prefs.switchTo(it) }
        nav.reset(Screen.Home); delay(4000)
        ok("signed in again", app.api.isLoggedIn)
        // Last: a film is open and the window's ✕ is pressed. The next start checks what the server has
        // (not the film everyone picks: visitors of the demo server share this account and its places)
        val last = movies.filter { it.runTimeTicks > 30 * 600_000_000L }.getOrNull(3) ?: movie
        movie?.let { watching(it.id) }
        if (last != null) {
            PlayerActivity.start(null, last.id, 0L)
            var c: org.phoenicx.nova.player.PlayerController? = null
            repeat(60) { if (c?.isPlaying != true) { delay(500); c = PlayerHost.controllerForTest } }
            c?.seekBy(last.runTimeTicks / 10_000 * 6 / 10); delay(6500)
            val at = c?.position ?: 0L
            java.io.File(System.getenv("PHX_LOG") + ".pos").writeText("${last.id} $at")
            log("closing with ✕ at $at ms")
        }
        log("DONE failures=$failures")
        delay(300)
        if (movie == null) kotlin.system.exitProcess(if (failures == 0) 0 else 3)
        PlayerHost.mainWindow?.let { w -> w.dispatchEvent(java.awt.event.WindowEvent(w, java.awt.event.WindowEvent.WINDOW_CLOSING)) }
    }

    /** Who is playing this title with this account, on any device */
    private suspend fun watching(id: String) {
        val api = NovaApp.instance.api
        val a = runCatching { org.json.JSONArray(api.raw("GET", "/Sessions?controllableByUserId=${NovaApp.instance.prefs.userId}").second) }.getOrNull() ?: org.json.JSONArray()
        val l = (0 until a.length()).mapNotNull { a.optJSONObject(it) }.filter { it.has("NowPlayingItem") }.map {
            (if (it.optString("DeviceId") == NovaApp.instance.prefs.deviceId) "this PC" else "another device (${it.optString("Client")})") +
                (if (it.optJSONObject("NowPlayingItem")?.optString("Id") == id) " THIS title" else " another title") + " at ${(it.optJSONObject("PlayState")?.optLong("PositionTicks") ?: 0) / 10_000}"
        }
        log("playing now with this account: ${l.ifEmpty { listOf("nobody") }}; place ${savedAt(id)} ms")
    }

    private suspend fun savedAt(id: String): Long = runCatching { NovaApp.instance.api.item(id).playbackPositionTicks / 10_000 }.getOrDefault(-1L)

    /** Second start, after the ✕ */
    private suspend fun afterClose() {
        log("start after-close ${BuildInfo.VERSION}")
        delay(5000)
        val (id, at) = java.io.File(System.getenv("PHX_POS")).readText().trim().split(" ")
        val now = savedAt(id)
        log("this PC noted ${org.phoenicx.nova.data.WatchPosition.lastMs(id)} ms, all sent: ${org.phoenicx.nova.data.WatchPosition.syncNow()}; server now ${savedAt(id)} ms")
        watching(id)
        ok("closing the window saves the place", kotlin.math.abs(now - at.toLong()) < 3_000, "left at $at ms, server has $now ms")
        log("DONE failures=$failures")
        delay(500)
        kotlin.system.exitProcess(if (failures == 0) 0 else 3)
    }

    /** Leaving the player saves the place, and leaving while it still loads never wipes it */
    private suspend fun positions(movie: org.phoenicx.nova.data.Item) {
        val third = movie.runTimeTicks / 10_000 / 3
        PlayerActivity.start(null, movie.id, 0L)
        var c: org.phoenicx.nova.player.PlayerController? = null
        repeat(60) { if (c?.isPlaying != true) { delay(500); c = PlayerHost.controllerForTest } }
        c?.seekBy(third); delay(7000)
        val at = c?.position ?: 0L
        PlayerHost.close(); delay(4000)
        val a = savedAt(movie.id)
        ok("Back saves the place", at > third - 5_000 && kotlin.math.abs(a - at) < 3_000, "left at $at ms, server has $a ms")
        var bad = 0
        for (wait in listOf(150L, 700L, 1500L, 2500L)) {
            PlayerActivity.start(null, movie.id, a * 10_000)
            delay(wait); PlayerHost.close(); delay(3500)
            val b = savedAt(movie.id)
            // The server must not think it's still playing here
            val own = runCatching { org.json.JSONArray(NovaApp.instance.api.raw("GET", "/Sessions?deviceId=" + NovaApp.instance.prefs.deviceId).second) }.getOrNull()
            val ghost = own != null && (0 until own.length()).any { own.optJSONObject(it)?.has("NowPlayingItem") == true }
            if (ghost) { bad++; log("left after $wait ms: the server still says playing") }
            if (b < a - 3_000 || b > a + 8_000) { bad++; log("left after $wait ms: server has $b ms, was $a ms") }
        }
        ok("leaving while it loads keeps the place", bad == 0, "4 tries")
        // A jump just before leaving counts
        PlayerActivity.start(null, movie.id, a * 10_000)
        c = null
        repeat(60) { if (c?.isPlaying != true) { delay(500); c = PlayerHost.controllerForTest } }
        delay(1500); c?.seekBy(300_000); delay(100)
        val goal = c?.position ?: 0L
        PlayerHost.close(); delay(4000)
        // (The public demo server doesn't always answer: ask again when it said nothing)
        var d = -1L
        for (n in 1..5) {
            val r = runCatching { NovaApp.instance.api.watchState(movie.id) }
            log("place on the server, try $n: ${r.getOrNull()?.let { "${it.positionTicks / 10_000} ms, watched ${it.played}" } ?: r.exceptionOrNull()}")
            d = r.getOrNull()?.let { it.positionTicks / 10_000 } ?: -1L
            if (kotlin.math.abs(d - goal) < 3_000) break
            delay(2_000)
        }
        if (kotlin.math.abs(d - goal) >= 3_000) {
            // The server didn't take it: PHOENIXA keeps it here and sends it again
            log("this PC noted ${org.phoenicx.nova.data.WatchPosition.lastMs(movie.id)} ms; sent again: ${org.phoenicx.nova.data.WatchPosition.syncNow()}")
            delay(3_000); d = savedAt(movie.id)
        }
        ok("a jump right after resuming goes on from there, and is saved", goal > a + 250_000 && kotlin.math.abs(d - goal) < 3_000, "jumped to $goal ms, server has $d ms")
    }

    /** Esc: full screen → window → the page the film was started from, one step for each press, also when it's held */
    private suspend fun escape(nav: Navigator, movie: org.phoenicx.nova.data.Item) {
        val esc = java.awt.event.KeyEvent.VK_ESCAPE
        nav.reset(Screen.Home); nav.push(Screen.Detail(movie.id)); delay(2500)
        for (page in listOf(false, true)) {
            log("the keys go to ${java.awt.KeyboardFocusManager.getCurrentKeyboardFocusManager().focusOwner?.javaClass?.name}")
            val how = if (page) "PHOENIXA itself in full screen" else "the film in full screen"
            if (page) { key(java.awt.event.KeyEvent.VK_F11); delay(1500); shot("E0-pages-full-screen", screenRect()) }
            PlayerActivity.start(null, movie.id, 0L)
            repeat(60) { if (PlayerHost.controllerForTest?.isPlaying != true) delay(500) }; delay(1500)
            if (!page) { key(java.awt.event.KeyEvent.VK_F); delay(1500) }
            ok("esc: $how", PlayerHost.wide)
            // Held for a second and a half: still one step
            repeat(30) { robot.keyPress(esc); delay(50) }; robot.keyRelease(esc); delay(1500)
            ok("esc: back to the window, the film goes on ($how)", !PlayerHost.wide && PlayerHost.isOpen && PlayerHost.controllerForTest?.isPlaying == true, "wide ${PlayerHost.wide}, open ${PlayerHost.isOpen}")
            shot("E1-window-after-esc-$page", screenRect())
            key(esc); delay(2500)
            ok("esc: then the page it was started from ($how)", !PlayerHost.isOpen && nav.current == Screen.Detail(movie.id), "${nav.current}")
            shot("E2-page-after-esc-$page", screenRect())
        }
        // Left with the phone's Back or the player's button, the pages are in full screen again
        key(java.awt.event.KeyEvent.VK_F11); delay(1500)
        PlayerActivity.start(null, movie.id, 0L)
        repeat(60) { if (PlayerHost.controllerForTest?.isPlaying != true) delay(500) }; delay(1000)
        PlayerHost.close(); delay(2000)
        ok("full screen pages are still so after a film", PlayerHost.pagesWide && PlayerHost.wide && !PlayerHost.isOpen)
        shot("E3-pages-full-screen-after", screenRect())
        key(java.awt.event.KeyEvent.VK_F11); delay(1500); ok("F11 again: the window", !PlayerHost.wide)
        key(esc); delay(1000); ok("esc: and back from there", nav.current == Screen.Home, "${nav.current}")
    }

    /** The title bar in each theme */
    private suspend fun themeBars() {
        val w = PlayerHost.mainWindow ?: return
        val themes = org.phoenicx.nova.ui.theme.NovaThemes
        val before = themes.index
        val p = w.locationOnScreen
        val seen = mutableListOf<Int>()
        val strip = java.awt.image.BufferedImage(1200, themes.all.size * 60, java.awt.image.BufferedImage.TYPE_INT_RGB)
        for (i in themes.all.indices) {
            themes.set(i); delay(700)
            val img = robot.createScreenCapture(Rectangle(p.x + 8, p.y + 8, 1200, 60))
            seen += img.getRGB(600, 8) and 0xFFFFFF
            strip.graphics.drawImage(img, 0, i * 60, null)
        }
        themes.set(before); delay(500)
        shotOf("18t-title-bars", strip)
        ok("each theme has its own title bar colour", seen.distinct().size == themes.all.size, seen.joinToString { "%06X".format(it) })
    }

    /** Plays a few seconds of every kind of video and sound with the bundled libVLC (clips made by the build) */
    private suspend fun formats() {
        val dir = System.getenv("PHX_CLIPS")?.let { java.io.File(it) }?.takeIf { it.isDirectory } ?: return
        val f = org.phoenicx.nova.player.Vlc.factory(test = listOf("--aout=adummy")) ?: return ok("formats: libVLC", false)
        ok("Sharper picture: libVLC accepts it", org.phoenicx.nova.player.Vlc.factory(sharper = true) != null, org.phoenicx.nova.player.Vlc.loadError.orEmpty())
        val canvas = java.awt.Canvas()
        val win = javax.swing.JFrame("clips").apply { contentPane.add(canvas); setBounds(100, 100, 960, 540); isVisible = true }
        for (clip in dir.listFiles().orEmpty().sortedBy { it.name }) {
            val mp = f.mediaPlayers().newEmbeddedMediaPlayer()
            mp.videoSurface().set(f.videoSurfaces().newVideoSurface(canvas))
            mp.media().play(clip.absolutePath)
            delay(3500)
            val s = mp.media().info()?.statistics()
            ok("plays ${clip.name}", (s?.picturesDisplayed() ?: 0) > 25 && (s?.decodedAudio() ?: 0) > 15, "${s?.picturesDisplayed()} pictures, ${s?.decodedAudio()} sound blocks")
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { mp.controls().stop() }; runCatching { mp.release() } }
        }
        win.dispose()
    }

    /** Dashboard → Torvia: every part on screen, every Torvia call, and saving keeps the other settings */
    private suspend fun torvia(nav: Navigator) {
        val app = NovaApp.instance
        log("start torvia ${BuildInfo.VERSION}")
        delay(8000)
        val t = org.phoenicx.nova.data.TorviaSettingsApi(app.api)
        with(org.phoenicx.nova.data.TorviaSettingsApi) {
            val cfg = runCatching { t.config() }
            ok("settings load", cfg.getOrNull()?.optString("TorBoxApiKey") == "tb-secret-key", cfg.exceptionOrNull()?.toString().orEmpty())
            ok("status", runCatching { t.status().objOf("last")?.int("Movies") }.getOrNull() == 1234)
            ok("key test", runCatching { t.testKey().str("plan") }.getOrNull() == "Pro")
            ok("check playback", runCatching { t.checkPlayback().arr("steps").objects().size }.getOrNull() == 2)
            ok("search status", runCatching { t.searchStatus().bool("ready") }.getOrNull() == true)
            ok("recent adds", runCatching { t.adds().arr("items").objects().size }.getOrNull() == 2)
            ok("push status", runCatching { t.pushStatus().int("devices") }.getOrNull() == 5)
            ok("push test", runCatching { t.pushTest() }.getOrNull() == true)
            ok("sync now", runCatching { t.sync() }.isSuccess)
        }
        val adminInfo = runCatching { org.phoenicx.nova.data.AdminApi(app.api).torvia() }.getOrNull()
        ok("Torvia found on the server", adminInfo != null, "installed ${adminInfo?.installedVersion} · newest ${adminInfo?.latestVersion}")

        org.phoenicx.nova.ui.screens.DashMemory.tab = 14
        nav.push(Screen.Dashboard)
        delay(7000)
        val names = listOf("overview", "library-playback", "search-add", "notifications", "live-tv", "version")
        names.forEachIndexed { i, n ->
            org.phoenicx.nova.ui.screens.DashMemory.torviaPart = i
            delay(3500)
            shot("T$i-$n")
            if (i in 0..4) {
                mouseTo(0.6, 0.6); delay(200)
                repeat(3) { k ->
                    robot.mouseWheel(12); delay(1500)
                    shot("T$i-$n-${k + 1}")
                }
                robot.mouseWheel(-60); delay(800)
            }
        }
        // Change two settings in the page and save: the server must get them, and keep everything else
        org.phoenicx.nova.ui.screens.DashMemory.torviaPart = 2
        delay(2000)
        val save = org.phoenicx.nova.ui.screens.TorviaHook.setAndSave
        ok("save hook ready", save != null)
        save?.invoke(mapOf("ShowCam" to false, "DailyLimitPerUser" to 25, "AllowedUserIds" to listOf("fedcba9876543210fedcba9876543210", "11112222333344445555666677778888")))
        delay(4000)
        shot("T5-after-save")
        val log = runCatching { org.json.JSONObject(app.api.raw("GET", "/__log").second) }.getOrNull()
        val c = log?.optJSONObject("config")
        ok(
            "saved settings reach the server",
            c != null && !c.optBoolean("ShowCam", true) && c.optInt("DailyLimitPerUser") == 25 && c.optJSONArray("AllowedUserIds")?.length() == 2,
            c?.let { "ShowCam=${it.opt("ShowCam")} DailyLimitPerUser=${it.opt("DailyLimitPerUser")} AllowedUserIds=${it.opt("AllowedUserIds")}" }.orEmpty(),
        )
        ok(
            "other settings kept",
            c != null && c.optString("SigningSecret") == "keep-me-unchanged" && c.optString("TorBoxApiKey") == "tb-secret-key" &&
                c.optString("NameFixes").contains("Real Title") && c.optInt("ConfigVersion") == 3,
        )
        dashboard(app)
        newInAndroid(nav)
        liveTv(nav)
        log("server calls: " + (log?.optJSONArray("log")?.let { a -> (0 until a.length()).map { a.optString(it) }.filter { it.contains("Torvia") || it.contains("TorBox") || it.contains("Plugins") }.distinct().joinToString(", ") } ?: "?"))
        log("DONE failures=$failures")
        delay(1000)
        kotlin.system.exitProcess(if (failures == 0) 0 else 3)
    }

    /** Live TV (own playlist, Torvia's, the server's), a film with black bars of its own, and jumps from the phone */
    private suspend fun liveTv(nav: Navigator) {
        val tv = org.phoenicx.nova.live.LiveTv; val host = PlayerHost
        nav.reset(Screen.Home); delay(2000); tv.askServer(); delay(1500)
        ok("live: playlists from the server", tv.shared.size == 1 && tv.sources.size == 2, tv.sources.joinToString { "${it.name} (${it.kind})" })
        ok("live: wrong links are refused", tv.add("not a link", "") != null && tv.add("http://127.0.0.1:8097/nothing.m3u", "") != null, "${tv.add("http://127.0.0.1:8097/nothing.m3u", "")}")
        val e = tv.add("http://127.0.0.1:8097/list.m3u", "My list")
        ok("live: own playlist", e == null && tv.groups?.map { it.name } == listOf("Malayalam", "Sports", "Malayalam News", "Kids", "Tamil", "Hindi", "Movies", "Anything", "Other"), "$e ${tv.groups?.map { "${it.name} ${it.channels.size}" }}")
        // Once a day: old files go, the pictures seen last stay
        runCatching {
            val dir = java.io.File(System.getProperty("java.io.tmpdir"), "phx-clean").apply { deleteRecursively(); mkdirs() }
            for (k in "abc") for (e in 0..1) java.io.File(dir, "$k.$e").writeText("x")
            val stray = java.io.File(dir, "z.0").apply { writeText("x"); setLastModified(System.currentTimeMillis() - 3 * 86_400_000L) }
            java.io.File(dir, "journal").writeText("libcore.io.DiskLruCache\n1\n1\n2\n\n" + "abc".map { "DIRTY $it\nCLEAN $it 1000 60000000\n" }.joinToString("") + "READ a\n")
            org.phoenicx.nova.data.DailyCleanup.trim(dir)
            val left = dir.list()!!.sorted(); ok("clean-up: pictures", left == listOf("a.0", "a.1", "journal") && !stray.exists(), "$left")
            val real = java.io.File(org.phoenicx.nova.platform.AppDirs.cache, "images/journal")
            log("the real picture list starts with ${runCatching { real.useLines { it.take(5).toList() } }.getOrNull()}")
            val o = java.io.File(org.phoenicx.nova.platform.AppDirs.cache, "old.tmp").apply { writeText("x"); setLastModified(System.currentTimeMillis() - 3 * 86_400_000L) }
            val n = java.io.File(org.phoenicx.nova.platform.AppDirs.cache, "new.tmp").apply { writeText("x") }
            org.phoenicx.nova.data.DailyCleanup.leftovers(); ok("clean-up: old files", !o.exists() && n.exists()); n.delete()
        }.onFailure { ok("clean-up", false, "$it") }
        nav.push(Screen.Playlists); delay(1800); shot("V0-playlists")
        nav.tab(Screen.LiveTv); delay(2500); shot("V1-live-tv"); ok("back button: Live TV", org.phoenicx.nova.ui.components.PageBackState.shown)
        nav.push(Screen.LiveGroup("Malayalam")); delay(2500); shot("V2-live-group")
        val list = tv.groups?.firstOrNull { it.name == "Malayalam" }?.channels.orEmpty()
        suspend fun until(sec: Int, c: () -> Boolean): Boolean { repeat(sec * 4) { if (c()) return true; delay(250) }; return c() }
        host.openLive(list, 0)
        until(5) { host.liveForTest != null }
        val p = host.liveForTest ?: return ok("live: player opens", false)
        val t0 = System.currentTimeMillis()
        ok("live: HLS channel plays", until(30) { p.started }, "${System.currentTimeMillis() - t0} ms ${p.trouble?.title}")
        delay(4000); shot("V3-live-channel", screenRect())
        ok("live: it keeps playing", !p.buffering && p.trouble == null, p.facts.joinToString(" | "))
        val sounds = p.options(org.phoenicx.nova.player.TRACK_AUDIO)
        ok("live: two languages", sounds.size == 2, sounds.joinToString { "${it.name} ${it.detail} ${it.selected}" })
        sounds.lastOrNull()?.let { p.choose(org.phoenicx.nova.player.TRACK_AUDIO, it) }; delay(1500)
        ok("live: other language", p.options(org.phoenicx.nova.player.TRACK_AUDIO).lastOrNull()?.selected == true)
        org.phoenicx.nova.live.LiveTest.side = 1; delay(1500); shot("V4-live-list", screenRect()); org.phoenicx.nova.live.LiveTest.side = 0; delay(800)
        key(java.awt.event.KeyEvent.VK_PAGE_DOWN); delay(800)
        ok("live: next channel", p.index == 1, "${p.index}")
        ok("live: MPEG-2 channel plays", until(25) { p.started }, "${p.trouble?.title} ${p.facts}")
        delay(1500); shot("V5-live-mpeg2", screenRect())
        // (that stream is cut after a few seconds: it has to come back by itself)
        val back = until(20) { p.reconnecting }; ok("live: comes back after a cut", back && until(20) { !p.reconnecting && !p.buffering && p.trouble == null }, "cut seen $back")
        p.step(1)
        ok("live: a dead link says why", until(45) { p.trouble != null }, "${p.trouble?.title} · ${p.trouble?.detail}"); delay(700); shot("V6-live-trouble", screenRect())
        p.pause(); host.close(); delay(2500)
        ok("live: player closes", !host.isOpen)
        // The server's own Live TV
        tv.sources.firstOrNull { it.kind == org.phoenicx.nova.live.LiveSource.Kind.Server }?.let { tv.show(it) }; delay(2500)
        val ch = tv.groups?.firstOrNull()?.channels.orEmpty()
        ok("live: the server's channels", ch.firstOrNull()?.now == "News at nine", "${tv.groups?.map { it.name }}")
        host.openLive(ch, 0); until(5) { host.liveForTest != null }
        ok("live: the server's channel plays", until(25) { host.liveForTest?.started == true }, "${host.liveForTest?.trouble?.detail}")
        host.close(); delay(2500)
        val calls = runCatching { org.json.JSONObject(NovaApp.instance.api.raw("GET", "/__log").second).optJSONArray("log").toString() }.getOrDefault("")
        ok("live: the server's channel is let go", "Sessions/Playing/Stopped" in calls && "LiveStreams/Close" !in calls)
        // A film right after a channel, with black bars in its file
        PlayerActivity.start(null, "film4", 0L); until(20) { host.controllerForTest?.isPlaying == true }
        val c = host.controllerForTest
        delay(1500); shot("B0-bars-in-the-file", screenRect())
        val found = until(30) { c?.bars != null }; delay(1500); shot("B1-without-bars", screenRect())
        ok("black bars are left off", found, "${c?.bars}")
        delay(9000); ok("…and stay off", c?.bars != null, "${c?.bars}")
        c?.setFit(1); delay(1200); shot("B2-bars-zoom", screenRect()); c?.setFit(2); delay(1200); shot("B3-bars-stretch", screenRect())
        c?.setFit(3); delay(1200); shot("B4-with-bars", screenRect()); c?.setFit(0)
        host.goTo(40_000); delay(2500); ok("jump from the phone", (c?.position ?: 0) in 39_000..46_000, "${c?.position}")
        host.openLive(list, 0); delay(1500); ok("a channel ends the film", host.controllerForTest == null && host.liveForTest != null)
        until(20) { host.liveForTest?.started == true }; host.close(); delay(2000)
        PlayerActivity.start(null, "film1", 0L); until(20) { host.controllerForTest?.isPlaying == true }; delay(9000)
        ok("a film without bars stays as it is", host.controllerForTest?.isPlaying == true && host.controllerForTest?.bars == null, "${host.controllerForTest?.bars}")
        host.close(); delay(2000)
        nav.reset(Screen.Settings); delay(1500)
    }

    /** Profile pictures, every library setting, and Torvia right under Overview (stand-in server) */
    private suspend fun dashboard(app: NovaApp) {
        val sa = org.phoenicx.nova.data.ServerAdmin(app.api)
        val mem = org.phoenicx.nova.ui.screens.DashMemory
        val t = org.phoenicx.nova.ui.screens.DashTest
        suspend fun server() = runCatching { org.json.JSONObject(app.api.raw("GET", "/__log").second) }.getOrDefault(org.json.JSONObject())

        mem.tab = 0; delay(5000); shot("U0-overview")

        // A tall photo becomes a square picture; the page shows it
        val uid = "fedcba9876543210fedcba9876543210"
        val pic = runCatching {
            val img = java.awt.image.BufferedImage(900, 1400, java.awt.image.BufferedImage.TYPE_INT_RGB)
            img.createGraphics().apply {
                color = java.awt.Color(40, 120, 200); fillRect(0, 0, 900, 1400)
                color = java.awt.Color(250, 210, 170); fillOval(250, 350, 400, 480); dispose()
            }
            val f = java.io.File.createTempFile("phx", ".jpg"); javax.imageio.ImageIO.write(img, "jpg", f)
            val png = org.phoenicx.nova.platform.UserPicture.prepare(f)
            val back = javax.imageio.ImageIO.read(png.inputStream())
            ok("photo becomes a square PNG", back.width == 512 && back.height == 512, "${back.width}x${back.height}")
            sa.setUserPicture(uid, png); sa.setUserPicture(app.api.userId, png)
            app.api.ownPictureChanged(sa.users().first { it.id == app.api.userId }.imageTag)
        }
        ok("profile picture saved", pic.isSuccess && server().optJSONObject("pictures")?.length() == 2, pic.exceptionOrNull()?.toString().orEmpty())
        runCatching { sa.findMissing("abc") }; ok("look for missing details", "/Items/abc/Refresh" in server().optJSONArray("log").toString())
        mem.tab = 2; delay(4000); shot("U1-users")
        t.open = "user:$uid"; delay(3000); shot("U2-user-picture")
        ok("profile picture removed", runCatching { sa.removeUserPicture(uid) }.isSuccess && server().optJSONObject("pictures")?.length() == 1)

        // Library settings: change some, save, and nothing else may change
        mem.tab = 3; delay(3500); shot("L0-libraries")
        t.open = "lib:Movies"; delay(3000)
        listOf("general", "details", "pictures", "subtitles", "previews").forEachIndexed { i, n -> t.part = i; delay(1800); shot("L1-$n") }
        t.part = 0; t.open = "lib:Shows"; delay(3000); shot("L3-no-language-chosen")
        val r = runCatching {
            val lib = sa.libraries().first { it.name == "Movies" }
            val f = org.phoenicx.nova.data.LibraryForm(org.json.JSONObject(lib.options.toString()), sa.libraryChoices("movies", false), null)
            ok("opening a library changes nothing", !f.dirty)
            f.set("PreferredMetadataLanguage", "ml"); f.set("SubtitleDownloadLanguages", listOf("mal", "eng"))
            f.toggle("Podnapisi", "DisabledSubtitleFetchers")
            f.moveType("Movie", "MetadataFetcherOrder", f.typeProviders("Movie", "MetadataFetchers", "MetadataFetcherOrder").map { it.name }, "The Open Movie Database", -1)
            f.toggleType("Movie", "ImageFetchers", "Fanart"); f.setPicture("Movie", "Backdrop", 3, 1920)
            ok("changes are noticed", f.dirty)
            sa.saveLibraryOptions(lib.itemId, f.options)
        }
        val o = server().optJSONArray("libraries")?.optJSONObject(0)?.optJSONObject("LibraryOptions") ?: org.json.JSONObject()
        val mt = o.optJSONArray("TypeOptions")?.optJSONObject(0) ?: org.json.JSONObject()
        ok(
            "library settings reach the server",
            r.isSuccess && o.optString("PreferredMetadataLanguage") == "ml" && o.optJSONArray("SubtitleDownloadLanguages")?.length() == 2 &&
                o.optJSONArray("DisabledSubtitleFetchers")?.toString() == "[\"Podnapisi\"]" && mt.optJSONArray("MetadataFetcherOrder")?.optString(0) == "The Open Movie Database" &&
                mt.optJSONArray("ImageFetchers")?.length() == 2 && mt.optJSONArray("MetadataFetchers")?.length() == 2,
            (r.exceptionOrNull()?.toString() ?: "") + " " + mt,
        )
        ok("other library settings and folders kept", o.optString("FutureSetting") == "keep-me" && o.optJSONArray("PathInfos")?.optJSONObject(0)?.optString("Path") == "/media/movies" && o.optString("MetadataCountryCode") == "IN")

        // A new library with settings and two folders
        t.part = 0; t.open = "lib+"; delay(3000); shot("L2-add-library")
        val add = runCatching {
            val f = org.phoenicx.nova.data.LibraryForm(org.phoenicx.nova.data.LibraryForm.startNew(null), sa.libraryChoices("tvshows", true), null)
            f.set("EnableTrickplayImageExtraction", true)
            sa.addLibrary("Test shows", "tvshows", listOf("/media/a", "/media/b"), f.options)
        }
        val made = sa.libraries().firstOrNull { it.name == "Test shows" }
        ok("library added with its settings", add.isSuccess && made?.paths?.size == 2 && made.type == "tvshows" && made.options.optBoolean("EnableTrickplayImageExtraction") && made.options.optJSONArray("TypeOptions")?.length() == 3, add.exceptionOrNull()?.toString().orEmpty())
        t.open = "lib:Test shows"
    }

    /** What came over from PHOENIXA for Android 2.5 and 2.6 (stand-in server) */
    private suspend fun newInAndroid(nav: Navigator) {
        val app = NovaApp.instance
        val api = app.api
        val prefs = app.prefs
        suspend fun mode(q: String) = org.json.JSONObject(api.raw("GET", "/__mode?$q").second)
        suspend fun saved(id: String) = mode("").optJSONObject(id) ?: org.json.JSONObject()
        suspend fun calls() = org.json.JSONObject(api.raw("GET", "/__log").second).getJSONArray("log").let { a -> (0 until a.length()).map { a.getString(it) } }

        // ---- small pieces ----
        val f = org.phoenicx.nova.data.FileTags.of("Killer (2026) [tmdbid-1688459] - 1080p 8bit H.264 WEB-DL Hin+Mal+Kan.mkv")
        ok("tags from the file's name", f.quality.containsAll(listOf("1080p", "WEB-DL", "H.264")) && f.languages == listOf("Hindi", "Malayalam", "Kannada"), "${f.quality} ${f.languages}")
        val lines = org.phoenicx.nova.player.SubText.parse("1\n00:00:01,500 --> 00:00:03,000\n<i>Hello</i> &amp; <font color=\"#ff0000\">you</font>\n\n2\n01:00:00,000 --> 01:00:02,000\n{\\an8}Sign\n")
        ok("subtitle text is read", lines.size == 2 && lines[0].startMs == 1500L && lines[0].text.text == "Hello & you" && lines[0].place == null && lines[1].place == 0f && lines[1].startMs == 3_600_000L, lines.joinToString { it.text.text })
        val sa = org.phoenicx.nova.data.ServerAdmin(api)
        ok("log: only its end is fetched into memory", runCatching { sa.logTail("x", 5000) }.getOrNull()?.let { it.length < 6000 && it.trimEnd().endsWith("line 199999") } == true)
        // ---- a server before Jellyfin 10.9 ---- (before anything asks for its version)
        mode("old=1")
        ok("old server addresses", runCatching { api.libraries().size }.getOrNull() == 2 && prefs.oldServer != null && calls().any { it.endsWith("/Views") && it.contains("/Users/") })
        mode("old=0"); prefs.oldServer = null
        runCatching { sa.setPassword("fedcba9876543210fedcba9876543210", "new-one"); sa.setPassword(api.userId, "mine", "old-one") }
        val pw = calls().filter { it.startsWith("PASSWORD") }
        ok("password change", pw.size == 2 && pw[0].contains("\"NewPw\": \"new-one\"") && pw[1].contains("\"CurrentPw\": \"old-one\""), pw.joinToString())

        // ---- something new on the server: Home shows it by itself, an episode as its series ----
        nav.reset(Screen.Home); delay(6000)
        org.phoenicx.nova.notify.Push.look()
        shot("N1-home")
        val before = calls().count { it == "GET /Items/Latest" }
        mode("new=1"); org.phoenicx.nova.notify.Push.look(); delay(3000)
        ok("a new title reloads Recently Added", calls().count { it == "GET /Items/Latest" } > before)
        shot("N2-home-new-title")
        nav.push(Screen.Detail("film3")); delay(4000); shot("N3-tags-from-name"); nav.tab(Screen.Home)
        nav.push(Screen.Settings); delay(2500); shot("N4-settings"); nav.tab(Screen.Home)

        // ---- two subtitles ----
        suspend fun open(id: String, ms: Long, sel: org.phoenicx.nova.data.PlaySelection? = null): org.phoenicx.nova.player.PlayerController? {
            PlayerActivity.start(null, id, ms * 10_000, sel)
            var c: org.phoenicx.nova.player.PlayerController? = null
            repeat(50) { if (c?.isPlaying != true || (c?.position ?: 0) <= 0) { delay(400); c = PlayerHost.controllerForTest } }
            return c
        }
        val text = org.phoenicx.nova.player.TRACK_TEXT; val sound = org.phoenicx.nova.player.TRACK_AUDIO
        val look = org.phoenicx.nova.player.SubLook
        val panels = org.phoenicx.nova.player.PlayerTest
        prefs.secondSubLang = null
        val c = open("film1", 10_000, org.phoenicx.nova.data.PlaySelection("film1", 1, 3))
        ok("test film plays", c?.isPlaying == true, "pos ${c?.position} error ${c?.error}")
        if (c != null) {
            delay(3000)
            ok("a film's own subtitle needs nothing from the server", !c.drawsFirst && c.tracks(text).firstOrNull { it.selected }?.streamIndex == 3, c.tracks(text).joinToString { it.label + if (it.selected) "*" else "" })
            shot("S1-one-subtitle", screenRect())
            panels.open = "Subtitles"; delay(1500); shot("S2-subtitles-panel", screenRect())
            panels.open = "SecondSub"; delay(1500); shot("S3-second-panel", screenRect())
            ok("picture subtitle can't be the second", c.secondPictures().size == 1 && c.secondTracks().map { it.streamIndex } == listOf(4, 5))
            c.selectSecond(c.secondTracks().first { it.streamIndex == 4 }); panels.open = "None"; delay(5000)
            ok("two subtitles", c.secondOn && c.drawsFirst && c.cues.isNotEmpty() && c.secondCues.isNotEmpty(), "${c.cues.map { it.text.text }} + ${c.secondCues.map { it.text.text }}")
            var off = 0
            repeat(12) { delay(330)
                val now = (c.player?.status()?.time() ?: 0L) / 2000.0
                val shown = c.cues.firstOrNull()?.text?.text?.substringAfterLast(' ')?.toIntOrNull()
                if (shown == null || now - shown !in -0.25..1.25) { off++; log("at ${now * 2} s the line is $shown") } }
            ok("subtitles in time with the film", off <= 1, "$off of 12 off")
            ok("libVLC's own subtitle is off", (c.player?.subpictures()?.track() ?: 0) < 0)
            shot("S4-two-subtitles", screenRect())
            look.toggleTogether(); look.size1 = 1.4f; look.nextColour(false); delay(1200); shot("S5-apart-bigger-yellow", screenRect())
            panels.open = "SubLook"; delay(1500); shot("S6-look-panel", screenRect())
            panels.open = "Adjust1"; delay(1200)
            val s0 = look.size1; val p0 = look.place1
            key(java.awt.event.KeyEvent.VK_UP); delay(200); key(java.awt.event.KeyEvent.VK_UP); delay(200); key(java.awt.event.KeyEvent.VK_LEFT); delay(400)
            shot("S7-moving", screenRect())
            ok("arrows move and resize", look.place1 != null && look.place1 != p0 && look.size1 < s0, "place ${look.place1} size ${look.size1}")
            key(java.awt.event.KeyEvent.VK_ENTER); delay(500); panels.open = null
            look.reset(); delay(300)
            // The Malayalam file next to the film
            c.select(text, c.tracks(text).first { it.streamIndex == 5 }); delay(3500)
            ok("subtitle file next to the film", c.drawsFirst && c.cues.firstOrNull()?.text?.text?.startsWith("\u0d2e\u0d32") == true && c.secondOn, "${c.cues.map { it.text.text }}")
            shot("S8-malayalam-and-german", screenRect())
            c.select(text, c.tracks(text).first { it.label == "Off" }); delay(1000)
            ok("subtitles off", c.cues.isEmpty() && c.secondCues.isEmpty() && !c.secondOn)
            // Another sound, on the spot
            val p1 = c.position
            c.select(sound, c.tracks(sound).first { it.language == "mal" }); delay(2500)
            ok("another sound without starting again", c.isPlaying && c.position - p1 in 1_000..4_000 && c.tracks(sound).first { it.selected }.language == "mal", "$p1 → ${c.position}")
            PlayerHost.close(); delay(3000)
            ok("the choice is remembered on the server", calls().any { it == "CHOSEN 1 3" })
        }
        // The next time: both are there by themselves
        val again = open("film1", 20_000, org.phoenicx.nova.data.PlaySelection("film1", 1, 3)); delay(4000)
        ok("second subtitle comes back by itself", again?.secondOn == true && again.secondCues.isNotEmpty())
        PlayerHost.close(); delay(2500)

        // ---- the place is always kept ----
        val u = open("film2", 0); u?.seekBy(40_000); delay(5000)
        val at = u?.position ?: 0L
        PlayerHost.close(); delay(4000)
        saved("film2").let { ok("a title of unknown length keeps its place", at > 35_000 && !it.optBoolean("Played") && kotlin.math.abs(it.optLong("PlaybackPositionTicks") / 10_000 - at) < 3_000, "left at $at, server $it") }
        val w = open("film1", 30_000); mode("down=1"); w?.seekBy(30_000); delay(4000)
        val at2 = w?.position ?: 0L
        PlayerHost.close(); delay(6000)
        val kept = org.phoenicx.nova.data.WatchPosition.resumeMs("film1")
        ok("no internet: this PC knows the place", kept != null && at2 > 55_000 && kotlin.math.abs(kept - at2) < 2_000, "left at $at2, kept $kept")
        mode("down=0")
        ok("and the server gets it later", org.phoenicx.nova.data.WatchPosition.syncNow() && kotlin.math.abs(saved("film1").optLong("PlaybackPositionTicks") / 10_000 - at2) < 3_000, saved("film1").toString())

        // ---- how quickly the player answers on a slow line (0.8 s to the server, 1.6 times the film's own speed) ----
        mode("slow=1")
        val q = open("film1", 10_000, org.phoenicx.nova.data.PlaySelection("film1", 1, -1)); delay(4000)
        val vlc = q?.player
        if (q != null && vlc != null) {
            // The longest time the window couldn't react while [what] was done
            suspend fun stall(what: suspend () -> Unit): Long {
                var worst = 0L; var on = true
                val t = kotlin.concurrent.thread {
                    while (on) { val a = System.nanoTime(); runCatching { javax.swing.SwingUtilities.invokeAndWait { } }; worst = maxOf(worst, (System.nanoTime() - a) / 1_000_000); Thread.sleep(5) }
                }
                what(); delay(300); on = false
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { t.join(5000) }
                return worst
            }
            suspend fun moving(from: Long): Long { // ms until the film runs on past [from]
                val a = System.currentTimeMillis()
                while (System.currentTimeMillis() - a < 25_000) { val now = vlc.status().time(); if (now > from + 150 && now < from + 9_000) break; delay(20) }
                return System.currentTimeMillis() - a
            }
            log("speed: pause, window busy ${stall { q.togglePlay(); delay(700) }} ms")
            var ms = 0L
            var busy = stall { val at3 = vlc.status().time(); q.togglePlay(); ms = moving(at3) }
            log("speed: play again after $ms ms, window busy $busy ms")
            for (n in 1..3) {
                delay(2500)
                busy = stall { val to = q.position + 20_000; q.seekBy(20_000); ms = moving(to) }
                log("speed: jump $n, film runs after $ms ms, window busy $busy ms")
            }
            delay(1500); q.togglePlay(); delay(25_000)
            busy = stall { val at3 = vlc.status().time(); q.togglePlay(); ms = moving(at3) }
            log("speed: play after a 25 s pause, film runs after $ms ms, window busy $busy ms")
            q.seekBy(-60_000); delay(700)
            busy = stall { val a = System.currentTimeMillis(); PlayerHost.close(); ms = System.currentTimeMillis() - a }
            log("speed: closing while it loads took $ms ms, window busy $busy ms")
        }
        mode("slow=0")
        nav.tab(Screen.Home); delay(2000)
    }

    /**
     * This PC as a TV for the phone's remote: found and pressed exactly like the Android app does it (PhoneRemote.kt),
     * through a real Jellyfin server.
     */
    private suspend fun phoneRemote(nav: Navigator, filmId: String, filmName: String) {
        val app = NovaApp.instance; val api = app.api; val prefs = app.prefs
        nav.reset(Screen.Home); delay(4000)
        val me = prefs.userId.orEmpty()
        var session = ""
        for (n in 1..8) {
            val (code, body) = runCatching { api.raw("GET", "/Sessions?controllableByUserId=$me&activeWithinSeconds=1800") }.getOrElse { -1 to "" }
            val a = runCatching { org.json.JSONArray(body) }.getOrNull() ?: org.json.JSONArray()
            val all = (0 until a.length()).mapNotNull { a.optJSONObject(it) }.filter { it.optString("DeviceId") == prefs.deviceId }
            fun set(x: org.json.JSONArray?) = x?.let { b -> (0 until b.length()).map { b.optString(it) } }.orEmpty()
            val s = all.firstOrNull { o ->
                o.optString("UserId").replace("-", "").equals(me.replace("-", ""), true) && o.optString("Client") == "PHOENIXA" && o.optBoolean("SupportsRemoteControl") &&
                    "MoveUp" in set(o.optJSONArray("SupportedCommands")) + set(o.optJSONObject("Capabilities")?.optJSONArray("SupportedCommands"))
            }
            if (s != null) { session = s.optString("Id"); log("remote: the phone would show \"${s.optString("DeviceName")}\" · buttons ${set(s.optJSONArray("SupportedCommands"))}"); break }
            log("remote: not found yet ($code, ${all.map { "${it.optString("Client")} ${it.optBoolean("SupportsRemoteControl")}" }})"); delay(3000)
        }
        ok("the phone finds this PC as a TV", session.isNotEmpty())
        if (session.isEmpty()) return
        suspend fun send(path: String, body: org.json.JSONObject? = null) { val c = runCatching { api.raw("POST", path, body).first }.getOrDefault(-1); if (c !in 200..299) log("remote: $path → $c"); delay(1100) }
        suspend fun press(c: String) = send("/Sessions/$session/Command/$c")
        suspend fun play(c: String) = send("/Sessions/$session/Playing/$c")
        // Another program has the keyboard, as when the PC is used from the sofa
        val other = java.awt.Frame("other").apply { setBounds(0, 0, 220, 120); isVisible = true; toFront(); requestFocus() }
        delay(800)
        val seen = mutableListOf<Any?>()
        suspend fun moved(c: String) { press(c); delay(300); seen += org.phoenicx.nova.ui.components.InputMode.lit }
        // The mouse lies still at the right edge, where rows glide on under it
        mouseTo(0.97, 0.45); delay(600)
        moved("MoveDown"); moved("MoveDown"); moved("MoveDown"); moved("MoveUp")
        delay(2500); val stays = org.phoenicx.nova.ui.components.InputMode.lit
        ok("remote: a still mouse doesn't carry the highlight away", stays != null && stays === seen.last())
        ok("remote: PHOENIXA comes to the front", PlayerHost.mainWindow?.isFocused == true)
        ok("remote: arrows move the highlight", null !in seen && seen.zipWithNext().all { (a, b) -> a !== b }, "${seen.toSet().size} different tiles in 4 presses")
        shot("R1-remote-home", screenRect())
        press("GoToSearch"); ok("remote: search", nav.current == Screen.Search, nav.current.toString())
        // The phone's keyboard: the box is known there, OK opens it, letters and Done arrive, arrows leave the box
        val tr = org.phoenicx.nova.remote.TvRemote
        suspend fun told(): String { delay(1500); val a = runCatching { org.json.JSONArray(api.raw("GET", "/Sessions?controllableByUserId=$me&activeWithinSeconds=1800").second) }.getOrNull() ?: return "?"
            return (0 until a.length()).mapNotNull { a.optJSONObject(it) }.firstOrNull { it.optString("Id") == session }?.optJSONObject("Capabilities")?.optString("AppStoreUrl").orEmpty() }
        suspend fun words(k: String, v: String) = send("/Sessions/$session/Command", org.json.JSONObject().put("Name", "SendString").put("Arguments", org.json.JSONObject().put("String", "").put(k, v)))
        val before = told(); ok("phone keyboard: the search box is known", before.startsWith("phoenixa-typing|0|0|"), before)
        press("Select"); val after = told(); ok("phone keyboard: OK opens it", after.startsWith("phoenixa-typing|1|0|"), after)
        words("PhoenixaText", "the"); delay(2500); ok("phone keyboard: letters arrive", nav.searchQuery == "the", nav.searchQuery)
        words("PhoenixaDone", "true"); ok("phone keyboard: done", tr.fieldForTest?.editing != true)
        press("MoveDown"); delay(400); val gone = told(); ok("remote: down leaves the box", tr.fieldForTest == null && gone.isEmpty(), "$gone ${nav.searchResults.size} results")
        shot("R4-remote-results", screenRect())
        press("GoToSearch"); delay(600); ok("remote: search goes back to the box", tr.fieldForTest != null)
        send("/Sessions/$session/Command", org.json.JSONObject().put("Name", "SendString").put("Arguments", org.json.JSONObject().put("String", filmName.take(5)))); delay(2500)
        ok("remote: typed on the phone", nav.current == Screen.Search && nav.searchQuery == filmName.take(5), nav.searchQuery); shot("R2-remote-search", screenRect())
        press("Back"); ok("remote: back", nav.current != Screen.Search, nav.current.toString())
        press("GoHome"); ok("remote: home", nav.current == Screen.Home)
        press("Back"); ok("remote: back on the first page stays", nav.current == Screen.Home)
        send("/Sessions/$session/Command", org.json.JSONObject().put("Name", "DisplayContent").put("Arguments", org.json.JSONObject().put("ItemId", filmId).put("ItemName", filmName).put("ItemType", "Movie"))); delay(3500)
        ok("remote: opens a title", (nav.current as? Screen.Detail)?.itemId == filmId, nav.current.toString())
        press("Select")
        var c: org.phoenicx.nova.player.PlayerController? = null
        repeat(50) { if (c?.isPlaying != true || (c?.position ?: 0) <= 0) { delay(500); c = PlayerHost.controllerForTest } }
        ok("remote: OK plays it", c?.isPlaying == true, "pos ${c?.position}")
        c?.let { pc ->
            delay(4500)   // (the controls have gone)
            val a = pc.position; press("MoveRight"); delay(500); ok("remote: → jumps ahead", pc.position > a + 8_000, "$a → ${pc.position}")
            press("Select"); ok("remote: OK pauses", !pc.playWhenReady)
            other.toFront(); other.requestFocus(); delay(500)
            seen.clear(); moved("MoveLeft"); moved("MoveRight"); moved("MoveRight"); shot("R3-remote-player", screenRect())
            ok("remote: from button to button in the player", seen.toSet().size >= 2 && null !in seen, "${seen.toSet().size} different buttons")
            play("PlayPause"); ok("remote: ▶/❚❚", pc.playWhenReady)
            val b = pc.position; play("Rewind"); delay(600); ok("remote: rewind", pc.position < b, "$b → ${pc.position}")
            val v = pc.volume; press("VolumeDown"); press("VolumeUp"); ok("remote: volume keys leave the film's own volume", pc.volume == v)
            press("GoHome"); delay(1500); ok("remote: home leaves the film", !PlayerHost.isOpen && nav.current == Screen.Home)
        }
        other.dispose(); delay(500)
    }

    private suspend fun festivalsAndLanguages(nav: Navigator) {
        val prefs = NovaApp.instance.prefs
        val i18n = org.phoenicx.nova.i18n.I18n; val season = org.phoenicx.nova.season.Season
        log("country ${org.phoenicx.nova.platform.WindowsRegion.country} · region ${season.here} · Windows language ${i18n.deviceLanguages} → ${i18n.system()}")
        // Every scene is drawn; all on one sheet
        val fests = org.phoenicx.nova.season.Fest.entries; val bad = mutableListOf<String>()
        val w = 320; val h = 180; val cols = 7
        val sheet = java.awt.image.BufferedImage(w * cols, h * ((fests.size + cols - 1) / cols), java.awt.image.BufferedImage.TYPE_INT_RGB)
        fests.forEachIndexed { i, f ->
            runCatching {
                val b = org.jetbrains.skia.Surface.makeRasterN32Premul(w * 3, h * 3)
                org.phoenicx.nova.season.SeasonArt(season.scene(f), 1f, false, false).draw(org.phoenicx.nova.platform.gfx.Canvas(b.canvas), w * 3f, h * 3f, 4.4f)
                val img = javax.imageio.ImageIO.read(java.io.ByteArrayInputStream(b.makeImageSnapshot().encodeToData()!!.bytes))
                sheet.createGraphics().apply { color = java.awt.Color(20, 24, 40); fillRect(i % cols * w, i / cols * h, w, h); drawImage(img, i % cols * w, i / cols * h, w, h, null); color = java.awt.Color.WHITE; drawString("${f.name}  ${season.dates(f)}", i % cols * w + 6, i / cols * h + h - 8) }
                if ((0 until w * 3 step 5).none { x -> (0 until h * 3 step 5).any { y -> img.getRGB(x, y) ushr 24 > 60 } }) bad += "${f.name} empty"
            }.onFailure { bad += "${f.name}: $it" }
        }
        ok("festival scenes", bad.isEmpty() && fests.size > 40, "${fests.size} festivals ${bad.take(5)}")
        shotOf("F0-festivals", sheet)
        ok("festival dates", season.dates(org.phoenicx.nova.season.Fest.Christmas).isNotBlank() && fests.none { season.next(it) == null }, season.dates(org.phoenicx.nova.season.Fest.Onam))
        // The whole app in another language, at once
        val miss = i18n.languages.filter { it.code != "en" }.filter { i18n.text(it.code, "Settings") == "Settings" && i18n.text(it.code, "Search") == "Search" }
        ok("14 languages", i18n.languages.size == 14 && miss.isEmpty(), miss.joinToString { it.code })
        nav.reset(Screen.Home); delay(2500)
        i18n.choose("ml"); season.choose(org.phoenicx.nova.season.Region.Kerala)
        season.startTrial(org.phoenicx.nova.season.Fest.Onam, nav); delay(1500); mouseTo(0.5, 0.7); robot.mouseWheel(-60); delay(2000); shot("F1-home-onam-malayalam")
        season.endTrial(nav); delay(2000); ok("after the preview: back on the list", nav.current == Screen.Seasons); shot("F2-festival-list")
        nav.tab(Screen.Settings); delay(2500); shot("F3-settings-malayalam")
        i18n.choose("de"); delay(1500); shot("F4-settings-german")
        i18n.choose("ar"); nav.reset(Screen.Home); delay(3000); shot("F5-home-arabic")
        i18n.choose("en"); season.choose(null); prefs.language = ""; nav.reset(Screen.Home); delay(1500)
    }
}
