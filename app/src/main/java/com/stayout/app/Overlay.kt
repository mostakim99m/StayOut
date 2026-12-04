package com.stayout.app

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.graphics.Point
import android.graphics.PorterDuff
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Full-screen window drawn by the accessibility service, in the "Midnight" look.
 * Sized from the real screen (plus a margin) so it covers the navigation /
 * gesture area and the lock-screen shortcuts on every phone.
 *
 * Screens: LOCK (ring countdown), DIALER (call-only keypad), BLOCK (app blocked,
 * daily limit used up, or strict mode).
 */
class Overlay(
    private val service: AccessibilityService,
    private val onLaunch: (Intent, Set<String>) -> Unit,
    private val onCall: (String) -> Unit,
    private val isInCall: () -> Boolean,
    private val onReturnToCall: () -> Unit,
) {
    private enum class Mode { LOCK, DIALER, BLOCK }

    private val wm = service.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val handler = Handler(Looper.getMainLooper())
    private var frame: FrameLayout? = null
    private var mode: Mode? = null
    private var blockKey: String? = null
    private var timeText: TextView? = null
    private var timePrefix = ""
    private var timeSuffix = ""
    private var ring: RingView? = null
    private var returnPill: View? = null

    private val tick = object : Runnable {
        override fun run() {
            if (mode != Mode.LOCK && mode != Mode.DIALER) return
            val end = Prefs.lockEndTime(service)
            val left = end - System.currentTimeMillis()
            if (left <= 0) {
                hide()
                return
            }
            timeText?.text = timePrefix + formatClock(left) + timeSuffix
            val total = (end - Prefs.lockStartTime(service)).coerceAtLeast(1L)
            ring?.progress = left.toFloat() / total.toFloat()
            returnPill?.visibility = if (isInCall()) View.VISIBLE else View.GONE
            handler.postDelayed(this, 1000)
        }
    }

    // ------------------------------------------------------------ public

    fun showLock() {
        if (mode == Mode.LOCK || mode == Mode.DIALER) return
        if (!ensureFrame(BG)) return
        setContent(buildLock())
        mode = Mode.LOCK
        restartTick()
    }

    /** Returns true when the screen was newly shown (used for the "times stopped" count). */
    fun showBlock(pkg: String, limit: Boolean): Boolean {
        if (mode == Mode.LOCK || mode == Mode.DIALER) return false
        if (mode == Mode.BLOCK && blockKey == pkg) return false
        if (!ensureFrame(BLOCK_BG)) return false
        setContent(buildBlock(pkg, limit))
        mode = Mode.BLOCK
        blockKey = pkg
        return true
    }

    fun showSite(domain: String, browserPkg: String): Boolean {
        if (mode == Mode.LOCK || mode == Mode.DIALER) return false
        if (mode == Mode.BLOCK && blockKey == "site:$domain") return false
        if (!ensureFrame(BLOCK_BG)) return false
        setContent(buildSite(domain, browserPkg))
        mode = Mode.BLOCK
        blockKey = "site:$domain"
        return true
    }

    fun showStrict(): Boolean {
        if (mode == Mode.LOCK || mode == Mode.DIALER) return false
        if (mode == Mode.BLOCK && blockKey == STRICT) return false
        if (!ensureFrame(BG)) return false
        setContent(buildStrict())
        mode = Mode.BLOCK
        blockKey = STRICT
        return true
    }

    fun hideLock() {
        if (mode == Mode.LOCK || mode == Mode.DIALER) hide()
    }

    fun hide() {
        handler.removeCallbacks(tick)
        frame?.let {
            try {
                wm.removeView(it)
            } catch (e: Exception) {
                // already gone
            }
        }
        frame = null
        mode = null
        blockKey = null
        timeText = null
        ring = null
        returnPill = null
    }

    // ------------------------------------------------------------ window

    private fun restartTick() {
        handler.removeCallbacks(tick)
        handler.post(tick)
    }

    private fun longSide(): Int {
        val p = Point()
        if (Build.VERSION.SDK_INT >= 30) {
            val b = wm.maximumWindowMetrics.bounds
            p.set(b.width(), b.height())
        } else {
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealSize(p)
        }
        return maxOf(p.x, p.y)
    }

    private fun ensureFrame(bg: Int): Boolean {
        frame?.let {
            it.setBackgroundColor(bg)
            return true
        }
        val extra = dp(240)
        val f = FrameLayout(service).apply {
            setBackgroundColor(bg)
            isClickable = true // swallow every touch
            isFocusable = false
            setPadding(0, 0, 0, extra) // keeps the content centred on the real screen
        }
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            longSide() + extra,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_LAYOUT_INSET_DECOR,
            PixelFormat.OPAQUE
        )
        lp.gravity = Gravity.TOP or Gravity.START
        if (Build.VERSION.SDK_INT >= 30) {
            lp.fitInsetsTypes = 0
            lp.fitInsetsSides = 0
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        } else if (Build.VERSION.SDK_INT >= 28) {
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        return try {
            wm.addView(f, lp)
            frame = f
            true
        } catch (e: Exception) {
            false
        }
    }

    private fun setContent(v: View) {
        val f = frame ?: return
        f.removeAllViews()
        f.addView(
            v,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        )
    }

    // ------------------------------------------------------------ helpers

    private fun dp(v: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), service.resources.displayMetrics
    ).toInt()

    private val wrap = ViewGroup.LayoutParams.WRAP_CONTENT
    private val match = ViewGroup.LayoutParams.MATCH_PARENT

    private fun lp(w: Int, h: Int, top: Int = 0, bottom: Int = 0) =
        LinearLayout.LayoutParams(w, h).apply {
            topMargin = dp(top)
            bottomMargin = dp(bottom)
        }

    private fun text(
        t: String, sp: Float, color: Int = TEXT, style: Int = Typeface.NORMAL,
        family: String = "sans-serif", spacing: Float = 0f,
    ) = TextView(service).apply {
        text = t
        setTextColor(color)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        typeface = Typeface.create(family, style)
        gravity = Gravity.CENTER
        letterSpacing = spacing
    }

    private fun icon(res: Int, color: Int, size: Int) = ImageView(service).apply {
        setImageResource(res)
        setColorFilter(color, PorterDuff.Mode.SRC_IN)
        layoutParams = LinearLayout.LayoutParams(dp(size), dp(size))
    }

    private fun rounded(color: Int, radius: Int, stroke: Int? = null) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
        if (stroke != null) setStroke(dp(1), stroke)
    }

    private fun oval(color: Int) = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(color)
    }

    /** Pill-shaped button: optional icon + label. */
    private fun pill(
        label: String, bg: Int, fg: Int, height: Int, iconRes: Int? = null, iconColor: Int = fg,
        stroke: Int? = null, bold: Boolean = false, onClick: () -> Unit,
    ) = LinearLayout(service).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER
        background = rounded(bg, height / 2, stroke)
        setPadding(dp(20), 0, dp(20), 0)
        contentDescription = label
        if (iconRes != null) {
            addView(icon(iconRes, iconColor, 20))
            addView(View(service), LinearLayout.LayoutParams(dp(10), 1))
        }
        addView(text(label, 16f, fg, if (bold) Typeface.BOLD else Typeface.NORMAL, "sans-serif-medium"))
        isClickable = true
        setOnClickListener { onClick() }
    }

    private fun column(padH: Int, padV: Int) = LinearLayout(service).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        setPadding(dp(padH), dp(padV), dp(padH), dp(padV))
    }

    // ------------------------------------------------------------ LOCK

    private fun buildLock(): View {
        val col = column(28, 32)
        val end = Prefs.lockEndTime(service)

        val ringBox = FrameLayout(service)
        val r = RingView(service, dp(10).toFloat(), RING_TRACK, ACCENT)
        ring = r
        ringBox.addView(r, FrameLayout.LayoutParams(match, match))
        val inner = LinearLayout(service).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }
        inner.addView(icon(R.drawable.ic_lock, MINT, 26))
        val time = text(formatClock(end - System.currentTimeMillis()), 54f, TEXT, Typeface.NORMAL, "sans-serif-light")
        timePrefix = ""
        timeSuffix = ""
        timeText = time
        inner.addView(time)
        inner.addView(text("until " + DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(end)), 14f, DIM))
        ringBox.addView(inner, FrameLayout.LayoutParams(match, match, Gravity.CENTER))
        col.addView(ringBox, LinearLayout.LayoutParams(dp(250), dp(250)))

        col.addView(text("Phone locked", 26f, TEXT, Typeface.BOLD), lp(wrap, wrap, top = 22))
        col.addView(text("Put the phone down. You've got this.", 15f, DIM), lp(wrap, wrap, top = 6))

        val ret = pill("Return to call", MINT, BG, 54, R.drawable.ic_phone, bold = true) { onReturnToCall() }
        ret.visibility = if (isInCall()) View.VISIBLE else View.GONE
        returnPill = ret
        col.addView(ret, lp(match, dp(54), top = 28))

        if (Prefs.allowCalls(service)) {
            col.addView(
                pill("Make a call", CARD, TEXT, 54, R.drawable.ic_phone, MINT, OUTLINE) { showDialer() },
                lp(match, dp(54), top = 12)
            )
        }

        val pm = service.packageManager
        val allowed = Prefs.allowedApps(service).mapNotNull { pkg ->
            pm.getLaunchIntentForPackage(pkg)?.let { Triple(pkg, AppList.label(service, pkg), it) }
        }.sortedBy { it.second.lowercase() }
        for (pair in allowed.chunked(2)) {
            val row = LinearLayout(service).apply { orientation = LinearLayout.HORIZONTAL }
            pair.forEachIndexed { i, (pkg, name, intent) ->
                val b = pill(name, TRANSPARENT, TEXT, 48, stroke = OUTLINE) { onLaunch(intent, setOf(pkg)) }
                row.addView(b, LinearLayout.LayoutParams(0, dp(48), 1f).apply {
                    if (i == 1) marginStart = dp(10)
                })
            }
            if (pair.size == 1) row.addView(View(service), LinearLayout.LayoutParams(0, 1, 1f).apply { marginStart = dp(10) })
            col.addView(row, lp(match, wrap, top = 10))
        }

        val streak = Stats.streak(service)
        val week = formatMinutes(Stats.focusedThisWeek(service)).uppercase()
        val line = if (streak > 1) "DAY $streak STREAK · $week FOCUSED THIS WEEK" else "$week FOCUSED THIS WEEK"
        col.addView(text(line, 12f, DIM, spacing = 0.08f), lp(wrap, wrap, top = 22))
        return col
    }

    // ------------------------------------------------------------ DIALER

    private fun showDialer() {
        if (frame == null) return
        setContent(buildDialer())
        mode = Mode.DIALER
        restartTick()
    }

    private fun backToLock() {
        if (frame == null) return
        setContent(buildLock())
        mode = Mode.LOCK
        restartTick()
    }

    private fun buildDialer(): View {
        val col = column(24, 24)
        ring = null
        returnPill = null

        val status = LinearLayout(service).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = rounded(CARD, 16)
            setPadding(dp(12), dp(6), dp(12), dp(6))
        }
        status.addView(icon(R.drawable.ic_lock, MINT, 14))
        status.addView(View(service), LinearLayout.LayoutParams(dp(8), 1))
        val t = text("", 13f, DIM)
        timePrefix = "Locked · "
        timeSuffix = " left · calls only"
        timeText = t
        status.addView(t)
        col.addView(status)

        val number = StringBuilder()
        val display = text("", 34f, TEXT, Typeface.NORMAL, "sans-serif-medium", 0.03f).apply {
            minHeight = dp(48)
            hint = "Enter number"
            setHintTextColor(0x66E8EAFF)
        }
        fun refresh() {
            display.text = number.toString()
        }
        col.addView(display, lp(match, wrap, top = 14))

        val contacts = Prefs.quickContacts(service)
        if (contacts.isNotEmpty()) {
            val row = LinearLayout(service).apply { orientation = LinearLayout.HORIZONTAL }
            for ((name, num) in contacts) {
                row.addView(
                    pill(name, CARD, TEXT, 40, stroke = OUTLINE) { onCall(num) },
                    LinearLayout.LayoutParams(wrap, dp(40)).apply { marginEnd = dp(8) }
                )
            }
            val scroll = HorizontalScrollView(service).apply {
                isHorizontalScrollBarEnabled = false
                addView(row)
            }
            col.addView(scroll, lp(wrap, wrap, top = 12))
        }

        val keys = listOf(
            listOf("1" to "", "2" to "ABC", "3" to "DEF"),
            listOf("4" to "GHI", "5" to "JKL", "6" to "MNO"),
            listOf("7" to "PQRS", "8" to "TUV", "9" to "WXYZ"),
            listOf("*" to "", "0" to "+", "#" to ""),
        )
        val pad = LinearLayout(service).apply { orientation = LinearLayout.VERTICAL }
        for (rowKeys in keys) {
            val r = LinearLayout(service).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
            }
            for ((k, sub) in rowKeys) {
                val key = LinearLayout(service).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    background = oval(KEY)
                    contentDescription = k
                    isClickable = true
                    addView(text(k, 28f, TEXT, Typeface.NORMAL, "sans-serif-light"))
                    addView(text(sub, 9f, DIM, Typeface.BOLD, spacing = 0.1f).apply { minHeight = dp(11) })
                    setOnClickListener {
                        if (number.length < 20) {
                            number.append(k)
                            refresh()
                        }
                    }
                }
                if (k == "0") {
                    key.setOnLongClickListener {
                        number.append('+')
                        refresh()
                        true
                    }
                }
                r.addView(key, LinearLayout.LayoutParams(dp(72), dp(72)).apply {
                    setMargins(dp(9), dp(6), dp(9), dp(6))
                })
            }
            pad.addView(r)
        }
        col.addView(pad, lp(wrap, wrap, top = 10))

        val actions = LinearLayout(service).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        fun round(res: Int, bg: Int, fg: Int, size: Int, desc: String, onClick: () -> Unit) =
            FrameLayout(service).apply {
                background = oval(bg)
                contentDescription = desc
                isClickable = true
                val isz = if (size > 60) 28 else 22
                addView(icon(res, fg, isz), FrameLayout.LayoutParams(dp(isz), dp(isz), Gravity.CENTER))
                setOnClickListener { onClick() }
            }
        actions.addView(round(R.drawable.ic_back, CARD, TEXT, 56, "Back to lock screen") { backToLock() },
            LinearLayout.LayoutParams(dp(56), dp(56)))
        actions.addView(round(R.drawable.ic_phone, MINT, BG, 76, "Call") {
            if (number.isNotEmpty()) onCall(number.toString())
        }, LinearLayout.LayoutParams(dp(76), dp(76)).apply { setMargins(dp(30), 0, dp(30), 0) })
        val del = round(R.drawable.ic_backspace, CARD, TEXT, 56, "Delete digit") {
            if (number.isNotEmpty()) {
                number.deleteCharAt(number.length - 1)
                refresh()
            }
        }
        del.setOnLongClickListener {
            number.setLength(0)
            refresh()
            true
        }
        actions.addView(del, LinearLayout.LayoutParams(dp(56), dp(56)))
        col.addView(actions, lp(wrap, wrap, top = 10))

        col.addView(
            pill("Emergency 999", TRANSPARENT, DANGER_TEXT, 44, stroke = DANGER) { onCall("999") },
            lp(wrap, dp(44), top = 16)
        )
        return col
    }

    // ------------------------------------------------------------ BLOCK

    private fun buildBlock(pkg: String, limit: Boolean): View {
        val col = column(32, 40)
        val name = AppList.label(service, pkg)

        val iconBox = FrameLayout(service)
        val appIcon = try {
            service.packageManager.getApplicationIcon(pkg)
        } catch (e: Exception) {
            null
        }
        if (appIcon != null) {
            iconBox.addView(ImageView(service).apply { setImageDrawable(appIcon) }, FrameLayout.LayoutParams(dp(88), dp(88)))
        }
        val badge = FrameLayout(service).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(DANGER)
                setStroke(dp(3), BLOCK_BG)
            }
            addView(icon(R.drawable.ic_x, BLOCK_BG, 18), FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER))
        }
        iconBox.addView(badge, FrameLayout.LayoutParams(dp(38), dp(38), Gravity.BOTTOM or Gravity.END))
        col.addView(iconBox, LinearLayout.LayoutParams(dp(104), dp(104)))

        col.addView(text(if (limit) "Time's up" else "$name is blocked", 28f, BLOCK_TEXT, Typeface.BOLD), lp(wrap, wrap, top = 24))
        col.addView(
            text(
                if (limit) "You've used today's limit for $name.\nIt opens again after midnight."
                else "You chose to keep this app out of your day.",
                16f, BLOCK_DIM
            ).apply { setLineSpacing(0f, 1.3f) },
            lp(wrap, wrap, top = 10)
        )

        val stats = LinearLayout(service).apply {
            orientation = LinearLayout.HORIZONTAL
            background = rounded(BLOCK_CARD, 16)
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }
        fun stat(value: String, label: String) = LinearLayout(service).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            addView(text(value, 22f, BLOCK_TEXT, Typeface.BOLD))
            addView(text(label, 12f, BLOCK_DIM))
        }
        stats.addView(stat(Prefs.stoppedOn(service, 0).toString(), "times stopped today"), LinearLayout.LayoutParams(0, wrap, 1f))
        stats.addView(View(service).apply { setBackgroundColor(BLOCK_LINE) }, LinearLayout.LayoutParams(dp(1), match))
        stats.addView(stat(Prefs.stoppedThisWeek(service).toString(), "stopped this week"), LinearLayout.LayoutParams(0, wrap, 1f))
        col.addView(stats, lp(match, wrap, top = 22))

        col.addView(goHome(), lp(match, dp(56), top = 32))
        return col
    }

    private fun buildSite(domain: String, browserPkg: String): View {
        val col = column(32, 40)
        val iconBox = FrameLayout(service)
        val appIcon = try {
            service.packageManager.getApplicationIcon(browserPkg)
        } catch (e: Exception) {
            null
        }
        if (appIcon != null) {
            iconBox.addView(ImageView(service).apply { setImageDrawable(appIcon) }, FrameLayout.LayoutParams(dp(88), dp(88)))
        }
        val badge = FrameLayout(service).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(DANGER)
                setStroke(dp(3), BLOCK_BG)
            }
            addView(icon(R.drawable.ic_x, BLOCK_BG, 18), FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER))
        }
        iconBox.addView(badge, FrameLayout.LayoutParams(dp(38), dp(38), Gravity.BOTTOM or Gravity.END))
        col.addView(iconBox, LinearLayout.LayoutParams(dp(104), dp(104)))
        col.addView(text("$domain is blocked", 28f, BLOCK_TEXT, Typeface.BOLD), lp(wrap, wrap, top = 24))
        col.addView(
            text("This website is on your block list, in every browser.", 16f, BLOCK_DIM)
                .apply { setLineSpacing(0f, 1.3f) },
            lp(wrap, wrap, top = 10)
        )
        col.addView(goHome(), lp(match, dp(56), top = 32))
        return col
    }

    private fun goHome() = pill("Go home", ACCENT, BG, 56, bold = true) {
        hide()
        service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
    }

    private fun buildStrict(): View {
        val col = column(28, 40)
        val end = Prefs.strictEndTime(service)
        val left = (end - System.currentTimeMillis()).coerceAtLeast(0L)

        val shield = FrameLayout(service).apply {
            background = rounded(SHIELD_BG, 28)
            addView(icon(R.drawable.ic_shield_check, MINT, 56), FrameLayout.LayoutParams(dp(56), dp(56), Gravity.CENTER))
        }
        col.addView(shield, LinearLayout.LayoutParams(dp(96), dp(96)))
        col.addView(text("Strict mode is on", 28f, TEXT, Typeface.BOLD), lp(wrap, wrap, top = 20))
        val until = SimpleDateFormat("EEE d MMM, h:mm a", Locale.getDefault()).format(Date(end))
        col.addView(text("until $until", 15f, DIM), lp(wrap, wrap, top = 6))

        val boxes = LinearLayout(service).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val mins = left / 60_000L
        listOf(mins / 1440 to "DAYS", (mins % 1440) / 60 to "HOURS", mins % 60 to "MIN").forEachIndexed { i, (v, l) ->
            val b = LinearLayout(service).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                background = rounded(CARD, 14)
                setPadding(0, dp(10), 0, dp(10))
                addView(text(v.toString(), 26f, TEXT, Typeface.BOLD))
                addView(text(l, 11f, DIM))
            }
            boxes.addView(b, LinearLayout.LayoutParams(dp(76), wrap).apply { if (i > 0) marginStart = dp(10) })
        }
        col.addView(boxes, lp(wrap, wrap, top = 18))

        val list = LinearLayout(service).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(CARD, 18)
            setPadding(dp(16), dp(12), dp(16), dp(12))
        }
        list.addView(text("UNTIL THEN YOU CAN'T", 12f, ACCENT, Typeface.BOLD, spacing = 0.1f).apply {
            gravity = Gravity.START
        }, lp(wrap, wrap, bottom = 4))
        for (item in listOf(
            "Unblock apps", "Remove or raise limits", "Turn off schedules",
            "Turn off Shorts / Reels blocking", "Turn off or uninstall StayOut",
        )) {
            val row = LinearLayout(service).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(6), 0, dp(6))
            }
            row.addView(icon(R.drawable.ic_x, DANGER_TEXT, 16))
            row.addView(text(item, 15f, TEXT).apply { gravity = Gravity.START }, LinearLayout.LayoutParams(wrap, wrap).apply {
                marginStart = dp(10)
            })
            list.addView(row)
        }
        col.addView(list, lp(match, wrap, top = 18))
        col.addView(text("You set this to protect your time. Future you says thanks.", 14f, DIM), lp(wrap, wrap, top = 18))
        col.addView(goHome(), lp(match, dp(56), top = 18))
        return col
    }

    companion object {
        private const val STRICT = "strict"
        private const val BG = 0xFF0B0D1F.toInt()
        private const val CARD = 0xFF181C3D.toInt()
        private const val KEY = 0xFF1B2050.toInt()
        private const val RING_TRACK = 0xFF1B2050.toInt()
        private const val OUTLINE = 0xFF3B4185.toInt()
        private const val TEXT = 0xFFE8EAFF.toInt()
        private const val DIM = 0xFFA2A8D6.toInt()
        private const val ACCENT = 0xFF8C9EFF.toInt()
        private const val MINT = 0xFF64FFDA.toInt()
        private const val DANGER = 0xFFFF7A85.toInt()
        private const val DANGER_TEXT = 0xFFFF9AA2.toInt()
        private const val TRANSPARENT = 0x00000000
        private const val SHIELD_BG = 0xFF123A3A.toInt()
        private const val BLOCK_BG = 0xFF140B1A.toInt()
        private const val BLOCK_CARD = 0xFF22152B.toInt()
        private const val BLOCK_LINE = 0xFF3A2645.toInt()
        private const val BLOCK_TEXT = 0xFFF3E8F0.toInt()
        private const val BLOCK_DIM = 0xFFC9B3C4.toInt()
        const val EMERGENCY_DIAL = "com.android.phone.EmergencyDialer.DIAL"
    }
}
