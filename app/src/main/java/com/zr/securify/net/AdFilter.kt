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
 *
 * The big lists hold hundreds of thousands of rules, too many to keep as objects. They stay
 * in their files ([RuleText]), and only an index of where each one is ([RuleIndex]) is kept.
 * A rule is read from its line again when a page needs it.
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
        val exception: Boolean,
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
        /** The pattern of a "/regex/" rule. Got ready the first time it's needed. */
        val regexText: String? = null,
        val matchCase: Boolean = false,
        /** A stand-in to serve instead of a plain block. */
        val redirect: String? = null,
        /** Request hosts the rule leaves alone (denyallow=), and the only ones it's for (to=). */
        val denyAllow: Array<String>? = null,
        val toHosts: Array<String>? = null,
        val notToHosts: Array<String>? = null,
    ) {
        /** The site of a plain "||site^" rule, the common kind. */
        val host: String? = if (hostAnchor && isPlainHost(pattern)) pattern.trimEnd('^') else null
        val regex: Regex? by lazy(LazyThreadSafetyMode.PUBLICATION) {
            regexText?.let { runCatching { Regex(it, if (matchCase) emptySet() else setOf(RegexOption.IGNORE_CASE)) }.getOrNull() }
        }
    }

    /** A script fix for a site: the site names it applies to, the fix and its arguments. */
    private class Call(val domains: List<String>, val name: String, val args: List<String>, val raw: String) {
        val keys get() = keysOf(domains)
    }

    /** Turns off a site's script fixes: one by its text, or all of them when that's empty. */
    private class CallOff(val sites: List<String>, val raw: String)

    private enum class HideKind { HIDE, UNHIDE, STYLE, PROCEDURAL }

    /** A hiding rule. [text] is its selector, or whole CSS for a style. */
    private class Hide(val kind: HideKind, val domains: List<String>, val text: String) {
        val sites = domains.filter { !it.startsWith("~") }
    }

    /** "@@||site^$generichide": no general hiding there, or no hiding at all. */
    private class HideOff(val site: String, val all: Boolean)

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

    private class Engine(val text: RuleText) {
        val hostRules = RuleIndex()
        val tokenRules = RuleIndex()
        val looseRules = ArrayList<Rule>()
        val hostExceptions = RuleIndex()
        val tokenExceptions = RuleIndex()
        val looseExceptions = ArrayList<Rule>()
        val siteHide = RuleIndex()
        val siteUnhide = RuleIndex()
        val genericByKey = RuleIndex()
        val genericAlways = ArrayList<String>()
        val genericUnhide = HashSet<String>()
        /** `:style()` rules as CSS, by site name and for all sites. */
        val siteStyle = RuleIndex()
        val styleAlways = ArrayList<String>()
        /** Sites (and their subdomains) where general hiding, or all hiding, is off. */
        val noGeneric = HashSet<String>()
        val noCosmetic = HashSet<String>()
        /** Script fixes and procedural hiding, by the registrable site they're for. */
        val siteCalls = RuleIndex()
        val siteCallExceptions = HashMap<String, MutableSet<String>>()
        val siteProcedural = RuleIndex()
        val badfilters = HashSet<String>()
        var count = 0

        /** Rules read lately, by where their line starts, since a page asks for many addresses alike. */
        private val recent = java.util.concurrent.atomic.AtomicReferenceArray<Pair<Int, Rule>?>(1024)

        fun rule(at: Int): Rule? {
            val slot = (at * -0x61c88647) ushr 22
            recent.get(slot)?.let { if (it.first == at) return it.second }
            val r = parse(text.line(at)) as? Rule ?: return null
            recent.set(slot, at to r)
            return r
        }

        fun seal() {
            for (i in listOf(hostRules, tokenRules, hostExceptions, tokenExceptions, siteHide, siteUnhide, genericByKey, siteStyle, siteCalls, siteProcedural)) i.seal()
            badfilters.clear()
        }
    }

    @Volatile private var engine = Engine(RuleText(emptyList(), "")).apply { seal() }
    @Volatile var loadedAt = 0L
        private set
    val ruleCount get() = engine.count

    private fun dir(context: Context) = File(context.filesDir, "filters").apply { mkdirs() }
    private fun fileOf(context: Context, id: String) = File(dir(context), "$id.txt")

    /** What [engine] was read from, so asking again when nothing changed costs nothing. */
    private var readFrom: Any? = null

    /** What the lists are busy with: downloading ([done] of [total]), or reading the rules when [total] is 0. */
    class Work(val done: Int, val total: Int)

    /** Hears what the lists are busy with, and null when they're done. Called on whatever thread does the work. */
    @Volatile var onWork: ((Work?) -> Unit)? = null

    /**
     * Reads the saved lists you have on, and your own rules. Returns false when none are saved yet.
     * One at a time: turning on several lists in a row used to read them all side by side,
     * which could take more memory than an app may use.
     */
    @Synchronized
    fun load(context: Context): Boolean {
        val config = AdLists.read(context)
        cosmetic = config.cosmetic
        scripts = config.scripts
        var files = config.lists().map { fileOf(context, it.first) }.filter { it.exists() }
        // Lists saved by older versions, until the new ones are downloaded.
        if (files.isEmpty()) files = (0..2).map { File(dir(context), "list$it.txt") }.filter { it.exists() }
        if (files.isEmpty() && config.customRules.isBlank()) return false
        val from = listOf(files.map { Triple(it.path, it.length(), it.lastModified()) }, config.customRules)
        if (from != readFrom) {
            onWork?.invoke(Work(0, 0))
            val began = System.nanoTime()
            try {
                read(files, config.customRules)
            } finally {
                onWork?.invoke(null)
            }
            readFrom = from
            val r = Runtime.getRuntime()
            com.zr.securify.Diag.log("info", "ad blocker", "%,d rules ready in %.1f seconds, %d of %d MB memory in use".format(ruleCount, (System.nanoTime() - began) / 1e9, (r.totalMemory() - r.freeMemory()) shr 20, r.maxMemory() shr 20))
        }
        loadedAt = files.maxOfOrNull { it.lastModified() } ?: System.currentTimeMillis()
        return true
    }

    /** Reads the rules in [files] and [custom], and uses them from now on. */
    internal fun read(files: List<File>, custom: String) {
        val e = Engine(RuleText(files, custom))
        // Rules that switch off another rule ("badfilter") are read first, wherever they are.
        e.text.forEach { line, _ -> noteBadfilter(e, line) }
        e.text.forEach { line, at -> runCatching { file(e, line, at) } }
        e.seal()
        engine = e
        version++
    }

    /** Files one line under the words it's looked up by. The few rules that apply everywhere are kept whole. */
    private fun file(e: Engine, line: String, at: Int) {
        if (e.badfilters.isNotEmpty() && line.trim() in e.badfilters) return
        when (val x = parse(line)) {
            is Rule -> {
                val token = if (x.host != null || x.regexText != null) null else bestToken(x.pattern)
                when {
                    x.host != null -> (if (x.exception) e.hostExceptions else e.hostRules).add(x.host, at)
                    token != null -> (if (x.exception) e.tokenExceptions else e.tokenRules).add(token, at)
                    else -> (if (x.exception) e.looseExceptions else e.looseRules).add(x)
                }
                if (!x.exception) e.count++
            }
            is Hide -> {
                when (x.kind) {
                    HideKind.PROCEDURAL -> for (key in keysOf(x.domains)) e.siteProcedural.add(key, at)
                    HideKind.STYLE -> if (x.sites.isEmpty()) e.styleAlways.add(x.text) else for (d in x.sites) e.siteStyle.add(d, at)
                    HideKind.UNHIDE -> if (x.sites.isEmpty()) e.genericUnhide.add(x.text) else for (d in x.sites) e.siteUnhide.add(d, at)
                    HideKind.HIDE -> if (x.sites.isEmpty()) {
                        val key = keyOf(x.text)
                        if (key != null) e.genericByKey.add(key, at) else e.genericAlways.add(x.text)
                    } else for (d in x.sites) e.siteHide.add(d, at)
                }
                if (x.kind != HideKind.UNHIDE) e.count++
            }
            is Call -> for (key in x.keys) e.siteCalls.add(key, at)
            is CallOff -> for (d in x.sites) e.siteCallExceptions.getOrPut(d) { HashSet() }.add(x.raw)
            is HideOff -> (if (x.all) e.noCosmetic else e.noGeneric).add(x.site)
        }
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
    fun update(context: Context, onlyMissing: Boolean = false): Int = synchronized(downloading) {
        var got = 0
        var tried = 0
        val wanted = AdLists.read(context).lists().filter { !onlyMissing || !fileOf(context, it.first).exists() }
        for ((id, address) in wanted) {
            onWork?.invoke(Work(tried, wanted.size))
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
        onWork?.invoke(null)
        if (tried > 0 && got == 0 && !load(context)) throw java.io.IOException("Couldn't download the filter lists")
        load(context)
        ruleCount
    }

    /** Held while lists download, so two updates never write the same file. */
    private val downloading = Any()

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

    /** Reads one line of a list: a [Rule], [Hide], [Call], [CallOff] or [HideOff], or null when there's nothing to use. */
    private fun parse(raw: String): Any? {
        val line = raw.trim()
        if (line.isEmpty() || line[0] == '!' || line[0] == '[' || line.startsWith("# ") || line == "#") return null
        val hideAt = line.indexOf("##")
        val unhideAt = line.indexOf("#@#")
        return when {
            unhideAt >= 0 -> {
                val body = line.substring(unhideAt + 3)
                if (body.startsWith("+js(")) parseScriptlet(line.substring(0, unhideAt), body, exception = true)
                else parseHide(line.substring(0, unhideAt), body, unhide = true)
            }
            hideAt >= 0 -> {
                val body = line.substring(hideAt + 2)
                if (body.startsWith("+js(")) parseScriptlet(line.substring(0, hideAt), body, exception = false)
                else parseHide(line.substring(0, hideAt), body, unhide = false)
            }
            // AdGuard's ways of writing the same things.
            line.contains("#%#//scriptlet(") -> {
                val at = line.indexOf("#%#//scriptlet(")
                parseScriptlet(line.substring(0, at), "+js(" + line.substring(at + "#%#//scriptlet(".length), exception = false)
            }
            line.contains("#?#") -> { val at = line.indexOf("#?#"); parseHide(line.substring(0, at), line.substring(at + 3), unhide = false) }
            line.contains("#$#") -> {
                val at = line.indexOf("#$#")
                val body = line.substring(at + 3).trim()
                val brace = body.indexOf('{')
                if (brace > 0 && body.endsWith("}")) {
                    val sel = body.substring(0, brace).trim()
                    val decl = body.substring(brace + 1, body.length - 1).trim()
                    parseHide(line.substring(0, at), "$sel:style($decl)", unhide = false)
                } else null
            }
            line.contains("#%#") || line.contains("#@?#") || line.contains("#@$#") || line.contains("#@%#") -> null
            else -> parseNetwork(line)
        }
    }

    private fun domainsOf(part: String) = part.split(',').map { it.trim().lowercase() }.filter { it.isNotEmpty() }

    /** The key a site name is filed under: its registrable site, or the name itself for "google.*". */
    private fun siteKey(d: String) = if (d.endsWith(".*")) d else site(d)

    private fun keysOf(domains: List<String>): Set<String> = domains.filter { !it.startsWith("~") }.mapTo(LinkedHashSet()) { siteKey(it) }

    /** Reads `site##+js(name, args)`: a script fix for those sites. */
    private fun parseScriptlet(domainsPart: String, body: String, exception: Boolean): Any? {
        if (!body.endsWith(")")) return null
        val inner = body.substring(4, body.length - 1)
        val domains = domainsOf(domainsPart)
        val positive = domains.filter { !it.startsWith("~") }
        // "#@#+js()" turns off every fix on the site; with a name, just that one.
        if (exception) return CallOff(positive, inner.trim())
        if (positive.isEmpty()) return null // general fixes for every site are left out
        val parts = Scriptlets.splitArgs(inner) ?: return null
        if (parts.isEmpty()) return null
        val name = Scriptlets.canonical(parts[0]) ?: return null
        return Call(domains, name, parts.drop(1), inner.trim())
    }

    private val unsupportedSelector = Regex(":(-abp-properties|matches-css|xpath|watch-attr|matches-attr|matches-media|others|if|if-not|nth-ancestor|matches-prop)", RegexOption.IGNORE_CASE)
    /** Steps the page has to run itself; the rest is plain CSS. */
    private val procedural = Regex(":(has-text|-abp-contains|contains|upward|min-text-length|matches-path|remove-attr|remove-class)\\(")

    private val styleEnd = Regex(":style\\((.*)\\)$")

    private fun parseHide(domainsPart: String, selector0: String, unhide: Boolean): Hide? {
        var selector = selector0.trim().replace(":-abp-has(", ":has(")
        if (selector.isEmpty() || selector.startsWith("+js") || selector.startsWith("^")) return null
        // Most selectors are a plain class or id. Patterns are slow to run on a phone, so only the others go through them.
        val steps = ':' in selector
        if (steps && unsupportedSelector.containsMatchIn(selector)) return null
        val domains = domainsOf(domainsPart)
        val everywhere = domains.all { it.startsWith("~") }
        if (steps && !unhide && procedural.containsMatchIn(selector)) {
            // Only for named sites: running these on every page would slow pages down.
            return if (everywhere || !cosmeticSafe(selector)) null else Hide(HideKind.PROCEDURAL, domains, selector)
        }
        val styled = if (selector.contains(":style(")) styleEnd.find(selector) else null
        if (styled != null) {
            if (unhide) return null
            val sel = selector.substring(0, styled.range.first).trim()
            val decl = styled.groupValues[1].trim()
            if (sel.isEmpty() || decl.contains("url(", ignoreCase = true) || decl.contains('{')) return null
            val css = "$sel{" + decl.split(';').filter { it.isNotBlank() }.joinToString(";") { if (it.contains("!important")) it else "$it !important" } + "}"
            return Hide(HideKind.STYLE, domains, css)
        }
        // ":remove()" on a plain selector: hiding it does the same job.
        if (selector.endsWith(":remove()")) selector = selector.removeSuffix(":remove()")
        if (selector.contains(":remove(") || selector.contains(":style(")) return null
        if (domains.isNotEmpty() && everywhere) return null // only "not on" sites: skipped
        return Hide(if (unhide) HideKind.UNHIDE else HideKind.HIDE, domains, selector)
    }

    /** A procedural rule the page can run safely: balanced brackets and no script in it. */
    private fun cosmeticSafe(sel: String): Boolean {
        var depth = 0
        for (c in sel) { if (c == '(') depth++ else if (c == ')') depth--; if (depth < 0) return false }
        return depth == 0 && !sel.contains("</") && sel.length < 600
    }

    private fun isLetter(c: Char) = c in 'a'..'z' || c in 'A'..'Z' || c == '_'

    /** The first class (".x") or id ("#x") a selector names, as "c:x" or "i:x". Read by hand: see [parseHide]. */
    internal fun keyOf(selector: String): String? {
        var at = 0
        while (at < selector.length - 1 && !((selector[at] == '.' || selector[at] == '#') && isLetter(selector[at + 1]))) at++
        if (at >= selector.length - 1) return null
        var end = at + 2
        while (end < selector.length && (isLetter(selector[end]) || selector[end] in '0'..'9' || selector[end] == '-')) end++
        // A class or id inside :not() doesn't say the element has it.
        val not = selector.lastIndexOf(":not(", at)
        if (not in 0 until at && selector.indexOf(')', not) !in not until at) return null
        return (if (selector[at] == '.') "c:" else "i:") + selector.substring(at + 1, end)
    }

    private fun parseNetwork(line0: String): Any? {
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
        var regex: String? = null
        if (line.length > 2 && line.startsWith("/") && line.endsWith("/")) {
            regex = line.substring(1, line.length - 1)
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
                if (name in skipOptions) return null
                when {
                    o == "badfilter" -> return null
                    name == "generichide" || name == "ghide" || name == "elemhide" || name == "ehide" -> {
                        // "@@||site^$generichide": no general hiding there; "elemhide": no hiding at all.
                        if (exception && line.startsWith("||")) {
                            val h = line.substring(2).trimEnd('^', '|', '*', '/').lowercase()
                            if (h.isNotEmpty() && !h.contains('/')) return HideOff(h, all = name.startsWith("e"))
                        }
                        return null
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
            if (!exception && domains == null && toHosts == null) return null
            if (exception && !document && domains == null) return null
        }
        // A rule only for pop-ups or for whole pages never blocks what a page loads.
        if (!exception && (popupOnly || (types == T_DOC && !popup))) {
            if (!popup) return null
        }
        return Rule(
            exception, p, hostAnchor, start, end, third, domains, notDomains, popup, popupOnly, document && exception && !typedOther, types, notTypes,
            important, regex, options.contains("match-case"), redirect, denyAllow, toHosts, notToHosts,
        )
    }

    /** Whether a pattern is just a site's name, with or without a "^" after it. */
    private fun isPlainHost(p: String): Boolean {
        val end = if (p.endsWith("^")) p.length - 1 else p.length
        for (i in 0 until end) { val c = p[i]; if (c !in 'a'..'z' && c !in '0'..'9' && c != '.' && c != '-') return false }
        return end > 0
    }

    private fun inToken(c: Char) = c in 'a'..'z' || c in '0'..'9' || c == '%'

    /** Calls [use] with where each word of two letters or more starts and ends. */
    private inline fun words(s: String, use: (from: Int, to: Int) -> Unit) {
        var a = 0
        while (a < s.length) {
            var b = a
            while (b < s.length && inToken(s[b])) b++
            if (b - a >= 2) use(a, b)
            a = b + 1
        }
    }

    /** The longest word in a pattern that isn't cut by a "*", so it must appear whole in a matching address. */
    internal fun bestToken(p: String): String? {
        var from = 0
        var to = 0
        words(p) { a, b ->
            val cut = (a > 0 && p[a - 1] == '*') || (b < p.length && p[b] == '*')
            if (!cut && b - a > to - from) { from = a; to = b }
        }
        return if (to > from) p.substring(from, to) else null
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
        if (r.regexText != null) return r.regex?.containsMatchIn(url) == true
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
        e: Engine, hosts: RuleIndex, tokens: RuleIndex, loose: List<Rule>,
    ): Rule? {
        val hs = url.indexOf("://").let { if (it < 0) 0 else it + 3 }
        val he = hs + reqHost.length
        var h = reqHost
        while (true) {
            hosts.forEach(h) { at -> val r = e.rule(at); if (r != null && r.host == h && optionsMatch(r, reqHost, pageHost, popup, kind) && cssOk(r, kind, reqHost, pageHost)) return r }
            val dot = h.indexOf('.')
            if (dot < 0) break
            h = h.substring(dot + 1)
        }
        val seen = HashSet<String>()
        words(url) { from, to ->
            val t = url.substring(from, to)
            if (seen.add(t)) tokens.forEach(t) { at -> val r = e.rule(at); if (r != null && optionsMatch(r, reqHost, pageHost, popup, kind) && cssOk(r, kind, reqHost, pageHost) && matchPattern(r, url, hs, he)) return r }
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
            e.hostExceptions.forEach(h) { at -> val r = e.rule(at); if (r != null && r.host == h && r.document) return true }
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
        val hit = find(lower, reqHost, pageHost, false, kind, e, e.hostRules, e.tokenRules, e.looseRules) ?: return null
        if (!hit.important && find(lower, reqHost, pageHost, false, kind, e, e.hostExceptions, e.tokenExceptions, e.looseExceptions) != null) return null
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
        if (find(lower, reqHost, pageHost, true, T_DOC, e, e.hostRules, e.tokenRules, e.looseRules) == null) return false
        return find(lower, reqHost, pageHost, true, T_DOC, e, e.hostExceptions, e.tokenExceptions, e.looseExceptions) == null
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
            hides(e, e.siteHide, h, out)
            hides(e, e.siteUnhide, h, unhide)
            hides(e, e.siteStyle, h, styles)
        }
        val generic = !underAny(host, e.noGeneric)
        if (generic) {
            out.addAll(e.genericAlways)
            styles.addAll(e.styleAlways)
        }
        return css(out.filter { it !in unhide && it !in e.genericUnhide }.distinct()) + styles.distinct().joinToString("\n")
    }

    /** Adds what the rules filed under site [name] say to [out]. */
    private fun hides(e: Engine, index: RuleIndex, name: String, out: MutableCollection<String>) {
        index.forEach(name) { at -> (parse(e.text.line(at)) as? Hide)?.let { if (name in it.sites) out.add(it.text) } }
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
        // By line, so one filed under two of the names isn't run twice.
        val calls = LinkedHashMap<Int, Call>()
        for (k in keys) e.siteCalls.forEach(k) { at -> (parse(e.text.line(at)) as? Call)?.let { if (k in it.keys) calls[at] = it } }
        val proc = LinkedHashSet<Pair<List<String>, String>>()
        if (cosmetic) for (k in keys) e.siteProcedural.forEach(k) { at ->
            (parse(e.text.line(at)) as? Hide)?.let { if (k in keysOf(it.domains)) proc.add(it.domains to it.text) }
        }
        if (calls.isEmpty() && proc.isEmpty()) return null
        // Fixes a site's exception rules turn off: all of them ("") or by their text.
        val off = HashSet<String>()
        for ((d, set) in e.siteCallExceptions) if (d == site || d.endsWith(".$site") || site.endsWith(".$d")) off.addAll(set)
        if ("" in off) return if (proc.isEmpty()) null else Scriptlets.build(emptyList(), proc.toList())
        val kept = calls.values.filter { it.raw !in off }.map { Triple(it.domains, it.name, it.args) }
        if (kept.isEmpty() && proc.isEmpty()) return null
        return Scriptlets.build(kept, proc.toList())
    }

    /** General hiding rules for the classes and ids a page has, as CSS. */
    fun genericCss(host: String, keys: List<String>): String {
        if (!enabled || !cosmetic) return ""
        val e = engine
        if (underAny(host, e.noCosmetic) || underAny(host, e.noGeneric)) return ""
        val unhide = HashSet<String>()
        var h = host.lowercase()
        while (true) {
            hides(e, e.siteUnhide, h, unhide)
            val dot = h.indexOf('.')
            if (dot < 0) break
            h = h.substring(dot + 1)
        }
        val out = ArrayList<String>()
        for (k in keys) e.genericByKey.forEach(k) { at ->
            val s = (parse(e.text.line(at)) as? Hide)?.text
            if (s != null && s !in unhide && s !in e.genericUnhide && keyOf(s) == k) out.add(s)
        }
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
