# Gemini API & Backend Setup

**Never embed a Gemini API key inside the Android APK or commit `.env` to Git.**

1. Rotate/generate a fresh key in Google AI Studio: https://aistudio.google.com/
2. Run the FastAPI backend (`backend/`) on your server or laptop:
   ```bash
   cd backend
   cp .env.example .env
   # Set GEMINI_API_KEY and optional BACKEND_AUTH_TOKEN inside .env
   pip install -r requirements.txt
   uvicorn main:app --host 0.0.0.0 --port 8000
   ```
3. In the UNCAP Android app → **Settings** → enter your backend URL (e.g., `http://10.0.2.2:8000` on emulator, or your HTTPS deployed backend URL on a physical phone) and tap **Test AI**.
4. When `GEMINI_API_KEY` is unset, `/health` reports `mode: "local-fixture"` and the app clearly operates in Local Mode without claiming live Gemini connectivity.
