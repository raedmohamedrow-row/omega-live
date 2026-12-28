#!/usr/bin/env python3
"""Refresh data/wallpapers.json and data/themes/.

1. Re-check every published wallpaper and drop the dead ones.
2. Search Wikimedia Commons and NASA. Neither needs an API key.
3. Download each candidate, decode it fully, and reject it if it is small, broken, flat or a duplicate.
4. Build a few themes from the newest wallpapers and re-index the themes.

Nothing is written until the whole result passes validation, so a bad run leaves the last good feed live.
"""
from __future__ import annotations

import argparse
import copy
import hashlib
import html
import io
import json
import logging
import os
import random
import re
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from datetime import timedelta
from pathlib import Path

from PIL import Image, ImageOps, ImageStat

from common import (ROOT, file_sha256, mix, now, palette_contrast_errors, parse_stamp, read_json,
                    readable, rgb, schema_errors, stamp, write_json, contrast, luminance)

log = logging.getLogger("refresh")

COMMONS_API = os.environ.get("COMMONS_API", "https://commons.wikimedia.org/w/api.php")
NASA_API = os.environ.get("NASA_API", "https://images-api.nasa.gov")
REPOSITORY = os.environ.get("GITHUB_REPOSITORY", "local/omega-live")
USER_AGENT = f"OmegaLiveFeed/1.0 (https://github.com/{REPOSITORY})"

# Wikimedia rejects hotlinked thumbnails at any other width.
# https://www.mediawiki.org/wiki/Common_thumbnail_sizes
COMMONS_WIDTHS = (1920, 3840)
COMMONS_THUMB = 500
BUSY_WAIT = 1  # tests set this to 0
ALLOWED_LICENSE = re.compile(r"^(cc0|public domain|pd\b|cc by(-sa)? \d)", re.I)
NASA_LICENSE = {
    "name": "NASA media guidelines",
    "url": "https://www.nasa.gov/nasa-brand-center/images-and-media/",
}


class Rejected(Exception):
    """The candidate is not good enough. The run goes on."""


class Gone(Exception):
    """The server says that the file no longer exists."""


# --- network ----------------------------------------------------------------

def fetch(url: str, max_bytes: int, attempts: int = 3, method: str = "GET") -> bytes:
    delay = 2.0
    for attempt in range(1, attempts + 1):
        try:
            request = urllib.request.Request(url, method=method, headers={"User-Agent": USER_AGENT})
            with urllib.request.urlopen(request, timeout=45) as response:
                if method == "HEAD":
                    return b""
                body = response.read(max_bytes + 1)
                if len(body) > max_bytes:
                    raise Rejected(f"larger than {max_bytes} bytes")
                return body
        except urllib.error.HTTPError as error:
            if error.code in (404, 410):
                raise Gone(f"HTTP {error.code}") from error
            if error.code not in (408, 429, 500, 502, 503, 504) or attempt == attempts:
                raise
            retry_after = error.headers.get("Retry-After", "")
            wait = min(float(retry_after), 60) if retry_after.isdigit() else delay
        except (urllib.error.URLError, TimeoutError, ConnectionError):
            if attempt == attempts:
                raise
            wait = delay
        log.info("  retry %d in %.0fs: %s", attempt, wait, url)
        time.sleep(wait)
        delay *= 2
    raise RuntimeError("unreachable")


def fetch_json(url: str, params: dict | None = None):
    if params:
        url = f"{url}?{urllib.parse.urlencode(params)}"
    return json.loads(fetch(url, 10_000_000))


# --- sources ----------------------------------------------------------------

def plain(value: str, limit: int = 160) -> str:
    text = html.unescape(re.sub(r"<[^>]+>", " ", value or ""))
    return re.sub(r"\s+", " ", text).strip()[:limit].strip()


