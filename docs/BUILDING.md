# Building Statix

Statix is a standalone native Android application. The repository root is the
Gradle project; `app/` is its Android application module.

## Requirements

- JDK 17
- Android SDK 35
- An internet connection for the first dependency download

Gradle 8.14.2 is pinned by the included wrapper. Its distribution checksum is
verified when downloaded. You do not need a separate Gradle installation.

Open the repository in Android Studio, or configure `ANDROID_HOME` to point at
your Android SDK and run:

```sh
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

On Windows, use `gradlew.bat` instead of `./gradlew`.

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

## Identity and updates

The project is named Statix and the launcher icon resource is `ic_statix`.
The existing application ID and Java namespace remain `app.modport` deliberately:
changing an installed application's identity would create a separate app instead
of updating it. Existing component names, preferences, library files, and
download receipts remain compatible.

Debug builds made on another computer normally use that computer's debug key.
They cannot update the published preview APK unless signed with the original
certificate. Continuous-integration builds are verification builds, not official
APK updates. Never publish a differently signed build as an in-place update.
See [Publishing APK updates](PUBLISHING.md).

## Tests

The normal test run is self-contained. UI tests generate small offline portrait
fixtures; they do not require a private catalog snapshot or download game artwork.
Their rendered previews are written to `app/build/native-previews/`.

Additional real-catalog checks run when a reviewed snapshot and its associated
artwork/source fixtures are supplied:

```sh
./gradlew :app:testDebugUnitTest -PcatalogFixture=/absolute/path/to/recomp-index.json
```

Those optional integration checks are explicitly skipped when no snapshot is
available; the ordinary unit and native UI tests still run.

The standalone archive-inspection regression harness can also be run with JDK 17:

```sh
mkdir -p build/archive-tests
javac -d build/archive-tests app/src/main/java/app/modport/ArchiveInspector.java tools/tests/ArchiveInspectorTest.java
java -cp build/archive-tests app.modport.ArchiveInspectorTest
```
