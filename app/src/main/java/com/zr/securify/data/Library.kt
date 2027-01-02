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
    /** Bookmarks only: the folder it's in, or "" for the top level. */
    val folder: String = "",
    /** Bookmarks only: shown on the bookmark bar as its icon alone, without its name. */
    val iconOnly: Boolean = false,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("t", title)
        put("u", url)
        put("d", time)
        if (icon != null) put("i", icon)
        if (folder.isNotEmpty()) put("f", folder)
        if (iconOnly) put("o", true)
    }

    companion object {
        fun fromJson(o: JSONObject) = SiteLink(
            title = o.optString("t", ""),
            url = o.optString("u", ""),
            time = o.optLong("d", 0),
            icon = if (o.has("i") && !o.isNull("i")) o.optString("i") else null,
            folder = o.optString("f", ""),
            iconOnly = o.optBoolean("o", false),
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

/** A bookmark folder. [parent] is "" for the top level. */
@Immutable
data class BookmarkFolder(val id: String, val name: String, val parent: String = "") {
    fun toJson(): JSONObject = JSONObject().apply { put("id", id); put("n", name); if (parent.isNotEmpty()) put("p", parent) }

    companion object {
        fun listFromJson(raw: String): List<BookmarkFolder> = try {
            val arr = JSONArray(raw)
            List(arr.length()) { arr.getJSONObject(it).let { o -> BookmarkFolder(o.optString("id"), o.optString("n"), o.optString("p", "")) } }
                .filter { it.id.isNotEmpty() }
        } catch (_: Exception) {
            emptyList()
        }
    }
}

/** Bookmarks, history (normal tabs only) and the home screen shortcuts. */
class Library(private val sp: SavedPrefs) {
    val bookmarks = mutableStateListOf<SiteLink>()
    val folders = mutableStateListOf<BookmarkFolder>()
    val history = mutableStateListOf<SiteLink>()
    val shortcuts = mutableStateListOf<SiteLink>()
    var openTabs: List<String> = emptyList()
    /** The panes, their sizes and which tab each showed, as JSON, for reopening the same layout. */
    var openLayout: String = ""
        private set

    /** True when the last start never reached [markStarted] (it failed or hung). */
    var lastStartUnfinished by mutableStateOf(false)
        private set

    fun load() {
        reload()
        openTabs = sp.getStringList("openTabs") ?: emptyList()
        openLayout = sp.getString("openLayout") ?: ""
        lastStartUnfinished = sp.getBool("starting") ?: false
        sp.edit { putBool("starting", true) }
    }

    /** Reads everything but the open tabs again, after sharing some of it started or stopped, or another device changed it. */
    fun reload() {
        bookmarks.become(read("bookmarks"))
        folders.become(sp.getString("bookmarkFolders")?.let { BookmarkFolder.listFromJson(it) } ?: emptyList())
        // A bookmark whose folder is gone goes back to the top level.
        val ids = folders.map { it.id }.toSet()
        if (bookmarks.any { it.folder.isNotEmpty() && it.folder !in ids }) {
            bookmarks.replaceAll { if (it.folder.isNotEmpty() && it.folder !in ids) it.copy(folder = "") else it }
        }
        history.become(read("history"))
        shortcuts.become(if (sp.contains("shortcuts")) read("shortcuts") else defaults)
    }

    /** Only when it's different, so a list that's on the screen isn't drawn again for nothing. */
    private fun <T> MutableList<T>.become(now: List<T>) { if (this != now) { clear(); addAll(now) } }

    fun markStarted() = sp.edit { putBool("starting", false) }

    // Older versions saved a switch under "history" too; skip anything that isn't text.
    private fun read(key: String): List<SiteLink> = sp.getString(key)?.let { SiteLink.listFromJson(it) } ?: emptyList()

    private fun write(key: String, list: List<SiteLink>) = sp.edit { putString(key, SiteLink.listToJson(list)) }

    fun isBookmarked(url: String) = bookmarks.any { it.url == url }

    /** Adds or removes a bookmark. Returns true when it was added. */
    fun toggleBookmark(title: String, url: String, folder: String = ""): Boolean {
        val adding = !isBookmarked(url)
        val into = folder.takeIf { it.isEmpty() || folder(it) != null } ?: ""
        if (!adding) bookmarks.removeAll { it.url == url }
        else {
            // A new bookmark goes to the top of its folder.
            val first = bookmarks.indexOfFirst { it.folder == into }
            bookmarks.add(if (first < 0) (if (into.isEmpty()) 0 else bookmarks.size) else first, SiteLink(title.ifEmpty { url }, url, folder = into))
        }
        write("bookmarks", bookmarks)
        return adding
    }

    fun removeBookmark(link: SiteLink) {
        bookmarks.remove(link)
        write("bookmarks", bookmarks)
    }

    /** Changes a bookmark's name or address, keeping its place and folder. */
    fun updateBookmark(link: SiteLink, title: String, url: String) {
        val i = bookmarks.indexOfFirst { it.url == link.url }
        if (i < 0 || url.isBlank()) return
        if (url != link.url && bookmarks.any { it.url == url }) return
        bookmarks[i] = bookmarks[i].copy(title = title.trim().ifEmpty { url }, url = url.trim())
        saveBookmarks()
    }

    /** Shows a bookmark on the bookmark bar as its icon alone, or with its name again. */
    fun setIconOnly(url: String, on: Boolean) {
        val i = bookmarks.indexOfFirst { it.url == url }
        if (i < 0 || bookmarks[i].iconOnly == on) return
        bookmarks[i] = bookmarks[i].copy(iconOnly = on)
        saveBookmarks()
    }

    /** Puts [link] back where it was, for Undo after a remove. */
    fun restoreBookmark(index: Int, link: SiteLink) {
        if (isBookmarked(link.url)) return
        bookmarks.add(index.coerceIn(0, bookmarks.size), link)
        saveBookmarks()
    }

    /** All the bookmarks and folders as they are, for Undo after something happened to several. */
    class Keepsake(val bookmarks: List<SiteLink>, val folders: List<BookmarkFolder>)
    fun keepsake() = Keepsake(bookmarks.toList(), folders.toList())

    /**
     * Puts back what's gone or was moved since [was], each where it was. Anything added in the meantime stays.
     * [folders] says it's about where things are, so what's still there goes back to its folder.
     */
    fun back(was: Keepsake, folders: Boolean = false) {
        for ((i, f) in was.folders.withIndex()) {
            val now = this.folders.indexOfFirst { it.id == f.id }
            if (now < 0) this.folders.add(i.coerceAtMost(this.folders.size), f) else if (folders) this.folders[now] = this.folders[now].copy(parent = f.parent)
        }
        for ((i, b) in was.bookmarks.withIndex()) {
            val now = bookmarks.indexOfFirst { it.url == b.url }
            if (now < 0) bookmarks.add(i.coerceAtMost(bookmarks.size), b)
            else if (folders && bookmarks[now].folder != b.folder) { val m = bookmarks.removeAt(now).copy(folder = b.folder); bookmarks.add(i.coerceAtMost(bookmarks.size), m) }
        }
        saveFolders(); saveBookmarks()
    }

    /** Deletes the bookmarks at [urls], and the folders [dirs] with everything in them. */
    fun removeMany(urls: Set<String>, dirs: Set<String>) {
        bookmarks.removeAll { it.url in urls }
        saveBookmarks()
        for (d in dirs) deleteFolder(d)
    }

    /** Moves several at once, in the order they have. Answers how many there were to move. */
    fun moveMany(urls: Set<String>, dirs: Set<String>, folder: String): Int {
        var n = 0
        for (d in dirs) if (folder(d)?.parent != folder && !(folder.isNotEmpty() && isInside(folder, d))) { moveFolder(d, folder); n++ }
        val going = bookmarks.filter { it.url in urls && it.folder != folder }
        if (going.isNotEmpty()) {
            bookmarks.removeAll(going)
            val first = bookmarks.indexOfFirst { it.folder == folder }
            bookmarks.addAll(if (first < 0) bookmarks.size else first, going.map { it.copy(folder = folder) })
            saveBookmarks()
        }
        return n + going.size
    }

    private fun saveBookmarks() = write("bookmarks", bookmarks)
    private fun saveFolders() = sp.edit { putString("bookmarkFolders", JSONArray().apply { folders.forEach { put(it.toJson()) } }.toString()) }

    fun bookmarksIn(folder: String) = bookmarks.filter { it.folder == folder }
    fun foldersIn(parent: String) = folders.filter { it.parent == parent }
    fun folder(id: String) = folders.firstOrNull { it.id == id }

    /** The folders from the top level down to [id], for the path shown above the list. */
    fun pathTo(id: String): List<BookmarkFolder> {
        val out = ArrayList<BookmarkFolder>()
        var f = folder(id)
        while (f != null && out.size < 32) { out.add(0, f); f = folder(f.parent) }
        return out
    }

    /** How many bookmarks are in [id] and every folder inside it. */
    fun countIn(id: String): Int = bookmarks.count { it.folder == id } + foldersIn(id).sumOf { countIn(it.id) }

    fun addFolder(name: String, parent: String = ""): BookmarkFolder {
        val f = BookmarkFolder("f" + System.nanoTime().toString(36), name.trim().ifEmpty { "New folder" }, parent)
        folders.add(f)
        saveFolders()
        return f
    }

    fun renameFolder(id: String, name: String) {
        val i = folders.indexOfFirst { it.id == id }
        if (i < 0 || name.isBlank()) return
        folders[i] = folders[i].copy(name = name.trim())
        saveFolders()
    }

    /** Deletes [id], the folders inside it and their bookmarks. */
    fun deleteFolder(id: String) {
        val gone = HashSet<String>()
        fun collect(f: String) { gone += f; foldersIn(f).forEach { collect(it.id) } }
        collect(id)
        folders.removeAll { it.id in gone }
        bookmarks.removeAll { it.folder in gone }
        saveFolders(); saveBookmarks()
    }

    /** True when [id] is [ancestor] or inside it. */
    fun isInside(id: String, ancestor: String): Boolean {
        var f: String? = id
        var n = 0
        while (!f.isNullOrEmpty() && n++ < 64) {
            if (f == ancestor) return true
            f = folder(f)?.parent
        }
        return false
    }

    fun moveBookmark(link: SiteLink, folder: String) {
        val i = bookmarks.indexOfFirst { it.url == link.url }
        if (i < 0 || bookmarks[i].folder == folder) return
        val moved = bookmarks.removeAt(i).copy(folder = folder)
        // It goes to the top of the folder it lands in.
        val first = bookmarks.indexOfFirst { it.folder == folder }
        bookmarks.add(if (first < 0) bookmarks.size else first, moved)
        saveBookmarks()
    }

    fun moveFolder(id: String, parent: String) {
        val i = folders.indexOfFirst { it.id == id }
        if (i < 0 || folders[i].parent == parent) return
        if (parent.isNotEmpty() && isInside(parent, id)) return
        folders[i] = folders[i].copy(parent = parent)
        saveFolders()
    }

    /**
     * Saves a new order for what's inside [folder]: its folders, then its
     * bookmarks, given by id (folder id or bookmark address).
     */
    fun reorderIn(folder: String, order: List<String>) {
        val fs = foldersIn(folder).associateBy { it.id }
        val bs = bookmarksIn(folder).associateBy { it.url }
        val newFolders = order.mapNotNull { fs[it] } + fs.values.filter { it.id !in order }
        val newMarks = order.mapNotNull { bs[it] } + bs.values.filter { it.url !in order }
        val folderSlots = folders.indices.filter { folders[it].parent == folder }
        folderSlots.forEachIndexed { k, i -> folders[i] = newFolders[k] }
        val markSlots = bookmarks.indices.filter { bookmarks[it].folder == folder }
        markSlots.forEachIndexed { k, i -> bookmarks[i] = newMarks[k] }
        saveFolders(); saveBookmarks()
    }

    /**
     * Adds bookmarks read from a file. Folders with the same name in the same
     * place are merged, and addresses already saved are skipped.
     * Returns how many bookmarks were added.
     */
    fun importBookmarks(parsed: BookmarkFile.Node.Folder): Int {
        var added = 0
        fun walk(node: BookmarkFile.Node.Folder, into: String) {
            for (child in node.children) when (child) {
                is BookmarkFile.Node.Link -> if (!isBookmarked(child.url) && child.url.isNotBlank()) {
                    bookmarks.add(SiteLink(child.title.ifEmpty { child.url }, child.url, child.time ?: System.currentTimeMillis(), folder = into))
                    added++
                }
                is BookmarkFile.Node.Folder -> {
                    val existing = foldersIn(into).firstOrNull { it.name.equals(child.name, true) }
                    val f = existing ?: BookmarkFolder("f" + System.nanoTime().toString(36), child.name.ifEmpty { "Imported" }, into).also { folders.add(it) }
                    walk(child, f.id)
                }
            }
        }
        walk(parsed, "")
        saveFolders(); saveBookmarks()
        return added
    }

    /** Every bookmark, in folders, as a tree for [BookmarkFile.write]. */
    fun bookmarkTree(): BookmarkFile.Node.Folder {
        fun build(id: String, name: String): BookmarkFile.Node.Folder = BookmarkFile.Node.Folder(
            name,
            foldersIn(id).map { build(it.id, it.name) } + bookmarksIn(id).map { BookmarkFile.Node.Link(it.title, it.url, it.time) },
        )
        return build("", "Bookmarks")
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

    /** Forgets every page of results for what was searched for. Answers with them, and where they were, to put back. */
    fun forgetSearch(asked: String) = forget { com.zr.securify.core.Omni.searched(it.url).equals(asked, true) }

    fun removeHistory(urls: Set<String>) = forget { it.url in urls }

    private fun forget(which: (SiteLink) -> Boolean): List<Pair<Int, SiteLink>> {
        val gone = history.withIndex().filter { which(it.value) }.map { it.index to it.value }
        history.removeAll(gone.map { it.second }.toSet())
        write("history", history)
        return gone
    }

    fun putBack(gone: List<Pair<Int, SiteLink>>) {
        for ((i, link) in gone) if (history.none { it.url == link.url }) history.add(i.coerceAtMost(history.size), link)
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

    fun saveLayout(json: String) {
        openLayout = json
        sp.edit { putString("openLayout", json) }
    }

    fun saveOpenTabs(urls: List<String>) {
        openTabs = urls
        sp.edit { putStringList("openTabs", urls) }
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
