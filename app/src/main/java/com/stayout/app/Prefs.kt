package com.stayout.app

import android.content.Context
import android.content.SharedPreferences
import android.os.UserManager
import java.util.Calendar

/** All saved settings, kept in SharedPreferences. */
object Prefs {
    private const val NAME = "stayout"
    const val KEY_LOCK_END = "lock_end"
    private const val KEY_LOCK_START = "lock_start"
    private const val KEY_BLOCKED = "blocked"
    private const val KEY_LIMITS = "limits"
    private const val KEY_ALLOWED = "allowed_in_lock"
    private const val KEY_ALLOW_CALLS = "allow_calls"
    private const val KEY_BLOCK_SHADE = "block_shade"
    private const val KEY_SCREEN_OFF = "screen_off"
    private const val KEY_CONTACTS = "quick_contacts"
    private const val KEY_STRICT_END = "strict_end"
    private const val KEY_SESSIONS = "lock_sessions"
    private const val KEY_STOPPED = "stopped_"
    private const val KEY_BLOCK_SHORTS = "block_yt_shorts"
    private const val KEY_BLOCK_REELS = "block_ig_reels"
    private const val KEY_BLOCK_FB_REELS = "block_fb_reels"
    private const val KEY_APP_LOCK = "app_lock"
    private const val KEY_SITES = "blocked_sites"
    private const val SEP = '\u0001'

    @Volatile
    private var migrated = false

    /**
     * Device-protected storage, so the lock can be read right after a restart,
     * before the phone is unlocked (reboot protection).
     */
    fun sp(c: Context): SharedPreferences {
        val dp = c.createDeviceProtectedStorageContext()
        if (!migrated) {
            val um = c.getSystemService(Context.USER_SERVICE) as UserManager
            if (um.isUserUnlocked) {
                try {
                    dp.moveSharedPreferencesFrom(c, NAME) // one-time move from v1
                } catch (e: Exception) {
                    // nothing to move
                }
                migrated = true
            }
        }
        return dp.getSharedPreferences(NAME, Context.MODE_PRIVATE)
    }

    // ---- Phone lock timer ----
    fun lockEndTime(c: Context): Long = sp(c).getLong(KEY_LOCK_END, 0L)
    fun lockStartTime(c: Context): Long = sp(c).getLong(KEY_LOCK_START, 0L)

    /** Starts (or extends) a lock. A running lock is never shortened. */
    fun startLock(c: Context, minutes: Int) {
        val now = System.currentTimeMillis()
        val end = maxOf(lockEndTime(c), now + minutes * 60_000L)
        val start = if (isLocked(c)) lockStartTime(c) else now
        sp(c).edit().putLong(KEY_LOCK_START, start).putLong(KEY_LOCK_END, end).apply()
        recordSession(c, start, end)
    }

    /** Lock until an exact time (used by schedules). Never shortens a running lock. */
    fun lockUntil(c: Context, end: Long) {
        if (end <= lockEndTime(c)) return
        val start = if (isLocked(c)) lockStartTime(c) else System.currentTimeMillis()
        sp(c).edit().putLong(KEY_LOCK_START, start).putLong(KEY_LOCK_END, end).apply()
        recordSession(c, start, end)
    }

    // ---- Lock history (for streak / focused time), last 30 days ----
    fun sessions(c: Context): List<Pair<Long, Long>> =
        (sp(c).getStringSet(KEY_SESSIONS, emptySet()) ?: emptySet()).mapNotNull {
            val p = it.split(':')
            val s = p.getOrNull(0)?.toLongOrNull()
            val e = p.getOrNull(1)?.toLongOrNull()
            if (s != null && e != null) s to e else null
        }

    private fun recordSession(c: Context, start: Long, end: Long) {
        val cutoff = System.currentTimeMillis() - 30L * 24 * 3_600_000L
        val kept = sessions(c).filter { it.second > cutoff && it.first != start }
        val out = kept.map { "${it.first}:${it.second}" }.toMutableSet()
        out.add("$start:$end")
        sp(c).edit().putStringSet(KEY_SESSIONS, out).apply()
    }

