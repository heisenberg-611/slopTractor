# Maintaining SlopTractor

How to ship updates and upgrade the app. For people with push access to the repository. Coding rules are in [CLAUDE.md](../CLAUDE.md).

## Which kind of update do I need?

| I want to change | Ship | Users get it |
|---|---|---|
| AI labels, default keywords, Instagram/YouTube screen IDs | [Database update](#database-update) | Automatically, usually within a day |
| The shared caption model | [Database update](#database-update) with examples | Automatically, usually within a day |
| Anything else: features, fixes, design, permissions | [App release](#app-release) | When they install the new APK |

Limits to keep in mind:

- Database updates reach version 0.3 and newer, unless the user turned them off.
- An app release is only offered inside the app. The user downloads and installs it.
- Users who edited their keywords keep their own list; new default keywords do not reach them.

## Setup on a new computer

You need JDK 17, the Android SDK with platform 35, and these files from your backup. Git ignores all of them.

| File | Purpose | If it is lost |
|---|---|---|
| `keystore.properties` and the keystore it names | Signs the APK | Nobody can update; everyone must uninstall, losing their settings |
| `database-signing.key` | Signs the database | See [Replacing the database key](#replacing-the-database-key) |

Never share them, and never commit them. Anyone with the database key can change what every app detects.

`keystore.properties` contains:

```
storeFile=path/to/your.jks
storePassword=...
keyAlias=...
keyPassword=...
```

Without it the release APK is built unsigned and cannot be installed.

Check that everything works:

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home  # Homebrew on macOS
./gradlew --configuration-cache --continue testDebugUnitTest lintDebug assembleDebug assembleRelease
```

## Database update

`database/source.txt` is what you edit. `database/sloptractor.db` is the signed result that apps download from `main`. **Pushing it to `main` publishes it.**

1. Edit `database/source.txt`. Each line is a key, one **tab**, and a value:

   | Key | Value |
   |---|---|
   | `content_label` | Official label on a video. Must match exactly; triggers auto-skip |
   | `profile_label` | Official label on a creator. Must match exactly; triggers auto-skip |
   | `keyword` | Default keyword, 3 to 100 characters. Also triggers auto-skip |
   | `instagram_screen_id`, `youtube_screen_id` | Part of a view ID that identifies Reels or Shorts |
   | `app_version_code`, `app_version_name` | Newest published app, see [App release](#app-release) |

   Take labels and IDs from a real diagnostic log, never from a guess. Put the same change in the code (`AiLabelMatcher.kt`, `FeedScreenDetector.kt`), so that new installs have it before their first download.

2. Optional: [train the shared model](#shared-caption-model).

3. Build it:

   ```bash
   ./gradlew -q :database-tool:run --args="build"
   ```

   This raises the version by one, names it after the next star or constellation, and checks that the app would accept it.

4. Run the tests, then commit both files and push them to `main`:

   ```bash
   ./gradlew testDebugUnitTest
   git add database
   git commit -m "chore: publish database Orion"
   git push origin main
   ```

5. On a phone, open **Detection updates** and tap **Check now**. It should show the new name. GitHub can serve the old file for a few minutes.

Build once per push. If you build twice, a version is skipped; that is harmless.

### Undoing a bad database

Apps only accept a **higher** version, so restoring the old `.db` file has no effect. Correct `source.txt` and build again:

- **Bad label, keyword or ID:** fix or remove the line, then `build`.
- **Bad model:** `--args="build-without-model"`. A plain `build` would carry the published model forward.

### Shared caption model

Each phone learns by itself. A shared model helps people who have not collected enough examples yet.

1. Collect files made with **Learning → Export examples**, from people who agreed to share them. They contain captions and usernames.
2. Put them in `training/` in the project folder. Git ignores it.
3. See how good a model would be. This changes nothing:

   ```bash
   ./gradlew -q :database-tool:run --args="evaluate"
   ```

   It prints the test result and the words that count most. Odd words near the top usually mean wrong labels: correct the first column of the files (`REPORTED`, `NOT_AI`, or `WATCHED` for unsure) and run it again. When you change the training code, compare results on the same files.
4. Run `build`. The tool trains a model and tests it on creators it has not seen. It includes the model only if it finds at least 20% of the AI examples and wrongly flags at most 2% of the others.
5. Delete the files when you no longer need them.

It needs at least 30 AI examples from 10 creators, and 100 others. The published file contains numbers derived from the captions, not the captions. Do not lower the limits to get a model through: they are what protects users from false guesses.

### Developer options in the app

Tap the version number at the bottom of the main screen seven times. **Developer options → Evaluate model** then shows the same report for the examples on that phone, how long it took, and which model is in use. It changes nothing.

## App release

1. **Raise the version** in `app/build.gradle.kts`:
   - `versionCode`: the last published code + 1. Never reuse one, not even to replace a broken APK: apps could not tell the two apart.
   - `versionName`: 0.3 → 0.4 for features, 0.3 → 0.3.1 for fixes only. Digits and dots only.

2. **Build and check:**

   ```bash
   ./gradlew --configuration-cache --continue testDebugUnitTest lintDebug assembleDebug assembleRelease
   ```

3. **Install it over the previous version** on a phone:

   ```bash
   adb install -r app/build/outputs/apk/release/app-release.apk
   ```

   Settings must be kept and the accessibility service must still be on. Then try, in Reels and in Shorts: a match appears, Skip moves exactly one video, Report & skip, Not AI, dragging the pill, and the ✕.

   A debug build has a different signature. Switching between debug and release means uninstalling, which erases all settings.

4. **Commit, tag and push.** Add an entry to `DEVLOG.md` first. The tag must be `v` + `versionName`, because the app's Download button opens that page.

   ```bash
   git commit -am "chore: release 0.4"
   git tag -a v0.4 -m "SlopTractor 0.4"
   git push origin main v0.4
   ```

5. **Publish the GitHub release** for that tag with the APK attached, named `SlopTractor-v0.4.apk`. In the notes, say so clearly if permissions or privacy changed. Add the checksum:

   ```bash
   shasum -a 256 SlopTractor-v0.4.apk
   ```

6. **Announce it in the app**, only after the release page is public. Set `app_version_code` and `app_version_name` in `database/source.txt` to the new version and publish a [database update](#database-update). Older apps then show a card with a Download button on their main screen.

7. Check the card and its button on a phone that still has the older version.

**Undoing a bad release:** Android refuses to install a lower version over a higher one. Fix the problem and release it with a new code and name. If the bad version was announced, first publish a database with the previous version numbers, so it is no longer offered.

## When Instagram or YouTube changes

This is the most common reason detection stops working.

1. Get an export from **Diagnostic log**, recorded while the problem happens. Its header has the app versions and language.
2. Look for the cause:

   | In the log | Cause | Fix |
   |---|---|---|
   | `Not a Reels/Shorts screen. Related IDs: [...]` while in Reels or Shorts | View IDs were renamed | Add the new ID: database update |
   | An AI label is listed but the video is not flagged | Label text changed, or another language | Add the label: database update |
   | `=== New video` with `Missing` or `Ambiguous` | Creator text changed | `CreatorHandleExtractor`: app release |
   | `Caption: not found` on videos that have one | Caption layout changed | `CaptionExtractor`: app release |

3. Add a regression test with the real node shapes and changed names.

To support another build of the same app, such as a modified YouTube, add its package name in three places: `TargetApp` in `FeedScreenDetector.kt`, `accessibility_service_config.xml`, and `<queries>` in the manifest. Update the disclosure texts and the README too.

## Upgrading the code safely

- **Saved settings:** never rename a `SharedPreferences` key or an enum constant that is stored (`ExampleSource`, `TargetApp`, `PillSize` and similar) without converting old values.
- **Caption features:** after changing what `TextFeatures` produces, raise `TextFeatures.VERSION`, then publish a database with a newly trained model. Until then, apps with the new version ignore the shared model, and old apps ignore the new one. Models trained on the phone rebuild themselves.
- **Database format:** apps ignore keys they do not know, so adding a key is safe. Raising `FORMAT` in `DatabaseFile` makes every older app reject the file, which also means they no longer hear about new app versions. Avoid it.
- **Star names:** only add to the end of the list in `DatabaseNames.kt`.
- **Network:** `NetworkScopeTest` fails if anything but `UpdateDownloader` uses the network. Do not loosen it. If the repository is renamed or moved, installed apps look for updates at the old address, and a new address needs an app release.

### Android and build tools

- Versions of the Android Gradle Plugin and Kotlin are in `build.gradle.kts`, Gradle's in `gradle/wrapper/gradle-wrapper.properties`, and the SDK levels in `app/build.gradle.kts`.
- Upgrade one at a time, in its own commit. Check first which Gradle and JDK versions the new Android Gradle Plugin needs.
- Raising `targetSdk` can change how overlays, background jobs and accessibility services behave. Read Android's list of behaviour changes for that version and repeat the whole phone check.
- Raising `minSdk` cuts off phones: they stay on the last version that supports them.

## Replacing the database key

If the key is lost, or someone else may have it:

1. Move the old `database-signing.key` away and create a new one. It prints the public key:

   ```bash
   ./gradlew -q :database-tool:run --args="keygen"
   ```

2. Put the printed text into `PUBLIC_KEY` in `update/DetectionDatabase.kt`.
3. Delete `database/sloptractor.db` and run `build`. Versions start again at 1.
4. Back up the new key, and publish an app release.

Installed apps reject files signed with the new key and keep their last database. They cannot be told about the new version either, so announce it on GitHub. If the old key was **lost** but not stolen, there is nothing else to do. If it was **stolen**, the thief still needs push access to this repository to reach anyone; make sure they do not have it.

## Troubleshooting

| Problem | Cause |
|---|---|
| Tool: `has a missing or invalid entry` | Spaces instead of a tab, a keyword under 3 characters, or an invalid ID or version |
| Tool: `sloptractor.db is damaged` | The file was edited, or the public key in the app does not belong to it |
| App: `rejected, the file was not valid` | Wrong key, or the file was changed after signing |
| App: `could not download` | No connection, or the file is not on `main` |
| App: `up to date` right after publishing | GitHub still serves the old file; wait a few minutes |
| `INSTALL_FAILED_UPDATE_INCOMPATIBLE` | Different signature: debug over release, or the other way round |
| `INSTALL_FAILED_VERSION_DOWNGRADE` | The phone has a higher `versionCode` |
| Java not found | Set `JAVA_HOME`, see [Setup](#setup-on-a-new-computer) |
