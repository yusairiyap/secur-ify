package com.zr.securify.data

import android.content.Context
import androidx.compose.runtime.mutableStateListOf
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** A page kept on the phone, whole, as one web archive file. */
class SavedPage(val id: String, val url: String, val title: String, val time: Long, val size: Long)

/** Pages saved for reading without internet. The list is a small file beside the pages themselves. */
class SavedPages(private val context: Context) {
    private val dir get() = File(com.zr.securify.core.Profiles.dirOf(context, com.zr.securify.core.Shared.PAGES), "saved")
    private val index get() = File(dir, "index.json")
    val list = mutableStateListOf<SavedPage>()

    init { reload() }

    /** Reads the list again, after sharing it started or stopped. */
    fun reload() { list.clear(); list.addAll(read(runCatching { index.readText() }.getOrNull()).filter { file(it.id).isFile }) }

    fun file(id: String) = File(dir, "$id.mht")

    fun fresh(): String { dir.mkdirs(); return "p" + System.currentTimeMillis().toString(36) }

    /** Keeps the page saved as [id]. An earlier copy of the same page makes way for it. */
    fun add(id: String, url: String, title: String) {
        list.filter { same(it.url, url) }.forEach { drop(it) }
        list.add(0, SavedPage(id, url, title, System.currentTimeMillis(), file(id).length()))
        save()
    }

    fun remove(p: SavedPage) { drop(p); save() }

    private fun drop(p: SavedPage) { list.remove(p); file(p.id).delete() }

    fun find(url: String): SavedPage? = list.firstOrNull { same(it.url, url) }

    private fun save() = runCatching {
        dir.mkdirs()
        val part = File(dir, "index.part")
        part.writeText(write(list))
        part.renameTo(index)
    }

    companion object {
        /** The same page, whatever place in it the address points to. */
        fun same(a: String, b: String) = a.substringBefore('#').trimEnd('/') == b.substringBefore('#').trimEnd('/')

        fun write(list: List<SavedPage>): String = JSONArray(list.map {
            JSONObject().put("id", it.id).put("url", it.url).put("title", it.title).put("time", it.time).put("size", it.size)
        }).toString()

        fun read(text: String?): List<SavedPage> {
            val a = runCatching { JSONArray(text ?: return emptyList()) }.getOrNull() ?: return emptyList()
            return (0 until a.length()).mapNotNull { a.optJSONObject(it) }
                .filter { it.optString("id").matches(Regex("[a-z0-9]+")) }
                .map { SavedPage(it.optString("id"), it.optString("url"), it.optString("title"), it.optLong("time"), it.optLong("size")) }
        }
    }
}
