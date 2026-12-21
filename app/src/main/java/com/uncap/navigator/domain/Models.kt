package com.uncap.navigator.domain

import java.net.URI

enum class AiAction(val wire: String) {
    WAIT("WAIT"),
    CONTINUE("CONTINUE"),
    NEXT("NEXT"),
    COMPLETE("COMPLETE"),
    MANUAL_REVIEW("MANUAL_REVIEW"),
    STOP("STOP"),
    ERROR("ERROR");

    companion object {
        fun fromWire(value: String?): AiAction =
            entries.firstOrNull { it.wire.equals(value?.trim(), ignoreCase = true) } ?: MANUAL_REVIEW
    }
}

enum class WorkflowStatus {
    IDLE,
    RUNNING,
    WAITING_TIMER,
    ANALYZING_AI,
    PAUSED,
    MANUAL_REVIEW,
    COMPLETED,
    FAILED,
    STOPPED
}

data class AiAnalysisResult(
    val pageState: String,
    val timerDetected: Boolean,
    val remainingSeconds: Int,
    val continueAvailable: Boolean,
    val destinationReached: Boolean,
    val confidence: Double,
    val recommendedAction: AiAction,
    val source: String = "local-fixture", // "gemini-live" or "local-fixture" or "local-timer"
    val tokensUsed: Int = 0,
    val note: String = ""
)

data class PageSnapshot(
    val url: String,
    val title: String,
    val visibleText: String,
    val buttonLabels: List<String>,
    val enabledButtons: List<String>,
    val timerText: String = "",
    val hasCaptchaMarker: Boolean = false,
    val hasPasswordField: Boolean = false
)

data class TaskConfig(
    val taskName: String = "Authorized QA Workflow",
    val targetUrl: String = "http://127.0.0.1:8080/step-one.html",
    val destinationUrl: String = "destination.html",
    val finalWaitSeconds: Int = 5, // 3 or 5 seconds
    val maxSteps: Int = 10,
    val maxDurationSeconds: Int = 180,
    val pageTimeoutSeconds: Int = 30,
    val maxRetries: Int = 2,
    val manualConfirm: Boolean = false,
    val useAiAnalysis: Boolean = true
)

object UrlAllowlistValidator {
    fun isAllowedUrl(url: String?, targetBaseUrl: String, destinationHint: String): Boolean {
        if (url.isNullOrBlank()) return false
        val parsed = runCatching { URI(url.trim()) }.getOrNull() ?: return false
        val scheme = parsed.scheme?.lowercase() ?: return false
        val host = parsed.host?.lowercase() ?: return false
        if (scheme == "http" && host !in setOf("127.0.0.1", "localhost", "10.0.2.2")) return false
        if (scheme != "https" && scheme != "http") return false

        val baseHost = runCatching { URI(targetBaseUrl.trim()).host?.lowercase() }.getOrNull()
        val destHost = runCatching {
            if (destinationHint.contains("://")) URI(destinationHint.trim()).host?.lowercase() else null
        }.getOrNull()

        return host == baseHost || (destHost != null && host == destHost)
    }

    fun isDestinationReached(currentUrl: String, destinationHint: String): Boolean {
        val hint = destinationHint.trim().lowercase()
        if (hint.isEmpty()) return false
        return currentUrl.lowercase().contains(hint)
    }
}

object AiActionValidator {
    /**
     * Independently validates Gemini's recommended action before executing anything.
     * Refuses to bypass countdowns, CAPTCHAs, password screens, or disabled buttons.
     */
    fun validate(analysis: AiAnalysisResult, snapshot: PageSnapshot): AiAction {
        if (snapshot.hasCaptchaMarker) return AiAction.MANUAL_REVIEW
        if (snapshot.hasPasswordField) return AiAction.MANUAL_REVIEW
        if (analysis.confidence < 0.4) return AiAction.MANUAL_REVIEW

        return when (analysis.recommendedAction) {
            AiAction.CONTINUE, AiAction.NEXT -> {
                if (analysis.timerDetected && analysis.remainingSeconds > 0) AiAction.WAIT
                else if (snapshot.enabledButtons.any {
                        val l = it.lowercase()
                        l.contains("continue") || l.contains("next") || l.contains("proceed")
                    }
                ) analysis.recommendedAction
                else AiAction.MANUAL_REVIEW
            }
            AiAction.COMPLETE -> if (analysis.destinationReached) AiAction.COMPLETE else AiAction.MANUAL_REVIEW
            AiAction.WAIT, AiAction.MANUAL_REVIEW, AiAction.STOP, AiAction.ERROR -> analysis.recommendedAction
        }
    }
}
