package com.stayout.app

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Numbers for the Stats tab, the lock screen and the block screen. */
object Stats {
    private const val KEYGUARD_HIDDEN = 18 // UsageEvents.Event.KEYGUARD_HIDDEN (API 28)

    fun dayStart(offset: Int): Long = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
        add(Calendar.DAY_OF_MONTH, offset)
    }.timeInMillis

    fun lockedBetween(c: Context, start: Long, end: Long): Long {
        val now = System.currentTimeMillis()
        return Prefs.sessions(c).sumOf { (s, e) ->
            val a = maxOf(s, start)
            val b = minOf(e, end, now)
            if (b > a) b - a else 0L
        }
    }

    fun lockedToday(c: Context): Long = lockedBetween(c, dayStart(0), System.currentTimeMillis())

    fun focusedThisWeek(c: Context): Long = lockedBetween(c, dayStart(-6), System.currentTimeMillis())

    /** Days in a row (up to today) with at least one lock. Today without a lock yet doesn't break it. */
    fun streak(c: Context): Int {
        var off = if (lockedBetween(c, dayStart(0), dayStart(1)) > 0) 0 else -1
        var days = 0
        while (days < 365) {
            if (lockedBetween(c, dayStart(off), dayStart(off + 1)) <= 0) break
            days++
            off--
        }
        return days
    }

    /** Times the phone was unlocked today, or null where Android can't tell us. */
    fun unlocksToday(c: Context): Int? {
        if (Build.VERSION.SDK_INT < 28) return null
        return try {
            val usm = c.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
            val events = usm.queryEvents(dayStart(0), System.currentTimeMillis()) ?: return null
            val e = UsageEvents.Event()
            var n = 0
            while (events.hasNextEvent()) {
                events.getNextEvent(e)
                if (e.eventType == KEYGUARD_HIDDEN) n++
            }
            n
        } catch (e: Exception) {
            null
        }
    }

    data class Day(val label: String, val ms: Long, val isToday: Boolean)

    /** Screen time of the given apps for the last 7 days, oldest first. */
    fun week(c: Context, apps: Set<String>): List<Day> {
        val fmt = SimpleDateFormat("EEE", Locale.getDefault())
        val now = System.currentTimeMillis()
        return (-6..0).map { off ->
            val s = dayStart(off)
            val e = if (off == 0) now else dayStart(off + 1)
            val total = try {
                UsageHelper.usageBetween(c, s, e).filterKeys { it in apps }.values.sum()
            } catch (ex: Exception) {
                0L
            }
            Day(fmt.format(Date(s)).take(2), total, off == 0)
        }
    }
}
