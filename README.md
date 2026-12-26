<p align="center">
  <img src="assets/logo.png" alt="SlopTractor logo" width="140" />
</p>

<h1 align="center">SlopTractor</h1>

<p align="center">
  A minimal, local-only Android AccessibilityService app that detects AI disclosure labels on <strong>Instagram Reels</strong> and <strong>YouTube Shorts</strong> — with zero <code>INTERNET</code> permission.
</p>

---

## What It Does

SlopTractor inspects visible accessibility metadata **only** while you are on **Instagram Reels** (`com.instagram.android`) or **YouTube Shorts** (`com.google.android.youtube`) and flags AI-labeled content using two rule types:

1. **Official platform labels** (exact match on `contentDescription` with blank `text`, so captions saying `"AI content"` never count as an official badge):
   - Instagram Reels: `"AI content"` → **`Labelled AI`**, `"AI-generated profile"` → **`AI profile`**
   - YouTube Shorts: `"AI: Content was made with AI"` → **`Labelled AI`**
2. **User keywords & hashtags** (editable in-app, case-insensitive substring match in visible captions/titles) → **`Possibly AI`**
3. **Local creator blocklist**: tap **Report AI** on any Reel or Short to save that creator's handle locally so their future videos are flagged.

### Overlay & Controls
- **Single compact, draggable pill** in the lower-right area of the screen (clear of the Like/Comment/Share column, creator name, caption, and bottom nav bar; position saved locally with a **Reset button position** option in the app).
- When a video matches, the pill shows the label + matched rule alongside **Skip**, **Keep**, and **Report AI** (`>= 48dp` touch targets).
- **Skip** performs one upward swipe. By default, SlopTractor **never swipes without a tap**; an opt-in **Auto-skip matched AI content** toggle is available in the app (off by default).
- Local **Skip / Keep counters per rule** are tracked in-app so you can measure precision and false positives.

## Privacy

- **No `INTERNET` permission** — nothing ever leaves your device.
- Scoped strictly to `com.instagram.android` and `com.google.android.youtube`, and inactive outside Reels/Shorts screens.
- Explicit disclosure dialog shown before opening Android Accessibility Settings.
- Debug Logcat dumps (`AIFEED`) are compiled out in release builds (`BuildConfig.DEBUG`).

## Installation (Testers)

Download the latest signed APK from [GitHub Releases](https://github.com/heisenberg-611/slopTractor/releases).

1. Tap the downloaded APK to install (allow *"Install unknown apps"* if prompted).
2. Open **SlopTractor** → tap **Enable Accessibility Service** → read the disclosure → **Continue to Settings**.
3. Go to **Downloaded apps** (or **Installed apps**) → **SlopTractor AI Label Test** and toggle it **ON**.
   - **Android 13+ ("Restricted setting" popup)**: Tap **OK**, long-press the **SlopTractor** app icon → **App info** → tap **⋮** (top-right) → **Allow restricted settings** (on some OEMs, scroll to the bottom of App info instead), authenticate, then return to Accessibility Settings and turn it **ON**.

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
