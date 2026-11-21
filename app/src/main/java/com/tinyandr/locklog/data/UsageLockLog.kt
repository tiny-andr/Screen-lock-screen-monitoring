package com.tinyandr.locklog.data

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Process
import com.tinyandr.locklog.util.Times

/**
 * Reads the system usage-event log and turns keyguard (lock/unlock) events into per-day sessions.
 * Requires only the "usage access" special permission: no root and no accessibility service.
 * What is read is mirrored into [SessionStore], since the system log only covers about a day.
 */
object UsageLockLog {

    /** How far before midnight to look for a lock event that started on the previous day. */
    private const val LOOKBACK_MS = 24L * 60L * 60L * 1000L

    private const val SCREEN_INTERACTIVE = UsageEvents.Event.SCREEN_INTERACTIVE
    private const val SCREEN_NON_INTERACTIVE = UsageEvents.Event.SCREEN_NON_INTERACTIVE
    private const val KEYGUARD_SHOWN = UsageEvents.Event.KEYGUARD_SHOWN
    private const val KEYGUARD_HIDDEN = UsageEvents.Event.KEYGUARD_HIDDEN

    fun hasUsageAccess(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        return try {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            ) == AppOpsManager.MODE_ALLOWED
        } catch (t: Throwable) {
            false
        }
    }

    fun readDay(context: Context, dayStart: Long, now: Long): DayLog {
        val dayEnd = Times.daysBack(dayStart, -1)
        val events = collect(context, dayStart - LOOKBACK_MS, dayEnd)
            ?: return DayLog.unavailable(dayStart)
        val keyguard = events.first
        val screen = events.second

        if (keyguard.isNotEmpty()) {
            return DayLog(
                dayStart = dayStart,
                sessions = pair(keyguard, dayStart, dayEnd, now, KEYGUARD_SHOWN, KEYGUARD_HIDDEN, false),
                inferred = false
            )
        }
        return DayLog(
            dayStart = dayStart,
            sessions = pair(screen, dayStart, dayEnd, now, SCREEN_NON_INTERACTIVE, SCREEN_INTERACTIVE, true),
            inferred = screen.isNotEmpty()
        )
    }

    /**
     * [readRange] plus persistence: whatever the system log still holds is saved, then the stored
     * sessions are read back so days the system has already rotated away remain visible.
     *
     * The pairing rules themselves are untouched. The system log stays authoritative for every
     * moment it still covers; stored rows only fill in the time before that.
     */
    fun readRangeCached(context: Context, from: Long, to: Long): RangeLog {
        val fresh = readRange(context, from, to)
        if (!fresh.hasAccess) return fresh
        SessionStore.upsert(context, fresh.sessions, to)
        val stored = SessionStore.load(context, from, to, live = true)
        if (stored.isEmpty()) return fresh
        return RangeLog(
            sessions = merge(fresh.sessions, stored),
            inferred = fresh.inferred,
            hasAccess = true
        )
    }

    /** The day view, with stored sessions filling in a day the system log no longer covers. */
    fun readDayCached(context: Context, dayStart: Long, now: Long): DayLog {
        val fresh = readDay(context, dayStart, now)
        if (!fresh.hasAccess) return fresh
        SessionStore.upsert(context, fresh.sessions, now)
        val dayEnd = Times.daysBack(dayStart, -1)
        val stored = SessionStore.loadDay(context, dayStart, dayEnd, now)
        if (stored.isEmpty()) return fresh
        return DayLog(
            dayStart = dayStart,
            sessions = merge(fresh.sessions, stored),
            inferred = fresh.inferred,
            hasAccess = true
        )
    }

    /**
     * Fresh sessions win for every lock start they report. Stored sessions are added only when the
     * fresh read does not know that lock start at all, which happens once the system has rotated
     * the event away.
     */
    private fun merge(fresh: List<LockSession>, stored: List<LockSession>): List<LockSession> {
        if (fresh.isEmpty()) return stored
        val known = HashSet<Long>(fresh.size * 2)
        for (session in fresh) known.add(session.lockedAt)
        // The system log is contiguous up to now, so anything older than its first event is a gap.
        val floor = fresh.first().lockedAt
        val out = ArrayList<LockSession>(fresh.size + stored.size)
        for (session in stored) {
            if (session.lockedAt >= floor) continue
            if (!known.add(session.lockedAt)) continue
            out += session
        }
        out += fresh
        out.sortBy { it.lockedAt }
        return out
    }

    /**
     * Continuous multi-day range, no per-day clipping: a lock that starts yesterday and ends
     * today stays one complete session.
     */
    fun readRange(context: Context, from: Long, to: Long): RangeLog {
        val events = collect(context, from - LOOKBACK_MS, to) ?: return RangeLog.unavailable()
        val keyguard = events.first
        val screen = events.second

        if (keyguard.isNotEmpty()) {
            return RangeLog(
                sessions = pairRange(keyguard, from, to, to, KEYGUARD_SHOWN, KEYGUARD_HIDDEN, false),
                inferred = false
            )
        }
        return RangeLog(
            sessions = pairRange(screen, from, to, to, SCREEN_NON_INTERACTIVE, SCREEN_INTERACTIVE, true),
            inferred = screen.isNotEmpty()
        )
    }

    /** Reads keyguard and screen events in one pass, sorted by time. */
    private fun collect(context: Context, from: Long, to: Long): Pair<List<Pair<Int, Long>>, List<Pair<Int, Long>>>? {
        val manager = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return null
        val cursor = try {
            manager.queryEvents(from, to)
        } catch (t: Throwable) {
            return null
        } ?: return null

        val keyguard = ArrayList<Pair<Int, Long>>()
        val screen = ArrayList<Pair<Int, Long>>()
        val event = UsageEvents.Event()
        while (cursor.hasNextEvent()) {
            cursor.getNextEvent(event)
            when (event.eventType) {
                KEYGUARD_SHOWN, KEYGUARD_HIDDEN -> keyguard.add(event.eventType to event.timeStamp)
                SCREEN_INTERACTIVE, SCREEN_NON_INTERACTIVE -> screen.add(event.eventType to event.timeStamp)
            }
        }
        keyguard.sortBy { it.second }
        screen.sortBy { it.second }
        return keyguard to screen
    }

    /** Pairing over a range, keeping lock timestamps untouched. */
    private fun pairRange(
        events: List<Pair<Int, Long>>,
        from: Long,
        to: Long,
        now: Long,
        lockType: Int,
        unlockType: Int,
        inferred: Boolean
    ): List<LockSession> {
        val out = ArrayList<LockSession>()
        var openAt: Long? = null
        for ((type, timestamp) in events) {
            if (type == lockType) {
                if (openAt == null) openAt = timestamp
            } else if (type == unlockType) {
                val start = openAt
                if (start != null) {
                    if (timestamp > start) {
                        out += LockSession(
                            lockedAt = start,
                            unlockedAt = timestamp,
                            ongoing = false,
                            crossesDay = Times.startOfDay(start) != Times.startOfDay(timestamp),
                            inferred = inferred
                        )
                    }
                    openAt = null
                }
            }
        }
        openAt?.let { start ->
            out += LockSession(
                lockedAt = start,
                unlockedAt = null,
                ongoing = true,
                crossesDay = false,
                inferred = inferred
            )
        }
        return out.filter { session ->
            val end = session.unlockedAt ?: now
            end >= from && session.lockedAt <= to
        }
    }

    private fun pair(
        events: List<Pair<Int, Long>>,
        dayStart: Long,
        dayEnd: Long,
        now: Long,
        lockType: Int,
        unlockType: Int,
        inferred: Boolean
    ): List<LockSession> {
        val out = ArrayList<LockSession>()
        var openAt: Long? = null

        for ((type, timestamp) in events) {
            if (type == lockType) {
                if (openAt == null) openAt = timestamp
            } else if (type == unlockType) {
                val start = openAt
                if (start != null) {
                    if (timestamp > dayStart) {
                        out += LockSession(
                            lockedAt = maxOf(start, dayStart),
                            unlockedAt = timestamp,
                            ongoing = false,
                            crossesDay = start < dayStart,
                            inferred = inferred
                        )
                    }
                    openAt = null
                } else if (timestamp > dayStart) {
                    // The matching lock event is older than the readable part of the system log.
                    out += LockSession(dayStart, timestamp, false, true, inferred)
                }
            }
        }

        openAt?.let { start ->
            out += LockSession(
                lockedAt = maxOf(start, dayStart),
                unlockedAt = null,
                ongoing = dayEnd > now,
                crossesDay = start < dayStart,
                inferred = inferred
            )
        }
        return out
    }
}
