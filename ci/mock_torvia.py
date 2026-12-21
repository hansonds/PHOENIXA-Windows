"""A tiny stand-in for a Jellyfin server with the Torvia plugin, for the CI self-test of
Dashboard -> Torvia only (the real server can't be reached from CI). Records every write."""
import json, sys, re
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

PID = "d793e3f9364f46409ebb7c807bfcb90e"
UID = "0123456789abcdef0123456789abcdef"
CONFIG = {
    "TorBoxApiKey": "tb-secret-key", "PublicServerUrl": "", "LibraryPath": "", "SyncIntervalMinutes": 180,
    "NearestServerPerViewer": True, "TimeZone": "Asia/Kolkata", "IncludeUsenet": True, "IncludeWebDownloads": False,
    "DirectToClients": True, "ConvertWhenNeeded": True, "ConfigVersion": 3, "LabelAddsSinceUtc": None,
    "FoldersByTag": True, "NameFixes": "Some.Odd.Name = Real Title (2024)", "SigningSecret": "keep-me-unchanged",
    "TmdbApiKey": "tmdb-key", "TorrentioUrl": "https://torrentio.strem.fun", "TorrentioUrl2": "",
    "PushEnabled": True, "PushRemovals": True, "PushProjectId": "phoenixa-test", "PushAppId": "", "PushApiKey": "", "PushSenderId": "",
    "AllowAllUsers": False, "AllowedUserIds": ["fedcba9876543210fedcba9876543210"], "Tags": "movies,tv-shows,cinema",
    "MovieTag": "movies", "TvTag": "tv-shows", "DailyLimitPerUser": 10, "ShowCam": True, "ReturnStreamLink": True, "AllowOwnTorrents": True,
}
LOG = []
MESSAGES = [{"id": "m1", "title": "Server restart", "body": "Server restart tonight at 11", "sentAt": "2026-12-20T17:30:00Z", "userIds": []}]
USERS = [
    {"Id": UID, "Name": "admin", "Policy": {"IsAdministrator": True, "IsDisabled": False}, "HasPassword": True},
    {"Id": "fedcba9876543210fedcba9876543210", "Name": "divya", "Policy": {"IsAdministrator": False, "IsDisabled": False}, "HasPassword": True},
    {"Id": "11112222333344445555666677778888", "Name": "jilu", "Policy": {"IsAdministrator": False, "IsDisabled": False}, "HasPassword": True},
]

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
        try: return json.loads(t) if t else {}
        except Exception: return {}
    def route(self, m):
        p = self.path.split("?")[0].rstrip("/")
        pl = p.lower().replace("-", "")
        b = self.body() if m in ("POST", "DELETE") else None
        LOG.append(m + " " + p)
        if p == "/__log": return self.send(200, {"log": LOG, "config": CONFIG})
        if p == "/System/Info/Public": return self.send(200, {"ServerName": "Torvia Mock", "Version": "10.10.7", "Id": "mock"})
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
        if p in ("/Sessions", "/Devices", "/ScheduledTasks", "/Library/VirtualFolders"): return self.send(200, [] if p != "/Devices" else {"Items": []})
        if m == "GET": return self.send(200, {"Items": [], "TotalRecordCount": 0})
        return self.send(204)
    def do_GET(self): self.route("GET")
    def do_POST(self): self.route("POST")
    def do_DELETE(self): self.route("DELETE")

ThreadingHTTPServer(("127.0.0.1", int(sys.argv[1]) if len(sys.argv) > 1 else 8096), H).serve_forever()
