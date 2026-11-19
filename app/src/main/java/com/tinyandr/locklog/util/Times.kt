package com.tinyandr.locklog.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object Times {

    private val clockFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
    private val monthDayFormat = SimpleDateFormat("M月d日", Locale.getDefault())
    private val weekCn = arrayOf("周日", "周一", "周二", "周三", "周四", "周五", "周六")

    fun startOfDay(timeMs: Long): Long {
        val c = Calendar.getInstance()
        c.timeInMillis = timeMs
        c.set(Calendar.HOUR_OF_DAY, 0)
        c.set(Calendar.MINUTE, 0)
        c.set(Calendar.SECOND, 0)
        c.set(Calendar.MILLISECOND, 0)
        return c.timeInMillis
    }

    /** Local midnight of the day [days] before [dayStart] (handles DST). */
    fun daysBack(dayStart: Long, days: Int): Long {
        val c = Calendar.getInstance()
        c.timeInMillis = dayStart
        c.add(Calendar.DAY_OF_MONTH, -days)
        return startOfDay(c.timeInMillis)
    }

    fun clock(timeMs: Long): String = synchronized(clockFormat) { clockFormat.format(Date(timeMs)) }

    fun dateTitle(dayStart: Long): String {
        val c = Calendar.getInstance()
        c.timeInMillis = dayStart
        return "${c.get(Calendar.MONTH) + 1}月${c.get(Calendar.DAY_OF_MONTH)}日 ${weekCn[c.get(Calendar.DAY_OF_WEEK) - 1]}"
    }

    /** Short label for the day chips. */
    fun chipLabel(dayStart: Long, todayStart: Long): String {
        val diff = ((todayStart - dayStart) / 86_400_000L).toInt()
        if (diff == 0) return "今天"
        if (diff == 1) return "昨天"
        val c = Calendar.getInstance()
        c.timeInMillis = dayStart
        return if (diff in 2..6) {
            weekCn[c.get(Calendar.DAY_OF_WEEK) - 1]
        } else {
            "${c.get(Calendar.MONTH) + 1}/${c.get(Calendar.DAY_OF_MONTH)}"
        }
    }

    /** Local calendar day as "11月18日". */
    fun monthDay(dayMs: Long): String = synchronized(monthDayFormat) {
        monthDayFormat.format(Date(startOfDay(dayMs)))
    }

    /** "今天 04:35:12" / "昨天 21:11:48" / "11-18 23:35:07" for a continuous timeline. */
    fun dayClock(timeMs: Long, todayStart: Long): String {
        val day = startOfDay(timeMs)
        val diff = ((todayStart - day) / 86_400_000L).toInt()
        val prefix = when {
            diff == 0 -> "今天"
            diff == 1 -> "昨天"
            else -> {
                val c = Calendar.getInstance()
                c.timeInMillis = day
                String.format(Locale.getDefault(), "%02d-%02d",
                    c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
            }
        }
        return "$prefix ${clock(timeMs)}"
    }

    /** Compact duration for stat tiles, e.g. "2时49分" or "48秒". */
    fun durationCompact(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val h = totalSec / 3600L
        val m = totalSec % 3600L / 60L
        val s = totalSec % 60L
        if (h >= 24L) {
            val days = h / 24L
            val rest = h % 24L
            return if (rest > 0L) "${days}天${rest}时" else "${days}天"
        }
        return when {
            h > 0 && m > 0 -> "${h}时${m}分"
            h > 0 -> "${h}时"
            m > 0 && s > 0 -> "${m}分${s}秒"
            m > 0 -> "${m}分"
            else -> "${s}秒"
        }
    }

    /** Human readable duration, e.g. "1 小时 18 分" or "3 分 12 秒". */
    fun duration(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val h = totalSec / 3600L
        val m = totalSec % 3600L / 60L
        val s = totalSec % 60L
        return when {
            h > 0 && m > 0 -> "$h 小时 $m 分"
            h > 0 -> "$h 小时"
            m > 0 && s > 0 -> "$m 分 $s 秒"
            m > 0 -> "$m 分"
            else -> "$s 秒"
        }
    }
}
