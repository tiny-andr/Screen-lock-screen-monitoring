package com.tinyandr.locklog.util

import android.content.Context
import com.tinyandr.locklog.R
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Date
import java.util.Locale

object Times {

    private val clockFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

    fun startOfDay(timeMs: Long): Long {
        val zone = ZoneId.systemDefault()
        return Instant.ofEpochMilli(timeMs).atZone(zone).toLocalDate()
            .atStartOfDay(zone).toInstant().toEpochMilli()
    }

    /** Local midnight of the day [days] before [dayStart] (handles DST). */
    fun daysBack(dayStart: Long, days: Int): Long {
        val zone = ZoneId.systemDefault()
        val date = Instant.ofEpochMilli(dayStart).atZone(zone).toLocalDate().minusDays(days.toLong())
        return date.atStartOfDay(zone).toInstant().toEpochMilli()
    }

    fun clock(timeMs: Long): String = synchronized(clockFormat) { clockFormat.format(Date(timeMs)) }

    /** Local calendar day in the active locale, e.g. "Nov 18" or "11月18日". */
    fun monthDay(context: Context, dayMs: Long): String {
        val pattern = context.getString(R.string.date_month_day_pattern)
        val formatter = DateTimeFormatter.ofPattern(pattern, Locale.getDefault())
        return Instant.ofEpochMilli(dayMs).atZone(ZoneId.systemDefault()).toLocalDate().format(formatter)
    }

    /** "Today 04:35:12" / "Yesterday 21:11:48" / "11-18 23:35:07" for a continuous timeline. */
    fun dayClock(context: Context, timeMs: Long, todayStart: Long): String {
        val zone = ZoneId.systemDefault()
        val day = Instant.ofEpochMilli(timeMs).atZone(zone).toLocalDate()
        val today = Instant.ofEpochMilli(todayStart).atZone(zone).toLocalDate()
        val diff = ChronoUnit.DAYS.between(day, today)
        val prefix = when (diff) {
            0L -> context.getString(R.string.time_today)
            1L -> context.getString(R.string.time_yesterday)
            else -> String.format(Locale.getDefault(), "%02d-%02d", day.monthValue, day.dayOfMonth)
        }
        return context.getString(R.string.time_day_clock, prefix, clock(timeMs))
    }

    /** Compact duration for stat tiles, e.g. "2h 49m" or "48s". */
    fun durationCompact(context: Context, ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val h = totalSec / 3600L
        val m = totalSec % 3600L / 60L
        val s = totalSec % 60L
        if (h >= 24L) {
            val days = h / 24L
            val rest = h % 24L
            return if (rest > 0L) {
                context.getString(R.string.dur_days_hours_compact, days, rest)
            } else {
                context.getString(R.string.dur_days_compact, days)
            }
        }
        return when {
            h > 0 && m > 0 -> context.getString(R.string.dur_hours_minutes_compact, h, m)
            h > 0 -> context.getString(R.string.dur_hours_compact, h)
            m > 0 && s > 0 -> context.getString(R.string.dur_minutes_seconds_compact, m, s)
            m > 0 -> context.getString(R.string.dur_minutes_compact, m)
            else -> context.getString(R.string.dur_seconds_compact, s)
        }
    }

    /** Human readable duration, e.g. "1 h 18 min" or "3 min 12 s". */
    fun duration(context: Context, ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val h = totalSec / 3600L
        val m = totalSec % 3600L / 60L
        val s = totalSec % 60L
        if (h >= 24L) {
            val days = h / 24L
            val rest = h % 24L
            return if (rest > 0L) {
                context.getString(R.string.dur_days_hours, days, rest)
            } else {
                context.getString(R.string.dur_days, days)
            }
        }
        return when {
            h > 0 && m > 0 -> context.getString(R.string.dur_hours_minutes, h, m)
            h > 0 -> context.getString(R.string.dur_hours, h)
            m > 0 && s > 0 -> context.getString(R.string.dur_minutes_seconds, m, s)
            m > 0 -> context.getString(R.string.dur_minutes, m)
            else -> context.getString(R.string.dur_seconds, s)
        }
    }
}
