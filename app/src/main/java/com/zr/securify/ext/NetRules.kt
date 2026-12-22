package com.zr.securify.ext

import com.zr.securify.net.AdFilter
import org.json.JSONArray
import org.json.JSONObject

/**
 * An extension's block and allow rules (Chrome's declarativeNetRequest). Long lists are left out on
 * purpose: secur-ify's own ad blocker keeps those outside the app's memory and does that job already.
 */
class NetRules {
    private class Rule(
        val id: Int, val priority: Int, val blocks: Boolean, val part: String?, val regex: Regex?, val types: Set<String>?, val notTypes: Set<String>,
        val to: List<String>, val notTo: List<String>, val from: List<String>, val notFrom: List<String>,
    )

    private val sets = java.util.concurrent.ConcurrentHashMap<String, List<Rule>>()
    val size get() = sets.values.sumOf { it.size }

    /** Replaces one set of rules. False when there are too many to run. */
    fun put(set: String, rules: JSONArray): Boolean {
        if (rules.length() > MOST) { sets.remove(set); return false }
        sets[set] = (0 until rules.length()).mapNotNull { rules.optJSONObject(it)?.let(::read) }
        return true
    }

    fun drop(set: String) { sets.remove(set) }

    private fun read(o: JSONObject): Rule? {
        val blocks = when (o.optJSONObject("action")?.optString("type")) { "block" -> true; "allow", "allowAllRequests" -> false; else -> return null }
        val c = o.optJSONObject("condition") ?: return null
        val any = !c.optBoolean("isUrlFilterCaseSensitive", false)
        val filter = c.optString("urlFilter").ifEmpty { null }
        val regex = c.optString("regexFilter").ifEmpty { null }
        val options = if (any) setOf(RegexOption.IGNORE_CASE) else emptySet()
        // Plain text is far quicker to look for than a regular expression.
        val plain = filter != null && filter.none { it in "*|^" }
        return Rule(
            o.optInt("id"), o.optInt("priority", 1), blocks, if (plain && any) filter!!.lowercase() else null,
            when { regex != null -> runCatching { Regex(regex, options) }.getOrNull() ?: return null; filter != null && !(plain && any) -> Regex(pattern(filter), options); else -> null },
            c.optJSONArray("resourceTypes")?.strings()?.toSet(), c.optJSONArray("excludedResourceTypes").strings().toSet(),
            c.optJSONArray("requestDomains").strings(), c.optJSONArray("excludedRequestDomains").strings(),
            c.optJSONArray("initiatorDomains").strings(), c.optJSONArray("excludedInitiatorDomains").strings(),
        )
    }

    /** Whether a request from [page] should be stopped. [kind] is one of AdFilter's. */
    fun blocks(url: String, host: String, page: String, kind: Int): Boolean {
        if (sets.isEmpty()) return false
        val low by lazy { url.lowercase() }
        val type = typeOf(kind)
        var best: Rule? = null
        for (list in sets.values) for (r in list) {
            val b = best
            // On a tie, letting it through wins, as in Chrome.
            if (b != null && (r.priority < b.priority || r.priority == b.priority && (r.blocks || !b.blocks))) continue
            if (r.part != null && r.part !in low) continue
            if (type != null && (r.types != null && type !in r.types || type in r.notTypes)) continue
            if (r.to.isNotEmpty() && !UrlRules.onSite(host, r.to) || UrlRules.onSite(host, r.notTo)) continue
            if (r.from.isNotEmpty() && !UrlRules.onSite(page, r.from) || UrlRules.onSite(page, r.notFrom)) continue
            if (r.regex != null && !r.regex.containsMatchIn(url)) continue
            best = r
        }
        return best?.blocks == true
    }

    private fun typeOf(kind: Int): String? = when (kind) {
        AdFilter.T_CSS -> "stylesheet"
        AdFilter.T_FRAME -> "sub_frame"
        AdFilter.T_IMAGE -> "image"
        AdFilter.T_FONT -> "font"
        AdFilter.T_MEDIA -> "media"
        AdFilter.T_SCRIPT -> "script"
        AdFilter.T_XHR -> "xmlhttprequest"
        else -> null
    }

    companion object {
        const val MOST = 5000

        /** Chrome's filter text: `||` a site, `|` an end, `^` a separator, `*` anything. */
        fun pattern(filter: String): String {
            var f = filter
            var start = ""
            var end = ""
            if (f.startsWith("||")) { start = "^[a-z][a-z0-9+.-]*://([^/?#]*\\.)?"; f = f.drop(2) } else if (f.startsWith("|")) { start = "^"; f = f.drop(1) }
            if (f.endsWith("|")) { end = "$"; f = f.dropLast(1) }
            return start + buildString {
                for (c in f) append(when { c == '*' -> ".*"; c == '^' -> "(?:[^\\w.%-]|$)"; c.isLetterOrDigit() || c == '_' -> "$c"; c.code < 128 -> "\\$c"; else -> "$c" })
            } + end
        }
    }
}
