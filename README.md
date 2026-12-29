<p align="center">
  <img src="assets/logo.png" alt="SlopTractor logo" width="140" />
</p>

<h1 align="center">SlopTractor</h1>

<p align="center">
  A minimal, local-only Android AccessibilityService app that detects AI disclosure labels on <strong>Instagram Reels</strong> and <strong>YouTube Shorts</strong> — with zero <code>INTERNET</code> permission.
</p>

---

## What It Does

SlopTractor inspects visible accessibility metadata **only** while you are on **Instagram Reels** (`com.instagram.android`) or **YouTube Shorts** (`com.google.android.youtube`, `app.morphe.android.youtube`) and flags AI-labeled content using two rule types:

1. **Official platform labels** (exact match on `contentDescription` with blank `text`, so captions saying `"AI content"` never count as an official badge):
   - Instagram Reels: `"AI content"` → **`Labelled AI`**, `"AI-generated profile"` → **`AI profile`**
   - YouTube Shorts: `"AI: Content was made with AI"` → **`Labelled AI`**
2. **User keywords & hashtags** (editable in-app, case-insensitive, must start at a word boundary, matched in visible captions/titles) → **`Possibly AI`**
3. **Local creator blocklist**: tap **Report & skip** on any Reel or Short to save that creator's handle locally and move to the next video. Their future videos are flagged. Remove a creator any time in the app.

### Overlay & Controls
- **Pill settings**: choose size, colour and opacity with a live preview, and show the pill on every video, only when AI is found, or never. Drag it like a chat head: it glides to the nearest side, and dropping it on the ✕ hides it for 10 minutes. Detection and auto-skip keep working while it is hidden.
- **Single compact, draggable pill** in the lower-right area of the screen (clear of the Like/Comment/Share column, creator name, caption, and bottom nav bar; position saved locally with a **Reset pill position** option in the app).
- When a video matches, the pill shows the label + matched rule alongside **Skip**, **Keep**, and **Report & skip** (`>= 48dp` touch targets).
- **Skip** and **Report & skip** perform one upward swipe. By default, SlopTractor **never swipes without a tap**; an opt-in **Auto-skip AI videos** toggle is available in the app (off by default).
- Local **Skip / Keep counters per rule** are tracked in-app so you can measure precision and false positives. Auto-skips are counted separately because they are not a verdict from you.

## Privacy

- **No `INTERNET` permission** — nothing ever leaves your device.
- Scoped strictly to `com.instagram.android`, `com.google.android.youtube`, and `app.morphe.android.youtube`, and inactive outside Reels/Shorts screens.
- Explicit disclosure dialog shown before opening Android Accessibility Settings.
- An optional **diagnostic log** contains text from the Reels and Shorts you watch. It is off by default in release builds, stays in the app's private storage, and leaves it only if you export it.
- System log output (`AIFEED` in Logcat) is disabled in release builds.

## Installation (Testers)

Download the latest signed APK from [GitHub Releases](https://github.com/heisenberg-611/slopTractor/releases).

1. Tap the downloaded APK to install (allow *"Install unknown apps"* if prompted).
2. Open **SlopTractor** → tap **Turn on** → read the disclosure → **Continue to settings**.
3. Go to **Downloaded apps** (or **Installed apps**) → **SlopTractor AI Label Test** and toggle it **ON**.
   - **Android 13+ ("Restricted setting" popup)**: Tap **OK**, long-press the **SlopTractor** app icon → **App info** → tap **⋮** (top-right) → **Allow restricted settings** (on some OEMs, scroll to the bottom of App info instead), authenticate, then return to Accessibility Settings and turn it **ON**.

## Reporting a Bug

1. In the app, open **Diagnostic log** and turn on **Record log**.
2. Repeat the problem in Reels or Shorts.
3. Choose a time range, tap **Export to file**, and pick where to save it.
4. Read the file before sharing it: it includes usernames and captions from videos you watched, and your keywords.

## Known Limitations

- **Unlabeled AI content**: If a creator or platform does not attach an AI badge and no keyword appears in the visible title/caption preview, `AccessibilityService` has no signal to detect it.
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

## License

Licensed under the [MIT License](LICENSE).
