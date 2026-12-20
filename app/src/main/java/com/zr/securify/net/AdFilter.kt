package com.zr.securify.net

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicLong

/**
 * Ad and tracker blocking with the common public filter lists
 * (EasyList, EasyPrivacy and uBlock Origin's filters), read the way their
 * engines read them:
 *
 * - Network rules: `||host^`, address parts with `*` and `^`, `|` anchors,
 *   `@@` exceptions, and the options `third-party`, `domain=` and `popup`.
 *   Rules are indexed by a word in them, so each address is only checked
 *   against the few rules that could match it.
 * - Hiding rules (`##selector`): the ones for a site are sent to its pages;
 *   general ones are sent only when the page has the class or id they name,
 *   which keeps the hiding rules sent to a page small.
 * - `$popup` rules decide which new windows a page may open.
 *
 * Rule kinds the app can't apply (regex rules, scripts, redirects, header
 * and HTML rewriting) are skipped.
 */
object AdFilter {
    val LISTS = listOf(
        "EasyList" to "https://easylist.to/easylist/easylist.txt",
        "EasyPrivacy" to "https://easylist.to/easylist/easyprivacy.txt",
        "uBlock filters" to "https://ublockorigin.github.io/uAssets/filters/filters.txt",
    )

    @Volatile var enabled = true
    val blocked = AtomicLong(0)

    private class Rule(
        val pattern: String,
        val hostAnchor: Boolean,
        val startAnchor: Boolean,
        val endAnchor: Boolean,
        val thirdParty: Int, // 0 any, 1 third-party only, -1 first-party only
        val domains: Array<String>?,
        val notDomains: Array<String>?,
        val popup: Boolean,
        val popupOnly: Boolean,
        val document: Boolean,
        /** Kinds of request the rule is for (0 = all), and kinds it says it isn't for. */
        val types: Int,
        val notTypes: Int,
    )

    // Kinds of request, as the lists name them.
    const val T_DOC = 1
    const val T_FRAME = 2
    const val T_CSS = 4
    const val T_SCRIPT = 8
    const val T_IMAGE = 16
    const val T_FONT = 32
    const val T_MEDIA = 64
    const val T_XHR = 128
    const val T_OTHER = 256
    const val T_PING = 512
    const val T_SOCKET = 1024
    /** A request whose kind can't be told apart from the address. */
    const val T_UNKNOWN = T_SCRIPT or T_XHR or T_OTHER or T_PING

    private val typeNames = mapOf(
        "document" to T_DOC, "doc" to T_DOC, "subdocument" to T_FRAME, "frame" to T_FRAME,
        "stylesheet" to T_CSS, "css" to T_CSS, "script" to T_SCRIPT, "image" to T_IMAGE, "font" to T_FONT,
        "media" to T_MEDIA, "xmlhttprequest" to T_XHR, "xhr" to T_XHR, "other" to T_OTHER, "object" to T_OTHER,
        "object-subrequest" to T_OTHER, "ping" to T_PING, "beacon" to T_PING, "websocket" to T_SOCKET,
    )

    private class Engine {
        val hostRules = HashMap<String, MutableList<Rule>>()
        val tokenRules = HashMap<String, MutableList<Rule>>()
        val looseRules = ArrayList<Rule>()
        val hostExceptions = HashMap<String, MutableList<Rule>>()
        val tokenExceptions = HashMap<String, MutableList<Rule>>()
        val looseExceptions = ArrayList<Rule>()
        val siteHide = HashMap<String, MutableList<String>>()
        val siteUnhide = HashMap<String, MutableSet<String>>()
        val genericByKey = HashMap<String, MutableList<String>>()
        val genericAlways = ArrayList<String>()
        val genericUnhide = HashSet<String>()
        var count = 0
    }

    @Volatile private var engine = Engine()
    @Volatile var loadedAt = 0L
        private set
    val ruleCount get() = engine.count

    private fun dir(context: Context) = File(context.filesDir, "filters").apply { mkdirs() }

    /** Reads the saved lists. Returns false when none are saved yet. */
    fun load(context: Context): Boolean {
        val files = LISTS.indices.map { File(dir(context), "list$it.txt") }.filter { it.exists() }
        if (files.isEmpty()) return false
        val e = Engine()
        for (f in files) runCatching { f.bufferedReader().useLines { lines -> lines.forEach { parseLine(e, it) } } }
        engine = e
        loadedAt = files.maxOf { it.lastModified() }
        return true
    }

