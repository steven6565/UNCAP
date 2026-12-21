package com.uncap.navigator

import com.uncap.navigator.firebase.GeminiConnectionVerifier
import com.uncap.navigator.firebase.GeminiDiagnosticsState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V120StabilityTests {
    @Test
    fun geminiVerifierNeverFakesConnectedWithoutFirebaseConfig() {
        val result = GeminiConnectionVerifier.runHonestCheck(GeminiDiagnosticsState(), "gemini-2.5-flash")
        assertFalse(result.geminiConnected)
        assertEquals(1, result.totalRequests)
        assertEquals(1, result.failedRequests)
        assertTrue(result.authError.isNotBlank())
    }
}
