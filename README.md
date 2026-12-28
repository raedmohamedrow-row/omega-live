# OMEGA Live

![Five themes at different hours](docs/preview.png)

An open-source Android app: a live wallpaper that follows the clock, themes in plain JSON, and a home screen widget.
GitHub Actions refreshes its photos and themes every 48 hours, with no server and no API keys.

**Start here:** [docs/SETUP.md](docs/SETUP.md)

## What it does

| Part | How it works |
|---|---|
| Live wallpaper | Four drawn scenes: mountains, anime-style town, sea and mosque. Their layers move with tilt, touch and home screen scrolling. Colors, sun, moon and lit windows follow the time of day. |
| Clock shapes | Bold, stacked, outline, or with hands. Nearer layers can cover it. |
| Photo mode | A photo from the feed, or any picture from your gallery, lit by the same clock. |
| Themes | One JSON file sets colors, corners, spacing, type, icons, cards, widget and sky. |
| Widget | Clock, date, battery, next alarm and your note, in the active theme. |
| Feed | Photos from Wikimedia Commons and NASA, each one downloaded and checked before it is published. |

## Layout

```
.github/workflows/
  refresh_assets.yml    every 48 hours, or by hand
  android.yml           tests, then the APK
data/                   read by the app, written by the workflow
  schema/               the JSON formats, version 1
  themes/               ios-inspired, omega-gold, anime-sky, sea-light, noor-islamic,
                        auto-* (generated), index.json
  sources.json          search words and quality limits: edit this to change the feed
  wallpapers.json       the feed
scripts/                refresh, validation and their tests (Python)
app/src/main/java/com/omega/live/
  theme/                ThemeConfig, ThemeParser, ThemeStore
  wallpaper/            ClockWallpaperService, the scenes, clock shapes, movement, day cycle
  widget/               TodayWidget and its update schedule
  feed/                 download, checks, 48-hour sync
  ui/                   the app screen
```

The app also ships with a copy of `data/`, so it works offline from the first start.

## Battery

- One frame a minute when nothing moves. Up to 60 a second only while something does.
- Hidden, the wallpaper draws nothing, and its sensor and receiver are off.
- In battery saver the movement is off, and the clock and colors go on.
- The widget's clock is a system `TextClock`, which ticks without waking the app. The other lines refresh every 30 minutes, and never more often than every 15.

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

The feed has no pictures from anime series, because they are copyrighted and this repository is public. For a favorite character, use **Use a picture from my gallery**. That picture stays on the phone.

## Licenses

The code is under the [MIT License](LICENSE). The photos are not: each keeps the license named in `data/wallpapers.json`, and the app shows the author and license under every photo.
The iOS-inspired theme is an original design. It contains no Apple fonts, icons or images. This project is not connected to Apple, NASA or Wikimedia.
