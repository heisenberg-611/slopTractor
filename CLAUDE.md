# SlopTractor project rules

Android accessibility service that flags AI-labelled Instagram Reels and YouTube Shorts, entirely on-device. These rules apply to people and AI assistants.

## Hard rules

1. **The internet is only for downloading the detection database.** No analytics or telemetry; nothing read from the screen leaves the device. `UpdateDownloader` is the only class that may use the network, it takes no data from the app, and it runs in the `:updater` process. `NetworkScopeTest` enforces this; do not loosen it.
2. **No runtime dependencies.** Android framework only; JUnit 4 for tests. Discuss before adding any.
3. **Never swipe unexpectedly.** A swipe needs a tap on Skip or Report & skip, or the opt-in auto-skip setting, which stays off by default. The caption model never triggers auto-skip.
4. **Only read Instagram and YouTube.** Do not widen `packageNames` in `accessibility_service_config.xml`.
5. **Screen text is private.** It may go to Logcat only behind `BuildConfig.DEBUG`, and to the diagnostic log only while the user has it turned on (off by default in release builds). In the service, always log through `log { }`. Captions are stored for learning only while the user has that turned on (also off by default in release builds).
6. **Never commit** `keystore.properties`, `*.jks`, `database-signing.key`, exported examples (`*.tsv`), or APKs.
7. **Keep disclosures true.** If behaviour changes, update the service description in `strings.xml`, the disclosure dialog text in the same file, and the README together.

## Where code goes

- `logic/`: matching, screen detection, handle extraction, video tracking, scan timing. Pure Kotlin with no `android.*` imports. Pass time in as a parameter.
- `AiFeedAccessibilityService`: Android wiring only. Move any decision that can be tested into `logic/`.
- `OverlayController`: the only class that touches `WindowManager`. It also decides whether the pill may show.
- `PillDrag` and `PillContainer`: how the pill moves and handles touch. The maths is in `logic/PillPhysics`.
- `PillDragLayer`: draws the pill while it moves, and with `PillMorphView` while it changes between small and wide. Never move or resize a window once per frame; it lags behind.
- `PillContent`: how the pill looks. The overlay and the settings preview both use it, so change it only there. Set every visual property explicitly: services and activities have different default themes.
- Settings: the main screen holds only status, switches and links. Anything that can grow into a list gets its own `SubScreenActivity`.
- `update/`: download, signature check and storage of the database. Everything downloaded is untrusted until `DatabaseFile.open` accepts it.
- New app versions are only offered: the browser downloads and Android installs. Do not add `REQUEST_INSTALL_PACKAGES`.
- `LearningStore`: stored captions and training. The model itself is in `logic/` (`TextFeatures`, `TextModel`, `ModelTrainer`); raise `TextFeatures.VERSION` if the features change.
- `database-tool/`: runs on the maintainer's computer and compiles `logic/` from the app.
- `*Store`: one class per `SharedPreferences` file, with private key constants. Never rename a key without migrating it.

## Writing code

- Official Kotlin style, 4 spaces, trailing commas, explicit types on public functions. Prefer `val`.
- Name timing, size and threshold constants with their unit (`_MS`, `_DP`).
- Avoid `!!` outside tests. Use `runCatching` only around `WindowManager` calls that can race with window removal.
- Comments explain why, not what. Update a comment when the behaviour it describes changes.
- Never read accessibility nodes on the main thread; it waits for the other app and freezes the pill. Use `readInBackground`, and touch service state only in its result callback. Keep scans bounded (`MAX_NODES`, `MAX_TREE_DEPTH`).
- Do not replace the pill while it is touched or gliding (`OverlayController.isBusy`).
- Every posted `Runnable` must be cancelled in `clearActiveSession()`.
- `minSdk` is 26. Guard newer APIs with a version check or a `values-vNN` folder.
- Touch targets are at least 48dp, including the small pill.
- User-facing text goes in `strings.xml`, colours in `colors.xml` with a `values-night` version, and screens in XML layouts. The overlay pill is built in code.

## Detection rules

- Platform strings and view IDs must come from a real log (Logcat `AIFEED` or an in-app export), not a guess. Note the app version and device language in the devlog.
- Never guess a creator. If several are visible, the lookup is ambiguous and nobody is reported.
- Change names in any real node text used in tests or docs.
- The caption model may only guess after passing the test in `ModelTrainer` on creators it has not seen. Do not lower its limits to make it show up sooner.
- New labels, keywords and screen IDs go into both the code and `database/source.txt`.
- Official labels match exactly. Keywords are guesses and must be shown as "Possibly AI".
- Every false positive or missed video that gets fixed needs a regression test built from the real node text.

## Before finishing a change

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home  # Homebrew JDK 17 on macOS
./gradlew --configuration-cache --continue testDebugUnitTest lintDebug assembleDebug
```

- Tests pass and lint has no errors. Do not silence lint to get there.
- Overlay, gesture and service changes also need a check on a real phone. If that was not done, say so in the devlog.
- Add an entry to `DEVLOG.md`.
- Commit messages use `feat:`, `fix:`, `refactor:`, `docs:`, `test:` or `chore:`. Raise `versionCode` for every published APK.

## Devlog format

Newest first. Heading: `## YYYY-MM-DD HH:MM +ZZZZ: title`, using the real time from `date '+%Y-%m-%d %H:%M %z'`. Say what changed, why, how it was verified, and what is still open. Do not rewrite old entries; add a new one that corrects them.
