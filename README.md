# UNCAP — Intelligent Web Navigation (Android & Windows)

**Version:** `1.2.0` (`v1.2.0-beta.1`, Android `versionCode = 3`)
**Android Package:** `com.uncap.navigator` | **Windows:** 64-bit `.NET 8 WPF + Microsoft Edge WebView2` (`win-x64`)
**Theme:** Midnight Blue `#030712` + Electric Blue `#3478FF` + Cyan `#00D9FF` (Liquid Glass V2)

Cross-platform AI-assisted browser workflow application strictly for **owned and explicitly authorized websites** and non-monetized QA test environments.

---

## Downloads (`v1.2.0-beta.1` Pre-Release)

| Platform | File | Direct Download |
| --- | --- | --- |
| **Windows 10/11 (Installer)** | `UNCAP-v1.2.0-Windows-Setup.exe` | [Download Installer EXE](https://github.com/steven6565/UNCAP/releases/download/v1.2.0-beta.1/UNCAP-v1.2.0-Windows-Setup.exe) |
| **Windows 10/11 (Portable)** | `UNCAP-v1.2.0-Windows-Portable.zip` | [Download Portable ZIP](https://github.com/steven6565/UNCAP/releases/download/v1.2.0-beta.1/UNCAP-v1.2.0-Windows-Portable.zip) |
| **Android 10+ (APK)** | `UNCAP-v1.2.0-Android.apk` | [Download Android APK](https://github.com/steven6565/UNCAP/releases/download/v1.2.0-beta.1/UNCAP-v1.2.0-Android.apk) |
| **Complete Source** | `UNCAP-v1.2.0-Source.zip` | [Download Source ZIP](https://github.com/steven6565/UNCAP/releases/download/v1.2.0-beta.1/UNCAP-v1.2.0-Source.zip) |
| **Test Report** | `UNCAP-v1.2.0-Test-Report.txt` | [View Test Report](https://github.com/steven6565/UNCAP/releases/download/v1.2.0-beta.1/UNCAP-v1.2.0-Test-Report.txt) |
| **SHA-256 Checksums** | `SHA256SUMS.txt` | [View SHA256SUMS.txt](https://github.com/steven6565/UNCAP/releases/download/v1.2.0-beta.1/SHA256SUMS.txt) |

**Release Page:** https://github.com/steven6565/UNCAP/releases/tag/v1.2.0-beta.1

> **Windows SmartScreen Notice:** The Windows `.exe` installer and portable executable are built natively on GitHub Actions `windows-latest` without a commercial EV/OV code-signing certificate. SmartScreen may warn before launching — verify the file SHA-256 hash against `SHA256SUMS.txt` first.

---

## Features

### Windows Desktop (`windows/`)
- Native **64-bit .NET 8 WPF + Microsoft Edge WebView2** application (`win-x64`, self-contained — no separate .NET install required).
- **Persistent Multi-Tab Pool:** Switching tabs toggles `Visibility.Visible` / `Visibility.Collapsed` instead of destroying controls, keeping pages loaded with **zero reloads on tab switch**.
- **Per-Tab Isolated Profiles:** Each tab creates its own WebView2 user-data directory under `%LOCALAPPDATA%\UNCAP\Profiles\<tabId>`.
- **Full Dark & Clean Light Themes:** Switches all bars (`TopTabBar`, `AddressBar`, `SessionBar`, `BottomStatusBar`), address box, and tab pills cleanly.
- **Session Diagnostics Strip & Modal:** Displays active tab `#`, profile ID, live WebView2 runtime version, navigation count, workflow state, pool size, and `GEMINI_API_KEY` env-var status (never hardcoded).
- **Controls & Shortcuts:** `+ Tab` (`Ctrl+T`), Close Tab (`Ctrl+W`), Reload (`Ctrl+R` / `F5`), Focus URL (`Ctrl+L`), Stop (`■`), Pause/Resume per tab, Close All, History viewer, and live GitHub Release update checker.
- **Safe URL Handling:** `UrlHelper.Normalize` enforces `http://` / `https://` and blocks `javascript:` URLs.
- **Missing Runtime Guidance:** Detects `WebView2RuntimeNotFoundException` and directs users to Microsoft's official WebView2 Runtime installer.

### Android (`app/`)
- Kotlin, Jetpack Compose Material 3, AndroidX WebKit `WebView`, Room, DataStore, Keystore vault, and Firebase AI Logic / Spark templates.
- **`PersistentTabManager`:** Keeps `WebView` instances alive across tab switches and screen navigation inside a persistent `FrameLayout`.
- **Independent Per-Tab Tasks:** Separate `tabTasks` state per tab with Pause/Resume/Stop controls; ordinary browsing tabs do not trigger intrusive `MANUAL_REVIEW` popups.
- **Honest Gemini Diagnostics:** `GeminiConnectionVerifier` never reports `CONNECTED` unless a live request succeeds.
- **In-Place Upgrade Compatible:** Preserves package ID `com.uncap.navigator` and RSA 2048 signing certificate SHA-256 `b4db4d125d18a0b80c3f4a9e032798eb6cfb524afbec02272d394a611b3ddd30`.

### Optional Reference Backend & Test Site
- **`backend/`:** Reference FastAPI service using the official `google-genai` SDK (optional; not required for local operation).
- **`test-website/`:** Non-monetized 3-step countdown workflow site (`10s → Continue → 5s → Next → Destination`).

---

## Quick Build Commands

### Windows (`windows-latest` / Windows 10–11)
```powershell
dotnet test windows\Uncap.Tests\Uncap.Tests.csproj -c Release
dotnet publish windows\Uncap.Desktop\Uncap.Desktop.csproj -c Release -r win-x64 --self-contained true -o windows\publish
& "C:\Program Files (x86)\Inno Setup 6\ISCC.exe" windows\Installer\uncap_setup.iss
```

### Android
```bash
./gradlew :app:testDebugUnitTest :app:assembleDebug :app:lintDebug
```

---

## Security & Scope
- Strictly for **owned or explicitly authorized websites** and non-monetized QA workflows. Does not bypass CAPTCHAs, SSL errors, login walls, or monetized shortlinks.
- Zero API keys, tokens, passwords, or private signing keys are stored in the repository or compiled binaries.

## Documentation
- [docs/WINDOWS_SETUP.md](docs/WINDOWS_SETUP.md)
- [docs/ANDROID_SETUP.md](docs/ANDROID_SETUP.md)
- [docs/FIREBASE_SETUP.md](docs/FIREBASE_SETUP.md)
- [docs/GEMINI_SETUP.md](docs/GEMINI_SETUP.md)
- [docs/TEST_REPORT.md](docs/TEST_REPORT.md)
- [docs/TROUBLESHOOTING.md](docs/TROUBLESHOOTING.md)
- [CHANGELOG.md](CHANGELOG.md)
- [PROJECT_CONTEXT.md](PROJECT_CONTEXT.md)
