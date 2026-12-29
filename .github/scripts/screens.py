"""Drives the app on an emulator and saves a screenshot of each part."""
import os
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

def tab(name):
    tap(name)
    time.sleep(1.5)



if os.environ.get("ONLY") == "update":
    def installed():
        return re.search(r"versionCode=(\d+)", shell(f"dumpsys package {APP}")).group(1)

    print("before", installed())
    # A fresh emulator needs a while to come online.
    for _ in range(60):
        if "yes" in shell("toybox nc -z -w 2 10.0.2.2 8099 && echo yes"):
            break
        time.sleep(3)
    time.sleep(10)
    open_app()
    shot("40-update-offer", 12)
    tap("Allow installing", "Update")
    shot("41-update-permission", 3)
    tap("Allow from this source")
    time.sleep(1)
    shell("input keyevent KEYCODE_BACK")
    time.sleep(3)
    tap("Update")
    shot("42-update-download", 1)
    shot("43-update-confirm", 12)
    tap("Update", "Install")
    time.sleep(20)
    print("after", installed())
    shot("44-update-done", 2)
    open_app()
    tab("Settings")
    tap("Check for updates")
    shot("45-update-latest", 5)
    shell("input keyevent KEYCODE_HOME")
    shot("46-update-widget", 3)
    (OUT / "crash.txt").write_text(shell("logcat -d -b crash"))
    (OUT / "log.txt").write_text(shell("logcat -d | grep -E ' Updater |PackageInstallerSession' | tail -60"))
    sys.exit()

if os.environ.get("ONLY") == "pack":
    for k in (1, 2, 3):
        print(subprocess.run(["adb", "install", f"tools/iconpack/omega-glass-{k}.apk"], capture_output=True, text=True), flush=True)
    print(shell("cmd package query-activities --brief -a org.adw.launcher.THEMES -c android.intent.category.DEFAULT"), flush=True)
    print(shell("cmd package query-activities --brief -a android.intent.action.MAIN -c com.anddoes.launcher.THEME"), flush=True)
    sys.exit()

if os.environ.get("ONLY") == "verse":
    subprocess.run(["adb", "root"], check=False)
    time.sleep(5)
    shell("settings put global auto_time 0")
    shell("settings put global hide_error_dialogs 1")
    shell("cmd alarm set-timezone Asia/Riyadh")
    shell("date 122911002026.00")
    time.sleep(3)
    open_app()
    time.sleep(20)
    # A slow emulator may show "Pixel Launcher isn't responding" above the app.
    tap("Wait")
    time.sleep(4)
    tap("Later")
    time.sleep(3)
    tab("Widgets")
    scroll_to("Verse", limit=30)
    tap("Verse")
    if not any(n.get("text") == "Save" for n in nodes()):
        tap("Wait")
        tap("Later")
        tab("Widgets")
        scroll_to("Verse", limit=30)
        tap("Verse")
    shot("50-verse-editor", 2)
    tap("Save")
    time.sleep(2)
    tap("Add to home screen", "Add automatically")
    time.sleep(3)
    shell("input keyevent KEYCODE_HOME")
    shot("51-verse-morning", 3)

    def alarm():
        lines = shell("dumpsys alarm").splitlines()
        found = [" ".join(x.strip() for x in lines[i:i + 4])[:330] for i, line in enumerate(lines) if re.search(r"(RTC|ELAPSED)\w* #\d+: Alarm", line) and APP in line]
        print("alarms", len(found), *found, sep="\n  ", flush=True)

    alarm()
    print("jobs", shell("dumpsys jobscheduler | grep -c 'JOB.*com.omega.live'"))
    # Dhuhr in Jeddah is at 12:25.
    shell("date 122912242026.40")
    time.sleep(45)
    shot("52-verse-before-dhuhr", 1)
    for _ in range(26):
        time.sleep(30)
        if "origWhen=2026-12-29 12:26:02" not in shell("dumpsys alarm | grep -A2 com.omega.live/.widget.MomentReceiver"):
            break
    print("changed at", shell("date"), flush=True)
    time.sleep(5)
    shot("53-verse-after-dhuhr", 1)
    alarm()
    (OUT / "crash.txt").write_text(shell("logcat -d -b crash"))
    (OUT / "log.txt").write_text(shell("dumpsys alarm | grep -A6 com.omega.live | head -80"))
    sys.exit()

