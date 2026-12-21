# Firebase AI Logic Setup (Spark Free Tier)

UNCAP v1.1.0 removes the mandatory local FastAPI server (`http://10.0.2.2:8000`) and prepares the app for **Firebase AI Logic (Gemini Developer API Free Tier)**.

1. Create a Firebase project on the **Spark (free) plan** at https://console.firebase.google.com/.
2. Add Android app with package name `com.uncap.navigator`.
3. Download `google-services.json` and place it at `app/google-services.json` (**never commit it**).
4. Enable **Firebase AI Logic** (Gemini Developer API free tier), **Authentication**, **Cloud Firestore**, **Remote Config**, **App Check**, and **Crashlytics** inside Firebase Console.
5. Deploy `firebase-config/firestore.rules` and `firebase-config/firestore.indexes.json`:
   ```bash
   firebase deploy --only firestore:rules,firestore:indexes
   ```
6. Import `firebase-config/remote-config-template.json` into Remote Config.
7. Rebuild in Android Studio with the `google-services` Gradle plugin and Firebase BoM (`firebase-ai`, `firebase-auth`, `firebase-firestore`, `firebase-config`, `firebase-crashlytics`).
8. **Zero API keys inside the APK:** Firebase AI Logic handles Gemini auth securely via App Check + Firebase project config.
