#!/usr/bin/env python3
"""Sync server for Cow Records. One file, Python 3.10+, no packages.

    python3 cowsync.py serve          run the server (127.0.0.1:5759 unless HOST/PORT say otherwise)
    python3 cowsync.py code           show the herd's 10-digit code
    python3 cowsync.py newcode        replace the code (phones already joined stay joined)
    python3 cowsync.py devices        list joined phones
    python3 cowsync.py remove NUMBER  sign one phone out

Set ADMIN to a file path to also answer "code" or "newcode" on a Unix socket there, so another program on this
machine (a web page of yours, say) can show the code. The reply is the code and how many phones are joined.
Only users allowed to write to the socket file can ask; it is never reachable over the network.

Data lives in DATA (default ./data). Put HTTPS in front of it: the app only talks https.
"""
import hashlib
import json
import os
import secrets
import socketserver
import sqlite3
import sys
import threading
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

VERSION = "1.0.0"
MAX_DEVICES = 10
MAX_BODY = 5_000_000
TABLES = {"animals", "events", "bull", "tasks"}
# Wrong codes allowed per 15 minutes, from one address and from everyone together.
PER_ADDRESS, EVERYONE, WINDOW = 5, 30, 900


def digest(token):
    return hashlib.sha256(token.encode()).hexdigest()


