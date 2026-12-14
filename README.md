# BitVault for Android

A share-target client for [bitvault](https://github.com/overcuriousity/bitvault), the self-hosted
pastebin, file drop and URL shortener. Share text or files from any app to your own bitvault
server; Secret pastes are sealed on the phone in bitvault's BVC format (alg 2), so the server
never sees their contents or password. The home box opens a paste when you type its three words
(or paste its link) and creates a paste from anything else you type.

No Google Play Services, no Firebase, no analytics, no crash reporter.

## Requirements

- bitvault **2026.12.2** or newer to open pastes; creating works from **2026.12.1**.
- The server is reached over https with a publicly trusted certificate, or over plain http to a local
  address (LAN, `.local`, localhost) after enabling that in the app's settings.
- Android 8.0 (API 26) or newer.

## Building

Needs the Android SDK (platform 37; the app targets 35) in `local.properties` (`sdk.dir=…`) or
`ANDROID_HOME`, and a JDK 17 or newer to run Gradle (CI uses Temurin 25).

```sh
./gradlew :app:assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
./gradlew ktlintCheck lintDebug testDebugUnitTest assembleRelease   # what CI runs
```

`assembleRelease` yields an unsigned APK unless all four signing variables are set:
`BITVAULT_KEYSTORE` (path to the keystore), `BITVAULT_KEYSTORE_PASSWORD`, `BITVAULT_KEY_ALIAS` and
`BITVAULT_KEY_PASSWORD`. `./gradlew ktlintFormat` fixes formatting.

`BITVAULT_WRITE_FIXTURES=1 ./gradlew :app:testDebugUnitTest --tests '*writes_kotlin_fixture*'`
writes `app/build/kotlin-alg2.json`, containers sealed by this app, for bitvault's interop tests.

## Releasing

One-time setup by the owner:

1. Create the GitHub repository and push this one to it.
2. Generate the release keystore, and keep it and its passwords safe (losing the key means users
   cannot update the app):
   `keytool -genkeypair -v -keystore bitvault-release.jks -alias bitvault -keyalg RSA -keysize 4096 -validity 10000`
3. Add four repository secrets: `KEYSTORE_B64` (`base64 -w0 bitvault-release.jks`),
   `KEYSTORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD`.

For each release:

1. Set `bitvault.versionName` and raise `bitvault.versionCode` in `gradle.properties`.
2. Add a `## [<version>]` section to `CHANGELOG.md`; it becomes the release notes.
3. Commit, then push the tag: `git tag v<version> && git push origin v<version>`.

`release.yml` checks that the tag matches `versionName`, builds and signs the APK, runs
`apksigner verify`, and attaches `bitvault-<version>.apk` and `SHA256SUMS` to the GitHub release.

## Licence

GPL-3.0-only, as bitvault. See `LICENSE`.
