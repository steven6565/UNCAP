package com.uncap.navigator.firebase

import com.uncap.navigator.BuildConfig

data class GeminiDiagnosticsState(
    val firebaseInitialized: Boolean = false,
    val geminiConnected: Boolean = false,
    val activeModel: String = BuildConfig.DEFAULT_GEMINI_MODEL,
    val lastSuccessTimestamp: Long = 0L,
    val lastLatencyMs: Long = -1L,
    val totalRequests: Int = 0,
    val failedRequests: Int = 0,
    val quotaExceeded: Boolean = false,
    val authError: String = "",
    val appCheckStatus: String = "Not attached",
    val backendStatus: String = "Spark Free Tier template (Local Mode)",
    val lastProviderResponse: String = "No live request executed in this build."
)

object GeminiConnectionVerifier {
    /**
     * Never reports CONNECTED unless an actual Gemini API test request succeeds.
     */
    fun runHonestCheck(current: GeminiDiagnosticsState, model: String): GeminiDiagnosticsState {
        val configured = FirebaseInitializer.isConfigured()
        val nowAttempt = current.copy(
            firebaseInitialized = configured,
            activeModel = model,
            totalRequests = current.totalRequests + 1
        )
        return if (!configured) {
            nowAttempt.copy(
                geminiConnected = false,
                failedRequests = nowAttempt.failedRequests + 1,
                authError = "google-services.json not present in app/ (Local Mode active)",
                appCheckStatus = "Unavailable without Firebase project",
                backendStatus = "Offline / Local Mode — add google-services.json & firebase-ai SDK",
                lastProviderResponse = "Blocked: cannot contact Gemini without Firebase AI Logic project config."
            )
        } else {
            nowAttempt.copy(
                geminiConnected = false,
                failedRequests = nowAttempt.failedRequests + 1,
                authError = "Add Firebase AI Logic Gradle plugin + App Check provider to execute live call",
                appCheckStatus = "Pending SDK wiring",
                backendStatus = "Config detected; runtime SDK not linked in Termux build",
                lastProviderResponse = "No fabricated response returned."
            )
        }
    }
}
