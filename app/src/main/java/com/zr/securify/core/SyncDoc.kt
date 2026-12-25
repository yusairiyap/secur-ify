package com.zr.securify.core

import org.json.JSONArray
import org.json.JSONObject

/** One thing that's synced: what it is now, or null when it was removed, and when that was. */
data class SyncItem(val value: String?, val time: Long)

/**
 * What devices have in common, as plain data, apart from the phone and Google, so unit tests cover it.
 *
 * Every setting, bookmark and visited page is an item of its own with the time it last changed.
 * [join] keeps the newer of each, so it doesn't matter who comes first or how often: devices that
 * have seen the same changes end up the same, and one that was away for a week undoes nobody's work.
 */
class SyncDoc(val items: Map<String, SyncItem> = emptyMap(), val cleared: Long = 0) {
    /** The items whose name starts with [kind] and that are there, without that start. */
    fun live(kind: String): Map<String, String> =
        items.entries.filter { it.key.startsWith(kind) && it.value.value != null }.associate { it.key.removePrefix(kind) to it.value.value!! }

    fun write(): String {
        val o = JSONObject()
        for ((k, i) in items.toSortedMap()) o.put(k, JSONArray().put(i.time).also { a -> i.value?.let { a.put(it) } })
        return JSONObject().put("v", VERSION).put("c", cleared).put("i", o).toString()
    }

    fun without(kinds: Collection<String>) = if (kinds.isEmpty()) this else SyncDoc(items.filterKeys { k -> kinds.none { k.startsWith(it) } }, cleared)

    override fun equals(other: Any?) = other is SyncDoc && other.items == items && other.cleared == cleared
    override fun hashCode() = items.hashCode()

    class Newer : Exception()

    companion object {
        const val VERSION = 1

        /** Throws [Newer] when a later secur-ify wrote it in a way this one can't know. */
        fun read(text: String): SyncDoc {
            val o = JSONObject(text)
            if (o.optInt("v", 1) > VERSION) throw Newer()
            val from = o.getJSONObject("i")
            val items = HashMap<String, SyncItem>()
            for (k in from.keys()) from.optJSONArray(k)?.let { a -> items[k] = SyncItem(if (a.length() > 1) a.optString(1) else null, a.optLong(0)) }
            return SyncDoc(items, o.optLong("c"))
        }

        private fun newer(a: SyncItem, b: SyncItem): SyncItem = when {
            a.time != b.time -> if (a.time > b.time) a else b
            // The same moment on two devices: any rule will do, as long as both pick the same.
            else -> if ((a.value ?: "") >= (b.value ?: "")) a else b
        }

        fun join(a: SyncDoc, b: SyncDoc): SyncDoc {
            val out = HashMap(a.items)
            for ((k, i) in b.items) out[k] = out[k]?.let { newer(it, i) } ?: i
            return SyncDoc(out, maxOf(a.cleared, b.cleared))
        }

        /** Lets go of the names of things removed before [then]. */
        fun tidy(d: SyncDoc, then: Long) = SyncDoc(d.items.filterValues { it.value != null || it.time > then }, d.cleared)
    }
}

/** Finds what changed on this device since the last time, by looking at what is there now. */
object SyncDiff {
    /** Later than what's known about it, also when another device's clock runs ahead. */
    private fun stamp(old: SyncItem?, now: Long) = if (old == null) now else maxOf(now, old.time + 1)

    /** Items of [kind] without an order, like settings. [skip] are left the way they're known. */
    fun plain(known: SyncDoc, kind: String, have: Map<String, String>, now: Long, skip: Set<String> = emptySet()): SyncDoc {
        val out = HashMap(known.items)
        for ((k, v) in have) known.items[kind + k].let { if (it?.value != v) out[kind + k] = SyncItem(v, stamp(it, now)) }
        for (k in known.live(kind).keys) if (k !in have && k !in skip) out[kind + k] = SyncItem(null, stamp(known.items[kind + k], now))
        return SyncDoc(out, known.cleared)
    }

