# Dartlane

Dartlane is a tiny Android puzzle game, written in Kotlin with Jetpack Compose.

Your data is stored on your device.

The project is a single-activity app on Material 3, with Hilt, Room, and DataStore. Play Billing is wired for a one-time Pro product (`lifetime_full_access`). GA4 and Crashlytics are included; the debug build works without `app/google-services.json`. Ad ID collection stays on. `applicationId` is `com.postpole.dartlane`. minSdk 26, compileSdk and targetSdk 36. versionCode 1, versionName 1.0.0.

This repo was created from Postpole-Apps/android-app-template.

## Build

Requires JDK 21 and the Android SDK (`ANDROID_HOME` or `local.properties` with `sdk.dir`).

```
./gradlew assembleDebug testDebugUnitTest lint
```

Release signing reads `KEYSTORE_BASE64` or `KEYSTORE_FILE`, plus `KEYSTORE_PASSWORD`, `KEY_ALIAS`, and `KEY_PASSWORD` from the environment or `local.properties`. Without them the release build is unsigned.
