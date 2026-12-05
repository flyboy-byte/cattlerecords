import socket
import tempfile
import unittest

import cowsync


def row(i, ts, tag="1", t="animals"):
    return {"t": t, "id": i, "ts": ts, "d": None if tag is None else {"id": i, "tag": tag}}


class CowSync(unittest.TestCase):
    def setUp(self):
        self.folder = tempfile.TemporaryDirectory()
        self.addCleanup(self.folder.cleanup)
        self.herd = cowsync.Herd(self.folder.name)

    def test_ten_phones_and_no_more(self):
        for _ in range(10):
            self.assertEqual(200, self.herd.join(self.herd.code(), "p", "a")[0])
        self.assertEqual(409, self.herd.join(self.herd.code(), "p", "a")[0])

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
        self.assertEqual("", ask("devices"))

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
