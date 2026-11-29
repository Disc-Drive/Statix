# Statix

A native Android frontend for recomps on gaming handhelds.

- **Product focus:** The primary thing is recomps. Keep public descriptions, headlines, feature summaries and release notes focused on browsing, downloading and launching recomps rather than emulation.

## Run & Operate

- Native Android APK: `ANDROID_HOME="$PWD/generated-artifacts/android-tools/sdk" ./artifacts/modport/android/gradlew -p artifacts/modport/android :app:assembleDebug`
- Android simulation tests: same command with `:app:testDebugUnitTest`.
- The native app runs standalone and does not use the API server or database.
- `pnpm --filter @workspace/api-server run dev`: run the API server (port 5000).
- `pnpm run typecheck`: full typecheck across all packages.
- `pnpm run build`: typecheck and build all packages.
- `pnpm --filter @workspace/api-spec run codegen`: regenerate API hooks and Zod schemas from the OpenAPI spec.
- `pnpm --filter @workspace/db run push`: push DB schema changes (dev only).
- Required env: `DATABASE_URL`, the Postgres connection string.

## Stack

- pnpm workspaces, Node.js 24, TypeScript 5.9
- API: Express 5
- DB: PostgreSQL + Drizzle ORM
- Validation: Zod (`zod/v4`), `drizzle-zod`
- API codegen: Orval (from OpenAPI spec)
- Build: esbuild (CJS bundle)

## Where things live

- `artifacts/modport/android/`: native Android app and APK build.
- `artifacts/modport/android/README.md`: native capabilities, safety limits, and testing instructions.
- `artifacts/modport/src/`: earlier website prototype, not the requested Android app.

## Public Android repository

- The user approved an Android-only GitHub repository with conventional `app/`, `gradle/`, wrapper scripts, `tools/` and `docs/` at its root. Exclude internal platform configuration and the old web/API workspace from that public tree.
- Keep this development workspace separate from the public source layout. Do not upload or mirror its entire root back to GitHub. Native edits here remain under `artifacts/modport/android/`; map that project to the public repository root.
- `statix-android/` is a separate, full-history Git checkout connected to `https://github.com/Disc-Drive/Statix.git`. It is excluded from this workspace's Git and deployment output. Prepare and review GitHub-ready changes there; do not push unless the user asks. Preserve its own `.git`, user edits and staged changes when refreshing native sources.
- Use normal local Git commits and pushes for this checkout rather than the retired one-time GitHub migration workflow. The old native project remains intact; after subsequent native changes, keep the push checkout synchronized deliberately rather than uploading the workspace root.
- `.local/tools/prepare_android_repository.py` prepares the whitelisted source layout using the native project, the latest public README, docs and `.local/android-templates/`. Preserve independent GitHub README edits, including the user's removed install step.
- The Gradle project and launcher drawable use Statix naming. The application ID, Java namespace, component names and existing data filenames deliberately remain compatible with installed builds; do not rename them for cosmetic consistency.
- Use the Gradle wrapper and portable tests. Optional real-catalog checks accept `-PcatalogFixture=/absolute/path/to/recomp-index.json`; native UI checks generate offline portraits when it is absent.

## Architecture decisions

- The Android deliverable uses a native Android project rather than wrapping the website, because the user needs a sideloadable APK with installed-app discovery and Android document-provider access.
- Generic mod installation is additive only and never overwrites existing files. Without game-specific format support, replacing files could destroy saves or conflict with another mod.

## Product

- Statix is the working name; the user said "Statix is ok for now. I'll revisit it later." Keep the existing Android application ID and signing key so updates preserve their library.
- The user pivoted away from mods because they are not widely available: "This is now a frontend for recomps and emulation."
- The requested product is an installable Android APK, not a website. The existing web version is only a prototype with illustrative demo content.
- Retroid Pocket Nova is the current sole target because it is the only device the user has handy to test with.
- Modport is a standalone frontend, not a plugin tied to one launcher. Do not keep asking the user to choose a launcher.
- Prioritize recomp discovery/downloads, installed games and launching installed emulators. Keep existing mod data and receipts in secondary legacy access rather than deleting them.
- Generic installation must be honest about scope: archive file deployment into user-granted folders does not imply support for arbitrary binary patches, protected app data, or every game's mod format.
- Do not describe browser library changes as installation on a physical device.
- Recomp browsing combines Recompa, Recompedia's Android listings, DroidPorts and OpenPortsGames' Android games. Keep source attribution, reject duplicate games/builds, and preserve distinct original platforms, editions and author builds.
- Home is the installed-game library and download/activity dashboard, not an arbitrary featured-game page. Installed games are reached there rather than through an Installed option in the recomp filters. Keep dashboard customization.
- Home's Installed collection and game count exclude emulator apps, even when Android labels them as games. Honor the user's emulator shortcuts and known emulator package identities; do not classify by display-name words. Unflagged games with known recomp/download packages still belong on Home. Keep emulators available in their dedicated section.
- There is no separate Games page. Home must expose the full installed collection, not a capped preview that requires that old page.
- Home centers the installed collection beneath the header "Installed", with large app icons and prominent titles in a horizontally scrolling, recycled shelf. Each entire tile launches its game; do not add a separate Open button. Jump back in and the Home Catalog section are removed, including their customization options.
- Left/right controller bumpers (L1/R1) cycle backward/forward through bottom navigation pages, wrapping at the ends. Handle each press once; held repeats and releases must not skip pages.
- Keep bottom navigation in fixed slots; tapping a page moves an animated selection highlight, never an auto-scrolling bar. Overflow tools must not duplicate page navigation. Search sits immediately left of Refresh and is a wider, labeled action.
- The ROM page, Home ROM section and ROM scan settings entry are intentionally removed. The user found that populating their large ROM collection was the only slow navigation path; do not broadly rewrite other page navigation for this. Retain saved ROM data and files without rendering or scanning them.
- Emulators use a horizontally scrolling, recycled carousel of rounded icon-and-name tiles. The whole tile launches the emulator; keep shortcut removal under Manage or long press, not a permanent per-tile Open button. Retain its carousel position within the active task, including sleep and task restoration.
- Downloads must reflect actual installed packages: show Installed/Open instead of Install for an installed release, and Update only for a newer downloaded version. Removal deletes the APK cache/receipt, not the installed game.
- Directory/project-only listings must not pretend to be downloadable APKs. Resolve an actual author's Android release and published SHA-256 before offering installation. Keep existing package/signature checks and automatic installer flow.
- New recomp downloads should verify and open Android's installation/permission flow automatically, without using the notification shade. Background completions continue when Modport returns to the foreground.

