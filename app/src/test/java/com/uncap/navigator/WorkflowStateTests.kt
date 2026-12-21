package com.uncap.navigator

import com.uncap.navigator.workflow.NavigationButtonMatcher
import com.uncap.navigator.workflow.UncapWorkflowState
import com.uncap.navigator.workflow.WorkflowStateResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WorkflowStateTests {

    @Test
    fun singleStateMachineSeparatesWaitingAndManualReview() {
        val waiting = WorkflowStateResolver.resolve(
            url = "http://127.0.0.1/step-one.html",
            destinationHint = "destination.html",
            hasCaptcha = false,
            hasPasswordField = false,
            timerSeconds = 8,
            timerStuck = false,
            enabledButtons = emptyList(),
            allowedDomain = true
        )
        assertEquals(UncapWorkflowState.WAITING, waiting.nextState)
        assertEquals(8, waiting.remainingSeconds)

        val ready = WorkflowStateResolver.resolve(
            url = "http://127.0.0.1/step-one.html",
            destinationHint = "destination.html",
            hasCaptcha = false,
            hasPasswordField = false,
            timerSeconds = 0,
            timerStuck = false,
            enabledButtons = listOf("Go to Destination"),
            allowedDomain = true
        )
        assertEquals(UncapWorkflowState.READY, ready.nextState)
        assertEquals("Go to Destination", ready.buttonToClick)

        val dest = WorkflowStateResolver.resolve(
            url = "http://127.0.0.1/destination.html",
            destinationHint = "destination.html",
            hasCaptcha = false,
            hasPasswordField = false,
            timerSeconds = null,
            timerStuck = false,
            enabledButtons = emptyList(),
            allowedDomain = true
        )
        assertEquals(UncapWorkflowState.DESTINATION_REACHED, dest.nextState)

        val stuck = WorkflowStateResolver.resolve(
            url = "http://127.0.0.1/stuck.html",
            destinationHint = "destination.html",
            hasCaptcha = false,
            hasPasswordField = false,
            timerSeconds = 9,
            timerStuck = true,
            enabledButtons = emptyList(),
            allowedDomain = true
        )
        assertEquals(UncapWorkflowState.MANUAL_REVIEW, stuck.nextState)
    }

    @Test
    fun matcherRecognizesApprovedButtonsOnly() {
        assertEquals("Continue", NavigationButtonMatcher.findApprovedButton(listOf("Share", "Continue")))
        assertEquals("Next", NavigationButtonMatcher.findApprovedButton(listOf("Next")))
        assertNull(NavigationButtonMatcher.findApprovedButton(listOf("Subscribe", "Open Ad")))
    }
}
