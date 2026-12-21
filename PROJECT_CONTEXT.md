# UNCAP — Project Context

- **App Name:** UNCAP — Intelligent Web Navigation
- **Version:** `1.2.0` (`versionCode = 3`, tag `v1.2.0-beta.1`)
- **Android Package:** `com.uncap.navigator` (minSdk 29, targetSdk 34, Kotlin + Jetpack Compose Material 3 + AndroidX WebKit)
- **Windows App:** `windows/Uncap.Desktop` (.NET 8 WPF + Microsoft WebView2, `win-x64`, Inno Setup 6)
- **Repository:** `https://github.com/steven6565/UNCAP` (private)

## Version History
- `v1.0.0-beta.1` (`0583452`, `versionCode = 1`): Initial Liquid Glass Android app + FastAPI Gemini backend + local 3-step countdown test site.
- `v1.1.0-beta.1` (`f897fb9`, `versionCode = 2`): Removed `http://10.0.2.2:8000` dependency, added Firebase AI Logic / Spark templates, 11-state `WorkflowStateResolver`, Chrome-style multi-tab bar, live IP bar, Liquid Glass V2.
- `v1.2.0-beta.1` (`versionCode = 3`): Added `PersistentTabManager` (zero reloads on tab switch), strictly independent per-tab task state (`tabTasks`), `GeminiConnectionVerifier` honest diagnostics, and native Windows .NET 8 WPF + WebView2 installer & portable ZIP built on GitHub Actions `windows-latest`.

## Security Notes
- No API keys, GitHub tokens, passwords, or private signing keys are committed anywhere in this repository.
- Automated workflows only run on owned/authorized non-monetized QA pages; CAPTCHAs, logins, SSL errors, and monetized shortlinks remain manual.