class Herd:
    def __init__(self, folder):
        os.makedirs(folder, mode=0o700, exist_ok=True)
        self.db = sqlite3.connect(os.path.join(folder, "cows.db"), check_same_thread=False, timeout=30)
        self.lock = threading.Lock()
        self.wrong = []  # (when, address)
        with self.db:
            self.db.executescript("""
                CREATE TABLE IF NOT EXISTS rows (t TEXT, id TEXT, d TEXT, ts INTEGER, seq INTEGER, PRIMARY KEY (t, id));
                CREATE INDEX IF NOT EXISTS rows_seq ON rows (seq);
                CREATE TABLE IF NOT EXISTS devices (n INTEGER PRIMARY KEY, name TEXT, token TEXT UNIQUE, seen INTEGER);
                CREATE TABLE IF NOT EXISTS meta (k TEXT PRIMARY KEY, v TEXT);
            """)
            self.db.execute("INSERT OR IGNORE INTO meta VALUES ('code', ?)", (self.make_code(),))

    @staticmethod
    def make_code():
        return "".join(secrets.choice("0123456789") for _ in range(10))

    def code(self):
        return self.db.execute("SELECT v FROM meta WHERE k = 'code'").fetchone()[0]

    def new_code(self):
        with self.lock, self.db:
            self.db.execute("UPDATE meta SET v = ? WHERE k = 'code'", (self.make_code(),))
        return self.code()

    def admin(self, ask):
        if ask not in ("code", "newcode"):
            return ""
        code = self.code() if ask == "code" else self.new_code()
        with self.lock:
            return f"{code} {self.db.execute('SELECT COUNT(*) FROM devices').fetchone()[0]}"

    def join(self, code, name, address):
        with self.lock, self.db:
            now = time.time()
            self.wrong = [w for w in self.wrong if now - w[0] < WINDOW]
            if len(self.wrong) >= EVERYONE or sum(a == address for _, a in self.wrong) >= PER_ADDRESS:
                return 429, {"error": "Too many wrong codes. Wait 15 minutes."}
            if not secrets.compare_digest(str(code).encode(), self.code().encode()):
                self.wrong.append((now, address))
                return 403, {"error": "That code is not right."}
            if self.db.execute("SELECT COUNT(*) FROM devices").fetchone()[0] >= MAX_DEVICES:
                return 409, {"error": f"{MAX_DEVICES} phones are already joined."}
            token = secrets.token_urlsafe(32)
            self.db.execute("INSERT INTO devices (name, token, seen) VALUES (?, ?, ?)",
                            (str(name)[:60], digest(token), int(now)))
            animals = self.db.execute("SELECT COUNT(*) FROM rows WHERE t = 'animals' AND d IS NOT NULL").fetchone()[0]
            return 200, {"token": token, "animals": animals}

    def device(self, token):
        row = self.db.execute("SELECT n FROM devices WHERE token = ?", (digest(token),)).fetchone()
        return row[0] if row else None

    def leave(self, token):
        with self.lock, self.db:
            self.db.execute("DELETE FROM devices WHERE token = ?", (digest(token),))

    def sync(self, device, since, changes):
        """Newest change to a row wins. Returns everything after [since], plus the winner of every refused change."""
        with self.lock, self.db:
            now = int(time.time() * 1000)
            seq = self.db.execute("SELECT COALESCE(MAX(seq), 0) FROM rows").fetchone()[0]
            if since > seq:
                since = 0  # the server was restored from an older copy
            refused = []
            for change in changes:
                t, row_id, data = change["t"], str(change["id"]), change.get("d")
                if t not in TABLES or not (data is None or isinstance(data, dict)):
                    raise ValueError("bad row")
                ts = min(int(change["ts"]), now)  # a phone with a fast clock must not win forever
                old = self.db.execute("SELECT ts FROM rows WHERE t = ? AND id = ?", (t, row_id)).fetchone()
                if old and old[0] >= ts:
                    refused.append((t, row_id))
                    continue
                seq += 1
                text = None if data is None else json.dumps(data, sort_keys=True)
                self.db.execute("INSERT OR REPLACE INTO rows VALUES (?, ?, ?, ?, ?)", (t, row_id, text, ts, seq))
            self.db.execute("UPDATE devices SET seen = ? WHERE n = ?", (now // 1000, device))
            found = self.db.execute("SELECT t, id, d, ts FROM rows WHERE seq > ? ORDER BY seq", (since,)).fetchall()
            sent = {(r[0], r[1]) for r in found}
            for key in refused:
                if key not in sent:
                    found += self.db.execute("SELECT t, id, d, ts FROM rows WHERE t = ? AND id = ?", key).fetchall()
            rows = [{"t": t, "id": i, "d": None if d is None else json.loads(d), "ts": ts} for t, i, d, ts in found]
            return {"seq": seq, "rows": rows}


class Handler(BaseHTTPRequestHandler):
    herd = None
    server_version = "cowsync/" + VERSION
    sys_version = ""
    timeout = 30

    def reply(self, status, body):
        data = json.dumps(body).encode()
        self.send_response(status)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)

    def log_message(self, form, *args):
        print(self.address(), form % args, flush=True)  # request line and status only: never codes or tokens

    def address(self):
        # Behind a proxy on this machine, the real address is in the header it sets.
        peer = self.client_address[0]
        return (self.headers.get("X-Real-IP") if peer == "127.0.0.1" and self.headers else None) or peer

    def do_GET(self):
        if self.path == "/health":
            return self.reply(200, {"ok": True, "version": VERSION})
        self.reply(404, {"error": "Not found"})

    def do_POST(self):
        try:
            size = int(self.headers.get("Content-Length") or 0)
            if not 0 <= size <= MAX_BODY:
                return self.reply(413, {"error": "Too big"})
            body = json.loads(self.rfile.read(size) or b"{}")
            if self.path == "/join":
                return self.reply(*self.herd.join(body.get("code", ""), body.get("name", ""), self.address()))
            token = (self.headers.get("Authorization") or "").removeprefix("Bearer ")
            device = self.herd.device(token)
            if device is None:
                return self.reply(401, {"error": "This phone is not joined."})
            if self.path == "/sync":
                return self.reply(200, self.herd.sync(device, int(body.get("since", 0)), body.get("changes", [])))
            if self.path == "/leave":
                self.herd.leave(token)
                return self.reply(200, {"ok": True})
            self.reply(404, {"error": "Not found"})
        except (ValueError, KeyError, TypeError, AttributeError):
            self.reply(400, {"error": "Bad request"})


class Admin(socketserver.StreamRequestHandler):
    herd = None
    timeout = 5

    def handle(self):
        self.wfile.write(self.herd.admin(self.rfile.readline(20).decode(errors="replace").strip()).encode())


def serve_admin(herd, path):
    if os.path.exists(path):
        os.remove(path)  # left over from the last run
    Admin.herd = herd
    server = socketserver.ThreadingUnixStreamServer(path, Admin)
    os.chmod(path, 0o660)
    threading.Thread(target=server.serve_forever, daemon=True).start()
    return server


def main(args):
    herd = Herd(os.environ.get("DATA", "data"))
    command = args[0] if args else ""
    if command == "serve":
        Handler.herd = herd
        if os.environ.get("ADMIN"):
            serve_admin(herd, os.environ["ADMIN"])
        server = ThreadingHTTPServer((os.environ.get("HOST", "127.0.0.1"), int(os.environ.get("PORT", "5759"))), Handler)
        print(f"cowsync {VERSION} on {server.server_address[0]}:{server.server_address[1]}", flush=True)
        server.serve_forever()
    elif command in ("code", "newcode"):
        print(herd.code() if command == "code" else herd.new_code())
    elif command == "devices":
        for n, name, seen in herd.db.execute("SELECT n, name, seen FROM devices ORDER BY n"):
            print(f"{n}\t{name}\tlast seen {time.strftime('%Y-%m-%d %H:%M', time.localtime(seen))}")
    elif command == "remove" and len(args) == 2:
        with herd.db:
            gone = herd.db.execute("DELETE FROM devices WHERE n = ?", (args[1],)).rowcount
        print("removed" if gone else "no such phone")
    else:
        sys.exit(__doc__)


if __name__ == "__main__":
    main(sys.argv[1:])
