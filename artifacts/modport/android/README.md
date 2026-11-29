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

- Modport remains an independent app, with its main library and game pages
  matched to Recompa's Classic arrangement using the official native screenshots
  as reference, rather than using a generic dashboard as the landing screen.
- Library views include All, New, Compatible, Installed and Favorites; platform
  chips count games rather than duplicate builds. New means added within the
  past 14 days. A game's separate builds stay available together in its details.
- The existing dashboard, emulator shortcuts and downloads remain
  secondary tools. Driver selection is not exposed as a cosmetic setting:
  future per-game support needs a verified integration with that game's driver
  loader or launch protocol.
- Recomp browsing has labeled platform, build-type, device-requirements, and sort
  selectors with visible arrows, selection indicators and controller focus.
  Browsing selections survive the active task, including sleep; sort order, Settings and favorites also survive a complete close.
- Ordering supports source-reported fork download counts, community ratings
  (with vote counts), release date, name, and declared device requirements.
  Filtering and sorting happen across the whole catalog before pagination.
  Missing statistics stay unknown, rather than receiving invented scores.
- Requirements distinguish matching Android/CPU declarations, incomplete data,
  and known mismatches. They do not claim measured performance on the handheld.
- New recomp downloads automatically verify SHA-256, APK package identity, and
  the signer when provided before opening Android's installer. If Modport is not
  yet allowed to install apps, it opens Android's permission page and continues
  after approval. No notification-shade interaction is required.
- Handoffs run only while Modport is foregrounded, because Android restricts
  background activity launches. Completion broadcasts are hints, not trusted
  proof: actual Download Manager status and the APK are checked. Finished
  background downloads continue when Modport resumes, including after process
  restart. Cancelling install permission or the installer does not loop; an
  explicit Install action can retry. Existing completed downloads stay manual.
- The refined library uses compact controls, portrait covers, restrained focus
  outlines, consistent medium-weight typography, and neutral missing-icon
  monograms instead of stock Android placeholders. Installed app icons remain.
- **Current focus: recomps and emulation.** Dark mode is the default; Settings →
  Appearance offers a saved Light option. Primary navigation covers Home,
  Recomps, Emulators, Downloads, and Settings. Mod sources and ZIP
  imports are no longer part of the main experience. Previous mod files and
  installation receipts remain accessible from Settings.
- Add installed emulator apps to an icon-and-name carousel and select a tile to open
  that emulator's own library. Manage or long-press a tile to remove its shortcut.
  There are no bundled emulator cores, BIOS files, or games.
- Native handheld-focused visual browsing inspired by DroidPorts and Recompa:
  responsive artwork tiles, compact catalog controls, release artwork, dashboard
  sections in landscape rows, and visible D-pad focus. The website prototype is
  unchanged.
- Catalog artwork is loaded asynchronously from the catalog's image references,
  not bundled in the APK. Optional images use a 64 MiB disk / 16 MiB memory cache,
  bounded HTTPS transfers, and package-icon fallbacks when unavailable. Existing
  catalog caches refresh once on opening Recomps to add artwork metadata.
- Installed-app icons accompany app names in game cards, app filters, target
  selectors, mod details, and recomp/download listings. Uninstalled releases use
  Android's default app icon; Modport does not invent package artwork.
- Recomp browsing uses Recompa's public `https://recompa.app/index.json` catalog.
  Search by game/author and filter by original platform and port type. Cached
  listings remain available offline; a failed refresh leaves the cache intact.
- Recomp APKs download directly from the author's GitHub release using Android's
  Download Manager, with background progress, completion notifications, and
  cancellation/removal. Downloads live in Modport's app-specific external storage.
- **Verify & open APK** checks the catalog SHA-256, expected package name, and
  signer certificate when supplied, then opens Android's package installer.
  Android may ask the user to allow installs from Modport. No silent installs.
  Game-data requirements are displayed on the release page.
- Routine scans and dashboard changes no longer show success dialogs. Normal
  confirmations use short messages; actionable failures still show their details.
