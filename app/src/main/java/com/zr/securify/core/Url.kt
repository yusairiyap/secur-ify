package com.zr.securify.core

import java.net.URLEncoder

/** Turns what you type in the address bar into a URL. */
object UrlUtil {
    private val scheme = Regex("^[a-zA-Z][a-zA-Z0-9+.\\-]*://")
    private val hostLike = Regex("^(localhost|[\\w\\-]+(\\.[\\w\\-]+)+|\\[[0-9a-fA-F:]+])(:\\d+)?([/?#].*)?$")
    private val localNet = Regex("^(10|127|192\\.168|172\\.(1[6-9]|2\\d|3[01]))\\.")

    /** A URL if the text looks like one, otherwise a search with [template] (`%s` is the query). */
    fun fromInput(input: String, template: String): String {
        val text = input.trim()
        if (text.isEmpty()) return ""
        if (scheme.containsMatchIn(text) || text.startsWith("about:") || text.startsWith("data:")) return text
        if (!text.contains(' ') && hostLike.matches(text)) {
            val isLocal = text.startsWith("localhost") || localNet.containsMatchIn(text)
            return "${if (isLocal) "http" else "https"}://$text"
        }
        return template.replace("%s", URLEncoder.encode(text, "UTF-8"))
    }

    /** The host part of [url], or "" when it has none. */
    fun rawHost(url: String): String {
        val i = url.indexOf("://")
        if (i <= 0) return ""
        var rest = url.substring(i + 3)
        val end = rest.indexOfFirst { it == '/' || it == '?' || it == '#' }
        if (end >= 0) rest = rest.substring(0, end)
        rest = rest.substringAfterLast('@')
        if (rest.startsWith("[")) return rest.substringBefore(']') + "]"
        return rest.substringBefore(':').lowercase()
    }

    /** The host without "www.", for the address bar. */
    fun host(url: String): String {
        val h = rawHost(url)
        if (h.isEmpty()) return url
        return if (h.startsWith("www.")) h.substring(4) else h
    }

    fun engineName(key: String): String = SearchEngines.all[key]?.first ?: "DuckDuckGo"

    fun isHttps(url: String) = url.startsWith("https://")

    /** The first letter to show when a site has no icon yet. */
    fun initial(titleOrUrl: String): String {
        val h = host(titleOrUrl)
        return if (h.isEmpty()) "?" else h.substring(0, 1).uppercase()
    }
}

/** Search engines that don't need an account. */
object SearchEngines {
    val all: Map<String, Pair<String, String>> = linkedMapOf(
        "duckduckgo" to ("DuckDuckGo" to "https://duckduckgo.com/?q=%s"),
        "brave" to ("Brave Search" to "https://search.brave.com/search?q=%s"),
        "startpage" to ("Startpage" to "https://www.startpage.com/do/search?q=%s"),
        "ecosia" to ("Ecosia" to "https://www.ecosia.org/search?q=%s"),
        "google" to ("Google" to "https://www.google.com/search?q=%s"),
        "bing" to ("Bing" to "https://www.bing.com/search?q=%s"),
    )
}

/** Encrypted DNS (DNS over HTTPS) providers. None need an account. */
object DnsProviders {
    val all: Map<String, Pair<String, String>> = linkedMapOf(
        "off" to ("Phone default (not encrypted)" to ""),
        "cloudflare" to ("Cloudflare (fast, default)" to "https://cloudflare-dns.com/dns-query"),
        "mullvad" to ("Mullvad (no logs)" to "https://dns.mullvad.net/dns-query"),
        "quad9" to ("Quad9 (blocked on some networks)" to "https://dns.quad9.net/dns-query"),
        "adguard" to ("AdGuard (blocks ads)" to "https://dns.adguard-dns.com/dns-query"),
        "google" to ("Google" to "https://dns.google/dns-query"),
        "custom" to ("Custom address" to ""),
    )

    /** The service's name alone. */
    fun name(key: String) = (all[key]?.first ?: key).substringBefore('(').trim()

    /** The few words about it, or null. */
    fun note(key: String) = all[key]?.first?.substringAfter('(', "")?.removeSuffix(")")?.replaceFirstChar { it.uppercase() }?.ifEmpty { null }
}
