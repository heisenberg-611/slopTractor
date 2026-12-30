<p align="center">
  <img src="assets/logo.png" alt="SlopTractor logo" width="140" />
</p>

<h1 align="center">SlopTractor</h1>

<p align="center">
  A minimal Android AccessibilityService app that detects AI videos on <strong>Instagram Reels</strong> and <strong>YouTube Shorts</strong>. Everything it reads stays on your phone.
</p>

---

## What It Does

SlopTractor inspects visible accessibility metadata **only** while you are on **Instagram Reels** (`com.instagram.android`) or **YouTube Shorts** (`com.google.android.youtube`, `app.morphe.android.youtube`) and flags AI-labeled content using these rules:

1. **Official platform labels** (exact match on `contentDescription` with blank `text`, so captions saying `"AI content"` never count as an official badge):
   - Instagram Reels: `"AI content"` → **`Labelled AI`**, `"AI-generated profile"` → **`AI profile`**
   - YouTube Shorts: `"AI: Content was made with AI"` → **`Labelled AI`**
2. **User keywords & hashtags** (editable in-app, case-insensitive, must start at a word boundary, matched in visible captions/titles) → **`Possibly AI`**
3. **Local creator blocklist**: tap **Report & skip** on any Reel or Short to save that creator's handle locally and move to the next video. Their future videos are flagged. Remove a creator any time in the app.
4. **Caption model** → **`Possibly AI`**: a 64 KB model that learns on your phone what AI videos are described like. Turn on **Learning → Learn from captions**; it then learns from videos you report, mark **Not AI**, or watch for 3 seconds or more, and from the platforms' own AI labels. It stays silent until it passes a test on creators it has not seen: at most 2% of other videos wrongly flagged. It never triggers auto-skip.

### Overlay & Controls
- **Pill settings**: choose size, colour and opacity with a live preview, and show the pill on every video, only when AI is found, or never. Drag it like a chat head: it glides to the nearest side, and dropping it on the ✕ hides it for 10 minutes. Detection and auto-skip keep working while it is hidden.
- **Single compact, draggable pill** in the lower-right area of the screen (clear of the Like/Comment/Share column, creator name, caption, and bottom nav bar; position saved locally with a **Reset pill position** option in the app).
- When a video matches, the pill shows the label + matched rule alongside **Skip**, **Keep** (**Not AI** when the match is a guess), and **Report & skip** (`>= 48dp` touch targets).
- **Skip** and **Report & skip** perform one upward swipe. By default, SlopTractor **never swipes without a tap**; an opt-in **Auto-skip AI videos** toggle is available in the app (off by default).
- Local **Skip / Keep counters per rule** are tracked in-app so you can measure precision and false positives. Auto-skips are counted separately because they are not a verdict from you.

## Privacy

- **Nothing it reads leaves your device.** The internet is used for one thing: downloading the detection database (labels, keywords, screen IDs, the newest app version number, and a shared caption model if there is one) from this repository once a day. You can turn that off under **Detection updates**.
  - The request contains nothing about you. GitHub sees your IP address, as with any website.
  - Updates are accepted only with a valid signature, and cannot change settings such as auto-skip or which apps are read.
  - Android grants internet access to a whole app, so the limits are ours: only GitHub's file host is trusted for HTTPS, the download runs in a separate process, and a test fails the build if any other class uses the network.
- **Learning** is off by default in release builds. While on, it saves captions and creator names of videos in the app's private storage until you delete them, and they leave it only if you export them.
- Scoped strictly to `com.instagram.android`, `com.google.android.youtube`, and `app.morphe.android.youtube`, and inactive outside Reels/Shorts screens.
- Explicit disclosure dialog shown before opening Android Accessibility Settings.
- An optional **diagnostic log** contains text from the Reels and Shorts you watch. It is off by default in release builds, stays in the app's private storage, and leaves it only if you export it.
- System log output (`AIFEED` in Logcat) is disabled in release builds.

## Installation (Testers)

Download the latest signed APK from [GitHub Releases](https://github.com/heisenberg-611/slopTractor/releases).

### How to Install (Android 8+)

> **Why Google Play Protect may block this APK:**  
> In some regions, Google Play Protect automatically blocks sideloaded APKs that use Android's `AccessibilityService` (showing *"App blocked to protect your device"* with no *"Install anyway"* button). SlopTractor analyses everything on your device, uses the internet only to download detection updates, and you can inspect the full source code in this repo.

#### Option A — Install on your phone (no computer)
1. Download the `.apk` file below.
2. If you see **"App blocked to protect your device"**:
   - Open **Google Play Store** → tap your **profile icon** (top-right) → **Play Protect** → **⚙️ (Settings)**.
   - Temporarily turn **OFF** *"Scan apps with Play Protect"*.
   - Tap the downloaded `.apk` to install it (allow *"Install unknown apps"* if prompted).
   - **Important:** Go back to **Play Protect → ⚙️** and turn *"Scan apps with Play Protect"* right back **ON**.

#### Option B — Install via ADB (recommended if you have a computer)
Installing over USB bypasses the sideload block without changing Play Protect settings:
```bash
adb install -r SlopTractor.apk
```

---

### Enable the Accessibility Service

### You will most likely face issue 3. So, follow the steps.


1. Open **SlopTractor** → tap **Enable Accessibility Service** → read the disclosure → **Continue to Settings**.
2. Go to **Downloaded apps** (or **Installed apps**) → **SlopTractor** and toggle it **ON**. 
3. **Android 13+ ("Restricted setting" popup):** (You need to actually press the grayed out slopTractor in the downloaded app in the accessibility settings to get the **⋮** which will enable a menu → **Allow restricted settings**
   - Tap **OK** on the popup.
   - Long-press the **SlopTractor** app icon → **App info** → tap **⋮** (top-right) → **Allow restricted settings** *(on some phones, scroll to the bottom of App info instead)*.
   - Authenticate, then return to **Accessibility Settings** and turn **SlopTractor** **ON**.

## Reporting a Bug

1. In the app, open **Diagnostic log** and turn on **Record log**.
2. Repeat the problem in Reels or Shorts.
3. Choose a time range, tap **Export to file**, and pick where to save it.
4. Read the file before sharing it: it includes usernames and captions from videos you watched, and your keywords.

## Known Limitations

- **Unlabeled AI content**: If a creator or platform does not attach an AI badge and no keyword appears in the visible title/caption preview, `AccessibilityService` has no signal to detect it. The caption model judges words, never the picture, so an AI video with an ordinary caption still gets through.
- **Truncated Instagram captions**: Instagram truncates Reels captions with `…` in the default view, so hashtags past the cutoff aren't visible unless expanded.
- **Locale & app-update drift**: Official badge strings (`"AI content"`, `"AI: Content was made with AI"`) are English UI strings and may differ in other languages or future app updates.

## Building & Testing

Requires JDK 17 and Android SDK 35 (no external runtime dependencies beyond the Android framework; JUnit 4 for unit tests).

```bash
# Run unit tests
./gradlew testDebugUnitTest

# Build debug APK (includes AIFEED Logcat logging)
./gradlew assembleDebug

# Install via ADB
adb install -r app/build/outputs/apk/debug/app-debug.apk

# Watch debug logs while scrolling Reels or Shorts
adb logcat -c && adb logcat -v time -s AIFEED:D
```

Publishing updates and maintaining the app: [docs/MAINTAINING.md](docs/MAINTAINING.md).

## License

Licensed under the [MIT License](LICENSE).
