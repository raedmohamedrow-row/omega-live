#!/usr/bin/env python3
"""Draws the project's own 3D wallpapers with render.c, a small ray marcher. Usage: render.py OUT_FOLDER [SCENE]"""
import os
import subprocess
import sys
import tempfile
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

from PIL import Image

HERE = Path(__file__).resolve().parent
WIDTH, HEIGHT = 1440, 3120

# Four object colors and one background color.
PALETTES = {
    "sunset": "FF6B4A FFB45E E0457B 7A3FF2 2A1A4A", "ocean": "0FB5BA 1479C9 7BE0D6 0B3C8C 0E3550",
    "gold": "F5B800 FFE08A B8860B F7F1DE 3A2E10", "mint": "7DE2B8 2FA98C F3F0D8 0E6B5C 1C4A44",
    "candy": "FF8FB8 FFD1A8 9AD0FF C3A6FF 6A5A8C", "mono": "E8E8EC 9A9AA6 F7F7FA 4A4A55 2B2B33",
    "lava": "FF3D1F FF9A2E 2B1A1A FFD36B 2A0E12", "forest": "4E9F3D D8E9A8 1E5128 F2C14E 16301F",
    "sky": "5AB0FF FFFFFF 2D6CDF BFE3FF 5B93C9", "royal": "6C4DF5 27D3F5 F54DB8 2A1F8C 1A1440",
}
# Scene number in render.c: name, gloss, palettes.
SCENES = {
    0: ("liquid-blobs", 1.0, "candy ocean sunset mono royal mint"),
    1: ("silk-ribbons", 0.75, "sunset ocean mint mono gold royal"),
    2: ("endless-knot", 1.0, "gold royal mono candy lava ocean"),
    3: ("city-of-columns", 0.7, "ocean sunset mono forest candy gold"),
    4: ("floating-spheres", 1.0, "royal candy sky gold lava mint"),
    5: ("mandelbulb", 0.5, "lava ocean gold royal forest mono"),
    8: ("night-flower", 0.8, "royal sunset ocean gold mint candy mono lava forest sky"),
    10: ("eclipse", 1.0, "royal sunset ocean gold mint candy mono lava forest sky"),
    11: ("glass-discs", 1.0, "royal sunset ocean gold mint candy mono lava forest sky"),
    12: ("light-ribbons", 1.0, "royal sunset ocean gold mint candy mono lava forest sky"),
    13: ("folded-silk", 1.0, "royal sunset ocean gold mint candy mono lava forest sky"),
    14: ("marble", 1.0, "royal sunset ocean gold mint candy mono lava forest sky"),
    7: ("orbit-rings", 1.0, "sky gold royal sunset mono mint"),
}


def render(binary: str, scene: int, seed: float, gloss: float, palette: str) -> Image.Image:
    strips = 48
    edges = [HEIGHT * i // strips for i in range(strips + 1)]

    def strip(i: int) -> bytes:
        return subprocess.run(
            [binary, str(scene), str(seed), str(gloss), str(WIDTH), str(HEIGHT), str(edges[i]), str(edges[i + 1]),
             *PALETTES[palette].split()], check=True, capture_output=True).stdout

    with ThreadPoolExecutor(os.cpu_count()) as pool:
        return Image.frombytes("RGB", (WIDTH, HEIGHT), b"".join(pool.map(strip, range(strips))))


def main() -> None:
    out = Path(sys.argv[1])
    wanted = [int(sys.argv[2])] if len(sys.argv) > 2 else list(SCENES)
    (out / "thumbs").mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory() as temp:
        binary = f"{temp}/render"
        subprocess.run(["gcc", "-O3", "-march=native", "-ffast-math", str(HERE / "render.c"), "-o", binary, "-lm"], check=True)
        for scene in wanted:
            name, gloss, palettes = SCENES[scene]
            for index, palette in enumerate(palettes.split()):
                file = f"{name}-{palette}.jpg"
                if (out / file).exists():
                    continue
                image = render(binary, scene, round((0.13 + 0.17 * index + 0.03 * scene) % 2, 3), gloss, palette)
                image.save(out / file, quality=93, subsampling=0)
                image.resize((500, 1083), Image.Resampling.LANCZOS).save(out / "thumbs" / file, quality=85)
                print(file, flush=True)


if __name__ == "__main__":
    main()
