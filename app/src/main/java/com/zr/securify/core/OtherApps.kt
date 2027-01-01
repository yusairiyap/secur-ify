package com.zr.securify.core

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri

/** Where a link that isn't a web page leads: the app's [name] and [icon], as far as Android tells. */
class OtherApp(val name: String?, val icon: Bitmap?, val packages: List<String>)

/** Links that open another app: a shop's own app, the Play Store, a call, a mail. */
object OtherApps {
    /** What to start for [url], or null when it isn't a link at all. */
    fun intent(url: String): Intent? = runCatching {
        // A page only gets to say what to open, never which part of an app.
        if (url.startsWith("intent:")) Intent.parseUri(url, Intent.URI_INTENT_SCHEME).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
            component = null
            selector = null
        } else Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE)
    }.getOrNull()

    /** Looks up which app opens [url]. Several get their names listed, and no icon: Android asks which one. */
    fun find(context: Context, url: String): OtherApp {
        val i = intent(url) ?: return OtherApp(null, null, emptyList())
        val pm = context.packageManager
        val all = runCatching { pm.queryIntentActivities(i, PackageManager.MATCH_DEFAULT_ONLY) }.getOrDefault(emptyList())
            .filter { it.activityInfo.packageName != context.packageName }.distinctBy { it.activityInfo.packageName }
        val usual = runCatching { pm.resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY) }.getOrNull()?.activityInfo?.packageName
        val one = all.firstOrNull { it.activityInfo.packageName == usual } ?: all.singleOrNull()
        if (one != null) return OtherApp(one.activityInfo.applicationInfo.loadLabel(pm).toString(), picture(context, one.activityInfo.applicationInfo.loadIcon(pm)), listOf(one.activityInfo.packageName))
        if (all.isNotEmpty()) return OtherApp(listed(all.map { it.activityInfo.applicationInfo.loadLabel(pm).toString() }), null, all.map { it.activityInfo.packageName })
        // Android keeps some apps to itself. The link can still say whose it is.
        return OtherApp(usualName(scheme(i, url), i.`package`), null, listOfNotNull(i.`package`))
    }

    fun scheme(i: Intent?, url: String): String = (i?.data?.scheme ?: url.substringBefore(':')).lowercase()

    internal fun listed(names: List<String>): String = names.distinct().let {
        when {
            it.size > 3 -> it.take(2).joinToString(", ") + " or another app"
            it.size > 1 -> it.dropLast(1).joinToString(", ") + " or " + it.last()
            else -> it.first()
        }
    }

    internal fun usualName(scheme: String, pkg: String?): String? = when {
        scheme == "market" || pkg == STORE -> "Play Store"
        scheme == "tel" -> "your phone app"
        scheme in setOf("sms", "smsto", "mms", "mmsto") -> "your messages app"
        scheme == "mailto" -> "your mail app"
        scheme == "geo" -> "your maps app"
        else -> null
    }

    /**
     * Whether a tab that a link opened is only left over once its app is up: it has [noPage], the page
     * is the app's own ([site] shows in the app's or the link's name), or the page sent people there by itself.
     * A page that merely has a number to call or a share button stays.
     */
    fun leftOver(site: String, noPage: Boolean, tapped: Boolean, age: Long, scheme: String, packages: List<String>): Boolean {
        if (noPage) return true
        if (scheme in contact) return false
        if (STORE in packages || scheme == "market") return site == "google.com" || (!tapped && age < SOON)
        val name = site.substringBefore('.')
        val own = name.length > 2 && (packages.any { p -> p.lowercase().split('.').any { name in it } } || name in scheme)
        return own || (!tapped && age < SOON)
    }

    private fun picture(context: Context, d: android.graphics.drawable.Drawable): Bitmap? = runCatching {
        val px = (44 * context.resources.displayMetrics.density).toInt()
        Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888).also { d.setBounds(0, 0, px, px); d.draw(Canvas(it)) }
    }.getOrNull()

    private const val STORE = "com.android.vending"
    /** How long after it opened a tab still counts as on its way somewhere. */
    private const val SOON = 30_000L
    private val contact = setOf("tel", "sms", "smsto", "mms", "mmsto", "mailto", "geo")
}
