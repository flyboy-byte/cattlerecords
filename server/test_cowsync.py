import contextlib
import http.client
import io
import json
import socket
import tempfile
import threading
import unittest

import cowsync


def row(i, ts, tag="1", t="animals"):
    return {"t": t, "id": i, "ts": ts, "d": None if tag is None else {"id": i, "tag": tag}}


class CowSync(unittest.TestCase):
    def setUp(self):
        self.folder = tempfile.TemporaryDirectory()
        self.addCleanup(self.folder.cleanup)
        self.herd = cowsync.Herd(self.folder.name)

    def test_writing_over_something_unseen_is_reported(self):
        self.herd.join(self.herd.code(), "p", "a")
        first = self.herd.sync(1, 0, [row("c", 10, "1")])
        self.herd.sync(2, first["seq"], [row("c", 20, "2")])
        # Phone 1 hasn't seen "2" and writes over it with something newer.
        told = self.herd.sync(1, first["seq"], [row("c", 30, "3")])
        self.assertEqual(["2"], [c["d"]["tag"] for c in told["clashed"]])
        # Having seen it, changing it again is just a change.
        self.assertEqual([], self.herd.sync(1, told["seq"], [row("c", 40, "4")])["clashed"])
        # A phone asking for everything from the start is not told about all of it.
        self.assertEqual([], self.herd.sync(2, 0, [row("c", 50, "5")])["clashed"])

    def test_ten_phones_and_no_more(self):
        for _ in range(10):
            self.assertEqual(200, self.herd.join(self.herd.code(), "p", "a")[0])
        self.assertEqual(409, self.herd.join(self.herd.code(), "p", "a")[0])

    def test_feedback_needs_no_code_but_is_capped(self):
        self.assertEqual(400, self.herd.add_feedback("  ", "", "a")[0])
        for _ in range(5):
            self.assertEqual(200, self.herd.add_feedback("x" * 5000, "phone", "a")[0])
        self.assertEqual(429, self.herd.add_feedback("more", "", "a")[0])
        self.assertEqual(2000, len(self.herd.feedback()[0]["text"]))
        self.herd.admin("delete " + str(self.herd.feedback()[0]["n"]))
        self.assertEqual(4, len(json.loads(self.herd.admin("feedback"))))

    def test_strangers_are_barely_listened_to(self):
        cowsync.Handler.herd = self.herd
        server = cowsync.ThreadingHTTPServer(("127.0.0.1", 0), cowsync.Handler)
        self.addCleanup(server.server_close)
        self.addCleanup(server.shutdown)
        threading.Thread(target=server.serve_forever, daemon=True).start()

        def post(path, body):
            connection = http.client.HTTPConnection("127.0.0.1", server.server_address[1], timeout=5)
            self.addCleanup(connection.close)
            connection.request("POST", path, body)
            return connection.getresponse().status

        with contextlib.redirect_stdout(io.StringIO()):
            self.assertEqual(401, post("/sync", "{}"))
            self.assertEqual(413, post("/feedback", "x" * 30_000))
            self.assertEqual(400, post("/join", "[" * 15_000))

    def test_admin_socket(self):
        path = self.folder.name + "/admin.sock"
        server = cowsync.serve_admin(self.herd, path)
        self.addCleanup(server.server_close)
        self.addCleanup(server.shutdown)

        def ask(what):
            with socket.socket(socket.AF_UNIX) as s:
                s.connect(path)
                s.sendall(what.encode() + b"\n")
                return s.makefile().read()

        self.assertEqual(self.herd.code() + " 0", ask("code"))
        old = self.herd.code()
        self.assertNotEqual(old, ask("newcode").split()[0])
        self.assertEqual("", ask("anything"))
        self.herd.join(self.herd.code(), "lost phone", "a")
        n = json.loads(ask("devices"))[0]["n"]
        self.assertEqual("ok", ask(f"remove {n}"))
        self.assertEqual("[]", ask("devices"))

    def test_wrong_codes_are_limited(self):
        self.assertEqual(10, len(self.herd.code()))
        for _ in range(5):
            self.assertEqual(403, self.herd.join("nope", "p", "a")[0])
        self.assertEqual(429, self.herd.join(self.herd.code(), "p", "a")[0])
        self.assertEqual(200, self.herd.join(self.herd.code(), "p", "b")[0])

    def test_newest_wins_and_loser_is_told(self):
        self.herd.sync(1, 0, [row("x", 200, "new")])
        out = self.herd.sync(2, 1, [row("x", 100, "old")])
        self.assertEqual(["new"], [r["d"]["tag"] for r in out["rows"]])

    def test_delete_travels(self):
        first = self.herd.sync(1, 0, [row("x", 100)])
        self.herd.sync(1, first["seq"], [row("x", 200, None)])
        self.assertIsNone(self.herd.sync(2, first["seq"], [])["rows"][0]["d"])

    def test_fast_clock_is_clamped(self):
        out = self.herd.sync(1, 0, [row("x", 10**18)])
        self.assertLess(out["rows"][0]["ts"], 10**14)


if __name__ == "__main__":
    unittest.main()
