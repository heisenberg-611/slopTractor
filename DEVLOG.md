# Devlog

Newest first. The format is described in [CLAUDE.md](CLAUDE.md).

## 2026-12-28 21:48 +0600: Shorter main screen and exportable diagnostic log

Unreleased.

**Changed**
- The main screen now shows only status, skipping, and four links. Reported creators (with search), keywords, results by rule, and the diagnostic log each have their own screen.

**Added**
- Diagnostic log with export by time range: last 15 minutes, hour, 24 hours, everything, or chosen start and end times. It is saved through the system file picker, so no permission is needed.
- The log records videos seen, matches, Skip, Keep, reports, refused reports, auto-skips and failed swipes. If a screen is not recognised as Reels or Shorts, it records the related view IDs, which shows what an app update renamed.
- The export starts with the app, Android, Instagram and YouTube versions, language, auto-skip state and keywords.
- Recording is off by default in release builds and on in debug builds. About 4 MB is kept.
- The manifest now declares visibility of Instagram and YouTube, only to read their versions. No permission was added.

**Verified:** unit tests (4 new), lint without errors, debug and release builds.

**Not verified:** none of the new screens, nor an export, has been run on a phone. The phone was connected but had not authorised USB debugging.

## 2026-12-28 21:43 +0600: Reporting, creator lookup and new settings screen

Unreleased. Reported by testing on a phone: Report AI neither skipped the video nor closed the pill.

**Fixed: reporting**
- Reporting re-opened the large pill and never swiped. The button is now "Report & skip": it saves the creator, closes the pill and moves on.
- Reporting used the creator from the last scan, which could be the previous video. It now reads the screen again when tapped.

**Fixed: creator lookup**
- Instagram's "Reel by ..." description, which names the owner of the video, is now used before profile pictures, which commenters also have.
- If several creators are visible, nobody is guessed: the scan is repeated shortly after, and a report is refused with a message.
- If the creator has not loaded yet, the scan is retried every 200 ms, up to 10 times.
- Comments floating over a Reel were searched for keywords as if they were the caption. They are now ignored.
- Instagram's own buttons and counters no longer count when deciding whether two videos are the same.
- Scans start sooner: the debounce went from 350 to 200 ms.

**Changed**
- New settings screen with cards, dark mode, and a Remove button for each reported creator. Text moved to `strings.xml`.
- Debug logs now include the creator result, scan time and view IDs.

**Verified:** unit tests (6 new), lint without errors, debug and release builds. On a phone (CPH2719, Android 16, Instagram 460.0.0.45.74, English): two reports each saved the creator on screen and moved to the next Reel, recognised 0.7 s and 1.1 s later. Reading the screen took 84 to 161 ms. The settings screen was checked in dark mode, before the creators card moved to the bottom.

**Not verified:** YouTube Shorts, light mode, TalkBack, and Reels by two creators (their "Reel by" text is assumed).

## 2026-12-28 21:30 +0600: Post-0.1 bug fixes and project rules

Unreleased. Reviewed the whole 0.1 codebase.

**Fixed: detection**
- Scans could be postponed forever while the app sent constant events. The wait is now capped (`ScanThrottle`).
- Different videos could be treated as the same one, so later AI videos were not flagged. A different creator now always means a new video, and a scan taken mid-swipe no longer merges two videos.
- Keywords matched inside other words: "AI content" in "Thai content", "AI info" in "Dubai information". They must now start at a word boundary.
- The "Reel by ..." fallback cut handles at the first dot, so reporting `lofipixels.ai` could blocklist `lofipixels`.
- An AI profile badge hid the stronger AI content label when it came first on screen.

**Fixed: overlay and swiping**
- The pill could stay on screen after leaving Instagram or YouTube, because events from other apps are filtered out. The service now checks once a second while a session is active.
- Skip could drag the pill instead of the feed when the pill sat where the swipe starts. The pill is now removed before swiping.
- A match found during the auto-skip cooldown could be missed. It is now checked again afterwards.

**Fixed: app**
- The theme did not exist on Android 8 and 9 (API 26 to 28). This was also a lint error.
- Settings content could be drawn under the system bars on Android 15.
- Unsaved keyword edits were lost on rotation.
- The accessibility description said swipes only happen on Skip, which was wrong with auto-skip on.

**Changed**
- Auto-skips have their own counter, so they no longer inflate Skip. Auto-skips made in 0.1 remain counted as Skip.
- Added `CLAUDE.md` and this devlog.

**Verified:** unit tests (10 new), lint without errors, debug and release builds.

**Not verified:** nothing was run on a phone. Check before release: leaving the app removes the pill; Skip works with the pill in the middle of the screen; auto-skip over several AI videos in a row; opening comments does not bring back a dismissed match; settings screen on Android 8 or 9 and on Android 15.

## 2026-12-26 14:26 +0600: 0.1 beta tagged

Entries from here down were reconstructed from git history on 2026-12-28.

## 2026-12-26 14:24 +0600: Documentation, launcher icons and manifest (b1e9fed)

## 2026-12-26 14:16 +0600: Local release APK signing (3ef28dd)

## 2026-12-26 14:07 +0600: Opt-in auto-skip for matched content (98d8e77)

## 2026-12-26 13:53 +0600: Overlay combined into one draggable pill with a saved position (492e9bb)

## 2026-12-26 13:44 +0600: Creator blocklist, per-rule counters and reporting (9f448bd)

## 2026-12-25 22:47 +0600: First accessibility service and keyword filtering UI (97d429d)
