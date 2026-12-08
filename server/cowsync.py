#!/usr/bin/env python3
"""Sync server for Cow Records. One file, Python 3.10+, no packages.

    python3 cowsync.py serve          run the server (127.0.0.1:5759 unless HOST/PORT say otherwise)
    python3 cowsync.py code           show the herd's 10-digit code
    python3 cowsync.py newcode        replace the code (phones already joined stay joined)
    python3 cowsync.py devices        list joined phones
    python3 cowsync.py remove NUMBER  sign one phone out
    python3 cowsync.py feedback       read what people sent from the app

Set ADMIN to a file path to also answer on a Unix socket there, so another program on this machine (a web page of
yours, say) can ask. "code" and "newcode" reply with the code and how many phones are joined; "feedback" replies with
JSON; "delete NUMBER" removes one piece of feedback; "devices" lists joined phones and "remove NUMBER" signs one out.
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

VERSION = "1.3.0"
MAX_DEVICES = 10
MAX_BODY = 5_000_000
STRANGER_BODY = 20_000  # joining and feedback: all that is read from someone without a token
TABLES = {"animals", "events", "bull", "tasks", "pastures", "stays", "plots", "moves", "trash"}
# Feedback needs no code, so it is capped: notes per address and from everyone in an hour, and how many are kept.
NOTES_ADDRESS, NOTES_EVERYONE, NOTES_KEPT, NOTE_LENGTH = 5, 30, 200, 2000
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
        self.sent = []  # feedback, (when, address)
        with self.db:
            self.db.executescript("""
                CREATE TABLE IF NOT EXISTS rows (t TEXT, id TEXT, d TEXT, ts INTEGER, seq INTEGER, PRIMARY KEY (t, id));
                CREATE INDEX IF NOT EXISTS rows_seq ON rows (seq);
                CREATE TABLE IF NOT EXISTS devices (n INTEGER PRIMARY KEY, name TEXT, token TEXT UNIQUE, seen INTEGER);
                CREATE TABLE IF NOT EXISTS feedback (n INTEGER PRIMARY KEY, at INTEGER, text TEXT, about TEXT);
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

    def add_feedback(self, text, about, address):
        text = str(text).strip()[:NOTE_LENGTH]
        if not text:
            return 400, {"error": "Nothing to send."}
        with self.lock, self.db:
            now = time.time()
            self.sent = [s for s in self.sent if now - s[0] < 3600]
            full = self.db.execute("SELECT COUNT(*) FROM feedback").fetchone()[0] >= NOTES_KEPT
            if full or len(self.sent) >= NOTES_EVERYONE or sum(a == address for _, a in self.sent) >= NOTES_ADDRESS:
                return 429, {"error": "Too much feedback just now. Try again later."}
            self.sent.append((now, address))
            self.db.execute("INSERT INTO feedback (at, text, about) VALUES (?, ?, ?)", (int(now), text, str(about)[:200]))
        return 200, {"ok": True}

    def feedback(self):
        with self.lock:
            found = self.db.execute("SELECT n, at, text, about FROM feedback ORDER BY n DESC").fetchall()
        return [{"n": n, "at": at, "text": text, "about": about} for n, at, text, about in found]

    def remove_device(self, n):
        with self.lock, self.db:
            return self.db.execute("DELETE FROM devices WHERE n = ?", (n,)).rowcount

    def admin(self, ask):
        if ask == "feedback":
            return json.dumps(self.feedback())
        if ask.startswith("delete ") and ask[7:].isdigit():
            with self.lock, self.db:
                self.db.execute("DELETE FROM feedback WHERE n = ?", (int(ask[7:]),))
            return "ok"
        if ask == "devices":
            with self.lock:
                found = self.db.execute("SELECT n, name, seen FROM devices ORDER BY n").fetchall()
            return json.dumps([{"n": n, "name": name, "seen": seen} for n, name, seen in found])
        if ask.startswith("remove ") and ask[7:].isdigit():
            return "ok" if self.remove_device(int(ask[7:])) else "no"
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
        """Newest change to a row wins. Returns everything after [since], plus the winner of every refused change,
        and in "clashed" what an accepted change wrote over without its phone having seen it."""
        with self.lock, self.db:
            now = int(time.time() * 1000)
            seq = self.db.execute("SELECT COALESCE(MAX(seq), 0) FROM rows").fetchone()[0]
            if since > seq:
                since = 0  # the server was restored from an older copy
            refused = []
            clashed = []
            seen = since  # what this phone had before it sent anything
            for change in changes:
                t, row_id, data = change["t"], str(change["id"]), change.get("d")
                if t not in TABLES or not (data is None or isinstance(data, dict)):
                    raise ValueError("bad row")
                ts = min(int(change["ts"]), now)  # a phone with a fast clock must not win forever
                old = self.db.execute("SELECT ts, seq, d FROM rows WHERE t = ? AND id = ?", (t, row_id)).fetchone()
                if old and old[0] >= ts:
                    refused.append((t, row_id))
                    continue
                seq += 1
                text = None if data is None else json.dumps(data, sort_keys=True)
                if old and seen and old[1] > seen and old[2] != text:
                    clashed.append({"t": t, "id": row_id, "d": None if old[2] is None else json.loads(old[2])})
                self.db.execute("INSERT OR REPLACE INTO rows VALUES (?, ?, ?, ?, ?)", (t, row_id, text, ts, seq))
            self.db.execute("UPDATE devices SET seen = ? WHERE n = ?", (now // 1000, device))
            found = self.db.execute("SELECT t, id, d, ts FROM rows WHERE seq > ? ORDER BY seq", (since,)).fetchall()
            sent = {(r[0], r[1]) for r in found}
            for key in refused:
                if key not in sent:
                    found += self.db.execute("SELECT t, id, d, ts FROM rows WHERE t = ? AND id = ?", key).fetchall()
            rows = [{"t": t, "id": i, "d": None if d is None else json.loads(d), "ts": ts} for t, i, d, ts in found]
            return {"seq": seq, "rows": rows, "clashed": clashed}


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

    def body(self, limit):
        size = int(self.headers.get("Content-Length") or 0)
        if not 0 <= size <= limit:
            return None
        return json.loads(self.rfile.read(size) or b"{}")

    def do_POST(self):
        try:
            token = (self.headers.get("Authorization") or "").removeprefix("Bearer ")
            stranger = self.path in ("/join", "/feedback")
            device = None if stranger else self.herd.device(token)
            if not stranger and device is None:
                return self.reply(401, {"error": "This phone is not joined."})
            body = self.body(STRANGER_BODY if stranger else MAX_BODY)
            if body is None:
                return self.reply(413, {"error": "Too big"})
            if self.path == "/join":
                return self.reply(*self.herd.join(body.get("code", ""), body.get("name", ""), self.address()))
            if self.path == "/feedback":
                return self.reply(*self.herd.add_feedback(body.get("text", ""), body.get("about", ""), self.address()))
            if self.path == "/sync":
                return self.reply(200, self.herd.sync(device, int(body.get("since", 0)), body.get("changes", [])))
            if self.path == "/leave":
                self.herd.leave(token)
                return self.reply(200, {"ok": True})
            self.reply(404, {"error": "Not found"})
        except (ValueError, KeyError, TypeError, AttributeError, OverflowError, RecursionError):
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
    elif command == "feedback":
        for f in herd.feedback():
            # repr: strangers can send this, so no raw control characters on the terminal.
            print(f"{f['n']}\t{time.strftime('%Y-%m-%d %H:%M', time.localtime(f['at']))}\t{f['text']!r}\t{f['about']!r}")
    elif command == "devices":
        for n, name, seen in herd.db.execute("SELECT n, name, seen FROM devices ORDER BY n"):
            print(f"{n}\t{name}\tlast seen {time.strftime('%Y-%m-%d %H:%M', time.localtime(seen))}")
    elif command == "remove" and len(args) == 2:
        gone = herd.remove_device(args[1])
        print("removed" if gone else "no such phone")
    else:
        sys.exit(__doc__)


if __name__ == "__main__":
    main(sys.argv[1:])
