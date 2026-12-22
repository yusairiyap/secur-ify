package com.zr.securify.ext

/** What the script editor does to text while someone types, kept apart from the screen. */
object CodeEdit {
    /** Text with the cursor (or selection) in it. */
    data class At(val text: String, val from: Int, val to: Int = from)

    fun put(a: At, s: String): At {
        val lo = minOf(a.from, a.to)
        return At(a.text.replaceRange(lo, maxOf(a.from, a.to), s), lo + s.length)
    }

    /** A pair like () goes around what's selected, with the cursor inside. */
    fun wrap(a: At, open: String, close: String): At {
        val lo = minOf(a.from, a.to)
        val hi = maxOf(a.from, a.to)
        return At(a.text.replaceRange(lo, hi, open + a.text.substring(lo, hi) + close), lo + open.length, hi + open.length)
    }

    /**
     * When [now] is [was] with one new line typed into it, gives the line the same start as the one
     * before, and one step more after an opening bracket. Otherwise [now] as it is.
     */
    fun indent(was: At, now: At): At {
        if (was.from != was.to || now.from != was.from + 1 || now.text.length != was.text.length + 1 || now.text[was.from] != '\n') return now
        val start = now.text.lastIndexOf('\n', was.from - 1).let { if (was.from == 0) 0 else it + 1 }
        val line = now.text.substring(start, was.from)
        val lead = line.takeWhile { it == ' ' || it == '\t' }
        val opens = line.trimEnd().lastOrNull() in setOf('{', '(', '[')
        val more = if (opens) lead + "    " else lead
        val next = now.text.getOrNull(now.from)
        // Between two brackets the closing one gets a line of its own.
        val tail = if (opens && next != null && next in "})]") "\n" + lead else ""
        return if (more.isEmpty() && tail.isEmpty()) now else At(now.text.replaceRange(now.from, now.from, more + tail), now.from + more.length)
    }

    /** Where each line starts. */
    fun starts(text: CharSequence): IntArray {
        var out = IntArray(64)
        var n = 1
        for (i in text.indices) if (text[i] == '\n') { if (n == out.size) out = out.copyOf(n * 2); out[n++] = i + 1 }
        return out.copyOf(n)
    }

    fun longest(text: String): Int { var most = 0; var from = 0; while (true) { val e = text.indexOf('\n', from); if (e < 0) return maxOf(most, text.length - from); most = maxOf(most, e - from); from = e + 1 } }

    /** One change: at [at], [out] made way for [into]. */
    class Step(val at: Int, val out: String, val into: String, val joined: Boolean)

    /** What was typed, to take back and do again. Keeps the changes only, not whole copies of the script. */
    class Edits {
        private val done = ArrayList<Step>()
        private val undone = ArrayList<Step>()
        private var time = 0L
        val last: Step? get() = done.lastOrNull()
        val canUndo get() = done.isNotEmpty()
        val canRedo get() = undone.isNotEmpty()

        /** [join] makes it one with the change before it. */
        fun add(at: Int, out: String, into: String, now: Long, join: Boolean = false) {
            // Keyboards put a whole word back for each letter; only what's different counts.
            val a = out.commonPrefixWith(into).length
            val b = out.substring(a).commonSuffixWith(into.substring(a)).length
            val o = out.substring(a, out.length - b)
            val i = into.substring(a, into.length - b)
            if (o.isEmpty() && i.isEmpty()) return
            undone.clear()
            val was = done.lastOrNull()
            val quick = now - time < 700 && was != null && !was.joined
            time = now
            // Quick typing is taken back together, not letter by letter.
            if (quick && o.isEmpty() && '\n' !in i && was!!.into.isNotEmpty() && '\n' !in was.into && at + a == was.at + was.into.length) done[done.lastIndex] = Step(was.at, was.out, was.into + i, false)
            else if (quick && i.isEmpty() && was!!.into.isEmpty() && at + a + o.length == was.at) done[done.lastIndex] = Step(at + a, o + was.out, "", false)
            else { done += Step(at + a, o, i, join); if (done.size > 1000) done.removeAt(0) }
        }

        fun undo(f: (Step) -> Unit) { while (true) { val s = done.removeLastOrNull() ?: return; f(s); undone += s; time = 0; if (!s.joined) return } }
        fun redo(f: (Step) -> Unit) { do { val s = undone.removeLastOrNull() ?: return; f(s); done += s; time = 0 } while (undone.lastOrNull()?.joined == true) }
    }

    /** Where [query] is next after [from] (or before it), going around at the end. */
    fun find(text: String, query: String, from: Int, back: Boolean = false): Int? {
        if (query.isEmpty()) return null
        val i = if (back) text.lastIndexOf(query, from - 1, true).let { if (from <= 0 || it < 0) text.lastIndexOf(query, ignoreCase = true) else it }
        else text.indexOf(query, from, true).let { if (it < 0) text.indexOf(query, 0, true) else it }
        return i.takeIf { it >= 0 }
    }
}

/** What a store says about an extension's newest version. */
object StoreUpdates {
    fun url(ids: Map<String, String>, chrome: String, edge: Boolean): String {
        val x = ids.entries.joinToString("") { "&x=" + java.net.URLEncoder.encode("id=${it.key}&v=${it.value}&uc", "UTF-8") }
        return if (edge) "https://edge.microsoft.com/extensionwebstorebase/v1/crx?response=updatecheck&prod=chromiumcrx&prodchannel=$x"
        else "https://clients2.google.com/service/update2/crx?response=updatecheck&prod=chromiumcrx&prodchannel=unknown&prodversion=$chrome.0.0.0&acceptformat=crx2,crx3$x"
    }

    /** ID to version, out of the store's answer. */
    fun read(xml: String): Map<String, String> = buildMap {
        for (app in Regex("<app\\b([^>]*)>([\\s\\S]*?)</app>").findAll(xml)) {
            val id = Regex("\\bappid=[\"']([a-p]{32})[\"']").find(app.groupValues[1])?.groupValues?.get(1) ?: continue
            val v = Regex("<updatecheck\\b[^>]*\\bversion=[\"']([0-9.]+)[\"']").find(app.groupValues[2])?.groupValues?.get(1) ?: continue
            put(id, v)
        }
    }
}
