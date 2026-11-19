package com.tinyandr.locklog.data

/** Lock sessions over a continuous multi-day range (for the timeline view). */
data class RangeLog(
    val sessions: List<LockSession>,
    val inferred: Boolean = false,
    val hasAccess: Boolean = true
) {
    fun totalLockedMs(now: Long): Long = sessions.sumOf { it.durationMs(now) ?: 0L }

    fun longSessions(now: Long): Int =
        sessions.count { (it.durationMs(now) ?: 0L) >= LONG_LOCK_MS }

    companion object {
        /** A lock period this long is flagged for the user to reason about (sleep, etc.). */
        const val LONG_LOCK_MS = 2L * 60L * 60L * 1000L

        fun unavailable() = RangeLog(emptyList(), false, false)
    }
}