    /** True when the lists are missing or more than four days old. */
    fun stale(context: Context): Boolean {
        val files = LISTS.indices.map { File(dir(context), "list$it.txt") }
        return files.any { !it.exists() } || files.minOf { it.lastModified() } < System.currentTimeMillis() - 4L * 24 * 3600 * 1000
    }

    /** Downloads every list again and reloads. Returns the number of rules in use. */
    fun update(context: Context): Int {
        var got = 0
        LISTS.forEachIndexed { i, (_, address) ->
            try {
                val c = URL(address).openConnection() as HttpURLConnection
                c.connectTimeout = 20_000
                c.readTimeout = 60_000
                try {
                    if (c.responseCode == 200) {
                        val tmp = File(dir(context), "list$i.tmp")
                        c.inputStream.use { input -> tmp.outputStream().use { input.copyTo(it) } }
                        if (tmp.length() > 1000) {
                            tmp.renameTo(File(dir(context), "list$i.txt"))
                            got++
                        } else tmp.delete()
                    }
                } finally {
                    c.disconnect()
                }
            } catch (_: Exception) {
            }
        }
        if (got == 0 && !load(context)) throw java.io.IOException("Couldn't download the filter lists")
        load(context)
        return ruleCount
    }

    // ---- Reading rules ------------------------------------------------------------

    private val skipOptions = setOf(
        "redirect", "redirect-rule", "removeparam", "csp", "rewrite", "replace", "header", "permissions",
        "urltransform", "uritransform", "empty", "mp4", "generichide", "elemhide", "ehide", "ghide",
        "specifichide", "shide", "badfilter", "to", "method", "ipaddress", "cname", "inline-script", "inline-font",
    )

    private fun parseLine(e: Engine, raw: String) {
        val line = raw.trim()
        if (line.isEmpty() || line[0] == '!' || line[0] == '[') return
        val hideAt = line.indexOf("##")
        val unhideAt = line.indexOf("#@#")
        when {
            unhideAt >= 0 -> parseHide(e, line.substring(0, unhideAt), line.substring(unhideAt + 3), unhide = true)
            hideAt >= 0 -> parseHide(e, line.substring(0, hideAt), line.substring(hideAt + 2), unhide = false)
            line.contains("#?#") || line.contains("#$#") || line.contains("#%#") || line.contains("#@?#") || line.contains("#@$#") -> return
            else -> parseNetwork(e, line)
        }
    }

    private val unsupportedSelector = Regex(":(has-text|-abp-|matches-css|upward|xpath|remove|style|min-text-length|watch-attr|matches-path|matches-attr|matches-media|others|if|if-not|nth-ancestor|contains|matches-prop)", RegexOption.IGNORE_CASE)

    private fun parseHide(e: Engine, domainsPart: String, selector: String, unhide: Boolean) {
        if (selector.isEmpty() || selector.startsWith("+js") || selector.startsWith("^") || unsupportedSelector.containsMatchIn(selector)) return
        val domains = domainsPart.split(',').map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        val positive = domains.filter { !it.startsWith("~") }
        if (domains.isNotEmpty() && positive.isEmpty()) return // only "not on" sites: skipped
        if (positive.isEmpty()) {
            if (unhide) { e.genericUnhide.add(selector); return }
            val key = keyOf(selector)
            if (key != null) e.genericByKey.getOrPut(key) { ArrayList(2) }.add(selector) else e.genericAlways.add(selector)
            e.count++
            return
        }
        for (d in positive) {
            if (unhide) e.siteUnhide.getOrPut(d) { HashSet() }.add(selector)
            else e.siteHide.getOrPut(d) { ArrayList(2) }.add(selector)
        }
        if (!unhide) e.count++
    }

    /** The first class (".x") or id ("#x") a selector names, as "c:x" or "i:x". */
    private fun keyOf(selector: String): String? {
        val m = Regex("([.#])([A-Za-z_][A-Za-z0-9_-]*)").find(selector) ?: return null
        // A class or id inside :not() doesn't say the element has it.
        val before = selector.substring(0, m.range.first)
        if (before.contains(":not(") && !before.substringAfterLast(":not(").contains(')')) return null
        return (if (m.groupValues[1] == ".") "c:" else "i:") + m.groupValues[2]
    }

