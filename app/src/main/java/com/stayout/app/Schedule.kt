package com.stayout.app

import android.content.Context
import java.text.DateFormat
import java.util.Calendar

/**
 * A repeating lock, e.g. every night 23:00 → 06:00.
 * [days] is a bit mask on Calendar.DAY_OF_WEEK (bit 0 = Sunday … bit 6 = Saturday)
 * and refers to the day the lock STARTS on.
 */
data class Schedule(
    val id: Long,
    val startMin: Int,
    val endMin: Int,
    val days: Int,
    val enabled: Boolean,
) {
    fun runsOn(calDow: Int): Boolean = (days and (1 shl (calDow - 1))) != 0

    fun durationMin(): Int = if (endMin > startMin) endMin - startMin else endMin + 1440 - startMin

    fun serialize(): String = "$id|$startMin|$endMin|$days|$enabled"

    /** Start time of the occurrence on today + [dayOffset], or null if it doesn't run that day. */
    private fun startAt(dayOffset: Int, now: Long): Long? {
        val cal = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.DAY_OF_MONTH, dayOffset)
        }
        if (!runsOn(cal.get(Calendar.DAY_OF_WEEK))) return null
        cal.add(Calendar.MINUTE, startMin)
        return cal.timeInMillis
    }

    /** If a lock window is running right now, when it ends. */
    fun activeEnd(now: Long): Long? {
        for (offset in 0 downTo -1) {
            val s = startAt(offset, now) ?: continue
            val e = s + durationMin() * 60_000L
            if (now >= s && now < e) return e
        }
        return null
    }

    fun nextStart(now: Long): Long? {
        for (offset in 0..7) {
            val s = startAt(offset, now) ?: continue
            if (s > now) return s
        }
        return null
    }

    companion object {
        fun parse(raw: String): Schedule? {
            val p = raw.split('|')
            if (p.size != 5) return null
            return Schedule(
                id = p[0].toLongOrNull() ?: return null,
                startMin = p[1].toIntOrNull() ?: return null,
                endMin = p[2].toIntOrNull() ?: return null,
                days = p[3].toIntOrNull() ?: return null,
                enabled = p[4] == "true",
            )
        }
    }
}

object Schedules {
    private const val KEY = "schedules"
    private const val KEY_NOTIFY = "notify_before"
    private const val KEY_NOTIFIED = "notified_"

    const val EVERY_DAY = 0b1111111

    /** Display order Sat → Fri, paired with Calendar.DAY_OF_WEEK. */
    val DAYS = listOf(7 to "Sa", 1 to "Su", 2 to "Mo", 3 to "Tu", 4 to "We", 5 to "Th", 6 to "Fr")

    fun all(c: Context): List<Schedule> =
        (Prefs.sp(c).getStringSet(KEY, emptySet()) ?: emptySet())
            .mapNotNull { Schedule.parse(it) }
            .sortedBy { it.startMin }

    private fun write(c: Context, list: List<Schedule>) {
        Prefs.sp(c).edit().putStringSet(KEY, list.map { it.serialize() }.toSet()).apply()
    }

    fun save(c: Context, s: Schedule) = write(c, all(c).filter { it.id != s.id } + s)

    fun delete(c: Context, id: Long) = write(c, all(c).filter { it.id != id })

    fun notifyBefore(c: Context): Int = Prefs.sp(c).getInt(KEY_NOTIFY, 10)
    fun setNotifyBefore(c: Context, minutes: Int) = Prefs.sp(c).edit().putInt(KEY_NOTIFY, minutes).apply()

    fun notifiedFor(c: Context, id: Long): Long = Prefs.sp(c).getLong(KEY_NOTIFIED + id, 0L)
    fun setNotified(c: Context, id: Long, start: Long) =
        Prefs.sp(c).edit().putLong(KEY_NOTIFIED + id, start).apply()

    fun daysLabel(days: Int): String = when (days) {
        EVERY_DAY -> "Every day"
        0 -> "Never"
        else -> DAYS.filter { (days and (1 shl (it.first - 1))) != 0 }.joinToString(" ") { it.second }
    }
}

fun formatMinOfDay(m: Int): String {
    val cal = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, m / 60)
        set(Calendar.MINUTE, m % 60)
    }
    return DateFormat.getTimeInstance(DateFormat.SHORT).format(cal.time)
}
