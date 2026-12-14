# BitVault for Android

A share-target client for [bitvault](https://github.com/overcuriousity/bitvault), the self-hosted
pastebin, file drop and URL shortener. Share text or files from any app to your own bitvault
server; Secret pastes are sealed on the phone in bitvault's BVC format (alg 2), so the server
never sees their contents or password.

No Google Play Services, no Firebase, no analytics, no crash reporter.

## Server

Needs bitvault **2026.12.1** or newer (client-sealed Secret pastes and `GET /api/v1/config`).

## Build

Requires the Android SDK (platform 37; the app targets 35) in `local.properties` (`sdk.dir=…`) or `ANDROID_HOME`, and a
JDK 17 or newer to run Gradle.

```sh
./gradlew :app:assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:testDebugUnitTest    # unit tests, including bitvault's crypto fixtures
```

`BITVAULT_WRITE_FIXTURES=1 ./gradlew :app:testDebugUnitTest --tests '*writes_kotlin_fixture*'`
writes `app/build/kotlin-alg2.json`, containers sealed by this app, for bitvault's interop tests.

## Licence

GPL-3.0-only, as bitvault. See `LICENSE`.
