package com.stayout.app

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.Rect
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.telecom.TelecomManager
import android.telephony.TelephonyManager
import android.view.accessibility.AccessibilityEvent
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import java.text.DateFormat
import java.util.Date

/**
 * Heart of the app.
 *  - During a lock: full-screen [Overlay] over everything. Calls only get
 *    through while a call is really ringing / active (or from the built-in
 *    dialer), plus any apps you allowed. The notification panel is closed.
 *  - Scheduled locks start on their own, with a heads-up notification first.
 *  - Otherwise: block overlay for blocked apps or used-up daily limits.
 * The service is direct-boot aware, so after a restart Android starts it
 * before the phone is even unlocked and the lock is already there.
 */
class BlockerService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private var currentPkg: String? = null
    private var passUntil = 0L
    private var graceTargets: Set<String> = emptySet()
    private var ignored: Set<String> = emptySet()

    private var lastScanAt = 0L
    private var lastSiteAction = 0L
    private var clockWall = 0L
    private var clockElapsed = -1L
    private var clockSavedAt = 0L
    private var lastShortsAction = 0L
    private val pendingScan = Runnable { currentPkg?.let { scanWindow(it) } }

    private var usageCache: Map<String, Long> = emptyMap()
    private var usageCacheAt = 0L

    private lateinit var overlay: Overlay

    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == Prefs.KEY_LOCK_END) handler.post { refreshLock(currentPkg) }
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_TIME_CHANGED) checkClock()
            refreshLock(currentPkg)
        }
    }

    // 1 s while locked so you are never out for more than a moment, 5 s otherwise.
    private val ticker = object : Runnable {
        override fun run() {
            checkClock()
            checkSchedules()
            val locked = Prefs.isLocked(this@BlockerService)
            if (locked) refreshLock(currentPkg) else currentPkg?.let { check(it) }
            handler.postDelayed(this, if (locked) 1_000 else 5_000)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        overlay = Overlay(
            this,
            onLaunch = ::launchFromOverlay,
            onCall = ::placeCall,
            isInCall = ::inCall,
            onReturnToCall = ::returnToCall,
        )
        val ime = try {
            (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager)
                .enabledInputMethodList.map { it.packageName }
        } catch (e: Exception) {
            emptyList()
        }
        ignored = setOf("android") + ime
        Prefs.sp(this).registerOnSharedPreferenceChangeListener(prefListener)
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_TIME_CHANGED)
        }
        val sp = Prefs.sp(this)
        clockWall = sp.getLong(KEY_CLOCK_WALL, 0L)
        clockElapsed = sp.getLong(KEY_CLOCK_ELAPSED, -1L)
        ContextCompat.registerReceiver(this, screenReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        handler.removeCallbacks(ticker)
        handler.post(ticker)
        refreshLock(null) // reboot protection: lock comes straight back
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString() ?: return
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) {
            if (pkg == currentPkg) scanWindowThrottled(pkg)
            return
        }
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return

        if (pkg == SYSTEM_UI) {
            maybeCloseShade()
            return
        }
        if (pkg in ignored) return
        currentPkg = pkg

        if (Prefs.isLocked(this)) {
            refreshLock(pkg, fromEvent = true)
        } else {
            if (::overlay.isInitialized) overlay.hideLock()
            check(pkg)
            scanWindow(pkg)
        }
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        Prefs.sp(this).unregisterOnSharedPreferenceChangeListener(prefListener)
        try {
            unregisterReceiver(screenReceiver)
        } catch (e: Exception) {
            // not registered
        }
        if (::overlay.isInitialized) overlay.hide()
        super.onDestroy()
    }

    // ------------------------------------------------------------------ calls

    private fun hasPerm(p: String) = checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

    private fun callPackages(): Set<String> {
        val dialer = try {
            (getSystemService(TELECOM_SERVICE) as TelecomManager).defaultDialerPackage
        } catch (e: Exception) {
            null
        }
        return setOfNotNull(
            dialer,
            "com.android.phone", "com.android.server.telecom", "com.android.emergency",
            "com.android.dialer", "com.google.android.dialer", "com.android.incallui",
            "com.samsung.android.dialer", "com.samsung.android.incallui",
            "com.oplus.incallui", "com.oneplus.dialer", "com.miui.voip",
        )
    }

    /** True while a phone call is ringing or active. */
    private fun inCall(): Boolean {
        val am = getSystemService(AUDIO_SERVICE) as AudioManager
        if (am.mode == AudioManager.MODE_IN_CALL || am.mode == AudioManager.MODE_RINGTONE) return true
        if (hasPerm(Manifest.permission.READ_PHONE_STATE)) {
            try {
                return (getSystemService(TELECOM_SERVICE) as TelecomManager).isInCall
            } catch (e: SecurityException) {
                // fall through
            }
        }
        return false
    }

    private fun isEmergency(number: String): Boolean {
        val n = number.filter { it.isDigit() }
        if (n in setOf("999", "112", "911", "100", "101", "102", "108", "109")) return true
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                return (getSystemService(TELEPHONY_SERVICE) as TelephonyManager).isEmergencyNumber(number)
            } catch (e: Exception) {
                // ignore
            }
        }
        return false
    }

    private fun placeCall(number: String) {
        val clean = number.trim()
        if (clean.isEmpty()) return
        val uri = Uri.fromParts("tel", clean, null)
        val emergency = isEmergency(clean)
        val km = getSystemService(KEYGUARD_SERVICE) as KeyguardManager
        val direct = !emergency && hasPerm(Manifest.permission.CALL_PHONE)
        val intent = when {
            emergency && km.isKeyguardLocked -> Intent(Overlay.EMERGENCY_DIAL).setData(uri)
            direct -> Intent(Intent.ACTION_CALL, uri)
            else -> Intent(Intent.ACTION_DIAL, uri)
        }
        // A direct call needs only a moment; the dialer needs time for you to press Call.
        startGrace(callPackages(), if (direct) 6_000 else 45_000)
        overlay.hide()
        try {
            startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            try {
                startActivity(Intent(Intent.ACTION_DIAL, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (e2: Exception) {
                endGrace()
            }
        }
    }

    private fun returnToCall() {
        startGrace(callPackages(), 4_000)
        overlay.hide()
        try {
            (getSystemService(TELECOM_SERVICE) as TelecomManager).showInCallScreen(false)
        } catch (e: SecurityException) {
            endGrace()
        }
    }

    // ------------------------------------------------------------------ lock

    private fun startGrace(targets: Set<String>, ms: Long) {
        graceTargets = targets
        passUntil = SystemClock.elapsedRealtime() + ms
    }

    private fun endGrace() {
        passUntil = 0L
        graceTargets = emptySet()
        refreshLock(currentPkg)
    }

    private fun isPassthrough(pkg: String): Boolean {
        if (pkg in Prefs.allowedApps(this)) return true
        if (!Prefs.allowCalls(this)) return false
        if (pkg == "com.android.phone" || pkg == "com.android.emergency") return true // emergency dialer
        return pkg in callPackages() && inCall()
    }

    /**
     * fromEvent = a new window just came up. A window that isn't allowed
     * re-locks instantly; ticks only re-check the current window.
     */
    private fun refreshLock(pkg: String?, fromEvent: Boolean = false) {
        if (!::overlay.isInitialized) return
        if (!Prefs.isLocked(this)) {
            overlay.hideLock()
            return
        }
        val grace = SystemClock.elapsedRealtime() < passUntil
        if (pkg != null && (isPassthrough(pkg) || (grace && pkg in graceTargets))) {
            overlay.hide()
            return
        }
        if (grace && !fromEvent) return // something we launched is still opening
        passUntil = 0L
        overlay.showLock()
    }

    private fun launchFromOverlay(intent: Intent, targets: Set<String>) {
        startGrace(targets, 3_000)
        overlay.hide()
        try {
            startActivity(Intent(intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            endGrace()
        }
    }

    private fun maybeCloseShade() {
        if (!Prefs.isLocked(this) || !Prefs.blockShade(this)) return
        val km = getSystemService(KEYGUARD_SERVICE) as KeyguardManager
        if (km.isKeyguardLocked) return
        if (Build.VERSION.SDK_INT >= 31) {
            performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)
        } else {
            performGlobalAction(GLOBAL_ACTION_BACK)
        }
    }

    // ------------------------------------------------------------- schedules

    private fun checkSchedules() {
        val list = try {
            Schedules.all(this).filter { it.enabled }
        } catch (e: Exception) {
            return
        }
        if (list.isEmpty()) return
        val now = System.currentTimeMillis()
        val warnMin = Schedules.notifyBefore(this)
        for (s in list) {
            val end = s.activeEnd(now)
            if (end != null) {
                Prefs.lockUntil(this, end)
                continue
            }
            if (warnMin <= 0) continue
            val next = s.nextStart(now) ?: continue
            if (next - now <= warnMin * 60_000L && Schedules.notifiedFor(this, s.id) != next) {
                Schedules.setNotified(this, s.id, next)
                notifyUpcoming(next, next + s.durationMin() * 60_000L)
            }
        }
    }

    private fun notifyUpcoming(start: Long, end: Long) {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Scheduled lock warning", NotificationManager.IMPORTANCE_HIGH)
        )
        if (Build.VERSION.SDK_INT >= 33 && !hasPerm(Manifest.permission.POST_NOTIFICATIONS)) return
        val mins = ((start - System.currentTimeMillis() + 59_999) / 60_000).coerceAtLeast(1)
        val fmt = DateFormat.getTimeInstance(DateFormat.SHORT)
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_lock)
            .setContentTitle("Phone locks in $mins min")
            .setContentText("Scheduled lock ${fmt.format(Date(start))} – ${fmt.format(Date(end))}. Wrap up now.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        try {
            nm.notify(NOTIFY_ID, n)
        } catch (e: SecurityException) {
            // notifications not allowed
        }
    }

    // ------------------------------------- strict mode + Shorts / Reels

    private fun scanWindowThrottled(pkg: String) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastScanAt < 400) {
            // too soon: make sure the latest screen still gets checked
            handler.removeCallbacks(pendingScan)
            handler.postDelayed(pendingScan, 450)
            return
        }
        lastScanAt = now
        scanWindow(pkg)
    }

    /** Looks inside the current window (only for Settings, installers, YouTube, Instagram). */
    private fun scanWindow(pkg: String) {
        if (!::overlay.isInitialized || Prefs.isLocked(this)) return
        if (checkStrict(pkg)) return
        if (checkBrowser(pkg)) return
        checkShortForm(pkg)
    }

    // ------------------------------------------------------------- websites

    private fun checkBrowser(pkg: String): Boolean {
        val ids = Sites.BROWSERS[pkg] ?: return false
        val now = SystemClock.elapsedRealtime()
        if (now - lastSiteAction < 1_200) return false
        val root = rootInActiveWindow ?: return false
        if (root.packageName?.toString() != pkg) return false
        val bar = ids.firstNotNullOfOrNull { id ->
            try {
                root.findAccessibilityNodeInfosByViewId(id).firstOrNull()
            } catch (e: Exception) {
                null
            }
        } ?: return false
        if (bar.isFocused) return false // still typing an address
        val (host, path) = Sites.parse(bar.text?.toString() ?: return false) ?: return false
        val blocked = Prefs.blockedApps(this)
        val reason = Sites.reason(this, host, path) { app ->
            app in blocked || run {
                val limit = Prefs.limits(this)[app]
                limit != null && usedToday(app) >= limit * 60_000L
            }
        } ?: return false
        lastSiteAction = now
        Prefs.incStopped(this)
        performGlobalAction(GLOBAL_ACTION_BACK)
        if (reason == Sites.SHORT) {
            Toast.makeText(this, "Short videos are blocked by StayOut", Toast.LENGTH_SHORT).show()
        } else {
            performGlobalAction(GLOBAL_ACTION_HOME)
            overlay.showSite(reason, pkg)
        }
        return true
    }

    // ---------------------------------------------------------------- clock

    /**
     * Notices when the phone's clock is moved by hand (more than 2 minutes off from
     * the time that really passed) and moves running locks / strict mode with it.
     */
    private fun checkClock() {
        val wall = System.currentTimeMillis()
        val el = SystemClock.elapsedRealtime()
        if (clockElapsed in 0..el && clockWall > 0) {
            val drift = wall - (clockWall + (el - clockElapsed))
            if (kotlin.math.abs(drift) > 120_000L) Prefs.shiftForClockChange(this, drift)
        }
        clockWall = wall
        clockElapsed = el
        if (el - clockSavedAt > 60_000L) {
            clockSavedAt = el
            Prefs.sp(this).edit().putLong(KEY_CLOCK_WALL, wall).putLong(KEY_CLOCK_ELAPSED, el).apply()
        }
    }

    private fun windowHasText(vararg words: String): Boolean {
        val root = rootInActiveWindow ?: return false
        return try {
            words.any { root.findAccessibilityNodeInfosByText(it).isNotEmpty() }
        } catch (e: Exception) {
            false
        }
    }

    private fun checkStrict(pkg: String): Boolean {
        if (!Prefs.isStrict(this)) return false
        val name = getString(R.string.app_name)
        val hit = when (pkg) {
            in SETTINGS_PKGS -> windowHasText(name)
            in INSTALLER_PKGS -> windowHasText(name) && windowHasText("uninstall", "আনইনস্টল")
            else -> false
        }
        if (!hit) return false
        performGlobalAction(GLOBAL_ACTION_HOME)
        if (overlay.showStrict()) Prefs.incStopped(this)
        return true
    }

    private fun checkShortForm(pkg: String) {
        val kind = ShortForm.kindOf(pkg) ?: return
        val on = when (kind) {
            ShortForm.Kind.YT_SHORTS -> Prefs.blockShorts(this)
            ShortForm.Kind.IG_REELS -> Prefs.blockReels(this)
            ShortForm.Kind.FB_REELS -> Prefs.blockFbReels(this)
        }
        if (!on) return
        val now = SystemClock.elapsedRealtime()
        if (now - lastShortsAction < 1_200) return
        val root = rootInActiveWindow ?: return
        if (root.packageName?.toString() != pkg) return
        val dm = resources.displayMetrics
        if (!ShortForm.isPlaying(kind, pkg, root, dm.widthPixels, dm.heightPixels)) return
        lastShortsAction = now
        performGlobalAction(GLOBAL_ACTION_BACK)
        Prefs.incStopped(this)
        Toast.makeText(this, "${kind.label} blocked by StayOut", Toast.LENGTH_SHORT).show()
    }

    // ------------------------------------------------------- block / limits

    private fun usedToday(pkg: String): Long {
        val now = SystemClock.elapsedRealtime()
        if (now - usageCacheAt > 20_000) {
            usageCache = try {
                UsageHelper.todayUsage(this)
            } catch (e: Exception) {
                emptyMap()
            }
            usageCacheAt = now
        }
        return usageCache[pkg] ?: 0L
    }

    private fun check(pkg: String) {
        if (pkg == packageName || !::overlay.isInitialized) return
        val limitHit: Boolean = if (pkg in Prefs.blockedApps(this)) {
            false
        } else {
            val limit = Prefs.limits(this)[pkg] ?: return
            if (usedToday(pkg) < limit * 60_000L) return
            true
        }
        performGlobalAction(GLOBAL_ACTION_HOME)
        if (overlay.showBlock(pkg, limitHit)) Prefs.incStopped(this)
    }

    companion object {
        private const val SYSTEM_UI = "com.android.systemui"
        private const val KEY_CLOCK_WALL = "clock_wall"
        private const val KEY_CLOCK_ELAPSED = "clock_elapsed"

        private val SETTINGS_PKGS = setOf(
            "com.android.settings", "com.google.android.permissioncontroller",
            "com.android.permissioncontroller", "com.miui.securitycenter",
            "com.coloros.safecenter", "com.oplus.safecenter", "com.samsung.android.lool",
        )
        private val INSTALLER_PKGS = setOf(
            "com.google.android.packageinstaller", "com.android.packageinstaller",
            "com.samsung.android.packageinstaller", "com.miui.packageinstaller",
        )
        private const val CHANNEL = "schedule_warning"
        private const val NOTIFY_ID = 1001
    }
}
