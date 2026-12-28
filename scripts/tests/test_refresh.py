"""Runs the real pipeline against a local fake of the Commons and NASA APIs."""
from __future__ import annotations

import io
import json
import random
import shutil
import sys
import tempfile
import threading
import unittest
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from unittest import mock

from PIL import Image

sys.path.insert(0, str(Path(__file__).resolve().parent.parent))
import refresh_assets as refresh  # noqa: E402
import validate_data  # noqa: E402
from common import ROOT, read_json  # noqa: E402


def picture(seed: int, size=(1500, 2600)) -> bytes:
    rng = random.Random(seed)
    small = Image.new("RGB", (6, 8))
    small.putdata([tuple(rng.randrange(256) for _ in range(3)) for _ in range(48)])
    out = io.BytesIO()
    small.resize(size, Image.Resampling.BICUBIC).save(out, "JPEG", quality=80)
    return out.getvalue()


class FakeServer(BaseHTTPRequestHandler):
    files: dict[str, bytes] = {}
    down: set[str] = set()
    commons_down = False
    busy = 0

    def log_message(self, *args):
        pass

    def reply(self, status, body=b""):
        self.send_response(status)
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        if self.command != "HEAD":
            self.wfile.write(body)

    def do_HEAD(self):
        self.do_GET()

    def do_GET(self):
        base = f"http://127.0.0.1:{self.server.server_port}"
        path = self.path.split("?")[0]
        if path in self.down:
            return self.reply(403)
        if path in self.files:
            return self.reply(200, self.files[path])
        if path == "/commons":
            if self.commons_down:
                return self.reply(403)
            if FakeServer.busy:
                FakeServer.busy -= 1
                return self.reply(200, b'{"error": {"info": "Search is currently too busy."}}')
            return self.reply(200, json.dumps({"query": {"pages": self.commons_pages(base)}}).encode())
        if path == "/nasa/search":
            return self.reply(200, json.dumps({"collection": {"items": [
                {"data": [{"nasa_id": "PIA1", "title": "A nebula", "center": "JPL", "description": "ok"}]},
                {"data": [{"nasa_id": "PIA2", "title": "Not ours", "description": "Copyright Someone"}]},
            ]}}).encode())
        if path == "/nasa/asset/PIA1":
            return self.reply(200, json.dumps({"collection": {"items": [
                {"href": f"{base}/nasa-1~orig.jpg"}, {"href": f"{base}/thumb~small.jpg"}]}}).encode())
        return self.reply(404)

    def commons_pages(self, base):
        def page(name, license_name="CC BY-SA 4.0", width=1500, height=2600, restrictions=""):
            return {"title": f"File:{name}.jpg", "imageinfo": [{
                "mime": "image/jpeg", "width": width, "height": height,
                "url": f"{base}/{name}.jpg", "thumburl": f"{base}/thumb~small.jpg",
                "descriptionurl": f"https://commons.example/{name}",
                "extmetadata": {"LicenseShortName": {"value": license_name},
                                "LicenseUrl": {"value": "http://creativecommons.org/licenses/by-sa/4.0"},
                                "Artist": {"value": f"<a href='x'>Author &amp; {name}</a>"},
                                "Restrictions": {"value": restrictions}}}]}
        return [page("good1"), page("good2"), page("good3"), page("good4"), page("copy-of-good1"),
                page("missing"), page("truncated"), page("lies-about-size"), page("flat"),
                page("small", width=800, height=600), page("nonfree", license_name="Fair use"),
                page("badge", restrictions="trademarked")]


