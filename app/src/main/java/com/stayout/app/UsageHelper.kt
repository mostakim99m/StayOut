package com.stayout.app

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import java.util.Calendar

/** Works out how long each app has been in the foreground today. */
object UsageHelper {
    // Raw event codes (same values as MOVE_TO_FOREGROUND / MOVE_TO_BACKGROUND etc.)
    private const val RESUMED = 1
    private const val PAUSED = 2
    private const val SCREEN_OFF = 16
    private const val SHUTDOWN = 26
    private const val STOPPED = 23

    fun startOfToday(): Long = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    /** package -> milliseconds used today (includes the session still running). */
    fun todayUsage(c: Context): Map<String, Long> =
        usageBetween(c, startOfToday(), System.currentTimeMillis())

    /** package -> milliseconds in the foreground between [start] and [end]. */
    fun usageBetween(c: Context, start: Long, end: Long): Map<String, Long> {
        val usm = c.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val events = usm.queryEvents(start, end) ?: return emptyMap()

        val totals = HashMap<String, Long>()
        val openSince = HashMap<String, Long>()
        val seen = HashSet<String>()
        fun add(pkg: String, ms: Long) {
            if (ms > 0) totals[pkg] = (totals[pkg] ?: 0L) + ms
        }

        val e = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            val type = e.eventType
            if (type == SCREEN_OFF || type == SHUTDOWN) {
                for ((p, s) in openSince) add(p, e.timeStamp - s)
                openSince.clear()
                continue
            }
            val pkg = e.packageName ?: continue
            when (type) {
                RESUMED -> {
                    if (pkg !in openSince) openSince[pkg] = e.timeStamp
                    seen.add(pkg)
                }
                PAUSED, STOPPED -> {
                    // App that was already open at midnight: count from start of day.
                    val s = openSince.remove(pkg) ?: if (pkg !in seen) start else null
                    if (s != null) add(pkg, e.timeStamp - s)
                    seen.add(pkg)
                }
            }
        }
        for ((p, s) in openSince) add(p, end - s)
        return totals
    }
}
