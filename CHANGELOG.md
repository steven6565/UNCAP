# Changelog

## v1.1.0-beta.1 — 2026-12-21
- **Removed Local FastAPI Production Dependency (`http://10.0.2.2:8000`):** Migrated AI control center to Firebase AI Logic / Spark free-tier architecture (`firebase/` modules + `firebase-config/` rules/indexes/Remote Config template + `docs/FIREBASE_SETUP.md`). Launches cleanly in Local Mode without `google-services.json`. Free-tier models: `gemini-2.5-flash`, `gemini-2.0-flash`, `gemini-2.0-flash-lite`.
- **Single Consistent 11-State Workflow Machine (`WorkflowStateResolver`):** Eliminated conflicting `WAIT` / `MANUAL_REVIEW` states, deduplicated event logging, added `Go to Destination` button matching, and surfaced explicit reasons whenever `MANUAL_REVIEW` is genuinely needed.
- **Chrome-Style Multi-Tab Workspace + Independent Profiles:** One full-size webpage visible at a time, horizontally scrollable top tab bar (`#N`, status dot, title, close `×`, `+`, Close All, Restore Session, reorder arrows, Full-Screen), and guarded `androidx.webkit.ProfileStore` isolation (`MULTI_PROFILE` checked honestly).
- **Live IP & Device Information Bar:** Verified public IP (`ipwho.is` / `ipinfo.io`), country flag, latency ms, compatibility preset, actual WebView engine, honest shared-IP disclosure, and expandable Diagnostics panel.
- **Liquid Glass UI V2:** Updated palette (`#030712`, `#101B33`, `#3478FF`, `#00D9FF`, `#20E6A2`, `#FFB547`, `#FF425F`) and 3s/5s/Custom final wait Task Configuration.
- Bumped `versionCode = 2`, `versionName = "1.1.0"` with preserved signing key for seamless upgrade over v1.0.0.

## v1.0.0-beta.1 — 2026-12-21
- Initial release of **UNCAP — Intelligent Web Navigation** (`com.uncap.navigator`).
- Liquid Glass Midnight Black (`#050810`) + Electric Blue (`#387BFF`) Jetpack Compose Material 3 UI.
- Integrated `WebView` workflow runner with local countdown engine (`CountdownParser`, `StuckTimerTracker`), strict action validator (`AiActionValidator`), domain allowlist, sanitizer, Room history/templates, Keystore vault, and built-in `127.0.0.1` 3-step test website.
- Complete FastAPI backend (`backend/`) using official `google-genai` SDK with local fixture mode, rate limits, auth token header, Dockerfile, and tests.
