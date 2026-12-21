package com.zr.securify.data

import org.json.JSONArray
import org.json.JSONObject

/** One widget on the home screen, placed on a grid [HomeLayout.COLUMNS] wide. */
class HomeItem(
    val id: String,
    val type: String,
    var x: Int,
    var y: Int,
    var w: Int,
    var h: Int,
    val config: MutableMap<String, Any?> = mutableMapOf(),
) {
    fun clone(): HomeItem = HomeItem(id, type, x, y, w, h, config.toMutableMap())

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("type", type); put("x", x); put("y", y); put("w", w); put("h", h)
        put("c", JSONObject().apply { config.forEach { (k, v) -> put(k, v ?: JSONObject.NULL) } })
    }

    fun text(key: String): String? = config[key] as? String
    fun flag(key: String, fallback: Boolean = false): Boolean = config[key] as? Boolean ?: fallback
    fun number(key: String): Double? = (config[key] as? Number)?.toDouble()

    companion object {
        fun fromJson(j: JSONObject): HomeItem? {
            val type = j.optString("type", "")
            if (type.isEmpty() || type !in HomeKinds.all) return null
            val c = j.optJSONObject("c")
            val config = mutableMapOf<String, Any?>()
            c?.keys()?.forEach { k -> config[k] = c.opt(k).takeIf { it != JSONObject.NULL } }
            return HomeItem(
                id = j.optString("id", "").ifEmpty { System.nanoTime().toString() },
                type = type,
                x = j.optInt("x", 0), y = j.optInt("y", 0), w = j.optInt("w", 0), h = j.optInt("h", 0),
                config = config,
            )
        }
    }
}

/** What each kind of widget is called and how big it starts and may get. */
data class HomeKind(
    val type: String,
    val label: String,
    val about: String,
    val w: Int,
    val h: Int,
    val minW: Int = 2,
    val minH: Int = 2,
)

object HomeKinds {
    val list = listOf(
        HomeKind("greeting", "Greeting", "Hello by time of day", w = 8, h = 3, minW = 3),
        HomeKind("clock", "Clock", "Time and date, digital or with hands", w = 4, h = 3),
        HomeKind("search", "Search", "Search or type an address", w = 8, h = 2, minW = 3, minH = 1),
        HomeKind("shortcuts", "Shortcuts", "Your favourite sites", w = 8, h = 5),
        HomeKind("photo", "Photo", "A picture from your phone", w = 4, h = 4),
        HomeKind("slideshow", "Slideshow", "Photos that change on their own, from picks or folders", w = 8, h = 5),
        HomeKind("video", "Video", "A video or part of one, playing over and over without sound", w = 8, h = 5),
        HomeKind("note", "Note", "A few lines to remember", w = 4, h = 3),
        HomeKind("bookmarks", "Bookmarks", "Your latest bookmarks", w = 4, h = 4, minW = 3),
        HomeKind("status", "Privacy status", "Network and protection at a glance", w = 8, h = 3, minW = 4),
    )
    val all: Map<String, HomeKind> = list.associateBy { it.type }
}

object HomeLayout {
    /** Columns on a phone. Tablets and wide windows get [WIDE_COLUMNS] and their own layout. */
    const val COLUMNS = 8
    const val WIDE_COLUMNS = 16

    fun defaults(cols: Int = COLUMNS): List<HomeItem> {
        val x = (cols - 8) / 2
        return listOf(
            HomeItem("greeting", "greeting", x, 0, 8, 3),
            HomeItem("search", "search", x, 3, 8, 2),
            HomeItem("shortcuts", "shortcuts", x, 5, 8, 5),
        )
    }

    fun parse(raw: String, cols: Int = COLUMNS): List<HomeItem> {
        if (raw.isEmpty()) return defaults(cols)
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { HomeItem.fromJson(arr.getJSONObject(it))?.let { i -> clamp(i, cols) } }
        } catch (_: Exception) {
            defaults(cols)
        }
    }

    fun encode(items: List<HomeItem>): String = JSONArray().apply { items.forEach { put(it.toJson()) } }.toString()

    fun clamp(i: HomeItem, cols: Int = COLUMNS): HomeItem {
        val kind = HomeKinds.all.getValue(i.type)
        i.w = i.w.coerceIn(kind.minW, cols)
        i.h = i.h.coerceIn(kind.minH, 24)
        i.x = i.x.coerceIn(0, cols - i.w)
        i.y = i.y.coerceIn(0, 400)
        return i
    }

    fun overlaps(a: HomeItem, b: HomeItem) = a.x < b.x + b.w && b.x < a.x + a.w && a.y < b.y + b.h && b.y < a.y + a.h

    /** Pushes anything that [fixedId] now covers further down, and so on. */
    fun settle(items: List<HomeItem>, fixedId: String): List<HomeItem> {
        val out = items.map { it.clone() }
        val queue = ArrayDeque(out.filter { it.id == fixedId })
        var guard = 0
        while (queue.isNotEmpty() && guard++ < 500) {
            val m = queue.removeFirst()
            for (o in out) {
                if (o === m || o.id == fixedId) continue
                if (overlaps(m, o)) {
                    o.y = m.y + m.h
                    queue.addLast(o)
                }
            }
        }
        return out
    }

    /**
     * Keeps [fixedId] where it was dropped and lets every other widget rise
     * into the free space above it, top to bottom, so moving a widget below
     * another swaps them instead of leaving a gap.
     */
    fun reflow(items: List<HomeItem>, fixedId: String?): List<HomeItem> {
        val out = items.map { it.clone() }
        val placed = ArrayList<HomeItem>()
        out.firstOrNull { it.id == fixedId }?.let { placed += it }
        for (o in out.filter { it.id != fixedId }.sortedWith(compareBy({ it.y }, { it.x }))) {
            o.y = 0
            while (placed.any { overlaps(it, o) }) o.y++
            placed += o
        }
        return out
    }

    /** The highest free spot for a widget [w] x [h]. */
    fun freeSpot(items: List<HomeItem>, w: Int, h: Int, cols: Int = COLUMNS): Pair<Int, Int> {
        for (y in 0 until 400) {
            for (x in 0..cols - w) {
                val probe = HomeItem("_", "note", x, y, w, h)
                if (items.none { overlaps(it, probe) }) return x to y
            }
        }
        return 0 to rows(items)
    }

    fun rows(items: List<HomeItem>) = items.maxOfOrNull { it.y + it.h } ?: 0
}