    // ---- How many times StayOut stopped you, per day ----
    private fun dayKey(offset: Int): String {
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, offset)
        return KEY_STOPPED + "%04d%02d%02d".format(
            cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun incStopped(c: Context) {
        val k = dayKey(0)
        sp(c).edit().putInt(k, sp(c).getInt(k, 0) + 1).apply()
    }

    fun stoppedOn(c: Context, dayOffset: Int): Int = sp(c).getInt(dayKey(dayOffset), 0)

    fun stoppedThisWeek(c: Context): Int = (0 downTo -6).sumOf { stoppedOn(c, it) }

    fun isLocked(c: Context): Boolean = System.currentTimeMillis() < lockEndTime(c)

    // ---- Lock options ----
    fun allowedApps(c: Context): Set<String> =
        sp(c).getStringSet(KEY_ALLOWED, emptySet())?.toSet() ?: emptySet()

    fun setAllowed(c: Context, pkg: String, allowed: Boolean) {
        val s = allowedApps(c).toMutableSet()
        if (allowed) s.add(pkg) else s.remove(pkg)
        sp(c).edit().putStringSet(KEY_ALLOWED, s).apply()
    }

    fun allowCalls(c: Context) = sp(c).getBoolean(KEY_ALLOW_CALLS, true)
    fun setAllowCalls(c: Context, v: Boolean) = sp(c).edit().putBoolean(KEY_ALLOW_CALLS, v).apply()
    fun blockShade(c: Context) = sp(c).getBoolean(KEY_BLOCK_SHADE, true)
    fun setBlockShade(c: Context, v: Boolean) = sp(c).edit().putBoolean(KEY_BLOCK_SHADE, v).apply()
    fun screenOff(c: Context) = sp(c).getBoolean(KEY_SCREEN_OFF, true)
    fun setScreenOff(c: Context, v: Boolean) = sp(c).edit().putBoolean(KEY_SCREEN_OFF, v).apply()

    // ---- Strict mode: nothing can be loosened until it ends ----
    fun strictEndTime(c: Context): Long = sp(c).getLong(KEY_STRICT_END, 0L)
    fun isStrict(c: Context): Boolean = System.currentTimeMillis() < strictEndTime(c)

    /** Starts or extends strict mode. Never shortens it. */
    fun startStrict(c: Context, hours: Int) {
        val end = maxOf(strictEndTime(c), System.currentTimeMillis() + hours * 3_600_000L)
        sp(c).edit().putLong(KEY_STRICT_END, end).apply()
    }

    // ---- Websites blocked in browsers ----
    fun blockedSites(c: Context): Set<String> = sp(c).getStringSet(KEY_SITES, emptySet())?.toSet() ?: emptySet()

    fun setSiteBlocked(c: Context, domain: String, blocked: Boolean) {
        val s = blockedSites(c).toMutableSet()
        if (blocked) s.add(domain) else s.remove(domain)
        sp(c).edit().putStringSet(KEY_SITES, s).apply()
    }

    /**
     * The phone's clock was moved by [delta] ms (e.g. set a day ahead to end a lock early).
     * Running locks and strict mode are moved by the same amount, so the time left stays the same.
     */
    fun shiftForClockChange(c: Context, delta: Long) {
        val now = System.currentTimeMillis()
        val before = now - delta // what "now" was on the old clock
        val e = sp(c).edit()
        val lockEnd = lockEndTime(c)
        if (lockEnd > before) {
            e.putLong(KEY_LOCK_END, lockEnd + delta).putLong(KEY_LOCK_START, lockStartTime(c) + delta)
        }
        val strictEnd = strictEndTime(c)
        if (strictEnd > before) e.putLong(KEY_STRICT_END, strictEnd + delta)
        e.apply()
    }

    // ---- Fingerprint lock for the StayOut app itself ----
    fun appLock(c: Context) = sp(c).getBoolean(KEY_APP_LOCK, false)
    fun setAppLock(c: Context, v: Boolean) = sp(c).edit().putBoolean(KEY_APP_LOCK, v).apply()

    // ---- Short-video blocking ----
    fun blockShorts(c: Context) = sp(c).getBoolean(KEY_BLOCK_SHORTS, false)
    fun setBlockShorts(c: Context, v: Boolean) = sp(c).edit().putBoolean(KEY_BLOCK_SHORTS, v).apply()
    fun blockReels(c: Context) = sp(c).getBoolean(KEY_BLOCK_REELS, false)
    fun setBlockReels(c: Context, v: Boolean) = sp(c).edit().putBoolean(KEY_BLOCK_REELS, v).apply()
    fun blockFbReels(c: Context) = sp(c).getBoolean(KEY_BLOCK_FB_REELS, false)
    fun setBlockFbReels(c: Context, v: Boolean) = sp(c).edit().putBoolean(KEY_BLOCK_FB_REELS, v).apply()

    // ---- Quick-call contacts shown in the lock-screen dialer ----
    fun quickContacts(c: Context): List<Pair<String, String>> =
        (sp(c).getStringSet(KEY_CONTACTS, emptySet()) ?: emptySet())
            .mapNotNull {
                val i = it.indexOf(SEP)
                if (i < 0) null else it.substring(0, i) to it.substring(i + 1)
            }
            .sortedBy { it.first.lowercase() }

    fun addQuickContact(c: Context, name: String, number: String) {
        val s = (sp(c).getStringSet(KEY_CONTACTS, emptySet()) ?: emptySet()).toMutableSet()
        s.add("$name$SEP$number")
        sp(c).edit().putStringSet(KEY_CONTACTS, s).apply()
    }

    fun removeQuickContact(c: Context, name: String, number: String) {
        val s = (sp(c).getStringSet(KEY_CONTACTS, emptySet()) ?: emptySet()).toMutableSet()
        s.remove("$name$SEP$number")
        sp(c).edit().putStringSet(KEY_CONTACTS, s).apply()
    }

    // ---- Always-blocked apps ----
    fun blockedApps(c: Context): Set<String> =
        sp(c).getStringSet(KEY_BLOCKED, emptySet())?.toSet() ?: emptySet()

    fun setBlocked(c: Context, pkg: String, blocked: Boolean) {
        val s = blockedApps(c).toMutableSet()
        if (blocked) s.add(pkg) else s.remove(pkg)
        sp(c).edit().putStringSet(KEY_BLOCKED, s).apply()
    }

    // ---- Daily limits (minutes per package), stored as "pkg=minutes" ----
    fun limits(c: Context): Map<String, Int> {
        val raw = sp(c).getStringSet(KEY_LIMITS, emptySet()) ?: emptySet()
        val out = HashMap<String, Int>()
        for (entry in raw) {
            val i = entry.lastIndexOf('=')
            if (i <= 0) continue
            val mins = entry.substring(i + 1).toIntOrNull() ?: continue
            out[entry.substring(0, i)] = mins
        }
        return out
    }

    fun setLimit(c: Context, pkg: String, minutes: Int?) {
        val m = limits(c).toMutableMap()
        if (minutes == null) m.remove(pkg) else m[pkg] = minutes
        sp(c).edit().putStringSet(KEY_LIMITS, m.map { "${it.key}=${it.value}" }.toSet()).apply()
    }
}
