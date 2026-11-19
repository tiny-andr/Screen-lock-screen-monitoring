package com.tinyandr.locklog.data

/** One "locked at X, unlocked at Y" interval. */
data class LockSession(
    val lockedAt: Long,
    val unlockedAt: Long?,
    /** No unlock event yet and the day is still running. */
    val ongoing: Boolean,
    /** Lock happened before this day started. */
    val crossesDay: Boolean,
    /** Derived from screen on/off events because keyguard events were missing. */
    val inferred: Boolean
) {
    fun durationMs(now: Long): Long? {
        val end = unlockedAt ?: (if (ongoing) now else null) ?: return null
        return (end - lockedAt).coerceAtLeast(0L)
    }
}
