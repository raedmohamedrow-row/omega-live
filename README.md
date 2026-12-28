# OMEGA Live

![Five themes at different hours](docs/preview.png)

An open-source Android app: hundreds of wallpapers, a live wallpaper that follows the clock, a glass theme, and Arabic and English widgets.
GitHub Actions refreshes its pictures and themes every 48 hours, with no server and no API keys.

**Download:** [omega-live.apk](https://github.com/raedmohamedrow-row/omega-live/releases/latest/download/omega-live.apk) · **Set up your own copy:** [docs/SETUP.md](docs/SETUP.md)

## What it does

| Part | How it works |
|---|---|
| Walls | Photos of nature, sea, cities, animals, mosques and space from Wikimedia Commons and NASA, and 3D pictures made for this app. A private album holds your own pictures. They can change by themselves every hour or day. |
| Live wallpaper | Four drawn scenes: mountains, anime-style town, sea and mosque. Their layers move with tilt, touch and scrolling. Colors, sun, moon and lit windows follow the time of day. |
| Islamic widgets | Prayer times with a countdown, a prayer bar that fills up, Quran verses that change every hour and with a tap, prayer beads, Hijri dates. |
| Live widgets | Arabic news, football results and a match countdown with badges, new YouTube videos, your social apps. |
| Health widgets | A glass of water that fills with every tap, and steps. |
| Clocks and tools | Lettered clocks and dates, calendar, apps, search bar, phone status, your own words. |
| Lock screen | Live notifications for the next prayer and the next match, with progress. On Android 16 they ask to be shown as live updates. |
| Themes | One JSON file sets colors, corners, spacing, type, icons, cards, widget and sky. |

### Where live data comes from

The phone asks these sources directly, once an hour, and only while a widget or notification needs them: BBC Arabic and Al Jazeera (RSS), TheSportsDB (free public key, so only a few matches per league), and YouTube channel feeds.
Prayer times are calculated on the phone and can differ by a few minutes from the local mosque. The verses are copied from the text of The Noble Qur'an Encyclopedia (quranenc.com).

## Layout

```
.github/workflows/
  refresh_assets.yml    every 48 hours, or by hand
  renders.yml           draws the 3D pictures
  screens.yml           runs the app on an emulator and saves screenshots
  android.yml           tests, then the APK
data/                   read by the app, written by the workflow
  schema/               the JSON formats, version 1
  themes/               ios-inspired, omega-gold, anime-sky, sea-light, noor-islamic,
                        auto-* (generated), index.json
  sources.json          albums and quality limits: edit this to change the feed
  wallpapers.json       the feed
scripts/                refresh, validation and their tests (Python)
app/src/main/java/com/omega/live/
  theme/                ThemeConfig, ThemeParser, ThemeStore
  wallpaper/            ClockWallpaperService, the scenes, clock shapes, movement, day cycle
  widget/               all widgets, prayer times, verses, live notifications
  feed/                 pictures, and the live sources
  ui/                   walls, widgets, themes, settings
```

The app also ships with a copy of `data/`, so it works offline from the first start.

## Battery

- One frame a minute when nothing moves. Up to 60 a second only while something does.
- Hidden, the wallpaper draws nothing, and its sensor and receiver are off.
- In battery saver the movement is off, and the clock and colors go on.
- Plain clocks and countdowns are drawn by the system. The four lettered clocks are drawn again every minute, but never wake a sleeping phone.
- Other widgets refresh every 30 minutes, or every 15 with a live notification.

## Make a theme

1. Copy `data/themes/ios-inspired.json`.
2. Give it a new `id` and the same file name.
3. Change what you like. `wallpaper.scene` is `horizon`, `town`, `sea` or `mosque`, and `wallpaper.clockStyle` is `big`, `stacked`, `outline` or `analog`.
   `data/schema/theme.schema.json` lists every field and its limits.
4. Run `python scripts/refresh_assets.py --index-only`, then `python scripts/validate_data.py`. The second one also checks that text is readable on its background.

To try a theme without a commit, use **Import a theme file** in the app.

## The clock behind a photo's subject

`PhotoScene` accepts a second picture: the subject alone, on a transparent background, with the same size as the photo.
Save it next to the photo in the app's `files/photos` folder as `<photo id>.cutout.png`.
The clock then sits behind the subject, and the subject moves more than its background.
This version does not make cut-outs by itself. That needs a subject segmentation step.

## Limits

- The sun rises at 6:00 and sets at 18:00 every day. Real times would need the location permission.
- Some launchers do not report home screen scrolling. Tilt and touch still work there.
- The phone maker decides whether a live wallpaper may be used on the lock screen.
- Rounded widget corners need Android 12 or newer.

## Anime pictures

The feed has no pictures from anime series, because they are copyrighted and this repository is public. For a favorite character, use **My album**. Those pictures stay on the phone.

## Licenses

The code is under the [MIT License](LICENSE). The photos are not: each keeps the license named in `data/wallpapers.json`, and the app shows the author and license under every photo.
The iOS-inspired theme is an original design. It contains no Apple fonts, icons or images. This project is not connected to Apple, NASA or Wikimedia.