- A customizable Home dashboard: show or hide installed games, download activity
  and emulator shortcuts. Choices persist across launches;
  hiding a section never disables the feature or deletes its data.
- Legacy read-only ROM scanning helpers and stored SD-card folder metadata are
  retained for compatibility, but no scanning or ROM collection UI is exposed.
  Removing the page does not alter ROM files or delete previously saved roots.
- ROM classification uses filename extensions, not hashes or a game database.
  Ambiguous disc images, disc playlists, and uninspected ZIP/7z archives are
  explicitly labeled. Track files and playlists can count separately.
- Partial scans show warnings. Limits are 50,000 document entries, 15,000 matched
  files, 32 levels of recursion, and approximately 90 seconds of traversal (a
  blocking document-provider query can exceed that time). Failed root rescans
  preserve previous results. Selecting a narrower folder permits further scans.
- Enumerates real installed **launchable apps**, highlighting apps that declare
  Android's game category. "Show all apps" covers games and launchers that do not.
### Previous mod support

The following remains secondary legacy functionality for existing libraries.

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

- No APK modification, silent app installation, binary patch application (IPS/BPS/xdelta),
  script execution, root, Shizuku, or protected app-storage bypass.
- Android normally blocks access to other apps' `Android/data` and `Android/obb`
  on recent versions. Modport refuses these destinations explicitly.
- Executables (`.apk`, `.dex`, `.jar`, `.so`, `.sh`, etc.) are rejected.
- Limits: 256 MiB compressed/expanded total, 128 MiB per file, 2,000 files.
- Existing files are never overwritten, so replacing game files is not supported.
- No built-in fictional marketplace. Supply a real source or import your own
  ZIP packages for mods; recomps use the built-in Recompa catalog. No game data
  or mod archives are bundled.
- Permission denial, conflicting files, bad hashes, invalid feeds and archive
  validation errors produce explicit failures.
- An interrupted install is marked incomplete. Library cleanup deletes only
  content that still matches the expected hash; partial/untracked writes can
  require manual cleanup. Empty directories can remain.
- Removing an app or clearing its storage loses its private ZIP cache and receipts.
  It does not undo changes to external game folders.

## Installed library and catalog sources

Home centers installed games under **Installed**, using a horizontally scrolling
recycled shelf with prominent 76dp app icons and titles. The whole focusable tile launches its package; there is no separate
Open button or version clutter. Jump back in and Catalog are not Home sections
or customization options. Downloads and emulator summaries remain
optional.

Controller L1/R1 changes to the preceding/following bottom-navigation page,
wrapping around the five pages. Only the initial key-down changes pages; repeats
and key-up are consumed without additional navigation, and busy operations block
page changes.

Bottom navigation has five fixed slots and a sliding selection indicator. The old
Games page redirects to Home, which exposes the complete installed collection.
The overflow menu contains catalog actions only; Search is a wider labeled
button immediately left of Refresh.

A fresh launch after completely closing the app always starts at Home, with
standard catalog filters and the user's saved sort order. The former Start page
override is no longer shown or applied. Platform, search, build type, requirements
and status survive page changes within the active task. Direct navigation into
Recomps starts focus and scrolling at its first matching cover, rather than a
toolbar control. Sleep/wake and Android task restoration keep the current page,
selected cover and carousel position. Home and Emulators also retain their
carousel positions across page changes. Task selections live in the Activity and
its small saved-instance Bundle, not long-lived browser preferences.

Initial cover focus is requested after layout and does not repeat during search
editing or filter changes. The toolbar remains reachable by directional control.
Search, refresh, sort, more and the controls chevron use centered drawn symbols,
not font glyphs whose baselines can sit too low inside a button.

Sort order, including Highest rated, is saved when explicitly chosen and is not
changed by Reset filters, sleep or closing the app. Favorites, appearance,
artwork visibility and dashboard features also remain saved. Resume refreshes
installed-package information without replacing an unchanged carousel; when
packages actually change, rendering restores the current task's view state.