if os.environ.get("ONLY") == "blur":
    open_app()
    tab("Widgets")
    shot("30-blur-list")
    tap("Add to home screen")
    time.sleep(2)
    tap("Add to home screen", "Add automatically", "Add to Home screen", index=0)
    time.sleep(2)
    shell("input keyevent KEYCODE_HOME")
    time.sleep(2)
    for page in range(2):
        if any("1/5" in (n.get("text") or "") for n in nodes()):
            break
        shell(f"input swipe {W * 9 // 10} {H // 2} {W // 10} {H // 2} 250")
        time.sleep(2)
    for way in range(1, 6):
        shot(f"31-blur-{way}")
        label = next((n for n in nodes() if f"{way}/5" in (n.get("text") or "")), None)
        print("way", way, label is not None and label.get("text"), flush=True)
        if label is not None:
            x0, y0, x1, y1 = map(int, re.findall(r"\d+", label.get("bounds")))
            shell(f"input tap {(x0 + x1) // 2} {y0 - 120}")
    (OUT / "crash.txt").write_text(shell("logcat -d -b crash"))
    (OUT / "log.txt").write_text(shell("dumpsys appwidget | grep -A12 BlurTest | head -40"))
    sys.exit()

open_app()
tap("Refresh")
shot("01-walls", 25)
shell(f"input swipe {W // 2} {H * 8 // 10} {W // 2} {H * 2 // 10} 500")
shot("02-walls-more", 12)
open_app()
tap("3D")
shot("03-walls-3d", 10)
shell(f"input tap {W // 2} {H // 2}")
shot("04-preview", 8)
tap("Lock screen")
time.sleep(12)
open_app()
tab("Themes")
shot("05-themes")
shell(f"input swipe {W // 2} {H * 8 // 10} {W // 2} {H * 3 // 10} 500")
time.sleep(1)
tap("Glass")
shot("06-themes-glass")
tab("Widgets")
for page in range(7):
    shot(f"07-widgets-{page}", 1)
    shell(f"input swipe {W // 2} {H * 8 // 10} {W // 2} {H * 2 // 10} 600")
open_app()
tab("Settings")
shot("08-settings")
scroll_to("On the lock screen")
tap("Next prayer")
time.sleep(1)
tap("Allow")
shot("08-settings-notice", 6)
scroll_to("Water and steps")
tap("Allow counting steps")
time.sleep(1)
tap("Allow")
scroll_to("My apps")
shot("09-apps")
open_app()
tab("Widgets")
for name in ("Prayer ring", "Date square", "Month in calligraphy", "Arabic day", "Verse", "Two calendars", "Year in dots", "Prayer times", "My apps", "Neon clock"):
    if scroll_to(name, limit=30) and tap(name):
        if name in ("Month in calligraphy", "My apps"):
            shot(f"13-editor-{name.split()[0].lower()}", 1)
        if name == "Month in calligraphy":
            tap("Customize", index=1)
            shell(f"input swipe {W // 2} {H * 8 // 10} {W // 2} {H * 4 // 10} 400")
            shot("13-editor-more", 1)
        tap("Save")
        time.sleep(2)
        tap("Add to home screen", "Add automatically", "Add to Home screen")
        time.sleep(1.5)
open_app()
tab("Settings")
tap("Set as wallpaper")
time.sleep(3)
tap("Set wallpaper", "Apply", "Set")
tap("Home screen", "Home and lock screens")
shell("input keyevent KEYCODE_HOME")
shot("10-launcher", 4)
for page in range(1, 6):
    shell(f"input swipe {W * 9 // 10} {H // 2} {W // 10} {H // 2} 250")
    shot(f"11-launcher-{page}")
shell("cmd statusbar expand-notifications")
shot("12-notifications", 3)
shell("cmd statusbar collapse")
shell("input keyevent KEYCODE_SLEEP")
time.sleep(1)
shell("input keyevent KEYCODE_WAKEUP")
shot("12-lock")
shell("input keyevent KEYCODE_MENU")
shell(f"cmd locale set-app-locales {APP} --user current --locales ar")
open_app()
shot("20-arabic-walls", 12)
tab("ودجت")
shot("21-arabic-widgets")
tab("إعدادات")
shell(f"input swipe {W // 2} {H * 8 // 10} {W // 2} {H * 1 // 10} 400")
shell(f"input swipe {W // 2} {H * 8 // 10} {W // 2} {H * 2 // 10} 400")
shot("22-arabic-settings")
(OUT / "crash.txt").write_text(shell("logcat -d -b crash"))
(OUT / "log.txt").write_text(shell("logcat -d *:W | grep -iE 'omega|glance|widget|livedata' | tail -200"))