    private fun parseNetwork(e: Engine, line0: String) {
        var line = line0
        val exception = line.startsWith("@@")
        if (exception) line = line.substring(2)
        if (line.startsWith("/") && line.length > 2 && line.lastIndexOf('/') > 0 && (line.endsWith("/") || line.substringAfterLast('/').startsWith("$"))) return // regex rule
        var options = ""
        val dollar = line.lastIndexOf('$')
        if (dollar > 0 && !line.substring(dollar).contains('/')) {
            options = line.substring(dollar + 1)
            line = line.substring(0, dollar)
        }
        var third = 0
        var domains: Array<String>? = null
        var notDomains: Array<String>? = null
        var popup = false
        var document = false
        var typedOther = false
        var types = 0
        var notTypes = 0
        if (options.isNotEmpty()) {
            for (o0 in options.split(',')) {
                val o = o0.trim().lowercase()
                val name = o.substringBefore('=').removePrefix("~")
                if (name in skipOptions) return
                when {
                    o == "third-party" || o == "3p" -> third = 1
                    o == "~third-party" || o == "1p" || o == "first-party" -> third = -1
                    o.startsWith("domain=") || o.startsWith("from=") -> {
                        val list = o.substringAfter('=').split('|').filter { it.isNotEmpty() }
                        domains = list.filter { !it.startsWith("~") }.toTypedArray().takeIf { it.isNotEmpty() }
                        notDomains = list.filter { it.startsWith("~") }.map { it.substring(1) }.toTypedArray().takeIf { it.isNotEmpty() }
                    }
                    o == "popup" -> popup = true
                    o == "document" || o == "doc" -> { document = true; types = types or T_DOC }
                    o == "important" || o == "match-case" || o == "all" -> {}
                    o.startsWith("~") -> typeNames[o.substring(1)]?.let { notTypes = notTypes or it }
                    typeNames.containsKey(o) -> { typedOther = true; types = types or typeNames.getValue(o) }
                    else -> typedOther = true
                }
            }
        }
        val popupOnly = popup && !typedOther
        var p = line
        var hostAnchor = false
        var start = false
        var end = false
        if (p.startsWith("||")) { hostAnchor = true; p = p.substring(2) } else if (p.startsWith("|")) { start = true; p = p.substring(1) }
        if (p.endsWith("|")) { end = true; p = p.dropLast(1) }
        p = p.lowercase()
        if (p.isEmpty() || p == "*") {
            if (!exception || !document) return
        }
        // A rule only for pop-ups or for whole pages never blocks what a page loads.
        if (!exception && (popupOnly || (types == T_DOC && !popup))) {
            if (!popup) return
        }
        val rule = Rule(p, hostAnchor, start, end, third, domains, notDomains, popup, popupOnly, document && exception && !typedOther, types, notTypes)
        // A plain "||host^" is the common case: kept by host.
        val plainHost = hostAnchor && Regex("^[a-z0-9.-]+\\^?$").matches(p)
        if (plainHost) {
            val h = p.trimEnd('^')
            (if (exception) e.hostExceptions else e.hostRules).getOrPut(h) { ArrayList(1) }.add(rule)
        } else {
            val token = bestToken(p)
            if (token == null) (if (exception) e.looseExceptions else e.looseRules).add(rule)
            else (if (exception) e.tokenExceptions else e.tokenRules).getOrPut(token) { ArrayList(1) }.add(rule)
        }
        if (!exception) e.count++
    }

    private val tokenRx = Regex("[a-z0-9%]{2,}")

    /** The longest word in a pattern that isn't cut by a "*", so it must appear whole in a matching address. */
    private fun bestToken(p: String): String? {
        var best: String? = null
        for (m in tokenRx.findAll(p)) {
            val a = m.range.first
            val b = m.range.last + 1
            if (a > 0 && p[a - 1] == '*') continue
            if (b < p.length && p[b] == '*') continue
            if (best == null || m.value.length > best.length) best = m.value
        }
        return best
    }

    // ---- Matching ---------------------------------------------------------------

    private fun isSep(c: Char) = !(c.isLetterOrDigit() || c == '_' || c == '-' || c == '.' || c == '%')

