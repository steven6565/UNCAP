# UNCAP v1.2.0 — Test Report (Honest Verification)

Date: 2026-12-21
Tag: `v1.2.0-beta.1`
Android Package: `com.uncap.navigator` (`versionCode = 3`, `versionName = "1.2.0"`)
Windows App: `UNCAP.exe` (64-bit `.NET 8 WPF + Microsoft Edge WebView2`, `win-x64`)

## Executed Tests (PASS)
- **Android Build (`:app:assembleDebug`, Termux `aarch64`):** **PASS** (`BUILD SUCCESSFUL in 2m 22s`, 56,510,063 bytes)
- **Android Unit Tests (`:app:testDebugUnitTest`):** **PASS** (7/7 passed: `UncapUnitTests` 4, `WorkflowStateTests` 2, `V120StabilityTests` 1)
- **Android Lint (`:app:lintDebug`):** **PASS** (0 Errors, 62 Warnings, 1 Information)
- **Android APK Signature (`apksigner`):** **PASS** (APK Signature Scheme v2, cert SHA-256 `b4db4d125d18a0b80c3f4a9e032798eb6cfb524afbec02272d394a611b3ddd30` — matches v1.0.0 & v1.1.0)
- **Windows xUnit Tests (`Uncap.Tests`, GitHub Actions `windows-latest` run `50744591412`):** **PASS** (`Failed: 0, Passed: 3, Skipped: 0, Total: 3, Duration: 22 ms`)
- **Windows Portable Publish (`dotnet publish -c Release -r win-x64 --self-contained true`):** **PASS** (`UNCAP-v1.2.0-Windows-Portable.zip`, 72,813,041 bytes)
- **Windows Inno Setup Installer (`ISCC.exe`):** **PASS** (`Successful compile (29.250 sec)`, `UNCAP-v1.2.0-Windows-Setup.exe`, 51,573,889 bytes)
- **Windows PE Header (`MZ`) & SHA-256 Verification:** **PASS**
- **Secret Scan (Repo & Source ZIP):** **PASS** (0 matches)

## Not Tested in This Environment (NOT TESTED)
No Android emulator, `adb` device, or physical Windows 10/11 GUI desktop is attached to this Termux build host:
- Fresh Android install & in-place upgrade over v1.1.0 on physical hardware: **NOT TESTED**
- 50x live WebView tab-switch zero-reload verification against local HTTP request counter: **NOT TESTED**
- Live scroll position, form state & history preservation on device WebView: **NOT TESTED**
- Concurrent multi-tab task execution & individual task cancellation on device: **NOT TESTED**
- Live Gemini / Firebase AI Logic request & quota exhaustion: **NOT TESTED**
- Live countdown accuracy & 3s/5s final wait on device WebView: **NOT TESTED**
- Portrait/landscape rotation, low-memory kill & renderer recovery on device: **NOT TESTED**
- Live Windows 10/11 GUI launch, resizing, SmartScreen prompt & WebView2 tab-switch test: **NOT TESTED**