def commons_rendition(info: dict, limits: dict) -> str:
    """The smallest version that is still sharp on a large phone, or else the best one available."""
    width, height = info["width"], info["height"]
    if width / height > limits["maxAspect"]:
        raise Rejected("too wide for a phone")
    if width < limits["minWidth"] or height < limits["minHeight"]:
        raise Rejected(f"source is only {width}x{height}")
    thumb = info.get("thumburl", "")
    resized = []
    if re.search(r"/\d+px-", thumb):
        resized = [(step, re.sub(r"/\d+px-", f"/{step}px-", thumb)) for step in COMMONS_WIDTHS if step < width]
    # First choice: tall enough for a sharp picture on a 1440 x 3120 screen.
    for step, url in resized:
        if step >= limits["minWidth"] and height * step / width >= limits["bestHeight"]:
            return url
    if info.get("size", 0) <= limits["maxBytes"] and width * height <= limits["maxMegapixels"] * 1_000_000:
        return info["url"]
    for step, url in reversed(resized):
        if step >= limits["minWidth"] and height * step / width >= limits["minHeight"]:
            return url
    raise Rejected("no usable size")


def commons_request(params: dict) -> dict:
    """The API is shared by everyone and sometimes answers that it is too busy."""
    for wait in (10, 30, None):
        data = fetch_json(COMMONS_API, params)
        if "error" not in data:
            return data
        if wait is None or "busy" not in data["error"].get("info", ""):
            raise RuntimeError(f"Commons API: {data['error'].get('info')}")
        log.info("  Commons is busy, waiting %ds", wait)
        time.sleep(wait * BUSY_WAIT)


def commons_candidates(config: dict, limits: dict, rng: random.Random):
    """Reads albums that the Commons community has already judged. One failed album does not stop the others."""
    failures = 0
    scale = max(1.0, limits["newPerRun"] / 40)  # a large run looks into more albums
    for name, category in config["wanted"].items():
        albums = category["albums"]
        for album in rng.sample(albums, min(round(config["albumsPerCategory"] * scale), len(albums))):
            try:
                yield from commons_album(name, album, config, limits, rng)
            except Exception as error:
                failures += 1
                log.warning("commons '%s' failed: %s", album, error)
                if failures >= 4:
                    raise


def commons_album(category: str, album: str, config: dict, limits: dict, rng: random.Random):
    # Start at a different letter each time. Past the end, start from the top.
    for letter in (rng.choice("ABCDEFGHIKLMNPRSTVW"), ""):
        data = commons_request({
            "action": "query", "format": "json", "formatversion": 2,
            "generator": "categorymembers", "gcmtitle": f"Category:{album}", "gcmtype": "file",
            "gcmlimit": config["resultsPerAlbum"], "gcmsort": "sortkey", "gcmstartsortkeyprefix": letter,
            "prop": "imageinfo", "iiprop": "url|size|mime|extmetadata", "iiurlwidth": COMMONS_THUMB,
        })
        pages = data.get("query", {}).get("pages", [])
        log.info("commons '%s': %d files", album, len(pages))
        for page in pages:
            info = (page.get("imageinfo") or [{}])[0]
            meta = {k: v.get("value", "") for k, v in (info.get("extmetadata") or {}).items()}
            license_name = plain(meta.get("LicenseShortName", ""))
            try:
                if info.get("mime") != "image/jpeg":
                    raise Rejected("not a JPEG")
                if not ALLOWED_LICENSE.match(license_name):
                    raise Rejected(f"license '{license_name}'")
                if plain(meta.get("Restrictions", "")):
                    raise Rejected("has usage restrictions")
                author = plain(meta.get("Artist", ""))
                if not author:
                    raise Rejected("no author to credit")
                license_url = meta.get("LicenseUrl", "").replace("http://", "https://")
                yield {
                    "source": "commons",
                    "upright": info["height"] > info["width"],
                    "category": category,
                    "title": plain(re.sub(r"\.\w+$", "", page["title"].removeprefix("File:"))),
                    "author": author,
                    "license": {"name": license_name,
                                "url": license_url or info["descriptionurl"]},
                    "sourcePage": info["descriptionurl"],
                    "imageUrl": commons_rendition(info, limits),
                    "thumbUrl": info["thumburl"],
                }
            except (Rejected, KeyError) as reason:
                log.info("  skip %s: %s", page.get("title"), reason)
        if pages:
            return


