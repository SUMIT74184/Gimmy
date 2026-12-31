# Gimmy

Gimmy is a native Android player for music you own or have permission to use. It combines the device music library with audio files and folders selected through Android's file picker.

- Browse, search, favourite and organize tracks into playlists.
- Play through the in-app queue, system media controls and headphones.
- Create optional AAC or Opus copies and manage their storage with a configurable quota.
- Use the system, light, dark or AMOLED appearance with an accent colour you choose.
- Sign in with an email address or Google to keep favourites, playlists and history on every phone. Your music files stay on the device.
- Open the sidebar for your account, settings and storage.

## Build

Use JDK 17, Android SDK Platform 36 and Build Tools 35.0.0. Set `ANDROID_HOME` to your Android SDK directory or let Android Studio write a local SDK path.

```shell
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
./gradlew :app:connectedDebugAndroidTest
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`. Gimmy targets Android 8.0 and later. Opus compression requires Android 10 or later and a compatible device encoder. Conversion keeps the original and stores smaller copies privately. Track metadata and supported artwork remain visible in Gimmy's library. Metadata and artwork are catalogued alongside the copies and may be absent when the compressed container is opened separately.

## Accounts

Sign-in and sync need a Supabase project. Follow [supabase/README.md](supabase/README.md) and add the project's URL and publishable key to `local.properties`. Without them, the app builds with no sign-in and keeps everything on the device.

## GitHub distribution

The Android workflow builds, tests and uploads a debug APK. The release workflow creates a draft release for an existing version tag that matches the app version. Set up the `release` GitHub environment with `GIMMY_KEYSTORE_BASE64`, `GIMMY_STORE_PASSWORD`, `GIMMY_KEY_ALIAS` and `GIMMY_KEY_PASSWORD` before running it. Use the same owner-controlled signing key for updates.

See [Architecture](ARCHITECTURE.md), [Roadmap](ROADMAP.md), [Testing](TESTING.md), [Privacy](PRIVACY.md) and [Security](SECURITY.md). The repository owner will choose the licence before distribution.
