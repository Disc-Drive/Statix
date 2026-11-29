# Contributing to Statix

Statix's primary focus is browsing, downloading, and launching recomps on Android
handhelds. Keep public descriptions and feature summaries centered on that.

## Project layout

- `app/`: Android application code, resources, and native tests
- `gradle/`, `gradlew`, `gradlew.bat`: pinned Gradle wrapper
- `tools/`: artwork-review utilities and the archive regression harness
- `docs/`: screenshots, build notes, and publishing instructions

Use JDK 17 and the included wrapper. Before submitting a change, run:

```sh
./gradlew :app:assembleDebug :app:testDebugUnitTest
```

See [Build notes](docs/BUILDING.md) for optional real-catalog fixtures.

Keep these compatibility rules:

- Preserve the application ID, existing on-device data, and signing continuity.
- Use English titles and artwork matched to the original game, platform, and edition.
- Show complete portrait covers without cropping.
- Preserve saved sorting and active-task state, including sleep/wake behavior.
- Keep controller navigation responsive and lists recycled.

Do not commit APKs, local SDK paths, signing keys, build output, or IDE metadata.
Published APKs belong in GitHub Releases.
