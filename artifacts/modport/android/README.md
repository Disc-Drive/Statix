# Modport for Android

Standalone **native Android APK**, not a WebView wrapper and not dependent on the
web prototype. Current testing target: the user's Retroid Pocket Nova. No Nova
screen resolution or hardware specifications are assumed.

## Build and sideload

Open this directory in Android Studio with Android SDK 35 and JDK 17, or run:

```sh
gradle :app:assembleDebug
```

The test APK is `app/build/outputs/apk/debug/app-debug.apk`. Copy it to the Nova,
open it using Android's file manager, and allow installation from that file
manager if Android asks. This is a **debug-signed test build**, not a store release.
Android 8.0 (API 26) or later is required. No account, root, desktop companion,
web server, or connection to Replit is needed to run it.

Keep using the same signing key for updates. A new key requires uninstalling the
old app, which deletes app-private packages and receipts. Game-folder files are
not removed automatically when Modport itself is uninstalled.

## What works

- A customizable Home dashboard: show or hide ROM collection, installed games,
  mod library, catalog sources, and quick actions. Choices persist across launches;
  hiding a section never disables the feature or deletes its data.
- Read-only, recursive ROM scans using Android's folder picker, including readable
  SD-card folders. Save multiple roots, rescan, forget cached results, search by
  filename/path, and filter by detected system. ROM scanning never opens ROM
  contents, downloads metadata, extracts archives, or modifies files.
- ROM classification uses filename extensions, not hashes or a game database.
  Ambiguous disc images, disc playlists, and uninspected ZIP/7z archives are
  explicitly labeled. Track files and playlists can count separately.
- Partial scans show warnings. Limits are 50,000 document entries, 15,000 matched
  files, 32 levels of recursion, and approximately 90 seconds of traversal (a
  blocking document-provider query can exceed that time). Failed root rescans
  preserve previous results. Selecting a narrower folder permits further scans.
- Enumerates real installed **launchable apps**, highlighting apps that declare
  Android's game category. "Show all apps" covers games and launchers that do not.
- Imports actual ZIPs through Android's file picker, caches and validates them.
- Browses user-added public HTTPS catalog feeds, searches, filters by target app
  and separates themes from game mods.
- Downloads ZIPs with mandatory source-provided SHA-256 integrity checking.
- Associates imported packages with an installed game or launcher.
- Installs **additive file overlays** through Android's Storage Access Framework:
  the user grants a specific destination folder, ZIP paths remain relative to it.
- Refuses all existing destination files rather than risking game saves.
- Verifies written files and saves crash-safe installation receipts.
- Removes only installed files whose current hashes match their receipts.
  Changed, partial, missing, or inaccessible files are preserved and reported.

## Deliberate limits

There is no honest universal installer for arbitrary Android games. Each game
must support external file-based mods, and the user must select its documented
mod folder and follow the author's activation instructions. Copying a file does
not prove the game loaded a mod. The APK never labels a game as verified compatible.

- No APK modification, app installation, binary patch application (IPS/BPS/xdelta),
  script execution, root, Shizuku, or protected app-storage bypass.
- Android normally blocks access to other apps' `Android/data` and `Android/obb`
  on recent versions. Modport refuses these destinations explicitly.
- Executables (`.apk`, `.dex`, `.jar`, `.so`, `.sh`, etc.) are rejected.
- Limits: 256 MiB compressed/expanded total, 128 MiB per file, 2,000 files.
- Existing files are never overwritten, so replacing game files is not supported.
- No built-in fictional marketplace. Supply a real source or import your own
  packages. No copyrighted games or mod archives are bundled.
- Permission denial, conflicting files, bad hashes, invalid feeds and archive
  validation errors produce explicit failures.
- An interrupted install is marked incomplete. Library cleanup deletes only
  content that still matches the expected hash; partial/untracked writes can
  require manual cleanup. Empty directories can remain.
- Removing an app or clearing its storage loses its private ZIP cache and receipts.
  It does not undo changes to external game folders.

## Catalog format

Host a JSON document on public HTTPS. A feed is author-controlled and is **not
an independent safety or compatibility certification**. Users explicitly add
its URL. Generic mod-page URLs are not this feed format.

```json
{
  "formatVersion": 1,
  "mods": [
    {
      "id": "author-stable-mod-id",
      "title": "Your mod name",
      "version": "1.0",
      "type": "mod",
      "gamePackage": "com.author.actualgame",
      "description": "Describe supported game versions and what this changes.",
      "instructions": "Document the exact shared mod folder and activation steps.",
      "downloadUrl": "https://your-host.example/your-mod.zip",
      "sha256": "REPLACE_WITH_THE_ACTUAL_64_CHARACTER_SHA256_OF_THE_ZIP_FILE"
    }
  ]
}
```

The URL/package names above are documentation examples, not working sources.
`type` is `mod` or `theme`. Feeds support up to 200 entries and 2 MiB metadata.
Downloads allow only HTTPS, at most five redirects, and three minutes elapsed
transfer time (a stalled read can add up to the 30-second read timeout).
Refreshing a feed preserves already-downloaded versions and metadata.

## Verification

The earlier test APK compiled and passed signature verification. The archive-validator
suite contains 26 checks. Android simulation tests cover file deployment,
overwrite refusal, preserving changed files, interrupted-write cleanup receipts,
protected-folder rejection, state persistence, native startup, read-only ROM
scanning, rescan replacement, dashboard visibility and legacy-state migration.
These tests use a simulated Android document provider, not physical hardware.

Run the Android simulation tests with:

```sh
gradle :app:testDebugUnitTest
```

The JVM safety suite tests the same archive validator used by the app:

```sh
mkdir -p /tmp/modport-tests
javac -d /tmp/modport-tests app/src/main/java/app/modport/ArchiveInspector.java tests/ArchiveInspectorTest.java
java -cp /tmp/modport-tests app.modport.ArchiveInspectorTest
```

Compilation and APK signature verification are not hardware testing. Validate
game enumeration, Android folder grants, installation and removal on the Nova,
initially in a disposable empty test folder with a trusted harmless ZIP.
