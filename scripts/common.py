"""Helpers shared by the refresh and validation scripts."""
from __future__ import annotations

import hashlib
import json
import os
from datetime import datetime, timezone
from pathlib import Path

from jsonschema import Draft202012Validator

ROOT = Path(__file__).resolve().parent.parent
TIME_FORMAT = "%Y-%m-%dT%H:%M:%SZ"


def now() -> datetime:
    return datetime.now(timezone.utc).replace(microsecond=0)


def stamp(value: datetime) -> str:
    return value.strftime(TIME_FORMAT)


def parse_stamp(value: str) -> datetime:
    return datetime.strptime(value, TIME_FORMAT).replace(tzinfo=timezone.utc)


def read_json(path: Path):
    return json.loads(path.read_text(encoding="utf-8"))


def write_json(path: Path, value) -> None:
    """Write through a temporary file, so a crash never leaves half a manifest."""
    path.parent.mkdir(parents=True, exist_ok=True)
    temp = path.with_suffix(path.suffix + ".tmp")
    temp.write_text(json.dumps(value, ensure_ascii=False, indent=2) + "\n", encoding="utf-8", newline="\n")
    os.replace(temp, path)


def schema_errors(value, schema_path: Path) -> list[str]:
    validator = Draft202012Validator(read_json(schema_path))
    return [
        f"{'/'.join(str(p) for p in error.absolute_path) or '(root)'}: {error.message}"
        for error in validator.iter_errors(value)
    ]


def file_sha256(path: Path) -> str:
    return hashlib.sha256(path.read_bytes()).hexdigest()


# --- color -----------------------------------------------------------------

def rgb(value: str) -> tuple[int, int, int]:
    digits = value.lstrip("#")[-6:]
    return tuple(int(digits[i:i + 2], 16) for i in (0, 2, 4))


def to_hex(color) -> str:
    return "#%02X%02X%02X" % tuple(max(0, min(255, round(c))) for c in color)


def luminance(value: str) -> float:
    channels = []
    for c in rgb(value):
        c /= 255
        channels.append(c / 12.92 if c <= 0.03928 else ((c + 0.055) / 1.055) ** 2.4)
    return 0.2126 * channels[0] + 0.7152 * channels[1] + 0.0722 * channels[2]


def contrast(a: str, b: str) -> float:
    high, low = sorted((luminance(a), luminance(b)), reverse=True)
    return (high + 0.05) / (low + 0.05)


def mix(a: str, b: str, amount: float) -> str:
    return to_hex(x + (y - x) * amount for x, y in zip(rgb(a), rgb(b)))


def readable(color: str, background: str, minimum: float = 4.5) -> str:
    """Move a color toward black or white until it is readable on the background."""
    target = "#000000" if luminance(background) > 0.18 else "#FFFFFF"
    for step in range(21):
        candidate = mix(color, target, step / 20)
        if contrast(candidate, background) >= minimum:
            return candidate
    return target


def palette_contrast_errors(theme: dict) -> list[str]:
    errors = []
    pairs = [
        ("onSurface", "surface", 7.0),
        ("onSurface", "background", 7.0),
        ("onSurfaceMuted", "surface", 4.5),
        ("primary", "surface", 4.5),
        ("accent", "surface", 4.5),
        ("onPrimary", "primary", 4.5),
    ]
    for mode, palette in theme["colors"].items():
        for front, back, minimum in pairs:
            ratio = contrast(palette[front], palette[back])
            if ratio < minimum:
                errors.append(f"{mode}: {front} on {back} is {ratio:.2f}:1, needs {minimum}:1")
    return errors
