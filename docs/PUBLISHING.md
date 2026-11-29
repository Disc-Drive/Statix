# Publishing Statix APK updates

Use GitHub Releases for APKs. Do not commit APKs, keystores, or signing passwords to the repository.

## Upload a build

1. Build and check the APK. For an update, use the same signing key as the previous published build and increase Android's `versionCode`.
2. Copy the finished APK to a file named **`Statix.apk`**. Renaming the file does not change its signature.
3. Open [New release](https://github.com/Disc-Drive/Statix/releases/new).
4. Create a tag matching the app version, such as `v0.8.14`, and use **Statix 0.8.14** as the title.
5. Write a short list of changes. State whether it is a debug-signed preview or a production-signed build.
6. Attach `Statix.apk` and a `SHA256SUMS.txt` file. Mark preview builds as pre-releases.
7. Publish the release, then test the APK download while signed out.
8. Update the version and direct download links near the top of `README.md`. Preview releases use version-specific links because GitHub's `/releases/latest` link excludes pre-releases.

The asset must stay named `Statix.apk` for the documented download links to work.

## Checksums

From the folder containing the APK:

```sh
sha256sum Statix.apk > SHA256SUMS.txt
```

The checksum identifies the exact uploaded file. It is separate from the Android signing certificate.

## Signing continuity

The existing preview builds use this public signing-certificate SHA-256 fingerprint:

```text
12ac5f96d82cc098be459b8afe175c8625aa8f7637a1b88f6c45362b293a59f5
```

Confirm updates use the expected certificate before publishing. This fingerprint is public; the signing key itself is private and must never be uploaded to a release or committed to Git.

A new signing key cannot update the existing installation in place. Do not silently replace the signer or tell users to uninstall without explaining the loss of app-private data.

## README images

Keep small, current interface screenshots in `docs/images/`. Use native Android renders or real device captures, not the legacy web prototype. Remove personal information before publishing.