    /** Glob match of [p] against [s] from index [si], with * and ^, to the end of the pattern. */
    private fun glob(p: String, pi0: Int, s: String, si0: Int, end: Boolean): Boolean {
        var pi = pi0
        var si = si0
        var starP = -1
        var starS = 0
        while (true) {
            if (pi == p.length) {
                if (!end || si == s.length) return true
            } else {
                val c = p[pi]
                if (c == '*') { starP = pi; starS = si; pi++; continue }
                if (c == '^' && (si == s.length || (si < s.length && isSep(s[si])))) {
                    if (si < s.length) si++
                    pi++
                    continue
                }
                if (si < s.length && c == s[si]) { pi++; si++; continue }
            }
            if (starP >= 0 && starS < s.length) {
                starS++
                si = starS
                pi = starP + 1
                continue
            }
            return false
        }
    }

    private fun matchPattern(r: Rule, url: String, hostStart: Int, hostEnd: Int): Boolean {
        if (r.hostAnchor) {
            // At the start of the host or after any dot in it.
            var i = hostStart
            while (i < hostEnd) {
                if ((i == hostStart || url[i - 1] == '.') && glob(r.pattern, 0, url, i, r.endAnchor)) return true
                i++
            }
            return false
        }
        if (r.startAnchor) return glob(r.pattern, 0, url, 0, r.endAnchor)
        // Anywhere: the pattern as if it started with "*". Jumps to each place its
        // first plain part appears instead of trying every position.
        if (r.pattern.isEmpty()) return true
        val cut = r.pattern.indexOfFirst { it == '*' || it == '^' }
        val lead = if (cut < 0) r.pattern else r.pattern.substring(0, cut)
        if (lead.isEmpty()) {
            for (i in 0..url.length) if (glob(r.pattern, 0, url, i, r.endAnchor)) return true
            return false
        }
        var at = url.indexOf(lead)
        while (at >= 0) {
            if (glob(r.pattern, 0, url, at, r.endAnchor)) return true
            at = url.indexOf(lead, at + 1)
        }
        return false
    }

    private val twoLevel = setOf(
        "co.uk", "org.uk", "ac.uk", "gov.uk", "com.au", "net.au", "org.au", "co.jp", "ne.jp", "com.my", "net.my", "org.my",
        "gov.my", "edu.my", "com.sg", "com.br", "com.cn", "com.hk", "com.tw", "co.id", "co.in", "co.kr", "com.mx", "co.nz",
        "co.za", "com.tr", "com.ar", "com.ph", "com.vn", "co.th", "github.io", "blogspot.com", "appspot.com",
    )

    fun site(host: String): String {
        val parts = host.trimEnd('.').split('.')
        if (parts.size <= 2) return host
        val last2 = parts.takeLast(2).joinToString(".")
        return if (last2 in twoLevel && parts.size >= 3) parts.takeLast(3).joinToString(".") else last2
    }

    private fun domainMatches(page: String, d: String) = page == d || page.endsWith(".$d")

    private fun optionsMatch(r: Rule, reqHost: String, pageHost: String, popup: Boolean, kind: Int): Boolean {
        if (popup) { if (!r.popup) return false } else {
            if (r.popupOnly) return false
            if (r.types != 0 && (r.types and kind) == 0) return false
            if (r.notTypes != 0 && (kind and r.notTypes.inv()) == 0) return false
            // Untyped rules don't block whole pages, the way ad blockers read them.
            if (r.types == 0 && kind == T_DOC) return false
        }
        if (r.thirdParty != 0 && pageHost.isNotEmpty()) {
            val third = site(reqHost) != site(pageHost)
            if ((r.thirdParty == 1) != third) return false
        }
        r.domains?.let { ds -> if (pageHost.isEmpty() || ds.none { domainMatches(pageHost, it) }) return false }
        r.notDomains?.let { ds -> if (ds.any { domainMatches(pageHost, it) }) return false }
        return true
    }

    private fun find(
        url: String, reqHost: String, pageHost: String, popup: Boolean, kind: Int,
        hosts: Map<String, List<Rule>>, tokens: Map<String, List<Rule>>, loose: List<Rule>,
    ): Boolean {
        val hs = url.indexOf("://").let { if (it < 0) 0 else it + 3 }
        val he = hs + reqHost.length
        var h = reqHost
        while (true) {
            hosts[h]?.forEach { r -> if (optionsMatch(r, reqHost, pageHost, popup, kind) && cssOk(r, kind, reqHost, pageHost)) return true }
            val dot = h.indexOf('.')
            if (dot < 0) break
            h = h.substring(dot + 1)
        }
        val seen = HashSet<String>()
        for (m in tokenRx.findAll(url)) {
            val t = m.value
            if (!seen.add(t)) continue
            tokens[t]?.forEach { r -> if (optionsMatch(r, reqHost, pageHost, popup, kind) && cssOk(r, kind, reqHost, pageHost) && matchPattern(r, url, hs, he)) return true }
        }
        for (r in loose) if (optionsMatch(r, reqHost, pageHost, popup, kind) && cssOk(r, kind, reqHost, pageHost) && matchPattern(r, url, hs, he)) return true
        return false
    }

