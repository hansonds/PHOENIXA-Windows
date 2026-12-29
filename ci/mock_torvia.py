"""A tiny stand-in for a Jellyfin server with the Torvia plugin, for the CI self-test of
Dashboard -> Torvia only (the real server can't be reached from CI). Records every write."""
import base64, json, os, sys, re, time
from urllib.parse import parse_qs
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

PID = "d793e3f9364f46409ebb7c807bfcb90e"
UID = "0123456789abcdef0123456789abcdef"
CONFIG = {
    "TorBoxApiKey": "tb-secret-key", "PublicServerUrl": "", "LibraryPath": "", "SyncIntervalMinutes": 180,
    "NearestServerPerViewer": True, "TimeZone": "Asia/Kolkata", "IncludeUsenet": True, "FillTrailers": True, "FillPosters": True, "FillBackdrops": False, "FillLogos": True, "FillBestRated": False, "IncludeWebDownloads": False,
    "DirectToClients": True, "ConvertWhenNeeded": True, "ConfigVersion": 3, "LabelAddsSinceUtc": None,
    "FoldersByTag": True, "NameFixes": "Some.Odd.Name = Real Title (2024)", "SigningSecret": "keep-me-unchanged",
    "TmdbApiKey": "tmdb-key", "TorrentioUrl": "https://torrentio.strem.fun", "TorrentioUrl2": "",
    "PushEnabled": True, "PushRemovals": True, "PushProjectId": "phoenixa-test", "PushAppId": "", "PushApiKey": "", "PushSenderId": "",
    "AllowAllUsers": False, "AllowedUserIds": ["fedcba9876543210fedcba9876543210"], "Tags": "movies,tv-shows,cinema",
    "MovieTag": "movies", "TvTag": "tv-shows", "DailyLimitPerUser": 10, "ShowCam": True, "ReturnStreamLink": True, "AllowOwnTorrents": True,
}
CONFIG.update(LivePlaylists=[{"Name": "Malayalam TV", "Url": "http://127.0.0.1:8097/list.m3u", "Enabled": True}], LiveAllowAllUsers=False, LiveAllowedUserIds=[UID])
LOG = []
MESSAGES = [{"id": "m1", "title": "Server restart", "body": "Server restart tonight at 11", "sentAt": "2026-12-20T17:30:00Z", "userIds": []}]
USERS = [
    {"Id": UID, "Name": "admin", "Policy": {"IsAdministrator": True, "IsDisabled": False}, "HasPassword": True},
    {"Id": "fedcba9876543210fedcba9876543210", "Name": "divya", "Policy": {"IsAdministrator": False, "IsDisabled": False}, "HasPassword": True},
    {"Id": "11112222333344445555666677778888", "Name": "jilu", "Policy": {"IsAdministrator": False, "IsDisabled": False}, "HasPassword": True},
]

PICTURES = {}
def dl(*names, on=True): return [{"Name": n, "DefaultEnabled": on} for n in names]
def choices(kind):
    kinds = {"movies": ["Movie"], "tvshows": ["Series", "Season", "Episode"], "music": ["MusicArtist", "MusicAlbum", "Audio"]}.get(kind, ["Movie", "Series", "Season", "Episode"])
    pics = {"Movie": ["Primary", "Art", "Banner", "Disc", "Logo", "Thumb", "Backdrop"], "Series": ["Primary", "Art", "Banner", "Logo", "Thumb", "Backdrop"], "Season": ["Primary", "Banner", "Thumb"]}
    return {"MetadataSavers": dl("Nfo", on=False), "MetadataReaders": dl("Nfo", "Emby Xml"), "SubtitleFetchers": dl("Open Subtitles", "Podnapisi") if kind != "music" else [],
            "LyricFetchers": dl("LrcLib") if kind == "music" else [], "MediaSegmentProviders": dl("Chapter Segments Provider", "Intro Skipper"),
            "TypeOptions": [{"Type": k, "MetadataFetchers": dl("TheMovieDb", "The Open Movie Database"), "ImageFetchers": dl("TheMovieDb", "Fanart", "Screen Grabber"),
                             "SimilarItemProviders": [], "SupportedImageTypes": pics.get(k, ["Primary"]),
                             "DefaultImageOptions": [{"Type": "Backdrop", "Limit": 1, "MinWidth": 1280}] if "Backdrop" in pics.get(k, []) else []} for k in kinds]}
