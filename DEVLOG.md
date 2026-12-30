# Devlog

Newest first. The format is described in [CLAUDE.md](CLAUDE.md).

## 2026-12-30 20:32 +0600: Evaluating the caption model

Unreleased.

**Added**
- `database-tool` command `evaluate`: trains on `training/`, prints the test result and the words that count most, and writes nothing.
- Developer options, hidden until the version number on the main screen is tapped seven times. They show the same report for the examples on the phone, the time it took and the model in use. They change nothing.

**Changed**
- `TextFeatures` names its features before hashing them. The hashes are the same, so `VERSION` stays 1.

**Verified:** unit tests, lint without errors, debug and release builds. `evaluate` on invented captions in a scratch copy, with the database file unchanged. The seven taps, the screen and switching it off in Robolectric.

**Not verified:** the screen on a real phone, and how long an evaluation takes there.

## 2026-12-30 20:10 +0600: Maintainer guide

Unreleased.

**Added**
- `docs/MAINTAINING.md`: database updates, app releases, keys, and upgrading the code.
- `database-tool` command `build-without-model`. A plain `build` keeps the published caption model, so a bad one could not be withdrawn.

**Verified:** creating a key, replacing it, building with a model, keeping it, withdrawing it, and a rejected entry were run in a scratch copy with a throwaway key.

## 2026-12-30 20:03 +0600: Shorts titles

Unreleased.

**Added**
- Titles of YouTube Shorts are recognised, so learning, guesses and the caption line in the log work there too. Between the channel and the Like button, the title is the first text that is repeated in its node's description without following a node with only a description; the latter are labels of buttons. Source: an in-app log of 58 Shorts from Morphe 21.35.448, English (en-BD).

**Fixed**
- On Reels without a visible caption, the "See more" button was taken for the caption (12 of 121 Reels in the same log, Instagram 460.0.0.45.74).
- The Learning screen counted captions that are too short to learn from.

**Verified:** the new code run over the whole log gives the right title for all 58 Shorts, 54 of them long enough to learn from. The creator was found on all 58. Unit tests, lint without errors, debug and release builds.

**Not verified:** the official YouTube app, other languages, and the new build in Shorts on a phone.

## 2026-12-30 19:53 +0600: Shrinking pill no longer jumps at the end

Unreleased. Reported by testing on a phone.

**Fixed**
- The shrinking pill became too narrow and then jumped to its real size. Its size is measured before it is on screen, and Android ignores "start/end" icons until then, so the flag was left out: 288 px instead of 408 px at medium size.
- When the next video's creator loaded late, the pill disappeared after a swipe and popped back in. The picture of it now stays until the creator is known, at most 2.5 s.