## User preferences

- Use Statix branding and neutral filenames throughout the project-owned workspace. Keep product copy focused on what the software does, not how the content was produced. Use ordinary punctuation rather than the U+2014 character; ordinary hyphens are allowed.

- Keep app icons prominent for installed apps and emulators. The Recomp carousel contains only complete portrait box art: no text, letter badges, extra app icons or platform captions inside its tiles. Show the selected game's full title centered above the carousel for readability, updating it with controller focus, touch browsing and restored selection. Keep rounded corners on the complete image.
- The exception to cover-only tiles is a small Installed badge over the artwork, based on actual installed packages (including alternate builds), never merely downloaded APKs or receipts. Refresh and clear it when package state changes without resetting carousel position.
- Recomp details expose only the source Project page link. Do not add Recompa, OpenPorts Games or other catalog/setup-page links to the detail UI; retain catalog provenance and download-resolution data internally.
- ENGLISH ONLY, including recomp names, artwork, catalog labels, dates, and cached data. Unknown artwork must not be assumed to be English.
- Remove the entire "Device check: Meets requirements. Android and CPU architecture only; not a performance rating." message. Do not replace it with another disclaimer or explanation.
- Use portrait cover art. Recomp details keep the cover fixed on the left while the description and other details scroll independently on the right.
- Fit complete covers without zooming or cropping in portrait library frames and on details. Round the actual image corners, not just an oversized container. Match the original game's edition and console; a matching title alone does not justify remake artwork.
- Hide recomps with missing or broken artwork by default. A Settings switch reveals them; this filters listings only and never deletes catalog records, installed games, or download receipts.
- Keep app text concise and natural. Do not show routine scan safety explanations or success popups.
- Visual redesigns must target the native APK, not the website or canvas mockups. Use Recompa's actual Classic screens as the baseline, not a blend of unrelated frontend designs.
- Offer dark mode; default to dark with a saved light appearance option.
- Keep Modport independent, not a Recompa fork. Match Recompa's actual Classic screens and interactions closely, not just its visual style.
- Add targeted improvements to that baseline rather than repeatedly inventing a different design. The user cited optional driver selection as an example of a later addition.
- Browsing needs clearly labeled selectors and genuine popularity/ratings, date, name, and device-requirements ordering. Unknown requirements must not be presented as tested compatibility.
- A complete close followed by a fresh launch must open Home with standard catalog filters. There is no Start page override. Sleep, waking the device or briefly switching apps must retain the most recent page, selections and carousel position instead of rebuilding the view.
- Sort order is a durable preference, including Highest rated; retain it across navigation, sleep, full closure and Reset filters until the user chooses another order. Platform, type, requirements, status, search and selected game belong to the active Android task only. Preserve these in memory and Android task-restoration state, not long-lived preferences. Favorites and deliberate Settings preferences remain saved.
- A persisted Xbox selection previously made the catalog appear limited to 38 games; this was a filter, not duplicate removal. Reset catalog selections on a genuinely fresh launch, not just a sleep/wake cycle or a page change.
- Show navigation on Recomps as well as other pages. Recomps and Home Installed use horizontal, recycled shelves with stable controller focus; do not construct every game tile or cap the list at 48. Keep controls static while browsing sideways; the visible toggle and controller Start can explicitly hide/show controls.
- Entering Recomps through navigation or shoulder buttons starts the highlight on the first matching cover, not the toolbar or bottom navigation. Request focus after layout. Sleep/wake, existing-task restoration, orientation changes and package refreshes preserve the current selection instead; keep search and the toolbar reachable without forcing focus back during typing or filter changes.
- Recomp toolbar icons must be centered geometrically within their buttons. Use baseline-independent drawn icons with balanced padding rather than Unicode glyphs inheriting text padding or descender space.
- Center the status tabs above a clearly styled button labeled "Platform: All" or the selected platform. Do not render the platform selector as an unstyled subtitle.
- GitHub download-site preparation must work without requiring the GitHub integration. Do not publish anything or make application source public without the user's approval.

## Gotchas

- Saved light appearance changes the content palette, not the dark framework dialog theme. Native chooser rows need matched dark backgrounds and light text, including selected/focused rows.
- Catalog base titles can themselves be Spanish even with English descriptions. Its IGDB links can point to unrelated games, hacks, foreign editions or modern remakes of classic games. Review the actual images against the original console and description, not just the title or host, and pin approved URLs. Do not restrict the whole catalog to a handful of covers. Fit verified square/wide originals completely within portrait frames. English-title posters are only shown when the user enables missing artwork.

## Pointers

- See the `pnpm-workspace` skill for workspace structure, TypeScript setup, and package details