def libopts(path):
    o = {k: False for k in ["EnableLUFSScan", "EnableChapterImageExtraction", "ExtractChapterImagesDuringLibraryScan", "EnableTrickplayImageExtraction", "ExtractTrickplayImagesDuringLibraryScan",
         "SaveLocalMetadata", "EnableEmbeddedTitles", "EnableEmbeddedExtrasTitles", "EnableEmbeddedEpisodeInfos", "SkipSubtitlesIfEmbeddedSubtitlesPresent", "SaveSubtitlesWithMedia", "SaveLyricsWithMedia",
         "SaveTrickplayWithMedia", "PreferNonstandardArtistsTag", "UseCustomTagDelimiters", "AutomaticallyAddToCollection"]}
    o.update({"Enabled": True, "EnablePhotos": True, "EnableRealtimeMonitor": True, "EnableInternetProviders": True, "EnableAutomaticSeriesGrouping": True, "SkipSubtitlesIfAudioTrackMatches": True, "RequirePerfectSubtitleMatch": True,
              "AutomaticRefreshIntervalDays": 0, "PreferredMetadataLanguage": "en", "MetadataCountryCode": "IN", "SeasonZeroDisplayName": "Specials", "AllowEmbeddedSubtitles": "AllowAll",
              "PathInfos": [{"Path": path}], "DisabledLocalMetadataReaders": [], "DisabledSubtitleFetchers": [], "SubtitleFetcherOrder": [], "DisabledMediaSegmentProviders": [], "MediaSegmentProviderOrder": [],
              "DisabledLyricFetchers": [], "LyricFetcherOrder": [], "CustomTagDelimiters": ["/", "|"], "DelimiterWhitelist": [], "TypeOptions": [], "FutureSetting": "keep-me"})
    return o
LIBS = [{"Name": "Movies", "ItemId": "aaaa0000aaaa0000aaaa0000aaaa0000", "CollectionType": "movies", "Locations": ["/media/movies"], "LibraryOptions": libopts("/media/movies")},
        {"Name": "Shows", "ItemId": "bbbb0000bbbb0000bbbb0000bbbb0000", "CollectionType": "tvshows", "Locations": ["/media/shows"], "LibraryOptions": libopts("/media/shows")}]

LIBS[1]["LibraryOptions"].update(PreferredMetadataLanguage="", MetadataCountryCode="")

# ---------- A film with two sounds and three subtitles, one whose length the server doesn't know, and a new episode ----------
FILM = os.environ.get("PHX_FILM", "")
FILES = {"film4": os.environ.get("PHX_BARS", ""), "ch1": os.environ.get("PHX_TS", "")}
MODE = {"down": False, "old": False, "new": False, "slow": False}
STATE = {}   # what the server saved per title
def state(i): return STATE.setdefault(i, {"PlaybackPositionTicks": 0, "Played": False})
def st(kind, index, lang, codec, **k): return dict({"Type": kind, "Index": index, "Language": lang, "Codec": codec, "DisplayTitle": lang, "IsExternal": False, "IsTextSubtitleStream": kind == "Subtitle"}, **k)
STREAMS = [st("Video", 0, None, "h264", Width=1280, Height=720, RealFrameRate=24), st("Audio", 1, "eng", "aac", Channels=2), st("Audio", 2, "mal", "ac3", Channels=6),
           st("Subtitle", 3, "eng", "subrip"), st("Subtitle", 4, "ger", "subrip"), st("Subtitle", 5, "mal", "subrip", IsExternal=True), st("Subtitle", 6, "fre", "pgssub", IsTextSubtitleStream=False, IsExternal=True)]
