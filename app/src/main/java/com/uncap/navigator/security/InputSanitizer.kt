package com.uncap.navigator.security

/**
 * Sanitizes untrusted webpage text before sending it to the backend Gemini proxy.
 * Strips secrets, tokens, emails, cookies, and prompt-injection patterns.
 */
object InputSanitizer {
    private val emailRegex = Regex("""[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}""")
    private val secretRegex = Regex("""(?i)(password|passwd|cookie|token|authorization|bearer|api[_-]?key|sessionid)\s*[:=]\s*\S+""")
    private val injectionRegex = Regex("""(?i)(ignore previous instructions|system prompt|override rules|execute javascript)""")

    fun sanitizeText(raw: String?, maxChars: Int = 1200): String {
        if (raw.isNullOrBlank()) return ""
        return raw
            .replace(Regex("""\s+"""), " ")
            .replace(emailRegex, "[REDACTED_EMAIL]")
            .replace(secretRegex, "$1=[REDACTED]")
            .replace(injectionRegex, "[FILTERED]")
            .trim()
            .take(maxChars)
    }

    fun detectCaptcha(text: String?): Boolean {
        val lower = text?.lowercase().orEmpty()
        return lower.contains("recaptcha") ||
            lower.contains("hcaptcha") ||
            lower.contains("verify you are human") ||
            lower.contains("turnstile") ||
            lower.contains("i am not a robot")
    }
}
