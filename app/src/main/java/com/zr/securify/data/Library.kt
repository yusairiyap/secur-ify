package com.zr.securify.data

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.zr.securify.core.SavedPrefs
import org.json.JSONArray
import org.json.JSONObject

@Immutable
data class SiteLink(
    val title: String,
    val url: String,
    val time: Long = System.currentTimeMillis(),
    /** Shortcuts only: null shows the site's own icon, "letter" its first letter, and a file path a photo. */
    val icon: String? = null,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("t", title)
        put("u", url)
        put("d", time)
        if (icon != null) put("i", icon)
    }

    companion object {
        fun fromJson(o: JSONObject) = SiteLink(
            title = o.optString("t", ""),
            url = o.optString("u", ""),
            time = o.optLong("d", 0),
            icon = if (o.has("i") && !o.isNull("i")) o.optString("i") else null,
        )

        fun listFromJson(raw: String): List<SiteLink> = try {
            val arr = JSONArray(raw)
            List(arr.length()) { fromJson(arr.getJSONObject(it)) }
        } catch (_: Exception) {
            emptyList()
        }

        fun listToJson(list: List<SiteLink>): String = JSONArray().apply { list.forEach { put(it.toJson()) } }.toString()
    }
}

/** Bookmarks, history (normal tabs only) and the home screen shortcuts. */
class Library(private val sp: SavedPrefs) {
    val bookmarks = mutableStateListOf<SiteLink>()
    val history = mutableStateListOf<SiteLink>()
    val shortcuts = mutableStateListOf<SiteLink>()
    var openTabs: List<String> = emptyList()
        private set

    /** True when the last start never reached [markStarted] (it failed or hung). */
    var lastStartUnfinished by mutableStateOf(false)
        private set

    fun load() {
        bookmarks.clear(); bookmarks.addAll(read("bookmarks"))
        history.clear(); history.addAll(read("history"))
        shortcuts.clear()
        shortcuts.addAll(if (sp.contains("shortcuts")) read("shortcuts") else defaults)
        openTabs = sp.getStringList("openTabs") ?: emptyList()
        lastStartUnfinished = sp.getBool("starting") ?: false
        sp.edit { putBool("starting", true) }
    }

    fun markStarted() = sp.edit { putBool("starting", false) }

    // Older versions saved a switch under "history" too; skip anything that isn't text.
    private fun read(key: String): List<SiteLink> = sp.getString(key)?.let { SiteLink.listFromJson(it) } ?: emptyList()

    private fun write(key: String, list: List<SiteLink>) = sp.edit { putString(key, SiteLink.listToJson(list)) }

    fun isBookmarked(url: String) = bookmarks.any { it.url == url }

    /** Adds or removes a bookmark. Returns true when it was added. */
    fun toggleBookmark(title: String, url: String): Boolean {
        val adding = !isBookmarked(url)
        if (!adding) bookmarks.removeAll { it.url == url }
        else bookmarks.add(0, SiteLink(title.ifEmpty { url }, url))
        write("bookmarks", bookmarks)
        return adding
    }

    fun removeBookmark(link: SiteLink) {
        bookmarks.remove(link)
        write("bookmarks", bookmarks)
    }

    fun addHistory(title: String, url: String) {
        if (url.isEmpty() || !url.startsWith("http")) return
        history.removeAll { it.url == url }
        history.add(0, SiteLink(title.ifEmpty { url }, url))
        if (history.size > 500) history.removeRange(500, history.size)
        write("history", history)
    }

    fun removeHistory(link: SiteLink) {
        history.remove(link)
        write("history", history)
    }

    fun clearHistory() {
        history.clear()
        PageShots.clear()
        write("history", history)
    }

    fun addShortcut(title: String, url: String) {
        shortcuts.removeAll { it.url == url }
        shortcuts.add(SiteLink(title, url))
        write("shortcuts", shortcuts)
    }

    fun removeShortcut(link: SiteLink) {
        shortcuts.remove(link)
        write("shortcuts", shortcuts)
    }

    /** Puts [link] back at [index], for Undo after a remove. */
    fun insertShortcut(index: Int, link: SiteLink) {
        shortcuts.add(index.coerceIn(0, shortcuts.size), link)
        write("shortcuts", shortcuts)
    }

    /** Moves [link] into [target]'s place. */
    fun moveShortcut(link: SiteLink, target: SiteLink) {
        val from = shortcuts.indexOf(link)
        val to = shortcuts.indexOf(target)
        if (from < 0 || to < 0 || from == to) return
        shortcuts.removeAt(from)
        shortcuts.add(to, link)
        write("shortcuts", shortcuts)
    }

    fun editShortcut(link: SiteLink, title: String, url: String, icon: String?) {
        val i = shortcuts.indexOf(link)
        if (i < 0) return
        shortcuts[i] = SiteLink(title, url, link.time, icon)
        write("shortcuts", shortcuts)
    }

    fun saveOpenTabs(urls: List<String>) {
        openTabs = urls
        sp.edit { putStringList("openTabs", urls) }
    }

    /**
     * Bookmarks first, then history, that match what you typed. Secure tabs
     * get bookmarks only: they never read history.
     */
    fun suggest(text: String, max: Int = 8, bookmarksOnly: Boolean = false): List<SiteLink> {
        val q = text.trim().lowercase()
        if (q.isEmpty()) return bookmarks.take(max)
        val seen = HashSet<String>()
        val out = ArrayList<SiteLink>()
        val pool = if (bookmarksOnly) bookmarks.toList() else bookmarks + history
        for (link in pool) {
            if (out.size >= max) break
            if (link.url in seen) continue
            if (link.url.lowercase().contains(q) || link.title.lowercase().contains(q)) {
                seen += link.url
                out += link
            }
        }
        return out
    }

    companion object {
        val defaults = listOf(
            SiteLink("DuckDuckGo", "https://duckduckgo.com"),
            SiteLink("Wikipedia", "https://en.wikipedia.org"),
            SiteLink("GitHub", "https://github.com"),
            SiteLink("YouTube", "https://m.youtube.com"),
            SiteLink("Reddit", "https://www.reddit.com"),
            SiteLink("Hacker News", "https://news.ycombinator.com"),
        )
    }
}
