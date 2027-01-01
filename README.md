<div align="center">

<img src="docs/logo.png" alt="PHOENIXA" width="200" />

# PHOENIXA for Windows

**The cinematic Jellyfin client, now on your Windows PC and laptop.**

The same PHOENIXA as on Fire TV, Android TV and Android phones: the same look, the same pages and the same features, made for the mouse and the keyboard.

[![Build](https://github.com/hansonds/PHOENIXA-Windows/actions/workflows/build.yml/badge.svg)](https://github.com/hansonds/PHOENIXA-Windows/actions/workflows/build.yml)
![Platform](https://img.shields.io/badge/platform-Windows%2010%20%7C%2011%20(64--bit)-6ce5f5)

<a href="https://github.com/hansonds/PHOENIXA-Windows/releases/latest/download/PHOENIXA-Windows-Setup.exe"><img src="https://img.shields.io/badge/Download-PHOENIXA%20for%20Windows-181717?style=for-the-badge&logo=windows&logoColor=white" alt="Download PHOENIXA for Windows" height="48" /></a>

</div>

---

## 📥 Install

Download from **[Releases → latest](https://github.com/hansonds/PHOENIXA-Windows/releases/latest)**:

| File | What it is |
|---|---|
| **PHOENIXA-Windows-Setup.exe** | The installer (recommended). No admin rights needed; choose the folder (any drive) and whether you want a desktop icon. |
| **PHOENIXA-Windows-portable.zip** | No installation: unzip anywhere and run `PHOENIXA.exe`. |

Everything is included: the player (libVLC, the engine of VLC) and Java come inside PHOENIXA, so nothing else has to be installed.

> The first time, Windows may say **"Windows protected your PC"** because the app isn't signed yet: click **More info → Run anyway**.

To update, run the new installer: it closes PHOENIXA, removes the older version by itself and keeps your sign-ins, settings and downloads. To remove PHOENIXA: Windows Settings → Apps; it asks whether your data should go too.

---

## ✨ Features

Everything the Android app has, the Windows way:

### Home
- **Featured carousel** with backdrops, title logos, rating, year, runtime and quality badges; it turns by itself, and you can flip it with ◀ ▶ or by dragging.
- **Continue Watching**, **Next Up**, **Recently Added** for each library and **My Favorites**.
- The top bar (**Home · Library · Search · Add · Profile**) with the clock, plus **Watch together**.
- The **glass highlight** glides to the card under your mouse pointer (or the keyboard's highlight).
- **F5** reloads a page. Coming back to PHOENIXA after a while, or closing the player, refreshes Home.
- Make the window narrow and PHOENIXA switches to the phone layout, with the bottom bar (like a tablet held upright); its top strip shows the time and, on a laptop, the battery.

### Browsing and title pages
- Library grids sorted by Recently Added, A–Z, Top Rated, Release Year or Random; PHOENIXA remembers where you were.
- Collections, Favorites (All / Movies / Shows / Episodes) and Search (**Ctrl+F** from anywhere; the mic button starts Windows voice typing).
- Title pages with logo, details, genres, tagline, story, "Ends at", **Version / Audio / Subtitles** pickers, quality badges (4K, HDR10, HDR10+, Dolby Vision, HLG, Atmos, TrueHD, DTS, 5.1 / 7.1), seasons and episodes, Cast & Crew with **actor pages**, Watched, Favourite, More Like This and **Extras** (trailers, behind the scenes…). **Trailer** opens the online trailer in your browser when the server has none.
- A round **Back** button at the left of every page; **Esc**, **Alt+←** and the mouse's back button work everywhere.

### Live TV
- **Your own M3U playlists** (**Settings → IPTV M3U**), playlists the server owner shares through Torvia, and the server's own Live TV. **Live TV** appears in the menu once there are channels, in the playlist's own order, with logos.
- In the player: **▲ ▼** or Page up / down for the channel before / after, **◀** or a right-click for the channel list, sound, subtitles, screen size and stream info. A stream that drops is opened again by itself. Old MPEG-2 channels play too.
- A playlist on your phone can be sent to the PC with **Send to TV**. PHOENIXA comes with no playlist and no channels; use only playlists you're entitled to use.

### Your phone as the remote
- **Type with the phone's keyboard:** press OK on a text box (or Search) on the phone's remote, and every letter you type appears on the PC at once.
- With the same profile on both, the PC is a TV for the Android app: **Use as remote**, **Play on TV** and **Continue on TV** work with it.

### Player
- **libVLC** (the engine of VLC) plays your files **exactly as they are (direct play)**: H.264, HEVC 10-bit, AV1, VP9, HDR10 / HDR10+ / HLG (Dolby Vision through its HDR10 part), **DTS / DTS-HD, TrueHD, E-AC3**, PGS and ASS subtitles, using your graphics card to decode.
- Audio and subtitle pickers with real language names; your choice is **remembered, also per series**.
- **Find subtitles online** (OpenSubtitles plugin on the server), speed 0.5×–2×, screen size (Fit, Zoom, Stretch), info with synopsis and cast, **auto-play next episode**, progress synced to your server, Watch together.
- **Mouse:** move to show the controls · click the picture to pause / play · double-click for full screen · scroll for volume · right-click for quick options · hold the button for 2× speed. The player is a normal window (minimise, maximise, close, resize) that opens maximised; **F**, **F11** or a double-click makes it full screen.
- **Keyboard:** Space / K play-pause · ← → 10 s (hold for 30 s steps) · ↑ ↓ volume · M mute · F / F11 full screen · N next episode · S subtitles · A audio · I info · Q quick options · Z screen size · , . speed · Esc: full screen → window → back to the page.
- Paused for a minute: a screensaver of pictures from your library. Windows doesn't go to sleep while a film plays.

### Downloads (laptops on the move)
- Download movies, the next episode or a whole season to watch **without internet**. They're kept in PHOENIXA's own folder and play inside PHOENIXA; Downloads continue after a dropped connection.
- **Settings → Downloads** lists them with progress, speed, space used and free; play, delete or open the folder. With no internet, Home offers **Watch downloads**. Near the end of a download, PHOENIXA offers to delete it.

### Watch together (SyncPlay)
- Start or join a **watch party**: everyone watches the same title at the same moment; pause, play, seek and next episode happen for the whole group. Works together with the Jellyfin web page and the official apps.

### Add (Torvia servers)
- With the **[Torvia](https://github.com/hansonds/Torvia-Jellyfin)** plugin on your server, the **Add** tab appears for allowed users: search by name or TMDB / IMDb link, filter releases (quality, type, video, language, sort) and add one; PHOENIXA waits for it to appear and opens it.
- **Add a link**: paste a magnet link or choose a `.torrent` file. **My adds** with Open and Remove (admins see everyone's).

### Messages
- **Messages from the server owner** (Torvia → Push notifications → Send a message) appear at the top of PHOENIXA, even during a film, and as a **Windows notification** (Settings → Notifications).

### Dashboard (server admins only)
- Only for administrators of your server, in the top bar and in Settings: who's watching now, recent activity, signed-in devices (rename, sign out), Quick Connect for another device, library scan, restart and shut down, and Torvia (version and update, sync, send a message).

### Comfort
- **Quick Connect** sign-in, **Profiles** ("Who's watching?"), **11 colour themes**, card size, **interface size**, streaming quality, Direct play only, auto-play next, carousel rotation.
- PHOENIXA remembers the window's size and place. Your server's Devices page shows your PC by its own name.

---

## ⌨️ Shortcuts

| Where | Key | Action |
|---|---|---|
| Anywhere | **Esc**, **Alt+←**, mouse back button | Back |
| Anywhere | **Ctrl+F** | Search |
| Anywhere | **F11** | Full screen |
| Pages | **F5** | Reload |
| Pages | **Arrow keys**, **Enter** | Move the highlight, open |
| Player | **Space / K** | Play / pause |
| Player | **← →** | Back / forward 10 s (hold: 30 s) |
| Player | **↑ ↓**, mouse wheel | Volume |
| Player | **M** · **F** · **N** | Mute · full screen · next episode |
| Player | **S** · **A** · **I** · **Q** | Subtitles · audio · info · quick options |

---

## Privacy

PHOENIXA has no account system of its own and sends nothing to its developer. Your sign-in, watch history and settings go only to **your own Jellyfin server**, and stay on your PC (`%APPDATA%\PHOENIXA`). Downloads and the picture cache are in `%LOCALAPPDATA%\PHOENIXA`.

For anything else, email **hanson.in@outlook.com**.

---

## 🛠 Build from source

Every push builds PHOENIXA with GitHub Actions on Windows (installer and portable zip), tests it, and publishes it to **Releases → latest**.

The test starts the packaged app, signs in, opens every page, plays a film with the real player (seek, pause, panels, full screen) and starts and leaves a watch party. It uses Jellyfin's public demo server, or your own server when the repository has the secrets `PHX_SERVER`, `PHX_USER` and `PHX_PASS`.

Locally you need JDK 17+ and Gradle 8.14; put libVLC (`libvlc.dll`, `libvlccore.dll` and `plugins\` from VLC 3.0 64-bit) in `appResources\windows\vlc`, then:

```bash
gradle run                 # start PHOENIXA
gradle createDistributable # build the app; then the installer with Inno Setup: iscc installer\PHOENIXA.iss
```

**Tech stack:** Kotlin · Compose Multiplatform for Desktop · libVLC (vlcj) · Coil · OkHttp

---

## 🤖 AI disclosure

PHOENIXA was built with help from AI. I'm not a professional developer: I designed the app, decided how it should look and behave, and test the builds myself. Much of the code was written by an AI assistant, working from my instructions and bug reports. The full source is here, so anyone can read or review it.

---

## 🙏 Credits

- Created by **[Hanson](https://github.com/hansonds)** · 🌐 [phoenicx.org](https://phoenicx.org)
- Powered by **[Jellyfin](https://jellyfin.org)**, the free software media system.
- Playback by **[libVLC](https://www.videolan.org/vlc/libvlc.html)** (VideoLAN, LGPL-2.1) through **[vlcj](https://github.com/caprica/vlcj)** (GPL-3.0); the full source of PHOENIXA for Windows is in this repository.

PHOENIXA is an independent project and is not affiliated with or endorsed by the Jellyfin project, VideoLAN or Microsoft.