def nasa_candidates(config: dict, limits: dict, rng: random.Random):
    for query in rng.sample(config["queries"], min(config["queriesPerRun"], len(config["queries"]))):
        data = fetch_json(f"{NASA_API}/search", {"q": query, "media_type": "image", "page_size": 60})
        items = data.get("collection", {}).get("items", [])
        log.info("nasa '%s': %d results", query, len(items))
        rng.shuffle(items)
        for item in items[:config["resultsPerQuery"]]:
            meta = (item.get("data") or [{}])[0]
            nasa_id = meta.get("nasa_id", "")
            text = f"{meta.get('description', '')} {meta.get('secondary_creator', '')}"
            if not nasa_id or re.search(r"copyright|©|\(c\)", text, re.I):
                log.info("  skip %s: third-party copyright notice", nasa_id or "item without id")
                continue
            try:
                assets = fetch_json(f"{NASA_API}/asset/{urllib.parse.quote(nasa_id, safe='')}")
            except (OSError, Gone, ValueError) as reason:
                log.info("  skip %s: %s", nasa_id, reason)
                continue
            links = [urllib.parse.quote(a["href"].replace("http://", "https://", 1), safe=":/%~")
                     for a in assets.get("collection", {}).get("items", [])]

            def pick(*suffixes):
                return next((u for s in suffixes for u in links if u.lower().endswith(s)), None)

            image, thumb = pick("~orig.jpg", "~large.jpg"), pick("~small.jpg", "~thumb.jpg", "~medium.jpg")
            if image and thumb:
                yield {
                    "source": "nasa",
                    "category": "space",
                    "title": plain(meta.get("title", nasa_id)) or nasa_id,
                    "author": plain(meta.get("secondary_creator") or meta.get("photographer")
                                    or f"NASA {meta.get('center', '')}"),
                    "license": NASA_LICENSE,
                    "sourcePage": f"https://images.nasa.gov/details/{urllib.parse.quote(nasa_id, safe='')}",
                    "imageUrl": image,
                    "thumbUrl": thumb,
                }


# --- image checks -----------------------------------------------------------

def difference_hash(image: Image.Image) -> str:
    small = image.convert("L").resize((9, 8), Image.Resampling.LANCZOS)
    pixels = small.tobytes()
    bits = 0
    for y in range(8):
        for x in range(8):
            bits = bits << 1 | (pixels[y * 9 + x] > pixels[y * 9 + x + 1])
    return f"{bits:016x}"


def hash_distance(a: str, b: str) -> int:
    return (int(a, 16) ^ int(b, 16)).bit_count()


def dominant_colors(image: Image.Image, count: int = 5) -> list[str]:
    small = image.convert("RGB").resize((96, 96), Image.Resampling.LANCZOS)
    reduced = small.quantize(colors=count, method=Image.Quantize.MEDIANCUT)
    table = reduced.getpalette()
    ranked = sorted(reduced.getcolors(), reverse=True)
    result = ["#%02X%02X%02X" % tuple(table[i * 3:i * 3 + 3]) for _, i in ranked]
    return list(dict.fromkeys(result))


