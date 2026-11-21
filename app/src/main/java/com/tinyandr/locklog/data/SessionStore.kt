package com.tinyandr.locklog.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.tinyandr.locklog.util.Times

/**
 * Local mirror of the lock sessions read from the system usage log.
 *
 * The system keeps raw usage events for roughly a day, so anything not read before it is rotated
 * away is gone for good. This store keeps what we have already read so the views can still show
 * days the system log no longer covers.
 *
 * Only keyguard-based sessions are stored: the screen-based fallback is a guess for one reading
 * and would collide with the real rows once the same window is read again.
 * Rows older than [RETENTION_MS] are dropped.
 */
object SessionStore {

    @Volatile
    private var helper: Helper? = null

    private fun helper(context: Context): Helper = helper ?: synchronized(this) {
        helper ?: Helper(context.applicationContext).also { helper = it }
    }

    /** Inserts or updates [sessions] and drops rows older than the retention window. */
    fun upsert(context: Context, sessions: List<LockSession>, now: Long) {
        val real = sessions.filterNot { it.inferred }
        if (real.isEmpty()) return
        val db = helper(context).writableDatabase
        db.beginTransaction()
        try {
            for (session in real) {
                val values = ContentValues().apply {
                    put(COL_LOCKED_AT, session.lockedAt)
                    if (session.unlockedAt != null) {
                        put(COL_UNLOCKED_AT, session.unlockedAt)
                    } else {
                        putNull(COL_UNLOCKED_AT)
                    }
                }
                // The lock start identifies a session, so re-reading the same window updates in
                // place: an unfinished session gains its unlock time as soon as it is re-read.
                db.insertWithOnConflict(TABLE, null, values, SQLiteDatabase.CONFLICT_REPLACE)
            }
            db.delete(TABLE, "$COL_LOCKED_AT < ?", arrayOf((now - RETENTION_MS).toString()))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    /**
     * Stored sessions overlapping [from, to], oldest first, with their real timestamps.
     *
     * [live] tells whether the range ends at "now". When it does, the newest row without an unlock
     * is still running. Otherwise such a row lost its unlock event (device off, log rotated) and
     * keeps an unknown duration instead of pretending to run forever.
     */
    fun load(context: Context, from: Long, to: Long, live: Boolean): List<LockSession> {
        val out = ArrayList<LockSession>()
        runCatching {
            helper(context).readableDatabase.query(
                TABLE,
                arrayOf(COL_LOCKED_AT, COL_UNLOCKED_AT),
                "$COL_LOCKED_AT <= ? AND ($COL_UNLOCKED_AT IS NULL OR $COL_UNLOCKED_AT >= ?)",
                arrayOf(to.toString(), from.toString()),
                null,
                null,
                "$COL_LOCKED_AT ASC"
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    val lockedAt = cursor.getLong(0)
                    val unlockedAt = if (cursor.isNull(1)) null else cursor.getLong(1)
                    out += LockSession(
                        lockedAt = lockedAt,
                        unlockedAt = unlockedAt,
                        ongoing = false,
                        crossesDay = unlockedAt != null &&
                            Times.startOfDay(lockedAt) != Times.startOfDay(unlockedAt),
                        inferred = false
                    )
                }
            }
        }
        if (live && out.isNotEmpty() && out.last().unlockedAt == null) {
            out[out.lastIndex] = out.last().copy(ongoing = true)
        }
        return out
    }

    /** Stored sessions clipped to one calendar day, the way the day view shows them. */
    fun loadDay(context: Context, dayStart: Long, dayEnd: Long, now: Long): List<LockSession> {
        val out = ArrayList<LockSession>()
        for (session in load(context, dayStart, dayEnd, live = dayEnd > now)) {
            val end = session.unlockedAt ?: if (session.ongoing) now else null
            if (end == null) continue
            if (end <= dayStart || session.lockedAt >= dayEnd) continue
            out += LockSession(
                lockedAt = maxOf(session.lockedAt, dayStart),
                unlockedAt = session.unlockedAt,
                ongoing = session.ongoing,
                crossesDay = session.lockedAt < dayStart,
                inferred = session.inferred
            )
        }
        return out
    }

    private class Helper(context: Context) : SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE $TABLE (" +
                    "$COL_LOCKED_AT INTEGER PRIMARY KEY, " +
                    "$COL_UNLOCKED_AT INTEGER)"
            )
            db.execSQL("CREATE INDEX idx_unlocked ON $TABLE ($COL_UNLOCKED_AT)")
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            db.execSQL("DROP TABLE IF EXISTS $TABLE")
            onCreate(db)
        }
    }

    private const val DB_NAME = "sessions.db"
    private const val DB_VERSION = 1

    private const val TABLE = "sessions"
    private const val COL_LOCKED_AT = "locked_at"
    private const val COL_UNLOCKED_AT = "unlocked_at"

    /** How long a stored session is kept, in milliseconds. */
    const val RETENTION_MS = 120L * 24L * 60L * 60L * 1000L
}
