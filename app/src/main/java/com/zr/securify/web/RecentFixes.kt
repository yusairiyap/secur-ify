package com.zr.securify.web

/**
 * The script fixes of the last few sites opened in normal tabs that have any, in memory only,
 * so a new tab starts with them. Secure tabs neither add to it nor use it.
 */
object RecentFixes {
    private const val MOST = 12
    private val kept = LinkedHashMap<String, String>()
    private var version = -1

    /** [v] is the filter lists' version: fixes from older lists are dropped. */
    fun add(v: Int, site: String, js: String) {
        sync(v)
        kept.remove(site)
        kept[site] = js
        while (kept.size > MOST) kept.remove(kept.keys.first())
    }

    fun all(v: Int): Map<String, String> {
        sync(v)
        return kept.toMap()
    }

    fun clear() = kept.clear()

    private fun sync(v: Int) {
        if (v != version) kept.clear()
        version = v
    }
}