def inspect_image(body: bytes, limits: dict) -> dict:
    """Decode the whole file. A truncated or fake image fails here."""
    Image.MAX_IMAGE_PIXELS = limits["maxMegapixels"] * 1_000_000
    try:
        image = Image.open(io.BytesIO(body))
        if image.format not in ("JPEG", "MPO"):  # MPO is a JPEG with a second picture attached
            raise Rejected(f"format is {image.format}")
        if image.width * image.height > Image.MAX_IMAGE_PIXELS:
            raise Rejected(f"{image.width}x{image.height} is too large to decode on a phone")
        image = ImageOps.exif_transpose(image)
        image.load()
    except Rejected:
        raise
    except Exception as error:  # Pillow raises many types for damaged files
        raise Rejected(f"cannot decode: {error}") from error
    if image.width < limits["minWidth"] or image.height < limits["minHeight"]:
        raise Rejected(f"only {image.width}x{image.height}")
    gray = image.convert("L").resize((128, 128))
    if ImageStat.Stat(gray).stddev[0] < 6:
        raise Rejected("almost a single flat color")
    return {
        "width": image.width,
        "height": image.height,
        "bytes": len(body),
        "sha256": hashlib.sha256(body).hexdigest(),
        "dhash": difference_hash(image),
        "palette": dominant_colors(image),
        "tone": "dark" if ImageStat.Stat(gray).mean[0] < 110 else "light",
    }


# --- pipeline ---------------------------------------------------------------

def own_renders(folder: Path, time_text: str, before: list[dict], limits: dict) -> list[dict]:
    """The project's own 3D pictures, kept in renders/ and served from this repository."""
    known = {i["sha256"]: i for i in before if i["source"] == "omega"}
    raw = f"https://raw.githubusercontent.com/{REPOSITORY}/main/renders"
    items = []
    for path in sorted(folder.glob("*.jpg")):
        facts = inspect_image(path.read_bytes(), limits)
        items.append({
            "id": f"omega-{facts['sha256'][:12]}", "source": "omega", "category": "3d",
            "title": path.stem.replace("-", " ").capitalize(), "author": "OMEGA",
            "license": {"name": "CC0", "url": "https://creativecommons.org/publicdomain/zero/1.0/"},
            "sourcePage": f"https://github.com/{REPOSITORY}/blob/main/renders/{path.name}",
            "imageUrl": f"{raw}/{path.name}", "thumbUrl": f"{raw}/thumbs/{path.name}", **facts,
            "addedAt": known.get(facts["sha256"], {}).get("addedAt", time_text), "checkedAt": time_text, "failedChecks": 0,
        })
    return items


def recheck(items: list[dict], limits: dict, time_text: str, pause: float) -> list[dict]:
    kept = []
    for item in items:
        item = dict(item)
        try:
            fetch(item["imageUrl"], 1, attempts=2, method="HEAD")
            item.update(checkedAt=time_text, failedChecks=0)
        except Gone as reason:
            log.warning("drop %s: %s", item["id"], reason)
            continue
        except OSError as reason:
            # May be a passing outage, so only repeated failures remove an item.
            item["failedChecks"] += 1
            log.warning("check %d failed for %s: %s", item["failedChecks"], item["id"], reason)
            if item["failedChecks"] >= limits["dropAfterFailedChecks"]:
                continue
        kept.append(item)
        time.sleep(pause)
    return kept


