package com.uncap.navigator.firebase

import com.uncap.navigator.BuildConfig

data class FirebaseConnectionInfo(
    val firebaseConfigured: Boolean = false,
    val geminiReady: Boolean = false,
    val selectedModel: String = "gemini-2.5-flash",
    val planMode: String = "Spark Free Tier Ready (No VPS Required)",
    val statusLabel: String = "Firebase Not Configured",
    val lastSuccessMs: Long = 0L,
    val quotaInfo: String = "Free tier: add google-services.json + enable Firebase AI Logic",
    val lastError: String = ""
)

object FirebaseInitializer {
    val supportedFreeTierModels = listOf(
        "gemini-2.5-flash",
        "gemini-2.0-flash",
        "gemini-2.0-flash-lite"
    )

    fun isConfigured(): Boolean = BuildConfig.FIREBASE_CONFIG_PRESENT

    fun initialInfo(selectedModel: String = BuildConfig.DEFAULT_GEMINI_MODEL): FirebaseConnectionInfo {
        val model = if (selectedModel in supportedFreeTierModels) selectedModel else supportedFreeTierModels.first()
        return if (isConfigured()) {
            FirebaseConnectionInfo(
                firebaseConfigured = true,
                geminiReady = false,
                selectedModel = model,
                statusLabel = "google-services.json detected — tap Test AI",
                quotaInfo = "Spark / Gemini Developer API Free Tier"
            )
        } else {
            FirebaseConnectionInfo(
                firebaseConfigured = false,
                geminiReady = false,
                selectedModel = model,
                statusLabel = "Local Mode (No google-services.json)",
                quotaInfo = "Add app/google-services.json to enable Firebase AI Logic, Auth, Firestore & App Check",
                lastError = "No Firebase project file bundled in this build."
            )
        }
    }
}

object FirebaseAIService {
    fun testConnection(model: String): FirebaseConnectionInfo {
        val chosen = if (model in FirebaseInitializer.supportedFreeTierModels) model else FirebaseInitializer.supportedFreeTierModels.first()
        return if (FirebaseInitializer.isConfigured()) {
            FirebaseConnectionInfo(
                firebaseConfigured = true,
                geminiReady = false,
                selectedModel = chosen,
                statusLabel = "Attach Firebase AI Logic SDK plugin",
                quotaInfo = "Spark plan compatible ($chosen)",
                lastError = "google-services.json found; add firebase-ai dependency & sync in Android Studio to activate live Gemini calls."
            )
        } else {
            FirebaseConnectionInfo(
                firebaseConfigured = false,
                geminiReady = false,
                selectedModel = chosen,
                statusLabel = "Firebase Offline (Local Mode)",
                quotaInfo = "Free-tier Spark ready — zero VPS or Python server required",
                lastError = "Place google-services.json inside app/ and rebuild to connect live Firebase AI Logic."
            )
        }
    }
}

object FirestoreRepository {
    fun isSyncAvailable(): Boolean = FirebaseInitializer.isConfigured()
}

object RemoteConfigManager {
    const val DEFAULT_MIN_VERSION = "1.1.0"
    const val MAINTENANCE_MODE = false
}

object FirebaseConnectionMonitor {
    fun statusSummary(): String =
        if (FirebaseInitializer.isConfigured()) "Firebase Ready" else "Local Mode (Offline Ready)"
}
