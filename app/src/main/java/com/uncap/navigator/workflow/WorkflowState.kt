package com.uncap.navigator.workflow

/**
 * Single consistent 11-state workflow machine eliminating conflicting WAIT / MANUAL_REVIEW states.
 */
enum class UncapWorkflowState(val label: String) {
    INITIALIZING("INITIALIZING"),
    LOADING("LOADING"),
    ANALYZING("ANALYZING"),
    WAITING("WAITING"),
    READY("READY"),
    NAVIGATING("NAVIGATING"),
    DESTINATION_REACHED("DESTINATION_REACHED"),
    COMPLETED("COMPLETED"),
    MANUAL_REVIEW("MANUAL_REVIEW"),
    FAILED("FAILED"),
    STOPPED("STOPPED")
}

object NavigationButtonMatcher {
    private val approvedPatterns = listOf(
        "go to destination",
        "continue",
        "next",
        "proceed"
    )

    fun findApprovedButton(enabledButtons: List<String>): String? {
        for (pattern in approvedPatterns) {
            enabledButtons.firstOrNull { it.lowercase().contains(pattern) }?.let { return it }
        }
        return null
    }
}

data class TransitionDecision(
    val nextState: UncapWorkflowState,
    val reason: String,
    val buttonToClick: String? = null,
    val remainingSeconds: Int = 0
)

object WorkflowStateResolver {
    fun resolve(
        url: String,
        destinationHint: String,
        hasCaptcha: Boolean,
        hasPasswordField: Boolean,
        timerSeconds: Int?,
        timerStuck: Boolean,
        enabledButtons: List<String>,
        allowedDomain: Boolean
    ): TransitionDecision {
        if (!allowedDomain) {
            return TransitionDecision(UncapWorkflowState.MANUAL_REVIEW, "Unexpected redirect outside approved domain")
        }
        if (hasCaptcha) {
            return TransitionDecision(UncapWorkflowState.MANUAL_REVIEW, "CAPTCHA / verification detected — complete manually")
        }
        if (hasPasswordField) {
            return TransitionDecision(UncapWorkflowState.MANUAL_REVIEW, "Login/password screen detected — sign in manually")
        }
        if (destinationHint.isNotBlank() && url.lowercase().contains(destinationHint.trim().lowercase())) {
            return TransitionDecision(UncapWorkflowState.DESTINATION_REACHED, "Destination URL reached")
        }
        if (timerStuck) {
            return TransitionDecision(UncapWorkflowState.MANUAL_REVIEW, "Countdown appears stuck — manual review needed")
        }
        if (timerSeconds != null && timerSeconds > 0) {
            return TransitionDecision(UncapWorkflowState.WAITING, "Waiting for website countdown (${timerSeconds}s)", remainingSeconds = timerSeconds)
        }
        val btn = NavigationButtonMatcher.findApprovedButton(enabledButtons)
        return if (btn != null) {
            TransitionDecision(UncapWorkflowState.READY, "Approved button '$btn' is visible and enabled", buttonToClick = btn)
        } else {
            TransitionDecision(UncapWorkflowState.MANUAL_REVIEW, "No enabled Continue / Next / Go to Destination button found")
        }
    }
}
