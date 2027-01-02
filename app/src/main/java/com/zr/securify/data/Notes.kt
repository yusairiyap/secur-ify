package com.zr.securify.data

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.mutableStateListOf
import com.zr.securify.core.SavedPrefs
import com.zr.securify.core.UrlUtil
import com.zr.securify.net.AdFilter
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** A picture in a note: the app's own copy of it, and how much of the note's width it takes, in percent. */
@Immutable
data class NotePic(val path: String, val w: Int, val h: Int, val share: Int = 100)

/** How a letter in a note looks. [size] is in percent of the usual one, and 0 is the usual one. A colour of 0 is none. */
@Immutable
data class NoteLook(
    val bold: Boolean = false, val italic: Boolean = false, val under: Boolean = false, val strike: Boolean = false,
    val size: Int = 0, val color: Int = 0, val back: Int = 0,
    /** This letter stands for a picture. */
    val pic: NotePic? = null,
) {
    companion object {
        val PLAIN = NoteLook()
        val SIZES = listOf(85 to "Small", 0 to "Normal", 135 to "Large", 175 to "Title")
    }
}

/**
 * What's in a note, as plain data apart from Android's text field, so unit tests cover it. Every letter has its own
 * look, so nothing can come apart while typing, and only stretches that look alike are saved.
 */
@Immutable
data class NoteText(val text: String = "", val looks: List<NoteLook> = emptyList()) {
    init { require(text.length == looks.size) }

    /** A stretch of letters that look alike. */
    class Run(val from: Int, val to: Int, val look: NoteLook)

    val runs: List<Run> by lazy {
        val out = ArrayList<Run>()
        var at = 0
        while (at < looks.size) {
            var end = at + 1
            // Two pictures are never one stretch, also when they're the same one.
            while (end < looks.size && looks[end] == looks[at] && looks[at].pic == null) end++
            out += Run(at, end, looks[at])
            at = end
        }
        out
    }

    val blank get() = text.all { it.isWhitespace() || it == PIC } && pics.isEmpty()
    val pics get() = looks.mapNotNull { it.pic }

    fun part(from: Int, to: Int) = NoteText(text.substring(from, to), looks.subList(from, to).toList())

    /** [into] in place of the [out] letters at [at]. */
    fun put(at: Int, out: Int, into: NoteText) = NoteText(
        text.replaceRange(at, at + out, into.text), ArrayList<NoteLook>(looks.size - out + into.looks.size).apply {
            addAll(looks.subList(0, at)); addAll(into.looks); addAll(looks.subList(at + out, looks.size))
        },
    )

    /**
     * Something was typed: [into] in place of the [out] letters at [at]. A keyboard hands over a whole word again for
     * every letter and for each correction, so what stayed the same at both ends keeps its look, and the rest gets [look].
     */
    fun typed(at: Int, out: Int, into: String, look: NoteLook): NoteText {
        val was = text.substring(at, at + out)
        val head = was.commonPrefixWith(into).length
        val tail = was.substring(head).commonSuffixWith(into.substring(head)).length
        val plain = look.copy(pic = null)
        return put(at + head, out - head - tail, NoteText(into.substring(head, into.length - tail), List(into.length - head - tail) { plain }))
    }

    fun look(from: Int, to: Int, change: (NoteLook) -> NoteLook) =
        NoteText(text, looks.mapIndexed { i, l -> if (i in from until to && l.pic == null) change(l) else l })

    /** What all letters from [from] to [to] have in common, for the buttons. */
    fun shared(from: Int, to: Int): NoteLook {
        val all = looks.subList(from, to).filterIndexed { i, l -> l.pic == null && text[from + i] != '\n' }.ifEmpty { return NoteLook.PLAIN }
        fun <T> same(none: T, of: (NoteLook) -> T) = all.first().let(of).takeIf { v -> all.all { of(it) == v } } ?: none
        return NoteLook(all.all { it.bold }, all.all { it.italic }, all.all { it.under }, all.all { it.strike }, same(0) { it.size }, same(0) { it.color }, same(0) { it.back })
    }

    /**
     * The look of what's typed at [at]: that of the letter before it, or after it at the start of a line. A new line goes
     * on like the one before it, but for the size: what comes after a title is ordinary text.
     */
    fun lookAt(at: Int): NoteLook {
        val before = looks.getOrNull(at - 1)
        if (before != null && text[at - 1] != '\n') return if (before.pic == null) before else NoteLook.PLAIN
        return looks.getOrNull(at)?.takeIf { text[at] != '\n' && it.pic == null } ?: before?.copy(size = 0) ?: NoteLook.PLAIN
    }

