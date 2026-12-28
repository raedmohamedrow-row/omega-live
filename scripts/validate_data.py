#!/usr/bin/env python3
"""Offline check of everything under data/. Runs before every commit of the feed and on every pull request."""
from __future__ import annotations

import argparse
import sys
from pathlib import Path

from common import ROOT, file_sha256, palette_contrast_errors, read_json, schema_errors


def check(data: Path) -> list[str]:
    schemas = ROOT / "data" / "schema"
    problems: list[str] = []

    feed = read_json(data / "wallpapers.json")
    problems += [f"wallpapers.json: {e}" for e in schema_errors(feed, schemas / "wallpapers.schema.json")]
    for key in ("id", "imageUrl", "sha256"):
        values = [i.get(key) for i in feed.get("items", [])]
        if len(values) != len(set(values)):
            problems.append(f"wallpapers.json: repeated {key}")

    files = {p.name: p for p in (data / "themes").glob("*.json") if p.name != "index.json"}
    for name, path in sorted(files.items()):
        theme = read_json(path)
        errors = schema_errors(theme, schemas / "theme.schema.json")
        if not errors:
            errors = palette_contrast_errors(theme)
            hours = [k["hour"] for k in theme["wallpaper"]["keyframes"]]
            if hours != sorted(set(hours)):
                errors.append("keyframe hours must go up and not repeat")
            if theme["id"] != path.stem:
                errors.append(f"id '{theme['id']}' must match the file name")
        problems += [f"themes/{name}: {e}" for e in errors]

    index = read_json(data / "themes" / "index.json")
    listed = {entry["file"]: entry["sha256"] for entry in index["themes"]}
    if set(listed) != set(files):
        problems.append("themes/index.json is out of date: run refresh_assets.py --index-only")
    problems += [f"themes/index.json: wrong sha256 for {name}"
                 for name, digest in listed.items() if name in files and file_sha256(files[name]) != digest]
    return problems


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--data", type=Path, default=ROOT / "data")
    found = check(parser.parse_args().data)
    for problem in found:
        print(f"::error::{problem}")
    print("data is valid" if not found else f"{len(found)} problem(s)")
    sys.exit(1 if found else 0)