class RefreshTest(unittest.TestCase):
    def setUp(self):
        self.temp = Path(tempfile.mkdtemp())
        self.addCleanup(shutil.rmtree, self.temp)
        self.data = self.temp / "data"
        shutil.copytree(ROOT / "data", self.data)
        for old in (self.data / "themes").glob("auto-*.json"):
            old.unlink()
        (self.data / "wallpapers.json").write_text(
            '{"schemaVersion": 1, "generatedAt": "1970-01-01T00:00:00Z", "items": []}')

        good1 = picture(1)
        flat = io.BytesIO()
        Image.new("RGB", (1500, 2600), "#336699").save(flat, "JPEG")
        FakeServer.files = {
            "/good1.jpg": good1, "/good2.jpg": picture(2), "/good3.jpg": picture(3), "/good4.jpg": picture(4),
            "/copy-of-good1.jpg": good1, "/truncated.jpg": picture(5)[:20000],
            "/lies-about-size.jpg": picture(6, (700, 900)), "/flat.jpg": flat.getvalue(),
            "/nasa-1~orig.jpg": picture(7), "/thumb~small.jpg": picture(8, (300, 400)),
        }
        FakeServer.down, FakeServer.commons_down = set(), False
        server = ThreadingHTTPServer(("127.0.0.1", 0), FakeServer)
        threading.Thread(target=server.serve_forever, daemon=True).start()
        self.addCleanup(server.server_close)
        self.addCleanup(server.shutdown)
        base = f"http://127.0.0.1:{server.server_port}"
        real_fetch = refresh.fetch

        # The feed only accepts https, so tests publish https links and map them back to the fake server.
        def fetch(url, *args, **kwargs):
            return real_fetch(url.replace("https://127.0.0.1", "http://127.0.0.1"), *args, **kwargs)

        def secure(reader):
            def wrapped(*args):
                for c in reader(*args):
                    for key in ("imageUrl", "thumbUrl"):
                        c[key] = c[key].replace("http://", "https://")
                    yield c
            return wrapped

        for name, value in {
            "BUSY_WAIT": 0,
            "COMMONS_API": f"{base}/commons", "NASA_API": f"{base}/nasa", "fetch": fetch,
            "commons_candidates": secure(refresh.commons_candidates),
            "nasa_candidates": secure(refresh.nasa_candidates),
        }.items():
            patcher = mock.patch.object(refresh, name, value)
            patcher.start()
            self.addCleanup(patcher.stop)

    def run_refresh(self, *extra) -> int:
        with mock.patch.object(sys, "argv", ["x", "--data", str(self.data), "--pause", "0", "--renders", str(self.temp / "renders"), "--seed", "1", *extra]):
            return refresh.main()

    def feed(self):
        return read_json(self.data / "wallpapers.json")

    def test_only_good_images_are_published(self):
        self.assertEqual(0, self.run_refresh())
        items = self.feed()["items"]
        self.assertEqual(5, len(items))  # four Commons pictures (one of the twins) and one NASA picture
        pages = {i["sourcePage"].rsplit("/", 1)[-1] for i in items}
        self.assertEqual(1, len(pages & {"good1", "copy-of-good1"}))
        self.assertTrue({"good2", "good3", "good4", "PIA1"} <= pages)
        self.assertTrue(any(i["author"].startswith("Author & good") for i in items))
        self.assertEqual([], validate_data.check(self.data))
        self.assertEqual(4, len(list((self.data / "themes").glob("auto-*.json"))))

    def test_second_run_adds_no_duplicates(self):
        self.run_refresh()
        first = {i["id"] for i in self.feed()["items"]}
        self.assertEqual(0, self.run_refresh())
        self.assertEqual(first, {i["id"] for i in self.feed()["items"]})

    def test_deleted_file_is_dropped_but_outage_is_tolerated(self):
        self.run_refresh()
        del FakeServer.files["/good2.jpg"]
        FakeServer.down = {"/good3.jpg"}
        for expected in (1, 2):
            self.assertEqual(0, self.run_refresh())
            by_page = {i["sourcePage"].rsplit("/", 1)[-1]: i for i in self.feed()["items"]}
            self.assertNotIn("good2", by_page)
            self.assertEqual(expected, by_page["good3"]["failedChecks"])

    def test_failed_run_leaves_the_last_feed_alone(self):
        before = (self.data / "wallpapers.json").read_bytes()
        FakeServer.commons_down = True
        self.assertEqual(1, self.run_refresh())  # NASA alone gives one picture, below the minimum
        self.assertEqual(before, (self.data / "wallpapers.json").read_bytes())

    def test_busy_search_is_tried_again(self):
        FakeServer.busy = 2
        self.assertEqual(0, self.run_refresh())
        self.assertEqual(5, len(self.feed()["items"]))

    def test_own_renders_are_listed_once_and_never_dropped(self):
        (self.temp / "renders").mkdir()
        (self.temp / "renders" / "glass-wave.jpg").write_bytes(picture(40))
        for _ in range(2):
            self.assertEqual(0, self.run_refresh())
            own = [i for i in self.feed()["items"] if i["source"] == "omega"]
            self.assertEqual(["Glass wave"], [i["title"] for i in own])
        self.assertEqual([], validate_data.check(self.data))

    def test_dry_run_writes_nothing(self):
        before = (self.data / "wallpapers.json").read_bytes()
        self.assertEqual(0, self.run_refresh("--dry-run"))
        self.assertEqual(before, (self.data / "wallpapers.json").read_bytes())

    def test_due_after_48_hours(self):
        self.assertTrue(refresh.is_due(self.feed(), 47))
        self.run_refresh()
        self.assertFalse(refresh.is_due(self.feed(), 47))

    def test_commons_uses_only_standard_widths(self):
        limits = {"maxAspect": 1.9, "minWidth": 1440, "minHeight": 2560, "bestHeight": 3000, "maxBytes": 100, "maxMegapixels": 110}
        info = {"width": 6000, "height": 4000, "url": "https://x/a.jpg", "thumburl": "https://x/500px-a.jpg", "size": 999}
        self.assertEqual("https://x/3840px-a.jpg", refresh.commons_rendition(info, limits))
        info.update(width=3900, height=6500)
        self.assertEqual("https://x/1920px-a.jpg", refresh.commons_rendition(info, limits))
        info.update(width=6000, height=4000, size=50)
        self.assertEqual("https://x/a.jpg", refresh.commons_rendition(info, limits))


if __name__ == "__main__":
    unittest.main()
