<p align="center">
  <img src="docs/images/statix-mark.svg" width="88" height="88" alt="Statix logo">
</p>

<h1 align="center">Statix</h1>

<p align="center"><strong>Recomps and emulation for Android handhelds.</strong></p>
<p align="center">Browse Android ports and recompilations, launch your installed games, and keep your emulators together.</p>

<p align="center">
  <a href="https://github.com/Disc-Drive/Statix/releases/download/v0.8.14/Statix.apk">
    <img src="https://img.shields.io/badge/Download_APK-v0.8.14-FF813E?style=for-the-badge&amp;logo=android&amp;logoColor=F1EFE5" alt="Download Statix 0.8.14 APK">
  </a>
</p>
<p align="center">
  <a href="https://github.com/Disc-Drive/Statix/releases">All releases</a> ·
  <a href="#install">Installation</a> ·
  <a href="https://github.com/Disc-Drive/Statix/issues">Report an issue</a>
</p>

<p align="center">
  <img src="docs/images/recomps.jpg" width="1024" alt="Statix recomp carousel in dark mode, with portrait game covers and platform controls">
</p>

## Made for handheld browsing

- **Recomps and ports.** Browse multiple catalogs, search by game or platform, and choose between available builds without duplicate game cards.
- **Cover-first navigation.** Large portrait artwork, a centered game title, and sideways browsing with touch or a controller.
- **Your installed games.** Home keeps playable games together. Select a card to launch; installed titles are also marked in the catalog.
- **Emulators, separately.** Add your installed emulators to their own carousel.
- **Downloads and installation.** Download APKs from project releases and continue into Android's installer.
- **Keep your preferences.** Favorites, saved sorting, dark and light appearances, and dashboard options.

L1 and R1 switch between pages. Entering Recomps starts on the first cover; sleep and waking the device keep your current view.

**Current hardware target:** Retroid Pocket Nova. Other Android devices have not been verified.

## Install

1. [Download Statix 0.8.14](https://github.com/Disc-Drive/Statix/releases/download/v0.8.14/Statix.apk) on your handheld.
2. Open the APK and allow your browser or file manager to install apps if Android asks.
3. Install Statix, then open it.
4. Browse Recomps, or add your installed emulators from the Emulators page.

**Requires Android 8.0 or newer.** This is a debug-signed preview build, not a Play Store release.

To update, install the newer APK over the existing app. Official updates must use the same signing certificate to preserve app data. If Android reports a signature mismatch, do not uninstall just to bypass it—check which build you downloaded first.

When installing a downloaded game, Android may separately ask you to allow installs from Statix. Some ports also require original game files; check the individual project's instructions.

## Screenshots

| Recomp browsing | Game details |
| --- | --- |
| ![Recomp carousel](docs/images/recomps.jpg) | ![Portrait artwork beside the game's scrollable details](docs/images/details.jpg) |

Screenshots show the native Android interface with preview catalog data. Games, game data, BIOS files, and emulator cores are not bundled with Statix.

## Build the Android app

The native app lives in [`artifacts/modport/android`](artifacts/modport/android). It is not a WebView wrapper and does not need the web prototype or a running server.

With JDK 17, Android SDK 35, and Gradle installed:

```sh
cd artifacts/modport/android
gradle :app:assembleDebug
```

Output: `app/build/outputs/apk/debug/app-debug.apk`.

Run native tests with:

```sh
gradle :app:testDebugUnitTest
```

See [Publishing APK updates](docs/PUBLISHING.md) for the release process. Keep APKs in GitHub Releases, not the source tree.

## Catalogs and projects

Statix uses public catalog information and links back to individual projects:

- [Recompa](https://recompa.app/)
- [Recompedia](https://recompedia.com/platform/android)
- [DroidPorts](https://droidports.com/)
- [Open Ports Games](https://openportsgames.com/en/)

Game builds, artwork, and catalog information belong to their respective creators. Statix is an independent frontend, not an emulator or an official product of those projects.

## Feedback

[Open an issue](https://github.com/Disc-Drive/Statix/issues/new) with your Statix version, device, Android version, and what happened. For a game-specific problem, include the game and selected build.