    /**
     * A site's own stylesheets are only blocked by a rule that names stylesheets,
     * so a broad rule can't leave a page as bare text.
     */
    private fun cssOk(r: Rule, kind: Int, reqHost: String, pageHost: String): Boolean {
        if (kind != T_CSS || (r.types and T_CSS) != 0) return true
        return pageHost.isNotEmpty() && site(reqHost) != site(pageHost)
    }

    /** Whether a page at [pageUrl] is let through whole by a "document" exception. */
    fun pageAllowed(pageUrl: String): Boolean {
        val e = engine
        val host = runCatching { URL(pageUrl).host.lowercase() }.getOrDefault("")
        if (host.isEmpty()) return false
        var h = host
        while (true) {
            e.hostExceptions[h]?.forEach { r -> if (r.document) return true }
            val dot = h.indexOf('.')
            if (dot < 0) break
            h = h.substring(dot + 1)
        }
        return false
    }

    /** Whether a request for [url] made by a page on [pageHost] should be blocked. */
    fun shouldBlock(url: String, pageHost: String, kind: Int = T_UNKNOWN): Boolean {
        if (!enabled) return false
        val e = engine
        if (e.count == 0) return false
        val lower = url.lowercase()
        val reqHost = runCatching { URL(url).host.lowercase() }.getOrDefault("")
        if (reqHost.isEmpty()) return false
        if (!find(lower, reqHost, pageHost, false, kind, e.hostRules, e.tokenRules, e.looseRules)) return false
        if (find(lower, reqHost, pageHost, false, kind, e.hostExceptions, e.tokenExceptions, e.looseExceptions)) return false
        blocked.incrementAndGet()
        return true
    }

    /** Whether a new window for [url] opened by a page on [pageHost] is a known pop-up ad. */
    fun popupBlocked(url: String, pageHost: String): Boolean {
        if (!enabled) return false
        val e = engine
        val lower = url.lowercase()
        val reqHost = runCatching { URL(url).host.lowercase() }.getOrDefault("")
        if (reqHost.isEmpty()) return false
        if (Blocklist.isBlocked(reqHost)) return true
        if (!find(lower, reqHost, pageHost, true, T_DOC, e.hostRules, e.tokenRules, e.looseRules)) return false
        return !find(lower, reqHost, pageHost, true, T_DOC, e.hostExceptions, e.tokenExceptions, e.looseExceptions)
    }

    /** The hiding rules for a site's pages, plus the general ones that need no class or id. */
    fun siteCss(host: String): String {
        if (!enabled) return ""
        val e = engine
        val out = ArrayList<String>()
        val unhide = HashSet<String>()
        var h = host.lowercase()
        while (true) {
            e.siteHide[h]?.let { out.addAll(it) }
            e.siteUnhide[h]?.let { unhide.addAll(it) }
            val dot = h.indexOf('.')
            if (dot < 0) break
            h = h.substring(dot + 1)
        }
        out.addAll(e.genericAlways)
        return css(out.filter { it !in unhide && it !in e.genericUnhide }.distinct())
    }

    /** General hiding rules for the classes and ids a page has, as CSS. */
    fun genericCss(host: String, keys: List<String>): String {
        if (!enabled) return ""
        val e = engine
        val unhide = HashSet<String>()
        var h = host.lowercase()
        while (true) {
            e.siteUnhide[h]?.let { unhide.addAll(it) }
            val dot = h.indexOf('.')
            if (dot < 0) break
            h = h.substring(dot + 1)
        }
        val out = ArrayList<String>()
        for (k in keys) e.genericByKey[k]?.forEach { if (it !in unhide && it !in e.genericUnhide) out.add(it) }
        return css(out.distinct())
    }

    /** Selectors as CSS that hides them, in small groups so one the browser can't read doesn't undo the rest. */
    private fun css(selectors: List<String>): String {
        if (selectors.isEmpty()) return ""
        val sb = StringBuilder()
        for (chunk in selectors.chunked(40)) {
            sb.append(":is(").append(chunk.joinToString(",")).append("){display:none!important}\n")
        }
        return sb.toString()
    }
}
