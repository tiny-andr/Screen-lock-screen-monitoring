package com.tinyandr.locklog.data

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Process
import com.tinyandr.locklog.util.Times

/**
 * Reads the system usage-event log and turns keyguard (lock/unlock) events into per-day sessions.
 * Requires only the "usage access" special permission: no root, no accessibility service,
 * no background service and no data written to disk.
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
        val manager = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return DayLog.unavailable(dayStart)

        val cursor = try {
            manager.queryEvents(dayStart - LOOKBACK_MS, dayEnd)
        } catch (t: Throwable) {
            return DayLog.unavailable(dayStart)
        } ?: return DayLog.unavailable(dayStart)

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
