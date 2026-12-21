# UNCAP Android Setup Guide (v1.2.0)

## Requirements
- Android 10 (API 29) or newer (tested up to compileSdk/targetSdk 34).
- Android System WebView (up to date from Play Store for `MULTI_PROFILE` support).

## Installing & Upgrading
- Package ID: `com.uncap.navigator`
- `versionCode = 3`, `versionName = "1.2.0"`
- Signed with the same certificate SHA-256 (`b4db4d125d18a0b80c3f4a9e032798eb6cfb524afbec02272d394a611b3ddd30`) as v1.0.0 and v1.1.0 for in-place upgrade without uninstalling.

## Building From Source
```bash
./gradlew :app:testDebugUnitTest :app:assembleDebug :app:lintDebug
```
See [FIREBASE_SETUP.md](FIREBASE_SETUP.md) for optional Spark-tier Firebase AI Logic configuration. The app launches safely in Local Mode without `google-services.json`.