    private fun lineStart(at: Int) = text.lastIndexOf('\n', at - 1) + 1
    private fun lineEnd(at: Int) = text.indexOf('\n', at).let { if (it < 0) text.length else it }

    /** With where the cursor or the picked text goes. */
    class Moved(val now: NoteText, val from: Int, val to: Int)

    /** Whether the line at [at] is an item of a list. */
    fun isItem(at: Int) = text.startsWith(DOT, lineStart(at))

    /** Makes every line from [from] to [to] an item of a list, or plain lines again when they all are. */
    fun list(from: Int, to: Int): Moved {
        val starts = ArrayList<Int>()
        var at = lineStart(from)
        while (true) { starts += at; val end = lineEnd(at); if (end >= to) break; at = end + 1 }
        val off = starts.all { text.startsWith(DOT, it) }
        var now = this
        var a = from
        var b = to
        for (s in starts.reversed()) {
            if (off) {
                now = now.put(s, DOT.length, NoteText())
                if (from > s) a = maxOf(s, a - DOT.length)
                if (to > s) b = maxOf(s, b - DOT.length)
            } else if (!text.startsWith(DOT, s)) {
                now = now.put(s, 0, of(DOT, lookAt(s).copy(under = false, strike = false, back = 0)))
                if (from >= s) a += DOT.length
                if (to >= s) b += DOT.length
            }
        }
        return Moved(now, a, maxOf(a, b))
    }

    /** After Enter was typed before [at]: the next line goes on with the list, and an empty item ends it. Null when there's no list. */
    fun entered(at: Int): Moved? {
        val s = lineStart(at - 1)
        if (at < 1 || text[at - 1] != '\n' || !text.startsWith(DOT, s) || at - 1 < s + DOT.length) return null
        if (at - 1 == s + DOT.length) return Moved(put(s, DOT.length + 1, NoteText()), s, s)
        return Moved(put(at, 0, of(DOT, looks[s])), at + DOT.length, at + DOT.length)
    }

    /** Puts [add] in place of what's picked, each on a line of its own. */
    fun pictures(from: Int, to: Int, add: List<NotePic>): Moved {
        var into = NoteText()
        if (from > 0 && text[from - 1] != '\n') into = into.put(0, 0, of("\n"))
        for (p in add) into = into.put(into.text.length, 0, of("$PIC\n", NoteLook.PLAIN).let { NoteText(it.text, listOf(NoteLook(pic = p), NoteLook.PLAIN)) })
        // The line after it is there already.
        if (to < text.length && text[to] == '\n') into = into.part(0, into.text.length - 1)
        val end = from + into.text.length
        return Moved(put(from, to - from, into), end, end)
    }

    /** The first line with something in it. */
    val title: String get() = text.lineSequence().map { it.replace("$PIC", "").removePrefix(DOT).trim() }.firstOrNull { it.isNotEmpty() }.orEmpty()

    /** What comes after [title], without empty lines, for a few lines in a list. */
    fun rest(most: Int = 240): NoteText {
        val name = title
        var at = 0
        var named = name.isEmpty()
        var out = NoteText()
        for (line in text.split('\n')) {
            val part = part(at, at + line.length)
            at += line.length + 1
            if (line.replace("$PIC", "").isBlank()) continue
            if (!named) { named = true; continue }
            if (out.text.isNotEmpty()) out = out.put(out.text.length, 0, of("\n"))
            out = out.put(out.text.length, 0, part.without())
            if (out.text.length >= most) return out.part(0, most)
        }
        return out
    }

    /** Without its pictures. */
    fun without(): NoteText = if (PIC !in text) this else text.indices.filter { text[it] != PIC }.let { keep -> NoteText(keep.map { text[it] }.joinToString(""), keep.map { looks[it] }) }

    /** Without signs for pictures that have none, which a paste can bring in. */
    fun clean(): NoteText = if (text.indices.none { text[it] == PIC && looks[it].pic == null }) this
    else text.indices.filter { text[it] != PIC || looks[it].pic != null }.let { keep -> NoteText(keep.map { text[it] }.joinToString(""), keep.map { looks[it] }) }

