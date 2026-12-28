"""Drives the app on an emulator and saves a screenshot of each part."""
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET
from pathlib import Path

OUT = Path("screens")
OUT.mkdir(exist_ok=True)
APP = "com.omega.live"


def adb(*args, binary=False):
    result = subprocess.run(["adb", *args], capture_output=True, timeout=120)
    return result.stdout if binary else result.stdout.decode(errors="replace")


def shell(command):
    return adb("shell", command)


def shot(name, wait=2.0):
    time.sleep(wait)
    (OUT / f"{name}.png").write_bytes(adb("exec-out", "screencap", "-p", binary=True))
    print("saved", name, flush=True)


def nodes():
    shell("uiautomator dump /sdcard/ui.xml")
    text = shell("cat /sdcard/ui.xml")
    try:
        return list(ET.fromstring(text[text.index("<?xml"):]).iter("node"))
    except (ValueError, ET.ParseError):
        return []


def tap(*labels, index=0):
    for _ in range(4):
        found = [n for n in nodes() if any(l.lower() == (n.get("text") or n.get("content-desc") or "").lower() for l in labels)]
        if len(found) > index:
            x0, y0, x1, y1 = map(int, re.findall(r"\d+", found[index].get("bounds")))
            shell(f"input tap {(x0 + x1) // 2} {(y0 + y1) // 2}")
            time.sleep(1.5)
            return True
        time.sleep(1)
    print("not found:", labels, flush=True)
    return False


def scroll_to(*labels, limit=14):
    for _ in range(limit):
        if any(any(l.lower() == (n.get("text") or "").lower() for l in labels) for n in nodes()):
            return True
        shell(f"input swipe {W // 2} {H * 7 // 10} {W // 2} {H * 4 // 10} 400")
        time.sleep(1)
    print("not reached:", labels, flush=True)
    return False


def open_app():
    shell(f"am force-stop {APP}")
    shell(f"am start -W -n {APP}/.ui.MainActivity")
    time.sleep(3)


W, H = map(int, re.findall(r"(\d+)x(\d+)", shell("wm size"))[-1])
print(adb("install", "-r", sys.argv[1]))
shell("settings put global hidden_api_policy 1")
shell("cmd uimode night yes")

open_app()
shot("01-home", 4)
scroll_to("Themes")
tap("Noor (Islamic)")
shot("02-themes")
scroll_to("Widgets")
shot("03-widgets")
for name in ("Today", "Big clock", "Month", "Hijri date", "Battery", "Countdown", "Photo"):
    if not scroll_to(name):
        continue
    # The Add button on the same row as the name.
    all_nodes = nodes()
    bounds = lambda n: list(map(int, re.findall(r"\d+", n.get("bounds"))))
    row = next((bounds(n) for n in all_nodes if n.get("text") == name), None)
    adds = [bounds(n) for n in all_nodes if n.get("text") == "Add"]
    if not row or not adds:
        continue
    b = min(adds, key=lambda b: abs((b[1] + b[3]) / 2 - (row[1] + row[3]) / 2))
    shell(f"input tap {(b[0] + b[2]) // 2} {(b[1] + b[3]) // 2}")
    time.sleep(3)
    shot(f"04-pin-{name.replace(' ', '-').lower()}", 1)
    tap("Add to home screen", "Add automatically", "Add to Home screen")
    time.sleep(2)
scroll_to("Photos")
tap("Refresh")
shot("05-photos", 15)
shell(f"input swipe {W // 2} {H * 8 // 10} {W // 2} {H * 2 // 10} 500")
shot("05-photos-list", 12)
open_app()
scroll_to("Photos")
tap("3D", index=1) or tap("3D")
time.sleep(2)
shell(f"input swipe {W // 2} {H * 8 // 10} {W // 2} {H * 2 // 10} 500")
shot("05-photos-3d", 12)
shell(f"input tap {W // 4} {H // 2}")
time.sleep(10)

open_app()
tap("Set as wallpaper")
shot("06-wallpaper-preview", 4)
tap("Set wallpaper", "Apply", "Set")
shot("07-wallpaper-where")
tap("Home screen", "Home and lock screens", "Home screen and lock screen", "Set on home screen")
shell("input keyevent KEYCODE_HOME")
shot("08-launcher", 4)
for page in range(1, 4):
    shell(f"input swipe {W * 9 // 10} {H // 2} {W // 10} {H // 2} 250")
    shot(f"09-launcher-page-{page}")
(OUT / "crash.txt").write_text(shell("logcat -d -b crash"))
(OUT / "log.txt").write_text(shell("logcat -d *:W | grep -iE 'omega|glance|widget' | tail -200"))
