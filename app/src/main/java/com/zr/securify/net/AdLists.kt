package com.zr.securify.net

import android.content.Context
import org.json.JSONArray

/**
 * The filter lists you can turn on, and your choices: which lists, your own
 * lists by address, your own rules, and whether hiding and script fixes run.
 *
 * Standard matches what Brave and uBlock Origin turn on out of the box.
 * Aggressive adds the bigger AdGuard lists, mobile ad lists, and cookie
 * notice and annoyance lists, which block more but now and then break a page.
 */
object AdLists {
    data class FilterList(
        val id: String,
        val name: String,
        val about: String,
        val url: String,
        val group: String,
        val standard: Boolean = false,
        val aggressive: Boolean = false,
    )

    const val ADS = "Ads"
    const val PRIVACY = "Trackers"
    const val ANNOY = "Annoyances"
    const val SAFETY = "Harmful sites"
    const val FIXES = "Fixes"
    const val REGION = "Regional"
    const val YOURS = "Your lists"

    private const val UBO = "https://ublockorigin.github.io/uAssets/filters/"
    private const val AG = "https://filters.adtidy.org/extension/ublock/filters/"

    val ALL = listOf(
        FilterList("easylist", "EasyList", "The main ad list most blockers use", "https://easylist.to/easylist/easylist.txt", ADS, true, true),
        FilterList("ubo-filters", "uBlock Origin filters", "uBlock Origin's own ad rules and script fixes", UBO + "filters.txt", ADS, true, true),
        FilterList("ubo-mobile", "uBlock Origin mobile", "Ads that only show on phones", UBO + "filters-mobile.txt", ADS, true, true),
        FilterList("adguard-base", "AdGuard Base", "AdGuard's main ad list, large", AG + "2.txt", ADS, false, true),
        FilterList("adguard-mobile", "AdGuard Mobile Ads", "In-page ads made for phones", AG + "11.txt", ADS, false, true),
        FilterList("brave-firstparty", "Brave first-party", "Ads a site serves from its own address", "https://raw.githubusercontent.com/brave/adblock-lists/master/brave-lists/brave-firstparty.txt", ADS, false, true),
        FilterList("easyprivacy", "EasyPrivacy", "Trackers and analytics", "https://easylist.to/easylist/easyprivacy.txt", PRIVACY, true, true),
        FilterList("ubo-privacy", "uBlock Origin privacy", "More trackers and beacons", UBO + "privacy.txt", PRIVACY, true, true),
        FilterList("peterlowe", "Peter Lowe's list", "Ad and tracking servers", "https://pgl.yoyo.org/adservers/serverlist.php?hostformat=adblockplus&showintro=1&mimetype=plaintext", PRIVACY, true, true),
        FilterList("adguard-tracking", "AdGuard Tracking Protection", "Very large tracker list, uses more memory", AG + "3.txt", PRIVACY),
        FilterList("ubo-cookies", "uBlock Origin cookie notices", "Hides cookie consent pop-ups", UBO + "annoyances-cookies.txt", ANNOY, false, true),
        FilterList("easylist-cookie", "EasyList Cookie", "More cookie notices", "https://secure.fanboy.co.nz/fanboy-cookiemonster.txt", ANNOY, false, true),
        FilterList("ubo-annoyances", "uBlock Origin annoyances", "Newsletter boxes, app banners and other pop-ups", UBO + "annoyances-others.txt", ANNOY, false, true),
        FilterList("adguard-annoyances", "AdGuard Annoyances", "Large list of pop-ups and widgets", AG + "14.txt", ANNOY),
        FilterList("fanboy-annoyance", "Fanboy Annoyance", "Social widgets and in-page pop-ups", "https://secure.fanboy.co.nz/fanboy-annoyance.txt", ANNOY),
        FilterList("ubo-badware", "uBlock Origin badware", "Scam, fake download and malware sites", UBO + "badware.txt", SAFETY, true, true),
        FilterList("urlhaus", "Online Malicious URL list", "Addresses known to spread malware", "https://malware-filter.gitlab.io/malware-filter/urlhaus-filter-online.txt", SAFETY, true, true),
        FilterList("ubo-quickfixes", "uBlock Origin quick fixes", "Fresh fixes for sites that fight ad blockers", UBO + "quick-fixes.txt", FIXES, true, true),
        FilterList("ubo-unbreak", "uBlock Origin unbreak", "Lets through what other lists break", UBO + "unbreak.txt", FIXES, true, true),
        FilterList("brave-unbreak", "Brave unbreak", "Brave's fixes for broken pages", "https://raw.githubusercontent.com/brave/adblock-lists/master/brave-unbreak.txt", FIXES, true, true),
        FilterList("brave-specific", "Brave specific", "Brave's extra rules for single sites", "https://raw.githubusercontent.com/brave/adblock-lists/master/brave-lists/brave-specific.txt", FIXES, true, true),
        FilterList("abpindo", "ABPindo", "Malaysian and Indonesian sites", "https://raw.githubusercontent.com/ABPindo/indonesianadblockrules/master/subscriptions/abpindo.txt", REGION),
    )

    const val STANDARD = "standard"
    const val AGGRESSIVE = "aggressive"
    const val CUSTOM = "custom"

    private fun sp(context: Context) = context.getSharedPreferences("adfilter", Context.MODE_PRIVATE)

    /** Your choices, read once and kept. */
    class Config(
        val level: String,
        val enabled: Set<String>,
        val customUrls: List<String>,
        val customRules: String,
        val cosmetic: Boolean,
        val scripts: Boolean,
    ) {
        /** Every list in use, built in and yours, as (id, address). */
        fun lists(): List<Pair<String, String>> =
            ALL.filter { it.id in enabled }.map { it.id to it.url } + customUrls.map { idOf(it) to it }
    }

    fun idOf(url: String) = "url-" + Integer.toHexString(url.hashCode())

    fun defaults(level: String): Set<String> = ALL.filter { if (level == AGGRESSIVE) it.aggressive else it.standard }.map { it.id }.toSet()

    fun read(context: Context): Config {
        val p = sp(context)
        val level = p.getString("level", STANDARD) ?: STANDARD
        val enabled = p.getStringSet("lists", null)?.toSet() ?: defaults(if (level == CUSTOM) STANDARD else level)
        val urls = runCatching { JSONArray(p.getString("urls", "[]")).let { a -> (0 until a.length()).map { a.getString(it) } } }.getOrDefault(emptyList())
        return Config(level, enabled, urls, p.getString("rules", "") ?: "", p.getBoolean("cosmetic", true), p.getBoolean("scripts", true))
    }

    fun write(context: Context, c: Config) {
        sp(context).edit()
            .putString("level", c.level)
            .putStringSet("lists", c.enabled)
            .putString("urls", JSONArray(c.customUrls).toString())
            .putString("rules", c.customRules)
            .putBoolean("cosmetic", c.cosmetic)
            .putBoolean("scripts", c.scripts)
            .apply()
    }

    /** Standard or Aggressive when the lists match one of them exactly, Custom otherwise. */
    fun levelFor(enabled: Set<String>): String = when (enabled) {
        defaults(STANDARD) -> STANDARD
        defaults(AGGRESSIVE) -> AGGRESSIVE
        else -> CUSTOM
    }
}
