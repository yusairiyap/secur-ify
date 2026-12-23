package com.zr.securify.ext

/**
 * Which addresses an extension or script runs on. Every kind of rule becomes one regular
 * expression that means the same in Kotlin and JavaScript, so the page can check its own frames.
 */
object UrlRules {
    private const val ANY_WEB = "^https?://"

    private fun escape(s: String): String = buildString { for (c in s) { if (!c.isLetterOrDigit() && c != '_' && c.code < 128) append('\\'); append(c) } }

    private fun glob(s: String): String = s.split('*').joinToString(".*") { escape(it) }

    /** A Chrome match pattern: a scheme, a site and a path, with stars. Null when it can't match a web page. */
    fun match(pattern: String): String? {
        val p = pattern.trim()
        if (p == "<all_urls>" || p == "*") return ANY_WEB
        val m = Regex("^(\\*|https?|http\\*|wss?|file|ftp)://([^/]*)(/.*)?$").find(p) ?: return null
        val scheme = when (m.groupValues[1]) { "*", "http*" -> "https?"; "http" -> "http"; "https" -> "https"; else -> return null }
        var host = m.groupValues[2].lowercase()
        var port = "(:\\d+)?"
        Regex(":(\\d+|\\*)$").find(host)?.let {
            host = host.dropLast(it.value.length)
            if (it.groupValues[1] != "*") port = it.value
        }
        val h = when {
            host == "*" -> "[^/?#@]+"
            host.startsWith("*.") && '*' !in host.drop(2) && host.length > 2 -> "([^/?#@]*\\.)?" + escape(host.drop(2))
            // Not allowed by Chrome, but script writers use them.
            '*' in host -> host.split('*').joinToString("[^/?#@]*") { escape(it) }
            host.isEmpty() -> return null
            else -> escape(host)
        }
        return "^$scheme://$h$port" + glob(m.groupValues[3].ifEmpty { "/*" }) + "$"
    }

    /** A userscript's `@include`: a regular expression between slashes, or text with stars. */
    fun include(rule: String): String? {
        val r = rule.trim()
        if (r.isEmpty()) return null
        if (r.length > 2 && r.startsWith("/") && r.endsWith("/")) return r.substring(1, r.length - 1).takeIf { runCatching { Regex(it) }.isSuccess }
        if (r == "*") return ANY_WEB
        // ".tld" stands for any ending, like .com or .co.uk.
        return "^" + glob(r).replace("\\.tld", "(\\.[a-z0-9-]+){1,2}") + "$"
    }

    /** Chrome's `include_globs`: `*` and `?`. */
    fun globs(rule: String): String = "^" + buildString { for (c in rule) append(when (c) { '*' -> ".*"; '?' -> "."; else -> escape("$c") }) } + "$"

    /**
     * The sites WebView should add a script to, so other sites never load it at all. "*" when a
     * rule could match anywhere. The script still checks the rest of the address itself.
     */
    fun origins(patterns: List<String>): Set<String> {
        val out = LinkedHashSet<String>()
        for (p in patterns) {
            val m = Regex("^(\\*|https?|http\\*)://(\\*\\.)?([a-z0-9.-]+)(/.*)?$", RegexOption.IGNORE_CASE).find(p.trim()) ?: return setOf("*")
            val host = m.groupValues[3].lowercase()
            val schemes = when (m.groupValues[1].lowercase()) { "http" -> listOf("http"); "https" -> listOf("https"); else -> listOf("https", "http") }
            for (s in schemes) {
                out += "$s://$host"
                if (m.groupValues[2].isNotEmpty()) out += "$s://*.$host"
            }
            // A long list costs more to compare than it saves.
            if (out.size > 200) return setOf("*")
        }
        return out
    }

    private val made = java.util.concurrent.ConcurrentHashMap<String, Regex>()
    private fun regex(source: String): Regex = made.getOrPut(source) { runCatching { Regex(source) }.getOrDefault(Regex("(?!)")) }

    fun hits(sources: List<String>, url: String): Boolean {
        val u = url.substringBefore('#')
        return sources.any { regex(it).containsMatchIn(u) }
    }

    /** Whether [host] is one of [sites] or under one. */
    fun onSite(host: String, sites: Collection<String>): Boolean = sites.any { host == it || host.endsWith(".$it") }
}
