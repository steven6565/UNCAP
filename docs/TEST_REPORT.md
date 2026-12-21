# UNCAP v1.2.0 — Test Report (Honest Verification)

Date: 2026-12-21
Tag: `v1.2.0-beta.1`
Android Package: `com.uncap.navigator` (`versionCode = 3`, `versionName = "1.2.0"`)
Build Environment:
- Android: Termux (`aarch64`), Java 21, Gradle 8.9, Android SDK 34, native ARM64 `aapt2`
- Windows: GitHub Actions `windows-latest` (.NET 8 SDK + Inno Setup 6)

## Executed Tests (PASS)
- Android Gradle Clean Compilation (`:app:assembleDebug`): **PASS** (`BUILD SUCCESSFUL in 2m 22s`)
- Android Unit Tests (`:app:testDebugUnitTest`): **PASS** (7/7 tests, 0 failures, 0 errors, 0 skipped)
  - `com.uncap.navigator.UncapUnitTests`: 4/4 PASS
  - `com.uncap.navigator.WorkflowStateTests`: 2/2 PASS
  - `com.uncap.navigator.V120StabilityTests`: 1/1 PASS (confirms `GeminiConnectionVerifier` never reports fake `connected = true`)
- Android Lint (`:app:lintDebug`): **PASS** (0 Errors, 62 Warnings, 1 Information)
- Android APK Signature Verification (`apksigner`): **PASS** (APK Signature Scheme v2, cert SHA-256 `b4db4d125d18a0b80c3f4a9e032798eb6cfb524afbec02272d394a611b3ddd30` — matches v1.0.0 and v1.1.0)
- Secret Scan (Repo & Source ZIP): **PASS** (0 credential/key matches)
- Windows xUnit Tests (`Uncap.Tests`): Executed in GitHub Actions `windows-build.yml` (see release `UNCAP-v1.2.0-Test-Report.txt` for final CI status).

## Not Tested in This Environment (NOT TESTED)
No Android emulator, `adb` device, or physical Windows desktop is attached to this Termux build host:
- Fresh Android install & in-place upgrade from v1.1.0 on physical hardware (e.g., OnePlus Android 15): **NOT TESTED**
- 50x live WebView tab-switch reload verification against local HTTP server with request counter: **NOT TESTED**
- Live scroll position / form state / navigation history preservation on device: **NOT TESTED**
- Concurrent multi-tab task execution & individual cancellation on device: **NOT TESTED**
- Live Gemini API call against configured Firebase project / quota exhaustion: **NOT TESTED** (no production Firebase credentials configured in build host)
- Live countdown accuracy & 3s/5s final wait on device WebView: **NOT TESTED**
- Portrait/landscape rotation, low-memory kill, & renderer crash recovery on device: **NOT TESTED**
- Live Windows 10/11 GUI launch, WebView2 rendering, resizing & SmartScreen prompt: **NOT TESTED**