Recomps now uses a horizontal RecyclerView shelf, sharing its recycled-tile
implementation with Home Installed. Every matching game is in the adapter, with
no 48-game cap or Show more gate, while only nearby cards are materialized.
D-pad left/right moves focus along the row without rebuilding the page or
automatically resizing the navigation. Start and the visible controls toggle
remain available for deliberate expansion. A framed Platform button makes the
active console selection explicit. Artwork visibility updates preserve the
existing shelf and game identities.

Recomp carousel tiles contain only a complete fitted portrait cover, with no
text, monogram badges, extra app icons or platform captions inside the tile.
The selected game's full wrapping title is centered above the carousel and
tracks controller focus, touch browsing and task-restored selection. Transparent
tile backgrounds leave only artwork visible; the focused tile keeps its outline.
Installed games show a compact Installed badge over the fitted artwork. This
uses actual package presence across the game's builds, not download receipts.
In-place status changes rebind the badge without changing tile dimensions or
carousel position. Detail covers do not inherit the carousel's badge.
Portrait sizing stays within the viewport. Home Installed keeps its existing
prominent app icons and titles.

Recomp details link only to the source Project page. Catalog reference buttons
and setup-page links are not shown; their metadata remains available internally
for provenance and APK resolution.

Downloads query Android installation state, offering Open for installed packages
and Update only when the downloaded APK has a higher Android version code.
Remove APK affects the downloaded file/receipt, not the installed app.

Emulators use a recycled horizontal carousel with the package's own icon
and app name. The entire tile is focusable and launches the emulator, without
a separate Open button. Manage and long-press expose shortcut removal; missing
apps are marked Not installed and remain removable without claiming to launch.
The active task preserves emulator carousel position across page changes, sleep
and Android task restoration, just as it does for Home Installed and Recomps.
Home's Installed collection and count exclude selected emulator packages and
recognized emulator families, including apps Android categorizes as games.
Identification uses package identities, never display-name keywords; known
unflagged recomp games remain included.
ROMs is no longer a page, Home section, customization option or Settings entry.
Old ROM-page destinations redirect to Emulators. Previously saved ROM metadata,
folder permissions and files are retained; the old collection is not populated
while navigating. The retained ROM helpers and scanner tests are legacy code,
not exposed library features.

Artwork health distinguishes confirmed missing/invalid images from temporary
HTTP errors. Legacy failure flags are retried on upgrade, and Retry artwork in
catalog options allows another attempt without changing the missing-art preference.

Home shows installed games with app icons and launch actions, real download
activity, and the customizable emulator summary. The recomp
status selector no longer includes Installed; saved selections migrate to All.

The catalog combines Recompa with Recompedia's Android directory,
`https://droidports.com/games/`, and OpenPortsGames'
`https://openportsgames.com/api/ports.json` Android game entries.
Each source has a separate persistent cache and visible refresh status in Settings.
Unavailable sources retain their last data; individual unavailable Recompedia
project pages retain cached details or a clearly non-installable guide listing.

Game/platform identities and known title aliases merge repeated listings;
release repositories and checksums reject repeated builds without discarding
different original platforms, editions, or authors. Existing game identities,
favorites, downloads, ROM roots and dashboard choices are preserved.
Only reviewed English covers are displayed, with BLACK pinned to its original
Xbox box. New listings without approved artwork follow the saved missing-art
visibility setting.

Directory-only entries show project/guide actions. An explicit release check
can resolve an author's GitHub APK with a published digest or matching SHA-256
checksum file. Without that evidence no Install action is offered. Resolved
releases survive directory refreshes, and downloads still pass the existing
package and signature checks before opening Android's installer.

## Catalog format

### Recomp catalog

The Recompa client is an independent implementation of the public schema. No
Recompa application code, logos, cover art, or game files are bundled. Catalog
attribution is shown in-app. Data is fetched on first opening Recomps and on
explicit refresh, then cached. The catalog and authors can change release
availability; releases without a published APK checksum are not offered.

Only HTTPS URLs under the stated author's `github.com/owner/repo/releases/download/`
are accepted for downloads. Android API and CPU requirements are checked before
queueing. A passed integrity check does not establish game compatibility.

### User-added mod catalogs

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
