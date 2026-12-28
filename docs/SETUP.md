# Setup and verification

Everything here is free for a public repository. No API key is needed.

## 1. Create the repository

1. Open https://github.com/new
2. Repository name: `omega-live`
3. Choose **Public**. The app reads the feed without a login, so a private repository will not work.
4. Do not add a README, a .gitignore or a license.
5. Press **Create repository**.

## 2. Upload the project

Unzip the project, open a terminal inside the `omega-live` folder, and run this with your own user name:

```bash
git init -b main
git add .
git update-index --chmod=+x gradlew
git commit -m "First version"
git remote add origin https://github.com/YOUR_USER/omega-live.git
git push -u origin main
```

The branch must be called `main`, because the app reads the feed from there.

## 3. Fill the feed

1. Open the **Actions** tab of the repository.
2. Choose **Refresh assets**.
3. Press **Run workflow**.
4. Leave **Test only** off, and press the green **Run workflow** button.
5. Wait for the green check mark.

**Check:** the run page shows a table with the number of photos added. `data/wallpapers.json` has a new commit from `github-actions[bot]`.

If the push is refused with a permission error:

1. Open **Settings** in the repository.
2. Open **Actions**, then **General**.
3. Under **Workflow permissions** choose **Read and write permissions**.
4. Save, and run the workflow again.

## 4. Use your own signing key (recommended)

You can skip this for a first try. Without it, every build has a different signature, and you must uninstall the app before each update.

Create the key once. This needs Java, which Android Studio includes:

```bash
keytool -genkeypair -v -keystore omega.jks -storetype PKCS12 -alias omega -keyalg RSA -keysize 4096 -validity 10000
```

Turn it into text. On Windows PowerShell:

```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("omega.jks")) | Set-Clipboard
```

On Mac or Linux:

```bash
base64 < omega.jks | tr -d '\n'
```

Then in the repository:

1. Open **Settings**.
2. Open **Secrets and variables**, then **Actions**.
3. Add `KEYSTORE_BASE64` with the text from above.
4. Add `KEYSTORE_PASSWORD` with the password you chose.
5. Add `KEY_ALIAS` with the value `omega`.

Keep `omega.jks` and its password somewhere safe. If you lose them, installed copies can no longer be updated. Never commit the file: `.gitignore` already blocks it.

## 5. Get the app

1. Open the **Actions** tab.
2. Choose **Build app**.
3. Press **Run workflow**, so that the APK includes the photos from step 3.
4. Open the finished run.
5. Download **omega-live-apk** at the bottom of the page.
6. Unzip it and copy the APK to the phone.
7. Open the APK on the phone, and allow the installation when Android asks.

To build on your own computer, set `omega.repository=YOUR_USER/omega-live` in `gradle.properties` and open the folder in Android Studio.

## 6. Check that it works

### Feed

1. Open OMEGA Live and scroll to **Photos**.
2. Tap **Refresh**.
3. The message says how many photos there are, and they appear below it.
4. Tap the credit under a photo. Its source page opens.

### Live wallpaper

1. Drag the slider under the preview. The sky, light and clock change with the hour.
2. Tap **Set as wallpaper** and confirm.
3. On the home screen, tilt the phone. Near layers move more than far ones.
4. Put the phone down. Within about ten seconds the scene stands still.
5. Lock the phone. If the wallpaper shows there too, its own clock is hidden.
6. Turn on battery saver. The movement stops and the clock goes on.
7. In the app, choose another clock shape. The wallpaper changes by itself.
8. Tap a photo, or **Use a picture from my gallery**. The wallpaper changes again.

### Themes

1. Tap **OMEGA Gold**. The app, the wallpaper and the widget change together.
2. Try **Anime Sky**, **Sea Light** and **Noor (Islamic)**. Each has its own scene.
3. Tap **Crystal (iOS-inspired)** to go back.
4. Switch the phone between light and dark mode. The colors follow.

### Widget

1. Hold an empty place on the home screen.
2. Choose **Widgets**, then **OMEGA Live**, then **Today**.
3. Write a note in the app and tap **Save**. It appears when the widget is tall enough, about three rows.
4. Resize the widget. It shows more or fewer lines.

### The 48-hour schedule

The workflow starts once a day at 03:17 UTC and stops within seconds unless the feed is about two days old. So on most days you see a run with **refresh** skipped. That is correct.

## When something goes wrong

| What you see | Reason and fix |
|---|---|
| "This build has no feed address" | The APK was built on your computer without `omega.repository`. |
| "HTTP 404" on Refresh | The repository is private, or its branch is not `main`. |
| "App not installed" on update | The signature is different. Do step 4, uninstall the old app, and install again. |
| Refresh workflow: "Not published" | Too few good photos were found. The old feed stays live. Read the log, then widen the search words in `data/sources.json`. |
| Scheduled runs stop | GitHub pauses schedules in a repository without activity for 60 days. The feed commits normally prevent this. Turn it on again in **Actions**. |
