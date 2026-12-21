# UNCAP — Intelligent Web Navigation (Android & Windows)

**Version:** `1.2.0` (`versionCode = 3`) | **Android Package:** `com.uncap.navigator` | **Theme:** Midnight Blue `#030712` + Electric Blue `#3478FF` + Cyan `#00D9FF` (Liquid Glass V2)

Cross-platform AI-assisted browser workflow application strictly for **owned and explicitly authorized websites** and non-monetized QA test environments.

## Platforms
- **Android (`app/`):** Kotlin, Jetpack Compose Material 3, AndroidX WebKit `WebView`, Room, DataStore, Keystore vault, Firebase AI Logic / Spark templates. Persistent tab pool (`PersistentTabManager`) preserves scroll position, history, and tasks with zero reloads when switching tabs.
- **Windows (`windows/`):** Native .NET 8 WPF + Microsoft Edge WebView2 (`win-x64`) desktop application with persistent per-tab `WebView2` pool, per-tab user-data directories, keyboard shortcuts, Dark/Light theme, diagnostics dialog, and Inno Setup installer.
- **Optional Backend (`backend/`):** Reference FastAPI service using the official `google-genai` SDK (no longer required for Android local operation).
- **Test Website (`test-website/`):** Built-in non-monetized 3-step countdown workflow site (`10s → Continue → 5s → Next → Destination`).

## Documentation
- [docs/ANDROID_SETUP.md](docs/ANDROID_SETUP.md)
- [docs/WINDOWS_SETUP.md](docs/WINDOWS_SETUP.md)
- [docs/FIREBASE_SETUP.md](docs/FIREBASE_SETUP.md)
- [docs/GEMINI_SETUP.md](docs/GEMINI_SETUP.md)
- [docs/TROUBLESHOOTING.md](docs/TROUBLESHOOTING.md)
- [docs/UPDATE_GUIDE.md](docs/UPDATE_GUIDE.md)
- [PROJECT_CONTEXT.md](PROJECT_CONTEXT.md)
