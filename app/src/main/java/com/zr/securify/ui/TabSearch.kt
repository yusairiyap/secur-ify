package com.zr.securify.ui

/** Finds tabs by what you type: every word has to be somewhere in the title, the address or the group's name. */
object TabSearch {
    /** How well it fits, higher first, or null when it doesn't. */
    fun score(query: String, title: String, url: String, group: String? = null): Int? {
        val words = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return 0
        val t = title.lowercase()
        val u = url.lowercase().substringAfter("://").removePrefix("www.")
        val g = group?.lowercase().orEmpty()
        var sum = 0
        for (w in words) sum += when {
            t.startsWith(w) -> 6
            startsWord(t, w) -> 5
            u.startsWith(w) -> 4
            w in t -> 3
            startsWord(g, w) -> 3
            w in u -> 2
            else -> return null
        }
        return sum
    }

    private fun startsWord(text: String, w: String): Boolean {
        var i = text.indexOf(w)
        while (i >= 0) {
            if (i == 0 || !text[i - 1].isLetterOrDigit()) return true
            i = text.indexOf(w, i + 1)
        }
        return false
    }

    /** The ones that fit, best first; equals keep their order. */
    fun <T> find(query: String, list: List<T>, score: (T) -> Int?): List<T> =
        if (query.isBlank()) list else list.mapNotNull { x -> score(x)?.let { x to it } }.sortedByDescending { it.second }.map { it.first }
}
