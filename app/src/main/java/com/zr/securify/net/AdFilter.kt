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
 * - Regex rules, `important`, `badfilter`, `denyallow=`, `to=`, and
 *   `redirect=` (the request gets a harmless stand-in from [AdStubs]).
 * - `generichide` and `elemhide` exceptions, and `:style()` hiding rules.
 * - Script fixes (`##+js(...)`) and procedural hiding (`:has-text()` and
 *   friends) for each site, run by [Scriptlets].
 *
 * Which lists are used, and your own lists and rules, come from [AdLists].
 * Header and HTML rewriting rules are skipped.
 */
object AdFilter {
    @Volatile var enabled = true
    /** Changes each time the rules are read again, so pages can drop old site scripts. */
    @Volatile var version = 0
        private set
    @Volatile private var cosmetic = true
    @Volatile private var scripts = true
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
        val important: Boolean = false,
        val regex: Regex? = null,
        /** A stand-in to serve instead of a plain block. */
        val redirect: String? = null,
        /** Request hosts the rule leaves alone (denyallow=), and the only ones it's for (to=). */
        val denyAllow: Array<String>? = null,
        val toHosts: Array<String>? = null,
        val notToHosts: Array<String>? = null,
    )

    /** A script fix for a site: the site names it applies to, the fix and its arguments. */
    private class Call(val domains: List<String>, val name: String, val args: List<String>, val raw: String)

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
        /** `:style()` rules as CSS, by site name and for all sites. */
        val siteStyle = HashMap<String, MutableList<String>>()
        /** Sites (and their subdomains) where general hiding, or all hiding, is off. */
        val noGeneric = HashSet<String>()
        val noCosmetic = HashSet<String>()
        /** Script fixes and procedural hiding, by the registrable site they're for. */
        val siteCalls = HashMap<String, MutableList<Call>>()
        val siteCallExceptions = HashMap<String, MutableSet<String>>()
        val siteProcedural = HashMap<String, MutableList<Pair<List<String>, String>>>()
        val badfilters = HashSet<String>()
        var count = 0
    }

    @Volatile private var engine = Engine()
    @Volatile var loadedAt = 0L
        private set
    val ruleCount get() = engine.count

    private fun dir(context: Context) = File(context.filesDir, "filters").apply { mkdirs() }
    private fun fileOf(context: Context, id: String) = File(dir(context), "$id.txt")

    /** Reads the saved lists you have on, and your own rules. Returns false when none are saved yet. */
    fun load(context: Context): Boolean {
        val config = AdLists.read(context)
        cosmetic = config.cosmetic
        scripts = config.scripts
        var files = config.lists().map { fileOf(context, it.first) }.filter { it.exists() }
        // Lists saved by older versions, until the new ones are downloaded.
        if (files.isEmpty()) files = (0..2).map { File(dir(context), "list$it.txt") }.filter { it.exists() }
        if (files.isEmpty() && config.customRules.isBlank()) return false
        val e = Engine()
        // Rules that switch off another rule ("badfilter") are read first, wherever they are.
        for (f in files) runCatching { f.bufferedReader().useLines { lines -> lines.forEach { noteBadfilter(e, it) } } }
        config.customRules.lineSequence().forEach { noteBadfilter(e, it) }
        for (f in files) runCatching { f.bufferedReader().useLines { lines -> lines.forEach { runCatching { parseLine(e, it) } } } }
        config.customRules.lineSequence().forEach { runCatching { parseLine(e, it) } }
        engine = e
        version++
        loadedAt = files.maxOfOrNull { it.lastModified() } ?: System.currentTimeMillis()
        return true
    }

    /** True when a list you have on is missing or more than four days old. */
    fun stale(context: Context): Boolean {
        val files = AdLists.read(context).lists().map { fileOf(context, it.first) }
        if (files.isEmpty()) return false
        return files.any { !it.exists() } || files.minOf { it.lastModified() } < System.currentTimeMillis() - 4L * 24 * 3600 * 1000
    }

    /** True when a list you have on hasn't been downloaded yet. */
    fun missing(context: Context): Boolean = AdLists.read(context).lists().any { !fileOf(context, it.first).exists() }

    /**
     * Downloads the lists you have on (all of them, or only missing ones when
     * [onlyMissing]) and reads them again. Returns the number of rules in use.
     */
    fun update(context: Context, onlyMissing: Boolean = false): Int {
        var got = 0
        var tried = 0
        for ((id, address) in AdLists.read(context).lists()) {
            if (onlyMissing && fileOf(context, id).exists()) continue
            tried++
            try {
                val c = URL(address).openConnection() as HttpURLConnection
                c.connectTimeout = 20_000
                c.readTimeout = 90_000
                try {
                    if (c.responseCode == 200) {
                        val tmp = File(dir(context), "$id.tmp")
                        c.inputStream.use { input -> tmp.outputStream().use { input.copyTo(it) } }
                        if (tmp.length() > 200) {
                            tmp.renameTo(fileOf(context, id))
                            got++
                        } else tmp.delete()
                    }
                } finally {
                    c.disconnect()
                }
            } catch (_: Exception) {
            }
        }
        if (tried > 0 && got == 0 && !load(context)) throw java.io.IOException("Couldn't download the filter lists")
        load(context)
        return ruleCount
    }

    // ---- Reading rules ------------------------------------------------------------

    private val skipOptions = setOf(
        "redirect-rule", "removeparam", "csp", "rewrite", "replace", "header", "permissions",
        "urltransform", "uritransform", "specifichide", "shide", "method", "ipaddress", "cname", "inline-script", "inline-font",
        "reason", "urlskip", "requestheader", "responseheader", "jsonprune", "hls", "stealth", "cookie", "app", "network",
    )

    /** Notes a `$badfilter` rule: the same rule without it is not used. */
    private fun noteBadfilter(e: Engine, raw: String) {
        val line = raw.trim()
        if (!line.contains("badfilter") || line.startsWith("!")) return
        val dollar = line.lastIndexOf('$')
        if (dollar < 0) return
        val opts = line.substring(dollar + 1).split(',').filter { it.trim() != "badfilter" }
        e.badfilters.add(if (opts.isEmpty()) line.substring(0, dollar) else line.substring(0, dollar) + "$" + opts.joinToString(","))
    }

    private fun parseLine(e: Engine, raw: String) {
        val line = raw.trim()
        if (line.isEmpty() || line[0] == '!' || line[0] == '[' || line.startsWith("# ") || line == "#") return
        if (line in e.badfilters) return
        val hideAt = line.indexOf("##")
        val unhideAt = line.indexOf("#@#")
        when {
            unhideAt >= 0 -> {
                val body = line.substring(unhideAt + 3)
                if (body.startsWith("+js(")) parseScriptlet(e, line.substring(0, unhideAt), body, exception = true)
                else parseHide(e, line.substring(0, unhideAt), body, unhide = true)
            }
            hideAt >= 0 -> {
                val body = line.substring(hideAt + 2)
                if (body.startsWith("+js(")) parseScriptlet(e, line.substring(0, hideAt), body, exception = false)
                else parseHide(e, line.substring(0, hideAt), body, unhide = false)
            }
            // AdGuard's ways of writing the same things.
            line.contains("#%#//scriptlet(") -> {
                val at = line.indexOf("#%#//scriptlet(")
                parseScriptlet(e, line.substring(0, at), "+js(" + line.substring(at + "#%#//scriptlet(".length), exception = false)
            }
            line.contains("#?#") -> { val at = line.indexOf("#?#"); parseHide(e, line.substring(0, at), line.substring(at + 3), unhide = false) }
            line.contains("#$#") -> {
                val at = line.indexOf("#$#")
                val body = line.substring(at + 3).trim()
                val brace = body.indexOf('{')
                if (brace > 0 && body.endsWith("}")) {
                    val sel = body.substring(0, brace).trim()
                    val decl = body.substring(brace + 1, body.length - 1).trim()
                    parseHide(e, line.substring(0, at), "$sel:style($decl)", unhide = false)
                }
            }
            line.contains("#%#") || line.contains("#@?#") || line.contains("#@$#") || line.contains("#@%#") -> return
            else -> parseNetwork(e, line)
        }
    }

    private fun domainsOf(part: String) = part.split(',').map { it.trim().lowercase() }.filter { it.isNotEmpty() }

    /** The key a site name is filed under: its registrable site, or the name itself for "google.*". */
    private fun siteKey(d: String) = if (d.endsWith(".*")) d else site(d)

    /** Reads `site##+js(name, args)`: a script fix for those sites. */
    private fun parseScriptlet(e: Engine, domainsPart: String, body: String, exception: Boolean) {
        if (!body.endsWith(")")) return
        val inner = body.substring(4, body.length - 1)
        val domains = domainsOf(domainsPart)
        val positive = domains.filter { !it.startsWith("~") }
        if (exception) {
            // "#@#+js()" turns off every fix on the site; with a name, just that one.
            for (d in positive) e.siteCallExceptions.getOrPut(d) { HashSet() }.add(inner.trim())
            return
        }
        if (positive.isEmpty()) return // general fixes for every site are left out
        val parts = Scriptlets.splitArgs(inner) ?: return
        if (parts.isEmpty()) return
        val name = Scriptlets.canonical(parts[0]) ?: return
        val call = Call(domains, name, parts.drop(1), inner.trim())
        for (key in positive.map { siteKey(it) }.toSet()) e.siteCalls.getOrPut(key) { ArrayList(2) }.add(call)
    }

    private val unsupportedSelector = Regex(":(-abp-properties|matches-css|xpath|watch-attr|matches-attr|matches-media|others|if|if-not|nth-ancestor|matches-prop)", RegexOption.IGNORE_CASE)
    /** Steps the page has to run itself; the rest is plain CSS. */
    private val procedural = Regex(":(has-text|-abp-contains|contains|upward|min-text-length|matches-path|remove-attr|remove-class)\\(")

    private fun parseHide(e: Engine, domainsPart: String, selector0: String, unhide: Boolean) {
        var selector = selector0.trim().replace(":-abp-has(", ":has(")
        if (selector.isEmpty() || selector.startsWith("+js") || selector.startsWith("^") || unsupportedSelector.containsMatchIn(selector)) return
        val domains = domainsOf(domainsPart)
        val positive = domains.filter { !it.startsWith("~") }
        val isProcedural = procedural.containsMatchIn(selector)
        val styled = Regex(":style\\((.*)\\)$").find(selector)
        if (!unhide && (isProcedural || (styled != null && procedural.containsMatchIn(selector)))) {
            // Only for named sites: running these on every page would slow pages down.
            if (positive.isEmpty() || !cosmeticSafe(selector)) return
            for (key in positive.map { siteKey(it) }.toSet()) e.siteProcedural.getOrPut(key) { ArrayList(2) }.add(domains to selector)
            e.count++
            return
        }
        if (styled != null) {
            if (unhide) return
            val sel = selector.substring(0, styled.range.first).trim()
            val decl = styled.groupValues[1].trim()
            if (sel.isEmpty() || decl.contains("url(", ignoreCase = true) || decl.contains('{')) return
            val css = "$sel{" + decl.split(';').filter { it.isNotBlank() }.joinToString(";") { if (it.contains("!important")) it else "$it !important" } + "}"
            if (positive.isEmpty()) e.siteStyle.getOrPut("") { ArrayList() }.add(css)
            else for (d in positive) e.siteStyle.getOrPut(d) { ArrayList(2) }.add(css)
            e.count++
            return
        }
        // ":remove()" on a plain selector: hiding it does the same job.
        if (selector.endsWith(":remove()")) selector = selector.removeSuffix(":remove()")
        if (selector.contains(":remove(") || selector.contains(":style(")) return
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

    /** A procedural rule the page can run safely: balanced brackets and no script in it. */
    private fun cosmeticSafe(sel: String): Boolean {
        var depth = 0
        for (c in sel) { if (c == '(') depth++ else if (c == ')') depth--; if (depth < 0) return false }
        return depth == 0 && !sel.contains("</") && sel.length < 600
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
        var options = ""
        val dollar = line.lastIndexOf('$')
        if (dollar > 0 && !line.substring(dollar).contains('/')) {
            options = line.substring(dollar + 1)
            line = line.substring(0, dollar)
        }
        // A regex rule: "/pattern/".
        var regex: Regex? = null
        if (line.length > 2 && line.startsWith("/") && line.endsWith("/")) {
            regex = runCatching {
                Regex(line.substring(1, line.length - 1), if (options.contains("match-case")) emptySet() else setOf(RegexOption.IGNORE_CASE))
            }.getOrNull() ?: return
        }
        var third = 0
        var domains: Array<String>? = null
        var notDomains: Array<String>? = null
        var popup = false
        var document = false
        var typedOther = false
        var types = 0
        var notTypes = 0
        var important = false
        var redirect: String? = null
        var denyAllow: Array<String>? = null
        var toHosts: Array<String>? = null
        var notToHosts: Array<String>? = null
        if (options.isNotEmpty()) {
            for (o0 in options.split(',')) {
                val o = o0.trim().lowercase()
                val name = o.substringBefore('=').removePrefix("~")
                if (name in skipOptions) return
                when {
                    o == "badfilter" -> return
                    name == "generichide" || name == "ghide" || name == "elemhide" || name == "ehide" -> {
                        // "@@||site^$generichide": no general hiding there; "elemhide": no hiding at all.
                        if (exception && line.startsWith("||")) {
                            val h = line.substring(2).trimEnd('^', '|', '*', '/').lowercase()
                            if (h.isNotEmpty() && !h.contains('/')) (if (name.startsWith("e")) e.noCosmetic else e.noGeneric).add(h)
                        }
                        return
                    }
                    o == "important" -> important = true
                    o.startsWith("redirect=") -> redirect = o.substringAfter('=').substringBefore(':')
                    o == "empty" -> redirect = "nooptext"
                    o == "mp4" -> { redirect = "noopmp4-1s"; types = types or T_MEDIA; typedOther = true }
                    o.startsWith("denyallow=") -> denyAllow = o.substringAfter('=').split('|').filter { it.isNotEmpty() }.toTypedArray()
                    o.startsWith("to=") -> {
                        val list = o.substringAfter('=').split('|').filter { it.isNotEmpty() }
                        toHosts = list.filter { !it.startsWith("~") }.toTypedArray().takeIf { it.isNotEmpty() }
                        notToHosts = list.filter { it.startsWith("~") }.map { it.substring(1) }.toTypedArray().takeIf { it.isNotEmpty() }
                    }
                    o == "third-party" || o == "3p" || o == "strict3p" -> third = 1
                    o == "~third-party" || o == "1p" || o == "first-party" || o == "strict1p" -> third = -1
                    o == "popunder" -> popup = true
                    o.startsWith("domain=") || o.startsWith("from=") -> {
                        val list = o.substringAfter('=').split('|').filter { it.isNotEmpty() }
                        domains = list.filter { !it.startsWith("~") }.toTypedArray().takeIf { it.isNotEmpty() }
                        notDomains = list.filter { it.startsWith("~") }.map { it.substring(1) }.toTypedArray().takeIf { it.isNotEmpty() }
                    }
                    o == "popup" -> popup = true
                    o == "document" || o == "doc" -> { document = true; types = types or T_DOC }
                    o == "match-case" || o == "all" -> {}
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
        if (regex == null) {
            if (p.startsWith("||")) { hostAnchor = true; p = p.substring(2) } else if (p.startsWith("|")) { start = true; p = p.substring(1) }
            if (p.endsWith("|")) { end = true; p = p.dropLast(1) }
            p = p.lowercase()
        } else p = ""
        if (regex == null && (p.isEmpty() || p == "*")) {
            // "*$script,domain=x" style rules need a site; a bare "*" alone blocks everything.
            if (!exception && domains == null && toHosts == null) return
            if (exception && !document && domains == null) return
        }
        // A rule only for pop-ups or for whole pages never blocks what a page loads.
        if (!exception && (popupOnly || (types == T_DOC && !popup))) {
            if (!popup) return
        }
        val rule = Rule(
            p, hostAnchor, start, end, third, domains, notDomains, popup, popupOnly, document && exception && !typedOther, types, notTypes,
            important, regex, redirect, denyAllow, toHosts, notToHosts,
        )
        if (regex != null) {
            (if (exception) e.looseExceptions else e.looseRules).add(rule)
            if (!exception) e.count++
            return
        }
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
        r.regex?.let { return it.containsMatchIn(url) }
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

    private fun domainMatches(page: String, d: String): Boolean {
        if (d.endsWith(".*")) {
            // "google.*": google.com, google.com.my and their subdomains.
            val base = d.dropLast(2)
            val labels = page.split('.')
            val i = labels.lastIndexOf(base.substringAfterLast('.'))
            if (i < 0) return false
            val rest = labels.size - i - 1
            return rest in 1..2 && (base.indexOf('.') < 0 || page.contains("$base."))
        }
        return page == d || page.endsWith(".$d")
    }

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
        r.denyAllow?.let { ds -> if (ds.any { domainMatches(reqHost, it) }) return false }
        r.toHosts?.let { ds -> if (ds.none { domainMatches(reqHost, it) }) return false }
        r.notToHosts?.let { ds -> if (ds.any { domainMatches(reqHost, it) }) return false }
        return true
    }

    private fun find(
        url: String, reqHost: String, pageHost: String, popup: Boolean, kind: Int,
        hosts: Map<String, List<Rule>>, tokens: Map<String, List<Rule>>, loose: List<Rule>,
    ): Rule? {
        val hs = url.indexOf("://").let { if (it < 0) 0 else it + 3 }
        val he = hs + reqHost.length
        var h = reqHost
        while (true) {
            hosts[h]?.forEach { r -> if (optionsMatch(r, reqHost, pageHost, popup, kind) && cssOk(r, kind, reqHost, pageHost)) return r }
            val dot = h.indexOf('.')
            if (dot < 0) break
            h = h.substring(dot + 1)
        }
        val seen = HashSet<String>()
        for (m in tokenRx.findAll(url)) {
            val t = m.value
            if (!seen.add(t)) continue
            tokens[t]?.forEach { r -> if (optionsMatch(r, reqHost, pageHost, popup, kind) && cssOk(r, kind, reqHost, pageHost) && matchPattern(r, url, hs, he)) return r }
        }
        for (r in loose) if (optionsMatch(r, reqHost, pageHost, popup, kind) && cssOk(r, kind, reqHost, pageHost) && matchPattern(r, url, hs, he)) return r
        return null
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
    fun shouldBlock(url: String, pageHost: String, kind: Int = T_UNKNOWN): Boolean = check(url, pageHost, kind) != null

    /**
     * Null when a request may go ahead. Otherwise it's blocked, and the answer
     * names the stand-in to serve, or is empty for a plain block.
     */
    fun check(url: String, pageHost: String, kind: Int = T_UNKNOWN): String? {
        if (!enabled) return null
        val e = engine
        if (e.count == 0) return null
        val lower = url.lowercase()
        val reqHost = runCatching { URL(url).host.lowercase() }.getOrDefault("")
        if (reqHost.isEmpty()) return null
        val hit = find(lower, reqHost, pageHost, false, kind, e.hostRules, e.tokenRules, e.looseRules) ?: return null
        if (!hit.important && find(lower, reqHost, pageHost, false, kind, e.hostExceptions, e.tokenExceptions, e.looseExceptions) != null) return null
        blocked.incrementAndGet()
        return hit.redirect ?: ""
    }

    /** Whether a new window for [url] opened by a page on [pageHost] is a known pop-up ad. */
    fun popupBlocked(url: String, pageHost: String): Boolean {
        if (!enabled) return false
        val e = engine
        val lower = url.lowercase()
        val reqHost = runCatching { URL(url).host.lowercase() }.getOrDefault("")
        if (reqHost.isEmpty()) return false
        if (Blocklist.isBlocked(reqHost)) return true
        if (find(lower, reqHost, pageHost, true, T_DOC, e.hostRules, e.tokenRules, e.looseRules) == null) return false
        return find(lower, reqHost, pageHost, true, T_DOC, e.hostExceptions, e.tokenExceptions, e.looseExceptions) == null
    }

    /** The hiding rules for a site's pages, plus the general ones that need no class or id. */
    fun siteCss(host: String): String {
        if (!enabled || !cosmetic) return ""
        val e = engine
        if (underAny(host, e.noCosmetic)) return ""
        val out = ArrayList<String>()
        val unhide = HashSet<String>()
        val styles = ArrayList<String>()
        for (h in namesOf(host)) {
            e.siteHide[h]?.let { out.addAll(it) }
            e.siteUnhide[h]?.let { unhide.addAll(it) }
            e.siteStyle[h]?.let { styles.addAll(it) }
        }
        val generic = !underAny(host, e.noGeneric)
        if (generic) {
            out.addAll(e.genericAlways)
            e.siteStyle[""]?.let { styles.addAll(it) }
        }
        return css(out.filter { it !in unhide && it !in e.genericUnhide }.distinct()) + styles.distinct().joinToString("\n")
    }

    /** A host's own name, the names above it, and "name.*" forms, for looking up site rules. */
    private fun namesOf(host: String): List<String> {
        val out = ArrayList<String>()
        var h = host.lowercase()
        while (true) {
            out.add(h)
            val dot = h.indexOf('.')
            if (dot < 0) break
            h = h.substring(dot + 1)
        }
        val labels = host.lowercase().split('.')
        for (i in labels.indices) if (labels.size - i - 1 in 1..2) out.add(labels[i] + ".*")
        return out
    }

    private fun underAny(host: String, set: Set<String>): Boolean {
        if (set.isEmpty()) return false
        var h = host.lowercase()
        while (true) {
            if (h in set) return true
            val dot = h.indexOf('.')
            if (dot < 0) return false
            h = h.substring(dot + 1)
        }
    }

    /**
     * The fixes script for a site ([site] is its registrable name), or null
     * when it has none. It also covers the site's subdomains.
     */
    fun siteScript(site: String): String? {
        if (!enabled || !scripts) return null
        val e = engine
        val keys = namesOf(site).filter { it == site || it.endsWith(".*") }
        val calls = keys.flatMap { e.siteCalls[it].orEmpty() }.distinct()
        val proc = if (cosmetic) keys.flatMap { e.siteProcedural[it].orEmpty() }.distinct() else emptyList()
        if (calls.isEmpty() && proc.isEmpty()) return null
        // Fixes a site's exception rules turn off: all of them ("") or by their text.
        val off = HashSet<String>()
        for ((d, set) in e.siteCallExceptions) if (d == site || d.endsWith(".$site") || site.endsWith(".$d")) off.addAll(set)
        if ("" in off) return if (proc.isEmpty()) null else Scriptlets.build(emptyList(), proc)
        val kept = calls.filter { it.raw !in off }.map { Triple(it.domains, it.name, it.args) }
        if (kept.isEmpty() && proc.isEmpty()) return null
        return Scriptlets.build(kept, proc)
    }

    /** General hiding rules for the classes and ids a page has, as CSS. */
    fun genericCss(host: String, keys: List<String>): String {
        if (!enabled || !cosmetic) return ""
        val e = engine
        if (underAny(host, e.noCosmetic) || underAny(host, e.noGeneric)) return ""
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
