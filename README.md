# UNCAP — Intelligent Web Navigation

**Version:** `1.0.0` (`versionCode = 1`) | **Package:** `com.uncap.navigator` | **Theme:** Midnight Black `#050810` + Electric Blue `#387BFF` (Liquid Glass)

AI-assisted Android browser workflow application strictly for **owned and explicitly authorized websites** and non-monetized QA test environments.

## Highlights
- Liquid Glass Midnight Black + Electric Blue Compose Material 3 UI with animated unlocking Splash Screen, glowing AI Analysis Orb, animated Countdown Ring, and floating 5-tab navigation (`Home`, `Tasks`, `Browser`, `History`, `Settings`).
- **Gemini AI Integration via Secure FastAPI Backend (`backend/`):** Zero API keys embedded inside the APK! Uses official `google-genai` SDK with strict JSON validation, rate limiting, token counters, and clearly labeled `local-fixture` demo mode when `GEMINI_API_KEY` is unset.
- **Safety First:** Respects real countdown timers locally (never calls Gemini every second), validates every AI action via `AiActionValidator`, strips secrets/cookies/prompt-injection via `InputSanitizer`, enforces domain allowlists, cancels SSL errors, and pauses for manual review on CAPTCHAs or login forms.
- **Built-In Non-Monetized Local Test Site (`test-website/` + `LocalTestSiteServer`):** One-tap test of the full `10s → Continue → 5s → Next → destination (3s/5s wait)` workflow directly on-device.

## Quick Start
```bash
# Android APK
gradle :app:testDebugUnitTest :app:assembleDebug :app:lintDebug

# FastAPI Gemini Backend
cd backend
cp .env.example .env  # add your GEMINI_API_KEY on the server only
pip install -r requirements.txt
uvicorn main:app --host 0.0.0.0 --port 8000
```

See [docs/GEMINI_SETUP.md](docs/GEMINI_SETUP.md) for secure Gemini configuration.