**Verified:** in a scratch copy with Robolectric (Android's own layout code), the measured and real sizes differed before the fix and are equal after it for all sizes, small and wide. 70 unit tests, lint without errors, debug and release builds.

**Not verified:** the animation on a phone after the fix.

## 2026-12-30 19:49 +0600: New wide pill, and an animation between small and wide

Unreleased.

**Changed**
- The wide pill has a header with a symbol, what was found, and below it why. The buttons are lower and fill the width; their touch areas are still 48dp. A long rule no longer stretches the pill across the screen.
- The pill grows from small to wide in 0.3 s and shrinks in 0.24 s: one background changes size while the buttons fade over. It is drawn in the drag layer; the touchable window changes once, while invisible.
- After Skip or Report & skip, a picture of the small pill stays during the swipe instead of blinking. It takes no touches, and the touchable window is still removed before the swipe. It goes away after 2.5 s if no pill follows.
- Touches are ignored while the pill changes form, so a tap cannot hit a button that just appeared.

**Verified:** 70 unit tests, lint without errors, debug and release builds. On a phone (CPH2719, Android 16): the new design in the settings preview, and the service restarting without a crash.

**Not verified:** the animation, and swiping under the picture, in Reels.

## 2026-12-30 19:41 +0600: Dismiss target, pill position, Not AI and a new small pill

Unreleased. Reported by testing on a phone.

**Fixed**
- The ✕ for hiding the pill never appeared. Its grow animation starts at size 0, and the code that hides it at size 0 ran on that first frame.
- After dragging the wide pill, the small one came back in the middle of the screen instead of at the side, because the wide pill's centre was saved. Now only the side and the height are taken from the saved position.
- Not AI on a video flagged because of a reported creator now removes that creator from the list, and withdraws the learning examples from reporting them.

**Changed**
- The small pill is a single capsule with a flag in a coloured circle, instead of a button inside a second outline.

**Verified:** unit tests (position and withdrawn reports have new ones), lint without errors, debug and release builds.

**Seen on a phone (CPH2719, Android 16):** the new small pill in the settings preview, and learning saving its first examples from real Reels.

**Not verified:** the ✕, the pill position and Not AI on a phone.

Replaces the first APK of the 0.3 release, with the same version code. Apps that already have the first one cannot be told about it.

## 2026-12-30 19:30 +0600: 0.3 prepared for release

`versionName` 0.3, `versionCode` 3. Contains every "Unreleased" entry since 0.2. First version with the internet permission, used only to download the detection database.

**Verified:** unit tests, lint without errors, signed release build. On one phone (CPH2719, Android 16) a build that differs only in its version number installed over 0.2, kept its settings, and showed the downloaded database as "Sirius".

**Not verified:** learning, Not AI and the caption log on real Reels, the new-version card, Morphe YouTube, YouTube Shorts, Android 8 to 15, light mode and screen readers.

## 2026-12-30 19:24 +0600: Database versions named after stars and constellations

Unreleased.

**Added**
- Each database version has a name, starting with Sirius (1), Orion (2), Vega (3), Lyra (4). It follows from the version number, so the file format is unchanged. The Updates screen and the exported log show name and number, the main screen the name.

**Verified:** unit tests, lint without errors, debug and release builds.

**Not verified:** on a phone.

## 2026-12-30 19:03 +0600: New app versions are offered, captions in the log

Unreleased.

**Added**
- The signed database can name the newest app version. Older apps show a card on the main screen whose Download button opens that GitHub release in the browser. The app does not install anything itself: that would need another sensitive permission, and Android asks the user either way. Version 0.2 and older cannot be reached.
- The diagnostic log has a line with the caption and creator that were recognised, also when the caption loads late, or "Caption: not found". On YouTube it is always "not found" for now; the full element list is still logged, and is what is needed to add Shorts.

**Verified:** unit tests, lint without errors, debug and release builds. Correction to the previous entry: after the database was pushed to `main`, the phone downloaded it and showed "Database version 1", so the download, the signature check and the network security config work there.

**Not verified:** the new card and the new log lines on a phone.

## 2026-12-30 18:59 +0600: First phone check of learning and updates

Unreleased. CPH2719, Android 16, release build installed over 0.2.

**Seen working:** the update kept settings and reported creators, and the accessibility service reconnected by itself. The Learning and Detection updates screens open and display correctly in dark mode. The daily job and Check now both ran in the `:updater` process and finished in under a second. No crash of the service.

**Still open**
- A successful download. The database is not on `main` yet, so "could not download" is expected; the app does not record whether the cause was that or the connection, so this does not prove the network security config works.
- Learning, Not AI and guesses on real Reels. Learning was off, and Instagram was not opened.

## 2026-12-30 18:51 +0600: Caption learning and signed detection updates

Unreleased.

**Added: learning from captions**
- A small text classifier (logistic regression over 16,384 hashed features, 64 KB) that is trained on the phone. AI examples: Report & skip, and videos Instagram labels as AI. Other examples: the new **Not AI** button, and, with less weight, videos watched for 3 seconds or more without a report. Skip teaches nothing, because it would confirm the model's own guesses.
- It is tested on creators it was not trained on, and only guesses if it finds at least 20% of AI examples while wrongly flagging at most 2% of others. The test needs 30 AI examples from 10 creators and 100 others. Guesses never trigger auto-skip.
- The caption is the Instagram node whose text equals its description (AIFEED log, Instagram 460.0.0.45.74, English). YouTube is left out until a real Shorts log shows where the title is.
- Recording is off by default in release builds and on in debug builds, like the diagnostic log.

**Added: detection updates**
- Labels, keywords, screen IDs and optionally a shared caption model come from `database/sloptractor.db`, checked once a day. It is signed (ECDSA P-256), must be newer than the current one, and is checked again on every load.
- `INTERNET` and `ACCESS_NETWORK_STATE` permissions. Android cannot limit `INTERNET` to one class, so: the network security config trusts certificates for one host only, the download runs in its own process, and `NetworkScopeTest` fails if another class uses the network.
- `database-tool` creates the key, trains the shared model and signs the file.

**Changed**
- The keyword list follows database updates unless the user edited it.
- "Keep" reads "Not AI" when the match is a guess.

**Measured:** on a Mac, training and testing with 3,000 examples took 0.11 s and judging a caption about 9 µs. On invented captions, scaling words by how differently the two groups use them raised the AI share found from 39% to 62% with 150 AI examples; captions without any signal never passed the test.

**Verified:** 65 unit tests, lint without errors, debug and release builds.

**Not verified:** anything on a phone: the new screens, a real download, the network security config, battery use, and how accurate the model is on real captions.

## 2026-12-28 23:56 +0600: Support Morphe YouTube (`app.morphe.android.youtube`)

Unreleased.

**Changed**
- Added `app.morphe.android.youtube` as an alternate YouTube package in `TargetApp`, `accessibility_service_config.xml`, and `AndroidManifest.xml` `<queries>`.
- Included installed alternate YouTube package versions in exported diagnostic log headers (`LogsActivity`).
- Updated service description, disclosure dialog text, and `README.md` to reflect the added package.
- Added unit test verifying `app.morphe.android.youtube` resolves to `TargetApp.YOUTUBE` and matches Shorts view IDs.

**Verified:** unit tests, lint without errors, debug build.

**Not verified:** real-device testing on `app.morphe.android.youtube`.

## 2026-12-28 22:22 +0600: Declutter repository

Unreleased.

**Changed**
- Removed unused raw icon sheet `Four Green Tractor Cleaning App Icons.png` (1.1 MB; logo 2 is already extracted to `assets/logo.png` and launcher resources).
- Removed unused `gradle/libs.versions.toml` left over from project template scaffolding (the app has zero runtime dependencies and does not reference `libs.*`).
- Deleted stale editor swap file `.CONTRIBUTING.md.swp` and added `.vscode/` to `.gitignore`.

**Verified:** unit tests, lint without errors, debug build.

## 2026-12-28 22:16 +0600: 0.2 prepared for release

`versionName` 0.2, `versionCode` 2. Contains every "Unreleased" entry since 0.1.

**Verified:** unit tests, lint without errors, signed release build. Reporting, creator lookup on Instagram and dragging were tried on one phone (CPH2719, Android 16) with debug builds.

**Not verified:** YouTube Shorts, Android 8 to 15, light mode, screen readers, log export, and the see-through pill fix.

## 2026-12-28 22:10 +0600: See-through pill no longer flickers after a drag

Unreleased. Reported by testing on a phone with low opacity.

**Fixed**
- For about 40 ms at the start and end of a drag, the real pill and its moving picture were both visible. Two see-through pills on top of each other look darker, which showed as a flicker. They now swap in a single frame. Android 14 and newer guarantee this (`SurfaceSyncGroup`); on older versions the two can be one frame apart.

**Verified:** unit tests, lint without errors, debug and release builds.

**Not verified:** the swap at low opacity on a phone.

## 2026-12-28 22:08 +0600: Faster pill dragging

Unreleased. Reported by testing on a phone: the drag had a low frame rate.

**Measured on the phone (CPH2719) with the previous version:** the app drew most frames 11 ms apart, but 263 of 301 frames had high input latency, and the display ran at 90 Hz of a possible 120 Hz. Each drag step moved a window, which goes through the system process.

**Fixed**
- While it moves, the pill is now drawn in a see-through, display-sized layer that takes no touches, and is moved by the GPU. The touchable window moves once, when the pill is let go.
- All screen reading moved to a background thread. It waits for Instagram or YouTube, and blocked the pill: with the layer alone, 5% of frames still took 81 ms or more. The check for having left the app, once a second, ran even during a drag.
- The layer asks for the display's highest refresh rate. It is only visible while the pill is touched or moving. The phone may still choose a lower rate.

**Measured after, same phone, one session each:**

| Frame time | Before | After |
|---|---|---|
| 90th percentile | 17 ms | 10 ms |
| 95th percentile | 18 ms | 13 ms |
| 99th percentile | 42 ms | 30 ms |
| Janky frames | 6.0% | 3.7% |

One frame at 90 Hz is 11 ms. "High input latency" barely changed (87% to 78% of frames), so it was not good evidence for the cause. The display was still at 90 Hz when sampled; whether it rises during a drag was not seen.

**Known:** during a glide the touchable window is already at the destination, so a moving pill is caught there and not where it is drawn.

**Verified:** unit tests, lint without errors, debug and release builds.

## 2026-12-28 22:05 +0600: Pill moves like a chat head

Unreleased.

**Added**
- When let go, the pill glides to the nearest side with a small bounce. A flick carries it across the screen, and it can be caught mid-glide.
- While dragging, an X appears at the bottom. The pill is pulled in when close, with a short vibration, and dropping it there hides it for 10 minutes.
- The pill shrinks slightly while held.
- Screen readers get a "Hide for 10 minutes" action on the pill's buttons instead of dragging.

**Changed**
- Long-press no longer hides the pill, because holding it before a drag would trigger that.
- The pill always rests at the left or right side after a drag. The default position is unchanged.
- Movement and touch handling moved from `OverlayController` to `PillDrag` and `PillContainer`, with the maths in `logic/PillPhysics`. No library was added.
- Scans also wait while the pill glides.

**Verified:** unit tests (5 new, including 60, 90 and 120 Hz), lint without errors, debug and release builds.

**Not verified:** the feel on a phone, and the screen reader action. On the right side the pill can cover Like, Comment and Share, depending on its height.

## 2026-12-28 21:59 +0600: Smoother pill dragging, matching preview

Unreleased. Reported by testing on a phone.

**Fixed: dragging**
- Screen scans (84 to 165 ms in phone logs) run on the thread that moves the pill, so it froze during a drag. Scans now wait until the finger is lifted.
- The system animated every window move. This is now off on Android 14 and newer; older versions have no public setting for it.
- Each movement recalculated the screen limits and rounded the distance. Limits are now read once per drag, and distance is measured from the start.
- The pill kept 97 px (on the test phone) away from the sides to avoid the back gesture zones. It can now go almost to the edge.
- The camera cutout was not accounted for, so the stored position could differ from the real one.

**Fixed: design**
- The overlay and the app inherited button styles from different themes. The pill now sets its whole look itself.
- The preview now shows both forms: the small button on most videos, and the large one when AI is found.

**Verified:** unit tests, lint without errors, debug and release builds. The causes were checked against scan times, window attributes and insets read from the phone.

**Not verified:** how the drag feels, and the look of the real pill next to the preview.

## 2026-12-28 21:53 +0600: Pill customization and hiding

Unreleased.

**Added**
- A Pill screen with size, colour, opacity and a live preview. Resetting the pill position moved there.
- Show the pill on every video, only when AI is found, or never.
- Long-pressing a pill button hides it for 10 minutes. The Pill screen can end that early.
- Exported logs include the pill settings.

**Changed**
- The pill's look moved from `OverlayController` to `PillContent`, which the preview shares.

**Verified:** unit tests (2 new), lint without errors, debug and release builds. The main screen from the previous entry was seen working on a phone (Android 16, dark mode).

**Not verified:** the new pill styles, long-press and Pill screen on a phone.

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