def collect(config: dict, existing: list[dict], time_text: str, rng: random.Random, pause: float):
    limits = config["limits"]
    failures = []
    pools: dict[str, list[dict]] = {}
    for name, reader in (("commons", commons_candidates), ("nasa", nasa_candidates)):
        if not config[name]["enabled"]:
            continue
        try:
            for candidate in reader({**config[name], "wanted": config["categories"]}, limits, rng):
                pools.setdefault(candidate["category"], []).append(candidate)
        except Exception as error:  # one source being down must not stop the other
            log.error("source %s failed: %s", name, error)
            failures.append(name)
    for pool in pools.values():
        rng.shuffle(pool)
        # Taken from the end: upright pictures first, because they fill a phone without losing their sides.
        pool.sort(key=lambda candidate: candidate.pop("upright", False))

    known_urls = {i["imageUrl"] for i in existing}
    known_pages = {i["sourcePage"] for i in existing}
    hashes = [i["dhash"] for i in existing]
    added = []
    weights = {name: config["categories"].get(name, {}).get("weight", 2) for name in pools}
    # Each category gets its share of the run, by weight.
    turns = [name for name in pools for _ in range(weights[name])]
    while any(pools.values()) and len(added) < limits["newPerRun"]:
        rng.shuffle(turns)
        for pool in (pools[name] for name in turns):
            if not pool or len(added) >= limits["newPerRun"]:
                continue
            candidate = pool.pop()
            if candidate["imageUrl"] in known_urls or candidate["sourcePage"] in known_pages:
                continue
            try:
                facts = inspect_image(fetch(candidate["imageUrl"], limits["maxBytes"]), limits)
                if any(hash_distance(facts["dhash"], h) <= limits["duplicateDistance"] for h in hashes):
                    raise Rejected("looks like one we already have")
                fetch(candidate["thumbUrl"], 5_000_000)
            except (Rejected, Gone, OSError) as reason:
                log.info("reject %s: %s", candidate["title"], reason)
                continue
            finally:
                time.sleep(pause)
            item = {
                "id": f"{candidate['source']}-{facts['sha256'][:12]}",
                **candidate, **facts,
                "addedAt": time_text, "checkedAt": time_text, "failedChecks": 0,
            }
            added.append(item)
            known_urls.add(item["imageUrl"])
            known_pages.add(item["sourcePage"])
            hashes.append(item["dhash"])
            log.info("accept %s (%dx%d)", item["title"], item["width"], item["height"])
    return added, failures


def saturation(color: str) -> float:
    channels = rgb(color)
    return (max(channels) - min(channels)) / 255


def theme_from_wallpaper(item: dict, base: dict) -> dict:
    """The base theme's layout with the wallpaper's own colors, kept readable."""
    theme = copy.deepcopy(base)
    seed = max(item["palette"], key=saturation)
    second = max((c for c in item["palette"] if c != seed), key=saturation, default=seed)
    short = item["title"] if len(item["title"]) <= 40 else item["title"][:39].rstrip() + "…"
    theme.update(id=f"auto-{item['id']}", name=short, version=1, generated=True,
                 author=f"From a photo by {item['author']}"[:120])
    for mode, palette in theme["colors"].items():
        ground = "#FFFFFF" if mode == "light" else "#101014"
        palette["surface"] = mix(ground, seed, 0.02 if mode == "light" else 0.08)
        palette["background"] = mix("#F2F2F7" if mode == "light" else "#000000", seed, 0.05)
        palette["primary"] = readable(seed, palette["surface"])
        palette["accent"] = readable(second, palette["surface"])
        palette["onPrimary"] = max(("#FFFFFF", "#000000"), key=lambda c: contrast(c, palette["primary"]))
        palette["onSurfaceMuted"] = readable(palette["onSurfaceMuted"], palette["surface"])
        palette["outline"] = mix(palette["surface"], palette["onSurface"], 0.16)
    for frame in theme["wallpaper"]["keyframes"]:
        for key in ("skyTop", "skyMid", "skyBottom"):
            # Tint at the frame's own brightness: night stays night.
            tint = mix("#000000", seed, min(1.0, luminance(frame[key]) * 2 + 0.15))
            frame[key] = mix(frame[key], tint, 0.35)
    return theme


def build_themes(items: list[dict], limits: dict, data: Path) -> dict[str, dict]:
    base = read_json(data / "themes" / "ios-inspired.json")
    newest = sorted((i for i in items if i["source"] != "omega"), key=lambda i: (i["addedAt"], i["id"]), reverse=True)[:limits["generatedThemes"]]
    return {f"auto-{i['id']}.json": theme_from_wallpaper(i, base) for i in newest}


def write_index(data: Path, time_text: str) -> int:
    entries = []
    for path in sorted((data / "themes").glob("*.json")):
        if path.name == "index.json":
            continue
        theme = read_json(path)
        entries.append({"id": theme["id"], "name": theme["name"], "version": theme["version"],
                        "file": path.name, "sha256": file_sha256(path)})
    write_json(data / "themes" / "index.json",
               {"schemaVersion": 1, "generatedAt": time_text, "themes": entries})
    return len(entries)


