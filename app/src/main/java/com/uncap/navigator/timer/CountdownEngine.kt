package com.uncap.navigator.timer

/**
 * Local countdown timer parser & stuck-timer monitor.
 * Avoids calling Gemini API every second while waiting on visible website timers.
 */
object CountdownParser {
    private val patterns = listOf(
        Regex("""(\d{1,2}):(\d{2})"""),
        Regex("""(?i)(?:wait|in|remaining|countdown|timer)[^\d]{0,12}(\d{1,3})\s*(?:s|sec|secs|second|seconds)?\b"""),
        Regex("""(?i)\b(\d{1,3})\s*(?:seconds|second|secs|sec|s)\b""")
    )

    fun extractSeconds(text: String?): Int? {
        if (text.isNullOrBlank()) return null
        // MM:SS format first
        patterns[0].find(text)?.let { m ->
            val mins = m.groupValues[1].toIntOrNull() ?: 0
            val secs = m.groupValues[2].toIntOrNull() ?: return null
            if (secs in 0..59) return (mins * 60 + secs).coerceIn(0, 3600)
        }
        // Descriptive text
        for (i in 1 until patterns.size) {
            patterns[i].find(text)?.let { m ->
                val secs = m.groupValues[1].toIntOrNull() ?: return null
                if (secs in 0..600) return secs
            }
        }
        return null
    }
}

class StuckTimerTracker(private val maxStuckTicks: Int = 8) {
    private var lastValue: Int? = null
    private var sameCount: Int = 0
    private var restarts: Int = 0

    fun observe(currentSeconds: Int?): TimerHealth {
        if (currentSeconds == null) return TimerHealth.NONE
        val prev = lastValue
        if (prev == null) {
            lastValue = currentSeconds
            sameCount = 0
            return TimerHealth.RUNNING
        }
        return when {
            currentSeconds > prev -> {
                restarts++
                lastValue = currentSeconds
                sameCount = 0
                TimerHealth.RESTARTED
            }
            currentSeconds == prev && currentSeconds > 0 -> {
                sameCount++
                if (sameCount >= maxStuckTicks) TimerHealth.STUCK else TimerHealth.RUNNING
            }
            else -> {
                lastValue = currentSeconds
                sameCount = 0
                if (currentSeconds == 0) TimerHealth.FINISHED else TimerHealth.RUNNING
            }
        }
    }

    fun reset() {
        lastValue = null
        sameCount = 0
        restarts = 0
    }

    fun restartCount(): Int = restarts
}

enum class TimerHealth { NONE, RUNNING, RESTARTED, STUCK, FINISHED }