    private const val PLACE = "#"

    /**
     * A list the person can put in order. Each entry has a number for its place, and moving one changes
     * only its own number, so an order made here and a bookmark added there don't get in each other's way.
     */
    fun ordered(known: SyncDoc, kind: String, have: List<Pair<String, JSONObject>>, now: Long): SyncDoc {
        val list = have.distinctBy { it.first }
        val old = known.live(kind).mapValues { JSONObject(it.value).optDouble(PLACE, 0.0) }
        val places = places(list.map { old[it.first] })
        val with = LinkedHashMap<String, String>()
        list.forEachIndexed { i, (id, o) -> with[id] = JSONObject(o.toString()).put(PLACE, places[i]).toString() }
        // Compared by meaning: the order of the words in a JSON text says nothing.
        val same = with.mapValues { (id, v) -> known.items[kind + id]?.value?.takeIf { alike(it, v) } ?: v }
        return plain(known, kind, same, now)
    }

    fun order(d: SyncDoc, kind: String): List<Pair<String, JSONObject>> =
        d.live(kind).map { (id, v) -> id to JSONObject(v) }.sortedWith(compareBy({ it.second.optDouble(PLACE, 0.0) }, { it.first }))
            .onEach { it.second.remove(PLACE) }

    private fun alike(a: String, b: String): Boolean {
        val x = JSONObject(a); val y = JSONObject(b)
        if (x.length() != y.length()) return false
        return x.keys().asSequence().all { k -> y.has(k) && (if (k == PLACE) x.optDouble(k) == y.optDouble(k) else x.get(k).toString() == y.get(k).toString()) }
    }

    /** Numbers that go up along the list, keeping as many of the [old] ones as can stay. */
    fun places(old: List<Double?>): List<Double> {
        // The longest run that's already in order stays; everything else fits in around it.
        val best = IntArray(old.size); val from = IntArray(old.size) { -1 }
        val ends = ArrayList<Int>()
        for (i in old.indices) {
            val v = old[i] ?: continue
            var lo = 0; var hi = ends.size
            while (lo < hi) { val mid = (lo + hi) / 2; if (old[ends[mid]]!! < v) lo = mid + 1 else hi = mid }
            if (lo > 0) from[i] = ends[lo - 1]
            if (lo == ends.size) ends.add(i) else ends[lo] = i
            best[i] = lo + 1
        }
        val stay = HashSet<Int>()
        var at = ends.lastOrNull() ?: -1
        while (at >= 0) { stay += at; at = from[at] }
        val out = DoubleArray(old.size)
        var i = 0
        while (i < old.size) {
            if (i in stay) { out[i] = old[i]!!; i++; continue }
            var end = i
            while (end < old.size && end !in stay) end++
            val before = if (i > 0) out[i - 1] else null
            val after = if (end < old.size) old[end] else null
            val n = end - i
            for (k in 0 until n) out[i + k] = when {
                before != null && after != null -> before + (after - before) * (k + 1) / (n + 1)
                after != null -> after - (n - k)
                before != null -> before + k + 1
                else -> k + 1.0
            }
            i = end
        }
        return out.toList()
    }

    // ---- History: its own time is when the page was visited ----

    class Visit(val url: String, val title: String, val time: Long)

    /** [have] is newest first and never longer than [most], so what's older than its end only fell off. */
    fun visits(known: SyncDoc, have: List<Visit>, now: Long, most: Int): SyncDoc {
        if (have.isEmpty()) return if (known.live("").isEmpty()) known else SyncDoc(emptyMap(), maxOf(now, known.items.values.maxOf { it.time }))
        val out = HashMap(known.items)
        val here = HashSet<String>()
        for (v in have) {
            here += v.url
            val old = known.items[v.url]
            if (old?.value == null || old.time < v.time) out[v.url] = SyncItem(v.title, v.time)
        }
        val end = have.minOf { it.time }
        for ((url, _) in known.live("")) if (url !in here) {
            if (have.size >= most && known.items.getValue(url).time <= end) out.remove(url) else out[url] = SyncItem(null, stamp(known.items[url], now))
        }
        return SyncDoc(out, known.cleared)
    }

