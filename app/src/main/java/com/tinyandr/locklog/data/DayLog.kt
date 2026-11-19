package com.tinyandr.locklog.data

/** Everything known about one calendar day. */
data class DayLog(
    val dayStart: Long,
    val sessions: List<LockSession>,
    val inferred: Boolean = false,
    val hasAccess: Boolean = true
) {
    fun totalLockedMs(now: Long): Long = sessions.sumOf { it.durationMs(now) ?: 0L }

    fun longestMs(now: Long): Long = sessions.maxOfOrNull { it.durationMs(now) ?: 0L } ?: 0L

    companion object {
        fun unavailable(dayStart: Long) = DayLog(dayStart, emptyList(), false, false)
    }
}