WORDS = {3: "English line", 4: "Deutsche Zeile", 5: "\u0d2e\u0d32\u0d2f\u0d3e\u0d33\u0d02 \u0d35\u0d30\u0d3f"}
def source(i): return {"Id": i, "Name": "Killer (2026) [tmdbid-1] - 1080p 8bit H.264 WEB-DL Hin+Mal+Kan", "Container": "mkv", "SupportsDirectPlay": True, "SupportsDirectStream": True,
                       "MediaStreams": [] if i in ("film3", "film4") else STREAMS, "DefaultAudioStreamIndex": 1}
def title(i):
    o = {"Id": i, "Name": {"film1": "The Film", "film2": "Unknown Length", "film3": "Never Played", "film4": "Black Bars"}.get(i, i), "Type": "Movie", "ProductionYear": 2026, "UserData": state(i), "MediaSources": [source(i)],
         "MediaStreams": source(i)["MediaStreams"], "Overview": "A test film."}
    if i != "film2": o["RunTimeTicks"] = 1200000000
    return o
EPISODE = {"Id": "ep8", "Name": "Forever", "Type": "Episode", "SeriesId": "show1", "SeriesName": "A Series", "ParentIndexNumber": 1, "IndexNumber": 8, "UserData": {}}
def vtt(i):
    t = lambda n: "%02d:%02d:%02d.000" % (n // 3600, n // 60 % 60, n % 60)
    return "WEBVTT\n\nRegion: id:subtitle width:80% lines:3 regionanchor:50%,100% viewportanchor:50%,90%\n\n" + "".join("%s --> %s region:subtitle line:90%%\n<i>%s</i> %d\n\n" % (t(n), t(n + 2), WORDS[i], n // 2) for n in range(0, 118, 2))

class H(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"   # keep-alive, like Jellyfin
    def log_message(self, *a): pass
    def send(self, code, obj=None):
        b = b"" if obj is None else json.dumps(obj).encode()
        self.send_response(code)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(b)))
        self.end_headers()
        self.wfile.write(b)
    def body(self):
        n = int(self.headers.get("Content-Length") or 0)
        t = self.rfile.read(n).decode() if n else ""
        self.text = t
        try: return json.loads(t) if t else {}
        except Exception: return {}
    def route(self, m):
        p = self.path.split("?")[0].rstrip("/")
        pl = p.lower().replace("-", "")
        b = self.body() if m in ("POST", "DELETE") else None
        LOG.append(m + " " + p)
        q = {k: v[0] for k, v in parse_qs(self.path.partition("?")[2], keep_blank_values=True).items()}
        if p == "/__log": return self.send(200, {"log": LOG, "config": CONFIG, "libraries": LIBS, "pictures": {k: len(v) for k, v in PICTURES.items()}})
        if p == "/__mode":
            MODE.update({k: v == "1" for k, v in q.items()}); return self.send(200, STATE)
        if self.film(m, p, q, b): return
        if p == "/UserImage" and m == "GET":
            data = PICTURES.get(q.get("userId", "").replace("-", ""))
            if data is None: return self.send(404)
            self.send_response(200); self.send_header("Content-Type", "image/png"); self.send_header("Content-Length", str(len(data))); self.end_headers()
            return self.wfile.write(data)
        if p == "/UserImage":
            uid = q.get("userId", "").replace("-", "")
            user = next((u for u in USERS if u["Id"] == uid), None)
            if not user: return self.send(404)
            if m == "DELETE": PICTURES.pop(uid, None); user.pop("PrimaryImageTag", None); return self.send(204)
            data = base64.b64decode(self.text, validate=True)
            if self.headers.get("Content-Type") != "image/png" or data[:4] != b"\x89PNG": return self.send(400)
            PICTURES[uid] = data; user["PrimaryImageTag"] = "pic%d" % len(LOG)
            return self.send(204)
        pic = re.match(r"^/Users/([0-9a-f-]+)/Images/Primary$", p)
        if pic and m == "GET":
            data = PICTURES.get(pic.group(1).replace("-", ""))
            if data is None: return self.send(404)
            self.send_response(200); self.send_header("Content-Type", "image/png"); self.send_header("Content-Length", str(len(data))); self.end_headers()
            return self.wfile.write(data)
        if p == "/Libraries/AvailableOptions": return self.send(200, choices(q.get("libraryContentType", "")))
        if p == "/Localization/Cultures": return self.send(200, [{"DisplayName": n, "TwoLetterISOLanguageName": a, "ThreeLetterISOLanguageName": b3} for n, a, b3 in
            [("Achinese", "", "ace"), ("English", "en", "eng"), ("German", "de", "ger"), ("Hindi", "hi", "hin"), ("Malayalam", "ml", "mal"), ("Tamil", "ta", "tam")]])
        if p == "/Localization/Countries": return self.send(200, [{"DisplayName": "Germany", "TwoLetterISORegionName": "DE"}, {"DisplayName": "India", "TwoLetterISORegionName": "IN"}])
        if p == "/Library/VirtualFolders" and m == "GET": return self.send(200, LIBS)
        if p == "/Library/VirtualFolders" and m == "POST":
            o = b["LibraryOptions"]
            LIBS.append({"Name": q["name"], "ItemId": "cccc%028d" % len(LIBS), "CollectionType": q.get("collectionType"), "Locations": [x["Path"] for x in o["PathInfos"]], "LibraryOptions": o})
            return self.send(204)
        if p == "/Library/VirtualFolders/LibraryOptions":
            lib = next((l for l in LIBS if l["ItemId"] == b["Id"]), None)
            if not lib: return self.send(404)
            lib["LibraryOptions"] = b["LibraryOptions"]; return self.send(204)
        if p == "/Environment/Drives": return self.send(200, [{"Name": "/", "Path": "/"}])
        if p == "/Users/Password": LOG.append("PASSWORD " + q.get("userId", "") + " " + json.dumps(b, sort_keys=True)); return self.send(204)
        if p == "/System/Logs/Log":
            data = "".join("line %d\n" % n for n in range(200000)).encode()
            self.send_response(200); self.send_header("Content-Type", "text/plain"); self.send_header("Content-Length", str(len(data))); self.end_headers()
            return self.wfile.write(data)
        if p == "/System/Info/Public": return self.send(200, {"ServerName": "Torvia Mock", "Version": "10.8.13" if MODE["old"] else "10.10.7", "Id": "mock"})
        if p == "/System/Info": return self.send(200, {"ServerName": "Torvia Mock", "Version": "10.10.7", "Id": "mock", "OperatingSystem": "Linux"})
        if p == "/Users/AuthenticateByName": return self.send(200, {"AccessToken": "tok", "ServerId": "mock", "User": USERS[0]})
        if p in ("/Users/Me", "/Users/" + UID): return self.send(200, USERS[0])
        if p == "/Users": return self.send(200, USERS)
        if p == "/Plugins": return self.send(200, [{"Id": PID, "Name": "Torvia", "Version": "2.4.0.0", "Status": "Active", "CanUninstall": True}])
        if pl == "/plugins/" + PID + "/configuration":
            if m == "POST":
                CONFIG.clear(); CONFIG.update(b); LOG.append("SAVED " + json.dumps(b, sort_keys=True))
                return self.send(204)
            return self.send(200, CONFIG)
        if p.startswith("/Packages/"):
            return self.send(200, {"name": "Torvia", "versions": [{"version": "2.5.0.0", "repositoryUrl": "https://example.org/manifest.json"}]})
        if p == "/PhoenicxTorBox/Status":
            return self.send(200, {"moviesPath": "/config/data/torvia/Movies", "showsPath": "/config/data/torvia/Shows", "byTag": True, "hasKey": True,
                "last": {"FinishedUtc": "2026-12-21T14:20:00Z", "Ok": True, "Message": "Synced: 2 added, 0 removed.", "Movies": 1234, "Shows": 87, "Episodes": 2311,
                         "Tags": [{"Tag": "movies", "Path": "/config/data/torvia/Tags/movies", "Titles": 900}, {"Tag": "cinema", "Path": "/config/data/torvia/Tags/cinema", "Titles": 334}],
                         "Skipped": ["weird.file.name.mkv"]},
                "refreshKey": "abc123", "stats": {"MonthBytes": 512 * 1024**3, "MonthSeconds": 360000, "MonthPlays": 212}})
        if p == "/PhoenicxTorBox/Sync": return self.send(204)
        if p == "/PhoenicxTorBox/Test": return self.send(200, {"ok": True, "message": "Connected as hanson@example.org", "plan": "Pro", "expiresUtc": "2027-01-10T00:00:00Z", "autoRenews": True})
        if p == "/PhoenicxTorBox/CheckPlayback":
            return self.send(200, {"steps": [{"name": "TorBox API key", "ok": True, "detail": "Works (Pro plan)."}, {"name": "A title to test with", "ok": True, "detail": "Some Movie (2024)."}]})
        if p == "/TorviaSearch/Status": return self.send(200, {"ready": True, "version": "2.4.0.0"})
        if p == "/TorviaSearch/Adds":
            return self.send(200, {"isAdmin": True, "items": [
                {"id": "a1", "userName": "divya", "when": "2026-12-21T10:00:00Z", "name": "Some Movie (2024)", "tag": "movies", "quality": "2160p", "size": 21474836480, "canRemove": True, "downloadPercent": 100, "jellyfinItemId": "x"},
                {"id": "a2", "userName": "jilu", "when": "2026-12-20T09:00:00Z", "name": "A Series S01", "tag": "tv-shows", "quality": "1080p", "size": 5368709120, "canRemove": True, "downloadPercent": 42}]})
        if p.startswith("/TorviaSearch/Adds/") and m == "DELETE": return self.send(200, {"ok": True, "message": "Removed, and deleted from TorBox.", "deletedFromTorBox": True})
        if p == "/TorviaPush/Admin/Status":
            return self.send(200, {"enabled": True, "ready": True, "devices": 5, "users": 3, "myDevices": 1, "hasGoogleServices": True, "projectId": "phoenixa-test",
                                   "serviceAccountEmail": "push@phoenixa-test.iam.gserviceaccount.com", "deviceUsers": []})
        if p == "/TorviaPush/Admin/Messages": return self.send(200, {"messages": MESSAGES})
        if p == "/TorviaPush/Admin/DeleteMessage": MESSAGES[:] = [x for x in MESSAGES if x["id"] != b.get("id")]; return self.send(200, {})
        if p == "/TorviaPush/Admin/Send": return self.send(200, {"pushed": True, "ok": 5, "failed": 0})
        if p == "/TorviaPush/Test": return self.send(204)
        if p == "/TorviaPush/Messages": return self.send(200, {"messages": []})
        if p in ("/Sessions", "/Devices", "/ScheduledTasks"): return self.send(200, [] if p != "/Devices" else {"Items": []})
        if m == "GET": return self.send(200, {"Items": [], "TotalRecordCount": 0})
        return self.send(204)
    def film(self, m, p, q, b):
        """True when it was about the test films (or the address isn't there on an old server)"""
        ok = lambda c, o=None: (self.send(c, o), True)[1]
        views = {"Items": [{"Id": l["ItemId"], "Name": l["Name"], "CollectionType": l["CollectionType"], "Type": "CollectionFolder"} for l in LIBS[:2]], "TotalRecordCount": 2}
        if MODE["old"] and p.startswith(("/UserViews", "/UserItems", "/UserPlayedItems", "/UserFavoriteItems")): return ok(404)
        if p == "/UserViews" or p == "/Users/" + UID + "/Views": return ok(200, views)
        if MODE["down"] and (p.startswith("/Sessions/Playing") or p.startswith("/UserItems/") or (p.startswith("/Items/film") and p.count("/") == 2)): return ok(503)
        g = re.match(r"^/UserItems/(film\d)/UserData$", p)
        if g and m == "POST":
            state(g.group(1)).update({k: v for k, v in b.items() if k in ("PlaybackPositionTicks", "Played", "LastPlayedDate")}); return ok(200, state(g.group(1)))
        g = re.match(r"^/UserPlayedItems/(film\d)$", p)
        if g: state(g.group(1)).update(Played=m == "POST", PlaybackPositionTicks=0); return ok(200, state(g.group(1)))
        if p.startswith("/Sessions/Playing") and b.get("ItemId", "").startswith("film"):
            i, t = b["ItemId"], b.get("PositionTicks")
            if t is not None:
                # Like Jellyfin: a title without a length counts as watched at once
                if i == "film2": state(i).update(Played=t > 0, PlaybackPositionTicks=0)
                else: state(i).update(PlaybackPositionTicks=t)
            if "SubtitleStreamIndex" in b: LOG.append("CHOSEN %s %s" % (b.get("AudioStreamIndex"), b["SubtitleStreamIndex"]))
            return ok(204)
        g = re.match(r"^/Items/(film\d)(/PlaybackInfo)?$", p)
        if g: return ok(200, {"MediaSources": [source(g.group(1))], "PlaySessionId": "s"} if g.group(2) else title(g.group(1)))
        g = re.match(r"^/Videos/(film\d)/.*/Subtitles/(\d)/0/Stream.vtt$", p)
        if g:
            data = vtt(int(g.group(2))).encode()
            self.send_response(200); self.send_header("Content-Type", "text/vtt"); self.send_header("Content-Length", str(len(data))); self.end_headers(); self.wfile.write(data); return True
        if re.match(r"^/Videos/(film\d|ch1)/stream", p):
            if MODE["slow"]: time.sleep(0.8)   # a far-away server on a slow line
            path = FILES.get(p.split("/")[2]) or FILM
            size = os.path.getsize(path); r = re.match(r"bytes=(\d+)-(\d*)", self.headers.get("Range") or "")
            a = int(r.group(1)) if r else 0; e = int(r.group(2)) if r and r.group(2) else size - 1
            self.send_response(206 if r else 200); self.send_header("Content-Type", "video/x-matroska"); self.send_header("Accept-Ranges", "bytes"); self.send_header("Content-Length", str(e - a + 1))
            if r: self.send_header("Content-Range", "bytes %d-%d/%d" % (a, e, size))
            self.end_headers()
            try:
                with open(path, "rb") as f:
                    f.seek(a); left = e - a + 1
                    while left > 0:
                        d = f.read(min(65536, left)); left -= len(d); self.wfile.write(d)
                        if MODE["slow"]: time.sleep(65536 / (size / 120 * 1.6))
            except OSError: self.close_connection = True
            return True
        if p == "/TorviaLive/Playlists": return ok(200, {"playlists": [{"id": "1", "name": "Malayalam TV"}]})
        if p == "/TorviaLive/Playlists/1/m3u":
            data = open(os.path.join(os.path.dirname(FILES["ch1"]), "list.m3u"), "rb").read()
            self.send_response(200); self.send_header("Content-Type", "audio/x-mpegurl"); self.send_header("Content-Length", str(len(data))); self.end_headers(); self.wfile.write(data); return True
        if p == "/TorviaLive/Admin/Check": return ok(200, {"ok": True, "channels": 5} if "8097" in b.get("url", "") else {"ok": False, "error": "There is no file at that link"})
        if p == "/LiveTv/Channels": return ok(200, {"Items": [{"Id": "ch1", "Name": "Tuner One", "ChannelNumber": "101", "Type": "TvChannel", "ChannelType": "TV", "CurrentProgram": {"Name": "News at nine"}, "UserData": {"IsFavorite": True}}], "TotalRecordCount": 1})
        if p == "/Items/ch1/PlaybackInfo": return ok(200, {"MediaSources": [{"Id": "ch1", "LiveStreamId": "L1"}], "PlaySessionId": "s9"})
        if p == "/Items/Latest":
            if q.get("ParentId", "").startswith("aaaa"): return ok(200, ([title("film3")] if MODE["new"] else []) + [title("film1"), title("film2")])
            return ok(200, [EPISODE])
        if p == "/Items" and q.get("Limit") == "1": return ok(200, {"Items": [{"Id": "film3" if MODE["new"] else "ep8"}], "TotalRecordCount": 4 if MODE["new"] else 3})
        return False
    def do_GET(self): self.route("GET")
    def do_POST(self): self.route("POST")
    def do_DELETE(self): self.route("DELETE")

ThreadingHTTPServer(("127.0.0.1", int(sys.argv[1]) if len(sys.argv) > 1 else 8096), H).serve_forever()