    /** Newest first, at most [most], and nothing from before it was last cleared. */
    fun trim(d: SyncDoc, most: Int): SyncDoc {
        val kept = d.items.filterValues { it.time > d.cleared }
        val live = kept.entries.filter { it.value.value != null }.sortedByDescending { it.value.time }
        val gone = live.drop(most).map { it.key }.toSet()
        return SyncDoc(kept - gone, d.cleared)
    }

    fun visits(d: SyncDoc): List<Visit> = d.items.entries.filter { it.value.value != null }
        .map { Visit(it.key, it.value.value!!, it.value.time) }.sortedWith(compareByDescending<Visit> { it.time }.thenBy { it.url })

    // ---- Meeting ----

    private val ORDERED = setOf("b:", "f:", "c:", "p:")

    /**
     * Joins item by item, but the first time this device meets what others have of a kind, theirs
     * counts where both have something and what only this one has comes after it. Without that, a
     * new phone's untouched settings would be the newest and undo everybody's.
     */
    fun meet(known: SyncDoc, mine: SyncDoc, theirs: SyncDoc, now: Long): SyncDoc {
        val kinds = (mine.items.keys + theirs.items.keys).map { it.take(2) }.toSet()
        val fresh = kinds.filter { kind -> known.items.keys.none { it.startsWith(kind) } }.toSet()
        fun part(d: SyncDoc, new: Boolean) = SyncDoc(d.items.filterKeys { (it.take(2) in fresh) == new }, d.cleared)
        val out = HashMap(SyncDoc.join(part(mine, false), part(theirs, false)).items)
        val here = if ("f:" in fresh) sameFolders(part(mine, true), theirs) else part(mine, true)
        val there = part(theirs, true).items
        out += there
        for (kind in fresh) {
            var add = here.items.filter { (k, i) -> k.startsWith(kind) && i.value != null && there[k]?.value == null }
            if (kind in ORDERED) {
                fun place(i: SyncItem) = JSONObject(i.value!!).optDouble(PLACE, 0.0)
                var last = there.filter { it.key.startsWith(kind) && it.value.value != null }.values.maxOfOrNull(::place) ?: 0.0
                add = add.entries.sortedBy { place(it.value) }.associate { (k, i) -> k to SyncItem(JSONObject(i.value!!).put(PLACE, ++last).toString(), i.time) }
            }
            for ((k, i) in add) out[k] = SyncItem(i.value, stamp(there[k], now))
        }
        return SyncDoc(out, maxOf(mine.cleared, theirs.cleared))
    }

    /** Folders with the same name in the same place are one, whichever device made them. */
    private fun sameFolders(mine: SyncDoc, theirs: SyncDoc): SyncDoc {
        val a = mine.live("f:").mapValues { JSONObject(it.value) }
        val b = theirs.live("f:").mapValues { JSONObject(it.value) }
        val into = HashMap<String, String>()
        fun find(from: String) {
            for ((id, o) in a) if (id !in b && id !in into && o.optString("p") == from) {
                val same = b.entries.firstOrNull { (_, t) -> t.optString("p") == (into[from] ?: from) && t.optString("n").equals(o.optString("n"), true) } ?: continue
                into[id] = same.key
                find(id)
            }
        }
        find("")
        if (into.isEmpty()) return mine
        val out = HashMap<String, SyncItem>()
        for ((k, i) in mine.items) {
            if (k.removePrefix("f:") in into && k.startsWith("f:")) continue
            val field = when { k.startsWith("f:") -> "p"; k.startsWith("b:") -> "f"; else -> null }
            val v = i.value
            out[k] = if (field == null || v == null) i else JSONObject(v).let { o -> into[o.optString(field)]?.let { SyncItem(o.put(field, it).toString(), i.time) } ?: i }
        }
        return SyncDoc(out, mine.cleared)
    }
}
