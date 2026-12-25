package com.zr.securify.core

import android.content.Context
import android.content.SharedPreferences
import com.zr.securify.data.BookmarkFolder
import com.zr.securify.data.SavedPage
import com.zr.securify.data.SavedPages
import com.zr.securify.data.SiteLink
import org.json.JSONArray
import java.io.File

/** Something all profiles can have together instead of one each. [keys] are the settings it's kept under. */
enum class Shared(val id: String, val keys: List<String> = emptyList()) {
    BOOKMARKS("bookmarks", listOf("bookmarks", "bookmarkFolders")),
    HISTORY("history", listOf("history")),
    SHORTCUTS("shortcuts", listOf("shortcuts")),
    PAGES("pages"),
    /** Everyone uses the first profile's cookies. The others' stay where they are for later. */
    SIGNINS("signins");

    companion object {
        /** Never leaves the device. Between devices only the choice to share it is synced. */
        val STAYS = listOf(PAGES, SIGNINS)

        fun read(text: String?): Set<Shared> = read(runCatching { JSONArray(text ?: "[]") }.getOrNull())
        fun read(a: JSONArray?): Set<Shared> = if (a == null) emptySet() else (0 until a.length()).mapNotNull { i -> entries.firstOrNull { it.id == a.optString(i) } }.toSet()
        fun write(set: Set<Shared>): JSONArray = JSONArray(set.map { it.id })
    }
}

/** Puts what several profiles have together, as plain data, so unit tests cover it. The first one's order leads. */
object Together {
    class Marks(val list: List<SiteLink>, val folders: List<BookmarkFolder>)

    /** Folders with the same name in the same place become one, and an address is kept once. */
    fun marks(all: List<Marks>): Marks {
        val list = ArrayList<SiteLink>()
        val folders = ArrayList<BookmarkFolder>()
        val urls = HashSet<String>()
        for (m in all) {
            val ids = m.folders.map { it.id }.toSet()
            val into = hashMapOf("" to "")
            fun place(from: String) {
                for (f in m.folders) {
                    // One whose own folder is gone is at the top.
                    if (f.id in into || (if (f.parent in ids) f.parent else "") != from) continue
                    val parent = into.getValue(from)
                    val same = folders.firstOrNull { it.parent == parent && it.name.equals(f.name, true) }
                    if (same != null) into[f.id] = same.id
                    else {
                        var id = f.id
                        while (folders.any { it.id == id }) id += "x"
                        folders += f.copy(id = id, parent = parent)
                        into[f.id] = id
                    }
                    place(f.id)
                }
            }
            place("")
            for (b in m.list) if (urls.add(b.url)) list += b.copy(folder = into[b.folder] ?: "")
        }
        return Marks(list, folders)
    }

    /** Newest first, each page once. */
    fun history(all: List<List<SiteLink>>, most: Int = 500): List<SiteLink> =
        all.flatten().sortedByDescending { it.time }.distinctBy { it.url }.take(most)

    fun links(all: List<List<SiteLink>>): List<SiteLink> = all.flatten().distinctBy { it.url }

    /** Newest first, one copy of each page. */
    fun pages(all: List<SavedPage>): List<SavedPage> {
        val out = ArrayList<SavedPage>()
        for (p in all.sortedByDescending { it.time }) if (out.none { SavedPages.same(it.url, p.url) }) out += p
        return out
    }
}

/**
 * Starts and stops sharing. Nothing is lost either way: starting puts everyone's together in one place
 * and takes the separate ones away, so clearing history clears it for real, and stopping gives every
 * profile a copy. Which place counts changes only once everything is there.
 */
object Sharing {
    private fun own(context: Context, id: String) = context.getSharedPreferences(Profiles.prefsFile(id), Context.MODE_PRIVATE)
    private fun key(k: String) = SavedPrefs.PREFIX + k
    private fun SharedPreferences.links(k: String): List<SiteLink>? = (all[key(k)] as? String)?.let { SiteLink.listFromJson(it) }
    private fun SharedPreferences.marks() = Together.Marks(links("bookmarks").orEmpty(), (all[key("bookmarkFolders")] as? String)?.let { BookmarkFolder.listFromJson(it) }.orEmpty())

