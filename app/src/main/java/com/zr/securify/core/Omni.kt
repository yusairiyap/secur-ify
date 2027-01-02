package com.zr.securify.core

import com.zr.securify.data.SiteLink
import java.net.URLDecoder

/** What the address page offers from this phone while you type: earlier searches, bookmarks and visited pages. */
object Omni {
    /** Whether the best of your own sites come [mine] first, before what the search engine suggests. */
    const val MINE = "mine"
    const val SEARCH = "search"

    class Own(val searches: List<String>, val sites: List<SiteLink>)

    /** What was searched for, if [url] is a search engine's page of results. */
    fun searched(url: String): String? {
        val host = UrlUtil.host(url)
        if (SearchEngines.all.values.none { UrlUtil.host(it.second) == host }) return null
        val q = Regex("[?&](?:q|query)=([^&#]+)").find(url)?.groupValues?.get(1) ?: return null
        return runCatching { URLDecoder.decode(q, "UTF-8") }.getOrNull()?.trim()?.ifEmpty { null }
    }

    /** What was searched for lately, newest first, each once. */
    fun recent(history: List<SiteLink>, max: Int = 8): List<String> {
        val out = LinkedHashMap<String, String>()
        for (link in history) {
            val asked = searched(link.url) ?: continue
            out.putIfAbsent(asked.lowercase(), asked)
            if (out.size == max) break
        }
        return out.values.toList()
    }

    /**
     * What matches [text], best first, much like Chrome: a site whose name starts with it, then words that
     * start with it, then the rest. Every word typed has to be found. Lately visited wins a tie.
     */
    fun find(text: String, bookmarks: List<SiteLink>, history: List<SiteLink>, max: Int = 8, maxSearches: Int = 3): Own {
        val words = text.lowercase().split(' ').filter { it.isNotEmpty() }
        if (words.isEmpty()) return Own(emptyList(), emptyList())
        val whole = words.joinToString(" ")
        val searches = LinkedHashMap<String, String>()
        val sites = ArrayList<Pair<Int, SiteLink>>()
        val seen = HashSet<String>()
        for ((k, link) in (bookmarks.asSequence() + history.asSequence()).withIndex()) {
            val saved = k < bookmarks.size
            val asked = if (saved) null else searched(link.url)
            if (asked != null) {
                // The same search twice is one search, and its page of results isn't a site to go to.
                val low = asked.lowercase()
                if (low != whole && (low.startsWith(whole) || low.contains(" $whole"))) searches.putIfAbsent(low, asked)
                continue
            }
            val title = link.title.lowercase()
            val url = link.url.lowercase().substringAfter("://").removePrefix("www.")
            val host = url.substringBefore('/')
            val parts = words.map { w ->
                when {
                    host.startsWith(w) || w.length > 1 && host.contains(".$w") -> 9
                    starts(title, w) -> 4
                    starts(url, w) -> 3
                    title.contains(w) || url.contains(w) -> 1
                    else -> 0
                }
            }
            if (0 in parts) continue
            var score = parts.sum()
            // One page often has several addresses; the same name on the same site is shown once.
            if (!seen.add(url.removeSuffix("/")) || !seen.add("$host|$title")) continue
            // A site's front page is what's usually meant by its name.
            if (!url.removeSuffix("/").contains('/')) score += 2
            if (saved) score += 2
            sites += score to link
        }
        // Keeps the order they came in where they're equal: bookmarks, then the latest visits.
        return Own(searches.values.take(maxSearches), sites.sortedByDescending { it.first }.take(max).map { it.second })
    }

    private fun starts(s: String, w: String): Boolean {
        var i = s.indexOf(w)
        while (i >= 0) { if (i == 0 || !s[i - 1].isLetterOrDigit()) return true; i = s.indexOf(w, i + 1) }
        return false
    }
}