def summary(lines: list[str]) -> None:
    text = "\n".join(lines)
    print(text)
    target = os.environ.get("GITHUB_STEP_SUMMARY")
    if target:
        with open(target, "a", encoding="utf-8") as handle:
            handle.write(text + "\n")


def is_due(feed: dict, hours: float) -> bool:
    return now() - parse_stamp(feed["generatedAt"]) >= timedelta(hours=hours)


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--data", type=Path, default=ROOT / "data")
    parser.add_argument("--check-due", type=float, metavar="HOURS",
                        help="only print due=true/false: is the feed at least this old?")
    parser.add_argument("--index-only", action="store_true", help="only rebuild themes/index.json")
    parser.add_argument("--renders", type=Path, default=ROOT / "renders", help="folder of the project's own pictures")
    parser.add_argument("--max-new", type=int, help="add up to this many photos instead of the usual number")
    parser.add_argument("--dry-run", action="store_true", help="do everything except write files")
    parser.add_argument("--pause", type=float, default=1.0, help="seconds between image requests")
    parser.add_argument("--seed", type=int, help="fixed random seed, for tests")
    args = parser.parse_args()
    logging.basicConfig(level=logging.INFO, format="%(message)s", stream=sys.stderr)

    feed_path = args.data / "wallpapers.json"
    feed = read_json(feed_path)
    time_text = stamp(now())
    if args.check_due is not None:
        print(f"due={'true' if is_due(feed, args.check_due) else 'false'}")
        return 0
    if args.index_only:
        print(f"indexed {write_index(args.data, time_text)} themes")
        return 0

    config = read_json(args.data / "sources.json")
    limits = config["limits"]
    before = feed["items"]
    if args.max_new:
        limits["newPerRun"] = args.max_new
    renders = own_renders(args.renders, time_text, before, limits)
    kept = recheck([i for i in before if i["source"] != "omega"], limits, time_text, args.pause / 4)
    added, failures = collect(config, kept, time_text, random.Random(args.seed), args.pause)
    items = sorted(kept + added, key=lambda i: (i["addedAt"], i["id"]), reverse=True)[:limits["maxItems"]] + renders

    report = ["## Wallpaper refresh", "",
              "| | Count |", "|---|---|",
              f"| Before | {len(before)} |",
              f"| Dropped as dead | {sum(i["source"] != "omega" for i in before) - len(kept)} |",
              f"| Added | {len(added)} |",
              f"| Now | {len(items)} |"]
    counts = {}
    for item in items:
        counts[item["category"]] = counts.get(item["category"], 0) + 1
    report += [f"| {name} | {count} |" for name, count in sorted(counts.items())]
    if failures:
        report += ["", f"Source not reachable this time: {', '.join(failures)}"]

    if len(items) < limits["minItemsToPublish"]:
        summary(report + ["", f"**Not published:** fewer than {limits['minItemsToPublish']} good wallpapers."])
        return 1

    result = {"schemaVersion": 1, "generatedAt": time_text, "items": items}
    themes = build_themes(items, limits, args.data)
    problems = schema_errors(result, ROOT / "data" / "schema" / "wallpapers.schema.json")
    for name, theme in themes.items():
        found = schema_errors(theme, ROOT / "data" / "schema" / "theme.schema.json")
        problems += [f"{name}: {e}" for e in found or palette_contrast_errors(theme)]
    if problems:
        summary(report + ["", "**Not published:** validation failed.", ""] + [f"- {p}" for p in problems[:30]])
        return 1

    if not args.dry_run:
        for old in (args.data / "themes").glob("auto-*.json"):
            if old.name not in themes:
                old.unlink()
        for name, theme in themes.items():
            write_json(args.data / "themes" / name, theme)
        write_index(args.data, time_text)
        write_json(feed_path, result)
    summary(report + ["", f"Themes made from the newest wallpapers: {len(themes)}"])
    return 0


if __name__ == "__main__":
    sys.exit(main())