    /** Shares [what] between [ids], whose order says whose comes first. */
    fun start(context: Context, what: Shared, ids: List<String>): Boolean {
        if (what in Profiles.shared) return true
        val from = ids.map { own(context, it) }
        val e = Profiles.sharedPrefs(context).edit()
        for (k in what.keys) e.remove(key(k))
        val used = ArrayList<File>()
        when (what) {
            Shared.BOOKMARKS -> Together.marks(from.map { it.marks() }).let { m ->
                e.putString(key("bookmarks"), SiteLink.listToJson(m.list))
                e.putString(key("bookmarkFolders"), JSONArray(m.folders.map { it.toJson() }).toString())
            }
            Shared.HISTORY -> {
                // Very old versions kept the switch for it under this name. It's each profile's own.
                for (sp in from) (sp.all[key("history")] as? Boolean)?.let { if (!sp.contains(key("keepHistory"))) sp.edit().putBoolean(key("keepHistory"), it).commit() }
                e.putString(key("history"), SiteLink.listToJson(Together.history(from.map { it.links("history").orEmpty() })))
            }
            // Without a list a profile has the ones everybody starts with, and so do all when nobody has one.
            Shared.SHORTCUTS -> from.mapNotNull { it.links("shortcuts") }.takeIf { it.isNotEmpty() }?.let { all ->
                e.putString(key("shortcuts"), SiteLink.listToJson(Together.links(all).map { carry(it, Profiles.sharedDir(context)) }))
                used += all.flatten().mapNotNull(::photo)
            }
            Shared.PAGES -> used += gather(context, ids) ?: return false
            Shared.SIGNINS -> {}
        }
        if (!e.commit()) return false
        Profiles.setShared(context, Profiles.shared + what)
        for (sp in from) sp.edit().apply { for (k in what.keys) remove(key(k)) }.commit()
        used.forEach { it.deleteRecursively() }
        return true
    }

    /** Stops sharing [what]: each of [ids] gets its own copy. */
    fun stop(context: Context, what: Shared, ids: List<String>): Boolean {
        if (what !in Profiles.shared) return true
        val sp = Profiles.sharedPrefs(context)
        if (what == Shared.PAGES && !handOut(context, ids)) return false
        for (id in ids) {
            val e = own(context, id).edit()
            for (k in what.keys) {
                val v = sp.all[key(k)] as? String
                when {
                    v == null -> e.remove(key(k))
                    k == "shortcuts" -> e.putString(key(k), SiteLink.listToJson(SiteLink.listFromJson(v).map { carry(it, Profiles.dir(context, id)) }))
                    else -> e.putString(key(k), v)
                }
            }
            if (!e.commit()) return false
        }
        val used = if (what == Shared.SHORTCUTS) sp.links("shortcuts").orEmpty().mapNotNull(::photo) else emptyList()
        Profiles.setShared(context, Profiles.shared - what)
        sp.edit().apply { for (k in what.keys) remove(key(k)) }.commit()
        used.forEach { it.delete() }
        if (what == Shared.PAGES) File(Profiles.sharedDir(context), "saved").deleteRecursively()
        return true
    }

    /** After something was restored into [id] alone: the parts that are shared go to where all look for them. */
    fun handOver(context: Context, id: String) {
        for (what in Profiles.shared) {
            if (what.keys.none { own(context, id).contains(key(it)) }) continue
            Profiles.setShared(context, Profiles.shared - what)
            start(context, what, listOf(id))
        }
    }

    // ---- A shortcut's own photo ----

    private fun photo(l: SiteLink): File? = l.icon?.takeIf { it.startsWith("/") }?.let(::File)

    private fun carry(l: SiteLink, dir: File): SiteLink {
        val f = photo(l) ?: return l
        val to = File(dir, f.name)
        if (to == f) return l
        return if (runCatching { f.copyTo(to, overwrite = true) }.isSuccess) l.copy(icon = to.path) else l.copy(icon = null)
    }

    // ---- Saved pages, which are files ----

    private fun pages(dir: File) = SavedPages.read(runCatching { File(dir, "index.json").readText() }.getOrNull())

    /** The folders it copied everything from, or null when it couldn't. */
    private fun gather(context: Context, ids: List<String>): List<File>? = runCatching {
        val to = File(Profiles.sharedDir(context), "saved").apply { deleteRecursively(); mkdirs() }
        val home = HashMap<SavedPage, File>()
        for (id in ids) File(Profiles.dir(context, id), "saved").let { d -> for (p in pages(d)) if (File(d, "${p.id}.mht").isFile) home[p] = d }
        val taken = HashSet<String>()
        val list = Together.pages(home.keys.toList()).map { p ->
            var id = p.id
            while (!taken.add(id)) id += "x"
            File(home.getValue(p), "${p.id}.mht").copyTo(File(to, "$id.mht"), overwrite = true)
            SavedPage(id, p.url, p.title, p.time, p.size)
        }
        File(to, "index.json").writeText(SavedPages.write(list))
        home.values.distinct()
    }.getOrNull()

    /** False, with everything as it was, when the phone hasn't the room for a copy each. */
    private fun handOut(context: Context, ids: List<String>): Boolean {
        val from = File(Profiles.sharedDir(context), "saved")
        val to = ids.map { File(Profiles.dir(context, it), "saved") }
        val ok = runCatching { for (d in to) { d.deleteRecursively(); if (from.isDirectory && !from.copyRecursively(d, overwrite = true)) error("copy") } }.isSuccess
        if (!ok) to.forEach { it.deleteRecursively() }
        return ok
    }
}
