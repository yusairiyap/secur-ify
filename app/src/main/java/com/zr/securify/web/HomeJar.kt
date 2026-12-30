package com.zr.securify.web

import android.webkit.CookieManager
import android.webkit.WebView
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.zr.securify.core.ProfileList
import com.zr.securify.core.Profiles
import com.zr.securify.core.Shared

/**
 * Where the normal tabs of the open profile keep cookies and site data, so being signed in to a site
 * in one profile doesn't carry over to another. On an old WebView, without profiles of its own, all share one.
 */
object HomeJar {
    private const val PREFIX = "user_"

    /** The same until the app starts again, or tabs opened after sharing changed would be signed in elsewhere than the ones before. */
    val name: String by lazy {
        if (Profiles.openId == ProfileList.FIRST || Shared.SIGNINS in Profiles.shared || !Features.multiProfile) TabHolder.DEFAULT_PROFILE else PREFIX + Profiles.openId
    }

    /** Has to come before anything else is done with [wv]. */
    fun wear(wv: WebView) {
        val n = name
        if (n == TabHolder.DEFAULT_PROFILE) return
        ProfileStore.getInstance().getOrCreateProfile(n)
        WebViewCompat.setProfile(wv, n)
    }

    private var roomy = false

    /**
     * More room on the phone for what sites let the browser keep. The page engine's own limit for apps is small, so with
     * a few heavy sites the first ones were pushed out again and came over the network each time.
     */
    fun roomier() {
        if (roomy) return
        roomy = true
        if (!Features.multiProfile || !WebViewFeature.isFeatureSupported(WebViewFeature.HTTP_CACHE_MANAGER)) return
        runCatching {
            val cache = ProfileStore.getInstance().getOrCreateProfile(name).httpCache
            val was = cache.quotaBytes
            if (was < ROOM) cache.setQuotaBytes(ROOM)
            com.zr.securify.Diag.log("info", "pages", "Room for saved pages: ${cache.quotaBytes shr 20} MB, before ${was shr 20} MB")
        }
    }

    private const val ROOM = 256L * 1024 * 1024

    val cookies: CookieManager
        get() = name.let { n -> if (n == TabHolder.DEFAULT_PROFILE) CookieManager.getInstance() else ProfileStore.getInstance().getOrCreateProfile(n).cookieManager }

    /** Whether [jar] belonged to a profile that has been deleted. */
    fun orphan(jar: String): Boolean {
        val id = when {
            jar.startsWith(PREFIX) -> jar.removePrefix(PREFIX)
            jar.startsWith("extensions_") -> jar.removePrefix("extensions_")
            else -> return false
        }
        return Profiles.list.none { it.id == id }
    }
}
