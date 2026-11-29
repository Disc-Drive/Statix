<p align="center">
  <img src="docs/images/statix-mark.svg" width="88" height="88" alt="Statix logo">
</p>

<h1 align="center">Statix</h1>

<p align="center"><strong>Recomps for Android handhelds.</strong></p>
<p align="center">Browse recomp catalogs, download new releases, and launch your installed games.</p>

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

## Made for handhelds

- **Recomp catalogs.** Browse multiple catalogs, search by game or platform, and choose between available builds without duplicate game cards.
- **Cover-first navigation.** Large portrait artwork, a centered game title, and sideways browsing with touch or a controller.
- **Your installed games.** Home keeps playable games together. Select a card to launch; installed titles are also marked in the catalog.
- **Downloads and installation.** Download APKs from project releases and continue into Android's installer.
- **Keep your preferences.** Favorites, saved sorting, dark and light appearances, and dashboard options.

L1 and R1 switch between pages.

**Currently tested hardware:** Retroid Pocket Nova. Other Android devices have not been tested.

## Install

1. [Download Statix 0.8.14](https://github.com/Disc-Drive/Statix/releases/download/v0.8.14/Statix.apk) on your android handheld.
2. Open the APK and allow your browser or file manager to install apps if Android asks.
3. Install Statix
4. Open Recomps to browse the catalog and choose a game.

**Requires Android 8.0 or newer.** This is a debug-signed preview build, not a Play Store release.

To update, install the newer APK over the existing app. Official updates must use the same signing certificate to preserve app data. If Android reports a signature mismatch, do not uninstall just to bypass it. Check which build you downloaded first.

When installing a downloaded game, Android may separately ask you to allow installs from Statix. Some recomps also require original game files; check the individual project's instructions.

## Screenshots

| Recomp browsing | Game details |
| --- | --- |
| ![Recomp carousel](docs/images/recomps.jpg) | ![Portrait artwork](docs/images/details.jpg) |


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


Game builds, artwork, and catalog information belong to their respective creators. Statix is an independent recomp frontend.

## Feedback

[Open an issue](https://github.com/Disc-Drive/Statix/issues/new) with your Statix version, device, Android version, and what happened. For a game-specific problem, include the game and selected build.
