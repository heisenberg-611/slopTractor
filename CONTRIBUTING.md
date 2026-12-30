# Contributing to SlopTractor

Thanks for helping improve SlopTractor! Because this project uses Android's `AccessibilityService`, we keep the codebase small, auditable, and strictly privacy-preserving.

## Core Principles

1. **Nothing leaves the device** — All detection, blocklists, learning, and counters must remain 100% local. The internet is used only to download the signed detection database; `NetworkScopeTest` fails if any other class uses the network. Do not add analytics or telemetry SDKs.
2. **Minimal dependencies** — Keep runtime dependencies at zero (Android framework APIs only) unless there is a compelling reason.
3. **Pure Kotlin logic with unit tests** — Put matching rules, screen classification, handle extraction, and session deduplication in `app/src/main/java/com/sloptractor/aifeed/logic/` with JUnit 4 tests in `app/src/test/`.
4. **Never swipe unexpectedly** — Auto-skip must remain opt-in and off by default.

Coding rules are in [CLAUDE.md](CLAUDE.md); they apply to people and AI assistants alike. Record notable changes in [DEVLOG.md](DEVLOG.md).

## Useful Ways to Contribute

- **Localized AI disclosure strings**: Instagram and YouTube localize `"AI content"`, `"AI-generated profile"`, and `"AI: Content was made with AI"` per device language. Share `AIFEED` debug Logcat snippets from non-English devices in an issue or PR.
- **Screen-detection updates**: If an Instagram or YouTube update renames internal Reels/Shorts view IDs, update `FeedScreenDetector.kt` and `database/source.txt`, and add a unit test.
- **False-positive fixes**: If platform UI chrome (like `"Translate with AI"`) triggers a false match, add a regression test in `RuleMatchingAndBlocklistTest.kt`.

## Publishing a Database Update (maintainer)

Apps check once a day and accept only files signed with `database-signing.key`. That file is git-ignored: **keep a backup, and never share it.** Without it, installed apps cannot be updated this way again; anyone who has it can change what they detect.

1. Edit `database/source.txt`.
2. Optional: put exported examples (`*.tsv`) in `training/`. The tool trains a shared caption model on them and leaves it out if it is not reliable enough. The published file then contains numbers derived from those captions, not the captions.
3. Build it. The version goes up by itself, and its name (a star or constellation) follows from the number:
   ```bash
   ./gradlew -q :database-tool:run --args="build"
   ```
4. Commit `database/` and push it to `main`. That publishes it.

## Publishing an App Update (maintainer)

1. Raise `versionCode` and `versionName` in `app/build.gradle.kts`, and build the signed release APK.
2. Publish a GitHub release with the APK attached. Its tag must be `v` + `versionName`, for example `v0.3`.
3. Only then set `app_version_code` and `app_version_name` in `database/source.txt` to the same values, and publish the database as above.

Apps with a lower `versionCode` then show a card with a Download button on their main screen, usually within a day. Version 0.2 and older do not check for updates.

## Development Workflow

1. Fork the repository and create a feature branch:
   ```bash
   git checkout -b fix/my-change
   ```
2. Make focused changes and add unit tests for any logic change.
3. Verify tests pass:
   ```bash
   ./gradlew testDebugUnitTest lintDebug assembleDebug
   ```
4. Open a pull request describing what you changed and how you tested it on a real device (including Android version and Instagram/YouTube app behavior if relevant).
