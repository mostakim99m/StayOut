package com.stayout.app

import android.content.Context
import java.net.URI

/** Website blocking in browsers: the sites of blocked apps, plus the person's own list. */
object Sites {
    /** Browsers we can read the address bar of, with the view id of that bar. */
    val BROWSERS: Map<String, List<String>> = mapOf(
        "com.android.chrome" to listOf("url_bar"),
        "com.chrome.beta" to listOf("url_bar"),
        "com.brave.browser" to listOf("url_bar"),
        "com.microsoft.emmx" to listOf("url_bar"),
        "com.kiwibrowser.browser" to listOf("url_bar"),
        "com.vivaldi.browser" to listOf("url_bar"),
        "com.sec.android.app.sbrowser" to listOf("location_bar_edit_text"),
        "org.mozilla.firefox" to listOf("mozac_browser_toolbar_url_view", "url_bar_title"),
        "org.mozilla.focus" to listOf("display_url"),
        "com.opera.browser" to listOf("url_field"),
        "com.opera.mini.native" to listOf("url_field"),
        "com.mi.globalbrowser" to listOf("url"),
        "com.duckduckgo.mobile.android" to listOf("omnibarTextInput"),
    ).mapValues { (pkg, ids) -> ids.map { "$pkg:id/$it" } }

    /** Websites that belong to well-known apps: blocking the app blocks these too. */
    private val APP_SITES: Map<String, List<String>> = mapOf(
        "com.facebook.katana" to listOf("facebook.com", "fb.com", "fb.watch"),
        "com.facebook.lite" to listOf("facebook.com", "fb.com", "fb.watch"),
        "com.facebook.orca" to listOf("messenger.com"),
        "com.instagram.android" to listOf("instagram.com"),
        "com.google.android.youtube" to listOf("youtube.com", "youtu.be"),
        "app.morphe.android.youtube" to listOf("youtube.com", "youtu.be"),
        "com.zhiliaoapp.musically" to listOf("tiktok.com"),
        "com.ss.android.ugc.trill" to listOf("tiktok.com"),
        "com.twitter.android" to listOf("x.com", "twitter.com"),
        "com.snapchat.android" to listOf("snapchat.com"),
        "com.reddit.frontpage" to listOf("reddit.com"),
        "com.pinterest" to listOf("pinterest.com"),
        "com.netflix.mediaclient" to listOf("netflix.com"),
        "com.linkedin.android" to listOf("linkedin.com"),
        "org.telegram.messenger" to listOf("web.telegram.org"),
        "com.whatsapp" to listOf("web.whatsapp.com"),
    )

    /** "https://www.Facebook.com/x" or "facebook.com/x" → host "facebook.com" and path "/x". */
    fun parse(raw: String): Pair<String, String>? {
        val t = raw.trim().lowercase()
        if (t.isEmpty() || t.contains(' ')) return null
        return try {
            val uri = URI(if ("://" in t) t else "https://$t")
            val host = uri.host?.removePrefix("www.")?.removePrefix("m.") ?: return null
            if (!host.contains('.')) return null
            host to (uri.rawPath ?: "")
        } catch (e: Exception) {
            null
        }
    }

    /** Clean a typed domain for the list: "https://www.Site.com/page" → "site.com". */
    fun normalize(input: String): String? = parse(input)?.first

    private fun matches(host: String, domain: String) = host == domain || host.endsWith(".$domain")

    /** Why this page is blocked, or null. "short" = only the short-video part of the site. */
    fun reason(c: Context, host: String, path: String, appBlocked: (String) -> Boolean): String? {
        Prefs.blockedSites(c).firstOrNull { matches(host, it) }?.let { return it }
        for ((pkg, domains) in APP_SITES) {
            val d = domains.firstOrNull { matches(host, it) } ?: continue
            if (appBlocked(pkg)) return d
        }
        val p = path.lowercase()
        if (Prefs.blockShorts(c) && (matches(host, "youtube.com")) && p.startsWith("/shorts")) return SHORT
        if (Prefs.blockReels(c) && matches(host, "instagram.com") && (p.startsWith("/reels") || p.startsWith("/reel/"))) return SHORT
        if (Prefs.blockFbReels(c) && matches(host, "facebook.com") && (p.startsWith("/reel") || p.startsWith("/watch/reels"))) return SHORT
        return null
    }

    const val SHORT = "#short"
}