    fun write(o: JSONObject = JSONObject()): JSONObject {
        o.put("t", text)
        if (looks.all { it == NoteLook.PLAIN }) return o
        return o.put("r", JSONArray().apply {
            for (r in runs) put(JSONArray().apply {
                val l = r.look
                put(r.to - r.from)
                if (l == NoteLook.PLAIN) return@apply
                put((if (l.bold) 1 else 0) or (if (l.italic) 2 else 0) or (if (l.under) 4 else 0) or (if (l.strike) 8 else 0))
                put(l.size); put(l.color); put(l.back)
                l.pic?.let { p -> put(p.path); put(p.w); put(p.h); put(p.share) }
            })
        })
    }

    companion object {
        /** What stands for a picture in the text. Android's own fields use the same one. */
        const val PIC = '\uFFFC'
        const val DOT = "•  "

        fun of(text: String, look: NoteLook = NoteLook.PLAIN) = NoteText(text, List(text.length) { look })

        fun read(o: JSONObject): NoteText {
            val text = o.optString("t")
            val looks = ArrayList<NoteLook>(text.length)
            o.optJSONArray("r")?.let { a ->
                for (i in 0 until a.length()) {
                    val r = a.optJSONArray(i) ?: continue
                    val bits = r.optInt(1)
                    val look = NoteLook(
                        bits and 1 != 0, bits and 2 != 0, bits and 4 != 0, bits and 8 != 0, r.optInt(2), r.optInt(3), r.optInt(4),
                        r.optString(5).takeIf { it.isNotEmpty() }?.let { NotePic(it, r.optInt(6).coerceAtLeast(1), r.optInt(7).coerceAtLeast(1), r.optInt(8, 100).coerceIn(10, 100)) },
                    )
                    repeat(r.optInt(0).coerceIn(0, text.length - looks.size)) { looks += look }
                }
            }
            while (looks.size < text.length) looks += NoteLook.PLAIN
            return NoteText(text, looks).clean()
        }
    }
}

/** Steps back and forth through a note while it's being written. What's typed in one go is one step. */
class NoteSteps(start: NoteText) {
    class Step(val now: NoteText, val cursor: Int)

    private val list = arrayListOf(Step(start, start.text.length))
    private var at = 0
    private var last = 0L
    private var wasTyping = false
    val canUndo get() = at > 0
    val canRedo get() = at < list.size - 1

    fun add(now: NoteText, cursor: Int, typing: Boolean, time: Long) {
        if (now == list[at].now) return
        while (list.size > at + 1) list.removeAt(list.size - 1)
        if (typing && wasTyping && at > 0 && time - last < 900) list[at] = Step(now, cursor)
        else { list += Step(now, cursor); if (list.size > 100) list.removeAt(0) else at++ }
        last = time
        wasTyping = typing
    }

    fun undo(): Step? = if (canUndo) list[--at].also { wasTyping = false } else null
    fun redo(): Step? = if (canRedo) list[++at].also { wasTyping = false } else null
}

/**
 * The part of a page a note hangs on. What's known of it is kept in several ways, since sites change, and the page's
 * script picks what's most like it. [page] is where it is, as [pageOf] has it; with [all] it's looked for on every
 * page of the site. [dx] and [dy] are how far the note was moved from its usual place, and [small] is a hidden one.
 */
@Immutable
data class NotePin(
    val page: String, val all: Boolean = false, val tag: String = "", val id: String = "", val name: String = "", val type: String = "",
    val label: String = "", val css: String = "", val field: Boolean = false, val dx: Int = 0, val dy: Int = 0, val small: Boolean = false,
) {
    fun fits(url: String) = all || page == pageOf(url)

    /** What it's called in lists: its own words, or what kind of thing it is. */
    val title: String
        get() = this.label.ifEmpty {
            when {
                this.field -> "A box to type in"
                tag == "img" || tag == "video" -> "A picture"
                tag == "a" -> "A link"
                tag == "button" -> "A button"
                else -> "A part of the page"
            }
        }

    fun toJson(): JSONObject = JSONObject().put("u", page).apply {
        fun some(k: String, v: String) { if (v.isNotEmpty()) put(k, v) }
        some("t", tag); some("i", id); some("n", name); some("y", type); some("l", label); some("c", css)
        if (all) put("a", true); if (field) put("f", true); if (small) put("h", true)
        if (dx != 0) put("x", dx); if (dy != 0) put("v", dy)
    }

    companion object {
        fun read(o: JSONObject?): NotePin? = o?.takeIf { it.optString("t").isNotEmpty() }?.let {
            NotePin(it.optString("u"), it.optBoolean("a"), it.optString("t"), it.optString("i"), it.optString("n"), it.optString("y"), it.optString("l"), it.optString("c"), it.optBoolean("f"), it.optInt("x"), it.optInt("v"), it.optBoolean("h"))
        }

        /** A page without what changes from visit to visit: its host and path, and nothing after them. */
        fun pageOf(url: String): String = url.substringAfter("://").substringBefore('#').substringBefore('?').removePrefix("www.").trimEnd('/')
    }
}

