package com.stayout.app

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Recognises full-screen short-video players: YouTube Shorts (official and
 * patched builds such as Morphe / ReVanced), Instagram Reels and Facebook Reels.
 */
object ShortForm {
    const val YOUTUBE = "com.google.android.youtube"
    const val INSTAGRAM = "com.instagram.android"
    const val FACEBOOK = "com.facebook.katana"
    const val FACEBOOK_LITE = "com.facebook.lite"

    private val YT_KNOWN = setOf(
        YOUTUBE,
        "app.morphe.android.youtube",
        "app.revanced.android.youtube",
        "com.vanced.android.youtube",
        "app.rvx.android.youtube",
        "com.google.android.apps.youtube.kids",
    )
    private val YT_IDS = listOf("reel_player_page_container", "reel_recycler", "reel_watch_player", "shorts_container")
    private val IG_IDS = listOf("clips_viewer_view_pager", "clips_viewer_container", "clips_video_container", "root_clips_layout")
    private val FB_COMPOSER = setOf(
        "FbShortsComposerAttachmentComponentSpec_STICKER",
        "FbShortsComposerAttachmentComponentSpec_GIF",
    )

    private const val RECYCLER = "androidx.recyclerview.widget.RecyclerView"
    private const val BUTTON = "android.widget.Button"
    private const val SURFACE = "android.view.SurfaceView"

    enum class Kind(val label: String) {
        YT_SHORTS("YouTube Shorts"),
        IG_REELS("Instagram Reels"),
        FB_REELS("Facebook Reels"),
    }

    /** Which kind of short video an app can show, or null if we don't watch it. */
    fun kindOf(pkg: String): Kind? = when {
        pkg in YT_KNOWN || (pkg.contains("youtube", true) && !pkg.contains("music", true)) -> Kind.YT_SHORTS
        pkg == INSTAGRAM -> Kind.IG_REELS
        pkg == FACEBOOK || pkg == FACEBOOK_LITE -> Kind.FB_REELS
        else -> null
    }

    /** True when a full-screen short-video player is on screen in [root]. */
    fun isPlaying(kind: Kind, pkg: String, root: AccessibilityNodeInfo, screenW: Int, screenH: Int): Boolean =
        when (kind) {
            // Patched YouTube builds may report view ids under either package name.
            Kind.YT_SHORTS -> hasBigViewId(root, YT_IDS.flatMap { listOf("$pkg:id/$it", "$YOUTUBE:id/$it") }.distinct(), screenH)
            Kind.IG_REELS -> hasBigViewId(root, IG_IDS.map { "$INSTAGRAM:id/$it" }, screenH)
            Kind.FB_REELS ->
                if (pkg == FACEBOOK_LITE) hasBigViewId(root, listOf("$FACEBOOK_LITE:id/video_view"), screenH)
                else facebookReels(root, screenW, screenH)
        }

    /** Only a player taller than 60% of the screen counts, so feed shelves are left alone. */
    private fun hasBigViewId(root: AccessibilityNodeInfo, ids: List<String>, screenH: Int): Boolean {
        val r = Rect()
        return ids.any { id ->
            try {
                root.findAccessibilityNodeInfosByViewId(id).any { n ->
                    n.getBoundsInScreen(r)
                    n.isVisibleToUser && r.height() > screenH * 0.6
                }
            } catch (e: Exception) {
                false
            }
        }
    }

    private fun isBig(n: AccessibilityNodeInfo, w: Int, h: Int, r: Rect): Boolean {
        n.getBoundsInScreen(r)
        return r.width() >= w * 0.9 && r.height() >= h * 0.75
    }

    /**
     * Facebook has no stable view ids, so three signs are checked:
     * 1. labels that only exist inside the Reels viewer,
     * 2. the "Reels" tab being the selected one (English),
     * 3. any language: a full-screen scrolling list holding a full-screen
     *    long-pressable item that holds a full-screen video surface.
     */
    private fun facebookReels(root: AccessibilityNodeInfo, w: Int, h: Int): Boolean {
        val r = Rect()
        val stack = ArrayDeque<AccessibilityNodeInfo>()
        stack.addLast(root)
        var seen = 0
        while (stack.isNotEmpty() && seen < 2500) {
            val n = stack.removeLast()
            seen++
            if (!n.isVisibleToUser) continue
            val desc = n.contentDescription?.toString()
            if (desc != null) {
                if (FB_COMPOSER.any { desc.equals(it, ignoreCase = true) }) return true
                if (n.isSelected && desc.startsWith("Reels,", ignoreCase = true)) return true
            }
            if (n.className?.toString() == RECYCLER && n.isScrollable && isBig(n, w, h, r)) {
                val viewer = findBelow(n) { b ->
                    b.className?.toString() == BUTTON && b.isLongClickable && isBig(b, w, h, r) &&
                        findBelow(b) { s -> s.className?.toString() == SURFACE && isBig(s, w, h, r) } != null
                }
                if (viewer != null) return true
            }
            for (i in 0 until n.childCount) n.getChild(i)?.let { stack.addLast(it) }
        }
        return false
    }

    /** First visible node under [parent] (not itself) that matches [test]. */
    private fun findBelow(parent: AccessibilityNodeInfo, test: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo? {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        for (i in 0 until parent.childCount) parent.getChild(i)?.let { queue.addLast(it) }
        var seen = 0
        while (queue.isNotEmpty() && seen < 800) {
            val n = queue.removeFirst()
            seen++
            if (!n.isVisibleToUser) continue
            if (test(n)) return n
            for (i in 0 until n.childCount) n.getChild(i)?.let { queue.addLast(it) }
        }
        return null
    }
}
