# Changelog

## v1.0.0-beta.1 — 2026-12-21
- Initial release of **UNCAP — Intelligent Web Navigation** (`com.uncap.navigator`).
- Liquid Glass Midnight Black (`#050810`) + Electric Blue (`#387BFF`) Jetpack Compose Material 3 UI.
- Integrated `WebView` workflow runner with local countdown engine (`CountdownParser`, `StuckTimerTracker`), strict action validator (`AiActionValidator`), domain allowlist, sanitizer, Room history/templates, Keystore vault, and built-in `127.0.0.1` 3-step test website.
- Complete FastAPI backend (`backend/`) using official `google-genai` SDK with local fixture mode, rate limits, auth token header, Dockerfile, and tests.