/** A note. [site] is the website it belongs to, like "example.com", or "" for a general one. */
@Immutable
data class Note(val id: String, val site: String, val body: NoteText, val made: Long, val time: Long, val pin: NotePin? = null) {
    fun toJson(): JSONObject = body.write(JSONObject().put("s", site).put("m", made).put("d", time)).put("id", id).apply { if (pin != null) put("p", pin.toJson()) }

    /** It belongs somewhere else now. What it hung on is left behind. */
    fun movedTo(to: String) = if (to == site) this else copy(site = to, pin = null)

    companion object {
        /** Null when it's not a list at all, which is something else than an empty one. */
        fun listFromJson(raw: String?): List<Note>? = runCatching {
            val a = JSONArray(raw!!)
            (0 until a.length()).mapNotNull { a.optJSONObject(it) }.filter { it.optString("id").isNotEmpty() }
                .map { o -> Note(o.getString("id"), o.optString("s"), NoteText.read(o), o.optLong("m"), o.optLong("d"), NotePin.read(o.optJSONObject("p"))) }
        }.getOrNull()

        fun listToJson(list: List<Note>): String = JSONArray(list.map { it.toJson() }).toString()

        private val number = Regex("[0-9.]+|\\[.*]")

        /** The site a page's notes are kept under: all of example.com together, with www and the phone version. "" when it has none. */
        fun siteOf(url: String): String {
            if (!url.startsWith("http")) return ""
            val host = UrlUtil.host(url)
            return if (number.matches(host)) host else AdFilter.site(host)
        }
    }
}

/** The notes of the open profile, the last one written first. */
class NoteBook(private val sp: SavedPrefs) {
    val list = mutableStateListOf<Note>()

    init { reload() }

    /** Also after another device changed them. */
    fun reload() {
        val now = Note.listFromJson(sp.getString("notes")).orEmpty().sortedByDescending { it.time }
        if (list.toList() != now) { list.clear(); list.addAll(now) }
    }

    fun of(site: String) = list.filter { it.site == site }
    fun count(site: String) = if (site.isEmpty()) 0 else list.count { it.site == site }
    fun note(id: String) = list.firstOrNull { it.id == id }
    /** The notes that hang on the page at [url]. */
    fun pinnedOn(url: String): List<Note> = Note.siteOf(url).let { s -> if (s.isEmpty()) emptyList() else list.filter { it.site == s && it.pin?.fits(url) == true } }
    /** Changes where a note hangs, which isn't writing in it. */
    fun pin(id: String, change: (NotePin) -> NotePin?) { val n = note(id) ?: return; val p = n.pin ?: return; put(n.copy(pin = change(p))) }

    fun put(n: Note) {
        list.removeAll { it.id == n.id }
        list.add(list.indexOfFirst { it.time <= n.time }.let { if (it < 0) list.size else it }, n)
        keep()
    }

    fun remove(n: Note) { if (list.removeAll { it.id == n.id }) keep() }

    // In the order they were made, so writing in one doesn't move the others about in what's saved.
    private fun keep() = sp.edit { putString("notes", Note.listToJson(list.sortedBy { it.made })) }

    /** Lets go of the pictures in [dir] that no note has any more. Not today's: one may be in a note that's being written. */
    fun tidy(dir: File) {
        // Nothing to go by when the notes can't be read.
        val used = (Note.listFromJson(sp.getString("notes")) ?: return).flatMap { it.body.pics }.map { File(it.path).name }.toSet()
        val old = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
        dir.listFiles { f -> f.isFile && f.name.startsWith(PIC_NAME) && f.name !in used && f.lastModified() < old }?.forEach { it.delete() }
    }

    companion object {
        /** How the files of pictures in notes start. */
        const val PIC_NAME = "note_"

        fun search(list: List<Note>, query: String): List<Note> =
            query.trim().let { q -> if (q.isEmpty()) list else list.filter { it.body.text.contains(q, true) || it.site.contains(q, true) } }

        fun freshId() = "n" + java.util.UUID.randomUUID().toString().take(12).replace("-", "")
    }
}
